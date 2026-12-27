package com.cinemaplus.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.mediarouter.media.MediaRouteSelector;
import androidx.mediarouter.media.MediaRouter;

import com.google.android.gms.cast.CastMediaControlIntent;
import com.google.android.gms.cast.MediaInfo;
import com.google.android.gms.cast.MediaLoadRequestData;
import com.google.android.gms.cast.MediaMetadata;
import com.google.android.gms.cast.framework.CastContext;
import com.google.android.gms.cast.framework.CastSession;
import com.google.android.gms.cast.framework.SessionManagerListener;
import com.google.android.gms.cast.framework.media.RemoteMediaClient;

import java.util.ArrayList;
import java.util.List;

// البث إلى التلفزيون عبر Chromecast
final class CastHelper {

    interface Source {
        String url();
        String title();
        long position();
        void onCasting();
    }

    private final Activity activity;
    private final Source source;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final MediaRouter.Callback scan = new MediaRouter.Callback() {};
    private CastContext cast;
    private MediaRouter router;
    private MediaRouteSelector selector;

    private final SessionManagerListener<CastSession> listener = new SessionManagerListener<CastSession>() {
        @Override public void onSessionStarted(CastSession s, String id) { load(); }
        @Override public void onSessionResumed(CastSession s, boolean suspended) {}
        @Override public void onSessionStarting(CastSession s) {}
        @Override public void onSessionStartFailed(CastSession s, int error) { toast("تعذّر الاتصال بالتلفزيون"); }
        @Override public void onSessionEnding(CastSession s) {}
        @Override public void onSessionEnded(CastSession s, int error) {}
        @Override public void onSessionResuming(CastSession s, String id) {}
        @Override public void onSessionResumeFailed(CastSession s, int error) {}
        @Override public void onSessionSuspended(CastSession s, int reason) {}
    };

    CastHelper(Activity activity, Source source) {
        this.activity = activity;
        this.source = source;
        try {
            cast = CastContext.getSharedInstance(activity.getApplicationContext());
            router = MediaRouter.getInstance(activity);
            selector = new MediaRouteSelector.Builder()
                    .addControlCategory(CastMediaControlIntent.categoryForCast(
                            CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID))
                    .build();
            cast.getSessionManager().addSessionManagerListener(listener, CastSession.class);
        } catch (Exception e) {
            cast = null; // جهاز بدون خدمات Google
        }
    }

    boolean connected() {
        if (cast == null) return false;
        CastSession session = cast.getSessionManager().getCurrentCastSession();
        return session != null && session.isConnected();
    }

    void load() {
        if (!connected()) return;
        RemoteMediaClient client = cast.getSessionManager().getCurrentCastSession().getRemoteMediaClient();
        if (client == null) return;
        String url = source.url();
        MediaMetadata info = new MediaMetadata(MediaMetadata.MEDIA_TYPE_MOVIE);
        info.putString(MediaMetadata.KEY_TITLE, source.title());
        client.load(new MediaLoadRequestData.Builder()
                .setMediaInfo(new MediaInfo.Builder(url)
                        .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
                        .setContentType(url.contains(".m3u8") ? "application/x-mpegURL" : "video/mp4")
                        .setMetadata(info)
                        .build())
                .setAutoplay(true)
                .setCurrentTime(source.position())
                .build());
        source.onCasting();
        toast("يتم العرض على التلفزيون");
    }

    void showDialog() {
        if (cast == null) {
            toast("البث غير مدعوم على هذا الجهاز");
            return;
        }
        if (connected()) {
            new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("البث إلى التلفزيون")
                    .setPositiveButton("إيقاف البث",
                            (d, w) -> cast.getSessionManager().endCurrentSession(true))
                    .setNegativeButton("إغلاق", null)
                    .show();
            return;
        }
        router.addCallback(selector, scan, MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN);
        toast("جارٍ البحث عن أجهزة...");
        handler.postDelayed(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            List<MediaRouter.RouteInfo> found = new ArrayList<>();
            List<String> names = new ArrayList<>();
            for (MediaRouter.RouteInfo route : router.getRoutes()) {
                if (!route.isDefault() && route.matchesSelector(selector)) {
                    found.add(route);
                    names.add(route.getName());
                }
            }
            router.removeCallback(scan);
            if (found.isEmpty()) {
                toast("لم يُعثر على جهاز. تأكد أن الهاتف والتلفزيون على نفس الشبكة");
                return;
            }
            new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("اختر الجهاز")
                    .setItems(names.toArray(new String[0]), (d, i) -> router.selectRoute(found.get(i)))
                    .show();
        }, 3000);
    }

    void release() {
        handler.removeCallbacksAndMessages(null);
        if (cast == null) return;
        router.removeCallback(scan);
        cast.getSessionManager().removeSessionManagerListener(listener, CastSession.class);
    }

    private void toast(String text) {
        Toast.makeText(activity, text, Toast.LENGTH_SHORT).show();
    }
}
