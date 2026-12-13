package com.feather.battery.watch;

import android.app.WallpaperManager;
import android.app.admin.DevicePolicyManager;
import android.app.usage.StorageStats;
import android.app.usage.StorageStatsManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Process;
import android.os.storage.StorageManager;
import android.provider.Settings;
import android.provider.Telephony;
import android.telecom.TelecomManager;
import android.view.inputmethod.InputMethodInfo;
import android.view.inputmethod.InputMethodManager;

import com.feather.battery.core.Apps;
import com.feather.battery.core.Fmt;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 정리하면 좋은 앱 고르기 (최근 7일 기록 + 마지막으로 연 때).
 * 지우기 권장: 30일 넘게 안 열었는데 뒤에서 배터리·위치를 씀.
 * 주의: 자주 쓰지만 일주일에 여러 날 뒤에서 배터리·위치를 많이 씀.
 * 안 쓰는 앱: 30일 넘게 안 열었음.
 * 키보드·홈 화면·기본 문자/전화·접근성·기기 관리자·배경화면처럼 열지 않아도 쓰는 앱은 뺌.
 */
public final class Advice {
    public static final int DELETE = 0, WATCH = 1, UNUSED = 2;
    private static final long DAY = 86_400_000L;

    private Advice() {}

    public static final class Item {
        public String pkg;
        public int tier;
        public boolean system;
        public final List<String> why = new ArrayList<>();
        public long idleDays = -1;
        public long bytes = -1;
        double rank;
    }

