
package com.cinemaplus.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import org.json.*;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.regex.*;

public class MovieDetailsActivity extends Activity {

    private static final String SITE = "https://ffrrx-2000.github.io/cinema-plas-bot/";
    private static final String TMDB_KEY = "06f120992cfacd7c118f6e7086d23544";
    private static final String IMG = "https://image.tmdb.org/t/p/";
    private static final int BG = Color.BLACK;
    private static final int RED = Color.rgb(229, 9, 20);

    private String id, mux;
    private String title = "Cinema Plus", poster = "", backdrop = "", year = "", rating = "";
    private final StringBuilder webJs = new StringBuilder();
    private LinearLayout page;
    private boolean historyPending;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        id = getIntent().getStringExtra("tmdb");
        mux = getIntent().getStringExtra("mux");

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        page = column();
        page.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        page.setPadding(0, 0, 0, dp(32));
        scroll.addView(page);
        setContentView(scroll);
        load();
    }

    private void load() {
        File saved = new File(getCacheDir(), "movie-" + id + ".json");
        JSONObject cached = null;
        if (saved.exists()) {
            try (InputStream in = new FileInputStream(saved)) {
                cached = new JSONObject(read(in));
            } catch (Exception ignored) {
            }
        }
        // معلومات محفوظة: تظهر فوراً. وإلا يظهر هيكل الصفحة
        if (cached != null) show(cached);
        else placeholder();

        boolean shown = cached != null;
        new Thread(() -> {
            try {
                String json = download(
                        "https://api.themoviedb.org/3/movie/" + id + "?api_key=" + TMDB_KEY
                        + "&language=ar&append_to_response=credits,videos,images,release_dates"
                        + "&include_image_language=en,ar,null&include_video_language=ar,en,null");
                JSONObject movie = new JSONObject(json);
                try (OutputStream out = new FileOutputStream(saved)) {
                    out.write(json.getBytes("UTF-8"));
                }
                if (!shown) runOnUiThread(() -> show(movie));
            } catch (Exception e) {
                if (!shown) runOnUiThread(() -> {
                    TextView retry = text("تعذّر جلب المعلومات. اضغط للمحاولة مرة أخرى", 15, Color.WHITE);
                    retry.setOnClickListener(v -> load());
                    page.addView(retry, margins(-1, -2, 24));
                });
            }
        }).start();
    }

    private void placeholder() {
        page.removeAllViews();
        int width = getResources().getDisplayMetrics().widthPixels;
        page.addView(block(0), new LinearLayout.LayoutParams(-1, width * 14 / 10));
        page.addView(block(5), margins(dp(90), dp(26), 8));
        page.addView(block(5), margins(dp(220), dp(16), 12));
        TextView watch = text("شاهد الآن", 17, Color.WHITE);
        watch.setBackground(round(RED, 30));
        watch.setOnClickListener(v -> play());
        page.addView(watch, margins(dp(140), dp(52), 18));
        for (int i = 0; i < 3; i++) page.addView(block(5), margins(width * 8 / 10, dp(14), 14));
    }

    private View block(int radius) {
        View view = new View(this);
        view.setBackground(round(Color.rgb(26, 26, 26), radius));
        return view;
    }

    private void show(JSONObject m) {
        if (isDestroyed()) return;
        page.removeAllViews();
        title = m.optString("title", title);
        String date = m.optString("release_date");
        year = date.length() >= 4 ? date.substring(0, 4) : "";
        rating = String.format(Locale.US, "%.1f", m.optDouble("vote_average", 0));

        JSONObject images = m.optJSONObject("images");
        String clean = find(images, "posters", "null");
        if (clean.isEmpty()) clean = m.optString("poster_path");
        String logo = find(images, "logos", "en");
        if (logo.isEmpty()) logo = find(images, "logos", "ar");
        poster = IMG + "w780" + clean;
        backdrop = IMG + "w780" + m.optString("backdrop_path");

        if (historyPending) {
            historyPending = false;
            save("watchHistory", null);
        }

        // الصورة الكبيرة مع تدرج وشعار الفيلم
        int width = getResources().getDisplayMetrics().widthPixels;
        FrameLayout hero = new FrameLayout(this);
        hero.addView(image(poster), new FrameLayout.LayoutParams(-1, -1));
        View fade = new View(this);
        fade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.TRANSPARENT, Color.TRANSPARENT, BG}));
        hero.addView(fade, new FrameLayout.LayoutParams(-1, -1));
        View name;
        if (logo.isEmpty()) {
            name = text(title, 30, Color.WHITE);
        } else {
            ImageView logoView = image(IMG + "w500" + logo);
            logoView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            name = logoView;
        }
        FrameLayout.LayoutParams bottom = new FrameLayout.LayoutParams(width * 3 / 4, dp(110), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        hero.addView(name, bottom);
        page.addView(hero, new LinearLayout.LayoutParams(-1, width * 14 / 10));

        TextView imdb = text(rating + "   IMDb", 16, Color.BLACK);
        imdb.setTypeface(Typeface.DEFAULT_BOLD);
        imdb.setPadding(dp(12), dp(3), dp(12), dp(3));
        imdb.setBackground(round(Color.rgb(230, 181, 30), 5));
        page.addView(imdb, margins(-2, -2, 8));

        StringBuilder info = new StringBuilder(year);
        JSONArray genres = m.optJSONArray("genres");
        for (int i = 0; genres != null && i < Math.min(3, genres.length()); i++) {
            info.append(" • ").append(genres.optJSONObject(i).optString("name"));
        }
        int time = m.optInt("runtime");
        if (time > 0) info.append("    ").append(time / 60).append("س ").append(time % 60).append("د");
        page.addView(text(info.toString(), 14, Color.LTGRAY), margins(-1, -2, 10));

        JSONArray videos = list(m.optJSONObject("videos"), "results");

        // صف الأزرار بنفس ترتيب الصفحة الحالية
        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER);
        Icon heart = new Icon(Icon.HEART);
        actions.addView(action(heart, "أعجبني", v -> {
            if (heart.filled) {
                remove("favorites");
                heart.outline();
            } else {
                save("favorites", "تمت الإضافة إلى المفضلة");
                heart.fill(RED);
            }
        }), weight());
        Icon mark = new Icon(Icon.BOOKMARK);
        actions.addView(action(mark, "لاحقاً", v -> {
            if (mark.filled) {
                remove("watchLater");
                mark.outline();
            } else {
                save("watchLater", "تمت الإضافة للمشاهدة لاحقاً");
                mark.fill(Color.WHITE);
            }
        }), weight());
        TextView watch = text("شاهد الآن", 17, Color.WHITE);
        Icon triangle = new Icon(Icon.PLAY);
        triangle.setBounds(0, 0, dp(20), dp(20));
        watch.setCompoundDrawablesRelative(triangle, null, null, null);
        watch.setCompoundDrawablePadding(dp(6));
        watch.setPadding(dp(18), 0, dp(18), 0);
        watch.setTypeface(Typeface.DEFAULT_BOLD);
        watch.setBackground(round(RED, 30));
        watch.setOnClickListener(v -> play());
        actions.addView(watch, new LinearLayout.LayoutParams(dp(140), dp(52)));

        // زر التحميل: التعديل الوحيد في صفحة الفيلم
        actions.addView(action(new Icon(Icon.DOWNLOAD), "تحميل", v -> {
            if (mux == null || mux.trim().isEmpty()) {
                toast("الفيلم غير متوفر للتنزيل");
                return;
            }

            String url = mux.startsWith("http") ? mux
                    : "https://stream.mux.com/" +
                    (mux.contains(".m3u8") ? mux : mux + ".m3u8");

            if (OfflineDownloadStore.exists(this, id)) {
                toast("الفيلم موجود في التنزيلات، احذفه أولاً لتغيير الدقة");
                return;
            }

            if (android.os.Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 7);
            }

            QualityPicker.show(this, url, keys -> {
                try {
                    OfflineDownloadStore.enqueue(this, id, title, poster, url, keys);
                    toast("تمت إضافة الفيلم إلى قائمة التنزيل");
                } catch (Exception e) {
                    toast("تعذّر بدء التنزيل");
                }
            });
        }), weight());

        actions.addView(action(new Icon(Icon.YOUTUBE), "إعلان", v -> {
            if (videos.length() > 0) youtube(videos.optJSONObject(0).optString("key"));
            else toast("لا يوجد إعلان");
        }), weight());
        page.addView(actions, margins(-1, -2, 18));
        TextView toList = text("＋ أضف إلى قائمتي", 14, Color.WHITE);
        toList.setGravity(Gravity.CENTER);
        toList.setPadding(0, dp(10), 0, dp(10));
        toList.setOnClickListener(v -> Lists.add(this, id, title, poster, mux, false));
        page.addView(toList, margins(-1, -2, 4));
        if (cloud() != null) {
            cloud().get().addOnSuccessListener(saved -> {
                if (saved.contains("favorites." + id)) heart.fill(RED);
                if (saved.contains("watchLater." + id)) mark.fill(Color.WHITE);
            });
        }

        // التصنيف العمري والقصة
        LinearLayout story = new LinearLayout(this);
        story.setPadding(dp(20), 0, dp(20), 0);
        String age = "";
        JSONArray releases = list(m.optJSONObject("release_dates"), "results");
        for (int i = 0; i < releases.length(); i++) {
            JSONObject country = releases.optJSONObject(i);
            if (!"US".equals(country.optString("iso_3166_1"))) continue;
            JSONArray dates = list(country, "release_dates");
            for (int j = 0; j < dates.length() && age.isEmpty(); j++) {
                age = dates.optJSONObject(j).optString("certification");
            }
        }
        if (!age.isEmpty()) {
            TextView box = text(age, 14, Color.WHITE);
            box.setPadding(dp(8), dp(4), dp(8), dp(4));
            GradientDrawable border = round(Color.TRANSPARENT, 2);
            border.setStroke(dp(1), Color.WHITE);
            box.setBackground(border);
            story.addView(box, new LinearLayout.LayoutParams(-2, -2));
        }
        TextView overview = text(m.optString("overview", ""), 15, Color.LTGRAY);
        overview.setGravity(Gravity.START);
        overview.setLineSpacing(0, 1.3f);
        overview.setPaddingRelative(dp(12), 0, 0, 0);
        story.addView(overview, new LinearLayout.LayoutParams(0, -2, 1));
        page.addView(story, margins(-1, -2, 20));

        LinearLayout cast = section("الممثلون");
        JSONArray people = list(m.optJSONObject("credits"), "cast");
        for (int i = 0; i < Math.min(12, people.length()); i++) {
            JSONObject p = people.optJSONObject(i);
            LinearLayout item = column();
            ImageView face = image(IMG + "w185" + p.optString("profile_path"));
            face.setBackground(round(Color.DKGRAY, 45));
            face.setClipToOutline(true);
            item.addView(face, new LinearLayout.LayoutParams(dp(82), dp(82)));
            item.addView(text(p.optString("name"), 13, Color.WHITE), margins(dp(90), -2, 6));
            cast.addView(item, gap(dp(94), -2));
        }

        if (videos.length() > 0) {
            LinearLayout trailers = section("الإعلانات");
            for (int i = 0; i < Math.min(5, videos.length()); i++) {
                String key = videos.optJSONObject(i).optString("key");
                ImageView thumb = card("https://img.youtube.com/vi/" + key + "/hqdefault.jpg");
                thumb.setOnClickListener(v -> youtube(key));
                trailers.addView(thumb, gap(dp(250), dp(140)));
            }
        }
        Comments.attach(this, page, id);
        suggestions(section("مقترحات"));
    }

    // مقترحات من مكتبتك نفسها، لذلك كلها قابلة للتشغيل
    private void suggestions(LinearLayout row) {
        new Thread(() -> {
            try {
                Matcher found = Pattern.compile("href=\"movie\\.html\\?tmdb=(\\d+)&(?:amp;)?mux=([A-Za-z0-9_-]+)\"[^>]*>\\s*<img[^>]*?\\ssrc=\"([^\"]+)\"")
                        .matcher(download(SITE + "discover.html"));
                List<String[]> all = new ArrayList<>();
                while (found.find()) {
                    if (!found.group(1).equals(id)) all.add(new String[]{found.group(1), found.group(2), found.group(3)});
                }
                Collections.shuffle(all);
                runOnUiThread(() -> {
                    for (String[] item : all.subList(0, Math.min(12, all.size()))) {
                        ImageView image = card(item[2]);
                        image.setOnClickListener(v -> {
                            startActivityForResult(new Intent(this, MovieDetailsActivity.class)
                                    .putExtra("tmdb", item[0]).putExtra("mux", item[1]), 1);
                        });
                        row.addView(image, gap(dp(130), dp(195)));
                    }
                });
            } catch (Exception ignored) {
            }
        }).start();
    }

    private void play() {
        if (mux == null || mux.trim().isEmpty()) {
            toast("الفيلم غير متوفر للتشغيل");
            return;
        }
        String url = mux.startsWith("http") ? mux
                : "https://stream.mux.com/" + (mux.contains(".m3u8") ? mux : mux + ".m3u8");
        if (poster.isEmpty()) historyPending = true;
        else save("watchHistory", null);
        startActivity(new Intent(this, PlayerActivity.class)
                .putExtra("url", url)
                .putExtra("title", title)
                .putExtra("poster", backdrop)
                .putExtra("playlist", "[]"));
    }

    // يُحفظ في نفس تخزين الموقع، وينفذه MainActivity عند الرجوع
    private void save(String key, String message) {
        try {
            JSONObject movie = new JSONObject().put("id", id).put("title", title)
                    .put("poster", poster).put("backdrop", backdrop)
                    .put("year", year).put("rating", rating)
                    .put("watchedAt", now());
            if (cloud() != null) {
                Map<String, Object> item = new HashMap<>();
                item.put("title", title);
                item.put("poster", poster);
                item.put("mux", mux == null ? "" : mux);
                item.put("at", System.currentTimeMillis());
                cloud().set(Collections.singletonMap(key, Collections.singletonMap(id, item)), SetOptions.merge());
            }
            webJs.append("(function(){var k='").append(key).append("',m=").append(movie)
                    .append(",a=JSON.parse(localStorage.getItem(k))||[];a=a.filter(function(x){return x.id!==m.id;});")
                    .append(key.equals("watchHistory") ? "a.unshift(m);a=a.slice(0,50);" : "a.push(m);")
                    .append("localStorage.setItem(k,JSON.stringify(a));})();");
            setResult(RESULT_OK, new Intent().putExtra("js", webJs.toString()));
            if (message != null) toast(message);
        } catch (JSONException ignored) {
        }
    }

    private DocumentReference cloud() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user == null ? null
                : FirebaseFirestore.getInstance().collection("users").document(user.getUid());
    }

    private void remove(String key) {
        if (cloud() != null) {
            cloud().set(Collections.singletonMap(key,
                    Collections.singletonMap(id, FieldValue.delete())), SetOptions.merge());
        }
        webJs.append("localStorage.setItem('").append(key).append("',JSON.stringify((JSON.parse(localStorage.getItem('")
                .append(key).append("'))||[]).filter(function(x){return x.id!=='").append(id).append("';})));");
        setResult(RESULT_OK, new Intent().putExtra("js", webJs.toString()));
        toast("تمت الإزالة");
    }

    private String now() {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f.format(new Date());
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (data != null && data.getStringExtra("js") != null) {
            webJs.append(data.getStringExtra("js"));
            setResult(RESULT_OK, new Intent().putExtra("js", webJs.toString()));
        }
    }

    private static String download(String address) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        try (InputStream in = c.getInputStream()) {
            return read(in);
        } finally {
            c.disconnect();
        }
    }

    private static String read(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int n;
        while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
        return out.toString("UTF-8");
    }

    private static JSONArray list(JSONObject object, String key) {
        JSONArray array = object == null ? null : object.optJSONArray(key);
        return array == null ? new JSONArray() : array;
    }

    private static String find(JSONObject images, String key, String language) {
        JSONArray array = list(images, key);
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            String path = item.optString("file_path");
            if (language.equals(item.optString("iso_639_1", "null")) && !path.endsWith(".svg")) return path;
        }
        return "";
    }

    private void youtube(String key) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=" + key)));
        } catch (Exception e) {
            toast("تعذّر فتح الإعلان");
        }
    }

    private LinearLayout section(String heading) {
        TextView label = text(heading, 19, Color.WHITE);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setGravity(Gravity.START);
        label.setPadding(dp(20), 0, dp(20), 0);
        page.addView(label, margins(-1, -2, 28));
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        LinearLayout row = new LinearLayout(this);
        row.setPadding(dp(14), 0, dp(14), 0);
        scroll.addView(row);
        page.addView(scroll, margins(-1, -2, 12));
        return row;
    }

    private LinearLayout action(Icon icon, String label, View.OnClickListener click) {
        LinearLayout box = column();
        ImageView picture = new ImageView(this);
        picture.setImageDrawable(icon);
        box.addView(picture, new LinearLayout.LayoutParams(dp(28), dp(28)));
        box.addView(text(label, 12, Color.LTGRAY));
        box.setOnClickListener(click);
        return box;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);
        return layout;
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER);
        return view;
    }

    private ImageView image(String url) {
        ImageView view = new ImageView(this);
        view.setScaleType(ImageView.ScaleType.CENTER_CROP);
        PosterCache.load(this, url, view);
        return view;
    }

    private ImageView card(String url) {
        ImageView view = image(url);
        view.setBackground(round(Color.rgb(26, 26, 26), 10));
        view.setClipToOutline(true);
        return view;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private LinearLayout.LayoutParams margins(int w, int h, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = dp(top);
        return p;
    }

    private LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, -2, 1);
    }

    private LinearLayout.LayoutParams gap(int w, int h) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(dp(6), 0, dp(6), 0);
        return p;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    // أيقونات مرسومة بدقة، لا تحتاج ملفات صور
    private static final class Icon extends Drawable {
        static final int HEART = 0, BOOKMARK = 1, DOWNLOAD = 2, YOUTUBE = 3, PLAY = 4;
        boolean filled;
        private final Path path = new Path();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Icon(int type) {
            paint.setColor(Color.WHITE);
            paint.setStrokeWidth(2f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            paint.setStyle(type >= YOUTUBE ? Paint.Style.FILL : Paint.Style.STROKE);
            if (type == HEART) {
                path.moveTo(12, 20.5f);
                path.cubicTo(5, 15.5f, 2.5f, 12, 2.5f, 8.5f);
                path.cubicTo(2.5f, 5.5f, 4.8f, 3.5f, 7.5f, 3.5f);
                path.cubicTo(9.5f, 3.5f, 11, 4.5f, 12, 6.2f);
                path.cubicTo(13, 4.5f, 14.5f, 3.5f, 16.5f, 3.5f);
                path.cubicTo(19.2f, 3.5f, 21.5f, 5.5f, 21.5f, 8.5f);
                path.cubicTo(21.5f, 12, 19, 15.5f, 12, 20.5f);
                path.close();
            } else if (type == BOOKMARK) {
                path.moveTo(6, 3);
                path.lineTo(18, 3);
                path.lineTo(18, 21);
                path.lineTo(12, 16.5f);
                path.lineTo(6, 21);
                path.close();
            } else if (type == DOWNLOAD) {
                path.moveTo(12, 3);
                path.lineTo(12, 15);
                path.moveTo(7, 10.5f);
                path.lineTo(12, 15.5f);
                path.lineTo(17, 10.5f);
                path.moveTo(3.5f, 16);
                path.lineTo(3.5f, 20.5f);
                path.lineTo(20.5f, 20.5f);
                path.lineTo(20.5f, 16);
            } else if (type == YOUTUBE) {
                path.setFillType(Path.FillType.EVEN_ODD);
                path.addRoundRect(new RectF(1.5f, 4.5f, 22.5f, 19.5f), 4.5f, 4.5f, Path.Direction.CW);
                path.moveTo(9.5f, 8.5f);
                path.lineTo(16, 12);
                path.lineTo(9.5f, 15.5f);
                path.close();
            } else {
                path.moveTo(7, 4.5f);
                path.lineTo(20, 12);
                path.lineTo(7, 19.5f);
                path.close();
            }
        }

        void outline() {
            filled = false;
            paint.setColor(Color.WHITE);
            paint.setStyle(Paint.Style.STROKE);
            invalidateSelf();
        }

        void fill(int color) {
            filled = true;
            paint.setColor(color);
            paint.setStyle(Paint.Style.FILL_AND_STROKE);
            invalidateSelf();
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            canvas.save();
            canvas.translate(b.left, b.top);
            canvas.scale(b.width() / 24f, b.height() / 24f);
            canvas.drawPath(path, paint);
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter filter) {
            paint.setColorFilter(filter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
