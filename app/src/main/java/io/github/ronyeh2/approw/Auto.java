package io.github.ronyeh2.approw;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Process;
import org.json.JSONArray;
import org.json.JSONException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Fills the automatic rows: recent, most used and newly installed apps. */
final class Auto {
    private static final int HISTORY = 50;
    private static final long DAY_MS = 24L * 60 * 60 * 1000;
    /** Shorter visits are screens an app passes through on its way to another app. */
    private static final long MIN_VISIT_MS = 1500;
    private static final long MIN_USE_MS = 10 * 1000;

    private Auto() {}

    static boolean needsAccess(Row row) { return row.kind == Row.RECENT || row.kind == Row.MOST_USED; }

    static boolean allowed(Context c) {
        return c.getSystemService(AppOpsManager.class).unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    /** Whether there is a row that has to be kept current in the background. */
    static boolean active(Context c) {
        for (Row r : Rows.all(c)) if (r.automatic() && (!needsAccess(r) || allowed(c))) return true;
        return false;
    }

    /** Updates the rows that changed. Without all, only looks for apps that were opened since the last call. */
    static synchronized void refresh(Context c, boolean all) throws IOException {
        boolean allowed = allowed(c);
        boolean opened = allowed && readHistory(c);
        if (!all && !opened) return;
        for (Row row : Rows.all(c)) {
            if (!row.automatic() || needsAccess(row) && !allowed || row.kind == Row.NEW && !all) continue;
            List<String> now = wanted(c, row), before = new ArrayList<>();
            for (Row.Item i : row.items) before.add(i.pkg);
            if (now.equals(before)) continue;
            List<Row.Item> items = new ArrayList<>();
            for (String pkg : now) {
                Row.Item item = row.find(pkg);
                if (item == null) item = Rows.find(c, pkg);
                String label = item != null ? item.label : Apps.label(c, pkg);
                if (label != null) items.add(item != null ? item : new Row.Item(pkg, label));
            }
            Rows.edit(c, row.id, r -> r.items = items);
            Channel.sync(c, row.id);
        }
    }

    private static List<String> wanted(Context c, Row row) {
        Set<String> hidden = Options.hidden(c);
        List<String> out = new ArrayList<>();
        if (row.kind == Row.RECENT) {
            out.addAll(history(c));
        } else if (row.kind == Row.NEW) {
            List<Apps.App> apps = Apps.installed(c);
            apps.sort((a, b) -> Long.compare(b.installed, a.installed));
            for (Apps.App a : apps) if (!a.system) out.add(a.pkg);
        } else {
            long now = System.currentTimeMillis();
            List<UsageStats> used = new ArrayList<>();
            for (UsageStats u : c.getSystemService(UsageStatsManager.class).queryAndAggregateUsageStats(now - 30 * DAY_MS, now).values()) {
                if (u.getTotalTimeInForeground() >= MIN_USE_MS) used.add(u);
            }
            used.sort((a, b) -> Long.compare(b.getTotalTimeInForeground(), a.getTotalTimeInForeground()));
            for (UsageStats u : used) {
                if (!u.getPackageName().equals(c.getPackageName()) && Apps.launchIntent(c, u.getPackageName()) != null) out.add(u.getPackageName());
            }
        }
        out.removeAll(hidden);
        return out.size() > row.limit ? out.subList(0, row.limit) : out;
    }

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("recent", Context.MODE_PRIVATE); }

    /** The apps opened last, newest first. Version 1 kept them with their names, as "items". */
    private static List<String> history(Context c) {
        List<String> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("history", "[]"));
            for (int i = 0; i < a.length(); i++) out.add(a.getString(i));
            if (!prefs(c).contains("history")) {
                a = new JSONArray(prefs(c).getString("items", "[]"));
                for (int i = 0; i < a.length(); i++) out.add(a.getJSONObject(i).getString("pkg"));
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        return out;
    }

    private static void saveHistory(Context c, List<String> history) {
        prefs(c).edit().putString("history", new JSONArray(history).toString()).commit();
    }

    /** Leaves an app out of the recent row until it is opened again. */
    static synchronized void forget(Context c, String pkg) {
        List<String> h = history(c);
        h.remove(pkg);
        saveHistory(c, h);
    }

    /** Reads what was opened since the last call. Returns true if that changed the history. */
    private static boolean readHistory(Context c) {
        SharedPreferences p = prefs(c);
        long now = System.currentTimeMillis();
        // The clock can jump back: behind after a power cut, or corrected after it was ahead. Then start from now.
        long from = Math.min(now, p.getLong("seen", now - 7 * DAY_MS));
        String current = p.getString("current", null);
        long since = Math.min(now, p.getLong("since", 0));
        List<String> list = history(c);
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
        if (changed) saveHistory(c, list);
        if (last != p.getLong("seen", -1)) p.edit().putLong("seen", last).putString("current", current).putLong("since", since).apply();
        return changed;
    }

    private static boolean opened(Context c, List<String> list, String pkg) {
        if (!list.isEmpty() && list.get(0).equals(pkg)) return false;
        if (pkg.equals(c.getPackageName()) || Apps.launchIntent(c, pkg) == null) return false;
        list.remove(pkg);
        list.add(0, pkg);
        if (list.size() > HISTORY) list.remove(HISTORY);
        return true;
    }
}
