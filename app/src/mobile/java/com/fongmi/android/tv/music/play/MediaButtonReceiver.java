package com.fongmi.android.tv.music.play;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.view.KeyEvent;

/**
 * ★ 媒体键接收器（对齐栖弦 media button 处理）。
 *
 * 日志实测 `MediaSessionCompat: Couldn't find a unique registered media button receiver`：
 * 没有声明 MEDIA_BUTTON 接收器时，耳机线控 / 蓝牙按键 / 锁屏控制都会失效。
 * 这里声明后由系统把按键转成 KeyEvent 分发，统一走 toggle。
 */
public class MediaButtonReceiver extends BroadcastReceiver {

    public static final String ACTION = Intent.ACTION_MEDIA_BUTTON;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION.equals(intent.getAction())) return;
        KeyEvent event = intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
        if (event == null || event.getAction() != KeyEvent.ACTION_DOWN) return;

        MusicPlayer player = MusicPlayer.get();
        if (player == null || !player.hasTrack()) return;

        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
                player.toggle();
                break;
            case KeyEvent.KEYCODE_MEDIA_NEXT:
                player.playNext();
                break;
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
                player.playPrevious();
                break;
            default:
                break;
        }
    }
}