package com.placement.predictor.ui;

import android.content.Context;
import android.graphics.*;
import android.util.AttributeSet;
import android.view.View;

import com.placement.predictor.utils.ScreenTracker;

import java.util.List;

/**
 * WeekBarChart — Custom View that draws a 7-day stacked bar chart.
 *
 * Each bar shows:
 *   • Red portion   = distraction minutes
 *   • Green portion = productive minutes
 *   • Grey portion  = other screen time
 *
 * Today is highlighted with a slightly bolder bar.
 * Labels below each bar show the day (Mon, Tue…) and total time.
 */
public class WeekBarChart extends View {

    private List<ScreenTracker.DailySummary> data;

    // Paints
    private final Paint distractionPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint productivePaint  = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint otherPaint       = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint          = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint        = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subTextPaint     = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint todayPaint       = new Paint(Paint.ANTI_ALIAS_FLAG);

    public WeekBarChart(Context context) { super(context); init(); }
    public WeekBarChart(Context context, AttributeSet attrs) { super(context, attrs); init(); }

    private void init() {
        distractionPaint.setColor(Color.parseColor("#E74C3C"));
        productivePaint.setColor( Color.parseColor("#27AE60"));
        otherPaint.setColor(      Color.parseColor("#BDC3C7"));
        bgPaint.setColor(         Color.parseColor("#F0F0F0"));
        todayPaint.setColor(      Color.parseColor("#3498DB20")); // translucent blue highlight

        textPaint.setColor(Color.parseColor("#2C3E50"));
        textPaint.setTextSize(28f);
        textPaint.setTextAlign(Paint.Align.CENTER);

        subTextPaint.setColor(Color.parseColor("#7F8C8D"));
        subTextPaint.setTextSize(22f);
        subTextPaint.setTextAlign(Paint.Align.CENTER);
    }

    public void setData(List<ScreenTracker.DailySummary> data) {
        this.data = data;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (data == null || data.isEmpty()) return;

        int w = getWidth();
        int h = getHeight();

        float labelH  = 52f;   // space at the bottom for day label + time
        float topPad  = 20f;
        float chartH  = h - labelH - topPad;

        int   n       = data.size();
        float barW    = (w - 40f) / (n * 1.6f);
        float gapW    = barW * 0.6f;
        float x       = 20f + gapW / 2f;

        // Find max minutes to scale bars
        int maxMin = 1;
        for (ScreenTracker.DailySummary d : data) {
            if (d.totalMinutes > maxMin) maxMin = d.totalMinutes;
        }

        // Draw bars — data is ordered daysAgo 0..6, so reverse for left=oldest
        for (int i = data.size() - 1; i >= 0; i--) {
            ScreenTracker.DailySummary day = data.get(i);
            boolean isToday = (day.daysAgo == 0);

            float totalH  = chartH * day.totalMinutes      / maxMin;
            float distH   = chartH * day.distractionMinutes/ maxMin;
            float prodH   = chartH * day.productiveMinutes / maxMin;
            float otherH  = Math.max(0, totalH - distH - prodH);

            float barBottom = topPad + chartH;
            float barLeft   = x;
            float barRight  = x + barW;

            // Today highlight background
            if (isToday) {
                canvas.drawRect(barLeft - 4, topPad - 4,
                        barRight + 4, barBottom + labelH - 8, todayPaint);
            }

            // Empty background bar
            canvas.drawRoundRect(new RectF(barLeft, topPad, barRight, barBottom),
                    6f, 6f, bgPaint);

            // Stacked fill: distraction (top), productive (middle), other (bottom)
            float fillTop = barBottom;

            // Other (grey) — drawn first, at the bottom
            if (otherH > 0) {
                float top = fillTop - otherH;
                canvas.drawRoundRect(new RectF(barLeft, top, barRight, fillTop),
                        6f, 6f, otherPaint);
                fillTop = top;
            }

            // Productive (green)
            if (prodH > 0) {
                float top = fillTop - prodH;
                canvas.drawRoundRect(new RectF(barLeft, top, barRight, fillTop),
                        6f, 6f, productivePaint);
                fillTop = top;
            }

            // Distraction (red) — on top
            if (distH > 0) {
                float top = fillTop - distH;
                canvas.drawRoundRect(new RectF(barLeft, top, barRight, fillTop),
                        6f, 6f, distractionPaint);
            }

            // Day label
            float labelY = barBottom + 22f;
            textPaint.setTypeface(isToday ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            canvas.drawText(day.label, x + barW / 2f, labelY, textPaint);

            // Total time below day label
            if (day.totalMinutes > 0) {
                canvas.drawText(ScreenTracker.formatMinutes(day.totalMinutes),
                        x + barW / 2f, labelY + 26f, subTextPaint);
            }

            x += barW + gapW;
        }

        // Legend — bottom right
        float lx = w - 180f;
        float ly = 16f;
        drawLegendDot(canvas, lx, ly,      distractionPaint, "Distraction");
        drawLegendDot(canvas, lx, ly + 22, productivePaint,  "Productive");
        drawLegendDot(canvas, lx, ly + 44, otherPaint,       "Other");
    }

    private void drawLegendDot(Canvas c, float x, float y, Paint color, String label) {
        c.drawCircle(x, y + 6, 7f, color);
        subTextPaint.setTextAlign(Paint.Align.LEFT);
        c.drawText(label, x + 14f, y + 12f, subTextPaint);
        subTextPaint.setTextAlign(Paint.Align.CENTER);
    }
}