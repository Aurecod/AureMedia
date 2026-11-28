package com.fongmi.android.tv.music;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.ActivityMusicPlaylistDetailBinding;

import com.fongmi.android.tv.music.api.MusicApi;
import com.fongmi.android.tv.music.api.MusicNet;
import com.fongmi.android.tv.music.model.MusicPlaylist;
import com.fongmi.android.tv.music.model.MusicSong;
import com.fongmi.android.tv.music.play.MusicPlayer;
import com.fongmi.android.tv.music.ui.MusicTokens;
import com.fongmi.android.tv.music.ui.MusicViews;
import com.fongmi.android.tv.ui.base.BaseActivity;

import java.util.ArrayList;
import java.util.List;

/**
 * 歌单详情页 —— 对标 am-4u2 openPlaylistDetail：
 * 歌单头（封面 + 名称 + N 首·平台 + 简介）+ 该歌单全部歌曲列表，点击播放。
 */
public class MusicPlaylistDetailActivity extends BaseActivity {

    private ActivityMusicPlaylistDetailBinding mBinding;
    private String mId;
    private String mPlatform;
    private ScrollView mScrollView;
    private LinearLayout mBody;
    private LinearLayout mSongs;
    private TextView mStatus;

    @Override
    protected ViewBinding getBinding() {
        mBinding = ActivityMusicPlaylistDetailBinding.inflate(getLayoutInflater());
        return mBinding;
    }

    public static void start(Context ctx, MusicPlaylist p) {
        Intent i = new Intent(ctx, MusicPlaylistDetailActivity.class);
        i.putExtra("id", p.id);
        i.putExtra("platform", p.platform);
        i.putExtra("name", p.name);
        ctx.startActivity(i);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mId = getIntent().getStringExtra("id");
        mPlatform = getIntent().getStringExtra("platform");
        String name = getIntent().getStringExtra("name");

        mScrollView = MusicViews.scrollWrap(this);
        mBody = MusicViews.body(this);
        mScrollView.addView(mBody);

        // 顶栏
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(MusicTokens.dp(this, 10), 0, MusicTokens.dp(this, 12), 0);
        top.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView back = MusicViews.text(this, "←", 22, MusicTokens.LABEL);
        back.setGravity(Gravity.CENTER);
        back.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(MusicTokens.dp(this, 40),
                MusicTokens.dp(this, 40));
        back.setLayoutParams(blp);
        top.addView(back);
        TextView title = MusicViews.bold(this, name == null || name.isEmpty() ? "歌单" : name, 16, MusicTokens.LABEL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
tlp.setMargins(MusicTokens.dp(this, 8), 0, 0, 0);
        title.setLayoutParams(tlp);
        top.addView(title);
        mBody.addView(top);

        mSongs = MusicViews.body(this);
        mBody.addView(mSongs);

        mStatus = MusicViews.loading(this);
        mBody.addView(mStatus);

        load();
        mBinding.pldRoot.addView(mScrollView);
    }

    private void load() {
        final String id = mId;
        final String plat = mPlatform;
        MusicNet.run(() -> {
            Object[] r = new Object[2];
            r[0] = MusicApi.playlistDetail(plat, id);
            r[1] = MusicApi.playlistSongs(plat, id);
            return r;
        }, resultObj -> {
            final Object[] result = (Object[]) resultObj;
            if (result == null) {
                mStatus.setText("加载失败，请重试");
                return;
            }
            MusicPlaylist p = (MusicPlaylist) result[0];
            @SuppressWarnings("unchecked")
            List<MusicSong> songs = (List<MusicSong>) result[1];
            buildHead(p, songs);
            buildSongs(songs);
            mBody.removeView(mStatus);
            if (songs.isEmpty()) {
                mBody.addView(MusicViews.empty(this, "该歌单暂无可播放歌曲"));
            }
        });
    }

    /** 歌单头：封面 104dp + 名称 + N 首·平台 + 简介 */
    private void buildHead(MusicPlaylist p, List<MusicSong> songs) {
        if (p == null) return;
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setPadding(MusicTokens.dp(this, 2), MusicTokens.dp(this, 8),
                MusicTokens.dp(this, 2), MusicTokens.dp(this, 12));
        head.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int size = MusicTokens.dp(this, 104);
        FrameLayout coverWrap = new FrameLayout(this);
        coverWrap.setBackground(MusicTokens.rounded(MusicTokens.SURFACE2, MusicTokens.dp(this, 12)));
        coverWrap.setClipToOutline(true);
        coverWrap.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        ImageView cover = new ImageView(this);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        coverWrap.addView(cover);
        head.addView(coverWrap);
        MusicViews.loadCover(this, cover, p, MusicTokens.dp(this, 12));

        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
mlp.setMargins(MusicTokens.dp(this, 14), 0, 0, 0);
        meta.setLayoutParams(mlp);

        TextView name = MusicViews.bold(this, p.name, 18, MusicTokens.LABEL);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        meta.addView(name);

        StringBuilder sub = new StringBuilder();
        sub.append(songs.size()).append(" 首 · ").append(MusicApi.name(p.platform));
        if (p.playCount > 0) sub.append(" · ").append(MusicTokens.count(p.playCount));
        TextView subTv = MusicViews.text(this, sub.toString(), 12, MusicTokens.PINK);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
slp.setMargins(0, MusicTokens.dp(this, 4), 0, 0);
        subTv.setLayoutParams(slp);
        meta.addView(subTv);

        if (p.desc != null && !p.desc.isEmpty()) {
            TextView desc = MusicViews.text(this, p.desc.trim(), 12, MusicTokens.LABEL3);
            desc.setMaxLines(4);
            desc.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
dlp.setMargins(0, MusicTokens.dp(this, 6), 0, 0);
            desc.setLayoutParams(dlp);
            meta.addView(desc);
        }
        head.addView(meta);
        mBody.addView(head, 0);
    }

    /** 全部歌曲列表 */
    private void buildSongs(List<MusicSong> songs) {
        List<MusicSong> queue = new ArrayList<>(songs);
        for (int i = 0; i < queue.size(); i++) {
            final int idx = i;
            final MusicSong s = queue.get(i);
            mSongs.addView(MusicViews.songRow(this, i + 1, s, v -> {
                if (!MusicApi.canPlay(s.platform)) {
                    com.fongmi.android.tv.utils.Notify.show("该平台暂不提供播放地址，请换平台");
                    return;
                }
                MusicPlayer.get().play(this, s, queue, idx);
                startActivity(new Intent(this, MusicPlayActivity.class));
            }));
        }
    }
}
