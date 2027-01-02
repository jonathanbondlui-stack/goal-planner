package app.goalplanner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.Intent;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.BySelector;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.util.regex.Pattern;

/** Uses the app and the widget the way a person would. */
@RunWith(AndroidJUnit4.class)
public class WidgetTest {
    final UiDevice d = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
    final Context c = InstrumentationRegistry.getInstrumentation().getTargetContext();
    int shots;

    void shot(String n) { d.waitForIdle(); d.takeScreenshot(new File(c.getExternalFilesDir(null), ++shots + "-" + n + ".png")); }
    UiObject2 see(BySelector s, int ms) { UiObject2 w = d.findObject(By.text("Wait")); if (w != null) w.click(); UiObject2 o = d.wait(Until.findObject(s), ms); if (o == null) shot("MISSING"); assertNotNull("not on screen: " + s, o); return o; }
    /** Newer Androids sometimes go on giving an old list of what is on the screen, so ask for a new one. */
    static void fresh() { if (android.os.Build.VERSION.SDK_INT >= 34) InstrumentationRegistry.getInstrumentation().getUiAutomation().clearCache(); }
    UiObject2 see(String t) {
        Pattern p = Pattern.compile(Pattern.quote(t) + ".*", Pattern.DOTALL);
        // Android 17 passes on the label of a button without words as a description
        for (long end = System.currentTimeMillis() + 15000; System.currentTimeMillis() < end; rest(200)) { fresh(); UiObject2 o = d.findObject(By.text(p)); if (o == null) o = d.findObject(By.desc(p)); if (o != null) return o; }
        return see(By.text(p), 1000);
    }
    /** Taps a button of the page by its label, which newer Androids pass on as a description instead of text. The page may redraw between finding and tapping, so look again then. */
    void tap(String t) {
        Pattern p = Pattern.compile(Pattern.quote(t) + ".*", Pattern.DOTALL);
        for (long end = System.currentTimeMillis() + 15000; System.currentTimeMillis() < end; rest(300)) try {
            fresh();
            for (BySelector s : new BySelector[]{By.text(t).clickable(true), By.desc(t).clickable(true), By.text(p), By.desc(p)}) {
                UiObject2 o = d.findObject(s);
                if (o != null) { o.click(); return; }
            }
        } catch (androidx.test.uiautomator.StaleObjectException ignored) { }
        shot("MISSING"); throw new AssertionError("nothing to tap: " + t);
    }
    UiObject2 desc(String t) { return see(By.desc(t), 15000); }
    void openApp() { c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
    void addGoal(String name) { see(By.text(name).clickable(true), 15000).click(); see("What kind of goal"); for (int i = 0; i < 5 && !d.hasObject(By.text("Add goal")); i++) { d.swipe(d.getDisplayWidth() / 2, d.getDisplayHeight() * 7 / 10, d.getDisplayWidth() / 2, d.getDisplayHeight() * 3 / 10, 20); rest(700); } shot("new-goal"); see("Add goal").click(); rest(1500); }
    /** Puts a picture in the phone's own gallery. */
    void savePicture(String name, int colour) throws Exception {
        android.content.ContentValues v = new android.content.ContentValues();
        v.put("_display_name", name); v.put("mime_type", "image/jpeg"); v.put("relative_path", "Pictures"); v.put("is_pending", 1);
        android.net.Uri u = c.getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
        assertNotNull("gallery", u);
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(1200, 1600, android.graphics.Bitmap.Config.ARGB_8888); b.eraseColor(colour);
        // busy like a real photo, so it is about as large
        android.graphics.Canvas k = new android.graphics.Canvas(b); android.graphics.Paint q = new android.graphics.Paint(); java.util.Random r = new java.util.Random(colour);
        for (int i = 0; i < 6000; i++) { q.setColor(0x66000000 | r.nextInt(0xffffff)); k.drawCircle(r.nextInt(1200), r.nextInt(1600), 4 + r.nextInt(40), q); }
        q.setColor(colour); k.drawRect(300, 500, 900, 1100, q); // a plain middle, to recognise it on the widget
        try (java.io.OutputStream o = c.getContentResolver().openOutputStream(u)) { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, o); }
        // only now may the gallery list it, or it is listed as empty and left out
        v.clear(); v.put("is_pending", 0); c.getContentResolver().update(u, v, null, null); rest(1500);
    }
    /** Saves a photo the way the page does. */
    void photo(int i, int colour) throws Exception {
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(i % 2 == 0 ? 900 : 600, i % 2 == 0 ? 600 : 900, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas k = new android.graphics.Canvas(b); k.drawColor(colour);
        android.graphics.Paint q = new android.graphics.Paint(); q.setColor(0xffffffff); k.drawCircle(b.getWidth() / 2f, b.getHeight() / 2f, 200, q);
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, o);
        new Data(c).put("vis_test" + i, new org.json.JSONObject().put("k", "vis").put("name", "Reason " + (i + 1)).put("ord", i).put("img", "data:image/jpeg;base64," + android.util.Base64.encodeToString(o.toByteArray(), android.util.Base64.NO_WRAP)));
    }
    /** Goes home and says how the widget's photos differ from the board's: "" when they are the same pictures in the same order. */
    String differs(String when) {
        d.pressHome(); rest(3000); shot("widget-" + when);
        java.util.List<org.json.JSONObject> want = new Data(c).photos();
        UiObject2 row = d.findObject(By.desc("Vision board"));
        java.util.List<UiObject2> got = row == null ? new java.util.ArrayList<>() : row.getChildren();
        if (got.size() != want.size()) return when + ": " + want.size() + " saved, " + got.size() + " shown; ";
        android.graphics.Bitmap s = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot().copy(android.graphics.Bitmap.Config.ARGB_8888, false);
        StringBuilder o = new StringBuilder();
        for (int i = 0; i < got.size(); i++) {
            byte[] raw = android.util.Base64.decode(want.get(i).optString("img").replaceFirst("^data:[^,]*,", ""), android.util.Base64.DEFAULT);
            android.graphics.Bitmap b = android.graphics.BitmapFactory.decodeByteArray(raw, 0, raw.length);
            int x = b.getPixel(b.getWidth() / 2, b.getHeight() / 2), y = s.getPixel(got.get(i).getVisibleCenter().x, got.get(i).getVisibleCenter().y);
            if (Math.abs(android.graphics.Color.red(x) - android.graphics.Color.red(y)) + Math.abs(android.graphics.Color.green(x) - android.graphics.Color.green(y)) + Math.abs(android.graphics.Color.blue(x) - android.graphics.Color.blue(y)) > 60)
                o.append(when).append(": photo ").append(i + 1).append(" should be ").append(Integer.toHexString(x)).append(" but is ").append(Integer.toHexString(y)).append("; ");
        }
        return o.toString();
    }
    void addFromPhone(String name, int colour) throws Exception {
        savePicture(name, colour);
        openApp(); rest(1500); /* the page draws itself again on opening */ tap("Add a photo"); tap("Choose from my phone"); rest(3000);
        pickNewest(); see("Your photo"); tap("Done"); rest(300);
    }
    void removeFirst() { tap("Vision board photo"); tap("Remove"); rest(300); }
    /** The phone's list shows pictures without their names, newest at the top left. */
    void pickNewest() {
        // the gallery sometimes takes a moment to list a new picture
        for (int i = 0; i < 4 && d.hasObject(By.text("No items")); i++) { d.pressBack(); rest(2000); tap("Choose from my phone"); rest(3000); }
        UiObject2 pic = d.findObject(By.res(Pattern.compile(".*:id/icon_thumb")));
        if (pic != null) pic.click(); else d.click(d.getDisplayWidth() / 5, d.getDisplayHeight() * 32 / 100);
    }
    static void rest(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { throw new IllegalStateException(e); } }