    public static List<Item> build(Context c) {
        List<Item> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        Map<String, Long> last = Usage.lastUsed(c, 90);
        JSONObject all = Daily.load(c);
        Map<String, Stats.App> week = Stats.apps(all, Daily.lastKeys(7));
        Set<String> skip = alwaysUsed(c);
        PackageManager pm = c.getPackageManager();
        String self = c.getPackageName();
        StorageStatsManager ssm = c.getSystemService(StorageStatsManager.class);
        for (PackageInfo pi : pm.getInstalledPackages(0)) {
            String pkg = pi.packageName;
            if (pkg.equals(self) || skip.contains(pkg) || !Apps.launchable(c, pkg)) continue;
            ApplicationInfo ai = pi.applicationInfo;
            if (ai == null || !ai.enabled) continue;
            boolean system = (ai.flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0;
            long age = now - pi.firstInstallTime;
            Long lu = last.get(pkg);
            boolean seen = lu != null && lu > 0;
            // 사용 기록은 90일치만 물어봄: 그 안에 없으면 90일 넘게 안 씀
            long idle = seen ? now - lu : Math.min(age, 90 * DAY);
            long idleDays = idle / DAY;
            Stats.App w = week.get(pkg);
            int bgDays = w == null ? 0 : w.bgDays;
            int locHours = w == null ? 0 : w.locHours;
            long fgsOff = w == null ? 0 : w.fgsOffMs;
            boolean always = Apps.hasPerm(c, pkg, "android.permission.ACCESS_BACKGROUND_LOCATION");
            boolean longIdle = idleDays >= 30 && age >= 30 * DAY;
            Item it = new Item();
            it.pkg = pkg;
            it.system = system;
            it.idleDays = idleDays;
            String idleText = seen ? idleDays + "일 동안 열지 않았어요"
                    : age > 90 * DAY ? "90일 넘게 연 기록이 없어요" : "설치하고 " + idleDays + "일 동안 연 기록이 없어요";
            if (longIdle && !system && (bgDays >= 1 || locHours >= 1 || always || fgsOff >= 30 * 60_000L)) {
                it.tier = DELETE;
                it.why.add(idleText);
                if (bgDays >= 1) it.why.add("그런데도 지난 7일 중 " + bgDays + "일 뒤에서 배터리를 썼어요" + brief(w));
                if (locHours >= 1) it.why.add("화면 밖에서 위치를 " + locHours + "개 시간대에 확인했어요");
                if (always) it.why.add("위치 권한이 '항상 허용'이에요");
                it.rank = bgDays * 2 + locHours / 4.0 + idleDays / 30.0 + (always ? 1 : 0);
            } else if (!longIdle && (bgDays >= 3 || locHours >= 12)) {
                it.tier = WATCH;
                if (bgDays >= 3) it.why.add("지난 7일 중 " + bgDays + "일 화면 밖에서 배터리를 많이 썼어요" + brief(w));
                if (locHours >= 12) it.why.add("지난 7일 동안 화면 밖에서 위치를 " + locHours + "개 시간대에 확인했어요");
                it.why.add(system ? "폰 기본 앱이라 지울 수 없어요. 배터리 사용을 '제한'으로 바꾸는 걸 권해요"
                        : "자주 쓰는 앱이면 지우는 대신 배터리 '제한'이나 위치 '앱 사용 중에만 허용'을 권해요");
                it.rank = bgDays * 2 + locHours / 4.0;
            } else if (longIdle && !system) {
                it.tier = UNUSED;
                it.why.add(idleText);
                it.rank = idleDays / 30.0;
            } else {
                continue;
            }
            if (!system && ssm != null) {
                try {
                    StorageStats s = ssm.queryStatsForPackage(StorageManager.UUID_DEFAULT, pkg, Process.myUserHandle());
                    it.bytes = s.getAppBytes() + s.getDataBytes() + s.getCacheBytes();
                    if (it.tier != WATCH && it.bytes > 100L * 1024 * 1024) it.why.add("저장 공간 " + Fmt.bytes(it.bytes) + "를 차지해요");
                    if (it.tier == UNUSED) it.rank += it.bytes / 1e9;
                } catch (Exception ignored) {
                    // 크기를 못 읽어도 괜찮음
                }
            }
            out.add(it);
        }
        out.sort((a, b) -> a.tier != b.tier ? Integer.compare(a.tier, b.tier) : Double.compare(b.rank, a.rank));
        return out;
    }

    private static String brief(Stats.App w) {
        if (w == null) return "";
        String b = Stats.brief(w);
        return b.isEmpty() ? "" : " (" + b + ")";
    }

    /** 열지 않아도 쓰는 앱 (빼야 함) */
    static Set<String> alwaysUsed(Context c) {
        Set<String> s = new HashSet<>();
        PackageManager pm = c.getPackageManager();
        try {
            ResolveInfo home = pm.resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0);
            if (home != null && home.activityInfo != null) s.add(home.activityInfo.packageName);
        } catch (Exception ignored) {
        }
        try {
            InputMethodManager im = c.getSystemService(InputMethodManager.class);
            for (InputMethodInfo i : im.getEnabledInputMethodList()) s.add(i.getPackageName());
        } catch (Exception ignored) {
        }
        try {
            String sms = Telephony.Sms.getDefaultSmsPackage(c);
            if (sms != null) s.add(sms);
        } catch (Exception ignored) {
        }
        try {
            TelecomManager tm = c.getSystemService(TelecomManager.class);
            if (tm != null && tm.getDefaultDialerPackage() != null) s.add(tm.getDefaultDialerPackage());
        } catch (Exception ignored) {
        }
        for (String key : new String[]{Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, "enabled_notification_listeners"}) {
            try {
                String v = Settings.Secure.getString(c.getContentResolver(), key);
                if (v == null) continue;
                for (String part : v.split(":")) {
                    ComponentName cn = ComponentName.unflattenFromString(part);
                    if (cn != null) s.add(cn.getPackageName());
                }
            } catch (Exception ignored) {
            }
        }
        try {
            DevicePolicyManager dpm = c.getSystemService(DevicePolicyManager.class);
            List<ComponentName> admins = dpm == null ? null : dpm.getActiveAdmins();
            if (admins != null) for (ComponentName cn : admins) s.add(cn.getPackageName());
        } catch (Exception ignored) {
        }
        try {
            WallpaperManager wm = WallpaperManager.getInstance(c);
            if (wm.getWallpaperInfo() != null) s.add(wm.getWallpaperInfo().getPackageName());
        } catch (Exception ignored) {
        }
        return s;
    }
}
