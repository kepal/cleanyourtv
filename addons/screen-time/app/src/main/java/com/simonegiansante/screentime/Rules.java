package com.simonegiansante.screentime;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The settings and the decision, with no Android types, so the JVM tests cover all of it: whether a package
 * may be in front right now, given the day's windows, today's quota and the blacklist. The launcher
 * (com.gathin.tvhome) and this app's own package are never evaluated at all: see GuardService.ALWAYS_ALLOWED.
 * The restrictions are independent, so a moment can be blocked by more than one at once (an app that
 * is both blacklisted and outside every window): the caller unlocks exactly the ones that applied.
 */
final class Rules {
    static final int DAY_MINUTES = 24 * 60;
    static final int TIME_STEP = 5;
    static final int QUOTA_STEP = 5;
    static final int MAX_WINDOWS = 8;

    /** Days of the week, Monday first, as bit positions in a window's day mask. */
    static final int MON = 0, TUE = 1, WED = 2, THU = 3, FRI = 4, SAT = 5, SUN = 6;
    static final int WEEKDAYS = 0b0011111;
    static final int WEEKEND = 0b1100000;
    static final int ALL_DAYS = 0b1111111;

    /**
     * The TV's own settings and the system's install/uninstall dialogs. With settings protection on they ask
     * for the PIN, so the guard cannot be switched off in Accessibility, nor this app uninstalled. Picture,
     * sound and input menus of the TV maker live in other packages and stay free.
     */
    private static final Set<String> PROTECTED = new java.util.HashSet<>(java.util.Arrays.asList(
            "com.android.tv.settings",
            "com.android.settings",
            "com.google.android.packageinstaller",
            "com.android.packageinstaller"));

    static boolean isProtected(String pkg) {
        return pkg != null && PROTECTED.contains(pkg);
    }

    /**
     * One allowed time-of-day range, on the days in its mask. start == end means the whole day. A range that
     * runs past midnight (22:00-01:00) covers both ends of each of its days, as it always has: the early
     * hours of a Tuesday are allowed by Tuesday's own 22:00-01:00, not by Monday's.
     */
    static final class Window {
        int start;
        int end;
        int days;

        Window(int start, int end) {
            this(start, end, ALL_DAYS);
        }

        Window(int start, int end, int days) {
            this.start = start;
            this.end = end;
            this.days = days;
        }

        boolean on(int day) {
            return (days & (1 << day)) != 0;
        }
    }

    static final class Settings {
        final List<Window> windows = new ArrayList<>();
        /** Minutes of screen time allowed per day, Monday to Friday and on Saturday and Sunday; 0 means no quota. */
        int quotaWeekday = 0;
        int quotaWeekend = 0;

        /** The overall daily limit that applies on that day (MON..SUN). */
        int quotaOn(int day) {
            return day >= SAT ? quotaWeekend : quotaWeekday;
        }

        /** The windows that apply on that day (MON..SUN). None means no schedule restriction that day. */
        List<Window> windowsOn(int day) {
            List<Window> out = new ArrayList<>();
            for (Window w : windows) {
                if (w.on(day)) out.add(w);
            }
            return out;
        }

        Settings clamped() {
            for (Window w : windows) clampWindow(w);
            quotaWeekday = clamp(round(quotaWeekday, QUOTA_STEP), 0, DAY_MINUTES);
            quotaWeekend = clamp(round(quotaWeekend, QUOTA_STEP), 0, DAY_MINUTES);
            return this;
        }
    }

    /** Which restrictions apply right now; none of them imply each other. */
    static final class Decision {
        final boolean appBlocked;
        final boolean scheduleBlocked;
        final boolean quotaBlocked;
        /** This one app has used up its own daily limit. */
        final boolean appLimitBlocked;
        /** A parent pressed "Block everything now" and has not unlocked it yet. */
        final boolean lockAllBlocked;
        /** The TV's settings or an install dialog, while settings protection is on and not unlocked. */
        final boolean settingsBlocked;

        Decision(boolean appBlocked, boolean scheduleBlocked, boolean quotaBlocked, boolean appLimitBlocked,
                 boolean lockAllBlocked) {
            this(appBlocked, scheduleBlocked, quotaBlocked, appLimitBlocked, lockAllBlocked, false);
        }

