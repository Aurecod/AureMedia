package com.fongmi.android.tv.music.play;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;

import com.fongmi.android.tv.music.api.MusicApi;
import com.fongmi.android.tv.music.api.MusicHttp;
import com.fongmi.android.tv.music.model.MusicSong;
import com.fongmi.android.tv.player.PlayerHelper;
import com.fongmi.android.tv.music.store.MusicLibStore;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 音乐播放引擎 —— ExoPlayer 单例，跨页面存活（切到主页/资料库不停播）。
 * 播放模式对齐 am-4u2：list（列表循环）/ single（单曲）/ shuffle（随机）。
 */
public final class MusicPlayer {

    public static final int MODE_LIST = 0;
    public static final int MODE_SINGLE = 1;
    public static final int MODE_SHUFFLE = 2;

    public interface Listener {
        /** 当前歌曲变化（song 为 null 表示停止） */
        void onSong(MusicSong song, boolean playing);

        /** 进度回调（posMs, durMs） */
        void onProgress(long posMs, long durMs);

        /** 播放出错 */
        void onError(String message);
    }

    private static volatile MusicPlayer sInstance;

    private final Handler main = new Handler(Looper.getMainLooper());
    private ExoPlayer exo;
    private Listener listener;
    private final List<MusicSong> queue = new ArrayList<>();
    private int index = -1;
    private MusicSong current;
    private boolean playing;
    private String pendingId;
    private int mode = MODE_LIST;
    private boolean resolving;
    private final Random random = new Random();

    private MusicPlayer() { }

    public static MusicPlayer get() {
        if (sInstance == null) {
            synchronized (MusicPlayer.class) {
                if (sInstance == null) sInstance = new MusicPlayer();
            }
        }
        return sInstance;
    }

    public void setListener(Listener l) {
        this.listener = l;
    }

    private ExoPlayer player() {
        if (exo == null) {
            Context ctx = sInstance.context;
            exo = new ExoPlayer.Builder(ctx).build();
            exo.addListener(new Player.Listener() {
                @Override
                public void onPlaybackStateChanged(int state) {
                    if (state == Player.STATE_ENDED) {
                        // 列表末尾 → 循环回首；单曲 → 重播
                        if (mode == MODE_SINGLE) {
                            play(ctx(), current, queue, index);
                        } else if (!queue.isEmpty()) {
                            playAt((index + 1) % queue.size());
                        }
                    }
                }

                @Override
                public void onPlayerError(PlaybackException e) {
                    if (listener != null) listener.onError("播放失败：" + e.getMessage());
                }
            });
        }
        return exo;
    }

    // 用于 ExoPlayer 构造的 context（应用 context）
    private static Context context;

    public static void init(Context app) {
        context = app.getApplicationContext();
    }

    /** 主 context 兜底 */
    private Context ctx() {
        return context;
    }

    // ==================== 播放控制 ====================

    /** 单曲播放（队列 = 仅这一首） */
    public void play(Context ctx, MusicSong song) {
        if (context == null) context = ctx.getApplicationContext();
        List<MusicSong> one = new ArrayList<>();
        one.add(song);
        play(ctx, song, one, 0);
    }

    /** 带队列播放（点击第 index 首，整表加入播放队列） */
    public void play(Context ctx, MusicSong song, List<MusicSong> queue, int index) {
        if (context == null) context = ctx.getApplicationContext();
        if (song == null) return;
        this.queue.clear();
        if (queue != null) this.queue.addAll(queue);
        if (this.queue.isEmpty() && song != null) this.queue.add(song);
        this.index = index < 0 || index >= this.queue.size() ? 0 : index;
        MusicLibStore.addRecent(context, song);
        resolveAndPlay(this.queue.get(this.index));
    }

    /** 队列内第 n 首 */
    private void playAt(int i) {
        if (queue.isEmpty()) return;
        this.index = ((i % queue.size()) + queue.size()) % queue.size();
        resolveAndPlay(queue.get(this.index));
    }

