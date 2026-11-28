package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;

/**
 * 音乐模块设计 token —— 全部取自 am-4u2 网页 CSS 变量（暗色）。
 * px → dp 按 1:1 换算（网页按 1x 设计），颜色 #RRGGBBAA。
 */
public final class MusicTokens {

    private MusicTokens() { }

    // ===== 背景 / 表面 =====
    /** --bg #000000 整个音乐版块背景色 */
    public static final int BG = 0xFF000000;
    /** --surface #1C1C1E 卡片 */
    public static final int SURFACE = 0xFF1C1C1E;
    /** --surface2 #2C2C2E 次级卡片 */
    public static final int SURFACE2 = 0xFF2C2C2E;
    /** 弹层 rgba(44,44,46,.72) */
    public static final int SHEET = 0xB82C2C2E;
    /** 设置块 rgba(44,44,46,.55) */
    public static final int SET_BLOCK = 0x8C2C2C2E;
    /** 底部导航 rgba(28,28,30,.82) */
    public static final int TABBAR = 0xD11C1C1E;

    // ===== 文字 =====
    /** --label #F5F5F7 */
    public static final int LABEL = 0xFFF5F5F7;
    /** rgba(235,235,245,.68) 次级 */
    public static final int LABEL2 = 0xADEBEBF5;
    /** rgba(235,235,245,.45) 三级 */
    public static final int LABEL3 = 0x73EBEBF5;
    /** rgba(235,235,245,.72) 未选中 tab */
    public static final int LABEL_TAB = 0xB8EBEBF5;

    // ===== 分隔 / 填充 =====
    /** rgba(120,120,128,.32) */
    public static final int FILL = 0x52787880;
    /** rgba(120,120,128,.24) */
    public static final int FILL2 = 0x3D787880;
    /** --separator rgba(84,84,88,.65) */
    public static final int SEPARATOR = 0xA6545458;
    /** --glass rgba(28,28,30,.78) */
    public static final int GLASS = 0xC71C1C1E;
    /** --glass-border rgba(255,255,255,.12) */
    public static final int GLASS_BORDER = 0x1FFFFFFF;

    // ===== 主色 =====
    /** --pink #FA2D48 */
    public static final int PINK = 0xFFFA2D48;
    /** rgba(250,45,72,.12) */
    public static final int PINK_SOFT = 0x1FFA2D48;

    // ===== 平台官方色（.hot-card-src[data-plat]）=====
    public static final int PLAT_NETEASE = 0xFFEC4141;
    public static final int PLAT_QQ = 0xFF31C27C;
    public static final int PLAT_KUWO = 0xFFFF6A00;
    public static final int PLAT_KUGOU = 0xFF2CA2F9;
    public static final int PLAT_MIGU = 0xFFED4141;

    // ===== 尺寸 =====
    /** 底部导航高 56px */
    public static final int NAV_DP = 56;
    /** 迷你播放条高 58px */
    public static final int MINI_DP = 58;
    /** 弹层阴影 elevation 16px */
    public static final int ELEVATION_SHEET = 16;
    /** .sec 板块下边距 28px */
    public static final int SEC_MB = 28;
    /** .sec-title 22px/700 */
    public static final int SEC_TITLE_SP = 22;
    /** .sec-link / .ch-refresh-text 15px/600 */
    public static final int SEC_LINK_SP = 15;

    // ===== 单位换算 =====

    public static int dp(Context ctx, int v) {
        return (int) Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }

    public static float sp(Context ctx, float v) {
        return v * ctx.getResources().getDisplayMetrics().scaledDensity;
    }

    /** 纯色圆角 */
    public static GradientDrawable rounded(int color, int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(color);
        d.setCornerRadius(radiusPx);
        return d;
    }

    /** 纯色圆角 + 描边（磨砂弹层） */
    public static GradientDrawable rounded(int color, int radiusPx, int strokeColor, float strokePx) {
        GradientDrawable d = rounded(color, radiusPx);
        d.setStroke((int) Math.round(strokePx), strokeColor);
        return d;
    }

    /** 给颜色叠加不透明度（保留原 RGB） */
    public static int withAlpha(int color, float alpha) {
        int a = (int) Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f);
        return Color.rgb(Color.red(color), Color.green(color), Color.blue(color)) | (a << 24);
    }

    /** 平台色（与 MusicApi.color 同值，UI 侧不依赖 api 包） */
    public static int platColor(String platform) {
        if (platform == null) return PLAT_NETEASE;
        switch (platform) {
            case "qq": return PLAT_QQ;
            case "kuwo": return PLAT_KUWO;
            case "kugou": return PLAT_KUGOU;
            case "migu": return PLAT_MIGU;
            default: return PLAT_NETEASE;
        }
    }

    /** 播放量简写：12.3万 / 12.3亿 */
    public static String count(long n) {
        if (n >= 100000000L) return String.format("%.1f亿", n / 100000000.0);
        if (n >= 10000) return String.format("%.1f万", n / 10000.0);
        return String.valueOf(n);
    }
}
