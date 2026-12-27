package com.cinemaplus.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;

import java.util.*;

// شاشة البحث، وشاشة "عرض الكل" لأي قسم
public class BrowseActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Catalog.Item> shown = new ArrayList<>();
    private Catalog catalog;
    private BaseAdapter adapter;
    private TextView status;
    private String section;
    private Runnable waiting;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        section = getIntent().getStringExtra("section");
        getWindow().setStatusBarColor(Ui.BACK);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BACK);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        Ui.insets(root, null);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(12), dp(10), dp(12), dp(10));
        TextView back = Ui.bold(this, "→", 24, Color.WHITE);
        back.setPadding(dp(8), 0, dp(12), 0);
        back.setOnClickListener(v -> finish());
        top.addView(back);
        EditText input = null;
        if (section == null) {
            input = new EditText(this);
            input.setHint("ابحث عن فيلم أو مسلسل");
            input.setHintTextColor(Color.GRAY);
            input.setTextColor(Color.WHITE);
            input.setTextSize(16);
            input.setSingleLine(true);
            input.setBackground(Ui.round(this, Ui.CARD, 22));
            input.setPadding(dp(18), dp(11), dp(18), dp(11));
            top.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        } else {
            top.addView(Ui.bold(this, section, 19, Color.WHITE));
        }
        root.addView(top);

        status = Ui.text(this, "جارٍ التحميل...", 14, Color.LTGRAY);
        status.setPadding(dp(16), 0, dp(16), dp(6));
        root.addView(status);

        GridView grid = new GridView(this);
        grid.setNumColumns(3);
        grid.setHorizontalSpacing(dp(8));
        grid.setVerticalSpacing(dp(8));
        grid.setPadding(dp(10), 0, dp(10), dp(16));
        int cell = (getResources().getDisplayMetrics().widthPixels - dp(36)) / 3;
        adapter = new BaseAdapter() {
            public int getCount() { return shown.size(); }
            public Object getItem(int i) { return shown.get(i); }
            public long getItemId(int i) { return i; }

            public View getView(int i, View old, ViewGroup parent) {
                ImageView image = old instanceof ImageView ? (ImageView) old : new ImageView(BrowseActivity.this);
                image.setLayoutParams(new AbsListView.LayoutParams(-1, cell * 3 / 2));
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                image.setBackground(Ui.round(BrowseActivity.this, Ui.CARD, 12));
                image.setClipToOutline(true);
                image.setImageDrawable(null);
                image.setContentDescription(shown.get(i).title);
                PosterCache.load(BrowseActivity.this, shown.get(i).poster.replace("/original/", "/w342/"), image);
                return image;
            }
        };
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((p, v, i, id) -> open(this, shown.get(i)));
        root.addView(grid, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);

        EditText search = input;
        new Thread(() -> {
            try {
                Catalog loaded = Catalog.last != null ? Catalog.last : Catalog.load();
                // صفحة "عرض الكل" في الموقع إن وجدت، وإلا عناصر القسم
                List<Catalog.Item> list = section == null ? null : loaded.full(section);
                runOnUiThread(() -> {
                    catalog = loaded;
                    if (search == null) show(list, "");
                    else listen(search);
                });
            } catch (Exception e) {
                runOnUiThread(() -> status.setText("تعذّر التحميل، تأكد من الاتصال"));
            }
        }).start();
    }

    static void open(Activity a, Catalog.Item item) {
        if (item.series) {
            a.startActivity(new Intent(a, MainActivity.class).putExtra("web", "series/" + item.id + ".html"));
        } else {
            a.startActivity(new Intent(a, MovieDetailsActivity.class)
                    .putExtra("tmdb", item.id).putExtra("mux", item.mux));
        }
    }

    private void show(List<Catalog.Item> list, String note) {
        shown.clear();
        shown.addAll(list);
        adapter.notifyDataSetChanged();
        status.setText(note);
        status.setVisibility(note.isEmpty() ? View.GONE : View.VISIBLE);
    }

    // البحث بالعربي والإنجليزي: أسماء المكتبة مع بحث TMDB
    private void listen(EditText input) {
        Runnable update = () -> {
            String typed = input.getText().toString().trim();
            String query = Catalog.normalize(typed);
            handler.removeCallbacks(waiting);
            if (query.length() < 2) {
                show(catalog.all, "");
                return;
            }
            List<Catalog.Item> found = new ArrayList<>();
            for (Catalog.Item item : catalog.all) {
                if (item.words.contains(query)) found.add(item);
            }
            show(found, "جارٍ البحث...");
            waiting = () -> new Thread(() -> {
                Set<String> ids = new HashSet<>();
                try {
                    org.json.JSONArray answer = new org.json.JSONObject(Catalog.fetch(
                            "https://api.themoviedb.org/3/search/multi?language=ar&api_key=" + Catalog.KEY
                                    + "&query=" + java.net.URLEncoder.encode(typed, "UTF-8")))
                            .getJSONArray("results");
                    for (int i = 0; i < answer.length(); i++) {
                        org.json.JSONObject item = answer.getJSONObject(i);
                        ids.add("tv".equals(item.optString("media_type")) + item.optString("id"));
                    }
                } catch (Exception ignored) {
                }
                runOnUiThread(() -> {
                    if (!input.getText().toString().trim().equals(typed)) return;
                    for (Catalog.Item item : catalog.all) {
                        if (ids.contains(item.series + item.id) && !found.contains(item)) found.add(item);
                    }
                    show(found, found.isEmpty() ? "لا توجد نتائج" : "النتائج: " + found.size());
                });
            }).start();
            handler.postDelayed(waiting, 500);
        };
        input.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence c, int a, int b, int d) {}
            public void onTextChanged(CharSequence c, int a, int b, int d) {}
            public void afterTextChanged(android.text.Editable text) { update.run(); }
        });
        update.run();
        input.requestFocus();
        input.postDelayed(() -> ((android.view.inputmethod.InputMethodManager)
                getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(input, 0), 200);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private int dp(int value) {
        return Ui.dp(this, value);
    }
}
