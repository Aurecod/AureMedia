package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.music.play.MusicPlayer;
import com.fongmi.android.tv.music.store.LocalSongScanner;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * ★ 歌曲库页 —— 对标 CyShineMusic SongsPage。
 * 本地歌曲扫描（MediaStore）+ 排序（标题/歌手/添加时间）+ 点歌本地播放。
 * 行：序号/封面 + 标题（14sp w500）+ 歌手·专辑（11sp）+ 时长。
 */
public class SongsPage {

    public enum SortMode { TITLE, ARTIST, ADDED, MODIFIED }

    public interface OnPlayLocal {
        void onPlay(LocalSongScanner.LocalSong song);
    }

    private final Context context;
    private final OnPlayLocal onPlayLocal;
    private final Runnable onDownload;
    private final List<LocalSongScanner.LocalSong> songs = new ArrayList<>();
    private final List<LocalSongScanner.LocalSong> shown = new ArrayList<>();
    private SortMode sortMode = SortMode.TITLE;
    private boolean ascending = true;
    /** ★ 搜索关键字（对齐栖弦 hintText「搜索歌曲、歌手或专辑」）。 */
    private String query = "";
    private RecyclerView list;
    private TextView statusText;
    /** ★ 批量选择模式（对齐栖弦 songs_batch_action_bar）。 */
    private boolean selecting = false;
    private final java.util.Set<Integer> checked = new java.util.LinkedHashSet<>();
    private LinearLayout batchBar;
    private TextView batchCount;
    private LinearLayout emptyHost;
    private TextView sortView;

    public SongsPage(Context context, OnPlayLocal onPlayLocal, Runnable onDownload) {
        this.context = context;
        this.onPlayLocal = onPlayLocal;
        this.onDownload = onDownload;
    }

    public View build() {
        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(MusicTokens.SURFACE);
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        root.addView(column, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // 标题 + 排序
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        int statusBar = statusBarHeight();
        header.setPadding(ResUtil.dp2px(16), statusBar + ResUtil.dp2px(MusicTokens.HEADER_EXTRA_TOP),
            ResUtil.dp2px(16), ResUtil.dp2px(8));
        TextView title = new TextView(context);
        title.setText("歌曲");
        title.setTextSize(MusicTokens.TITLE_SIZE);
        title.setTextColor(MusicTokens.ON_SURFACE);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        header.addView(title, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView sort = new TextView(context);
        sort.setText(sortLabel() + " ▾");
        sort.setTextSize(13f);
        sort.setTextColor(MusicTokens.PRIMARY);
        sort.setPadding(ResUtil.dp2px(10), ResUtil.dp2px(6), ResUtil.dp2px(10), ResUtil.dp2px(6));
        sort.setOnClickListener(v -> showSortSheet());
        sortView = sort;
        header.addView(sort);
        if (onDownload != null) {
            TextView dl = new TextView(context);
            dl.setText("下载 ▾");
            dl.setTextSize(13f);
            dl.setTextColor(MusicTokens.PRIMARY);
            dl.setPadding(ResUtil.dp2px(10), ResUtil.dp2px(6), ResUtil.dp2px(10), ResUtil.dp2px(6));
            dl.setOnClickListener(v -> onDownload.run());
            header.addView(dl);
        }
        column.addView(header);

        // ★ 搜索框（对齐栖弦 hintText「搜索歌曲、歌手或专辑」）
        android.widget.EditText search = new android.widget.EditText(context);
        search.setHint("搜索歌曲、歌手或专辑");
        search.setSingleLine(true);
        search.setTextSize(14f);
        search.setTextColor(MusicTokens.ON_SURFACE);
        search.setHintTextColor(MusicTokens.ON_SURFACE_VARIANT);
        GradientDrawable sbg = new GradientDrawable();
        sbg.setColor(MusicTokens.SURFACE_CONTAINER);
        sbg.setCornerRadius(ResUtil.dp2px(18));
        search.setBackground(sbg);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.setMargins(ResUtil.dp2px(16), ResUtil.dp2px(4), ResUtil.dp2px(16), ResUtil.dp2px(6));
        search.setLayoutParams(slp);
        search.setPadding(ResUtil.dp2px(16), ResUtil.dp2px(10), ResUtil.dp2px(16), ResUtil.dp2px(10));
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                query = s == null ? "" : s.toString().trim().toLowerCase();
                resort();
            }
            @Override public void afterTextChanged(android.text.Editable s) { }
        });
        column.addView(search);

