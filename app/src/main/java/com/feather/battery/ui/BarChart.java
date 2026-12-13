package com.feather.battery.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/**
 * 막대 그래프 (하루 24칸·일주일 7칸). 값이 NaN이면 기록 없음(회색), 음수면 충전(초록 낮은 막대).
 * warnAt 이상이면 빨간 막대.
 */
public class BarChart extends View {
    private final double[] v;
    private final String[] labels;
    private final double warnAt;
    private final String[] top;
    private final Paint bar = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint charge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint empty = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    /** @param top 막대 위에 쓸 글자 (null이면 안 씀) */
    public BarChart(Context c, double[] values, String[] labels, double warnAt, String[] top, String description) {
        super(c);
        v = values;
        this.labels = labels;
        this.warnAt = warnAt;
        this.top = top;
        bar.setColor(Ui.ACCENT);
        hot.setColor(Ui.BAD);
        charge.setColor(Ui.OK);
        empty.setColor(Ui.GRAY_SOFT);
        label.setColor(Ui.FAINT);
        label.setTextSize(Ui.dp(c, 11));
        label.setTypeface(Ui.regular(c));
        setContentDescription(description);
    }

    /** 최근 24시간 (마지막 칸이 지금 시간) */
    public static BarChart last24(Context c, double[] values) {
        int now = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        String[] l = new String[24];
        for (int i = 0; i < 24; i++) {
            int h = ((now - (23 - i)) % 24 + 24) % 24;
            if (h % 6 == 0) l[i] = h + "시";
        }
        return new BarChart(c, values, l, 8, null, "최근 24시간 시간마다 줄어든 배터리 막대 그래프");
    }

    /** 하루 0시~23시 */
    public static BarChart day(Context c, double[] values) {
        String[] l = new String[24];
        for (int i = 0; i < 24; i += 6) l[i] = i + "시";
        return new BarChart(c, values, l, 8, null, "시간마다 줄어든 배터리 막대 그래프");
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Ui.dp(getContext(), top != null ? 140 : 120));
    }

    @Override
    protected void onDraw(Canvas c) {
        int n = v.length;
        int w = getWidth();
        float labelH = Ui.dp(getContext(), 18);
        float topH = top != null ? Ui.dp(getContext(), 16) : 0;
        float h = getHeight() - labelH;
        double max = 5;
        for (double x : v) if (!Double.isNaN(x) && x > max) max = x;
        float gap = n > 12 ? Ui.dp(getContext(), 3) : Ui.dp(getContext(), 10);
        float bw = (w - gap * (n - 1)) / (float) n;
        float rad = Ui.dp(getContext(), n > 12 ? 3 : 6);
        float avail = h - topH - Ui.dp(getContext(), 4);
        for (int i = 0; i < n; i++) {
            float x = i * (bw + gap);
            double val = v[i];
            float barTop;
            if (Double.isNaN(val)) {
                r.set(x, h - Ui.dp(getContext(), 3), x + bw, h);
                c.drawRoundRect(r, rad, rad, empty);
                barTop = h - Ui.dp(getContext(), 3);
            } else if (val < 0) {
                r.set(x, h - Ui.dp(getContext(), 6), x + bw, h);
                c.drawRoundRect(r, rad, rad, charge);
                barTop = h - Ui.dp(getContext(), 6);
            } else {
                float bh = (float) Math.max(Ui.dp(getContext(), 3), val / max * avail);
                r.set(x, h - bh, x + bw, h);
                c.drawRoundRect(r, rad, rad, val >= warnAt ? hot : bar);
                barTop = h - bh;
            }
            if (top != null && top[i] != null) {
                float tw = label.measureText(top[i]);
                c.drawText(top[i], x + (bw - tw) / 2, barTop - Ui.dp(getContext(), 4), label);
            }
            if (labels != null && labels[i] != null) {
                String t = labels[i];
                float tw = label.measureText(t);
                float lx = n > 12 ? Math.min(x, w - tw) : x + (bw - tw) / 2;
                c.drawText(t, Math.max(0, lx), getHeight() - Ui.dp(getContext(), 3), label);
            }
        }
    }
}
