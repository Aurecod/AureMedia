package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.music.api.NeteaseSearchApi;
import com.fongmi.android.tv.music.model.MusicInfo;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * ★ 搜索页 —— 对标 CyShineMusic SearchPage。
 * 标题 + 搜索输入框 + 平台菜单 + 分类 tab（全部/歌曲）+ 结果列表（cover + 标题 + 歌手·专辑 + 平台徽标）。
 */
public class SearchPage {

    public interface OnPlay {
        void onPlay(MusicInfo music);
    }

    private final Context context;
    private final OnPlay onPlay;
    private final List<MusicInfo> results = new ArrayList<>();
    private static final String[] CATEGORIES = {"全部", "艺人", "歌曲", "歌单", "专辑"};
    private static final String[] PLATFORMS = {"wy", "tx", "kg", "kw"};
    private static final String[] PLATFORM_LABELS = {"网易云", "QQ", "酷狗", "酷我"};
    private RecyclerView list;
    private TextView statusText;
    private EditText input;
    private TextView[] categoryTabs;
    private View platformDot;
    private TextView platformLabel;
    private int page = 1;
    private boolean loading;
    private boolean hasMore;
    private String currentSource = "wy";
    private int currentCategory = 0;

    public SearchPage(Context context, OnPlay onPlay) {
        this.context = context;
        this.onPlay = onPlay;
        // 默认搜索平台（对齐设置页 default_search_source；all 回退 wy）
        String d = com.fongmi.android.tv.music.store.MusicSettings.get(context).defaultSearchSource();
        this.currentSource = ("all".equals(d) || d == null || d.isEmpty()) ? "wy" : d;
    }

