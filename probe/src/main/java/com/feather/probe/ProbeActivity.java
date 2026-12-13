package com.feather.probe;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

public class ProbeActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        startForegroundService(new Intent(this, TrackingService.class));
        finish();
    }
}
