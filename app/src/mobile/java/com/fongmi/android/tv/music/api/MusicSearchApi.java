package com.fongmi.android.tv.music.api;

import android.content.Context;
import android.util.Base64;

import com.fongmi.android.tv.music.model.MusicInfo;
import com.fongmi.android.tv.music.model.MusicMeta;
import com.fongmi.android.tv.music.model.MusicSource;
import com.fongmi.android.tv.music.model.Quality;
import com.fongmi.android.tv.music.model.QualityOption;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ★ 按平台分发的真实搜索（对齐栖弦各 *_sdk.search）。
 *
 * - wy：music.163.com/api/search/get/web（歌曲）
 * - kg：songsearch.kugou.com/song_search_v2
 * - kw：search.kuwo.cn/r.s
 * - mg：jadeite.migu.cn/music_search/v3/search/searchAll（带签名头）
 * - tx：u.y.qq.com/cgi-bin/musics.fcg（zzc 签名）
 * - am：Apple Music（AppleMusicApi，需卡密）
 * - qs：暂未接入（明确报错，不再静默回退网易）
 */
public final class MusicSearchApi {

    public interface Callback {
        void onResult(List<MusicInfo> songs, int total, boolean hasMore);
        void onError(String message);
    }

    private MusicSearchApi() {}

    public static void search(Context ctx, String source, String keyword,
                              int page, int limit, Callback cb) {
        String code = source == null ? "wy" : source;
        switch (code) {
            case "wy": wy(keyword, page, limit, cb); break;
            case "kg": kg(keyword, page, limit, cb); break;
            case "kw": kw(keyword, page, limit, cb); break;
            case "mg": mg(keyword, page, limit, cb); break;
            case "tx": tx(keyword, page, limit, cb); break;
            case "am": AppleMusicApi.search(ctx, "song", keyword, page, limit,
                new AppleMusicApi.Callback() {
                    @Override public void onResult(List<MusicInfo> songs, int total, boolean more) {
                        cb.onResult(songs, total, more);
                    }
                    @Override public void onError(String message) { cb.onError(message); }
                }); break;
            case "qs": cb.onError("汽水音乐搜索暂未接入，请切换其它平台"); break;
            default: cb.onError("不支持的搜索平台"); break;
        }
    }

    // ---------------- 网易云 ----------------

    private static void wy(String keyword, int page, int limit, Callback cb) {
        String url = "https://music.163.com/api/search/get/web?s=" + enc(keyword)
            + "&type=1&offset=" + ((page - 1) * limit) + "&limit=" + limit;
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Referer", "https://music.163.com/");
        MusicNet.get(url, headers, new MusicNet.Callback() {
            @Override public void onResult(JSONObject json) {
                try {
                    if (json.optInt("code", -1) != 200) {
                        cb.onError("网易云搜索暂时不可用");
                        return;
                    }
                    JSONObject result = json.optJSONObject("result");
                    JSONArray songs = result == null ? null : result.optJSONArray("songs");
                    List<MusicInfo> list = new ArrayList<>();
                    if (songs != null) {
                        for (int i = 0; i < songs.length(); i++) {
                            MusicInfo info = NeteaseApi.parseSong(songs.optJSONObject(i));
                            if (info != null) list.add(info);
                        }
                    }
                    int total = result == null ? 0 : result.optInt("songCount", 0);
                    cb.onResult(list, total, list.size() >= limit);
                } catch (Exception e) {
                    cb.onError(e.getMessage());
                }
            }
            @Override public void onError(String message) { cb.onError(message); }
        });
    }

    // ---------------- 酷狗 ----------------

    private static void kg(String keyword, int page, int limit, Callback cb) {
        String url = "https://songsearch.kugou.com/song_search_v2?keyword=" + enc(keyword)
            + "&page=" + page + "&pagesize=" + limit + "&userid=0&clientver="
            + "&platform=WebFilter&filter=2&iscorrection=1&privilege_filter=0&area_code=1";
        MusicNet.get(url, null, new MusicNet.Callback() {
            @Override public void onResult(JSONObject body) {
                try {
                    if (body.optInt("error_code", -1) != 0) {
                        cb.onError("酷狗搜索暂时不可用");
                        return;
                    }
                    JSONObject data = body.optJSONObject("data");
                    JSONArray lists = data == null ? null : data.optJSONArray("lists");
                    List<MusicInfo> out = new ArrayList<>();
                    java.util.Set<String> seen = new java.util.HashSet<>();
                    if (lists != null) {
                        for (int i = 0; i < lists.length(); i++) {
                            JSONObject item = lists.optJSONObject(i);
                            if (item == null) continue;
                            collectKg(item, seen, out);
                            JSONArray grp = item.optJSONArray("Grp");
                            if (grp != null) {
                                for (int j = 0; j < grp.length(); j++) {
                                    JSONObject g = grp.optJSONObject(j);
                                    if (g != null) collectKg(g, seen, out);
                                }
                            }
                        }
                    }
                    cb.onResult(out, out.size(), out.size() >= limit);
                } catch (Exception e) {
                    cb.onError("酷狗搜索解析失败");
                }
            }
            @Override public void onError(String message) { cb.onError(message); }
        });
    }

