package com.fongmi.android.tv.music.play;

import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.Uri;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.os.Build;
import androidx.core.app.NotificationCompat;
import androidx.media.app.NotificationCompat.MediaStyle;
import com.fongmi.android.tv.R;

import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;

import com.fongmi.android.tv.App;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ★ 音乐播放引擎（ExoPlayer 单例，对标 CyShineMusic player_audio_handler）。
 * 播放/暂停/seek/进度/状态回调；headers（平台 Referer/UA）经 RequestMetadata extras；
 * 队列 + 播放模式（sequence 顺序 / shuffle 随机 / repeatOne 单曲循环）。
 */
public final class MusicPlayer {

    public enum Mode { SEQUENCE, SHUFFLE, REPEAT_ONE }

    public interface Listener {
        void onPosition(long positionMs, long durationMs);
        void onState(boolean playing, boolean loading, boolean ended);
        void onTrack(String title, String artist);
        void onError(String message);
        void onQueueChanged();
        void onModeChanged(Mode mode);
    }

    private static MusicPlayer instance;

    public static synchronized MusicPlayer get() {
        if (instance == null) instance = new MusicPlayer();
        return instance;
    }

    private final ExoPlayer player;
    private androidx.media3.datasource.okhttp.OkHttpDataSource.Factory httpFactory;
    private android.support.v4.media.session.MediaSessionCompat mediaSession;
    private String btTitle = "", btArtist = "", btLine = "", btFullLyric = "";
    private boolean btLineEnabled, btFullEnabled;
    // ★ 媒体通知栏（对齐栖弦 player_audio_handler：channel 音乐播放 + 3 键 [prev, playPause, next]）
    private static final String NOTIF_CHANNEL = "com.auremedia.music.channel.audio_playback";
    private static final int NOTIF_ID = 101;
    private BroadcastReceiver notifReceiver;
    private final java.util.concurrent.CopyOnWriteArrayList<Listener> listeners =
        new java.util.concurrent.CopyOnWriteArrayList<>();
    private com.fongmi.android.tv.music.model.MusicInfo currentMusic;
    private long lastPosition;
    private final List<com.fongmi.android.tv.music.model.MusicInfo> queue = new ArrayList<>();
    private int queueIndex = -1;
    private Mode mode = Mode.SEQUENCE;
    // ★ 定时关闭（sleep_timer_min）
    private final android.os.Handler sleepHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private long sleepStartMs;
    private long sleepDurationMs;

    // ★ 错误恢复（对齐 CyShineMusic _handlePlaybackError / _scheduleNetworkResume / _armStallRecovery）
    private Runnable retryCallback;                 // 重新解析当前曲目（MusicPlayback 注入）
    private final android.os.Handler retryHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable networkRetryRunnable;
    private int consecutiveFailures;                 // 连续失败计数（跳曲/停止预算）
    private boolean networkWait;                     // 是否在等网络恢复
    private long stallStartMs;                       // 缓冲开始（卡顿恢复）
    private boolean stallSoftRecovered;              // 本曲是否已软恢复过
    private final android.os.Handler stallHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable stallRunnable;                  // 12s 卡顿定时器
    private String lastErrorMsg;
    private ConnectivityManager connectivityManager;
    private ConnectivityManager.NetworkCallback networkCallback;
    private boolean networkRegistered;

