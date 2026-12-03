package com.fongmi.android.tv.music.api;

import com.fongmi.android.tv.music.model.MusicInfo;
import com.fongmi.android.tv.music.model.MusicMeta;
import com.fongmi.android.tv.music.model.Quality;
import com.fongmi.android.tv.music.model.QualityOption;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 网易云 catalog（榜单详情），对齐 CyShineMusic wy_catalog + PlaylistSdk.parseWySong。
 * 数据字段：songId/name/ar(singer)/al(album)/dt(时长)/h/m/l/sq/hr(音质)。
 */
public class NeteaseApi {

    private static final String BASE = "https://music.163.com/api";
    private static final Map<String, String> HEADERS = new HashMap<>();
    static {
        HEADERS.put("Referer", "https://music.163.com/");
    }

    private NeteaseApi() {}

    /** 榜单详情回调。 */
    public interface MusicNetCallback {
        void onTracks(List<MusicInfo> result);
        void onError(String message);
        /** ★ 详情头部信息（歌单/榜单名、封面、创建者）。默认空实现，不关心可忽略。 */
        default void onHeader(String name, String cover, String creator) { }
    }

    /** 取第一个非空字段值。 */
    private static String firstNonEmpty(JSONObject obj, String... keys) {
        if (obj == null) return "";
        for (String k : keys) {
            String v = obj.optString(k, "");
            if (!v.isEmpty()) return v;
        }
        return "";
    }

