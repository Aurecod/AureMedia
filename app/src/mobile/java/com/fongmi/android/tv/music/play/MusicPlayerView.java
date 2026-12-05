package com.fongmi.android.tv.music.play;

import android.content.Context;
import androidx.annotation.NonNull;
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
import android.view.ViewGroup;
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
    /** ★ 封面下专辑名（对齐栖弦 _AlbumMetadata，15sp w500 muted78%）。 */
    private TextView albumText;
    /** ★ 顶部栏歌手副题（对齐栖弦 top_chrome_row.dart:70-80，13sp w400 muted78%）。 */
    private TextView chromeArtist;
    private TextView positionText;
    private TextView durationText;
    private SeekBar seekBar;
    private CoverView cover;
    private LyricsPanel lyricsPanel;
    private ImageView playIcon;
    private ImageView modeIcon;
    private TextView chromeTitle;
    private MiniLyricsView miniLyrics;
    private android.graphics.drawable.GradientDrawable badgeBg;
    private View metaRow;
    private View transportRow;
    private View chromeRow;
    private FrameLayout coverWrap;
    /** ★ 封面/歌词分页（对齐栖弦 PageView）。 */
    private androidx.viewpager2.widget.ViewPager2 pager;
    /** ★ 空播放态（对齐栖弦 _EmptyPlayer）。 */
    private LinearLayout emptyHost;
    /** 竖屏内容列（空播放态时隐藏）。 */
    private LinearLayout column;
    private boolean playing;
    private boolean showingLyrics;
    private boolean dragging;
    private long dragPosition;
    /** ★ 动态前景色（对齐栖弦 PlayerControlColor：从封面取色 HSL，浅色 lightness 0.23）。 */
    private int inkColor = MusicTokens.playerInk();
    private final java.util.List<android.widget.TextView> inkTexts = new java.util.ArrayList<>();
    private final java.util.List<ImageView> inkIcons = new java.util.ArrayList<>();

    public MusicPlayerView(Context context, Control control) {
        super(context);
        this.context = context;
        this.control = control;
        // ★ 宽屏（sw600dp / 横屏）或车机模式 → 左右分栏（对齐栖弦 CarDisplayLayout.wideOf）
        boolean carPad = com.fongmi.android.tv.music.store.MusicSettings.get(context).carPadMode()
            || getResources().getDisplayMetrics().widthPixels
                > getResources().getDisplayMetrics().density * 600;
        if (carPad) buildCarRow(); else buildColumn();
    }

    public void setTrack(String title, String artist) {
        setTrack(null, title, artist);
    }

    public void setTrack(String coverUrl, String title, String artist) {
        setTrack(coverUrl, title, artist, null);
    }

    /** ★ album 非空时写入封面下专辑名（对齐栖弦 _AlbumMetadata「未知专辑」兜底）。 */
    public void setTrack(String coverUrl, String title, String artist, String album) {
        if (titleText != null) titleText.setText(title == null || title.isEmpty() ? "未知歌曲" : title);
        if (chromeTitle != null) chromeTitle.setText(title == null || title.isEmpty() ? "未知歌曲" : title);
        if (chromeArtist != null) chromeArtist.setText(artist == null || artist.isEmpty() ? "未知歌手" : artist);
        if (albumText != null) albumText.setText(
            album == null || album.trim().isEmpty() ? "未知专辑" : album.trim());
        // ★ 换曲动画（对齐栖弦 TrackChangeSwitcher：500ms Cubic(0.4,0,0.2,1)）
        animateTrackChange();
        if (cover != null) {
            cover.setCoverUrl(coverUrl);
        // ★ 背景对齐栖弦 ImmersiveBackground：始终从封面取主色做柔和渐变（非纯色）
        cover.onCoverLoaded = color -> {
            post(() -> applyFlowingBackground(color));
        };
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
        // ★ 动态前景色（对齐栖弦 PlayerControlColor：封面 HSL 取色，saturation 0.35-0.75，lightness 0.23）
        float[] hsl = rgbToHsl(r, g, b);
        if (hsl[1] > 0.22f) {
            float sat = Math.max(0.35f, Math.min(0.75f, hsl[1]));
            int fg = hslToRgb(hsl[0], sat, 0.23f);
            inkColor = 0xFF000000 | fg;
            for (android.widget.TextView t : inkTexts) {
                if (t != positionText && t != durationText) t.setTextColor(inkColor);
            }
            for (ImageView iv : inkIcons) iv.setColorFilter(inkColor);
            // ★ 歌词页去掉背景色块后，歌词直接浮在流光背景上：
            //   按背景亮度选深/浅墨色，保证对比度（不再依赖 playerSurface 底板）
            if (lyricsPanel != null) {
                double lum = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0;
                lyricsPanel.setInkColor(lum < 0.55 ? 0xFFF5F5F7 : 0xFF07111E);
            }
            if (miniLyrics != null) miniLyrics.setInkColor(inkColor);
            if (badgeBg != null) badgeBg.setColor(inkColor);
            if (seekBar != null) applyProgressInk(inkColor);
        }
    }

    /** RGB(0-255) → HSL [h(0-1), s(0-1), l(0-1)]。 */
    private float[] rgbToHsl(int r, int g, int b) {
        float rf = r / 255f, gf = g / 255f, bf = b / 255f;
        float max = Math.max(rf, Math.max(gf, bf)), min = Math.min(rf, Math.min(gf, bf));
        float l = (max + min) / 2f;
        float h, s;
        if (max == min) { h = 0; s = 0; }
        else {
            float d = max - min;
            s = l > 0.5f ? d / (2f - max - min) : d / (max + min);
            if (max == rf) h = (gf - bf) / d + (gf < bf ? 6f : 0f);
            else if (max == gf) h = (bf - rf) / d + 2f;
            else h = (rf - gf) / d + 4f;
            h /= 6f;
        }
        return new float[]{h, s, l};
    }

    /** HSL(0-1) → RGB 0xRRGGBB。 */
    private int hslToRgb(float h, float s, float l) {
        float q = l < 0.5f ? l * (1 + s) : l + s - l * s;
        float p = 2 * l - q;
        float r = hueToRgb(p, q, h + 1f / 3f);
        float g = hueToRgb(p, q, h);
        float b = hueToRgb(p, q, h - 1f / 3f);
        return ((int)(r * 255) << 16) | ((int)(g * 255) << 8) | (int)(b * 255);
    }

    private float hueToRgb(float p, float q, float t) {
        if (t < 0) t += 1f;
        if (t > 1) t -= 1f;
        if (t < 1f / 6f) return p + (q - p) * 6f * t;
        if (t < 1f / 2f) return q;
        if (t < 2f / 3f) return p + (q - p) * (2f / 3f - t) * 6f;
        return p;
    }

    public void setProgress(long positionMs, long durationMs) {
        if (lyricsPanel != null) lyricsPanel.update(positionMs);
        if (miniLyrics != null) miniLyrics.update(positionMs);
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
        if (miniLyrics != null) miniLyrics.setLyric(lyric);
    }

    /** 歌词获取失败原因（空态展示，便于定位；无歌词时传 null 清除）。 */
    public void setLyricError(String message) {
        if (lyricsPanel != null) lyricsPanel.setLyricError(message);
        if (miniLyrics != null) miniLyrics.setLyricError(message);
    }

    /** ★ 歌词加载中态（对齐栖弦「歌词加载中」+ graphic_eq）。 */
    public void setLyricLoading(boolean loading) {
        if (lyricsPanel != null) lyricsPanel.setLoading(loading);
    }

    /** ★ 分页行（封面页/歌词页容器）。 */
    private static final class PagerVH extends androidx.recyclerview.widget.RecyclerView.ViewHolder {
        PagerVH(View v) { super(v); }
    }

    /** ★ 封面页/歌词页两页适配器（对齐栖弦 PageView）。 */
    private final class PagerAdapter extends androidx.recyclerview.widget.RecyclerView.Adapter<PagerVH> {
        @Override public int getItemCount() { return 2; }

        @Override
        public void onBindViewHolder(PagerVH h, int position) { }

        @NonNull
        @Override
        public PagerVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            FrameLayout page = new FrameLayout(parent.getContext());
            // ★ ViewPager2 强制要求页面 fill：不设 MATCH_PARENT 会抛
            //   IllegalStateException: Pages must fill the whole ViewPager2
            page.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            if (viewType == 0) {
                page.addView(cover, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            } else {
                page.addView(lyricsPanel, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            }
            return new PagerVH(page);
        }

        @Override
        public int getItemViewType(int position) { return position; }


    }

    /** ★ 下拉关闭（仅竖向；横向翻页由 ViewPager2 处理）。 */
    private void attachPullToDismiss(View v) {
        final float slop = android.view.ViewConfiguration.get(context).getScaledTouchSlop();
        final float[] downY = {0f};
        final boolean[] pulling = {false};
        v.setOnTouchListener((view, ev) -> {
            switch (ev.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    downY[0] = ev.getY();
                    pulling[0] = false;
                    return false;
                case android.view.MotionEvent.ACTION_MOVE:
                    float dy = ev.getY() - downY[0];
                    if (!pulling[0] && dy > slop) pulling[0] = true;
                    if (pulling[0]) {
                        float max = getHeight() * 0.5f;
                        float d = Math.min(dy, max);
                        setTranslationY(d * 0.92f);
                        setAlpha(1f - 0.35f * (d / max));
                        return true;
                    }
                    return false;
                case android.view.MotionEvent.ACTION_UP:
                    if (pulling[0]) {
                        float dy2 = ev.getY() - downY[0];
                        float threshold = Math.max(dp(120), getHeight() * 0.22f);
                        pulling[0] = false;
                        if (dy2 > threshold) {
                            animate().translationY(getHeight()).alpha(0f)
                                .setDuration(220)
                                .setInterpolator(new android.view.animation.PathInterpolator(0.3f, 0f, 0.8f, 0.15f))
                                .withEndAction(() -> { if (control != null) control.onBack(); })
                                .start();
                        } else {
                            animate().translationY(0f).alpha(1f).setDuration(300)
                                .setInterpolator(new android.view.animation.PathInterpolator(0.05f, 0.7f, 0.1f, 1f))
                                .start();
                        }
                        return true;
                    }
                    return false;
            }
            return false;
        });
    }

    /** ★ 顶部栏歌名/歌手换曲动画（对齐栖弦 TrackChangeSwitcher）。 */
    private void animateTrackChange() {
        android.view.animation.PathInterpolator curve =
            new android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f);
        if (chromeTitle != null) {
            chromeTitle.setAlpha(0f);
            chromeTitle.setTranslationX(dp(10));
            chromeTitle.animate().alpha(1f).translationX(0f)
                .setDuration(500).setInterpolator(curve).start();
        }
        if (chromeArtist != null) {
            chromeArtist.setAlpha(0f);
            chromeArtist.setTranslationX(dp(10));
            chromeArtist.animate().alpha(1f).translationX(0f)
                .setDuration(500).setInterpolator(curve).start();
        }
    }

    /** ★ 迷你歌词显隐（对齐栖弦 showMiniLyrics，封面页三行歌词）。 */
    public void setMiniLyricsEnabled(boolean enabled) {
        if (miniLyrics != null) {
            miniLyrics.setVisibility(enabled && !showingLyrics ? VISIBLE : GONE);
        }
    }

    private boolean miniLyricsEnabled() {
        return com.fongmi.android.tv.music.store.MusicSettings.get(context).miniLyrics();
    }

    /** 切换封面/歌词视图。 */
    public void toggleLyrics() {
        showLyrics(!showingLyrics);
    }

    /** ★ 歌词页显隐（对齐栖弦紧凑布局 PageView：封面页 ⇄ 歌词页）。
     *  切到歌词页时隐藏封面下三行迷你歌词/歌名/进度控制，让歌词面板覆盖整个下方。
     *  背景保持透明（沿用页面流光背景），不再铺 playerSurface 色块（用户反馈"背景框好丑"）。 */
    private void showLyrics(boolean show) {
        if (pager != null) {
            // ★ 真 PageView 翻页（跟手 + 500ms emphasized）
            pager.setCurrentItem(show ? 1 : 0, true);
            showingLyrics = show;
            applyLyricsChrome(show, false);
            return;
        }
        showingLyrics = show;
        if (cover != null) cover.setVisibility(show ? GONE : VISIBLE);
        if (lyricsPanel != null) lyricsPanel.setVisibility(show ? VISIBLE : GONE);
        applyLyricsChrome(show, true);
    }

    /** ★ 歌词页显隐的附带效果（背景透明、迷你歌词/歌名/进度隐藏、切换动效）。 */
    private void applyLyricsChrome(boolean show, boolean animate) {
        if (coverWrap != null) coverWrap.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        if (chromeRow != null) chromeRow.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        if (miniLyrics != null) miniLyrics.setVisibility(
            show || !miniLyricsEnabled() ? GONE : VISIBLE);
        if (metaRow != null) metaRow.setVisibility(show ? GONE : VISIBLE);
        if (transportRow != null) transportRow.setVisibility(show ? GONE : VISIBLE);
        if (!animate) return;
        android.view.animation.PathInterpolator curve =
            new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f);
        if (cover != null && !show) {
            cover.setAlpha(0f);
            cover.setTranslationX(-dp(24));
            cover.animate().alpha(1f).translationX(0f)
                .setDuration(500).setInterpolator(curve).start();
        }
        if (lyricsPanel != null && show) {
            lyricsPanel.setAlpha(0f);
            lyricsPanel.setTranslationX(dp(24));
            lyricsPanel.animate().alpha(1f).translationX(0f)
                .setDuration(500).setInterpolator(curve).start();
        }
    }

    /** ★ 封面手势：横滑切封面/歌词页，下滑下拉关闭，轻点→封面操作菜单
     *  （对齐栖弦 PlayerPullHandle + PageView）。 */
    private void attachCoverSwipe(View v) {
        final float slop = android.view.ViewConfiguration.get(context).getScaledTouchSlop();
        final float[] downX = {0f};
        final float[] downY = {0f};
        final int[] axis = {0}; // 0 未定 / 1 横 / 2 竖
        v.setOnTouchListener((view, ev) -> {
            switch (ev.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    downX[0] = ev.getX();
                    downY[0] = ev.getY();
                    axis[0] = 0;
                    if (view.getParent() != null) view.getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case android.view.MotionEvent.ACTION_MOVE:
                    float dx = ev.getX() - downX[0];
                    float dy = ev.getY() - downY[0];
                    if (axis[0] == 0 && (Math.abs(dx) > slop || Math.abs(dy) > slop)) {
                        axis[0] = Math.abs(dx) > Math.abs(dy) ? 1 : 2;
                    }
                    // ★ 下拉关闭：整页跟手位移 + 轻微缩放（栖弦 pull 跟手）
                    if (axis[0] == 2 && dy > 0) {
                        float max = getHeight() * 0.5f;
                        float d = Math.min(dy, max);
                        setTranslationY(d * 0.92f);
                        float scale = 1f - 0.06f * (d / max);
                        setScaleX(scale);
                        setScaleY(scale);
                        setAlpha(1f - 0.35f * (d / max));
                    }
                    return true;
                case android.view.MotionEvent.ACTION_UP:
                    if (view.getParent() != null) view.getParent().requestDisallowInterceptTouchEvent(false);
                    float dxu = ev.getX() - downX[0];
                    float dyu = ev.getY() - downY[0];
                    if (axis[0] == 2) {
                        // ★ 过阈值松手 → 滑出关闭；未过 → 弹回（栖弦 _commitPull / 中途松手回原位）
                        float threshold = Math.max(dp(120), getHeight() * 0.22f);
                        if (dyu > threshold) {
                            animate().translationY(getHeight())
                                .alpha(0f).setDuration(220)
                                .setInterpolator(new android.view.animation.PathInterpolator(0.3f, 0f, 0.8f, 0.15f))
                                .withEndAction(() -> { if (control != null) control.onBack(); })
                                .start();
                        } else {
                            animate().translationY(0f).alpha(1f).scaleX(1f).scaleY(1f)
                                .setDuration(300)
                                .setInterpolator(new android.view.animation.PathInterpolator(0.05f, 0.7f, 0.1f, 1f))
                                .start();
                        }
                    } else if (axis[0] == 1 && Math.abs(dxu) > slop * 2f) {
                        showLyrics(dxu < 0); // 左滑→歌词
                    } else if (axis[0] == 0) {
                        control.onCoverMenu();
                    }
                    axis[0] = 0;
                    return true;
            }
            return false;
        });
    }

    /** 更新播放模式图标（顺序/随机/单曲循环，对齐栖弦：顺序=列表图标 format_list_numbered）。 */
    public void setMode(MusicPlayer.Mode mode) {
        if (modeIcon == null) return;
        switch (mode) {
            case SHUFFLE: modeIcon.setImageResource(com.fongmi.android.tv.R.drawable.ic_audio_shuffle); break;
            case REPEAT_ONE: modeIcon.setImageResource(com.fongmi.android.tv.R.drawable.ic_audio_repeat_one); break;
            default: modeIcon.setImageResource(com.fongmi.android.tv.R.drawable.ic_audio_list); break;
        }
    }

    /** 车机/平板横向分栏布局（car_pad_mode）。左：封面+曲目信息；右：歌词+控制。 */
    /** ★ 车机界面大小（car_display_size）：0.85 紧凑 / 1.0 标准 / 1.25 更大。 */
    /** ★ 进度条动态着色（对齐栖弦 activeTrack=ink / inactiveTrack=ink 22%）。 */
    private void applyProgressInk(int ink) {
        int inactive = (ink & 0x00FFFFFF) | 0x38000000;
        android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{
            bgTrack(inactive), bgTrack(ink)
        });
        ld.setId(0, android.R.id.background);
        ld.setId(1, android.R.id.progress);
        seekBar.setProgressDrawable(ld);
    }

    private android.graphics.drawable.Drawable bgTrack(int color) {
        android.graphics.drawable.GradientDrawable sh = new android.graphics.drawable.GradientDrawable();
        sh.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        sh.setCornerRadius(dp(2));
        sh.setColor(color);
        // ★ gravity 必须 START（从左到右），orientation 才是 HORIZONTAL；传 HORIZONTAL 会从中间往两边
        return new android.graphics.drawable.ClipDrawable(sh,
            android.view.Gravity.START,
            android.graphics.drawable.ClipDrawable.HORIZONTAL);
    }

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

        pager = null; // ★ 车机/宽屏用左右分栏，不走 pager
        LinearLayout chrome = new LinearLayout(context);
        chrome.setOrientation(LinearLayout.HORIZONTAL);
        chrome.setGravity(Gravity.CENTER_VERTICAL);
        // ★ 避状态栏
        chrome.setPadding(0, statusBarHeight(), 0, 0);
        ImageView back = icon(com.fongmi.android.tv.R.drawable.ic_audio_close, MusicTokens.playerInk(), 30);
        back.setOnClickListener(v -> control.onBack());
        chrome.addView(back);
        // ★ 车机顶部栏同样歌名 + 歌手副题（对齐栖弦 wide 模式 top_chrome_row）
        LinearLayout carTitles = new LinearLayout(context);
        carTitles.setOrientation(LinearLayout.VERTICAL);
        titleText = text("", 20, MusicTokens.playerInk());
        titleText.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        titleText.setSingleLine(true);
        titleText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        carTitles.addView(titleText, new LinearLayout.LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        chromeArtist = text("", 13,
            MusicTokens.withAlpha(MusicTokens.playerMuted(), 0.78f));
        chromeArtist.setSingleLine(true);
        chromeArtist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        carTitles.addView(chromeArtist, new LinearLayout.LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        chrome.addView(carTitles, new LinearLayout.LayoutParams(0,
            LayoutParams.WRAP_CONTENT, 1f));
        left.addView(chrome);

        coverWrap = new FrameLayout(context);
        coverWrap.setLayoutParams(new LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, 0, 1f));
        cover = new CoverView(context);
        // ★ 共享元素转场名（对齐栖弦 artworkFlight）
        cover.setTransitionName("player_cover");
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

        // ★ 车机布局封面下也放专辑名（对齐栖弦 wide 模式 _AlbumMetadata）
        albumText = text("", 15, MusicTokens.withAlpha(MusicTokens.playerMuted(), 0.78f));
        albumText.setGravity(Gravity.CENTER);
        albumText.setSingleLine(true);
        albumText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        albumText.setPadding(0, dp(14), 0, dp(6));
        left.addView(albumText);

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
        // ★ 进度条对齐栖弦：4dp 轨道 + 无 thumb 圆点（纯进度段显示）
        seekBar.setProgressDrawable(ResUtil.getDrawable(com.fongmi.android.tv.R.drawable.music_progress_track));
        seekBar.setThumb(null);
        seekBar.setPadding(0, dp(6), 0, dp(6));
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
        positionText = text("0:00", 13, MusicTokens.playerMuted());
        durationText = text("0:00", 13, MusicTokens.playerMuted());
        durationText.setGravity(Gravity.RIGHT);
        times.addView(positionText, new LinearLayout.LayoutParams(0,
            LayoutParams.WRAP_CONTENT, 1f));
        times.addView(durationText);
        transport.addView(times);

        LinearLayout controls = new LinearLayout(context);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(0, dp(10), 0, dp(4));
        // ★ 角标溢出到控件区之外时不被裁剪
        controls.setClipChildren(false);
        // ★ 按钮改用矢量图标（对齐栖弦 Material 图标，替代 Unicode 字形）
        modeIcon = icon(com.fongmi.android.tv.R.drawable.ic_audio_list, MusicTokens.playerInk(), 25);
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
        controls.addView(queueWithBadge(queue));
        // ★ 宽屏：transport/controls 移到左列（封面下方），对齐栖弦 AlbumPage+TransportBar
        left.addView(transport);
        left.addView(controls);
    }

    private void buildColumn() {
        setBackgroundColor(MusicTokens.playerSurface());

        column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(8), dp(8), dp(8), dp(14));
        addView(column, new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        // TopChromeRow：返回 + 标题 + 菜单
        LinearLayout chrome = new LinearLayout(context);
        chrome.setOrientation(LinearLayout.HORIZONTAL);
        chrome.setGravity(Gravity.CENTER_VERTICAL);
        // ★ 避状态栏（BaseActivity 用 EdgeToEdge，内容画在状态栏下）
        chrome.setPadding(dp(4), statusBarHeight() + dp(12), dp(4), dp(4));
        // ★ 栖弦紧凑顶部栏（top_chrome_row.dart:32-90）：左侧歌名 18sp w500 + 歌手 13sp w400 muted78%
        //   两行，右侧 2 个圆形浅底按钮（睡眠/更多），无返回箭头。
        LinearLayout chromeTitles = new LinearLayout(context);
        chromeTitles.setOrientation(LinearLayout.VERTICAL);
        chromeTitle = text("", 18, MusicTokens.playerInk());
        chromeTitle.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        chromeTitle.setSingleLine(true);
        chromeTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        chromeTitle.setLineSpacing(0f, 1.05f);
        chromeTitles.addView(chromeTitle, new LinearLayout.LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        chromeArtist = text("", 13,
            MusicTokens.withAlpha(MusicTokens.playerMuted(), 0.78f));
        chromeArtist.setTypeface(android.graphics.Typeface.create("sans-serif",
            android.graphics.Typeface.NORMAL));
        chromeArtist.setSingleLine(true);
        chromeArtist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        chromeArtist.setLineSpacing(0f, 1.05f);
        chromeTitles.addView(chromeArtist, new LinearLayout.LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        chrome.addView(chromeTitles, new LinearLayout.LayoutParams(0,
            LayoutParams.WRAP_CONTENT, 1f));
        // 定时关闭按钮（圆形浅底）
        ImageView timer = roundIcon(com.fongmi.android.tv.R.drawable.ic_audio_timer, 22);
        timer.setOnClickListener(v -> control.onSleepTimer());
        chrome.addView(timer);
        // 封面操作菜单（圆形浅底）
        ImageView menu = roundIcon(com.fongmi.android.tv.R.drawable.ic_audio_more, 24);
        menu.setOnClickListener(v -> control.onCoverMenu());
        chrome.addView(menu);
        chromeRow = chrome;
        // ★ 顶部栏也挂下拉关闭（对齐栖弦 PlayerPullHandle 包裹 chrome）
        attachCoverSwipe(chrome);
        column.addView(chrome);

        // ★ 封面区（权重 1）= ViewPager2 两页（对齐栖弦 PageView：封面页 ⇄ 歌词页，可跟手翻页）
        coverWrap = new FrameLayout(context);
        coverWrap.setLayoutParams(new LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, 0, 1f));
        cover = new CoverView(context);
        cover.setTransitionName("player_cover");
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        int compactCover = Math.min(
            Math.round(dm.widthPixels * 0.86f), Math.round(dm.heightPixels * 0.62f));
        compactCover = Math.max(160, Math.min(compactCover, Math.round(dp(360) * 1.12f)));
        // ★ cover 由 PagerAdapter 挂到封面页（不能先挂 coverWrap，否则
        //   addView 会抛 IllegalStateException: already has a parent）
        cover.setLayoutParams(new FrameLayout.LayoutParams(compactCover, compactCover,
            Gravity.CENTER));
        // ★ 点旋转封面弹「歌曲选项」（对齐栖弦 album_cluster GestureDetector onTap →
        //   showPlayerCoverActionsSheet）。build-92 前主布局封面没绑点击，只能从顶部菜单弹。
        cover.setOnClickListener(v -> control.onCoverMenu());

        lyricsPanel = new LyricsPanel(context);
        lyricsPanel.setOnSeek(pos -> control.onSeek(pos));

        pager = new androidx.viewpager2.widget.ViewPager2(context);
        pager.setId(View.generateViewId());
        pager.setOrientation(androidx.viewpager2.widget.ViewPager2.ORIENTATION_HORIZONTAL);
        pager.setAdapter(new PagerAdapter());
        // 翻页时同步显隐（歌词页隐藏迷你歌词/歌名/进度）
        pager.registerOnPageChangeCallback(new androidx.viewpager2.widget.ViewPager2.OnPageChangeCallback() {
            @Override public void onPageSelected(int position) {
                showingLyrics = position == 1;
                applyLyricsChrome(showingLyrics, false);
            }
        });
        // 下拉关闭手势挂 pager（横向翻页交给 ViewPager2）
        attachPullToDismiss(pager);
        LinearLayout.LayoutParams pagerLp = new LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, 0, 1f);
        column.addView(pager, pagerLp);

        // ★ 封面下只有专辑名（对齐栖弦 album_cluster.dart:217-241 _AlbumMetadata）：
        //   歌名/歌手已移到顶部栏（见 chromeTitles），此处不再重复。
        LinearLayout meta = new LinearLayout(context);
        meta.setOrientation(LinearLayout.VERTICAL);
        meta.setGravity(Gravity.CENTER);
        meta.setPadding(0, dp(2), 0, dp(2));
        albumText = text("", 15, MusicTokens.withAlpha(MusicTokens.playerMuted(), 0.78f));
        albumText.setGravity(Gravity.CENTER);
        albumText.setSingleLine(true);
        albumText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        albumText.setLineSpacing(0f, 1.15f);
        meta.addView(albumText);
        metaRow = meta;
        // ★ 内容上移贴住封面（对齐栖弦 _compactAlbumContentLift=36dp 的意图）：
        //   封面 CENTER 在 coverWrap（权重1）内，meta 用负 topMargin 贴近封面底部，消除空隙
        column.addView(meta, new LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) meta.getLayoutParams()).topMargin = -dp(6);

        // ★ 迷你歌词（对齐栖弦 MiniLyricsPanel：封面下 3 行，点击打开全屏歌词页）
        miniLyrics = new MiniLyricsView(context);
        miniLyrics.setInkColor(MusicTokens.playerInk());
        miniLyrics.setOnClickListener(v -> {
            // ★ 走 showLyrics(true)：进入歌词页时隐藏迷你歌词/歌名/进度控制（用户反馈"歌词页不应再有迷你歌词"）
            showLyrics(true);
        });
        column.addView(miniLyrics, new LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, dp(84)));

        // TransportBar：进度 + 时间 + 控制行
        LinearLayout transport = new LinearLayout(context);
        transport.setOrientation(LinearLayout.VERTICAL);
        transport.setPadding(dp(16), 0, dp(16), 0);

        seekBar = new SeekBar(context);
        seekBar.setMax(1000);
        // ★ 进度条对齐栖弦：4dp 轨道 + 无 thumb 圆点
        seekBar.setProgressDrawable(ResUtil.getDrawable(com.fongmi.android.tv.R.drawable.music_progress_track));
        seekBar.setThumb(null);
        seekBar.setPadding(dp(0), dp(6), dp(0), dp(6));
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
        positionText = text("0:00", 13, MusicTokens.playerMuted());
        timeRow.addView(positionText);
        TextView spacer = new TextView(context);
        timeRow.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        durationText = text("0:00", 13, MusicTokens.playerMuted());
        durationText.setGravity(Gravity.END);
        timeRow.addView(durationText);
        transport.addView(timeRow);

        LinearLayout controls = new LinearLayout(context);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(0, dp(10), 0, dp(10));
        // ★ 角标溢出到控件区之外时不被裁剪（queueWithBadge 角标在图标右上角外侧）
        controls.setClipChildren(false);
        // ★ 按钮改用矢量图标（对齐栖弦 Material 图标，替代 Unicode 字形）
        modeIcon = icon(com.fongmi.android.tv.R.drawable.ic_audio_list, MusicTokens.playerInk(), 25);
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
        controls.addView(queueWithBadge(queue));
        transport.addView(controls);

        transportRow = transport;
        column.addView(transport);

        // ★ 空播放态：没有正在播放的歌曲（对齐栖弦 _EmptyPlayer）
        emptyHost = new LinearLayout(context);
        emptyHost.setOrientation(LinearLayout.VERTICAL);
        emptyHost.setGravity(Gravity.CENTER);
        emptyHost.setPadding(dp(28), dp(28), dp(28), dp(28));
        emptyHost.setVisibility(GONE);
        ImageView note = new ImageView(context);
        note.setImageResource(com.fongmi.android.tv.R.drawable.ic_audio_note);
        note.setColorFilter(MusicTokens.ON_SURFACE_VARIANT);
        emptyHost.addView(note, new LinearLayout.LayoutParams(dp(56), dp(56)));
        TextView emptyText = new TextView(context);
        emptyText.setText("没有正在播放的歌曲哦");
        emptyText.setTextSize(18);
        emptyText.setTextColor(MusicTokens.ON_SURFACE);
        emptyText.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        emptyText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams etlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        etlp.topMargin = dp(14);
        emptyHost.addView(emptyText, etlp);
        addView(emptyHost, new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    /** ★ 空播放态显隐（无当前曲目时调用）。 */
    public void showEmptyState(boolean empty) {
        if (emptyHost != null) emptyHost.setVisibility(empty ? VISIBLE : GONE);
        if (column != null) column.setVisibility(empty ? GONE : VISIBLE);
    }

    /** ★ 圆形浅底图标按钮（对齐栖弦顶部栏：半透明白底圆形 + 前景色图标）。 */
    private ImageView roundIcon(int res, int sizeDp) {
        ImageView iv = new ImageView(context);
        iv.setImageResource(res);
        iv.setColorFilter(MusicTokens.playerInk());
        iv.setScaleType(ImageView.ScaleType.CENTER);
        int s = dp(40);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        bg.setColor(0x66FFFFFF);
        iv.setBackground(bg);
        iv.setPadding(dp(9), dp(9), dp(9), dp(9));
        iv.setLayoutParams(new android.widget.LinearLayout.LayoutParams(s, s));
        inkIcons.add(iv);
        return iv;
    }

    /** ★ 播放列表按钮 + 数量角标（对齐栖弦 queueCount：白色数字在深色圆底右上角）。 */
    private android.widget.FrameLayout queueWithBadge(ImageView queue) {
        android.widget.FrameLayout wrap = new android.widget.FrameLayout(context);
        // ★ 角标溢出到图标右上角外侧，不裁剪（clipChildren=false）
        wrap.setClipChildren(false);
        wrap.addView(queue);
        TextView badge = new TextView(context);
        int qs = queueCount();
        badge.setText(qs > 0 ? String.valueOf(qs) : "");
        badge.setTextSize(9);
        badge.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.BOLD));
        badge.setTextColor(MusicTokens.playerSurface());
        badge.setGravity(Gravity.CENTER);
        badge.setIncludeFontPadding(false);
        badge.setVisibility(qs > 0 ? VISIBLE : INVISIBLE);
        // ★ 胶囊形角标：宽度随数字自适应，两位/三位数也能完整显示（用户反馈"数字显示不全"）
        badge.setMinWidth(dp(16));
        badge.setMinHeight(dp(14));
        badge.setPadding(dp(5), 0, dp(5), 0);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(7));
        bg.setColor(inkColor);
        // ★ 背景色描边：与同色图标挖空分隔，数字清晰可辨（dp() 只收 int，故用 1dp）
        bg.setStroke(dp(1), MusicTokens.playerSurface());
        badge.setBackground(bg);
        badgeBg = bg;
        android.widget.FrameLayout.LayoutParams blp = new android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.WRAP_CONTENT, dp(14));
        blp.gravity = Gravity.TOP | Gravity.END;
        // ★ 角标压在图标右上角外侧（负 margin 溢出），不再与图标糊在一起
        blp.topMargin = -dp(5);
        blp.rightMargin = -dp(4);
        wrap.addView(badge, blp);
        return wrap;
    }

    private int queueCount() {
        try {
            return com.fongmi.android.tv.music.play.MusicPlayer.get().getQueue().size();
        } catch (Throwable e) { return 0; }
    }

    private TextView text(String str, float sp, int color) {
        TextView tv = new TextView(context);
        tv.setText(str);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        inkTexts.add(tv);
        return tv;
    }

    /** ★ 矢量图标按钮（对齐栖弦 Material 图标，替代 Unicode 字形）。 */
    private ImageView icon(int res, int color, int sizeDp) {
        ImageView iv = new ImageView(context);
        iv.setImageResource(res);
        iv.setColorFilter(color);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setAdjustViewBounds(true);
        inkIcons.add(iv);
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
            dp(sizeDp), dp(sizeDp));
        iv.setLayoutParams(lp);
        return iv;
    }

    private int dp(int v) {
        return ResUtil.dp2px(v);
    }

    /** ★ 状态栏高度（BaseActivity 用 EdgeToEdge，内容画在状态栏下需手动避让）。 */
    private int statusBarHeight() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : 0;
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
        /** ★ 封面是否正在加载（对齐栖弦 _LoadingAlbumArtwork）。 */
        private boolean loading = false;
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
            loading = true;
            invalidate();
            try {
                com.fongmi.android.tv.utils.ImgUtil.load(url, new com.fongmi.android.tv.impl.CustomTarget<android.graphics.Bitmap>() {
                    @Override public void onResourceReady(android.graphics.Bitmap resource,
                                                          com.bumptech.glide.request.transition.Transition<? super android.graphics.Bitmap> transition) {
                        coverBitmap = resource;
                        dominantColor = dominant(resource);
                        loading = false;
                        invalidate();
                        if (onCoverLoaded != null) onCoverLoaded.onColor(dominantColor);
                    }
                    @Override public void onLoadFailed(android.graphics.drawable.Drawable errorDrawable) {
                        loading = false;
                        invalidate();
                    }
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
            // ★ 封面阴影（对齐栖弦 boxShadow black16% blur28 offset(0,18)）
            paint.setShadowLayer(dp(28), 0, dp(18), 0x29000000);
            canvas.save();
            canvas.rotate(angle, cx, cy);
            rect.set(cx - r, cy - r, cx + r, cy + r);
            if (loading && coverBitmap == null) {
                // ★ 加载占位：白 22% 圆 + 转圈（对齐栖弦 _LoadingAlbumArtwork）
                paint.clearShadowLayer();
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0x38FFFFFF);
                canvas.drawCircle(cx, cy, r, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(3));
                paint.setColor(inkColor);
                canvas.drawArc(rect, angle % 360f, 120f, false, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setStrokeWidth(0);
                return;
            }
            if (coverBitmap != null) {
                // ★ 封面显示全（用户反馈"图片没显示不全"）：BitmapShader 默认按原始尺寸映射，
                //   只显示左上角。用 Matrix 把 bitmap 缩放到圆形直径 2r 并居中。
                android.graphics.BitmapShader shader = new android.graphics.BitmapShader(
                    coverBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                float bw = coverBitmap.getWidth(), bh = coverBitmap.getHeight();
                float scale = (2f * r) / Math.max(bw, bh);
                android.graphics.Matrix mx = new android.graphics.Matrix();
                mx.setScale(scale, scale);
                mx.postTranslate(cx - bw * scale / 2f, cy - bh * scale / 2f);
                shader.setLocalMatrix(mx);
                paint.setShader(shader);
                canvas.drawCircle(cx, cy, r, paint);
                paint.setShader(null);
                paint.setColor(0x22000000);
                canvas.drawCircle(cx, cy, r * 0.42f, paint);
                paint.setColor(MusicTokens.SURFACE_LOWEST);
                canvas.drawCircle(cx, cy, r * 0.08f, paint);
                paint.clearShadowLayer();
            } else {
                // ★ 无封面兜底：白 34% 圆 + album 图标（对齐栖弦 placeholder）
                paint.clearShadowLayer();
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0x57FFFFFF);
                canvas.drawCircle(cx, cy, r, paint);
                paint.setColor(MusicTokens.playerMuted());
                float note = r * 0.5f;
                android.graphics.RectF nr = new android.graphics.RectF(
                    cx - note, cy - note, cx + note, cy + note);
                canvas.drawOval(nr, paint);
                paint.setColor(0x38FFFFFF);
                canvas.drawOval(new android.graphics.RectF(
                    cx - note * 0.55f, cy - note * 0.55f,
                    cx + note * 0.55f, cy + note * 0.55f), paint);
                paint.setColor(MusicTokens.SURFACE_LOWEST);
                canvas.drawCircle(cx, cy, r * 0.08f, paint);
                paint.clearShadowLayer();
            }
            canvas.restore();
        }
    }

    /** 封面加载回调（flowing_light 取色用）。 */
    public interface OnCoverColor { void onColor(int color); }

    /** 迷你歌词（对齐栖弦 MiniLyricsPanel：封面下 3 行，active 居中，点击打开全屏歌词页）。 */
    class MiniLyricsView extends LinearLayout {
        private com.fongmi.android.tv.music.model.LyricInfo lyric = new com.fongmi.android.tv.music.model.LyricInfo();
        private int inkColor = 0xFF07111E;
        private int currentIndex = -1;
        private String errorMsg = null;
        private final TextView prevLine;
        private final TextView curLine;
        private final TextView nextLine;

        MiniLyricsView(Context ctx) {
            super(ctx);
            setOrientation(VERTICAL);
            setGravity(Gravity.CENTER);
            // ★ 歌词行加宽（用户"不够就加宽"）：左右 padding 24→8dp，让每行显示全
            setPadding(dp(8), dp(4), dp(8), dp(4));
            prevLine = miniText(12f, 0.40f);
            curLine = miniText(13f, 1f);
            nextLine = miniText(12f, 0.40f);
            addView(prevLine, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
            addView(curLine, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
            addView(nextLine, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
            prevLine.setText("");
            curLine.setText("暂无歌词");
            nextLine.setText("");
        }

        private TextView miniText(float size, float alpha) {
            TextView tv = new TextView(getContext());
            tv.setTextSize(size);
            tv.setTextColor(MusicTokens.withAlpha(inkColor, alpha));
            tv.setGravity(Gravity.CENTER);
            // ★ 每行单行显示全、不拆两行（用户反馈）；极长行用省略号兜底
            tv.setSingleLine(true);
            tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
            return tv;
        }

        private String emptyText() {
            return errorMsg == null || errorMsg.trim().isEmpty() ? "暂无歌词" : "暂无歌词 · " + errorMsg;
        }

        void setLyricError(String message) {
            this.errorMsg = message;
            prevLine.setText("");
            curLine.setText(emptyText());
            nextLine.setText("");
        }

        void setInkColor(int color) {
            this.inkColor = color;
            applyColor();
        }

        private void applyColor() {
            prevLine.setTextColor(MusicTokens.withAlpha(inkColor, 0.40f));
            curLine.setTextColor(MusicTokens.withAlpha(inkColor, 1f));
            nextLine.setTextColor(MusicTokens.withAlpha(inkColor, 0.40f));
        }

        void setLyric(com.fongmi.android.tv.music.model.LyricInfo lyric) {
            this.lyric = lyric == null ? new com.fongmi.android.tv.music.model.LyricInfo() : lyric;
            this.currentIndex = -1;
            this.errorMsg = null;
            if (this.lyric.lines.isEmpty()) {
                prevLine.setText("");
                curLine.setText(emptyText());
                nextLine.setText("");
            }
        }

        void update(long positionMs) {
            if (lyric == null || lyric.lines.isEmpty()) {
                prevLine.setText("");
                curLine.setText(emptyText());
                nextLine.setText("");
                return;
            }
            int index = lyric.lineAt(positionMs);
            if (index == currentIndex) return;
            currentIndex = index;
            prevLine.setText(index - 1 >= 0 ? lyric.lines.get(index - 1).text : "");
            curLine.setText(index >= 0 && index < lyric.lines.size() ? lyric.lines.get(index).text : emptyText());
            nextLine.setText(index + 1 < lyric.lines.size() ? lyric.lines.get(index + 1).text : "");
        }
    }
}
