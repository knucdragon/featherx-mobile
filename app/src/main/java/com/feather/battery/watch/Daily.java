package com.feather.battery.watch;

import android.content.Context;

import com.feather.battery.core.L;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/**
 * 하루 단위 통계 (최근 8일). 확인할 때마다 그날 칸에 더해 둠.
 * 하루 칸: 줄어든 %(drop), 배터리로 쓴 시간(batt), 충전한 시간(chg), 화면 꺼진 시간(off), 보낸 알림 수(alerts),
 * 시간대별 줄어든 %(h, 충전한 시간대는 -1), 앱별 배터리 사용(b), 앱별 위치 확인 시간대(l, 24비트),
 * 앱별 상주 서비스(f: 켠 시간, 화면 꺼진 동안 켠 시간).
 */
public final class Daily {
    public static final int KEEP_DAYS = 8;
    private static final int MAX_APPS = 80;

    private Daily() {}

    private static File file(Context c) {
        return new File(c.getFilesDir(), "days.json");
    }

    public static String key(long t) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date(t));
    }

    /** 오늘부터 거꾸로 n일의 날짜 키 (0번이 오늘) */
    public static List<String> lastKeys(int n) {
        List<String> out = new ArrayList<>();
        Calendar cal = Calendar.getInstance();
        for (int i = 0; i < n; i++) {
            out.add(key(cal.getTimeInMillis()));
            cal.add(Calendar.DAY_OF_YEAR, -1);
        }
        return out;
    }

    public static synchronized JSONObject load(Context c) {
        File f = file(c);
        if (!f.exists()) return new JSONObject();
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()];
            int n = 0;
            while (n < b.length) {
                int r = in.read(b, n, b.length - n);
                if (r < 0) break;
                n += r;
            }
            return new JSONObject(new String(b, 0, n, StandardCharsets.UTF_8));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    /** 확인 기록 하나를 그날 통계에 더함 (prev: 바로 앞 기록, 없으면 null) */
    public static synchronized void add(Context c, JSONObject prev, JSONObject rec, int alerts) {
        try {
            JSONObject all = load(c);
            long t = rec.optLong("t");
            String k = key(t);
            JSONObject d = all.optJSONObject(k);
            if (d == null) {
                d = new JSONObject();
                JSONArray h = new JSONArray();
                for (int i = 0; i < 24; i++) h.put(0);
                d.put("h", h);
                all.put(k, d);
            }
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(t);
            int hour = cal.get(Calendar.HOUR_OF_DAY);
            if (prev != null) {
                long el = Math.max(0, t - prev.optLong("t"));
                int a = prev.optInt("lv", -1);
                int b = rec.optInt("lv", -1);
                boolean charging = rec.optInt("pl") == 1 || prev.optInt("pl") == 1 || (a >= 0 && b > a);
                JSONArray h = d.getJSONArray("h");
                if (charging) {
                    d.put("chg", d.optLong("chg") + el);
                    if (a >= 0 && b > a) d.put("charged", d.optInt("charged") + (b - a));
                    h.put(hour, -1);
                } else if (a >= 0 && b >= 0) {
                    d.put("drop", d.optInt("drop") + (a - b));
                    d.put("batt", d.optLong("batt") + el);
                    double cur = h.optDouble(hour, 0);
                    if (cur >= 0) h.put(hour, cur + (a - b));
                }
            }
            d.put("off", d.optLong("off") + rec.optLong("off"));
            d.put("alerts", d.optInt("alerts") + alerts);
            d.put("ticks", d.optInt("ticks") + 1);
            JSONObject rb = rec.optJSONObject("b");
            if (rb != null) {
                JSONObject db = obj(d, "b");
                Iterator<String> it = rb.keys();
                while (it.hasNext()) {
                    String pkg = it.next();
                    JSONArray v = rb.getJSONArray(pkg);
                    JSONArray acc = db.optJSONArray(pkg);
                    if (acc == null) {
                        acc = new JSONArray();
                        for (int i = 0; i <= History.VIS; i++) acc.put(0);
                        db.put(pkg, acc);
                    }
                    for (int i = 0; i < v.length() && i <= History.VIS; i++) {
                        acc.put(i, Math.round((acc.optDouble(i) + v.optDouble(i)) * 100) / 100.0);
                    }
                }
                trim(db);
            }
            JSONObject rl = rec.optJSONObject("l");
            if (rl != null) {
                JSONObject dl = obj(d, "l");
                Iterator<String> it = rl.keys();
                while (it.hasNext()) {
                    String pkg = it.next();
                    JSONArray v = rl.getJSONArray(pkg);
                    if (v.optInt(History.L_BG) != 1) continue;
                    dl.put(pkg, dl.optInt(pkg) | (1 << hour));
                }
            }
            JSONObject ru = rec.optJSONObject("u");
            if (ru != null) {
                JSONObject df = obj(d, "f");
                Iterator<String> it = ru.keys();
                while (it.hasNext()) {
                    String pkg = it.next();
                    JSONArray v = ru.getJSONArray(pkg);
                    JSONArray acc = df.optJSONArray(pkg);
                    if (acc == null) {
                        acc = new JSONArray().put(0).put(0);
                        df.put(pkg, acc);
                    }
                    acc.put(0, acc.optLong(0) + v.optLong(0));
                    acc.put(1, acc.optLong(1) + v.optLong(1));
                }
            }
            // 오래된 날 지우기
            List<String> keep = lastKeys(KEEP_DAYS);
            List<String> drop = new ArrayList<>();
            Iterator<String> it = all.keys();
            while (it.hasNext()) {
                String day = it.next();
                if (!keep.contains(day)) drop.add(day);
            }
            for (String day : drop) all.remove(day);
            write(c, all);
        } catch (Exception e) {
            L.w("daily add", e);
        }
    }

    private static JSONObject obj(JSONObject d, String k) throws Exception {
        JSONObject o = d.optJSONObject(k);
        if (o == null) {
            o = new JSONObject();
            d.put(k, o);
        }
        return o;
    }

    /** 앱이 너무 많으면 적게 쓴 앱부터 버림 (파일을 가볍게) */
    private static void trim(JSONObject db) {
        if (db.length() <= MAX_APPS) return;
        List<String> keys = new ArrayList<>();
        Iterator<String> it = db.keys();
        while (it.hasNext()) keys.add(it.next());
        keys.sort((a, b) -> Double.compare(score(db.optJSONArray(a)), score(db.optJSONArray(b))));
        for (int i = 0; i < keys.size() - MAX_APPS; i++) db.remove(keys.get(i));
    }

    /** 배터리 사용 점수 (ms 단위로 맞춤) */
    public static double score(JSONArray v) {
        if (v == null) return 0;
        double[] a = new double[History.VIS + 1];
        for (int i = 0; i < a.length; i++) a[i] = v.optDouble(i, 0);
        return score(a);
    }

    public static double score(double[] v) {
        return v[History.WAKE] + v[History.JOB] + 2 * v[History.GPS] + v[History.CPU]
                + v[History.FGS] / 4 + v[History.ALARM] * 20_000 + v[History.MAH] * 60_000;
    }

    private static void write(Context c, JSONObject all) {
        File f = file(c);
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream o = new FileOutputStream(tmp)) {
            o.write(all.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            L.w("daily write", e);
            return;
        }
        //noinspection ResultOfMethodCallIgnored
        tmp.renameTo(f);
    }

    public static synchronized void clear(Context c) {
        //noinspection ResultOfMethodCallIgnored
        file(c).delete();
    }
}
