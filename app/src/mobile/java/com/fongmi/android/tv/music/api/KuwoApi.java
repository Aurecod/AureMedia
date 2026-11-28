package com.fongmi.android.tv.music.api;

import com.fongmi.android.tv.music.model.MusicSong;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 酷我音乐 —— 搜索 + convert_url 取流（免登录可播）
 */
public final class KuwoApi {

    private static final String P = "kuwo";

    private KuwoApi() { }

    /** 搜索歌曲（id = musicrid） */
    public static List<MusicSong> search(String keyword, int limit) {
        List<MusicSong> out = new ArrayList<>();
        String json = MusicHttp.get("https://www.kuwo.cn/api/www/search/searchMusicBykeyWord?pn=0&rn="
                + limit + "&httpsStatus=1&client=ctripc&key=" + MusicHttp.enc(keyword));
        if (json.isEmpty()) return out;
        try {
            JSONObject o = new JSONObject(json);
            JSONObject data = o.optJSONObject("data");
            if (data == null) return out;
            JSONArray list = data.optJSONArray("list");
            if (list == null) return out;
            for (int i = 0; i < list.length(); i++) {
                JSONObject x = list.optJSONObject(i);
                if (x == null) continue;
                MusicSong s = new MusicSong();
                s.id = x.optString("musicrid", "");
                s.name = x.optString("songname", "");
                JSONObject artist = x.optJSONObject("artist");
                if (artist != null) s.artist = artist.optString("name", "");
                JSONObject album = x.optJSONObject("album");
                if (album != null) {
                    s.album = album.optString("name", "");
                    String pic = album.optString("pic", "");
                    if (pic.startsWith("/")) pic = "https://www.kuwo.cn" + pic;
                    s.cover = pic;
                }
                s.duration = x.optLong("duration", 0);
                if (s.cover.isEmpty()) s.cover = "https://www.kuwo.cn/images/site/logo.png";
                s.platform = P;
                s.source = P;
                if (!s.id.isEmpty() && !s.name.isEmpty()) out.add(s);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** 播放地址：rid → convert_url */
    public static String playUrl(String rid) {
        if (rid == null || rid.isEmpty()) return null;
        String json = MusicHttp.get("http://antiserver.kuwo.cn/anti.s?type=convert_url&rid="
                + MusicHttp.enc(rid) + "&response=uri&format=json");
        if (json.isEmpty()) return null;
        try {
            JSONObject o = new JSONObject(json);
            JSONObject data = o.optJSONObject("data");
            if (data == null) return null;
            String url = data.optString("convert_url", "");
            return url.isEmpty() ? null : url;
        } catch (Exception e) {
            return null;
        }
    }

    /** 歌词（暂不提供） */
    public static String[] lyric(String id) {
        return new String[]{"", ""};
    }
}
