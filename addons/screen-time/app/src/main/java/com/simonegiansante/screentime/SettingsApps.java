package com.simonegiansante.screentime;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.provider.Settings;

import java.util.HashSet;
import java.util.Set;

/**
 * Which packages settings protection covers on this TV. Every maker ships its own settings app (TCL's
 * com.tcl.settings, Philips' org.droidtv.settings, Xiaomi's com.xiaomi.mitv.settings, ...), so rather than a
 * list of names the system is asked which apps open Settings, Accessibility, an app's page and the uninstall
 * dialog, plus Android's own names from Rules. Home apps are never included, whatever they claim to handle.
 */
final class SettingsApps {
    private static Set<String> cache;

    private SettingsApps() {
    }

    static synchronized boolean isProtected(Context c, String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        if (cache == null) cache = discover(c.getApplicationContext());
        return cache.contains(pkg);
    }

    /** Apps installed or updated since: looked up again on the next question. */
    static synchronized void forget() {
        cache = null;
    }

    /**
     * The apps that really act as Home. Settings often carries a FallbackHome too (a Sony BRAVIA's
     * com.android.tv.settings does), shown only while the TV boots: it is declared with a negative priority,
     * and it must not make Settings count as Home.
     */
    static Set<String> homePackages(Context c) {
        Set<String> out = new HashSet<>();
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        for (ResolveInfo ri : c.getPackageManager().queryIntentActivities(home, 0)) {
            if (ri.priority >= 0) out.add(ri.activityInfo.packageName);
        }
        return out;
    }

    private static Set<String> discover(Context c) {
        PackageManager pm = c.getPackageManager();
        Uri self = Uri.parse("package:" + c.getPackageName());
        Intent[] asks = {
                new Intent(Settings.ACTION_SETTINGS),
                new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                new Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS),
                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, self),
                new Intent(Intent.ACTION_DELETE, self),
                new Intent(Intent.ACTION_UNINSTALL_PACKAGE, self),
        };
        Set<String> out = new HashSet<>(Rules.KNOWN_SETTINGS);
        for (Intent ask : asks) {
            for (ResolveInfo ri : pm.queryIntentActivities(ask, 0)) out.add(ri.activityInfo.packageName);
        }
        // Never Home, nor the system's own UI: blocking those would leave the TV with nothing to go back to.
        out.removeAll(homePackages(c));
        out.remove(c.getPackageName());
        out.remove("android");
        out.remove("com.android.systemui");
        out.removeAll(GuardService.ALWAYS_ALLOWED);
        return out;
    }
}
