package com.fongmi.android.tv.music.api;

import com.fongmi.android.tv.music.model.MusicInfo;
import com.fongmi.android.tv.music.model.MusicMeta;
import com.fongmi.android.tv.music.model.Quality;
import com.fongmi.android.tv.music.model.QualityOption;
import com.fongmi.android.tv.music.source.MusicSourceCrypto;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 多平台榜单详情（tx/kg/kw，对齐 CyShineMusic leaderboard_sdk._getTx/_getKg/_getKw）。
 * 各平台独立接口 + 字段映射（musicInfo 数据字段逐项对齐 parseTxTrack/KgPlaylistAdapter/KwPlaylistAdapter）。
 */
public class MusicPlatformApi {

    public interface Callback {
        void onResult(List<MusicInfo> tracks, String name, String coverUrl, String creator);
        void onError(String message);
    }

    // ---- kw AES key（对齐 leaderboard_sdk._kwKey）----
    private static final byte[] KW_KEY = {
        (byte)112, (byte)87, (byte)39, (byte)61, (byte)199, (byte)250, (byte)41,
        (byte)191, (byte)57, (byte)68, (byte)45, (byte)114, (byte)221, (byte)94,
        (byte)140, (byte)228
    };
    private static final String KW_APP_ID = "y67sprxhhpws";

    private MusicPlatformApi() {}

    public static void load(String source, String boardId, Callback callback) {
        switch (source) {
            case "tx": tx(boardId, callback); break;
            case "kg": kg(boardId, callback); break;
            case "kw": kw(boardId, callback); break;
            case "wy": NeteaseApi.playlistDetail(boardId, new NeteaseApi.MusicNetCallback() {
                @Override
                public void onTracks(List<MusicInfo> result) {
                    callback.onResult(result, "", "", "");
                }
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            }); break;
            default: callback.onError("不支持的音源平台"); break;
        }
    }

    // ---- TX ----

