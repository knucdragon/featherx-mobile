package com.feather.battery.adb;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;

import com.feather.battery.R;
import com.feather.battery.core.L;
import com.feather.battery.core.Perms;
import com.feather.battery.ui.MainActivity;
import com.feather.battery.ui.SetupActivity;
import com.feather.battery.watch.Monitor;

import io.github.muntashirakon.adb.android.AdbMdns;

/**
 * 처음 한 번만 쓰는 무선 디버깅 페어링 도우미.
 * 설정 화면의 '페어링 코드로 기기 페어링' 창을 띄워 둔 채로 알림창에서 6자리 코드를 넣으면
 * 권한(시스템 기록 읽기)을 받고 무선 디버깅을 다시 끈 뒤 스스로 꺼짐.
 */
public class PairingService extends Service {
    public static final String ACTION_START = "com.feather.battery.PAIR_START";
    public static final String ACTION_CODE = "com.feather.battery.PAIR_CODE";
    public static final String ACTION_STOP = "com.feather.battery.PAIR_STOP";
    public static final String DONE = "com.feather.battery.PAIR_DONE";
    /** 자동 시험 전용 (앱 안에서만 보낼 수 있음) */
    public static final String EXTRA_TEST_CODE = "test_code";
    private static final String KEY_CODE = "code";
    private static final String CHANNEL = "pairing";
    private static final int NID = 21;

    /** 설정 화면에 보여 줄 지금 단계 (null이면 시작 전) */
    public static volatile String state;

