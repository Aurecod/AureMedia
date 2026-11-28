package com.fongmi.android.tv.music;

import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.core.graphics.drawable.RoundedBitmapDrawable;
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory;
import androidx.fragment.app.Fragment;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ActivityMusicBinding;
import com.fongmi.android.tv.music.MusicSong;
import com.fongmi.android.tv.music.ui.MusicHomeFragment;
import com.fongmi.android.tv.music.ui.MusicLibFragment;
import com.fongmi.android.tv.music.ui.MusicPlayer;
import com.fongmi.android.tv.music.ui.MusicSearchFragment;
import com.fongmi.android.tv.music.ui.MusicSettingFragment;
import com.fongmi.android.tv.ui.activity.HomeActivity;
import com.fongmi.android.tv.ui.base.BaseActivity;

public class MusicActivity extends BaseActivity {

    /** 主色（对标 am-4u2 --pink） */
    private static final int COLOR_PINK = 0xFFE84393;
    /** 未选中文字：rgba(235,235,245,.72) */
    private static final int COLOR_TAB_OFF = 0xB7EBEBF5;

    private ActivityMusicBinding mBinding;
    private int currentTab = 0;

    // ★ 侧边版块导航（覆盖所有音乐版块之上）：默认隐藏，返回/边缘侧滑唤出
    private boolean sideNavVisible;
    private int sideNavWidth;
    private boolean sideNavFromLeft = true; // 侧栏从哪边弹出（由边缘手势方向决定）
    private int mSideEdge = 0;             // -1 左边缘, 0 无, 1 右边缘
    private float mSideDownX = -1, mSideDownY;

    @Override
    protected ViewBinding getBinding() {
        mBinding = ActivityMusicBinding.inflate(getLayoutInflater());
        return mBinding;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState); // BaseActivity 处理状态栏 edge-to-edge

        mBinding.musicTabHome.setOnClickListener(v -> switchTab(0));
        mBinding.musicTabLib.setOnClickListener(v -> switchTab(1));
        mBinding.musicTabSearch.setOnClickListener(v -> switchTab(2));
        mBinding.musicTabSetting.setOnClickListener(v -> switchTab(3));

        // 迷你播放条：播放/暂停切换 + 显示当前歌曲 + 点击展开播放页
        mBinding.musicMiniPlay.setOnClickListener(v -> MusicPlayer.get().togglePlay());
        mBinding.musicMini.setOnClickListener(v -> startActivity(new Intent(this, MusicPlayActivity.class)));
        MusicPlayer.get().setListener(new MusicPlayer.Listener() {
            @Override
            public void onSongChanged(MusicSong song, boolean playing) {
                runOnUiThread(() -> updateMini(song, playing));
            }
            @Override
            public void onProgress(long posMs, long durMs) { }
        });
        updateMini(MusicPlayer.get().currentSong(), MusicPlayer.get().isPlaying());

