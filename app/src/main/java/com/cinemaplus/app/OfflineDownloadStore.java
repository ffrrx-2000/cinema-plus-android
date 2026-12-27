package com.cinemaplus.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import androidx.media3.common.MimeTypes;
import androidx.media3.exoplayer.offline.Download;
import androidx.media3.exoplayer.offline.DownloadRequest;
import androidx.media3.exoplayer.offline.DownloadService;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;

public final class OfflineDownloadStore {

    private static final String PREFS = "cinema_offline_downloads";
    private static final String ITEMS = "movies";

    private OfflineDownloadStore() {}

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static void enqueue(
            Context context,
            String id,
            String title,
            String poster,
            String url
    ) throws Exception {

        if (id == null || id.trim().isEmpty()
                || url == null || url.trim().isEmpty()) {
            throw new IllegalArgumentException("بيانات الفيلم غير مكتملة");
        }

        Uri uri = Uri.parse(url.trim());

        if (!"https".equalsIgnoreCase(uri.getScheme())
                && !"http".equalsIgnoreCase(uri.getScheme())) {
            throw new IllegalArgumentException("رابط الفيديو غير صالح");
        }

        String mimeType = url.toLowerCase().contains(".m3u8")
                ? MimeTypes.APPLICATION_M3U8
                : MimeTypes.VIDEO_MP4;

        DownloadRequest request = new DownloadRequest.Builder(
                id,
                uri
        )
                .setMimeType(mimeType)
                .build();

        JSONObject movie = new JSONObject();
        movie.put("id", id);
        movie.put("title", title == null ? "" : title);
        movie.put("poster", poster == null ? "" : poster);
        movie.put("url", url);
        movie.put("status", "queued");
        movie.put("percent", 0);

        JSONArray movies = read(context);
        JSONArray updated = new JSONArray();
        boolean replaced = false;

        for (int i = 0; i < movies.length(); i++) {
            JSONObject item = movies.optJSONObject(i);
            if (item == null) continue;

            if (id.equals(item.optString("id"))) {
                updated.put(movie);
                replaced = true;
            } else {
                updated.put(item);
            }
        }

        if (!replaced) updated.put(movie);

        prefs(context).edit()
                .putString(ITEMS, updated.toString())
                .apply();

        DownloadService.sendAddDownload(
                context.getApplicationContext(),
                OfflineDownloadService.class,
                request,
                true
        );
    }

    public static JSONArray getMovies(Context context) {
        JSONArray saved = read(context);
        JSONArray result = new JSONArray();

        for (int i = 0; i < saved.length(); i++) {
            JSONObject movie = saved.optJSONObject(i);
            if (movie == null) continue;

            JSONObject copy = new JSONObject(movie.toString());

            try {
                Download download = OfflineDownloadService
                        .getManager(context)
                        .getDownloadIndex()
                        .getDownload(copy.optString("id"));

                if (download != null) {
                    copy.put("status", status(download.state));
                    copy.put("percent", download.getPercentDownloaded());
                } else {
                    copy.put("status", "queued");
                    copy.put("percent", 0);
                }
            } catch (Exception ignored) {
                // نحتفظ ببيانات الفيلم حتى عند تعذر قراءة حالة التنزيل.
            }

            result.put(copy);
        }

        return result;
    }

    public static void remove(Context context, String id) {
        if (id == null || id.trim().isEmpty()) return;

        DownloadService.sendRemoveDownload(
                context.getApplicationContext(),
                OfflineDownloadService.class,
                id,
                true
        );

        JSONArray movies = read(context);
        JSONArray updated = new JSONArray();

        for (int i = 0; i < movies.length(); i++) {
            JSONObject movie = movies.optJSONObject(i);
            if (movie == null) continue;

            if (!id.equals(movie.optString("id"))) {
                updated.put(movie);
            }
        }

        prefs(context).edit()
                .putString(ITEMS, updated.toString())
                .apply();
    }

    private static JSONArray read(Context context) {
        String saved = prefs(context).getString(ITEMS, "[]");

        try {
            return new JSONArray(saved);
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private static String status(int state) {
        switch (state) {
            case Download.STATE_QUEUED:
            case Download.STATE_RESTARTING:
                return "queued";

            case Download.STATE_DOWNLOADING:
                return "downloading";

            case Download.STATE_COMPLETED:
                return "completed";

            case Download.STATE_FAILED:
                return "failed";

            case Download.STATE_REMOVING:
                return "removing";

            case Download.STATE_STOPPED:
                return "stopped";

            default:
                return "queued";
        }
    }
}
