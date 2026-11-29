package com.fongmi.android.tv.music.model;

import java.util.HashMap;
import java.util.Map;

/** 单个音质档位选项（type + size/hash/mediaInfo 透传）。 */
public class QualityOption {

    public Quality type;
    public String size;
    public String hash;
    public String mediaInfo;

    public static QualityOption fromMap(Map<String, Object> json) {
        QualityOption option = new QualityOption();
        option.type = Quality.fromCode(json.get("type") == null ? "128k" : String.valueOf(json.get("type")));
        option.size = json.get("size") == null ? null : String.valueOf(json.get("size"));
        option.hash = json.get("hash") == null ? null : String.valueOf(json.get("hash"));
        option.mediaInfo = json.get("mediaInfo") == null ? null : String.valueOf(json.get("mediaInfo"));
        return option;
    }

    public Map<String, Object> toMap() {
        Map<String, Object> map = new HashMap<>();
        map.put("type", type == null ? "128k" : type.getCode());
        if (size != null) map.put("size", size);
        if (hash != null) map.put("hash", hash);
        if (mediaInfo != null) map.put("mediaInfo", mediaInfo);
        return map;
    }
}
