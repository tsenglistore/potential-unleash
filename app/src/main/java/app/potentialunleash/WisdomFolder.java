package app.potentialunleash;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.UUID;

/** 心法資料夾，例如「比賽心法」「壓力大時」。 */
final class WisdomFolder {

    String id;
    String name = "";
    long created;
    long updated;

    static WisdomFolder create(String name) {
        WisdomFolder f = new WisdomFolder();
        f.id = UUID.randomUUID().toString();
        f.name = name;
        f.created = System.currentTimeMillis();
        f.updated = f.created;
        return f;
    }

    WisdomFolder copy() {
        try {
            return fromJson(toJson());
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("name", name);
        o.put("created", created);
        o.put("updated", updated);
        return o;
    }

    static WisdomFolder fromJson(JSONObject o) {
        WisdomFolder f = new WisdomFolder();
        f.id = o.optString("id", UUID.randomUUID().toString());
        f.name = o.optString("name", "");
        f.created = o.optLong("created", System.currentTimeMillis());
        f.updated = o.optLong("updated", f.created);
        return f;
    }
}
