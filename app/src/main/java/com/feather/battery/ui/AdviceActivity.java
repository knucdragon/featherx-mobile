package com.feather.battery.ui;

import android.content.Intent;
import android.net.Uri;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;

import com.feather.battery.core.Apps;
import com.feather.battery.core.Perms;
import com.feather.battery.watch.Advice;

import java.util.List;

/** 정리하면 좋은 앱: 지우기 권장 · 주의 · 오래 안 쓴 앱 */
public class AdviceActivity extends Screen {
    private List<Advice.Item> items;
    private boolean moreUnused;

    @Override
    protected String screenTitle() {
        return "정리하면 좋은 앱";
    }

    @Override
    protected String screenSub() {
        return "최근 7일 기록과 마지막으로 연 때를 보고 골랐어요";
    }

    @Override
    protected void load() {
        Apps.clearCache();
        items = Perms.usage(this) ? Advice.build(this) : null;
    }

    @Override
    protected void render() {
        if (items == null) {
            LinearLayout c = Ui.card(this);
            c.addView(Ui.text(this, "앱을 언제 열었는지 알아야 골라 드릴 수 있어요. 첫 화면에서 감시를 먼저 켜 주세요.", 15, Ui.TEXT, false));
            root.addView(c);
            return;
        }
        root.addView(Ui.explain(this, "홈 화면 위젯·워치 연동처럼 열지 않아도 쓰는 앱, 은행·인증서처럼 가끔 꼭 필요한 앱은 지우기 전에 한 번 더 확인하세요."));
        section(Advice.DELETE, "🗑️", Ui.BAD_SOFT, "지우는 걸 권해요", "오래 안 썼는데 뒤에서 배터리나 위치를 써요");
        section(Advice.WATCH, "⚠️", Ui.WARN_SOFT, "주의해야 할 앱", "자주 쓰지만 뒤에서 배터리·위치를 많이 써요");
        section(Advice.UNUSED, "💤", Ui.GRAY_SOFT, "오래 안 쓴 앱", "30일 넘게 열지 않았어요");
    }

    private void section(int tier, String emoji, int bg, String title, String sub) {
        int count = 0;
        for (Advice.Item it : items) if (it.tier == tier) count++;
        LinearLayout c = Ui.card(this);
        LinearLayout h = Ui.row(this);
        h.setPadding(0, 0, 0, Ui.dp(this, 6));
        h.addView(Ui.emojiBadge(this, emoji, bg, 36));
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setPadding(Ui.dp(this, 10), 0, 0, 0);
        t.addView(Ui.text(this, title + " " + count + "개", 17, Ui.TEXT, true));
        t.addView(Ui.text(this, sub, 12, Ui.SUB, false));
        h.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        c.addView(h);
        if (count == 0) {
            c.addView(Ui.text(this, "없어요 👍", 14, Ui.SUB, false));
            root.addView(c);
            return;
        }
        int shown = 0;
        for (Advice.Item it : items) {
            if (it.tier != tier) continue;
            if (tier == Advice.UNUSED && !moreUnused && shown >= 5) break;
            shown++;
            if (shown > 1) c.addView(Ui.divider(this));
            LinearLayout row = Ui.appRow(this, Apps.icon(this, it.pkg), Apps.label(this, it.pkg), null, null, Ui.SUB);
            row.setOnClickListener(v -> startActivity(new Intent(this, DetailActivity.class).putExtra("pkg", it.pkg)));
            c.addView(row);
            for (String w : it.why) c.addView(Ui.text(this, "· " + w, 13, Ui.SUB, false));
            if (it.system) {
                Button b = Ui.small(this, "배터리 사용 제한하기", false);
                b.setOnClickListener(v -> {
                    startActivity(Apps.settingsIntent(it.pkg));
                    Ui.toast(this, "'배터리'를 누르고 '제한'을 고르세요");
                });
                c.addView(b);
            } else {
                Button b = Ui.small(this, "지우기", tier == Advice.DELETE);
                b.setOnClickListener(v -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + it.pkg)));
                    } catch (Exception e) {
                        startActivity(Apps.settingsIntent(it.pkg));
                    }
                });
                c.addView(b);
            }
        }
        if (tier == Advice.UNUSED && count > 5) {
            Button more = Ui.textButton(this, moreUnused ? "접기" : "더 보기 (" + (count - 5) + "개)");
            more.setOnClickListener(v -> {
                moreUnused = !moreUnused;
                refresh();
            });
            c.addView(more);
        }
        root.addView(c);
    }
}