    public View build() {
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(MusicTokens.SURFACE);

        platformDot = new View(context);
        platformDot.setBackground(circle(platformColor(currentSource)));
        platformLabel = new TextView(context);
        platformLabel.setText(platformShortName(currentSource));
        platformLabel.setTextSize(13f);
        platformLabel.setTextColor(MusicTokens.ON_SURFACE);
        platformLabel.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        platformLabel.setGravity(Gravity.CENTER);

        // 标题
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        int statusBar = statusBarHeight();
        header.setPadding(ResUtil.dp2px(16), statusBar + ResUtil.dp2px(MusicTokens.HEADER_EXTRA_TOP),
            ResUtil.dp2px(16), ResUtil.dp2px(8));
        TextView title = new TextView(context);
        title.setText("搜索");
        title.setTextSize(MusicTokens.TITLE_SIZE);
        title.setTextColor(MusicTokens.ON_SURFACE);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        header.addView(title, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(header);

        // 搜索框行：平台菜单（左）+ 搜索输入框（右）
        LinearLayout inputRow = new LinearLayout(context);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        inputRow.setPadding(ResUtil.dp2px(12), ResUtil.dp2px(2), ResUtil.dp2px(12), ResUtil.dp2px(8));

        // 平台菜单（圆点 + shortName + ▾，52 高）
        LinearLayout platformBtn = new LinearLayout(context);
        platformBtn.setOrientation(LinearLayout.HORIZONTAL);
        platformBtn.setGravity(Gravity.CENTER_VERTICAL);
        platformBtn.setPadding(ResUtil.dp2px(10), 0, ResUtil.dp2px(8), 0);
        platformBtn.setMinimumHeight(ResUtil.dp2px(52));
        platformBtn.setOnClickListener(v -> showPlatformMenu());
        platformBtn.addView(platformDot, new LinearLayout.LayoutParams(
            ResUtil.dp2px(8), ResUtil.dp2px(8)));
        View pgap = new View(context);
        platformBtn.addView(pgap, new LinearLayout.LayoutParams(ResUtil.dp2px(8), 1));
        platformBtn.addView(platformLabel, new LinearLayout.LayoutParams(
            ResUtil.dp2px(28), LinearLayout.LayoutParams.WRAP_CONTENT));
        View pgap2 = new View(context);
        platformBtn.addView(pgap2, new LinearLayout.LayoutParams(ResUtil.dp2px(4), 1));
        TextView expand = new TextView(context);
        expand.setText("▾");
        expand.setTextSize(16f);
        expand.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        platformBtn.addView(expand);
        inputRow.addView(platformBtn);

        input = new EditText(context);
        input.setHint("搜索歌曲、艺人、歌单、专辑");
        input.setHintTextColor(0xFF8A8A8E);
        input.setTextColor(MusicTokens.ON_SURFACE);
        input.setTextSize(14f);
        input.setSingleLine(true);
        input.setBackground(rounded(0xFF2C2C2E, 18));
        input.setPadding(ResUtil.dp2px(14), ResUtil.dp2px(10), ResUtil.dp2px(14), ResUtil.dp2px(10));
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                search(v.getText().toString());
                return true;
            }
            return false;
        });
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                if (s.toString().trim().isEmpty()) {
                    results.clear();
                    if (list != null) list.getAdapter().notifyDataSetChanged();
                    if (statusText != null) statusText.setText("");
                }
            }
        });
        LinearLayout.LayoutParams inputLp = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        inputLp.setMargins(ResUtil.dp2px(8), 0, 0, 0);
        inputRow.addView(input, inputLp);
        root.addView(inputRow);

        // 分类 tab（全部/艺人/歌曲/歌单/专辑，选中胶囊）
        LinearLayout tabRow = new LinearLayout(context);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        tabRow.setPadding(ResUtil.dp2px(12), ResUtil.dp2px(2), ResUtil.dp2px(12), ResUtil.dp2px(6));
        categoryTabs = new TextView[CATEGORIES.length];
        for (int i = 0; i < CATEGORIES.length; i++) {
            final int index = i;
            TextView tab = new TextView(context);
            tab.setText(CATEGORIES[i]);
            tab.setTextSize(12f);
            tab.setTextColor(i == 0 ? MusicTokens.ON_SECONDARY_CONTAINER : MusicTokens.ON_SURFACE_VARIANT);
            tab.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
            tab.setGravity(Gravity.CENTER);
            tab.setBackground(rounded(i == 0 ? MusicTokens.SECONDARY_CONTAINER : MusicTokens.SURFACE_HIGH, 999));
            tab.setOnClickListener(v -> selectCategory(index));
            categoryTabs[i] = tab;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ResUtil.dp2px(32), 1f);
            lp.setMargins(ResUtil.dp2px(2), 0, ResUtil.dp2px(2), 0);
            tabRow.addView(tab, lp);
        }
        root.addView(tabRow);

        // 状态行
        statusText = new TextView(context);
        statusText.setTextSize(12f);
        statusText.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        statusText.setPadding(ResUtil.dp2px(20), ResUtil.dp2px(6), ResUtil.dp2px(20), ResUtil.dp2px(4));
        root.addView(statusText);

        // 结果列表
        list = new RecyclerView(context);
        list.setLayoutManager(new LinearLayoutManager(context));
        list.setPadding(0, 0, 0, ResUtil.dp2px(24));
        list.setAdapter(new ResultAdapter());
        root.addView(list, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        return root;
    }

    private void selectCategory(int index) {
        currentCategory = index;
        for (int i = 0; i < categoryTabs.length; i++) {
            boolean sel = i == index;
            categoryTabs[i].setTextColor(sel ? MusicTokens.ON_SECONDARY_CONTAINER : MusicTokens.ON_SURFACE_VARIANT);
            categoryTabs[i].setBackground(rounded(sel ? MusicTokens.SECONDARY_CONTAINER : MusicTokens.SURFACE_HIGH, 999));
        }
        String q = input.getText().toString().trim();
        if (!q.isEmpty()) search(q);
    }

    private void showPlatformMenu() {
        android.app.AlertDialog.Builder b = new android.app.AlertDialog.Builder(context);
        b.setTitle("平台");
        // 仅显示启用平台（对齐设置页 search_sources）
        String[] enabled = com.fongmi.android.tv.music.store.MusicSettings.get(context).searchSources();
        String[] labels = new String[enabled.length];
        int sel = 0;
        for (int i = 0; i < enabled.length; i++) {
            labels[i] = platformShortName(enabled[i]);
            if (enabled[i].equals(currentSource)) sel = i;
        }
        b.setSingleChoiceItems(labels, sel, (d, which) -> {
            currentSource = enabled[which];
            platformLabel.setText(platformShortName(currentSource));
            platformDot.setBackground(circle(platformColor(currentSource)));
            String q = input.getText().toString().trim();
            if (!q.isEmpty()) search(q);
            d.dismiss();
        });
        b.show();
    }

    private int platformColor(String code) {
        switch (code == null ? "" : code) {
            case "tx": return 0xFF31C27C;
            case "kg": return 0xFF00A1FF;
            case "kw": return 0xFF1C9CE6;
            default:   return 0xFFC20C0C;
        }
    }

    private String platformShortName(String code) {
        switch (code == null ? "" : code) {
            case "tx": return "QQ";
            case "kg": return "酷狗";
            case "kw": return "酷我";
            default: return "网易";
        }
    }

    private android.graphics.drawable.GradientDrawable circle(int color) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color);
        d.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        return d;
    }

    private void search(String keyword) {
        hideKeyboard();
        page = 1;
        results.clear();
        if (list != null) list.getAdapter().notifyDataSetChanged();
        load(keyword.trim(), true);
    }

    private void load(String keyword, boolean reset) {
        if (loading) return;
        loading = true;
        if (statusText != null) statusText.setText("正在搜索…");
        NeteaseSearchApi.searchSongs(keyword, page, 30, new NeteaseSearchApi.Callback() {
            @Override
            public void onResult(List<MusicInfo> songs, int total, boolean more) {
                loading = false;
                hasMore = more;
                results.addAll(songs);
                if (list != null) list.getAdapter().notifyDataSetChanged();
                if (statusText != null) {
                    statusText.setText("找到 " + total + " 首歌曲");
                }
            }

            @Override
            public void onError(String message) {
                loading = false;
                if (statusText != null) statusText.setText(message);
            }
        });
    }

    private void hideKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) context.getSystemService(
                Context.INPUT_METHOD_SERVICE);
            if (imm != null && input != null) {
                imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
            }
        } catch (Exception ignored) {}
    }

    private int statusBarHeight() {
        int id = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? context.getResources().getDimensionPixelSize(id) : 0;
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(ResUtil.dp2px(radius));
        return d;
    }

    private class ResultAdapter extends RecyclerView.Adapter<ResultAdapter.VH> {
        @Override
        public VH onCreateViewHolder(ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(parent.getContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(ResUtil.dp2px(12), ResUtil.dp2px(8), ResUtil.dp2px(8), ResUtil.dp2px(8));
            return new VH(row);
        }

        @Override
        public void onBindViewHolder(VH holder, int position) {
            MusicInfo music = results.get(position);
            LinearLayout row = holder.row;
            row.removeAllViews();

            // 封面（56dp 圆角 12）
            View cover = new View(row.getContext());
            cover.setBackground(rounded(0xFF3B4A63, 12));
            row.addView(cover, new LinearLayout.LayoutParams(ResUtil.dp2px(56), ResUtil.dp2px(56)));

            // 标题 + 歌手·专辑
            LinearLayout info = new LinearLayout(row.getContext());
            info.setOrientation(LinearLayout.VERTICAL);
            info.setPadding(ResUtil.dp2px(10), 0, 0, 0);
            TextView name = new TextView(row.getContext());
            name.setText(music.name);
            name.setTextSize(14f);
            name.setTextColor(MusicTokens.ON_SURFACE);
            name.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
            name.setMaxLines(1);
            info.addView(name);
            TextView sub = new TextView(row.getContext());
            String artist = music.singer.trim().isEmpty() ? "未知歌手" : music.singer.trim();
            String album = music.albumName().trim().isEmpty() ? "" : music.albumName().trim();
            String metadata = artist + (album.isEmpty() ? "" : " · " + album);
            sub.setText(metadata);
            sub.setTextSize(11f);
            sub.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            sub.setMaxLines(1);
            sub.setPadding(0, ResUtil.dp2px(3), 0, 0);
            info.addView(sub);
            row.addView(info, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            // 平台徽标
            TextView badge = new TextView(row.getContext());
            badge.setText(music.source.getLabel());
            badge.setTextSize(10f);
            badge.setTextColor(MusicTokens.PRIMARY);
            badge.setBackground(rounded(0x22A8C7FF, 8));
            badge.setPadding(ResUtil.dp2px(6), ResUtil.dp2px(2), ResUtil.dp2px(6), ResUtil.dp2px(2));
            row.addView(badge);

            row.setOnClickListener(v -> {
                if (onPlay != null) onPlay.onPlay(music);
            });
            // ★ 长按下载（按 download_quality 选档、file_naming 命名、落 download_dir）
            row.setOnLongClickListener(v -> {
                com.fongmi.android.tv.music.download.MusicDownloader.download(music);
                return true;
            });
        }

        @Override
        public int getItemCount() {
            return results.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final LinearLayout row;
            VH(LinearLayout row) {
                super(row);
                this.row = row;
            }
        }
    }
}
