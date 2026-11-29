package com.fongmi.android.tv.music.play;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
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
    private TextView playGlyph;
    private TextView modeGlyph;
    private boolean playing;
    private boolean showingLyrics;
    private boolean dragging;
    private long dragPosition;

    public MusicPlayerView(Context context, Control control) {
        super(context);
        this.context = context;
        this.control = control;
        buildColumn();
    }

    public void setTrack(String title, String artist) {
        if (titleText != null) titleText.setText(title == null || title.isEmpty() ? "未知歌曲" : title);
        if (artistText != null) artistText.setText(artist == null || artist.isEmpty() ? "未知歌手" : artist);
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
        if (playGlyph != null) playGlyph.setText(isPlaying ? "❚❚" : "▶");
    }

    /** 设置歌词（播放页拉取后调用）。 */
    public void setLyric(com.fongmi.android.tv.music.model.LyricInfo lyric) {
        if (lyricsPanel != null) lyricsPanel.setLyric(lyric);
    }

    /** 切换封面/歌词视图。 */
    public void toggleLyrics() {
        showingLyrics = !showingLyrics;
        if (cover != null) cover.setVisibility(showingLyrics ? GONE : VISIBLE);
        if (lyricsPanel != null) lyricsPanel.setVisibility(showingLyrics ? VISIBLE : GONE);
    }

    /** 更新播放模式图标（顺序/随机/单曲循环）。 */
    public void setMode(MusicPlayer.Mode mode) {
        if (modeGlyph == null) return;
        switch (mode) {
            case SHUFFLE: modeGlyph.setText("⤨"); break;
            case REPEAT_ONE: modeGlyph.setText("↻1"); break;
            default: modeGlyph.setText("≣"); break;
        }
    }

    private void buildColumn() {
        setBackgroundColor(0xFF0C0C0E);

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
        TextView back = text("‹", 30, 0xFFF5F5F7);
        back.setPadding(dp(12), 0, dp(12), 0);
        back.setOnClickListener(v -> control.onBack());
        chrome.addView(back);
        titleText = text("", 17, 0xFFF5F5F7);
        titleText.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        chrome.addView(titleText, new LinearLayout.LayoutParams(0,
            LayoutParams.WRAP_CONTENT, 1f));
        // 定时关闭按钮（timer 胶囊）
        TextView timer = text("⏱", 22, 0xFFF5F5F7);
        timer.setPadding(dp(12), 0, dp(8), 0);
        timer.setOnClickListener(v -> control.onSleepTimer());
        chrome.addView(timer);
        // 封面操作菜单
        TextView menu = text("⋮", 24, 0xFFF5F5F7);
        menu.setPadding(dp(8), 0, dp(8), 0);
        menu.setOnClickListener(v -> control.onCoverMenu());
        chrome.addView(menu);
        column.addView(chrome);

        // 封面区（权重 1）—— 封面 + 歌词面板（点击封面切换）
        FrameLayout coverWrap = new FrameLayout(context);
        coverWrap.setLayoutParams(new LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, 0, 1f));
        cover = new CoverView(context);
        FrameLayout.LayoutParams coverLp = new FrameLayout.LayoutParams(dp(300), dp(300),
            Gravity.CENTER);
        coverWrap.addView(cover, coverLp);
        lyricsPanel = new LyricsPanel(context);
        lyricsPanel.setVisibility(GONE);
        coverWrap.addView(lyricsPanel, new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        cover.setOnClickListener(v -> toggleLyrics());
        column.addView(coverWrap);

        // 专辑名 + 歌手
        LinearLayout meta = new LinearLayout(context);
        meta.setOrientation(LinearLayout.VERTICAL);
        meta.setGravity(Gravity.CENTER);
        meta.setPadding(0, dp(16), 0, dp(10));
        artistText = text("", 15, 0xCCF5F5F7);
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
        positionText = text("0:00", 12, 0xFFAEAEB2);
        timeRow.addView(positionText);
        TextView spacer = new TextView(context);
        timeRow.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        durationText = text("0:00", 12, 0xFFAEAEB2);
        durationText.setGravity(Gravity.END);
        timeRow.addView(durationText);
        transport.addView(timeRow);

        LinearLayout controls = new LinearLayout(context);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(0, dp(10), 0, dp(10));
        modeGlyph = text("≣", 20, 0xFFF5F5F7);
        modeGlyph.setPadding(dp(10), 0, dp(10), 0);
        modeGlyph.setOnClickListener(v -> control.onMode());
        controls.addView(modeGlyph);        TextView prev = text("⏮", 30, 0xFFF5F5F7);
        prev.setPadding(dp(14), 0, dp(14), 0);
        prev.setOnClickListener(v -> control.onPrevious());
        controls.addView(prev);
        FrameLayout playWrap = new FrameLayout(context);
        playGlyph = text("▶", 52, 0xFFF5F5F7);
        playGlyph.setPadding(dp(24), 0, dp(24), 0);
        playWrap.addView(playGlyph);
        playWrap.setOnClickListener(v -> control.onTogglePlay());
        controls.addView(playWrap);
        TextView next = text("⏭", 30, 0xFFF5F5F7);
        next.setPadding(dp(14), 0, dp(14), 0);
        next.setOnClickListener(v -> control.onNext());
        controls.addView(next);
        TextView queue = text("☰", 20, 0xFFF5F5F7);
        queue.setPadding(dp(10), 0, dp(10), 0);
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

        CoverView(Context context) {
            super(context);
            Runnable tick = new Runnable() {
                @Override
                public void run() {
                    angle += 0.4f;
                    if (angle > 360) angle -= 360;
                    invalidate();
                    handler.postDelayed(this, 40);
                }
            };
            handler.postDelayed(tick, 40);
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
            paint.setShader(new LinearGradient(0, 0, w, h,
                0xFF3B4A63, 0xFFA8C7FF, Shader.TileMode.CLAMP));
            canvas.drawArc(rect, 0, 360, true, paint);
            // 中心唱片纹
            paint.setShader(null);
            paint.setColor(0x22000000);
            canvas.drawCircle(cx, cy, r * 0.42f, paint);
            paint.setColor(0xFF0C0C0E);
            canvas.drawCircle(cx, cy, r * 0.08f, paint);
            canvas.restore();
        }
    }
}
