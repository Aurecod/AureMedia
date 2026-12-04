package com.fongmi.android.tv.music.play;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.fongmi.android.tv.music.model.LyricInfo;
import com.fongmi.android.tv.music.ui.MusicTokens;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * ★ 歌词面板 —— 对标 CyShineMusic LyricsPanel。
 * 当前行高亮（primary + 加粗），其余 32% 透明；点击切换翻译；自动滚动到当前行。
 */
public class LyricsPanel extends FrameLayout {

    /** 歌词行点击 seek 回调（对齐栖弦 onTap→onSeek）。 */
    public interface OnSeek { void onSeek(long positionMs); }

    private final List<TextView> lines = new ArrayList<>();
    private final List<TextView> translations = new ArrayList<>();
    private LinearLayout container;
    private LyricInfo lyric = new LyricInfo();
    private int currentIndex = -1;
    private String errorMsg = null;
    private boolean showTranslation = false;
    private OnSeek onSeek;
    private int inkColor = MusicTokens.playerInk();

    public LyricsPanel(Context context) {
        super(context);
        // ★ 歌词直接显示在页面背景上（用户反馈"不要歌词容器，直接背景色显歌词"）：
        //   不设自身背景，由外层 coverWrap 在歌词页时铺 playerSurface，歌词"浮"在页面背景无容器感
        build();
    }

    /** ★ 动态前景色（对齐栖弦：从封面取色，歌词当前行/其余行都随之）。 */
    public void setInkColor(int color) {
        this.inkColor = color;
        if (currentIndex >= 0) highlight(currentIndex);
    }

    public void setOnSeek(OnSeek onSeek) { this.onSeek = onSeek; }

    private void build() {
        container = new LinearLayout(getContext());
        container.setOrientation(LinearLayout.VERTICAL);
        container.setGravity(Gravity.CENTER_HORIZONTAL);
        addView(container, new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    public void setLyric(LyricInfo lyric) {
        this.lyric = lyric == null ? new LyricInfo() : lyric;
        this.currentIndex = -1;
        this.errorMsg = null;
        render();
    }

    /** 歌词获取失败原因（空态显示，便于用户/开发定位）。 */
    public void setLyricError(String message) {
        this.errorMsg = message;
        render();
    }

    public void update(long positionMs) {
        if (lyric == null || lyric.lines.isEmpty()) return;
        int index = lyric.lineAt(positionMs);
        if (index != currentIndex) {
            currentIndex = index;
            highlight(index);
        }
    }

    private void render() {
        lines.clear();
        translations.clear();
        container.removeAllViews();
        if (lyric == null || lyric.lines.isEmpty()) {
            TextView empty = new TextView(getContext());
            // ★ 失败原因可见（对齐用户反馈需求：歌词"一直没对"需能看出为什么）
            empty.setText(errorMsg == null || errorMsg.trim().isEmpty()
                ? "暂无歌词" : "暂无歌词\n（" + errorMsg + "）");
            empty.setTextSize(14f);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(ResUtil.dp2px(32), 0, ResUtil.dp2px(32), 0);
            empty.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            container.addView(empty, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return;
        }
        for (LyricInfo.LyricLine line : lyric.lines) {
            // 行（对齐栖弦：当前行 ink 全彩，其余 ink 30%；行高 1.20 收紧）
            TextView tv = new TextView(getContext());
            tv.setText(line.text);
            tv.setTextSize(16f);
            tv.setTextColor(MusicTokens.withAlpha(inkColor, 0.30f));
            tv.setGravity(Gravity.CENTER);
            tv.setPadding(ResUtil.dp2px(24), ResUtil.dp2px(8), ResUtil.dp2px(24), ResUtil.dp2px(8));
            tv.setLineSpacing(0f, 1.20f);
            // ★ 歌词行点击 seek（对齐栖弦 onTap→onSeek，跳转到该行起始时间）
            final long lineStart = line.timeMs;
            tv.setOnClickListener(v -> { if (onSeek != null) onSeek.onSeek(lineStart); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            container.addView(tv, lp);
            lines.add(tv);
            // 翻译
            if (line.translation != null && !line.translation.isEmpty()) {
                TextView tr = new TextView(getContext());
                tr.setText(line.translation);
                tr.setTextSize(13f);
                tr.setTextColor(MusicTokens.withAlpha(inkColor, 0.30f));
                tr.setGravity(Gravity.CENTER);
                tr.setPadding(ResUtil.dp2px(24), 0, ResUtil.dp2px(24), ResUtil.dp2px(8));
                tr.setLineSpacing(0f, 1.30f);
                container.addView(tr);
                translations.add(tr);
            }
        }
    }

    private void highlight(int index) {
        // ★ 歌词字体粗细（lyric_font_weight，400 以上加粗）+ 字号（lyric_font_size，sp）
        float size = com.fongmi.android.tv.music.store.MusicSettings.get(getContext()).lyricFontSize();
        if (size <= 0) size = 16f;
        boolean bold = com.fongmi.android.tv.music.store.MusicSettings.get(getContext())
            .lyricFontWeight() >= 400;
        for (int i = 0; i < lines.size(); i++) {
            TextView tv = lines.get(i);
            if (i == index) {
                // 当前行：栖弦 ink 全彩 + 加粗 + 选中背景（playerInk 7.5% 圆角 22，对齐 karaoke 高亮）
                tv.setTextColor(inkColor);
                tv.setTypeface(Typeface.create("sans-serif-medium", bold ? Typeface.BOLD : Typeface.NORMAL));
                tv.setTextSize(size + 1f);
                android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
                bg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
                bg.setCornerRadius(ResUtil.dp2px(22));
                bg.setColor(MusicTokens.withAlpha(inkColor, 0.075f));
                tv.setBackground(bg);
            } else {
                tv.setTextColor(MusicTokens.withAlpha(inkColor, 0.30f));
                tv.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                tv.setTextSize(size);
                tv.setBackground(null);
            }
        }
        scrollTo(index);
    }

    private void scrollTo(int index) {
        if (index < 0 || index >= lines.size()) return;
        // ★ 进入歌词页瞬间容器可能尚未布局（GONE→VISIBLE），getY/getHeight 为 0 会算错位，
        //   像"调到最后一首"。post 延迟到布局完成后，再锚定当前行到视口 42%。
        post(() -> {
            if (index < 0 || index >= lines.size()) return;
            TextView target = lines.get(index);
            if (target == null) return;
            int targetY = (int) (target.getY() + target.getHeight() / 2f - getHeight() * 0.42f);
            container.animate().translationY(-targetY).setDuration(300).start();
        });
    }
}
