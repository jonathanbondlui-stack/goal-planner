package app.goalplanner;

import static org.junit.Assert.assertEquals;

import org.json.JSONObject;
import org.junit.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class GoalsTest {
    static class Mem implements Goals.Store {
        final Map<String, String> m = new LinkedHashMap<>();
        public JSONObject get(String id) {
            try { return m.containsKey(id) ? new JSONObject(m.get(id)) : null; } catch (org.json.JSONException e) { throw new IllegalStateException(e); }
        }
        public Iterable<String> ids() { return m.keySet(); }
        public void put(String id, JSONObject v) { m.put(id, v.toString()); }
    }

    final Mem s = new Mem();
    final LocalDate fri = LocalDate.of(2027, 1, 1);

    String span(LocalDate[] r) { return r[0] + " " + r[1]; }

    @Test public void rowsMatchTheApp() {
        s.m.put("b", "{k:goal,ord:2,name:'Healthy body',type:effort,col:'#4db6ac',parts:[{id:p1,name:Gym,times:4,per:week},{id:p2,name:Stretch,times:0,per:week}]}");
        s.m.put("a", "{k:goal,ord:1,name:Golf,type:effort,col:'#90caf9',times:1,per:week,parts:[]}");
        s.m.put("c", "{k:goal,ord:3,name:Travel,type:save,col:'#9fa8da',target:5000,cur:3650.5,unit:'$'}");
        s.m.put("d", "{k:goal,ord:4,name:Family,type:often,col:'#f48fb1',times:1,per:fortnight}");
        s.m.put("z", "{k:goal,ord:5,arch:1,name:Hidden,type:effort,col:'#f48fb1'}");
        s.m.put("glog_b_2026", "{k:glog,g:b,d:{'2026-12-30':{p1:1}}}");
        Goals.log(s, "a", "_", fri); Goals.log(s, "b", "p1", fri); Goals.log(s, "d", "_", fri);
        List<Goals.Row> r = Goals.rows(s, fri);
        StringBuilder b = new StringBuilder();
        for (Goals.Row x : r) b.append(x.name).append('|').append(x.kind).append('|').append(x.value).append('|').append(x.sub).append('\n');
        assertEquals("Golf|tick|1|1 this week, target met\nGym|tick|1|2 of 4 this week\nStretch|tick|0|0 days this week\nTravel|save|73|$3,650.5 of $5,000\nFamily|tick|3|1 of 1 this fortnight, done\n", b.toString());
    }

    @Test public void tappingAgainClears() throws Exception {
        s.m.put("a", "{k:goal,name:Golf,type:effort}");
        Goals.log(s, "a", "_", fri);
        assertEquals(1, Goals.logged(s, "a", "_", fri));
        Goals.log(s, "a", "_", fri);
        assertEquals(0, Goals.logged(s, "a", "_", fri));
        assertEquals(0, s.get("glog_a_2027").getJSONObject("d").length());
    }

    @Test public void spansMatchTheApp() {
        assertEquals("2026-12-28 2027-01-03", span(Goals.span(s, "week", fri)));
        assertEquals("2026-12-28 2027-01-10", span(Goals.span(s, "fortnight", fri)));
        assertEquals("2027-01-11 2027-01-24", span(Goals.span(s, "fortnight", LocalDate.of(2027, 1, 12))));
        assertEquals("2027-02-01 2027-02-28", span(Goals.span(s, "month", LocalDate.of(2027, 2, 9))));
        assertEquals("2027-01-01 2027-01-03", span(Goals.period(s, "week", fri)));
        assertEquals("2027-01-15 2027-01-28", span(Goals.period(s, "fortnight", LocalDate.of(2027, 1, 28))));
        assertEquals("2027-12-17 2027-12-31", span(Goals.period(s, "fortnight", LocalDate.of(2027, 12, 31))));
        assertEquals("2027-04-01 2027-06-30", span(Goals.period(s, "quarter", LocalDate.of(2027, 5, 5))));
        s.m.put("settings", "{k:settings,ws:0}");
        assertEquals("2026-12-27 2027-01-02", span(Goals.span(s, "week", fri)));
    }
}
