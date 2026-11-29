package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.fongmi.android.tv.music.model.PlaylistSummary;
import com.fongmi.android.tv.utils.ResUtil;

/**
 * ★ 精选歌单卡片 —— 对标 CyShineMusic _PlaylistGridCard。
 * 封面 1:1 圆角 + 名称（2 行）+ 创建者 · 播放数。
 */
public class PlaylistSummaryCard extends FrameLayout {

    public interface OnTap {
        void onClick(PlaylistSummary playlist);
    }

    private final Context context;
    private final PlaylistSummary playlist;

    public PlaylistSummaryCard(Context context, PlaylistSummary playlist) {
        super(context);
        this.context = context;
        this.playlist = playlist;
        build();
    }

    public void setOnTap(OnTap onTap) {
        setOnClickListener(v -> { if (onTap != null) onTap.onClick(playlist); });
    }

    private void build() {
        setBackground(rounded(MusicTokens.SURFACE_CONTAINER, MusicTokens.CARD_RADIUS));
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(8), dp(8), dp(8), dp(8));
        addView(column, new LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 封面（1:1，圆角裁剪，Glide 加载网络图，失败回退文字）
        FrameLayout cover = new FrameLayout(context);
        cover.setBackground(rounded(MusicTokens.SECONDARY_CONTAINER, MusicTokens.CARD_RADIUS - 4));
        ImageView coverImg = new ImageView(context);
        coverImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        coverImg.setClipToOutline(true);
        coverImg.setBackground(rounded(MusicTokens.SECONDARY_CONTAINER, MusicTokens.CARD_RADIUS - 4));
        coverImg.setLayoutParams(new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        cover.addView(coverImg);
        String coverUrl = playlist == null || playlist.coverUrl == null ? "" : playlist.coverUrl;
        com.fongmi.android.tv.utils.ImgUtil.load(
            playlist == null || playlist.name == null ? "" : playlist.name,
            coverUrl, coverImg);
        column.addView(cover, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 名称（2 行）+ 创建者
        TextView name = new TextView(context);
        name.setText(playlist == null || playlist.name == null ? "" : playlist.name);
        name.setTextColor(MusicTokens.ON_SURFACE);
        name.setTextSize(13f);
        name.setMaxLines(2);
        name.setPadding(0, dp(6), 0, 0);
        column.addView(name);

        TextView sub = new TextView(context);
        String creator = playlist == null || playlist.creator == null ? "" : playlist.creator;
        String count = playlist != null && playlist.playCount > 0
            ? " · " + formatCount(playlist.playCount) : "";
        sub.setText((creator.isEmpty() ? "未知" : creator) + count);
        sub.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        sub.setTextSize(10.5f);
        sub.setPadding(0, dp(2), 0, 0);
        column.addView(sub);
    }

    private static String formatCount(int n) {
        if (n >= 10000) return (n / 10000f) + "万";
        return String.valueOf(n);
    }

    private int dp(int v) {
        return ResUtil.dp2px(v);
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }
}
