package app.potentialunleash;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * 讓相機 App 把照片存到我們的暫存檔（拍照取字用，辨識完就刪掉）。
 * 只開放一個固定檔案，而且只在拍照那一次給相機寫入權限。
 */
public class CaptureProvider extends ContentProvider {

    static final String AUTHORITY = "app.potentialunleash.capture";
    static final Uri URI = Uri.parse("content://" + AUTHORITY + "/scan.jpg");

    static File file(android.content.Context c) {
        return new File(c.getCacheDir(), "scan.jpg");
    }

    @Override
    public boolean onCreate() { return true; }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"/scan.jpg".equals(uri.getPath())) throw new FileNotFoundException(uri.toString());
        return ParcelFileDescriptor.open(file(getContext()), ParcelFileDescriptor.parseMode(mode));
    }

    @Override
    public String getType(Uri uri) { return "image/jpeg"; }

    @Override
    public Cursor query(Uri uri, String[] p, String s, String[] a, String o) { return null; }

    @Override
    public Uri insert(Uri uri, ContentValues v) { return null; }

    @Override
    public int delete(Uri uri, String s, String[] a) { return 0; }

    @Override
    public int update(Uri uri, ContentValues v, String s, String[] a) { return 0; }
}
