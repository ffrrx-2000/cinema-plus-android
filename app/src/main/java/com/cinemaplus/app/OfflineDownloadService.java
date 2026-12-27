
package com.cinemaplus.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import androidx.annotation.Nullable;
import androidx.media3.common.util.Util;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.cache.Cache;
import androidx.media3.datasource.cache.CacheDataSource;
import androidx.media3.datasource.cache.NoOpCacheEvictor;
import androidx.media3.datasource.cache.SimpleCache;
import androidx.media3.database.StandaloneDatabaseProvider;
import androidx.media3.exoplayer.offline.Download;
import androidx.media3.exoplayer.offline.DownloadManager;
import androidx.media3.exoplayer.offline.DownloadService;

import java.io.File;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

public class OfflineDownloadService extends DownloadService {

    private static final String CHANNEL_ID = "cinema_plus_downloads";
    private static final int NOTIFICATION_ID = 1001;

    private static DownloadManager downloadManager;
    private static Cache downloadCache;

    public OfflineDownloadService() {
        super(
                NOTIFICATION_ID,
                DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
                // null: القناة ننشئها بأنفسنا داخل createNotificationChannel
                null,
                0,
                0
        );
    }

    private static synchronized void createNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager =
                    (NotificationManager) context.getSystemService(
                            Context.NOTIFICATION_SERVICE
                    );

            if (manager != null &&
                    manager.getNotificationChannel(CHANNEL_ID) == null) {

                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID,
                        "تنزيلات Cinema Plus",
                        NotificationManager.IMPORTANCE_LOW
                );

