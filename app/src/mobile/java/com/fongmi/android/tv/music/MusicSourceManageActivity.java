package com.fongmi.android.tv.music;

import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.ActivityMusicSourcesBinding;
import com.fongmi.android.tv.music.model.MusicSource;
import com.fongmi.android.tv.music.model.Quality;
import com.fongmi.android.tv.music.source.MusicSourceManager;
import com.fongmi.android.tv.music.source.MusicSourceMetadataParser;
import com.fongmi.android.tv.music.store.MusicSourceRecord;
import com.fongmi.android.tv.music.store.MusicSourceStore;
import com.fongmi.android.tv.music.ui.MusicTokens;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.Notify;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * ★ 音源管理页（对标 CyShineMusic /settings/sources）：导入 / 初始化 / 启用 / 停用。
 */
public class MusicSourceManageActivity extends BaseActivity {
    private ActivityMusicSourcesBinding mBinding;
    private MusicSourceManager manager;
    private MusicSourceStore store;
    private LinearLayout sourceList;
    private TextView statusText;
    private List<MusicSourceRecord> records = new ArrayList<>();

    private final ActivityResultLauncher<String[]> pickScript = registerForActivityResult(
        new ActivityResultContracts.OpenDocument(), this::onScriptPicked);

    @Override
    protected ViewBinding getBinding() {
        if (mBinding == null) mBinding = ActivityMusicSourcesBinding.inflate(getLayoutInflater());
        return mBinding;
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        manager = new MusicSourceManager();
        store = new MusicSourceStore(this);
        build();
    }

    @Override
    protected void initEvent() {
    }

