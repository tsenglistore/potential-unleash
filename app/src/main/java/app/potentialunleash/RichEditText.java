package app.potentialunleash;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputConnectionWrapper;
import android.view.inputmethod.InputContentInfo;
import android.widget.EditText;

import java.io.InputStream;

/**
 * 可以貼上圖片與格式的輸入框。
 * 1. 長按「貼上」：由 PasteListener.onPaste 處理剪貼簿（文字、格式、圖片）。
 * 2. 鍵盤送進來的圖片（三星鍵盤、Gboard 剪貼簿裡的截圖、貼圖）：
 *    在這裡直接接收，讀出圖片資料交給 onImageData。Android 10 起都可用。
 */
final class RichEditText extends EditText {

    interface PasteListener {
        /** 處理剪貼簿內容；回傳 true 代表已處理 */
        boolean onPaste(ClipData clip);

        /** 鍵盤送進來的一張圖片（已讀成資料） */
        void onImageData(byte[] data);
    }

    /** 告訴鍵盤「這裡可以放圖片」：列出常見格式，有些鍵盤不認得 image/* 這種寫法 */
    private static final String[] IMAGE_TYPES = {
            "image/*", "image/png", "image/jpeg", "image/jpg", "image/gif", "image/webp", "image/heic", "image/bmp"
    };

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

    @Override
    public InputConnection onCreateInputConnection(EditorInfo out) {
        InputConnection ic = super.onCreateInputConnection(out);
        if (ic == null || pasteListener == null) return ic;
        out.contentMimeTypes = IMAGE_TYPES;
        return new InputConnectionWrapper(ic, false) {
            @Override
            public boolean commitContent(InputContentInfo info, int flags, Bundle opts) {
                return receiveFromKeyboard(info, flags);
            }
        };
    }

    /** 鍵盤送來的圖片：先拿讀取權限，馬上讀出資料，再交出去處理 */
    private boolean receiveFromKeyboard(InputContentInfo info, int flags) {
        boolean granted = false;
        try {
            if ((flags & InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION) != 0) {
                info.requestPermission();
                granted = true;
            }
            byte[] data;
            try (InputStream in = getContext().getContentResolver().openInputStream(info.getContentUri())) {
                if (in == null) return false;
                data = NoteStore.readAll(in);
            }
            if (data.length == 0) return false;
            pasteListener.onImageData(data);
            return true;
        } catch (Exception e) {
            android.widget.Toast.makeText(getContext(), "鍵盤送來的圖片讀不到：" + e.getClass().getSimpleName(),
                    android.widget.Toast.LENGTH_LONG).show();
            return false;
        } finally {
            if (granted) {
                try {
                    info.releasePermission();
                } catch (Exception ignored) {
                }
            }
        }
    }
}
