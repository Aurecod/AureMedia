package com.fongmi.android.tv.music;

import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.ActivityMusicBinding;
import com.fongmi.android.tv.music.model.MusicInfo;
import com.fongmi.android.tv.music.model.MusicSource;
import com.fongmi.android.tv.music.model.Quality;
import com.fongmi.android.tv.music.source.MusicSourceManager;
import com.fongmi.android.tv.music.source.MusicSourceMetadataParser;
import com.fongmi.android.tv.music.store.MusicSourceRecord;
import com.fongmi.android.tv.music.store.MusicSourceStore;
import com.fongmi.android.tv.music.play.MusicPlayer;
import com.fongmi.android.tv.music.ui.DiscoveryPage;
import com.fongmi.android.tv.music.ui.MiniPlayerBar;
import com.fongmi.android.tv.music.ui.FloatingNavBar;
import com.fongmi.android.tv.music.ui.LeaderboardCatalog;
import com.fongmi.android.tv.music.ui.MusicTokens;
import com.fongmi.android.tv.music.ui.SettingsPage;
import com.fongmi.android.tv.music.ui.SongsPage;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.ResUtil;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 音乐版块外壳 —— 对标 CyShineMusic AppShell 框架：
 * 底部悬浮胶囊导航（发现 / 歌曲 / 设置）+ 内容区切换 + 全局 SideNavController 侧栏。
 * 发现页 = 排行榜网格（LeaderboardsPage 对标）；设置页含音源管理（导入/初始化/启用）。
 */
public class MusicActivity extends BaseActivity {

    private ActivityMusicBinding mBinding;
    private SideNavController sideNav;
    private FloatingNavBar navBar;
    private MiniPlayerBar miniPlayer;
    /** ★ 发现页（内联搜索，返回键需先清搜索）。 */
    private DiscoveryPage discoveryPage;
    private android.widget.LinearLayout navTopTabs;
    private android.widget.TextView[] navTopLabels;
    private FrameLayout contentContainer;
    private SettingsPage activeSettingsPage;

    private MusicSourceManager manager;
    private MusicSourceStore store;
    private int currentTab = 0;
    /** ★ 是否正在展示搜索结果页（返回键需回发现页，而不是退桌面）。 */
    // 存储权限请求回调（设置页）
    private Runnable pendingAudioGranted, pendingAudioDenied;

    // 设置页（音源管理）状态
    private LinearLayout sourceList;
    private TextView statusText;
    private List<MusicSourceRecord> records = new ArrayList<>();

    private final ActivityResultLauncher<String[]> pickScript = registerForActivityResult(
        new ActivityResultContracts.OpenDocument(), this::onScriptPicked);

    private final ActivityResultLauncher<android.net.Uri> pickDownloadDir = registerForActivityResult(
        new ActivityResultContracts.OpenDocumentTree(), this::onDownloadDirPicked);

    private final ActivityResultLauncher<android.net.Uri> pickScanDir = registerForActivityResult(
        new ActivityResultContracts.OpenDocumentTree(), this::onScanDirPicked);

