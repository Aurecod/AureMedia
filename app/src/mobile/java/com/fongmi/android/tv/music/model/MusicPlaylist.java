package com.fongmi.android.tv.music.model;

/**
 * 歌单 / 榜单 / 频道模型 —— 对齐 am-4u2 的 playlist 对象（.pl-card/.rank-card：
 * 1:1 封面 + 两行名称 + 平台副标；.duo-card 顶部双卡也用它）
 */
public class MusicPlaylist {

    /** 歌单 id（榜单/频道也是歌单 id） */
    public String id;
    /** 名称 */
    public String name;
    /** 封面 */
    public String cover;
    /** 简介 */
    public String desc;
    /** 歌曲数 */
    public int songCount;
    /** 播放量 */
    public long playCount;
    /** 平台：netease / qq / … */
    public String platform;

    public MusicPlaylist() { }

    public MusicPlaylist(String id, String name, String platform) {
        this.id = id;
        this.name = name;
        this.platform = platform;
    }
}
