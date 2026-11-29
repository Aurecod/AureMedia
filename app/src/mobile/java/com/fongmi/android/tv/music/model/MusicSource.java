package com.fongmi.android.tv.music.model;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 音源平台枚举（lx 协议 code 对齐 CyShineMusic）。
 * code：kw=酷我 kg=酷狗 tx=QQ wy=网易云 mg=咪咕 qs=汽水。
 */
public enum MusicSource {
    ALL("all", "全部"),
    KW("kw", "酷我"),
    KG("kg", "酷狗"),
    TX("tx", "QQ"),
    WY("wy", "网易云"),
    MG("mg", "咪咕"),
    QS("qs", "汽水");

    public static final List<MusicSource> SEARCHABLE = Arrays.asList(KW, KG, TX, WY, MG, QS);

    private final String code;
    private final String label;

    MusicSource(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() { return code; }
    public String getLabel() { return label; }

    public static MusicSource fromCode(String code) {
        for (MusicSource s : values()) if (s.code.equals(code)) return s;
        return ALL;
    }

    public static MusicSource tryFromCode(String code) {
        for (MusicSource s : values()) if (s.code.equals(code)) return s;
        return null;
    }
}
