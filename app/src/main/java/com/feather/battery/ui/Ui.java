package com.feather.battery.ui;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import com.feather.battery.R;

/** 화면 공통 스타일 (제목 페이퍼로지, 본문 프리텐다드, 아이콘 토스페이스, 카드형) */
public final class Ui {
    // 색 (밝은 화면 기준값, 어두운 화면이면 apply()에서 바뀜)
    public static int BG = 0xFFF2F4F6;
    public static int CARD = 0xFFFFFFFF;
    public static int TEXT = 0xFF191F28;
    public static int SUB = 0xFF6B7684;
    public static int FAINT = 0xFF8B95A1;
    public static int ACCENT = 0xFF3182F6;
    public static int ACCENT_SOFT = 0xFFE8F3FF;
    public static int WARN_SOFT = 0xFFFFF4E5;
    public static int WARN = 0xFFB25E00;
    public static int BAD = 0xFFE42939;
    public static int BAD_SOFT = 0xFFFFEEEE;
    public static int OK = 0xFF00A661;
    public static int OK_SOFT = 0xFFE5F8EF;
    public static int MINT = 0xFF12B886;
    public static int LINE = 0xFFE5E8EB;
    public static int GRAY_SOFT = 0xFFF2F4F6;
    /** 화면 설명 상자 */
    public static int EXPLAIN = 0xFFF9FAFB;
    /** 누를 때 물결 색 */
    public static int RIPPLE = 0x22000000;
    public static boolean dark;

    /** 시스템(또는 앱 설정)의 밝음·어두움에 맞춰 색을 정함. 화면을 만들기 전에 부름 */
    public static void apply(Context c) {
        int mode = c.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        dark = mode == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        if (dark) {
            BG = 0xFF17171C;
            CARD = 0xFF222229;
            TEXT = 0xFFECEEF1;
            SUB = 0xFFA5ACB6;
            FAINT = 0xFF838A95;
            ACCENT = 0xFF4D97FF;
            ACCENT_SOFT = 0xFF1C2B40;
            WARN_SOFT = 0xFF3B2D1A;
            WARN = 0xFFFFB547;
            BAD = 0xFFFF5F6D;
            BAD_SOFT = 0xFF3D2024;
            OK = 0xFF2FD08A;
            OK_SOFT = 0xFF163425;
            MINT = 0xFF2BD3A0;
            LINE = 0xFF33343C;
            GRAY_SOFT = 0xFF2C2D34;
            EXPLAIN = 0xFF1F2026;
            RIPPLE = 0x26FFFFFF;
        } else {
            BG = 0xFFF2F4F6;
            CARD = 0xFFFFFFFF;
            TEXT = 0xFF191F28;
            SUB = 0xFF6B7684;
            FAINT = 0xFF8B95A1;
            ACCENT = 0xFF3182F6;
            ACCENT_SOFT = 0xFFE8F3FF;
            WARN_SOFT = 0xFFFFF4E5;
            WARN = 0xFFB25E00;
            BAD = 0xFFE42939;
            BAD_SOFT = 0xFFFFEEEE;
            OK = 0xFF00A661;
            OK_SOFT = 0xFFE5F8EF;
            MINT = 0xFF12B886;
            LINE = 0xFFE5E8EB;
            GRAY_SOFT = 0xFFF2F4F6;
            EXPLAIN = 0xFFF9FAFB;
            RIPPLE = 0x22000000;
        }
    }

    /** 밝은 화면용 옅은 바탕색을 어두운 화면에 맞게 바꿈 (메뉴 아이콘 바탕 등) */
    public static int tint(int light) {
        if (!dark) return light;
        int[] d = {255 - ((light >> 16) & 0xff), 255 - ((light >> 8) & 0xff), 255 - (light & 0xff)};
        int max = Math.max(d[0], Math.max(d[1], d[2]));
        int[] base = {0x2A, 0x2B, 0x32};
        int[] out = new int[3];
        for (int i = 0; i < 3; i++) out[i] = Math.min(255, base[i] + Math.round((max - d[i]) * 1.6f));
        return 0xFF000000 | (out[0] << 16) | (out[1] << 8) | out[2];
    }

