
package com.cinemaplus.app;

import android.app.Activity;
import android.app.AlertDialog;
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

    private static final String API_KEY =
            "06f120992cfacd7c118f6e7086d23544";

    private static final String TMDB =
            "https://api.themoviedb.org/3";

    private static final String IMG =
            "https://image.tmdb.org/t/p/";

    // ألوان Cinema Plus
    private static final int BG = 0xFF071426;
    private static final int CARD = 0xFF10243D;
    private static final int CARD_LIGHT = 0xFF18304D;
    private static final int BLUE = 0xFF27A9F5;
    private static final int BLUE_DARK = 0xFF163451;
    private static final int WHITE = Color.WHITE;
    private static final int MUTED = 0xFFB3C1D0;

    private final ExecutorService executor =
            Executors.newFixedThreadPool(4);

    private String movieId;
    private String muxId;
    private String title = "Cinema Plus";
    private String backdrop = "";
    private String poster = "";

    private LinearLayout page;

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
                "جاري تحميل معلومات الفيلم...",
                16, WHITE, true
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

                title = data.optString(
                        "title", "Cinema Plus"
                );

                backdrop = backdropPath.isEmpty()
                        ? ""
                        : IMG + "original" + backdropPath;

                poster = posterPath.isEmpty()
                        ? backdrop
                        : IMG + "original" + posterPath;

                String logoUrl = logoPath.isEmpty()
                        ? ""
                        : IMG + "original" + logoPath;

                JSONArray cast =
                        credits.optJSONArray("cast");

                runOnUiThread(() ->
                        render(data, logoUrl, cast)
                );

            } catch (Exception e) {
                runOnUiThread(() -> {
                    page.removeAllViews();

                    TextView error = text(
                            "تعذر تحميل معلومات الفيلم. تحقق من الإنترنت.",
                            16, WHITE, true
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

        // =========================
        // الخلفية الرسمية للفيلم
        // =========================

        FrameLayout hero = new FrameLayout(this);
        hero.setBackgroundColor(BG);

        ImageView background = new ImageView(this);
        background.setScaleType(
                ImageView.ScaleType.CENTER_CROP
        );

        hero.addView(
                background,
                new FrameLayout.LayoutParams(-1, dp(410))
        );

        if (!backdrop.isEmpty()) {
            loadImage(backdrop, background, false);
        }

        View shade = new View(this);

        shade.setBackground(
                new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{
                                0x44000000,
                                0x88071426,
                                BG,
                                BG
                        }
                )
        );

        hero.addView(
                shade,
                new FrameLayout.LayoutParams(-1, dp(410))
        );

        // شريط الأعلى

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(
                dp(18), dp(12), dp(18), 0
        );

        TextView backButton = circleButton("›");

        toolbar.addView(
                backButton,
                new LinearLayout.LayoutParams(dp(45), dp(45))
        );

        backButton.setOnClickListener(v -> finish());

        TextView toolbarTitle = text(
                title, 17, WHITE, true
        );

        toolbarTitle.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);

        LinearLayout.LayoutParams toolbarTitleParams =
                new LinearLayout.LayoutParams(0, -1, 1);

        toolbarTitleParams.setMargins(
                dp(12), 0, dp(12), 0
        );

        toolbar.addView(toolbarTitle, toolbarTitleParams);

        TextView refresh = circleButton("↻");

        toolbar.addView(
                refresh,
                new LinearLayout.LayoutParams(dp(45), dp(45))
        );

        FrameLayout.LayoutParams toolbarParams =
                new FrameLayout.LayoutParams(
                        -1, dp(65), Gravity.TOP
                );

        hero.addView(toolbar, toolbarParams);

        // =========================
        // البوستر والشعار والتفاصيل
        // =========================

        LinearLayout movieInfo = new LinearLayout(this);
        movieInfo.setOrientation(LinearLayout.HORIZONTAL);
        movieInfo.setGravity(Gravity.BOTTOM);
        movieInfo.setPadding(
                dp(16), 0, dp(16), dp(18)
        );

        // بوستر الفيلم

        ImageView posterView = new ImageView(this);

        posterView.setScaleType(
                ImageView.ScaleType.CENTER_CROP
        );

        posterView.setBackground(round(BG, 17));
        posterView.setClipToOutline(true);

        LinearLayout.LayoutParams posterParams =
                new LinearLayout.LayoutParams(
                        dp(132), dp(205)
                );

        movieInfo.addView(posterView, posterParams);

        if (!poster.isEmpty()) {
            loadImage(poster, posterView, false);
        }

        // تفاصيل الفيلم في الجهة الثانية

        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setGravity(Gravity.BOTTOM);

        LinearLayout.LayoutParams detailsParams =
                new LinearLayout.LayoutParams(
                        0, -2, 1
                );

        detailsParams.setMargins(
                dp(16), 0, 0, dp(2)
        );

        movieInfo.addView(details, detailsParams);

        // الشعار الأصلي بدلاً من اسم الفيلم

        if (!logoUrl.isEmpty()) {
            ImageView logo = new ImageView(this);

            logo.setScaleType(
                    ImageView.ScaleType.FIT_CENTER
            );

            LinearLayout.LayoutParams logoParams =
                    new LinearLayout.LayoutParams(
                            -1, dp(85)
                    );

            details.addView(logo, logoParams);

            loadImage(logoUrl, logo, true);

        } else {
            TextView fallbackTitle = text(
                    title, 23, WHITE, true
            );

            fallbackTitle.setGravity(Gravity.RIGHT);

            details.addView(
                    fallbackTitle,
                    new LinearLayout.LayoutParams(-1, dp(75))
            );
        }

        // التقييم ومعلومات الفيلم

        LinearLayout ratingRow = new LinearLayout(this);
        ratingRow.setGravity(Gravity.CENTER_VERTICAL);
        ratingRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView ratingBrand = text(
                "TMDB", 13, BLUE, true
        );

        ratingBrand.setGravity(Gravity.CENTER);

        ratingBrand.setPadding(
                dp(8), dp(4), dp(8), dp(4)
        );

        ratingBrand.setBackground(round(CARD_LIGHT, 7));

        ratingRow.addView(ratingBrand);

        TextView ratingValue = text(
                String.format(
                        java.util.Locale.US,
                        "  %.1f",
                        data.optDouble("vote_average", 0)
                ),
                14, WHITE, true
        );

        ratingRow.addView(ratingValue);

        TextView separator = text(
                "  •  ", 13, MUTED, false
        );

        ratingRow.addView(separator);

        String date = data.optString("release_date", "");

        String year = date.length() >= 4
                ? date.substring(0, 4)
                : "—";

        ratingRow.addView(
                text(year, 13, MUTED, false)
        );

        ratingRow.addView(
                text("  •  " + runtime(
                        data.optInt("runtime", 0)
                ), 13, MUTED, false)
        );

        LinearLayout.LayoutParams ratingParams =
                new LinearLayout.LayoutParams(-1, -2);

        ratingParams.topMargin = dp(12);

        details.addView(ratingRow, ratingParams);

        // التصنيفات

        HorizontalScrollView genreScroll =
                new HorizontalScrollView(this);

        genreScroll.setHorizontalScrollBarEnabled(false);

        LinearLayout genreRow = new LinearLayout(this);
        genreRow.setGravity(Gravity.CENTER_VERTICAL);

        JSONArray genres = data.optJSONArray("genres");

        if (genres != null) {
            for (int i = 0; i < genres.length(); i++) {
                JSONObject genre = genres.optJSONObject(i);

                if (genre == null) continue;

                TextView chip = text(
                        genre.optString("name", ""),
                        12, BLUE, true
                );

                chip.setGravity(Gravity.CENTER);
                chip.setPadding(
                        dp(12), dp(7), dp(12), dp(7)
                );

                chip.setBackground(round(CARD_LIGHT, 30));

                LinearLayout.LayoutParams chipParams =
                        new LinearLayout.LayoutParams(-2, -2);

                chipParams.setMargins(
                        0, dp(10), dp(7), 0
                );

                genreRow.addView(chip, chipParams);
            }
        }

        genreScroll.addView(genreRow);

        details.addView(
                genreScroll,
                new LinearLayout.LayoutParams(-1, -2)
        );

        FrameLayout.LayoutParams movieInfoParams =
                new FrameLayout.LayoutParams(
                        -1, dp(330), Gravity.BOTTOM
                );

        hero.addView(movieInfo, movieInfoParams);

        page.addView(
                hero,
                new LinearLayout.LayoutParams(-1, dp(410))
        );

        // =========================
        // أزرار المشاهدة والتحميل
        // =========================

        LinearLayout buttons = new LinearLayout(this);
        buttons.setGravity(Gravity.CENTER);
        buttons.setOrientation(LinearLayout.HORIZONTAL);

        buttons.setPadding(
                dp(16), dp(8), dp(16), dp(12)
        );

        TextView watchButton = text(
                "▶   مشاهدة الآن",
                17, WHITE, true
        );

        watchButton.setGravity(Gravity.CENTER);
        watchButton.setBackground(round(BLUE, 17));

        LinearLayout.LayoutParams watchParams =
                new LinearLayout.LayoutParams(
                        0, dp(57), 1.5f
                );

        buttons.addView(watchButton, watchParams);

        watchButton.setOnClickListener(v -> playMovie());

        TextView downloadButton = text(
                "تحميل   ↓",
                16, BLUE, true
        );

        downloadButton.setGravity(Gravity.CENTER);
        downloadButton.setBackground(round(CARD, 17));

        LinearLayout.LayoutParams downloadParams =
                new LinearLayout.LayoutParams(
                        0, dp(57), 1
                );

        downloadParams.setMargins(
                dp(10), 0, 0, 0
        );

        buttons.addView(downloadButton, downloadParams);

        downloadButton.setOnClickListener(v ->
                showDownloadMessage()
        );

        if (muxId == null
                || muxId.trim().isEmpty()
                || "null".equals(muxId)) {

            watchButton.setAlpha(0.55f);
            watchButton.setText("رابط التشغيل غير متوفر");
            watchButton.setOnClickListener(null);
        }

        page.addView(buttons);

        // =========================
        // قصة الفيلم
        // =========================

        addSectionTitle("قصة الفيلم");

        LinearLayout storyCard = new LinearLayout(this);
        storyCard.setOrientation(LinearLayout.VERTICAL);
        storyCard.setBackground(round(CARD, 16));
        storyCard.setPadding(
                dp(17), dp(16), dp(17), dp(16)
        );

        TextView overview = text(
                data.optString(
                        "overview",
                        "لا تتوفر قصة لهذا الفيلم حالياً."
                ),
                15, 0xFFE6EDF5, false
        );

        overview.setGravity(
                Gravity.RIGHT | Gravity.CENTER_VERTICAL
        );

        overview.setLineSpacing(dp(5), 1f);
        overview.setMaxLines(5);

        storyCard.addView(overview);

        TextView more = text(
                "المزيد", 14, BLUE, true
        );

        more.setGravity(Gravity.RIGHT);
        more.setPadding(0, dp(12), 0, 0);

        storyCard.addView(more);

        more.setOnClickListener(v -> {
            if (overview.getMaxLines() == 5) {
                overview.setMaxLines(Integer.MAX_VALUE);
                more.setText("أقل");
            } else {
                overview.setMaxLines(5);
                more.setText("المزيد");
            }
        });

        LinearLayout.LayoutParams storyParams =
                new LinearLayout.LayoutParams(-1, -2);

        storyParams.setMargins(
                dp(16), 0, dp(16), dp(12)
        );

        page.addView(storyCard, storyParams);

        // =========================
        // طاقم العمل
        // =========================

        if (cast != null && cast.length() > 0) {

            addSectionTitle("طاقم العمل");

            HorizontalScrollView castScroll =
                    new HorizontalScrollView(this);

            castScroll.setHorizontalScrollBarEnabled(false);
            castScroll.setClipToPadding(false);

            LinearLayout castRow = new LinearLayout(this);

            castRow.setPadding(
                    dp(12), dp(4), dp(12), dp(16)
            );

            for (int i = 0;
                 i < Math.min(12, cast.length());
                 i++) {

                JSONObject person = cast.optJSONObject(i);

                if (person == null) continue;

                LinearLayout item = new LinearLayout(this);

                item.setOrientation(LinearLayout.VERTICAL);
                item.setGravity(Gravity.CENTER);

                ImageView avatar = new ImageView(this);

                avatar.setScaleType(
                        ImageView.ScaleType.CENTER_CROP
                );

                avatar.setBackground(round(CARD_LIGHT, 100));
                avatar.setClipToOutline(true);

                item.addView(
                        avatar,
                        new LinearLayout.LayoutParams(
                                dp(86), dp(86)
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
                        12, WHITE, true
                );

                name.setGravity(Gravity.CENTER);
                name.setMaxLines(2);

                item.addView(
                        name,
                        new LinearLayout.LayoutParams(
                                dp(100), dp(38)
                        )
                );

                LinearLayout.LayoutParams itemParams =
                        new LinearLayout.LayoutParams(-2, -2);

                itemParams.setMargins(
                        dp(5), 0, dp(5), 0
                );

                castRow.addView(item, itemParams);
            }

            castScroll.addView(castRow);
            page.addView(castScroll);
        }

        page.addView(
                new View(this),
                new LinearLayout.LayoutParams(1, dp(25))
        );
    }

    // =========================
    // نافذة التحميل
    // =========================

    private void showDownloadMessage() {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("ميزة التحميل")
                .setMessage("قريباً سيتم إضافة هذه الميزة إلى Cinema Plus.")
                .setPositiveButton("حسناً", null)
                .create();

        dialog.setOnShowListener(v -> {
            dialog.getButton(
                    AlertDialog.BUTTON_POSITIVE
            ).setTextColor(BLUE);
        });

        dialog.show();
    }

    // =========================
    // تشغيل الفيلم - Mux
    // =========================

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

    // =========================
    // اختيار شعار الفيلم من TMDB
    // =========================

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

    // =========================
    // تحميل بيانات TMDB
    // =========================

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

    // =========================
    // تحميل الصور
    // =========================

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

    // =========================
    // عناصر التصميم
    // =========================

    private void addSectionTitle(String value) {
        TextView heading = text(
                value, 19, WHITE, true
        );

        heading.setGravity(
                Gravity.RIGHT | Gravity.CENTER_VERTICAL
        );

        heading.setPadding(
                dp(19), dp(17), dp(19), dp(12)
        );

        page.addView(heading);
    }

    private TextView circleButton(String value) {
        TextView button = text(
                value, 25, WHITE, true
        );

        button.setGravity(Gravity.CENTER);
        button.setBackground(round(CARD, 50));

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
