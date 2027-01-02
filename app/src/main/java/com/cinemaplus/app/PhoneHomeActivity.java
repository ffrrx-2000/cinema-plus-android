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
import com.google.firebase.firestore.FirebaseFirestore;

import org.json.JSONObject;

import java.util.*;

// الصفحة الرئيسية للهاتف
public class PhoneHomeActivity extends Activity {
    private LinearLayout page, resumeBox, topBox;
    private Catalog catalog;
    private Carousel carousel;
    private View splash;
    private TextView dot;
    private long checkedAt = System.currentTimeMillis();
    private LinearLayout cashBox, revenueBox;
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
        FrameLayout bell = new FrameLayout(this);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(new Icons(Icons.BELL, Color.WHITE));
        bell.addView(icon, new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
        dot = Ui.bold(this, "", 9, Color.WHITE);
        dot.setGravity(Gravity.CENTER);
        dot.setBackground(Ui.round(this, Ui.RED, 9));
        dot.setVisibility(View.GONE);
        bell.addView(dot, new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.TOP | Gravity.RIGHT));
        bell.setContentDescription("الإشعارات");
        bell.setOnClickListener(v -> openNotifications());
        header.addView(bell, new LinearLayout.LayoutParams(dp(44), dp(44)));
        body.addView(header, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(Ui.nav(this, Ui.HOME, false));
        Ui.insets(root, header);
        FrameLayout screen = new FrameLayout(this);
        screen.addView(root, new FrameLayout.LayoutParams(-1, -1));
        splash = Ui.splash(this);
        if (splash != null) screen.addView(splash, new FrameLayout.LayoutParams(-1, -1));
        setContentView(screen);
        UpdateHelper.check(this);

        NewMoviesJob.schedule(this);
        RequestsJob.schedule(this);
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
                loaded.arrange(getApplicationContext());
                List<Catalog.Item> top = loaded.top();
                runOnUiThread(() -> {
                    show(loaded, top);
                    showTop(top);
                });
                addCash(loaded, null, "أعلى الإيرادات في تاريخ السينما", loaded.boxOffice());
                addCash(loaded, null, "سلسلة أفلام مارفل", loaded.marvel());
                tmdbRows(loaded);
            } catch (Exception e) {
                runOnUiThread(this::failed);
            }
        }).start();
    }

    private void failed() {
        if (isDestroyed()) return;
        hideSplash();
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

    private final Set<String> fresh = new HashSet<>();
    private boolean newMessage;

    // ما أضيف منذ آخر مرة فتح فيها المستخدم الإشعارات
    private void freshFilms() {
        android.content.SharedPreferences saved = getSharedPreferences("fresh", MODE_PRIVATE);
        Set<String> seen = saved.getStringSet("seen", null);
        fresh.clear();
        Set<String> all = new HashSet<>();
        List<Catalog.Item> everything = new ArrayList<>(catalog.all);
        for (List<Catalog.Item> list : catalog.sections.values()) everything.addAll(list);
        for (Catalog.Item item : everything) {
            if (item.soon) continue;
            String key = item.series + item.id;
            all.add(key);
            if (seen != null && !seen.contains(key)) fresh.add(key);
        }
        if (seen == null) saved.edit().putStringSet("seen", all).apply();
        showDot();
    }

    private void openNotifications() {
        android.content.SharedPreferences saved = getSharedPreferences("fresh", MODE_PRIVATE);
        Set<String> seen = new HashSet<>(saved.getStringSet("seen", new HashSet<>()));
        seen.addAll(fresh);
        android.content.SharedPreferences.Editor edit = saved.edit().putStringSet("seen", seen);
        if (!fresh.isEmpty()) edit.putStringSet("last", new HashSet<>(fresh));
        edit.apply();
        fresh.clear();
        newMessage = false;
        showDot();
        startActivity(new Intent(this, NotificationsActivity.class));
    }

    private void showDot() {
        if (dot == null) return;
        dot.setText(fresh.isEmpty() ? "" : fresh.size() > 9 ? "9+" : String.valueOf(fresh.size()));
        dot.setVisibility(newMessage || !fresh.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void hideSplash() {
        if (splash != null) splash.setVisibility(View.GONE);
        splash = null;
    }

    private void show(Catalog loaded, List<Catalog.Item> top) {
        if (isDestroyed()) return;
        hideSplash();
        catalog = loaded;
        freshFilms();
        page.removeAllViews();
        page.setPadding(0, 0, 0, dp(20));
        List<Catalog.Item> newest = catalog.newest();
        List<Catalog.Item> playable = catalog.playable();
        carousel = null;
        // السلايدر من أفضل 10، وأحدث الإضافات تبقى في قسمها
        // المتوفر من أفضل 10 أولاً، ثم أحدث الإضافات حتى يكتمل العدد
        List<Catalog.Item> featured = new ArrayList<>();
        for (Catalog.Item item : top) if (!item.soon) featured.add(item);
        for (Catalog.Item item : playable) {
            if (featured.size() >= 8) break;
            if (!featured.contains(item)) featured.add(item);
        }
        if (!featured.isEmpty()) {
            carousel = new Carousel(this, featured.subList(0, Math.min(10, featured.size())),
                    item -> BrowseActivity.open(this, item));
            page.addView(carousel, new LinearLayout.LayoutParams(-1, carousel.height()));
        }
        resumeBox = box();
        // الأعمال الجديدة مرتبة حسب تاريخ الإصدار
        String latestTitle = "الأعمال الجديدة";
        catalog.replace(latestTitle, catalog.latest);
        row(page, latestTitle, catalog.latest);
        topBox = box();
        cashBox = null;
        revenueBox = null;
        // أقسام موقعك، مع التعديلات المطلوبة
        boolean turkishShown = false;
        for (Map.Entry<String, List<Catalog.Item>> entry
                : new ArrayList<>(catalog.sections.entrySet())) {
            String name = entry.getKey();
            if (name.equals(latestTitle) || entry.getValue() == newest
                    || name.contains("2025") || name.contains("مميز") || name.contains("الأكثر مشاهدة")
                    || name.contains("ترك") && name.contains("مسلسل")
                    || name.startsWith("أعلى الإيرادات") || name.startsWith("سلسلة")) continue;
            if (name.toUpperCase(Locale.ROOT).contains("4K")) {
                wideRow(name, entry.getValue());
            } else if (name.contains("مختار")) {
                List<Catalog.Item> picks = catalog.daily();
                catalog.sections.put("مقترحات يومية", picks);
                row(page, "مقترحات يومية", picks);
            } else if (name.toLowerCase(Locale.ROOT).contains("imdb")) {
                // كل أفلام القائمة، وغير المتوفر "قريباً"
                row(page, name, catalog.everything(name), name, true);
                cashBox = box();
            } else if (name.contains("مسلسل")) {
                // التركية تنتقل إلى قسمها
                List<Catalog.Item> others = new ArrayList<>(entry.getValue());
                others.removeAll(catalog.turkish);
                catalog.replace(name, others);
                if (!others.isEmpty()) row(page, name, others);
                if (!turkishShown) {
                    turkishRow();
                    turkishShown = true;
                }
                // أعلى الإيرادات أسفل قسم المسلسلات
                if (revenueBox == null) revenueBox = box();
            } else {
                row(page, name, entry.getValue());
            }
        }
        if (!turkishShown) turkishRow();
        if (cashBox == null) cashBox = box();
        if (revenueBox == null) revenueBox = box();
        continueWatching();
    }

    // الأكثر شعبية من TMDB، مما هو متوفر عندك
    private void tmdbRows(Catalog loaded) {
        addRow(loaded, "أفضل أفلام 2026", loaded.ranked(
                "discover/movie?sort_by=popularity.desc&primary_release_year=2026", false, 20));
    }

    private void addRow(Catalog loaded, String heading, List<Catalog.Item> items) {
        if (items.size() < 4) return;
        runOnUiThread(() -> {
            if (isDestroyed() || catalog != loaded) return;
            // يُحفظ القسم ليفتحه زر "عرض الكل"
            loaded.sections.put(heading, items);
            row(page, heading, items);
        });
    }

    // قسم 4K: بطاقات عريضة بشارة علوية
    private void wideRow(String heading, List<Catalog.Item> items) {
        LinearLayout line = line(page, heading, true);
        ((LinearLayout) line.getParent().getParent()).setBackground(Cards.soft(this));
        for (int i = 0; i < Math.min(20, items.size()); i++) wideCard(line, items.get(i));
    }

    private void wideCard(LinearLayout line, Catalog.Item item) {
        FrameLayout card = new FrameLayout(this);
        card.setBackground(Ui.round(this, Ui.CARD, 16));
        card.setClipToOutline(true);
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        card.addView(image, new FrameLayout.LayoutParams(-1, -1));
        View shade = new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xE6000000, 0x00000000, 0x00000000}));
        card.addView(shade, new FrameLayout.LayoutParams(-1, -1));

        TextView badge = Ui.bold(this, "4K UHD", 10, 0xFF111111);
        badge.setPadding(dp(8), dp(2), dp(8), dp(2));
        badge.setBackground(Ui.round(this, Color.WHITE, 6));
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.LEFT);
        bp.setMargins(dp(10), dp(10), dp(10), 0);
        card.addView(badge, bp);
        if (item.soon) card.addView(BrowseActivity.soonBadge(this));

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setPadding(dp(10), 0, dp(10), dp(8));
        TextView name = Ui.bold(this, item.title, 13, Color.WHITE);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setGravity(Gravity.RIGHT);
        TextView year = Ui.text(this, item.year, 11, Color.LTGRAY);
        year.setGravity(Gravity.RIGHT);
        text.addView(name, new LinearLayout.LayoutParams(-1, -2));
        text.addView(year, new LinearLayout.LayoutParams(-1, -2));
        card.addView(text, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        Cards.info(this, item.id, item.series, name, year);

        card.setContentDescription(item.title);
        card.setOnClickListener(v -> BrowseActivity.open(this, item));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(236), dp(134));
        p.setMargins(dp(5), 0, dp(5), 0);
        line.addView(card, p);

        // الصورة العريضة من TMDB، وإلا الملصق
        new Thread(() -> {
            String found = item.poster;
            try {
                String path = new JSONObject(Catalog.fetch("https://api.themoviedb.org/3/"
                        + (item.series ? "tv/" : "movie/") + item.id + "?api_key=" + Catalog.KEY))
                        .optString("backdrop_path");
                if (path.startsWith("/")) found = "https://image.tmdb.org/t/p/w780" + path;
            } catch (Exception ignored) {
            }
            String address = found;
            runOnUiThread(() -> {
                if (!isDestroyed()) PosterCache.load(this, address, image);
            });
        }).start();
    }

    private void turkishRow() {
        if (catalog.turkish.isEmpty()) return;
        catalog.replace("مسلسلات تركية", catalog.turkish);
        row(page, "مسلسلات تركية", catalog.turkish);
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

    private LinearLayout section(LinearLayout parent, String heading, boolean all) {
        LinearLayout section = new LinearLayout(this);
        section.setOrientation(LinearLayout.VERTICAL);
        section.setPadding(0, 0, 0, dp(10));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-1, -2);
        sp.setMargins(dp(8), dp(12), dp(8), 0);
        parent.addView(section, sp);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(16), dp(14), dp(16), dp(4));
        TextView name = Ui.bold(this, heading, 17, Color.WHITE);
        name.setGravity(Gravity.RIGHT);
        head.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        if (all) {
            TextView view = Ui.text(this, "عرض الكل ‹", 13, Ui.RED);
            view.setPadding(dp(10), dp(8), 0, dp(8));
            view.setOnClickListener(v -> startActivity(
                    new Intent(this, BrowseActivity.class).putExtra("section", heading)));
            head.addView(view);
        }
        section.addView(head);
        return section;
    }

    private LinearLayout line(LinearLayout parent, String heading, boolean all) {
        LinearLayout section = section(parent, heading, all);
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout line = new LinearLayout(this);
        line.setPadding(dp(12), 0, dp(12), 0);
        scroll.addView(line);
        section.addView(scroll);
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

    private void add(LinearLayout line, Catalog.Item item) {
        add(line, item, false);
    }

    private void add(LinearLayout line, Catalog.Item item, boolean slant) {
        LinearLayout card = Cards.card(this, item, dp(112), dp(166),
                v -> BrowseActivity.open(this, item));
        ((Cards.Skew) card.getChildAt(0)).slant = slant;
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.setMargins(dp(slant ? 1 : 4), 0, dp(slant ? 1 : 4), 0);
        line.addView(card, p);
    }

    private void row(LinearLayout parent, String heading, List<Catalog.Item> items) {
        row(parent, heading, items, heading, false);
    }

    private void row(LinearLayout parent, String key, List<Catalog.Item> items,
                     String title, boolean framed) {
        LinearLayout line = line(parent, key, true);
        LinearLayout section = (LinearLayout) line.getParent().getParent();
        if (framed) section.setBackground(Cards.soft(this));
        ((TextView) ((LinearLayout) section.getChildAt(0)).getChildAt(0)).setText(title);
        for (int i = 0; i < Math.min(20, items.size()); i++) add(line, items.get(i), framed);
    }

    // أفضل 10 بأرقام كبيرة
    private void showTop(List<Catalog.Item> top) {
        if (isDestroyed() || topBox == null || top.isEmpty()) return;
        topBox.removeAllViews();
        LinearLayout line = line(topBox, "أفضل " + top.size() + " هذا الأسبوع");
        for (int i = 0; i < top.size(); i++) {
            TextView number = Ui.bold(this, String.valueOf(i + 1), 60, Ui.RED);
            number.setIncludeFontPadding(false);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.gravity = Gravity.BOTTOM;
            p.bottomMargin = dp(30);
            line.addView(number, p);
            add(line, top.get(i));
        }
    }

    private void addCash(Catalog loaded, LinearLayout target, String heading, List<Catalog.Item> items) {
        if (items.size() < 5) return;
        runOnUiThread(() -> {
            if (isDestroyed() || catalog != loaded) return;
            loaded.sections.put(heading, items);
            LinearLayout box = target != null ? target
                    : heading.startsWith("سلسلة") ? cashBox : revenueBox;
            mosaic(box, heading, items);
        });
    }

    // القالب ق: ملصق كبير وبجانبه أربعة
    private void mosaic(LinearLayout target, String heading, List<Catalog.Item> items) {
        LinearLayout section = section(target, heading, true);
        section.setBackground(Cards.soft(this));
        LinearLayout row = new LinearLayout(this);
        row.setPadding(dp(8), 0, dp(8), 0);
        section.addView(row);
        int inner = getResources().getDisplayMetrics().widthPixels - dp(40);
        int big = inner * 46 / 100;
        int small = (inner - big - dp(6)) / 2;
        row.addView(cashCard(items.get(0), big, big * 3 / 2));
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(dp(6), 0, 0, 0);
        for (int r = 0; r < 2; r++) {
            LinearLayout line = new LinearLayout(this);
            for (int c = 0; c < 2; c++) {
                line.addView(cashCard(items.get(1 + r * 2 + c), small, big * 3 / 4 - dp(18)));
            }
            grid.addView(line);
        }
        row.addView(grid);
    }

    private View cashCard(Catalog.Item item, int width, int height) {
        LinearLayout card = Cards.card(this, item, width, height, v -> BrowseActivity.open(this, item));
        ((Cards.Skew) card.getChildAt(0)).slant = true;
        return card;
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
        FrameLayout frame = poster(fallback, null);
        frame.setOnClickListener(v -> Ui.choices(this, frame,
                () -> startActivity(new Intent(this, MovieDetailsActivity.class)
                        .putExtra("tmdb", id).putExtra("mux", mux)),
                () -> ProgressSync.doc().update(
                        com.google.firebase.firestore.FieldPath.of("watchHistory", id),
                        com.google.firebase.firestore.FieldValue.delete())
                        .addOnSuccessListener(x -> continueWatching())));
        ImageView image = (ImageView) frame.getChildAt(0);
        TextView play = Ui.text(this, "▶", 13, Color.WHITE);
        play.setGravity(Gravity.CENTER);
        play.setBackground(Ui.round(this, 0x99000000, 24));
        frame.addView(play, new FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER));
        // خلفية رمادية للشريط ثم الجزء المشاهَد بالأحمر
        View track = new View(this);
        track.setBackgroundColor(0x99777777);
        frame.addView(track, new FrameLayout.LayoutParams(-1, dp(4), Gravity.BOTTOM));
        View bar = new View(this);
        bar.setBackgroundColor(Ui.RED);
        frame.addView(bar, new FrameLayout.LayoutParams(dp(150) * percent / 100, dp(4),
                Gravity.BOTTOM | Gravity.LEFT));
        card.addView(frame, new LinearLayout.LayoutParams(dp(150), dp(84)));

        TextView title = Ui.bold(this, name, 13, Color.WHITE);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(title, new LinearLayout.LayoutParams(dp(150), -2));
        Cards.info(this, id, false, title, new TextView(this));
        // تقدير أولي من النسبة، ثم يُضبط بمدة الفيلم من TMDB
        TextView left = Ui.text(this, seconds > 0 && percent > 0
                ? remaining(seconds * (100 - percent) / percent) : "لم تبدأ بعد", 11, Color.GRAY);
        card.addView(left);

        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.setMargins(dp(5), 0, dp(5), 0);
        line.addView(card, p);

        // صورة عريضة للبطاقة المستطيلة
        new Thread(() -> {
            try {
                JSONObject data = new JSONObject(Catalog.fetch("https://api.themoviedb.org/3/movie/" + id
                        + "?api_key=" + Catalog.KEY));
                String path = data.optString("backdrop_path");
                long total = data.optInt("runtime") * 60L;
                String date = data.optString("release_date");
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    if (seconds > 0 && total > seconds) left.setText(remaining(total - seconds));
                    if (date.length() >= 4) left.setText(left.getText() + " • " + date.substring(0, 4));
                    if (path.startsWith("/")) {
                        PosterCache.load(this, "https://image.tmdb.org/t/p/w500" + path, image);
                    }
                });
            } catch (Exception ignored) {
            }
        }).start();
    }

    private static String remaining(long seconds) {
        long minutes = Math.max(1, seconds / 60);
        return minutes < 60 ? "متبقي " + minutes + " د"
                : "متبقي " + minutes / 60 + " س " + minutes % 60 + " د";
    }

    private static long time(Object movie) {
        Object at = movie instanceof Map ? ((Map<?, ?>) movie).get("at") : null;
        return at instanceof Number ? ((Number) at).longValue() : 0;
    }

    @Override
    protected void onResume() {
        super.onResume();
        // فحص فوري عند فتح التطبيق
        android.content.Context app = getApplicationContext();
        new Thread(() -> RequestsJob.check(app)).start();
        FirebaseFirestore.getInstance().collection("news")
                .orderBy("at", com.google.firebase.firestore.Query.Direction.DESCENDING).limit(1).get()
                .addOnSuccessListener(result -> {
                    long seen = getSharedPreferences("news", MODE_PRIVATE).getLong("seen", 0);
                    Long at = result.isEmpty() ? null : result.getDocuments().get(0).getLong("at");
                    newMessage = at != null && at > seen;
                    showDot();
                });
        // فحص الموقع من جديد كل دقيقتين على الأكثر
        if (catalog != null && System.currentTimeMillis() - checkedAt > 120000) {
            checkedAt = System.currentTimeMillis();
            new Thread(() -> {
                try {
                    Catalog latest = Catalog.load();
                    runOnUiThread(() -> {
                        if (isDestroyed()) return;
                        Catalog shown = catalog;
                        catalog = latest;
                        freshFilms();
                        catalog = shown;
                    });
                } catch (Exception ignored) {
                }
            }).start();
        }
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
