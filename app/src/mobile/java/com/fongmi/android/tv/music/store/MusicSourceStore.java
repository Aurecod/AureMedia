package com.fongmi.android.tv.music.store;

import android.content.Context;
import android.content.SharedPreferences;

import com.fongmi.android.tv.music.model.MusicSource;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 音源存储 —— 官方平台源列表（SharedPreferences JSON）。
 * 首次读取写入 5 条平台源；音源可在设置页开关 / 调音质 / 删除后由 preset 重建。
 */
public final class MusicSourceStore {

    public static final String NETEASE = "netease";
    public static final String QQ = "qq";
    public static final String KUWO = "kuwo";
    public static final String KUGOU = "kugou";
    public static final String MIGU = "migu";

    private static final String PREF = "music_source_v2";
    private static final String K_LIST = "list";

    private MusicSourceStore() { }

    /** 内置平台源 */
    public static MusicSource[] presets() {
        return new MusicSource[]{
                new MusicSource(NETEASE, "网易云音乐", "official", MusicSource.Q_LOSSLESS, true),
                new MusicSource(QQ, "QQ音乐", "official", MusicSource.Q_LOSSLESS, true),
                new MusicSource(KUWO, "酷我音乐", "official", MusicSource.Q_HIGH, true),
                new MusicSource(KUGOU, "酷狗音乐", "official", MusicSource.Q_HIGH, true),
                new MusicSource(MIGU, "咪咕音乐", "official", MusicSource.Q_HIGH, false),
        };
    }

    private static SharedPreferences pref(Context ctx) {
        return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    /** 全部音源（无记录时写入并返回内置源） */
    public static List<MusicSource> list(Context ctx) {
        SharedPreferences sp = pref(ctx);
        String json = sp.getString(K_LIST, null);
        if (json == null) {
            List<MusicSource> l = new ArrayList<>();
            for (MusicSource s : presets()) l.add(s);
            save(ctx, l);
            return l;
        }
        List<MusicSource> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                MusicSource s = new MusicSource(o.getString("id"), o.getString("name"),
                        o.optString("url", "official"),
                        o.optInt("quality", MusicSource.Q_HIGH),
                        o.optBoolean("enabled", true),
                        o.optInt("type", MusicSource.TYPE_URL),
                        o.optString("script", ""),
                        o.optString("fromFile", ""),
                        o.optString("platforms", ""));
                s.builtin = o.optBoolean("builtin", isPreset(s.id));
                out.add(s);
            }
        } catch (Exception ignored) { }
        return out;
    }

    /** 持久化当前音源列表 */
    public static void save(Context ctx, List<MusicSource> list) {
        try {
            JSONArray a = new JSONArray();
            for (MusicSource s : list) {
                JSONObject o = new JSONObject();
                o.put("id", s.id);
                o.put("name", s.name);
                o.put("url", s.url);
                o.put("quality", s.quality);
                o.put("enabled", s.enabled);
                o.put("builtin", s.builtin);
                o.put("type", s.type);
                o.put("script", s.script);
                o.put("fromFile", s.fromFile);
                o.put("platforms", s.platforms);
                a.put(o);
            }
            pref(ctx).edit().putString(K_LIST, a.toString()).apply();
        } catch (Exception ignored) { }
    }

    /**
     * 新增 / 覆盖一个自定义音源（同名 id 覆盖，不重复）。
     * 对标 am-4u2 音源编辑器「保存」按钮。
     */
    public static void add(Context ctx, MusicSource s) {
        List<MusicSource> l = list(ctx);
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).id.equals(s.id)) {
                l.set(i, s);
                save(ctx, l);
                return;
            }
        }
        l.add(s);
        save(ctx, l);
    }

    /** 删除一个音源（内置音源不可删除） */
    public static void remove(Context ctx, String id) {
        List<MusicSource> l = list(ctx);
        for (int i = l.size() - 1; i >= 0; i--) {
            if (l.get(i).id.equals(id)) {
                if (l.get(i).builtin) return;
                l.remove(i);
                break;
            }
        }
        save(ctx, l);
    }

    /** 取某平台的音源（不存在返回 null） */
    public static MusicSource get(Context ctx, String platform) {
        for (MusicSource s : list(ctx)) {
            if (s.id.equals(platform)) return s;
        }
        return null;
    }

    /** 设置启用状态 */
    public static void setEnabled(Context ctx, String id, boolean on) {
        List<MusicSource> l = list(ctx);
        for (MusicSource s : l) if (s.id.equals(id)) s.enabled = on;
        save(ctx, l);
    }

    /** 设置音质档位 */
    public static void setQuality(Context ctx, String id, int quality) {
        List<MusicSource> l = list(ctx);
        for (MusicSource s : l) if (s.id.equals(id)) s.quality = quality;
        save(ctx, l);
    }

    /** 平台是否启用 */
    public static boolean isEnabled(Context ctx, String platform) {
        MusicSource s = get(ctx, platform);
        return s != null && s.enabled;
    }

    /** 平台音质档位 */
    public static int qualityOf(Context ctx, String platform) {
        MusicSource s = get(ctx, platform);
        return s == null ? MusicSource.Q_HIGH : s.quality;
    }

    /** 是否为内置平台源（内置不可删除） */
    public static boolean isPreset(String id) {
        for (MusicSource s : presets()) if (s.id.equals(id)) return true;
        return false;
    }

    // ==================== 通用设置（音质之外的 6 项） ====================

    public static final String K_LYRIC_TRANS = "lyric_trans";
    public static final String K_LYRIC_ROMANJI = "lyric_romaji";
    public static final String K_HOME_FULLSCREEN = "home_fullscreen";
    public static final String K_PLAY_STYLE = "play_style";
    public static final String K_PROG_STYLE = "prog_style";
    public static final String K_BLUR_COVER = "blur_cover";
    public static final String K_AUTO_PLAY = "auto_play";

    /** 读字符串设置 */
    public static String str(Context ctx, String key, String def) {
        return store(ctx).getString(key, def);
    }

    /** 写字符串设置 */
    public static void setStr(Context ctx, String key, String value) {
        store(ctx).edit().putString(key, value).apply();
    }

    /** 读布尔设置 */
    public static boolean getBool(Context ctx, String key, boolean def) {
        return store(ctx).getBoolean(key, def);
    }

    /** 写布尔设置 */
    public static void setBool(Context ctx, String key, boolean value) {
        store(ctx).edit().putBoolean(key, value).apply();
    }

    /** 当前播放页样式：dark / light */
    public static String playStyle(Context ctx) {
        return str(ctx, K_PLAY_STYLE, "dark");
    }

    /** 进度条样式：line / dot */
    public static String progStyle(Context ctx) {
        return str(ctx, K_PROG_STYLE, "line");
    }
}