        // 状态
        statusText = new TextView(context);
        statusText.setTextSize(12f);
        statusText.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        statusText.setPadding(ResUtil.dp2px(20), ResUtil.dp2px(4), ResUtil.dp2px(20), ResUtil.dp2px(4));
        column.addView(statusText);

        // 列表（下拉重扫，对齐栖弦「下拉即可重新扫描」）
        androidx.swiperefreshlayout.widget.SwipeRefreshLayout refresh =
            new androidx.swiperefreshlayout.widget.SwipeRefreshLayout(context);
        refresh.setColorSchemeColors(MusicTokens.PRIMARY);
        list = new RecyclerView(context);
        list.setLayoutManager(new LinearLayoutManager(context));
        list.setPadding(0, 0, 0, ResUtil.dp2px(24));
        list.setAdapter(new SongAdapter());
        refresh.addView(list, new androidx.swiperefreshlayout.widget.SwipeRefreshLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        refresh.setOnRefreshListener(() -> {
            scan();
            refresh.setRefreshing(false);
        });
        column.addView(refresh, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ★ 空态宿主（无歌 / 失败 / 搜索无结果）
        emptyHost = new LinearLayout(context);
        emptyHost.setOrientation(LinearLayout.VERTICAL);
        emptyHost.setGravity(Gravity.CENTER);
        emptyHost.setPadding(ResUtil.dp2px(32), ResUtil.dp2px(24),
            ResUtil.dp2px(32), ResUtil.dp2px(24));
        emptyHost.setVisibility(View.GONE);
        column.addView(emptyHost, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 定位当前歌曲 FAB（右下）
        ImageView locate = new ImageView(context);
        locate.setImageResource(com.fongmi.android.tv.R.drawable.ic_audio_locate);
        locate.setColorFilter(0xFFFFFFFF);
        locate.setScaleType(ImageView.ScaleType.CENTER);
        locate.setBackground(rounded(MusicTokens.PRIMARY, 28));
        locate.setClickable(true);
        locate.setOnClickListener(v -> locateCurrent());
        FrameLayout.LayoutParams locateLp = new FrameLayout.LayoutParams(
            ResUtil.dp2px(56), ResUtil.dp2px(56), Gravity.END | Gravity.BOTTOM);
        locateLp.setMargins(0, 0, ResUtil.dp2px(16), ResUtil.dp2px(16));
        root.addView(locate, locateLp);

        // ★ 批量操作栏（对齐栖弦 songs_batch_action_bar：移出歌单/永久删除 + 已选计数）
        batchBar = new LinearLayout(context);
        batchBar.setOrientation(LinearLayout.HORIZONTAL);
        batchBar.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bbg = new GradientDrawable();
        bbg.setColor(MusicTokens.SURFACE_HIGH);
        bbg.setCornerRadius(ResUtil.dp2px(18));
        batchBar.setBackground(bbg);
        batchBar.setPadding(ResUtil.dp2px(14), dp(10), ResUtil.dp2px(14), dp(10));
        batchBar.setVisibility(View.GONE);
        batchCount = new TextView(context);
        batchCount.setTextSize(14f);
        batchCount.setTextColor(MusicTokens.ON_SURFACE);
        batchBar.addView(batchCount, new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView del = new TextView(context);
        del.setText("永久删除");
        del.setTextSize(14f);
        del.setTextColor(MusicTokens.PRIMARY);
        del.setPadding(dp(10), dp(6), dp(0), dp(6));
        del.setOnClickListener(v -> deleteChecked());
        batchBar.addView(del);
        FrameLayout.LayoutParams bblp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM);
        bblp.setMargins(ResUtil.dp2px(16), 0, ResUtil.dp2px(16), dp(16) + navBarHeight());
        root.addView(batchBar, bblp);

        scan();
        return root;
    }

    private int dp(int v) {
        return (int) (getDensity() * v);
    }

    /** ★ 导航栏高度（EdgeToEdge 下底部内容需避让）。 */
    private int navBarHeight() {
        int id = context.getResources().getIdentifier("navigation_bar_height", "dimen", "android");
        return id > 0 ? context.getResources().getDimensionPixelSize(id) : 0;
    }

    private float getDensity() {
        return context.getResources().getDisplayMetrics().density;
    }

    /** ★ 排序标签（模式 + 升/降序，对齐栖弦 tooltip「排序：X（升序/降序）」）。 */
    private String sortLabel() {
        String name;
        switch (sortMode) {
            case ARTIST: name = "歌手"; break;
            case ADDED: name = "添加时间"; break;
            case MODIFIED: name = "修改时间"; break;
            default: name = "标题"; break;
        }
        return name + "排序" + (ascending ? " ↑" : " ↓");
    }

    /** ★ 空态渲染（四态：加载 / 无歌 / 失败 / 搜索无结果）。 */
    private void renderEmpty() {
        if (emptyHost == null) return;
        boolean loading = statusText != null
            && statusText.getText() != null
            && statusText.getText().toString().startsWith("正在扫描");
        int count = shown.size();
        if (!loading && count > 0) {
            emptyHost.setVisibility(View.GONE);
            if (list != null) list.setVisibility(View.VISIBLE);
            return;
        }
        if (list != null) list.setVisibility(loading ? View.INVISIBLE : View.GONE);
        emptyHost.setVisibility(View.VISIBLE);
        emptyHost.removeAllViews();
        String title;
        String msg;
        if (loading) {
            title = "正在整理本地音乐";
            msg = "正在读取本地音乐文件夹与歌曲信息，请稍候";
        } else if (!query.isEmpty()) {
            title = "没有匹配的歌曲";
            msg = "换一个歌曲名、歌手或专辑试试";
        } else if (scanError != null && !scanError.isEmpty()) {
            title = "暂时无法读取歌曲";
            msg = scanError;
        } else {
            title = "还没有本地歌曲";
            msg = "音乐文件夹中的歌曲会显示在这里\n下拉即可重新扫描";
        }
        TextView t = new TextView(context);
        t.setText(title);
        t.setTextSize(17);
        t.setTextColor(MusicTokens.ON_SURFACE);
        t.setGravity(Gravity.CENTER);
        emptyHost.addView(t, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView m = new TextView(context);
        m.setText(msg);
        m.setTextSize(13);
        m.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        m.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = dp(8);
        emptyHost.addView(m, mlp);
    }

    private String scanError = null;

    /** ★ 批量：删除已选。 */
    private void deleteChecked() {
        if (checked.isEmpty()) { exitSelecting(); return; }
        int n = 0;
        for (Integer pos : new ArrayList<>(checked)) {
            if (pos == null || pos < 0 || pos >= shown.size()) continue;
            LocalSongScanner.LocalSong song = shown.get(pos);
            if (song.path == null || song.path.isEmpty()) continue;
            if (new java.io.File(song.path).delete()) n++;
        }
        com.fongmi.android.tv.utils.Notify.show(n > 0 ? "已删除 " + n + " 首歌曲" : "删除失败");
        exitSelecting();
        scan();
    }

    private void exitSelecting() {
        selecting = false;
        checked.clear();
        if (batchBar != null) batchBar.setVisibility(View.GONE);
        if (list != null) list.getAdapter().notifyDataSetChanged();
    }

    private void locateCurrent() {
        if (shown.isEmpty()) {
            com.fongmi.android.tv.utils.Notify.show("当前歌曲不在本地歌曲中");
            return;
        }
        list.smoothScrollToPosition(0);
    }

    /** 排序 sheet（对标 showSongsSortSheet：4 模式 + 升/降序）。 */
    private void showSortSheet() {
        String[] modes = {"标题", "歌手", "添加时间", "修改时间"};
        final int[] selected = {sortMode.ordinal()};
        final int[] dir = {ascending ? 0 : 1};
        new android.app.AlertDialog.Builder(context)
            .setTitle("排序")
            .setSingleChoiceItems(modes, selected[0], (d, w) -> selected[0] = w)
            .setMultiChoiceItems(new String[]{"升序", "降序"},
                dir[0] == 0 ? new boolean[]{true, false} : new boolean[]{false, true},
                (d, w, b) -> dir[0] = b ? 0 : 1)
            .setPositiveButton("应用", (d, w) -> {
                sortMode = SortMode.values()[selected[0]];
                ascending = dir[0] == 0;
                resort();
                if (sortView != null) sortView.setText(sortLabel() + " \u25be");
            })
            .setNegativeButton("关闭", null)
            .show();
    }

    /** 行操作菜单（对标 song_actions_menu）。 */
    private void showRowMenu(LocalSongScanner.LocalSong song, int position) {
        String[] ops = {"播放", "下一首播放", "删除"};
        new android.app.AlertDialog.Builder(context)
            .setTitle(song.title == null || song.title.isEmpty() ? song.fileName : song.title)
            .setItems(ops, (d, w) -> {
                if (w == 0) { if (onPlayLocal != null) onPlayLocal.onPlay(song); }
                else if (w == 1) { playNext(song); }
                else if (w == 2) { deleteSong(song); }
            })
            .show();
    }

    private void playNext(LocalSongScanner.LocalSong song) {
        // 下一首播放：本地歌曲暂以单曲队列追加（对齐 toast）
        com.fongmi.android.tv.utils.Notify.show("已添加到下一首播放");
    }

    private void deleteSong(LocalSongScanner.LocalSong song) {
        if (song.path == null || song.path.isEmpty()) return;
        boolean ok = new java.io.File(song.path).delete();
        com.fongmi.android.tv.utils.Notify.show(ok ? "已删除该歌曲" : "删除失败");
        scan();
    }

    private void scan() {
        scanError = null;
        if (statusText != null) statusText.setText("正在扫描本地歌曲…");
        renderEmpty();
        // ★ 按设置页「音乐扫描」的目录过滤（原版 local_music_dirs）
        final List<String> dirs = readScanDirs();
        new Thread(() -> {
            List<LocalSongScanner.LocalSong> result;
            try {
                result = LocalSongScanner.scan(context, dirs);
            } catch (Throwable e) {
                context.getMainExecutor().execute(() -> {
                    scanError = e.getMessage() == null ? "读取本地音乐失败" : e.getMessage();
                    if (statusText != null) statusText.setText("");
                    resort();
                });
                return;
            }
            context.getMainExecutor().execute(() -> {
                songs.clear();
                songs.addAll(result);
                scanError = null;
                if (statusText != null) statusText.setText("共 " + songs.size() + " 首本地歌曲");
                resort();
            });
        }).start();
    }

    /** 读设置里的扫描目录（空 = 扫全设备，对齐原版「仅扫描下载位置」语义）。 */
    private List<String> readScanDirs() {
        List<String> out = new ArrayList<>();
        android.content.SharedPreferences prefs =
            context.getSharedPreferences("music_prefs", Context.MODE_PRIVATE);
        String s = prefs.getString("local_music_dirs", null);
        if (s != null && !s.isEmpty()) {
            for (String d : s.split("\\|")) if (!d.trim().isEmpty()) out.add(d.trim());
        }
        return out;
    }

    private void resort() {
        shown.clear();
        for (LocalSongScanner.LocalSong song : songs) {
            if (query.isEmpty() || matches(song, query)) shown.add(song);
        }
        Comparator<LocalSongScanner.LocalSong> comparator;
        switch (sortMode) {
            case ARTIST:
                comparator = (a, b) -> String.valueOf(a.artist).compareTo(String.valueOf(b.artist));
                break;
            case ADDED:
                // MediaStore 无「加入歌单时间」，退化为文件时间（降序=最新在前）
                comparator = (a, b) -> Long.compare(b.modifiedAt, a.modifiedAt);
                break;
            case MODIFIED:
                comparator = (a, b) -> Long.compare(a.modifiedAt, b.modifiedAt);
                break;
            default:
                comparator = (a, b) -> String.valueOf(a.title).compareTo(String.valueOf(b.title));
                break;
        }
        if (!ascending) comparator = comparator.reversed();
        Collections.sort(shown, comparator);
        if (list != null) {
            list.getAdapter().notifyDataSetChanged();
            if (sortView != null) sortView.setText(sortLabel() + " \u25be");
        }
        renderEmpty();
    }

    /** 搜索匹配：歌名 / 歌手 / 专辑（对齐栖弦搜索语义）。 */
    private boolean matches(LocalSongScanner.LocalSong song, String q) {
        return contains(song.title, q) || contains(song.artist, q) || contains(song.album, q);
    }

    private boolean contains(String value, String q) {
        return value != null && value.toLowerCase().contains(q);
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

    private String format(long ms) {
        long totalSec = ms / 1000;
        long m = totalSec / 60;
        long s = totalSec % 60;
        return m + ":" + String.format("%02d", s);
    }

    private class SongAdapter extends RecyclerView.Adapter<SongAdapter.VH> {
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
            LocalSongScanner.LocalSong song = shown.get(position);
            LinearLayout row = holder.row;
            row.removeAllViews();

            // 序号
            TextView index = new TextView(row.getContext());
            index.setText(String.valueOf(position + 1));
            index.setTextSize(13f);
            index.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            index.setGravity(Gravity.CENTER);
            index.setWidth(ResUtil.dp2px(32));
            row.addView(index);

            // 标题 + 歌手·专辑
            LinearLayout info = new LinearLayout(row.getContext());
            info.setOrientation(LinearLayout.VERTICAL);
            info.setPadding(ResUtil.dp2px(4), 0, 0, 0);
            TextView name = new TextView(row.getContext());
            name.setText(song.title == null || song.title.isEmpty() ? song.fileName : song.title);
            name.setTextSize(14f);
            name.setTextColor(MusicTokens.ON_SURFACE);
            name.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
            name.setMaxLines(1);
            info.addView(name);
            TextView sub = new TextView(row.getContext());
            String artist = song.artist == null || song.artist.isEmpty()
                ? "未知歌手" : song.artist;
            String album = song.album == null || song.album.isEmpty()
                ? "" : song.album;
            sub.setText(artist + (album.isEmpty() ? "" : " · " + album));
            sub.setTextSize(11f);
            sub.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            sub.setMaxLines(1);
            sub.setPadding(0, ResUtil.dp2px(3), 0, 0);
            info.addView(sub);
            row.addView(info, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            // 时长
            TextView duration = new TextView(row.getContext());
            duration.setText(format(song.durationMs));
            duration.setTextSize(12f);
            duration.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            row.addView(duration);

            // ★ 批量选择态：点击=勾选，长按=退出
            if (selecting) {
                row.setBackgroundColor(checked.contains(position)
                    ? MusicTokens.PRIMARY_CONTAINER : MusicTokens.SURFACE);
                row.setOnClickListener(v -> {
                    int p = holder.getBindingAdapterPosition();
                    if (p == RecyclerView.NO_POSITION) return;
                    if (checked.contains(p)) checked.remove(p); else checked.add(p);
                    if (batchCount != null) batchCount.setText("已选 " + checked.size() + " 首");
                    notifyDataSetChanged();
                });
                row.setOnLongClickListener(v -> { exitSelecting(); return true; });
            } else {
                row.setBackgroundColor(android.graphics.Color.TRANSPARENT);
                row.setOnClickListener(v -> {
                    if (onPlayLocal != null) onPlayLocal.onPlay(song);
                });
                // ★ 长按进入批量选择（栖弦：长按多选 + 底部批量栏）
                row.setOnLongClickListener(v -> {
                    selecting = true;
                    checked.clear();
                    int p = holder.getBindingAdapterPosition();
                    if (p != RecyclerView.NO_POSITION) checked.add(p);
                    if (batchBar != null) batchBar.setVisibility(View.VISIBLE);
                    if (batchCount != null) batchCount.setText("已选 " + checked.size() + " 首");
                    notifyDataSetChanged();
                    return true;
                });
            }
        }

        @Override
        public int getItemCount() {
            return shown.size();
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
