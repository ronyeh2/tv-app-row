package io.github.ronyeh2.approw;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Restarts the recent row after a reboot or an update of this app. */
public final class StartReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        if (Recent.on(c) && Recent.allowed(c)) c.startForegroundService(new Intent(c, RecentService.class));
    }
}
