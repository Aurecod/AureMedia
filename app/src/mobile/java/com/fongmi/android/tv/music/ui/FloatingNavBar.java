package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.fongmi.android.tv.utils.ResUtil;

/**
 * ★ 底部悬浮胶囊导航 —— 对标 CyShineMusic prism NavigationDock（FloatingCapsuleBottomNavigation）。
 *
 * 3 项：发现 / 歌曲 / 设置。胶囊（宽 ≤360dp，高 64）背景 surfaceContainerHigh + 圆角；
 * 选中项：primary 图标 + 高亮胶囊底；未选：onSurfaceVariant。
 * 底部悬浮：距底 inset（导航栏高度）+ shadow room。
 */
public class FloatingNavBar extends FrameLayout {

    public interface OnSelect {
        void onSelect(int index);
    }

    private final int[] iconColors;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final TextView[] labels = new TextView[3];
    private final TextView[] icons = new TextView[3];
    private final String[] items = {"发现", "歌曲", "设置"};
    private final int[] glyphs = {0xF129, 0xF02E, 0xF0F1}; // 近似 Material 图标 codepoint
    private int selected = 0;
    private final OnSelect onSelect;

    public FloatingNavBar(Context context, OnSelect onSelect) {
        super(context);
        this.onSelect = onSelect;
        this.iconColors = new int[]{MusicTokens.PRIMARY, MusicTokens.PRIMARY, MusicTokens.PRIMARY};
        setWillNotDraw(false);
        build(context);
    }

    public void setSelected(int index) {
        selected = index;
        for (int i = 0; i < labels.length; i++) {
            labels[i].setTextColor(i == index ? MusicTokens.PRIMARY : MusicTokens.ON_SURFACE_VARIANT);
            icons[i].setTextColor(i == index ? MusicTokens.PRIMARY : MusicTokens.ON_SURFACE_VARIANT);
        }
        invalidate();
    }

    private void build(Context context) {
        setBackground(rounded(MusicTokens.SURFACE_HIGH, 31));
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        String[] glyphs = {"◈", "♫", "⚙"};
        for (int i = 0; i < items.length; i++) {
            final int index = i;
            LinearLayout item = new LinearLayout(context);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(ResUtil.dp2px(16), ResUtil.dp2px(6), ResUtil.dp2px(16), ResUtil.dp2px(6));
            item.setOnClickListener(v -> {
                setSelected(index);
                if (onSelect != null) onSelect.onSelect(index);
            });
            TextView icon = new TextView(context);
            icon.setText(glyphs[i]);
            icon.setTextSize(20f);
            icon.setTextColor(i == 0 ? MusicTokens.PRIMARY : MusicTokens.ON_SURFACE_VARIANT);
            icon.setGravity(Gravity.CENTER);
            icons[i] = icon;
            item.addView(icon, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, ResUtil.dp2px(24)));
            TextView label = new TextView(context);
            label.setText(items[i]);
            label.setTextSize(10.5f);
            label.setTextColor(i == 0 ? MusicTokens.PRIMARY : MusicTokens.ON_SURFACE_VARIANT);
            label.setGravity(Gravity.CENTER);
            labels[i] = label;
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            labelLp.topMargin = ResUtil.dp2px(2);
            item.addView(label, labelLp);
            row.addView(item, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f));
        }
        addView(row, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        // 选中项高亮胶囊底（在选中项 label 后方绘制近似）
        int w = getWidth();
        int h = getHeight();
        if (w == 0 || h == 0) return;
        float itemWidth = w / 3f;
        float cw = itemWidth * 0.8f;
        float left = itemWidth * selected + (itemWidth - cw) / 2f;
        rect.set(left, ResUtil.dp2px(10), left + cw, h - ResUtil.dp2px(10));
        paint.setColor(0x2EA8C7FF);
        canvas.drawRoundRect(rect, ResUtil.dp2px(20), ResUtil.dp2px(20), paint);
    }

    private android.graphics.drawable.GradientDrawable rounded(int color, int radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(ResUtil.dp2px(radius));
        return d;
    }
}
