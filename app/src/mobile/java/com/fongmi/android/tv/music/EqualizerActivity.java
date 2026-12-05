package com.fongmi.android.tv.music;

import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.fongmi.android.tv.music.store.EqualizerStore;
import com.fongmi.android.tv.music.ui.MusicTokens;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.Notify;

import androidx.viewbinding.ViewBinding;

/**
 * ★ 均衡器子页（对标 CyShineMusic /settings/equalizer）。
 * 数据层 EqualizerStore（bass_equalizer_settings_v1 + 30 内置预设）。
 */
public class EqualizerActivity extends BaseActivity {

    private EqualizerStore store;
    private LinearLayout root;
    private android.widget.Switch enabledSwitch;
    private TextView presetValue;
    private LinearLayout bandsBox;

    @Override
    protected ViewBinding getBinding() {
        return new ViewBinding() {
            @Override public android.view.View getRoot() { return build(); }
        };
    }

    private View build() {
        store = EqualizerStore.load(this);
        ScrollView sv = new ScrollView(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16) + statusBarHeight(), dp(16), dp(24));
        sv.addView(root);

        // 标题
        TextView title = new TextView(this);
        title.setText("均衡器");
        title.setTextSize(22);
        title.setTextColor(MusicTokens.ON_SURFACE);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        root.addView(title, lp(true));
        TextView sub = new TextView(this);
        sub.setText("声音预设与频段调节");
        sub.setTextSize(13);
        sub.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        root.addView(sub, lp(true));

        // 卡1：启用 + 声音预设
        LinearLayout card = card();
        card.addView(row("ic_action_setting", "启用均衡器", enabledSwitch()));
        card.addView(divider());
        card.addView(menuRow("🎛", "声音预设", presetValue = value(store.summary()), () -> showPresetMenu()));
        root.addView(card, cardLp());

        // 卡2：增益调节
        LinearLayout gainCard = card();
        gainCard.addView(row("ic_audio_note", "输入增益", value(String.valueOf(store.inputGain()))));
        gainCard.addView(divider());
        gainCard.addView(row("ic_audio_play", "输出增益", value(String.valueOf(store.outputGain()))));
        root.addView(gainCard, cardLp());

        // 卡3：滤波频段
        LinearLayout bandCard = card();
        TextView bandHeader = new TextView(this);
        bandHeader.setText("滤波频段 · " + store.bands.size() + "/32");
        bandHeader.setTextSize(14);
        bandHeader.setTextColor(MusicTokens.ON_SURFACE);
        bandHeader.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        bandCard.addView(bandHeader, lp(true));
        bandsBox = new LinearLayout(this);
        bandsBox.setOrientation(LinearLayout.VERTICAL);
        bandCard.addView(bandsBox, lp(true));
        if (store.bands.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("暂无滤波频段\n选择声音预设，或添加频段自行调节");
            empty.setTextSize(13);
            empty.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
            empty.setPadding(dp(8), dp(12), dp(8), dp(12));
            bandsBox.addView(empty, lp(true));
        } else {
            for (EqualizerStore.Band b : store.bands) {
                TextView bv = new TextView(this);
                bv.setText(b.id + " · " + b.type + " · " + b.freq + "Hz · " + b.gain + "dB");
                bv.setTextSize(13);
                bv.setTextColor(MusicTokens.ON_SURFACE);
                bv.setPadding(dp(8), dp(8), dp(8), dp(8));
                bandsBox.addView(bv, lp(true));
            }
        }
        root.addView(bandCard, cardLp());

        // 卡4：恢复默认
        LinearLayout resetCard = card();
        resetCard.addView(menuRow("↺", "恢复默认均衡器", value(""), () -> {
            store.reset();
            Notify.show("已恢复默认均衡器");
            recreate();
        }));
        root.addView(resetCard, cardLp());

