package com.fongmi.android.tv.music;

import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.ActivityMusicPlayBinding;
import com.fongmi.android.tv.music.ui.DownloadPage;
import com.fongmi.android.tv.ui.base.BaseActivity;

/**
 * ★ 下载历史页 —— 对标 CyShineMusic DownloadHistoryPage。
 */
public class DownloadActivity extends BaseActivity {

    private ActivityMusicPlayBinding mBinding;

    @Override
    protected ViewBinding getBinding() {
        if (mBinding == null) {
            mBinding = ActivityMusicPlayBinding.inflate(getLayoutInflater());
        }
        return mBinding;
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        DownloadPage page = new DownloadPage(this);
        mBinding.root.removeAllViews();
        mBinding.root.addView(page.build(), new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    @Override
    protected void initEvent() {
    }
}
