package com.fongmi.android.tv.music;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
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
        TextView back = new TextView(this);
        back.setText("‹");
        back.setTextSize(30f);
        back.setTextColor(MusicTokens.ON_SURFACE);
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

        list = new RecyclerView(this);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setAdapter(new Adapter());
        root.addView(list, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        mBinding.root.removeAllViews();
        mBinding.root.addView(root, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void refresh() {
        tracks.clear();
        for (PlaylistStore.Playlist p : PlaylistStore.get(this).load()) {
            if (p.id.equals(playlistId)) {
                tracks.addAll(p.tracks);
                break;
            }
        }
        if (list != null) list.getAdapter().notifyDataSetChanged();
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
                    com.fongmi.android.tv.music.play.MusicPlayback.play(
                        PlaylistDetailActivity.this, music,
                        () -> runOnUiThread(() -> startActivity(new android.content.Intent(
                            PlaylistDetailActivity.this, MusicPlayActivity.class))));
                } else {
                    MusicPlayer.get().play(tr.dataUri != null && !tr.dataUri.isEmpty()
                        ? tr.dataUri : tr.path, null, tr.title, tr.artist, null);
                    startActivity(new android.content.Intent(PlaylistDetailActivity.this, MusicPlayActivity.class));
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
