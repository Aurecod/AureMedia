package com.fongmi.android.tv.music.store;

import android.content.Context;
import android.content.SharedPreferences;

/** 音乐设置集中读取类（P1-c 接线：让设置页写入的 key 真正生效）。
 *  消费方统一经此读，默认值与 SettingsPage 写入时一致。 */
public final class MusicSettings {
    private static final String PREFS = "music_prefs";
    private static MusicSettings sInstance;
    private final SharedPreferences p;

    private MusicSettings(Context c) { p = c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE); }
    public static synchronized MusicSettings get(Context c) {
        if (sInstance == null) sInstance = new MusicSettings(c);
        return sInstance;
    }
    public SharedPreferences raw() { return p; }

    // ---- 主题 ----
    public String themeMode() { return p.getString("theme_mode", "system"); }
    public boolean dynamicColor() { return p.getBoolean("dynamic_color", false); }
    public int themeSeed() { return p.getInt("theme_seed_argb", 0xFF007AFF); }

    // ---- 导航 ----
    public boolean nativeNav() { return p.getString("nav_mode", "floating").equals("native"); }
    public boolean platformButtonOnLeft() { return p.getBoolean("platform_button_on_left", false); }

    // ---- 播放/音质 ----
    public String playQuality() { return p.getString("play_quality", "highest"); }
    public String downloadQuality() { return p.getString("download_quality", "highest"); }
    /** 文件命名：artist_title（歌手_歌名，默认）/ title_artist。 */
    public String fileNaming() { return p.getString("file_naming", "artist_title"); }
    public boolean replaceQueueOnPlay() { return p.getBoolean("replace_queue", true); }
    public boolean autoPlayOnStartup() { return p.getBoolean("auto_play", false); }
    /** 定时关闭分钟数（0=未开启）。 */
    public int sleepTimerMinutes() { return p.getInt("sleep_timer_min", 0); }
    public boolean grooveShift() { return p.getBoolean("groove_shift", false); }
    public boolean allowMix() { return p.getBoolean("allow_mix", false); }
    public boolean flowingLight() { return p.getBoolean("flowing_light", true); }
    public boolean carPadMode() { return p.getBoolean("car_pad_mode", false); }
    public boolean carDisplay() { return p.getBoolean("car_display", false); }
    /** 车机界面大小（0.85 紧凑 / 1.0 标准 / 1.25 更大）。 */
    public float carDisplaySize() { return p.getFloat("car_display_size", 1.0f); }
    /** 歌词字号（sp，原版 16-56 默认 28）。 */
    public int lyricFontSize() { return p.getInt("lyric_font_size", 28); }
    /** 歌词粗细（原版 100-1000 步 100 默认 200）。 */
    public int lyricFontWeight() { return p.getInt("lyric_font_weight", 200); }
    /** ★ 迷你歌词开关（对齐栖弦 showMiniLyrics，封面页显示三行歌词）。 */
    public boolean miniLyrics() { return p.getBoolean("mini_lyrics", true); }

    // ---- 搜索 ----
    public String defaultSearchSource() { return p.getString("default_search_source", "all"); }
    public String[] searchSources() {
        String s = p.getString("search_sources", "wy,tx,kg,kw");
        return s == null || s.isEmpty() ? new String[]{"wy", "tx", "kg", "kw"} : s.split(",");
    }

    // ---- 启动页 ----
    public boolean skipSplash() { return p.getBoolean("skip_splash", false); }

    // ---- 蓝牙歌词 ----
    public boolean bluetoothLyric() { return p.getBoolean("bluetooth_lyric", false); }
    public boolean bluetoothFullLyric() { return p.getBoolean("bluetooth_full_lyric", false); }

    // ---- 网络适配器 ----
    public String netAdapter() { return p.getString("net_adapter", "system"); }

    // ---- 音源内置文件选择器 ----
    public boolean useBuiltInSourceFilePicker() { return p.getBoolean("source_file_picker", false); }
}
