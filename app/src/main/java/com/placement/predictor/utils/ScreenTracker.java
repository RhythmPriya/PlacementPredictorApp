package com.placement.predictor.utils;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * ScreenTracker — Full screen time tracking engine.
 *
 * Provides:
 *   • Per-app usage (time + launches) for today
 *   • Per-app usage for the past 7 days
 *   • Currently active/foreground app
 *   • Daily totals for the past 7 days
 *   • Top N apps by usage
 *
 * All times returned in MINUTES (int) for easy display.
 * Uses Android UsageStatsManager — requires PACKAGE_USAGE_STATS permission.
 */
public class ScreenTracker {

    // ── App categories we care about ─────────────────────────────────
    // Social media / distraction apps
    public static final String[] DISTRACTION_APPS = {
            "com.instagram.android",
            "com.whatsapp",
            "com.facebook.katana",
            "com.snapchat.android",
            "com.zhiliaoapp.musically",   // TikTok
            "com.twitter.android",
            "com.reddit.frontpage",
            "com.discord",
            "com.telegram.messenger",
    };

    // Productive apps
    public static final String[] PRODUCTIVE_APPS = {
            "com.leetcode.android",
            "com.google.android.youtube",  // categorise YouTube separately
            "org.coursera.android",
            "com.udemy.android",
            "com.linkedin.android",
            "com.google.android.apps.docs",
            "com.microsoft.office.word",
            "com.microsoft.office.excel",
    };

    private final Context context;
    private final UsageStatsManager usm;
    private final PackageManager    pm;

    public ScreenTracker(Context context) {
        this.context = context;
        this.usm = (UsageStatsManager) context.getSystemService(Context.USAGE_STATS_SERVICE);
        this.pm  = context.getPackageManager();
    }

    // ═══════════════════════════════════════════════════════════════
    // 1. TODAY'S PER-APP USAGE
    // ═══════════════════════════════════════════════════════════════

    /**
     * Returns a list of AppUsage records for every app used today,
     * sorted by time descending (most used first).
     * Filters out system UI, launchers, and very brief background processes.
     */
    public List<AppUsage> getTodayAppUsage() {
        long[] range = getDayRange(0);   // 0 = today
        return getAppUsageForRange(range[0], range[1]);
    }

    /**
     * Returns usage for a specific past day.
     * daysAgo=0 → today, daysAgo=1 → yesterday, etc.
     */
    public List<AppUsage> getDayAppUsage(int daysAgo) {
        long[] range = getDayRange(daysAgo);
        return getAppUsageForRange(range[0], range[1]);
    }

    /**
     * Core method — queries UsageStatsManager for a time range
     * and returns cleaned, sorted AppUsage list.
     */
    private List<AppUsage> getAppUsageForRange(long startMs, long endMs) {
        List<UsageStats> raw = usm.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY, startMs, endMs);

        List<AppUsage> result = new ArrayList<>();
        if (raw == null) return result;

        for (UsageStats stats : raw) {
            long usedMs = stats.getTotalTimeInForeground();
            if (usedMs < 5000) continue;   // skip anything under 5 seconds

            String pkg  = stats.getPackageName();
            String name = getAppName(pkg);
            if (name == null) continue;    // skip unresolvable packages

            AppUsage usage = new AppUsage();
            usage.packageName  = pkg;
            usage.appName      = name;
            usage.minutesUsed  = (int)(usedMs / 60000);
            usage.lastUsed     = stats.getLastTimeUsed();
            usage.category     = categorise(pkg);

            result.add(usage);
        }

