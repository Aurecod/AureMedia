package com.fongmi.android.tv.music.api;

import com.fongmi.android.tv.music.model.MusicSource;
import com.fongmi.android.tv.music.model.PlaylistSummary;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ★ 精选歌单（对齐 PlaylistCatalogSdk.featured）。
 * 各平台分类：wy hot 推荐；tx -1推荐/3最热/2最新；kg 5推荐/6最热/7最新；
 * kw new/hot。
 */
public class FeaturedPlaylistApi {

    private FeaturedPlaylistApi() {}

    public interface Callback {
        void onResult(List<PlaylistSummary> playlists);
        void onError(String message);
    }

    /** 各平台默认分类 id（对齐 defaultPlaylistCatalogCategoryFor）。 */
    public static String defaultCategory(MusicSource source) {
        switch (source) {
            case WY: return "hot";
            case TX: return "-1";
            case KG: return "5";
            case KW: return "hot";
            default: return "hot";
        }
    }

    public static void load(MusicSource source, int page, int limit, String categoryId,
                            Callback callback) {
        switch (source) {
            case WY: loadWy(page, limit, categoryId, callback); break;
            case TX: loadTx(page, limit, categoryId, callback); break;
            case KG: loadKg(page, limit, categoryId, callback); break;
            case KW: loadKw(page, limit, categoryId, callback); break;
            default: callback.onError("该平台暂不支持精选歌单"); break;
        }
    }

