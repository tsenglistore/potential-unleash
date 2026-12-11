package app.potentialunleash;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.text.Html;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ImageSpan;

import java.util.ArrayList;
import java.util.List;

/**
 * 筆記內文的「圖文穿插＋格式」。
 * 存檔格式是 HTML（粗體、斜體、底線、顏色、標題、連結、清單、引用等都保留），
 * 內文裡的圖片寫成 <img src="pu:檔名">，檔案在 files/images/。
 */
final class RichText {

    static final String SRC = "pu:";
    static final String PENDING = "pending:";
    static final char OBJ = '￼';

    private RichText() {}

    /** 內文圖片要顯示多寬（螢幕寬扣掉左右邊界） */
    static int contentWidth(Context c) {
        return c.getResources().getDisplayMetrics().widthPixels - Ui.dp(c, 40);
    }

    /** HTML → 可顯示／可編輯的文字（圖片載入成實際大小） */
    static SpannableStringBuilder fromHtml(Context c, String html, int width) {
        Spanned sp = Html.fromHtml(html == null ? "" : html, Html.FROM_HTML_MODE_LEGACY, src -> {
            if (src != null && src.startsWith(SRC)) {
                Drawable d = imageDrawable(c, src.substring(SRC.length()), width);
                if (d != null) return d;
            }
            return placeholder(c, width);
        }, null);
        SpannableStringBuilder b = new SpannableStringBuilder(sp);
        trim(b);
        return b;
    }

    /** 可顯示的文字 → HTML（存檔用） */
    static String toHtml(Spanned s) {
        SpannableStringBuilder b = new SpannableStringBuilder(s);
        trim(b);
        return Html.toHtml(b, Html.TO_HTML_PARAGRAPH_LINES_CONSECUTIVE);
    }

    /** 純文字版本（搜尋、列表預覽、標題用） */
    static String plain(CharSequence s) {
        return s.toString().replace(String.valueOf(OBJ), "").replaceAll("\n{3,}", "\n\n").trim();
    }

    /** 內文裡依序出現的圖片檔名 */
    static List<String> images(Spanned s) {
        List<String> out = new ArrayList<>();
        ImageSpan[] spans = s.getSpans(0, s.length(), ImageSpan.class);
        java.util.Arrays.sort(spans, (x, y) -> Integer.compare(s.getSpanStart(x), s.getSpanStart(y)));
        for (ImageSpan sp : spans) {
            String src = sp.getSource();
            if (src != null && src.startsWith(SRC)) {
                String name = src.substring(SRC.length());
                if (!out.contains(name)) out.add(name);
            }
        }
        return out;
    }

    /** 舊格式（純文字＋另外一排圖片）轉成新格式：圖片放在內文最上面 */
    static String legacyHtml(String body, List<String> images) {
        StringBuilder h = new StringBuilder();
        for (String img : images) h.append("<p><img src=\"").append(SRC).append(img).append("\"></p>");
        if (body != null && !body.isEmpty()) {
            for (String para : body.split("\n\n+")) {
                h.append("<p>").append(TextUtils.htmlEncode(para).replace("\n", "<br>")).append("</p>");
            }
        }
        return h.toString();
    }

    // ------------------------------------------------------------------ 圖片

    static Drawable imageDrawable(Context c, String name, int width) {
        Bitmap b = ImageUtil.decodeForWidth(c, name, width);
        if (b == null) return null;
        BitmapDrawable d = new BitmapDrawable(c.getResources(), b);
        int w = Math.min(width, Math.max(1, b.getWidth() * 3));   // 小圖放大最多 3 倍
        w = Math.min(w, width);
        int h = Math.max(1, Math.round(w * (b.getHeight() / (float) b.getWidth())));
        d.setBounds(0, 0, w, h);
        return d;
    }

    /** 圖片還在下載／讀不到時的灰色方塊 */
    static Drawable placeholder(Context c, int width) {
        ColorDrawable d = new ColorDrawable(Ui.color(c, R.color.divider));
        d.setBounds(0, 0, width, width * 9 / 16);
        return d;
    }

    /** 在 at 的位置插入一張圖，圖片自己一行 */
    static int insertImage(Context c, Editable e, int at, String name, int width) {
        Drawable d = imageDrawable(c, name, width);
        if (d == null) return at;
        return insertSpan(e, at, new ImageSpan(d, SRC + name));
    }

    static int insertSpan(Editable e, int at, ImageSpan span) {
        at = Math.max(0, Math.min(at, e.length()));
        StringBuilder piece = new StringBuilder();
        boolean needBefore = at > 0 && e.charAt(at - 1) != '\n';
        if (needBefore) piece.append('\n');
        int objPos = piece.length();
        piece.append(OBJ);
        boolean needAfter = at >= e.length() || e.charAt(at) != '\n';
        if (needAfter) piece.append('\n');
        SpannableStringBuilder s = new SpannableStringBuilder(piece);
        s.setSpan(span, objPos, objPos + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        e.insert(at, s);
        return at + s.length();
    }

    /** 去掉開頭結尾的空白行 */
    static void trim(SpannableStringBuilder b) {
        int end = b.length();
        while (end > 0 && Character.isWhitespace(b.charAt(end - 1))) end--;
        if (end < b.length()) b.delete(end, b.length());
        int start = 0;
        while (start < b.length() && (b.charAt(start) == '\n' || b.charAt(start) == ' ')) start++;
        if (start > 0) b.delete(0, start);
    }
}
