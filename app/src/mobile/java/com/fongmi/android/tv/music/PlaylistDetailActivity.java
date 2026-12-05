package com.fongmi.android.tv.music;

import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.ActivityMusicPlayBinding;
import com.fongmi.android.tv.music.play.MusicPlayer;
import com.fongmi.android.tv.music.store.PlaylistStore;
import com.fongmi.android.tv.music.ui.MusicTokens;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * ★ 播放列表详情页 —— 对标 CyShineMusic PlaylistDetailPage。
 * 曲目列表 + 点曲播放 + 移除曲目。
 */
public class PlaylistDetailActivity extends BaseActivity {

    private ActivityMusicPlayBinding mBinding;
    private String playlistId;
    private final List<PlaylistStore.Track> tracks = new ArrayList<>();
    private RecyclerView list;
    /** ★ 折叠头（对齐栖弦 expanding_header_search / immersive_playlist_chrome）。 */
    private LinearLayout collapseHost;
    private TextView summaryView;
    private int collapseRange;

    @Override
    protected ViewBinding getBinding() {
        if (mBinding == null) {
            mBinding = ActivityMusicPlayBinding.inflate(getLayoutInflater());
        }
        return mBinding;
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        playlistId = getIntent().getStringExtra("playlistId");
        build();
        refresh();
    }

    private void build() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(MusicTokens.SURFACE);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        header.setPadding(ResUtil.dp2px(8), statusBar() + ResUtil.dp2px(8),
            ResUtil.dp2px(16), ResUtil.dp2px(8));
        ImageView back = new ImageView(this);
        back.setImageResource(com.fongmi.android.tv.R.drawable.ic_action_back);
        back.setColorFilter(MusicTokens.ON_SURFACE);
        back.setScaleType(ImageView.ScaleType.CENTER);
        back.setPadding(ResUtil.dp2px(12), 0, ResUtil.dp2px(12), 0);
        back.setOnClickListener(v -> finish());
        header.addView(back);
        TextView title = new TextView(this);
        title.setText("播放列表");
        title.setTextSize(MusicTokens.TITLE_SIZE);
        title.setTextColor(MusicTokens.ON_SURFACE);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        header.addView(title);
        root.addView(header);

