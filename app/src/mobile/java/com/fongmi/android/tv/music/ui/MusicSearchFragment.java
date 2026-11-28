package com.fongmi.android.tv.music.ui;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.fongmi.android.tv.music.api.MusicApi;
import com.fongmi.android.tv.music.api.MusicNet;
import com.fongmi.android.tv.music.MusicPlayActivity;
import com.fongmi.android.tv.music.model.MusicSong;
import com.fongmi.android.tv.music.play.MusicPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * 搜索 —— 对齐 am-4u2：.search-field 输入框 + .chip-row 热词 + .search-tabs 分类
 * （单曲 / 歌手 / 专辑 / 歌单）+ 结果歌曲行
 */
public class MusicSearchFragment extends Fragment {

    private static final String[] TABS = {"单曲", "歌手", "专辑", "歌单"};

    private ScrollView scrollView;
    private LinearLayout body;
    private EditText field;
    private LinearLayout resultArea;
    private LinearLayout hotArea;
    private int typeIndex = 0;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        scrollView = MusicViews.scrollWrap(getContext());
        body = MusicViews.body(getContext());
        scrollView.addView(body);
        buildField();
        buildTabs();
        buildHotWords();
        return scrollView;
    }

    /** .search-field：圆角 10dp 输入框 + 搜索图标 */
    private void buildField() {
        LinearLayout box = new LinearLayout(getContext());
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(MusicTokens.rounded(MusicTokens.SURFACE2, MusicTokens.dp(getContext(), 10)));
        box.setPadding(MusicTokens.dp(getContext(), 12), MusicTokens.dp(getContext(), 10),
                MusicTokens.dp(getContext(), 12), MusicTokens.dp(getContext(), 10));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
blp.setMargins(0, 0, 0, MusicTokens.dp(getContext(), 12));
        box.setLayoutParams(blp);

        field = new EditText(getContext());
        field.setHint("搜索歌曲、歌手…");
        field.setTextSize(15);
        field.setTextColor(MusicTokens.LABEL);
        field.setHintTextColor(MusicTokens.LABEL3);
        field.setBackground(null);
        field.setMaxLines(1);
        field.setPadding(0, 0, 0, 0);
        field.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        field.setOnEditorActionListener((v, actionId, event) -> {
            doSearch(field.getText().toString().trim());
            return true;
        });
        box.addView(field);

        TextView btn = MusicViews.text(getContext(), "搜索", 14, MusicTokens.PINK);
        btn.setTypeface(btn.getTypeface(), Typeface.BOLD);
        btn.setOnClickListener(v -> doSearch(field.getText().toString().trim()));
        box.addView(btn);
        body.addView(box);
    }

    /** .search-tabs 分类 */
    private void buildTabs() {
        final LinearLayout[] tabsBox = new LinearLayout[1];
        tabsBox[0] = MusicViews.chipTabs(getContext(), TABS, 0, v -> {
            int hit = 0;
            for (int k = 0; k < tabsBox[0].getChildCount(); k++) {
                if (tabsBox[0].getChildAt(k) == v) { hit = k; break; }
            }
            typeIndex = hit;
            String kw = field.getText().toString().trim();
            if (!kw.isEmpty()) doSearch(kw);
        });
        body.addView(tabsBox[0]);
    }

    /** .chip-row 热词 */
    private void buildHotWords() {
        String[] words = {"消愁", "热歌", "成全", "多远都要在一起", "民谣", "摇滚", "演员", "董小姐"};
        hotArea = new LinearLayout(getContext());
        hotArea.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
hlp.setMargins(0, MusicTokens.dp(getContext(), 12), 0, MusicTokens.dp(getContext(), 12));
        hotArea.setLayoutParams(hlp);
        int gap = MusicTokens.dp(getContext(), 8);
        for (String w : words) {
            final String word = w;
            TextView c = MusicViews.text(getContext(), word, 13, MusicTokens.LABEL2);
            c.setPadding(MusicTokens.dp(getContext(), 12), MusicTokens.dp(getContext(), 6),
                    MusicTokens.dp(getContext(), 12), MusicTokens.dp(getContext(), 6));
            c.setBackground(MusicTokens.rounded(MusicTokens.FILL, MusicTokens.dp(getContext(), 999)));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
clp.setMargins(0, 0, gap, 0);
            c.setLayoutParams(clp);
            c.setOnClickListener(v -> {
                field.setText(word);
                doSearch(word);
            });
            hotArea.addView(c);
        }
        body.addView(hotArea);

        resultArea = new LinearLayout(getContext());
        resultArea.setOrientation(LinearLayout.VERTICAL);
        resultArea.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        body.addView(resultArea);
    }

    /** 执行搜索（分类随 .search-tabs） */
    private void doSearch(final String keyword) {
        if (keyword == null || keyword.isEmpty()) return;
        resultArea.removeAllViews();
        resultArea.addView(MusicViews.loading(getContext()));
        MusicNet.run(() -> {
            Object[] r = new Object[2];
            if (typeIndex == 0) {
                r[0] = MusicApi.search(requireContext(),
                        MusicApi.currentPlatform(requireContext()), keyword, 40);
            } else {
                r[0] = new ArrayList<MusicSong>();
            }
            return r;
        }, resultObj -> {
            final Object[] result = (Object[]) resultObj;
            if (!isAdded() || resultObj == null || result == null) return;
            resultArea.removeAllViews();
            @SuppressWarnings("unchecked")
            List<MusicSong> songs = (List<MusicSong>) result[0];
            if (songs.isEmpty()) {
                resultArea.addView(MusicViews.empty(getContext(),
                        typeIndex == 0 ? "没有匹配的歌曲" : "该分类暂不支持，请切到「单曲」"));
                return;
            }
            for (int i = 0; i < songs.size(); i++) {
                final int idx = i;
                final MusicSong s = songs.get(i);
                resultArea.addView(MusicViews.songRow(getContext(), i + 1, s, v -> {
                    if (!MusicApi.canPlay(s.platform)) {
                        com.fongmi.android.tv.utils.Notify.show("该平台暂不提供播放地址，请换平台");
                        return;
                    }
                    MusicPlayer.get().play(requireContext(), s, songs, idx);
                    startActivity(new Intent(getContext(), MusicPlayActivity.class));
                }));
            }
        });
    }
}
