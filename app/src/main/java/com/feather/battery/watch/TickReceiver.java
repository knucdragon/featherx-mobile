package com.feather.battery.watch;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 10분 간격일 때 알람으로 깨어나 확인 */
public class TickReceiver extends BroadcastReceiver {
    public static final String TICK = "com.feather.battery.TICK";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!TICK.equals(intent.getAction())) return;
        Context c = context.getApplicationContext();
        PendingResult pr = goAsync();
        new Thread(() -> {
            try {
                if (Schedule.minutes(c) < 15) Schedule.next(c);
                Monitor.tick(c, false);
            } finally {
                pr.finish();
            }
        }, "tick").start();
    }
}
