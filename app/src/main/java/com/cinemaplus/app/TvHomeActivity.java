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
    private ScrollView rows;
    private LinearLayout headerBox;
    private Banner hero;
    private View filler;
    private Runnable pending;
    private List<Movie> all = new ArrayList<>();
    private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable slide;
    private static final String KEY = "06f120992cfacd7c118f6e7086d23544";

    private static final class Movie {
        String id, title, poster, mux, genres, words;
        boolean series, unavailable;
        String resume, playlist; // لبطاقات متابعة المشاهدة
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getSharedPreferences("device", MODE_PRIVATE).edit().putBoolean("tv", true).apply();
        int height = getResources().getDisplayMetrics().heightPixels;
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        hero = new Banner();
        hero.story.setMaxLines(2);
        View fade = new View(this);
        fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{Color.BLACK, 0x00000000, 0x00000000}));
        hero.view.addView(fade, 2, new FrameLayout.LayoutParams(-1, -1));
        root.addView(hero.view, new FrameLayout.LayoutParams(-1, height * 58 / 100));

        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        headerBox = new LinearLayout(this);
        headerBox.setOrientation(LinearLayout.VERTICAL);
        headerBox.setPadding(dp(32), dp(14), dp(32), 0);
        column.addView(headerBox);
        filler = new View(this);
        column.addView(filler, new LinearLayout.LayoutParams(-1, Math.max(0, height * 58 / 100 - dp(70))));
        ScrollView scroll = new ScrollView(this) {
            @Override
            protected int computeScrollDeltaToGetChildRectOnScreen(android.graphics.Rect rect) {
                return tab == 0 ? 0 : super.computeScrollDeltaToGetChildRectOnScreen(rect);
            }
        };
        rows = scroll;
        scroll.setVerticalScrollBarEnabled(false);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        page.setPadding(dp(24), 0, dp(24), height / 2);
        page.setClipChildren(false);
        scroll.addView(page);
        column.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(column);
        setContentView(root);
        load();
    }

    private void load() {
        page.removeAllViews();
        headerBox.removeAllViews();
        headerBox.addView(header());
        ProgressBar spinner = new ProgressBar(this);
        page.addView(spinner);
        new Thread(() -> {
            try (InputStream in = new URL(SITE + "discover.html").openStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                List<Movie> movies = parse(out.toString("UTF-8"));
                String home = fetch(SITE + "index.html");
                Map<String, List<Catalog.Item>> phone = null;
                try {
                    Catalog catalog = Catalog.load();
                    catalog.arrange(getApplicationContext());
                    phone = catalog.tvSections();
                } catch (Exception ignored) {
                }
                Map<String, List<Catalog.Item>> wanted = phone;
                if (movies.isEmpty()) throw new IOException("empty");
                runOnUiThread(() -> {
                    page.removeView(spinner);
                    readSections(home, movies);
                    if (wanted != null) phoneSections(wanted, movies);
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

    private final Map<String, List<Movie>> sections = new LinkedHashMap<>();

    private static String fetch(String address) throws IOException {
        try (InputStream in = new URL(address).openStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            return out.toString("UTF-8");
        }
    }

    // أقسام الهاتف بنفس ترتيبها
    private void phoneSections(Map<String, List<Catalog.Item>> wanted, List<Movie> movies) {
        Map<String, Movie> known = new HashMap<>();
        for (Movie movie : movies) known.put(movie.series + movie.id, movie);
        sections.clear();
        for (Map.Entry<String, List<Catalog.Item>> entry : wanted.entrySet()) {
            List<Movie> list = new ArrayList<>();
            for (Catalog.Item item : entry.getValue()) {
                Movie movie = known.get(item.series + item.id);
                if (movie == null) {
                    movie = new Movie();
                    movie.id = item.id;
                    movie.series = item.series;
                    movie.mux = item.mux;
                    movie.title = item.title;
                    movie.poster = item.poster;
                    movie.genres = "";
                    movie.words = normalize(item.title);
                }
                list.add(movie);
            }
            sections.put(entry.getKey(), list);
        }
    }

    // نفس أقسام index.html وبنفس ترتيبها
    private void readSections(String html, List<Movie> movies) {
        sections.clear();
        Map<String, Movie> known = new HashMap<>();
        for (Movie movie : movies) known.put(movie.series + movie.id, movie);
        html = html.replaceAll("(?s)<!--.*?-->|<script.*?</script>|<style.*?</style>", "");
        int untitled = 0;
        for (String part : html.split("(?=<section class=\"must-watch|<div class=\"section[ \"])")) {
            if (!part.startsWith("<section class=\"must-watch") && !part.startsWith("<div class=\"section")) continue;
            Matcher h = Pattern.compile("(?s)<h[23][^>]*>(.*?)</h[23]>").matcher(part);
            String heading = h.find() ? android.text.Html.fromHtml(h.group(1).replaceAll("<img[^>]*>", "")).toString().trim() : "";
            if (heading.isEmpty()) heading = untitled++ == 0 ? "مختارات" : "المزيد " + untitled;
            List<Movie> list = new ArrayList<>();
            Matcher link = Pattern.compile("(?s)<a\\s[^>]*?href=\"(?:movie\\.html\\?tmdb=(\\d+)&(?:amp;)?mux=([A-Za-z0-9_-]+)|series/(\\d+)\\.html)\"[^>]*>(.*?)</a>").matcher(part);
            while (link.find()) {
                boolean series = link.group(3) != null;
                String id = series ? link.group(3) : link.group(1);
                Movie movie = known.get(series + id);
                if (movie == null) {
                    Matcher image = Pattern.compile("<img[^>]*?\\s(?:data-)?src=\"\\s*(http[^\"]+)\"").matcher(link.group(4));
                    if (!image.find()) continue;
                    movie = new Movie();
                    movie.id = id;
                    movie.series = series;
                    movie.mux = link.group(2);
                    movie.poster = image.group(1);
                    movie.genres = "";
                    String after = part.substring(link.end(), Math.min(part.length(), link.end() + 700)).split("card-wrapper")[0];
                    Matcher name = Pattern.compile("card-details-title\">([^<]+)").matcher(after);
                    movie.title = name.find() ? name.group(1) : "";
                    movie.words = normalize(movie.title);
                    known.put(series + id, movie);
                    movies.add(movie);
                }
                if (!list.contains(movie)) list.add(movie);
            }
            if (list.isEmpty()) continue;
            if (sections.containsKey(heading)) sections.get(heading).addAll(list);
            else sections.put(heading, list);
        }
    }

    private static List<Movie> parse(String html) {
        List<Movie> movies = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        Pattern links = Pattern.compile("movie\\.html\\?tmdb=(\\d+)&(?:amp;)?mux=([A-Za-z0-9_-]+)|series/(\\d+)\\.html|href=\"go:(\\d+)\"");
        for (String card : html.split("class=\"card-wrapper\"")) {
            Matcher link = links.matcher(card);
            Matcher image = Pattern.compile("<img[^>]*?\\s(?:data-)?src=\"\\s*(http[^\"]+)\"").matcher(card);
            if (!link.find() || !image.find()) continue;
            Movie movie = new Movie();
            movie.unavailable = link.group(4) != null;
            movie.series = link.group(3) != null
                    || movie.unavailable && attribute(card, "data-type").contains("مسلسل");
            movie.id = movie.unavailable ? link.group(4) : link.group(3) != null ? link.group(3) : link.group(1);
            movie.mux = link.group(2);
            movie.poster = image.group(1);
            movie.title = attribute(card, "data-title");
            if (movie.title.isEmpty()) {
                Matcher shown = Pattern.compile("card-details-title\">([^<]+)").matcher(card);
                movie.title = shown.find() ? shown.group(1) : attribute(card, "alt").replace("فيلم: ", "");
            }
            movie.genres = attribute(card, "data-genre");
            // روابط go: لا تظهر، لأنها بلا رابط تشغيل
            if (movie.unavailable) continue;
            Matcher shown = Pattern.compile("card-details-title\">([^<]+)").matcher(card);
            movie.words = normalize(movie.title + " " + (shown.find() ? shown.group(1) : ""));
            if (seen.add(movie.series + movie.id)) movies.add(movie);
        }
        return movies;
    }

    // يتجاهل الهمزات والتاء المربوطة والرموز عند البحث
    private static String normalize(String value) {
        return value.toLowerCase(Locale.ROOT).replace("&#39;", "").replace("&amp;", "&")
                .replaceAll("[أإآ]", "ا").replace('ة', 'ه').replace('ى', 'ي')
                .replaceAll("[\\p{Mn}:'’\\-_.]", "").replaceAll("\\s+", " ").trim();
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
        headerBox.removeAllViews();
        headerBox.addView(header());
        hero.view.setVisibility(tab == 0 ? View.VISIBLE : View.GONE);
        filler.setVisibility(tab == 0 ? View.VISIBLE : View.GONE);
        List<Movie> films = new ArrayList<>(), shows = new ArrayList<>();
        for (Movie movie : all) {
            if (!movie.unavailable) (movie.series ? shows : films).add(movie);
        }
        if (tab == 1) {
            grid(films);
        } else if (tab == 2) {
            grid(shows);
        } else {
            if (!films.isEmpty()) hero.bind(films.get(0));
            List<Movie> continued = continued();
            if (!continued.isEmpty()) row("متابعة المشاهدة", continued);
            for (Map.Entry<String, List<Movie>> entry : sections.entrySet()) row(entry.getKey(), entry.getValue());
            if (sections.isEmpty()) row("أحدث الأفلام", films);
            View first = page.getChildAt(1);
            if (first instanceof HorizontalScrollView) {
                LinearLayout line = (LinearLayout) ((HorizontalScrollView) first).getChildAt(0);
                if (line.getChildCount() > 0) line.post(line.getChildAt(0)::requestFocus);
            }
        }
    }

    private String history = "";

    private List<Movie> continued() {
        List<Movie> list = new ArrayList<>();
        history = getSharedPreferences("tvhistory", MODE_PRIVATE).getString("items", "[]");
        try {
            org.json.JSONArray saved = new org.json.JSONArray(history);
            for (int i = 0; i < saved.length(); i++) {
                org.json.JSONObject item = saved.getJSONObject(i);
                Movie movie = new Movie();
                movie.id = "";
                movie.resume = item.getString("url");
                movie.title = item.optString("title");
                movie.poster = item.optString("poster");
                movie.playlist = item.optString("playlist", "[]");
                movie.genres = "";
                movie.words = "";
                list.add(movie);
            }
        } catch (org.json.JSONException ignored) {
        }
        return list;
    }

    private void forget(String url) {
        try {
            org.json.JSONArray saved = new org.json.JSONArray(history);
            org.json.JSONArray kept = new org.json.JSONArray();
            for (int i = 0; i < saved.length(); i++) {
                if (!saved.getJSONObject(i).optString("url").equals(url)) kept.put(saved.getJSONObject(i));
            }
            getSharedPreferences("tvhistory", MODE_PRIVATE).edit().putString("items", kept.toString()).apply();
            render();
        } catch (org.json.JSONException ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // تحديث الصف بعد الرجوع من المشغل
        if (!all.isEmpty() && tab == 0 && !history.equals(
                getSharedPreferences("tvhistory", MODE_PRIVATE).getString("items", "[]"))) {
            render();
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
        line.setPadding(dp(12), dp(12), dp(12), dp(12));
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

    private void snap(View card) {
        if (tab != 0 || !(card.getParent() instanceof View)) return;
        Object row = ((View) card.getParent()).getParent();
        int index = row instanceof View ? page.indexOfChild((View) row) : -1;
        if (index > 0) rows.post(() -> {
            View heading = page.getChildAt(index - 1);
            if (heading != null) rows.smoothScrollTo(0, heading.getTop());
        });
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
            name.setVisibility(focused && tab != 0 ? View.VISIBLE : View.INVISIBLE);
            if (focused) {
                preview(movie);
                snap(v);
            }
            v.setElevation(focused ? dp(10) : 0);
            v.animate().scaleX(focused ? 1.1f : 1f).scaleY(focused ? 1.1f : 1f).setDuration(140);
        });
        box.setOnClickListener(v -> {
            if (movie.resume == null) details(movie);
            else startActivity(new Intent(this, PlayerActivity.class)
                    .putExtra("url", movie.resume)
                    .putExtra("title", movie.title)
                    .putExtra("poster", movie.poster)
                    .putExtra("playlist", movie.playlist));
        });
        if (movie.resume != null) {
            // ضغط مطوّل على زر الموافقة: حذف من القائمة
            box.setOnLongClickListener(v -> {
                new android.app.AlertDialog.Builder(this, R.style.CinemaDialog)
                        .setTitle(movie.title)
                        .setPositiveButton("حذف من المتابعة", (d, w) -> forget(movie.resume))
                        .setNegativeButton("إلغاء", null)
                        .show();
                return true;
            });
        }
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(112), dp(166));
        p.setMargins(dp(8), 0, dp(8), 0);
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
                addDetails(show, list, names);
                runOnUiThread(() -> {
                    if (isDestroyed()) return;
                    if (names.isEmpty()) {
                        Toast.makeText(this, "لا توجد حلقات متاحة", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    seasons(show, list, names);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "تعذّر تحميل الحلقات", Toast.LENGTH_SHORT).show());
            }
        }).start();
    }

    private void seasons(Movie show, org.json.JSONArray list, List<String> names) {
        List<Integer> seasons = new ArrayList<>();
        for (int i = 0; i < list.length(); i++) {
            int season = list.optJSONObject(i).optInt("season");
            if (!seasons.contains(season)) seasons.add(season);
        }
        Collections.sort(seasons);
        if (seasons.size() < 2) {
            chapters(show, list, names, seasons.get(0), false);
            return;
        }
        String[] labels = new String[seasons.size()];
        for (int i = 0; i < labels.length; i++) labels[i] = "الموسم " + seasons.get(i);
        new android.app.AlertDialog.Builder(this, R.style.CinemaDialog)
                .setTitle(show.title + " • اختر الموسم")
                .setItems(labels, (d, i) -> chapters(show, list, names, seasons.get(i), true))
                .show();
    }

    private void chapters(Movie show, org.json.JSONArray list, List<String> names,
                          int season, boolean many) {
        List<Integer> indexes = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < list.length(); i++) {
            if (list.optJSONObject(i).optInt("season") == season) {
                indexes.add(i);
                labels.add(names.get(i));
            }
        }
        android.app.AlertDialog.Builder dialog =
                new android.app.AlertDialog.Builder(this, R.style.CinemaDialog)
                .setTitle(show.title + " • الموسم " + season)
                .setItems(labels.toArray(new String[0]), (d, i) -> {
                    org.json.JSONObject episode = list.optJSONObject(indexes.get(i));
                    startActivity(new Intent(this, PlayerActivity.class)
                            .putExtra("url", episode.optString("url"))
                            .putExtra("title", episode.optString("title"))
                            .putExtra("poster", show.poster)
                            .putExtra("playlist", list.toString()));
                });
        if (many) dialog.setNegativeButton("المواسم", (d, w) -> seasons(show, list, names));
        dialog.show();
    }

    // صور الحلقات وأسماؤها من TMDB
    private void addDetails(Movie show, org.json.JSONArray list, List<String> names) {
        Map<Integer, org.json.JSONArray> seasons = new HashMap<>();
        for (int i = 0; i < list.length(); i++) {
            org.json.JSONObject episode = list.optJSONObject(i);
            int season = episode.optInt("season");
            if (!seasons.containsKey(season)) {
                org.json.JSONArray found = new org.json.JSONArray();
                try (InputStream in = new URL("https://api.themoviedb.org/3/tv/" + show.id + "/season/" + season
                        + "?language=ar&api_key=" + KEY).openStream()) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buffer = new byte[8192];
                    int n;
                    while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                    org.json.JSONArray read = new org.json.JSONObject(out.toString("UTF-8")).optJSONArray("episodes");
                    if (read != null) found = read;
                } catch (Exception ignored) {
                }
                seasons.put(season, found);
            }
            org.json.JSONArray details = seasons.get(season);
            for (int j = 0; j < details.length(); j++) {
                org.json.JSONObject info = details.optJSONObject(j);
                if (info.optInt("episode_number") != episode.optInt("episode")) continue;
                try {
                    String title = "الحلقة " + episode.optInt("episode") + "  •  " + info.optString("name");
                    episode.put("title", title);
                    if (!info.isNull("still_path")) {
                        episode.put("poster", "https://image.tmdb.org/t/p/w300" + info.optString("still_path"));
                    }
                    names.set(i, "الموسم " + season + "  •  " + title);
                } catch (org.json.JSONException ignored) {
                }
                break;
            }
        }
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
            info.setBackground(shape(0x73000000, false));
            info.setPadding(dp(20), dp(12), dp(20), dp(14));
            FrameLayout.LayoutParams box = new FrameLayout.LayoutParams(width * 45 / 100, -2, Gravity.RIGHT | Gravity.BOTTOM);
            box.setMargins(0, 0, dp(28), dp(8));
            view.addView(info, box);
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
                            + (date.length() >= 4 ? "   " + date.substring(0, 4) : "")
                            + (next.series ? "   مسلسل   " : "   فيلم   ") + next.genres.replace("|", "، ");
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

    // تتحدث الصورة الكبيرة بعد الوقوف على البطاقة قليلاً
    private void preview(Movie movie) {
        if (pending != null) handler.removeCallbacks(pending);
        pending = () -> {
            if (hero.movie != movie) hero.bind(movie);
        };
        handler.postDelayed(pending, 300);
    }

    private void details(Movie movie) {
        if (movie == null) return;
        android.app.Dialog dialog = new android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        Banner banner = new Banner();
        banner.story.setMaxLines(6);
        TextView watch = pill(movie.unavailable ? "غير متوفر حالياً"
                : movie.series ? "▶  الحلقات" : "▶  شاهد الآن", movie.unavailable ? 0xFF333333 : RED, v -> {
            if (movie.unavailable) return;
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

    private interface Fill {
        void accept(String heading, List<Movie> found);
    }

    // البحث بالعربي والإنجليزي: أسماء المكتبة مع بحث TMDB
    private void search() {
        android.app.Dialog dialog = new android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        box.setPadding(dp(48), dp(24), dp(48), 0);
        box.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF2A0508, 0xFF000000, 0xFF000000}));
        box.addView(label("البحث", 26, Color.WHITE));
        EditText input = new EditText(this);
        input.setHint("⌕   اسم الفيلم أو المسلسل، بالعربي أو الإنجليزي");
        input.setTextSize(20);
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(0x99FFFFFF);
        input.setSingleLine(true);
        input.setBackground(shape(0x33FFFFFF, false));
        input.setOnFocusChangeListener((v, focused) -> v.setBackground(shape(0x33FFFFFF, focused)));
        input.setPadding(dp(24), dp(14), dp(24), dp(14));
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
                | android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-1, -2);
        ip.topMargin = dp(12);
        box.addView(input, ip);
        TextView status = label("", 16, Color.LTGRAY);
        status.setPadding(0, dp(14), 0, 0);
        box.addView(status);
        ScrollView scroll = new ScrollView(this);
        LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        results.setClipChildren(false);
        results.setPadding(dp(8), dp(6), dp(8), dp(40));
        scroll.addView(results);
        box.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        int columns = Math.max(3, (getResources().getDisplayMetrics().widthPixels - dp(112)) / dp(128));

        Fill fill = (heading, found) -> {
            status.setText(heading);
            results.removeAllViews();
            results.setTag(null);
            if (!found.isEmpty()) gridRows(results, found, columns, 0);
        };
        Runnable suggest = () -> fill.accept("مقترحات لك", new ArrayList<>(all.subList(0, Math.min(24, all.size()))));
        suggest.run();
        Runnable[] waiting = {null};
        input.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence c, int a, int b, int d) {
            }

            @Override
            public void onTextChanged(CharSequence c, int a, int b, int d) {
            }

            @Override
            public void afterTextChanged(android.text.Editable text) {
                String typed = text.toString().trim();
                String query = normalize(typed);
                handler.removeCallbacks(waiting[0]);
                if (query.length() < 2) {
                    suggest.run();
                    return;
                }
                List<Movie> found = new ArrayList<>();
                for (Movie movie : all) {
                    if (movie.words.contains(query)) found.add(movie);
                }
                fill.accept("جارٍ البحث...", found);
                waiting[0] = () -> new Thread(() -> {
                    Set<String> ids = new HashSet<>();
                    try {
                        org.json.JSONArray answer = new org.json.JSONObject(fetch(
                                "https://api.themoviedb.org/3/search/multi?language=ar&api_key=" + KEY
                                + "&query=" + java.net.URLEncoder.encode(typed, "UTF-8"))).optJSONArray("results");
                        for (int i = 0; answer != null && i < answer.length(); i++) {
                            org.json.JSONObject item = answer.optJSONObject(i);
                            ids.add("tv".equals(item.optString("media_type")) + item.optString("id"));
                        }
                    } catch (Exception ignored) {
                    }
                    runOnUiThread(() -> {
                        if (!dialog.isShowing() || !text.toString().trim().equals(typed)) return;
                        for (Movie movie : all) {
                            if (ids.contains(movie.series + movie.id) && !found.contains(movie)) found.add(movie);
                        }
                        fill.accept(found.isEmpty() ? "لا توجد نتائج" : "النتائج: " + found.size(), found);
                    });
                }).start();
                handler.postDelayed(waiting[0], 500);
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
