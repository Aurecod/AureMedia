package com.fongmi.android.tv.music;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.MotionEvent;
import android.view.View;
import android.widget.RelativeLayout;
import android.widget.TextView;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.utils.ResUtil;

import androidx.core.graphics.drawable.RoundedBitmapDrawable;
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory;

/**
 * ★ 全局侧边版块导航（所有版块的父级）：视频 / 音乐 / 阅读（未来在此追加）。
 *
 * 唯一驱动实现：布局 {@code view_side_nav.xml}（include 引入，id 固定），
 * 本类负责 磨砂玻璃 / 应用图标旋转 / 宽高 / 滑入滑出动画 / 遮罩收起 /
 * 返回键唤出·收起 / 左边缘右滑唤出 / 当前版块高亮。
 *
 * Home 与 Music 都调用 {@link #attach}，杜绝两套侧栏漂移。
 *
 * @author AureMedia
 */
public final class SideNavController {

    /** 版块回调：用户点了某个版块（由宿主决定跳转/提示）。 */
    public interface Callback {
        void onSection(String id);
    }

    private final Activity activity;
    private final View hostRoot;        // 磨砂绘制源（Home: content 容器；Music: 根布局）
    private final View sideNavRoot;     // include 出来的 sideNavRoot
    private final View overlay;
    private final View sideNav;
    private final TextView sideVod;
    private final TextView sideMusic;
    private final TextView sideRead;
    private final Callback callback;
    private final String current;

    private boolean visible;
    private int width;
    // 左边缘手势
    private float downX, downY;
    private boolean edgeTracking;

    private SideNavController(Activity activity, View hostRoot, View sideNavRoot,
                              String current, Callback callback) {
        this.activity = activity;
        this.hostRoot = hostRoot;
        this.sideNavRoot = sideNavRoot;
        this.current = current;
        this.callback = callback;

        this.overlay = sideNavRoot.findViewById(R.id.sideNavOverlay);
        this.sideNav = sideNavRoot.findViewById(R.id.sideNav);
        this.sideVod = sideNavRoot.findViewById(R.id.sideVod);
        this.sideMusic = sideNavRoot.findViewById(R.id.sideMusic);
        this.sideRead = sideNavRoot.findViewById(R.id.sideRead);

        overlay.setOnClickListener(v -> hide());
        sideVod.setOnClickListener(v -> { hide(); callback.onSection("video"); });
        sideMusic.setOnClickListener(v -> { hide(); callback.onSection("music"); });
        sideRead.setOnClickListener(v -> { hide(); callback.onSection("read"); });

        startIconRotation(sideNavRoot.findViewById(R.id.sideAppIcon));
        applyActiveHighlight();
    }

    /** 绑定到宿主：hostRoot 传入磨砂绘制源（内容容器），current 为当前版块 id。 */
    public static SideNavController attach(Activity activity, View hostRoot, View sideNavRoot,
                                           String current, Callback callback) {
        return new SideNavController(activity, hostRoot, sideNavRoot, current, callback);
    }

    public boolean isVisible() {
        return visible;
    }

    /** 应用图标：镂空无底色，慢速顺时针旋转。 */
    private void startIconRotation(View icon) {
        if (icon == null) return;
        android.view.animation.RotateAnimation rotate = new android.view.animation.RotateAnimation(
                0, 360,
                android.view.animation.Animation.RELATIVE_TO_SELF, 0.5f,
                android.view.animation.Animation.RELATIVE_TO_SELF, 0.5f);
        rotate.setDuration(8000);
        rotate.setRepeatCount(android.view.animation.Animation.INFINITE);
        rotate.setRepeatMode(android.view.animation.Animation.RESTART);
        icon.startAnimation(rotate);
    }

    /** 当前版块高亮：文字 + 高亮胶囊底。 */
    private void applyActiveHighlight() {
        highlight(sideVod, "video");
        highlight(sideMusic, "music");
        highlight(sideRead, "read");
    }

    private void highlight(TextView tv, String id) {
        if (tv == null) return;
        boolean active = current != null && current.equals(id);
        tv.setBackgroundResource(active ? R.drawable.bg_side_nav_item_active : R.drawable.bg_side_nav_item);
        tv.setTextColor(active ? 0xFFFFFFFF : 0xFF9E9EA7);
    }

    public void show() {
        if (visible) return;
        visible = true;
        width = ResUtil.getScreenWidth(activity) / 4 + ResUtil.dp2px(20);
        int height = ResUtil.getScreenHeight(activity) / 2;
        RelativeLayout.LayoutParams lp = (RelativeLayout.LayoutParams) sideNav.getLayoutParams();
        if (lp != null) {
            lp.width = width;
            lp.height = height;
            sideNav.setLayoutParams(lp);
        }
        overlay.setVisibility(View.VISIBLE);
        sideNav.setVisibility(View.VISIBLE);
        applyFrostedGlass();
        sideNav.setTranslationX(-width);
        sideNav.animate().translationX(0).setDuration(220).start();
    }

    public void hide() {
        if (!visible) return;
        visible = false;
        sideNav.animate().translationX(-width).setDuration(200).withEndAction(() -> {
            sideNav.setVisibility(View.GONE);
            overlay.setVisibility(View.GONE);
        }).start();
    }

    /** 返回键：侧栏可见→收起（返回 true 已消费）；否则返回 false（宿主自行决定）。 */
    public boolean handleBack() {
        if (visible) {
            hide();
            return true;
        }
        return false;
    }

    /** 左边缘右滑唤出（纯左侧，无方向感知）。返回 true 表示消费了事件。 */
    public boolean handleTouch(MotionEvent ev) {
        if (visible) return false;
        int edge = ResUtil.dp2px(48);
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = ev.getX();
                downY = ev.getY();
                edgeTracking = downX <= edge;
                return false;
            case MotionEvent.ACTION_MOVE:
                if (edgeTracking) {
                    float dx = ev.getX() - downX;
                    float dy = ev.getY() - downY;
                    if (dx > ResUtil.dp2px(60) && dx > 2 * Math.abs(dy)) {
                        edgeTracking = false;
                        show();
                        return true;
                    }
                }
                return false;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                edgeTracking = false;
                return false;
        }
        return false;
    }

    /** 磨砂透明底：截取面板区域画面→降采样模糊→圆角→叠加深色；失败兜底半透明。 */
    private void applyFrostedGlass() {
        try {
            int screenW = ResUtil.getScreenWidth(activity);
            int screenH = ResUtil.getScreenHeight(activity);
            int w = width;
            int h = screenH / 2;
            int left = 0;
            int top = ResUtil.dp2px(90);
            Bitmap src = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(src);
            canvas.translate(-left, -top);
            hostRoot.draw(canvas);
            Bitmap small = Bitmap.createScaledBitmap(src, Math.max(1, w / 8), Math.max(1, h / 8), true);
            Bitmap blur = Bitmap.createScaledBitmap(small, w, h, true);
            Bitmap result = blur.copy(Bitmap.Config.ARGB_8888, true);
            Canvas c2 = new Canvas(result);
            c2.drawColor(0xB312141A);
            RoundedBitmapDrawable rbd = RoundedBitmapDrawableFactory.create(activity.getResources(), result);
            rbd.setCornerRadius(ResUtil.dp2px(20));
            rbd.setAntiAlias(true);
            sideNav.setBackground(rbd);
        } catch (Throwable t) {
            sideNav.setBackgroundResource(R.drawable.bg_side_nav);
        }
    }
}
