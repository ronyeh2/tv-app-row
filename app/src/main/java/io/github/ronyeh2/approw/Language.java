package io.github.ronyeh2.approw;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

/** Puts both rows, with the names and pictures of their apps, in the TV's language. */
final class Language {
    private Language() {}

    /**
     * Does nothing if the rows are already in the current language. Android may announce a new language before
     * this process has it, so this is called both on the announcement and when the process gets it.
     */
    static synchronized void follow(Context c) {
        SharedPreferences p = Row.PICKED.prefs(c);
        String now = c.getApplicationContext().getResources().getConfiguration().getLocales().toLanguageTags();
        if (now.equals(p.getString("language", null))) return;
        try {
            Row.PICKED.relabel(c);
            Row.RECENT.relabel(c);
            Channel.replace(c, Row.PICKED);
            Channel.replace(c, Row.RECENT);
            p.edit().putString("language", now).apply();
        } catch (Exception e) {
            Log.e("AppRow", "could not change the language of the rows", e);
        }
    }
}
