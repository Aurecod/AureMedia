package com.fongmi.android.tv.music;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.ActivityMusicPlayBinding;
import com.fongmi.android.tv.music.api.MusicPlatformApi;
import com.fongmi.android.tv.music.model.MusicInfo;
import com.fongmi.android.tv.music.model.MusicSource;
import com.fongmi.android.tv.music.model.Quality;
import com.fongmi.android.tv.music.play.MusicPlayer;
import com.fongmi.android.tv.music.source.MusicSourceManager;
import com.fongmi.android.tv.music.store.MusicSourceRecord;
import com.fongmi.android.tv.music.store.MusicSourceStore;
import com.fongmi.android.tv.music.ui.LeaderboardCatalog;
import com.fongmi.android.tv.music.ui.MusicTokens;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.ResUtil;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 榜单详情页 —— 对标 CyShineMusic 在线播放列表详情（歌曲列表 + 点歌播放）。
 * 数据：MusicPlatformApi.load（wy/tx/kg/kw）→ MusicInfo 列表；点歌 → 启用音源 resolve → 播放。
 */
public class LeaderboardDetailActivity extends BaseActivity {

    private ActivityMusicPlayBinding mBinding;
    private MusicSourceManager manager;
    private MusicSourceStore store;
    private RecyclerView list;
    private TextView statusText;
    private final List<MusicInfo> tracks = new ArrayList<>();

    @Override
    protected ViewBinding getBinding() {
        if (mBinding == null) {
            mBinding = ActivityMusicPlayBinding.inflate(getLayoutInflater());
        }
        return mBinding;
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        manager = new MusicSourceManager();
        store = new MusicSourceStore(this);
        String boardId = getIntent().getStringExtra("boardId");
        String boardName = getIntent().getStringExtra("boardName");
        String source = getIntent().getStringExtra("source");
        if (source == null) source = "wy";

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setBackgroundColor(MusicTokens.SURFACE);

        // 顶部 chrome：返回 + 标题
        LinearLayout chrome = new LinearLayout(this);
        chrome.setOrientation(LinearLayout.HORIZONTAL);
        chrome.setGravity(Gravity.CENTER_VERTICAL);
        chrome.setPadding(dp(4), dp(12), dp(16), dp(4));
        TextView back = text("‹", 30, MusicTokens.ON_SURFACE);
        back.setPadding(dp(12), 0, dp(12), 0);
        back.setOnClickListener(v -> finish());
        chrome.addView(back);
        TextView title = text(boardName == null ? "排行榜" : boardName, 17, MusicTokens.ON_SURFACE);
        title.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        chrome.addView(title, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        column.addView(chrome);

        statusText = text("正在加载「" + (boardName == null ? "排行榜" : boardName) + "」…", 13, MusicTokens.ON_SURFACE_VARIANT);
        statusText.setPadding(dp(20), dp(12), dp(20), dp(8));
        column.addView(statusText);

        list = new RecyclerView(this);
        list.setLayoutManager(new LinearLayoutManager(this));
        list.setPadding(0, 0, 0, dp(24));
        list.setAdapter(new TrackAdapter());
        column.addView(list, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        mBinding.root.removeAllViews();
        mBinding.root.addView(column, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        loadTracks(boardId, source);
    }

    private void loadTracks(String boardId, String source) {
        MusicPlatformApi.load(source, boardId, new MusicPlatformApi.Callback() {
            @Override
            public void onResult(List<MusicInfo> result, String name, String coverUrl, String creator) {
                tracks.clear();
                tracks.addAll(result);
                runOnUiThread(() -> {
                    if (tracks.isEmpty()) {
                        statusText.setText("暂无歌曲");
                    } else {
                        statusText.setText("共 " + tracks.size() + " 首");
                    }
                    list.getAdapter().notifyDataSetChanged();
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() -> statusText.setText(message));
            }
        });
    }

    private void playTrack(MusicInfo music) {
        List<String> enabledIds = store.enabledIds();
        MusicSourceRecord source = null;
        for (String id : enabledIds) {
            for (MusicSourceRecord record : store.load()) {
                if (record.id.equals(id) && record.supports(MusicSource.WY)) {
                    source = record;
                    break;
                }
            }
            if (source != null) break;
        }
        if (source == null) {
            Notify.show("请先在设置页导入并启用支持网易云的音源");
            return;
        }
        statusText.setText("正在解析「" + music.name + "」…");
        Quality quality = music.meta == null || music.meta.bestQuality() == null
            ? Quality.K128 : music.meta.bestQuality();
        manager.resolveWithSource(source.runtimeKey(), source.script, music, quality,
            new MusicSourceManager.Callback<Map<String, Object>>() {
                @Override
                public void onResult(Map<String, Object> value) {
                    runOnUiThread(() -> {
                        String url = value.get("url") == null ? "" : String.valueOf(value.get("url"));
                        if (url.isEmpty()) {
                            statusText.setText("音源没有返回播放地址");
                            return;
                        }
                        statusText.setText("");
                        MusicPlayer.get().play(url, headersFor(music.source), music.name, music.singer, music);
                        startActivity(new Intent(LeaderboardDetailActivity.this, MusicPlayActivity.class));
                    });
                }

                @Override
                public void onError(String code, String message) {
                    runOnUiThread(() -> statusText.setText(message));
                }
            });
    }

    private Map<String, String> headersFor(MusicSource source) {
        Map<String, String> headers = new java.util.HashMap<>();
        switch (source) {
            case WY: headers.put("Referer", "https://music.163.com/"); break;
            case TX: headers.put("Referer", "https://y.qq.com/"); break;
            case KW: headers.put("Referer", "http://www.kuwo.cn/"); break;
            case KG: headers.put("Referer", "http://www.kugou.com/"); break;
            default: break;
        }
        return headers;
    }

    @Override
    protected void initEvent() {
    }

    @Override
    protected void onDestroy() {
        if (manager != null) manager.dispose();
        super.onDestroy();
    }

    private TextView text(String str, float sp, int color) {
        TextView tv = new TextView(this);
        tv.setText(str);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        return tv;
    }

    private int dp(int v) {
        return ResUtil.dp2px(v);
    }

    private class TrackAdapter extends RecyclerView.Adapter<TrackAdapter.VH> {
        @Override
        public VH onCreateViewHolder(ViewGroup parent, int viewType) {
            LinearLayout row = new LinearLayout(parent.getContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(20), dp(12), dp(20), dp(12));
            return new VH(row);
        }

        @Override
        public void onBindViewHolder(VH holder, int position) {
            MusicInfo music = tracks.get(position);
            LinearLayout row = holder.row;
            row.removeAllViews();

            TextView index = text(String.valueOf(position + 1), 13, MusicTokens.ON_SURFACE_VARIANT);
            index.setWidth(dp(32));
            row.addView(index);

            LinearLayout info = new LinearLayout(row.getContext());
            info.setOrientation(LinearLayout.VERTICAL);
            TextView name = text(music.name, 15, MusicTokens.ON_SURFACE);
            name.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
                android.graphics.Typeface.NORMAL));
            info.addView(name);
            TextView singer = text(music.singer, 12, MusicTokens.ON_SURFACE_VARIANT);
            singer.setPadding(0, dp(2), 0, 0);
            info.addView(singer);
            row.addView(info, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView duration = text(music.interval == null ? "" : music.interval, 12, MusicTokens.ON_SURFACE_VARIANT);
            row.addView(duration);

            row.setOnClickListener(v -> playTrack(music));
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
