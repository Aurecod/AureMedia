package com.fongmi.android.tv.music;

import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.widget.SeekBar;

import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.ActivityMusicPlayBinding;
import com.fongmi.android.tv.music.api.MusicApi;
import com.fongmi.android.tv.music.api.MusicNet;
import com.fongmi.android.tv.music.model.MusicSong;
import com.fongmi.android.tv.music.play.MusicPlayer;
import com.fongmi.android.tv.music.ui.MusicTokens;
import com.fongmi.android.tv.music.ui.MusicViews;
import com.fongmi.android.tv.ui.base.BaseActivity;

import java.util.ArrayList;
import java.util.List;

/**
 * 音乐播放页 —— 对齐 am-4u2：封面 220dp、标题 18/700、LRC 歌词滚动高亮、
 * 进度条（--pink 主色）+ 控制条（上一首 / 播放暂停 / 下一首 / 播放模式）
 */
public class MusicPlayActivity extends BaseActivity {

    private static final String[] MODE_TEXT = {"列表循环", "单曲循环", "随机播放"};

    private ActivityMusicPlayBinding mBinding;
    private final Handler mMain = new Handler(Looper.getMainLooper());
    private final List<String> mLines = new ArrayList<>();
    private final List<Long> mLineMs = new ArrayList<>();
    private int mCurLine = -1;
    private int mStartOffset = 0;

