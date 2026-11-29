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
 * ★ 精选歌单卡片 —— 对标 CyShineMusic _PlaylistDiscoveryCard（瀑布流卡）。
 * 封面贴顶（上两角圆 18，高=列宽/coverRatio）+ 文本区 padding(13,12,13,13)：
 * 名称 13.5 w600 maxLines2 高38 + 5px + 元信息 11px。圆角 18。
 */
public class PlaylistSummaryCard extends FrameLayout {

    public interface OnTap {
        void onClick(PlaylistSummary playlist);
    }

    private final Context context;
    private final PlaylistSummary playlist;

    public PlaylistSummaryCard(Context context, PlaylistSummary playlist, float coverRatio, int columnWidth) {
        super(context);
        this.context = context;
        this.playlist = playlist;
        build(coverRatio, columnWidth);
    }

    public void setOnTap(OnTap onTap) {
        setOnClickListener(v -> { if (onTap != null) onTap.onClick(playlist); });
    }

    private void build(float coverRatio, int columnWidth) {
        setBackground(rounded(MusicTokens.SURFACE_CONTAINER, 18));
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        addView(column, new LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 封面贴顶：上两角圆 18，高 = 列宽/coverRatio
        int coverH = (int) (columnWidth / Math.max(0.1f, coverRatio));
        FrameLayout cover = new FrameLayout(context);
        GradientDrawable coverBg = new GradientDrawable();
        coverBg.setColor(0xFF2C2C2E);
        coverBg.setCornerRadii(new float[]{
            dp(18), dp(18), dp(18), dp(18), 0, 0, 0, 0});
        cover.setBackground(coverBg);
        ImageView coverImg = new ImageView(context);
        coverImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.addView(coverImg, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        String coverUrl = playlist == null || playlist.coverUrl == null ? "" : playlist.coverUrl;
        String name = playlist == null || playlist.name == null ? "" : playlist.name;
        com.fongmi.android.tv.utils.ImgUtil.load(name, coverUrl, coverImg);
        column.addView(cover, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, coverH));

        // 文本区 padding(13,12,13,13)
        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setPadding(dp(13), dp(12), dp(13), dp(13));

        // 名称 13.5 w600 maxLines2（高 38）
        TextView nameView = new TextView(context);
        nameView.setText(name);
        nameView.setTextColor(MusicTokens.ON_SURFACE);
        nameView.setTextSize(13.5f);
        nameView.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        nameView.setMaxLines(2);
        nameView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nameView.setLineSpacing(0, 1.12f);
        textCol.addView(nameView, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(38)));

        // 元信息 11px（creator / N首 / 播放次数 / {平台}精选）
        TextView sub = new TextView(context);
        sub.setText(summaryMeta());
        sub.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        sub.setTextSize(11f);
        sub.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        sub.setSingleLine(true);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.setMargins(0, dp(5), 0, 0);
        textCol.addView(sub, subLp);

        column.addView(textCol, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private String summaryMeta() {
        if (playlist == null) return "";
        if (playlist.creator != null && !playlist.creator.trim().isEmpty()) {
            return playlist.creator.trim();
        }
        if (playlist.trackCount > 0) return playlist.trackCount + " 首";
        if (playlist.playCount > 0) return formatCount(playlist.playCount) + " 次播放";
        return (playlist.source == null ? "平台" : playlist.source.getLabel()) + "精选";
    }

    private static String formatCount(int n) {
        if (n >= 100000000) return (n / 100000000f) + "亿";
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
