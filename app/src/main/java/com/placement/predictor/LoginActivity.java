package com.placement.predictor;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import com.placement.predictor.api.ApiClient;
import org.json.JSONObject;

/**
 * LoginActivity — First screen the user sees.
 * Handles login and navigation to Register.
 * On success, saves the auth token to SharedPreferences.
 */
public class LoginActivity extends AppCompatActivity {

    private EditText etEmail, etPassword;
    private Button btnLogin;
    private TextView tvGoRegister;
    private ProgressBar progressBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // If already logged in, skip straight to Dashboard
        if (isLoggedIn()) {
            goToDashboard();
            return;
        }

        setContentView(R.layout.activity_login);

        etEmail     = findViewById(R.id.etEmail);
        etPassword  = findViewById(R.id.etPassword);
        btnLogin    = findViewById(R.id.btnLogin);
        tvGoRegister= findViewById(R.id.tvGoRegister);
        progressBar = findViewById(R.id.progressBar);

        btnLogin.setOnClickListener(v -> attemptLogin());

        tvGoRegister.setOnClickListener(v ->
                startActivity(new Intent(this, RegisterActivity.class))
        );
    }

    private void attemptLogin() {
        String email    = etEmail.getText().toString().trim();
        String password = etPassword.getText().toString().trim();

        if (email.isEmpty()) { etEmail.setError("Enter your email"); return; }
        if (password.isEmpty()) { etPassword.setError("Enter your password"); return; }

        new LoginTask().execute(email, password);
    }

    private class LoginTask extends AsyncTask<String, Void, ApiClient.ApiResult> {
        @Override protected void onPreExecute() {
            progressBar.setVisibility(View.VISIBLE);
            btnLogin.setEnabled(false);
            btnLogin.setText("Logging in...");
        }

        @Override protected ApiClient.ApiResult doInBackground(String... params) {
            try {
                JSONObject body = new JSONObject();
                body.put("email", params[0]);
                body.put("password", params[1]);
                return ApiClient.post("/login", body, null);
            } catch (Exception e) {
                return ApiClient.ApiResult.failure("Error: " + e.getMessage());
            }
        }

        @Override protected void onPostExecute(ApiClient.ApiResult result) {
            progressBar.setVisibility(View.GONE);
            btnLogin.setEnabled(true);
            btnLogin.setText("Log In");

            if (result.success) {
                try {
                    String token = result.data.getString("token");
                    JSONObject user = result.data.getJSONObject("user");
                    String name  = user.getString("name");
                    String email = user.getString("email");
                    int    uid   = user.getInt("id");
                    saveSession(token, name, email, uid);
                    goToDashboard();
                } catch (Exception e) {
                    Toast.makeText(LoginActivity.this, "Parse error: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            } else {
                new androidx.appcompat.app.AlertDialog.Builder(LoginActivity.this)
                        .setTitle("Login Failed")
                        .setMessage(result.errorMessage)
                        .setPositiveButton("OK", null)
                        .show();
            }
        }
    }

    // ── Helpers ──────────────────────────────────────────────
    private boolean isLoggedIn() {
        SharedPreferences prefs = getSharedPreferences("placement_prefs", MODE_PRIVATE);
        return prefs.getString("token", null) != null;
    }

    private void saveSession(String token, String name, String email, int uid) {
        getSharedPreferences("placement_prefs", MODE_PRIVATE).edit()
                .putString("token", token)
                .putString("user_name", name)
                .putString("user_email", email)
                .putInt("user_id", uid)
                .apply();
    }

    private void goToDashboard() {
        startActivity(new Intent(this, DashboardActivity.class));
        finish();
    }
}