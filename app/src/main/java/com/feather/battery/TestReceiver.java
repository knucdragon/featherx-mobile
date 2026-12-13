package com.feather.battery;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.feather.battery.adb.PairingService;
import com.feather.battery.core.Apps;
import com.feather.battery.core.Dumper;
import com.feather.battery.core.L;
import com.feather.battery.core.Perms;
import com.feather.battery.watch.Alerts;
import com.feather.battery.watch.BatteryStats;
import com.feather.battery.watch.History;
import com.feather.battery.watch.LocOps;
import com.feather.battery.watch.LocReq;
import com.feather.battery.watch.Monitor;
import com.feather.battery.watch.Reasons;
import com.feather.battery.watch.Report;
import com.feather.battery.watch.Schedule;

import java.util.List;
import java.util.Map;

/**
 * 자동 시험 전용. android.permission.DUMP를 가진 셸(adb)만 보낼 수 있음 (매니페스트에서 막음).
 * 결과는 "T …" 로그로 남김.
 */
public class TestReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Context c = context.getApplicationContext();
        String cmd = intent.getStringExtra("cmd");
        String pkg = intent.getStringExtra("pkg");
        PendingResult pr = goAsync();
        new Thread(() -> {
            try {
                run(c, cmd == null ? "" : cmd, pkg, intent);
            } catch (Throwable t) {
                L.w("test " + cmd, t);
                t("ERR " + cmd + " " + t);
            } finally {
                pr.finish();
            }
        }, "test").start();
    }

    private static void t(String s) {
        // 로그 한 줄 길이 제한 때문에 나눠 씀
        for (int i = 0; i < s.length(); i += 3000) L.i("T " + s.substring(i, Math.min(s.length(), i + 3000)));
    }

    private static void run(Context c, String cmd, String pkg, Intent in) throws Exception {
        switch (cmd) {
            case "perm":
                t("perm usage=" + Perms.usage(c) + " dump=" + Perms.dump(c) + " noti=" + Perms.notifications(c));
                break;
            case "tick": {
                Monitor.Summary s = Monitor.tick(c, true);
                t("tick " + (s == null ? "skip" : "dump=" + s.dump + " bat=" + s.batteryApps + " loc=" + s.locationApps
                        + " alerts=" + s.alerts + " took=" + s.tookMs));
                break;
            }
            case "bat": {
                long t0 = System.currentTimeMillis();
                String raw = Dumper.dump("batterystats", "--charged");
                long t1 = System.currentTimeMillis();
                BatteryStats.Result r = raw == null ? null : BatteryStats.parse(raw);
                long t2 = System.currentTimeMillis();
                if (r == null) {
                    t("bat null");
                    break;
                }
                t("bat bytes=" + raw.length() + " dumpMs=" + (t1 - t0) + " parseMs=" + (t2 - t1) + " lines=" + r.lines
                        + " uids=" + r.uids.size() + " power=" + r.hasPower + " cap=" + r.capacity);
                if (pkg != null) {
                    int uid = Apps.uid(c, pkg);
                    BatteryStats.Uid u = r.get(uid);
                    if (u == null) {
                        t("bat " + pkg + " none uid=" + uid);
                    } else {
                        t("bat " + pkg + " mah=" + u.mah + " bg=" + u.bgMah() + " comp=" + u.comp + " wake=" + u.wakeMs
                                + " wl=" + (u.wakelocks.isEmpty() ? "-" : u.wakelocks.get(0).name + ":" + u.wakelocks.get(0).ms)
                                + " job=" + u.jobMs + " alarms=" + u.alarms + " gps=" + u.gpsMs + " cpu=" + u.cpuMs
                                + " net=" + (u.mobileBytes + u.wifiBytes) + " fgs=" + u.fgsMs + " top=" + u.topMs);
                        for (String[] x : Reasons.batteryCauses(u, null)) t("bat cause " + x[0] + " | " + x[1]);
                    }
                    // 형식 확인용: 이 앱 단락 앞부분 원문
                    String key = uidName(uid);
                    int at = raw.indexOf("\n  " + key + ":");
                    if (at >= 0) t("bat raw " + raw.substring(at, Math.min(raw.length(), at + 1500)).replace('\n', '|'));
                    int pw = raw.indexOf("UID " + key + ":");
                    if (pw >= 0) t("bat rawpower " + raw.substring(pw, Math.min(raw.length(), pw + 400)).replace('\n', '|'));
                }
                int cap = raw.indexOf("Capacity:");
                if (cap >= 0) t("bat rawcap " + raw.substring(Math.max(0, cap - 60), Math.min(raw.length(), cap + 200)).replace('\n', '|'));
                break;
            }
            case "loc": {
                long t0 = System.currentTimeMillis();
                String raw = Dumper.dump("appops");
                String raw2 = Dumper.dump("location");
                long t1 = System.currentTimeMillis();
                if (raw == null || raw2 == null) {
                    t("loc null appops=" + (raw != null) + " location=" + (raw2 != null));
                    break;
                }
                Map<String, LocOps.Pkg> ops = LocOps.parse(raw);
                Map<String, LocReq.Pkg> req = LocReq.parse(raw2);
                t("loc bytes=" + raw.length() + "/" + raw2.length() + " dumpMs=" + (t1 - t0) + " ops=" + ops.size() + " req=" + req.size());
                t("loc rawhead " + raw2.substring(0, Math.min(400, raw2.length())).replace('\n', '|'));
                if (pkg != null) {
                    LocOps.Pkg o = ops.get(pkg);
                    LocReq.Pkg q = req.get(pkg);
                    t("loc " + pkg + " op=" + (o == null ? "-" : "last=" + o.lastMs + " bg=" + o.bgMs + "/" + o.bgState + " fine=" + o.fine
                            + " proxied=" + o.proxied + " running=" + o.running + " hp=" + o.highPower + " hpDur=" + o.highPowerDur + " tags=" + o.tags)
                            + " req=" + (q == null ? "-" : "now=" + q.nowInterval + "/" + q.nowQuality + " bg=" + q.nowBg + " min=" + q.minInterval
                            + " active=" + q.activeMs + " fg=" + q.fgMs + " n=" + q.locations + " prov=" + q.providers));
                    int at = raw.indexOf("Package " + pkg);
                    if (at >= 0) t("loc rawops " + raw.substring(at, Math.min(raw.length(), at + 1500)).replace('\n', '|'));
                    int at2 = raw2.indexOf(pkg);
                    while (at2 >= 0) {
                        int ls = raw2.lastIndexOf('\n', at2) + 1;
                        int le = raw2.indexOf('\n', at2);
                        t("loc rawreq " + raw2.substring(ls, le < 0 ? raw2.length() : le));
                        at2 = raw2.indexOf(pkg, le < 0 ? raw2.length() : le);
                    }
                }
                int ag = raw2.indexOf("Historical Aggregate");
                if (ag >= 0) t("loc rawagg " + raw2.substring(ag, Math.min(raw2.length(), ag + 1500)).replace('\n', '|'));
                break;
            }
            case "why": {
                Report r = Report.load(c);
                LocOps.Pkg o = r.ops == null ? null : r.ops.get(pkg);
                LocReq.Pkg q = r.req == null ? null : r.req.get(pkg);
                List<String> ev = Reasons.locationEvidence(c, pkg, o, q, r.uidStats(c, pkg), r.day == null ? null : r.day.get(pkg),
                        r.lastUsed(pkg), r.bgHours.getOrDefault(pkg, 0));
                t("why loc " + String.join(" | ", ev));
                t("why verdict " + Reasons.locationVerdict(c, pkg, o, r.lastUsed(pkg), r.bgHours.getOrDefault(pkg, 0),
                        Apps.hasPerm(c, pkg, "android.permission.ACCESS_BACKGROUND_LOCATION")));
                t("why common " + Reasons.commonLocationReason(c, pkg));
                t("why bat " + Reasons.batteryVerdict(r.uidStats(c, pkg), r.capacity, r.day == null ? null : r.day.get(pkg)));
                StringBuilder b = new StringBuilder();
                for (Report.BatRow x : r.battery(c)) b.append(x.pkg).append('=').append(x.status).append(" / ");
                t("why batlist " + b);
                StringBuilder l = new StringBuilder();
                for (Report.LocRow x : r.location(c)) l.append(x.pkg).append('=').append(x.status).append(" ").append(x.sub).append(" / ");
                t("why loclist " + l);
                break;
            }
            case "meaning":
                for (String s : new String[]{"*job*/com.x/.sync.UploadWorker", "probe:UploadWorker", "*walarm*:com.x.ACTION_REFRESH",
                        "NlpWakeLock", "GCM_CONN_ALARM", "LocationTrackingService", "AudioMix", "*job*/com.x/androidx.work.impl.background.systemjob.SystemJobService"}) {
                    t("meaning " + s + " -> " + Reasons.meaning(s) + " / " + Reasons.shortName(s));
                }
                break;
            case "alert":
                Alerts.battery(c, pkg, Apps.label(c, pkg) + " 앱이 지난 1시간 동안 화면 밖에서 폰을 25분 깨워 둠, GPS 12분.");
                Alerts.location(c, pkg, Apps.label(c, pkg) + " 앱이 3시간째 화면 밖에서 위치를 확인하고 있어요.");
                t("alert posted");
                break;
            case "interval": {
                int m = in.getIntExtra("min", 60);
                Schedule.set(c, m);
                android.app.job.JobScheduler js = c.getSystemService(android.app.job.JobScheduler.class);
                android.app.job.JobInfo j = js.getPendingJob(7);
                t("interval " + m + " job=" + (j == null ? "none" : j.getIntervalMillis() / 60000 + "m"));
                break;
            }
            case "demo": {
                // 화면 확인용 (시험 전용): 지난 7일 기록을 그럴듯하게 채움. pkg = 위치·배터리를 많이 쓴 것으로 만들 앱
                History.clear(c);
                com.feather.battery.watch.Daily.clear(c);
                long now = System.currentTimeMillis();
                long start = now - 7 * 86_400_000L;
                int lv = 100;
                org.json.JSONObject prev = null;
                java.util.Random rnd = new java.util.Random(7);
                for (long t = start; t <= now; t += 3_600_000L) {
                    org.json.JSONObject rec = new org.json.JSONObject();
                    rec.put("t", t);
                    rec.put("el", 3_600_000L);
                    java.util.Calendar cal = java.util.Calendar.getInstance();
                    cal.setTimeInMillis(t);
                    int h = cal.get(java.util.Calendar.HOUR_OF_DAY);
                    boolean charging = h >= 1 && h <= 4;
                    if (charging) lv = Math.min(100, lv + 22);
                    else lv = Math.max(4, lv - (h >= 8 && h <= 22 ? 3 + rnd.nextInt(5) : 1 + rnd.nextInt(2)));
                    rec.put("lv", lv);
                    rec.put("pl", charging ? 1 : 0);
                    rec.put("off", h < 7 ? 3_600_000L : 1_800_000L);
                    if (pkg != null && !charging) {
                        org.json.JSONObject b = new org.json.JSONObject();
                        b.put(pkg, new org.json.JSONArray(new double[]{8, 1_500_000, 600_000, 12, 900_000, 120_000, 2_000_000, 3_000_000, 0}));
                        b.put("com.google.android.gms", new org.json.JSONArray(new double[]{3, 400_000, 300_000, 30, 60_000, 200_000, 5_000_000, 0, 0}));
                        rec.put("b", b);
                        if (h % 2 == 0) {
                            org.json.JSONObject l = new org.json.JSONObject();
                            l.put(pkg, new org.json.JSONArray(new int[]{1, 1, 0}));
                            rec.put("l", l);
                        }
                    }
                    com.feather.battery.watch.Daily.add(c, prev, rec, h == 15 ? 1 : 0);
                    if (t > now - History.KEEP) History.append(c, rec);
                    prev = rec;
                }
                t("demo done");
                break;
            }
            case "advice": {
                StringBuilder b = new StringBuilder();
                for (com.feather.battery.watch.Advice.Item it : com.feather.battery.watch.Advice.build(c)) {
                    b.append(it.tier).append(':').append(it.pkg).append(' ').append(String.join("/", it.why)).append(" | ");
                }
                t("advice " + b);
                break;
            }
            case "stats": {
                org.json.JSONObject all = com.feather.battery.watch.Daily.load(c);
                com.feather.battery.watch.Stats.Day d = com.feather.battery.watch.Stats.day(all,
                        com.feather.battery.watch.Daily.key(System.currentTimeMillis()));
                t("stats days=" + all.length() + " today=" + d.has + " drop=" + d.drop + " rate=" + d.rate() + " chg=" + d.chgMs
                        + " bytes=" + all.toString().length());
                break;
            }
            case "pair": {
                // 무선 디버깅 페어링 시험: 화면의 6자리 코드를 알림 입력 대신 넘겨줌
                String code = in.getStringExtra("code");
                if (code == null) {
                    c.startForegroundService(new Intent(c, PairingService.class).setAction(PairingService.ACTION_START));
                    t("pair started");
                } else {
                    c.startForegroundService(new Intent(c, PairingService.class).setAction(PairingService.ACTION_CODE)
                            .putExtra(PairingService.EXTRA_TEST_CODE, code));
                    t("pair code sent");
                }
                break;
            }
            case "pairstate":
                t("pairstate " + PairingService.state + " dump=" + Perms.dump(c) + " usage=" + Perms.usage(c));
                break;
            default:
                t("unknown " + cmd);
        }
    }

    private static String uidName(int uid) {
        int user = uid / 100000;
        int app = uid % 100000 - 10000;
        return "u" + user + "a" + app;
    }
}
