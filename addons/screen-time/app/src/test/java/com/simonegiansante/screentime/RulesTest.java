package com.simonegiansante.screentime;

import org.junit.Test;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RulesTest {
    private static final Set<String> NO_BLACKLIST = Collections.emptySet();

    @Test
    public void inWindow_sameStartEnd_isWholeDay() {
        assertTrue(Rules.inWindow(480, 480, 0));
        assertTrue(Rules.inWindow(480, 480, 1200));
    }

    @Test
    public void inWindow_ordinaryWindow() {
        assertTrue(Rules.inWindow(480, 1200, 600));    // 08:00-20:00, at 10:00
        assertFalse(Rules.inWindow(480, 1200, 1260));  // at 21:00
        assertFalse(Rules.inWindow(480, 1200, 300));   // at 05:00
    }

    @Test
    public void inWindow_crossesMidnight() {
        assertTrue(Rules.inWindow(1320, 60, 30));     // 22:00-01:00, at 00:30
        assertFalse(Rules.inWindow(1320, 60, 600));   // at 10:00
    }

    @Test
    public void noWindows_meansNoScheduleRestriction() {
        Rules.Settings s = new Rules.Settings(); // no windows at all
        Rules.Decision d = Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.MON, 0, s, 0, false, false);
        assertFalse(d.blocked());
    }

    @Test
    public void twoWindows_allowedInEither_blockedBetween() {
        Rules.Settings s = new Rules.Settings();
        s.windows.add(new Rules.Window(8 * 60, 9 * 60, Rules.WEEKDAYS));
        s.windows.add(new Rules.Window(16 * 60, 20 * 60, Rules.WEEKDAYS));
        assertFalse(Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.MON, 8 * 60 + 30, s, 0, false, false).scheduleBlocked);
        assertFalse(Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.MON, 18 * 60, s, 0, false, false).scheduleBlocked);
        assertTrue(Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.MON, 12 * 60, s, 0, false, false).scheduleBlocked);
    }

    @Test
    public void blacklist_blocksEvenInsideTheSchedule() {
        Set<String> blacklist = new HashSet<>();
        blacklist.add("com.example.bad");
        Rules.Settings s = new Rules.Settings();
        Rules.Decision d = Rules.evaluate("com.example.bad", blacklist, Rules.MON, 600, s, 0, false, false);
        assertTrue(d.appBlocked);
        assertFalse(d.scheduleBlocked);
        assertFalse(d.quotaBlocked);
        assertTrue(d.blocked());
    }

    @Test
    public void appOverride_liftsOnlyTheBlacklist_notTheSchedule() {
        Set<String> blacklist = new HashSet<>();
        blacklist.add("com.example.bad");
        Rules.Settings s = new Rules.Settings();
        s.windows.add(new Rules.Window(480, 600, Rules.WEEKDAYS)); // closed by 10:00
        Rules.Decision d = Rules.evaluate("com.example.bad", blacklist, Rules.MON, 900, s, 0, true, false);
        assertFalse(d.appBlocked);
        assertTrue(d.scheduleBlocked);
    }

    @Test
    public void scheduleOverride_liftsOnlyTheSchedule() {
        Set<String> blacklist = new HashSet<>();
        blacklist.add("com.example.bad");
        Rules.Settings s = new Rules.Settings();
        s.windows.add(new Rules.Window(480, 600, Rules.WEEKDAYS));
        s.quotaWeekday = 30;
        Rules.Decision d = Rules.evaluate("com.example.bad", blacklist, Rules.MON, 900, s, 999_999, 30, 999_999,
                false, false, true, false);
        assertTrue(d.appBlocked);
        assertFalse(d.scheduleBlocked);
        assertTrue(d.quotaBlocked);
        assertTrue(d.appLimitBlocked);
    }

    @Test
    public void eachOverride_liftsItsOwnBlockOnly() {
        Set<String> blacklist = new HashSet<>();
        blacklist.add("com.example.bad");
        Rules.Settings s = new Rules.Settings();
        s.windows.add(new Rules.Window(480, 600, Rules.WEEKDAYS));
        s.quotaWeekday = 30;
        Rules.Decision quota = Rules.evaluate("com.example.bad", blacklist, Rules.MON, 900, s, 999_999, 30, 999_999,
                false, false, false, true);
        assertFalse(quota.quotaBlocked);
        assertTrue(quota.scheduleBlocked && quota.appBlocked && quota.appLimitBlocked);
        Rules.Decision list = Rules.evaluate("com.example.bad", blacklist, Rules.MON, 900, s, 999_999, 30, 999_999,
                true, false, false, false);
        assertFalse(list.appBlocked);
        assertTrue(list.scheduleBlocked && list.quotaBlocked && list.appLimitBlocked);
        Rules.Decision limit = Rules.evaluate("com.example.bad", blacklist, Rules.MON, 900, s, 999_999, 30, 999_999,
                false, true, false, false);
        assertFalse(limit.appLimitBlocked);
        assertTrue(limit.scheduleBlocked && limit.quotaBlocked && limit.appBlocked);
    }

    @Test
    public void quota_blocksOutsideTheWindowsToo_soEachNeedsItsOwnUnlock() {
        Rules.Settings s = new Rules.Settings();
        s.windows.add(new Rules.Window(480, 600, Rules.WEEKDAYS));
        s.quotaWeekday = 30;
        Rules.Decision d = Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.MON, 900, s, 30 * 60, false, false);
        assertTrue(d.scheduleBlocked);
        assertTrue(d.quotaBlocked);
    }

    @Test
    public void quota_blocksOnceSecondsReachTheLimit() {
        Rules.Settings s = new Rules.Settings();
        s.quotaWeekday = 30;
        Rules.Decision underQuota = Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.MON, 600, s, 29 * 60, false, false);
        assertFalse(underQuota.blocked());
        Rules.Decision atQuota = Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.MON, 600, s, 30 * 60, false, false);
        assertTrue(atQuota.quotaBlocked);
    }

    @Test
    public void zeroQuota_meansNoLimit() {
        Rules.Settings s = new Rules.Settings();
        s.quotaWeekday = 0;
        Rules.Decision d = Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.MON, 600, s, 999_999, false, false);
        assertFalse(d.blocked());
    }

    @Test
    public void weekendUsesItsOwnWindows() {
        Rules.Settings s = new Rules.Settings();
        s.windows.add(new Rules.Window(480, 600, Rules.WEEKDAYS));   // weekday window closed by 10:00
        s.windows.add(new Rules.Window(480, 1200, Rules.WEEKEND));  // weekend window open until 20:00
        Rules.Decision weekday = Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.MON, 900, s, 0, false, false);
        assertTrue(weekday.scheduleBlocked);
        Rules.Decision weekend = Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.SAT, 900, s, 0, false, false);
        assertFalse(weekend.blocked());
    }

    @Test
    public void bothRestrictionsCanApplyAtOnce() {
        Set<String> blacklist = new HashSet<>();
        blacklist.add("com.example.bad");
        Rules.Settings s = new Rules.Settings();
        s.windows.add(new Rules.Window(480, 600, Rules.WEEKDAYS));
        Rules.Decision d = Rules.evaluate("com.example.bad", blacklist, Rules.MON, 900, s, 0, false, false);
        assertEquals(true, d.appBlocked);
        assertEquals(true, d.scheduleBlocked);
    }

    @Test
    public void describeWindows_joinsEachRangeWithAComma() {
        java.util.List<Rules.Window> windows = new java.util.ArrayList<>();
        windows.add(new Rules.Window(8 * 60, 9 * 60));
        windows.add(new Rules.Window(16 * 60, 20 * 60));
        assertEquals("08:00-09:00, 16:00-20:00", Rules.describeWindows(windows, true));
    }

    @Test
    public void appLimit_blocksOnlyThatAppOnceItsOwnTimeIsUsed() {
        Rules.Settings s = new Rules.Settings();
        assertFalse(Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.MON, 600, s, 0, 30, 29 * 60, false, false, false, false).blocked());
        Rules.Decision d = Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.MON, 600, s, 0, 30, 30 * 60, false, false, false, false);
        assertTrue(d.appLimitBlocked);
        assertFalse(d.appBlocked);
        assertFalse(d.scheduleBlocked);
    }

    @Test
    public void appLimit_zeroMeansNone_andOverrideLiftsIt() {
        Rules.Settings s = new Rules.Settings();
        assertFalse(Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.MON, 600, s, 0, 0, 999_999, false, false, false, false).blocked());
        assertFalse(Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.MON, 600, s, 0, 30, 999_999, false, true, false, false).blocked());
    }

    @Test
    public void appLimit_isIndependentOfTheScheduleAndBlacklistOverrides() {
        Rules.Settings s = new Rules.Settings();
        Rules.Decision d = Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.MON, 600, s, 0, 30, 31 * 60, true, false, true, true);
        assertTrue(d.appLimitBlocked);
    }

    @Test
    public void minutesUntilScheduleBlock_countsToTheEndOfTheWindow() {
        java.util.List<Rules.Window> w = new java.util.ArrayList<>();
        w.add(new Rules.Window(9 * 60, 12 * 60));
        assertEquals(5, Rules.minutesUntilScheduleBlock(w, 11 * 60 + 55, 5));
        assertEquals(-1, Rules.minutesUntilScheduleBlock(w, 11 * 60 + 40, 5));
        assertEquals(-1, Rules.minutesUntilScheduleBlock(w, 13 * 60, 5));
    }

    @Test
    public void minutesUntilScheduleBlock_adjacentWindowsAreNotAnEnd() {
        java.util.List<Rules.Window> w = new java.util.ArrayList<>();
        w.add(new Rules.Window(8 * 60, 9 * 60));
        w.add(new Rules.Window(9 * 60, 10 * 60));
        assertEquals(-1, Rules.minutesUntilScheduleBlock(w, 8 * 60 + 57, 5));
        assertEquals(3, Rules.minutesUntilScheduleBlock(w, 9 * 60 + 57, 5));
    }

    @Test
    public void minutesUntilScheduleBlock_noWindowsMeansNeverBlocked() {
        assertEquals(-1, Rules.minutesUntilScheduleBlock(new java.util.ArrayList<>(), 600, 5));
    }

    @Test
    public void nextWindowEnd_isTheNextOneStillToStartToday() {
        java.util.List<Rules.Window> today = new java.util.ArrayList<>();
        today.add(new Rules.Window(7 * 60, 7 * 60 + 55));
        today.add(new Rules.Window(9 * 60, 12 * 60));
        assertEquals(4 * 60 + 3, Rules.minutesUntilNextWindowEnd(today, new java.util.ArrayList<>(), 7 * 60 + 57));
    }

    @Test
    public void nextWindowEnd_aWindowPastMidnightEndsTheNextMorning() {
        java.util.List<Rules.Window> today = new java.util.ArrayList<>();
        today.add(new Rules.Window(9 * 60, 2 * 60));
        // at 08:00: 1 h to the start, then 17 h until 02:00 the next day
        assertEquals(18 * 60, Rules.minutesUntilNextWindowEnd(today, new java.util.ArrayList<>(), 8 * 60));
    }

    @Test
    public void nextWindowEnd_usesTomorrowWhenTodayIsOver() {
        java.util.List<Rules.Window> tomorrow = new java.util.ArrayList<>();
        tomorrow.add(new Rules.Window(7 * 60, 8 * 60));
        // at 22:00: 2 h to midnight, 7 h to the start, 1 h long
        assertEquals(10 * 60, Rules.minutesUntilNextWindowEnd(new java.util.ArrayList<>(), tomorrow, 22 * 60));
        assertEquals(-1, Rules.minutesUntilNextWindowEnd(new java.util.ArrayList<>(), new java.util.ArrayList<>(), 22 * 60));
    }

    @Test
    public void eachDayUsesOnlyTheWindowsMarkedForIt() {
        Rules.Settings s = new Rules.Settings();
        s.windows.add(new Rules.Window(16 * 60, 18 * 60, 1 << Rules.WED));
        s.windows.add(new Rules.Window(8 * 60, 20 * 60, Rules.WEEKEND));
        // Wednesday: only 16-18. Monday has no window at all, so no schedule restriction that day.
        assertTrue(Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.WED, 12 * 60, s, 0, false, false).scheduleBlocked);
        assertFalse(Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.WED, 17 * 60, s, 0, false, false).scheduleBlocked);
        assertFalse(Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.MON, 12 * 60, s, 0, false, false).scheduleBlocked);
        assertTrue(Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.SUN, 21 * 60, s, 0, false, false).scheduleBlocked);
    }

    @Test
    public void lockAll_blocksEvenAnUnrestrictedApp_andGrantAllLiftsEverything() {
        Set<String> blacklist = new HashSet<>();
        blacklist.add("com.example.bad");
        Rules.Settings s = new Rules.Settings();
        s.windows.add(new Rules.Window(480, 600, Rules.WEEKDAYS));
        s.quotaWeekday = 30;
        Rules.Decision locked = Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.MON, 500, s, 0, 0, 0,
                false, false, false, false, true, false);
        assertTrue(locked.lockAllBlocked);
        assertTrue(locked.blocked());
        Rules.Decision granted = Rules.evaluate("com.example.bad", blacklist, Rules.MON, 900, s, 999_999, 30, 999_999,
                false, false, false, false, true, true);
        assertFalse(granted.blocked());
    }

    @Test
    public void nextScheduleBlock_isTheEndOfTheCurrentWindowToday() {
        java.util.List<Rules.Window> w = new java.util.ArrayList<>();
        w.add(new Rules.Window(7 * 60, 8 * 60));
        w.add(new Rules.Window(8 * 60 + 15, 3 * 60));
        assertEquals(7 * 60 + 59 + 1, Rules.nextScheduleBlock(w, 7 * 60 + 30));
        // 08:15-03:00 runs past midnight: nothing blocks again before the day ends.
        assertEquals(-1, Rules.nextScheduleBlock(w, 22 * 60));
        assertEquals(-1, Rules.nextScheduleBlock(new java.util.ArrayList<>(), 600));
    }

    @Test
    public void describeDays_joinsRunsAndNamesEveryDay() {
        String[] names = {"Lun", "Mar", "Mer", "Gio", "Ven", "Sab", "Dom"};
        assertEquals("Lun–Ven", Rules.describeDays(Rules.WEEKDAYS, names, "Ogni giorno"));
        assertEquals("Sab, Dom", Rules.describeDays(Rules.WEEKEND, names, "Ogni giorno"));
        assertEquals("Ogni giorno", Rules.describeDays(Rules.ALL_DAYS, names, "Ogni giorno"));
        assertEquals("Lun, Mer, Ven", Rules.describeDays(0b0010101, names, "Ogni giorno"));
        assertEquals("Lun–Mer, Sab", Rules.describeDays(0b0100111, names, "Ogni giorno"));
    }

    @Test
    public void weekdaysAndWeekendHaveTheirOwnDailyLimit() {
        Rules.Settings s = new Rules.Settings();
        s.quotaWeekday = 60;
        s.quotaWeekend = 180;
        assertTrue(Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.FRI, 600, s, 90 * 60, false, false).quotaBlocked);
        assertFalse(Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.SAT, 600, s, 90 * 60, false, false).quotaBlocked);
        assertTrue(Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.SUN, 600, s, 180 * 60, false, false).quotaBlocked);
        s.quotaWeekend = 0;
        assertFalse(Rules.evaluate("com.example.app", NO_BLACKLIST, Rules.SUN, 600, s, 999_999, false, false).quotaBlocked);
    }

    @Test
    public void settings_areProtectedOnlyByTheirOwnSwitchAndUnlock() {
        assertTrue(Rules.isProtected("com.android.tv.settings"));
        assertTrue(Rules.isProtected("com.google.android.packageinstaller"));
        assertFalse(Rules.isProtected("com.sony.dtv.tvx"));
        assertFalse(Rules.isProtected(null));
        assertTrue(Rules.evaluateProtected(true, false).settingsBlocked);
        assertFalse(Rules.evaluateProtected(true, true).blocked());
        assertFalse(Rules.evaluateProtected(false, false).blocked());
    }
}
