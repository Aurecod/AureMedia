package com.fongmi.android.tv.music.api;

import com.fongmi.android.tv.music.model.MusicPlaylist;
import com.fongmi.android.tv.music.model.MusicSong;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * QQ 音乐 —— 官方公开搜索 / 榜单接口。
 * 播放地址需 vkey（须登录），未登录时 playUrl 返回 null，UI 侧提示换平台。
 */
public final class QqApi {

    private static final String P = "qq";
    private static final String COVER = "https://y.gtimg.cn/music/photo_new/T002C400.jpg?mv=";

    private QqApi() { }

    /** 搜索歌曲 */
    public static List<MusicSong> search(String keyword, int limit) {
        List<MusicSong> out = new ArrayList<>();
        String json = MusicHttp.get("https://c.y.qq.com/soso/fcgi-bin/client_search_cp?format=json&cr=1&flag_mod=1"
                + "&p=1&n=" + limit + "&w=" + MusicHttp.enc(keyword));
        if (json.isEmpty()) return out;
        try {
            JSONObject o = new JSONObject(json);
            JSONObject data = o.optJSONObject("data");
            if (data == null) return out;
            JSONObject song = data.optJSONObject("song");
            if (song == null) return out;
            JSONArray list = song.optJSONArray("list");
            if (list == null) return out;
            for (int i = 0; i < list.length(); i++) {
                JSONObject x = list.optJSONObject(i);
                if (x == null) continue;
                MusicSong s = new MusicSong();
                s.id = x.optString("mid", String.valueOf(x.optLong("id", 0)));
                s.name = x.optString("name", "");
                JSONArray singers = x.optJSONArray("singer");
                if (singers != null) {
                    StringBuilder sb = new StringBuilder();
                    for (int k = 0; k < singers.length(); k++) {
                        String n = singers.optJSONObject(k).optString("name", "");
                        if (!n.isEmpty()) {
                            if (sb.length() > 0) sb.append("/");
                            sb.append(n);
                        }
                    }
                    s.artist = sb.toString();
                }
                JSONObject album = x.optJSONObject("album");
                if (album != null) s.album = album.optString("name", "");
                String pic = album == null ? "" : album.optString("picUrl", "");
                if (pic.startsWith("/")) pic = "https://y.qq.com" + pic;
                if (pic.isEmpty()) pic = COVER + s.id;
                s.cover = pic;
                s.duration = x.optLong("interval", 0);
                s.platform = P;
                s.source = P;
                if (!s.name.isEmpty()) out.add(s);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** 热歌榜（a84 = 热歌榜） */
    public static List<MusicPlaylist> ranks() {
        List<MusicPlaylist> out = new ArrayList<>();
        String json = MusicHttp.get("https://c.y.qq.com/v8/fcg-bin/fcg_rank_a84_hot_50_0.json?platform=yqq&page=new&format=json&type=1");
        if (json.isEmpty()) return out;
        try {
            JSONObject o = new JSONObject(json);
            JSONArray list = o.optJSONArray("idlist");
            if (list == null) return out;
            for (int i = 0; i < list.length() && i < 6; i++) {
                JSONObject x = list.optJSONObject(i);
                if (x == null) continue;
                MusicPlaylist p = new MusicPlaylist(x.optString("id", String.valueOf(i + 1)),
                        x.optString("title", ""), P);
                p.cover = x.optString("cover_bigpic", x.optString("cover_midpic", ""));
                out.add(p);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** 播放地址（未登录无法取 vkey，返回 null） */
    public static String playUrl(String id) {
        return null;
    }

    /** 歌词（未登录暂不提供） */
    public static String[] lyric(String id) {
        return new String[]{"", ""};
    }
}
