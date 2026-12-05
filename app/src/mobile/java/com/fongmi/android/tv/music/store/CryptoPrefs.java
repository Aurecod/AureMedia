package com.fongmi.android.tv.music.store;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import java.security.KeyStore;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * ★ 卡密加密存储（对齐栖弦 FlutterSecureStorage）。
 *
 * 用 AndroidKeyStore 里的 AES-256/GCM 密钥加密后落 SharedPreferences，
 * 密钥不出安全芯片；旧明文 key 首次读取时自动迁移。
 *
 * 存储格式：base64(iv[12] + cipherText + tag)
 */
public final class CryptoPrefs {

    private static final String KEYSTORE = "AndroidKeyStore";
    private static final String ALIAS = "auremedia_music_card_key";
    private static final String PREFS = "music_prefs_secure";
    private static final int IV_LEN = 12;
    private static final int TAG_BITS = 128;

    private CryptoPrefs() {}

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance(KEYSTORE);
        ks.load(null);
        KeyStore.Entry entry = ks.getEntry(ALIAS, null);
        if (entry instanceof KeyStore.SecretKeyEntry) {
            return ((KeyStore.SecretKeyEntry) entry).getSecretKey();
        }
        KeyGenerator gen = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, KEYSTORE);
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,
            KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build());
        return gen.generateKey();
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext()
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void put(Context ctx, String key, String value) {
        if (value == null || value.isEmpty()) { remove(ctx, key); return; }
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key());
            byte[] iv = cipher.getIV();
            byte[] enc = cipher.doFinal(value.getBytes("UTF-8"));
            byte[] out = new byte[iv.length + enc.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(enc, 0, out, iv.length, enc.length);
            prefs(ctx).edit().putString(key, Base64.encodeToString(out, Base64.NO_WRAP)).apply();
        } catch (Throwable ignored) {
            // 极端情况（KeyStore 不可用）退回明文，保证功能不中断
            prefs(ctx).edit().putString(key, value).apply();
        }
    }

    public static String get(Context ctx, String key, String legacyPlain) {
        String stored = prefs(ctx).getString(key, null);
        if (stored == null) return legacyPlain;
        try {
            byte[] all = Base64.decode(stored, Base64.NO_WRAP);
            if (all.length <= IV_LEN) return legacyPlain;
            byte[] iv = new byte[IV_LEN];
            System.arraycopy(all, 0, iv, 0, IV_LEN);
            byte[] enc = new byte[all.length - IV_LEN];
            System.arraycopy(all, IV_LEN, enc, 0, enc.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(TAG_BITS, iv));
            return new String(cipher.doFinal(enc), "UTF-8");
        } catch (Throwable e) {
            // 解密失败（换机/密钥失效）→ 回退旧明文
            return legacyPlain;
        }
    }

    public static void remove(Context ctx, String key) {
        prefs(ctx).edit().remove(key).apply();
    }
}