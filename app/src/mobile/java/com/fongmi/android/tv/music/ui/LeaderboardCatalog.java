package com.fongmi.android.tv.music.ui;

import com.fongmi.android.tv.music.model.MusicInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * ★ 平台排行榜静态目录（对齐 CyShineMusic leaderboard_catalog_{kw,kg,tx,wy}.dart）。
 * 榜单是静态目录（动态目录接口不稳定，详情接口和 ID 更稳定）。
 */
public final class LeaderboardCatalog {

    public static class Board {
        public final String boardId;
        public final String name;
        public final String source; // kw/kg/tx/wy/mg

        // 运行时由 LeaderboardPreviewLoader 从榜单详情补全（对齐原版 preview()）。
        public String coverUrl;
        public String updateFrequency;
        public List<MusicInfo> previewTracks;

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
            case "kw": result.addAll(KW); break;
            case "kg": result.addAll(KG); break;
            case "tx": result.addAll(TX); break;
            case "wy": result.addAll(WY); break;
            case "mg": result.addAll(MG); break;
            default: break;
        }
        return result;
    }

    /**
     * ★ 汽水榜单目录（对齐原版 qishuiSdk.boards()，动态 discover）。
     * 原版 qs 目录不走静态表，从 POST /luna/pc/discover 的
     * blocks[].type=='discover_top_song_list' 取 inner_block_id。
     */
    public static void loadQsBoards(final Callback callback) {
        com.fongmi.android.tv.music.api.MusicPlatformApi.loadQsBoards(callback);
    }

    /** 榜单目录异步回调。 */
    public interface Callback {
        void onResult(List<Board> boards);
        void onError(String message);
    }

    /**
     * ★ 统一榜单目录入口：静态目录（kw/kg/tx/wy/mg）同步回调；
     * 汽水 qs 走动态 discover 异步加载（对齐原版 qishuiSdk.boards()）。
     */
    public static void loadBoards(final String source, final Callback callback) {
        if ("qs".equals(source)) {
            loadQsBoards(callback);
            return;
        }
        callback.onResult(forSource(source));
    }

    private static Board b(String boardId, String name) {
        return new Board(boardId, name, "wy");
    }

    private static List<Board> list(String source, String[][] rows) {
        List<Board> list = new ArrayList<>();
        for (String[] row : rows) list.add(new Board(row[0], row[1], source));
        return list;
    }

    private static final List<Board> KW = list("kw", new String[][]{
        {"93","飙升榜"},{"17","新歌榜"},{"16","热歌榜"},{"158","抖音热歌榜"},
        {"292","铃声榜"},{"284","热评榜"},{"290","ACG新歌榜"},{"286","台湾KKBOX榜"},
        {"279","冬日暖心榜"},{"281","巴士随身听榜"},{"255","KTV点唱榜"},
        {"280","家务进行曲榜"},{"282","熬夜修仙榜"},{"283","枕边轻音乐榜"},
        {"278","古风音乐榜"},{"264","Vlog音乐榜"},{"242","电音榜"},{"187","流行趋势榜"},
        {"204","现场音乐榜"},{"186","ACG神曲榜"},{"185","最强翻唱榜"},{"26","经典怀旧榜"},
        {"104","华语榜"},{"182","粤语榜"},{"22","欧美榜"},{"184","韩语榜"},{"183","日语榜"},
        {"145","会员畅听榜"},{"153","网红新歌榜"},{"64","影视金曲榜"},{"176","DJ嗨歌榜"},
        {"106","真声音"},{"12","Billboard榜"},{"49","iTunes音乐榜"},{"180","beatport电音榜"},
        {"13","英国UK榜"},{"164","百大DJ榜"},{"246","YouTube音乐排行榜"},
        {"265","韩国Genie榜"},{"14","韩国M-net榜"},{"8","香港电台榜"},
        {"15","日本公信榜"},{"151","腾讯音乐人原创榜"},
    });

    private static final List<Board> KG = list("kg", new String[][]{
        {"8888","TOP500"},{"6666","飙升榜"},{"59703","蜂鸟流行音乐榜"},
        {"52144","抖音热歌榜"},{"52767","快手热歌榜"},{"24971","DJ热歌榜"},
        {"23784","网络红歌榜"},{"44412","说唱先锋榜"},{"31308","内地榜"},
        {"33160","电音榜"},{"31313","香港地区榜"},{"51341","民谣榜"},
        {"54848","台湾地区榜"},{"31310","欧美榜"},{"33162","ACG新歌榜"},
        {"31311","韩国榜"},{"31312","日本榜"},{"49225","80后热歌榜"},
        {"49223","90后热歌榜"},{"49224","00后热歌榜"},{"33165","粤语金曲榜"},
        {"33166","欧美金曲榜"},{"33163","影视金曲榜"},{"51340","伤感榜"},
        {"35811","会员专享榜"},{"37361","雷达榜"},{"21101","分享榜"},
        {"46910","综艺新歌榜"},{"30972","酷狗音乐人原创榜"},{"60170","闽南语榜"},
        {"65234","儿歌榜"},{"4681","美国BillBoard榜"},{"25028","Beatport电子舞曲榜"},
        {"4680","英国单曲榜"},{"38623","韩国Melon音乐榜"},{"42807","joox本地热歌榜"},
        {"36107","小语种热歌榜"},{"4673","日本公信榜"},{"46868","日本SPACE SHOWER榜"},
        {"42808","KKBOX风云榜"},{"60171","越南语榜"},{"60172","泰语榜"},
        {"59895","R&B榜"},{"59896","摇滚榜"},{"59897","爵士榜"},{"59898","乡村音乐榜"},
        {"59900","纯音乐榜"},{"59899","古典榜"},{"22603","5sing音乐榜"},
        {"21335","繁星音乐榜"},{"33161","古风新歌榜"},
    });

    private static final List<Board> TX = list("tx", new String[][]{
        {"4","流行指数榜"},{"26","热歌榜"},{"27","新歌榜"},{"62","飙升榜"},
        {"58","说唱榜"},{"57","喜力电音榜"},{"28","网络歌曲榜"},{"5","内地榜"},
        {"3","欧美榜"},{"59","香港地区榜"},{"16","韩国榜"},{"60","抖快榜"},
        {"29","影视金曲榜"},{"17","日本榜"},{"52","腾讯音乐人原创榜"},
        {"36","K歌金曲榜"},{"61","台湾地区榜"},{"63","DJ舞曲榜"},{"64","综艺新歌榜"},
        {"65","国风热歌榜"},{"67","听歌识曲榜"},{"72","动漫音乐榜"},{"73","游戏音乐榜"},
        {"75","有声榜"},{"131","校园音乐人排行榜"},
    });

    private static final List<Board> WY = list("wy", new String[][]{
        {"19723756","飙升榜"},{"3779629","新歌榜"},{"2884035","原创榜"},
        {"3778678","热歌榜"},{"991319590","说唱榜"},{"71384707","古典榜"},
        {"1978921795","电音榜"},{"5453912201","黑胶VIP爱听榜"},{"71385702","ACG榜"},
        {"745956260","韩语榜"},{"10520166","国电榜"},{"180106","UK排行榜周榜"},
        {"60198","美国Billboard榜"},{"3812895","Beatport全球电子舞曲榜"},
        {"21845217","KTV唛榜"},{"60131","日本Oricon榜"},{"2809513713","欧美热歌榜"},
        {"2809577409","欧美新歌榜"},{"27135204","法国 NRJ Vos Hits 周榜"},
        {"3001835560","ACG动画榜"},{"3001795926","ACG游戏榜"},
        {"3001890046","ACG VOCALOID榜"},{"3112516681","中国新乡村音乐排行榜"},
        {"5059644681","日语榜"},{"5059633707","摇滚榜"},{"5059642708","国风榜"},
        {"5338990334","潜力爆款榜"},{"5059661515","民谣榜"},{"6688069460","听歌识曲榜"},
        {"6723173524","网络热歌榜"},{"6732051320","俄语榜"},{"6732014811","越南语榜"},
        {"6886768100","中文DJ榜"},{"6939992364","俄罗斯top hit流行音乐榜"},
        {"7095271308","泰语榜"},{"7356827205","BEAT排行榜"},
        {"7325478166","编辑推荐榜VOL.44 天才女子摇滚乐队boygenius剖白卑微心迹"},
        {"7603212484","LOOK直播歌曲榜"},{"7775163417","赏音榜"},
        {"7785123708","黑胶VIP新歌榜"},{"7785066739","黑胶VIP热歌榜"},
        {"7785091694","黑胶VIP爱搜榜"},
    });

    private static final List<Board> MG = list("mg", new String[][]{
        {"27553319","新歌榜"},{"27186466","热歌榜"},{"27553408","原创榜"},
        {"75959118","音乐风向榜"},{"76557036","彩铃分贝榜"},{"76557745","会员臻爱榜"},
        // ★ 对齐 Q-music mg boardList 缺的 4 个榜单
        {"23189800","港台榜"},{"23189399","内地榜"},{"19190036","欧美榜"},{"83176390","国风金曲榜"},
    });
}
