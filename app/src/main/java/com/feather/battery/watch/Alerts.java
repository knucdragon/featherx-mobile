package com.feather.battery.watch;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import com.feather.battery.ActionReceiver;
import com.feather.battery.R;
import com.feather.battery.ui.DetailActivity;

/** 감시 알림 (이유 보기 · 괜찮아요) */
public final class Alerts {
    public static final String CHANNEL = "watch";

    private Alerts() {}

    public static void channels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CHANNEL, "감시 알림", NotificationManager.IMPORTANCE_DEFAULT);
        ch.setDescription("배터리를 많이 쓰거나 위치를 계속 요청하는 앱을 알려 줘요");
        nm.createNotificationChannel(ch);
    }

    public static int id(String kind, String pkg) {
        return ("bat".equals(kind) ? 1000 : 5000) + Math.abs(pkg.hashCode() % 3000);
    }

    public static void battery(Context c, String pkg, String text) {
        post(c, "bat", pkg, "배터리를 많이 쓰는 앱이 있어요", text);
    }

    public static void location(Context c, String pkg, String text) {
        post(c, "loc", pkg, "위치를 계속 요청하는 앱이 있어요", text);
    }

    private static void post(Context c, String kind, String pkg, String title, String text) {
        int id = id(kind, pkg);
        Intent open = new Intent(c, DetailActivity.class).putExtra("pkg", pkg).putExtra("kind", kind)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, id, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Intent ok = new Intent(c, ActionReceiver.class).setAction(ActionReceiver.OK).putExtra("pkg", pkg)
                .putExtra("kind", kind).putExtra("id", id);
        PendingIntent okPi = PendingIntent.getBroadcast(c, id + 1, ok, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_feather)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text + " 눌러서 이유를 확인하세요."))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .addAction(new Notification.Action.Builder(null, "이유 보기", pi).build())
                .addAction(new Notification.Action.Builder(null, "괜찮아요", okPi).build())
                .build();
        try {
            c.getSystemService(NotificationManager.class).notify(id, n);
        } catch (SecurityException ignored) {
            // 알림 권한 없음
        }
    }
}
