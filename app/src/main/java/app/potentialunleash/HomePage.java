package app.potentialunleash;

import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.Map;

/** 首頁「精華」：我是誰、核心原則、知識地圖總覽。 */
final class HomePage {

    final ScrollView view;
    private final MainActivity a;
    private final LinearLayout column;

    HomePage(MainActivity a) {
        this.a = a;
        view = new ScrollView(a);
        view.setFillViewport(true);
        column = new LinearLayout(a);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 96)); // 底部留空間給「＋」按鈕
        view.addView(column);
    }

    void refresh() {
        column.removeAllViews();
        column.addView(whoamiCard());
        column.addView(principlesCard());
        column.addView(mapCard());
    }

    // ------------------------------------------------------------------ 我是誰

    private View whoamiCard() {
        LinearLayout card = Ui.card(a);
        card.addView(header("我是誰", "編輯", v -> a.startActivity(
                new Intent(a, EditorActivity.class).putExtra(EditorActivity.EXTRA_WHOAMI, true))));

        String text = NoteStore.whoami(a).trim();
        TextView body;
        if (text.isEmpty()) {
            body = Ui.text(a, "還沒寫。用幾句話寫下：你是誰、你相信什麼、你想成為什麼樣的人。\n點這裡開始寫。",
                    15, R.color.text_secondary, false);
        } else {
            body = Ui.text(a, text, 15, R.color.text_primary, false);
            body.setLineSpacing(0, 1.25f);
        }
        body.setBackground(Ui.selectable(a));
        body.setOnClickListener(v -> a.startActivity(
                new Intent(a, EditorActivity.class).putExtra(EditorActivity.EXTRA_WHOAMI, true)));
        LinearLayout.LayoutParams lp = Ui.matchWrap();
        lp.topMargin = Ui.dp(a, 8);
        card.addView(body, lp);

        if (!text.isEmpty()) {
            TextView when = Ui.text(a, "最後更新：" + Ui.ago(NoteStore.whoamiUpdated(a)), 12,
                    R.color.text_secondary, false);
            LinearLayout.LayoutParams wl = Ui.matchWrap();
            wl.topMargin = Ui.dp(a, 10);
            card.addView(when, wl);
        }
        return card;
    }

    // ------------------------------------------------------------------ 核心原則

    private View principlesCard() {
        LinearLayout card = Ui.card(a);
        List<Note> list = NoteStore.principles(a);
        card.addView(header("核心原則" + (list.isEmpty() ? "" : "（" + list.size() + "）"), null, null));

        if (list.isEmpty()) {
            TextView hint = Ui.text(a, "還沒有核心原則。\n打開任何一則筆記，按右上角的 ☆，就能把它升級成原則，出現在這裡。",
                    14, R.color.text_secondary, false);
            LinearLayout.LayoutParams lp = Ui.matchWrap();
            lp.topMargin = Ui.dp(a, 8);
            card.addView(hint, lp);
            return card;
        }
        for (int i = 0; i < list.size(); i++) {
            Note n = list.get(i);
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.TOP);
            row.setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 10));
            row.setBackground(Ui.selectable(a));

            TextView num = Ui.text(a, String.valueOf(i + 1), 14, R.color.gold, true);
            num.setGravity(Gravity.CENTER);
            num.setBackground(Ui.round(Ui.color(a, R.color.gold_soft), Ui.dp(a, 12)));
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(Ui.dp(a, 24), Ui.dp(a, 24));
            nl.setMarginEnd(Ui.dp(a, 12));
            row.addView(num, nl);

            LinearLayout texts = new LinearLayout(a);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.addView(Ui.text(a, n.displayTitle(), 15, R.color.text_primary, true));
            String detail = n.title.trim().isEmpty() ? "" : firstLine(n.body);
            if (!detail.isEmpty()) {
                TextView d = Ui.text(a, detail, 13, R.color.text_secondary, false);
                d.setMaxLines(2);
                d.setEllipsize(android.text.TextUtils.TruncateAt.END);
                texts.addView(d);
            }
            row.addView(texts, Ui.weight1());

            row.setOnClickListener(v -> NoteActivity.open(a, n.id));
            if (i > 0) card.addView(Ui.divider(a));
            card.addView(row, Ui.matchWrap());
        }
        return card;
    }

    private static String firstLine(String body) {
        for (String line : body.split("\n")) {
            String t = line.trim();
            if (!t.isEmpty()) return t;
        }
        return "";
    }

    // ------------------------------------------------------------------ 知識地圖總覽

    private View mapCard() {
        LinearLayout card = Ui.card(a);
        card.addView(header("知識地圖", "查看完整地圖", v -> a.selectTab(MainActivity.TAB_MAP)));

        int notes = NoteStore.all(a).size();
        Map<String, Integer> tags = NoteStore.tagCounts(a);
        int links = NoteStore.linkCount(a);
        TextView stats = Ui.text(a, notes + " 則筆記 · " + tags.size() + " 個標籤 · " + links + " 條連結",
                14, R.color.text_secondary, false);
        LinearLayout.LayoutParams sl = Ui.matchWrap();
        sl.topMargin = Ui.dp(a, 6);
        card.addView(stats, sl);

        if (tags.isEmpty()) {
            TextView hint = Ui.text(a, notes == 0
                            ? "按右下角的＋寫下第一則筆記，或在其他 App 按「分享」→「潛能解放」收藏內容。"
                            : "在筆記裡寫 #標籤 來分類，用 [[筆記標題]] 把筆記連起來，地圖就會長出來。",
                    14, R.color.text_secondary, false);
            LinearLayout.LayoutParams hl = Ui.matchWrap();
            hl.topMargin = Ui.dp(a, 10);
            card.addView(hint, hl);
            return card;
        }
        FlowLayout flow = new FlowLayout(a);
        int shown = 0;
        for (Map.Entry<String, Integer> e : tags.entrySet()) {
            if (shown++ >= 12) break;
            TextView chip = Ui.chip(a, "#" + e.getKey() + "  " + e.getValue(), false);
            String tag = e.getKey();
            chip.setOnClickListener(v -> a.showTag(tag));
            flow.addView(chip);
        }
        LinearLayout.LayoutParams fl = Ui.matchWrap();
        fl.topMargin = Ui.dp(a, 12);
        card.addView(flow, fl);
        return card;
    }

    // ------------------------------------------------------------------

    private LinearLayout header(String title, String action, View.OnClickListener l) {
        LinearLayout h = new LinearLayout(a);
        h.setOrientation(LinearLayout.HORIZONTAL);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.addView(Ui.text(a, title, 17, R.color.text_primary, true), Ui.weight1());
        if (action != null) {
            TextView t = Ui.text(a, action, 14, R.color.accent, true);
            t.setPadding(Ui.dp(a, 8), Ui.dp(a, 4), 0, Ui.dp(a, 4));
            t.setBackground(Ui.selectable(a));
            t.setOnClickListener(l);
            h.addView(t, Ui.wrap());
        }
        return h;
    }
}
