package com.placement.predictor.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import androidx.core.app.NotificationCompat;

import com.placement.predictor.DashboardActivity;
import com.placement.predictor.api.ApiClient;
import com.placement.predictor.utils.ScreenTracker;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;

/**
 * ScreenTimeService — Foreground service that:
 *
 *   1. Polls every 30 seconds to detect the currently active app.
 *   2. Syncs daily usage data to the Flask server every 5 minutes.
 *   3. Shows a persistent notification with the current app and today's screen time.
 *
 * Runs as a foreground service so Android doesn't kill it.
 * Starts automatically when the user opens the app if they are logged in.
 */
public class ScreenTimeService extends Service {

    public static final String ACTION_START = "START_TRACKING";
    public static final String ACTION_STOP  = "STOP_TRACKING";

    private static final String CHANNEL_ID   = "screen_tracking_channel";
    private static final int    NOTIF_ID     = 1001;
    private static final long   POLL_MS      = 30_000L;   // check active app every 30s
    private static final long   SYNC_MS      = 300_000L;  // sync to server every 5 min

    private Handler        handler;
    private ScreenTracker  tracker;
    private long           lastSyncTime = 0;

    @Override
    public void onCreate() {
        super.onCreate();
        handler = new Handler(Looper.getMainLooper());
        tracker = new ScreenTracker(this);
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }

        // Start as foreground with an initial notification
        startForeground(NOTIF_ID, buildNotification("Tracking started...", "Loading screen time data"));

        // Begin the polling loop
        handler.post(pollRunnable);

        return START_STICKY;   // restart if killed by system
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(pollRunnable);
        handler.removeCallbacks(syncRunnable);
    }

    // ── Poll: update notification every 30 seconds ───────────────────
    private final Runnable pollRunnable = new Runnable() {
        @Override public void run() {
            updateNotification();

            // Schedule a server sync every 5 minutes
            long now = System.currentTimeMillis();
            if (now - lastSyncTime > SYNC_MS) {
                handler.post(syncRunnable);
                lastSyncTime = now;
            }

            handler.postDelayed(this, POLL_MS);
        }
    };

    /** Updates the foreground notification with current app + total screen time. */
    private void updateNotification() {
        try {
            ScreenTracker.ActiveAppInfo active = tracker.getCurrentApp();
            int totalMin = tracker.getTodayTotalMinutes();
            int distMin  = tracker.getTodayDistractionMinutes();

            String title, body;

            if (active != null && active.appName != null) {
                title = "Now: " + active.appName
                        + (active.minutesActive > 0 ? " (" + active.minutesActive + "m)" : "");
            } else {
                title = "Screen Time Tracker";
            }

            body = "Today: " + ScreenTracker.formatMinutes(totalMin)
                    + "  •  Distraction: " + ScreenTracker.formatMinutes(distMin);

            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTIF_ID, buildNotification(title, body));

        } catch (Exception e) {
            // Silently ignore — notification update is best-effort
        }
    }

    // ── Sync: send today's stats to Flask every 5 minutes ───────────
    private final Runnable syncRunnable = new Runnable() {
        @Override public void run() {
            new Thread(() -> syncToServer()).start();
        }
    };

    private void syncToServer() {
        String token = getSharedPreferences("placement_prefs", MODE_PRIVATE)
                .getString("token", null);
        if (token == null) return;   // not logged in

        try {
            // Build per-app usage JSON
            List<ScreenTracker.AppUsage> apps = tracker.getTodayAppUsage();
            JSONArray appsArray = new JSONArray();
            for (ScreenTracker.AppUsage app : apps) {
                JSONObject obj = new JSONObject();
                obj.put("package_name",  app.packageName);
                obj.put("app_name",      app.appName);
                obj.put("minutes_used",  app.minutesUsed);
                obj.put("category",      app.category.name());
                appsArray.put(obj);
            }

            // Build daily summary JSON
            List<ScreenTracker.DailySummary> week = tracker.getWeeklySummary();
            JSONArray weekArray = new JSONArray();
            for (ScreenTracker.DailySummary day : week) {
                JSONObject obj = new JSONObject();
                obj.put("label",               day.label);
                obj.put("days_ago",            day.daysAgo);
                obj.put("total_minutes",       day.totalMinutes);
                obj.put("distraction_minutes", day.distractionMinutes);
                obj.put("productive_minutes",  day.productiveMinutes);
                weekArray.put(obj);
            }

            // Active app
            ScreenTracker.ActiveAppInfo active = tracker.getCurrentApp();
            JSONObject activeObj = new JSONObject();
            if (active != null && active.appName != null) {
                activeObj.put("app_name",       active.appName);
                activeObj.put("package_name",   active.packageName);
                activeObj.put("minutes_active", active.minutesActive);
                activeObj.put("category",       active.category.name());
            }

            JSONObject payload = new JSONObject();
            payload.put("apps",       appsArray);
            payload.put("week",       weekArray);
            payload.put("active_app", activeObj);
            payload.put("date",       java.time.LocalDate.now().toString());

            ApiClient.post("/screen-time/sync", payload, token);

        } catch (Exception e) {
            // Sync failure is non-fatal — will retry on next cycle
        }
    }

    // ── Notification helpers ─────────────────────────────────────────
    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Screen Time Tracking",
                    NotificationManager.IMPORTANCE_LOW   // silent, no sound
            );
            channel.setDescription("Shows which app you are using and your daily screen time");
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification(String title, String body) {
        Intent tapIntent = new Intent(this, DashboardActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, tapIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(title)
                .setContentText(body)
                .setSmallIcon(android.R.drawable.ic_menu_recent_history)
                .setContentIntent(pendingIntent)
                .setOngoing(true)       // can't be dismissed by swipe
                .setOnlyAlertOnce(true) // don't beep on every update
                .build();
    }

    // ── Static helper to start/stop the service ──────────────────────
    public static void start(Context context) {
        Intent i = new Intent(context, ScreenTimeService.class);
        i.setAction(ACTION_START);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(i);
        } else {
            context.startService(i);
        }
    }

    public static void stop(Context context) {
        Intent i = new Intent(context, ScreenTimeService.class);
        i.setAction(ACTION_STOP);
        context.startService(i);
    }
}