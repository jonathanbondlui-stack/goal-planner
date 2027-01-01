package app.goalplanner;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import java.time.LocalDate;
import java.time.ZoneId;

public class GoalWidget extends AppWidgetProvider {
    static final String LOG = "app.goalplanner.LOG", DAY = "app.goalplanner.DAY";

    /** One at a time, so that the last to be sent always has the newest data. */
    static synchronized void refresh(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, GoalWidget.class));
        if (ids.length == 0) return;
        RemoteViews.RemoteCollectionItems photos = WHOLE ? items(RowService.photos(c)) : null, goals = WHOLE ? items(RowService.goals(c)) : null;
        for (int id : ids) draw(c, m, id, photos, goals);
        if (WHOLE) return;
        m.notifyAppWidgetViewDataChanged(ids, R.id.photos);
        m.notifyAppWidgetViewDataChanged(ids, R.id.list);
    }

    /**
     * From Android 12 every change sends the whole widget. Saying that only one list changed gets merged into the widget
     * the phone already has, and Android 16.1 and later then keep showing the old photos (see Google's Android 17 notes on partial updates).
     */
    private static final boolean WHOLE = android.os.Build.VERSION.SDK_INT >= 31;

    static void rows(Context c) { changed(c, R.id.list); }

    static void photos(Context c) { changed(c, R.id.photos); }

    private static void changed(Context c, int list) {
        if (WHOLE) { refresh(c); return; }
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        m.notifyAppWidgetViewDataChanged(m.getAppWidgetIds(new ComponentName(c, GoalWidget.class)), list);
    }

    @androidx.annotation.RequiresApi(31) private static RemoteViews.RemoteCollectionItems items(RemoteViewsService.RemoteViewsFactory f) {
        RemoteViews.RemoteCollectionItems.Builder b = new RemoteViews.RemoteCollectionItems.Builder().setViewTypeCount(1);
        f.onDataSetChanged();
        for (int i = 0; i < f.getCount(); i++) b.addItem(i, f.getViewAt(i));
        return b.build();
    }

    private static void draw(Context c, AppWidgetManager m, int id, RemoteViews.RemoteCollectionItems photos, RemoteViews.RemoteCollectionItems goals) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        v.setOnClickPendingIntent(R.id.empty, open);
        int f = PendingIntent.FLAG_UPDATE_CURRENT | (android.os.Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
        if (WHOLE) { v.setRemoteAdapter(R.id.photos, photos); v.setRemoteAdapter(R.id.list, goals); }
        else v.setRemoteAdapter(R.id.photos, new Intent(c, RowService.class).setData(Uri.parse("photos:" + id)));
        v.setEmptyView(R.id.photos, R.id.nophotos);
        v.setPendingIntentTemplate(R.id.photos, PendingIntent.getActivity(c, 3, new Intent(c, MainActivity.class).setAction(MainActivity.VISION), f));
        if (!WHOLE) v.setRemoteAdapter(R.id.list, new Intent(c, RowService.class).setData(Uri.parse("goals:" + id)));
        v.setEmptyView(R.id.list, R.id.empty);
        // each tap fills in which goal it belongs to, so this one must be changeable
        v.setPendingIntentTemplate(R.id.list, PendingIntent.getBroadcast(c, 1, new Intent(c, GoalWidget.class).setAction(LOG), f));
        m.updateAppWidget(id, v);
    }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        refresh(c);
        // start each new day with a clean list
        long next = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 5000;
        c.getSystemService(AlarmManager.class).set(AlarmManager.RTC, next, PendingIntent.getBroadcast(c, 2, new Intent(c, GoalWidget.class).setAction(DAY), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
    }

    @Override public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (LOG.equals(a)) {
            String g = i.getStringExtra("g"), p = i.getStringExtra("p");
            if (g != null && p != null) Goals.log(new Data(c), g, p, LocalDate.now());
            rows(c);
        } else if (AppWidgetManager.ACTION_APPWIDGET_UPDATE.equals(a) || AppWidgetManager.ACTION_APPWIDGET_DELETED.equals(a) || AppWidgetManager.ACTION_APPWIDGET_ENABLED.equals(a) || AppWidgetManager.ACTION_APPWIDGET_DISABLED.equals(a) || AppWidgetManager.ACTION_APPWIDGET_OPTIONS_CHANGED.equals(a)) super.onReceive(c, i);
        else onUpdate(c, AppWidgetManager.getInstance(c), null); // new day, clock or time zone change
    }
}
