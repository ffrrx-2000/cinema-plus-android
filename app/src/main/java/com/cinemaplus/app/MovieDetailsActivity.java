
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
    private static final int BG = 0xFF071525;
    private static final int PANEL = 0xFF10243A;
    private static final int BLUE = 0xFF20A4F3;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int MUTED = 0xFFB2C2D2;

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

        buildLoadingUi();
        loadMovie();
    }

    private void buildLoadingUi() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(BG);
        scroll.setVerticalScrollBarEnabled(false);

        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(BG);

        scroll.addView(page);

        TextView loading = text(
                "جاري تحميل معلومات الفيلم...",
                16, WHITE, true
        );

        loading.setGravity(Gravity.CENTER);

        page.addView(
                loading,
                new LinearLayout.LayoutParams(-1, dp(260))
        );

        setContentView(scroll);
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

                String posterPath = chooseNoLanguagePoster(
                        images.optJSONArray("posters")
                );

                if (posterPath.isEmpty()) {
                    posterPath = data.optString(
                            "poster_path", ""
                    );
                }

                String backdropPath =
                        data.optString("backdrop_path", "");

                title = data.optString(
                        "title", "Cinema Plus"
                );

                backdrop = backdropPath.isEmpty()
                        ? ""
                        : IMG + "original" + backdropPath;

                poster = posterPath.isEmpty()
                        ? ""
                        : IMG + "w500" + posterPath;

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

        // شريط علوي بسيط: رجوع فقط وعنوان عام
        FrameLayout toolbar = new FrameLayout(this);
        toolbar.setBackgroundColor(BG);

        TextView toolbarTitle = text(
                "تفاصيل الفيلم", 17, WHITE, true
        );

        toolbarTitle.setGravity(Gravity.CENTER);

        toolbar.addView(
                toolbarTitle,
                new FrameLayout.LayoutParams(
                        -1, dp(54), Gravity.CENTER
                )
        );

        TextView back = text("›", 30, WHITE, false);
        back.setGravity(Gravity.CENTER);
        back.setBackground(round(PANEL, 50));
        back.setOnClickListener(v -> finish());

        FrameLayout.LayoutParams backParams =
                new FrameLayout.LayoutParams(
                        dp(43), dp(43),
                        Gravity.RIGHT | Gravity.CENTER_VERTICAL
                );

        backParams.rightMargin = dp(15);
        toolbar.addView(back, backParams);

        page.addView(
                toolbar,
                new LinearLayout.LayoutParams(-1, dp(58))
        );

        // الخلفية الرسمية: كاملة دون قص أو تكبير مبالغ
        FrameLayout hero = new FrameLayout(this);
        hero.setBackgroundColor(0xFF0B1C2D);

        ImageView background = new ImageView(this);
        background.setScaleType(
                ImageView.ScaleType.FIT_CENTER
        );

        hero.addView(
                background,
                new FrameLayout.LayoutParams(
                        -1, -1, Gravity.CENTER
                )
        );

        if (!backdrop.isEmpty()) {
            loadImage(backdrop, background, true);
        }

        // تدرج خفيف أسفل الصورة
        View shade = new View(this);

        shade.setBackground(
                new GradientDrawable(
                        GradientDrawable.Orientation.TOP_BOTTOM,
                        new int[]{
                                0x00071525,
                                0x22071525,
                                0xAA071525,
                                BG
                        }
                )
        );

        hero.addView(
                shade,
                new FrameLayout.LayoutParams(-1, -1)
        );

        // البوستر يسار والتفاصيل يمين
        // فرض اتجاه LTR حتى لا يعكس Android الترتيب بسبب العربية
        LinearLayout movieRow = new LinearLayout(this);

        movieRow.setOrientation(LinearLayout.HORIZONTAL);
        movieRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        movieRow.setGravity(Gravity.BOTTOM);
        movieRow.setPadding(
                dp(16), 0, dp(16), dp(18)
        );

        // البوستر على اليسار
        ImageView posterView = new ImageView(this);

        posterView.setScaleType(
                ImageView.ScaleType.CENTER_CROP
        );

        posterView.setBackground(round(PANEL, 10));
        posterView.setClipToOutline(true);

        LinearLayout.LayoutParams posterParams =
                new LinearLayout.LayoutParams(
                        dp(112), dp(165)
                );

        movieRow.addView(posterView, posterParams);

        if (!poster.isEmpty()) {
            loadImage(poster, posterView, false);
        }

        // تفاصيل الفيلم على اليمين
        LinearLayout details = new LinearLayout(this);

        details.setOrientation(LinearLayout.VERTICAL);
        details.setGravity(Gravity.BOTTOM);
        details.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        LinearLayout.LayoutParams detailsParams =
                new LinearLayout.LayoutParams(
                        0, dp(165), 1
                );

        detailsParams.leftMargin = dp(14);

        movieRow.addView(details, detailsParams);

        // شعار الفيلم بدلاً من اسمه
        if (!logoUrl.isEmpty()) {
            ImageView logo = new ImageView(this);

            logo.setScaleType(
                    ImageView.ScaleType.FIT_CENTER
            );

            LinearLayout.LayoutParams logoParams =
                    new LinearLayout.LayoutParams(
                            -1, dp(75)
                    );

            logoParams.gravity = Gravity.RIGHT;

            details.addView(logo, logoParams);

            loadImage(logoUrl, logo, true);

        } else {
            TextView fallback = text(
                    title, 21, WHITE, true
            );

            fallback.setGravity(Gravity.RIGHT);

            details.addView(
                    fallback,
                    new LinearLayout.LayoutParams(-1, dp(75))
            );
        }

        // التقييم مع شعار TMDB بدلاً من النجمة
        LinearLayout ratingRow = new LinearLayout(this);

        ratingRow.setOrientation(LinearLayout.HORIZONTAL);
        ratingRow.setGravity(Gravity.CENTER_VERTICAL);
        ratingRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);

        TextView tmdb = text(
                "TMDB", 12, BLUE, true
        );

        tmdb.setGravity(Gravity.CENTER);
        tmdb.setPadding(
                dp(7), dp(4), dp(7), dp(4)
        );

        tmdb.setBackground(round(PANEL, 5));

        ratingRow.addView(tmdb);

        TextView rating = text(
                String.format(
                        java.util.Locale.US,
                        "  %.1f/10",
                        data.optDouble("vote_average", 0)
                ),
                13, WHITE, true
        );

        ratingRow.addView(rating);

        details.addView(
                ratingRow,
                new LinearLayout.LayoutParams(-1, dp(30))
        );

        // السنة والمدة
        String date = data.optString("release_date", "");

        String year = date.length() >= 4
                ? date.substring(0, 4)
                : "—";

        TextView meta = text(
                year + "   •   "
                        + runtime(data.optInt("runtime", 0)),
                12, MUTED, false
        );

        meta.setGravity(Gravity.RIGHT);

        LinearLayout.LayoutParams metaParams =
                new LinearLayout.LayoutParams(-1, dp(28));

        metaParams.topMargin = dp(4);

        details.addView(meta, metaParams);

        // التصنيفات بدون مستطيلات متداخلة
        JSONArray genres = data.optJSONArray("genres");

        if (genres != null && genres.length() > 0) {
            HorizontalScrollView genreScroll =
                    new HorizontalScrollView(this);

            genreScroll.setHorizontalScrollBarEnabled(false);

            LinearLayout genreRow = new LinearLayout(this);
            genreRow.setOrientation(LinearLayout.HORIZONTAL);
            genreRow.setLayoutDirection(
                    View.LAYOUT_DIRECTION_LTR
            );

            for (int i = 0; i < genres.length(); i++) {
                JSONObject genre = genres.optJSONObject(i);

                if (genre == null) continue;

                TextView chip = text(
                        genre.optString("name", ""),
                        11, BLUE, true
                );

                chip.setGravity(Gravity.CENTER);
                chip.setPadding(
                        dp(9), dp(5), dp(9), dp(5)
                );

                chip.setBackground(round(PANEL, 20));

                LinearLayout.LayoutParams chipParams =
                        new LinearLayout.LayoutParams(-2, -2);

                chipParams.setMargins(
                        dp(3), dp(4), dp(3), dp(2)
                );

                genreRow.addView(chip, chipParams);
            }

            genreScroll.addView(genreRow);

            details.addView(
                    genreScroll,
                    new LinearLayout.LayoutParams(-1, dp(34))
            );
        }

        FrameLayout.LayoutParams movieRowParams =
                new FrameLayout.LayoutParams(
                        -1, dp(220), Gravity.BOTTOM
                );

        hero.addView(movieRow, movieRowParams);

        page.addView(
                hero,
                new LinearLayout.LayoutParams(-1, dp(300))
        );

        // أزرار المشاهدة والتحميل
        LinearLayout buttons = new LinearLayout(this);

        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        buttons.setGravity(Gravity.CENTER);
        buttons.setPadding(
                dp(16), dp(15), dp(16), dp(13)
        );

        TextView watchButton = text(
                "▶   مشاهدة الآن", 16, WHITE, true
        );

        watchButton.setGravity(Gravity.CENTER);
        watchButton.setBackground(round(BLUE, 12));

        LinearLayout.LayoutParams watchParams =
                new LinearLayout.LayoutParams(
                        0, dp(53), 1.4f
                );

        buttons.addView(watchButton, watchParams);

        watchButton.setOnClickListener(v -> playMovie());

        TextView downloadButton = text(
                "تحميل", 15, BLUE, true
        );

        downloadButton.setGravity(Gravity.CENTER);
        downloadButton.setBackground(round(PANEL, 12));

        LinearLayout.LayoutParams downloadParams =
                new LinearLayout.LayoutParams(
                        0, dp(53), 1
                );

        downloadParams.leftMargin = dp(10);

        buttons.addView(downloadButton, downloadParams);

        downloadButton.setOnClickListener(
                v -> showDownloadMessage()
        );

        if (muxId == null
                || muxId.trim().isEmpty()
                || "null".equals(muxId)) {

            watchButton.setAlpha(0.55f);
            watchButton.setText("رابط التشغيل غير متوفر");
            watchButton.setOnClickListener(null);
        }

        page.addView(buttons);

        // قصة الفيلم
        addSectionTitle("قصة الفيلم");

        TextView overview = text(
                data.optString(
                        "overview",
                        "لا تتوفر قصة لهذا الفيلم حالياً."
                ),
                15, 0xFFE2EAF2, false
        );

        overview.setGravity(
                Gravity.RIGHT | Gravity.CENTER_VERTICAL
        );

        overview.setLineSpacing(dp(5), 1f);
        overview.setPadding(
                dp(16), dp(13), dp(16), dp(13)
        );
        overview.setBackground(round(PANEL, 12));

        LinearLayout.LayoutParams overviewParams =
                new LinearLayout.LayoutParams(-1, -2);

        overviewParams.setMargins(
                dp(16), 0, dp(16), dp(10)
        );

        page.addView(overview, overviewParams);

        // معلومات الفيلم
        addSectionTitle("معلومات الفيلم");

        String genreName = "غير محدد";

        JSONArray genresList = data.optJSONArray("genres");

        if (genresList != null && genresList.length() > 0) {
            JSONObject first = genresList.optJSONObject(0);

            if (first != null) {
                genreName = first.optString(
                        "name", "غير محدد"
                );
            }
        }

        LinearLayout facts = new LinearLayout(this);

        facts.setOrientation(LinearLayout.VERTICAL);
        facts.setBackground(round(PANEL, 12));
        facts.setPadding(
                dp(15), dp(4), dp(15), dp(4)
        );

        addFact(facts, "التصنيف", genreName);
        addFact(facts, "سنة الإنتاج", year);
        addFact(
                facts,
                "مدة الفيلم",
                runtime(data.optInt("runtime", 0))
        );
        addFact(
                facts,
                "اللغة الأصلية",
                data.optString("original_language", "—")
        );

        LinearLayout.LayoutParams factsParams =
                new LinearLayout.LayoutParams(-1, -2);

        factsParams.setMargins(
                dp(16), 0, dp(16), dp(12)
        );

        page.addView(facts, factsParams);

        // طاقم العمل
        if (cast != null && cast.length() > 0) {
            addSectionTitle("طاقم العمل");

            HorizontalScrollView castScroll =
                    new HorizontalScrollView(this);

            castScroll.setHorizontalScrollBarEnabled(false);

            LinearLayout castRow = new LinearLayout(this);

            castRow.setOrientation(LinearLayout.HORIZONTAL);
            castRow.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            castRow.setPadding(
                    dp(12), dp(4), dp(12), dp(15)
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

                avatar.setBackground(round(PANEL, 9));
                avatar.setClipToOutline(true);

                item.addView(
                        avatar,
                        new LinearLayout.LayoutParams(
                                dp(82), dp(100)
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
                                dp(92), dp(38)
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

    private void addSectionTitle(String value) {
        TextView heading = text(
                value, 18, WHITE, true
        );

        heading.setGravity(Gravity.RIGHT);
        heading.setPadding(
                dp(18), dp(13), dp(18), dp(10)
        );

        page.addView(heading);
    }

    private void addFact(
            LinearLayout parent,
            String label,
            String value
    ) {
        LinearLayout row = new LinearLayout(this);

        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        row.setPadding(0, dp(11), 0, dp(11));

        TextView left = text(
                value, 13, WHITE, true
        );

        left.setGravity(Gravity.LEFT);

        TextView right = text(
                label, 13, MUTED, false
        );

        right.setGravity(Gravity.RIGHT);

        row.addView(
                left,
                new LinearLayout.LayoutParams(0, -2, 1)
        );

        row.addView(
                right,
                new LinearLayout.LayoutParams(0, -2, 1)
        );

        parent.addView(row);

        View divider = new View(this);
        divider.setBackgroundColor(0xFF263B50);

        parent.addView(
                divider,
                new LinearLayout.LayoutParams(-1, dp(1))
        );
    }

    private void showDownloadMessage() {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("التحميل")
                .setMessage(
                        "قريباً سيتم إضافة هذه الميزة إلى Cinema Plus."
                )
                .setPositiveButton("حسناً", null)
                .create();

        dialog.setOnShowListener(v ->
                dialog.getButton(
                        AlertDialog.BUTTON_POSITIVE
                ).setTextColor(BLUE)
        );

        dialog.show();
    }

    // تشغيل Mux بالطريقة الأصلية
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

    private String chooseNoLanguagePoster(JSONArray posters) {
        if (posters == null) return "";

        for (int i = 0; i < posters.length(); i++) {
            JSONObject item = posters.optJSONObject(i);

            if (item != null && item.isNull("iso_639_1")) {
                return item.optString("file_path", "");
            }
        }

        return "";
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
        if (address == null || address.isEmpty()) return;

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
                Typeface.create(
                        "sans-serif",
                        bold ? Typeface.BOLD : Typeface.NORMAL
                )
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
