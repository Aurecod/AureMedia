package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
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

    /** ★ 点已下载条目 → 用应用内播放器播放（对齐栖弦 onPlay，不跳外部播放器）。 */
    public interface OnPlay { void onPlay(DownloadStore.Entry entry); }

    private OnPlay onPlay;

    public DownloadPage(Context context) {
        this.context = context;
    }

    public void setOnPlay(OnPlay onPlay) {
        this.onPlay = onPlay;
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
                // ★ 自绘底部 Sheet：本 App 定制主题下 AlertDialog 的 setItems 列表渲染不出来
                //   （build-101 用 WebHtvAlertDialogBuilder 后用户仍看不到选项），改自绘。
                showDeleteSheet(ctx, e, canFile);
            });
            subRow.addView(del);
            row.addView(subRow);
            // ★ 点击已下载条目：应用内播放器播放（对齐栖弦 onPlay，不再跳外部播放器）
            final String path = entry.savedPath;
            final DownloadStore.Entry e2 = entry;
            if (entry.isCompleted() && path != null && !path.isEmpty()) {
                row.setOnClickListener(v -> {
                    if (onPlay != null) {
                        onPlay.onPlay(e2);
                    } else {
                        openLocal(row.getContext(), path);
                    }
                });
            } else {
                row.setOnClickListener(null);
            }
        }

        /**
         * ★ 删除确认底部 Sheet（对齐栖弦 _confirmRemove 的三个按钮）。
         * 有文件：取消 / 只删记录 / 记录和文件都删；无文件：取消 / 删除记录。
         */
        private void showDeleteSheet(final Context ctx, final DownloadStore.Entry e,
                                     final boolean canFile) {
            final android.app.Dialog dialog = new android.app.Dialog(
                ctx, android.R.style.Theme_Translucent_NoTitleBar);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            LinearLayout root = new LinearLayout(ctx);
            root.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(MusicTokens.SURFACE_CONTAINER);
            bg.setCornerRadii(new float[]{
                MusicTokens.dp(ctx, 28), MusicTokens.dp(ctx, 28),
                MusicTokens.dp(ctx, 28), MusicTokens.dp(ctx, 28), 0, 0, 0, 0});
            root.setBackground(bg);
            root.setPadding(0, 0, 0, MusicTokens.dp(ctx, 12));

            // 标题
            TextView title = new TextView(ctx);
            title.setText("删除下载记录？");
            title.setTextSize(18);
            title.setTextColor(MusicTokens.ON_SURFACE);
            title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            title.setPadding(MusicTokens.dp(ctx, 20), MusicTokens.dp(ctx, 20),
                MusicTokens.dp(ctx, 20), MusicTokens.dp(ctx, 6));
            root.addView(title, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            // 说明
            TextView sub = new TextView(ctx);
            sub.setText(canFile
                ? "可以只删除应用内记录，也可以同时删除已保存的音乐文件。"
                : "只会删除应用内记录，不会影响本地文件。");
            sub.setTextSize(13);
            sub.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            sub.setPadding(MusicTokens.dp(ctx, 20), 0, MusicTokens.dp(ctx, 20), MusicTokens.dp(ctx, 16));
            root.addView(sub, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            // 按钮行（水平，右对齐）
            LinearLayout btnRow = new LinearLayout(ctx);
            btnRow.setOrientation(LinearLayout.HORIZONTAL);
            btnRow.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            btnRow.setPadding(MusicTokens.dp(ctx, 16), 0, MusicTokens.dp(ctx, 16), 0);
            root.addView(btnRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            btnRow.addView(deleteButton(ctx, "取消", MusicTokens.ON_SURFACE, false,
                v -> dialog.dismiss()));

            if (canFile) {
                btnRow.addView(deleteButton(ctx, "只删记录", MusicTokens.ON_SURFACE, false, v -> {
                    DownloadStore.get(ctx).delete(e.id);
                    com.fongmi.android.tv.utils.Notify.show("下载记录已删除");
                    refresh();
                    dialog.dismiss();
                }));
                btnRow.addView(deleteButton(ctx, "记录和文件都删",
                    0xFFFFB4AB, true, v -> {
                    if (!deleteLocalFile(ctx, e.savedPath)) {
                        com.fongmi.android.tv.utils.Notify.show("文件删除失败");
                        return;
                    }
                    DownloadStore.get(ctx).delete(e.id);
                    com.fongmi.android.tv.utils.Notify.show("记录和文件已删除");
                    refresh();
                    dialog.dismiss();
                }));
            } else {
                btnRow.addView(deleteButton(ctx, "删除记录", MusicTokens.ON_SURFACE, true, v -> {
                    DownloadStore.get(ctx).delete(e.id);
                    com.fongmi.android.tv.utils.Notify.show("下载记录已删除");
                    refresh();
                    dialog.dismiss();
                }));
            }

            dialog.setContentView(root);
            Window w = dialog.getWindow();
            if (w != null) {
                w.setWindowAnimations(android.R.style.Animation_Dialog);
                w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
                w.setGravity(Gravity.BOTTOM);
            }
            dialog.show();
        }

        /** Sheet 内的胶囊按钮。 */
        private TextView deleteButton(Context ctx, String label, int textColor,
                                     boolean emphasized, View.OnClickListener onClick) {
            TextView b = new TextView(ctx);
            b.setText(label);
            b.setTextSize(14);
            b.setTextColor(textColor);
            b.setTypeface(emphasized
                ? Typeface.create("sans-serif-medium", Typeface.BOLD)
                : Typeface.create("sans-serif", Typeface.NORMAL));
            b.setGravity(Gravity.CENTER);
            b.setPadding(MusicTokens.dp(ctx, 16), MusicTokens.dp(ctx, 12),
                MusicTokens.dp(ctx, 16), MusicTokens.dp(ctx, 12));
            if (emphasized) {
                GradientDrawable pill = new GradientDrawable();
                pill.setColor(0x14FFB4AB);
                pill.setCornerRadius(MusicTokens.dp(ctx, 999));
                b.setBackground(pill);
            }
            b.setOnClickListener(onClick);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, MusicTokens.dp(ctx, 4), 0);
            b.setLayoutParams(lp);
            return b;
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
        /**
         * 删除已保存的下载文件。
         * content:// 走 ContentResolver：MediaStore 的 delete() 常返回 0 即使删除成功，
         * 所以删除后复查 URI 是否仍存在，据此判断结果（否则永远提示"文件删除失败"）。
         */
        private boolean deleteLocalFile(Context c, String path) {
            try {
                if (path.startsWith("content://")) {
                    android.net.Uri u = android.net.Uri.parse(path);
                    int n = c.getContentResolver().delete(u, null, null);
                    return n > 0 || !uriStillExists(c, u);
                }
                java.io.File f = new java.io.File(path);
                return f.exists() && f.delete();
            } catch (Throwable t) {
                return false;
            }
        }

        /** content:// URI 是否仍能读到（复查删除是否生效）。 */
        private boolean uriStillExists(Context c, android.net.Uri u) {
            try (android.database.Cursor cur = c.getContentResolver()
                    .query(u, null, null, null, null)) {
                return cur != null && cur.moveToFirst();
            } catch (Throwable t) {
                return true;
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
