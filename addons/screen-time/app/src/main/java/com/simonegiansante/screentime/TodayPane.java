package com.simonegiansante.screentime;

import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * The first section: where the day stands (the overall limit as a ring, the apps used most), and the quick
 * actions a parent wants from the sofa: more time for everything, block everything, holiday mode.
 */
final class TodayPane extends MainActivity.Pane {
    private View first;

    TodayPane(MainActivity a) {
        super(a);
    }

    @Override
    View firstFocus() {
        return first;
    }

    @Override
    View build() {
        long now = System.currentTimeMillis();
        Rules.Settings s = Prefs.loadSettings(a);
        LinearLayout page = Ui.column(a);

        // Header: the date, the title, and what the schedule says right now.
        LinearLayout header = Ui.row(a);
        header.setGravity(Gravity.BOTTOM);
        LinearLayout titles = Ui.column(a);
        String date = DateFormat.format("EEEE d MMMM", new Date()).toString();
        titles.addView(Ui.text(a, capitalize(date), 13, Ui.TEXT3));
        titles.addView(Ui.bold(a, a.getString(R.string.nav_today), 30, Ui.TEXT), Ui.top(a, Ui.wrap(), 4));
        header.addView(titles, Ui.weight(1));
        header.addView(statusPill(s, now));
        page.addView(header);

        // Two cards side by side: the day's limit, and the apps used most.
        LinearLayout cards = Ui.row(a);
        cards.setBaselineAligned(false);
        cards.setGravity(Gravity.NO_GRAVITY);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        cards.addView(quotaCard(s, now), lp1);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        lp2.leftMargin = Ui.dp(a, 14);
        cards.addView(topAppsCard(), lp2);
        page.addView(cards, Ui.top(a, Ui.fillWidth(), 16));

        // More time for everything, today only.
        long grant = Prefs.grantAllUntil(a);
        boolean granted = grant > now;
        TextView grantLabel = Ui.medium(a, granted
                ? a.getString(R.string.today_grant_active, Ui.clockAt(a, grant))
                : a.getString(R.string.today_grant_label), 13, granted ? Ui.GREEN : Ui.TEXT3);
        page.addView(grantLabel, Ui.top(a, Ui.wrap(), 16));
        LinearLayout grants = Ui.row(a);
        first = action(grants, "grant15", R.drawable.ic_timer, Ui.GREEN, a.getString(R.string.today_grant_15), null,
                () -> grant(15 * 60_000L), 0);
        action(grants, "grant60", R.drawable.ic_timer, Ui.GREEN, a.getString(R.string.today_grant_60), null,
                () -> grant(60 * 60_000L), 12);
        action(grants, "grantMidnight", R.drawable.ic_moon, Ui.GREEN, a.getString(R.string.today_grant_midnight), null,
                () -> {
                    Prefs.setGrantAllUntil(a, Prefs.endOfTodayMillis());
                    a.refresh();
                }, 12);
        if (granted) {
            action(grants, "grantEnd", R.drawable.ic_check, Ui.TEXT2, a.getString(R.string.today_grant_end), null,
                    () -> {
                        Prefs.setGrantAllUntil(a, 0L);
                        a.refresh();
                    }, 12);
        }
        page.addView(grants, Ui.top(a, Ui.fillWidth(), 8));

        // Block everything, holiday mode.
        LinearLayout switches = Ui.row(a);
        boolean lockAll = Prefs.isLockAll(a);
        action(switches, "lockAll", R.drawable.ic_lock, lockAll ? Ui.GREEN : Ui.RED,
                a.getString(lockAll ? R.string.today_unlock_all : R.string.today_lock_all),
                a.getString(lockAll ? R.string.today_unlock_all_detail : R.string.today_lock_all_detail),
                () -> {
                    boolean on = !Prefs.isLockAll(a);
                    if (on) Prefs.setGrantAllUntil(a, 0L);
                    Prefs.setLockAll(a, on);
                    a.refresh();
                }, 0);
        boolean holiday = Prefs.isHolidayToday(a);
        action(switches, "holiday", R.drawable.ic_holiday, holiday ? Ui.YELLOW : Ui.ACCENT_SOFT,
                a.getString(holiday ? R.string.today_holiday_on : R.string.today_holiday),
                a.getString(holiday ? R.string.today_holiday_on_detail : R.string.today_holiday_detail),
                () -> {
                    Prefs.setHolidayToday(a, !Prefs.isHolidayToday(a));
                    a.refresh();
                }, 12);
        page.addView(switches, Ui.top(a, Ui.fillWidth(), 12));

        page.addView(Ui.space(a), new LinearLayout.LayoutParams(1, 0, 1f));
        page.addView(Ui.text(a, a.getString(R.string.hint_today), 12, Ui.TEXT4));
        return page;
    }

