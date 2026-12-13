package com.feather.battery.watch;

import android.content.Context;

import com.feather.battery.core.Apps;
import com.feather.battery.core.Fmt;
import com.feather.battery.core.Perms;
import com.feather.battery.core.Prefs;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 화면에 보여 줄 내용을 한 번에 모음 (화면을 열 때만 읽음) */
public final class Report {
    private static final long MIN = 60_000L;
    private static final long HOUR = 60 * MIN;

    public boolean dump;
    public boolean usage;
    public BatteryStats.Result bs;
    public Map<String, LocOps.Pkg> ops;
    public Map<String, LocReq.Pkg> req;
    public Usage.Window day;
    public Map<String, Long> lastUsed;
    public List<JSONObject> hist;
    public Map<String, Integer> bgHours;
    public double capacity = -1;

    public static Report load(Context c) {
        Report r = new Report();
        r.dump = Perms.dump(c);
        r.usage = Perms.usage(c);
        long now = System.currentTimeMillis();
        r.hist = History.load(c);
        r.bgHours = History.bgHours(r.hist, now - 24 * HOUR);
        if (r.usage) {
            r.day = Usage.read(c, now - 24 * HOUR, now);
            r.lastUsed = Usage.lastUsed(c, 30);
        }
        if (r.dump) {
            r.bs = BatteryStats.read();
            r.ops = LocOps.read();
            // 위치 요청 간격(dumpsys location)은 다른 사용자 권한이 있어야 보여서 읽지 않음 (가볍게)
            if (r.bs != null && r.bs.capacity > 0) r.capacity = r.bs.capacity;
        }
        if (r.capacity <= 0) {
            long cap = new Prefs(c).getLong("capacity", 0);
            if (cap > 0) r.capacity = cap;
        }
        return r;
    }

    /** 마지막으로 연 때 (시각, 30일 동안 없으면 0, 모르면 -1) */
    public long lastUsed(String pkg) {
        if (lastUsed == null) return -1;
        Long t = lastUsed.get(pkg);
        return t == null ? 0 : t;
    }

    public BatteryStats.Uid uidStats(Context c, String pkg) {
        if (bs == null) return null;
        int uid = Apps.uid(c, pkg);
        return uid < 0 ? null : bs.get(uid);
    }

    // ---------------- 배터리 목록 ----------------

    public static final class BatRow {
        public String pkg;
        public String sub;
        public String status;
        public boolean warn;
        double score;
    }

    public List<BatRow> battery(Context c) {
        List<BatRow> out = new ArrayList<>();
        String self = c.getPackageName();
        if (bs != null) {
            Set<String> seen = new HashSet<>();
            boolean anyBg = false;
            for (BatteryStats.Uid u : bs.uids.values()) if (u.mahBg >= 0 || u.mahFgs >= 0) anyBg = true;
            for (BatteryStats.Uid u : bs.uids.values()) {
                if (u.mah < 0.05 && u.wakeMs < MIN && u.jobMs + u.syncMs < MIN && u.alarms < 20 && u.gpsMs < MIN
                        && u.cpuMs < 2 * MIN && u.fgsMs < 10 * MIN) continue;
                String pkg = Apps.pkgForUid(c, u.uid);
                if (pkg == null || pkg.equals(self) || !seen.add(pkg)) continue;
                BatRow r = new BatRow();
                r.pkg = pkg;
                double bg = u.bgMah();
                String main = mainCause(u);
                String fg = Apps.launchable(c, pkg) ? "화면에 띄운 시간 " + Fmt.dur(u.topMs) : "폰 기본 서비스";
                r.sub = main == null ? fg : main + " · " + fg;
                if (bs.hasPower && capacity > 0 && u.mah > 0) {
                    double pct = (anyBg && bg >= 0 ? bg : u.mah) / capacity * 100;
                    r.status = (anyBg && bg >= 0 ? "뒤에서 " : "") + Fmt.pct(pct);
                    r.score = anyBg && bg >= 0 ? bg + 0.1 * u.mah : u.mah;
                    r.warn = pct >= 3;
                } else {
                    long ms = u.wakeMs + u.jobMs + u.syncMs + 2 * u.gpsMs + u.cpuMs + u.fgsMs / 4 + u.alarms * 20_000L;
                    r.status = Fmt.dur(Math.max(u.wakeMs, Math.max(u.jobMs + u.syncMs, Math.max(u.gpsMs, u.cpuMs))));
                    r.score = ms;
                    r.warn = u.wakeMs >= HOUR || u.gpsMs >= 30 * MIN;
                }
                out.add(r);
            }
        } else if (day != null) {
            for (Usage.App a : day.apps.values()) {
                if (a.fgsMs < 10 * MIN || a.pkg.equals(self)) continue;
                BatRow r = new BatRow();
                r.pkg = a.pkg;
                String svc = Reasons.topKey(a.services);
                r.sub = "상주 서비스 '" + svc + "' " + Fmt.dur(a.fgsMs)
                        + (a.fgsOffMs > MIN ? " (화면 꺼진 동안 " + Fmt.dur(a.fgsOffMs) + ")" : "");
                r.status = Fmt.dur(a.fgsOffMs > 0 ? a.fgsOffMs : a.fgsMs);
                r.score = a.fgsOffMs * 2 + a.fgsMs;
                r.warn = a.fgsOffMs >= 2 * HOUR;
                out.add(r);
            }
        }
        out.sort((a, b) -> Double.compare(b.score, a.score));
        return out;
    }

