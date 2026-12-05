package com.fongmi.android.tv.music.api;

import android.content.Context;

import com.fongmi.android.tv.music.MusicDiag;
import com.fongmi.android.tv.music.model.AppleMusicService;
import com.fongmi.android.tv.music.model.LyricInfo;
import com.fongmi.android.tv.music.model.MusicInfo;
import com.fongmi.android.tv.music.model.MusicMeta;
import com.fongmi.android.tv.music.model.MusicSource;
import com.fongmi.android.tv.music.model.Quality;
import com.fongmi.android.tv.music.model.QualityOption;
import com.fongmi.android.tv.music.store.AppleMusicCardStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ★ Apple Music 接口（对齐栖弦 core/sdk/catalog/{ikun,ceru}_apple_music_client.dart）。
 *
 * 服务：
 *  - ikun  https://c.wwwweb.top
 *      POST /app/checkAuth {authst}                     校验卡密
 *      POST /music/search {source:am,keyword,type,page,limit}
 *      POST /app/getUrl   {platform:apple,musicId,quality,authst}
 *      POST /music/lyric  {source:am,musicId}
 *    响应 {code:"200", data:[...], total, hasNext}，401/403 = 卡密失效
 *  - ceru（聆澜）https://source.shiqianjiang.cn
 *      POST /api/music/url?source=am&songId=&quality=
 *      POST /api/music/lyric {source:am,musicId}
 *    响应 {url|ttml|...}，keyEndpoint 必须同源
 *
 * 音质仅 320k / flac / hires（栖弦 _songs 只收这三档）。
 */
public final class AppleMusicApi {

    private static final String IKUN_ORIGIN = "https://c.wwwweb.top";
    private static final String CERU_ORIGIN = "https://source.shiqianjiang.cn";
    private static final long TIMEOUT_MS = 20000L;

    private AppleMusicApi() {}

    public interface Callback {
        void onResult(List<MusicInfo> songs, int total, boolean hasMore);
        void onError(String message);
    }

    public interface MediaCallback {
        void onResult(String url, String adamId, String keyEndpoint, String codec);
        void onError(String message);
    }

    public interface LyricCallback {
        void onResult(LyricInfo lyric);
        void onError(String message);
    }

    public interface SimpleCallback {
        void onOk();
        void onError(String message);
    }

    // ---------------- 搜索 ----------------

    /** type：song / album / artist。 */
    public static void search(Context ctx, String type, String keyword,
                              int page, int limit, Callback cb) {
        AppleMusicService service = AppleMusicCardStore.get(ctx).service();
        String card = AppleMusicCardStore.get(ctx).card(service);
        if (service.needsCard() && (card == null || card.isEmpty())) {
            cb.onError(AppleMusicCardStore.requiredMessage(service));
            return;
        }
        switch (service) {
            case IKUN: ikunSearch(card, type, keyword, page, limit, cb); break;
            case CERU: ceruSearch(card, type, keyword, page, limit, cb); break;
            default: cb.onError("公开目录暂不支持搜索，请在设置中导入 Apple Music 卡密"); break;
        }
    }

