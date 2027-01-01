package io.github.ronyeh2.approw;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Restarts the recent row after a reboot or an update, and follows a change of the TV's language. */
public final class StartReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        if (!Intent.ACTION_LOCALE_CHANGED.equals(intent.getAction())) {
            if (Recent.on(c) && Recent.allowed(c)) c.startForegroundService(new Intent(c, RecentService.class));
            return;
        }
        PendingResult pending = goAsync();
        new Thread(() -> {
            Language.follow(c);
            pending.finish();
        }).start();
    }
}
