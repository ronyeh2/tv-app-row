package io.github.ronyeh2.approw;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** One row on the home screen: its apps and how they look. */
final class Row {
    /** Where the apps come from: picked by the user, or filled by {@link Auto}. */
    static final int CUSTOM = 0, RECENT = 1, MOST_USED = 2, NEW = 3;
    static final int WIDE = 0, SQUARE = 1, TALL = 2;
    static final int BANNER = 0, ICON_AND_NAME = 1, ICON = 2;
    static final int MY_ORDER = 0, A_TO_Z = 1;
    static final int[] LIMITS = {6, 12, 18, 24};

    static final class Item {
        final String pkg;
        final String label;
        final long version;

        Item(String pkg, String label) { this(pkg, label, System.currentTimeMillis()); }

        Item(String pkg, String label, long version) { this.pkg = pkg; this.label = label; this.version = version; }
    }

    final String id;
    final int kind;
    /** Null until the user picks a name. */
    String name;
    long channel = -1;
    /** Whether the user was asked to show this row on the home screen. */
    boolean asked;
    int shape = WIDE, look = BANNER, color = 0, order = MY_ORDER, limit = 12;
    List<Item> items = new ArrayList<>();

    Row(String id, int kind) { this.id = id; this.kind = kind; }

    boolean automatic() { return kind != CUSTOM; }

    String title(Context c) { return name != null ? name : Language.wrap(c).getString(defaultTitle(kind)); }

    static int defaultTitle(int kind) {
        return kind == RECENT ? R.string.kind_recent : kind == MOST_USED ? R.string.kind_most_used : kind == NEW ? R.string.kind_new : R.string.default_row_name;
    }

    Item find(String pkg) {
        for (Item i : items) if (i.pkg.equals(pkg)) return i;
        return null;
    }

    int indexOf(String pkg) {
        for (int i = 0; i < items.size(); i++) if (items.get(i).pkg.equals(pkg)) return i;
        return -1;
    }

    JSONObject toJson() throws JSONException {
        JSONArray a = new JSONArray();
        for (Item i : items) a.put(new JSONObject().put("pkg", i.pkg).put("label", i.label).put("version", i.version));
        return new JSONObject().put("id", id).put("kind", kind).putOpt("name", name).put("channel", channel).put("asked", asked)
                .put("shape", shape).put("look", look).put("color", color).put("order", order).put("limit", limit).put("items", a);
    }

    static Row fromJson(JSONObject o) throws JSONException {
        Row r = new Row(checked(o.getString("id"), "[a-z0-9]{1,20}"), within(o.getInt("kind"), NEW));
        r.name = o.has("name") ? o.getString("name") : null;
        r.channel = o.optLong("channel", -1);
        r.asked = o.optBoolean("asked");
        r.shape = within(o.optInt("shape"), TALL);
        r.look = within(o.optInt("look"), ICON);
        r.color = within(o.optInt("color"), Tiles.COLORS.length - 1);
        r.order = within(o.optInt("order"), A_TO_Z);
        r.limit = Math.max(1, Math.min(50, o.optInt("limit", 12)));
        JSONArray a = o.getJSONArray("items");
        for (int i = 0; i < a.length(); i++) {
            JSONObject item = a.getJSONObject(i);
            r.items.add(new Item(checked(item.getString("pkg"), "[A-Za-z0-9_.]{1,255}"), item.getString("label"), item.optLong("version")));
        }
        return r;
    }

    /** Names from a backup end up in file names, so they must be plain. */
    static String checked(String s, String pattern) throws JSONException {
        if (!s.matches(pattern)) throw new JSONException("not valid: " + s);
        return s;
    }

    private static int within(int value, int max) { return value < 0 || value > max ? 0 : value; }
}
