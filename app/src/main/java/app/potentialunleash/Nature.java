package app.potentialunleash;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TreeSet;

/** 「接近大自然」打卡：去過的日子、下一次預定日。只能打今天。 */
final class Nature {

    static final String DOC = "nature";
    private static final SimpleDateFormat KEY = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
    private static final String[] WEEK = {"日", "一", "二", "三", "四", "五", "六"};

    private Nature() {}

    // ------------------------------------------------------------------ 資料

    static TreeSet<String> days(Context c) {
        TreeSet<String> out = new TreeSet<>();
        JSONArray a = NoteStore.doc(c, DOC).optJSONArray("days");
        if (a != null) for (int i = 0; i < a.length(); i++) out.add(a.optString(i));
        return out;
    }

    static long next(Context c) {
        return NoteStore.doc(c, DOC).optLong("next", 0);
    }

    private static void save(Context c, TreeSet<String> days, long next) {
        JSONObject o = new JSONObject();
        try {
            o.put("days", new JSONArray(days));
            o.put("next", next);
        } catch (JSONException ignored) {
        }
        NoteStore.saveDoc(c, DOC, o);
    }

    static String key(Calendar cal) {
        synchronized (KEY) {
            return KEY.format(cal.getTime());
        }
    }

    static String todayKey() {
        return key(Calendar.getInstance());
    }

    /** 今天打卡／取消今天的打卡 */
    static void toggleToday(Context c) {
        TreeSet<String> d = days(c);
        String t = todayKey();
        if (!d.remove(t)) d.add(t);
        long next = next(c);
        if (d.contains(t) && next > 0 && next <= startOfDay(Calendar.getInstance())) next = 0;   // 今天就是預定日：去過了，清掉
        save(c, d, next);
    }

    /**
     * 打卡按鈕：今天還沒打就打卡，已經打了就取消。
     * 如果比預定日提早去，打完卡問要保留原本的日期，還是重新排。
     */
    static void checkIn(Activity a, Runnable after) {
        boolean wasDone = days(a).contains(todayKey());
        long plan = next(a);
        toggleToday(a);
        if (after != null) after.run();
        long today = startOfDay(Calendar.getInstance());
        if (wasDone || plan <= today) return;
        Calendar pc = Calendar.getInstance();
        pc.setTimeInMillis(plan);
        String date = (pc.get(Calendar.MONTH) + 1) + "/" + pc.get(Calendar.DAY_OF_MONTH)
                + "（" + WEEK[pc.get(Calendar.DAY_OF_WEEK) - 1] + "）";
        new android.app.AlertDialog.Builder(a)
                .setTitle("比預定提早去了 🌿")
                .setMessage("原本預定 " + date + " 去接觸大自然，今天就去了。\n下次的預定要怎麼處理？")
                .setPositiveButton("重新排日期", (x, w) -> pickNext(a, after))
                .setNegativeButton("保留 " + date, null)
                .setNeutralButton("先不排", (x, w) -> {
                    setNext(a, 0);
                    if (after != null) after.run();
                })
                .show();
    }

    static void setNext(Context c, long day) {
        save(c, days(c), day);
    }

    /** 距離上次去幾天（-1 = 從來沒去過） */
    static int daysSinceLast(Context c) {
        TreeSet<String> d = days(c);
        if (d.isEmpty()) return -1;
        try {
            Date last;
            synchronized (KEY) {
                last = KEY.parse(d.last());
            }
            Calendar lc = Calendar.getInstance();
            lc.setTime(last);
            return (int) Math.round((startOfDay(Calendar.getInstance()) - startOfDay(lc)) / 86_400_000.0);
        } catch (Exception e) {
            return -1;
        }
    }

    static long startOfDay(Calendar c) {
        Calendar x = (Calendar) c.clone();
        x.set(Calendar.HOUR_OF_DAY, 0);
        x.set(Calendar.MINUTE, 0);
        x.set(Calendar.SECOND, 0);
        x.set(Calendar.MILLISECOND, 0);
        return x.getTimeInMillis();
    }

    static String nextLabel(Context c) {
        long n = next(c);
        if (n <= 0) return "下次：還沒排，點這裡選日期";
        Calendar nc = Calendar.getInstance();
        nc.setTimeInMillis(n);
        int left = (int) Math.round((startOfDay(nc) - startOfDay(Calendar.getInstance())) / 86_400_000.0);
        String date = (nc.get(Calendar.MONTH) + 1) + "/" + nc.get(Calendar.DAY_OF_MONTH)
                + "（" + WEEK[nc.get(Calendar.DAY_OF_WEEK) - 1] + "）";
        String when = left > 0 ? "還有 " + left + " 天" : left == 0 ? "就是今天" : "已經過了 " + (-left) + " 天";
        return "下次：" + date + "，" + when;
    }

