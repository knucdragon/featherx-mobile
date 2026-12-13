package com.feather.battery.core;

import android.os.IBinder;
import android.os.ParcelFileDescriptor;

import org.lsposed.hiddenapibypass.HiddenApiBypass;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;

/**
 * 시스템이 이미 모아 둔 기록(dumpsys)을 앱이 직접 읽음. DUMP 권한 필요.
 * 셸·서버를 띄우지 않고 시스템 서비스에 한 번 묻고 끝냄 (가볍게).
 */
public final class Dumper {
    private static final int MAX = 12 * 1024 * 1024;

    private Dumper() {}

    public static String dump(String service, String... args) {
        ParcelFileDescriptor[] pipe = null;
        try {
            HiddenApiBypass.addHiddenApiExemptions("Landroid/os/ServiceManager;");
            Class<?> sm = Class.forName("android.os.ServiceManager");
            IBinder b = (IBinder) sm.getMethod("getService", String.class).invoke(null, service);
            if (b == null) return null;
            pipe = ParcelFileDescriptor.createPipe();
            final ParcelFileDescriptor write = pipe[1];
            Thread t = new Thread(() -> {
                try {
                    b.dump(write.getFileDescriptor(), args);
                } catch (Throwable e) {
                    L.w("dump " + service, e);
                } finally {
                    try {
                        write.close();
                    } catch (Exception ignored) {
                    }
                }
            }, "dump");
            t.start();
            final ParcelFileDescriptor read = pipe[0];
            final boolean[] finished = new boolean[1];
            Thread guard = new Thread(() -> {
                try {
                    Thread.sleep(45_000);
                } catch (InterruptedException ignored) {
                    return;
                }
                if (!finished[0]) {
                    L.i("dump timeout: " + service);
                    try {
                        read.close();
                    } catch (Exception ignored) {
                    }
                }
            }, "dump-guard");
            guard.setDaemon(true);
            guard.start();
            ByteArrayOutputStream bo = new ByteArrayOutputStream(256 * 1024);
            try (FileInputStream in = new FileInputStream(read.getFileDescriptor())) {
                byte[] buf = new byte[32768];
                int n;
                while ((n = in.read(buf)) > 0) {
                    if (bo.size() < MAX) bo.write(buf, 0, n);
                }
            }
            finished[0] = true;
            guard.interrupt();
            t.join(5000);
            String s = bo.toString(StandardCharsets.UTF_8.name());
            if (s.startsWith("Permission Denial")) {
                L.i("dump denied: " + service);
                return null;
            }
            return s;
        } catch (Throwable e) {
            L.w("dump failed " + service, e);
            return null;
        } finally {
            if (pipe != null) {
                try {
                    pipe[0].close();
                } catch (Exception ignored) {
                }
            }
        }
    }
}
