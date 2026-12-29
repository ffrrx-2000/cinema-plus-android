package com.cinemaplus.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.media3.common.Format;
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
import java.util.Map;
import java.util.TreeMap;

// يفحص رابط HLS ويعرض الدقات المتوفرة للتنزيل
final class QualityPicker {

    interface Listener {
        // قائمة فارغة = الملف له دقة واحدة، فيُنزّل كما هو
        void onPicked(List<StreamKey> keys);
    }

    private QualityPicker() {}

    interface Choice {
        void pick(int index);
    }

    // قائمة داكنة مع علامة على الخيار الحالي
    static void choose(Activity a, String title, List<String> labels, int selected, Choice choice) {
        LinearLayout box = box(a, title);
        Dialog dialog = sheet(a, box);
        for (int i = 0; i < labels.size(); i++) {
            int index = i;
            boolean on = i == selected;
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(a, 18), dp(a, 11), dp(a, 18), dp(a, 11));
            row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55E50914),
                    round(on ? 0xFF3A1418 : 0xFF222228, dp(a, 14)), null));
            TextView name = label(a, labels.get(i), 16, Color.WHITE);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            name.setGravity(Gravity.RIGHT);
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(label(a, on ? "●" : "○", 18, on ? 0xFFE50914 : Color.GRAY));
            row.setOnClickListener(v -> {
                dialog.dismiss();
                choice.pick(index);
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            p.topMargin = dp(a, 8);
            box.addView(row, p);
        }
        dialog.show();
        dialog.getWindow().setLayout(Math.min(dp(a, 420),
                a.getResources().getDisplayMetrics().widthPixels), -2);
    }

    static int lastHeight;

    private static HlsPlaylist fetch(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        try (InputStream in = c.getInputStream()) {
            return new HlsPlaylistParser().parse(Uri.parse(c.getURL().toString()), in);
        } finally {
            c.disconnect();
        }
    }

    // أقرب دقة لا تتجاوز المطلوبة، وإلا فالأقل
    static List<StreamKey> resolve(String url, int wanted) throws IOException {
        if (!url.toLowerCase().contains(".m3u8")) return Collections.emptyList();
        HlsPlaylist result = fetch(url);
        if (!(result instanceof HlsMultivariantPlaylist)) return Collections.emptyList();
        HlsMultivariantPlaylist playlist = (HlsMultivariantPlaylist) result;
        int limit = wanted <= 0 ? Integer.MAX_VALUE : wanted;
        int best = -1, bestHeight = 0;
        boolean bestFits = false;
        for (int i = 0; i < playlist.variants.size(); i++) {
            int raw = playlist.variants.get(i).format.height;
            if (raw <= 0) continue;
            String name = qualityName(raw);
            int height = Integer.parseInt(name.substring(0, name.length() - 1));
            boolean fits = height <= limit;
            if (best < 0 || (fits && (!bestFits || height > bestHeight))
                    || (!fits && !bestFits && height < bestHeight)) {
                best = i;
                bestHeight = height;
                bestFits = fits;
            }
        }
        return best < 0 ? Collections.emptyList() : keysFor(playlist, best);
    }

    private static List<StreamKey> keysFor(HlsMultivariantPlaylist playlist, int index) {
        List<StreamKey> keys = new ArrayList<>();
        keys.add(new StreamKey(HlsMultivariantPlaylist.GROUP_INDEX_VARIANT, index));
        // نُبقي كل مسارات الصوت والترجمة
        for (int i = 0; i < playlist.audios.size(); i++) {
            keys.add(new StreamKey(HlsMultivariantPlaylist.GROUP_INDEX_AUDIO, i));
        }
        for (int i = 0; i < playlist.subtitles.size(); i++) {
            keys.add(new StreamKey(HlsMultivariantPlaylist.GROUP_INDEX_SUBTITLE, i));
        }
        return keys;
    }

    static String qualityName(int height) {
        if (height <= 360) return "360p";
        if (height <= 480) return "480p";
        if (height <= 720) return "720p";
        if (height <= 1080) return "1080p";
        if (height <= 1440) return "1440p";
        return "2160p";
    }

    private static int dp(Activity a, int value) {
        return Math.round(value * a.getResources().getDisplayMetrics().density);
    }

    private static GradientDrawable round(int color, float radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(radius);
        return shape;
    }

    private static TextView label(Activity a, String value, int size, int color) {
        TextView view = new TextView(a);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    // ورقة سفلية داكنة بحواف دائرية
    private static Dialog sheet(Activity a, View content) {
        Dialog dialog = new Dialog(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        GradientDrawable back = round(0xFF141418, 0);
        float r = dp(a, 24);
        back.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        content.setBackground(back);
        content.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        ScrollView scroll = new ScrollView(a);
        scroll.addView(content);
        dialog.setContentView(scroll);
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.BOTTOM);
        window.setLayout(-1, -2);
        return dialog;
    }

    private static LinearLayout box(Activity a, String title) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(a, 20), dp(a, 20), dp(a, 20), dp(a, 24));
        TextView heading = label(a, title, 19, Color.WHITE);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(heading);
        return box;
    }

    private static void message(Activity a, String text) {
        LinearLayout box = box(a, "تنزيل الفيلم");
        TextView body = label(a, text, 15, Color.LTGRAY);
        body.setPadding(0, dp(a, 12), 0, 0);
        box.addView(body);
        sheet(a, box).show();
    }

    static void show(Activity activity, String url, Listener listener) {
        if (!url.toLowerCase().contains(".m3u8")) {
            listener.onPicked(Collections.emptyList());
            return;
        }

        boolean[] cancelled = {false};
        LinearLayout waiting = box(activity, "جارٍ فحص الدقات المتوفرة");
        ProgressBar spinner = new ProgressBar(activity);
        spinner.setIndeterminateTintList(ColorStateList.valueOf(0xFFE50914));
        LinearLayout.LayoutParams center = new LinearLayout.LayoutParams(dp(activity, 44), dp(activity, 44));
        center.gravity = Gravity.CENTER_HORIZONTAL;
        center.topMargin = dp(activity, 20);
        waiting.addView(spinner, center);
        Dialog loading = sheet(activity, waiting);
        loading.setOnCancelListener(d -> cancelled[0] = true);
        loading.show();

        new Thread(() -> {
            HlsPlaylist playlist = null;
            try {
                playlist = fetch(url);
            } catch (IOException ignored) {
            }

            HlsPlaylist result = playlist;
            activity.runOnUiThread(() -> {
                if (cancelled[0] || activity.isFinishing() || activity.isDestroyed()) return;
                loading.dismiss();

                if (result == null) {
                    message(activity, "تعذّر فحص الرابط، تأكد من الاتصال وحاول مجدداً");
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
        // لكل اسم دقة نحتفظ بأعلى معدل بت، مرتبة من الأعلى
        TreeMap<Integer, Integer> best = new TreeMap<>(Collections.reverseOrder());
        for (int i = 0; i < playlist.variants.size(); i++) {
            Format format = playlist.variants.get(i).format;
            if (format.height <= 0) continue;
            String name = qualityName(format.height);
            int key = Integer.parseInt(name.substring(0, name.length() - 1));
            Integer old = best.get(key);
            if (old == null || format.bitrate > playlist.variants.get(old).format.bitrate) {
                best.put(key, i);
            }
        }

        if (best.isEmpty()) {
            listener.onPicked(Collections.emptyList());
            return;
        }

        int preferred = activity.getSharedPreferences("settings", Activity.MODE_PRIVATE)
                .getInt("download_quality", 0);
        if (preferred > 0) {
            // أقرب دقة لا تتجاوز المختارة، وإلا فالأقل
            Integer height = null;
            for (Integer key : best.keySet()) {
                height = key;
                if (key <= preferred) break;
            }
            lastHeight = height;
            listener.onPicked(keysFor(playlist, best.get(height)));
            return;
        }

        LinearLayout box = box(activity, "اختر دقة التنزيل");
        Dialog dialog = sheet(activity, box);

        for (Map.Entry<Integer, Integer> entry : best.entrySet()) {
            int height = entry.getKey();
            int index = entry.getValue();

            LinearLayout row = new LinearLayout(activity);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(activity, 18), dp(activity, 16), dp(activity, 18), dp(activity, 16));
            row.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55E50914),
                    round(0xFF222228, dp(activity, 14)), null));
            row.setFocusable(true);

            TextView name = label(activity, height + "p", 17, Color.WHITE);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            name.setGravity(Gravity.RIGHT);
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));

            String kind = height > 1080 ? "فائقة" : height == 1080 ? "Full HD"
                    : height == 720 ? "HD" : "موفّرة للبيانات";
            TextView badge = label(activity, kind, 12, Color.WHITE);
            badge.setPadding(dp(activity, 10), dp(activity, 4), dp(activity, 10), dp(activity, 4));
            badge.setBackground(round(height >= 720 ? 0xFFE50914 : 0xFF44444C, dp(activity, 20)));
            row.addView(badge);

            row.setOnClickListener(v -> {
                dialog.dismiss();
                lastHeight = height;
                List<StreamKey> keys = keysFor(playlist, index);
                listener.onPicked(keys);
            });

            LinearLayout.LayoutParams space = new LinearLayout.LayoutParams(-1, -2);
            space.topMargin = dp(activity, 10);
            box.addView(row, space);
        }

        dialog.show();
    }
}
