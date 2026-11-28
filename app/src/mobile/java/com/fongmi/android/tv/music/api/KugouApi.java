package com.fongmi.android.tv.music.api;

import com.fongmi.android.tv.music.model.MusicSong;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 酷狗音乐 —— 移动端搜索接口（可搜）。播放需 kgcloud token，未登录返回 null。
 */
public final class KugouApi {

    private static final String P = "kugou";

    private KugouApi() { }

    /** 搜索歌曲 */
    public static List<MusicSong> search(String keyword, int limit) {
        List<MusicSong> out = new ArrayList<>();
        String json = MusicHttp.get("https://mobileapi.kugou.com/v2/search/song?keyword="
                + MusicHttp.enc(keyword) + "&page=1&pagesize=" + limit + "&showtype=0");
        if (json.isEmpty()) return out;
        try {
            JSONObject o = new JSONObject(json);
            JSONObject data = o.optJSONObject("data");
            if (data == null) return out;
            JSONArray info = data.optJSONArray("info");
            if (info == null) return out;
            for (int i = 0; i < info.length(); i++) {
                JSONObject x = info.optJSONObject(i);
                if (x == null) continue;
                MusicSong s = new MusicSong();
                s.id = x.optString("hash", "");
                s.name = x.optString("name", "");
                s.artist = x.optString("singers_name", "");
                s.album = x.optString("album_name", "");
                s.cover = x.optString("cover_400", x.optString("cover_120", ""));
                s.duration = x.optLong("duration", 0);
                s.platform = P;
                s.source = P;
                if (!s.id.isEmpty() && !s.name.isEmpty()) out.add(s);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** 播放地址（需 token，未登录返回 null） */
    public static String playUrl(String id) {
        return null;
    }

    /** 歌词（暂不提供） */
    public static String[] lyric(String id) {
        return new String[]{"", ""};
    }
}
