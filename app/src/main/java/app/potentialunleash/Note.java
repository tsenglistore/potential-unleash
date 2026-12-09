package app.potentialunleash;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** 一則筆記：可以有標題、內文、一個連結（網址或影片）和幾張圖片。 */
final class Note {

    String id;
    String title = "";
    String body = "";
    String url = "";
    final List<String> images = new ArrayList<>();   // 圖片檔名（存在 files/images/）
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

    /** 列表、地圖上顯示的名稱：沒寫標題就用內文第一行 */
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

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("title", title);
        o.put("body", body);
        o.put("url", url);
        JSONArray imgs = new JSONArray();
        for (String s : images) imgs.put(s);
        o.put("images", imgs);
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
        n.principle = o.optBoolean("principle", false);
        n.principleAt = o.optLong("principleAt", 0);
        n.created = o.optLong("created", System.currentTimeMillis());
        n.updated = o.optLong("updated", n.created);
        return n;
    }
}
