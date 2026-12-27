
package com.cinemaplus.app;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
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
import androidx.media3.exoplayer.offline.DownloadNotificationHelper;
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
    private static DownloadNotificationHelper notificationHelper;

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
                public void onDownloadChanged(
                        DownloadManager manager,
                        Download download,
                        @Nullable Exception finalException
                ) {
                    if (download == null) return;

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
        if (notificationHelper == null) {
            notificationHelper = new DownloadNotificationHelper(
                    this,
                    CHANNEL_ID
            );
        }

        return notificationHelper.buildProgressNotification(
                this,
                R.drawable.ic_launcher,
                null,
                "تنزيل الأفلام",
                downloads,
                notMetRequirements
        );
    }
}
