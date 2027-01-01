package app.goalplanner;

import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class RowService extends RemoteViewsService {
    @Override public RemoteViewsFactory onGetViewFactory(Intent i) { return new Rows(getApplicationContext()); }

    private static final class Rows implements RemoteViewsFactory {
        private final Context c;
        private List<Goals.Row> rows = new ArrayList<>();

        Rows(Context c) { this.c = c; }

        private static Intent tap(Goals.Row r) { return new Intent().putExtra("g", r.goal).putExtra("p", r.part); }

        @Override public RemoteViews getViewAt(int at) {
            if (at >= rows.size()) return null;
            Goals.Row r = rows.get(at);
            RemoteViews v = new RemoteViews(c.getPackageName(), r.kind.equals("tick") ? R.layout.row_tick : R.layout.row_save);
            int off = c.getColor(R.color.off);
            v.setInt(R.id.dot, "setColorFilter", r.color);
            v.setTextViewText(R.id.name, r.name);
            v.setTextViewText(R.id.sub, r.sub);
            switch (r.kind) {
                case "tick":
                    v.setInt(R.id.box, "setColorFilter", r.value > 0 ? r.color : off);
                    v.setInt(R.id.mark, "setColorFilter", r.value > 0 ? 0xff1c1c1e : c.getColor(R.color.tick_off));
                    v.setContentDescription(R.id.tick, r.name + (r.value > 0 ? ", done" : ", not done"));
                    v.setOnClickFillInIntent(R.id.tick, tap(r));
                    break;
                default: v.setTextViewText(R.id.pct, r.value + "%");
            }
            return v;
        }

        @Override public void onDataSetChanged() { rows = Goals.rows(new Data(c), LocalDate.now()); }
        @Override public int getCount() { return rows.size(); }
        @Override public int getViewTypeCount() { return 2; }
        @Override public long getItemId(int i) { return i; }
        @Override public boolean hasStableIds() { return false; }
        @Override public RemoteViews getLoadingView() { return null; }
        @Override public void onCreate() { }
        @Override public void onDestroy() { }
    }
}