    private static void tx(String boardId, Callback callback) {
        Map<String, Object> request = new HashMap<>();
        Map<String, Object> toplist = new HashMap<>();
        toplist.put("module", "musicToplist.ToplistInfoServer");
        toplist.put("method", "GetDetail");
        Map<String, Object> param = new HashMap<>();
        param.put("topid", boardId);
        param.put("num", 300);
        toplist.put("param", param);
        request.put("toplist", toplist);
        Map<String, Object> comm = new HashMap<>();
        comm.put("uin", 0);
        comm.put("format", "json");
        comm.put("ct", 20);
        comm.put("cv", 1859);
        request.put("comm", comm);

        MusicNet.post("https://u.y.qq.com/cgi-bin/musicu.fcg", request,
            headers("User-Agent", "Mozilla/5.0 (compatible; MSIE 9.0; Windows NT 6.1; WOW64; Trident/5.0)"),
            new MusicNet.Callback() {
                @Override
                public void onResult(JSONObject json) {
                    try {
                        if (json.optInt("code", -1) != 0) {
                            callback.onError("QQ 排行榜加载失败");
                            return;
                        }
                        JSONObject top = json.optJSONObject("toplist");
                        if (top == null || top.optInt("code", -1) != 0) {
                            callback.onError("QQ 排行榜加载失败");
                            return;
                        }
                        JSONObject data = top.optJSONObject("data");
                        if (data == null) {
                            callback.onError("QQ 排行榜加载失败");
                            return;
                        }
                        JSONObject info = data.optJSONObject("data");
                        JSONArray songs = data.optJSONArray("songInfoList");
                        List<MusicInfo> tracks = new ArrayList<>();
                        if (songs != null) {
                            for (int i = 0; i < songs.length(); i++) {
                                MusicInfo m = parseTxTrack(songs.optJSONObject(i));
                                if (m != null) tracks.add(m);
                            }
                        }
                        String name = info == null ? "" : info.optString("title", "");
                        String cover = info == null ? "" : firstNonEmpty(info, "frontPicUrl", "headPicUrl");
                        String creator = "QQ音乐";
                        callback.onResult(tracks, name, https(cover), creator);
                    } catch (Exception e) {
                        callback.onError(e.getMessage());
                    }
                }

                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
    }

    private static MusicInfo parseTxTrack(JSONObject item) {
        if (item == null) return null;
        JSONObject file = item.optJSONObject("file");
        String songMid = item.optString("mid", "");
        String mediaMid = file == null ? "" : file.optString("media_mid", "");
        if (file == null || songMid.isEmpty() || mediaMid.isEmpty()) return null;
        JSONObject album = item.optJSONObject("album");
        String albumMid = album == null ? "" : album.optString("mid", "");
        String albumName = album == null ? "" : album.optString("name", "");

        List<QualityOption> qualitys = parseTxQualityOptions(file, item.optJSONArray("vs"));
        MusicInfo info = new MusicInfo();
        info.id = songMid;
        info.name = firstNonEmpty(item, "title", "name");
        info.singer = txSinger(item.optJSONArray("singer"));
        info.source = com.fongmi.android.tv.music.model.MusicSource.TX;
        info.interval = formatPlayTime(item.optLong("interval", 0));

        MusicMeta meta = new MusicMeta();
        meta.songId = songMid;
        meta.albumName = albumName;
        meta.albumId = albumMid;
        meta.picUrl = albumMid.isEmpty() ? null
            : "https://y.gtimg.cn/music/photo_new/T002R500x500M000" + albumMid + ".jpg";
        meta.qualitys = qualitys;
        Map<String, Object> raw = new HashMap<>();
        raw.put("songId", songMid);
        raw.put("albumName", albumName);
        raw.put("strMediaMid", mediaMid);
        raw.put("albumMid", albumMid);
        meta.raw = raw;
        info.meta = meta;
        info.raw = raw;
        return info;
    }

    private static List<QualityOption> parseTxQualityOptions(JSONObject file, JSONArray vs) {
        List<QualityOption> list = new ArrayList<>();
        // 简化：仅 flac/320/128 由 file 的 size 推断（对齐 TxPlaylistAdapter 主档位）
        String size = file.optString("size", "");
        if (!size.isEmpty()) {
            QualityOption option = new QualityOption();
            option.type = Quality.FLAC;
            option.size = size;
            list.add(option);
        }
        return list;
    }

    private static String txSinger(JSONArray singers) {
        if (singers == null) return "";
        List<String> names = new ArrayList<>();
        for (int i = 0; i < singers.length(); i++) {
            JSONObject s = singers.optJSONObject(i);
            if (s == null) continue;
            String name = s.optString("name", "");
            if (!name.isEmpty()) names.add(name);
        }
        return join(names, "、");
    }

    // ---- KG ----

    private static void kg(String boardId, Callback callback) {
        kgPage(boardId, 1, new ArrayList<>(), 0, callback);
    }

    private static void kgPage(String boardId, int page, List<MusicInfo> acc, int total, Callback callback) {
        String url = "http://mobilecdnbj.kugou.com/api/v3/rank/song?version=9108&ranktype=1&plat=0"
            + "&pagesize=100&area_code=1&page=" + page + "&rankid=" + boardId
            + "&with_res_tag=0&show_portrait_mv=1";
        MusicNet.get(url, null, new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                try {
                    if (json.optInt("errcode", -1) != 0) {
                        callback.onError("酷狗排行榜加载失败");
                        return;
                    }
                    JSONObject data = json.optJSONObject("data");
                    if (data == null) {
                        callback.onError("酷狗排行榜加载失败");
                        return;
                    }
                    int totalNow = data.optInt("total", total);
                    JSONArray info = data.optJSONArray("info");
                    if (info != null) {
                        for (int i = 0; i < info.length(); i++) {
                            MusicInfo m = parseKgTrack(info.optJSONObject(i));
                            if (m != null) acc.add(m);
                        }
                    }
                    int loaded = info == null ? 0 : info.length();
                    if (loaded < 100 || (totalNow > 0 && acc.size() >= totalNow)) {
                        callback.onResult(acc, "", "", "酷狗音乐");
                    } else {
                        kgPage(boardId, page + 1, acc, totalNow, callback);
                    }
                } catch (Exception e) {
                    callback.onError(e.getMessage());
                }
            }

            @Override
            public void onError(String message) {
                callback.onError(message);
            }
        });
    }

    private static MusicInfo parseKgTrack(JSONObject item) {
        if (item == null) return null;
        JSONObject audioInfo = item.optJSONObject("audio_info");
        String hash = firstNonEmpty(audioInfo, "hash");
        if (hash.isEmpty()) hash = firstNonEmpty(item, "hash", "FileHash");
        if (hash.isEmpty()) return null;
        JSONObject albumInfo = item.optJSONObject("album_info");
        JSONObject authors = item.optJSONObject("authors");
        JSONArray singers = item.optJSONArray("singer");
        JSONArray authorName = item.optJSONArray("author_name");

        MusicInfo info = new MusicInfo();
        info.id = hash;
        info.name = item.optString("songname", item.optString("songName", ""));
        info.singer = kgSinger(singers, authorName, authors);
        info.source = com.fongmi.android.tv.music.model.MusicSource.KG;
        info.interval = formatPlayTime(item.optLong("duration", 0));

        String albumId = albumInfo == null ? "" : albumInfo.optString("album_id", "");
        String albumName = albumInfo == null ? "" : albumInfo.optString("album_name", "");
        String picUrl = item.optString("img", "");
        MusicMeta meta = new MusicMeta();
        meta.songId = hash;
        meta.albumName = albumName;
        meta.picUrl = picUrl.isEmpty() ? null : picUrl;
        meta.albumId = albumId;
        List<QualityOption> qualitys = new ArrayList<>();
        QualityOption q = new QualityOption();
        q.type = Quality.K320;
        q.size = item.optString("filesize", "");
        qualitys.add(q);
        meta.qualitys = qualitys;
        Map<String, Object> raw = new HashMap<>();
        raw.put("hash", hash);
        raw.put("albumId", albumId);
        meta.raw = raw;
        info.meta = meta;
        info.raw = raw;
        return info;
    }

