package com.fongmi.android.tv.music.play;

import android.net.Uri;

import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.player.PlayerHelper;

import java.util.HashMap;
import java.util.Map;

/**
 * ★ 音乐播放引擎（ExoPlayer 单例，对标 CyShineMusic player_audio_handler）。
 * 播放/暂停/seek/进度/状态回调；headers（平台 Referer/UA）经 RequestMetadata extras。
 */
public final class MusicPlayer {

    public interface Listener {
        void onPosition(long positionMs, long durationMs);
        void onState(boolean playing, boolean loading, boolean ended);
        void onTrack(String title, String artist);
        void onError(String message);
    }

    private static MusicPlayer instance;

    public static synchronized MusicPlayer get() {
        if (instance == null) instance = new MusicPlayer();
        return instance;
    }

    private final ExoPlayer player;
    private Listener listener;
    private long lastPosition;

    private MusicPlayer() {
        player = new ExoPlayer.Builder(App.get()).build();
        player.addListener(new Player.Listener() {
            @Override
            public void onIsPlayingChanged(boolean isPlaying) {
                if (listener != null) listener.onState(isPlaying, false, false);
            }

            @Override
            public void onPlaybackStateChanged(int state) {
                if (listener == null) return;
                boolean loading = state == Player.STATE_BUFFERING;
                boolean ended = state == Player.STATE_ENDED;
                listener.onState(player.isPlaying(), loading, ended);
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                if (listener != null) {
                    listener.onError(error.getMessage() == null ? "播放失败" : error.getMessage());
                }
            }
        });
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void play(String url, Map<String, String> headers, String title, String artist) {
        Map<String, String> safeHeaders = headers == null ? new HashMap<>() : headers;
        MediaItem.RequestMetadata metadata = new MediaItem.RequestMetadata.Builder()
            .setMediaUri(Uri.parse(url))
            .setExtras(PlayerHelper.toBundle(safeHeaders))
            .build();
        MediaItem item = new MediaItem.Builder()
            .setUri(Uri.parse(url))
            .setRequestMetadata(metadata)
            .setMediaMetadata(new androidx.media3.common.MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .build())
            .build();
        player.setMediaItem(item);
        player.prepare();
        player.play();
        if (listener != null) listener.onTrack(title, artist);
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

    /** 宿主驱动进度轮询（每 500ms）。 */
    public void pollPosition() {
        long position = getPosition();
        if (position != lastPosition) {
            lastPosition = position;
            if (listener != null) listener.onPosition(position, getDuration());
        }
    }

    public void release() {
        player.release();
    }
}
