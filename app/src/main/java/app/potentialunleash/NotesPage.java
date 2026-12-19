package app.potentialunleash;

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
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** 「筆記」分頁：搜尋、依標籤篩選、筆記列表；長按進入多選刪除。 */
final class NotesPage {

    final LinearLayout view;
    private final MainActivity a;
    private final EditText search;
    private final LinearLayout tagRow;
    private final HorizontalScrollView tagScroll;
    private final ListView list;
    private final TextView empty;
    private final Adapter adapter = new Adapter();
    private List<Note> shown = new ArrayList<>();
    private String tagFilter;

    // 多選模式：長按任一則筆記進入
    private final java.util.Set<String> selected = new java.util.LinkedHashSet<>();
    private boolean selecting;
    private DragSelect dragSelect;
    private LinearLayout searchBox, selectBar;
    private TextView selectCount, selectAllBtn;

    NotesPage(MainActivity a) {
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
        search.setHint("搜尋筆記");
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
            @Override public void afterTextChanged(Editable s) { applyFilter(); }
        });
        searchBox = box;
        LinearLayout.LayoutParams bl = Ui.matchWrap();
        bl.setMargins(Ui.dp(a, 16), Ui.dp(a, 12), Ui.dp(a, 16), Ui.dp(a, 4));
        view.addView(box, bl);

        // 多選時取代搜尋框的工具列：取消／已選幾則／全選／刪除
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
        selectBar.addView(Ui.iconButton(a, R.drawable.ic_delete, R.color.error, "刪除選取的筆記", v -> confirmDelete()));
        selectBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams sbl = Ui.matchWrap();
        sbl.setMargins(Ui.dp(a, 16), Ui.dp(a, 12), Ui.dp(a, 16), Ui.dp(a, 4));
        view.addView(selectBar, sbl);

        // 標籤列
        tagScroll = new HorizontalScrollView(a);
        tagScroll.setHorizontalScrollBarEnabled(false);
        tagRow = new LinearLayout(a);
        tagRow.setOrientation(LinearLayout.HORIZONTAL);
        tagRow.setPadding(Ui.dp(a, 16), Ui.dp(a, 6), Ui.dp(a, 16), Ui.dp(a, 6));
        tagScroll.addView(tagRow);
        view.addView(tagScroll, Ui.matchWrap());

        FrameLayout frame = new FrameLayout(a);
        list = new ListView(a);
        list.setDivider(null);
        list.setClipToPadding(false);
        list.setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 96));
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> {
            if (selecting) toggle(shown.get(pos).id);
            else NoteActivity.open(a, shown.get(pos).id);
        });
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            if (!selecting) {
                selecting = true;
                selected.clear();
            }
            toggle(shown.get(pos).id);
            if (selecting) dragSelect.start(pos);
            return true;
        });
        frame.addView(list);
        dragSelect = new DragSelect(list, new DragSelect.Host() {
            @Override public String idAt(int position) { return position >= 0 && position < shown.size() ? shown.get(position).id : null; }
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

    void setTag(String tag) {
        tagFilter = tag;
        refresh();
    }

    /** 有篩選條件就清掉並回傳 true（返回鍵用） */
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

    private void toggleSelectAll() {
        boolean all = !shown.isEmpty() && selected.size() == shown.size();
        selected.clear();
        if (!all) for (Note n : shown) selected.add(n.id);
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
        selectAllBtn.setText(!shown.isEmpty() && selected.size() == shown.size() ? "取消全選" : "全選");
        a.setFabVisible(!selecting);
        adapter.notifyDataSetChanged();
    }

    private void confirmDelete() {
        int n = selected.size();
        if (n == 0) return;
        new android.app.AlertDialog.Builder(a)
                .setTitle("刪除 " + n + " 則筆記？")
                .setMessage("會從手機和雲端備份中刪除，無法復原。")
                .setNegativeButton("取消", null)
                .setPositiveButton("刪除", (d, w) -> {
                    for (String id : new ArrayList<>(selected)) NoteStore.delete(a, id);
                    android.widget.Toast.makeText(a, "已刪除 " + n + " 則筆記", android.widget.Toast.LENGTH_SHORT).show();
                    exitSelection();
                    refresh();
                })
                .show();
    }

    boolean clearFilter() {
        if (tagFilter == null && search.getText().length() == 0) return false;
        tagFilter = null;
        search.setText("");
        refresh();
        return true;
    }

    void refresh() {
        buildTagRow();
        applyFilter();
    }

    private void buildTagRow() {
        tagRow.removeAllViews();
        List<String> tags = new ArrayList<>(NoteStore.tagCounts(a).keySet());
        if (tagFilter != null && !tags.contains(tagFilter)) tags.add(0, tagFilter);
        tagScroll.setVisibility(tags.isEmpty() ? View.GONE : View.VISIBLE);
        addChip("全部", null);
        for (String t : tags) addChip("#" + t, t);
    }

    private void addChip(String label, String tag) {
        boolean selected = tag == null ? tagFilter == null : tag.equals(tagFilter);
        TextView chip = Ui.chip(a, label, selected);
        chip.setOnClickListener(v -> {
            tagFilter = tag;
            refresh();
        });
        LinearLayout.LayoutParams lp = Ui.wrap();
        lp.setMarginEnd(Ui.dp(a, 8));
        tagRow.addView(chip, lp);
    }

    private void applyFilter() {
        String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<Note> out = new ArrayList<>();
        for (Note n : NoteStore.all(a)) {
            if (tagFilter != null && !NoteStore.tagsOf(n).contains(tagFilter)) continue;
            if (!q.isEmpty()) {
                String hay = (n.title + "\n" + n.body + "\n" + n.tags).toLowerCase(Locale.ROOT);
                if (!hay.contains(q)) continue;
            }
            out.add(n);
        }
        shown = out;
        if (selecting) {
            java.util.Set<String> visible = new java.util.HashSet<>();
            for (Note n : out) visible.add(n.id);
            selected.retainAll(visible);
            if (selected.isEmpty()) selecting = false;
            updateSelectionUi();
        }
        adapter.notifyDataSetChanged();
        if (out.isEmpty()) {
            boolean none = NoteStore.all(a).isEmpty();
            empty.setText(none
                    ? "還沒有筆記。\n\n按右下角的＋寫下學到的觀念，\n或在 Threads、瀏覽器、新聞 App 按「分享」→「潛能解放」直接收藏。"
                    : "找不到符合的筆記");
            empty.setVisibility(View.VISIBLE);
        } else {
            empty.setVisibility(View.GONE);
        }
    }

    // ------------------------------------------------------------------ 列表

    private static final SimpleDateFormat DATE = new SimpleDateFormat("yyyy/M/d", Locale.TAIWAN);

    private final class Adapter extends BaseAdapter {
        @Override public int getCount() { return shown.size(); }
        @Override public Object getItem(int p) { return shown.get(p); }
        @Override public long getItemId(int p) { return p; }

        @Override
        public View getView(int pos, View convert, ViewGroup parent) {
            Holder h = convert == null ? new Holder() : (Holder) convert.getTag();
            h.bind(shown.get(pos));
            return h.root;
        }
    }

    private final class Holder {
        final LinearLayout root;
        LinearLayout card;
        ImageView check;
        final ImageView star;
        final TextView title, snippet, meta;
        final ImageView thumb;

        Holder() {
            FrameLayout wrap = new FrameLayout(a);
            LinearLayout card = Ui.card(a);
            this.card = card;
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setForeground(Ui.selectable(a));

            LinearLayout texts = new LinearLayout(a);
            texts.setOrientation(LinearLayout.VERTICAL);

            LinearLayout titleRow = new LinearLayout(a);
            titleRow.setOrientation(LinearLayout.HORIZONTAL);
            titleRow.setGravity(Gravity.CENTER_VERTICAL);
            star = new ImageView(a);
            star.setImageResource(R.drawable.ic_star);
            star.setImageTintList(ColorStateList.valueOf(Ui.color(a, R.color.gold)));
            LinearLayout.LayoutParams stl = new LinearLayout.LayoutParams(Ui.dp(a, 18), Ui.dp(a, 18));
            stl.setMarginEnd(Ui.dp(a, 6));
            titleRow.addView(star, stl);
            title = Ui.oneLine(Ui.text(a, "", 16, R.color.text_primary, true));
            titleRow.addView(title, Ui.weight1());
            texts.addView(titleRow);

            snippet = Ui.text(a, "", 14, R.color.text_secondary, false);
            snippet.setMaxLines(2);
            snippet.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams snl = Ui.matchWrap();
            snl.topMargin = Ui.dp(a, 4);
            texts.addView(snippet, snl);

            meta = Ui.oneLine(Ui.text(a, "", 12, R.color.accent, false));
            LinearLayout.LayoutParams ml = Ui.matchWrap();
            ml.topMargin = Ui.dp(a, 6);
            texts.addView(meta, ml);
            card.addView(texts, Ui.weight1());

            thumb = new ImageView(a);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setBackground(Ui.round(Ui.color(a, R.color.divider), Ui.dp(a, 10)));
            thumb.setClipToOutline(true);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(Ui.dp(a, 64), Ui.dp(a, 64));
            tl.setMarginStart(Ui.dp(a, 12));
            card.addView(thumb, tl);

            wrap.addView(card);
            // 多選時右上角的勾勾
            check = new ImageView(a);
            check.setImageResource(R.drawable.ic_check);
            check.setImageTintList(ColorStateList.valueOf(0xFFFFFFFF));
            int cp = Ui.dp(a, 3);
            check.setPadding(cp, cp, cp, cp);
            check.setBackground(Ui.round(Ui.color(a, R.color.accent), Ui.dp(a, 12)));
            check.setElevation(Ui.dp(a, 4));
            android.widget.FrameLayout.LayoutParams ckl = new android.widget.FrameLayout.LayoutParams(
                    Ui.dp(a, 24), Ui.dp(a, 24), Gravity.TOP | Gravity.END);
            ckl.setMargins(0, Ui.dp(a, 2), Ui.dp(a, 10), 0);
            wrap.addView(check, ckl);
            root = new LinearLayout(a);
            root.addView(wrap, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            root.setTag(this);
        }

        void bind(Note n) {
            boolean sel = selecting && selected.contains(n.id);
            check.setVisibility(sel ? View.VISIBLE : View.GONE);
            card.setBackground(sel
                    ? Ui.roundStroke(Ui.color(a, R.color.accent_soft), Ui.color(a, R.color.accent), Ui.dp(a, 2), Ui.dp(a, 16))
                    : Ui.round(Ui.color(a, R.color.surface), Ui.dp(a, 16)));
            star.setVisibility(n.principle ? View.VISIBLE : View.GONE);
            title.setText(n.displayTitle());
            String body = n.body.trim().replace('\n', ' ');
            if (n.title.trim().isEmpty() && body.startsWith(n.displayTitle().replace("…", ""))) {
                body = body.substring(Math.min(body.length(), n.displayTitle().replace("…", "").length())).trim();
            }
            snippet.setText(body);
            snippet.setVisibility(body.isEmpty() ? View.GONE : View.VISIBLE);

            StringBuilder m = new StringBuilder();
            if (!n.images.isEmpty()) m.append("🖼 ").append(n.images.size()).append("   ");
            Set<String> tags = NoteStore.tagsOf(n);
            for (String t : tags) m.append('#').append(t).append(' ');
            if (tags.isEmpty()) m.append(DATE.format(new Date(n.updated)));
            meta.setText(m.toString().trim());

            if (n.images.isEmpty()) {
                thumb.setVisibility(View.GONE);
            } else {
                thumb.setVisibility(View.VISIBLE);
                ImageUtil.load(thumb, n.images.get(0), 200);
            }
        }
    }
}
