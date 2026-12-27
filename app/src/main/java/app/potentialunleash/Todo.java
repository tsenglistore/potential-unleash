package app.potentialunleash;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.UUID;

/** 專案裡的一項待辦，可以勾選完成。 */
final class Todo {

    String id;
    String project = "";
    String text = "";
    boolean done;
    long created;
    long updated;
    long order;        // 手動排序（0 = 還沒排過）

    static Todo create(String project, String text) {
        Todo t = new Todo();
        t.id = UUID.randomUUID().toString();
        t.project = project;
        t.text = text;
        t.created = System.currentTimeMillis();
        t.updated = t.created;
        return t;
    }

    Todo copy() {
        try {
            return fromJson(toJson());
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("project", project);
        o.put("text", text);
        o.put("done", done);
        o.put("created", created);
        o.put("updated", updated);
        o.put("order", order);
        return o;
    }

    static Todo fromJson(JSONObject o) {
        Todo t = new Todo();
        t.id = o.optString("id", UUID.randomUUID().toString());
        t.project = o.optString("project", "");
        t.text = o.optString("text", "");
        t.done = o.optBoolean("done", false);
        t.created = o.optLong("created", System.currentTimeMillis());
        t.updated = o.optLong("updated", t.created);
        t.order = o.optLong("order", 0);
        return t;
    }
}
