package com.fongmi.android.tv.music.model;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 歌词（LRC 解析，对齐 CyShineMusic LyricInfo + lyric_builder）。
 * 行：时间戳 + 文本，支持 [mm:ss.xx] 与 [mm:ss]。
 */
public class LyricInfo {

    public static class LyricLine {
        public long timeMs;
        public String text;
        public String translation;

        public LyricLine(long timeMs, String text) {
            this.timeMs = timeMs;
            this.text = text;
        }
    }

    public String lyric = "";
    public String tlyric;
    public String rlyric;
    public String lxlyric;
    public List<LyricLine> lines = new ArrayList<>();

    public boolean isEmpty() {
        return lyric == null || lyric.trim().isEmpty();
    }

    /** 解析 LRC 文本 → 行列表（按时间排序）。 */
    public void parse(String lrc) {
        lines.clear();
        if (lrc == null) return;
        for (String raw : lrc.split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
            Matcher m = TIME_FIELD.matcher(line);
            if (!m.find()) continue;
            String timeField = m.group();
            String text = line.substring(timeField.length()).trim();
            Matcher tm = TIME_TOKEN.matcher(timeField);
            while (tm.find()) {
                long ms = parseTime(tm.group());
                if (ms >= 0 && !text.isEmpty()) lines.add(new LyricLine(ms, text));
            }
        }
        lines.sort((a, b) -> Long.compare(a.timeMs, b.timeMs));
    }

    private static final Pattern TIME_FIELD = Pattern.compile("^\\[(?:\\d{1,3}:\\d{1,3}(?:\\.\\d{1,3})?){1,3}\\]+");
    private static final Pattern TIME_TOKEN = Pattern.compile("\\d{1,3}:\\d{1,3}(?:\\.\\d{1,3})?");

    private static long parseTime(String token) {
        try {
            String[] parts = token.split(":");
            if (parts.length < 2) return -1;
            double seconds = Double.parseDouble(parts[parts.length - 1]);
            double minutes = Double.parseDouble(parts[parts.length - 2]);
            return (long) (minutes * 60000 + seconds * 1000);
        } catch (Exception e) {
            return -1;
        }
    }

    /** 当前行索引（按 positionMs 定位）。 */
    public int lineAt(long positionMs) {
        int index = 0;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).timeMs <= positionMs) index = i;
            else break;
        }
        return index;
    }

    public LyricLine line(int index) {
        if (lines.isEmpty() || index < 0 || index >= lines.size()) return null;
        return lines.get(index);
    }
}
