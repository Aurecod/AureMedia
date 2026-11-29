package com.fongmi.android.tv.music.store;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 均衡器存储，1:1 对齐原版 EqualizerStore（bass_equalizer_settings_v1 JSON v2 + 30 内置预设）。
 */
public class EqualizerStore {

    public static final String KEY = "bass_equalizer_settings_v1";
    public static final int MAX_BANDS = 32;

    public static class Band {
        public String id, type;
        public double freq, gain, q;
        public boolean enabled = true;
        public Band(String id, String type, double freq, double gain, double q) {
            this.id = id; this.type = type; this.freq = freq; this.gain = gain; this.q = q;
        }
    }

    public static class Preset {
        public String id, name;
        public double inputGain;
        public Band[] bands;
        public Preset(String id, String name, double inputGain, Band[] bands) {
            this.id = id; this.name = name; this.inputGain = inputGain; this.bands = bands;
        }
    }

    // 30 个内置预设（从原版 equalizerPresets 1:1 提取）
    public static final Preset[] PRESETS = new Preset[]{
        new Preset("builtin.original", "原声", 0, new Band[]{}),
        new Preset("builtin.studio_reference", "录音室参考", -2.0, new Band[]{
            new Band("reference.foundation", "lowShelf", 90.0, 1.5, 0.707),
            new Band("reference.mud", "peaking", 320.0, -1.2, 1.1),
            new Band("reference.presence", "peaking", 3200.0, 1.5, 1.0),
            new Band("reference.air", "highShelf", 10000.0, 1.8, 0.707)}),
        new Preset("builtin.mix_translation", "混音校准", -2.0, new Band[]{
            new Band("translation.sub", "lowShelf", 75.0, -0.8, 0.707),
            new Band("translation.mud", "peaking", 250.0, -1.2, 1.1),
            new Band("translation.box", "peaking", 850.0, -0.7, 1.2),
            new Band("translation.presence", "peaking", 3000.0, 1.2, 1.0),
            new Band("translation.air", "highShelf", 11000.0, 1.5, 0.707)}),
        new Preset("builtin.low_mid_cleanup", "低中频清理", -1.5, new Band[]{
            new Band("cleanup.warmth", "peaking", 180.0, -1.2, 1.0),
            new Band("cleanup.mud", "peaking", 320.0, -3.0, 1.1),
            new Band("cleanup.box", "peaking", 650.0, -1.5, 1.2),
            new Band("cleanup.focus", "peaking", 2500.0, 1.0, 1.0)}),
        new Preset("builtin.smooth_treble", "柔顺高频", -1.0, new Band[]{
            new Band("smooth.balance", "lowShelf", 120.0, 1.0, 0.707),
            new Band("smooth.presence", "peaking", 3200.0, -1.0, 1.1),
            new Band("smooth.sibilance", "peaking", 5800.0, -2.5, 1.4),
            new Band("smooth.top", "highShelf", 10000.0, -1.5, 0.707)}),
        new Preset("builtin.air_and_detail", "空气感与细节", -3.0, new Band[]{
            new Band("detail.clean", "peaking", 420.0, -1.0, 1.0),
            new Band("detail.presence", "peaking", 2800.0, 1.2, 1.0),
            new Band("detail.texture", "peaking", 5800.0, 1.5, 1.1),
            new Band("detail.air", "highShelf", 10500.0, 3.0, 0.707)}),
        new Preset("builtin.sub_bass_extension", "超低频延伸", -5.0, new Band[]{
            new Band("subextension.depth", "lowShelf", 45.0, 4.5, 0.65),
            new Band("subextension.weight", "peaking", 72.0, 2.0, 0.9),
            new Band("subextension.transition", "peaking", 155.0, -1.2, 1.0),
            new Band("subextension.clean", "peaking", 320.0, -1.3, 1.1)}),
        new Preset("builtin.bass_boost", "低频解析", -4.0, new Band[]{
            new Band("bass.foundation", "lowShelf", 78.0, 3.2, 0.707),
            new Band("bass.punch", "peaking", 145.0, 2.0, 0.9),
            new Band("bass.mud", "peaking", 310.0, -1.8, 1.1),
            new Band("bass.box", "peaking", 720.0, -1.2, 1.2),
            new Band("bass.definition", "peaking", 2400.0, 0.8, 1.0)}),
        new Preset("builtin.vinyl", "黑胶", -2.5, new Band[]{
            new Band("vinyl.weight", "lowShelf", 120.0, 3.0, 0.707),
            new Band("vinyl.body", "peaking", 420.0, 1.8, 0.9),
            new Band("vinyl.edge", "peaking", 3200.0, -2.5, 1.0),
            new Band("vinyl.rolloff", "highShelf", 8500.0, -5.0, 0.707),
            new Band("vinyl.ceiling", "lowPass", 16000.0, 0.0, 0.707)}),
        new Preset("builtin.clear_vocals", "清澈人声", -4.5, new Band[]{
            new Band("vocal.rumble", "lowShelf", 110.0, -2.0, 0.707),
            new Band("vocal.mud", "peaking", 260.0, -3.0, 1.0),
            new Band("vocal.box", "peaking", 650.0, -1.5, 1.2),
            new Band("vocal.presence", "peaking", 2800.0, 5.0, 1.0),
            new Band("vocal.air", "highShelf", 9000.0, 3.5, 0.707)}),
        new Preset("builtin.female_vocals", "女声", -4.5, new Band[]{
            new Band("female.rumble", "lowShelf", 100.0, -2.5, 0.707),
            new Band("female.warmth", "peaking", 280.0, -2.0, 1.0),
            new Band("female.focus", "peaking", 3200.0, 4.8, 1.0),
            new Band("female.detail", "peaking", 7000.0, 2.5, 1.1),
            new Band("female.air", "highShelf", 11000.0, 2.5, 0.707)}),
        new Preset("builtin.male_vocals", "男声", -4.0, new Band[]{
            new Band("male.foundation", "lowShelf", 110.0, 2.5, 0.707),
            new Band("male.chest", "peaking", 280.0, 3.0, 0.9),
            new Band("male.nasal", "peaking", 900.0, -2.0, 1.2),
            new Band("male.focus", "peaking", 2200.0, 4.5, 1.0),
            new Band("male.air", "highShelf", 9000.0, 1.5, 0.707)}),
        new Preset("builtin.acoustic", "原声乐器", -4.0, new Band[]{
            new Band("acoustic.body", "lowShelf", 110.0, 2.5, 0.707),
            new Band("acoustic.mud", "peaking", 300.0, -2.5, 1.0),
            new Band("acoustic.wood", "peaking", 1600.0, 2.0, 1.0),
            new Band("acoustic.attack", "peaking", 4500.0, 3.8, 1.0),
            new Band("acoustic.air", "highShelf", 10000.0, 2.5, 0.707)}),
        new Preset("builtin.live_folk", "现场民谣", -5.0, new Band[]{
            new Band("folk.floor", "lowShelf", 90.0, 3.5, 0.707),
            new Band("folk.wood", "peaking", 260.0, 2.5, 0.9),
            new Band("folk.hollow", "peaking", 720.0, -2.5, 1.1),
            new Band("folk.voice", "peaking", 2500.0, 3.8, 1.0),
            new Band("folk.strings", "peaking", 7000.0, 3.0, 1.0),
            new Band("folk.air", "highShelf", 11000.0, 2.0, 0.707)}),
        new Preset("builtin.ancient_style_stereo", "古风立体声", -5.5, new Band[]{
            new Band("ancient.depth", "lowShelf", 90.0, 2.5, 0.707),
            new Band("ancient.warmth", "peaking", 190.0, 3.5, 0.9),
            new Band("ancient.space", "peaking", 520.0, -3.5, 1.0),
            new Band("ancient.pluck", "peaking", 1800.0, 3.0, 1.0),
            new Band("ancient.detail", "peaking", 5200.0, 4.5, 1.0),
            new Band("ancient.air", "highShelf", 10000.0, 3.5, 0.707)}),
        new Preset("builtin.concert", "演唱会", -6.5, new Band[]{
            new Band("concert.sub", "lowShelf", 75.0, 5.0, 0.707),
            new Band("concert.body", "peaking", 240.0, 2.5, 0.9),
            new Band("concert.clean", "peaking", 650.0, -3.5, 1.0),
            new Band("concert.presence", "peaking", 2600.0, 3.5, 1.0),
            new Band("concert.energy", "peaking", 7500.0, 4.5, 1.0),
            new Band("concert.air", "highShelf", 12000.0, 2.5, 0.707)}),
        new Preset("builtin.music_hall", "音乐厅", -5.0, new Band[]{
            new Band("hall.floor", "lowShelf", 85.0, 3.0, 0.707),
            new Band("hall.body", "peaking", 300.0, 3.2, 0.9),
            new Band("hall.space", "peaking", 850.0, -3.0, 1.0),
            new Band("hall.presence", "peaking", 2800.0, 2.5, 1.0),
            new Band("hall.air", "highShelf", 9500.0, 3.5, 0.707)}),
        new Preset("builtin.classical", "古典", -4.0, new Band[]{
            new Band("classical.depth", "lowShelf", 90.0, 2.5, 0.707),
            new Band("classical.clean", "peaking", 300.0, -1.5, 1.0),
            new Band("classical.strings", "peaking", 1800.0, 2.0, 1.0),
            new Band("classical.detail", "peaking", 4500.0, 2.8, 1.0),
            new Band("classical.air", "highShelf", 10000.0, 3.5, 0.707)}),
        new Preset("builtin.jazz", "爵士", -4.5, new Band[]{
            new Band("jazz.bass", "lowShelf", 100.0, 3.5, 0.707),
            new Band("jazz.body", "peaking", 320.0, 2.5, 0.9),
            new Band("jazz.clean", "peaking", 850.0, -2.5, 1.0),
            new Band("jazz.brass", "peaking", 3000.0, 2.5, 1.0),
            new Band("jazz.cymbal", "highShelf", 8500.0, 3.5, 0.707)}),
        new Preset("builtin.cinematic", "影院", -7.5, new Band[]{
            new Band("cinematic.sub", "lowShelf", 65.0, 7.0, 0.707),
            new Band("cinematic.weight", "peaking", 180.0, 3.0, 0.9),
            new Band("cinematic.space", "peaking", 700.0, -3.5, 1.0),
            new Band("cinematic.dialog", "peaking", 2400.0, 2.5, 1.0),
            new Band("cinematic.impact", "peaking", 6000.0, 3.5, 1.0),
            new Band("cinematic.air", "highShelf", 11000.0, 4.0, 0.707)}),
        new Preset("builtin.acg", "ACG", -5.5, new Band[]{
            new Band("acg.bass", "lowShelf", 85.0, 3.5, 0.707),
            new Band("acg.clean", "peaking", 320.0, -2.5, 1.0),
            new Band("acg.space", "peaking", 1100.0, -1.5, 1.0),
            new Band("acg.vocal", "peaking", 3400.0, 5.5, 1.0),
            new Band("acg.sparkle", "peaking", 7500.0, 3.5, 1.0),
            new Band("acg.air", "highShelf", 11000.0, 2.5, 0.707)}),
        new Preset("builtin.hip_hop", "嘻哈", -7.5, new Band[]{
            new Band("hiphop.sub", "lowShelf", 70.0, 7.5, 0.707),
            new Band("hiphop.punch", "peaking", 160.0, 4.0, 0.9),
            new Band("hiphop.clean", "peaking", 500.0, -3.5, 1.0),
            new Band("hiphop.voice", "peaking", 2200.0, 3.0, 1.0),
            new Band("hiphop.snap", "highShelf", 8500.0, 4.0, 0.707)}),
        new Preset("builtin.electronic", "电子", -6.5, new Band[]{
            new Band("electronic.sub", "lowShelf", 70.0, 6.0, 0.707),
            new Band("electronic.clean", "peaking", 280.0, -2.5, 1.0),
            new Band("electronic.space", "peaking", 1000.0, -2.5, 1.0),
            new Band("electronic.lead", "peaking", 4000.0, 4.5, 1.0),
            new Band("electronic.air", "highShelf", 9000.0, 4.5, 0.707)}),
        new Preset("builtin.dance", "舞曲", -6.5, new Band[]{
            new Band("dance.sub", "lowShelf", 75.0, 6.0, 0.707),
            new Band("dance.kick", "peaking", 170.0, 3.0, 0.9),
            new Band("dance.clean", "peaking", 520.0, -3.5, 1.0),
            new Band("dance.lead", "peaking", 2800.0, 3.5, 1.0),
            new Band("dance.sparkle", "highShelf", 8500.0, 4.5, 0.707)}),
        new Preset("builtin.rock", "摇滚", -5.5, new Band[]{
            new Band("rock.kick", "lowShelf", 90.0, 4.0, 0.707),
            new Band("rock.body", "peaking", 200.0, 2.5, 0.9),
            new Band("rock.mud", "peaking", 450.0, -3.5, 1.0),
            new Band("rock.guitar", "peaking", 1800.0, 3.5, 1.0),
            new Band("rock.attack", "peaking", 4200.0, 4.5, 1.0),
            new Band("rock.air", "highShelf", 10000.0, 2.0, 0.707)}),
        new Preset("builtin.metal", "金属", -6.5, new Band[]{
            new Band("metal.kick", "lowShelf", 85.0, 5.0, 0.707),
            new Band("metal.mud", "peaking", 280.0, -3.5, 1.0),
            new Band("metal.box", "peaking", 800.0, -2.5, 1.0),
            new Band("metal.guitar", "peaking", 2200.0, 4.5, 1.0),
            new Band("metal.attack", "peaking", 5000.0, 5.5, 1.0),
            new Band("metal.air", "highShelf", 11000.0, 2.5, 0.707)}),
        new Preset("builtin.warm", "温暖", -1.5, new Band[]{
            new Band("warm.low_shelf", "lowShelf", 140.0, 3.0, 0.707),
            new Band("warm.edge", "peaking", 3500.0, -1.5, 1.0),
            new Band("warm.high_shelf", "highShelf", 10000.0, -2.0, 0.707)}),
        new Preset("builtin.bright", "明亮", -2.0, new Band[]{
            new Band("bright.presence", "peaking", 4000.0, 2.0, 1.0),
            new Band("bright.high_shelf", "highShelf", 9500.0, 3.5, 0.707)}),
        new Preset("builtin.lo_fi", "Lo-Fi", -3.5, new Band[]{
            new Band("lofi.floor", "highPass", 65.0, 0.0, 0.707),
            new Band("lofi.weight", "lowShelf", 160.0, 3.5, 0.707),
            new Band("lofi.box", "peaking", 450.0, 3.0, 1.0),
            new Band("lofi.presence", "peaking", 2500.0, -3.5, 1.0),
            new Band("lofi.ceiling", "lowPass", 9000.0, 0.0, 0.707)}),
        new Preset("builtin.late_night", "深夜", -4.5, new Band[]{
            new Band("night.bass", "lowShelf", 100.0, 4.5, 0.707),
            new Band("night.warmth", "peaking", 320.0, 2.5, 0.9),
            new Band("night.presence", "peaking", 2800.0, -2.5, 1.0),
            new Band("night.soft", "highShelf", 7500.0, -5.0, 0.707)}),
    };

