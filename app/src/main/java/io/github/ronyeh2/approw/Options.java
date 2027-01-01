package io.github.ronyeh2.approw;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

/** Settings that are not about one row. */
final class Options {
    static final int SMALL = 0, MEDIUM = 1, LARGE = 2;
    private static final Set<String> HIDDEN_AT_FIRST = Collections.singleton("com.android.tv.settings");

    private Options() {}

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("options", Context.MODE_PRIVATE); }

    /** "en", "iw", or empty for the TV's language. */
    static String language(Context c) { return prefs(c).getString("language", ""); }

    static void setLanguage(Context c, String tag) { prefs(c).edit().putString("language", tag).commit(); }

    static int size(Context c) { return prefs(c).getInt("size", MEDIUM); }

    static void setSize(Context c, int size) { prefs(c).edit().putInt("size", size).commit(); }

    /** Apps that never appear in automatic rows. */
    static Set<String> hidden(Context c) { return new HashSet<>(prefs(c).getStringSet("hidden", HIDDEN_AT_FIRST)); }

    static synchronized void hide(Context c, String pkg, boolean hide) {
        Set<String> s = hidden(c);
        if (hide) s.add(pkg); else s.remove(pkg);
        prefs(c).edit().putStringSet("hidden", s).commit();
    }

    private static JSONObject names(Context c) {
        try {
            return new JSONObject(prefs(c).getString("names", "{}"));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The name the user gave an app, or null. */
    static String name(Context c, String pkg) { return names(c).optString(pkg, null); }

    static synchronized void setName(Context c, String pkg, String name) {
        JSONObject o = names(c);
        try {
            o.put(pkg, name); // null removes it
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        prefs(c).edit().putString("names", o.toString()).commit();
    }

    static File picture(Context c, String pkg) { return new File(new File(c.getFilesDir(), "pictures"), pkg + ".png"); }

    /** Keeps a copy of the picture the user chose, or goes back to the app's own with null. */
    static void setPicture(Context c, String pkg, Bitmap b) throws IOException {
        File f = picture(c, pkg);
        if (b == null) { f.delete(); return; }
        f.getParentFile().mkdirs();
        float s = Math.min(1, 960f / Math.max(b.getWidth(), b.getHeight()));
        Bitmap small = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * s)), Math.max(1, Math.round(b.getHeight() * s)), true);
        try (FileOutputStream o = new FileOutputStream(f)) { small.compress(Bitmap.CompressFormat.PNG, 100, o); }
    }

    static Bitmap loadPicture(Context c, String pkg) {
        File f = picture(c, pkg);
        return f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null;
    }

    static JSONObject toJson(Context c) throws JSONException {
        return new JSONObject().put("language", language(c)).put("size", size(c)).put("hidden", new JSONArray(hidden(c))).put("names", names(c));
    }

    static void fromJson(Context c, JSONObject o) throws JSONException {
        Set<String> hidden = new HashSet<>();
        JSONArray a = o.getJSONArray("hidden");
        for (int i = 0; i < a.length(); i++) hidden.add(a.getString(i));
        JSONObject names = o.getJSONObject("names");
        for (Iterator<String> k = names.keys(); k.hasNext(); ) names.getString(k.next());
        String language = o.getString("language");
        prefs(c).edit().putString("language", language.equals("en") || language.equals("iw") ? language : "")
                .putInt("size", Math.max(SMALL, Math.min(LARGE, o.getInt("size")))).putStringSet("hidden", hidden).putString("names", names.toString()).commit();
    }
}
