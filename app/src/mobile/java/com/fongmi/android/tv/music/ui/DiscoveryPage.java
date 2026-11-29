package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.utils.ResUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * ★ 发现页（排行榜）—— 对标 CyShineMusic LeaderboardsPage。
 *
 * 结构：沉浸 header（状态栏 + 72，标题「排行榜」）+ 平台切换胶囊（发现/网易云/QQ/酷狗/酷我）
 * + 板块头卡（40×40 r12 icon + 「{平台}排行榜」w700 + 收录 N 个榜单）
 * + 排行榜网格（列数按宽度 ≥1000:5 / ≥720:4 / ≥500:3 / 默认2，间距12，aspectRatio 0.82）。
 */
public class DiscoveryPage {

    public interface OnBoardTap {
        void onTap(LeaderboardCatalog.Board board);
    }

    private static final String[] PLATFORMS = {"wy", "tx", "kg", "kw"};
    private static final String[] PLATFORM_LABELS = {"网易云", "QQ", "酷狗", "酷我"};

    private final Context context;
    private final OnBoardTap onBoardTap;
    private String currentSource = "wy";
    private RecyclerView grid;
    private TextView headerTitle;
    private TextView headerSub;
    private LinearLayout chipRow;
    private TextView[] chipLabels;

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

        // 平台切换胶囊（横向滚动）
        HorizontalScrollView chipScroll = new HorizontalScrollView(context);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.setPadding(ResUtil.dp2px(14), 0, ResUtil.dp2px(14), 0);
        chipRow = new LinearLayout(context);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipLabels = new TextView[PLATFORMS.length];
        for (int i = 0; i < PLATFORMS.length; i++) {
            final int index = i;
            final TextView chip = new TextView(context);
            chip.setText(PLATFORM_LABELS[i]);
            chip.setTextSize(13f);
            chip.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            chip.setPadding(ResUtil.dp2px(16), ResUtil.dp2px(8), ResUtil.dp2px(16), ResUtil.dp2px(8));
            chip.setBackground(rounded(0x00000000, 20));
            chip.setOnClickListener(v -> switchSource(PLATFORMS[index], index));
            chipLabels[i] = chip;
            LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            chipLp.setMargins(0, 0, ResUtil.dp2px(8), 0);
            chipRow.addView(chip, chipLp);
        }
        chipScroll.addView(chipRow);
        root.addView(chipScroll);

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
        headerTitle = new TextView(context);
        headerTitle.setText("网易云排行榜");
        headerTitle.setTextSize(15f);
        headerTitle.setTextColor(MusicTokens.ON_SURFACE);
        headerTitle.setTypeface(android.graphics.Typeface.create("sans-serif-bold",
            android.graphics.Typeface.NORMAL));
        iconText.addView(headerTitle);
        headerSub = new TextView(context);
        headerSub.setTextSize(11f);
        headerSub.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        headerSub.setPadding(0, ResUtil.dp2px(2), 0, 0);
        iconText.addView(headerSub);
        boardHeader.addView(iconText, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(boardHeader);

        // 网格
        grid = new RecyclerView(context);
        grid.setLayoutManager(new GridLayoutManager(context, columnsFor(context)));
        grid.setPadding(ResUtil.dp2px(12), 0, ResUtil.dp2px(12), ResUtil.dp2px(156));
        grid.setClipToPadding(false);
        grid.setBackgroundColor(MusicTokens.SURFACE);
        root.addView(grid, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        refreshGrid();
        return root;
    }

    private void switchSource(String source, int index) {
        currentSource = source;
        for (int i = 0; i < chipLabels.length; i++) {
            chipLabels[i].setTextColor(i == index ? MusicTokens.PRIMARY : MusicTokens.ON_SURFACE_VARIANT);
        }
        refreshGrid();
    }

    private void refreshGrid() {
        List<LeaderboardCatalog.Board> boards = LeaderboardCatalog.forSource(currentSource);
        if (headerTitle != null) {
            String label = platformLabel(currentSource);
            headerTitle.setText(label + "排行榜");
            headerSub.setText("收录 " + boards.size() + " 个榜单 · 实时掌握流行趋势");
        }
        if (grid != null) {
            grid.setAdapter(new BoardAdapter(boards, onBoardTap));
        }
    }

    private String platformLabel(String source) {
        for (int i = 0; i < PLATFORMS.length; i++) {
            if (PLATFORMS[i].equals(source)) return PLATFORM_LABELS[i];
        }
        return "网易云";
    }

    private int statusBarHeight() {
        int id = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? context.getResources().getDimensionPixelSize(id) : 0;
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
            LeaderboardCardView card = new LeaderboardCardView(parent.getContext(), null, 0);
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
