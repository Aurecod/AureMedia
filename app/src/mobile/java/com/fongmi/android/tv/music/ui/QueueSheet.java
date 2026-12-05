package com.fongmi.android.tv.music.ui;

import android.annotation.SuppressLint;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.request.transition.Transition;
import com.fongmi.android.tv.impl.CustomTarget;
import com.fongmi.android.tv.music.model.MusicInfo;
import com.fongmi.android.tv.music.play.MusicPlayer;
import com.fongmi.android.tv.utils.ImgUtil;

import java.util.List;

/**
 * ★ 播放队列底部弹窗 —— 对标栖弦 PlaybackQueueSheet
 * （lib/features/player/widgets/playback_queue_sheet.dart）。
 *
 * 对齐点：
 *  - 底部贴边 + 顶部圆角 + drag handle + 遮罩点击关闭（栖弦 showAppSheet floating=false）
 *  - 标题「播放列表」+ 副题「当前/总数 · 模式 · 左滑可移除」
 *  - 行高 66dp / 间距 6dp / 圆角 18dp；封面 50dp + 标题 14.5sp（当前 w600 其余 w500）
 *    + 副题 11.5sp「歌手 · 专辑」+ 右侧音质码 9.5sp
 *  - 当前行右侧 920ms 正弦波 5 根播放条（bar[12,19,15,20,11] 宽 2.6 间距 1.5）
 *  - 左滑移除（栖弦 Slidable endActionPane BehindMotion extentRatio .26）
 *  - 初始滚动居中当前行（栖弦 _initialScrollOffset）
 *  - 空态「当前没有可显示的播放列表」
 */
public final class QueueSheet {

    private static final float ROW_HEIGHT = 66f;
    private static final float ROW_GAP = 6f;
    private static final float ROW_RADIUS = 18f;
    private static final float ART_SIZE = 50f;
    private static final float SWIPE_RATIO = 0.26f;
    private static final float[] BAR_H = {12f, 19f, 15f, 20f, 11f};

    private QueueSheet() {}

    /** dp(float) —— ResUtil.dp2px 只收 int，这里支持小数 dp（2.6dp 播放条等）。 */

    private static int dp(float value) {
        return (int) android.util.TypedValue.applyDimension(
            android.util.TypedValue.COMPLEX_UNIT_DIP, value,
            com.fongmi.android.tv.utils.ResUtil.getDisplayMetrics());
    }

    public interface Callback {
        void onSelect(int index);

        void onRemove(int index);
    }

    public static void show(Context context, MusicPlayer player, Callback cb) {
        if (context == null || player == null) return;
        final Dialog dialog = new Dialog(context, android.R.style.Theme_Translucent_NoTitleBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final LinearLayout root = buildContent(context, player, cb, dialog);
        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(android.graphics.Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dialog.setOnShowListener(d -> {
            root.setTranslationY(dp(28));
            root.setAlpha(0f);
            root.animate().translationY(0f).alpha(1f)
                .setDuration(300)
                .setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f))
                .start();
        });
        dialog.show();
    }

