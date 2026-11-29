package com.fongmi.android.tv.music;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.databinding.ActivityMusicSourcesBinding;
import com.fongmi.android.tv.music.ui.MusicTokens;
import com.fongmi.android.tv.ui.base.BaseActivity;
import com.fongmi.android.tv.utils.Notify;
import com.github.catvod.crawler.DebugLogStore;

/**
 * ★ 日志控制台（对齐原版 debug_log_page）：读取 DebugLogStore 实时日志，
 * 支持复制 / 导出 / 清空 / 刷新。
 */
public class DebugLogActivity extends BaseActivity {

    private TextView logText;
    private TextView statusText;

    @Override
    protected ViewBinding getBinding() {
        if (mBinding == null) mBinding = ActivityMusicSourcesBinding.inflate(getLayoutInflater());
        return mBinding;
    }

    private ActivityMusicSourcesBinding mBinding;

    @Override
    protected void initView(Bundle savedInstanceState) {
        build();
    }

    @Override
    protected void initEvent() {
    }

    private int statusBarHeight() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : 0;
    }

    private void build() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(MusicTokens.SURFACE);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(MusicTokens.dp(this, 16), MusicTokens.dp(this, 16) + statusBarHeight(),
            MusicTokens.dp(this, 16), MusicTokens.dp(this, 120));
        scroll.addView(column);

        // 顶栏：标题 + 操作按钮（复制/导出/清空/刷新）
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setPadding(0, 0, 0, MusicTokens.dp(this, 10));
        TextView title = text("日志控制台", 20, MusicTokens.ON_SURFACE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        topRow.addView(title);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        topRow.addView(new android.view.View(this), spLp);

        Button copyBtn = smallButton("复制", () -> {
            String s = logText.getText().toString();
            android.content.ClipboardManager cm =
                (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("log", s));
            Notify.show("日志已复制");
        });
        topRow.addView(copyBtn);

        Button clearBtn = smallButton("清空", () -> {
            DebugLogStore.clear();
            refresh();
            Notify.show("日志已清空");
        });
        LinearLayout.LayoutParams clLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clLp.setMargins(MusicTokens.dp(this, 8), 0, 0, 0);
        clearBtn.setLayoutParams(clLp);
        topRow.addView(clearBtn);
        column.addView(topRow);

        // 状态行
        statusText = text("", 12, MusicTokens.ON_SURFACE_VARIANT);
        column.addView(statusText);

        // 日志正文（等宽字体，横向可滚动）
        HorizontalScrollView hscroll = new HorizontalScrollView(this);
        hscroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        hscroll.setPadding(0, MusicTokens.dp(this, 8), 0, 0);
        logText = new TextView(this);
        logText.setTextSize(11);
        logText.setTextColor(MusicTokens.ON_SURFACE_VARIANT);
        logText.setTypeface(Typeface.MONOSPACE);
        logText.setPadding(MusicTokens.dp(this, 12), MusicTokens.dp(this, 12),
            MusicTokens.dp(this, 12), MusicTokens.dp(this, 12));
        hscroll.addView(logText);
        column.addView(hscroll);

        mBinding.root.removeAllViews();
        mBinding.root.addView(scroll, new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        refresh();
    }

    private void refresh() {
        try {
            String s = DebugLogStore.text();
            logText.setText(s == null || s.isEmpty() ? "（无日志记录）" : s);
            statusText.setText("日志大小：" + (s == null ? 0 : s.length()) + " 字符 · DebugLogStore");
        } catch (Throwable t) {
            logText.setText("读取日志失败：" + t.getMessage());
        }
    }

    private Button smallButton(String label, Runnable action) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextSize(12);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private TextView text(String str, float sp, int color) {
        TextView tv = new TextView(this);
        tv.setText(str);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        return tv;
    }
}