        Decision(boolean appBlocked, boolean scheduleBlocked, boolean quotaBlocked, boolean appLimitBlocked,
                 boolean lockAllBlocked, boolean settingsBlocked) {
            this.appBlocked = appBlocked;
            this.scheduleBlocked = scheduleBlocked;
            this.quotaBlocked = quotaBlocked;
            this.appLimitBlocked = appLimitBlocked;
            this.lockAllBlocked = lockAllBlocked;
            this.settingsBlocked = settingsBlocked;
        }

        boolean blocked() {
            return appBlocked || scheduleBlocked || quotaBlocked || appLimitBlocked || lockAllBlocked || settingsBlocked;
        }
    }

    private Rules() {
    }

    /** True from start up to, not including, end; a window may run past midnight. start == end means the whole day. */
    static boolean inWindow(int start, int end, int minute) {
        if (start == end) return true;
        return start < end ? minute >= start && minute < end : minute >= start || minute < end;
    }

    /** No windows at all that day means no schedule restriction that day. */
    static boolean allowedByWindows(List<Window> windows, int nowMinutes) {
        if (windows.isEmpty()) return true;
        for (Window w : windows) {
            if (inWindow(w.start, w.end, nowMinutes)) return true;
        }
        return false;
    }

    /** The same with no per-app limit and no quota unlock: blacklistOverridden and scheduleOverridden only. */
    static Decision evaluate(String foregroundPackage, Set<String> blacklist, int day, int nowMinutes,
                              Settings s, int usedSecondsToday, boolean blacklistOverridden, boolean scheduleOverridden) {
        return evaluate(foregroundPackage, blacklist, day, nowMinutes, s, usedSecondsToday, 0, 0,
                blacklistOverridden, false, scheduleOverridden, false);
    }

    /** The four blocks with no "block everything" and no "allow everything" from the home screen. */
    static Decision evaluate(String foregroundPackage, Set<String> blacklist, int day, int nowMinutes,
                              Settings s, int usedSecondsToday, int appLimitMinutes, int appUsedSeconds,
                              boolean blacklistOverridden, boolean appLimitOverridden,
                              boolean scheduleOverridden, boolean quotaOverridden) {
        return evaluate(foregroundPackage, blacklist, day, nowMinutes, s, usedSecondsToday, appLimitMinutes,
                appUsedSeconds, blacklistOverridden, appLimitOverridden, scheduleOverridden, quotaOverridden,
                false, false);
    }

    /**
     * Four blocks, each with its own PIN unlock that lifts that block and nothing else: the blacklist for
     * this package, this package's own daily limit (appLimitMinutes, 0 = none, against appUsedSeconds),
     * the schedule windows of that day (MON..SUN), and the day's overall quota. When two apply at once
     * each needs its own PIN. On top of them, lockAll blocks everything until a PIN lifts it, and
     * grantAll (extra time given from the home screen) lifts every block, lockAll included, while it lasts.
     */
    static Decision evaluate(String foregroundPackage, Set<String> blacklist, int day, int nowMinutes,
                              Settings s, int usedSecondsToday, int appLimitMinutes, int appUsedSeconds,
                              boolean blacklistOverridden, boolean appLimitOverridden,
                              boolean scheduleOverridden, boolean quotaOverridden,
                              boolean lockAll, boolean grantAll) {
        if (grantAll) return new Decision(false, false, false, false, false);
        boolean appLimitBlocked = appLimitMinutes > 0 && appUsedSeconds >= appLimitMinutes * 60 && !appLimitOverridden;
        boolean appBlocked = blacklist.contains(foregroundPackage) && !blacklistOverridden;
        boolean scheduleBlocked = !scheduleOverridden && !allowedByWindows(s.windowsOn(day), nowMinutes);
        int quota = s.quotaOn(day);
        boolean quotaBlocked = !quotaOverridden && quota > 0 && usedSecondsToday >= quota * 60;
        return new Decision(appBlocked, scheduleBlocked, quotaBlocked, appLimitBlocked, lockAll);
    }

    /**
     * The TV's settings follow none of the other rules (no schedule, no limit, never counted, not lifted by
     * extra time): only settings protection, lifted by its own PIN unlock.
     */
    static Decision evaluateProtected(boolean protectionOn, boolean overridden) {
        return new Decision(false, false, false, false, false, protectionOn && !overridden);
    }

