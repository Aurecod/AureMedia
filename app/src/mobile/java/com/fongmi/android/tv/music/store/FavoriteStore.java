package com.fongmi.android.tv.music.store;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import com.fongmi.android.tv.music.model.MusicSource;
import com.fongmi.android.tv.music.model.PlaylistSummary;

/**
 * ★ 收藏歌单存储（favorite_playlists_v1）。
 * 收藏的平台精选歌单（id/name/source/coverUrl/creator/trackCount），
 * 用于歌单详情页「收藏/取消收藏」与歌单管理页「收藏的歌单」列表。
 */
public class FavoriteStore {

    private static final String PREFS = "favorite_playlists_v1";
    private static FavoriteStore instance;

    private final SharedPreferences prefs;

    private FavoriteStore(Context context) {
        prefs = context.getApplicationContext()
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static synchronized FavoriteStore get(Context context) {
        if (instance == null) instance = new FavoriteStore(context);
        return instance;
    }

    public List<PlaylistSummary> load() {
        List<PlaylistSummary> result = new ArrayList<>();
        String raw = prefs.getString("data", "[]");
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject o = array.getJSONObject(i);
                PlaylistSummary p = new PlaylistSummary(
                    o.optString("id"), o.optString("name"),
                    MusicSource.fromCode(o.optString("source")),
                    o.optString("coverUrl"), o.optString("creator"),
                    o.optInt("trackCount"), 0);
                result.add(p);
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    public boolean contains(String id) {
        for (PlaylistSummary p : load()) {
            if (p.id.equals(id)) return true;
        }
        return false;
    }

    public void add(PlaylistSummary p) {
        List<PlaylistSummary> all = load();
        for (PlaylistSummary e : all) {
            if (e.id.equals(p.id)) return; // 已收藏
        }
        all.add(0, p);
        save(all);
    }

    public void remove(String id) {
        List<PlaylistSummary> all = load();
        all.removeIf(p -> p.id.equals(id));
        save(all);
    }

    /** 切换收藏状态；返回切换后是否已收藏。 */
    public boolean toggle(PlaylistSummary p) {
        if (contains(p.id)) {
            remove(p.id);
            return false;
        }
        add(p);
        return true;
    }

    private void save(List<PlaylistSummary> all) {
        try {
            JSONArray array = new JSONArray();
            for (PlaylistSummary p : all) {
                JSONObject o = new JSONObject();
                o.put("id", p.id);
                o.put("name", p.name == null ? "" : p.name);
                o.put("source", p.source == null ? "" : p.source.getCode());
                o.put("coverUrl", p.coverUrl == null ? "" : p.coverUrl);
                o.put("creator", p.creator == null ? "" : p.creator);
                o.put("trackCount", p.trackCount);
                array.put(o);
            }
            prefs.edit().putString("data", array.toString()).apply();
        } catch (Exception ignored) {
        }
    }
}
