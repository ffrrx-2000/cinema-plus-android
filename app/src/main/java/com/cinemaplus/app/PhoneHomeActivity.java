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
    private LinearLayout page, resumeBox, topBox;
    private Catalog catalog;
    private Carousel carousel;
    private int resumeRequest;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Ui.BACK);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BACK);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        FrameLayout body = new FrameLayout(this);

        ScrollView scroll = new ScrollView(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(0, 0, 0, dp(20));
        scroll.addView(page);
        body.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        // رأس شفاف يتلاشى فوق الصورة: الاسم يساراً والبحث يميناً
        LinearLayout header = new LinearLayout(this);
        header.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(8), dp(12), dp(28));
        header.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xF00B0B0F, 0x990B0B0F, 0x000B0B0F}));
        header.addView(Ui.bold(this, "CINEMA+", 24, Ui.RED), new LinearLayout.LayoutParams(0, -2, 1));
        ImageView search = new ImageView(this);
        search.setImageResource(android.R.drawable.ic_menu_search);
        search.setColorFilter(Color.WHITE);
        search.setContentDescription("بحث");
        search.setPadding(dp(8), dp(8), dp(8), dp(8));
        search.setOnClickListener(v -> startActivity(new Intent(this, BrowseActivity.class)));
        header.addView(search, new LinearLayout.LayoutParams(dp(44), dp(44)));
        body.addView(header, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(Ui.nav(this, Ui.HOME, false));
        Ui.insets(root, header);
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
        page.setPadding(0, dp(120), 0, dp(20));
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
        if (!Ui.online(this)) {
            startActivity(new Intent(this, DownloadsActivity.class).putExtra("offline", true));
            finish();
        }
    }

    private void show(Catalog loaded) {
        if (isDestroyed()) return;
        catalog = loaded;
        page.removeAllViews();
        page.setPadding(0, 0, 0, dp(20));
        List<Catalog.Item> newest = catalog.newest();
        List<Catalog.Item> playable = catalog.playable();
        carousel = null;
        if (!playable.isEmpty()) {
            carousel = new Carousel(this, playable.subList(0, Math.min(8, playable.size())),
                    item -> BrowseActivity.open(this, item));
            page.addView(carousel, new LinearLayout.LayoutParams(-1, carousel.height()));
        }
        resumeBox = box();
        topBox = box();
        String newestName = "أضيف حديثاً";
        for (Map.Entry<String, List<Catalog.Item>> entry : catalog.sections.entrySet()) {
            if (entry.getValue() == newest) newestName = entry.getKey();
        }
        row(page, newestName, newest);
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

    private LinearLayout line(LinearLayout parent, String heading) {
        return line(parent, heading, false);
    }

    private LinearLayout line(LinearLayout parent, String heading, boolean all) {
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(16), dp(14), dp(16), dp(4));
        head.addView(Ui.bold(this, heading, 17, Color.WHITE), new LinearLayout.LayoutParams(0, -2, 1));
        if (all) {
            TextView view = Ui.text(this, "عرض الكل ‹", 13, Ui.RED);
            view.setPadding(dp(10), dp(8), 0, dp(8));
            view.setOnClickListener(v -> startActivity(
                    new Intent(this, BrowseActivity.class).putExtra("section", heading)));
            head.addView(view);
        }
        parent.addView(head);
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
        LinearLayout line = line(parent, heading, true);
        for (int i = 0; i < Math.min(20, items.size()); i++) {
            Catalog.Item item = items.get(i);
            FrameLayout card = poster(item.poster, v -> BrowseActivity.open(this, item));
            if (item.soon) card.addView(BrowseActivity.soonBadge(this));
            add(line, card);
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
            add(line, poster(item.poster, v -> BrowseActivity.open(this, item)));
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
        int request = ++resumeRequest;
        doc.get().addOnSuccessListener(saved -> {
            if (isDestroyed() || target != resumeBox || request != resumeRequest) return;
            ProgressSync.pull(this, saved);
            target.removeAllViews();
            Object history = saved.get("watchHistory");
            if (!(history instanceof Map)) return;
            List<Map.Entry<?, ?>> list = new ArrayList<>(((Map<?, ?>) history).entrySet());
            Collections.sort(list, (a, b) -> Long.compare(time(b.getValue()), time(a.getValue())));
            LinearLayout line = null;
            Set<String> seen = new HashSet<>();
            for (Map.Entry<?, ?> entry : list) {
                if (!(entry.getValue() instanceof Map)) continue;
                Map<?, ?> movie = (Map<?, ?>) entry.getValue();
                String id = String.valueOf(entry.getKey());
                String mux = movie.get("mux") == null ? "" : movie.get("mux").toString();
                if (mux.isEmpty() || movie.get("poster") == null) continue;
                String url = mux.startsWith("http") ? mux : "https://stream.mux.com/"
                        + (mux.contains(".m3u8") ? mux : mux + ".m3u8");
                int percent = getSharedPreferences("resume", MODE_PRIVATE).getInt(url + "#percent", 0);
                if (percent >= 100 || !seen.add(mux)) continue;
                if (line == null) line = line(target, "متابعة المشاهدة");
                long seconds = getSharedPreferences("resume", MODE_PRIVATE).getLong(url, 0) / 1000;
                resumeCard(line, id, mux, String.valueOf(movie.get("title")),
                        movie.get("poster").toString(), seconds, percent);
                if (line.getChildCount() >= 20) break;
            }
        });
    }

    private void resumeCard(LinearLayout line, String id, String mux, String name,
                            String fallback, long seconds, int percent) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        FrameLayout frame = poster(fallback, v -> startActivity(
                new Intent(this, MovieDetailsActivity.class).putExtra("tmdb", id).putExtra("mux", mux)));
        ImageView image = (ImageView) frame.getChildAt(0);
        TextView play = Ui.text(this, "▶", 18, Color.WHITE);
        play.setGravity(Gravity.CENTER);
        play.setBackground(Ui.round(this, 0x99000000, 24));
        frame.addView(play, new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.CENTER));
        View bar = new View(this);
        bar.setBackgroundColor(Ui.RED);
        frame.addView(bar, new FrameLayout.LayoutParams(dp(220) * percent / 100, dp(4),
                Gravity.BOTTOM | Gravity.LEFT));
        card.addView(frame, new LinearLayout.LayoutParams(dp(220), dp(124)));

        TextView title = Ui.bold(this, name, 13, Color.WHITE);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(title, new LinearLayout.LayoutParams(dp(220), -2));
        String reached = seconds <= 0 ? "لم تبدأ بعد" : "وصلت إلى " + (seconds >= 3600
                ? String.format(Locale.US, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
                : String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60)) + " • " + percent + "%";
        card.addView(Ui.text(this, reached, 11, Color.GRAY));

        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.setMargins(dp(5), 0, dp(5), 0);
        line.addView(card, p);

        // صورة عريضة للبطاقة المستطيلة
        new Thread(() -> {
            try {
                String path = new JSONObject(Catalog.fetch("https://api.themoviedb.org/3/movie/" + id
                        + "?api_key=" + Catalog.KEY)).optString("backdrop_path");
                if (path.startsWith("/")) {
                    runOnUiThread(() -> PosterCache.load(this, "https://image.tmdb.org/t/p/w500" + path, image));
                }
            } catch (Exception ignored) {
            }
        }).start();
    }

    private static long time(Object movie) {
        Object at = movie instanceof Map ? ((Map<?, ?>) movie).get("at") : null;
        return at instanceof Number ? ((Number) at).longValue() : 0;
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (carousel != null) {
            carousel.start();
            continueWatching();
        }
    }

    @Override
    protected void onPause() {
        if (carousel != null) carousel.stop();
        super.onPause();
    }

    private int dp(int value) {
        return Ui.dp(this, value);
    }
}
