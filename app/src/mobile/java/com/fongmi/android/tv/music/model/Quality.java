package com.fongmi.android.tv.music.model;

import java.util.Arrays;
import java.util.List;

/**
 * 音质档位枚举（lx 协议 code 对齐 CyShineMusic）。
 * 档位序（kQualityRank，好→差）：master>atmos_plus>atmos>hires>flac24bit>flac>wav>ape>320k>192k>128k。
 */
public enum Quality {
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

    /** 服务端排序（好→差），对齐 CyShineMusic kQualityRank。 */
    public static final List<Quality> RANK = Arrays.asList(
        MASTER, ATMOS_PLUS, ATMOS, HIRES, FLAC24BIT, FLAC, WAV, APE, K320, K192, K128);

    private final String code;

    Quality(String code) { this.code = code; }

    public String getCode() { return code; }

    public static Quality fromCode(String code) {
        for (Quality q : values()) if (q.code.equals(code)) return q;
        return K128;
    }

    public static Quality tryFromCode(String code) {
        for (Quality q : values()) if (q.code.equals(code)) return q;
        return null;
    }

    public String getExtension() {
        switch (this) {
            case FLAC: case FLAC24BIT: case HIRES: case MASTER: case ATMOS: case ATMOS_PLUS:
                return "flac";
            case WAV: return "wav";
            case APE: return "ape";
            default: return "mp3";
        }
    }

    public boolean isLossless() {
        return this != K320 && this != K192 && this != K128;
    }

    public int rank() { return RANK.indexOf(this); }
}
