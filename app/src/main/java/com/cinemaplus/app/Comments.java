package com.cinemaplus.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.*;

import java.util.*;

// قسم التعليقات: لكل فيلم تعليقاته الخاصة
final class Comments {

    private final Activity activity;
    private final CollectionReference comments;
    private final LinearLayout list;
    private final TextView heading;

    static void attach(Activity activity, LinearLayout page, String movieId) {
        new Comments(activity, page, movieId);
    }

    private Comments(Activity activity, LinearLayout page, String movieId) {
        this.activity = activity;
        comments = FirebaseFirestore.getInstance().collection("movies").document(movieId).collection("comments");
        // يمنع القفز إلى خانة الكتابة عند فتح الصفحة
        page.setFocusableInTouchMode(true);
        page.requestFocus();

        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(28), dp(20), 0);
        heading = text("التعليقات", 19, Color.WHITE);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(heading);

        LinearLayout composer = new LinearLayout(activity);
        composer.setGravity(Gravity.CENTER_VERTICAL);
        composer.setPadding(0, dp(12), 0, dp(6));
        EditText input = new EditText(activity);
        input.setHint("اكتب رأيك بالفيلم...");
        input.setTextSize(15);
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(Color.GRAY);
        input.setMaxLines(4);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(500)});
        input.setBackground(round(Color.rgb(26, 26, 26), 22));
        input.setPadding(dp(16), dp(10), dp(16), dp(10));
        composer.addView(input, new LinearLayout.LayoutParams(0, -2, 1));
        TextView send = text("نشر", 15, Color.WHITE);
        send.setGravity(Gravity.CENTER);
        send.setBackground(round(Color.rgb(229, 9, 20), 22));
        LinearLayout.LayoutParams side = new LinearLayout.LayoutParams(dp(64), dp(44));
        side.setMarginStart(dp(8));
        composer.addView(send, side);
        box.addView(composer);
        send.setOnClickListener(v -> send(input));

        list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        box.addView(list);
        page.addView(box, new LinearLayout.LayoutParams(-1, -2));

        // تحديث فوري للتعليقات طالما الصفحة مفتوحة
        ListenerRegistration live = comments.orderBy("at", Query.Direction.DESCENDING).limit(30)
                .addSnapshotListener((snapshot, error) -> {
                    if (snapshot != null) show(snapshot.getDocuments());
                    else toast("تعذّر تحميل التعليقات");
                });
        box.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View view) {
            }

            @Override
            public void onViewDetachedFromWindow(View view) {
                live.remove();
            }
        });
    }

    private void send(EditText input) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            toast("سجّل الدخول أولاً لتكتب تعليقاً");
            activity.startActivity(new Intent(activity, AccountActivity.class));
            return;
        }
        String value = input.getText().toString().trim();
        if (value.isEmpty()) return;
        input.setText("");
        FirebaseFirestore.getInstance().collection("users").document(user.getUid()).get()
                .addOnCompleteListener(task -> {
                    String name = task.isSuccessful() ? task.getResult().getString("name") : null;
                    if (name == null || name.isEmpty()) name = user.getDisplayName();
                    Map<String, Object> comment = new HashMap<>();
                    comment.put("uid", user.getUid());
                    comment.put("name", name == null ? "مستخدم" : name);
                    comment.put("photo", user.getPhotoUrl() == null ? "" : user.getPhotoUrl().toString());
                    comment.put("text", value);
                    comment.put("at", System.currentTimeMillis());
                    comments.add(comment).addOnFailureListener(e -> {
                        input.setText(value);
                        toast("تعذّر نشر التعليق");
                    });
                });
    }

    private void show(List<DocumentSnapshot> items) {
        list.removeAllViews();
        heading.setText("التعليقات (" + items.size() + ")");
        if (items.isEmpty()) {
            list.addView(text("كن أول من يعلّق على هذا الفيلم", 14, Color.GRAY));
        }
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        for (DocumentSnapshot item : items) {
            LinearLayout row = new LinearLayout(activity);
            row.setPadding(0, dp(10), 0, dp(6));
            ImageView photo = new ImageView(activity);
            photo.setBackground(round(Color.DKGRAY, 20));
            photo.setClipToOutline(true);
            String url = item.getString("photo");
            if (url != null && !url.isEmpty()) PosterCache.load(activity, url, photo);
            row.addView(photo, new LinearLayout.LayoutParams(dp(38), dp(38)));

            LinearLayout body = new LinearLayout(activity);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPaddingRelative(dp(10), 0, 0, 0);
            TextView name = text(item.getString("name"), 14, Color.WHITE);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            body.addView(name);
            body.addView(text(item.getString("text"), 14, Color.LTGRAY));
            boolean mine = user != null && user.getUid().equals(item.getString("uid"));
            TextView action = text(mine ? "حذف" : "إبلاغ", 12, Color.GRAY);
            action.setPadding(0, dp(4), dp(12), dp(4));
            action.setOnClickListener(v -> confirm(item, mine));
            body.addView(action, new LinearLayout.LayoutParams(-2, -2));
            row.addView(body, new LinearLayout.LayoutParams(0, -2, 1));
            list.addView(row);
        }
    }

    private void confirm(DocumentSnapshot item, boolean mine) {
        new AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                .setMessage(mine ? "حذف تعليقك؟" : "الإبلاغ عن هذا التعليق؟")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("نعم", (dialog, which) -> {
                    FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
                    if (mine) {
                        item.getReference().delete();
                    } else if (user == null) {
                        toast("سجّل الدخول أولاً");
                    } else {
                        Map<String, Object> report = new HashMap<>();
                        report.put("uid", user.getUid());
                        report.put("comment", item.getReference().getPath());
                        report.put("text", item.getString("text"));
                        FirebaseFirestore.getInstance().collection("reports").add(report)
                                .addOnSuccessListener(x -> toast("وصل البلاغ، شكراً"))
                                .addOnFailureListener(e -> toast("تعذّر الإبلاغ"));
                    }
                })
                .show();
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private void toast(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