    static void pickNext(Activity a, Runnable after) {
        Calendar c = Calendar.getInstance();
        long n = next(a);
        if (n > 0) c.setTimeInMillis(n);
        DatePickerDialog d = new DatePickerDialog(a, (v, y, m, day) -> {
            Calendar s = Calendar.getInstance();
            s.set(y, m, day);
            setNext(a, startOfDay(s));
            if (after != null) after.run();
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        d.getDatePicker().setMinDate(startOfDay(Calendar.getInstance()));
        if (n > 0) d.setButton(DatePickerDialog.BUTTON_NEUTRAL, "清除", (x, w) -> {
            setNext(a, 0);
            if (after != null) after.run();
        });
        d.show();
    }

    // ------------------------------------------------------------------ 身心狀態（依幾天沒接觸大自然）

    static final int GOOD = 0, NORMAL = 1, BAD = 2, NONE = -1;

    /** 良好 0–3 天｜普通 4–7 天｜不良 8 天以上；沒有任何紀錄 = NONE */
    static int level(Context c) {
        int d = daysSinceLast(c);
        if (d < 0) return NONE;
        if (d <= 3) return GOOD;
        if (d <= 7) return NORMAL;
        return BAD;
    }

    static String levelName(int level) {
        return level == GOOD ? "良好" : level == NORMAL ? "普通" : level == BAD ? "不良" : "未知";
    }

    static int levelColor(int level) {
        return level == GOOD ? R.color.nature : level == NORMAL ? R.color.q3 : level == BAD ? R.color.error : R.color.text_secondary;
    }

    /** 首頁最上方的一行狀態 */
    static View statusBar(Activity a) {
        int lv = level(a);
        int d = daysSinceLast(a);
        LinearLayout card = Ui.card(a);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(Ui.dp(a, 16), Ui.dp(a, 12), Ui.dp(a, 16), Ui.dp(a, 12));
        TextView chip = Ui.text(a, levelName(lv), 14, R.color.white, true);
        chip.setPadding(Ui.dp(a, 12), Ui.dp(a, 4), Ui.dp(a, 12), Ui.dp(a, 4));
        chip.setBackground(Ui.round(Ui.color(a, levelColor(lv)), Ui.dp(a, 14)));
        TextView label = Ui.text(a, "身心狀態", 14, R.color.text_secondary, true);
        label.setPadding(0, 0, Ui.dp(a, 10), 0);
        card.addView(label);
        card.addView(chip);
        String detail = lv == NONE ? "還沒有接觸大自然的打卡紀錄"
                : d == 0 ? "今天接觸過大自然 🌿"
                : d + " 天沒有接觸大自然";
        TextView t = Ui.text(a, detail, 14, R.color.text_primary, false);
        t.setPadding(Ui.dp(a, 10), 0, 0, 0);
        card.addView(t, Ui.weight1());
        card.addView(Ui.text(a, "›", 18, R.color.text_secondary, false));
        card.setForeground(Ui.selectable(a));
        card.setOnClickListener(v -> a.startActivity(new android.content.Intent(a, SettingsActivity.class)));
        return card;
    }

    /** 狀態「不良」時，每天第一次打開 App 跳一次提醒 */
    static void maybeWarn(Activity a, Runnable after) {
        if (level(a) != BAD) return;
        android.content.SharedPreferences sp = a.getSharedPreferences("nature", Context.MODE_PRIVATE);
        String today = todayKey();
        if (today.equals(sp.getString("warned", ""))) return;
        sp.edit().putString("warned", today).apply();
        int d = daysSinceLast(a);
        long n = next(a);
        String msg = "你已經 " + d + " 天沒有接觸大自然了。\n身心狀態目前是「不良」，找個時間出門走走、曬曬太陽吧。"
                + (n > 0 ? "\n\n" + nextLabel(a) : "\n\n還沒排下次出門的日期。");
        new android.app.AlertDialog.Builder(a)
                .setTitle("🌿 身心狀態：不良")
                .setMessage(msg)
                .setPositiveButton("今天去了，打卡", (x, w) -> checkIn(a, after))
                .setNeutralButton("排下次出門日期", (x, w) -> pickNext(a, after))
                .setNegativeButton("我知道了", null)
                .show();
    }

    // ------------------------------------------------------------------ 畫面元件

    /** 一個日期格子：去過的日子實心圓、今天顯示「今」 */
    static TextView dayCell(Context c, Calendar day, boolean visited, boolean dim) {
        boolean today = key(day).equals(todayKey());
        TextView t = Ui.text(c, today ? "今" : String.valueOf(day.get(Calendar.DAY_OF_MONTH)), 16,
                visited ? R.color.white : today ? R.color.error : dim ? R.color.text_secondary : R.color.text_primary,
                today || visited);
        t.setGravity(Gravity.CENTER);
        int s = Ui.dp(c, 38);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, s);
        lp.gravity = Gravity.CENTER;
        t.setLayoutParams(lp);
        if (visited) t.setBackground(Ui.round(Ui.color(c, R.color.nature), s / 2f));
        else if (today) t.setBackground(Ui.roundStroke(0, Ui.color(c, R.color.error), Ui.dp(c, 1), s / 2f));
        if (dim && !visited) t.setAlpha(0.45f);
        return t;
    }

    static LinearLayout weekHeader(Context c) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (String w : WEEK) {
            TextView t = Ui.text(c, w, 13, R.color.text_secondary, false);
            t.setGravity(Gravity.CENTER);
            row.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        return row;
    }

    /** 本週（日～六）日曆條 */
    static LinearLayout weekStrip(Context c, TreeSet<String> visited) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        Calendar d = Calendar.getInstance();
        d.add(Calendar.DAY_OF_MONTH, -(d.get(Calendar.DAY_OF_WEEK) - 1));
        for (int i = 0; i < 7; i++) {
            LinearLayout cell = new LinearLayout(c);
            cell.setGravity(Gravity.CENTER);
            cell.addView(dayCell(c, d, visited.contains(key(d)), false));
            row.addView(cell, new LinearLayout.LayoutParams(0, Ui.dp(c, 46), 1f));
            d.add(Calendar.DAY_OF_MONTH, 1);
        }
        return row;
    }

