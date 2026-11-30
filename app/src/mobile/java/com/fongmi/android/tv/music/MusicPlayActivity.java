package com.fongmi.android.tv.music;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.ActivityMusicPlayBinding;
import com.fongmi.android.tv.music.model.MusicInfo;
import com.fongmi.android.tv.music.play.MusicPlayback;
import com.fongmi.android.tv.music.play.MusicPlayer;
import com.fongmi.android.tv.music.play.MusicPlayerView;
import com.fongmi.android.tv.music.ui.MusicTokens;
import com.fongmi.android.tv.ui.base.BaseActivity;

import java.util.List;

/** 播放页宿主 —— 对标 CyShineMusic PlayerPage。队列/模式/定时关闭/封面操作。 */
public class MusicPlayActivity extends BaseActivity {

    private ActivityMusicPlayBinding mBinding;
    private MusicPlayer player;
    private MusicPlayerView playerView;
    private MusicPlayer.Listener playerListener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable sleepRunnable;

    private final Runnable poller = new Runnable() {
        @Override
        public void run() {
            if (player != null) {
                player.pollPosition();
                mBinding.root.postDelayed(this, 500);
            }
        }
    };

    @Override
    protected ViewBinding getBinding() {
        if (mBinding == null) mBinding = ActivityMusicPlayBinding.inflate(getLayoutInflater());
        return mBinding;
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        player = MusicPlayer.get();
        playerListener = new MusicPlayer.Listener() {
            @Override
            public void onPosition(long p, long d) {
                playerView.setProgress(p, d);
                pushBluetoothLine(p);
            }
            @Override
            public void onState(boolean playing, boolean loading, boolean ended) {
                playerView.setPlaying(playing);
            }
            @Override
            public void onTrack(String title, String artist) {
                MusicInfo m = player.getCurrentMusic();
                String pic = (m != null && m.meta != null && m.meta.picUrl != null) ? m.meta.picUrl : null;
                playerView.setTrack(pic, title, artist);
                loadLyric();
            }
            @Override
            public void onError(String message) {
                playerView.setPlaying(false);
                // ★ 展示播放失败原因（对齐原版 SnackBar 错误提示）
                com.fongmi.android.tv.utils.Notify.show(
                    message == null || message.isEmpty() ? "播放失败" : message);
            }
            @Override
            public void onQueueChanged() { }
            @Override
            public void onModeChanged(MusicPlayer.Mode mode) { updateMode(); }
        };
        player.addListener(playerListener);
        playerView = new MusicPlayerView(this, new MusicPlayerView.Control() {
            @Override public void onBack() { finish(); }
            @Override public void onTogglePlay() { if (player.hasTrack()) player.toggle(); }
            @Override public void onSeek(long ms) { player.seekTo(ms); }
            @Override public void onPrevious() { playQueueItem(player.prevIndex()); }
            @Override public void onNext() { playQueueItem(player.nextIndex()); }
            @Override public void onMode() { player.cycleMode(); }
            @Override public void onQueue() { showQueueSheet(); }
            @Override public void onSleepTimer() { showSleepSheet(); }
            @Override public void onCoverMenu() { showCoverSheet(); }
        });
        mBinding.root.removeAllViews();
        mBinding.root.addView(playerView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        if (player.hasTrack()) {
            playerView.setTrack("正在播放", "歌曲");
            playerView.setProgress(player.getPosition(), player.getDuration());
            playerView.setPlaying(player.isPlaying());
            loadLyric();
        }
        mBinding.root.post(poller);
    }

    private void playQueueItem(int index) {
        List<MusicInfo> q = player.getQueue();
        if (index < 0 || index >= q.size()) return;
        MusicInfo music = q.get(index);
        player.setQueueIndex(index);
        MusicPlayback.play(this, music, () -> {
            String pic = (music.meta != null && music.meta.picUrl != null) ? music.meta.picUrl : null;
            playerView.setTrack(pic, music.name, music.singer);
            loadLyric();
        });
    }

    private void updateMode() {
        if (playerView != null) playerView.setMode(player.getMode());
    }

    private com.fongmi.android.tv.music.model.LyricInfo currentLyric = new com.fongmi.android.tv.music.model.LyricInfo();
    private int lastBtLineIndex = -1;

    private void loadLyric() {
        MusicInfo music = player.getCurrentMusic();
        if (music == null || music.source == null) return;
        if (!"wy".equals(music.source.getCode())) {
            playerView.setLyric(new com.fongmi.android.tv.music.model.LyricInfo());
            return;
        }
        com.fongmi.android.tv.music.api.NeteaseLyricApi.getLyric(music,
            new com.fongmi.android.tv.music.api.NeteaseLyricApi.Callback() {
                @Override public void onResult(com.fongmi.android.tv.music.model.LyricInfo lyric) {
                    playerView.setLyric(lyric);
                    currentLyric = lyric;
                    lastBtLineIndex = -1;
                    pushBluetoothLine(player.getPosition());
                }
                @Override public void onError(String message) {
                    playerView.setLyric(new com.fongmi.android.tv.music.model.LyricInfo());
                    currentLyric = new com.fongmi.android.tv.music.model.LyricInfo();
                }
            });
    }

    /** 蓝牙歌词推送：当前行变化或整段歌词更新时推 MediaSession。 */
    private void pushBluetoothLine(long positionMs) {
        try {
            boolean fullEnabled = com.fongmi.android.tv.music.store.MusicSettings.get(this).bluetoothFullLyric();
            boolean lineEnabled = com.fongmi.android.tv.music.store.MusicSettings.get(this).bluetoothLyric();
            MusicInfo music = player.getCurrentMusic();
            String title = music == null ? "" : (music.name == null ? "" : music.name);
            String artist = music == null ? "" : (music.singer == null ? "" : music.singer);
            String fullLyric = fullEnabled ? (currentLyric.lyric == null ? "" : currentLyric.lyric) : "";
            String activeLine = "";
            int idx = currentLyric.lineAt(positionMs);
            if (lineEnabled && idx >= 0) {
                com.fongmi.android.tv.music.model.LyricInfo.LyricLine l = currentLyric.line(idx);
                if (l != null && l.text != null && !l.text.isEmpty()) activeLine = l.text;
            }
            player.updateBluetoothMetadata(title, artist, activeLine, fullLyric, lineEnabled, fullEnabled);
            lastBtLineIndex = idx;
        } catch (Throwable ignored) { }
    }

    private void showQueueSheet() {
        List<MusicInfo> q = player.getQueue();
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(12), dp(20), dp(12));
        TextView title = new TextView(this);
        title.setText("播放列表 · 共 " + q.size() + " 首");
        title.setTextColor(0xFFF5F5F7);
        title.setTextSize(16);
        title.setPadding(0, 0, 0, dp(8));
        col.addView(title);
        if (q.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("当前没有可显示的播放列表");
            empty.setTextColor(0xFF8A8A8E);
            empty.setPadding(0, dp(16), 0, dp(16));
            col.addView(empty);
        } else {
            for (int i = 0; i < q.size(); i++) {
                MusicInfo m = q.get(i);
                TextView row = new TextView(this);
                row.setText((i == player.getQueueIndex() ? "▶ " : "  ") + (i + 1) + ". "
                    + (m.name == null ? "" : m.name)
                    + (m.singer == null || m.singer.isEmpty() ? "" : "  —  " + m.singer));
                row.setTextColor(i == player.getQueueIndex() ? 0xFF0A84FF : 0xFFD5D5DA);
                row.setTextSize(14);
                row.setPadding(dp(4), dp(10), dp(4), dp(10));
                final int fi = i;
                row.setOnClickListener(v -> { playQueueItem(fi); });
                col.addView(row);
            }
        }
        b.setView(col);
        b.setNegativeButton("关闭", null);
        b.show();
    }

