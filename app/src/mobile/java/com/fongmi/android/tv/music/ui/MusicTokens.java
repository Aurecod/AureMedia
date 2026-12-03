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
    public static int PRIMARY = 0xFFA8C7FF;
    public static int ON_PRIMARY = 0xFF00315B;
    public static final int PRIMARY_CONTAINER = 0xFF00497D;
    public static final int ON_PRIMARY_CONTAINER = 0xFFD1E4FF;

    public static final int ON_SECONDARY_CONTAINER = 0xFFD6E3FF;
    public static final int TERTIARY_CONTAINER = 0xFF4F3B5A;
    public static final int TERTIARY = 0xFFE8BBFF;
    public static final int ON_TERTIARY_CONTAINER = 0xFFFFD8F8;

    public static int SURFACE = 0xFF101012;
    public static int SURFACE_LOWEST = 0xFF0C0C0E;
    public static int SURFACE_LOW = 0xFF1C1C1E;
    public static int SURFACE_CONTAINER = 0xFF242426;
    public static int SURFACE_HIGH = 0xFF2C2C2E;
    public static int SURFACE_HIGHEST = 0xFF363639;

    public static int ON_SURFACE = 0xFFF5F5F7;
    public static int ON_SURFACE_VARIANT = 0xFFAEAEB2;
    public static int OUTLINE = 0xFF8E8E93;
    public static int OUTLINE_VARIANT = 0xFF3A3A3C;
    public static int SECONDARY_CONTAINER = 0xFF3B4A63;

    /**
     * ★ 主题模式（theme_mode）真生效：light/dark 两套 token。
     * system 跟随 {@link android.os.Build.VERSION} 的 dark-mode 配置。
     */
    public static void applyThemeMode(String mode) {
        boolean light = "light".equals(mode) || ("system".equals(mode) && isSystemLight());
        if (light) {
            SURFACE = 0xFFFCFCFC; SURFACE_LOWEST = 0xFFF6F6F8;
            SURFACE_LOW = 0xFFF2F2F5; SURFACE_CONTAINER = 0xFFE9E9ED;
            SURFACE_HIGH = 0xFFE0E0E4; SURFACE_HIGHEST = 0xFFD6D6DA;
            ON_SURFACE = 0xFF101014; ON_SURFACE_VARIANT = 0xFF6E6E73;
            OUTLINE = 0xFFC7C7CC; OUTLINE_VARIANT = 0xFFE5E5EA;
            SECONDARY_CONTAINER = 0xFFDCE7F5;
        } else {
            SURFACE = 0xFF101012; SURFACE_LOWEST = 0xFF0C0C0E;
            SURFACE_LOW = 0xFF1C1C1E; SURFACE_CONTAINER = 0xFF242426;
            SURFACE_HIGH = 0xFF2C2C2E; SURFACE_HIGHEST = 0xFF363639;
            ON_SURFACE = 0xFFF5F5F7; ON_SURFACE_VARIANT = 0xFFAEAEB2;
            OUTLINE = 0xFF8E8E93; OUTLINE_VARIANT = 0xFF3A3A3C;
            SECONDARY_CONTAINER = 0xFF3B4A63;
        }
        // ★ 动态配色（dynamic_color）+ 主题色种子（theme_seed_argb）：主色跟随设置
        // 用户点主题色板会写 theme_seed_argb 并置 dynamic_color=false —— 主色必须立即反映，
        // 否则"点了没反应"。无论是否 dynamic，只要有显式 seed 就用它做主色。
        try {
            com.fongmi.android.tv.music.store.MusicSettings ms =
                com.fongmi.android.tv.music.store.MusicSettings.get(com.fongmi.android.tv.App.get());
            int seed = ms.themeSeed();
            if (ms.dynamicColor() || seed != 0xFF007AFF) {
                PRIMARY = seed;
                // ON_PRIMARY 取高对比：亮色 seed 用深字，暗色 seed 用浅字
                ON_PRIMARY = isLightColor(seed) ? 0xFF00315B : 0xFFFFFFFF;
            }
        } catch (Throwable ignored) { }
        darkMode = !light;
    }

    private static boolean darkMode = true;

    /** ★ 栖弦播放页表面色：浅色用 0xFFE2E2DF 米白，深色用 surfaceContainerLow。 */
    public static int playerSurface() {
        return darkMode ? SURFACE_LOW : 0xFFE2E2DF;
    }

    /** ★ 栖弦播放页主墨色：浅色用 0xFF07111E 深蓝黑，深色用 onSurface。 */
    public static int playerInk() {
        return darkMode ? ON_SURFACE : 0xFF07111E;
    }

    /** ★ 栖弦播放页次要墨色：浅色用 0xFF70757C，深色用 onSurfaceVariant。 */
    public static int playerMuted() {
        return darkMode ? ON_SURFACE_VARIANT : 0xFF70757C;
    }

    /** 取带 alpha 的颜色（0..1），用于进度环/叠加绘制。 */
    public static int withAlpha(int color, float alpha) {
        return (Math.round(alpha * 255) << 24) | (color & 0xFFFFFF);
    }

    /** 估算颜色亮度（用于 ON_PRIMARY 对比）。 */
    private static boolean isLightColor(int color) {
        int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, b = color & 0xFF;
        double lum = 0.299 * r + 0.587 * g + 0.114 * b;
        return lum > 160;
    }

    private static boolean isSystemLight() {
        try {
            int night = android.provider.Settings.Secure.getInt(
                com.fongmi.android.tv.App.get().getContentResolver(),
                "ui_night_mode");
            return night != android.app.UiModeManager.MODE_NIGHT_YES;
        } catch (Throwable t) {
            return false;
        }
    }

    // ---- 尺寸（dp）----
    public static final int CARD_RADIUS = 20;
    public static final int GRID_SPACING = 12;
    public static final float CARD_ASPECT_RATIO = 0.82f;
    public static final int BOARD_ICON_SIZE = 40;
    public static final int BOARD_ICON_RADIUS = 12;
    public static final int HEADER_EXTRA_TOP = 10;
    public static final int NAV_BAR_HEIGHT = 62;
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