    java.util.List<String> order() throws Exception {
        java.util.List<org.json.JSONObject> g = new java.util.ArrayList<>();
        for (String id : new Data(c).ids()) { org.json.JSONObject v = new Data(c).get(id); if (v.optString("k").equals("goal")) g.add(v); }
        g.sort((a, b) -> Double.compare(a.optDouble("ord"), b.optDouble("ord")));
        java.util.List<String> out = new java.util.ArrayList<>(); for (org.json.JSONObject v : g) out.add(v.optString("name")); return out;
    }

    @Test public void logFromTheHomeScreen() throws Exception {
        openApp();
        see(By.textContains("What do you want from"), 60000);
        addGoal("Healthy body");
        see("Gym"); shot("app");

        tap("Settings");
        tap("Add the widget");
        see(By.text(Pattern.compile("(?i)add( to home screen| automatically)?")), 15000); shot("add-widget"); assertTrue("preview is broken", !d.hasObject(By.textContains("t add widget")));
        d.findObject(By.text(Pattern.compile("(?i)add( to home screen| automatically)?"))).click();
        Thread.sleep(2000);

        d.pressHome(); Thread.sleep(2000);
        for (int i = 0; i < 3 && !d.hasObject(By.desc("Gym, not done")); i++) { d.swipe(d.getDisplayWidth() * 9 / 10, d.getDisplayHeight() / 2, d.getDisplayWidth() / 10, d.getDisplayHeight() / 2, 15); Thread.sleep(1500); }
        desc("Gym, not done"); shot("widget-before");
        desc("Gym, not done").click();
        desc("Gym, done"); see("1 of 4 this week"); shot("widget-after");

        openApp(); // it comes back on Settings, where we left it
        see("Appearance"); d.pressBack();
        see("1 of 4 this week"); shot("app-after-widget");

        // back goes to the goals page, not out of the app
        tap("Healthy body");
        see("Edit goal"); d.pressBack();
        see("Today's check-in"); shot("after-back");

        // the other direction: a change in the app reaches the widget, and back again
        tap("Add a goal");
        addGoal("Get better at golf");
        d.pressHome();
        desc("Get better at golf, not done").click();
        desc("Get better at golf, done"); shot("widget-two-goals");
        desc("Gym, done").click();
        desc("Gym, not done");
        openApp();
        see("0 of 4 this week"); see("1 of 3 this week"); shot("app-end");

        // a savings goal shows its progress, and the tiles follow light mode
        tap("Add a goal");
        addGoal("Travel overseas");
        d.pressHome();
        desc("Get better at golf, done"); rest(1500);
        UiObject2 list = d.findObject(By.res("app.goalplanner:id/list"));
        assertNotNull("widget list", list);
        for (int i = 0; i < 3 && !d.hasObject(By.text("$0 of $5,000")); i++) { list.scroll(androidx.test.uiautomator.Direction.DOWN, 0.6f); rest(800); }
        see(By.text("$0 of $5,000"), 5000); shot("widget-savings");
        d.executeShellCommand("cmd uimode night no"); rest(3000); shot("widget-light");

        // holding a goal and dragging it changes the order, in the app and in the widget
        openApp(); see("Today's check-in"); rest(1500);
        java.util.Map<String, org.json.JSONObject> old = new java.util.HashMap<>();
        for (String id : new Data(c).ids()) if (new Data(c).get(id).optString("k").equals("goal")) old.put(id, new Data(c).get(id));
        assertEquals("order before", "Healthy body", order().get(0));
        UiObject2 golf = null;
        for (UiObject2 o : d.findObjects(By.text("Get better at golf"))) if (golf == null || o.getVisibleCenter().y < golf.getVisibleCenter().y) golf = o;
        assertNotNull("golf card", golf);
        android.graphics.Point at = golf.getVisibleCenter();
        // across the change of a minute, when the page redraws itself
        rest((118500 - System.currentTimeMillis() % 60000) % 60000);
        d.drag(at.x, at.y, at.x, at.y - d.getDisplayHeight() / 12, 300); rest(300); shot("app-reordered");
        see("Order changed"); assertEquals("order after", "Get better at golf", order().get(0));
        d.pressHome(); rest(2000); shot("widget-reordered");
        int golfRow = desc("Get better at golf, done").getVisibleCenter().y, gymRow = desc("Gym, not done").getVisibleCenter().y;
        assertTrue("widget order", golfRow < gymRow);
        // an ordinary swipe over the goals still scrolls, and moves nothing
        openApp(); see("Today's check-in"); rest(1000);
        d.swipe(at.x, d.getDisplayHeight() * 7 / 10, at.x, d.getDisplayHeight() * 2 / 10, 15); rest(1200); shot("app-scrolled");
        assertEquals("a swipe changed the order", "Get better at golf", order().get(0));
        // all the way back up, or the next button to tap is hidden behind the days
        for (int i = 0; i < 3; i++) { d.swipe(at.x, d.getDisplayHeight() * 3 / 10, at.x, d.getDisplayHeight() * 9 / 10, 15); rest(1000); }
        for (String id : old.keySet()) new Data(c).put(id, old.get(id));
        d.pressHome(); GoalWidget.refresh(c); rest(1500);

        // five photos sit in a row above the goals and open the vision board
        openApp(); see("Today's check-in");
        tap("Add photos of what you're working towards");
        tap("Add a photo"); see("Choose from my phone"); see(By.text("Beach").clickable(true), 5000).click(); rest(8000); shot("photo-search"); // needs a busy outside service, so look at the picture
        d.pressBack(); see(By.text("Vision board"), 5000); d.pressHome();
        int[] colours = {0xff3f7fbf, 0xff4f9f5f, 0xffd98f4f, 0xffb35f8f, 0xff6f5fbf};
        for (int i = 0; i < 5; i++) photo(i, colours[i]);
        GoalWidget.refresh(c);
        desc("Vision board"); rest(1500); shot("widget-photos");
        desc("Gym, not done").click(); desc("Gym, done"); rest(1000); shot("widget-photos-ticked");
        assertEquals("photos doubled up", 5, d.findObject(By.desc("Vision board")).getChildCount());
        desc("Vision board").click();
        see("Reason 1"); shot("vision-board");
        d.pressBack(); see("Today's check-in"); shot("app-photos");

        // a picture saved on the phone, for example from Pinterest, can go on the board
        savePicture("goal-test.jpg", 0xffc0392b);
        tap("Vision board");
        see("Reason 1"); tap("Add a photo"); tap("Choose from my phone");
        rest(4000); shot("phone-photos");
        pickNewest();
        see("Your photo"); shot("phone-photo-added");
        tap("Done"); rest(1500); shot("board-with-phone-photo");
        assertEquals("photo was not saved", 6, new Data(c).photos().size());

        // photos added one at a time each reach the widget, whether or not Done is tapped
        d.pressHome(); rest(1000);
        for (String id : c.getSharedPreferences("goals", 0).getAll().keySet().toArray(new String[0])) if (id.startsWith("vis_")) new Data(c).raw(id, "");
        GoalWidget.refresh(c); rest(1500);
        StringBuilder wrong = new StringBuilder();
        for (int i = 1; i <= 4; i++) { addFromPhone("one-" + i + ".jpg", colours[i]); wrong.append(differs("with-" + i)); }
        // swapping one for another keeps the number the same, so only the pictures can tell
        openApp(); rest(1500); removeFirst(); addFromPhone("swap.jpg", 0xffe8e8e8); wrong.append(differs("swapped"));
        // the same after the home screen has been out of sight for a while
        openApp(); rest(25000); removeFirst(); addFromPhone("swap-later.jpg", 0xff202020); wrong.append(differs("swapped-later"));
        for (int i = 3; i >= 1; i--) { openApp(); rest(1500); removeFirst(); wrong.append(differs("down-to-" + i)); }
        assertEquals("", wrong.toString());
        desc("Vision board").click(); tap("Vision board photo"); tap("Remove"); rest(300);
        d.pressHome(); desc("Gym, done"); rest(2000); shot("widget-no-photos");
        assertTrue("photo row still there", !d.hasObject(By.desc("Vision board")));
        backup(colours);
    }

