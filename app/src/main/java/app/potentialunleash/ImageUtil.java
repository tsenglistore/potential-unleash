package app.potentialunleash;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.util.Size;
import android.widget.ImageView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 圖片：匯入時縮小成最長邊 1600px 的 JPG（省空間、備份快），顯示時在背景載入。 */
final class ImageUtil {

    private static final int MAX_SIDE = 1600;
    private static final ExecutorService worker = Executors.newFixedThreadPool(2);
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) { return value.getByteCount(); }
    };

    private ImageUtil() {}

    static File dir(Context ctx) {
        File d = new File(ctx.getFilesDir(), "images");
        if (!d.exists()) //noinspection ResultOfMethodCallIgnored
            d.mkdirs();
        return d;
    }

    static File file(Context ctx, String name) { return new File(dir(ctx), name); }

    /** 把相簿／分享進來的圖片複製一份到 App 裡，回傳檔名；失敗回傳 null（請在背景執行緒呼叫） */
    /** 最近一次匯入失敗的原因（顯示給使用者查問題用） */
    static volatile String lastError = "";

    /**
     * 三星等手機複製的位置常寫成 content://0@media/…（0 是手機的使用者編號），
     * 直接開會找不到檔案；把「0@」拿掉才是一般 App 能開的位置。
     */
    static Uri fixUri(Uri uri) {
        String auth = uri.getEncodedAuthority();
        if (auth != null) {
            int at = auth.indexOf('@');
            if (at > 0 && auth.substring(0, at).matches("\\d+")) {
                return uri.buildUpon().encodedAuthority(auth.substring(at + 1)).build();
            }
        }
        return uri;
    }

    static Uri fixUriString(String src) { return fixUri(Uri.parse(src)); }

    static String importImage(Context ctx, Uri uri) {
        uri = fixUri(uri);
        try {
            return saveDecoded(ctx, ImageDecoder.createSource(ctx.getContentResolver(), uri));
        } catch (Exception e) {
            // 有些剪貼簿的檔案不能直接解碼：改成先讀出資料再解碼
            try (java.io.InputStream in = ctx.getContentResolver().openInputStream(uri)) {
                if (in != null) {
                    String name = importBytes(ctx, NoteStore.readAll(in));
                    if (name != null) return name;
                }
            } catch (Exception e2) {
                lastError = e2.getClass().getSimpleName() + (e2.getMessage() == null ? "" : "：" + e2.getMessage());
                return null;
            }
            lastError = e.getClass().getSimpleName() + (e.getMessage() == null ? "" : "：" + e.getMessage());
            return null;
        }
    }

    /** 把圖片資料（例如從網頁貼上、下載來的）存進 App，回傳檔名；失敗回傳 null（背景執行緒） */
    static String importBytes(Context ctx, byte[] data) {
        try {
            ImageDecoder.Source src = ImageDecoder.createSource(java.nio.ByteBuffer.wrap(data));
            return saveDecoded(ctx, src);
        } catch (Exception e) {
            lastError = "圖片格式無法解碼（" + data.length + " bytes）";
            return null;
        }
    }

    private static String saveDecoded(Context ctx, ImageDecoder.Source src) throws java.io.IOException {
        Bitmap bmp = ImageDecoder.decodeBitmap(src, (decoder, info, s) -> {
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            Size size = info.getSize();
            int w = size.getWidth(), h = size.getHeight();
            int longest = Math.max(w, h);
            if (longest > MAX_SIDE) {
                float k = MAX_SIDE / (float) longest;
                decoder.setTargetSize(Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)));
            }
        });
        String name = UUID.randomUUID().toString() + ".jpg";
        try (OutputStream out = new FileOutputStream(file(ctx, name))) {
            // 透明背景（PNG 截圖）轉 JPG 會變黑，先鋪白底
            Bitmap flat = Bitmap.createBitmap(bmp.getWidth(), bmp.getHeight(), Bitmap.Config.ARGB_8888);
            android.graphics.Canvas c = new android.graphics.Canvas(flat);
            c.drawColor(0xFFFFFFFF);
            c.drawBitmap(bmp, 0, 0, null);
            flat.compress(Bitmap.CompressFormat.JPEG, 85, out);
            flat.recycle();
        }
        bmp.recycle();
        return name;
    }

    /** 同步讀出一張縮到寬度 maxWidth 以內的圖（筆記內文裡的圖用） */
    static Bitmap decodeForWidth(Context ctx, String name, int maxWidth) {
        String key = name + "@w" + maxWidth;
        Bitmap hit = cache.get(key);
        if (hit != null) return hit;
        Bitmap b = decode(file(ctx, name), maxWidth);
        if (b != null) cache.put(key, b);
        return b;
    }

    static void deleteImage(Context ctx, String name) {
        cache.remove(name + "@small");
        cache.remove(name + "@large");
        for (String k : cache.snapshot().keySet()) if (k.startsWith(name + "@w")) cache.remove(k);
        //noinspection ResultOfMethodCallIgnored
        file(ctx, name).delete();
    }

    /** 在背景載入圖片到 ImageView；maxPx 是顯示需要的大約尺寸 */
    static void load(ImageView view, String name, int maxPx) {
        String key = name + (maxPx <= 600 ? "@small" : "@large");
        view.setTag(R.id.tag_image, key);
        Bitmap hit = cache.get(key);
        if (hit != null) {
            view.setImageBitmap(hit);
            return;
        }
        view.setImageDrawable(null);
        Context ctx = view.getContext().getApplicationContext();
        int target = maxPx <= 600 ? 600 : 2048;
        worker.execute(() -> {
            Bitmap b = decode(file(ctx, name), target);
            if (b == null) return;
            cache.put(key, b);
            main.post(() -> {
                if (key.equals(view.getTag(R.id.tag_image))) view.setImageBitmap(b);
            });
        });
    }

    /** 在背景載入大圖，載好後在主執行緒回呼（全螢幕檢視用） */
    static void loadLarge(Context context, String name, java.util.function.Consumer<Bitmap> done) {
        String key = name + "@large";
        Bitmap hit = cache.get(key);
        if (hit != null) {
            done.accept(hit);
            return;
        }
        Context ctx = context.getApplicationContext();
        worker.execute(() -> {
            Bitmap b = decode(file(ctx, name), 2048);
            if (b == null) return;
            cache.put(key, b);
            main.post(() -> done.accept(b));
        });
    }

    private static Bitmap decode(File f, int target) {
        if (!f.exists()) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        int sample = 1;
        while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= target) sample *= 2;
        BitmapFactory.Options o2 = new BitmapFactory.Options();
        o2.inSampleSize = sample;
        return BitmapFactory.decodeFile(f.getAbsolutePath(), o2);
    }
}
