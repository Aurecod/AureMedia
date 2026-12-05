package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.music.model.MusicInfo;
import com.fongmi.android.tv.music.play.MusicPlayback;
import com.fongmi.android.tv.music.play.MusicPlayer;
import com.fongmi.android.tv.utils.ImgUtil;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.List;

/**
 * ★ 悬浮 mini player —— 完全对标 CyShineMusic MiniPlayerBar。
 * 结构（原版 mini_player_bar.dart + toolbar_capsule.dart + floating_player_bar.dart）：
 *   - 根 FrameLayout：内容层 + 进度条层（沿胶囊边框描边 2.4px，primary 86%）
 *   - 内容（原版 Row）：封面40(旋转) + 间距10 + 标题14 w600/歌手11.5 w500(间距1)
 *     + 上一首40(icon24) + 播放40(圆primaryContainer,icon26) + 下一首40(icon24)
 *   - 手势：水平滑动切歌（阻力0.55/max44/commit26.4/弹簧回位/滑出130ms切歌滑入）
 */
public class MiniPlayerBar extends FrameLayout {

    private final Context context;
    private final MusicPlayer player;
    private final Runnable onOpen;
    private final ImageView cover;
    /** ★ 封面视图（供共享元素转场使用）。 */
    public View getCoverView() { return cover; }

    private final TextView titleView;
    private final TextView artistView;
    private final ImageView playBtn;
    private final MiniPlayerProgressView progressView;
    private MusicPlayer.Listener playerListener;
    private ObjectAnimator spinAnimator;
    private float shift;
    private String currentTitle = "";
    private String currentArtist = "";
    private float lastTouchX;
    private float touchSlop;
    private boolean intercepting;
    private View swipeContent;

    public MiniPlayerBar(Context context, Runnable onOpen) {
        super(context);
        this.context = context;
        this.onOpen = onOpen;
        this.player = MusicPlayer.get();

        // 内容层（原版 Row）
        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.HORIZONTAL);
        content.setGravity(Gravity.CENTER_VERTICAL);
        content.setPadding(dp(5), 0, dp(5), 0);
        addView(content, new LayoutParams(LayoutParams.MATCH_PARENT, dp(50)));
        swipeContent = content;

