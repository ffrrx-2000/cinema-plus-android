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
        boolean series;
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
        scroll.setClipChildren(false);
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
        Set<String> seen = new HashSet<>();
        Pattern links = Pattern.compile("movie\\.html\\?tmdb=(\\d+)&(?:amp;)?mux=([A-Za-z0-9_-]+)|series/(\\d+)\\.html");
        for (String card : html.split("class=\"card-wrapper\"")) {
            Matcher link = links.matcher(card);
            Matcher image = Pattern.compile("<img[^>]*?\\ssrc=\"(http[^\"]+)\"").matcher(card);
            if (!link.find() || !image.find()) continue;
            Movie movie = new Movie();
            movie.series = link.group(3) != null;
            movie.id = movie.series ? link.group(3) : link.group(1);
            movie.mux = link.group(2);
            movie.poster = image.group(1);
            movie.title = attribute(card, "data-title");
            if (movie.title.isEmpty()) movie.title = attribute(card, "alt");
            movie.genres = attribute(card, "data-genre");
            if (seen.add(movie.series + movie.id)) movies.add(movie);
        }
        return movies;
    }

    private static String attribute(String card, String name) {
        Matcher m = Pattern.compile("\\s" + name + "=\"([^\"]*)\"").matcher(card);
        return m.find() ? m.group(1).replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\"") : "";
    }

    private int tab = 0;

    private void show(List<Movie> movies) {
        all = movies;
        render();
    }

    private void render() {
        handler.removeCallbacksAndMessages(null);
        page.removeAllViews();
        page.addView(header());
        List<Movie> films = new ArrayList<>(), shows = new ArrayList<>();
        for (Movie movie : all) (movie.series ? shows : films).add(movie);
        if (tab == 1) {
            grid(films);
        } else if (tab == 2) {
            grid(shows);
        } else {
            if (!films.isEmpty()) slider(films.subList(0, Math.min(6, films.size())));
            row("أحدث الأفلام", films);
            if (!shows.isEmpty()) row("المسلسلات", shows);
            Map<String, List<Movie>> genres = new LinkedHashMap<>();
            for (Movie movie : films) {
                for (String genre : movie.genres.split("\\|")) {
                    if (genre.trim().isEmpty()) continue;
                    List<Movie> list = genres.get(genre.trim());
                    if (list == null) genres.put(genre.trim(), list = new ArrayList<>());
                    list.add(movie);
                }
            }
            for (Map.Entry<String, List<Movie>> entry : genres.entrySet()) row(entry.getKey(), entry.getValue());
        }
    }

    // صف أفقي تضاف بطاقاته كلما تقدم المستخدم
    private void row(String heading, List<Movie> movies) {
        TextView title = label(heading, 20, Color.WHITE);
        title.setPadding(0, dp(14), 0, 0);
        page.addView(title);
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);
        LinearLayout line = new LinearLayout(this);
        line.setPadding(dp(16), dp(18), dp(16), dp(18));
        line.setClipChildren(false);
        line.setClipToPadding(false);
        more(line, movies, 12);
        scroll.addView(line);
        page.addView(scroll);
    }

    private void more(LinearLayout line, List<Movie> movies, int count) {
        int from = line.getChildCount();
        for (int i = from; i < Math.min(movies.size(), from + count); i++) {
            View card = card(movies.get(i));
            int index = i;
            View.OnFocusChangeListener style = card.getOnFocusChangeListener();
            card.setOnFocusChangeListener((v, focused) -> {
                style.onFocusChange(v, focused);
                if (focused && index >= line.getChildCount() - 4) line.post(() -> more(line, movies, 10));
            });
            line.addView(card);
        }
    }

    // كل الأفلام أو المسلسلات على شكل شبكة
    private void grid(List<Movie> movies) {
        int columns = Math.max(3, (getResources().getDisplayMetrics().widthPixels - dp(80)) / dp(160));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setClipChildren(false);
        page.addView(box);
        gridRows(box, movies, columns, 0);
    }

    private void gridRows(LinearLayout box, List<Movie> movies, int columns, int from) {
        int end = Math.min(movies.size(), from + columns * 4);
        LinearLayout line = null;
        for (int i = from; i < end; i++) {
            if ((i - from) % columns == 0) {
                line = new LinearLayout(this);
                line.setClipChildren(false);
                line.setPadding(0, dp(12), 0, dp(12));
                box.addView(line);
            }
            View card = card(movies.get(i));
            if (i == end - 1 || i >= end - columns) {
                View.OnFocusChangeListener style = card.getOnFocusChangeListener();
                boolean[] added = {false};
                card.setOnFocusChangeListener((v, focused) -> {
                    style.onFocusChange(v, focused);
                    if (focused && !added[0] && end < movies.size() && box.getTag() != Integer.valueOf(end)) {
                        added[0] = true;
                        box.setTag(Integer.valueOf(end));
                        box.post(() -> gridRows(box, movies, columns, end));
                    }
                });
            }
            line.addView(card);
        }
    }

    // ملصق بزوايا دائرية، وعند التحديد يكبر كاملاً بإطار أبيض
    private View card(Movie movie) {
        FrameLayout box = new FrameLayout(this);
        box.setPadding(dp(3), dp(3), dp(3), dp(3));
        box.setFocusable(true);

        ImageView poster = new ImageView(this);
        poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable corners = shape(0xFF1A1A1A, false);
        corners.setCornerRadius(dp(10));
        poster.setBackground(corners);
        poster.setClipToOutline(true);
        PosterCache.load(this, movie.poster.replace("/original/", "/w342/"), poster);
        box.addView(poster, new FrameLayout.LayoutParams(-1, -1));

        TextView name = label(movie.title, 12, Color.WHITE);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(2);
        name.setPadding(dp(4), dp(18), dp(4), dp(6));
        name.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0xF0000000, 0x00000000}));
        name.setVisibility(View.INVISIBLE);
        box.addView(name, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        box.setOnFocusChangeListener((v, focused) -> {
            GradientDrawable ring = new GradientDrawable();
            ring.setStroke(dp(3), focused ? Color.WHITE : Color.TRANSPARENT);
            ring.setCornerRadius(dp(12));
            v.setBackground(ring);
            name.setVisibility(focused ? View.VISIBLE : View.INVISIBLE);
            v.setElevation(focused ? dp(10) : 0);
            v.animate().scaleX(focused ? 1.1f : 1f).scaleY(focused ? 1.1f : 1f).setDuration(140);
        });
        box.setOnClickListener(v -> details(movie));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(136), dp(201));
        p.setMargins(dp(12), 0, dp(12), 0);
        box.setLayoutParams(p);
        return box;
    }

    // قائمة الحلقات من صفحة المسلسل في موقعك
    private void episodes(Movie show) {
        new Thread(() -> {
            try (InputStream in = new URL(SITE + "series/" + show.id + ".html").openStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                Matcher block = Pattern.compile("(?s)episodeLinks\\s*=\\s*\\{(.*?)\\}").matcher(out.toString("UTF-8"));
                org.json.JSONArray list = new org.json.JSONArray();
                List<String> names = new ArrayList<>();
                if (block.find()) {
                    Matcher m = Pattern.compile("[\"'](\\d+)-(\\d+)[\"']\\s*:\\s*[\"']([A-Za-z0-9]{10,})[\"']").matcher(block.group(1));
                    while (m.find()) {
                        String name = "الموسم " + m.group(1) + "  •  الحلقة " + m.group(2);
                        names.add(name);
                        list.put(new org.json.JSONObject()
                                .put("season", Integer.parseInt(m.group(1)))
                                .put("episode", Integer.parseInt(m.group(2)))
                                .put("title", show.title + " - " + name)
                                .put("poster", show.poster)
                                .put("url", "https://stream.mux.com/" + m.group(3) + ".m3u8"));
                    }
                }
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    if (names.isEmpty()) {
                        Toast.makeText(this, "لا توجد حلقات متاحة", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    new android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                            .setTitle(show.title)
                            .setItems(names.toArray(new String[0]), (d, i) -> {
                                org.json.JSONObject episode = list.optJSONObject(i);
                                startActivity(new Intent(this, PlayerActivity.class)
                                        .putExtra("url", episode.optString("url"))
                                        .putExtra("title", episode.optString("title"))
                                        .putExtra("poster", show.poster)
                                        .putExtra("playlist", list.toString()));
                            }).show();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "تعذّر تحميل الحلقات", Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    // CINEMA+ يساراً وزر البحث يميناً
    private View header() {
        LinearLayout bar = new LinearLayout(this);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand = label("CINEMA+", 30, RED);
        brand.setLetterSpacing(0.08f);
        bar.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        String[] tabs = {"الرئيسية", "الأفلام", "المسلسلات"};
        for (int i = 0; i < tabs.length; i++) {
            int index = i;
            TextView item = pill(tabs[i], tab == i ? RED : 0xFF1C1C1C, v -> {
                tab = index;
                render();
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
            p.setMarginEnd(dp(10));
            bar.addView(item, p);
            if (tab == i) item.post(item::requestFocus);
        }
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
                try (InputStream in = new URL("https://api.themoviedb.org/3/" + (next.series ? "tv/" : "movie/") + next.id
                        + "?language=ar&api_key=" + KEY).openStream()) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buffer = new byte[8192];
                    int n;
                    while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                    org.json.JSONObject data = new org.json.JSONObject(out.toString("UTF-8"));
                    String date = data.optString(next.series ? "first_air_date" : "release_date");
                    String line = String.format(Locale.US, "IMDb %.1f", data.optDouble("vote_average", 0))
                            + (date.length() >= 4 ? "  •  " + date.substring(0, 4) : "");
                    runOnUiThread(() -> {
                        if (movie != next || isDestroyed()) return;
                        title.setText(data.optString(next.series ? "name" : "title", next.title));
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
        banner.view.post(banner.view::requestFocus);
    }

    private void details(Movie movie) {
        if (movie == null) return;
        android.app.Dialog dialog = new android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        Banner banner = new Banner();
        banner.story.setMaxLines(6);
        TextView watch = pill(movie.series ? "▶  الحلقات" : "▶  شاهد الآن", RED, v -> {
            if (movie.series) {
                episodes(movie);
                return;
            }
            startActivity(new Intent(this, PlayerActivity.class)
                    .putExtra("url", "https://stream.mux.com/" + movie.mux + ".m3u8")
                    .putExtra("title", movie.title)
                    .putExtra("poster", movie.poster)
                    .putExtra("playlist", "[]"));
        });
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
