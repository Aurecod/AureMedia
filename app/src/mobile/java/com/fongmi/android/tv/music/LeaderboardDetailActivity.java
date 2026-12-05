package com.fongmi.android.tv.music;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.ActivityMusicPlayBinding;
import com.fongmi.android.tv.music.api.FeaturedPlaylistApi;
import com.fongmi.android.tv.music.api.MusicPlatformApi;
import com.fongmi.android.tv.music.model.MusicInfo;
import com.fongmi.android.tv.music.model.MusicSource;
import com.fongmi.android.tv.music.model.Quality;
import com.fongmi.android.tv.music.play.MusicPlayer;
import com.fongmi.android.tv.music.source.MusicSourceManager;
import com.fongmi.android.tv.music.store.MusicSourceRecord;
import com.fongmi.android.tv.music.store.MusicSourceStore;
import com.fongmi.android.tv.music.ui.MusicTokens;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.ImgUtil;
import com.fongmi.android.tv.utils.Notify;
import com.fongmi.android.tv.utils.ResUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * ★ 在线歌单/榜单详情页 —— 对标 CyShineMusic OnlinePlaylistDetailPage。
 * kind 区分：playlist 精选歌单 / leaderboard 排行榜。
 * 结构：封面头图(clamp(屏高×0.4,320,460)) + 标题27px + 元信息 + 播放全部/收藏 +
 * 搜索框(本地过滤) + 歌曲列表(行高~76, 封面48) + 空态。点歌 → 音源 resolve → 播放。
 */
public class LeaderboardDetailActivity extends BaseActivity {

    private ActivityMusicPlayBinding mBinding;
    private MusicSourceManager manager;
    private MusicSourceStore store;
    private String source = "wy";
    private String kind = "leaderboard";
    private String boardId = "";
    private TextView favButton;
    private boolean faved;
    private String boardName = "";
    private String creator = "";
    private String coverUrl = "";
    private final List<MusicInfo> tracks = new ArrayList<>();
    private final List<MusicInfo> filtered = new ArrayList<>();

    private ImageView headerImage;
    private TextView titleView;
    private TextView metaView;
    private TextView statusText;
    private LinearLayout trackList;
    private TextView emptyView;
    private EditText search;

    @Override
    protected ViewBinding getBinding() {
        if (mBinding == null) {
            mBinding = ActivityMusicPlayBinding.inflate(getLayoutInflater());
        }
        return mBinding;
    }

    @Override
    public void finish() {
        super.finish();
        // ★ 淡出返回（对齐栖弦 FadeTransition）
        overridePendingTransition(com.fongmi.android.tv.R.anim.fade_in,
            com.fongmi.android.tv.R.anim.fade_out);
    }

