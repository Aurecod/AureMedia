package com.fongmi.android.tv.music.source;

import android.os.Handler;
import android.os.Looper;

import com.fongmi.android.tv.music.model.MusicInfo;
import com.fongmi.android.tv.music.model.Quality;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.FormBody;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * ★ lx-music 音源宿主管理器（CyShineMusic MusicSourceRuntime 等价）。
 *
 * 职责：持有 {@link MusicSourceRuntimeBridge}（QuickJS），对外提供加载/解析；
 * 桥接脚本发起的 httpRequest/httpCancel（OkHttp 转发）；串行化操作（单 runtime
 * 不支持并发 load/resolve，CyShineMusic 同款 _runSerialized）。
 */
public final class MusicSourceManager {

    public interface Callback<T> {
        void onResult(T value);
        void onError(String code, String message);
    }

    // ★ 解析超时 2s 太短：音源脚本要联网取播放地址（部分平台 3-8s），
        //   实测下载/播放大量「音源解析超时」。放宽到 15s，仍保留兜底。
        private static final long RESOLVE_TIMEOUT_MS = 30000;
    private static final long LOAD_TIMEOUT_MS = 12000;

    /**
     * ★ 全局复用同一实例。
     * 栖弦的 MusicUrlResolver 是 provider 单例；之前每次起播都 new MusicSourceManager()，
     * 每次都要重建 OkHttpClient + 脚本运行时桥（JS 引擎初始化 + 脚本加载）→ 起播明显偏慢。
     */
    private static MusicSourceManager sShared;

    public static synchronized MusicSourceManager shared(android.content.Context ctx) {
        if (sShared == null) sShared = new MusicSourceManager();
        return sShared;
    }

    private final MusicSourceRuntimeBridge bridge;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final OkHttpClient client;
    private final Map<String, Call> inFlight = new ConcurrentHashMap<>();

    // 串行队列
    private final List<Runnable> queue = new ArrayList<>();
    private boolean running;
    private String loadedSourceKey;

    public MusicSourceManager() {
        this.client = new OkHttpClient();
        this.bridge = new MusicSourceRuntimeBridge(
            com.fongmi.android.tv.App.get(),
            new MusicSourceRuntimeBridge.Listener() {
                @Override
                public void onEvent(String type, Map<String, Object> payload) {
                    handleEvent(type, payload);
                }

                @Override
                public void onLog(String level, String message) {
                    // TODO 音源日志接入
                }
            });
    }

    /** 加载音源脚本。callback.onResult(capabilities Map)。 */
    public void load(String id, String name, String description, String author,
                     String homepage, String version, String sourceKey, String script,
                     Callback<Map<String, Object>> callback) {
        enqueue(() -> {
            boolean[] done = {false};
            Map<String, Object> args = new HashMap<>();
            args.put("id", id);
            args.put("name", name);
            args.put("description", description);
            args.put("author", author);
            args.put("homepage", homepage);
            args.put("version", version);
            args.put("sourceKey", sourceKey);
            args.put("script", script);
            cancelHttpRequests("music source switched");
            loadedSourceKey = null;
            bridge.load(args, new MusicSourceRuntimeBridge.Result() {
                @Override
                public void success(Object value) {
                    if (done[0]) return;
                    done[0] = true;
                    loadedSourceKey = sourceKey;
                    @SuppressWarnings("unchecked")
                    Map<String, Object> caps = value instanceof Map
                        ? (Map<String, Object>) value : new HashMap<>();
                    callback.onResult(caps);
                    finish();
                }

                @Override
                public void error(String code, String message) {
                    if (done[0]) return;
                    done[0] = true;
                    loadedSourceKey = null;
                    callback.onError(code, message);
                    finish();
                }
            });
            scheduleTimeout(LOAD_TIMEOUT_MS, () -> {
                if (done[0]) return;
                done[0] = true;
                bridge.dispose();
                callback.onError("TIMEOUT", "音源初始化超时");
                finish();
            });
        });
    }

    /** 解析播放地址（source 未加载则先 load）。 */
    public void resolveWithSource(String sourceKey, String script, MusicInfo music,
                                  Quality quality, Callback<Map<String, Object>> callback) {
        enqueue(() -> {
            boolean[] done = {false};
            if (!sourceKey.equals(loadedSourceKey)) {
                Map<String, Object> args = new HashMap<>();
                args.put("id", sourceKey);
                args.put("name", "");
                args.put("sourceKey", sourceKey);
                args.put("script", script);
                cancelHttpRequests("music source switched");
                loadedSourceKey = null;
                bridge.load(args, new MusicSourceRuntimeBridge.Result() {
                    @Override
                    public void success(Object value) {
                        if (done[0]) return;
                        done[0] = true;
                        loadedSourceKey = sourceKey;
                        doResolve(music, quality, callback);
                    }

                    @Override
                    public void error(String code, String message) {
                        if (done[0]) return;
                        done[0] = true;
                        callback.onError(code, message);
                        finish();
                    }
                });
                scheduleTimeout(LOAD_TIMEOUT_MS, () -> {
                    if (done[0]) return;
                    done[0] = true;
                    bridge.dispose();
                    loadedSourceKey = null;
                    callback.onError("TIMEOUT", "音源初始化超时");
                    finish();
                });
            } else {
                doResolve(music, quality, callback);
            }
        });
    }

