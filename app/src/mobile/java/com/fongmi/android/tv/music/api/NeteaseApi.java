package com.fongmi.android.tv.music.api;

import com.fongmi.android.tv.music.model.MusicPlaylist;
import com.fongmi.android.tv.music.model.MusicSong;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 网易云音乐 —— 官方 Web 接口（此前已验证可通）：
 * 搜索 /api/search/get/web、歌单 /api/v6/playlist/detail、
 * 推荐 /api/personalized/playlist、频道 /api/playlist/list、
 * 歌词 /api/song/lyric、播放 /song/media/outer/url?id=x.mp3
 */
public final class NeteaseApi {

    private static final String BASE = "https://music.163.com";
    private static final String P = "netease";

    private NeteaseApi() { }

    private static Map<String, String> headers() {
        Map<String, String> h = new HashMap<>();
        h.put("Referer", BASE + "/");
        // 网易对数据中心 IP 风控严，UA 带移动端标识可显著提高成功率
        h.put("User-Agent", "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 "
                + "(KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36");
        return h;
    }

    // ==================== 搜索 ====================

    /** 搜索歌曲（limit 条） */
    public static List<MusicSong> search(String keyword, int limit) {
        List<MusicSong> out = new ArrayList<>();
        String json = MusicHttp.get(MusicHttp.query(BASE + "/api/search/get/web",
                "s", keyword, "limit", String.valueOf(limit), "type", "1",
                        "offset", "0", "total", "true", "rsp", "0"));
        if (json.isEmpty()) return out;
        try {
            JSONObject o = new JSONObject(json);
            JSONObject result = o.optJSONObject("result");
            if (result == null) return out;
            JSONArray songs = result.optJSONArray("songs");
            if (songs == null) return out;
            for (int i = 0; i < songs.length(); i++) {
                MusicSong s = parseSong(songs.optJSONObject(i));
                if (s != null) out.add(s);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    // ==================== 歌单 ====================

    /** 歌单详情（歌单头 + 简介 + 歌曲数） */
    public static MusicPlaylist playlistDetail(String id) {
        String json = MusicHttp.get(MusicHttp.query(BASE + "/api/v6/playlist/detail", "id", id), headers());
        if (json.isEmpty()) return null;
        try {
            JSONObject o = new JSONObject(json);
            JSONObject result = o.optJSONObject("result");
            if (result == null) result = o.optJSONObject("playlist");
            if (result == null) return null;
            MusicPlaylist p = new MusicPlaylist(id, result.optString("name", ""), P);
            p.cover = result.optString("coverImgUrl", result.optString("picUrl", ""));
            p.desc = result.optString("description", result.optString("intro", ""));
            p.songCount = result.optInt("trackCount", result.optInt("songCount", 0));
            p.playCount = result.optLong("playCount", 0);
            return p;
        } catch (Exception e) {
            return null;
        }
    }

    /** 歌单全部歌曲 */
    public static List<MusicSong> playlistSongs(String id) {
        List<MusicSong> out = new ArrayList<>();
        String json = MusicHttp.get(MusicHttp.query(BASE + "/api/v6/playlist/detail",
                "id", id, "n", "1000", "cx", String.valueOf(System.currentTimeMillis())), headers());
        if (json.isEmpty()) return out;
        try {
            JSONObject o = new JSONObject(json);
            JSONObject result = o.optJSONObject("result");
            if (result == null) result = o.optJSONObject("playlist");
            if (result == null) return out;
            JSONArray tracks = result.optJSONArray("tracks");
            if (tracks != null) {
                for (int i = 0; i < tracks.length(); i++) {
                    MusicSong s = parseSong(tracks.optJSONObject(i));
                    if (s != null) out.add(s);
                }
            }
            if (out.isEmpty()) {
                // v6 无 tracks 时回退 songList
                JSONArray list = result.optJSONArray("songList");
                if (list != null) {
                    for (int i = 0; i < list.length(); i++) {
                        MusicSong s = parseSong(list.optJSONObject(i));
                        if (s != null) out.add(s);
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    // ==================== 主页板块 ====================

    /** 热门歌曲（热歌榜） */
    public static List<MusicSong> hotSongs() {
        return playlistSongs("3778678");
    }

    /** 推荐歌单（猜你喜欢） */
    public static List<MusicPlaylist> recommend(int limit) {
        List<MusicPlaylist> out = new ArrayList<>();
        String json = MusicHttp.get(MusicHttp.query(BASE + "/api/personalized/playlist", "limit", String.valueOf(limit)));
        if (json.isEmpty()) return out;
        try {
            JSONObject o = new JSONObject(json);
            JSONArray result = o.optJSONArray("result");
            if (result == null) return out;
            for (int i = 0; i < result.length(); i++) {
                JSONObject x = result.optJSONObject(i);
                if (x == null) continue;
                MusicPlaylist p = new MusicPlaylist(x.optString("id", String.valueOf(x.optLong("id"))),
                        x.optString("name", ""), P);
                p.cover = x.optString("picUrl", x.optString("coverImgUrl", ""));
                p.desc = x.optString("description", "");
                JSONObject tracks = x.optJSONObject("tracks");
                p.songCount = tracks == null ? x.optInt("trackCount", 0) : tracks.optInt("count", 0);
                p.playCount = x.optLong("playCount", 0);
                out.add(p);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** 频道（歌单分类：cat 参数） */
    public static List<MusicPlaylist> channels(String cat, int limit) {
        List<MusicPlaylist> out = new ArrayList<>();
        String json = MusicHttp.get(MusicHttp.query(BASE + "/api/playlist/list",
                "cat", cat == null ? "" : cat, "limit", String.valueOf(limit), "total", "true"));
        if (json.isEmpty()) return out;
        try {
            JSONObject o = new JSONObject(json);
            JSONArray a = o.optJSONArray("playlists");
            if (a == null) a = o.optJSONArray("result");
            if (a == null) return out;
            for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.optJSONObject(i);
                if (x == null) continue;
                MusicPlaylist p = new MusicPlaylist(x.optString("id", String.valueOf(x.optLong("id"))),
                        x.optString("name", ""), P);
                p.cover = x.optString("coverImgUrl", x.optString("picUrl", ""));
                p.desc = x.optString("description", "");
                p.songCount = x.optInt("trackCount", x.optInt("songCount", 0));
                p.playCount = x.optLong("playCount", 0);
                out.add(p);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** 频道分类名（.ch-tabs） */
    public static String[] channelCats() {
        return new String[]{"热门", "华语", "欧美", "日语", "粤语", "韩国", "古风", "电子"};
    }

    /** 榜单歌单（.rank-grid） */
    public static List<MusicPlaylist> ranks() {
        List<MusicPlaylist> out = new ArrayList<>();
        String[] ids = {"3778678", "19723756", "3778678", "3055502424", "180106", "2884035"};
        for (String id : ids) {
            MusicPlaylist p = playlistDetail(id);
            if (p != null && !p.name.isEmpty()) {
                if (out.size() >= 6) break;
                out.add(p);
            }
        }
        return out;
    }

    // ==================== 播放 / 歌词 ====================

    /**
     * 播放地址。
     * 注意：/song/media/outer/url 已被网易下线（302 → /404），必须走 player/url。
     * 顺序：enhance/player/url（支持 br）→ song/url → outer/url 兜底。
     */
    public static String playUrl(String id) {
        for (int br : new int[]{128000, 999000}) {
            String u = fetchPlayUrl(id, br);
            if (u != null && !u.isEmpty()) return u;
        }
        return BASE + "/song/media/outer/url?id=" + id + ".mp3";
    }

    private static String fetchPlayUrl(String id, int br) {
        String path = (br == 999000) ? "/api/song/url" : "/api/song/enhance/player/url";
        String json = MusicHttp.get(MusicHttp.query(BASE + path,
                "id", id, "ids", "[" + id + "]", "br", String.valueOf(br)), headers());
        if (json.isEmpty()) return null;
        try {
            JSONObject o = new JSONObject(json);
            // enhance 返回 data 为数组；老接口返回 data 为对象
            Object raw = o.opt("data");
            JSONObject first = null;
            if (raw instanceof org.json.JSONArray) {
                first = ((org.json.JSONArray) raw).optJSONObject(0);
            } else if (raw instanceof JSONObject) {
                first = (JSONObject) raw;
            }
            if (first == null) return null;
            String u = first.optString("url", "");
            if (u.isEmpty() || u.equals("null")) return null;
            return u;
        } catch (Exception e) {
            return null;
        }
    }

    /** 歌词：返回 [lrc, 翻译]（可能为空串） */
    public static String[] lyric(String id) {
        String json = MusicHttp.get(MusicHttp.query(BASE + "/api/song/lyric",
                "id", id, "lv", "1", "kv", "1", "tv", "-1"));
        String lrc = "";
        String trans = "";
        if (!json.isEmpty()) {
            try {
                JSONObject o = new JSONObject(json);
                JSONObject l = o.optJSONObject("lrc");
                if (l != null) lrc = l.optString("lyric", "");
                JSONObject t = o.optJSONObject("tlyric");
                if (t != null) trans = t.optString("lyric", "");
            } catch (Exception ignored) {
            }
        }
        return new String[]{lrc, trans};
    }

    // ==================== 解析 ====================

    static MusicSong parseSong(JSONObject o) {
        if (o == null) return null;
        try {
            String id = o.optString("id", String.valueOf(o.optLong("id", 0)));
            if (id.isEmpty() || "0".equals(id)) return null;
            MusicSong s = new MusicSong();
            s.id = id;
            s.name = o.optString("name", "");
            s.album = "";
            s.cover = "";
            s.artist = "";
            JSONArray artists = o.optJSONArray("artists");
            if (artists != null) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < artists.length(); i++) {
                    String n = artists.optJSONObject(i).optString("name", "");
                    if (!n.isEmpty()) {
                        if (sb.length() > 0) sb.append("/");
                        sb.append(n);
                    }
                }
                s.artist = sb.toString();
            }
            JSONObject album = o.optJSONObject("album");
            if (album != null) {
                s.album = album.optString("name", "");
                s.cover = album.optString("picUrl", "");
            }
            if (s.cover.isEmpty()) s.cover = o.optString("picUrl", o.optString("coverImgUrl", ""));
            s.duration = o.optLong("duration", 0) / 1000;
            s.platform = P;
            s.source = P;
            return s.name.isEmpty() ? null : s;
        } catch (Exception e) {
            return null;
        }
    }
}
