package com.fongmi.android.tv.music.download;

import android.content.Context;
import android.os.Environment;

import com.fongmi.android.tv.App;
import com.fongmi.android.tv.music.model.MusicInfo;
import com.fongmi.android.tv.music.model.MusicSource;
import com.fongmi.android.tv.music.model.Quality;
import com.fongmi.android.tv.music.play.MusicPlayback;
import com.fongmi.android.tv.music.source.MusicSourceManager;
import com.fongmi.android.tv.music.store.DownloadStore;
import com.fongmi.android.tv.music.store.MusicSettings;
import com.fongmi.android.tv.music.store.MusicSourceRecord;
import com.fongmi.android.tv.music.store.MusicSourceStore;
import com.fongmi.android.tv.utils.Notify;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import android.net.Uri;
import android.database.Cursor;
import android.content.ContentResolver;
import android.provider.DocumentsContract;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * ★ 下载歌曲 —— 对标 CyShineMusic download_history_store + 下载服务。
 *
 * <p>链路：按 {@code download_quality} 选音源解析播放地址 → OkHttp 流式落盘到
 * {@code download_dir}（文件名按 {@code file_naming}：artist_title / title_artist）
 * → 写下载历史（DownloadStore）。
 */
public final class MusicDownloader {

    /** 下载目标目录：download_dir 为真实路径则用它；content:// 解析后使用；否则回退 App 专属音乐目录。 */
    public static File targetDir() {
        String dir = App.get().getSharedPreferences("music_prefs", Context.MODE_PRIVATE)
            .getString("download_dir", "");
        if (dir != null && dir.startsWith("content://")) {
            String resolved = resolveContentDir(dir);
            if (resolved != null) dir = resolved;
        }
        if (dir != null && !dir.isEmpty() && !dir.startsWith("content://")) {
            File real = new File(dir);
            if (real.isDirectory() || real.mkdirs()) return real;
        }
        File base = App.get().getExternalFilesDir(Environment.DIRECTORY_MUSIC);
        if (base == null) base = App.get().getFilesDir();
        File out = new File(base, "AureMedia");
        if (!out.isDirectory() && !out.mkdirs()) out = base;
        return out;
    }

    /** SAF tree 路径（primary:Music/AureMedia）→ 本地绝对路径。 */
    private static String resolveContentDir(String uri) {
        String path = uri.substring("content://".length());
        int q = path.indexOf('/');
        if (q >= 0) path = path.substring(q + 1);
        if (path.isEmpty()) return null;
        String doc = path.replaceFirst("^/", "");
        int colon = doc.indexOf(':');
        if (colon <= 0) return "/" + doc;
        String volume = doc.substring(0, colon);
        String sub = doc.substring(colon + 1);
        String base = "primary".equals(volume) ? "/storage/emulated/0" : "/storage/" + volume;
        if (sub.startsWith("/")) return base + sub;
        return base + (sub.isEmpty() ? "" : "/" + sub);
    }

    /** 文件命名（file_naming）：artist_title（默认）/ title_artist。 */
    private static String fileNameFor(MusicSettings ms, MusicInfo music, String ext) {
        String artist = music.singer == null || music.singer.isEmpty() ? "未知歌手" : music.singer;
        String title = music.name == null || music.name.isEmpty() ? music.id : music.name;
        String base = ms.fileNaming().startsWith("title")
            ? sanitize(title) + "_" + sanitize(artist)
            : sanitize(artist) + "_" + sanitize(title);
        return base + "." + (ext == null || ext.isEmpty() ? "mp3" : ext);
    }

    private static String sanitize(String s) {
        return s.replaceAll("[\\\\/:*?\"<>|]", " ").trim();
    }

    /** 选下载音质档位。 */
    public static Quality qualityFor(MusicSettings ms) {
        switch (ms.downloadQuality()) {
            case "hires": return Quality.HIRES;
            case "flac": return Quality.FLAC;
            case "320k": return Quality.K320;
            case "128k": return Quality.K128;
            default: return Quality.FLAC;
        }
    }

