package app.potentialunleash;

import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** 「專案」分頁：每個專案一張卡片（目標、待辦進度、靈感與筆記數量），下面可以展開已封存的專案。 */
final class ProjectsPage {

    final ScrollView view;
    private final MainActivity a;
    private final LinearLayout list;
    private boolean showArchived;

    ProjectsPage(MainActivity a) {
        this.a = a;
        view = new ScrollView(a);
        view.setFillViewport(true);
        list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 96));
        view.addView(list, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    void refresh() {
        list.removeAllViews();
        List<Project> active = NoteStore.projects(a, false);
        List<Project> archived = NoteStore.projects(a, true);
        if (active.isEmpty()) {
            TextView e = Ui.text(a, "還沒有專案。\n\n按右下角的＋建立一個，\n再到「靈感」把相關的想法歸進來。",
                    15, R.color.text_secondary, false);
            e.setGravity(Gravity.CENTER);
            e.setPadding(Ui.dp(a, 32), Ui.dp(a, 80), Ui.dp(a, 32), Ui.dp(a, 24));
            list.addView(e, Ui.matchWrap());
        }
        for (Project p : active) list.addView(card(p));
        if (!archived.isEmpty()) {
            TextView t = Ui.text(a, (showArchived ? "▾ " : "▸ ") + "已封存（" + archived.size() + "）",
                    14, R.color.text_secondary, true);
            t.setPadding(Ui.dp(a, 20), Ui.dp(a, 16), Ui.dp(a, 20), Ui.dp(a, 8));
            t.setBackground(Ui.selectable(a));
            t.setOnClickListener(v -> {
                showArchived = !showArchived;
                refresh();
            });
            list.addView(t, Ui.matchWrap());
            if (showArchived) for (Project p : archived) list.addView(card(p));
        }
    }

    private View card(Project p) {
        LinearLayout c = Ui.card(a);
        c.setForeground(Ui.selectable(a));
        c.setOnClickListener(v -> ProjectActivity.open(a, p.id));
        if (p.archived) c.setAlpha(0.6f);

        TextView name = Ui.oneLine(Ui.text(a, p.name, 17, R.color.text_primary, true));
        c.addView(name, Ui.matchWrap());
        if (!p.goal.isEmpty()) {
            TextView goal = Ui.text(a, "🎯 " + p.goal, 14, R.color.text_secondary, false);
            goal.setMaxLines(2);
            goal.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams gl = Ui.matchWrap();
            gl.topMargin = Ui.dp(a, 4);
            c.addView(goal, gl);
        }

        List<Todo> todos = NoteStore.todosOf(a, p.id);
        int done = 0;
        for (Todo t : todos) if (t.done) done++;
        if (!todos.isEmpty()) {
            View bar = ProjectPicker.progressBar(a, done, todos.size());
            ((LinearLayout.LayoutParams) bar.getLayoutParams()).topMargin = Ui.dp(a, 12);
            c.addView(bar);
        }
        int ideas = NoteStore.ideasOf(a, p.id).size(), notes = NoteStore.notesOf(a, p.id).size();
        TextView info = Ui.text(a, ProjectPicker.progressText(done, todos.size())
                + "　靈感 " + ideas + "　筆記 " + notes, 13, R.color.text_secondary, false);
        LinearLayout.LayoutParams il = Ui.matchWrap();
        il.topMargin = Ui.dp(a, 8);
        c.addView(info, il);
        return c;
    }
}
