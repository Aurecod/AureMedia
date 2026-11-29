package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.fongmi.android.tv.music.model.MusicInfo;
import com.fongmi.android.tv.utils.ImgUtil;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.List;

/**
 * ★ 发现页排行榜入口的横向预览卡 —— 对标 CyShineMusic _LeaderboardPreviewCard。
 * 结构：左封面(118, 左圆角20, 渐变+TOP+名称 / 网络封面) + 右(名称15 w700 + chevron
 * + 3 行预览曲目 + updateFrequency 10.5)。圆角 20 玻璃面。点击 → 榜单详情。
 */
public class LeaderboardPreviewCard extends FrameLayout {

    public interface OnTap { void onTap(LeaderboardCatalog.Board board); }

    private static final int[][] GRADIENTS = {
        {0xFF00497D, 0xFFA8C7FF},
        {0xFF4F3B5A, 0xFFE8BBFF},
        {0xFF3B4A63, 0xFF8FA9E0},
        {0xFF363639, 0xFFA8C7FF},
    };

    private final Context context;
    private LeaderboardCatalog.Board board;
    private final int index;
    private final ImageView coverImage;
    private final TextView nameView;
    private final TextView[] previewViews = new TextView[3];
    private final TextView freqView;
    private OnTap onTap;

    public LeaderboardPreviewCard(Context context, LeaderboardCatalog.Board board, int index) {
        super(context);
        this.context = context;
        this.board = board;
        this.index = index;
        setBackground(rounded(MusicTokens.SURFACE_CONTAINER, MusicTokens.CARD_RADIUS));
        setElevation(dp(4));

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        addView(row, new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        // 左封面：底层渐变+TOP+名称，上层 ImageView 网络封面
        FrameLayout cover = new FrameLayout(context);
        GradientDrawable bg = new GradientDrawable(
            GradientDrawable.Orientation.TL_BR, GRADIENTS[index % 4]);
        bg.setCornerRadii(new float[]{dp(20), dp(20), 0, 0, 0, 0, dp(20), dp(20)});
        cover.setBackground(bg);
        CoverLabel label = new CoverLabel(context, board);
        cover.addView(label, new FrameLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        coverImage = new ImageView(context);
        coverImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.addView(coverImage, new FrameLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        row.addView(cover, new LinearLayout.LayoutParams(dp(118), LayoutParams.MATCH_PARENT));

        // 右信息区
        LinearLayout right = new LinearLayout(context);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(dp(13), dp(11), dp(11), dp(10));
        LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(
            0, LayoutParams.MATCH_PARENT, 1f);
        row.addView(right, rightLp);

        LinearLayout titleRow = new LinearLayout(context);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        right.addView(titleRow, new LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        nameView = text(board == null ? "" : board.name, 15, MusicTokens.ON_SURFACE, 700);
        nameView.setSingleLine(true);
        nameView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleRow.addView(nameView, new LinearLayout.LayoutParams(
            0, LayoutParams.WRAP_CONTENT, 1f));
        TextView chevron = text("›", 19, MusicTokens.ON_SURFACE_VARIANT, 600);
        titleRow.addView(chevron);

        View gap = new View(context);
        right.addView(gap, new LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, dp(7)));

        for (int i = 0; i < 3; i++) {
            LinearLayout previewRow = new LinearLayout(context);
            previewRow.setOrientation(LinearLayout.HORIZONTAL);
            previewRow.setGravity(Gravity.CENTER_VERTICAL);
            previewRow.setMinimumHeight(dp(22));
            TextView rank = text(String.valueOf(i + 1), 12, rankColor(i), 800);
            previewRow.addView(rank, new LinearLayout.LayoutParams(dp(18), LayoutParams.WRAP_CONTENT));
            TextView t = text("", 11.5f, MusicTokens.ON_SURFACE, i == 0 ? 600 : 500);
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t.setPadding(0, dp(1), 0, 0);
            previewViews[i] = t;
            previewRow.addView(t, new LinearLayout.LayoutParams(
                0, LayoutParams.WRAP_CONTENT, 1f));
            right.addView(previewRow, new LinearLayout.LayoutParams(
                LayoutParams.MATCH_PARENT, dp(22)));
        }

        View spacer = new View(context);
        right.addView(spacer, new LinearLayout.LayoutParams(
            0, 0, 1f));

        freqView = text("", 10.5f, MusicTokens.ON_SURFACE_VARIANT, 500);
        freqView.setSingleLine(true);
        freqView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        right.addView(freqView);

        setOnClickListener(v -> { if (onTap != null) onTap.onTap(board); });
        refresh();
    }

    public void setBoard(LeaderboardCatalog.Board board) {
        this.board = board;
        nameView.setText(board == null ? "" : board.name);
        refresh();
    }

    public void setOnTap(OnTap onTap) { this.onTap = onTap; }

    /** 从详情补全封面/预览/频率后刷新。 */
    public void refresh() {
        if (board == null) return;
        String freq = board.updateFrequency;
        if (freq == null || freq.isEmpty()) freq = "实时更新";
        freqView.setText(freq);
        List<MusicInfo> tracks = board.previewTracks;
        for (int i = 0; i < 3; i++) {
            if (tracks != null && i < tracks.size() && tracks.get(i) != null) {
                MusicInfo t = tracks.get(i);
                String singer = t.singer == null ? "" : t.singer.trim();
                String label = t.name == null ? "" : t.name;
                if (!singer.isEmpty()) label = label + " · " + singer;
                previewViews[i].setText(label);
            } else {
                previewViews[i].setText("—");
            }
        }
        // 封面：有 coverUrl 用 Glide，否则显示渐变+TOP+名称底层
        coverImage.setImageDrawable(null);
        if (board.coverUrl != null && !board.coverUrl.isEmpty()) {
            coverImage.setVisibility(View.VISIBLE);
            ImgUtil.load(context, board.coverUrl, dp(118), dp(154),
                new com.bumptech.glide.request.target.CustomTarget<android.graphics.drawable.Drawable>(
                    dp(118), dp(154)) {
                    @Override
                    public void onResourceReady(android.graphics.drawable.Drawable resource,
                        com.bumptech.glide.request.transition.Transition<? super android.graphics.drawable.Drawable> t) {
                        coverImage.setImageDrawable(resource);
                    }
                    @Override
                    public void onLoadFailed(android.graphics.drawable.Drawable d) {
                        coverImage.setImageDrawable(null);
                    }
                    @Override
                    public void onLoadCleared(android.graphics.drawable.Drawable d) {
                        coverImage.setImageDrawable(null);
                    }
                });
        } else {
            coverImage.setVisibility(View.GONE);
        }
        invalidate();
    }

    private int rankColor(int rank) {
        switch (rank) {
            case 0: return MusicTokens.PRIMARY;
            case 1: return MusicTokens.TERTIARY;
            default: return MusicTokens.SECONDARY_CONTAINER;
        }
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

    private int dp(int v) { return ResUtil.dp2px(v); }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    /** 渐变封面上的 TOP + 名称（无网络封面时的 fallback，对齐 _FallbackArtwork）。 */
    private static class CoverLabel extends View {
        private final LeaderboardCatalog.Board board;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        CoverLabel(Context context, LeaderboardCatalog.Board board) {
            super(context);
            this.board = board;
        }
        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth(); int h = getHeight();
            if (w == 0 || h == 0) return;
            paint.setColor(0x1F000000);
            paint.setStrokeWidth(dp(8));
            int cx = w - dp(18); int cy = h - dp(20);
            for (int i = 0; i < 3; i++) {
                int x = cx + i * dp(12);
                float top = cy - dp(5) - i * dp(4);
                canvas.drawLine(x, cy + dp(14), x, top, paint);
            }
            paint.setColor(0xB8FFFFFF);
            paint.setTextSize(dp(10));
            paint.setFakeBoldText(true);
            paint.setLetterSpacing(0.15f);
            canvas.drawText("TOP", dp(12), h - dp(52), paint);
            android.text.TextPaint namePaint = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
            namePaint.setColor(Color.WHITE);
            namePaint.setTextSize(dp(14));
            namePaint.setFakeBoldText(true);
            android.text.StaticLayout sl = new android.text.StaticLayout(
                board == null ? "" : board.name, namePaint, w - dp(24),
                android.text.Layout.Alignment.ALIGN_NORMAL, 1.12f, 0f, false);
            canvas.save();
            canvas.translate(dp(12), h - dp(28) - sl.getHeight());
            sl.draw(canvas);
            canvas.restore();
        }
        private int dp(int v) { return ResUtil.dp2px(v); }
    }
}
