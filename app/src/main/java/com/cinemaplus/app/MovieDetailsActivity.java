package com.cinemaplus.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Native movie details screen. Keeps the existing TMDB and Mux URL contract. */
public class MovieDetailsActivity extends Activity {
    private static final String API_KEY = "06f120992cfacd7c118f6e7086d23544";
    private static final String TMDB = "https://api.themoviedb.org/3";
    private static final String IMG = "https://image.tmdb.org/t/p/";
    private static final int BG = Color.rgb(5, 6, 9);
    private static final int PANEL = 0xFF15161C;
    private static final int RED = 0xFFE50914;
    private final ExecutorService executor = Executors.newFixedThreadPool(4);

    private String movieId, muxId, title = "Cinema Plus", backdrop = "", poster = "";
    private TextView playButton;
    private LinearLayout page;
    private FrameLayout hero;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        movieId = getIntent().getStringExtra("tmdb");
        muxId = getIntent().getStringExtra("mux");
        if (movieId == null || movieId.trim().isEmpty()) { finish(); return; }
        buildLoadingUi();
        loadMovie();
    }

    private void buildLoadingUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BG);
        scroll.addView(page);
        TextView loading = text("جاري تحميل معلومات الفيلم…", 17, Color.WHITE, true);
        loading.setGravity(Gravity.CENTER);
        page.addView(loading, new LinearLayout.LayoutParams(-1, dp(260)));
        setContentView(scroll);
    }

    private void loadMovie() {
        executor.execute(() -> {
            try {
                JSONObject data = getJson(TMDB + "/movie/" + movieId + "?api_key=" + API_KEY + "&language=ar");
                JSONObject images = getJson(TMDB + "/movie/" + movieId + "/images?api_key=" + API_KEY);
                JSONObject credits = getJson(TMDB + "/movie/" + movieId + "/credits?api_key=" + API_KEY + "&language=ar");
                JSONArray logos = images.optJSONArray("logos");
                String logoPath = chooseLogo(logos);
                JSONArray posters = images.optJSONArray("posters");
                String cleanPoster = chooseNoLanguagePoster(posters);
                String backdropPath = data.optString("backdrop_path", "");
                String posterPath = cleanPoster.isEmpty() ? data.optString("poster_path", "") : cleanPoster;
                title = data.optString("title", "Cinema Plus");
                backdrop = backdropPath.isEmpty() ? "" : IMG + "original" + backdropPath;
                poster = posterPath.isEmpty() ? backdrop : IMG + "original" + posterPath;
                String logoUrl = logoPath.isEmpty() ? "" : IMG + "original" + logoPath;
                JSONArray cast = credits.optJSONArray("cast");
                JSONObject finalData = data;
                runOnUiThread(() -> render(finalData, logoUrl, cast));
            } catch (Exception e) {
                runOnUiThread(() -> {
                    page.removeAllViews();
                    TextView error = text("تعذر تحميل معلومات الفيلم. تحقق من اتصال الإنترنت.", 16, Color.WHITE, true);
                    error.setGravity(Gravity.CENTER);
                    page.addView(error, new LinearLayout.LayoutParams(-1, dp(240)));
                });
            }
        });
    }

    private String chooseLogo(JSONArray logos) {
        if (logos == null) return "";
        String fallback = "";
        for (int i = 0; i < logos.length(); i++) {
            JSONObject item = logos.optJSONObject(i);
            if (item == null) continue;
            String path = item.optString("file_path", "");
            if (path.isEmpty()) continue;
            if (fallback.isEmpty()) fallback = path;
            if ("en".equals(item.optString("iso_639_1"))) return path;
        }
        return fallback;
    }

    private String chooseNoLanguagePoster(JSONArray posters) {
        if (posters == null) return "";
        for (int i = 0; i < posters.length(); i++) {
            JSONObject item = posters.optJSONObject(i);
            if (item != null && item.isNull("iso_639_1")) return item.optString("file_path", "");
        }
        return "";
    }

    private void render(JSONObject data, String logoUrl, JSONArray cast) {
        page.removeAllViews();
        hero = new FrameLayout(this);
        hero.setBackgroundColor(0xFF10131A);
        ImageView background = new ImageView(this);
        background.setScaleType(ImageView.ScaleType.CENTER_CROP);
        hero.addView(background, new FrameLayout.LayoutParams(-1, dp(410)));
        loadImage(backdrop, background, false);
        View shade = new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x22000000, 0x22000000, 0xFF050609}));
        hero.addView(shade, new FrameLayout.LayoutParams(-1, dp(410)));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(18), dp(12), dp(18), 0);
        TextView back = circleButton("‹");
        back.setOnClickListener(v -> finish());
        top.addView(back, new LinearLayout.LayoutParams(dp(46), dp(46)));
        View spacer = new View(this);
        top.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1));
        TextView share = circleButton("↗");
        top.addView(share, new LinearLayout.LayoutParams(dp(46), dp(46)));
        TextView favorite = circleButton("♡");
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(dp(46), dp(46)); fp.leftMargin = dp(10);
        top.addView(favorite, fp);
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-1, dp(68), Gravity.TOP);
        hero.addView(top, tp);

        ImageView logo = new ImageView(this);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(210), dp(100), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = dp(20);
        hero.addView(logo, lp);
        if (!logoUrl.isEmpty()) loadImage(logoUrl, logo, true);
        else logo.setVisibility(View.GONE);
        page.addView(hero, new LinearLayout.LayoutParams(-1, dp(410)));

        LinearLayout meta = new LinearLayout(this);
        meta.setGravity(Gravity.CENTER);
        meta.setPadding(dp(12), dp(12), dp(12), dp(16));
        String rating = String.format(java.util.Locale.US, "★  %.1f/10", data.optDouble("vote_average", 0));
        meta.addView(text(rating, 17, 0xFFFFC400, true), weightParams());
        meta.addView(text("IMDb", 16, 0xFFFFC400, true), weightParams());
        meta.addView(text(runtime(data.optInt("runtime", 0)), 15, Color.WHITE, true), weightParams());
        meta.addView(text("اللغة الأصلية", 14, 0xFFDDDDDD, false), weightParams());
        page.addView(meta);

        playButton = text("▶   مشاهدة الآن", 20, Color.WHITE, true);
        playButton.setGravity(Gravity.CENTER);
        playButton.setBackground(round(RED, 32));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(58));
        bp.setMargins(dp(22), dp(4), dp(22), dp(22));
        page.addView(playButton, bp);
        playButton.setOnClickListener(v -> playMovie());
        if (muxId == null || muxId.trim().isEmpty() || "null".equals(muxId)) {
            playButton.setAlpha(0.55f);
            playButton.setText("▶   لا يتوفر رابط تشغيل");
            playButton.setOnClickListener(null);
        }

        addSectionTitle("قصة الفيلم");
        TextView overview = text(data.optString("overview", "لا تتوفر قصة لهذا الفيلم حالياً."), 16, 0xFFE8E8EA, false);
        overview.setPadding(dp(20), dp(18), dp(20), dp(18));
        overview.setBackground(round(PANEL, 22));
        LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(-1, -2);
        op.setMargins(dp(18), 0, dp(18), dp(10));
        page.addView(overview, op);

        LinearLayout facts = new LinearLayout(this);
        facts.setGravity(Gravity.CENTER);
        facts.setPadding(dp(8), dp(16), dp(8), dp(16));
        facts.setBackground(round(PANEL, 20));
        JSONArray genres = data.optJSONArray("genres");
        String genre = genres != null && genres.length() > 0 ? genres.optJSONObject(0).optString("name", "—") : "—";
        String date = data.optString("release_date", "");
        String year = date.length() >= 4 ? date.substring(0,4) : "—";
        facts.addView(text("التصنيف\n" + genre, 14, Color.WHITE, true), weightParams());
        facts.addView(text("السنة\n" + year, 14, Color.WHITE, true), weightParams());
        facts.addView(text("المدة\n" + runtime(data.optInt("runtime", 0)), 14, Color.WHITE, true), weightParams());
        LinearLayout.LayoutParams factsP = new LinearLayout.LayoutParams(-1, -2);
        factsP.setMargins(dp(18), dp(8), dp(18), dp(10));
        page.addView(facts, factsP);

        if (cast != null && cast.length() > 0) {
            addSectionTitle("طاقم العمل");
            HorizontalScrollView hsv = new HorizontalScrollView(this);
            hsv.setHorizontalScrollBarEnabled(false);
            LinearLayout row = new LinearLayout(this);
            row.setPadding(dp(14), dp(4), dp(14), dp(8));
            for (int i = 0; i < Math.min(10, cast.length()); i++) {
                JSONObject person = cast.optJSONObject(i);
                if (person == null) continue;
                LinearLayout item = new LinearLayout(this);
                item.setOrientation(LinearLayout.VERTICAL);
                item.setGravity(Gravity.CENTER);
                ImageView avatar = new ImageView(this);
                avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
                avatar.setBackground(round(PANEL, 12));
                LinearLayout.LayoutParams aip = new LinearLayout.LayoutParams(dp(92), dp(112));
                item.addView(avatar, aip);
                String profile = person.optString("profile_path", "");
                if (!profile.isEmpty()) loadImage(IMG + "w185" + profile, avatar, false);
                TextView name = text(person.optString("name", ""), 12, Color.WHITE, true);
                name.setGravity(Gravity.CENTER);
                name.setMaxWidth(dp(100));
                item.addView(name, new LinearLayout.LayoutParams(dp(100), -2));
                LinearLayout.LayoutParams itemP = new LinearLayout.LayoutParams(-2, -2);
                itemP.setMargins(dp(5), 0, dp(5), 0);
                row.addView(item, itemP);
            }
            hsv.addView(row);
            page.addView(hsv);
        }
        page.addView(new View(this), new LinearLayout.LayoutParams(1, dp(24)));
    }

    private void playMovie() {
        if (muxId == null || muxId.trim().isEmpty()) return;
        String url = muxId.startsWith("http://") || muxId.startsWith("https://")
                ? muxId : "https://stream.mux.com/" + muxId.replaceAll("\\.m3u8$", "") + ".m3u8";
        Intent intent = new Intent(this, PlayerActivity.class);
        intent.putExtra("url", url);
        intent.putExtra("title", title);
        intent.putExtra("poster", backdrop.isEmpty() ? poster : backdrop);
        intent.putExtra("playlist", "[]");
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private JSONObject getJson(String address) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(12000);
        connection.setReadTimeout(12000);
        connection.setRequestProperty("Accept", "application/json");
        try (InputStream input = connection.getInputStream()) {
            byte[] bytes = new byte[16384];
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            int n; while ((n = input.read(bytes)) > 0) out.write(bytes, 0, n);
            return new JSONObject(out.toString("UTF-8"));
        } finally { connection.disconnect(); }
    }

    private void loadImage(String address, ImageView target, boolean contain) {
        if (address == null || address.isEmpty()) return;
        executor.execute(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
                c.setConnectTimeout(10000); c.setReadTimeout(10000);
                Bitmap bitmap;
                try (InputStream in = c.getInputStream()) { bitmap = BitmapFactory.decodeStream(in); }
                finally { c.disconnect(); }
                if (bitmap != null) runOnUiThread(() -> {
                    target.setImageBitmap(bitmap);
                    if (contain) target.setScaleType(ImageView.ScaleType.FIT_CENTER);
                });
            } catch (Exception ignored) { }
        });
    }

    private void addSectionTitle(String value) {
        TextView heading = text("▌ " + value, 19, Color.WHITE, true);
        heading.setPadding(dp(20), dp(14), dp(20), dp(12));
        page.addView(heading);
    }
    private TextView circleButton(String value) {
        TextView v = text(value, 27, Color.WHITE, true);
        v.setGravity(Gravity.CENTER);
        v.setBackground(round(0x990A0B10, 40));
        return v;
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(value); v.setTextSize(size); v.setTextColor(color);
        v.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }
    private LinearLayout.LayoutParams weightParams() { return new LinearLayout.LayoutParams(0, -2, 1); }
    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private String runtime(int minutes) {
        if (minutes <= 0) return "—";
        int h = minutes / 60, m = minutes % 60;
        return h > 0 ? h + "س " + (m > 0 ? m + "د" : "") : minutes + " دقيقة";
    }
    private int dp(int value) { return (int)(value * getResources().getDisplayMetrics().density + 0.5f); }

    @Override protected void onDestroy() { executor.shutdownNow(); super.onDestroy(); }
}
