package io.github.ronyeh2.approw;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Starts the automatic rows after a reboot or an update, and follows a change of the TV's language. */
public final class StartReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        if (!Intent.ACTION_LOCALE_CHANGED.equals(intent.getAction()) && Auto.active(c)) AutoService.update(c);
        PendingResult pending = goAsync();
        AppRow.WORK.execute(() -> {
            Language.follow(c);
            pending.finish();
        });
    }
}
