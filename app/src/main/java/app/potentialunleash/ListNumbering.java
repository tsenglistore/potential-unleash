package app.potentialunleash;

import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 編號清單：
 * - 工具列按鈕：在游標所在的行前面加上「1. 」（接續上一行的編號）；已經有編號就拿掉。
 * - 在有編號的行按 Enter：下一行自動出現下一個號碼；在只有號碼的空行按 Enter：結束編號。
 * 也認得「1.」「1、」「1)」這些寫法（例如舊筆記裡的「1.先回想」）。
 */
final class ListNumbering {

    private static final Pattern ITEM = Pattern.compile("^([ \\t\\u3000]*)(\\d{1,3})([.．、)）])(?!\\d)([ \\t]?)(.*)$", Pattern.DOTALL);

    private ListNumbering() {}

    static void attach(EditText e) {
        e.addTextChangedListener(new TextWatcher() {
            int newlineAt = -1;
            boolean busy;

            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                newlineAt = (!busy && count == 1 && before == 0 && start < s.length() && s.charAt(start) == '\n')
                        ? start : -1;
            }

            @Override
            public void afterTextChanged(Editable s) {
                int nl = newlineAt;
                newlineAt = -1;
                if (busy || nl < 0 || nl >= s.length() || s.charAt(nl) != '\n') return;
                int lineStart = lineStart(s, nl);
                Matcher m = ITEM.matcher(s.subSequence(lineStart, nl));
                if (!m.matches()) return;
                busy = true;
                try {
                    if (m.group(5).trim().isEmpty()) {
                        // 只有號碼的空行再按 Enter：拿掉號碼和剛按的換行，結束清單
                        s.delete(lineStart, nl + 1);
                    } else {
                        int next = Integer.parseInt(m.group(2)) + 1;
                        String prefix = m.group(1) + next + m.group(3) + m.group(4);
                        s.insert(nl + 1, prefix);
                        e.setSelection(Math.min(s.length(), nl + 1 + prefix.length()));
                    }
                } finally {
                    busy = false;
                }
            }
        });
    }

    /** 工具列按鈕：游標所在的行加上／拿掉編號 */
    static void toggle(EditText e) {
        Editable s = e.getText();
        int cur = Math.max(0, e.getSelectionStart());
        int lineStart = cur == 0 ? 0 : lineStart(s, cur);
        int lineEnd = s.toString().indexOf('\n', lineStart);
        if (lineEnd < 0) lineEnd = s.length();
        Matcher m = ITEM.matcher(s.subSequence(lineStart, lineEnd));
        if (m.matches()) {
            int prefixLen = m.group(1).length() + m.group(2).length() + m.group(3).length() + m.group(4).length();
            s.delete(lineStart + m.group(1).length(), lineStart + prefixLen);
            return;
        }
        int number = 1;
        if (lineStart > 0) {
            int prevStart = lineStart(s, lineStart - 1);
            Matcher pm = ITEM.matcher(s.subSequence(prevStart, lineStart - 1));
            if (pm.matches()) number = Integer.parseInt(pm.group(2)) + 1;
        }
        String prefix = number + ". ";
        s.insert(lineStart, prefix);
        e.setSelection(Math.min(s.length(), cur + prefix.length()));
    }

    /** pos 所在那一行的開頭（pos 本身若是換行，算它前面那一行） */
    private static int lineStart(CharSequence s, int pos) {
        int i = Math.min(pos, s.length()) - 1;
        while (i >= 0 && s.charAt(i) != '\n') i--;
        return i + 1;
    }
}
