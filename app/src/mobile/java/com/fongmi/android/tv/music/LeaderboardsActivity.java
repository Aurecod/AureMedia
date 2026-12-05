package com.fongmi.android.tv.music;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.ActivityMusicPlayBinding;
import com.fongmi.android.tv.music.ui.LeaderboardCardView;
import com.fongmi.android.tv.music.ui.LeaderboardCatalog;
import com.fongmi.android.tv.music.ui.LeaderboardPreviewLoader;
import com.fongmi.android.tv.music.ui.MusicTokens;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * ★ 排行榜页 —— 对标 CyShineMusic LeaderboardsPage（路由 /discover/leaderboards/:source）。
 * 顶栏「排行榜」+ 搜索框 + 头部行 + 网格（2–5 列）+ 空结果态。
 */
public class LeaderboardsActivity extends BaseActivity {

    private ActivityMusicPlayBinding mBinding;
    private String source = "wy";
    private List<LeaderboardCatalog.Board> all = new ArrayList<>();
    private RecyclerView grid;
    private TextView emptyView;
    private TextView headerCount;
    private Adapter adapter;

    @Override
    protected ViewBinding getBinding() {
        if (mBinding == null) mBinding = ActivityMusicPlayBinding.inflate(getLayoutInflater());
        return mBinding;
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        source = getIntent().getStringExtra("source") == null
            ? "wy" : getIntent().getStringExtra("source");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(MusicTokens.SURFACE);
        // ★ 避状态栏（EdgeToEdge）
        root.setPadding(ResUtil.dp2px(14), statusBar() + dp(12), ResUtil.dp2px(14), 0);

        // 顶栏：返回 + 标题
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(android.view.Gravity.CENTER_VERTICAL);
        ImageView back = new ImageView(this);
        back.setText("");
        back.setImageResource(com.fongmi.android.tv.R.drawable.ic_action_back);
        back.setColorFilter(MusicTokens.ON_SURFACE);
        back.setScaleType(ImageView.ScaleType.CENTER);
        back.setTextColor(0xFFF5F5F7);
        back.setPadding(dp(4), 0, dp(12), 0);
        back.setOnClickListener(v -> finish());
        top.addView(back);
        TextView title = new TextView(this);
        title.setText("排行榜");
        title.setTextSize(20f);
        title.setTextColor(MusicTokens.ON_SURFACE);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-bold",
            android.graphics.Typeface.NORMAL));
        top.addView(title, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(top);

        // 搜索框
        EditText search = new EditText(this);
        search.setHint("搜索排行榜");
        search.setHintTextColor(0xFF8A8A8E);
        search.setTextColor(0xFFF5F5F7);
        search.setTextSize(14f);
        search.setBackground(rounded(MusicTokens.SURFACE_CONTAINER, 22));
        search.setPadding(dp(14), dp(8), dp(14), dp(8));
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        searchLp.setMargins(0, dp(10), 0, dp(6));
        root.addView(search, searchLp);

        // 头部行（40×40 secondaryContainer 圆角 12 图标 + {平台}排行榜 + 收录 N 个榜单）
        all = new ArrayList<>();
        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        headerRow.setPadding(0, dp(4), 0, dp(8));

        FrameLayout iconBox = new FrameLayout(this);
        iconBox.setBackground(rounded(MusicTokens.SECONDARY_CONTAINER, 12));
        TextView icon = new TextView(this);
        icon.setText("▤");
        icon.setTextColor(MusicTokens.ON_SECONDARY_CONTAINER);
        icon.setTextSize(20f);
        icon.setGravity(android.view.Gravity.CENTER);
        iconBox.addView(icon);
        headerRow.addView(iconBox, new LinearLayout.LayoutParams(dp(40), dp(40)));

        LinearLayout headerText = new LinearLayout(this);
        headerText.setOrientation(LinearLayout.VERTICAL);
        headerText.setPadding(dp(12), 0, 0, 0);
        TextView headerTitle = new TextView(this);
        headerTitle.setText(platformLabel(source) + "排行榜");
        headerTitle.setTextSize(16f);
        headerTitle.setTextColor(MusicTokens.ON_SURFACE);
        headerTitle.setTypeface(android.graphics.Typeface.create("sans-serif-bold",
            android.graphics.Typeface.NORMAL));
        headerText.addView(headerTitle);
        TextView header = new TextView(this);
        headerCount = header;
        header.setText("收录 " + all.size() + " 个榜单 · 实时掌握流行趋势");
        header.setTextSize(11f);
        header.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        headerText.addView(header);
        headerRow.addView(headerText, new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(headerRow);

        // 网格
        grid = new RecyclerView(this);
        GridLayoutManager glm = new GridLayoutManager(this, columnsFor());
        glm.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override public int getSpanSize(int position) { return 1; }
        });
        grid.setLayoutManager(glm);
        grid.setPadding(dp(12), 0, dp(12), dp(80));
        grid.setClipToPadding(false);
        grid.setBackgroundColor(MusicTokens.SURFACE);
        adapter = new Adapter(source, all, board -> openDetail(board));
        grid.setAdapter(adapter);
        root.addView(grid, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 空结果态「没有找到匹配的排行榜」（padding 32 居中）
        emptyView = new TextView(this);
        emptyView.setText("没有找到匹配的排行榜");
        emptyView.setTextSize(14f);
        emptyView.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        emptyView.setGravity(android.view.Gravity.CENTER);
        emptyView.setPadding(dp(32), dp(32), dp(32), dp(32));
        emptyView.setVisibility(View.GONE);
        root.addView(emptyView, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ★ 榜单目录加载（移到 grid/emptyView 创建之后）：静态目录（kw/kg/tx/wy/mg）同步回调，
        //   若在 grid 创建前调用，onResult→refreshCatalog→filter 会对 null grid setAdapter 崩溃
        //   （"排行榜没出来，点击后崩溃"）。qs 动态 discover 异步，晚于首帧回调。
        LeaderboardCatalog.loadBoards(source, new LeaderboardCatalog.Callback() {
            @Override
            public void onResult(List<LeaderboardCatalog.Board> boards) {
                all = boards;
                refreshCatalog();
            }

            @Override
            public void onError(String message) {
                refreshCatalog();
            }
        });

        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                filter(s.toString());
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });

        mBinding.root.removeAllViews();
        mBinding.root.addView(root, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    /** 榜单目录加载完成后刷新表头计数与网格（qs 异步加载会晚于首帧回调）。 */
    private void refreshCatalog() {
        runOnUiThread(() -> {
            if (headerCount != null) headerCount.setText("收录 " + all.size() + " 个榜单 · 实时掌握流行趋势");
            if (adapter != null) adapter.setData(all);
            filter("");
        });
    }

    private void filter(String q) {
        if (grid == null) return; // ★ 防护：grid 尚未创建（目录同步回调早于首帧）时静默跳过，
                                  //   等 initView 建好 grid 后由 refreshCatalog 重新渲染。
        List<LeaderboardCatalog.Board> filtered = new ArrayList<>();
        for (LeaderboardCatalog.Board b : all) {
            if (q.isEmpty() || b.name.toLowerCase().contains(q.toLowerCase())) filtered.add(b);
        }
        grid.setAdapter(new Adapter(source, filtered, board -> openDetail(board)));
        if (emptyView != null) {
            emptyView.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
            grid.setVisibility(filtered.isEmpty() ? View.GONE : View.VISIBLE);
        }
    }

    private String platformLabel(String source) {
        switch (source == null ? "" : source) {
            case "tx": return "QQ";
            case "kg": return "酷狗";
            case "kw": return "酷我";
            case "wy": return "网易云";
            case "mg": return "咪咕";
            case "qs": return "汽水";
            default: return "平台";
        }
    }

    private void openDetail(LeaderboardCatalog.Board board) {
        Intent i = new Intent(this, LeaderboardDetailActivity.class);
        i.putExtra("boardId", board.boardId);
        i.putExtra("boardName", board.name);
        i.putExtra("source", source);
        startActivity(i);
        overridePendingTransition(com.fongmi.android.tv.R.anim.fade_in,
            com.fongmi.android.tv.R.anim.fade_out); // ★ containerTransform 近似
    }

    private int columnsFor() {
        return columnsFor(this);
    }

    private static int columnsFor(android.content.Context ctx) {
        int widthDp = ResUtil.getScreenWidth(ctx) / Math.max(1, ResUtil.dp2px(1));
        if (widthDp >= 1000) return 5;
        if (widthDp >= 720) return 4;
        if (widthDp >= 500) return 3;
        return 2;
    }

    /** ★ 状态栏高度（EdgeToEdge 下需手动避让）。 */
    private int statusBar() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : 0;
    }

    private int dp(int v) {
        return ResUtil.dp2px(v);
    }

    private android.graphics.drawable.GradientDrawable rounded(int color, int radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private static class Adapter extends RecyclerView.Adapter<Adapter.VH> {
        private final String source;
        private final List<LeaderboardCatalog.Board> boards;
        private final java.util.function.Consumer<LeaderboardCatalog.Board> onTap;
        Adapter(String source, List<LeaderboardCatalog.Board> boards,
                java.util.function.Consumer<LeaderboardCatalog.Board> onTap) {
            this.source = source;
            this.boards = boards;
            this.onTap = onTap;
        }
        void setData(List<LeaderboardCatalog.Board> next) {
            boards.clear();
            boards.addAll(next);
            notifyDataSetChanged();
        }
        @Override public VH onCreateViewHolder(ViewGroup parent, int viewType) {
            // 卡间距 12（GridLayoutManager 无内置间距，用 margin）
            LeaderboardCardView card = new LeaderboardCardView(parent.getContext(), null, 0);
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(dp(6), dp(6), dp(6), dp(6));
            card.setLayoutParams(lp);
            // 宽高比 0.82（原版 childAspectRatio）
            int colW = (ResUtil.getScreenWidth(parent.getContext())
                - ResUtil.dp2px(12) * 2 - ResUtil.dp2px(6) * 2 * columnsFor(parent.getContext()))
                / columnsFor(parent.getContext());
            int colH = (int) (colW / 0.82f);
            card.setMinimumHeight(colH);
            return new VH(card);
        }
        @Override public void onBindViewHolder(VH h, int pos) {
            LeaderboardCatalog.Board b = boards.get(pos);
            h.card.setBoard(b);
            h.card.setOnBoardTap(v -> onTap.accept(b));
            // 首次 bind 异步加载预览（封面/频率/前3首），完成后刷新本行
            if (b.updateFrequency == null && b.coverUrl == null) {
                LeaderboardPreviewLoader.load(source, b, 3, new LeaderboardPreviewLoader.Callback() {
                    @Override public void onResult(LeaderboardCatalog.Board board) {
                        int p = boards.indexOf(board);
                        if (p >= 0) notifyItemChanged(p);
                    }
                    @Override public void onError(String message) {}
                });
            }
        }
        @Override public int getItemCount() { return boards.size(); }
        private static int dp(int v) { return ResUtil.dp2px(v); }
        static class VH extends RecyclerView.ViewHolder {
            final LeaderboardCardView card;
            VH(LeaderboardCardView c) { super(c); card = c; }
        }
    }

    @Override
    protected void initEvent() {
    }
}
