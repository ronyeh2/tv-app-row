package io.github.ronyeh2.approw;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;

/** Keeps the recent row current while the screen is on. Android has no event for "an app was opened". */
public final class RecentService extends Service {
    private static final long EVERY_MS = 3000;
    private HandlerThread thread;
    private Handler handler;

    private final Runnable check = new Runnable() {
        @Override
        public void run() {
            if (!Recent.on(RecentService.this) || !Recent.allowed(RecentService.this)) { stopSelf(); return; }
            try {
                if (Recent.update(RecentService.this)) Channel.sync(RecentService.this, Row.RECENT);
            } catch (Exception e) {
                Log.e("AppRow", "could not update the recent row", e);
            }
            if (getSystemService(PowerManager.class).isInteractive()) handler.postDelayed(this, EVERY_MS);
        }
    };

    private final BroadcastReceiver screenOn = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) { restart(); }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("recent", getString(R.string.recent_row_name), NotificationManager.IMPORTANCE_MIN));
        startForeground(1, new Notification.Builder(this, "recent").setSmallIcon(R.drawable.icon)
                .setContentTitle(getString(R.string.recent_row_name)).build());
        thread = new HandlerThread("recent");
        thread.start();
        handler = new Handler(thread.getLooper());
        registerReceiver(screenOn, new IntentFilter(Intent.ACTION_SCREEN_ON));
    }

    private void restart() {
        handler.removeCallbacks(check);
        handler.post(check);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        if (!Recent.on(this) || !Recent.allowed(this)) { stopSelf(); return START_NOT_STICKY; }
        restart();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        unregisterReceiver(screenOn);
        handler.removeCallbacks(check);
        thread.quitSafely();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