    private static String kgSinger(JSONArray singers, JSONArray authorName, JSONObject authors) {
        List<String> names = new ArrayList<>();
        if (singers != null) {
            for (int i = 0; i < singers.length(); i++) {
                JSONObject s = singers.optJSONObject(i);
                if (s == null) continue;
                String name = s.optString("name", "");
                if (!name.isEmpty()) names.add(name);
            }
        }
        if (names.isEmpty() && authorName != null) {
            for (int i = 0; i < authorName.length(); i++) {
                String name = authorName.optString(i, "");
                if (!name.isEmpty()) names.add(name);
            }
        }
        return join(names, "、");
    }

    // ---- KW ----

    private static void kw(String boardId, Callback callback) {
        try {
            Map<String, Object> request = new HashMap<>();
            request.put("uid", "");
            request.put("devId", "");
            request.put("sFrom", "kuwo_sdk");
            request.put("user_type", "AP");
            request.put("carSource", "kwplayercar_ar_6.0.1.0_apk_keluze.apk");
            request.put("id", boardId);
            request.put("pn", 0);
            request.put("rn", 100);
            String plain = new JSONObject(request).toString();
            String encoded = MusicSourceCrypto.aesEcbPkcs7(
                plain.getBytes(StandardCharsets.UTF_8), KW_KEY);
            long time = System.currentTimeMillis();
            String sign = MusicSourceCrypto.md5(KW_APP_ID + encoded + time).toUpperCase();
            String url = "https://wbd.kuwo.cn/api/bd/bang/bang_info?data=" + encoded
                + "&time=" + time + "&appId=" + KW_APP_ID + "&sign=" + sign;
            MusicNet.get(url, null, new MusicNet.Callback() {
                @Override
                public void onResult(JSONObject json) {
                    try {
                        if (json.optInt("code", -1) != 200) {
                            callback.onError("酷我排行榜加载失败");
                            return;
                        }
                        JSONObject data = json.optJSONObject("data");
                        if (data == null) {
                            callback.onError("酷我排行榜加载失败");
                            return;
                        }
                        JSONArray musiclist = data.optJSONArray("musiclist");
                        List<MusicInfo> tracks = new ArrayList<>();
                        if (musiclist != null) {
                            for (int i = 0; i < musiclist.length(); i++) {
                                MusicInfo m = parseKwTrack(musiclist.optJSONObject(i));
                                if (m != null) tracks.add(m);
                            }
                        }
                        String name = data.optString("name", "");
                        String cover = data.optString("pic", "");
                        callback.onResult(tracks, name, cover, "酷我音乐");
                    } catch (Exception e) {
                        callback.onError(e.getMessage());
                    }
                }

                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        } catch (Exception e) {
            callback.onError(e.getMessage());
        }
    }

    private static MusicInfo parseKwTrack(JSONObject item) {
        if (item == null) return null;
        String rid = item.optString("rid", "");
        if (rid.isEmpty()) return null;
        MusicInfo info = new MusicInfo();
        info.id = rid;
        info.name = item.optString("name", "");
        info.singer = item.optString("artist", "");
        info.source = com.fongmi.android.tv.music.model.MusicSource.KW;
        info.interval = formatPlayTime(item.optLong("songTimeMinutes", 0));

        MusicMeta meta = new MusicMeta();
        meta.songId = rid;
        meta.albumName = item.optString("album", "");
        meta.picUrl = item.optString("pic", "");
        List<QualityOption> qualitys = new ArrayList<>();
        QualityOption q = new QualityOption();
        q.type = Quality.K128;
        q.size = item.optString("filesize", "");
        qualitys.add(q);
        meta.qualitys = qualitys;
        meta.raw = new HashMap<>();
        info.meta = meta;
        info.raw = meta.raw;
        return info;
    }

    // ---- 工具 ----

    private static Map<String, String> headers(String... kv) {
        Map<String, String> map = new HashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) map.put(kv[i], kv[i + 1]);
        return map;
    }

    private static String firstNonEmpty(JSONObject obj, String... keys) {
        if (obj == null) return "";
        for (String key : keys) {
            String v = obj.optString(key, "");
            if (!v.isEmpty()) return v;
        }
        return "";
    }

    private static String https(String url) {
        if (url == null || url.isEmpty()) return url;
        return url.startsWith("http://") ? url.replace("http://", "https://") : url;
    }

    private static String formatPlayTime(long seconds) {
        long m = seconds / 60;
        long s = seconds % 60;
        return m + ":" + String.format("%02d", s);
    }

    private static String join(List<String> list, String sep) {
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            if (sb.length() > 0) sb.append(sep);
            sb.append(s);
        }
        return sb.toString();
    }
}
