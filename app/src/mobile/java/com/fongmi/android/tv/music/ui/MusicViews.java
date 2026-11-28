package com.fongmi.android.tv.music.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.fongmi.android.tv.music.api.MusicApi;
import com.fongmi.android.tv.music.model.MusicPlaylist;
import com.fongmi.android.tv.music.model.MusicSong;

/**
 * 音乐模块视图工厂 —— 按 am-4u2 网页结构逐类复刻（结构树来自 home_body.html）。
 * 颜色/尺寸统一走 {@link MusicTokens}，不写死 hex。
 */
public final class MusicViews {

    private MusicViews() { }

    // ==================== 基础 ====================

    public static TextView text(Context ctx, CharSequence s, float sp, int color) {
        TextView tv = new TextView(ctx);
        tv.setText(s == null ? "" : s);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setIncludeFontPadding(false);
        return tv;
    }

    public static TextView bold(Context ctx, CharSequence s, float sp, int color) {
        TextView tv = text(ctx, s, sp, color);
        tv.setTypeface(tv.getTypeface(), Typeface.BOLD);
        return tv;
    }

    /** .sec 板块容器（margin-bottom 28dp） */
    public static LinearLayout sec(Context ctx) {
        LinearLayout s = new LinearLayout(ctx);
        s.setOrientation(LinearLayout.VERTICAL);
        s.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        s.setPadding(MusicTokens.dp(ctx, 2), 0, MusicTokens.dp(ctx, 2), MusicTokens.dp(ctx, MusicTokens.SEC_MB));
        return s;
    }

    /** .sec-head：标题 + 右侧链接（space-between，下边距 12dp） */
    public static LinearLayout secHead(Context ctx, String title, String link,
                                      View.OnClickListener onClick) {
        LinearLayout head = new LinearLayout(ctx);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        head.setPadding(0, 0, 0, MusicTokens.dp(ctx, 12));

        TextView t = bold(ctx, title, MusicTokens.SEC_TITLE_SP, MusicTokens.LABEL);
        t.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        head.addView(t);

        if (link != null && !link.isEmpty()) {
            TextView l = text(ctx, link, MusicTokens.SEC_LINK_SP, MusicTokens.PINK);
            l.setTypeface(l.getTypeface(), Typeface.BOLD);
            l.setPadding(MusicTokens.dp(ctx, 4), MusicTokens.dp(ctx, 4),
                    MusicTokens.dp(ctx, 4), MusicTokens.dp(ctx, 4));
            l.setOnClickListener(onClick);
            head.addView(l);
        }
        return head;
    }

    // ==================== 顶部双卡 ====================

