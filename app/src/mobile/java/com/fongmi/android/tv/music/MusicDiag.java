package com.fongmi.android.tv.music;

import com.github.catvod.crawler.DebugLogStore;

/**
 * ★ 音乐版块诊断日志埋点。
 *
 * <p>原版 CyShineMusic 全链路 {@code AppLogger.write(category, message)}；
 * 本类对齐 tag→分类映射（{@code DiagnosticCategories.text}），
 * 使「设置→权限、下载与目录→日志录制→记录分类」真正生效、日志控制台有内容。
 *
 * <p>tag 选词决定归属分类：含 http/okhttp/resolve/request → 网络请求；
 * 含 playback/player/track → 播放流程；含 audio/audiotrack → 音频输出；
 * 其余 → 内核设备。
 */
public final class MusicDiag {

    /** 音源解析（resolve）开始。 */
    public static void resolveStart(String source, String songId, String quality) {
        DebugLogStore.add("music.resolve", "resolve start source=" + source
            + " song=" + songId + " quality=" + quality);
    }

    /** 音源解析成功。 */
    public static void resolveOk(String source, String songId, String url) {
        DebugLogStore.add("music.resolve", "resolve ok source=" + source
            + " song=" + songId + " url=" + (url == null ? "?" : url));
    }

    /** 音源解析失败。 */
    public static void resolveError(String source, String songId, String error) {
        DebugLogStore.add("music.resolve", "resolve failed source=" + source
            + " song=" + songId + " error=" + error);
    }

    /** 播放开始（含随请求下发的 header 数量，便于定位 403/Referer 问题）。 */
    public static void playbackStart(String title, int headerCount) {
        DebugLogStore.add("music.playback", "playback start title=" + title
            + " headers=" + headerCount);
    }

    /** 播放失败。 */
    public static void playbackError(String message) {
        DebugLogStore.add("music.playback", "playback error " + message);
    }

    /** 网络请求失败（对应原版 network 分类）。 */
    public static void networkError(String url, String error) {
        DebugLogStore.add("music.okhttp.request", "request failed url=" + url + " error=" + error);
    }

    /** 下载相关。 */
    public static void download(String action, String path) {
        DebugLogStore.add("music.playback", "download " + action + " path=" + path);
    }

    private MusicDiag() {}
}