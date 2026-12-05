package com.fongmi.android.tv.music.ui;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.PathInterpolator;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import com.fongmi.android.tv.music.model.MusicInfo;
import com.fongmi.android.tv.music.model.MusicSource;
import com.fongmi.android.tv.music.model.Quality;
import com.fongmi.android.tv.music.store.MusicSettings;

import java.util.ArrayList;
import java.util.List;

/**
 * ★ 歌曲选项底部弹窗 —— 对标栖弦 PlayerCoverActionsSheet
 * （lib/features/player/widgets/player_cover_actions_sheet.dart）。
 *
 * 对齐点：
 *  - showAppSheet heightFraction .66 / floating=false / neutralSurface → 贴边 + 顶部圆角
 *  - 标题「歌曲选项」居中 + 关闭按钮
 *  - 头部：歌名（2 行）+ 「歌手 · 来源」
 *  - 组 1：添加到歌单 / 下载歌曲 / 播放音质（右侧当前音质值）
 *  - 禁用时右侧显示原因 + block 图标（本地「仅在线歌曲」；无信息「暂无歌曲信息」；
 *    加载中「加载中」；无其他音质「暂无其他音质」）
 *  - 组 2：播放器外观 / 迷你歌词（开关）
 *  - footer：本地歌曲 / 加载中 说明
 */
public final class CoverActionsSheet {

    private CoverActionsSheet() {}

    public interface Callback {
        void onAddToPlaylist();

        void onDownload(Quality quality);

        void onQuality(Quality quality);

        void onAppearance();

        void onMiniLyrics(boolean enabled);
    }

    public static void show(Context ctx, MusicInfo music, boolean loading, Callback cb) {
        if (ctx == null || music == null) return;
        final Dialog dialog = new Dialog(ctx, android.R.style.Theme_Translucent_NoTitleBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = build(ctx, music, loading, cb, dialog);
        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(android.graphics.Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dialog.setOnShowListener(d -> {
            root.setTranslationY(dp(ctx, 28));
            root.setAlpha(0f);
            root.animate().translationY(0f).alpha(1f)
                .setDuration(300)
                .setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f))
                .start();
        });
        dialog.show();
    }

