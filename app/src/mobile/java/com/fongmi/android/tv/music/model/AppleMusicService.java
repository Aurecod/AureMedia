package com.fongmi.android.tv.music.model;

/**
 * ★ Apple Music 服务端（对齐栖弦 core/models/apple_music_service.dart）。
 *
 * - directory：公开目录（music.apple.com + amp-api，无需卡密，仅搜索/元数据）
 * - ikun：c.wwwweb.top，卡密走 X-Api-Key
 * - ceru：聆澜 source.shiqianjiang.cn，卡密走 X-Api-Key
 */
public enum AppleMusicService {
    DIRECTORY("directory", "公开目录"),
    IKUN("ikun", "ikun"),
    CERU("ceru", "聆澜");

    private final String code;
    private final String label;

    AppleMusicService(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() { return code; }
    public String getLabel() { return label; }

    public static AppleMusicService fromCode(String code) {
        if (code == null) return DIRECTORY;
        for (AppleMusicService s : values()) if (s.code.equalsIgnoreCase(code)) return s;
        // 兼容旧版「linglan」code
        if ("linglan".equalsIgnoreCase(code)) return CERU;
        return DIRECTORY;
    }

    /** 是否需要卡密（公开目录不需要）。 */
    public boolean needsCard() { return this != DIRECTORY; }
}