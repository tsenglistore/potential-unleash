package app.potentialunleash;

import android.app.AlertDialog;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 轉念程序：負面想法（A）➜ 正面想法（B）。
 * 一個負面想法可以累積多個正面想法；整筆可收藏；
 * 負面想法可個別或一鍵隱藏成 ***，點一下暫時顯示。
 */
final class ReframePanel {

    private static final String MASK = "***";

    final ScrollView view;
    private final MainActivity a;
    private final LinearLayout column;
    private boolean favOnly;
    /** 暫時顯示的負面想法（只在這次打開期間有效，不存檔） */
    private final Set<String> revealed = new HashSet<>();

    ReframePanel(MainActivity a) {
        this.a = a;
        view = new ScrollView(a);
        view.setFillViewport(true);
        column = new LinearLayout(a);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(0, 0, 0, Ui.dp(a, 32));
        view.addView(column);
    }

    void refresh() {
        column.removeAllViews();
        List<Reframe> all = NoteStore.reframes(a);
        boolean hideAll = NoteStore.reframeHideAll(a);

        // 說明
        LinearLayout intro = Ui.card(a);
        intro.addView(Ui.text(a, "轉念程序", 17, R.color.text_primary, true));
        TextView sub = Ui.text(a, "負面想法 ➜ 正面想法。\n先轉念，再做決定。", 14, R.color.text_secondary, false);
        sub.setLineSpacing(Ui.dp(a, 4), 1f);
        LinearLayout.LayoutParams sl = Ui.matchWrap();
        sl.topMargin = Ui.dp(a, 6);
        intro.addView(sub, sl);

        TextView add = Ui.pill(a, "＋ 新增轉念", true, v -> edit(null));
        add.setPadding(Ui.dp(a, 16), Ui.dp(a, 12), Ui.dp(a, 16), Ui.dp(a, 12));
        LinearLayout.LayoutParams al = Ui.matchWrap();
        al.topMargin = Ui.dp(a, 14);
        intro.addView(add, al);
        column.addView(intro);

        // 篩選：全部／我的最愛＋一鍵隱藏
        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Ui.dp(a, 16), Ui.dp(a, 4), Ui.dp(a, 8), Ui.dp(a, 4));
        int favCount = 0;
        for (Reframe r : all) if (r.favorite) favCount++;
        TextView fAll = Ui.chip(a, "全部（" + all.size() + "）", !favOnly);
        fAll.setOnClickListener(v -> {
            favOnly = false;
            refresh();
        });
        TextView fFav = Ui.chip(a, "♥ 我的最愛（" + favCount + "）", favOnly);
        fFav.setOnClickListener(v -> {
            favOnly = true;
            refresh();
        });
        LinearLayout.LayoutParams cl = Ui.wrap();
        cl.setMarginEnd(Ui.dp(a, 8));
        bar.addView(fAll, cl);
        bar.addView(fFav, Ui.wrap());
        bar.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        // 只要有任何一筆藏著，就是「一鍵顯示」（連小眼睛藏的也一起打開）；全部看得到時才是「一鍵隱藏」
        boolean anyHidden = hideAll;
        for (Reframe r : all) if (r.hidden) anyHidden = true;
        boolean showMode = anyHidden;
        TextView hideBtn = Ui.text(a, showMode ? "一鍵顯示負面" : "一鍵隱藏負面", 13, R.color.q1, true);
        hideBtn.setPadding(Ui.dp(a, 8), Ui.dp(a, 8), Ui.dp(a, 8), Ui.dp(a, 8));
        hideBtn.setBackground(Ui.selectable(a));
        hideBtn.setOnClickListener(v -> {
            if (showMode) NoteStore.showAllReframes(a);
            else NoteStore.setReframeHideAll(a, true);
            revealed.clear();
            refresh();
        });
        bar.addView(hideBtn, Ui.wrap());
        column.addView(bar, Ui.matchWrap());

