package com.cinemaplus.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.widget.ImageView;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class PosterCache {

    private static final ExecutorService executor =
            Executors.newFixedThreadPool(3);

    private static final Handler main =
            new Handler(Looper.getMainLooper());

    private static final LruCache<String, Bitmap> memory =
            new LruCache<String, Bitmap>(24 * 1024 * 1024) {
                @Override
                protected int sizeOf(String key, Bitmap value) {
                    return value.getByteCount();
                }
            };

    private PosterCache() {}

    public static void load(
            Context context,
            String imageUrl,
            ImageView target
    ) {
        if (imageUrl == null || !imageUrl.startsWith("http")) {
            return;
        }

        final String url = imageUrl.trim();
        target.setTag(url);

        Bitmap cached = memory.get(url);

        if (cached != null) {
            target.setImageBitmap(cached);
            return;
        }

        executor.execute(() -> {
            Bitmap bitmap = null;
            File file = null;

            try {
                File folder = new File(
                        context.getFilesDir(),
                        "poster-cache"
                );

                if (!folder.exists()) {
                    folder.mkdirs();
                }

                file = new File(folder, hash(url) + ".img");

                // اقرأ الصورة المحفوظة أولاً
                if (file.exists() && file.length() > 0) {
                    bitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
                }

                // إذا لم تكن محفوظة، حمّلها مرة واحدة
                if (bitmap == null) {
                    HttpURLConnection connection =
                            (HttpURLConnection) new URL(url).openConnection();

                    connection.setConnectTimeout(10000);
                    connection.setReadTimeout(15000);
                    connection.setInstanceFollowRedirects(true);
                    connection.setRequestProperty(
                            "User-Agent",
                            "CinemaPlus Android"
                    );

                    try {
                        connection.connect();

                        if (connection.getResponseCode() == 200) {
                            File temp = new File(
                                    file.getAbsolutePath() + ".tmp"
                            );

                            try (
                                    InputStream input = connection.getInputStream();
                                    FileOutputStream output = new FileOutputStream(temp)
                            ) {
                                byte[] buffer = new byte[8192];
                                int count;

                                while ((count = input.read(buffer)) != -1) {
                                    output.write(buffer, 0, count);
                                }

                                output.flush();
                            }

                            if (temp.length() > 0) {
                                if (file.exists()) file.delete();
                                temp.renameTo(file);
                                bitmap = BitmapFactory.decodeFile(
                                        file.getAbsolutePath()
                                );
                            } else {
                                temp.delete();
                            }
                        }
                    } finally {
                        connection.disconnect();
                    }
                }

                if (bitmap != null) {
                    memory.put(url, bitmap);
                }

            } catch (Exception ignored) {
            }

            final Bitmap result = bitmap;

            if (result != null) {
                main.post(() -> {
                    if (url.equals(target.getTag())) {
                        target.setImageBitmap(result);
                    }
                });
            }
        });
    }

    private static String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(value.getBytes("UTF-8"));

            StringBuilder result = new StringBuilder();

            for (byte b : bytes) {
                result.append(String.format("%02x", b));
            }

            return result.toString();

        } catch (Exception e) {
            return Integer.toHexString(value.hashCode());
        }
    }
}
