package io.github.ronyeh2.approw;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Process;
import java.util.List;

/** Turns Android's usage history into the list of apps opened last. */
final class Recent {
    private static final int MAX = 12;
    private static final long FIRST_LOOK_MS = 7L * 24 * 60 * 60 * 1000;
    /** Shorter visits are screens an app passes through on its way to another app. */
    private static final long MIN_VISIT_MS = 1500;
    private static final String SETTINGS = "com.android.tv.settings";

    private Recent() {}

    static boolean on(Context c) { return Row.RECENT.prefs(c).getBoolean("on", false); }

    static void set(Context c, boolean on) { Row.RECENT.prefs(c).edit().putBoolean("on", on).commit(); }

    static boolean allowed(Context c) {
        return c.getSystemService(AppOpsManager.class).unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    /** Reads what was opened since the last call. Returns true if the list changed. */
    static boolean update(Context c) {
        synchronized (Row.RECENT) { return read(c); }
    }

    private static boolean read(Context c) {
        SharedPreferences p = Row.RECENT.prefs(c);
        long now = System.currentTimeMillis();
        // The clock can start behind after a power cut, until the network corrects it.
        long from = Math.min(now, p.getLong("seen", now - FIRST_LOOK_MS));
        String current = p.getString("current", null);
        long since = Math.min(now, p.getLong("since", 0));
        List<Row.Item> list = Row.RECENT.items(c);
        boolean changed = false;
        UsageEvents events = c.getSystemService(UsageStatsManager.class).queryEvents(from, now);
        UsageEvents.Event e = new UsageEvents.Event();
        long last = from;
        while (events != null && events.getNextEvent(e)) {
            if (e.getTimeStamp() < from || e.getEventType() != UsageEvents.Event.ACTIVITY_RESUMED) continue;
            last = Math.max(last, e.getTimeStamp() + 1);
            if (e.getPackageName().equals(current)) continue;
            if (current != null && e.getTimeStamp() - since >= MIN_VISIT_MS) changed |= opened(c, list, current);
            current = e.getPackageName();
            since = e.getTimeStamp();
        }
        if (current != null && now - since >= MIN_VISIT_MS) changed |= opened(c, list, current);
        if (changed) Row.RECENT.save(c, list);
        if (last != from || !p.contains("seen")) p.edit().putLong("seen", last).putString("current", current).putLong("since", since).apply();
        return changed;
    }

    private static boolean opened(Context c, List<Row.Item> l, String pkg) {
        if (!l.isEmpty() && l.get(0).pkg.equals(pkg)) return false;
        if (pkg.equals(c.getPackageName()) || pkg.equals(SETTINGS) || Apps.launchIntent(c, pkg) == null) return false;
        String label;
        try {
            PackageManager pm = c.getPackageManager();
            label = pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString().trim();
        } catch (PackageManager.NameNotFoundException gone) {
            return false;
        }
        Row.Item item = Row.findAny(c, pkg);
        for (Row.Item i : l) if (i.pkg.equals(pkg)) item = i;
        l.removeIf(i -> i.pkg.equals(pkg));
        l.add(0, item != null ? item : new Row.Item(pkg, label, System.currentTimeMillis()));
        if (l.size() > MAX) l.remove(MAX);
        return true;
    }
}
