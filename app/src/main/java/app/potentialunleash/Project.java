package app.potentialunleash;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.UUID;

/** 一個專案：名稱、目標；可以封存。靈感、筆記、待辦用 id 指到它。 */
final class Project {

    String id;
    String name = "";
    String goal = "";
    boolean archived;
    long created;
    long updated;

    static Project create(String name) {
        Project p = new Project();
        p.id = UUID.randomUUID().toString();
        p.name = name;
        p.created = System.currentTimeMillis();
        p.updated = p.created;
        return p;
    }

    Project copy() {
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
        o.put("goal", goal);
        o.put("archived", archived);
        o.put("created", created);
        o.put("updated", updated);
        return o;
    }

    static Project fromJson(JSONObject o) {
        Project p = new Project();
        p.id = o.optString("id", UUID.randomUUID().toString());
        p.name = o.optString("name", "");
        p.goal = o.optString("goal", "");
        p.archived = o.optBoolean("archived", false);
        p.created = o.optLong("created", System.currentTimeMillis());
        p.updated = o.optLong("updated", p.created);
        return p;
    }
}
