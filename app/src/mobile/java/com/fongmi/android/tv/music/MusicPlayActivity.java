package com.fongmi.android.tv.music;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;

import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.ActivityMusicPlayBinding;
import com.fongmi.android.tv.music.play.MusicPlayer;
import com.fongmi.android.tv.music.play.MusicPlayerView;
import com.fongmi.android.tv.ui.base.BaseActivity;

/**
 * 播放页宿主 —— 对标 CyShineMusic PlayerPage（全屏 overlay）。
 * 持有 MusicPlayer 单例，驱动 MusicPlayerView（进度轮询 + 控制）。
 */
public class MusicPlayActivity extends BaseActivity {

    private ActivityMusicPlayBinding mBinding;
    private MusicPlayer player;
    private MusicPlayerView playerView;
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
        if (mBinding == null) {
            mBinding = ActivityMusicPlayBinding.inflate(getLayoutInflater());
        }
        return mBinding;
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        player = MusicPlayer.get();
        player.setListener(new MusicPlayer.Listener() {
            @Override
            public void onPosition(long positionMs, long durationMs) {
                playerView.setProgress(positionMs, durationMs);
            }

            @Override
            public void onState(boolean playing, boolean loading, boolean ended) {
                playerView.setPlaying(playing);
            }

            @Override
            public void onTrack(String title, String artist) {
                playerView.setTrack(title, artist);
            }

            @Override
            public void onError(String message) {
                playerView.setPlaying(false);
            }
        });
        playerView = new MusicPlayerView(this, new MusicPlayerView.Control() {
            @Override
            public void onBack() {
                finish();
            }

            @Override
            public void onTogglePlay() {
                if (player.hasTrack()) player.toggle();
            }

            @Override
            public void onSeek(long positionMs) {
                player.seekTo(positionMs);
            }

            @Override
            public void onPrevious() {
            }

            @Override
            public void onNext() {
            }

            @Override
            public void onMode() {
            }

            @Override
            public void onQueue() {
            }
        });
        mBinding.root.removeAllViews();
        mBinding.root.addView(playerView, new android.widget.FrameLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.MATCH_PARENT));

        // 恢复当前曲目（若已播放）
        if (player.hasTrack()) {
            playerView.setTrack("正在播放", "歌曲");
            playerView.setProgress(player.getPosition(), player.getDuration());
            playerView.setPlaying(player.isPlaying());
        }
        mBinding.root.post(poller);
    }

    @Override
    protected void initEvent() {
    }

    @Override
    protected void onDestroy() {
        if (player != null) player.setListener(null);
        super.onDestroy();
    }
}
