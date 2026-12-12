package com.simonegiansante.screentime;

import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Every input and app as a tile with today's time and its state; the tile under the remote's focus is
 * shown on the right, where OK leads: its own daily limit (Left/Right), always blocked or not, and a
 * quick 15 minutes more for today. Filters at the top narrow the grid.
 */
final class AppsPane extends MainActivity.Pane {
    private static final int ALL = 0, LIMITED = 1, BLOCKED = 2, INPUTS = 3;
    private static final int COLUMNS = 3;
    private static final int[] FILTER_LABELS = {R.string.apps_filter_all, R.string.apps_filter_limited,
            R.string.apps_filter_blocked, R.string.apps_filter_inputs};

    private List<Apps.Entry> entries;
    private int filter = ALL;
    private String selected;
    private View first;
    private LinearLayout detail;
    private View detailFirst;
    private final Map<String, Tile> tiles = new HashMap<>();

    private static final class Tile {
        View root;
        TextView used;
        TextView chip;
        Ui.Bar bar;
    }

    AppsPane(MainActivity a) {
        super(a);
    }

    @Override
    View firstFocus() {
        return first;
    }

    @Override
    boolean back() {
        View f = a.getCurrentFocus();
        if (f != null && detail != null && MainActivity.isInside(f, detail)) {
            Tile t = tiles.get(selected);
            if (t != null) t.root.requestFocus();
            return true;
        }
        return false;
    }

