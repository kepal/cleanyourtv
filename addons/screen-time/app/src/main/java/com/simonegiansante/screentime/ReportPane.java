package com.simonegiansante.screentime;

import android.text.format.DateFormat;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Today's time per app and input, as the guard counted it, with each one's own limit. At the foot, the last
 * window event and the last count the service made, so a limit that never fires can be told from a service
 * that never ran or one that saw a different package name than the one the limit was set on.
 */
final class ReportPane extends MainActivity.Pane {
    private View first;

    ReportPane(MainActivity a) {
        super(a);
    }

    @Override
    View firstFocus() {
        return first;
    }

    @Override
    View build() {
        first = null;
        LinearLayout page = Ui.column(a);
        Map<String, Integer> usage = Prefs.appUsageToday(a);
        Map<String, Integer> limits = Prefs.appLimits(a);

        LinearLayout header = Ui.row(a);
        header.addView(Ui.bold(a, a.getString(R.string.report_title), 30, Ui.TEXT), Ui.weight(1));
        header.addView(Ui.pill(a, a.getString(R.string.report_total, Ui.minutes(a, Prefs.usedSecondsToday(a))), Ui.ACCENT_SOFT, Ui.PILL));
        page.addView(header);

        ScrollView scroll = new ScrollView(a);
        LinearLayout list = Ui.column(a);
        scroll.addView(list);
        page.addView(scroll, Ui.top(a, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f), 16));

        Set<String> keys = new HashSet<>(usage.keySet());
        keys.addAll(limits.keySet());
        List<String> ordered = new ArrayList<>(keys);
        Collections.sort(ordered, (x, y) -> {
            int byUsed = Integer.compare(used(usage, y), used(usage, x));
            return byUsed != 0 ? byUsed : x.compareTo(y);
        });
        int max = ordered.isEmpty() ? 1 : Math.max(1, used(usage, ordered.get(0)));
        if (ordered.isEmpty()) list.addView(Ui.text(a, a.getString(R.string.usage_none), 14, Ui.TEXT2));
        for (int i = 0; i < ordered.size(); i++) {
            String key = ordered.get(i);
            int used = used(usage, key);
            Integer limit = limits.get(key);

            LinearLayout row = Ui.row(a);
            row.setTag("report:" + key);
            row.setBackground(Ui.focusCard(a, Ui.CARD, 14));
            int h = Ui.dp(a, 14), v = Ui.dp(a, 10);
            row.setPadding(h, v, h, v);
            row.setFocusable(true);

            ImageView icon = new ImageView(a);
            icon.setImageDrawable(Apps.icon(a, key));
            row.addView(icon, new LinearLayout.LayoutParams(Ui.dp(a, 32), Ui.dp(a, 32)));

            LinearLayout names = Ui.column(a);
            names.addView(Ui.oneLine(Ui.medium(a, Apps.label(a, key), 14, Ui.TEXT)));
            names.addView(Ui.oneLine(Ui.text(a, key, 10, Ui.TEXT4)), Ui.top(a, Ui.wrap(), 3));
            row.addView(names, Ui.left(a, new LinearLayout.LayoutParams(Ui.dp(a, 190), ViewGroup.LayoutParams.WRAP_CONTENT), 12));

            Ui.Bar bar = new Ui.Bar(a);
            float f = limit != null ? used / (float) (limit * 60) : used / (float) max;
            bar.set(f, limit != null ? (f >= 1f ? Ui.RED : f >= 0.8f ? Ui.ORANGE : Ui.ACCENT) : Ui.MUTED_BAR);
            row.addView(bar, Ui.left(a, new LinearLayout.LayoutParams(0, Ui.dp(a, 6), 1f), 12));

            TextView time = Ui.medium(a, Ui.minutes(a, used), 14, Ui.TEXT);
            time.setGravity(android.view.Gravity.END);
            row.addView(time, Ui.left(a, new LinearLayout.LayoutParams(Ui.dp(a, 92), ViewGroup.LayoutParams.WRAP_CONTENT), 12));
            TextView lim = Ui.text(a, limit == null ? a.getString(R.string.app_limit_none)
                    : a.getString(R.string.report_limit, Ui.limit(a, limit)), 12, Ui.TEXT3);
            lim.setGravity(android.view.Gravity.END);
            row.addView(lim, Ui.left(a, new LinearLayout.LayoutParams(Ui.dp(a, 96), ViewGroup.LayoutParams.WRAP_CONTENT), 8));

            list.addView(row, Ui.top(a, Ui.fillWidth(), i == 0 ? 0 : 8));
            if (first == null) first = row;
        }

        TextView seen = Ui.text(a, seenText(), 11, Ui.TEXT4);
        page.addView(seen, Ui.top(a, Ui.wrap(), 10));
        return page;
    }

    private static int used(Map<String, Integer> usage, String key) {
        Integer v = usage.get(key);
        return v == null ? 0 : v;
    }

    private String seenText() {
        android.content.SharedPreferences p = Prefs.of(a);
        return a.getString(R.string.usage_seen,
                orDash(p.getString("last_event_pkg", null)), clock(p.getLong("last_event_at", 0L)),
                orDash(p.getString("last_tick_pkg", null)), clock(p.getLong("last_tick_at", 0L)));
    }

    private static String orDash(String s) {
        return s == null ? "-" : s;
    }

    private String clock(long millis) {
        if (millis == 0L) return "-";
        return DateFormat.format("HH:mm:ss", new Date(millis)).toString();
    }
}