    /** .top-duo 容器：两列等宽，gap 10dp，下边距 22dp */
    public static LinearLayout topDuo(Context ctx) {
        LinearLayout duo = new LinearLayout(ctx);
        duo.setOrientation(LinearLayout.HORIZONTAL);
        duo.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, MusicTokens.dp(ctx, 176)));
        duo.setPadding(MusicTokens.dp(ctx, 2), 0, MusicTokens.dp(ctx, 2), MusicTokens.dp(ctx, 22));
        duo.setClipToPadding(false);
        return duo;
    }

    /** .duo-card：封面为王，高 176dp 圆角 16dp，底部压暗 + 左上胶囊角标 + 底部标题 */
    public static FrameLayout duoCard(final Context ctx, final String kicker,
                                       final MusicPlaylist p, View.OnClickListener onClick) {
        int h = MusicTokens.dp(ctx, 176);
        FrameLayout card = new FrameLayout(ctx);
        card.setLayoutParams(new LinearLayout.LayoutParams(0, h, 1f));
        card.setBackground(MusicTokens.rounded(MusicTokens.SURFACE2, MusicTokens.dp(ctx, 16)));
        card.setClipToOutline(true);
        card.setElevation(MusicTokens.dp(ctx, 8));
        card.setOnClickListener(onClick);

        ImageView cover = new ImageView(ctx);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        cover.setBackground(MusicTokens.rounded(MusicTokens.SURFACE2, MusicTokens.dp(ctx, 16)));
        card.addView(cover);
        loadCover(ctx, cover, p, MusicTokens.dp(ctx, 16));

        View mask = new View(ctx);
        mask.setBackground(topBottomMask());
        mask.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        card.addView(mask);

        // .duo-kicker 左上 12dp，白 22% + 白 32% 描边胶囊
        TextView k = bold(ctx, kicker, 11, MusicTokens.withAlpha(0xFFFFFFFF, 0.95f));
        k.setBackground(MusicTokens.rounded(MusicTokens.withAlpha(0xFFFFFFFF, 0.22f),
                MusicTokens.dp(ctx, 999), MusicTokens.withAlpha(0xFFFFFFFF, 0.32f), 1f));
        k.setPadding(MusicTokens.dp(ctx, 10), MusicTokens.dp(ctx, 4),
                MusicTokens.dp(ctx, 10), MusicTokens.dp(ctx, 4));
        FrameLayout.LayoutParams klp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        klp.setMargins(MusicTokens.dp(ctx, 12), MusicTokens.dp(ctx, 12), 0, 0);
        klp.gravity = Gravity.TOP | Gravity.START;
        k.setLayoutParams(klp);
        card.addView(k);

        // .duo-title 左下，左右 14dp 底 30dp，16px/700，最多 2 行
        TextView title = bold(ctx, p != null ? p.name : "—", 16, 0xFFFFFFFF);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setShadowLayer(3f, 0, 1f, 0x66000000);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMargins(MusicTokens.dp(ctx, 14), 0, MusicTokens.dp(ctx, 14), MusicTokens.dp(ctx, 30));
        tlp.gravity = Gravity.BOTTOM;
        title.setLayoutParams(tlp);
        card.addView(title);

        if (p != null) {
            TextView sub = text(ctx, MusicApi.name(p.platform), 11,
                    MusicTokens.withAlpha(0xFFFFFFFF, 0.78f));
            FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            slp.setMargins(MusicTokens.dp(ctx, 14), 0, MusicTokens.dp(ctx, 14), MusicTokens.dp(ctx, 11));
            slp.gravity = Gravity.BOTTOM;
            sub.setLayoutParams(slp);
            card.addView(sub);
        }
        // gap 10dp（用 marginEnd 实现）
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) card.getLayoutParams();
        lp.setMarginEnd(MusicTokens.dp(ctx, 10));
        return card;
    }

    /** .duo-mask：顶部 rgba(0,0,0,.08)→透明 20%，底部 55% 透明→78% .18→100% .42 */
    private static android.graphics.drawable.Drawable topBottomMask() {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{
                        MusicTokens.withAlpha(0xFF000000, 0.08f),
                        MusicTokens.withAlpha(0xFF000000, 0f),
                        MusicTokens.withAlpha(0xFF000000, 0f),
                        MusicTokens.withAlpha(0xFF000000, 0.18f),
                        MusicTokens.withAlpha(0xFF000000, 0.42f)});
        g.setPositions(new float[]{0f, 0.2f, 0.55f, 0.78f, 1f});
        return g;
    }

    // ==================== 封面 ====================

    /** 歌单封面（无封面用首字占位） */
    public static void loadCover(Context ctx, ImageView iv, MusicPlaylist p, int radiusPx) {
        String url = p != null ? p.cover : null;
        if (url == null || url.isEmpty()) {
            iv.setImageDrawable(MusicTokens.rounded(MusicTokens.SURFACE2, radiusPx));
            return;
        }
        try {
            com.bumptech.glide.Glide.with(ctx).load(url).transform(
                    new com.bumptech.glide.load.resource.bitmap.RoundedCorners(radiusPx)).into(iv);
        } catch (Throwable t) {
            iv.setImageDrawable(MusicTokens.rounded(MusicTokens.SURFACE2, radiusPx));
        }
    }

    /** 歌曲封面（48dp 圆角 9dp） */
    public static void loadCover(Context ctx, ImageView iv, MusicSong s, int sizePx, int radiusPx) {
        String url = s != null ? s.cover : null;
        if (url == null || url.isEmpty()) {
            iv.setImageDrawable(MusicTokens.rounded(MusicTokens.SURFACE2, radiusPx));
            return;
        }
        try {
            com.bumptech.glide.Glide.with(ctx).load(url).transform(
                    new com.bumptech.glide.load.resource.bitmap.RoundedCorners(radiusPx)).into(iv);
        } catch (Throwable t) {
            iv.setImageDrawable(MusicTokens.rounded(MusicTokens.SURFACE2, radiusPx));
        }
    }

    // ==================== 横滑歌曲卡 ====================

    /** .h-row 横滑容器（gap 14dp、隐藏滚动条） */
    public static android.widget.HorizontalScrollView hRow(Context ctx) {
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(ctx);
        hs.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        hs.setFillViewport(true);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        hs.setClipToPadding(false);
        hs.setPadding(MusicTokens.dp(ctx, 2), 0, MusicTokens.dp(ctx, 2), MusicTokens.dp(ctx, 4));
        return hs;
    }

    /** .h-row 内行容器（gap 14dp） */
    public static LinearLayout hRowItems(Context ctx) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    /** .hot-card：48dp 封面（圆角 9dp）+ 名称 15px/550 + 歌手 + 平台角标 + 播放键 */
    public static LinearLayout hotCard(final Context ctx, final MusicSong s,
                                       final View.OnClickListener onClick) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.setPadding(MusicTokens.dp(ctx, 4), MusicTokens.dp(ctx, 6),
                MusicTokens.dp(ctx, 4), MusicTokens.dp(ctx, 6));
        card.setClickable(true);
        card.setOnClickListener(onClick);
        card.setOnTouchListener((v, e) -> {
            if (e.getAction() == android.view.MotionEvent.ACTION_UP) v.setSelected(false);
            return false;
        });

        // .hot-card-art 48dp 圆角 9dp
        ImageView art = new ImageView(ctx);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.setBackground(MusicTokens.rounded(MusicTokens.SURFACE2, MusicTokens.dp(ctx, 9)));
        art.setLayoutParams(new LinearLayout.LayoutParams(
                MusicTokens.dp(ctx, 48), MusicTokens.dp(ctx, 48)));
        card.addView(art);
        loadCover(ctx, art, s, MusicTokens.dp(ctx, 48), MusicTokens.dp(ctx, 9));

        // .hot-card-meta
        LinearLayout meta = new LinearLayout(ctx);
        meta.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mlp.setMarginStart(MusicTokens.dp(ctx, 8));
        mlp.setMarginEnd(MusicTokens.dp(ctx, 8));
        meta.setLayoutParams(mlp);

        TextView name = bold(ctx, s.name, 15, MusicTokens.LABEL);
        name.setMaxLines(1);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        meta.addView(name);

        // .hot-card-sub（歌手 + 平台角标）
        LinearLayout sub = new LinearLayout(ctx);
        sub.setOrientation(LinearLayout.HORIZONTAL);
        sub.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams spl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        spl.setMarginTop(MusicTokens.dp(ctx, 2));
        sub.setLayoutParams(spl);
        TextView artist = text(ctx, s.artistText(), 11, MusicTokens.LABEL3);
        artist.setMaxLines(1);
        artist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        artist.setLayoutParams(ap);
        sub.addView(artist);
        sub.addView(sourceChip(ctx, s.platform));
        meta.addView(sub);
        card.addView(meta);

        // .hot-card-play 20dp 圆形播放键
        TextView play = text(ctx, "▶", 10, MusicTokens.LABEL3);
        play.setGravity(Gravity.CENTER);
        play.setLayoutParams(new LinearLayout.LayoutParams(
                MusicTokens.dp(ctx, 20), MusicTokens.dp(ctx, 20)));
        card.addView(play);
        return card;
    }

    /** .hot-card-src 平台角标：9px/700，圆角 3dp，平台色 22% 底 */
    public static TextView sourceChip(Context ctx, String platform) {
        int c = MusicTokens.platColor(platform);
        TextView chip = bold(ctx, MusicApi.shortName(platform), 9, c);
        chip.setBackground(MusicTokens.rounded(MusicTokens.withAlpha(c, 0.22f), MusicTokens.dp(ctx, 3)));
        chip.setPadding(MusicTokens.dp(ctx, 4), MusicTokens.dp(ctx, 1),
                MusicTokens.dp(ctx, 4), MusicTokens.dp(ctx, 1));
        return chip;
    }

    // ==================== 方块卡 ====================

    /**
     * .pl-card：1:1 封面（圆角 12dp、阴影 0 4px 12px）+ 名称 12px/600 两行 + 平台 10px。
     * 用于 .ch-grid / .pl-grid / .rank-grid 与歌单详情入口。
     */
    public static LinearLayout plCard(final Context ctx, final MusicPlaylist p,
                                       final View.OnClickListener onClick) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.setClickable(true);
        card.setOnClickListener(onClick);

        int cover = MusicTokens.dp(ctx, 108);
        FrameLayout wrap = new FrameLayout(ctx);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, cover));
        wrap.setClipToOutline(true);
        wrap.setBackground(MusicTokens.rounded(MusicTokens.SURFACE2, MusicTokens.dp(ctx, 12)));
        wrap.setElevation(MusicTokens.dp(ctx, 4));
        ImageView iv = new ImageView(ctx);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        wrap.addView(iv);
        loadCover(ctx, iv, p, MusicTokens.dp(ctx, 12));
        card.addView(wrap);

        TextView name = bold(ctx, p != null ? p.name : "", 12, MusicTokens.LABEL);
        name.setMaxLines(2);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setLineSpacing(0, 1.3f);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.setMarginTop(MusicTokens.dp(ctx, 6));
        name.setLayoutParams(nlp);
        card.addView(name);

        TextView src = text(ctx, p != null ? MusicApi.shortName(p.platform) : "", 10, MusicTokens.LABEL3);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.setMarginTop(MusicTokens.dp(ctx, 2));
        src.setLayoutParams(slp);
        card.addView(src);
        return card;
    }

    /** .rank-card（榜单/频道方块）= .pl-card 同款 */
    public static LinearLayout rankCard(final Context ctx, final MusicPlaylist p,
                                        final View.OnClickListener onClick) {
        return plCard(ctx, p, onClick);
    }

    /** 3 列网格行（.ch-grid/.pl-grid/.rank-grid：3 列、gap 12px 10px） */
    public static GridLayout grid3(Context ctx) {
        GridLayout g = new GridLayout(ctx);
        g.setColumnCount(3);
        g.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        g.setUseDefaultMargins(false);
        for (int i = 0; i < 3; i++) {
            GridLayout.LayoutParams p = new GridLayout.LayoutParams();
            p.width = 0;
            p.columnSpec = GridLayout.spec(i, 1f);
            g.setColumnDefaultLayoutParams(p);
            g.setRowDefaultLayoutParams(new GridLayout.LayoutParams());
        }
        return g;
    }

    /** 网格行容器（gap 10dp 左右、12dp 下） */
    public static LinearLayout gridRow(Context ctx) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        row.setPadding(MusicTokens.dp(ctx, 2), 0, MusicTokens.dp(ctx, 2), MusicTokens.dp(ctx, 12));
        row.setClipToPadding(false);
        return row;
    }

    // ==================== 歌曲行 ====================

    /** 标准歌曲行：序号 + 44dp 封面 + 名称/歌手 + 平台角标 + 播放键 */
    public static LinearLayout songRow(final Context ctx, final int index, final MusicSong s,
                                      final View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        row.setPadding(MusicTokens.dp(ctx, 8), MusicTokens.dp(ctx, 10),
                MusicTokens.dp(ctx, 8), MusicTokens.dp(ctx, 10));
        row.setClickable(true);
        row.setOnClickListener(onClick);

        TextView num = bold(ctx, String.valueOf(index), 12, MusicTokens.LABEL3);
        num.setGravity(Gravity.CENTER);
        num.setLayoutParams(new LinearLayout.LayoutParams(MusicTokens.dp(ctx, 26),
                ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(num);

        ImageView art = new ImageView(ctx);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        art.setBackground(MusicTokens.rounded(MusicTokens.SURFACE2, MusicTokens.dp(ctx, 9)));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                MusicTokens.dp(ctx, 44), MusicTokens.dp(ctx, 44));
        alp.setMarginStart(MusicTokens.dp(ctx, 8));
        art.setLayoutParams(alp);
        row.addView(art);
        loadCover(ctx, art, s, MusicTokens.dp(ctx, 44), MusicTokens.dp(ctx, 9));

        LinearLayout meta = new LinearLayout(ctx);
        meta.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        mlp.setMarginStart(MusicTokens.dp(ctx, 10));
        meta.setLayoutParams(mlp);
        TextView name = bold(ctx, s.name, 15, MusicTokens.LABEL);
        name.setMaxLines(1);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        meta.addView(name);
        LinearLayout sub = new LinearLayout(ctx);
        sub.setOrientation(LinearLayout.HORIZONTAL);
        sub.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams spl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        spl.setMarginTop(MusicTokens.dp(ctx, 2));
        sub.setLayoutParams(spl);
        TextView singer = text(ctx, s.artistText(), 11, MusicTokens.LABEL3);
        singer.setMaxLines(1);
        singer.setEllipsize(android.text.TextUtils.TruncateAt.END);
        sub.addView(singer);
        sub.addView(sourceChip(ctx, s.platform));
        meta.addView(sub);
        row.addView(meta);

        TextView play = text(ctx, "▶", 12, MusicTokens.PINK);
        play.setGravity(Gravity.CENTER);
        play.setLayoutParams(new LinearLayout.LayoutParams(
                MusicTokens.dp(ctx, 30), MusicTokens.dp(ctx, 30)));
        row.addView(play);
        return row;
    }

    // ==================== 分段 / tab ====================

    /**
     * .seg 分段控件：容器 rgba(120,120,128,.12) 圆角 10dp 内边距 2dp，
     * 选中项 .on = #2c2c2e + --label
     */
    public static LinearLayout seg(Context ctx, String[] opts, int sel,
                                  View.OnClickListener onClick) {
        LinearLayout seg = new LinearLayout(ctx);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackground(MusicTokens.rounded(MusicTokens.withAlpha(0xFF787880, 0.12f),
                MusicTokens.dp(ctx, 10)));
        seg.setPadding(MusicTokens.dp(ctx, 2), MusicTokens.dp(ctx, 2),
                MusicTokens.dp(ctx, 2), MusicTokens.dp(ctx, 2));
        seg.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < opts.length; i++) {
            final int idx = i;
            boolean on = (i == sel);
            TextView t = text(ctx, opts[i], 12, on ? MusicTokens.LABEL : MusicTokens.LABEL3);
            t.setTypeface(t.getTypeface(), on ? Typeface.BOLD : Typeface.NORMAL);
            t.setGravity(Gravity.CENTER);
            t.setPadding(MusicTokens.dp(ctx, 12), MusicTokens.dp(ctx, 6),
                    MusicTokens.dp(ctx, 12), MusicTokens.dp(ctx, 6));
            t.setBackground(MusicTokens.rounded(
                    on ? MusicTokens.SURFACE2 : MusicTokens.withAlpha(0xFFFFFFFF, 0f),
                    MusicTokens.dp(ctx, 8)));
            t.setOnClickListener(v -> onClick.onClick(v));
            seg.addView(t);
        }
        return seg;
    }

    /** .ch-tabs / .search-tabs 胶囊 tab 行（gap 4dp、容器圆角 10dp、选中 .on） */
    public static LinearLayout chipTabs(Context ctx, String[] names, int sel,
                                         View.OnClickListener onClick) {
        LinearLayout tabs = new LinearLayout(ctx);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setBackground(MusicTokens.rounded(MusicTokens.withAlpha(0xFF787880, 0.12f),
                MusicTokens.dp(ctx, 10)));
        tabs.setPadding(MusicTokens.dp(ctx, 2), MusicTokens.dp(ctx, 2),
                MusicTokens.dp(ctx, 2), MusicTokens.dp(ctx, 2));
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            boolean on = (i == sel);
            TextView t = text(ctx, names[i], 12, on ? MusicTokens.LABEL : MusicTokens.LABEL3);
            t.setTypeface(t.getTypeface(), on ? Typeface.BOLD : Typeface.NORMAL);
            t.setGravity(Gravity.CENTER);
            t.setPadding(MusicTokens.dp(ctx, 14), MusicTokens.dp(ctx, 6),
                    MusicTokens.dp(ctx, 14), MusicTokens.dp(ctx, 6));
            t.setBackground(MusicTokens.rounded(
                    on ? MusicTokens.SURFACE2 : MusicTokens.withAlpha(0xFFFFFFFF, 0f),
                    MusicTokens.dp(ctx, 8)));
            t.setOnClickListener(v -> onClick.onClick(v));
            tabs.addView(t);
        }
        return tabs;
    }

    // ==================== 设置 ====================

    /** .set-block（暗色 rgba(44,44,46,.55)，圆角 16dp） */
    public static LinearLayout setBlock(Context ctx, String title) {
        LinearLayout block = new LinearLayout(ctx);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        block.setBackground(MusicTokens.rounded(MusicTokens.SET_BLOCK, MusicTokens.dp(ctx, 16)));
        block.setClipToOutline(true);
        if (title != null && !title.isEmpty()) {
            TextView tv = bold(ctx, title, 13, MusicTokens.LABEL3);
            tv.setPadding(MusicTokens.dp(ctx, 14), MusicTokens.dp(ctx, 12),
                    MusicTokens.dp(ctx, 14), MusicTokens.dp(ctx, 4));
            block.addView(tv);
        }
        return block;
    }

    /**
     * .set-row：左侧 .set-label(15) + .set-hint(11) 竖排，右侧控件
     */
    public static LinearLayout setRow(Context ctx, String label, String hint, View ctrl) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        row.setPadding(MusicTokens.dp(ctx, 14), MusicTokens.dp(ctx, 12),
                MusicTokens.dp(ctx, 14), MusicTokens.dp(ctx, 12));

        LinearLayout meta = new LinearLayout(ctx);
        meta.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        meta.setLayoutParams(mlp);
        TextView l = text(ctx, label, 15, MusicTokens.LABEL);
        meta.addView(l);
        if (hint != null && !hint.isEmpty()) {
            TextView h = text(ctx, hint, 11, MusicTokens.LABEL3);
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hlp.setMarginTop(MusicTokens.dp(ctx, 2));
            h.setLayoutParams(hlp);
            meta.addView(h);
        }
        row.addView(meta);
        if (ctrl != null) row.addView(ctrl);
        return row;
    }

    // ==================== 空态 / 加载 / 容器 ====================

    /** .empty 空态 */
    public static TextView empty(Context ctx, String msg) {
        TextView tv = text(ctx, msg, 15, MusicTokens.LABEL3);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(MusicTokens.dp(ctx, 20), MusicTokens.dp(ctx, 48),
                MusicTokens.dp(ctx, 20), MusicTokens.dp(ctx, 48));
        tv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return tv;
    }

    /** 加载中占位（居中省略号，加载中用） */
    public static TextView loading(Context ctx) {
        TextView tv = text(ctx, "加载中…", 15, MusicTokens.LABEL3);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(MusicTokens.dp(ctx, 20), MusicTokens.dp(ctx, 40),
                MusicTokens.dp(ctx, 20), MusicTokens.dp(ctx, 40));
        tv.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return tv;
    }

    /** 内容滚动容器（铺满、禁 overscroll） */
    public static ScrollView scrollWrap(Context ctx) {
        ScrollView sv = new ScrollView(ctx);
        sv.setFillViewport(true);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setClipToPadding(false);
        sv.setPadding(MusicTokens.dp(ctx, 2), MusicTokens.dp(ctx, 8),
                MusicTokens.dp(ctx, 2), MusicTokens.dp(ctx, 12));
        return sv;
    }

    /** 滚动容器内的竖排容器 */
    public static LinearLayout body(Context ctx) {
        LinearLayout l = new LinearLayout(ctx);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setLayoutParams(new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return l;
    }
}
