package com.fongmi.android.tv.music.store;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.MediaStore;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * 本地歌曲扫描（MediaStore + 文件系统回退，对齐 CyShineMusic LocalSongScanner）。
 * 音频扩展名：mp3/flac/m4a/aac/ogg/wav/ape/wma。
 */
public class LocalSongScanner {

    private static final String[] EXTENSIONS = {
        "mp3", "flac", "m4a", "aac", "ogg", "wav", "ape", "wma"
    };

    public static class LocalSong {
        public String path;
        public String fileName;
        public String extension;
        public String title;
        public String artist;
        public String album;
        public long durationMs;
        public long sizeBytes;
        public long modifiedAt;
        public String dataUri; // content:// uri（MediaStore）
    }

    private LocalSongScanner() {}

    /** 扫描设备全部音频（MediaStore audio）。 */
    public static List<LocalSong> scan(Context context) {
        List<LocalSong> result = new ArrayList<>();
        Uri uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        String[] projection = {
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_MODIFIED,
        };
        try (Cursor cursor = context.getContentResolver().query(
                uri, projection, null, null,
                MediaStore.Audio.Media.TITLE + " ASC")) {
            if (cursor == null) return result;
            while (cursor.moveToNext()) {
                long id = cursor.getLong(0);
                String data = cursor.getString(1);
                if (data == null) continue;
                LocalSong song = new LocalSong();
                song.path = data;
                song.fileName = new File(data).getName();
                song.extension = extensionOf(song.fileName);
                if (!isAudio(song.extension)) continue;
                song.title = cursor.getString(2);
                song.artist = cursor.getString(3);
                song.album = cursor.getString(4);
                song.durationMs = cursor.getLong(5);
                song.sizeBytes = cursor.getLong(6);
                song.modifiedAt = cursor.getLong(7);
                song.dataUri = ContentUris.withAppendedId(uri, id).toString();
                result.add(song);
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    /**
     * ★ 按指定扫描目录过滤（对齐原版 LocalSongScanner.scan(directories)）。
     * dirs 为空时扫全设备；否则只保留相对路径落在指定目录下的音频。
     */
    public static List<LocalSong> scan(Context context, List<String> dirs) {
        List<LocalSong> all = scan(context);
        if (dirs == null || dirs.isEmpty()) return all;
        List<String> roots = new ArrayList<>();
        for (String d : dirs) {
            if (d == null || d.trim().isEmpty()) continue;
            String s = d.trim();
            int q = s.indexOf(':');
            if (q > 0 && q < s.length() - 1 && !s.substring(0, q).contains("/")) {
                s = "/" + s.substring(q + 1);
            }
            if (s.endsWith("/")) s = s.substring(0, s.length() - 1);
            roots.add(s);
        }
        if (roots.isEmpty()) return all;
        List<LocalSong> result = new ArrayList<>();
        for (LocalSong song : all) {
            if (song.path == null) continue;
            for (String r : roots) {
                if (song.path.equals(r) || song.path.startsWith(r + "/")) {
                    result.add(song);
                    break;
                }
            }
        }
        return result;
    }

    public static boolean isAudio(String ext) {
        if (ext == null) return false;
        String lower = ext.toLowerCase();
        for (String e : EXTENSIONS) {
            if (e.equals(lower)) return true;
        }
        return false;
    }

    private static String extensionOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot >= 0 ? fileName.substring(dot + 1) : "";
    }
}
