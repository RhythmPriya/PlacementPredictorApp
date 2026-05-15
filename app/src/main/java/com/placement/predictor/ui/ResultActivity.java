package com.placement.predictor.ui;
import com.placement.predictor.R;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.*;

import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * ResultActivity — Displays the prediction result from Flask API.
 *
 * Shows:
 *   • Big prediction label (PLACED / NOT PLACED)
 *   • Probability percentage
 *   • Simple bar chart (via BarChartView)
 *   • Strengths, Weaknesses, Suggestions
 */
public class ResultActivity extends AppCompatActivity {

    private TextView  tvPrediction, tvProbability, tvStrengths, tvWeaknesses, tvSuggestions;
    private CardView  cardResult;
    private Barchartview barChart;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_result);

        // Bind views
        tvPrediction  = findViewById(R.id.tvPrediction);
        tvProbability = findViewById(R.id.tvProbability);
        tvStrengths   = findViewById(R.id.tvStrengths);
        tvWeaknesses  = findViewById(R.id.tvWeaknesses);
        tvSuggestions = findViewById(R.id.tvSuggestions);
        cardResult    = findViewById(R.id.cardResult);
        barChart      = findViewById(R.id.barChart);

        // Parse result JSON passed from InputFormActivity
        String resultJson = getIntent().getStringExtra("result_json");
        if (resultJson != null) {
            displayResult(resultJson);
        }

        // Back button
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
    }

    private void displayResult(String jsonString) {
        try {
            JSONObject result = new JSONObject(jsonString);

            String prediction = result.getString("prediction");   // "Placed" or "Not Placed"
            double probability = result.getDouble("probability"); // 0–100

            // ── Big prediction label ───────────────────────
            tvPrediction.setText(prediction.toUpperCase());
            if ("Placed".equals(prediction)) {
                tvPrediction.setTextColor(Color.parseColor("#2ECC71")); // Green
                cardResult.setCardBackgroundColor(Color.parseColor("#E8F8F0"));
            } else {
                tvPrediction.setTextColor(Color.parseColor("#E74C3C")); // Red
                cardResult.setCardBackgroundColor(Color.parseColor("#FDECEA"));
            }

            // ── Probability ────────────────────────────────
            tvProbability.setText(String.format("Placement Probability: %.1f%%", probability));

            // ── Bar chart with input summary ───────────────
            JSONObject summary = result.optJSONObject("input_summary");
            if (summary != null) {
                float instagram = (float) summary.optDouble("instagram_time", 0);
                float whatsapp  = (float) summary.optDouble("whatsapp_time", 0);
                float dsa       = (float) summary.optDouble("dsa_hours", 0);
                float aptitude  = (float) summary.optDouble("aptitude_score", 0);
                float mock      = (float) summary.optDouble("mock_rating", 0);

                // Normalize values for chart display (each bar 0–1 scale)
                barChart.setData(new Barchartview.BarData[]{
                        new Barchartview.BarData("DSA (hrs)",   dsa / 25f,    Color.parseColor("#3498DB")),
                        new Barchartview.BarData("Aptitude",    aptitude/100f,Color.parseColor("#9B59B6")),
                        new Barchartview.BarData("Mock",        mock / 5f,    Color.parseColor("#1ABC9C")),
                        new Barchartview.BarData("Instagram",   instagram/7f, Color.parseColor("#E74C3C")),
                        new Barchartview.BarData("WhatsApp",    whatsapp/5f,  Color.parseColor("#E67E22")),
                });
            }

            // ── Insights ───────────────────────────────────
            JSONObject insights = result.optJSONObject("insights");
            if (insights != null) {
                tvStrengths.setText(  "💪 Strengths:\n"   + formatList(insights.optJSONArray("strengths")));
                tvWeaknesses.setText( "⚠️ Weaknesses:\n"  + formatList(insights.optJSONArray("weaknesses")));
                tvSuggestions.setText("💡 Suggestions:\n" + formatList(insights.optJSONArray("suggestions")));
            }

        } catch (Exception e) {
            tvPrediction.setText("Error parsing result");
        }
    }

    /** Converts a JSONArray of strings into a bulleted list. */
    private String formatList(JSONArray arr) {
        if (arr == null || arr.length() == 0) return "• None\n";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < arr.length(); i++) {
            sb.append("• ").append(arr.optString(i)).append("\n");
        }
        return sb.toString().trim();
    }
}