    private static Typeface regular;
    private static Typeface bold;
    private static Typeface title;
    private static Typeface titleMedium;
    private static Typeface emoji;

    private Ui() {}

    public static int dp(Context c, float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics()));
    }

    private static Typeface font(Context c, int id, Typeface fallback) {
        try {
            return c.getResources().getFont(id);
        } catch (Exception e) {
            return fallback;
        }
    }

    public static Typeface regular(Context c) {
        if (regular == null) regular = font(c, R.font.pretendard_regular, Typeface.DEFAULT);
        return regular;
    }

    public static Typeface bold(Context c) {
        if (bold == null) bold = font(c, R.font.pretendard_bold, Typeface.DEFAULT_BOLD);
        return bold;
    }

    public static Typeface title(Context c) {
        if (title == null) title = font(c, R.font.paperlogy_bold, bold(c));
        return title;
    }

    public static Typeface titleMedium(Context c) {
        if (titleMedium == null) titleMedium = font(c, R.font.paperlogy_bold, bold(c));
        return titleMedium;
    }

    public static Typeface emojiFont(Context c) {
        if (emoji == null) emoji = font(c, R.font.tossface, Typeface.DEFAULT);
        return emoji;
    }

    public static GradientDrawable round(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    public static TextView text(Context c, String s, float sp, int color, boolean isBold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(isBold ? bold(c) : regular(c));
        t.setLineSpacing(0, 1.25f);
        return t;
    }

    /** 제목 글자 (페이퍼로지) */
    public static TextView heading(Context c, String s, float sp) {
        TextView t = text(c, s, sp, TEXT, true);
        t.setTypeface(title(c));
        t.setLineSpacing(0, 1.1f);
        return t;
    }

    /** 토스페이스 이모지 */
    public static TextView emoji(Context c, String e, float sp) {
        TextView t = new TextView(c);
        t.setText(e);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTypeface(emojiFont(c));
        t.setIncludeFontPadding(false);
        t.setGravity(Gravity.CENTER);
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return t;
    }

    /** 둥근 배경 위 이모지 */
    public static View emojiBadge(Context c, String e, int bg, int sizeDp) {
        FrameLayout f = new FrameLayout(c);
        f.setBackground(round(tint(bg), dp(c, sizeDp) * 0.32f));
        f.addView(emoji(c, e, sizeDp * 0.45f), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));
        f.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return f;
    }

    public static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(CARD, dp(c, 20)));
        int p = dp(c, 20);
        l.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(c, 12);
        l.setLayoutParams(lp);
        return l;
    }

    public static TextView cardTitle(Context c, String s) {
        TextView t = text(c, s, 17, TEXT, true);
        t.setPadding(0, 0, 0, dp(c, 4));
        return t;
    }

    public static Button button(Context c, String s, boolean primary) {
        Button b = new Button(c);
        b.setAllCaps(false);
        b.setText(s);
        b.setTypeface(bold(c));
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        b.setTextColor(primary ? Color.WHITE : ACCENT);
        b.setStateListAnimator(null);
        GradientDrawable bg = round(primary ? ACCENT : ACCENT_SOFT, dp(c, 14));
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE), bg, null));
        // 글자를 크게 해도 잘리지 않게 높이는 내용에 맞추고 최소 높이만 정함
        b.setMinHeight(dp(c, 52));
        b.setMinimumHeight(dp(c, 52));
        b.setPadding(dp(c, 14), dp(c, 10), dp(c, 14), dp(c, 10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 12);
        b.setLayoutParams(lp);
        return b;
    }

    /** 글자만 있는 버튼 (보조 동작) */
    public static Button textButton(Context c, String s) {
        Button b = new Button(c);
        b.setAllCaps(false);
        b.setText(s);
        b.setTypeface(bold(c));
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setTextColor(SUB);
        b.setStateListAnimator(null);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE), null,
                round(Color.WHITE, dp(c, 14))));
        b.setMinHeight(dp(c, 46));
        b.setMinimumHeight(dp(c, 46));
        b.setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 4);
        b.setLayoutParams(lp);
        return b;
    }

    public static View gap(Context c, int dpH) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(c, dpH)));
        return v;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
        lp.topMargin = dp(c, 4);
        lp.bottomMargin = dp(c, 4);
        v.setLayoutParams(lp);
        return v;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    /** 안내 상자 (파랑: 정보, 주황: 주의, 초록: 완료) */
    public static LinearLayout box(Context c, String text, int bg, int fg) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(bg, dp(c, 14)));
        int p = dp(c, 14);
        l.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 12);
        l.setLayoutParams(lp);
        if (text != null) l.addView(text(c, text, 14, fg, false));
        return l;
    }

    /** 이모지 + 제목 + 설명 + 화살표 (누르면 이동하는 메뉴) */
    public static LinearLayout menuRow(Context c, String emoji, int bg, String title, String sub) {
        LinearLayout r = row(c);
        int v = dp(c, 12);
        r.setPadding(0, v, 0, v);
        r.addView(emojiBadge(c, emoji, bg, 44));
        LinearLayout t = new LinearLayout(c);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(dp(c, 14), 0, dp(c, 8), 0);
        t.addView(text(c, title, 16, TEXT, true));
        if (sub != null) t.addView(text(c, sub, 13, SUB, false));
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        r.addView(chevron(c));
        r.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE), null, round(Color.WHITE, dp(c, 12))));
        return r;
    }

    /** 이모지 + 제목 + 쉬운 설명 + (상태) + 화살표 */
    public static LinearLayout menuRow(Context c, String emoji, int bg, String title, String desc, String status) {
        LinearLayout r = menuRow(c, emoji, bg, title, desc);
        if (status != null && !status.isEmpty()) {
            LinearLayout t = (LinearLayout) r.getChildAt(1);
            t.addView(text(c, status, 13, ACCENT, true));
        }
        return r;
    }

    /** 설명 상자: 이 화면·기능이 무엇을 하는지 (초보자용) */
    public static LinearLayout explain(Context c, String text) {
        LinearLayout l = box(c, null, EXPLAIN, SUB);
        LinearLayout r = row(c);
        r.setGravity(Gravity.TOP);
        TextView e = emoji(c, "💡", 16);
        e.setPadding(0, dp(c, 1), dp(c, 8), 0);
        r.addView(e);
        r.addView(text(c, text, 14, SUB, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        l.addView(r);
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) l.getLayoutParams();
        lp.topMargin = 0;
        lp.bottomMargin = dp(c, 12);
        return l;
    }

    /** 카드 안 기능 하나: 굵은 제목 + 무엇을 하는지 설명 */
    public static LinearLayout feature(Context c, String title, String desc) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(0, dp(c, 8), 0, dp(c, 2));
        l.addView(text(c, title, 16, TEXT, true));
        if (desc != null) l.addView(text(c, desc, 13, SUB, false));
        return l;
    }

    /** 작은 버튼 (카드 안 보조 동작) */
    public static Button small(Context c, String s, boolean primary) {
        Button b = button(c, s, primary);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 8);
        b.setLayoutParams(lp);
        b.setMinHeight(dp(c, 44));
        b.setMinimumHeight(dp(c, 44));
        b.setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8));
        return b;
    }

    /** 그룹 제목 (카드 바깥) */
    public static TextView group(Context c, String s) {
        TextView t = text(c, s, 14, FAINT, true);
        t.setPadding(dp(c, 6), dp(c, 8), 0, dp(c, 6));
        return t;
    }

    public static ImageView chevron(Context c) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(R.drawable.ic_chevron);
        iv.setColorFilter(FAINT);
        iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 20), dp(c, 20)));
        return iv;
    }

    /** 앱 아이콘 + 이름 + 설명 + 오른쪽 상태 글자 (누르면 동작 고르기) */
    public static LinearLayout appRow(Context c, Drawable icon, String title, String sub, String status, int statusColor) {
        LinearLayout r = row(c);
        int v = dp(c, 10);
        r.setPadding(0, v, 0, v);
        ImageView iv = new ImageView(c);
        if (icon != null) iv.setImageDrawable(icon);
        r.addView(iv, new LinearLayout.LayoutParams(dp(c, 40), dp(c, 40)));
        LinearLayout t = new LinearLayout(c);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(dp(c, 12), 0, dp(c, 8), 0);
        TextView name = text(c, title, 15, TEXT, true);
        name.setSingleLine(true);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.addView(name);
        if (sub != null && !sub.isEmpty()) t.addView(text(c, sub, 13, SUB, false));
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (status != null) {
            TextView st = text(c, status, 13, statusColor, true);
            st.setGravity(Gravity.END);
            r.addView(st);
        }
        r.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE), null, round(Color.WHITE, dp(c, 12))));
        return r;
    }

    /** 제목 + 설명 + 켜기/끄기 */
    public static LinearLayout switchRow(Context c, String title, String sub, boolean on,
                                         android.widget.CompoundButton.OnCheckedChangeListener l) {
        LinearLayout r = row(c);
        int v = dp(c, 10);
        r.setPadding(0, v, 0, v);
        LinearLayout t = new LinearLayout(c);
        t.setOrientation(LinearLayout.VERTICAL);
        t.addView(text(c, title, 15, TEXT, true));
        if (sub != null) t.addView(text(c, sub, 13, SUB, false));
        t.setPadding(0, 0, dp(c, 12), 0);
        r.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Switch s = new Switch(c);
        s.setContentDescription(title);
        s.setChecked(on);
        s.setOnCheckedChangeListener(l);
        r.addView(s);
        r.setOnClickListener(x -> s.toggle());
        return r;
    }

    /** 가로 막대 (저장공간·메모리 사용률) */
    public static View bar(Context c, double ratio, int color) {
        FrameLayout f = new FrameLayout(c);
        f.setBackground(round(GRAY_SOFT, dp(c, 6)));
        View fill = new View(c);
        fill.setBackground(round(color, dp(c, 6)));
        f.addView(fill, new FrameLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 12));
        lp.topMargin = dp(c, 10);
        lp.bottomMargin = dp(c, 6);
        f.setLayoutParams(lp);
        final double r = Math.max(0.02, Math.min(1, ratio));
        f.post(() -> {
            ViewGroup.LayoutParams p = fill.getLayoutParams();
            p.width = (int) (f.getWidth() * r);
            fill.setLayoutParams(p);
        });
        return f;
    }

    /** 숫자 + 설명 (작은 통계 칸) */
    public static LinearLayout stat(Context c, String value, String label) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER_HORIZONTAL);
        l.setBackground(round(GRAY_SOFT, dp(c, 14)));
        int p = dp(c, 10);
        l.setPadding(p, dp(c, 12), p, dp(c, 12));
        TextView v = text(c, value, 16, TEXT, true);
        v.setGravity(Gravity.CENTER);
        v.setSingleLine(true);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        l.addView(v);
        TextView s = text(c, label, 12, SUB, false);
        s.setGravity(Gravity.CENTER);
        l.addView(s);
        return l;
    }

    public static void toast(Context c, String s) {
        android.widget.Toast.makeText(c, s, android.widget.Toast.LENGTH_LONG).show();
    }

    public static void edgeToEdgeColors(Activity a) {
        a.getWindow().setStatusBarColor(BG);
        a.getWindow().setNavigationBarColor(BG);
        a.getWindow().getDecorView().setSystemUiVisibility(dark ? 0
                : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }
}
