package com.simonegiansante.screentime;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * The look shared by every screen: one dark palette, cards that light up in the accent when the remote's
 * focus is on them, and the few drawn pieces (progress bar, ring, week chart). Everything is built in code,
 * like the rest of the app, so no layout files and no libraries.
 */
final class Ui {
    static final int BG = 0xFF0A0F1C;
    static final int RAIL = 0xFF0E1526;
    static final int LINE = 0xFF1B2540;
    static final int CARD = 0xFF111A2E;
    static final int CARD_FOCUS = 0xFF1A2B4F;
    static final int SUNK = 0xFF0D1424;
    static final int TRACK = 0xFF1F2C4A;
    static final int PILL = 0xFF16233F;
    static final int ACCENT = 0xFF3D7EFF;
    static final int ACCENT_SOFT = 0xFF9DB8FF;
    static final int TEXT = 0xFFE8EDF7;
    static final int TEXT2 = 0xFFAEB9D0;
    static final int TEXT3 = 0xFF8E9AB3;
    static final int TEXT4 = 0xFF6F7B95;
    static final int GREEN = 0xFF5EE0A0;
    static final int GREEN_BG = 0xFF11202A;
    static final int YELLOW = 0xFFFFC46B;
    static final int YELLOW_BG = 0xFF2A2416;
    static final int ORANGE = 0xFFFFB547;
    static final int RED = 0xFFFF8A7A;
    static final int RED_BG = 0xFF2E1A1F;
    static final int MUTED_BAR = 0xFF6C7CA0;

