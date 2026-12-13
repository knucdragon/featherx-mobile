package com.feather.battery;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.feather.battery.watch.Schedule;

/** 재부팅·업데이트 뒤 확인 일정을 다시 걸기 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String a = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) {
            Schedule.apply(context.getApplicationContext());
        }
    }
}
