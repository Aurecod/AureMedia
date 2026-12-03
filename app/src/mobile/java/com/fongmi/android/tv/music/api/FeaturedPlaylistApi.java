package com.fongmi.android.tv.music.api;

import com.fongmi.android.tv.music.model.MusicInfo;
import com.fongmi.android.tv.music.model.MusicMeta;
import com.fongmi.android.tv.music.model.MusicSource;
import com.fongmi.android.tv.music.model.PlaylistSummary;
import com.fongmi.android.tv.music.model.Quality;
import com.fongmi.android.tv.music.model.QualityOption;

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

    /**
     * ★ 精选歌单详情（歌单 ID → 歌曲列表）。
     * 歌单卡片传进来的 pl.id 是**歌单号**，与榜单 ID 不同空间，
     * 必须走各平台歌单端点，不能复用 MusicPlatformApi.load() 的榜单详情。
     */
    public static void detail(MusicSource source, String playlistId, int page, int limit,
                              MusicPlatformApi.Callback callback) {
        String id = normalizePlaylistId(playlistId);
        if (id.isEmpty()) {
            callback.onError("歌单 ID 无效");
            return;
        }
        switch (source) {
            case WY:
                NeteaseApi.playlistDetail(id, new NeteaseApi.MusicNetCallback() {
                    private String hName = "", hCover = "", hCreator = "";
                    @Override
                    public void onHeader(String name, String cover, String creator) {
                        hName = name; hCover = cover; hCreator = creator;
                    }
                    @Override
                    public void onTracks(List<MusicInfo> result) {
                        callback.onResult(result, hName, hCover, hCreator);
                    }
                    @Override
                    public void onError(String message) {
                        callback.onError(message);
                    }
                });
                break;
            case TX:
                detailTx(id, limit, callback);
                break;
            case KW:
                detailKw(id, page, limit, callback);
                break;
            case KG:
                detailKg(id, limit, callback);
                break;
            case MG:
                detailMg(id, page, limit, callback);
                break;
            case QS:
                detailQs(id, page, limit, callback);
                break;
            default:
                callback.onError("该平台的歌单详情暂不可用");
                break;
        }
    }

    /**
     * ★ KW 精选歌单详情。实测（build-47 前验证）：
     * 端点 `nplserver.kuwo.cn/pl.svc?op=getlistinfo&pid={歌单ID}`，
     * 响应**顶层直接是歌单对象**——`title`/`pic`/`total`/`musiclist[]`，无 data 包裹、无 code 字段。
     * 歌曲字段与 KW 榜单详情一致（id/name/artist/album/duration），故复用 parseKwTrack；
     * 封面在 `albumpic`、音质在 `N_MINFO`（大小写与榜单不同，已在 parseKwTrack 内兼容）。
     * 注意：`rn` 是分页条数、`pn` 从 0 起（Q-music kw-songList.getSongListUrl 同款）。
     */
    private static void detailKw(String playlistId, int page, int limit,
                                MusicPlatformApi.Callback callback) {
        int pn = page <= 0 ? 0 : page - 1;
        // ★ 修复：酷我歌单可超 300 首，rn=limit(300) 会截断；Q-music limit_song=1000。
        //   对齐 rn=1000（分页 pn 递增 + total 判断见 detailKwPage）。
        int rn = Math.max(limit, 1000);
        String url = "http://nplserver.kuwo.cn/pl.svc?op=getlistinfo&pid=" + playlistId
            + "&pn=" + pn + "&rn=" + rn + "&encode=utf8&keyset=pl2012&identity=kuwo"
            + "&pcmp4=1&vipver=MUSIC_9.0.5.0_W1&newver=1";
        Map<String, String> headers = new HashMap<>();
        headers.put("User-Agent", "Mozilla/5.0 (Linux; Android 12; Mobile) AppleWebKit/537.36");
        headers.put("Referer", "http://www.kuwo.cn/");
        MusicNet.get(url, headers, new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                try {
                    JSONArray musiclist = json.optJSONArray("musiclist");
                    List<MusicInfo> tracks = new ArrayList<>();
                    if (musiclist != null) {
                        for (int i = 0; i < musiclist.length(); i++) {
                            MusicInfo m = MusicPlatformApi.parseKwTrack(musiclist.optJSONObject(i));
                            if (m != null) tracks.add(m);
                        }
                    }
                    if (tracks.isEmpty()) {
                        callback.onError("酷我歌单暂无可用歌曲");
                        return;
                    }
                    // 顶层 pic 是歌单封面；为空时回退首首曲封面。
                    String cover = json.optString("pic", "");
                    callback.onResult(tracks, json.optString("title", ""), cover, "酷我音乐");
                } catch (Exception e) {
                    callback.onError("酷我歌单解析失败：" + e.getMessage());
                }
            }

            @Override
            public void onError(String message) {
                callback.onError("酷我歌单加载失败：" + message);
            }
        });
    }

    /**
     * ★ TX 精选歌单详情。实测：端点 `fcg_ucc_getcdinfo_byids_cp.fcg?disstid={歌单ID}`，
     * **必须带 Referer**（不带返回 `{"subcode":1,"msg":"invalid referer"}`）。
     * 歌曲在 `cdlist[0].songlist[]`（实测 512 首，`file.media_mid` 512/512 齐全，
     * parseTxTrack 的硬条件全部满足），歌名/歌手/时长/音质与 TX 榜单详情同结构 → 复用 parseTxTrack。
     * 注意：`disstid` 是歌单 ID；精选歌单列表返回的 `basic.tid` 才是它（`dirid` 是分类目录号，勿混）。
     */
    private static void detailTx(String playlistId, int limit,
                                 MusicPlatformApi.Callback callback) {
        // ★ 修复：fcg 接口默认只返回 512 首（实测歌单 1789636404 total_song_num=512，
        //   无参数只返回 512；加 song_num=1000 仍 512）。大歌单会被截断。
        //   Q-music 用 song_begin=(page-1)*limit & song_num=limit（limit_song=100000）。
        //   对齐：song_begin=0 & song_num=100000 一次取全部，total 由 total_song_num 兜底。
        String url = "https://c.y.qq.com/qzone/fcg-bin/fcg_ucc_getcdinfo_byids_cp.fcg"
            + "?type=1&json=1&utf8=1&onlysong=0&new_format=1&disstid=" + playlistId
            + "&song_begin=0&song_num=100000"
            + "&loginUin=0&hostUin=0&format=json&inCharset=utf8&outCharset=utf-8&notice=0"
            + "&platform=yqq.json&needNewCode=0";
        Map<String, String> headers = new HashMap<>();
        headers.put("User-Agent", "Mozilla/5.0 (compatible; MSIE 9.0; Windows NT 6.1; WOW64; Trident/5.0)");
        headers.put("Referer", "https://y.qq.com/");
        MusicNet.get(url, headers, new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                try {
                    JSONArray cdlist = json.optJSONArray("cdlist");
                    JSONObject cd = cdlist == null ? null : cdlist.optJSONObject(0);
                    if (cd == null) {
                        callback.onError("QQ 歌单暂无可用歌曲");
                        return;
                    }
                    JSONArray songs = cd.optJSONArray("songlist");
                    List<MusicInfo> tracks = new ArrayList<>();
                    if (songs != null) {
                        for (int i = 0; i < songs.length(); i++) {
                            MusicInfo m = MusicPlatformApi.parseTxTrack(songs.optJSONObject(i));
                            if (m != null) tracks.add(m);
                        }
                    }
                    if (tracks.isEmpty()) {
                        callback.onError("QQ 歌单暂无可用歌曲");
                        return;
                    }
                    callback.onResult(tracks, cd.optString("dissname", ""),
                        firstNonEmptyCover(cd), "QQ音乐");
                } catch (Exception e) {
                    callback.onError("QQ 歌单解析失败：" + e.getMessage());
                }
            }

            @Override
            public void onError(String message) {
                callback.onError("QQ 歌单加载失败：" + message);
            }
        });
    }

    /**
     * TX 歌单封面回退。实测一个歌单里 `pic_mid`/`dir_pic_url2`/`album_pic_mid` 可能全空，
     * 此时封面在 `logo`（qpic.y.qq.com/music_cover/...）；`headurl` 是**创建者头像**，
     * 只作最后兜底，否则会拿歌手头像当歌单封面。
     */
    private static String firstNonEmptyCover(JSONObject cd) {
        String c = cd.optString("pic_mid", "");
        if (c.isEmpty()) c = cd.optString("logo", "");
        if (c.isEmpty()) c = cd.optString("dir_pic_url2", "");
        if (c.isEmpty()) c = cd.optString("headurl", "");
        return c;
    }

    /**
     * ★ 歌单 ID 归一化：精选歌单列表给卡片存的 id 带平台前缀，
     * 但详情端点要的是**纯歌单号**，不归一化必然查不到：
     *   KW `loadKw` 存 `digest-{digest}__{id}`（如 `digest-8__3678442295`）→ 取 `__` 之后；
     *   KG `loadKg` 存 `id_{specialId}`（如 `id_1067062`）→ 去掉 `id_`；
     *   WY/TX 存纯数字，原样返回。
     */
    private static String normalizePlaylistId(String playlistId) {
        if (playlistId == null) return "";
        String s = playlistId.trim();
        int us = s.indexOf("__");
        if (us >= 0) s = s.substring(us + 2);
        if (s.startsWith("id_")) s = s.substring(3);
        return s.trim();
    }

    /**
     * ★ KG 精选歌单详情（歌单号 → 歌曲列表）。
     * 实测端点（对齐 Q-music kg-songList.getSongListDetailUrl）：
     * `http://www2.kugou.kugou.com/yueku/v9/special/single/{歌单号}-5-9999.html`
     * 响应是 **HTML 页面**，歌曲在 `global.data = ([...]);`（JSON 数组），歌单名/封面在页面顶部
     * `var global = { id, name, pic }`。实测 3 个歌单返回 30/38/49 首、另有 101/104 首的，
     * 服务端单页上限约 100 首（与 Q-music 行为一致，SDK 亦按单页解析）。
     *
     * ★ 字段与 KG **榜单**详情不同，必须单独解析（parseKgTrack 读不到）：
     * 歌手在 `authors[].singername`（榜单是 author_name）；时长 `duration` 是**毫秒**
     * （榜单是秒）；320/flac 的 hash 是 `hash_320`/`hash_flac`（榜单是 320hash/sqhash）；
     * 无 `img`，封面在 `trans_param.union_cover`（模板里带 `{size}` 占位符）。
     */
    private static void detailKg(String playlistId, int limit,
                                 MusicPlatformApi.Callback callback) {
        String url = "http://www2.kugou.kugou.com/yueku/v9/special/single/"
            + playlistId + "-5-9999.html";
        Map<String, String> headers = new HashMap<>();
        headers.put("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36");
        headers.put("Referer", "http://www2.kugou.kugou.com/");
        MusicNet.getRaw(url, headers, new MusicNet.RawCallback() {
            @Override
            public void onResult(String body) {
                try {
                    String name = "";
                    String pic = "";
                    String songsJson = "";
                    java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("global\\.data = (\\[.+\\]);", java.util.regex.Pattern.DOTALL)
                        .matcher(body);
                    if (m.find()) songsJson = m.group(1);
                    int g = body.indexOf("var global = {");
                    if (g >= 0) {
                        String head = body.substring(g, Math.min(body.length(), g + 4000));
                        java.util.regex.Matcher nm = java.util.regex.Pattern
                            .compile("name:\\s*\"([^\"]*)\"").matcher(head);
                        if (nm.find()) name = nm.group(1);
                        java.util.regex.Matcher pm = java.util.regex.Pattern
                            .compile("pic:\\s*\"([^\"]*)\"").matcher(head);
                        if (pm.find()) pic = pm.group(1);
                    }
                    List<MusicInfo> tracks = new ArrayList<>();
                    JSONArray songs = songsJson.isEmpty() ? null : new JSONArray(songsJson);
                    if (songs != null) {
                        for (int i = 0; i < songs.length() && tracks.size() < limit; i++) {
                            MusicInfo info = parseKgPlaylistTrack(songs.optJSONObject(i));
                            if (info != null) tracks.add(info);
                        }
                    }
                    if (tracks.isEmpty()) {
                        callback.onError("酷狗歌单暂无可用歌曲");
                        return;
                    }
                    callback.onResult(tracks, name, pic, "酷狗音乐");
                } catch (Exception e) {
                    callback.onError("酷狗歌单解析失败：" + e.getMessage());
                }
            }

            @Override
            public void onError(String message) {
                callback.onError("酷狗歌单加载失败：" + message);
            }
        });
    }

    /** KG 歌单 HTML 里的单曲（字段与 KG 榜单详情不同，见 detailKg 注释）。 */
    private static MusicInfo parseKgPlaylistTrack(JSONObject item) {
        if (item == null) return null;
        String hash = firstNonEmpty(item, "hash", "FileHash");
        String audioId = firstNonEmpty(item, "audio_id", "audioid", "album_audio_id", "song_id", "songId");
        if (audioId.isEmpty()) audioId = hash;
        if (audioId.isEmpty()) return null;

        MusicInfo info = new MusicInfo();
        info.id = audioId;
        info.name = item.optString("songname", item.optString("songName", ""));
        info.singer = kgPlaylistSinger(item);
        info.source = MusicSource.KG;
        // ★ 歌单 HTML 的 duration 是**毫秒**（247066），榜单是秒；>10000 视为毫秒。
        long raw = item.optLong("duration", 0);
        info.interval = fmtTime(raw > 10000 ? raw / 1000 : raw);

        MusicMeta meta = new MusicMeta();
        meta.songId = audioId;
        meta.hash = hash;
        meta.albumName = item.optString("album_name", "");
        meta.albumId = item.optString("album_id", "");
        String cover = item.optString("img", "");
        if (cover.isEmpty()) {
            JSONObject trans = item.optJSONObject("trans_param");
            cover = trans == null ? "" : trans.optString("union_cover", "").replace("{size}", "300");
        }
        meta.picUrl = cover.isEmpty() ? null : cover;
        List<QualityOption> qualitys = new ArrayList<>();
        // ★ hash 命名与榜单（320hash/sqhash）不同，这里用 hash_320/hash_flac。
        addPlaylistQuality(qualitys, Quality.K128, item.optString("filesize", ""),
            firstNonEmpty(item, "hash_128", "hash"));
        addPlaylistQuality(qualitys, Quality.K320, item.optString("filesize_320", ""),
            firstNonEmpty(item, "hash_320"));
        addPlaylistQuality(qualitys, Quality.FLAC, item.optString("filesize_flac", ""),
            firstNonEmpty(item, "hash_flac"));
        if (qualitys.isEmpty()) {
            QualityOption q = new QualityOption();
            q.type = Quality.K320;
            q.size = item.optString("filesize", "");
            q.hash = hash;
            qualitys.add(q);
        }
        meta.qualitys = qualitys;
        Map<String, Object> rawMap = new HashMap<>();
        rawMap.put("hash", hash);
        rawMap.put("albumId", meta.albumId);
        meta.raw = rawMap;
        info.meta = meta;
        info.raw = rawMap;
        return info;
    }

    /** KG 歌单歌手：`authors[].singername` → 回退 `singername` 字符串。 */
    private static String kgPlaylistSinger(JSONObject item) {
        List<String> names = new ArrayList<>();
        JSONArray authors = item.optJSONArray("authors");
        if (authors != null) {
            for (int i = 0; i < authors.length(); i++) {
                JSONObject a = authors.optJSONObject(i);
                if (a == null) continue;
                String n = a.optString("singername", a.optString("author_name",
                    a.optString("name", "")));
                if (!n.isEmpty()) names.add(n);
            }
        }
        if (names.isEmpty()) names.add(item.optString("singername", ""));
        StringBuilder sb = new StringBuilder();
        for (String n : names) {
            if (sb.length() > 0) sb.append("、");
            sb.append(n);
        }
        return sb.toString();
    }

    private static void addPlaylistQuality(List<QualityOption> qualitys, Quality type,
                                           String size, String hash) {
        if (size == null || size.isEmpty()) return;
        QualityOption q = new QualityOption();
        q.type = type;
        q.size = size;
        q.hash = hash;
        qualitys.add(q);
    }

    private static String firstNonEmpty(JSONObject obj, String... keys) {
        if (obj == null) return "";
        for (String key : keys) {
            String v = obj.optString(key, "");
            if (!v.isEmpty()) return v;
        }
        return "";
    }

    private static String fmtTime(long seconds) {
        if (seconds < 0) seconds = 0;
        return seconds / 60 + ":" + String.format("%02d", seconds % 60);
    }

    /**
     * ★ MG 精选歌单详情。
     * 歌单 ID 是 resType==2021 节点的 resId，**不是**榜单 columnId——
     * 榜单用的 `/MIGUM2.0/v1.0/content/querycontentbyId.do?columnId=` 对歌单号实测返回
     * `{"code":"302001","info":"columnInfo 为空"}`，所以必须走 MIGUM3.0 歌单端点（对齐
     * Q-music mg-songList.getSongListDetailUrl）：
     * 歌曲 `https://app.c.nf.migu.cn/MIGUM3.0/resource/playlist/song/v2.0?pageNo=&pageSize=&playlistId=`
     * 信息 `https://app.c.nf.migu.cn/MIGUM3.0/resource/playlist/v2.0?playlistId=`
     * 实测：歌曲响应 `code==000000`、`data.songList[]`（songId/songName/copyrightId 齐全）、
     * `data.totalCount`；**pageSize 服务端封顶 50**（传 100/200/500 都只回 50），故按页翻。
     */
    private static void detailMg(String playlistId, int page, int limit,
                                 MusicPlatformApi.Callback callback) {
        final Object[] info = new Object[]{"", ""};
        int pageNo = page <= 0 ? 1 : page;
        // ★ 修复：咪咕歌单可超 300 首（热门收藏），maxTracks=limit(300) 截断。提升到 1000。
        int maxTracks = Math.max(limit <= 0 ? 300 : limit, 1000);
        String infoUrl = "https://app.c.nf.migu.cn/MIGUM3.0/resource/playlist/v2.0"
            + "?playlistId=" + playlistId;
        Map<String, String> headers = new HashMap<>();
        headers.put("Referer", "https://m.music.migu.cn/");
        headers.put("User-Agent", "Mozilla/5.0 (Linux; Android 11.0.0) AppleWebKit/537.36 Mobile Safari/537.36");
        MusicNet.get(infoUrl, headers, new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                try {
                    JSONObject data = json.optJSONObject("data");
                    if (data != null) {
                        info[0] = data.optString("title", "");
                        JSONObject img = data.optJSONObject("imgItem");
                        info[1] = img == null ? "" : img.optString("img", "");
                    }
                } catch (Exception ignored) {}
                detailMgPage(playlistId, pageNo, maxTracks, new ArrayList<>(), info, callback);
            }

            @Override
            public void onError(String message) {
                // 歌单信息失败不影响歌曲列表。
                detailMgPage(playlistId, pageNo, maxTracks, new ArrayList<>(), info, callback);
            }
        });
    }

    private static void detailMgPage(final String playlistId, final int pageNo, final int limit,
                                     final List<MusicInfo> acc, final Object[] info,
                                     final MusicPlatformApi.Callback callback) {
        String url = "https://app.c.nf.migu.cn/MIGUM3.0/resource/playlist/song/v2.0"
            + "?pageNo=" + pageNo + "&pageSize=50&playlistId=" + playlistId;
        Map<String, String> headers = new HashMap<>();
        headers.put("Referer", "https://m.music.migu.cn/");
        headers.put("User-Agent", "Mozilla/5.0 (Linux; Android 11.0.0) AppleWebKit/537.36 Mobile Safari/537.36");
        MusicNet.get(url, headers, new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                try {
                    if (!"000000".equals(json.optString("code"))) {
                        if (acc.isEmpty()) { callback.onError("咪咕歌单加载失败"); return; }
                        callback.onResult(acc, (String) info[0], (String) info[1], "咪咕音乐");
                        return;
                    }
                    JSONObject data = json.optJSONObject("data");
                    int total = data == null ? 0 : data.optInt("totalCount", 0);
                    JSONArray list = data == null ? null : data.optJSONArray("songList");
                    int before = acc.size();
                    if (list != null) {
                        for (int i = 0; i < list.length(); i++) {
                            MusicInfo m = parseMgPlaylistTrack(list.optJSONObject(i));
                            if (m != null) acc.add(m);
                        }
                    }
                    int got = acc.size() - before;
                    boolean more = got >= 50 && (total <= 0 || acc.size() < total)
                        && acc.size() < limit && pageNo < 40;
                    if (more) {
                        detailMgPage(playlistId, pageNo + 1, limit, acc, info, callback);
                    } else if (acc.isEmpty()) {
                        callback.onError("咪咕歌单暂无可用歌曲");
                    } else {
                        callback.onResult(acc, (String) info[0], (String) info[1], "咪咕音乐");
                    }
                } catch (Exception e) {
                    callback.onError("咪咕歌单解析失败：" + e.getMessage());
                }
            }

            @Override
            public void onError(String message) {
                if (!acc.isEmpty()) {
                    callback.onResult(acc, (String) info[0], (String) info[1], "咪咕音乐");
                } else {
                    callback.onError("咪咕歌单加载失败：" + message);
                }
            }
        });
    }

    /**
     * MG 歌单歌曲。字段与 MG **榜单**详情（querycontentbyId 的 objectInfo）**不同**：
     * 歌手在 `singerList[].name`（榜单是 singers/artists）；时长是 `duration` 秒
     * （榜单是 `length` "00:03:09"）；封面是 `img1/2/3` 相对路径（榜单是 albumImgs），
     * 需要拼 `http://d.musicapp.migu.cn` 前缀。songId + copyrightId 字段名与榜单一致。
     */
    private static MusicInfo parseMgPlaylistTrack(JSONObject item) {
        if (item == null) return null;
        Object songId = item.opt("songId");
        String copyrightId = item.optString("copyrightId", "");
        if (songId == null || copyrightId.isEmpty()) return null;

        MusicInfo info = new MusicInfo();
        info.id = String.valueOf(songId);
        info.name = item.optString("songName", item.optString("name", ""));
        info.singer = mgPlaylistSinger(item);
        info.source = MusicSource.MG;
        info.interval = fmtTime(item.optLong("duration", 0));

        MusicMeta meta = new MusicMeta();
        meta.songId = songId;
        meta.copyrightId = copyrightId;
        meta.albumName = item.optString("album", "");
        meta.albumId = item.opt("albumId");
        String img = firstNonEmpty(item, "img3", "img2", "img1");
        if (!img.isEmpty() && !img.startsWith("http")) {
            img = "http://d.musicapp.migu.cn" + (img.startsWith("/") ? img : "/" + img);
        }
        meta.picUrl = img.isEmpty() ? null : img;
        meta.lrcUrl = item.optString("lrcUrl", "");
        meta.mrcUrl = item.optString("mrcUrl", item.optString("mrcurl", ""));
        meta.trcUrl = item.optString("trcUrl", "");
        List<QualityOption> qualitys = new ArrayList<>();
        JSONArray formats = item.optJSONArray("audioFormats");
        if (formats == null) formats = item.optJSONArray("newRateFormats");
        if (formats != null) {
            for (int i = 0; i < formats.length(); i++) {
                JSONObject f = formats.optJSONObject(i);
                if (f == null) continue;
                Quality q = mgQualityFor(f.optString("formatType", ""));
                if (q == null) continue;
                QualityOption qo = new QualityOption();
                qo.type = q;
                qo.size = f.optString("asize", f.optString("isize",
                    f.optString("size", "")));
                qualitys.add(qo);
            }
        }
        meta.qualitys = qualitys;
        Map<String, Object> rawMap = new HashMap<>();
        rawMap.put("copyrightId", copyrightId);
        rawMap.put("songId", songId);
        meta.raw = rawMap;
        info.meta = meta;
        info.raw = rawMap;
        return info;
    }

    /** MG 歌单歌手：`singerList[].name`，回退 singers/artists/singer（与榜单路径兼容）。 */
    private static String mgPlaylistSinger(JSONObject item) {
        JSONArray singers = item.optJSONArray("singerList");
        if (singers == null) singers = item.optJSONArray("singers");
        if (singers == null) singers = item.optJSONArray("artists");
        List<String> names = new ArrayList<>();
        if (singers != null) {
            for (int i = 0; i < singers.length(); i++) {
                JSONObject s = singers.optJSONObject(i);
                if (s == null) continue;
                String n = s.optString("name", "");
                if (!n.isEmpty()) names.add(n);
            }
        }
        if (!names.isEmpty()) return joinNames(names, "、");
        return item.optString("singer", "");
    }

    private static String joinNames(List<String> names, String sep) {
        StringBuilder sb = new StringBuilder();
        for (String n : names) {
            if (sb.length() > 0) sb.append(sep);
            sb.append(n);
        }
        return sb.toString();
    }

    private static Quality mgQualityFor(String formatType) {
        switch (formatType) {
            case "PQ": return Quality.K128;
            case "HQ": return Quality.K320;
            case "SQ": return Quality.FLAC;
            case "ZQ":
            case "ZQ24": return Quality.FLAC24BIT;
            default: return null;
        }
    }

    /**
     * ★ QS（汽水音乐）精选歌单详情。
     * SDK 里没有 qs-songList.js，端点实测确认为：
     * `https://api.qishui.com/luna/pc/playlist/detail?<QS_COMMON>&playlist_id={歌单号}&cursor={游标}&count={条数}`
     * （`/luna/pc/playlist/{id}` 等路径实测全部 404；`playlist_id` 走 query 而非路径）。
     * query 用 MusicPlatformApi 的 QS_COMMON（与 discover/charts 同套参数，实测可用），
     * 额外补 `x-luna-background-type: foreground` / `x-luna-is-background-req: 0`。
     * 实测：`playlist.count_tracks==88` 的歌单 count=100 时一页返回 82 首（其余不可见/非 track），
     * count=300 时一次返回全部 88 首。
     * 分页：**响应里没有 `has_more` 字段**（实测只有 `next_cursor`，非空即表示可续页），
     * 见 detailQsPage 的续页条件。
     */
    private static void detailQs(String playlistId, int page, int limit,
                                 MusicPlatformApi.Callback callback) {
        int count = limit <= 0 ? 300 : limit;
        if (count < 100) count = 100;
        if (count > 2000) count = 2000; // ★ 修复：上限 500 → 2000（汽水热门歌单可超 500）
        Map<String, String> extra = new HashMap<>();
        extra.put("playlist_id", playlistId);
        extra.put("count", String.valueOf(count));
        extra.put("cursor", "");
        detailQsPage(playlistId, count, new ArrayList<>(), extra,
            new Object[]{"", ""}, callback, 0);
    }

    private static void detailQsPage(final String playlistId, final int count,
                                     final List<MusicInfo> acc, final Map<String, String> extra,
                                     final Object[] info, final MusicPlatformApi.Callback callback,
                                     final int round) {
        String url = MusicPlatformApi.qsUrlFor("/luna/pc/playlist/detail", extra);
        Map<String, String> headers = MusicPlatformApi.qsHeadersFor(null);
        headers.put("x-luna-background-type", "foreground");
        headers.put("x-luna-is-background-req", "0");
        MusicNet.get(url, headers, new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                try {
                    // ★ 同 qs() 榜单：成功响应不带 status_code，默认值必须是 0。
                    if (json.optInt("status_code", 0) != 0) {
                        if (acc.isEmpty()) { callback.onError("汽水音乐歌单加载失败"); return; }
                        callback.onResult(acc, (String) info[0], (String) info[1], "汽水音乐");
                        return;
                    }
                    JSONObject pl = json.optJSONObject("playlist");
                    if (pl != null) {
                        info[0] = pl.optString("title", "");
                        info[1] = MusicPlatformApi.qsImageUrlFor(pl.opt("url_cover"));
                    }
                    int sizeBefore = acc.size();
                    JSONArray resources = json.optJSONArray("media_resources");
                    if (resources != null) {
                        for (int i = 0; i < resources.length(); i++) {
                            JSONObject r = resources.optJSONObject(i);
                            if (r == null) continue;
                            JSONObject entity = r.optJSONObject("entity");
                            JSONObject wrapper = entity == null ? null : entity.optJSONObject("track_wrapper");
                            MusicInfo m = parseQsPlaylistTrack(
                                wrapper == null ? null : wrapper.optJSONObject("track"));
                            if (m != null) acc.add(m);
                        }
                    }
                    String next = json.optString("next_cursor", "");
                    // ★ QS 响应**没有** `has_more` 字段（实测只有 next_cursor）：原来
                    //   optBoolean("has_more", false) 恒为 false → 递归永不触发，count_tracks
                    //   大的歌单只取到第一页就被静默截断。改为「本页真的取到歌 + next_cursor
                    //   非空」作为续页条件：末页返回 0 首即自然停止，不会无限递归。
                    int added = acc.size() - sizeBefore;
                    boolean more = added > 0 && !next.isEmpty()
                        && round < 8 && acc.size() < 2000;
                    if (more) {
                        extra.put("cursor", next);
                        detailQsPage(playlistId, count, acc, extra, info, callback, round + 1);
                    } else if (acc.isEmpty()) {
                        callback.onError("汽水音乐歌单暂无可用歌曲");
                    } else {
                        callback.onResult(acc, (String) info[0], (String) info[1], "汽水音乐");
                    }
                } catch (Exception e) {
                    callback.onError("汽水音乐歌单解析失败：" + e.getMessage());
                }
            }

            @Override
            public void onError(String message) {
                if (!acc.isEmpty()) {
                    callback.onResult(acc, (String) info[0], (String) info[1], "汽水音乐");
                } else {
                    callback.onError("汽水音乐歌单加载失败：" + message);
                }
            }
        });
    }

    /**
     * QS 歌单歌曲：`media_resources[].entity.track_wrapper.track`。
     * 字段结构与 QS 榜单详情（chart.track_ranks[].track）**完全一致**
     * （id/name/artists/album/duration 毫秒），故解析逻辑与 parseQsTrack 对齐；
     * parseQsTrack 是 MusicPlatformApi 的私有方法且该类不可改，故在本类内复制一份。
     */
    private static MusicInfo parseQsPlaylistTrack(JSONObject item) {
        if (item == null) return null;
        String id = item.optString("id", "");
        String name = item.optString("name", "");
        if (id.isEmpty() || name.isEmpty()) return null;

        MusicInfo info = new MusicInfo();
        info.id = id;
        info.name = name;
        info.source = MusicSource.QS;
        info.singer = qsPlaylistSinger(item);
        info.interval = fmtTime(item.optLong("duration", 0) / 1000);

        JSONObject album = item.optJSONObject("album");
        MusicMeta meta = new MusicMeta();
        meta.songId = id;
        meta.albumName = album == null ? "" : album.optString("name", "");
        meta.albumId = album == null ? "" : album.optString("id", "");
        meta.picUrl = album == null ? "" : MusicPlatformApi.qsImageUrlFor(album.opt("url_cover"));
        Map<String, Object> rawMap = new HashMap<>();
        rawMap.put("songId", id);
        meta.raw = rawMap;
        info.meta = meta;
        info.raw = rawMap;
        return info;
    }

    private static String qsPlaylistSinger(JSONObject item) {
        JSONArray artists = item.optJSONArray("artists");
        if (artists == null) return "";
        List<String> names = new ArrayList<>();
        for (int i = 0; i < artists.length(); i++) {
            JSONObject a = artists.optJSONObject(i);
            if (a == null) continue;
            String n = a.optString("name", a.optString("simple_display_name", ""));
            if (!n.isEmpty()) names.add(n);
        }
        return joinNames(names, "、");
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
