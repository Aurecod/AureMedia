package com.fongmi.android.tv.music;

/** 歌单模型（为你推荐/频道/精品榜单，对标 am-4u2 album/rank-card） */
public class MusicPlaylist {
    public String id;
    public String name;
    public String cover;
    public String desc;   // 歌单简介（详情页显示，对标 am-4u2 openPlaylistDetail）
    public int songCount; // 歌曲数
    public long playCount;
    public String platform;
}
