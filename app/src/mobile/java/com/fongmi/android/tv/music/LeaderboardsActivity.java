package com.fongmi.android.tv.music;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.ActivityMusicPlayBinding;
import com.fongmi.android.tv.music.ui.LeaderboardCardView;
import com.fongmi.android.tv.music.ui.LeaderboardCatalog;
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
        root.setPadding(ResUtil.dp2px(14), dp(12), ResUtil.dp2px(14), 0);

        // 顶栏：返回 + 标题
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView back = new TextView(this);
        back.setText("‹");
        back.setTextSize(28f);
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

        // 头部行
        TextView header = new TextView(this);
        all = LeaderboardCatalog.forSource(source);
        header.setText("收录 " + all.size() + " 个榜单 · 实时掌握流行趋势");
        header.setTextSize(11f);
        header.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        header.setPadding(0, dp(4), 0, dp(8));
        root.addView(header);

        // 网格
        grid = new RecyclerView(this);
        grid.setLayoutManager(new GridLayoutManager(this, columnsFor()));
        grid.setPadding(0, 0, 0, dp(80));
        grid.setClipToPadding(false);
        grid.setBackgroundColor(MusicTokens.SURFACE);
        grid.setAdapter(new Adapter(all, board -> openDetail(board)));
        root.addView(grid, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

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

    private void filter(String q) {
        List<LeaderboardCatalog.Board> filtered = new ArrayList<>();
        for (LeaderboardCatalog.Board b : all) {
            if (q.isEmpty() || b.name.toLowerCase().contains(q.toLowerCase())) filtered.add(b);
        }
        grid.setAdapter(new Adapter(filtered, board -> openDetail(board)));
    }

    private void openDetail(LeaderboardCatalog.Board board) {
        Intent i = new Intent(this, LeaderboardDetailActivity.class);
        i.putExtra("boardId", board.boardId);
        i.putExtra("boardName", board.name);
        i.putExtra("source", source);
        startActivity(i);
    }

    private int columnsFor() {
        int widthDp = ResUtil.getScreenWidth(this) / Math.max(1, ResUtil.dp2px(1));
        if (widthDp >= 1000) return 5;
        if (widthDp >= 720) return 4;
        if (widthDp >= 500) return 3;
        return 2;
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
        private final List<LeaderboardCatalog.Board> boards;
        private final java.util.function.Consumer<LeaderboardCatalog.Board> onTap;
        Adapter(List<LeaderboardCatalog.Board> boards,
                java.util.function.Consumer<LeaderboardCatalog.Board> onTap) {
            this.boards = boards;
            this.onTap = onTap;
        }
        @Override public VH onCreateViewHolder(ViewGroup parent, int viewType) {
            return new VH(new LeaderboardCardView(parent.getContext(), null, 0));
        }
        @Override public void onBindViewHolder(VH h, int pos) {
            LeaderboardCatalog.Board b = boards.get(pos);
            h.card.setBoard(b);
            h.card.setOnBoardTap(v -> onTap.accept(b));
        }
        @Override public int getItemCount() { return boards.size(); }
        static class VH extends RecyclerView.ViewHolder {
            final LeaderboardCardView card;
            VH(LeaderboardCardView c) { super(c); card = c; }
        }
    }

    @Override
    protected void initEvent() {
    }
}
