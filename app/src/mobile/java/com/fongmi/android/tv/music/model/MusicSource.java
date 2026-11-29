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

    /** 是否内置（内置不可删除） */
    public boolean builtin;

    // —— 自定义音源（对标 am-4u2 音源编辑器：在线导入 / 本地文件导入）——
    /** 音源类型：TYPE_URL = 在线地址，TYPE_LOCAL = 本地文件导入 */
    public static final int TYPE_URL = 0;
    public static final int TYPE_LOCAL = 1;
    public int type;
    /** 本地脚本正文（.js/.json/.txt，对标 am-4u2 的 script 字段） */
    public String script;
    /** 来源文件名 */
    public String fromFile;
    /** 支持平台 csv */
    public String platforms;

    public MusicSource(String id, String name, String url, int quality, boolean enabled) {
        this(id, name, url, quality, enabled, TYPE_URL, "", "", id);
    }

    public MusicSource(String id, String name, String url, int quality, boolean enabled,
                      int type, String script, String fromFile, String platforms) {
        this.id = id;
        this.name = name;
        this.url = url;
        this.quality = quality;
        this.enabled = enabled;
        this.builtin = true;
        this.type = type;
        this.script = script == null ? "" : script;
        this.fromFile = fromFile == null ? "" : fromFile;
        this.platforms = platforms == null || platforms.isEmpty() ? id : platforms;
    }

    /** 自定义音源工厂（builtin=false，可删除） */
    public static MusicSource custom(String id, String name, String url, int quality, boolean enabled,
                                      int type, String script, String fromFile, String platforms) {
        MusicSource s = new MusicSource(id, name, url, quality, enabled,
                type, script, fromFile, platforms);
        s.builtin = false;
        return s;
    }
}