        // Sort by time descending
        Collections.sort(result, (a, b) -> b.minutesUsed - a.minutesUsed);
        return result;
    }

    // ═══════════════════════════════════════════════════════════════
    // 2. WEEKLY STATS — per-day totals for the past 7 days
    // ═══════════════════════════════════════════════════════════════

    /**
     * Returns 7 DailySummary objects (index 0 = today, index 6 = 6 days ago).
     * Each summary has total minutes, distraction minutes, productive minutes.
     */
    public List<DailySummary> getWeeklySummary() {
        List<DailySummary> week = new ArrayList<>();

        for (int daysAgo = 0; daysAgo < 7; daysAgo++) {
            List<AppUsage> dayApps = getDayAppUsage(daysAgo);

            DailySummary summary = new DailySummary();
            summary.daysAgo = daysAgo;
            summary.label   = getDayLabel(daysAgo);

            for (AppUsage app : dayApps) {
                summary.totalMinutes += app.minutesUsed;
                if (app.category == AppCategory.DISTRACTION) {
                    summary.distractionMinutes += app.minutesUsed;
                } else if (app.category == AppCategory.PRODUCTIVE) {
                    summary.productiveMinutes += app.minutesUsed;
                }
            }
            week.add(summary);
        }
        return week;
    }

    /**
     * Returns per-app weekly totals — how many minutes each app was
     * used across the past 7 days combined.
     */
    public List<AppUsage> getWeeklyPerAppTotals() {
        Map<String, AppUsage> totals = new HashMap<>();

        for (int daysAgo = 0; daysAgo < 7; daysAgo++) {
            for (AppUsage app : getDayAppUsage(daysAgo)) {
                AppUsage existing = totals.get(app.packageName);
                if (existing == null) {
                    totals.put(app.packageName, app);
                } else {
                    existing.minutesUsed += app.minutesUsed;
                }
            }
        }

        List<AppUsage> result = new ArrayList<>(totals.values());
        Collections.sort(result, (a, b) -> b.minutesUsed - a.minutesUsed);
        return result;
    }

    // ═══════════════════════════════════════════════════════════════
    // 3. CURRENTLY ACTIVE APP
    // ═══════════════════════════════════════════════════════════════

    /**
     * Returns the package name of the app currently in the foreground.
     * Uses UsageEvents to find the most recent ACTIVITY_RESUMED event.
     * Returns null if unknown or permission denied.
     */
    public ActiveAppInfo getCurrentApp() {
        long now   = System.currentTimeMillis();
        long start = now - (5 * 60 * 1000);   // look back 5 minutes

        UsageEvents events = usm.queryEvents(start, now);
        if (events == null) return null;

        UsageEvents.Event lastEvent = new UsageEvents.Event();
        UsageEvents.Event best      = null;

        while (events.hasNextEvent()) {
            events.getNextEvent(lastEvent);
            if (lastEvent.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND) {
                if (best == null || lastEvent.getTimeStamp() > best.getTimeStamp()) {
                    best = new UsageEvents.Event();
                    // Copy fields we need
                    best = lastEvent;
                }
            }
        }

        if (best == null) return null;

        ActiveAppInfo info = new ActiveAppInfo();
        info.packageName = best.getPackageName();
        info.appName     = getAppName(info.packageName);
        info.since       = best.getTimeStamp();
        info.minutesActive = (int)((now - best.getTimeStamp()) / 60000);
        info.category    = categorise(info.packageName);

        return info;
    }

    // ═══════════════════════════════════════════════════════════════
    // 4. TOP APPS HELPER
    // ═══════════════════════════════════════════════════════════════

    /** Returns the top N apps by today's usage. */
    public List<AppUsage> getTopAppsToday(int n) {
        List<AppUsage> all = getTodayAppUsage();
        return all.subList(0, Math.min(n, all.size()));
    }

    /** Returns total distraction minutes today. */
    public int getTodayDistractionMinutes() {
        int total = 0;
        for (AppUsage app : getTodayAppUsage()) {
            if (app.category == AppCategory.DISTRACTION) total += app.minutesUsed;
        }
        return total;
    }

    /** Returns total screen time minutes today. */
    public int getTodayTotalMinutes() {
        int total = 0;
        for (AppUsage app : getTodayAppUsage()) total += app.minutesUsed;
        return total;
    }

    // ═══════════════════════════════════════════════════════════════
    // HELPERS
    // ═══════════════════════════════════════════════════════════════

    /** Gets the human-readable app name from the package name. Returns null for system apps. */
    private String getAppName(String packageName) {
        try {
            ApplicationInfo info = pm.getApplicationInfo(packageName, 0);
            // Skip system apps that the user doesn't see
            if ((info.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                    && (info.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0) {
                // Allow some system apps that are user-facing
                if (!isUserFacingSystemApp(packageName)) return null;
            }
            String name = pm.getApplicationLabel(info).toString();
            // Filter out launchers and Android system UI components
            if (name.equalsIgnoreCase("android") ||
                    name.equalsIgnoreCase("launcher") ||
                    packageName.equals("com.android.systemui")) return null;
            return name;
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private boolean isUserFacingSystemApp(String pkg) {
        return pkg.equals("com.google.android.youtube") ||
                pkg.equals("com.google.android.gm") ||
                pkg.equals("com.android.chrome");
    }

    /** Categorises an app as DISTRACTION, PRODUCTIVE, or OTHER. */
    private AppCategory categorise(String pkg) {
        for (String d : DISTRACTION_APPS) { if (d.equals(pkg)) return AppCategory.DISTRACTION; }
        for (String p : PRODUCTIVE_APPS)  { if (p.equals(pkg)) return AppCategory.PRODUCTIVE; }
        return AppCategory.OTHER;
    }

    /** Returns [startOfDayMs, endOfDayMs] for daysAgo days in the past. */
    private long[] getDayRange(int daysAgo) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo);
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        long start = cal.getTimeInMillis();

        if (daysAgo == 0) {
            return new long[]{start, System.currentTimeMillis()};
        } else {
            cal.add(Calendar.DAY_OF_YEAR, 1);
            return new long[]{start, cal.getTimeInMillis()};
        }
    }

    private String getDayLabel(int daysAgo) {
        if (daysAgo == 0) return "Today";
        if (daysAgo == 1) return "Yesterday";
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo);
        String[] days = {"Sun","Mon","Tue","Wed","Thu","Fri","Sat"};
        return days[cal.get(Calendar.DAY_OF_WEEK) - 1];
    }

    /** Format minutes as "2h 35m" or "45m". */
    public static String formatMinutes(int minutes) {
        if (minutes < 60) return minutes + "m";
        int h = minutes / 60;
        int m = minutes % 60;
        if (m == 0) return h + "h";
        return h + "h " + m + "m";
    }

    // ═══════════════════════════════════════════════════════════════
    // DATA MODELS
    // ═══════════════════════════════════════════════════════════════

    public enum AppCategory { DISTRACTION, PRODUCTIVE, OTHER }

    /** Represents one app's usage for a given time period. */
    public static class AppUsage {
        public String      packageName;
        public String      appName;
        public int         minutesUsed;
        public long        lastUsed;
        public AppCategory category;

        public String formattedTime() { return formatMinutes(minutesUsed); }
    }

    /** Daily summary — total, distraction, productive minutes for one day. */
    public static class DailySummary {
        public int    daysAgo;
        public String label;
        public int    totalMinutes;
        public int    distractionMinutes;
        public int    productiveMinutes;

        public String formattedTotal()       { return formatMinutes(totalMinutes); }
        public String formattedDistraction() { return formatMinutes(distractionMinutes); }
    }

    /** The app currently in the foreground. */
    public static class ActiveAppInfo {
        public String      packageName;
        public String      appName;
        public long        since;
        public int         minutesActive;
        public AppCategory category;
    }
}