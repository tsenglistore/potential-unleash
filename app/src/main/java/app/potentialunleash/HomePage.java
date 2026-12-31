package app.potentialunleash;

import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** 首頁「精華」：我是誰（預設只顯示前 3 行）、心法資料夾、核心原則（後兩者可按住 ≡ 拖動排序）。 */
final class HomePage {

    final ScrollView view;
    private final MainActivity a;
    private final LinearLayout column;
    private static final int WHOAMI_LINES = 3;
    private boolean whoamiExpanded;
    /** 上次量到「我是誰」超過 3 行（重新整理時先沿用，畫面才不會跳） */
    private boolean whoamiLong;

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
        column.addView(Nature.statusBar(a));
        column.addView(whoamiCard());
        column.addView(wisdomCard());
        column.addView(principlesCard());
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
        // 點一下：有內容就打開全螢幕閱讀頁，還沒寫就直接編輯
        body.setOnClickListener(v -> a.startActivity(text.isEmpty()
                ? new Intent(a, EditorActivity.class).putExtra(EditorActivity.EXTRA_WHOAMI, true)
                : new Intent(a, WhoamiActivity.class)));
        LinearLayout.LayoutParams lp = Ui.matchWrap();
        lp.topMargin = Ui.dp(a, 8);
        card.addView(body, lp);

        if (!text.isEmpty()) {
            // 超過 3 行就先收起來，點「展開」看全部
            TextView toggle = Ui.text(a, "", 14, R.color.accent, true);
            toggle.setPadding(0, Ui.dp(a, 8), Ui.dp(a, 8), Ui.dp(a, 4));
            toggle.setBackground(Ui.selectable(a));
            toggle.setVisibility(whoamiLong ? View.VISIBLE : View.GONE);
            toggle.setOnClickListener(v -> {
                whoamiExpanded = !whoamiExpanded;
                applyWhoamiCollapse(body, toggle);
            });
            card.addView(toggle, Ui.wrap());
            // 先直接套用收合狀態（避免重新整理時先顯示全文再縮起來，造成畫面跳動）
            if (whoamiLong || !whoamiExpanded) applyWhoamiCollapse(body, toggle);
            // 排版完成後用完整文字算一次總行數，決定要不要顯示「展開／收合」
            body.post(() -> {
                int w = body.getWidth() - body.getPaddingLeft() - body.getPaddingRight();
                if (w <= 0) return;
                android.text.StaticLayout full = android.text.StaticLayout.Builder
                        .obtain(text, 0, text.length(), body.getPaint(), w)
                        .setLineSpacing(body.getLineSpacingExtra(), body.getLineSpacingMultiplier())
                        .build();
                whoamiLong = full.getLineCount() > WHOAMI_LINES;
                if (!whoamiLong) {
                    toggle.setVisibility(View.GONE);
                    body.setMaxLines(Integer.MAX_VALUE);
                    body.setEllipsize(null);
                    return;
                }
                toggle.setVisibility(View.VISIBLE);
                applyWhoamiCollapse(body, toggle);
            });

            TextView when = Ui.text(a, "最後更新：" + Ui.ago(NoteStore.whoamiUpdated(a)), 12,
                    R.color.text_secondary, false);
            LinearLayout.LayoutParams wl = Ui.matchWrap();
            wl.topMargin = Ui.dp(a, 10);
            card.addView(when, wl);
        }
        return card;
    }

    private void applyWhoamiCollapse(TextView body, TextView toggle) {
        if (whoamiExpanded) {
            body.setMaxLines(Integer.MAX_VALUE);
            body.setEllipsize(null);
            toggle.setText("收合 ▴");
        } else {
            body.setMaxLines(WHOAMI_LINES);
            body.setEllipsize(android.text.TextUtils.TruncateAt.END);
            toggle.setText("展開 ▾");
        }
    }

    // ------------------------------------------------------------------ 心法

    private View wisdomCard() {
        LinearLayout card = Ui.card(a);
        card.addView(header("💎 心法", "＋ 資料夾", v -> WisdomActivity.newFolder(a, id -> WisdomActivity.open(a, id))));
        List<WisdomFolder> folders = NoteStore.wisdomFolders(a);
        if (folders.isEmpty()) {
            TextView hint = Ui.text(a, "把想變成價值觀、以後還會用到的話收進資料夾。\n在「靈感」點卡片上的資料夾圖示，選「存成心法」。",
                    14, R.color.text_secondary, false);
            LinearLayout.LayoutParams lp = Ui.matchWrap();
            lp.topMargin = Ui.dp(a, 8);
            card.addView(hint, lp);
            return card;
        }
        // 資料夾列放在自己的容器裡，按住右邊 ≡ 可以拖動排序
        LinearLayout rows = new LinearLayout(a);
        rows.setOrientation(LinearLayout.VERTICAL);
        for (WisdomFolder f : folders) {
            LinearLayout row = new LinearLayout(a);
            row.setTag(f.id);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, Ui.dp(a, 2), 0, Ui.dp(a, 2));
            row.setBackground(Ui.selectable(a));
            row.addView(Ui.text(a, "📁  " + f.name, 15, R.color.text_primary, true), Ui.weight1());
            row.addView(Ui.text(a, NoteStore.wisdomsOf(a, f.id).size() + " 則", 13, R.color.text_secondary, false));
            row.addView(Reorder.handle(rows, row, view, ids -> NoteStore.setWisdomFolderOrder(a, ids)));
            row.setOnClickListener(v -> WisdomActivity.open(a, f.id));
            rows.addView(row, Ui.matchWrap());
        }
        LinearLayout.LayoutParams rl = Ui.matchWrap();
        rl.topMargin = Ui.dp(a, 4);
        card.addView(rows, rl);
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
        LinearLayout rows = new LinearLayout(a);
        rows.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < list.size(); i++) {
            Note n = list.get(i);
            LinearLayout row = new LinearLayout(a);
            row.setTag(n.id);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 4));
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
            row.addView(Reorder.handle(rows, row, view, ids -> NoteStore.setPrincipleOrder(a, ids)));

            row.setOnClickListener(v -> NoteActivity.open(a, n.id));
            rows.addView(row, Ui.matchWrap());
        }
        LinearLayout.LayoutParams rl = Ui.matchWrap();
        rl.topMargin = Ui.dp(a, 4);
        card.addView(rows, rl);
        return card;
    }

    private static String firstLine(String body) {
        for (String line : body.split("\n")) {
            String t = line.trim();
            if (!t.isEmpty()) return t;
        }
        return "";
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