    @Override
    protected ViewBinding getBinding() {
        mBinding = ActivityMusicPlayBinding.inflate(getLayoutInflater());
        return mBinding;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ViewCompat.setOnApplyWindowInsetsListener(mBinding.getRoot(), (v, insets) -> {
            int top = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top;
            int bottom = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom;
            mBinding.mpTop.setPadding(mBinding.mpTop.getPaddingLeft(), top,
                    mBinding.mpTop.getPaddingRight(), mBinding.mpTop.getPaddingBottom());
            mBinding.mpMode.setPadding(mBinding.mpMode.getPaddingLeft(),
                    mBinding.mpMode.getPaddingTop(), mBinding.mpMode.getPaddingRight(), bottom);
            return insets;
        });

        mBinding.mpBack.setOnClickListener(v -> finish());
        mBinding.mpPrev.setOnClickListener(v -> MusicPlayer.get().prev());
        mBinding.mpNext.setOnClickListener(v -> MusicPlayer.get().next());
        mBinding.mpPlay.setOnClickListener(v -> {
            MusicPlayer.get().toggle();
            refreshPlayIcon();
        });
        mBinding.mpMode.setOnClickListener(v -> {
            int next = (MusicPlayer.get().mode() + 1) % 3;
            MusicPlayer.get().setMode(next);
            mBinding.mpMode.setText(MODE_TEXT[next]);
        });
        mBinding.mpSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (fromUser) MusicPlayer.get().seekTo(progress * 1000L);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) { }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) { }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        MusicPlayer.get().setListener(mListener);
        renderCurrent();
        mBinding.mpMode.setText(MODE_TEXT[MusicPlayer.get().mode()]);
        mMain.removeCallbacksAndMessages(null);
        mMain.postDelayed(mTick, 400);
    }

    @Override
    protected void onPause() {
        mMain.removeCallbacksAndMessages(null);
        MusicPlayer.get().setListener(null);
        super.onPause();
    }

    private final MusicPlayer.Listener mListener = new MusicPlayer.Listener() {
        @Override
        public void onSong(MusicSong song, boolean playing) {
            mMain.post(() -> {
                renderCurrent();
                refreshPlayIcon();
            });
        }

        @Override
        public void onProgress(long posMs, long durMs) {
            mMain.post(() -> updateProgress());
        }

        @Override
        public void onError(String message) {
            mMain.post(() -> com.fongmi.android.tv.utils.Notify.show(message));
        }
    };

    private final Runnable mTick = new Runnable() {
        @Override
        public void run() {
            long dur = MusicPlayer.get().duration();
            long pos = MusicPlayer.get().position();
            mBinding.mpSeek.setMax((int) Math.max(1, dur));
            if (!mBinding.mpSeek.isPressed()) mBinding.mpSeek.setProgress((int) pos);
            mBinding.mpPos.setText(MusicNet.mmss(pos / 1000));
            mBinding.mpTotal.setText(MusicNet.mmss(dur / 1000));
            highlight(pos);
            mMain.postDelayed(this, 400);
        }
    };

    /** 刷新进度条与时间（tick 与 listener 共用） */
    private void updateProgress() {
        long dur = MusicPlayer.get().duration();
        long pos = MusicPlayer.get().position();
        mBinding.mpSeek.setMax((int) Math.max(1, dur));
        if (!mBinding.mpSeek.isPressed()) mBinding.mpSeek.setProgress((int) pos);
        mBinding.mpPos.setText(MusicNet.mmss(pos / 1000));
        mBinding.mpTotal.setText(MusicNet.mmss(dur / 1000));
        highlight(pos);
    }

    /** 刷新封面 / 标题 / 歌手 */
    private void renderCurrent() {
        MusicSong s = MusicPlayer.get().current();
        refreshPlayIcon();
        if (s == null) {
            finish();
            return;
        }
        mBinding.mpTitle.setText(s.name);
        mBinding.mpSinger.setText(s.artistText());
        MusicViews.loadCover(this, mBinding.mpCover, s,
                MusicTokens.dp(this, 220), MusicTokens.dp(this, 12));
        loadLyric(s);
    }

    private void refreshPlayIcon() {
        mBinding.mpPlay.setText(MusicPlayer.get().isPlaying() ? "⏸" : "▶");
    }

    /** 取歌词（子线程）→ 解析 LRC → 建行 */
    private void loadLyric(final MusicSong s) {
        mLines.clear();
        mLineMs.clear();
        mCurLine = -1;
        mBinding.mpLyrics.setText("");
        MusicNet.run(() -> MusicApi.lyric(s), rObj -> {
            String[] r = (String[]) rObj;
            if (!isFinishing() && r != null) applyLyric(r[0]);
        });
    }

    /** 解析 LRC 文本：[mm:ss.xx] 内容 → 行 + 时间戳 */
    private void applyLyric(String lrc) {
        if (lrc == null || lrc.trim().isEmpty()) {
            mBinding.mpLyrics.setText("暂无歌词");
            mBinding.mpLyrics.setTextColor(MusicTokens.LABEL3);
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (String raw : lrc.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            long ms = -1;
            int a = line.indexOf('[');
            if (a >= 0 && a + 8 < line.length()) {
                int b = line.indexOf(']', a);
                if (b > a) {
                    try {
                        String t = line.substring(a + 1, b);
                        String[] parts = t.split(":");
                        int m = Integer.parseInt(parts[0].trim());
                        String rest = parts[1].trim();
                        int dot = rest.indexOf('.');
                        double sec = Double.parseDouble(dot >= 0 ? rest.substring(0, dot) : rest);
                        ms = m * 60000L + (long) (sec * 1000);
                    } catch (Exception ignored) {
                    }
                    line = line.substring(b + 1).trim();
                }
            }
            if (line.isEmpty()) continue;
            mLines.add(line);
            mLineMs.add(ms);
            if (sb.length() > 0) sb.append('\n');
            sb.append(line);
        }
        if (mLines.isEmpty()) {
            mBinding.mpLyrics.setText("暂无歌词");
            mBinding.mpLyrics.setTextColor(MusicTokens.LABEL3);
            return;
        }
        mBinding.mpLyrics.setTextColor(MusicTokens.LABEL3);
        mBinding.mpLyrics.setText(mLines.size() - 1 == 0 ? "" : sb.toString());
    }

    /** LRC 滚动高亮：当前行主色加粗，滚动居中 */
    private void highlight(long posMs) {
        if (mLines.isEmpty()) return;
        int line = -1;
        for (int i = 0; i < mLineMs.size(); i++) {
            if (mLineMs.get(i) <= posMs) line = i;
            else break;
        }
        if (line == mCurLine) return;
        mCurLine = line;
        if (line < 0) return;
        CharSequence src = mBinding.mpLyrics.getText();
        SpannableStringBuilder sb = new SpannableStringBuilder(src);
        // 行定位单调推进：从上次结束处继续找，避免重复歌词行错位
        final String text = src.toString();
        int offset = 0;
        for (int i = 0; i < mLines.size(); i++) {
            int start = text.indexOf(mLines.get(i), offset);
            if (start < 0) continue;
            int end = Math.min(start + mLines.get(i).length(), sb.length());
            if (i == line) {
                // 当前行：主色加粗（.ly.cur）
                sb.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                sb.setSpan(new ForegroundColorSpan(MusicTokens.PINK), start, end,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else {
                // 三态：近邻行 58%，其余 32%（.ly.near / .ly）
                int dist = Math.abs(i - line);
                int col = dist <= 2
                        ? MusicTokens.withAlpha(0xFFEBEBF5, 0.58f)
                        : MusicTokens.withAlpha(0xFFEBEBF5, 0.32f);
                sb.setSpan(new ForegroundColorSpan(col), start, end,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            offset = end;
        }
        mBinding.mpLyrics.setText(sb);
        // 滚动到当前行
        int lineH = (int) (mBinding.mpLyrics.getTextSize() * 1.6f) + 8;
        int target = Math.max(0, (line - 4) * lineH);
        mBinding.mpLyrics.post(() -> {
            if (mBinding.mpLyricsScroll != null) {
                mBinding.mpLyricsScroll.smoothScrollTo(0, target);
            }
        });
    }
}
