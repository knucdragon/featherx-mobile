package com.feather.battery;

import android.app.Application;

import com.feather.battery.watch.Alerts;
import com.feather.battery.watch.Schedule;

public class App extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        Alerts.channels(this);
        Schedule.apply(this);
    }
}
