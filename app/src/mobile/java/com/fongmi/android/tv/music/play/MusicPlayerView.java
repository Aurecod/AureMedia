package com.fongmi.android.tv.music.play;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.BitmapShader;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;

import com.fongmi.android.tv.music.ui.MusicTokens;
import com.fongmi.android.tv.utils.ResUtil;

/**
 * ★ 播放页 UI —— 对标 CyShineMusic player_page：
 * TopChromeRow（返回 + 标题 + 菜单）+ 旋转封面（SpinningCoverArt）+ 专辑名 +
 * TransportBar（进度 Slider + 时间行 + 播放模式/上一首/播放/下一首/队列）。
 */
public class MusicPlayerView extends FrameLayout {

    public interface Control {
        void onBack();
        void onTogglePlay();
        void onSeek(long positionMs);
        void onPrevious();
        void onNext();
        void onMode();
        void onQueue();
        void onSleepTimer();
        void onCoverMenu();
    }

    private final Context context;
    private final Control control;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private TextView titleText;
    private TextView artistText;
    private TextView positionText;
    private TextView durationText;
    private SeekBar seekBar;
    private CoverView cover;
    private LyricsPanel lyricsPanel;
    private ImageView playIcon;
    private ImageView modeIcon;
    private boolean playing;
    private boolean showingLyrics;
    private boolean dragging;
    private long dragPosition;

    public MusicPlayerView(Context context, Control control) {
        super(context);
        this.context = context;
        this.control = control;
        boolean carPad = com.fongmi.android.tv.music.store.MusicSettings.get(context).carPadMode();
        if (carPad) buildCarRow(); else buildColumn();
    }

    public void setTrack(String title, String artist) {
        setTrack(null, title, artist);
    }

    public void setTrack(String coverUrl, String title, String artist) {
        if (titleText != null) titleText.setText(title == null || title.isEmpty() ? "未知歌曲" : title);
        if (artistText != null) artistText.setText(artist == null || artist.isEmpty() ? "未知歌手" : artist);
        if (cover != null) {
            cover.setCoverUrl(coverUrl);
            boolean flowing = com.fongmi.android.tv.music.store.MusicSettings.get(context).flowingLight();
            if (flowing) {
                cover.onCoverLoaded = color -> {
                    post(() -> applyFlowingBackground(color));
                };
            } else {
                cover.onCoverLoaded = null;
                setBackgroundColor(MusicTokens.playerSurface());
            }
        }
    }