    /** Everything saved, in an order that does not matter, without the date of the last backup. */
    java.util.TreeMap<String, String> everything() throws Exception {
        java.util.TreeMap<String, String> out = new java.util.TreeMap<>();
        for (java.util.Map.Entry<String, ?> e : c.getSharedPreferences("goals", 0).getAll().entrySet()) {
            org.json.JSONObject v = new org.json.JSONObject((String) e.getValue());
            v.remove("bk");
            if (!e.getKey().equals("timer")) out.put(e.getKey(), flat(v));
        }
        return out;
    }
    static String flat(Object o) throws Exception {
        if (o instanceof org.json.JSONObject) { java.util.TreeMap<String, String> m = new java.util.TreeMap<>(); for (java.util.Iterator<String> i = ((org.json.JSONObject) o).keys(); i.hasNext(); ) { String k = i.next(); m.put(k, flat(((org.json.JSONObject) o).get(k))); } return m.toString(); }
        if (o instanceof org.json.JSONArray) { StringBuilder b = new StringBuilder("["); for (int i = 0; i < ((org.json.JSONArray) o).length(); i++) b.append(flat(((org.json.JSONArray) o).get(i))).append(','); return b + "]"; }
        return o instanceof Number ? String.valueOf(((Number) o).doubleValue()) : String.valueOf(o);
    }
    void saveBackup() {
        BySelector button = By.text("Save a backup"), save = By.text(Pattern.compile("(?i)save"));
        // Android 17.2 sometimes still gives the place a button had before the page scrolled, so that the tap lands on nothing.
        // Only a button that turns out to be somewhere else is worth another try: a tap that hit it has to work.
        for (int i = 0; i < 3; i++) {
            UiObject2 b = see(button, 15000); android.graphics.Rect at = b.getVisibleBounds(); b.click();
            if (d.wait(Until.hasObject(save), 10000)) break;
            UiObject2 now = d.findObject(button);
            if (now == null || android.graphics.Rect.intersects(at, now.getVisibleBounds())) break;
            System.out.println("the button was not at " + at + " but at " + now.getVisibleBounds());
        }
        see(save, 5000); rest(1500); shot("where-to-save");
    }

