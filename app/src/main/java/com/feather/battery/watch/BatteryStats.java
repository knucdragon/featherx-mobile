package com.feather.battery.watch;

import com.feather.battery.core.Dumper;

import java.io.BufferedReader;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 시스템 배터리 기록 읽기 (dumpsys batterystats --charged: 마지막 충전 이후, 기록 내역 없이 통계만).
 * 앱마다 무엇에 배터리를 썼는지(깨우기 잠금·예약 작업·알람·GPS·통신·CPU)와 이름까지 모음.
 * '--checkin'은 시스템 보관 파일을 지워 버릴 수 있어서 쓰지 않음.
 */
public final class BatteryStats {
    private BatteryStats() {}

    /** 이름이 있는 작업 하나 (깨우기 잠금·예약 작업·동기화·알람) */
    public static final class Named {
        public final String name;
        public final long ms;
        public final int count;

        Named(String name, long ms, int count) {
            this.name = name;
            this.ms = ms;
            this.count = count;
        }
    }

    public static final class Uid {
        public int uid;
        /** 추정 전력 (mAh, 모르면 -1) */
        public double mah = -1;
        public double mahFg = -1, mahBg = -1, mahFgs = -1, mahCached = -1;
        /** 무엇에 썼는지 (cpu·wakelock·gnss·wifi·mobile_radio … → mAh) */
        public final Map<String, Double> comp = new LinkedHashMap<>();
        public long wakeMs;
        long wakeSum;
        public final List<Named> wakelocks = new ArrayList<>();
        public long jobMs;
        public final List<Named> jobs = new ArrayList<>();
        public long syncMs;
        public final List<Named> syncs = new ArrayList<>();
        public int alarms;
        public final List<Named> alarmList = new ArrayList<>();
        public long gpsMs;
        public long cpuMs;
        public long mobileBytes;
        public long wifiBytes;
        public long fgsMs;
        public long topMs;
        public long audioMs;
        public long videoMs;
        public long cameraMs;

        /** 뒤에서 쓴 전력 (모르면 -1) */
        public double bgMah() {
            if (mahBg < 0 && mahFgs < 0) return -1;
            return Math.max(0, mahBg) + Math.max(0, mahFgs) + Math.max(0, mahCached);
        }

        void finish() {
            if (wakeMs == 0) wakeMs = wakeSum;
            // 상태별 값이 일부 항목(CPU)만 나눠 적힌 버전이면 믿지 않음 (안드로이드 14)
            double st = Math.max(0, mahFg) + Math.max(0, mahBg) + Math.max(0, mahFgs) + Math.max(0, mahCached);
            if (mah > 0 && st < mah * 0.3) mahFg = mahBg = mahFgs = mahCached = -1;
            Comparator<Named> byMs = (a, b) -> Long.compare(b.ms, a.ms);
            wakelocks.sort(byMs);
            jobs.sort(byMs);
            syncs.sort(byMs);
            alarmList.sort((a, b) -> Integer.compare(b.count, a.count));
        }
    }

    public static final class Result {
        /** 배터리 용량 (mAh, 모르면 -1) */
        public double capacity = -1;
        public final Map<Integer, Uid> uids = new HashMap<>();
        public int lines;
        public boolean hasPower;

        public Uid get(int uid) {
            return uids.get(uid);
        }
    }

    public static Result read() {
        String s = Dumper.dump("batterystats", "--charged");
        if (s == null || s.length() < 50) return null;
        return parse(s);
    }

