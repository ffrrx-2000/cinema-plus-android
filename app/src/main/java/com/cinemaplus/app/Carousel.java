package com.cinemaplus.app;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.*;

// سلايدر ملصقات: الحالي في الوسط وعلى جانبيه السابق والتالي، وخلفه صورة ضبابية
final class Carousel extends FrameLayout {
    interface Listener {
        void open(Catalog.Item item);
    }

    private final Activity activity;
    private final List<Catalog.Item> items;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<View> cards = new ArrayList<>();
    private final Map<Catalog.Item, String[]> details = new HashMap<>();
    private final ImageView backdrop;
    private final TextView title, meta;
    private final LinearLayout dots;
    private final Runnable next = () -> show(index() + 1);
    private int index;
    private float downX;

    private int index() {
        return index;
    }

    Carousel(Activity activity, List<Catalog.Item> items, Listener listener) {
        super(activity);
        this.activity = activity;
        this.items = items;
        this.listener = listener;
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        int screen = getResources().getDisplayMetrics().widthPixels;
        int width = screen * 58 / 100;

        backdrop = new ImageView(activity);
        backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        backdrop.setAlpha(0.55f);
        addView(backdrop, new LayoutParams(-1, -1));
        View shade = new View(activity);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{Ui.BACK, 0x660B0B0F, 0x330B0B0F, 0xCC0B0B0F}));
        addView(shade, new LayoutParams(-1, -1));

        for (Catalog.Item item : items) {
            ImageView card = new ImageView(activity);
            card.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.setBackground(Ui.round(activity, Ui.CARD, 22));
            card.setClipToOutline(true);
            PosterCache.load(activity, item.poster.replace("/original/", "/w500/"), card);
            LayoutParams p = new LayoutParams(width, width * 3 / 2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            p.topMargin = dp(100);
            addView(card, p);
            cards.add(card);
        }

        LinearLayout info = new LinearLayout(activity);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setGravity(Gravity.CENTER_HORIZONTAL);
        info.setPadding(dp(16), 0, dp(16), dp(4));
        title = Ui.bold(activity, "", 22, Color.WHITE);
        title.setGravity(Gravity.CENTER);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        meta = Ui.text(activity, "", 13, Color.LTGRAY);
        meta.setGravity(Gravity.CENTER);
        info.addView(title, new LinearLayout.LayoutParams(-1, -2));
        info.addView(meta, new LinearLayout.LayoutParams(-1, -2));
        TextView watch = Ui.bold(activity, "▶  شاهد الآن", 14, Color.WHITE);
        watch.setPadding(dp(34), dp(10), dp(34), dp(10));
        watch.setBackground(Ui.round(activity, Ui.RED, 24));
        watch.setOnClickListener(v -> listener.open(items.get(index)));
        LinearLayout actions = new LinearLayout(activity);
        actions.setLayoutDirection(LAYOUT_DIRECTION_LTR);
        actions.setGravity(Gravity.CENTER);
        actions.addView(round(Icons.INFO, "معلومات", v -> about()),
                new LinearLayout.LayoutParams(dp(46), dp(46)));
        LinearLayout.LayoutParams middle = new LinearLayout.LayoutParams(-2, -2);
        middle.setMargins(dp(12), 0, dp(12), 0);
        actions.addView(watch, middle);
        actions.addView(round(Icons.DOWNLOAD, "تحميل", v -> download()),
                new LinearLayout.LayoutParams(dp(46), dp(46)));
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-1, -2);
        wp.topMargin = dp(10);
        info.addView(actions, wp);
        dots = new LinearLayout(activity);
        dots.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-1, -2);
        dp.topMargin = dp(12);
        info.addView(dots, dp);
        addView(info, new LayoutParams(-1, -2, Gravity.BOTTOM));

        setMinimumHeight(height());
        show(0);
    }

    private ImageView round(int icon, String label, View.OnClickListener click) {
        ImageView button = Icons.button(activity, icon, 0xCC2A2A34, 46);
        button.setContentDescription(label);
        button.setOnClickListener(click);
        return button;
    }

    // نافذة معلومات العمل: الملخص مع زر المشاهدة
    private void about() {
        Catalog.Item item = items.get(index);
        String name = title.getText().toString();
        stop();
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(activity, R.style.CinemaDialog)
                .setTitle(name)
                .setMessage("جارٍ التحميل...")
                .setPositiveButton("شاهد", (d, w) -> listener.open(item))
                .setNegativeButton("إغلاق", null)
                .create();
        dialog.setOnDismissListener(d -> start());
        dialog.show();
        new Thread(() -> {
            String text;
            try {
                text = new JSONObject(Catalog.fetch("https://api.themoviedb.org/3/"
                        + (item.series ? "tv/" : "movie/") + item.id + "?language=ar&api_key=" + Catalog.KEY))
                        .optString("overview");
                if (text.isEmpty()) text = "لا يوجد ملخص لهذا العمل";
            } catch (Exception e) {
                text = "تعذّر تحميل المعلومات";
            }
            String found = meta.getText() + "\n\n" + text;
            activity.runOnUiThread(() -> {
                if (dialog.isShowing()) dialog.setMessage(found);
            });
        }).start();
    }

    private void download() {
        Catalog.Item item = items.get(index);
        if (item.series || item.mux == null) {
            // حلقات المسلسل تُحمَّل من المشغل
            android.widget.Toast.makeText(activity, "شغّل حلقة، ثم من «الحلقات» اختر التحميل",
                    android.widget.Toast.LENGTH_LONG).show();
            listener.open(item);
            return;
        }
        if (OfflineDownloadStore.exists(activity, item.id)) {
            android.widget.Toast.makeText(activity, "الفيلم موجود في التنزيلات",
                    android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        stop();
        String url = item.mux.startsWith("http") ? item.mux : "https://stream.mux.com/"
                + (item.mux.contains(".m3u8") ? item.mux : item.mux + ".m3u8");
        String name = title.getText().toString();
        QualityPicker.show(activity, url, keys -> {
            try {
                OfflineDownloadStore.enqueue(activity, item.id, name, item.poster, url, keys);
                android.widget.Toast.makeText(activity, "بدأ التنزيل",
                        android.widget.Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                android.widget.Toast.makeText(activity, "تعذّر بدء التنزيل",
                        android.widget.Toast.LENGTH_SHORT).show();
            }
            start();
        });
    }

    int height() {
        int width = getResources().getDisplayMetrics().widthPixels * 58 / 100;
        return dp(100) + width * 3 / 2 + dp(160);
    }

    private void show(int wanted) {
        handler.removeCallbacks(next);
        int count = items.size();
        index = ((wanted % count) + count) % count;
        int width = getResources().getDisplayMetrics().widthPixels * 58 / 100;
        for (int i = 0; i < count; i++) {
            View card = cards.get(i);
            int offset = ((i - index) % count + count) % count;
            if (offset > count / 2) offset -= count;
            int distance = Math.abs(offset);
            float scale = distance == 0 ? 1f : 0.8f;
            card.setTranslationZ(dp(10 - Math.min(10, distance * 3)));
            card.animate().translationX(offset * width * 0.82f).scaleX(scale).scaleY(scale)
                    .alpha(distance == 0 ? 1f : distance == 1 ? 0.45f : 0f).setDuration(450);
            card.setOnClickListener(distance > 1 ? null : v -> {
                int at = cards.indexOf(v);
                if (at == index) listener.open(items.get(at));
                else show(at);
            });
            card.setClickable(distance <= 1);
        }

        dots.removeAllViews();
        for (int i = 0; i < count; i++) {
            View dot = new View(activity);
            dot.setBackground(Ui.round(activity, i == index ? Ui.RED : 0x66FFFFFF, 3));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(i == index ? 18 : 6), dp(6));
            p.setMargins(dp(3), 0, dp(3), 0);
            dots.addView(dot, p);
        }

        Catalog.Item item = items.get(index);
        PosterCache.load(activity, item.poster.replaceAll("/t/p/[^/]+/", "/t/p/w92/"), backdrop);
        String[] known = details.get(item);
        title.setText(item.title);
        Cards.info(activity, item.id, item.series, title, new TextView(activity));
        meta.setText(known != null ? known[1] : item.series ? "مسلسل" : "فيلم");
        if (known == null) load(item);
        handler.postDelayed(next, 3000);
    }

    private void load(Catalog.Item item) {
        new Thread(() -> {
            try {
                JSONObject data = new JSONObject(Catalog.fetch("https://api.themoviedb.org/3/"
                        + (item.series ? "tv/" : "movie/") + item.id + "?language=ar&api_key=" + Catalog.KEY));
                String date = data.optString(item.series ? "first_air_date" : "release_date");
                String[] found = {
                        data.optString(item.series ? "name" : "title", item.title),
                        (item.series ? "مسلسل" : "فيلم")
                                + (date.length() >= 4 ? " • " + date.substring(0, 4) : "")
                                + String.format(Locale.US, " • ★ %.1f", data.optDouble("vote_average", 0))
                };
                activity.runOnUiThread(() -> {
                    details.put(item, found);
                    if (items.get(index) != item) return;
                    meta.setText(found[1]);
                });
            } catch (Exception ignored) {
            }
        }).start();
    }

    // السحب بالإصبع يميناً ويساراً
    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            downX = event.getX();
            handler.removeCallbacks(next);
        }
        if (event.getAction() == MotionEvent.ACTION_MOVE && Math.abs(event.getX() - downX) > dp(20)) {
            getParent().requestDisallowInterceptTouchEvent(true);
            return true;
        }
        if (event.getAction() == MotionEvent.ACTION_UP) handler.postDelayed(next, 3000);
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_UP) {
            float moved = event.getX() - downX;
            if (Math.abs(moved) > dp(40)) show(index + (moved < 0 ? 1 : -1));
            else handler.postDelayed(next, 3000);
        }
        return true;
    }

    void start() {
        handler.removeCallbacks(next);
        handler.postDelayed(next, 3000);
    }

    void stop() {
        handler.removeCallbacks(next);
    }

    private int dp(int value) {
        return Ui.dp(activity, value);
    }
}