    /** 榜单详情：GET /api/v6/playlist/detail → trackIds（全）+ song/detail 分批取全部。
     *  ★ 修复：网易云 `/v6/playlist/detail` 的 `n` 参数无效，**恒只返回前 10 首 tracks**
     *  （trackIds 完整）。改为先拿 trackIds，再按每批 1000 用 `/song/detail?ids=` 取全部。
     *  对齐 Q-music：`getList(trackIds.slice(rangeStart,...))` 分批。 */
    public static void playlistDetail(String boardId, MusicNetCallback callback) {
        String url = BASE + "/v6/playlist/detail?id=" + boardId + "&n=100000";
        MusicNet.get(url, HEADERS, new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                try {
                    int code = json.optInt("code", -1);
                    if (code != 200) {
                        callback.onError(code == -462 || code == -460
                            ? "网易云暂时限制了此内容的访问，请稍后重试或切换音乐平台"
                            : "网易云详情暂时不可用");
                        return;
                    }
                    JSONObject playlist = json.optJSONObject("playlist");
                    // ★ 头部信息：歌单名/封面/创建者（榜单与歌单详情共用）
                    if (playlist != null) {
                        String pname = playlist.optString("name", "");
                        String pcover = firstNonEmpty(playlist, "coverImgUrl", "picUrl");
                        String pcre = playlist.optJSONObject("creator") == null
                            ? "" : playlist.optJSONObject("creator").optString("nickname", "");
                        callback.onHeader(pname, pcover, pcre);
                    }
                    List<MusicInfo> acc = new ArrayList<>();
                    // 先收 tracks（前 10 首，接口保证）
                    JSONArray tracks = playlist == null ? null : playlist.optJSONArray("tracks");
                    if (tracks != null) {
                        for (int i = 0; i < tracks.length(); i++) {
                            MusicInfo info = parseSong(tracks.optJSONObject(i));
                            if (info != null) acc.add(info);
                        }
                    }
                    JSONArray trackIds = playlist == null ? null : playlist.optJSONArray("trackIds");
                    int total = trackIds == null ? 0 : trackIds.length();
                    if (total <= acc.size()) {
                        callback.onTracks(acc); // 已拿全
                    } else {
                        fetchSongDetails(trackIds, acc.size(), acc, callback); // 分批补齐
                    }
                } catch (Exception e) {
                    callback.onError(e.getMessage());
                }
            }

            @Override
            public void onError(String message) {
                callback.onError(message);
            }
        });
    }

    /** 按 trackIds 分批 song/detail 补齐剩余歌曲。每批 1000。 */
    private static void fetchSongDetails(final JSONArray trackIds, final int start,
                                         final List<MusicInfo> acc,
                                         final MusicNetCallback callback) {
        StringBuilder sb = new StringBuilder("[");
        int batch = 0;
        for (int i = start; i < trackIds.length() && batch < 1000; i++) {
            if (batch > 0) sb.append(",");
            JSONObject t = trackIds.optJSONObject(i);
            sb.append(t == null ? "0" : t.optLong("id", 0L));
            batch++;
        }
        sb.append("]");
        final int count = batch; // ★ 捕获 final：batch 被 ++ 修改，匿名类不能直接引用
        MusicNet.get(BASE + "/song/detail?ids=" + sb.toString(), HEADERS, new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                try {
                    JSONArray songs = json.optJSONArray("songs");
                    if (songs != null) {
                        for (int i = 0; i < songs.length(); i++) {
                            MusicInfo info = parseSong(songs.optJSONObject(i));
                            if (info != null) acc.add(info);
                        }
                    }
                    if (start + count >= trackIds.length()) {
                        callback.onTracks(acc); // 全部取完
                    } else {
                        fetchSongDetails(trackIds, start + count, acc, callback);
                    }
                } catch (Exception e) {
                    callback.onError(e.getMessage());
                }
            }

            @Override
            public void onError(String message) {
                callback.onError(message);
            }
        });
    }

    /** 解析单曲（对齐 parseWySong）。 */
    public static MusicInfo parseSong(JSONObject item) {
        if (item == null || !item.has("id")) return null;
        List<QualityOption> qualities = new ArrayList<>();
        addQuality(qualities, Quality.FLAC24BIT, firstMap(item, "hr", "hrMusic"));
        addQuality(qualities, Quality.FLAC, firstMap(item, "sq", "sqMusic"));
        addQuality(qualities, Quality.K320, firstMap(item, "h", "hMusic"));
        addQuality(qualities, Quality.K192, firstMap(item, "m", "mMusic"));
        addQuality(qualities, Quality.K128, firstMap(item, "l", "lMusic"));
        if (qualities.isEmpty()) {
            addQuality(qualities, Quality.K128, firstMap(item, "bMusic"));
        }

        MusicInfo info = new MusicInfo();
        info.id = String.valueOf(item.opt("id"));
        info.name = item.optString("name", "");
        info.source = com.fongmi.android.tv.music.model.MusicSource.WY;
        JSONArray artists = item.optJSONArray("ar");
        if (artists == null) artists = item.optJSONArray("artists");
        info.singer = singerOf(artists);
        long dt = item.optLong("dt", item.optLong("duration", 0));
        info.interval = formatPlayTime(dt / 1000);

        JSONObject album = item.optJSONObject("al");
        if (album == null) album = item.optJSONObject("album");
        String albumName = album == null ? "" : album.optString("name", "");
        Object albumId = album == null ? null : album.opt("id");
        String picUrl = album == null ? null : album.optString("picUrl", "");
        if (picUrl != null && picUrl.startsWith("http://")) picUrl = picUrl.replace("http://", "https://");

        MusicMeta meta = new MusicMeta();
        meta.songId = item.opt("id");
        // ★ 对齐原版 wy：metaId 未设（原版 wy 只有 songId）。resolve payload 的
        // songId 字段会在 toOldMusicInfoJson 里回落 meta.songId，脚本仍能拿到 id。
        meta.metaId = null;
        meta.albumName = albumName;
        meta.picUrl = picUrl;
        meta.albumId = albumId;
        meta.qualitys = qualities;
        Map<String, Object> raw = new HashMap<>();
        raw.put("songId", item.opt("id"));
        raw.put("albumName", albumName);
        raw.put("picUrl", picUrl == null ? "" : picUrl);
        raw.put("qualitys", qualityListToMap(qualities));
        if (albumId != null) raw.put("albumId", albumId);
        meta.raw = raw;
        info.meta = meta;
        info.raw = raw;
        return info;
    }

    private static JSONObject firstMap(JSONObject item, String... keys) {
        for (String key : keys) {
            JSONObject obj = item.optJSONObject(key);
            if (obj != null) return obj;
        }
        return null;
    }

    private static void addQuality(List<QualityOption> qualities, Quality type, JSONObject obj) {
        if (obj == null) return;
        String size = obj.optString("size", "");
        if (size.isEmpty()) return;
        QualityOption option = new QualityOption();
        option.type = type;
        option.size = size;
        qualities.add(option);
    }

    private static String singerOf(JSONArray artists) {
        if (artists == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < artists.length(); i++) {
            JSONObject artist = artists.optJSONObject(i);
            if (artist == null) continue;
            String name = artist.optString("name", "");
            if (name.isEmpty()) continue;
            if (sb.length() > 0) sb.append("、");
            sb.append(name);
        }
        return sb.toString();
    }

    private static String formatPlayTime(long seconds) {
        long m = seconds / 60;
        long s = seconds % 60;
        return m + ":" + String.format("%02d", s);
    }

    private static JSONArray qualityListToMap(List<QualityOption> qualities) {
        JSONArray array = new JSONArray();
        for (QualityOption q : qualities) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("type", q.type.getCode());
                if (q.size != null) obj.put("size", q.size);
                if (q.hash != null) obj.put("hash", q.hash);
                if (q.mediaInfo != null) obj.put("mediaInfo", q.mediaInfo);
                array.put(obj);
            } catch (Exception ignored) {
            }
        }
        return array;
    }

    private static JSONArray toJson(List<MusicInfo> list) throws Exception {
        JSONArray array = new JSONArray();
        for (MusicInfo info : list) {
            JSONObject obj = new JSONObject();
            obj.put("id", info.id);
            obj.put("name", info.name);
            obj.put("singer", info.singer);
            obj.put("source", info.source.getCode());
            if (info.interval != null) obj.put("interval", info.interval);
            obj.put("meta", new JSONObject(info.meta.raw == null ? new HashMap<>() : info.meta.raw));
            array.put(obj);
        }
        return array;
    }
}