        return sv;
    }

    private void showPresetMenu() {
        String[] names = new String[EqualizerStore.PRESETS.length];
        for (int i = 0; i < EqualizerStore.PRESETS.length; i++) names[i] = EqualizerStore.PRESETS[i].name;
        new android.app.AlertDialog.Builder(this)
            .setTitle("声音预设")
            .setItems(names, (d, which) -> {
                store.applyPreset(EqualizerStore.PRESETS[which]);
                Notify.show("已应用预设：" + names[which]);
                recreate();
            })
            .show();
    }

    private android.widget.Switch enabledSwitch() {
        enabledSwitch = new android.widget.Switch(this);
        enabledSwitch.setChecked(store.isEnabled());
        enabledSwitch.setOnCheckedChangeListener((b, checked) -> {
            store.save(checked, store.inputGain(), store.outputGain(), store.bands, store.presetId);
            Notify.show(checked ? "均衡器已启用" : "均衡器已关闭");
        });
        return enabledSwitch;
    }

    // ===== 视图 helper =====
    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(0x14FFFFFF);
        return v;
    }

    private TextView value(String text) {
        TextView tv = new TextView(this);
        tv.setText(text == null || text.isEmpty() ? "" : text);
        tv.setTextSize(14);
        tv.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        return tv;
    }

    private int iconRes(String name) {
        int id = getResources().getIdentifier(name, "drawable", getPackageName());
        return id > 0 ? id : com.fongmi.android.tv.R.drawable.ic_action_more_vert;
    }

    private View row(String icon, String label, View trailing) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(56));
        row.setPadding(dp(16), dp(10), dp(16), dp(10));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.HORIZONTAL);
        texts.setGravity(android.view.Gravity.CENTER_VERTICAL);
        if (icon != null && icon.startsWith("ic_")) {
            ImageView iv = new ImageView(this);
            iv.setImageResource(iconRes(icon));
            iv.setColorFilter(MusicTokens.PRIMARY);
            iv.setScaleType(ImageView.ScaleType.CENTER);
            texts.addView(iv, new LinearLayout.LayoutParams(dp(24), dp(24)));
        }
        TextView lv = new TextView(this);
        lv.setText(label);
        lv.setTextSize(15);
        lv.setTextColor(MusicTokens.ON_SURFACE);
        LinearLayout.LayoutParams lvp = new LinearLayout.LayoutParams(0, -2, 1f);
        lvp.leftMargin = dp(12);
        texts.addView(lv, lvp);
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(trailing, new LinearLayout.LayoutParams(-2, -2));
        return row;
    }

    private View menuRow(String icon, String label, TextView value, Runnable onTap) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(56));
        row.setPadding(dp(16), dp(10), dp(16), dp(10));
        row.setOnClickListener(v -> onTap.run());
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.HORIZONTAL);
        texts.setGravity(android.view.Gravity.CENTER_VERTICAL);
        if (icon != null && icon.startsWith("ic_")) {
            ImageView iv = new ImageView(this);
            iv.setImageResource(iconRes(icon));
            iv.setColorFilter(MusicTokens.PRIMARY);
            iv.setScaleType(ImageView.ScaleType.CENTER);
            texts.addView(iv, new LinearLayout.LayoutParams(dp(24), dp(24)));
        }
        TextView lv = new TextView(this);
        lv.setText(label);
        lv.setTextSize(15);
        lv.setTextColor(MusicTokens.ON_SURFACE);
        LinearLayout.LayoutParams lvp = new LinearLayout.LayoutParams(0, -2, 1f);
        lvp.leftMargin = dp(12);
        texts.addView(lv, lvp);
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(value, new LinearLayout.LayoutParams(-2, -2));
        return row;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(rounded(0x14FFFFFF, dp(20)));
        return c;
    }

    private android.graphics.drawable.GradientDrawable rounded(int color, int radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private LinearLayout.LayoutParams lp(boolean full) {
        return full ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(-2, -2);
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(16);
        return lp;
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density + 0.5f); }

    private int statusBarHeight() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : 0;
    }

    @Override
    protected void initView(Bundle savedInstanceState) {}
}
