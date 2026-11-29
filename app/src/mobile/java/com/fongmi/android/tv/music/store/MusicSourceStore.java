package com.fongmi.android.tv.music.store;

import android.content.Context;
import android.content.SharedPreferences;

import com.fongmi.android.tv.music.model.MusicSource;
import com.fongmi.android.tv.music.model.Quality;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 音源存储（CyShineMusic MusicSourceStore 等价，脚本内嵌 SharedPreferences）。
 * keys：music_source_records_v1 / enabled_music_source_ids_v2 / active_music_source_id_v1。
 */
public class MusicSourceStore {

    private static final String RECORDS_KEY = "music_source_records_v1";
    private static final String ENABLED_KEY = "enabled_music_source_ids_v2";
    private static final String ACTIVE_KEY = "active_music_source_id_v1";
    public static final int MAX_ENABLED = 5;

    private final SharedPreferences prefs;

    public MusicSourceStore(Context context) {
        this.prefs = context.getApplicationContext()
            .getSharedPreferences("music_source_store", Context.MODE_PRIVATE);
    }

    public List<MusicSourceRecord> load() {
        List<MusicSourceRecord> records = new ArrayList<>();
        String raw = prefs.getString(RECORDS_KEY, null);
        if (raw != null && !raw.isEmpty()) {
            try {
                JSONArray array = new JSONArray(raw);
                for (int i = 0; i < array.length(); i++) {
                    MusicSourceRecord record = MusicSourceRecord.fromJson(array.optJSONObject(i));
                    if (record.id != null && !record.id.isEmpty() && record.script != null && !record.script.isEmpty()) {
                        records.add(record);
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return records;
    }

    public List<String> enabledIds() {
        return new ArrayList<>(prefs.getStringSet(ENABLED_KEY, new java.util.HashSet<>()));
    }

    public String activeId() {
        return prefs.getString(ACTIVE_KEY, null);
    }

    public void save(List<MusicSourceRecord> records, List<String> enabledIds) {
        try {
            JSONArray array = new JSONArray();
            for (MusicSourceRecord record : records) array.put(record.toJson());
            prefs.edit().putString(RECORDS_KEY, array.toString()).apply();
        } catch (Exception ignored) {
        }
        prefs.edit().putStringSet(ENABLED_KEY, new java.util.HashSet<>(enabledIds)).apply();
        String primary = enabledIds.isEmpty() ? null : enabledIds.get(0);
        SharedPreferences.Editor editor = prefs.edit();
        if (primary == null) editor.remove(ACTIVE_KEY);
        else editor.putString(ACTIVE_KEY, primary);
        editor.apply();
    }

    public void saveEnabled(List<String> enabledIds) {
        prefs.edit().putStringSet(ENABLED_KEY, new java.util.HashSet<>(enabledIds)).apply();
        String primary = enabledIds.isEmpty() ? null : enabledIds.get(0);
        SharedPreferences.Editor editor = prefs.edit();
        if (primary == null) editor.remove(ACTIVE_KEY);
        else editor.putString(ACTIVE_KEY, primary);
        editor.apply();
    }

    public MusicSourceRecord find(List<MusicSourceRecord> records, String id) {
        for (MusicSourceRecord r : records) if (r.id.equals(id)) return r;
        return null;
    }

    /** 当前启用且有指定平台能力的音源（按启用序）。 */
    public List<MusicSourceRecord> enabledFor(List<MusicSourceRecord> records,
                                              List<String> enabledIds,
                                              MusicSource source) {
        List<MusicSourceRecord> result = new ArrayList<>();
        for (String id : enabledIds) {
            MusicSourceRecord record = find(records, id);
            if (record != null && record.supports(source)) result.add(record);
        }
        return result;
    }

    public List<MusicSourceRecord> enabledRecords(List<MusicSourceRecord> records,
                                                  List<String> enabledIds) {
        List<MusicSourceRecord> result = new ArrayList<>();
        for (String id : enabledIds) {
            MusicSourceRecord record = find(records, id);
            if (record != null) result.add(record);
        }
        return result;
    }

    public static boolean isValidSourceCode(String code) {
        return MusicSource.tryFromCode(code) != null;
    }

    public static boolean isValidQualityCode(String code) {
        return Quality.tryFromCode(code) != null;
    }
}
