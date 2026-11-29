package com.fongmi.android.tv.music.api;

import com.fongmi.android.tv.music.model.LyricInfo;
import com.fongmi.android.tv.music.model.MusicInfo;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

/**
 * 网易云歌词（对齐 wy_sdk.getLyric）。
 * GET /api/song/lyric?id={songId}&lv=-1&kv=-1&tv=-1
 */
public class NeteaseLyricApi {

    private static final Map<String, String> HEADERS = new HashMap<>();
    static {
        HEADERS.put("Referer", "https://music.163.com/");
    }

    private NeteaseLyricApi() {}

    public interface Callback {
        void onResult(LyricInfo lyric);
        void onError(String message);
    }

    public static void getLyric(MusicInfo info, Callback callback) {
        String songId = String.valueOf(info.id);
        String url = "https://music.163.com/api/song/lyric?id=" + songId
            + "&lv=-1&kv=-1&tv=-1";
        MusicNet.get(url, HEADERS, new MusicNet.Callback() {
            @Override
            public void onResult(JSONObject json) {
                LyricInfo lyric = new LyricInfo();
                lyric.lyric = json.optString("lrc", "").isEmpty()
                    ? "" : json.optJSONObject("lrc") == null
                        ? "" : json.optJSONObject("lrc").optString("lyric", "");
                JSONObject tlyric = json.optJSONObject("tlyric");
                lyric.tlyric = tlyric == null ? null : tlyric.optString("lyric", "");
                lyric.parse(lyric.lyric);
                callback.onResult(lyric);
            }

            @Override
            public void onError(String message) {
                callback.onError(message);
            }
        });
    }
}
