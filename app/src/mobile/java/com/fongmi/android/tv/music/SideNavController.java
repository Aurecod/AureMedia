package com.fongmi.android.tv.music;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

import androidx.core.graphics.drawable.RoundedBitmapDrawable;
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.utils.ResUtil;

/**
 * ★ 全局侧边版块导航（所有版块的父级）。
 * 统一驱动 view_side_nav.xml：磨砂玻璃底、应用图标旋转、宽高规则、滑入滑出动画、
 * 返回键消费、当前版块高亮。Home / Music 等版块共用同一个布局与控制器，
 * 保证侧栏在所有版块外观与交互完全一致。
 */
public class SideNavController {

    public interface Callbacks {
        void onSection(int section); // 0 视频 / 1 音乐 / 2 阅读
    }

    private final Activity activity;
    private final View root;
    private final View overlay;
    private final LinearLayout panel;
    private final TextView vod;
    private final TextView music;
    private final TextView read;
    private final View appIcon;
    private final View hostContent; // 磨砂截屏源（宿主内容容器）
    private final Callbacks callbacks;

    private boolean visible = false;
    private int panelWidth;
    private int currentSection = -1;

    public SideNavController(Activity activity, View root, View hostContent, Callbacks callbacks) {
        this.activity = activity;
        this.root = root;
        this.hostContent = hostContent;
        this.callbacks = callbacks;
        this.overlay = root.findViewById(R.id.sideNavOverlay);
        this.panel = root.findViewById(R.id.sideNav);
        this.vod = root.findViewById(R.id.sideVod);
        this.music = root.findViewById(R.id.sideMusic);
        this.read = root.findViewById(R.id.sideRead);
        this.appIcon = root.findViewById(R.id.sideAppIcon);

        overlay.setOnClickListener(v -> hide());
        vod.setOnClickListener(v -> { callbacks.onSection(0); hide(); });
        music.setOnClickListener(v -> { callbacks.onSection(1); hide(); });
        read.setOnClickListener(v -> { callbacks.onSection(2); hide(); });
        startIconSpin();
    }

    public boolean isVisible() { return visible; }

    public int currentSection() { return currentSection; }

    /** 高亮当前版块（侧栏打开时对应项加亮）。 */
    public void setCurrent(int section) {
        currentSection = section;
        applyHighlight();
    }

    private void applyHighlight() {
        setItemActive(vod, currentSection == 0);
        setItemActive(music, currentSection == 1);
        setItemActive(read, currentSection == 2);
    }

    private void setItemActive(TextView item, boolean active) {
        item.setAlpha(active ? 1f : 0.65f);
        item.setBackgroundResource(active ? R.drawable.bg_side_nav_item_active : R.drawable.bg_side_nav_item);
    }

    public void show() {
        if (visible) return;
        visible = true;
        panelWidth = ResUtil.getScreenWidth(activity) / 4 + ResUtil.dp2px(20);
        int panelHeight = ResUtil.getScreenHeight(activity) / 2;
        RelativeLayout.LayoutParams lp = (RelativeLayout.LayoutParams) panel.getLayoutParams();
        lp.width = panelWidth;
        lp.height = panelHeight;
        panel.setLayoutParams(lp);
        overlay.setVisibility(View.VISIBLE);
        panel.setVisibility(View.VISIBLE);
        applyFrostedGlass();
        panel.setTranslationX(-panelWidth);
        panel.animate().translationX(0).setDuration(220).start();
    }

    public void hide() {
        if (!visible) return;
        visible = false;
        panel.animate().translationX(-panelWidth).setDuration(200).withEndAction(() -> {
            panel.setVisibility(View.GONE);
            overlay.setVisibility(View.GONE);
        }).start();
    }

    public void toggle() {
        if (visible) hide(); else show();
    }

    /** 返回键：侧栏可见时关闭并返回 true（消费），否则 false。 */
    public boolean onBackPressed() {
        if (visible) { hide(); return true; }
        return false;
    }

    /** 磨砂透明底：截取面板区域容器画面 → 降采样模糊 → 圆角裁剪 → 叠加半透明深色。 */
    private void applyFrostedGlass() {
        try {
            int screenW = ResUtil.getScreenWidth(activity);
            int screenH = ResUtil.getScreenHeight(activity);
            int w = panelWidth;
            int h = screenH / 2;
            int left = 0; // 恒从左侧
            int top = ResUtil.dp2px(90);
            Bitmap src = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(src);
            canvas.translate(-left, -top);
            hostContent.draw(canvas);
            Bitmap small = Bitmap.createScaledBitmap(src, Math.max(1, w / 8), Math.max(1, h / 8), true);
            Bitmap blur = Bitmap.createScaledBitmap(small, w, h, true);
            Bitmap result = blur.copy(Bitmap.Config.ARGB_8888, true);
            Canvas c2 = new Canvas(result);
            c2.drawColor(0xB312141A);
            RoundedBitmapDrawable rbd = RoundedBitmapDrawableFactory.create(activity.getResources(), result);
            rbd.setCornerRadius(ResUtil.dp2px(20));
            rbd.setAntiAlias(true);
            panel.setBackground(rbd);
        } catch (Throwable t) {
            panel.setBackgroundResource(R.drawable.bg_side_nav);
        }
    }

    /** 应用图标：镂空无底色，慢速向右（顺时针）旋转。 */
    private void startIconSpin() {
        if (appIcon == null) return;
        android.view.animation.RotateAnimation rotate = new android.view.animation.RotateAnimation(
                0, 360,
                android.view.animation.Animation.RELATIVE_TO_SELF, 0.5f,
                android.view.animation.Animation.RELATIVE_TO_SELF, 0.5f);
        rotate.setDuration(8000);
        rotate.setRepeatCount(android.view.animation.Animation.INFINITE);
        rotate.setRepeatMode(android.view.animation.Animation.RESTART);
        appIcon.startAnimation(rotate);
    }
}
