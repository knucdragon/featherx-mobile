package com.feather.battery;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.feather.battery.core.Prefs;

/** 알림의 '괜찮아요': 이 앱은 앞으로 알리지 않음 */
public class ActionReceiver extends BroadcastReceiver {
    public static final String OK = "com.feather.battery.OK";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!OK.equals(intent.getAction())) return;
        String pkg = intent.getStringExtra("pkg");
        if (pkg == null) return;
        String kind = intent.getStringExtra("kind");
        new Prefs(context).addTo("loc".equals(kind) ? Prefs.OK_LOC : Prefs.OK_BAT, pkg);
        context.getSystemService(NotificationManager.class).cancel(intent.getIntExtra("id", 0));
    }
}
