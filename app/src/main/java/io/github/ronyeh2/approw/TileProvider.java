package io.github.ronyeh2.approw;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Binder;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import java.io.FileNotFoundException;
import java.util.List;

/** Serves the tile pictures of the apps in the rows to the home screen. */
public final class TileProvider extends ContentProvider {
    static Uri uri(Row row, Row.Item item) {
        return Uri.parse("content://io.github.ronyeh2.approw.tiles/" + row.id + "/" + item.pkg + "?v=" + item.version);
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!mayRead()) throw new SecurityException("only for the home screen");
        List<String> path = uri.getPathSegments();
        Row row = path.size() == 2 ? Rows.get(getContext(), path.get(0)) : null;
        Row.Item item = row == null ? null : row.find(path.get(1));
        if (item == null || !mode.equals("r")) throw new FileNotFoundException(uri.toString());
        return ParcelFileDescriptor.open(Tiles.file(getContext(), row.id, item.pkg), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    /** Callers that can already read the home screen's rows. Anyone else could learn which apps were opened. */
    private boolean mayRead() {
        for (String p : new String[] {"com.android.providers.tv.permission.ACCESS_ALL_EPG_DATA", "android.permission.READ_TV_LISTINGS"}) {
            if (getContext().checkCallingPermission(p) == PackageManager.PERMISSION_GRANTED) return true;
        }
        return Binder.getCallingUid() == Process.myUid();
    }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { return "image/png"; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
}
