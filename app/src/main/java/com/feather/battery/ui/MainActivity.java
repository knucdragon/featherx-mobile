package com.feather.battery.ui;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.widget.Button;
import android.widget.LinearLayout;
import android.view.ViewGroup;

import com.feather.battery.BuildConfig;
import com.feather.battery.core.Apps;
import com.feather.battery.core.Fmt;
import com.feather.battery.core.Perms;
import com.feather.battery.core.Prefs;
import com.feather.battery.watch.Monitor;
import com.feather.battery.watch.Report;
import com.feather.battery.watch.Schedule;

import java.util.List;

/** 첫 화면: 배터리 상태, 뒤에서 배터리를 많이 쓴 앱, 위치를 계속 요청하는 앱, 감시 설정 */
public class MainActivity extends Screen {
    private static final int SHOW = 6;
    private Report report;
    private List<Report.BatRow> bat;
    private List<Report.LocRow> loc;
    private Monitor.Level level;
    private com.feather.battery.watch.Stats.Day today;
    private int adviceDelete = -1, adviceWatch;
    private boolean moreBat;
    private boolean moreLoc;
    private volatile boolean checking;

    @Override
    protected void onCreate(android.os.Bundle b) {
        super.onCreate(b);
        route(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        route(intent);
    }

    /** 바로가기: "stats", "week", "advice", "setup", "app:패키지:bat|loc" (자동 시험·알림에서 씀) */
    private void route(Intent in) {
        String open = in == null ? null : in.getStringExtra("open");
        if (open == null) return;
        in.removeExtra("open");
        if (open.equals("stats")) startActivity(new Intent(this, StatsActivity.class));
        else if (open.equals("week")) startActivity(new Intent(this, StatsActivity.class).putExtra("weekly", true));
        else if (open.equals("advice")) startActivity(new Intent(this, AdviceActivity.class));
        else if (open.equals("setup")) startActivity(new Intent(this, SetupActivity.class));
        else if (open.startsWith("app:")) {
            String[] p = open.split(":");
            if (p.length >= 2) openDetail(p[1], p.length >= 3 ? p[2] : "bat");
        }
    }

    @Override
    protected String screenTitle() {
        return "깃털 배터리";
    }

    @Override
    protected String screenSub() {
        return "배터리 많이 쓰는 앱과 위치 요청을 지켜봐요";
    }

    @Override
    protected boolean showBack() {
        return false;
    }

    @Override
    protected void load() {
        Apps.clearCache();
        level = Monitor.level(this);
        // 아직 기록이 하나도 없으면 첫 기준점을 바로 남김
        if ((Perms.usage(this) || Perms.dump(this)) && com.feather.battery.watch.History.load(this).isEmpty()) {
            Monitor.tick(this, true);
        }
        report = Report.load(this);
        bat = report.battery(this);
        loc = report.location(this);
        today = com.feather.battery.watch.Stats.day(com.feather.battery.watch.Daily.load(this),
                com.feather.battery.watch.Daily.key(System.currentTimeMillis()));
        if (report.usage) {
            adviceDelete = 0;
            adviceWatch = 0;
            for (com.feather.battery.watch.Advice.Item it : com.feather.battery.watch.Advice.build(this)) {
                if (it.tier == com.feather.battery.watch.Advice.DELETE) adviceDelete++;
                else if (it.tier == com.feather.battery.watch.Advice.WATCH) adviceWatch++;
            }
        }
    }

    @Override
    protected void render() {
        Prefs p = new Prefs(this);
        statusCard(p);
        if (!report.dump) startCard();
        if (!Perms.notifications(this)) {
            LinearLayout c = Ui.card(this);
            c.addView(Ui.cardTitle(this, "알림을 허용해 주세요"));
            c.addView(Ui.text(this, "배터리를 많이 쓰거나 위치를 계속 요청하는 앱이 생기면 알림으로 알려 드려요.", 14, Ui.SUB, false));
            Button b = Ui.small(this, "알림 허용하기", true);
            b.setOnClickListener(v -> requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1));
            c.addView(b);
            root.addView(c);
        }
        if (report.usage || report.dump) menuCard();
        batteryCard();
        locationCard();
        settingsCard(p);
        root.addView(Ui.text(this, "깃털 배터리 v" + BuildConfig.VERSION_NAME + " · 기록은 이 폰 안에만 저장해요", 12, Ui.FAINT, false));
    }

