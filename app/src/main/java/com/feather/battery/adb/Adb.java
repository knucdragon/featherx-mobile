package com.feather.battery.adb;

import android.content.Context;

import com.feather.battery.core.L;
import com.feather.battery.core.Prefs;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import io.github.muntashirakon.adb.AdbStream;

/**
 * 처음 한 번: 무선 디버깅으로 폰 자신에게 접속해 권한만 받고 끝냄.
 * 셸 서버를 남겨 두지 않으므로 그 뒤로는 무선 디버깅이 필요 없음.
 */
public final class Adb {
    private Adb() {}

    public static void pair(Context c, String host, int port, String code) throws Exception {
        AdbManager.get(c).pair(host, port, code);
        new Prefs(c).setBool(Prefs.PAIRED, true);
        L.i("adb: paired");
    }

    public static boolean connect(Context c) throws Exception {
        AdbManager m = AdbManager.get(c);
        if (m.isConnected()) return true;
        return m.connectTls(c, 15_000) || m.isConnected();
    }

    /**
     * 셸 명령 실행. 결과는 참고용이라 끝까지 못 읽어도 됨:
     * 명령이 끝나 연결이 닫히면(일부 폰은 오류로 알림) 그대로 끝내고, 15초가 지나면 스트림을 닫고 끝냄.
     */
    public static String exec(Context c, String cmd) throws Exception {
        AdbManager m = AdbManager.get(c);
        AdbStream s = m.openStream("shell:" + cmd);
        Thread guard = new Thread(() -> {
            try {
                Thread.sleep(15_000);
                s.close();
            } catch (Exception ignored) {
            }
        }, "adb-guard");
        guard.setDaemon(true);
        guard.start();
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        try {
            InputStream in = s.openInputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                bo.write(buf, 0, n);
                String sofar = bo.toString(StandardCharsets.UTF_8.name());
                if (sofar.contains("__END__")) break;
            }
        } catch (java.io.IOException e) {
            // 스트림이 닫힘 = 명령이 끝났거나 시간이 다 됨
        } finally {
            guard.interrupt();
            try {
                s.close();
            } catch (Exception ignored) {
            }
        }
        return bo.toString(StandardCharsets.UTF_8.name()).replace("__END__", "").trim();
    }

    /**
     * 받는 권한: 시스템 기록 읽기(DUMP), 사용 정보 접근, 알림.
     * 끝나면 무선 디버깅을 다시 끔 (연결이 끊기며 예외가 날 수 있어 무시).
     */
    public static String grant(Context c) throws Exception {
        String p = c.getPackageName();
        String r = exec(c, "pm grant " + p + " android.permission.DUMP 2>&1; "
                + "pm grant " + p + " android.permission.PACKAGE_USAGE_STATS 2>&1; "
                + "appops set " + p + " GET_USAGE_STATS allow 2>&1; "
                + "pm grant " + p + " android.permission.POST_NOTIFICATIONS 2>&1; echo __END__");
        L.i("adb: grant -> " + r.replace('\n', ' '));
        return r;
    }

    public static void wirelessDebuggingOff(Context c) {
        try {
            exec(c, "settings put global adb_wifi_enabled 0; echo __END__");
        } catch (Exception ignored) {
            // 끄는 순간 연결이 끊김
        }
        disconnect(c);
    }

    public static void disconnect(Context c) {
        try {
            AdbManager.get(c).disconnect();
        } catch (Exception ignored) {
        }
    }
}