        int shown = 0;
        for (Reframe r : all) {
            if (favOnly && !r.favorite) continue;
            column.addView(card(r, hideAll));
            shown++;
        }
        if (shown == 0) {
            TextView e = Ui.text(a, favOnly ? "還沒有收藏的轉念。\n點卡片右上角的 ♡ 收藏。"
                    : "還沒有轉念。\n負面想法出現時，按「＋ 新增轉念」把它轉過來。", 14, R.color.text_secondary, false);
            e.setGravity(Gravity.CENTER);
            e.setPadding(Ui.dp(a, 32), Ui.dp(a, 32), Ui.dp(a, 32), 0);
            column.addView(e, Ui.matchWrap());
        }
    }

    private View card(Reframe r, boolean hideAll) {
        LinearLayout card = Ui.card(a);
        card.setPadding(Ui.dp(a, 16), Ui.dp(a, 10), Ui.dp(a, 4), Ui.dp(a, 14));

        // A：負面
        LinearLayout head = new LinearLayout(a);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = Ui.text(a, "負面", 12, R.color.q1, true);
        label.setPadding(Ui.dp(a, 8), Ui.dp(a, 2), Ui.dp(a, 8), Ui.dp(a, 2));
        label.setBackground(Ui.round(Ui.color(a, R.color.q1_soft), Ui.dp(a, 10)));
        head.addView(label, Ui.wrap());
        head.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));

        boolean masked = (hideAll || r.hidden) && !revealed.contains(r.id);
        ImageView eye = Ui.iconButton(a, r.hidden ? R.drawable.ic_eye_off : R.drawable.ic_eye, R.color.icon,
                r.hidden ? "這筆不再隱藏" : "隱藏這筆負面想法", v -> {
                    r.hidden = !r.hidden;
                    revealed.remove(r.id);
                    NoteStore.saveReframe(a, r);
                    refresh();
                });
        shrink(eye);
        head.addView(eye);
        ImageView heart = Ui.iconButton(a, r.favorite ? R.drawable.ic_heart : R.drawable.ic_heart_outline,
                r.favorite ? R.color.error : R.color.icon, r.favorite ? "移出我的最愛" : "加入我的最愛", v -> {
                    r.favorite = !r.favorite;
                    NoteStore.saveReframe(a, r);
                    refresh();
                });
        shrink(heart);
        head.addView(heart);
        card.addView(head, Ui.matchWrap());

        TextView neg = Ui.text(a, masked ? MASK : r.negative, 16, R.color.text_primary, false);
        neg.setLineSpacing(Ui.dp(a, 4), 1f);
        neg.setPadding(0, Ui.dp(a, 6), Ui.dp(a, 12), 0);
        if (hideAll || r.hidden) {
            // 點一下暫時顯示，再點又藏起來
            neg.setBackground(Ui.selectable(a));
            neg.setOnClickListener(v -> {
                if (!revealed.remove(r.id)) revealed.add(r.id);
                refresh();
            });
            if (masked) neg.setContentDescription("負面想法已隱藏，點一下暫時顯示");
        }
        card.addView(neg, Ui.matchWrap());

        // ➜
        TextView arrow = Ui.text(a, "➜", 18, R.color.text_secondary, true);
        arrow.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 2));
        card.addView(arrow, Ui.wrap());

        // B：正面（可以有好幾個）
        LinearLayout posBox = new LinearLayout(a);
        posBox.setOrientation(LinearLayout.VERTICAL);
        posBox.setPadding(Ui.dp(a, 12), Ui.dp(a, 8), Ui.dp(a, 12), Ui.dp(a, 8));
        posBox.setBackground(Ui.round(Ui.color(a, R.color.pos_soft), Ui.dp(a, 12)));
        if (r.positives.isEmpty()) {
            posBox.addView(Ui.text(a, "還沒寫正面想法，點這裡補上", 14, R.color.text_secondary, false));
        }
        for (int i = 0; i < r.positives.size(); i++) {
            LinearLayout line = new LinearLayout(a);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.addView(Ui.text(a, "✓ ", 15, R.color.pos, true));
            TextView p = Ui.text(a, r.positives.get(i), 15, R.color.text_primary, false);
            p.setLineSpacing(Ui.dp(a, 3), 1f);
            line.addView(p, Ui.weight1());
            LinearLayout.LayoutParams ll = Ui.matchWrap();
            if (i > 0) ll.topMargin = Ui.dp(a, 6);
            posBox.addView(line, ll);
        }
        posBox.setForeground(Ui.selectable(a));
        posBox.setOnClickListener(v -> edit(r));
        LinearLayout.LayoutParams pl = Ui.matchWrap();
        pl.setMarginEnd(Ui.dp(a, 12));
        card.addView(posBox, pl);

        TextView editHint = Ui.text(a, "編輯", 13, R.color.accent, true);
        editHint.setPadding(0, Ui.dp(a, 8), Ui.dp(a, 12), 0);
        editHint.setOnClickListener(v -> edit(r));
        card.addView(editHint, Ui.wrap());
        return card;
    }

    private void shrink(ImageView b) {
        b.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 40)));
        int p = Ui.dp(a, 9);
        b.setPadding(p, p, p, p);
    }

    // ------------------------------------------------------------------ 編輯

    /** 新增（r = null）或編輯：一個負面、多個正面 */
    private void edit(Reframe original) {
        Reframe r = original == null ? Reframe.create() : original.copy();

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(a, 20);
        box.setPadding(pad, Ui.dp(a, 8), pad, 0);

        box.addView(Ui.text(a, "負面想法（A）", 13, R.color.q1, true));
        EditText neg = new EditText(a);
        neg.setHint("例如：我什麼都做不好");
        neg.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        neg.setText(r.negative);
        box.addView(neg, Ui.matchWrap());

        TextView posLabel = Ui.text(a, "➜ 正面想法（B）", 13, R.color.pos, true);
        LinearLayout.LayoutParams pll = Ui.matchWrap();
        pll.topMargin = Ui.dp(a, 12);
        box.addView(posLabel, pll);
        LinearLayout posList = new LinearLayout(a);
        posList.setOrientation(LinearLayout.VERTICAL);
        box.addView(posList, Ui.matchWrap());
        List<EditText> fields = new ArrayList<>();
        Runnable[] addField = new Runnable[1];
        addField[0] = () -> {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            EditText e = new EditText(a);
            e.setHint("例如：我已經完成過很多事，這次只是還沒找到方法");
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            row.addView(e, Ui.weight1());
            ImageView rm = Ui.iconButton(a, R.drawable.ic_close, R.color.icon, "移除這個正面想法", v -> {
                fields.remove(e);
                posList.removeView(row);
            });
            shrink(rm);
            row.addView(rm);
            posList.addView(row, Ui.matchWrap());
            fields.add(e);
        };
        for (String p : r.positives) {
            addField[0].run();
            fields.get(fields.size() - 1).setText(p);
        }
        if (fields.isEmpty()) addField[0].run();
        TextView more = Ui.text(a, "＋ 再加一個正面想法", 14, R.color.pos, true);
        more.setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 10));
        more.setBackground(Ui.selectable(a));
        more.setOnClickListener(v -> {
            addField[0].run();
            fields.get(fields.size() - 1).requestFocus();
        });
        box.addView(more, Ui.matchWrap());

        ScrollView sv = new ScrollView(a);
        sv.addView(box);
        AlertDialog.Builder b = new AlertDialog.Builder(a)
                .setTitle(original == null ? "新增轉念" : "編輯轉念")
                .setView(sv)
                .setNegativeButton("取消", null)
                .setPositiveButton("儲存", null);
        if (original != null) b.setNeutralButton("刪除", (d, w) -> confirmDelete(original));
        AlertDialog dialog = b.create();
        dialog.setOnShowListener(x -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String n = neg.getText().toString().trim();
            if (n.isEmpty()) {
                neg.setError("請寫下負面想法");
                return;
            }
            r.negative = n;
            r.positives.clear();
            for (EditText e : fields) {
                String p = e.getText().toString().trim();
                if (!p.isEmpty()) r.positives.add(p);
            }
            NoteStore.saveReframe(a, r);
            dialog.dismiss();
            refresh();
        }));
        dialog.show();
        if (original == null) neg.requestFocus();
    }

    private void confirmDelete(Reframe r) {
        boolean masked = NoteStore.reframeHideAll(a) || r.hidden;
        new AlertDialog.Builder(a)
                .setTitle("刪除這筆轉念？")
                .setMessage(masked ? MASK : r.negative)
                .setNegativeButton("取消", null)
                .setPositiveButton("刪除", (d, w) -> {
                    NoteStore.deleteReframe(a, r.id);
                    refresh();
                })
                .show();
    }
}
