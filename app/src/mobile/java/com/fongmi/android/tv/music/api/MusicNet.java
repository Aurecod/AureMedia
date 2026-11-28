package com.fongmi.android.tv.music.api;

import android.os.Handler;
import android.os.Looper;

/**
 * 网络线程工具 —— 子线程执行、主线程回调（UI 层统一入口）
 */
public final class MusicNet {

    public interface Throwing {
        Object call() throws Exception;
    }

    public interface Callback<T> {
        void onResult(T t);
    }

    private MusicNet() { }

    /** 子线程执行任务，结果回主线程（失败回调 null） */
    public static <T> void run(Throwing task, Callback<T> cb) {
        new Thread(() -> {
            final Object[] box = new Object[1];
            try {
                box[0] = task.call();
            } catch (Exception ignored) {
            }
            if (cb != null) {
                new Handler(Looper.getMainLooper()).post(() -> cb.onResult((T) box[0]));
            }
        }, "music-net").start();
    }

    /** 主线程 post */
    public static void post(Runnable r) {
        new Handler(Looper.getMainLooper()).post(r);
    }

    /** 格式化时长：秒 → mm:ss */
    public static String mmss(long sec) {
        if (sec <= 0) return "0:00";
        long m = sec / 60;
        long s = sec % 60;
        return m + ":" + (s < 10 ? "0" : "") + s;
    }

    /** 播放量简写：12.3万 / 12.3亿 */
    public static String count(long n) {
        if (n >= 100000000L) return String.format("%.1f亿", n / 100000000.0);
        if (n >= 10000) return String.format("%.1f万", n / 10000.0);
        return String.valueOf(n);
    }
}