    private void statusCard(Prefs p) {
        LinearLayout c = Ui.card(this);
        LinearLayout r = Ui.row(this);
        r.addView(Ui.emojiBadge(this, level.plugged ? "⚡" : "🔋", level.plugged ? Ui.OK_SOFT : Ui.ACCENT_SOFT, 48));
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(Ui.dp(this, 14), 0, 0, 0);
        t.addView(Ui.text(this, level.level >= 0 ? level.level + "%" + (level.plugged ? " · 충전 중" : "") : "-", 26, Ui.TEXT, true));
        double rate = report.drainPerHour();
        t.addView(Ui.text(this, rate >= 0 ? "충전 안 할 때 시간당 평균 " + Fmt.pct(rate) + " 줄어요" : "기록이 쌓이면 줄어드는 속도를 알려 드려요",
                14, Ui.SUB, false));
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        c.addView(r);
        if (report.hist.size() >= 2) {
            c.addView(Ui.gap(this, 12));
            c.addView(Ui.text(this, "최근 24시간 시간마다 줄어든 양", 13, Ui.FAINT, true));
            c.addView(Ui.gap(this, 6));
            c.addView(BarChart.last24(this, report.drainByHour()));
        }
        long last = p.getLong("last_tick", 0);
        String when = last > 0 ? "마지막 확인 " + Fmt.ago(System.currentTimeMillis() - last) : "아직 확인 전";
        c.addView(Ui.gap(this, 8));
        c.addView(Ui.text(this, when + " · " + Schedule.label(Schedule.minutes(this)) + "마다 확인", 13, Ui.SUB, false));
        Button now = Ui.small(this, checking ? "확인하는 중…" : "지금 확인", false);
        now.setEnabled(!checking);
        now.setOnClickListener(v -> {
            checking = true;
            now.setText("확인하는 중…");
            now.setEnabled(false);
            new Thread(() -> {
                Monitor.tick(this, true);
                checking = false;
                refresh();
            }, "check").start();
        });
        c.addView(now);
        root.addView(c);
    }

    private void menuCard() {
        LinearLayout c = Ui.card(this);
        String sub = today != null && today.has ? "오늘 " + today.drop + "% 사용" + (today.rate() >= 0 ? " · 시간당 " + Fmt.pct(today.rate()) : "")
                : "하루·주간 배터리 사용을 모아 봐요";
        LinearLayout st = Ui.menuRow(this, "📊", Ui.ACCENT_SOFT, "하루·주간 통계", sub);
        st.setOnClickListener(v -> startActivity(new Intent(this, StatsActivity.class)));
        c.addView(st);
        c.addView(Ui.divider(this));
        String asub = adviceDelete < 0 ? "지울 만한 앱·주의할 앱을 골라 드려요"
                : adviceDelete + adviceWatch == 0 ? "지금은 정리할 앱이 없어요"
                : "지우기 권장 " + adviceDelete + "개 · 주의 " + adviceWatch + "개";
        LinearLayout ad = Ui.menuRow(this, "🧹", adviceDelete > 0 ? Ui.BAD_SOFT : Ui.OK_SOFT, "정리하면 좋은 앱", asub);
        ad.setOnClickListener(v -> startActivity(new Intent(this, AdviceActivity.class)));
        c.addView(ad);
        root.addView(c);
    }