        // ★ 折叠头：歌单名 + 「N 首 · 总时长」+ 播放全部 / 随机播放
        collapseHost = new LinearLayout(this);
        collapseHost.setOrientation(LinearLayout.VERTICAL);
        LinearLayout inner = new LinearLayout(this);
        inner.setOrientation(LinearLayout.HORIZONTAL);
        inner.setGravity(android.view.Gravity.CENTER_VERTICAL);
        inner.setPadding(ResUtil.dp2px(20), ResUtil.dp2px(10), ResUtil.dp2px(20), ResUtil.dp2px(14));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView pname = new TextView(this);
        pname.setText("播放列表");
        pname.setTextSize(20f);
        pname.setTextColor(MusicTokens.ON_SURFACE);
        pname.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.BOLD));
        texts.addView(pname, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        summaryView = new TextView(this);
        summaryView.setTextSize(13f);
        summaryView.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        summaryView.setPadding(0, ResUtil.dp2px(4), 0, 0);
        texts.addView(summaryView, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        inner.addView(texts, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView playAll = new TextView(this);
        playAll.setText("播放全部");
        playAll.setTextSize(13f);
        playAll.setTextColor(MusicTokens.ON_PRIMARY);
        GradientDrawable pabg = new GradientDrawable();
        pabg.setColor(MusicTokens.PRIMARY);
        pabg.setCornerRadius(ResUtil.dp2px(999));
        playAll.setBackground(pabg);
        playAll.setPadding(ResUtil.dp2px(16), ResUtil.dp2px(8), ResUtil.dp2px(16), ResUtil.dp2px(8));
        playAll.setOnClickListener(v -> playAll(false));
        inner.addView(playAll);
        View gap = new View(this);
        inner.addView(gap, new LinearLayout.LayoutParams(ResUtil.dp2px(8), 1));
        TextView shuffle = new TextView(this);
        shuffle.setText("随机");
        shuffle.setTextSize(13f);
        shuffle.setTextColor(MusicTokens.PRIMARY);
        GradientDrawable sbg2 = new GradientDrawable();
        sbg2.setColor(MusicTokens.SURFACE_HIGH);
        sbg2.setCornerRadius(ResUtil.dp2px(999));
        shuffle.setBackground(sbg2);
        shuffle.setPadding(ResUtil.dp2px(16), ResUtil.dp2px(8), ResUtil.dp2px(16), ResUtil.dp2px(8));
        shuffle.setOnClickListener(v -> playAll(true));
        inner.addView(shuffle);
        // ★ 批量下载（对齐栖弦 playlist_batch_download_bar）
        TextView downloadAll = new TextView(this);
        downloadAll.setText("下载");
        downloadAll.setTextSize(13f);
        downloadAll.setTextColor(MusicTokens.PRIMARY);
        GradientDrawable dabg = new GradientDrawable();
        dabg.setColor(MusicTokens.SURFACE_HIGH);
        dabg.setCornerRadius(ResUtil.dp2px(999));
        downloadAll.setBackground(dabg);
        downloadAll.setPadding(ResUtil.dp2px(16), ResUtil.dp2px(8),
            ResUtil.dp2px(16), ResUtil.dp2px(8));
        downloadAll.setOnClickListener(v -> downloadAll());
        View dgap = new View(this);
        inner.addView(dgap, new LinearLayout.LayoutParams(ResUtil.dp2px(8), 1));
        inner.addView(downloadAll);
        collapseHost.addView(inner, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(collapseHost, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        list = new RecyclerView(this);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(new Adapter());
        // ★ 折叠头随滚动收起（对齐栖弦 expanding_header_search）
        collapseRange = ResUtil.dp2px(96);
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(RecyclerView rv, int dx, int dy) {
                if (collapseHost == null || collapseRange <= 0) return;
                LinearLayoutManager lm = (LinearLayoutManager) rv.getLayoutManager();
                if (lm == null) return;
                int off = lm.findFirstVisibleItemPosition() * ResUtil.dp2px(56);
                float p = Math.min(1f, off / (float) collapseRange);
                collapseHost.setAlpha(1f - p);
                collapseHost.setTranslationY(-collapseRange * p * 0.35f);
            }
        });
        root.addView(list, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ★ 宽屏（sw600dp / 横屏）：左列头部+摘要，右列曲目（对齐栖弦 playlist_wide_layout）
        if (isWide()) {
            root.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);
            left.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 0.42f));
            left.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            left.addView(collapseHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            root.addView(left);
            root.addView(list, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, 0.58f));
        }

        mBinding.root.removeAllViews();
        mBinding.root.addView(root, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // ★ 迷你播放条（对齐栖弦：歌单页起播后常驻底部）
        com.fongmi.android.tv.music.ui.MiniPlayerBar mini =
            new com.fongmi.android.tv.music.ui.MiniPlayerBar(this,
                () -> startActivity(new Intent(this, MusicPlayActivity.class)));
        FrameLayout.LayoutParams miniLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ResUtil.dp2px(50), android.view.Gravity.BOTTOM);
        miniLp.bottomMargin = ResUtil.dp2px(16);
        mBinding.root.addView(mini, miniLp);
    }

    private void refresh() {
        tracks.clear();
        for (PlaylistStore.Playlist p : PlaylistStore.get(this).load()) {
            if (p.id.equals(playlistId)) {
                tracks.addAll(p.tracks);
                break;
            }
        }
        if (summaryView != null) {
            long total = 0;
            for (PlaylistStore.Track t : tracks) total += t.durationMs;
            summaryView.setText(tracks.size() + " 首"
                + (total > 0 ? " · " + fmtMs(total) : ""));
        }
        if (list != null) list.getAdapter().notifyDataSetChanged();
    }

    /** ★ 播放全部（整单入队 + 播第一首；随机则打乱后入队）。 */
    private void playAll(boolean shuffle) {
        if (tracks.isEmpty()) {
            com.fongmi.android.tv.utils.Notify.show("歌单还是空的");
            return;
        }
        List<com.fongmi.android.tv.music.model.MusicInfo> queue = new ArrayList<>();
        for (PlaylistStore.Track t : tracks) queue.add(trackToMusicInfo(t));
        if (shuffle) java.util.Collections.shuffle(queue);
        MusicPlayer.get().setQueue(queue, 0);
        // ★ 只起播，不跳播放页（对齐栖弦）
        com.fongmi.android.tv.music.play.MusicPlayback.play(this, queue.get(0), null);
    }

    /** ★ 宽屏判定（sw600dp / 横屏，对齐栖弦 wide 布局）。 */
    private boolean isWide() {
        return getResources().getDisplayMetrics().widthPixels
            > getResources().getDisplayMetrics().density * 600;
    }

    /** ★ 下载整单（逐首走 MusicDownloader，含 AM 内置客户端）。 */
    private void downloadAll() {
        if (tracks.isEmpty()) {
            com.fongmi.android.tv.utils.Notify.show("歌单还是空的");
            return;
        }
        int n = 0;
        for (PlaylistStore.Track t : tracks) {
            com.fongmi.android.tv.music.download.MusicDownloader.download(trackToMusicInfo(t));
            n++;
        }
        com.fongmi.android.tv.utils.Notify.show("已加入下载队列 " + n + " 首");
    }

    private int statusBar() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : 0;
    }

    /** ★ 本地歌单曲目 → MusicInfo（平台歌曲走音源解析）。source 为平台 code。 */
    private com.fongmi.android.tv.music.model.MusicInfo trackToMusicInfo(PlaylistStore.Track tr) {
        com.fongmi.android.tv.music.model.MusicInfo m = new com.fongmi.android.tv.music.model.MusicInfo();
        m.id = tr.path == null ? "" : tr.path;
        m.name = tr.title == null ? "" : tr.title;
        m.singer = tr.artist == null ? "" : tr.artist;
        m.source = com.fongmi.android.tv.music.model.MusicSource.fromCode(tr.source);
        m.interval = fmtMs(tr.durationMs);
        com.fongmi.android.tv.music.model.MusicMeta meta = new com.fongmi.android.tv.music.model.MusicMeta();
        meta.songId = m.id;
        m.meta = meta;
        return m;
    }

    /** durationMs → "mm:ss" 或 "hh:mm:ss"。 */
    private static String fmtMs(long ms) {
        if (ms <= 0) return "";
        long sec = ms / 1000;
        long h = sec / 3600, min = (sec % 3600) / 60, s = sec % 60;
        if (h > 0) return String.format(java.util.Locale.US, "%d:%02d:%02d", h, min, s);
        return String.format(java.util.Locale.US, "%d:%02d", min, s);
    }

    private class Adapter extends RecyclerView.Adapter<Adapter.VH> {
        @Override
        public VH onCreateViewHolder(ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(parent.getContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setPadding(ResUtil.dp2px(12), ResUtil.dp2px(8), ResUtil.dp2px(8), ResUtil.dp2px(8));
            return new VH(row);
        }

        @Override
        public void onBindViewHolder(VH holder, int position) {
            PlaylistStore.Track track = tracks.get(position);
            LinearLayout row = holder.row;
            row.removeAllViews();

            TextView index = new TextView(row.getContext());
            index.setText(String.valueOf(position + 1));
            index.setTextSize(13f);
            index.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            index.setGravity(android.view.Gravity.CENTER);
            index.setWidth(ResUtil.dp2px(32));
            row.addView(index);

            LinearLayout info = new LinearLayout(row.getContext());
            info.setOrientation(LinearLayout.VERTICAL);
            info.setPadding(ResUtil.dp2px(4), 0, 0, 0);
            TextView name = new TextView(row.getContext());
            name.setText(track.title == null || track.title.isEmpty() ? track.path : track.title);
            name.setTextSize(14f);
            name.setTextColor(MusicTokens.ON_SURFACE);
            name.setMaxLines(1);
            info.addView(name);
            TextView sub = new TextView(row.getContext());
            sub.setText(track.artist == null || track.artist.isEmpty() ? "未知歌手" : track.artist);
            sub.setTextSize(11f);
            sub.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            sub.setPadding(0, ResUtil.dp2px(3), 0, 0);
            info.addView(sub);
            row.addView(info, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView remove = new TextView(row.getContext());
            remove.setText("移除");
            remove.setTextSize(12f);
            remove.setTextColor(0xFFFF6B6B);
            remove.setPadding(ResUtil.dp2px(10), ResUtil.dp2px(8), ResUtil.dp2px(10), ResUtil.dp2px(8));
            remove.setOnClickListener(v -> {
                // 简化：移除后重建（PlaylistStore 无单曲移除，重存整单）
                List<PlaylistStore.Playlist> all = PlaylistStore.get(PlaylistDetailActivity.this).load();
                for (PlaylistStore.Playlist p : all) {
                    if (p.id.equals(playlistId)) {
                        p.tracks.remove(track);
                        break;
                    }
                }
                PlaylistStore.get(PlaylistDetailActivity.this).saveAll(all);
                refresh();
            });
            row.addView(remove);

            row.setOnClickListener(v -> {
                PlaylistStore.Track tr = tracks.get(position);
                // ★ 修复：平台歌曲（source 非空）不能把歌曲 ID 当 URL 直接播（无 Referer 失败），
                //   走 MusicPlayback 音源解析链；本地文件（dataUri）才直接播。
                if (tr.source != null && !tr.source.isEmpty()) {
                    com.fongmi.android.tv.music.model.MusicInfo music = trackToMusicInfo(tr);
                    // ★ 整单入队 + 播选中那首（对齐栖弦 playFromPlaylistQueue(entry, queue)）；
                    //   只起播不跳页（栖弦：迷你条显示，留在当前页）
                    java.util.List<com.fongmi.android.tv.music.model.MusicInfo> list =
                        new java.util.ArrayList<>();
                    for (PlaylistStore.Track t : tracks) list.add(trackToMusicInfo(t));
                    int idx = position < list.size() ? position : 0;
                    MusicPlayer.get().setQueue(list, idx);
                    com.fongmi.android.tv.music.play.MusicPlayback.play(
                        PlaylistDetailActivity.this, music, null);
                } else {
                    MusicPlayer.get().play(tr.dataUri != null && !tr.dataUri.isEmpty()
                        ? tr.dataUri : tr.path, null, tr.title, tr.artist, null);
                }
            });
        }

        @Override
        public int getItemCount() {
            return tracks.size();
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
