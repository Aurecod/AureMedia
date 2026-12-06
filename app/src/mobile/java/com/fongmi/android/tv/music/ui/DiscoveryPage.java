package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.fongmi.android.tv.music.api.FeaturedPlaylistApi;
import com.fongmi.android.tv.music.LeaderboardsActivity;
import com.fongmi.android.tv.music.model.MusicInfo;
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

    private static final String[] PLATFORMS = {"wy", "tx", "kg", "kw", "mg", "qs"};
    private static final String[] PLATFORM_LABELS = {"网易云", "QQ", "酷狗", "酷我", "咪咕", "汽水"};
    private final Context context;
    private final OnBoardTap onBoardTap;
    public interface OnSearch { void onSearch(String keyword); }

    private final OnSearch onSearch;
    /** ★ 内联搜索结果（栖弦 SearchPage 即发现页）。 */
    private SearchPage embeddedSearch;
    private LinearLayout searchHost;
    private boolean searching = false;
    /** 结果页点歌回调（由宿主提供）。 */
    public interface OnPlayMusic { void onPlay(MusicInfo music); }
    private final OnPlayMusic onPlayMusic;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private String currentSource = "wy";
    private LinearLayout chipRow;
    private TextView[] chipLabels;
    private LinearLayout playlistGrid;
    private TextView playlistHeader;
    private ScrollView scroll;
    private android.widget.EditText searchBar;
    private LinearLayout leftCol;
    private LinearLayout rightCol;
    private float leftH;
    private float rightH;
    private int featuredPage = 1;
    private boolean featuredLoading = false;
    private boolean featuredHasMore = true;
    private TextView loadMoreView;
    private TextView platformButtonLabel;
    private ImageView platformIcon;
    private View platformDot;
    private TextView categoryFabLabel;
    private LinearLayout categoryFab;
    private String currentCategory;
    private HorizontalScrollView spotScroll;
    private LinearLayout spotRow;
    private int spotCardWidthPx;
    // 平台精选歌单分类（对齐原版 playlistCatalogCategoriesFor）
    private static final String[][] CATEGORIES = {
        {"hot"},                                  // wy 推荐
        // ★ TX：-1（推荐）实测走 get_playlist_by_tag 返回空，换成有效 titleid（5=最热、3、2=最新）
        {"5", "3", "2"},                          // tx 最热/热歌/最新
        {"5", "6", "7", "3", "8"},                 // kg 推荐/最热/最新/热藏/飙升
        {"new", "hot"},                            // kw 最新/最热
        {"15127315"},                              // mg 推荐
        {"recommend"}                              // qs 推荐
    };
    private static final String[][] CATEGORY_LABELS = {
        {"推荐"},
        {"最热", "热歌", "最新"},
        {"推荐", "最热", "最新", "热藏", "飙升"},
        {"最新", "最热"},
        {"推荐"},                                  // mg
        {"推荐"}                                   // qs
    };
    private static final String[] CATEGORY_ICONS = {"✦", "🔥", "✚", "♥", "↗"};

    public DiscoveryPage(Context context, OnBoardTap onBoardTap, OnSearch onSearch) {
        this(context, onBoardTap, onSearch, null);
    }

    public DiscoveryPage(Context context, OnBoardTap onBoardTap, OnSearch onSearch,
                         OnPlayMusic onPlayMusic) {
        this.context = context;
        this.onBoardTap = onBoardTap;
        this.onSearch = onSearch;
        this.onPlayMusic = onPlayMusic;
        // ★ 恢复上次选择的搜索平台（重启不丢，持久化到 music_prefs）
        try {
            String saved = context.getSharedPreferences("music_prefs", Context.MODE_PRIVATE)
                .getString("discovery_source", "wy");
            if (saved != null && sourceIndex(saved) >= 0 && PLATFORMS[sourceIndex(saved)].equals(saved)) {
                this.currentSource = saved;
            }
        } catch (Exception ignored) { }
    }

    /** ★ 返回键：搜索态先清搜索回发现（对齐栖弦清空就地回发现）。 */
    public boolean handleBack() {
        if (!searching) return false;
        clearSearch();
        return true;
    }

    private void clearSearch() {
        searching = false;
        if (embeddedSearch != null) embeddedSearch.clearExternal();
        if (searchHost != null) searchHost.setVisibility(View.GONE);
        if (scroll != null) scroll.setVisibility(View.VISIBLE);
        if (categoryFab != null) categoryFab.setVisibility(View.VISIBLE);
        if (searchBar != null) searchBar.setText("");
    }

    private void runSearch(String keyword) {
        if (keyword == null || keyword.trim().isEmpty()) { clearSearch(); return; }
        searching = true;
        if (scroll != null) scroll.setVisibility(View.GONE);
        if (categoryFab != null) categoryFab.setVisibility(View.GONE);
        if (searchHost != null) searchHost.setVisibility(View.VISIBLE);
        if (embeddedSearch != null) embeddedSearch.searchExternal(keyword.trim());
        if (onSearch != null) onSearch.onSearch(keyword.trim());
    }

    public View build() {
        scroll = new ScrollView(context);
        scroll.setBackgroundColor(MusicTokens.SURFACE);
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), statusBarHeight() + dp(10) + dp(52) + dp(4) + dp(2), dp(12), dp(160));

        // ★ ShellSectionHeader：标题「发现」22px w600
        // ★ 顶栏 = 平台菜单（SearchPlatformMenu）+ 搜索框（NativeSearchField）
        //   用户要求：移除「发现」标题行；搜索框收窄 40px 让给平台按钮
        LinearLayout toolbar = new LinearLayout(context);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(12), statusBarHeight() + dp(10), dp(12), dp(4));
        // 原版顶栏/状态栏背景色板（scaffoldBackgroundColor = surface）
        toolbar.setBackgroundColor(MusicTokens.SURFACE);

        LinearLayout platformBtn = new LinearLayout(context);
        platformBtn.setOrientation(LinearLayout.HORIZONTAL);
        platformBtn.setGravity(Gravity.CENTER);
        platformBtn.setPadding(dp(10), 0, dp(8), 0);
        platformBtn.setMinimumHeight(dp(52));
        // 用户要求搜索框收窄 40px 让给平台按钮：88 + 40 = 128
        platformBtn.setMinimumWidth(dp(128));
        platformDot = new View(context);
        platformDot.setBackground(circle(platformColor(currentSource)));
        platformBtn.addView(platformDot, new LinearLayout.LayoutParams(dp(8), dp(8)));
        View gap1 = new View(context);
        platformBtn.addView(gap1, new LinearLayout.LayoutParams(dp(8), 1));
        // ★ 平台 logo 图片（原版 MusicPlatformIcon：20×20 圆角4）
        platformIcon = new ImageView(context);
        platformIcon.setLayoutParams(new LinearLayout.LayoutParams(dp(20), dp(20)));
        loadPlatformIcon(platformIcon, currentSource);
        platformBtn.addView(platformIcon);
        View gapLogo = new View(context);
        platformBtn.addView(gapLogo, new LinearLayout.LayoutParams(dp(6), 1));
        platformButtonLabel = text(platformShortName(currentSource), 13, MusicTokens.ON_SURFACE, 600);
        platformButtonLabel.setWidth(dp(28));
        platformButtonLabel.setGravity(Gravity.CENTER);
        platformBtn.addView(platformButtonLabel);
        View gap2 = new View(context);
        platformBtn.addView(gap2, new LinearLayout.LayoutParams(dp(4), 1));
        TextView expand = text("▾", 16, MusicTokens.ON_SURFACE_VARIANT, 400);
        platformBtn.addView(expand);
        platformBtn.setOnClickListener(v -> showPlatformMenu());
        // ★ 平台按钮位置（platform_button_on_left）：右侧模式先占位，待搜索框之后插入
        if (platformOnLeft()) toolbar.addView(platformBtn);

        // ★ 搜索框：真输入，提交后才转场到结果页（对齐栖弦，不是点击即跳页）
        searchBar = new android.widget.EditText(context);
        searchBar.setHint("搜索歌曲、艺人、歌单、专辑");
        searchBar.setTextColor(MusicTokens.ON_SURFACE);
        searchBar.setHintTextColor(0xB0AEAEB2);
        searchBar.setTextSize(13f);
        searchBar.setSingleLine(true);
        searchBar.setBackground(rounded(MusicTokens.SURFACE_HIGH, 18));
        searchBar.setPadding(dp(12), 0, dp(6), 0);
        searchBar.setMinimumHeight(dp(52));
        searchBar.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        searchBar.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) {
                runSearch(v.getText().toString());
                return true;
            }
            return false;
        });
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
            0, dp(52), 1f);
        searchLp.setMargins(dp(10), 0, 0, 0);
        toolbar.addView(searchBar, searchLp);
        // ★ 平台按钮默认在右：搜索框之后插入
        if (!platformOnLeft()) toolbar.addView(platformBtn);

        // toolbar 悬浮：不加入 root（root 顶部已留出 toolbar 高度），由 wrapper 顶层承载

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
        this.spotScroll = spotScroll;
        spotScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout spotRow = new LinearLayout(context);
        this.spotRow = spotRow;
        spotRow.setOrientation(LinearLayout.HORIZONTAL);
        spotRow.setPadding(dp(2), 0, dp(2), 0);
        this.spotCardWidthPx = spotCardWidth();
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

        // ★ 分类筛选 FAB（右下角固定悬浮，>1 分类时显示）
        currentCategory = defaultCategory(currentSource);
        categoryFabLabel = new TextView(context);
        categoryFabLabel.setTextColor(MusicTokens.ON_SECONDARY_CONTAINER);
        categoryFabLabel.setTextSize(13f);
        categoryFabLabel.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        LinearLayout fab = new LinearLayout(context);
        fab.setOrientation(LinearLayout.HORIZONTAL);
        fab.setGravity(Gravity.CENTER_VERTICAL);
        fab.setBackground(rounded(MusicTokens.SECONDARY_CONTAINER, 28));
        fab.setElevation(dp(6));
        TextView fabIcon = new TextView(context);
        fabIcon.setText("☰");
        fabIcon.setTextSize(18f);
        fabIcon.setTextColor(MusicTokens.ON_SECONDARY_CONTAINER);
        fab.setPadding(dp(14), dp(10), dp(16), dp(10));
        fab.addView(fabIcon);
        View fgap = new View(context);
        fab.addView(fgap, new LinearLayout.LayoutParams(dp(6), 1));
        fab.addView(categoryFabLabel);
        fab.setOnClickListener(v -> showCategoryMenu());
        categoryFab = fab;
        updateCategoryFabVisibility();

        scroll.addView(root);
        // 精选歌单滚动加载更多：距底 ≤200dp 触发下一页
        scroll.setOnScrollChangeListener((v, sx, sy, ox, oy) -> {
            if (!featuredHasMore || featuredLoading) return;
            View child = ((android.view.ViewGroup) v).getChildAt(0);
            if (child != null && sy + v.getHeight() >= child.getHeight() - dp(200)) {
                loadFeaturedPage(featuredPage + 1, true);
            }
        });
        loadFeatured();
        // 外层 FrameLayout：scroll + 顶栏悬浮 + FAB 固定悬浮右下角
        FrameLayout wrapper = new FrameLayout(context);
        wrapper.setBackgroundColor(MusicTokens.SURFACE);
        wrapper.addView(scroll, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // ★ 顶栏悬浮（避开状态栏，固定顶部，内容从其下滚动穿过）
        wrapper.addView(toolbar, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP));
        // ★ 内联搜索结果区（搜索态显示，发现内容隐藏）
        searchHost = new LinearLayout(context);
        searchHost.setOrientation(LinearLayout.VERTICAL);
        searchHost.setVisibility(View.GONE);
        int topInset = statusBarHeight() + dp(10) + dp(52) + dp(4) + dp(2);
        searchHost.setPadding(0, topInset, 0, 0);
        embeddedSearch = new SearchPage(context, music -> {
            if (onPlayMusic != null) onPlayMusic.onPlay(music);
        }, null, true);
        searchHost.addView(embeddedSearch.build(), new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        wrapper.addView(searchHost, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        FrameLayout.LayoutParams fabLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.END | Gravity.BOTTOM);
        // ★ 原版：right=18（窄布局），bottom = extent - bottomPadding + 16 = 157（手势导航）
        //  = dock inset 21 + dock高62 + 间距8 + mini player高50 + 16
        fabLp.setMargins(0, 0, dp(18), dp(157));
        wrapper.addView(categoryFab, fabLp);
        // ★ 首次填充排行榜横向卡：build() 里从未调用 fillSpotlight，导致首次进入首页
        //   "官方排行榜"横向卡永远为空（只有切换平台才触发）。静态源 loadBoards 同步回调
        //   + handler.post，在 build 返回后主循环执行时 view 已 attach，安全。
        fillSpotlight();
        return wrapper;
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
        if (context instanceof android.app.Activity) {
            ((android.app.Activity) context).overridePendingTransition(
                com.fongmi.android.tv.R.anim.fade_in, com.fongmi.android.tv.R.anim.fade_out);
        }
    }

    /** 原版 preview 卡宽 = min(336, max(286, 屏宽-28))。 */
    /** ★ 平台按钮位置（platform_button_on_left，原版默认 false=右侧）。 */
    private boolean platformOnLeft() {
        return com.fongmi.android.tv.music.store.MusicSettings.get(context).platformButtonOnLeft();
    }

    private int spotCardWidth() {
        int screenDp = ResUtil.getScreenWidth(context) / Math.max(1, ResUtil.dp2px(1));
        return dp(Math.min(336, Math.max(286, screenDp - 28)));
    }

    /** 榜单空态/失败提示卡（对齐原版榜单加载失败态）。 */
    private View errorText(String message, int width) {
        TextView view = new TextView(context);
        view.setText(message);
        view.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        view.setTextSize(13f);
        view.setPadding(dp(14), 0, dp(14), 0);
        view.setGravity(android.view.Gravity.CENTER_VERTICAL);
        return view;
    }

    private String defaultCategory(String source) {
        switch (source == null ? "" : source) {
            // ★ TX 实测：-1 走 get_playlist_by_tag 返回空，改 5（最热，976 个歌单）
            case "tx": return "5";
            case "kg": return "5";
            case "kw": return "new";         // 原版 kw 首个 = new(最新)
            case "mg": return "15127315";    // 原版 mg 首个 = 15127315(推荐)
            case "qs": return "recommend";   // 原版 qs 首个 = recommend(推荐)
            default: return "hot";           // wy
        }
    }

    private int sourceIndex(String source) {
        for (int i = 0; i < PLATFORMS.length; i++) if (PLATFORMS[i].equals(source)) return i;
        return 0;
    }

    private void updateCategoryFabVisibility() {
        if (categoryFab == null) return;
        int idx = sourceIndex(currentSource);
        boolean show = CATEGORIES[idx].length > 1;
        categoryFab.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            int cat = categoryIndex(currentCategory);
            categoryFabLabel.setText(CATEGORY_LABELS[idx][Math.max(0, cat)]);
        }
    }

    private int categoryIndex(String cat) {
        int idx = sourceIndex(currentSource);
        String[] ids = CATEGORIES[idx];
        for (int i = 0; i < ids.length; i++) if (ids[i].equals(cat)) return i;
        return 0;
    }

    private void showCategoryMenu() {
        int idx = sourceIndex(currentSource);
        String[] labels = CATEGORY_LABELS[idx];
        String[] ids = CATEGORIES[idx];
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(context);
        b.setTitle("歌单分类");
        b.setSingleChoiceItems(labels, categoryIndex(currentCategory), (d, which) -> {
            currentCategory = ids[which];
            categoryFabLabel.setText(labels[which]);
            loadFeatured();
            d.dismiss();
        });
        b.show();
    }

    private void switchSource(String source, int index) {
        currentSource = source;
        // ★ 持久化所选平台（重启后恢复）
        try {
            context.getSharedPreferences("music_prefs", Context.MODE_PRIVATE).edit()
                .putString("discovery_source", source).apply();
        } catch (Exception ignored) { }
        currentCategory = defaultCategory(source);
        if (platformButtonLabel != null) platformButtonLabel.setText(platformShortName(source));
        if (platformDot != null) platformDot.setBackground(circle(platformColor(source)));
        if (platformIcon != null) loadPlatformIcon(platformIcon, source);
        updateCategoryFabVisibility();
        loadFeatured();
        reloadLeaderboards();
    }

    /** 平台切换后重建排行榜横向卡（原版 LeaderboardSpotlight 跟随 source 切换）。 */
    private void reloadLeaderboards() {
        fillSpotlight();
    }

    /**
     * ★ 填充排行榜横向卡。对齐原版：榜单目录走 LeaderboardCatalog.loadBoards ——
     * 静态目录（kw/kg/tx/wy/mg）同步回调，汽水 qs 动态 discover 异步加载。
     */
    private void fillSpotlight() {
        if (spotRow == null) return;
        spotRow.removeAllViews();
        LeaderboardCatalog.loadBoards(currentSource, new LeaderboardCatalog.Callback() {
            @Override
            public void onResult(List<LeaderboardCatalog.Board> boards) {
                handler.post(() -> {
                    // ★ 未 attach 时不能渲染（addView 可能还没挂到窗口）。首次 build 时
                    //   fillSpotlight 同步回调 + handler.post，理论上已 attach；若仍未 attach
                    //   （异步挂载），post 重试一次，避免首次填充被静默丢弃导致空横向卡。
                    if (!spotRow.isAttachedToWindow()) {
                        handler.postDelayed(() -> {
                            if (!spotRow.isAttachedToWindow()) return;
                            renderSpotlight(boards);
                        }, 100);
                        return;
                    }
                    renderSpotlight(boards);
                });
            }

            @Override
            public void onError(String message) {
                handler.post(() -> {
                    if (!spotRow.isAttachedToWindow()) return;
                    spotRow.removeAllViews();
                    spotRow.addView(errorText(message == null ? "榜单加载失败" : message,
                        spotCardWidthPx > 0 ? spotCardWidthPx : spotCardWidth()));
                });
            }
        });
    }

    /** ★ 渲染排行榜横向卡（boards 前 4 个 + 预览加载）。从 fillSpotlight 抽出以便 attach 重试。 */
    private void renderSpotlight(List<LeaderboardCatalog.Board> boards) {
        if (spotRow == null) return;
        spotRow.removeAllViews();
        if (boards.isEmpty()) {
            spotRow.addView(errorText("暂未收录该平台的排行榜",
                spotCardWidthPx > 0 ? spotCardWidthPx : spotCardWidth()));
            return;
        }
        int count = Math.min(4, boards.size());
        for (int i = 0; i < count; i++) {
            final LeaderboardCatalog.Board b = boards.get(i);
            LeaderboardPreviewCard card = new LeaderboardPreviewCard(context, b, i);
            card.setOnTap(b2 -> openLeaderboardDetail(b2));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                spotCardWidthPx > 0 ? spotCardWidthPx : spotCardWidth(), dp(154));
            clp.setMargins(0, 0, dp(10), 0);
            spotRow.addView(card, clp);
            LeaderboardPreviewLoader.load(currentSource, b, 3, new LeaderboardPreviewLoader.Callback() {
                @Override public void onResult(LeaderboardCatalog.Board board) {
                    handler.post(card::refresh);
                }
                @Override public void onError(String message) { /* 保留渐变封面 */ }
            });
        }
        if (spotScroll != null) spotScroll.scrollTo(0, 0);
    }

    private void loadPlatformIcon(ImageView view, String code) {
        try {
            android.net.Uri uri = android.net.Uri.parse(
                "file:///android_asset/platform_icons/" + code + ".png");
            com.bumptech.glide.Glide.with(context)
                .load(uri)
                .override(dp(20), dp(20))
                .into(view);
        } catch (Throwable e) {
            view.setImageDrawable(circle(platformColor(code)));
        }
    }

    private void showPlatformMenu() {
        String[] items = {"网易云", "QQ", "酷狗", "酷我", "咪咕", "汽水"};
        final String[] codes = {"wy", "tx", "kg", "kw", "mg", "qs"};
        final int[] colors = {0xFFE53935, 0xFF00C568, 0xFF0066FF, 0xFFFFC900, 0xFFF52879, 0xFF2BFF6A};
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(context);
        b.setTitle("平台");
        int sel = 0;
        for (int i = 0; i < codes.length; i++) if (codes[i].equals(currentSource)) sel = i;
        String[] rows = new String[items.length];
        for (int i = 0; i < items.length; i++) {
            rows[i] = (codes[i].equals(currentSource) ? "✓  " : "    ") + items[i];
        }
        b.setSingleChoiceItems(rows, sel, (d, which) -> {
            switchSource(codes[which], which);
            d.dismiss();
        });
        b.show();
    }

    private int platformColor(String code) {
        switch (code == null ? "" : code) {
            case "tx": return 0xFF00C568;  // QQ 绿
            case "kg": return 0xFF0066FF;  // 酷狗蓝
            case "kw": return 0xFFFFC900;  // 酷我黄
            case "mg": return 0xFFF52879;  // 咪咕玫红
            case "qs": return 0xFF2BFF6A;  // 汽水亮绿
            default:   return 0xFFE53935;  // 网易红
        }
    }

    private String platformShortName(String code) {
        switch (code == null ? "" : code) {
            case "tx": return "QQ";
            case "kg": return "酷狗";
            case "kw": return "酷我";
            case "mg": return "咪咕";
            case "qs": return "汽水";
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
            currentCategory == null ? FeaturedPlaylistApi.defaultCategory(musicSource(currentSource)) : currentCategory,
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
        if (context instanceof android.app.Activity) {
            ((android.app.Activity) context).overridePendingTransition(
                com.fongmi.android.tv.R.anim.fade_in, com.fongmi.android.tv.R.anim.fade_out);
        }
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
        switch (code == null ? "" : code) {
            case "tx": return MusicSource.TX;
            case "kg": return MusicSource.KG;
            case "kw": return MusicSource.KW;
            case "mg": return MusicSource.MG;
            case "qs": return MusicSource.QS;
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
