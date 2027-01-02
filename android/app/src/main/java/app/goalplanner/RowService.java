package app.goalplanner;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.util.Base64;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class RowService extends RemoteViewsService {
    @Override public RemoteViewsFactory onGetViewFactory(Intent i) { return i.getData() != null && "photos".equals(i.getData().getScheme()) ? photos(getApplicationContext()) : goals(getApplicationContext()); }

    static RemoteViewsFactory photos(Context c) { return new Photos(c); }
    static RemoteViewsFactory goals(Context c) { return new Rows(c); }

    /** The vision board: one row holding up to six photos. */
    private static final class Photos implements RemoteViewsFactory {
        private static final int[] SLOTS = {R.id.p0, R.id.p1, R.id.p2, R.id.p3, R.id.p4, R.id.p5};
        private final Context c;
        private List<Icon> photos = new ArrayList<>();

        Photos(Context c) { this.c = c; }

        /** Small copies, because a widget may only carry a few megabytes of pictures. */
        @Override public void onDataSetChanged() {
            List<Icon> out = new ArrayList<>();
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
                if (all.size() > 2) b = Bitmap.createBitmap(b, (w - side) / 2, (h - side) / 2, side, side);
                // sent as a small JPEG, which is far lighter than a bitmap now that it goes along with every tick
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                b.compress(Bitmap.CompressFormat.JPEG, 85, o);
                out.add(Icon.createWithData(o.toByteArray(), 0, o.size()));
            } catch (IllegalArgumentException ignored) { }
            photos = out;
        }

        @Override public RemoteViews getViewAt(int at) {
            List<Icon> now = photos;
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.photos);
            // every slot is set each time, as the home screen reuses the old row
            for (int i = 0; i < SLOTS.length; i++) {
                v.setViewVisibility(SLOTS[i], i < now.size() ? View.VISIBLE : View.GONE);
                if (i < now.size()) v.setImageViewIcon(SLOTS[i], now.get(i));
            }
            v.setOnClickFillInIntent(R.id.board, new Intent());
            return v;
        }

        @Override public int getCount() { return photos.isEmpty() ? 0 : 1; }
        @Override public int getViewTypeCount() { return 1; }
        @Override public long getItemId(int i) { return i; }
        @Override public boolean hasStableIds() { return false; }
        @Override public RemoteViews getLoadingView() { return null; }
        @Override public void onCreate() { }
        @Override public void onDestroy() { }
    }

    private static final class Rows implements RemoteViewsFactory {
        private final Context c;
        private List<Goals.Row> rows = new ArrayList<>();

        Rows(Context c) { this.c = c; }

        private static int blend(int a, int b, float t) {
            return Color.rgb(Math.round(Color.red(a) * (1 - t) + Color.red(b) * t), Math.round(Color.green(a) * (1 - t) + Color.green(b) * t), Math.round(Color.blue(a) * (1 - t) + Color.blue(b) * t));
        }

        /** Newer phones get both colours at once, so switching to dark mode needs no redraw. */
        private void paint(RemoteViews v, int id, String how, int light, int dark) {
            if (Build.VERSION.SDK_INT >= 31) v.setColorInt(id, how, light, dark);
            else v.setInt(id, how, (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES ? dark : light);
        }

        private void progress(RemoteViews v, Goals.Row r, boolean on) {
            int ink = 0xff1c1c1e, light = blend(0xffffffff, r.color, .2f), dark = blend(0xff1b1b1e, r.color, .2f);
            int full = on ? ink : blend(r.color, ink, .3f), fullDark = on ? ink : r.color;
            int none = on ? blend(r.color, ink, .2f) : blend(light, ink, .12f), noneDark = on ? none : blend(dark, 0xffffffff, .16f);
            boolean blocks = r.kind.equals("tick") && r.times > 0 && r.times <= 20;
            v.setViewVisibility(R.id.blocks, blocks ? View.VISIBLE : View.GONE);
            v.setViewVisibility(R.id.meter, !blocks && r.times > 0 ? View.VISIBLE : View.GONE);
            v.removeAllViews(R.id.blocks); // the home screen reuses old rows
            if (blocks) for (int i = 0; i < r.times; i++) {
                RemoteViews b = new RemoteViews(c.getPackageName(), R.layout.block);
                paint(b, R.id.block, "setColorFilter", i < r.done ? full : none, i < r.done ? fullDark : noneDark);
                v.addView(R.id.blocks, b);
            } else if (r.times > 0) {
                paint(v, R.id.track, "setColorFilter", none, noneDark);
                paint(v, R.id.fill, "setColorFilter", full, fullDark);
                v.setInt(R.id.fill, "setImageLevel", (int) Math.min(10000, 10000L * r.done / r.times));
            }
        }

        @Override public RemoteViews getViewAt(int at) {
            if (at >= rows.size()) return null;
            Goals.Row r = rows.get(at);
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.row);
            boolean save = r.kind.equals("save"), on = save ? r.value >= 100 : r.value > 0;
            int ink = 0xff1c1c1e;
            v.setTextViewText(R.id.name, r.name);
            v.setTextViewText(R.id.sub, r.sub);
            // a soft tint until it is done, then the goal's full colour
            paint(v, R.id.back, "setColorFilter", on ? r.color : blend(0xffffffff, r.color, .2f), on ? r.color : blend(0xff1b1b1e, r.color, .2f));
            paint(v, R.id.name, "setTextColor", ink, on ? ink : 0xfff4f4f6);
            paint(v, R.id.sub, "setTextColor", on ? 0xcc1c1c1e : 0xff55555c, on ? 0xcc1c1c1e : 0xffb9b9c1);
            progress(v, r, on);
            v.setViewVisibility(R.id.tick, save ? View.GONE : View.VISIBLE);
            v.setViewVisibility(R.id.pct, save ? View.VISIBLE : View.GONE);
            if (save) {
                v.setTextViewText(R.id.pct, r.value + "%");
                paint(v, R.id.pct, "setTextColor", ink, on ? ink : 0xfff4f4f6);
            } else {
                v.setImageViewResource(R.id.spot, on ? R.drawable.circle : R.drawable.ring);
                paint(v, R.id.spot, "setColorFilter", on ? ink : blend(0xffffffff, r.color, .75f), on ? ink : blend(0xff1b1b1e, r.color, .7f));
                v.setViewVisibility(R.id.mark, on ? View.VISIBLE : View.GONE);
                v.setInt(R.id.mark, "setColorFilter", r.color);
                v.setContentDescription(R.id.tile, r.name + (on ? ", done" : ", not done"));
                v.setOnClickFillInIntent(R.id.tile, new Intent().putExtra("g", r.goal).putExtra("p", r.part));
            }
            return v;
        }

        @Override public void onDataSetChanged() { rows = Goals.rows(new Data(c), LocalDate.now()); }
        @Override public int getCount() { return rows.size(); }
        @Override public int getViewTypeCount() { return 1; }
        @Override public long getItemId(int i) { return i; }
        @Override public boolean hasStableIds() { return false; }
        @Override public RemoteViews getLoadingView() { return null; }
        @Override public void onCreate() { }
        @Override public void onDestroy() { }
    }
}
