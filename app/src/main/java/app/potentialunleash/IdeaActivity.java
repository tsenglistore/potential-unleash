package app.potentialunleash;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;

/**
 * 靈感快速紀錄：只有一個打字框和語音按鈕。
 * 打字時自動儲存，按返回就完成；全部清空就刪掉這則靈感。
 */
public class IdeaActivity extends Activity {

    static final String EXTRA_ID = "id";
    private static final int REQ_VOICE = 1;
    private static final long SAVE_DELAY = 800;

    private Idea idea;
    private boolean stored;          // 這則靈感是否已經存進去過
    private EditText edit;
    private TextView status;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable saveTask = this::saveNow;

    static final String EXTRA_PROJECT = "project";

    static void open(Context c, String id) {
        open(c, id, null);
    }

    /** project 不是 null 時，新的靈感直接放進那個專案 */
    static void open(Context c, String id, String project) {
        Intent i = new Intent(c, IdeaActivity.class);
        if (id != null) i.putExtra(EXTRA_ID, id);
        if (project != null) i.putExtra(EXTRA_PROJECT, project);
        c.startActivity(i);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String id = getIntent().getStringExtra(EXTRA_ID);
        if (savedInstanceState != null && id == null) id = savedInstanceState.getString(EXTRA_ID);
        Idea existing = id == null ? null : NoteStore.idea(this, id);
        stored = existing != null;
        idea = stored ? existing : Idea.create();
        if (!stored) {
            String proj = getIntent().getStringExtra(EXTRA_PROJECT);
            if (proj != null) idea.project = proj;
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.top_bar));

        Ui.TopBar bar = Ui.topBar(this, "靈感", true);
        status = Ui.text(this, "", 13, R.color.text_secondary, false);
        status.setPadding(0, 0, Ui.dp(this, 12), 0);
        bar.actions.addView(status, Ui.wrap());
        root.addView(bar.view);
        root.addView(Ui.divider(this));

        edit = new EditText(this);
        edit.setHint("寫下剛剛閃過的想法……");
        edit.setTextSize(18);
        edit.setTextColor(Ui.color(this, R.color.text_primary));
        edit.setHintTextColor(Ui.color(this, R.color.text_secondary));
        edit.setBackground(null);
        edit.setGravity(Gravity.TOP | Gravity.START);
        edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        edit.setLineSpacing(0, 1.3f);
        edit.setPadding(Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 20), Ui.dp(this, 16));
        edit.setBackgroundColor(Ui.color(this, R.color.surface));
        edit.setText(idea.text);
        edit.setSelection(edit.getText().length());
        edit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {}
            @Override
            public void afterTextChanged(Editable s) {
                status.setText("");
                main.removeCallbacks(saveTask);
                main.postDelayed(saveTask, SAVE_DELAY);
            }
        });
        root.addView(edit, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(Ui.divider(this));
        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        tools.setBackgroundColor(Ui.color(this, R.color.nav_bg));
        tools.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 12), 0);
        tools.addView(Ui.iconButton(this, R.drawable.ic_mic, R.color.icon, "語音輸入", v -> startVoice()));
        root.addView(tools, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 52)));

        setContentView(root);
        Ui.fitSystemBars(this, root);

        edit.requestFocus();
        main.postDelayed(() -> {
            InputMethodManager imm = getSystemService(InputMethodManager.class);
            if (imm != null) imm.showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT);
        }, 200);
    }

    // ------------------------------------------------------------------ 自動儲存

    private void saveNow() {
        main.removeCallbacks(saveTask);
        String text = edit.getText().toString().trim();
        if (text.equals(idea.text.trim()) && (stored || text.isEmpty())) return;
        if (text.isEmpty()) {
            // 清空了：刪掉這則靈感
            if (stored) NoteStore.deleteIdea(this, idea.id);
            stored = false;
            idea.text = "";
            status.setText("");
            return;
        }
        idea.text = text;
        NoteStore.saveIdea(this, idea);
        stored = true;
        status.setText("已自動儲存");
    }

    @Override
    protected void onPause() {
        saveNow();
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (stored) out.putString(EXTRA_ID, idea.id);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        saveNow();
        super.onBackPressed();
    }

    // ------------------------------------------------------------------ 語音

    private void startVoice() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-TW");
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "說出你的靈感");
        try {
            startActivityForResult(i, REQ_VOICE);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "這支手機沒有語音輸入功能。也可以用鍵盤上的麥克風按鈕。", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_VOICE || resultCode != RESULT_OK || data == null) return;
        ArrayList<String> res = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (res == null || res.isEmpty()) return;
        int start = Math.max(edit.getSelectionStart(), 0);
        int end = Math.max(edit.getSelectionEnd(), 0);
        int lo = Math.min(start, end), hi = Math.max(start, end);
        edit.getText().replace(lo, hi, res.get(0));
        edit.setSelection(Math.min(lo + res.get(0).length(), edit.getText().length()));
    }
}