    @SuppressLint("ClickableViewAccessibility")
    private static LinearLayout buildContent(Context ctx, MusicPlayer player,
                                             Callback cb, Dialog dialog) {
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(MusicTokens.SURFACE_CONTAINER);
        bg.setCornerRadii(new float[]{
            dp(28), dp(28), dp(28), dp(28),
            0, 0, 0, 0});
        root.setBackground(bg);
        root.setPadding(0, 0, 0, dp(12));

        // drag handle（栖弦 prism.SheetDragHandle）
        LinearLayout handleRow = new LinearLayout(ctx);
        handleRow.setGravity(Gravity.CENTER);
        handleRow.setPadding(0, dp(10), 0, dp(6));
        View handle = new View(ctx);
        GradientDrawable hbg = new GradientDrawable();
        hbg.setColor(MusicTokens.OUTLINE);
        hbg.setCornerRadius(dp(999));
        handle.setBackground(hbg);
        handleRow.addView(handle, new LinearLayout.LayoutParams(
            dp(32), dp(4)));
        root.addView(handleRow);

        List<MusicInfo> queue = player.getQueue();
        int cur = player.getQueueIndex();
        int count = queue.size();
        String posLabel = cur >= 0 && cur < count
            ? (cur + 1) + " / " + count + " 首" : count + " 首";
        String subtitle = posLabel + " · " + modeLabel(player.getMode())
            + (count > 0 ? " · 左滑可移除" : "");

        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(20), dp(4),
            dp(20), dp(10));
        TextView title = new TextView(ctx);
        title.setText("播放列表");
        title.setTextSize(22);
        title.setTextColor(MusicTokens.ON_SURFACE);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        header.addView(title, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView sub = new TextView(ctx);
        sub.setText(subtitle);
        sub.setTextSize(12);
        sub.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        sub.setPadding(0, dp(4), 0, 0);
        header.addView(sub, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(header);

        if (count == 0) {
            TextView empty = new TextView(ctx);
            empty.setText("当前没有可显示的播放列表");
            empty.setTextSize(14);
            empty.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(32), dp(28),
                dp(32), dp(28));
            root.addView(empty, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else {
            RecyclerView list = new RecyclerView(ctx);
            list.setLayoutManager(new LinearLayoutManager(ctx));
            list.setClipToPadding(false);
            list.setPadding(dp(14), 0, dp(14), dp(8));
            list.setHasFixedSize(false);
            QueueAdapter adapter = new QueueAdapter(ctx, queue, cur, player.isPlaying(), cb);
            list.setAdapter(adapter);
            int maxH = Math.round(ctx.getResources().getDisplayMetrics().heightPixels * 0.72f);
            list.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.min(maxH, dp(420))));
            root.addView(list);
            // 初始滚动居中当前行（栖弦 _initialScrollOffset）
            final int target = cur;
            list.post(() -> {
                if (target >= 0 && list.getLayoutManager() instanceof LinearLayoutManager) {
                    ((LinearLayoutManager) list.getLayoutManager())
                        .scrollToPositionWithOffset(Math.max(0, target - 2), 0);
                }
            });
            attachSwipe(list, cb);
        }
        // ★ 用真实 WindowInsets 避让导航栏（硬编码易重复留白）
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int bottom = insets.getSystemWindowInsetBottom();
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(),
                dp(ctx, 12) + bottom);
            return insets;
        });
        root.requestApplyInsets();
        root.setOnClickListener(v -> dialog.dismiss());
        return root;
    }

    /** 左滑移除（栖弦 Slidable endActionPane BehindMotion extentRatio .26）。 */
    private static void attachSwipe(RecyclerView list, Callback cb) {
        list.addOnItemTouchListener(new RecyclerView.OnItemTouchListener() {
            private View dragging;
            private float startX, startY, dx;
            private int pos = RecyclerView.NO_POSITION;
            private boolean horizontal;

            @Override
            public boolean onInterceptTouchEvent(RecyclerView rv, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        dragging = null;
                        horizontal = false;
                        dx = 0f;
                        startX = e.getX();
                        startY = e.getY();
                        View child = rv.findChildViewUnder(startX, startY);
                        pos = child == null ? RecyclerView.NO_POSITION
                            : rv.getChildAdapterPosition(child);
                        break;
                    case MotionEvent.ACTION_MOVE:
                        if (dragging == null && pos != RecyclerView.NO_POSITION) {
                            float ddx = e.getX() - startX;
                            float ddy = e.getY() - startY;
                            if (Math.abs(ddx) > dp(8)
                                && Math.abs(ddx) > Math.abs(ddy) * 1.5f) {
                                RecyclerView.ViewHolder vh = rv.findViewHolderForAdapterPosition(pos);
                                View v = vh == null ? null : vh.itemView;
                                horizontal = v != null;
                                dragging = v;
                            }
                        }
                        if (horizontal && dragging != null) {
                            dx = Math.min(0f, e.getX() - startX);
                            dragging.setTranslationX(dx);
                            return true;
                        }
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (horizontal && dragging != null) {
                            final int p = pos;
                            final View v = dragging;
                            if (dx < -v.getWidth() * SWIPE_RATIO) {
                                v.animate().translationX(-v.getWidth())
                                    .setDuration(180)
                                    .withEndAction(() -> {
                                        if (cb != null) cb.onRemove(p);
                                    })
                                    .start();
                            } else {
                                v.animate().translationX(0f).setDuration(200)
                                    .setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f))
                                    .start();
                            }
                            horizontal = false;
                            dragging = null;
                            pos = RecyclerView.NO_POSITION;
                            return true;
                        }
                        break;
                }
                return false;
            }

            @Override
            public void onTouchEvent(RecyclerView rv, MotionEvent e) { }

            @Override
            public void onRequestDisallowInterceptTouchEvent(boolean disallow) { }
        });
    }

    private static String modeLabel(MusicPlayer.Mode mode) {
        if (mode == null) return "顺序";
        switch (mode) {
            case SHUFFLE: return "随机";
            case REPEAT_ONE: return "单曲循环";
            default: return "顺序";
        }
    }

    // ---------------- 适配器 ----------------

    private static final class QueueAdapter extends RecyclerView.Adapter<VH> {
        private final Context ctx;
        private final List<MusicInfo> data;
        private final Callback cb;
        private int current;
        private boolean playing;

        QueueAdapter(Context ctx, List<MusicInfo> data, int current, boolean playing, Callback cb) {
            this.ctx = ctx;
            this.data = data;
            this.current = current;
            this.playing = playing;
            this.cb = cb;
        }

        @Override
        public int getItemCount() { return data.size(); }

        @Override
        public long getItemId(int position) {
            MusicInfo m = data.get(position);
            return (m.id == null ? 0 : m.id.hashCode()) * 31L + position;
        }

        @Override
        public void setHasStableIds(boolean hasStableIds) { super.setHasStableIds(true); }

        @Override
        public VH onCreateViewHolder(ViewGroup parent, int viewType) {
            return new VH(new LinearLayout(ctx), ctx);
        }

        @Override
        public void onBindViewHolder(VH h, int position) {
            h.bind(data.get(position), position == current, position == current && playing);
            h.itemView.setOnClickListener(v -> {
                int p = h.getBindingAdapterPosition();
                if (p != RecyclerView.NO_POSITION && cb != null) cb.onSelect(p);
            });
        }

        @Override
        public void onViewRecycled(VH h) {
            h.stopBars();
            super.onViewRecycled(h);
        }
    }

    private static final class VH extends RecyclerView.ViewHolder {
        private final Context ctx;
        private final LinearLayout row;
        private final ImageView art;
        private final TextView title;
        private final TextView subtitle;
        private final TextView quality;
        private final LinearLayout bars;
        private final View[] barViews = new View[5];
        private final Handler handler = new Handler(Looper.getMainLooper());
        private float phase = 0f;
        private boolean animating = false;

        private final Runnable ticker = new Runnable() {
            @Override public void run() {
                if (!animating) return;
                phase = (phase + 0.045f) % 1f;
                paintBars();
                handler.postDelayed(this, 40);
            }
        };

        VH(LinearLayout row, Context ctx) {
            super(row);
            this.row = row;
            this.ctx = ctx;
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            int padH = dp(8), padV = dp(8);
            row.setPadding(padH, padV, padH + dp(2), padV);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(ROW_HEIGHT));
            lp.bottomMargin = dp(ROW_GAP);
            row.setLayoutParams(lp);

            art = new ImageView(ctx);
            GradientDrawable abg = new GradientDrawable();
            abg.setColor(MusicTokens.SURFACE_HIGHEST);
            abg.setCornerRadius(dp(10));
            art.setBackground(abg);
            art.setScaleType(ImageView.ScaleType.CENTER_CROP);
            row.addView(art, new LinearLayout.LayoutParams(
                dp(ART_SIZE), dp(ART_SIZE)));

            LinearLayout texts = new LinearLayout(ctx);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setPadding(dp(12), 0, 0, 0);
            title = new TextView(ctx);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            title.setLineSpacing(0f, 1.15f);
            texts.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            subtitle = new TextView(ctx);
            subtitle.setTextSize(11.5f);
            subtitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            subtitle.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            subtitle.setSingleLine(true);
            subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
            subtitle.setLineSpacing(0f, 1.15f);
            subtitle.setPadding(0, dp(5), 0, 0);
            texts.addView(subtitle, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            row.addView(texts, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            quality = new TextView(ctx);
            quality.setTextSize(9.5f);
            quality.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            quality.setTextColor(MusicTokens.withAlpha(MusicTokens.ON_SURFACE_VARIANT, 0.78f));
            row.addView(quality, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            bars = new LinearLayout(ctx);
            bars.setOrientation(LinearLayout.HORIZONTAL);
            bars.setGravity(Gravity.CENTER_VERTICAL);
            for (int i = 0; i < 5; i++) {
                View b = new View(ctx);
                GradientDrawable bbg = new GradientDrawable();
                bbg.setColor(MusicTokens.ON_SURFACE);
                bbg.setCornerRadius(dp(999));
                b.setBackground(bbg);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    dp(2.6f), dp(BAR_H[i]));
                blp.bottomMargin = 0;
                if (i < 4) blp.rightMargin = dp(1.5f);
                bars.addView(b, blp);
                barViews[i] = b;
            }
            row.addView(bars, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(24)));
        }

        void bind(MusicInfo m, boolean active, boolean playing) {
            title.setText(m.name == null || m.name.isEmpty() ? "未知歌曲" : m.name);
            title.setTextSize(14.5f);
            title.setTypeface(Typeface.create("sans-serif-medium",
                active ? Typeface.BOLD : Typeface.NORMAL));
            title.setTextColor(active ? MusicTokens.ON_SURFACE
                : MusicTokens.withAlpha(MusicTokens.ON_SURFACE, 0.86f));
            String artist = m.singer == null || m.singer.isEmpty() ? "未知歌手" : m.singer;
            String album = m.meta != null && m.meta.albumName != null
                && !m.meta.albumName.trim().isEmpty() ? m.meta.albumName.trim() : "";
            subtitle.setText(album.isEmpty() ? artist : artist + " · " + album);

            String q = "";
            try {
                if (m.meta != null && m.meta.bestQuality() != null) {
                    q = m.meta.bestQuality().getCode();
                }
            } catch (Throwable ignored) { }
            quality.setText(q == null ? "" : q.toUpperCase());
            boolean showQ = !active && q != null && !q.isEmpty();
            quality.setVisibility(showQ ? View.VISIBLE : View.GONE);

            if (active && playing) startBars(); else stopBars();
            bars.setVisibility(active ? View.VISIBLE : View.GONE);

            String url = m.meta != null ? m.meta.picUrl : null;
            if (url != null && !url.isEmpty()) {
                ImgUtil.load(url, new CustomTarget<android.graphics.Bitmap>() {
                    @Override public void onResourceReady(android.graphics.Bitmap res, Transition<? super android.graphics.Bitmap> t) {
                        art.setImageBitmap(res);
                    }
                    @Override public void onLoadFailed(android.graphics.drawable.Drawable e) {
                        art.setImageDrawable(null);
                    }
                });
            } else {
                art.setImageDrawable(null);
            }
            GradientDrawable sel = new GradientDrawable();
            sel.setColor(active ? MusicTokens.PRIMARY_CONTAINER : MusicTokens.SURFACE_HIGH);
            sel.setCornerRadius(dp(ROW_RADIUS));
            row.setBackground(sel);
        }

        private void startBars() {
            bars.setVisibility(View.VISIBLE);
            if (animating) return;
            animating = true;
            handler.removeCallbacks(ticker);
            handler.post(ticker);
        }

        void stopBars() {
            animating = false;
            handler.removeCallbacks(ticker);
        }

        private void paintBars() {
            for (int i = 0; i < 5; i++) {
                float wave = (float) ((Math.sin(phase * Math.PI * 2 + i * 1.18) + 1) / 2);
                barViews[i].setScaleY(0.32f + wave * 0.68f);
                barViews[i].setPivotY(dp(BAR_H[i]));
            }
        }
    }
}