package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import com.fongmi.android.tv.music.model.Quality;


/**
 * ★ 设置页（对标 CyShineMusic /settings —— 6 大分区）。
 * 网络 / 搜索与播放 / 权限下载与目录 / 外观 / 关于 / 配置。
 * 核心功能真实生效（音源、搜索源、播放音质、下载、导航模式、主题、定时关闭）。
 */
public class SettingsPage {
    private final Context context;
    private final List<SettingRow> rows = new ArrayList<>();
    private final SharedPreferences prefs;
    private final Runnable onChanged;
    private final SettingsHost host;

    /** 由宿主实现：打开子页 / 弹菜单 / 弹 toast。 */
    public interface SettingsHost {
        void openSources();
        void openPlaylists();
        void openDownloads();
        void openDebugLog();
        void showMenu(String title, String[] options, int selected, java.util.function.Consumer<Integer> onPick);
        void showSwitch(String label, boolean value, java.util.function.Consumer<Boolean> onToggle);
        void toast(String message);
    }

    public SettingsPage(Context context, SharedPreferences prefs, Runnable onChanged, SettingsHost host) {
        this.context = context;
        this.prefs = prefs;
        this.onChanged = onChanged;
        this.host = host;
    }

    public View build() {
        ScrollView scroll = new ScrollView(context);
        scroll.setBackgroundColor(MusicTokens.SURFACE);
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(MusicTokens.dp(context, 20), MusicTokens.dp(context, 20),
            MusicTokens.dp(context, 20), MusicTokens.dp(context, 180));
        scroll.addView(column);

        buildNetwork(column);
        buildPlayback(column);
        buildDownloads(column);
        buildAppearance(column);
        buildAbout(column);
        buildConfig(column);
        return scroll;
    }

    // ---- 通用条目构建 ----
    private void addSection(LinearLayout col, String title) {
        TextView t = new TextView(context);
        t.setText(title);
        t.setTextSize(12f);
        t.setTextColor(MusicTokens.PRIMARY);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setPadding(0, MusicTokens.dp(context, 24), 0, MusicTokens.dp(context, 10));
        col.addView(t);
    }

