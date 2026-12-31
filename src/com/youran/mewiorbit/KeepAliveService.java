package com.youran.mewiorbit;
import android.app.*;
import android.content.*;
import android.net.wifi.WifiManager;
import android.os.*;
public class KeepAliveService extends Service {
    static final String CHANNEL = "mewi-orbit-keepalive";
    PowerManager.WakeLock wakeLock;
    WifiManager.WifiLock wifiLock;
    @Override public void onCreate() {
        super.onCreate();
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Mewi Orbit 后台保活",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("智能体在后台继续干活时常驻显示");
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
        try {
            PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MewiOrbit:KeepAlive");
                wakeLock.setReferenceCounted(false);
                wakeLock.acquire();
            }
        } catch (Throwable ignored) {}
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
            if (wm != null) {
                wifiLock = wm.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "MewiOrbit:KeepAlive");
                wifiLock.setReferenceCounted(false);
                wifiLock.acquire();
            }
        } catch (Throwable ignored) {}
    }
    Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(this, 1, open, flags);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        return b.setContentTitle("Mewi Orbit 后台保活中")
                .setContentText("智能体、终端和部署程序在后台继续运行，点这里回到应用")
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentIntent(pi)
                .setOngoing(true)
                .setShowWhen(false)
                .build();
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        try { startForeground(74931, buildNotification()); } catch (Throwable ignored) {}
        return START_STICKY;
    }
    @Override public void onTaskRemoved(Intent rootIntent) {
        // 用户划掉最近任务时，若保活开关还开着，尝试把前台服务拉回来
        try {
            boolean on = getSharedPreferences("mewi-orbit", MODE_PRIVATE).getBoolean("keepAlive", false);
            if (on) {
                Intent i = new Intent(this, KeepAliveService.class);
                if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
            }
        } catch (Throwable ignored) {}
        super.onTaskRemoved(rootIntent);
    }
    @Override public void onDestroy() {
        try { if (wakeLock != null && wakeLock.isHeld()) wakeLock.release(); } catch (Throwable ignored) {}
        try { if (wifiLock != null && wifiLock.isHeld()) wifiLock.release(); } catch (Throwable ignored) {}
        try { stopForeground(true); } catch (Throwable ignored) {}
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