    private AdbMdns mdns;
    private volatile String host = "127.0.0.1";
    private volatile int port = -1;
    private volatile boolean busy;

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationChannel ch = new NotificationChannel(CHANNEL, "정밀 감시 연결 (처음 한 번)",
                NotificationManager.IMPORTANCE_HIGH);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            state = null;
            finish(null);
            return START_NOT_STICKY;
        }
        if (ACTION_CODE.equals(action)) {
            foreground(simple("연결하는 중…", false));
            Bundle r = RemoteInput.getResultsFromIntent(intent);
            CharSequence code = r == null ? null : r.getCharSequence(KEY_CODE);
            if (code == null) code = intent.getStringExtra(EXTRA_TEST_CODE);
            if (code != null && !busy && port <= 0) {
                state = "아직 페어링 창을 못 찾았어요. 무선 디버깅 → '페어링 코드로 기기 페어링'을 연 상태에서 코드를 넣어 주세요";
                notifyNow(askCode(state));
                startDiscovery();
            } else if (code != null && !busy) {
                busy = true;
                String c = code.toString().replaceAll("\\s", "");
                new Thread(() -> pairAndGrant(c), "pairing").start();
            } else if (!busy) {
                notifyNow(askCode("화면에 보이는 6자리 코드를 여기에 입력하세요"));
            }
            return START_NOT_STICKY;
        }
        foreground(searching());
        // 개발자 옵션 화면이 열린 뒤 위쪽 팝업으로 한 번 더 보여 줌
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            if (!busy && port <= 0) notifyNow(searching());
        }, 900);
        if (state == null || state.startsWith("실패") || state.equals("완료")) {
            state = "'페어링 코드로 기기 페어링' 창을 기다리는 중";
        }
        startDiscovery();
        return START_NOT_STICKY;
    }

    private void startDiscovery() {
        if (mdns != null) return;
        mdns = new AdbMdns(this, AdbMdns.SERVICE_TYPE_TLS_PAIRING, (addr, p) -> {
            if (p > 0) {
                port = p;
                if (addr != null) host = addr.getHostAddress();
                L.i("pairing: found port " + p);
                if (!busy) {
                    state = "코드 입력 준비됨 — 알림창의 '코드 입력'에 6자리를 넣어 주세요";
                    notifyNow(askCode("화면에 보이는 6자리 코드를 여기에 입력하세요"));
                }
            }
        });
        mdns.start();
    }

    private void pairAndGrant(String code) {
        state = "연결하는 중…";
        notifyNow(simple("연결하는 중…", false));
        try {
            Exception last = null;
            boolean paired = false;
            for (String h : new String[]{"127.0.0.1", host}) {
                try {
                    Adb.pair(this, h, port, code);
                    paired = true;
                    break;
                } catch (Exception e) {
                    last = e;
                }
            }
            if (!paired) throw last != null ? last : new IllegalStateException("pair failed");
            L.i("pairing: paired");
            state = "페어링 완료. 권한을 받는 중…";
            notifyNow(simple("페어링 완료. 권한을 받는 중…", false));
            boolean connected = false;
            for (int i = 0; i < 6 && !connected; i++) {
                try {
                    connected = Adb.connect(this);
                } catch (Exception e) {
                    last = e;
                    Thread.sleep(1500);
                }
            }
            if (!connected) throw last != null ? last : new IllegalStateException("connect failed");
            Adb.grant(this);
            boolean ok = Perms.dump(this);
            if (ok) Adb.wirelessDebuggingOff(this);
            else Adb.disconnect(this);
            L.i("pairing: grant dump=" + ok + " usage=" + Perms.usage(this));
            if (!ok) throw new IllegalStateException("grant failed");
            // 첫 기준점 기록
            Monitor.tick(this, true);
            state = "완료";
            finish("정밀 감시 준비 완료! 무선 디버깅은 다시 꺼 뒀어요. 이제 개발자 옵션을 꺼도 돼요.");
        } catch (Exception e) {
            L.w("pairing failed", e);
            busy = false;
            boolean paired = new com.feather.battery.core.Prefs(this).bool(com.feather.battery.core.Prefs.PAIRED, false);
            String why = paired ? "권한을 받지 못했어요. 무선 디버깅이 켜져 있는지 확인하고 '다시 연결'을 눌러 주세요"
                    : "코드가 틀렸거나 시간이 지났어요. 새 코드를 다시 입력해 주세요";
            state = "실패: " + why;
            if (paired) finish(why);
            else notifyNow(askCode(why));
        }
    }

    /** 페어링은 됐는데 권한을 못 받은 경우 다시 시도 (무선 디버깅이 켜져 있어야 함) */
    public static String retryGrant(android.content.Context c) {
        try {
            boolean connected = false;
            Exception last = null;
            for (int i = 0; i < 3 && !connected; i++) {
                try {
                    connected = Adb.connect(c);
                } catch (Exception e) {
                    last = e;
                    Thread.sleep(1500);
                }
            }
            if (!connected) return "FAIL connect " + (last == null ? "" : last.getMessage());
            Adb.grant(c);
            boolean ok = Perms.dump(c);
            if (ok) Adb.wirelessDebuggingOff(c);
            else Adb.disconnect(c);
            if (ok) Monitor.tick(c, true);
            return ok ? "OK" : "FAIL grant";
        } catch (Exception e) {
            return "FAIL " + e.getMessage();
        }
    }

    private void finish(String message) {
        if (mdns != null) {
            mdns.stop();
            mdns = null;
        }
        sendBroadcast(new Intent(DONE).setPackage(getPackageName()));
        stopForeground(STOP_FOREGROUND_REMOVE);
        if (message != null) {
            PendingIntent openMain = PendingIntent.getActivity(this, 1,
                    new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE);
            getSystemService(NotificationManager.class).notify(NID + 1,
                    base().setContentText(message).setStyle(new Notification.BigTextStyle().bigText(message))
                            .setContentIntent(openMain).setAutoCancel(true).build());
        }
        stopSelf();
    }

    private void foreground(Notification n) {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NID, n);
        }
    }

    private void notifyNow(Notification n) {
        getSystemService(NotificationManager.class).notify(NID, n);
    }

    private Notification.Builder base() {
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, SetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_feather)
                .setContentTitle("깃털 배터리 · 정밀 감시 연결")
                .setContentIntent(open);
    }

    private Notification.Action stopAction() {
        PendingIntent stop = PendingIntent.getService(this, 8,
                new Intent(this, PairingService.class).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(null, "그만하기", stop).build();
    }

    private Notification searching() {
        String t = "① '무선 디버깅' 스위치 켜기 → '이 네트워크에서 항상 허용' 체크 → '허용'\n"
                + "② '무선 디버깅' 글자를 눌러 들어가기\n"
                + "③ '페어링 코드로 기기 페어링' 누르기\n"
                + "④ 6자리 코드가 보이면 이 알림이 다시 떠요. '코드 입력'에 넣으세요";
        return base().setContentTitle("다음에 할 일 · 무선 디버깅 페어링").setContentText("'무선 디버깅'을 켜고 '페어링 코드로 기기 페어링'")
                .setStyle(new Notification.BigTextStyle().bigText(t)).setOngoing(true).addAction(stopAction()).build();
    }

    private Notification simple(String text, boolean autoCancel) {
        return base().setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
                .setOngoing(!autoCancel).setAutoCancel(autoCancel).build();
    }

    private Notification askCode(String text) {
        RemoteInput input = new RemoteInput.Builder(KEY_CODE).setLabel("페어링 코드 6자리").build();
        PendingIntent pi = PendingIntent.getService(this, 7,
                new Intent(this, PairingService.class).setAction(ACTION_CODE),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
        Notification.Action action = new Notification.Action.Builder(null, "코드 입력", pi)
                .addRemoteInput(input).build();
        return base().setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
                .setOngoing(true).addAction(action).addAction(stopAction()).build();
    }

    @Override
    public void onDestroy() {
        if (mdns != null) mdns.stop();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
