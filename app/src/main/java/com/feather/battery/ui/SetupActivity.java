package com.feather.battery.ui;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.feather.battery.adb.PairingService;
import com.feather.battery.core.Perms;
import com.feather.battery.core.Prefs;

/**
 * 정밀 감시 켜기 (처음 한 번만). 단계마다 자동으로 확인해서 끝난 단계는 접고 다음 단계만 펼침.
 * 알림 허용 → (삼성) 자동 차단 잠시 끄기 → 개발자 옵션 → 와이파이 → 무선 디버깅 페어링 → 완료
 */
public class SetupActivity extends Screen {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private String lastSig = "";
    private volatile boolean retrying;
    private String retryError;
    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            if (!sig().equals(lastSig)) refresh();
            ui.postDelayed(this, 2000);
        }
    };
    private final BroadcastReceiver done = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refresh();
        }
    };

    @Override
    protected String screenTitle() {
        return "정밀 감시 켜기";
    }

    @Override
    protected String screenSub() {
        return "처음 한 번만 하면 돼요 (5분쯤)";
    }

    @Override
    protected void onResume() {
        super.onResume();
        registerReceiver(done, new IntentFilter(PairingService.DONE), RECEIVER_NOT_EXPORTED);
        ui.postDelayed(poll, 2000);
    }

    @Override
    protected void onPause() {
        ui.removeCallbacks(poll);
        unregisterReceiver(done);
        super.onPause();
    }

    @Override
    protected void load() {
    }

    private String sig() {
        return Perms.notifications(this) + "|" + Perms.developerOptions(this) + "|" + wifi() + "|"
                + new Prefs(this).bool(Prefs.PAIRED, false) + "|" + Perms.dump(this) + "|" + PairingService.state + "|" + retrying;
    }

    private boolean wifi() {
        ConnectivityManager cm = getSystemService(ConnectivityManager.class);
        if (cm == null) return false;
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities nc = cm.getNetworkCapabilities(n);
            if (nc != null && nc.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return true;
        }
        return false;
    }

    private static final int NOTI = 0, DEV = 1, WIFI = 2, PAIR = 3, DONE = 4;

    @Override
    protected void render() {
        lastSig = sig();
        boolean noti = Perms.notifications(this);
        boolean dev = Perms.developerOptions(this);
        boolean wf = wifi();
        boolean ok = Perms.dump(this);
        boolean paired = new Prefs(this).bool(Prefs.PAIRED, false);
        int now = ok ? DONE : !noti ? NOTI : !dev ? DEV : !wf ? WIFI : PAIR;

        if (now == DONE) {
            LinearLayout c = Ui.card(this);
            LinearLayout r = Ui.row(this);
            r.addView(Ui.emojiBadge(this, "🎉", Ui.OK_SOFT, 44));
            LinearLayout t = new LinearLayout(this);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setPadding(Ui.dp(this, 12), 0, 0, 0);
            t.addView(Ui.text(this, "정밀 감시 준비 완료!", 17, Ui.TEXT, true));
            t.addView(Ui.text(this, "이제 배터리·위치를 쓴 이유까지 볼 수 있어요.", 14, Ui.SUB, false));
            r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            c.addView(r);
            c.addView(Ui.box(this, "마무리로 하면 좋은 일\n"
                    + "① 개발자 옵션 끄기: 설정 → 개발자 옵션 맨 위 스위치 (은행 앱이 막히지 않게)\n"
                    + (Perms.isSamsung() ? "② 자동 차단 다시 켜기: 설정 → 보안 및 개인정보 보호 → 자동 차단\n" : "")
                    + "무선 디버깅은 앱이 이미 꺼 뒀어요. 혹시 정밀 감시가 풀리면 첫 화면에서 알려 드려요.", Ui.GRAY_SOFT, Ui.SUB));
            Button dv = Ui.small(this, "개발자 옵션 열기 (끄러 가기)", false);
            dv.setOnClickListener(v -> openSettings(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)));
            c.addView(dv);
            Button fin = Ui.button(this, "다 됐어요", true);
            fin.setOnClickListener(v -> finish());
            c.addView(fin);
            root.addView(c);
            return;
        }

        LinearLayout intro = Ui.card(this);
        intro.addView(Ui.text(this, "폰에 들어 있는 '무선 디버깅' 기능으로 이 앱에 '시스템 기록 읽기' 권한을 한 번 줘요. "
                + "루팅이나 컴퓨터는 필요 없어요. 받은 뒤에는 무선 디버깅·개발자 옵션을 다시 꺼도 돼요.", 15, Ui.TEXT, false));
        root.addView(intro);
        if (Perms.isSamsung()) {
            LinearLayout ab = Ui.card(this);
            ab.addView(Ui.cardTitle(this, "먼저: 삼성 '자동 차단' 잠시 끄기"));
            ab.addView(Ui.text(this, "자동 차단이 켜져 있으면 개발자 옵션의 디버깅 스위치가 잠겨요. "
                    + "설정 → 보안 및 개인정보 보호 → 자동 차단(또는 '보안 위험 자동 차단')을 잠시 끄고, 다 끝나면 다시 켜세요.",
                    14, Ui.SUB, false));
            Button b = Ui.small(this, "보안 설정 열기", false);
            b.setOnClickListener(v -> openSettings(new Intent(Settings.ACTION_SECURITY_SETTINGS)));
            ab.addView(b);
            root.addView(ab);
        }
        root.addView(step(1, "알림 허용", noti, now == NOTI, c -> {
            c.addView(body("페어링 코드는 알림창에서 넣어요. 먼저 알림을 허용해 주세요."));
            Button b = Ui.button(this, "알림 허용하기", true);
            b.setOnClickListener(v -> requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2));
            c.addView(b);
        }));
        root.addView(step(2, "개발자 옵션 켜기", dev, now == DEV, c -> {
            c.addView(body(Perms.isSamsung()
                    ? "① 설정 → 휴대전화 정보 → 소프트웨어 정보로 가요\n② '빌드번호'를 7번 톡톡 눌러요\n③ 잠금 화면 비밀번호를 넣으면 켜져요"
                    : "① 설정 → 휴대전화 정보로 가요\n② '빌드 번호'를 7번 톡톡 눌러요\n③ 잠금 화면 비밀번호를 넣으면 켜져요"));
            c.addView(Ui.box(this, "다 되면 이 화면으로 돌아오세요. 자동으로 다음 단계로 넘어가요.", Ui.GRAY_SOFT, Ui.SUB));
            Button b = Ui.button(this, "휴대전화 정보 열기", true);
            b.setOnClickListener(v -> openSettings(new Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)));
            c.addView(b);
        }));
        root.addView(step(3, "와이파이 연결", wf, now == WIFI, c -> {
            c.addView(body("무선 디버깅은 와이파이에 연결돼 있어야 켜져요. 집이나 회사 와이파이에 연결해 주세요."));
            Button b = Ui.button(this, "와이파이 설정 열기", true);
            b.setOnClickListener(v -> openSettings(new Intent(Settings.ACTION_WIFI_SETTINGS)));
            c.addView(b);
        }));
        root.addView(step(4, "무선 디버깅 페어링", false, now == PAIR, c -> {
            if (paired) {
                c.addView(body("페어링은 됐는데 권한을 아직 못 받았어요. 개발자 옵션에서 '무선 디버깅'이 켜져 있는지 확인하고 아래 버튼을 눌러 주세요."));
                if (retryError != null) c.addView(Ui.box(this, retryError, Ui.WARN_SOFT, Ui.WARN));
                Button r = Ui.button(this, retrying ? "연결하는 중…" : "다시 연결", true);
                r.setEnabled(!retrying);
                r.setOnClickListener(v -> {
                    retrying = true;
                    retryError = null;
                    refresh();
                    new Thread(() -> {
                        String res = PairingService.retryGrant(this);
                        retrying = false;
                        if (!res.startsWith("OK")) retryError = "아직 안 됐어요. 무선 디버깅을 켜고 다시 눌러 주세요. 계속 안 되면 아래 '처음부터 다시 페어링'을 눌러 주세요.";
                        refresh();
                    }).start();
                });
                c.addView(r);
                Button again = Ui.textButton(this, "처음부터 다시 페어링");
                again.setOnClickListener(v -> {
                    new Prefs(this).setBool(Prefs.PAIRED, false);
                    refresh();
                });
                c.addView(again);
                return;
            }
            c.addView(body("① 아래 버튼을 눌러 개발자 옵션을 열어요\n"
                    + "② '무선 디버깅'을 켜고, 묻는 창에서 '이 네트워크에서 항상 허용'에 체크한 뒤 '허용'\n"
                    + "③ '무선 디버깅' 글자를 눌러 들어가서 '페어링 코드로 기기 페어링'을 눌러요\n"
                    + "④ 6자리 코드가 보이면 화면 위에서 알림창을 내려 '깃털 배터리' 알림의 '코드 입력'에 넣어요"));
            String st = PairingService.state;
            if (st != null) {
                boolean bad = st.startsWith("실패") || st.contains("다시");
                c.addView(Ui.box(this, "지금: " + st, bad ? Ui.WARN_SOFT : Ui.ACCENT_SOFT, bad ? Ui.WARN : Ui.ACCENT));
            }
            Button b = Ui.button(this, st == null ? "개발자 옵션 열고 시작하기" : "개발자 옵션 다시 열기", true);
            b.setOnClickListener(v -> {
                startForegroundService(new Intent(this, PairingService.class).setAction(PairingService.ACTION_START));
                openDeveloperOptions();
            });
            c.addView(b);
        }));
    }

    interface Body {
        void fill(LinearLayout card);
    }

    private LinearLayout step(int n, String title, boolean ok, boolean open, Body body) {
        LinearLayout c = Ui.card(this);
        LinearLayout r = Ui.row(this);
        TextView num = Ui.text(this, ok ? "✓" : String.valueOf(n), 14, ok || open ? 0xFFFFFFFF : Ui.SUB, true);
        num.setGravity(android.view.Gravity.CENTER);
        num.setBackground(Ui.round(ok ? Ui.OK : open ? Ui.ACCENT : Ui.LINE, Ui.dp(this, 14)));
        r.addView(num, new LinearLayout.LayoutParams(Ui.dp(this, 28), Ui.dp(this, 28)));
        TextView t = Ui.text(this, title, 17, ok || open ? Ui.TEXT : Ui.SUB, true);
        t.setPadding(Ui.dp(this, 12), 0, 0, 0);
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (ok) r.addView(Ui.text(this, "완료", 13, Ui.OK, true));
        c.addView(r);
        if (open) body.fill(c);
        return c;
    }

    private TextView body(String s) {
        TextView b = Ui.text(this, s, 15, Ui.TEXT, false);
        b.setPadding(0, Ui.dp(this, 12), 0, 0);
        return b;
    }

    private void openDeveloperOptions() {
        Intent i = new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
        // 설정 앱이 지원하면 '무선 디버깅' 항목을 바로 강조해 줌
        Bundle args = new Bundle();
        args.putString(":settings:fragment_args_key", "toggle_adb_wireless");
        i.putExtra(":settings:fragment_args_key", "toggle_adb_wireless");
        i.putExtra(":settings:show_fragment_args", args);
        openSettings(i);
    }

    private void openSettings(Intent i) {
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        refresh();
    }
}
