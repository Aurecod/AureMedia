package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.fongmi.android.tv.music.api.FeaturedPlaylistApi;
import com.fongmi.android.tv.music.LeaderboardsActivity;
import com.fongmi.android.tv.music.model.MusicSource;
import com.fongmi.android.tv.music.model.PlaylistSummary;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.List;

/**
 * ★ 发现页（发现 tab）—— 对标 CyShineMusic DiscoveryContent。
 * 平台切换胶囊 + LeaderboardSpotlight（排行榜入口 → LeaderboardsPage）+ 精选歌单网格。
 */
public class DiscoveryPage {

    public interface OnBoardTap {
        void onTap(LeaderboardCatalog.Board board);
    }

    private static final String[] PLATFORMS = {"wy", "tx", "kg", "kw"};
    private static final String[] PLATFORM_LABELS = {"网易云", "QQ", "酷狗", "酷我"};

    private final Context context;
    private final OnBoardTap onBoardTap;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String currentSource = "wy";
    private LinearLayout chipRow;
    private TextView[] chipLabels;
    private LinearLayout playlistGrid;
    private TextView playlistHeader;

    public DiscoveryPage(Context context, OnBoardTap onBoardTap) {
        this.context = context;
        this.onBoardTap = onBoardTap;
    }

    public View build() {
        ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundColor(MusicTokens.SURFACE);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), statusBarHeight() + dp(10), dp(14), dp(160));

        // 标题「发现」
        TextView title = new TextView(context);
        title.setText("发现");
        title.setTextSize(22f);
        title.setTextColor(MusicTokens.ON_SURFACE);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-bold",
            android.graphics.Typeface.NORMAL));
        root.addView(title);

        // 平台切换胶囊
        HorizontalScrollView chipScroll = new HorizontalScrollView(context);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipRow = new LinearLayout(context);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipRow.setPadding(0, dp(10), 0, dp(4));
        chipLabels = new TextView[PLATFORMS.length];
        for (int i = 0; i < PLATFORMS.length; i++) {
            final int index = i;
            final TextView chip = new TextView(context);
            chip.setText(PLATFORM_LABELS[i]);
            chip.setTextSize(13f);
            chip.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            chip.setPadding(dp(16), dp(8), dp(16), dp(8));
            chip.setBackground(rounded(0x00000000, 20));
            chip.setOnClickListener(v -> switchSource(PLATFORMS[index], index));
            chipLabels[i] = chip;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(8), 0);
            chipRow.addView(chip, lp);
        }
        chipScroll.addView(chipRow);
        root.addView(chipScroll);

        // LeaderboardSpotlight：排行榜入口（横向卡片）
        LinearLayout spotlight = new LinearLayout(context);
        spotlight.setOrientation(LinearLayout.HORIZONTAL);
        spotlight.setGravity(Gravity.CENTER_VERTICAL);
        spotlight.setBackground(rounded(MusicTokens.SURFACE_CONTAINER, 20));
        spotlight.setPadding(dp(16), dp(14), dp(16), dp(14));
        spotlight.setOnClickListener(v -> openLeaderboards());
        TextView spotTitle = new TextView(context);
        spotTitle.setText("官方排行榜");
        spotTitle.setTextSize(15f);
        spotTitle.setTextColor(MusicTokens.ON_SURFACE);
        spotTitle.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        spotlight.addView(spotTitle, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView spotSub = new TextView(context);
        spotSub.setText("收录 N 个榜单 · 实时掌握流行趋势 ›");
        spotSub.setTextSize(11f);
        spotSub.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        spotlight.addView(spotSub);
        LinearLayout.LayoutParams spotLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        spotLp.setMargins(0, dp(8), 0, dp(8));
        root.addView(spotlight, spotLp);

        // 精选歌单标题
        playlistHeader = new TextView(context);
        playlistHeader.setText("精选歌单");
        playlistHeader.setTextSize(16f);
        playlistHeader.setTextColor(MusicTokens.ON_SURFACE);
        playlistHeader.setTypeface(android.graphics.Typeface.create("sans-serif-bold",
            android.graphics.Typeface.NORMAL));
        playlistHeader.setPadding(0, dp(8), 0, dp(8));
        root.addView(playlistHeader);

        // 精选歌单网格（手动填充）
        playlistGrid = new LinearLayout(context);
        playlistGrid.setOrientation(LinearLayout.VERTICAL);
        root.addView(playlistGrid);

        scroll.addView(root);
        loadFeatured();
        return scroll;
    }

    private void openLeaderboards() {
        android.content.Intent i = new android.content.Intent(context, LeaderboardsActivity.class);
        i.putExtra("source", currentSource);
        i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(i);
    }

    private void switchSource(String source, int index) {
        currentSource = source;
        for (int i = 0; i < chipLabels.length; i++) {
            chipLabels[i].setTextColor(i == index ? MusicTokens.PRIMARY : MusicTokens.ON_SURFACE_VARIANT);
        }
        loadFeatured();
    }

    private void loadFeatured() {
        playlistGrid.removeAllViews();
        playlistHeader.setText("精选歌单 · 加载中");
        FeaturedPlaylistApi.load(musicSource(currentSource), 1, 20,
            FeaturedPlaylistApi.defaultCategory(musicSource(currentSource)),
            new FeaturedPlaylistApi.Callback() {
                @Override
                public void onResult(List<PlaylistSummary> playlists) {
                    handler.post(() -> renderFeatured(playlists));
                }
                @Override
                public void onError(String message) {
                    handler.post(() -> {
                        playlistHeader.setText("精选歌单 · " + message);
                    });
                }
            });
    }

    private void renderFeatured(List<PlaylistSummary> playlists) {
        playlistHeader.setText("精选歌单");
        playlistGrid.removeAllViews();
        if (playlists == null || playlists.isEmpty()) {
            TextView empty = new TextView(context);
            empty.setText("暂时没有精选歌单\n换个分类，或稍后再来");
            empty.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            empty.setTextSize(13f);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(32), 0, dp(32));
            playlistGrid.addView(empty);
            return;
        }
        int columns = columnsFor(context);
        for (int row = 0; row < (playlists.size() + columns - 1) / columns; row++) {
            LinearLayout rowWrap = new LinearLayout(context);
            rowWrap.setOrientation(LinearLayout.HORIZONTAL);
            for (int col = 0; col < columns; col++) {
                int idx = row * columns + col;
                if (idx >= playlists.size()) break;
                PlaylistSummary p = playlists.get(idx);
                PlaylistSummaryCard card = new PlaylistSummaryCard(context, p);
                card.setOnTap(pl -> {
                    // 点精选歌单 → 打开歌单详情（复用 LeaderboardDetailActivity，boardId=歌单id）
                    android.content.Intent i = new android.content.Intent(
                        context, com.fongmi.android.tv.music.LeaderboardDetailActivity.class);
                    i.putExtra("boardId", pl.id);
                    i.putExtra("boardName", pl.name == null ? "" : pl.name);
                    i.putExtra("source", pl.source == null ? "wy" : pl.source.getCode());
                    i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(i);
                });
                // 卡片固定高 = 列宽（封面1:1）+ 文本区 ~52dp，保证封面 weight 1 不塌陷
                int colW = (ResUtil.getScreenWidth(context) - dp(28) - dp(6) * (columns - 1)) / columns;
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    colW + dp(54), 1f);
                lp.setMargins(col == 0 ? 0 : dp(6), dp(6), 0, dp(6));
                rowWrap.addView(card, lp);
            }
            playlistGrid.addView(rowWrap);
        }
    }

    private MusicSource musicSource(String code) {
        switch (code) {
            case "tx": return MusicSource.TX;
            case "kg": return MusicSource.KG;
            case "kw": return MusicSource.KW;
            default: return MusicSource.WY;
        }
    }

    private int statusBarHeight() {
        int id = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? context.getResources().getDimensionPixelSize(id) : 0;
    }

    private int dp(int v) {
        return ResUtil.dp2px(v);
    }

    private static int columnsFor(Context context) {
        int widthDp = ResUtil.getScreenWidth(context) / Math.max(1, ResUtil.dp2px(1));
        if (widthDp >= 1000) return 5;
        if (widthDp >= 720) return 4;
        if (widthDp >= 500) return 3;
        return 2;
    }

    private android.graphics.drawable.GradientDrawable rounded(int color, int radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }
}
