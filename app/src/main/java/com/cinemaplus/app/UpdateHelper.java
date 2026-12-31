package com.cinemaplus.app;

import android.app.Activity;
import android.app.Dialog;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.google.firebase.firestore.FirebaseFirestore;

// تحديث التطبيق من داخله
final class UpdateHelper {
    private static boolean asked;

    private UpdateHelper() {}

    static long installed(Context context) {
        try {
            android.content.pm.PackageInfo info = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    static void check(Activity activity) {
        if (asked) return;
        FirebaseFirestore.getInstance().collection("config").document("update").get()
                .addOnSuccessListener(doc -> {
                    Long code = doc.getLong("code");
                    String url = doc.getString("url");
                    if (asked || activity.isFinishing() || code == null || url == null
                            || !url.startsWith("https://") || code <= installed(activity)) return;
                    asked = true;
                    offer(activity, code, url, doc.getString("notes"));
                });
    }

    private static void offer(Activity a, long code, String url, String notes) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(Ui.dp(a, 24), Ui.dp(a, 24), Ui.dp(a, 24), Ui.dp(a, 24));
        box.setBackground(Ui.round(a, 0xFF17171E, 26));
        TextView title = Ui.bold(a, "تحديث جديد متوفر", 20, Color.WHITE);
        title.setGravity(Gravity.CENTER);
        box.addView(title);
        TextView body = Ui.text(a, notes == null || notes.isEmpty()
                ? "نسخة أحدث بتحسينات ومميزات جديدة" : notes, 14, Color.LTGRAY);
        body.setGravity(Gravity.CENTER);
        body.setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 16));
        box.addView(body);
        ProgressBar bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.RED));
        bar.setVisibility(android.view.View.GONE);
        box.addView(bar, new LinearLayout.LayoutParams(-1, Ui.dp(a, 14)));
        TextView go = Ui.bold(a, "تحديث الآن", 15, Color.WHITE);
        go.setGravity(Gravity.CENTER);
        go.setPadding(0, Ui.dp(a, 13), 0, Ui.dp(a, 13));
        go.setBackground(Ui.round(a, Ui.RED, 18));
        box.addView(go, new LinearLayout.LayoutParams(-1, -2));
        TextView later = Ui.text(a, "لاحقاً", 13, Color.GRAY);
        later.setGravity(Gravity.CENTER);
        later.setPadding(0, Ui.dp(a, 14), 0, 0);
        box.addView(later);

        Dialog dialog = new Dialog(a);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(box);
        dialog.getWindow().setBackgroundDrawable(
                new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        dialog.setCancelable(false);
        later.setOnClickListener(v -> dialog.dismiss());

        long[] job = {-1};
        boolean[] ready = {false};
        DownloadManager manager = (DownloadManager) a.getSystemService(Context.DOWNLOAD_SERVICE);
        Handler handler = new Handler(Looper.getMainLooper());
        Runnable poll = new Runnable() {
            @Override
            public void run() {
                if (!dialog.isShowing()) return;
                int status = DownloadManager.STATUS_FAILED;
                try (Cursor c = manager.query(new DownloadManager.Query().setFilterById(job[0]))) {
                    if (c.moveToFirst()) {
                        status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                        long done = c.getLong(c.getColumnIndexOrThrow(
                                DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                        long total = c.getLong(c.getColumnIndexOrThrow(
                                DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                        if (total > 0) {
                            int percent = (int) (done * 100 / total);
                            bar.setProgress(percent);
                            body.setText("جارٍ التنزيل " + percent + "%");
                        }
                    }
                }
                if (status == DownloadManager.STATUS_SUCCESSFUL) {
                    ready[0] = true;
                    bar.setProgress(100);
                    body.setText("اكتمل التنزيل");
                    go.setText("تثبيت التحديث");
                    go.setEnabled(true);
                } else if (status == DownloadManager.STATUS_FAILED) {
                    manager.remove(job[0]);
                    body.setText("تعذّر التنزيل، حاول مرة أخرى");
                    go.setText("إعادة المحاولة");
                    go.setEnabled(true);
                } else {
                    handler.postDelayed(this, 500);
                }
            }
        };
        go.setOnClickListener(v -> {
            if (Build.VERSION.SDK_INT >= 26 && !a.getPackageManager().canRequestPackageInstalls()) {
                Toast.makeText(a, "فعّل السماح بالتثبيت ثم ارجع واضغط مرة أخرى", Toast.LENGTH_LONG).show();
                a.startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + a.getPackageName())));
                return;
            }
            if (ready[0]) {
                Uri file = manager.getUriForDownloadedFile(job[0]);
                if (file != null) {
                    a.startActivity(new Intent(Intent.ACTION_VIEW)
                            .setDataAndType(file, "application/vnd.android.package-archive")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                                    | Intent.FLAG_ACTIVITY_NEW_TASK));
                }
                return;
            }
            try {
                job[0] = manager.enqueue(new DownloadManager.Request(Uri.parse(url))
                        .setTitle("تحديث Cinema+")
                        .setMimeType("application/vnd.android.package-archive")
                        .setDestinationInExternalFilesDir(a, Environment.DIRECTORY_DOWNLOADS,
                                "cinema-" + code + "-" + System.currentTimeMillis() + ".apk"));
            } catch (Exception e) {
                body.setText("رابط التحديث غير صالح");
                return;
            }
            go.setEnabled(false);
            go.setText("جارٍ التنزيل...");
            bar.setVisibility(android.view.View.VISIBLE);
            later.setText("إخفاء");
            handler.post(poll);
        });
        dialog.show();
        dialog.getWindow().setLayout(a.getResources().getDisplayMetrics().widthPixels - Ui.dp(a, 48), -2);
    }
}
