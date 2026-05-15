package com.placement.predictor;

import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.AsyncTask;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.placement.predictor.ui.AppUsageAdapter;
import com.placement.predictor.ui.WeekBarChart;
import com.placement.predictor.utils.ScreenTracker;

import java.util.List;

/**
 * ScreenTimeActivity — Dedicated screen time tracking dashboard.
 *
 * Shows:
 *   • Currently active app (live, refreshes every 10s)
 *   • Today's total / distraction / productive time
 *   • Top apps list for today
 *   • Weekly bar chart (7-day view)
 *   • Tab to switch between Daily and Weekly views
 */
public class ScreenTimeActivity extends AppCompatActivity {

    // Live "now" card
    private TextView tvActiveApp, tvActiveTime, tvActiveCategory;
    private CardView cardActive;

    // Today stats
    private TextView tvTodayTotal, tvTodayDistraction, tvTodayProductive;

    // App list
    private RecyclerView rvApps;
    private AppUsageAdapter appAdapter;

    // Week chart
    private WeekBarChart weekChart;

    // Tab buttons
    private Button btnTabToday, btnTabWeek;
    private LinearLayout sectionToday, sectionWeek;

    private ProgressBar progressBar;
    private ScreenTracker tracker;
    private Handler liveHandler;
    private Runnable liveRunnable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_screen_time);

        tracker = new ScreenTracker(this);

        // Bind views
        tvActiveApp       = findViewById(R.id.tvActiveApp);
        tvActiveTime      = findViewById(R.id.tvActiveTime);
        tvActiveCategory  = findViewById(R.id.tvActiveCategory);
        cardActive        = findViewById(R.id.cardActive);
        tvTodayTotal      = findViewById(R.id.tvTodayTotal);
        tvTodayDistraction= findViewById(R.id.tvTodayDistraction);
        tvTodayProductive = findViewById(R.id.tvTodayProductive);
        rvApps            = findViewById(R.id.rvApps);
        weekChart         = findViewById(R.id.weekChart);
        btnTabToday       = findViewById(R.id.btnTabToday);
        btnTabWeek        = findViewById(R.id.btnTabWeek);
        sectionToday      = findViewById(R.id.sectionToday);
        sectionWeek       = findViewById(R.id.sectionWeek);
        progressBar       = findViewById(R.id.progressBar);

        // RecyclerView for today's app list
        appAdapter = new AppUsageAdapter(this);
        rvApps.setLayoutManager(new LinearLayoutManager(this));
        rvApps.setAdapter(appAdapter);
        rvApps.setNestedScrollingEnabled(false);

        // Tab switching
        btnTabToday.setOnClickListener(v -> showTab(true));
        btnTabWeek.setOnClickListener(v  -> showTab(false));

        // Back button
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());

        // Start live update loop for "currently active" card
        startLiveUpdates();

        // Load all data
        loadData();
    }

    @Override
    protected void onResume() {
        super.onResume();
        startLiveUpdates();
        loadData();
    }

    @Override
    protected void onPause() {
        super.onPause();
        stopLiveUpdates();
    }

    // ── Tab switching ─────────────────────────────────────────────────
    private void showTab(boolean isToday) {
        sectionToday.setVisibility(isToday ? View.VISIBLE : View.GONE);
        sectionWeek.setVisibility( isToday ? View.GONE : View.VISIBLE);
        btnTabToday.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(
                        isToday ? Color.parseColor("#3498DB") : Color.parseColor("#ECF0F1")));
        btnTabToday.setTextColor(isToday ? Color.WHITE : Color.parseColor("#7F8C8D"));
        btnTabWeek.setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(
                        isToday ? Color.parseColor("#ECF0F1") : Color.parseColor("#3498DB")));
        btnTabWeek.setTextColor(isToday ? Color.parseColor("#7F8C8D") : Color.WHITE);
    }

    // ── Live "current app" update every 10 seconds ────────────────────
    private void startLiveUpdates() {
        if (liveHandler != null) return;
        liveHandler = new Handler(Looper.getMainLooper());
        liveRunnable = new Runnable() {
            @Override public void run() {
                updateActiveAppCard();
                liveHandler.postDelayed(this, 10_000L);
            }
        };
        liveHandler.post(liveRunnable);
    }

    private void stopLiveUpdates() {
        if (liveHandler != null) {
            liveHandler.removeCallbacks(liveRunnable);
            liveHandler = null;
        }
    }

    private void updateActiveAppCard() {
        new Thread(() -> {
            ScreenTracker.ActiveAppInfo active = tracker.getCurrentApp();
            runOnUiThread(() -> {
                if (active != null && active.appName != null) {
                    tvActiveApp.setText(active.appName);
                    tvActiveTime.setText(active.minutesActive > 0
                            ? "Active for " + active.minutesActive + " min"
                            : "Just opened");

                    switch (active.category) {
                        case DISTRACTION:
                            tvActiveCategory.setText("Distraction app");
                            tvActiveCategory.setTextColor(Color.parseColor("#E74C3C"));
                            cardActive.setCardBackgroundColor(Color.parseColor("#FDECEA"));
                            break;
                        case PRODUCTIVE:
                            tvActiveCategory.setText("Productive app");
                            tvActiveCategory.setTextColor(Color.parseColor("#27AE60"));
                            cardActive.setCardBackgroundColor(Color.parseColor("#E8F8F0"));
                            break;
                        default:
                            tvActiveCategory.setText("Other app");
                            tvActiveCategory.setTextColor(Color.parseColor("#7F8C8D"));
                            cardActive.setCardBackgroundColor(Color.WHITE);
                    }
                } else {
                    tvActiveApp.setText("Screen off / idle");
                    tvActiveTime.setText("");
                    tvActiveCategory.setText("");
                    cardActive.setCardBackgroundColor(Color.WHITE);
                }
            });
        }).start();
    }

    // ── Load all data in background ───────────────────────────────────
    private void loadData() {
        progressBar.setVisibility(View.VISIBLE);

        new AsyncTask<Void, Void, DataResult>() {
            @Override
            protected DataResult doInBackground(Void... v) {
                DataResult r = new DataResult();
                r.todayApps   = tracker.getTodayAppUsage();
                r.totalMin    = tracker.getTodayTotalMinutes();
                r.distMin     = tracker.getTodayDistractionMinutes();
                r.productMin  = 0;
                for (ScreenTracker.AppUsage a : r.todayApps) {
                    if (a.category == ScreenTracker.AppCategory.PRODUCTIVE)
                        r.productMin += a.minutesUsed;
                }
                r.week = tracker.getWeeklySummary();
                return r;
            }

            @Override
            protected void onPostExecute(DataResult r) {
                progressBar.setVisibility(View.GONE);

                // Today stats
                tvTodayTotal.setText(ScreenTracker.formatMinutes(r.totalMin));
                tvTodayDistraction.setText(ScreenTracker.formatMinutes(r.distMin));
                tvTodayProductive.setText(ScreenTracker.formatMinutes(r.productMin));

                // App list
                appAdapter.setData(r.todayApps);

                // Weekly chart
                weekChart.setData(r.week);
            }
        }.execute();
    }

    private static class DataResult {
        List<ScreenTracker.AppUsage>    todayApps;
        List<ScreenTracker.DailySummary> week;
        int totalMin, distMin, productMin;
    }
}