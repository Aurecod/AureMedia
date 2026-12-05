package com.fongmi.android.tv.music.store;

import android.content.Context;
import android.content.Context;
import android.content.SharedPreferences;

import com.fongmi.android.tv.music.model.AppleMusicService;

/**
 * ★ Apple Music 卡密与服务选择存储（对齐栖弦 core/storage/apple_music_card_store.dart）。
 *
 * 栖弦用 FlutterSecureStorage，安卓端这里用普通 SharedPreferences
 * （贡献卡密明文落盘，注意不要外泄备份）。
 *
 * key：
 *  - apple_music_ikun_card / apple_music_ceru_card
 *  - apple_music_service（directory|ikun|ceru，旧值 linglan 视为 ceru）
 */
public final class AppleMusicCardStore {

    private static final String PREFS = "music_prefs";
    /** ★ 卡密加密后的存储 key（CryptoPrefs 内部再分表）。 */
    private static final String KEY_SERVICE = "apple_music_service";
    private static final String KEY_IKUN = "apple_music_ikun_card";
    private static final String KEY_CERU = "apple_music_ceru_card";
    private static final String KEY_CERU_LEGACY = "apple_music_linglan_card";
    private static final int MAX_CARD_LEN = 4096;

    private static volatile AppleMusicCardStore instance;
    private final SharedPreferences prefs;
    private final Context context;

    private AppleMusicCardStore(Context context) {
        this.context = context.getApplicationContext();
        prefs = this.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static AppleMusicCardStore get(Context context) {
        if (instance == null) {
            synchronized (AppleMusicCardStore.class) {
                if (instance == null) instance = new AppleMusicCardStore(context);
            }
        }
        return instance;
    }

    private static String key(AppleMusicService service) {
        switch (service) {
            case IKUN: return KEY_IKUN;
            case CERU: return KEY_CERU;
            default: return null;
        }
    }

    /** 读取卡密（无则 null）。 */
    public String card(AppleMusicService service) {
        String k = key(service);
        if (k == null) return null;
        // ★ 优先读加密存储，回退旧明文（首次自动迁移）
        String card = CryptoPrefs.get(context, k, prefs.getString(k, null));
        if (card != null) card = card.trim();
        if (card != null && !card.isEmpty()) return card;
        // 聆澜旧 key 兼容
        if (service == AppleMusicService.CERU) {
            String legacy = CryptoPrefs.get(context, KEY_CERU_LEGACY,
                prefs.getString(KEY_CERU_LEGACY, null));
            if (legacy != null) legacy = legacy.trim();
            if (legacy != null && !legacy.isEmpty()) return legacy;
        }
        return null;
    }

    public boolean hasCard(AppleMusicService service) {
        String c = card(service);
        return c != null && !c.isEmpty();
    }

    /** 写入卡密（空 = 清除）。 */
    public void saveCard(AppleMusicService service, String value) {
        String k = key(service);
        if (k == null) return;
        String card = value == null ? "" : value.trim();
        if (card.isEmpty()) {
            CryptoPrefs.remove(context, k);
            prefs.edit().remove(k).apply();
            if (service == AppleMusicService.CERU) {
                CryptoPrefs.remove(context, KEY_CERU_LEGACY);
                prefs.edit().remove(KEY_CERU_LEGACY).apply();
            }
        } else {
            CryptoPrefs.put(context, k, card);
            prefs.edit().remove(k).apply();
        }
    }

    public void clearCard(AppleMusicService service) {
        saveCard(service, null);
    }

    /** 当前服务；无卡密时自动回落（对齐栖弦 _choose）。 */
    public AppleMusicService service() {
        String code = prefs.getString(KEY_SERVICE, null);
        boolean hasIkun = hasCard(AppleMusicService.IKUN);
        boolean hasCeru = hasCard(AppleMusicService.CERU);
        if (hasCeru && (AppleMusicService.CERU.getCode().equalsIgnoreCase(code)
            || "linglan".equalsIgnoreCase(code) || !hasIkun)) {
            return AppleMusicService.CERU;
        }
        return hasIkun ? AppleMusicService.IKUN : AppleMusicService.DIRECTORY;
    }

    public void selectService(AppleMusicService service) {
        prefs.edit().putString(KEY_SERVICE, service.getCode()).apply();
    }

    /** 卡密格式校验（长度/空白），不联网。 */
    public static String validateFormat(AppleMusicService service, String card) {
        String c = card == null ? "" : card.trim();
        if (c.isEmpty()) return "请输入 " + service.getLabel() + " 卡密";
        if (c.length() > MAX_CARD_LEN) return "请输入有效的 " + service.getLabel() + " 卡密";
        if (c.matches(".*\\s.*")) return "请输入有效的 " + service.getLabel() + " 卡密";
        return null;
    }

    /** 未配置时的提示文案（对齐栖弦 appleMusicCardRequiredMessage）。 */
    public static String requiredMessage(AppleMusicService service) {
        return service.needsCard()
            ? "请在设置 → 音源与网络 → Apple Music 中导入 " + service.getLabel() + " 卡密"
            : "请在设置 → 音源与网络 → Apple Music 中导入卡密并选择服务";
    }
}