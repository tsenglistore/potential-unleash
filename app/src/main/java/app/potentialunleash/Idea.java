package app.potentialunleash;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.UUID;

/** 一則靈感：只有一段文字，可以加入「我的最愛」。 */
final class Idea {

    String id;
    String text = "";
    boolean favorite;
    String project = "";   // 歸入哪個專案（空白 = 還在靈感頁）
    long created;
    long updated;

    static Idea create() {
        Idea i = new Idea();
        i.id = UUID.randomUUID().toString();
        i.created = System.currentTimeMillis();
        i.updated = i.created;
        return i;
    }

    Idea copy() {
        Idea i = new Idea();
        i.id = id;
        i.text = text;
        i.favorite = favorite;
        i.project = project;
        i.created = created;
        i.updated = updated;
        return i;
    }

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("text", text);
        o.put("favorite", favorite);
        o.put("project", project);
        o.put("created", created);
        o.put("updated", updated);
        return o;
    }

    static Idea fromJson(JSONObject o) {
        Idea i = new Idea();
        i.id = o.optString("id", UUID.randomUUID().toString());
        i.text = o.optString("text", "");
        i.favorite = o.optBoolean("favorite", false);
        i.project = o.optString("project", "");
        i.created = o.optLong("created", System.currentTimeMillis());
        i.updated = o.optLong("updated", i.created);
        return i;
    }
}
