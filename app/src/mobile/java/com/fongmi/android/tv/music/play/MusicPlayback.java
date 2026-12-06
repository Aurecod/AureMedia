package com.fongmi.android.tv.music.play;

import android.content.Context;

import com.fongmi.android.tv.music.source.MusicSourceManager;
import com.fongmi.android.tv.music.model.MusicInfo;
import com.fongmi.android.tv.music.model.MusicSource;
import com.fongmi.android.tv.music.model.Quality;
import com.fongmi.android.tv.music.store.MusicSourceRecord;
import com.fongmi.android.tv.music.store.MusicSourceStore;
import com.fongmi.android.tv.utils.Notify;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ★ 共享播放启动器 —— 解析（lx 音源 resolve）+ 播放（headers 注入）。
 * 对齐 CyShineMusic playFromMusic / useFirstAvailable：
 * 质量降级（kQualityRank 好→差）× 多启用音源遍历，逐个尝试直到成功。
 */
public final class MusicPlayback {

    public interface OnStarted {
        void onStarted();
    }

    private MusicPlayback() {}

    /**
     * 解析并播放一首歌（启用音源中找支持该平台的，逐质量降级 + 逐音源降级）。
     */
    private static Quality qualityFor(Context ctx, MusicInfo music) {
        // ★ 封面菜单手动选过音质 → 优先用该覆盖（对齐栖弦 per-track quality）
        Quality override = music == null ? null : qualityOverride(music.id);
        if (override != null) return override;
        String q = com.fongmi.android.tv.music.store.MusicSettings.get(ctx).playQuality();
        Quality preferred = null;
        switch (q == null ? "highest" : q) {
            case "hires": preferred = Quality.HIRES; break;
            case "flac": preferred = Quality.FLAC; break;
            case "320k": preferred = Quality.K320; break;
            case "128k": preferred = Quality.K128; break;
            default: break;
        }
        // ★ music 可能为 null（本地/异常路径），bestQuality 已空安全
        if (preferred == null) {
            Quality best = music == null || music.meta == null
                ? null : music.meta.bestQuality();
            return best == null ? Quality.K128 : best;
        }
        return preferred;
    }

    public static void play(Context ctx, MusicInfo music, OnStarted onStarted) {
        // 手动播放：重置失败预算（对齐原版 playFromMusic 清失败预算）
        MusicPlayer.get().resetFailureBudget();
        playInternal(ctx, music, onStarted);
    }

    /**
     * ★ 指定音质播放（对齐栖弦 switchQuality：封面菜单「播放音质」选中后保留进度重播）。
     * 覆盖按歌曲 id 记录，后续自动重试沿用同一音质。
     */
    public static void playWithQuality(Context ctx, MusicInfo music, Quality quality,
                                       OnStarted onStarted) {
        if (music == null || quality == null) return;
        if (music.id != null && !music.id.isEmpty()) {
            sQualityOverrides.put(music.id, quality);
        }
        MusicPlayer.get().resetFailureBudget();
        playInternal(ctx, music, onStarted);
    }

    /** 某首歌已选定的音质（无覆盖返回 null）。 */
    public static Quality qualityOverride(String musicId) {
        return musicId == null ? null : sQualityOverrides.get(musicId);
    }

    private static final java.util.Map<String, Quality> sQualityOverrides =
        new java.util.concurrent.ConcurrentHashMap<>();

    /** 自动重试：重新解析当前曲目（不重置预算，供 MusicPlayer 错误恢复回调）。 */
    public static void retry(Context ctx) {
        MusicInfo cur = MusicPlayer.get().getCurrentMusic();
        if (cur != null) playInternal(ctx, cur, null);
    }