    private static MusicInfo music; // 仅用于 highest() 回退，调用方先 setMusic
    private static void setMusic(MusicInfo m) { music = m; }

    /**
     * 下载一首歌。成功/失败都会写下载历史并 toast。
     */
    public static void download(MusicInfo song) {
        download(song, null);
    }

    /** ★ 指定音质下载（对齐栖弦 quality_picker_sheet 选档后下载）。 */
    public static void download(MusicInfo song, Quality wanted) {
        MusicSettings ms = MusicSettings.get(App.get());
        MusicSourceStore store = new MusicSourceStore(App.get());
        // ★ 收集【所有】启用且支持该 source 的音源（对齐栖弦 useFirstAvailable 遍历
        //   enabledFor(music.source)，不是只取第一个——首个解析失败会漏掉后面的源）
        List<MusicSourceRecord> sources = new java.util.ArrayList<>();
        List<String> enabled = store.enabledIds();
        for (String id : enabled) {
            for (MusicSourceRecord r : store.load()) {
                if (r.id.equals(id) && r.supports(song.source)) { sources.add(r); break; }
            }
        }
        if (sources.isEmpty()) {
            // ★ Apple Music 不走音源脚本，用内置客户端
            if (song.source == MusicSource.AM) {
                downloadAppleMusic(song, qualityFor(ms));
                return;
            }
            toast("请先在设置页导入并启用支持" + song.source.getLabel() + "的音源");
            return;
        }
        setMusic(song);
        final Quality quality = wanted != null ? wanted : qualityFor(ms);
        // ★ 音质候选 = 首选 + 降档（所有启用源支持并集；对齐栖弦 musicSourceQualityFallbacks）
        final List<Quality> qualityCandidates = new java.util.ArrayList<>();
        int reqRank = quality == null ? Quality.RANK.size() - 1 : Math.max(0, quality.rank());
        if (quality != null) qualityCandidates.add(quality);
        for (int i = reqRank + 1; i < Quality.RANK.size(); i++) {
            Quality q = Quality.RANK.get(i);
            if (!qualityCandidates.contains(q)) qualityCandidates.add(q);
        }
        if (qualityCandidates.isEmpty()) qualityCandidates.add(Quality.K128);
        // ★ 组合：档外源内（对齐栖弦 for resolvedQuality { for source }），supportsQuality 判断
        final List<Object[]> combos = new java.util.ArrayList<>();
        for (Quality qc : qualityCandidates) {
            for (MusicSourceRecord r : sources) {
                List<Quality> sq = r.qualitiesFor(song.source);
                boolean supports = sq.isEmpty() ? (qc == quality) : sq.contains(qc);
                if (supports) combos.add(new Object[]{r, qc});
            }
        }
        if (combos.isEmpty()) {
            combos.add(new Object[]{sources.get(0),
                quality == null ? Quality.K128 : quality});
        }

        DownloadStore.Entry entry = new DownloadStore.Entry();
        entry.id = UUID.randomUUID().toString();
        entry.musicId = song.id;
        entry.name = song.name;
        entry.singer = song.singer;
        entry.source = song.source == null ? "" : song.source.getCode();
        entry.quality = quality == null ? "" : String.valueOf(quality.name());
        entry.createdAt = System.currentTimeMillis();
        entry.status = "downloading";
        DownloadStore.get(App.get()).add(entry);

        final MusicSourceManager mgr = new MusicSourceManager();
        final List<String> errors =
            new java.util.concurrent.CopyOnWriteArrayList<>();
        new Thread(() -> downloadTry(song, combos, 0, entry, mgr, errors)).start();
    }

