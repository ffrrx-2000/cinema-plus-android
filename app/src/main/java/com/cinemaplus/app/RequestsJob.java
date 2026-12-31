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

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;

import java.util.concurrent.TimeUnit;

// إشعارات الطلبات: للمدير عند طلب جديد، وللمستخدم عند تغيّر حالة طلبه
public class RequestsJob extends JobService {
    private static final String CHANNEL = "cinema_plus_requests";

    static void schedule(Context context) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (scheduler == null || scheduler.getPendingJob(2002) != null) return;
        scheduler.schedule(new JobInfo.Builder(2002, new ComponentName(context, RequestsJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(15L * 60 * 1000)
                .setPersisted(true)
                .build());
    }

    @Override
    public boolean onStartJob(JobParameters params) {
        new Thread(() -> {
            check(getApplicationContext());
            jobFinished(params, false);
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }

    // تُستدعى من خيط خلفي فقط
    static synchronized void check(Context context) {
        news(context);
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        try {
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            SharedPreferences seen = context.getSharedPreferences(
                    "requests_" + user.getUid(), Context.MODE_PRIVATE);

            // طلباتي: أشعر عند "جارٍ العمل" أو "تمت الإضافة"
            boolean ready = seen.getBoolean("mine_ready", false);
            for (DocumentSnapshot doc : Tasks.await(db.collection("requests")
                    .whereEqualTo("uid", user.getUid()).get(Source.SERVER), 30, TimeUnit.SECONDS)) {
                String status = String.valueOf(doc.getString("status"));
                String before = seen.getString(doc.getId(), "sent");
                if (status.equals(before)) continue;
                seen.edit().putString(doc.getId(), status).apply();
                if (!ready) continue;
                if (status.equals("done")) {
                    show(context, doc.getId().hashCode(), "تمت إضافة طلبك 🎬",
                            doc.getString("name") + " صار متوفراً، مشاهدة ممتعة", false);
                } else if (status.equals("working")) {
                    show(context, doc.getId().hashCode(), "جارٍ العمل على طلبك",
                            String.valueOf(doc.getString("name")), false);
                }
            }
            seen.edit().putBoolean("mine_ready", true).apply();

            // المدير: أشعر بكل طلب جديد
            if (!Tasks.await(db.collection("admins").document(user.getUid()).get(),
                    30, TimeUnit.SECONDS).exists()) return;
            boolean adminReady = seen.getBoolean("admin_ready", false);
            for (DocumentSnapshot doc : Tasks.await(db.collection("requests")
                    .get(Source.SERVER), 30, TimeUnit.SECONDS)) {
                String key = "new_" + doc.getId();
                if (seen.getBoolean(key, false)) continue;
                seen.edit().putBoolean(key, true).apply();
                if (adminReady && "sent".equals(doc.getString("status"))) {
                    show(context, key.hashCode(), "طلب فيلم جديد",
                            doc.getString("name") + " • " + doc.getString("origin"), true);
                }
            }
            seen.edit().putBoolean("admin_ready", true).apply();
        } catch (Exception ignored) {
        }
    }

    private static void news(Context context) {
        try {
            SharedPreferences seen = context.getSharedPreferences("news", Context.MODE_PRIVATE);
            long last = seen.getLong("notified", 0);
            long newest = last;
            for (DocumentSnapshot doc : Tasks.await(FirebaseFirestore.getInstance().collection("news")
                    .orderBy("at", com.google.firebase.firestore.Query.Direction.DESCENDING)
                    .limit(5).get(Source.SERVER), 30, TimeUnit.SECONDS)) {
                Long at = doc.getLong("at");
                if (at == null || at <= last) continue;
                newest = Math.max(newest, at);
                if (last > 0) {
                    show(context, doc.getId().hashCode(), "رسالة من " + doc.getString("sender"),
                            String.valueOf(doc.getString("text")), false);
                }
            }
            seen.edit().putLong("notified", Math.max(newest, 1)).apply();
        } catch (Exception ignored) {
        }
    }

    private static void show(Context context, int id, String title, String text, boolean admin) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(new NotificationChannel(
                    CHANNEL, "طلبات الأفلام", NotificationManager.IMPORTANCE_HIGH));
            builder = new Notification.Builder(context, CHANNEL);
        } else {
            builder = new Notification.Builder(context);
        }
        Intent open = title.startsWith("رسالة")
                ? new Intent(context, NotificationsActivity.class)
                : new Intent(context, RequestsActivity.class).putExtra("admin", admin);
        manager.notify(id, builder
                .setSmallIcon(android.R.drawable.ic_dialog_email)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(PendingIntent.getActivity(context, title.startsWith("رسالة") ? 3003 : admin ? 3001 : 3002, open,
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                .setAutoCancel(true)
                .build());
    }
}