    @Override
    protected void initView(Bundle savedInstanceState) {
        manager = new MusicSourceManager();
        store = new MusicSourceStore(this);
        this.boardId = getIntent().getStringExtra("boardId");
        if (this.boardId == null) this.boardId = "";
        boardName = getIntent().getStringExtra("boardName") == null
            ? "" : getIntent().getStringExtra("boardName");
        source = getIntent().getStringExtra("source");
        if (source == null) source = "wy";
        kind = getIntent().getStringExtra("kind");
        if (kind == null) kind = "leaderboard";

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(MusicTokens.SURFACE);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(column);

        // ── 封面头图（ImmersivePlaylistHeader）──
        FrameLayout header = new FrameLayout(this);
        int headerH = (int) Math.max(320, Math.min(460, ResUtil.getScreenHeight(this) * 0.4f));
        headerImage = new ImageView(this);
        headerImage.setScaleType(ImageView.ScaleType.CENTER_CROP);
        header.setBackgroundColor(0xFF18181A);
        header.addView(headerImage, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // 顶部黑渐隐 + 底部 surface 渐隐
        View topShade = new View(this);
        topShade.setBackground(new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0x4D000000, 0x00000000}));
        header.addView(topShade, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, headerH / 2));
        View bottomShade = new View(this);
        bottomShade.setBackground(new GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0x00000000, 0x2E101012, MusicTokens.SURFACE}));
        header.addView(bottomShade, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, headerH));
        // 顶栏：返回 + 悬浮标题
        LinearLayout chrome = new LinearLayout(this);
        chrome.setOrientation(LinearLayout.HORIZONTAL);
        chrome.setGravity(Gravity.CENTER_VERTICAL);
        // ★ 避状态栏（EdgeToEdge）
        chrome.setPadding(dp(4), statusBar() + dp(12), dp(16), dp(4));
        ImageView back = new ImageView(this);
        back.setImageResource(com.fongmi.android.tv.R.drawable.ic_action_back);
        back.setColorFilter(Color.WHITE);
        back.setScaleType(ImageView.ScaleType.CENTER);
        back.setPadding(dp(12), 0, dp(12), 0);
        back.setOnClickListener(v -> finish());
        chrome.addView(back);
        column.addView(header, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, headerH));
        header.addView(chrome, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ── PlaylistDetailInfo（标题 27px + 元信息 + 描述槽）──
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(20), dp(20), dp(20), dp(8));
        titleView = text(boardName.isEmpty() ? categoryLabel() + "详情" : boardName, 27, MusicTokens.ON_SURFACE);
        titleView.setTypeface(android.graphics.Typeface.create("sans-serif-bold",
            android.graphics.Typeface.NORMAL));
        titleView.setMaxLines(2);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(titleView);
        metaView = text("正在读取" + categoryLabel() + "信息", 12.5f, MusicTokens.ON_SURFACE_VARIANT);
        metaView.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        metaView.setPadding(0, dp(8), 0, 0);
        metaView.setMaxLines(2);
        info.addView(metaView);
        column.addView(info);

        // ── PlaylistDetailActions（播放全部 + 收藏）──
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setPadding(dp(16), dp(4), dp(16), dp(8));
        TextView playAll = button("▶  播放全部", MusicTokens.PRIMARY, MusicTokens.ON_PRIMARY);
        playAll.setOnClickListener(v -> playAll());
        actions.addView(playAll, new LinearLayout.LayoutParams(0,
            dp(48), 3f));
        TextView fav = button("♡  收藏" + categoryLabel(), MusicTokens.SECONDARY_CONTAINER,
            MusicTokens.ON_SECONDARY_CONTAINER);
        LinearLayout.LayoutParams favLp = new LinearLayout.LayoutParams(0, dp(48), 2f);
        favLp.setMargins(dp(10), 0, 0, 0);
        // ★ 收藏/取消收藏（favorite_playlists_v1）。仅平台歌单可收藏（kind=playlist）。
        favButton = fav;
        faved = com.fongmi.android.tv.music.store.FavoriteStore.get(this).contains(boardId);
        updateFavButton();
        fav.setOnClickListener(v -> toggleFavorite());
        actions.addView(fav, favLp);
        column.addView(actions);

        // ── 搜索框（本地过滤）──
        search = new EditText(this);
        search.setHint("搜索" + categoryLabel() + "中的歌曲");
        search.setHintTextColor(0xFF8A8A8E);
        search.setTextColor(0xFFF5F5F7);
        search.setTextSize(14f);
        search.setBackground(rounded(MusicTokens.SURFACE_CONTAINER, 22));
        search.setPadding(dp(14), dp(8), dp(14), dp(8));
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        searchLp.setMargins(dp(16), dp(4), dp(16), dp(8));
        column.addView(search, searchLp);

        // ── 状态行 + 歌曲列表 + 空态 ──
        statusText = text("正在加载…", 13, MusicTokens.ON_SURFACE_VARIANT);
        statusText.setPadding(dp(20), dp(4), dp(20), dp(4));
        column.addView(statusText);

        trackList = new LinearLayout(this);
        trackList.setOrientation(LinearLayout.VERTICAL);
        column.addView(trackList);

        emptyView = text("这个" + categoryLabel() + "暂时没有可用歌曲", 14, MusicTokens.ON_SURFACE_VARIANT);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setPadding(dp(32), dp(32), dp(32), dp(32));
        emptyView.setVisibility(View.GONE);
        column.addView(emptyView);

        column.addView(new View(this), new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(24)));

        mBinding.root.removeAllViews();
        mBinding.root.addView(scroll, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // ★ 迷你播放条（对齐栖弦：榜单页起播后常驻底部）
        com.fongmi.android.tv.music.ui.MiniPlayerBar mini =
            new com.fongmi.android.tv.music.ui.MiniPlayerBar(this,
                () -> startActivity(new Intent(this, MusicPlayActivity.class)));
        FrameLayout.LayoutParams miniLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(50), Gravity.BOTTOM);
        miniLp.bottomMargin = dp(16);
        mBinding.root.addView(mini, miniLp);

        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                applyFilter(s.toString());
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        });

        loadTracks(boardId);
    }

    private Quality qualityFor(MusicInfo music) {
        String q = com.fongmi.android.tv.music.store.MusicSettings.get(this).playQuality();
        Quality preferred = null;
        switch (q == null ? "highest" : q) {
            case "hires": preferred = Quality.HIRES; break;
            case "flac": preferred = Quality.FLAC; break;
            case "320k": preferred = Quality.K320; break;
            case "128k": preferred = Quality.K128; break;
            default: break;
        }
        if (preferred == null) return music.meta == null || music.meta.bestQuality() == null
            ? Quality.K128 : music.meta.bestQuality();
        return preferred;
    }

    private void loadTracks(String boardId) {
        // ★ 按 kind 分派：精选歌单卡片传的是**歌单 ID**（pl.id），榜单卡片传的才是**榜单 ID**。
        //   两者 ID 空间完全不同——把歌单 ID 当 boardId 喂给 MusicPlatformApi.load()，
        //   等于用歌单号去查榜单详情接口，必然查不到歌 → 详情页空白、播放无歌曲 ID。
        //   故 kind=="playlist" 走歌单详情接口（各平台 playlist/songList 端点），其余走榜单详情。
        MusicPlatformApi.Callback cb = new MusicPlatformApi.Callback() {
            @Override
            public void onResult(List<MusicInfo> result, String name, String coverUrl, String creator) {
                tracks.clear();
                tracks.addAll(result);
                runOnUiThread(() -> {
                    if (name != null && !name.isEmpty() && !boardName.isEmpty() == false) {
                        if (name != null && !name.isEmpty()) {
                            titleView.setText(name);
                        }
                    }
                    if (coverUrl != null && !coverUrl.isEmpty()) {
                        LeaderboardDetailActivity.this.coverUrl = coverUrl;
                        loadHeaderImage(coverUrl);
                    } else if (!result.isEmpty() && result.get(0).meta != null) {
                        String pic = result.get(0).meta.picUrl;
                        if (pic != null && !pic.isEmpty()) {
                            loadHeaderImage(pic);
                        }
                    }
                    if (creator != null && !creator.isEmpty()) {
                        LeaderboardDetailActivity.this.creator = creator;
                    }
                    metaView.setText(buildMeta(result.size()));
                    if (result.isEmpty()) {
                        statusText.setText("共 0 首");
                        emptyView.setVisibility(View.VISIBLE);
                    } else {
                        statusText.setText("共 " + result.size() + " 首");
                        emptyView.setVisibility(View.GONE);
                    }
                    applyFilter(search.getText().toString());
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() -> statusText.setText(message));
            }
        };
        if ("playlist".equals(kind)) {
            // 歌单详情：走各平台歌单端点（FeaturedPlaylistApi.detail），ID 空间与榜单不同。
            FeaturedPlaylistApi.detail(MusicSource.fromCode(source), boardId, 1, 300, cb);
        } else {
            MusicPlatformApi.load(source, boardId, cb);
        }
    }

    private String buildMeta(int count) {
        return platformLabel() + " · " + categoryLabel() + " · "
            + (creator.isEmpty() ? "" : creator + " · ") + count + " 首";
    }

    private void loadHeaderImage(String url) {
        try {
            ImgUtil.load(boardName == null ? "" : boardName, url, headerImage);
        } catch (Throwable e) {
            headerImage.setImageDrawable(null);
        }
    }

    private void applyFilter(String q) {
        filtered.clear();
        String query = q == null ? "" : q.trim().toLowerCase();
        for (MusicInfo m : tracks) {
            if (query.isEmpty() || contains(m, query)) filtered.add(m);
        }
        renderTracks();
    }

    private boolean contains(MusicInfo m, String q) {
        if (m.name != null && m.name.toLowerCase().contains(q)) return true;
        if (m.singer != null && m.singer.toLowerCase().contains(q)) return true;
        if (m.albumName() != null && m.albumName().toLowerCase().contains(q)) return true;
        return false;
    }

    private void renderTracks() {
        trackList.removeAllViews();
        for (int i = 0; i < filtered.size(); i++) {
            trackList.addView(buildTrackRow(filtered.get(i), i));
            if (i < filtered.size() - 1) {
                View divider = new View(this);
                divider.setBackgroundColor(0x14FFFFFF);
                trackList.addView(divider, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 1));
            }
        }
    }

    private View buildTrackRow(MusicInfo music, int index) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), dp(12), dp(20), dp(12));
        row.setMinimumHeight(dp(76));

        TextView idx = text(String.valueOf(index + 1), 13, MusicTokens.ON_SURFACE_VARIANT);
        idx.setWidth(dp(28));
        row.addView(idx);

        // 封面 48
        FrameLayout cover = new FrameLayout(this);
        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setBackground(rounded(0xFF2C2C2E, 8));
        if (music.meta != null && music.meta.picUrl != null && !music.meta.picUrl.isEmpty()) {
            try {
                ImgUtil.load(music.name == null ? "" : music.name, music.meta.picUrl, img);
            } catch (Throwable e) {
                img.setImageDrawable(null);
            }
        }
        cover.addView(img, new FrameLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout.LayoutParams coverLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        coverLp.setMargins(0, 0, dp(12), 0);
        row.addView(cover, coverLp);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        TextView name = text(music.name, 15, MusicTokens.ON_SURFACE);
        name.setTypeface(android.graphics.Typeface.create("sans-serif-medium",
            android.graphics.Typeface.NORMAL));
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(name);
        TextView singer = text(music.singer, 12, MusicTokens.ON_SURFACE_VARIANT);
        singer.setSingleLine(true);
        singer.setEllipsize(android.text.TextUtils.TruncateAt.END);
        singer.setPadding(0, dp(3), 0, 0);
        info.addView(singer);
        row.addView(info, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView duration = text(music.interval == null ? "" : music.interval, 12, MusicTokens.ON_SURFACE_VARIANT);
        row.addView(duration);

        row.setOnClickListener(v -> playTrack(music));
        return row;
    }

    /** ★ 收藏按钮文案与状态刷新。 */
    private void updateFavButton() {
        if (favButton == null) return;
        String label = "playlist".equals(kind)
            ? (faved ? "♥  已收藏" : "♡  收藏" + categoryLabel())
            : "♡  收藏" + categoryLabel();
        favButton.setText(label);
        favButton.setTextColor("playlist".equals(kind) && faved
            ? MusicTokens.PRIMARY : MusicTokens.ON_SECONDARY_CONTAINER);
    }

    /** ★ 收藏/取消收藏当前平台歌单。 */
    private void toggleFavorite() {
        if (!"playlist".equals(kind)) {
            Notify.show("仅平台歌单可收藏");
            return;
        }
        com.fongmi.android.tv.music.model.PlaylistSummary p =
            new com.fongmi.android.tv.music.model.PlaylistSummary(
                boardId, boardName == null ? "" : boardName,
                com.fongmi.android.tv.music.model.MusicSource.fromCode(source),
                coverUrl, creator, filtered.size(), 0);
        faved = com.fongmi.android.tv.music.store.FavoriteStore.get(this).toggle(p);
        updateFavButton();
        Notify.show(faved ? "已收藏「" + p.name + "」" : "已取消收藏");
    }

    private void playAll() {
        if (filtered.isEmpty()) {
            Notify.show("当前没有可播放的歌曲");
            return;
        }
        // ★ 修复：整单加入播放队列。此前只调 playTrack(filtered.get(0))，点"播放全部"
        //   只把第一首放进队列 → 播放器列表里只有 1 首。先 setQueue 整单（含第一首），
        //   playTrack 命中队列已有 (id, source) → 只 setQueueIndex(0)，保留整单。
        MusicPlayer.get().setQueue(new ArrayList<>(filtered), 0);
        playTrack(filtered.get(0));
    }

    private void playTrack(MusicInfo music) {
        // ★ 统一走 MusicPlayback 回退链（质量降级 × 多源，对齐原版 useFirstAvailable），
        // 避免排行榜详情页单源单质量失败即报「获取不到歌曲ID」。
        // ★ 整单入队 + 播选中那首（对齐栖弦 playFromPlaylistQueue(entry, queue)）；
        //   只起播，不跳播放页。
        java.util.List<com.fongmi.android.tv.music.model.MusicInfo> list = currentList();
        int idx = list.indexOf(music);
        if (idx >= 0 && list.size() > 1) {
            com.fongmi.android.tv.music.play.MusicPlayer.get().setQueue(
                new java.util.ArrayList<>(list), idx);
        }
        statusText.setText("正在解析「" + music.name + "」…");
        // ★ 只起播，不跳播放页（对齐栖弦：迷你条显示，留在当前页）
        com.fongmi.android.tv.music.play.MusicPlayback.play(this, music, () ->
            runOnUiThread(() -> statusText.setText("")));
    }

    /** ★ 当前展示（过滤后）的歌曲列表。 */
    private java.util.List<com.fongmi.android.tv.music.model.MusicInfo> currentList() {
        return new java.util.ArrayList<>(
            filtered.isEmpty() ? tracks : filtered);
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

    private String categoryLabel() {
        switch (kind == null ? "" : kind) {
            case "playlist": return "歌单";
            case "artist": return "艺人";
            case "album": return "专辑";
            default: return "排行榜";
        }
    }

    private String platformLabel() {
        switch (source == null ? "" : source) {
            case "tx": return "QQ";
            case "kg": return "酷狗";
            case "kw": return "酷我";
            case "wy": return "网易云";
            default: return "平台";
        }
    }

    private TextView text(String str, float sp, int color) {
        TextView tv = new TextView(this);
        tv.setText(str);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        return tv;
    }

    private TextView button(String label, int bgColor, int fgColor) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(14f);
        tv.setTextColor(fgColor);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(rounded(bgColor, 24));
        return tv;
    }

    /** ★ 状态栏高度（EdgeToEdge 下需手动避让）。 */
    private int statusBar() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : 0;
    }

    private int dp(int v) {
        return ResUtil.dp2px(v);
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }
}