    @Override
    View build() {
        if (entries == null) entries = Apps.all(a);
        tiles.clear();
        first = null;
        LinearLayout page = Ui.column(a);

        LinearLayout header = Ui.row(a);
        header.addView(Ui.bold(a, a.getString(R.string.nav_apps), 30, Ui.TEXT), Ui.weight(1));
        View firstFilter = null;
        for (int i = 0; i < FILTER_LABELS.length; i++) {
            int index = i;
            boolean on = filter == i;
            TextView chip = Ui.medium(a, a.getString(FILTER_LABELS[i]), 12, on ? 0xFFFFFFFF : Ui.TEXT2);
            chip.setTag("filter" + i);
            chip.setBackground(on ? Ui.focusSolid(a, Ui.ACCENT, 999) : Ui.focusCard(a, Ui.PILL, 999));
            int h = Ui.dp(a, 12), v = Ui.dp(a, 8);
            chip.setPadding(h, v, h, v);
            Ui.focusable(chip, () -> {
                filter = index;
                selected = null;
                a.refresh();
            });
            header.addView(chip, Ui.left(a, Ui.wrap(), i == 0 ? 12 : 6));
            if (firstFilter == null) firstFilter = chip;
        }
        page.addView(header);

        if (!Inputs.ports(a).isEmpty() && !Inputs.canReadLogs(a)) {
            TextView grant = Ui.text(a, a.getString(R.string.inputs_need_grant), 12, Ui.ORANGE);
            page.addView(grant, Ui.top(a, Ui.wrap(), 8));
        }

        List<Apps.Entry> shown = new ArrayList<>();
        Set<String> blacklist = Prefs.loadBlacklist(a);
        for (Apps.Entry e : entries) {
            if (filter == LIMITED && Prefs.appLimitMinutes(a, e.key) == 0) continue;
            if (filter == BLOCKED && !blacklist.contains(e.key)) continue;
            if (filter == INPUTS && !e.input) continue;
            shown.add(e);
        }
        if (selected == null && !shown.isEmpty()) selected = shown.get(0).key;

        LinearLayout body = Ui.row(a);
        body.setGravity(Gravity.NO_GRAVITY);
        body.setBaselineAligned(false);

        ScrollView scroll = new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout grid = Ui.column(a);
        scroll.addView(grid);
        LinearLayout line = null;
        for (int i = 0; i < shown.size(); i++) {
            if (i % COLUMNS == 0) {
                line = Ui.row(a);
                line.setBaselineAligned(false);
                grid.addView(line, Ui.top(a, Ui.fillWidth(), i == 0 ? 0 : 10));
            }
            View tile = tile(shown.get(i));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i % COLUMNS > 0) lp.leftMargin = Ui.dp(a, 10);
            line.addView(tile, lp);
            if (first == null) first = tile;
        }
        if (line != null) {
            for (int k = shown.size() % COLUMNS; k > 0 && k < COLUMNS; k++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, 1, 1f);
                lp.leftMargin = Ui.dp(a, 10);
                line.addView(Ui.space(a), lp);
            }
        }
        if (shown.isEmpty()) {
            grid.addView(Ui.text(a, a.getString(R.string.apps_none), 13, Ui.TEXT3), Ui.top(a, Ui.wrap(), 8));
        }
        body.addView(scroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        detail = Ui.column(a);
        detail.setBackground(Ui.outlined(a, 0xFF131F38, 0xFF22314D, 1, 18));
        int p = Ui.dp(a, 16);
        detail.setPadding(p, p, p, p);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(a, 236), ViewGroup.LayoutParams.MATCH_PARENT);
        dlp.leftMargin = Ui.dp(a, 14);
        body.addView(detail, dlp);
        page.addView(body, Ui.top(a, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f), 14));

        page.addView(Ui.text(a, a.getString(R.string.hint_apps), 12, Ui.TEXT4), Ui.top(a, Ui.wrap(), 10));
        if (first == null) first = firstFilter;
        showDetail();
        return page;
    }

    private View tile(Apps.Entry e) {
        Tile t = new Tile();
        LinearLayout root = Ui.column(a);
        root.setTag("tile:" + e.key);
        root.setBackground(Ui.focusCard(a, Ui.CARD, 14));
        int p = Ui.dp(a, 10);
        root.setPadding(p, p, p, p);

        LinearLayout top = Ui.row(a);
        ImageView icon = new ImageView(a);
        icon.setImageDrawable(e.icon);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        top.addView(icon, new LinearLayout.LayoutParams(Ui.dp(a, 30), Ui.dp(a, 30)));
        LinearLayout names = Ui.column(a);
        names.addView(Ui.oneLine(Ui.medium(a, e.label, 13, Ui.TEXT)));
        names.addView(Ui.oneLine(Ui.text(a, a.getString(e.input ? R.string.apps_kind_input : R.string.apps_kind_app), 10, Ui.TEXT3)),
                Ui.top(a, Ui.wrap(), 3));
        top.addView(names, Ui.left(a, Ui.weight(1), 8));
        root.addView(top);

        t.bar = new Ui.Bar(a);
        root.addView(t.bar, Ui.top(a, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 4)), 12));

        LinearLayout bottom = Ui.row(a);
        t.used = Ui.text(a, "", 11, Ui.TEXT2);
        bottom.addView(t.used, Ui.weight(1));
        t.chip = Ui.medium(a, "", 10, Ui.TEXT2);
        int h = Ui.dp(a, 6), v = Ui.dp(a, 3);
        t.chip.setPadding(h, v, h, v);
        t.chip.setSingleLine(true);
        bottom.addView(t.chip, Ui.left(a, Ui.wrap(), 4));
        root.addView(bottom, Ui.top(a, Ui.fillWidth(), 8));

        t.root = root;
        tiles.put(e.key, t);
        bind(e.key);

        Ui.focusable(root, () -> {
            if (detailFirst != null) detailFirst.requestFocus();
        });
        root.setOnFocusChangeListener((x, has) -> {
            if (has && !e.key.equals(selected)) {
                selected = e.key;
                showDetail();
            }
        });
        return root;
    }

    /** Today's state of one key, as the tile and the detail both show it. */
    private static final class State {
        int used;
        int limit;
        boolean blocked;
        long unlockedUntil;
    }

    private State state(String key) {
        State st = new State();
        long now = System.currentTimeMillis();
        st.used = Prefs.appUsedSecondsToday(a, key);
        st.limit = Prefs.appLimitMinutes(a, key);
        st.blocked = Prefs.loadBlacklist(a).contains(key);
        st.unlockedUntil = Math.max(Prefs.appOverrideUntil(a, key), Prefs.appLimitOverrideUntil(a, key));
        if (st.unlockedUntil <= now) st.unlockedUntil = 0L;
        return st;
    }

    private void bind(String key) {
        Tile t = tiles.get(key);
        if (t == null) return;
        State st = state(key);
        t.used.setText(Ui.minutes(a, st.used));
        String chip;
        int fg, bg, bar;
        float f = st.limit > 0 ? st.used / (float) (st.limit * 60) : 0f;
        int left = st.limit * 60 - st.used;
        if (st.blocked && st.unlockedUntil == 0L) {
            chip = a.getString(R.string.apps_chip_blocked);
            fg = Ui.RED;
            bg = Ui.RED_BG;
            bar = Ui.RED;
        } else if (st.limit > 0 && left <= 0 && st.unlockedUntil == 0L) {
            chip = a.getString(R.string.apps_chip_done);
            fg = Ui.RED;
            bg = Ui.RED_BG;
            bar = Ui.RED;
        } else if (st.limit > 0 && left <= Math.max(5 * 60, st.limit * 12)) {
            chip = a.getString(R.string.apps_chip_left, Math.max(1, (left + 59) / 60));
            fg = Ui.YELLOW;
            bg = Ui.YELLOW_BG;
            bar = Ui.ORANGE;
        } else if (st.limit > 0) {
            chip = a.getString(R.string.apps_chip_limit, Ui.limit(a, st.limit));
            fg = Ui.ACCENT_SOFT;
            bg = Ui.PILL;
            bar = Ui.ACCENT;
        } else {
            chip = a.getString(R.string.apps_chip_free);
            fg = Ui.GREEN;
            bg = Ui.GREEN_BG;
            bar = Ui.MUTED_BAR;
        }
        t.chip.setText(chip);
        t.chip.setTextColor(fg);
        t.chip.setBackground(Ui.round(bg, 6, a));
        t.bar.set(f, bar);
    }

    private void showDetail() {
        detail.removeAllViews();
        detailFirst = null;
        if (selected == null) return;
        String key = selected;
        boolean input = Inputs.isInputKey(key);

        LinearLayout head = Ui.row(a);
        ImageView icon = new ImageView(a);
        icon.setImageDrawable(Apps.icon(a, key));
        head.addView(icon, new LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 40)));
        LinearLayout names = Ui.column(a);
        TextView name = Ui.bold(a, Apps.label(a, key), 16, Ui.TEXT);
        name.setMaxLines(2);
        names.addView(name);
        names.addView(Ui.text(a, a.getString(input ? R.string.apps_kind_input : R.string.apps_kind_app), 11, Ui.TEXT3), Ui.top(a, Ui.wrap(), 3));
        head.addView(names, Ui.left(a, Ui.weight(1), 10));
        detail.addView(head);

        State st = state(key);
        LinearLayout stat = Ui.column(a);
        stat.setBackground(Ui.round(Ui.SUNK, 12, a));
        int p = Ui.dp(a, 12);
        stat.setPadding(p, Ui.dp(a, 10), p, Ui.dp(a, 12));
        stat.addView(Ui.text(a, a.getString(R.string.apps_today), 11, Ui.TEXT3));
        TextView usedText = Ui.bold(a, st.limit > 0
                ? a.getString(R.string.apps_used_of, Ui.minutes(a, st.used), Ui.limit(a, st.limit))
                : Ui.minutes(a, st.used), 18, Ui.TEXT);
        stat.addView(usedText, Ui.top(a, Ui.wrap(), 4));
        Ui.Bar bar = new Ui.Bar(a);
        float f = st.limit > 0 ? st.used / (float) (st.limit * 60) : 0f;
        bar.set(f, f >= 0.8f ? Ui.ORANGE : Ui.ACCENT);
        stat.addView(bar, Ui.top(a, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 6)), 8));
        detail.addView(stat, Ui.top(a, Ui.fillWidth(), 14));

        // Its own daily limit: Left/Right, 5 minutes at a time.
        LinearLayout limitRow = settingRow("detailLimit", a.getString(R.string.apps_limit));
        TextView limitValue = Ui.bold(a, limitText(st.limit), 14, Ui.ACCENT_SOFT);
        limitRow.addView(limitValue);
        limitRow.setFocusable(true);
        limitRow.setOnKeyListener((x, code, e) -> {
            if (code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT) return false;
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                int step = code == KeyEvent.KEYCODE_DPAD_LEFT ? -Rules.QUOTA_STEP : Rules.QUOTA_STEP;
                int next = Rules.clamp(Prefs.appLimitMinutes(a, key) + step, 0, Rules.DAY_MINUTES);
                Prefs.setAppLimitMinutes(a, key, next);
                limitValue.setText(limitText(next));
                State now = state(key);
                usedText.setText(now.limit > 0
                        ? a.getString(R.string.apps_used_of, Ui.minutes(a, now.used), Ui.limit(a, now.limit))
                        : Ui.minutes(a, now.used));
                float nf = now.limit > 0 ? now.used / (float) (now.limit * 60) : 0f;
                bar.set(nf, nf >= 0.8f ? Ui.ORANGE : Ui.ACCENT);
                bind(key);
            }
            return true;
        });
        detail.addView(limitRow, Ui.top(a, Ui.fillWidth(), 10));
        detailFirst = limitRow;

        // Always blocked or not.
        LinearLayout blockRow = settingRow("detailBlock", a.getString(R.string.apps_always_block));
        TextView toggle = Ui.medium(a, "", 12, 0);
        int h = Ui.dp(a, 10), v = Ui.dp(a, 4);
        toggle.setPadding(h, v, h, v);
        paintToggle(toggle, st.blocked);
        blockRow.addView(toggle);
        Ui.focusable(blockRow, () -> {
            Set<String> list = Prefs.loadBlacklist(a);
            boolean on = !list.contains(key);
            if (on) list.add(key);
            else list.remove(key);
            Prefs.saveBlacklist(a, list);
            paintToggle(toggle, on);
            bind(key);
        });
        detail.addView(blockRow, Ui.top(a, Ui.fillWidth(), 8));

        TextView note = Ui.text(a, a.getString(R.string.apps_note), 11, Ui.TEXT3);
        note.setLineSpacing(0, 1.15f);
        detail.addView(note, Ui.top(a, Ui.wrap(), 10));
        detail.addView(Ui.space(a), new LinearLayout.LayoutParams(1, 0, 1f));

        // 15 minutes more today, lifting this one's own blocks only.
        TextView grant = Ui.medium(a, st.unlockedUntil > 0
                ? a.getString(R.string.apps_unlocked_until, Ui.clockAt(a, st.unlockedUntil))
                : a.getString(R.string.apps_grant_15), 13, Ui.TEXT);
        grant.setTag("detailGrant");
        grant.setGravity(Gravity.CENTER);
        grant.setBackground(Ui.focusCard(a, Ui.CARD, 12));
        grant.setPadding(Ui.dp(a, 10), Ui.dp(a, 11), Ui.dp(a, 10), Ui.dp(a, 11));
        Ui.focusable(grant, () -> {
            long from = Math.max(System.currentTimeMillis(), state(key).unlockedUntil);
            long until = Math.min(from + 15 * 60_000L, Prefs.endOfTodayMillis());
            Prefs.setAppOverrideUntil(a, key, until);
            Prefs.setAppLimitOverrideUntil(a, key, until);
            grant.setText(a.getString(R.string.apps_unlocked_until, Ui.clockAt(a, until)));
            bind(key);
        });
        detail.addView(grant, Ui.fillWidth());
    }

    private LinearLayout settingRow(String tag, String label) {
        LinearLayout row = Ui.row(a);
        row.setTag(tag);
        row.setBackground(Ui.focusCard(a, Ui.SUNK, 12));
        int h = Ui.dp(a, 12), v = Ui.dp(a, 11);
        row.setPadding(h, v, h, v);
        row.addView(Ui.oneLine(Ui.medium(a, label, 13, Ui.TEXT)), Ui.weight(1));
        return row;
    }

    private void paintToggle(TextView t, boolean on) {
        t.setText(on ? R.string.apps_toggle_on : R.string.apps_toggle_off);
        t.setTextColor(on ? Ui.RED : Ui.TEXT2);
        t.setBackground(Ui.round(on ? Ui.RED_BG : Ui.TRACK, 999, a));
    }

    private String limitText(int minutes) {
        return "◀ " + (minutes == 0 ? a.getString(R.string.apps_limit_off) : Ui.limit(a, minutes)) + " ▶";
    }
}
