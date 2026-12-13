package com.feather.battery.watch;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/** 하루·주간 통계 계산 (Daily 기록을 읽어 화면용으로 정리) */
public final class Stats {
    private static final long MIN = 60_000L;

    private Stats() {}

    public static final class App {
        public String pkg;
        /** 배터리 사용 합 (b 배열과 같은 칸) */
        public final double[] sum = new double[History.VIS + 1];
        public double score;
        /** 뒤에서 눈에 띄게 쓴 날 수 */
        public int bgDays;
        /** 상주 서비스: 켠 시간, 화면 꺼진 동안 켠 시간 */
        public long fgsMs, fgsOffMs;
        /** 화면 밖 위치 확인 시간대 수, 그런 날 수 */
        public int locHours, locDays;
    }

    public static final class Day {
        public String key;
        public boolean has;
        public int drop;
        public long battMs, chgMs, offMs;
        public int charged, alerts;
        public final double[] hours = new double[24];

        /** 충전 안 할 때 시간당 % (모르면 -1) */
        public double rate() {
            return battMs < 30 * MIN ? -1 : drop / (battMs / 3_600_000.0);
        }
    }

    public static Day day(JSONObject all, String key) {
        Day d = new Day();
        d.key = key;
        java.util.Arrays.fill(d.hours, Double.NaN);
        JSONObject o = all.optJSONObject(key);
        if (o == null) return d;
        d.has = true;
        d.drop = o.optInt("drop");
        d.battMs = o.optLong("batt");
        d.chgMs = o.optLong("chg");
        d.offMs = o.optLong("off");
        d.charged = o.optInt("charged");
        d.alerts = o.optInt("alerts");
        JSONArray h = o.optJSONArray("h");
        if (h != null) {
            for (int i = 0; i < 24 && i < h.length(); i++) {
                double v = h.optDouble(i, 0);
                d.hours[i] = v;
            }
        }
        return d;
    }

    /** keys 날짜들의 앱별 합 */
    public static Map<String, App> apps(JSONObject all, List<String> keys) {
        Map<String, App> out = new HashMap<>();
        for (String k : keys) {
            JSONObject o = all.optJSONObject(k);
            if (o == null) continue;
            JSONObject b = o.optJSONObject("b");
            if (b != null) {
                Iterator<String> it = b.keys();
                while (it.hasNext()) {
                    String pkg = it.next();
                    JSONArray v = b.optJSONArray(pkg);
                    if (v == null) continue;
                    App a = get(out, pkg);
                    for (int i = 0; i < a.sum.length && i < v.length(); i++) a.sum[i] += v.optDouble(i);
                    double bgMs = v.optDouble(History.WAKE) + v.optDouble(History.JOB) + 2 * v.optDouble(History.GPS) + v.optDouble(History.CPU);
                    if (bgMs >= 20 * MIN && v.optDouble(History.VIS) < 15 * MIN) a.bgDays++;
                }
            }
            JSONObject f = o.optJSONObject("f");
            if (f != null) {
                Iterator<String> it = f.keys();
                while (it.hasNext()) {
                    String pkg = it.next();
                    JSONArray v = f.optJSONArray(pkg);
                    if (v == null) continue;
                    App a = get(out, pkg);
                    a.fgsMs += v.optLong(0);
                    a.fgsOffMs += v.optLong(1);
                    if (b == null && v.optLong(1) >= 60 * MIN) a.bgDays++;
                }
            }
            JSONObject l = o.optJSONObject("l");
            if (l != null) {
                Iterator<String> it = l.keys();
                while (it.hasNext()) {
                    String pkg = it.next();
                    int bits = Integer.bitCount(l.optInt(pkg));
                    if (bits == 0) continue;
                    App a = get(out, pkg);
                    a.locHours += bits;
                    a.locDays++;
                }
            }
        }
        for (App a : out.values()) {
            JSONArray tmp = new JSONArray();
            for (double x : a.sum) tmp.put(x);
            a.score = Daily.score(tmp) + a.fgsOffMs / 2.0;
        }
        return out;
    }

    private static App get(Map<String, App> m, String pkg) {
        App a = m.get(pkg);
        if (a == null) {
            a = new App();
            a.pkg = pkg;
            m.put(pkg, a);
        }
        return a;
    }

    public static List<App> topBattery(Map<String, App> apps, String self, int n) {
        List<App> l = new ArrayList<>();
        for (App a : apps.values()) if (!a.pkg.equals(self) && a.score >= 5 * MIN) l.add(a);
        l.sort((x, y) -> Double.compare(y.score, x.score));
        return l.size() > n ? l.subList(0, n) : l;
    }

    public static List<App> topLocation(Map<String, App> apps, String self, int n) {
        List<App> l = new ArrayList<>();
        for (App a : apps.values()) if (!a.pkg.equals(self) && a.locHours > 0) l.add(a);
        l.sort((x, y) -> Integer.compare(y.locHours, x.locHours));
        return l.size() > n ? l.subList(0, n) : l;
    }

    /** 앱 사용 요약 한 줄 */
    public static String brief(App a) {
        List<String> parts = new ArrayList<>();
        long wake = (long) a.sum[History.WAKE];
        long job = (long) a.sum[History.JOB];
        long gps = (long) a.sum[History.GPS];
        long cpu = (long) a.sum[History.CPU];
        if (wake >= MIN) parts.add("폰 깨워 둠 " + com.feather.battery.core.Fmt.dur(wake));
        if (job >= MIN) parts.add("뒤에서 작업 " + com.feather.battery.core.Fmt.dur(job));
        if (gps >= MIN) parts.add("GPS " + com.feather.battery.core.Fmt.dur(gps));
        if (cpu >= 2 * MIN) parts.add("CPU " + com.feather.battery.core.Fmt.dur(cpu));
        if (a.sum[History.ALARM] >= 20) parts.add("알람 " + (int) a.sum[History.ALARM] + "번");
        if (parts.isEmpty() && a.fgsOffMs >= MIN) parts.add("화면 꺼진 동안 상주 서비스 " + com.feather.battery.core.Fmt.dur(a.fgsOffMs));
        if (parts.isEmpty() && a.fgsMs >= MIN) parts.add("상주 서비스 " + com.feather.battery.core.Fmt.dur(a.fgsMs));
        if (parts.size() > 2) parts = parts.subList(0, 2);
        return String.join(" · ", parts);
    }

    /** 오래된 날 → 최근 날 순서의 7일 */
    public static List<String> week() {
        List<String> k = Daily.lastKeys(7);
        Collections.reverse(k);
        return k;
    }
}
