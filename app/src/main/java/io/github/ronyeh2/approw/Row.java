package io.github.ronyeh2.approw;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** An ordered list of apps shown as one home row. Kept even when an app's storage is not mounted yet. */
final class Row {
    static final Row PICKED = new Row("row", R.string.default_row_name);
    static final Row RECENT = new Row("recent", R.string.recent_row_name);

    private final String store;
    private final int defaultName;

    static final class Item {
        final String pkg;
        final String label;
        final long version;

        Item(String pkg, String label, long version) { this.pkg = pkg; this.label = label; this.version = version; }
    }

    private Row(String store, int defaultName) { this.store = store; this.defaultName = defaultName; }

    /** The app's entry in either row, or null. */
    static Item findAny(Context c, String pkg) {
        Item i = PICKED.find(c, pkg);
        return i != null ? i : RECENT.find(c, pkg);
    }

    SharedPreferences prefs(Context c) { return c.getSharedPreferences(store, Context.MODE_PRIVATE); }

    synchronized List<Item> items(Context c) {
        List<Item> out = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(prefs(c).getString("items", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new Item(o.getString("pkg"), o.getString("label"), o.getLong("version")));
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        return out;
    }

    void save(Context c, List<Item> items) {
        JSONArray a = new JSONArray();
        try {
            for (Item i : items) a.put(new JSONObject().put("pkg", i.pkg).put("label", i.label).put("version", i.version));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        prefs(c).edit().putString("items", a.toString()).commit();
    }

    Item find(Context c, String pkg) {
        for (Item i : items(c)) if (i.pkg.equals(pkg)) return i;
        return null;
    }

    synchronized void add(Context c, String pkg, String label) {
        List<Item> l = items(c);
        for (Item i : l) if (i.pkg.equals(pkg)) return;
        l.add(new Item(pkg, label, System.currentTimeMillis()));
        save(c, l);
    }

    synchronized void remove(Context c, String pkg) {
        List<Item> l = items(c);
        l.removeIf(i -> i.pkg.equals(pkg));
        save(c, l);
    }

    synchronized void move(Context c, String pkg, int to) {
        List<Item> l = items(c);
        for (int i = 0; i < l.size(); i++) {
            if (!l.get(i).pkg.equals(pkg)) continue;
            Item item = l.remove(i);
            l.add(Math.max(0, Math.min(to, l.size())), item);
            save(c, l);
            return;
        }
    }

    /** Takes the names and pictures of the apps again, for a new TV language. */
    synchronized void relabel(Context c) {
        List<Item> l = items(c);
        l.replaceAll(i -> {
            String label = Apps.label(c, i.pkg);
            if (label == null) return i;
            Tiles.file(c, i.pkg).delete();
            return new Item(i.pkg, label, System.currentTimeMillis());
        });
        save(c, l);
    }

    String name(Context c) { return prefs(c).getString("name", c.getString(defaultName)); }

    void rename(Context c, String name) { prefs(c).edit().putString("name", name).commit(); }

    long channelId(Context c) { return prefs(c).getLong("channel", -1); }

    void setChannelId(Context c, long id) { prefs(c).edit().putLong("channel", id).commit(); }
}
