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
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;
import java.util.concurrent.atomic.AtomicBoolean;

/** Keeps the automatic rows current while the screen is on. Android has no event for "an app was opened". */
public final class AutoService extends Service {
    private static final long EVERY_MS = 3000;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean waiting = new AtomicBoolean();

    private final Runnable check = new Runnable() {
        @Override
        public void run() {
            if (!Auto.active(AutoService.this)) { stopSelf(); return; }
            refresh(false);
            if (getSystemService(PowerManager.class).isInteractive()) handler.postDelayed(this, EVERY_MS);
        }
    };

    private final BroadcastReceiver screenOn = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) { restart(); }
    };

    /** Apps come and go, also when a drive is mounted. */
    private final BroadcastReceiver apps = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_PACKAGE_REMOVED.equals(i.getAction()) && !i.getBooleanExtra(Intent.EXTRA_REPLACING, false)) {
                Auto.forget(c, i.getData().getSchemeSpecificPart());
            }
            refresh(true);
        }
    };

    /** Starts or stops the service, depending on the rows. */
    static void update(Context c) {
        Intent i = new Intent(c, AutoService.class);
        if (Auto.active(c)) c.startForegroundService(i); else c.stopService(i);
    }

    private void refresh(boolean all) {
        if (!all && !waiting.compareAndSet(false, true)) return;
        AppRow.WORK.execute(() -> {
            if (!all) waiting.set(false);
            try {
                if (all) Language.followUpdates(getApplicationContext());
                Auto.refresh(getApplicationContext(), all);
            } catch (Exception e) {
                Log.e("AppRow", "could not update the automatic rows", e);
            }
        });
    }

    @Override
    public void onCreate() {
        super.onCreate();
        String title = Language.wrap(this).getString(R.string.automatic_rows);
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("recent", title, NotificationManager.IMPORTANCE_MIN));
        startForeground(1, new Notification.Builder(this, "recent").setSmallIcon(R.drawable.icon).setContentTitle(title).build());
        registerReceiver(screenOn, new IntentFilter(Intent.ACTION_SCREEN_ON));
        registerReceiver(apps, new IntentFilter(Intent.ACTION_EXTERNAL_APPLICATIONS_AVAILABLE));
        IntentFilter packages = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        packages.addAction(Intent.ACTION_PACKAGE_REMOVED);
        packages.addDataScheme("package");
        registerReceiver(apps, packages);
        refresh(true);
    }

    private void restart() {
        handler.removeCallbacks(check);
        handler.post(check);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        restart();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        unregisterReceiver(screenOn);
        unregisterReceiver(apps);
        handler.removeCallbacks(check);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
