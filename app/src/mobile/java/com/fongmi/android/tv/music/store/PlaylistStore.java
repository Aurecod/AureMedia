package com.fongmi.android.tv.music.store;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 本地播放列表（对齐 CyShineMusic LocalPlaylist + playlist_store，local_playlists_v1）。
 * 播放列表 = 名称 + 曲目列表（每曲 = 路径/title/artist/durationMs）。
 */
public class PlaylistStore {

    public static class Playlist {
        public String id;
        public String name;
        public List<Track> tracks = new ArrayList<>();

        public Playlist(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    public static class Track {
        public String path;
        public String dataUri;
        public String title;
        public String artist;
        public long durationMs;
        /** 平台 code（kw/kg/tx/wy/mg/qs）；空 = 本地文件（dataUri 播放）。 */
        public String source;

        public Track(String path, String dataUri, String title, String artist, long durationMs) {
            this(path, dataUri, title, artist, durationMs, "");
        }

        public Track(String path, String dataUri, String title, String artist, long durationMs, String source) {
            this.path = path;
            this.dataUri = dataUri;
            this.title = title;
            this.artist = artist;
            this.durationMs = durationMs;
            this.source = source == null ? "" : source;
        }
    }

    private static final String PREFS = "local_playlists_v1";
    private static PlaylistStore instance;

    private final SharedPreferences prefs;

    private PlaylistStore(Context context) {
        prefs = context.getApplicationContext()
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static synchronized PlaylistStore get(Context context) {
        if (instance == null) instance = new PlaylistStore(context);
        return instance;
    }

    public List<Playlist> load() {
        List<Playlist> result = new ArrayList<>();
        String raw = prefs.getString("data", "[]");
        try {
            JSONArray array = new JSONArray(raw);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                Playlist playlist = new Playlist(
                    obj.optString("id", UUID.randomUUID().toString()),
                    obj.optString("name", "歌单"));
                JSONArray tracks = obj.optJSONArray("tracks");
                if (tracks != null) {
                    for (int j = 0; j < tracks.length(); j++) {
                        JSONObject t = tracks.getJSONObject(j);
                        playlist.tracks.add(new Track(
                            t.optString("path"), t.optString("dataUri"),
                            t.optString("title"), t.optString("artist"),
                            t.optLong("durationMs"), t.optString("source")));
                    }
                }
                result.add(playlist);
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    public Playlist create(String name) {
        Playlist playlist = new Playlist(UUID.randomUUID().toString(), name);
        List<Playlist> all = load();
        all.add(playlist);
        save(all);
        return playlist;
    }

    public boolean rename(String id, String name) {
        List<Playlist> all = load();
        for (Playlist p : all) {
            if (p.id.equals(id)) {
                p.name = name;
                save(all);
                return true;
            }
        }
        return false;
    }

    public boolean delete(String id) {
        List<Playlist> all = load();
        all.removeIf(p -> p.id.equals(id));
        save(all);
        return true;
    }

    public int addTrack(String playlistId, Track track) {
        List<Playlist> all = load();
        for (Playlist p : all) {
            if (p.id.equals(playlistId)) {
                // 去重（同 path）
                for (Track existing : p.tracks) {
                    if (existing.path.equals(track.path)) return p.tracks.size();
                }
                p.tracks.add(track);
                save(all);
                return p.tracks.size();
            }
        }
        return 0;
    }

    private void save(List<Playlist> all) {
        saveAll(all);
    }

    public void saveAll(List<Playlist> all) {
        try {
            JSONArray array = new JSONArray();
            for (Playlist p : all) {
                JSONObject obj = new JSONObject();
                obj.put("id", p.id);
                obj.put("name", p.name);
                JSONArray tracks = new JSONArray();
                for (Track t : p.tracks) {
                    JSONObject to = new JSONObject();
                    to.put("path", t.path);
                    to.put("dataUri", t.dataUri);
                    to.put("title", t.title);
                    to.put("artist", t.artist);
                    to.put("durationMs", t.durationMs);
                    to.put("source", t.source == null ? "" : t.source);
                    tracks.put(to);
                }
                obj.put("tracks", tracks);
                array.put(obj);
            }
            prefs.edit().putString("data", array.toString()).apply();
        } catch (Exception ignored) {
        }
    }
}