    /**
     * ★ 递归尝试每个 (音源, 音质) 组合：任一解析出地址即落盘；空地址/报错/落盘失败都降级
     *   到下一组合；全部失败才报错（对齐栖弦 useFirstAvailable）。复用同一 mgr 避免重复 load。
     * 每个组合的失败原因记入 errors，最终提示带最后一条，便于定位是哪个源/哪档失败。
     */
    private static void downloadTry(final MusicInfo song, final List<Object[]> combos,
                                    final int index, final DownloadStore.Entry entry,
                                    final MusicSourceManager mgr, final List<String> errors) {
        if (index >= combos.size()) {
            String last = errors.isEmpty() ? "未知错误" : errors.get(errors.size() - 1);
            fail(entry, "所有已启用音源均无法下载（已尝试 " + combos.size() + " 次）：" + last);
            return;
        }
        final MusicSourceRecord src = (MusicSourceRecord) combos.get(index)[0];
        final Quality q = (Quality) combos.get(index)[1];
        final String tag = (src.name == null || src.name.isEmpty() ? "音源" : src.name)
            + "·" + (q == null ? "?" : q.name());
        final String sourceCode = song.source == null ? "wy" : song.source.getCode();
        com.fongmi.android.tv.music.MusicDiag.resolveStart(sourceCode, song.id, tag);
        mgr.resolveWithSource(src.runtimeKey(), src.script, song, q,
            new MusicSourceManager.Callback<Map<String, Object>>() {
                @Override
                public void onResult(Map<String, Object> value) {
                    String url = value.get("url") == null ? "" : String.valueOf(value.get("url"));
                    if (url.isEmpty()) {
                        errors.add(tag + "：音源没有返回播放地址");
                        com.fongmi.android.tv.music.MusicDiag.resolveError(
                            sourceCode, song.id, tag + " empty url");
                        downloadTry(song, combos, index + 1, entry, mgr, errors);
                        return;
                    }
                    com.fongmi.android.tv.music.MusicDiag.resolveOk(sourceCode, song.id, url);
                    final String furl = url;
                    // ★ 落盘必须放子线程：音源回调在 main 线程执行，这里做同步网络 IO 会抛
                    //   NetworkOnMainThreadException（Android StrictMode）→ 地址拿到了却写不进去。
                    //   落盘：先 download_dir，失败回退 app 私有目录（download_dir 常是 SAF 树，
                    //   普通应用无写权限）。全部失败才降级下一组合。
                    new Thread(() -> {
                        if (writeLocal(furl, song, entry)) return;
                        errors.add(tag + "：地址拿到了但写文件失败（download_dir 与私有目录均失败）");
                        downloadTry(song, combos, index + 1, entry, mgr, errors);
                    }).start();
                }

                @Override
                public void onError(String code, String message) {
                    errors.add(tag + "：" + code + " " + message);
                    com.fongmi.android.tv.music.MusicDiag.resolveError(
                        sourceCode, song.id, tag + " " + code + " " + message);
                    downloadTry(song, combos, index + 1, entry, mgr, errors);
                }
            });
    }

    /**
     * ★ SAF 文档树写入（对齐栖弦 SafStorage）：把你设置的目录里的文件真正建出来。
     * 之前把 content:// 解析成 /storage/emulated/0/... 直接写——普通应用对公共目录无权限，
     * 所以文件写不进你设的目录。这里用 DocumentsContract.createDocument 在树 URI 下建文件。
     */
    /**
     * ★ MediaStore 写入（对齐栖弦 MediaLibrary.save）：Android 10+ 把文件写进公共目录
     *   （默认下载位置 /storage/emulated/0/Music/AureMedia 这类绝对路径），无需 SAF 授权。
     *   仅当目录是 /storage/emulated/0/ 下且非 Android/data 时才走此路径。
     *   savedPath 存 MediaStore content:// URI（删除/打开走 ContentResolver）。
     */
    private static boolean writeLocalMediaStore(String url, MusicInfo song,
                                                DownloadStore.Entry entry, String absDir) {
        if (android.os.Build.VERSION.SDK_INT < 29) return false;
        if (absDir == null || !absDir.startsWith("/storage/emulated/0/")
                || absDir.startsWith("/storage/emulated/0/Android/")) return false;
        String rel = absDir.substring("/storage/emulated/0/".length());
        while (rel.startsWith("/")) rel = rel.substring(1);
        while (rel.endsWith("/")) rel = rel.substring(0, rel.length() - 1);
        if (rel.isEmpty()) return false;
        final String ext = extOf(url);
        final String name = fileNameFor(MusicSettings.get(App.get()), song, ext);
        try {
            android.content.ContentResolver res = App.get().getContentResolver();
            android.content.ContentValues cv = new android.content.ContentValues();
            cv.put(android.provider.MediaStore.Audio.Media.DISPLAY_NAME, name);
            cv.put(android.provider.MediaStore.Audio.Media.MIME_TYPE, mimeFor(ext));
            cv.put(android.provider.MediaStore.Audio.Media.RELATIVE_PATH, rel);
            Uri item = res.insert(
                android.provider.MediaStore.Audio.Media.getContentUri(
                    android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY), cv);
            if (item == null) {
                throw new IOException("MediaStore 插入失败（目录不可写）");
            }
            long len = saveStream(url, headers(), res.openOutputStream(item));
            if (len <= 0) throw new IOException("下载内容为空");
            entry.status = "completed";
            entry.savedPath = item.toString();
            entry.sizeBytes = (int) len;
            DownloadStore.get(App.get()).update(entry.id, entry);
            toast("已下载到 " + name);
            return true;
        } catch (Exception e) {
            com.fongmi.android.tv.music.MusicDiag.resolveError(
                song.source == null ? "wy" : song.source.getCode(), song.id,
                "mediastore save failed dir=" + absDir
                    + " err=" + e.getClass().getSimpleName() + " " + e.getMessage());
            return false;
        }
    }

