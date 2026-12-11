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

/** 「靈感」分頁：搜尋靈感 → 我的最愛 → 所有靈感（條列式）。長按可刪除。 */
final class IdeasPage {

    final LinearLayout view;
    private final MainActivity a;
    private final EditText search;
    private final ListView list;
    private final TextView empty;
    private final Adapter adapter = new Adapter();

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
        LinearLayout.LayoutParams bl = Ui.matchWrap();
        bl.setMargins(Ui.dp(a, 16), Ui.dp(a, 12), Ui.dp(a, 16), Ui.dp(a, 4));
        view.addView(box, bl);

        FrameLayout frame = new FrameLayout(a);
        list = new ListView(a);
        list.setDivider(null);
        list.setClipToPadding(false);
        list.setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 96));
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> {
            Object row = rows.get(pos);
            if (row instanceof Idea) IdeaActivity.open(a, ((Idea) row).id);
        });
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            Object row = rows.get(pos);
            if (!(row instanceof Idea)) return false;
            confirmDelete((Idea) row);
            return true;
        });
        frame.addView(list);
        empty = Ui.text(a, "", 15, R.color.text_secondary, false);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(Ui.dp(a, 32), 0, Ui.dp(a, 32), Ui.dp(a, 80));
        frame.addView(empty, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        view.addView(frame, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    void refresh() {
        String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<Idea> all = NoteStore.ideas(a);
        List<Idea> favs = new ArrayList<>(), rest = new ArrayList<>();
        for (Idea i : all) {
            if (!q.isEmpty() && !i.text.toLowerCase(Locale.ROOT).contains(q)) continue;
            if (i.favorite) favs.add(i);
            rest.add(i);
        }
        rows.clear();
        if (!favs.isEmpty()) {
            rows.add("我的最愛");
            rows.addAll(favs);
        }
        if (!rest.isEmpty()) {
            rows.add(q.isEmpty() ? "所有靈感（" + rest.size() + "）" : "搜尋結果（" + rest.size() + "）");
            rows.addAll(rest);
        }
        adapter.notifyDataSetChanged();
        if (rows.isEmpty()) {
            empty.setText(all.isEmpty()
                    ? "還沒有靈感。\n\n按右下角的＋，想到什麼就馬上記下來，\n會自動儲存。"
                    : "找不到符合的靈感");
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

    private void confirmDelete(Idea idea) {
        new AlertDialog.Builder(a)
                .setTitle("刪除這則靈感？")
                .setMessage(preview(idea.text, 60))
                .setNegativeButton("取消", null)
                .setPositiveButton("刪除", (d, w) -> {
                    NoteStore.deleteIdea(a, idea.id);
                    Toast.makeText(a, "已刪除", Toast.LENGTH_SHORT).show();
                    refresh();
                })
                .show();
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
        final ImageView heart;
        Idea idea;

        Holder() {
            LinearLayout card = Ui.card(a);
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
            card.addView(heart);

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
        }
    }
}
