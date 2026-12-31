package app.potentialunleash;

import android.accounts.Account;
import android.accounts.AccountManager;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import com.google.android.gms.auth.api.identity.AuthorizationRequest;
import com.google.android.gms.auth.api.identity.AuthorizationResult;
import com.google.android.gms.auth.api.identity.Identity;
import com.google.android.gms.common.api.Scope;
import com.google.android.gms.tasks.Tasks;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * 把筆記與圖片備份到 Google 雲端硬碟的「App 專用隱藏資料夾」(appDataFolder)。
 * 你在雲端硬碟介面看不到它，其他 App 也讀不到。
 *
 * 每次同步都是「雙向合併」：雲端有、手機沒有的筆記會下載回來；
 * 同一則筆記以最後修改時間較新的為準；刪除也會同步。所以重裝 App 後登入同一個帳號，資料就回來了。
 */
final class CloudBackup {

    static final int REQ_AUTH = 4201;
    static final int REQ_PICK = 4202;
    private static final String SCOPE_APPDATA = "https://www.googleapis.com/auth/drive.appdata";
    private static final String SCOPE_EMAIL = "https://www.googleapis.com/auth/userinfo.email";
    private static final String STATE_NAME = "notes.json";
    private static final String IMG_PREFIX = "img_";

    private static final ExecutorService worker = Executors.newSingleThreadExecutor();
    private static final Handler main = new Handler(Looper.getMainLooper());
    /** 狀態改變時（同步中、完成、失敗）通知設定畫面更新 */
    static volatile Runnable onChanged;
    private static volatile boolean syncing;
    private static Runnable pendingSync;

    private CloudBackup() {}

