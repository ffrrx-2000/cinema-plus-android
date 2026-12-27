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
    private boolean series;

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

        TextView title = Ui.bold(this, "التنزيلات", 22, Color.WHITE);
        title.setPadding(dp(16), dp(12), dp(16), dp(8));
        root.addView(title);
        tabs = new LinearLayout(this);
        tabs.setPadding(dp(12), 0, dp(12), dp(8));
        root.addView(tabs);

        ScrollView scroll = new ScrollView(this);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(12), 0, dp(12), dp(20));
        scroll.addView(page);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(Ui.nav(this, Ui.DOWNLOADS, false));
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
                TextView heading = Ui.bold(this, group, 16, Color.WHITE);
                heading.setPadding(dp(4), dp(14), dp(4), dp(2));
                page.addView(heading);
            }
            card(item, list);
        }
        if (working) handler.postDelayed(refresh, 1500);
    }

    private void card(JSONObject item, List<JSONObject> shown) {
        String id = item.optString("id");
        String url = item.optString("url");
        String status = item.optString("status", "queued");
        boolean done = "completed".equals(status);
        int percent = Math.max(0, Math.min(100, item.optInt("percent", 0)));
        String name = series
                ? "الموسم " + item.optInt("season") + " • الحلقة " + item.optInt("episode")
                : item.optString("title");

        LinearLayout card = new LinearLayout(this);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(10), dp(10), dp(10), dp(10));
        card.setBackground(Ui.round(this, Ui.CARD, 14));

        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setBackground(Ui.round(this, 0xFF252530, 10));
        image.setClipToOutline(true);
        PosterCache.load(this, item.optString("poster").replace("/original/", "/w342/"), image);
        card.addView(image, new LinearLayout.LayoutParams(dp(series ? 120 : 72), dp(series ? 72 : 104)));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(12), 0, dp(8), 0);
        TextView title = Ui.bold(this, name, 14, Color.WHITE);
        title.setMaxLines(2);
        info.addView(title);
        String state = done ? "مكتمل"
                : "downloading".equals(status) ? "جارٍ التنزيل " + percent + "%"
                : "stopped".equals(status) ? "متوقف مؤقتاً " + percent + "%"
                : "failed".equals(status) ? "فشل التنزيل"
                : "removing".equals(status) ? "جارٍ الحذف" : "بانتظار التنزيل";
        info.addView(Ui.text(this, state, 12, done ? Color.rgb(70, 190, 100) : Color.LTGRAY));

        int watched = getSharedPreferences("resume", MODE_PRIVATE).getInt(url + "#percent", 0);
        int bar = done ? watched : percent;
        if (bar > 0 || !done) {
            ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            progress.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.RED));
            progress.setProgress(bar);
            info.addView(progress, new LinearLayout.LayoutParams(-1, dp(8)));
        }

        LinearLayout actions = new LinearLayout(this);
        if (!done && !"removing".equals(status)) {
            boolean paused = "stopped".equals(status);
            boolean failed = "failed".equals(status);
            action(actions, failed ? "إعادة المحاولة" : paused ? "استئناف" : "إيقاف مؤقت", () -> {
                if (failed) OfflineDownloadStore.retry(this, id);
                else OfflineDownloadStore.setPaused(this, id, !paused);
                handler.postDelayed(refresh, 300);
            });
        }
        action(actions, "حذف", () -> new AlertDialog.Builder(this)
                .setMessage("هل تريد الحذف من التنزيلات؟")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حذف", (d, w) -> {
                    OfflineDownloadStore.remove(this, id);
                    handler.postDelayed(refresh, 300);
                })
                .show());
        info.addView(actions);
        card.addView(info, new LinearLayout.LayoutParams(0, -2, 1));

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
        p.topMargin = dp(8);
        page.addView(card, p);
    }

    private void action(LinearLayout row, String label, Runnable run) {
        TextView button = Ui.text(this, label, 12, Color.WHITE);
        button.setPadding(dp(14), dp(7), dp(14), dp(7));
        button.setBackground(Ui.round(this, 0xFF34343F, 16));
        button.setOnClickListener(v -> run.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.setMarginEnd(dp(8));
        p.topMargin = dp(6);
        row.addView(button, p);
    }

    private int dp(int value) {
        return Ui.dp(this, value);
    }
}
