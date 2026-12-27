package com.cinemaplus.app;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.media3.common.StreamKey;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

// تنزيل حلقة واحدة أو موسم كامل بنفس الدقة
final class SeriesDownload {
    private SeriesDownload() {}

    static void start(Activity activity, String series, List<JSONObject> episodes) {
        Context app = activity.getApplicationContext();
        List<JSONObject> wanted = new ArrayList<>();
        for (JSONObject item : episodes) {
            String url = item.optString("url");
            if (url.startsWith("http") && item.optBoolean("available", true)
                    && !OfflineDownloadStore.exists(app, id(url))) {
                wanted.add(item);
            }
        }
        if (wanted.isEmpty()) {
            toast(app, "لا توجد حلقات جديدة للتنزيل");
            return;
        }

        if (android.os.Build.VERSION.SDK_INT >= 33
                && activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 7);
        }

        JSONObject first = wanted.get(0);
        QualityPicker.lastHeight = 0;
        QualityPicker.show(activity, first.optString("url"), keys -> {
            int height = QualityPicker.lastHeight;
            add(app, series, first, keys);
            toast(app, "بدأ تنزيل " + wanted.size() + " حلقة");
            if (wanted.size() == 1) return;
            Handler main = new Handler(Looper.getMainLooper());
            new Thread(() -> {
                for (JSONObject item : wanted.subList(1, wanted.size())) {
                    try {
                        List<StreamKey> own = QualityPicker.resolve(item.optString("url"), height);
                        main.post(() -> add(app, series, item, own));
                    } catch (Exception e) {
                        main.post(() -> toast(app, "تعذّر تنزيل " + item.optString("title")));
                    }
                }
            }).start();
        });
    }

    private static String id(String url) {
        return "ep" + Integer.toHexString(url.hashCode());
    }

    private static void add(Context app, String series, JSONObject item, List<StreamKey> keys) {
        String url = item.optString("url");
        try {
            OfflineDownloadStore.enqueue(app, id(url), series + " - " + item.optString("title"),
                    item.optString("poster"), url, keys);
            OfflineDownloadStore.tagEpisode(app, id(url), series,
                    item.optInt("season", 1), item.optInt("episode"));
        } catch (Exception e) {
            toast(app, "تعذّر تنزيل " + item.optString("title"));
        }
    }

    private static void toast(Context context, String text) {
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show();
    }
}
