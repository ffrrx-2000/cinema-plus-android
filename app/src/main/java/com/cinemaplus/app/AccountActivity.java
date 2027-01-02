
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

    private String openList; // القائمة المفتوحة، أو null للصفحة الرئيسية

    private int surface() {
        return light() ? Color.rgb(242, 242, 245) : Color.rgb(22, 22, 29);
    }

    private void profile(FirebaseUser user) {
        if (openList != null) {
            category(user);
            return;
        }
        page.removeAllViews();
        page.setPadding(dp(16), dp(12), dp(16), dp(24));
        String name = value("name", user.getDisplayName());
        String bio = value("bio", "");

        TextView title = text("حسابي", 24, Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.RIGHT);
        page.addView(title, size(-1, -2, 0));

        // بطاقة الملف الشخصي
        LinearLayout card = new LinearLayout(this);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable back = new GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT,
                new int[]{Color.rgb(58, 16, 24), Color.rgb(22, 22, 29)});
        back.setCornerRadius(dp(22));
        card.setBackground(back);
        ImageView photo = new ImageView(this);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setBackground(round(RED, 34));
        photo.setClipToOutline(true);
        if (user.getPhotoUrl() != null) {
            PosterCache.load(this, user.getPhotoUrl().toString().replace("=s96-c", "=s300-c"), photo);
        }
        card.addView(photo, new LinearLayout.LayoutParams(dp(68), dp(68)));
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(10), 0, dp(14), 0);
        TextView who = Ui.bold(this, name, 18, Color.WHITE);
        who.setGravity(Gravity.RIGHT);
        info.addView(who);
        String line = bio.isEmpty() ? (user.getEmail() == null ? "" : user.getEmail()) : bio;
        TextView about = Ui.text(this, line, 12, Color.LTGRAY);
        about.setGravity(Gravity.RIGHT);
        about.setMaxLines(2);
        info.addView(about);
        card.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(Ui.bold(this, "تعديل", 13, Color.rgb(255, 69, 80)));
        card.setOnClickListener(v -> edit(user, name, bio));
        page.addView(card, size(-1, -2, 14));

        LinearLayout library = group();
        String[][] lists = {{"favorites", "المفضلة"}, {"watchLater", "المشاهدة لاحقاً"},
                {"watchHistory", "سجل المشاهدة"}};
        for (String[] entry : lists) {
            item(library, entry[1], String.valueOf(items(entry[0]).size()), () -> {
                openList = entry[0];
                profile(user);
            });
        }
        item(library, "التنزيلات", String.valueOf(OfflineDownloadStore.getMovies(this).length()),
                () -> Ui.open(this, Ui.DOWNLOADS));
        item(library, "قوائمي", String.valueOf(items("lists").size()), () -> {
            openList = "lists";
            profile(user);
        });
        item(library, "طلب فيلم أو مسلسل", "", () -> startActivity(new Intent(this, RequestsActivity.class)));
        // يظهر للمدير فقط: من له مستند في admins
        FirebaseFirestore.getInstance().collection("admins").document(user.getUid()).get()
                .addOnSuccessListener(found -> {
                    if (found.exists()) {
                        item(library, "طلبات المستخدمين", "", () -> startActivity(
                                new Intent(this, RequestsActivity.class).putExtra("admin", true)));
                        item(library, "إدارة التطبيق", "", () -> startActivity(
                                new Intent(this, AdminActivity.class)));
                    }
                });

        LinearLayout settings = group();
        boolean allowed = android.os.Build.VERSION.SDK_INT < 24 || ((android.app.NotificationManager)
                getSystemService(NOTIFICATION_SERVICE)).areNotificationsEnabled();
        item(settings, "الإشعارات", allowed ? "مفعّلة" : "متوقفة", this::openNotifications);
        item(settings, "المظهر", light() ? "فاتح" : "داكن", () -> {
            getSharedPreferences("settings", MODE_PRIVATE).edit().putBoolean("light", !light()).apply();
            show();
        });
        int quality = getSharedPreferences("settings", MODE_PRIVATE).getInt("download_quality", 0);
        item(settings, "جودة التنزيل", quality == 0 ? "اسأل دائماً" : quality + "p",
                () -> chooseQuality(user));

        LinearLayout more = group();
        item(more, "الإعدادات والمساعدة", "", () -> new SettingsScreen(this, light(), () -> {
            getSharedPreferences("settings", MODE_PRIVATE).edit().putBoolean("light", !light()).apply();
            show();
        }).show());
        item(more, "تسجيل الخروج", "", () -> new android.app.AlertDialog.Builder(this,
                R.style.CinemaDialog)
                .setMessage("هل تريد تسجيل الخروج؟")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("خروج", (d, w) -> {
                    FirebaseAuth.getInstance().signOut();
                    show();
                })
                .show());
        ((TextView) ((LinearLayout) more.getChildAt(more.getChildCount() - 1)).getChildAt(0))
                .setTextColor(RED);
    }

    private LinearLayout group() {
        LinearLayout group = new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setBackground(round(surface(), 18));
        page.addView(group, size(-1, -2, 14));
        return group;
    }

    private void item(LinearLayout group, String label, String value, Runnable run) {
        if (group.getChildCount() > 0) {
            View divider = new View(this);
            divider.setBackgroundColor(0x18888888);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(1));
            p.setMargins(dp(16), 0, dp(16), 0);
            group.addView(divider, p);
        }
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(15), dp(16), dp(15));
        TextView name = text(label, 15, Color.WHITE);
        name.setGravity(Gravity.RIGHT);
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(text(value + "  ‹", 14, Color.GRAY));
        row.setFocusable(true);
        row.setOnClickListener(v -> run.run());
        group.addView(row);
    }

    private void openNotifications() {
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getPackageName()));
        } else {
            startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + getPackageName())));
        }
    }

    private void chooseQuality(FirebaseUser user) {
        int[] values = {0, 360, 480, 720, 1080};
        String[] names = {"اسأل دائماً", "360p", "480p", "720p", "1080p"};
        int current = getSharedPreferences("settings", MODE_PRIVATE).getInt("download_quality", 0);
        int selected = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i] == current) selected = i;
        }
        QualityPicker.choose(this, "جودة التنزيل", java.util.Arrays.asList(names), selected, which -> {
            getSharedPreferences("settings", MODE_PRIVATE).edit()
                    .putInt("download_quality", values[which]).apply();
            profile(user);
        });
    }

    // شبكة أفلام القائمة المختارة
    private void category(FirebaseUser user) {
        page.removeAllViews();
        page.setPadding(dp(10), dp(12), dp(10), dp(24));
        if (openList.equals("lists")) {
            myLists(user);
            return;
        }
        TextView title = text((openList.startsWith("list:") ? openList.substring(5)
                : openList.equals("favorites") ? "المفضلة"
                : openList.equals("watchLater") ? "المشاهدة لاحقاً" : "سجل المشاهدة") + "  →", 20, Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.RIGHT);
        title.setPadding(dp(6), 0, dp(6), dp(8));
        title.setOnClickListener(v -> {
            openList = null;
            profile(user);
        });
        page.addView(title, size(-1, -2, 0));

        Map<String, Object> entries = openList.startsWith("list:")
                ? named(openList.substring(5)) : items(openList);
        List<Map.Entry<String, Object>> list = new ArrayList<>(entries.entrySet());
        Collections.sort(list, (a, b) -> Long.compare(time(b.getValue()), time(a.getValue())));
        if (list.isEmpty()) {
            page.addView(text("لا توجد أفلام هنا بعد", 15, Color.GRAY), size(-1, -2, 40));
            return;
        }
        int width = (getResources().getDisplayMetrics().widthPixels - dp(20)) / 3;
        LinearLayout row = null;
        for (int i = 0; i < list.size(); i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                page.addView(row, size(-1, -2, 8));
            }
            String id = list.get(i).getKey();
            Map<?, ?> movie = (Map<?, ?>) list.get(i).getValue();
            String mux = movie.get("mux") == null ? "" : movie.get("mux").toString();
            boolean series = Boolean.TRUE.equals(movie.get("series"));
            FrameLayout cell = new FrameLayout(this);
            cell.setPadding(dp(4), 0, dp(4), 0);
            ImageView image = new ImageView(this);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setBackground(round(DARK, 12));
            image.setClipToOutline(true);
            PosterCache.load(this, String.valueOf(movie.get("poster")).replace("/original/", "/w342/"), image);
            cell.addView(image, new FrameLayout.LayoutParams(-1, -1));
            String url = mux.startsWith("http") ? mux
                    : "https://stream.mux.com/" + (mux.contains(".m3u8") ? mux : mux + ".m3u8");
            int percent = getSharedPreferences("resume", MODE_PRIVATE).getInt(url + "#percent", 0);
            if (openList.equals("watchHistory")) {
                View track = new View(this);
                track.setBackgroundColor(0xAA666666);
                cell.addView(track, new FrameLayout.LayoutParams(width - dp(8), dp(4),
                        Gravity.BOTTOM | Gravity.LEFT));
                View bar = new View(this);
                bar.setBackgroundColor(RED);
                cell.addView(bar, new FrameLayout.LayoutParams((width - dp(8)) * Math.min(100, percent) / 100,
                        dp(4), Gravity.BOTTOM | Gravity.LEFT));
            }
            cell.setContentDescription(String.valueOf(movie.get("title")));
            Runnable play = () -> {
                if (series) startActivity(new Intent(this, MainActivity.class)
                        .putExtra("web", "series/" + id + ".html"));
                else if (mux.isEmpty()) open(id);
                else startActivityForResult(new Intent(this, MovieDetailsActivity.class)
                        .putExtra("tmdb", id).putExtra("mux", mux), 1);
            };
            String from = openList;
            cell.setOnClickListener(v -> Ui.choices(this, cell, play, () -> {
                com.google.firebase.firestore.FieldPath path = from.startsWith("list:")
                        ? com.google.firebase.firestore.FieldPath.of("lists", from.substring(5), id)
                        : com.google.firebase.firestore.FieldPath.of(from, id);
                Lists.doc().update(path, com.google.firebase.firestore.FieldValue.delete())
                        .addOnSuccessListener(x -> show());
            }));
            LinearLayout column = new LinearLayout(this);
            column.setOrientation(LinearLayout.VERTICAL);
            column.addView(cell, new LinearLayout.LayoutParams(width, width * 3 / 2));
            TextView name = text(movie.get("title") == null ? "" : String.valueOf(movie.get("title")),
                    12, Color.WHITE);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            TextView year = text("", 11, Color.GRAY);
            column.addView(name, size(width, -2, 4));
            column.addView(year, size(width, -2, 0));
            Cards.info(this, id, series, name, year);
            row.addView(column, new LinearLayout.LayoutParams(width, -2));
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> named(String name) {
        Object value = items("lists").get(name);
        return value instanceof Map ? (Map<String, Object>) value : new HashMap<>();
    }

    private void confirm(String question, Runnable yes) {
        new android.app.AlertDialog.Builder(this, R.style.CinemaDialog)
                .setMessage(question)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("نعم", (d, w) -> yes.run())
                .show();
    }

    // صفحة "قوائمي": إنشاء وفتح وحذف
    private void myLists(FirebaseUser user) {
        TextView title = text("قوائمي  →", 20, Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.RIGHT);
        title.setOnClickListener(v -> {
            openList = null;
            profile(user);
        });
        page.addView(title, size(-1, -2, 0));
        LinearLayout box = group();
        for (String name : items("lists").keySet()) {
            item(box, name, String.valueOf(named(name).size()), () -> {
                openList = "list:" + name;
                profile(user);
            });
            box.getChildAt(box.getChildCount() - 1).setOnLongClickListener(v -> {
                confirm("حذف القائمة " + name + "؟", () -> Lists.doc().update(
                        com.google.firebase.firestore.FieldPath.of("lists", name),
                        com.google.firebase.firestore.FieldValue.delete())
                        .addOnSuccessListener(x -> show()));
                return true;
            });
        }
        LinearLayout add = group();
        item(add, "＋ إنشاء قائمة جديدة", "", () -> Lists.ask(this, name -> {
            Lists.doc().set(java.util.Collections.singletonMap("lists",
                    java.util.Collections.singletonMap(name, new HashMap<String, Object>())),
                    com.google.firebase.firestore.SetOptions.mergeFieldPaths(java.util.Collections.singletonList(
                            com.google.firebase.firestore.FieldPath.of("lists", name))))
                    .addOnSuccessListener(x -> show());
        }));
        page.addView(text("أضف الأفلام من صفحة الفيلم، أو بالضغط المطوّل في البحث. "
                + "الضغط المطوّل هنا يحذف", 12, Color.GRAY), size(-1, -2, 16));
    }

    @Override
    public void onBackPressed() {
        if (openList != null && FirebaseAuth.getInstance().getCurrentUser() != null) {
            openList = openList.startsWith("list:") ? "lists" : null;
            profile(FirebaseAuth.getInstance().getCurrentUser());
        } else {
            super.onBackPressed();
        }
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
        for (EditText input : new EditText[]{name, bio}) {
            input.setBackgroundResource(R.drawable.dialog_input);
            input.setTextColor(Color.WHITE);
            input.setHintTextColor(Color.GRAY);
            input.setGravity(Gravity.RIGHT);
        }
        box.addView(name, size(-1, -2, 0));
        box.addView(bio, size(-1, -2, 12));
        new android.app.AlertDialog.Builder(this, R.style.CinemaDialog)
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
