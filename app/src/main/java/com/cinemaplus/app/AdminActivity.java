package com.cinemaplus.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.HashMap;
import java.util.Map;

// إدارة التطبيق: رسالة للمستخدمين، وإطلاق تحديث. القواعد تمنع غير المدير
public class AdminActivity extends Activity {
    private LinearLayout page;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            finish();
            return;
        }
        getWindow().setStatusBarColor(Ui.BACK);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BACK);
        scroll.setFitsSystemWindows(true);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(16), dp(14), dp(16), dp(24));
        scroll.addView(page);
        setContentView(scroll);

        title("إدارة التطبيق  →", 22).setOnClickListener(v -> finish());

        title("رسالة إلى كل المستخدمين", 15);
        EditText message = field("اكتب رسالتك...", 3);
        button("إرسال الرسالة", send -> {
            String text = message.getText().toString().trim();
            if (text.isEmpty()) {
                message.setError("اكتب الرسالة");
                return;
            }
            confirm("إرسال الرسالة للجميع؟", () -> {
                Map<String, Object> news = new HashMap<>();
                news.put("text", text);
                news.put("sender", user.getDisplayName() == null ? "الإدارة" : user.getDisplayName());
                news.put("photo", user.getPhotoUrl() == null ? "" : user.getPhotoUrl().toString());
                news.put("at", System.currentTimeMillis());
                FirebaseFirestore.getInstance().collection("news").add(news)
                        .addOnSuccessListener(x -> {
                            message.setText("");
                            toast("تم الإرسال");
                        })
                        .addOnFailureListener(e -> toast("تعذّر الإرسال، تأكد من قواعد Firebase"));
            });
        });

        long code = UpdateHelper.installed(this);
        title("تحديث التطبيق", 15);
        TextView note = title("ثبّت النسخة الجديدة على هاتفك أولاً. نسختك الحالية رقم " + code, 12);
        note.setTextColor(Color.GRAY);
        EditText link = field("رابط ملف APK المباشر (https)", 1);
        EditText notes = field("ما الجديد؟ (اختياري)", 2);
        button("اطلب من الجميع التحديث إلى النسخة " + code, send -> {
            String url = link.getText().toString().trim();
            if (!url.startsWith("https://")) {
                link.setError("الصق رابطاً يبدأ بـ https");
                return;
            }
            confirm("سيظهر طلب التحديث لكل من نسخته أقدم من " + code, () -> {
                Map<String, Object> update = new HashMap<>();
                update.put("code", code);
                update.put("url", url);
                update.put("notes", notes.getText().toString().trim());
                FirebaseFirestore.getInstance().collection("config").document("update").set(update)
                        .addOnSuccessListener(x -> toast("بدأ التحديث"))
                        .addOnFailureListener(e -> toast("تعذّر، تأكد من قواعد Firebase"));
            });
        });
    }

    private TextView title(String text, int size) {
        TextView view = Ui.bold(this, text, size, Color.WHITE);
        view.setGravity(Gravity.RIGHT);
        add(view, 18);
        return view;
    }

    private EditText field(String hint, int lines) {
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setHintTextColor(Color.GRAY);
        input.setTextColor(Color.WHITE);
        input.setTextSize(14);
        input.setGravity(Gravity.RIGHT | Gravity.TOP);
        if (lines == 1) input.setSingleLine(true);
        else input.setMinLines(lines);
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        input.setBackground(Ui.round(this, Ui.CARD, 14));
        add(input, 10);
        return input;
    }

    private void button(String text, View.OnClickListener click) {
        TextView view = Ui.bold(this, text, 15, Color.WHITE);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(8), dp(14), dp(8), dp(14));
        view.setBackground(Ui.round(this, Ui.RED, 18));
        view.setOnClickListener(click);
        add(view, 12);
    }

    private void confirm(String question, Runnable yes) {
        new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
                .setMessage(question)
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("نعم", (d, w) -> yes.run())
                .show();
    }

    private void add(View view, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(top);
        page.addView(view, p);
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }

    private int dp(int value) {
        return Ui.dp(this, value);
    }
}
