package com.fongmi.android.tv.music.model;

import java.util.HashMap;
import java.util.Map;

/** 音乐信息（CyShineMusic MusicInfo 等价）。 */
public class MusicInfo {

    public String id;
    public String name;
    public String singer;
    public MusicSource source;
    public String interval;
    public MusicMeta meta;
    public Map<String, Object> raw;

    public static MusicInfo fromMap(Map<String, Object> json) {
        MusicInfo info = new MusicInfo();
        info.raw = json == null ? new HashMap<>() : json;
        Object metaRaw = json == null ? null : json.get("meta");
        Map<String, Object> metaMap = new HashMap<>();
        if (metaRaw instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> m = (Map<String, Object>) metaRaw;
            metaMap = m;
        }
        info.id = json == null ? "" : String.valueOf(json.getOrDefault("id", ""));
        info.name = json == null ? "" : String.valueOf(json.getOrDefault("name", ""));
        info.singer = json == null ? "" : String.valueOf(json.getOrDefault("singer", ""));
        info.source = MusicSource.fromCode(json == null ? "" : String.valueOf(json.getOrDefault("source", "")));
        info.interval = json == null ? null : str(json.get("interval"));
        info.meta = MusicMeta.fromMap(metaMap);
        return info;
    }

    private static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    public String albumName() {
        return meta == null || meta.albumName == null ? "" : meta.albumName;
    }
}
