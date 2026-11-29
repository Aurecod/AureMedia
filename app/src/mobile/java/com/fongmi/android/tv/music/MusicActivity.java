package com.fongmi.android.tv.music;

import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.databinding.ActivityMusicBinding;
import com.fongmi.android.tv.music.api.MusicApi;
import com.fongmi.android.tv.music.model.MusicSong;
import com.fongmi.android.tv.music.play.MusicPlayer;
import com.fongmi.android.tv.music.store.MusicLibStore;
import com.fongmi.android.tv.music.ui.MusicHomeFragment;
import com.fongmi.android.tv.music.ui.MusicLibFragment;
import com.fongmi.android.tv.music.ui.MusicSearchFragment;
import com.fongmi.android.tv.music.ui.MusicSettingFragment;
import com.fongmi.android.tv.music.ui.MusicTokens;
import com.fongmi.android.tv.music.ui.MusicViews;
import com.fongmi.android.tv.ui.activity.HomeActivity;
import com.fongmi.android.tv.ui.base.BaseActivity;

import java.util.List;

/**
 * 音乐模块外壳 —— 对齐 am-4u2：黑底 #000000、顶部平台切换胶囊、4 个版块 tab
 * （主页 / 资料库 / 搜索 / 设置）、迷你播放条 .mini、悬浮磨砂胶囊底部导航 .tabbar、
 * 侧边版块导航（覆盖所有音乐版块之上，边缘侧滑或返回唤出）。
 */
public class MusicActivity extends BaseActivity {

    private ActivityMusicBinding mBinding;
    private int currentTab = 0;
    private MusicHomeFragment mHomeFragment;

