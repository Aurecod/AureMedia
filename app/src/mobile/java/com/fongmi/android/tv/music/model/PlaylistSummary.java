package com.fongmi.android.tv.music.model;

/** 精选歌单摘要（对齐 PlaylistSummary）。 */
public class PlaylistSummary {
    public String id;
    public String name;
    public MusicSource source;
    public String coverUrl;
    public String creator;
    public String description;
    public int trackCount;
    public int playCount;

    public PlaylistSummary() {}

    public PlaylistSummary(String id, String name, MusicSource source,
                           String coverUrl, String creator, int trackCount, int playCount) {
        this.id = id;
        this.name = name;
        this.source = source;
        this.coverUrl = coverUrl;
        this.creator = creator;
        this.trackCount = trackCount;
        this.playCount = playCount;
    }
}