    /** 個人資料頁的打卡卡片 */
    static View card(Activity a, Runnable refresh) {
        LinearLayout card = Ui.card(a);
        TreeSet<String> visited = days(a);

        LinearLayout head = new LinearLayout(a);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(a, "目標：接近大自然 🌿", 18, R.color.text_primary, true), Ui.weight1());
        head.addView(Ui.text(a, "累積 " + visited.size() + " 天", 14, R.color.text_primary, false));
        card.addView(head, Ui.matchWrap());

        int since = daysSinceLast(a);
        String sinceText = since < 0 ? "還沒有紀錄" : since == 0 ? "今天去過了 ✓" : "距離上次已經 " + since + " 天";
        TextView sinceView = Ui.text(a, sinceText, 14, since > 14 ? R.color.error : R.color.text_secondary, since > 14);
        LinearLayout.LayoutParams sl = Ui.matchWrap();
        sl.topMargin = Ui.dp(a, 6);
        card.addView(sinceView, sl);

        TextView next = Ui.text(a, nextLabel(a) + "  ✎", 14, R.color.accent, false);
        next.setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 4));
        next.setBackground(Ui.selectable(a));
        next.setOnClickListener(v -> pickNext(a, refresh));
        card.addView(next, Ui.matchWrap());

        LinearLayout.LayoutParams hl = Ui.matchWrap();
        hl.topMargin = Ui.dp(a, 10);
        card.addView(weekHeader(a), hl);
        LinearLayout strip = weekStrip(a, visited);
        strip.setBackground(Ui.selectable(a));
        strip.setOnClickListener(v -> a.startActivity(new android.content.Intent(a, NatureActivity.class)));
        card.addView(strip, Ui.matchWrap());

        boolean doneToday = visited.contains(todayKey());
        TextView btn = Ui.text(a, doneToday ? "今天已打卡（點一下取消）" : "今天去了，打卡！", 15,
                doneToday ? R.color.nature : R.color.white, true);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(0, Ui.dp(a, 12), 0, Ui.dp(a, 12));
        btn.setBackground(doneToday
                ? Ui.roundStroke(0, Ui.color(a, R.color.nature), Ui.dp(a, 1), Ui.dp(a, 24))
                : Ui.round(Ui.color(a, R.color.nature), Ui.dp(a, 24)));
        btn.setOnClickListener(v -> checkIn(a, refresh));
        LinearLayout.LayoutParams bl = Ui.matchWrap();
        bl.topMargin = Ui.dp(a, 12);
        card.addView(btn, bl);

        TextView more = Ui.text(a, "點日曆看整個月 ›", 12, R.color.text_secondary, false);
        more.setGravity(Gravity.CENTER);
        more.setPadding(0, Ui.dp(a, 8), 0, 0);
        more.setOnClickListener(v -> a.startActivity(new android.content.Intent(a, NatureActivity.class)));
        card.addView(more, Ui.matchWrap());
        return card;
    }
}
