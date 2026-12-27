package com.cinemaplus.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// يفحص الموقع دورياً ويرسل إشعاراً عند إضافة فيلم جديد
public class NewMoviesJob extends JobService {
    private static final String CHANNEL = "cinema_plus_new";

    static void schedule(Context context) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (scheduler == null || scheduler.getPendingJob(2001) != null) return;
        scheduler.schedule(new JobInfo.Builder(2001, new ComponentName(context, NewMoviesJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(3L * 60 * 60 * 1000)
                .setPersisted(true)
                .build());
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            try {
                check();
            } catch (Exception ignored) {
            }
            jobFinished(params, false);
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }

    private void check() throws Exception {
        Matcher found = Pattern.compile("movie\\.html\\?tmdb=(\\d+)&(?:amp;)?mux=([A-Za-z0-9_-]+)")
                .matcher(download("https://ffrrx-2000.github.io/cinema-plas-bot/discover.html"));
        SharedPreferences prefs = getSharedPreferences("new_movies", MODE_PRIVATE);
        Set<String> known = new HashSet<>(prefs.getStringSet("ids", new HashSet<>()));
        boolean first = known.isEmpty();
        List<String[]> fresh = new ArrayList<>();
        while (found.find()) {
            if (known.add(found.group(1))) fresh.add(new String[]{found.group(1), found.group(2)});
        }
        prefs.edit().putStringSet("ids", known).apply();
        // أول فحص يحفظ القائمة فقط
        if (first || fresh.isEmpty()) return;

        String[] movie = fresh.get(0);
        String title = "فيلم جديد";
        try {
            title = new JSONObject(download("https://api.themoviedb.org/3/movie/" + movie[0]
                    + "?api_key=06f120992cfacd7c118f6e7086d23544&language=ar")).optString("title", title);
        } catch (Exception ignored) {
        }

        NotificationManager manager = getSystemService(NotificationManager.class);
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(new NotificationChannel(
                    CHANNEL, "الأفلام الجديدة", NotificationManager.IMPORTANCE_DEFAULT));
            builder = new Notification.Builder(this, CHANNEL);
        } else {
            builder = new Notification.Builder(this);
        }
        Intent open = new Intent(this, MovieDetailsActivity.class)
                .putExtra("tmdb", movie[0]).putExtra("mux", movie[1]);
        manager.notify(2001, builder
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle("أضيف جديد في Cinema Plus")
                .setContentText(fresh.size() == 1 ? title : title + " و" + (fresh.size() - 1) + " غيره")
                .setContentIntent(PendingIntent.getActivity(this, 2001, open,
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                .setAutoCancel(true)
                .build());
    }

    private static String download(String address) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            return out.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }
}
