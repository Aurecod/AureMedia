package com.fongmi.android.tv.music.ui;

import android.content.Context;

import com.fongmi.android.tv.utils.ResUtil;

/**
 * ★ 音乐版块设计 token —— 完全对标 CyShineMusic（Material 3 fromSeed(blue)
 * + neutralSurfaces 深色表面 + prism_ui 组件圆角）。
 *
 * 配色取自 Flutter ColorScheme.fromSeed(Colors.blue, dark) 的 tonalSpot 展开
 * + AppTheme.neutralSurfaces（surface #101012 等固定中性色）。
 * 尺寸（dp）取自 app_theme / toolbar_metrics / player_layout / leaderboards_page。
 */
public final class MusicTokens {

    private MusicTokens() {}

    // ---- 配色（深色，fromSeed(Colors.blue) + neutralSurfaces）----
    public static final int PRIMARY = 0xFFA8C7FF;
    public static final int ON_PRIMARY = 0xFF00315B;
    public static final int PRIMARY_CONTAINER = 0xFF00497D;
    public static final int ON_PRIMARY_CONTAINER = 0xFFD1E4FF;

    public static final int SECONDARY_CONTAINER = 0xFF3B4A63;
    public static final int ON_SECONDARY_CONTAINER = 0xFFD6E3FF;
    public static final int TERTIARY_CONTAINER = 0xFF4F3B5A;
    public static final int TERTIARY = 0xFFE8BBFF;
    public static final int ON_TERTIARY_CONTAINER = 0xFFFFD8F8;

    public static final int SURFACE = 0xFF101012;
    public static final int SURFACE_LOWEST = 0xFF0C0C0E;
    public static final int SURFACE_LOW = 0xFF1C1C1E;
    public static final int SURFACE_CONTAINER = 0xFF242426;
    public static final int SURFACE_HIGH = 0xFF2C2C2E;
    public static final int SURFACE_HIGHEST = 0xFF363639;

    public static final int ON_SURFACE = 0xFFF5F5F7;
    public static final int ON_SURFACE_VARIANT = 0xFFAEAEB2;
    public static final int OUTLINE = 0xFF8E8E93;
    public static final int OUTLINE_VARIANT = 0xFF3A3A3C;

    // ---- 尺寸（dp）----
    public static final int CARD_RADIUS = 20;
    public static final int GRID_SPACING = 12;
    public static final float CARD_ASPECT_RATIO = 0.82f;
    public static final int BOARD_ICON_SIZE = 40;
    public static final int BOARD_ICON_RADIUS = 12;
    public static final int HEADER_EXTRA_TOP = 10;
    public static final int NAV_BAR_HEIGHT = 64;
    public static final int NAV_BAR_MAX_WIDTH = 360;
    public static final int CARD_IMAGE_RADIUS = 20;

    // ---- 字体（sp）----
    public static final float TITLE_SIZE = 22f;
    public static final float CARD_TITLE_SIZE = 13f;
    public static final float CARD_SUB_SIZE = 10.5f;
    public static final float COVER_TOP_SIZE = 10f;
    public static final float COVER_NAME_SIZE = 16f;

    public static int dp(Context context, int value) {
        return ResUtil.dp2px(value);
    }

    public static int dp(float value, Context context) {
        return Math.round(ResUtil.dp2px(Math.round(value)) * 1f);
    }
}
