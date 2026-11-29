package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.fongmi.android.tv.utils.ImgUtil;
import com.fongmi.android.tv.utils.ResUtil;

/**
 * ★ 排行榜网格卡片 —— 对标 CyShineMusic _LeaderboardGridCard + LeaderboardArtwork。
 *
 * 结构：封面（顶部圆角 20，无 coverUrl 时 4 组渐变 + 右下 equalizer + 左下
 * TOP/名称）+ 底部 padding(11,9,9,10) 内 13sp w700 标题 + 10.5sp 副标题 +
 * chevron_right 19。卡片圆角 20，玻璃面（DiscoveryPrismSurface 简化为表面色）。
 */
public class LeaderboardCardView extends FrameLayout {

    private static final int[][] GRADIENTS = {
        {0xFF00497D, 0xFFA8C7FF},  // primaryContainer -> primary
        {0xFF4F3B5A, 0xFFE8BBFF},  // tertiaryContainer -> tertiary
        {0xFF3B4A63, 0xFF8FA9E0},  // secondaryContainer -> secondary(近似)
        {0xFF363639, 0xFFA8C7FF},  // surfaceContainerHighest -> primary
    };

    private final Context context;
    private final BoardHolder holder;
    private LeaderboardCatalog.Board board;
    private TextView nameTextView;
    private TextView subTextView;
    private ImageView coverImage;

    public LeaderboardCardView(Context context, LeaderboardCatalog.Board board, int index) {
        super(context);
        this.context = context;
        this.board = board;
        this.holder = new BoardHolder();
        build(index);
        setOnClickListener(v -> {
            if (holder.onTap != null) holder.onTap.onClick(v);
        });
    }

    public void setBoard(LeaderboardCatalog.Board board) {
        this.board = board;
        if (nameTextView != null) nameTextView.setText(board == null ? "" : board.name);
        if (subTextView != null) {
            String f = board == null ? null : board.updateFrequency;
            subTextView.setText(f == null || f.isEmpty() ? "实时更新" : f);
        }
        loadCover();
        invalidate();
    }

    public static class BoardHolder {
        public interface OnTap {
            void onClick(View v);
        }
        public OnTap onTap;
    }

    public void setOnBoardTap(BoardHolder.OnTap tap) {
        holder.onTap = tap;
    }

    /** 网络封面加载；无 coverUrl 显示渐变+TOP+名称底层。 */
    private void loadCover() {
        if (coverImage == null) return;
        coverImage.setImageDrawable(null);
        if (board != null && board.coverUrl != null && !board.coverUrl.isEmpty()) {
            coverImage.setVisibility(View.VISIBLE);
            ImgUtil.load(context, board.coverUrl,
                new com.bumptech.glide.request.target.CustomTarget<android.graphics.drawable.Drawable>() {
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
    }

    private void build(int index) {
        setBackground(rounded(MusicTokens.SURFACE_CONTAINER, MusicTokens.CARD_RADIUS));
        setPadding(0, 0, 0, 0);

        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        LayoutParams columnLp = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT);
        addView(column, columnLp);

        // 封面（Expanded 权重 1）：渐变 fallback + 网络封面叠加
        FrameLayout coverWrap = new FrameLayout(context);
        CoverView cover = new CoverView(context, GRADIENTS[index % 4], index);
        coverWrap.addView(cover, new FrameLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        coverImage = new ImageView(context);
        coverImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        coverWrap.addView(coverImage, new FrameLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams coverLp = new LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, 0, 1f);
        column.addView(coverWrap, coverLp);

        // 底部信息行
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(11), dp(9), dp(9), dp(10));
        column.addView(row, new LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);
        row.addView(textCol, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        TextView name = text(board == null ? "" : board.name, 13, MusicTokens.ON_SURFACE, 700);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nameTextView = name;
        textCol.addView(name);

        TextView sub = text("实时更新", 10.5f, MusicTokens.ON_SURFACE_VARIANT, 500);
        sub.setSingleLine(true);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        sub.setPadding(0, dp(3), 0, 0);
        subTextView = sub;
        textCol.addView(sub);

        TextView chevron = text("›", 19, MusicTokens.ON_SURFACE_VARIANT, 600);
        row.addView(chevron);
    }

    private String boardName() {
        return board == null ? "排行榜" : board.name;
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

    private int dp(int v) {
        return ResUtil.dp2px(v);
    }

    /** 封面：渐变 + 右下 equalizer + 左下 TOP/名称（无 coverUrl 回退）。 */
    private class CoverView extends View {
        private final int[] colors;
        private final int index;
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        CoverView(Context context, int[] colors, int index) {
            super(context);
            this.colors = colors;
            this.index = index;
            // 背景提供渐变 + 顶部圆角 20（无需 Canvas 裁剪，跨 API 兼容）
            GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, colors);
            bg.setCornerRadius(dp(MusicTokens.CARD_RADIUS));
            setBackground(bg);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w == 0 || h == 0) return;
            // 右下 equalizer 图标（3 条竖线）
            textPaint.setColor((colors[1] & 0xFFFFFF) | 0x1F000000);
            textPaint.setStrokeWidth(dp(8));
            int cx = w - dp(30);
            int cy = h - dp(34);
            for (int i = 0; i < 3; i++) {
                int x = cx + i * dp(14);
                float top = cy - dp(6) - i * dp(4);
                canvas.drawLine(x, cy + dp(16), x, top, textPaint);
            }
            // 左下 TOP + 名称（名称换行最多 2 行，StaticLayout）
            textPaint.setColor(0xB8FFFFFF);
            textPaint.setTextSize(dp(10));
            textPaint.setFakeBoldText(true);
            textPaint.setLetterSpacing(0.15f);
            canvas.drawText("TOP", dp(12), h - dp(46), textPaint);
            android.text.TextPaint namePaint = new android.text.TextPaint(Paint.ANTI_ALIAS_FLAG);
            namePaint.setColor(Color.WHITE);
            namePaint.setTextSize(dp(16));
            namePaint.setFakeBoldText(true);
            namePaint.setLetterSpacing(0f);
            android.text.StaticLayout sl = new android.text.StaticLayout(
                boardName(), namePaint, w - dp(24),
                android.text.Layout.Alignment.ALIGN_NORMAL, 1f, 0f, false);
            canvas.save();
            canvas.translate(dp(12), h - dp(24) - sl.getHeight());
            sl.draw(canvas);
            canvas.restore();
        }
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }
}