    public void dispose() {
        cancelHttpRequests("disposed");
        bridge.dispose();
        queue.clear();
    }

    // ---- 内部 ----

    private void doResolve(MusicInfo music, Quality quality, Callback<Map<String, Object>> callback) {
        boolean[] done = {false};
        Map<String, Object> args = new HashMap<>();
        args.put("source", music.source.getCode());
        args.put("quality", quality.getCode());
        args.put("musicInfo", toOldMusicInfoJson(music, quality));
        bridge.resolve(args, new MusicSourceRuntimeBridge.Result() {
            @Override
            public void success(Object value) {
                if (done[0]) return;
                done[0] = true;
                @SuppressWarnings("unchecked")
                Map<String, Object> result = value instanceof Map
                    ? (Map<String, Object>) value : new HashMap<>();
                String url = result.get("url") == null ? "" : String.valueOf(result.get("url"));
                if (url.trim().isEmpty()) {
                    callback.onError("RESOLVE_FAILED", "音源没有返回播放地址");
                    finish();
                    return;
                }
                callback.onResult(result);
                finish();
            }

            @Override
            public void error(String code, String message) {
                if (done[0]) return;
                done[0] = true;
                callback.onError(code, message);
                finish();
            }
        });
        scheduleTimeout(RESOLVE_TIMEOUT_MS, () -> {
            if (done[0]) return;
            done[0] = true;
            bridge.dispose();
            loadedSourceKey = null;
            callback.onError("TIMEOUT", "音源解析超时（脚本未在 30s 内返回地址）");
            finish();
        });
    }

    private void scheduleTimeout(long ms, Runnable task) {
        main.postDelayed(task, ms);
    }

    private void handleEvent(String type, Map<String, Object> payload) {
        switch (type) {
            case "httpRequest":
                handleHttpRequest(payload);
                break;
            case "httpCancel": {
                Object id = payload.get("requestId");
                if (id != null) {
                    Call call = inFlight.remove(String.valueOf(id));
                    if (call != null) call.cancel();
                }
                break;
            }
            case "updateAlert":
                // TODO 音源更新检查通知
                break;
            case "log":
                // TODO 日志
                break;
        }
    }

