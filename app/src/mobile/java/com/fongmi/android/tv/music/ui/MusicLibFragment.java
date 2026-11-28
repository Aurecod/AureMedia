package com.fongmi.android.tv.music.ui;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.fongmi.android.tv.music.model.MusicSong;
import com.fongmi.android.tv.music.MusicPlayActivity;
import com.fongmi.android.tv.music.play.MusicPlayer;
import com.fongmi.android.tv.music.store.MusicLibStore;

import java.util.List;

/**
 * 资料库 —— 对齐 am-4u2：顶部 4 板块（收藏 / 最近播放 / 已下载 / 歌单收藏），
 * 每板块歌曲行 ♡/♥ 收藏切换，点击播放。
 */
public class MusicLibFragment extends Fragment {

    private ScrollView scrollView;
    private LinearLayout body;
    private int openPanel = 1; // 默认展开「最近播放」

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        scrollView = MusicViews.scrollWrap(getContext());
        body = MusicViews.body(getContext());
        scrollView.addView(body);
        render();
        return scrollView;
    }

    public void render() {
        body.removeAllViews();
        body.addView(section("收藏", "♥", "♡", MusicLibStore.fav(getContext())));
        body.addView(section("最近播放", "▶", "♫", MusicLibStore.recent(getContext())));
        body.addView(section("已下载", "⬇", "♫", MusicLibStore.dl(getContext())));
    }

    /** 一个资料库板块：.sec + 可点标题 + 歌曲行列表 */
    private View section(final String name, final String icon, final String emptyIcon,
                          final List<MusicSong> songs) {
        LinearLayout sec = MusicViews.sec(getContext());
        // 板块标题（图标 + 名称 + 数量）
        TextView title = MusicViews.text(getContext(), icon + "  " + name, 17, MusicTokens.LABEL);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
tlp.setMargins(0, 0, 0, MusicTokens.dp(getContext(), 6));
        title.setLayoutParams(tlp);
        sec.addView(title);

        if (songs.isEmpty()) {
            sec.addView(MusicViews.text(getContext(), emptyIcon + "  暂无" + name,
                    13, MusicTokens.LABEL3));
        } else {
            for (int i = 0; i < songs.size(); i++) {
                final int idx = i;
                final MusicSong s = songs.get(i);
                sec.addView(MusicViews.songRow(getContext(), i + 1, s, v -> {
                    if (!com.fongmi.android.tv.music.api.MusicApi.canPlay(s.platform)) {
                        com.fongmi.android.tv.utils.Notify.show("该平台暂不提供播放地址，请换平台");
                        return;
                    }
                    MusicPlayer.get().play(requireContext(), s, songs, idx);
                    startActivity(new Intent(getContext(), MusicPlayActivity.class));
                }));
                // 收藏切换按钮（行尾追加）
                View row = sec.getChildAt(sec.getChildCount() - 1);
                TextView heart = MusicViews.text(getContext(),
                        MusicLibStore.isFav(getContext(), s) ? "♥" : "♡", 16,
                        MusicLibStore.isFav(getContext(), s) ? MusicTokens.PINK : MusicTokens.LABEL3);
                LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
hlp.setMargins(MusicTokens.dp(getContext(), 4), 0, 0, 0);
                heart.setLayoutParams(hlp);
                heart.setOnClickListener(v -> {
                    MusicLibStore.toggleFav(requireContext(), s);
                    render();
                });
                if (row instanceof LinearLayout) ((LinearLayout) row).addView(heart);
            }
        }
        return sec;
    }

}
