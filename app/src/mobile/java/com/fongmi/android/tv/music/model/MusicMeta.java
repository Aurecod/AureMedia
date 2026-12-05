package com.fongmi.android.tv.music.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 音乐元数据（CyShineMusic MusicMeta 等价）。
 * raw 保留平台原始字段，回传音源脚本时原样透传。
 */
public class MusicMeta {

    public Object songId;
    public String albumName;
    public String picUrl;
    public Object albumId;
    public List<QualityOption> qualitys;
    public String hash;
    public String strMediaMid;
    public Object metaId;
    public String albumMid;
    public String copyrightId;
    public String lrcUrl;
    public String mrcUrl;
    public String trcUrl;
    public Map<String, Object> raw;

    public static MusicMeta fromMap(Map<String, Object> json) {
        MusicMeta meta = new MusicMeta();
        meta.raw = json == null ? new HashMap<>() : json;
        Object rawQualitys = json == null ? null : json.get("qualitys");
        meta.qualitys = new ArrayList<>();
        if (rawQualitys instanceof List) {
            for (Object item : (List<?>) rawQualitys) {
                if (item instanceof Map) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> map = (Map<String, Object>) item;
                    meta.qualitys.add(QualityOption.fromMap(map));
                }
            }
        }
        meta.songId = json == null ? "" : json.getOrDefault("songId", "");
        meta.albumName = json == null ? "" : String.valueOf(json.getOrDefault("albumName", ""));
        meta.picUrl = json == null ? null : str(json.get("picUrl"));
        meta.albumId = json == null ? null : json.get("albumId");
        meta.hash = json == null ? null : str(json.get("hash"));
        meta.strMediaMid = json == null ? null : str(json.get("strMediaMid"));
        // ★ metaId 键名对齐栖弦：优先 "id"（MusicMeta.fromJson 用 json['id']，
        //   见 cyshine lib/core/models/music_info.dart:68），回退 "metaId"。
        //   音源脚本回传 id 时旧实现读 metaId 恒为 null → 「无法获取歌曲ID」家族。
        meta.metaId = json == null ? null
            : json.containsKey("id") ? json.get("id") : json.get("metaId");
        meta.albumMid = json == null ? null : str(json.get("albumMid"));
        meta.copyrightId = json == null ? null : str(json.get("copyrightId"));
        meta.lrcUrl = json == null ? null : str(json.get("lrcUrl"));
        meta.mrcUrl = json == null ? null : str(json.get("mrcUrl"));
        meta.trcUrl = json == null ? null : str(json.get("trcUrl"));
        return meta;
    }

    private static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    public List<QualityOption> sortedQualitys() {
        // ★ qualitys 可能为 null（Apple Music / 本地歌曲手工构造 meta 时不填），
        //   new ArrayList<>(null) 会 NPE → 下载/播放崩溃
        List<QualityOption> list = new ArrayList<>(
            qualitys == null ? new ArrayList<QualityOption>() : qualitys);
        list.sort((a, b) -> Integer.compare(
            a.type == null ? 99 : a.type.rank(),
            b.type == null ? 99 : b.type.rank()));
        return list;
    }

    public Quality bestQuality() {
        List<QualityOption> sorted = sortedQualitys();
        if (sorted.isEmpty()) return Quality.K128;
        Quality first = sorted.get(0) == null ? null : sorted.get(0).type;
        return first == null ? Quality.K128 : first;
    }
}
