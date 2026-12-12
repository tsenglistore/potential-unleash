package app.potentialunleash;

import android.app.AlertDialog;
import android.content.Intent;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** 「生活習慣」分頁：復原流程（自己寫步驟，照做就能恢復元氣）。 */
final class HabitsPage {

    final ScrollView view;
    private final MainActivity a;
    private final LinearLayout column;

    HabitsPage(MainActivity a) {
        this.a = a;
        view = new ScrollView(a);
        view.setFillViewport(true);
        column = new LinearLayout(a);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 32));
        view.addView(column);
    }

    void refresh() {
        column.removeAllViews();
        List<RecoveryStep> steps = NoteStore.recoverySteps(a);

        LinearLayout card = Ui.card(a);
        card.addView(Ui.text(a, "復原流程", 17, R.color.text_primary, true));
        TextView motto = Ui.text(a, "躺平，是準備恢復元氣的過程。\n照著做，不用想。", 14, R.color.text_secondary, false);
        motto.setLineSpacing(Ui.dp(a, 4), 1f);
        LinearLayout.LayoutParams ml = Ui.matchWrap();
        ml.topMargin = Ui.dp(a, 6);
        card.addView(motto, ml);

        // 開始復原
        TextView start = Ui.pill(a, steps.isEmpty() ? "先新增步驟" : "開始復原（" + steps.size() + " 步）",
                true, v -> {
                    if (NoteStore.recoverySteps(a).isEmpty()) editStep(-1);
                    else a.startActivity(new Intent(a, RecoveryActivity.class));
                });
        start.setTextSize(16);
        start.setPadding(Ui.dp(a, 16), Ui.dp(a, 14), Ui.dp(a, 16), Ui.dp(a, 14));
        LinearLayout.LayoutParams sl = Ui.matchWrap();
        sl.topMargin = Ui.dp(a, 16);
        card.addView(start, sl);
        column.addView(card);

        // 步驟列表
        LinearLayout list = Ui.card(a);
        list.addView(Ui.text(a, "步驟", 15, R.color.text_secondary, true));
        if (steps.isEmpty()) {
            TextView hint = Ui.text(a, "還沒有步驟。\n寫下做了就能慢慢恢復元氣的事，一步一件。",
                    14, R.color.text_secondary, false);
            LinearLayout.LayoutParams hl = Ui.matchWrap();
            hl.topMargin = Ui.dp(a, 8);
            list.addView(hint, hl);
        }
        for (int i = 0; i < steps.size(); i++) {
            if (i > 0) list.addView(Ui.divider(a));
            list.addView(stepRow(steps, i), Ui.matchWrap());
        }
        TextView add = Ui.text(a, "＋ 新增步驟", 15, R.color.accent, true);
        add.setPadding(0, Ui.dp(a, 14), 0, Ui.dp(a, 4));
        add.setBackground(Ui.selectable(a));
        add.setOnClickListener(v -> editStep(-1));
        list.addView(add, Ui.matchWrap());
        column.addView(list);
    }

    private View stepRow(List<RecoveryStep> steps, int i) {
        RecoveryStep st = steps.get(i);
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6));
        row.setBackground(Ui.selectable(a));
        row.setOnClickListener(v -> editStep(i));

        TextView num = Ui.text(a, String.valueOf(i + 1), 14, R.color.accent, true);
        num.setGravity(Gravity.CENTER);
        num.setBackground(Ui.round(Ui.color(a, R.color.accent_soft), Ui.dp(a, 12)));
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(Ui.dp(a, 24), Ui.dp(a, 24));
        nl.setMarginEnd(Ui.dp(a, 12));
        row.addView(num, nl);

        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(Ui.text(a, st.text, 15, R.color.text_primary, false));
        if (!st.note.trim().isEmpty()) {
            TextView n = Ui.oneLine(Ui.text(a, st.note, 13, R.color.text_secondary, false));
            texts.addView(n);
        }
        row.addView(texts, Ui.weight1());

        row.addView(arrow("↑", "往上移", i > 0, () -> move(i, i - 1)));
        row.addView(arrow("↓", "往下移", i < steps.size() - 1, () -> move(i, i + 1)));
        return row;
    }

    private TextView arrow(String label, String desc, boolean enabled, Runnable action) {
        TextView t = Ui.text(a, label, 18, enabled ? R.color.icon : R.color.divider, true);
        t.setGravity(Gravity.CENTER);
        t.setContentDescription(desc);
        if (enabled) {
            t.setBackground(Ui.selectableBorderless(a));
            t.setOnClickListener(v -> action.run());
        }
        t.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 40)));
        return t;
    }

    private void move(int from, int to) {
        List<RecoveryStep> steps = NoteStore.recoverySteps(a);
        RecoveryStep st = steps.remove(from);
        steps.add(to, st);
        NoteStore.saveRecoverySteps(a, steps);
        refresh();
    }

    /** 新增（index = -1）或編輯一個步驟 */
    private void editStep(int index) {
        List<RecoveryStep> steps = NoteStore.recoverySteps(a);
        RecoveryStep st = index >= 0 ? steps.get(index) : null;

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(a, 20);
        box.setPadding(p, Ui.dp(a, 8), p, 0);
        EditText text = new EditText(a);
        text.setHint("要做的事，例如：洗個熱水澡");
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        if (st != null) text.setText(st.text);
        box.addView(text, Ui.matchWrap());
        EditText note = new EditText(a);
        note.setHint("小提醒（可留空），例如：不要邊洗邊想工作");
        note.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        note.setTextSize(14);
        if (st != null) note.setText(st.note);
        box.addView(note, Ui.matchWrap());

        AlertDialog.Builder b = new AlertDialog.Builder(a)
                .setTitle(st == null ? "新增步驟" : "編輯第 " + (index + 1) + " 步")
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("儲存", null);
        if (st != null) b.setNeutralButton("刪除", (d, w) -> confirmDelete(index, st.text));
        AlertDialog dialog = b.create();
        dialog.setOnShowListener(x -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String t = text.getText().toString().trim();
            if (t.isEmpty()) {
                text.setError("請寫下要做的事");
                return;
            }
            List<RecoveryStep> cur = NoteStore.recoverySteps(a);
            if (index >= 0 && index < cur.size()) {
                cur.get(index).text = t;
                cur.get(index).note = note.getText().toString().trim();
            } else {
                cur.add(RecoveryStep.create(t, note.getText().toString().trim()));
            }
            NoteStore.saveRecoverySteps(a, cur);
            dialog.dismiss();
            refresh();
        }));
        dialog.show();
        text.requestFocus();
    }

    private void confirmDelete(int index, String label) {
        new AlertDialog.Builder(a)
                .setTitle("刪除這個步驟？")
                .setMessage(label)
                .setNegativeButton("取消", null)
                .setPositiveButton("刪除", (d, w) -> {
                    List<RecoveryStep> cur = NoteStore.recoverySteps(a);
                    if (index < cur.size()) cur.remove(index);
                    NoteStore.saveRecoverySteps(a, cur);
                    refresh();
                })
                .show();
    }
}
