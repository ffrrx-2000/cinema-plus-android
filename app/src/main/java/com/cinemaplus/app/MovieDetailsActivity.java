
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
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MovieDetailsActivity extends Activity {

    private static final String API_KEY = "06f120992cfacd7c118f6e7086d23544";
    private static final String TMDB = "https://api.themoviedb.org/3";
    private static final String IMG = "https://image.tmdb.org/t/p/";

    private static final int BG = 0xFF08090D;
    private static final int CARD = 0xFF171922;
    private static final int CARD_LIGHT = 0xFF20232D;
    private static final int RED = 0xFFE50914;
    private static final int MUTED = 0xFF9A9DA8;

    private final ExecutorService executor =
            Executors.newFixedThreadPool(4);

    private String movieId;
    private String muxId;
    private String title = "Cinema Plus";
    private String backdrop = "";
    private String poster = "";

    private LinearLayout page;
    private TextView playButton;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        );

        movieId = getIntent().getStringExtra("tmdb");
        muxId = getIntent().getStringExtra("mux");

        if (movieId == null || movieId.trim().isEmpty()) {
            finish();
            return;
        }

        buildLayout();
        loadMovie();
    }

    private void buildLayout() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        scroll.setVerticalScrollBarEnabled(false);

        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BG);

        scroll.addView(page);
        setContentView(scroll);

        TextView loading = text(
                "جاري تحميل تفاصيل الفيلم...",
                16, Color.WHITE, true
        );
        loading.setGravity(Gravity.CENTER);

        page.addView(
                loading,
                new LinearLayout.LayoutParams(-1, dp(300))
        );
    }

    private void loadMovie() {
        executor.execute(() -> {
            try {
                JSONObject data = getJson(
                        TMDB + "/movie/" + movieId
                                + "?api_key=" + API_KEY
                                + "&language=ar"
                );

                JSONObject images = getJson(
                        TMDB + "/movie/" + movieId
                                + "/images?api_key=" + API_KEY
                );

                JSONObject credits = getJson(
                        TMDB + "/movie/" + movieId
                                + "/credits?api_key=" + API_KEY
                                + "&language=ar"
                );

                String logoPath = chooseLogo(
                        images.optJSONArray("logos")
                );

                String backdropPath =
                        data.optString("backdrop_path", "");

                String posterPath =
                        data.optString("poster_path", "");

                title = data.optString("title", "Cinema Plus");

                backdrop = backdropPath.isEmpty()
                        ? ""
                        : IMG + "original" + backdropPath;

                poster = posterPath.isEmpty()
                        ? backdrop
                        : IMG + "original" + posterPath;

                String logoUrl = logoPath.isEmpty()
                        ? ""
                        : IMG + "original" + logoPath;

                JSONArray cast = credits.optJSONArray("cast");

                runOnUiThread(() ->
                        render(data, logoUrl, cast)
                );

            } catch (Exception e) {
                runOnUiThread(() -> {
                    page.removeAllViews();

                    TextView error = text(
                            "تعذر تحميل معلومات الفيلم. تحقق من اتصال الإنترنت.",
                            16, Color.WHITE, true
                    );

                    error.setGravity(Gravity.CENTER);

                    page.addView(
                            error,
                            new LinearLayout.LayoutParams(-1, dp(250))
                    );
                });
            }
        });
    }

    private void render(
            JSONObject data,
            String logoUrl,
            JSONArray cast
    ) {
        page.removeAllViews();

        // شريط التنقل
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(18), dp(12), dp(18), dp(12));

        TextView back = circleButton("‹");
        toolbar.addView(back, new LinearLayout.LayoutParams(
                dp(44), dp(44)
        ));
        back.setOnClickListener(v -> finish());

        TextView toolbarTitle = text(
                "تفاصيل الفيلم",
                17, Color.WHITE, true
        );
        toolbarTitle.setGravity(Gravity.CENTER);

        LinearLayout.LayoutParams titleParams =
                new LinearLayout.LayoutParams(0, -1, 1);

        toolbar.addView(toolbarTitle, titleParams);

        TextView favorite = circleButton("♡");
        toolbar.addView(favorite, new LinearLayout.LayoutParams(
                dp(44), dp(44)
        ));

        page.addView(toolbar);

        // الصورة السينمائية الرئيسية
        FrameLayout imageContainer = new FrameLayout(this);
        imageContainer.setBackgroundColor(Color.BLACK);

        ImageView background = new ImageView(this);
        background.setScaleType(ImageView.ScaleType.FIT_CENTER);

        FrameLayout.LayoutParams imageParams =
                new FrameLayout.LayoutParams(
                        -1, dp(245), Gravity.CENTER
                );

        imageContainer.addView(background, imageParams);

        if (!backdrop.isEmpty()) {
            loadImage(backdrop, background, true);
        } else if (!poster.isEmpty()) {
            loadImage(poster, background, true);
        }

        LinearLayout.LayoutParams imageContainerParams =
                new LinearLayout.LayoutParams(-1, dp(245));

        imageContainerParams.setMargins(
                dp(12), dp(4), dp(12), dp(8)
        );

        imageContainer.setBackground(round(Color.BLACK, 18));
        page.addView(imageContainer, imageContainerParams);

        // شعار الفيلم
        if (!logoUrl.isEmpty()) {
            ImageView logo = new ImageView(this);
            logo.setScaleType(ImageView.ScaleType.FIT_CENTER);

            LinearLayout.LayoutParams logoParams =
                    new LinearLayout.LayoutParams(
                            -1, dp(95)
                    );

            logoParams.setMargins(
                    dp(35), dp(8), dp(35), dp(8)
            );

            page.addView(logo, logoParams);
            loadImage(logoUrl, logo, true);

        } else {
            TextView movieTitle = text(
                    title, 23, Color.WHITE, true
            );
            movieTitle.setGravity(Gravity.CENTER);

            movieTitle.setPadding(
                    dp(15), dp(12), dp(15), dp(12)
            );

            page.addView(movieTitle);
        }

        // التقييم والمعلومات الأساسية
        LinearLayout ratingCard = new LinearLayout(this);
        ratingCard.setGravity(Gravity.CENTER);
        ratingCard.setOrientation(LinearLayout.HORIZONTAL);
        ratingCard.setBackground(round(CARD, 16));
        ratingCard.setPadding(
                dp(8), dp(17), dp(8), dp(17)
        );

        double vote = data.optDouble("vote_average", 0);

        addInfoItem(
                ratingCard,
                "★ " + String.format(
                        java.util.Locale.US, "%.1f", vote
                ),
                "التقييم",
                0xFFFFC400
        );

        addInfoItem(
                ratingCard,
                runtime(data.optInt("runtime", 0)),
                "المدة",
                Color.WHITE
        );

        String releaseDate =
                data.optString("release_date", "");

        String year = releaseDate.length() >= 4
                ? releaseDate.substring(0, 4)
                : "—";

        addInfoItem(
                ratingCard,
                year,
                "سنة الإنتاج",
                Color.WHITE
        );

        LinearLayout.LayoutParams ratingParams =
                new LinearLayout.LayoutParams(-1, -2);

        ratingParams.setMargins(
                dp(16), dp(10), dp(16), dp(14)
        );

        page.addView(ratingCard, ratingParams);

        // زر المشاهدة
        playButton = text(
                "▶    مشاهدة الفيلم الآن",
                18, Color.WHITE, true
        );

        playButton.setGravity(Gravity.CENTER);
        playButton.setBackground(round(RED, 14));

        LinearLayout.LayoutParams playParams =
                new LinearLayout.LayoutParams(-1, dp(58));

        playParams.setMargins(
                dp(18), dp(2), dp(18), dp(20)
        );

        page.addView(playButton, playParams);

        playButton.setOnClickListener(v -> playMovie());

        if (muxId == null
                || muxId.trim().isEmpty()
                || "null".equals(muxId)) {

            playButton.setAlpha(0.55f);
            playButton.setText("رابط المشاهدة غير متوفر");
            playButton.setOnClickListener(null);
        }

        // قصة الفيلم
        addSectionTitle("قصة الفيلم");

        LinearLayout storyCard = new LinearLayout(this);
        storyCard.setOrientation(LinearLayout.VERTICAL);
        storyCard.setBackground(round(CARD, 16));
        storyCard.setPadding(
                dp(17), dp(17), dp(17), dp(17)
        );

        TextView overview = text(
                data.optString(
                        "overview",
                        "لا تتوفر قصة لهذا الفيلم حالياً."
                ),
                15, 0xFFE5E6EB, false
        );

        overview.setGravity(
                Gravity.RIGHT | Gravity.CENTER_VERTICAL
        );

        overview.setLineSpacing(dp(5), 1f);
        storyCard.addView(overview);

        LinearLayout.LayoutParams storyParams =
                new LinearLayout.LayoutParams(-1, -2);

        storyParams.setMargins(
                dp(16), 0, dp(16), dp(16)
        );

        page.addView(storyCard, storyParams);

        // معلومات الفيلم
        addSectionTitle("معلومات الفيلم");

        LinearLayout facts = new LinearLayout(this);
        facts.setOrientation(LinearLayout.VERTICAL);
        facts.setBackground(round(CARD, 16));
        facts.setPadding(dp(15), dp(8), dp(15), dp(8));

        JSONArray genres = data.optJSONArray("genres");

        String genre = "غير محدد";

        if (genres != null && genres.length() > 0) {
            JSONObject firstGenre = genres.optJSONObject(0);

            if (firstGenre != null) {
                genre = firstGenre.optString(
                        "name", "غير محدد"
                );
            }
        }

        addFact(facts, "التصنيف", genre);
        addFact(facts, "تاريخ الإصدار",
                releaseDate.isEmpty() ? "غير محدد" : releaseDate);
        addFact(facts, "اللغة الأصلية",
                data.optString("original_language", "—"));
        addFact(facts, "اسم الفيلم", title);

        LinearLayout.LayoutParams factsParams =
                new LinearLayout.LayoutParams(-1, -2);

        factsParams.setMargins(
                dp(16), 0, dp(16), dp(16)
        );

        page.addView(facts, factsParams);

        // طاقم العمل
        if (cast != null && cast.length() > 0) {
            addSectionTitle("طاقم العمل");

            HorizontalScrollView horizontal =
                    new HorizontalScrollView(this);

            horizontal.setHorizontalScrollBarEnabled(false);
            horizontal.setClipToPadding(false);

            LinearLayout castRow = new LinearLayout(this);
            castRow.setPadding(
                    dp(14), dp(4), dp(14), dp(14)
            );

            for (int i = 0;
                 i < Math.min(12, cast.length());
                 i++) {

                JSONObject person = cast.optJSONObject(i);

                if (person == null) continue;

                LinearLayout personCard =
                        new LinearLayout(this);

                personCard.setOrientation(
                        LinearLayout.VERTICAL
                );

                personCard.setGravity(Gravity.CENTER);
                personCard.setBackground(round(CARD, 14));
                personCard.setPadding(
                        dp(7), dp(7), dp(7), dp(9)
                );

                ImageView avatar = new ImageView(this);
                avatar.setScaleType(
                        ImageView.ScaleType.CENTER_CROP
                );

                avatar.setBackground(round(CARD_LIGHT, 12));

                personCard.addView(
                        avatar,
                        new LinearLayout.LayoutParams(
                                dp(88), dp(105)
                        )
                );

                String profile =
                        person.optString("profile_path", "");

                if (!profile.isEmpty()) {
                    loadImage(
                            IMG + "w185" + profile,
                            avatar,
                            false
                    );
                }

                TextView name = text(
                        person.optString("name", ""),
                        12, Color.WHITE, true
                );

                name.setGravity(Gravity.CENTER);
                name.setMaxWidth(dp(100));
                name.setMaxLines(2);

                LinearLayout.LayoutParams nameParams =
                        new LinearLayout.LayoutParams(
                                dp(100), dp(38)
                        );

                nameParams.topMargin = dp(6);

                personCard.addView(name, nameParams);

                LinearLayout.LayoutParams personParams =
                        new LinearLayout.LayoutParams(
                                -2, -2
                        );

                personParams.setMargins(
                        dp(5), 0, dp(5), 0
                );

                castRow.addView(personCard, personParams);
            }

            horizontal.addView(castRow);
            page.addView(horizontal);
        }

        page.addView(
                new View(this),
                new LinearLayout.LayoutParams(1, dp(25))
        );
    }

    private void addInfoItem(
            LinearLayout parent,
            String value,
            String label,
            int valueColor
    ) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);

        TextView main = text(
                value, 15, valueColor, true
        );
        main.setGravity(Gravity.CENTER);

        TextView sub = text(
                label, 11, MUTED, false
        );
        sub.setGravity(Gravity.CENTER);

        item.addView(main);
        item.addView(sub);

        parent.addView(
                item,
                new LinearLayout.LayoutParams(0, -2, 1)
        );
    }

    private void addFact(
            LinearLayout parent,
            String label,
            String value
    ) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(12), 0, dp(12));

        TextView labelView = text(
                label, 13, MUTED, false
        );

        TextView valueView = text(
                value, 14, Color.WHITE, true
        );

        valueView.setGravity(
                Gravity.RIGHT | Gravity.CENTER_VERTICAL
        );

        row.addView(
                labelView,
                new LinearLayout.LayoutParams(0, -2, 1)
        );

        row.addView(
                valueView,
                new LinearLayout.LayoutParams(0, -2, 1)
        );

        parent.addView(row);

        View divider = new View(this);
        divider.setBackgroundColor(0xFF292C36);

        parent.addView(
                divider,
                new LinearLayout.LayoutParams(-1, dp(1))
        );
    }

    private void addSectionTitle(String value) {
        TextView heading = text(
                value, 18, Color.WHITE, true
        );

        heading.setGravity(
                Gravity.RIGHT | Gravity.CENTER_VERTICAL
        );

        heading.setPadding(
                dp(19), dp(13), dp(19), dp(11)
        );

        page.addView(heading);
    }

    private void playMovie() {
        if (muxId == null || muxId.trim().isEmpty()) {
            return;
        }

        String url = muxId.startsWith("http://")
                || muxId.startsWith("https://")
                ? muxId
                : "https://stream.mux.com/"
                + muxId.replaceAll("\\.m3u8$", "")
                + ".m3u8";

        Intent intent = new Intent(
                this, PlayerActivity.class
        );

        intent.putExtra("url", url);
        intent.putExtra("title", title);
        intent.putExtra(
                "poster",
                backdrop.isEmpty() ? poster : backdrop
        );
        intent.putExtra("playlist", "[]");

        startActivity(intent);

        overridePendingTransition(
                android.R.anim.fade_in,
                android.R.anim.fade_out
        );
    }

    private String chooseLogo(JSONArray logos) {
        if (logos == null) return "";

        String fallback = "";

        for (int i = 0; i < logos.length(); i++) {
            JSONObject item = logos.optJSONObject(i);

            if (item == null) continue;

            String path = item.optString("file_path", "");

            if (path.isEmpty()) continue;

            if (fallback.isEmpty()) {
                fallback = path;
            }

            if ("en".equals(
                    item.optString("iso_639_1")
            )) {
                return path;
            }
        }

        return fallback;
    }

    private JSONObject getJson(String address)
            throws Exception {

        HttpURLConnection connection =
                (HttpURLConnection)
                        new URL(address).openConnection();

        connection.setConnectTimeout(12000);
        connection.setReadTimeout(12000);
        connection.setRequestProperty(
                "Accept", "application/json"
        );

        try (InputStream input =
                     connection.getInputStream()) {

            byte[] bytes = new byte[16384];

            java.io.ByteArrayOutputStream output =
                    new java.io.ByteArrayOutputStream();

            int count;

            while ((count = input.read(bytes)) > 0) {
                output.write(bytes, 0, count);
            }

            return new JSONObject(
                    output.toString("UTF-8")
            );

        } finally {
            connection.disconnect();
        }
    }

    private void loadImage(
            String address,
            ImageView target,
            boolean contain
    ) {
        if (address == null || address.isEmpty()) {
            return;
        }

        executor.execute(() -> {
            try {
                HttpURLConnection connection =
                        (HttpURLConnection)
                                new URL(address).openConnection();

                connection.setConnectTimeout(10000);
                connection.setReadTimeout(10000);

                Bitmap bitmap;

                try (InputStream input =
                             connection.getInputStream()) {

                    bitmap = BitmapFactory.decodeStream(input);

                } finally {
                    connection.disconnect();
                }

                if (bitmap != null) {
                    runOnUiThread(() -> {
                        target.setImageBitmap(bitmap);

                        if (contain) {
                            target.setScaleType(
                                    ImageView.ScaleType.FIT_CENTER
                            );
                        }
                    });
                }

            } catch (Exception ignored) {
            }
        });
    }

    private TextView circleButton(String value) {
        TextView button = text(
                value, 27, Color.WHITE, true
        );

        button.setGravity(Gravity.CENTER);
        button.setBackground(round(CARD_LIGHT, 50));

        return button;
    }

    private TextView text(
            String value,
            int size,
            int color,
            boolean bold
    ) {
        TextView view = new TextView(this);

        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);

        view.setTypeface(
                Typeface.DEFAULT,
                bold ? Typeface.BOLD : Typeface.NORMAL
        );

        view.setGravity(Gravity.CENTER_VERTICAL);

        return view;
    }

    private GradientDrawable round(
            int color,
            int radius
    ) {
        GradientDrawable drawable =
                new GradientDrawable();

        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));

        return drawable;
    }

    private String runtime(int minutes) {
        if (minutes <= 0) return "—";

        int hours = minutes / 60;
        int remaining = minutes % 60;

        return hours > 0
                ? hours + "س "
                + (remaining > 0 ? remaining + "د" : "")
                : minutes + " دقيقة";
    }

    private int dp(int value) {
        return (int) (
                value
                        * getResources()
                        .getDisplayMetrics().density
                        + 0.5f
        );
    }

    @Override
    protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }
}
