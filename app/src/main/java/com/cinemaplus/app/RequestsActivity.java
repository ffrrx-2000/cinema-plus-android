package com.cinemaplus.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.*;

// طلبات الأفلام: المستخدم يرسل ويتابع، والمدير يغيّر الحالة
public class RequestsActivity extends Activity {
    private static final String[] ORIGINS =
            {"أمريكي", "أجنبي", "عربي", "تركي", "هندي", "ياباني", "صيني", "كوري"};

    private final List<DocumentSnapshot> requests = new ArrayList<>();
    private LinearLayout page;
    private ListenerRegistration listening;
    private FirebaseUser user;
    private boolean admin, form, loaded;
    private String picture = "";
    private ImageView preview;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            finish();
            return;
        }
        admin = getIntent().getBooleanExtra("admin", false);
        getWindow().setStatusBarColor(Ui.BACK);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BACK);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        page.setPadding(dp(16), dp(12), dp(16), dp(24));
        scroll.addView(page);
        scroll.setFitsSystemWindows(true);
        setContentView(scroll);
        list();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (user == null) return;
        Query query = FirebaseFirestore.getInstance().collection("requests");
        if (!admin) query = query.whereEqualTo("uid", user.getUid());
        listening = query.addSnapshotListener((result, error) -> {
            if (result == null) {
                toast("تعذّر تحميل الطلبات");
                return;
            }
            requests.clear();
            requests.addAll(result.getDocuments());
            Collections.sort(requests, (a, b) -> Long.compare(time(b), time(a)));
            loaded = true;
            if (!form) list();
        });
    }

    @Override
    protected void onStop() {
        if (listening != null) listening.remove();
        super.onStop();
    }

    private static long time(DocumentSnapshot doc) {
        Long at = doc.getLong("at");
        return at == null ? 0 : at;
    }

    private static String value(DocumentSnapshot doc, String key) {
        String found = doc.getString(key);
        return found == null ? "" : found;
    }

    private static final int SURFACE = 0xFF17171E;
    private static final int LINE = 0x22FFFFFF;

    private android.graphics.drawable.GradientDrawable panel(int color, int radius, int stroke) {
        android.graphics.drawable.GradientDrawable shape = Ui.round(this, color, radius);
        shape.setStroke(dp(1), stroke);
        return shape;
    }

    private void heading(String title, String subtitle, Runnable back) {
        page.removeAllViews();
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView arrow = Ui.bold(this, "→", 20, Color.WHITE);
        arrow.setGravity(Gravity.CENTER);
        arrow.setBackground(panel(SURFACE, 22, LINE));
        arrow.setContentDescription("رجوع");
        arrow.setOnClickListener(v -> back.run());
        row.addView(arrow, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(0, 0, dp(14), 0);
        TextView big = Ui.bold(this, title, 22, Color.WHITE);
        big.setGravity(Gravity.RIGHT);
        TextView small = Ui.text(this, subtitle, 12, 0xFF9A9AA8);
        small.setGravity(Gravity.RIGHT);
        texts.addView(big);
        texts.addView(small);
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        add(row, -1, 0);
    }

    private void list() {
        form = false;
        heading(admin ? "طلبات المستخدمين" : "طلباتي",
                loaded ? requests.size() + " طلب" : "جارٍ التحميل...", this::finish);
        if (requests.isEmpty()) {
            TextView empty = Ui.text(this, loaded ? "لا توجد طلبات بعد" : "جارٍ التحميل...", 14, Color.GRAY);
            empty.setGravity(Gravity.CENTER);
            add(empty, -1, 50);
        }
        for (DocumentSnapshot doc : requests) card(doc);
        if (!admin) {
            TextView fresh = Ui.bold(this, "+  طلب جديد", 14, Color.WHITE);
            fresh.setPadding(dp(24), dp(11), dp(24), dp(11));
            fresh.setBackground(Ui.round(this, Ui.RED, 24));
            fresh.setOnClickListener(v -> form());
            add(fresh, -2, 18);
            ((LinearLayout.LayoutParams) fresh.getLayoutParams()).gravity = Gravity.CENTER_HORIZONTAL;
        }
    }

    private void card(DocumentSnapshot doc) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(14), dp(14), dp(14), dp(14));
        card.setBackground(panel(SURFACE, 22, LINE));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setBackground(Ui.round(this, 0xFF2A2A34, 12));
        image.setClipToOutline(true);
        try {
            byte[] bytes = Base64.decode(value(doc, "picture"), Base64.DEFAULT);
            if (bytes.length > 0) image.setImageBitmap(BitmapFactory.decodeByteArray(bytes, 0, bytes.length));
        } catch (IllegalArgumentException ignored) {
        }
        top.addView(image, new LinearLayout.LayoutParams(dp(60), dp(86)));
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(0, 0, dp(14), 0);
        TextView name = Ui.bold(this, value(doc, "name"), 17, Color.WHITE);
        name.setGravity(Gravity.RIGHT);
        info.addView(name);
        TextView meta = Ui.text(this, (value(doc, "type").isEmpty() ? "" : value(doc, "type") + " • ")
                + value(doc, "origin")
                + (value(doc, "year").isEmpty() ? "" : " • " + value(doc, "year")), 12, 0xFF9A9AA8);
        meta.setGravity(Gravity.RIGHT);
        info.addView(meta);
        top.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(top);
        card.addView(steps(value(doc, "status")), new LinearLayout.LayoutParams(-1, -2));
        if (admin) card.setOnClickListener(v -> manage(doc));
        add(card, -1, 14);
    }

    // ثلاث مراحل بأيقونات: وصل الطلب ثم العمل ثم الإضافة
    private View steps(String status) {
        int reached = "done".equals(status) ? 2 : "working".equals(status) ? 1 : 0;
        int color = reached == 2 ? 0xFF2EAD5B : reached == 1 ? 0xFF3D7BE0 : 0xFFE50914;
        String[] names = {"وصل للمطور", "جارٍ العمل", "تمت الإضافة"};
        int[] icons = {Icons.SEND, Icons.CLOCK, Icons.CHECK};
        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, dp(14), 0, 0);
        for (int i = 0; i < 3; i++) {
            LinearLayout step = new LinearLayout(this);
            step.setOrientation(LinearLayout.VERTICAL);
            step.setGravity(Gravity.CENTER_HORIZONTAL);
            View bar = new View(this);
            bar.setBackground(Ui.round(this, i <= reached ? color : 0xFF2C2C36, 2));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(4));
            bp.setMargins(dp(3), 0, dp(3), dp(8));
            step.addView(bar, bp);
            step.addView(Icons.button(this, icons[i], i <= reached ? color : 0xFF2C2C36, 30),
                    new LinearLayout.LayoutParams(dp(30), dp(30)));
            TextView label = Ui.text(this, names[i], 11, i <= reached ? Color.WHITE : 0xFF6E6E7A);
            label.setGravity(Gravity.CENTER);
            step.addView(label);
            row.addView(step, new LinearLayout.LayoutParams(0, -2, 1));
        }
        return row;
    }

    private void manage(DocumentSnapshot doc) {
        String notes = value(doc, "notes");
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(value(doc, "name"))
                .setMessage((notes.isEmpty() ? "لا توجد ملاحظات" : notes) + "\n\n" + value(doc, "email"))
                .setPositiveButton("تمت الإضافة", (d, w) -> doc.getReference().update("status", "done")
                        .addOnFailureListener(e -> toast("تعذّر التحديث")))
                .setNeutralButton("جارٍ العمل", (d, w) -> doc.getReference().update("status", "working")
                        .addOnFailureListener(e -> toast("تعذّر التحديث")))
                .setNegativeButton("حذف", (d, w) -> doc.getReference().delete()
                        .addOnFailureListener(e -> toast("تعذّر الحذف")))
                .show();
    }

    private void form() {
        form = true;
        picture = "";
        heading("طلب جديد", "أخبرنا بما تريد مشاهدته وسنعمل على إضافته", this::list);

        section("ماذا تطلب؟");
        String[] kind = {"فيلم"};
        LinearLayout kinds = new LinearLayout(this);
        List<TextView> types = new ArrayList<>();
        for (String type : new String[]{"فيلم", "مسلسل"}) {
            TextView chip = Ui.bold(this, type, 14, Color.WHITE);
            chip.setGravity(Gravity.CENTER);
            chip.setOnClickListener(v -> {
                kind[0] = type;
                for (TextView other : types) paint(other, other == v);
            });
            paint(chip, types.isEmpty());
            types.add(chip);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(44), 1);
            p.setMargins(dp(4), 0, dp(4), 0);
            kinds.addView(chip, p);
        }
        add(kinds, -1, 0);

        section("الاسم");
        EditText name = field("مثال: Interstellar", 1, 80);

        section("بلد المنشأ");
        String[] chosen = {ORIGINS[0]};
        List<TextView> chips = new ArrayList<>();
        LinearLayout row = null;
        for (int i = 0; i < ORIGINS.length; i++) {
            if (i % 4 == 0) {
                row = new LinearLayout(this);
                add(row, -1, i == 0 ? 0 : 8);
            }
            String origin = ORIGINS[i];
            TextView chip = Ui.bold(this, origin, 13, Color.WHITE);
            chip.setGravity(Gravity.CENTER);
            chip.setOnClickListener(v -> {
                chosen[0] = origin;
                for (TextView other : chips) paint(other, other == v);
            });
            paint(chip, i == 0);
            chips.add(chip);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(42), 1);
            p.setMargins(dp(4), 0, dp(4), 0);
            row.addView(chip, p);
        }

        section("سنة الإنتاج (اختياري)");
        EditText year = field("مثال: 2014", 1, 4);
        year.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        section("ملاحظات (اختياري)");
        EditText notes = field("أسماء الممثلين، الجزء، مترجم أو مدبلج...", 3, 500);

        section("صورة الفيلم (اختياري)");
        LinearLayout upload = new LinearLayout(this);
        upload.setOrientation(LinearLayout.VERTICAL);
        upload.setGravity(Gravity.CENTER);
        upload.setPadding(dp(12), dp(16), dp(12), dp(16));
        android.graphics.drawable.GradientDrawable dashed = Ui.round(this, SURFACE, 18);
        dashed.setStroke(dp(1), 0x66E50914, dp(7), dp(5));
        upload.setBackground(dashed);
        preview = new ImageView(this);
        preview.setAdjustViewBounds(true);
        preview.setVisibility(View.GONE);
        upload.addView(preview, new LinearLayout.LayoutParams(-2, dp(160)));
        TextView pick = Ui.bold(this, "＋  اختر صورة من الهاتف", 13, 0xFFFF5A63);
        pick.setGravity(Gravity.CENTER);
        pick.setPadding(0, dp(6), 0, dp(6));
        upload.addView(pick);
        upload.setOnClickListener(v -> startActivityForResult(
                new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), 9));
        add(upload, -1, 0);

        TextView send = Ui.bold(this, "إرسال الطلب", 16, Color.WHITE);
        send.setGravity(Gravity.CENTER);
        send.setPadding(0, dp(15), 0, dp(15));
        android.graphics.drawable.GradientDrawable red = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.RIGHT_LEFT,
                new int[]{0xFFFF3440, 0xFFB00610});
        red.setCornerRadius(dp(18));
        send.setBackground(red);
        add(send, -1, 24);
        send.setOnClickListener(v -> {
            String title = name.getText().toString().trim();
            if (title.isEmpty()) {
                name.setError("اكتب اسم الفيلم");
                name.requestFocus();
                return;
            }
            if (!Ui.online(this)) {
                toast("لا يوجد اتصال بالإنترنت");
                return;
            }
            send.setEnabled(false);
            send.setText("جارٍ الإرسال...");
            Map<String, Object> request = new HashMap<>();
            request.put("uid", user.getUid());
            request.put("email", user.getEmail() == null ? "" : user.getEmail());
            request.put("name", title);
            request.put("origin", chosen[0]);
            request.put("type", kind[0]);
            request.put("year", year.getText().toString().trim());
            request.put("notes", notes.getText().toString().trim());
            request.put("picture", picture);
            request.put("status", "sent");
            request.put("at", System.currentTimeMillis());
            FirebaseFirestore.getInstance().collection("requests").add(request)
                    .addOnSuccessListener(x -> {
                        toast("تم إرسال طلبك");
                        list();
                    })
                    .addOnFailureListener(e -> {
                        send.setEnabled(true);
                        send.setText("إرسال الطلب");
                        toast("تعذّر إرسال الطلب");
                    });
        });
    }

    private void paint(TextView chip, boolean on) {
        chip.setBackground(panel(on ? Ui.RED : SURFACE, 14, on ? Ui.RED : LINE));
        chip.setTextColor(on ? Color.WHITE : 0xFFB8B8C4);
    }

    private void section(String text) {
        TextView view = Ui.bold(this, text, 13, 0xFFD8D8E0);
        view.setGravity(Gravity.RIGHT);
        add(view, -1, 20);
        view.setPadding(dp(4), 0, dp(4), dp(8));
    }

    private EditText field(String hint, int lines, int max) {
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setHintTextColor(0xFF6E6E7A);
        input.setTextColor(Color.WHITE);
        input.setTextSize(15);
        input.setGravity(Gravity.RIGHT | Gravity.TOP);
        if (lines == 1) input.setSingleLine(true);
        else input.setMinLines(lines);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(max)});
        input.setPadding(dp(16), dp(14), dp(16), dp(14));
        input.setBackground(panel(SURFACE, 16, LINE));
        input.setOnFocusChangeListener((v, focused) ->
                v.setBackground(panel(SURFACE, 16, focused ? Ui.RED : LINE)));
        add(input, -1, 0);
        return input;
    }

    // نصغّر الصورة حتى تُحفظ داخل الطلب نفسه
    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != 9 || result != RESULT_OK || data == null || preview == null) return;
        Uri uri = data.getData();
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, options);
            }
            options.inJustDecodeBounds = false;
            options.inSampleSize = 1;
            while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 960) {
                options.inSampleSize *= 2;
            }
            Bitmap bitmap;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                bitmap = BitmapFactory.decodeStream(in, null, options);
            }
            float scale = Math.min(1f, 480f / Math.max(bitmap.getWidth(), bitmap.getHeight()));
            Bitmap small = Bitmap.createScaledBitmap(bitmap,
                    Math.round(bitmap.getWidth() * scale), Math.round(bitmap.getHeight() * scale), true);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            small.compress(Bitmap.CompressFormat.JPEG, 65, out);
            picture = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
            preview.setImageBitmap(small);
            preview.setVisibility(View.VISIBLE);
        } catch (Exception e) {
            toast("تعذّر قراءة الصورة");
        }
    }

    @Override
    public void onBackPressed() {
        if (form) list();
        else super.onBackPressed();
    }

    private void add(View view, int width, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(width, -2);
        p.topMargin = dp(top);
        page.addView(view, p);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private int dp(int value) {
        return Ui.dp(this, value);
    }
}
