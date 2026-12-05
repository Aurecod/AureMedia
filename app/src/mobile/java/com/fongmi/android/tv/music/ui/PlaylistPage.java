package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.music.store.PlaylistStore;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * ★ 播放列表管理页 —— 对标 CyShineMusic PlaylistManagementPage。
 * 新建/重命名/删除歌单；点歌单进入详情。
 */
public class PlaylistPage {

    public interface OnOpen {
        void onOpen(PlaylistStore.Playlist playlist);
    }

    private final Context context;
    private final OnOpen onOpen;
    private final List<PlaylistStore.Playlist> playlists = new ArrayList<>();
    private RecyclerView list;

    /** ★ topInset=false：本页被叠在其它已避让状态栏的区块之下时不再重复留白。 */
    private boolean topInset = true;

    public PlaylistPage(Context context, OnOpen onOpen) {
        this.context = context;
        this.onOpen = onOpen;
    }

    public PlaylistPage(Context context, OnOpen onOpen, boolean topInset) {
        this(context, onOpen);
        this.topInset = topInset;
    }

    public View build() {
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(MusicTokens.SURFACE);

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(ResUtil.dp2px(16),
            (topInset ? statusBar() : 0) + ResUtil.dp2px(MusicTokens.HEADER_EXTRA_TOP),
            ResUtil.dp2px(16), ResUtil.dp2px(8));
        TextView title = new TextView(context);
        title.setText("播放列表");
        title.setTextSize(MusicTokens.TITLE_SIZE);
        title.setTextColor(MusicTokens.ON_SURFACE);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        header.addView(title, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView add = new TextView(context);
        add.setText("＋ 新建");
        add.setTextSize(13f);
        add.setTextColor(MusicTokens.PRIMARY);
        add.setPadding(ResUtil.dp2px(10), ResUtil.dp2px(6), ResUtil.dp2px(10), ResUtil.dp2px(6));
        add.setOnClickListener(v -> promptName("新建歌单", "", name -> {
            playlists.add(PlaylistStore.get(context).create(name));
            list.getAdapter().notifyDataSetChanged();
        }));
        header.addView(add);
        root.addView(header);

        list = new RecyclerView(context);
        list.setLayoutManager(new LinearLayoutManager(context));
        list.setAdapter(new Adapter());
        root.addView(list, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        refresh();
        return root;
    }

    private void refresh() {
        playlists.clear();
        playlists.addAll(PlaylistStore.get(context).load());
        if (list != null) list.getAdapter().notifyDataSetChanged();
    }

    private void promptName(String dialogTitle, String initial, NameCallback callback) {
        EditText input = new EditText(context);
        input.setText(initial);
        input.setHint("歌单名称");
        new android.app.AlertDialog.Builder(context)
            .setTitle(dialogTitle)
            .setView(input)
            .setPositiveButton("确定", (d, w) -> {
                String name = input.getText().toString().trim();
                if (!name.isEmpty()) callback.onName(name);
            })
            .setNegativeButton("取消", null)
            .show();
    }

    interface NameCallback {
        void onName(String name);
    }

    private int statusBar() {
        int id = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? context.getResources().getDimensionPixelSize(id) : 0;
    }

    private class Adapter extends RecyclerView.Adapter<Adapter.VH> {
        @Override
        public VH onCreateViewHolder(ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(parent.getContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(ResUtil.dp2px(16), ResUtil.dp2px(12), ResUtil.dp2px(16), ResUtil.dp2px(12));
            return new VH(row);
        }

        @Override
        public void onBindViewHolder(VH holder, int position) {
            PlaylistStore.Playlist playlist = playlists.get(position);
            LinearLayout row = holder.row;
            row.removeAllViews();

            LinearLayout col = new LinearLayout(row.getContext());
            col.setOrientation(LinearLayout.VERTICAL);
            TextView name = new TextView(row.getContext());
            name.setText(playlist.name);
            name.setTextSize(15f);
            name.setTextColor(MusicTokens.ON_SURFACE);
            name.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
            col.addView(name);
            TextView sub = new TextView(row.getContext());
            sub.setText(playlist.tracks.size() + " 首");
            sub.setTextSize(12f);
            sub.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            sub.setPadding(0, ResUtil.dp2px(3), 0, 0);
            col.addView(sub);
            row.addView(col, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView rename = new TextView(row.getContext());
            rename.setText("重命名");
            rename.setTextSize(12f);
            rename.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            rename.setPadding(ResUtil.dp2px(10), ResUtil.dp2px(8), ResUtil.dp2px(10), ResUtil.dp2px(8));
            rename.setOnClickListener(v -> promptName("重命名歌单", playlist.name, newName -> {
                PlaylistStore.get(context).rename(playlist.id, newName);
                refresh();
            }));
            row.addView(rename);

            TextView del = new TextView(row.getContext());
            del.setText("删除");
            del.setTextSize(12f);
            del.setTextColor(0xFFFF6B6B);
            del.setPadding(ResUtil.dp2px(10), ResUtil.dp2px(8), ResUtil.dp2px(10), ResUtil.dp2px(8));
            del.setOnClickListener(v -> {
                PlaylistStore.get(context).delete(playlist.id);
                refresh();
            });
            row.addView(del);

            row.setOnClickListener(v -> {
                if (onOpen != null) onOpen.onOpen(playlist);
            });
        }

        @Override
        public int getItemCount() {
            return playlists.size();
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