    private MusicPlayer() {
        boolean allowMix = com.fongmi.android.tv.music.store.MusicSettings.get(App.get()).allowMix();
        androidx.media3.common.AudioAttributes.Builder aa = new androidx.media3.common.AudioAttributes.Builder()
            .setUsage(androidx.media3.common.C.USAGE_MEDIA)
            .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MUSIC);
        if (allowMix) aa.setAllowedCapturePolicy(android.media.AudioAttributes.ALLOW_CAPTURE_BY_ALL);
        httpFactory =
            new androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(com.github.catvod.net.OkHttp.player());
        // ★ 双源：http/https 走 OkHttp（可带 Referer/UA），content:// 与 file:// 走默认源。
        // 单源构造器 new DefaultMediaSourceFactory(httpFactory) 只处理 http —— 本地歌曲 content:// 会播不起。
        player = new ExoPlayer.Builder(App.get())
            .setAudioAttributes(aa.build(), true)
            .setMediaSourceFactory(new androidx.media3.exoplayer.source.DefaultMediaSourceFactory(
                new androidx.media3.datasource.DefaultDataSource.Factory(App.get(), httpFactory),
                new androidx.media3.extractor.DefaultExtractorsFactory()))
            .build();
        player.addListener(new Player.Listener() {
            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                for (Listener l : listeners) l.onState(isPlaying, false, false);
                refreshMediaNotification();
            }

            @Override
            public void onPlaybackStateChanged(int state) {
                boolean loading = state == Player.STATE_BUFFERING;
                boolean ended = state == Player.STATE_ENDED;
                for (Listener l : listeners) l.onState(player.isPlaying(), loading, ended);
                // ★ 卡顿恢复（对齐 _armStallRecovery）：播放中进入 buffering 起 12s 定时器，
                // 超时先软恢复（pause+play），二次卡顿则走重试链。
                // 修复：原判定写在 onPlaybackStateChanged 内，该回调仅状态跳变触发，无定时器
                // 驱动 → 进入 buffering 后若无新状态变化，stallStartMs 永不再被检查（死代码）。
                if (loading && player.isPlaying()) {
                    if (stallStartMs == 0) {
                        stallStartMs = System.currentTimeMillis();
                        armStallRecovery();
                    }
                } else if (!loading) {
                    cancelStallRecovery();
                    stallSoftRecovered = false;
                }
                if (ended) advance();
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                // ★ 音频输出设备失败（对齐栖弦 outputFailure 文案）
                if (isAudioOutputError(error)) {
                    handlePlaybackFailure("音频输出设备不可用，已暂停播放", false);
                    return;
                }
                handlePlaybackFailure(
                    error.getMessage() == null ? "播放失败" : error.getMessage(),
                    isNetworkError(error));
            }
        });
        // 蓝牙歌词 MediaSessionCompat（androidx.media，推 android.media.metadata.LYRICS）
        try {
            // ★ 媒体键由 manifest 里声明的 MediaButtonReceiver 接收（support 版
            //   MediaSessionCompat 没有 3 参构造，不能显式传 receiver）。
            mediaSession = new android.support.v4.media.session.MediaSessionCompat(
                App.get(), "AureMediaMusic");
            mediaSession.setActive(true);
        } catch (Throwable ignored) { }
        setupMediaNotification();
    }

    /** ★ 媒体通知栏：channel + 3 键广播接收器（对齐栖弦 notification）。 */
    private void setupMediaNotification() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel ch = new NotificationChannel(NOTIF_CHANNEL,
                    "音乐播放", NotificationManager.IMPORTANCE_LOW);
                ch.setDescription("显示正在播放的歌曲和媒体控制");
                ((NotificationManager) App.get().getSystemService(Context.NOTIFICATION_SERVICE))
                    .createNotificationChannel(ch);
            }
            if (notifReceiver == null) {
                notifReceiver = new BroadcastReceiver() {
                    @Override public void onReceive(Context context, Intent intent) {
                        String action = intent.getAction();
                        if ("auremedia.music.prev".equals(action)) playPrevious();
                        else if ("auremedia.music.toggle".equals(action)) toggle();
                        else if ("auremedia.music.next".equals(action)) playNext();
                    }
                };
                IntentFilter f = new IntentFilter();
                f.addAction("auremedia.music.prev");
                f.addAction("auremedia.music.toggle");
                f.addAction("auremedia.music.next");
                if (Build.VERSION.SDK_INT >= 33) {
                    App.get().registerReceiver(notifReceiver, f, Context.RECEIVER_NOT_EXPORTED);
                } else {
                    App.get().registerReceiver(notifReceiver, f);
                }
            }
        } catch (Throwable ignored) { }
    }

    /** 通知栏 PendingIntent（3 键）。 */
    private PendingIntent notifIntent(String action, int requestCode) {
        Intent i = new Intent(action);
        i.setPackage(App.get().getPackageName());
        return PendingIntent.getBroadcast(App.get(), requestCode, i,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** ★ 更新媒体通知栏（title/artist/playing）。 */
    public void updateMediaNotification(String title, String artist, boolean playing) {
        try {
            if (mediaSession == null) return;
            String t = title == null || title.trim().isEmpty() ? "未知歌曲" : title.trim();
            String a = artist == null || artist.trim().isEmpty() ? "未知歌手" : artist.trim();
            android.support.v4.media.MediaMetadataCompat.Builder meta =
                new android.support.v4.media.MediaMetadataCompat.Builder()
                    .putString(android.support.v4.media.MediaMetadataCompat.METADATA_KEY_TITLE, t)
                    .putString(android.support.v4.media.MediaMetadataCompat.METADATA_KEY_ARTIST, a);
            mediaSession.setMetadata(meta.build());
            int playIcon = playing ? R.drawable.ic_notification_pause : R.drawable.ic_notification_play;
            String playLabel = playing ? "暂停" : "播放";
            NotificationCompat.Action prev = new NotificationCompat.Action(
                R.drawable.ic_notification_prev, "上一首", notifIntent("auremedia.music.prev", 1));
            NotificationCompat.Action play = new NotificationCompat.Action(
                playIcon, playLabel, notifIntent("auremedia.music.toggle", 2));
            NotificationCompat.Action next = new NotificationCompat.Action(
                R.drawable.ic_notification_next, "下一首", notifIntent("auremedia.music.next", 3));
            Notification notification = new NotificationCompat.Builder(App.get(), NOTIF_CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(t)
                .setContentText(a)
                .setOngoing(playing)
                .setOnlyAlertOnce(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                .addAction(prev).addAction(play).addAction(next)
                .setStyle(new MediaStyle()
                    .setMediaSession(mediaSession.getSessionToken())
                    .setShowActionsInCompactView(0, 1, 2))
                .build();
            ((NotificationManager) App.get().getSystemService(Context.NOTIFICATION_SERVICE))
                .notify(NOTIF_ID, notification);
        } catch (Throwable ignored) { }
    }

    /** ★ 移除媒体通知栏。 */
    public void hideMediaNotification() {
        try {
            ((NotificationManager) App.get().getSystemService(Context.NOTIFICATION_SERVICE))
                .cancel(NOTIF_ID);
        } catch (Throwable ignored) { }
    }

    /** 蓝牙歌词元数据更新（对齐原版 BluetoothLyricMetadataCoordinator）。 */
    public void updateBluetoothMetadata(String title, String artist, String activeLine,
                                        String fullLyric, boolean lineEnabled, boolean fullEnabled) {
        if (mediaSession == null) return;
        btTitle = title == null ? "" : title;
        btArtist = artist == null ? "" : artist;
        btLine = activeLine == null ? "" : activeLine;
        btFullLyric = fullLyric == null ? "" : fullLyric;
        btLineEnabled = lineEnabled;
        btFullEnabled = fullEnabled;
        boolean showLine = btLineEnabled && !btLine.isEmpty();
        android.support.v4.media.MediaMetadataCompat.Builder b = new android.support.v4.media.MediaMetadataCompat.Builder();
        if (showLine) {
            b.putString(android.support.v4.media.MediaMetadataCompat.METADATA_KEY_TITLE, btLine);
            b.putString(android.support.v4.media.MediaMetadataCompat.METADATA_KEY_ARTIST, btTitle + " - " + btArtist);
        } else {
            b.putString(android.support.v4.media.MediaMetadataCompat.METADATA_KEY_TITLE, btTitle);
            b.putString(android.support.v4.media.MediaMetadataCompat.METADATA_KEY_ARTIST, btArtist);
        }
        if (btFullEnabled && !btFullLyric.isEmpty()) {
            b.putString("android.media.metadata.LYRICS", btFullLyric);
        }
        mediaSession.setMetadata(b.build());
    }

    public void setListener(Listener listener) {
        this.listeners.clear();
        if (listener != null) this.listeners.add(listener);
    }

    public void addListener(Listener listener) {
        if (listener != null) {
            this.listeners.addIfAbsent(listener);
            // ★ 进度轮询自驱动：此前只有 MusicPlayActivity 调 pollPosition，
            // 迷你条所在的主界面 MusicActivity 无人驱动 → 迷你进度环不动、切歌后残留旧进度。
            ensurePolling();
        }
    }

    /** ★ 引擎自驱动进度轮询（250ms，比宿主 500ms 更密，进度环连续流动不跳变）。 */
    private void ensurePolling() {
        if (polling) return;
        polling = true;
        pollHandler.post(pollTick);
    }

    private final android.os.Handler pollHandler =
        new android.os.Handler(android.os.Looper.getMainLooper());
    private boolean polling;
    // ★ 用匿名 Runnable 类而非 lambda：lambda 字段初始化器里引用自身字段会报
    // self-reference in initializer；匿名类体里 this 指类实例，合法。
    private final Runnable pollTick = new Runnable() {
        @Override public void run() {
            pollPosition();
            pollHandler.postDelayed(this, 250);
        }
    };

    /**
     * ★ 队列自动推进（智能过渡 groove_shift 接通）。
     * 统一走 {@link #nextIndex()}：随机模式随机、单曲循环回到当前、顺序模式到末尾停止。
     * 修复此前随机模式手动切歌随机 / 自动切歌顺序的不一致。
     */
    public void advance() {
        if (queueIndex < 0 || queue.isEmpty()) return;
        int next = nextIndex();
        if (next < 0) return; // 队列耗尽 → 静默停止
        com.fongmi.android.tv.music.model.MusicInfo song = queue.get(next);
        queueIndex = next;
        for (Listener l : listeners) l.onQueueChanged();
        saveQueue();
        com.fongmi.android.tv.music.play.MusicPlayback.play(
            com.fongmi.android.tv.App.get(), song, null);
    }

    /** ★ 通知栏「下一首」（手动，队列耗尽时不动作）。 */
    public void playNext() { advance(); }

    /** ★ 通知栏「上一首」（无上一首时重播当前）。 */
    public void playPrevious() {
        if (queueIndex < 0 || queue.isEmpty()) return;
        int prev = prevIndex();
        if (prev < 0) { player.seekTo(0); player.play(); return; }
        com.fongmi.android.tv.music.model.MusicInfo song = queue.get(prev);
        queueIndex = prev;
        for (Listener l : listeners) l.onQueueChanged();
        saveQueue();
        com.fongmi.android.tv.music.play.MusicPlayback.play(
            com.fongmi.android.tv.App.get(), song, null);
    }

    /** ★ 定时关闭：minutes 分钟后暂停播放（0=取消）。 */
    public void startSleepTimer(int minutes) {
        sleepHandler.removeCallbacksAndMessages(null);
        if (minutes <= 0) { sleepDurationMs = 0; sleepStartMs = 0; return; }
        sleepStartMs = System.currentTimeMillis();
        sleepDurationMs = minutes * 60_000L;
        sleepHandler.postDelayed(() -> {
            sleepDurationMs = 0; sleepStartMs = 0;
            try { player.pause(); } catch (Throwable ignored) { }
            com.fongmi.android.tv.music.MusicDiag.playbackError("sleep timer reached");
        }, sleepDurationMs);
    }

    /** 定时关闭剩余毫秒（0=未开启）。 */
    public long sleepRemainingMs() {
        if (sleepDurationMs <= 0) return 0;
        long left = sleepDurationMs - (System.currentTimeMillis() - sleepStartMs);
        return left > 0 ? left : 0;
    }

    public void removeListener(Listener listener) {
        if (listener != null) this.listeners.remove(listener);
    }

    // ---- 队列 ----

    /** 设置队列（点单曲时 [song]；点播放全部时全部列表）。 */
    public void setQueue(List<com.fongmi.android.tv.music.model.MusicInfo> songs, int startIndex) {
        queue.clear();
        if (songs != null) queue.addAll(songs);
        queueIndex = (songs != null && !songs.isEmpty()) ? Math.max(0, startIndex) : -1;
        for (Listener l : listeners) l.onQueueChanged();
        saveQueue();
    }

    // ---- 队列持久化（★ 用户要求：重启后播放歌单不丢/不重置） ----

    private static final String QUEUE_PREFS = "music_prefs";
    private static final String QUEUE_KEY = "play_queue";
    private static final String QUEUE_INDEX_KEY = "play_queue_index";

    /** 持久化当前队列 + 索引。setQueue/advance/playPrevious 自动调用。 */
    public void saveQueue() {
        try {
            org.json.JSONArray arr = new org.json.JSONArray();
            for (com.fongmi.android.tv.music.model.MusicInfo m : queue) {
                org.json.JSONObject o = new org.json.JSONObject();
                if (m.raw != null) o = mapToJson(m.raw);
                o.put("id", m.id == null ? "" : m.id);
                o.put("name", m.name == null ? "" : m.name);
                o.put("singer", m.singer == null ? "" : m.singer);
                o.put("source", m.source == null ? "" : m.source.getCode());
                arr.put(o);
            }
            App.get().getSharedPreferences(QUEUE_PREFS, Context.MODE_PRIVATE).edit()
                .putString(QUEUE_KEY, arr.toString())
                .putInt(QUEUE_INDEX_KEY, queueIndex).apply();
        } catch (Exception ignored) { }
    }

    /** 恢复上次队列（App 启动时调用；只恢复队列不自动播放）。 */
    public void restoreQueue() {
        try {
            String raw = App.get().getSharedPreferences(QUEUE_PREFS, Context.MODE_PRIVATE)
                .getString(QUEUE_KEY, null);
            if (raw == null || raw.isEmpty()) return;
            org.json.JSONArray arr = new org.json.JSONArray(raw);
            List<com.fongmi.android.tv.music.model.MusicInfo> list = new java.util.ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                org.json.JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                list.add(com.fongmi.android.tv.music.model.MusicInfo.fromMap(jsonToMap(o)));
            }
            if (list.isEmpty()) return;
            int idx = App.get().getSharedPreferences(QUEUE_PREFS, Context.MODE_PRIVATE)
                .getInt(QUEUE_INDEX_KEY, 0);
            setQueue(list, idx);
        } catch (Exception ignored) { }
    }

    private static org.json.JSONObject mapToJson(Map<String, Object> map) {
        org.json.JSONObject o = new org.json.JSONObject();
        if (map == null) return o;
        for (Map.Entry<String, Object> e : map.entrySet()) {
            try {
                Object v = e.getValue();
                if (v instanceof Map) o.put(e.getKey(), mapToJson((Map<String, Object>) v));
                else if (v instanceof List) o.put(e.getKey(), listToJson((List<Object>) v));
                else o.put(e.getKey(), v);
            } catch (Exception ignored) { }
        }
        return o;
    }

    private static org.json.JSONArray listToJson(List<Object> list) {
        org.json.JSONArray a = new org.json.JSONArray();
        if (list == null) return a;
        for (Object v : list) {
            try {
                if (v instanceof Map) a.put(mapToJson((Map<String, Object>) v));
                else if (v instanceof List) a.put(listToJson((List<Object>) v));
                else a.put(v);
            } catch (Exception ignored) { }
        }
        return a;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> jsonToMap(org.json.JSONObject o) {
        Map<String, Object> m = new java.util.HashMap<>();
        if (o == null) return m;
        java.util.Iterator<String> it = o.keys();
        while (it.hasNext()) {
            String k = it.next();
            try {
                Object v = o.get(k);
                if (v instanceof org.json.JSONObject) m.put(k, jsonToMap((org.json.JSONObject) v));
                else if (v instanceof org.json.JSONArray) m.put(k, jsonToList((org.json.JSONArray) v));
                else m.put(k, v);
            } catch (Exception ignored) { }
        }
        return m;
    }

    private static List<Object> jsonToList(org.json.JSONArray a) {
        List<Object> l = new java.util.ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            try {
                Object v = a.get(i);
                if (v instanceof org.json.JSONObject) l.add(jsonToMap((org.json.JSONObject) v));
                else if (v instanceof org.json.JSONArray) l.add(jsonToList((org.json.JSONArray) v));
                else l.add(v);
            } catch (Exception ignored) { }
        }
        return l;
    }

    /** 将歌曲加入队列末尾。 */
    public void addToQueue(com.fongmi.android.tv.music.model.MusicInfo song) {
        queue.add(song);
        for (Listener l : listeners) l.onQueueChanged();
    }

    /**
     * ★ 从队列移除指定下标（对齐栖弦 removeQueueEntry，
     * player_controller.dart:1289-1331）。
     *
     * - 移除非当前曲：queueIndex 前移，继续播放不变
     * - 移除当前曲：切到下一首可播项；队列空则停止播放（queueIndex=-1）
     * - 暂停时移除当前曲：只换 index，不自动开播（保持暂停）
     */
    public void removeQueueEntry(int index) {
        if (index < 0 || index >= queue.size()) return;
        boolean removedCurrent = index == queueIndex;
        queue.remove(index);
        if (queue.isEmpty()) {
            queueIndex = -1;
            // 移除最后一首 → 停止播放（对齐栖弦 _stopRemovedTrack）
            try { player.stop(); } catch (Throwable ignored) { }
        } else if (index < queueIndex) {
            queueIndex--;
        } else if (removedCurrent) {
            // 切到下一首（越界回 0）；是否真正开播由调用方按原播放态决定
            queueIndex = queueIndex >= queue.size() ? 0 : queueIndex;
        }
        for (Listener l : listeners) l.onQueueChanged();
    }

    public List<com.fongmi.android.tv.music.model.MusicInfo> getQueue() {
        return queue;
    }

    public int getQueueIndex() {
        return queueIndex;
    }

    public void setQueueIndex(int index) {
        this.queueIndex = index;
        for (Listener l : listeners) l.onQueueChanged();
    }

    public Mode getMode() {
        return mode;
    }

    /**
     * 循环切换播放模式：顺序 → 随机 → 单曲循环 → 顺序。
     * ★ 三态对齐栖弦 PlayerPlaybackMode（player_controller.dart:1624-1631），
     *   无「全部循环」——顺序模式播完列表回到 0（见 nextIndex）。
     */
    public Mode cycleMode() {
        switch (mode) {
            case SEQUENCE: mode = Mode.SHUFFLE; break;
            case SHUFFLE: mode = Mode.REPEAT_ONE; break;
            default: mode = Mode.SEQUENCE; break;
        }
        for (Listener l : listeners) l.onModeChanged(mode);
        return mode;
    }

    /** 计算下一首队列下标（-1 表示无）。shuffle 随机、repeatOne 留在当前。 */
    public int nextIndex() {
        if (queue.isEmpty() || queueIndex < 0) return -1;
        if (mode == Mode.REPEAT_ONE) return queueIndex;
        if (mode == Mode.SHUFFLE) {
            if (queue.size() <= 1) return queueIndex;
            int r = (int) (Math.random() * queue.size());
            // ★ 智能过渡（groove_shift，设置项文案「智能过渡」）：随机模式避免立即连播当前曲
            if (com.fongmi.android.tv.music.store.MusicSettings
                .get(com.fongmi.android.tv.App.get()).grooveShift()
                && r == queueIndex) r = (r + 1) % queue.size();
            return r;
        }
        int next = queueIndex + 1;
        // ★ 顺序模式播完列表回到 0（对齐栖弦 `_queueIndex+1<len ? +1 : 0`，
        //   player_controller.dart:1888）；栖弦三态无「全部循环」。
        return next < queue.size() ? next : 0;
    }

    /** 计算上一首队列下标（-1 表示无）。 */
    public int prevIndex() {
        if (queue.isEmpty() || queueIndex < 0) return -1;
        if (mode == Mode.REPEAT_ONE) return queueIndex;
        int prev = queueIndex - 1;
        // ★ 越过列表头回到末尾（对齐栖弦 `_queueIndex>0 ? -1 : len-1`，
        //   player_controller.dart:1866）
        return prev < 0 ? queue.size() - 1 : prev;
    }

    public void play(String url, Map<String, String> headers, String title, String artist) {
        play(url, headers, title, artist, null);
    }

    public void play(String url, Map<String, String> headers, String title, String artist,
                     com.fongmi.android.tv.music.model.MusicInfo musicInfo) {
        this.currentMusic = musicInfo;
        Map<String, String> safeHeaders = headers == null ? new HashMap<>() : headers;
        try { httpFactory.setDefaultRequestProperties(safeHeaders); } catch (Throwable ignored) { }
        MediaItem item = new MediaItem.Builder()
            .setUri(Uri.parse(url))
            .setMediaMetadata(new androidx.media3.common.MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .build())
            .build();
        // ★ 播放埋点：header 数量是定位 403/Referer 缺失的关键线索
        com.fongmi.android.tv.music.MusicDiag.playbackStart(title, safeHeaders.size());
        player.setMediaItem(item);
        player.prepare();
        player.play();
        for (Listener l : listeners) l.onTrack(title, artist);
        updateMediaNotification(title, artist, true);
    }

    /** ★ 通知栏刷新（当前曲目 + 播放态）。 */
    private void refreshMediaNotification() {
        if (currentMusic == null) return;
        updateMediaNotification(currentMusic.name, currentMusic.singer, player.isPlaying());
    }

    public com.fongmi.android.tv.music.model.MusicInfo getCurrentMusic() {
        return currentMusic;
    }

    public void toggle() {
        if (player.isPlaying()) player.pause();
        else player.play();
    }

    public void seekTo(long positionMs) {
        player.seekTo(positionMs);
    }

    public void seekToRelative(long deltaMs) {
        player.seekTo(player.getCurrentPosition() + deltaMs);
    }

    public long getPosition() {
        return player.getCurrentPosition();
    }

    public long getDuration() {
        long duration = player.getDuration();
        return duration <= 0 ? 0 : duration;
    }

    public boolean isPlaying() {
        return player.isPlaying();
    }

    public boolean hasTrack() {
        return player.getCurrentMediaItem() != null;
    }

    /** 宿主驱动进度轮询（每 500ms）。播放真正前进时重置失败预算。 */
    public void pollPosition() {
        long position = getPosition();
        if (position > lastPosition && player.isPlaying()) {
            resetFailureBudget();
        }
        if (position != lastPosition) {
            lastPosition = position;
            for (Listener l : listeners) l.onPosition(position, getDuration());
        }
    }

    public void release() {
        player.release();
    }

    // ---- 错误恢复（对齐 CyShineMusic） ----

    /** 供 MusicPlayback 注入：重新解析当前曲目（换源/降质/URL 刷新）。 */
    public void setRetryCallback(Runnable callback) {
        this.retryCallback = callback;
    }

    /**
     * ★ 连续换源失败预算（对齐栖弦 _maxConsecutiveSourceFailureSkips = 10，
     * player_controller.dart:51）：连续 10 首仍无法播放则暂停。
     */
    private static final int MAX_CONSECUTIVE_SOURCE_FAILURE_SKIPS = 10;

    private void handlePlaybackFailure(String msg, boolean network) {
        consecutiveFailures++;
        lastErrorMsg = msg;
        String full = msg + " [network=" + network + ", failures=" + consecutiveFailures + "]";
        com.fongmi.android.tv.music.MusicDiag.playbackError(full);
        for (Listener l : listeners) l.onError(msg);
        if (network) {
            // ★ 网络错误：停留本曲，15s 重试 + 网络恢复续播（对齐 _scheduleNetworkResume）。
            //   自动播放场景下用「恢复后将自动继续播放」，避免提示反复打扰
            //   （对齐栖弦 player_controller.dart:787-789）。
            String netMsg = autoPlayOnNetworkWait
                ? "网络不可用，恢复后将自动继续播放"
                : "网络不可用，请检查网络后重试";
            lastErrorMsg = netMsg;
            for (Listener l : listeners) l.onError(netMsg);
            networkWait = true;
            scheduleNetworkRetry();
            startNetworkMonitoring();
            return;
        }
        // ★ 连续换源失败达预算 → 暂停（对齐栖弦「连续切换 10 首歌曲仍无法播放，已暂停」）
        if (consecutiveFailures >= MAX_CONSECUTIVE_SOURCE_FAILURE_SKIPS) {
            stopNetworkMonitoring();
            String limit = "连续切换 " + MAX_CONSECUTIVE_SOURCE_FAILURE_SKIPS
                + " 首歌曲仍无法播放，已暂停";
            lastErrorMsg = limit;
            for (Listener l : listeners) l.onError(limit);
            if (player != null) player.pause();
            return;
        }
        // 非网络错误：预算内重新解析（换源/降质），否则停止并提示
        if (retryCallback != null) {
            retryCallback.run();
        } else {
            stopNetworkMonitoring();
            com.fongmi.android.tv.utils.Notify.show(msg + "（已重试 " + consecutiveFailures + " 次）");
        }
    }

    /** ★ 是否在等网络恢复期间自动续播（决定网络提示文案）。 */
    private boolean autoPlayOnNetworkWait = true;

    private void retryPlayback() {
        networkWait = false;
        if (retryCallback != null) {
            retryCallback.run();
        } else {
            try { player.prepare(); player.play(); } catch (Throwable ignored) { }
        }
    }

    private void scheduleNetworkRetry() {
        retryHandler.removeCallbacks(networkRetryRunnable);
        networkRetryRunnable = () -> {
            if (isNetworkAvailable()) {
                retryPlayback();
            } else {
                scheduleNetworkRetry();
            }
        };
        retryHandler.postDelayed(networkRetryRunnable, 15000);
    }

    private void startNetworkMonitoring() {
        if (networkRegistered) return;
        try {
            if (connectivityManager == null) {
                connectivityManager = (ConnectivityManager) App.get().getSystemService(
                    android.content.Context.CONNECTIVITY_SERVICE);
            }
            if (connectivityManager == null) return;
            networkCallback = new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(Network network) {
                    // 网络恢复 → 续播
                    retryHandler.post(() -> {
                        if (networkWait) retryPlayback();
                        stopNetworkMonitoring();
                    });
                }
            };
            NetworkRequest request = new NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                .build();
            connectivityManager.registerNetworkCallback(request, networkCallback);
            networkRegistered = true;
        } catch (Throwable ignored) { }
    }

    private void stopNetworkMonitoring() {
        try {
            if (networkRegistered && connectivityManager != null && networkCallback != null) {
                connectivityManager.unregisterNetworkCallback(networkCallback);
            }
        } catch (Throwable ignored) { }
        networkRegistered = false;
        networkCallback = null;
    }

    private boolean isNetworkAvailable() {
        try {
            if (connectivityManager == null) {
                connectivityManager = (ConnectivityManager) App.get().getSystemService(
                    android.content.Context.CONNECTIVITY_SERVICE);
            }
            if (connectivityManager == null) return false;
            Network network = connectivityManager.getActiveNetwork();
            if (network == null) return false;
            NetworkCapabilities caps = connectivityManager.getNetworkCapabilities(network);
            return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        } catch (Throwable t) {
            return false;
        }
    }

    /** ExoPlayer 错误是否音频输出设备类（对齐栖弦 outputFailure）。 */
    private boolean isAudioOutputError(PlaybackException error) {
        int code = error.errorCode;
        return code == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED
            || code == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED;
    }

    /** ExoPlayer 错误是否网络类（对齐 _networkFailurePattern / BASS noNetwork/timeout）。 */
    private boolean isNetworkError(PlaybackException error) {
        int code = error.errorCode;
        if (code == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
            || code == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
            || code == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
            || code == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND
            || code == PlaybackException.ERROR_CODE_IO_UNSPECIFIED) {
            return true;
        }
        String m = error.getMessage() == null ? "" : error.getMessage().toLowerCase();
        return m.contains("failed to connect") || m.contains("network is unreachable")
            || m.contains("timeout") || m.contains("timed out") || m.contains("unreachable")
            || m.contains("refused") || m.contains("no route to host") || m.contains("unknownhost");
    }

    /** ★ 卡顿恢复定时器：进 buffering 起 12s 检查，超时先软恢复，二次卡顿走重试链。 */
    private void armStallRecovery() {
        if (stallRunnable != null) stallHandler.removeCallbacks(stallRunnable);
        stallRunnable = () -> {
            if (!player.isPlaying()) return; // 已恢复/已停止，无需处理
            if (!stallSoftRecovered) {
                stallSoftRecovered = true;
                com.fongmi.android.tv.music.MusicDiag.playbackError("stall recovery (soft)");
                try { player.pause(); } catch (Throwable ignored) { }
                try { player.play(); } catch (Throwable ignored) { }
                armStallRecovery(); // 软恢复后继续监控，等待可能的二次卡顿
            } else {
                // 二次卡顿 → 交给重试链（网络错误停留本曲等待，其余重新解析）
                stallSoftRecovered = false;
                handlePlaybackFailure("播放卡顿，尝试切换音源", true);
            }
        };
        stallHandler.postDelayed(stallRunnable, 12000);
    }

    /** 退出 buffering 时取消卡顿定时器。 */
    private void cancelStallRecovery() {
        if (stallRunnable != null) stallHandler.removeCallbacks(stallRunnable);
        stallRunnable = null;
        stallStartMs = 0;
    }

    /** 重置连续失败预算（播放真正前进时调用，对齐 _recordPlaybackProgress）。 */
    public void resetFailureBudget() {
        consecutiveFailures = 0;
        networkWait = false;
        stopNetworkMonitoring();
    }
}
