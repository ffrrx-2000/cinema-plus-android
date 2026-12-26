package com.cinemaplus.app;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.*;
import android.widget.*;

// صفحة الإعدادات بنفس ترتيب ملف "حسابي"
final class SettingsScreen {
    static final int GEAR = 0, MOON = 1, SHARE = 2, HELP = 3, SHIELD = 4, SEND = 5, INFO = 6,
            CHEVRON = 7, CLOSE = 8, HOME = 9, COMPASS = 10, USER = 11;
    private static final int ACCENT = Color.rgb(255, 51, 51);

    private final Activity activity;
    private final boolean light;
    private final Runnable toggleTheme;
    private final int back, card, border, ink;

    SettingsScreen(Activity activity, boolean light, Runnable toggleTheme) {
        this.activity = activity;
        this.light = light;
        this.toggleTheme = toggleTheme;
        back = light ? Color.rgb(244, 244, 246) : Color.rgb(18, 18, 18);
        card = light ? Color.WHITE : Color.rgb(26, 26, 26);
        border = light ? Color.rgb(225, 225, 228) : Color.rgb(42, 42, 42);
        ink = light ? Color.rgb(20, 20, 20) : Color.WHITE;
    }

    void show() {
        Dialog screen = new Dialog(activity, light ? android.R.style.Theme_Material_Light_NoActionBar
                : android.R.style.Theme_Material_NoActionBar);
        screen.getWindow().setStatusBarColor(back);
        screen.getWindow().setNavigationBarColor(back);

        LinearLayout page = column();
        page.setBackgroundColor(back);
        page.setPadding(dp(16), dp(8), dp(16), dp(24));
        page.addView(header("الإعدادات", screen));

        LinearLayout display = group(page);
        row(display, MOON, light ? "الوضع الداكن" : "الوضع الفاتح", () -> {
            screen.dismiss();
            toggleTheme.run();
        });
        LinearLayout help = group(page);
        row(help, SHARE, "مشاركة التطبيق", () -> activity.startActivity(Intent.createChooser(
                new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, "حمّل تطبيق Cinema Plus\nhttps://t.me/Cinma_Plus"),
                "مشاركة التطبيق")));
        row(help, HELP, "الأسئلة المتكررة", this::questions);
        row(help, SHIELD, "سياسة الخصوصية", this::privacy);
        row(help, SEND, "اتصل بنا", () -> {
            try {
                activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/Cinma_Plus")));
            } catch (Exception e) {
                Toast.makeText(activity, "تعذّر فتح الرابط", Toast.LENGTH_SHORT).show();
            }
        });
        row(help, INFO, "حول التطبيق", this::about);