    /** A new phone: save a backup, lose everything, and get it all back from the file. */
    void backup(int[] colours) throws Exception {
        // six photos and a whole year of ticks, with the kind of words people type
        for (int i = 0; i < 5; i++) photo(i, colours[i]);
        photo(5, 0xff308080);
        org.json.JSONObject v = new Data(c).get("vis_test0"); new Data(c).put("vis_test0", v.put("name", "Mum's \"big\" trip <3 & more \u2013 \u65e5\u672c \ud83c\udfcc"));
        for (String id : new Data(c).ids()) {
            org.json.JSONObject g = new Data(c).get(id);
            if (!g.optString("k").equals("goal") || g.optString("type").equals("save")) continue;
            org.json.JSONObject days = new org.json.JSONObject();
            for (java.time.LocalDate x = java.time.LocalDate.of(java.time.LocalDate.now().getYear() - 1, 1, 1); x.getYear() < java.time.LocalDate.now().getYear(); x = x.plusDays(1)) days.put(x.toString(), new org.json.JSONObject().put(Goals.parts(g).get(0).optString("id"), 3));
            new Data(c).put("glog_" + id + "_" + (java.time.LocalDate.now().getYear() - 1), new org.json.JSONObject().put("k", "glog").put("g", id).put("d", days));
        }
        openApp(); rest(1500); tap("Back"); see("Today's check-in"); tap("Settings"); see("Appearance");
        for (int i = 0; i < 6 && !d.hasObject(By.text("Save a backup")); i++) { d.swipe(d.getDisplayWidth() / 2, d.getDisplayHeight() * 7 / 10, d.getDisplayWidth() / 2, d.getDisplayHeight() * 3 / 10, 20); rest(700); }

        // giving up must not count as a backup
        saveBackup();
        for (int i = 0; i < 3 && !d.hasObject(By.text("Save a backup")); i++) { d.pressBack(); rest(1200); }
        see("No backup yet"); assertTrue("cancelled backup got a date", new Data(c).get("settings") == null || !new Data(c).get("settings").has("bk"));
        saveBackup();
        d.findObject(By.text(Pattern.compile("(?i)save"))).click();
        see("Last backup"); shot("backup-saved");
        java.util.TreeMap<String, String> before = everything();

        d.pressHome(); rest(1000);
        for (String id : before.keySet()) new Data(c).raw(id, "");
        new Data(c).raw("settings", ""); GoalWidget.refresh(c); rest(1500); shot("widget-empty");
        openApp(); rest(1500); see("No backup yet"); shot("lost-everything");
        tap("Restore"); rest(3000); shot("choose-backup");
        see(By.textContains("goal-planner-backup"), 15000).click();
        see("Restore this backup"); shot("restore-question");
        long t = System.currentTimeMillis();
        UiObject2 yes = null; for (UiObject2 o : d.findObjects(By.text("Restore"))) yes = o; // the last one is in the question
        yes.click(); see("Backup restored"); see("Last backup"); System.out.println("restored in " + (System.currentTimeMillis() - t) + " ms");
        shot("restored");
        java.util.TreeMap<String, String> after = everything(); after.remove("settings"); before.remove("settings");
        assertEquals("other items came back", before.keySet(), after.keySet());
        for (String id : before.keySet()) assertEquals("changed on the way: " + id, before.get(id), after.get(id));
        assertEquals("", differs("restored")); desc("Gym, done");
    }
}
