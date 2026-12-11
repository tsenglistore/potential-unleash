package app.potentialunleash;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognizerIntent;
import android.content.Context;
import android.text.Editable;
import android.text.Html;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ImageSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 寫／改筆記，也用來寫「我是誰」。
 * 從其他 App 按「分享」→「潛能解放」也會開這個畫面，內容自動帶入。
 */
public class EditorActivity extends Activity {

    static final String EXTRA_ID = "id";
    static final String EXTRA_TITLE = "title";
    static final String EXTRA_WHOAMI = "whoami";

    private static final int REQ_VOICE = 1;
    private static final int REQ_IMAGES = 2;
    private static final Pattern URL = Pattern.compile("https?://\\S+");

    private boolean whoamiMode;
    private boolean isNew;
    private Note note;                 // 正在編輯的筆記（尚未存檔前的狀態）
    private final List<String> originalImages = new ArrayList<>();
    private final List<String> addedImages = new ArrayList<>();   // 這次新加進來的圖（放棄時要刪掉）
    private String originalSnapshot = "";
    private boolean saved;
    private boolean fromShare;
    private int importing;

    private EditText titleEdit;
    private RichEditText bodyEdit;
    private int imgWidth;
    private int unsupportedImages;
    private String unsupportedExample = "";
    private HorizontalScrollView tagScroll;
    private LinearLayout tagFlow;
    private TextView principleToggle;
    private EditText lastFocused;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent in = getIntent();
        whoamiMode = in.getBooleanExtra(EXTRA_WHOAMI, false);
        String id = in.getStringExtra(EXTRA_ID);
        if (!whoamiMode) {
            Note existing = id == null ? null : NoteStore.get(this, id);
            isNew = existing == null;
            note = isNew ? Note.create() : existing;
            originalImages.addAll(note.images);
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.color.top_bar));
        String barTitle = whoamiMode ? "我是誰" : isNew ? "新筆記" : "編輯筆記";
        Ui.TopBar bar = Ui.topBar(this, barTitle, true);
        bar.addAction(R.drawable.ic_check, "儲存", v -> saveAndFinish());
        root.addView(bar.view);
        root.addView(Ui.divider(this));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Ui.color(this, R.color.surface));
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), Ui.dp(this, 24));
        scroll.addView(column);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        if (whoamiMode) {
            TextView guide = Ui.text(this, "用幾句話寫下：你是誰、你相信什麼、你想成為什麼樣的人。隨著你成長，隨時回來改。",
                    14, R.color.text_secondary, false);
            LinearLayout.LayoutParams gl = Ui.matchWrap();
            gl.topMargin = Ui.dp(this, 8);
            column.addView(guide, gl);
            bodyEdit = (RichEditText) field("例如：我是一個想用行銷與科技，幫小品牌做出好產品的人……", false);
            bodyEdit.setMinLines(10);
            bodyEdit.setText(NoteStore.whoami(this));
            column.addView(bodyEdit, fieldParams(12));
        } else {
            titleEdit = field("標題（可留空）", true);
            titleEdit.setTextSize(20);
            titleEdit.setText(note.title);
            column.addView(titleEdit, fieldParams(4));

            imgWidth = RichText.contentWidth(this);
            bodyEdit = (RichEditText) field("寫下你學到的觀念、想法、重點……\n\n可以直接貼上圖片和有格式的文字", false);
            bodyEdit.setMinLines(8);
            // 內文是圖文穿插：圖片就在文字之間
            bodyEdit.setText(RichText.fromHtml(this, note.bodyHtml, imgWidth));
            bodyEdit.pasteListener = new RichEditText.PasteListener() {
                @Override
                public boolean onPaste(ClipData clip) { return handlePaste(clip); }

                @Override
                public void onImageData(byte[] data) { importData(data); }
            };
            column.addView(bodyEdit, fieldParams(8));

            // 標籤區固定在工具列上方（鍵盤打開也看得到），見下面 tagBar()

            String preTitle = in.getStringExtra(EXTRA_TITLE);
            if (isNew && preTitle != null) titleEdit.setText(preTitle);
            if (isNew) handleShare(in);
        }

        root.addView(Ui.divider(this));
        if (!whoamiMode) {
            root.addView(tagBar());
            renderTags();
        }
        root.addView(toolbar());

        setContentView(root);
        Ui.fitSystemBars(this, root);

        // 分享進來的內容還沒存：按返回時要問，不能直接丟掉
        originalSnapshot = fromShare ? "\u0001" : snapshot();
        lastFocused = bodyEdit;
        EditText focus = whoamiMode ? bodyEdit
                : (isNew && in.getStringExtra(EXTRA_TITLE) == null && !fromShare) ? titleEdit : bodyEdit;
        focus.requestFocus();
        focus.setSelection(focus.getText().length());
        if (isNew || whoamiMode) {
            main.postDelayed(() -> {
                InputMethodManager imm = getSystemService(InputMethodManager.class);
                if (imm != null) imm.showSoftInput(focus, InputMethodManager.SHOW_IMPLICIT);
            }, 250);
        }
    }

    private EditText field(String hint, boolean single) {
        EditText e = single ? new EditText(this) : new RichEditText(this);
        e.setHint(hint);
        e.setTextSize(16);
        e.setTextColor(Ui.color(this, R.color.text_primary));
        e.setHintTextColor(Ui.color(this, R.color.text_secondary));
        e.setBackground(null);
        e.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 10));
        if (single) {
            e.setSingleLine(true);
        } else {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            e.setGravity(Gravity.TOP | Gravity.START);
            e.setLineSpacing(0, 1.3f);
        }
        e.setOnFocusChangeListener((v, has) -> {
            if (has) lastFocused = (EditText) v;
        });
        return e;
    }

    private LinearLayout.LayoutParams fieldParams(int topDp) {
        LinearLayout.LayoutParams lp = Ui.matchWrap();
        lp.topMargin = Ui.dp(this, topDp);
        return lp;
    }

    // ------------------------------------------------------------------ 下方工具列

    private View toolbar() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundColor(Ui.color(this, R.color.nav_bg));
        row.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 12), 0);
        row.addView(Ui.iconButton(this, R.drawable.ic_mic, R.color.icon, "語音輸入", v -> startVoice()));
        if (!whoamiMode) {
            row.addView(Ui.iconButton(this, R.drawable.ic_image, R.color.icon, "加入圖片", v -> pickImages()));
            row.addView(Ui.iconButton(this, R.drawable.ic_tag, R.color.icon, "加入標籤", v -> addTag()));
            View spacer = new View(this);
            row.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
            principleToggle = Ui.text(this, "", 13, R.color.gold, true);
            principleToggle.setPadding(Ui.dp(this, 12), Ui.dp(this, 6), Ui.dp(this, 12), Ui.dp(this, 6));
            principleToggle.setOnClickListener(v -> {
                note.principle = !note.principle;
                note.principleAt = note.principle ? System.currentTimeMillis() : 0;
                updatePrincipleToggle();
            });
            updatePrincipleToggle();
            row.addView(principleToggle, Ui.wrap());
        }
        row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 52)));
        return row;
    }

    private void updatePrincipleToggle() {
        principleToggle.setText(note.principle ? "★ 核心原則" : "☆ 設為原則");
        principleToggle.setBackground(note.principle
                ? Ui.round(Ui.color(this, R.color.gold_soft), Ui.dp(this, 16))
                : Ui.roundStroke(0, Ui.color(this, R.color.gold), Ui.dp(this, 1), Ui.dp(this, 16)));
    }

    // ------------------------------------------------------------------ 語音

    private void startVoice() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-TW");
        i.putExtra(RecognizerIntent.EXTRA_PROMPT, "請說，說完會自動轉成文字");
        try {
            startActivityForResult(i, REQ_VOICE);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "這支手機沒有語音輸入功能。也可以用鍵盤上的麥克風按鈕。", Toast.LENGTH_LONG).show();
        }
    }

    private void insertAtCursor(EditText e, String text) {
        int start = Math.max(e.getSelectionStart(), 0);
        int end = Math.max(e.getSelectionEnd(), 0);
        int lo = Math.min(start, end), hi = Math.max(start, end);
        e.getText().replace(lo, hi, text);
        e.setSelection(Math.min(lo + text.length(), e.getText().length()));
        e.requestFocus();
    }

    // ------------------------------------------------------------------ 標籤與連結

    /** 工具列上方那一排標籤，可以左右滑 */
    private View tagBar() {
        tagScroll = new HorizontalScrollView(this);
        tagScroll.setHorizontalScrollBarEnabled(false);
        tagScroll.setBackgroundColor(Ui.color(this, R.color.nav_bg));
        tagFlow = new LinearLayout(this);
        tagFlow.setOrientation(LinearLayout.HORIZONTAL);
        tagFlow.setGravity(Gravity.CENTER_VERTICAL);
        tagFlow.setPadding(Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 4));
        tagScroll.addView(tagFlow);
        return tagScroll;
    }

    /** 每個標籤一顆膠囊，點一下就移除；最前面是「＋ 標籤」 */
    private void renderTags() {
        if (tagFlow == null) return;
        tagFlow.removeAllViews();
        TextView add = Ui.chip(this, "＋ 標籤", true);
        add.setOnClickListener(v -> addTag());
        tagFlow.addView(add, chipParams());
        for (String t : new ArrayList<>(note.tags)) {
            TextView chip = Ui.chip(this, "#" + t + "  ✕", false);
            chip.setContentDescription("移除標籤 " + t);
            chip.setOnClickListener(v -> {
                note.tags.remove(t);
                renderTags();
            });
            tagFlow.addView(chip, chipParams());
        }
        if (note.tags.isEmpty()) {
            TextView hint = Ui.text(this, "還沒有標籤", 13, R.color.text_secondary, false);
            tagFlow.addView(hint, chipParams());
        }
    }

    private LinearLayout.LayoutParams chipParams() {
        LinearLayout.LayoutParams lp = Ui.wrap();
        lp.setMarginEnd(Ui.dp(this, 8));
        return lp;
    }

    /** 從用過的標籤選一個，或輸入新標籤 */
    private void addTag() {
        List<String> existing = new ArrayList<>();
        for (String t : NoteStore.tagCounts(this).keySet()) if (!note.tags.contains(t)) existing.add(t);
        if (existing.isEmpty()) {
            newTagDialog();
            return;
        }
        List<String> items = new ArrayList<>();
        items.add("＋ 新標籤");
        for (String t : existing) items.add("#" + t);
        new AlertDialog.Builder(this)
                .setTitle("加入標籤")
                .setItems(items.toArray(new String[0]), (d, which) -> {
                    if (which == 0) {
                        newTagDialog();
                    } else {
                        note.addTag(existing.get(which - 1));
                        renderTags();
                    }
                })
                .show();
    }

    private void newTagDialog() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("例如：行銷、生活、創業");
        LinearLayout box = new LinearLayout(this);
        int p = Ui.dp(this, 20);
        box.setPadding(p, Ui.dp(this, 8), p, 0);
        box.addView(input, Ui.matchWrap());
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("新標籤")
                .setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton("加入", null)
                .create();
        dialog.setOnShowListener(x -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            // 可以一次輸入多個，用空白或逗號分開
            boolean any = false;
            for (String part : input.getText().toString().split("[,，、\\s]+")) {
                String t = Note.cleanTag(part);
                if (!t.isEmpty()) {
                    note.addTag(t);
                    any = true;
                }
            }
            if (!any) {
                input.setError("標籤只能有文字、數字、底線或連字號");
                return;
            }
            renderTags();
            dialog.dismiss();
        }));
        dialog.show();
        input.requestFocus();
        main.postDelayed(() -> showKeyboard(input), 150);
    }

    private static boolean needsSpaceBefore(EditText e) {
        int pos = Math.max(e.getSelectionStart(), 0);
        if (pos == 0) return false;
        char c = e.getText().charAt(pos - 1);
        return !Character.isWhitespace(c);
    }

    private void showKeyboard(EditText e) {
        e.requestFocus();
        InputMethodManager imm = getSystemService(InputMethodManager.class);
        if (imm != null) imm.showSoftInput(e, InputMethodManager.SHOW_IMPLICIT);
    }

    // ------------------------------------------------------------------ 圖片

    private void pickImages() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try {
            startActivityForResult(Intent.createChooser(i, "選擇圖片"), REQ_IMAGES);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "找不到可以選圖片的 App", Toast.LENGTH_SHORT).show();
        }
    }

    private void importUris(List<Uri> uris) {
        if (uris.isEmpty()) return;
        importing++;
        Toast.makeText(this, "正在加入 " + uris.size() + " 張圖片…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            List<String> names = new ArrayList<>();
            for (Uri u : uris) {
                String name = ImageUtil.importImage(getApplicationContext(), u);
                if (name != null) names.add(name);
            }
            main.post(() -> {
                importing--;
                if (isFinishing() || isDestroyed()) {
                    for (String n : names) ImageUtil.deleteImage(this, n);
                    return;
                }
                addedImages.addAll(names);
                Editable ed = bodyEdit.getText();
                int at = Math.max(bodyEdit.getSelectionEnd(), 0);
                for (String n : names) at = RichText.insertImage(this, ed, at, n, imgWidth);
                bodyEdit.setSelection(Math.min(at, ed.length()));
                if (names.size() < uris.size()) {
                    Toast.makeText(this, (uris.size() - names.size()) + " 張圖片讀取失敗：" + ImageUtil.lastError,
                            Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    // ------------------------------------------------------------------ 貼上

    /** 長按「貼上」：圖片插在游標處；網頁、文件複製的格式照原樣保留 */
    private boolean handlePaste(ClipData clip) {
        Editable e = bodyEdit.getText();
        int a = Math.max(0, bodyEdit.getSelectionStart()), b = Math.max(0, bodyEdit.getSelectionEnd());
        int at = Math.min(a, b);
        if (Math.max(a, b) > at) e.delete(at, Math.max(a, b));
        List<Uri> imageUris = new ArrayList<>();
        Map<String, String> downloads = new LinkedHashMap<>();
        for (int i = 0; i < clip.getItemCount(); i++) {
            ClipData.Item item = clip.getItemAt(i);
            Uri u = item.getUri();
            boolean hasText = item.getHtmlText() != null || item.getText() != null;
            if (u != null && isImage(clip, u, hasText)) {
                imageUris.add(u);
                if (!hasText) continue;
            }
            CharSequence piece;
            if (item.getHtmlText() != null) piece = pastedHtml(item.getHtmlText(), downloads);
            else piece = item.coerceToStyledText(this);
            if (piece == null || piece.length() == 0) continue;
            e.insert(at, piece);
            at += piece.length();
        }
        bodyEdit.setSelection(Math.min(at, e.length()));
        if (imageUris.isEmpty() && downloads.isEmpty() && clip.getDescription() != null
                && clip.getDescription().hasMimeType("image/*")) {
            Toast.makeText(this, "剪貼簿有圖片但讀不到（" + describe(clip) + "）", Toast.LENGTH_LONG).show();
        }
        if (!imageUris.isEmpty()) importUris(imageUris);
        if (!downloads.isEmpty()) downloadImages(downloads);
        if (unsupportedImages > 0) {
            Toast.makeText(this, unsupportedImages + " 張圖片的來源讀不到：" + unsupportedExample, Toast.LENGTH_LONG).show();
            unsupportedImages = 0;
        }
        return true;
    }

    /** 這個檔案網址是不是圖片；有附文字時只有確定是圖片才算 */
    private boolean isImage(ClipData clip, Uri u, boolean hasText) {
        String type = null;
        try {
            type = getContentResolver().getType(ImageUtil.fixUri(u));
        } catch (Exception ignored) {
        }
        if (type != null && type.startsWith("image/")) return true;
        if (hasText) return false;
        if (type == null) return true;   // 讀不到類型：先當圖片試
        return !type.startsWith("text/") && clip.getDescription().hasMimeType("image/*");
    }

    /** 剪貼簿裡有什麼（找不到圖片時顯示，方便查原因） */
    private static String describe(ClipData clip) {
        StringBuilder b = new StringBuilder();
        android.content.ClipDescription d = clip.getDescription();
        for (int i = 0; d != null && i < d.getMimeTypeCount(); i++) b.append(i == 0 ? "" : ", ").append(d.getMimeType(i));
        b.append("；").append(clip.getItemCount()).append(" 項");
        if (clip.getItemCount() > 0) {
            ClipData.Item it = clip.getItemAt(0);
            if (it.getUri() != null) b.append("，有檔案網址");
            if (it.getHtmlText() != null) b.append("，有格式文字");
            else if (it.getText() != null) b.append("，有文字");
        }
        return b.toString();
    }

    /** 鍵盤送進來的圖片資料：存進 App 後插在游標處 */
    private void importData(byte[] data) {
        importing++;
        Context app = getApplicationContext();
        new Thread(() -> {
            String name = ImageUtil.importBytes(app, data);
            main.post(() -> {
                importing--;
                if (name == null) {
                    Toast.makeText(this, "這張圖片讀取失敗：" + ImageUtil.lastError, Toast.LENGTH_LONG).show();
                    return;
                }
                if (isFinishing() || isDestroyed()) {
                    ImageUtil.deleteImage(this, name);
                    return;
                }
                addedImages.add(name);
                Editable ed = bodyEdit.getText();
                int at = RichText.insertImage(this, ed, Math.max(bodyEdit.getSelectionEnd(), 0), name, imgWidth);
                bodyEdit.setSelection(Math.min(at, ed.length()));
            });
        }).start();
    }

    /** 網頁複製來的 HTML：保留格式，裡面的圖片先放灰色方塊，背景下載完再換上 */
    private CharSequence pastedHtml(String html, Map<String, String> downloads) {
        SpannableStringBuilder b = new SpannableStringBuilder(Html.fromHtml(html, Html.FROM_HTML_MODE_LEGACY,
                src -> RichText.placeholder(this, imgWidth), null));
        RichText.trim(b);
        ImageSpan[] spans = b.getSpans(0, b.length(), ImageSpan.class);
        java.util.Arrays.sort(spans, (x, y) -> Integer.compare(b.getSpanStart(y), b.getSpanStart(x)));
        for (ImageSpan sp : spans) {
            String src = sp.getSource();
            int st = b.getSpanStart(sp), en = b.getSpanEnd(sp);
            b.removeSpan(sp);
            if (src == null || !(src.startsWith("http") || src.startsWith("data:image")
                    || src.startsWith("content://") || src.startsWith("file://"))) {
                b.delete(st, en);
                unsupportedImages++;
                unsupportedExample = src == null ? "（沒有來源）" : src.substring(0, Math.min(40, src.length()));
                continue;
            }
            String key = RichText.PENDING + java.util.UUID.randomUUID();
            b.setSpan(new ImageSpan(RichText.placeholder(this, imgWidth), key), st, en,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            downloads.put(key, src);
        }
        return b;
    }

    private static final int REQ_MEDIA = 3;
    private Map<String, String> waitingForPermission;

    private static String photoPermission() {
        return android.os.Build.VERSION.SDK_INT >= 33 ? android.Manifest.permission.READ_MEDIA_IMAGES
                : android.Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    /** 有圖片在手機相簿（media）裡、又還沒有讀取相片權限 */
    private boolean needsPhotoPermission(Map<String, String> jobs) {
        if (checkSelfPermission(photoPermission()) == android.content.pm.PackageManager.PERMISSION_GRANTED) return false;
        for (String src : jobs.values()) {
            if (src.startsWith("content://") && "media".equals(ImageUtil.fixUriString(src).getAuthority())) return true;
        }
        return false;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQ_MEDIA && waitingForPermission != null) {
            Map<String, String> jobs = waitingForPermission;
            waitingForPermission = null;
            importing--;
            startDownloads(jobs);   // 沒給權限也試一次，失敗會顯示原因
        }
    }

    private void downloadImages(Map<String, String> jobs) {
        if (needsPhotoPermission(jobs)) {
            importing++;   // 等權限期間不能存檔
            waitingForPermission = jobs;
            Toast.makeText(this, "貼上的圖片在手機相簿裡，需要允許讀取相片", Toast.LENGTH_LONG).show();
            requestPermissions(new String[]{photoPermission()}, REQ_MEDIA);
            return;
        }
        startDownloads(jobs);
    }

    private void startDownloads(Map<String, String> jobs) {
        importing++;
        Context app = getApplicationContext();
        new Thread(() -> {
            int failed = 0;
            for (Map.Entry<String, String> job : jobs.entrySet()) {
                byte[] data = fetchImage(job.getValue());
                String name = data == null ? null : ImageUtil.importBytes(app, data);
                if (name == null) failed++;
                main.post(() -> replacePending(job.getKey(), name));
            }
            int f = failed;
            main.post(() -> {
                importing--;
                if (f > 0) Toast.makeText(this, f + " 張圖片讀取失敗：" + ImageUtil.lastError, Toast.LENGTH_LONG).show();
            });
        }).start();
    }

    /** 灰色方塊換成下載好的圖；下載失敗就拿掉 */
    private void replacePending(String key, String name) {
        if (isFinishing() || isDestroyed()) {
            if (name != null) ImageUtil.deleteImage(this, name);
            return;
        }
        Editable e = bodyEdit.getText();
        for (ImageSpan sp : e.getSpans(0, e.length(), ImageSpan.class)) {
            if (!key.equals(sp.getSource())) continue;
            int st = e.getSpanStart(sp), en = e.getSpanEnd(sp);
            e.removeSpan(sp);
            android.graphics.drawable.Drawable d = name == null ? null : RichText.imageDrawable(this, name, imgWidth);
            if (d == null) {
                e.delete(st, en);
            } else {
                e.setSpan(new ImageSpan(d, RichText.SRC + name), st, en, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                addedImages.add(name);
            }
            return;
        }
        if (name != null) ImageUtil.deleteImage(this, name);
    }

    private byte[] fetchImage(String src) {
        try {
            if (src.startsWith("content://") || src.startsWith("file://")) {
                try (java.io.InputStream in = getContentResolver().openInputStream(ImageUtil.fixUriString(src))) {
                    return in == null ? null : NoteStore.readAll(in);
                }
            }
            if (src.startsWith("data:")) {
                int comma = src.indexOf(',');
                return comma < 0 ? null : android.util.Base64.decode(src.substring(comma + 1), android.util.Base64.DEFAULT);
            }
            java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(src).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) PotentialUnleash");
            try {
                if (c.getResponseCode() >= 400) return null;
                if (c.getContentLengthLong() > 20L * 1024 * 1024) return null;
                return NoteStore.readAll(c.getInputStream());
            } finally {
                c.disconnect();
            }
        } catch (Exception e) {
            ImageUtil.lastError = e.getClass().getSimpleName() + "（" + src.substring(0, Math.min(40, src.length())) + "…）";
            return null;
        }
    }

    // ------------------------------------------------------------------ 分享進來

    @SuppressWarnings("deprecation")
    private void handleShare(Intent in) {
        String action = in.getAction();
        if (!Intent.ACTION_SEND.equals(action) && !Intent.ACTION_SEND_MULTIPLE.equals(action)) return;
        fromShare = true;

        String text = in.getStringExtra(Intent.EXTRA_TEXT);
        String subject = in.getStringExtra(Intent.EXTRA_SUBJECT);
        if (text != null) {
            text = text.trim();
            // 分享進來的網址不保留
            text = URL.matcher(text).replaceAll("").replaceAll("[ \\t]{2,}", " ").trim();
            if (subject != null && !subject.trim().isEmpty() && !text.equals(subject.trim())) {
                titleEdit.setText(subject.trim());
            }
            text = note.moveTagsOut(text);   // 分享進來的 #標籤 直接放到標籤區
            bodyEdit.setText(text.isEmpty() ? "" : text + "\n\n");
            bodyEdit.setSelection(bodyEdit.getText().length());
        } else if (subject != null) {
            titleEdit.setText(subject.trim());
        }

        List<Uri> uris = new ArrayList<>();
        if (Intent.ACTION_SEND.equals(action)) {
            Uri u = in.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u != null) uris.add(u);
        } else {
            ArrayList<Uri> list = in.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (list != null) uris.addAll(list);
        }
        ClipData clip = in.getClipData();
        if (uris.isEmpty() && clip != null && in.getType() != null && in.getType().startsWith("image/")) {
            for (int i = 0; i < clip.getItemCount(); i++) {
                Uri u = clip.getItemAt(i).getUri();
                if (u != null) uris.add(u);
            }
        }
        importUris(uris);
    }

    // ------------------------------------------------------------------ 結果

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;
        if (requestCode == REQ_VOICE) {
            ArrayList<String> res = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (res != null && !res.isEmpty()) {
                EditText target = lastFocused != null ? lastFocused : bodyEdit;
                insertAtCursor(target, res.get(0));
            }
        } else if (requestCode == REQ_IMAGES) {
            List<Uri> uris = new ArrayList<>();
            ClipData clip = data.getClipData();
            if (clip != null) {
                for (int i = 0; i < clip.getItemCount(); i++) uris.add(clip.getItemAt(i).getUri());
            } else if (data.getData() != null) {
                uris.add(data.getData());
            }
            importUris(uris);
        }
    }

    // ------------------------------------------------------------------ 存檔與離開

    private String snapshot() {
        if (whoamiMode) return bodyEdit.getText().toString();
        return titleEdit.getText() + "\u0000" + RichText.toHtml(bodyEdit.getText())
                + "\u0000" + note.principle + "\u0000" + note.tags;
    }

    private boolean dirty() {
        return !snapshot().equals(originalSnapshot) || !addedImages.isEmpty();
    }

    private void saveAndFinish() {
        if (importing > 0) {
            Toast.makeText(this, "圖片還在加入中，請稍等", Toast.LENGTH_SHORT).show();
            return;
        }
        if (whoamiMode) {
            String text = bodyEdit.getText().toString().trim();
            if (!text.equals(NoteStore.whoami(this).trim())) NoteStore.setWhoami(this, text);
            saved = true;
            finish();
            return;
        }
        note.title = note.moveTagsOut(titleEdit.getText().toString().trim());
        // 內文裡如果還是打了 #標籤，存檔時搬到標籤區；格式與圖片照原樣存
        SpannableStringBuilder content = new SpannableStringBuilder(bodyEdit.getText());
        note.moveTagsOutRich(content);
        note.bodyHtml = RichText.toHtml(content);
        note.body = RichText.plain(content);
        note.images.clear();
        note.images.addAll(RichText.images(content));
        if (note.isEmpty()) {
            Toast.makeText(this, "空白筆記不會儲存", Toast.LENGTH_SHORT).show();
            discard();
            return;
        }
        if (dirty() || isNew) {
            NoteStore.save(this, note);
            // 原本有、這次移除的圖片，存檔後才真的刪掉
            for (String img : originalImages) if (!note.images.contains(img)) ImageUtil.deleteImage(this, img);
            for (String img : addedImages) if (!note.images.contains(img)) ImageUtil.deleteImage(this, img);
            if (fromShare) Toast.makeText(this, "已存進潛能解放", Toast.LENGTH_SHORT).show();
        }
        saved = true;
        finish();
    }

    /** 放棄修改：這次新加的圖片要刪掉 */
    private void discard() {
        for (String img : addedImages) ImageUtil.deleteImage(this, img);
        addedImages.clear();
        saved = true;
        finish();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (!dirty()) {
            discard();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("要儲存嗎？")
                .setMessage(whoamiMode ? "「我是誰」有修改還沒儲存。" : "這則筆記有修改還沒儲存。")
                .setPositiveButton("儲存", (d, w) -> saveAndFinish())
                .setNegativeButton("不儲存", (d, w) -> discard())
                .setNeutralButton("繼續編輯", null)
                .show();
    }

    @Override
    protected void onDestroy() {
        // 被系統關掉、又沒存檔：清掉這次匯入但沒用到的圖片
        if (!saved && isFinishing()) {
            for (String img : addedImages) ImageUtil.deleteImage(this, img);
        }
        super.onDestroy();
    }
}
