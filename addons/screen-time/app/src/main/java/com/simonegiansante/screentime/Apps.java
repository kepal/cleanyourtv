package com.simonegiansante.screentime;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.media.tv.TvInputInfo;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;

/** What can be limited: the TV's HDMI and AV ports, then every launchable app, with names and icons. */
final class Apps {
    static final class Entry {
        final String key;
        final String label;
        final Drawable icon;
        final boolean input;

        Entry(String key, String label, Drawable icon, boolean input) {
            this.key = key;
            this.label = label;
            this.icon = icon;
            this.input = input;
        }
    }

    private Apps() {
    }

    /** Inputs first, then apps by name; never this app or the launcher, which are never blocked. */
    static List<Entry> all(Context c) {
        List<Entry> out = new ArrayList<>();
        Drawable inputIcon = c.getDrawable(R.drawable.ic_input);
        for (TvInputInfo info : Inputs.ports(c)) {
            out.add(new Entry(Inputs.PREFIX + info.getId(), Inputs.label(c, info), inputIcon, true));
        }
        PackageManager pm = c.getPackageManager();
        Intent leanback = new Intent(Intent.ACTION_MAIN).addCategory("android.intent.category.LEANBACK_LAUNCHER");
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        TreeMap<String, Entry> byLabel = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Set<String> seen = new HashSet<>();
        seen.add(c.getPackageName());
        seen.add("com.gathin.tvhome");
        for (Intent query : new Intent[]{leanback, launcher}) {
            for (ResolveInfo info : pm.queryIntentActivities(query, 0)) {
                ApplicationInfo app = info.activityInfo.applicationInfo;
                String pkg = app.packageName;
                if (!seen.add(pkg)) continue;
                String label = info.loadLabel(pm).toString();
                byLabel.put(label + "\u0000" + pkg, new Entry(pkg, label, info.loadIcon(pm), false));
            }
        }
        out.addAll(byLabel.values());
        return out;
    }

    /** A package's or an input's name as people see it; the key itself when it is gone. */
    static String label(Context c, String key) {
        if (key == null) return "";
        if (Inputs.isInputKey(key)) return Inputs.label(c, key);
        try {
            PackageManager pm = c.getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(key, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return key;
        }
    }

    static Drawable icon(Context c, String key) {
        if (key == null || Inputs.isInputKey(key)) return c.getDrawable(R.drawable.ic_input);
        try {
            return c.getPackageManager().getApplicationIcon(key);
        } catch (PackageManager.NameNotFoundException e) {
            return c.getDrawable(R.drawable.ic_foreground);
        }
    }
}
