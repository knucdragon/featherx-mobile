package com.feather.battery.watch;

import com.feather.battery.core.Dumper;

import java.io.BufferedReader;
import java.io.StringReader;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 위치 요청 내용 (dumpsys location): 지금 어떤 앱이 몇 초마다, 얼마나 정확한 위치를 요청하고 있는지,
 * 켜진 뒤로 앱별 요청 시간·받은 위치 횟수.
 */
public final class LocReq {
    private LocReq() {}

    public static final class Pkg {
        public String pkg;
        /** 지금 걸려 있는 요청 중 가장 짧은 간격 (ms, 없으면 -1) */
        public long nowInterval = -1;
        /** 지금 요청의 정확도 (HIGH_ACCURACY, BALANCED, LOW_POWER, PASSIVE) */
        public String nowQuality;
        /** 지금 화면 밖(bg)에서 요청 중인지 */
        public boolean nowBg;
        public final Set<String> providers = new LinkedHashSet<>();
        /** 켜진 뒤 누적: 가장 짧은 간격, 요청이 실제로 돌아간 시간, 그중 앱이 화면에 있던 시간, 받은 위치 수 */
        public long minInterval = -1;
        public long activeMs;
        public long fgMs;
        public long locations;
        public final Set<String> tags = new LinkedHashSet<>();
    }

    public static Map<String, Pkg> read() {
        String s = Dumper.dump("location");
        if (s == null || s.length() < 50) return null;
        return parse(s);
    }

    private static final Pattern PROVIDER = Pattern.compile("^\\s*(gps|fused|network|passive|gps_hardware)(?: provider)?:\\s*$");
    private static final Pattern AGG = Pattern.compile("^\\s*\\S*?/?([a-zA-Z][\\w]*(?:\\.[\\w]+)+)(?:\\[([^\\]]*)\\])?: min/max interval = (\\S+)/(\\S+), total/active/foreground duration = (\\S+)/(\\S+)/(\\S+), locations = (\\d+)");
    private static final Pattern PKG_TOKEN = Pattern.compile("([a-zA-Z][\\w]*(?:\\.[\\w]+)+)");
    private static final Pattern INTERVAL = Pattern.compile("(?:@|interval=)\\+?([0-9dhms]+)");
    private static final Pattern QUALITY = Pattern.compile("\\b(HIGH_ACCURACY|BALANCED|LOW_POWER|PASSIVE)\\b");
    private static final Pattern PART = Pattern.compile("(\\d+)(ms|d|h|m|s)");

    public static Map<String, Pkg> parse(String text) {
        Map<String, Pkg> out = new HashMap<>();
        String provider = null;
        boolean agg = false;
        try (BufferedReader br = new BufferedReader(new StringReader(text))) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.contains("Historical Aggregate")) {
                    agg = true;
                    continue;
                }
                Matcher pm = PROVIDER.matcher(line);
                if (pm.find()) {
                    provider = pm.group(1);
                    continue;
                }
                if (agg) {
                    Matcher m = AGG.matcher(line);
                    if (m.find()) {
                        Pkg p = get(out, m.group(1));
                        if (m.group(2) != null && !m.group(2).isEmpty()) p.tags.add(m.group(2));
                        long min = dur(m.group(3));
                        if (min > 0 && (p.minInterval < 0 || min < p.minInterval)) p.minInterval = min;
                        p.activeMs += dur(m.group(6));
                        p.fgMs += dur(m.group(7));
                        p.locations += Long.parseLong(m.group(8));
                        if (provider != null) p.providers.add(provider);
                        continue;
                    }
                    if (!line.startsWith(" ") && !line.trim().isEmpty()) agg = false;
                }
                int ri = line.indexOf("Request[");
                if (ri < 0) continue;
                String head = line.substring(0, ri);
                Matcher tm = PKG_TOKEN.matcher(head);
                String pkg = null;
                while (tm.find()) {
                    String t = tm.group(1);
                    if (t.startsWith("android.") || t.contains("server.location")) continue;
                    pkg = t;
                    break;
                }
                if (pkg == null) continue;
                String req = line.substring(ri);
                if (req.contains("PASSIVE") && !req.contains("HIGH_ACCURACY")) continue;
                Pkg p = get(out, pkg);
                Matcher im = INTERVAL.matcher(req);
                if (im.find()) {
                    long iv = dur(im.group(1));
                    if (iv > 0 && (p.nowInterval < 0 || iv < p.nowInterval)) p.nowInterval = iv;
                }
                Matcher qm = QUALITY.matcher(req);
                if (qm.find()) {
                    String q = qm.group(1);
                    if (p.nowQuality == null || rank(q) > rank(p.nowQuality)) p.nowQuality = q;
                }
                if (head.contains("(bg)") || head.contains("background")) p.nowBg = true;
                if (provider != null) p.providers.add(provider);
            }
        } catch (Exception ignored) {
            // 읽은 데까지만
        }
        return out;
    }

    private static int rank(String q) {
        switch (q) {
            case "HIGH_ACCURACY":
                return 3;
            case "BALANCED":
                return 2;
            case "LOW_POWER":
                return 1;
            default:
                return 0;
        }
    }

    private static Pkg get(Map<String, Pkg> out, String pkg) {
        Pkg p = out.get(pkg);
        if (p == null) {
            p = new Pkg();
            p.pkg = pkg;
            out.put(pkg, p);
        }
        return p;
    }

    static long dur(String s) {
        if (s == null) return -1;
        Matcher m = PART.matcher(s);
        long ms = 0;
        boolean any = false;
        while (m.find()) {
            any = true;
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
        return any ? ms : (s.equals("0") ? 0 : -1);
    }
}
