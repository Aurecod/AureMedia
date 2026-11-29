package com.fongmi.android.tv.music.store;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * WebDAV 同步配置（对齐原版 webdav_config_store.dart）。
 * key：webdav_sync_url_v1 / _username_v1 / _password_v1 / webdav_auto_sync_v1 / webdav_linked_v1 / webdav_last_sync_v1。
 * 注：原版密码走 EncryptedSharedPreferences；此处先存普通 prefs（后续可迁移加密）。
 */
public class WebDavStore {
    private static final String PREFS = "webdav_prefs";
    private static final String K_URL = "webdav_sync_url_v1";
    private static final String K_USER = "webdav_sync_username_v1";
    private static final String K_PASS = "webdav_sync_password_v1";
    private static final String K_AUTO = "webdav_auto_sync_v1";
    private static final String K_LINKED = "webdav_linked_v1";
    private static final String K_LAST = "webdav_last_sync_v1";

    private final SharedPreferences p;
    public WebDavStore(Context c) { p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE); }

    public String url() { return p.getString(K_URL, ""); }
    public String username() { return p.getString(K_USER, ""); }
    public String password() { return p.getString(K_PASS, ""); }
    public boolean autoSync() { return p.getBoolean(K_AUTO, true); }
    public boolean linked() { return p.getBoolean(K_LINKED, false); }
    public long lastSyncMs() { return p.getLong(K_LAST, 0); }
    public boolean isConfigured() { return !url().isEmpty() && linked(); }

    public void save(String url, String user, String pass, boolean auto, boolean linked) {
        p.edit().putString(K_URL, url).putString(K_USER, user)
            .putString(K_PASS, pass).putBoolean(K_AUTO, auto)
            .putBoolean(K_LINKED, linked).apply();
    }
    public void setAutoSync(boolean v) { p.edit().putBoolean(K_AUTO, v).apply(); }
    public void setLinked(boolean v) { p.edit().putBoolean(K_LINKED, v).apply(); }
    public void markSynced() { p.edit().putLong(K_LAST, System.currentTimeMillis()).apply(); }
    public void clear() { p.edit().remove(K_URL).remove(K_USER).remove(K_PASS)
        .remove(K_AUTO).remove(K_LINKED).remove(K_LAST).apply(); }
}