    private static void playInternal(Context ctx, MusicInfo music, OnStarted onStarted) {
        // 注入错误恢复回调：播放失败 → 重新解析（换源/降质/URL 刷新）
        MusicPlayer.get().setRetryCallback(() -> retry(com.fongmi.android.tv.App.get()));
        MusicSourceStore store = new MusicSourceStore(ctx);
        List<MusicSourceRecord> sources = new ArrayList<>();
        for (String id : store.enabledIds()) {
            for (MusicSourceRecord record : store.load()) {
                if (record.id.equals(id) && record.supports(music.source)) {
                    sources.add(record);
                    break;
                }
            }
        }
        if (sources.isEmpty()) {
            // ★ Apple Music 不走音源脚本，用内置客户端（卡密 + ikun/聆澜）
            if (music.source == MusicSource.AM) {
                playAppleMusic(ctx, music, qualityFor(ctx, music), onStarted);
                return;
            }
            Notify.show("请先在设置页导入并启用支持" + music.source.getLabel() + "的音源");
            return;
        }
        Quality preferred = qualityFor(ctx, music);
        List<Quality> candidates = qualityCandidates(sources, music.source, preferred);
        final List<Object[]> attempts = new ArrayList<>();
        for (Quality q : candidates) {
            for (MusicSourceRecord s : sources) attempts.add(new Object[]{s, q});
        }
        final MusicSourceManager manager = MusicSourceManager.shared(ctx);
        final int[] idx = {0};
        final List<String> errors = new ArrayList<>();
        tryResolve(ctx, manager, attempts, idx, errors, music, onStarted);
    }

    /** 质量候选：kQualityRank 好→差，从 preferred 起只保留源支持项；全空则兜底 preferred。 */
    private static List<Quality> qualityCandidates(List<MusicSourceRecord> sources,
                                                   MusicSource source, Quality preferred) {
        List<Quality> candidates = new ArrayList<>();
        int start = preferred == null ? Quality.RANK.size() - 1 : Math.max(0, preferred.rank());
        for (int i = start; i < Quality.RANK.size(); i++) {
            Quality q = Quality.RANK.get(i);
            for (MusicSourceRecord s : sources) {
                if (s.qualitiesFor(source).contains(q)) {
                    candidates.add(q);
                    break;
                }
            }
        }
        if (candidates.isEmpty()) candidates.add(preferred == null ? Quality.K128 : preferred);
        return candidates;
    }

    /** 回退尝试：attempts = 质量降级 × 多源，顺序尝试，第一个成功即播放。 */
    private static void tryResolve(Context ctx, MusicSourceManager manager, List<Object[]> attempts,
                                   int[] idx, List<String> errors, MusicInfo music, OnStarted onStarted) {
        if (idx[0] >= attempts.size()) {
            String msg = errors.isEmpty() ? "音源解析失败" : errors.get(errors.size() - 1);
            com.fongmi.android.tv.music.MusicDiag.resolveError(
                music.source == null ? "wy" : music.source.getCode(), music.id,
                "all sources failed: " + msg);
            Notify.show(msg);
            return;
        }
        Object[] attempt = attempts.get(idx[0]);
        MusicSourceRecord source = (MusicSourceRecord) attempt[0];
        Quality quality = (Quality) attempt[1];
        String cached = cachedUrl(source, music, quality);
        if (cached != null) {
            com.fongmi.android.tv.music.MusicDiag.resolveOk(
                music.source == null ? "wy" : music.source.getCode(), music.id, cached);
            playResolved(ctx, music, cached, onStarted);
            return;
        }
        com.fongmi.android.tv.music.MusicDiag.resolveStart(
            music.source == null ? "wy" : music.source.getCode(), music.id,
            quality == null ? "?" : String.valueOf(quality.name()));
        manager.resolveWithSource(source.runtimeKey(), source.script, music, quality,
            new MusicSourceManager.Callback<Map<String, Object>>() {
                @Override
                public void onResult(Map<String, Object> value) {
                    String url = value.get("url") == null ? "" : String.valueOf(value.get("url"));
                    if (url.isEmpty()) {
                        errors.add("音源没有返回播放地址");
                        idx[0]++;
                        tryResolve(ctx, manager, attempts, idx, errors, music, onStarted);
                        return;
                    }
                    com.fongmi.android.tv.music.MusicDiag.resolveOk(
                        music.source == null ? "wy" : music.source.getCode(), music.id, url);
                    rememberUrl(source, music, quality, url);
                    playResolved(ctx, music, url, onStarted);
                }

                @Override
                public void onError(String code, String message) {
                    errors.add(message == null ? code : message);
                    idx[0]++;
                    tryResolve(ctx, manager, attempts, idx, errors, music, onStarted);
                }
            });
    }