    private static boolean writeLocalSaf(String url, MusicInfo song, DownloadStore.Entry entry) {
        String dir = App.get().getSharedPreferences("music_prefs", Context.MODE_PRIVATE)
            .getString("download_dir", "");
        if (dir == null || !dir.startsWith("content://")) return false;
        final String ext = extOf(url);
        final String baseName = fileNameFor(MusicSettings.get(App.get()), song, ext);
        final android.content.ContentResolver res = App.get().getContentResolver();
        try {
            String docId = android.provider.DocumentsContract.getTreeDocumentId(Uri.parse(dir));
            if (docId == null) return false;
            Uri parent = android.provider.DocumentsContract.buildDocumentUriUsingTree(
                Uri.parse(dir), docId);
            String name = uniqueDocumentName(res, parent, baseName);
            Uri created = android.provider.DocumentsContract.createDocument(
                res, parent, mimeFor(ext), name);
            if (created == null) {
                throw new IOException("在设置的目录里创建文件失败（该目录可能没有写权限）");
            }
            long len = saveStream(url, headers(), res.openOutputStream(created));
            if (len <= 0) throw new IOException("下载内容为空");
            entry.status = "completed";
            entry.savedPath = created.toString();
            entry.sizeBytes = (int) len;
            DownloadStore.get(App.get()).update(entry.id, entry);
            toast("已下载到 " + name);
            return true;
        } catch (Exception e) {
            com.fongmi.android.tv.music.MusicDiag.resolveError(
                song.source == null ? "wy" : song.source.getCode(), song.id,
                "saf save failed dir=" + dir
                    + " err=" + e.getClass().getSimpleName() + " " + e.getMessage());
            return false;
        }
    }