    /** 가장 큰 이유 한 줄 */
    static String mainCause(BatteryStats.Uid u) {
        long[] v = {u.wakeMs, u.jobMs + u.syncMs, u.gpsMs * 2, u.cpuMs, u.fgsMs / 3};
        String[] n = {"폰 깨워 둠 ", "뒤에서 작업 ", "GPS ", "CPU ", "상주 서비스 "};
        long[] raw = {u.wakeMs, u.jobMs + u.syncMs, u.gpsMs, u.cpuMs, u.fgsMs};
        int best = -1;
        for (int i = 0; i < v.length; i++) if (raw[i] >= MIN && (best < 0 || v[i] > v[best])) best = i;
        String s = best < 0 ? null : n[best] + Fmt.dur(raw[best]);
        if (u.alarms >= 100 && (best < 0 || u.alarms * 20_000L > v[best])) s = "알람으로 " + u.alarms + "번 깨움";
        return s;
    }

    // ---------------- 위치 목록 ----------------

    public static final class LocRow {
        public String pkg;
        public String sub;
        public String status;
        public boolean warn;
        int hours;
        long bgMs;
        boolean live;
    }

    public List<LocRow> location(Context c) {
        List<LocRow> out = new ArrayList<>();
        String self = c.getPackageName();
        if (ops != null) {
            Set<String> pkgs = new HashSet<>(bgHours.keySet());
            for (LocOps.Pkg o : ops.values()) {
                if ((o.bgMs >= 0 && o.bgMs < 24 * HOUR) || o.highPower || o.running) pkgs.add(o.pkg);
            }
            for (String pkg : pkgs) {
                if (pkg.equals(self) || pkg.equals("android") || !Apps.installed(c, pkg)) continue;
                LocOps.Pkg o = ops.get(pkg);
                LocReq.Pkg q = req == null ? null : req.get(pkg);
                LocRow r = new LocRow();
                r.pkg = pkg;
                r.hours = bgHours.getOrDefault(pkg, 0);
                r.bgMs = o == null ? -1 : o.bgMs;
                r.live = o != null && (o.highPower || o.running);
                List<String> parts = new ArrayList<>();
                if (r.hours > 0) parts.add("24시간 중 " + r.hours + "개 시간대");
                if (r.bgMs >= 0) parts.add("화면 밖 마지막 " + Fmt.ago(r.bgMs));
                if (q != null && q.nowInterval > 0) parts.add(Fmt.every(q.nowInterval));
                if (o != null) parts.add(o.fine ? "정확한 위치" : "대략적 위치");
                r.sub = String.join(" · ", parts);
                r.status = r.live ? "지금 받는 중" : r.hours > 0 ? r.hours + "시간대" : Fmt.ago(r.bgMs);
                r.warn = r.live || r.hours >= 3;
                out.add(r);
            }
            out.sort((a, b) -> {
                if (a.hours != b.hours) return Integer.compare(b.hours, a.hours);
                if (a.live != b.live) return a.live ? -1 : 1;
                long x = a.bgMs < 0 ? Long.MAX_VALUE : a.bgMs;
                long y = b.bgMs < 0 ? Long.MAX_VALUE : b.bgMs;
                return Long.compare(x, y);
            });
        } else {
            for (android.content.pm.PackageInfo pi : c.getPackageManager().getInstalledPackages(0)) {
                String pkg = pi.packageName;
                if (pkg.equals(self) || !Apps.launchable(c, pkg)) continue;
                if (!Apps.hasPerm(c, pkg, "android.permission.ACCESS_BACKGROUND_LOCATION")) continue;
                LocRow r = new LocRow();
                r.pkg = pkg;
                r.sub = "화면 밖에서도 위치를 볼 수 있어요";
                Usage.App a = day == null ? null : day.get(pkg);
                if (a != null && a.fgsMs > MIN) r.sub += " · 상주 서비스 " + Fmt.dur(a.fgsMs);
                r.status = "항상 허용";
                out.add(r);
            }
            out.sort((a, b) -> Apps.label(c, a.pkg).compareTo(Apps.label(c, b.pkg)));
        }
        return out;
    }

    // ---------------- 배터리 줄어드는 속도 ----------------

    /** 최근 24시간, 시간마다 줄어든 % (알 수 없으면 NaN, 충전 중이면 -1). 마지막 칸이 지금 시간 */
    public double[] drainByHour() {
        double[] out = new double[24];
        java.util.Arrays.fill(out, Double.NaN);
        long now = System.currentTimeMillis();
        long curHour = now / HOUR;
        JSONObject prev = null;
        for (JSONObject r : hist) {
            if (prev != null) {
                int a = prev.optInt("lv", -1);
                int b = r.optInt("lv", -1);
                long t = r.optLong("t");
                int idx = 23 - (int) (curHour - t / HOUR);
                if (idx >= 0 && idx < 24 && a >= 0 && b >= 0) {
                    boolean charging = r.optInt("pl") == 1 || prev.optInt("pl") == 1 || b > a;
                    if (charging) out[idx] = -1;
                    else if (out[idx] != -1) out[idx] = (Double.isNaN(out[idx]) ? 0 : out[idx]) + (a - b);
                }
            }
            prev = r;
        }
        return out;
    }

    /** 충전하지 않은 동안 시간당 평균 몇 % 줄었는지 (모르면 -1) */
    public double drainPerHour() {
        double drop = 0;
        long ms = 0;
        JSONObject prev = null;
        for (JSONObject r : hist) {
            if (prev != null) {
                int a = prev.optInt("lv", -1);
                int b = r.optInt("lv", -1);
                if (a >= 0 && b >= 0 && b <= a && r.optInt("pl") == 0 && prev.optInt("pl") == 0) {
                    drop += a - b;
                    ms += r.optLong("t") - prev.optLong("t");
                }
            }
            prev = r;
        }
        return ms < 2 * HOUR ? -1 : drop / (ms / (double) HOUR);
    }
}
