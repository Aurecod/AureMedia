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
 * 侧栏：全局共享 view_side_nav + SideNavController（所有版块父级）。
 * - 返回键：侧栏隐藏时唤出侧栏；侧栏可见时关闭（经侧栏选择离开）。
 * - 手势：左侧边缘向右滑出唤出侧栏（不做方向感知，恒从左侧出）。
 */
public class MusicActivity extends BaseActivity {

    private ActivityMusicBinding mBinding;
    private SideNavController mSideNav;

    private final OnBackPressedCallback mSideBack = new OnBackPressedCallback(true) {
        @Override
        public void handleOnBackPressed() {
            if (!mSideNav.onBackPressed()) {
                // 侧栏未展开时：返回键唤出侧栏（音乐版块不直接退出，经侧栏离开）
                mSideNav.show();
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

        // 全局侧栏（当前在音乐版块 → 高亮音乐项）
        mSideNav = new SideNavController(this, mBinding.sideNavRoot, mBinding.musicRoot, section -> {
            if (section == 0) finish(); // 视频 = 回主页（当前 App）
            else if (section == 2) NotifyPlaceholder.show(this, "「阅读」版块待开发");
        });
        mSideNav.setCurrent(1);

        // 后添加，OnBackPressedDispatcher 按 LIFO 先执行本回调（优先于 BaseActivity 的）
        getOnBackPressedDispatcher().addCallback(this, mSideBack);
    }

    /** 手势：左侧边缘向右滑出唤出侧栏（不做方向感知，恒从左侧出）。 */
    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        if (mSideNav.isVisible()) {
            if (ev.getAction() == MotionEvent.ACTION_DOWN && ev.getX() > dp(280)) {
                mSideNav.hide();
            }
        } else if (ev.getAction() == MotionEvent.ACTION_DOWN && ev.getX() <= dp(48)) {
            mEdgeDownX = ev.getX();
        } else if (ev.getAction() == MotionEvent.ACTION_MOVE && mEdgeDownX >= 0) {
            if (ev.getX() - mEdgeDownX > dp(48)) {
                mSideNav.show();
                mEdgeDownX = -1;
            }
        } else if (ev.getAction() == MotionEvent.ACTION_UP || ev.getAction() == MotionEvent.ACTION_CANCEL) {
            mEdgeDownX = -1;
        }
        return super.dispatchTouchEvent(ev);
    }

    private float mEdgeDownX = -1;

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