    private static void collectKg(JSONObject raw, java.util.Set<String> seen,
                                  List<MusicInfo> out) {
        String hash = raw.optString("FileHash", "");
        String audioId = raw.optString("Audioid", "");
        String key = audioId + "_" + hash;
        if (hash.isEmpty() || !seen.add(key)) return;
        MusicInfo info = new MusicInfo();
        info.id = hash;
        info.name = raw.optString("SongName", "");
        info.singer = raw.optString("SingerName", "");
        info.source = MusicSource.KG;
        info.interval = fmt(raw.optLong("Duration", 0));
        MusicMeta meta = new MusicMeta();
        meta.songId = hash;
        meta.hash = hash;
        meta.albumName = raw.optString("AlbumName", "");
        meta.albumId = raw.optString("AlbumID", "");
        meta.picUrl = raw.optString("AlbumImage", "");
        info.meta = meta;
        if (info.name.isEmpty()) return;
        out.add(info);
    }

    // ---------------- 酷我 ----------------

    private static void kw(String keyword, int page, int limit, Callback cb) {
        String url = "https://search.kuwo.cn/r.s?client=kt&all=" + enc(keyword)
            + "&pn=" + (page - 1) + "&rn=" + limit + "&uid=794762570"
            + "&ver=kwplayer_ar_9.2.2.1&vipver=1&show_copyright_off=1&newver=1"
            + "&ft=music&cluster=0&strategy=2012&encoding=utf8&rformat=json"
            + "&vermerge=1&mobi=1&issubtitle=1";
        MusicNet.get(url, null, new MusicNet.Callback() {
            @Override public void onResult(JSONObject body) {
                try {
                    JSONArray list = body.optJSONArray("abslist");
                    List<MusicInfo> out = new ArrayList<>();
                    if (list != null) {
                        for (int i = 0; i < list.length(); i++) {
                            JSONObject info = list.optJSONObject(i);
                            if (info == null) continue;
                            String rid = info.optString("MUSICRID", "");
                            if (rid.isEmpty()) continue;
                            MusicInfo m = new MusicInfo();
                            m.id = rid.replaceFirst("^MUSIC_", "");
                            m.name = info.optString("SONGNAME", "");
                            m.singer = info.optString("ARTIST", "");
                            m.source = MusicSource.KW;
                            m.interval = fmt(info.optLong("DURATION", 0));
                            MusicMeta meta = new MusicMeta();
                            meta.songId = m.id;
                            meta.albumName = info.optString("ALBUM", "");
                            meta.albumId = info.optString("ALBUMID", "");
                            String pic = info.optString("web_albumpic_short", "");
                            meta.picUrl = pic.isEmpty() ? null
                                : "https://img1.kuwo.cn/star/albumcover/500" + pic;
                            m.meta = meta;
                            if (!m.name.isEmpty()) out.add(m);
                        }
                    }
                    cb.onResult(out, out.size(), out.size() >= limit);
                } catch (Exception e) {
                    cb.onError("酷我搜索解析失败");
                }
            }
            @Override public void onError(String message) { cb.onError(message); }
        });
    }

    // ---------------- 咪咕 ----------------