    // ------------------------------------------------------------------ 狀態

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences("cloud", Context.MODE_PRIVATE);
    }

    static boolean isEnabled(Context ctx) { return prefs(ctx).getBoolean("enabled", false); }
    static String email(Context ctx) { return prefs(ctx).getString("email", ""); }
    static long lastSync(Context ctx) { return prefs(ctx).getLong("lastSync", 0); }
    static String lastError(Context ctx) { return prefs(ctx).getString("error", ""); }
    static boolean isSyncing() { return syncing; }

    private static void setError(Context ctx, String msg) {
        prefs(ctx).edit().putString("error", msg).apply();
    }

    private static void notifyChanged() {
        Runnable r = onChanged;
        if (r != null) main.post(r);
    }

    private static AuthorizationRequest request(String email) {
        AuthorizationRequest.Builder b = AuthorizationRequest.builder()
                .setRequestedScopes(Arrays.asList(new Scope(SCOPE_APPDATA), new Scope(SCOPE_EMAIL)));
        if (email != null && !email.isEmpty()) b.setAccount(new Account(email, "com.google"));
        return b.build();
    }

    // ------------------------------------------------------------------ 開啟備份

    /** 先跳出 Android 的 Google 帳號選擇畫面 */
    static void startEnable(Activity a) {
        String cur = email(a);
        Intent i = AccountManager.newChooseAccountIntent(
                cur.isEmpty() ? null : new Account(cur, "com.google"), null,
                new String[]{"com.google"}, "選擇要用來備份筆記的 Google 帳號", null, null, null);
        try {
            a.startActivityForResult(i, REQ_PICK);
        } catch (Exception e) {
            failEnable(a, e);
        }
    }

    private static void authorizeFor(Activity a, String email) {
        prefs(a).edit().putString("pending", email).apply();
        Identity.getAuthorizationClient(a).authorize(request(email))
                .addOnSuccessListener(result -> {
                    if (result.hasResolution() && result.getPendingIntent() != null) {
                        try {
                            a.startIntentSenderForResult(result.getPendingIntent().getIntentSender(),
                                    REQ_AUTH, null, 0, 0, 0, null);
                        } catch (Exception e) {
                            failEnable(a, e);
                        }
                    } else {
                        onAuthorized(a, result.getAccessToken(), email);
                    }
                })
                .addOnFailureListener(e -> failEnable(a, e));
    }

    /** 從 SettingsActivity.onActivityResult 轉過來；回傳 true 代表已處理 */
    static boolean handleActivityResult(Activity a, int requestCode, int resultCode, Intent data) {
        if (requestCode != REQ_AUTH && requestCode != REQ_PICK) return false;
        if (resultCode != Activity.RESULT_OK || data == null) {
            notifyChanged();
            return true;
        }
        if (requestCode == REQ_PICK) {
            String name = data.getStringExtra(AccountManager.KEY_ACCOUNT_NAME);
            if (name != null && !name.isEmpty()) authorizeFor(a, name);
            return true;
        }
        try {
            AuthorizationResult r = Identity.getAuthorizationClient(a).getAuthorizationResultFromIntent(data);
            onAuthorized(a, r.getAccessToken(), prefs(a).getString("pending", ""));
        } catch (Exception e) {
            failEnable(a, e);
        }
        return true;
    }

    private static void failEnable(Context ctx, Exception e) {
        String m = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        setError(ctx, "Google 授權失敗：" + m);
        notifyChanged();
    }

    private static void onAuthorized(Context context, String token, String pickedEmail) {
        Context ctx = context.getApplicationContext();
        if (token == null) {
            failEnable(ctx, new Exception("沒有取得授權"));
            return;
        }
        syncing = true;
        notifyChanged();
        worker.execute(() -> {
            try {
                String email = pickedEmail;
                if (email == null || email.isEmpty()) {
                    email = fetchEmail(token);
                    if (email == null) email = "";
                }
                prefs(ctx).edit().putBoolean("enabled", true).putString("email", email)
                        .putString("error", "").remove("pending").apply();
                notifyChanged();
                sync(ctx, token);
            } catch (Exception e) {
                setError(ctx, describe(e));
            } finally {
                syncing = false;
                notifyChanged();
            }
        });
    }

    /** 停止備份：筆記留在手機上，雲端資料也保留 */
    static void disable(Context ctx) {
        // 登出：不再備份，也忘掉這個帳號（下次登入要重新選帳號）
        prefs(ctx).edit().putBoolean("enabled", false).putString("error", "").remove("email").apply();
        notifyChanged();
    }

    // ------------------------------------------------------------------ 背景同步

    /** 筆記有變動時呼叫：等 5 秒再同步，連續修改只會同步一次 */
    static void requestSyncSoon(Context context) {
        Context ctx = context.getApplicationContext();
        if (!isEnabled(ctx)) return;
        main.post(() -> {
            if (pendingSync != null) main.removeCallbacks(pendingSync);
            pendingSync = () -> {
                pendingSync = null;
                requestSync(ctx);
            };
            main.postDelayed(pendingSync, 5000);
        });
    }

    static void requestSync(Context context) {
        Context ctx = context.getApplicationContext();
        if (!isEnabled(ctx)) return;
        worker.execute(() -> {
            if (!isEnabled(ctx)) return;
            syncing = true;
            notifyChanged();
            try {
                AuthorizationResult r = Tasks.await(Identity.getAuthorizationClient(ctx).authorize(request(email(ctx))),
                        30, TimeUnit.SECONDS);
                if (r.hasResolution() || r.getAccessToken() == null) {
                    setError(ctx, "Google 授權已過期，請到「雲端備份」重新選擇帳號");
                } else {
                    sync(ctx, r.getAccessToken());
                }
            } catch (Exception e) {
                setError(ctx, describe(e));
            } finally {
                syncing = false;
                notifyChanged();
            }
        });
    }

    /** 距離上次同步超過 minutes 分鐘才同步（開 App 時用） */
    static void syncIfStale(Context ctx, int minutes) {
        if (isEnabled(ctx) && !syncing && System.currentTimeMillis() - lastSync(ctx) > minutes * 60_000L) {
            requestSync(ctx);
        }
    }

    private static void sync(Context ctx, String token) throws Exception {
        Map<String, String> remote = listFiles(token);

        // 1. 合併雲端那份資料
        String sid = remote.get(STATE_NAME);
        if (sid != null) NoteStore.mergeIn(ctx, download(token, sid));

        // 2. 手機缺少的圖片：從雲端補下載
        Set<String> referenced = NoteStore.referencedImages(ctx);
        for (String img : referenced) {
            File f = ImageUtil.file(ctx, img);
            String rid = remote.get(IMG_PREFIX + img);
            if (!f.exists() && rid != null) writeFile(f, download(token, rid));
        }

        // 3. 雲端缺少的圖片：上傳
        for (String img : referenced) {
            File f = ImageUtil.file(ctx, img);
            if (f.exists() && !remote.containsKey(IMG_PREFIX + img)) {
                remote.put(IMG_PREFIX + img, create(token, IMG_PREFIX + img, "image/jpeg", readFile(f)));
            }
        }

        // 4. 上傳合併後的筆記資料
        byte[] state = NoteStore.exportState(ctx);
        if (sid == null) create(token, STATE_NAME, "application/json", state);
        else update(token, sid, STATE_NAME, "application/json", state);

        // 5. 刪掉雲端上已經沒有筆記在用的圖片
        for (Map.Entry<String, String> e : remote.entrySet()) {
            String n = e.getKey();
            if (n.startsWith(IMG_PREFIX) && !referenced.contains(n.substring(IMG_PREFIX.length()))) {
                try {
                    delete(token, e.getValue());
                } catch (Exception ignored) {
                }
            }
        }

        prefs(ctx).edit().putLong("lastSync", System.currentTimeMillis()).putString("error", "").apply();
    }

    // ------------------------------------------------------------------ Google Drive REST

    private static HttpURLConnection open(String url, String method, String token) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(60000);
        c.setRequestMethod(method);
        c.setRequestProperty("Authorization", "Bearer " + token);
        return c;
    }

    private static byte[] check(HttpURLConnection c) throws IOException {
        int code = c.getResponseCode();
        if (code >= 400) {
            InputStream err = c.getErrorStream();
            String body = err == null ? "" : new String(NoteStore.readAll(err), StandardCharsets.UTF_8);
            throw new IOException("HTTP " + code + " " + body);
        }
        InputStream in = code == 204 ? null : c.getInputStream();
        return in == null ? new byte[0] : NoteStore.readAll(in);
    }

    /** 檔名 → 檔案 ID */
    private static Map<String, String> listFiles(String token) throws Exception {
        Map<String, String> map = new HashMap<>();
        String pageToken = null;
        do {
            String url = "https://www.googleapis.com/drive/v3/files?spaces=appDataFolder&pageSize=1000"
                    + "&fields=nextPageToken,files(id,name)"
                    + (pageToken == null ? "" : "&pageToken=" + URLEncoder.encode(pageToken, "UTF-8"));
            HttpURLConnection c = open(url, "GET", token);
            try {
                JSONObject o = new JSONObject(new String(check(c), StandardCharsets.UTF_8));
                JSONArray files = o.optJSONArray("files");
                if (files != null) {
                    for (int i = 0; i < files.length(); i++) {
                        JSONObject f = files.getJSONObject(i);
                        map.put(f.getString("name"), f.getString("id"));
                    }
                }
                pageToken = o.optString("nextPageToken", "");
                if (pageToken.isEmpty()) pageToken = null;
            } finally {
                c.disconnect();
            }
        } while (pageToken != null);
        return map;
    }

    private static byte[] download(String token, String fileId) throws Exception {
        HttpURLConnection c = open("https://www.googleapis.com/drive/v3/files/" + fileId + "?alt=media", "GET", token);
        try {
            return check(c);
        } finally {
            c.disconnect();
        }
    }

    private static String create(String token, String name, String mime, byte[] data) throws Exception {
        String boundary = "potential" + System.nanoTime();
        JSONObject meta = new JSONObject();
        meta.put("name", name);
        meta.put("parents", new JSONArray().put("appDataFolder"));
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n"
                + meta + "\r\n--" + boundary + "\r\nContent-Type: " + mime + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(data);
        body.write(("\r\n--" + boundary + "--").getBytes(StandardCharsets.UTF_8));

        HttpURLConnection c = open("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id",
                "POST", token);
        try {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "multipart/related; boundary=" + boundary);
            c.setFixedLengthStreamingMode(body.size());
            try (OutputStream out = c.getOutputStream()) {
                body.writeTo(out);
            }
            return new JSONObject(new String(check(c), StandardCharsets.UTF_8)).getString("id");
        } finally {
            c.disconnect();
        }
    }

    /** 覆寫檔案內容；伺服器不接受就刪掉重建 */
    private static void update(String token, String fileId, String name, String mime, byte[] data) throws Exception {
        HttpURLConnection c = open("https://www.googleapis.com/upload/drive/v3/files/" + fileId + "?uploadType=media",
                "POST", token);
        try {
            c.setDoOutput(true);
            c.setRequestProperty("X-HTTP-Method-Override", "PATCH");
            c.setRequestProperty("Content-Type", mime);
            c.setFixedLengthStreamingMode(data.length);
            try (OutputStream out = c.getOutputStream()) {
                out.write(data);
            }
            check(c);
        } catch (IOException e) {
            delete(token, fileId);
            create(token, name, mime, data);
        } finally {
            c.disconnect();
        }
    }

    private static void delete(String token, String fileId) throws Exception {
        HttpURLConnection c = open("https://www.googleapis.com/drive/v3/files/" + fileId, "DELETE", token);
        try {
            check(c);
        } finally {
            c.disconnect();
        }
    }

    private static String fetchEmail(String token) {
        try {
            HttpURLConnection c = open("https://www.googleapis.com/oauth2/v3/userinfo", "GET", token);
            try {
                return new JSONObject(new String(check(c), StandardCharsets.UTF_8)).optString("email", null);
            } finally {
                c.disconnect();
            }
        } catch (Exception e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ 小工具

    private static byte[] readFile(File f) throws IOException {
        return NoteStore.readAll(new FileInputStream(f));
    }

    private static void writeFile(File f, byte[] data) throws IOException {
        try (OutputStream out = new FileOutputStream(f)) {
            out.write(data);
        }
    }

    private static String describe(Exception e) {
        Throwable t = e.getCause() != null && e instanceof java.util.concurrent.ExecutionException ? e.getCause() : e;
        if (t instanceof java.net.UnknownHostException) return "沒有網路，稍後會再試";
        String m = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
        if (m.contains("HTTP 401")) return "Google 授權已過期，請到「雲端備份」重新選擇帳號";
        if (m.contains("HTTP 403")) return "Google 拒絕存取（" + (m.length() > 120 ? m.substring(0, 120) + "…" : m) + "）";
        return "備份失敗：" + (m.length() > 150 ? m.substring(0, 150) + "…" : m);
    }
}
