package app.potentialunleash;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.view.ContentInfo;
import android.widget.EditText;

/**
 * 可以貼上圖片與格式的輸入框。
 * 長按「貼上」時由 onPaste 處理（Android 10 起都可用）；
 * Android 12 起，鍵盤送進來的圖片（例如 Gboard 剪貼簿裡的截圖）也會交給 onPaste。
 */
final class RichEditText extends EditText {

    interface PasteListener {
        /** 處理剪貼簿內容；回傳 true 代表已處理 */
        boolean onPaste(ClipData clip);
    }

    PasteListener pasteListener;

    RichEditText(Context c) {
        super(c);
        if (Build.VERSION.SDK_INT >= 31) {
            setOnReceiveContentListener(new String[]{"image/*"}, (view, payload) -> {
                // 只接手「鍵盤／拖放」送來的圖片；一般貼上走 onTextContextMenuItem
                if (pasteListener == null || payload.getSource() == ContentInfo.SOURCE_CLIPBOARD) return payload;
                return pasteListener.onPaste(payload.getClip()) ? null : payload;
            });
        }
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
