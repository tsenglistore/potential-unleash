package app.potentialunleash;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 「我是誰」全螢幕閱讀頁：只能看（可以選取複製），右上角按編輯才會進入編輯。 */
public class WhoamiActivity extends Activity {

    private TextView body, when;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.top_bar));

        Ui.TopBar bar = Ui.topBar(this, "我是誰", true);
        bar.addAction(R.drawable.ic_edit, "編輯", v -> startActivity(
                new Intent(this, EditorActivity.class).putExtra(EditorActivity.EXTRA_WHOAMI, true)));
        root.addView(bar.view);
        root.addView(Ui.divider(this));

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.color(this, R.color.surface));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 22);
        col.setPadding(p, Ui.dp(this, 20), p, Ui.dp(this, 48));
        body = Ui.text(this, "", 17, R.color.text_primary, false);
        body.setLineSpacing(0, 1.45f);
        body.setTextIsSelectable(true);
        col.addView(body, Ui.matchWrap());
        when = Ui.text(this, "", 12, R.color.text_secondary, false);
        LinearLayout.LayoutParams wl = Ui.matchWrap();
        wl.topMargin = Ui.dp(this, 24);
        col.addView(when, wl);
        scroll.addView(col, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        setContentView(root);
        Ui.fitSystemBars(this, root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        String text = NoteStore.whoami(this).trim();
        body.setText(text.isEmpty() ? "還沒寫。按右上角的編輯開始寫。" : text);
        body.setTextColor(Ui.color(this, text.isEmpty() ? R.color.text_secondary : R.color.text_primary));
        when.setText(text.isEmpty() ? "" : "最後更新：" + Ui.ago(NoteStore.whoamiUpdated(this)));
    }
}
