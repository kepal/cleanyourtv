package com.simonegiansante.screentime;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Full screen, shown over a blocked app. Always explains why and always offers the PIN: a short unlock
 * (15 minutes or 1 hour) or the longest one (end of the next window for the schedule, midnight for the
 * rest). Each block - schedule, overall quota, blacklist, this app's own limit - is lifted on its own:
 * when two apply at once, the screen shows the first, and after its PIN asks again for the next.
 */
public class LockActivity extends Activity {
    static final String EXTRA_PACKAGE = "package";
    static final String EXTRA_APP_BLOCKED = "app_blocked";
    static final String EXTRA_SCHEDULE_BLOCKED = "schedule_blocked";
    static final String EXTRA_QUOTA_BLOCKED = "quota_blocked";
    static final String EXTRA_APP_LIMIT_BLOCKED = "app_limit_blocked";

    /** True while this screen is actually in front (between onResume and onPause), for GuardService. */
    private static volatile boolean showing = false;

    static boolean isShowing() {
        return showing;
    }

    @Override
    protected void onPause() {
        showing = false;
        super.onPause();
    }

    private boolean appBlocked, scheduleBlocked, quotaBlocked, appLimitBlocked;
    private String blockedPackage;
    private TextView error;
    private PinPad pad;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        readExtras(getIntent());
        showLock();
    }

    /** singleTask delivers a repeat launch here instead of a fresh onCreate; redraw with whatever
        triggered it this time rather than leaving the first screen up unanswered. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        readExtras(intent);
        showLock();
    }

    /** The lock screen can outlive the block that raised it (left up overnight through standby, a window
        opening at 7 while it is still showing): drop it as soon as nothing blocks any more. */
    @Override
    protected void onResume() {
        super.onResume();
        showing = true;
        if (pad == null) return;
        Rules.Decision d = Prefs.evaluateNow(this, blockedPackage != null ? blockedPackage : "");
        if (!d.blocked()) {
            finish();
            return;
        }
        if (d.appBlocked != appBlocked || d.scheduleBlocked != scheduleBlocked || d.quotaBlocked != quotaBlocked
                || d.appLimitBlocked != appLimitBlocked) {
            appBlocked = d.appBlocked;
            scheduleBlocked = d.scheduleBlocked;
            quotaBlocked = d.quotaBlocked;
            appLimitBlocked = d.appLimitBlocked;
            showLock();
        }
    }

    private void readExtras(Intent intent) {
        blockedPackage = intent.getStringExtra(EXTRA_PACKAGE);
        appBlocked = intent.getBooleanExtra(EXTRA_APP_BLOCKED, false);
        scheduleBlocked = intent.getBooleanExtra(EXTRA_SCHEDULE_BLOCKED, false);
        quotaBlocked = intent.getBooleanExtra(EXTRA_QUOTA_BLOCKED, false);
        appLimitBlocked = intent.getBooleanExtra(EXTRA_APP_LIMIT_BLOCKED, false);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (pad != null && pad.handleKeyEvent(event)) return true;
        return super.dispatchKeyEvent(event);
    }

    private void showLock() {
        pad = null;
        float dp = getResources().getDisplayMetrics().density;
        // Two columns, the way a TV screen is shaped: the reason on the left, the PIN pad on the right.
        // Stacked in one column they ran past the bottom of a 1080p screen.
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.HORIZONTAL);
        page.setGravity(Gravity.CENTER);
        page.setBackgroundColor(0xFF0E1420);
        int side = Math.round(48 * dp);
        page.setPadding(side, Math.round(24 * dp), side, Math.round(24 * dp));

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.setGravity(Gravity.CENTER);
        page.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView badge = new ImageView(this);
        badge.setImageResource(R.drawable.ic_foreground);
        int badgeSize = Math.round(64 * dp);
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(badgeSize, badgeSize);
        badgeParams.bottomMargin = Math.round(12 * dp);
        text.addView(badge, badgeParams);

        TextView title = new TextView(this);
        title.setTextSize(26);
        title.setTextColor(0xFFFFFFFF);
        title.setGravity(Gravity.CENTER);
        title.setText(titleFor());
        text.addView(title, matchWidthWrap());

        TextView detail = new TextView(this);
        detail.setTextSize(15);
        detail.setTextColor(0xFF8B949E);
        detail.setGravity(Gravity.CENTER);
        detail.setPadding(Math.round(16 * dp), Math.round(8 * dp), Math.round(16 * dp), Math.round(12 * dp));
        detail.setText(detailFor());
        text.addView(detail, matchWidthWrap());

        error = new TextView(this);
        error.setTextSize(14);
        error.setTextColor(0xFFE05555);
        error.setGravity(Gravity.CENTER);
        error.setPadding(0, 0, 0, Math.round(8 * dp));
        text.addView(error, matchWidthWrap());

        pad = new PinPad(this, this::onPinEntered);
        LinearLayout.LayoutParams padParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        padParams.leftMargin = Math.round(48 * dp);
        page.addView(pad, padParams);
        setContentView(page);
    }

    // Each block has its own PIN unlock, one at a time, in this order.
    private static final int SCHEDULE = 0, QUOTA = 1, BLACKLIST = 2, APP_LIMIT = 3, NONE = -1;

    private int current() {
        if (scheduleBlocked) return SCHEDULE;
        if (quotaBlocked) return QUOTA;
        if (appBlocked) return BLACKLIST;
        if (appLimitBlocked) return APP_LIMIT;
        return NONE;
    }

    private int count() {
        return (scheduleBlocked ? 1 : 0) + (quotaBlocked ? 1 : 0) + (appBlocked ? 1 : 0) + (appLimitBlocked ? 1 : 0);
    }

    private String titleFor() {
        switch (current()) {
            case SCHEDULE: return getString(R.string.lock_title_schedule);
            case QUOTA: return getString(R.string.lock_title_quota);
            case BLACKLIST: return getString(R.string.lock_title_app_blocked);
            default: return getString(R.string.lock_title_app_limit);
        }
    }

    private String detailFor() {
        List<String> lines = new ArrayList<>();
        Rules.Settings s = Prefs.loadSettings(this);
        switch (current()) {
            case SCHEDULE: {
                boolean h24 = DateFormat.is24HourFormat(this);
                List<Rules.Window> windows = Prefs.isWeekendToday() ? s.weekendWindows : s.weekdayWindows;
                lines.add(getString(R.string.lock_detail_schedule, Rules.describeWindows(windows, h24)));
                break;
            }
            case QUOTA:
                lines.add(getString(R.string.lock_detail_quota, s.quotaMinutes));
                break;
            case BLACKLIST:
                lines.add(getString(R.string.lock_detail_app_blocked));
                break;
            default:
                if (blockedPackage != null) {
                    lines.add(getString(R.string.lock_detail_app_limit, Prefs.appLimitMinutes(this, blockedPackage)));
                }
        }
        if (count() > 1) lines.add(getString(R.string.lock_blocks_left, count()));
        lines.add(getString(R.string.lock_enter_pin_hint));
        return String.join("\n", lines);
    }

    private void onPinEntered(String pin) {
        if (Prefs.checkPin(this, pin)) {
            showDurationPicker();
        } else {
            error.setText(R.string.lock_wrong_pin);
            pad.reset();
        }
    }

    private void showDurationPicker() {
        pad = null;
        float dp = getResources().getDisplayMetrics().density;
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER);
        page.setBackgroundColor(0xFF0E1420);

        TextView title = new TextView(this);
        title.setTextSize(22);
        title.setTextColor(0xFFFFFFFF);
        title.setGravity(Gravity.CENTER);
        title.setText(R.string.lock_duration_title);
        page.addView(title, matchWidthWrap());

        page.addView(durationButton(R.string.lock_duration_15min, 15 * 60_000L), buttonParams(dp));
        page.addView(durationButton(R.string.lock_duration_1hour, 60 * 60_000L), buttonParams(dp));
        page.addView(durationButton(scheduleOnly() ? R.string.lock_duration_until_next_window : R.string.lock_duration_until_midnight, -1), buttonParams(dp));

        setContentView(page);
        page.getChildAt(1).requestFocus();
    }

    /** The block being unlocked is the time-of-day schedule: it does not reset at midnight, so the longest
        unlock runs to the end of the next allowed window instead. The others are daily and end at midnight. */
    private boolean scheduleOnly() {
        return current() == SCHEDULE;
    }

    private long untilLongest() {
        if (scheduleOnly()) {
            Rules.Settings s = Prefs.loadSettings(this);
            int minutes = Rules.minutesUntilNextWindowEnd(
                    Prefs.isWeekendToday() ? s.weekendWindows : s.weekdayWindows,
                    Prefs.isWeekendTomorrow() ? s.weekendWindows : s.weekdayWindows,
                    Prefs.nowMinutes());
            if (minutes > 0) return Prefs.millisAtMinutesFromNow(minutes);
        }
        return Prefs.endOfTodayMillis();
    }

    private LinearLayout.LayoutParams buttonParams(float dp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Math.round(12 * dp);
        return lp;
    }

    /** durationMillis -1 means "until the next natural reset", at the end of today. */
    private Button durationButton(int labelRes, long durationMillis) {
        float dp = getResources().getDisplayMetrics().density;
        Button b = new Button(this);
        b.setText(labelRes);
        b.setTextColor(0xFFFFFFFF);
        b.setAllCaps(false);
        b.setBackgroundResource(R.drawable.button_background);
        b.setMinWidth(Math.round(220 * dp));
        b.setPadding(Math.round(20 * dp), Math.round(12 * dp), Math.round(20 * dp), Math.round(12 * dp));
        b.setOnClickListener(v -> unlock(durationMillis));
        return b;
    }

    private void unlock(long durationMillis) {
        long until = durationMillis < 0 ? untilLongest() : System.currentTimeMillis() + durationMillis;
        switch (current()) {
            case SCHEDULE:
                Prefs.setScheduleOverrideUntil(this, until);
                break;
            case QUOTA:
                Prefs.setQuotaOverrideUntil(this, until);
                break;
            case BLACKLIST:
                if (blockedPackage != null) Prefs.setAppOverrideUntil(this, blockedPackage, until);
                break;
            case APP_LIMIT:
                if (blockedPackage != null) Prefs.setAppLimitOverrideUntil(this, blockedPackage, until);
                break;
            default:
        }
        // Only that one block is lifted: if another still applies, it asks for the PIN again, here.
        Rules.Decision d = Prefs.evaluateNow(this, blockedPackage != null ? blockedPackage : "");
        if (d.blocked()) {
            appBlocked = d.appBlocked;
            scheduleBlocked = d.scheduleBlocked;
            quotaBlocked = d.quotaBlocked;
            appLimitBlocked = d.appLimitBlocked;
            showLock();
            return;
        }
        reopenBlockedApp();
        finish();
    }

    /** Goes straight back into whatever was blocked, rather than leaving it to whichever task the
        system happens to bring forward once this one finishes - explicitly to Home when the blocked
        package has no ordinary launch intent to reopen (so this never falls through to whatever the
        system picks instead, which could be this app's own Settings). */
    private void reopenBlockedApp() {
        if (Inputs.isInputKey(blockedPackage)) {
            // An HDMI input: back to it through the TV app, as the launcher's Inputs pill does.
            Intent view = new Intent(Intent.ACTION_VIEW,
                    android.media.tv.TvContract.buildChannelUriForPassthroughInput(Inputs.inputIdOf(blockedPackage)));
            view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(view);
                return;
            } catch (RuntimeException ignored) {
                // No app opens it: fall through to Home.
            }
        }
        Intent launch = blockedPackage != null ? getPackageManager().getLaunchIntentForPackage(blockedPackage) : null;
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
        } else {
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(home);
        }
    }

    @Override
    public void onBackPressed() {
        goHome();
        finish();
    }

    private void goHome() {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(home);
    }

    private LinearLayout.LayoutParams matchWidthWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }
}