        applyTheme();
        applyFullscreen();
        initSideNav();
        // 状态栏避让：edge-to-edge 下根布局加状态栏高度 padding（平台切换按钮不再顶到状态栏）
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(mBinding.getRoot(), (v, insets) -> {
            androidx.core.graphics.Insets sb = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars());
            v.setPadding(0, sb.top, 0, sb.bottom);
            return insets;
        });
        switchTab(0);
    }

    /** 首页全屏：隐藏迷你播放条 + 底部 tab（仅首页生效，读"首页全屏"设置） */
    private void applyFullscreen() {
        boolean fs = MusicEngine.getBool(this, "首页全屏", true);
        int vis = fs ? View.GONE : View.VISIBLE;
        mBinding.musicMini.setVisibility(fs && MusicPlayer.get().currentSong() != null ? View.VISIBLE : View.GONE);
        mBinding.musicBottomBar.setVisibility(vis);
    }

    /**
     * ★ 应用外观（对标 am-4u2 深色态）：音乐版块整体黑底 #000000，
     * 底部导航 = 磨砂胶囊 rgba(28,28,30,.82)，选中项主色 --pink。
     */
    private void applyTheme() {
        mBinding.getRoot().setBackgroundColor(0xFF000000);
        // 迷你条：暗色卡片
        mBinding.musicMini.setBackgroundColor(0xFF16181F);
        mBinding.musicMiniTitle.setTextColor(0xFFFFFFFF);
        mBinding.musicMiniSinger.setTextColor(0xFF8A8F99);
        highlightTabs(currentTab);
    }

    /** 更新迷你播放条 */
    private void updateMini(MusicSong song, boolean playing) {
        if (song == null) {
            mBinding.musicMini.setVisibility(View.GONE);
            return;
        }
        mBinding.musicMini.setVisibility(View.VISIBLE);
        mBinding.musicMiniTitle.setText(song.name);
        mBinding.musicMiniSinger.setText(song.singer);
        mBinding.musicMiniPlay.setImageResource(
                playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // 播放器单例不释放（后台继续播），但清监听
        MusicPlayer.get().setListener(null);
    }

    private void switchTab(int index) {
        if (index == currentTab && getSupportFragmentManager().getFragments().size() > 0) return;
        currentTab = index;
        Fragment fragment;
        switch (index) {
            case 1: fragment = new MusicLibFragment(); break;
            case 2: fragment = new MusicSearchFragment(); break;
            case 3: fragment = new MusicSettingFragment(); break;
            default: fragment = new MusicHomeFragment(); break;
        }
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.musicContent, fragment)
                .commit();
        highlightTabs(index);
    }

    /**
     * ★ 底部导航选中态（对标 am-4u2：.tab.on { color: var(--pink) }，
     * 图标同步上色，未选中 rgba(235,235,245,.72)）+ 高亮胶囊底。
     */
    private void highlightTabs(int index) {
        View[] tabs = {mBinding.musicTabHome, mBinding.musicTabLib,
                mBinding.musicTabSearch, mBinding.musicTabSetting};
        for (int i = 0; i < tabs.length; i++) {
            boolean on = (i == index);
            int color = on ? COLOR_PINK : COLOR_TAB_OFF;
            tabs[i].setSelected(on);              // 触发 bg_music_tab_item 高亮
            tabs[i].setTextColor(color);
            Drawable[] ds = tabs[i].getCompoundDrawables();
            Drawable d = ds[1];                    // drawableTop
            if (d != null) {
                d = DrawableCompat.wrap(d).mutate();
                DrawableCompat.setTint(d, color);
                tabs[i].setCompoundDrawables(ds[0], d, ds[2], ds[3]);
            }
        }
    }

    // ================= 侧边版块导航（视频/音乐/阅读） =================
    // 与 HomeActivity 一致：默认隐藏，左侧/右侧边缘手势或返回唤出，覆盖所有音乐版块之上。

    private void initSideNav() {
        mBinding.musicSideOverlay.setOnClickListener(v -> hideSideNav());
        mBinding.musicSideVod.setOnClickListener(v -> onSideSection(0));
        mBinding.musicSideMusic.setOnClickListener(v -> onSideSection(1));
        mBinding.musicSideRead.setOnClickListener(v -> onSideSection(2));
        // 应用图标：镂空无底色，慢速向右（顺时针）旋转
        android.view.animation.RotateAnimation rotate = new android.view.animation.RotateAnimation(
                0, 360,
                android.view.animation.Animation.RELATIVE_TO_SELF, 0.5f,
                android.view.animation.Animation.RELATIVE_TO_SELF, 0.5f);
        rotate.setDuration(8000);
        rotate.setRepeatCount(android.view.animation.Animation.INFINITE);
        rotate.setRepeatMode(android.view.animation.Animation.RESTART);
        mBinding.musicSideAppIcon.startAnimation(rotate);
    }

    private void onSideSection(int section) {
        if (section == 0) {
            // 视频（点播）= App 主页
            startActivity(new Intent(this, HomeActivity.class));
            finish();
        } else if (section == 1) {
            // 音乐 = 当前
        } else {
            // 阅读 待开发
            Toast.makeText(this, "「阅读」版块待开发", Toast.LENGTH_SHORT).show();
        }
        hideSideNav();
    }

    private void showSideNav() {
        if (sideNavVisible) return;
        sideNavVisible = true;
        // 宽 = 屏宽 1/4 + 20dp，高 = 屏高 1/2，距顶 90dp（布局已设）
        android.widget.FrameLayout.LayoutParams lp =
                (android.widget.FrameLayout.LayoutParams) mBinding.musicSideNav.getLayoutParams();
        lp.width = screenW() / 4 + dp2px(20);
        lp.height = screenH() / 2;
        mBinding.musicSideNav.setLayoutParams(lp);
        sideNavWidth = lp.width;
        mBinding.musicSideOverlay.setVisibility(View.VISIBLE);
        mBinding.musicSideNav.setVisibility(View.VISIBLE);
        applyFrostedGlass();
        mBinding.musicSideNav.setTranslationX(sideNavFromLeft ? -sideNavWidth : sideNavWidth); // 从对应侧滑入
        mBinding.musicSideNav.animate().translationX(0).setDuration(220).start();
    }

    /**
     * 磨砂透明底：截取内容区画面 → 降采样模糊（跨版本稳定，无需 RenderEffect）→
     * 圆角裁剪 → 叠加半透明深色。失败兜底为半透明深色 + 圆角。
     */
    private void applyFrostedGlass() {
        try {
            int w = sideNavWidth;
            int h = screenH() / 2;
            int left = sideNavFromLeft ? 0 : screenW() - w; // 面板按方向靠左/靠右
            int top = dp2px(90); // 面板距顶 90dp（与布局 marginTop 一致）
            android.graphics.Bitmap src = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas canvas = new android.graphics.Canvas(src);
            canvas.translate(-left, -top);
            mBinding.musicContent.draw(canvas);
            // 降采样模糊（磨砂核心）
            android.graphics.Bitmap small = android.graphics.Bitmap.createScaledBitmap(src, Math.max(1, w / 8), Math.max(1, h / 8), true);
            android.graphics.Bitmap blur = android.graphics.Bitmap.createScaledBitmap(small, w, h, true);
            android.graphics.Bitmap result = blur.copy(android.graphics.Bitmap.Config.ARGB_8888, true);
            // 叠加半透明深色（磨砂透明底）
            android.graphics.Canvas c2 = new android.graphics.Canvas(result);
            c2.drawColor(0xB3000000);
            RoundedBitmapDrawable rbd = RoundedBitmapDrawableFactory.create(getResources(), result);
            rbd.setCornerRadius(dp2px(20));
            rbd.setAntiAlias(true);
            mBinding.musicSideNav.setBackground(rbd);
        } catch (Throwable t) {
            mBinding.musicSideNav.setBackgroundResource(R.drawable.bg_side_nav);
        }
    }

    private void hideSideNav() {
        if (!sideNavVisible) return;
        sideNavVisible = false;
        mBinding.musicSideNav.animate()
                .translationX(sideNavFromLeft ? -sideNavWidth : sideNavWidth)
                .setDuration(200)
                .withEndAction(() -> {
                    mBinding.musicSideNav.setVisibility(View.GONE);
                    mBinding.musicSideOverlay.setVisibility(View.GONE);
                }).start();
    }

    /** 哪边边缘侧滑就从哪边弹出（不依赖 BackEvent，无高版本 API 引用） */
    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (!sideNavVisible) {
            int edge = dp2px(48);
            int sw = screenW();
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    mSideDownX = ev.getX();
                    mSideDownY = ev.getY();
                    if (mSideDownX <= edge) mSideEdge = -1;
                    else if (mSideDownX >= sw - edge) mSideEdge = 1;
                    else mSideEdge = 0;
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (mSideEdge != 0 && mSideDownX >= 0) {
                        float dx = ev.getX() - mSideDownX;
                        if (Math.abs(dx) > dp2px(60)) {
                            sideNavFromLeft = (mSideEdge == -1);
                            mSideEdge = 0;
                            mSideDownX = -1;
                            showSideNav();
                            return true;
                        }
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    mSideEdge = 0;
                    mSideDownX = -1;
                    break;
            }
        }
        return super.dispatchTouchEvent(ev);
    }

    /** 返回：侧栏可见则收起；子版块先统一回主页（对标 am-4u2 返回手势），再退出 */
    @Override
    protected void onBackInvoked() {
        if (sideNavVisible) {
            hideSideNav();
        } else if (currentTab != 0) {
            switchTab(0);
        } else {
            super.onBackInvoked();
        }
    }

    private int dp2px(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private int screenW() {
        return getResources().getDisplayMetrics().widthPixels;
    }

    private int screenH() {
        return getResources().getDisplayMetrics().heightPixels;
    }
}