                channel.setDescription("إشعارات تنزيل الأفلام");
                manager.createNotificationChannel(channel);
            }
        }
    }

    public static synchronized DownloadManager getManager(Context context) {
        Context appContext = context.getApplicationContext();

        if (downloadManager == null) {
            createNotificationChannel(appContext);

            File downloadDirectory =
                    new File(appContext.getFilesDir(), "movie_downloads");

            if (!downloadDirectory.exists()) {
                downloadDirectory.mkdirs();
            }

            StandaloneDatabaseProvider databaseProvider =
                    new StandaloneDatabaseProvider(appContext);

            downloadCache = new SimpleCache(
                    downloadDirectory,
                    new NoOpCacheEvictor(),
                    databaseProvider
            );

            DataSource.Factory dataSourceFactory =
                    new DefaultHttpDataSource.Factory()
                            .setUserAgent(Util.getUserAgent(
                                    appContext,
                                    "Cinema Plus"
                            ));

            Executor executor = Executors.newFixedThreadPool(3);

            downloadManager = new DownloadManager(
                    appContext,
                    databaseProvider,
                    downloadCache,
                    dataSourceFactory,
                    executor
            );

            downloadManager.setMaxParallelDownloads(2);

            // حفظ سبب فشل التنزيل الحقيقي حتى نعرضه في صفحة التنزيلات.
            downloadManager.addListener(new DownloadManager.Listener() {
                @Override
                public void onDownloadRemoved(DownloadManager manager, Download download) {
                    cancelNotice(appContext, download);
                }

                @Override
                public void onDownloadChanged(
                        DownloadManager manager,
                        Download download,
                        @Nullable Exception finalException
                ) {
                    if (download == null) return;

                    if (download.state == Download.STATE_COMPLETED
                            || download.state == Download.STATE_FAILED
                            || download.state == Download.STATE_STOPPED) {
                        notifyFinished(appContext, download);
                    } else {
                        cancelNotice(appContext, download);
                    }

                    SharedPreferences errors = appContext.getSharedPreferences(
                            "cinema_offline_download_errors",
                            Context.MODE_PRIVATE
                    );

                    String key = "error_" + download.request.id;

                    if (download.state == Download.STATE_FAILED) {
                        String message;
                        if (finalException != null) {
                            message = finalException.getClass().getSimpleName()
                                    + ": " + String.valueOf(finalException.getMessage());
                        } else {
                            message = "Media3 failureReason=" + download.failureReason;
                        }
                        errors.edit().putString(key, message).apply();
                    } else if (download.state == Download.STATE_QUEUED
                            || download.state == Download.STATE_DOWNLOADING
                            || download.state == Download.STATE_COMPLETED) {
                        errors.edit().remove(key).apply();
                    }
                }
            });
        }

        return downloadManager;
    }

    // إرجاع سبب فشل تنزيل فيلم محدد لعرضه في صفحة حسابي.
    public static String getDownloadError(Context context, String downloadId) {
        if (downloadId == null || downloadId.trim().isEmpty()) return "";
        return context.getApplicationContext().getSharedPreferences(
                "cinema_offline_download_errors",
                Context.MODE_PRIVATE
        ).getString("error_" + downloadId, "");
    }

    // إتاحة نفس ذاكرة التنزيلات للمشغل
    public static synchronized Cache getDownloadCache(Context context) {
        getManager(context);
        return downloadCache;
    }

    // مصدر بيانات يقرأ من التنزيلات أولاً، ويستخدم الشبكة عند الحاجة
    public static DataSource.Factory getPlaybackDataSourceFactory(Context context) {
        Cache cache = getDownloadCache(context);

        DataSource.Factory upstreamFactory =
                new DefaultHttpDataSource.Factory()
                        .setUserAgent(Util.getUserAgent(
                                context.getApplicationContext(),
                                "Cinema Plus"
                        ));

        return new CacheDataSource.Factory()
                .setCache(cache)
                // المشاهدة العادية تقرأ من التنزيلات ولا تكتب فيها
                .setCacheWriteDataSinkFactory(null)
                .setUpstreamDataSourceFactory(upstreamFactory);
    }

    @Override
    public DownloadManager getDownloadManager() {
        return getManager(this);
    }

    @Nullable
    @Override
    protected androidx.media3.exoplayer.scheduler.Scheduler getScheduler() {
        return null;
    }

    @Override
    protected android.app.Notification getForegroundNotification(
            List<Download> downloads,
            int notMetRequirements
    ) {
        Download current = null;
        int active = 0;
        for (Download download : downloads) {
            if (download.state == Download.STATE_DOWNLOADING) {
                if (current == null) current = download;
                active++;
            }
        }

        String title = "تنزيل الأفلام";
        String text = notMetRequirements != 0 ? "بانتظار الاتصال بالإنترنت" : "جارٍ التحضير...";
        int percent = 0;
        boolean unknown = true;

        if (current != null) {
            title = movieName(current);
            float done = current.getPercentDownloaded();
            if (done >= 0) {
                unknown = false;
                percent = Math.min(100, (int) done);
                text = percent + "% • متبقي " + (100 - percent) + "%";
                if (done > 1) {
                    // تقدير الحجم المتبقي من الحجم المنزّل
                    long left = (long) (current.getBytesDownloaded() * (100 - done) / done);
                    text += " (نحو " + (left / (1024 * 1024)) + " م.ب)";
                }
            }
            if (active > 1) title += " (+" + (active - 1) + ")";
        }

        Notification.Builder builder = builder(this)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(text)
                .setProgress(100, percent, unknown)
                .setContentIntent(openDownloads(this))
                .setOnlyAlertOnce(true)
                .setOngoing(true);

        if (Build.VERSION.SDK_INT >= 31) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        }

        if (current != null) {
            builder.addAction(action(this, "إيقاف مؤقت", current,
                    buildSetStopReasonIntent(this, OfflineDownloadService.class,
                            current.request.id, 1, true)));
        }

        return builder.build();
    }

    private static String movieName(Download download) {
        String name = Util.fromUtf8Bytes(download.request.data);
        return name.isEmpty() ? "فيلم" : name;
    }

    private static Notification.Builder builder(Context context) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(context, CHANNEL_ID)
                : new Notification.Builder(context);
    }

    private static PendingIntent openDownloads(Context context) {
        return PendingIntent.getActivity(context, 0,
                new Intent(context, DownloadsActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static void cancelNotice(Context context, Download download) {
        NotificationManager manager = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager != null) manager.cancel(download.request.id.hashCode());
    }

    private static Notification.Action action(Context context, String label,
                                              Download download, Intent intent) {
        int code = download.request.id.hashCode();
        int flags = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent pending = Build.VERSION.SDK_INT >= 26
                ? PendingIntent.getForegroundService(context, code, intent, flags)
                : PendingIntent.getService(context, code, intent, flags);
        return new Notification.Action.Builder(null, label, pending).build();
    }

    // إشعار الاكتمال أو الفشل أو الإيقاف المؤقت
    private static void notifyFinished(Context context, Download download) {
        NotificationManager manager = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        boolean done = download.state == Download.STATE_COMPLETED;
        boolean paused = download.state == Download.STATE_STOPPED;
        Notification.Builder builder = builder(context)
                .setSmallIcon(done ? android.R.drawable.stat_sys_download_done
                        : paused ? android.R.drawable.ic_media_pause
                        : android.R.drawable.stat_notify_error)
                .setContentTitle(movieName(download))
                .setContentText(done ? "اكتمل التنزيل" : paused ? "متوقف مؤقتاً" : "فشل التنزيل")
                .setContentIntent(openDownloads(context))
                .setOnlyAlertOnce(true)
                .setAutoCancel(!paused);
        if (paused) {
            builder.addAction(action(context, "استئناف", download,
                    buildSetStopReasonIntent(context, OfflineDownloadService.class,
                            download.request.id, Download.STOP_REASON_NONE, true)));
        } else if (!done) {
            builder.addAction(action(context, "إعادة المحاولة", download,
                    buildAddDownloadIntent(context, OfflineDownloadService.class,
                            download.request, true)));
        }
        manager.notify(download.request.id.hashCode(), builder.build());
    }
}
