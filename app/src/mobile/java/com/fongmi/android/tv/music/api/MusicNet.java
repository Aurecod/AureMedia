package com.fongmi.android.tv.music.api;

import com.fongmi.android.tv.App;

import org.json.JSONObject;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * 音乐 HTTP 工具（OkHttp GET/POST JSON，对齐 CyShineMusic sdk_http）。
 */
public class MusicNet {

    public interface Callback {
        void onResult(JSONObject json);
        void onError(String message);
    }

    private static final OkHttpClient CLIENT = newBuilder().build();

    /** ★ 网络适配器（net_adapter）：system=系统 DNS、io=禁用 DNS 走直连、native=强制系统代理。 */
    private static OkHttpClient.Builder newBuilder() {
        OkHttpClient.Builder b = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS);
        try {
            String mode = com.fongmi.android.tv.music.store.MusicSettings.get(App.get()).netAdapter();
            switch (mode) {
                case "io":
                    b.dns(new okhttp3.Dns() {
                        @Override
                        public java.util.List<java.net.InetAddress> lookup(String hostname) {
                            java.util.List<java.net.InetAddress> out = new java.util.ArrayList<>();
                            try {
                                for (java.net.InetAddress a : java.net.InetAddress.getAllByName(hostname)) {
                                    if (a instanceof java.net.Inet4Address) out.add(a);
                                }
                            } catch (java.net.UnknownHostException e) {
                                // 解析失败返回空列表，交由上层处理
                            }
                            return out;
                        }
                    });
                    break;
                case "native":
                    // native：走系统代理配置（跟随系统设置，不做额外认证）
                    b.proxy(java.net.Proxy.NO_PROXY);
                    break;
                default: break;
            }
        } catch (Throwable ignored) { }
        return b;
    }

    private MusicNet() {}

    public static void get(String url, Map<String, String> headers, Callback callback) {
        Request.Builder builder = new Request.Builder().url(url);
        builder.header("User-Agent", "Mozilla/5.0 (Linux; Android 12; Mobile) AppleWebKit/537.36");
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                builder.header(e.getKey(), e.getValue());
            }
        }
        CLIENT.newCall(builder.build()).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                // ★ 网络失败埋点（对应原版 network 分类）
                com.fongmi.android.tv.music.MusicDiag.networkError(
                    call == null ? "?" : call.request().url().toString(),
                    e.getMessage() == null ? "网络请求失败" : e.getMessage());
                callback.onError(e.getMessage() == null ? "网络请求失败" : e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try (Response r = response) {
                    String body = r.body() == null ? "" : r.body().string();
                    try {
                        callback.onResult(new JSONObject(body));
                    } catch (Exception e) {
                        callback.onError("响应解析失败");
                    }
                }
            }
        });
    }

    /** GET 原始字符串（不强制 JSON 解析）。用于响应是密文（如酷我排行榜 AES 加密）的场景。 */
    public interface RawCallback {
        void onResult(String body);
        void onError(String message);
    }

    public static void getRaw(String url, Map<String, String> headers, RawCallback callback) {
        Request.Builder builder = new Request.Builder().url(url);
        builder.header("User-Agent", "Mozilla/5.0 (Linux; Android 12; Mobile) AppleWebKit/537.36");
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                builder.header(e.getKey(), e.getValue());
            }
        }
        CLIENT.newCall(builder.build()).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                callback.onError(e.getMessage() == null ? "网络请求失败" : e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try (Response r = response) {
                    String body = r.body() == null ? "" : r.body().string();
                    if (!r.isSuccessful()) {
                        callback.onError("HTTP " + r.code());
                        return;
                    }
                    callback.onResult(body);
                }
            }
        });
    }

    /** 同步 GET（用于串行流程）。 */
    public static JSONObject getSync(String url, Map<String, String> headers) throws Exception {
        Request.Builder builder = new Request.Builder().url(url);
        builder.header("User-Agent", "Mozilla/5.0 (Linux; Android 12; Mobile) AppleWebKit/537.36");
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                builder.header(e.getKey(), e.getValue());
            }
        }
        try (Response response = CLIENT.newCall(builder.build()).execute()) {
            String body = response.body() == null ? "" : response.body().string();
            return new JSONObject(body);
        }
    }

    /** 异步 GET 返回纯文本（歌词等非 JSON 内容）。 */
    public static void getText(String url, Map<String, String> headers, TextCallback callback) {
        Request.Builder builder = new Request.Builder().url(url);
        builder.header("User-Agent", "Mozilla/5.0 (Linux; Android 12; Mobile) AppleWebKit/537.36");
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                builder.header(e.getKey(), e.getValue());
            }
        }
        CLIENT.newCall(builder.build()).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                com.fongmi.android.tv.music.MusicDiag.networkError(
                    call == null ? "?" : call.request().url().toString(),
                    e.getMessage() == null ? "网络请求失败" : e.getMessage());
                callback.onError(e.getMessage() == null ? "网络请求失败" : e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try (Response r = response) {
                    String body = r.body() == null ? "" : r.body().string();
                    if (!r.isSuccessful()) {
                        callback.onError("HTTP " + r.code());
                        return;
                    }
                    callback.onResult(body);
                }
            }
        });
    }

    public interface TextCallback {
        void onResult(String text);
        void onError(String message);
    }

    /** POST JSON（tx musicu.fcg 用）。 */
    public static void post(String url, Map<String, Object> body,
                            Map<String, String> headers, Callback callback) {
        postRaw(url, new org.json.JSONObject(body).toString(), headers, callback);
    }

    public static void postRaw(String url, String body,
                               Map<String, String> headers, Callback callback) {
        RequestBody requestBody = RequestBody.create(
            body,
            MediaType.parse("application/json; charset=utf-8"));
        Request.Builder builder = new Request.Builder().url(url).post(requestBody);
        builder.header("User-Agent", "Mozilla/5.0 (Linux; Android 12; Mobile) AppleWebKit/537.36");
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                builder.header(e.getKey(), e.getValue());
            }
        }
        CLIENT.newCall(builder.build()).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                // ★ 网络失败埋点（对应原版 network 分类）
                com.fongmi.android.tv.music.MusicDiag.networkError(
                    call == null ? "?" : call.request().url().toString(),
                    e.getMessage() == null ? "网络请求失败" : e.getMessage());
                callback.onError(e.getMessage() == null ? "网络请求失败" : e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                try (Response r = response) {
                    String bodyStr = r.body() == null ? "" : r.body().string();
                    try {
                        callback.onResult(new JSONObject(bodyStr));
                    } catch (Exception e) {
                        callback.onError("响应解析失败");
                    }
                }
            }
        });
    }

    /** WebDAV 方法接口：返回 HTTP 状态码。 */
    public interface StatusCallback {
        void onStatus(int code, String message);
        void onError(String message);
    }

    /** WebDAV PROPFIND/MKCOL/PUT（自定义方法 + Basic Auth），回调状态码。 */
    public static void webdav(String method, String url,
                              Map<String, String> headers, String body,
                              StatusCallback callback) {
        Request.Builder builder = new Request.Builder().url(url);
        if (body != null) {
            RequestBody rb = RequestBody.create(
                body, MediaType.parse("application/xml; charset=utf-8"));
            builder.method(method, rb);
        } else {
            builder.method(method, null);
        }
        builder.header("User-Agent", "Mozilla/5.0 (Linux; Android 12; Mobile) AppleWebKit/537.36");
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                builder.header(e.getKey(), e.getValue());
            }
        }
        CLIENT.newCall(builder.build()).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(Call call, IOException e) {
                // ★ 网络失败埋点（对应原版 network 分类）
                com.fongmi.android.tv.music.MusicDiag.networkError(
                    call == null ? "?" : call.request().url().toString(),
                    e.getMessage() == null ? "网络请求失败" : e.getMessage());
                callback.onError(e.getMessage() == null ? "网络请求失败" : e.getMessage());
            }

            @Override
            public void onResponse(Call call, Response response) throws IOException {
                int code = response.code();
                String msg = response.message();
                try { if (response.body() != null) response.body().close(); } catch (Exception ignored) {}
                callback.onStatus(code, msg);
            }
        });
    }
}
