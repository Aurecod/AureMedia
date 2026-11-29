package com.fongmi.android.tv.music.store;

import com.fongmi.android.tv.music.model.MusicSource;
import com.fongmi.android.tv.music.model.Quality;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 音源记录（CyShineMusic MusicSourceRecord 等价，script 内嵌）。
 */
public class MusicSourceRecord {

    public String id;
    public String name;
    public String description;
    public String author;
    public String homepage;
    public String version;
    public String origin;
    public long importedAt;
    public long updatedAt;
    public Map<MusicSource, List<Quality>> capabilities;
    public String lastError;
    public String script;

    public MusicSourceRecord() {
        this.capabilities = new HashMap<>();
        this.importedAt = System.currentTimeMillis();
        this.updatedAt = System.currentTimeMillis();
    }

    public String runtimeKey() {
        return id + ":" + updatedAt;
    }

    public boolean supports(MusicSource source) {
        return capabilities.containsKey(source);
    }

    public List<Quality> qualitiesFor(MusicSource source) {
        List<Quality> list = capabilities.get(source);
        return list == null ? new ArrayList<>() : list;
    }

    /** 解析运行时 capabilities（对齐 CyShineMusic parseRuntimeCapabilities）。 */
    @SuppressWarnings("unchecked")
    public static Map<MusicSource, List<Quality>> parseRuntimeCapabilities(Object raw) {
        Map<MusicSource, List<Quality>> result = new HashMap<>();
        if (!(raw instanceof Map)) return result;
        Object sources = ((Map<String, Object>) raw).get("sources");
        if (!(sources instanceof Map)) return result;
        for (Map.Entry<String, Object> e : ((Map<String, Object>) sources).entrySet()) {
            MusicSource source = MusicSource.tryFromCode(e.getKey());
            if (source == null || source == MusicSource.ALL) continue;
            if (!(e.getValue() instanceof Map)) continue;
            Map<String, Object> value = (Map<String, Object>) e.getValue();
            Object actions = value.get("actions");
            if (!(actions instanceof List) ||
                !((List<Object>) actions).contains("musicUrl")) continue;
            List<Quality> qualities = new ArrayList<>();
            Object rawQualities = value.get("qualitys");
            if (rawQualities instanceof List) {
                for (Object item : (List<Object>) rawQualities) {
                    Quality quality = Quality.tryFromCode(String.valueOf(item));
                    if (quality != null && !qualities.contains(quality)) {
                        qualities.add(quality);
                    }
                }
            }
            result.put(source, qualities);
        }
        return result;
    }

    public JSONObject toJson() throws Exception {
        JSONObject json = new JSONObject();
        json.put("id", id);
        json.put("name", name == null ? "" : name);
        json.put("description", description == null ? "" : description);
        json.put("author", author == null ? "" : author);
        json.put("homepage", homepage == null ? "" : homepage);
        json.put("version", version == null ? "" : version);
        json.put("origin", origin == null ? "" : origin);
        json.put("importedAt", importedAt);
        json.put("updatedAt", updatedAt);
        json.put("script", script == null ? "" : script);
        JSONObject caps = new JSONObject();
        for (Map.Entry<MusicSource, List<Quality>> e : capabilities.entrySet()) {
            JSONArray qualities = new JSONArray();
            for (Quality q : e.getValue()) qualities.put(q.getCode());
            JSONObject entry = new JSONObject();
            entry.put("actions", new JSONArray().put("musicUrl"));
            entry.put("qualitys", qualities);
            caps.put(e.getKey().getCode(), entry);
        }
        json.put("capabilities", caps);
        if (lastError != null) json.put("lastError", lastError);
        return json;
    }

    public static MusicSourceRecord fromJson(JSONObject json) {
        MusicSourceRecord record = new MusicSourceRecord();
        record.id = json.optString("id", "");
        record.name = json.optString("name", "未命名音源");
        record.description = json.optString("description", "");
        record.author = json.optString("author", "");
        record.homepage = json.optString("homepage", "");
        record.version = json.optString("version", "");
        record.origin = json.optString("origin", "");
        record.importedAt = json.optLong("importedAt", System.currentTimeMillis());
        record.updatedAt = json.optLong("updatedAt", System.currentTimeMillis());
        record.script = json.optString("script", "");
        record.lastError = json.has("lastError") ? json.optString("lastError") : null;
        JSONObject caps = json.optJSONObject("capabilities");
        if (caps != null) {
            for (java.util.Iterator<String> it = caps.keys(); it.hasNext(); ) {
                String code = it.next();
                MusicSource source = MusicSource.tryFromCode(code);
                if (source == null || source == MusicSource.ALL) continue;
                JSONObject entry = caps.optJSONObject(code);
                if (entry == null) continue;
                List<Quality> qualities = new ArrayList<>();
                JSONArray qualitys = entry.optJSONArray("qualitys");
                if (qualitys != null) {
                    for (int i = 0; i < qualitys.length(); i++) {
                        Quality q = Quality.tryFromCode(qualitys.optString(i));
                        if (q != null && !qualities.contains(q)) qualities.add(q);
                    }
                }
                record.capabilities.put(source, qualities);
            }
        }
        return record;
    }
}
