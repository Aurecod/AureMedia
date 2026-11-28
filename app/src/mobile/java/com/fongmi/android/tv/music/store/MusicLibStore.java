package com.fongmi.android.tv.music.store;

import android.content.Context;
import android.content.SharedPreferences;

import com.fongmi.android.tv.music.model.MusicSong;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 资料库存储 —— 对齐 am-4u2 的 .lib-list 四个板块（收藏 / 最近播放 / 已下载 / 歌单收藏）。
 * 用 SharedPreferences JSON 持久化，不入库（音乐模块与点播的 AppDatabase 完全隔离）。
 */
public final class MusicLibStore {

    private static final String PREF = "music_lib_v2";
    private static final String K_FAV = "fav";
    private static final String K_RECENT = "recent";
    private static final String K_DL = "dl";
    private static final int MAX_RECENT = 200;

    private MusicLibStore() { }

    private static SharedPreferences pref(Context ctx) {
        return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    /** 平台 + id 唯一键 */
    public static String key(MusicSong s) {
        return (s.platform == null ? "" : s.platform) + ":" + (s.id == null ? "" : s.id);
    }

    // ==================== 收藏 ====================

    public static List<MusicSong> fav(Context ctx) {
        return read(ctx, K_FAV);
    }

    /** 是否已收藏 */
    public static boolean isFav(Context ctx, MusicSong s) {
        for (MusicSong f : fav(ctx)) if (key(f).equals(key(s))) return true;
        return false;
    }

    /** 切换收藏，返回切换后是否为「已收藏」 */
    public static boolean toggleFav(Context ctx, MusicSong s) {
        List<MusicSong> list = fav(ctx);
        String k = key(s);
        int at = -1;
        for (int i = 0; i < list.size(); i++) if (key(list.get(i)).equals(k)) { at = i; break; }
        if (at >= 0) {
            list.remove(at);
            write(ctx, K_FAV, list);
            return false;
        }
        list.add(0, copy(s));
        write(ctx, K_FAV, list);
        return true;
    }

    // ==================== 最近播放 ====================

    public static List<MusicSong> recent(Context ctx) {
        return read(ctx, K_RECENT);
    }

    /** 记入最近播放（去重、插头部、限长） */
    public static void addRecent(Context ctx, MusicSong s) {
        if (s == null || s.id == null || s.id.isEmpty()) return;
        List<MusicSong> list = read(ctx, K_RECENT);
        String k = key(s);
        list.removeIf(f -> key(f).equals(k));
        list.add(0, copy(s));
        while (list.size() > MAX_RECENT) list.remove(list.size() - 1);
        write(ctx, K_RECENT, list);
    }

    // ==================== 已下载 ====================

    public static List<MusicSong> dl(Context ctx) {
        return read(ctx, K_DL);
    }

    public static boolean isDl(Context ctx, MusicSong s) {
        for (MusicSong d : dl(ctx)) if (key(d).equals(key(s))) return true;
        return false;
    }

    /** 记入已下载（去重、插头部） */
    public static void addDl(Context ctx, MusicSong s) {
        if (s == null || s.id == null || s.id.isEmpty()) return;
        List<MusicSong> list = read(ctx, K_DL);
        String k = key(s);
        list.removeIf(f -> key(f).equals(k));
        list.add(0, copy(s));
        write(ctx, K_DL, list);
    }

    // ==================== 序列化 ====================

    private static MusicSong copy(MusicSong s) {
        MusicSong c = new MusicSong();
        c.id = s.id;
        c.name = s.name;
        c.artist = s.artist;
        c.album = s.album;
        c.cover = s.cover;
        c.duration = s.duration;
        c.platform = s.platform;
        c.source = s.source;
        return c;
    }

    private static List<MusicSong> read(Context ctx, String key) {
        List<MusicSong> out = new ArrayList<>();
        try {
            String json = pref(ctx).getString(key, null);
            if (json == null) return out;
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                MusicSong s = new MusicSong(
                        o.optString("id", ""), o.optString("name", ""),
                        o.optString("artist", ""), o.optString("platform", ""));
                s.album = o.optString("album", "");
                s.cover = o.optString("cover", "");
                s.duration = o.optLong("duration", 0);
                s.source = o.optString("source", "");
                out.add(s);
            }
        } catch (Exception ignored) { }
        return out;
    }

    private static void write(Context ctx, String key, List<MusicSong> list) {
        try {
            JSONArray a = new JSONArray();
            for (MusicSong s : list) {
                JSONObject o = new JSONObject();
                o.put("id", s.id == null ? "" : s.id);
                o.put("name", s.name == null ? "" : s.name);
                o.put("artist", s.artist == null ? "" : s.artist);
                o.put("album", s.album == null ? "" : s.album);
                o.put("cover", s.cover == null ? "" : s.cover);
                o.put("duration", s.duration);
                o.put("platform", s.platform == null ? "" : s.platform);
                o.put("source", s.source == null ? "" : s.source);
                a.put(o);
            }
            pref(ctx).edit().putString(key, a.toString()).apply();
        } catch (Exception ignored) { }
    }
}
