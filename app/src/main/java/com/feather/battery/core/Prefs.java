package com.feather.battery.core;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

/** 작은 설정 값 저장 */
public final class Prefs {
    public static final String ALERTS = "alerts";
    /** '괜찮아요'로 둔 앱 (배터리·위치 따로) */
    public static final String OK_BAT = "ok_bat";
    public static final String OK_LOC = "ok_loc";
    public static final String PAIRED = "paired";

    private final SharedPreferences sp;

    public Prefs(Context c) {
        sp = c.getSharedPreferences("feather", Context.MODE_PRIVATE);
    }

    public boolean bool(String k, boolean def) {
        return sp.getBoolean(k, def);
    }

    public void setBool(String k, boolean v) {
        sp.edit().putBoolean(k, v).apply();
    }

    public long getLong(String k, long def) {
        return sp.getLong(k, def);
    }

    public void putLong(String k, long v) {
        sp.edit().putLong(k, v).apply();
    }

    public String str(String k, String def) {
        return sp.getString(k, def);
    }

    public void putStr(String k, String v) {
        sp.edit().putString(k, v).apply();
    }

    public Set<String> set(String k) {
        return new HashSet<>(sp.getStringSet(k, new HashSet<>()));
    }

    public void addTo(String k, String v) {
        Set<String> s = set(k);
        s.add(v);
        sp.edit().putStringSet(k, s).apply();
    }

    public void removeFrom(String k, String v) {
        Set<String> s = set(k);
        s.remove(v);
        sp.edit().putStringSet(k, s).apply();
    }

    /** 같은 알림을 너무 자주 보내지 않게: gap 안에 이미 보냈으면 false */
    public boolean once(String key, long gapMs) {
        long last = getLong("n_" + key, 0);
        long now = System.currentTimeMillis();
        if (now - last < gapMs) return false;
        putLong("n_" + key, now);
        return true;
    }
}
