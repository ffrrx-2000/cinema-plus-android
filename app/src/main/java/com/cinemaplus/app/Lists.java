package com.cinemaplus.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.EditText;
import android.widget.Toast;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.*;

// قوائم المستخدم الخاصة: users/{uid}.lists.{اسم القائمة}.{رقم العمل}
final class Lists {
    private Lists() {}

    static DocumentReference doc() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user == null ? null
                : FirebaseFirestore.getInstance().collection("users").document(user.getUid());
    }

    static void add(Activity a, String id, String title, String poster, String mux, boolean series) {
        DocumentReference doc = doc();
        if (doc == null) {
            toast(a, "سجّل الدخول من «حسابي» لإنشاء قوائم");
            return;
        }
        Map<String, Object> item = new HashMap<>();
        item.put("title", title);
        item.put("poster", poster);
        item.put("mux", mux == null ? "" : mux);
        item.put("series", series);
        item.put("at", System.currentTimeMillis());
        doc.get().addOnSuccessListener(saved -> {
            if (a.isDestroyed()) return;
            List<String> names = new ArrayList<>();
            Object lists = saved.get("lists");
            if (lists instanceof Map) {
                for (Object name : ((Map<?, ?>) lists).keySet()) names.add(String.valueOf(name));
            }
            names.add("＋ قائمة جديدة");
            new AlertDialog.Builder(a, R.style.CinemaDialog)
                    .setTitle("أضف إلى قائمة")
                    .setItems(names.toArray(new String[0]), (d, which) -> {
                        if (which < names.size() - 1) put(a, names.get(which), id, item);
                        else ask(a, name -> put(a, name, id, item));
                    })
                    .show();
        }).addOnFailureListener(e -> toast(a, "تعذّر تحميل قوائمك"));
    }

    interface Named {
        void name(String value);
    }

    static void ask(Activity a, Named then) {
        EditText input = new EditText(a);
        input.setHint("اسم القائمة");
        input.setTextColor(0xFFFFFFFF);
        input.setHintTextColor(0xFF888888);
        input.setSingleLine(true);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(30)});
        new AlertDialog.Builder(a, R.style.CinemaDialog)
                .setTitle("قائمة جديدة")
                .setView(framed(a, input))
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("إنشاء", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (!name.isEmpty()) then.name(name);
                })
                .show();
    }

    private static android.view.View framed(Activity a, EditText input) {
        input.setBackgroundResource(R.drawable.dialog_input);
        input.setGravity(android.view.Gravity.RIGHT);
        android.widget.FrameLayout box = new android.widget.FrameLayout(a);
        box.setPadding(Ui.dp(a, 22), Ui.dp(a, 12), Ui.dp(a, 22), Ui.dp(a, 4));
        box.addView(input);
        return box;
    }

    private static void put(Activity a, String list, String id, Map<String, Object> item) {
        doc().set(Collections.singletonMap("lists",
                Collections.singletonMap(list, Collections.singletonMap(id, item))), SetOptions.merge());
        toast(a, "تمت الإضافة إلى " + list);
    }

    private static void toast(Activity a, String text) {
        Toast.makeText(a, text, Toast.LENGTH_SHORT).show();
    }
}