    private void showSleepSheet() {
        String[] presets = {"5 分钟", "10 分钟", "15 分钟", "30 分钟", "45 分钟", "60 分钟", "90 分钟"};
        final int[] minutes = {5, 10, 15, 30, 45, 60, 90};
        new android.app.AlertDialog.Builder(this)
            .setTitle("定时关闭")
            .setItems(presets, (d, w) -> scheduleSleep(minutes[w]))
            .setNeutralButton("取消定时", (d, w) -> cancelSleep())
            .show();
    }

    private void scheduleSleep(int minutes) {
        cancelSleep();
        sleepRunnable = () -> { if (player != null && player.isPlaying()) player.toggle(); };
        handler.postDelayed(sleepRunnable, minutes * 60_000L);
        com.fongmi.android.tv.utils.Notify.show("将在 " + minutes + " 分钟后暂停播放");
    }

    private void cancelSleep() {
        if (sleepRunnable != null) handler.removeCallbacks(sleepRunnable);
        sleepRunnable = null;
    }

    private void showCoverSheet() {
        MusicInfo music = player.getCurrentMusic();
        if (music == null) return;
        String[] ops = {"添加到歌单", "下载歌曲"};
        new android.app.AlertDialog.Builder(this)
            .setTitle("歌曲选项 · " + (music.name == null ? "" : music.name))
            .setItems(ops, (d, w) -> {
                if (w == 0) { /* 添加到歌单：复用 PlaylistStore */ }
                if (w == 1) { downloadCurrent(music); }
            })
            .show();
    }

    private void downloadCurrent(MusicInfo music) {
        // 解析出 url 后下载（对齐 CyShineMusic 下载歌曲：resolve → download）
        MusicPlayback.play(this, music, () -> {
            // 已开始播放；实际下载需从 resolve 取 url，此处通过当前播放 url 下载
            // 简化：播放后无法直接取 url，改用解析层。此处提示。
        });
    }

    private int dp(int v) {
        return (int) (getResources().getDisplayMetrics().density * v);
    }

    @Override
    protected void initEvent() {
    }

    @Override
    protected void onDestroy() {
        if (player != null && playerListener != null) player.removeListener(playerListener);
        super.onDestroy();
    }
}
