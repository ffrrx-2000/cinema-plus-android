package com.cinemaplus.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import com.google.firebase.firestore.DocumentReference;

import org.json.JSONObject;

import java.util.*;

// الصفحة الرئيسية للهاتف
public class PhoneHomeActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout page, resumeBox;
    private Catalog catalog;
    private Runnable slide;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Ui.BACK);
        getWindow().setNavigationBarColor(Ui.BACK);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BACK);
        root.setFitsSystemWindows(true);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        TextView brand = Ui.bold(this, "CINEMA+", 24, Ui.RED);
        brand.setPadding(dp(16), dp(10), dp(16), dp(10));
        root.addView(brand);

        ScrollView scroll = new ScrollView(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(0, 0, 0, dp(20));
        scroll.addView(page);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(Ui.nav(this, Ui.HOME, false));
        setContentView(root);

        NewMoviesJob.schedule(this);
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 7);
        }
        load();
    }

    private void load() {
        page.removeAllViews();
        ProgressBar spinner = new ProgressBar(this);
        page.addView(spinner);
        new Thread(() -> {
            try {
                Catalog loaded = Catalog.load();
                runOnUiThread(() -> show(loaded));
                List<Catalog.Item> top = loaded.top();
                runOnUiThread(() -> showTop(top));
            } catch (Exception e) {
                runOnUiThread(this::failed);
            }
        }).start();
    }

    private void failed() {
        if (isDestroyed()) return;
        page.removeAllViews();
        TextView retry = Ui.text(this, "لا يوجد اتصال. اضغط للمحاولة مرة أخرى", 16, Color.WHITE);
        retry.setGravity(Gravity.CENTER);
        retry.setPadding(dp(16), dp(60), dp(16), dp(20));
        retry.setOnClickListener(v -> load());
        page.addView(retry);
        if (OfflineDownloadStore.getMovies(this).length() > 0) {
            startActivity(new Intent(this, DownloadsActivity.class));
        }
    }

    private LinearLayout topBox;

    private void show(Catalog loaded) {
        if (isDestroyed()) return;
        catalog = loaded;
        page.removeAllViews();
        slider();
        resumeBox = box();
        topBox = box();
        List<Catalog.Item> newest = catalog.newest();
        row(page, "أضيف حديثاً", newest);
        for (Map.Entry<String, List<Catalog.Item>> entry : catalog.sections.entrySet()) {
            if (entry.getValue() != newest) row(page, entry.getKey(), entry.getValue());
        }
        continueWatching();
    }

    private LinearLayout box() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        page.addView(box);
        return box;
    }

    // سلايدر يتبدل كل 3 ثوانٍ
    private void slider() {
        List<Catalog.Item> list = catalog.newest();
        List<Catalog.Item> items = list.subList(0, Math.min(8, list.size()));
        FrameLayout frame = new FrameLayout(this);
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        frame.addView(image, new FrameLayout.LayoutParams(-1, -1));
        View shade = new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{Ui.BACK, 0x00000000, 0x00000000}));
        frame.addView(shade, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView title = Ui.bold(this, "", 24, Color.WHITE);
        title.setGravity(Gravity.CENTER);
        title.setMaxLines(2);
        TextView meta = Ui.text(this, "", 13, Color.LTGRAY);
        TextView watch = Ui.bold(this, "▶  شاهد الآن", 14, Color.WHITE);
        watch.setPadding(dp(28), dp(10), dp(28), dp(10));
        watch.setBackground(Ui.round(this, Ui.RED, 22));
        info.addView(title);
        info.addView(meta);
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-2, -2);
        gap.topMargin = dp(8);
        info.addView(watch, gap);
        frame.addView(info, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        page.addView(frame, new LinearLayout.LayoutParams(-1, dp(430)));

        Map<String, String[]> cache = new HashMap<>();
        Catalog.Item[] current = {null};
        int[] next = {0};
        slide = new Runnable() {
            @Override
            public void run() {
                Catalog.Item item = items.get(next[0]++ % items.size());
                current[0] = item;
                image.setAlpha(0.3f);
                image.animate().alpha(1f).setDuration(400);
                image.setImageDrawable(null);
                PosterCache.load(PhoneHomeActivity.this, item.poster.replace("/original/", "/w780/"), image);
                title.setText(item.title);
                meta.setText(item.series ? "مسلسل" : "فيلم");
                String key = item.series + item.id;
                if (cache.containsKey(key)) {
                    title.setText(cache.get(key)[0]);
                    meta.setText(cache.get(key)[1]);
                } else {
                    new Thread(() -> {
                        try {
                            JSONObject data = new JSONObject(Catalog.fetch("https://api.themoviedb.org/3/"
                                    + (item.series ? "tv/" : "movie/") + item.id
                                    + "?language=ar&api_key=" + Catalog.KEY));
                            String date = data.optString(item.series ? "first_air_date" : "release_date");
                            String[] found = {
                                    data.optString(item.series ? "name" : "title", item.title),
                                    (item.series ? "مسلسل" : "فيلم")
                                            + (date.length() >= 4 ? " • " + date.substring(0, 4) : "")
                                            + String.format(Locale.US, " • ★ %.1f", data.optDouble("vote_average", 0))
                            };
                            runOnUiThread(() -> {
                                cache.put(key, found);
                                if (current[0] != item) return;
                                title.setText(found[0]);
                                meta.setText(found[1]);
                            });
                        } catch (Exception ignored) {
                        }
                    }).start();
                }
                handler.postDelayed(this, 3000);
            }
        };
        frame.setOnClickListener(v -> open(current[0]));
        watch.setOnClickListener(v -> open(current[0]));
        handler.removeCallbacksAndMessages(null);
        slide.run();
    }

    private LinearLayout line(LinearLayout parent, String heading) {
        TextView title = Ui.bold(this, heading, 17, Color.WHITE);
        title.setPadding(dp(16), dp(18), dp(16), dp(8));
        parent.addView(title);
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout line = new LinearLayout(this);
        line.setPadding(dp(12), 0, dp(12), 0);
        scroll.addView(line);
        parent.addView(scroll);
        return line;
    }

    private FrameLayout poster(String address, View.OnClickListener click) {
        FrameLayout box = new FrameLayout(this);
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setBackground(Ui.round(this, Ui.CARD, 12));
        image.setClipToOutline(true);
        PosterCache.load(this, address.replace("/original/", "/w342/"), image);
        box.addView(image, new FrameLayout.LayoutParams(-1, -1));
        box.setOnClickListener(click);
        return box;
    }

    private void add(LinearLayout line, View card) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(112), dp(166));
        p.setMargins(dp(4), 0, dp(4), 0);
        line.addView(card, p);
    }

    private void row(LinearLayout parent, String heading, List<Catalog.Item> items) {
        LinearLayout line = line(parent, heading);
        for (int i = 0; i < Math.min(20, items.size()); i++) {
            Catalog.Item item = items.get(i);
            add(line, poster(item.poster, v -> open(item)));
        }
    }

    // أفضل 10 بأرقام كبيرة
    private void showTop(List<Catalog.Item> top) {
        if (isDestroyed() || topBox == null || top.isEmpty()) return;
        topBox.removeAllViews();
        LinearLayout line = line(topBox, "أفضل " + top.size() + " هذا الأسبوع");
        for (int i = 0; i < top.size(); i++) {
            Catalog.Item item = top.get(i);
            TextView number = Ui.bold(this, String.valueOf(i + 1), 68, Ui.RED);
            number.setIncludeFontPadding(false);
            line.addView(number, new LinearLayout.LayoutParams(-2, -2));
            ((LinearLayout.LayoutParams) number.getLayoutParams()).gravity = Gravity.BOTTOM;
            add(line, poster(item.poster, v -> open(item)));
        }
    }

    // متابعة المشاهدة من الحساب
    private void continueWatching() {
        DocumentReference doc = ProgressSync.doc();
        if (resumeBox == null) return;
        if (doc == null) {
            resumeBox.removeAllViews();
            return;
        }
        LinearLayout target = resumeBox;
        doc.get().addOnSuccessListener(saved -> {
            if (isDestroyed() || target != resumeBox) return;
            ProgressSync.pull(this, saved);
            target.removeAllViews();
            Object history = saved.get("watchHistory");
            if (!(history instanceof Map)) return;
            List<Map.Entry<?, ?>> list = new ArrayList<>(((Map<?, ?>) history).entrySet());
            Collections.sort(list, (a, b) -> Long.compare(time(b.getValue()), time(a.getValue())));
            LinearLayout line = null;
            for (Map.Entry<?, ?> entry : list) {
                if (!(entry.getValue() instanceof Map)) continue;
                Map<?, ?> movie = (Map<?, ?>) entry.getValue();
                String id = String.valueOf(entry.getKey());
                String mux = movie.get("mux") == null ? "" : movie.get("mux").toString();
                if (mux.isEmpty() || movie.get("poster") == null) continue;
                String url = mux.startsWith("http") ? mux : "https://stream.mux.com/"
                        + (mux.contains(".m3u8") ? mux : mux + ".m3u8");
                int percent = getSharedPreferences("resume", MODE_PRIVATE).getInt(url + "#percent", 0);
                if (percent >= 100) continue;
                if (line == null) line = line(target, "متابعة المشاهدة");
                FrameLayout card = poster(movie.get("poster").toString(), v -> startActivity(
                        new Intent(this, MovieDetailsActivity.class).putExtra("tmdb", id).putExtra("mux", mux)));
                if (percent > 0) {
                    View bar = new View(this);
                    bar.setBackgroundColor(Ui.RED);
                    card.addView(bar, new FrameLayout.LayoutParams(dp(112) * percent / 100, dp(4),
                            Gravity.BOTTOM | Gravity.LEFT));
                }
                add(line, card);
                if (line.getChildCount() >= 20) break;
            }
        });
    }

    private static long time(Object movie) {
        Object at = movie instanceof Map ? ((Map<?, ?>) movie).get("at") : null;
        return at instanceof Number ? ((Number) at).longValue() : 0;
    }

    private void open(Catalog.Item item) {
        if (item == null) return;
        if (item.series) {
            startActivity(new Intent(this, MainActivity.class).putExtra("web", "series/" + item.id + ".html"));
        } else {
            startActivity(new Intent(this, MovieDetailsActivity.class)
                    .putExtra("tmdb", item.id).putExtra("mux", item.mux));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (slide != null) {
            handler.removeCallbacksAndMessages(null);
            handler.postDelayed(slide, 3000);
            continueWatching();
        }
    }

    @Override
    protected void onPause() {
        handler.removeCallbacksAndMessages(null);
        super.onPause();
    }

    private int dp(int value) {
        return Ui.dp(this, value);
    }
}
