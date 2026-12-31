package com.cinemaplus.app;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

// بطاقات الأقسام: ملصق مائل (القالب ح) وتحته الاسم والسنة
final class Cards {
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);

    private Cards() {}

    static final class Skew extends FrameLayout {
        private final Path path = new Path();

        Skew(Context context) {
            super(context);
            setWillNotDraw(false);
        }

        @Override
        public void draw(Canvas canvas) {
            float w = getWidth(), h = getHeight(), s = h * 0.1f, r = h * 0.05f;
            path.rewind();
            path.moveTo(s + r, 0);
            path.lineTo(w - r, 0);
            path.quadTo(w, 0, w - r * 0.1f, r);
            path.lineTo(w - s + r * 0.1f, h - r);
            path.quadTo(w - s, h, w - s - r, h);
            path.lineTo(r, h);
            path.quadTo(0, h, r * 0.1f, h - r);
            path.lineTo(s - r * 0.1f, r);
            path.quadTo(s, 0, s + r, 0);
            path.close();
            int saved = canvas.save();
            canvas.clipPath(path);
            super.draw(canvas);
            canvas.restoreToCount(saved);
        }
    }

    static Skew poster(Activity a, String address, View.OnClickListener click) {
        Skew box = new Skew(a);
        ImageView image = new ImageView(a);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setBackgroundColor(Ui.CARD);
        if (address != null) PosterCache.load(a, address.replace("/original/", "/w342/"), image);
        box.addView(image, new FrameLayout.LayoutParams(-1, -1));
        box.setOnClickListener(click);
        return box;
    }

    static LinearLayout card(Activity a, Catalog.Item item, int width, int height,
                             View.OnClickListener click) {
        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.VERTICAL);
        Skew frame = poster(a, item.poster, click);
        frame.setContentDescription(item.title);
        if (item.soon) frame.addView(BrowseActivity.soonBadge(a));
        card.addView(frame, new LinearLayout.LayoutParams(width, height));
        TextView name = Ui.bold(a, item.title, 12, Color.WHITE);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setGravity(android.view.Gravity.RIGHT);
        TextView year = Ui.text(a, item.year, 11, Color.GRAY);
        year.setGravity(android.view.Gravity.RIGHT);
        card.addView(name, new LinearLayout.LayoutParams(width, -2));
        card.addView(year, new LinearLayout.LayoutParams(width, -2));
        card.setOnClickListener(click);
        if (item.title.isEmpty() || item.year.isEmpty()) info(a, item.id, item.series, name, year);
        return card;
    }

    // يجلب الاسم والسنة الناقصين من TMDB ويحفظهما
    static void info(Activity a, String id, boolean series, TextView name, TextView year) {
        SharedPreferences saved = a.getSharedPreferences("info", Context.MODE_PRIVATE);
        String key = series + id;
        name.setTag(key);
        String known = saved.getString(key, null);
        if (known != null) {
            apply(known, name, year);
            return;
        }
        POOL.execute(() -> {
            try {
                JSONObject data = new JSONObject(Catalog.fetch("https://api.themoviedb.org/3/"
                        + (series ? "tv/" : "movie/") + id + "?language=ar&api_key=" + Catalog.KEY));
                String date = data.optString(series ? "first_air_date" : "release_date");
                String found = (date.length() >= 4 ? date.substring(0, 4) : "") + "\n"
                        + data.optString(series ? "name" : "title");
                saved.edit().putString(key, found).apply();
                a.runOnUiThread(() -> {
                    if (key.equals(name.getTag())) apply(found, name, year);
                });
            } catch (Exception ignored) {
            }
        });
    }

    private static void apply(String found, TextView name, TextView year) {
        String[] parts = found.split("\n", 2);
        year.setText(parts[0]);
        if (name.getText().length() == 0 && parts.length > 1) name.setText(parts[1]);
    }

    // خلفية رمادية خافتة ومتدرجة للقسم
    static GradientDrawable soft(Activity a) {
        GradientDrawable shape = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x17FFFFFF, 0x00FFFFFF});
        shape.setCornerRadius(Ui.dp(a, 22));
        return shape;
    }
}
