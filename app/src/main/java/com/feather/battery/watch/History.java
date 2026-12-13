package com.feather.battery.watch;

import android.content.Context;

import com.feather.battery.core.L;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 확인할 때마다 남기는 짧은 기록 (최근 26시간만). 앱 안에만 저장하고 밖으로 보내지 않음.
 * 기록 하나: 시각, 지난 확인 뒤 흐른 시간, 배터리 %, 충전 중, 화면 꺼진 시간,
 * 앱별 배터리 사용 늘어난 양(b), 화면 밖 위치 확인(l), 상주 서비스(u).
 */
public final class History {
    public static final long KEEP = 26 * 3_600_000L;

    // b 배열 칸 번호
    public static final int MAH = 0, WAKE = 1, JOB = 2, ALARM = 3, GPS = 4, CPU = 5, NET = 6, FGS = 7, VIS = 8;
    // l 배열 칸 번호
    public static final int L_BG = 0, L_FINE = 1, L_HP = 2;

    private History() {}

    private static File file(Context c) {
        return new File(c.getFilesDir(), "hist.json");
    }

    private static File snapFile(Context c) {
        return new File(c.getFilesDir(), "snap.json");
    }

    public static synchronized List<JSONObject> load(Context c) {
        List<JSONObject> out = new ArrayList<>();
        String s = read(file(c));
        if (s == null) return out;
        try {
            JSONArray a = new JSONArray(s);
            long cut = System.currentTimeMillis() - KEEP;
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                if (o.optLong("t") >= cut) out.add(o);
            }
        } catch (Exception e) {
            L.w("history load", e);
        }
        return out;
    }

    public static synchronized void append(Context c, JSONObject rec) {
        List<JSONObject> list = load(c);
        list.add(rec);
        JSONArray a = new JSONArray();
        for (JSONObject o : list) a.put(o);
        write(file(c), a.toString());
    }

    public static synchronized JSONObject snapshot(Context c) {
        String s = read(snapFile(c));
        if (s == null) return null;
        try {
            return new JSONObject(s);
        } catch (Exception e) {
            return null;
        }
    }

    public static synchronized void saveSnapshot(Context c, JSONObject o) {
        write(snapFile(c), o.toString());
    }

    public static synchronized void clear(Context c) {
        //noinspection ResultOfMethodCallIgnored
        file(c).delete();
        //noinspection ResultOfMethodCallIgnored
        snapFile(c).delete();
    }

    /** 최근 window 안 기록들의 앱별 합 (b 배열) */
    public static java.util.Map<String, double[]> sumBattery(List<JSONObject> recs, long since) {
        java.util.Map<String, double[]> out = new java.util.HashMap<>();
        for (JSONObject r : recs) {
            if (r.optLong("t") <= since) continue;
            JSONObject b = r.optJSONObject("b");
            if (b == null) continue;
            Iterator<String> it = b.keys();
            while (it.hasNext()) {
                String pkg = it.next();
                JSONArray v = b.optJSONArray(pkg);
                if (v == null) continue;
                double[] acc = out.computeIfAbsent(pkg, k -> new double[VIS + 1]);
                for (int i = 0; i < acc.length && i < v.length(); i++) acc[i] += v.optDouble(i, 0);
            }
        }
        return out;
    }

    /** 최근 window 동안 화면 밖 위치 확인이 있었던 시간대(1시간 단위) 수 */
    public static java.util.Map<String, Integer> bgHours(List<JSONObject> recs, long since) {
        java.util.Map<String, java.util.Set<Long>> hours = new java.util.HashMap<>();
        for (JSONObject r : recs) {
            long t = r.optLong("t");
            if (t <= since) continue;
            JSONObject l = r.optJSONObject("l");
            if (l == null) continue;
            Iterator<String> it = l.keys();
            while (it.hasNext()) {
                String pkg = it.next();
                JSONArray v = l.optJSONArray(pkg);
                if (v == null || v.optInt(L_BG) != 1) continue;
                hours.computeIfAbsent(pkg, k -> new java.util.HashSet<>()).add(t / 3_600_000L);
            }
        }
        java.util.Map<String, Integer> out = new java.util.HashMap<>();
        for (java.util.Map.Entry<String, java.util.Set<Long>> e : hours.entrySet()) out.put(e.getKey(), e.getValue().size());
        return out;
    }

    /** 기록이 덮는 시간 (ms) */
    public static long covered(List<JSONObject> recs, long since) {
        long sum = 0;
        for (JSONObject r : recs) if (r.optLong("t") > since) sum += r.optLong("el");
        return sum;
    }

    private static String read(File f) {
        if (!f.exists()) return null;
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()];
            int n = 0;
            while (n < b.length) {
                int r = in.read(b, n, b.length - n);
                if (r < 0) break;
                n += r;
            }
            return new String(b, 0, n, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    private static void write(File f, String s) {
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream o = new FileOutputStream(tmp)) {
            o.write(s.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            L.w("history write", e);
            return;
        }
        //noinspection ResultOfMethodCallIgnored
        tmp.renameTo(f);
    }
}
