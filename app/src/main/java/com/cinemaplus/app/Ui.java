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

    static View nav(Activity a, int selected, boolean light) {
        LinearLayout bar = new LinearLayout(a);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        bar.setBackgroundColor(light ? Color.WHITE : Color.rgb(16, 16, 21));
        String[] names = {"الرئيسية", "التنزيلات", "حسابي"};
        int[] icons = {SettingsScreen.HOME, 0, SettingsScreen.USER};
        for (int i = 0; i < names.length; i++) {
            int index = i;
            int color = i == selected ? RED : Color.GRAY;
            TextView item = text(a, names[i], 12, color);
            item.setGravity(Gravity.CENTER);
            android.graphics.drawable.Drawable icon;
            if (i == DOWNLOADS) {
                icon = a.getDrawable(android.R.drawable.stat_sys_download_done).mutate();
                icon.setTint(color);
            } else {
                icon = new SettingsScreen.Icon(icons[i], color);
            }
            icon.setBounds(0, 0, dp(a, 24), dp(a, 24));
            item.setCompoundDrawables(null, icon, null, null);
            item.setPadding(0, dp(a, 8), 0, 0);
            item.setOnClickListener(v -> {
                if (index != selected) open(a, index);
            });
            bar.addView(item, new LinearLayout.LayoutParams(0, dp(a, 60), 1));
        }
        return bar;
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
