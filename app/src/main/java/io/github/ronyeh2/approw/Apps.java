package io.github.ronyeh2.approw;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import java.text.Collator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Installed apps that can be opened, one entry per app even when it has separate phone and TV icons. */
final class Apps {
    static final class App {
        final String pkg;
        final String label;

        App(String pkg, String label) { this.pkg = pkg; this.label = label; }
    }

    private Apps() {}

    static List<App> installed(Context c) {
        PackageManager pm = c.getPackageManager();
        Map<String, App> found = new LinkedHashMap<>();
        for (String category : new String[] {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(category), 0)) {
                String pkg = r.activityInfo.packageName;
                if (pkg.equals(c.getPackageName()) || found.containsKey(pkg) || !canStart(c, r.activityInfo)) continue;
                found.put(pkg, new App(pkg, r.activityInfo.applicationInfo.loadLabel(pm).toString().trim()));
            }
        }
        List<App> out = new ArrayList<>(found.values());
        Collator order = Collator.getInstance();
        out.sort((a, b) -> order.compare(a.label, b.label));
        return out;
    }

    /** The app's name in the TV's language, or null while the app is not available. */
    static String label(Context c, String pkg) {
        PackageManager pm = c.getPackageManager();
        try {
            return pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString().trim();
        } catch (PackageManager.NameNotFoundException gone) {
            return null;
        }
    }

    static Intent launchIntent(Context c, String pkg) {
        Intent i = launchIntent(c, pkg, Intent.CATEGORY_LEANBACK_LAUNCHER);
        return i != null ? i : launchIntent(c, pkg, Intent.CATEGORY_LAUNCHER);
    }

    /** An app can have several start screens. The one its manifest lists first is the main one. */
    private static Intent launchIntent(Context c, String pkg, String category) {
        PackageManager pm = c.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(category).setPackage(pkg);
        List<String> screens = new ArrayList<>();
        for (ResolveInfo r : pm.queryIntentActivities(main, 0)) if (canStart(c, r.activityInfo)) screens.add(r.activityInfo.name);
        if (screens.isEmpty()) return null;
        String first = screens.get(0);
        if (screens.size() > 1) {
            try {
                for (ActivityInfo a : pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES).activities) {
                    if (screens.contains(a.name)) { first = a.name; break; }
                }
            } catch (PackageManager.NameNotFoundException gone) {
                return null;
            }
        }
        return main.setClassName(pkg, first);
    }

    private static boolean canStart(Context c, ActivityInfo a) {
        return a.exported && (a.permission == null || c.checkSelfPermission(a.permission) == PackageManager.PERMISSION_GRANTED);
    }
}