    private void grant(long millis) {
        long now = System.currentTimeMillis();
        long from = Math.max(now, Prefs.grantAllUntil(a));
        Prefs.setGrantAllUntil(a, Math.min(from + millis, Prefs.endOfTodayMillis()));
        a.refresh();
    }

    /** One quick-action button: an icon, a label, an optional second line; added to row with a left gap. */
    private View action(LinearLayout row, String tag, int icon, int tint, String label, String detail, Runnable onClick, float gapDp) {
        LinearLayout b = Ui.row(a);
        b.setTag(tag);
        b.setBackground(Ui.focusCard(a, Ui.CARD, 14));
        int h = Ui.dp(a, 14), v = Ui.dp(a, detail == null ? 13 : 10);
        b.setPadding(h, v, h, v);
        b.addView(Ui.icon(a, icon, tint, 20));
        LinearLayout texts = Ui.column(a);
        texts.addView(Ui.oneLine(Ui.medium(a, label, 14, Ui.TEXT)));
        if (detail != null) texts.addView(Ui.oneLine(Ui.text(a, detail, 11, Ui.TEXT3)), Ui.top(a, Ui.wrap(), 3));
        b.addView(texts, Ui.left(a, Ui.weight(1), 10));
        Ui.focusable(b, onClick);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = Ui.dp(a, gapDp);
        row.addView(b, lp);
        return b;
    }

    private View statusPill(Rules.Settings s, long now) {
        if (Prefs.isLockAll(a) && Prefs.grantAllUntil(a) <= now) {
            return Ui.pill(a, a.getString(R.string.today_status_locked), Ui.RED, Ui.RED_BG);
        }
        if (Prefs.grantAllUntil(a) > now) {
            return Ui.pill(a, a.getString(R.string.today_status_granted, Ui.clockAt(a, Prefs.grantAllUntil(a))), Ui.GREEN, Ui.GREEN_BG);
        }
        boolean h24 = DateFormat.is24HourFormat(a);
        List<Rules.Window> today = s.windowsOn(Prefs.scheduleDay(a));
        int nowMin = Prefs.nowMinutes();
        if (Prefs.scheduleOverrideUntil(a) > now) {
            return Ui.pill(a, a.getString(R.string.today_status_schedule_unlocked, Ui.clockAt(a, Prefs.scheduleOverrideUntil(a))), Ui.GREEN, Ui.GREEN_BG);
        }
        if (today.isEmpty()) return Ui.pill(a, a.getString(R.string.today_status_no_windows), Ui.TEXT2, Ui.PILL);
        if (!Rules.allowedByWindows(today, nowMin)) {
            return Ui.pill(a, a.getString(R.string.today_status_closed), Ui.YELLOW, Ui.YELLOW_BG);
        }
        int block = Rules.nextScheduleBlock(today, nowMin);
        if (block < 0) {
            // Allowed to the end of today: when does tomorrow's schedule first block?
            List<Rules.Window> tomorrow = s.windowsOn(Prefs.dayTomorrow());
            if (tomorrow.isEmpty()) block = -1;
            else if (!Rules.allowedByWindows(tomorrow, 0)) block = 0;
            else block = Rules.nextScheduleBlock(tomorrow, 0);
        }
        if (block < 0) return Ui.pill(a, a.getString(R.string.today_status_open), Ui.TEXT2, Ui.PILL);
        return Ui.pill(a, a.getString(R.string.today_status_until, Rules.clock(block, h24)), Ui.TEXT2, Ui.PILL);
    }

