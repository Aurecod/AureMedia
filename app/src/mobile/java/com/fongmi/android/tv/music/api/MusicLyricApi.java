package com.fongmi.android.tv.music.api;

import com.fongmi.android.tv.music.model.LyricInfo;
import com.fongmi.android.tv.music.model.MusicInfo;
import com.fongmi.android.tv.music.model.MusicSource;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ★ 歌词统一入口（6 平台，对齐 CyShineMusic MusicSdkAggregator.getLyric）。
 * wy=网易云（song/lyric）、kw=酷我（songinfoandlrc JSON）、kg=酷狗（search+download lrc）、
 * tx=QQ（fcg_query_lyric_new base64）、mg=咪咕（meta.lrcUrl 直读）、qs=汽水（luna track_v2 KRC）。
 */
public final class MusicLyricApi {

    public interface Callback {
        void onResult(LyricInfo lyric);
        void onError(String message);
    }

    private MusicLyricApi() {}

    public static void getLyric(MusicInfo info, Callback callback) {
        if (info == null || info.source == null) { callback.onError("无歌曲信息"); return; }
        switch (info.source) {
            case WY: wy(info, callback); break;
            case KW: kw(info, callback); break;
            case KG: kg(info, callback); break;
            case TX: tx(info, callback); break;
            case MG: mg(info, callback); break;
            case QS: qs(info, callback); break;
            // ★ Apple Music（栖弦 v1.1.4）：ikun /music/lyric、聆澜 /api/music/lyric
            case AM:
                AppleMusicApi.getLyric(com.fongmi.android.tv.App.get(), info,
                    new AppleMusicApi.LyricCallback() {
                        @Override public void onResult(LyricInfo lyric) { callback.onResult(lyric); }
                        @Override public void onError(String message) { callback.onError(message); }
                    });
                break;
            default: callback.onError("不支持的歌词平台"); break;
        }
    }

    // ---- 网易云（对齐 NeteaseLyricApi / wy_sdk.getLyric） ----

    private static void wy(MusicInfo info, Callback callback) {
        String songId = String.valueOf(info.id);
        String url = "https://music.163.com/api/song/lyric?id=" + songId + "&lv=-1&kv=-1&tv=-1";
        Map<String, String> headers = new HashMap<>();
        headers.put("Referer", "https://music.163.com/");
        MusicNet.get(url, headers, new MusicNet.Callback() {
            @Override public void onResult(JSONObject json) {
                LyricInfo lyric = new LyricInfo();
                JSONObject lrc = json.optJSONObject("lrc");
                lyric.lyric = lrc == null ? "" : lrc.optString("lyric", "");
                JSONObject tlyric = json.optJSONObject("tlyric");
                lyric.tlyric = tlyric == null ? null : tlyric.optString("lyric", "");
                lyric.parse(lyric.lyric);
                callback.onResult(lyric);
            }
            @Override public void onError(String message) { callback.onError(message); }
        });
    }

    // ---- 酷我（songinfoandlrc JSON，对齐 kw_sdk.getLyric 回退路径） ----

