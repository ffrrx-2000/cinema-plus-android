package com.cinemaplus.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.view.*;
import android.webkit.WebView;
import android.widget.*;

import java.io.*;
import java.net.URL;
import java.util.*;
import java.util.regex.*;

// الصفحة الرئيسية الأصلية، تقرأ نفس index.html من موقعك
final class HomeScreen {
    private static final String SITE = "https://ffrrx-2000.github.io/cinema-plas-bot/";
    private static final int RED = Color.rgb(255, 51, 51);
    private static final int BG = Color.rgb(18, 18, 18);

    private static final class Item {
        String link = "", image = "", logo = "", title = "", meta = "";
        int width = 120, height = 160;
        boolean circle;
    }

    final FrameLayout view;
    private final Activity activity;
    private final WebView web;
    private final String accountJs;
    private final LinearLayout page;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable slide;

    HomeScreen(Activity activity, WebView web, String accountJs) {
        this.activity = activity;
        this.web = web;
        this.accountJs = accountJs;
        view = new FrameLayout(activity);
        view.setBackgroundColor(BG);
        view.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        view.setFitsSystemWindows(true);
        view.setClickable(true);

        LinearLayout column = column();
        column.addView(header());
        ScrollView scroll = new ScrollView(activity);
        page = column();
        page.setPadding(0, 0, 0, dp(20));
        scroll.addView(page);
        column.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        column.addView(navigation(), new LinearLayout.LayoutParams(-1, dp(65)));
        view.addView(column);
        load();
    }

    private void load() {
        File saved = new File(activity.getFilesDir(), "home.html");
        String old = "";
        try (InputStream in = new FileInputStream(saved)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            old = out.toString("UTF-8");
        } catch (IOException ignored) {
        }
        if (!old.isEmpty()) render(old);
        String shown = old;
        new Thread(() -> {
            try (InputStream in = new URL(SITE + "index.html").openStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                String fresh = out.toString("UTF-8");
                if (fresh.equals(shown)) return;
                try (OutputStream file = new FileOutputStream(saved)) {
                    file.write(out.toByteArray());
                }
                activity.runOnUiThread(() -> render(fresh));
            } catch (IOException e) {
                if (shown.isEmpty()) activity.runOnUiThread(() -> {
                    TextView retry = text("تعذّر التحميل. اضغط للمحاولة مرة أخرى", 16, Color.WHITE);
                    retry.setPadding(0, dp(120), 0, 0);
                    retry.setOnClickListener(v -> {
                        page.removeAllViews();
                        load();
                    });
                    page.removeAllViews();
                    page.addView(retry);
                });
            }
        }).start();
    }

    private void render(String html) {
        page.removeAllViews();
        handler.removeCallbacksAndMessages(null);
        html = html.replaceAll("(?s)<!--.*?-->|<script.*?</script>|<style.*?</style>", "");
        List<Item> slides = new ArrayList<>();
        String[] parts = html.split("class=\"slider-section\"");
        for (int i = 1; i < parts.length; i++) {
            String part = parts[i].split("</section>")[0];
            Item item = new Item();
            item.image = find(part, "class=\"movie-poster[^>]*?\\ssrc=\"([^\"]+)\"");
            item.logo = find(part, "class=\"movie-logo[^>]*?\\ssrc=\"([^\"]+)\"");
            item.link = find(part, "class=\"slider-play-btn\" href=\"([^\"]+)\"");
            StringBuilder meta = new StringBuilder("★ " + find(part, "slider-rating[^>]*>.*?<span>([^<]*)"));
            Matcher tags = Pattern.compile("<span class=\"slider-(?:tag|sep)\">([^<•]+)</span>").matcher(part);
            while (tags.find()) meta.append("  •  ").append(tags.group(1));
            item.meta = meta.toString();
            if (!item.image.isEmpty()) slides.add(item);
        }
        if (!slides.isEmpty()) slider(slides);

        for (String part : html.split("(?=<section class=\"must-watch|<div class=\"section[ \"])")) {
            if (!part.startsWith("<section class=\"must-watch") && !part.startsWith("<div class=\"section")) continue;
            part = part.split("class=\"bottom-nav")[0];
            String heading = find(part, "(?s)<h[23][^>]*>(.*?)</h[23]>");
            String headingImage = find(heading, "<img[^>]*?\\ssrc=\"([^\"]+)\"");
            heading = Html.fromHtml(heading.replaceAll("<img[^>]*>", "")).toString().trim();
            List<Item> items = new ArrayList<>();
            Matcher links = Pattern.compile("(?s)<a\\s[^>]*?href=\"([^\"]+)\"[^>]*>(.*?)</a>").matcher(part);
            while (links.find()) {
                String inside = links.group(2);
                Item item = new Item();
                item.link = links.group(1);
                item.image = find(inside, "<img[^>]*?\\ssrc=\"\\s*(http[^\"]+)\"");
                if (item.image.isEmpty()) continue;
                item.circle = inside.contains("circle-box");
                if (item.circle) item.logo = find(inside, "floating-logo\"[^>]*?\\ssrc=\"([^\"]+)\"");
                String width = find(inside, "\\swidth=\"(\\d+)\""), height = find(inside, "\\sheight=\"(\\d+)\"");
                if (!width.isEmpty() && !height.isEmpty()) {
                    item.width = Integer.parseInt(width);
                    item.height = Integer.parseInt(height);
                } else {
                    // تفاصيل البطاقة تأتي بعد الرابط مباشرة
                    String after = part.substring(links.end(), Math.min(part.length(), links.end() + 700))
                            .split("card-wrapper")[0];
                    item.title = Html.fromHtml(find(after, "card-details-title\">([^<]*)")).toString();
                    item.meta = find(after, "class=\"year\">([^<]*)");
                }
                items.add(item);
            }
            if (!items.isEmpty()) row(heading, headingImage, items);
        }
    }