    private void startCard() {
        LinearLayout c = Ui.card(this);
        if (!report.usage) {
            c.addView(Ui.cardTitle(this, "시작하기"));
            c.addView(Ui.text(this, "감시 방법을 골라 주세요.", 15, Ui.TEXT, false));
            c.addView(Ui.feature(this, "정밀 감시 (권장)", "무엇 때문에 배터리를 썼는지, 왜 위치를 요청하는지까지 봐요. "
                    + "처음 한 번만 폰 설정에서 연결하면 돼요 (5분쯤)."));
            c.addView(Ui.feature(this, "기본 감시", "'사용 정보 접근'만 허용해요. 상주 서비스를 켜 둔 앱과 위치 '항상 허용' 앱만 볼 수 있어요."));
            Button a = Ui.button(this, "정밀 감시 켜기", true);
            a.setOnClickListener(v -> startActivity(new Intent(this, SetupActivity.class)));
            c.addView(a);
            Button b = Ui.textButton(this, "기본 감시만 쓰기");
            b.setOnClickListener(v -> openUsage());
            c.addView(b);
        } else {
            LinearLayout r = Ui.row(this);
            r.addView(Ui.emojiBadge(this, "🔍", Ui.WARN_SOFT, 40));
            LinearLayout t = new LinearLayout(this);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setPadding(Ui.dp(this, 12), 0, 0, 0);
            boolean lost = new Prefs(this).bool(Prefs.PAIRED, false);
            t.addView(Ui.text(this, lost ? "정밀 감시가 풀렸어요" : "기본 감시 중", 16, Ui.TEXT, true));
            t.addView(Ui.text(this, lost ? "폰 업데이트 등으로 권한이 풀렸을 수 있어요. 아래 버튼으로 다시 연결해 주세요."
                    : "정밀 감시를 켜면 배터리·위치를 쓴 이유까지 볼 수 있어요.", 13, Ui.SUB, false));
            r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            c.addView(r);
            Button a = Ui.small(this, "정밀 감시 켜기", true);
            a.setOnClickListener(v -> startActivity(new Intent(this, SetupActivity.class)));
            c.addView(a);
        }
        root.addView(c);
    }

