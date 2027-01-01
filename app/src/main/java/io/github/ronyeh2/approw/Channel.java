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

/** Mirrors a list of apps into a row on the Android TV home screen. */
final class Channel {
    private Channel() {}

    static synchronized void sync(Context c, Row row) throws IOException {
        long id = ensure(c, row);
        ContentResolver cr = c.getContentResolver();
        Map<String, Long> old = new HashMap<>();
        try (Cursor q = cr.query(TvContract.buildPreviewProgramsUriForChannel(id),
                new String[] {PreviewPrograms._ID, PreviewPrograms.COLUMN_INTERNAL_PROVIDER_ID}, null, null, null)) {
            while (q != null && q.moveToNext()) old.put(q.getString(1), q.getLong(0));
        }
        List<Row.Item> items = row.items(c);
        for (int i = 0; i < items.size(); i++) {
            Row.Item item = items.get(i);
            if (!Tiles.file(c, item.pkg).exists()) Tiles.save(c, item.pkg, item.label);
            ContentValues v = new ContentValues();
            v.put(PreviewPrograms.COLUMN_TITLE, item.label);
            v.put(PreviewPrograms.COLUMN_WEIGHT, items.size() - i);
            v.put(PreviewPrograms.COLUMN_POSTER_ART_URI, TileProvider.uri(item).toString());
            v.put(PreviewPrograms.COLUMN_POSTER_ART_ASPECT_RATIO, PreviewPrograms.ASPECT_RATIO_16_9);
            v.put(PreviewPrograms.COLUMN_INTENT_URI, OpenActivity.intent(c, item.pkg).toUri(Intent.URI_INTENT_SCHEME));
            Long program = old.remove(item.pkg);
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
            if (gone.getKey() != null && Row.findAny(c, gone.getKey()) == null) Tiles.file(c, gone.getKey()).delete();
        }
    }

    private static long ensure(Context c, Row row) throws IOException {
        ContentResolver cr = c.getContentResolver();
        ContentValues v = new ContentValues();
        v.put(Channels.COLUMN_DISPLAY_NAME, row.name(c));
        v.put(Channels.COLUMN_APP_LINK_INTENT_URI, new Intent(c, MainActivity.class).toUri(Intent.URI_INTENT_SCHEME));
        long id = row.channelId(c);
        if (id != -1 && cr.update(TvContract.buildChannelUri(id), v, null, null) == 1) return id;
        v.put(Channels.COLUMN_TYPE, Channels.TYPE_PREVIEW);
        Uri uri = cr.insert(Channels.CONTENT_URI, v);
        if (uri == null) throw new IOException("the TV refused the new row");
        id = ContentUris.parseId(uri);
        row.setChannelId(c, id);
        Bitmap logo = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888);
        Drawable icon = c.getDrawable(R.drawable.icon);
        icon.setBounds(0, 0, 160, 160);
        icon.draw(new Canvas(logo));
        try (OutputStream o = cr.openOutputStream(TvContract.buildChannelLogoUri(id))) { logo.compress(Bitmap.CompressFormat.PNG, 100, o); }
        TvContract.requestChannelBrowsable(c, id);
        return id;
    }

    /** Like sync, but with new tiles: the home screen keeps showing the old name of a tile that is only updated. */
    static synchronized void replace(Context c, Row row) throws IOException {
        long id = row.channelId(c);
        if (id == -1) return;
        c.getContentResolver().delete(TvContract.buildPreviewProgramsUriForChannel(id), null, null);
        sync(c, row);
    }

    static synchronized void delete(Context c, Row row) {
        long id = row.channelId(c);
        if (id != -1) c.getContentResolver().delete(TvContract.buildChannelUri(id), null, null);
        row.setChannelId(c, -1);
    }

    static boolean visible(Context c, Row row) {
        long id = row.channelId(c);
        if (id == -1) return false;
        try (Cursor q = c.getContentResolver().query(TvContract.buildChannelUri(id), new String[] {Channels.COLUMN_BROWSABLE}, null, null, null)) {
            return q != null && q.moveToFirst() && q.getInt(0) == 1;
        }
    }
}
