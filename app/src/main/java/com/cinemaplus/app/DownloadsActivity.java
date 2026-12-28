package com.cinemaplus.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

// قسم التنزيلات: أفلام ومسلسلات، ويعمل بدون إنترنت
public class DownloadsActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = this::render;
    private LinearLayout tabs, page;
    private TextView storage;
    private boolean series, offline;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Ui.BACK);
        getWindow().setNavigationBarColor(Ui.BACK);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BACK);
        root.setFitsSystemWindows(true);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        offline = getIntent().getBooleanExtra("offline", false);
        TextView title = Ui.bold(this, "التنزيلات", 26, Color.WHITE);
        title.setPadding(dp(18), dp(14), dp(18), 0);
        root.addView(title);
        storage = Ui.text(this, "", 12, Color.GRAY);
        storage.setPadding(dp(18), 0, dp(18), dp(10));
        root.addView(storage);

        if (offline) {
            LinearLayout banner = new LinearLayout(this);
            banner.setOrientation(LinearLayout.VERTICAL);
            banner.setPadding(dp(16), dp(14), dp(16), dp(14));
            android.graphics.drawable.GradientDrawable back = new android.graphics.drawable.GradientDrawable(
                    android.graphics.drawable.GradientDrawable.Orientation.RIGHT_LEFT,
                    new int[]{0xFF4A1016, 0xFF1E1A22});
            back.setCornerRadius(dp(18));
            back.setStroke(dp(1), 0x66E50914);
            banner.setBackground(back);
            banner.addView(Ui.bold(this, "لا يوجد اتصال بالإنترنت", 16, Color.WHITE));
            banner.addView(Ui.text(this, "فتحنا لك التنزيلات لتشاهد ما حفظته", 13, Color.LTGRAY));
            TextView retry = Ui.bold(this, "إعادة المحاولة", 13, Color.WHITE);
            retry.setPadding(dp(18), dp(8), dp(18), dp(8));
            retry.setBackground(Ui.round(this, Ui.RED, 18));
            retry.setOnClickListener(v -> {
                if (Ui.online(this)) Ui.open(this, Ui.HOME);
                else Toast.makeText(this, "ما زال الإنترنت غير متصل", Toast.LENGTH_SHORT).show();
            });
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-2, -2);
            rp.topMargin = dp(10);
            banner.addView(retry, rp);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
            bp.setMargins(dp(14), 0, dp(14), dp(12));
            root.addView(banner, bp);
        }

        tabs = new LinearLayout(this);
        tabs.setPadding(dp(12), 0, dp(12), dp(8));
        root.addView(tabs);

        ScrollView scroll = new ScrollView(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(12), 0, dp(12), dp(20));
        scroll.addView(page);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        // بدون إنترنت لا نعرض بقية الأقسام
        if (!offline) root.addView(Ui.nav(this, Ui.DOWNLOADS, false));
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresh);
        super.onPause();
    }

    private void render() {
        handler.removeCallbacks(refresh);
        tabs.removeAllViews();
        String[] names = {"أفلام", "مسلسلات"};
        for (int i = 0; i < 2; i++) {
            boolean value = i == 1;
            TextView tab = Ui.bold(this, names[i], 14, Color.WHITE);
            tab.setGravity(Gravity.CENTER);
            tab.setBackground(Ui.round(this, series == value ? Ui.RED : Ui.CARD, 20));
            tab.setOnClickListener(v -> {
                series = value;
                render();
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(40), 1);
            p.setMargins(dp(4), 0, dp(4), 0);
            tabs.addView(tab, p);
        }

        JSONArray saved = OfflineDownloadStore.getMovies(this);
        List<JSONObject> list = new ArrayList<>();
        boolean working = false;
        for (int i = 0; i < saved.length(); i++) {
            JSONObject item = saved.optJSONObject(i);
            if (item == null) continue;
            if (!"completed".equals(item.optString("status"))) working = true;
            if (series == !item.optString("series").isEmpty()) list.add(item);
        }
        if (series) {
            Collections.sort(list, (a, b) -> {
                int name = a.optString("series").compareTo(b.optString("series"));
                if (name != 0) return name;
                int season = a.optInt("season") - b.optInt("season");
                return season != 0 ? season : a.optInt("episode") - b.optInt("episode");
            });
        }

        storage.setText(saved.length() + " عنصر محفوظ • المساحة الفارغة "
                + size(getFilesDir().getFreeSpace()));
        page.removeAllViews();
        if (list.isEmpty()) {
            TextView empty = Ui.text(this, series ? "لا توجد حلقات منزّلة" : "لا توجد أفلام منزّلة", 15, Color.GRAY);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(60), 0, 0);
            page.addView(empty);
        }
        String group = "";
        for (JSONObject item : list) {
            if (series && !group.equals(item.optString("series"))) {
                group = item.optString("series");
                header(group, list);
            }
            card(item, list);
        }
        if (working) handler.postDelayed(refresh, 1500);
    }

    private static String size(long bytes) {
        return bytes >= 1L << 30
                ? String.format(java.util.Locale.US, "%.1f GB", bytes / (double) (1L << 30))
                : (bytes >> 20) + " MB";
    }

    private ImageView picture(String address, int radius) {
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setBackground(Ui.round(this, 0xFF252530, radius));
        image.setClipToOutline(true);
        PosterCache.load(this, address.replace("/original/", "/w342/"), image);
        return image;
    }

    private void header(String name, List<JSONObject> list) {
        int count = 0;
        long bytes = 0;
        for (JSONObject item : list) {
            if (!name.equals(item.optString("series"))) continue;
            count++;
            bytes += item.optLong("bytes");
        }
        TextView heading = Ui.bold(this, name, 17, Color.WHITE);
        heading.setPadding(dp(4), dp(18), dp(4), 0);
        heading.setGravity(Gravity.RIGHT);
        page.addView(heading);
        TextView total = Ui.text(this, count + " حلقة • " + size(bytes), 12, Color.GRAY);
        total.setPadding(dp(4), 0, dp(4), dp(2));
        page.addView(total);
    }

    private void card(JSONObject item, List<JSONObject> shown) {
        String id = item.optString("id");
        String url = item.optString("url");
        String status = item.optString("status", "queued");
        boolean done = "completed".equals(status);
        boolean paused = "stopped".equals(status);
        boolean failed = "failed".equals(status);
        int percent = Math.max(0, Math.min(100, item.optInt("percent", 0)));
        String name = series ? "الحلقة " + item.optInt("episode") : item.optString("title");

        LinearLayout card = new LinearLayout(this);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(10), dp(10), dp(10), dp(10));
        card.setBackground(Ui.round(this, Ui.CARD, 18));

        int width = dp(series ? 128 : 82);
        int height = dp(series ? 76 : 118);
        FrameLayout frame = new FrameLayout(this);
        frame.addView(picture(item.optString("poster"), 12), new FrameLayout.LayoutParams(-1, -1));
        if (done) {
            frame.addView(Icons.button(this, Icons.PLAY, 0xB3000000, 38),
                    new FrameLayout.LayoutParams(dp(38), dp(38), Gravity.CENTER));
        }
        int watched = getSharedPreferences("resume", MODE_PRIVATE).getInt(url + "#percent", 0);
        if (done && watched > 0) {
            View seen = new View(this);
            seen.setBackgroundColor(Ui.RED);
            frame.addView(seen, new FrameLayout.LayoutParams(width * Math.min(100, watched) / 100,
                    dp(3), Gravity.BOTTOM | Gravity.RIGHT));
        }
        card.addView(frame, new LinearLayout.LayoutParams(width, height));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(14), 0, dp(10), 0);
        TextView title = Ui.bold(this, name, 15, Color.WHITE);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(title);
        if (series) info.addView(Ui.text(this, "الموسم " + item.optInt("season"), 12, Color.GRAY));
        String state = done ? "✓ جاهز للمشاهدة"
                : "downloading".equals(status) ? "جارٍ التنزيل " + percent + "%"
                : paused ? "متوقف مؤقتاً " + percent + "%"
                : failed ? "فشل التنزيل"
                : "removing".equals(status) ? "جارٍ الحذف" : "بانتظار التنزيل";
        info.addView(Ui.text(this, state + " • " + size(item.optLong("bytes")), 12,
                done ? Color.rgb(70, 190, 100) : failed ? Ui.RED : Color.LTGRAY));
        if (!done) {
            ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            progress.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.RED));
            progress.setProgress(percent);
            info.addView(progress, new LinearLayout.LayoutParams(-1, dp(10)));
        }
        card.addView(info, new LinearLayout.LayoutParams(0, -2, 1));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.VERTICAL);
        if (!done && !"removing".equals(status)) {
            action(actions, failed ? Icons.RETRY : paused ? Icons.DOWNLOAD : Icons.PAUSE, () -> {
                if (failed) OfflineDownloadStore.retry(this, id);
                else OfflineDownloadStore.setPaused(this, id, !paused);
                handler.postDelayed(refresh, 300);
            });
        }
        action(actions, Icons.TRASH, () -> new AlertDialog.Builder(this,
                android.R.style.Theme_Material_Dialog_Alert)
                .setMessage("هل تريد الحذف من التنزيلات؟")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حذف", (d, w) -> {
                    OfflineDownloadStore.remove(this, id);
                    handler.postDelayed(refresh, 300);
                })
                .show());
        card.addView(actions);

        card.setOnClickListener(v -> {
            if (!done) {
                Toast.makeText(this, "انتظر حتى يكتمل التنزيل", Toast.LENGTH_SHORT).show();
                return;
            }
            JSONArray playlist = new JSONArray();
            for (JSONObject other : shown) {
                if (series && "completed".equals(other.optString("status"))
                        && item.optString("series").equals(other.optString("series"))) playlist.put(other);
            }
            startActivity(new Intent(this, PlayerActivity.class)
                    .putExtra("url", url)
                    .putExtra("title", item.optString("title"))
                    .putExtra("poster", item.optString("poster"))
                    .putExtra("series", item.optString("series"))
                    .putExtra("playlist", playlist.toString()));
        });

        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(10);
        page.addView(card, p);
    }

    private void action(LinearLayout column, int icon, Runnable run) {
        ImageView button = Icons.button(this, icon, 0xFF2E2E39, 40);
        button.setOnClickListener(v -> run.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(40), dp(40));
        p.topMargin = dp(4);
        p.bottomMargin = dp(4);
        column.addView(button, p);
    }

    private int dp(int value) {
        return Ui.dp(this, value);
    }
}
