package io.github.ronyeh2.approw;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** All rows, in the order App Row shows them. Apps stay listed while their storage is not mounted. */
final class Rows {
    private Rows() {}

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("rows", Context.MODE_PRIVATE); }

    static synchronized List<Row> all(Context c) {
        String saved = prefs(c).getString("rows", null);
        if (saved == null) {
            List<Row> first = fromVersion1(c);
            save(c, first);
            return first;
        }
        try {
            return parse(new JSONArray(saved));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    static List<Row> parse(JSONArray a) throws JSONException {
        List<Row> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) out.add(Row.fromJson(a.getJSONObject(i)));
        return out;
    }

    static JSONArray toJson(List<Row> rows) throws JSONException {
        JSONArray a = new JSONArray();
        for (Row r : rows) a.put(r.toJson());
        return a;
    }

    static synchronized void save(Context c, List<Row> rows) {
        try {
            prefs(c).edit().putString("rows", toJson(rows).toString()).commit();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    static synchronized void edit(Context c, String id, Consumer<Row> change) {
        List<Row> rows = all(c);
        for (Row r : rows) {
            if (!r.id.equals(id)) continue;
            change.accept(r);
            if (!r.automatic() && r.order == Row.A_TO_Z) {
                Collator byName = Collator.getInstance(Language.locale(c));
                r.items.sort((a, b) -> byName.compare(a.label, b.label));
            }
        }
        save(c, rows);
    }

    static synchronized Row add(Context c, int kind, String name) {
        List<Row> rows = all(c);
        Row r = new Row("r" + Long.toString(System.currentTimeMillis(), 36), kind);
        r.name = name;
        rows.add(r);
        save(c, rows);
        return r;
    }

    static synchronized void delete(Context c, String id) {
        List<Row> rows = all(c);
        rows.removeIf(r -> r.id.equals(id));
        save(c, rows);
    }

    static Row get(Context c, String id) {
        for (Row r : all(c)) if (r.id.equals(id)) return r;
        return null;
    }

    static Row byChannel(Context c, long channel) {
        for (Row r : all(c)) if (r.channel == channel) return r;
        return null;
    }

    /** The app's entry in any row, or null. */
    static Row.Item find(Context c, String pkg) {
        for (Row r : all(c)) {
            Row.Item i = r.find(pkg);
            if (i != null) return i;
        }
        return null;
    }

    /** Takes over the two fixed rows of version 1, with their places on the home screen. */
    private static List<Row> fromVersion1(Context c) {
        List<Row> out = new ArrayList<>();
        SharedPreferences picked = c.getSharedPreferences("row", Context.MODE_PRIVATE), recent = c.getSharedPreferences("recent", Context.MODE_PRIVATE);
        out.add(fromVersion1(picked, new Row("r1", Row.CUSTOM)));
        if (recent.getBoolean("on", false)) out.add(fromVersion1(recent, new Row("r2", Row.RECENT)));
        return out;
    }

    private static Row fromVersion1(SharedPreferences p, Row r) {
        r.name = p.getString("name", null);
        r.channel = p.getLong("channel", -1);
        r.asked = r.channel != -1;
        try {
            JSONArray a = new JSONArray(p.getString("items", "[]"));
            for (int i = 0; i < a.length(); i++) r.items.add(new Row.Item(a.getJSONObject(i).getString("pkg"), a.getJSONObject(i).getString("label")));
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        return r;
    }
}