        // 封面（圆 40，旋转）
        cover = new ImageView(context);
        // ★ 共享元素转场名（对齐栖弦 artworkFlight 封面 Hero）
        cover.setTransitionName("player_cover");
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.setBackground(circle(MusicTokens.PRIMARY_CONTAINER));
        // ★ 只显示一个圆：封面裁成圆形。否则方形封面铺满后旋转时露出直角，
        // 与底层 circle 背景叠加 → 视觉上像多个圆。
        cover.setClipToOutline(true);
        cover.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View view, android.graphics.Outline outline) {
                outline.setOval(0, 0, view.getWidth(), view.getHeight());
            }
        });
        content.addView(cover, new LinearLayout.LayoutParams(dp(40), dp(40)));
        View gap1 = new View(context);
        content.addView(gap1, new LinearLayout.LayoutParams(dp(10), 1));

        // 标题/歌手
        LinearLayout labels = new LinearLayout(context);
        labels.setOrientation(LinearLayout.VERTICAL);
        titleView = text("暂无播放", 14, MusicTokens.ON_SURFACE, 600);
        titleView.setSingleLine(true);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        labels.addView(titleView);
        artistView = text("", 11.5f, MusicTokens.ON_SURFACE_VARIANT, 500);
        artistView.setSingleLine(true);
        artistView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        artistView.setVisibility(GONE);
        labels.addView(artistView);
        content.addView(labels, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        // 点击主体 → 播放页
        content.setOnClickListener(v -> { if (onOpen != null) onOpen.run(); });

        // 上一首（Material skip_previous）
        ImageView prev = iconBtnDrawable(R.drawable.ic_audio_skip_previous, 24, MusicTokens.ON_SURFACE_VARIANT);
        prev.setOnClickListener(v -> playRelative(false));
        content.addView(prev, new LinearLayout.LayoutParams(dp(40), dp(40)));

        // 播放/暂停（Material play/pause/replay，圆 primaryContainer，icon 26）
        playBtn = iconBtnDrawable(R.drawable.ic_audio_play, 26, MusicTokens.ON_PRIMARY_CONTAINER);
        playBtn.setBackground(circle(MusicTokens.PRIMARY_CONTAINER));
        playBtn.setOnClickListener(v -> {
            if (!player.hasTrack()) return;
            player.toggle();
        });
        content.addView(playBtn, new LinearLayout.LayoutParams(dp(40), dp(40)));

        // 下一首（Material skip_next）
        ImageView next = iconBtnDrawable(R.drawable.ic_audio_skip_next, 24, MusicTokens.ON_SURFACE_VARIANT);
        next.setOnClickListener(v -> playRelative(true));
        content.addView(next, new LinearLayout.LayoutParams(dp(40), dp(40)));

        // 进度条层（沿胶囊边框描边，覆盖内容之上，不拦截触摸）
        progressView = new MiniPlayerProgressView(context);
        addView(progressView, new LayoutParams(LayoutParams.MATCH_PARENT, dp(50)));

        // 原版 ToolbarCapsule：胶囊背景 surfaceContainerHigh + 边框 outlineVariant 32%
        GradientDrawable bg = rounded(MusicTokens.SURFACE_HIGH, 25);
        bg.setStroke(1, MusicTokens.OUTLINE_VARIANT & 0x52FFFFFF);
        setBackground(bg);

        // 水平滑动切歌手势（原版 floating_player_bar：阻力0.55/max44/commit26.4）
        // ★ 修复（二）：此前用 setOnTouchListener 挂在根上，但内部 content/按钮都是 clickable，
        //   DOWN 被子视图消费，根的手势监听器根本收不到事件 → 左右滑切歌失效。
        //   改用 ViewGroup 标准 onInterceptTouchEvent/onTouchEvent：子视图可正常点击，
        //   水平位移超过 touchSlop 时父容器 intercept 接管，交给 onTouchEvent 处理滑动。
        //   (此前的"requestDisallowInterceptTouchEvent + return true"方案同样被子视图消费 DOWN 阻断)
        touchSlop = android.view.ViewConfiguration.get(context).getScaledTouchSlop();

        playerListener = new MusicPlayer.Listener() {
            @Override public void onPosition(long positionMs, long durationMs) {
                float p = durationMs > 0 ? (float) positionMs / durationMs : 0f;
                post(() -> progressView.setProgress(p));
            }
            @Override public void onState(boolean playing, boolean loading, boolean ended) {
                post(() -> {
                    int res = ended ? R.drawable.ic_audio_replay : (playing ? R.drawable.ic_audio_pause : R.drawable.ic_audio_play);
                    playBtn.setImageResource(res);
                    if (playing) startSpin(); else stopSpin();
                });
            }
            @Override public void onTrack(String title, String artist) {
                post(() -> {
                    showTrack(title, artist);
                    // ★ 切歌立即归零：此前残留上一曲的 progress（且迷你条无人轮询 → 永久卡住）。
                    progressView.setProgress(0f);
                });
            }
            @Override public void onError(String message) {}
            @Override public void onQueueChanged() {}
            @Override public void onModeChanged(MusicPlayer.Mode mode) {}
        };
        player.addListener(playerListener);
        // 反复重建时反注册，避免 listener 累积（回调到已回收 view）
        addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { }
            @Override public void onViewDetachedFromWindow(View v) {
                removeOnAttachStateChangeListener(this);
                player.removeListener(playerListener);
            }
        });

        // 已有曲目时同步显示
        MusicInfo cur = player.getCurrentMusic();
        if (cur != null && cur.name != null) showTrack(cur.name, cur.singer);
    }

    private boolean hasQueue() {
        List<MusicInfo> q = player.getQueue();
        return q != null && q.size() > 1;
    }

    /**
     * ★ 水平滑动切歌拦截：子视图（content/按钮）clickable 消费 DOWN，根上的
     * setOnTouchListener 收不到事件。用 ViewGroup 标准机制——子视图先收 DOWN，
     * 水平位移超过 touchSlop 时父容器 intercept 接管（子视图收到 CANCEL，onClick
     * 不触发），后续交给 {@link #onTouchEvent}。
     */
    @Override
    public boolean onInterceptTouchEvent(android.view.MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case android.view.MotionEvent.ACTION_DOWN:
                lastTouchX = ev.getRawX();
                shift = 0f;
                intercepting = false;
                return false; // 让子视图（按钮/内容）先正常处理点击
            case android.view.MotionEvent.ACTION_MOVE:
                if (!intercepting) {
                    float dx = Math.abs(ev.getRawX() - lastTouchX);
                    if (dx > touchSlop) {
                        intercepting = true;
                        lastTouchX = ev.getRawX(); // 从 intercept 点开始累计位移
                        return true;
                    }
                }
                return intercepting;
            case android.view.MotionEvent.ACTION_UP:
            case android.view.MotionEvent.ACTION_CANCEL:
                boolean was = intercepting;
                intercepting = false;
                return was;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(android.view.MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case android.view.MotionEvent.ACTION_MOVE:
                float dx = ev.getRawX() - lastTouchX;
                lastTouchX = ev.getRawX();
                float target = shift + dx * 0.55f;
                float limit = hasQueue() ? 44f : 14f;
                shift = Math.max(-limit, Math.min(limit, target));
                swipeContent.setTranslationX(shift);
                return true;
            case android.view.MotionEvent.ACTION_UP:
                boolean commit = Math.abs(shift) >= 26.4f;
                if (commit && hasQueue()) {
                    runSwitch(shift < 0 ? -1 : 1, swipeContent);
                } else {
                    settle(swipeContent);
                }
                shift = 0f;
                intercepting = false;
                return true;
            case android.view.MotionEvent.ACTION_CANCEL:
                settle(swipeContent);
                shift = 0f;
                intercepting = false;
                return true;
        }
        return false;
    }

    /** 滑动退出 + 切歌 + 新歌从对侧滑入（原版 _runSwitch：130ms emphasizedAccelerate） */
    private void runSwitch(int sign, final View content) {
        float target = sign * 72f;
        content.animate().translationX(target).setDuration(130).withEndAction(() -> {
            playRelative(sign < 0);
            content.setTranslationX(-target);
            content.animate().translationX(0).setDuration(220).start();
        }).start();
    }

    /** 弹簧回位（原版 SpringSimulation，Overshoot 近似） */
    private void settle(final View content) {
        content.animate().translationX(0).setDuration(200).setInterpolator(
            new android.view.animation.OvershootInterpolator(0.6f)).start();
        shift = 0;
    }

    private void startSpin() {
        if (spinAnimator == null) {
            spinAnimator = ObjectAnimator.ofFloat(cover, View.ROTATION, 0f, 360f);
            spinAnimator.setDuration(24000);
            spinAnimator.setInterpolator(new LinearInterpolator());
            spinAnimator.setRepeatCount(ValueAnimator.INFINITE);
        }
        if (!spinAnimator.isStarted() && !spinAnimator.isRunning()) spinAnimator.start();
        else if (spinAnimator.isPaused()) spinAnimator.resume();
    }

    private void stopSpin() {
        if (spinAnimator != null && spinAnimator.isRunning()) spinAnimator.pause();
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
                ImgUtil.load(cur.name == null ? "" : cur.name, cur.meta.picUrl, cover);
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
        // ★ 乐观更新：切歌要重新解析音源（网络耗时数秒），期间先立刻刷新标题/封面/进度环。
        //   原先只在 resolve 完成的回调里 showTrack → 按下上一首/下一首后要干等 →「反应不及时」。
        progressView.setProgress(0f);
        showTrack(music.name, music.singer);
        MusicPlayback.play(context, music, () -> post(() -> showTrack(music.name, music.singer)));
    }

    private ImageView iconBtnDrawable(int res, float sp, int color) {
        ImageView iv = new ImageView(context);
        iv.setImageResource(res);
        iv.setColorFilter(color);
        iv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iv.setPadding(dp(6), dp(6), dp(6), dp(6));
        return iv;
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
        d.setCornerRadius(ResUtil.dp2px(radius));
        return d;
    }

    private GradientDrawable circle(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setShape(GradientDrawable.OVAL);
        return d;
    }
}
