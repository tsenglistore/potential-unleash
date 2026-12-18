package app.potentialunleash;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.ImageDecoder;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Size;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 拍照取字：拍下書頁 → 辨識每一行 → 點選要的行 → 文字回到筆記。
 * 用 PaddleOCR（PP-OCRv6 small）在手機上離線辨識，模型包在 App 裡。照片用完就刪。
 */
public class ScanActivity extends Activity {

    static final String EXTRA_TEXT = "text";
    private static final int REQ_CAMERA = 1;
    private static final int MAX_SIDE = 4096;   // 盡量用原始解析度，小字、相近的字比較辨識得出來

    private LineSelectView picture;
    private TextView status, selectAllBtn, addBtn;
    private final List<String> lineTexts = new ArrayList<>();
    private final List<Rect> lineBoxes = new ArrayList<>();
    private Bitmap photo;
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // 趁使用者拍照的時候先把辨識模型載入，拍完就能馬上辨識
        new Thread(() -> {
            try {
                PaddleOcr.get(this);
            } catch (Throwable ignored) {
            }
        }).start();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF000000);

        Ui.TopBar bar = Ui.topBar(this, "拍照取字", true);
        bar.addAction(R.drawable.ic_camera, "重拍", v -> launchCamera());
        root.addView(bar.view);

        status = Ui.text(this, "", 14, android.R.color.white, false);
        status.setTextColor(0xFFFFFFFF);
        status.setGravity(Gravity.CENTER);
        status.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 8));
        root.addView(status, Ui.matchWrap());

        FrameLayout frame = new FrameLayout(this);
        picture = new LineSelectView(this);
        picture.listener = this::updateButtons;
        frame.addView(picture, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(frame, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setGravity(Gravity.CENTER_VERTICAL);
        buttons.setBackgroundColor(Ui.color(this, R.color.nav_bg));
        buttons.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
        selectAllBtn = Ui.pill(this, "全選", false, v -> picture.selectAll(picture.selected.size() < picture.count()));
        buttons.addView(selectAllBtn, Ui.wrap());
        buttons.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        addBtn = Ui.pill(this, "加入筆記", true, v -> finishWithText());
        buttons.addView(addBtn, Ui.wrap());
        root.addView(buttons, Ui.matchWrap());

        setContentView(root);
        Ui.fitSystemBars(this, root);
        updateButtons();

        // 被系統重建時（例如拍照時記憶體不足），等相機結果回來就好，不要再開一次相機
        if (savedInstanceState == null) launchCamera();
        else status.setText("讀取照片中…");
    }

    private void launchCamera() {
        //noinspection ResultOfMethodCallIgnored
        CaptureProvider.file(this).delete();
        Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        i.putExtra(MediaStore.EXTRA_OUTPUT, CaptureProvider.URI);
        i.setClipData(ClipData.newRawUri("", CaptureProvider.URI));
        i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(i, REQ_CAMERA);
            status.setText("拍下想要的那一頁");
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "找不到相機 App", Toast.LENGTH_LONG).show();
            finish();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_CAMERA) return;
        File f = CaptureProvider.file(this);
        if (resultCode != RESULT_OK || !f.exists() || f.length() == 0) {
            if (photo == null) finish();     // 第一次就取消：直接回到筆記
            return;
        }
        status.setText("讀取照片中…");
        new Thread(() -> {
            Bitmap b = decode(f);
            //noinspection ResultOfMethodCallIgnored
            f.delete();      // 只要文字，照片用完就刪
            main.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (b == null) {
                    status.setText("照片讀取失敗，請按右上角重拍");
                    return;
                }
                photo = b;
                picture.setImage(b);
                lineTexts.clear();
                lineBoxes.clear();
                updateButtons();
                recognize();
            });
        }).start();
    }

    /** 讀照片（自動轉正），最長邊最多 4096（一般手機照片幾乎就是原尺寸） */
    private static Bitmap decode(File f) {
        try {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(f), (decoder, info, src) -> {
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                Size s = info.getSize();
                int longest = Math.max(s.getWidth(), s.getHeight());
                if (longest > MAX_SIDE) {
                    float k = MAX_SIDE / (float) longest;
                    decoder.setTargetSize(Math.max(1, Math.round(s.getWidth() * k)),
                            Math.max(1, Math.round(s.getHeight() * k)));
                }
            });
        } catch (Exception e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ 辨識

    private void recognize() {
        if (photo == null || isFinishing()) return;
        status.setText("辨識文字中…");
        Bitmap b = photo;
        new Thread(() -> {
            List<PaddleOcr.Line> lines = null;
            String error = null;
            try {
                lines = PaddleOcr.get(this).recognize(b);
            } catch (Throwable e) {
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
            List<PaddleOcr.Line> result = lines;
            String err = error;
            main.post(() -> {
                if (isFinishing() || isDestroyed() || b != photo) return;
                if (result == null) status.setText("辨識失敗：" + err);
                else showLines(result);
            });
        }).start();
    }

    private void showLines(List<PaddleOcr.Line> result) {
        lineTexts.clear();
        lineBoxes.clear();
        for (PaddleOcr.Line line : result) {
            String t = normalize(toTraditional(line.text));
            if (t.isEmpty() || line.box.isEmpty()) continue;
            lineTexts.add(t);
            lineBoxes.add(line.box);
        }
        picture.setBoxes(lineBoxes);
        status.setText(lineTexts.isEmpty() ? "沒有找到文字，換個角度或光線重拍看看"
                : "找到 " + lineTexts.size() + " 行。點選要的行，手指劃過可以連續選");
        updateButtons();
    }

    private void updateButtons() {
        int n = picture.selected.size();
        boolean all = picture.count() > 0 && n == picture.count();
        selectAllBtn.setText(all ? "清除" : "全選");
        selectAllBtn.setVisibility(picture.count() == 0 ? View.INVISIBLE : View.VISIBLE);
        addBtn.setText(n == 0 ? "加入筆記" : "加入筆記（" + n + " 行）");
        addBtn.setEnabled(n > 0);
        addBtn.setAlpha(n > 0 ? 1f : 0.4f);
    }

    // ------------------------------------------------------------------ 組合文字

    /**
     * 依閱讀順序把選取的行接起來：
     * 直排（大部分框是瘦長的）由右往左；橫排照辨識順序（由上往下）。
     * 照書上的分段換行：同一段裡的行直接接上；段落結尾（這一行比較短）、下一行縮排、或中間跳過了幾行，才換行。
     */
    private void finishWithText() {
        List<Integer> sel = new ArrayList<>(picture.selected);
        if (sel.isEmpty()) return;
        int tall = 0;
        for (int i : sel) {
            Rect r = lineBoxes.get(i);
            if (r.height() > r.width() * 1.3f) tall++;
        }
        boolean vertical = tall * 2 > sel.size();
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < lineBoxes.size(); i++) order.add(i);
        if (vertical) {
            Collections.sort(order, (x, y) -> {
                int c = Integer.compare(lineBoxes.get(y).centerX(), lineBoxes.get(x).centerX());
                return c != 0 ? c : Integer.compare(lineBoxes.get(x).top, lineBoxes.get(y).top);
            });
        }
        StringBuilder out = new StringBuilder();
        // 整頁的行尾、行首位置（取中位數），用來判斷「短行」和「縮排」
        List<Integer> ends = new ArrayList<>(), starts = new ArrayList<>(), sizes = new ArrayList<>();
        for (Rect r : lineBoxes) {
            boolean tallBox = r.height() > r.width() * 1.3f;
            if (tallBox != vertical) continue;
            ends.add(vertical ? r.bottom : r.right);
            starts.add(vertical ? r.top : r.left);
            sizes.add(vertical ? r.width() : r.height());
        }
        int endLine = median(ends), startLine = median(starts), charSize = Math.max(1, median(sizes));
        int prevPos = -10, prevIdx = -1;
        for (int pos = 0; pos < order.size(); pos++) {
            int i = order.get(pos);
            if (!picture.selected.contains(i)) continue;
            String t = lineTexts.get(i);
            if (out.length() > 0) {
                Rect pr = lineBoxes.get(prevIdx), cr = lineBoxes.get(i);
                int prEnd = vertical ? pr.bottom : pr.right;
                int crStart = vertical ? cr.top : cr.left;
                boolean shortLine = prEnd < endLine - charSize * 1.5f;      // 上一行沒寫滿：段落結束
                boolean indent = crStart > startLine + charSize * 0.8f;     // 這一行有縮排：新段落
                if (pos != prevPos + 1 || shortLine || indent) {
                    out.append('\n');                       // 中間跳過了幾行：另起一段
                } else {
                    char last = out.charAt(out.length() - 1);
                    char first = t.charAt(0);
                    if (isLatin(last) && isLatin(first)) out.append(' ');   // 英文單字之間補空白
                }
            }
            out.append(t);
            prevPos = pos;
            prevIdx = i;
        }
        // 行與行接起來後再整理一次（行尾的標點可能要看下一行才知道是中文）
        setResult(RESULT_OK, new Intent().putExtra(EXTRA_TEXT, normalize(out.toString())));
        finish();
    }

    private static int median(List<Integer> v) {
        if (v.isEmpty()) return 0;
        List<Integer> c = new ArrayList<>(v);
        Collections.sort(c);
        return c.get(c.size() / 2);
    }

    // ------------------------------------------------------------------ 簡體轉繁體

    /** 簡→繁字表（OpenCC，只收「純簡體字」：本身在繁體也會用到的字，如 台、后、里、面，不轉） */
    private static java.util.Map<Character, Character> s2t;

    private String toTraditional(String text) {
        if (s2t == null) {
            java.util.Map<Character, Character> m = new java.util.HashMap<>();
            try (java.io.InputStream in = getAssets().open("s2t.txt")) {
                String pairs = new String(NoteStore.readAll(in), java.nio.charset.StandardCharsets.UTF_8);
                for (int i = 0; i + 1 < pairs.length(); i += 2) m.put(pairs.charAt(i), pairs.charAt(i + 1));
            } catch (Exception ignored) {
            }
            s2t = m;
        }
        StringBuilder b = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            Character t = s2t.get(c);
            b.append(t == null ? c : t);
        }
        return b.toString();
    }

    // ------------------------------------------------------------------ 標點

    static String normalize(String s) {
        // 0. 書的裝訂線、頁緣常被誤認成直線符號：一律拿掉
        s = s.replaceAll("[|｜¦│┃]", "").replaceAll("[ \\t]{2,}", " ").trim();
        // 1. 中文字之間的空格
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == ' ' && i > 0 && i < s.length() - 1 && isCjk(s.charAt(i - 1)) && isCjk(s.charAt(i + 1))) continue;
            b.append(c);
        }
        s = b.toString();
        // 2. 標點：前一個或後一個（略過空白）是中文才換
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            String full = fullWidth(c);
            if (full != null) {
                char prev = prevNonSpace(s, i), next = nextNonSpace(s, i);
                boolean cjk = isCjk(prev) || isCjk(next);
                // 小數點、英文縮寫裡的點不要動
                if (c == '.' && (Character.isDigit(prev) || !isCjk(prev))) cjk = false;
                if (cjk) {
                    // 標點前後多出來的空格一起拿掉
                    while (out.length() > 0 && out.charAt(out.length() - 1) == ' ') out.setLength(out.length() - 1);
                    out.append(full);
                    while (i + 1 < s.length() && s.charAt(i + 1) == ' ') i++;
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString();
    }

    private static String fullWidth(char c) {
        switch (c) {
            case ',': return "，";
            case ':': return "：";
            case ';': return "；";
            case '?': return "？";
            case '!': return "！";
            case '.': return "。";
            case '(': return "（";
            case ')': return "）";
            default: return null;
        }
    }

    private static char prevNonSpace(String s, int i) {
        for (int k = i - 1; k >= 0; k--) if (s.charAt(k) != ' ') return s.charAt(k);
        return ' ';
    }

    private static char nextNonSpace(String s, int i) {
        for (int k = i + 1; k < s.length(); k++) if (s.charAt(k) != ' ') return s.charAt(k);
        return ' ';
    }

    static boolean isCjk(char c) {
        Character.UnicodeBlock b = Character.UnicodeBlock.of(c);
        return b == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS
                || b == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A
                || b == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS
                || b == Character.UnicodeBlock.CJK_SYMBOLS_AND_PUNCTUATION
                || b == Character.UnicodeBlock.HALFWIDTH_AND_FULLWIDTH_FORMS
                || b == Character.UnicodeBlock.BOPOMOFO;
    }

    private static boolean isLatin(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                || c == ',' || c == '.' || c == ';' || c == ':' || c == '!' || c == '?';
    }

    @Override
    protected void onDestroy() {
        if (isFinishing()) {
            //noinspection ResultOfMethodCallIgnored
            CaptureProvider.file(this).delete();
        }
        super.onDestroy();
    }
}