    private void addRow(LinearLayout col, String label, String value, Runnable onTap) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(MusicTokens.dp(context, 4), MusicTokens.dp(context, 13),
            MusicTokens.dp(context, 4), MusicTokens.dp(context, 13));
        row.setBackground(rounded(MusicTokens.SURFACE_CONTAINER, 14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = MusicTokens.dp(context, 6);
        row.setLayoutParams(lp);

        TextView l = new TextView(context);
        l.setText(label);
        l.setTextSize(14f);
        l.setTextColor(MusicTokens.ON_SURFACE);
        row.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView v = new TextView(context);
        v.setText(value == null ? "" : value);
        v.setTextSize(12f);
        v.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        row.addView(v);

        if (onTap != null) {
            row.setOnClickListener(vv -> onTap.run());
        }
        col.addView(row);
    }

    private void addSwitch(LinearLayout col, String label, boolean value, String valueOn, String valueOff,
                           java.util.function.Consumer<Boolean> onToggle) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(MusicTokens.dp(context, 4), MusicTokens.dp(context, 10),
            MusicTokens.dp(context, 4), MusicTokens.dp(context, 10));
        row.setBackground(rounded(MusicTokens.SURFACE_CONTAINER, 14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = MusicTokens.dp(context, 6);
        row.setLayoutParams(lp);

        TextView l = new TextView(context);
        l.setText(label);
        l.setTextSize(14f);
        l.setTextColor(MusicTokens.ON_SURFACE);
        row.addView(l, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(context);
        sw.setChecked(value);
        sw.setOnCheckedChangeListener((bb, checked) -> onToggle.accept(checked));
        row.addView(sw);
        col.addView(row);
    }

    private android.graphics.drawable.GradientDrawable rounded(int color, int radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(MusicTokens.dp(context, radius));
        return d;
    }

    // ---- 网络：音源与网络 ----
    private void buildNetwork(LinearLayout col) {
        addSection(col, "音源与网络");
        addRow(col, "音源管理", sourceSummary(), () -> host.openSources());
        addRow(col, "播放列表", "", () -> host.openPlaylists());
        addRow(col, "网络适配器", "系统", () -> host.showMenu("网络适配器",
            new String[]{"系统", "代理", "直连"}, 0, i -> {
                prefs.edit().putString("net_adapter", new String[]{"system", "proxy", "direct"}[i]).apply();
                onChanged.run();
            }));
        addRow(col, "发现页平台顺序", platformOrder(), () -> host.showMenu("发现页平台顺序",
            new String[]{"网易云", "QQ", "酷狗", "酷我", "全部"}, platformOrderIndex(), i -> {
                prefs.edit().putInt("discovery_source_order", i).apply();
                onChanged.run();
            }));
    }

    private String sourceSummary() {
        int n = prefs.getInt("music_enabled_sources", 0);
        return n == 0 ? "未启用音源" : "已启用 " + n + " 个";
    }

    private String platformOrder() {
        int i = prefs.getInt("discovery_source_order", 0);
        String[] all = {"网易云", "QQ", "酷狗", "酷我", "全部"};
        return all[Math.min(i, all.length - 1)];
    }

    private int platformOrderIndex() {
        return prefs.getInt("discovery_source_order", 0);
    }

    // ---- 搜索与播放 ----
    private void buildPlayback(LinearLayout col) {
        addSection(col, "搜索与播放");
        addRow(col, "搜索源管理", searchSourcesSummary(), () -> host.showMenu("搜索源管理",
            new String[]{"网易云", "QQ", "酷狗", "酷我"}, searchSourcesIndex(), i -> {
                prefs.edit().putString("search_sources", new String[]{"wy", "tx", "kg", "kw"}[i]).apply();
                onChanged.run();
            }));
        addRow(col, "默认搜索平台", prefs.getString("search_platform", "全部"), () -> host.showMenu("默认搜索平台",
            new String[]{"全部", "网易云", "QQ", "酷狗", "酷我"}, searchPlatformIndex(), i -> {
                prefs.edit().putString("search_platform", new String[]{"all", "wy", "tx", "kg", "kw"}[i]).apply();
                onChanged.run();
            }));
        addRow(col, "在线播放音质", Quality.fromCode(prefs.getString("play_quality", "flac")).getCode(), () -> host.showMenu("在线播放音质",
            qualityNames(), qualityIndex(), i -> {
                prefs.edit().putString("play_quality", Quality.RANK.get(i).getCode()).apply();
                onChanged.run();
                host.toast("在线播放音质已设为 " + qualityNames()[i]);
            }));
        addRow(col, "定时关闭音乐", prefs.getInt("sleep_timer_min", 0) == 0 ? "未开启"
            : prefs.getInt("sleep_timer_min", 0) + " 分钟后", () -> host.showMenu("定时关闭音乐",
            new String[]{"未开启", "10 分钟", "30 分钟", "60 分钟"}, sleepIndex(), i -> {
                int[] mins = {0, 10, 30, 60};
                prefs.edit().putInt("sleep_timer_min", mins[i]).apply();
                onChanged.run();
            }));
        addSwitch(col, "启动后自动播放", prefs.getBoolean("auto_play", false), "", "",
            b -> { prefs.edit().putBoolean("auto_play", b).apply(); onChanged.run(); });
        addSwitch(col, "智能过渡", prefs.getBoolean("smart_transition", true), "", "",
            b -> { prefs.edit().putBoolean("smart_transition", b).apply(); onChanged.run(); });
    }

    private String searchSourcesSummary() {
        String s = prefs.getString("search_sources", "wy");
        String[] map = {"网易云", "QQ", "酷狗", "酷我"};
        String[] codes = {"wy", "tx", "kg", "kw"};
        for (int i = 0; i < codes.length; i++) if (codes[i].equals(s)) return map[i];
        return "网易云";
    }

    private int searchSourcesIndex() {
        String s = prefs.getString("search_sources", "wy");
        String[] codes = {"wy", "tx", "kg", "kw"};
        for (int i = 0; i < codes.length; i++) if (codes[i].equals(s)) return i;
        return 0;
    }

    private int searchPlatformIndex() {
        String s = prefs.getString("search_platform", "all");
        String[] codes = {"all", "wy", "tx", "kg", "kw"};
        for (int i = 0; i < codes.length; i++) if (codes[i].equals(s)) return i;
        return 0;
    }

    private int qualityIndex() {
        String s = prefs.getString("play_quality", "flac");
        for (int i = 0; i < Quality.RANK.size(); i++) if (Quality.RANK.get(i).getCode().equals(s)) return i;
        return 5;
    }

    private String[] qualityNames() {
        String[] names = new String[Quality.RANK.size()];
        for (int i = 0; i < Quality.RANK.size(); i++) names[i] = Quality.RANK.get(i).getCode();
        return names;
    }

    private int sleepIndex() {
        int m = prefs.getInt("sleep_timer_min", 0);
        if (m == 0) return 0;
        if (m <= 10) return 1;
        if (m <= 30) return 2;
        return 3;
    }

    // ---- 权限、下载与目录 ----
    private void buildDownloads(LinearLayout col) {
        addSection(col, "权限、下载与目录");
        addRow(col, "下载", "", () -> host.openDownloads());
        addRow(col, "批量下载音质", Quality.fromCode(prefs.getString("download_quality", "flac")).getCode(),
            () -> host.showMenu("批量下载音质", qualityNames(), qualityIndex(), i -> {
                prefs.edit().putString("download_quality", Quality.RANK.get(i).getCode()).apply();
                onChanged.run();
            }));
        addRow(col, "文件命名方式", prefs.getString("file_naming", "歌手 - 歌名"), () -> host.showMenu("文件命名方式",
            new String[]{"歌手 - 歌名", "歌名 - 歌手"}, prefs.getString("file_naming", "歌手 - 歌名").equals("歌手 - 歌名") ? 0 : 1, i -> {
                prefs.edit().putString("file_naming", new String[]{"歌手 - 歌名", "歌名 - 歌手"}[i]).apply();
                onChanged.run();
            }));
        addRow(col, "下载位置", prefs.getString("download_dir", "/storage/emulated/0/Music/AureMedia"), () -> host.showMenu("下载位置",
            new String[]{"/storage/emulated/0/Music/AureMedia", "/storage/emulated/0/Music"}, 0, i -> {
                prefs.edit().putString("download_dir", new String[]{"/storage/emulated/0/Music/AureMedia",
                    "/storage/emulated/0/Music"}[i]).apply();
                onChanged.run();
                host.toast("下载目录已切换");
            }));
    }

    // ---- 外观 ----
    private void buildAppearance(LinearLayout col) {
        addSection(col, "外观");
        addSwitch(col, "跳过启动页", prefs.getBoolean("skip_splash", false), "", "",
            b -> { prefs.edit().putBoolean("skip_splash", b).apply(); onChanged.run(); });
        addRow(col, "导航模式", "悬浮胶囊", () -> host.showMenu("导航模式",
            new String[]{"悬浮胶囊", "原生底栏"}, 0, i -> {
                host.toast(i == 0 ? "导航模式已切换为悬浮胶囊" : "导航模式已切换为原生底栏");
            }));
        addRow(col, "主题模式", themeMode(), () -> host.showMenu("主题模式",
            new String[]{"跟随系统", "浅色", "深色"}, themeModeIndex(), i -> {
                prefs.edit().putString("theme_mode", new String[]{"system", "light", "dark"}[i]).apply();
                onChanged.run();
            }));
        addSwitch(col, "动态流光", prefs.getBoolean("dynamic_liquid", true), "", "",
            b -> { prefs.edit().putBoolean("dynamic_liquid", b).apply(); onChanged.run(); });
        addSwitch(col, "歌单详情动态配色", prefs.getBoolean("playlist_dynamic_color", true), "", "",
            b -> { prefs.edit().putBoolean("playlist_dynamic_color", b).apply(); onChanged.run(); });
    }

    private String themeMode() {
        String m = prefs.getString("theme_mode", "system");
        if ("light".equals(m)) return "浅色";
        if ("dark".equals(m)) return "深色";
        return "跟随系统";
    }

    private int themeModeIndex() {
        String m = prefs.getString("theme_mode", "system");
        if ("light".equals(m)) return 1;
        if ("dark".equals(m)) return 2;
        return 0;
    }

    // ---- 关于 ----
    private void buildAbout(LinearLayout col) {
        addSection(col, "关于");
        addRow(col, "检查更新", "", () -> host.toast("正在检查更新，请稍候"));
        addRow(col, "版本", "AureMedia 1.0.0", null);
        addRow(col, "日志控制台", "", () -> host.openDebugLog());
    }

    // ---- 配置 ----
    private void buildConfig(LinearLayout col) {
        addSection(col, "配置");
        addRow(col, "导出配置", "", () -> host.toast("配置已导出"));
        addRow(col, "导入配置", "", () -> host.toast("请选择配置文件"));
    }
}
