package io.github.ronyeh2.approw;

import android.content.Context;
import android.content.Intent;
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
                if (pkg.equals(c.getPackageName()) || found.containsKey(pkg)) continue;
                found.put(pkg, new App(pkg, r.activityInfo.applicationInfo.loadLabel(pm).toString().trim()));
            }
        }
        List<App> out = new ArrayList<>(found.values());
        Collator order = Collator.getInstance();
        out.sort((a, b) -> order.compare(a.label, b.label));
        return out;
    }

    static Intent launchIntent(Context c, String pkg) {
        PackageManager pm = c.getPackageManager();
        Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
        return i != null ? i : pm.getLaunchIntentForPackage(pkg);
    }
}
