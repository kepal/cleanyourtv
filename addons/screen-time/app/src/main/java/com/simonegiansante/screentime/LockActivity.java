package com.simonegiansante.screentime;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Full screen, shown over a blocked app. Always explains why and always offers the PIN; only after a correct
 * PIN does it ask for how long (15 or 30 minutes, 1 hour, or the longest: the end of the next window for
 * the schedule, midnight for the rest). Each block - pause everything, schedule, overall quota, blacklist,
 * this app's own limit - is lifted on its own: when two apply at once, the screen shows the first, and
 * after its PIN asks again for the next.
 */
public class LockActivity extends Activity {
    static final String EXTRA_PACKAGE = "package";
    static final String EXTRA_APP_BLOCKED = "app_blocked";
    static final String EXTRA_SCHEDULE_BLOCKED = "schedule_blocked";
    static final String EXTRA_QUOTA_BLOCKED = "quota_blocked";
    static final String EXTRA_APP_LIMIT_BLOCKED = "app_limit_blocked";
    static final String EXTRA_LOCK_ALL = "lock_all";
    static final String EXTRA_SETTINGS = "settings";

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

    private boolean appBlocked, scheduleBlocked, quotaBlocked, appLimitBlocked, lockAll, settings;
    private String blockedPackage;
    private TextView error;
    private PinPad pad;
    /** True while the "for how long" choice is up: Back returns to the PIN rather than leaving. */
    private boolean choosing;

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
                || d.appLimitBlocked != appLimitBlocked || d.lockAllBlocked != lockAll || d.settingsBlocked != settings) {
            take(d);
            showLock();
        }
    }

    private void readExtras(Intent intent) {
        blockedPackage = intent.getStringExtra(EXTRA_PACKAGE);
        appBlocked = intent.getBooleanExtra(EXTRA_APP_BLOCKED, false);
        scheduleBlocked = intent.getBooleanExtra(EXTRA_SCHEDULE_BLOCKED, false);
        quotaBlocked = intent.getBooleanExtra(EXTRA_QUOTA_BLOCKED, false);
        appLimitBlocked = intent.getBooleanExtra(EXTRA_APP_LIMIT_BLOCKED, false);
        lockAll = intent.getBooleanExtra(EXTRA_LOCK_ALL, false);
        settings = intent.getBooleanExtra(EXTRA_SETTINGS, false);
    }

    private void take(Rules.Decision d) {
        appBlocked = d.appBlocked;
        scheduleBlocked = d.scheduleBlocked;
        quotaBlocked = d.quotaBlocked;
        appLimitBlocked = d.appLimitBlocked;
        lockAll = d.lockAllBlocked;
        settings = d.settingsBlocked;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (pad != null && pad.handleKeyEvent(event)) return true;
        return super.dispatchKeyEvent(event);
    }

    // Each block has its own PIN unlock, one at a time, in this order.
    private static final int SETTINGS = 5, LOCK_ALL = 0, SCHEDULE = 1, QUOTA = 2, BLACKLIST = 3, APP_LIMIT = 4, NONE = -1;

    private List<Integer> blocks() {
        List<Integer> out = new ArrayList<>();
        if (settings) out.add(SETTINGS);
        if (lockAll) out.add(LOCK_ALL);
        if (scheduleBlocked) out.add(SCHEDULE);
        if (quotaBlocked) out.add(QUOTA);
        if (appBlocked) out.add(BLACKLIST);
        if (appLimitBlocked) out.add(APP_LIMIT);
        return out;
    }

    private int current() {
        List<Integer> b = blocks();
        return b.isEmpty() ? NONE : b.get(0);
    }

    private String appName() {
        return Apps.label(this, blockedPackage);
    }

    private String blockName(int block) {
        switch (block) {
            case SETTINGS: return getString(R.string.lock_name_settings);
            case LOCK_ALL: return getString(R.string.lock_name_lock_all);
            case SCHEDULE: return getString(R.string.lock_name_schedule);
            case QUOTA: return getString(R.string.lock_name_quota);
            case BLACKLIST: return getString(R.string.lock_name_blacklist);
            default: return getString(R.string.lock_name_app_limit);
        }
    }

    private void showLock() {
        pad = null;
        choosing = false;
        int block = current();
        LinearLayout page = Ui.row(this);
        page.setBackgroundColor(Ui.BG);
        page.setBaselineAligned(false);
        int side = Ui.dp(this, 56);
        page.setPadding(side, Ui.dp(this, 32), side, Ui.dp(this, 32));

        // Left: why.
        LinearLayout text = Ui.column(this);
        int chipFg, chipBg;
        String chip;
        switch (block) {
            case SETTINGS: chip = getString(R.string.lock_chip_settings); chipFg = Ui.ACCENT_SOFT; chipBg = Ui.PILL; break;
            case LOCK_ALL: chip = getString(R.string.lock_chip_lock_all); chipFg = Ui.RED; chipBg = Ui.RED_BG; break;
            case SCHEDULE: chip = getString(R.string.lock_chip_schedule); chipFg = Ui.ACCENT_SOFT; chipBg = Ui.PILL; break;
            case QUOTA: chip = getString(R.string.lock_chip_quota); chipFg = Ui.YELLOW; chipBg = Ui.YELLOW_BG; break;
            case BLACKLIST: chip = getString(R.string.lock_chip_blacklist); chipFg = Ui.RED; chipBg = Ui.RED_BG; break;
            default: chip = getString(R.string.lock_chip_app_limit); chipFg = Ui.YELLOW; chipBg = Ui.YELLOW_BG;
        }
        text.addView(Ui.pill(this, chip, chipFg, chipBg), Ui.wrap());

        LinearLayout titleRow = Ui.row(this);
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(Apps.icon(this, blockedPackage));
        titleRow.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 56)));
        TextView title = Ui.bold(this, titleFor(block), 30, Ui.TEXT);
        title.setMaxLines(2);
        title.setLineSpacing(0, 1.05f);
        titleRow.addView(title, Ui.left(this, Ui.weight(1), 16));
        text.addView(titleRow, Ui.top(this, Ui.fillWidth(), 16));

        TextView detail = Ui.text(this, detailFor(block), 15, Ui.TEXT2);
        detail.setLineSpacing(0, 1.2f);
        text.addView(detail, Ui.top(this, Ui.fillWidth(), 14));

        List<Integer> all = blocks();
        if (all.size() > 1) {
            LinearLayout steps = Ui.row(this);
            steps.addView(Ui.pill(this, getString(R.string.lock_step, all.size()), Ui.TEXT, Ui.CARD));
            List<String> next = new ArrayList<>();
            for (int i = 1; i < all.size(); i++) next.add(blockName(all.get(i)));
            steps.addView(Ui.pill(this, getString(R.string.lock_next, String.join(", ", next)), Ui.TEXT3, Ui.CARD), Ui.left(this, Ui.wrap(), 8));
            text.addView(steps, Ui.top(this, Ui.wrap(), 14));
        }

        TextView home = Ui.medium(this, getString(R.string.lock_go_home), 14, Ui.TEXT);
        home.setBackground(Ui.focusCard(this, Ui.PILL, 12));
        home.setPadding(Ui.dp(this, 18), Ui.dp(this, 11), Ui.dp(this, 18), Ui.dp(this, 11));
        Ui.focusable(home, () -> {
            goHome();
            finish();
        });
        text.addView(home, Ui.top(this, Ui.wrap(), 20));

        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textLp.gravity = Gravity.CENTER_VERTICAL;
        page.addView(text, textLp);

        // Right: the PIN.
        LinearLayout card = Ui.column(this);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackground(Ui.outlined(this, Ui.CARD, Ui.LINE, 1, 22));
        int p = Ui.dp(this, 20);
        card.setPadding(p, p, p, Ui.dp(this, 16));
        card.addView(Ui.medium(this, getString(R.string.lock_pin_title), 14, Ui.TEXT2));
        error = Ui.text(this, "", 12, Ui.RED);
        error.setGravity(Gravity.CENTER);
        card.addView(error, Ui.top(this, Ui.wrap(), 6));
        pad = new PinPad(this, this::onPinEntered);
        card.addView(pad, Ui.top(this, Ui.wrap(), 4));
        TextView hint = Ui.text(this, getString(lockAll && block == LOCK_ALL ? R.string.lock_pin_hint_resume : R.string.lock_pin_hint), 12, Ui.TEXT3);
        hint.setGravity(Gravity.CENTER);
        card.addView(hint, Ui.top(this, Ui.fillWidth(), 10));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(Ui.dp(this, 280), ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.leftMargin = Ui.dp(this, 48);
        cardLp.gravity = Gravity.CENTER_VERTICAL;
        page.addView(card, cardLp);

        setContentView(page);
        pad.focusFirstKey();
    }

    private String titleFor(int block) {
        switch (block) {
            case SETTINGS: return getString(R.string.lock_title_settings);
            case LOCK_ALL: return getString(R.string.lock_title_lock_all);
            case SCHEDULE: return getString(R.string.lock_title_schedule);
            case QUOTA: return getString(R.string.lock_title_quota);
            case BLACKLIST: return getString(R.string.lock_title_app_blocked, appName());
            default: return getString(R.string.lock_title_app_limit, appName());
        }
    }

    private String detailFor(int block) {
        Rules.Settings s = Prefs.loadSettings(this);
        switch (block) {
            case SETTINGS:
                return getString(R.string.lock_detail_settings);
            case LOCK_ALL:
                return getString(R.string.lock_detail_lock_all);
            case SCHEDULE: {
                boolean h24 = DateFormat.is24HourFormat(this);
                List<Rules.Window> windows = s.windowsOn(Prefs.scheduleDay(this));
                return getString(R.string.lock_detail_schedule, Rules.describeWindows(windows, h24));
            }
            case QUOTA:
                return getString(R.string.lock_detail_quota, Ui.limit(this, s.quotaOn(Prefs.scheduleDay(this))));
            case BLACKLIST:
                return getString(R.string.lock_detail_app_blocked);
            default: {
                int limit = blockedPackage == null ? 0 : Prefs.appLimitMinutes(this, blockedPackage);
                int used = blockedPackage == null ? 0 : Prefs.appUsedSecondsToday(this, blockedPackage);
                return getString(R.string.lock_detail_app_limit, Ui.minutes(this, used), Ui.limit(this, limit));
            }
        }
    }

    private void onPinEntered(String pin) {
        Prefs.Attempt result = Prefs.tryPin(this, pin);
        if (result != Prefs.Attempt.OK) {
            int wait = Prefs.pinWaitSeconds(this);
            error.setText(wait > 0 ? Ui.pinWait(this, wait) : getString(R.string.lock_wrong_pin));
            pad.reset();
            return;
        }
        if (current() == LOCK_ALL) {
            // "Pause everything" has no length: the PIN simply ends it.
            Prefs.setLockAll(this, false);
            afterUnlock();
            return;
        }
        showDurationPicker();
    }

    private void showDurationPicker() {
        pad = null;
        choosing = true;
        int block = current();
        LinearLayout page = Ui.column(this);
        page.setGravity(Gravity.CENTER);
        page.setBackgroundColor(Ui.BG);
        page.setPadding(Ui.dp(this, 56), Ui.dp(this, 32), Ui.dp(this, 56), Ui.dp(this, 32));

        LinearLayout ok = Ui.row(this);
        ok.setBackground(Ui.round(Ui.GREEN_BG, 999, this));
        ok.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 14), Ui.dp(this, 6));
        ok.addView(Ui.icon(this, R.drawable.ic_check, Ui.GREEN, 16));
        ok.addView(Ui.medium(this, getString(R.string.lock_pin_ok), 13, Ui.GREEN), Ui.left(this, Ui.wrap(), 6));
        page.addView(ok, Ui.wrap());

        String what;
        switch (block) {
            case SETTINGS: what = getString(R.string.lock_duration_title_settings); break;
            case SCHEDULE: what = getString(R.string.lock_duration_title_schedule); break;
            case QUOTA: what = getString(R.string.lock_duration_title_quota); break;
            default: what = getString(R.string.lock_duration_title_app, appName());
        }
        TextView title = Ui.bold(this, what, 30, Ui.TEXT);
        title.setGravity(Gravity.CENTER);
        page.addView(title, Ui.top(this, Ui.wrap(), 16));

        List<Integer> all = blocks();
        String detail = getString(R.string.lock_duration_only, blockName(block));
        if (all.size() > 1) detail += " " + getString(R.string.lock_duration_next, blockName(all.get(1)));
        TextView sub = Ui.text(this, detail, 14, Ui.TEXT2);
        sub.setGravity(Gravity.CENTER);
        page.addView(sub, Ui.top(this, Ui.wrap(), 10));

        LinearLayout choices = Ui.row(this);
        View first = durationButton(choices, "15", getString(R.string.lock_unit_minutes), 0, 15 * 60_000L);
        durationButton(choices, "30", getString(R.string.lock_unit_minutes), 0, 30 * 60_000L);
        durationButton(choices, "1", getString(R.string.lock_unit_hour), 0, 60 * 60_000L);
        durationButton(choices, null, getString(block == SCHEDULE ? R.string.lock_duration_until_next_window
                : R.string.lock_duration_until_midnight), R.drawable.ic_moon, -1);
        page.addView(choices, Ui.top(this, new LinearLayout.LayoutParams(Ui.dp(this, 640), ViewGroup.LayoutParams.WRAP_CONTENT), 24));

        TextView cancel = Ui.medium(this, getString(R.string.lock_duration_cancel), 13, Ui.TEXT2);
        cancel.setBackground(Ui.focusCard(this, Ui.BG, 12));
        cancel.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
        Ui.focusable(cancel, this::showLock);
        page.addView(cancel, Ui.top(this, Ui.wrap(), 18));

        setContentView(page);
        first.requestFocus();
    }

    /** One big choice: a number with its unit under it, or an icon with a label. -1 is "the longest". */
    private View durationButton(LinearLayout row, String number, String unit, int icon, long durationMillis) {
        LinearLayout b = Ui.column(this);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.focusCard(this, Ui.CARD, 18));
        b.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
        if (number != null) b.addView(Ui.bold(this, number, 32, Ui.TEXT));
        else b.addView(Ui.icon(this, icon, Ui.ACCENT_SOFT, 30));
        TextView u = Ui.text(this, unit, 13, Ui.TEXT3);
        u.setGravity(Gravity.CENTER);
        u.setMaxLines(2);
        b.addView(u, Ui.top(this, Ui.wrap(), 6));
        Ui.focusable(b, () -> unlock(durationMillis));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 110), 1f);
        if (row.getChildCount() > 0) lp.leftMargin = Ui.dp(this, 14);
        row.addView(b, lp);
        return b;
    }

    private long untilLongest() {
        if (current() == SCHEDULE) {
            Rules.Settings s = Prefs.loadSettings(this);
            int minutes = Rules.minutesUntilNextWindowEnd(
                    s.windowsOn(Prefs.scheduleDay(this)),
                    s.windowsOn(Prefs.dayTomorrow()),
                    Prefs.nowMinutes());
            if (minutes > 0) return Prefs.millisAtMinutesFromNow(minutes);
        }
        return Prefs.endOfTodayMillis();
    }

    private void unlock(long durationMillis) {
        long until = durationMillis < 0 ? untilLongest() : System.currentTimeMillis() + durationMillis;
        switch (current()) {
            case SETTINGS:
                Prefs.setSettingsOverrideUntil(this, until);
                break;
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
        afterUnlock();
    }

    /** Only that one block is lifted: if another still applies, it asks for the PIN again, here. */
    private void afterUnlock() {
        Rules.Decision d = Prefs.evaluateNow(this, blockedPackage != null ? blockedPackage : "");
        if (d.blocked()) {
            take(d);
            showLock();
            return;
        }
        // The settings page or uninstall dialog is still underneath: just step aside.
        if (!SettingsApps.isProtected(this, blockedPackage)) reopenBlockedApp();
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
            goHome();
        }
    }

    @Override
    public void onBackPressed() {
        if (choosing) {
            showLock();
            return;
        }
        goHome();
        finish();
    }

    private void goHome() {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(home);
    }
}