    static final String DUR = "((?:\\d+(?:ms|d|h|m|s) ?)+)";
    private static final Pattern CAPACITY = Pattern.compile("Capacity: ([\\d.]+)");
    private static final Pattern POWER_UID = Pattern.compile("^\\s*UID (u\\d+a\\d+): ([\\d.]+)(.*)$");
    private static final Pattern STATE_PART = Pattern.compile("\\b(fg|bg|fgs|cached): ([\\d.]+)");
    private static final Pattern COMP = Pattern.compile("(?:^|[\\s(])([a-z_]+)=([\\d.]+)");
    private static final Pattern HEADER = Pattern.compile("^\\s{1,6}(u\\d+a\\d+|u\\d+[a-z]+\\d+|\\d+):\\s*$");
    private static final Pattern APP_UID = Pattern.compile("u(\\d+)a(\\d+)");
    private static final Pattern WAKE = Pattern.compile("^\\s*Wake lock (.+?): " + DUR + "(full|partial|background partial|window|draw)(.*)$");
    private static final Pattern WAKE_PART = Pattern.compile(DUR + "(background partial|partial|full|window|draw)(?: \\((\\d+) times\\))?");
    private static final Pattern TOTAL_WAKE = Pattern.compile("^\\s*TOTAL wake: (.*)$");
    private static final Pattern JOB = Pattern.compile("^\\s*Job (?!Completions)(.+?): " + DUR + "realtime(?: \\((\\d+) times\\))?");
    private static final Pattern SYNC = Pattern.compile("^\\s*Sync (.+?): " + DUR + "realtime(?: \\((\\d+) times\\))?");
    private static final Pattern SENSOR_GPS = Pattern.compile("^\\s*Sensor GPS: " + DUR);
    private static final Pattern ALARM = Pattern.compile("^\\s*Wakeup alarm (.+): (\\d+) times");
    private static final Pattern CPU = Pattern.compile("^\\s*Total cpu time: u=" + DUR + "\\s*s=" + DUR);
    private static final Pattern NET = Pattern.compile("^\\s*(Mobile network|Wi-Fi network): ([\\d.]+)(B|KB|MB|GB) received, ([\\d.]+)(B|KB|MB|GB) sent");
    private static final Pattern FGS = Pattern.compile("^\\s*Foreground services: " + DUR);
    private static final Pattern TOP = Pattern.compile("^\\s*Top for: " + DUR);
    private static final Pattern AUDIO = Pattern.compile("^\\s*(Audio|Video|Camera): " + DUR);
    private static final Pattern PART = Pattern.compile("(\\d+)(ms|d|h|m|s)");

    public static Result parse(String text) {
        Result r = new Result();
        Uid cur = null;
        Uid pendingComp = null;
        boolean inPower = false;
        try (BufferedReader br = new BufferedReader(new StringReader(text))) {
            String line;
            while ((line = br.readLine()) != null) {
                r.lines++;
                if (line.isEmpty()) continue;
                if (line.contains("Estimated power use")) {
                    inPower = true;
                    continue;
                }
                if (inPower) {
                    Matcher cm = CAPACITY.matcher(line);
                    if (r.capacity < 0 && cm.find()) {
                        r.capacity = num(cm.group(1));
                        continue;
                    }
                    if (pendingComp != null) {
                        // 안드로이드 16: 무엇에 썼는지가 다음 줄에 나옴 (첫 줄만 씀)
                        String t = line.trim();
                        if (!t.startsWith("UID ") && !t.startsWith("(") && t.contains("=")) {
                            Matcher c = COMP.matcher(t);
                            while (c.find()) {
                                double v = num(c.group(2));
                                if (v > 0) pendingComp.comp.merge(c.group(1), v, Double::sum);
                            }
                        }
                        pendingComp = null;
                        if (!t.startsWith("UID ")) continue;
                    }
                    Matcher pm = POWER_UID.matcher(line);
                    if (pm.find()) {
                        int uid = appUid(pm.group(1));
                        if (uid > 0) {
                            Uid u = uid(r, uid);
                            u.mah = num(pm.group(2));
                            r.hasPower = true;
                            String rest = pm.group(3);
                            int paren = rest.indexOf("( ");
                            // 상태별 값 뒤 괄호 속 시간 "(3m 15s)"는 지우고 읽음
                            String states = (paren >= 0 ? rest.substring(0, paren) : rest).replaceAll("\\([^)]*\\)", " ");
                            Matcher sm = STATE_PART.matcher(states);
                            while (sm.find()) {
                                double v = num(sm.group(2));
                                switch (sm.group(1)) {
                                    case "fg":
                                        u.mahFg = v;
                                        break;
                                    case "bg":
                                        u.mahBg = v;
                                        break;
                                    case "fgs":
                                        u.mahFgs = v;
                                        break;
                                    default:
                                        u.mahCached = v;
                                }
                            }
                            if (paren >= 0) {
                                Matcher c = COMP.matcher(rest.substring(paren));
                                while (c.find()) {
                                    double v = num(c.group(2));
                                    if (v > 0) u.comp.merge(c.group(1), v, Double::sum);
                                }
                            } else {
                                pendingComp = u;
                            }
                        }
                        continue;
                    }
                }
                Matcher h = HEADER.matcher(line);
                if (h.matches()) {
                    inPower = false;
                    int uid = appUid(h.group(1));
                    cur = uid > 0 ? uid(r, uid) : null;
                    continue;
                }
                if (cur == null) continue;
                if (!line.startsWith("    ") && !line.startsWith("\t")) {
                    // 앱 단락이 끝남
                    if (!line.trim().isEmpty() && indent(line) <= 2) cur = null;
                    continue;
                }
                Matcher m;
                if ((m = WAKE.matcher(line)).find()) {
                    String name = m.group(1);
                    long partial = 0;
                    int count = 0;
                    Matcher wp = WAKE_PART.matcher(line.substring(line.indexOf(name) + name.length()));
                    while (wp.find()) {
                        if (wp.group(2).equals("partial")) {
                            partial = dur(wp.group(1));
                            if (wp.group(3) != null) count = (int) num(wp.group(3));
                        }
                    }
                    if (partial > 0) {
                        cur.wakelocks.add(new Named(name, partial, count));
                        cur.wakeSum += partial;
                    }
                } else if ((m = TOTAL_WAKE.matcher(line)).find()) {
                    Matcher wp = WAKE_PART.matcher(m.group(1));
                    while (wp.find()) if (wp.group(2).equals("partial")) cur.wakeMs = dur(wp.group(1));
                } else if ((m = JOB.matcher(line)).find()) {
                    long ms = dur(m.group(2));
                    cur.jobMs += ms;
                    cur.jobs.add(new Named(m.group(1), ms, m.group(3) == null ? 0 : (int) num(m.group(3))));
                } else if ((m = SYNC.matcher(line)).find()) {
                    long ms = dur(m.group(2));
                    cur.syncMs += ms;
                    cur.syncs.add(new Named(m.group(1), ms, m.group(3) == null ? 0 : (int) num(m.group(3))));
                } else if ((m = SENSOR_GPS.matcher(line)).find()) {
                    cur.gpsMs += dur(m.group(1));
                } else if ((m = ALARM.matcher(line)).find()) {
                    int n = (int) num(m.group(2));
                    cur.alarms += n;
                    cur.alarmList.add(new Named(m.group(1), 0, n));
                } else if ((m = CPU.matcher(line)).find()) {
                    cur.cpuMs = dur(m.group(1)) + dur(m.group(2));
                } else if ((m = NET.matcher(line)).find()) {
                    long b = bytes(m.group(2), m.group(3)) + bytes(m.group(4), m.group(5));
                    if (m.group(1).startsWith("Mobile")) cur.mobileBytes += b;
                    else cur.wifiBytes += b;
                } else if ((m = FGS.matcher(line)).find()) {
                    cur.fgsMs = dur(m.group(1));
                } else if ((m = TOP.matcher(line)).find()) {
                    cur.topMs = dur(m.group(1));
                } else if ((m = AUDIO.matcher(line)).find()) {
                    long ms = dur(m.group(2));
                    if (m.group(1).equals("Audio")) cur.audioMs = ms;
                    else if (m.group(1).equals("Video")) cur.videoMs = ms;
                    else cur.cameraMs = ms;
                }
            }
        } catch (Exception ignored) {
            // 읽은 데까지만 씀
        }
        for (Uid u : r.uids.values()) u.finish();
        return r;
    }

