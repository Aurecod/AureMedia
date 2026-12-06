package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.music.store.DownloadStore;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * ★ 下载页 —— 对标 CyShineMusic DownloadHistoryPage。
 * 下载历史列表（已完成/失败），显示名称/歌手/状态/大小。
 */
public class DownloadPage {

    private final Context context;
    private final List<DownloadStore.Entry> entries = new ArrayList<>();
    private RecyclerView list;
    private LinearLayout emptyHost;

    public DownloadPage(Context context) {
        this.context = context;
    }

    public ViewGroup build() {
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(MusicTokens.SURFACE);

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(ResUtil.dp2px(16), statusBar() + ResUtil.dp2px(MusicTokens.HEADER_EXTRA_TOP),
            ResUtil.dp2px(16), ResUtil.dp2px(8));
        TextView title = new TextView(context);
        title.setText("下载");
        title.setTextSize(MusicTokens.TITLE_SIZE);
        title.setTextColor(MusicTokens.ON_SURFACE);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        header.addView(title);
        root.addView(header);

        list = new RecyclerView(context);
        list.setLayoutManager(new LinearLayoutManager(context));
        list.setAdapter(new Adapter());
        root.addView(list, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ★ 空态（对齐栖弦 download_history_page 空态）
        emptyHost = new LinearLayout(context);
        emptyHost.setOrientation(LinearLayout.VERTICAL);
        emptyHost.setGravity(Gravity.CENTER);
        emptyHost.setPadding(ResUtil.dp2px(32), ResUtil.dp2px(24),
            ResUtil.dp2px(32), ResUtil.dp2px(24));
        emptyHost.setVisibility(View.GONE);
        TextView et = new TextView(context);
        et.setText("还没有下载记录");
        et.setTextSize(16f);
        et.setTextColor(MusicTokens.ON_SURFACE);
        et.setGravity(Gravity.CENTER);
        emptyHost.addView(et, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView es = new TextView(context);
        es.setText("在歌曲菜单里选择「下载歌曲」后会出现在这里");
        es.setTextSize(13f);
        es.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        es.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = ResUtil.dp2px(8);
        emptyHost.addView(es, slp);
        root.addView(emptyHost, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        refresh();
        return root;
    }

    private void refresh() {
        entries.clear();
        entries.addAll(DownloadStore.get(context).load());
        if (list != null) list.getAdapter().notifyDataSetChanged();
        boolean empty = entries.isEmpty();
        if (list != null) list.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (emptyHost != null) emptyHost.setVisibility(empty ? View.VISIBLE : View.GONE);
    }

    private int statusBar() {
        int id = context.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? context.getResources().getDimensionPixelSize(id) : 0;
    }

    private class Adapter extends RecyclerView.Adapter<Adapter.VH> {
        @Override
        public VH onCreateViewHolder(ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(parent.getContext());
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(ResUtil.dp2px(16), ResUtil.dp2px(10), ResUtil.dp2px(16), ResUtil.dp2px(10));
            return new VH(row);
        }

        @Override
        public void onBindViewHolder(VH holder, int position) {
            DownloadStore.Entry entry = entries.get(position);
            LinearLayout row = holder.row;
            row.removeAllViews();

            TextView name = new TextView(row.getContext());
            name.setText(entry.name == null || entry.name.isEmpty() ? "未知歌曲" : entry.name);
            name.setTextSize(14f);
            name.setTextColor(MusicTokens.ON_SURFACE);
            name.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
            name.setMaxLines(1);
            row.addView(name);

            LinearLayout subRow = new LinearLayout(row.getContext());
            subRow.setOrientation(LinearLayout.HORIZONTAL);
            subRow.setPadding(0, ResUtil.dp2px(3), 0, 0);
            TextView sub = new TextView(row.getContext());
            sub.setText((entry.singer == null || entry.singer.isEmpty() ? "未知歌手" : entry.singer)
                + " · " + statusLabel(entry));
            sub.setTextSize(11f);
            sub.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            subRow.addView(sub);
            TextView del = new TextView(subRow.getContext());
            del.setText("删除");
            del.setTextSize(11f);
            del.setTextColor(0xFFFFB4AB);
            del.setPadding(ResUtil.dp2px(10), ResUtil.dp2px(2), 0, 0);
            final DownloadStore.Entry e = entry;
            final Context ctx = row.getContext();
            del.setOnClickListener(v -> {
                // ★ 删除选项（对齐栖弦 _confirmRemove）：有文件 → 取消/只删记录/记录和文件都删
                final boolean canFile = e.isCompleted()
                    && e.savedPath != null && !e.savedPath.isEmpty();
                String[] opts = canFile
                    ? new String[]{"只删记录", "记录和文件都删"}
                    : new String[]{"删除记录"};
                new com.fongmi.android.tv.theme.WebHtvAlertDialogBuilder(ctx)
                    .setTitle("删除下载记录？")
                    .setMessage(canFile
                        ? "可以只删除应用内记录，也可以同时删除已保存的音乐文件。"
                        : "只会删除应用内记录，不会影响本地文件。")
                    .setItems(opts, (d, which) -> {
                        boolean delFile = canFile && which == 1;
                        if (delFile) {
                            if (!deleteLocalFile(ctx, e.savedPath)) {
                                com.fongmi.android.tv.utils.Notify.show("文件删除失败");
                                return;
                            }
                        }
                        DownloadStore.get(ctx).delete(e.id);
                        com.fongmi.android.tv.utils.Notify.show(
                            delFile ? "记录和文件已删除" : "下载记录已删除");
                        refresh();
                    })
                    .setNegativeButton("取消", null)
                    .show();
            });
            subRow.addView(del);
            row.addView(subRow);
            // ★ 点击已下载条目：用系统播放器打开本地文件
            final String path = entry.savedPath;
            if (entry.isCompleted() && path != null && !path.isEmpty()) {
                row.setOnClickListener(v -> openLocal(row.getContext(), path));
            } else {
                row.setOnClickListener(null);
            }
        }

        private void openLocal(Context c, String path) {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW);
                // ★ content://（SAF 树写入的下载）与绝对路径都要能打开
                if (path.startsWith("content://")) {
                    i.setDataAndType(android.net.Uri.parse(path), "audio/*");
                } else {
                    i.setDataAndType(android.net.Uri.fromFile(new java.io.File(path)), "audio/*");
                }
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(i);
            } catch (Throwable t) {
                com.fongmi.android.tv.utils.Notify.show("无法打开：" + path);
            }
        }

        /** 删除已保存的下载文件（content:// 走 ContentResolver，绝对路径走 File）。 */
        private boolean deleteLocalFile(Context c, String path) {
            try {
                if (path.startsWith("content://")) {
                    return c.getContentResolver().delete(android.net.Uri.parse(path), null, null) > 0;
                }
                java.io.File f = new java.io.File(path);
                return f.exists() && f.delete();
            } catch (Throwable t) {
                return false;
            }
        }

        @Override
        public int getItemCount() {
            return entries.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final LinearLayout row;
            VH(LinearLayout row) {
                super(row);
                this.row = row;
            }
        }
    }

    private String statusLabel(DownloadStore.Entry entry) {
        if ("failed".equals(entry.status)) return "下载失败";
        if ("downloading".equals(entry.status)) return "下载中";
        return "已下载";
    }
}
