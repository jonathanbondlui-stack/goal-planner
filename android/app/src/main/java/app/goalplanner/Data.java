package app.goalplanner;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Map;

/** Every saved record, shared by the web page and the widget. */
final class Data implements Goals.Store {
    private final SharedPreferences p;

    Data(Context c) { p = c.getSharedPreferences("goals", Context.MODE_PRIVATE); }

    @Override public JSONObject get(String id) {
        String v = p.getString(id, null);
        try { return v == null ? null : new JSONObject(v); } catch (JSONException e) { return null; }
    }
    @Override public Iterable<String> ids() { return new ArrayList<>(p.getAll().keySet()); }
    @Override public void put(String id, JSONObject v) { raw(id, v.toString()); }

    void raw(String id, String v) { if (v.isEmpty()) p.edit().remove(id).apply(); else p.edit().putString(id, v).apply(); }

    String all() {
        StringBuilder b = new StringBuilder("{");
        for (Map.Entry<String, ?> e : p.getAll().entrySet()) b.append(b.length() > 1 ? "," : "").append(JSONObject.quote(e.getKey())).append(':').append(e.getValue());
        return b.append('}').toString();
    }
}
