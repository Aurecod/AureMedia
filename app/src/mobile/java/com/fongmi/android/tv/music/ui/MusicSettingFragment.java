package com.fongmi.android.tv.music.ui;

import android.app.AlertDialog;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.fongmi.android.tv.music.api.MusicApi;
import com.fongmi.android.tv.music.model.MusicSource;
import com.fongmi.android.tv.music.play.MusicPlayer;
import com.fongmi.android.tv.music.store.MusicSourceStore;
import com.fongmi.android.tv.utils.Notify;

/**
 * 设置 —— 对齐 am-4u2：.set-block 分组 + .set-row（.set-label + .set-hint）+ .seg 分段。
 * 区块：平台音源（开关）/ 播放（音质档位、播放模式）/ 关于。
 */
public class MusicSettingFragment extends Fragment {

    private static final String[] QUALITY = {"标准", "高清", "无损", "母带"};
    private static final String[] MODES = {"列表循环", "单曲循环", "随机播放"};

    /** 本地音源文件选择器（对标 am-4u2 的 #srcJsFile file input） */
    private final ActivityResultLauncher<String[]> filePicker =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(),
                    uri -> { if (uri != null) importLocalScript(uri); });

    private String editScript = "";
    private String editFrom = "";
    private EditText editName;
    private EditText editUrl;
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

    /** 音源区块：顶部「添加音源」，每行开关 + 音质；非内置音源可删除 */
    private void renderSources() {
        LinearLayout block = MusicViews.setBlock(getContext(), "平台音源");

        // 音源引擎说明（lx-music：音源决定播放与搜索，平台只切主页榜单）
        TextView tip = MusicViews.text(getContext(),
                "音源决定播放与搜索 · 平台只切主页榜单", 12, MusicTokens.LABEL3);
        block.addView(tip);

        TextView add = MusicViews.text(getContext(), "＋ 添加音源（在线地址 / 本地文件）", 14, MusicTokens.PINK);
        add.setTypeface(add.getTypeface(), android.graphics.Typeface.BOLD);
        add.setPadding(MusicTokens.dp(getContext(), 14), MusicTokens.dp(getContext(), 12),
                MusicTokens.dp(getContext(), 14), MusicTokens.dp(getContext(), 12));
        add.setBackground(MusicTokens.rounded(MusicTokens.FILL, MusicTokens.dp(getContext(), 999)));
        add.setOnClickListener(v -> showSourceEditor());
        block.addView(add, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        for (MusicSource s : MusicSourceStore.list(requireContext())) {
            TextView state = MusicViews.text(getContext(),
                    s.enabled ? "启用" : "停用", 13, s.enabled ? MusicTokens.PINK : MusicTokens.LABEL3);
            state.setTypeface(state.getTypeface(), android.graphics.Typeface.BOLD);

            // 右侧操作组：开关（+ 非内置可删除）
            LinearLayout ops = new LinearLayout(getContext());
            ops.setOrientation(LinearLayout.HORIZONTAL);
            ops.setGravity(android.view.Gravity.CENTER_VERTICAL);
            ops.setPadding(0, 0, 0, 0);
            TextView toggle = MusicViews.text(getContext(), "开关", 12, MusicTokens.LABEL2);
            toggle.setBackground(MusicTokens.rounded(MusicTokens.FILL, MusicTokens.dp(getContext(), 999)));
            toggle.setPadding(MusicTokens.dp(getContext(), 12), MusicTokens.dp(getContext(), 5),
                    MusicTokens.dp(getContext(), 12), MusicTokens.dp(getContext(), 5));
            final String id = s.id;
            toggle.setOnClickListener(v -> {
                MusicSourceStore.setEnabled(requireContext(), id, !s.enabled);
                render();
            });
            ops.addView(toggle);
            if (!s.builtin) {
                final MusicSource cur = s;
                TextView del = MusicViews.text(getContext(), "删除", 12, MusicTokens.LABEL2);
                del.setBackground(MusicTokens.rounded(MusicTokens.FILL, MusicTokens.dp(getContext(), 999)));
                del.setPadding(MusicTokens.dp(getContext(), 12), MusicTokens.dp(getContext(), 5),
                        MusicTokens.dp(getContext(), 12), MusicTokens.dp(getContext(), 5));
                del.setOnClickListener(v -> {
                    MusicSourceStore.remove(requireContext(), cur.id);
                    Notify.show("已删除音源：" + cur.name);
                    render();
                });
                ops.addView(del, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }

            String src = s.type == MusicSource.TYPE_LOCAL
                    ? "本地 · " + (s.fromFile.isEmpty() ? "已导入" : s.fromFile)
                    : "在线";
            LinearLayout row = MusicViews.setRow(getContext(), s.name,
                    state.getText().toString() + " · " + QUALITY[s.quality] + " · " + src, ops);
            block.addView(row);
            addDivider(block);
        }
        body.addView(block);
        addBlockGap();
    }

    /** 添加音源面板：名称 + 在线地址 + 本地文件导入 + 音质档位 */
    private void showSourceEditor() {
        LinearLayout box = new LinearLayout(requireContext());
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = MusicTokens.dp(requireContext(), 20);
        box.setPadding(pad, MusicTokens.dp(requireContext(), 16), pad, 0);

        box.addView(MusicViews.text(requireContext(),
                "音源决定播放与搜索（lx-music 架构）；主页平台只切榜单", 12, MusicTokens.LABEL3));

        editName = inputBox("音源名称（如 星河入梦）", box, 12);
        editUrl = inputBox("接口地址（在线源填 https://…）", box, 10);

        TextView pick = MusicViews.text(requireContext(), "从本地文件导入（.js / .json / .txt）", 13,
                MusicTokens.PINK);
        pick.setTypeface(pick.getTypeface(), android.graphics.Typeface.BOLD);
        pick.setPadding(MusicTokens.dp(requireContext(), 14), MusicTokens.dp(requireContext(), 12),
                MusicTokens.dp(requireContext(), 14), MusicTokens.dp(requireContext(), 12));
        pick.setBackground(MusicTokens.rounded(MusicTokens.FILL, MusicTokens.dp(requireContext(), 999)));
        pick.setOnClickListener(v -> filePicker.launch(new String[]{"*/*"}));
        box.addView(pick, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams qg = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qg.setMargins(0, MusicTokens.dp(requireContext(), 14), 0, 0);
        box.addView(MusicViews.setRow(requireContext(), "音质", "标准 / 高清 / 无损 / 母带",
                MusicViews.seg(requireContext(), MusicSource.QUALITY_NAMES, MusicSource.Q_HIGH, v -> { })), qg);

        new AlertDialog.Builder(requireContext())
                .setTitle("添加音源")
                .setView(box)
                .setPositiveButton("保存", (d, w) -> saveSource())
                .setNegativeButton("取消", null)
                .show();
    }

    /** 单个输入框（.field：圆角 10dp 灰底、单行） */
    private EditText inputBox(String hint, LinearLayout parent, int top) {
        EditText e = new EditText(requireContext());
        e.setHint(hint);
        e.setSingleLine(true);
        e.setBackground(MusicTokens.rounded(MusicTokens.FILL, MusicTokens.dp(requireContext(), 10)));
        int p = MusicTokens.dp(requireContext(), 12);
        e.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, MusicTokens.dp(requireContext(), top), 0, 0);
        e.setLayoutParams(lp);
        parent.addView(e);
        return e;
    }

    /** 保存音源 */
    private void saveSource() {
        String name = editName.getText().toString().trim();
        String url = editUrl.getText().toString().trim();
        String plat = MusicApi.currentPlatform(requireContext());
        if (!name.isEmpty()) {
            MusicSource s = MusicSource.custom("src_" + System.currentTimeMillis(), name,
                    url.isEmpty() ? "official" : url, MusicSource.Q_HIGH, true,
                    editScript.isEmpty() ? MusicSource.TYPE_URL : MusicSource.TYPE_LOCAL,
                    editScript, editFrom, plat);
            MusicSourceStore.add(requireContext(), s);
            Notify.show("已添加音源：" + name);
        }
        editScript = "";
        editFrom = "";
        render();
    }

    /** 本地文件导入：读文本正文，校验长度，名称默认取文件名（对标 am-4u2 FileReader 逻辑） */
    private void importLocalScript(Uri uri) {
        try {
            java.io.InputStream in = requireContext().getContentResolver().openInputStream(uri);
            java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
            byte[] tmp = new byte[8192];
            int n;
            while ((n = in.read(tmp)) > 0) {
                int room = (int) (400000L - buf.size());
                if (room <= 0) break;
                buf.write(tmp, 0, Math.min(n, room));
            }
            in.close();
            String script = buf.toString("UTF-8");
            if (script.length() < 50) {
                Notify.show("文件太短，不像音源脚本");
                return;
            }
            String fname = uri.getLastPathSegment();
            if (fname != null && fname.contains("/")) {
                fname = fname.substring(fname.lastIndexOf('/') + 1);
            }
            editScript = script;
            editFrom = fname == null ? "" : fname;
            if (editName != null && editName.getText().length() == 0) {
                editName.setText(editFrom.replaceFirst("\\.[^.]+$", ""));
            }
            Notify.show("已导入本地音源：" + editFrom);
        } catch (Exception e) {
            Notify.show("读取本地文件失败");
        }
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
