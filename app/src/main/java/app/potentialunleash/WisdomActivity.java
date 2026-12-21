package app.potentialunleash;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 一個心法資料夾：裡面每一則心法原文保留，可以新增、編輯、移動、移回靈感。 */
public class WisdomActivity extends Activity {

    static final String EXTRA_ID = "id";

    interface Picked { void onPicked(String folderId); }

    private String folderId;
    private Ui.TopBar bar;
    private LinearLayout list;
    private ScrollView scroll;
    private final Runnable onDataChanged = this::refresh;
    private static final SimpleDateFormat DATE = new SimpleDateFormat("yyyy/M/d", Locale.TAIWAN);

    static void open(Context c, String id) {
        c.startActivity(new Intent(c, WisdomActivity.class).putExtra(EXTRA_ID, id));
    }

    // ------------------------------------------------------------------ 共用：選資料夾、新增資料夾

    /** 選一個心法資料夾（最下面可以直接新增） */
    static void pickFolder(Activity a, String title, String exclude, Picked cb) {
        List<WisdomFolder> folders = NoteStore.wisdomFolders(a);
        List<String> labels = new ArrayList<>(), ids = new ArrayList<>();
        for (WisdomFolder f : folders) {
            if (f.id.equals(exclude)) continue;
            labels.add("📁 " + f.name + "（" + NoteStore.wisdomsOf(a, f.id).size() + "）");
            ids.add(f.id);
        }
        labels.add("＋ 新增資料夾…");
        ids.add(null);
        new AlertDialog.Builder(a)
                .setTitle(title)
                .setItems(labels.toArray(new String[0]), (d, w) -> {
                    String id = ids.get(w);
                    if (id != null) cb.onPicked(id);
                    else newFolder(a, cb);
                })
                .setNegativeButton("取消", null)
                .show();
    }

    static void newFolder(Activity a, Picked cb) {
        ProjectPicker.prompt(a, "新增心法資料夾", "", "例如：比賽心法、壓力大時、被否定時", name -> {
            WisdomFolder f = WisdomFolder.create(name);
            NoteStore.saveWisdomFolder(a, f);
            if (cb != null) cb.onPicked(f.id);
        });
    }

    /** 把靈感存成心法（選資料夾 → 移過去） */
    static void saveIdeas(Activity a, Collection<String> ideaIds, Runnable after) {
        List<String> ids = new ArrayList<>(ideaIds);
        pickFolder(a, ids.size() == 1 ? "存進哪個心法資料夾？" : "把 " + ids.size() + " 則存進哪個心法資料夾？", null, fid -> {
            NoteStore.ideasToWisdom(a, ids, fid);
            WisdomFolder f = NoteStore.wisdomFolder(a, fid);
            Toast.makeText(a, "已存進心法「" + (f == null ? "" : f.name) + "」，在精華頁可以找到",
                    Toast.LENGTH_SHORT).show();
            if (after != null) after.run();
        });
    }

