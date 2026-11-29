package com.fongmi.android.tv.music.model;

/**
 * 音乐平台 —— 对齐 CyShineMusic MusicSource 枚举。
 */
public enum MusicPlatform {
    ALL("all", "全部"),
    KW("kw", "酷我"),
    KG("kg", "酷狗"),
    TX("tx", "QQ"),
    WY("wy", "网易云"),
    MG("mg", "咪咕"),
    QS("qs", "汽水");

    public final String code;
    public final String label;

    MusicPlatform(String code, String label) { this.code = code; this.label = label; }

    public static MusicPlatform fromCode(String code) {
        for (MusicPlatform p : values()) if (p.code.equals(code)) return p;
        return ALL;
    }

    public static MusicPlatform tryFromCode(String code) {
        for (MusicPlatform p : values()) if (p.code.equals(code)) return p;
        return null;
    }
}
