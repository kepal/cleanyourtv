package com.simonegiansante.screentime;

import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * The week drawn on the left; on the right the list of allowed windows, or the editor of one of them.
 * OK on a window opens it: Left/Right move its start and end, OK ticks its days, Back closes it. Every
 * change is saved at once, as everywhere else in the app.
 */
final class SchedulePane extends MainActivity.Pane {
    private Rules.Settings s;
    private Ui.Week week;
    private LinearLayout side;
    /** The window being edited, or -1 for the list. */
    private int editing = -1;
    /** The window to put the focus back on when the editor closes. */
    private int returnTo = -1;
    private View first;
    private String[] shortDays;

    SchedulePane(MainActivity a) {
        super(a);
    }

    @Override
    View firstFocus() {
        return first;
    }

    @Override
    boolean back() {
        if (editing < 0) return false;
        returnTo = editing;
        editing = -1;
        showSide();
        if (first != null) first.requestFocus();
        return true;
    }

    @Override
    View build() {
        s = Prefs.loadSettings(a);
        shortDays = a.getResources().getStringArray(R.array.days_short);
        LinearLayout page = Ui.column(a);

        LinearLayout header = Ui.row(a);
        LinearLayout titles = Ui.column(a);
        titles.addView(Ui.bold(a, a.getString(R.string.nav_schedule), 30, Ui.TEXT));
        titles.addView(Ui.text(a, a.getString(R.string.schedule_subtitle), 13, Ui.TEXT3), Ui.top(a, Ui.wrap(), 6));
        header.addView(titles, Ui.weight(1));
        if (Prefs.isHolidayToday(a)) header.addView(Ui.pill(a, a.getString(R.string.schedule_holiday_pill), Ui.YELLOW, Ui.YELLOW_BG));
        page.addView(header);

        LinearLayout body = Ui.row(a);
        body.setGravity(Gravity.NO_GRAVITY);
        body.setBaselineAligned(false);

        LinearLayout weekCard = Ui.column(a);
        weekCard.setBackground(Ui.outlined(a, Ui.CARD, Ui.LINE, 1, 18));
        int p = Ui.dp(a, 16);
        weekCard.setPadding(p, p, p, Ui.dp(a, 14));
        week = new Ui.Week(a, shortDays);
        weekCard.addView(week, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout legend = Ui.row(a);
        legend.addView(swatch(Ui.ACCENT, false));
        legend.addView(Ui.text(a, a.getString(R.string.schedule_legend_allowed), 11, Ui.TEXT3), Ui.left(a, Ui.wrap(), 6));
        legend.addView(swatch(Ui.SUNK, true), Ui.left(a, Ui.wrap(), 16));
        legend.addView(Ui.text(a, a.getString(R.string.schedule_legend_blocked), 11, Ui.TEXT3), Ui.left(a, Ui.wrap(), 6));
        View now = new View(a);
        now.setBackgroundColor(Ui.YELLOW);
        legend.addView(now, Ui.left(a, new LinearLayout.LayoutParams(Ui.dp(a, 2), Ui.dp(a, 12)), 16));
        legend.addView(Ui.text(a, a.getString(R.string.schedule_legend_now), 11, Ui.TEXT3), Ui.left(a, Ui.wrap(), 6));
        weekCard.addView(legend, Ui.top(a, Ui.wrap(), 12));
        body.addView(weekCard, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        side = Ui.column(a);
        LinearLayout.LayoutParams sideLp = new LinearLayout.LayoutParams(Ui.dp(a, 250), ViewGroup.LayoutParams.MATCH_PARENT);
        sideLp.leftMargin = Ui.dp(a, 16);
        body.addView(side, sideLp);
        page.addView(body, Ui.top(a, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f), 16));

        page.addView(Ui.text(a, a.getString(R.string.hint_schedule), 12, Ui.TEXT4), Ui.top(a, Ui.wrap(), 12));
        showSide();
        return page;
    }

    private View swatch(int color, boolean outline) {
        View v = new View(a);
        v.setBackground(outline ? Ui.outlined(a, color, 0xFF2A3757, 1, 3) : Ui.round(color, 3, a));
        v.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(a, 12), Ui.dp(a, 12)));
        return v;
    }

    private void redrawWeek(Rules.Window highlight) {
        week.set(s.windows, highlight, Prefs.dayToday(), Prefs.nowMinutes());
    }

    private void save() {
        Prefs.saveSettings(a, s);
    }

    private void showSide() {
        side.removeAllViews();
        first = null;
        if (editing >= 0 && editing < s.windows.size()) showEditor(s.windows.get(editing));
        else showList();
    }

    // --- the list of windows ---

    private void showList() {
        redrawWeek(null);
        side.addView(Ui.medium(a, a.getString(R.string.schedule_windows), 13, Ui.TEXT3));
        ScrollView scroll = new ScrollView(a);
        LinearLayout list = Ui.column(a);
        scroll.addView(list);
        side.addView(scroll, Ui.top(a, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f), 8));
        boolean h24 = DateFormat.is24HourFormat(a);
        View back = null;
        for (int i = 0; i < s.windows.size(); i++) {
            Rules.Window w = s.windows.get(i);
            int index = i;
            LinearLayout item = Ui.column(a);
            item.setTag("window" + i);
            item.setBackground(Ui.focusCard(a, Ui.CARD, 14));
            int h = Ui.dp(a, 14), v = Ui.dp(a, 10);
            item.setPadding(h, v, h, v);
            item.addView(Ui.bold(a, range(w, h24), 17, Ui.TEXT));
            item.addView(Ui.text(a, days(w.days), 12, Ui.TEXT3), Ui.top(a, Ui.wrap(), 4));
            Ui.focusable(item, () -> {
                editing = index;
                showSide();
                if (first != null) first.requestFocus();
            });
            item.setOnFocusChangeListener((x, has) -> {
                if (has) redrawWeek(w);
            });
            list.addView(item, Ui.top(a, Ui.fillWidth(), i == 0 ? 0 : 8));
            if (first == null) first = item;
            if (i == returnTo) back = item;
        }
        if (s.windows.isEmpty()) {
            TextView none = Ui.text(a, a.getString(R.string.schedule_none), 12, Ui.TEXT3);
            none.setLineSpacing(0, 1.15f);
            list.addView(none);
        }
        if (s.windows.size() < Rules.MAX_WINDOWS) {
            LinearLayout add = Ui.row(a);
            add.setTag("addWindow");
            add.setBackground(Ui.focusCard(a, Ui.SUNK, 14));
            int h = Ui.dp(a, 14), v = Ui.dp(a, 12);
            add.setPadding(h, v, h, v);
            add.addView(Ui.icon(a, R.drawable.ic_plus, Ui.ACCENT_SOFT, 18));
            add.addView(Ui.medium(a, a.getString(R.string.schedule_add), 14, Ui.TEXT), Ui.left(a, Ui.wrap(), 10));
            Ui.focusable(add, () -> {
                int start = s.windows.isEmpty() ? 8 * 60 : s.windows.get(s.windows.size() - 1).end;
                s.windows.add(new Rules.Window(start, Rules.wrap(start + 60), Rules.ALL_DAYS));
                save();
                editing = s.windows.size() - 1;
                showSide();
                if (first != null) first.requestFocus();
            });
            add.setOnFocusChangeListener((x, has) -> {
                if (has) redrawWeek(null);
            });
            list.addView(add, Ui.top(a, Ui.fillWidth(), s.windows.isEmpty() ? 12 : 8));
            if (first == null) first = add;
        }
        if (back != null) {
            first = back;
            returnTo = -1;
        }
    }

    // --- one window's editor ---

    private void showEditor(Rules.Window w) {
        redrawWeek(w);
        boolean h24 = DateFormat.is24HourFormat(a);
        LinearLayout card = Ui.column(a);
        card.setBackground(Ui.outlined(a, 0xFF131F38, Ui.ACCENT, 2, 18));
        int p = Ui.dp(a, 16);
        card.setPadding(p, p, p, p);

        TextView label = Ui.medium(a, a.getString(R.string.schedule_window_n, editing + 1), 11, Ui.ACCENT_SOFT);
        label.setLetterSpacing(0.08f);
        card.addView(label);
        TextView title = Ui.bold(a, range(w, h24), 20, Ui.TEXT);
        card.addView(title, Ui.top(a, Ui.wrap(), 6));

        TextView[] startValue = new TextView[1];
        TextView[] endValue = new TextView[1];
        LinearLayout times = Ui.row(a);
        times.setBaselineAligned(false);
        View startBox = timeBox(a.getString(R.string.schedule_from), Rules.clock(w.start, h24), startValue, d -> {
            w.start = Rules.wrap(w.start + d * Rules.TIME_STEP);
            save();
            startValue[0].setText(Rules.clock(w.start, h24));
            title.setText(range(w, h24));
            redrawWeek(w);
        });
        startBox.setTag("from");
        times.addView(startBox, Ui.weight(1));
        View endBox = timeBox(a.getString(R.string.schedule_to), Rules.clock(w.end, h24), endValue, d -> {
            w.end = Rules.wrap(w.end + d * Rules.TIME_STEP);
            save();
            endValue[0].setText(Rules.clock(w.end, h24));
            title.setText(range(w, h24));
            redrawWeek(w);
        });
        endBox.setTag("to");
        times.addView(endBox, Ui.left(a, Ui.weight(1), 10));
        card.addView(times, Ui.top(a, Ui.fillWidth(), 14));
        first = startBox;

        card.addView(Ui.text(a, a.getString(R.string.schedule_days), 12, Ui.TEXT3), Ui.top(a, Ui.wrap(), 14));
        LinearLayout chips = Ui.row(a);
        for (int d = 0; d < 7; d++) {
            int day = d;
            TextView chip = Ui.medium(a, shortDays[d].substring(0, 1), 13, Ui.TEXT);
            chip.setTag("day" + d);
            chip.setGravity(Gravity.CENTER);
            paintDay(chip, w.on(d));
            Ui.focusable(chip, () -> {
                int next = w.days ^ (1 << day);
                if ((next & Rules.ALL_DAYS) == 0) return; // a window keeps at least one day
                w.days = next;
                save();
                paintDay(chip, w.on(day));
                redrawWeek(w);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(a, 32), 1f);
            if (d > 0) lp.leftMargin = Ui.dp(a, 4);
            chips.addView(chip, lp);
        }
        card.addView(chips, Ui.top(a, Ui.fillWidth(), 6));

        LinearLayout buttons = Ui.row(a);
        TextView done = button(a.getString(R.string.schedule_done), Ui.TEXT, true);
        done.setTag("done");
        Ui.focusable(done, this::back);
        buttons.addView(done, Ui.weight(1));
        TextView remove = button(a.getString(R.string.schedule_remove), Ui.RED, false);
        remove.setTag("remove");
        Ui.focusable(remove, () -> {
            s.windows.remove(editing);
            save();
            editing = -1;
            returnTo = -1;
            showSide();
            if (first != null) first.requestFocus();
        });
        buttons.addView(remove, Ui.left(a, Ui.wrap(), 10));
        card.addView(buttons, Ui.top(a, Ui.fillWidth(), 18));

        side.addView(card, Ui.fillWidth());
    }

    private interface Step {
        void step(int direction);
    }

    /** A focusable box with a time in it: Left/Right move it by TIME_STEP, held keys repeat. */
    private View timeBox(String caption, String value, TextView[] valueOut, Step step) {
        LinearLayout box = Ui.column(a);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setBackground(Ui.focusCard(a, Ui.SUNK, 12));
        int v = Ui.dp(a, 10);
        box.setPadding(0, v, 0, v);
        box.addView(Ui.text(a, caption, 11, Ui.TEXT3));
        TextView t = Ui.bold(a, value, 24, Ui.TEXT);
        box.addView(t, Ui.top(a, Ui.wrap(), 4));
        box.addView(Ui.text(a, "◀  ▶", 11, Ui.TEXT4), Ui.top(a, Ui.wrap(), 4));
        valueOut[0] = t;
        box.setFocusable(true);
        box.setOnKeyListener((x, code, e) -> {
            if (code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT) return false;
            if (e.getAction() == KeyEvent.ACTION_DOWN) step.step(code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
            return true;
        });
        return box;
    }

    private TextView button(String label, int color, boolean primary) {
        TextView b = Ui.medium(a, label, 14, color);
        b.setGravity(Gravity.CENTER);
        b.setBackground(primary ? Ui.focusSolid(a, Ui.ACCENT, 12) : Ui.focusCard(a, Ui.CARD, 12));
        int h = Ui.dp(a, 16), v = Ui.dp(a, 11);
        b.setPadding(h, v, h, v);
        return b;
    }

    private void paintDay(TextView chip, boolean on) {
        chip.setBackground(on ? Ui.focusSolid(a, Ui.ACCENT, 8) : Ui.focusCard(a, Ui.SUNK, 8));
        chip.setTextColor(on ? 0xFFFFFFFF : Ui.TEXT3);
    }

    private String range(Rules.Window w, boolean h24) {
        if (w.start == w.end) return a.getString(R.string.schedule_all_day);
        String r = Rules.clock(w.start, h24) + " – " + Rules.clock(w.end, h24);
        return w.end < w.start ? r + " (+1)" : r;
    }

    private String days(int mask) {
        return Rules.describeDays(mask, shortDays, a.getString(R.string.schedule_every_day));
    }
}
