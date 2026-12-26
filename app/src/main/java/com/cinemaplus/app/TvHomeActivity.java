package com.cinemaplus.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

import java.io.*;
import java.net.URL;
import java.util.*;
import java.util.regex.*;

// الصفحة الرئيسية لنسخة التلفزيون، تتحرك بأسهم الريموت
public class TvHomeActivity extends Activity {

    private static final String SITE = "https://ffrrx-2000.github.io/cinema-plas-bot/";
    private static final int RED = Color.rgb(229, 9, 20);
    private LinearLayout page;
    private List<Movie> all = new ArrayList<>();
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable slide;
    private static final String KEY = "06f120992cfacd7c118f6e7086d23544";

    private static final class Movie {
        String id, title, poster, mux, genres;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.BLACK);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        page.setPadding(dp(40), dp(24), dp(40), dp(40));
        page.setClipChildren(false);
        scroll.addView(page);
        setContentView(scroll);
        load();
    }

    private void load() {
        page.removeAllViews();
        page.addView(header());
        ProgressBar spinner = new ProgressBar(this);
        page.addView(spinner);
        new Thread(() -> {
            try (InputStream in = new URL(SITE + "discover.html").openStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                List<Movie> movies = parse(out.toString("UTF-8"));
                if (movies.isEmpty()) throw new IOException("empty");
                runOnUiThread(() -> {
                    page.removeView(spinner);
                    show(movies);
                });
            } catch (IOException e) {
                runOnUiThread(() -> {
                    page.removeView(spinner);
                    TextView retry = label("تعذّر التحميل. اضغط OK للمحاولة مرة أخرى", 18, Color.WHITE);
                    retry.setFocusable(true);
                    retry.setOnClickListener(v -> load());
                    page.addView(retry);
                    retry.requestFocus();
                });
            }
        }).start();
    }

    private static List<Movie> parse(String html) {
        List<Movie> movies = new ArrayList<>();
        for (String card : html.split("class=\"card-wrapper\"")) {
            Matcher link = Pattern.compile("movie\\.html\\?tmdb=(\\d+)&(?:amp;)?mux=([A-Za-z0-9_-]+)").matcher(card);
            Matcher image = Pattern.compile("<img[^>]*?\\ssrc=\"(http[^\"]+)\"").matcher(card);
            if (!link.find() || !image.find()) continue;
            Movie movie = new Movie();
            movie.id = link.group(1);
            movie.mux = link.group(2);
            movie.poster = image.group(1);
            movie.title = attribute(card, "data-title");
            if (movie.title.isEmpty()) movie.title = attribute(card, "alt");
            movie.genres = attribute(card, "data-genre");
            movies.add(movie);
        }
        return movies;
    }

    private static String attribute(String card, String name) {
        Matcher m = Pattern.compile("\\s" + name + "=\"([^\"]*)\"").matcher(card);
        return m.find() ? m.group(1).replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\"") : "";
    }

    private void show(List<Movie> movies) {
        all = movies;
        slider(movies.subList(0, Math.min(6, movies.size())));
        row("أحدث الإضافات", movies.subList(0, Math.min(20, movies.size())));
        Map<String, List<Movie>> genres = new LinkedHashMap<>();
        for (Movie movie : movies) {
            for (String genre : movie.genres.split("\\|")) {
                if (genre.trim().isEmpty()) continue;
                List<Movie> list = genres.get(genre.trim());
                if (list == null) genres.put(genre.trim(), list = new ArrayList<>());
                if (list.size() < 20) list.add(movie);
            }
        }
        int rows = 0;
        for (Map.Entry<String, List<Movie>> entry : genres.entrySet()) {
            if (entry.getValue().size() < 6) continue;
            row(entry.getKey(), entry.getValue());
            if (++rows == 6) break;
        }
    }

    private void row(String heading, List<Movie> movies) {
        TextView title = label(heading, 20, Color.WHITE);
        title.setPadding(0, dp(18), 0, dp(6));
        page.addView(title);
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setClipToPadding(false);
        LinearLayout line = new LinearLayout(this);
        line.setPadding(dp(10), dp(10), dp(10), dp(10));
        line.setClipChildren(false);
        for (Movie movie : movies) line.addView(card(movie));
        scroll.addView(line);
        page.addView(scroll);
        if (page.findFocus() == null) line.getChildAt(0).requestFocus();
    }

    private View card(Movie movie) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(3), dp(3), dp(3), dp(3));
        box.setFocusable(true);

        ImageView poster = new ImageView(this);
        poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        PosterCache.load(this, movie.poster.replace("/original/", "/w342/"), poster);
        box.addView(poster, new LinearLayout.LayoutParams(dp(130), dp(195)));
        TextView name = label(movie.title, 13, Color.LTGRAY);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        box.addView(name, new LinearLayout.LayoutParams(dp(130), -2));

        // البطاقة المحددة تكبر ويظهر حولها إطار أحمر
        box.setOnFocusChangeListener((v, focused) -> {
            GradientDrawable border = new GradientDrawable();
            border.setStroke(dp(3), focused ? RED : Color.TRANSPARENT);
            border.setCornerRadius(dp(8));
            v.setBackground(border);
            v.animate().scaleX(focused ? 1.08f : 1f).scaleY(focused ? 1.08f : 1f).setDuration(120);
        });
        box.setOnClickListener(v -> details(movie));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.setMargins(dp(7), 0, dp(7), 0);
        box.setLayoutParams(p);
        return box;
    }

    // CINEMA+ يساراً وزر البحث يميناً
    private View header() {
        LinearLayout bar = new LinearLayout(this);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand = label("CINEMA+", 30, RED);
        brand.setLetterSpacing(0.08f);
        bar.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        bar.addView(pill("⌕  بحث", 0xFF1C1C1C, v -> search()));
        return bar;
    }

    private TextView pill(String value, int color, View.OnClickListener click) {
        TextView view = label(value, 17, Color.WHITE);
        view.setPadding(dp(26), dp(10), dp(26), dp(10));
        view.setFocusable(true);
        view.setOnClickListener(click);
        view.setBackground(shape(color, false));
        view.setOnFocusChangeListener((v, focused) -> v.setBackground(shape(color, focused)));
        return view;
    }

    private GradientDrawable shape(int color, boolean focused) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(24));
        if (focused) shape.setStroke(dp(3), Color.WHITE);
        return shape;
    }

    // صورة عريضة مع تدرج ومعلومات الفيلم
    private final class Banner {
        final FrameLayout view = new FrameLayout(TvHomeActivity.this);
        final ImageView image = new ImageView(TvHomeActivity.this);
        final LinearLayout info = new LinearLayout(TvHomeActivity.this);
        final TextView title = label("", 30, Color.WHITE);
        final TextView meta = label("", 14, 0xFFF0C020);
        final TextView story = label("", 14, Color.LTGRAY);
        Movie movie;

        Banner() {
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            view.addView(image, new FrameLayout.LayoutParams(-1, -1));
            View shade = new View(TvHomeActivity.this);
            shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT,
                    new int[]{0xF5000000, 0xB0000000, 0x00000000}));
            view.addView(shade, new FrameLayout.LayoutParams(-1, -1));
            info.setOrientation(LinearLayout.VERTICAL);
            info.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            info.setPadding(dp(30), dp(20), dp(30), dp(30));
            story.setMaxLines(3);
            story.setEllipsize(android.text.TextUtils.TruncateAt.END);
            info.addView(title);
            info.addView(meta);
            info.addView(story);
            int width = getResources().getDisplayMetrics().widthPixels;
            view.addView(info, new FrameLayout.LayoutParams(width / 2, -2, Gravity.RIGHT | Gravity.BOTTOM));
        }

        void bind(Movie next) {
            movie = next;
            title.setText(next.title);
            meta.setText("");
            story.setText("");
            image.setImageDrawable(null);
            new Thread(() -> {
                try (InputStream in = new URL("https://api.themoviedb.org/3/movie/" + next.id
                        + "?language=ar&api_key=" + KEY).openStream()) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buffer = new byte[8192];
                    int n;
                    while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                    org.json.JSONObject data = new org.json.JSONObject(out.toString("UTF-8"));
                    String date = data.optString("release_date");
                    String line = String.format(Locale.US, "IMDb %.1f", data.optDouble("vote_average", 0))
                            + (date.length() >= 4 ? "  •  " + date.substring(0, 4) : "");
                    runOnUiThread(() -> {
                        if (movie != next || isDestroyed()) return;
                        title.setText(data.optString("title", next.title));
                        meta.setText(line);
                        story.setText(data.optString("overview"));
                        PosterCache.load(TvHomeActivity.this, "https://image.tmdb.org/t/p/w1280"
                                + data.optString("backdrop_path"), image);
                    });
                } catch (Exception ignored) {
                }
            }).start();
        }
    }

    private void slider(List<Movie> featured) {
        Banner banner = new Banner();
        TextView dots = label("", 16, Color.WHITE);
        dots.setTextDirection(View.TEXT_DIRECTION_LTR);
        banner.view.addView(dots, new FrameLayout.LayoutParams(-2, -2, Gravity.LEFT | Gravity.BOTTOM));
        dots.setPadding(dp(20), 0, 0, dp(14));
        int[] current = {0};
        Runnable draw = () -> {
            banner.bind(featured.get(current[0]));
            StringBuilder marks = new StringBuilder();
            for (int i = 0; i < featured.size(); i++) marks.append(i == current[0] ? "● " : "○ ");
            dots.setText(marks);
        };
        draw.run();
        handler.removeCallbacksAndMessages(null);
        slide = new Runnable() {
            @Override
            public void run() {
                current[0] = (current[0] + 1) % featured.size();
                draw.run();
                handler.postDelayed(this, 7000);
            }
        };
        handler.postDelayed(slide, 7000);

        banner.view.setFocusable(true);
        banner.view.setOnClickListener(v -> details(banner.movie));
        banner.view.setOnKeyListener((v, key, event) -> {
            if (key != KeyEvent.KEYCODE_DPAD_LEFT && key != KeyEvent.KEYCODE_DPAD_RIGHT) return false;
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                int step = key == KeyEvent.KEYCODE_DPAD_LEFT ? 1 : featured.size() - 1;
                current[0] = (current[0] + step) % featured.size();
                draw.run();
                handler.removeCallbacks(slide);
                handler.postDelayed(slide, 7000);
            }
            return true;
        });
        banner.view.setPadding(dp(3), dp(3), dp(3), dp(3));
        banner.view.setOnFocusChangeListener((v, focused) -> {
            GradientDrawable border = new GradientDrawable();
            border.setStroke(dp(3), focused ? RED : 0xFF222222);
            v.setBackground(border);
        });
        int height = getResources().getDisplayMetrics().heightPixels;
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, height * 55 / 100);
        p.topMargin = dp(14);
        page.addView(banner.view, p);
        banner.view.requestFocus();
    }

    private void details(Movie movie) {
        if (movie == null) return;
        android.app.Dialog dialog = new android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        Banner banner = new Banner();
        banner.story.setMaxLines(6);
        TextView watch = pill("▶  شاهد الآن", RED, v -> startActivity(new Intent(this, PlayerActivity.class)
                .putExtra("url", "https://stream.mux.com/" + movie.mux + ".m3u8")
                .putExtra("title", movie.title)
                .putExtra("poster", movie.poster)
                .putExtra("playlist", "[]")));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.topMargin = dp(18);
        banner.info.addView(watch, p);
        banner.bind(movie);
        dialog.setContentView(banner.view);
        dialog.show();
        watch.requestFocus();
    }

    // البحث في أفلام صفحة اكتشف
    private void search() {
        android.app.Dialog dialog = new android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        box.setPadding(dp(40), dp(30), dp(40), dp(30));
        EditText input = new EditText(this);
        input.setHint("اكتب اسم الفيلم...");
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.GRAY);
        input.setSingleLine(true);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        box.addView(input, new LinearLayout.LayoutParams(-1, -2));
        TextView status = label("", 15, Color.GRAY);
        box.addView(status);
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        LinearLayout results = new LinearLayout(this);
        results.setPadding(dp(10), dp(16), dp(10), dp(16));
        scroll.addView(results);
        box.addView(scroll);
        input.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence c, int a, int b, int d) {
            }

            @Override
            public void onTextChanged(CharSequence c, int a, int b, int d) {
            }

            @Override
            public void afterTextChanged(android.text.Editable text) {
                String query = text.toString().trim().toLowerCase(Locale.ROOT);
                results.removeAllViews();
                status.setText("");
                if (query.length() < 2) return;
                for (Movie movie : all) {
                    if (movie.title.toLowerCase(Locale.ROOT).contains(query)) results.addView(card(movie));
                    if (results.getChildCount() == 30) break;
                }
                if (results.getChildCount() == 0) status.setText("لا توجد نتائج");
            }
        });
        dialog.setContentView(box);
        dialog.show();
        input.requestFocus();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private TextView label(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
