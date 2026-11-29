package com.fongmi.android.tv.music.ui;

import java.util.ArrayList;
import java.util.List;

/**
 * ★ 平台排行榜静态目录（对齐 CyShineMusic leaderboard_catalog_wy.dart）。
 * 榜单是静态目录（动态目录接口不稳定，详情接口和 ID 更稳定）。
 */
public final class LeaderboardCatalog {

    public static class Board {
        public final String boardId;
        public final String name;
        public final String source; // kw/kg/tx/wy/mg

        public Board(String boardId, String name, String source) {
            this.boardId = boardId;
            this.name = name;
            this.source = source;
        }
    }

    private LeaderboardCatalog() {}

    public static List<Board> forSource(String source) {
        List<Board> result = new ArrayList<>();
        switch (source) {
            case "wy": result.addAll(WY); break;
            default: break; // 其余平台后续补
        }
        return result;
    }

    private static final List<Board> WY = list(
        b("19723756", "飙升榜"),
        b("3779629", "新歌榜"),
        b("2884035", "原创榜"),
        b("3778678", "热歌榜"),
        b("991319590", "说唱榜"),
        b("71384707", "古典榜"),
        b("1978921795", "电音榜"),
        b("5453912201", "黑胶VIP爱听榜"),
        b("71385702", "ACG榜"),
        b("745956260", "韩语榜"),
        b("10520166", "国电榜"),
        b("180106", "UK排行榜周榜"),
        b("60198", "美国Billboard榜"),
        b("3812895", "Beatport全球电子舞曲榜"),
        b("21845217", "KTV唛榜"),
        b("60131", "日本Oricon榜"),
        b("2809513713", "欧美热歌榜"),
        b("2809577409", "欧美新歌榜"),
        b("27135204", "法国 NRJ Vos Hits 周榜"),
        b("3001835560", "ACG动画榜"),
        b("3001795926", "ACG游戏榜"),
        b("3001890046", "ACG VOCALOID榜"),
        b("3112516681", "中国新乡村音乐排行榜"),
        b("5059644681", "日语榜"),
        b("5059633707", "摇滚榜"),
        b("5059642708", "国风榜"),
        b("5338990334", "潜力爆款榜"),
        b("5059661515", "民谣榜"),
        b("6688069460", "听歌识曲榜"),
        b("6723173524", "网络热歌榜"),
        b("6732051320", "俄语榜"),
        b("6732014811", "越南语榜"),
        b("6886768100", "中文DJ榜"),
        b("6939992364", "俄罗斯top hit流行音乐榜"),
        b("7095271308", "泰语榜"),
        b("7356827205", "BEAT排行榜"),
        b("7325478166", "编辑推荐榜VOL.44 天才女子摇滚乐队boygenius剖白卑微心迹"),
        b("7603212484", "LOOK直播歌曲榜"),
        b("7775163417", "赏音榜"),
        b("7785123708", "黑胶VIP新歌榜"),
        b("7785066739", "黑胶VIP热歌榜"),
        b("7785091694", "黑胶VIP爱搜榜")
    );

    private static Board b(String boardId, String name) {
        return new Board(boardId, name, "wy");
    }

    private static List<Board> list(Board... boards) {
        List<Board> list = new ArrayList<>();
        for (Board b : boards) list.add(b);
        return list;
    }
}
