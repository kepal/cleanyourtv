package com.simonegiansante.screentime;

import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The overall daily limit, the PIN, and whether the guard and the input counting can work at all. */
final class SettingsPane extends MainActivity.Pane {
    private View first;

    SettingsPane(MainActivity a) {
        super(a);
    }

    @Override
    View firstFocus() {
        return first;
    }

    @Override
    View build() {
        LinearLayout page = Ui.column(a);
        page.addView(Ui.bold(a, a.getString(R.string.nav_settings), 30, Ui.TEXT));

        Rules.Settings s = Prefs.loadSettings(a);
        LinearLayout weekday = quotaRow("quotaWeekday", a.getString(R.string.row_quota_weekday), s.quotaWeekday, false);
        page.addView(weekday, Ui.top(a, Ui.fillWidth(), 18));
        first = weekday;
        page.addView(quotaRow("quotaWeekend", a.getString(R.string.row_quota_weekend), s.quotaWeekend, true),
                Ui.top(a, Ui.fillWidth(), 8));

        LinearLayout pin = row("pin", a.getString(R.string.row_change_pin), a.getString(R.string.row_change_pin_detail),
                "›", Ui.TEXT2, null);
        Ui.focusable(pin, a::changePin);
        page.addView(pin, Ui.top(a, Ui.fillWidth(), 8));

        boolean guard = a.isGuardServiceEnabled();
        LinearLayout guardRow = row("guard", a.getString(R.string.row_guard),
                a.getString(guard ? R.string.row_guard_on_detail : R.string.guard_disabled_warning),
                a.getString(guard ? R.string.state_on : R.string.state_off), guard ? Ui.GREEN : Ui.RED, null);
        guardRow.setFocusable(true);
        page.addView(guardRow, Ui.top(a, Ui.fillWidth(), 8));

        boolean logs = Inputs.canReadLogs(a);
        LinearLayout inputs = row("inputs", a.getString(R.string.row_inputs),
                a.getString(logs ? R.string.row_inputs_on_detail : R.string.inputs_need_grant),
                a.getString(logs ? R.string.state_on : R.string.state_off), logs ? Ui.GREEN : Ui.ORANGE, null);
        inputs.setFocusable(true);
        page.addView(inputs, Ui.top(a, Ui.fillWidth(), 8));

        String version;
        try {
            version = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            version = "?";
        }
        page.addView(Ui.text(a, a.getString(R.string.settings_version, version), 12, Ui.TEXT4), Ui.top(a, Ui.wrap(), 14));

        page.addView(Ui.space(a), new LinearLayout.LayoutParams(1, 0, 1f));
        page.addView(Ui.text(a, a.getString(R.string.hint_settings), 12, Ui.TEXT4));
        return page;
    }

    /** The overall daily limit of weekdays or of the weekend: Left/Right, 5 minutes at a time. */
    private LinearLayout quotaRow(String tag, String label, int minutes, boolean weekend) {
        TextView[] value = new TextView[1];
        LinearLayout row = row(tag, label, a.getString(R.string.row_quota_detail), quotaText(minutes), Ui.ACCENT_SOFT, value);
        row.setFocusable(true);
        row.setOnKeyListener((x, code, e) -> {
            if (code != KeyEvent.KEYCODE_DPAD_LEFT && code != KeyEvent.KEYCODE_DPAD_RIGHT) return false;
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                Rules.Settings now = Prefs.loadSettings(a);
                int step = code == KeyEvent.KEYCODE_DPAD_LEFT ? -Rules.QUOTA_STEP : Rules.QUOTA_STEP;
                if (weekend) now.quotaWeekend += step;
                else now.quotaWeekday += step;
                Prefs.saveSettings(a, now);
                value[0].setText(quotaText(weekend ? now.quotaWeekend : now.quotaWeekday));
            }
            return true;
        });
        return row;
    }

    private String quotaText(int minutes) {
        return "◀ " + (minutes == 0 ? a.getString(R.string.quota_unlimited) : Ui.limit(a, minutes)) + " ▶";
    }

    private LinearLayout row(String tag, String label, String detail, String value, int valueColor, TextView[] valueOut) {
        LinearLayout row = Ui.row(a);
        row.setTag(tag);
        row.setBackground(Ui.focusCard(a, Ui.CARD, 14));
        int h = Ui.dp(a, 16), v = Ui.dp(a, 12);
        row.setPadding(h, v, h, v);
        LinearLayout texts = Ui.column(a);
        texts.addView(Ui.medium(a, label, 15, Ui.TEXT));
        TextView d = Ui.text(a, detail, 12, Ui.TEXT3);
        d.setLineSpacing(0, 1.1f);
        texts.addView(d, Ui.top(a, Ui.wrap(), 4));
        row.addView(texts, Ui.weight(1));
        TextView val = Ui.bold(a, value, 15, valueColor);
        row.addView(val, Ui.left(a, Ui.wrap(), 16));
        if (valueOut != null) valueOut[0] = val;
        return row;
    }
}
