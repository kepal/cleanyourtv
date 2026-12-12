package com.simonegiansante.screentime;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The TV's external inputs (HDMI, AV), counted and limited like apps. On a Sony set every input plays inside
 * the one TV app, so the package in front says nothing about which input it is, and no public API says which
 * input is on screen either: the input state API only says a device is connected, which a console in rest
 * mode also is. The TV app logs the input it is playing on every change ("inputId=..."), so that log is read,
 * which needs READ_LOGS, granted once over ADB:
 * adb shell pm grant com.simonegiansante.screentime android.permission.READ_LOGS
 * An input is stored under the key "input:" + its hardware input id (the HDMI port, not the device on it).
 */
final class Inputs {
    /** The Sony TV app, in front for the tuner and for every external input alike. */
    static final String TV_APP = "com.sony.dtv.tvx";
    static final String PREFIX = "input:";
    private static final String LOG_TAG = "Tvx-TvPlayer";
    private static final Pattern INPUT_ID = Pattern.compile("inputId=([^,\\s)]+)");

    private Inputs() {
    }

    static boolean isInputKey(String key) {
        return key != null && key.startsWith(PREFIX);
    }

    static String inputIdOf(String key) {
        return key.substring(PREFIX.length());
    }

    static boolean canReadLogs(Context c) {
        return c.checkSelfPermission(Manifest.permission.READ_LOGS) == PackageManager.PERMISSION_GRANTED;
    }

    private static TvInputManager manager(Context c) {
        try {
            return (TvInputManager) c.getSystemService(Context.TV_INPUT_SERVICE);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The key an input id is counted under: its parent port for a device seen over HDMI-CEC; null for the tuner. */
    static String keyFor(Context c, String inputId) {
        TvInputManager m = manager(c);
        if (m == null) return null;
        TvInputInfo info;
        try {
            info = m.getTvInputInfo(inputId);
        } catch (RuntimeException e) {
            return null;
        }
        if (info == null || info.getType() == TvInputInfo.TYPE_TUNER) return null;
        String port = info.getParentId() != null ? info.getParentId() : info.getId();
        return PREFIX + port;
    }

    /** Every external port (HDMI, AV), not the devices seen on them, in the order the TV lists them. */
    static List<TvInputInfo> ports(Context c) {
        List<TvInputInfo> out = new ArrayList<>();
        TvInputManager m = manager(c);
        if (m == null) return out;
        try {
            for (TvInputInfo info : m.getTvInputList()) {
                if (info.getType() == TvInputInfo.TYPE_TUNER || info.getParentId() != null) continue;
                if (info.isHidden(c)) continue;
                out.add(info);
            }
        } catch (RuntimeException ignored) {
        }
        return out;
    }

    /** "HDMI 4", plus the name given to it in the TV's settings when there is one: "HDMI 4 (Gioco)". */
    static String label(Context c, String key) {
        String id = inputIdOf(key);
        TvInputManager m = manager(c);
        TvInputInfo info = null;
        try {
            if (m != null) info = m.getTvInputInfo(id);
        } catch (RuntimeException ignored) {
        }
        if (info == null) return id;
        return label(c, info);
    }

    static String label(Context c, TvInputInfo info) {
        CharSequence name = info.loadLabel(c);
        CharSequence custom = info.loadCustomLabel(c);
        String base = name != null ? name.toString() : info.getId();
        if (custom != null && custom.length() > 0 && !custom.toString().equals(base)) return base + " (" + custom + ")";
        return base;
    }

    interface Listener {
        void onInput(String inputId);
    }

    /**
     * Follows the TV app's log on a thread of its own and reports each input id it plays, from the most recent
     * one already in the log onwards. Without READ_LOGS logcat shows this app's own lines only, so nothing is
     * reported and nothing else changes.
     */
    static final class LogWatcher extends Thread {
        private final Listener listener;
        private volatile boolean stopped = false;
        private volatile Process process;

        LogWatcher(Listener listener) {
            super("screentime-inputs");
            setDaemon(true);
            this.listener = listener;
        }

        void shutdown() {
            stopped = true;
            Process p = process;
            if (p != null) p.destroy();
            interrupt();
        }

        @Override
        public void run() {
            while (!stopped) {
                try {
                    process = Runtime.getRuntime().exec(new String[]{"logcat", "-v", "brief", "-T", "300", LOG_TAG + ":D", "*:S"});
                    try (BufferedReader r = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                        String line;
                        while (!stopped && (line = r.readLine()) != null) {
                            Matcher m = INPUT_ID.matcher(line);
                            if (m.find()) listener.onInput(m.group(1));
                        }
                    }
                } catch (Exception ignored) {
                }
                if (stopped) return;
                try {
                    Thread.sleep(30_000L);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }
    }
}
