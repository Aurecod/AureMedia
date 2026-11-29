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
        column.setPadding(MusicTokens.dp(this, 20), MusicTokens.dp(this, 20) + statusBarHeight(),
            MusicTokens.dp(this, 20), MusicTokens.dp(this, 160));
        scroll.addView(column);

        TextView title = text("音乐音源（lx-music 脚本）", 20, MusicTokens.ON_SURFACE);
        column.addView(title);

        statusText = text("", 13, MusicTokens.ON_SURFACE_VARIANT);
        statusText.setPadding(0, MusicTokens.dp(this, 8), 0, MusicTokens.dp(this, 8));
        column.addView(statusText);

        sourceList = new LinearLayout(this);
        sourceList.setOrientation(LinearLayout.VERTICAL);
        column.addView(sourceList);

        Button importBtn = button("＋ 导入音源（本地文件）", v -> pickScript.launch(
            new String[]{"application/javascript", "text/javascript", "text/plain", "*/*"}));
        column.addView(importBtn);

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
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, MusicTokens.dp(this, 10), 0, MusicTokens.dp(this, 10));

        LinearLayout infoCol = new LinearLayout(this);
        infoCol.setOrientation(LinearLayout.VERTICAL);
        infoCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView name = text(record.name + (enabled ? "  ✓启用" : "  ○停用"), 15, MusicTokens.ON_SURFACE);
        infoCol.addView(name);

        String caps = capabilitiesSummary(record);
        TextView cap = text(caps, 12, MusicTokens.ON_SURFACE_VARIANT);
        cap.setPadding(0, MusicTokens.dp(this, 2), 0, 0);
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
                    record.capabilities = MusicSourceRecord.parseRuntimeCapabilities(value);
                    record.lastError = null;
                    record.updatedAt = System.currentTimeMillis();
                    saveRecords();
                    statusText.setText("初始化成功：" + capabilitiesSummary(record));
                    refreshSources();
                }

                @Override
                public void onError(String code, String message) {
                    record.lastError = message;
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

    private void onScriptPicked(Uri uri) {
        if (uri == null) return;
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
        b.setOnClickListener(onClick);
        return b;
    }
}
