package com.fongmi.android.tv.music;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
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
                loadingState = loading;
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
            public void onQueueChanged() {
                // ★ 队列空（移除最后一首）→ 空播放态
                if (playerView != null) {
                    playerView.showEmptyState(!player.hasTrack());
                }
            }
            @Override
            public void onModeChanged(MusicPlayer.Mode mode) { updateMode(); }
        };
        player.addListener(playerListener);
        try {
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
        } catch (Throwable e) {
            // ★ 构建失败兜底：记录堆栈（开调试日志时可查），不让进程直接崩
            android.util.Log.e("AureMedia", "build player view failed", e);
            com.fongmi.android.tv.music.MusicDiag.playbackError(
                "build player view failed: " + e);
            com.fongmi.android.tv.utils.Notify.show("播放器加载失败");
            return;
        }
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
        // ★ 初次进入若无曲目 → 空播放态
        playerView.showEmptyState(!player.hasTrack());
        mBinding.root.post(poller);
    }

    private boolean loadingState = false;

    private boolean isLoading() { return loadingState; }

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
        // ★ 进入加载态（对齐栖弦「歌词加载中」）
        playerView.setLyricLoading(true);
        if (music == null) {
            playerView.setLyricLoading(false);
            playerView.setLyricError("未获取到当前歌曲信息");
            return;
        }
        if (music.source == null) {
            playerView.setLyricLoading(false);
            playerView.setLyricError("当前歌曲无音源标识，无法拉取歌词");
            return;
        }
        // ★ 6 平台歌词统一入口（对齐原版 MusicSdkAggregator.getLyric）
        com.fongmi.android.tv.music.api.MusicLyricApi.getLyric(music,
            new com.fongmi.android.tv.music.api.MusicLyricApi.Callback() {
                @Override public void onResult(com.fongmi.android.tv.music.model.LyricInfo lyric) {
                    // ★ 歌词回调在 OkHttp 线程，必须切主线程操作 View（否则 render→removeAllViews 在 API 36 NPE）
                    runOnUiThread(() -> {
                        playerView.setLyricLoading(false);
                        playerView.setLyricError(null);
                        playerView.setLyric(lyric);
                        currentLyric = lyric;
                        lastBtLineIndex = -1;
                        pushBluetoothLine(player.getPosition());
                    });
                }
                @Override public void onError(String message) {
                    runOnUiThread(() -> {
                        playerView.setLyricLoading(false);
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
        // ★ 自绘底部 Sheet（对齐栖弦 PlaybackQueueSheet）：卡片行 + 封面 + 左滑移除 + 播放条动画
        com.fongmi.android.tv.music.ui.QueueSheet.show(this, player,
            new com.fongmi.android.tv.music.ui.QueueSheet.Callback() {
                @Override public void onSelect(int index) { playQueueItem(index); }
                @Override public void onRemove(int index) {
                    boolean removingCurrent = index == player.getQueueIndex();
                    boolean wasPlaying = player.isPlaying();
                    player.removeQueueEntry(index);
                    if (removingCurrent) {
                        int next = player.getQueueIndex();
                        if (next < 0) {
                            // 队列已空，已停止播放
                            com.fongmi.android.tv.utils.Notify.show("已从播放列表移除");
                        } else if (wasPlaying) {
                            // 移除当前曲且原本在播 → 切到下一首
                            playQueueItem(next);
                        } else {
                            // 暂停时保持暂停，只换当前曲
                            com.fongmi.android.tv.utils.Notify.show("已从播放列表移除");
                        }
                    } else {
                        com.fongmi.android.tv.utils.Notify.show("已从播放列表移除");
                    }
                }
            });
    }

    /** ★ 睡眠定时 Sheet（对齐栖弦 player_sleep_timer_sheet）：
     *  说明 + 胶囊预设 + 自定义 1-180 分钟 + 开启/重新计时 + 取消定时。 */
    private void showSleepSheet() {
        android.app.Dialog dialog = new android.app.Dialog(this,
            android.R.style.Theme_Translucent_NoTitleBar);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable bg =
            new android.graphics.drawable.GradientDrawable();
        bg.setColor(MusicTokens.SURFACE_CONTAINER);
        bg.setCornerRadii(new float[]{dp(28), dp(28), dp(28), dp(28), 0, 0, 0, 0});
        root.setBackground(bg);
        root.setPadding(dp(20), dp(14), dp(20), dp(16));

        TextView title = new TextView(this);
        title.setText("定时关闭音乐");
        title.setTextSize(20f);
        title.setTextColor(MusicTokens.ON_SURFACE);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.BOLD));
        root.addView(title, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView desc = new TextView(this);
        desc.setText("到时暂停播放，手动暂停不会停止计时。");
        desc.setTextSize(12f);
        desc.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(6);
        root.addView(desc, dlp);

        // 预设胶囊（两行自适应）
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.VERTICAL);
        int[] presets = {5, 10, 15, 30, 45, 60, 90};
        for (int i = 0; i < presets.length; i += 3) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int j = i; j < Math.min(i + 3, presets.length); j++) {
                final int minutes = presets[j];
                TextView chip = new TextView(this);
                chip.setText(minutes + " 分钟");
                chip.setTextSize(13f);
                chip.setTextColor(MusicTokens.ON_SURFACE);
                android.graphics.drawable.GradientDrawable cbg =
                    new android.graphics.drawable.GradientDrawable();
                cbg.setColor(MusicTokens.SURFACE_HIGH);
                cbg.setCornerRadius(dp(999));
                chip.setBackground(cbg);
                chip.setGravity(Gravity.CENTER);
                chip.setPadding(dp(16), dp(8), dp(16), dp(8));
                chip.setOnClickListener(v -> {
                    scheduleSleep(minutes);
                    dialog.dismiss();
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMargins(0, 0, dp(8), dp(8));
                row.addView(chip, lp);
            }
            chips.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        root.addView(chips, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 自定义 1-180
        LinearLayout custom = new LinearLayout(this);
        custom.setOrientation(LinearLayout.HORIZONTAL);
        custom.setGravity(Gravity.CENTER_VERTICAL);
        TextView cl = new TextView(this);
        cl.setText("自定义");
        cl.setTextSize(13f);
        cl.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        custom.addView(cl, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setHint("1-180");
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setSingleLine(true);
        input.setTextSize(14f);
        input.setTextColor(MusicTokens.ON_SURFACE);
        android.graphics.drawable.GradientDrawable ibg =
            new android.graphics.drawable.GradientDrawable();
        ibg.setColor(MusicTokens.SURFACE_HIGH);
        ibg.setCornerRadius(dp(12));
        input.setBackground(ibg);
        input.setPadding(dp(12), dp(8), dp(12), dp(8));
        custom.addView(input, new LinearLayout.LayoutParams(dp(96),
            ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView unit = new TextView(this);
        unit.setText("分钟");
        unit.setTextSize(13f);
        unit.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        custom.addView(unit, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = dp(4);
        root.addView(custom, clp);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView start = new TextView(this);
        start.setText(sleepRunnable == null ? "开启定时" : "重新计时");
        start.setTextSize(14f);
        start.setTextColor(MusicTokens.ON_PRIMARY);
        android.graphics.drawable.GradientDrawable sbg =
            new android.graphics.drawable.GradientDrawable();
        sbg.setColor(MusicTokens.PRIMARY);
        sbg.setCornerRadius(dp(999));
        start.setBackground(sbg);
        start.setGravity(Gravity.CENTER);
        start.setPadding(dp(18), dp(10), dp(18), dp(10));
        start.setOnClickListener(v -> {
            String raw = input.getText().toString().trim();
            int minutes;
            try { minutes = Integer.parseInt(raw); }
            catch (Exception e) { minutes = 0; }
            if (minutes < 1 || minutes > 180) {
                com.fongmi.android.tv.utils.Notify.show("请输入 1–180 之间的分钟数");
                return;
            }
            scheduleSleep(minutes);
            dialog.dismiss();
        });
        actions.addView(start, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView cancel = new TextView(this);
        cancel.setText("取消定时");
        cancel.setTextSize(14f);
        cancel.setTextColor(MusicTokens.PRIMARY);
        android.graphics.drawable.GradientDrawable cbg2 =
            new android.graphics.drawable.GradientDrawable();
        cbg2.setColor(MusicTokens.SURFACE_HIGH);
        cbg2.setCornerRadius(dp(999));
        cancel.setBackground(cbg2);
        cancel.setGravity(Gravity.CENTER);
        cancel.setPadding(dp(18), dp(10), dp(18), dp(10));
        cancel.setOnClickListener(v -> { cancelSleep(); dialog.dismiss(); });
        LinearLayout.LayoutParams clp2 = new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp2.leftMargin = dp(12);
        actions.addView(cancel, clp2);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = dp(16);
        root.addView(actions, alp);

        dialog.setContentView(root);
        android.view.Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dialog.show();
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

    /** ★ 播放器外观设置（对齐栖弦 player_appearance_settings）：主题模式 / 方形封面 / 歌词模糊 / 迷你歌词。 */
    private void showAppearanceSheet() {
        android.app.Dialog dialog = new android.app.Dialog(this,
            android.R.style.Theme_Translucent_NoTitleBar);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        android.graphics.drawable.GradientDrawable bg =
            new android.graphics.drawable.GradientDrawable();
        bg.setColor(MusicTokens.SURFACE_CONTAINER);
        bg.setCornerRadii(new float[]{dp(28), dp(28), dp(28), dp(28), 0, 0, 0, 0});
        root.setBackground(bg);
        root.setPadding(dp(20), dp(14), dp(20), dp(16));

        TextView title = new TextView(this);
        title.setText("播放器外观");
        title.setTextSize(20f);
        title.setTextColor(MusicTokens.ON_SURFACE);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.BOLD));
        root.addView(title, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final android.content.SharedPreferences prefs =
            getSharedPreferences("music_prefs", MODE_PRIVATE);

        // 主题模式
        LinearLayout themeRow = new LinearLayout(this);
        themeRow.setOrientation(LinearLayout.HORIZONTAL);
        themeRow.setGravity(Gravity.CENTER_VERTICAL);
        themeRow.setPadding(0, dp(16), 0, dp(10));
        TextView themeLabel = new TextView(this);
        themeLabel.setText("主题模式");
        themeLabel.setTextSize(15f);
        themeLabel.setTextColor(MusicTokens.ON_SURFACE);
        themeRow.addView(themeLabel, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView themeValue = new TextView(this);
        String mode = prefs.getString("theme_mode", "system");
        themeValue.setText("system".equals(mode) ? "跟随系统" : "light".equals(mode) ? "浅色" : "深色");
        themeValue.setTextSize(14f);
        themeValue.setTextColor(MusicTokens.PRIMARY);
        themeRow.addView(themeValue);
        root.addView(themeRow, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        themeRow.setOnClickListener(v -> {
            String[] labels = {"跟随系统", "浅色", "深色"};
            String[] codes = {"system", "light", "dark"};
            int cur = "system".equals(mode) ? 0 : "light".equals(mode) ? 1 : 2;
            new android.app.AlertDialog.Builder(this)
                .setTitle("主题模式")
                .setSingleChoiceItems(labels, cur, (d, w) -> {
                    prefs.edit().putString("theme_mode", codes[w]).apply();
                    com.fongmi.android.tv.music.ui.MusicTokens.applyThemeMode(codes[w]);
                    d.dismiss();
                    dialog.dismiss();
                    com.fongmi.android.tv.utils.Notify.show("主题模式：" + labels[w]);
                })
                .show();
        });

        // 方形封面
        addAppearanceSwitch(root, "方形专辑封面", "square_album_cover", false, prefs);
        // 关闭歌词模糊
        addAppearanceSwitch(root, "关闭歌词视图模糊", "lyric_view_blur_disabled", false, prefs);
        // 迷你歌词
        addAppearanceSwitch(root, "迷你歌词", "mini_lyrics", true, prefs);

        dialog.setContentView(root);
        android.view.Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(
                android.graphics.Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dialog.show();
    }

    private void addAppearanceSwitch(LinearLayout root, String label, String key,
                                     boolean def, android.content.SharedPreferences prefs) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(15f);
        t.setTextColor(MusicTokens.ON_SURFACE);
        row.addView(t, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        android.widget.Switch sw = new android.widget.Switch(this);
        sw.setChecked(prefs.getBoolean(key, def));
        row.addView(sw);
        row.setOnClickListener(v -> {
            boolean next = !sw.isChecked();
            sw.setChecked(next);
            prefs.edit().putBoolean(key, next).apply();
            if ("mini_lyrics".equals(key) && playerView != null) {
                playerView.setMiniLyricsEnabled(next);
            }
        });
        root.addView(row, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void showCoverSheet() {
        final MusicInfo music = player.getCurrentMusic();
        if (music == null) return;
        // ★ 自绘 Sheet（对齐栖弦 PlayerCoverActionsSheet）：3 项 + 禁用原因 + 外观/迷你歌词 + footer
        com.fongmi.android.tv.music.ui.CoverActionsSheet.show(this, music, isLoading(),
            new com.fongmi.android.tv.music.ui.CoverActionsSheet.Callback() {
                @Override public void onAddToPlaylist() { showAddToPlaylist(music); }
                @Override public void onDownload(com.fongmi.android.tv.music.model.Quality q) {
                    com.fongmi.android.tv.music.download.MusicDownloader.download(music, q);
                }
                @Override public void onQuality(com.fongmi.android.tv.music.model.Quality q) {
                    // ★ 保留进度重播（对齐栖弦 switchQuality）
                    long pos = player.getPosition();
                    com.fongmi.android.tv.music.play.MusicPlayback.playWithQuality(
                        MusicPlayActivity.this, music, q, () -> {
                            String pic = music.meta != null && music.meta.picUrl != null
                                ? music.meta.picUrl : null;
                            String album = music.meta != null ? music.meta.albumName : null;
                            playerView.setTrack(pic, music.name, music.singer, album);
                            player.seekTo(pos);
                            loadLyric();
                            com.fongmi.android.tv.utils.Notify.show(
                                "已切换音质");
                        });
                }
                @Override public void onAppearance() { showAppearanceSheet(); }
                @Override public void onMiniLyrics(boolean enabled) {
                    com.fongmi.android.tv.music.store.MusicSettings.get(
                        MusicPlayActivity.this).raw().edit().putBoolean("mini_lyrics", enabled);
                    playerView.setMiniLyricsEnabled(enabled);
                    com.fongmi.android.tv.utils.Notify.show(
                        enabled ? "已开启迷你歌词" : "已关闭迷你歌词");
                }
            });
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
