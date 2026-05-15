package com.placement.predictor;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.provider.Settings;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.placement.predictor.api.ApiClient;
import com.placement.predictor.service.ScreenTimeService;
import com.placement.predictor.ui.HistoryAdapter;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

/**
 * DashboardActivity — Main hub. Now also:
 *   • Starts ScreenTimeService when user is logged in
 *   • Has a "Screen Time" button to open ScreenTimeActivity
 */
public class DashboardActivity extends AppCompatActivity {

    private TextView  tvWelcome, tvTotal, tvBestProb, tvLatestProb,
            tvAvgDsa, tvAvgInsta, tvEmptyState;
    private RecyclerView rvHistory;
    private ProgressBar  progressBar;
    private Button       btnNewPrediction, btnScreenTime, btnLogout;

    private String authToken;
    private HistoryAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_dashboard);

        SharedPreferences prefs = getSharedPreferences("placement_prefs", MODE_PRIVATE);
        authToken = prefs.getString("token", null);
        String userName = prefs.getString("user_name", "Student");

        if (authToken == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish(); return;
        }

        tvWelcome        = findViewById(R.id.tvWelcome);
        tvTotal          = findViewById(R.id.tvTotal);
        tvBestProb       = findViewById(R.id.tvBestProb);
        tvLatestProb     = findViewById(R.id.tvLatestProb);
        tvAvgDsa         = findViewById(R.id.tvAvgDsa);
        tvAvgInsta       = findViewById(R.id.tvAvgInsta);
        tvEmptyState     = findViewById(R.id.tvEmptyState);
        rvHistory        = findViewById(R.id.rvHistory);
        progressBar      = findViewById(R.id.progressBar);
        btnNewPrediction = findViewById(R.id.btnNewPrediction);
        btnScreenTime    = findViewById(R.id.btnScreenTime);
        btnLogout        = findViewById(R.id.btnLogout);

        tvWelcome.setText("Hello, " + userName + " 👋");

        adapter = new HistoryAdapter(this, predId -> confirmDelete(predId));
        rvHistory.setLayoutManager(new LinearLayoutManager(this));
        rvHistory.setAdapter(adapter);
        rvHistory.setNestedScrollingEnabled(false);

        btnNewPrediction.setOnClickListener(v ->
                startActivity(new Intent(this, com.placement.predictor.ui.InputFormActivity.class)));

        btnScreenTime.setOnClickListener(v ->
                startActivity(new Intent(this, ScreenTimeActivity.class)));

        btnLogout.setOnClickListener(v -> showLogoutDialog());

        // ✅ FIX: Check permission BEFORE starting service
        if (!hasUsageAccess()) {

            new AlertDialog.Builder(this)
                    .setTitle("Permission Required")
                    .setMessage("To track your screen time, please allow Usage Access.")
                    .setPositiveButton("Allow", (d, w) -> {
                        startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
                    })
                    .setCancelable(false)
                    .show();

        } else {
            // Permission granted → start tracking
            if (authToken != null) {
                ScreenTimeService.start(this);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();

        // ✅ FIX: Re-check permission after returning from settings
        if (hasUsageAccess()) {
            ScreenTimeService.start(this);
        }

        loadDashboard();
        loadHistory();
    }

    // ✅ FIX: Permission checker
    private boolean hasUsageAccess() {
        try {
            UsageStatsManager usm = (UsageStatsManager) getSystemService(USAGE_STATS_SERVICE);
            long now = System.currentTimeMillis();
            List<UsageStats> stats = usm.queryUsageStats(
                    UsageStatsManager.INTERVAL_DAILY,
                    now - 1000 * 60,
                    now
            );
            return stats != null && !stats.isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    private void loadDashboard() {
        new AsyncTask<Void, Void, ApiClient.ApiResult>() {
            @Override protected ApiClient.ApiResult doInBackground(Void... v) {
                return ApiClient.get("/dashboard", authToken);
            }
            @Override protected void onPostExecute(ApiClient.ApiResult result) {
                if (result.success) {
                    try {
                        JSONObject d = result.data;
                        tvTotal.setText(String.valueOf(d.getInt("total")));
                        tvBestProb.setText(String.format("%.1f%%", d.getDouble("best_prob")));
                        tvLatestProb.setText(String.format("%.1f%%", d.getDouble("latest_prob")));
                        tvAvgDsa.setText(String.format("%.1f hrs/wk", d.getDouble("avg_dsa")));
                        tvAvgInsta.setText(String.format("%.1f hrs/day", d.getDouble("avg_instagram")));
                    } catch (Exception ignored) {}
                }
            }
        }.execute();
    }

    private void loadHistory() {
        progressBar.setVisibility(View.VISIBLE);
        new AsyncTask<Void, Void, ApiClient.ApiResult>() {
            @Override protected ApiClient.ApiResult doInBackground(Void... v) {
                return ApiClient.get("/history", authToken);
            }
            @Override protected void onPostExecute(ApiClient.ApiResult result) {
                progressBar.setVisibility(View.GONE);
                if (result.success) {
                    try {
                        JSONArray history = result.data.getJSONArray("history");
                        adapter.setData(history);
                        tvEmptyState.setVisibility(history.length() == 0 ? View.VISIBLE : View.GONE);
                    } catch (Exception e) {
                        tvEmptyState.setVisibility(View.VISIBLE);
                    }
                }
            }
        }.execute();
    }

    private void confirmDelete(int predId) {
        new AlertDialog.Builder(this)
                .setTitle("Delete this record?")
                .setMessage("This prediction will be permanently removed.")
                .setPositiveButton("Delete", (d, w) -> deletePrediction(predId))
                .setNegativeButton("Cancel", null).show();
    }

    private void deletePrediction(int predId) {
        new AsyncTask<Integer, Void, ApiClient.ApiResult>() {
            @Override protected ApiClient.ApiResult doInBackground(Integer... ids) {
                return ApiClient.delete("/history/" + ids[0], authToken);
            }
            @Override protected void onPostExecute(ApiClient.ApiResult result) {
                if (result.success) {
                    Toast.makeText(DashboardActivity.this, "Deleted", Toast.LENGTH_SHORT).show();
                    loadDashboard(); loadHistory();
                }
            }
        }.execute(predId);
    }

    private void showLogoutDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Log Out")
                .setMessage("Are you sure you want to log out?")
                .setPositiveButton("Log Out", (d, w) -> logout())
                .setNegativeButton("Cancel", null).show();
    }

    private void logout() {
        ScreenTimeService.stop(this);
        getSharedPreferences("placement_prefs", MODE_PRIVATE).edit().clear().apply();
        Intent i = new Intent(this, LoginActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
    }
}