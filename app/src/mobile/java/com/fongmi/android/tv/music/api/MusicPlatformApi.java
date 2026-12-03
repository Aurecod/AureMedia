package com.fongmi.android.tv.music.api;

import com.fongmi.android.tv.music.model.MusicInfo;
import com.fongmi.android.tv.music.model.MusicMeta;
import com.fongmi.android.tv.music.model.Quality;
import com.fongmi.android.tv.music.model.QualityOption;
import com.fongmi.android.tv.music.source.MusicSourceCrypto;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 多平台榜单详情（tx/kg/kw，对齐 CyShineMusic leaderboard_sdk._getTx/_getKg/_getKw）。
 * 各平台独立接口 + 字段映射（musicInfo 数据字段逐项对齐 parseTxTrack/KgPlaylistAdapter/KwPlaylistAdapter）。
 */
public class MusicPlatformApi {

    public interface Callback {
        void onResult(List<MusicInfo> tracks, String name, String coverUrl, String creator);
        void onError(String message);
    }

    // ---- kw AES key（对齐 leaderboard_sdk._kwKey）----
    private static final byte[] KW_KEY = {
        (byte)112, (byte)87, (byte)39, (byte)61, (byte)199, (byte)250, (byte)41,
        (byte)191, (byte)57, (byte)68, (byte)45, (byte)114, (byte)221, (byte)94,
        (byte)140, (byte)228
    };
    private static final String KW_APP_ID = "y67sprxhhpws";

    private MusicPlatformApi() {}

    public static void load(String source, String boardId, Callback callback) {
        switch (source) {
            case "tx": tx(boardId, callback); break;
            case "kg": kg(boardId, callback); break;
            case "kw": kw(boardId, callback); break;
            case "mg": mg(boardId, callback); break;
            case "qs": qs(boardId, callback); break;
            case "wy": NeteaseApi.playlistDetail(boardId, new NeteaseApi.MusicNetCallback() {
                private String hName = "", hCover = "", hCreator = "";
                @Override
                public void onHeader(String name, String cover, String creator) {
                    hName = name; hCover = cover; hCreator = creator;
                }
                @Override
                public void onTracks(List<MusicInfo> result) {
                    callback.onResult(result, hName, hCover, hCreator); // ★ 传榜单名/封面/创建者
                }
                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            }); break;
            default: callback.onError("不支持的音源平台"); break;
        }
    }

    // ---- TX ----

