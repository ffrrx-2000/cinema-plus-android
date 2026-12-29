
package com.cinemaplus.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.text.InputFilter;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import androidx.credentials.*;
import androidx.credentials.exceptions.GetCredentialException;

import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.google.firebase.auth.*;
import com.google.firebase.firestore.*;

import org.json.*;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.regex.*;

public class AccountActivity extends Activity {

    private static final int RED = Color.rgb(229, 9, 20);
    private static final int DARK = Color.rgb(24, 24, 24);
    private LinearLayout page;
    private ScrollView scroll;
    private FrameLayout welcome;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.BLACK);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        page.setPadding(dp(20), dp(32), dp(20), dp(32));
        scroll.addView(page);
        setContentView(scroll);
    }

    private String tab = "favorites";
    private DocumentSnapshot data;

    @Override
    protected void onResume() {
        super.onResume();
        show();
    }

    private void show() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            if (welcome == null) buildWelcome();
            getWindow().setStatusBarColor(Color.BLACK);
            getWindow().setNavigationBarColor(Color.BLACK);
            getWindow().getDecorView().setSystemUiVisibility(0);
            setContentView(welcome);
            return;
        }
        shell();
        DocumentReference doc = document(user);
        importOld(doc);
        doc.get().addOnSuccessListener(saved -> {
            data = saved;
            ProgressSync.pull(this, saved);
            profile(user);
        }).addOnFailureListener(e -> toast("تعذّر تحميل الملف الشخصي"));
    }

    // شاشة الترحيب: جدار ملصقات من مكتبتك
    private void buildWelcome() {
        int width = getResources().getDisplayMetrics().widthPixels;
        welcome = new FrameLayout(this);
        welcome.setBackgroundColor(Color.BLACK);

        LinearLayout wall = new LinearLayout(this);
        wall.setOrientation(LinearLayout.VERTICAL);
        wall.setRotation(-8);
        wall.setScaleX(1.3f);
        wall.setScaleY(1.3f);
        List<ImageView> posters = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            LinearLayout row = new LinearLayout(this);
            for (int j = 0; j < 3; j++) {
                ImageView image = new ImageView(this);
                image.setScaleType(ImageView.ScaleType.CENTER_CROP);
                image.setBackground(round(DARK, 8));
                image.setClipToOutline(true);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(width / 3 - dp(8), width / 2 - dp(12));
                p.setMargins(dp(4), dp(4), dp(4), dp(4));
                row.addView(image, p);
                posters.add(image);
            }
            wall.addView(row);
        }
        welcome.addView(wall, new FrameLayout.LayoutParams(-1, -2));

        View shade = new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x55000000, 0xCC000000, Color.BLACK, Color.BLACK}));
        welcome.addView(shade, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        content.setPadding(dp(28), 0, dp(28), dp(36));
        SpannableString brand = new SpannableString("CINEMA+");
        brand.setSpan(new ForegroundColorSpan(RED), 6, 7, 0);
        TextView logo = text("", 40, Color.WHITE);
        logo.setText(brand);
        logo.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        logo.setLetterSpacing(0.08f);
        content.addView(logo, size(-1, -2, 0));
        content.addView(text("عالمك السينمائي في حساب واحد", 19, Color.WHITE), size(-1, -2, 8));
        content.addView(text("احفظ مفضلتك، وأكمل المشاهدة، وشارك رأيك", 14, Color.GRAY), size(-1, -2, 8));

        SpannableString label = new SpannableString("G    المتابعة بحساب Google");
        label.setSpan(new ForegroundColorSpan(Color.rgb(66, 133, 244)), 0, 1, 0);
        label.setSpan(new RelativeSizeSpan(1.4f), 0, 1, 0);
        TextView google = button("", Color.WHITE, v -> signIn());
        google.setText(label);
        google.setTextColor(Color.rgb(30, 30, 30));
        content.addView(google, size(-1, dp(56), 28));
        welcome.addView(content, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        new Thread(() -> {
            try (InputStream in = new URL("https://ffrrx-2000.github.io/cinema-plas-bot/discover.html").openStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                Matcher m = Pattern.compile("https://image\\.tmdb\\.org/t/p/\\w+/\\w+\\.jpg")
                        .matcher(out.toString("UTF-8"));
                LinkedHashSet<String> found = new LinkedHashSet<>();
                while (found.size() < 12 && m.find()) found.add(m.group().replace("/original/", "/w342/"));
                runOnUiThread(() -> {
                    int i = 0;
                    for (String url : found) PosterCache.load(this, url, posters.get(i++));
                });
            } catch (IOException ignored) {
            }
        }).start();
    }

    private DocumentReference document(FirebaseUser user) {
        return FirebaseFirestore.getInstance().collection("users").document(user.getUid());
    }

    // ينقل المحفوظات القديمة من الهاتف إلى الحساب مرة واحدة
    private void importOld(DocumentReference doc) {
        if (getSharedPreferences("account", MODE_PRIVATE).getBoolean(doc.getId(), false)) return;
        try {
            JSONObject library = new JSONObject(getIntent().getStringExtra("library"));
            Map<String, Object> all = new HashMap<>();
            for (String key : new String[]{"favorites", "watchLater", "watchHistory"}) {
                JSONArray movies = library.getJSONArray(key);
                Map<String, Object> items = new HashMap<>();
                for (int i = 0; i < movies.length(); i++) {
                    JSONObject movie = movies.getJSONObject(i);
                    Map<String, Object> item = new HashMap<>();
                    item.put("title", movie.optString("title"));
                    item.put("poster", movie.optString("poster"));
                    item.put("at", (long) i);
                    items.put(movie.getString("id"), item);
                }
                if (!items.isEmpty()) all.put(key, items);
            }
            doc.set(all, SetOptions.merge());
            getSharedPreferences("account", MODE_PRIVATE).edit().putBoolean(doc.getId(), true).apply();
        } catch (Exception ignored) {
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> items(String key) {
        Object value = data.get(key);
        return value instanceof Map ? (Map<String, Object>) value : new HashMap<>();
    }

    private String value(String key, String fallback) {
        String saved = data.getString(key);
        return saved == null ? fallback : saved;
    }

    // ترتيب الصفحة: الملف، ثم التنزيلات والإشعارات، ثم صفوف أفقية
    private void profile(FirebaseUser user) {
        page.removeAllViews();
        page.setPadding(0, dp(4), 0, dp(24));
        String name = value("name", user.getDisplayName());
        String bio = value("bio", "");

        ImageView photo = new ImageView(this);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setBackground(round(DARK, 10));
        photo.setClipToOutline(true);
        if (user.getPhotoUrl() != null) {
            PosterCache.load(this, user.getPhotoUrl().toString().replace("=s96-c", "=s300-c"), photo);
        }
        page.addView(photo, new LinearLayout.LayoutParams(dp(84), dp(84)));
        TextView title = text(name + "  ⌄", 20, Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(dp(16), dp(8), dp(16), dp(2));
        page.addView(title, size(-2, -2, 2));
        if (!bio.isEmpty()) page.addView(text(bio, 12, Color.GRAY), size(-1, -2, 0));
        View.OnClickListener menu = v -> accountMenu(user, name, bio);
        photo.setOnClickListener(menu);
        title.setOnClickListener(menu);

        shortcut(Icons.BELL, Color.rgb(229, 9, 20), "الإشعارات", 20, v -> {
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName()));
            } else {
                startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:" + getPackageName())));
            }
        });
        shortcut(Icons.DOWNLOAD, Color.rgb(68, 89, 220), "التنزيلات", 6,
                v -> Ui.open(this, Ui.DOWNLOADS));

        shelf("watchHistory", "متابعة المشاهدة", true);
        shelf("favorites", "الأفلام التي أعجبتك", false);
        shelf("watchLater", "قائمتي", false);
    }

    private void shortcut(int icon, int color, String label, int top, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(8), dp(16), dp(8));
        row.addView(Icons.button(this, icon, color, 46), new LinearLayout.LayoutParams(dp(46), dp(46)));
        TextView name = text(label, 16, Color.WHITE);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setGravity(Gravity.RIGHT);
        name.setPadding(0, 0, dp(14), 0);
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(text("‹", 26, Color.GRAY));
        row.setOnClickListener(click);
        page.addView(row, size(-1, -2, top));
    }

    private void shelf(String key, String heading, boolean resume) {
        TextView head = text(heading, 17, Color.WHITE);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        head.setGravity(Gravity.RIGHT);
        head.setPadding(dp(16), 0, dp(16), dp(8));
        page.addView(head, size(-1, -2, 22));

        List<Map.Entry<String, Object>> list = new ArrayList<>(items(key).entrySet());
        Collections.sort(list, (a, b) -> Long.compare(time(b.getValue()), time(a.getValue())));
        if (list.isEmpty()) {
            TextView empty = text("لا يوجد شيء هنا بعد", 13, Color.GRAY);
            empty.setGravity(Gravity.RIGHT);
            empty.setPadding(dp(16), 0, dp(16), 0);
            page.addView(empty, size(-1, -2, 0));
            return;
        }

        HorizontalScrollView slider = new HorizontalScrollView(this);
        slider.setHorizontalScrollBarEnabled(false);
        LinearLayout line = new LinearLayout(this);
        line.setPadding(dp(12), 0, dp(12), 0);
        slider.addView(line);
        for (Map.Entry<String, Object> entry : list) {
            String id = entry.getKey();
            Map<?, ?> movie = (Map<?, ?>) entry.getValue();
            String mux = movie.get("mux") == null ? "" : movie.get("mux").toString();

            FrameLayout cell = new FrameLayout(this);
            ImageView image = new ImageView(this);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setBackground(round(DARK, 6));
            image.setClipToOutline(true);
            PosterCache.load(this, String.valueOf(movie.get("poster")).replace("/original/", "/w342/"), image);
            cell.addView(image, new FrameLayout.LayoutParams(-1, -1));

            if (resume) {
                String url = "https://stream.mux.com/" + mux + ".m3u8";
                int percent = getSharedPreferences("resume", MODE_PRIVATE).getInt(url + "#percent", 0);
                cell.addView(Icons.button(this, Icons.PLAY, 0x99000000, 40),
                        new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER));
                View track = new View(this);
                track.setBackgroundColor(0xAA666666);
                cell.addView(track, new FrameLayout.LayoutParams(-1, dp(3), Gravity.BOTTOM));
                View bar = new View(this);
                bar.setBackgroundColor(RED);
                cell.addView(bar, new FrameLayout.LayoutParams(dp(112) * Math.min(100, percent) / 100,
                        dp(3), Gravity.BOTTOM | Gravity.LEFT));
            }
            cell.setContentDescription(String.valueOf(movie.get("title")));
            cell.setOnClickListener(v -> {
                if (mux.isEmpty()) open(id);
                else startActivityForResult(new Intent(this, MovieDetailsActivity.class)
                        .putExtra("tmdb", id).putExtra("mux", mux), 1);
            });
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(112), dp(164));
            p.setMargins(dp(4), 0, dp(4), 0);
            line.addView(cell, p);
        }
        page.addView(slider, size(-1, -2, 0));
    }

    private void accountMenu(FirebaseUser user, String name, String bio) {
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setItems(new String[]{"تعديل الملف", "تسجيل الخروج"}, (dialog, which) -> {
                    if (which == 0) {
                        edit(user, name, bio);
                    } else {
                        FirebaseAuth.getInstance().signOut();
                        show();
                    }
                })
                .show();
    }

    private static long time(Object movie) {
        Object at = movie instanceof Map ? ((Map<?, ?>) movie).get("at") : null;
        return at instanceof Number ? ((Number) at).longValue() : 0;
    }

    private void edit(FirebaseUser user, String currentName, String currentBio) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(16), dp(16), 0);
        EditText name = field("الاسم", 30);
        name.setText(currentName);
        EditText bio = field("نبذة عنك", 150);
        bio.setText(currentBio);
        box.addView(name, size(-1, -2, 0));
        box.addView(bio, size(-1, -2, 12));
        new android.app.AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("تعديل الملف الشخصي")
                .setView(box)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("حفظ", (dialog, which) -> {
                    Map<String, Object> changes = new HashMap<>();
                    changes.put("name", name.getText().toString().trim());
                    changes.put("bio", bio.getText().toString().trim());
                    document(user).set(changes, SetOptions.merge())
                            .addOnSuccessListener(x -> show())
                            .addOnFailureListener(e -> toast("تعذّر الحفظ"));
                })
                .show();
    }

    private boolean light() {
        return FirebaseAuth.getInstance().getCurrentUser() != null
                && getSharedPreferences("settings", MODE_PRIVATE).getBoolean("light", false);
    }

    // رأس الصفحة والشريط السفلي مثل باقي الأقسام
    private void shell() {
        int back = light() ? Color.WHITE : Color.BLACK;
        getWindow().setStatusBarColor(back);
        getWindow().setNavigationBarColor(back);
        getWindow().getDecorView().setSystemUiVisibility(light() ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : 0);
        if (scroll.getParent() != null) ((android.view.ViewGroup) scroll.getParent()).removeView(scroll);
        scroll.setBackgroundColor(back);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackgroundColor(back);
        root.setFitsSystemWindows(true);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(8), dp(16), dp(8));
        TextView brand = text("صفحتي", 24, Color.WHITE);
        brand.setTypeface(Typeface.DEFAULT_BOLD);
        brand.setGravity(Gravity.RIGHT);
        top.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView search = new ImageView(this);
        search.setImageResource(android.R.drawable.ic_menu_search);
        search.setColorFilter(light() ? Color.BLACK : Color.WHITE);
        search.setContentDescription("بحث");
        search.setPadding(dp(8), dp(8), dp(8), dp(8));
        search.setOnClickListener(v -> startActivity(new Intent(this, BrowseActivity.class)));
        top.addView(search, new LinearLayout.LayoutParams(dp(44), dp(44)));
        ImageView gear = new ImageView(this);
        gear.setImageDrawable(new SettingsScreen.Icon(SettingsScreen.GEAR, light() ? Color.BLACK : Color.WHITE));
        gear.setPadding(dp(8), dp(8), dp(8), dp(8));
        gear.setOnClickListener(v -> new SettingsScreen(this, light(), () -> {
            getSharedPreferences("settings", MODE_PRIVATE).edit().putBoolean("light", !light()).apply();
            show();
        }).show());
        top.addView(gear, new LinearLayout.LayoutParams(dp(44), dp(44)));
        root.addView(top);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        root.addView(Ui.nav(this, Ui.ACCOUNT, light()));
        setContentView(root);
    }

    private void signIn() {
        GetCredentialRequest request = new GetCredentialRequest.Builder()
                .addCredentialOption(new GetSignInWithGoogleOption.Builder(
                        getString(R.string.default_web_client_id)).build())
                .build();
        CredentialManager.create(this).getCredentialAsync(this, request, new CancellationSignal(),
                uiExecutor(), new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse response) {
                        try {
                            String token = GoogleIdTokenCredential
                                    .createFrom(response.getCredential().getData()).getIdToken();
                            FirebaseAuth.getInstance()
                                    .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                                    .addOnSuccessListener(x -> show())
                                    .addOnFailureListener(e -> toast("تعذّر تسجيل الدخول"));
                        } catch (Exception e) {
                            toast("تعذّر تسجيل الدخول");
                        }
                    }

                    @Override
                    public void onError(GetCredentialException e) {
                        toast("لم يكتمل الدخول: " + e.getMessage());
                    }
                });
    }

    private java.util.concurrent.Executor uiExecutor() {
        return this::runOnUiThread;
    }

    // يبحث عن رابط الفيلم في المكتبة ثم يفتح صفحته
    private void open(String id) {
        if (!id.matches("\\d+")) return;
        new Thread(() -> {
            String mux = null;
            try (InputStream in = new URL("https://ffrrx-2000.github.io/cinema-plas-bot/discover.html").openStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                Matcher m = Pattern.compile("movie\\.html\\?tmdb=" + id + "&(?:amp;)?mux=([A-Za-z0-9_-]+)")
                        .matcher(out.toString("UTF-8"));
                if (m.find()) mux = m.group(1);
            } catch (IOException ignored) {
            }
            String found = mux;
            runOnUiThread(() -> startActivityForResult(new Intent(this, MovieDetailsActivity.class)
                    .putExtra("tmdb", id).putExtra("mux", found), 1));
        }).start();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (data != null) setResult(RESULT_OK, data);
    }

    private EditText field(String hint, int max) {
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.GRAY);
        input.setTextSize(16);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        input.setBackground(round(DARK, 12));
        input.setPadding(dp(16), dp(14), dp(16), dp(14));
        return input;
    }

    private TextView button(String label, int color, View.OnClickListener click) {
        TextView view = text(label, 16, Color.WHITE);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        if (color == RED) view.setTextColor(Color.WHITE);
        if (color == DARK && light()) color = Color.rgb(232, 232, 232);
        view.setBackground(round(color, 26));
        view.setOnClickListener(click);
        return view;
    }

    private TextView text(String value, int sp, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        if (light() && color == Color.WHITE) color = Color.BLACK;
        else if (light() && color == Color.LTGRAY) color = Color.DKGRAY;
        view.setTextColor(color);
        view.setGravity(Gravity.CENTER);
        return view;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private LinearLayout.LayoutParams size(int w, int h, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.topMargin = dp(top);
        return p;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
