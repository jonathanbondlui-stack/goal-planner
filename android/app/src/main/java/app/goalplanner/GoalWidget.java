package app.goalplanner;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Base64;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONObject;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

public class GoalWidget extends AppWidgetProvider {
    static final String LOG = "app.goalplanner.LOG", DAY = "app.goalplanner.DAY";

    static void refresh(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, GoalWidget.class));
        if (ids.length == 0) return;
        List<Bitmap> photos = photos(c);
        for (int id : ids) draw(c, m, id, photos);
        m.notifyAppWidgetViewDataChanged(ids, R.id.list);
    }

    /** Only the goals changed, so leave the photos alone: this is what makes a tick quick. */
    static void rows(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        m.notifyAppWidgetViewDataChanged(m.getAppWidgetIds(new ComponentName(c, GoalWidget.class)), R.id.list);
    }

    /** Small copies, because a widget may only carry a few megabytes of pictures. */
    private static List<Bitmap> photos(Context c) {
        List<Bitmap> out = new ArrayList<>();
        List<JSONObject> all = new Data(c).photos();
        int want = all.size() > 2 ? 260 : 520;
        for (JSONObject v : all) try {
            byte[] raw = Base64.decode(v.optString("img").replaceFirst("^data:[^,]*,", ""), Base64.DEFAULT);
            Bitmap b = BitmapFactory.decodeByteArray(raw, 0, raw.length);
            if (b == null) continue;
            float z = Math.min(1f, (float) want / Math.min(b.getWidth(), b.getHeight()));
            int w = Math.max(1, Math.round(b.getWidth() * z)), h = Math.max(1, Math.round(b.getHeight() * z)), side = Math.min(w, h);
            b = Bitmap.createScaledBitmap(b, w, h, true);
            // in a row of three or more only the middle square shows
            out.add(all.size() > 2 ? Bitmap.createBitmap(b, (w - side) / 2, (h - side) / 2, side, side) : b);
        } catch (IllegalArgumentException ignored) { }
        return out;
    }

    private static void draw(Context c, AppWidgetManager m, int id, List<Bitmap> photos) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        v.setOnClickPendingIntent(R.id.empty, open);
        v.removeAllViews(R.id.photos);
        for (Bitmap b : photos) {
            RemoteViews one = new RemoteViews(c.getPackageName(), R.layout.photo);
            one.setImageViewBitmap(R.id.photo, b);
            v.addView(R.id.photos, one);
        }
        v.setViewVisibility(R.id.photos, photos.isEmpty() ? View.GONE : View.VISIBLE);
        v.setOnClickPendingIntent(R.id.photos, PendingIntent.getActivity(c, 3, new Intent(c, MainActivity.class).setAction(MainActivity.VISION), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        v.setRemoteAdapter(R.id.list, new Intent(c, RowService.class).setData(Uri.parse("goals:" + id)));
        v.setEmptyView(R.id.list, R.id.empty);
        // each tap fills in which goal it belongs to, so this one must be changeable
        int f = PendingIntent.FLAG_UPDATE_CURRENT | (android.os.Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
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