    /** 子线程取流地址 → 主线程 setMediaItem */
    private void resolveAndPlay(final MusicSong song) {
        if (song == null) return;
        if (resolving) return;
        resolving = true;
        pendingId = song.id;
        this.current = song;
        if (listener != null) listener.onSong(song, true);
        new Thread(() -> {
            final String url = MusicApi.playUrl(context, song);
            final boolean ok = url != null && !url.isEmpty();
            final String id = song.id;
            main.post(() -> {
                resolving = false;
                if (!ok || !song.id.equals(pendingId)) {
                    if (listener != null) {
                        listener.onError(ok ? "已切换" : "该平台暂不提供播放地址，请换平台");
                    }
                    return;
                }
                ExoPlayer p = player();
                p.setMediaItem(buildMediaItem(url, song.platform));
                p.prepare();
                p.setPlayWhenReady(true);
                playing = true;
            });
        }, "music-resolve").start();
    }

    /**
     * 构造 MediaItem —— 网页不需要处理、Android 必须做的：
     * CDN 直链常要求 Referer，浏览器自动带而 ExoPlayer 默认不带，缺了会 403。
     */
    private MediaItem buildMediaItem(String url, String platform) {
        java.util.Map<String, String> h = new java.util.HashMap<>();
        h.put("User-Agent", "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 "
                + "(KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36");
        if (platform != null) {
            switch (platform) {
                case "netease": h.put("Referer", "https://music.163.com/"); break;
                case "kuwo": h.put("Referer", "https://www.kuwo.cn/"); break;
                case "kugou": h.put("Referer", "https://www.kugou.com/"); break;
                case "qq": h.put("Referer", "https://y.qq.com/"); break;
                default: break;
            }
        }
        return new MediaItem.Builder()
                .setUri(Uri.parse(url))
                .setMimeType("audio/mp4")
                .setRequestMetadata(new MediaItem.RequestMetadata.Builder()
                        .setExtras(PlayerHelper.toBundle(h)).build())
                .build();
    }

    /** 播放/暂停 */
    public void toggle() {
        ExoPlayer p = exo;
        if (p == null) return;
        if (playing) {
            p.pause();
            playing = false;
        } else {
            p.play();
            playing = true;
        }
        if (listener != null && current != null) listener.onSong(current, playing);
    }

    /** 下一首（随机模式随机取） */
    public void next() {
        if (queue.isEmpty()) return;
        if (mode == MODE_SHUFFLE && queue.size() > 1) {
            int i;
            do {
                i = random.nextInt(queue.size());
            } while (i == index);
            playAt(i);
        } else {
            playAt(index + 1);
        }
    }

    /** 上一首 */
    public void prev() {
        if (queue.isEmpty()) return;
        playAt(index - 1);
    }

    public void setMode(int mode) {
        this.mode = mode;
    }

    public int mode() {
        return mode;
    }

    // ==================== 状态 ====================

    public MusicSong current() {
        return current;
    }

    public boolean isPlaying() {
        return playing;
    }

    public List<MusicSong> queue() {
        return queue;
    }

    public int index() {
        return index;
    }

    public long position() {
        ExoPlayer p = exo;
        return p == null ? 0 : p.getCurrentPosition();
    }

    public long duration() {
        ExoPlayer p = exo;
        return p == null ? 0 : p.getDuration();
    }

    public void seekTo(long ms) {
        ExoPlayer p = exo;
        if (p != null) p.seekTo(ms);
    }

    /** 停止并清空 */
    public void stop() {
        if (exo != null) {
            exo.stop();
            exo.clearMediaItems();
        }
        queue.clear();
        index = -1;
        current = null;
        playing = false;
        if (listener != null) listener.onSong(null, false);
    }

    /** 释放（仅应用退出时） */
    public void release() {
        main.removeCallbacksAndMessages(null);
        if (exo != null) {
            exo.release();
            exo = null;
        }
        sInstance = null;
    }

    /** 进度轮询（播放页拉一次即可驱动） */
    public void tick() {
        main.removeCallbacks(tickRunnable);
        main.postDelayed(tickRunnable, 500);
    }

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (playing) {
                if (listener != null) listener.onProgress(position(), duration());
                main.postDelayed(this, 500);
            }
        }
    };
}
