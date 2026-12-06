package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.util.List;
import java.util.function.Consumer;

import com.fongmi.android.tv.music.store.MusicSourceRecord;
import com.fongmi.android.tv.music.store.MusicSourceStore;
import com.fongmi.android.tv.music.store.WebDavStore;

/**
 * ★ 设置页 —— 1:1 对标 CyShineMusic /settings。
 *
 * 结构（完全对齐原版）：
 * - 概览页（section==null）：6 大分区入口卡片 + 「配置」卡片(导出/导入) + 底部版本 label
 * - 6 子页：音源与网络 / 搜索与播放 / 权限下载与目录 / 外观 / 关于 / 调试
 *
 * 视觉规格（prism DecorationListItem / SettingsCard）：
 * - 卡片：超椭圆圆角 ~20，背景 surfaceContainer，卡片间距 24
 * - 行：左图标(20px 主色, 24宽容器) + 标题(15px) + 间距12 + trailing(value 14px / chevron 16px / Switch)
 * - section 子页顶部：返回栏(← + 标题22px w600 + 副标题13px)
 */
public class SettingsPage {
    private final Context context;
    private final SharedPreferences prefs;
    private final Runnable onChanged;
    private final SettingsHost host;
    private final float dp;

    /** 由宿主实现：打开子页 / 弹菜单 / 弹 toast。 */
    public interface SettingsHost {
        void openSources();
        void openPlaylists();
        void openDownloads();
        void openDebugLog();
        void openWebDav();
        void openEqualizer();
        void pickDownloadDir();
        void pickMusicScanDir();
        void openFileBrowser(String title, boolean writable);
        void showMenu(String title, String[] options, int selected, Consumer<Integer> onPick);
        void showMenuAt(View anchor, String title, String[] options, int selected, Consumer<Integer> onPick);
        void showSourceOrderSheet(String[] codes, String[] names, Consumer<String[]> onPick);
        void showMultiSelect(String title, String[] options, int[] selectedFlags, Consumer<int[]> onPick);
        void showLogCategories();
        void showSwitch(String label, boolean value, Consumer<Boolean> onToggle);
        void toast(String message);
        // 存储权限（真实检测/请求）
        boolean hasAudioPermission();
        void requestAudioPermission(Runnable onGranted, Runnable onDenied);
        boolean hasAllFilesPermission();
        void openAllFilesSettings();
        // 检查更新（真实查 GitHub Releases）
        void checkForUpdate();
    }

    // 6 分区（对齐 SettingsSection enum 顺序 + title/subtitle）
    private static final String[] SECTION_TITLES = {
        "音源与网络", "搜索与播放", "权限、下载与目录", "外观", "关于", "调试"
    };
    private static final String[] SECTION_SUBTITLES = {
        "音源管理、WebDAV 同步、网络适配与平台顺序",
        "搜索源、默认搜索平台、播放音质、均衡器与蓝牙歌词",
        "存储授权、下载音质、文件命名、下载位置与音乐扫描文件夹",
        "主题、应用图标、导航、车机适配与播放界面",
        "当前版本与检查更新",
        "调试模式与日志控制台"
    };
    // 概览页图标 glyph（用简单字形近似 MaterialSymbols）
    private static final String[] SECTION_ICONS = {"ic_git_cloud_upload", "ic_audio_play", "ic_folder", "ic_action_edit", "ic_control_info", "ic_action_lab"};

    private int currentSection = -1; // -1 = 概览页
    private FrameLayout root;
    // 静态持久化：MusicActivity.refreshSettings 重建 SettingsPage 时恢复所在子页
    private static int sCurrentSection = -1;

    public SettingsPage(Context context, SharedPreferences prefs, Runnable onChanged, SettingsHost host) {
        this.context = context;
        this.prefs = prefs;
        this.onChanged = onChanged;
        this.host = host;
        this.dp = context.getResources().getDisplayMetrics().density > 0
            ? context.getResources().getDisplayMetrics().density : 1;
        this.currentSection = sCurrentSection;
    }

    private int px(int d) { return Math.round(d * this.dp); }

    private int dp(int d) { return px(d); }

    private int statusBarHeight() {
        int id = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? context.getResources().getDimensionPixelSize(id) : 0;
    }

    public View build() {
        FrameLayout root = new FrameLayout(context);
        this.root = root;
        root.setBackgroundColor(MusicTokens.SURFACE);
        render(root);
        return root;
    }