    private static void mg(String keyword, int page, int limit, Callback cb) {
        long time = System.currentTimeMillis();
        String url = "https://jadeite.migu.cn/music_search/v3/search/searchAll?isCorrect=0"
            + "&isCopyright=1&searchSwitch=%7B%22song%22%3A1%2C%22album%22%3A0%2C"
            + "%22singer%22%3A0%2C%22tagSong%22%3A1%2C%22mvSong%22%3A0%2C"
            + "%22bestShow%22%3A1%2C%22songlist%22%3A0%2C%22lyricSong%22%3A0%7D"
            + "&pageSize=" + limit + "&text=" + enc(keyword) + "&pageNo=" + page
            + "&sort=0&sid=USS";
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("User-Agent", "Mozilla/5.0 (Linux; Android 12; Mobile)");
        headers.put("timestamp", String.valueOf(time));
        headers.put("X-UP-TRACE", String.valueOf(time));
        headers.put("sign", mgSign(time, keyword));
        MusicNet.get(url, headers, new MusicNet.Callback() {
            @Override public void onResult(JSONObject body) {
                try {
                    if (!"000000".equals(body.optString("code", ""))) {
                        cb.onError(body.optString("info", "咪咕搜索暂时不可用"));
                        return;
                    }
                    JSONObject result = body.optJSONObject("songResultData");
                    JSONArray groups = result == null ? null : result.optJSONArray("resultList");
                    List<MusicInfo> out = new ArrayList<>();
                    java.util.Set<String> seen = new java.util.HashSet<>();
                    if (groups != null) {
                        for (int i = 0; i < groups.length(); i++) {
                            JSONArray group = groups.optJSONArray(i);
                            if (group == null) continue;
                            for (int j = 0; j < group.length(); j++) {
                                JSONObject d = group.optJSONObject(j);
                                if (d == null) continue;
                                String cid = d.optString("copyrightId", "");
                                if (cid.isEmpty() || !seen.add(cid)) continue;
                                MusicInfo m = new MusicInfo();
                                m.id = d.optString("songId", cid);
                                m.name = d.optString("songName", d.optString("title", ""));
                                m.singer = d.optString("singerName", d.optString("artist", ""));
                                m.source = MusicSource.MG;
                                m.interval = fmt(d.optLong("duration", 0) / 1000);
                                MusicMeta meta = new MusicMeta();
                                meta.songId = m.id;
                                meta.copyrightId = cid;
                                meta.albumName = d.optString("albumName", "");
                                meta.albumId = d.optString("albumId", "");
                                meta.picUrl = d.optString("cover", "");
                                m.meta = meta;
                                if (!m.name.isEmpty()) out.add(m);
                            }
                        }
                    }
                    cb.onResult(out, out.size(), out.size() >= limit);
                } catch (Exception e) {
                    cb.onError("咪咕搜索解析失败");
                }
            }
            @Override public void onError(String message) { cb.onError(message); }
        });
    }

