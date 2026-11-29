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
import com.fongmi.android.tv.music.ui.LeaderboardCatalog;
import com.fongmi.android.tv.music.ui.LeaderboardPreviewCard;
import com.fongmi.android.tv.music.ui.LeaderboardPreviewLoader;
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
    private final Runnable onSearch;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String currentSource = "wy";
    private LinearLayout chipRow;
    private TextView[] chipLabels;
    private LinearLayout playlistGrid;
    private TextView playlistHeader;
    private ScrollView scroll;
    private LinearLayout leftCol;
    private LinearLayout rightCol;
    private float leftH;
    private float rightH;
    private int featuredPage = 1;
    private boolean featuredLoading = false;
    private boolean featuredHasMore = true;
    private TextView loadMoreView;
    private TextView platformButtonLabel;
    private View platformDot;

    public DiscoveryPage(Context context, OnBoardTap onBoardTap, Runnable onSearch) {
        this.context = context;
        this.onBoardTap = onBoardTap;
        this.onSearch = onSearch;
    }

    public View build() {
        scroll = new ScrollView(context);
        scroll.setBackgroundColor(MusicTokens.SURFACE);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), statusBarHeight() + dp(10), dp(12), dp(160));

        // ★ ShellSectionHeader：标题「发现」22px w600
        TextView title = new TextView(context);
        title.setText("发现");
        title.setTextSize(22f);
        title.setTextColor(MusicTokens.ON_SURFACE);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.setMargins(dp(18), statusBarHeight() + dp(10), dp(18), dp(8));
        root.addView(title, titleLp);

        // ★ 平台菜单（SearchPlatformMenu：圆点 + shortName + expand_more，点击弹下拉）
        //   + 搜索框（NativeSearchField：52 高圆角 18）
        LinearLayout toolbar = new LinearLayout(context);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(18), 0, dp(18), dp(10));

        LinearLayout platformBtn = new LinearLayout(context);
        platformBtn.setOrientation(LinearLayout.HORIZONTAL);
        platformBtn.setGravity(Gravity.CENTER_VERTICAL);
        platformBtn.setPadding(dp(12), 0, dp(8), 0);
        platformBtn.setMinimumHeight(dp(52));
        platformDot = new View(context);
        platformDot.setBackground(circle(platformColor(currentSource)));
        platformBtn.addView(platformDot, new LinearLayout.LayoutParams(dp(8), dp(8)));
        View gap1 = new View(context);
        platformBtn.addView(gap1, new LinearLayout.LayoutParams(dp(8), 1));
        platformButtonLabel = text(platformShortName(currentSource), 13, MusicTokens.ON_SURFACE, 600);
        platformButtonLabel.setWidth(dp(28));
        platformButtonLabel.setGravity(Gravity.CENTER);
        platformBtn.addView(platformButtonLabel);
        View gap2 = new View(context);
        platformBtn.addView(gap2, new LinearLayout.LayoutParams(dp(4), 1));
        TextView expand = text("▾", 16, MusicTokens.ON_SURFACE_VARIANT, 400);
        platformBtn.addView(expand);
        platformBtn.setOnClickListener(v -> showPlatformMenu());
        toolbar.addView(platformBtn);

        // 搜索框（点击进入搜索页）
        LinearLayout searchBar = new LinearLayout(context);
        searchBar.setOrientation(LinearLayout.HORIZONTAL);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.setBackground(rounded(MusicTokens.SURFACE_HIGH, 18));
        searchBar.setPadding(dp(12), 0, dp(6), 0);
        searchBar.setMinimumHeight(dp(52));
        TextView searchIcon = text("🔍", 15, MusicTokens.ON_SURFACE_VARIANT, 400);
        searchBar.addView(searchIcon);
        View gap3 = new View(context);
        searchBar.addView(gap3, new LinearLayout.LayoutParams(dp(8), 1));
        TextView searchHint = text("搜索歌曲、艺人、歌单、专辑", 13, 0xB0AEAEB2, 500);
        searchBar.addView(searchHint, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        searchBar.setOnClickListener(v -> { if (onSearch != null) onSearch.run(); });
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
            0, dp(52), 1f);
        searchLp.setMargins(dp(8), 0, 0, 0);
        toolbar.addView(searchBar, searchLp);

        root.addView(toolbar);

        // ★ LeaderboardSpotlight（对标原版）：标题「官方排行榜」+「查看全部」+ 横向滚动前 4 榜
        LinearLayout spotHeader = new LinearLayout(context);
        spotHeader.setOrientation(LinearLayout.HORIZONTAL);
        spotHeader.setGravity(Gravity.CENTER_VERTICAL);
        spotHeader.setPadding(dp(2), dp(2), 0, dp(7));
        TextView spotTitle = new TextView(context);
        spotTitle.setText("官方排行榜");
        spotTitle.setTextSize(16f);
        spotTitle.setTextColor(MusicTokens.ON_SURFACE);
        spotTitle.setTypeface(android.graphics.Typeface.create("sans-serif-bold",
            android.graphics.Typeface.NORMAL));
        spotHeader.addView(spotTitle, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView spotAll = new TextView(context);
        spotAll.setText("查看全部 ›");
        spotAll.setTextSize(13f);
        spotAll.setTextColor(MusicTokens.PRIMARY);
        spotAll.setPadding(dp(8), dp(4), dp(4), dp(4));
        spotAll.setOnClickListener(v -> openLeaderboards());
        spotHeader.addView(spotAll);
        root.addView(spotHeader);

        // 横向滚动排行榜预览卡（高 154，前 4 榜）
        HorizontalScrollView spotScroll = new HorizontalScrollView(context);
        spotScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout spotRow = new LinearLayout(context);
        spotRow.setOrientation(LinearLayout.HORIZONTAL);
        spotRow.setPadding(dp(2), 0, dp(2), 0);
        List<LeaderboardCatalog.Board> boards = LeaderboardCatalog.forSource(currentSource);
        int spotlightCount = Math.min(4, boards.size());
        int cardW = spotCardWidth();
        for (int i = 0; i < spotlightCount; i++) {
            final LeaderboardCatalog.Board b = boards.get(i);
            LeaderboardPreviewCard card = new LeaderboardPreviewCard(context, b, i);
            card.setOnTap(this::openLeaderboardDetail);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(cardW, dp(154));
            clp.setMargins(0, 0, dp(10), 0);
            spotRow.addView(card, clp);
            LeaderboardPreviewLoader.load(currentSource, b, 3, new LeaderboardPreviewLoader.Callback() {
                @Override public void onResult(LeaderboardCatalog.Board board) {
                    handler.post(card::refresh);
                }
                @Override public void onError(String message) { /* 保留渐变封面 + 占位 */ }
            });
        }
        spotScroll.addView(spotRow);
        root.addView(spotScroll);

        // 精选歌单标题（原版：spotlight 下方 SizedBox 20 + 标题 padding(2,0,2,10) titleMedium 16 w700）
        View gapBefore = new View(context);
        root.addView(gapBefore, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(20)));
        playlistHeader = new TextView(context);
        playlistHeader.setText("精选歌单");
        playlistHeader.setTextSize(16f);
        playlistHeader.setTextColor(MusicTokens.ON_SURFACE);
        playlistHeader.setTypeface(android.graphics.Typeface.create("sans-serif-bold",
            android.graphics.Typeface.NORMAL));
        playlistHeader.setPadding(dp(2), 0, dp(2), dp(10));
        root.addView(playlistHeader);

        // 精选歌单网格（手动填充）
        playlistGrid = new LinearLayout(context);
        playlistGrid.setOrientation(LinearLayout.VERTICAL);
        root.addView(playlistGrid);

        scroll.addView(root);
        // 精选歌单滚动加载更多：距底 ≤200dp 触发下一页
        scroll.setOnScrollChangeListener((v, sx, sy, ox, oy) -> {
            if (!featuredHasMore || featuredLoading) return;
            View child = v.getChildAt(0);
            if (child != null && sy + v.getHeight() >= child.getHeight() - dp(200)) {
                loadFeaturedPage(featuredPage + 1, true);
            }
        });
        loadFeatured();
        return scroll;
    }

    private void openLeaderboards() {
        android.content.Intent i = new android.content.Intent(context, LeaderboardsActivity.class);
        i.putExtra("source", currentSource);
        i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(i);
    }

    private void openLeaderboardDetail(LeaderboardCatalog.Board board) {
        android.content.Intent i = new android.content.Intent(
            context, com.fongmi.android.tv.music.LeaderboardDetailActivity.class);
        i.putExtra("boardId", board.boardId);
        i.putExtra("boardName", board.name);
        i.putExtra("source", board.source == null ? currentSource : board.source);
        i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(i);
    }

    /** 原版 preview 卡宽 = min(336, max(286, 屏宽-28))。 */
    private int spotCardWidth() {
        int screenDp = ResUtil.getScreenWidth(context) / Math.max(1, ResUtil.dp2px(1));
        return dp(Math.min(336, Math.max(286, screenDp - 28)));
    }

    private void switchSource(String source, int index) {
        currentSource = source;
        if (platformButtonLabel != null) platformButtonLabel.setText(platformShortName(source));
        if (platformDot != null) platformDot.setBackground(circle(platformColor(source)));
        loadFeatured();
    }

    private void showPlatformMenu() {
        String[] items = {"网易云", "QQ", "酷狗", "酷我"};
        final String[] codes = {"wy", "tx", "kg", "kw"};
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(context);
        b.setTitle("平台");
        int sel = 0;
        for (int i = 0; i < codes.length; i++) if (codes[i].equals(currentSource)) sel = i;
        b.setSingleChoiceItems(items, sel, (d, which) -> {
            switchSource(codes[which], which);
            d.dismiss();
        });
        b.show();
    }

    private int platformColor(String code) {
        switch (code == null ? "" : code) {
            case "tx": return 0xFF31C27C;  // QQ 绿
            case "kg": return 0xFF00A1FF;  // 酷狗蓝
            case "kw": return 0xFF1C9CE6;  // 酷我蓝
            default:   return 0xFFC20C0C;  // 网易红
        }
    }

    private String platformShortName(String code) {
        switch (code == null ? "" : code) {
            case "tx": return "QQ";
            case "kg": return "酷狗";
            case "kw": return "酷我";
            default: return "网易";
        }
    }

    private void loadFeatured() {
        featuredPage = 1;
        featuredHasMore = true;
        featuredLoading = false;
        playlistGrid.removeAllViews();
        playlistHeader.setText("精选歌单 · 加载中");
        loadFeaturedPage(1, false);
    }

    private void loadFeaturedPage(int page, boolean append) {
        if (featuredLoading) return;
        featuredLoading = true;
        if (append) {
            setLoadMoreText("加载中…");
        }
        FeaturedPlaylistApi.load(musicSource(currentSource), page, 30,
            FeaturedPlaylistApi.defaultCategory(musicSource(currentSource)),
            new FeaturedPlaylistApi.Callback() {
                @Override
                public void onResult(List<PlaylistSummary> playlists) {
                    handler.post(() -> {
                        featuredLoading = false;
                        featuredPage = page;
                        if (playlists == null || playlists.size() < 30) featuredHasMore = false;
                        if (append) {
                            if (playlists != null && !playlists.isEmpty()) renderRows(playlists, false);
                            updateLoadMore();
                        } else {
                            renderFeatured(playlists);
                        }
                    });
                }
                @Override
                public void onError(String message) {
                    handler.post(() -> {
                        featuredLoading = false;
                        if (append) {
                            setLoadMoreText("加载失败 · 点击重试");
                        } else {
                            playlistHeader.setText("精选歌单 · " + message);
                        }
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
        renderRows(playlists, true);
        updateLoadMore();
    }

    /** 瀑布流：两列（原版 gridWidth<700→2 列），间距 10，封面高=列宽/coverRatio。 */
    private void renderRows(List<PlaylistSummary> playlists, boolean clear) {
        if (clear) {
            playlistGrid.removeAllViews();
            leftH = 0;
            rightH = 0;
            LinearLayout masonry = new LinearLayout(context);
            masonry.setOrientation(LinearLayout.HORIZONTAL);
            leftCol = new LinearLayout(context);
            leftCol.setOrientation(LinearLayout.VERTICAL);
            rightCol = new LinearLayout(context);
            rightCol.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lLp.setMargins(0, 0, dp(5), 0);
            masonry.addView(leftCol, lLp);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            rLp.setMargins(dp(5), 0, 0, 0);
            masonry.addView(rightCol, rLp);
            playlistGrid.addView(masonry);
        }
        if (leftCol == null || rightCol == null) return;
        int contentW = ResUtil.getScreenWidth(context) - dp(12) * 2;
        int colW = (contentW - dp(10)) / 2;
        float[] ratios = {0.76f, 0.88f, 1f, 1.12f, 1.24f};
        for (PlaylistSummary p : playlists) {
            float ratio = ratios[Math.abs(p.id.hashCode()) % ratios.length];
            int cardH = (int) (colW / ratio) + dp(82);
            PlaylistSummaryCard card = new PlaylistSummaryCard(context, p, ratio, colW);
            card.setOnTap(pl -> openPlaylistDetail(pl));
            LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, cardH);
            cardLp.setMargins(0, 0, 0, dp(10));
            if (leftH <= rightH) {
                leftCol.addView(card, cardLp);
                leftH += cardH + dp(10);
            } else {
                rightCol.addView(card, cardLp);
                rightH += cardH + dp(10);
            }
        }
    }

    private void openPlaylistDetail(PlaylistSummary pl) {
        android.content.Intent i = new android.content.Intent(
            context, com.fongmi.android.tv.music.LeaderboardDetailActivity.class);
        i.putExtra("boardId", pl.id);
        i.putExtra("boardName", pl.name == null ? "" : pl.name);
        i.putExtra("source", pl.source == null ? "wy" : pl.source.getCode());
        i.putExtra("kind", "playlist");
        i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(i);
    }

    /** 底部加载更多指示器。 */
    private void updateLoadMore() {
        if (!featuredHasMore) {
            setLoadMoreText("— 已经到底啦 —");
        } else {
            setLoadMoreText("上拉加载更多");
        }
    }

    private void setLoadMoreText(String text) {
        if (loadMoreView == null) {
            loadMoreView = new TextView(context);
            loadMoreView.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            loadMoreView.setTextSize(12f);
            loadMoreView.setGravity(Gravity.CENTER);
            loadMoreView.setPadding(0, dp(16), 0, dp(16));
            playlistGrid.addView(loadMoreView);
        }
        loadMoreView.setText(text);
        loadMoreView.setOnClickListener(v -> {
            if ("加载失败 · 点击重试".equals(text)) loadFeaturedPage(featuredPage + 1, true);
        });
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

    private TextView text(String str, float sp, int color, int weight) {
        TextView tv = new TextView(context);
        tv.setText(str);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setTypeface(android.graphics.Typeface.create(
            "sans-serif" + (weight >= 700 ? "-bold" : weight >= 500 ? "-medium" : ""),
            android.graphics.Typeface.NORMAL));
        return tv;
    }

    private android.graphics.drawable.GradientDrawable circle(int color) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color);
        d.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        return d;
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
