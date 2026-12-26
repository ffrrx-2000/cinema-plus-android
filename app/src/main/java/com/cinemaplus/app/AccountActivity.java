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

    private void profile(FirebaseUser user) {
        page.removeAllViews();
        String name = value("name", user.getDisplayName());
        String bio = value("bio", "");

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView photo = new ImageView(this);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setBackground(round(DARK, 50));
        photo.setClipToOutline(true);
        if (user.getPhotoUrl() != null) {
            PosterCache.load(this, user.getPhotoUrl().toString().replace("=s96-c", "=s300-c"), photo);
        }
        header.addView(photo, new LinearLayout.LayoutParams(dp(92), dp(92)));
        String[][] stats = {{"favorites", "المفضلة"}, {"watchLater", "لاحقاً"}, {"watchHistory", "شاهدت"}};
        for (String[] stat : stats) {
            header.addView(text(items(stat[0]).size() + "\n" + stat[1], 15, Color.WHITE),
                    new LinearLayout.LayoutParams(0, -2, 1));
        }
        page.addView(header, size(-1, -2, 0));

        TextView title = text(name, 19, Color.WHITE);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.START);
        page.addView(title, size(-1, -2, 14));
        if (!bio.isEmpty()) {
            TextView about = text(bio, 14, Color.LTGRAY);
            about.setGravity(Gravity.START);
            page.addView(about, size(-1, -2, 4));
        }

        LinearLayout buttons = new LinearLayout(this);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(0, dp(42), 1);
        half.setMargins(dp(4), 0, dp(4), 0);
        buttons.addView(button("تعديل الملف", DARK, v -> edit(user, name, bio)), half);
        buttons.addView(button("تسجيل الخروج", DARK, v -> {
            FirebaseAuth.getInstance().signOut();
            show();
        }), half);
        page.addView(buttons, size(-1, -2, 16));

        LinearLayout tabs = new LinearLayout(this);
        String[][] names = {{"favorites", "المفضلة"}, {"watchLater", "لاحقاً"}, {"watchHistory", "متابعة المشاهدة"}};
        for (String[] entry : names) {
            boolean selected = tab.equals(entry[0]);
            TextView view = text(entry[1], 14, selected ? Color.WHITE : Color.GRAY);
            if (selected) view.setTextColor(Color.WHITE);
            view.setBackground(round(selected ? RED : Color.TRANSPARENT, 20));
            view.setOnClickListener(v -> {
                tab = entry[0];
                profile(user);
            });
            tabs.addView(view, new LinearLayout.LayoutParams(0, dp(40), 1));
        }
        page.addView(tabs, size(-1, -2, 22));
        grid();
    }

    private void grid() {
        List<Map.Entry<String, Object>> list = new ArrayList<>(items(tab).entrySet());
        Collections.sort(list, (a, b) -> Long.compare(time(b.getValue()), time(a.getValue())));
        if (list.isEmpty()) {
            page.addView(text("لا توجد أفلام هنا بعد", 15, Color.GRAY), size(-1, -2, 40));
            return;
        }
        int width = (getResources().getDisplayMetrics().widthPixels - dp(40)) / 3;
        LinearLayout row = null;
        for (int i = 0; i < list.size(); i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                page.addView(row, size(-1, -2, 6));
            }
            String id = list.get(i).getKey();
            Map<?, ?> movie = (Map<?, ?>) list.get(i).getValue();
            String mux = movie.get("mux") == null ? "" : movie.get("mux").toString();

            FrameLayout cell = new FrameLayout(this);
            cell.setPadding(dp(3), 0, dp(3), 0);
            ImageView image = new ImageView(this);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setBackground(round(DARK, 8));
            image.setClipToOutline(true);
            PosterCache.load(this, String.valueOf(movie.get("poster")).replace("/original/", "/w342/"), image);
            cell.addView(image, new FrameLayout.LayoutParams(-1, width * 3 / 2));

            // شريط يبين أين توقفت
            String url = "https://stream.mux.com/" + mux + ".m3u8";
            int percent = getSharedPreferences("resume", MODE_PRIVATE).getInt(url + "#percent", 0);
            if (tab.equals("watchHistory") && !mux.isEmpty() && percent > 0) {
                View bar = new View(this);
                bar.setBackgroundColor(RED);
                cell.addView(bar, new FrameLayout.LayoutParams((width - dp(6)) * percent / 100, dp(4), Gravity.BOTTOM | Gravity.LEFT));
            }
            cell.setOnClickListener(v -> {
                if (mux.isEmpty()) open(id);
                else startActivityForResult(new Intent(this, MovieDetailsActivity.class)
                        .putExtra("tmdb", id).putExtra("mux", mux), 1);
            });
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.addView(cell, new LinearLayout.LayoutParams(-1, width * 3 / 2));
            if (tab.equals("watchHistory") && percent > 0) {
                long minute = getSharedPreferences("resume", MODE_PRIVATE).getLong(url, 0) / 60000;
                card.addView(text(percent >= 100 ? "اكتملت المشاهدة" : "وصلت للدقيقة " + minute, 11, Color.GRAY));
            }
            TextView name = text(movie.get("title") == null ? "" : movie.get("title").toString(), 12, Color.WHITE);
            name.setMaxLines(2);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            card.addView(name, size(-1, -2, 4));
            row.addView(card, new LinearLayout.LayoutParams(width, -2));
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

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(dp(16), dp(8), dp(16), dp(8));
        TextView brand = text("CINEMA+", 22, RED);
        brand.setTypeface(Typeface.create("sans-serif-black", Typeface.NORMAL));
        brand.setGravity(Gravity.START);
        top.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        TextView gear = text("⚙\uFE0E", 26, Color.WHITE);
        gear.setOnClickListener(v -> settings());
        top.addView(gear, new LinearLayout.LayoutParams(dp(44), dp(44)));
        root.addView(top);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout nav = new LinearLayout(this);
        TextView home = text("⌂\nالرئيسية", 13, Color.GRAY);
        home.setOnClickListener(v -> go("index.html"));
        TextView discover = text("◎\nاكتشف", 13, Color.GRAY);
        discover.setOnClickListener(v -> go("discover.html"));
        TextView mine = text("●\nحسابي", 13, RED);
        for (TextView item : new TextView[]{home, discover, mine}) {
            nav.addView(item, new LinearLayout.LayoutParams(0, dp(60), 1));
        }
        root.addView(nav);
        setContentView(root);
    }

    private void go(String file) {
        setResult(RESULT_OK, new Intent().putExtra("js", "location.href='" + file + "'"));
        finish();
    }

    private android.app.AlertDialog.Builder popup(String title) {
        return new android.app.AlertDialog.Builder(this, light()
                ? android.R.style.Theme_Material_Light_Dialog_Alert
                : android.R.style.Theme_Material_Dialog_Alert).setTitle(title);
    }

    private void settings() {
        String[] options = {light() ? "الوضع الداكن" : "الوضع الفاتح", "الأسئلة المتكررة", "سياسة الخصوصية", "حول التطبيق"};
        popup("الإعدادات").setItems(options, (d, which) -> {
            if (which == 0) {
                getSharedPreferences("settings", MODE_PRIVATE).edit().putBoolean("light", !light()).apply();
                show();
            } else if (which == 1) {
                questions();
            } else if (which == 2) {
                popup("سياسة الخصوصية").setMessage(PRIVACY).setPositiveButton("فهمت ذلك", null).show();
            } else {
                popup("حول التطبيق").setMessage("Cinema Plus\nالإصدار v2.0\n\nمنصة ترفيهية لمشاهدة أحدث الأفلام والمسلسلات بجودة عالية. تم تصميم هذا التطبيق لتوفير أفضل تجربة مشاهدة.\n\n© 2025 جميع الحقوق محفوظة للمطور")
                        .setPositiveButton("فهمت ذلك", null).show();
            }
        }).show();
    }

    private void questions() {
        String[] asks = {
                "ما هو Cinema Plus؟",
                "لماذا لا تظهر دقة 1080p في خيارات الجودة؟",
                "هل التطبيق يحتوي على إعلانات مزعجة؟",
                "متى ستتم إضافة ميزة تحميل الأفلام والمسلسلات؟",
                "ما هو العدد الكلي للنقاط المطلوبة للوصول إلى أعلى مستوى وهو 'الماستر'؟",
                "كيف يمكنني الحصول على شارة التوثيق (العلامة الزرقاء) بجوار اسمي؟",
                "لماذا لا تظهر صور الأفلام (البوسترات) في بعض الأحيان؟",
                "ما هي الأجهزة المدعومة لتشغيل التطبيق؟",
                "هل يمكنني تشغيل المحتوى على التلفزيون (Casting/Mirroring)؟",
                "ماذا أفعل إذا توقف الفيلم عن العمل أو واجهت مشكلة في التشغيل؟",
                "هل يتم تحديث المحتوى بانتظام؟",
                "كيف أحصل على النقاط لفتح المميزات الحصرية؟",
                "كيف أبلغ عن مشكلة فنية؟"};
        String[] answers = {
                "Cinema Plus هو تطبيق لمشاهدة الأفلام والمسلسلات بجودة عالية وتقديم تجربة مستخدم فريدة.",
                "نحن نعتمد في عرض الجودة على الدقة الأصلية المتاحة في ملفات السيرفر. أي رقم جودة تراه هو انعكاس للدقة الحقيقية للمحتوى، ولا نستخدم أرقاماً وهمية لإيهام المستخدمين بدقة غير موجودة.",
                "نسعى لتقديم تجربة خالية من الإزعاج. المنصة التي نعمل عليها تفرض ظهور إعلان واحد فقط عند تثبيت التطبيق للمرة الأولى من قبل المستخدم، وبعد ذلك لن تظهر أي إعلانات أخرى.",
                "ميزة التحميل حالياً قيد التطوير. سيتم إضافتها تدريجياً وتفعيلها للمستخدمين في التحديثات القادمة لضمان أفضل أداء واستقرار للميزة.",
                "مستوى الماستر (Master) هو أعلى تصنيف في نظام التقدم ويتطلب جمع 10,000 نقطة أو أكثر. بمجرد وصولك لهذا المستوى، تكون قد فتحت جميع المميزات الحصرية في التطبيق.",
                "يتم منح شارة التوثيق تلقائياً عند إكمال ملفك الشخصي بالكامل. يجب عليك تعبئة جميع الحقول المطلوبة (الاسم، المعرف، البريد الإلكتروني، وتعيين صورة شخصية)، وعند إكمالها ستحصل على الشارة ومكافأة +150 نقطة فوراً.",
                "في بعض الأحيان، قد تواجه مشكلة في عرض صور المحتوى (البوسترات) بسبب القيود الجغرافية المفروضة من مزودي الصور في بلدك، أو بسبب حجب خدمات الإنترنت لبعض خوادم الصور. الحل المقترح: هو تفعيل تطبيق VPN على أي دولة أوروبية أو أمريكية، حيث سيتم تحميل الصور بشكل طبيعي وموثوق.",
                "التطبيق يدعم حالياً أجهزة Android ونسخ Android TV. نعمل على توسيع التوافق ليشمل المزيد من المنصات قريباً.",
                "نعم، يمكنك بث المحتوى من هاتفك إلى شاشة التلفزيون باستخدام ميزة Cast أو Mirroring (انعكاس الشاشة) المدعومة في جهازك.",
                "يُرجى محاولة مسح ذاكرة التخزين المؤقت (Cache) للتطبيق، أو التحقق من اتصالك بالإنترنت. إذا استمرت المشكلة، يمكنك الإبلاغ عن المحتوى مباشرة أو التواصل معنا عبر صفحة 'اتصل بنا'.",
                "نعم، يلتزم فريقنا بإضافة أحدث الأفلام والمسلسلات بشكل يومي ومستمر لضمان توفير مكتبة ضخمة ومتجددة للمستخدمين.",
                "يمكنك كسب النقاط من خلال مشاهدة الأفلام بالكامل، إضافة أفلام للمفضلة، وإكمال ملفك الشخصي، بالإضافة إلى المكافآت اليومية والأسبوعية.",
                "يمكنك استخدام رابط 'اتصل بنا' الموجود في صفحة حسابي للتواصل المباشر مع فريق الدعم عبر Telegram."};
        popup("الأسئلة المتكررة").setItems(asks, (d, i) ->
                popup(asks[i]).setMessage(answers[i]).setPositiveButton("فهمت ذلك", (x, y) -> questions()).show()
        ).show();
    }

    private static final String PRIVACY = "مقدمة: يلتزم تطبيق Cinema Plus بحماية خصوصية مستخدميه. نؤكد أن البيانات الشخصية يتم التعامل معها بمنتهى السرية ولا يتم بيعها أو مشاركتها مع أي طرف ثالث.\n\n1. نموذج تقديم الخدمة وخلوها من الإعلانات:\n\nتتمثل مهمة التطبيق الأساسية في توفير تجربة مشاهدة سينمائية ممتازة ومريحة بدون مقابل مادي وخالية من الإعلانات المزعجة. ولتحقيق ذلك، يقوم التطبيق بسحب الأفلام والمسلسلات من مصادر خارجية قد تحتوي على عدد كبير من الإعلانات (مثل المواقع التي تفرض أكثر من 10 إعلانات)، ثم يتم إعادة رفعها وتخزينها على خوادمنا الخاصة لضمان مشاهدة سلسلة، آمنة، وخالية من أي متطلبات مالية أو إعلانية للمستخدم.\n\n2. البيانات المجمعة لتوثيق الحساب:\n\nنقوم بجمع البيانات التي تقدمها طواعية في ملفك الشخصي (مثل الاسم، البريد الإلكتروني، المعرف، والصورة الشخصية) لغرض **توثيق الحساب** وتوفير تجربة مستخدم فريدة.\n\n3. سياسة الإعلانات:\n\nالتطبيق خالٍ تماماً من الإعلانات المزعجة. المنصة التي نعمل عليها تفرض إعلاناً واحداً فقط عند التثبيت الأولي للتطبيق، ولن تظهر بعدها أي إعلانات أخرى.\n\n4. بيانات الاستخدام:\n\nنقوم بجمع بيانات غير شخصية مثل سجل المشاهدة ومستوى النقاط لتطوير الخدمة وتوفير المحتوى الأنسب لك.";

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

    // ينفذ على الخيط الرئيسي ويعمل على كل إصدارات أندرويد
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
        // يعيد تغييرات المفضلة والسجل إلى الشاشة الرئيسية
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
