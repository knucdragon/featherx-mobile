package com.feather.probe;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;

/** 뒤에서 1초마다 GPS 위치를 받고, 깨우기 잠금을 잡아 둠 (시험용) */
public class TrackingService extends Service {
    private LocationManager lm;
    private PowerManager.WakeLock wl;
    private final LocationListener listener = l -> Log.i("FeatherProbe", "fix " + l.getLatitude());

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("p", "probe", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "p").setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle("위치 추적 중").build();
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
        wl = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "probe:UploadWorker");
        wl.acquire(10 * 60_000L);
        lm = getSystemService(LocationManager.class);
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, listener, Looper.getMainLooper());
            Log.i("FeatherProbe", "requested gps");
        } catch (SecurityException e) {
            Log.w("FeatherProbe", "no permission", e);
        }
        new Handler(Looper.getMainLooper()).postDelayed(() -> stopSelf(), 10 * 60_000L);
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        if (lm != null) lm.removeUpdates(listener);
        if (wl != null && wl.isHeld()) wl.release();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
