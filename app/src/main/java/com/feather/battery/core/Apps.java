package com.feather.battery.core;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.provider.Settings;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** 앱 이름·아이콘·종류 */
public final class Apps {
    private static final Map<String, String> LABELS = new HashMap<>();
    private static Set<String> launchable;

    private Apps() {}

    public static synchronized String label(Context c, String pkg) {
        String l = LABELS.get(pkg);
        if (l != null) return l;
        try {
            PackageManager pm = c.getPackageManager();
            l = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception e) {
            l = pkg;
        }
        LABELS.put(pkg, l);
        return l;
    }

    public static Drawable icon(Context c, String pkg) {
        try {
            return c.getPackageManager().getApplicationIcon(pkg);
        } catch (Exception e) {
            return null;
        }
    }

    public static ApplicationInfo info(Context c, String pkg) {
        try {
            return c.getPackageManager().getApplicationInfo(pkg, 0);
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean installed(Context c, String pkg) {
        return info(c, pkg) != null;
    }

    /** 홈 화면에 아이콘이 있는 앱 (사람이 직접 쓰는 앱) */
    public static synchronized boolean launchable(Context c, String pkg) {
        if (launchable == null) {
            launchable = new HashSet<>();
            Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            for (android.content.pm.ResolveInfo r : c.getPackageManager().queryIntentActivities(main, 0)) {
                launchable.add(r.activityInfo.packageName);
            }
        }
        return launchable.contains(pkg);
    }

    public static boolean isSystem(Context c, String pkg) {
        ApplicationInfo ai = info(c, pkg);
        return ai != null && (ai.flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
    }

    /** uid의 대표 패키지 (홈 화면 앱을 먼저 고름) */
    public static String pkgForUid(Context c, int uid) {
        String[] pkgs;
        try {
            pkgs = c.getPackageManager().getPackagesForUid(uid);
        } catch (Exception e) {
            return null;
        }
        if (pkgs == null || pkgs.length == 0) return null;
        if (pkgs.length == 1) return pkgs[0];
        for (String p : pkgs) if (launchable(c, p)) return p;
        return pkgs[0];
    }

    public static int uid(Context c, String pkg) {
        ApplicationInfo ai = info(c, pkg);
        return ai == null ? -1 : ai.uid;
    }

    public static boolean hasPerm(Context c, String pkg, String perm) {
        return c.getPackageManager().checkPermission(perm, pkg) == PackageManager.PERMISSION_GRANTED;
    }

    /** 앱 정보 화면 (배터리 사용 제한·위치 권한을 여기서 바꿈) */
    public static Intent settingsIntent(String pkg) {
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    public static void clearCache() {
        synchronized (Apps.class) {
            launchable = null;
        }
    }
}
