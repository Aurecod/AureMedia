package com.fongmi.android.tv.music.ui;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.fongmi.android.tv.music.api.MusicApi;
import com.fongmi.android.tv.music.api.MusicNet;
import com.fongmi.android.tv.music.MusicPlayActivity;
import com.fongmi.android.tv.music.MusicPlaylistDetailActivity;
import com.fongmi.android.tv.music.model.MusicPlaylist;
import com.fongmi.android.tv.music.model.MusicSong;
import com.fongmi.android.tv.music.play.MusicPlayer;

import java.util.List;

/**
 * 音乐主页 —— 对齐 am-4u2 主页板块顺序：
 * 顶部双卡 .top-duo（猜你喜欢 + 听歌雷达）→ 为你推荐 .h-row（横滑 .hot-card）
 * → 频道 .ch-tabs + .rank-card 方块 → 精品榜单 .rank-grid
 */
public class MusicHomeFragment extends Fragment {

    private ScrollView scrollView;
    private LinearLayout body;
    private String[] cats = new String[]{"热门"};
    private int catIndex = 0;
    /** 频道切换防抖：并发取数会堆积请求导致卡顿 */
    private boolean loading;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        scrollView = MusicViews.scrollWrap(getContext());
        body = MusicViews.body(getContext());
        scrollView.addView(body);
        load();
        return scrollView;
    }

    /** 平台切换后整体刷新 */
    public void reload() {
        load();
    }

    /** 取数 → 主线程整页渲染（一次往返，避免分块抖动） */
    private void load() {
        if (loading) return;
        loading = true;
        final String plat = MusicApi.currentPlatform(requireContext());
        final int ci = catIndex;
        MusicNet.run(() -> {
            Object[] r = new Object[4];
            r[0] = MusicApi.recommend(requireContext(), plat, 4);
            r[1] = MusicApi.hotSongs(requireContext(), plat);
            r[2] = MusicApi.channels(requireContext(), plat, cats[ci], 12);
            r[3] = MusicApi.ranks(requireContext(), plat);
            return r;
        }, resultObj -> {
            loading = false;   // 必须最早重置：下方多处 return，漏了就永久卡住
            final Object[] result = (Object[]) resultObj;
            if (!isAdded() || resultObj == null || result == null) return;
            cats = MusicApi.channelCats(plat);
            if (catIndex >= cats.length) catIndex = 0;
            body.removeAllViews();
            @SuppressWarnings("unchecked")
            List<MusicPlaylist> guess = (List<MusicPlaylist>) result[0];
            @SuppressWarnings("unchecked")
            List<MusicSong> hot = (List<MusicSong>) result[1];
            @SuppressWarnings("unchecked")
            List<MusicPlaylist> channels = (List<MusicPlaylist>) result[2];
            @SuppressWarnings("unchecked")
            List<MusicPlaylist> ranks = (List<MusicPlaylist>) result[3];
            if (!guess.isEmpty()) addTopDuo(guess);
            if (!hot.isEmpty()) addRecSection(hot);
            addChannelSection(channels);
            addRankSection(ranks);
            if (body.getChildCount() == 0) {
                body.addView(MusicViews.empty(getContext(), "该平台暂无数据，请切换平台"));
            }
        });
    }

    // ==================== 顶部双卡 ====================

    /** .top-duo：猜你喜欢 + 听歌雷达 */
    private void addTopDuo(List<MusicPlaylist> guess) {
        if (guess.size() < 2) return;
        LinearLayout duo = MusicViews.topDuo(getContext());
        duo.addView(MusicViews.duoCard(getContext(), "猜你喜欢", guess.get(0), v -> openPlaylist(guess.get(0))));
        duo.addView(MusicViews.duoCard(getContext(), "听歌雷达", guess.get(1), v -> openPlaylist(guess.get(1))));
        body.addView(duo);
    }

    // ==================== 为你推荐 ====================

    /** .sec 为你推荐：.sec-head（标题 + 换一批）+ .h-row 横滑歌曲 */
    private void addRecSection(final List<MusicSong> songs) {
        LinearLayout sec = MusicViews.sec(getContext());
        sec.addView(MusicViews.secHead(getContext(), "为你推荐", "换一批", v -> reload()));
        android.widget.HorizontalScrollView hs = MusicViews.hRow(getContext());
        LinearLayout row = MusicViews.hRowItems(getContext());
        hs.addView(row);
        int gap = MusicTokens.dp(getContext(), 14);
        for (int i = 0; i < songs.size(); i++) {
            final int idx = i;
            final MusicSong s = songs.get(i);
            LinearLayout card = MusicViews.hotCard(getContext(), s, v -> playSong(s, songs, idx));
            ((LinearLayout.LayoutParams) card.getLayoutParams()).setMarginEnd(gap);
            row.addView(card);
        }
        sec.addView(hs);
        body.addView(sec);
    }

    // ==================== 频道 ====================

    /** .sec 频道：.sec-head 右侧 .ch-tabs，下方 .rank-card 方块网格 */
    private void addChannelSection(List<MusicPlaylist> channels) {
        LinearLayout sec = MusicViews.sec(getContext());

        LinearLayout head = new LinearLayout(getContext());
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        head.setPadding(0, 0, 0, MusicTokens.dp(getContext(), 12));

        TextView title = MusicViews.bold(getContext(), "频道", MusicTokens.SEC_TITLE_SP, MusicTokens.LABEL);
        title.setMaxLines(1);
        title.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(title);

        final LinearLayout[] tabsBox = new LinearLayout[1];
        tabsBox[0] = MusicViews.chipTabs(getContext(), cats, catIndex, v -> {
            int hit = 0;
            for (int k = 0; k < tabsBox[0].getChildCount(); k++) {
                if (tabsBox[0].getChildAt(k) == v) { hit = k; break; }
            }
            catIndex = hit;
            load();
        });
        final LinearLayout tabs = tabsBox[0];
        // 频道 chips 可能超出屏宽 → 包横向滚动容器（消掉右侧露出的灰条）
        android.widget.HorizontalScrollView tabScroll =
                new android.widget.HorizontalScrollView(getContext());
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabScroll.setClipToPadding(false);
        tabScroll.setOverScrollMode(android.view.View.OVER_SCROLL_NEVER);
        tabScroll.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMargins(MusicTokens.dp(getContext(), 8), 0, 0, 0);
        tabScroll.setLayoutParams(tlp);
        tabScroll.addView(tabs, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        head.addView(tabScroll);
        sec.addView(head);

        if (channels.isEmpty()) {
            sec.addView(MusicViews.empty(getContext(), "该频道暂无歌单"));
        } else {
            fillGrid(sec, channels);
        }
        body.addView(sec);
    }

    // ==================== 精品榜单 ====================

    /** .sec 精品榜单：.rank-grid 方块（与频道同款） */
    private void addRankSection(List<MusicPlaylist> ranks) {
        if (ranks.isEmpty()) return;
        LinearLayout sec = MusicViews.sec(getContext());
        sec.addView(MusicViews.secHead(getContext(), "精品榜单", "换一批", v -> reload()));
        fillGrid(sec, ranks);
        body.addView(sec);
    }

    /** 3 列方块网格（.ch-grid / .rank-grid：3 列、gap 12px 10px） */
    private void fillGrid(LinearLayout sec, List<MusicPlaylist> list) {
        int gapH = MusicTokens.dp(getContext(), 10);
        for (int i = 0; i < list.size(); i += 3) {
            LinearLayout row = MusicViews.gridRow(getContext());
            for (int k = 0; k < 3 && i < list.size(); k++, i++) {
                final MusicPlaylist q = list.get(i);
                LinearLayout card = MusicViews.rankCard(getContext(), q, v -> openPlaylist(q));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (k > 0) clp.setMarginStart(gapH);
                card.setLayoutParams(clp);
                row.addView(card);
            }
            sec.addView(row);
        }
    }

    // ==================== 交互 ====================

    /** 歌单卡点击 → 歌单详情页（歌单头 + 全部歌曲） */
    private void openPlaylist(MusicPlaylist p) {
        if (p == null || p.id == null || p.id.isEmpty()) return;
        MusicPlaylistDetailActivity.start(requireContext(), p);
    }

    /** 歌曲播放（整表加入队列，可上下首） */
    private void playSong(MusicSong s, List<MusicSong> queue, int index) {
        if (!MusicApi.canPlay(s.platform)) {
            com.fongmi.android.tv.utils.Notify.show("该平台暂不提供播放地址，请换平台");
            return;
        }
        MusicPlayer.get().play(requireContext(), s, queue, index);
        startActivity(new Intent(getContext(), MusicPlayActivity.class));
    }
}
