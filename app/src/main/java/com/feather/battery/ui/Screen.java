package com.feather.battery.ui;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.feather.battery.R;
import com.feather.battery.core.L;

/** 화면 공통 틀: 제목, 세로 스크롤, 자료는 작업 스레드에서 모은 뒤 그림 */
public abstract class Screen extends Activity {
    protected LinearLayout root;
    protected volatile boolean alive;
    private boolean loading;
    private boolean again;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        Ui.apply(this);
        super.onCreate(savedInstanceState);
        Ui.edgeToEdgeColors(this);
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Ui.BG);
        sv.setFitsSystemWindows(true);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 16);
        root.setPadding(p, Ui.dp(this, 8), p, Ui.dp(this, 48));
        sv.addView(root);
        setContentView(sv);
    }

    protected abstract String screenTitle();

    protected String screenSub() {
        return null;
    }

    protected boolean showBack() {
        return true;
    }

    /** 제목이 앱 이름처럼 바뀌는 글이면 true (본문 글꼴로 씀: 제목 글꼴은 화면에 쓰는 글자만 담아 가볍게 함) */
    protected boolean plainTitle() {
        return false;
    }

    /** 작업 스레드: 자료 모으기 */
    protected abstract void load();

    /** 화면 스레드: 그리기 (root는 비워진 뒤 header()까지 그려진 상태) */
    protected abstract void render();

    @Override
    protected void onResume() {
        super.onResume();
        alive = true;
        refresh();
    }

    @Override
    protected void onPause() {
        alive = false;
        super.onPause();
    }

    protected void refresh() {
        if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
            runOnUiThread(this::refresh);
            return;
        }
        if (loading) {
            again = true;
            return;
        }
        loading = true;
        if (root.getChildCount() == 0) {
            header();
            LinearLayout c = Ui.card(this);
            c.addView(Ui.text(this, "기록을 읽는 중…", 15, Ui.SUB, false));
            root.addView(c);
        }
        new Thread(() -> {
            try {
                load();
            } catch (Throwable t) {
                L.w("load", t);
            }
            runOnUiThread(() -> {
                loading = false;
                if (isFinishing() || isDestroyed()) return;
                root.removeAllViews();
                header();
                try {
                    render();
                } catch (Throwable t) {
                    L.w("render", t);
                    root.addView(Ui.box(this, "화면을 그리다 문제가 생겼어요: " + t.getClass().getSimpleName(), Ui.WARN_SOFT, Ui.WARN));
                }
                if (again) {
                    again = false;
                    refresh();
                }
            });
        }, "load").start();
    }

    /** 자료를 다시 읽지 않고 화면만 다시 그림 (더 보기·접기 등) */
    protected void redraw() {
        if (isFinishing() || isDestroyed()) return;
        root.removeAllViews();
        header();
        try {
            render();
        } catch (Throwable t) {
            L.w("render", t);
        }
    }

    protected void header() {
        LinearLayout r = Ui.row(this);
        r.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 16));
        if (showBack()) {
            ImageView back = new ImageView(this);
            back.setImageResource(R.drawable.ic_back);
            back.setColorFilter(Ui.TEXT);
            back.setContentDescription("뒤로");
            int s = Ui.dp(this, 40);
            back.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6));
            back.setOnClickListener(v -> finish());
            r.addView(back, new LinearLayout.LayoutParams(s, s));
        }
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(showBack() ? Ui.dp(this, 6) : Ui.dp(this, 4), 0, 0, 0);
        TextView title = plainTitle() ? Ui.text(this, screenTitle(), 22, Ui.TEXT, true) : Ui.heading(this, screenTitle(), 24);
        t.addView(title);
        String sub = screenSub();
        if (sub != null) t.addView(Ui.text(this, sub, 14, Ui.SUB, false));
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        r.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(r);
    }
}
