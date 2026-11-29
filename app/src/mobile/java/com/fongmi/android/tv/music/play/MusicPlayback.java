package com.fongmi.android.tv.music.play;

import android.content.Context;

import com.fongmi.android.tv.music.source.MusicSourceManager;
import com.fongmi.android.tv.music.model.MusicInfo;
import com.fongmi.android.tv.music.model.MusicSource;
import com.fongmi.android.tv.music.model.Quality;
import com.fongmi.android.tv.music.store.MusicSourceRecord;
import com.fongmi.android.tv.music.store.MusicSourceStore;
import com.fongmi.android.tv.utils.Notify;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ★ 共享播放启动器 —— 解析（lx 音源 resolve）+ 播放（headers 注入）。
 * 供 MusicActivity / MusicPlayActivity（队列切歌）复用，对齐 CyShineMusic playFromMusic。
 */
public final class MusicPlayback {

    public interface OnStarted {
        void onStarted();
    }

    private MusicPlayback() {}

    /**
     * 解析并播放一首歌（启用音源中找支持该平台的，逐音源降级）。
     */
    private static Quality qualityFor(Context ctx, MusicInfo music) {
        String q = com.fongmi.android.tv.music.store.MusicSettings.get(ctx).playQuality();
        Quality preferred = null;
        switch (q == null ? "highest" : q) {
            case "hires": preferred = Quality.HIRES; break;
            case "flac": preferred = Quality.FLAC; break;
            case "320k": preferred = Quality.K320; break;
            case "128k": preferred = Quality.K128; break;
            default: break;
        }
        if (preferred == null) return music.meta == null || music.meta.bestQuality() == null
            ? Quality.K128 : music.meta.bestQuality();
        return preferred;
    }

    public static void play(Context ctx, MusicInfo music, OnStarted onStarted) {
        MusicSourceStore store = new MusicSourceStore(ctx);
        MusicSourceManager manager = new MusicSourceManager();
        List<String> enabledIds = store.enabledIds();
        MusicSourceRecord source = null;
        for (String id : enabledIds) {
            for (MusicSourceRecord record : store.load()) {
                if (record.id.equals(id) && record.supports(music.source)) {
                    source = record;
                    break;
                }
            }
            if (source != null) break;
        }
        if (source == null) {
            Notify.show("请先在设置页导入并启用支持" + music.source.getLabel() + "的音源");
            return;
        }
        Quality quality = qualityFor(ctx, music);
        // ★ 解析埋点（原版 AppLogger.write('music-source', …)）
        com.fongmi.android.tv.music.MusicDiag.resolveStart(
            music.source == null ? "wy" : music.source.getCode(), music.id, quality == null ? "?" : String.valueOf(quality.name()));
        manager.resolveWithSource(source.runtimeKey(), source.script, music, quality,
            new MusicSourceManager.Callback<Map<String, Object>>() {
                @Override
                public void onResult(Map<String, Object> value) {
                    String url = value.get("url") == null ? "" : String.valueOf(value.get("url"));
                    if (url.isEmpty()) {
                        com.fongmi.android.tv.music.MusicDiag.resolveError(
                            music.source == null ? "wy" : music.source.getCode(), music.id, "empty url");
                        Notify.show("音源没有返回播放地址");
                        return;
                    }
                    com.fongmi.android.tv.music.MusicDiag.resolveOk(music.source == null ? "wy" : music.source.getCode(), music.id, url);
                    // 队列维护：若该歌不在当前队列则置为单曲队列，否则定位
                    List<MusicInfo> q = MusicPlayer.get().getQueue();
                    int idx = -1;
                    for (int i = 0; i < q.size(); i++) {
                        MusicInfo m = q.get(i);
                        if (m.id == music.id && m.source == music.source) { idx = i; break; }
                    }
                    if (idx >= 0) {
                        MusicPlayer.get().setQueueIndex(idx);
                    } else {
                        boolean replaceQueue = com.fongmi.android.tv.music.store.MusicSettings.get(ctx).replaceQueueOnPlay();
                        java.util.List<MusicInfo> qq = MusicPlayer.get().getQueue();
                        if (replaceQueue || qq.isEmpty()) {
                            java.util.List<MusicInfo> single = new java.util.ArrayList<>();
                            single.add(music);
                            MusicPlayer.get().setQueue(single, 0);
                        } else {
                            // 追加到队尾（replace_queue=false：播放歌曲不替换列表）
                            MusicPlayer.get().addToQueue(music);
                            MusicPlayer.get().setQueueIndex(qq.size());
                        }
                    }
                    MusicPlayer.get().play(url, headersFor(music.source), music.name, music.singer, music);
                    if (onStarted != null) onStarted.onStarted();
                }

                @Override
                public void onError(String code, String message) {
                    com.fongmi.android.tv.music.MusicDiag.resolveError(
                        music.source == null ? "wy" : music.source.getCode(), music.id, message);
                    Notify.show(message);
                }
            });
    }

    /** 平台 Referer/UA（对齐 CyShineMusic musicUrlResolver 平台头）。 */
    public static Map<String, String> headersFor(MusicSource source) {
        Map<String, String> headers = new HashMap<>();
        switch (source) {
            case WY: headers.put("Referer", "https://music.163.com/"); break;
            case KW: headers.put("Referer", "http://www.kuwo.cn/"); break;
            case KG: headers.put("Referer", "http://www.kugou.com/"); break;
            case TX: headers.put("Referer", "http://y.qq.com/"); break;
            default: break;
        }
        headers.put("User-Agent", "Mozilla/5.0 (Linux; Android 12; Mobile) AppleWebKit/537.36");
        return headers;
    }
}
