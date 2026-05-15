package com.placement.predictor.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/**
 * BarChartView — A simple custom bar chart drawn with Canvas.
 * No external library needed!
 *
 * Usage in XML:
 *   <com.placement.predictor.ui.BarChartView
 *       android:id="@+id/barChart"
 *       android:layout_width="match_parent"
 *       android:layout_height="200dp" />
 *
 * Usage in Java:
 *   barChart.setData(new BarChartView.BarData[]{ ... });
 */
public class Barchartview extends View {

    private BarData[] data;
    private final Paint barPaint  = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bgPaint   = new Paint(Paint.ANTI_ALIAS_FLAG);

    public Barchartview(Context context) {
        super(context);
        init();
    }

    public Barchartview(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        textPaint.setColor(Color.DKGRAY);
        textPaint.setTextSize(28f);
        textPaint.setTextAlign(Paint.Align.CENTER);

        bgPaint.setColor(Color.parseColor("#F0F0F0"));
    }

    /** Set the bar data and trigger a redraw. */
    public void setData(BarData[] data) {
        this.data = data;
        invalidate(); // triggers onDraw()
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (data == null || data.length == 0) return;

        int w = getWidth();
        int h = getHeight();

        int n          = data.length;
        float padding  = 20f;
        float labelH   = 40f;
        float chartH   = h - labelH - padding;
        float barW     = (w - padding * 2) / (n * 1.5f + 0.5f); // with gaps
        float gapW     = barW * 0.5f;

        float x = padding + gapW;

        for (BarData bar : data) {
            float barH = chartH * bar.value; // value is 0.0–1.0

            // Background (empty bar)
            bgPaint.setColor(Color.parseColor("#E0E0E0"));
            canvas.drawRoundRect(
                    new RectF(x, padding, x + barW, padding + chartH),
                    12f, 12f, bgPaint
            );

            // Filled bar
            barPaint.setColor(bar.color);
            float top = padding + chartH - barH;
            canvas.drawRoundRect(
                    new RectF(x, top, x + barW, padding + chartH),
                    12f, 12f, barPaint
            );

            // Value label above bar
            textPaint.setColor(Color.DKGRAY);
            textPaint.setTextSize(22f);
            String valStr = (int)(bar.value * 100) + "%";
            canvas.drawText(valStr, x + barW / 2, top - 4f, textPaint);

            // Bar label below
            textPaint.setTextSize(24f);
            canvas.drawText(bar.label, x + barW / 2, h - 8f, textPaint);

            x += barW + gapW;
        }
    }

    /** Data model for a single bar. */
    public static class BarData {
        public final String label;
        public final float  value; // 0.0 – 1.0
        public final int    color;

        public BarData(String label, float value, int color) {
            this.label = label;
            this.value = Math.max(0f, Math.min(1f, value)); // clamp
            this.color = color;
        }
    }
}