    @Override
    protected ViewBinding getBinding() {
        if (mBinding == null) {
            mBinding = ActivityMusicBinding.inflate(getLayoutInflater());
        }
        return mBinding;
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        // ★ 主题模式（theme_mode）：light/dark 两套 token，在构建任何 UI 前生效
        MusicTokens.applyThemeMode(com.fongmi.android.tv.music.store.MusicSettings.get(this).themeMode());
        // ★ 恢复上次播放队列（重启后歌单不丢；只恢复队列，不自动播放）
        try { com.fongmi.android.tv.music.play.MusicPlayer.get().restoreQueue(); } catch (Throwable ignored) { }
        manager = new MusicSourceManager();
        store = new MusicSourceStore(this);
        sideNav = SideNavController.attach(this, mBinding.getRoot(), mBinding.sideNavRoot.getRoot(), "music", id -> {
            if ("video".equals(id)) {
                finish();
            } else if ("read".equals(id)) {
                Notify.show("「阅读」版块待开发");
            }
        });
        mBinding.musicPlaceholder.setVisibility(View.GONE);
        contentContainer = mBinding.musicContent;

        // 底部悬浮胶囊导航（覆盖在内容区上方）：dock 宽=min(屏宽,360)，bar 高62，底距21
        boolean nativeNav = com.fongmi.android.tv.music.store.MusicSettings.get(this).nativeNav();
        navBar = new FloatingNavBar(this, this::switchTab);
        FrameLayout root = mBinding.getRoot();
        int screenW = ResUtil.getScreenWidth(this);
        int dockW = Math.min(screenW, MusicTokens.dp(this, MusicTokens.NAV_BAR_MAX_WIDTH));
        FrameLayout.LayoutParams navLp = new FrameLayout.LayoutParams(
            dockW, MusicTokens.dp(this, MusicTokens.NAV_BAR_HEIGHT),
            Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        navLp.bottomMargin = MusicTokens.dp(this, 21);
        root.addView(navBar, navLp);
        // ★ 导航模式（nav_mode）：floating=底部悬浮胶囊（原版默认）；native=顶部标签栏，隐藏底栏
        navBar.setVisibility(nativeNav ? View.GONE : View.VISIBLE);
        if (nativeNav) buildNativeTabRow();

        // ★ 悬浮 mini player：恒定位置，dock 上方（宽=dock-74，高 50，圆角胶囊）
        miniPlayer = new MiniPlayerBar(this, this::openPlayer);
        FrameLayout.LayoutParams miniLp = new FrameLayout.LayoutParams(
            dockW - MusicTokens.dp(this, 74), MusicTokens.dp(this, 50),
            Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        miniLp.bottomMargin = nativeNav
            ? MusicTokens.dp(this, 80)  // 原生底栏：mini player 上移到底栏上方
            : MusicTokens.dp(this, MusicTokens.NAV_BAR_HEIGHT + 29);
        root.addView(miniPlayer, miniLp);

        switchTab(0);

        com.fongmi.android.tv.music.store.MusicSettings ms =
            com.fongmi.android.tv.music.store.MusicSettings.get(this);
        // ★ 跳过启动页（skip_startup_screen）：开启则不显示音乐版块启动封面
        if (!ms.skipSplash()) {
            final View splash = new View(this);
            splash.setBackgroundColor(MusicTokens.SURFACE);
            mBinding.getRoot().addView(splash, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            new android.os.Handler(android.os.Looper.getMainLooper())
                .postDelayed(() -> splash.setVisibility(View.GONE), 1200);
        }

        // ★ 定时关闭（sleep_timer_min）+ 开机自动播放（auto_play_on_startup）
        com.fongmi.android.tv.music.play.MusicPlayer.get().startSleepTimer(ms.sleepTimerMinutes());
        if (ms.autoPlayOnStartup()) {
            new Thread(() -> {
                List<com.fongmi.android.tv.music.store.LocalSongScanner.LocalSong> local =
                    com.fongmi.android.tv.music.store.LocalSongScanner.scan(this);
                if (!local.isEmpty()) {
                    runOnUiThread(() -> {
                        com.fongmi.android.tv.music.store.LocalSongScanner.LocalSong s = local.get(0);
                        com.fongmi.android.tv.music.play.MusicPlayer.get().play(s.dataUri, null,
                            s.title == null || s.title.isEmpty() ? s.fileName : s.title,
                            s.artist == null || s.artist.isEmpty() ? "未知歌手" : s.artist);
                        startActivity(new Intent(MusicActivity.this, MusicPlayActivity.class));
                    });
                }
            }).start();
        }
    }

    @Override
    protected void initEvent() {
    }

    private int statusBarHeight() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : 0;
    }

    /** ★ native 导航模式：顶部标签栏（原版 AppNavigationMode.native）。 */    private void buildNativeTabRow() {
        navTopTabs = new android.widget.LinearLayout(this);
        navTopTabs.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        navTopTabs.setBackgroundColor(MusicTokens.SURFACE);
        navTopTabs.setPadding(0, statusBarHeight(), 0, 0);
        FrameLayout root = mBinding.getRoot();
        navTopLabels = new android.widget.TextView[3];
        String[] names = {"发现", "歌曲", "设置"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            android.widget.TextView label = new android.widget.TextView(this);
            label.setText(names[i]);
            label.setTextSize(15f);
            label.setGravity(android.view.Gravity.CENTER);
            label.setPadding(MusicTokens.dp(this, 20), MusicTokens.dp(this, 8),
                MusicTokens.dp(this, 20), MusicTokens.dp(this, 14));
            label.setOnClickListener(v -> switchTab(idx));
            navTopLabels[i] = label;
            navTopTabs.addView(label, new android.widget.LinearLayout.LayoutParams(0,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        root.addView(navTopTabs, new FrameLayout.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
    }

    private void switchTab(int index) {
        currentTab = index;
        navBar.setSelected(index);
        // ★ native 模式：顶部标签栏选中态（主色 + 加粗）
        if (navTopLabels != null) {
            for (int i = 0; i < navTopLabels.length; i++) {
                boolean sel = i == index;
                navTopLabels[i].setTextColor(sel ? MusicTokens.PRIMARY : MusicTokens.ON_SURFACE_VARIANT);
                navTopLabels[i].setTypeface(null, sel
                    ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            }
        }
        contentContainer.removeAllViews();
        if (index == 0) {
            // 发现 tab：DiscoveryPage 自带标题 + 平台菜单 + 搜索框 + 排行榜 + 精选歌单
            LinearLayout wrap = new LinearLayout(this);
            wrap.setOrientation(LinearLayout.VERTICAL);
            wrap.setBackgroundColor(MusicTokens.SURFACE);

            discoveryPage = new DiscoveryPage(this, this::openBoard, null, this::playMusic);
            DiscoveryPage page = discoveryPage;
            wrap.addView(page.build(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            contentContainer.addView(wrap, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else if (index == 1) {
            LinearLayout songsWrap = new LinearLayout(this);
            songsWrap.setOrientation(LinearLayout.VERTICAL);
            songsWrap.setBackgroundColor(MusicTokens.SURFACE);
            SongsPage songsPage = new SongsPage(this, song -> {
                // 本地歌曲：直接播放 content:// uri
                MusicPlayer.get().play(song.dataUri, null,
                    song.title == null || song.title.isEmpty() ? song.fileName : song.title,
                    song.artist == null || song.artist.isEmpty() ? "未知歌手" : song.artist);
                startActivity(new Intent(MusicActivity.this, MusicPlayActivity.class));
            }, this::showDownload);
            songsWrap.addView(songsPage.build(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            contentContainer.addView(songsWrap, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            activeSettingsPage = new SettingsPage(this, getSharedPreferences("music_prefs", MODE_PRIVATE),
                this::refreshSettings, new SettingsHost());
            contentContainer.addView(activeSettingsPage.build(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
    }

    private void refreshSettings() {
        // 设置变化后刷新（若设置页可见会由 onChanged 重建）
        // ★ 主题模式切换即时生效：重建前刷新 token（否则界面不换色）
        MusicTokens.applyThemeMode(
            com.fongmi.android.tv.music.store.MusicSettings.get(this).themeMode());
        if (currentTab == 2) {
            contentContainer.removeAllViews();
            activeSettingsPage = new SettingsPage(this, getSharedPreferences("music_prefs", MODE_PRIVATE),
                this::refreshSettings, new SettingsHost());
            contentContainer.addView(activeSettingsPage.build(), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
    }

    /**
     * ★ 打开播放页。
     *
     * 注意：**不要用共享元素转场**（makeSceneTransitionAnimation + "player_cover"）。
     * 播放页封面在 ViewPager2 里，启动时尚未布局/可能为空，共享元素在部分机型
     * （实测 realme RMX3823 / Android 16）会直接崩溃。改用普通淡入转场。
     */
    private void openPlayer() {
        Intent intent = new Intent(this, MusicPlayActivity.class);
        try {
            startActivity(intent);
            overridePendingTransition(com.fongmi.android.tv.R.anim.fade_in,
                com.fongmi.android.tv.R.anim.fade_out);
        } catch (Throwable e) {
            com.fongmi.android.tv.music.MusicDiag.playbackError(
                "open player failed: " + e);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        // ★ SAF 目录选择结果转给设置页
        if (activeSettingsPage != null
            && activeSettingsPage.handleActivityResult(requestCode, resultCode, data)) {
            return;
        }
    }

    /** ★ 双击返回退桌面窗口（对齐栖弦 _doubleBackExitWindow）。 */
    private static final long DOUBLE_BACK_WINDOW_MS = 2000L;
    private long lastBackMs = 0L;
    private android.widget.Toast doubleBackToast;

    @Override
    public void onBackPressed() {
        // 设置页子页时：系统返回键回概览，不退出
        if (currentTab == 2 && activeSettingsPage != null && activeSettingsPage.handleBack()) {
            return;
        }
        // ★ 搜索态：返回键先清搜索回发现（栖弦清空就地回发现），不退出 App
        if (currentTab == 0 && discoveryPage != null && discoveryPage.handleBack()) {
                return;
        }
        // ★ 双击返回退桌面（对齐栖弦 app_shell.dart:469-476）：
        //   2s 内再按一次 → 退到桌面；否则 Toast 提示
        long now = System.currentTimeMillis();
        if (now - lastBackMs < DOUBLE_BACK_WINDOW_MS) {
            if (doubleBackToast != null) doubleBackToast.cancel();
            lastBackMs = 0L;
            super.onBackPressed();
            return;
        }
        lastBackMs = now;
        if (doubleBackToast != null) doubleBackToast.cancel();
        doubleBackToast = android.widget.Toast.makeText(
            this, "再次点击返回键切换到桌面", android.widget.Toast.LENGTH_SHORT);
        doubleBackToast.show();
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            if (doubleBackToast != null) {
                doubleBackToast.cancel();
                doubleBackToast = null;
            }
        }, DOUBLE_BACK_WINDOW_MS);
    }

    /** SettingsPage 宿主实现（子页跳转 / 菜单 / toast）。 */
    private class SettingsHost implements SettingsPage.SettingsHost {
        @Override public void openSources() {
            // 音源管理：当前设置页即含音源管理，跳到音源 tab 逻辑 —— 打开独立页
            startActivity(new Intent(MusicActivity.this, com.fongmi.android.tv.music.MusicSourceManageActivity.class));
        }
        @Override public void openWebDav() {
            startActivity(new Intent(MusicActivity.this, com.fongmi.android.tv.music.WebDavSyncActivity.class));
        }

        @Override public void openEqualizer() {
            startActivity(new Intent(MusicActivity.this, com.fongmi.android.tv.music.EqualizerActivity.class));
        }

        @Override public void pickDownloadDir() {
            pickDownloadDir.launch(null);
        }

        @Override public void pickMusicScanDir() {
            // 原版：SafStorage.pickDirectory(writable:false) 选本地扫描文件夹
            pickScanDir.launch(null);
        }

        @Override public void openFileBrowser(String title, boolean writable) {
            // U盘浏览：SAF 目录选择（与下载位置同通道）
            pickDownloadDir.launch(null);
        }
        @Override public void openPlaylists() {
            startActivity(new Intent(MusicActivity.this, PlaylistManagementActivity.class));
        }
        @Override public void openDownloads() {
            startActivity(new Intent(MusicActivity.this, DownloadActivity.class));
        }
        @Override public void openDebugLog() {
            startActivity(new Intent(MusicActivity.this, DebugLogActivity.class));
        }
        @Override public void showMenu(String title, String[] options, int selected,
                                       java.util.function.Consumer<Integer> onPick) {
            new android.app.AlertDialog.Builder(MusicActivity.this)
                .setTitle(title)
                .setItems(options, (d, which) -> onPick.accept(which))
                .show();
        }
        @Override public void showMenuAt(android.view.View anchor, String title, String[] options, int selected,
                                         java.util.function.Consumer<Integer> onPick) {
            // 原版：行尾锚点 PopupMenu，选中带勾，点即生效
            android.widget.PopupMenu pm = new android.widget.PopupMenu(MusicActivity.this, anchor);
            for (int i = 0; i < options.length; i++) {
                android.view.MenuItem item = pm.getMenu().add(0, i, 0, options[i]);
                if (i == selected) item.setCheckable(true).setChecked(true);
            }
            pm.setOnMenuItemClickListener(item -> {
                onPick.accept(item.getItemId());
                return true;
            });
            pm.show();
        }
        @Override public void showSourceOrderSheet(String[] codes, String[] names,
                                                   java.util.function.Consumer<String[]> onPick) {
            // 原版：底部 sheet，拖拽排序 6 平台，完成按钮
            final String[] result = codes.clone();
            final String[] labels = names.clone();
            android.widget.LinearLayout sheet = new android.widget.LinearLayout(MusicActivity.this);
            sheet.setOrientation(android.widget.LinearLayout.VERTICAL);
            int pad = (int) (getResources().getDisplayMetrics().density * 16);
            sheet.setPadding(pad, pad, pad, pad);
            android.widget.TextView title = new android.widget.TextView(MusicActivity.this);
            title.setText("发现页平台顺序");
            title.setTextSize(18f);
            title.setTextColor(com.fongmi.android.tv.music.ui.MusicTokens.ON_SURFACE);
            sheet.addView(title);
            final android.widget.ListView list = new android.widget.ListView(MusicActivity.this);
            list.setAdapter(new android.widget.ArrayAdapter<>(MusicActivity.this,
                android.R.layout.simple_list_item_1, labels));
            list.setOnItemLongClickListener((parent, v, pos, id) -> true);
            // 上/下移按钮行（拖拽在列表交互有限，提供显式排序控件）
            android.widget.LinearLayout btnRow = new android.widget.LinearLayout(MusicActivity.this);
            btnRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            btnRow.setGravity(android.view.Gravity.CENTER);
            android.widget.Button up = new android.widget.Button(MusicActivity.this);
            up.setText("上移");
            up.setOnClickListener(v -> {
                int pos = list.getCheckedItemPosition();
                if (pos > 0) {
                    String t = labels[pos]; labels[pos] = labels[pos - 1]; labels[pos - 1] = t;
                    String c = result[pos]; result[pos] = result[pos - 1]; result[pos - 1] = c;
                    ((android.widget.ArrayAdapter) list.getAdapter()).notifyDataSetChanged();
                    list.setItemChecked(pos - 1, true);
                }
            });
            android.widget.Button down = new android.widget.Button(MusicActivity.this);
            down.setText("下移");
            down.setOnClickListener(v -> {
                int pos = list.getCheckedItemPosition();
                if (pos >= 0 && pos < labels.length - 1) {
                    String t = labels[pos]; labels[pos] = labels[pos + 1]; labels[pos + 1] = t;
                    String c = result[pos]; result[pos] = result[pos + 1]; result[pos + 1] = c;
                    ((android.widget.ArrayAdapter) list.getAdapter()).notifyDataSetChanged();
                    list.setItemChecked(pos + 1, true);
                }
            });
            android.widget.Button done = new android.widget.Button(MusicActivity.this);
            done.setText("完成");
            final android.app.Dialog dialog = new android.app.Dialog(MusicActivity.this);
            done.setOnClickListener(v -> {
                onPick.accept(result.clone());
                dialog.dismiss();
            });
            btnRow.addView(up); btnRow.addView(down); btnRow.addView(done);
            sheet.addView(list, new android.widget.LinearLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            sheet.addView(btnRow);
            dialog.setContentView(sheet);
            android.view.Window w = dialog.getWindow();
            if (w != null) { w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(
                com.fongmi.android.tv.music.ui.MusicTokens.SURFACE)); }
            dialog.show();
            list.setChoiceMode(android.widget.ListView.CHOICE_MODE_SINGLE);
            list.setItemChecked(0, true);
        }
        @Override public void showMultiSelect(String title, String[] options, int[] selectedFlags,
                                       java.util.function.Consumer<int[]> onPick) {
            final boolean[] checked = new boolean[options.length];
            for (int i = 0; i < options.length; i++) checked[i] = selectedFlags[i] > 0;
            new android.app.AlertDialog.Builder(MusicActivity.this)
                .setTitle(title)
                .setMultiChoiceItems(options, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("确定", (d, w) -> {
                    int[] flags = new int[options.length];
                    for (int i = 0; i < options.length; i++) flags[i] = checked[i] ? 1 : 0;
                    onPick.accept(flags);
                })
                .setNegativeButton("取消", null)
                .show();
        }
        @Override public void showLogCategories() {
            // 对齐现有 DebugLogStore 分类体系（catvod）
            com.github.catvod.crawler.diagnostics.DiagnosticCategories.Category[] cats =
                com.github.catvod.crawler.diagnostics.DiagnosticCategories.Category.values();
            String[] labels = new String[cats.length + 1];
            int[] codes = new int[cats.length + 1];
            boolean[] checked = new boolean[cats.length + 1];
            for (int i = 0; i < cats.length; i++) {
                labels[i] = cats[i].title;
                checked[i] = com.github.catvod.crawler.DebugLogStore.categoryEnabled(cats[i]);
            }
            labels[cats.length] = "全部开启/关闭";
            checked[cats.length] = com.github.catvod.crawler.DebugLogStore.categories() ==
                com.github.catvod.crawler.diagnostics.DiagnosticCategories.ALL;
            new android.app.AlertDialog.Builder(MusicActivity.this)
                .setTitle("记录分类")
                .setMultiChoiceItems(labels, checked, (d, which, isChecked) -> checked[which] = isChecked)
                .setPositiveButton("确定", (d, w) -> {
                    for (int i = 0; i < cats.length; i++) {
                        com.github.catvod.crawler.DebugLogStore.setCategory(cats[i], checked[i]);
                    }
                    if (checked[cats.length]) {
                        for (com.github.catvod.crawler.diagnostics.DiagnosticCategories.Category c : cats) {
                            com.github.catvod.crawler.DebugLogStore.setCategory(c, true);
                        }
                    }
                    refreshSettings();
                })
                .setNegativeButton("取消", null)
                .show();
        }
        @Override public void showSwitch(String label, boolean value,
                                         java.util.function.Consumer<Boolean> onToggle) {
            new android.app.AlertDialog.Builder(MusicActivity.this)
                .setTitle(label)
                .setMessage(value ? "开启？" : "关闭？")
                .setPositiveButton("确定", (d, w) -> onToggle.accept(!value))
                .setNegativeButton("取消", null)
                .show();
        }
        @Override public void toast(String message) {
            com.fongmi.android.tv.utils.Notify.show(message);
        }
        @Override public boolean hasAudioPermission() {
            try {
                if (android.os.Build.VERSION.SDK_INT >= 33) {
                    return checkSelfPermission(android.Manifest.permission.READ_MEDIA_AUDIO)
                        == android.content.pm.PackageManager.PERMISSION_GRANTED;
                }
                return checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                    == android.content.pm.PackageManager.PERMISSION_GRANTED;
            } catch (Throwable e) { return false; }
        }
        @Override public void requestAudioPermission(Runnable onGranted, Runnable onDenied) {
            final String p = android.os.Build.VERSION.SDK_INT >= 33
                ? android.Manifest.permission.READ_MEDIA_AUDIO
                : android.Manifest.permission.READ_EXTERNAL_STORAGE;
            requestPermissions(new String[]{p}, 1001);
            // 结果在 onRequestPermissionsResult 里分派
            pendingAudioGranted = onGranted;
            pendingAudioDenied = onDenied;
        }
        @Override public boolean hasAllFilesPermission() {
            try {
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    return android.os.Environment.isExternalStorageManager();
                }
                return checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)
                    == android.content.pm.PackageManager.PERMISSION_GRANTED;
            } catch (Throwable e) { return false; }
        }
        @Override public void openAllFilesSettings() {
            try {
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    Intent i = new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                    i.setData(android.net.Uri.parse("package:" + getPackageName()));
                    startActivity(i);
                } else {
                    Intent i = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                    i.setData(android.net.Uri.parse("package:" + getPackageName()));
                    startActivity(i);
                }
            } catch (Throwable e) { toast("请在系统设置中授予存储权限"); }
        }
        @Override public void checkForUpdate() {
            toast("正在检查更新，请稍候");
            new Thread(() -> {
                try {
                    java.net.URL url = new java.net.URL("https://api.github.com/repos/Aurecod/AureMedia/releases/latest");
                    java.net.HttpURLConnection c = (java.net.HttpURLConnection) url.openConnection();
                    c.setConnectTimeout(8000); c.setReadTimeout(8000);
                    c.setRequestProperty("Accept", "application/vnd.github+json");
                    c.setRequestProperty("User-Agent", "AureMedia");
                    java.io.BufferedReader r = new java.io.BufferedReader(
                        new java.io.InputStreamReader(c.getInputStream()));
                    StringBuilder sb = new StringBuilder(); String line;
                    while ((line = r.readLine()) != null) sb.append(line);
                    org.json.JSONObject o = new org.json.JSONObject(sb.toString());
                    String tag = o.optString("tag_name", "");
                    String cur = com.fongmi.android.tv.BuildConfig.VERSION_NAME;
                    runOnUiThread(() -> {
                        if (!tag.isEmpty() && !tag.equalsIgnoreCase("v" + cur)) {
                            String body = "最新版本：" + tag + "\n" + o.optString("name", "");
                            new android.app.AlertDialog.Builder(MusicActivity.this)
                                .setTitle("发现新版本")
                                .setMessage(body)
                                .setPositiveButton("前往下载", (d, w) -> {
                                    try { startActivity(new Intent(Intent.ACTION_VIEW,
                                        android.net.Uri.parse(o.optString("html_url", "https://github.com/Aurecod/AureMedia/releases")))); }
                                    catch (Throwable e) { }
                                })
                                .setNegativeButton("取消", null)
                                .show();
                        } else {
                            toast("未发现可用更新");
                        }
                    });
                } catch (Throwable e) {
                    runOnUiThread(() -> toast("检查更新失败，请稍后重试"));
                }
            }).start();
        }
    }

    private void showDownload() {
        startActivity(new Intent(this, DownloadActivity.class));
    }

    private void playMusic(MusicInfo music) {
        // ★ 统一走 MusicPlayback 回退链（质量降级 × 多源，对齐原版 useFirstAvailable）
        com.fongmi.android.tv.music.play.MusicPlayback.play(this, music, () ->
            startActivity(new Intent(MusicActivity.this, MusicPlayActivity.class)));
    }

    private Map<String, String> headersFor(MusicSource source) {
        Map<String, String> headers = new java.util.HashMap<>();
        switch (source) {
            case WY: headers.put("Referer", "https://music.163.com/"); break;
            case TX: headers.put("Referer", "https://y.qq.com/"); break;
            case KW: headers.put("Referer", "http://www.kuwo.cn/"); break;
            case KG: headers.put("Referer", "http://www.kugou.com/"); break;
            default: break;
        }
        return headers;
    }

    private void openBoard(LeaderboardCatalog.Board board) {
        Intent intent = new Intent(this, LeaderboardDetailActivity.class);
        intent.putExtra("boardId", board.boardId);
        intent.putExtra("boardName", board.name);
        intent.putExtra("source", board.source);
        startActivity(intent);
    }

    // ---- 设置页：音源管理（导入/列表/初始化/启用）----

    private View buildSettingsPage() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(20), dp(24), dp(20), dp(160));
        column.setBackgroundColor(MusicTokens.SURFACE);

        // 播放列表入口
        TextView playlistTitle = text("播放列表", 20, MusicTokens.ON_SURFACE);
        column.addView(playlistTitle);
        Button playlistBtn = button("管理播放列表", v ->
            startActivity(new Intent(this, PlaylistManagementActivity.class)));
        column.addView(playlistBtn);
        TextView divider = text("──────", 14, 0xFF3A3A3C);
        divider.setPadding(0, dp(20), 0, dp(8));
        column.addView(divider);

        TextView title = text("音乐音源（lx-music 脚本）", 20, MusicTokens.ON_SURFACE);
        column.addView(title);

        statusText = text("", 13, MusicTokens.ON_SURFACE_VARIANT);
        statusText.setPadding(0, dp(8), 0, dp(8));
        column.addView(statusText);

        sourceList = new LinearLayout(this);
        sourceList.setOrientation(LinearLayout.VERTICAL);
        column.addView(sourceList);

        Button importBtn = button("＋ 导入音源（本地文件）", v -> pickScript.launch(
            new String[]{"application/javascript", "text/javascript", "text/plain", "*/*"}));
        column.addView(importBtn);

        scroll.addView(column);
        refreshSources();
        return scroll;
    }

    private void refreshSources() {
        records = store.load();
        List<String> enabledIds = store.enabledIds();
        if (sourceList == null) return;
        sourceList.removeAllViews();
        if (records.isEmpty()) {
            TextView empty = text("尚未导入音源。\n点击下方按钮从本地文件导入 lx-music 音源脚本。", 14, 0xFF8A8A8E);
            sourceList.addView(empty);
        } else {
            for (MusicSourceRecord record : records) {
                sourceList.addView(buildSourceRow(record, enabledIds.contains(record.id)));
            }
        }
    }

    private View buildSourceRow(MusicSourceRecord record, boolean enabled) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(10), 0, dp(10));

        LinearLayout infoCol = new LinearLayout(this);
        infoCol.setOrientation(LinearLayout.VERTICAL);
        infoCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView name = text(record.name + (enabled ? "  ✓启用" : "  ○停用"), 15, MusicTokens.ON_SURFACE);
        infoCol.addView(name);

        String caps = capabilitiesSummary(record);
        TextView cap = text(caps, 12, MusicTokens.ON_SURFACE_VARIANT);
        cap.setPadding(0, dp(2), 0, 0);
        infoCol.addView(cap);

        row.addView(infoCol);

        Button initBtn = button("初始化", v -> testInit(record));
        row.addView(initBtn);

        Button toggleBtn = button(enabled ? "停用" : "启用", v -> toggleEnable(record.id, enabled));
        row.addView(toggleBtn);

        return row;
    }

    private String capabilitiesSummary(MusicSourceRecord record) {
        if (record.capabilities.isEmpty()) {
            return "未初始化，点击「初始化」验证";
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<MusicSource, List<Quality>> e : record.capabilities.entrySet()) {
            if (sb.length() > 0) sb.append("  ");
            sb.append(e.getKey().getLabel()).append(":");
            List<Quality> q = e.getValue();
            for (int i = 0; i < q.size(); i++) {
                if (i > 0) sb.append("/");
                sb.append(q.get(i).getCode());
            }
        }
        return sb.toString();
    }

    private void testInit(MusicSourceRecord record) {
        statusText.setText("正在初始化「" + record.name + "」…");
        manager.load(record.id, record.name, record.description, record.author,
            record.homepage, record.version, record.runtimeKey(), record.script,
            new MusicSourceManager.Callback<Map<String, Object>>() {
                @Override
                public void onResult(Map<String, Object> value) {
                    // ★ 与 MusicSourceManageActivity 相同修复：refreshSources() 重载 records（新对象），
                    //   参数 record 可能是已脱离列表的旧对象，直接改它再 saveRecords() 会导致
                    //   capabilities 永远不落盘 → supports() false → 播放提示"请先在设置页导入并启用"。
                    //   必须按 id 重新在 records 里找到当前对象更新并保存。
                    MusicSourceRecord current = findRecord(record.id);
                    if (current == null) {
                        records = store.load();
                        current = findRecord(record.id);
                    }
                    if (current == null) {
                        current = record;
                        records.add(record);
                    }
                    current.capabilities = MusicSourceRecord.parseRuntimeCapabilities(value);
                    current.lastError = null;
                    current.updatedAt = System.currentTimeMillis();
                    saveRecords();
                    statusText.setText("初始化成功：" + capabilitiesSummary(current));
                    refreshSources();
                }

                @Override
                public void onError(String code, String message) {
                    MusicSourceRecord current = findRecord(record.id);
                    if (current == null) {
                        records = store.load();
                        current = findRecord(record.id);
                    }
                    if (current == null) {
                        current = record;
                        records.add(record);
                    }
                    current.lastError = message;
                    statusText.setText("初始化失败：" + message);
                    saveRecords();
                }
            });
    }

    private void toggleEnable(String id, boolean currentlyEnabled) {
        List<String> enabledIds = new ArrayList<>(store.enabledIds());
        if (currentlyEnabled) {
            enabledIds.remove(id);
        } else {
            if (enabledIds.size() >= MusicSourceStore.MAX_ENABLED) {
                Notify.show("最多同时启用 " + MusicSourceStore.MAX_ENABLED + " 个音源");
                return;
            }
            if (!enabledIds.contains(id)) enabledIds.add(id);
        }
        store.saveEnabled(enabledIds);
        refreshSources();
    }

    /** 按 id 查 record（records 是 Activity 字段，refreshSources 会重载）。 */
    private MusicSourceRecord findRecord(String id) {
        for (MusicSourceRecord r : records) {
            if (r.id != null && r.id.equals(id)) return r;
        }
        return null;
    }

    private void onDownloadDirPicked(android.net.Uri uri) {
        if (uri == null) return; // 取消
        // ★ 必须保存原始 SAF tree URI（content://...），不能用 resolveLocalRoot 解析成绝对路径！
        //   普通应用对 /storage/emulated/0/... 无写权限；下载端用 DocumentsContract.createDocument
        //   在树 URI 下真正建文件，才能落到所选目录。解析成绝对路径只会回退到私有目录。
        // ★ takePersistableUriPermission：重启后仍保有该目录读写权限（OpenDocumentTree 不会自动持久化）。
        try {
            getContentResolver().takePersistableUriPermission(uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    | android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (Exception ignored) { }
        getSharedPreferences("music_prefs", MODE_PRIVATE).edit()
            .putString("download_dir", uri.toString()).apply();
        com.fongmi.android.tv.utils.Notify.show("下载目录已切换");
        refreshSettings();
    }

    /** ★ 音乐扫描文件夹选择结果：解析本地根路径后追加到 local_music_dirs。 */
    private void onScanDirPicked(android.net.Uri uri) {
        if (uri == null) return; // 取消
        String root = resolveLocalRoot(uri);
        if (root == null || root.isEmpty()) {
            com.fongmi.android.tv.utils.Notify.show("请选择内部存储、SD卡或U盘中的本地文件夹");
            return;
        }
        android.content.SharedPreferences prefs = getSharedPreferences("music_prefs", MODE_PRIVATE);
        String old = prefs.getString("local_music_dirs", null);
        java.util.ArrayList<String> list = new java.util.ArrayList<>();
        if (old != null) for (String s : old.split("\\|")) if (!s.trim().isEmpty()) list.add(s.trim());
        if (!list.contains(root)) list.add(root);
        prefs.edit().putString("local_music_dirs", String.join("|", list)).apply();
        com.fongmi.android.tv.utils.Notify.show("已添加扫描文件夹");
        refreshSettings();
    }

    /**
     * SAF tree URI → 真实本地根路径。
     * SAF documentId：primary:Music/songs → /storage/emulated/0/Music/songs；
     * 挂载盘（1234-5678:Music）→ /storage/1234-5678/Music；
     * 拿不到时回退 tree URI 自身（仍可在目录列表展示）。
     */
    private static String resolveLocalRoot(android.net.Uri treeUri) {
        String path = treeUri.getPath();
        String doc = path == null ? null : path.replaceFirst("^/", "");
        if (doc != null && doc.contains(":")) {
            String[] sp = doc.split(":", 2);
            String volume = sp[0];
            String sub = sp[1];
            String base = volume.equals("primary")
                ? "/storage/emulated/0"
                : "/storage/" + volume;
            if (sub.startsWith("/")) return base + sub;
            if (!sub.isEmpty()) return base + "/" + sub;
            return base;
        }
        return path == null ? treeUri.toString() : path;
    }

    /** 在线播放音质（play_quality → Quality；highest 用 meta 最佳）。 */
    private Quality qualityFor(MusicInfo music) {
        String q = com.fongmi.android.tv.music.store.MusicSettings.get(this).playQuality();
        Quality preferred = null;
        switch (q == null ? "highest" : q) {
            case "hires": preferred = Quality.HIRES; break;
            case "flac": preferred = Quality.FLAC; break;
            case "320k": preferred = Quality.K320; break;
            case "128k": preferred = Quality.K128; break;
            default: break; // highest → meta 最佳
        }
        if (preferred == null) return music.meta == null || music.meta.bestQuality() == null
            ? Quality.K128 : music.meta.bestQuality();
        // 有 meta 时：请求档位若不可用则向下兼容；无 meta 直接用请求档位
        if (music.meta != null && music.meta.bestQuality() != null) return preferred;
        return preferred;
    }

    private void onScriptPicked(Uri uri) {
        if (uri == null) return; // 取消
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IllegalStateException("无法读取文件");
            BufferedReader reader = new BufferedReader(
                new InputStreamReader(input, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            char[] buffer = new char[8192];
            int count;
            while ((count = reader.read(buffer)) > 0) {
                sb.append(buffer, 0, count);
                if (sb.length() > 400 * 1024) {
                    Notify.show("脚本超过 400KB，已截断");
                    break;
                }
            }
            importScript(sb.toString(), uri);
        } catch (Exception e) {
            Notify.show("导入失败：" + e.getMessage());
        }
    }

    private void importScript(String script, Uri uri) {
        if (script == null || script.trim().isEmpty()) {
            Notify.show("脚本为空");
            return;
        }
        if (script.length() < 50) {
            Notify.show("内容太短，可能不是音源脚本");
            return;
        }
        Map<String, String> meta = MusicSourceMetadataParser.parse(script);
        String fileName = uri.getLastPathSegment() == null ? "" : uri.getLastPathSegment();
        String baseName = fileName.replaceFirst("\\.[^.]+$", "");
        String name = meta.getOrDefault("name", baseName.isEmpty() ? "未命名音源" : baseName);

        MusicSourceRecord record = new MusicSourceRecord();
        record.id = "source_" + System.currentTimeMillis();
        record.name = name;
        record.description = meta.getOrDefault("description", "");
        record.author = meta.getOrDefault("author", "");
        record.homepage = meta.getOrDefault("homepage", "");
        record.version = meta.getOrDefault("version", "");
        record.origin = uri.toString();
        record.importedAt = System.currentTimeMillis();
        record.updatedAt = System.currentTimeMillis();
        record.script = script;

        records.add(record);
        saveRecords();
        List<String> enabledIds = new ArrayList<>(store.enabledIds());
        if (enabledIds.size() < MusicSourceStore.MAX_ENABLED && !enabledIds.contains(record.id)) {
            enabledIds.add(record.id);
            store.saveEnabled(enabledIds);
        }
        statusText.setText("已导入「" + name + "」，点击「初始化」验证");
        refreshSources();
        testInit(record);
    }

    private void saveRecords() {
        store.save(records, store.enabledIds());
    }

    // ---- 视图工厂 ----

    private TextView text(String str, float sp, int color) {
        TextView tv = new TextView(this);
        tv.setText(str);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        return tv;
    }

    private Button button(String str, View.OnClickListener listener) {
        Button btn = new Button(this);
        btn.setText(str);
        btn.setTextColor(Color.WHITE);
        btn.setBackgroundColor(MusicTokens.SURFACE_HIGH);
        btn.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, dp(44));
        lp.setMargins(0, dp(6), dp(8), dp(6));
        btn.setLayoutParams(lp);
        return btn;
    }

    private int dp(int value) {
        return ResUtil.dp2px(value);
    }

    @Override
    protected void onBackInvoked() {
        if (sideNav != null) {
            if (sideNav.isVisible()) {
                finish();
                return;
            }
            sideNav.show();
            return;
        }
        finish();
    }

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        if (sideNav != null && sideNav.handleTouch(ev)) return true;
        return super.dispatchTouchEvent(ev);
    }

    @Override
    protected void onDestroy() {
        if (manager != null) manager.dispose();
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 1001) {
            boolean granted = grantResults.length > 0 && grantResults[0]
                == android.content.pm.PackageManager.PERMISSION_GRANTED;
            if (granted && pendingAudioGranted != null) pendingAudioGranted.run();
            else if (pendingAudioDenied != null) pendingAudioDenied.run();
            pendingAudioGranted = null; pendingAudioDenied = null;
        }
    }
}
