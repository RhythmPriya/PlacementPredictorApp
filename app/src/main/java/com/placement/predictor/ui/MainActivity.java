package com.placement.predictor.ui;

import android.annotation.SuppressLint;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.placement.predictor.R;

/**
 * MainActivity — Entry point of the app.
 *
 * Flow:
 *   1. Check if Usage Access Permission is granted.
 *   2. If NOT granted → show dialog → open Settings.
 *   3. If granted → navigate to InputFormActivity.
 */
public class MainActivity extends AppCompatActivity {

    private Button btnStart;

    @SuppressLint("MissingInflatedId")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        btnStart = findViewById(R.id.btnStart);

        btnStart.setOnClickListener(v -> {
            if (hasUsageAccessPermission()) {
                // Permission granted — go to the input form
                startActivity(new Intent(this, InputFormActivity.class));
            } else {
                // Ask user to grant permission
                showPermissionDialog();
            }
        });
    }

    /**
     * Check if the app has Usage Access Permission.
     * This is needed to read screen time data via UsageStatsManager.
     */
    private boolean hasUsageAccessPermission() {
        try {
            AppOpsManager appOps = (AppOpsManager) getSystemService(Context.APP_OPS_SERVICE);
            int mode = appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),
                    getPackageName()
            );
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Show a dialog explaining why we need Usage Access Permission,
     * then redirect the user to the system Settings page.
     */
    private void showPermissionDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Permission Required")
                .setMessage(
                        "This app needs Usage Access Permission to read your screen time data " +
                                "(Instagram, WhatsApp, total usage).\n\n" +
                                "Please enable it in the next screen:\n" +
                                "Find this app → Toggle ON."
                )
                .setPositiveButton("Open Settings", (dialog, which) -> {
                    // Open the Usage Access Settings page
                    startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
                })
                .setNegativeButton("Cancel", null)
                .setCancelable(false)
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Auto-navigate if permission was just granted
        if (hasUsageAccessPermission()) {
            btnStart.setText("Check My Placement →");
        } else {
            btnStart.setText("Grant Permission & Start");
        }
    }
}