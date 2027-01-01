package app.goalplanner;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/** Shows the goal planner page and keeps its saved data where the widget can reach it. */
public class MainActivity extends Activity {
    static final String HOME = "https://jonathanbondlui-stack.github.io/goal-planner/", VISION = "app.goalplanner.VISION";
    private WebView web;
    private Data data;
    private ValueCallback<Uri[]> picked;
    private boolean vision;
    private String saved; // how saving a backup went, told to the page once it is awake again

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        data = new Data(this);
        web = new WebView(this);
        web.setBackgroundColor(getColor(R.color.bar));
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.addJavascriptInterface(new Bridge(), "GoalWidget");
        web.setWebViewClient(new WebViewClient() {
            // only the planner itself may run in here, because it can reach the saved goals
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (r.getUrl().toString().startsWith(HOME)) return false;
                if ("https".equals(r.getUrl().getScheme())) open(new Intent(Intent.ACTION_VIEW, r.getUrl()));
                return true;
            }
            // Android may stop the page to free memory; start again rather than let the app close
            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) { recreate(); return true; }
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (r.isForMainFrame()) v.loadDataWithBaseURL(null, "<meta name=viewport content='width=device-width'><body style='font:18px sans-serif;padding:30vh 24px;text-align:center;color:#888'>Connect to the internet and open the app again.<br>It works offline after the first time.", "text/html", "utf-8", null);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (picked != null) picked.onReceiveValue(null);
                picked = cb;
                try { startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(p.getAcceptTypes().length == 1 && "image/*".equals(p.getAcceptTypes()[0]) ? "image/*" : "*/*"), 1); }
                catch (ActivityNotFoundException e) { picked = null; return false; }
                return true;
            }
        });
        setContentView(web);
        web.loadUrl(HOME + (b == null && VISION.equals(getIntent().getAction()) ? "#vision" : ""));
    }

    private void open(Intent i) { try { startActivity(i); } catch (ActivityNotFoundException ignored) { } }

    /** The backup waits here while the person chooses where to put it. */
    private File waiting() { return new File(getCacheDir(), "backup.txt"); }

    @Override protected void onActivityResult(int code, int result, Intent i) {
        if (code == 2) {
            if (result != RESULT_OK || i == null || i.getData() == null) saved = "cancelled";
            else try (java.io.InputStream in = new java.io.FileInputStream(waiting()); java.io.OutputStream o = getContentResolver().openOutputStream(i.getData(), "w")) {
                byte[] b = new byte[8192];
                for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
                o.flush();
                saved = "saved";
            } catch (IOException | RuntimeException e) { saved = "failed"; }
            waiting().delete();
            return;
        }
        if (picked != null) picked.onReceiveValue(result == RESULT_OK && i != null && i.getData() != null ? new Uri[]{i.getData()} : null);
        picked = null;
    }

    // the page sleeps while hidden, then picks up whatever was ticked on the widget
    @Override protected void onPause() { super.onPause(); web.onPause(); web.pauseTimers(); }
    @Override protected void onResume() {
        super.onResume(); web.resumeTimers(); web.onResume();
        web.evaluateJavascript("window.goalSync&&goalSync()", null);
        if (vision) web.evaluateJavascript("window.goalOpen&&goalOpen()", null);
        vision = false;
        if (saved != null) web.evaluateJavascript("window.goalSaved&&goalSaved('" + saved + "')", null);
        saved = null;
    }
    // the photos on the widget open the vision board
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); vision = VISION.equals(i.getAction()); }
    @Override protected void onDestroy() { web.destroy(); super.onDestroy(); }
    @Override public void onBackPressed() { if (web.canGoBack()) web.goBack(); else super.onBackPressed(); }

    private final class Bridge {
        @JavascriptInterface public String load() { return data.all(); }

        @JavascriptInterface public void put(String id, String v) { data.raw(id, v); if (id.startsWith("vis_")) GoalWidget.photos(MainActivity.this); else if (!id.equals("timer")) GoalWidget.rows(MainActivity.this); }

        /** Lets the page say when a newer app is needed. */
        @JavascriptInterface public int version() {
            try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode; } catch (android.content.pm.PackageManager.NameNotFoundException e) { return 0; }
        }

        @JavascriptInterface public boolean pin() {
            AppWidgetManager m = getSystemService(AppWidgetManager.class);
            return m.isRequestPinAppWidgetSupported() && m.requestPinAppWidget(new ComponentName(MainActivity.this, GoalWidget.class), null, null);
        }

        /** Asks where to keep a backup, such as Google Drive or Downloads, and puts it there. */
        @JavascriptInterface public void save(String name, String base64) {
            try (FileOutputStream o = new FileOutputStream(waiting())) { o.write(Base64.decode(base64, Base64.DEFAULT)); } catch (IOException e) { runOnUiThread(() -> web.evaluateJavascript("goalSaved('failed')", null)); return; }
            Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_TITLE, name);
            runOnUiThread(() -> { try { startActivityForResult(i, 2); } catch (ActivityNotFoundException e) { web.evaluateJavascript("goalSaved('failed')", null); } });
        }

        @JavascriptInterface public void share(String name, String type, String base64) {
            File dir = new File(getCacheDir(), "share"), f = new File(dir, new File(name).getName());
            dir.mkdirs();
            try (FileOutputStream o = new FileOutputStream(f)) { o.write(Base64.decode(base64, Base64.DEFAULT)); } catch (IOException e) { return; }
            Uri u = FileProvider.getUriForFile(MainActivity.this, "app.goalplanner.files", f);
            Intent i = type.equals("text/calendar") ? new Intent(Intent.ACTION_VIEW).setDataAndType(u, type) : new Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, u);
            if (i.getClipData() == null) i.setClipData(android.content.ClipData.newRawUri(name, u));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            runOnUiThread(() -> open(Intent.createChooser(i, null)));
        }
    }
}