    private void handleHttpRequest(Map<String, Object> event) {
        String requestId = event.get("requestId") == null ? "" : String.valueOf(event.get("requestId"));
        String rawUrl = event.get("url") == null ? "" : String.valueOf(event.get("url"));
        if (requestId.isEmpty()) return;
        if (!rawUrl.startsWith("http://") && !rawUrl.startsWith("https://")) {
            respondHttp(requestId, null, "仅允许 HTTP/HTTPS 请求");
            return;
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> options = event.get("options") instanceof Map
            ? (Map<String, Object>) event.get("options") : new HashMap<>();
        try {
            boolean binary = Boolean.TRUE.equals(options.get("binary"));
            long timeout = boundedTimeout(options.get("timeout"));
            Request.Builder builder = new Request.Builder().url(rawUrl);
            Map<String, String> headers = headers(options.get("headers"));
            for (Map.Entry<String, String> e : headers.entrySet()) {
                builder.header(e.getKey(), e.getValue());
            }
            String method = String.valueOf(options.getOrDefault("method", "get")).toUpperCase();
            RequestBody body = buildBody(options, headers);
            if (body != null) {
                builder.method(method, body);
            } else if ("GET".equals(method) || "HEAD".equals(method)) {
                builder.get();
            } else {
                builder.method(method, null);
            }

            Call call = client.newBuilder()
                .callTimeout(timeout, java.util.concurrent.TimeUnit.MILLISECONDS)
                .build()
                .newCall(builder.build());
            inFlight.put(requestId, call);
            call.enqueue(new okhttp3.Callback() {
                @Override
                public void onFailure(Call call, IOException e) {
                    inFlight.remove(requestId);
                    if (!call.isCanceled()) {
                        respondHttp(requestId, null,
                            e.getMessage() == null ? "网络请求失败" : e.getMessage());
                    }
                }

                @Override
                public void onResponse(Call call, Response response) throws IOException {
                    inFlight.remove(requestId);
                    try (Response r = response) {
                        Map<String, Object> resp = new HashMap<>();
                        resp.put("statusCode", r.code());
                        resp.put("statusMessage", r.message());
                        Map<String, String> rh = new HashMap<>();
                        for (String name : r.headers().names()) {
                            rh.put(name, r.header(name));
                        }
                        resp.put("headers", rh);
                        byte[] data = r.body() == null ? new byte[0] : r.body().bytes();
                        String bodyStr;
                        if (binary) {
                            bodyStr = android.util.Base64.encodeToString(data,
                                android.util.Base64.NO_WRAP);
                        } else {
                            String text = new String(data,
                                java.nio.charset.StandardCharsets.UTF_8);
                            bodyStr = text.length() > 4 * 1024 * 1024
                                ? "响应超过 4 MB" : text;
                        }
                        resp.put("body", bodyStr);
                        resp.put("binary", binary);
                        resp.put("url", r.request().url().toString());
                        resp.put("ok", r.code() >= 200 && r.code() < 300);
                        respondHttp(requestId, resp, null);
                    }
                }
            });
        } catch (Throwable t) {
            respondHttp(requestId, null, t.getMessage());
        }
    }

    private RequestBody buildBody(Map<String, Object> options, Map<String, String> headers) {
        Object bodyBase64 = options.get("bodyBase64");
        if (bodyBase64 instanceof String && !((String) bodyBase64).isEmpty()) {
            byte[] data = android.util.Base64.decode((String) bodyBase64,
                android.util.Base64.DEFAULT);
            return RequestBody.create(data, contentType(headers));
        }
        Object body = options.get("body");
        if (body != null) {
            return RequestBody.create(String.valueOf(body), contentType(headers));
        }
        Object form = options.get("form");
        if (form instanceof Map) {
            FormBody.Builder fb = new FormBody.Builder();
            for (Map.Entry<?, ?> e : ((Map<?, ?>) form).entrySet()) {
                fb.add(String.valueOf(e.getKey()), String.valueOf(e.getValue()));
            }
            return fb.build();
        }
        Object formData = options.get("formData");
        if (formData instanceof Map) {
            MultipartBody.Builder mb = new MultipartBody.Builder()
                .setType(MultipartBody.FORM);
            for (Map.Entry<?, ?> e : ((Map<?, ?>) formData).entrySet()) {
                String name = String.valueOf(e.getKey());
                Object value = e.getValue();
                if (value instanceof Map) {
                    Map<?, ?> part = (Map<?, ?>) value;
                    Object filename = part.get("filename");
                    Object partValue = part.get("value");
                    RequestBody rb = RequestBody.create(
                        String.valueOf(partValue == null ? "" : partValue),
                        contentType(null));
                    mb.addFormDataPart(name,
                        filename == null ? null : String.valueOf(filename), rb);
                } else {
                    mb.addFormDataPart(name, String.valueOf(value == null ? "" : value));
                }
            }
            return mb.build();
        }
        return null;
    }

    private MediaType contentType(Map<String, String> headers) {
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                if ("content-type".equalsIgnoreCase(e.getKey())) {
                    return MediaType.parse(e.getValue());
                }
            }
        }
        return null;
    }

    private Map<String, String> headers(Object raw) {
        Map<String, String> result = new HashMap<>();
        if (raw instanceof Map) {
            for (Map.Entry<?, ?> e : ((Map<?, ?>) raw).entrySet()) {
                result.put(String.valueOf(e.getKey()), String.valueOf(e.getValue()));
            }
        }
        return result;
    }

    private long boundedTimeout(Object raw) {
        long v = raw instanceof Number ? ((Number) raw).longValue() : 15000;
        return Math.max(1000, Math.min(v, 60000));
    }

    private void respondHttp(String requestId, Map<String, Object> response, String error) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("requestId", requestId);
        if (response != null) payload.put("response", response);
        if (error != null) payload.put("error", error);
        bridge.httpResponse(payload);
    }

    /** 空串/null → null：让脚本 `??` 正确回落（`??` 不跳过空字符串）。 */
    private static Object nz(String s) {
        return s == null || s.isEmpty() ? null : s;
    }

    /** 对齐 CyShineMusic toOldMusicInfoJson：{id,name,singer,source,interval,meta}。 */
    private Map<String, Object> toOldMusicInfoJson(MusicInfo music, Quality quality) {
        com.fongmi.android.tv.music.model.MusicMeta meta = music.meta;
        Map<String, Object> json = new HashMap<>();
        // ★ 脚本取 ID：`musicInfo.hash ?? musicInfo.songmid ?? musicInfo.id`。
        // `??`（nullish）**只跳过 null/undefined，不跳过空字符串**——故 ID 类字段空时必须写 null，
        // 否则 hash="" 会短路 songmid/id → songId="" → 脚本恒抛「无法获取歌曲ID」。
        // songId：metaId 为空时回落 songId，再回落顶层 id（tx/网易云榜单只填 songId）
        Object songId = nz(meta == null || meta.metaId == null
            ? (meta != null && meta.songId != null ? String.valueOf(meta.songId) : music.id)
            : String.valueOf(meta.metaId));
        json.put("id", nz(music.id));
        json.put("name", nz(music.name));
        json.put("singer", nz(music.singer));
        json.put("source", music.source.getCode());
        json.put("songmid", nz(meta == null || meta.songId == null
            ? null : String.valueOf(meta.songId)));
        if (music.interval != null) json.put("interval", music.interval);
        json.put("albumName", nz(meta == null || meta.albumName == null ? null : meta.albumName));
        json.put("albumId", nz(meta == null || meta.albumId == null ? null : String.valueOf(meta.albumId)));
        json.put("img", nz(meta == null || meta.picUrl == null ? null : meta.picUrl));
        // hash 是脚本第一优先级 ID；自身为空时回退到解析出的 songId（保证非空）。
        json.put("hash", nz(meta == null || meta.hash == null ? null : meta.hash) != null
            ? nz(meta.hash) : songId);
        json.put("strMediaMid", nz(meta == null || meta.strMediaMid == null
            ? null : meta.strMediaMid));
        json.put("songId", songId);
        json.put("albumMid", meta == null || meta.albumMid == null ? "" : meta.albumMid);
        json.put("copyrightId", meta == null || meta.copyrightId == null ? "" : meta.copyrightId);
        json.put("lrcUrl", meta == null || meta.lrcUrl == null ? "" : meta.lrcUrl);
        json.put("mrcUrl", meta == null || meta.mrcUrl == null ? "" : meta.mrcUrl);
        json.put("trcUrl", meta == null || meta.trcUrl == null ? "" : meta.trcUrl);
        json.put("types", buildTypes(meta));
        json.put("_types", buildTypeMap(meta));
        json.put("typeUrl", new HashMap<String, Object>());
        // ★ 展开 raw 顶层字段：标准 lx 脚本常读 musicInfo 顶层自定义键
        //（如 songmid/albummid/album_name/_qualitys/meta 等），原版解析的音乐 raw 含这些。
        // 不覆盖已手动 put 的规范字段，只补 raw 里脚本可能读的额外键。
        if (music.raw != null) {
            for (Map.Entry<String, Object> e : music.raw.entrySet()) {
                if (!json.containsKey(e.getKey())) json.put(e.getKey(), e.getValue());
            }
        }
        if (meta != null && meta.raw != null) {
            for (Map.Entry<String, Object> e : meta.raw.entrySet()) {
                if (!json.containsKey(e.getKey())) json.put(e.getKey(), e.getValue());
            }
        }
        return json;
    }

    private List<Map<String, Object>> buildTypes(com.fongmi.android.tv.music.model.MusicMeta meta) {
        if (meta != null && meta.raw != null && meta.raw.get("qualitys") instanceof List) {
            Object raw = meta.raw.get("qualitys");
            List<Map<String, Object>> out = new ArrayList<>();
            for (Object item : (List<?>) raw) {
                if (item instanceof Map) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> m = (Map<String, Object>) item;
                    out.add(new java.util.LinkedHashMap<>(m));
                }
            }
            return out;
        }
        List<Map<String, Object>> out = new ArrayList<>();
        if (meta != null && meta.qualitys != null) {
            for (com.fongmi.android.tv.music.model.QualityOption q : meta.qualitys) {
                out.add(q.toMap());
            }
        }
        return out;
    }

    private Map<String, Object> buildTypeMap(com.fongmi.android.tv.music.model.MusicMeta meta) {
        if (meta != null && meta.raw != null && meta.raw.get("_qualitys") instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> m = (Map<String, Object>) meta.raw.get("_qualitys");
            return new java.util.LinkedHashMap<>(m);
        }
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        if (meta != null && meta.qualitys != null) {
            for (com.fongmi.android.tv.music.model.QualityOption q : meta.qualitys) {
                Map<String, Object> m = q.toMap();
                m.remove("type");
                out.put(q.type == null ? "128k" : q.type.getCode(), m);
            }
        }
        return out;
    }

    private void cancelHttpRequests(String reason) {
        for (Call call : inFlight.values()) call.cancel();
        inFlight.clear();
    }

    // ---- 串行队列 ----

    private void enqueue(Runnable task) {
        queue.add(task);
        drain();
    }

    private void drain() {
        if (running) return;
        if (queue.isEmpty()) return;
        running = true;
        Runnable next = queue.remove(0);
        next.run();
    }

    private void finish() {
        running = false;
        drain();
    }
}
