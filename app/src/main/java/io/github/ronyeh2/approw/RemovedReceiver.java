package io.github.ronyeh2.approw;

import android.content.BroadcastReceiver;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.media.tv.TvContract;
import android.media.tv.TvContract.PreviewPrograms;

/** Drops an app from its list when the user removes its tile on the home screen. */
public final class RemovedReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        long id = intent.getLongExtra(TvContract.EXTRA_PREVIEW_PROGRAM_ID, -1);
        if (id == -1) return;
        String pkg = null;
        long channel = -1;
        try (Cursor q = c.getContentResolver().query(ContentUris.withAppendedId(PreviewPrograms.CONTENT_URI, id),
                new String[] {PreviewPrograms.COLUMN_INTERNAL_PROVIDER_ID, PreviewPrograms.COLUMN_BROWSABLE, PreviewPrograms.COLUMN_CHANNEL_ID},
                null, null, null)) {
            if (q != null && q.moveToFirst() && q.getInt(1) == 0) { pkg = q.getString(0); channel = q.getLong(2); }
        }
        if (pkg == null) return;
        (channel == Row.RECENT.channelId(c) ? Row.RECENT : Row.PICKED).remove(c, pkg);
        c.getContentResolver().delete(TvContract.buildPreviewProgramUri(id), null, null);
    }
}
