package app.potentialunleash;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.UUID;

/** 復原流程的一個步驟：要做的事＋可留空的小提醒。 */
final class RecoveryStep {

    String id;
    String text = "";
    String note = "";

    static RecoveryStep create(String text, String note) {
        RecoveryStep s = new RecoveryStep();
        s.id = UUID.randomUUID().toString();
        s.text = text;
        s.note = note;
        return s;
    }

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("text", text);
        o.put("note", note);
        return o;
    }

    static RecoveryStep fromJson(JSONObject o) {
        RecoveryStep s = new RecoveryStep();
        s.id = o.optString("id", UUID.randomUUID().toString());
        s.text = o.optString("text", "");
        s.note = o.optString("note", "");
        return s;
    }
}