    private static int indent(String s) {
        int i = 0;
        while (i < s.length() && s.charAt(i) == ' ') i++;
        return i;
    }

    private static Uid uid(Result r, int uid) {
        Uid u = r.uids.get(uid);
        if (u == null) {
            u = new Uid();
            u.uid = uid;
            r.uids.put(uid, u);
        }
        return u;
    }

    /** "u0a123" → 10123 */
    static int appUid(String s) {
        Matcher m = APP_UID.matcher(s);
        if (!m.matches()) return -1;
        return Integer.parseInt(m.group(1)) * 100000 + 10000 + Integer.parseInt(m.group(2));
    }

    /** "1h 2m 3s 4ms" → ms */
    static long dur(String s) {
        if (s == null) return 0;
        Matcher m = PART.matcher(s);
        long ms = 0;
        while (m.find()) {
            long v = Long.parseLong(m.group(1));
            switch (m.group(2)) {
                case "d":
                    ms += v * 86_400_000L;
                    break;
                case "h":
                    ms += v * 3_600_000L;
                    break;
                case "m":
                    ms += v * 60_000L;
                    break;
                case "s":
                    ms += v * 1000L;
                    break;
                default:
                    ms += v;
            }
        }
        return ms;
    }

    private static double num(String s) {
        try {
            return Double.parseDouble(s);
        } catch (Exception e) {
            return 0;
        }
    }

    private static long bytes(String v, String unit) {
        double d = num(v);
        switch (unit) {
            case "KB":
                return (long) (d * 1024);
            case "MB":
                return (long) (d * 1048576);
            case "GB":
                return (long) (d * 1073741824);
            default:
                return (long) d;
        }
    }
}
