package com.fongmi.android.tv.music.model;

/**
 * 歌曲模型 —— 对齐 am-4u2 的 song 对象（.hot-card：name/artist/平台角标/封面）
 */
public class MusicSong {

    /** 平台内歌曲 id */
    public String id;
    /** 歌名 */
    public String name;
    /** 歌手（多人以 / 分隔） */
    public String artist;
    /** 专辑 */
    public String album;
    /** 封面 url */
    public String cover;
    /** 时长（秒） */
    public long duration;
    /** 所属平台：netease / qq / kuwo / kugou / migu */
    public String platform;
    /** 解析来源（音源 id；官方源 = platform 本身） */
    public String source;

    public MusicSong() { }

    public MusicSong(String id, String name, String artist, String platform) {
        this.id = id;
        this.name = name;
        this.artist = artist;
        this.platform = platform;
    }

    /** 展示用：歌手为空时回退专辑 */
    public String artistText() {
        if (artist != null && !artist.isEmpty()) return artist;
        return album == null || album.isEmpty() ? "未知歌手" : album;
    }
}