    private static void tx(String boardId, Callback callback) {
        Map<String, Object> request = new HashMap<>();
        Map<String, Object> toplist = new HashMap<>();
        toplist.put("module", "musicToplist.ToplistInfoServer");
        toplist.put("method", "GetDetail");
        Map<String, Object> param = new HashMap<>();
        // ★ topid 必须是整数：String 返回 code 10006（参数错误）→ 0 首。Q-music 用 parseInt。
        try {
            param.put("topid", Integer.parseInt(boardId));
        } catch (NumberFormatException e) {
            param.put("topid", boardId);
        }
        param.put("num", 300);
        toplist.put("param", param);
        request.put("toplist", toplist);
        Map<String, Object> comm = new HashMap<>();
        comm.put("uin", 0);
        comm.put("format", "json");
        comm.put("ct", 20);
        comm.put("cv", 1859);
        request.put("comm", comm);

        MusicNet.post("https://u.y.qq.com/cgi-bin/musicu.fcg", request,
            headers("User-Agent", "Mozilla/5.0 (compatible; MSIE 9.0; Windows NT 6.1; WOW64; Trident/5.0)"),
            new MusicNet.Callback() {
                @Override
                public void onResult(JSONObject json) {
                    try {
                        if (json.optInt("code", -1) != 0) {
                            callback.onError("QQ 排行榜加载失败");
                            return;
                        }
                        JSONObject top = json.optJSONObject("toplist");
                        if (top == null || top.optInt("code", -1) != 0) {
                            callback.onError("QQ 排行榜加载失败");
                            return;
                        }
                        JSONObject data = top.optJSONObject("data");
                        if (data == null) {
                            callback.onError("QQ 排行榜加载失败");
                            return;
                        }
                        JSONObject info = data.optJSONObject("data");
                        JSONArray songs = data.optJSONArray("songInfoList");
                        List<MusicInfo> tracks = new ArrayList<>();
                        if (songs != null) {
                            for (int i = 0; i < songs.length(); i++) {
                                MusicInfo m = parseTxTrack(songs.optJSONObject(i));
                                if (m != null) tracks.add(m);
                            }
                        }
                        String name = info == null ? "" : info.optString("title", "");
                        String cover = info == null ? "" : firstNonEmpty(info, "frontPicUrl", "headPicUrl");
                        String creator = "QQ音乐";
                        callback.onResult(tracks, name, https(cover), creator);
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

    // ★ package-private：精选歌单详情（FeaturedPlaylistApi.detailTx）复用同一解析器。
    static MusicInfo parseTxTrack(JSONObject item) {
        if (item == null) return null;
        JSONObject file = item.optJSONObject("file");
        String songMid = item.optString("mid", "");
        String songIdNum = item.optString("id", "");
        String mediaMid = file == null ? "" : file.optString("media_mid", "");
        if (file == null || songMid.isEmpty() || mediaMid.isEmpty()) return null;
        JSONObject album = item.optJSONObject("album");
        String albumMid = album == null ? "" : album.optString("mid", "");
        String albumIdNum = album == null ? "" : album.optString("id", "");
        String albumName = album == null ? "" : album.optString("name", "");

        List<QualityOption> qualitys = parseTxQualityOptions(file, item.optJSONArray("vs"));
        MusicInfo info = new MusicInfo();
        info.id = songMid;
        info.name = firstNonEmpty(item, "title", "name");
        info.singer = txSinger(item.optJSONArray("singer"));
        info.source = com.fongmi.android.tv.music.model.MusicSource.TX;
        info.interval = formatPlayTime(item.optLong("interval", 0));

        MusicMeta meta = new MusicMeta();
        meta.songId = songMid;
        meta.metaId = songIdNum.isEmpty() ? songMid : songIdNum;
        meta.strMediaMid = mediaMid;
        meta.albumName = albumName;
        meta.albumId = albumIdNum.isEmpty() ? albumMid : albumIdNum;
        meta.albumMid = albumMid;
        meta.picUrl = albumMid.isEmpty() ? null
            : "https://y.gtimg.cn/music/photo_new/T002R500x500M000" + albumMid + ".jpg";
        meta.qualitys = qualitys;
        Map<String, Object> raw = new HashMap<>();
        raw.put("songId", songIdNum.isEmpty() ? songMid : songIdNum);
        raw.put("songmid", songMid);
        raw.put("albumName", albumName);
        raw.put("albumId", albumIdNum.isEmpty() ? albumMid : albumIdNum);
        raw.put("strMediaMid", mediaMid);
        raw.put("albumMid", albumMid);
        meta.raw = raw;
        info.meta = meta;
        info.raw = raw;
        return info;
    }

    private static List<QualityOption> parseTxQualityOptions(JSONObject file, JSONArray vs) {
        List<QualityOption> list = new ArrayList<>();
        // 简化：仅 flac/320/128 由 file 的 size 推断（对齐 TxPlaylistAdapter 主档位）
        String size = file.optString("size", "");
        if (!size.isEmpty()) {
            QualityOption option = new QualityOption();
            option.type = Quality.FLAC;
            option.size = size;
            list.add(option);
        }
        return list;
    }

    private static String txSinger(JSONArray singers) {
        if (singers == null) return "";
        List<String> names = new ArrayList<>();
        for (int i = 0; i < singers.length(); i++) {
            JSONObject s = singers.optJSONObject(i);
            if (s == null) continue;
            String name = s.optString("name", "");
            if (!name.isEmpty()) names.add(name);
        }
        return join(names, "、");
    }

    // ---- KG ----

    private static void kg(String boardId, Callback callback) {
        kgPage(boardId, 1, new ArrayList<>(), 0, callback);
    }

    private static void kgPage(String boardId, int page, List<MusicInfo> acc, int total, Callback callback) {
        String url = "http://mobilecdnbj.kugou.com/api/v3/rank/song?version=9108&ranktype=1&plat=0"
            + "&pagesize=100&area_code=1&page=" + page + "&rankid=" + boardId
            + "&with_res_tag=0&show_portrait_mv=1";
        MusicNet.get(url, null, new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                try {
                    if (json.optInt("errcode", -1) != 0) {
                        callback.onError("酷狗排行榜加载失败");
                        return;
                    }
                    JSONObject data = json.optJSONObject("data");
                    if (data == null) {
                        callback.onError("酷狗排行榜加载失败");
                        return;
                    }
                    int totalNow = data.optInt("total", total);
                    JSONArray info = data.optJSONArray("info");
                    if (info != null) {
                        for (int i = 0; i < info.length(); i++) {
                            MusicInfo m = parseKgTrack(info.optJSONObject(i));
                            if (m != null) acc.add(m);
                        }
                    }
                    int loaded = info == null ? 0 : info.length();
                    if (loaded < 100 || (totalNow > 0 && acc.size() >= totalNow)) {
                        callback.onResult(acc, "", "", "酷狗音乐");
                    } else {
                        kgPage(boardId, page + 1, acc, totalNow, callback);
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

    private static MusicInfo parseKgTrack(JSONObject item) {
        if (item == null) return null;
        // ★ 对齐 Q-music kg leaderboard filterData：真实字段在顶层（audio_id/authors/remark/album_id），
        // audio_info/album_info 为空对象（此前读不到 → id 落回 hash、singer/album 空）。
        String hash = firstNonEmpty(item, "hash", "FileHash");
        String audioId = firstNonEmpty(item, "audio_id", "audioid", "song_id", "songId");
        if (audioId.isEmpty()) audioId = hash;
        if (audioId.isEmpty()) return null;

        MusicInfo info = new MusicInfo();
        info.id = audioId;
        info.name = item.optString("songname", item.optString("songName", ""));
        info.singer = kgSinger(item.optJSONArray("authors"), null, null);
        info.source = com.fongmi.android.tv.music.model.MusicSource.KG;
        info.interval = formatPlayTime(item.optLong("duration", 0));

        String albumId = item.optString("album_id", "");
        String albumName = item.optString("remark", "");
        String picUrl = firstNonEmpty(item, "img", "album_sizable_cover", "album_audio_id", "topic_url");
        MusicMeta meta = new MusicMeta();
        meta.songId = audioId;
        meta.metaId = null;
        meta.hash = hash;
        meta.albumName = albumName;
        meta.picUrl = picUrl.isEmpty() ? null : picUrl;
        meta.albumId = albumId;
        List<QualityOption> qualitys = new ArrayList<>();
        // ★ 对齐 Q-music kg 多档位：filesize(128k)/320filesize(320k)/sqfilesize(flac)/filesize_high(flac24bit)，各带 hash。
        addKgQuality(qualitys, Quality.K128, item.optString("filesize", ""), item.optString("hash", ""));
        addKgQuality(qualitys, Quality.K320, item.optString("320filesize", ""), item.optString("320hash", ""));
        addKgQuality(qualitys, Quality.FLAC, item.optString("sqfilesize", ""), item.optString("sqhash", ""));
        addKgQuality(qualitys, Quality.FLAC24BIT, item.optString("filesize_high", ""), item.optString("hash_high", ""));
        if (qualitys.isEmpty()) {
            QualityOption q = new QualityOption();
            q.type = Quality.K320;
            q.size = item.optString("filesize", "");
            q.hash = hash;
            qualitys.add(q);
        }
        meta.qualitys = qualitys;
        Map<String, Object> raw = new HashMap<>();
        raw.put("hash", hash);
        raw.put("albumId", albumId);
        meta.raw = raw;
        info.meta = meta;
        info.raw = raw;
        return info;
    }

    private static void addKgQuality(List<QualityOption> qualitys, Quality type, String size, String hash) {
        if (size == null || size.isEmpty()) return;
        QualityOption q = new QualityOption();
        q.type = type;
        q.size = size;
        q.hash = hash;
        qualitys.add(q);
    }

    private static String kgSinger(JSONArray singers, JSONArray authorName, JSONArray authors) {
        List<String> names = new ArrayList<>();
        if (singers != null) {
            for (int i = 0; i < singers.length(); i++) {
                JSONObject s = singers.optJSONObject(i);
                if (s == null) continue;
                String name = s.optString("name", "");
                if (!name.isEmpty()) names.add(name);
            }
        }
        if (names.isEmpty() && authorName != null) {
            for (int i = 0; i < authorName.length(); i++) {
                String name = authorName.optString(i, "");
                if (!name.isEmpty()) names.add(name);
            }
        }
        if (names.isEmpty() && authors != null) {
            for (int i = 0; i < authors.length(); i++) {
                JSONObject a = authors.optJSONObject(i);
                if (a == null) continue;
                String name = a.optString("author_name", a.optString("name", ""));
                if (!name.isEmpty()) names.add(name);
            }
        }
        return join(names, "、");
    }

    // ---- KW ----

    private static void kw(String boardId, Callback callback) {
        try {
            Map<String, Object> request = new HashMap<>();
            request.put("uid", "");
            request.put("devId", "");
            request.put("sFrom", "kuwo_sdk");
            request.put("user_type", "AP");
            request.put("carSource", "kwplayercar_ar_6.0.1.0_apk_keluze.apk");
            request.put("id", boardId);
            request.put("pn", 0);
            request.put("rn", 100);
            String plain = new JSONObject(request).toString();
            String encoded = MusicSourceCrypto.aesEcbPkcs7(
                plain.getBytes(StandardCharsets.UTF_8), KW_KEY);
            long time = System.currentTimeMillis();
            String sign = MusicSourceCrypto.md5(KW_APP_ID + encoded + time).toUpperCase();
            String url = "https://wbd.kuwo.cn/api/bd/bang/bang_info?data=" + encoded
                + "&time=" + time + "&appId=" + KW_APP_ID + "&sign=" + sign;
            MusicNet.getRaw(url, null, new MusicNet.RawCallback() {
                @Override
                public void onResult(String body) {
                    try {
                        // ★ 酷我排行榜响应是密文 Base64（AES-ECB-PKCS7 加密），需解密后 JSON 解析。
                        String decrypted = MusicSourceCrypto.aesEcbPkcs7Decrypt(body, KW_KEY);
                        JSONObject json = new JSONObject(decrypted);
                        if (json.optInt("code", -1) != 200) {
                            callback.onError("酷我排行榜加载失败");
                            return;
                        }
                        JSONObject data = json.optJSONObject("data");
                        if (data == null) {
                            callback.onError("酷我排行榜加载失败");
                            return;
                        }
                        JSONArray musiclist = data.optJSONArray("musiclist");
                        List<MusicInfo> tracks = new ArrayList<>();
                        if (musiclist != null) {
                            for (int i = 0; i < musiclist.length(); i++) {
                                MusicInfo m = parseKwTrack(musiclist.optJSONObject(i));
                                if (m != null) tracks.add(m);
                            }
                        }
                        String name = data.optString("name", "");
                        String cover = data.optString("pic", "");
                        callback.onResult(tracks, name, cover, "酷我音乐");
                    } catch (Exception e) {
                        callback.onError(e.getMessage());
                    }
                }

                @Override
                public void onError(String message) {
                    callback.onError(message);
                }
            });
        } catch (Exception e) {
            callback.onError(e.getMessage());
        }
    }

    // ★ package-private：精选歌单详情（FeaturedPlaylistApi.detailKw）复用同一解析器。
    static MusicInfo parseKwTrack(JSONObject item) {
        if (item == null) return null;
        // ★ 对齐 Q-music kw leaderboard filterData：真实字段是 id（songmid）+ duration（秒），非 rid/songTimeMinutes。
        String rid = item.optString("id", "");
        if (rid.isEmpty()) rid = item.optString("rid", "");
        if (rid.isEmpty()) return null;
        MusicInfo info = new MusicInfo();
        info.id = rid;
        info.name = item.optString("name", "");
        info.singer = item.optString("artist", "");
        info.source = com.fongmi.android.tv.music.model.MusicSource.KW;
        info.interval = formatPlayTime(item.optLong("duration", 0));

        MusicMeta meta = new MusicMeta();
        meta.songId = rid;
        meta.metaId = null;
        meta.albumName = item.optString("album", "");
        // ★ 榜单详情封面在 pic，歌单详情（nplserver.pl.svc getlistinfo）在 albumpic，
        //   两处复用同一解析器，故两个字段都读。
        meta.picUrl = firstNonEmpty(item, "pic", "albumpic");
        List<QualityOption> qualitys = new ArrayList<>();
        // ★ 对齐 Q-music n_minfo 音质解析：level:X,bitrate:320,format:mp3,size:9.35M;...（flac24bit/flac/320k/128k）
        //   榜单详情是小写 n_minfo，歌单详情是大写 N_MINFO（JSONObject.optString 大小写敏感），两者都读。
        String nMinfo = firstNonEmpty(item, "n_minfo", "N_MINFO");
        if (!nMinfo.isEmpty()) {
            for (String part : nMinfo.split(";")) {
                String bitrate = matchGroup(part, "bitrate:(\\d+)");
                String size = matchGroup(part, "size:([\\w.]+)");
                if (bitrate.isEmpty()) continue;
                Quality quality = kwQualityForBitrate(bitrate);
                if (quality != null) {
                    QualityOption q = new QualityOption();
                    q.type = quality;
                    q.size = size;
                    qualitys.add(q);
                }
            }
        }
        if (qualitys.isEmpty()) {
            QualityOption q = new QualityOption();
            q.type = Quality.K128;
            q.size = "";
            qualitys.add(q);
        }
        meta.qualitys = qualitys;
        meta.raw = new HashMap<>();
        info.meta = meta;
        info.raw = meta.raw;
        return info;
    }

    /** 酷我 bitrate → Quality（对齐 Q-music kw 音质档位）。 */
    private static Quality kwQualityForBitrate(String bitrate) {
        switch (bitrate) {
            case "4000": return Quality.FLAC24BIT;
            case "2000": return Quality.FLAC;
            case "320": return Quality.K320;
            case "128": return Quality.K128;
            default: return null;
        }
    }

    /** 从字符串提取正则第一组（n_minfo 音质解析用）。 */
    private static String matchGroup(String text, String regex) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile(regex).matcher(text);
        return m.find() ? m.group(1) : "";
    }

    // ---- MG ----

    private static void mg(String boardId, Callback callback) {
        String url = "https://app.c.nf.migu.cn/MIGUM2.0/v1.0/content/"
            + "querycontentbyId.do?columnId=" + boardId + "&needAll=0";
        Map<String, String> headers = new HashMap<>();
        headers.put("Referer", "https://app.c.nf.migu.cn/");
        headers.put("User-Agent", "Mozilla/5.0 (Linux; Android 5.1.1) AppleWebKit/537.36 Mobile Safari/537.36");
        headers.put("channel", "0146921");
        MusicNet.get(url, headers, new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                try {
                    if (!"000000".equals(json.optString("code"))) {
                        callback.onError("咪咕排行榜加载失败");
                        return;
                    }
                    JSONObject info = json.optJSONObject("columnInfo");
                    if (info == null) {
                        callback.onError("咪咕排行榜加载失败");
                        return;
                    }
                    JSONArray contents = info.optJSONArray("contents");
                    List<MusicInfo> tracks = new ArrayList<>();
                    if (contents != null) {
                        for (int i = 0; i < contents.length() && tracks.size() < 200; i++) {
                            JSONObject item = contents.optJSONObject(i);
                            if (item == null) continue;
                            JSONObject obj = item.optJSONObject("objectInfo");
                            MusicInfo m = parseMgTrack(obj);
                            if (m != null && !containsId(tracks, m.id)) tracks.add(m);
                        }
                    }
                    JSONObject ops = info.optJSONObject("opNumItem");
                    String cover = info.optString("columnPicUrl", info.optString("columnSmallpicUrl", ""));
                    String name = info.optString("columnTitle", "");
                    callback.onResult(tracks, name, cover, "咪咕音乐");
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

    private static MusicInfo parseMgTrack(JSONObject item) {
        if (item == null) return null;
        Object songId = item.opt("songId");
        String copyrightId = item.optString("copyrightId", "");
        if (songId == null || copyrightId.isEmpty()) return null;
        MusicInfo info = new MusicInfo();
        info.id = String.valueOf(songId);
        info.name = item.optString("songName", item.optString("name", ""));
        info.source = com.fongmi.android.tv.music.model.MusicSource.MG;
        // ★ 对齐 Q-music mg：interval 用 length（"00:03:09" 字符串），非 duration（不存在）。
        info.interval = formatMgLength(item.optString("length", ""));
        if (info.interval.isEmpty()) info.interval = formatPlayTime(item.optLong("duration", 0));
        info.singer = mgSinger(item);

        MusicMeta meta = new MusicMeta();
        meta.songId = songId;
        meta.metaId = null;
        meta.copyrightId = copyrightId;
        meta.albumName = item.optString("album", "");
        meta.albumId = item.opt("albumId");
        // ★ 对齐 Q-music mg：封面用 albumImgs[].img（img1-3 实测全空）。
        String img = firstMgImage(item);
        if (img.isEmpty()) img = firstNonEmpty(item, "img3", "img2", "img1", "singerImg");
        if (!img.isEmpty() && !img.startsWith("http")) img = "http://d.musicapp.migu.cn" + img;
        meta.picUrl = img.isEmpty() ? null : img;
        meta.lrcUrl = item.optString("lrcUrl", "");
        meta.mrcUrl = item.optString("mrcUrl", item.optString("mrcurl", ""));
        meta.trcUrl = item.optString("trcUrl", "");
        List<QualityOption> qualitys = new ArrayList<>();
        JSONArray formats = item.optJSONArray("audioFormats");
        if (formats == null) formats = item.optJSONArray("newRateFormats");
        if (formats == null) formats = item.optJSONArray("rateFormats");
        if (formats != null) {
            for (int i = 0; i < formats.length(); i++) {
                JSONObject f = formats.optJSONObject(i);
                if (f == null) continue;
                Quality q = mgQuality(f.optString("formatType", ""));
                if (q == null) continue;
                QualityOption qo = new QualityOption();
                qo.type = q;
                qo.size = f.optString("size",
                    f.optString("androidSize", f.optString("asize", f.optString("isize", ""))));
                qualitys.add(qo);
            }
        }
        meta.qualitys = qualitys;
        meta.raw = new HashMap<>();
        meta.raw.put("copyrightId", copyrightId);
        meta.raw.put("songId", songId);
        info.meta = meta;
        info.raw = meta.raw;
        return info;
    }

    /** 咪咕 "00:03:09" → "3:09"（对齐 Q-music 歌曲 interval）。 */
    private static String formatMgLength(String length) {
        if (length == null || length.isEmpty()) return "";
        String[] parts = length.split(":");
        if (parts.length < 2) return length;
        int h = parts.length == 3 ? Integer.parseInt(parts[0]) : 0;
        int m = Integer.parseInt(parts[parts.length - 2]);
        int s = Integer.parseInt(parts[parts.length - 1]);
        return formatPlayTime(h * 3600L + m * 60L + s);
    }

    /** 咪咕歌手：优先 singers[].name / artists[].name，回退 singer 字符串。 */
    private static String mgSinger(JSONObject item) {
        JSONArray singers = item.optJSONArray("singers");
        if (singers == null) singers = item.optJSONArray("artists");
        List<String> names = new ArrayList<>();
        if (singers != null) {
            for (int i = 0; i < singers.length(); i++) {
                JSONObject s = singers.optJSONObject(i);
                if (s == null) continue;
                String name = s.optString("name", "");
                if (!name.isEmpty()) names.add(name);
            }
        }
        if (!names.isEmpty()) return join(names, "、");
        String singer = item.optString("singer", "");
        return singer.isEmpty() ? "" : singer.replace("、", "、");
    }

    /** 咪咕封面：albumImgs[].img（Q-music 用这个，img1-3 实测全空）。 */
    private static String firstMgImage(JSONObject item) {
        JSONArray imgs = item.optJSONArray("albumImgs");
        if (imgs != null) {
            for (int i = 0; i < imgs.length(); i++) {
                JSONObject img = imgs.optJSONObject(i);
                if (img == null) continue;
                String url = img.optString("img", "");
                if (!url.isEmpty()) return url;
            }
        }
        return "";
    }

    private static Quality mgQuality(String formatType) {
        switch (formatType) {
            case "PQ": return Quality.K128;
            case "HQ": return Quality.K320;
            case "SQ": return Quality.FLAC;
            case "ZQ":
            case "ZQ24": return Quality.FLAC24BIT;
            default: return null;
        }
    }

    private static boolean containsId(List<MusicInfo> tracks, String id) {
        for (MusicInfo m : tracks) if (id != null && id.equals(m.id)) return true;
        return false;
    }

    // ---- QS ----

    private static final Map<String, String> QS_COMMON = new HashMap<String, String>() {{
        put("aid", "386088");
        put("app_name", "luna_pc");
        put("region", "cn");
        put("geo_region", "cn");
        put("os_region", "cn");
        put("version_name", "3.7.0");
        put("version_code", "3.7.0");
        put("channel", "official");
        put("build_mode", "master");
        put("ac", "wifi");
        put("tz_name", "Asia/Shanghai");
        put("device_platform", "windows");
        put("device_type", "Windows");
        put("os_version", "Windows 10 Pro");
    }};

    private static void qs(String boardId, Callback callback) {
        String nativeId = boardId.startsWith("chart:") ? boardId.substring(6) : boardId;
        String url = qsUrl("/luna/pc/charts/" + nativeId, null);
        MusicNet.get(url, qsHeaders(null), new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                try {
                    // ★ 汽水音乐成功响应**不带 status_code 字段**（只有 chart/status_info）；
                    //   失败才带（如 1000004 ERR_INVALID_PARAM）。故默认值必须是 0（成功），
                    //   不能是 -1，否则 optInt 返回 -1 → -1 != 0 → 永远报"榜单加载失败"。
                    if (json.optInt("status_code", 0) != 0) {
                        callback.onError("汽水音乐榜单加载失败");
                        return;
                    }
                    JSONObject chart = json.optJSONObject("chart");
                    if (chart == null || !chart.has("track_ranks")) {
                        callback.onError("汽水音乐榜单加载失败");
                        return;
                    }
                    JSONArray ranks = chart.optJSONArray("track_ranks");
                    List<MusicInfo> tracks = new ArrayList<>();
                    if (ranks != null) {
                        for (int i = 0; i < ranks.length(); i++) {
                            JSONObject rank = ranks.optJSONObject(i);
                            JSONObject track = rank == null ? null : rank.optJSONObject("track");
                            MusicInfo m = parseQsTrack(track);
                            if (m != null) tracks.add(m);
                        }
                    }
                    String cover = chart.optString("url_cover", "");
                    if (cover.isEmpty() && !tracks.isEmpty() && tracks.get(0).meta != null
                        && tracks.get(0).meta.picUrl != null) cover = tracks.get(0).meta.picUrl;
                    callback.onResult(tracks, chart.optString("title", ""), cover, "汽水音乐");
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

    /**
     * ★ 汽水榜单目录（对齐原版 qishuiSdk.boards()，动态 discover）。
     * 原版 qs 目录不走静态表：POST /luna/pc/discover，取
     * blocks[].type=='discover_top_song_list' → inner_block[].type=='discover_track_top_list'
     * 的 inner_block_id 作为 boardId，并自带 previewTracks。
     */
    public static void loadQsBoards(final com.fongmi.android.tv.music.ui.LeaderboardCatalog.Callback cb) {
        String url = qsUrlFor("/luna/pc/discover", null);
        MusicNet.postRaw(url, "{}", qsHeaders("{}"), new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                try {
                    java.util.LinkedHashSet<String> seen = new java.util.LinkedHashSet<>();
                    List<com.fongmi.android.tv.music.ui.LeaderboardCatalog.Board> boards = new ArrayList<>();
                    JSONArray blocks = json.optJSONArray("blocks");
                    if (blocks == null) { cb.onResult(boards); return; }
                    for (int i = 0; i < blocks.length(); i++) {
                        JSONObject block = blocks.optJSONObject(i);
                        if (block == null || !"discover_top_song_list".equals(block.optString("type", ""))) continue;
                        JSONArray inners = block.optJSONArray("inner_block");
                        if (inners == null) continue;
                        for (int j = 0; j < inners.length(); j++) {
                            JSONObject inner = inners.optJSONObject(j);
                            if (inner == null || !"discover_track_top_list".equals(inner.optString("type", ""))) continue;
                            String id = inner.optString("inner_block_id", "");
                            if (id.isEmpty() || !seen.add(id)) continue;
                            com.fongmi.android.tv.music.ui.LeaderboardCatalog.Board board =
                                new com.fongmi.android.tv.music.ui.LeaderboardCatalog.Board(
                                    id, inner.optString("title", ""), "qs");
                            board.updateFrequency = inner.optString("desc", "");
                            List<MusicInfo> tracks = new ArrayList<>();
                            JSONArray resources = inner.optJSONArray("resources");
                            if (resources != null) {
                                for (int k = 0; k < resources.length() && tracks.size() < 3; k++) {
                                    JSONObject res = resources.optJSONObject(k);
                                    MusicInfo m = res == null ? null : parseQsTrack(res.optJSONObject("track"));
                                    if (m != null) tracks.add(m);
                                }
                            }
                            board.previewTracks = tracks;
                            boards.add(board);
                        }
                    }
                    cb.onResult(boards);
                } catch (Exception e) {
                    cb.onError(e.getMessage() == null ? "汽水音乐榜单加载失败" : e.getMessage());
                }
            }

            @Override
            public void onError(String message) {
                cb.onError(message == null ? "汽水音乐榜单加载失败" : message);
            }
        });
    }

    private static MusicInfo parseQsTrack(JSONObject item) {
        if (item == null) return null;
        String id = item.optString("id", "");
        String name = item.optString("name", "");
        if (id.isEmpty() || name.isEmpty()) return null;
        MusicInfo info = new MusicInfo();
        info.id = id;
        info.name = name;
        info.source = com.fongmi.android.tv.music.model.MusicSource.QS;
        JSONArray artists = item.optJSONArray("artists");
        StringBuilder sb = new StringBuilder();
        if (artists != null) {
            for (int i = 0; i < artists.length(); i++) {
                JSONObject a = artists.optJSONObject(i);
                if (a == null) continue;
                String n = a.optString("name", a.optString("simple_display_name", ""));
                if (!n.isEmpty()) { if (sb.length() > 0) sb.append("、"); sb.append(n); }
            }
        }
        info.singer = sb.toString();
        info.interval = formatPlayTime(item.optLong("duration", 0) / 1000);
        JSONObject album = item.optJSONObject("album");
        MusicMeta meta = new MusicMeta();
        meta.songId = id;
        meta.metaId = null;
        meta.albumName = album == null ? "" : album.optString("name", "");
        meta.albumId = album == null ? "" : album.optString("id", "");
        meta.picUrl = album == null ? "" : qsImageUrl(album.opt("url_cover"));
        meta.raw = new HashMap<>();
        meta.raw.put("songId", id);
        info.meta = meta;
        info.raw = meta.raw;
        return info;
    }

    public static String qsUrlFor(String path, Map<String, String> extra) {
        return qsUrl(path, extra);
    }
    public static Map<String, String> qsHeadersFor(String body) {
        return qsHeaders(body);
    }
    public static String qsImageUrlFor(Object value) {
        return qsImageUrl(value);
    }
    private static String qsUrl(String path, Map<String, String> extra) {
        StringBuilder sb = new StringBuilder("https://api.qishui.com").append(path).append("?");
        Map<String, String> all = new HashMap<>(QS_COMMON);
        if (extra != null) all.putAll(extra);
        boolean first = true;
        for (Map.Entry<String, String> e : all.entrySet()) {
            if (!first) sb.append("&");
            sb.append(java.net.URLEncoder.encode(e.getKey())).append("=")
              .append(java.net.URLEncoder.encode(e.getValue()));
            first = false;
        }
        return sb.toString();
    }

    private static Map<String, String> qsHeaders(String body) {
        Map<String, String> h = new HashMap<>();
        h.put("User-Agent", "LunaPC/3.7.0(official)");
        h.put("Accept", "application/json");
        h.put("x-luna-is-local-user", "0");
        if (body != null) {
            h.put("Content-Type", "application/json; charset=utf-8");
            try {
                h.put("x-ss-stub", MusicSourceCrypto.md5(body).toUpperCase());
            } catch (Exception e) {
                h.put("x-ss-stub", "");
            }
        }
        return h;
    }

    private static String qsImageUrl(Object value) {
        if (value instanceof String) return (String) value;
        if (value instanceof JSONObject) {
            JSONObject img = (JSONObject) value;
            String u = img.optString("url", "");
            if (!u.isEmpty()) return u;
            JSONArray urls = img.optJSONArray("urls");
            if (urls != null && urls.length() > 0) {
                JSONObject first = urls.optJSONObject(0);
                if (first != null) return first.optString("url", "");
            }
        }
        return "";
    }

    // ---- 工具 ----

    private static Map<String, String> headers(String... kv) {
        Map<String, String> map = new HashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) map.put(kv[i], kv[i + 1]);
        return map;
    }

    private static String firstNonEmpty(JSONObject obj, String... keys) {
        if (obj == null) return "";
        for (String key : keys) {
            String v = obj.optString(key, "");
            if (!v.isEmpty()) return v;
        }
        return "";
    }

    private static String https(String url) {
        if (url == null || url.isEmpty()) return url;
        return url.startsWith("http://") ? url.replace("http://", "https://") : url;
    }

    private static String formatPlayTime(long seconds) {
        long m = seconds / 60;
        long s = seconds % 60;
        return m + ":" + String.format("%02d", s);
    }

    private static String join(List<String> list, String sep) {
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            if (sb.length() > 0) sb.append(sep);
            sb.append(s);
        }
        return sb.toString();
    }
}
