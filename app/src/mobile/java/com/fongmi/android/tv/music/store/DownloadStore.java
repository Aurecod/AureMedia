package com.fongmi.android.tv.music.store;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 下载历史（对齐 CyShineMusic DownloadHistoryEntry + download_history_store）。
 * 条目：id/musicId/name/singer/albumName/source/quality/status/createdAt/savedPath/message/sizeBytes。
 */
public class DownloadStore {

    public static class Entry {
        public String id;
        public String musicId;
        public String name;
        public String singer;
        public String albumName;
        public String source;
        public String quality;
        public String status; // completed / failed / downloading
        public long createdAt;
        public String savedPath;
        public String message;
        public long sizeBytes;

        public boolean isCompleted() {
            return "completed".equals(status);
        }
    }

    private static final String PREFS = "download_history_v1";
    private static DownloadStore instance;

    private final SharedPreferences prefs;

    private DownloadStore(Context context) {
        prefs = context.getApplicationContext()
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static synchronized DownloadStore get(Context context) {
        if (instance == null) instance = new DownloadStore(context);
        return instance;
    }

    public List<Entry> load() {
        List<Entry> result = new ArrayList<>();
        String raw = prefs.getString("data", "[]");
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                Entry entry = new Entry();
                entry.id = obj.optString("id", UUID.randomUUID().toString());
                entry.musicId = obj.optString("musicId");
                entry.name = obj.optString("name");
                entry.singer = obj.optString("singer");
                entry.albumName = obj.optString("albumName");
                entry.source = obj.optString("source");
                entry.quality = obj.optString("quality");
                entry.status = obj.optString("status", "completed");
                entry.createdAt = obj.optLong("createdAt");
                entry.savedPath = obj.optString("savedPath");
                entry.message = obj.optString("message");
                entry.sizeBytes = obj.optLong("sizeBytes");
                result.add(entry);
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    public void add(Entry entry) {
        List<Entry> all = load();
        all.add(0, entry);
        save(all);
    }

    public void update(String id, Entry entry) {
        List<Entry> all = load();
        for (int i = 0; i < all.size(); i++) {
            if (all.get(i).id.equals(id)) {
                all.set(i, entry);
                break;
            }
        }
        save(all);
    }

    public void delete(String id) {
        List<Entry> all = load();
        all.removeIf(e -> e.id.equals(id));
        save(all);
    }

    private void save(List<Entry> all) {
        try {
            JSONArray array = new JSONArray();
            for (Entry e : all) {
                JSONObject obj = new JSONObject();
                obj.put("id", e.id);
                obj.put("musicId", e.musicId);
                obj.put("name", e.name);
                obj.put("singer", e.singer);
                obj.put("albumName", e.albumName);
                obj.put("source", e.source);
                obj.put("quality", e.quality);
                obj.put("status", e.status);
                obj.put("createdAt", e.createdAt);
                obj.put("savedPath", e.savedPath);
                obj.put("message", e.message);
                obj.put("sizeBytes", e.sizeBytes);
                array.put(obj);
            }
            prefs.edit().putString("data", array.toString()).apply();
        } catch (Exception ignored) {
        }
    }
}
