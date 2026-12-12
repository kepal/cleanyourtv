package com.simonegiansante.screentime;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.os.Handler;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.hardware.display.DisplayManager;
import android.view.Display;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Watches which app is in front and enforces the schedule, the daily quota and the blacklist. A blocked
 * app is sent back to Home the moment it appears; the schedule and the quota are also re-checked every
 * TICK_SECONDS while an ordinary (non-exempt) app sits in front, so a window that was open before the
 * schedule ended or the quota ran out is caught too, not only a newly opened one.
 */
public class GuardService extends AccessibilityService {
    private static final int TICK_SECONDS = 20;
    private static final int WARN_MINUTES = 5;
    /** Never evaluated: this app itself, and every Home app (added when the service starts). */
    static final Set<String> ALWAYS_ALLOWED = new HashSet<>();

    static {
        ALWAYS_ALLOWED.add("com.gathin.tvhome");
        ALWAYS_ALLOWED.add("com.android.systemui");
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    /** What usage and limits are counted against: the package in front, or "input:<port>" for the TV app on an HDMI input. */
    private String foregroundPackage = "";
    /** The package really in front, as the last window event said. */
    private String rawForeground = "";
    /** The input the TV app last logged, and each input id's key (null for the tuner). */
    private String currentInputId = null;
    private final java.util.Map<String, String> inputKeys = new java.util.HashMap<>();
    private Inputs.LogWatcher inputWatcher;
    private final Runnable tick = this::onTick;
    private boolean tickPending = false;
    /** Clock time (elapsedRealtime) up to which usage is already counted; 0 while no counted app is in front. */
    private long accountedAt = 0L;
    private static final int MAX_GAP_SECONDS = 120;
    /** Set the moment the lock screen is launched, cleared once an allowed app is in front again:
        a blocked app that keeps trying to reclaim focus must not relaunch the lock screen on top
        of itself over and over. */
    private boolean locked = false;
    /** When the lock screen was last launched (elapsedRealtime), and a second look shortly after: if the
        blocked app covered it again without a new window event, the look launches it once more. */
    private long lastLockLaunch = 0L;
    private final Runnable recheck = () -> {
        if (!foregroundPackage.isEmpty() && !ALWAYS_ALLOWED.contains(foregroundPackage)) check(foregroundPackage);
    };
    /** Warnings already shown, so each one appears once rather than on every tick. */
    private final Set<String> warned = new HashSet<>();
    private Banner banner;

    private PowerManager.WakeLock awake;
    /** An app installed, updated or removed: which apps are settings, and which are real apps, may change. */
    private final BroadcastReceiver packages = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            SettingsApps.forget();
            realApps.clear();
        }
    };

    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                // The TV went to standby: that time is not spent in the app.
                account();
                accountedAt = 0L;
                main.removeCallbacks(tick);
                tickPending = false;
                holdAwake(false);
            } else if (Intent.ACTION_SCREEN_ON.equals(intent.getAction())
                    && counted(foregroundPackage) && !locked) {
                accountedAt = SystemClock.elapsedRealtime();
                holdAwake(true);
                if (!tickPending) {
                    main.postDelayed(tick, TICK_SECONDS * 1000L);
                    tickPending = true;
                }
            }
        }
    };

    @Override
    protected void onServiceConnected() {
        ALWAYS_ALLOWED.add(getPackageName());
        // Whatever Home this TV has (the maker's own launcher, Google TV's, CleanYourTV's) is never blocked:
        // a blocked Home would leave nowhere to go back to.
        ALWAYS_ALLOWED.addAll(SettingsApps.homePackages(this));
        banner = new Banner(this);
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        awake = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "screentime:guard");
        awake.setReferenceCounted(false);
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(screen, f);
        IntentFilter pf = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REPLACED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addDataScheme("package");
        registerReceiver(packages, pf);
        if (Inputs.canReadLogs(this)) {
            inputWatcher = new Inputs.LogWatcher(id -> main.post(() -> onTvInput(id)));
            inputWatcher.start();
        }
    }

    /** While a counted app is in front the CPU is kept awake, so the tick keeps firing even when the
        picture is static (an app's home screen): a timer on a sleeping CPU stops and time goes uncounted.
        The timeout makes sure it can never be left held. */
    private void holdAwake(boolean on) {
        if (awake == null) return;
        try {
            if (on) awake.acquire(2 * 60 * 1000L);
            else if (awake.isHeld()) awake.release();
        } catch (RuntimeException ignored) {
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence pkg = event.getPackageName();
        if (pkg == null) return;
        // Volume bar, panels and notifications draw over the app without replacing it, and raise no
        // event when they go away: letting one stand in as "the app in front" would stop the timer.
        if ("com.android.systemui".contentEquals(pkg)) return;
        // Our own warning banner is a window of this app too, but not a screen the person went to:
        // taking it for one would stop the counting for the app underneath. Only this app's own
        // activities (the settings, the lock screen) count as being in front.
        if (getPackageName().contentEquals(pkg)) {
            CharSequence cls = event.getClassName();
            if (cls == null || !cls.toString().startsWith(getPackageName())) return;
        }
        // A system service (the Sony one, an input method, a Play Services dialog) opens windows of its
        // own while an app plays. It is not an app the person opened, and counting it as "the app in
        // front" took the time away from the real one. Only packages with a launcher entry count.
        if (!isRealApp(pkg.toString())) return;
        rawForeground = pkg.toString();
        switchTo(effective(rawForeground));
    }

    /** The TV app counts as the external input it is showing (an HDMI port), when the log says one. */
    private String effective(String raw) {
        if (!Inputs.TV_APP.equals(raw) || currentInputId == null) return raw;
        String key = inputKeys.get(currentInputId);
        if (key == null && !inputKeys.containsKey(currentInputId)) {
            key = Inputs.keyFor(this, currentInputId);
            inputKeys.put(currentInputId, key);
        }
        return key != null ? key : raw;
    }

    /** The TV app changed input with no window event: move the counting to the new input. */
    private void onTvInput(String inputId) {
        if (inputId.equals(currentInputId)) return;
        currentInputId = inputId;
        if (Inputs.TV_APP.equals(rawForeground)) switchTo(effective(rawForeground));
    }

    private void switchTo(String now) {
        // The time up to this moment belongs to the app that was in front until now.
        account();
        String previous = foregroundPackage;
        foregroundPackage = now;
        if (!previous.equals(foregroundPackage)) Prefs.setLastEvent(this, foregroundPackage);
        if (!counted(foregroundPackage)) {
            accountedAt = 0L;
            main.removeCallbacks(tick);
            tickPending = false;
            holdAwake(false);
            check(foregroundPackage);
            return;
        }
        if (standby()) {
            accountedAt = 0L;
            holdAwake(false);
            check(foregroundPackage);
            return;
        }
        if (accountedAt == 0L) accountedAt = SystemClock.elapsedRealtime();
        holdAwake(true);
        check(foregroundPackage);
        // The tick runs by itself and is never restarted by an event: an app that keeps raising window
        // events (or swapping between its own packages) would otherwise keep it from ever firing.
        if (!tickPending && !locked) {
            main.postDelayed(tick, TICK_SECONDS * 1000L);
            tickPending = true;
        }
    }

    /** Adds the real time elapsed since the last accounting to today's totals and to the app in front.
        Measured on the clock, not counted in ticks, so how often the tick fires does not change it. */
    private void account() {
        long now = SystemClock.elapsedRealtime();
        if (accountedAt == 0L || !counted(foregroundPackage)) {
            return;
        }
        long seconds = (now - accountedAt) / 1000L;
        if (seconds <= 0) return;
        accountedAt += seconds * 1000L;
        // A long gap means the TV slept: that was not time spent in the app.
        int counted = (int) Math.min(seconds, MAX_GAP_SECONDS);
        Prefs.addUsedSeconds(this, counted);
        Prefs.addAppUsedSeconds(this, foregroundPackage, counted);
    }

    /** Whether time in this package counts: not this app, not the launcher, not the TV's settings. */
    private boolean counted(String pkg) {
        return !pkg.isEmpty() && !ALWAYS_ALLOWED.contains(pkg) && !SettingsApps.isProtected(this, pkg);
    }

    private final java.util.Map<String, Boolean> realApps = new java.util.HashMap<>();

    /** An app that can be opened from a launcher (leanback or ordinary), or one of the always-allowed
        packages that must still be seen to reset the counting. */
    private boolean isRealApp(String pkg) {
        if (ALWAYS_ALLOWED.contains(pkg) || SettingsApps.isProtected(this, pkg)) return true;
        Boolean cached = realApps.get(pkg);
        if (cached != null) return cached;
        android.content.pm.PackageManager pm = getPackageManager();
        boolean real = pm.getLeanbackLaunchIntentForPackage(pkg) != null || pm.getLaunchIntentForPackage(pkg) != null;
        realApps.put(pkg, real);
        return real;
    }

    /** True while the TV is in standby (screen off). Some sets never send the screen-off broadcast, or send
        it before this service listens; asking the system on every tick means the standby hours are never
        counted and the CPU is never kept awake for an app nobody is watching. */
    private boolean standby() {
        PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
        if (pm != null && !pm.isInteractive()) return true;
        DisplayManager dm = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
        Display d = dm == null ? null : dm.getDisplay(Display.DEFAULT_DISPLAY);
        if (d == null) return false;
        int state = d.getState();
        return state == Display.STATE_OFF || state == Display.STATE_DOZE || state == Display.STATE_DOZE_SUSPEND;
    }

    private void onTick() {
        tickPending = false;
        if (standby()) {
            accountedAt = 0L;
            holdAwake(false);
            // Keep looking now and then without holding the CPU: a set that wakes without a window event
            // or a screen-on broadcast would otherwise never be counted again.
            if (!locked && counted(foregroundPackage)) {
                main.postDelayed(tick, 60_000L);
                tickPending = true;
            }
            return;
        }
        if (accountedAt == 0L && !locked && counted(foregroundPackage)) {
            accountedAt = SystemClock.elapsedRealtime();
        }
        account();
        Prefs.setLastTick(this, foregroundPackage);
        check(foregroundPackage);
        if (!locked) warnIfClose(foregroundPackage);
        if (!locked && counted(foregroundPackage)) {
            holdAwake(true);
            main.postDelayed(tick, TICK_SECONDS * 1000L);
            tickPending = true;
        }
    }

    private void check(String pkg) {
        if (ALWAYS_ALLOWED.contains(pkg)) {
            locked = false;
            return;
        }
        Rules.Decision decision = Prefs.evaluateNow(this, pkg);
        if (!decision.blocked()) {
            locked = false;
            return;
        }
        locked = true;
        main.removeCallbacks(tick);
        tickPending = false;
        accountedAt = 0L;
        holdAwake(false);
        if (banner != null) banner.hide();

        // Whether the lock screen is really on top, not whether it was launched: an app that opens
        // through a trampoline (YouTube's ShellActivity) can put its main window over the lock screen
        // a fraction of a second after it appeared, and a "launched already" flag then let it through.
        main.removeCallbacks(recheck);
        if (LockActivity.isShowing()) {
            // Up now, but the app may still be reaching for the front: look again shortly.
            main.postDelayed(recheck, 1500L);
            return;
        }
        long nowClock = SystemClock.elapsedRealtime();
        if (nowClock - lastLockLaunch < 800L) {
            // Just launched: let it come up, then look again.
            main.postDelayed(recheck, 1000L);
            return;
        }
        lastLockLaunch = nowClock;
        main.postDelayed(recheck, 1500L);
        // No trip through Home first: the lock screen goes straight over the blocked app, which saves
        // Home's own transition. LockActivity sends the person to Home itself when it is dismissed.
        Intent lock = new Intent(this, LockActivity.class);
        lock.putExtra(LockActivity.EXTRA_PACKAGE, pkg);
        lock.putExtra(LockActivity.EXTRA_APP_BLOCKED, decision.appBlocked);
        lock.putExtra(LockActivity.EXTRA_SCHEDULE_BLOCKED, decision.scheduleBlocked);
        lock.putExtra(LockActivity.EXTRA_QUOTA_BLOCKED, decision.quotaBlocked);
        lock.putExtra(LockActivity.EXTRA_APP_LIMIT_BLOCKED, decision.appLimitBlocked);
        lock.putExtra(LockActivity.EXTRA_LOCK_ALL, decision.lockAllBlocked);
        lock.putExtra(LockActivity.EXTRA_SETTINGS, decision.settingsBlocked);
        lock.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(lock);
    }

    /** A banner over the app, never taking focus, when the schedule, the day's limit or this app's limit
        is within WARN_MINUTES of blocking, so the block does not land in the middle of a video. */
    private void warnIfClose(String pkg) {
        if (!counted(pkg) || banner == null) return;
        long now = System.currentTimeMillis();
        // Extra time given from the home screen lifts everything: nothing is about to block.
        if (Prefs.grantAllUntil(this) > now) return;
        Rules.Settings s = Prefs.loadSettings(this);
        String day = Prefs.todayKey();
        if (Prefs.scheduleOverrideUntil(this) <= now) {
            List<Rules.Window> windows = s.windowsOn(Prefs.scheduleDay(this));
            int minutes = Rules.minutesUntilScheduleBlock(windows, Prefs.nowMinutes(), WARN_MINUTES);
            if (minutes > 0) warnOnce("schedule:" + day + ":" + (Prefs.nowMinutes() + minutes), R.string.banner_schedule, minutes);
        }
        if (Prefs.quotaOverrideUntil(this) <= now) {
            int quota = s.quotaOn(Prefs.scheduleDay(this));
            int quotaLeft = quota * 60 - Prefs.usedSecondsToday(this);
            if (quota > 0 && quotaLeft > 0 && quotaLeft <= WARN_MINUTES * 60) {
                warnOnce("quota:" + day, R.string.banner_quota, ceilMinutes(quotaLeft));
            }
        }
        int limit = Prefs.appLimitMinutes(this, pkg);
        if (limit > 0 && Prefs.appLimitOverrideUntil(this, pkg) <= now) {
            int left = limit * 60 - Prefs.appUsedSecondsToday(this, pkg);
            if (left > 0 && left <= WARN_MINUTES * 60) warnOnce("app:" + pkg + ":" + day, R.string.banner_app_limit, ceilMinutes(left));
        }
    }

    private void warnOnce(String key, int messageRes, int minutes) {
        if (warned.add(key)) banner.show(getString(messageRes, minutes));
    }

    private static int ceilMinutes(int seconds) {
        return (seconds + 59) / 60;
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        main.removeCallbacks(tick);
        main.removeCallbacks(recheck);
        if (inputWatcher != null) inputWatcher.shutdown();
        holdAwake(false);
        try {
            unregisterReceiver(screen);
            unregisterReceiver(packages);
        } catch (RuntimeException ignored) {
        }
        if (banner != null) banner.hide();
        super.onDestroy();
    }
}