    // ★ 解析结果缓存（对齐栖弦 resolver 的运行时复用）：同一音源+歌曲+档位 30 分钟内直接命中，
    //   避免每次起播都重新跑脚本联网解析（榜单/歌单连续起播秒开的来源之一）。
    private static final java.util.Map<String, String> sUrlCache =
        new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<String, Long> sUrlCacheAt =
        new java.util.concurrent.ConcurrentHashMap<>();
    private static final long URL_CACHE_TTL_MS = 30 * 60 * 1000L;

    private static String cacheKey(MusicSourceRecord src, MusicInfo m, Quality q) {
        return src.runtimeKey() + "|" + (m == null || m.id == null ? "" : m.id)
            + "|" + (q == null ? "?" : q.name());
    }

    private static String cachedUrl(MusicSourceRecord src, MusicInfo m, Quality q) {
        String key = cacheKey(src, m, q);
        Long at = sUrlCacheAt.get(key);
        if (at == null || System.currentTimeMillis() - at > URL_CACHE_TTL_MS) return null;
        return sUrlCache.get(key);
    }

    private static void rememberUrl(MusicSourceRecord src, MusicInfo m, Quality q, String url) {
        if (url == null || url.isEmpty()) return;
        String key = cacheKey(src, m, q);
        sUrlCache.put(key, url);
        sUrlCacheAt.put(key, System.currentTimeMillis());
    }

    /**
     * ★ 播放本地下载文件（对齐栖弦 playFromHistory：直接播文件，不走音源解析）。
     * 文件标签（歌名/歌手/专辑）用 MediaMetadataRetriever 读取，避免用下载记录里可能缺失的值。
     */
    public static void playLocal(Context ctx, MusicInfo music, String path) {
        if (ctx == null || music == null || path == null || path.isEmpty()) return;
        if (!localFileExists(ctx, path)) {
            Notify.show("文件不存在");
            return;
        }
        readLocalMetadata(ctx, music, path);
        playResolved(ctx, music, toPlaybackUri(path), null);
    }

    /** 本地路径 → 可播放 URI（content:// 原样，绝对路径转 file://）。 */
    private static String toPlaybackUri(String path) {
        if (path.startsWith("content://")) return path;
        return android.net.Uri.fromFile(new java.io.File(path)).toString();
    }

    /** 本地音频是否仍可播放（content:// 复查 URI，绝对路径查文件）。 */
    private static boolean localFileExists(Context ctx, String path) {
        try {
            if (path.startsWith("content://")) {
                android.net.Uri u = android.net.Uri.parse(path);
                try (android.database.Cursor c = ctx.getContentResolver()
                        .query(u, null, null, null, null)) {
                    return c != null && c.moveToFirst();
                }
            }
            return new java.io.File(path).exists();
        } catch (Throwable t) {
            return false;
        }
    }

    /** 从本地文件读 ID3/FLAC 标签补全歌名/歌手/专辑名（标签为空才保留原值）。 */
    private static void readLocalMetadata(Context ctx, MusicInfo music, String path) {
        if (android.os.Build.VERSION.SDK_INT < 26) return;
        android.media.MediaMetadataRetriever r = null;
        try {
            r = new android.media.MediaMetadataRetriever();
            if (path.startsWith("content://")) {
                r.setDataSource(ctx, android.net.Uri.parse(path));
            } else {
                r.setDataSource(path);
            }
            String title = r.extractMetadata(
                android.media.MediaMetadataRetriever.METADATA_KEY_TITLE);
            String artist = r.extractMetadata(
                android.media.MediaMetadataRetriever.METADATA_KEY_ARTIST);
            String album = r.extractMetadata(
                android.media.MediaMetadataRetriever.METADATA_KEY_ALBUM);
            if (title != null && !title.isEmpty()) music.name = title;
            if (artist != null && !artist.isEmpty()) music.singer = artist;
            if (album != null && !album.isEmpty() && music.meta != null) {
                music.meta.albumName = album;
            }
        } catch (Throwable ignored) { } finally {
            if (r != null) {
                try { r.release(); } catch (Throwable ignored) { }
            }
        }
    }

