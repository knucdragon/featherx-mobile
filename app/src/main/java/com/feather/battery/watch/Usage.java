package com.feather.battery.watch;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.os.PowerManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 사용 정보(시스템 사용 기록)로 본 앱 상태: 화면에 띄워 쓴 시간, 상주 서비스(알림창에 떠 있는 서비스)를
 * 켜 둔 시간과 그 서비스 이름, 화면이 꺼져 있던 시간. 사용 정보 접근 권한만 있으면 됨.
 */
public final class Usage {
    private static final int RESUMED = 1;
    private static final int PAUSED = 2;
    private static final int STOPPED = 23;
    private static final int SCREEN_ON = 15;
    private static final int SCREEN_OFF = 16;
    private static final int FGS_START = 19;
    private static final int FGS_STOP = 20;

    public static final class App {
        public String pkg;
        public long visibleMs;
        public long fgsMs;
        /** 화면이 꺼져 있는 동안 상주 서비스를 켜 둔 시간 */
        public long fgsOffMs;
        /** 상주 서비스 이름 → 켜 둔 시간 */
        public final Map<String, Long> services = new LinkedHashMap<>();
    }

    public static final class Window {
        public long from;
        public long to;
        public long screenOffMs;
        public final Map<String, App> apps = new HashMap<>();

        public App get(String pkg) {
            return apps.get(pkg);
        }

        public long visible(String pkg) {
            App a = apps.get(pkg);
            return a == null ? 0 : a.visibleMs;
        }
    }

    private Usage() {}

    public static Window read(Context c, long from, long to) {
        Window w = new Window();
        w.from = from;
        w.to = to;
        UsageStatsManager um = c.getSystemService(UsageStatsManager.class);
        UsageEvents ev;
        try {
            ev = um.queryEvents(from, to);
        } catch (Exception e) {
            return w;
        }
        if (ev == null) return w;
        Map<String, Long> actStart = new HashMap<>();
        Map<String, Integer> actOpen = new HashMap<>();
        Map<String, Long> fgsStart = new HashMap<>();
        List<long[]> off = new ArrayList<>();
        Map<String, List<long[]>> fgsSpans = new HashMap<>();
        Boolean screenOn = null;
        long offStart = -1;
        UsageEvents.Event e = new UsageEvents.Event();
        while (ev.hasNextEvent()) {
            ev.getNextEvent(e);
            String pkg = e.getPackageName();
            long t = e.getTimeStamp();
            switch (e.getEventType()) {
                case RESUMED: {
                    int n = actOpen.getOrDefault(pkg, 0);
                    if (n == 0) actStart.put(pkg, t);
                    actOpen.put(pkg, n + 1);
                    break;
                }
                case PAUSED:
                case STOPPED: {
                    int n = actOpen.getOrDefault(pkg, 0);
                    if (e.getEventType() == STOPPED && n == 0) break;
                    Long s = actStart.get(pkg);
                    if (n <= 1) {
                        long start = s == null ? from : s;
                        app(w, pkg).visibleMs += Math.max(0, t - start);
                        actOpen.put(pkg, 0);
                        actStart.remove(pkg);
                    } else {
                        actOpen.put(pkg, n - 1);
                    }
                    break;
                }
                case FGS_START: {
                    String k = pkg + "/" + e.getClassName();
                    if (!fgsStart.containsKey(k)) fgsStart.put(k, t);
                    break;
                }
                case FGS_STOP: {
                    String k = pkg + "/" + e.getClassName();
                    Long s = fgsStart.remove(k);
                    span(fgsSpans, k, s == null ? from : s, t);
                    break;
                }
                case SCREEN_OFF:
                    if (screenOn == null && offStart < 0) screenOn = true;
                    if (offStart < 0) offStart = t;
                    screenOn = false;
                    break;
                case SCREEN_ON:
                    if (screenOn == null) {
                        // 기록 시작 때 화면이 꺼져 있었음
                        offStart = from;
                    }
                    if (offStart >= 0) off.add(new long[]{offStart, t});
                    offStart = -1;
                    screenOn = true;
                    break;
                default:
                    break;
            }
        }
        for (Map.Entry<String, Long> a : actStart.entrySet()) {
            if (actOpen.getOrDefault(a.getKey(), 0) > 0) app(w, a.getKey()).visibleMs += Math.max(0, to - a.getValue());
        }
        for (Map.Entry<String, Long> f : fgsStart.entrySet()) span(fgsSpans, f.getKey(), f.getValue(), to);
        if (offStart >= 0) off.add(new long[]{offStart, to});
        if (screenOn == null) {
            // 이 시간 동안 화면이 한 번도 안 바뀜: 지금 상태로 판단
            PowerManager pm = c.getSystemService(PowerManager.class);
            if (pm != null && !pm.isInteractive()) off.add(new long[]{from, to});
        }
        for (long[] o : off) w.screenOffMs += Math.max(0, o[1] - o[0]);
        for (Map.Entry<String, List<long[]>> f : fgsSpans.entrySet()) {
            String k = f.getKey();
            int slash = k.indexOf('/');
            String pkg = k.substring(0, slash);
            String cls = k.substring(slash + 1);
            App a = app(w, pkg);
            for (long[] s : f.getValue()) {
                long len = Math.max(0, s[1] - s[0]);
                a.fgsMs += len;
                a.services.merge(shortName(cls), len, Long::sum);
                for (long[] o : off) {
                    long x = Math.max(s[0], o[0]);
                    long y = Math.min(s[1], o[1]);
                    if (y > x) a.fgsOffMs += y - x;
                }
            }
        }
        return w;
    }

    private static void span(Map<String, List<long[]>> m, String k, long a, long b) {
        if (b <= a) return;
        m.computeIfAbsent(k, x -> new ArrayList<>()).add(new long[]{a, b});
    }

    private static App app(Window w, String pkg) {
        App a = w.apps.get(pkg);
        if (a == null) {
            a = new App();
            a.pkg = pkg;
            w.apps.put(pkg, a);
        }
        return a;
    }

    /** "com.x.tracking.LocationService" → "LocationService" */
    public static String shortName(String cls) {
        if (cls == null) return "";
        int i = cls.lastIndexOf('.');
        return i >= 0 ? cls.substring(i + 1) : cls;
    }

    /** 앱을 마지막으로 화면에 띄운 때 (모르면 0) */
    public static Map<String, Long> lastUsed(Context c, long days) {
        Map<String, Long> out = new HashMap<>();
        UsageStatsManager um = c.getSystemService(UsageStatsManager.class);
        long now = System.currentTimeMillis();
        try {
            Map<String, UsageStats> m = um.queryAndAggregateUsageStats(now - days * 86_400_000L, now);
            if (m == null) return out;
            for (Map.Entry<String, UsageStats> e : m.entrySet()) {
                UsageStats s = e.getValue();
                long t = Math.max(s.getLastTimeVisible(), s.getLastTimeUsed());
                if (t > 0) out.put(e.getKey(), t);
            }
        } catch (Exception ignored) {
        }
        return out;
    }
}
