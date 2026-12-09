package app.potentialunleash;

import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.List;

/** 「地圖」分頁：筆記和標籤畫成關係圖。 */
final class MapPage {

    final FrameLayout view;
    private final MainActivity a;
    private final GraphView graph;
    private final TextView empty;
    private final TextView hint;
    private String lastSignature = "";

    MapPage(MainActivity a) {
        this.a = a;
        view = new FrameLayout(a);
        view.setBackgroundColor(Ui.color(a, R.color.graph_bg));

        graph = new GraphView(a);
        graph.listener = new GraphView.Listener() {
            @Override public void onNoteTap(String noteId) { NoteActivity.open(a, noteId); }
            @Override public void onTagTap(String tag) { a.showTag(tag); }
        };
        view.addView(graph, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        hint = Ui.text(a, "● 筆記　● 標籤　★ 核心原則\n兩指縮放、拖曳移動，點一下打開", 12, R.color.text_secondary, false);
        hint.setPadding(Ui.dp(a, 12), Ui.dp(a, 8), Ui.dp(a, 12), Ui.dp(a, 8));
        hint.setBackground(Ui.round(Ui.color(a, R.color.surface), Ui.dp(a, 12)));
        FrameLayout.LayoutParams hl = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        hl.setMargins(Ui.dp(a, 12), Ui.dp(a, 12), 0, 0);
        view.addView(hint, hl);

        ImageView center = Ui.iconButton(a, R.drawable.ic_center, R.color.icon, "回到全貌", v -> graph.fit());
        center.setBackground(Ui.round(Ui.color(a, R.color.surface), Ui.dp(a, 24)));
        center.setElevation(Ui.dp(a, 3));
        center.setImageTintList(ColorStateList.valueOf(Ui.color(a, R.color.icon)));
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 48),
                Gravity.BOTTOM | Gravity.END);
        cl.setMargins(0, 0, Ui.dp(a, 20), Ui.dp(a, 20));
        view.addView(center, cl);

        empty = Ui.text(a, "地圖還是空的。\n\n在筆記裡寫 #標籤，或用 [[筆記標題]] 連到另一則筆記，\n這裡就會畫出你的知識之間怎麼連在一起。",
                15, R.color.text_secondary, false);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(Ui.dp(a, 32), 0, Ui.dp(a, 32), 0);
        view.addView(empty, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
    }

    void refresh() {
        List<Note> notes = NoteStore.all(a);
        boolean none = notes.isEmpty();
        empty.setVisibility(none ? View.VISIBLE : View.GONE);
        hint.setVisibility(none ? View.GONE : View.VISIBLE);
        // 內容沒變就不重新排版，避免每次切過來位置都跳動
        StringBuilder sig = new StringBuilder();
        for (Note n : notes) sig.append(n.id).append(':').append(n.updated).append(';');
        String s = sig.toString();
        if (s.equals(lastSignature)) return;
        lastSignature = s;
        graph.setNotes(notes);
    }
}
