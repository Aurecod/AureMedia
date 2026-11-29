package com.fongmi.android.tv.music.ui;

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

import com.fongmi.android.tv.music.api.MusicApi;
import com.fongmi.android.tv.music.model.MusicSource;
import com.fongmi.android.tv.music.play.MusicPlayer;
import com.fongmi.android.tv.music.store.MusicSourceStore;

/**
 * 设置 —— 对齐 am-4u2：.set-block 分组 + .set-row（.set-label + .set-hint）+ .seg 分段。
 * 区块：平台音源（开关）/ 播放（音质档位、播放模式）/ 关于。
 */
public class MusicSettingFragment extends Fragment {

    private static final String[] QUALITY = {"标准", "高清", "无损", "母带"};
    private static final String[] MODES = {"列表循环", "单曲循环", "随机播放"};

    private ScrollView scrollView;
    private LinearLayout body;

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
        renderSources();
        renderPlayback();
        renderExtra();
        renderAbout();
    }

    /** 音源区块：每平台一行（启用开关 + 音质档位） */
    private void renderSources() {
        LinearLayout block = MusicViews.setBlock(getContext(), "平台音源");
        for (MusicSource s : MusicSourceStore.list(requireContext())) {
            TextView state = MusicViews.text(getContext(),
                    s.enabled ? "启用" : "停用", 13, s.enabled ? MusicTokens.PINK : MusicTokens.LABEL3);
            state.setTypeface(state.getTypeface(), android.graphics.Typeface.BOLD);
            TextView toggle = MusicViews.text(getContext(), "开关", 12, MusicTokens.LABEL2);
            toggle.setBackground(MusicTokens.rounded(MusicTokens.FILL, MusicTokens.dp(getContext(), 999)));
            toggle.setPadding(MusicTokens.dp(getContext(), 12), MusicTokens.dp(getContext(), 5),
                    MusicTokens.dp(getContext(), 12), MusicTokens.dp(getContext(), 5));
            toggle.setOnClickListener(v -> {
                MusicSourceStore.setEnabled(requireContext(), s.id, !s.enabled);
                render();
            });
            LinearLayout row = MusicViews.setRow(getContext(), s.name,
                    state.getText().toString() + " · " + QUALITY[s.quality], toggle);
            block.addView(row);
            addDivider(block);
        }
        body.addView(block);
        addBlockGap();
    }

    /** 播放区块：音质 + 播放模式 */
    private void renderPlayback() {
        String plat = MusicApi.currentPlatform(requireContext());
        LinearLayout block = MusicViews.setBlock(getContext(), "播放");

        int q = MusicSourceStore.qualityOf(requireContext(), plat);
        block.addView(MusicViews.setRow(getContext(), "音质", MusicApi.name(plat) + " · 当前 " + QUALITY[q],
                MusicViews.seg(getContext(), QUALITY, q, v -> {
                    int i = 0;
                    LinearLayout parent = (LinearLayout) v.getParent();
                    for (int k = 0; k < parent.getChildCount(); k++) {
                        if (parent.getChildAt(k) == v) { i = k; break; }
                    }
                    MusicSourceStore.setQuality(requireContext(), plat, Math.min(3, Math.max(0, i)));
                    render();
                })));
        addDivider(block);
        block.addView(MusicViews.setRow(getContext(), "播放模式", "列表循环 / 单曲循环 / 随机播放",
                MusicViews.seg(getContext(), MODES, MusicPlayer.get().mode(), v -> {
                    int i = 0;
                    LinearLayout parent = (LinearLayout) v.getParent();
                    for (int k = 0; k < parent.getChildCount(); k++) {
                        if (parent.getChildAt(k) == v) { i = k; break; }
                    }
                    MusicPlayer.get().setMode(i);
                    render();
                })));
        body.addView(block);
        addBlockGap();
    }

    /** 播放偏好区块（歌词翻译 / 播放页样式 / 进度条 / 封面模糊 / 自动播放 / 首页全屏） */
    private void renderExtra() {
        LinearLayout block = MusicViews.setBlock(getContext(), "播放偏好");

        block.addView(MusicViews.setRow(getContext(), "歌词翻译", "关闭 / 开启",
                MusicViews.seg(getContext(), new String[]{"关闭", "开启"},
                        MusicSourceStore.getBool(getContext(), MusicSourceStore.K_LYRIC_TRANS, false) ? 1 : 0,
                        v -> {
                            MusicSourceStore.setBool(getContext(), MusicSourceStore.K_LYRIC_TRANS, segAt(v) == 1);
                            render();
                        })));

        String style = MusicSourceStore.playStyle(getContext());
        block.addView(MusicViews.setRow(getContext(), "播放页样式", "暗色 / 浅色",
                MusicViews.seg(getContext(), new String[]{"暗色", "浅色"}, "dark".equals(style) ? 0 : 1,
                        v -> {
                            MusicSourceStore.setStr(getContext(), MusicSourceStore.K_PLAY_STYLE,
                                    segAt(v) == 0 ? "dark" : "light");
                            render();
                        })));

        String prog = MusicSourceStore.progStyle(getContext());
        block.addView(MusicViews.setRow(getContext(), "进度条样式", "线性 / 圆点",
                MusicViews.seg(getContext(), new String[]{"线性", "圆点"}, "line".equals(prog) ? 0 : 1,
                        v -> {
                            MusicSourceStore.setStr(getContext(), MusicSourceStore.K_PROG_STYLE,
                                    segAt(v) == 0 ? "line" : "dot");
                            render();
                        })));

        block.addView(MusicViews.setRow(getContext(), "封面模糊背景", "关闭 / 开启",
                MusicViews.seg(getContext(), new String[]{"关闭", "开启"},
                        MusicSourceStore.getBool(getContext(), MusicSourceStore.K_BLUR_COVER, true) ? 1 : 0,
                        v -> {
                            MusicSourceStore.setBool(getContext(), MusicSourceStore.K_BLUR_COVER, segAt(v) == 1);
                            render();
                        })));

        block.addView(MusicViews.setRow(getContext(), "自动播放", "关闭 / 开启",
                MusicViews.seg(getContext(), new String[]{"关闭", "开启"},
                        MusicSourceStore.getBool(getContext(), MusicSourceStore.K_AUTO_PLAY, true) ? 1 : 0,
                        v -> {
                            MusicSourceStore.setBool(getContext(), MusicSourceStore.K_AUTO_PLAY, segAt(v) == 1);
                            render();
                        })));

        block.addView(MusicViews.setRow(getContext(), "首页全屏", "关闭 / 开启",
                MusicViews.seg(getContext(), new String[]{"关闭", "开启"},
                        MusicSourceStore.getBool(getContext(), MusicSourceStore.K_HOME_FULLSCREEN, false) ? 1 : 0,
                        v -> {
                            MusicSourceStore.setBool(getContext(), MusicSourceStore.K_HOME_FULLSCREEN, segAt(v) == 1);
                            render();
                        })));

        body.addView(block);
        addBlockGap();
    }

    /** 取 seg 被点项在父容器中的 index */
    private int segAt(View v) {
        if (!(v.getParent() instanceof LinearLayout)) return 0;
        LinearLayout p = (LinearLayout) v.getParent();
        for (int k = 0; k < p.getChildCount(); k++) {
            if (p.getChildAt(k) == v) return k;
        }
        return 0;
    }

    /** 关于区块 */
    private void renderAbout() {
        LinearLayout block = MusicViews.setBlock(getContext(), "关于");
        block.addView(MusicViews.setRow(getContext(), "当前平台", "点击切换", null));
        block.getChildAt(0).setOnClickListener(v -> {
            MusicApi.setCurrentPlatform(requireContext(),
                    MusicApi.currentPlatform(requireContext()).equals(MusicApi.NETEASE)
                            ? MusicApi.QQ : MusicApi.NETEASE);
            render();
        });
        body.addView(block);
    }

    private void addDivider(LinearLayout block) {
        View line = new View(getContext());
        line.setBackgroundColor(MusicTokens.SEPARATOR);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, MusicTokens.dp(getContext(), 1));
lp.setMargins(MusicTokens.dp(getContext(), 14), 0, 0, 0);
        line.setLayoutParams(lp);
        block.addView(line);
    }

    private void addBlockGap() {
        View gap = new View(getContext());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, MusicTokens.dp(getContext(), 16));
        gap.setLayoutParams(lp);
        body.addView(gap);
    }
}