    private int statusBarHeight() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : 0;
    }

    private void build() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(MusicTokens.SURFACE);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(MusicTokens.dp(this, 16), MusicTokens.dp(this, 16) + statusBarHeight(),
            MusicTokens.dp(this, 16), MusicTokens.dp(this, 160));
        scroll.addView(column);

        // 顶部导入工具栏（对齐原版 _ImportToolbar：本地导入 + URL 导入 两按钮并排 48dp）
        LinearLayout importBar = new LinearLayout(this);
        importBar.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, MusicTokens.dp(this, 48));
        importBar.setLayoutParams(barLp);
        column.addView(importBar);

        Button localBtn = button("本地导入", v -> pickScript.launch(
            new String[]{"application/javascript", "text/javascript", "text/plain", "*/*"}));
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        localBtn.setLayoutParams(btnLp);
        importBar.addView(localBtn);

        Button urlBtn = button("URL 导入", v -> importUrlDialog());
        LinearLayout.LayoutParams urlLp = new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        urlLp.setMargins(MusicTokens.dp(this, 10), 0, 0, 0);
        urlBtn.setLayoutParams(urlLp);
        importBar.addView(urlBtn);

        // 已导入音源标题行（对齐原版：标题 + 右侧「已启用 n/5」）
        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setPadding(0, MusicTokens.dp(this, 22), 0, MusicTokens.dp(this, 10));
        TextView headerTitle = text("已导入音源", 16, MusicTokens.ON_SURFACE);
        headerTitle.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        headerRow.addView(headerTitle);
        statusText = text("", 13, MusicTokens.ON_SURFACE_VARIANT);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        statusText.setGravity(android.view.Gravity.END);
        statusText.setLayoutParams(stLp);
        headerRow.addView(statusText);
        column.addView(headerRow);

        sourceList = new LinearLayout(this);
        sourceList.setOrientation(LinearLayout.VERTICAL);
        column.addView(sourceList);

        mBinding.root.removeAllViews();
        mBinding.root.addView(scroll, new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        refreshSources();
    }

    private void refreshSources() {
        records = store.load();
        List<String> enabledIds = store.enabledIds();
        if (sourceList == null) return;
        sourceList.removeAllViews();
        // 「已启用 n/5」计数（对齐原版 上限 5）
        if (statusText != null) {
            statusText.setText("已启用 " + enabledIds.size() + "/" + MusicSourceStore.MAX_ENABLED + " · 首选："
                + (enabledIds.isEmpty() ? "无" : nameOf(enabledIds.get(0))));
        }
        if (records.isEmpty()) {
            TextView empty = text("尚未导入音源。\n点击下方按钮从本地文件导入 lx-music 音源脚本。",
                14, 0xFF8A8A8E);
            sourceList.addView(empty);
        } else {
            for (MusicSourceRecord record : records) {
                sourceList.addView(buildSourceRow(record, enabledIds.contains(record.id)));
            }
        }
    }

    private String nameOf(String id) {
        for (MusicSourceRecord r : records) if (r.id != null && r.id.equals(id)) return r.name;
        return id;
    }

    private View buildSourceRow(MusicSourceRecord record, boolean enabled) {
        List<String> enabledIds = store.enabledIds();
        int priority = enabled ? enabledIds.indexOf(record.id) + 1 : 0;

        // 卡片容器：圆角 20 + surfaceContainerLow（对齐原版 MusicSourceCard）
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setPadding(MusicTokens.dp(this, 14), MusicTokens.dp(this, 10),
            MusicTokens.dp(this, 14), MusicTokens.dp(this, 10));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(MusicTokens.SURFACE_CONTAINER);
        bg.setCornerRadius(MusicTokens.dp(this, 20));
        bg.setStroke(MusicTokens.dp(this, 1), 0x1AFFFFFF);
        card.setBackground(bg);
        card.setOnClickListener(v -> toggleEnable(record.id, enabled));

        // leading 音符 icon（24 容器 + 20 icon）
        android.widget.FrameLayout iconBox = new android.widget.FrameLayout(this);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(
            MusicTokens.dp(this, 24), MusicTokens.dp(this, 24));
        iconBox.setLayoutParams(iconLp);
        TextView icon = text("♪", 18, enabled ? MusicTokens.PRIMARY : MusicTokens.ON_SURFACE_VARIANT);
        icon.setGravity(android.view.Gravity.CENTER);
        iconBox.addView(icon, new android.widget.FrameLayout.LayoutParams(
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
            android.widget.FrameLayout.LayoutParams.MATCH_PARENT));
        card.addView(iconBox);

        // info 列：title + subtitle（首选/备用 + 平台 + 版本）
        LinearLayout infoCol = new LinearLayout(this);
        infoCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        infoLp.setMargins(MusicTokens.dp(this, 12), 0, MusicTokens.dp(this, 8), 0);
        infoCol.setLayoutParams(infoLp);

        TextView name = text(record.name, 15, MusicTokens.ON_SURFACE);
        name.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        infoCol.addView(name);

        // subtitle 行：首选/备用 + 平台
        LinearLayout subRow = new LinearLayout(this);
        subRow.setOrientation(LinearLayout.HORIZONTAL);
        subRow.setPadding(0, MusicTokens.dp(this, 4), 0, 0);
        if (enabled) {
            TextView prio = text(priority == 1 ? "首选" : "备用 " + (priority - 1),
                12, MusicTokens.PRIMARY);
            prio.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            subRow.addView(prio);
            TextView gap = text("  ", 12, MusicTokens.ON_SURFACE_VARIANT);
            subRow.addView(gap);
        }
        String caps = capabilitiesSummary(record);
        TextView cap = text(caps, 12, MusicTokens.ON_SURFACE_VARIANT);
        cap.setSingleLine(true);
        cap.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams capLp = new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cap.setLayoutParams(capLp);
        subRow.addView(cap);
        if (record.version != null && !record.version.isEmpty()) {
            TextView ver = text(record.version, 11, MusicTokens.OUTLINE);
            subRow.addView(ver);
        }
        infoCol.addView(subRow);

        // lastError（对齐原版）
        if (record.lastError != null && !record.lastError.isEmpty()) {
            TextView err = text(record.lastError, 11, 0xFFFFB4AB);
            err.setMaxLines(2);
            infoCol.addView(err);
        }
        card.addView(infoCol);

        // trailing 开关（启用/停用）
        android.widget.Switch sw = new android.widget.Switch(this);
        sw.setChecked(enabled);
        sw.setOnCheckedChangeListener((bv, checked) -> toggleEnable(record.id, checked));
        LinearLayout.LayoutParams swLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        swLp.setMargins(MusicTokens.dp(this, 8), 0, 0, 0);
        sw.setLayoutParams(swLp);
        card.addView(sw);

        // 删除按钮（对齐原版 Slidable 删除）
        TextView del = text("✕", 14, 0xFFFFB4AB);
        del.setPadding(MusicTokens.dp(this, 10), 0, MusicTokens.dp(this, 10), 0);
        del.setOnClickListener(v -> confirmDelete(record));
        card.addView(del);

        return card;
    }

    private void confirmDelete(MusicSourceRecord record) {
        new android.app.AlertDialog.Builder(this)
            .setTitle("删除音源")
            .setMessage("确定删除「" + record.name + "」？")
            .setPositiveButton("删除", (d, w) -> {
                records.removeIf(r -> r.id != null && r.id.equals(record.id));
                // ★ 同步清理 enabledIds：否则已删音源仍占"已启用 n/5"计数且 activeId 指向已删 id。
                List<String> enabledIds = new ArrayList<>(store.enabledIds());
                enabledIds.removeIf(id -> id != null && id.equals(record.id));
                store.save(records, enabledIds);
                refreshSources();
            })
            .setNegativeButton("取消", null)
            .show();
    }

    private String capabilitiesSummary(MusicSourceRecord record) {
        if (record.capabilities.isEmpty()) {
            return "未初始化，点击「初始化」验证";
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<MusicSource, List<Quality>> e : record.capabilities.entrySet()) {
            if (sb.length() > 0) sb.append("  ");
            sb.append(e.getKey().getCode()).append(":");
            for (Quality q : e.getValue()) sb.append(q.getCode()).append("/");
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
                    // ★ 关键修复：refreshSources()/saveEnabled 会重载 records（store.load() 新建对象），
                    //   参数 record 可能是已脱离 records 列表的旧对象。直接改它再 saveRecords()
                    //   会把 capabilities 写进一个不在列表里的对象，store 里始终是空 capabilities
                    //   → supports() 返回 false → 播放提示"请先在设置页导入并启用"。
                    //   必须重新按 id 在 records 里找到当前对象，更新它并保存。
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
            // ★ 启用即初始化并接入：capabilities 空时自动 testInit（否则 supports() 返回 false，
            //   启用后播放找不到音源）。findRecord 需刷新内存 records。
            records = store.load();
            MusicSourceRecord record = findRecord(id);
            if (record != null && record.capabilities.isEmpty()) {
                testInit(record);
            }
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

    private void onScriptPicked(Uri uri) {
        if (uri == null) return;
        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IllegalStateException("无法读取文件");
            BufferedReader reader = new BufferedReader(
                new InputStreamReader(input, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            char[] buffer = new char[8192];
            int count;
            boolean truncated = false;
            // ★ 上限对齐 MusicSourceRuntimeBridge.MAX_SCRIPT_LENGTH（2MB）：400KB 会无谓截断
            //   导致音源残缺初始化失败。超出即标记 truncated，最后拒绝导入。
            while ((count = reader.read(buffer)) > 0) {
                sb.append(buffer, 0, count);
                if (sb.length() > 2 * 1024 * 1024) {
                    truncated = true;
                    break;
                }
            }
            if (truncated) {
                Notify.show("脚本超过 2MB，无法导入（QuickJS 上限）");
                return;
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

    /** URL 导入：弹输入框 → 下载脚本 → importScript。 */
    private void importUrlDialog() {
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(this);
        b.setTitle("URL 导入音源");
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setHint("https://example.com/source.js");
        input.setSingleLine(true);
        int pad = MusicTokens.dp(this, 20);
        input.setPadding(pad, pad, pad, pad);
        b.setView(input);
        b.setPositiveButton("下载导入", (d, w) -> {
            String url = input.getText().toString().trim();
            if (url.isEmpty()) { Notify.show("请输入 URL"); return; }
            importUrl(url);
        });
        b.setNegativeButton("取消", null);
        b.show();
    }

    /** 下载 URL 脚本并导入。 */
    private void importUrl(String url) {
        statusText.setText("正在下载音源…");
        new Thread(() -> {
            try {
                java.net.HttpURLConnection conn =
                    (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(15000);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0");
                int code = conn.getResponseCode();
                if (code != 200) throw new IllegalStateException("HTTP " + code);
                java.io.InputStream in = conn.getInputStream();
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                boolean truncated = false;
                // ★ 上限对齐 MusicSourceRuntimeBridge.MAX_SCRIPT_LENGTH（2MB），超出即拒绝导入。
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() > 2 * 1024 * 1024) { truncated = true; break; }
                }
                if (truncated) {
                    runOnUiThread(() -> Notify.show("脚本超过 2MB，无法导入（QuickJS 上限）"));
                    return;
                }
                String script = new String(out.toByteArray(), StandardCharsets.UTF_8);
                runOnUiThread(() -> importScript(script, android.net.Uri.parse(url)));
            } catch (Exception e) {
                runOnUiThread(() -> {
                    statusText.setText("下载失败：" + e.getMessage());
                    Notify.show("下载失败：" + e.getMessage());
                });
            }
        }).start();
    }

    private TextView text(String str, float sp, int color) {
        TextView tv = new TextView(this);
        tv.setText(str);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        return tv;
    }

    private Button button(String str, View.OnClickListener onClick) {
        Button b = new Button(this);
        b.setText(str);
        b.setTextColor(MusicTokens.ON_PRIMARY);
        b.setTextSize(14);
        b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        b.setBackground(roundBackground(MusicTokens.PRIMARY, 12));
        b.setAllCaps(false);
        b.setOnClickListener(onClick);
        return b;
    }

    private android.graphics.drawable.Drawable roundBackground(int color, int radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(MusicTokens.dp(this, radius));
        return d;
    }
}