    private static String find(String text, String pattern) {
        Matcher m = Pattern.compile(pattern).matcher(text);
        return m.find() ? m.group(1) : "";
    }

    private View header() {
        LinearLayout bar = new LinearLayout(activity);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(8), dp(16), dp(8));
        TextView logo = text("", 22, Color.WHITE);
        logo.setText(Html.fromHtml("CINEMA<font color='#ff3333'>PLUS</font>"));
        logo.setGravity(Gravity.LEFT);
        logo.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        bar.addView(logo, new LinearLayout.LayoutParams(0, -2, 1));
        TextView bell = text("🔔", 20, Color.WHITE);
        bell.setOnClickListener(v -> {
            view.setVisibility(View.GONE);
            web.evaluateJavascript("openNotifPanel()", null);
        });
        bar.addView(bell, new LinearLayout.LayoutParams(dp(44), dp(40)));
        ImageView account = new ImageView(activity);
        account.setImageDrawable(new SettingsScreen.Icon(SettingsScreen.USER, Color.WHITE));
        account.setPadding(dp(8), dp(8), dp(8), dp(8));
        account.setOnClickListener(v -> account());
        bar.addView(account, new LinearLayout.LayoutParams(dp(40), dp(40)));
        return bar;
    }

    private View navigation() {
        LinearLayout nav = new LinearLayout(activity);
        String[] names = {"الرئيسية", "اكتشف", "حسابي"};
        int[] icons = {SettingsScreen.HOME, SettingsScreen.COMPASS, SettingsScreen.USER};
        for (int i = 0; i < 3; i++) {
            int index = i;
            int color = i == 0 ? RED : Color.GRAY;
            TextView item = text(names[i], 12, color);
            SettingsScreen.Icon icon = new SettingsScreen.Icon(icons[i], color);
            icon.setBounds(0, 0, dp(24), dp(24));
            item.setCompoundDrawables(null, icon, null, null);
            item.setPadding(0, dp(10), 0, 0);
            item.setOnClickListener(v -> {
                if (index == 1) web.loadUrl(SITE + "discover.html");
                else if (index == 2) account();
            });
            nav.addView(item, new LinearLayout.LayoutParams(0, -1, 1));
        }
        return nav;
    }

    private void account() {
        web.evaluateJavascript(accountJs + "window.openAccountPanel();", null);
    }

    private void open(Item item) {
        Uri uri = Uri.parse(item.link.replace("&amp;", "&"));
        if (item.link.startsWith("movie.html")) {
            activity.startActivityForResult(new Intent(activity, MovieDetailsActivity.class)
                    .putExtra("tmdb", uri.getQueryParameter("tmdb"))
                    .putExtra("mux", uri.getQueryParameter("mux")), 1);
        } else if (item.link.startsWith("go:")) {
            Toast.makeText(activity, "غير متوفر للمشاهدة حالياً", Toast.LENGTH_SHORT).show();
        } else {
            web.loadUrl(item.link.startsWith("http") ? item.link : SITE + item.link);
        }
    }

    private void slider(List<Item> slides) {
        FrameLayout box = new FrameLayout(activity);
        box.setBackground(round(Color.rgb(28, 28, 28), 18));
        box.setClipToOutline(true);
        ImageView poster = picture("");
        box.addView(poster, new FrameLayout.LayoutParams(-1, -1));
        View shade = new View(activity);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.TRANSPARENT, 0x22000000, 0xE6000000}));
        box.addView(shade, new FrameLayout.LayoutParams(-1, -1));
        ImageView logo = picture("");
        logo.setScaleType(ImageView.ScaleType.FIT_START);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(170), dp(56), Gravity.BOTTOM | Gravity.RIGHT);
        lp.setMargins(0, 0, dp(14), dp(34));
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        box.addView(logo, lp);
        TextView meta = text("", 12, Color.WHITE);
        FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.RIGHT);
        mp.setMargins(0, 0, dp(14), dp(12));
        box.addView(meta, mp);
        TextView play = text("▶", 20, Color.WHITE);
        play.setBackground(round(RED, 26));
        FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(dp(52), dp(52), Gravity.BOTTOM | Gravity.LEFT);
        pp.setMargins(dp(14), 0, 0, dp(16));
        box.addView(play, pp);
        TextView dots = text("", 10, Color.WHITE);

        int[] current = {0};
        Runnable draw = () -> {
            Item item = slides.get(current[0]);
            poster.setImageDrawable(null);
            logo.setImageDrawable(null);
            PosterCache.load(activity, item.image, poster);
            PosterCache.load(activity, item.logo, logo);
            meta.setText(item.meta);
            StringBuilder marks = new StringBuilder();
            for (int i = 0; i < slides.size(); i++) marks.append(i == current[0] ? "● " : "○ ");
            dots.setText(marks);
        };
        slide = new Runnable() {
            @Override
            public void run() {
                current[0] = (current[0] + 1) % slides.size();
                draw.run();
                handler.postDelayed(this, 5000);
            }
        };
        draw.run();
        handler.postDelayed(slide, 5000);
        play.setOnClickListener(v -> open(slides.get(current[0])));
        float[] start = {0};
        box.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                start[0] = event.getX();
                v.getParent().requestDisallowInterceptTouchEvent(true);
            } else if (event.getAction() == MotionEvent.ACTION_UP) {
                float moved = event.getX() - start[0];
                if (Math.abs(moved) < dp(30)) {
                    open(slides.get(current[0]));
                } else {
                    current[0] = (current[0] + (moved > 0 ? 1 : slides.size() - 1)) % slides.size();
                    draw.run();
                    handler.removeCallbacks(slide);
                    handler.postDelayed(slide, 5000);
                }
            }
            return true;
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(200));
        p.setMargins(dp(10), dp(8), dp(10), dp(6));
        page.addView(box, p);
        page.addView(dots);
    }

    private void row(String heading, String headingImage, List<Item> items) {
        if (!headingImage.isEmpty()) {
            ImageView banner = picture(headingImage);
            banner.setScaleType(ImageView.ScaleType.FIT_CENTER);
            page.addView(banner, new LinearLayout.LayoutParams(-1, dp(60)));
        }
        if (!heading.isEmpty()) {
            TextView title = text(heading, 16, Color.WHITE);
            title.setGravity(Gravity.START);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            title.setPadding(dp(14), dp(16), dp(14), dp(10));
            page.addView(title, new LinearLayout.LayoutParams(-1, -2));
        }
        HorizontalScrollView scroll = new HorizontalScrollView(activity);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout line = new LinearLayout(activity);
        line.setPadding(dp(8), 0, dp(8), 0);
        scroll.addView(line);
        page.addView(scroll);
        // تضاف البطاقات على دفعات حتى تبقى الصفحة سريعة
        Runnable more = () -> {
            int from = line.getChildCount();
            for (int i = from; i < Math.min(items.size(), from + 10); i++) line.addView(card(items.get(i)));
        };
        more.run();
        // تثبيت مكان التمرير عند إضافة بطاقات جديدة جهة اليسار
        line.addOnLayoutChangeListener((v, l, t, r, b, oldLeft, oldTop, oldRight, oldBottom) -> {
            int before = oldRight - oldLeft, added = (r - l) - before;
            if (before > 0 && added > 0) scroll.scrollBy(added, 0);
        });
        scroll.getViewTreeObserver().addOnScrollChangedListener(() -> {
            // في الاتجاه العربي تكون نهاية الصف عند اليسار
            if (scroll.getScrollX() < scroll.getWidth() && line.getChildCount() < items.size()) more.run();
        });
    }

    private View card(Item item) {
        LinearLayout box = column();
        int width = item.circle ? 115 : item.width, height = item.circle ? 115 : item.height;
        FrameLayout frame = new FrameLayout(activity);
        ImageView image = picture(item.image.replace("/original/", "/w342/").replace("/w780/", "/w500/"));
        GradientDrawable shape = round(Color.rgb(28, 28, 28), item.circle ? 60 : 15);
        image.setBackground(shape);
        image.setClipToOutline(true);
        if (item.circle) image.setPadding(dp(3), dp(3), dp(3), dp(3));
        if (item.circle) shape.setStroke(dp(3), RED);
        frame.addView(image, new FrameLayout.LayoutParams(dp(width), dp(height)));
        if (!item.logo.isEmpty()) {
            ImageView logo = picture(item.logo);
            logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            frame.addView(logo, new FrameLayout.LayoutParams(dp(90), dp(42), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        }
        box.addView(frame, new LinearLayout.LayoutParams(dp(width), dp(height)));
        if (!item.title.isEmpty()) {
            TextView title = text(item.title, 12, Color.WHITE);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            box.addView(title, new LinearLayout.LayoutParams(dp(width), -2));
            box.addView(text(item.meta, 11, Color.GRAY), new LinearLayout.LayoutParams(dp(width), -2));
        }
        box.setOnClickListener(v -> open(item));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.setMargins(dp(5), 0, dp(5), 0);
        box.setLayoutParams(p);
        return box;
    }

    private ImageView picture(String url) {
        ImageView image = new ImageView(activity);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (!url.isEmpty()) PosterCache.load(activity, url, image);
        return image;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private TextView text(String value, int size, int color) {
        TextView text = new TextView(activity);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setGravity(Gravity.CENTER);
        return text;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
