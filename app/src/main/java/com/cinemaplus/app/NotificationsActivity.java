package com.cinemaplus.app;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.*;

// مركز الإشعارات: رسائل الإدارة ثم أحدث ما أضيف
public class NotificationsActivity extends Activity {
    private LinearLayout messages, additions;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Ui.BACK);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BACK);
        scroll.setFitsSystemWindows(true);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(14), dp(14), dp(14), dp(24));
        scroll.addView(page);
        setContentView(scroll);

        TextView title = Ui.bold(this, "الإشعارات  →", 22, Color.WHITE);
        title.setGravity(Gravity.RIGHT);
        title.setOnClickListener(v -> finish());
        page.addView(title, new LinearLayout.LayoutParams(-1, -2));
        messages = column(page);
        additions = column(page);
        getSharedPreferences("news", MODE_PRIVATE).edit()
                .putLong("seen", System.currentTimeMillis()).apply();

        FirebaseFirestore.getInstance().collection("news")
                .orderBy("at", Query.Direction.DESCENDING).limit(20).get()
                .addOnSuccessListener(result -> {
                    for (DocumentSnapshot doc : result.getDocuments()) message(doc);
                });

        new Thread(() -> {
            try {
                Catalog catalog = Catalog.last != null ? Catalog.last : Catalog.load();
                // الجديد على المستخدم أولاً
                Set<String> last = getSharedPreferences("fresh", MODE_PRIVATE)
                        .getStringSet("last", new HashSet<>());
                List<Catalog.Item> list = new ArrayList<>();
                List<Catalog.Item> everything = new ArrayList<>(catalog.all);
                for (List<Catalog.Item> section : catalog.sections.values()) everything.addAll(section);
                for (Catalog.Item item : everything) {
                    if (!item.soon && !list.contains(item) && last.contains(item.series + item.id)) list.add(item);
                }
                for (Catalog.Item item : catalog.playable()) if (!list.contains(item)) list.add(item);
                runOnUiThread(() -> heading(additions, "أضيف حديثاً"));
                for (int i = 0; i < Math.min(15, list.size()); i++) {
                    Catalog.Item item = list.get(i);
                    JSONObject data = new JSONObject(Catalog.fetch("https://api.themoviedb.org/3/"
                            + (item.series ? "tv/" : "movie/") + item.id
                            + "?language=ar&api_key=" + Catalog.KEY));
                    runOnUiThread(() -> addition(item, data));
                }
            } catch (Exception ignored) {
            }
        }).start();
    }

    private LinearLayout column(LinearLayout parent) {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        parent.addView(column, new LinearLayout.LayoutParams(-1, -2));
        return column;
    }

    private void heading(LinearLayout parent, String text) {
        TextView view = Ui.bold(this, text, 15, Color.LTGRAY);
        view.setGravity(Gravity.RIGHT);
        view.setPadding(dp(4), dp(18), dp(4), 0);
        parent.addView(view, new LinearLayout.LayoutParams(-1, -2));
    }

    private LinearLayout row(LinearLayout parent) {
        LinearLayout row = new LinearLayout(this);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        row.setPadding(dp(12), dp(12), dp(12), dp(12));
        row.setBackground(Ui.round(this, Ui.CARD, 18));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(10);
        parent.addView(row, p);
        return row;
    }

    private void message(DocumentSnapshot doc) {
        if (isDestroyed()) return;
        if (messages.getChildCount() == 0) heading(messages, "رسائل");
        LinearLayout row = row(messages);
        ImageView photo = new ImageView(this);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setBackground(Ui.round(this, Ui.RED, 24));
        photo.setClipToOutline(true);
        String address = doc.getString("photo");
        if (address != null && address.startsWith("https")) PosterCache.load(this, address, photo);
        row.addView(photo, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(0, 0, dp(12), 0);
        info.addView(right(Ui.bold(this, "رسالة من " + doc.getString("sender"), 14, Color.WHITE)));
        info.addView(right(Ui.text(this, String.valueOf(doc.getString("text")), 13, Color.LTGRAY)));
        Long at = doc.getLong("at");
        if (at != null) {
            info.addView(right(Ui.text(this, new SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.US)
                    .format(new Date(at)), 11, Color.GRAY)));
        }
        row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private void addition(Catalog.Item item, JSONObject data) {
        if (isDestroyed()) return;
        LinearLayout row = row(additions);
        ImageView poster = new ImageView(this);
        poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
        poster.setBackground(Ui.round(this, 0xFF2A2A34, 10));
        poster.setClipToOutline(true);
        PosterCache.load(this, item.poster.replace("/original/", "/w342/"), poster);
        row.addView(poster, new LinearLayout.LayoutParams(dp(74), dp(108)));
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(0, 0, dp(12), 0);
        TextView name = right(Ui.bold(this, item.title, 15, Color.WHITE));
        info.addView(name);
        Cards.info(this, item.id, item.series, name, new TextView(this));
        String date = data.optString(item.series ? "first_air_date" : "release_date");
        info.addView(right(Ui.text(this, (date.length() >= 4 ? date.substring(0, 4) + " • " : "")
                + String.format(Locale.US, "★ %.1f", data.optDouble("vote_average", 0)), 12, 0xFFFFCC00)));
        TextView summary = right(Ui.text(this, data.optString("overview"), 12, Color.GRAY));
        summary.setMaxLines(3);
        summary.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(summary);
        row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        row.setOnClickListener(v -> BrowseActivity.open(this, item));
    }

    private static TextView right(TextView view) {
        view.setGravity(Gravity.RIGHT);
        return view;
    }

    private int dp(int value) {
        return Ui.dp(this, value);
    }
}