    /** 流光背景：取封面主色做柔和渐变（顶部主色60%、底部深色）。 */
    private void applyFlowingBackground(int color) {
        int c = 0xFF000000 | (color & 0xFFFFFF);
        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
        int top = 0xFF000000 | (Math.min(255, r + 30) << 16) | (Math.min(255, g + 30) << 8) | Math.min(255, b + 30);
        int bottom = 0xFF000000 | ((int)(r * 0.55) << 16) | ((int)(g * 0.55) << 8) | (int)(b * 0.55);
        setBackground(new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{ top, bottom }));
    }

    public void setProgress(long positionMs, long durationMs) {
        if (lyricsPanel != null) lyricsPanel.update(positionMs);
        if (dragging || durationMs <= 0) return;
        if (durationText != null) durationText.setText(format(durationMs));
        if (positionText != null) positionText.setText(format(positionMs));
        if (seekBar != null) {
            seekBar.setMax((int) durationMs);
            seekBar.setProgress((int) positionMs);
        }
    }

    public void setPlaying(boolean isPlaying) {
        this.playing = isPlaying;
        if (playIcon != null) playIcon.setImageResource(isPlaying
            ? com.fongmi.android.tv.R.drawable.ic_audio_pause
            : com.fongmi.android.tv.R.drawable.ic_audio_play);
    }

    /** 设置歌词（播放页拉取后调用）。 */
    public void setLyric(com.fongmi.android.tv.music.model.LyricInfo lyric) {
        if (lyricsPanel != null) lyricsPanel.setLyric(lyric);
    }

    /** 切换封面/歌词视图。 */
    public void toggleLyrics() {
        showLyrics(!showingLyrics);
    }

    /** ★ 歌词页显隐（对齐栖弦紧凑布局 PageView：封面页 ⇄ 歌词页）。 */
    private void showLyrics(boolean show) {
        showingLyrics = show;
        if (cover != null) cover.setVisibility(show ? GONE : VISIBLE);
        if (lyricsPanel != null) lyricsPanel.setVisibility(show ? VISIBLE : GONE);
    }

    /** ★ 封面手势：左滑→歌词页，右滑→封面页，轻点→封面操作菜单。 */
    private void attachCoverSwipe(View v) {
        final float slop = android.view.ViewConfiguration.get(context).getScaledTouchSlop();
        final float[] downX = {0f};
        v.setOnTouchListener((view, ev) -> {
            switch (ev.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    downX[0] = ev.getX();
                    // ★ 父容器不拦截本区域手势（对齐栖弦 PageView 左滑切页）
                    if (view.getParent() != null) view.getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case android.view.MotionEvent.ACTION_MOVE:
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                    if (view.getParent() != null) view.getParent().requestDisallowInterceptTouchEvent(false);
                    float dx = ev.getX() - downX[0];
                    if (Math.abs(dx) > slop * 2f) {
                        showLyrics(dx < 0); // 左滑→歌词
                    } else {
                        control.onCoverMenu();
                    }
                    return true;
            }
            return false;
        });
    }

    /** 更新播放模式图标（顺序/随机/单曲循环）。 */
    public void setMode(MusicPlayer.Mode mode) {
        if (modeIcon == null) return;
        switch (mode) {
            case SHUFFLE: modeIcon.setImageResource(com.fongmi.android.tv.R.drawable.ic_audio_shuffle); break;
            case REPEAT_ONE: modeIcon.setImageResource(com.fongmi.android.tv.R.drawable.ic_audio_repeat_one); break;
            default: modeIcon.setImageResource(com.fongmi.android.tv.R.drawable.ic_audio_repeat); break;
        }
    }

    /** 车机/平板横向分栏布局（car_pad_mode）。左：封面+曲目信息；右：歌词+控制。 */
    /** ★ 车机界面大小（car_display_size）：0.85 紧凑 / 1.0 标准 / 1.25 更大。 */
    private void coverSize() {
        // 已内联到 buildCarRow/buildColumn 响应式封面，保留空壳避免破坏调用点
    }
    private void buildCarRow() {
        setBackgroundColor(MusicTokens.playerSurface());
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(16), dp(12), dp(16), dp(14));
        addView(row, new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        // 左列：返回 + 封面 + 曲目
        LinearLayout left = new LinearLayout(context);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams leftLp = new LinearLayout.LayoutParams(0,
            LayoutParams.MATCH_PARENT, 0.45f);
        row.addView(left, leftLp);

        LinearLayout chrome = new LinearLayout(context);
        chrome.setOrientation(LinearLayout.HORIZONTAL);
        chrome.setGravity(Gravity.CENTER_VERTICAL);
        ImageView back = icon(com.fongmi.android.tv.R.drawable.ic_audio_close, MusicTokens.playerInk(), 30);
        back.setOnClickListener(v -> control.onBack());
        chrome.addView(back);
        titleText = text("", 20, MusicTokens.playerInk());
        titleText.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        chrome.addView(titleText, new LinearLayout.LayoutParams(0,
            LayoutParams.WRAP_CONTENT, 1f));
        left.addView(chrome);

        FrameLayout coverWrap = new FrameLayout(context);
        coverWrap.setLayoutParams(new LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, 0, 1f));
        cover = new CoverView(context);
        // ★ 封面响应式（对齐栖弦 min(w×0.88, h×0.68) clamp(160, 400×1.12) × carDisplayScale）
        float cScale = com.fongmi.android.tv.music.store.MusicSettings.get(context).carDisplaySize();
        if (cScale <= 0) cScale = 1.0f;
        android.util.DisplayMetrics cdm = getResources().getDisplayMetrics();
        int wideCover = Math.min(
            Math.round(cdm.widthPixels * 0.88f), Math.round(cdm.heightPixels * 0.68f));
        wideCover = Math.max(160, Math.min(wideCover, Math.round(dp(400) * 1.12f * cScale)));
        FrameLayout.LayoutParams coverLp = new FrameLayout.LayoutParams(wideCover, wideCover,
            Gravity.CENTER);
        coverWrap.addView(cover, coverLp);
        attachCoverSwipe(cover);
        left.addView(coverWrap);

        artistText = text("", 16, MusicTokens.withAlpha(MusicTokens.playerInk(), 0.80f));
        artistText.setGravity(Gravity.CENTER);
        artistText.setPadding(0, dp(14), 0, dp(6));
        left.addView(artistText);

        // 右列：歌词 + 控制
        LinearLayout right = new LinearLayout(context);
        right.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(0,
            LayoutParams.MATCH_PARENT, 0.55f);
        row.addView(right, rightLp);

        lyricsPanel = new LyricsPanel(context);
        lyricsPanel.setOnSeek(pos -> control.onSeek(pos));
        lyricsPanel.setVisibility(VISIBLE);
        right.addView(lyricsPanel, new LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout transport = new LinearLayout(context);
        transport.setOrientation(LinearLayout.VERTICAL);
        transport.setPadding(dp(16), dp(10), dp(16), 0);
        seekBar = new SeekBar(context);
        seekBar.setMax(1000);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                dragging = true;
                dragPosition = progress;
                if (positionText != null) positionText.setText(format(progress));
            }
            @Override
            public void onStartTrackingTouch(SeekBar bar) { dragging = true; }
            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                dragging = false;
                control.onSeek(dragPosition);
            }
        });
        transport.addView(seekBar);

        LinearLayout times = new LinearLayout(context);
        times.setOrientation(LinearLayout.HORIZONTAL);
        positionText = text("0:00", 12, MusicTokens.withAlpha(MusicTokens.playerInk(), 0.60f));
        durationText = text("0:00", 12, MusicTokens.withAlpha(MusicTokens.playerInk(), 0.60f));
        durationText.setGravity(Gravity.RIGHT);
        times.addView(positionText, new LinearLayout.LayoutParams(0,
            LayoutParams.WRAP_CONTENT, 1f));
        times.addView(durationText);
        transport.addView(times);

        LinearLayout controls = new LinearLayout(context);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(0, dp(10), 0, dp(4));
        // ★ 按钮改用矢量图标（对齐栖弦 Material 图标，替代 Unicode 字形）
        modeIcon = icon(com.fongmi.android.tv.R.drawable.ic_audio_repeat, MusicTokens.playerInk(), 25);
        modeIcon.setOnClickListener(v -> control.onMode());
        controls.addView(modeIcon);
        ImageView prev = icon(com.fongmi.android.tv.R.drawable.ic_audio_skip_previous, MusicTokens.playerInk(), 38);
        prev.setOnClickListener(v -> control.onPrevious());
        controls.addView(prev);
        playIcon = icon(com.fongmi.android.tv.R.drawable.ic_audio_play, MusicTokens.playerInk(), 56);
        playIcon.setOnClickListener(v -> control.onTogglePlay());
        controls.addView(playIcon);
        ImageView next = icon(com.fongmi.android.tv.R.drawable.ic_audio_skip_next, MusicTokens.playerInk(), 38);
        next.setOnClickListener(v -> control.onNext());
        controls.addView(next);
        ImageView queue = icon(com.fongmi.android.tv.R.drawable.ic_audio_queue, MusicTokens.playerInk(), 25);
        queue.setOnClickListener(v -> control.onQueue());
        controls.addView(queue);
        // ★ 宽屏：transport/controls 移到左列（封面下方），对齐栖弦 AlbumPage+TransportBar
        left.addView(transport);
        left.addView(controls);
    }

    private void buildColumn() {
        setBackgroundColor(MusicTokens.playerSurface());

        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(8), dp(8), dp(8), dp(14));
        addView(column, new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        // TopChromeRow：返回 + 标题 + 菜单
        LinearLayout chrome = new LinearLayout(context);
        chrome.setOrientation(LinearLayout.HORIZONTAL);
        chrome.setGravity(Gravity.CENTER_VERTICAL);
        chrome.setPadding(dp(4), dp(12), dp(4), dp(4));
        ImageView back = icon(com.fongmi.android.tv.R.drawable.ic_audio_close, MusicTokens.playerInk(), 30);
        back.setOnClickListener(v -> control.onBack());
        chrome.addView(back);
        titleText = text("", 17, MusicTokens.playerInk());
        titleText.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        chrome.addView(titleText, new LinearLayout.LayoutParams(0,
            LayoutParams.WRAP_CONTENT, 1f));
        // 定时关闭按钮（timer 胶囊）
        ImageView timer = icon(com.fongmi.android.tv.R.drawable.ic_audio_timer, MusicTokens.playerInk(), 22);
        timer.setOnClickListener(v -> control.onSleepTimer());
        chrome.addView(timer);
        // 封面操作菜单
        ImageView menu = icon(com.fongmi.android.tv.R.drawable.ic_audio_more, MusicTokens.playerInk(), 24);
        menu.setOnClickListener(v -> control.onCoverMenu());
        chrome.addView(menu);
        column.addView(chrome);

        // 封面区（权重 1）—— 封面 + 歌词面板（左滑切歌词页，点击弹封面菜单）
        FrameLayout coverWrap = new FrameLayout(context);
        coverWrap.setLayoutParams(new LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, 0, 1f));
        cover = new CoverView(context);
        // ★ 封面响应式（对齐栖弦 min(w×0.86, h×0.62) clamp(160, 360×1.12)）
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int compactCover = Math.min(
            Math.round(dm.widthPixels * 0.86f), Math.round(dm.heightPixels * 0.62f));
        compactCover = Math.max(160, Math.min(compactCover, Math.round(dp(360) * 1.12f)));
        FrameLayout.LayoutParams coverLp = new FrameLayout.LayoutParams(compactCover, compactCover,
            Gravity.CENTER);
        coverWrap.addView(cover, coverLp);
        lyricsPanel = new LyricsPanel(context);
        lyricsPanel.setOnSeek(pos -> control.onSeek(pos));
        lyricsPanel.setVisibility(GONE);
        coverWrap.addView(lyricsPanel, new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        // ★ 手势挂 coverWrap（全屏）而非 cover（居中 300dp）：用户滑动封面页任意区域都切歌词
        attachCoverSwipe(coverWrap);
        column.addView(coverWrap);

        // 专辑名 + 歌手
        LinearLayout meta = new LinearLayout(context);
        meta.setOrientation(LinearLayout.VERTICAL);
        meta.setGravity(Gravity.CENTER);
        meta.setPadding(0, dp(16), 0, dp(10));
        artistText = text("", 15, MusicTokens.withAlpha(MusicTokens.playerInk(), 0.80f));
        artistText.setGravity(Gravity.CENTER);
        meta.addView(artistText);
        column.addView(meta);

        // TransportBar：进度 + 时间 + 控制行
        LinearLayout transport = new LinearLayout(context);
        transport.setOrientation(LinearLayout.VERTICAL);
        transport.setPadding(dp(16), 0, dp(16), 0);

        seekBar = new SeekBar(context);
        seekBar.setMax(1000);
        seekBar.setPadding(dp(0), 0, dp(0), 0);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (!fromUser) return;
                dragging = true;
                dragPosition = progress;
                if (positionText != null) positionText.setText(format(progress));
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
                dragging = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                dragging = false;
                if (control != null) control.onSeek(dragPosition);
            }
        });
        transport.addView(seekBar);

        LinearLayout timeRow = new LinearLayout(context);
        timeRow.setOrientation(LinearLayout.HORIZONTAL);
        timeRow.setPadding(dp(4), 0, dp(4), dp(4));
        positionText = text("0:00", 12, MusicTokens.playerMuted());
        timeRow.addView(positionText);
        TextView spacer = new TextView(context);
        timeRow.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        durationText = text("0:00", 12, MusicTokens.playerMuted());
        durationText.setGravity(Gravity.END);
        timeRow.addView(durationText);
        transport.addView(timeRow);

        LinearLayout controls = new LinearLayout(context);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(0, dp(10), 0, dp(10));
        // ★ 按钮改用矢量图标（对齐栖弦 Material 图标，替代 Unicode 字形）
        modeIcon = icon(com.fongmi.android.tv.R.drawable.ic_audio_repeat, MusicTokens.playerInk(), 25);
        modeIcon.setOnClickListener(v -> control.onMode());
        controls.addView(modeIcon);
        ImageView prev = icon(com.fongmi.android.tv.R.drawable.ic_audio_skip_previous, MusicTokens.playerInk(), 38);
        prev.setOnClickListener(v -> control.onPrevious());
        controls.addView(prev);
        FrameLayout playWrap = new FrameLayout(context);
        playIcon = icon(com.fongmi.android.tv.R.drawable.ic_audio_play, MusicTokens.playerInk(), 56);
        playWrap.addView(playIcon);
        playWrap.setOnClickListener(v -> control.onTogglePlay());
        controls.addView(playWrap);
        ImageView next = icon(com.fongmi.android.tv.R.drawable.ic_audio_skip_next, MusicTokens.playerInk(), 38);
        next.setOnClickListener(v -> control.onNext());
        controls.addView(next);
        ImageView queue = icon(com.fongmi.android.tv.R.drawable.ic_audio_queue, MusicTokens.playerInk(), 25);
        queue.setOnClickListener(v -> control.onQueue());
        controls.addView(queue);
        transport.addView(controls);

        column.addView(transport);
    }

    private TextView text(String str, float sp, int color) {
        TextView tv = new TextView(context);
        tv.setText(str);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        return tv;
    }

    /** ★ 矢量图标按钮（对齐栖弦 Material 图标，替代 Unicode 字形）。 */
    private ImageView icon(int res, int color, int sizeDp) {
        ImageView iv = new ImageView(context);
        iv.setImageResource(res);
        iv.setColorFilter(color);
        iv.setPadding(dp(16), dp(10), dp(16), dp(10));
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setAdjustViewBounds(true);
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
            dp(sizeDp), dp(sizeDp));
        iv.setLayoutParams(lp);
        return iv;
    }

    private int dp(int v) {
        return ResUtil.dp2px(v);
    }

    private static String format(long ms) {
        long totalSec = ms / 1000;
        long m = totalSec / 60;
        long s = totalSec % 60;
        long h = m / 60;
        m = m % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s)
            : String.format("%d:%02d", m, s);
    }

    /** 旋转渐变封面（SpinningCoverArt 对标：圆形渐变 + 慢速旋转）。 */
    private class CoverView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private float angle;
        private android.graphics.Bitmap coverBitmap;
        private int dominantColor = MusicTokens.SECONDARY_CONTAINER;
        OnCoverColor onCoverLoaded;

        CoverView(Context context) {
            super(context);
            Runnable tick = new Runnable() {
                @Override
                public void run() {
                    // ★ 对齐栖弦 SpinningCoverArt：24s/圈 = 15°/s。40ms 帧 → 每帧 0.6°。
                    angle += 0.6f;
                    if (angle > 360) angle -= 360;
                    invalidate();
                    handler.postDelayed(this, 40);
                }
            };
            handler.postDelayed(tick, 40);
        }

        /** 加载真实封面（flowing_light 取色 / car 显示用）。 */
        void setCoverUrl(String url) {
            if (url == null || url.isEmpty()) return;
            try {
                com.fongmi.android.tv.utils.ImgUtil.load(url, new com.fongmi.android.tv.impl.CustomTarget<android.graphics.Bitmap>() {
                    @Override public void onResourceReady(android.graphics.Bitmap resource,
                                                          com.bumptech.glide.request.transition.Transition<? super android.graphics.Bitmap> transition) {
                        coverBitmap = resource;
                        dominantColor = dominant(resource);
                        invalidate();
                        if (onCoverLoaded != null) onCoverLoaded.onColor(dominantColor);
                    }
                    @Override public void onLoadFailed(android.graphics.drawable.Drawable errorDrawable) { }
                    @Override public void onLoadCleared(android.graphics.drawable.Drawable placeholder) { }
                });
            } catch (Throwable ignored) { }
        }

        private int dominant(android.graphics.Bitmap b) {
            try {
                int w = Math.min(32, b.getWidth());
                int h = Math.min(32, b.getHeight());
                long r = 0, g = 0, bl = 0;
                int n = 0;
                for (int x = 0; x < w; x += 4) {
                    for (int y = 0; y < h; y += 4) {
                        int c = b.getPixel(x, y);
                        r += (c >> 16) & 0xFF; g += (c >> 8) & 0xFF; bl += c & 0xFF; n++;
                    }
                }
                if (n == 0) return MusicTokens.SECONDARY_CONTAINER;
                return (0xFF << 24) | (((int) (r / n)) << 16) | (((int) (g / n)) << 8) | (int) (bl / n);
            } catch (Throwable e) { return MusicTokens.SECONDARY_CONTAINER; }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth();
            int h = getHeight();
            if (w == 0 || h == 0) return;
            float cx = w / 2f;
            float cy = h / 2f;
            float r = Math.min(w, h) / 2f;
            canvas.save();
            canvas.rotate(angle, cx, cy);
            rect.set(cx - r, cy - r, cx + r, cy + r);
            if (coverBitmap != null) {
                paint.setShader(new BitmapShader(coverBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
                canvas.drawCircle(cx, cy, r, paint);
                paint.setShader(null);
                paint.setColor(0x22000000);
                canvas.drawCircle(cx, cy, r * 0.42f, paint);
                paint.setColor(MusicTokens.SURFACE_LOWEST);
                canvas.drawCircle(cx, cy, r * 0.08f, paint);
            } else {
                paint.setShader(new LinearGradient(0, 0, w, h,
                    MusicTokens.SECONDARY_CONTAINER, MusicTokens.PRIMARY, Shader.TileMode.CLAMP));
                canvas.drawArc(rect, 0, 360, true, paint);
                paint.setShader(null);
                paint.setColor(0x22000000);
                canvas.drawCircle(cx, cy, r * 0.42f, paint);
                paint.setColor(MusicTokens.SURFACE_LOWEST);
                canvas.drawCircle(cx, cy, r * 0.08f, paint);
            }
            canvas.restore();
        }
    }

    /** 封面加载回调（flowing_light 取色用）。 */
    public interface OnCoverColor { void onColor(int color); }
}
