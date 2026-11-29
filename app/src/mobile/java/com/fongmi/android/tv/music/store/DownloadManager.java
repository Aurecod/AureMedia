package com.fongmi.android.tv.music.store;

import android.content.Context;
import android.os.Environment;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * 下载执行器（OkHttp 流式下载 → Download/ 目录，进度回调）。
 * 对齐 CyShineMusic DownloadManager（简化：单线程池串行 + 进度轮询）。
 */
public class DownloadManager {

    public interface Listener {
        void onProgress(String taskId, long downloaded, long total);
        void onDone(String taskId, String path);
        void onError(String taskId, String message);
    }

    private static DownloadManager instance;
    private final OkHttpClient client = new OkHttpClient.Builder().build();
    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final Map<String, File> inFlight = new HashMap<>();
    private final Context context;

    private DownloadManager(Context context) {
        this.context = context.getApplicationContext();
    }

    public static synchronized DownloadManager get(Context context) {
        if (instance == null) instance = new DownloadManager(context);
        return instance;
    }

    public void download(String taskId, String url, Map<String, String> headers,
                         String fileName, Listener listener) {
        executor.execute(() -> {
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS), "AureMedia");
            if (!dir.exists()) dir.mkdirs();
            File output = new File(dir, sanitize(fileName));
            inFlight.put(taskId, output);
            try {
                Request.Builder builder = new Request.Builder().url(url);
                if (headers != null) {
                    for (Map.Entry<String, String> e : headers.entrySet()) {
                        builder.header(e.getKey(), e.getValue());
                    }
                }
                try (Response response = client.newCall(builder.build()).execute()) {
                    if (!response.isSuccessful()) {
                        listener.onError(taskId, "HTTP " + response.code());
                        return;
                    }
                    ResponseBody body = response.body();
                    if (body == null) {
                        listener.onError(taskId, "响应体为空");
                        return;
                    }
                    long total = body.contentLength();
                    long downloaded = 0;
                    try (InputStream in = body.byteStream();
                         FileOutputStream out = new FileOutputStream(output)) {
                        byte[] buffer = new byte[64 * 1024];
                        int read;
                        while ((read = in.read(buffer)) != -1) {
                            out.write(buffer, 0, read);
                            downloaded += read;
                            listener.onProgress(taskId, downloaded, total);
                        }
                    }
                    listener.onDone(taskId, output.getAbsolutePath());
                }
            } catch (Exception e) {
                listener.onError(taskId, e.getMessage() == null ? "下载失败" : e.getMessage());
            } finally {
                inFlight.remove(taskId);
            }
        });
    }

    public void cancel(String taskId) {
        File output = inFlight.get(taskId);
        if (output != null && output.exists()) output.delete();
        inFlight.remove(taskId);
    }

    private static String sanitize(String name) {
        String cleaned = name == null ? "song" : name.replaceAll("[\\\\/:*?\"<>|]", "_");
        return cleaned.isEmpty() ? "song" : cleaned;
    }
}