    static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);

    private Ui() {
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static TextView text(Context c, CharSequence s, float sp, int color) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        return t;
    }

    static TextView medium(Context c, CharSequence s, float sp, int color) {
        TextView t = text(c, s, sp, color);
        t.setTypeface(MEDIUM);
        return t;
    }

    static TextView bold(Context c, CharSequence s, float sp, int color) {
        TextView t = text(c, s, sp, color);
        t.setTypeface(BOLD);
        return t;
    }

    static TextView oneLine(TextView t) {
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    static GradientDrawable round(int fill, float radiusDp, Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(c, radiusDp));
        return g;
    }

    static GradientDrawable outlined(Context c, int fill, int stroke, float strokeDp, float radiusDp) {
        GradientDrawable g = round(fill, radiusDp, c);
        g.setStroke(dp(c, strokeDp), stroke);
        return g;
    }

    /** A card that is dim at rest and lit in the accent, with a stronger outline, under the remote's focus. */
    static Drawable focusCard(Context c, int rest, float radiusDp) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, outlined(c, CARD_FOCUS, ACCENT, 2, radiusDp));
        s.addState(new int[]{}, outlined(c, rest, LINE, 1, radiusDp));
        return s;
    }

    /** The same for a solid choice (a selected chip or the current section): accent fill, white ring when focused. */
    static Drawable focusSolid(Context c, int fill, float radiusDp) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, outlined(c, fill, 0xFFFFFFFF, 2, radiusDp));
        s.addState(new int[]{}, round(fill, radiusDp, c));
        return s;
    }

    static void focusable(View v, Runnable onClick) {
        v.setFocusable(true);
        v.setClickable(onClick != null);
        if (onClick != null) v.setOnClickListener(x -> onClick.run());
    }

    static TextView pill(Context c, CharSequence s, int fg, int bg) {
        TextView t = medium(c, s, 12, fg);
        t.setBackground(round(bg, 999, c));
        int h = dp(c, 12), v = dp(c, 7);
        t.setPadding(h, v, h, v);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    static ImageView icon(Context c, int res, int tint, float sizeDp) {
        ImageView i = new ImageView(c);
        i.setImageResource(res);
        if (tint != 0) i.setImageTintList(ColorStateList.valueOf(tint));
        i.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return i;
    }

    static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    static LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static LinearLayout.LayoutParams fillWidth() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    static LinearLayout.LayoutParams weight(float w) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, w);
    }

    static LinearLayout.LayoutParams top(Context c, LinearLayout.LayoutParams lp, float dp) {
        lp.topMargin = dp(c, dp);
        return lp;
    }

    static LinearLayout.LayoutParams left(Context c, LinearLayout.LayoutParams lp, float dp) {
        lp.leftMargin = dp(c, dp);
        return lp;
    }

    static View space(Context c) {
        return new View(c);
    }

    /** "1 h 12 min", "42 min", "< 1 min": rounded down to the minute, as a home screen reads. */
    static String minutes(Context c, int seconds) {
        int h = seconds / 3600, m = (seconds % 3600) / 60;
        if (h > 0) return c.getString(R.string.fmt_hours_minutes, h, m);
        if (m > 0) return c.getString(R.string.fmt_minutes, m);
        return seconds > 0 ? c.getString(R.string.fmt_under_minute) : c.getString(R.string.fmt_minutes, 0);
    }

    /** "2 h", "1 h 30 min", "45 min": a limit in whole minutes. */
    /** "Try again in 40 s" under a minute, in whole minutes above. */
    static String pinWait(Context c, int seconds) {
        return seconds < 60 ? c.getString(R.string.pin_wait, seconds)
                : c.getString(R.string.pin_wait_minutes, (seconds + 59) / 60);
    }

    static String limit(Context c, int minutes) {
        return minutes % 60 == 0 && minutes >= 60 ? c.getString(R.string.fmt_hours, minutes / 60) : minutes(c, minutes * 60);
    }

    /** "22:45" for an epoch time, in the TV's own 12/24 h setting. */
    static String clockAt(Context c, long millis) {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.setTimeInMillis(millis);
        return Rules.clock(cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE),
                android.text.format.DateFormat.is24HourFormat(c));
    }

    /** A thin rounded progress bar: fraction 0..1 of the track filled in one colour. */
    static final class Bar extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private float fraction;
        private int color = ACCENT;

        Bar(Context c) {
            super(c);
        }

        void set(float fraction, int color) {
            this.fraction = Math.max(0f, Math.min(1f, fraction));
            this.color = color;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float h = getHeight(), w = getWidth();
            paint.setColor(TRACK);
            r.set(0, 0, w, h);
            canvas.drawRoundRect(r, h / 2, h / 2, paint);
            if (fraction <= 0f) return;
            paint.setColor(color);
            r.set(0, 0, Math.max(h, w * fraction), h);
            canvas.drawRoundRect(r, h / 2, h / 2, paint);
        }
    }

    /** The day's time as a ring: the arc is the share of the limit used, the middle says how much. */
    static final class Ring extends View {
        private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint big = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint small = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private float fraction;
        private int color = ACCENT;
        private String line1 = "", line2 = "";

        Ring(Context c) {
            super(c);
            arc.setStyle(Paint.Style.STROKE);
            arc.setStrokeCap(Paint.Cap.ROUND);
            big.setColor(0xFFFFFFFF);
            big.setTypeface(BOLD);
            big.setTextAlign(Paint.Align.CENTER);
            small.setColor(TEXT3);
            small.setTextAlign(Paint.Align.CENTER);
        }

        void set(float fraction, int color, String line1, String line2) {
            this.fraction = Math.max(0f, Math.min(1f, fraction));
            this.color = color;
            this.line1 = line1;
            this.line2 = line2;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float size = Math.min(getWidth(), getHeight());
            float stroke = size * 0.095f;
            arc.setStrokeWidth(stroke);
            float inset = stroke / 2f;
            r.set(inset, inset, size - inset, size - inset);
            arc.setColor(TRACK);
            canvas.drawArc(r, 0, 360, false, arc);
            if (fraction > 0f) {
                arc.setColor(color);
                canvas.drawArc(r, -90, 360 * fraction, false, arc);
            }
            big.setTextSize(size * 0.19f);
            small.setTextSize(size * 0.085f);
            float cx = size / 2f, cy = size / 2f;
            canvas.drawText(line1, cx, cy + big.getTextSize() * 0.2f, big);
            canvas.drawText(line2, cx, cy + big.getTextSize() * 0.2f + small.getTextSize() * 1.6f, small);
        }
    }

    /**
     * The week at a glance: one track per day (Monday first) from 00 to 24, the allowed windows filled in,
     * one of them outlined (the one being looked at), and a line at the current time on today's track.
     */
    static final class Week extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();
        private final String[] days;
        private final String[] hours = {"00", "06", "12", "18", "24"};
        private List<Rules.Window> windows;
        private Rules.Window highlight;
        private int today = -1;
        private int nowMinutes = -1;

        Week(Context c, String[] dayNames) {
            super(c);
            days = dayNames;
            ring.setStyle(Paint.Style.STROKE);
            ring.setColor(0xFFFFFFFF);
            ring.setStrokeWidth(dp(c, 2));
            label.setTypeface(MEDIUM);
        }

        void set(List<Rules.Window> windows, Rules.Window highlight, int today, int nowMinutes) {
            this.windows = windows;
            this.highlight = highlight;
            this.today = today;
            this.nowMinutes = nowMinutes;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (windows == null) return;
            Context c = getContext();
            float labelW = dp(c, 40), headerH = dp(c, 18), gap = dp(c, 7);
            float w = getWidth(), trackW = w - labelW;
            float rowH = (getHeight() - headerH - gap * 6) / 7f;
            label.setTextSize(dp(c, 10));
            label.setColor(TEXT4);
            for (int i = 0; i < hours.length; i++) {
                float x = labelW + trackW * i / 4f;
                label.setTextAlign(i == 0 ? Paint.Align.LEFT : i == 4 ? Paint.Align.RIGHT : Paint.Align.CENTER);
                canvas.drawText(hours[i], x, dp(c, 10), label);
            }
            label.setTextAlign(Paint.Align.LEFT);
            label.setTextSize(dp(c, 12));
            for (int d = 0; d < 7; d++) {
                float top = headerH + d * (rowH + gap);
                label.setColor(d == today ? YELLOW : TEXT2);
                canvas.drawText(days[d], 0, top + rowH / 2f + dp(c, 4), label);
                fill.setColor(SUNK);
                r.set(labelW, top, w, top + rowH);
                canvas.drawRoundRect(r, dp(c, 7), dp(c, 7), fill);
                for (Rules.Window win : windows) {
                    if (!win.on(d)) continue;
                    boolean lit = win == highlight;
                    fill.setColor(lit ? 0xFF6E9CFF : ACCENT);
                    float pad = dp(c, 4);
                    if (win.start == win.end) drawSpan(canvas, 0, Rules.DAY_MINUTES, top + pad, top + rowH - pad, labelW, trackW, lit);
                    else if (win.start < win.end) drawSpan(canvas, win.start, win.end, top + pad, top + rowH - pad, labelW, trackW, lit);
                    else {
                        drawSpan(canvas, win.start, Rules.DAY_MINUTES, top + pad, top + rowH - pad, labelW, trackW, lit);
                        drawSpan(canvas, 0, win.end, top + pad, top + rowH - pad, labelW, trackW, lit);
                    }
                }
                if (d == today && nowMinutes >= 0) {
                    fill.setColor(YELLOW);
                    float x = labelW + trackW * nowMinutes / (float) Rules.DAY_MINUTES;
                    r.set(x - dp(c, 1), top - dp(c, 3), x + dp(c, 1), top + rowH + dp(c, 3));
                    canvas.drawRect(r, fill);
                }
            }
        }

        private void drawSpan(Canvas canvas, int from, int to, float top, float bottom, float x0, float trackW, boolean lit) {
            Context c = getContext();
            float a = x0 + trackW * from / (float) Rules.DAY_MINUTES;
            float b = x0 + trackW * to / (float) Rules.DAY_MINUTES;
            r.set(a + dp(c, 1), top, Math.max(a + dp(c, 4), b - dp(c, 1)), bottom);
            canvas.drawRoundRect(r, dp(c, 5), dp(c, 5), fill);
            if (lit) canvas.drawRoundRect(r, dp(c, 5), dp(c, 5), ring);
        }
    }
}
