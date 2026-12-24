package app.sway.cues;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.webkit.*;
import android.widget.Toast;

public class Main extends Activity {
    private WebView web;
    private SharedPreferences prefs;
    private boolean waiting;

    public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("ride", 0);
        web = new WebView(this);
        web.setBackgroundColor(0xff101917);
        web.setOnApplyWindowInsetsListener((view, insets) -> {
            view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.getSettings().setBlockNetworkLoads(true);
        web.getSettings().setJavaScriptEnabled(true);
        web.setWebViewClient(new WebViewClient() {
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) { return true; }
        });
        web.addJavascriptInterface(new Controls(), "RideControls");
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    public final class Controls {
        @JavascriptInterface public int get(String key) { return prefs.getInt(key, 1); }
        @JavascriptInterface public void set(String key, int value) {
            prefs.edit().putInt(key, value).apply();
            runOnUiThread(() -> { if (Ride.active != null) Ride.active.update(); });
        }
        @JavascriptInterface public void toggle() {
            runOnUiThread(() -> {
                if (Ride.active != null) stopService(new Intent(Main.this, Ride.class));
                else if (!Settings.canDrawOverlays(Main.this)) {
                    waiting = true;
                    Toast.makeText(Main.this, "Select Sway, allow display over other apps, then return here.", Toast.LENGTH_LONG).show();
                    startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
                } else startRide();
            });
        }
    }

    private void startRide() {
        if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("asked", false)) {
            prefs.edit().putBoolean("asked", true).apply();
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
        } else startForegroundService(new Intent(this, Ride.class));
    }

    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code == 1 && Settings.canDrawOverlays(this)) startRide();
    }

    private final Runnable sync = new Runnable() {
        public void run() {
            web.evaluateJavascript("window.showRide && showRide(" + (Ride.active != null) + ")", null);
            web.postDelayed(this, 500);
        }
    };

    protected void onResume() {
        super.onResume();
        if (waiting && Settings.canDrawOverlays(this)) startRide();
        waiting = false;
        web.post(sync);
    }

    protected void onPause() {
        web.removeCallbacks(sync);
        super.onPause();
    }
}
