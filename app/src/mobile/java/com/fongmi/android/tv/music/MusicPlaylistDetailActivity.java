package com.fongmi.android.tv.music;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.ActivityMusicPlaylistDetailBinding;
import com.fongmi.android.tv.music.ui.MusicPlayer;
import com.fongmi.android.tv.ui.base.BaseActivity;

import java.util.ArrayList;
import java.util.List;

/**
 * 歌单详情页（对标 am-4u2 openPlaylistDetail）：
 * 点击主页歌单卡 → 歌单头（封面/名称/歌曲数/平台/简介）+ 该歌单全部歌曲列表，点击播放。
 */
public class MusicPlaylistDetailActivity extends BaseActivity {

    private ActivityMusicPlaylistDetailBinding mBinding;
    private String mId;
    private String mPlatform;
    private MusicPlaylist mPlaylist;
    private List<MusicSong> mSongs = new ArrayList<>();

    public static void start(Context ctx, MusicPlaylist p) {
        Intent i = new Intent(ctx, MusicPlaylistDetailActivity.class);
        i.putExtra("id", p.id);
        i.putExtra("platform", p.platform);
        ctx.startActivity(i);
    }

    @Override
    protected ViewBinding getBinding() {
        mBinding = ActivityMusicPlaylistDetailBinding.inflate(getLayoutInflater());
        return mBinding;
    }

    @Override
    protected void onCreate(@Nullable android.os.Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mId = getIntent().getStringExtra("id");
        mPlatform = getIntent().getStringExtra("platform");
        mBinding.pldBack.setOnClickListener(v -> finish());
        load();
    }

    private void load() {
        if (mId == null) {
            mBinding.pldStatus.setText("歌单信息缺失");
            return;
        }
        new Thread(() -> {
            final MusicPlaylist detail = MusicEngine.playlistDetail(this, mPlatform, mId);
            final List<MusicSong> songs = MusicEngine.playlistSongs(this, mPlatform, mId);
            runOnUiThread(() -> {
                mPlaylist = detail;
                mSongs = songs;
                String name = detail != null && !detail.name.isEmpty() ? detail.name : mBinding.pldTitle.getText().toString();
                if (detail != null && !detail.name.isEmpty()) mBinding.pldTitle.setText(detail.name);
                buildHead(name, detail, songs);
                buildSongList(songs);
                if (songs.isEmpty()) mBinding.pldStatus.setText("该歌单暂无可播放歌曲");
                else mBinding.pldStatus.setText("");
            });
        }, "music-playlist-detail").start();
    }

    /** 歌单头：封面 + 名称 + N 首 · 平台 + 简介 */
    private void buildHead(String name, MusicPlaylist detail, List<MusicSong> songs) {
        LinearLayout head = mBinding.pldHead;
        head.removeAllViews();
        int coverSize = dp(104);

        // 封面（圆角 12）
        FrameLayout wrap = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF1F232C);
        bg.setCornerRadius(dp(12));
        wrap.setBackground(bg);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(coverSize, coverSize));
        ImageView cover = new ImageView(this);
        cover.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        wrap.addView(cover);
        head.addView(wrap);

        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mlp.setMarginStart(dp(14));
        meta.setLayoutParams(mlp);

        TextView nameTv = new TextView(this);
        nameTv.setText(name);
        nameTv.setTextSize(18);
        nameTv.setTextColor(Color.WHITE);
        nameTv.setTypeface(nameTv.getTypeface(), android.graphics.Typeface.BOLD);
        nameTv.setMaxLines(2);
        nameTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        meta.addView(nameTv);

        // N 首 · 平台名
        StringBuilder sub = new StringBuilder();
        sub.append(songs.size()).append(" 首");
        String pName = platformDisplayName(mPlatform);
        if (pName != null && !pName.isEmpty()) sub.append(" · ").append(pName);
        if (detail != null && detail.playCount > 0) sub.append(" · ").append(playCountText(detail.playCount));
        TextView subTv = new TextView(this);
        subTv.setText(sub.toString());
        subTv.setTextSize(12);
        subTv.setTextColor(0xFFE84393);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.setMarginTop(dp(4));
        subTv.setLayoutParams(slp);
        meta.addView(subTv);

        // 简介
        if (detail != null && detail.desc != null && !detail.desc.isEmpty()) {
            TextView descTv = new TextView(this);
            descTv.setText(detail.desc.trim());
            descTv.setTextSize(12);
            descTv.setTextColor(0xFF8A8F99);
            descTv.setMaxLines(4);
            descTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.setMarginTop(dp(6));
            descTv.setLayoutParams(dlp);
            meta.addView(descTv);
        }
        head.addView(meta);

        // 加载封面
        String coverUrl = detail != null ? detail.cover : "";
        if (coverUrl != null && !coverUrl.isEmpty()) {
            try {
                com.bumptech.glide.Glide.with(this).load(coverUrl).transform(
                        new com.bumptech.glide.load.resource.bitmap.RoundedCorners(dp(12))).into(cover);
                return;
            } catch (Throwable ignored) { }
        }
        // 无封面：首字占位
        TextView ph = new TextView(this);
        ph.setText(name != null && !name.isEmpty() ? name.substring(0, Math.min(1, name.length())) : "♪");
        ph.setTextSize(30);
        ph.setTextColor(0xFF8A8F99);
        ph.setGravity(Gravity.CENTER);
        ph.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        wrap.addView(ph);
    }

    /** 全部歌曲列表 */
    private void buildSongList(List<MusicSong> songs) {
        LinearLayout list = mBinding.pldSongs;
        list.removeAllViews();
        for (int i = 0; i < songs.size(); i++) {
            list.addView(buildRow(songs.get(i), i));
        }
    }

    /** 歌曲行（与主页样式一致：序号 + 名称 + 歌手，点击播放并带入整表队列） */
    private View buildRow(final MusicSong s, final int index) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(10), dp(8), dp(10));

        TextView num = new TextView(this);
        num.setText("▶");
        num.setTextSize(13);
        num.setTextColor(MusicEngine.platformColor(MusicEngine.getPlatform(this)));
        num.setPadding(0, 0, dp(10), 0);
        row.addView(num);

        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.VERTICAL);
        meta.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        row.addView(meta);

        TextView name = new TextView(this);
        name.setText(s.name);
        name.setTextSize(14);
        name.setTextColor(Color.WHITE);
        meta.addView(name);

        TextView singer = new TextView(this);
        singer.setText(s.singer);
        singer.setTextSize(12);
        singer.setTextColor(0xFF8A8F99);
        meta.addView(singer);

        row.setOnClickListener(v -> {
            String url = MusicEngine.resolveUrl(this, s);
            if (url == null) {
                Toast.makeText(this, s.source + " 播放受限", Toast.LENGTH_SHORT).show();
                return;
            }
            // 整表队列：切歌可上下首
            MusicPlayer.get().play(this, s, mSongs, index);
        });
        return row;
    }

    /** 平台中文名（am-4u2 用平台官方名） */
    private String platformDisplayName(String platform) {
        int i = MusicEngine.platformIndex(platform);
        String[] names = MusicEngine.platformNames();
        if (names == null || i < 0 || i >= names.length) return "";
        return names[i];
    }

    private String playCountText(long c) {
        if (c >= 100000000) return (c / 100000000) + "亿";
        if (c >= 10000) return (c / 10000) + "万";
        return String.valueOf(c);
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
