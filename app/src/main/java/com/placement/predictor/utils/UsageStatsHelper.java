package com.placement.predictor.utils;

import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.pm.PackageManager;

import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * UsageStatsHelper — Reads screen time data using Android UsageStatsManager.
 *
 * Fetches:
 *   • Instagram daily usage (hours)
 *   • WhatsApp daily usage (hours)
 *   • Total screen time for today (hours)
 *   • App open frequency (# of times apps were launched today)
 */
public class UsageStatsHelper {

    // Package names of the apps we're tracking
    private static final String PKG_INSTAGRAM = "com.instagram.android";
    private static final String PKG_WHATSAPP  = "com.whatsapp";

    private final Context context;

    public UsageStatsHelper(Context context) {
        this.context = context;
    }

    /**
     * Fetch usage data for today.
     * Returns a map with keys: instagram_time, whatsapp_time, total_screen, app_frequency
     * All times are in HOURS (float).
     */
    public Map<String, Float> getTodayUsageData() {
        Map<String, Float> result = new HashMap<>();

        // Get today's start time (midnight)
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        long startTime = cal.getTimeInMillis();
        long endTime   = System.currentTimeMillis();

        UsageStatsManager usm = (UsageStatsManager)
                context.getSystemService(Context.USAGE_STATS_SERVICE);

        // Query usage stats for today
        List<UsageStats> statsList = usm.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY, startTime, endTime
        );

        float instagramMs  = 0f;
        float whatsappMs   = 0f;
        float totalMs      = 0f;
        int   frequency    = 0;

        if (statsList != null) {
            for (UsageStats stats : statsList) {
                long usedMs = stats.getTotalTimeInForeground();

                // Accumulate total screen time
                totalMs += usedMs;

                // Check specific apps
                String pkg = stats.getPackageName();
                if (PKG_INSTAGRAM.equals(pkg)) {
                    instagramMs += usedMs;
                } else if (PKG_WHATSAPP.equals(pkg)) {
                    whatsappMs += usedMs;
                }

                // Count as "opened" if used for > 1 second (avoids background noise)
                if (usedMs > 1000) {
                    frequency++;
                }
            }
        }

        // Convert milliseconds → hours
        float msToHrs = 1f / (1000 * 60 * 60);
        result.put("instagram_time", instagramMs * msToHrs);
        result.put("whatsapp_time",  whatsappMs  * msToHrs);
        result.put("total_screen",   totalMs     * msToHrs);
        result.put("app_frequency",  (float) frequency);

        return result;
    }

    /**
     * Returns a human-readable string like "2h 35m" from hours (float).
     */
    public static String formatHours(float hours) {
        int h = (int) hours;
        int m = (int) ((hours - h) * 60);
        if (h == 0) return m + "m";
        return h + "h " + m + "m";
    }

    /**
     * Check if Instagram is installed on this device.
     */
    public boolean isInstagramInstalled() {
        try {
            context.getPackageManager().getPackageInfo(PKG_INSTAGRAM, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }
}