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
        // ★ 收藏的歌单区块（上）+ 播放列表（下）
        com.fongmi.android.tv.music.ui.FavoritePlaylistPage favPage =
            new com.fongmi.android.tv.music.ui.FavoritePlaylistPage(this, playlist -> {
                Intent intent = new Intent(this, LeaderboardDetailActivity.class);
                intent.putExtra("boardId", playlist.id);
                intent.putExtra("source", playlist.source == null ? "" : playlist.source.getCode());
                intent.putExtra("kind", "playlist");
                intent.putExtra("boardName", playlist.name);
                startActivity(intent);
                overridePendingTransition(com.fongmi.android.tv.R.anim.fade_in,
                    com.fongmi.android.tv.R.anim.fade_out); // ★ 淡入淡出
            });
        android.widget.LinearLayout root = new android.widget.LinearLayout(this);
        root.setOrientation(android.widget.LinearLayout.VERTICAL);
        root.setBackgroundColor(com.fongmi.android.tv.music.ui.MusicTokens.SURFACE);
        root.addView(favPage.build(), new android.widget.LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        PlaylistPage page = new PlaylistPage(this, playlist -> {
            Intent intent = new Intent(this, PlaylistDetailActivity.class);
            intent.putExtra("playlistId", playlist.id);
            startActivity(intent);
        }, false); // ★ 收藏区块已避让状态栏，本页不再重复留白
        root.addView(page.build(), new android.widget.LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        mBinding.root.removeAllViews();
        mBinding.root.addView(root, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    @Override
    protected void initEvent() {
    }
}
