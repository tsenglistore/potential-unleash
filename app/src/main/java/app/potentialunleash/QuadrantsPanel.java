package app.potentialunleash;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.graphics.Paint;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** 輕重緩急四象限（艾森豪矩陣）：2×2 田字格，任務可打勾、搬格、設截止日。 */
final class QuadrantsPanel {

    static final String[] TITLES = {"重要且緊急", "重要不緊急", "緊急不重要", "不重要不緊急"};
    static final String[] HINTS = {"馬上做", "排時間做", "交給別人", "先放著"};
    private static final int[] COLORS = {R.color.q1, R.color.q2, R.color.q3, R.color.q4};
    private static final int[] SOFT = {R.color.q1_soft, R.color.q2_soft, R.color.q3_soft, R.color.q4_soft};

    final LinearLayout view;
    private final MainActivity a;
    private final LinearLayout[] lists = new LinearLayout[4];
    private final TextView[] counts = new TextView[4];
    private final TextView clearDone;

    QuadrantsPanel(MainActivity a) {
        this.a = a;
        view = new LinearLayout(a);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setPadding(Ui.dp(a, 12), 0, Ui.dp(a, 12), Ui.dp(a, 12));
        view.setTag(R.id.pad_static, Boolean.TRUE);      // 底部讓出懸浮導覽列的空間

        // 說明＋清除已完成
        LinearLayout top = new LinearLayout(a);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(Ui.dp(a, 4), 0, 0, Ui.dp(a, 6));
        TextView hint = Ui.text(a, "點任務編輯，長按搬到別格；重要不緊急的任務到期前 14 天會自動移到重要且緊急", 12, R.color.text_secondary, false);
        top.addView(hint, Ui.weight1());
        clearDone = Ui.text(a, "", 13, R.color.accent, true);
        clearDone.setPadding(Ui.dp(a, 8), Ui.dp(a, 6), Ui.dp(a, 4), Ui.dp(a, 6));
        clearDone.setBackground(Ui.selectable(a));
        clearDone.setOnClickListener(v -> confirmClearDone());
        top.addView(clearDone, Ui.wrap());
        view.addView(top, Ui.matchWrap());

        // 田字格
        for (int row = 0; row < 2; row++) {
            LinearLayout r = new LinearLayout(a);
            r.setOrientation(LinearLayout.HORIZONTAL);
            for (int col = 0; col < 2; col++) {
                int q = row * 2 + col;
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                cl.setMargins(col == 0 ? 0 : Ui.dp(a, 4), 0, col == 0 ? Ui.dp(a, 4) : 0, 0);
                r.addView(cell(q), cl);
            }
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            rl.setMargins(0, row == 0 ? 0 : Ui.dp(a, 4), 0, row == 0 ? Ui.dp(a, 4) : 0);
            view.addView(r, rl);
        }
    }

