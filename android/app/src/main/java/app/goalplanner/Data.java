package app.goalplanner;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Every saved record, shared by the web page and the widget. */
final class Data implements Goals.Store {
    private final SharedPreferences p;

    Data(Context c) { p = c.getSharedPreferences("goals", Context.MODE_PRIVATE); }

    @Override public JSONObject get(String id) {
        String v = p.getString(id, null);
        try { return v == null ? null : new JSONObject(v); } catch (JSONException e) { return null; }
    }
    /** Everything but the photos, which are large and only the vision board needs. */
    @Override public Iterable<String> ids() {
        ArrayList<String> out = new ArrayList<>();
        for (String id : p.getAll().keySet()) if (!id.startsWith("vis_")) out.add(id);
        return out;
    }

    /** The vision board in order, at most six, as index.html shows it. */
    List<JSONObject> photos() {
        List<JSONObject> out = new ArrayList<>();
        for (String id : p.getAll().keySet()) if (id.startsWith("vis_")) { JSONObject v = get(id); if (v != null) out.add(v); }
        out.sort(Comparator.comparingDouble(v -> v.optDouble("ord", 0)));
        return out.subList(0, Math.min(6, out.size()));
    }
    @Override public void put(String id, JSONObject v) { raw(id, v.toString()); }

    void raw(String id, String v) { if (v.isEmpty()) p.edit().remove(id).apply(); else p.edit().putString(id, v).apply(); }

    String all() {
        StringBuilder b = new StringBuilder("{");
        for (Map.Entry<String, ?> e : p.getAll().entrySet()) b.append(b.length() > 1 ? "," : "").append(JSONObject.quote(e.getKey())).append(':').append(e.getValue());
        return b.append('}').toString();
    }
}
