package com.cinemaplus.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.text.InputFilter;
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

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.BLACK);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        page.setPadding(dp(20), dp(32), dp(20), dp(32));
        scroll.addView(page);
        setContentView(scroll);
        show();
    }

    private void show() {
        page.removeAllViews();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            ImageView logo = new ImageView(this);
            logo.setImageResource(R.drawable.cinema_logo);
            page.addView(logo, size(dp(240), dp(240), 30));
            page.addView(text("سجّل دخولك لإنشاء ملفك الشخصي", 17, Color.WHITE), size(-1, -2, 12));
            page.addView(button("المتابعة بحساب Google", RED, v -> signIn()), size(-1, dp(52), 30));
        } else {
            profile(user);
        }
        library("المفضلة", "favorites");
        library("المشاهدة لاحقاً", "watchLater");
        library("سجل المشاهدة", "watchHistory");
    }

    private void profile(FirebaseUser user) {
        ImageView photo = new ImageView(this);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable circle = round(DARK, 60);
        circle.setStroke(dp(3), RED);
        photo.setBackground(circle);
        photo.setPadding(dp(3), dp(3), dp(3), dp(3));
        photo.setClipToOutline(true);
        if (user.getPhotoUrl() != null) {
            PosterCache.load(this, user.getPhotoUrl().toString().replace("=s96-c", "=s300-c"), photo);
        }
        page.addView(photo, size(dp(120), dp(120), 0));

        EditText name = field("الاسم", 30);
        name.setText(user.getDisplayName());
        EditText bio = field("نبذة عنك", 150);
        page.addView(name, size(-1, -2, 20));
        page.addView(bio, size(-1, -2, 12));
        page.addView(text(user.getEmail(), 13, Color.GRAY), size(-1, -2, 8));

        DocumentReference doc = FirebaseFirestore.getInstance().collection("users").document(user.getUid());
        doc.get().addOnSuccessListener(saved -> {
            if (saved.getString("name") != null) name.setText(saved.getString("name"));
            if (saved.getString("bio") != null) bio.setText(saved.getString("bio"));
        });

        page.addView(button("حفظ الملف الشخصي", RED, v -> {
            String value = name.getText().toString().trim();
            if (value.isEmpty()) {
                toast("اكتب اسمك");
                return;
            }
            Map<String, Object> data = new HashMap<>();
            data.put("name", value);
            data.put("bio", bio.getText().toString().trim());
            data.put("photo", user.getPhotoUrl() == null ? "" : user.getPhotoUrl().toString());
            doc.set(data, SetOptions.merge())
                    .addOnSuccessListener(x -> toast("تم الحفظ"))
                    .addOnFailureListener(e -> toast("تعذّر الحفظ"));
        }), size(-1, dp(50), 16));

        page.addView(button("تسجيل الخروج", DARK, v -> {
            FirebaseAuth.getInstance().signOut();
            CredentialManager.create(this).clearCredentialStateAsync(new ClearCredentialStateRequest(),
                    null, uiExecutor(), new CredentialManagerCallback<Void, androidx.credentials.exceptions.ClearCredentialException>() {
                        @Override
                        public void onResult(Void result) {
                        }

                        @Override
                        public void onError(androidx.credentials.exceptions.ClearCredentialException e) {
                        }
                    });
            show();
        }), size(-1, dp(46), 10));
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

    // ينفذ على الخيط الرئيسي ويعمل على كل إصدارات أندرويد
    private java.util.concurrent.Executor uiExecutor() {
        return this::runOnUiThread;
    }

    private void library(String heading, String key) {
        JSONArray movies;
        try {
            movies = new JSONObject(getIntent().getStringExtra("library")).getJSONArray(key);
        } catch (Exception e) {
            return;
        }
        if (movies.length() == 0) return;
        TextView label = text(heading + " (" + movies.length() + ")", 18, Color.WHITE);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        label.setGravity(Gravity.START);
        page.addView(label, size(-1, -2, 28));
        HorizontalScrollView scroll = new HorizontalScrollView(this);
        LinearLayout row = new LinearLayout(this);
        scroll.addView(row);
        for (int i = 0; i < Math.min(20, movies.length()); i++) {
            JSONObject movie = movies.optJSONObject(i);
            if (movie == null) continue;
            ImageView image = new ImageView(this);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setBackground(round(DARK, 10));
            image.setClipToOutline(true);
            PosterCache.load(this, movie.optString("poster").replace("/original/", "/w342/"), image);
            image.setOnClickListener(v -> open(movie.optString("id")));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(105), dp(158));
            p.setMarginEnd(dp(10));
            row.addView(image, p);
        }
        page.addView(scroll, size(-1, -2, 10));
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
        view.setBackground(round(color, 26));
        view.setOnClickListener(click);
        return view;
    }

    private TextView text(String value, int sp, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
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
