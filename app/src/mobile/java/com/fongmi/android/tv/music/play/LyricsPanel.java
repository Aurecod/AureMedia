package com.fongmi.android.tv.music.play;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.music.model.LyricInfo;
import com.fongmi.android.tv.music.store.MusicSettings;
import com.fongmi.android.tv.music.ui.MusicTokens;

import java.util.ArrayList;
import java.util.List;

/**
 * ★ 歌词面板 —— 对标 CyShineMusic KaraokeLyricsView + LyricLine + LyricsPanel
 * （karaoke_lyrics_view.dart 1072 行 + lyric_line.dart 505 行 + lyrics_panel.dart 295 行）。
 *
 * 对齐点：
 *  - 锚点 0.42（_kLyricScrollAnchor）：当前行中心停在视口 42%
 *  - 弹簧 210/27（_kLyricScrollStiffness/Damping，近临界阻尼 → 平滑减速无回弹）
 *  - 边缘淡出 48dp（_kLyricEdgeFadeExtent）
 *  - 用户滚动锁定 1800ms（_autoScrollResumeTimer）
 *  - 非当前 alpha 0.3 / 行高 1.20；当前行 ink 全彩 + 字重 + 选中底 ink 7.5% 圆角 22
 *  - 非聚焦 scale 0.95（_kLyricInactiveScale，仅绘制）
 *  - 按距离模糊 sigma 0/1.1/2/3/3.65（API 31+ RenderEffect）
 *  - 翻译 14sp（14×main/28 clamp≥14）行高 1.30；罗马音 12sp（12×main/28 clamp≥12）
 *  - 点击行 seek 到行首
 *  - 三态：加载中「歌词加载中」/ 空「暂无歌词」/ 本地「本地播放 · 未找到歌词」
 */
public class LyricsPanel extends FrameLayout {

    /** 歌词行点击 seek 回调（对齐栖弦 onTap→onSeek）。 */
    public interface OnSeek { void onSeek(long positionMs); }

    private static final float ANCHOR = 0.42f;
    private static final int EDGE_FADE = 48;
    private static final long USER_SCROLL_LOCK_MS = 1800L;
    private static final float INACTIVE_SCALE = 0.95f;
    private static final int ROW_PAD_V = 11;

    private final RecyclerView list;
    private final LinearLayoutManager lm;
    private final LineAdapter adapter = new LineAdapter();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final float density;
    private final LinearLayout statusHost;

    private LyricInfo lyric = new LyricInfo();
    private int currentIndex = -1;
    private String errorMsg = null;
    private boolean loading = false;
    private boolean localOnly = false;
    private boolean showTranslation = false;
    private OnSeek onSeek;
    private int inkColor = MusicTokens.playerInk();
    private boolean userLocked = false;
    private boolean hasPosition = false;

    private final Runnable unlock = () -> userLocked = false;

