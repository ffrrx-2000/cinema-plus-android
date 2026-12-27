package com.cinemaplus.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.net.Uri;

import androidx.media3.common.StreamKey;
import androidx.media3.exoplayer.hls.playlist.HlsMultivariantPlaylist;
import androidx.media3.exoplayer.hls.playlist.HlsPlaylist;
import androidx.media3.exoplayer.hls.playlist.HlsPlaylistParser;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeMap;

// يفحص رابط HLS ويعرض الدقات المتوفرة للتنزيل
final class QualityPicker {

    interface Listener {
        // قائمة فارغة = الملف له دقة واحدة، فيُنزّل كما هو
        void onPicked(List<StreamKey> keys);
    }

    private QualityPicker() {}

    static void show(Activity activity, String url, Listener listener) {
        if (!url.toLowerCase().contains(".m3u8")) {
            listener.onPicked(Collections.emptyList());
            return;
        }

        boolean[] cancelled = {false};
        AlertDialog loading = new AlertDialog.Builder(activity,
                android.R.style.Theme_Material_Dialog_Alert)
                .setMessage("جارٍ فحص الدقات المتوفرة...")
                .setNegativeButton("إلغاء", (d, w) -> cancelled[0] = true)
                .setOnCancelListener(d -> cancelled[0] = true)
                .show();

        new Thread(() -> {
            HlsPlaylist playlist = null;
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(10000);
                c.setReadTimeout(15000);
                try (InputStream in = c.getInputStream()) {
                    playlist = new HlsPlaylistParser()
                            .parse(Uri.parse(c.getURL().toString()), in);
                } finally {
                    c.disconnect();
                }
            } catch (IOException ignored) {
            }

            HlsPlaylist result = playlist;
            activity.runOnUiThread(() -> {
                if (cancelled[0] || activity.isFinishing() || activity.isDestroyed()) return;
                loading.dismiss();

                if (result == null) {
                    new AlertDialog.Builder(activity,
                            android.R.style.Theme_Material_Dialog_Alert)
                            .setMessage("تعذّر فحص الرابط، تأكد من الاتصال وحاول مجدداً")
                            .setPositiveButton("حسناً", null)
                            .show();
                } else if (result instanceof HlsMultivariantPlaylist) {
                    choose(activity, (HlsMultivariantPlaylist) result, listener);
                } else {
                    listener.onPicked(Collections.emptyList());
                }
            });
        }).start();
    }

    private static void choose(Activity activity, HlsMultivariantPlaylist playlist,
                               Listener listener) {
        // لكل دقة نحتفظ بأعلى معدل بت
        TreeMap<Integer, Integer> best = new TreeMap<>(Collections.reverseOrder());
        for (int i = 0; i < playlist.variants.size(); i++) {
            int height = playlist.variants.get(i).format.height;
            if (height <= 0) continue;
            Integer old = best.get(height);
            if (old == null || playlist.variants.get(i).format.bitrate
                    > playlist.variants.get(old).format.bitrate) {
                best.put(height, i);
            }
        }

        if (best.isEmpty()) {
            listener.onPicked(Collections.emptyList());
            return;
        }

        List<Integer> indexes = new ArrayList<>(best.values());
        List<String> labels = new ArrayList<>();
        for (int height : best.keySet()) labels.add(height + "p");

        new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("اختر دقة التنزيل")
                .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                    List<StreamKey> keys = new ArrayList<>();
                    keys.add(new StreamKey(
                            HlsMultivariantPlaylist.GROUP_INDEX_VARIANT, indexes.get(which)));
                    // نُبقي كل مسارات الصوت والترجمة
                    for (int i = 0; i < playlist.audios.size(); i++) {
                        keys.add(new StreamKey(HlsMultivariantPlaylist.GROUP_INDEX_AUDIO, i));
                    }
                    for (int i = 0; i < playlist.subtitles.size(); i++) {
                        keys.add(new StreamKey(HlsMultivariantPlaylist.GROUP_INDEX_SUBTITLE, i));
                    }
                    listener.onPicked(keys);
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }
}