    private void openUsage() {
        try {
            startActivity(Perms.usageIntent(this));
        } catch (Exception e) {
            startActivity(new Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS));
        }
        Ui.toast(this, "'깃털 배터리'를 찾아 '사용 정보 접근 허용'을 켜 주세요");
    }

    private void batteryCard() {
        if (!report.usage && !report.dump) return;
        LinearLayout c = Ui.card(this);
        c.addView(titleRow("🔋", Ui.ACCENT_SOFT, "뒤에서 배터리를 많이 쓴 앱",
                report.dump ? "마지막 충전 이후 · 화면을 안 볼 때 쓴 양 순서" : "최근 24시간 · 상주 서비스를 켜 둔 앱"));
        if (report.dump && report.bs == null) {
            c.addView(Ui.box(this, "배터리 기록을 읽지 못했어요. 잠시 뒤 '지금 확인'을 눌러 주세요.", Ui.WARN_SOFT, Ui.WARN));
        } else if (bat.isEmpty()) {
            c.addView(Ui.box(this, "눈에 띄게 배터리를 쓴 앱이 없어요. (충전한 직후면 기록이 적어요)", Ui.OK_SOFT, Ui.OK));
        }
        int n = moreBat ? bat.size() : Math.min(SHOW, bat.size());
        for (int i = 0; i < n; i++) {
            Report.BatRow r = bat.get(i);
            LinearLayout row = Ui.appRow(this, Apps.icon(this, r.pkg), Apps.label(this, r.pkg), r.sub, r.status,
                    r.warn ? Ui.BAD : Ui.ACCENT);
            row.setOnClickListener(v -> openDetail(r.pkg, "bat"));
            c.addView(row);
        }
        if (bat.size() > SHOW) {
            Button more = Ui.textButton(this, moreBat ? "접기" : "더 보기 (" + (bat.size() - SHOW) + "개)");
            more.setOnClickListener(v -> {
                moreBat = !moreBat;
                redraw();
            });
            c.addView(more);
        }
        if (!bat.isEmpty()) c.addView(Ui.text(this, "앱을 누르면 무엇 때문에 배터리를 썼는지 볼 수 있어요.", 13, Ui.FAINT, false));
        root.addView(c);
    }

    private void locationCard() {
        if (!report.usage && !report.dump) return;
        LinearLayout c = Ui.card(this);
        c.addView(titleRow("📍", Ui.BAD_SOFT, "위치를 계속 요청하는 앱",
                report.dump ? "최근 24시간 · 화면 밖에서 위치를 확인한 앱" : "위치가 '항상 허용'인 앱 (정밀 감시를 켜면 실제 요청을 봐요)"));
        if (loc.isEmpty()) c.addView(Ui.box(this, "화면 밖에서 위치를 확인한 앱이 없어요.", Ui.OK_SOFT, Ui.OK));
        int n = moreLoc ? loc.size() : Math.min(SHOW, loc.size());
        for (int i = 0; i < n; i++) {
            Report.LocRow r = loc.get(i);
            LinearLayout row = Ui.appRow(this, Apps.icon(this, r.pkg), Apps.label(this, r.pkg), r.sub, r.status,
                    r.warn ? Ui.BAD : Ui.SUB);
            row.setOnClickListener(v -> openDetail(r.pkg, "loc"));
            c.addView(row);
        }
        if (loc.size() > SHOW) {
            Button more = Ui.textButton(this, moreLoc ? "접기" : "더 보기 (" + (loc.size() - SHOW) + "개)");
            more.setOnClickListener(v -> {
                moreLoc = !moreLoc;
                redraw();
            });
            c.addView(more);
        }
        if (!loc.isEmpty()) c.addView(Ui.text(this, "앱을 누르면 왜 위치를 요청하는지 볼 수 있어요.", 13, Ui.FAINT, false));
        root.addView(c);
    }

    private void settingsCard(Prefs p) {
        LinearLayout c = Ui.card(this);
        c.addView(titleRow("⚙️", Ui.GRAY_SOFT, "감시 설정", null));
        c.addView(Ui.switchRow(this, "감시 알림 받기", "많이 쓰는 앱이 생기면 알려 줘요 (충전 중에는 알리지 않음)",
                p.bool(Prefs.ALERTS, true), (b, on) -> p.setBool(Prefs.ALERTS, on)));
        c.addView(Ui.divider(this));
        LinearLayout iv = Ui.menuRow(this, "⏰", Ui.ACCENT_SOFT, "확인 간격: " + Schedule.label(Schedule.minutes(this)),
                "짧을수록 빨리 알지만 배터리를 조금 더 써요");
        iv.setOnClickListener(v -> pickInterval());
        c.addView(iv);
        int muted = p.set(Prefs.OK_BAT).size() + p.set(Prefs.OK_LOC).size();
        if (muted > 0) {
            c.addView(Ui.divider(this));
            LinearLayout m = Ui.menuRow(this, "🔕", Ui.GRAY_SOFT, "알리지 않는 앱 " + muted + "개", "누르면 다시 알림을 받아요");
            m.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setTitle("모든 앱 알림을 다시 받을까요?")
                    .setPositiveButton("다시 받기", (d, w) -> {
                        getSharedPreferences("feather", MODE_PRIVATE).edit().remove(Prefs.OK_BAT).remove(Prefs.OK_LOC).apply();
                        refresh();
                    })
                    .setNegativeButton("그만두기", null).show());
            c.addView(m);
        }
        if (report.dump) {
            c.addView(Ui.divider(this));
            long took = p.getLong("last_took", 0);
            String t = took <= 0 ? "" : took < 100 ? " (지난번 0.1초 미만)"
                    : " (지난번 " + String.format(java.util.Locale.ROOT, "%.1f", took / 1000.0) + "초)";
            c.addView(Ui.text(this, "정밀 감시 켜짐 ✓  확인할 때마다 시스템 기록만 잠깐 읽고 바로 쉬어요" + t + ".", 13, Ui.SUB, false));
        }
        root.addView(c);
    }

    private void pickInterval() {
        int[] ch = Schedule.CHOICES;
        String[] items = new String[ch.length];
        int cur = Schedule.minutes(this);
        int sel = 0;
        for (int i = 0; i < ch.length; i++) {
            String l = Schedule.label(ch[i]);
            if (ch[i] == 10) l += " (절전 중엔 조금 늦을 수 있음)";
            if (ch[i] == Schedule.DEFAULT) l += " (추천)";
            items[i] = l;
            if (ch[i] == cur) sel = i;
        }
        new AlertDialog.Builder(this)
                .setTitle("얼마마다 확인할까요?")
                .setSingleChoiceItems(items, sel, (d, which) -> {
                    Schedule.set(this, ch[which]);
                    d.dismiss();
                    Ui.toast(this, Schedule.label(ch[which]) + "마다 확인해요");
                    refresh();
                })
                .setNegativeButton("닫기", null)
                .show();
    }

    private LinearLayout titleRow(String emoji, int bg, String title, String sub) {
        LinearLayout r = Ui.row(this);
        r.setPadding(0, 0, 0, Ui.dp(this, 6));
        r.addView(Ui.emojiBadge(this, emoji, bg, 36));
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(Ui.dp(this, 10), 0, 0, 0);
        t.addView(Ui.text(this, title, 17, Ui.TEXT, true));
        if (sub != null) t.addView(Ui.text(this, sub, 12, Ui.SUB, false));
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return r;
    }

    private void openDetail(String pkg, String kind) {
        startActivity(new Intent(this, DetailActivity.class).putExtra("pkg", pkg).putExtra("kind", kind));
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        refresh();
    }
}