    /** 网易云：/api/playlist/list?cat=全部&order={hot}&limit&offset */
    private static void loadWy(int page, int limit, String categoryId, Callback callback) {
        int offset = (page - 1) * limit;
        String url = "https://music.163.com/api/playlist/list?cat="
            + urlEncode("全部") + "&order=" + categoryId + "&limit=" + limit + "&offset=" + offset;
        Map<String, String> headers = new HashMap<>();
        headers.put("Referer", "https://music.163.com/");
        MusicNet.get(url, headers, new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                if (json.optInt("code", -1) != 200) {
                    callback.onError("网易云精品歌单加载失败");
                    return;
                }
                JSONArray items = json.optJSONArray("playlists");
                if (items == null) { callback.onError("网易云精品歌单加载失败"); return; }
                List<PlaylistSummary> out = new ArrayList<>();
                for (int i = 0; i < items.length(); i++) {
                    JSONObject it = items.optJSONObject(i);
                    if (it == null) continue;
                    PlaylistSummary p = new PlaylistSummary();
                    p.id = String.valueOf(it.optLong("id"));
                    p.name = it.optString("name");
                    p.source = MusicSource.WY;
                    p.coverUrl = it.optString("coverImgUrl");
                    JSONObject creator = it.optJSONObject("creator");
                    p.creator = creator == null ? "" : creator.optString("nickname");
                    p.description = it.optString("description");
                    p.trackCount = it.optInt("trackCount");
                    p.playCount = it.optInt("playCount");
                    out.add(p);
                }
                callback.onResult(out);
            }

            @Override
            public void onError(String message) {
                callback.onError(message);
            }
        });
    }

    /** QQ：/musicu.fcg 的 get_category_content（post）。 */
    private static void loadTx(int page, int limit, String categoryId, Callback callback) {
        int cat = Integer.parseInt(categoryId);
        int recommend = cat == -1 ? 1 : 0;
        int num = recommend == 1 ? 2 : limit;
        String url = "https://u6.y.qq.com/cgi-bin/musicu.fcg";
        Map<String, String> headers = new HashMap<>();
        headers.put("Referer", "https://y.qq.com/");
        headers.put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
        Map<String, Object> body = new HashMap<>();
        try {
            java.util.List<Map<String, Object>> reqs = new java.util.ArrayList<>();
            Map<String, Object> r = new HashMap<>();
            Map<String, Object> param = new HashMap<>();
            param.put("titleid", recommend == 1 ? 1 : cat);
            param.put("category_id", cat);
            param.put("page", page);
            param.put("num", num);
            r.put("method", "get_category_content");
            r.put("module", "music.musiclist.PlaylistCategorySearch");
            r.put("param", param);
            reqs.add(r);
            body.put("req_0", reqs);
        } catch (Exception e) { callback.onError("QQ 精选歌单加载失败"); return; }
        MusicNet.post(url, body, headers, new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                JSONObject data = json.optJSONObject("req_0");
                if (data == null) { callback.onError("QQ 精选歌单加载失败"); return; }
                JSONObject body = data.optJSONObject("data");
                JSONArray list = body == null ? null : body.optJSONArray("list");
                if (list == null) { callback.onError("QQ 精选歌单加载失败"); return; }
                List<PlaylistSummary> out = new ArrayList<>();
                for (int i = 0; i < list.length(); i++) {
                    JSONObject it = list.optJSONObject(i);
                    if (it == null) continue;
                    PlaylistSummary p = new PlaylistSummary();
                    p.id = String.valueOf(it.optLong("dissid"));
                    p.name = it.optString("dissname");
                    p.source = MusicSource.TX;
                    p.coverUrl = it.optString("imgurl");
                    p.trackCount = it.optInt("total_song_num");
                    out.add(p);
                }
                callback.onResult(out);
            }

            @Override
            public void onError(String message) { callback.onError(message); }
        });
    }

    /** 酷狗：/rank/list?is_ajax=1&cdn=cdn&t={cat}&c=&p={page}。 */
    private static void loadKg(int page, int limit, String categoryId, Callback callback) {
        String url = "https://www.kugou.com/rank/list?is_ajax=1&cdn=cdn&t=" + categoryId
            + "&c=&p=" + page;
        Map<String, String> headers = new HashMap<>();
        headers.put("Referer", "https://www.kugou.com/");
        MusicNet.get(url, headers, new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                JSONObject data = json.optJSONObject("data");
                JSONObject info = data == null ? null : data.optJSONObject("info");
                JSONArray ranks = info == null ? null : info.optJSONArray("rank");
                if (ranks == null) { callback.onError("酷狗精选歌单加载失败"); return; }
                List<PlaylistSummary> out = new ArrayList<>();
                for (int i = 0; i < ranks.length(); i++) {
                    JSONObject it = ranks.optJSONObject(i);
                    if (it == null) continue;
                    PlaylistSummary p = new PlaylistSummary();
                    p.id = it.optString("rankid");
                    p.name = it.optString("rankname");
                    p.source = MusicSource.KG;
                    p.coverUrl = it.optString("img");
                    p.trackCount = it.optInt("songs_total");
                    out.add(p);
                }
                callback.onResult(out);
            }

            @Override
            public void onError(String message) { callback.onError(message); }
        });
    }

    /** 酷我：/api/www/playlist/wan/list?pn={page}&rn={limit}&order={cat}。 */
    private static void loadKw(int page, int limit, String categoryId, Callback callback) {
        String url = "https://www.kuwo.cn/api/www/playlist/wan/list?pn=" + page
            + "&rn=" + limit + "&order=" + categoryId;
        Map<String, String> headers = new HashMap<>();
        headers.put("Referer", "https://www.kuwo.cn/");
        MusicNet.get(url, headers, new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                JSONObject data = json.optJSONObject("data");
                JSONArray list = data == null ? null : data.optJSONArray("list");
                if (list == null) { callback.onError("酷我精选歌单加载失败"); return; }
                List<PlaylistSummary> out = new ArrayList<>();
                for (int i = 0; i < list.length(); i++) {
                    JSONObject it = list.optJSONObject(i);
                    if (it == null) continue;
                    PlaylistSummary p = new PlaylistSummary();
                    p.id = it.optString("id");
                    p.name = it.optString("name");
                    p.source = MusicSource.KW;
                    p.coverUrl = it.optString("pic");
                    p.trackCount = it.optInt("musicnum");
                    out.add(p);
                }
                callback.onResult(out);
            }

            @Override
            public void onError(String message) { callback.onError(message); }
        });
    }

    private static String urlEncode(String s) {
        try { return java.net.URLEncoder.encode(s, "UTF-8"); }
        catch (Exception e) { return s; }
    }
}
