package com.simonegiansante.screentime;

import android.app.Activity;
import android.content.ComponentName;
import android.os.Bundle;
import android.view.FocusFinder;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The tile and module card open this. A PIN gate comes first (set one the first time there is none, asked
 * once per visit, see Session); past it, a rail of sections on the left and the chosen section on the
 * right. Moving along the rail shows each section at once; Right steps into it, Left from its left edge or
 * Back comes out to the rail again, and Back on the rail closes the app.
 */
public class MainActivity extends Activity {
    static final int TODAY = 0, SCHEDULE = 1, APPS = 2, REPORT = 3, SETTINGS = 4;
    private static final int[] NAV_LABELS = {R.string.nav_today, R.string.nav_schedule, R.string.nav_apps,
            R.string.nav_report, R.string.nav_settings};
    private static final int[] NAV_ICONS = {R.drawable.ic_nav_today, R.drawable.ic_nav_schedule,
            R.drawable.ic_nav_apps, R.drawable.ic_nav_report, R.drawable.ic_nav_settings};

    private String pendingPin;
    private PinPad currentPad;
    /** True while the PIN screens are up for "Change PIN" (Back returns to Settings rather than closing). */
    private boolean changingPin;

    private LinearLayout[] navItems;
    private FrameLayout content;
    private Pane pane;
    private int section = TODAY;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Session.isUnlocked()) showShell(TODAY);
        else showGate();
    }

    @Override
    protected void onStart() {
        super.onStart();
        Session.started();
    }

    @Override
    protected void onStop() {
        super.onStop();
        Session.stopped();
    }

    /** Back from another app or from standby: the numbers on screen may be old. */
    @Override
    protected void onResume() {
        super.onResume();
        if (pane != null && currentPad == null) refresh();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        // The remote's own number keys type a PIN, not only moving focus around the grid.
        if (currentPad != null && currentPad.handleKeyEvent(event)) return true;
        if (super.dispatchKeyEvent(event)) return true;
        if (pane == null || event.getAction() != KeyEvent.ACTION_DOWN) return false;
        View focused = getCurrentFocus();
        if (focused == null) return false;
        int code = event.getKeyCode();
        if (code == KeyEvent.KEYCODE_DPAD_RIGHT && inRail(focused)) {
            View first = pane.firstFocus();
            if (first != null) first.requestFocus();
            return true;
        }
        if (code == KeyEvent.KEYCODE_DPAD_LEFT && isInside(focused, content)
                && FocusFinder.getInstance().findNextFocus(content, focused, View.FOCUS_LEFT) == null) {
            navItems[section].requestFocus();
            return true;
        }
        return false;
    }

    @Override
    public void onBackPressed() {
        if (changingPin) {
            changingPin = false;
            showShell(SETTINGS);
            return;
        }
        View focused = getCurrentFocus();
        if (pane != null && focused != null && isInside(focused, content)) {
            if (!pane.back()) navItems[section].requestFocus();
            return;
        }
        super.onBackPressed();
    }

    // --- PIN gate ---

    private void showGate() {
        pendingPin = null;
        if (Prefs.hasPin(this)) {
            showPinScreen(R.string.gate_enter_pin, null, this::onGatePinEntered);
        } else {
            showPinScreen(R.string.gate_create_pin, null, this::onCreateFirstDigitsEntered);
        }
    }

    void changePin() {
        changingPin = true;
        pendingPin = null;
        showPinScreen(R.string.gate_create_pin, null, this::onCreateFirstDigitsEntered);
    }

    private void onGatePinEntered(String pin, TextView error, PinPad pad) {
        if (Prefs.checkPin(this, pin)) {
            Session.unlock();
            showShell(TODAY);
        } else {
            error.setText(R.string.lock_wrong_pin);
            pad.reset();
        }
    }

    private void onCreateFirstDigitsEntered(String pin, TextView error, PinPad pad) {
        pendingPin = pin;
        showPinScreen(R.string.gate_confirm_pin, null, this::onCreateConfirmEntered);
    }

    private void onCreateConfirmEntered(String pin, TextView error, PinPad pad) {
        if (pin.equals(pendingPin)) {
            Prefs.setPin(this, pin);
            pendingPin = null;
            Session.unlock();
            boolean wasChange = changingPin;
            changingPin = false;
            showShell(wasChange ? SETTINGS : TODAY);
        } else {
            pendingPin = null;
            showPinScreen(R.string.gate_create_pin, getString(R.string.gate_pins_differ), this::onCreateFirstDigitsEntered);
        }
    }

    private interface PinStep {
        void onEntered(String pin, TextView error, PinPad pad);
    }

    private void showPinScreen(int titleRes, String detail, PinStep step) {
        pane = null;
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER);
        page.setBackgroundColor(Ui.BG);

        LinearLayout card = Ui.column(this);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackground(Ui.outlined(this, Ui.CARD, Ui.LINE, 1, 22));
        int p = Ui.dp(this, 24);
        card.setPadding(p, p, p, Ui.dp(this, 18));

        card.addView(Ui.icon(this, R.drawable.ic_foreground, 0, 56));
        TextView title = Ui.bold(this, getString(titleRes), 20, Ui.TEXT);
        title.setGravity(Gravity.CENTER);
        card.addView(title, Ui.top(this, Ui.wrap(), 4));

        TextView error = Ui.text(this, detail == null ? "" : detail, 13, Ui.RED);
        error.setGravity(Gravity.CENTER);
        card.addView(error, Ui.top(this, Ui.wrap(), 8));

        PinPad[] holder = new PinPad[1];
        holder[0] = new PinPad(this, pin -> step.onEntered(pin, error, holder[0]));
        currentPad = holder[0];
        card.addView(holder[0], Ui.top(this, Ui.wrap(), 8));

        page.addView(card, Ui.wrap());
        setContentView(page);
    }

    // --- the sections ---

    private void showShell(int start) {
        currentPad = null;
        LinearLayout root = Ui.row(this);
        root.setGravity(Gravity.NO_GRAVITY);
        root.setBackgroundColor(Ui.BG);
        root.setBaselineAligned(false);

        root.addView(buildRail(), new LinearLayout.LayoutParams(Ui.dp(this, 196), ViewGroup.LayoutParams.MATCH_PARENT));
        View divider = new View(this);
        divider.setBackgroundColor(Ui.LINE);
        root.addView(divider, new LinearLayout.LayoutParams(Ui.dp(this, 1), ViewGroup.LayoutParams.MATCH_PARENT));

        content = new FrameLayout(this);
        content.setPadding(Ui.dp(this, 32), Ui.dp(this, 26), Ui.dp(this, 36), Ui.dp(this, 16));
        root.addView(content, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        setContentView(root);
        select(start);
        navItems[start].requestFocus();
    }

    private View buildRail() {
        LinearLayout rail = Ui.column(this);
        rail.setBackgroundColor(Ui.RAIL);
        rail.setPadding(Ui.dp(this, 14), Ui.dp(this, 24), Ui.dp(this, 14), Ui.dp(this, 18));

        LinearLayout brand = Ui.row(this);
        brand.addView(Ui.icon(this, R.drawable.ic_foreground, 0, 36));
        brand.addView(Ui.oneLine(Ui.bold(this, getString(R.string.app_name), 15, Ui.TEXT)), Ui.left(this, Ui.wrap(), 6));
        brand.setPadding(Ui.dp(this, 2), 0, 0, Ui.dp(this, 18));
        rail.addView(brand);

        navItems = new LinearLayout[NAV_LABELS.length];
        for (int i = 0; i < NAV_LABELS.length; i++) {
            int index = i;
            LinearLayout item = Ui.row(this);
            item.setId(View.generateViewId());
            int h = Ui.dp(this, 12), v = Ui.dp(this, 10);
            item.setPadding(h, v, h, v);
            item.addView(Ui.icon(this, NAV_ICONS[i], Ui.TEXT2, 18));
            item.addView(Ui.oneLine(Ui.medium(this, getString(NAV_LABELS[i]), 14, Ui.TEXT2)), Ui.left(this, Ui.wrap(), 12));
            Ui.focusable(item, () -> {
                View first = pane == null ? null : pane.firstFocus();
                if (first != null) first.requestFocus();
            });
            item.setOnFocusChangeListener((v1, has) -> {
                if (has && index != section) select(index);
            });
            rail.addView(item, Ui.top(this, Ui.fillWidth(), i == 0 ? 0 : 4));
            navItems[i] = item;
        }
        // The rail is a closed list: Up from the first and Down from the last stay put.
        navItems[0].setNextFocusUpId(navItems[0].getId());
        navItems[navItems.length - 1].setNextFocusDownId(navItems[navItems.length - 1].getId());

        rail.addView(Ui.space(this), new LinearLayout.LayoutParams(1, 0, 1f));
        rail.addView(statusBox());
        return rail;
    }

    /** At the foot of the rail: whether the guard is really on, since nothing is enforced without it. */
    private View statusBox() {
        boolean on = isGuardServiceEnabled();
        LinearLayout box = Ui.column(this);
        box.setBackground(Ui.round(on ? Ui.GREEN_BG : Ui.RED_BG, 12, this));
        int p = Ui.dp(this, 12);
        box.setPadding(p, Ui.dp(this, 10), p, Ui.dp(this, 10));
        box.addView(Ui.medium(this, getString(on ? R.string.status_on : R.string.status_off), 13, on ? Ui.GREEN : Ui.RED));
        TextView detail = Ui.text(this, getString(on ? R.string.status_on_detail : R.string.status_off_detail), 11, Ui.TEXT3);
        box.addView(detail, Ui.top(this, Ui.wrap(), 4));
        return box;
    }

    private void select(int index) {
        section = index;
        for (int i = 0; i < navItems.length; i++) {
            boolean on = i == index;
            LinearLayout item = navItems[i];
            item.setBackground(on ? Ui.focusSolid(this, Ui.ACCENT, 12) : Ui.focusCard(this, Ui.RAIL, 12));
            int color = on ? 0xFFFFFFFF : Ui.TEXT2;
            ((android.widget.ImageView) item.getChildAt(0)).setImageTintList(android.content.res.ColorStateList.valueOf(color));
            ((TextView) item.getChildAt(1)).setTextColor(color);
        }
        switch (index) {
            case SCHEDULE: pane = new SchedulePane(this); break;
            case APPS: pane = new AppsPane(this); break;
            case REPORT: pane = new ReportPane(this); break;
            case SETTINGS: pane = new SettingsPane(this); break;
            default: pane = new TodayPane(this);
        }
        content.removeAllViews();
        content.addView(pane.build(), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    /**
     * Rebuilds the current section after a change and puts the focus back on the view with the same tag, so
     * pressing OK on a button leaves the remote where it was.
     */
    void refresh() {
        View focused = getCurrentFocus();
        Object tag = focused != null && isInside(focused, content) ? focused.getTag() : null;
        boolean onRail = focused != null && inRail(focused);
        content.removeAllViews();
        content.addView(pane.build(), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (onRail) return;
        View again = tag == null ? null : content.findViewWithTag(tag);
        if (again != null) again.requestFocus();
        else {
            View first = pane.firstFocus();
            if (first != null) first.requestFocus();
        }
    }

    void openSection(int index) {
        select(index);
        View first = pane.firstFocus();
        if (first != null) first.requestFocus();
    }

    private boolean inRail(View v) {
        for (LinearLayout item : navItems) {
            if (item == v) return true;
        }
        return false;
    }

    static boolean isInside(View v, View ancestor) {
        if (ancestor == null) return false;
        ViewParent p = v.getParent();
        while (p != null) {
            if (p == ancestor) return true;
            p = p.getParent();
        }
        return false;
    }

    boolean isGuardServiceEnabled() {
        String enabled = android.provider.Settings.Secure.getString(getContentResolver(), android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null) return false;
        // The setting is free-form text: some writers use the full class name, others the manifest's
        // own shorthand ("pkg/.GuardService"), so both must be checked.
        ComponentName full = new ComponentName(this, GuardService.class);
        String shorthand = getPackageName() + "/." + GuardService.class.getSimpleName();
        return enabled.contains(full.flattenToString()) || enabled.contains(shorthand);
    }

    /** One section of the screen: builds its view afresh on each call, and names where Right lands. */
    abstract static class Pane {
        final MainActivity a;

        Pane(MainActivity a) {
            this.a = a;
        }

        abstract View build();

        abstract View firstFocus();

        /** Back while inside the section: true when the section used it (closing an editor). */
        boolean back() {
            return false;
        }
    }
}
