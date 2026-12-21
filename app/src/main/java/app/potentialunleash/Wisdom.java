package app.potentialunleash;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.UUID;

/** 一則心法：原文保留的一句話，放在某個心法資料夾裡。 */
final class Wisdom {

    String id;
    String folder = "";
    String text = "";
    long created;      // 從靈感整理過來時，沿用當初記下的時間
    long updated;
    long order;        // 手動排序（0 = 還沒排過）

    static Wisdom create(String folder, String text) {
        Wisdom w = new Wisdom();
        w.id = UUID.randomUUID().toString();
        w.folder = folder;
        w.text = text;
        w.created = System.currentTimeMillis();
        w.updated = w.created;
        return w;
    }

    Wisdom copy() {
        try {
            return fromJson(toJson());
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("folder", folder);
        o.put("text", text);
        o.put("created", created);
        o.put("updated", updated);
        o.put("order", order);
        return o;
    }

    static Wisdom fromJson(JSONObject o) {
        Wisdom w = new Wisdom();
        w.id = o.optString("id", UUID.randomUUID().toString());
        w.folder = o.optString("folder", "");
        w.text = o.optString("text", "");
        w.created = o.optLong("created", System.currentTimeMillis());
        w.updated = o.optLong("updated", w.created);
        w.order = o.optLong("order", 0);
        return w;
    }
}
