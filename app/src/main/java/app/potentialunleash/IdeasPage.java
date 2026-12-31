package app.potentialunleash;

import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 「靈感」分頁：搜尋框，下面用子分頁切換「全部」和「我的最愛」。長按進入多選，可全選、刪除。 */
final class IdeasPage {

    final LinearLayout view;
    private final MainActivity a;
    private final EditText search;
    private final ListView list;
    private final TextView empty;
    private final Adapter adapter = new Adapter();
    private boolean favTab;                  // false = 全部、true = 我的最愛

    // 多選模式：長按任一則靈感進入（跟筆記頁一樣）
    private final java.util.Set<String> selected = new java.util.LinkedHashSet<>();
    private boolean selecting;
    private DragSelect dragSelect;
    private LinearLayout searchBox, selectBar;
    private TextView selectCount, selectAllBtn;
    private TextView tabAll, tabFav;

    /** 列表的每一行：小標題（String）或靈感（Idea） */
    private final List<Object> rows = new ArrayList<>();

    private static final SimpleDateFormat DATE = new SimpleDateFormat("M/d HH:mm", Locale.TAIWAN);
    private static final SimpleDateFormat DATE_YEAR = new SimpleDateFormat("yyyy/M/d HH:mm", Locale.TAIWAN);

    IdeasPage(MainActivity a) {
        this.a = a;
        view = new LinearLayout(a);
        view.setOrientation(LinearLayout.VERTICAL);

        // 搜尋框
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setBackground(Ui.round(Ui.color(a, R.color.surface), Ui.dp(a, 24)));
        box.setPadding(Ui.dp(a, 14), 0, Ui.dp(a, 8), 0);
        ImageView icon = new ImageView(a);
        icon.setImageResource(R.drawable.ic_search);
        icon.setImageTintList(ColorStateList.valueOf(Ui.color(a, R.color.icon)));
        box.addView(icon, new LinearLayout.LayoutParams(Ui.dp(a, 20), Ui.dp(a, 20)));
        search = new EditText(a);
        search.setHint("搜尋靈感");
        search.setSingleLine(true);
        search.setTextSize(15);
        search.setBackground(null);
        search.setTextColor(Ui.color(a, R.color.text_primary));
        search.setHintTextColor(Ui.color(a, R.color.text_secondary));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, Ui.dp(a, 44), 1f);
        sl.setMarginStart(Ui.dp(a, 8));
        box.addView(search, sl);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int af) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { refresh(); }
        });
        searchBox = box;
        LinearLayout.LayoutParams bl = Ui.matchWrap();
        bl.setMargins(Ui.dp(a, 16), Ui.dp(a, 12), Ui.dp(a, 16), Ui.dp(a, 4));
        view.addView(box, bl);

        // 多選時取代搜尋框：取消／已選幾則／全選／刪除
        selectBar = new LinearLayout(a);
        selectBar.setOrientation(LinearLayout.HORIZONTAL);
        selectBar.setGravity(Gravity.CENTER_VERTICAL);
        selectBar.setPadding(Ui.dp(a, 4), 0, Ui.dp(a, 8), 0);
        selectBar.setBackground(Ui.round(Ui.color(a, R.color.accent_soft), Ui.dp(a, 24)));
        selectBar.addView(Ui.iconButton(a, R.drawable.ic_close, R.color.accent, "取消選取", v -> exitSelection()));
        selectCount = Ui.text(a, "", 15, R.color.text_primary, true);
        selectBar.addView(selectCount, Ui.weight1());
        selectAllBtn = Ui.text(a, "全選", 14, R.color.accent, true);
        selectAllBtn.setPadding(Ui.dp(a, 12), Ui.dp(a, 10), Ui.dp(a, 12), Ui.dp(a, 10));
        selectAllBtn.setBackground(Ui.selectable(a));
        selectAllBtn.setOnClickListener(v -> toggleSelectAll());
        selectBar.addView(selectAllBtn, Ui.wrap());
        selectBar.addView(Ui.iconButton(a, R.drawable.ic_move_folder, R.color.accent, "整理到專案或心法", v -> moveSelected()));
        selectBar.addView(Ui.iconButton(a, R.drawable.ic_delete, R.color.error, "刪除選取的靈感", v -> confirmDeleteSelected()));
        selectBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams sbl = Ui.matchWrap();
        sbl.setMargins(Ui.dp(a, 16), Ui.dp(a, 12), Ui.dp(a, 16), Ui.dp(a, 4));
        view.addView(selectBar, sbl);

        // 子分頁：全部／我的最愛
        LinearLayout tabs = new LinearLayout(a);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        int pad = Ui.dp(a, 4);
        tabs.setPadding(pad, pad, pad, pad);
        tabs.setBackground(Ui.round(Ui.color(a, R.color.accent_soft), Ui.dp(a, 22)));
        tabAll = segment("全部", false);
        tabFav = segment("我的最愛", true);
        tabs.addView(tabAll, new LinearLayout.LayoutParams(0, Ui.dp(a, 36), 1f));
        tabs.addView(tabFav, new LinearLayout.LayoutParams(0, Ui.dp(a, 36), 1f));
        LinearLayout.LayoutParams tl = Ui.matchWrap();
        tl.setMargins(Ui.dp(a, 16), Ui.dp(a, 8), Ui.dp(a, 16), Ui.dp(a, 4));
        view.addView(tabs, tl);

        FrameLayout frame = new FrameLayout(a);
        list = new ListView(a);
        list.setDivider(null);
        list.setClipToPadding(false);
        list.setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 96));
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> {
            Object row = rows.get(pos);
            if (!(row instanceof Idea)) return;
            if (selecting) toggle(((Idea) row).id);
            else IdeaActivity.open(a, ((Idea) row).id);
        });
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            Object row = rows.get(pos);
            if (!(row instanceof Idea)) return false;
            if (!selecting) {
                selecting = true;
                selected.clear();
            }
            toggle(((Idea) row).id);
            if (selecting) dragSelect.start(pos);
            return true;
        });
        frame.addView(list);
        dragSelect = new DragSelect(list, new DragSelect.Host() {
            @Override public String idAt(int position) { return position >= 0 && position < rows.size() && rows.get(position) instanceof Idea ? ((Idea) rows.get(position)).id : null; }
            @Override public java.util.Set<String> selection() { return selected; }
            @Override public void onDragChanged() { updateSelectionUi(); }
            @Override public void onDragEnd() { if (selected.isEmpty()) exitSelection(); }
        });
        empty = Ui.text(a, "", 15, R.color.text_secondary, false);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(Ui.dp(a, 32), 0, Ui.dp(a, 32), Ui.dp(a, 80));
        frame.addView(empty, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        view.addView(frame, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    private TextView segment(String label, boolean fav) {
        TextView t = Ui.text(a, label, 14, R.color.accent, true);
        t.setGravity(Gravity.CENTER);
        t.setOnClickListener(v -> {
            if (favTab == fav) return;
            favTab = fav;
            list.setSelection(0);
            refresh();
        });
        return t;
    }

    private void styleTabs(int allCount, int favCount) {
        tabAll.setText("全部（" + allCount + "）");
        tabFav.setText("♥ 我的最愛（" + favCount + "）");
        for (TextView t : new TextView[]{tabAll, tabFav}) {
            boolean on = (t == tabFav) == favTab;
            t.setTextColor(on ? 0xFFFFFFFF : Ui.color(a, R.color.accent));
            t.setBackground(on ? Ui.round(Ui.color(a, R.color.accent), Ui.dp(a, 18)) : null);
        }
    }

    void refresh() {
        String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        // 已經歸入專案的靈感移到專案頁，這裡只留還沒整理的
        List<Idea> all = new ArrayList<>();
        for (Idea i : NoteStore.ideas(a)) if (i.project.isEmpty()) all.add(i);
        int favTotal = 0;
        rows.clear();
        for (Idea i : all) {
            if (i.favorite) favTotal++;
            if (favTab && !i.favorite) continue;
            if (!q.isEmpty() && !i.text.toLowerCase(Locale.ROOT).contains(q)) continue;
            rows.add(i);
        }
        styleTabs(all.size(), favTotal);
        if (selecting) {
            // 切換子分頁或搜尋後，只保留還看得到的
            java.util.Set<String> visible = new java.util.HashSet<>();
            for (Object r : rows) if (r instanceof Idea) visible.add(((Idea) r).id);
            selected.retainAll(visible);
            if (selected.isEmpty()) selecting = false;
            updateSelectionUi();
        }
        adapter.notifyDataSetChanged();
        if (rows.isEmpty()) {
            if (!q.isEmpty()) empty.setText("找不到符合的靈感");
            else if (favTab) empty.setText("還沒有最愛的靈感。\n\n到「全部」點靈感右邊的 ♡，\n就會收進這裡。");
            else empty.setText("還沒有靈感。\n\n按右下角的＋，想到什麼就馬上記下來，\n會自動儲存。");
            empty.setVisibility(View.VISIBLE);
        } else {
            empty.setVisibility(View.GONE);
        }
    }

    /** 有搜尋文字就清掉並回傳 true（返回鍵用） */
    boolean clearSearch() {
        if (search.getText().length() == 0) return false;
        search.setText("");
        return true;
    }

    // ------------------------------------------------------------------ 多選刪除

    boolean isSelecting() { return selecting; }

    private void toggle(String id) {
        if (!selected.remove(id)) selected.add(id);
        if (selected.isEmpty()) {
            exitSelection();
            return;
        }
        updateSelectionUi();
    }

    private int shownCount() {
        int n = 0;
        for (Object r : rows) if (r instanceof Idea) n++;
        return n;
    }

    private void toggleSelectAll() {
        boolean all = shownCount() > 0 && selected.size() == shownCount();
        selected.clear();
        if (!all) for (Object r : rows) if (r instanceof Idea) selected.add(((Idea) r).id);
        if (selected.isEmpty()) {
            exitSelection();
            return;
        }
        updateSelectionUi();
    }

    void exitSelection() {
        selecting = false;
        selected.clear();
        updateSelectionUi();
    }

    private void updateSelectionUi() {
        searchBox.setVisibility(selecting ? View.GONE : View.VISIBLE);
        selectBar.setVisibility(selecting ? View.VISIBLE : View.GONE);
        selectCount.setText("已選 " + selected.size() + " 則");
        selectAllBtn.setText(shownCount() > 0 && selected.size() == shownCount() ? "取消全選" : "全選");
        a.setFabVisible(!selecting);
        adapter.notifyDataSetChanged();
    }

    private void confirmDeleteSelected() {
        int n = selected.size();
        if (n == 0) return;
        new AlertDialog.Builder(a)
                .setTitle("刪除 " + n + " 則靈感？")
                .setMessage("會從手機和雲端備份中刪除，無法復原。")
                .setNegativeButton("取消", null)
                .setPositiveButton("刪除", (d, w) -> {
                    for (String id : new ArrayList<>(selected)) NoteStore.deleteIdea(a, id);
                    Toast.makeText(a, "已刪除 " + n + " 則靈感", Toast.LENGTH_SHORT).show();
                    exitSelection();
                    refresh();
                })
                .show();
    }

    private void moveSelected() {
        if (selected.isEmpty()) return;
        List<String> ids = new ArrayList<>(selected);
        ProjectPicker.pick(a, "把 " + ids.size() + " 則靈感整理到哪裡？", null, false, pid -> moveTo(ids, pid),
                () -> WisdomActivity.saveIdeas(a, ids, () -> {
                    if (selecting) exitSelection();
                    refresh();
                }));
    }

    private void moveTo(List<String> ids, String pid) {
        NoteStore.ideasToTodos(a, ids, pid);
        Project p = NoteStore.project(a, pid);
        Toast.makeText(a, "已把 " + ids.size() + " 則靈感加到「" + (p == null ? "" : p.name) + "」的待辦",
                Toast.LENGTH_SHORT).show();
        if (selecting) exitSelection();
        refresh();
    }

    private void refreshAfterMove() {
        refresh();
    }

    private static String preview(String s, int max) {
        String t = s.trim().replace('\n', ' ');
        return t.length() > max ? t.substring(0, max) + "…" : t;
    }

    private static String when(long t) {
        java.util.Calendar now = java.util.Calendar.getInstance(), c = java.util.Calendar.getInstance();
        c.setTimeInMillis(t);
        return (now.get(java.util.Calendar.YEAR) == c.get(java.util.Calendar.YEAR) ? DATE : DATE_YEAR)
                .format(new Date(t));
    }

    // ------------------------------------------------------------------ 列表

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() { return rows.size(); }
        @Override public Object getItem(int p) { return rows.get(p); }
        @Override public long getItemId(int p) { return p; }
        @Override public int getViewTypeCount() { return 2; }
        @Override public int getItemViewType(int p) { return rows.get(p) instanceof Idea ? 1 : 0; }
        @Override public boolean isEnabled(int p) { return rows.get(p) instanceof Idea; }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            Object row = rows.get(pos);
            if (!(row instanceof Idea)) {
                TextView h = convert instanceof TextView ? (TextView) convert
                        : Ui.text(a, "", 14, R.color.text_secondary, true);
                h.setPadding(Ui.dp(a, 20), Ui.dp(a, 14), Ui.dp(a, 20), Ui.dp(a, 4));
                h.setText((String) row);
                return h;
            }
            Holder holder = convert == null || !(convert.getTag() instanceof Holder)
                    ? new Holder() : (Holder) convert.getTag();
            holder.bind((Idea) row);
            return holder.root;
        }
    }

    private final class Holder {
        final LinearLayout root;
        final TextView text, date;
        final ImageView heart, check;
        ImageView folder;
        LinearLayout icons;
        final LinearLayout card;
        Idea idea;

        Holder() {
            card = Ui.card(a);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.TOP);
            card.setForeground(Ui.selectable(a));
            card.setPadding(Ui.dp(a, 16), Ui.dp(a, 12), Ui.dp(a, 4), Ui.dp(a, 12));

            LinearLayout texts = new LinearLayout(a);
            texts.setOrientation(LinearLayout.VERTICAL);
            text = Ui.text(a, "", 15, R.color.text_primary, false);
            text.setMaxLines(3);
            text.setEllipsize(TextUtils.TruncateAt.END);
            text.setLineSpacing(0, 1.2f);
            texts.addView(text, Ui.matchWrap());
            date = Ui.text(a, "", 12, R.color.text_secondary, false);
            LinearLayout.LayoutParams dl = Ui.matchWrap();
            dl.topMargin = Ui.dp(a, 6);
            texts.addView(date, dl);
            LinearLayout.LayoutParams tl = Ui.weight1();
            tl.topMargin = Ui.dp(a, 4);
            card.addView(texts, tl);

            heart = Ui.iconButton(a, R.drawable.ic_heart_outline, R.color.icon, "加入我的最愛", v -> {
                if (idea == null) return;
                idea.favorite = !idea.favorite;
                NoteStore.saveIdea(a, idea);
                refresh();
            });
            heart.setFocusable(false);
            // 一鍵歸入專案
            folder = Ui.iconButton(a, R.drawable.ic_move_folder, R.color.icon, "整理到專案或心法", v -> {
                if (idea == null) return;
                List<String> one = new ArrayList<>();
                one.add(idea.id);
                ProjectPicker.pick(a, "整理到哪裡？", null, false, pid -> moveTo(one, pid),
                        () -> WisdomActivity.saveIdeas(a, one, IdeasPage.this::refreshAfterMove));
            });
            folder.setFocusable(false);
            for (ImageView b : new ImageView[]{heart, folder}) {
                int ip = Ui.dp(a, 9);
                b.setPadding(ip, ip, ip, ip);
                b.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 40)));
            }
            // 愛心、資料夾橫排；多選時同一個位置換成勾勾（大小不變，卡片高度才不會跳，長按也不會多選到下一則）
            icons = new LinearLayout(a);
            icons.setOrientation(LinearLayout.HORIZONTAL);
            icons.addView(heart);
            icons.addView(folder);
            check = new ImageView(a);
            check.setImageResource(R.drawable.ic_check);
            check.setImageTintList(ColorStateList.valueOf(0xFFFFFFFF));
            int cp = Ui.dp(a, 4);
            check.setPadding(cp, cp, cp, cp);
            check.setBackground(Ui.round(Ui.color(a, R.color.accent), Ui.dp(a, 13)));
            android.widget.FrameLayout slot = new android.widget.FrameLayout(a);
            slot.addView(icons, new android.widget.FrameLayout.LayoutParams(Ui.dp(a, 80), Ui.dp(a, 40)));
            slot.addView(check, new android.widget.FrameLayout.LayoutParams(Ui.dp(a, 26), Ui.dp(a, 26),
                    Gravity.CENTER));
            card.addView(slot, new LinearLayout.LayoutParams(Ui.dp(a, 80), Ui.dp(a, 40)));

            root = new LinearLayout(a);
            root.addView(card);
            root.setTag(this);
        }

        void bind(Idea i) {
            idea = i;
            text.setText(i.text);
            date.setText(when(i.created));
            heart.setImageResource(i.favorite ? R.drawable.ic_heart : R.drawable.ic_heart_outline);
            heart.setImageTintList(ColorStateList.valueOf(Ui.color(a, i.favorite ? R.color.error : R.color.icon)));
            heart.setContentDescription(i.favorite ? "移出我的最愛" : "加入我的最愛");
            boolean sel = selecting && selected.contains(i.id);
            icons.setVisibility(selecting ? View.INVISIBLE : View.VISIBLE);
            check.setVisibility(sel ? View.VISIBLE : View.INVISIBLE);
            card.setBackground(sel
                    ? Ui.roundStroke(Ui.color(a, R.color.accent_soft), Ui.color(a, R.color.accent), Ui.dp(a, 2), Ui.dp(a, 20))
                    : Ui.round(Ui.color(a, R.color.surface), Ui.dp(a, 20)));
        }
    }
}