    /**
     * Minutes from now until the first blocked minute, when that comes within horizon minutes and now is
     * still allowed; -1 when nothing is about to end (no windows, already blocked, or beyond the horizon).
     */
    static int minutesUntilScheduleBlock(List<Window> windows, int nowMinutes, int horizon) {
        if (windows.isEmpty() || !allowedByWindows(windows, nowMinutes)) return -1;
        for (int m = 1; m <= horizon; m++) {
            if (!allowedByWindows(windows, wrap(nowMinutes + m))) return m;
        }
        return -1;
    }

    /**
     * The minute (0..1439) at which today's schedule next blocks, looking at most to midnight; -1 when it does
     * not block again today (no windows, already blocked, or allowed until the end of the day).
     */
    static int nextScheduleBlock(List<Window> windows, int nowMinutes) {
        int m = minutesUntilScheduleBlock(windows, nowMinutes, DAY_MINUTES - 1 - nowMinutes);
        return m < 0 ? -1 : nowMinutes + m;
    }

    /**
     * Minutes from now to the end of the next allowed window: the next one still to start today, else the
     * first one tomorrow. -1 when there is none (so the caller falls back to the end of the day).
     */
    static int minutesUntilNextWindowEnd(List<Window> today, List<Window> tomorrow, int nowMinutes) {
        Window next = null;
        for (Window w : today) {
            if (w.start == w.end || w.start <= nowMinutes) continue;
            if (next == null || w.start < next.start) next = w;
        }
        if (next != null) return next.start - nowMinutes + length(next);
        Window first = null;
        for (Window w : tomorrow) {
            if (w.start == w.end) continue;
            if (first == null || w.start < first.start) first = w;
        }
        if (first != null) return DAY_MINUTES - nowMinutes + first.start + length(first);
        return -1;
    }

    private static int length(Window w) {
        return w.end > w.start ? w.end - w.start : w.end + DAY_MINUTES - w.start;
    }

    static String clock(int minute, boolean h24) {
        int h = minute / 60, m = minute % 60;
        if (h24) return String.format(Locale.ROOT, "%02d:%02d", h, m);
        return String.format(Locale.ROOT, "%d:%02d %s", h % 12 == 0 ? 12 : h % 12, m, h < 12 ? "AM" : "PM");
    }

    /** "08:00-09:00, 16:00-20:00", for the lock screen; empty windows reads as "no restriction". */
    static String describeWindows(List<Window> windows, boolean h24) {
        StringBuilder sb = new StringBuilder();
        for (Window w : windows) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(clock(w.start, h24)).append('-').append(clock(w.end, h24));
        }
        return sb.toString();
    }

    /**
     * A day mask as people say it, from the seven short names (Monday first): "Mon-Fri", "Sat, Sun",
     * "Every day" (everyDay), or a list. Runs of three or more days are joined with a dash.
     */
    static String describeDays(int mask, String[] shortNames, String everyDay) {
        if ((mask & ALL_DAYS) == ALL_DAYS) return everyDay;
        StringBuilder sb = new StringBuilder();
        int d = 0;
        while (d < 7) {
            if ((mask & (1 << d)) == 0) {
                d++;
                continue;
            }
            int runEnd = d;
            while (runEnd + 1 < 7 && (mask & (1 << (runEnd + 1))) != 0) runEnd++;
            if (sb.length() > 0) sb.append(", ");
            if (runEnd - d >= 2) sb.append(shortNames[d]).append('–').append(shortNames[runEnd]);
            else {
                sb.append(shortNames[d]);
                if (runEnd > d) sb.append(", ").append(shortNames[runEnd]);
            }
            d = runEnd + 1;
        }
        return sb.toString();
    }

    static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    static int wrap(int minute) {
        return ((minute % DAY_MINUTES) + DAY_MINUTES) % DAY_MINUTES;
    }

    private static void clampWindow(Window w) {
        w.start = wrap(round(w.start, TIME_STEP));
        w.end = wrap(round(w.end, TIME_STEP));
        w.days &= ALL_DAYS;
    }

    private static int round(int value, int step) {
        return Math.round(value / (float) step) * step;
    }
}