        ScrollView scroll = new ScrollView(activity);
        scroll.setBackgroundColor(back);
        scroll.setFitsSystemWindows(true);
        scroll.addView(page);
        screen.setContentView(scroll);
        screen.show();
    }

    private void questions() {
        LinearLayout list = column();
        for (int i = 0; i < ASKS.length; i++) {
            int index = i;
            LinearLayout box = group(list);
            row(box, HELP, ASKS[i], () -> answer(index));
        }
        sheet("الأسئلة المتكررة", list, false);
    }

    private void answer(int index) {
        LinearLayout body = column();
        body.addView(paragraph(ANSWERS[index]));
        sheet(ASKS[index], body, true);
    }

    private void privacy() {
        LinearLayout body = column();
        for (String part : PRIVACY.split("\n+")) {
            boolean title = part.startsWith("مقدمة") && part.length() < 12 || part.matches("\\d\\..*:");
            TextView line = paragraph(part);
            if (title) {
                line.setTextColor(ACCENT);
                line.setTypeface(Typeface.DEFAULT_BOLD);
            }
            body.addView(line);
        }
        sheet("سياسة الخصوصية", body, true);
    }

    private void about() {
        LinearLayout body = column();
        TextView name = paragraph("Cinema Plus\nالإصدار v2.0");
        name.setTextSize(20);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setGravity(Gravity.CENTER);
        body.addView(name);
        body.addView(paragraph("منصة ترفيهية لمشاهدة أحدث الأفلام والمسلسلات بجودة عالية. تم تصميم هذا التطبيق لتوفير أفضل تجربة مشاهدة."));
        body.addView(paragraph("© 2025 جميع الحقوق محفوظة للمطور"));
        sheet("حول التطبيق", body, true);
    }

    // نافذة منبثقة من الأسفل
    private void sheet(String title, LinearLayout content, boolean button) {
        Dialog dialog = new Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar);
        LinearLayout box = column();
        box.setBackground(shape(card, 24));
        box.setPadding(dp(18), dp(10), dp(18), dp(20));
        box.addView(header(title, dialog));
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(content);
        box.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        if (button) {
            TextView ok = paragraph("فهمت ذلك");
            ok.setTextColor(Color.WHITE);
            ok.setGravity(Gravity.CENTER);
            ok.setBackground(shape(ACCENT, 24));
            ok.setOnClickListener(v -> dialog.dismiss());
            box.addView(ok, new LinearLayout.LayoutParams(-1, dp(48)));
        }
        FrameLayout dim = new FrameLayout(activity);
        dim.setBackgroundColor(0xAA000000);
        dim.setFitsSystemWindows(true);
        dim.setOnClickListener(v -> dialog.dismiss());
        box.setClickable(true);
        int height = activity.getResources().getDisplayMetrics().heightPixels;
        dim.addView(box, new FrameLayout.LayoutParams(-1, height * 7 / 10, Gravity.BOTTOM));
        dialog.setContentView(dim);
        dialog.show();
    }

    private View header(String title, Dialog dialog) {
        LinearLayout bar = line();
        TextView name = paragraph(title);
        name.setTextSize(19);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        bar.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        ImageView close = picture(CLOSE, ink);
        close.setOnClickListener(v -> dialog.dismiss());
        bar.addView(close, new LinearLayout.LayoutParams(dp(28), dp(28)));
        return bar;
    }

    private LinearLayout group(LinearLayout parent) {
        LinearLayout box = column();
        GradientDrawable background = shape(card, 16);
        background.setStroke(dp(1), border);
        box.setBackground(background);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(12);
        parent.addView(box, p);
        return box;
    }

    private void row(LinearLayout box, int icon, String label, Runnable click) {
        LinearLayout row = line();
        row.setPadding(dp(14), dp(6), dp(14), dp(6));
        ImageView badge = picture(icon, ACCENT);
        badge.setBackground(shape(0x22FF3333, 12));
        badge.setPadding(dp(8), dp(8), dp(8), dp(8));
        row.addView(badge, new LinearLayout.LayoutParams(dp(40), dp(40)));
        TextView name = paragraph(label);
        name.setPaddingRelative(dp(12), dp(10), dp(8), dp(10));
        row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        row.addView(picture(CHEVRON, Color.GRAY), new LinearLayout.LayoutParams(dp(18), dp(18)));
        row.setOnClickListener(v -> click.run());
        box.addView(row);
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        return layout;
    }

    private LinearLayout line() {
        LinearLayout layout = new LinearLayout(activity);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private TextView paragraph(String value) {
        TextView view = new TextView(activity);
        view.setText(value);
        view.setTextSize(16);
        view.setTextColor(ink);
        view.setLineSpacing(0, 1.3f);
        view.setPadding(0, dp(8), 0, dp(8));
        view.setTextDirection(View.TEXT_DIRECTION_RTL);
        return view;
    }

    private ImageView picture(int type, int color) {
        ImageView view = new ImageView(activity);
        view.setImageDrawable(new Icon(type, color));
        return view;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    static final class Icon extends Drawable {
        private final Path p = new Path();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        Icon(int type, int color) {
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.8f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            if (type == GEAR) {
                circle(12, 12, 3); circle(12, 12, 7);
                for (int i = 0; i < 8; i++) {
                    double a = i * Math.PI / 4;
                    float x = (float) Math.cos(a), y = (float) Math.sin(a);
                    line(12 + 7 * x, 12 + 7 * y, 12 + 10 * x, 12 + 10 * y);
                }
            } else if (type == MOON) {
                p.moveTo(20, 14.5f);
                p.cubicTo(14, 17, 7, 12, 9.7f, 4);
                p.cubicTo(5, 5.5f, 3.5f, 9, 3.5f, 12);
                p.cubicTo(3.5f, 17, 7.5f, 20.5f, 12, 20.5f);
                p.cubicTo(16, 20.5f, 19, 18, 20, 14.5f);
            } else if (type == SHARE) {
                circle(18, 5, 2.8f); circle(6, 12, 2.8f); circle(18, 19, 2.8f);
                line(8.5f, 10.5f, 15.5f, 6.5f); line(8.5f, 13.5f, 15.5f, 17.5f);
            } else if (type == HELP) {
                circle(12, 12, 9.5f);
                p.moveTo(9.2f, 9.3f);
                p.cubicTo(9.5f, 6.3f, 14.8f, 6.4f, 14.8f, 9.4f);
                p.cubicTo(14.8f, 11.6f, 12, 11.4f, 12, 14);
                line(12, 17.2f, 12, 17.3f);
            } else if (type == SHIELD) {
                p.moveTo(12, 2.5f); p.lineTo(20, 5.5f); p.lineTo(20, 11);
                p.cubicTo(20, 16.5f, 16.5f, 20, 12, 21.5f);
                p.cubicTo(7.5f, 20, 4, 16.5f, 4, 11);
                p.lineTo(4, 5.5f); p.close();
                line(8.5f, 12, 11, 14.5f); line(11, 14.5f, 15.5f, 9.5f);
            } else if (type == SEND) {
                p.moveTo(21, 3); p.lineTo(3, 10.5f); p.lineTo(10, 14); p.lineTo(13.5f, 21); p.close();
                line(10, 14, 21, 3);
            } else if (type == INFO) {
                circle(12, 12, 9.5f); line(12, 11, 12, 16.5f); line(12, 7.6f, 12, 7.7f);
            } else if (type == CHEVRON) {
                p.moveTo(15, 5); p.lineTo(8, 12); p.lineTo(15, 19);
            } else if (type == CLOSE) {
                line(6, 6, 18, 18); line(18, 6, 6, 18);
            } else if (type == HOME) {
                p.moveTo(3, 10.5f); p.lineTo(12, 3); p.lineTo(21, 10.5f); p.lineTo(21, 21);
                p.lineTo(15, 21); p.lineTo(15, 15); p.lineTo(9, 15); p.lineTo(9, 21);
                p.lineTo(3, 21); p.close();
            } else if (type == COMPASS) {
                circle(12, 12, 9.5f);
                p.moveTo(15.8f, 8.2f); p.lineTo(13.7f, 13.7f); p.lineTo(8.2f, 15.8f);
                p.lineTo(10.3f, 10.3f); p.close();
            } else {
                circle(12, 8, 4);
                p.moveTo(4, 21);
                p.cubicTo(4, 16.5f, 7.5f, 14, 12, 14);
                p.cubicTo(16.5f, 14, 20, 16.5f, 20, 21);
            }
        }

        private void circle(float x, float y, float radius) {
            p.addCircle(x, y, radius, Path.Direction.CW);
        }

        private void line(float x1, float y1, float x2, float y2) {
            p.moveTo(x1, y1);
            p.lineTo(x2, y2);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            canvas.save();
            canvas.translate(b.left, b.top);
            canvas.scale(b.width() / 24f, b.height() / 24f);
            canvas.drawPath(p, paint);
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter filter) {
            paint.setColorFilter(filter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static final String[] ASKS = {
                "ما هو Cinema Plus؟",
                "لماذا لا تظهر دقة 1080p في خيارات الجودة؟",
                "هل التطبيق يحتوي على إعلانات مزعجة؟",
                "متى ستتم إضافة ميزة تحميل الأفلام والمسلسلات؟",
                "ما هو العدد الكلي للنقاط المطلوبة للوصول إلى أعلى مستوى وهو 'الماستر'؟",
                "كيف يمكنني الحصول على شارة التوثيق (العلامة الزرقاء) بجوار اسمي؟",
                "لماذا لا تظهر صور الأفلام (البوسترات) في بعض الأحيان؟",
                "ما هي الأجهزة المدعومة لتشغيل التطبيق؟",
                "هل يمكنني تشغيل المحتوى على التلفزيون (Casting/Mirroring)؟",
                "ماذا أفعل إذا توقف الفيلم عن العمل أو واجهت مشكلة في التشغيل؟",
                "هل يتم تحديث المحتوى بانتظام؟",
                "كيف أحصل على النقاط لفتح المميزات الحصرية؟",
                "كيف أبلغ عن مشكلة فنية؟"};
    private static final String[] ANSWERS = {
                "Cinema Plus هو تطبيق لمشاهدة الأفلام والمسلسلات بجودة عالية وتقديم تجربة مستخدم فريدة.",
                "نحن نعتمد في عرض الجودة على الدقة الأصلية المتاحة في ملفات السيرفر. أي رقم جودة تراه هو انعكاس للدقة الحقيقية للمحتوى، ولا نستخدم أرقاماً وهمية لإيهام المستخدمين بدقة غير موجودة.",
                "نسعى لتقديم تجربة خالية من الإزعاج. المنصة التي نعمل عليها تفرض ظهور إعلان واحد فقط عند تثبيت التطبيق للمرة الأولى من قبل المستخدم، وبعد ذلك لن تظهر أي إعلانات أخرى.",
                "ميزة التحميل حالياً قيد التطوير. سيتم إضافتها تدريجياً وتفعيلها للمستخدمين في التحديثات القادمة لضمان أفضل أداء واستقرار للميزة.",
                "مستوى الماستر (Master) هو أعلى تصنيف في نظام التقدم ويتطلب جمع 10,000 نقطة أو أكثر. بمجرد وصولك لهذا المستوى، تكون قد فتحت جميع المميزات الحصرية في التطبيق.",
                "يتم منح شارة التوثيق تلقائياً عند إكمال ملفك الشخصي بالكامل. يجب عليك تعبئة جميع الحقول المطلوبة (الاسم، المعرف، البريد الإلكتروني، وتعيين صورة شخصية)، وعند إكمالها ستحصل على الشارة ومكافأة +150 نقطة فوراً.",
                "في بعض الأحيان، قد تواجه مشكلة في عرض صور المحتوى (البوسترات) بسبب القيود الجغرافية المفروضة من مزودي الصور في بلدك، أو بسبب حجب خدمات الإنترنت لبعض خوادم الصور. الحل المقترح: هو تفعيل تطبيق VPN على أي دولة أوروبية أو أمريكية، حيث سيتم تحميل الصور بشكل طبيعي وموثوق.",
                "التطبيق يدعم حالياً أجهزة Android ونسخ Android TV. نعمل على توسيع التوافق ليشمل المزيد من المنصات قريباً.",
                "نعم، يمكنك بث المحتوى من هاتفك إلى شاشة التلفزيون باستخدام ميزة Cast أو Mirroring (انعكاس الشاشة) المدعومة في جهازك.",
                "يُرجى محاولة مسح ذاكرة التخزين المؤقت (Cache) للتطبيق، أو التحقق من اتصالك بالإنترنت. إذا استمرت المشكلة، يمكنك الإبلاغ عن المحتوى مباشرة أو التواصل معنا عبر صفحة 'اتصل بنا'.",
                "نعم، يلتزم فريقنا بإضافة أحدث الأفلام والمسلسلات بشكل يومي ومستمر لضمان توفير مكتبة ضخمة ومتجددة للمستخدمين.",
                "يمكنك كسب النقاط من خلال مشاهدة الأفلام بالكامل، إضافة أفلام للمفضلة، وإكمال ملفك الشخصي، بالإضافة إلى المكافآت اليومية والأسبوعية.",
                "يمكنك استخدام رابط 'اتصل بنا' الموجود في صفحة حسابي للتواصل المباشر مع فريق الدعم عبر Telegram."};

    private static final String PRIVACY = "مقدمة: يلتزم تطبيق Cinema Plus بحماية خصوصية مستخدميه. نؤكد أن البيانات الشخصية يتم التعامل معها بمنتهى السرية ولا يتم بيعها أو مشاركتها مع أي طرف ثالث.\n\n1. نموذج تقديم الخدمة وخلوها من الإعلانات:\n\nتتمثل مهمة التطبيق الأساسية في توفير تجربة مشاهدة سينمائية ممتازة ومريحة بدون مقابل مادي وخالية من الإعلانات المزعجة. ولتحقيق ذلك، يقوم التطبيق بسحب الأفلام والمسلسلات من مصادر خارجية قد تحتوي على عدد كبير من الإعلانات (مثل المواقع التي تفرض أكثر من 10 إعلانات)، ثم يتم إعادة رفعها وتخزينها على خوادمنا الخاصة لضمان مشاهدة سلسلة، آمنة، وخالية من أي متطلبات مالية أو إعلانية للمستخدم.\n\n2. البيانات المجمعة لتوثيق الحساب:\n\nنقوم بجمع البيانات التي تقدمها طواعية في ملفك الشخصي (مثل الاسم، البريد الإلكتروني، المعرف، والصورة الشخصية) لغرض توثيق الحساب وتوفير تجربة مستخدم فريدة.\n\n3. سياسة الإعلانات:\n\nالتطبيق خالٍ تماماً من الإعلانات المزعجة. المنصة التي نعمل عليها تفرض إعلاناً واحداً فقط عند التثبيت الأولي للتطبيق، ولن تظهر بعدها أي إعلانات أخرى.\n\n4. بيانات الاستخدام:\n\nنقوم بجمع بيانات غير شخصية مثل سجل المشاهدة ومستوى النقاط لتطوير الخدمة وتوفير المحتوى الأنسب لك.";
}