    // ★ 侧边版块导航（覆盖所有音乐版块之上）：默认隐藏，返回/边缘侧滑唤出
    private boolean sideNavVisible;
    private final OnBackPressedCallback mSideBack = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            hideSideNav();
        }
    };
    private int sideNavWidth;
    private boolean sideNavFromLeft = true;
    private int mSideEdge;
    private float mSideDownX = -1, mSideDownY;

    @Override
    protected ViewBinding getBinding() {
        mBinding = ActivityMusicBinding.inflate(getLayoutInflater());
        return mBinding;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState); // BaseActivity 处理状态栏 edge-to-edge
        MusicPlayer.init(this);

        initTabs();
        initPlatBtn();
        initMini();
        initSideNav();
        getOnBackPressedDispatcher().addCallback(this, mSideBack);

        // 状态栏避让：edge-to-edge 下根布局加状态栏高度 padding
        ViewCompat.setOnApplyWindowInsetsListener(mBinding.getRoot(), (v, insets) -> {
            int top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            int bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            v.setPadding(0, top, 0, bottom);
            return insets;
        });

        if (savedInstanceState == null) selectTab(0);
    }

    @Override
    protected void onResume() {
        super.onResume();
        MusicPlayer.get().setListener(mPlayerListener);
        updateMini();
    }

    @Override
    protected void onDestroy() {
        MusicPlayer.get().setListener(null);
        super.onDestroy();
    }

    // ==================== 底部 4 tab ====================

    private void initTabs() {
        mBinding.musicTabHome.setOnClickListener(v -> selectTab(0));
        mBinding.musicTabLib.setOnClickListener(v -> selectTab(1));
        mBinding.musicTabSearch.setOnClickListener(v -> selectTab(2));
        mBinding.musicTabSetting.setOnClickListener(v -> selectTab(3));
    }

    private void selectTab(int tab) {
        if (tab == currentTab && getSupportFragmentManager().getFragments().size() > 0) return;
        currentTab = tab;
        Fragment f;
        switch (tab) {
            case 1:
                f = new MusicLibFragment();
                break;
            case 2:
                f = new MusicSearchFragment();
                break;
            case 3:
                f = new MusicSettingFragment();
                break;
            default:
                mHomeFragment = new MusicHomeFragment();
                f = mHomeFragment;
                break;
        }
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.musicContent, f)
                .commitAllowingStateLoss();
        highlightTab(tab);
    }

    /** .tab.on：选中主色 #FA2D48 + 图标同色 + 高亮底 */
    private void highlightTab(int tab) {
        View[] tabs = {
                mBinding.musicTabHome, mBinding.musicTabLib,
                mBinding.musicTabSearch, mBinding.musicTabSetting,
        };
        for (int i = 0; i < tabs.length; i++) {
            View t = tabs[i];
            boolean on = (i == tab);
            int color = on ? MusicTokens.PINK : MusicTokens.LABEL3;
            t.setSelected(on);
            ((TextView) t).setTextColor(color);
            Drawable[] d = ((TextView) t).getCompoundDrawables();
            if (d[1] != null) {
                Drawable w = d[1].mutate();
                tintDrawable(w, color);
                ((TextView) t).setCompoundDrawables(d[0], w, d[2], d[3]);
            }
        }
    }

    private void tintDrawable(Drawable d, int color) {
        try {
            androidx.core.graphics.drawable.DrawableCompat.setTint(
                    androidx.core.graphics.drawable.DrawableCompat.wrap(d), color);
        } catch (Exception ignored) {
        }
    }

    // ==================== 平台切换胶囊 ====================

    private void initPlatBtn() {
        mBinding.musicPlatBtn.setOnClickListener(v -> showPlatMenu());
    }

    /** 更新平台按钮文字 + 圆点颜色 */
    public void refreshPlatBtn() {
        String p = MusicApi.currentPlatform(this);
        mBinding.musicPlatName.setText(MusicApi.name(p));
        GradientDrawable dot = (GradientDrawable) mBinding.musicPlatDot.getBackground();
        if (dot != null) dot.setColor(MusicApi.color(p));
    }

    /** 平台选择弹层 .plat-menu（暗色 rgba(44,44,46,.72) + 圆角 20dp + 主色选中底） */
    private void showPlatMenu() {
        String cur = MusicApi.currentPlatform(this);
        LinearLayout menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setBackground(MusicTokens.rounded(MusicTokens.SHEET, MusicTokens.dp(this, 20),
                MusicTokens.GLASS_BORDER, 1f));
        menu.setElevation(MusicTokens.dp(this, 16));
        menu.setPadding(MusicTokens.dp(this, 6), MusicTokens.dp(this, 6),
                MusicTokens.dp(this, 6), MusicTokens.dp(this, 6));
        int w = MusicTokens.dp(this, 168);
        final PopupWindow popup = new PopupWindow(menu, w, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        popup.setBackgroundDrawable(MusicTokens.rounded(0x00000000, 0));
        int i = 0;
        for (String p : MusicApi.PLATFORMS) {
            final String plat = p;
            TextView row = new TextView(this);
            row.setText(MusicApi.name(plat));
            row.setTextSize(13);
            row.setTextColor(MusicTokens.LABEL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(MusicTokens.dp(this, 12), MusicTokens.dp(this, 10),
                    MusicTokens.dp(this, 12), MusicTokens.dp(this, 10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            row.setLayoutParams(lp);
            if (p.equals(cur)) {
                row.setBackgroundColor(MusicApi.color(plat));
            }
            final int idx = i++;
            row.setOnClickListener(v -> {
                popup.dismiss();
                MusicApi.setCurrentPlatform(this, plat);
                refreshPlatBtn();
                if (currentTab == 0 && mHomeFragment != null) mHomeFragment.reload();
            });
            menu.addView(row);
        }
        popup.showAsDropDown(mBinding.musicPlatBtn, 0, MusicTokens.dp(this, 4));
    }

    // ==================== 迷你播放条 ====================

    private final MusicPlayer.Listener mPlayerListener = new MusicPlayer.Listener() {
        @Override
        public void onSong(MusicSong song, boolean playing) {
            runOnUiThread(() -> updateMini());
        }

        @Override
        public void onProgress(long posMs, long durMs) {
        }

        @Override
        public void onError(String message) {
            runOnUiThread(() -> com.fongmi.android.tv.utils.Notify.show(message));
        }
    };

    private void initMini() {
        mBinding.musicMiniPlay.setOnClickListener(v -> {
            MusicPlayer.get().toggle();
            updateMini();
        });
        mBinding.musicMini.setOnClickListener(v ->
                startActivity(new Intent(this, MusicPlayActivity.class)));
    }

    /** 刷新迷你条（无当前歌则隐藏） */
    private void updateMini() {
        MusicPlayer player = MusicPlayer.get();
        MusicSong song = player.current();
        if (song == null) {
            mBinding.musicMini.setVisibility(View.GONE);
            return;
        }
        mBinding.musicMini.setVisibility(View.VISIBLE);
        mBinding.musicMiniTitle.setText(song.name);
        mBinding.musicMiniSinger.setText(song.artistText());
        mBinding.musicMiniPlay.setImageResource(
                player.isPlaying() ? android.R.drawable.ic_media_pause
                        : android.R.drawable.ic_media_play);
        MusicViews.loadCover(this, mBinding.musicMiniCover, song,
                MusicTokens.dp(this, 40), MusicTokens.dp(this, 8));
    }

    /** 最近播放（迷你条右侧快捷入口） */
    public List<MusicSong> recentList() {
        return MusicLibStore.recent(this);
    }

    // ==================== 侧边版块导航 ====================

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
            startActivity(new Intent(this, HomeActivity.class));
            finish();
        } else if (section == 2) {
            com.fongmi.android.tv.utils.Notify.show("「阅读」版块待开发");
        }
        hideSideNav();
    }
    
    private void showSideNav() {
        if (sideNavVisible) return;
        sideNavVisible = true;
        // 宽 = 屏宽 1/4 + 20dp，高 = 屏高 1/2，距顶 90dp（布局已设）
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) mBinding.musicSideNav.getLayoutParams();
        int sw = getResources().getDisplayMetrics().widthPixels;
        int sh = getResources().getDisplayMetrics().heightPixels;
        lp.width = sw / 4 + MusicTokens.dp(this, 20);
        lp.height = sh / 2;
        mBinding.musicSideNav.setLayoutParams(lp);
        sideNavWidth = lp.width;
        mSideBack.setEnabled(true);
        mBinding.musicSideOverlay.setVisibility(View.VISIBLE);
        mBinding.musicSideNav.setVisibility(View.VISIBLE);
        applyFrostedGlass();
        mBinding.musicSideNav.setTranslationX(sideNavFromLeft ? -sideNavWidth : sideNavWidth);
        mBinding.musicSideNav.animate().translationX(0).setDuration(220).start();
    }

    /**
     * 磨砂透明底：截取面板区域的内容画面 → 降采样模糊 → 圆角裁剪 → 叠加半透明深色。
     * 失败兜底为半透明深色 + 圆角。
     */
    private void applyFrostedGlass() {
        try {
            int w = sideNavWidth;
            int h = getResources().getDisplayMetrics().heightPixels / 2;
            int left = sideNavFromLeft ? 0 : getResources().getDisplayMetrics().widthPixels - w;
            int top = MusicTokens.dp(this, 90); // 面板距顶 90dp（与布局 marginTop 一致）
            android.graphics.Bitmap src = android.graphics.Bitmap.createBitmap(
                    w, h, android.graphics.Bitmap.Config.ARGB_8888);
            android.graphics.Canvas canvas = new android.graphics.Canvas(src);
            canvas.translate(-left, -top);
            mBinding.musicContent.draw(canvas);
            // 降采样模糊（磨砂核心）
            android.graphics.Bitmap small = android.graphics.Bitmap.createScaledBitmap(
                    src, Math.max(1, w / 8), Math.max(1, h / 8), true);
            android.graphics.Bitmap blur = android.graphics.Bitmap.createScaledBitmap(small, w, h, true);
            android.graphics.Bitmap result = blur.copy(android.graphics.Bitmap.Config.ARGB_8888, true);
            // 叠加半透明深色（磨砂透明底）
            android.graphics.Canvas c2 = new android.graphics.Canvas(result);
            c2.drawColor(0xB3000000);
            androidx.core.graphics.drawable.RoundedBitmapDrawable rbd =
                    androidx.core.graphics.drawable.RoundedBitmapDrawableFactory.create(getResources(), result);
            rbd.setCornerRadius(MusicTokens.dp(this, 20));
            rbd.setAntiAlias(true);
            mBinding.musicSideNav.setBackground(rbd);
        } catch (Throwable t) {
            mBinding.musicSideNav.setBackgroundResource(R.drawable.bg_side_nav);
        }
    }

    private void hideSideNav() {
        if (!sideNavVisible) return;
        sideNavVisible = false;
        mSideBack.setEnabled(false);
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
            int edge = MusicTokens.dp(this, 48);
            int sw = getResources().getDisplayMetrics().widthPixels;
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
                        if (Math.abs(dx) > MusicTokens.dp(this, 60)) {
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


}