    private final SharedPreferences prefs;
    public final String enabled, inputGainDb, outputGainDb, presetId;
    public final List<Band> bands;

    private EqualizerStore(SharedPreferences prefs, String enabled, String inputGainDb,
                           String outputGainDb, String presetId, List<Band> bands) {
        this.prefs = prefs; this.enabled = enabled; this.inputGainDb = inputGainDb;
        this.outputGainDb = outputGainDb; this.presetId = presetId; this.bands = bands;
    }

    public static EqualizerStore load(Context context) {
        SharedPreferences prefs = context.getSharedPreferences("music_prefs", Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY, "");
        try {
            if (raw == null || raw.isEmpty()) return fallback(prefs);
            JSONObject o = new JSONObject(raw);
            List<Band> bands = new ArrayList<>();
            JSONArray arr = o.optJSONArray("bands");
            if (arr != null) for (int i = 0; i < arr.length(); i++) {
                JSONObject b = arr.getJSONObject(i);
                Band band = new Band(b.optString("id", ""), b.optString("type", "peaking"),
                    clamp(b.optDouble("frequency", b.optDouble("frequencyHz", 1000)), 20, 20000),
                    b.optString("type").equals("lowPass") || b.optString("type").equals("highPass") ? 0
                        : clamp(b.optDouble("gain", b.optDouble("gainDb", 0)), -24, 24),
                    clamp(b.optDouble("q", b.optDouble("q", 0.707)), 0.1, 10));
                band.enabled = b.optBoolean("enabled", true);
                bands.add(band);
            }
            return new EqualizerStore(prefs,
                String.valueOf(o.optBoolean("enabled", false)),
                String.valueOf(clamp(o.optDouble("inputGainDb", 0), -24, 24)),
                String.valueOf(clamp(o.optDouble("outputGainDb", 0), -24, 24)),
                o.optString("presetId", "builtin.original"), bands);
        } catch (Exception e) {
            prefs.edit().remove(KEY).apply();
            return fallback(prefs);
        }
    }

