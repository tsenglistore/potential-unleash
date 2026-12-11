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

/** 「筆記」分頁：搜尋、依標籤篩選、筆記列表。 */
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
        LinearLayout.LayoutParams bl = Ui.matchWrap();
        bl.setMargins(Ui.dp(a, 16), Ui.dp(a, 12), Ui.dp(a, 16), Ui.dp(a, 4));
        view.addView(box, bl);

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
        list.setOnItemClickListener((p, v, pos, id) -> NoteActivity.open(a, shown.get(pos).id));
        frame.addView(list);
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
                String hay = (n.title + "\n" + n.body + "\n" + n.url + "\n" + n.tags).toLowerCase(Locale.ROOT);
                if (!hay.contains(q)) continue;
            }
            out.add(n);
        }
        shown = out;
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
        final ImageView star;
        final TextView title, snippet, meta;
        final ImageView thumb;

        Holder() {
            FrameLayout wrap = new FrameLayout(a);
            LinearLayout card = Ui.card(a);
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
            root = new LinearLayout(a);
            root.addView(wrap, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            root.setTag(this);
        }

        void bind(Note n) {
            star.setVisibility(n.principle ? View.VISIBLE : View.GONE);
            title.setText(n.displayTitle());
            String body = n.body.trim().replace('\n', ' ');
            if (n.title.trim().isEmpty() && body.startsWith(n.displayTitle().replace("…", ""))) {
                body = body.substring(Math.min(body.length(), n.displayTitle().replace("…", "").length())).trim();
            }
            snippet.setText(body);
            snippet.setVisibility(body.isEmpty() ? View.GONE : View.VISIBLE);

            StringBuilder m = new StringBuilder();
            if (n.hasUrl()) m.append(n.isVideo() ? "▶ 影片" : "🔗 連結").append("   ");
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
