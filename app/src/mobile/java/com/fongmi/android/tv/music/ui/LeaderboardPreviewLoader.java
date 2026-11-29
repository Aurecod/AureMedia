package com.fongmi.android.tv.music.ui;

import com.fongmi.android.tv.music.api.MusicPlatformApi;
import com.fongmi.android.tv.music.model.MusicInfo;

import java.util.List;

/**
 * ★ 排行榜预览加载 —— 对齐 CyShineMusic LeaderboardSdk.preview()。
 * 调榜单详情接口取前 3 首 + coverUrl + updateFrequency（从名称/描述推断），
 * 填充到 LeaderboardCatalog.Board 供发现页排行榜入口和排行榜卡片使用。
 */
public final class LeaderboardPreviewLoader {

    public interface Callback {
        void onResult(LeaderboardCatalog.Board board);
        void onError(String message);
    }

    private LeaderboardPreviewLoader() {}

    public static void load(String source, LeaderboardCatalog.Board board, int limit, Callback callback) {
        MusicPlatformApi.load(source, board.boardId, new MusicPlatformApi.Callback() {
            @Override
            public void onResult(List<MusicInfo> tracks, String name, String coverUrl, String creator) {
                String cover = coverUrl;
                // 网易等平台不返回榜单封面，从首曲封面兜底。
                if (cover == null || cover.isEmpty()) {
                    if (tracks != null && !tracks.isEmpty()) {
                        MusicInfo first = tracks.get(0);
                        if (first != null && first.meta != null) cover = first.meta.picUrl;
                    }
                }
                board.coverUrl = cover;
                board.updateFrequency = inferFrequency(board.name);
                board.previewTracks = tracks == null ? null
                    : tracks.size() > limit ? tracks.subList(0, limit) : tracks;
                callback.onResult(board);
            }

            @Override
            public void onError(String message) {
                callback.onError(message);
            }
        });
    }

    /** 对齐原版 _updateFrequency：名称/描述含 实时→实时更新、每周/周榜→每周更新、
     *  每月/月榜→每月更新，否则每日更新。 */
    static String inferFrequency(String name) {
        String n = name == null ? "" : name;
        if (n.contains("周")) return "每周更新";
        if (n.contains("月")) return "每月更新";
        if (n.contains("实时") || n.contains("日")) return "实时更新";
        return "每日更新";
    }
}