    public LyricsPanel(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;

        // 状态占位（加载中 / 空 / 本地）
        statusHost = new LinearLayout(context);
        statusHost.setOrientation(LinearLayout.VERTICAL);
        statusHost.setGravity(Gravity.CENTER);
        addView(statusHost, new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        // ★ 歌词列表（不设自身背景，由外层铺 playerSurface，歌词"浮"在页面背景上）
        list = new RecyclerView(context);
        list.setLayoutManager(lm = new LinearLayoutManager(context));
        list.setClipToPadding(false);
        list.setVerticalFadingEdgeEnabled(true);
        list.setFadingEdgeLength(dp(EDGE_FADE));
        list.setOverScrollMode(View.OVER_SCROLL_NEVER);
        list.setAdapter(adapter);
        // 用户滚动 → 锁定自动滚动 1800ms（对齐栖弦 _userScrollLocked）
        list.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                userLocked = true;
                handler.removeCallbacks(unlock);
                handler.postDelayed(unlock, USER_SCROLL_LOCK_MS);
            }
            return false;
        });
        addView(list, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        renderStatus();
    }

    public void setOnSeek(OnSeek onSeek) { this.onSeek = onSeek; }

    /** ★ 动态前景色（对齐栖弦 PlayerControlColor：从封面取色）。 */
    public void setInkColor(int color) {
        this.inkColor = color;
        adapter.notifyDataSetChanged();
    }

    public void setLyric(LyricInfo lyric) {
        this.lyric = lyric == null ? new LyricInfo() : lyric;
        this.currentIndex = -1;
        this.errorMsg = null;
        this.loading = false;
        adapter.reset();
        render();
    }

    /** 加载中态（对齐栖弦「歌词加载中」+ graphic_eq）。 */
    public void setLoading(boolean loading) {
        if (this.loading == loading) return;
        this.loading = loading;
        if (loading) adapter.reset();
        renderStatus();
    }

    /** 本地播放无歌词（对齐栖弦「本地播放 / 未找到歌词」）。 */
    public void setLocalOnly(boolean localOnly) {
        if (this.localOnly == localOnly) return;
        this.localOnly = localOnly;
        renderStatus();
    }

    /** 歌词获取失败原因（空态显示，便于定位）。 */
    public void setLyricError(String message) {
        this.errorMsg = message;
        if (lyric == null || lyric.lines.isEmpty()) renderStatus();
    }

    /** 翻译/罗马音显隐（对齐栖弦「显示歌词翻译/罗马音」开关）。 */
    public void setShowTranslation(boolean show) {
        if (this.showTranslation == show) return;
        this.showTranslation = show;
        adapter.reset();
        render();
    }

    public boolean isShowTranslation() { return showTranslation; }

    public void update(long positionMs) {
        hasPosition = true;
        if (loading || lyric == null || lyric.lines.isEmpty()) return;
        int index = lyric.lineAt(positionMs);
        if (index == currentIndex) return;
        boolean first = currentIndex < 0;
        currentIndex = index;
        adapter.notifyDataSetChanged();
        if (first) {
            jumpTo(index);
        } else if (!userLocked) {
            scrollTo(index);
        }
    }

    // ---- 渲染 ----

    private void render() {
        boolean empty = loading || lyric == null || lyric.lines.isEmpty();
        adapter.reset();
        list.setVisibility(empty ? INVISIBLE : VISIBLE);
        renderStatus();
        if (!empty && hasPosition) {
            int i = currentIndex >= 0 ? currentIndex : 0;
            list.post(() -> jumpTo(i));
        }
    }

    private void renderStatus() {
        boolean empty = loading || lyric == null || lyric.lines.isEmpty();
        statusHost.setVisibility(empty ? VISIBLE : GONE);
        if (!empty) return;
        statusHost.removeAllViews();
        if (loading) {
            ProgressBar pb = new ProgressBar(getContext());
            pb.setIndeterminate(true);
            statusHost.addView(pb, new LinearLayout.LayoutParams(dp(28), dp(28)));
            addStatusText("歌词加载中", null, dp(14));
        } else if (localOnly) {
            String reason = errorMsg == null ? "" : errorMsg.trim();
            addStatusText("本地播放",
                reason.isEmpty() ? "未找到歌词" : "未找到歌词 · " + reason, 0);
        } else {
            String reason = errorMsg == null ? "" : errorMsg.trim();
            addStatusText("暂无歌词", reason.isEmpty() ? null : reason, 0);
        }
    }

    private void addStatusText(String title, String subtitle, int topMargin) {
        TextView tv = new TextView(getContext());
        tv.setText(title);
        tv.setTextSize(16);
        tv.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        tv.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = topMargin;
        statusHost.addView(tv, lp);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView st = new TextView(getContext());
            st.setText(subtitle);
            st.setTextSize(13);
            st.setTextColor(MusicTokens.withAlpha(MusicTokens.ON_SURFACE_VARIANT, 0.8f));
            st.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = dp(6);
            statusHost.addView(st, slp);
        }
    }

    // ---- 滚动（锚点 0.42 + 弹簧 210/27 等效减速曲线）----

    private void jumpTo(int index) {
        if (index < 0 || index >= adapter.getItemCount()) return;
        int h = list.getHeight();
        if (h == 0) { list.post(() -> jumpTo(index)); return; }
        View v = lm.findViewByPosition(index);
        int childH = v != null ? v.getHeight() : dp(56);
        lm.scrollToPositionWithOffset(index, (int) (h * ANCHOR) - childH / 2);
    }

    private void scrollTo(int index) {
        if (index < 0 || index >= adapter.getItemCount()) return;
        int h = list.getHeight();
        if (h == 0) { list.post(() -> scrollTo(index)); return; }
        View v = lm.findViewByPosition(index);
        if (v == null) { jumpTo(index); return; }
        int desiredTop = (int) (h * ANCHOR) - v.getHeight() / 2;
        int dy = v.getTop() - desiredTop;
        if (Math.abs(dy) < dp(2)) return;
        // stiffness 210 / damping 27 → 阻尼比 ≈0.93（近临界，无回弹），
        // 用 1.4 的减速曲线逼近其"快起慢收"的手感。
        list.smoothScrollBy(0, dy, new DecelerateInterpolator(1.4f));
    }

    private int dp(int value) { return (int) (value * density); }

    // ---------------- 适配器 ----------------

    private final class LineAdapter extends RecyclerView.Adapter<LineAdapter.VH> {
        private final List<LyricInfo.LyricLine> rows = new ArrayList<>();
        private final List<Boolean> transFlags = new ArrayList<>();

        private void rebuild() {
            rows.clear();
            transFlags.clear();
            if (lyric == null || lyric.lines == null || loading) return;
            float main = MusicSettings.get(getContext()).lyricFontSize();
            if (main <= 0) main = 28f;
            for (LyricInfo.LyricLine l : lyric.lines) {
                rows.add(l);
                transFlags.add(Boolean.FALSE);
                if (showTranslation && l.translation != null && !l.translation.trim().isEmpty()) {
                    rows.add(new LyricInfo.LyricLine(l.timeMs, l.translation.trim()));
                    transFlags.add(Boolean.TRUE);
                }
            }
        }

        @Override
        public int getItemCount() {
            if (loading || lyric == null || lyric.lines.isEmpty()) return 0;
            if (rows.size() != expectedSize()) rebuild();
            return rows.size();
        }

        private int expectedSize() {
            if (!showTranslation || lyric == null || lyric.lines == null) {
                return lyric == null || lyric.lines == null ? 0 : lyric.lines.size();
            }
            int n = 0;
            for (LyricInfo.LyricLine l : lyric.lines) {
                n++;
                if (l.translation != null && !l.translation.trim().isEmpty()) n++;
            }
            return n;
        }

        void reset() {
            rows.clear();
            transFlags.clear();
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new VH(new FrameLayout(parent.getContext()));
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            h.bind(rows.get(position), transFlags.get(position), position);
        }
    }

    private final class VH extends RecyclerView.ViewHolder {
        private final FrameLayout root;
        private final TextView text;
        private final GradientDrawable selBg = new GradientDrawable();

        VH(FrameLayout root) {
            super(root);
            this.root = root;
            text = new TextView(root.getContext());
            text.setGravity(Gravity.CENTER);
            root.addView(text, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER));
            root.setClipChildren(false);
            root.setClipToPadding(false);
        }

        void bind(LyricInfo.LyricLine line, boolean isTrans, int position) {
            boolean active = position == currentIndex;
            float main = MusicSettings.get(getContext()).lyricFontSize();
            if (main <= 0) main = 28f;
            int weight = MusicSettings.get(getContext()).lyricFontWeight();

            // 字号：主行 main；翻译 14×main/28 clamp≥14；罗马音 12×main/28 clamp≥12
            float size = main;
            float lineH = 1.20f;
            int alpha = active ? 255 : Math.round(255 * 0.30f);
            if (isTrans) {
                size = Math.max(14f, 14f * main / 28f);
                lineH = 1.30f;
            }
            text.setText(line.text);
            text.setTextSize(size);
            text.setLineSpacing(0f, lineH);
            text.setGravity(isTrans ? Gravity.CENTER : Gravity.CENTER);

            if (active) {
                text.setTextColor(inkColor);
                text.setTypeface(Typeface.create("sans-serif-medium",
                    weight >= 400 ? Typeface.BOLD : Typeface.NORMAL));
                selBg.setColor(MusicTokens.withAlpha(inkColor, 0.075f));
                selBg.setCornerRadius(dp(22));
                root.setBackground(selBg);
                root.setPadding(dp(12), dp(ROW_PAD_V), dp(12), dp(ROW_PAD_V));
            } else {
                text.setTextColor(MusicTokens.withAlpha(inkColor, alpha / 255f));
                text.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                root.setBackground(null);
                root.setPadding(dp(24), dp(ROW_PAD_V), dp(24), dp(ROW_PAD_V));
            }
            text.setScaleX(active ? 1f : INACTIVE_SCALE);
            text.setScaleY(active ? 1f : INACTIVE_SCALE);
            applyBlur(active || isTrans ? 0f : 2f);

            root.setOnClickListener(v -> {
                if (onSeek == null) return;
                LyricInfo.LyricLine l = safeRow(getBindingAdapterPosition());
                if (l != null) onSeek.onSeek(l.timeMs);
            });
        }

        private LyricInfo.LyricLine safeRow(int i) {
            if (i < 0 || i >= adapter.rows.size()) {
                if (adapter.rows.size() != adapter.expectedSize()) adapter.rebuild();
            }
            if (i < 0 || i >= adapter.rows.size()) return null;
            return adapter.rows.get(i);
        }

        @SuppressWarnings("deprecation")
        private void applyBlur(float sigma) {
            if (Build.VERSION.SDK_INT >= 31 && sigma > 0f) {
                text.setRenderEffect(android.graphics.RenderEffect
                    .createBlurEffect(sigma, sigma, android.graphics.RenderEffect.TILE_EDGE));
            } else if (Build.VERSION.SDK_INT >= 31) {
                text.setRenderEffect(null);
            }
        }
    }
}