    /** 设置目录里已有同名文件时加 (1)(2)…（DocumentsContract 列目录）。 */
    private static String uniqueDocumentName(ContentResolver res, Uri parent, String baseName) {
        java.util.Set<String> existing = new java.util.HashSet<>();
        try {
            try (Cursor c = res.query(parent,
                    new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME},
                    null, null, null)) {
                int i = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME);
                while (c.moveToNext() && i >= 0) {
                    String n = c.getString(i);
                    if (n != null) existing.add(n.toLowerCase());
                }
            }
        } catch (Exception ignored) { }
        int dot = baseName.lastIndexOf('.');
        String stem = dot > 0 ? baseName.substring(0, dot) : baseName;
        String suffix = dot > 0 ? baseName.substring(dot) : "";
        String candidate = baseName;
        int n = 1;
        while (existing.contains(candidate.toLowerCase())) {
            candidate = stem + "(" + (n++) + ")" + suffix;
        }
        return candidate;
    }

    private static String mimeFor(String ext) {
        if (ext == null) return "audio/mpeg";
        switch (ext.toLowerCase()) {
            case "flac": return "audio/flac";
            case "m4a": return "audio/mp4";
            case "aac": return "audio/aac";
            case "wav": return "audio/wav";
            case "ape": return "audio/x-ape";
            default: return "audio/mpeg";
        }
    }

    /** 流式写入任意 OutputStream（SAF 文档 URI 用它；File 路径走 save）。返回字节数。 */
    private static long saveStream(String url, Map<String, String> headers,
                                   OutputStream out) throws Exception {
        OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
            .build();
        Request.Builder rb = new Request.Builder().url(url);
        if (headers != null) for (Map.Entry<String, String> e : headers.entrySet()) rb.addHeader(e.getKey(), e.getValue());
        try (Response response = client.newCall(rb.build()).execute();
             InputStream in = response.body() == null ? null : response.body().byteStream()) {
            if (!response.isSuccessful() || in == null) throw new IOException("HTTP " + response.code());
            byte[] buf = new byte[16 * 1024];
            int read, total = 0;
            while ((read = in.read(buf)) > 0) { out.write(buf, 0, read); total += read; }
            out.flush();
            return total;
        }
    }

    /**
     * ★ 落盘：依次尝试 download_dir、app 私有音乐目录。成功写 entry 并 toast，返回 true。
     * download_dir 是 SAF 文档树时（content:// 解析出的绝对路径）应用通常无写权限，
     * 播放不写文件所以能成、下载会失败——私有目录始终可写，作为兜底。
     */
    private static boolean writeLocal(String url, MusicInfo song, DownloadStore.Entry entry) {
        // ★ 首选：SAF 文档树（你设置的目录）——真正在树里 createDocument，不解析成绝对路径
        if (writeLocalSaf(url, song, entry)) return true;
        java.util.List<File> dirs = new java.util.ArrayList<>();
        dirs.add(targetDir());
        File priv = App.get().getExternalFilesDir(Environment.DIRECTORY_MUSIC);
        if (priv != null) {
            File p = new File(priv, "AureMedia");
            if (!p.getAbsolutePath().equals(dirs.get(0).getAbsolutePath())) dirs.add(p);
        }
        for (int di = 0; di < dirs.size(); di++) {
            File out = dirs.get(di);
            String outAbs = out.getAbsolutePath();
            // ★ 公共绝对路径（/storage/emulated/0/...，非 app 私有 Android/data）：
            //   Android 11+ 作用域存储下普通应用无直接写权限 → 用 MediaStore（对齐栖弦 MediaLibrary）
            if (outAbs.startsWith("/storage/emulated/0/")
                    && !outAbs.startsWith("/storage/emulated/0/Android/")) {
                if (writeLocalMediaStore(url, song, entry, outAbs)) return true;
                continue;
            }
            try {
                if (!out.isDirectory() && !out.mkdirs()) continue;
                String name = fileNameFor(MusicSettings.get(App.get()), song, extOf(url));
                File file = new File(out, name);
                int n = 1;
                while (file.exists()) {
                    int dot = name.lastIndexOf('.');
                    name = (dot > 0 ? name.substring(0, dot) : name) + "(" + (n++) + ")"
                        + (dot > 0 ? name.substring(dot) : "");
                    file = new File(out, name);
                }
                int len = save(url, headers(), file);
                if (len <= 0) throw new IOException("下载内容为空");
                entry.status = "completed";
                entry.savedPath = file.getAbsolutePath();
                entry.sizeBytes = len;
                DownloadStore.get(App.get()).update(entry.id, entry);
                toast("已下载到 " + file.getName());
                return true;
            } catch (Exception e) {
                com.fongmi.android.tv.music.MusicDiag.resolveError(
                    song.source == null ? "wy" : song.source.getCode(), song.id,
                    "save failed dir=" + dirs.get(di).getAbsolutePath()
                        + " err=" + e.getClass().getSimpleName() + " " + e.getMessage());
            }
        }
        return false;
    }

    /** ★ Apple Music 下载：内置客户端取地址后落盘（扩展名按音质）。 */
    private static void downloadAppleMusic(MusicInfo song, Quality quality) {
        final Quality q = quality == null ? Quality.FLAC : quality;
        DownloadStore.Entry entry = new DownloadStore.Entry();
        entry.id = UUID.randomUUID().toString();
        entry.musicId = song.id;
        entry.name = song.name;
        entry.singer = song.singer;
        entry.source = "am";
        entry.quality = String.valueOf(q.name());
        entry.createdAt = System.currentTimeMillis();
        entry.status = "downloading";
        DownloadStore.get(App.get()).add(entry);
        MusicSourceStore store = new MusicSourceStore(App.get());
        setMusic(song);
        com.fongmi.android.tv.music.api.AppleMusicApi.getMedia(App.get(), song, q,
            new com.fongmi.android.tv.music.api.AppleMusicApi.MediaCallback() {
                @Override
                public void onResult(String url, String adamId, String key, String codec) {
                    try {
                        File out = targetDir();
                        String ext = "aac".equalsIgnoreCase(codec) ? "m4a" : q.getExtension();
                        String name = fileNameFor(MusicSettings.get(App.get()), song, ext);
                        File file = new File(out, name);
                        int n = 1;
                        while (file.exists()) {
                            int dot = name.lastIndexOf('.');
                            name = (dot > 0 ? name.substring(0, dot) : name) + "(" + (n++) + ")"
                                + (dot > 0 ? name.substring(dot) : "");
                            file = new File(out, name);
                        }
                        int len = save(url, headers(), file);
                        entry.status = "completed";
                        entry.savedPath = file.getAbsolutePath();
                        entry.sizeBytes = len;
                        DownloadStore.get(App.get()).update(entry.id, entry);
                        toast("已下载到 " + file.getName());
                    } catch (Exception e) {
                        fail(entry, e.getMessage() == null ? "下载失败" : e.getMessage());
                    }
                }

                @Override
                public void onError(String message) { fail(entry, message); }
            });
    }

    /** ★ 提示必须回主线程：下载落盘跑在子线程，这里直接 Notify.show 会抛
     *   NullPointerException（Can't toast on a thread that has not called Looper.prepare()）。 */
    private static void toast(final String msg) {
        try {
            if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                Notify.show(msg);
            } else {
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> Notify.show(msg));
            }
        } catch (Throwable ignored) { }
    }

    private static void fail(DownloadStore.Entry entry, String message) {
        entry.status = "failed";
        entry.message = message;
        DownloadStore.get(App.get()).update(entry.id, entry);
        toast("下载失败：" + message);
    }

    /** 解析返回的 header（与播放同一套平台 Referer/UA）。 */
    private static Map<String, String> headers() {
        return MusicPlayback.headersFor(music == null ? MusicSource.WY : music.source);
    }

    private static String extOf(String url) {
        int q = url.indexOf('?');
        if (q > 0) url = url.substring(0, q);
        int dot = url.lastIndexOf('.');
        return dot > 0 && dot < url.length() - 1 ? url.substring(dot + 1) : "mp3";
    }

    /** 流式落盘，返回字节数。 */
    private static int save(String url, Map<String, String> headers, File file) throws Exception {
        OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(120, java.util.concurrent.TimeUnit.SECONDS)
            .build();
        Request.Builder rb = new Request.Builder().url(url);
        if (headers != null) for (Map.Entry<String, String> e : headers.entrySet()) rb.addHeader(e.getKey(), e.getValue());
        try (Response response = client.newCall(rb.build()).execute();
             InputStream in = response.body() == null ? null : response.body().byteStream();
             FileOutputStream out = new FileOutputStream(file)) {
            if (!response.isSuccessful() || in == null) throw new IOException("HTTP " + response.code());
            byte[] buf = new byte[16 * 1024];
            int read, total = 0;
            while ((read = in.read(buf)) > 0) { out.write(buf, 0, read); total += read; }
            return total;
        }
    }

    private MusicDownloader() {}
}