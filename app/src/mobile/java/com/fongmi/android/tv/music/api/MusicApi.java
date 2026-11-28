package com.fongmi.android.tv.music.api;

import android.content.Context;
import android.content.SharedPreferences;

import com.fongmi.android.tv.music.model.MusicPlaylist;
import com.fongmi.android.tv.music.model.MusicSong;
import com.fongmi.android.tv.music.store.MusicSourceStore;

import java.util.ArrayList;
import java.util.List;

/**
 * 音乐模块统一入口 —— UI 只调这里，这里按平台分发到 NeteaseApi / QqApi / KuwoApi / KugouApi。
 * 平台选择与音源开关都落在 {@link MusicSourceStore}。
 */
public final class MusicApi {

    public static final String NETEASE = MusicSourceStore.NETEASE;
    public static final String QQ = MusicSourceStore.QQ;
    public static final String KUWO = MusicSourceStore.KUWO;
    public static final String KUGOU = MusicSourceStore.KUGOU;
    public static final String MIGU = MusicSourceStore.MIGU;

    private static final String PREF = "music_pref_v2";
    private static final String K_PLATFORM = "platform";

    /** 已上线的平台（顺序即首页平台切换顺序） */
    public static final String[] PLATFORMS = {NETEASE, QQ, KUWO, KUGOU};

    private MusicApi() { }

    // ==================== 平台元信息 ====================

    /** 平台中文名 */
    public static String name(String platform) {
        if (platform == null) return "";
        switch (platform) {
            case NETEASE: return "网易云音乐";
            case QQ: return "QQ音乐";
            case KUWO: return "酷我音乐";
            case KUGOU: return "酷狗音乐";
            case MIGU: return "咪咕音乐";
            default: return platform;
        }
    }

    /** 平台角标短名（.hot-card-src） */
    public static String shortName(String platform) {
        if (platform == null) return "";
        switch (platform) {
            case NETEASE: return "网易";
            case QQ: return "QQ";
            case KUWO: return "酷我";
            case KUGOU: return "酷狗";
            case MIGU: return "咪咕";
            default: return platform;
        }
    }

    /** 平台官方色（am-4u2 用变量 --plat-color） */
    public static int color(String platform) {
        if (platform == null) return 0xFFEC4141;
        switch (platform) {
            case QQ: return 0xFF31C27C;
            case KUWO: return 0xFFFF6A00;
            case KUGOU: return 0xFF2CA2F9;
            case MIGU: return 0xFFED4141;
            default: return 0xFFEC4141;
        }
    }

    // ==================== 当前平台 ====================

    /** 当前平台（未启用则回退第一个启用的） */
    public static String currentPlatform(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String p = sp.getString(K_PLATFORM, NETEASE);
        if (p == null || p.isEmpty()) p = NETEASE;
        if (isEnabled(ctx, p)) return p;
        for (String q : PLATFORMS) {
            if (isEnabled(ctx, q)) return q;
        }
        return NETEASE;
    }

    /** 记住当前平台 */
    public static void setCurrentPlatform(Context ctx, String platform) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putString(K_PLATFORM, platform).apply();
    }

    public static boolean isEnabled(Context ctx, String platform) {
        return MusicSourceStore.isEnabled(ctx, platform);
    }

    // ==================== 搜索 ====================

    public static List<MusicSong> search(Context ctx, String platform, String keyword, int limit) {
        String p = platform == null ? currentPlatform(ctx) : platform;
        try {
            switch (p) {
                case QQ: return QqApi.search(keyword, limit);
                case KUWO: return KuwoApi.search(keyword, limit);
                case KUGOU: return KugouApi.search(keyword, limit);
                case NETEASE:
                default: return NeteaseApi.search(keyword, limit);
            }
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    // ==================== 歌单 ====================

    public static MusicPlaylist playlistDetail(String platform, String id) {
        try {
            if (NETEASE.equals(platform)) return NeteaseApi.playlistDetail(id);
        } catch (Exception ignored) {
        }
        return null;
    }

    public static List<MusicSong> playlistSongs(String platform, String id) {
        try {
            if (NETEASE.equals(platform)) return NeteaseApi.playlistSongs(id);
        } catch (Exception ignored) {
        }
        return new ArrayList<>();
    }

    // ==================== 首页板块 ====================

    /** 热门歌曲 */
    public static List<MusicSong> hotSongs(Context ctx, String platform) {
        String p = platform == null ? currentPlatform(ctx) : platform;
        try {
            if (NETEASE.equals(p)) return NeteaseApi.hotSongs();
        } catch (Exception ignored) {
        }
        return new ArrayList<>();
    }

    /** 推荐歌单 */
    public static List<MusicPlaylist> recommend(Context ctx, String platform, int limit) {
        String p = platform == null ? currentPlatform(ctx) : platform;
        try {
            if (NETEASE.equals(p)) return NeteaseApi.recommend(limit);
            if (QQ.equals(p)) return QqApi.ranks();
        } catch (Exception ignored) {
        }
        return new ArrayList<>();
    }

    /** 频道歌单（cat 分类名） */
    public static List<MusicPlaylist> channels(Context ctx, String platform, String cat, int limit) {
        String p = platform == null ? currentPlatform(ctx) : platform;
        try {
            if (NETEASE.equals(p)) return NeteaseApi.channels(cat, limit);
        } catch (Exception ignored) {
        }
        return new ArrayList<>();
    }

    /** 频道分类（.ch-tabs） */
    public static String[] channelCats(String platform) {
        return NeteaseApi.channelCats();
    }

    /** 榜单歌单 */
    public static List<MusicPlaylist> ranks(Context ctx, String platform) {
        String p = platform == null ? currentPlatform(ctx) : platform;
        try {
            if (NETEASE.equals(p)) return NeteaseApi.ranks();
            if (QQ.equals(p)) return QqApi.ranks();
        } catch (Exception ignored) {
        }
        return new ArrayList<>();
    }

    // ==================== 播放 / 歌词 ====================

    /** 播放地址（取不到返回 null） */
    public static String playUrl(Context ctx, MusicSong song) {
        if (song == null) return null;
        String p = song.platform == null ? currentPlatform(ctx) : song.platform;
        try {
            switch (p) {
                case QQ: return QqApi.playUrl(song.id);
                case KUWO: return KuwoApi.playUrl(song.id);
                case KUGOU: return KugouApi.playUrl(song.id);
                case NETEASE:
                default: return NeteaseApi.playUrl(song.id);
            }
        } catch (Exception e) {
            return null;
        }
    }

    /** 歌词 [lrc, 翻译] */
    public static String[] lyric(MusicSong song) {
        if (song == null) return new String[]{"", ""};
        String p = song.platform == null ? NETEASE : song.platform;
        try {
            switch (p) {
                case QQ: return QqApi.lyric(song.id);
                case KUWO: return KuwoApi.lyric(song.id);
                case KUGOU: return KugouApi.lyric(song.id);
                case NETEASE:
                default: return NeteaseApi.lyric(song.id);
            }
        } catch (Exception e) {
            return new String[]{"", ""};
        }
    }

    /** 该平台是否支持直接播放 */
    public static boolean canPlay(String platform) {
        if (QQ.equals(platform) || KUGOU.equals(platform)) return false;
        return true;
    }
}