    private static EqualizerStore fallback(SharedPreferences prefs) {
        return new EqualizerStore(prefs, "false", "0", "0", "builtin.original", new ArrayList<>());
    }

    public boolean isEnabled() { return Boolean.parseBoolean(enabled); }
    public double inputGain() { return Double.parseDouble(inputGainDb); }
    public double outputGain() { return Double.parseDouble(outputGainDb); }

    public String summary() {
        if (!isEnabled()) return "已关闭 · 参数会保留";
        String label = "自定义";
        for (Preset p : PRESETS) if (p.id.equals(presetId)) { label = p.name; break; }
        int active = 0; for (Band b : bands) if (b.enabled) active++;
        return label + " · " + active + "/" + bands.size() + " 段启用";
    }

    public void save(boolean enabled, double inputGain, double outputGain, List<Band> bands, String presetId) {
        try {
            JSONObject o = new JSONObject();
            o.put("version", 2);
            o.put("enabled", enabled);
            o.put("inputGainDb", inputGain);
            o.put("outputGainDb", outputGain);
            o.put("presetId", presetId);
            JSONArray arr = new JSONArray();
            for (Band b : bands) {
                JSONObject bo = new JSONObject();
                bo.put("id", b.id); bo.put("type", b.type); bo.put("frequency", b.freq);
                bo.put("gain", b.gain); bo.put("q", b.q); bo.put("enabled", b.enabled);
                arr.put(bo);
            }
            o.put("bands", arr);
            prefs.edit().putString(KEY, o.toString()).apply();
        } catch (Exception ignored) {}
    }

    public void reset() {
        prefs.edit().remove(KEY).apply();
    }

    public void applyPreset(Preset p) {
        List<Band> bands = new ArrayList<>();
        for (Band b : p.bands) bands.add(new Band(b.id, b.type, b.freq, b.gain, b.q));
        save(isEnabled(), p.inputGain, 0, bands, p.id);
    }

    private static double clamp(double v, double lo, double hi) { return v < lo ? lo : v > hi ? hi : v; }
}
