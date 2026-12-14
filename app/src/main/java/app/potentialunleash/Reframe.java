package app.potentialunleash;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 一筆轉念：一個負面想法 ➜ 多個正面想法。 */
final class Reframe {

    String id;
    String negative = "";
    final List<String> positives = new ArrayList<>();
    boolean hidden;        // 這筆的負面想法顯示成 ***
    boolean favorite;
    long created;
    long updated;

    static Reframe create() {
        Reframe r = new Reframe();
        r.id = UUID.randomUUID().toString();
        r.created = System.currentTimeMillis();
        r.updated = r.created;
        return r;
    }

    Reframe copy() {
        try {
            return fromJson(toJson());
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("negative", negative);
        JSONArray p = new JSONArray();
        for (String s : positives) p.put(s);
        o.put("positives", p);
        o.put("hidden", hidden);
        o.put("favorite", favorite);
        o.put("created", created);
        o.put("updated", updated);
        return o;
    }

    static Reframe fromJson(JSONObject o) {
        Reframe r = new Reframe();
        r.id = o.optString("id", UUID.randomUUID().toString());
        r.negative = o.optString("negative", "");
        JSONArray p = o.optJSONArray("positives");
        if (p != null) {
            for (int i = 0; i < p.length(); i++) {
                String s = p.optString(i, "").trim();
                if (!s.isEmpty()) r.positives.add(s);
            }
        }
        r.hidden = o.optBoolean("hidden", false);
        r.favorite = o.optBoolean("favorite", false);
        r.created = o.optLong("created", System.currentTimeMillis());
        r.updated = o.optLong("updated", r.created);
        return r;
    }
}
