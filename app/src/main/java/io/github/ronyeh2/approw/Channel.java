package io.github.ronyeh2.approw;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.media.tv.TvContract;
import android.media.tv.TvContract.Channels;
import android.media.tv.TvContract.PreviewPrograms;
import android.net.Uri;
import java.io.IOException;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Mirrors a {@link Row} to the Android TV home screen, as a channel with one programme per app. */
final class Channel {
    private Channel() {}

    /** Brings the home screen up to date after apps were added, moved or removed. */
    static synchronized void sync(Context c, String rowId) throws IOException { write(c, rowId, false); }

    private static void write(Context c, String rowId, boolean newTiles) throws IOException {
        Row row = Rows.get(c, rowId);
        if (row == null || row.items.isEmpty() && row.channel == -1) return;
        long id = ensure(c, row);
        ContentResolver cr = c.getContentResolver();
        Map<String, Long> old = new HashMap<>();
        try (Cursor q = cr.query(TvContract.buildPreviewProgramsUriForChannel(id),
                new String[] {PreviewPrograms._ID, PreviewPrograms.COLUMN_INTERNAL_PROVIDER_ID}, null, null, null)) {
            while (q != null && q.moveToNext()) old.put(q.getString(1), q.getLong(0));
        }
        int shape = row.shape == Row.SQUARE ? PreviewPrograms.ASPECT_RATIO_1_1 : row.shape == Row.TALL ? PreviewPrograms.ASPECT_RATIO_2_3 : PreviewPrograms.ASPECT_RATIO_16_9;
        List<Row.Item> items = row.items;
        for (int i = 0; i < items.size(); i++) {
            Row.Item item = items.get(i);
            if (!Tiles.file(c, rowId, item.pkg).exists()) Tiles.save(c, row, item.pkg, item.label);
            ContentValues v = new ContentValues();
            v.put(PreviewPrograms.COLUMN_TITLE, item.label);
            v.put(PreviewPrograms.COLUMN_WEIGHT, items.size() - i);
            v.put(PreviewPrograms.COLUMN_POSTER_ART_URI, TileProvider.uri(row, item).toString());
            v.put(PreviewPrograms.COLUMN_POSTER_ART_ASPECT_RATIO, shape);
            v.put(PreviewPrograms.COLUMN_INTENT_URI, OpenActivity.intent(c, item.pkg).toUri(Intent.URI_INTENT_SCHEME));
            Long program = newTiles ? null : old.remove(item.pkg);
            if (program != null) {
                cr.update(TvContract.buildPreviewProgramUri(program), v, null, null);
                continue;
            }
            v.put(PreviewPrograms.COLUMN_CHANNEL_ID, id);
            v.put(PreviewPrograms.COLUMN_TYPE, PreviewPrograms.TYPE_CLIP);
            v.put(PreviewPrograms.COLUMN_INTERNAL_PROVIDER_ID, item.pkg);
            cr.insert(PreviewPrograms.CONTENT_URI, v);
        }
        for (Map.Entry<String, Long> gone : old.entrySet()) {
            cr.delete(TvContract.buildPreviewProgramUri(gone.getValue()), null, null);
            if (gone.getKey() != null && row.find(gone.getKey()) == null) Tiles.file(c, rowId, gone.getKey()).delete();
        }
    }

    /**
     * Like sync, but with new tiles: the home screen keeps the old name and picture of a tile that is only updated.
     * The old tiles go last, so that the row does not disappear for a moment.
     */
    static synchronized void replace(Context c, String rowId) throws IOException {
        Row row = Rows.get(c, rowId);
        if (row == null) return;
        // An app on a drive that is not mounted cannot be drawn again, so its saved picture stays.
        for (Row.Item i : row.items) if (Apps.launchIntent(c, i.pkg) != null) Tiles.file(c, rowId, i.pkg).delete();
        Rows.edit(c, rowId, r -> r.items.replaceAll(i -> new Row.Item(i.pkg, i.label, Math.max(System.currentTimeMillis(), Apps.updated(c, i.pkg)))));
        write(c, rowId, true);
    }

    private static long ensure(Context c, Row row) throws IOException {
        ContentResolver cr = c.getContentResolver();
        ContentValues v = new ContentValues();
        v.put(Channels.COLUMN_DISPLAY_NAME, row.title(c));
        v.put(Channels.COLUMN_APP_LINK_INTENT_URI, new Intent(c, MainActivity.class).toUri(Intent.URI_INTENT_SCHEME));
        if (row.channel != -1 && cr.update(TvContract.buildChannelUri(row.channel), v, null, null) == 1) return row.channel;
        v.put(Channels.COLUMN_TYPE, Channels.TYPE_PREVIEW);
        Uri uri = cr.insert(Channels.CONTENT_URI, v);
        if (uri == null) throw new IOException("the TV refused the new row");
        long id = ContentUris.parseId(uri);
        Rows.edit(c, row.id, r -> { r.channel = id; r.asked = false; });
        Bitmap logo = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888);
        Drawable icon = c.getDrawable(R.drawable.icon);
        icon.setBounds(0, 0, 160, 160);
        icon.draw(new Canvas(logo));
        try (OutputStream o = cr.openOutputStream(TvContract.buildChannelLogoUri(id))) { logo.compress(Bitmap.CompressFormat.PNG, 100, o); }
        // Shows the first row at once. The home screen wants the user's yes for any other.
        TvContract.requestChannelBrowsable(c, id);
        return id;
    }

    static synchronized void delete(Context c, long channel) {
        if (channel != -1) c.getContentResolver().delete(TvContract.buildChannelUri(channel), null, null);
    }

    static boolean visible(Context c, Row row) {
        if (row.channel == -1) return false;
        try (Cursor q = c.getContentResolver().query(TvContract.buildChannelUri(row.channel), new String[] {Channels.COLUMN_BROWSABLE}, null, null, null)) {
            return q != null && q.moveToFirst() && q.getInt(0) == 1;
        }
    }
}