    private static void ikunSearch(String card, String type, String keyword,
                                   int page, int limit, Callback cb) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("source", "am");
        body.put("keyword", keyword);
        body.put("type", type);
        body.put("page", page);
        body.put("limit", limit);
        ikunPost("/music/search", body, card, new JsonCallback() {
            @Override public void onJson(JSONObject result) {
                try {
                    JSONArray rows = result.optJSONArray("data");
                    if (rows == null) {
                        cb.onError("Apple Music 搜索失败，请重试");
                        return;
                    }
                    List<MusicInfo> songs = parseSongs(rows, "song".equals(type));
                    int total = result.optInt("total", songs.size());
                    cb.onResult(songs, total, result.optBoolean("hasNext", false));
                } catch (Throwable e) {
                    cb.onError("Apple Music 搜索解析失败");
                }
            }
            @Override public void onError(String message) { cb.onError(message); }
        });
    }

    private static void ceruSearch(String card, String type, String keyword,
                                   int page, int limit, Callback cb) {
        // 聆澜无独立搜索端点时回退 ikun 风格 /music/search（同源）
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("source", "am");
        body.put("keyword", keyword);
        body.put("type", type);
        body.put("page", page);
        body.put("limit", limit);
        ceruPost("/api/music/search", body, card, new JsonCallback() {
            @Override public void onJson(JSONObject result) {
                try {
                    JSONArray rows = result.optJSONArray("data");
                    if (rows == null) rows = result.optJSONArray("songs");
                    if (rows == null) {
                        cb.onError("Apple Music 搜索失败，请重试");
                        return;
                    }
                    List<MusicInfo> songs = parseSongs(rows, "song".equals(type));
                    int total = result.optInt("total", songs.size());
                    cb.onResult(songs, total, result.optBoolean("hasNext", false));
                } catch (Throwable e) {
                    cb.onError("Apple Music 搜索解析失败");
                }
            }
            @Override public void onError(String message) { cb.onError(message); }
        });
    }

    /** 解析 data 行 → MusicInfo（对齐栖弦 _songs）。 */
    private static List<MusicInfo> parseSongs(JSONArray rows, boolean strictId) {
        List<MusicInfo> out = new ArrayList<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            if (row == null) continue;
            String id = text(row, "songId", "id");
            String name = text(row, "songName", "name", "title");
            if (id.isEmpty() || !id.matches("\\d+") || name.isEmpty()) continue;

            MusicInfo info = new MusicInfo();
            info.id = id;
            info.name = name;
            info.source = MusicSource.AM;
            String singer = text(row, "artistName", "artist");
            if (singer.isEmpty() && row.optJSONArray("artists") != null) {
                StringBuilder sb = new StringBuilder();
                JSONArray artists = row.optJSONArray("artists");
                for (int j = 0; j < artists.length(); j++) {
                    JSONObject a = artists.optJSONObject(j);
                    if (a == null) continue;
                    String n = text(a, "name");
                    if (n.isEmpty()) continue;
                    if (sb.length() > 0) sb.append('、');
                    sb.append(n);
                }
                singer = sb.toString();
            }
            info.singer = singer;
            info.interval = duration(row);

            MusicMeta meta = new MusicMeta();
            meta.songId = id;
            meta.albumName = text(row, "albumName", "album");
            meta.picUrl = text(row, "coverUrl", "cover");
            Object albumId = row.opt("albumId");
            if (albumId != null) meta.albumId = albumId;
            meta.qualitys = parseQualitys(row.optJSONObject("quality"));
            info.meta = meta;
            info.raw = new LinkedHashMap<>();
            try {
                info.raw.put("raw", row.toString());
            } catch (Throwable ignored) { }
            out.add(info);
        }
        return out;
    }

    /** 只收 320k / flac / hires（栖弦同样只保留这三档）。 */
    private static List<QualityOption> parseQualitys(JSONObject qualities) {
        List<QualityOption> list = new ArrayList<>();
        if (qualities == null) return list;
        for (String code : new String[]{"320k", "flac", "hires"}) {
            if (!qualities.has(code)) continue;
            Quality q = Quality.tryFromCode(code);
            if (q == null) continue;
            if (q != Quality.K320 && q != Quality.FLAC && q != Quality.HIRES) continue;
            QualityOption opt = new QualityOption();
            opt.type = q;
            Object v = qualities.opt(code);
            long size = 0;
            if (v instanceof JSONObject) size = ((JSONObject) v).optLong("filesize", 0);
            else if (v instanceof Number) size = ((Number) v).longValue();
            opt.size = size > 0 ? sizeFormat(size) : null;
            list.add(opt);
        }
        return list;
    }

    // ---------------- 播放地址 ----------------

    public static void getMedia(Context ctx, MusicInfo music, Quality quality,
                                MediaCallback cb) {
        AppleMusicService service = AppleMusicCardStore.get(ctx).service();
        String card = AppleMusicCardStore.get(ctx).card(service);
        if (service.needsCard() && (card == null || card.isEmpty())) {
            cb.onError(AppleMusicCardStore.requiredMessage(service));
            return;
        }
        String songId = music.meta == null || music.meta.songId == null
            ? music.id : String.valueOf(music.meta.songId);
        switch (service) {
            case IKUN: ikunMedia(card, songId, quality, cb); break;
            case CERU: ceruMedia(card, songId, quality, cb); break;
            default: cb.onError("公开目录无法播放，请在设置中导入 Apple Music 卡密"); break;
        }
    }

    private static void ikunMedia(String card, String songId, Quality quality,
                                  MediaCallback cb) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("platform", "apple");
        body.put("musicId", songId);
        body.put("quality", quality == null ? Quality.K320.getCode() : quality.getCode());
        body.put("authst", card);
        ikunPost("/app/getUrl", body, card, new JsonCallback() {
            @Override public void onJson(JSONObject result) {
                String url = text(result, "url");
                if (!url.startsWith("https://") || url.length() < 12) {
                    cb.onError("Apple Music 未返回有效播放地址");
                    return;
                }
                String adamId = text(result, "adamId");
                if (adamId.isEmpty() || !adamId.matches("\\d+")) adamId = songId;
                String key = text(result, "keyEndpoint");
                if (key.isEmpty()) key = "/music/key";
                cb.onResult(url, adamId, key, text(result, "codec"));
            }
            @Override public void onError(String message) { cb.onError(message); }
        });
    }

    private static void ceruMedia(String card, String songId, Quality quality,
                                  MediaCallback cb) {
        if (!songId.matches("\\d+")) {
            cb.onError("Apple Music 歌曲 ID 无效");
            return;
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("source", "am");
        body.put("songId", songId);
        body.put("quality", quality == null ? Quality.K320.getCode() : quality.getCode());
        ceruPost("/api/music/url", body, card, new JsonCallback() {
            @Override public void onJson(JSONObject data) {
                String url = text(data, "url", "hlsPlaylistUrl", "hls_playlist_url", "m3u8");
                if (!url.startsWith("https://")) {
                    cb.onError("聆澜未返回有效的 Apple Music 播放清单");
                    return;
                }
                String key = text(data, "keyEndpoint", "key_endpoint");
                if (key.isEmpty()) key = CERU_ORIGIN + "/api/music/key";
                else if (key.startsWith("/")) key = CERU_ORIGIN + key;
                String adamId = text(data, "adamId", "adam_id");
                if (adamId.isEmpty() || !adamId.matches("\\d+")) adamId = songId;
                Quality q = quality == null ? Quality.K320 : quality;
                String codec = text(data, "codec");
                if (codec.isEmpty()) {
                    codec = (q == Quality.K320 || q == Quality.K128) ? "aac" : "alac";
                }
                cb.onResult(url, adamId, key, codec);
            }
            @Override public void onError(String message) { cb.onError(message); }
        });
    }

    // ---------------- 歌词 ----------------

    public static void getLyric(Context ctx, MusicInfo music, LyricCallback cb) {
        AppleMusicService service = AppleMusicCardStore.get(ctx).service();
        String card = AppleMusicCardStore.get(ctx).card(service);
        if (service.needsCard() && (card == null || card.isEmpty())) {
            cb.onError(AppleMusicCardStore.requiredMessage(service));
            return;
        }
        String songId = music.meta == null || music.meta.songId == null
            ? music.id : String.valueOf(music.meta.songId);
        switch (service) {
            case IKUN: ikunLyric(card, songId, cb); break;
            case CERU: ceruLyric(card, songId, cb); break;
            default: cb.onError("公开目录不支持歌词"); break;
        }
    }

    private static void ikunLyric(String card, String songId, LyricCallback cb) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("source", "am");
        body.put("musicId", songId);
        ikunPost("/music/lyric", body, card, new JsonCallback() {
            @Override public void onJson(JSONObject result) {
                JSONObject data = result.optJSONObject("data");
                if (data == null) { cb.onResult(empty()); return; }
                LyricInfo info = empty();
                info.lyric = text(data, "lyric");
                info.tlyric = text(data, "trans");
                info.rlyric = text(data, "roma");
                info.lxlyric = convertAppleWordLyrics(text(data, "chase"));
                if (!info.lyric.isEmpty()) info.parse(info.lyric);
                cb.onResult(info);
            }
            @Override public void onError(String message) { cb.onError(message); }
        });
    }

    private static void ceruLyric(String card, String songId, LyricCallback cb) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("source", "am");
        body.put("musicId", songId);
        ceruPost("/api/music/lyric", body, card, new JsonCallback() {
            @Override public void onJson(JSONObject data) {
                String raw = text(data, "lyric", "ttml");
                LyricInfo info = empty();
                if (raw.startsWith("{")) {
                    try { raw = new JSONObject(raw).optString("lyric", raw); } catch (Throwable ignored) { }
                }
                info.lxlyric = convertAppleTtmlLyrics(raw);
                if (info.lyric.isEmpty() && !raw.startsWith("<")) info.lyric = raw;
                if (!info.lyric.isEmpty()) info.parse(info.lyric);
                cb.onResult(info);
            }
            @Override public void onError(String message) { cb.onError(message); }
        });
    }

    // ---------------- 专辑 / 艺人详情 ----------------

    public interface DetailCallback {
        void onResult(String name, String coverUrl, String creator,
                      List<MusicInfo> tracks, int trackCount);
        void onError(String message);
    }

    /** artist=false → /music/album；artist=true → /music/artist（view=songs）。 */
    public static void detail(Context ctx, String id, boolean artist, DetailCallback cb) {
        AppleMusicService service = AppleMusicCardStore.get(ctx).service();
        String card = AppleMusicCardStore.get(ctx).card(service);
        if (service.needsCard() && (card == null || card.isEmpty())) {
            cb.onError(AppleMusicCardStore.requiredMessage(service));
            return;
        }
        if (!id.matches("\\d+")) { cb.onError("Apple Music ID 无效"); return; }
        switch (service) {
            case IKUN: ikunDetail(card, id, artist, cb); break;
            case CERU: ceruDetail(card, id, artist, cb); break;
            default: cb.onError("公开目录暂不支持详情，请在设置中导入 Apple Music 卡密"); break;
        }
    }

    private static void ikunDetail(String card, String id, boolean artist,
                                   DetailCallback cb) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("source", "am");
        body.put("musicId", id);
        body.put("page", 1);
        body.put("limit", 100);
        if (artist) body.put("view", "songs");
        ikunPost(artist ? "/music/artist" : "/music/album", body, card,
            new JsonCallback() {
                @Override public void onJson(JSONObject result) {
                    JSONObject info = result.optJSONObject("info");
                    List<MusicInfo> tracks = parseSongs(
                        result.optJSONArray("data") != null
                            ? result.optJSONArray("data") : new JSONArray(), false);
                    String name = info == null ? "" : text(info, "name");
                    if (name.isEmpty()) {
                        name = "Apple Music " + (artist ? "艺人" : "专辑");
                    }
                    String cover = info == null ? "" : text(info, "coverUrl", "cover");
                    String creator = info == null ? "" : text(info, "artistName", "artist");
                    int total = result.optInt("total", tracks.size());
                    cb.onResult(name, cover, creator, tracks, total);
                }
                @Override public void onError(String message) { cb.onError(message); }
            });
    }

    private static void ceruDetail(String card, String id, boolean artist,
                                   DetailCallback cb) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("source", "am");
        body.put("musicId", id);
        body.put("page", 1);
        body.put("limit", 100);
        if (artist) body.put("view", "songs");
        ceruPost(artist ? "/api/music/artist" : "/api/music/album", body, card,
            new JsonCallback() {
                @Override public void onJson(JSONObject result) {
                    JSONObject info = result.optJSONObject("info");
                    JSONArray rows = result.optJSONArray("data");
                    if (rows == null) rows = result.optJSONArray("songs");
                    List<MusicInfo> tracks = parseSongs(rows != null ? rows : new JSONArray(), false);
                    String name = info == null ? "" : text(info, "name");
                    if (name.isEmpty()) {
                        name = "Apple Music " + (artist ? "艺人" : "专辑");
                    }
                    String cover = info == null ? "" : text(info, "coverUrl", "cover");
                    String creator = info == null ? "" : text(info, "artistName", "artist");
                    int total = result.optInt("total", tracks.size());
                    cb.onResult(name, cover, creator, tracks, total);
                }
                @Override public void onError(String message) { cb.onError(message); }
            });
    }

    // ---------------- 卡密校验 ----------------

    public static void validateCard(Context ctx, AppleMusicService service, String card,
                                    SimpleCallback cb) {
        String formatError = AppleMusicCardStore.validateFormat(service, card);
        if (formatError != null) { cb.onError(formatError); return; }
        if (service == AppleMusicService.IKUN) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("authst", card);
            ikunPost("/app/checkAuth", body, card, new JsonCallback() {
                @Override public void onJson(JSONObject result) {
                    if (result.optBoolean("valid", false)) cb.onOk();
                    else cb.onError("ikun 卡密无效或已过期");
                }
                @Override public void onError(String message) { cb.onError(message); }
            });
        } else if (service == AppleMusicService.CERU) {
            // 聆澜：解析一首目录曲验证（对齐栖弦 validateCard）
            ceruMedia(card, "535824738", Quality.K320, new MediaCallback() {
                @Override public void onResult(String url, String a, String k, String c) { cb.onOk(); }
                @Override public void onError(String message) { cb.onError(message); }
            });
        } else {
            cb.onError("公开目录无需卡密");
        }
    }

    // ---------------- HTTP ----------------

    private interface JsonCallback {
        void onJson(JSONObject json);
        void onError(String message);
    }

    private static void ikunPost(String path, Map<String, Object> body, String card,
                                 JsonCallback cb) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("X-Api-Key", card == null ? "" : card);
        MusicNet.post(IKUN_ORIGIN + path, body, headers, new MusicNet.Callback() {
            @Override public void onResult(JSONObject json) {
                String code = json.optString("code", "");
                if ("401".equals(code) || "403".equals(code)) {
                    cb.onError("ikun 卡密无效或已过期，请在设置中重新导入");
                    return;
                }
                if (!"200".equals(code)) {
                    cb.onError("Apple Music 服务请求失败，请重试或更换音质");
                    return;
                }
                cb.onJson(json);
            }
            @Override public void onError(String message) { cb.onError(message); }
        });
    }

    private static void ceruPost(String path, Map<String, Object> body, String card,
                                 JsonCallback cb) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("X-Api-Key", card == null ? "" : card);
        headers.put("Accept", "application/json");
        MusicNet.post(CERU_ORIGIN + path, body, headers, new MusicNet.Callback() {
            @Override public void onResult(JSONObject json) {
                String code = json.optString("code", "");
                if ("401".equals(code) || "403".equals(code)) {
                    cb.onError("聆澜卡密无效或已过期，请在设置中重新导入");
                    return;
                }
                if (!code.isEmpty() && !"200".equals(code) && !"0".equals(code)) {
                    cb.onError(json.optString("message", "Apple Music 服务请求失败，请重试"));
                    return;
                }
                JSONObject payload = json.optJSONObject("data");
                cb.onJson(payload != null ? payload : json);
            }
            @Override public void onError(String message) {
                MusicDiag.networkError(CERU_ORIGIN + path, message);
                cb.onError("无法连接聆澜服务，请稍后重试");
            }
        });
    }

    // ---------------- 工具 ----------------

    private static LyricInfo empty() {
        LyricInfo info = new LyricInfo();
        info.lyric = "";
        return info;
    }

    private static String text(JSONObject row, String... keys) {
        if (row == null) return "";
        for (String key : keys) {
            Object v = row.opt(key);
            if (v == null) continue;
            String s = String.valueOf(v).trim();
            if (!s.isEmpty() && !"null".equals(s)) return s;
        }
        return "";
    }

    private static String duration(JSONObject row) {
        Object raw = row.opt("durationInMillis");
        if (raw == null) raw = row.opt("duration");
        if (raw == null) return null;
        String s = String.valueOf(raw).trim();
        if (s.contains(":")) return s;
        double number;
        try { number = Double.parseDouble(s); } catch (Exception e) { return null; }
        if (!Double.isFinite(number) || number < 0) return null;
        boolean ms = row.has("durationInMillis") || number > 1000;
        long totalSec = ms ? (long) (number / 1000) : (long) number;
        long m = totalSec / 60, sec = totalSec % 60;
        return m + ":" + String.format(java.util.Locale.US, "%02d", sec);
    }

    private static String sizeFormat(long bytes) {
        if (bytes <= 0) return null;
        String[] units = {"B", "KB", "MB", "GB"};
        double size = bytes;
        int i = 0;
        while (size >= 1024 && i < units.length - 1) { size /= 1024; i++; }
        return String.format(java.util.Locale.US, "%.1f %s", size, units[i]);
    }

    /** 逐字歌词：栖弦 convertAppleWordLyrics（chase 数组 → lxlyric）。 */
    static String convertAppleWordLyrics(String chase) {
        if (chase == null || chase.isEmpty()) return "";
        try {
            JSONArray arr = new JSONArray(chase);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject w = arr.optJSONObject(i);
                if (w == null) continue;
                String t = text(w, "text", "word");
                long ms = w.optLong("time", w.optLong("startMs", 0));
                long m = ms / 60000, s = (ms % 60000) / 1000;
                sb.append('[').append(m).append(':')
                  .append(String.format(java.util.Locale.US, "%02d", s)).append('.')
                  .append(String.format(java.util.Locale.US, "%02d", (ms % 1000) / 10))
                  .append(']').append(t);
            }
            return sb.toString();
        } catch (Throwable e) {
            return "";
        }
    }

    /** TTML → lxlyric（栖弦 convertAppleTtmlLyrics 简化版）。 */
    static String convertAppleTtmlLyrics(String ttml) {
        if (ttml == null || ttml.isEmpty()) return "";
        if (!ttml.startsWith("<")) return ttml;
        StringBuilder sb = new StringBuilder();
        try {
            int idx = 0;
            while (true) {
                int p = ttml.indexOf("<p", idx);
                if (p < 0) break;
                int end = ttml.indexOf(">", p);
                if (end < 0) break;
                String tag = ttml.substring(p, end + 1);
                int close = ttml.indexOf("</p>", end);
                if (close < 0) break;
                String content = ttml.substring(end + 1, close)
                    .replaceAll("<[^>]+>", "").trim();
                String begin = attr(tag, "begin");
                if (!begin.isEmpty() && !content.isEmpty()) {
                    long ms = parseTtmlTime(begin);
                    long m = ms / 60000, s = (ms % 60000) / 1000;
                    sb.append('[').append(m).append(':')
                      .append(String.format(java.util.Locale.US, "%02d", s)).append('.')
                      .append(String.format(java.util.Locale.US, "%02d", (ms % 1000) / 10))
                      .append(']').append(content).append('\n');
                }
                idx = close + 4;
            }
        } catch (Throwable ignored) { }
        return sb.toString();
    }

    private static String attr(String tag, String name) {
        String key = name + "=\"";
        int p = tag.indexOf(key);
        if (p < 0) return "";
        int start = p + key.length();
        int end = tag.indexOf('"', start);
        return end < 0 ? "" : tag.substring(start, end);
    }

    private static long parseTtmlTime(String value) {
        try {
            if (value.contains(":")) {
                String[] parts = value.split(":");
                double sec = Double.parseDouble(parts[parts.length - 1]);
                double min = Double.parseDouble(parts[parts.length - 2]);
                long h = parts.length > 2 ? Long.parseLong(parts[parts.length - 3]) : 0;
                return h * 3600000L + (long) (min * 60000) + (long) (sec * 1000);
            }
            if (value.endsWith("s")) return (long) (Double.parseDouble(value.substring(0, value.length() - 1)) * 1000);
            return Long.parseLong(value);
        } catch (Exception e) {
            return 0;
        }
    }
}