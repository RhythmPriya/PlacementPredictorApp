package com.placement.predictor.ui;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.AsyncTask;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;

import com.placement.predictor.R;
import com.placement.predictor.api.ApiClient;
import com.placement.predictor.ui.ResultActivity;
import com.placement.predictor.utils.UsageStatsHelper;

import org.json.JSONObject;
import java.util.Map;

/**
 * InputFormActivity — Updated with:
 *   • CGPA field (sent with every prediction)
 *   • LeetCode rating field (sent with every prediction)
 *   • Class 10th % and Class 12th % — asked ONCE, saved to
 *     SharedPreferences locally AND to the server via POST /profile.
 *     On subsequent opens the fields are pre-filled and locked.
 *     User can tap "Edit" to update them.
 */
public class InputFormActivity extends AppCompatActivity {

    // Section A — screen time
    private TextView tvInstagram, tvWhatsApp, tvTotalScreen, tvFrequency;

    // Section B — study profile
    private EditText  etDsaHours, etAptitudeScore, etCgpa, etLeetcode;
    private RatingBar rbMockRating;

    // Section C — academic background (one-time)
    private EditText etClass10, etClass12;
    private TextView tvProfileSaved, tvProfileSavedHint;
    private Button   btnEditProfile, btnPredict;
    private ProgressBar progressBar;

    private float  instagramTime, whatsappTime, totalScreen, appFrequency;
    private String authToken;
    private boolean profileSaved = false;
    private boolean editingProfile = false;