    private void render(FrameLayout root) {
        root.removeAllViews();
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        LinearLayout col = new LinearLayout(context);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(px(16), px(10) + statusBarHeight(), px(16), px(118));
        scroll.addView(col, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        if (currentSection == -1) {
            // 概览页顶部标题
            col.addView(pageTitle("设置"));
            addSectionHeader(col, null);
            LinearLayout card = card();
            for (int i = 0; i < SECTION_TITLES.length; i++) {
                final int idx = i;
                View row = actionRow(SECTION_ICONS[i], SECTION_TITLES[i], null,
                    "▸", () -> openSection(idx));
                card.addView(row);
            }
            col.addView(card, cardLp());
            addGap(col, 24);
            // 配置卡片（真实导出/导入待 P1，先去假成功 toast）
            addSectionHeader(col, "配置");
            LinearLayout cfgCard = card();
            cfgCard.addView(actionRow("ic_git_cloud_upload", "导出配置", "包含设置和音源", "▸",
                () -> host.toast("导出配置功能待完善")));
            cfgCard.addView(actionRow("ic_tmdb_download", "导入配置", "从 JSON 文件恢复", "▸",
                () -> host.toast("导入配置功能待完善")));
            col.addView(cfgCard, cardLp());
            addGap(col, 32);
            // 版本 label
            TextView ver = new TextView(context);
            ver.setText(versionLabel());
            ver.setGravity(Gravity.CENTER);
            ver.setTextSize(10f);
            ver.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            ver.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            col.addView(ver);
        } else {
            buildSubPage(col);
        }
        root.addView(scroll);
    }

    private void openSection(int idx) {
        sCurrentSection = idx;
        currentSection = idx;
        if (root != null) {
            render(root);
            // 概览→子页 zoom 转场（原版 OpenContainer，350ms Cubic(0.42,0,0.22,1)）
            root.setAlpha(0f);
            root.setScaleX(0.96f);
            root.setScaleY(0.96f);
            root.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(350)
                .setInterpolator(new android.view.animation.PathInterpolator(0.42f, 0f, 0.22f, 1f))
                .start();
        }
    }

    private void backToOverview() {
        sCurrentSection = -1;
        currentSection = -1;
        if (root != null) render(root);
    }

    /** 系统返回键：子页时回概览，返回 true 表示已消费。 */
    public boolean handleBack() {
        if (currentSection >= 0) {
            backToOverview();
            return true;
        }
        return false;
    }

    // ---- 子页顶部返回栏 ----
    private void buildSubPage(LinearLayout col) {
        int s = currentSection;
        // 返回栏：← + 标题
        LinearLayout bar = new LinearLayout(context);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = new TextView(context);
        back.setText("←");
        back.setTextSize(20f);
        back.setTextColor(MusicTokens.ON_SURFACE);
        back.setPadding(0, px(8), px(10), px(8));
        back.setOnClickListener(v -> backToOverview());
        bar.addView(back);
        LinearLayout titleCol = new LinearLayout(context);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(context);
        t.setText(SECTION_TITLES[s]);
        t.setTextSize(22f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setTextColor(MusicTokens.ON_SURFACE);
        titleCol.addView(t);
        TextView sub = new TextView(context);
        sub.setText(SECTION_SUBTITLES[s]);
        sub.setTextSize(13f);
        sub.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = px(2);
        titleCol.addView(sub, subLp);
        bar.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(bar);
        addGap(col, 16);

        switch (s) {
            case 0: buildNetwork(col); break;
            case 1: buildPlayback(col); break;
            case 2: buildDownloads(col); break;
            case 3: buildAppearance(col); break;
            case 4: buildAbout(col); break;
            case 5: buildDebug(col); break;
        }
    }

    // ---- 概览页顶部标题 ----
    private View pageTitle(String text) {
        TextView t = new TextView(context);
        t.setText(text);
        t.setTextSize(28f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setTextColor(MusicTokens.ON_SURFACE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(16);
        t.setLayoutParams(lp);
        return t;
    }

    // ---- 卡片 / 行视觉 helper ----
    private void addSectionHeader(LinearLayout col, String title) {
        if (title == null || title.isEmpty()) return;
        TextView t = new TextView(context);
        t.setText(title);
        t.setTextSize(13f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setTextColor(MusicTokens.PRIMARY);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(px(16), px(16), px(16), px(8));
        t.setLayoutParams(lp);
        col.addView(t);
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(context);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(rounded(MusicTokens.SURFACE_CONTAINER, 20));
        return c;
    }

    private ViewGroup.MarginLayoutParams cardLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = px(24);
        return lp;
    }

    private void addGap(LinearLayout col, int d) {
        View v = new View(context);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, px(d));
        col.addView(v, lp);
    }

    /** 行：左图标 + 标题(左，weight) + value(右) + chevron。onTap 可空。 */
    /** ★ 图标名 → drawable 资源 id（未知回退 ic_action_more_vert）。 */
    private int iconRes(String name) {
        int id = context.getResources().getIdentifier(name, "drawable", context.getPackageName());
        return id > 0 ? id : com.fongmi.android.tv.R.drawable.ic_action_more_vert;
    }

    private View actionRow(String icon, String title, String value, String chevron, Runnable onTap) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(16), px(13), px(16), px(13));
        row.setMinimumHeight(px(56));
        row.setBackground(ripple());
        // 图标（★ ic_* → 矢量图；否则退化 emoji）
        if (icon != null && icon.startsWith("ic_")) {
            ImageView iv = new ImageView(context);
            iv.setImageResource(iconRes(icon));
            iv.setColorFilter(MusicTokens.PRIMARY);
            iv.setScaleType(ImageView.ScaleType.CENTER);
            row.addView(iv, new LinearLayout.LayoutParams(px(24), px(24)));
        } else {
            TextView ic = new TextView(context);
            ic.setText(icon);
            ic.setTextSize(18f);
            ic.setTextColor(MusicTokens.PRIMARY);
            ic.setGravity(Gravity.CENTER);
            row.addView(ic, new LinearLayout.LayoutParams(px(24), ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        // 标题（weight）
        TextView t = new TextView(context);
        t.setText(title);
        t.setTextSize(15f);
        t.setTextColor(MusicTokens.ON_SURFACE);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.leftMargin = px(12);
        t.setMaxLines(2);
        row.addView(t, tLp);
        // value
        if (value != null && !value.isEmpty()) {
            TextView v = new TextView(context);
            v.setText(value);
            v.setTextSize(14f);
            v.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            v.setSingleLine(true);
            v.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams vLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            vLp.rightMargin = px(8);
            row.addView(v, vLp);
        }
        if (chevron != null) {
            // ★ 统一矢量 chevron（原来是 ▸ 文本字形）
            ImageView c = new ImageView(context);
            c.setImageResource(com.fongmi.android.tv.R.drawable.ic_chevron_right);
            c.setColorFilter(MusicTokens.ON_SURFACE_VARIANT);
            c.setScaleType(ImageView.ScaleType.CENTER);
            row.addView(c, new LinearLayout.LayoutParams(px(18), px(18)));
        }
        if (onTap != null) {
            row.setOnClickListener(v -> onTap.run());
        }
        return row;
    }

    private View actionRowAt(String icon, String title, String value, String chevron, Consumer<View> onTap) {
        View row = actionRow(icon, title, value, chevron, null);
        if (onTap != null) {
            row.setOnClickListener(v -> onTap.accept(row));
        }
        return row;
    }

    /** 开关行：左图标 + 标题 + Switch。 */
    private View switchRow(String icon, String title, boolean value, Consumer<Boolean> onToggle) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(16), px(13), px(16), px(13));
        row.setMinimumHeight(px(56));
        row.setBackground(ripple());
        if (icon != null && icon.startsWith("ic_")) {
            ImageView iv = new ImageView(context);
            iv.setImageResource(iconRes(icon));
            iv.setColorFilter(MusicTokens.PRIMARY);
            iv.setScaleType(ImageView.ScaleType.CENTER);
            row.addView(iv, new LinearLayout.LayoutParams(px(24), px(24)));
        } else {
            TextView ic = new TextView(context);
            ic.setText(icon);
            ic.setTextSize(18f);
            ic.setTextColor(MusicTokens.PRIMARY);
            ic.setGravity(Gravity.CENTER);
            row.addView(ic, new LinearLayout.LayoutParams(px(24), ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        TextView t = new TextView(context);
        t.setText(title);
        t.setTextSize(15f);
        t.setTextColor(MusicTokens.ON_SURFACE);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.leftMargin = px(12);
        t.setMaxLines(2);
        row.addView(t, tLp);
        Switch sw = new Switch(context);
        sw.setChecked(value);
        sw.setOnCheckedChangeListener((bb, checked) -> onToggle.accept(checked));
        row.addView(sw);
        return row;
    }

    private android.graphics.drawable.GradientDrawable rounded(int color, int radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(px(radius));
        return d;
    }

    private android.graphics.drawable.GradientDrawable ripple() {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(0x00000000);
        return d;
    }

    // ================= 子页 0：音源与网络 =================
    /** ★ Apple Music 摘要：服务 + 卡密状态。 */
    private String appleMusicSummary() {
        com.fongmi.android.tv.music.model.AppleMusicService service =
            com.fongmi.android.tv.music.store.AppleMusicCardStore.get(context).service();
        boolean has = com.fongmi.android.tv.music.store.AppleMusicCardStore.get(context)
            .hasCard(service);
        return service.getLabel() + (service.needsCard() ? (has ? " · 已导入卡密" : " · 未导入卡密") : "");
    }

    /** ★ Apple Music 设置：服务选择 + 卡密导入/清除（对齐栖弦 apple_music_settings_action）。 */
    private void showAppleMusicSheet() {
        final com.fongmi.android.tv.music.store.AppleMusicCardStore store =
            com.fongmi.android.tv.music.store.AppleMusicCardStore.get(context);
        com.fongmi.android.tv.music.model.AppleMusicService current = store.service();
        String[] labels = new String[]{"公开目录", "ikun", "聆澜"};
        final com.fongmi.android.tv.music.model.AppleMusicService[] values =
            com.fongmi.android.tv.music.model.AppleMusicService.values();
        int checked = 0;
        for (int i = 0; i < values.length; i++) if (values[i] == current) checked = i;
        new android.app.AlertDialog.Builder(context)
            .setTitle("Apple Music")
            .setSingleChoiceItems(labels, checked, (d, w) -> {
                store.selectService(values[w]);
                onChanged.run();
                host.toast("Apple Music 服务：" + values[w].getLabel());
                if (values[w].needsCard() && !store.hasCard(values[w])) {
                    promptCard(store, values[w]);
                }
                d.dismiss();
            })
            .setPositiveButton("导入卡密", (d, w) -> {
                com.fongmi.android.tv.music.model.AppleMusicService target =
                    current.needsCard() ? current : com.fongmi.android.tv.music.model.AppleMusicService.IKUN;
                promptCard(store, target);
            })
            .setNeutralButton("清除卡密", (d, w) -> {
                store.clearCard(current.needsCard() ? current
                    : com.fongmi.android.tv.music.model.AppleMusicService.IKUN);
                onChanged.run();
                host.toast("已清除 Apple Music 卡密");
            })
            .setNegativeButton("关闭", null)
            .show();
    }

    private void promptCard(com.fongmi.android.tv.music.store.AppleMusicCardStore store,
                            com.fongmi.android.tv.music.model.AppleMusicService service) {
        final android.widget.EditText input = new android.widget.EditText(context);
        input.setHint(service.getLabel() + " 卡密");
        input.setSingleLine(true);
        String existing = store.card(service);
        if (existing != null) input.setText(existing);
        new android.app.AlertDialog.Builder(context)
            .setTitle("导入 " + service.getLabel() + " 卡密")
            .setView(input)
            .setPositiveButton("校验并保存", (d, w) -> {
                String card = input.getText().toString().trim();
                String err = com.fongmi.android.tv.music.store.AppleMusicCardStore
                    .validateFormat(service, card);
                if (err != null) { host.toast(err); return; }
                host.toast("正在校验卡密…");
                com.fongmi.android.tv.music.api.AppleMusicApi.validateCard(
                    context, service, card,
                    new com.fongmi.android.tv.music.api.AppleMusicApi.SimpleCallback() {
                        @Override public void onOk() {
                            store.saveCard(service, card);
                            store.selectService(service);
                            onChanged.run();
                            host.toast("卡密有效，已保存并启用 " + service.getLabel());
                        }
                        @Override public void onError(String message) { host.toast(message); }
                    });
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private String appIconName() {
        switch (prefs.getString("app_icon", "default")) {
            case "classic": return "经典";
            case "minimal": return "简约";
            case "colorful": return "彩色";
            default: return "默认";
        }
    }

    private int appIconIndex() {
        switch (prefs.getString("app_icon", "default")) {
            case "classic": return 1;
            case "minimal": return 2;
            case "colorful": return 3;
            default: return 0;
        }
    }

    private String scanDirName() {
        String uri = prefs.getString("music_scan_tree_uri", "");
        if (uri == null || uri.isEmpty()) return "全部音乐";
        int p = uri.lastIndexOf('%');
        String tail = p > 0 ? uri.substring(p + 1) : uri;
        return tail.length() > 18 ? tail.substring(0, 18) + "…" : tail;
    }

    /** ★ SAF 目录选择（ACTION_OPEN_DOCUMENT_TREE），授权后持久化 URI。 */
    private void pickScanDir() {
        try {
            android.content.Intent i = new android.content.Intent(
                android.content.Intent.ACTION_OPEN_DOCUMENT_TREE);
            i.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                | android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            ((android.app.Activity) context).startActivityForResult(i, 9101);
        } catch (Throwable e) {
            host.toast("无法打开目录选择器");
        }
    }

    /** 供宿主 Activity 转发 onActivityResult 回调用。 */
    public boolean handleActivityResult(int requestCode, int resultCode,
                                        android.content.Intent data) {
        if (requestCode != 9101 || data == null || data.getData() == null) return false;
        android.net.Uri uri = data.getData();
        try {
            context.getContentResolver().takePersistableUriPermission(uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (Throwable ignored) { }
        prefs.edit().putString("music_scan_tree_uri", uri.toString()).apply();
        onChanged.run();
        host.toast("音乐扫描目录已更新");
        return true;
    }

    private void buildNetwork(LinearLayout col) {
        addSectionHeader(col, null);
        LinearLayout card = card();
        // 音源管理
        card.addView(actionRow("🎵", "音源管理", sourceSummary(), "▸", () -> host.openSources()));
        // 音源内置文件选择器
        card.addView(switchRow("📄", "音源内置文件选择器",
            prefs.getBoolean("source_file_picker", false), b -> {
                prefs.edit().putBoolean("source_file_picker", b).apply(); onChanged.run();
            }));
        // ★ Apple Music（对齐栖弦 v1.1.4：卡密 + 服务选择）
        card.addView(actionRowAt("ic_audio_note", "Apple Music", appleMusicSummary(), "▸", row ->
            showAppleMusicSheet()));
        // WebDAV 同步（6 态副标题，对齐原版 _webDavSubtitle）
        card.addView(actionRow("☁", "WebDAV 同步", webDavSubtitle(), "▸", () -> host.openWebDav()));
        // 网络适配器
        card.addView(actionRowAt("🔌", "网络适配器", netAdapterName(), "▸", row -> host.showMenuAt(row,"网络适配器", new String[]{"自动（推荐）", "Dio IO", "Native"}, netAdapterIndex(), i -> {
                prefs.edit().putString("net_adapter", new String[]{"system", "io", "native"}[i]).apply();
                onChanged.run();
                host.toast("网络适配器已切换为 " + new String[]{"自动（推荐）", "Dio IO", "Native"}[i]);
            })));
        // 发现页平台顺序（底部 sheet 拖拽排序）
        card.addView(actionRowAt("🧭", "发现页平台顺序", platformOrderSummary(), "▸", row ->
            host.showSourceOrderSheet(platformOrderCodes(), platformOrderNames(), newCodes -> {
                prefs.edit().putString("discovery_source_order_codes", String.join(",", newCodes)).apply();
                onChanged.run();
            })));
        col.addView(card, cardLp());
    }

    // ================= 子页 1：搜索与播放 =================
    private void buildPlayback(LinearLayout col) {
        addSectionHeader(col, null);
        LinearLayout card = card();
        // 搜索源管理（多选 6 平台）
        card.addView(actionRow("ic_search", "搜索源管理", searchSourcesSummary(), "▸", () ->
            host.showMultiSelect("搜索源管理", searchSourceNames(), searchSourceFlags(),
                flags -> {
                    int n = 0; for (int f : flags) n += f;
                    if (n == 0) { host.toast("至少保留一个搜索源"); return; }
                    StringBuilder sb = new StringBuilder();
                    String[] codes = {"kw", "kg", "tx", "wy", "mg", "qs"};
                    for (int i = 0; i < flags.length; i++)
                        if (flags[i] > 0) sb.append(codes[i]).append(",");
                    if (sb.length() > 0) sb.setLength(sb.length() - 1);
                    prefs.edit().putString("search_sources", sb.toString()).apply();
                    // 默认平台被关 → 回落 all
                    String def = prefs.getString("default_search_source", "all");
                    if (!"all".equals(def) && !sb.toString().contains(def)) {
                        prefs.edit().putString("default_search_source", "all").apply();
                    }
                    onChanged.run();
                })));
        // 默认搜索平台
        card.addView(actionRowAt("⭕", "默认搜索平台", defaultSearchName(), "▸", row -> host.showMenuAt(row,"默认搜索平台", defaultSearchOptions(), defaultSearchIndex(), i -> {
                prefs.edit().putString("default_search_source", defaultSearchCodes()[i]).apply();
                onChanged.run();
            })));
        // 点击搜索结果内单曲时
        card.addView(actionRowAt("▶", "点击搜索结果内单曲时",
            prefs.getBoolean("replace_queue_on_search_play", true) ? "播放歌曲并替换播放列表" : "播放歌曲", "▸", row ->
            host.showMenuAt(row, "点击搜索结果内单曲时",
                new String[]{"播放歌曲", "播放歌曲并替换播放列表"},
                prefs.getBoolean("replace_queue_on_search_play", true) ? 1 : 0, i -> {
                    prefs.edit().putBoolean("replace_queue_on_search_play", i == 1).apply();
                    onChanged.run();
                })));
        // 在线播放音质
        card.addView(actionRowAt("✦", "在线播放音质", qualityName(prefs.getString("play_quality", "highest")), "▸", row ->
            host.showMenuAt(row, "在线播放音质", qualityNames(), qualityIndex(prefs.getString("play_quality", "highest")), i -> {
                prefs.edit().putString("play_quality", QUALITY_CODES[i]).apply();
                onChanged.run();
                host.toast("在线播放音质已设为 " + QUALITY_LABELS[i]);
            })));
        // 均衡器
        card.addView(actionRow("ic_action_setting", "均衡器", equalizerSummary(), "▸", () -> host.openEqualizer()));
        // 定时关闭音乐
        card.addView(actionRowAt("⏱", "定时关闭音乐", sleepLabel(), "▸", row -> host.showMenuAt(row,"定时关闭音乐", new String[]{"未开启", "10 分钟", "30 分钟", "60 分钟"}, sleepIndex(), i -> {
                int[] mins = {0, 10, 30, 60};
                prefs.edit().putInt("sleep_timer_min", mins[i]).apply(); onChanged.run();
            })));
        // 启动后自动播放
        card.addView(switchRow("▶", "启动后自动播放",
            prefs.getBoolean("auto_play", false), b -> { prefs.edit().putBoolean("auto_play", b).apply(); onChanged.run(); }));
        // 智能过渡
        card.addView(switchRow("✨", "智能过渡",
            prefs.getBoolean("groove_shift", false), b -> { prefs.edit().putBoolean("groove_shift", b).apply(); onChanged.run(); }));
        // 允许与其他 APP 共同播放
        card.addView(switchRow("🎧", "允许与其他 APP 共同播放",
            prefs.getBoolean("allow_mix", false), b -> { prefs.edit().putBoolean("allow_mix", b).apply(); onChanged.run(); }));
        // 显示蓝牙歌词
        card.addView(switchRow("🅱", "显示蓝牙歌词",
            prefs.getBoolean("bluetooth_lyric", false), b -> { prefs.edit().putBoolean("bluetooth_lyric", b).apply(); onChanged.run(); }));
        // 显示完整蓝牙歌词
        card.addView(switchRow("📜", "显示完整蓝牙歌词",
            prefs.getBoolean("bluetooth_full_lyric", false), b -> { prefs.edit().putBoolean("bluetooth_full_lyric", b).apply(); onChanged.run(); }));
        col.addView(card, cardLp());
    }

    // ================= 子页 2：权限、下载与目录 =================
    private void buildDownloads(LinearLayout col) {
        // 存储授权卡（真实检测：音乐和音频 + 所有文件访问）
        addSectionHeader(col, null);
        LinearLayout permCard = card();
        permCard.addView(actionRow("🎵", "音乐和音频",
            host.hasAudioPermission() ? "✓ 已授权" : "未授权", "▸", () -> {
                if (host.hasAudioPermission()) {
                    host.toast("已允许读取本地音乐");
                } else {
                    host.requestAudioPermission(
                        () -> { host.toast("已允许读取本地音乐"); },
                        () -> { host.toast("未允许读取本地音乐，可稍后重新授权"); });
                }
            }));
        permCard.addView(actionRow("📁", "所有文件访问（兼容）",
            host.hasAllFilesPermission() ? "✓ 已授权" : "未授权", "▸", () -> {
                if (host.hasAllFilesPermission()) {
                    host.toast("已允许所有文件访问");
                } else {
                    host.openAllFilesSettings();
                }
            }));
        col.addView(permCard, cardLp());

        // 下载卡片
        addSectionHeader(col, "下载");
        LinearLayout dlCard = card();
        // ★ 存储目录（SAF，对齐栖弦 directory_picker_tile）
        dlCard.addView(actionRowAt("ic_folder", "音乐扫描目录", scanDirName(), "▸", row -> pickScanDir()));
        dlCard.addView(actionRowAt("ic_tmdb_download", "批量下载音质", qualityName(prefs.getString("download_quality", "highest")), "▸", row ->
            host.showMenuAt(row, "批量下载音质", qualityNames(), qualityIndex(prefs.getString("download_quality", "highest")), i -> {
                prefs.edit().putString("download_quality", QUALITY_CODES[i]).apply(); onChanged.run();
            })));
        dlCard.addView(actionRowAt("✎", "文件命名方式", fileNamingName(), "▸", row -> host.showMenuAt(row,"文件命名方式", new String[]{"歌手 - 歌名", "歌名 - 歌手"}, fileNamingIndex(), i -> {
                prefs.edit().putString("file_naming", i == 0 ? "artist_title" : "title_artist").apply(); onChanged.run();
            })));
        dlCard.addView(actionRow("📁", "下载位置", downloadDirLabel(), "▸", () -> host.pickDownloadDir()));
        // 下载位置按钮组（恢复默认 / 浏览U盘）
        LinearLayout dlBtns = new LinearLayout(context);
        dlBtns.setOrientation(LinearLayout.HORIZONTAL);
        dlBtns.setPadding(dp(16), dp(4), dp(16), dp(8));
        dlBtns.addView(tonalButton("↺ 恢复默认", () -> {
            prefs.edit().putString("download_dir", "/storage/emulated/0/Music/AureMedia").apply();
            onChanged.run(); host.toast("已恢复默认下载位置");
        }), new LinearLayout.LayoutParams(0, -2, 1f));
        dlBtns.addView(tonalButton("💾 浏览U盘", () -> host.openFileBrowser("浏览U盘", true)),
            new LinearLayout.LayoutParams(0, -2, 1f));
        dlCard.addView(dlBtns, lp(true));
        col.addView(dlCard, cardLp());

        // 音乐扫描卡片（local_music_dirs 管理：每目录一行可删 + 添加）
        addSectionHeader(col, "音乐扫描");
        LinearLayout scanCard = card();
        String[] dirs = localMusicDirs();
        if (dirs.length == 0) {
            scanCard.addView(actionRow("🎵", "扫描目录", "仅扫描下载位置", null, null));
        } else {
            for (int i = 0; i < dirs.length; i++) {
                final int idx = i;
                scanCard.addView(actionRow("🎵", "扫描目录 " + (i + 1), dirs[i], "✕", () -> {
                    if (localMusicDirs().length <= 1) {
                        host.toast("至少保留一个扫描文件夹");
                        return;
                    }
                    java.util.ArrayList<String> list = new java.util.ArrayList<>();
                    for (String d : localMusicDirs()) if (!d.equals(dirs[idx])) list.add(d);
                    prefs.edit().putString("local_music_dirs", String.join("|", list)).apply();
                    onChanged.run();
                }));
            }
        }
        scanCard.addView(actionRow("＋", "添加扫描文件夹", null, "＋", () -> host.pickMusicScanDir()));
        // 仅扫描下载位置
        scanCard.addView(actionRow("🔄", "仅扫描下载位置", null, null, () -> {
            // ★ 仅扫描下载位置：直接用下载目录（已解析为本地真实路径）
            String dd = prefs.getString("download_dir", "/storage/emulated/0/Music/AureMedia");
            if (dd.startsWith("content://")) dd = "/storage/emulated/0/Music/AureMedia";
            prefs.edit().putString("local_music_dirs", dd).apply();
            host.toast("已设为仅扫描下载位置");
            onChanged.run();
        }));
        col.addView(scanCard, cardLp());
    }

    private android.widget.Button tonalButton(String text, Runnable onTap) {
        android.widget.Button b = new android.widget.Button(context);
        b.setText(text);
        b.setTextSize(14);
        b.setTextColor(0xFFA8C7FF);
        b.setAllCaps(false);
        b.setMinHeight(dp(40));
        b.setPadding(dp(20), dp(10), dp(20), dp(10));
        b.setBackground(rounded(0xFF00497D, dp(24)));
        b.setOnClickListener(v -> onTap.run());
        return b;
    }

    private LinearLayout.LayoutParams lp(boolean full) {
        return new LinearLayout.LayoutParams(-1, -2);
    }

    private String[] localMusicDirs() {
        String s = prefs.getString("local_music_dirs", null);
        if (s == null || s.isEmpty()) return new String[0];
        return s.split("\\|");
    }

    // ================= 子页 3：外观 =================
    private void buildAppearance(LinearLayout col) {
        addSectionHeader(col, null);
        LinearLayout card = card();
        // 主题模式
        card.addView(actionRowAt("🌗", "主题模式", themeModeName(), "▸", row -> host.showMenuAt(row,"主题模式", new String[]{"跟随系统", "浅色", "深色"}, themeModeIndex(), i -> {
                prefs.edit().putString("theme_mode", new String[]{"system", "light", "dark"}[i]).apply(); onChanged.run();
            })));
        // ★ 应用图标（对齐栖弦 app_icon_sheet）
        card.addView(actionRowAt("ic_action_edit", "应用图标", appIconName(), "▸", row ->
            host.showMenuAt(row, "应用图标", new String[]{"默认", "经典", "简约", "彩色"},
                appIconIndex(), i -> {
                    prefs.edit().putString("app_icon", new String[]{"default", "classic", "minimal", "colorful"}[i]).apply();
                    onChanged.run();
                    host.toast("应用图标已切换为 " + new String[]{"默认", "经典", "简约", "彩色"}[i]);
                })));
        // 动态配色
        card.addView(switchRow("ic_action_edit", "动态配色",
            prefs.getBoolean("dynamic_color", false), b -> { prefs.edit().putBoolean("dynamic_color", b).apply(); onChanged.run(); }));
        col.addView(card, cardLp());
        // 主题色彩区块（原版 theme_color_settings：色板行 + 配色风格 + 恢复默认）
        addSectionHeader(col, "主题色彩");
        LinearLayout colorCard = card();
        colorCard.addView(themeSwatchRow());
        colorCard.addView(actionRowAt("🎨", "配色风格", colorStyleName(), "▸", row ->
            host.showMenuAt(row, "配色风格", new String[]{"鲜明", "染色", "柔和", "单色"},
                colorStyleIndex(), i -> {
                    prefs.edit().putString("theme_color_style", new String[]{"vivid", "tinted", "soft", "monochrome"}[i]).apply();
                    onChanged.run();
                })));
        colorCard.addView(themeResetRow());
        col.addView(colorCard, cardLp());
        addSectionHeader(col, null);
        LinearLayout card2 = card();
        // 跳过启动页
        card2.addView(switchRow("⏭", "跳过启动页",
            prefs.getBoolean("skip_splash", false), b -> { prefs.edit().putBoolean("skip_splash", b).apply(); onChanged.run(); }));
        // 歌单详情动态配色
        card2.addView(switchRow("🖌", "歌单详情动态配色",
            prefs.getBoolean("playlist_artwork_colors", true), b -> { prefs.edit().putBoolean("playlist_artwork_colors", b).apply(); onChanged.run(); }));
        // 导航模式
        card2.addView(actionRowAt("📊", "导航模式", navModeName(), "▸", row -> host.showMenuAt(row,"导航模式", new String[]{"悬浮胶囊", "原生底栏"}, navModeIndex(), i -> {
                prefs.edit().putString("nav_mode", i == 0 ? "floatingCapsule" : "native").apply();
                onChanged.run(); host.toast(i == 0 ? "导航模式已切换为悬浮胶囊" : "导航模式已切换为原生底栏");
            })));
        // 平台按钮位置
        card2.addView(actionRowAt("⇄", "平台按钮位置", platformPosName(), "▸", row -> host.showMenuAt(row,"平台按钮位置", new String[]{"搜索框右侧", "搜索框左侧"}, platformPosIndex(), i -> {
                prefs.edit().putBoolean("platform_button_on_left", i == 1).apply(); onChanged.run();
            })));
        // 车机/Pad 模式
        card2.addView(switchRow("🚗", "车机/Pad 模式",
            prefs.getBoolean("car_pad_mode", false), b -> { prefs.edit().putBoolean("car_pad_mode", b).apply(); onChanged.run(); }));
        // 车机显示适配
        card2.addView(switchRow("📺", "车机显示适配",
            prefs.getBoolean("car_display", false), b -> { prefs.edit().putBoolean("car_display", b).apply(); onChanged.run(); }));
        // 车机界面大小（仅 car_display 开启时显示，原版条件行）
        if (prefs.getBoolean("car_display", false)) {
            card2.addView(actionRowAt("ic_search", "车机界面大小", carDisplaySizeName(), "▸", row ->
                host.showMenuAt(row, "车机界面大小", new String[]{"紧凑", "标准", "更大"},
                    carDisplaySizeIndex(), i -> {
                        prefs.edit().putFloat("car_display_size", new float[]{0.85f, 1.0f, 1.25f}[i]).apply();
                        onChanged.run();
                    })));
        }
        // 动态流光
        card2.addView(switchRow("💧", "动态流光",
            prefs.getBoolean("flowing_light", true), b -> { prefs.edit().putBoolean("flowing_light", b).apply(); onChanged.run(); }));
        col.addView(card2, cardLp());
        // 播放界面设置卡（原版 player_appearance_settings：关闭歌词模糊 + 方形封面）
        addSectionHeader(col, "播放界面设置");
        LinearLayout playCard = card();
        playCard.addView(switchRow("🌫", "关闭歌词视图模糊",
            prefs.getBoolean("lyric_view_blur_disabled", false), b -> { prefs.edit().putBoolean("lyric_view_blur_disabled", b).apply(); onChanged.run(); }));
        playCard.addView(switchRow("⬜", "方形专辑封面",
            prefs.getBoolean("square_album_cover", false), b -> { prefs.edit().putBoolean("square_album_cover", b).apply(); onChanged.run(); }));
        col.addView(playCard, cardLp());
        // 歌词界面设置卡（字体粗细/大小）
        addSectionHeader(col, "歌词界面设置");
        LinearLayout lyricCard = card();
        lyricCard.addView(actionRowAt("🔠", "歌词字体粗细", lyricWeightName(), "▸", row ->
            host.showMenuAt(row, "歌词字体粗细", new String[]{"超细(100)", "细(200)", "常规(400)", "中(500)", "粗(700)"},
                lyricWeightIndex(), i -> {
                    prefs.edit().putInt("lyric_font_weight", new int[]{100, 200, 400, 500, 700}[i]).apply();
                    onChanged.run();
                })));
        lyricCard.addView(actionRowAt("A", "歌词字体大小", lyricSizeName(), "▸", row ->
            host.showMenuAt(row, "歌词字体大小", new String[]{"小(20)", "中(28)", "大(36)", "特大(48)"},
                lyricSizeIndex(), i -> {
                    prefs.edit().putInt("lyric_font_size", new int[]{20, 28, 36, 48}[i]).apply();
                    onChanged.run();
                })));
        col.addView(lyricCard, cardLp());
    }

    private String carDisplaySizeName() {
        float v = prefs.getFloat("car_display_size", 1.0f);
        return v <= 0.9f ? "紧凑" : (v >= 1.2f ? "更大" : "标准");
    }
    private int carDisplaySizeIndex() {
        float v = prefs.getFloat("car_display_size", 1.0f);
        return v <= 0.9f ? 0 : (v >= 1.2f ? 2 : 1);
    }
    private String lyricWeightName() {
        int v = prefs.getInt("lyric_font_weight", 200);
        switch (v) {
            case 100: return "超细(100)"; case 400: return "常规(400)";
            case 500: return "中(500)"; case 700: return "粗(700)";
            default: return "细(200)";
        }
    }
    private int lyricWeightIndex() {
        int v = prefs.getInt("lyric_font_weight", 200);
        switch (v) {
            case 100: return 0; case 400: return 2; case 500: return 3;
            case 700: return 4; default: return 1;
        }
    }
    private String lyricSizeName() {
        int v = prefs.getInt("lyric_font_size", 28);
        switch (v) {
            case 20: return "小(20)"; case 36: return "大(36)";
            case 48: return "特大(48)"; default: return "中(28)";
        }
    }
    private int lyricSizeIndex() {
        int v = prefs.getInt("lyric_font_size", 28);
        switch (v) {
            case 20: return 0; case 36: return 2; case 48: return 3;
            default: return 1;
        }
    }

    // ================= 主题色彩区块 =================
    private static final String[] THEME_PALETTE_DEFAULT = {"#007AFF", "#CB30E0", "#FF2D55", "#FF383C", "#FF8D28", "#FFCC00", "#34C759", "#8E8E93"};
    private View themeSwatchRow() {
        // 色板行：8 预设色 + 动态色入口 + 添加
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(16), px(10), px(16), px(10));
        row.setMinimumHeight(px(56));
        row.setBackground(ripple());
        // 当前种子色显示
        int seed = prefs.getInt("theme_seed_argb", 0xFF007AFF);
        TextView tv = new TextView(context);
        tv.setText("主题色");
        tv.setTextSize(15f);
        tv.setTextColor(MusicTokens.ON_SURFACE);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tLp.leftMargin = px(12);
        row.addView(tv, tLp);
        // 种子色圆点
        android.widget.LinearLayout swatchWrap = new android.widget.LinearLayout(context);
        swatchWrap.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        for (String hex : THEME_PALETTE_DEFAULT) {
            int color = android.graphics.Color.parseColor(hex);
            View dot = new View(context);
            android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
            bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            bg.setColor(color);
            if (color == seed) {
                bg.setStroke(px(3), MusicTokens.PRIMARY);
            }
            dot.setBackground(bg);
            dot.setOnClickListener(v -> {
                prefs.edit().putInt("theme_seed_argb", color)
                    .putBoolean("dynamic_color", false).apply();
                onChanged.run();
            });
            android.widget.LinearLayout.LayoutParams dl = new android.widget.LinearLayout.LayoutParams(px(26), px(26));
            dl.rightMargin = px(8);
            swatchWrap.addView(dot, dl);
        }
        row.addView(swatchWrap);
        // 「+」自定义颜色（hex 输入）
        android.widget.Button addBtn = new android.widget.Button(context);
        addBtn.setText("+");
        addBtn.setTextSize(16f);
        addBtn.setTextColor(MusicTokens.ON_SURFACE);
        addBtn.setAllCaps(false);
        addBtn.setMinWidth(px(36));
        addBtn.setMinHeight(px(36));
        addBtn.setPadding(0, 0, 0, 0);
        addBtn.setBackground(rounded(0x14FFFFFF, px(18)));
        addBtn.setOnClickListener(v -> showCustomColorEditor());
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(px(36), px(36));
        addLp.leftMargin = px(4);
        row.addView(addBtn, addLp);
        return row;
    }

    private void showCustomColorEditor() {
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(context);
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(24), px(16), px(24), px(8));
        TextView hint = new TextView(context);
        hint.setText("输入十六进制颜色（如 #007AFF）");
        hint.setTextSize(13f);
        hint.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        box.addView(hint);
        android.widget.EditText input = new android.widget.EditText(context);
        input.setText("#007AFF");
        input.setTextColor(MusicTokens.ON_SURFACE);
        box.addView(input);
        b.setTitle("自定义颜色");
        b.setView(box);
        b.setPositiveButton("应用", (d, w) -> {
            try {
                int color = android.graphics.Color.parseColor(input.getText().toString().trim());
                prefs.edit().putInt("theme_seed_argb", color)
                    .putBoolean("dynamic_color", false).apply();
                onChanged.run();
            } catch (Exception e) { host.toast("颜色格式无效"); }
        });
        b.setNegativeButton("取消", null);
        b.show();
    }
    private String colorStyleName() {
        String s = prefs.getString("theme_color_style", "soft");
        switch (s) {
            case "vivid": return "鲜明"; case "tinted": return "染色";
            case "monochrome": return "单色"; default: return "柔和";
        }
    }
    private int colorStyleIndex() {
        String s = prefs.getString("theme_color_style", "soft");
        switch (s) {
            case "vivid": return 0; case "tinted": return 1;
            case "monochrome": return 3; default: return 2;
        }
    }
    private View themeResetRow() {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(px(16), px(10), px(16), px(10));
        row.setMinimumHeight(px(48));
        row.setBackground(ripple());
        TextView tv = new TextView(context);
        tv.setText("恢复默认颜色");
        tv.setTextSize(15f);
        tv.setTextColor(MusicTokens.PRIMARY);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.setOnClickListener(v -> {
            prefs.edit().putInt("theme_seed_argb", 0xFF007AFF)
                .putString("theme_color_style", "vivid")
                .putBoolean("dynamic_color", false).apply();
            onChanged.run();
        });
        return row;
    }

    // ================= 子页 4：关于 =================
    private void buildAbout(LinearLayout col) {
        addSectionHeader(col, null);
        LinearLayout card = card();
        card.addView(actionRow("🔄", "检查更新", versionLabel(), "▸", () -> host.checkForUpdate()));
        col.addView(card, cardLp());
    }

    // ================= 子页 5：调试 =================
    private void buildDebug(LinearLayout col) {
        addSectionHeader(col, null);
        LinearLayout card = card();
        card.addView(switchRow("🐞", "调试模式",
            prefs.getBoolean("debug_mode", false), b -> { prefs.edit().putBoolean("debug_mode", b).apply(); onChanged.run(); }));
        card.addView(actionRow("📝", "记录分类", logRecordLabel(), "▸", () -> host.showLogCategories()));
        // ★ 日志录制总开关：门控 DebugLogStore 写入（原版 log_recording_enabled）。
        // 未开启时 add() 直接返回，日志控制台永远空白 —— 这就是「日志系统起不来」的根因。
        card.addView(switchRow("🎙", "日志录制",
            com.github.catvod.crawler.DebugLogStore.isEnabled(), b -> {
                com.github.catvod.crawler.DebugLogStore.setEnabled(b);
                prefs.edit().putBoolean("log_recording", b).apply();
                host.toast(b ? "已开始录制调试日志" : "已停止录制调试日志");
            }));
        if (prefs.getBoolean("debug_mode", false)) {
            card.addView(actionRow("▣", "日志控制台", null, "▸", () -> host.openDebugLog()));
        }
        col.addView(card, cardLp());
    }

    // ================= 辅助：value / index =================
    /** ★ 统一版本源：与视频版块/关于弹窗/崩溃日志一致（AppVersion.displayName）。 */
    private String versionLabel() {
        return "AureMedia " + com.fongmi.android.tv.utils.AppVersion.displayName();
    }

    private String sourceSummary() {
        try {
            MusicSourceStore store = new MusicSourceStore(context);
            List<String> enabled = store.enabledIds();
            if (enabled.isEmpty()) return "未启用音源";
            String primaryName = store.activeId();
            if (primaryName != null) {
                for (MusicSourceRecord r : store.load())
                    if (r.id.equals(primaryName)) { primaryName = r.name; break; }
            }
            return "已启用 " + enabled.size() + " 个 · 首选：" + (primaryName == null ? "无" : primaryName);
        } catch (Throwable e) { return "音源状态读取失败"; }
    }

    private String netAdapterName() {
        String s = prefs.getString("net_adapter", "system");
        if ("io".equals(s)) return "Dio IO";
        if ("native".equals(s)) return "Native";
        return "自动（推荐）";
    }
    private int netAdapterIndex() {
        String s = prefs.getString("net_adapter", "system");
        if ("io".equals(s)) return 1;
        if ("native".equals(s)) return 2;
        return 0;
    }

    private static final String[] DISCOVERY_DEFAULT = {"wy", "tx", "kw", "kg", "mg", "qs"};
    private String[] platformOrderCodes() {
        String s = prefs.getString("discovery_source_order_codes", null);
        if (s == null || s.isEmpty()) return DISCOVERY_DEFAULT.clone();
        return s.split(",");
    }
    private String[] platformOrderNames() {
        String[] codes = platformOrderCodes();
        String[] names = new String[codes.length];
        for (int i = 0; i < codes.length; i++) names[i] = platformShort(codes[i]);
        return names;
    }
    private String platformOrderSummary() {
        String[] codes = platformOrderCodes();
        if (codes.length == 0) return "未设置";
        String first = platformShort(codes[0]);
        return codes.length == 1 ? first : first + " 等 " + codes.length + " 个";
    }
    private String platformShort(String code) {
        switch (code == null ? "" : code) {
            case "wy": return "网易云"; case "tx": return "QQ";
            case "kg": return "酷狗"; case "kw": return "酷我";
            case "mg": return "咪咕"; case "qs": return "汽水";
            default: return code;
        }
    }

    private String webDavSubtitle() {
        WebDavStore s = new WebDavStore(context);
        if (!s.isConfigured()) {
            return s.url().isEmpty() ? "未配置" : "已连接，尚未同步";
        }
        long last = s.lastSyncMs();
        if (last <= 0) return "已连接，尚未同步";
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("M-dd HH:mm", java.util.Locale.getDefault());
        return "上次同步 " + f.format(new java.util.Date(last));
    }

    private String[] searchSourceNames() { return new String[]{"酷我", "酷狗", "QQ", "网易云", "咪咕", "汽水"}; }
    private int[] searchSourceFlags() {
        String s = prefs.getString("search_sources", "kw,kg,tx,wy,qs");
        String[] parts = s.split(",");
        String[] codes = {"kw", "kg", "tx", "wy", "mg", "qs"};
        int[] flags = new int[6];
        for (String p : parts)
            for (int i = 0; i < codes.length; i++) if (codes[i].equals(p.trim())) flags[i] = 1;
        return flags;
    }
    private String searchSourcesSummary() {
        int[] flags = searchSourceFlags();
        int n = 0; for (int f : flags) n += f;
        return "已启用 " + n + " 项";
    }

    private String[] defaultSearchOptions() { return new String[]{"全平台", "酷我", "酷狗", "QQ", "网易云", "咪咕", "汽水"}; }
    private String[] defaultSearchCodes() { return new String[]{"all", "kw", "kg", "tx", "wy", "mg", "qs"}; }
    private int defaultSearchIndex() {
        String s = prefs.getString("default_search_source", "all");
        for (int i = 0; i < defaultSearchCodes().length; i++) if (defaultSearchCodes()[i].equals(s)) return i;
        return 0;
    }
    private String defaultSearchName() { return defaultSearchOptions()[defaultSearchIndex()]; }

    // 在线/批量下载音质 5 档（对齐原版 OnlinePlaybackQuality：highest/hires/flac/320k/128k）
    private static final String[] QUALITY_LABELS = {"最高可用", "Hi-Res", "无损FLAC", "高品质320K", "标准128K"};
    private static final String[] QUALITY_CODES = {"highest", "hires", "flac", "320k", "128k"};
    private String qualityName(String code) {
        for (int i = 0; i < QUALITY_CODES.length; i++) if (QUALITY_CODES[i].equals(code)) return QUALITY_LABELS[i];
        return "最高可用";
    }
    private int qualityIndex(String code) {
        for (int i = 0; i < QUALITY_CODES.length; i++) if (QUALITY_CODES[i].equals(code)) return i;
        return 0;
    }
    private String[] qualityNames() { return QUALITY_LABELS; }

    private String equalizerSummary() {
        String s = prefs.getString("bass_equalizer_settings_v1", "");
        if (s == null || s.isEmpty()) return "已关闭 · 参数会保留";
        try {
            org.json.JSONObject o = new org.json.JSONObject(s);
            if (!o.optBoolean("enabled", false)) return "已关闭 · 参数会保留";
            org.json.JSONArray bands = o.optJSONArray("bands");
            int n = bands == null ? 0 : bands.length();
            return "自定义 · " + n + " 段启用";
        } catch (Throwable e) { return "已关闭 · 参数会保留"; }
    }
    private String sleepLabel() {
        int m = prefs.getInt("sleep_timer_min", 0);
        return m == 0 ? "未开启" : m + " 分钟后";
    }
    private int sleepIndex() {
        int m = prefs.getInt("sleep_timer_min", 0);
        if (m == 0) return 0; if (m <= 10) return 1; if (m <= 30) return 2; return 3;
    }

    private String storagePermissionLabel() { return host.hasAudioPermission() ? "✓ 已授权" : "未授权"; }
    private String fileNamingName() {
        return prefs.getString("file_naming", "artist_title").equals("artist_title") ? "歌手 - 歌名" : "歌名 - 歌手";
    }
    private int fileNamingIndex() { return prefs.getString("file_naming", "artist_title").equals("artist_title") ? 0 : 1; }
    private String downloadDirLabel() {
        // ★ 显示当前下载目录（末尾两段）；SAF content:// tree 从 documentId 解析可读路径
        String s = prefs.getString("download_dir", "/storage/emulated/0/Music/AureMedia");
        if (s.startsWith("content://")) {
            try {
                String docId = android.provider.DocumentsContract.getTreeDocumentId(
                    android.net.Uri.parse(s));
                int colon = docId == null ? -1 : docId.indexOf(':');
                String rest = colon >= 0 ? docId.substring(colon + 1) : docId;
                if (rest != null && !rest.isEmpty()) return rest;
            } catch (Exception ignored) { }
            return "本地文件夹（已选）";
        }
        String[] parts = s.split("/");
        StringBuilder out = new StringBuilder();
        for (int i = Math.max(1, parts.length - 2); i < parts.length; i++) {
            if (parts[i].isEmpty()) continue;
            if (out.length() > 0) out.append("/");
            out.append(parts[i]);
        }
        return out.length() > 0 ? out.toString() : s;
    }

    private String themeModeName() {
        String m = prefs.getString("theme_mode", "system");
        if ("light".equals(m)) return "浅色"; if ("dark".equals(m)) return "深色"; return "跟随系统";
    }
    private int themeModeIndex() {
        String m = prefs.getString("theme_mode", "system");
        if ("light".equals(m)) return 1; if ("dark".equals(m)) return 2; return 0;
    }
    private String navModeName() {
        return prefs.getString("nav_mode", "floatingCapsule").equals("native") ? "原生底栏" : "悬浮胶囊";
    }
    private int navModeIndex() { return prefs.getString("nav_mode", "floatingCapsule").equals("native") ? 1 : 0; }
    private String platformPosName() {
        return prefs.getBoolean("platform_button_on_left", false) ? "搜索框左侧" : "搜索框右侧";
    }
    private int platformPosIndex() { return prefs.getBoolean("platform_button_on_left", false) ? 1 : 0; }

    private String logRecordLabel() {
        try {
            int mask = com.github.catvod.crawler.DebugLogStore.categories();
            return com.github.catvod.crawler.diagnostics.DiagnosticCategories.summary(mask);
        } catch (Throwable t) {
            return "全部关闭";
        }
    }
}
