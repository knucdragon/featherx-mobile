package com.feather.battery.ui;

import android.content.Intent;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;

import com.feather.battery.core.Apps;
import com.feather.battery.core.Fmt;
import com.feather.battery.core.Prefs;
import com.feather.battery.watch.Alerts;
import com.feather.battery.watch.BatteryStats;
import com.feather.battery.watch.LocOps;
import com.feather.battery.watch.LocReq;
import com.feather.battery.watch.Reasons;
import com.feather.battery.watch.Report;
import com.feather.battery.watch.Usage;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 앱 하나: 왜 배터리를 썼는지, 왜 위치를 요청하는지 (근거와 쉬운 풀이) */
public class DetailActivity extends Screen {
    private String pkg;
    private String kind;
    private Report report;

    @Override
    protected void onCreate(android.os.Bundle b) {
        pkg = getIntent().getStringExtra("pkg");
        kind = getIntent().getStringExtra("kind");
        super.onCreate(b);
        if (pkg == null) {
            finish();
            return;
        }
        // 알림에서 왔으면 알림을 지움
        getSystemService(android.app.NotificationManager.class).cancel(Alerts.id("bat", pkg));
        getSystemService(android.app.NotificationManager.class).cancel(Alerts.id("loc", pkg));
    }

    @Override
    protected String screenTitle() {
        return pkg == null ? "" : Apps.label(this, pkg);
    }

    @Override
    protected String screenSub() {
        if (pkg == null) return null;
        return Apps.isSystem(this, pkg) ? "폰 기본 앱 · " + pkg : pkg;
    }

    @Override
    protected boolean plainTitle() {
        return true;
    }

    @Override
    protected void load() {
        report = Report.load(this);
    }

    @Override
    protected void render() {
        if ("loc".equals(kind)) {
            locationSection();
            batterySection();
        } else {
            batterySection();
            locationSection();
        }
        actions();
    }

    private void batterySection() {
        BatteryStats.Uid u = report.uidStats(this, pkg);
        Usage.App use = report.day == null ? null : report.day.get(pkg);
        LinearLayout c = Ui.card(this);
        c.addView(section("🔋", Ui.ACCENT_SOFT, "왜 배터리를 썼나요?", report.dump ? "마지막 충전 이후" : "최근 24시간"));
        if (report.dump && u != null) {
            List<String> sum = new ArrayList<>();
            if (report.bs != null && report.bs.hasPower && report.capacity > 0 && u.mah > 0) {
                sum.add("배터리 약 " + Fmt.pct(u.mah / report.capacity * 100));
                double bg = u.bgMah();
                if (bg >= 0) sum.add("그중 뒤에서 " + Fmt.pct(bg / report.capacity * 100));
            }
            sum.add("화면에 띄워 쓴 시간 " + Fmt.dur(u.topMs));
            c.addView(Ui.text(this, String.join(" · ", sum), 15, Ui.TEXT, true));
            // 무엇에 썼는지 (전력 항목)
            double total = 0;
            for (Map.Entry<String, Double> e : u.comp.entrySet()) if (Reasons.component(e.getKey()) != null) total += e.getValue();
            if (total > 0) {
                c.addView(Ui.gap(this, 8));
                c.addView(Ui.text(this, "무엇에 썼나요", 13, Ui.FAINT, true));
                List<Map.Entry<String, Double>> comps = new ArrayList<>(u.comp.entrySet());
                comps.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
                int shown = 0;
                for (Map.Entry<String, Double> e : comps) {
                    String name = Reasons.component(e.getKey());
                    if (name == null || e.getValue() / total < 0.03 || shown >= 5) continue;
                    shown++;
                    LinearLayout r = Ui.row(this);
                    r.addView(Ui.text(this, name, 14, Ui.TEXT, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                    r.addView(Ui.text(this, Math.round(e.getValue() / total * 100) + "%", 14, Ui.SUB, true));
                    c.addView(r);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 8));
                    android.view.View bar = Ui.bar(this, e.getValue() / total, Ui.ACCENT);
                    lp.topMargin = Ui.dp(this, 4);
                    lp.bottomMargin = Ui.dp(this, 8);
                    bar.setLayoutParams(lp);
                    c.addView(bar);
                }
            }
        }
        List<String[]> causes = Reasons.batteryCauses(report.dump ? u : null, use);
        if (!causes.isEmpty()) {
            c.addView(Ui.gap(this, 6));
            c.addView(Ui.text(this, "이렇게 썼어요", 13, Ui.FAINT, true));
            for (String[] x : causes) c.addView(Ui.feature(this, x[0], x[1]));
        }
        if (report.dump && u != null) {
            List<String> work = topWork(u);
            if (!work.isEmpty()) {
                c.addView(Ui.gap(this, 8));
                c.addView(Ui.text(this, "오래 돈 작업 (앱 안의 기술 이름 → 쉬운 풀이)", 13, Ui.FAINT, true));
                for (String w : work) c.addView(Ui.text(this, "· " + w, 13, Ui.SUB, false));
            }
        } else if (report.dump) {
            c.addView(Ui.text(this, "마지막 충전 이후 눈에 띄게 쓴 기록이 없어요.", 14, Ui.SUB, false));
        }
        if (use != null && !use.services.isEmpty()) {
            c.addView(Ui.gap(this, 8));
            c.addView(Ui.text(this, "최근 24시간 켜 둔 상주 서비스 (알림창에 떠 있는 서비스)", 13, Ui.FAINT, true));
            int n = 0;
            for (Map.Entry<String, Long> e : use.services.entrySet()) {
                if (n++ >= 4) break;
                String m = Reasons.meaning(e.getKey());
                c.addView(Ui.text(this, "· " + e.getKey() + (m != null ? " (" + m + ")" : "") + " " + Fmt.dur(e.getValue()), 13, Ui.SUB, false));
            }
            if (use.fgsOffMs > 60_000) c.addView(Ui.text(this, "  그중 화면이 꺼진 동안 " + Fmt.dur(use.fgsOffMs), 13, Ui.SUB, false));
        }
        String verdict = Reasons.batteryVerdict(report.dump ? u : null, report.capacity, use);
        c.addView(Ui.box(this, verdict, Ui.ACCENT_SOFT, Ui.ACCENT));
        root.addView(c);
    }

