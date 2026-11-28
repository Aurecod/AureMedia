package com.fongmi.android.tv.music.model;

/**
 * 音源模型 —— am-4u2 的音源是内置 lx 脚本（Hei Music 聚合源），Android 侧改为
 * 「平台官方源」：每个平台一条，可开关 / 选音质 / 改接口前缀。
 */
public class MusicSource {

    /** 音质档位（对应 am-4u2 音质设置） */
    public static final int Q_STANDARD = 0;   // 标准
    public static final int Q_HIGH = 1;       // 高清
    public static final int Q_LOSSLESS = 2;   // 无损
    public static final int Q_MASTER = 3;     // 母带

    public static final String[] QUALITY_NAMES = {"标准", "高清", "无损", "母带"};

    /** 平台 id：netease / qq / kuwo / kugou / migu */
    public final String id;
    /** 显示名 */
    public String name;
    /** 接口前缀（官方源 = official） */
    public String url;
    /** 音质档位 */
    public int quality;
    /** 是否启用 */
    public boolean enabled;

    public MusicSource(String id, String name, String url, int quality, boolean enabled) {
        this.id = id;
        this.name = name;
        this.url = url;
        this.quality = quality;
        this.enabled = enabled;
    }
}