    private View quotaCard(Rules.Settings s, long now) {
        LinearLayout card = Ui.row(a);
        card.setBackground(Ui.outlined(a, Ui.CARD, Ui.LINE, 1, 18));
        int p = Ui.dp(a, 18);
        card.setPadding(p, p, p, p);

        int used = Prefs.usedSecondsToday(a);
        Ui.Ring ring = new Ui.Ring(a);
        TextView title, detail;
        String hours = Ui.minutes(a, used);
        int quota = s.quotaOn(Prefs.scheduleDay(a));
        if (quota > 0) {
            int left = quota * 60 - used;
            float f = used / (float) (quota * 60);
            boolean lifted = Prefs.quotaOverrideUntil(a) > now;
            int color = left <= 0 && !lifted ? Ui.RED : f >= 0.8f ? Ui.ORANGE : Ui.ACCENT;
            ring.set(f, color, hours, a.getString(R.string.today_ring_of, Ui.limit(a, quota)));
            title = Ui.medium(a, left > 0 ? a.getString(R.string.today_left, Ui.minutes(a, left))
                    : a.getString(R.string.today_quota_done), 17, Ui.TEXT);
            detail = Ui.text(a, lifted ? a.getString(R.string.today_quota_lifted, Ui.clockAt(a, Prefs.quotaOverrideUntil(a)))
                    : a.getString(Prefs.scheduleDay(a) >= Rules.SAT ? R.string.today_quota_detail_weekend
                    : R.string.today_quota_detail_weekday, Ui.limit(a, quota)), 12, Ui.TEXT2);
        } else {
            ring.set(0f, Ui.ACCENT, hours, a.getString(R.string.today_ring_today));
            title = Ui.medium(a, a.getString(R.string.today_no_quota), 17, Ui.TEXT);
            detail = Ui.text(a, a.getString(R.string.today_no_quota_detail), 12, Ui.TEXT2);
        }
        card.addView(ring, new LinearLayout.LayoutParams(Ui.dp(a, 112), Ui.dp(a, 112)));
        LinearLayout texts = Ui.column(a);
        texts.addView(title);
        detail.setLineSpacing(0, 1.15f);
        texts.addView(detail, Ui.top(a, Ui.wrap(), 6));
        card.addView(texts, Ui.left(a, Ui.weight(1), 16));
        return card;
    }

    private View topAppsCard() {
        LinearLayout card = Ui.column(a);
        card.setBackground(Ui.outlined(a, Ui.CARD, Ui.LINE, 1, 18));
        int p = Ui.dp(a, 18);
        card.setPadding(p, Ui.dp(a, 16), p, Ui.dp(a, 16));
        card.addView(Ui.medium(a, a.getString(R.string.today_top_apps), 14, Ui.TEXT));

        Map<String, Integer> usage = Prefs.appUsageToday(a);
        List<String> pkgs = new ArrayList<>(usage.keySet());
        Collections.sort(pkgs, (x, y) -> Integer.compare(usage.get(y), usage.get(x)));
        if (pkgs.isEmpty()) {
            card.addView(Ui.text(a, a.getString(R.string.usage_none), 12, Ui.TEXT3), Ui.top(a, Ui.wrap(), 12));
            return card;
        }
        int max = usage.get(pkgs.get(0));
        for (int i = 0; i < Math.min(3, pkgs.size()); i++) {
            String pkg = pkgs.get(i);
            int used = usage.get(pkg);
            int limit = Prefs.appLimitMinutes(a, pkg);
            LinearLayout line = Ui.row(a);
            line.addView(Ui.oneLine(Ui.text(a, Apps.label(a, pkg), 13, Ui.TEXT)), Ui.weight(1));
            String value = limit > 0 ? a.getString(R.string.today_app_with_limit, Ui.minutes(a, used), Ui.limit(a, limit))
                    : Ui.minutes(a, used);
            float f = limit > 0 ? used / (float) (limit * 60) : used / (float) Math.max(1, max);
            int color = limit > 0 ? (f >= 0.8f ? Ui.ORANGE : Ui.ACCENT) : Ui.MUTED_BAR;
            line.addView(Ui.text(a, value, 12, limit > 0 && f >= 0.8f ? Ui.YELLOW : Ui.TEXT2), Ui.left(a, Ui.wrap(), 8));
            card.addView(line, Ui.top(a, Ui.fillWidth(), i == 0 ? 12 : 10));
            Ui.Bar bar = new Ui.Bar(a);
            bar.set(f, color);
            card.addView(bar, Ui.top(a, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 6)), 5));
        }
        return card;
    }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
