package app.potentialunleash;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Calendar;
import java.util.TreeSet;

/** 接近大自然：整個月的日曆，去過的日子打勾，可以切換月份。 */
public class NatureActivity extends Activity {

    private final Calendar month = Calendar.getInstance();
    private LinearLayout column;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        month.set(Calendar.DAY_OF_MONTH, 1);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.top_bar));
        root.addView(Ui.topBar(this, "接近大自然", true).view);
        root.addView(Ui.divider(this));
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.color(this, R.color.bg));
        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 32));
        scroll.addView(column, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        Ui.fitSystemBars(this, root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        column.removeAllViews();
        TreeSet<String> visited = Nature.days(this);
        LinearLayout card = Ui.card(this);

        // 月份切換
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        TextView prev = Ui.text(this, "‹", 26, R.color.text_secondary, false);
        prev.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 4));
        prev.setOnClickListener(v -> { month.add(Calendar.MONTH, -1); render(); });
        TextView title = Ui.text(this, month.get(Calendar.YEAR) + "年" + (month.get(Calendar.MONTH) + 1) + "月",
                20, R.color.text_primary, true);
        title.setGravity(Gravity.CENTER);
        TextView next = Ui.text(this, "›", 26, R.color.text_secondary, false);
        next.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 4));
        Calendar now = Calendar.getInstance();
        boolean isCurrent = month.get(Calendar.YEAR) == now.get(Calendar.YEAR) && month.get(Calendar.MONTH) == now.get(Calendar.MONTH);
        next.setAlpha(isCurrent ? 0.2f : 1f);
        next.setOnClickListener(v -> {
            if (isCurrent) return;
            month.add(Calendar.MONTH, 1);
            render();
        });
        nav.addView(prev);
        nav.addView(title, Ui.weight1());
        nav.addView(next);
        card.addView(nav, Ui.matchWrap());

        LinearLayout.LayoutParams hl = Ui.matchWrap();
        hl.topMargin = Ui.dp(this, 12);
        card.addView(Nature.weekHeader(this), hl);

        // 日曆格子：從這個月 1 號那一週的星期日開始
        Calendar d = (Calendar) month.clone();
        d.add(Calendar.DAY_OF_MONTH, -(d.get(Calendar.DAY_OF_WEEK) - 1));
        int visitedThisMonth = 0;
        for (int w = 0; w < 6; w++) {
            if (w > 0 && d.get(Calendar.MONTH) != month.get(Calendar.MONTH)) break;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < 7; i++) {
                boolean inMonth = d.get(Calendar.MONTH) == month.get(Calendar.MONTH);
                boolean v = visited.contains(Nature.key(d));
                if (inMonth && v) visitedThisMonth++;
                LinearLayout cell = new LinearLayout(this);
                cell.setGravity(Gravity.CENTER);
                cell.addView(Nature.dayCell(this, d, v, !inMonth));
                row.addView(cell, new LinearLayout.LayoutParams(0, Ui.dp(this, 50), 1f));
                d.add(Calendar.DAY_OF_MONTH, 1);
            }
            card.addView(row, Ui.matchWrap());
        }

        TextView sum = Ui.text(this, "這個月去了 " + visitedThisMonth + " 天・累積 " + visited.size() + " 天",
                14, R.color.text_secondary, false);
        sum.setGravity(Gravity.CENTER);
        sum.setPadding(0, Ui.dp(this, 12), 0, 0);
        card.addView(sum, Ui.matchWrap());

        TextView nextDay = Ui.text(this, Nature.nextLabel(this) + "  ✎", 14, R.color.accent, false);
        nextDay.setGravity(Gravity.CENTER);
        nextDay.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 4));
        nextDay.setOnClickListener(v -> Nature.pickNext(this, this::render));
        card.addView(nextDay, Ui.matchWrap());

        boolean doneToday = visited.contains(Nature.todayKey());
        TextView btn = Ui.text(this, doneToday ? "今天已打卡（點一下取消）" : "今天去了，打卡！", 15,
                doneToday ? R.color.nature : R.color.white, true);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        btn.setBackground(doneToday
                ? Ui.roundStroke(0, Ui.color(this, R.color.nature), Ui.dp(this, 1), Ui.dp(this, 24))
                : Ui.round(Ui.color(this, R.color.nature), Ui.dp(this, 24)));
        btn.setOnClickListener(v -> {
            Nature.toggleToday(this);
            render();
        });
        LinearLayout.LayoutParams bl = Ui.matchWrap();
        bl.topMargin = Ui.dp(this, 12);
        card.addView(btn, bl);
        column.addView(card);
    }
}
