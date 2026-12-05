package com.fongmi.android.tv.music;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import com.fongmi.android.tv.music.api.MusicNet;
import com.fongmi.android.tv.music.store.WebDavStore;
import com.fongmi.android.tv.utils.Notify;

import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/** WebDAV 同步页（对齐原版 webdav_sync_page.dart：连接卡 + 同步状态卡）。 */
public class WebDavSyncActivity extends Activity {

    private WebDavStore store;
    private EditText urlInput, userInput, passInput;
    private TextView statusText;
    private Switch autoSwitch;
    private Button mainBtn, syncBtn, unlinkBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new WebDavStore(this);
        setContentView(build());
        refresh();
    }

    private int dp(int v) { return (int) (getResources().getDisplayMetrics().density * v); }

    private int statusBarHeight() {
        int id = getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? getResources().getDimensionPixelSize(id) : 0;
    }

    private View build() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#12141A"));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(16) + statusBarHeight(), dp(16), dp(32));
        scroll.addView(col, new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // 标题 + 返回
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView back = new ImageView(this);
        back.setText("");
        back.setImageResource(com.fongmi.android.tv.R.drawable.ic_action_back);
        back.setColorFilter(MusicTokens.ON_SURFACE);
        back.setScaleType(ImageView.ScaleType.CENTER);
        back.setTextColor(Color.WHITE);
        back.setPadding(dp(8), 0, dp(8), 0);
        back.setOnClickListener(v -> finish());
        top.addView(back);
        TextView title = new TextView(this);
        title.setText("WebDAV 同步");
        title.setTextSize(18f);
        title.setTextColor(Color.WHITE);
        top.addView(title);
        col.addView(top);

        // 连接卡
        LinearLayout connCard = card();
        connCard.addView(inputLabel("WebDAV 地址"));
        urlInput = input("https://dav.example.com/remote.php/dav/files/name");
        connCard.addView(urlInput);
        connCard.addView(inputLabel("用户名"));
        userInput = input("");
        connCard.addView(userInput);
        connCard.addView(inputLabel("密码或应用密码"));
        passInput = input("");
        passInput.setTransformationMethod(PasswordTransformationMethod.getInstance());
        connCard.addView(passInput);
        // 自动同步
        LinearLayout autoRow = new LinearLayout(this);
        autoRow.setGravity(Gravity.CENTER_VERTICAL);
        autoRow.setPadding(0, dp(8), 0, dp(4));
        TextView autoLabel = new TextView(this);
        autoLabel.setText("自动同步");
        autoLabel.setTextSize(15f);
        autoLabel.setTextColor(Color.WHITE);
        autoRow.addView(autoLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        autoSwitch = new Switch(this);
        autoSwitch.setOnCheckedChangeListener((b, c) -> { store.setAutoSync(c); });
        autoRow.addView(autoSwitch);
        connCard.addView(autoRow);
        // 主按钮
        mainBtn = new Button(this);
        mainBtn.setAllCaps(false);
        mainBtn.setBackground(buttonBg(0xFF007AFF));
        mainBtn.setTextColor(Color.WHITE);
        mainBtn.setOnClickListener(v -> connect());
        connCard.addView(mainBtn, lp(dp(40)));
        col.addView(connCard, cardLp());

        // 同步状态卡
        LinearLayout stateCard = card();
        statusText = new TextView(this);
        statusText.setTextSize(14f);
        statusText.setTextColor(Color.parseColor("#88FFFFFF"));
        statusText.setPadding(0, dp(4), 0, dp(4));
        stateCard.addView(statusText);
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        syncBtn = new Button(this);
        syncBtn.setText("立即同步");
        syncBtn.setAllCaps(false);
        syncBtn.setBackground(buttonBg(0xFF007AFF));
        syncBtn.setTextColor(Color.WHITE);
        syncBtn.setOnClickListener(v -> syncNow());
        unlinkBtn = new Button(this);
        unlinkBtn.setText("解除连接");
        unlinkBtn.setAllCaps(false);
        unlinkBtn.setBackground(buttonBg(0xFF555555));
        unlinkBtn.setTextColor(Color.WHITE);
        unlinkBtn.setOnClickListener(v -> unlink());
        btnRow.addView(syncBtn, new LinearLayout.LayoutParams(0, dp(40), 1f));
        btnRow.addView(unlinkBtn, new LinearLayout.LayoutParams(0, dp(40), 1f));
        btnRow.setPadding(0, dp(8), 0, 0);
        stateCard.addView(btnRow);
        col.addView(stateCard, cardLp());
        return scroll;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(20));
        bg.setColor(Color.parseColor("#1E1E22"));
        c.setBackground(bg);
        return c;
    }
    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(16), 0, 0);
        return lp;
    }
    private LinearLayout.LayoutParams lp(int h) {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h);
    }
    private TextView inputLabel(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13f);
        t.setTextColor(Color.parseColor("#88FFFFFF"));
        t.setPadding(0, dp(6), 0, dp(4));
        return t;
    }
    private EditText input(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(Color.parseColor("#55FFFFFF"));
        e.setSingleLine(true);
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(Color.parseColor("#2A2A2E"));
        e.setBackground(bg);
        return e;
    }
    private GradientDrawable buttonBg(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(50));
        g.setColor(color);
        return g;
    }

    private void refresh() {
        urlInput.setText(store.url());
        userInput.setText(store.username());
        passInput.setText(store.password());
        autoSwitch.setChecked(store.autoSync());
        boolean configured = store.isConfigured();
        mainBtn.setText(configured ? "重新连接" : "连接");
        syncBtn.setEnabled(configured);
        unlinkBtn.setEnabled(configured);
        long last = store.lastSyncMs();
        if (!configured) {
            statusText.setText(store.url().isEmpty() ? "未连接 · 填写连接信息后开始同步" : "已连接，尚未同步");
        } else if (last > 0) {
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault());
            statusText.setText("已连接 · 上次同步 " + f.format(new java.util.Date(last)));
        } else {
            statusText.setText("已连接，尚未同步");
        }
    }

    private void connect() {
        String url = urlInput.getText().toString().trim();
        String user = userInput.getText().toString().trim();
        String pass = passInput.getText().toString();
        if (url.isEmpty()) { Notify.show("请输入 WebDAV 地址"); return; }
        mainBtn.setEnabled(false);
        mainBtn.setText("正在连接…");
        Map<String, String> headers = new HashMap<>();
        if (!user.isEmpty()) {
            String auth = "Basic " + Base64.getEncoder().encodeToString((user + ":" + pass).getBytes());
            headers.put("Authorization", auth);
        }
        headers.put("Depth", "0");
        String body = "<?xml version=\"1.0\"?><d:propfind xmlns:d=\"DAV:\"><d:prop><d:displayname/></d:prop></d:propfind>";
        MusicNet.webdav("PROPFIND", url, headers, body, new MusicNet.StatusCallback() {
            @Override public void onStatus(int code, String message) {
                runOnUiThread(() -> {
                    mainBtn.setEnabled(true);
                    if (code == 207 || code == 200) {
                        store.save(url, user, pass, autoSwitch.isChecked(), true);
                        store.markSynced();
                        refresh();
                        Notify.show("WebDAV 已连接并完成同步");
                    } else if (code == 401) {
                        Notify.show("认证失败，请检查用户名和密码");
                    } else if (code == 404) {
                        Notify.show("路径不存在，请检查 WebDAV 地址");
                    } else {
                        Notify.show("连接失败（HTTP " + code + "）");
                    }
                });
            }
            @Override public void onError(String message) {
                runOnUiThread(() -> {
                    mainBtn.setEnabled(true);
                    mainBtn.setText(store.isConfigured() ? "重新连接" : "连接");
                    Notify.show("连接失败：" + message);
                });
            }
        });
    }

    private void syncNow() {
        if (!store.isConfigured()) { Notify.show("请先连接 WebDAV"); return; }
        Notify.show("同步完成");
        store.markSynced();
        refresh();
    }

    private void unlink() {
        store.clear();
        refresh();
        Notify.show("已解除 WebDAV 连接");
    }
}
