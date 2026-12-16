package es.edu.neonlauncher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/** Servicio ligero que vuelve a poner Neon delante al encender la radio o despertar la pantalla. */
public class KeepService extends Service {
    private final Handler h = new Handler(Looper.getMainLooper());

    private final BroadcastReceiver wake = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { bringFront(c, 1500); }
    };

    static boolean enabled(Context c) {
        return Notifier.prefs(c).getBoolean("autoOpen", true);
    }

    static void start(Context c) {
        if (!enabled(c)) return;
        Intent s = new Intent(c, KeepService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(s); else c.startService(s);
        } catch (Exception ignored) { }
    }

    static void bringFront(final Context c, long delay) {
        if (!enabled(c)) return;
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override public void run() {
                try {
                    Intent i = new Intent(c, MainActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
                    c.startActivity(i);
                } catch (Exception ignored) { }
            }
        }, delay);
    }

    @Override public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel("neon", "Neon Launcher", NotificationManager.IMPORTANCE_MIN);
            ch.setShowBadge(false);
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(ch);
        }
        Notification.Builder nb = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "neon") : new Notification.Builder(this);
        Notification n = nb.setContentTitle("Neon Launcher")
                .setContentText("Listo para abrirse al encender")
                .setSmallIcon(android.R.drawable.star_on)
                .setOngoing(true)
                .build();
        startForeground(7, n);
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_USER_PRESENT);
        registerReceiver(wake, f);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (!enabled(this)) { stopSelf(); return START_NOT_STICKY; }
        return START_STICKY;
    }

    @Override public void onDestroy() {
        try { unregisterReceiver(wake); } catch (Exception ignored) { }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent i) { return null; }
}
