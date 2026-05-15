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
 * RegisterActivity — New user sign-up screen.
 * Collects name, email, password → POST /register.
 * On success, saves token and goes to Dashboard.
 */
public class RegisterActivity extends AppCompatActivity {

    private EditText etName, etEmail, etPassword, etConfirmPassword;
    private Button   btnRegister;
    private TextView tvGoLogin;
    private ProgressBar progressBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        etName            = findViewById(R.id.etName);
        etEmail           = findViewById(R.id.etEmail);
        etPassword        = findViewById(R.id.etPassword);
        etConfirmPassword = findViewById(R.id.etConfirmPassword);
        btnRegister       = findViewById(R.id.btnRegister);
        tvGoLogin         = findViewById(R.id.tvGoLogin);
        progressBar       = findViewById(R.id.progressBar);

        btnRegister.setOnClickListener(v -> attemptRegister());
        tvGoLogin.setOnClickListener(v -> finish()); // back to Login
    }

    private void attemptRegister() {
        String name     = etName.getText().toString().trim();
        String email    = etEmail.getText().toString().trim();
        String password = etPassword.getText().toString().trim();
        String confirm  = etConfirmPassword.getText().toString().trim();

        // Validation
        if (name.isEmpty())     { etName.setError("Enter your name"); return; }
        if (email.isEmpty())    { etEmail.setError("Enter your email"); return; }
        if (!email.contains("@")) { etEmail.setError("Invalid email"); return; }
        if (password.isEmpty()) { etPassword.setError("Enter a password"); return; }
        if (password.length() < 6) { etPassword.setError("Minimum 6 characters"); return; }
        if (!password.equals(confirm)) { etConfirmPassword.setError("Passwords do not match"); return; }

        new RegisterTask().execute(name, email, password);
    }

    private class RegisterTask extends AsyncTask<String, Void, ApiClient.ApiResult> {
        @Override protected void onPreExecute() {
            progressBar.setVisibility(View.VISIBLE);
            btnRegister.setEnabled(false);
            btnRegister.setText("Creating account...");
        }

        @Override protected ApiClient.ApiResult doInBackground(String... params) {
            try {
                JSONObject body = new JSONObject();
                body.put("name", params[0]);
                body.put("email", params[1]);
                body.put("password", params[2]);
                return ApiClient.post("/register", body, null);
            } catch (Exception e) {
                return ApiClient.ApiResult.failure("Error: " + e.getMessage());
            }
        }

        @Override protected void onPostExecute(ApiClient.ApiResult result) {
            progressBar.setVisibility(View.GONE);
            btnRegister.setEnabled(true);
            btnRegister.setText("Create Account");

            if (result.success) {
                try {
                    String token = result.data.getString("token");
                    JSONObject user = result.data.getJSONObject("user");
                    saveSession(token, user.getString("name"),
                            user.getString("email"), user.getInt("id"));
                    Toast.makeText(RegisterActivity.this,
                            "Account created! Welcome " + user.getString("name"),
                            Toast.LENGTH_SHORT).show();
                    // Go to Dashboard and clear back stack
                    Intent i = new Intent(RegisterActivity.this, DashboardActivity.class);
                    i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(i);
                } catch (Exception e) {
                    Toast.makeText(RegisterActivity.this, "Parse error", Toast.LENGTH_LONG).show();
                }
            } else {
                new androidx.appcompat.app.AlertDialog.Builder(RegisterActivity.this)
                        .setTitle("Registration Failed")
                        .setMessage(result.errorMessage)
                        .setPositiveButton("OK", null)
                        .show();
            }
        }
    }

    private void saveSession(String token, String name, String email, int uid) {
        getSharedPreferences("placement_prefs", MODE_PRIVATE).edit()
                .putString("token", token)
                .putString("user_name", name)
                .putString("user_email", email)
                .putInt("user_id", uid)
                .apply();
    }
}
