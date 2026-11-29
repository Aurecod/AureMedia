package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.fongmi.android.tv.music.model.MusicInfo;
import com.fongmi.android.tv.music.play.MusicPlayback;
import com.fongmi.android.tv.music.play.MusicPlayer;
import com.fongmi.android.tv.utils.ImgUtil;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.List;

/**
 * ★ 悬浮 mini player —— 对标 CyShineMusic MiniPlayerBar。
 * 恒定悬浮位置（底部导航上方）：封面40(圆) + 标题14 w600/歌手11.5 + 上一首 +
 * 播放/暂停(圆 primaryContainer) + 下一首。点击主体 → 播放页。监听 MusicPlayer。
 */
public class MiniPlayerBar extends LinearLayout {

    private final Context context;
    private final MusicPlayer player;
    private final Runnable onOpen;
    private final ImageView cover;
    private final TextView titleView;
    private final TextView artistView;
    private final TextView playBtn;
    private String currentTitle = "";
    private String currentArtist = "";

    public MiniPlayerBar(Context context, Runnable onOpen) {
        super(context);
        this.context = context;
        this.onOpen = onOpen;
        this.player = MusicPlayer.get();

        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(5), 0, dp(5), 0);
        setMinimumHeight(dp(64));

        // 封面（圆 40）
        cover = new ImageView(context);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.setBackground(circle(MusicTokens.PRIMARY_CONTAINER));
        addView(cover, new LayoutParams(dp(40), dp(40)));
        View gap1 = new View(context);
        addView(gap1, new LayoutParams(dp(10), 1));

        // 标题/歌手
        LinearLayout labels = new LinearLayout(context);
        labels.setOrientation(VERTICAL);
        titleView = text("暂无播放", 14, MusicTokens.ON_SURFACE, 600);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        labels.addView(titleView);
        artistView = text("", 11.5f, MusicTokens.ON_SURFACE_VARIANT, 500);
        artistView.setSingleLine(true);
        artistView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        artistView.setVisibility(GONE);
        labels.addView(artistView);
        addView(labels, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        // 点击主体 → 播放页
        setOnClickListener(v -> { if (onOpen != null) onOpen.run(); });

        // 上一首
        TextView prev = iconBtn("⏮", 24, MusicTokens.ON_SURFACE_VARIANT);
        prev.setOnClickListener(v -> playRelative(false));
        addView(prev, new LayoutParams(dp(40), dp(40)));

        // 播放/暂停（圆 primaryContainer）
        playBtn = iconBtn("▶", 26, MusicTokens.ON_PRIMARY_CONTAINER);
        playBtn.setBackground(circle(MusicTokens.PRIMARY_CONTAINER));
        playBtn.setOnClickListener(v -> {
            if (!player.hasTrack()) return;
            player.toggle();
        });
        addView(playBtn, new LayoutParams(dp(40), dp(40)));

        // 下一首
        TextView next = iconBtn("⏭", 24, MusicTokens.ON_SURFACE_VARIANT);
        next.setOnClickListener(v -> playRelative(true));
        addView(next, new LayoutParams(dp(40), dp(40)));

        player.setListener(new MusicPlayer.Listener() {
            @Override public void onPosition(long positionMs, long durationMs) {}
            @Override public void onState(boolean playing, boolean loading, boolean ended) {
                post(() -> playBtn.setText(playing ? "⏸" : "▶"));
            }
            @Override public void onTrack(String title, String artist) {
                post(() -> showTrack(title, artist));
            }
            @Override public void onError(String message) {}
            @Override public void onQueueChanged() {}
            @Override public void onModeChanged(MusicPlayer.Mode mode) {}
        });

        // 已有曲目时同步显示
        MusicInfo cur = player.getCurrentMusic();
        if (cur != null && cur.name != null) showTrack(cur.name, cur.singer);
    }

    private void showTrack(String title, String artist) {
        currentTitle = title == null ? "" : title;
        currentArtist = artist == null ? "" : artist;
        titleView.setText(currentTitle.isEmpty() ? "暂无播放" : currentTitle);
        if (currentArtist.isEmpty()) {
            artistView.setVisibility(GONE);
        } else {
            artistView.setVisibility(VISIBLE);
            artistView.setText(currentArtist);
        }
        MusicInfo cur = player.getCurrentMusic();
        if (cur != null && cur.meta != null && cur.meta.picUrl != null && !cur.meta.picUrl.isEmpty()) {
            try {
                ImgUtil.load(context, cur.meta.picUrl, dp(40), dp(40),
                    new com.bumptech.glide.request.target.CustomTarget<android.graphics.drawable.Drawable>(dp(40), dp(40)) {
                        @Override
                        public void onResourceReady(android.graphics.drawable.Drawable resource,
                            com.bumptech.glide.request.transition.Transition<? super android.graphics.drawable.Drawable> t) {
                            cover.setImageDrawable(resource);
                        }
                        @Override
                        public void onLoadFailed(android.graphics.drawable.Drawable d) {
                            cover.setImageDrawable(null);
                        }
                        @Override
                        public void onLoadCleared(android.graphics.drawable.Drawable d) {
                            cover.setImageDrawable(null);
                        }
                    });
            } catch (Throwable e) {
                cover.setImageDrawable(null);
            }
        } else {
            cover.setImageDrawable(null);
        }
    }

    private void playRelative(boolean next) {
        List<MusicInfo> q = player.getQueue();
        if (q == null || q.isEmpty()) return;
        int idx = next ? player.nextIndex() : player.prevIndex();
        if (idx < 0 || idx >= q.size()) return;
        MusicInfo music = q.get(idx);
        player.setQueueIndex(idx);
        MusicPlayback.play(context, music, () -> post(() -> {
            showTrack(music.name, music.singer);
        }));
    }

    private TextView iconBtn(String glyph, float sp, int color) {
        TextView tv = new TextView(context);
        tv.setText(glyph);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setGravity(Gravity.CENTER);
        return tv;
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

    private GradientDrawable circle(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setShape(GradientDrawable.OVAL);
        return d;
    }
}
