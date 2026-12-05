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
    QS("qs", "汽水"),
    /** ★ Apple Music（栖弦 v1.1.4 新增第 7 平台，code=am）。 */
    AM("am", "Apple Music");

    public static final List<MusicSource> SEARCHABLE = Arrays.asList(KW, KG, TX, WY, MG, QS, AM);

    private final String code;
    private final String label;

    MusicSource(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() { return code; }
    public String getLabel() { return label; }

    /** 短名（平台菜单/胶囊），对齐原版 shortName。 */
    public String getShortName() {
        if (this == WY) return "网易";
        return label;
    }

    /** 全名，对齐原版 fullName。 */
    public String getFullName() {
        if (this == ALL) return "全平台";
        if (this == WY) return "网易云音乐";
        return label + "音乐";
    }

    /** 品牌色，对齐原版 brandColor。 */
    public int getBrandColor() {
        switch (this) {
            case TX: return 0xFF00C568;
            case WY: return 0xFFE53935;
            case KG: return 0xFF0066FF;
            case KW: return 0xFFFFC900;
            case MG: return 0xFFF52879;
            case QS: return 0xFF2BFF6A;
            default: return 0xFF8A8A93;
        }
    }

    public static MusicSource fromCode(String code) {
        for (MusicSource s : values()) if (s.code.equals(code)) return s;
        return ALL;
    }

    public static MusicSource tryFromCode(String code) {
        for (MusicSource s : values()) if (s.code.equals(code)) return s;
        return null;
    }
}
