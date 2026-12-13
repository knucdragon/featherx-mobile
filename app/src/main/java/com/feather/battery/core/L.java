package com.feather.battery.core;

import android.util.Log;

/** 공통 로그. 자동 시험이 이 태그로 결과("T …")를 읽음. */
public final class L {
    public static final String TAG = "FeatherBattery";

    private L() {}

    public static void i(String msg) {
        Log.i(TAG, msg);
    }

    public static void w(String msg, Throwable t) {
        Log.w(TAG, msg, t);
    }
}