    /** 오래 돈 작업 이름들 (깨우기 잠금·예약 작업·동기화·알람) */
    private List<String> topWork(BatteryStats.Uid u) {
        List<String> out = new ArrayList<>();
        List<BatteryStats.Named> all = new ArrayList<>();
        all.addAll(u.wakelocks);
        all.addAll(u.jobs);
        all.addAll(u.syncs);
        all.sort((a, b) -> Long.compare(b.ms, a.ms));
        for (BatteryStats.Named n : all) {
            if (out.size() >= 5 || n.ms < 30_000) break;
            String m = Reasons.meaning(n.name);
            out.add(Reasons.shortName(n.name) + (m != null ? " → " + m : "") + " · " + Fmt.dur(n.ms)
                    + (n.count > 0 ? " (" + n.count + "번)" : ""));
        }
        for (BatteryStats.Named a : u.alarmList) {
            if (out.size() >= 7 || a.count < 10) break;
            String m = Reasons.meaning(a.name);
            out.add("알람 " + Reasons.shortName(a.name) + (m != null ? " → " + m : "") + " · " + a.count + "번 깨움");
        }
        return out;
    }

    private void locationSection() {
        boolean has = Apps.hasPerm(this, pkg, "android.permission.ACCESS_FINE_LOCATION")
                || Apps.hasPerm(this, pkg, "android.permission.ACCESS_COARSE_LOCATION");
        boolean always = Apps.hasPerm(this, pkg, "android.permission.ACCESS_BACKGROUND_LOCATION");
        LocOps.Pkg op = report.ops == null ? null : report.ops.get(pkg);
        LocReq.Pkg rq = report.req == null ? null : report.req.get(pkg);
        int hours = report.bgHours.getOrDefault(pkg, 0);
        LinearLayout c = Ui.card(this);
        c.addView(section("📍", Ui.BAD_SOFT, "왜 위치를 요청하나요?", report.dump ? "시스템 위치 기록 기준" : null));
        if (!has && op == null && rq == null) {
            c.addView(Ui.text(this, "이 앱은 위치 권한이 없어요.", 15, Ui.SUB, false));
            root.addView(c);
            return;
        }
        if (!report.dump) {
            c.addView(Ui.text(this, always ? "위치가 '항상 허용'이라 화면 밖에서도 위치를 볼 수 있어요." : "앱을 쓰는 동안만 위치를 볼 수 있어요.",
                    15, Ui.TEXT, false));
            c.addView(Ui.box(this, "정밀 감시를 켜면 실제로 언제·얼마나 자주·왜 요청했는지 볼 수 있어요.", Ui.GRAY_SOFT, Ui.SUB));
        } else {
            BatteryStats.Uid u = report.uidStats(this, pkg);
            Usage.App use = report.day == null ? null : report.day.get(pkg);
            List<String> ev = Reasons.locationEvidence(this, pkg, op, rq, u, use, lastUsed(), hours);
            c.addView(Ui.text(this, "확인된 사실", 13, Ui.FAINT, true));
            if (ev.isEmpty()) c.addView(Ui.text(this, "최근 위치를 확인한 기록이 없어요.", 14, Ui.SUB, false));
            for (String e : ev) c.addView(Ui.text(this, "· " + e, 14, Ui.TEXT, false));
        }
        String common = Reasons.commonLocationReason(this, pkg);
        if (common != null) {
            c.addView(Ui.gap(this, 8));
            c.addView(Ui.text(this, "이런 앱은 보통", 13, Ui.FAINT, true));
            c.addView(Ui.text(this, common + ".", 14, Ui.TEXT, false));
        }
        String verdict = Reasons.locationVerdict(this, pkg, op, lastUsed(), hours, always);
        boolean bad = verdict.contains("바꾸");
        c.addView(Ui.box(this, verdict, bad ? Ui.WARN_SOFT : Ui.OK_SOFT, bad ? Ui.WARN : Ui.OK));
        root.addView(c);
    }

