package com.feather.battery.ui;

import android.content.Intent;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.feather.battery.core.Apps;
import com.feather.battery.core.Fmt;
import com.feather.battery.watch.Daily;
import com.feather.battery.watch.Stats;

import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 하루 통계와 주간 통계 */
public class StatsActivity extends Screen {
    private boolean weekly;
    /** 0이 오늘, 1이 어제 … */
    private int back;
    private JSONObject all;

    @Override
    protected void onCreate(android.os.Bundle b) {
        weekly = getIntent().getBooleanExtra("weekly", false);
        super.onCreate(b);
    }

    @Override
    protected String screenTitle() {
        return "배터리 통계";
    }

    @Override
    protected String screenSub() {
        return "확인할 때마다 모은 기록 (최근 7일)";
    }

    @Override
    protected void load() {
        all = Daily.load(this);
    }

    @Override
    protected void render() {
        tabs();
        if (weekly) week();
        else day();
    }

    private void tabs() {
        LinearLayout r = Ui.row(this);
        r.setBackground(Ui.round(Ui.GRAY_SOFT, Ui.dp(this, 14)));
        int p = Ui.dp(this, 4);
        r.setPadding(p, p, p, p);
        r.addView(tab("하루 통계", !weekly, () -> weekly = false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        r.addView(tab("주간 통계", weekly, () -> weekly = true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(this, 12);
        r.setLayoutParams(lp);
        root.addView(r);
    }

    private TextView tab(String s, boolean on, Runnable pick) {
        TextView t = Ui.text(this, s, 15, on ? Ui.TEXT : Ui.SUB, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        if (on) t.setBackground(Ui.round(Ui.CARD, Ui.dp(this, 11)));
        t.setOnClickListener(v -> {
            pick.run();
            refresh();
        });
        return t;
    }

    private static String dayLabel(String key, int back) {
        try {
            Date d = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(key);
            String s = new SimpleDateFormat("M월 d일 (E)", Locale.KOREAN).format(d);
            return back == 0 ? s + " · 오늘" : back == 1 ? s + " · 어제" : s;
        } catch (Exception e) {
            return key;
        }
    }

    private void day() {
        List<String> keys = Daily.lastKeys(7);
        if (back >= keys.size()) back = keys.size() - 1;
        String key = keys.get(back);
        Stats.Day d = Stats.day(all, key);

        LinearLayout nav = Ui.row(this);
        Button prev = Ui.textButton(this, "◀ 이전");
        prev.setEnabled(back < keys.size() - 1);
        prev.setOnClickListener(v -> {
            back++;
            refresh();
        });
        Button next = Ui.textButton(this, "다음 ▶");
        next.setEnabled(back > 0);
        next.setOnClickListener(v -> {
            back--;
            refresh();
        });
        TextView title = Ui.text(this, dayLabel(key, back), 16, Ui.TEXT, true);
        title.setGravity(Gravity.CENTER);
        nav.addView(prev, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        nav.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2));
        nav.addView(next, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        root.addView(nav);

        LinearLayout c = Ui.card(this);
        if (!d.has) {
            c.addView(Ui.text(this, "이날 기록이 없어요. 앱을 설치한 뒤부터 기록해요.", 15, Ui.SUB, false));
            root.addView(c);
            return;
        }
        LinearLayout s1 = Ui.row(this);
        addStat(s1, d.drop + "%", "줄어든 양");
        addStat(s1, d.rate() >= 0 ? Fmt.pct(d.rate()) : "-", "시간당 평균");
        addStat(s1, d.chgMs > 0 ? Fmt.durShort(d.chgMs) : "없음", "충전한 시간");
        c.addView(s1);
        c.addView(Ui.gap(this, 8));
        LinearLayout s2 = Ui.row(this);
        addStat(s2, d.offMs > 0 ? Fmt.durShort(d.offMs) : "-", "화면 꺼진 시간");
        addStat(s2, d.charged > 0 ? d.charged + "%" : "-", "충전한 양");
        addStat(s2, d.alerts + "번", "보낸 알림");
        c.addView(s2);
        c.addView(Ui.gap(this, 14));
        c.addView(Ui.text(this, "시간마다 줄어든 양 (초록: 충전)", 13, Ui.FAINT, true));
        c.addView(Ui.gap(this, 6));
        c.addView(BarChart.day(this, d.hours));
        root.addView(c);
        apps(Collections.singletonList(key), "이날");
    }

    private void week() {
        List<String> keys = Stats.week();
        double[] drop = new double[7];
        String[] labels = new String[7];
        String[] top = new String[7];
        int total = 0;
        long batt = 0, chg = 0;
        int days = 0;
        for (int i = 0; i < 7; i++) {
            Stats.Day d = Stats.day(all, keys.get(i));
            drop[i] = d.has ? d.drop : Double.NaN;
            top[i] = d.has ? d.drop + "%" : null;
            try {
                Date dt = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).parse(keys.get(i));
                labels[i] = i == 6 ? "오늘" : new SimpleDateFormat("E", Locale.KOREAN).format(dt);
            } catch (Exception e) {
                labels[i] = "";
            }
            if (d.has) {
                days++;
                total += d.drop;
                batt += d.battMs;
                chg += d.chgMs;
            }
        }
        LinearLayout c = Ui.card(this);
        c.addView(Ui.cardTitle(this, "최근 7일"));
        if (days == 0) {
            c.addView(Ui.text(this, "아직 기록이 없어요. 하루쯤 지나면 보여 드려요.", 15, Ui.SUB, false));
            root.addView(c);
            return;
        }
        LinearLayout s1 = Ui.row(this);
        addStat(s1, Math.round(total / (double) days) + "%", "하루 평균 사용");
        addStat(s1, batt > 30 * 60_000L ? Fmt.pct(total / (batt / 3_600_000.0)) : "-", "시간당 평균");
        addStat(s1, chg > 0 ? Fmt.durShort(chg / days) : "-", "하루 충전 시간");
        c.addView(s1);
        c.addView(Ui.gap(this, 14));
        c.addView(Ui.text(this, "날마다 줄어든 양 (충전한 양은 빼고 합침)", 13, Ui.FAINT, true));
        c.addView(Ui.gap(this, 6));
        c.addView(new BarChart(this, drop, labels, 9999, top, "최근 7일 날마다 줄어든 배터리 막대 그래프"));
        root.addView(c);
        apps(keys, "7일 동안");
    }

    private void addStat(LinearLayout row, String value, String label) {
        LinearLayout s = Ui.stat(this, value, label);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        if (row.getChildCount() > 0) lp.leftMargin = Ui.dp(this, 8);
        row.addView(s, lp);
    }

    private void apps(List<String> keys, String when) {
        Map<String, Stats.App> apps = Stats.apps(all, keys);
        String self = getPackageName();
        LinearLayout c = Ui.card(this);
        c.addView(Ui.cardTitle(this, "🔋 " + when + " 뒤에서 배터리를 많이 쓴 앱"));
        List<Stats.App> bat = Stats.topBattery(apps, self, 5);
        if (bat.isEmpty()) c.addView(Ui.text(this, "눈에 띄게 쓴 앱이 없어요.", 14, Ui.SUB, false));
        for (Stats.App a : bat) {
            String sub = Stats.brief(a);
            if (keys.size() > 1 && a.bgDays > 0) sub += (sub.isEmpty() ? "" : " · ") + a.bgDays + "일";
            LinearLayout row = Ui.appRow(this, Apps.icon(this, a.pkg), Apps.label(this, a.pkg), sub, null, Ui.SUB);
            row.setOnClickListener(v -> open(a.pkg, "bat"));
            c.addView(row);
        }
        root.addView(c);
        LinearLayout l = Ui.card(this);
        l.addView(Ui.cardTitle(this, "📍 " + when + " 화면 밖에서 위치를 확인한 앱"));
        List<Stats.App> loc = Stats.topLocation(apps, self, 5);
        if (loc.isEmpty()) l.addView(Ui.text(this, "화면 밖에서 위치를 확인한 앱이 없어요. (정밀 감시가 켜져 있어야 보여요)", 14, Ui.SUB, false));
        for (Stats.App a : loc) {
            String sub = a.locHours + "개 시간대" + (keys.size() > 1 ? " · " + a.locDays + "일" : "");
            LinearLayout row = Ui.appRow(this, Apps.icon(this, a.pkg), Apps.label(this, a.pkg), sub, null, Ui.SUB);
            row.setOnClickListener(v -> open(a.pkg, "loc"));
            l.addView(row);
        }
        root.addView(l);
    }

    private void open(String pkg, String kind) {
        startActivity(new Intent(this, DetailActivity.class).putExtra("pkg", pkg).putExtra("kind", kind));
    }
}
