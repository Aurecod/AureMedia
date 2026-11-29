package com.fongmi.android.tv.music.api;

import com.fongmi.android.tv.music.model.MusicInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 网易云搜索（对齐 wy_catalog.search）。
 * 歌曲搜索 type=1，返回 result.songs 数组。
 */
public class NeteaseSearchApi {

    private static final String BASE = "https://music.163.com/api";
    private static final Map<String, String> HEADERS = new HashMap<>();
    static {
        HEADERS.put("Referer", "https://music.163.com/");
    }

    public interface Callback {
        void onResult(List<MusicInfo> songs, int total, boolean hasMore);
        void onError(String message);
    }

    private NeteaseSearchApi() {}

    /** 搜索歌曲（type=1）。 */
    public static void searchSongs(String keyword, int page, int limit, Callback callback) {
        String url = BASE + "/search/get/web?s=" + enc(keyword)
            + "&type=1&offset=" + ((page - 1) * limit) + "&limit=" + limit;
        MusicNet.get(url, HEADERS, new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                try {
                    if (json.optInt("code", -1) != 200) {
                        callback.onError("网易云搜索暂时不可用");
                        return;
                    }
                    JSONObject result = json.optJSONObject("result");
                    JSONArray songs = result == null ? null : result.optJSONArray("songs");
                    List<MusicInfo> list = new ArrayList<>();
                    if (songs != null) {
                        for (int i = 0; i < songs.length(); i++) {
                            MusicInfo info = NeteaseApi.parseSong(songs.optJSONObject(i));
                            if (info != null) list.add(info);
                        }
                    }
                    int total = result == null ? 0 : result.optInt("songCount", 0);
                    callback.onResult(list, total, list.size() >= limit);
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

    private static String enc(String value) {
        try {
            return java.net.URLEncoder.encode(value, "UTF-8");
        } catch (Exception e) {
            return value;
        }
    }
}
