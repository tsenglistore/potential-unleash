package app.potentialunleash;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.graphics.Outline;
import android.net.Uri;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.ImageView;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;

/** 個人資料：暱稱（跟著雲端備份）、頭像（存在這支手機上）。 */
final class Profile {

    private static final String DOC = "profile";

    private Profile() {}

    static String name(Context c) {
        return NoteStore.doc(c, DOC).optString("name", "");
    }

    static void setName(Context c, String name) {
        JSONObject o = NoteStore.doc(c, DOC);
        try {
            o.put("name", name);
        } catch (JSONException ignored) {
        }
        NoteStore.saveDoc(c, DOC, o);
    }

    /** 舊版存在 files/avatar.jpg、只在這支手機；新版放在圖片資料夾，檔名記在個人資料裡，會跟著雲端備份 */
    private static File legacyFile(Context c) {
        return new File(c.getFilesDir(), "avatar.jpg");
    }

    private static String avatarName(Context c) {
        return NoteStore.doc(c, DOC).optString("avatar", "");
    }

    /** 把舊版的大頭貼搬進會備份的位置（只做一次） */
    static void migrate(Context c) {
        File old = legacyFile(c);
        if (!old.exists() || !avatarName(c).isEmpty()) return;
        String name = "avatar_" + System.currentTimeMillis() + ".jpg";
        if (old.renameTo(ImageUtil.file(c, name))) setAvatarName(c, name);
    }

    private static void setAvatarName(Context c, String name) {
        JSONObject o = NoteStore.doc(c, DOC);
        try {
            o.put("avatar", name);
        } catch (JSONException ignored) {
        }
        NoteStore.saveDoc(c, DOC, o);
    }

    static Bitmap avatar(Context c) {
        String name = avatarName(c);
        File f = name.isEmpty() ? legacyFile(c) : ImageUtil.file(c, name);
        return f.exists() ? BitmapFactory.decodeFile(f.getPath()) : null;
    }

    /** 從相簿選的圖片：裁成正方形、最大 1080px 存起來（點開預覽時才清楚），並跟著雲端備份 */
    static boolean saveAvatar(Context c, Uri uri) {
        try {
            Bitmap b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(), uri),
                    (dec, info, src) -> {
                        int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                        float k = Math.min(1f, 1440f / Math.min(w, h));
                        dec.setTargetSize(Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)));
                        dec.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    });
            int s = Math.min(b.getWidth(), b.getHeight());
            Bitmap sq = Bitmap.createBitmap(b, (b.getWidth() - s) / 2, (b.getHeight() - s) / 2, s, s);
            Bitmap out = s > 1080 ? Bitmap.createScaledBitmap(sq, 1080, 1080, true) : sq;
            String name = "avatar_" + System.currentTimeMillis() + ".jpg";
            try (FileOutputStream fo = new FileOutputStream(ImageUtil.file(c, name))) {
                out.compress(Bitmap.CompressFormat.JPEG, 90, fo);
            }
            String old = avatarName(c);
            setAvatarName(c, name);
            if (!old.isEmpty()) ImageUtil.file(c, old).delete();
            legacyFile(c).delete();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** 把 ImageView 變成圓形頭像（沒有頭像時顯示人像圖示） */
    static void applyAvatar(ImageView v, int fallbackTint) {
        Bitmap b = avatar(v.getContext());
        v.setClipToOutline(true);
        v.invalidateOutline();
        v.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                int w = view.getWidth() - view.getPaddingLeft() - view.getPaddingRight();
                int h = view.getHeight() - view.getPaddingTop() - view.getPaddingBottom();
                int s = Math.min(w, h);
                int l = view.getPaddingLeft() + (w - s) / 2, t = view.getPaddingTop() + (h - s) / 2;
                outline.setOval(l, t, l + s, t + s);
            }
        });
        if (b != null) {
            v.setImageTintList(null);
            v.setScaleType(ImageView.ScaleType.CENTER_CROP);
            v.setImageBitmap(b);
        } else {
            v.setScaleType(ImageView.ScaleType.FIT_CENTER);
            v.setImageResource(R.drawable.ic_person);
            v.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.color(v.getContext(), fallbackTint)));
        }
    }
}