    private static String mgSign(long timestamp, String keyword) {
        try {
            String raw = timestamp + "5f3d9e2a8b1c4d6e7f0a2b3c4d5e6f70" + keyword;
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] d = md.digest(raw.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : d) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    // ---------------- QQ 音乐 ----------------

    private static final int[] TX_PART1 = {23, 14, 6, 36, 16, 40, 7, 19};
    private static final int[] TX_PART2 = {16, 1, 32, 12, 19, 27, 8, 5};
    private static final int[] TX_SCRAMBLE = {
        89, 39, 179, 150, 218, 82, 58, 252, 177, 52, 186, 123, 120, 64, 242, 133,
        143, 161, 121, 179
    };

    private static void tx(String keyword, int page, int limit, Callback cb) {
        try {
            JSONObject data = new JSONObject();
            JSONObject comm = new JSONObject();
            comm.put("ct", "11");
            comm.put("cv", "14090508");
            comm.put("v", "14090508");
            comm.put("tmeAppID", "qqmusic");
            comm.put("phonetype", "EBG-AN10");
            comm.put("deviceScore", "553.47");
            comm.put("devicelevel", "50");
            comm.put("newdevicelevel", "20");
            comm.put("rom", "HuaWei/EMOTION/EmotionUI_14.2.0");
            comm.put("os_ver", "12");
            comm.put("OpenUDID", "0");
            comm.put("OpenUDID2", "0");
            comm.put("QIMEI36", "0");
            comm.put("udid", "0");
            comm.put("chid", "0");
            comm.put("aid", "0");
            comm.put("oaid", "0");
            comm.put("taid", "0");
            comm.put("tid", "0");
            comm.put("wid", "0");
            comm.put("uid", "0");
            comm.put("sid", "0");
            comm.put("modeSwitch", "6");
            comm.put("teenMode", "0");
            comm.put("ui_mode", "2");
            comm.put("nettype", "1020");
            data.put("comm", comm);

            JSONObject req = new JSONObject();
            req.put("module", "music.search.SearchCgiService");
            req.put("method", "DoSearchForQQMusicMobile");
            JSONObject param = new JSONObject();
            param.put("search_type", 0);
            param.put("searchid", (int) (Math.random() * Integer.MAX_VALUE));
            param.put("query", keyword);
            param.put("page_num", page);
            param.put("num_per_page", limit);
            param.put("highlight", 0);
            param.put("nqc_flag", 0);
            param.put("multi_zhida", 0);
            param.put("cat", 2);
            param.put("grp", 1);
            param.put("sin", 0);
            param.put("sem", 0);
            req.put("param", param);
            data.put("req", req);

            String body = data.toString();
            String sign = zzcSign(body);
            Map<String, String> headers = new LinkedHashMap<>();
            headers.put("User-Agent", "QQMusic 14090508(android 12)");
            headers.put("Referer", "https://y.qq.com/");
            MusicNet.postRaw("https://u.y.qq.com/cgi-bin/musics.fcg?sign=" + sign,
                body, headers, new MusicNet.Callback() {
                    @Override public void onResult(JSONObject resp) {
                        try {
                            JSONObject reqNode = resp.optJSONObject("req");
                            JSONObject dataBody = reqNode == null ? null : reqNode.optJSONObject("data");
                            JSONArray list = null;
                            if (dataBody != null) {
                                list = dataBody.optJSONArray("item_song");
                                if (list == null) {
                                    JSONObject song = dataBody.optJSONObject("song");
                                    if (song != null) list = song.optJSONArray("list");
                                }
                            }
                            List<MusicInfo> out = new ArrayList<>();
                            if (list != null) {
                                for (int i = 0; i < list.length(); i++) {
                                    JSONObject item = list.optJSONObject(i);
                                    if (item == null) continue;
                                    JSONObject file = item.optJSONObject("file");
                                    if (file == null || file.optString("media_mid", "").isEmpty()) continue;
                                    MusicInfo m = new MusicInfo();
                                    m.id = item.optString("mid", "");
                                    m.name = item.optString("title", item.optString("name", ""));
                                    m.singer = item.optString("singer", "");
                                    m.source = MusicSource.TX;
                                    m.interval = fmt(item.optLong("interval", 0));
                                    MusicMeta meta = new MusicMeta();
                                    meta.songId = m.id;
                                    meta.strMediaMid = file.optString("media_mid", "");
                                    meta.metaId = item.optString("id", "");
                                    JSONObject album = item.optJSONObject("album");
                                    String albumMid = album == null ? "" : album.optString("mid", "");
                                    meta.albumMid = albumMid;
                                    meta.albumName = album == null ? "" : album.optString("name", "");
                                    meta.albumId = albumMid;
                                    if (!albumMid.isEmpty()) {
                                        meta.picUrl = "https://y.gtimg.cn/music/photo_new/"
                                            + "T002R500x500M000" + albumMid + ".jpg";
                                    }
                                    m.meta = meta;
                                    if (!m.name.isEmpty()) out.add(m);
                                }
                            }
                            cb.onResult(out, out.size(), out.size() >= limit);
                        } catch (Exception e) {
                            cb.onError("QQ音乐搜索解析失败");
                        }
                    }
                    @Override public void onError(String message) {
                        cb.onError("QQ音乐搜索失败，请稍后重试");
                    }
                });
        } catch (Exception e) {
            cb.onError("QQ音乐搜索失败，请稍后重试");
        }
    }

    private static String zzcSign(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] d = md.digest(text.getBytes("UTF-8"));
            StringBuilder hex = new StringBuilder();
            for (byte b : d) hex.append(String.format("%02x", b & 0xff));
            String hash = hex.toString();
            byte[] scrambled = new byte[TX_SCRAMBLE.length];
            for (int i = 0; i < TX_SCRAMBLE.length; i++) {
                int pair = Integer.parseInt(hash.substring(i * 2, i * 2 + 2), 16);
                scrambled[i] = (byte) (TX_SCRAMBLE[i] ^ pair);
            }
            String b64 = Base64.encodeToString(scrambled, Base64.NO_WRAP)
                .replaceAll("[\\\\/+=]", "");
            StringBuilder sb = new StringBuilder("zzc");
            for (int idx : TX_PART1) sb.append(hash.charAt(idx));
            sb.append(b64);
            for (int idx : TX_PART2) sb.append(hash.charAt(idx));
            return sb.toString().toLowerCase();
        } catch (Exception e) {
            return "";
        }
    }

    // ---------------- 工具 ----------------

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return s;
        }
    }

    private static String fmt(long seconds) {
        if (seconds <= 0) return "";
        long m = seconds / 60, s = seconds % 60;
        return m + ":" + String.format(java.util.Locale.US, "%02d", s);
    }
}