    private static void kw(MusicInfo info, Callback callback) {
        String songId = String.valueOf(info.meta == null ? info.id : firstNonEmpty(info.meta.songId, info.id));
        String url = "http://m.kuwo.cn/newh5/singles/songinfoandlrc?musicId=" + songId;
        Map<String, String> headers = new HashMap<>();
        headers.put("Referer", "http://m.kuwo.cn/");
        MusicNet.get(url, headers, new MusicNet.Callback() {
            @Override public void onResult(JSONObject json) {
                try {
                    JSONObject data = json.optJSONObject("data");
                    JSONArray list = data == null ? null : data.optJSONArray("lrclist");
                    if (list == null || list.length() == 0) { callback.onError("酷我歌词为空"); return; }
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < list.length(); i++) {
                        JSONObject item = list.optJSONObject(i);
                        if (item == null) continue;
                        String time = item.optString("time", "");
                        String line = item.optString("lineLyric", "");
                        if (!line.isEmpty()) sb.append('[').append(time).append(']').append(line).append('\n');
                    }
                    LyricInfo lyric = new LyricInfo();
                    lyric.lyric = sb.toString();
                    lyric.parse(lyric.lyric);
                    callback.onResult(lyric);
                } catch (Exception e) { callback.onError("酷我歌词解析失败"); }
            }
            @Override public void onError(String message) { callback.onError(message); }
        });
    }

    // ---- 酷狗（search + download，lrc 路径，对齐 kg_sdk.getLyric） ----

    private static void kg(MusicInfo info, Callback callback) {
        String hash = info.meta == null ? null : info.meta.hash;
        if (hash == null || hash.isEmpty()) { callback.onError("酷狗歌词缺少 hash"); return; }
        String keyword = encode(info.name == null ? "" : info.name);
        String searchUrl = "http://lyrics.kugou.com/search?ver=1&man=yes&client=pc"
            + "&keyword=" + keyword + "&hash=" + hash + "&timelength=" + kgSeconds(info.interval)
            + "&lrctxt=1";
        Map<String, String> headers = new HashMap<>();
        headers.put("Referer", "http://www.kugou.com/");
        MusicNet.get(searchUrl, headers, new MusicNet.Callback() {
            @Override public void onResult(JSONObject json) {
                JSONArray candidates = json.optJSONArray("candidates");
                JSONObject candidate = candidates == null || candidates.length() == 0
                    ? null : candidates.optJSONObject(0);
                if (candidate == null) { callback.onError("酷狗歌词未找到"); return; }
                String id = candidate.optString("id", "");
                String accesskey = candidate.optString("accesskey", "");
                if (id.isEmpty() || accesskey.isEmpty()) { callback.onError("酷狗歌词缺少 id/accesskey"); return; }
                // 优先 lrc（纯文本，无需 krc 解码）；krc 携带翻译/罗马音，暂用 lrc 兜底
                String dl = "http://lyrics.kugou.com/download?ver=1&client=pc"
                    + "&id=" + id + "&accesskey=" + accesskey + "&fmt=lrc&charset=utf8";
                MusicNet.get(dl, headers, new MusicNet.Callback() {
                    @Override public void onResult(JSONObject djson) {
                        String content = djson.optString("content", "");
                        if (content.isEmpty()) { callback.onError("酷狗歌词内容为空"); return; }
                        try {
                            String lrc = new String(android.util.Base64.decode(content, android.util.Base64.DEFAULT), "UTF-8");
                            LyricInfo lyric = new LyricInfo();
                            lyric.lyric = lrc;
                            lyric.parse(lrc);
                            callback.onResult(lyric);
                        } catch (Exception e) { callback.onError("酷狗歌词解码失败"); }
                    }
                    @Override public void onError(String message) { callback.onError(message); }
                });
            }
            @Override public void onError(String message) { callback.onError(message); }
        });
    }

    // ---- QQ（fcg_query_lyric_new base64，对齐 tx_sdk._getLyricLegacy） ----

    private static void tx(MusicInfo info, Callback callback) {
        String songId = String.valueOf(info.meta == null ? info.id : firstNonEmpty(info.meta.songId, info.id));
        String url = "https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg"
            + "?songmid=" + songId + "&g_tk=5381&loginUin=0&hostUin=0&format=json"
            + "&inCharset=utf8&outCharset=utf-8&platform=yqq";
        Map<String, String> headers = new HashMap<>();
        headers.put("Referer", "https://y.qq.com/portal/player.html");
        headers.put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; WOW64) AppleWebKit/537.36 Chrome/86 Safari/537.36");
        MusicNet.get(url, headers, new MusicNet.Callback() {
            @Override public void onResult(JSONObject json) {
                try {
                    if (json.optInt("code", -1) != 0 || json.isNull("lyric")) {
                        callback.onError("QQ歌词失败"); return;
                    }
                    String lyric = new String(android.util.Base64.decode(json.optString("lyric", ""), android.util.Base64.DEFAULT), "UTF-8");
                    LyricInfo result = new LyricInfo();
                    result.lyric = lyric;
                    if (!json.isNull("trans")) {
                        result.tlyric = new String(android.util.Base64.decode(json.optString("trans", ""), android.util.Base64.DEFAULT), "UTF-8");
                    }
                    result.parse(lyric);
                    callback.onResult(result);
                } catch (Exception e) { callback.onError("QQ歌词解码失败"); }
            }
            @Override public void onError(String message) { callback.onError(message); }
        });
    }

    // ---- 咪咕（meta.lrcUrl 直读 + trcUrl 翻译，对齐 mg_sdk.getLyric） ----

    private static void mg(MusicInfo info, Callback callback) {
        String lrcUrl = info.meta == null ? null : info.meta.lrcUrl;
        if (lrcUrl == null || lrcUrl.isEmpty()) { callback.onError("咪咕歌词缺少 lrcUrl"); return; }
        Map<String, String> headers = new HashMap<>();
        headers.put("Referer", "https://app.c.nf.migu.cn/");
        headers.put("channel", "0146921");
        MusicNet.getText(lrcUrl, headers, new MusicNet.TextCallback() {
            @Override public void onResult(String text) {
                LyricInfo lyric = new LyricInfo();
                lyric.lyric = text == null ? "" : text;
                lyric.parse(lyric.lyric);
                String trcUrl = info.meta == null ? null : info.meta.trcUrl;
                if (trcUrl != null && !trcUrl.isEmpty()) {
                    MusicNet.getText(trcUrl, null, new MusicNet.TextCallback() {
                        @Override public void onResult(String trc) { lyric.tlyric = trc; callback.onResult(lyric); }
                        @Override public void onError(String message) { callback.onResult(lyric); }
                    });
                } else {
                    callback.onResult(lyric);
                }
            }
            @Override public void onError(String message) { callback.onError(message); }
        });
    }

    // ---- 汽水（luna track_v2 → KRC 转 LRC，对齐 qs_sdk.getLyric + QsLyric.parse） ----

    private static void qs(MusicInfo info, Callback callback) {
        String trackId = String.valueOf(info.meta == null ? info.id : firstNonEmpty(info.meta.songId, info.id));
        Map<String, String> headers = new HashMap<>();
        headers.put("Referer", "https://music.163.com/");
        // 汽水走 luna/h5 端点
        String luna = "https://music.qishui.com/luna/h5/track_v2?track_id=" + trackId + "&device_platform=web";
        MusicNet.get(luna, headers, new MusicNet.Callback() {
            @Override public void onResult(JSONObject json) {
                try {
                    JSONObject lyric = json.optJSONObject("lyric");
                    if (lyric == null) { callback.onError("汽水歌词失败"); return; }
                    String content = lyric.optString("content", "");
                    LyricInfo result = qsParseKrc(content);
                    JSONObject trans = lyric.optJSONObject("translations");
                    if (trans != null) {
                        JSONObject cn = trans.optJSONObject("cn");
                        if (cn != null) {
                            String t = qsPlainKrc(cn.optString("content", ""));
                            result.tlyric = t.isEmpty() ? null : t;
                        }
                    }
                    result.parse(result.lyric);
                    callback.onResult(result);
                } catch (Exception e) { callback.onError("汽水歌词解析失败"); }
            }
            @Override public void onError(String message) { callback.onError(message); }
        });
    }

    /** 汽水 KRC：`[start,dur]<w1,d1,?>...` → 纯 LRC（去词内时间，仅保留行时间戳+文本）。 */
    private static LyricInfo qsParseKrc(String content) {
        LyricInfo lyric = new LyricInfo();
        if (content == null || content.trim().isEmpty()) { lyric.lyric = ""; return lyric; }
        StringBuilder sb = new StringBuilder();
        for (String raw : content.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            Matcher head = KRC_HEAD.matcher(line);
            if (head.find()) {
                long startMs = Long.parseLong(head.group(1));
                String body = line.substring(head.end());
                String text = body.replaceAll("<\\d+,\\d+(?:,\\d+)?>", "").trim();
                if (text.isEmpty()) continue;
                sb.append(timestamp(startMs)).append(text).append('\n');
            } else if (LRC_HEAD.matcher(line).find()) {
                sb.append(line).append('\n');
            }
        }
        lyric.lyric = sb.toString();
        return lyric;
    }

    /** 汽水翻译块（纯文本 LRC）。 */
    private static String qsPlainKrc(String content) {
        if (content == null || content.trim().isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String raw : content.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            Matcher head = KRC_HEAD.matcher(line);
            if (head.find()) {
                String body = line.substring(head.end()).replaceAll("<\\d+,\\d+(?:,\\d+)?>", "").trim();
                if (body.isEmpty()) continue;
                sb.append(timestamp(Long.parseLong(head.group(1)))).append(body).append('\n');
            } else if (LRC_HEAD.matcher(line).find()) {
                sb.append(line).append('\n');
            }
        }
        return sb.toString();
    }

    private static final Pattern KRC_HEAD = Pattern.compile("^\\[(\\d+),(\\d+)\\]");
    private static final Pattern LRC_HEAD = Pattern.compile("^\\[\\d{1,3}(?::\\d{1,3}){0,2}(?:\\.\\d{1,3})?\\]");

    private static String timestamp(long ms) {
        long m = ms / 60000, s = ms / 1000 % 60, milli = ms % 1000;
        return String.format("[%02d:%02d.%03d]", m, s, milli);
    }

    // ---- 工具 ----

    private static Object firstNonEmpty(Object a, Object b) {
        return (a == null || String.valueOf(a).isEmpty()) ? b : a;
    }

    private static String encode(String s) {
        try { return java.net.URLEncoder.encode(s, "UTF-8"); }
        catch (Exception e) { return s; }
    }

    private static int kgSeconds(String interval) {
        if (interval == null || interval.isEmpty()) return 0;
        int total = 0;
        for (String part : interval.split(":")) {
            try { total = total * 60 + Integer.parseInt(part.trim()); }
            catch (NumberFormatException ignored) { }
        }
        return total;
    }
}
