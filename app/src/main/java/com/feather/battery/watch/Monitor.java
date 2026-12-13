package com.feather.battery.watch;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.SystemClock;

import com.feather.battery.core.Apps;
import com.feather.battery.core.Fmt;
import com.feather.battery.core.L;
import com.feather.battery.core.Perms;
import com.feather.battery.core.Prefs;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 한 번 확인하기. 시스템이 이미 모아 둔 기록을 읽어 지난번보다 늘어난 양만 남기고 바로 끝냄.
 * 알림 기준은 확인 간격과 상관없이 '최근 1시간 동안 쓴 양'으로 같게 판단함.
 */
public final class Monitor {
    private static final long MIN = 60_000L;
    private static final long HOUR = 60 * MIN;
    private static final Object LOCK = new Object();

    private Monitor() {}

    public static final class Summary {
        public boolean dump;
        public int batteryApps;
        public int locationApps;
        public int alerts;
        public long tookMs;
    }

    public static final class Level {
        public int level = -1;
        public boolean plugged;
    }

    public static Level level(Context c) {
        Level l = new Level();
        Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b == null) return l;
        int lv = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int sc = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        if (lv >= 0 && sc > 0) l.level = Math.round(lv * 100f / sc);
        l.plugged = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
        return l;
    }

    /** @param manual 사람이 '지금 확인'을 누른 경우 (너무 잦은 확인 건너뛰기를 하지 않음) */
    public static Summary tick(Context c, boolean manual) {
        synchronized (LOCK) {
            long t0 = SystemClock.elapsedRealtime();
            Prefs p = new Prefs(c);
            long now = System.currentTimeMillis();
            long last = p.getLong("last_tick", 0);
            if (!manual && last > 0 && now - last < 4 * MIN && now >= last) return null;
            long elapsed = last > 0 && now > last ? Math.min(now - last, 6 * HOUR) : HOUR;
            Summary s = new Summary();
            JSONObject rec = new JSONObject();
            try {
                Level lv = level(c);
                rec.put("t", now);
                rec.put("el", elapsed);
                rec.put("lv", lv.level);
                rec.put("pl", lv.plugged ? 1 : 0);
                Usage.Window w = Perms.usage(c) ? Usage.read(c, now - elapsed, now) : null;
                if (w != null) {
                    rec.put("off", w.screenOffMs);
                    JSONObject u = new JSONObject();
                    for (Usage.App a : w.apps.values()) {
                        if (a.fgsMs < MIN) continue;
                        u.put(a.pkg, new JSONArray(new long[]{a.fgsMs, a.fgsOffMs, a.visibleMs}));
                    }
                    if (u.length() > 0) rec.put("u", u);
                }
                s.dump = Perms.dump(c);
                if (s.dump) {
                    BatteryStats.Result bs = BatteryStats.read();
                    if (bs != null) s.batteryApps = batteryDelta(c, p, bs, w, rec, now);
                    Map<String, LocOps.Pkg> ops = LocOps.read();
                    if (ops != null) {
                        JSONObject l = new JSONObject();
                        for (LocOps.Pkg op : ops.values()) {
                            boolean bg = op.bgMs >= 0 && op.bgMs <= elapsed + 5 * MIN;
                            if (!bg && !op.highPower) continue;
                            l.put(op.pkg, new JSONArray(new int[]{bg ? 1 : 0, op.fine ? 1 : 0, op.highPower ? 1 : 0}));
                        }
                        if (l.length() > 0) rec.put("l", l);
                        s.locationApps = l.length();
                    }
                }
                List<JSONObject> before = History.load(c);
                JSONObject prev = before.isEmpty() ? null : before.get(before.size() - 1);
                History.append(c, rec);
                p.putLong("last_tick", now);
                s.alerts = evaluate(c, p, now, lv.plugged);
                Daily.add(c, prev, rec, s.alerts);
            } catch (Exception e) {
                L.w("tick", e);
            }
            s.tookMs = SystemClock.elapsedRealtime() - t0;
            p.putLong("last_took", s.tookMs);
            L.i("tick dump=" + s.dump + " bat=" + s.batteryApps + " loc=" + s.locationApps + " alerts=" + s.alerts + " took=" + s.tookMs);
            return s;
        }
    }

    /** 지난 확인 뒤 앱별로 늘어난 양을 기록에 넣음. 충전으로 시스템 기록이 새로 시작됐으면 지금 값을 그대로 씀 */
    private static int batteryDelta(Context c, Prefs p, BatteryStats.Result bs, Usage.Window w, JSONObject rec, long now) throws Exception {
        JSONObject prev = History.snapshot(c);
        JSONObject snap = new JSONObject();
        snap.put("t", now);
        if (bs.capacity > 0) p.putLong("capacity", Math.round(bs.capacity));
        JSONObject b = new JSONObject();
        Map<String, double[]> byPkg = new HashMap<>();
        for (BatteryStats.Uid u : bs.uids.values()) {
            double[] cur = {Math.max(0, u.mah), u.wakeMs, u.jobMs + u.syncMs, u.alarms, u.gpsMs, u.cpuMs,
                    u.mobileBytes + u.wifiBytes, u.fgsMs};
            snap.put(String.valueOf(u.uid), new JSONArray(cur));
            if (prev == null) continue;
            JSONArray pv = prev.optJSONArray(String.valueOf(u.uid));
            double[] d = new double[History.VIS + 1];
            boolean reset = false;
            boolean any = false;
            for (int i = 0; i < cur.length; i++) {
                double old = pv == null ? 0 : pv.optDouble(i, 0);
                d[i] = cur[i] - old;
                if (d[i] < -0.001) reset = true;
            }
            if (reset) System.arraycopy(cur, 0, d, 0, cur.length);
            for (int i = 0; i < cur.length; i++) if (d[i] > 0.0001) any = true;
            if (!any) continue;
            String pkg = Apps.pkgForUid(c, u.uid);
            if (pkg == null) continue;
            double[] acc = byPkg.computeIfAbsent(pkg, k -> new double[History.VIS + 1]);
            for (int i = 0; i < cur.length; i++) acc[i] += Math.max(0, d[i]);
        }
        for (Map.Entry<String, double[]> e : byPkg.entrySet()) {
            double[] v = e.getValue();
            v[History.VIS] = w == null ? 0 : w.visible(e.getKey());
            // 작은 값은 버려서 기록을 가볍게
            if (v[History.WAKE] < 5000 && v[History.JOB] < 5000 && v[History.ALARM] < 1 && v[History.GPS] < 5000
                    && v[History.CPU] < 10000 && v[History.MAH] < 0.5 && v[History.FGS] < MIN) continue;
            JSONArray a = new JSONArray();
            for (double x : v) a.put(Math.round(x * 100) / 100.0);
            b.put(e.getKey(), a);
        }
        if (b.length() > 0) rec.put("b", b);
        History.saveSnapshot(c, snap);
        return b.length();
    }

    /** 알림 보내기 판단. 보낸 알림 수를 돌려줌 */
    static int evaluate(Context c, Prefs p, long now, boolean plugged) {
        if (!p.bool(Prefs.ALERTS, true) || !Perms.notifications(c)) return 0;
        if (plugged) return 0;
        List<JSONObject> recs = History.load(c);
        int sent = 0;
        String self = c.getPackageName();
        Set<String> okBat = p.set(Prefs.OK_BAT);
        Set<String> okLoc = p.set(Prefs.OK_LOC);
        long hourAgo = now - HOUR - 5 * MIN;
        double cap = p.getLong("capacity", 0);
        // 1) 배터리: 최근 1시간 동안 화면에 거의 안 띄웠는데 뒤에서 많이 쓴 앱
        if (History.covered(recs, hourAgo) >= 45 * MIN) {
            Map<String, double[]> sums = History.sumBattery(recs, hourAgo);
            for (Map.Entry<String, double[]> e : sums.entrySet()) {
                String pkg = e.getKey();
                if (pkg.equals(self) || okBat.contains(pkg) || !Apps.launchable(c, pkg)) continue;
                double[] v = e.getValue();
                if (v[History.VIS] >= 3 * MIN) continue;
                List<String> why = new ArrayList<>();
                if (v[History.WAKE] >= 20 * MIN) why.add("폰을 " + Fmt.dur((long) v[History.WAKE]) + " 깨워 둠");
                if (v[History.JOB] >= 20 * MIN) why.add("뒤에서 작업 " + Fmt.dur((long) v[History.JOB]));
                if (v[History.ALARM] >= 60) why.add("알람으로 " + (int) v[History.ALARM] + "번 깨움");
                if (v[History.GPS] >= 10 * MIN) why.add("GPS " + Fmt.dur((long) v[History.GPS]));
                if (v[History.CPU] >= 10 * MIN) why.add("CPU " + Fmt.dur((long) v[History.CPU]));
                if (cap > 0 && v[History.MAH] / cap * 100 >= 2) why.add("배터리 약 " + Fmt.pct(v[History.MAH] / cap * 100));
                if (why.isEmpty() || !p.once("bat_" + pkg, 12 * HOUR)) continue;
                Alerts.battery(c, pkg, Apps.label(c, pkg) + " 앱이 지난 1시간 동안 화면 밖에서 " + String.join(", ", why) + ".");
                sent++;
            }
        }
        // 1-1) 기본 감시: 화면이 꺼진 동안 상주 서비스를 오래 켜 둔 앱
        if (!Perms.dump(c)) {
            Map<String, long[]> fgs = new HashMap<>();
            for (JSONObject r : recs) {
                if (r.optLong("t") <= hourAgo) continue;
                JSONObject u = r.optJSONObject("u");
                if (u == null) continue;
                Iterator<String> it = u.keys();
                while (it.hasNext()) {
                    String pkg = it.next();
                    JSONArray a = u.optJSONArray(pkg);
                    if (a == null) continue;
                    long[] acc = fgs.computeIfAbsent(pkg, k -> new long[3]);
                    for (int i = 0; i < 3; i++) acc[i] += a.optLong(i);
                }
            }
            for (Map.Entry<String, long[]> e : fgs.entrySet()) {
                String pkg = e.getKey();
                long[] v = e.getValue();
                if (pkg.equals(self) || okBat.contains(pkg) || !Apps.launchable(c, pkg)) continue;
                if (v[1] < 40 * MIN || v[2] >= 3 * MIN || !p.once("bat_" + pkg, 12 * HOUR)) continue;
                Alerts.battery(c, pkg, Apps.label(c, pkg) + " 앱이 화면이 꺼진 동안 상주 서비스를 " + Fmt.dur(v[1]) + " 켜 뒀어요.");
                sent++;
            }
        }
        // 2) 위치: 3시간 연속(시간대마다) 화면 밖에서 위치를 확인한 앱, 또는 고정밀 위치를 계속 받는 앱
        long curHour = now / HOUR;
        Map<String, Set<Long>> hours = new HashMap<>();
        Map<String, Integer> hp = new HashMap<>();
        for (JSONObject r : recs) {
            long t = r.optLong("t");
            JSONObject l = r.optJSONObject("l");
            if (l == null) continue;
            Iterator<String> it = l.keys();
            while (it.hasNext()) {
                String pkg = it.next();
                JSONArray a = l.optJSONArray(pkg);
                if (a == null) continue;
                if (a.optInt(History.L_BG) == 1 && t / HOUR >= curHour - 2) {
                    hours.computeIfAbsent(pkg, k -> new HashSet<>()).add(t / HOUR);
                }
                if (a.optInt(History.L_HP) == 1 && t > now - HOUR - 5 * MIN) hp.merge(pkg, 1, Integer::sum);
            }
        }
        Set<String> cand = new HashSet<>();
        for (Map.Entry<String, Set<Long>> e : hours.entrySet()) if (e.getValue().size() >= 3) cand.add(e.getKey());
        for (Map.Entry<String, Integer> e : hp.entrySet()) if (e.getValue() >= 2) cand.add(e.getKey());
        if (!cand.isEmpty()) {
            Usage.Window w3 = Perms.usage(c) ? Usage.read(c, now - 3 * HOUR, now) : null;
            for (String pkg : cand) {
                if (pkg.equals(self) || okLoc.contains(pkg) || !Apps.launchable(c, pkg)) continue;
                if (w3 != null && w3.visible(pkg) >= 5 * MIN) continue;
                if (!p.once("loc_" + pkg, 12 * HOUR)) continue;
                boolean three = hours.containsKey(pkg) && hours.get(pkg).size() >= 3;
                Alerts.location(c, pkg, Apps.label(c, pkg) + (three ? " 앱이 3시간째 화면 밖에서 위치를 확인하고 있어요."
                        : " 앱이 화면 밖에서 배터리를 많이 쓰는 정확한 위치를 계속 받고 있어요."));
                sent++;
            }
        }
        return sent;
    }
}
