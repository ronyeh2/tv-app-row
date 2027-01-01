package io.github.ronyeh2.approw;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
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
        final boolean tv, system, sideloaded;
        final long installed;

        App(String pkg, String label, boolean tv, boolean system, boolean sideloaded, long installed) {
            this.pkg = pkg; this.label = label; this.tv = tv; this.system = system; this.sideloaded = sideloaded; this.installed = installed;
        }
    }

    private Apps() {}

    static List<App> installed(Context c) {
        PackageManager pm = c.getPackageManager();
        Map<String, App> found = new LinkedHashMap<>();
        for (String category : new String[] {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(category), 0)) {
                String pkg = r.activityInfo.packageName;
                if (pkg.equals(c.getPackageName()) || found.containsKey(pkg) || !canStart(c, r.activityInfo)) continue;
                String label = label(c, pkg);
                if (label == null) continue;
                boolean system = (r.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                found.put(pkg, new App(pkg, label, category.equals(Intent.CATEGORY_LEANBACK_LAUNCHER), system,
                        !system && !"com.android.vending".equals(pm.getInstallerPackageName(pkg)), installTime(pm, pkg)));
            }
        }
        List<App> out = new ArrayList<>(found.values());
        Collator order = Collator.getInstance(Language.locale(c));
        out.sort((a, b) -> order.compare(a.label, b.label));
        return out;
    }

    private static long installTime(PackageManager pm, String pkg) {
        try {
            return pm.getPackageInfo(pkg, 0).firstInstallTime;
        } catch (PackageManager.NameNotFoundException gone) {
            return 0;
        }
    }

    /** When the app was installed or last updated, or 0 while it is not available. */
    static long updated(Context c, String pkg) {
        try {
            return c.getPackageManager().getPackageInfo(pkg, 0).lastUpdateTime;
        } catch (PackageManager.NameNotFoundException gone) {
            return 0;
        }
    }

    /** The name the user gave the app, else its own in App Row's language. Null while the app is not available. */
    static String label(Context c, String pkg) {
        String own = Options.name(c, pkg);
        if (own != null) return own;
        PackageManager pm = c.getPackageManager();
        try {
            ApplicationInfo a = pm.getApplicationInfo(pkg, 0);
            if (!Options.language(c).isEmpty() && a.labelRes != 0) {
                try {
                    return Language.wrap(c.createPackageContext(pkg, 0), Language.locale(c)).getString(a.labelRes).trim();
                } catch (Resources.NotFoundException e) {
                    // The label is in a part of the app made for another device.
                }
            }
            return a.loadLabel(pm).toString().trim();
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
