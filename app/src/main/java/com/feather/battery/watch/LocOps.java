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
 * 앱별 위치 확인 기록 (dumpsys appops: 시스템이 앱마다 남기는 권한 사용 기록).
 * 언제 마지막으로 확인했는지, 화면 밖이었는지, 구글 Play 서비스를 거쳤는지, 지금도 계속 받는 중인지.
 */
public final class LocOps {
    private LocOps() {}

    public static final class Pkg {
        public String pkg;
        /** 마지막 위치 확인이 몇 ms 전인지 (모르면 -1) */
        public long lastMs = -1;
        /** 화면 밖(앱이 화면에 없을 때) 마지막 확인이 몇 ms 전인지 (없으면 -1) */
        public long bgMs = -1;
        /** 정확한 위치(GPS급)를 썼는지 */
        public boolean fine;
        /** 구글 Play 서비스 같은 대행 서비스를 거쳐 받았는지 */
        public boolean proxied;
        /** 지금도 위치를 계속 받는 중인지 */
        public boolean running;
        /** 지금 고정밀(배터리 많이 쓰는) 위치를 받는 중인지 */
        public boolean highPower;
        /** 고정밀 위치를 마지막으로 받은 시간(길이) */
        public long highPowerDur = -1;
        public long highPowerAgo = -1;
        /** 앱이 붙인 용도 이름 (있으면) */
        public final Set<String> tags = new LinkedHashSet<>();
        /** 화면 밖에서 확인할 때의 앱 상태 (상주 서비스 fgsvc, 뒤 bg, 쉬는 중 cch) */
        public String bgState;
    }

    public static Map<String, Pkg> read() {
        String s = Dumper.dump("appops");
        if (s == null || s.length() < 50) return null;
        return parse(s);
    }

    private static final Pattern PKG = Pattern.compile("^\\s*Package (\\S+?):?\\s*$");
    private static final Pattern OP = Pattern.compile("^\\s*([A-Z_]+) \\((?:allow|ignore|deny|default|foreground|errored)");
    private static final Pattern TAG = Pattern.compile("^\\s*(\\S+)=\\[\\s*$");
    private static final Pattern ACCESS = Pattern.compile("Access: \\[([a-z]+)-([a-z]+)\\][^(\\n]*\\((-?\\+?[0-9dhms]+)\\)(?:.*?duration=\\+?([0-9dhms]+))?");
    private static final Pattern PART = Pattern.compile("(\\d+)(ms|d|h|m|s)");

    public static Map<String, Pkg> parse(String text) {
        Map<String, Pkg> out = new HashMap<>();
        String pkg = null;
        String op = null;
        String tag = null;
        try (BufferedReader br = new BufferedReader(new StringReader(text))) {
            String line;
            while ((line = br.readLine()) != null) {
                Matcher m = PKG.matcher(line);
                if (m.find()) {
                    pkg = m.group(1);
                    op = null;
                    tag = null;
                    continue;
                }
                if (line.trim().startsWith("Uid ")) {
                    pkg = null;
                    op = null;
                    continue;
                }
                if (pkg == null) continue;
                m = OP.matcher(line);
                if (m.find()) {
                    op = m.group(1);
                    tag = null;
                    continue;
                }
                if (op == null || !isLoc(op)) continue;
                m = TAG.matcher(line);
                if (m.find()) {
                    tag = m.group(1);
                    continue;
                }
                Pkg p = null;
                if (line.contains("Running")) {
                    p = get(out, pkg);
                    if (op.equals("MONITOR_HIGH_POWER_LOCATION")) p.highPower = true;
                    else p.running = true;
                }
                m = ACCESS.matcher(line);
                if (!m.find()) continue;
                if (p == null) p = get(out, pkg);
                String state = m.group(1);
                String flags = m.group(2);
                long ago = dur(m.group(3));
                long len = m.group(4) == null ? -1 : dur(m.group(4));
                if (op.equals("MONITOR_HIGH_POWER_LOCATION")) {
                    if (p.highPowerAgo < 0 || ago < p.highPowerAgo) {
                        p.highPowerAgo = ago;
                        p.highPowerDur = len;
                    }
                    continue;
                }
                if (op.equals("MONITOR_LOCATION")) continue;
                if (flags.endsWith("pd")) p.proxied = true;
                if (op.equals("FINE_LOCATION")) p.fine = true;
                if (tag != null && !tag.equals("null") && !tag.equals("default")) p.tags.add(tag);
                if (p.lastMs < 0 || ago < p.lastMs) p.lastMs = ago;
                if (!state.equals("top") && !state.equals("pers")) {
                    if (p.bgMs < 0 || ago < p.bgMs) {
                        p.bgMs = ago;
                        p.bgState = state;
                    }
                }
            }
        } catch (Exception ignored) {
            // 읽은 데까지만
        }
        return out;
    }

    private static boolean isLoc(String op) {
        return op.equals("FINE_LOCATION") || op.equals("COARSE_LOCATION") || op.equals("MONITOR_LOCATION")
                || op.equals("MONITOR_HIGH_POWER_LOCATION");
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

    /** "-1h2m3s4ms" → ms */
    static long dur(String s) {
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
        return any ? ms : -1;
    }
}