    private static LinearLayout build(Context ctx, MusicInfo music, boolean loading,
                                      Callback cb, Dialog dialog) {
        boolean local = music.source == null || music.source == MusicSource.ALL;
        MusicSettings settings = MusicSettings.get(ctx);

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(MusicTokens.SURFACE_CONTAINER);
        bg.setCornerRadii(new float[]{
            dp(ctx, 28), dp(ctx, 28), dp(ctx, 28), dp(ctx, 28), 0, 0, 0, 0});
        root.setBackground(bg);
        root.setPadding(0, 0, 0, dp(ctx, 12));

        root.addView(handleRow(ctx));

        // 标题栏：关闭 + 居中「歌曲选项」
        LinearLayout titleBar = new LinearLayout(ctx);
        titleBar.setGravity(Gravity.CENTER);
        titleBar.setPadding(dp(ctx, 20), dp(ctx, 6), dp(ctx, 12), dp(ctx, 6));
        TextView title = new TextView(ctx);
        title.setText("歌曲选项");
        title.setTextSize(20);
        title.setTextColor(MusicTokens.ON_SURFACE);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleBar.addView(title, new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView close = new ImageView(ctx);
        close.setImageResource(com.fongmi.android.tv.R.drawable.ic_audio_close);
        close.setColorFilter(MusicTokens.ON_SURFACE);
        close.setOnClickListener(v -> dialog.dismiss());
        titleBar.addView(close, new LinearLayout.LayoutParams(dp(ctx, 40), dp(ctx, 40)));
        root.addView(titleBar);

        // 头部信息：歌名（2 行）+ 歌手 · 来源
        LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(dp(ctx, 20), dp(ctx, 4), dp(ctx, 20), dp(ctx, 14));
        TextView name = new TextView(ctx);
        name.setText(music.name == null || music.name.trim().isEmpty() ? "未知歌曲" : music.name);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setTextSize(16);
        name.setTextColor(MusicTokens.ON_SURFACE);
        name.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        head.addView(name, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        String sourceLabel = local ? "本地"
            : (music.source == null ? "未知来源" : music.source.getLabel());
        TextView sub = new TextView(ctx);
        String singer = music.singer == null || music.singer.trim().isEmpty()
            ? "未知歌手" : music.singer.trim();
        sub.setText(singer + " · " + sourceLabel);
        sub.setMaxLines(1);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        sub.setTextSize(13);
        sub.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        sub.setPadding(0, dp(ctx, 4), 0, 0);
        head.addView(sub, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(head);

        // 组 1
        LinearLayout group1 = new LinearLayout(ctx);
        group1.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g1bg = new GradientDrawable();
        g1bg.setColor(MusicTokens.SURFACE_HIGH);
        g1bg.setCornerRadius(dp(ctx, 18));
        group1.setBackground(g1bg);
        group1.setPadding(dp(ctx, 14), 0, dp(ctx, 14), 0);

        String missingReason = local ? "仅在线歌曲" : "暂无歌曲信息";
        boolean canAdd = !local && music.meta != null;
        boolean canDownload = canAdd;
        group1.addView(actionRow(ctx, "添加到歌单", canAdd, missingReason, null,
            () -> { dialog.dismiss(); if (cb != null) cb.onAddToPlaylist(); }));

        // ★ 下载前先选音质（对齐栖弦 showQualityPickerSheet(asSheet)）
        final List<Quality> dlQualities = availableQualities(music);
        group1.addView(actionRow(ctx, "下载歌曲", canDownload, missingReason, null,
            () -> {
                dialog.dismiss();
                String dlSub = music.name
                    + " · " + (music.singer == null || music.singer.isEmpty() ? "未知歌手" : music.singer);
                showQualitySheet(ctx, "下载音质", dlSub, dlQualities, -1,
                    "轻点音质即可加入下载队列。", q -> {
                        if (cb != null) cb.onDownload(q);
                    });
            }));

        // 播放音质：右侧当前值；禁用原因「加载中」/「暂无其他音质」
        String currentQuality = qualityLabel(music);
        List<Quality> available = availableQualities(music);
        boolean canSwitch = !local && music.meta != null && !loading && available.size() > 1;
        String qualityDisabled = (local || music.meta == null) ? missingReason
            : loading ? "加载中" : "暂无其他音质";
        group1.addView(actionRow(ctx, "播放音质", canSwitch, qualityDisabled,
            currentQuality, () -> {
                dialog.dismiss();
                showQualityPicker(ctx, available, currentQuality, q -> {
                    if (cb != null) cb.onQuality(q);
                });
            }));
        root.addView(group1, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 组 2：播放器外观 / 迷你歌词
        LinearLayout group2 = new LinearLayout(ctx);
        group2.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g2bg = new GradientDrawable();
        g2bg.setColor(MusicTokens.SURFACE_HIGH);
        g2bg.setCornerRadius(dp(ctx, 18));
        group2.setBackground(g2bg);
        group2.setPadding(dp(ctx, 14), 0, dp(ctx, 14), 0);
        group2.addView(actionRow(ctx, "播放器外观", true, null, null,
            () -> { dialog.dismiss(); if (cb != null) cb.onAppearance(); }));
        Switch sw = new Switch(ctx);
        sw.setChecked(settings.miniLyrics());
        sw.setOnCheckedChangeListener((CompoundButton b, boolean checked) -> {
            if (cb != null) cb.onMiniLyrics(checked);
        });
        LinearLayout miniRow = new LinearLayout(ctx);
        miniRow.setOrientation(LinearLayout.HORIZONTAL);
        miniRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView mt = new TextView(ctx);
        mt.setText("迷你歌词");
        mt.setTextSize(15);
        mt.setTextColor(MusicTokens.ON_SURFACE);
        miniRow.addView(mt, new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        miniRow.addView(sw, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // ★ 整行可点切换（原来只有小开关能点，用户反馈"开关显示要修"）
        miniRow.setOnClickListener(v -> {
            boolean next = !sw.isChecked();
            sw.setChecked(next);
            if (cb != null) cb.onMiniLyrics(next);
        });
        miniRow.setPadding(dp(ctx, 4), dp(ctx, 14), dp(ctx, 4), dp(ctx, 14));
        group2.addView(miniRow, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(group2, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // footer
        String footer = local
            ? "本地歌曲暂不支持添加到歌单、下载或切换音质。"
            : loading
            ? "正在加载歌曲，暂时无法切换音质。"
            : "在封面页显示三行歌词。";
        TextView ft = new TextView(ctx);
        ft.setText(footer);
        ft.setTextSize(12);
        ft.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        ft.setPadding(dp(ctx, 20), dp(ctx, 14), dp(ctx, 20), dp(ctx, 6));
        root.addView(ft, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // ★ 用真实 WindowInsets 避让导航栏（硬编码易重复留白）
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int bottom = insets.getSystemWindowInsetBottom();
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(),
                dp(ctx, 12) + bottom);
            return insets;
        });
        root.requestApplyInsets();
        return root;
    }

    private static LinearLayout handleRow(Context ctx) {
        LinearLayout row = new LinearLayout(ctx);
        row.setGravity(Gravity.CENTER);
        row.setPadding(0, dp(ctx, 10), 0, dp(ctx, 4));
        View h = new View(ctx);
        GradientDrawable hbg = new GradientDrawable();
        hbg.setColor(MusicTokens.OUTLINE);
        hbg.setCornerRadius(dp(ctx, 999));
        h.setBackground(hbg);
        row.addView(h, new LinearLayout.LayoutParams(dp(ctx, 32), dp(ctx, 4)));
        return row;
    }

    /** 行：左标题 + 右侧（值 / 禁用原因 + block 图标 / chevron）。 */
    private static View actionRow(Context ctx, String title, boolean enabled,
                                  String disabledReason, String value, Runnable onTap) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int padV = dp(ctx, 16);
        row.setPadding(dp(ctx, 4), padV, dp(ctx, 4), padV);

        TextView t = new TextView(ctx);
        t.setText(title);
        t.setTextSize(15);
        t.setTextColor(enabled ? MusicTokens.ON_SURFACE
            : MusicTokens.withAlpha(MusicTokens.ON_SURFACE, 0.38f));
        row.addView(t, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (enabled) {
            if (value != null && !value.isEmpty()) {
                TextView v = new TextView(ctx);
                v.setText(value);
                v.setMaxLines(1);
                v.setEllipsize(android.text.TextUtils.TruncateAt.END);
                v.setTextSize(13);
                v.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
                row.addView(v, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            ImageView chevron = new ImageView(ctx);
            chevron.setImageResource(com.fongmi.android.tv.R.drawable.ic_audio_next);
            chevron.setColorFilter(MusicTokens.ON_SURFACE_VARIANT);
            row.addView(chevron, new LinearLayout.LayoutParams(dp(ctx, 18), dp(ctx, 18)));
        } else {
            TextView r = new TextView(ctx);
            r.setText(disabledReason == null ? "" : disabledReason);
            r.setMaxLines(1);
            r.setEllipsize(android.text.TextUtils.TruncateAt.END);
            r.setTextSize(12);
            r.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            row.addView(r, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            ImageView block = new ImageView(ctx);
            block.setImageResource(com.fongmi.android.tv.R.drawable.ic_audio_close);
            block.setColorFilter(MusicTokens.withAlpha(MusicTokens.ON_SURFACE, 0.38f));
            row.addView(block, new LinearLayout.LayoutParams(dp(ctx, 16), dp(ctx, 16)));
        }
        if (enabled && onTap != null) row.setOnClickListener(v -> onTap.run());
        return row;
    }

    /** 音质选择弹窗（栖弦 showPlaybackQualitySheet：列出可用音质 + footer）。 */
    /** ★ 通用音质选择底部 Sheet（对齐栖弦 showAppSheet 样式）：标题居中 + 副题 +
     *   档位列表（selected 高亮）+ footer，点档位立即回调并关闭。 */
    private static void showQualitySheet(Context ctx, String title, String subtitle,
                                         List<Quality> qualities, int selected,
                                         String footer,
                                         java.util.function.Consumer<Quality> onPick) {
        if (qualities == null || qualities.isEmpty()) return;
        final Dialog dialog = new Dialog(ctx, android.R.style.Theme_Translucent_NoTitleBar);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(MusicTokens.SURFACE_CONTAINER);
        bg.setCornerRadii(new float[]{
            dp(ctx, 28), dp(ctx, 28), dp(ctx, 28), dp(ctx, 28), 0, 0, 0, 0});
        root.setBackground(bg);
        root.setPadding(0, 0, 0, dp(ctx, 12));

        root.addView(handleRow(ctx));

        // 标题栏：关闭 + 居中标题
        LinearLayout titleBar = new LinearLayout(ctx);
        titleBar.setGravity(Gravity.CENTER);
        titleBar.setPadding(dp(ctx, 20), dp(ctx, 6), dp(ctx, 12), dp(ctx, 6));
        TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextSize(20);
        tv.setTextColor(MusicTokens.ON_SURFACE);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleBar.addView(tv, new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ImageView close = new ImageView(ctx);
        close.setImageResource(com.fongmi.android.tv.R.drawable.ic_audio_close);
        close.setColorFilter(MusicTokens.ON_SURFACE);
        close.setOnClickListener(v -> dialog.dismiss());
        titleBar.addView(close, new LinearLayout.LayoutParams(dp(ctx, 40), dp(ctx, 40)));
        root.addView(titleBar);

        // 副题（歌名 · 歌手）
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = new TextView(ctx);
            sub.setText(subtitle);
            sub.setMaxLines(1);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            sub.setTextSize(13);
            sub.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            sub.setPadding(dp(ctx, 20), dp(ctx, 2), dp(ctx, 20), dp(ctx, 12));
            root.addView(sub, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        // 档位列表
        for (int i = 0; i < qualities.size(); i++) {
            final Quality q = qualities.get(i);
            final boolean sel = i == selected;
            LinearLayout item = new LinearLayout(ctx);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(ctx, 20), dp(ctx, 15), dp(ctx, 20), dp(ctx, 15));
            TextView lt = new TextView(ctx);
            lt.setText(qualityLabel(q));
            lt.setTextSize(15);
            lt.setTextColor(sel ? MusicTokens.PRIMARY : MusicTokens.ON_SURFACE);
            lt.setTypeface(sel
                ? Typeface.create("sans-serif-medium", Typeface.BOLD)
                : Typeface.create("sans-serif", Typeface.NORMAL));
            item.addView(lt, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (sel) {
                TextView mark = new TextView(ctx);
                mark.setText("✓");
                mark.setTextSize(15);
                mark.setTextColor(MusicTokens.PRIMARY);
                item.addView(mark, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            item.setOnClickListener(v -> {
                onPick.accept(q);
                dialog.dismiss();
            });
            root.addView(item, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        // footer
        if (footer != null && !footer.isEmpty()) {
            TextView ft = new TextView(ctx);
            ft.setText(footer);
            ft.setTextSize(12);
            ft.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            ft.setPadding(dp(ctx, 20), dp(ctx, 14), dp(ctx, 20), dp(ctx, 6));
            root.addView(ft, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        dialog.setContentView(root);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(android.graphics.Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dialog.setOnShowListener(d -> {
            root.setTranslationY(dp(ctx, 28));
            root.setAlpha(0f);
            root.animate().translationY(0f).alpha(1f)
                .setDuration(300)
                .setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f))
                .start();
        });
        dialog.show();
    }

    private static void showQualityPicker(Context ctx, List<Quality> available,
                                          String current, java.util.function.Consumer<Quality> onPick) {
        if (available == null || available.isEmpty()) return;
        List<Quality> list = new ArrayList<>(available);
        int checked = -1;
        for (int i = 0; i < list.size(); i++) {
            if (checked < 0 && qualityLabel(list.get(i)).equalsIgnoreCase(current)) checked = i;
        }
        showQualitySheet(ctx, "播放音质", null, list, checked,
            "切换后保留当前播放进度。", onPick);
    }

    private static String qualityLabel(MusicInfo music) {
        try {
            if (music.meta != null) {
                Quality q = com.fongmi.android.tv.music.play.MusicPlayback
                    .qualityOverride(music.id);
                if (q == null) q = music.meta.bestQuality();
                if (q != null) return qualityLabel(q);
            }
        } catch (Throwable ignored) { }
        return "";
    }

    private static List<Quality> availableQualities(MusicInfo music) {
        List<Quality> out = new ArrayList<>();
        try {
            if (music.meta != null && music.meta.qualitys != null) {
                for (com.fongmi.android.tv.music.model.QualityOption o : music.meta.qualitys) {
                    if (o != null && o.type != null && !out.contains(o.type)) out.add(o.type);
                }
            }
        } catch (Throwable ignored) { }
        if (out.isEmpty()) {
            // ★ 搜索结果常不带 qualitys：回退到「在线播放音质」可选项，
            //   否则「播放音质」永远灰着（用户反馈无法切换）
            out.add(Quality.HIRES);
            out.add(Quality.FLAC);
            out.add(Quality.K320);
            out.add(Quality.K128);
        }
        return out;
    }

    private static String qualityLabel(Quality q) {
        if (q == null) return "";
        switch (q) {
            case MASTER: return "母带";
            case ATMOS_PLUS: return "全景声 Plus";
            case ATMOS: return "全景声";
            case HIRES: return "Hi-Res";
            case FLAC24BIT: return "24bit 无损";
            case FLAC: return "无损 FLAC";
            case WAV: return "WAV";
            case APE: return "APE";
            case K320: return "320K";
            case K192: return "192K";
            case K128: return "128K";
            default: return q.getCode();
        }
    }


    private static int dp(Context ctx, float value) {
        return (int) android.util.TypedValue.applyDimension(
            android.util.TypedValue.COMPLEX_UNIT_DIP, value,
            ctx.getResources().getDisplayMetrics());
    }
}