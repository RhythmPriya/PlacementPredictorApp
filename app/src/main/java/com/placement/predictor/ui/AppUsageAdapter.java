package com.placement.predictor.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.placement.predictor.utils.ScreenTracker;

import java.util.ArrayList;
import java.util.List;

/**
 * AppUsageAdapter — Drives the per-app usage list in ScreenTimeActivity.
 *
 * Each row shows:
 *   • Coloured category dot
 *   • App name
 *   • Time used (right-aligned)
 *   • A proportional usage bar
 */
public class AppUsageAdapter extends RecyclerView.Adapter<AppUsageAdapter.ViewHolder> {

    private List<ScreenTracker.AppUsage> data = new ArrayList<>();
    private int maxMinutes = 1;   // for scaling bars
    private final Context context;

    public AppUsageAdapter(Context context) {
        this.context = context;
    }

    public void setData(List<ScreenTracker.AppUsage> newData) {
        this.data = newData;
        // Find the max so bars scale correctly
        maxMinutes = 1;
        for (ScreenTracker.AppUsage a : newData) {
            if (a.minutesUsed > maxMinutes) maxMinutes = a.minutesUsed;
        }
        notifyDataSetChanged();
    }

    @NonNull @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // Build the item view programmatically (no layout XML needed)
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(0, 16, 0, 4);

        // Row 1: dot + name + time
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);

        View dot = new View(context);
        LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(12, 12);
        dotParams.setMarginEnd(10);
        dot.setLayoutParams(dotParams);

        TextView name = new TextView(context);
        name.setTextSize(14f);
        name.setTextColor(Color.parseColor("#2C3E50"));
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        name.setLayoutParams(nameParams);

        TextView time = new TextView(context);
        time.setTextSize(13f);
        time.setTextColor(Color.parseColor("#7F8C8D"));

        row.addView(dot);
        row.addView(name);
        row.addView(time);

        // Row 2: usage bar
        ProgressBar bar = new ProgressBar(context, null,
                android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 6);
        barParams.topMargin = 6;
        bar.setLayoutParams(barParams);

        root.addView(row);
        root.addView(bar);

        // Divider
        View divider = new View(context);
        divider.setBackgroundColor(Color.parseColor("#F0F0F0"));
        LinearLayout.LayoutParams divParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1);
        divParams.topMargin = 8;
        divider.setLayoutParams(divParams);
        root.addView(divider);

        RecyclerView.LayoutParams rootParams = new RecyclerView.LayoutParams(
                RecyclerView.LayoutParams.MATCH_PARENT, RecyclerView.LayoutParams.WRAP_CONTENT);
        rootParams.setMargins(0, 0, 0, 0);
        root.setLayoutParams(rootParams);

        return new ViewHolder(root, dot, name, time, bar);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder h, int position) {
        ScreenTracker.AppUsage app = data.get(position);

        h.name.setText(app.appName);
        h.time.setText(app.formattedTime());
        h.bar.setProgress((int)(app.minutesUsed * 100f / maxMinutes));

        // Dot and bar colour by category
        int color;
        switch (app.category) {
            case DISTRACTION: color = Color.parseColor("#E74C3C"); break;
            case PRODUCTIVE:  color = Color.parseColor("#27AE60"); break;
            default:          color = Color.parseColor("#95A5A6"); break;
        }
        h.dot.setBackgroundColor(color);

        // Tint the progress bar
        android.graphics.PorterDuff.Mode mode = android.graphics.PorterDuff.Mode.SRC_IN;
        h.bar.getProgressDrawable().setColorFilter(color, mode);
    }

    @Override public int getItemCount() { return data.size(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        View dot; TextView name, time; ProgressBar bar;
        ViewHolder(View root, View dot, TextView name, TextView time, ProgressBar bar) {
            super(root); this.dot=dot; this.name=name; this.time=time; this.bar=bar;
        }
    }
}