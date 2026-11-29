package com.fongmi.android.tv.music.source;

import android.content.Context;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.whl.quickjs.android.QuickJSLoader;
import com.whl.quickjs.wrapper.QuickJSContext;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * ★ lx-music 音源脚本 QuickJS 运行时（CyShineMusic 移植，去 Flutter 化）。
 *
 * 宿主契约（与 CyShineMusic music_source_runtime 等价）：
 * <ul>
 *   <li>{@link #load(Map, Result)} —— 传入脚本+元数据，回调 capabilities（{sources:{kw:{actions,qualitys}}}）</li>
 *   <li>{@link #resolve(Map, Result)} —— 传入 {source,quality,musicInfo}，回调 {url,fileName}</li>
 *   <li>{@link #httpResponse(Map)} —— 宿主完成 httpRequest 后把响应/错误交回脚本</li>
 *   <li>{@link #dispose()} —— 销毁运行时</li>
 * </ul>
 * 脚本发起的 httpRequest / httpCancel / updateAlert / log 经 {@link Listener} 回调宿主。
 * 全部回调在主线程。
 */
public final class MusicSourceRuntimeBridge {

    private static final int MAX_SCRIPT_LENGTH = 2 * 1024 * 1024;

    /** 异步结果回调（主线程）。 */
    public interface Result {
        void success(Object value);
        void error(String code, String message);
    }

    /** 脚本→宿主事件：httpRequest / httpCancel / updateAlert / log。 */
    public interface Listener {
        void onEvent(String type, Map<String, Object> payload);
        void onLog(String level, String message);
    }

    private final Context context;
    private final Listener listener;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Map<String, Result> pendingResolves = new ConcurrentHashMap<>();
    private final Map<Integer, Runnable> timers = new ConcurrentHashMap<>();

    private HandlerThread scriptThread;
    private Handler scriptHandler;
    private QuickJSContext jsContext;
    private Result pendingLoad;

    public MusicSourceRuntimeBridge(@NonNull Context context, @NonNull Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    /** 加载音源脚本。result.success(capabilities Map) / result.error(code,msg)。 */
    public void load(Map<String, Object> arguments, Result result) {
        String script = stringValue(arguments.get("script"));
        if (script.isEmpty() || script.length() > MAX_SCRIPT_LENGTH) {
            result.error("INVALID_SCRIPT", "音源脚本为空或超过 2 MB");
            return;
        }
        disposeRuntime("音源已切换");
        pendingLoad = result;
        scriptThread = new HandlerThread("MusicSourceQuickJS");
        scriptThread.start();
        scriptHandler = new Handler(scriptThread.getLooper());
        scriptHandler.post(() -> createRuntime(arguments, script));
    }

    /** 解析播放地址。result.success({url,fileName}) / error。 */
    public void resolve(Map<String, Object> arguments, Result result) {
        Handler handler = scriptHandler;
        if (handler == null || jsContext == null) {
            result.error("NO_SOURCE", "请先导入并启用音源");
            return;
        }
        String requestId = UUID.randomUUID().toString();
        pendingResolves.put(requestId, result);
        JSONObject payload = new JSONObject(arguments);
        try {
            payload.put("requestId", requestId);
        } catch (Exception error) {
            pendingResolves.remove(requestId);
            result.error("INVALID_REQUEST", messageOf(error));
            return;
        }
        handler.post(() -> callJs("resolve", payload.toString()));
    }

    /** 宿主完成 httpRequest 后交回响应/错误。 */
    public void httpResponse(Map<String, Object> arguments) {
        postToScript("httpResponse", new JSONObject(arguments).toString());
    }

    /** 销毁运行时（音源切换/Activity 销毁时调用）。 */
    public void dispose() {
        disposeRuntime("音源运行时已关闭");
    }

    private void createRuntime(Map<String, Object> arguments, String script) {
        try {
            QuickJSLoader.init();
            jsContext = QuickJSContext.create();
            jsContext.setConsole(new MusicSourceConsole(this::sendLog));
            installNativeFunctions(jsContext);
            jsContext.evaluate(readAsset("music_source_preload.js"));
            JSONObject metadata = new JSONObject();
            for (String key : new String[]{
                "id", "name", "description", "author", "homepage", "version", "sourceKey"
            }) {
                metadata.put(key, stringValue(arguments.get(key)));
            }
            metadata.put("rawScript", script);
            jsContext.getGlobalObject()
                .getJSFunction("music_source_setup")
                .call(metadata.toString());
            jsContext.evaluate(script);
        } catch (Throwable error) {
            failLoad(messageOf(error));
        }
    }

    private void installNativeFunctions(QuickJSContext context) {
        context.getGlobalObject().setProperty("__music_source_native_call__", args -> {
            handleScriptAction(stringValue(args[0]), stringValue(args[1]));
            return null;
        });
        context.getGlobalObject().setProperty("__music_source_md5__", args ->
            safeNative(() -> MusicSourceCrypto.md5(stringValue(args[0])))
        );
        context.getGlobalObject().setProperty("__music_source_bytes_to_b64__", args ->
            safeNative(() -> MusicSourceCrypto.bytesToBase64(stringValue(args[0])))
        );
        context.getGlobalObject().setProperty("__music_source_b64_to_bytes__", args ->
            safeNative(() -> MusicSourceCrypto.base64ToBytes(stringValue(args[0])))
        );
        context.getGlobalObject().setProperty("__music_source_aes_encrypt__", args ->
            safeNative(() -> MusicSourceCrypto.aesEncrypt(
                stringValue(args[0]),
                stringValue(args[1]),
                stringValue(args[2]),
                stringValue(args[3])
            ))
        );
        context.getGlobalObject().setProperty("__music_source_rsa_encrypt__", args ->
            safeNative(() -> MusicSourceCrypto.rsaEncrypt(
                stringValue(args[0]),
                stringValue(args[1]),
                stringValue(args[2])
            ))
        );
        context.getGlobalObject().setProperty("__music_source_set_timeout__", args -> {
            int id = ((Number) args[0]).intValue();
            long delay = Math.max(0, Math.min(((Number) args[1]).longValue(), 60_000));
            Runnable timer = () -> {
                timers.remove(id);
                postToScript("timeout", String.valueOf(id));
            };
            timers.put(id, timer);
            mainHandler.postDelayed(timer, delay);
            return null;
        });
        context.getGlobalObject().setProperty("__music_source_clear_timeout__", args -> {
            int id = ((Number) args[0]).intValue();
            Runnable timer = timers.remove(id);
            if (timer != null) mainHandler.removeCallbacks(timer);
            return null;
        });
    }

    private void handleScriptAction(String action, String data) {
        try {
            JSONObject payload = data.isEmpty() ? new JSONObject() : new JSONObject(data);
            switch (action) {
                case "init":
                    if (!payload.optBoolean("status")) {
                        failLoad(payload.optString("error", "音源初始化失败"));
                    } else {
                        completeLoad(jsonValue(payload.optJSONObject("info")));
                    }
                    break;
                case "resolveResult":
                    completeResolve(payload);
                    break;
                case "httpRequest":
                    sendEvent("httpRequest", payload);
                    break;
                case "httpCancel":
                    sendEvent("httpCancel", payload);
                    break;
                case "updateAlert":
                    sendEvent("updateAlert", payload);
                    break;
                case "log":
                    sendEvent("log", payload);
                    break;
                default:
                    sendLog("warn", "Unknown source action: " + action);
            }
        } catch (Throwable error) {
            sendLog("error", messageOf(error));
        }
    }

    private void completeResolve(JSONObject payload) {
        String requestId = payload.optString("requestId");
        Result result = pendingResolves.remove(requestId);
        if (result == null) return;
        if (!payload.optBoolean("status")) {
            postError(result, "RESOLVE_FAILED", payload.optString("error", "音源解析失败"));
            return;
        }
        Map<String, Object> response = new HashMap<>();
        response.put("url", payload.optString("url"));
        if (payload.has("fileName") && !payload.isNull("fileName")) {
            String fileName = payload.optString("fileName", "").trim();
            if (!fileName.isEmpty()
                && !fileName.equalsIgnoreCase("null")
                && !fileName.equalsIgnoreCase("undefined")) {
                response.put("fileName", fileName);
            }
        }
        postSuccess(result, response);
    }

    private void completeLoad(Object info) {
        Result result = pendingLoad;
        pendingLoad = null;
        if (result != null) postSuccess(result, info);
    }

    private void failLoad(String message) {
        Result result = pendingLoad;
        pendingLoad = null;
        if (result != null) postError(result, "LOAD_FAILED", message);
    }

    private void callJs(String action, String data) {
        try {
            if (jsContext == null) return;
            jsContext.getGlobalObject()
                .getJSFunction("__music_source_handle__")
                .call(action, data);
        } catch (Throwable error) {
            sendLog("error", messageOf(error));
        }
    }

    private void postToScript(String action, String data) {
        Handler handler = scriptHandler;
        if (handler != null) handler.post(() -> callJs(action, data));
    }

    private void disposeRuntime(String reason) {
        failLoad(reason);
        for (Map.Entry<String, Result> entry : pendingResolves.entrySet()) {
            postError(entry.getValue(), "RUNTIME_DISPOSED", reason);
        }
        pendingResolves.clear();
        for (Runnable timer : timers.values()) mainHandler.removeCallbacks(timer);
        timers.clear();
        Handler handler = scriptHandler;
        QuickJSContext contextToDestroy = jsContext;
        jsContext = null;
        scriptHandler = null;
        if (handler != null && contextToDestroy != null) {
            handler.post(() -> {
                try {
                    contextToDestroy.destroy();
                } catch (Throwable ignored) {}
            });
        }
        HandlerThread thread = scriptThread;
        scriptThread = null;
        if (thread != null) thread.quitSafely();
    }

    private String readAsset(String name) throws Exception {
        try (InputStream input = context.getAssets().open(name)) {
            byte[] bytes = new byte[input.available()];
            int count = input.read(bytes);
            if (count <= 0) throw new IllegalStateException("预加载脚本为空");
            return new String(bytes, 0, count, StandardCharsets.UTF_8);
        }
    }

    private void sendLog(String level, String message) {
        if (listener != null) listener.onLog(level,
            message.length() > 2000 ? message.substring(0, 2000) : message);
    }

    private void sendEvent(String type, JSONObject payload) {
        Object converted = jsonValue(payload);
        if (!(converted instanceof Map)) return;
        @SuppressWarnings("unchecked")
        Map<String, Object> event = new HashMap<>((Map<String, Object>) converted);
        event.put("type", type);
        mainHandler.post(() -> {
            if (listener != null) listener.onEvent(type, event);
        });
    }

    private void postSuccess(Result result, Object value) {
        mainHandler.post(() -> result.success(value));
    }

    private void postError(Result result, String code, String message) {
        mainHandler.post(() -> result.error(code, message));
    }

    private Object jsonValue(Object raw) {
        if (raw == null || raw == JSONObject.NULL) return null;
        if (raw instanceof JSONObject) {
            JSONObject object = (JSONObject) raw;
            Map<String, Object> result = new HashMap<>();
            for (java.util.Iterator<String> it = object.keys(); it.hasNext();) {
                String key = it.next();
                result.put(key, jsonValue(object.opt(key)));
            }
            return result;
        }
        if (raw instanceof JSONArray) {
            JSONArray array = (JSONArray) raw;
            List<Object> result = new ArrayList<>();
            for (int index = 0; index < array.length(); index++) {
                result.add(jsonValue(array.opt(index)));
            }
            return result;
        }
        return raw;
    }

    private static String stringValue(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String messageOf(Throwable error) {
        String message = error.getMessage();
        return message == null || message.isEmpty() ? error.getClass().getSimpleName() : message;
    }

    private interface NativeOperation {
        String run() throws Exception;
    }

    private static String safeNative(NativeOperation operation) {
        try {
            return operation.run();
        } catch (Exception error) {
            return "";
        }
    }
}
