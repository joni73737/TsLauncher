package com.tslauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Analog watch face for the clock widget: light dial, bold numerals, a black hand set with a
 * luminous inlay, a lime second hand, a digital window, a date window and the current weather.
 * Drawn entirely in code, so it scales to any widget size (it is always square).
 */
final class WatchFaceView extends View {
    private final int maxPx;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final SimpleDateFormat weekday = new SimpleDateFormat("EEE", Locale.US);

    private int hour;
    private int minute;
    private int second;
    private int hour24;
    private String digital = "";
    private String date = "";
    private String week = "";
    private String weatherTemp = "";
    private boolean sunny = true;

    WatchFaceView(Context context, int maxPx) {
        super(context);
        this.maxPx = maxPx;
        text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        text.setTextAlign(Paint.Align.CENTER);
    }

    void setTime(Date now) {
        Calendar c = Calendar.getInstance();
        c.setTime(now);
        hour24 = c.get(Calendar.HOUR_OF_DAY);
        hour = hour24 % 12;
        minute = c.get(Calendar.MINUTE);
        second = c.get(Calendar.SECOND);
        digital = String.format(Locale.US, "%02d:%02d:%02d", hour24, minute, second);
        date = String.format(Locale.US, "%02d-%02d", c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
        week = weekday.format(now).toUpperCase(Locale.US);
        invalidate();
    }

    /** Current temperature text and whether the sky is clear, for the small weather mark. */
    void setWeather(String temp, int code) {
        weatherTemp = temp;
        sunny = code <= 2;
        invalidate();
    }

    @Override
    protected void onMeasure(int widthSpec, int heightSpec) {
        int side = Math.min(MeasureSpec.getSize(widthSpec), maxPx);
        setMeasuredDimension(side, side);
    }

    @Override
    protected void onDraw(Canvas cv) {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        float r = Math.min(cx, cy) * 0.98f;
        float face = r * 0.9f;

        // Bezel and dial.
        paint.reset();
        paint.setAntiAlias(true);
        paint.setShader(new RadialGradient(cx, cy, r, 0xFF70747A, 0xFF2A2C30, Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, r, paint);
        paint.setShader(new RadialGradient(cx - face * 0.2f, cy - face * 0.2f, face * 1.3f,
                0xFFF1F2EE, 0xFFCFD1CB, Shader.TileMode.CLAMP));
        cv.drawCircle(cx, cy, face, paint);
        paint.setShader(null);

        // Minute track: a tick per minute, a longer one per five minutes.
        paint.setColor(0xFF4A4D52);
        paint.setStrokeWidth(Math.max(1f, r * 0.012f));
        for (int i = 0; i < 60; i++) {
            double a = Math.toRadians(i * 6);
            float len = (i % 5 == 0) ? r * 0.07f : r * 0.035f;
            float outer = face * 0.94f;
            cv.drawLine(pointX(cx, outer, a), pointY(cy, outer, a),
                    pointX(cx, outer - len, a), pointY(cy, outer - len, a), paint);
        }

        // Small minute numbers on the track, every five minutes.
        text.setColor(0xFF55585E);
        text.setTextSize(r * 0.075f);
        text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        for (int m = 5; m <= 60; m += 5) {
            double a = Math.toRadians(m * 6);
            String label = (m == 60) ? "60" : String.format(Locale.US, "%02d", m);
            drawCentred(cv, label, pointX(cx, face * 0.8f, a), pointY(cy, face * 0.8f, a));
        }

        // Bold hour numerals.
        text.setColor(0xFF111214);
        text.setTextSize(r * 0.2f);
        text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        for (int h = 1; h <= 12; h++) {
            double a = Math.toRadians(h * 30);
            drawCentred(cv, String.valueOf(h), pointX(cx, face * 0.66f, a), pointY(cy, face * 0.66f, a));
        }

        // Digital window, lower right of the centre.
        float dx = cx + face * 0.3f;
        float dy = cy + face * 0.3f;
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(0xFF2A2C30);
        paint.setStrokeWidth(Math.max(1f, r * 0.01f));
        rect.set(dx - face * 0.34f, dy - face * 0.11f, dx + face * 0.34f, dy + face * 0.11f);
        cv.drawRoundRect(rect, face * 0.03f, face * 0.03f, paint);
        paint.setStyle(Paint.Style.FILL);
        text.setColor(0xFF111214);
        text.setTextSize(face * 0.13f);
        text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        drawCentred(cv, digital, dx, dy);

        // Weather mark and temperature, top of the dial.
        float wx = cx + face * 0.04f;
        float wy = cy - face * 0.45f;
        if (sunny) {
            paint.setColor(0xFFF5A623);
            cv.drawCircle(wx, wy, face * 0.06f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, r * 0.012f));
            for (int i = 0; i < 8; i++) {
                double a = Math.toRadians(i * 45);
                cv.drawLine(pointX(wx, face * 0.085f, a), pointY(wy, face * 0.085f, a),
                        pointX(wx, face * 0.115f, a), pointY(wy, face * 0.115f, a), paint);
            }
            paint.setStyle(Paint.Style.FILL);
        } else {
            paint.setColor(0xFF9AA0A6);
            cv.drawCircle(wx - face * 0.03f, wy + face * 0.01f, face * 0.05f, paint);
            cv.drawCircle(wx + face * 0.02f, wy - face * 0.01f, face * 0.06f, paint);
            cv.drawCircle(wx + face * 0.06f, wy + face * 0.02f, face * 0.045f, paint);
        }
        text.setColor(0xFF111214);
        text.setTextSize(face * 0.11f);
        text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        if (!weatherTemp.isEmpty()) {
            drawCentred(cv, weatherTemp, wx, cy - face * 0.27f);
        }

        // Date window, lower left of the centre.
        float ax = cx - face * 0.3f;
        float ay = cy + face * 0.38f;
        text.setColor(0xFF111214);
        text.setTextSize(face * 0.14f);
        text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        drawCentred(cv, date, ax, ay - face * 0.05f);
        text.setTextSize(face * 0.12f);
        drawCentred(cv, week, ax, ay + face * 0.1f);

        // Hands: hour and minute in black with a light inlay, the second hand lime.
        double hourAngle = Math.toRadians((hour + minute / 60.0) * 30);
        double minuteAngle = Math.toRadians((minute + second / 60.0) * 6);
        double secondAngle = Math.toRadians(second * 6);
        drawHand(cv, cx, cy, hourAngle, face * 0.5f, face * 0.09f, 0xFF111214, true);
        drawHand(cv, cx, cy, minuteAngle, face * 0.78f, face * 0.06f, 0xFF111214, true);
        drawHand(cv, cx, cy, secondAngle, face * 0.86f, face * 0.018f, 0xFFE3F07A, false);

        // Centre cap.
        paint.setColor(0xFF111214);
        cv.drawCircle(cx, cy, face * 0.05f, paint);
        paint.setColor(0xFFE3F07A);
        cv.drawCircle(cx, cy, face * 0.018f, paint);
    }

    /** One hand from the centre: a rounded bar with a thin light inlay along its length. */
    private void drawHand(Canvas cv, float cx, float cy, double angle, float len, float width,
                          int color, boolean inlay) {
        cv.save();
        cv.rotate((float) Math.toDegrees(angle), cx, cy);
        paint.setColor(color);
        rect.set(cx - width / 2, cy - len, cx + width / 2, cy + len * 0.18f);
        cv.drawRoundRect(rect, width / 2, width / 2, paint);
        if (inlay) {
            paint.setColor(0xFFFFFFFF);
            rect.set(cx - width * 0.12f, cy - len * 0.86f, cx + width * 0.12f, cy - len * 0.3f);
            cv.drawRoundRect(rect, width * 0.1f, width * 0.1f, paint);
        }
        cv.restore();
    }

    /** Centres text on (x, y), using the font's metrics so the baseline is right. */
    private void drawCentred(Canvas cv, String s, float x, float y) {
        Paint.FontMetrics fm = text.getFontMetrics();
        cv.drawText(s, x, y - (fm.ascent + fm.descent) / 2f, text);
    }

    private static float pointX(float cx, float radius, double angle) {
        return cx + (float) (radius * Math.sin(angle));
    }

    private static float pointY(float cy, float radius, double angle) {
        return cy - (float) (radius * Math.cos(angle));
    }
}