    // ------------------------------------------------------------------ 畫面

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        folderId = getIntent().getStringExtra(EXTRA_ID);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.top_bar));
        bar = Ui.topBar(this, "", true);
        bar.addAction(R.drawable.ic_add, "新增心法", v -> ProjectPicker.prompt(this, "新增心法", "",
                "寫下想記住的一句話", t -> NoteStore.saveWisdom(this, Wisdom.create(folderId, t))));
        bar.addAction(R.drawable.ic_edit, "資料夾改名", v -> {
            WisdomFolder f = NoteStore.wisdomFolder(this, folderId);
            if (f != null) ProjectPicker.prompt(this, "資料夾改名", f.name, "資料夾名稱", n -> {
                f.name = n;
                NoteStore.saveWisdomFolder(this, f);
            });
        });
        bar.addAction(R.drawable.ic_delete, "刪除資料夾", v -> confirmDeleteFolder());
        root.addView(bar.view);
        root.addView(Ui.divider(this));

        scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.color(this, R.color.bg));
        scroll.setFillViewport(true);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 40));
        scroll.addView(list, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        Ui.fitSystemBars(this, root);
        NoteStore.addListener(onDataChanged);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onDestroy() {
        NoteStore.removeListener(onDataChanged);
        super.onDestroy();
    }

    private void refresh() {
        WisdomFolder f = NoteStore.wisdomFolder(this, folderId);
        if (f == null) {
            finish();
            return;
        }
        bar.title.setText(f.name);
        list.removeAllViews();
        List<Wisdom> items = NoteStore.wisdomsOf(this, folderId);
        if (items.isEmpty()) {
            TextView e = Ui.text(this, "這個資料夾還是空的。\n\n到「靈感」點卡片上的資料夾圖示，選「存成心法」；\n或按右上角的＋直接寫一句。",
                    15, R.color.text_secondary, false);
            e.setGravity(Gravity.CENTER);
            e.setPadding(Ui.dp(this, 32), Ui.dp(this, 80), Ui.dp(this, 32), 0);
            list.addView(e, Ui.matchWrap());
            return;
        }
        for (Wisdom w : items) list.addView(row(w));
    }

    private View row(Wisdom w) {
        LinearLayout c = Ui.card(this);
        c.setTag(w.id);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 6), Ui.dp(this, 14));
        c.setForeground(Ui.selectable(this));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = Ui.text(this, w.text, 16, R.color.text_primary, false);
        t.setLineSpacing(0, 1.3f);
        texts.addView(t, Ui.matchWrap());
        TextView d = Ui.text(this, DATE.format(new Date(w.created)), 12, R.color.text_secondary, false);
        LinearLayout.LayoutParams dl = Ui.matchWrap();
        dl.topMargin = Ui.dp(this, 6);
        texts.addView(d, dl);
        c.addView(texts, Ui.weight1());
        c.addView(Reorder.handle(list, c, scroll, ids -> NoteStore.setWisdomOrder(this, ids)));
        c.setOnClickListener(v -> edit(w));
        c.setOnLongClickListener(v -> {
            new AlertDialog.Builder(this)
                    .setItems(new String[]{"編輯", "移到其他資料夾", "移回靈感頁", "刪除"}, (dlg, which) -> {
                        if (which == 0) edit(w);
                        else if (which == 1) pickFolder(this, "移到哪個資料夾？", folderId, fid -> {
                            w.folder = fid;
                            NoteStore.saveWisdom(this, w);
                        });
                        else if (which == 2) {
                            NoteStore.wisdomToIdea(this, w);
                            Toast.makeText(this, "已移回靈感頁", Toast.LENGTH_SHORT).show();
                        } else {
                            new AlertDialog.Builder(this)
                                    .setTitle("刪除這則心法？")
                                    .setMessage("會從手機和雲端備份中刪除，無法復原。")
                                    .setNegativeButton("取消", null)
                                    .setPositiveButton("刪除", (x, y) -> NoteStore.deleteWisdom(this, w.id))
                                    .show();
                        }
                    })
                    .show();
            return true;
        });
        return c;
    }

    private void edit(Wisdom w) {
        ProjectPicker.prompt(this, "編輯心法", w.text, "想記住的一句話", t -> {
            w.text = t;
            NoteStore.saveWisdom(this, w);
        });
    }

    private void confirmDeleteFolder() {
        WisdomFolder f = NoteStore.wisdomFolder(this, folderId);
        if (f == null) return;
        int n = NoteStore.wisdomsOf(this, folderId).size();
        new AlertDialog.Builder(this)
                .setTitle("刪除資料夾「" + f.name + "」？")
                .setMessage(n == 0 ? "資料夾是空的。" : "裡面的 " + n + " 則心法會一起刪除，無法復原。\n想保留的話，先長按把它們移到其他資料夾。")
                .setNegativeButton("取消", null)
                .setPositiveButton("刪除", (d, w) -> {
                    NoteStore.deleteWisdomFolder(this, folderId);
                    finish();
                })
                .show();
    }
}
