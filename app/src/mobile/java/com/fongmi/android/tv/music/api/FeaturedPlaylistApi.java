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
            // ★ TX 实测：-1（推荐）走 get_playlist_by_tag 返回 total:0 空列表；
            //   有效分类是 get_category_content 的 titleid（对齐 Q-music sortList：5=最热、2=最新）。
            case TX: return "5";
            case KG: return "5";
            case KW: return "new";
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
            case MG: loadMg(page, limit, categoryId, callback); break;
            case QS: loadQs(page, limit, callback); break;
            default: callback.onError("该平台暂不支持精选歌单"); break;
        }
    }

    /** 网易云：/api/playlist/list?cat=全部&order={hot}&limit&offset */
    private static void loadWy(int page, int limit, String categoryId, Callback callback) {
        int offset = (page - 1) * limit;
        // ★ 对齐 Q-music wy：cat = categoryId（分类选择生效），非硬编码"全部"。
        String cat = (categoryId == null || categoryId.isEmpty()) ? "全部" : categoryId;
        String url = "https://music.163.com/api/playlist/list?cat="
            + urlEncode(cat) + "&order=" + categoryId + "&limit=" + limit + "&offset=" + offset;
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

    /** QQ：GET /cgi-bin/musicu.fcg?data={双 module}（对齐 CyShineMusic _featuredTx）。 */
    private static void loadTx(int page, int limit, String categoryId, Callback callback) {
        int cat;
        try {
            cat = Integer.parseInt(categoryId);
        } catch (NumberFormatException e) {
            cat = 5;
        }
        // ★ 实测：tx "-1"（推荐）走 get_playlist_by_tag + id:10000000 返回 total:0 空列表，
        //   该端点已废弃。有效分类是 get_category_content 的 titleid（对齐 Q-music：5=最热、2=最新、3 亦有效）。
        //   兜底：-1 或非法值统一落到 5（最热），保证精选歌单非空。
        if (cat <= 0) cat = 5;
        boolean recommend = false;
        Map<String, Object> req0 = new HashMap<>();
        if (recommend) {
            // ★ 对齐 Q-music tx 推荐：PlayListPlazaServer.get_playlist_by_tag（id:10000000），
            // 而非旧 PlaylistSquare.GetRecommendWhole（返回不同内容 + 字段路径不同）。
            Map<String, Object> param = new HashMap<>();
            param.put("id", 10000000);
            param.put("sin", limit * (page - 1));
            param.put("size", limit);
            param.put("order", 0);
            param.put("cur_page", page);
            req0.put("module", "playlist.PlayListPlazaServer");
            req0.put("method", "get_playlist_by_tag");
            req0.put("param", param);
        } else {
            Map<String, Object> param = new HashMap<>();
            param.put("titleid", cat);
            param.put("caller", "0");
            param.put("category_id", cat);
            param.put("size", limit);
            param.put("page", page - 1);
            param.put("use_page", 1);
            req0.put("module", "playlist.PlayListCategoryServer");
            req0.put("method", "get_category_content");
            req0.put("param", param);
        }
        Map<String, Object> request = new HashMap<>();
        Map<String, Object> comm = new HashMap<>();
        comm.put("cv", 1602);
        comm.put("ct", 20);
        request.put("comm", comm);
        request.put("playlist", req0);
        String data = new JSONObject(request).toString();
        String url = "https://u.y.qq.com/cgi-bin/musicu.fcg?loginUin=0&hostUin=0&format=json"
            + "&inCharset=utf-8&outCharset=utf-8&notice=0&platform=wk_v15.json&needNewCode=0"
            + "&data=" + android.net.Uri.encode(data);
        Map<String, String> headers = new HashMap<>();
        headers.put("Referer", "https://y.qq.com/");
        headers.put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
        MusicNet.get(url, headers, new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                JSONObject playlist = json.optJSONObject("playlist");
                JSONObject data = playlist == null ? null : playlist.optJSONObject("data");
                // ★ 对齐 Q-music：recommend 解析 data.v_playlist（get_playlist_by_tag 响应）；
                // 分类解析 data.content.v_item（get_category_content 响应）。
                JSONArray list = null;
                if (recommend) {
                    list = data == null ? null : data.optJSONArray("v_playlist");
                } else {
                    JSONObject content = data == null ? null : data.optJSONObject("content");
                    list = content == null ? null : content.optJSONArray("v_item");
                }
                if (list == null) { callback.onError("QQ 精选歌单加载失败"); return; }
                List<PlaylistSummary> out = new ArrayList<>();
                for (int i = 0; i < list.length(); i++) {
                    JSONObject it = list.optJSONObject(i);
                    if (it == null) continue;
                    PlaylistSummary p = new PlaylistSummary();
                    if (recommend) {
                        // ★ Q-music 推荐：每项 v_playlist（tid/title/cover_url_medium/song_ids/creator_info）
                        p.id = String.valueOf(it.optLong("tid"));
                        p.name = it.optString("title");
                        p.coverUrl = it.optString("cover_url_medium");
                        JSONArray songIds = it.optJSONArray("song_ids");
                        p.trackCount = songIds == null ? 0 : songIds.length();
                        JSONObject creator = it.optJSONObject("creator_info");
                        p.creator = creator == null ? "" : creator.optString("nick");
                        p.description = it.optString("desc", "").replace("<br>", "\n");
                    } else {
                        JSONObject basic = it.optJSONObject("basic");
                        if (basic == null) continue;
                        p.id = String.valueOf(basic.optLong("tid"));
                        p.name = basic.optString("title");
                        JSONObject cover = basic.optJSONObject("cover");
                        String cu = "";
                        if (cover != null) {
                            cu = cover.optString("medium_url", "");
                            if (cu.isEmpty()) cu = cover.optString("default_url", "");
                        }
                        p.coverUrl = cu;
                        JSONObject creator = basic.optJSONObject("creator");
                        p.creator = creator == null ? "" : creator.optString("nick");
                        p.trackCount = basic.optInt("song_cnt");
                        p.playCount = basic.optInt("play_cnt");
                    }
                    p.source = MusicSource.TX;
                    out.add(p);
                }
                callback.onResult(out);
            }

            @Override
            public void onError(String message) { callback.onError(message); }
        });
    }

    /** 酷狗：GET www2.kugou.kugou.com/yueku/v9/special/getSpecial（对齐 _featuredKg）。 */
    private static void loadKg(int page, int limit, String categoryId, Callback callback) {
        String url = "http://www2.kugou.kugou.com/yueku/v9/special/getSpecial?is_ajax=1&cdn=cdn"
            + "&t=" + categoryId + "&c=&p=" + page;
        Map<String, String> headers = new HashMap<>();
        headers.put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
        MusicNet.get(url, headers, new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                JSONArray items = json.optJSONArray("special_db");
                if (json.optInt("status", 0) != 1 || items == null) {
                    callback.onError("酷狗精选歌单加载失败");
                    return;
                }
                List<PlaylistSummary> out = new ArrayList<>();
                for (int i = 0; i < items.length() && i < limit; i++) {
                    JSONObject it = items.optJSONObject(i);
                    if (it == null) continue;
                    PlaylistSummary p = new PlaylistSummary();
                    // ★ 对齐 Q-music kg：id = id_{specialid}（详情路由 getDetailPageUrl 依赖 id_ 前缀）。
                    String specialId = it.optString("specialid", "");
                    p.id = specialId.isEmpty() ? "" : "id_" + specialId;
                    p.name = it.optString("specialname");
                    p.source = MusicSource.KG;
                    p.coverUrl = it.optString("img");
                    // ★ 实测响应字段是 song_count（songcount 取不到）；回退 songcount。
                    p.trackCount = it.optInt("song_count", it.optInt("songcount", 0));
                    p.creator = it.optString("nickname", "");
                    p.description = it.optString("intro", "");
                    out.add(p);
                }
                callback.onResult(out);
            }

            @Override
            public void onError(String message) { callback.onError(message); }
        });
    }

    /** 酷我：GET wapi.kuwo.cn/api/pc/classify/playlist/getRcmPlayList（对齐 _featuredKw）。 */
    private static void loadKw(int page, int limit, String categoryId, Callback callback) {
        String url = "http://wapi.kuwo.cn/api/pc/classify/playlist/getRcmPlayList"
            + "?loginUid=0&loginSid=0&appUid=76039576&pn=" + page
            + "&rn=" + limit + "&order=" + categoryId;
        Map<String, String> headers = new HashMap<>();
        headers.put("Referer", "https://www.kuwo.cn/");
        headers.put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
        MusicNet.get(url, headers, new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                JSONObject data = json.optJSONObject("data");
                JSONArray list = data == null ? null : data.optJSONArray("data");
                if (json.optInt("code", 0) != 200 || list == null) {
                    callback.onError("酷我精选歌单加载失败");
                    return;
                }
                List<PlaylistSummary> out = new ArrayList<>();
                for (int i = 0; i < list.length(); i++) {
                    JSONObject it = list.optJSONObject(i);
                    if (it == null) continue;
                    PlaylistSummary p = new PlaylistSummary();
                    // ★ 对齐 Q-music kw：id = digest-{digest}__{id}（digest 决定详情路由，8→nplserver）。
                    String kwId = it.optString("id", "");
                    String digest = it.optString("digest", "");
                    p.id = digest.isEmpty() ? kwId : "digest-" + digest + "__" + kwId;
                    p.name = it.optString("name");
                    p.source = MusicSource.KW;
                    p.coverUrl = it.optString("img");
                    p.trackCount = it.optInt("total");
                    p.creator = it.optString("uname", "");
                    p.description = it.optString("desc", "");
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

    // ---- MG ----
    private static void loadMg(int page, int limit, String categoryId, Callback callback) {
        if (page > 1) { callback.onResult(new ArrayList<>()); return; }
        // ★ 对齐 Q-music mg-songList.getSongListUrl：sortId 与 tagId 是两个参数。
        //   默认"推荐"(15127315) 是 sortId 而非 tagId；Q-music 无 tagId 时走推荐端点
        //   playlist-square-recommend（含 resType:2021 歌单节点，字段与 visitMg 匹配）。
        //   原实现把 sortId 当 tagId 传 listbytag，15127315 不是有效 tagId → 返回空模板
        //   （contentItemList 无歌单），导致咪咕精选歌单永远为空。
        //   有效 tagId 来自 tagsUrl（如 1001076096 网络热歌），仅当 categoryId 是真实 tagId 才走 listbytag。
        boolean useRecommend = categoryId == null || categoryId.isEmpty()
            || "15127315".equals(categoryId) || "recommend".equals(categoryId);
        String url;
        if (useRecommend) {
            url = "https://app.c.nf.migu.cn/pc/bmw/page-data/"
                + "playlist-square-recommend/v1.0?templateVersion=2&pageNo=" + page;
        } else {
            url = "https://app.c.nf.migu.cn/pc/v1.0/template/musiclistplaza-listbytag/release"
                + "?pageNumber=" + page + "&templateVersion=2&tagId=" + categoryId;
        }
        Map<String, String> headers = new HashMap<>();
        headers.put("Referer", "https://m.music.migu.cn/");
        headers.put("User-Agent", "Mozilla/5.0 (Linux; Android 11.0.0) AppleWebKit/537.36 Mobile Safari/537.36");
        MusicNet.get(url, headers, new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                try {
                    if (!"000000".equals(json.optString("code"))) {
                        callback.onError("咪咕精选歌单加载失败");
                        return;
                    }
                    List<PlaylistSummary> out = new ArrayList<>();
                    JSONObject data = json.optJSONObject("data");
                    if (data != null) visitMg(data.opt("contents"), limit, out);
                    callback.onResult(out);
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

    private static void visitMg(Object node, int limit, List<PlaylistSummary> out) {
        if (out.size() >= limit) return;
        if (node instanceof JSONArray) {
            JSONArray arr = (JSONArray) node;
            for (int i = 0; i < arr.length(); i++) {
                visitMg(arr.opt(i), limit, out);
                if (out.size() >= limit) return;
            }
            return;
        }
        if (!(node instanceof JSONObject)) return;
        JSONObject obj = (JSONObject) node;
        if ("2021".equals(obj.optString("resType", ""))) {
            PlaylistSummary p = new PlaylistSummary();
            p.id = obj.optString("resId", "");
            p.name = obj.optString("txt", "");
            p.source = MusicSource.MG;
            p.coverUrl = mgImage(obj.opt("img"));
            p.description = obj.optString("txt2", "");
            if (!p.id.isEmpty()) out.add(p);
        }
        visitMg(obj.opt("contents"), limit, out);
    }

    private static String mgImage(Object raw) {
        if (raw == null) return "";
        String v = raw.toString();
        v = v.replace("{size}", "480");
        if (v.startsWith("//")) return "https:" + v;
        if (v.startsWith("http://")) return v.replaceFirst("http://", "https://");
        return v;
    }

    // ---- QS ----
    private static void loadQs(int page, int limit, Callback callback) {
        if (page > 1) { callback.onResult(new ArrayList<>()); return; }
        String url = MusicPlatformApi.qsUrlFor("/luna/pc/discover", null);
        Map<String, String> qsHeaders = MusicPlatformApi.qsHeadersFor("{}");
        MusicNet.postRaw(url, "{}", qsHeaders, new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                try {
                    // ★ 同 qs() 榜单详情：成功响应不带 status_code 字段，默认值须为 0。
                    //   原 -1 导致 optInt 返回 -1 → 永远报"精选歌单加载失败"。
                    if (json.optInt("status_code", 0) != 0) {
                        callback.onError("汽水音乐精选歌单加载失败");
                        return;
                    }
                    List<PlaylistSummary> out = new ArrayList<>();
                    java.util.Set<String> seen = new java.util.HashSet<>();
                    JSONArray blocks = json.optJSONArray("blocks");
                    if (blocks != null) {
                        for (int i = 0; i < blocks.length(); i++) {
                            JSONObject block = blocks.optJSONObject(i);
                            if (block == null || !"discover_feed_playlist".equals(block.optString("type", ""))) continue;
                            JSONArray inner = block.optJSONArray("inner_block");
                            if (inner == null) continue;
                            for (int j = 0; j < inner.length(); j++) {
                                JSONObject ib = inner.optJSONObject(j);
                                if (ib == null) continue;
                                JSONArray res = ib.optJSONArray("resources");
                                if (res == null) continue;
                                for (int k = 0; k < res.length(); k++) {
                                    JSONObject r = res.optJSONObject(k);
                                    if (r == null) continue;
                                    JSONObject entity = r.optJSONObject("entity");
                                    JSONObject pl = entity == null ? null : entity.optJSONObject("playlist");
                                    if (pl == null) continue;
                                    String id = pl.optString("id", "");
                                    if (id.isEmpty() || !seen.add(id)) continue;
                                    PlaylistSummary p = new PlaylistSummary();
                                    p.id = id;
                                    p.name = pl.optString("title", "汽水歌单");
                                    p.source = MusicSource.QS;
                                    p.coverUrl = MusicPlatformApi.qsImageUrlFor(pl.opt("url_cover"));
                                    JSONObject owner = pl.optJSONObject("owner");
                                    p.creator = owner == null ? "" : owner.optString("nickname", "");
                                    p.description = pl.optString("desc", "");
                                    p.trackCount = (int) pl.optLong("count_tracks", 0);
                                    out.add(p);
                                    if (out.size() >= limit) break;
                                }
                                if (out.size() >= limit) break;
                            }
                            if (out.size() >= limit) break;
                        }
                    }
                    callback.onResult(out);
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
}
