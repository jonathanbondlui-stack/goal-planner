package app.goalplanner;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.NumberFormat;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The same rules index.html uses for today's check-in. Change one, change the other. */
final class Goals {
    interface Store { JSONObject get(String id); Iterable<String> ids(); void put(String id, JSONObject v); }

    static final class Row { String goal, part, name, sub, kind; int color, value, done, times; } // done of times: this week's blocks, or for savings a share of 100

    static String logId(String g, LocalDate d) { return "glog_" + g + "_" + d.getYear(); }

    static int logged(Store s, String g, String p, LocalDate d) {
        JSONObject l = s.get(logId(g, d)), days = l == null ? null : l.optJSONObject("d"), day = days == null ? null : days.optJSONObject(d.toString());
        return day == null ? 0 : day.optInt(p);
    }

    static List<JSONObject> parts(JSONObject g) {
        List<JSONObject> out = new ArrayList<>();
        JSONArray a = g.optJSONArray("parts");
        if (g.optString("type").equals("effort") && a != null) for (int i = 0; i < a.length(); i++) out.add(a.optJSONObject(i));
        if (out.isEmpty()) try {
            out.add(new JSONObject().put("id", "_").put("name", "").put("times", g.optInt("times")).put("per", g.optString("per")));
        } catch (JSONException e) { throw new IllegalStateException(e); }
        return out;
    }

    static LocalDate weekOf(Store s, LocalDate d) {
        JSONObject c = s.get("settings");
        DayOfWeek start = c != null && c.optInt("ws", 1) == 0 ? DayOfWeek.SUNDAY : DayOfWeek.MONDAY;
        return d.minusDays((d.getDayOfWeek().getValue() - start.getValue() + 7) % 7);
    }

    static LocalDate[] span(Store s, String per, LocalDate d) {
        if (per.equals("month")) return new LocalDate[]{d.withDayOfMonth(1), d.withDayOfMonth(d.lengthOfMonth())};
        LocalDate w = weekOf(s, d);
        if (!per.equals("fortnight")) return new LocalDate[]{w, w.plusDays(6)};
        long weeks = ChronoUnit.DAYS.between(weekOf(s, LocalDate.of(2024, 1, 1)), w) / 7;
        LocalDate a = weeks % 2 != 0 ? w.minusDays(7) : w;
        return new LocalDate[]{a, a.plusDays(13)};
    }

    /** The stretch of the year a now-and-then goal is counted over. */
    static LocalDate[] period(Store s, String per, LocalDate d) {
        LocalDate first = LocalDate.of(d.getYear(), 1, 1), end = LocalDate.of(d.getYear(), 12, 31), a, b;
        switch (per) {
            case "week": a = weekOf(s, d); b = a.plusDays(6); if (a.isBefore(first)) a = first; break;
            case "month": a = d.withDayOfMonth(1); b = d.withDayOfMonth(d.lengthOfMonth()); break;
            case "quarter": a = LocalDate.of(d.getYear(), (d.getMonthValue() - 1) / 3 * 3 + 1, 1); b = a.plusMonths(3).minusDays(1); break;
            case "fortnight":
                int block = Math.min(25, (d.getDayOfYear() - 1) / 14); // the last one takes the leftover days
                a = first.plusDays(block * 14L); b = block == 25 ? end : a.plusDays(13);
                break;
            default: a = first; b = end;
        }
        return new LocalDate[]{a, b.isAfter(end) ? end : b};
    }

    static int count(Store s, String g, String p, LocalDate[] r) {
        int n = 0;
        for (LocalDate x = r[0]; !x.isAfter(r[1]); x = x.plusDays(1)) if (logged(s, g, p, x) > 0) n++;
        return n;
    }

    static String money(JSONObject g, double n) {
        NumberFormat f = NumberFormat.getNumberInstance(Locale.ENGLISH);
        f.setMaximumFractionDigits(2);
        String u = g.optString("unit"), t = f.format(n);
        return u.equals("$") ? "$" + t : u.equals("%") ? t + "%" : t + " " + u;
    }

    static List<Row> rows(Store s, LocalDate today) {
        List<String> ids = new ArrayList<>();
        for (String id : s.ids()) { JSONObject v = s.get(id); if (v != null && v.optString("k").equals("goal") && v.optInt("arch") == 0) ids.add(id); }
        ids.sort((a, b) -> Double.compare(s.get(a).optDouble("ord", 0), s.get(b).optDouble("ord", 0)));
        List<Row> out = new ArrayList<>();
        for (String id : ids) {
            JSONObject g = s.get(id);
            String type = g.optString("type");
            int color;
            try { color = (int) (0xff000000L | Long.parseLong(g.optString("col").substring(1), 16)); } catch (RuntimeException e) { color = 0xff9fa8da; }
            for (JSONObject p : parts(g)) {
                Row r = new Row();
                r.goal = id; r.part = p.optString("id"); r.color = color;
                r.name = p.optString("name").isEmpty() ? g.optString("name") : p.optString("name");
                int times = p.optInt("times");
                String per = p.optString("per");
                if (type.equals("save")) {
                    double t = g.optDouble("target", 1), c = g.optDouble("cur", 0);
                    r.kind = "save"; r.value = (int) Math.round(c / t * 100); r.done = r.value; r.times = 100; r.sub = money(g, c) + " of " + money(g, t);
                } else if (type.equals("often")) {
                    int n = count(s, id, "_", period(s, per, today));
                    r.kind = "tick"; r.value = logged(s, id, "_", today); r.done = n; r.times = times;
                    r.sub = n + " of " + times + " this " + (per.equals("quarter") ? "3 months" : per) + (n >= times ? ", done" : "");
                } else {
                    if (!per.equals("fortnight") && !per.equals("month")) per = "week";
                    int n = count(s, id, r.part, span(s, per, today));
                    r.kind = "tick"; r.value = logged(s, id, r.part, today); r.done = n; r.times = times;
                    r.sub = times == 0 ? n + (n == 1 ? " day" : " days") + " this " + per : n >= times ? n + " this " + per + ", target met" : n + " of " + times + " this " + per;
                }
                out.add(r);
            }
        }
        return out;
    }

    /** Same as tapping in the app: a second tap clears it. */
    static void log(Store s, String g, String p, LocalDate d) {
        JSONObject goal = s.get(g);
        if (goal == null) return;
        boolean often = goal.optString("type").equals("often");
        try {
            JSONObject l = s.get(logId(g, d));
            if (l == null) l = new JSONObject().put("k", "glog").put("g", g);
            JSONObject days = l.optJSONObject("d");
            if (days == null) l.put("d", days = new JSONObject());
            JSONObject day = days.optJSONObject(d.toString());
            if (day == null) days.put(d.toString(), day = new JSONObject());
            if (day.optInt(p) > 0) day.remove(p); else day.put(p, often ? 3 : 1);
            if (day.length() == 0) days.remove(d.toString());
            s.put(logId(g, d), l);
        } catch (JSONException e) { throw new IllegalStateException(e); }
    }
}
