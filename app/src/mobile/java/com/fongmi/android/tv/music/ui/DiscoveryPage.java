package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.utils.ResUtil;

import java.util.List;

/**
 * ★ 发现页（排行榜）—— 对标 CyShineMusic LeaderboardsPage。
 *
 * 结构：沉浸 header（状态栏 + 72，标题「排行榜」+ 搜索胶囊占位）
 * + 板块头卡（40×40 r12 icon + 「网易云排行榜」w700 + 收录 N 个榜单）
 * + 排行榜网格（列数按宽度 ≥1000:5 / ≥720:4 / ≥500:3 / 默认2，间距12，aspectRatio 0.82）。
 */
public class DiscoveryPage {

    public interface OnBoardTap {
        void onTap(LeaderboardCatalog.Board board);
    }

    private final Context context;
    private final OnBoardTap onBoardTap;

    public DiscoveryPage(Context context, OnBoardTap onBoardTap) {
        this.context = context;
        this.onBoardTap = onBoardTap;
    }

    public View build() {
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(MusicTokens.SURFACE);

        // 沉浸 header
        int statusBar = statusBarHeight();
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(ResUtil.dp2px(16), statusBar + ResUtil.dp2px(MusicTokens.HEADER_EXTRA_TOP),
            ResUtil.dp2px(16), ResUtil.dp2px(8));
        TextView title = new TextView(context);
        title.setText("排行榜");
        title.setTextSize(MusicTokens.TITLE_SIZE);
        title.setTextColor(MusicTokens.ON_SURFACE);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        header.addView(title, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(header);

        // 板块头卡
        LinearLayout boardHeader = new LinearLayout(context);
        boardHeader.setOrientation(LinearLayout.HORIZONTAL);
        boardHeader.setGravity(Gravity.CENTER_VERTICAL);
        boardHeader.setPadding(ResUtil.dp2px(14), ResUtil.dp2px(6),
            ResUtil.dp2px(14), ResUtil.dp2px(16));
        View icon = new View(context);
        icon.setBackground(rounded(MusicTokens.SECONDARY_CONTAINER, MusicTokens.BOARD_ICON_RADIUS));
        boardHeader.addView(icon, new LinearLayout.LayoutParams(
            ResUtil.dp2px(MusicTokens.BOARD_ICON_SIZE), ResUtil.dp2px(MusicTokens.BOARD_ICON_SIZE)));
        LinearLayout iconText = new LinearLayout(context);
        iconText.setOrientation(LinearLayout.VERTICAL);
        iconText.setPadding(ResUtil.dp2px(12), 0, 0, 0);
        TextView boardTitle = new TextView(context);
        boardTitle.setText("网易云排行榜");
        boardTitle.setTextSize(15f);
        boardTitle.setTextColor(MusicTokens.ON_SURFACE);
        boardTitle.setTypeface(android.graphics.Typeface.create("sans-serif-bold",
            android.graphics.Typeface.NORMAL));
        iconText.addView(boardTitle);
        TextView boardSub = new TextView(context);
        List<LeaderboardCatalog.Board> boards = LeaderboardCatalog.forSource("wy");
        boardSub.setText("收录 " + boards.size() + " 个榜单 · 实时掌握流行趋势");
        boardSub.setTextSize(11f);
        boardSub.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        boardSub.setPadding(0, ResUtil.dp2px(2), 0, 0);
        iconText.addView(boardSub);
        boardHeader.addView(iconText, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(boardHeader);

        // 网格
        RecyclerView grid = new RecyclerView(context);
        int columns = columnsFor(context);
        GridLayoutManager manager = new GridLayoutManager(context, columns);
        grid.setLayoutManager(manager);
        grid.setPadding(ResUtil.dp2px(12), 0, ResUtil.dp2px(12), ResUtil.dp2px(156));
        grid.setClipToPadding(false);
        grid.setBackgroundColor(MusicTokens.SURFACE);
        grid.setAdapter(new BoardAdapter(boards, onBoardTap));
        root.addView(grid, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        return root;
    }

    private int statusBarHeight() {
        int id = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? context.getResources().getDimensionPixelSize(id) : 0;
    }

    private static int columnsFor(Context context) {
        int widthDp = ResUtil.dp2px(1) > 0
            ? (int) (ResUtil.getScreenWidth(context) / (ResUtil.dp2px(1)))
            : 360;
        // ResUtil.getScreenWidth 是 px，/dp1px = dp
        widthDp = ResUtil.getScreenWidth(context) / Math.max(1, ResUtil.dp2px(1));
        if (widthDp >= 1000) return 5;
        if (widthDp >= 720) return 4;
        if (widthDp >= 500) return 3;
        return 2;
    }

    private android.graphics.drawable.GradientDrawable rounded(int color, int radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(ResUtil.dp2px(radius));
        return d;
    }

    private static class BoardAdapter extends RecyclerView.Adapter<BoardAdapter.VH> {
        private final List<LeaderboardCatalog.Board> boards;
        private final OnBoardTap onBoardTap;

        BoardAdapter(List<LeaderboardCatalog.Board> boards, OnBoardTap onBoardTap) {
            this.boards = boards;
            this.onBoardTap = onBoardTap;
        }

        @Override
        public VH onCreateViewHolder(ViewGroup parent, int viewType) {
            LeaderboardCardView card = new LeaderboardCardView(parent.getContext(), boards.get(0), 0);
            return new VH(card);
        }

        @Override
        public void onBindViewHolder(VH holder, int position) {
            LeaderboardCatalog.Board board = boards.get(position);
            holder.card.setBoard(board);
            holder.card.setOnBoardTap(v -> {
                if (onBoardTap != null) onBoardTap.onTap(board);
            });
        }

        @Override
        public int getItemCount() {
            return boards.size();
        }

        static class VH extends RecyclerView.ViewHolder {
            final LeaderboardCardView card;
            VH(LeaderboardCardView card) {
                super(card);
                this.card = card;
            }
        }
    }
}
