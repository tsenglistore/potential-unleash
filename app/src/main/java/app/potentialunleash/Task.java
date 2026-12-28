package app.potentialunleash;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.UUID;

/** 四象限裡的一個任務。 */
final class Task {

    /** 0 重要且緊急、1 重要不緊急、2 緊急不重要、3 不重要不緊急 */
    int quadrant;
    String id;
    String text = "";
    boolean done;
    long due;          // 截止日（當天 00:00 的時間），0 = 沒設
    boolean autoMoved; // 已經處理過「到期前自動移到重要且緊急」（之後手動搬回就不再自動移）
    long created;
    long updated;

    static Task create(int quadrant, String text) {
        Task t = new Task();
        t.id = UUID.randomUUID().toString();
        t.quadrant = quadrant;
        t.text = text;
        t.created = System.currentTimeMillis();
        t.updated = t.created;
        return t;
    }

    Task copy() {
        try {
            return fromJson(toJson());
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("quadrant", quadrant);
        o.put("text", text);
        o.put("done", done);
        o.put("due", due);
        o.put("autoMoved", autoMoved);
        o.put("created", created);
        o.put("updated", updated);
        return o;
    }

    static Task fromJson(JSONObject o) {
        Task t = new Task();
        t.id = o.optString("id", UUID.randomUUID().toString());
        t.quadrant = Math.max(0, Math.min(3, o.optInt("quadrant", 0)));
        t.text = o.optString("text", "");
        t.done = o.optBoolean("done", false);
        t.due = o.optLong("due", 0);
        t.autoMoved = o.optBoolean("autoMoved", false);
        t.created = o.optLong("created", System.currentTimeMillis());
        t.updated = o.optLong("updated", t.created);
        return t;
    }
}
