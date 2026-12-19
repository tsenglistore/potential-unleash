package app.potentialunleash;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** 專案共用的小工具：選專案、新增／編輯專案、進度條。 */
final class ProjectPicker {

    interface Picked { void onPicked(String projectId); }

    interface Saved { void onSaved(Project p); }

    private ProjectPicker() {}

    /**
     * 選一個進行中的專案。allowNone = true 時多一個「不屬於任何專案」（回傳空字串）。
     * 最下面可以直接新增專案。
     */
    static void pick(Activity a, String title, String current, boolean allowNone, Picked cb) {
        pick(a, title, current, allowNone, cb, null);
    }

    /** toWisdom 不是 null 時，清單最上面多一個「存成心法」 */
    static void pick(Activity a, String title, String current, boolean allowNone, Picked cb, Runnable toWisdom) {
        List<Project> list = NoteStore.projects(a, false);
        List<String> labels = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        if (toWisdom != null) {
            labels.add("💎 存成心法（價值觀、可重複使用的話）…");
            ids.add("\u0000wisdom");
        }
        for (Project p : list) {
            labels.add((p.id.equals(current) ? "✓ " : "") + p.name);
            ids.add(p.id);
        }
        if (allowNone) {
            labels.add((current == null || current.isEmpty() ? "✓ " : "") + "不屬於任何專案");
            ids.add("");
        }
        labels.add("＋ 新增專案…");
        ids.add(null);
        new AlertDialog.Builder(a)
                .setTitle(title)
                .setItems(labels.toArray(new String[0]), (d, w) -> {
                    String id = ids.get(w);
                    if ("\u0000wisdom".equals(id)) toWisdom.run();
                    else if (id != null) cb.onPicked(id);
                    else edit(a, null, p -> cb.onPicked(p.id));
                })
                .setNegativeButton("取消", null)
                .show();
    }

    /** 新增（project = null）或編輯專案的名稱與目標 */
    static void edit(Activity a, Project project, Saved cb) {
        boolean isNew = project == null;
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(a, 20);
        box.setPadding(p, Ui.dp(a, 8), p, 0);
        EditText name = field(a, "專案名稱（例如：ComfyUI 優化）", false);
        EditText goal = field(a, "目標（選填，例如：一張圖 30 秒內生成）", true);
        if (!isNew) {
            name.setText(project.name);
            goal.setText(project.goal);
        }
        box.addView(name, Ui.matchWrap());
        LinearLayout.LayoutParams gl = Ui.matchWrap();
        gl.topMargin = Ui.dp(a, 8);
        box.addView(goal, gl);
        AlertDialog dlg = new AlertDialog.Builder(a)
                .setTitle(isNew ? "新增專案" : "編輯專案")
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton(isNew ? "建立" : "儲存", null)
                .create();
        dlg.setOnShowListener(x -> dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String n = name.getText().toString().trim();
            if (n.isEmpty()) {
                name.setError("請輸入專案名稱");
                return;
            }
            Project target = isNew ? Project.create(n) : project;
            target.name = n;
            target.goal = goal.getText().toString().trim();
            NoteStore.saveProject(a, target);
            dlg.dismiss();
            if (cb != null) cb.onSaved(target);
        }));
        if (dlg.getWindow() != null) {
            dlg.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        dlg.show();
        if (isNew || project.name.isEmpty()) name.requestFocus();
    }

    /** 簡單的一行文字輸入對話框 */
    static void prompt(Activity a, String title, String initial, String hint, Picked cb) {
        EditText e = field(a, hint, true);
        e.setText(initial);
        e.setSelection(e.getText().length());
        FrameLayout box = new FrameLayout(a);
        int p = Ui.dp(a, 20);
        box.setPadding(p, Ui.dp(a, 8), p, 0);
        box.addView(e);
        AlertDialog dlg = new AlertDialog.Builder(a)
                .setTitle(title)
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("儲存", (d, w) -> {
                    String t = e.getText().toString().trim();
                    if (!t.isEmpty()) cb.onPicked(t);
                })
                .create();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        dlg.show();
        e.requestFocus();
    }

    private static EditText field(Context c, String hint, boolean multi) {
        EditText e = new EditText(c);
        e.setHint(hint);
        e.setTextSize(16);
        e.setInputType(InputType.TYPE_CLASS_TEXT | (multi ? InputType.TYPE_TEXT_FLAG_MULTI_LINE : 0));
        if (!multi) e.setSingleLine(true);
        return e;
    }

    /** 進度條：灰底，完成的部分用主色 */
    static View progressBar(Context c, int done, int total) {
        FrameLayout bar = new FrameLayout(c);
        bar.setBackground(Ui.round(Ui.color(c, R.color.accent_soft), Ui.dp(c, 4)));
        LinearLayout fill = new LinearLayout(c);
        View part = new View(c);
        part.setBackground(Ui.round(Ui.color(c, R.color.accent), Ui.dp(c, 4)));
        float k = total == 0 ? 0 : done / (float) total;
        fill.setWeightSum(1f);
        fill.addView(part, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, k));
        bar.addView(fill, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        bar.setLayoutParams(new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(c, 8)));
        return bar;
    }

    /** 「待辦 4／10・40%」 */
    static String progressText(int done, int total) {
        if (total == 0) return "還沒有待辦";
        return "待辦 " + done + "／" + total + "・" + Math.round(done * 100f / total) + "%";
    }

    static TextView sectionTitle(Context c, String s) {
        TextView t = Ui.text(c, s, 14, R.color.text_secondary, true);
        t.setPadding(Ui.dp(c, 20), Ui.dp(c, 16), Ui.dp(c, 20), Ui.dp(c, 4));
        return t;
    }
}