    /** 마지막으로 연 때. 화면이 없는 앱(시스템 서비스)은 '연다'는 게 없어서 모름(-1)으로 둠 */
    private long lastUsed() {
        return Apps.launchable(this, pkg) ? report.lastUsed(pkg) : -1;
    }

    private void actions() {
        Prefs p = new Prefs(this);
        LinearLayout c = Ui.card(this);
        c.addView(section("🛠️", Ui.GRAY_SOFT, "바꾸기", "앱 정보 화면에서 바꿔요"));
        Button b = Ui.button(this, "배터리 사용 제한하기", true);
        b.setOnClickListener(v -> {
            open();
            Ui.toast(this, "'배터리'를 누르고 '제한'을 고르세요");
        });
        c.addView(b);
        boolean has = Apps.hasPerm(this, pkg, "android.permission.ACCESS_FINE_LOCATION")
                || Apps.hasPerm(this, pkg, "android.permission.ACCESS_COARSE_LOCATION");
        if (has) {
            Button l = Ui.button(this, "위치 권한 바꾸기", false);
            l.setOnClickListener(v -> {
                open();
                Ui.toast(this, "'권한' → '위치' → '앱 사용 중에만 허용'을 고르세요");
            });
            c.addView(l);
        }
        c.addView(Ui.text(this, "배터리 '제한': 앱을 열 때만 돌아가요. 메신저·알람 앱은 알림이 늦을 수 있어요.\n"
                + "위치 '앱 사용 중에만 허용': 앱을 쓸 때만 위치를 볼 수 있어요.", 13, Ui.SUB, false));
        c.addView(Ui.gap(this, 6));
        c.addView(Ui.switchRow(this, "이 앱 배터리 알림 받기", null, !p.set(Prefs.OK_BAT).contains(pkg), (x, on) -> {
            if (on) p.removeFrom(Prefs.OK_BAT, pkg);
            else p.addTo(Prefs.OK_BAT, pkg);
        }));
        c.addView(Ui.switchRow(this, "이 앱 위치 알림 받기", null, !p.set(Prefs.OK_LOC).contains(pkg), (x, on) -> {
            if (on) p.removeFrom(Prefs.OK_LOC, pkg);
            else p.addTo(Prefs.OK_LOC, pkg);
        }));
        root.addView(c);
    }

    private void open() {
        try {
            startActivity(Apps.settingsIntent(pkg));
        } catch (Exception e) {
            startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));
        }
    }

    private LinearLayout section(String emoji, int bg, String title, String sub) {
        LinearLayout r = Ui.row(this);
        r.setPadding(0, 0, 0, Ui.dp(this, 8));
        r.addView(Ui.emojiBadge(this, emoji, bg, 36));
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(Ui.dp(this, 10), 0, 0, 0);
        t.addView(Ui.text(this, title, 17, Ui.TEXT, true));
        if (sub != null) t.addView(Ui.text(this, sub, 12, Ui.SUB, false));
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return r;
    }
}
