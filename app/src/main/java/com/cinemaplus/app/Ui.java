package com.cinemaplus.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

// أدوات مشتركة لشاشات الهاتف والقائمة السفلية
final class Ui {
    static final int RED = Color.rgb(229, 9, 20);
    static final int BACK = Color.rgb(11, 11, 15);
    static final int CARD = Color.rgb(26, 26, 32);

    static final int HOME = 0, DOWNLOADS = 1, ACCOUNT = 2;

    private Ui() {}

    static int dp(Activity a, int value) {
        return Math.round(value * a.getResources().getDisplayMetrics().density);
    }

    static TextView text(Activity a, String value, int size, int color) {
        TextView view = new TextView(a);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    static TextView bold(Activity a, String value, int size, int color) {
        TextView view = text(a, value, size, color);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        return view;
    }

    static GradientDrawable round(Activity a, int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(a, radius));
        return shape;
    }

    private static boolean splashed;

    // شاشة البداية بالشعار، مرة واحدة عند تشغيل التطبيق
    static View splash(Activity a) {
        if (splashed) return null;
        splashed = true;
        int back = Color.rgb(20, 23, 54);
        android.widget.FrameLayout splash = new android.widget.FrameLayout(a);
        splash.setBackgroundColor(back);
        splash.setClickable(true);
        int width = a.getResources().getDisplayMetrics().widthPixels;
        android.widget.ImageView logo = new android.widget.ImageView(a);
        logo.setImageResource(R.drawable.cinema_logo);
        splash.addView(logo, new android.widget.FrameLayout.LayoutParams(width, width, Gravity.CENTER));
        // دمج أطراف الصورة مع الخلفية
        int clear = back & 0x00FFFFFF;
        GradientDrawable fade = new GradientDrawable();
        fade.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        fade.setGradientRadius(width / 2f);
        fade.setColors(new int[]{clear, clear, clear, back});
        View edges = new View(a);
        edges.setBackground(fade);
        splash.addView(edges, new android.widget.FrameLayout.LayoutParams(width, width, Gravity.CENTER));
        android.widget.ProgressBar spinner = new android.widget.ProgressBar(a);
        spinner.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(RED));
        android.widget.FrameLayout.LayoutParams p = new android.widget.FrameLayout.LayoutParams(
                dp(a, 42), dp(a, 42), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        p.bottomMargin = dp(a, 90);
        splash.addView(spinner, p);
        return splash;
    }

    static void choices(Activity a, android.widget.FrameLayout card, Runnable play, Runnable delete) {
        View open = card.findViewWithTag("choices");
        if (open != null) {
            card.removeView(open);
            return;
        }
        LinearLayout box = new LinearLayout(a);
        box.setTag("choices");
        box.setGravity(Gravity.CENTER);
        box.setBackground(round(a, 0xCC0B0B0F, 12));
        android.widget.ImageView watch = Icons.button(a, Icons.PLAY, RED, 38);
        watch.setContentDescription("مشاهدة");
        watch.setOnClickListener(v -> {
            card.removeView(box);
            play.run();
        });
        android.widget.ImageView remove = Icons.button(a, Icons.TRASH, 0x66FFFFFF, 38);
        remove.setContentDescription("حذف");
        remove.setOnClickListener(v -> {
            card.removeView(box);
            delete.run();
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(a, 38), dp(a, 38));
        p.setMargins(dp(a, 6), 0, dp(a, 6), 0);
        box.addView(watch, p);
        box.addView(remove, new LinearLayout.LayoutParams(p));
        card.addView(box, new android.widget.FrameLayout.LayoutParams(-1, -1));
    }

    static boolean online(android.content.Context context) {
        android.net.ConnectivityManager manager = (android.net.ConnectivityManager)
                context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE);
        android.net.NetworkInfo network = manager == null ? null : manager.getActiveNetworkInfo();
        return network != null && network.isConnected();
    }

    // يحفظ المحتوى بعيداً عن شريط الحالة وأزرار النظام
    static void insets(View root, View header) {
        root.setOnApplyWindowInsetsListener((v, in) -> {
            int top = in.getSystemWindowInsetTop();
            if (header != null) header.setPadding(header.getPaddingLeft(), top + 8,
                    header.getPaddingRight(), header.getPaddingBottom());
            v.setPadding(0, header == null ? top : 0, 0, in.getSystemWindowInsetBottom());
            return in;
        });
    }

    // شريط عائم: القسم الحالي كبسولة حمراء بأيقونة واسم
    static View nav(Activity a, int selected, boolean light) {
        LinearLayout bar = new LinearLayout(a);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(a, 8), dp(a, 8), dp(a, 8), dp(a, 8));
        GradientDrawable back = round(a, light ? Color.WHITE : Color.rgb(24, 24, 31), 32);
        back.setStroke(dp(a, 1), light ? 0x22000000 : 0x1FFFFFFF);
        bar.setBackground(back);
        bar.setElevation(dp(a, 10));

        String[] names = {"الرئيسية", "التنزيلات", "حسابي"};
        int[] icons = {Icons.HOME, Icons.DOWNLOAD, Icons.USER};
        for (int i = 0; i < names.length; i++) {
            int index = i;
            boolean on = i == selected;
            LinearLayout item = new LinearLayout(a);
            item.setGravity(Gravity.CENTER);
            item.setContentDescription(names[i]);
            item.setFocusable(true);
            if (on) {
                GradientDrawable capsule = new GradientDrawable(
                        GradientDrawable.Orientation.RIGHT_LEFT,
                        new int[]{Color.rgb(255, 52, 64), Color.rgb(176, 6, 16)});
                capsule.setCornerRadius(dp(a, 24));
                item.setBackground(capsule);
            }
            android.widget.ImageView icon = new android.widget.ImageView(a);
            icon.setImageDrawable(new Icons(icons[i], on ? Color.WHITE : Color.rgb(140, 140, 152)));
            item.addView(icon, new LinearLayout.LayoutParams(dp(a, 24), dp(a, 24)));
            if (on) {
                TextView name = bold(a, names[i], 14, Color.WHITE);
                name.setPadding(0, 0, dp(a, 8), 0);
                item.addView(name);
            }
            item.setOnClickListener(v -> {
                if (index != selected) open(a, index);
            });
            bar.addView(item, new LinearLayout.LayoutParams(0, dp(a, 48), on ? 1.6f : 1f));
        }

        android.widget.FrameLayout wrap = new android.widget.FrameLayout(a);
        wrap.setPadding(dp(a, 16), dp(a, 6), dp(a, 16), dp(a, 10));
        wrap.setClipToPadding(false);
        wrap.addView(bar, new android.widget.FrameLayout.LayoutParams(-1, -2));
        return wrap;
    }

    static void open(Activity a, int tab) {
        Intent intent;
        if (tab == HOME) {
            intent = new Intent(a, PhoneHomeActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        } else {
            intent = new Intent(a, tab == DOWNLOADS ? DownloadsActivity.class : AccountActivity.class);
        }
        a.startActivity(intent);
        // الرئيسية تبقى في الأسفل، وزر الرجوع يعود إليها
        if (!(a instanceof PhoneHomeActivity)) a.finish();
    }
}
