package com.fongmi.android.tv.music;

import android.os.Bundle;
import android.view.MotionEvent;

import androidx.activity.OnBackPressedCallback;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.ActivityMusicBinding;
import com.fongmi.android.tv.ui.base.BaseActivity;

/**
 * 音乐版块外壳 —— CyShineMusic 对标移植。
 * 当前为核心层（QuickJS 音源运行时 + 数据模型）移植期间的黑底占位，
 * 后续扩展为真实外壳（顶栏 + 底部导航 + 主页发现）。
 *
 * 侧栏交互（对标 HomeActivity）：
 * - 返回键：侧栏隐藏时唤出侧栏；侧栏可见时关闭侧栏（不退出，由侧栏内选择离开）。
 * - 手势：左侧边缘向右滑出唤出侧栏（不做方向感知，侧栏恒从左侧出）。
 */
public class MusicActivity extends BaseActivity {

    private ActivityMusicBinding mBinding;
    private boolean sideNavVisible = false;

    private final OnBackPressedCallback mSideBack = new OnBackPressedCallback(true) {
        @Override
        public void handleOnBackPressed() {
            if (sideNavVisible) {
                hideSideNav();
            } else {
                // 返回键唤出侧栏（音乐版块不直接退出，经侧栏选择离开）
                showSideNav();
            }
        }
    };

    @Override
    protected ViewBinding getBinding() {
        if (mBinding == null) {
            mBinding = ActivityMusicBinding.inflate(getLayoutInflater());
        }
        return mBinding;
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        // mBinding 已由 getBinding() 懒加载（onCreate 先于 initView 调用）
        mBinding.musicPlaceholder.setVisibility(android.view.View.VISIBLE);

        // 后添加，OnBackPressedDispatcher 按 LIFO 先执行本回调（优先于 BaseActivity 的）
        getOnBackPressedDispatcher().addCallback(this, mSideBack);

        mBinding.musicSideOverlay.setOnClickListener(v -> hideSideNav());
        mBinding.musicSideVod.setOnClickListener(v -> {
            hideSideNav();
            finish(); // 视频 = 回主页（当前 App）
        });
        mBinding.musicSideRead.setOnClickListener(v -> {
            hideSideNav();
            NotifyPlaceholder.show(this, "「阅读」版块待开发");
        });
    }

    private void showSideNav() {
        if (sideNavVisible) return;
        sideNavVisible = true;
        mBinding.musicSideOverlay.setVisibility(android.view.View.VISIBLE);
        mBinding.musicSideNav.setVisibility(android.view.View.VISIBLE);
        mBinding.musicSideNav.setTranslationX(-mBinding.musicSideNav.getWidth());
        mBinding.musicSideNav.animate().translationX(0).setDuration(220).start();
        mSideBack.setEnabled(true);
    }

    private void hideSideNav() {
        if (!sideNavVisible) return;
        sideNavVisible = false;
        mBinding.musicSideNav.animate().translationX(-mBinding.musicSideNav.getWidth()).setDuration(180).withEndAction(() -> {
            mBinding.musicSideNav.setVisibility(android.view.View.GONE);
            mBinding.musicSideOverlay.setVisibility(android.view.View.GONE);
        }).start();
        mSideBack.setEnabled(true); // 保持消费返回键（下次仍唤出侧栏）
    }

    /**
     * 手势：左侧边缘向右滑出唤出侧栏（不做方向感知，侧栏恒从左侧出）。
     */
    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (sideNavVisible) {
            // 侧栏展开时点侧栏外关闭
            if (ev.getAction() == MotionEvent.ACTION_DOWN && ev.getX() > dp(280)) {
                hideSideNav();
            }
        } else if (ev.getAction() == MotionEvent.ACTION_DOWN && ev.getX() <= dp(48)) {
            mEdgeDownX = ev.getX();
            mEdgeDownY = ev.getY();
        } else if (ev.getAction() == MotionEvent.ACTION_MOVE && mEdgeDownX >= 0) {
            if (ev.getX() - mEdgeDownX > dp(48)) {
                showSideNav();
                mEdgeDownX = -1;
            }
        } else if (ev.getAction() == MotionEvent.ACTION_UP || ev.getAction() == MotionEvent.ACTION_CANCEL) {
            mEdgeDownX = -1;
        }
        return super.dispatchTouchEvent(ev);
    }

    private float mEdgeDownX = -1;
    private float mEdgeDownY;

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    /** 占位提示（核心层完成后移除）。 */
    private static class NotifyPlaceholder {
        static void show(MusicActivity activity, String text) {
            android.widget.Toast.makeText(activity, text, android.widget.Toast.LENGTH_SHORT).show();
        }
    }
}