    private View cell(int q) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Ui.round(Ui.color(a, SOFT[q]), Ui.dp(a, 14)));
        c.setPadding(Ui.dp(a, 10), Ui.dp(a, 8), Ui.dp(a, 4), Ui.dp(a, 6));

        LinearLayout head = new LinearLayout(a);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(a);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.oneLine(Ui.text(a, TITLES[q], 14, COLORS[q], true));
        titles.addView(t);
        LinearLayout sub = new LinearLayout(a);
        sub.setOrientation(LinearLayout.HORIZONTAL);
        sub.addView(Ui.text(a, HINTS[q], 12, COLORS[q], false));
        counts[q] = Ui.text(a, "", 12, R.color.text_secondary, false);
        LinearLayout.LayoutParams ccl = Ui.wrap();
        ccl.setMarginStart(Ui.dp(a, 6));
        sub.addView(counts[q], ccl);
        titles.addView(sub);
        head.addView(titles, Ui.weight1());
        android.widget.ImageView add = Ui.iconButton(a, R.drawable.ic_add, COLORS[q], "在「" + TITLES[q] + "」新增任務",
                v -> editTask(null, q));
        add.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 40)));
        add.setPadding(Ui.dp(a, 8), Ui.dp(a, 8), Ui.dp(a, 8), Ui.dp(a, 8));
        head.addView(add);
        c.addView(head, Ui.matchWrap());

        ScrollView scroll = new ScrollView(a);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, Ui.dp(a, 2), Ui.dp(a, 6), Ui.dp(a, 4));
        scroll.addView(list);
        lists[q] = list;
        c.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return c;
    }

    void refresh() {
        NoteStore.promoteDueTasks(a, todayStart());
        List<Task> all = NoteStore.tasks(a);
        int doneCount = 0;
        int[] open = new int[4];
        for (LinearLayout l : lists) l.removeAllViews();
        for (Task t : all) {
            if (t.done) doneCount++;
            else open[t.quadrant]++;
            lists[t.quadrant].addView(taskRow(t), Ui.matchWrap());
        }
        for (int q = 0; q < 4; q++) {
            counts[q].setText(open[q] == 0 ? "" : "· " + open[q] + " 項");
            if (lists[q].getChildCount() == 0) {
                TextView e = Ui.text(a, "還沒有任務", 12, R.color.text_secondary, false);
                e.setPadding(0, Ui.dp(a, 6), 0, 0);
                lists[q].addView(e);
            }
        }
        clearDone.setText(doneCount == 0 ? "" : "清除已完成（" + doneCount + "）");
        clearDone.setVisibility(doneCount == 0 ? View.GONE : View.VISIBLE);
    }

    private View taskRow(Task t) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, Ui.dp(a, 5), 0, Ui.dp(a, 5));
        row.setBackground(Ui.selectable(a));

        // 打勾
        TextView check = Ui.text(a, t.done ? "✓" : "", 13, android.R.color.white, true);
        check.setTextColor(0xFFFFFFFF);
        check.setGravity(Gravity.CENTER);
        check.setBackground(t.done
                ? Ui.round(Ui.color(a, COLORS[t.quadrant]), Ui.dp(a, 10))
                : Ui.roundStroke(0, Ui.color(a, COLORS[t.quadrant]), Ui.dp(a, 2), Ui.dp(a, 10)));
        check.setContentDescription(t.done ? "標成未完成" : "標成完成");
        check.setOnClickListener(v -> {
            t.done = !t.done;
            NoteStore.saveTask(a, t);
            refresh();
        });
        LinearLayout.LayoutParams kl = new LinearLayout.LayoutParams(Ui.dp(a, 20), Ui.dp(a, 20));
        kl.setMarginEnd(Ui.dp(a, 8));
        kl.topMargin = Ui.dp(a, 1);
        row.addView(check, kl);

        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView text = Ui.text(a, t.text, 14, t.done ? R.color.text_secondary : R.color.text_primary, false);
        text.setMaxLines(3);
        text.setEllipsize(TextUtils.TruncateAt.END);
        if (t.done) text.setPaintFlags(text.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        texts.addView(text);
        if (t.due > 0 && !t.done) {
            int[] colorOut = new int[1];
            TextView due = Ui.text(a, dueLabel(t.due, colorOut), 11, colorOut[0], !(colorOut[0] == R.color.text_secondary));
            texts.addView(due);
        }
        row.addView(texts, Ui.weight1());

        row.setOnClickListener(v -> editTask(t, t.quadrant));
        row.setOnLongClickListener(v -> {
            moveDialog(t);
            return true;
        });
        return row;
    }

    // ------------------------------------------------------------------ 截止日

    static long todayStart() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static String dueLabel(long due, int[] colorOut) {
        long days = Math.round((due - todayStart()) / 86_400_000.0);
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(due);
        String date = (c.get(Calendar.MONTH) + 1) + "/" + c.get(Calendar.DAY_OF_MONTH);
        if (days < 0) {
            colorOut[0] = R.color.q1;
            return "逾期 " + (-days) + " 天（" + date + "）";
        }
        if (days == 0) {
            colorOut[0] = R.color.q1;
            return "今天截止";
        }
        if (days == 1) {
            colorOut[0] = R.color.q3;
            return "明天截止";
        }
        colorOut[0] = R.color.text_secondary;
        return "還有 " + days + " 天（" + date + "）";
    }

    // ------------------------------------------------------------------ 編輯

    /** 新增（task = null）或編輯任務：文字、象限、截止日 */
    private void editTask(Task task, int quadrant) {
        Task t = task == null ? Task.create(quadrant, "") : task.copy();

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(a, 20);
        box.setPadding(p, Ui.dp(a, 8), p, 0);

        EditText text = new EditText(a);
        text.setHint("要做的事");
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        text.setText(t.text);
        box.addView(text, Ui.matchWrap());

        RadioGroup group = new RadioGroup(a);
        for (int q = 0; q < 4; q++) {
            RadioButton rb = new RadioButton(a);
            rb.setId(View.generateViewId());
            rb.setText(TITLES[q] + "｜" + HINTS[q]);
            rb.setTextColor(Ui.color(a, COLORS[q]));
            rb.setTag(q);
            group.addView(rb);
            if (q == t.quadrant) rb.setChecked(true);
        }
        LinearLayout.LayoutParams gl = Ui.matchWrap();
        gl.topMargin = Ui.dp(a, 8);
        box.addView(group, gl);

        // 截止日
        LinearLayout dueRow = new LinearLayout(a);
        dueRow.setOrientation(LinearLayout.HORIZONTAL);
        dueRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView dueText = Ui.text(a, "", 14, R.color.text_primary, false);
        dueRow.addView(dueText, Ui.weight1());
        TextView pick = Ui.text(a, "選日期", 14, R.color.accent, true);
        pick.setPadding(Ui.dp(a, 10), Ui.dp(a, 10), Ui.dp(a, 10), Ui.dp(a, 10));
        pick.setBackground(Ui.selectable(a));
        dueRow.addView(pick);
        TextView clear = Ui.text(a, "清除", 14, R.color.text_secondary, true);
        clear.setPadding(Ui.dp(a, 10), Ui.dp(a, 10), Ui.dp(a, 4), Ui.dp(a, 10));
        clear.setBackground(Ui.selectable(a));
        dueRow.addView(clear);
        LinearLayout.LayoutParams dl = Ui.matchWrap();
        dl.topMargin = Ui.dp(a, 8);
        box.addView(dueRow, dl);

        long[] due = {t.due};
        Runnable showDue = () -> {
            if (due[0] == 0) {
                dueText.setText("截止日期：未設定");
                clear.setVisibility(View.GONE);
            } else {
                Calendar c = Calendar.getInstance();
                c.setTimeInMillis(due[0]);
                dueText.setText("截止日期：" + c.get(Calendar.YEAR) + "/" + (c.get(Calendar.MONTH) + 1) + "/"
                        + c.get(Calendar.DAY_OF_MONTH));
                clear.setVisibility(View.VISIBLE);
            }
        };
        showDue.run();
        pick.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            if (due[0] > 0) c.setTimeInMillis(due[0]);
            new DatePickerDialog(a, (dp, y, m, d) -> {
                Calendar sel = Calendar.getInstance();
                sel.clear();
                sel.set(y, m, d, 0, 0, 0);
                due[0] = sel.getTimeInMillis();
                showDue.run();
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
        });
        clear.setOnClickListener(v -> {
            due[0] = 0;
            showDue.run();
        });

        ScrollView sv = new ScrollView(a);
        sv.addView(box);
        AlertDialog.Builder b = new AlertDialog.Builder(a)
                .setTitle(task == null ? "新增任務" : "編輯任務")
                .setView(sv)
                .setNegativeButton("取消", null)
                .setPositiveButton("儲存", null);
        if (task != null) b.setNeutralButton("刪除", (d, w) -> confirmDelete(task));
        AlertDialog dialog = b.create();
        dialog.setOnShowListener(x -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String s = text.getText().toString().trim();
            if (s.isEmpty()) {
                text.setError("請寫下要做的事");
                return;
            }
            t.text = s;
            View checked = group.findViewById(group.getCheckedRadioButtonId());
            if (checked != null) t.quadrant = (int) checked.getTag();
            t.due = due[0];
            // 自己編輯時就已經在 14 天內：照你放的格子，不再自動移；日期改到 14 天外：之後到期前會再自動移
            t.autoMoved = t.due > 0 && t.due - todayStart() <= NoteStore.PROMOTE_DAYS * 86_400_000L;
            NoteStore.saveTask(a, t);
            dialog.dismiss();
            refresh();
        }));
        dialog.show();
        if (task == null) text.requestFocus();
    }

    /** 長按：搬到別的象限 */
    private void moveDialog(Task t) {
        List<Integer> targets = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (int q = 0; q < 4; q++) {
            if (q == t.quadrant) continue;
            targets.add(q);
            labels.add("搬到：" + TITLES[q] + "｜" + HINTS[q]);
        }
        new AlertDialog.Builder(a)
                .setTitle(t.text)
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    t.quadrant = targets.get(which);
                    NoteStore.saveTask(a, t);
                    refresh();
                })
                .show();
    }

    private void confirmDelete(Task t) {
        new AlertDialog.Builder(a)
                .setTitle("刪除這個任務？")
                .setMessage(t.text)
                .setNegativeButton("取消", null)
                .setPositiveButton("刪除", (d, w) -> {
                    List<String> ids = new ArrayList<>();
                    ids.add(t.id);
                    NoteStore.deleteTasks(a, ids);
                    refresh();
                })
                .show();
    }

    private void confirmClearDone() {
        List<String> ids = new ArrayList<>();
        for (Task t : NoteStore.tasks(a)) if (t.done) ids.add(t.id);
        if (ids.isEmpty()) return;
        new AlertDialog.Builder(a)
                .setTitle("清除 " + ids.size() + " 個已完成的任務？")
                .setNegativeButton("取消", null)
                .setPositiveButton("清除", (d, w) -> {
                    NoteStore.deleteTasks(a, ids);
                    Toast.makeText(a, "已清除", Toast.LENGTH_SHORT).show();
                    refresh();
                })
                .show();
    }
}
