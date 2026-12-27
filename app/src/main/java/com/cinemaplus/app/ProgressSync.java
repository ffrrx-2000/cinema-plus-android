package com.cinemaplus.app;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

// مزامنة موضع المشاهدة بين الأجهزة
final class ProgressSync {
    private ProgressSync() {}

    static DocumentReference doc() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user == null ? null
                : FirebaseFirestore.getInstance().collection("users").document(user.getUid());
    }

    static void push(Context context, String url, long position, int percent) {
        long now = System.currentTimeMillis();
        context.getSharedPreferences("resume", Context.MODE_PRIVATE).edit()
                .putLong(url + "#at", now).apply();
        DocumentReference doc = doc();
        if (doc == null) return;
        Map<String, Object> item = new HashMap<>();
        item.put("position", position);
        item.put("percent", percent);
        item.put("at", now);
        doc.set(Collections.singletonMap("progress", Collections.singletonMap(url, item)),
                SetOptions.merge());
    }

    // ينسخ المواضع الأحدث من الحساب إلى الهاتف
    static void pull(Context context, DocumentSnapshot saved) {
        Object all = saved.get("progress");
        if (!(all instanceof Map)) return;
        SharedPreferences local = context.getSharedPreferences("resume", Context.MODE_PRIVATE);
        SharedPreferences.Editor edit = local.edit();
        for (Map.Entry<?, ?> entry : ((Map<?, ?>) all).entrySet()) {
            if (!(entry.getValue() instanceof Map)) continue;
            Map<?, ?> item = (Map<?, ?>) entry.getValue();
            if (!(item.get("at") instanceof Number) || !(item.get("position") instanceof Number)
                    || !(item.get("percent") instanceof Number)) continue;
            String url = String.valueOf(entry.getKey());
            long at = ((Number) item.get("at")).longValue();
            if (at <= local.getLong(url + "#at", 0)) continue;
            edit.putLong(url, ((Number) item.get("position")).longValue())
                    .putInt(url + "#percent", ((Number) item.get("percent")).intValue())
                    .putLong(url + "#at", at);
        }
        edit.apply();
    }
}
