package com.fongmi.android.tv.music.source;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * lx-music 音源脚本头部元数据解析（@name/@description/@author/@homepage/@version）。
 * 兼容块注释 /* ... *\/ 与行注释 // ... 两种风格。
 */
public final class MusicSourceMetadataParser {

    private static final Pattern[] PATTERNS = {
        Pattern.compile("@(name|description|author|homepage|version)\\s*[:：]\\s*([^\\r\\n*]+)"),
        Pattern.compile("@(name|description|author|homepage|version)\\s*[:：]\\s*([^\\r\\n]+)"),
    };

    private MusicSourceMetadataParser() {}

    public static Map<String, String> parse(String script) {
        Map<String, String> result = new HashMap<>();
        if (script == null) return result;
        for (Pattern pattern : PATTERNS) {
            Matcher matcher = pattern.matcher(script);
            while (matcher.find()) {
                String key = matcher.group(1).trim();
                String value = matcher.group(2).trim();
                if (!result.containsKey(key)) result.put(key, value);
            }
        }
        // 清理行尾注释残留
        for (Map.Entry<String, String> e : result.entrySet()) {
            String v = e.getValue();
            int idx = v.indexOf("*/");
            if (idx >= 0) v = v.substring(0, idx);
            int line = v.indexOf('\n');
            if (line >= 0) v = v.substring(0, line);
            e.setValue(v.trim());
        }
        return result;
    }

    public static String nameOf(String script, String fallback) {
        String name = parse(script).get("name");
        return (name == null || name.isEmpty()) ? fallback : name;
    }
}
