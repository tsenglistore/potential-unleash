package app.potentialunleash;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.List;

/** 復原流程的引導畫面：一次只顯示一步，做完按「下一步」，不用想。 */
public class RecoveryActivity extends Activity {

    private static final String KEY_INDEX = "index";

    private List<RecoveryStep> steps;
    private int index;
    private TextView counter, stepText, noteText;
    private ProgressBar progress;
    private TextView prevButton, nextButton;
    private LinearLayout stepBox, doneBox;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        steps = NoteStore.recoverySteps(this);
        if (steps.isEmpty()) {
            finish();
            return;
        }
        if (savedInstanceState != null) index = Math.min(savedInstanceState.getInt(KEY_INDEX, 0), steps.size() - 1);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.bg));

        Ui.TopBar bar = Ui.topBar(this, "復原流程", true);
        bar.view.setBackgroundColor(Ui.color(this, R.color.bg));
        root.addView(bar.view);

        // 進度
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        head.setPadding(Ui.dp(this, 24), Ui.dp(this, 4), Ui.dp(this, 24), 0);
        counter = Ui.text(this, "", 14, R.color.text_secondary, true);
        head.addView(counter);
        progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(steps.size());
        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.color(this, R.color.accent)));
        LinearLayout.LayoutParams pl = Ui.matchWrap();
        pl.topMargin = Ui.dp(this, 6);
        head.addView(progress, pl);
        root.addView(head, Ui.matchWrap());

        // 中間：目前這一步（或完成畫面）
        FrameLayout middle = new FrameLayout(this);
        stepBox = new LinearLayout(this);
        stepBox.setOrientation(LinearLayout.VERTICAL);
        stepBox.setGravity(Gravity.CENTER);
        stepBox.setPadding(Ui.dp(this, 32), 0, Ui.dp(this, 32), 0);
        stepText = Ui.text(this, "", 28, R.color.text_primary, true);
        stepText.setGravity(Gravity.CENTER);
        stepText.setLineSpacing(Ui.dp(this, 6), 1f);
        stepBox.addView(stepText, Ui.matchWrap());
        noteText = Ui.text(this, "", 16, R.color.text_secondary, false);
        noteText.setGravity(Gravity.CENTER);
        noteText.setLineSpacing(Ui.dp(this, 4), 1f);
        LinearLayout.LayoutParams nl = Ui.matchWrap();
        nl.topMargin = Ui.dp(this, 16);
        stepBox.addView(noteText, nl);
        middle.addView(stepBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        doneBox = new LinearLayout(this);
        doneBox.setOrientation(LinearLayout.VERTICAL);
        doneBox.setGravity(Gravity.CENTER);
        doneBox.setPadding(Ui.dp(this, 32), 0, Ui.dp(this, 32), 0);
        TextView leaf = Ui.text(this, "🌱", 56, R.color.text_primary, false);
        leaf.setGravity(Gravity.CENTER);
        doneBox.addView(leaf, Ui.matchWrap());
        TextView doneTitle = Ui.text(this, "流程走完了", 26, R.color.text_primary, true);
        doneTitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dl = Ui.matchWrap();
        dl.topMargin = Ui.dp(this, 12);
        doneBox.addView(doneTitle, dl);
        TextView doneText = Ui.text(this, "躺平，是準備恢復元氣的過程。\n元氣正在回來，慢慢來就好。", 16, R.color.text_secondary, false);
        doneText.setGravity(Gravity.CENTER);
        doneText.setLineSpacing(Ui.dp(this, 4), 1f);
        LinearLayout.LayoutParams dt = Ui.matchWrap();
        dt.topMargin = Ui.dp(this, 12);
        doneBox.addView(doneText, dt);
        doneBox.setVisibility(View.GONE);
        middle.addView(doneBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(middle, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 下方按鈕
        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setPadding(Ui.dp(this, 24), Ui.dp(this, 12), Ui.dp(this, 24), Ui.dp(this, 24));
        prevButton = Ui.pill(this, "上一步", false, v -> go(index - 1));
        prevButton.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 14));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bl.setMarginEnd(Ui.dp(this, 12));
        buttons.addView(prevButton, bl);
        nextButton = Ui.pill(this, "下一步", true, v -> go(index + 1));
        nextButton.setTextSize(16);
        nextButton.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 14));
        buttons.addView(nextButton, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f));
        root.addView(buttons, Ui.matchWrap());

        setContentView(root);
        Ui.fitSystemBars(this, root);
        show();
    }

    /** index == steps.size() 代表完成畫面 */
    private void go(int to) {
        if (to < 0) return;
        if (to > steps.size()) {
            finish();
            return;
        }
        index = to;
        show();
    }

    private void show() {
        boolean done = index >= steps.size();
        stepBox.setVisibility(done ? View.GONE : View.VISIBLE);
        doneBox.setVisibility(done ? View.VISIBLE : View.GONE);
        progress.setProgress(done ? steps.size() : index + 1);
        if (done) {
            counter.setText("完成");
            prevButton.setVisibility(View.INVISIBLE);
            nextButton.setText("回去");
            return;
        }
        RecoveryStep st = steps.get(index);
        counter.setText("第 " + (index + 1) + " / " + steps.size() + " 步");
        stepText.setText(st.text);
        noteText.setText(st.note);
        noteText.setVisibility(st.note.trim().isEmpty() ? View.GONE : View.VISIBLE);
        prevButton.setVisibility(index == 0 ? View.INVISIBLE : View.VISIBLE);
        nextButton.setText(index == steps.size() - 1 ? "做完了" : "下一步");
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt(KEY_INDEX, index);
    }
}
