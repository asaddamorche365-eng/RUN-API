package com.zcode.app;

import android.app.*;
import android.content.*;
import android.net.wifi.WifiManager;
import android.os.*;

// Foreground service: keeps the network and CPU alive while the app is in the background
public class RunService extends Service {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock wake;
    private WifiManager.WifiLock wifi;
    private final Runnable tick = new Runnable() {
        public void run() {
            NotificationManager m = getSystemService(NotificationManager.class);
            if (Runner.running) {
                m.notify(1, note(Runner.status, true));
                ui.postDelayed(this, 2000);
                return;
            }
            stopForeground(STOP_FOREGROUND_REMOVE);
            m.notify(2, note(Runner.status, false));
            stopSelf();
        }
    };

    private Notification note(String text, boolean ongoing) {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, RunActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "run").setSmallIcon(android.R.drawable.stat_notify_sync).setContentTitle("MEMOO")
                .setContentText(text).setContentIntent(open).setOnlyAlertOnce(true).setOngoing(ongoing).build();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("run", "Agent run", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, note("Start hocche...", true));
        if (wake == null) {
            wake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "memoo:run");
            wake.acquire(6 * 3600000L);
            wifi = ((WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE))
                    .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "memoo:run");
            wifi.acquire();
        }
        Runner.start(this);
        ui.removeCallbacks(tick);
        ui.post(tick);
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        ui.removeCallbacks(tick);
        if (wake != null && wake.isHeld()) wake.release();
        if (wifi != null && wifi.isHeld()) wifi.release();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
