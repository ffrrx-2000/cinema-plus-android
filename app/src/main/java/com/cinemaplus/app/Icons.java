package com.cinemaplus.app;

import android.app.Activity;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;

// أيقونات مرسومة بشبكة 24×24
final class Icons extends Drawable {
    static final int PLAY = 0, PAUSE = 1, DOWNLOAD = 2, TRASH = 3, RETRY = 4, HOME = 5, USER = 6, BELL = 7, CHECK = 8, SEND = 9, CLOCK = 10, INFO = 11;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int type;

    Icons(int type, int color) {
        this.type = type;
        paint.setColor(color);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(2f);
    }

    // زر دائري يحمل الأيقونة
    static ImageView button(Activity a, int type, int background, int size) {
        ImageView view = new ImageView(a);
        view.setImageDrawable(new Icons(type, Color.WHITE));
        view.setBackground(Ui.round(a, background, size / 2));
        int pad = Ui.dp(a, size / 4);
        view.setPadding(pad, pad, pad, pad);
        return view;
    }

    @Override
    public void draw(Canvas canvas) {
        Rect b = getBounds();
        canvas.save();
        canvas.translate(b.left, b.top);
        canvas.scale(b.width() / 24f, b.height() / 24f);
        Path path = new Path();
        if (type == PLAY) {
            paint.setStyle(Paint.Style.FILL_AND_STROKE);
            path.moveTo(8, 5);
            path.lineTo(19, 12);
            path.lineTo(8, 19);
            path.close();
        } else {
            paint.setStyle(Paint.Style.STROKE);
            if (type == PAUSE) {
                path.moveTo(8, 6);
                path.lineTo(8, 18);
                path.moveTo(16, 6);
                path.lineTo(16, 18);
            } else if (type == DOWNLOAD) {
                path.moveTo(12, 4);
                path.lineTo(12, 15);
                path.moveTo(7, 11);
                path.lineTo(12, 16);
                path.lineTo(17, 11);
                path.moveTo(5, 20);
                path.lineTo(19, 20);
            } else if (type == HOME) {
                path.moveTo(4, 11);
                path.lineTo(12, 4);
                path.lineTo(20, 11);
                path.moveTo(6, 10);
                path.lineTo(6, 20);
                path.lineTo(10, 20);
                path.lineTo(10, 14);
                path.lineTo(14, 14);
                path.lineTo(14, 20);
                path.lineTo(18, 20);
                path.lineTo(18, 10);
            } else if (type == USER) {
                path.addCircle(12, 8, 4, Path.Direction.CW);
                path.addArc(new RectF(5, 14, 19, 27), 180, 180);
            } else if (type == BELL) {
                path.moveTo(5, 17);
                path.lineTo(7, 15);
                path.lineTo(7, 10);
                path.cubicTo(7, 3, 17, 3, 17, 10);
                path.lineTo(17, 15);
                path.lineTo(19, 17);
                path.close();
                path.moveTo(10, 20);
                path.lineTo(14, 20);
            } else if (type == CHECK) {
                path.moveTo(5, 13);
                path.lineTo(10, 18);
                path.lineTo(19, 7);
            } else if (type == SEND) {
                path.moveTo(12, 19);
                path.lineTo(12, 5);
                path.moveTo(6, 11);
                path.lineTo(12, 5);
                path.lineTo(18, 11);
            } else if (type == CLOCK) {
                path.addCircle(12, 12, 8, Path.Direction.CW);
                path.moveTo(12, 7);
                path.lineTo(12, 12);
                path.lineTo(16, 14);
            } else if (type == INFO) {
                path.moveTo(12, 11);
                path.lineTo(12, 17);
                path.moveTo(12, 7);
                path.lineTo(12, 7.2f);
                path.addCircle(12, 12, 9, Path.Direction.CW);
            } else if (type == TRASH) {
                path.moveTo(4, 7);
                path.lineTo(20, 7);
                path.moveTo(9, 7);
                path.lineTo(9, 4);
                path.lineTo(15, 4);
                path.lineTo(15, 7);
                path.moveTo(6, 7);
                path.lineTo(7, 20);
                path.lineTo(17, 20);
                path.lineTo(18, 7);
            } else {
                path.addArc(new RectF(5, 5, 19, 19), -30, 300);
                path.moveTo(18, 3);
                path.lineTo(18, 9);
                path.lineTo(12, 9);
            }
        }
        canvas.drawPath(path, paint);
        canvas.restore();
    }

    @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