    // SharedPreferences keys
    private static final String PREF_CLASS10  = "class10_pct";
    private static final String PREF_CLASS12  = "class12_pct";
    private static final String PREF_SAVED    = "academic_profile_saved";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_input_form);

        SharedPreferences prefs = getSharedPreferences("placement_prefs", MODE_PRIVATE);
        authToken = prefs.getString("token", null);

        // Bind views
        tvInstagram      = findViewById(R.id.tvInstagram);
        tvWhatsApp       = findViewById(R.id.tvWhatsApp);
        tvTotalScreen    = findViewById(R.id.tvTotalScreen);
        tvFrequency      = findViewById(R.id.tvFrequency);
        etDsaHours       = findViewById(R.id.etDsaHours);
        etAptitudeScore  = findViewById(R.id.etAptitudeScore);
        etCgpa           = findViewById(R.id.etCgpa);
        etLeetcode       = findViewById(R.id.etLeetcode);
        rbMockRating     = findViewById(R.id.rbMockRating);
        etClass10        = findViewById(R.id.etClass10);
        etClass12        = findViewById(R.id.etClass12);
        tvProfileSaved   = findViewById(R.id.tvProfileSaved);
        tvProfileSavedHint = findViewById(R.id.tvProfileSavedHint);
        btnEditProfile   = findViewById(R.id.btnEditProfile);
        btnPredict       = findViewById(R.id.btnPredict);
        progressBar      = findViewById(R.id.progressBar);

        // Check if academic profile was saved before
        profileSaved = prefs.getBoolean(PREF_SAVED, false);
        if (profileSaved) {
            // Pre-fill saved values and lock the fields
            float c10 = prefs.getFloat(PREF_CLASS10, 0f);
            float c12 = prefs.getFloat(PREF_CLASS12, 0f);
            etClass10.setText(String.valueOf(c10));
            etClass12.setText(String.valueOf(c12));
            lockAcademicFields();
        }

        btnEditProfile.setOnClickListener(v -> unlockAcademicFields());
        btnPredict.setOnClickListener(v -> validateAndPredict());

        loadUsageStats();
    }

    // ── Load screen time ──────────────────────────────────────────────
    private void loadUsageStats() {
        UsageStatsHelper helper = new UsageStatsHelper(this);
        Map<String, Float> usage = helper.getTodayUsageData();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            instagramTime = usage.getOrDefault("instagram_time", 0f);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            whatsappTime  = usage.getOrDefault("whatsapp_time",  0f);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            totalScreen   = usage.getOrDefault("total_screen",   0f);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            appFrequency  = usage.getOrDefault("app_frequency",  0f);
        }

        tvInstagram.setText(  "Instagram:    " + UsageStatsHelper.formatHours(instagramTime));
        tvWhatsApp.setText(   "WhatsApp:     " + UsageStatsHelper.formatHours(whatsappTime));
        tvTotalScreen.setText("Screen Time:  " + UsageStatsHelper.formatHours(totalScreen));
        tvFrequency.setText(  "App Launches: " + (int) appFrequency + " apps today");
    }

    // ── Lock / unlock academic fields ─────────────────────────────────
    private void lockAcademicFields() {
        etClass10.setEnabled(false);
        etClass12.setEnabled(false);
        etClass10.setAlpha(0.6f);
        etClass12.setAlpha(0.6f);
        tvProfileSaved.setVisibility(View.VISIBLE);
        tvProfileSavedHint.setVisibility(View.VISIBLE);
        btnEditProfile.setVisibility(View.VISIBLE);
        editingProfile = false;
    }

    private void unlockAcademicFields() {
        etClass10.setEnabled(true);
        etClass12.setEnabled(true);
        etClass10.setAlpha(1f);
        etClass12.setAlpha(1f);
        tvProfileSaved.setVisibility(View.GONE);
        tvProfileSavedHint.setVisibility(View.GONE);
        btnEditProfile.setVisibility(View.GONE);
        editingProfile = true;
        etClass10.requestFocus();
    }

    // ── Validate all fields then submit ───────────────────────────────
    private void validateAndPredict() {
        // Section B
        String dsaStr = etDsaHours.getText().toString().trim();
        String aptStr = etAptitudeScore.getText().toString().trim();
        String cgpaStr= etCgpa.getText().toString().trim();
        String lcStr  = etLeetcode.getText().toString().trim();
        float  mock   = rbMockRating.getRating();

        if (dsaStr.isEmpty())  { etDsaHours.setError("Enter DSA hours"); return; }
        if (aptStr.isEmpty())  { etAptitudeScore.setError("Enter aptitude score"); return; }
        if (cgpaStr.isEmpty()) { etCgpa.setError("Enter your CGPA"); return; }
        if (lcStr.isEmpty())   { etLeetcode.setError("Enter 0 if not started"); return; }
        if (mock == 0)         { Toast.makeText(this, "Please rate your mock interview", Toast.LENGTH_SHORT).show(); return; }

        // Section C
        String c10Str = etClass10.getText().toString().trim();
        String c12Str = etClass12.getText().toString().trim();
        if (c10Str.isEmpty()) { etClass10.setError("Enter Class 10 %"); return; }
        if (c12Str.isEmpty()) { etClass12.setError("Enter Class 12 %"); return; }

        float dsa, apt, cgpa, lc, c10, c12;
        try {
            dsa  = Float.parseFloat(dsaStr);
            apt  = Float.parseFloat(aptStr);
            cgpa = Float.parseFloat(cgpaStr);
            lc   = Float.parseFloat(lcStr);
            c10  = Float.parseFloat(c10Str);
            c12  = Float.parseFloat(c12Str);
        } catch (NumberFormatException e) {
            Toast.makeText(this, "Please enter valid numbers", Toast.LENGTH_SHORT).show();
            return;
        }

        // Range checks
        if (dsa  < 0 || dsa  > 168) { etDsaHours.setError("Enter 0–168");      return; }
        if (apt  < 0 || apt  > 100) { etAptitudeScore.setError("Enter 0–100"); return; }
        if (cgpa < 0 || cgpa > 10)  { etCgpa.setError("Enter 0–10");           return; }
        if (lc   < 0 || lc   > 4000){ etLeetcode.setError("Enter 0–4000");     return; }
        if (c10  < 0 || c10  > 100) { etClass10.setError("Enter 0–100");       return; }
        if (c12  < 0 || c12  > 100) { etClass12.setError("Enter 0–100");       return; }

        // Save academic profile locally if new or edited
        if (!profileSaved || editingProfile) {
            saveAcademicProfile(c10, c12);
        }

        // Build JSON payload
        try {
            JSONObject payload = new JSONObject();
            payload.put("instagram_time", instagramTime);
            payload.put("whatsapp_time",  whatsappTime);
            payload.put("total_screen",   totalScreen);
            payload.put("app_frequency",  (int) appFrequency);
            payload.put("dsa_hours",      dsa);
            payload.put("aptitude_score", apt);
            payload.put("mock_rating",    mock);
            payload.put("cgpa",           cgpa);          // NEW
            payload.put("leetcode_rating",lc);            // NEW
            payload.put("class10_pct",    c10);           // from saved profile
            payload.put("class12_pct",    c12);           // from saved profile
            new PredictTask().execute(payload);
        } catch (Exception e) {
            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // ── Save Class 10/12 to SharedPreferences and server ─────────────
    private void saveAcademicProfile(float c10, float c12) {
        // Save locally first (instant)
        getSharedPreferences("placement_prefs", MODE_PRIVATE).edit()
                .putFloat(PREF_CLASS10, c10)
                .putFloat(PREF_CLASS12, c12)
                .putBoolean(PREF_SAVED, true)
                .apply();

        profileSaved = true;
        lockAcademicFields();

        // Also sync to server in background
        new Thread(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("class10_pct", c10);
                body.put("class12_pct", c12);
                ApiClient.post("/profile", body, authToken);
            } catch (Exception ignored) {
                // Non-fatal — data is safe in SharedPreferences
            }
        }).start();
    }

    // ── AsyncTask: call /predict ──────────────────────────────────────
    private class PredictTask extends AsyncTask<JSONObject, Void, ApiClient.ApiResult> {
        @Override protected void onPreExecute() {
            progressBar.setVisibility(View.VISIBLE);
            btnPredict.setEnabled(false);
            btnPredict.setText("Predicting...");
        }

        @Override protected ApiClient.ApiResult doInBackground(JSONObject... p) {
            return ApiClient.post("/predict", p[0], authToken);
        }

        @Override protected void onPostExecute(ApiClient.ApiResult result) {
            progressBar.setVisibility(View.GONE);
            btnPredict.setEnabled(true);
            btnPredict.setText("Predict Placement →");

            if (result.success) {
                Intent intent = new Intent(InputFormActivity.this, ResultActivity.class);
                intent.putExtra("result_json", result.data.toString());
                startActivity(intent);
            } else {
                new androidx.appcompat.app.AlertDialog.Builder(InputFormActivity.this)
                        .setTitle("Error")
                        .setMessage(result.errorMessage)
                        .setPositiveButton("OK", null).show();
            }
        }
    }
}