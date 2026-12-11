package app.potentialunleash;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 一則筆記：可以有標題、內文、一個連結（網址或影片）和幾張圖片。 */
final class Note {

    String id;
    String title = "";
    String body = "";
    String url = "";
    final List<String> images = new ArrayList<>();   // 圖片檔名（存在 files/images/）
    final List<String> tags = new ArrayList<>();     // 標籤（不含 #），顯示在內文下方
    boolean principle;                               // 是否升級成「核心原則」
    long principleAt;                                // 升級成原則的時間（決定首頁排序）
    long created;
    long updated;

    static Note create() {
        Note n = new Note();
        n.id = UUID.randomUUID().toString();
        n.created = System.currentTimeMillis();
        n.updated = n.created;
        return n;
    }

    Note copy() {
        try {
            return fromJson(toJson());
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 列表上顯示的名稱：沒寫標題就用內文第一行 */
    String displayTitle() {
        if (!title.trim().isEmpty()) return title.trim();
        for (String line : body.split("\n")) {
            String t = line.trim();
            if (!t.isEmpty()) return t.length() > 40 ? t.substring(0, 40) + "…" : t;
        }
        if (!url.trim().isEmpty()) return url.trim();
        if (!images.isEmpty()) return "（圖片）";
        return "（未命名）";
    }

    boolean hasUrl() { return !url.trim().isEmpty(); }

    /** 連結是不是影片網站 */
    boolean isVideo() {
        String u = url.toLowerCase(Locale.ROOT);
        return u.contains("youtube.com") || u.contains("youtu.be") || u.contains("tiktok.com")
                || u.contains("vimeo.com") || u.contains("bilibili.com") || u.contains("b23.tv")
                || u.contains("/reel") || u.contains("/video") || u.contains("twitch.tv");
    }

    boolean isEmpty() {
        return title.trim().isEmpty() && body.trim().isEmpty() && url.trim().isEmpty() && images.isEmpty();
    }

    // ------------------------------------------------------------------ 標籤

    private static final Pattern TAG = Pattern.compile("()#([\\p{L}\\p{N}_\\-]+)");
    private static final Pattern URL = Pattern.compile("https?://\\S+");

    /** 整理標籤文字：去掉 #、空白換成底線；不合法就回傳空字串 */
    static String cleanTag(String raw) {
        String t = raw.trim();
        while (t.startsWith("#")) t = t.substring(1);
        t = t.trim().replaceAll("\\s+", "_");
        return t.matches("[\\p{L}\\p{N}_\\-]+") ? t : "";
    }

    void addTag(String raw) {
        String t = cleanTag(raw);
        if (!t.isEmpty() && !tags.contains(t)) tags.add(t);
    }

    /** 把文字裡的 #標籤 拿出來加進標籤區，回傳拿掉標籤後的文字（網址裡的 # 不動） */
    String moveTagsOut(String text) {
        if (text == null || text.indexOf('#') < 0) return text == null ? "" : text;
        StringBuilder out = new StringBuilder();
        Matcher u = URL.matcher(text);
        int last = 0;
        while (u.find()) {
            out.append(stripTags(text.substring(last, u.start())));
            out.append(u.group());
            last = u.end();
        }
        out.append(stripTags(text.substring(last)));
        // 收拾標籤拿掉後留下的空白
        String r = out.toString().replaceAll("[ \\t\\u3000]+\\n", "\n").replaceAll("[ \\t]{2,}", " ")
                .replaceAll("\\n{3,}", "\n\n");
        return r.trim();
    }

    private String stripTags(String part) {
        Matcher m = TAG.matcher(part);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            addTag(m.group(2));
            m.appendReplacement(sb, Matcher.quoteReplacement(m.group(1)));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("title", title);
        o.put("body", body);
        o.put("url", url);
        JSONArray imgs = new JSONArray();
        for (String s : images) imgs.put(s);
        o.put("images", imgs);
        JSONArray tg = new JSONArray();
        for (String t : tags) tg.put(t);
        o.put("tags", tg);
        o.put("principle", principle);
        o.put("principleAt", principleAt);
        o.put("created", created);
        o.put("updated", updated);
        return o;
    }

    static Note fromJson(JSONObject o) {
        Note n = new Note();
        n.id = o.optString("id", UUID.randomUUID().toString());
        n.title = o.optString("title", "");
        n.body = o.optString("body", "");
        n.url = o.optString("url", "");
        JSONArray imgs = o.optJSONArray("images");
        if (imgs != null) {
            for (int i = 0; i < imgs.length(); i++) {
                String s = imgs.optString(i, "");
                if (!s.isEmpty()) n.images.add(s);
            }
        }
        JSONArray tg = o.optJSONArray("tags");
        if (tg != null) {
            for (int i = 0; i < tg.length(); i++) n.addTag(tg.optString(i, ""));
        }
        // 舊版筆記的 #標籤 寫在內文裡：搬到標籤區
        n.body = n.moveTagsOut(n.body);
        n.principle = o.optBoolean("principle", false);
        n.principleAt = o.optLong("principleAt", 0);
        n.created = o.optLong("created", System.currentTimeMillis());
        n.updated = o.optLong("updated", n.created);
        return n;
    }
}
