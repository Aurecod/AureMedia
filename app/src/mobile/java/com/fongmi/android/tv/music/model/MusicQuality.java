package com.fongmi.android.tv.music.model;

/**
 * 音质档位 —— 对齐 CyShineMusic Quality 枚举（11 档）。
 */
public enum MusicQuality {
    MASTER("master"),
    ATMOS_PLUS("atmos_plus"),
    ATMOS("atmos"),
    HIRES("hires"),
    FLAC24BIT("flac24bit"),
    FLAC("flac"),
    WAV("wav"),
    APE("ape"),
    K320("320k"),
    K192("192k"),
    K128("128k");

    public final String code;

    MusicQuality(String code) { this.code = code; }

    public static MusicQuality fromCode(String code) {
        for (MusicQuality q : values()) if (q.code.equals(code)) return q;
        return K128;
    }

    public boolean isLossless() {
        return this == FLAC || this == FLAC24BIT || this == HIRES
                || this == MASTER || this == ATMOS || this == ATMOS_PLUS
                || this == WAV || this == APE;
    }

    /** 优先级从高到低（对齐 CyShineMusic kQualityRank）。 */
    public static MusicQuality[] rank() {
        return new MusicQuality[]{MASTER, ATMOS_PLUS, ATMOS, HIRES, FLAC24BIT, FLAC, WAV, APE, K320, K192, K128};
    }
}
