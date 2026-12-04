package com.fongmi.android.tv.music;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.view.ViewGroup;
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
        // ★ 主题模式（theme_mode）：在构建播放页任何 UI 前应用（播放页颜色读 MusicTokens）
        com.fongmi.android.tv.music.ui.MusicTokens.applyThemeMode(
            com.fongmi.android.tv.music.store.MusicSettings.get(this).themeMode());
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
                String album = (m != null && m.meta != null) ? m.meta.albumName : null;
                playerView.setTrack(pic, title, artist, album);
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
            // ★ 初次进入用当前真实音乐（含封面）：否则背景渐变不加载，下一曲才正常（用户反馈）
            com.fongmi.android.tv.music.model.MusicInfo cur = player.getCurrentMusic();
            String pic = (cur != null && cur.meta != null && cur.meta.picUrl != null)
                ? cur.meta.picUrl : null;
            String title = cur != null ? cur.name : "正在播放";
            String artist = cur != null ? cur.singer : "歌曲";
            String album = (cur != null && cur.meta != null) ? cur.meta.albumName : null;
            playerView.setTrack(pic, title, artist, album);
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
            String album = music.meta != null ? music.meta.albumName : null;
            playerView.setTrack(pic, music.name, music.singer, album);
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
        if (music == null) {
            playerView.setLyricError("未获取到当前歌曲信息");
            return;
        }
        if (music.source == null) {
            playerView.setLyricError("当前歌曲无音源标识，无法拉取歌词");
            return;
        }
        // ★ 6 平台歌词统一入口（对齐原版 MusicSdkAggregator.getLyric）
        com.fongmi.android.tv.music.api.MusicLyricApi.getLyric(music,
            new com.fongmi.android.tv.music.api.MusicLyricApi.Callback() {
                @Override public void onResult(com.fongmi.android.tv.music.model.LyricInfo lyric) {
                    // ★ 歌词回调在 OkHttp 线程，必须切主线程操作 View（否则 render→removeAllViews 在 API 36 NPE）
                    runOnUiThread(() -> {
                        playerView.setLyricError(null);
                        playerView.setLyric(lyric);
                        currentLyric = lyric;
                        lastBtLineIndex = -1;
                        pushBluetoothLine(player.getPosition());
                    });
                }
                @Override public void onError(String message) {
                    runOnUiThread(() -> {
                        playerView.setLyric(new com.fongmi.android.tv.music.model.LyricInfo());
                        // ★ 失败原因可见（原来静默清空，用户永远不知道歌词为什么没出来）
                        playerView.setLyricError(message == null || message.isEmpty()
                            ? "歌词获取失败" : message);
                        currentLyric = new com.fongmi.android.tv.music.model.LyricInfo();
                    });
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
        title.setTextColor(MusicTokens.ON_SURFACE);
        title.setTextSize(16);
        title.setPadding(0, 0, 0, dp(8));
        col.addView(title);
        if (q.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("当前没有可显示的播放列表");
            empty.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            empty.setPadding(0, dp(16), 0, dp(16));
            col.addView(empty);
        } else {
            // ★ 可滚动选歌：歌曲行包进 ScrollView（固定高度，超出滚动）
            android.widget.ScrollView scroll = new android.widget.ScrollView(this);
            LinearLayout rows = new LinearLayout(this);
            rows.setOrientation(LinearLayout.VERTICAL);
            for (int i = 0; i < q.size(); i++) {
                MusicInfo m = q.get(i);
                TextView row = new TextView(this);
                row.setText((i == player.getQueueIndex() ? "▶ " : "  ") + (i + 1) + ". "
                    + (m.name == null ? "" : m.name)
                    + (m.singer == null || m.singer.isEmpty() ? "" : "  —  " + m.singer));
                row.setTextColor(i == player.getQueueIndex() ? MusicTokens.PRIMARY : MusicTokens.withAlpha(MusicTokens.ON_SURFACE, 0.83f));
                row.setTextSize(14);
                row.setPadding(dp(4), dp(10), dp(4), dp(10));
                final int fi = i;
                row.setOnClickListener(v -> { playQueueItem(fi); });
                rows.addView(row);
            }
            scroll.addView(rows);
            col.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(380)));
        }
        b.setView(col);
        b.setNegativeButton("关闭", null);
        final android.app.AlertDialog dlg = b.create();
        dlg.show();
        // ★ 背景随主题：AlertDialog 默认背景由系统主题决定，这里覆盖为 token 表面色
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(MusicTokens.SURFACE_HIGH);
        bg.setCornerRadius(dp(16));
        if (dlg.getWindow() != null) dlg.getWindow().setBackgroundDrawable(bg);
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
                if (w == 0) { showAddToPlaylist(music); }
                if (w == 1) { com.fongmi.android.tv.music.download.MusicDownloader.download(music); }
            })
            .show();
    }

    /** ★ 添加到歌单：列出本地歌单 + 新建（对齐 CyShineMusic PlaylistStore.addTrack）。 */
    private void showAddToPlaylist(MusicInfo music) {
        final com.fongmi.android.tv.music.store.PlaylistStore store =
            com.fongmi.android.tv.music.store.PlaylistStore.get(this);
        List<com.fongmi.android.tv.music.store.PlaylistStore.Playlist> all = store.load();
        String[] names = new String[all.size() + 1];
        names[0] = "＋ 新建歌单";
        for (int i = 0; i < all.size(); i++) names[i + 1] = all.get(i).name;
        new android.app.AlertDialog.Builder(this)
            .setTitle("添加到歌单")
            .setItems(names, (d, w) -> {
                if (w == 0) { createAndAddPlaylist(store, music); }
                else { addToPlaylist(store, all.get(w - 1), music); }
            })
            .show();
    }

    private void createAndAddPlaylist(com.fongmi.android.tv.music.store.PlaylistStore store, MusicInfo music) {
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setHint("歌单名称");
        new android.app.AlertDialog.Builder(this)
            .setTitle("新建歌单")
            .setView(input)
            .setPositiveButton("创建", (d, w) -> {
                String name = input.getText().toString().trim();
                if (name.isEmpty()) { com.fongmi.android.tv.utils.Notify.show("歌单名称不能为空"); return; }
                com.fongmi.android.tv.music.store.PlaylistStore.Playlist p = store.create(name);
                addToPlaylist(store, p, music);
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private void addToPlaylist(com.fongmi.android.tv.music.store.PlaylistStore store,
                               com.fongmi.android.tv.music.store.PlaylistStore.Playlist playlist,
                               MusicInfo music) {
        com.fongmi.android.tv.music.store.PlaylistStore.Track track =
            new com.fongmi.android.tv.music.store.PlaylistStore.Track(
                music.id == null ? "" : music.id,
                null,
                music.name == null ? "" : music.name,
                music.singer == null ? "" : music.singer,
                durationMs(music.interval),
                music.source == null ? "" : music.source.getCode());
        store.addTrack(playlist.id, track);
        com.fongmi.android.tv.utils.Notify.show("已添加到「" + playlist.name + "」");
    }

    /** interval "mm:ss" 或 "hh:mm:ss" → 毫秒。 */
    private long durationMs(String interval) {
        if (interval == null || interval.isEmpty()) return 0;
        long total = 0;
        for (String part : interval.split(":")) {
            try { total = total * 60 + Long.parseLong(part.trim()); }
            catch (Exception ignored) { }
        }
        return total * 1000;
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
