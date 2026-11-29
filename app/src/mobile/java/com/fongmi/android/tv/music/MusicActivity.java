package com.fongmi.android.tv.music;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.ActivityMusicBinding;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.Notify;

/**
 * 音乐版块外壳 —— 由全局 SideNavController 驱动侧栏（视频/音乐/阅读），
 * 当前版块=音乐，侧栏高亮。核心层（QuickJS 音源运行时等）移植完成后，
 * 此外壳挂载真实内容。
 */
public class MusicActivity extends BaseActivity {

    private ActivityMusicBinding mBinding;
    private SideNavController sideNav;

    @Override
    protected ViewBinding getBinding() {
        if (mBinding == null) {
            mBinding = ActivityMusicBinding.inflate(getLayoutInflater());
        }
        return mBinding;
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        sideNav = SideNavController.attach(this, mBinding.getRoot(), mBinding.sideNavRoot.getRoot(), "music", id -> {
            if ("video".equals(id)) {
                finish();
            } else if ("read".equals(id)) {
                Notify.show("「阅读」版块待开发");
            }
        });
    }

    @Override
    protected void initEvent() {
    }

    @Override
    protected void onBackInvoked() {
        // 侧栏隐藏→唤出侧栏；侧栏可见→退出（与 Home 语义一致）
        if (sideNav != null) {
            if (sideNav.isVisible()) {
                finish();
                return;
            }
            sideNav.show();
            return;
        }
        finish();
    }

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        if (sideNav != null && sideNav.handleTouch(ev)) return true;
        return super.dispatchTouchEvent(ev);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
    }
}
