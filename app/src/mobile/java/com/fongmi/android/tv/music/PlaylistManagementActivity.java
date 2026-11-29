package com.fongmi.android.tv.music;

import android.content.Intent;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.ActivityMusicPlayBinding;
import com.fongmi.android.tv.music.store.PlaylistStore;
import com.fongmi.android.tv.music.ui.PlaylistPage;
import com.fongmi.android.tv.ui.base.BaseActivity;

/**
 * ★ 播放列表管理页 —— 对标 CyShineMusic PlaylistManagementPage。
 * 歌单列表（新建/重命名/删除）；点歌单进 PlaylistDetailActivity。
 */
public class PlaylistManagementActivity extends BaseActivity {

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
        PlaylistPage page = new PlaylistPage(this, playlist -> {
            Intent intent = new Intent(this, PlaylistDetailActivity.class);
            intent.putExtra("playlistId", playlist.id);
            startActivity(intent);
        });
        mBinding.root.removeAllViews();
        mBinding.root.addView(page.build(), new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    @Override
    protected void initEvent() {
    }
}
