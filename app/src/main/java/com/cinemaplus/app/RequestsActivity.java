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

    private void heading(String title, Runnable back) {
        page.removeAllViews();
        TextView view = Ui.bold(this, title + "  →", 22, Color.WHITE);
        view.setGravity(Gravity.RIGHT);
        view.setOnClickListener(v -> back.run());
        page.addView(view, new LinearLayout.LayoutParams(-1, -2));
    }

    private void list() {
        form = false;
        heading(admin ? "طلبات المستخدمين" : "طلباتي", this::finish);
        if (requests.isEmpty()) {
            TextView empty = Ui.text(this, loaded ? "لا توجد طلبات بعد" : "جارٍ التحميل...", 14, Color.GRAY);
            empty.setGravity(Gravity.CENTER);
            add(empty, -1, 50);
        }
        for (DocumentSnapshot doc : requests) card(doc);
        if (!admin) {
            TextView fresh = Ui.bold(this, "+  اطلب فيلم جديد", 14, Color.WHITE);
            fresh.setPadding(dp(24), dp(11), dp(24), dp(11));
            fresh.setBackground(Ui.round(this, Ui.RED, 24));
            fresh.setOnClickListener(v -> form());
            add(fresh, -2, 18);
            ((LinearLayout.LayoutParams) fresh.getLayoutParams()).gravity = Gravity.CENTER_HORIZONTAL;
        }
    }

    private void card(DocumentSnapshot doc) {
        LinearLayout card = new LinearLayout(this);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(10), dp(10), dp(10), dp(10));
        card.setBackground(Ui.round(this, Ui.CARD, 18));

        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setBackground(Ui.round(this, 0xFF2A2A34, 10));
        image.setClipToOutline(true);
        try {
            byte[] bytes = Base64.decode(value(doc, "picture"), Base64.DEFAULT);
            if (bytes.length > 0) image.setImageBitmap(BitmapFactory.decodeByteArray(bytes, 0, bytes.length));
        } catch (IllegalArgumentException ignored) {
        }
        card.addView(image, new LinearLayout.LayoutParams(dp(56), dp(80)));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(0, 0, dp(12), 0);
        TextView name = Ui.bold(this, value(doc, "name"), 15, Color.WHITE);
        name.setGravity(Gravity.RIGHT);
        info.addView(name);
        String details = value(doc, "origin")
                + (value(doc, "year").isEmpty() ? "" : " • " + value(doc, "year"));
        TextView meta = Ui.text(this, details, 12, Color.GRAY);
        meta.setGravity(Gravity.RIGHT);
        info.addView(meta);
        info.addView(badge(value(doc, "status")), new LinearLayout.LayoutParams(-2, -2));
        card.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        if (admin) card.setOnClickListener(v -> manage(doc));
        add(card, -1, 10);
    }

    // شعار الحالة: أيقونة ملونة مع وصف قصير
    private View badge(String status) {
        boolean done = "done".equals(status);
        boolean working = "working".equals(status);
        int color = done ? 0xFF2EAD5B : working ? 0xFF3D7BE0 : 0xFF8A4FD0;
        LinearLayout badge = new LinearLayout(this);
        badge.setGravity(Gravity.CENTER_VERTICAL);
        badge.setPadding(dp(4), dp(4), dp(12), dp(4));
        badge.setBackground(Ui.round(this, (color & 0x00FFFFFF) | 0x33000000, 16));
        badge.addView(Icons.button(this, done ? Icons.CHECK : working ? Icons.CLOCK : Icons.SEND, color, 24),
                new LinearLayout.LayoutParams(dp(24), dp(24)));
        TextView label = Ui.bold(this, done ? "تمت الإضافة" : working ? "جارٍ العمل على الإضافة"
                : "وصل طلبك إلى المطور", 11, Color.WHITE);
        label.setPadding(0, 0, dp(8), 0);
        badge.addView(label);
        return badge;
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
        heading("طلب فيلم", this::list);
        EditText name = field("اسم الفيلم", 1, 80);
        add(label("نوع الفيلم"), -1, 14);
        Spinner origin = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_dropdown_item, ORIGINS);
        origin.setAdapter(adapter);
        origin.setBackground(Ui.round(this, 0xFFDDDDE2, 14));
        origin.setPopupBackgroundResource(android.R.color.white);
        add(origin, -1, 6);
        EditText year = field("سنة الفيلم (اختياري)", 1, 4);
        year.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        EditText notes = field("ملاحظات أخرى عن الفيلم (اختياري)", 4, 500);

        TextView choose = Ui.text(this, "＋ إضافة صورة الفيلم (اختياري)", 14, Color.LTGRAY);
        choose.setGravity(Gravity.CENTER);
        choose.setPadding(0, dp(14), 0, dp(14));
        choose.setBackground(Ui.round(this, Ui.CARD, 14));
        choose.setOnClickListener(v -> startActivityForResult(
                new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), 9));
        add(choose, -1, 12);
        preview = new ImageView(this);
        preview.setAdjustViewBounds(true);
        preview.setVisibility(View.GONE);
        add(preview, -1, 8);
        preview.getLayoutParams().height = dp(170);

        TextView send = Ui.bold(this, "إرسال الطلب", 16, Color.WHITE);
        send.setGravity(Gravity.CENTER);
        send.setPadding(0, dp(14), 0, dp(14));
        send.setBackground(Ui.round(this, Ui.RED, 26));
        add(send, -1, 22);
        send.setOnClickListener(v -> {
            String title = name.getText().toString().trim();
            if (title.isEmpty()) {
                name.setError("اكتب اسم الفيلم");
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
            request.put("origin", origin.getSelectedItem().toString());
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

    private TextView label(String text) {
        TextView view = Ui.text(this, text, 13, Color.GRAY);
        view.setGravity(Gravity.RIGHT);
        return view;
    }

    private EditText field(String hint, int lines, int max) {
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setHintTextColor(Color.GRAY);
        input.setTextColor(Color.WHITE);
        input.setTextSize(15);
        input.setGravity(Gravity.RIGHT | Gravity.TOP);
        if (lines == 1) input.setSingleLine(true);
        else input.setMinLines(lines);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(max)});
        input.setPadding(dp(16), dp(13), dp(16), dp(13));
        input.setBackground(Ui.round(this, Ui.CARD, 14));
        add(input, -1, 12);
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
