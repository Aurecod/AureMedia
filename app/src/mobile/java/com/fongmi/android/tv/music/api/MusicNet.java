package com.fongmi.android.tv.music.api;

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

    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build();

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
