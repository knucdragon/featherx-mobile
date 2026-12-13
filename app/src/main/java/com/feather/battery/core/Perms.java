package com.feather.battery.core;

import android.Manifest;
import android.app.AppOpsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Process;
import android.provider.Settings;

/** 권한 상태 */
public final class Perms {
    private Perms() {}

    /** 사용 정보 접근 (기본 감시에 필요) */
    public static boolean usage(Context c) {
        AppOpsManager ao = c.getSystemService(AppOpsManager.class);
        return ao != null && ao.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(),
                c.getPackageName()) == AppOpsManager.MODE_ALLOWED;
    }

    /**
     * 시스템 기록 읽기 권한 (정밀 감시). 배터리·권한 기록은 DUMP와 '사용 정보' 권한을 둘 다 봐서
     * 둘 다 받아야 함 (무선 디버깅 연결 때 함께 받음)
     */
    public static boolean dump(Context c) {
        return c.checkSelfPermission("android.permission.DUMP") == PackageManager.PERMISSION_GRANTED
                && c.checkSelfPermission("android.permission.PACKAGE_USAGE_STATS") == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean notifications(Context c) {
        return Build.VERSION.SDK_INT < 33
                || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    public static Intent usageIntent(Context c) {
        return new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:" + c.getPackageName()));
    }

    public static boolean developerOptions(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1;
    }

    public static boolean isSamsung() {
        return "samsung".equalsIgnoreCase(Build.MANUFACTURER);
    }
}
