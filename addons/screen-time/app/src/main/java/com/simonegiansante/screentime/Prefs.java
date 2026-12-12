package com.simonegiansante.screentime;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Everything in the app's own storage. GuardService reads it fresh on every check: nothing to restart. */
final class Prefs {
    private static final String FILE = "screen_time";
    private static final SimpleDateFormat DAY = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);

    private Prefs() {
    }

    static SharedPreferences of(Context c) {
        return c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    // --- schedule / quota ---

    static Rules.Settings loadSettings(Context c) {
        SharedPreferences p = of(c);
        Rules.Settings s = new Rules.Settings();
        if (p.contains("win_count")) {
            int count = Rules.clamp(p.getInt("win_count", 0), 0, Rules.MAX_WINDOWS);
            for (int i = 0; i < count; i++) {
                s.windows.add(new Rules.Window(p.getInt("win_start_" + i, 8 * 60), p.getInt("win_end_" + i, 20 * 60),
                        p.getInt("win_days_" + i, Rules.ALL_DAYS)));
            }
        } else if (p.contains("weekday_count") || p.contains("weekend_count")) {
            // Saved by 0.29 or earlier, as one list for weekdays and one for the weekend.
            loadOldWindows(p, "weekday", Rules.WEEKDAYS, s.windows);
            loadOldWindows(p, "weekend", Rules.WEEKEND, s.windows);
        } else {
            // First run: one sensible default window per day type.
            s.windows.add(new Rules.Window(8 * 60, 20 * 60, Rules.WEEKDAYS));
            s.windows.add(new Rules.Window(9 * 60, 21 * 60, Rules.WEEKEND));
        }
        // "quota_minutes" was the one limit for every day up to 0.30: it stays the weekday one, and the
        // weekend starts out equal to it.
        s.quotaWeekday = p.getInt("quota_minutes", s.quotaWeekday);
        s.quotaWeekend = p.getInt("quota_weekend_minutes", s.quotaWeekday);
        return s.clamped();
    }

    private static void loadOldWindows(SharedPreferences p, String prefix, int days, List<Rules.Window> into) {
        int count = Rules.clamp(p.getInt(prefix + "_count", 0), 0, 3);
        for (int i = 0; i < count; i++) {
            int start = p.getInt(prefix + "_start_" + i, 8 * 60);
            int end = p.getInt(prefix + "_end_" + i, 20 * 60);
            into.add(new Rules.Window(start, end, days));
        }
    }

    static void saveSettings(Context c, Rules.Settings s) {
        s.clamped();
        SharedPreferences.Editor e = of(c).edit().putInt("quota_minutes", s.quotaWeekday)
                .putInt("quota_weekend_minutes", s.quotaWeekend);
        e.putInt("win_count", s.windows.size());
        for (int i = 0; i < s.windows.size(); i++) {
            Rules.Window w = s.windows.get(i);
            e.putInt("win_start_" + i, w.start).putInt("win_end_" + i, w.end).putInt("win_days_" + i, w.days);
        }
        e.apply();
    }

    // --- blacklist ---

    static Set<String> loadBlacklist(Context c) {
        return new HashSet<>(of(c).getStringSet("blacklist", new HashSet<>()));
    }

    static void saveBlacklist(Context c, Set<String> packages) {
        of(c).edit().putStringSet("blacklist", packages).apply();
    }

    // --- per-app daily limits ---

    /** Minutes this one app may be used per day; 0 means no limit of its own. */
    static int appLimitMinutes(Context c, String packageName) {
        return of(c).getInt("app_limit_" + packageName, 0);
    }

    static void setAppLimitMinutes(Context c, String packageName, int minutes) {
        SharedPreferences.Editor e = of(c).edit();
        if (minutes <= 0) e.remove("app_limit_" + packageName);
        else e.putInt("app_limit_" + packageName, Rules.clamp(minutes, 0, Rules.DAY_MINUTES));
        e.apply();
    }

    /** Stored as "day|seconds" so each app's count starts over by itself on a new calendar day. */
    static int appUsedSecondsToday(Context c, String packageName) {
        String v = of(c).getString("app_usage_" + packageName, "");
        String prefix = today() + "|";
        if (!v.startsWith(prefix)) return 0;
        try {
            return Integer.parseInt(v.substring(prefix.length()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    static void addAppUsedSeconds(Context c, String packageName, int seconds) {
        int total = appUsedSecondsToday(c, packageName) + seconds;
        of(c).edit().putString("app_usage_" + packageName, today() + "|" + total).apply();
    }

    /** Every app counted today, with its seconds: what the statistics screen lists. */
    static java.util.Map<String, Integer> appUsageToday(Context c) {
        java.util.Map<String, Integer> out = new java.util.HashMap<>();
        String prefix = today() + "|";
        for (java.util.Map.Entry<String, ?> e : of(c).getAll().entrySet()) {
            String key = e.getKey();
            if (!key.startsWith("app_usage_") || !(e.getValue() instanceof String)) continue;
            String v = (String) e.getValue();
            if (!v.startsWith(prefix)) continue;
            try {
                out.put(key.substring("app_usage_".length()), Integer.parseInt(v.substring(prefix.length())));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    /** Packages that have their own daily limit, so the statistics can show one that never got counted. */
    static java.util.Map<String, Integer> appLimits(Context c) {
        java.util.Map<String, Integer> out = new java.util.HashMap<>();
        for (java.util.Map.Entry<String, ?> e : of(c).getAll().entrySet()) {
            String key = e.getKey();
            if (key.startsWith("app_limit_") && e.getValue() instanceof Integer) {
                out.put(key.substring("app_limit_".length()), (Integer) e.getValue());
            }
        }
        return out;
    }

    /** What the service saw last, for the statistics screen: the package of the last window event and when. */
    static void setLastEvent(Context c, String packageName) {
        of(c).edit().putString("last_event_pkg", packageName).putLong("last_event_at", System.currentTimeMillis()).apply();
    }

    static void setLastTick(Context c, String packageName) {
        of(c).edit().putString("last_tick_pkg", packageName).putLong("last_tick_at", System.currentTimeMillis()).apply();
    }

    // --- PIN ---

    static boolean hasPin(Context c) {
        return of(c).contains("pin_hash");
    }

    static void setPin(Context c, String pin) {
        String salt = PinUtil.randomSaltBase64();
        String hash = PinUtil.hash(pin, salt);
        of(c).edit().putString("pin_salt", salt).putString("pin_hash", hash).apply();
    }

    static boolean checkPin(Context c, String pin) {
        SharedPreferences p = of(c);
        return PinUtil.matches(pin, p.getString("pin_salt", null), p.getString("pin_hash", null));
    }

    enum Attempt { OK, WRONG, WAIT }

    /** Every PIN typed anywhere goes through here: wrong ones in a row make the next try wait. */
    static Attempt tryPin(Context c, String pin) {
        if (pinWaitSeconds(c) > 0) return Attempt.WAIT;
        if (checkPin(c, pin)) {
            pinSucceeded(c);
            return Attempt.OK;
        }
        pinFailed(c);
        return Attempt.WRONG;
    }

    /** The same for the recovery code, counted together with the PIN. */
    static Attempt tryRecoveryCode(Context c, String code) {
        if (pinWaitSeconds(c) > 0) return Attempt.WAIT;
        SharedPreferences p = of(c);
        if (PinUtil.matches(code, p.getString("recovery_salt", null), p.getString("recovery_hash", null))) {
            pinSucceeded(c);
            return Attempt.OK;
        }
        pinFailed(c);
        return Attempt.WRONG;
    }

    /** Seconds still to wait before another try; 0 when a try is allowed. */
    static int pinWaitSeconds(Context c) {
        long left = of(c).getLong("pin_wait_until", 0L) - System.currentTimeMillis();
        return left > 0 ? (int) ((left + 999) / 1000) : 0;
    }

    /** Every 5th wrong try in a row makes the next one wait: 1 minute, then 2, up to 15. Stored, so
        closing and reopening the screen does not start the count over. */
    private static void pinFailed(Context c) {
        SharedPreferences p = of(c);
        int n = p.getInt("pin_failures", 0) + 1;
        SharedPreferences.Editor e = p.edit().putInt("pin_failures", n);
        if (n % 5 == 0) e.putLong("pin_wait_until", System.currentTimeMillis() + Math.min(15, n / 5) * 60_000L);
        e.apply();
    }

    private static void pinSucceeded(Context c) {
        of(c).edit().remove("pin_failures").remove("pin_wait_until").apply();
    }

    // --- recovery code ---

    static final int RECOVERY_LENGTH = 8;

    static boolean hasRecoveryCode(Context c) {
        return of(c).contains("recovery_hash");
    }

    /** Makes a new 8-digit recovery code, stores only its hash, and returns it to be shown once. */
    static String newRecoveryCode(Context c) {
        java.security.SecureRandom r = new java.security.SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < RECOVERY_LENGTH; i++) sb.append(r.nextInt(10));
        String code = sb.toString();
        String salt = PinUtil.randomSaltBase64();
        of(c).edit().putString("recovery_salt", salt).putString("recovery_hash", PinUtil.hash(code, salt)).apply();
        return code;
    }

    // --- settings protection ---

    /** On unless turned off: the TV's settings and the uninstall dialog ask for the PIN. */
    static boolean isProtectSettings(Context c) {
        return of(c).getBoolean("protect_settings", true);
    }

    static void setProtectSettings(Context c, boolean on) {
        of(c).edit().putBoolean("protect_settings", on).apply();
    }

    static long settingsOverrideUntil(Context c) {
        return of(c).getLong("settings_override_until", 0L);
    }

    static void setSettingsOverrideUntil(Context c, long untilMillis) {
        of(c).edit().putLong("settings_override_until", untilMillis).apply();
    }

    // --- today's usage and the day's override ---

    private static String today() {
        return DAY.format(new Date());
    }

    /** The calendar day as text, for counters and warnings that start over each day. */
    static String todayKey() {
        return today();
    }

    /** Today as Rules.MON..SUN. */
    static int dayToday() {
        return dayOf(Calendar.getInstance());
    }

    static int dayTomorrow() {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, 1);
        return dayOf(c);
    }

    private static int dayOf(Calendar c) {
        // Calendar counts Sunday = 1 .. Saturday = 7; Rules counts Monday = 0 .. Sunday = 6.
        return (c.get(Calendar.DAY_OF_WEEK) + 5) % 7;
    }

    /** The day whose windows apply today: Saturday's while holiday mode is on for today. */
    static int scheduleDay(Context c) {
        return isHolidayToday(c) ? Rules.SAT : dayToday();
    }

    /** Holiday mode: today follows Saturday's windows. Stored as the day it was turned on, so it ends by itself. */
    static boolean isHolidayToday(Context c) {
        return today().equals(of(c).getString("holiday_day", ""));
    }

    static void setHolidayToday(Context c, boolean on) {
        of(c).edit().putString("holiday_day", on ? today() : "").apply();
    }

    /** "Block everything now": every app and input is blocked until a PIN lifts it. */
    static boolean isLockAll(Context c) {
        return of(c).getBoolean("lock_all", false);
    }

    static void setLockAll(Context c, boolean on) {
        of(c).edit().putBoolean("lock_all", on).apply();
    }

    /** Extra time given from the home screen: every block is lifted until this moment (epoch millis). */
    static long grantAllUntil(Context c) {
        return of(c).getLong("grant_all_until", 0L);
    }

    static void setGrantAllUntil(Context c, long untilMillis) {
        SharedPreferences.Editor e = of(c).edit().putLong("grant_all_until", untilMillis);
        // Giving time ends a "block everything".
        if (untilMillis > System.currentTimeMillis()) e.putBoolean("lock_all", false);
        e.apply();
    }

    /** Epoch millis of the start of the current minute plus the given number of whole minutes from now. */
    static long millisAtMinutesFromNow(int minutes) {
        Calendar now = Calendar.getInstance();
        long intoMinute = now.get(Calendar.SECOND) * 1000L + now.get(Calendar.MILLISECOND);
        return now.getTimeInMillis() - intoMinute + minutes * 60_000L;
    }

    static int nowMinutes() {
        Calendar now = Calendar.getInstance();
        return now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
    }

    /** Seconds counted today, 0 once the calendar day has changed since the last call. */
    static int usedSecondsToday(Context c) {
        SharedPreferences p = of(c);
        if (!today().equals(p.getString("usage_day", ""))) return 0;
        return p.getInt("usage_seconds", 0);
    }

    static void addUsedSeconds(Context c, int seconds) {
        SharedPreferences p = of(c);
        String day = today();
        int current = day.equals(p.getString("usage_day", "")) ? p.getInt("usage_seconds", 0) : 0;
        p.edit().putString("usage_day", day).putInt("usage_seconds", current + seconds).apply();
    }

    /** What blocks this package right now, with every stored setting, usage count and unlock applied. */
    static Rules.Decision evaluateNow(Context c, String pkg) {
        long now = System.currentTimeMillis();
        if (SettingsApps.isProtected(c, pkg)) return Rules.evaluateProtected(isProtectSettings(c), settingsOverrideUntil(c) > now);
        return Rules.evaluate(
                pkg,
                loadBlacklist(c),
                scheduleDay(c),
                nowMinutes(),
                loadSettings(c),
                usedSecondsToday(c),
                appLimitMinutes(c, pkg),
                appUsedSecondsToday(c, pkg),
                appOverrideUntil(c, pkg) > now,
                appLimitOverrideUntil(c, pkg) > now,
                scheduleOverrideUntil(c) > now,
                quotaOverrideUntil(c) > now,
                isLockAll(c),
                grantAllUntil(c) > now);
    }

    /** A correct PIN on a quota block lifts the day's overall quota only, until this moment. */
    static long quotaOverrideUntil(Context c) {
        return of(c).getLong("quota_override_until", 0L);
    }

    static void setQuotaOverrideUntil(Context c, long untilMillis) {
        of(c).edit().putLong("quota_override_until", untilMillis).apply();
    }

    /** A correct PIN on an app-limit block lifts that one app's daily limit only, until this moment. */
    static long appLimitOverrideUntil(Context c, String packageName) {
        return of(c).getLong("app_limit_override_" + packageName, 0L);
    }

    static void setAppLimitOverrideUntil(Context c, String packageName, long untilMillis) {
        of(c).edit().putLong("app_limit_override_" + packageName, untilMillis).apply();
    }

    /** A correct PIN on a schedule block lifts the time windows only, until this moment (epoch millis, 0 = none active). */
    static long scheduleOverrideUntil(Context c) {
        return of(c).getLong("schedule_override_until", 0L);
    }

    static void setScheduleOverrideUntil(Context c, long untilMillis) {
        of(c).edit().putLong("schedule_override_until", untilMillis).apply();
    }

    /** The same, but for the blacklist of one package only; never lifts its limit, the schedule or the quota. */
    static long appOverrideUntil(Context c, String packageName) {
        return of(c).getLong("app_override_" + packageName, 0L);
    }

    static void setAppOverrideUntil(Context c, String packageName, long untilMillis) {
        of(c).edit().putLong("app_override_" + packageName, untilMillis).apply();
    }

    /** Midnight at the end of the current calendar day, for the "until the next block" choice. */
    static long endOfTodayMillis() {
        Calendar end = Calendar.getInstance();
        end.set(Calendar.HOUR_OF_DAY, 23);
        end.set(Calendar.MINUTE, 59);
        end.set(Calendar.SECOND, 59);
        end.set(Calendar.MILLISECOND, 999);
        return end.getTimeInMillis();
    }
}
