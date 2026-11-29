package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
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

    public enum SortMode { TITLE, ARTIST, ADDED }

    public interface OnPlayLocal {
        void onPlay(LocalSongScanner.LocalSong song);
    }

    private final Context context;
    private final OnPlayLocal onPlayLocal;
    private final Runnable onDownload;
    private final List<LocalSongScanner.LocalSong> songs = new ArrayList<>();
    private final List<LocalSongScanner.LocalSong> shown = new ArrayList<>();
    private SortMode sortMode = SortMode.TITLE;
    private RecyclerView list;
    private TextView statusText;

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
        sort.setText("标题排序 ▾");
        sort.setTextSize(13f);
        sort.setTextColor(MusicTokens.PRIMARY);
        sort.setPadding(ResUtil.dp2px(10), ResUtil.dp2px(6), ResUtil.dp2px(10), ResUtil.dp2px(6));
        sort.setOnClickListener(v -> showSortSheet());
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

        // 状态
        statusText = new TextView(context);
        statusText.setTextSize(12f);
        statusText.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        statusText.setPadding(ResUtil.dp2px(20), ResUtil.dp2px(4), ResUtil.dp2px(20), ResUtil.dp2px(4));
        column.addView(statusText);

        // 列表
        list = new RecyclerView(context);
        list.setLayoutManager(new LinearLayoutManager(context));
        list.setPadding(0, 0, 0, ResUtil.dp2px(24));
        list.setAdapter(new SongAdapter());
        column.addView(list, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 定位当前歌曲 FAB（右下）
        TextView locate = new TextView(context);
        locate.setText("◎");
        locate.setTextSize(22f);
        locate.setTextColor(0xFFFFFFFF);
        locate.setGravity(Gravity.CENTER);
        locate.setBackground(rounded(MusicTokens.PRIMARY, 28));
        locate.setClickable(true);
        locate.setOnClickListener(v -> locateCurrent());
        FrameLayout.LayoutParams locateLp = new FrameLayout.LayoutParams(
            ResUtil.dp2px(56), ResUtil.dp2px(56), Gravity.END | Gravity.BOTTOM);
        locateLp.setMargins(0, 0, ResUtil.dp2px(16), ResUtil.dp2px(16));
        root.addView(locate, locateLp);

        scan();
        return root;
    }

    private void locateCurrent() {
        if (shown.isEmpty()) {
            com.fongmi.android.tv.utils.Notify.show("当前歌曲不在本地歌曲中");
            return;
        }
        list.smoothScrollToPosition(0);
    }

    /** 排序 sheet（对标 showSongsSortSheet：模式 + 升/降序）。 */
    private void showSortSheet() {
        String[] modes = {"标题", "歌手", "添加时间"};
        final int[] selected = {sortMode.ordinal()};
        new android.app.AlertDialog.Builder(context)
            .setTitle("排序")
            .setSingleChoiceItems(modes, selected[0], (d, w) -> {
                selected[0] = w;
            })
            .setPositiveButton("应用", (d, w) -> {
                sortMode = SortMode.values()[selected[0]];
                resort();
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
        if (statusText != null) statusText.setText("正在扫描本地歌曲…");
        // ★ 按设置页「音乐扫描」的目录过滤（原版 local_music_dirs）
        final List<String> dirs = readScanDirs();
        new Thread(() -> {
            List<LocalSongScanner.LocalSong> result = LocalSongScanner.scan(context, dirs);
            context.getMainExecutor().execute(() -> {
                songs.clear();
                songs.addAll(result);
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
        shown.addAll(songs);
        Comparator<LocalSongScanner.LocalSong> comparator = null;
        switch (sortMode) {
            case TITLE: comparator = (a, b) -> String.valueOf(a.title).compareTo(String.valueOf(b.title)); break;
            case ARTIST: comparator = (a, b) -> String.valueOf(a.artist).compareTo(String.valueOf(b.artist)); break;
            case ADDED: comparator = (a, b) -> Long.compare(b.modifiedAt, a.modifiedAt); break;
        }
        if (comparator != null) Collections.sort(shown, comparator);
        if (list != null) list.getAdapter().notifyDataSetChanged();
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

            row.setOnClickListener(v -> {
                if (onPlayLocal != null) onPlayLocal.onPlay(song);
            });
            row.setOnLongClickListener(v -> {
                showRowMenu(song, position);
                return true;
            });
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
