package com.placement.predictor.api;

import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

public class ApiClient {

    public static final String BASE_URL = "http://10.41.65.193:5000/";
    private static final int    TIMEOUT_MS = 10000;

    public static ApiResult post(String path, JSONObject payload, String token) {
        return request("POST", path, payload, token);
    }

    public static ApiResult get(String path, String token) {
        return request("GET", path, null, token);
    }

    public static ApiResult delete(String path, String token) {
        return request("DELETE", path, null, token);
    }

    private static ApiResult request(String method, String path,
                                     JSONObject payload, String token) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(BASE_URL + path);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod(method);
            conn.setRequestProperty("Accept", "application/json");
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(TIMEOUT_MS);

            if (token != null && !token.isEmpty()) {
                conn.setRequestProperty("Authorization", "Bearer " + token);
            }

            if (payload != null) {
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                conn.setDoOutput(true);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(payload.toString().getBytes(StandardCharsets.UTF_8));
                }
            }

            int status = conn.getResponseCode();
            InputStream is = (status >= 200 && status < 300)
                    ? conn.getInputStream() : conn.getErrorStream();

            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(is, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);
            reader.close();

            JSONObject json = new JSONObject(sb.toString());

            if (status >= 200 && status < 300) {
                return ApiResult.success(json);
            } else {
                return ApiResult.failure(json.optString("error", "Server error " + status));
            }

        } catch (ConnectException e) {
            return ApiResult.failure(
                    "Cannot connect to server.\n" +
                            "• Make sure Flask is running (python app.py)\n" +
                            "• Emulator: use 10.0.2.2  |  Real phone: use your PC's IP");
        } catch (SocketTimeoutException e) {
            return ApiResult.failure("Request timed out. Check your network.");
        } catch (Exception e) {
            return ApiResult.failure("Error: " + e.getMessage());
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    public static class ApiResult {
        public final boolean    success;
        public final JSONObject data;
        public final String     errorMessage;

        private ApiResult(boolean s, JSONObject d, String e) {
            success = s; data = d; errorMessage = e;
        }
        public static ApiResult success(JSONObject d) { return new ApiResult(true, d, null); }
        public static ApiResult failure(String e)     { return new ApiResult(false, null, e); }
    }
}