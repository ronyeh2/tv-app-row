package io.github.ronyeh2.approw;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore.Downloads;
import android.util.Base64;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** Saves all rows and settings to one file in Download, and takes them back. */
final class Backup {
    private static final String NAME = "app-row-backup";
    private static final int MAX_BYTES = 32 * 1024 * 1024;

    private Backup() {}

    /** Returns the name of the file. Android adds a number if an earlier installation left one with the same name. */
    static String save(Context c) throws IOException, JSONException {
        JSONObject pictures = new JSONObject();
        File[] files = new File(c.getFilesDir(), "pictures").listFiles();
        if (files != null) for (File f : files) {
            pictures.put(f.getName().replaceFirst("\\.png$", ""), Base64.encodeToString(Files.readAllBytes(f.toPath()), Base64.NO_WRAP));
        }
        // Download can be read by other apps, so the file does not say which apps were used.
        List<Row> rows = Rows.all(c);
        for (Row r : rows) if (r.automatic()) r.items.clear();
        String text = new JSONObject().put("app", "App Row").put("version", 1).put("rows", Rows.toJson(rows))
                .put("options", Options.toJson(c)).put("pictures", pictures).toString(1);
        ContentResolver cr = c.getContentResolver();
        Uri old = find(c);
        if (old != null) cr.delete(old, null, null);
        ContentValues v = new ContentValues();
        v.put(Downloads.DISPLAY_NAME, NAME + ".json");
        v.put(Downloads.MIME_TYPE, "application/json");
        v.put(Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
        Uri uri = cr.insert(Downloads.EXTERNAL_CONTENT_URI, v);
        if (uri == null) throw new IOException("cannot create " + NAME);
        try (OutputStream o = cr.openOutputStream(uri)) { o.write(text.getBytes(StandardCharsets.UTF_8)); }
        try (Cursor q = cr.query(uri, new String[] {Downloads.DISPLAY_NAME}, null, null, null)) {
            return q != null && q.moveToFirst() ? q.getString(0) : NAME + ".json";
        }
    }

    /** The backup this installation saved, or null. After a reinstall Android only gives access through a file picker. */
    static Uri find(Context c) {
        try (Cursor q = c.getContentResolver().query(Downloads.EXTERNAL_CONTENT_URI, new String[] {Downloads._ID},
                Downloads.DISPLAY_NAME + " LIKE ?", new String[] {NAME + "%"}, Downloads.DATE_MODIFIED + " DESC")) {
            return q != null && q.moveToFirst() ? ContentUris.withAppendedId(Downloads.EXTERNAL_CONTENT_URI, q.getLong(0)) : null;
        }
    }

    /** Reads the whole file before changing anything, so a wrong file does no harm. */
    static void restore(Context c, Uri uri) throws IOException, JSONException {
        JSONObject o = new JSONObject(read(c, uri));
        if (!"App Row".equals(o.getString("app"))) throw new JSONException("not an App Row backup");
        List<Row> rows = Rows.parse(o.getJSONArray("rows"));
        JSONObject saved = o.getJSONObject("pictures");
        Map<String, Bitmap> pictures = new HashMap<>();
        for (Iterator<String> k = saved.keys(); k.hasNext(); ) {
            String pkg = Row.checked(k.next(), "[A-Za-z0-9_.]{1,255}");
            byte[] png = Base64.decode(saved.getString(pkg), Base64.DEFAULT);
            Bitmap b = BitmapFactory.decodeByteArray(png, 0, png.length);
            if (b != null) pictures.put(pkg, b);
        }
        Options.fromJson(c, o.getJSONObject("options"));

        File[] old = new File(c.getFilesDir(), "pictures").listFiles();
        if (old != null) for (File f : old) f.delete();
        for (Map.Entry<String, Bitmap> p : pictures.entrySet()) Options.setPicture(c, p.getKey(), p.getValue());

        // A row that is still here keeps its place on the home screen.
        for (Row r : rows) { r.channel = -1; r.asked = false; }
        for (Row before : Rows.all(c)) {
            Row same = null;
            for (Row r : rows) if (r.id.equals(before.id)) same = r;
            if (same != null) { same.channel = before.channel; same.asked = before.asked; } else Channel.delete(c, before.channel);
            Tiles.clear(c, before.id);
        }
        Rows.save(c, rows);
        for (Row r : rows) { Language.relabel(c, r.id); Channel.replace(c, r.id); }
        Auto.refresh(c, true);
    }

    private static String read(Context c, Uri uri) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = c.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("cannot open " + uri);
            byte[] buffer = new byte[64 * 1024];
            for (int n; (n = in.read(buffer)) > 0; ) {
                out.write(buffer, 0, n);
                if (out.size() > MAX_BYTES) throw new IOException("too big");
            }
        }
        return out.toString("UTF-8");
    }
}
