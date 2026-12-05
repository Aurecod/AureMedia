package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.fongmi.android.tv.music.model.PlaylistSummary;
import com.fongmi.android.tv.music.store.FavoriteStore;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.List;

/**
 * ★ 收藏的歌单区块 —— 横向卡片列表。
 * 用于歌单管理页顶部；无收藏时整体 GONE。点击卡片打开平台歌单详情页。
 */
public class FavoritePlaylistPage {

    public interface OnOpen {
        void open(PlaylistSummary playlist);
    }

    private final Context context;
    private final OnOpen onOpen;
    private View root;
    private LinearLayout row;

    public FavoritePlaylistPage(Context context, OnOpen onOpen) {
        this.context = context;
        this.onOpen = onOpen;
    }

    public View build() {
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        // ★ 避状态栏（EdgeToEdge 下内容画在状态栏下）；本区块是歌单管理页首个可见内容
        column.setPadding(dp(16), statusBarHeight() + dp(MusicTokens.HEADER_EXTRA_TOP), dp(16), 0);

        TextView title = new TextView(context);
        title.setText("收藏的歌单");
        title.setTextSize(15f);
        title.setTextColor(MusicTokens.ON_SURFACE);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        title.setPadding(0, 0, 0, dp(8));
        column.addView(title);

        HorizontalScrollView hsv = new HorizontalScrollView(context);
        hsv.setHorizontalScrollBarEnabled(false);
        row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        hsv.addView(row);
        column.addView(hsv);

        root = column;
        refresh();
        return root;
    }

    public void refresh() {
        if (root == null || row == null) return;
        List<PlaylistSummary> favs = FavoriteStore.get(context).load();
        root.setVisibility(favs.isEmpty() ? View.GONE : View.VISIBLE);
        row.removeAllViews();
        int cardW = Math.min(dp(170), ResUtil.getScreenWidth() / 2 - dp(24));
        for (PlaylistSummary p : favs) {
            PlaylistSummaryCard card = new PlaylistSummaryCard(
                context, p, 0.82f, cardW);
            card.setLayoutParams(new LinearLayout.LayoutParams(cardW, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cardW, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (row.getChildCount() > 0) lp.setMarginStart(dp(10));
            card.setLayoutParams(lp);
            card.setOnTap(onOpen::open);
            row.addView(card);
        }
    }

    private int dp(int v) {
        return ResUtil.dp2px(v);
    }

    /** ★ 状态栏高度（EdgeToEdge 下需手动避让）。 */
    private int statusBarHeight() {
        int id = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? context.getResources().getDimensionPixelSize(id) : 0;
    }
}
