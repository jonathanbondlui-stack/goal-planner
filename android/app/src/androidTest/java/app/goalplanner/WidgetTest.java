package app.goalplanner;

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
    UiObject2 see(String t) { return see(By.text(Pattern.compile(Pattern.quote(t) + ".*", Pattern.DOTALL)), 15000); }
    UiObject2 desc(String t) { return see(By.desc(t), 15000); }
    void openApp() { c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
    void addGoal(String name) { see(By.text(name).clickable(true), 15000).click(); see("What kind of goal"); for (int i = 0; i < 5 && !d.hasObject(By.text("Add goal")); i++) { d.swipe(d.getDisplayWidth() / 2, d.getDisplayHeight() * 7 / 10, d.getDisplayWidth() / 2, d.getDisplayHeight() * 3 / 10, 20); rest(700); } shot("new-goal"); see("Add goal").click(); rest(1500); }
    static void rest(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { throw new IllegalStateException(e); } }

    @Test public void logFromTheHomeScreen() throws Exception {
        openApp();
        see(By.textContains("What do you want from"), 60000);
        addGoal("Healthy body");
        see("Gym"); shot("app");

        see(By.text("Settings").clickable(true), 15000).click();
        see("Add the widget").click();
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
        see(By.text("Healthy body").clickable(true), 15000).click();
        see("Edit goal"); d.pressBack();
        see("Today's check-in"); shot("after-back");

        // the other direction: a change in the app reaches the widget, and back again
        see(By.text("Add a goal"), 15000).click();
        addGoal("Get better at golf");
        d.pressHome();
        desc("Get better at golf, not done").click();
        desc("Get better at golf, done"); shot("widget-two-goals");
        desc("Gym, done").click();
        desc("Gym, not done");
        openApp();
        see("0 of 4 this week"); see("1 of 3 this week"); shot("app-end");

        // a savings goal shows its progress, and the tiles follow light mode
        see(By.text("Add a goal"), 15000).click();
        addGoal("Travel overseas");
        d.pressHome();
        desc("Get better at golf, done"); rest(1500);
        UiObject2 list = d.findObject(By.res("app.goalplanner:id/list"));
        assertNotNull("widget list", list);
        for (int i = 0; i < 3 && !d.hasObject(By.text("$0 of $5,000")); i++) { list.scroll(androidx.test.uiautomator.Direction.DOWN, 0.6f); rest(800); }
        see(By.text("$0 of $5,000"), 5000); shot("widget-savings");
        d.executeShellCommand("cmd uimode night no"); rest(3000); shot("widget-light");
    }
}
