package com.feather.battery.core;

import java.util.Locale;

/** 사람이 읽기 쉬운 시간·크기·비율 */
public final class Fmt {
    private Fmt() {}

    public static String dur(long ms) {
        if (ms < 0) return "-";
        long m = ms / 60000;
        if (ms < 60000) return ms < 1000 ? "1초 미만" : (ms / 1000) + "초";
        if (m < 60) return m + "분";
        long h = m / 60;
        if (h < 24) return h + "시간" + (m % 60 == 0 ? "" : " " + (m % 60) + "분");
        return (h / 24) + "일 " + (h % 24) + "시간";
    }

    /** 칸이 좁을 때: 3분, 5.5시간, 12시간 */
    public static String durShort(long ms) {
        if (ms < 3_600_000L) return Math.max(0, ms / 60000) + "분";
        double h = ms / 3_600_000.0;
        if (h < 10) return String.format(Locale.ROOT, "%.1f", h).replace(".0", "") + "시간";
        return Math.round(h) + "시간";
    }

    public static String ago(long ms) {
        if (ms < 0) return "-";
        if (ms < 60000) return "방금";
        return dur(ms) + " 전";
    }

    /** 몇 초마다 */
    public static String every(long ms) {
        if (ms <= 0) return "-";
        if (ms < 1000) return "1초보다 자주";
        if (ms < 60000) return (ms / 1000) + "초마다";
        if (ms < 3600000) return (ms / 60000) + "분마다";
        return (ms / 3600000) + "시간마다";
    }

    public static String bytes(long b) {
        if (b < 1024) return b + "B";
        if (b < 1024 * 1024) return Math.round(b / 1024.0) + "KB";
        if (b < 1024L * 1024 * 1024) return String.format(Locale.ROOT, "%.1fMB", b / 1048576.0);
        return String.format(Locale.ROOT, "%.2fGB", b / 1073741824.0);
    }

    public static String pct(double p) {
        if (p < 0) return "-";
        if (p < 0.1) return "0.1% 미만";
        if (p < 10) return String.format(Locale.ROOT, "%.1f%%", p);
        return Math.round(p) + "%";
    }
}
