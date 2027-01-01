package io.github.ronyeh2.approw;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.util.Log;
import java.io.IOException;
import java.util.Locale;

/** App Row's language: the one chosen in its settings, or the TV's. */
final class Language {
    private Language() {}

    static Locale locale(Context c) {
        String chosen = Options.language(c);
        return chosen.isEmpty() ? c.getApplicationContext().getResources().getConfiguration().getLocales().get(0) : new Locale(chosen);
    }

    static Context wrap(Context c) { return Options.language(c).isEmpty() ? c : wrap(c, new Locale(Options.language(c))); }

    static Context wrap(Context c, Locale locale) {
        Configuration conf = new Configuration(c.getResources().getConfiguration());
        conf.setLocale(locale);
        return c.createConfigurationContext(conf);
    }

    /**
     * Puts the rows, with the names and pictures of their apps, in the current language. Does nothing if they already are.
     * Android may announce a new language before this process has it, so this is called both on the announcement and when
     * the process gets it.
     */
    static synchronized void follow(Context c) {
        SharedPreferences p = c.getSharedPreferences("options", Context.MODE_PRIVATE);
        String now = locale(c).toLanguageTag();
        if (now.equals(p.getString("rows_language", null))) return;
        try {
            for (Row row : Rows.all(c)) {
                relabel(c, row.id);
                Channel.replace(c, row.id);
            }
            p.edit().putString("rows_language", now).apply();
        } catch (Exception e) {
            Log.e("AppRow", "could not change the language of the rows", e);
        }
    }

    /**
     * Takes names and pictures again from apps that were updated since. After a change of language that matters too:
     * the store gives an app its texts in the new language later, as an update.
     */
    static synchronized void followUpdates(Context c) throws IOException {
        for (Row row : Rows.all(c)) {
            boolean updated = false;
            for (Row.Item i : row.items) updated |= Apps.updated(c, i.pkg) > i.version;
            if (!updated) continue;
            relabel(c, row.id);
            Channel.replace(c, row.id);
        }
    }

    /** Takes the apps' names again. Apps that are not available keep the name they have. */
    static void relabel(Context c, String rowId) {
        Rows.edit(c, rowId, row -> row.items.replaceAll(i -> {
            String label = Apps.label(c, i.pkg);
            return label == null ? i : new Row.Item(i.pkg, label);
        }));
    }
}
