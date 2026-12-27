package app.potentialunleash;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Paint;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Collections;
import java.util.List;

/** 單一專案：目標與進度、待辦清單、歸進來的靈感與筆記。 */
public class ProjectActivity extends Activity {

    static final String EXTRA_ID = "id";

    private String projectId;
    private Project project;
    private Ui.TopBar bar;
    private ImageView archiveBtn;
    private LinearLayout content;
    private ScrollView scroll;
    private EditText newTodo;
    private final Runnable onDataChanged = this::refresh;

    static void open(Context c, String id) {
        c.startActivity(new Intent(c, ProjectActivity.class).putExtra(EXTRA_ID, id));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        projectId = getIntent().getStringExtra(EXTRA_ID);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.top_bar));

        bar = Ui.topBar(this, "", true);
        bar.addAction(R.drawable.ic_edit, "編輯專案名稱與目標", v -> {
            if (project != null) ProjectPicker.edit(this, project, p -> refresh());
        });
        archiveBtn = bar.addAction(R.drawable.ic_archive, "封存專案", v -> toggleArchive());
        bar.addAction(R.drawable.ic_delete, "刪除專案", v -> confirmDelete());
        root.addView(bar.view);
        root.addView(Ui.divider(this));

        scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.color(this, R.color.bg));
        scroll.setFillViewport(true);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 40));

        // 新增待辦的輸入框放在固定位置（重新整理清單時不會失去焦點）
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        wrap.addView(content, Ui.matchWrap());
        scroll.addView(wrap, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        newTodo = new EditText(this);
        newTodo.setHint("新增待辦，按 Enter 加入");
        newTodo.setSingleLine(true);
        newTodo.setTextSize(15);
        newTodo.setImeOptions(EditorInfo.IME_ACTION_DONE);
        newTodo.setBackground(null);
        newTodo.setTextColor(Ui.color(this, R.color.text_primary));
        newTodo.setHintTextColor(Ui.color(this, R.color.text_secondary));
        newTodo.setOnEditorActionListener((v, actionId, ev) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE
                    || (ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER && ev.getAction() == KeyEvent.ACTION_DOWN)) {
                addTodo();
                return true;
            }
            return false;
        });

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
        project = NoteStore.project(this, projectId);
        if (project == null) {
            finish();
            return;
        }
        bar.title.setText(project.name);
        archiveBtn.setImageResource(project.archived ? R.drawable.ic_unarchive : R.drawable.ic_archive);
        archiveBtn.setContentDescription(project.archived ? "取消封存" : "封存專案");

        if (newTodo.getParent() != null) ((ViewGroup) newTodo.getParent()).removeView(newTodo);
        content.removeAllViews();
        List<Todo> todos = NoteStore.todosOf(this, projectId);
        List<Idea> ideas = NoteStore.ideasOf(this, projectId);
        List<Note> notes = NoteStore.notesOf(this, projectId);
        int done = 0;
        for (Todo t : todos) if (t.done) done++;

        // ---- 目標與進度
        LinearLayout goalCard = Ui.card(this);
        if (project.archived) {
            TextView arch = Ui.text(this, "這個專案已封存", 13, R.color.text_secondary, true);
            arch.setPadding(0, 0, 0, Ui.dp(this, 8));
            goalCard.addView(arch, Ui.matchWrap());
        }
        TextView goalLabel = Ui.text(this, "🎯 目標", 13, R.color.text_secondary, true);
        goalCard.addView(goalLabel, Ui.matchWrap());
        TextView goal = Ui.text(this, project.goal.isEmpty() ? "點這裡寫下這個專案想達成什麼" : project.goal,
                16, project.goal.isEmpty() ? R.color.text_secondary : R.color.text_primary, false);
        goal.setLineSpacing(0, 1.2f);
        LinearLayout.LayoutParams gl = Ui.matchWrap();
        gl.topMargin = Ui.dp(this, 4);
        goalCard.addView(goal, gl);
        goalCard.setForeground(Ui.selectable(this));
        goalCard.setOnClickListener(v -> ProjectPicker.edit(this, project, p -> refresh()));
        View pbar = ProjectPicker.progressBar(this, done, todos.size());
        ((LinearLayout.LayoutParams) pbar.getLayoutParams()).topMargin = Ui.dp(this, 14);
        goalCard.addView(pbar);
        TextView prog = Ui.text(this, todos.isEmpty() ? "進度：新增待辦後，會依完成比例計算"
                : "進度 " + Math.round(done * 100f / todos.size()) + "%（完成 " + done + "／" + todos.size() + " 項待辦）",
                13, R.color.text_secondary, false);
        LinearLayout.LayoutParams pl = Ui.matchWrap();
        pl.topMargin = Ui.dp(this, 6);
        goalCard.addView(prog, pl);
        content.addView(goalCard);

        // ---- 待辦
        content.addView(ProjectPicker.sectionTitle(this, "✅ 待辦"));
        LinearLayout todoCard = Ui.card(this);
        todoCard.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4));
        // 待辦列放在自己的容器裡，按住右邊 ≡ 可以拖動排序
        LinearLayout todoRows = new LinearLayout(this);
        todoRows.setOrientation(LinearLayout.VERTICAL);
        for (Todo t : todos) todoRows.addView(todoRow(t, todoRows), Ui.matchWrap());
        todoCard.addView(todoRows, Ui.matchWrap());
        LinearLayout addRow = new LinearLayout(this);
        addRow.setOrientation(LinearLayout.HORIZONTAL);
        addRow.setGravity(Gravity.CENTER_VERTICAL);
        addRow.addView(Ui.iconButton(this, R.drawable.ic_add, R.color.accent, "新增待辦", v -> addTodo()));
        addRow.addView(newTodo, Ui.weight1());
        todoCard.addView(addRow, Ui.matchWrap());
        content.addView(todoCard);

        // ---- 靈感
        content.addView(header("💡 靈感（" + ideas.size() + "）", "＋ 記靈感",
                v -> IdeaActivity.open(this, null, projectId)));
        if (ideas.isEmpty()) {
            content.addView(hint("到「靈感」頁點卡片上的資料夾圖示，或長按多選，就能把靈感歸進這個專案。"));
        }
        for (Idea i : ideas) content.addView(ideaRow(i));

        // ---- 筆記
        content.addView(header("📄 筆記（" + notes.size() + "）", "＋ 寫筆記",
                v -> startActivity(new Intent(this, EditorActivity.class).putExtra(EditorActivity.EXTRA_PROJECT, projectId))));
        if (notes.isEmpty()) {
            content.addView(hint("寫筆記時按下方工具列的資料夾圖示，或在筆記右上角選擇專案，就會出現在這裡。"));
        }
        for (Note n : notes) content.addView(noteRow(n));
    }

    // ------------------------------------------------------------------ 待辦

    private View todoRow(Todo t, LinearLayout container) {
        LinearLayout row = new LinearLayout(this);
        row.setTag(t.id);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        ImageView box = Ui.iconButton(this, t.done ? R.drawable.ic_box_checked : R.drawable.ic_box,
                t.done ? R.color.accent : R.color.icon, t.done ? "標成未完成" : "標成完成", v -> {
                    t.done = !t.done;
                    NoteStore.saveTodo(this, t);
                });
        row.addView(box);
        TextView text = Ui.text(this, t.text, 15, t.done ? R.color.text_secondary : R.color.text_primary, false);
        if (t.done) text.setPaintFlags(text.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        text.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        row.addView(text, Ui.weight1());
        row.addView(Reorder.handle(container, row, scroll, ids -> NoteStore.setTodoOrder(this, ids)));
        row.setBackground(Ui.selectable(this));
        row.setOnClickListener(v -> ProjectPicker.prompt(this, "編輯待辦", t.text, "待辦內容", s -> {
            t.text = s;
            NoteStore.saveTodo(this, t);
        }));
        row.setOnLongClickListener(v -> {
            new AlertDialog.Builder(this)
                    .setTitle(t.text)
                    .setItems(new String[]{"編輯", "刪除"}, (d, w) -> {
                        if (w == 0) {
                            ProjectPicker.prompt(this, "編輯待辦", t.text, "待辦內容", s -> {
                                t.text = s;
                                NoteStore.saveTodo(this, t);
                            });
                        } else {
                            NoteStore.deleteTodo(this, t.id);
                        }
                    })
                    .show();
            return true;
        });
        return row;
    }

    private void addTodo() {
        String s = newTodo.getText().toString().trim();
        if (s.isEmpty()) return;
        newTodo.setText("");
        NoteStore.saveTodo(this, Todo.create(projectId, s));
        newTodo.post(() -> newTodo.requestFocus());   // 可以連續輸入下一項
    }

    // ------------------------------------------------------------------ 靈感

    private View ideaRow(Idea i) {
        LinearLayout c = Ui.card(this);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10));
        c.setForeground(Ui.selectable(this));
        TextView text = Ui.text(this, i.text, 15, R.color.text_primary, false);
        text.setMaxLines(4);
        text.setEllipsize(TextUtils.TruncateAt.END);
        text.setLineSpacing(0, 1.2f);
        c.addView(text, Ui.weight1());
        ImageView toTodo = Ui.iconButton(this, R.drawable.ic_to_todo, R.color.accent, "轉成待辦", v -> ideaToTodo(i));
        c.addView(toTodo);
        c.setOnClickListener(v -> IdeaActivity.open(this, i.id));
        c.setOnLongClickListener(v -> {
            new AlertDialog.Builder(this)
                    .setItems(new String[]{"轉成待辦", "移到其他專案", "移回靈感頁", "刪除"}, (d, w) -> {
                        if (w == 0) ideaToTodo(i);
                        else if (w == 1) ProjectPicker.pick(this, "移到哪個專案？", projectId, false,
                                pid -> NoteStore.moveIdeas(this, Collections.singletonList(i.id), pid));
                        else if (w == 2) {
                            NoteStore.moveIdeas(this, Collections.singletonList(i.id), "");
                            Toast.makeText(this, "已移回靈感頁", Toast.LENGTH_SHORT).show();
                        } else {
                            new AlertDialog.Builder(this)
                                    .setTitle("刪除這則靈感？")
                                    .setMessage("會從手機和雲端備份中刪除，無法復原。")
                                    .setNegativeButton("取消", null)
                                    .setPositiveButton("刪除", (d2, w2) -> NoteStore.deleteIdea(this, i.id))
                                    .show();
                        }
                    })
                    .show();
            return true;
        });
        return c;
    }

    private void ideaToTodo(Idea i) {
        NoteStore.ideaToTodo(this, i, projectId);
        Toast.makeText(this, "已轉成待辦", Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------------ 筆記

    private View noteRow(Note n) {
        LinearLayout c = Ui.card(this);
        c.setForeground(Ui.selectable(this));
        c.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        c.addView(Ui.oneLine(Ui.text(this, n.displayTitle(), 15, R.color.text_primary, true)), Ui.matchWrap());
        String body = n.body.trim().replace('\n', ' ');
        if (!body.isEmpty() && !body.equals(n.displayTitle())) {
            TextView b = Ui.text(this, body, 13, R.color.text_secondary, false);
            b.setMaxLines(2);
            b.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams bl = Ui.matchWrap();
            bl.topMargin = Ui.dp(this, 2);
            c.addView(b, bl);
        }
        c.setOnClickListener(v -> NoteActivity.open(this, n.id));
        c.setOnLongClickListener(v -> {
            new AlertDialog.Builder(this)
                    .setItems(new String[]{"移到其他專案", "移出這個專案"}, (d, w) -> {
                        if (w == 0) ProjectPicker.pick(this, "移到哪個專案？", projectId, false, pid -> {
                            n.project = pid;
                            NoteStore.save(this, n);
                        });
                        else {
                            n.project = "";
                            NoteStore.save(this, n);
                            Toast.makeText(this, "已移出專案（筆記還在筆記頁）", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .show();
            return true;
        });
        return c;
    }

    // ------------------------------------------------------------------ 共用

    private View header(String title, String action, View.OnClickListener l) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.BOTTOM);
        TextView t = ProjectPicker.sectionTitle(this, title);
        row.addView(t, Ui.weight1());
        TextView act = Ui.text(this, action, 14, R.color.accent, true);
        act.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 20), Ui.dp(this, 4));
        act.setBackground(Ui.selectable(this));
        act.setOnClickListener(l);
        row.addView(act, Ui.wrap());
        return row;
    }

    private View hint(String s) {
        TextView t = Ui.text(this, s, 13, R.color.text_secondary, false);
        t.setPadding(Ui.dp(this, 20), Ui.dp(this, 4), Ui.dp(this, 20), Ui.dp(this, 8));
        t.setLineSpacing(0, 1.2f);
        return t;
    }

    private void toggleArchive() {
        if (project == null) return;
        project.archived = !project.archived;
        NoteStore.saveProject(this, project);
        Toast.makeText(this, project.archived ? "已封存，可在專案頁最下面的「已封存」找到" : "已取消封存",
                Toast.LENGTH_SHORT).show();
        if (project.archived) finish();
    }

    private void confirmDelete() {
        if (project == null) return;
        new AlertDialog.Builder(this)
                .setTitle("刪除「" + project.name + "」？")
                .setMessage("待辦會一起刪除；裡面的靈感會回到靈感頁，筆記會留在筆記頁，不會不見。\n\n只是做完了的話，建議用「封存」。")
                .setNegativeButton("取消", null)
                .setPositiveButton("刪除", (d, w) -> {
                    NoteStore.deleteProject(this, projectId);
                    finish();
                })
                .show();
    }
}
