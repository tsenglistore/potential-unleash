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

/** 一則筆記：標題、圖文穿插的內文、標籤。 */
final class Note {

    String id;
    String title = "";
    String body = "";            // 純文字版（搜尋、列表預覽用）
    String bodyHtml = "";        // 有格式、含內嵌圖片的內文（見 RichText）
    final List<String> images = new ArrayList<>();   // 內文裡用到的圖片檔名（存在 files/images/）
    final List<String> tags = new ArrayList<>();     // 標籤（不含 #），顯示在內文下方
    boolean principle;                               // 是否升級成「核心原則」
    long principleAt;                                // 升級成原則的時間（決定首頁排序）
    String project = "";                            // 屬於哪個專案（空白 = 沒有）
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
        if (!images.isEmpty()) return "（圖片）";
        return "（未命名）";
    }

    boolean isEmpty() {
        return title.trim().isEmpty() && body.trim().isEmpty() && images.isEmpty();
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

    /** 同上，但直接改有格式的內文（保留圖片與格式） */
    void moveTagsOutRich(android.text.SpannableStringBuilder b) {
        String text = b.toString();
        List<int[]> urls = new ArrayList<>();
        Matcher u = URL.matcher(text);
        while (u.find()) urls.add(new int[]{u.start(), u.end()});
        List<int[]> cuts = new ArrayList<>();
        Matcher m = TAG.matcher(text);
        outer:
        while (m.find()) {
            int st = m.start(2) - 1, en = m.end();
            for (int[] r : urls) if (st >= r[0] && st < r[1]) continue outer;
            addTag(m.group(2));
            if (st > 0 && text.charAt(st - 1) == ' ') st--;
            cuts.add(new int[]{st, en});
        }
        for (int i = cuts.size() - 1; i >= 0; i--) b.delete(cuts.get(i)[0], cuts.get(i)[1]);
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
        o.put("bodyHtml", bodyHtml);
        JSONArray imgs = new JSONArray();
        for (String s : images) imgs.put(s);
        o.put("images", imgs);
        JSONArray tg = new JSONArray();
        for (String t : tags) tg.put(t);
        o.put("tags", tg);
        o.put("principle", principle);
        o.put("principleAt", principleAt);
        o.put("project", project);
        o.put("created", created);
        o.put("updated", updated);
        return o;
    }

    static Note fromJson(JSONObject o) {
        Note n = new Note();
        n.id = o.optString("id", UUID.randomUUID().toString());
        n.title = o.optString("title", "");
        n.body = o.optString("body", "");
        // 舊版的「連結」欄位已取消，讀到也不保留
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
        n.title = n.moveTagsOut(n.title);
        n.bodyHtml = o.optString("bodyHtml", "");
        // 舊版筆記：純文字＋另一排圖片 → 轉成圖文穿插（圖片放在內文最上面）
        if (n.bodyHtml.isEmpty() && (!n.body.isEmpty() || !n.images.isEmpty())) {
            n.bodyHtml = RichText.legacyHtml(n.body, n.images);
        }
        n.principle = o.optBoolean("principle", false);
        n.principleAt = o.optLong("principleAt", 0);
        n.project = o.optString("project", "");
        n.created = o.optLong("created", System.currentTimeMillis());
        n.updated = o.optLong("updated", n.created);
        return n;
    }
}