    private static void playResolved(Context ctx, MusicInfo music, String url, OnStarted onStarted) {
        List<MusicInfo> q = MusicPlayer.get().getQueue();
        int idx = -1;
        for (int i = 0; i < q.size(); i++) {
            MusicInfo m = q.get(i);
            if (m.id == music.id && m.source == music.source) {
                idx = i;
                break;
            }
        }
        if (idx >= 0) {
            MusicPlayer.get().setQueueIndex(idx);
        } else {
            boolean replaceQueue = com.fongmi.android.tv.music.store.MusicSettings.get(ctx).replaceQueueOnPlay();
            java.util.List<MusicInfo> qq = MusicPlayer.get().getQueue();
            if (replaceQueue || qq.isEmpty()) {
                java.util.List<MusicInfo> single = new ArrayList<>();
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

    /** ★ Apple Music 播放：内置客户端取地址（ikun/聆澜），失败按 320k→flac→hires 降级。 */
    private static void playAppleMusic(Context ctx, MusicInfo music, Quality preferred,
                                       OnStarted onStarted) {
        Quality first = preferred == null ? Quality.K320 : preferred;
        if (first != Quality.K320 && first != Quality.FLAC && first != Quality.HIRES) {
            first = Quality.K320;
        }
        // ★ 设备缺少 ALAC 解码器时（日志实测 audio/alac Unsupported），
        //   无损/Hi-Res 必然失败 → 直接用 320K(AAC)，避免"播放失败"来回重试
        if (first != Quality.K320 && !deviceSupportsAlac()) {
            first = Quality.K320;
        }
        appleMusicAttempt(ctx, music, first, onStarted);
    }

    /** ★ 设备是否具备 ALAC 解码能力（Apple Music 无损/Hi-Res 依赖）。 */
    private static boolean deviceSupportsAlac() {
        try {
            android.media.MediaCodecList list = new android.media.MediaCodecList(
                android.media.MediaCodecList.ALL_CODECS);
            for (android.media.MediaCodecInfo info : list.getCodecInfos()) {
                if (info.isEncoder()) continue;
                for (String type : info.getSupportedTypes()) {
                    if ("audio/alac".equalsIgnoreCase(type)) return true;
                }
            }
        } catch (Throwable ignored) { }
        return false;
    }

    private static void appleMusicAttempt(Context ctx, MusicInfo music, Quality quality,
                                          OnStarted onStarted) {
        com.fongmi.android.tv.music.api.AppleMusicApi.getMedia(ctx, music, quality,
            new com.fongmi.android.tv.music.api.AppleMusicApi.MediaCallback() {
                @Override
                public void onResult(String url, String adamId, String keyEndpoint, String codec) {
                    com.fongmi.android.tv.music.MusicDiag.resolveOk(
                        "am", music.id, url);
                    playResolved(ctx, music, url, onStarted);
                }

                @Override
                public void onError(String message) {
                    // 音质降级：hires → flac → 320k
                    Quality next;
                    if (quality == Quality.HIRES) next = Quality.FLAC;
                    else if (quality == Quality.FLAC) next = Quality.K320;
                    else next = null;
                    // 无 ALAC 解码器时不再尝试无损档
                    if (next != null && next != Quality.K320 && !deviceSupportsAlac()) {
                        next = Quality.K320;
                    }
                    if (next != null) {
                        appleMusicAttempt(ctx, music, next, onStarted);
                        return;
                    }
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
            case AM: headers.put("Referer", "https://music.apple.com/"); break;
            default: break;
        }
        headers.put("User-Agent", "Mozilla/5.0 (Linux; Android 12; Mobile) AppleWebKit/537.36");
        return headers;
    }
}
