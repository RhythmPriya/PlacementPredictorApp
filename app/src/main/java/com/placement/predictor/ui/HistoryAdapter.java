package com.placement.predictor.ui;

import android.content.Context;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.placement.predictor.R;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * HistoryAdapter — Drives the RecyclerView on the Dashboard.
 * Each item shows: date, prediction, probability, key stats, delete button.
 */
public class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.ViewHolder> {

    public interface OnDeleteListener { void onDelete(int predId); }

    private JSONArray data = new JSONArray();
    private final Context context;
    private final OnDeleteListener deleteListener;

    public HistoryAdapter(Context context, OnDeleteListener deleteListener) {
        this.context = context;
        this.deleteListener = deleteListener;
    }

    public void setData(JSONArray newData) {
        this.data = newData;
        notifyDataSetChanged();
    }

    @NonNull @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(context).inflate(R.layout.item_history, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder h, int position) {
        try {
            JSONObject item = data.getJSONObject(position);

            String pred  = item.optString("prediction", "Unknown");
            double prob  = item.optDouble("probability", 0);
            String date  = item.optString("created_at", "").replace("T", " ");
            if (date.length() > 16) date = date.substring(0, 16);  // trim seconds

            double dsa   = item.optDouble("dsa_hours", 0);
            double apt   = item.optDouble("aptitude_score", 0);
            double mock  = item.optDouble("mock_rating", 0);
            double ig    = item.optDouble("instagram_time", 0);
            int    id    = item.optInt("id", -1);

            // Prediction label + colour
            h.tvPrediction.setText(pred.toUpperCase());
            if ("Placed".equals(pred)) {
                h.tvPrediction.setTextColor(Color.parseColor("#27AE60"));
            } else {
                h.tvPrediction.setTextColor(Color.parseColor("#E74C3C"));
            }

            h.tvProbability.setText(String.format("%.1f%% probability", prob));
            h.tvDate.setText(date);
            h.tvStats.setText(String.format(
                    "DSA: %.0f hrs  •  Aptitude: %.0f%%  •  Mock: %.1f★  •  Instagram: %.1fh",
                    dsa, apt, mock, ig));

            // Delete button
            h.btnDelete.setOnClickListener(v -> {
                if (deleteListener != null && id != -1) deleteListener.onDelete(id);
            });

        } catch (Exception e) {
            h.tvPrediction.setText("Error");
        }
    }

    @Override public int getItemCount() { return data.length(); }

    static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvPrediction, tvProbability, tvDate, tvStats;
        ImageButton btnDelete;

        ViewHolder(View v) {
            super(v);
            tvPrediction  = v.findViewById(R.id.tvPrediction);
            tvProbability = v.findViewById(R.id.tvProbability);
            tvDate        = v.findViewById(R.id.tvDate);
            tvStats       = v.findViewById(R.id.tvStats);
            btnDelete     = v.findViewById(R.id.btnDelete);
        }
    }
}