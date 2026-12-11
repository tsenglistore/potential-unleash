package app.potentialunleash;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.widget.EditText;

/** 長按「貼上」時交給 PasteListener 處理，讓有格式的文字照原樣貼進來。 */
final class RichEditText extends EditText {

    interface PasteListener {
        /** 處理剪貼簿內容；回傳 true 代表已處理 */
        boolean onPaste(ClipData clip);
    }

    PasteListener pasteListener;

    RichEditText(Context c) {
        super(c);
    }

    @Override
    public boolean onTextContextMenuItem(int id) {
        if (id == android.R.id.paste && pasteListener != null) {
            ClipboardManager cm = getContext().getSystemService(ClipboardManager.class);
            ClipData clip = cm == null ? null : cm.getPrimaryClip();
            if (clip != null && pasteListener.onPaste(clip)) return true;
        }
        return super.onTextContextMenuItem(id);
    }
}
