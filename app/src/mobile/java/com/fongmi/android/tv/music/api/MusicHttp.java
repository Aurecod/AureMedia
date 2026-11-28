package com.fongmi.android.tv.music.api;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 音乐模块自带的最小 HTTP 客户端 —— 不依赖点播的网络层，模块内部闭环。
 * 同步调用，需在子线程使用（UI 层统一用 MusicNet.run 切线程）。
 */
public final class MusicHttp {

    private static final String UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/122.0.0.0 Mobile Safari/537.36";

    private MusicHttp() { }

    /** GET，返回响应体文本（空响应返回 ""） */
    public static String get(String url) {
        return get(url, null);
    }

    /** GET，带附加请求头 */
    public static String get(String url, Map<String, String> headers) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(25000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", UA);
            c.setRequestProperty("Accept", "*/*");
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) {
                    if (e.getKey() != null && e.getValue() != null) {
                        c.setRequestProperty(e.getKey(), e.getValue());
                    }
                }
            }
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) return "";
            return read(c.getInputStream());
        } catch (Exception e) {
            return "";
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** 原始 GET（不处理状态码，用于 302 探测播放地址） */
    public static String getRaw(String url) {
        return get(url);
    }

    /** 拼 query（key 与 value 分别 URLEncode） */
    public static String query(String base, String... kv) {
        StringBuilder sb = new StringBuilder(base);
        sb.append(base.contains("?") ? '&' : '?');
        boolean first = !base.contains("?");
        for (int i = 0; i + 1 < kv.length; i += 2) {
            if (!first) sb.append('&');
            first = false;
            sb.append(enc(kv[i])).append('=').append(enc(kv[i + 1]));
        }
        return sb.toString();
    }

    public static String enc(String v) {
        try {
            return URLEncoder.encode(v == null ? "" : v, "UTF-8");
        } catch (Exception e) {
            return v == null ? "" : v;
        }
    }

    /** 列表转逗号分隔的 id 串 */
    public static String joinIds(List<?> ids) {
        StringBuilder sb = new StringBuilder();
        for (Object o : ids) {
            if (sb.length() > 0) sb.append(',');
            sb.append(o);
        }
        return sb.toString();
    }

    private static String read(InputStream in) {
        if (in == null) return "";
        StringBuilder sb = new StringBuilder();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        try {
            char[] buf = new char[4096];
            int n;
            while ((n = r.read(buf)) > 0) sb.append(buf, 0, n);
        } catch (Exception ignored) {
        } finally {
            try {
                r.close();
            } catch (Exception ignored) {
            }
        }
        return sb.toString();
    }
}
