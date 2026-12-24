package app.sway.cues;

import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.*;
import android.media.projection.MediaProjectionConfig;
import android.media.projection.MediaProjectionManager;
import java.util.ArrayList;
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
    private boolean choosing;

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
        @JavascriptInterface public String carName() { return prefs.getString("carName", ""); }
        @JavascriptInterface public void chooseCar() {
            runOnUiThread(() -> {
                if (prefs.contains("car")) {
                    if (Ride.active != null && Ride.active.car != null) stopService(new Intent(Main.this, Ride.class));
                    prefs.edit().remove("car").remove("carName").remove("blocked").apply();
                    return;
                }
                choosing = true;
                prepare();
            });
        }
        @JavascriptInterface public int get(String key, int fallback) { return prefs.getInt(key, fallback); }
        @JavascriptInterface public void contrast() {
            runOnUiThread(() -> {
                Ride ride = Ride.active;
                if (ride == null || ride.hidden) return;
                if (ride.contrast != null) {
                    ride.stopContrast();
                    return;
                }
                MediaProjectionManager manager = getSystemService(MediaProjectionManager.class);
                Intent prompt = Build.VERSION.SDK_INT >= 34
                        ? manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
                        : manager.createScreenCaptureIntent();
                startActivityForResult(prompt, 3);
            });
        }
        @JavascriptInterface public void set(String key, int value) {
            prefs.edit().putInt(key, value).apply();
            runOnUiThread(() -> { if (Ride.active != null) Ride.active.update(); });
        }
        @JavascriptInterface public void toggle() {
            runOnUiThread(() -> {
                if (Ride.active != null) stopService(new Intent(Main.this, Ride.class));
                else { choosing = false; prepare(); }
            });
        }
    }

    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == 3 && result == RESULT_OK && data != null && Ride.active != null && !Ride.active.hidden)
            Ride.active.startContrast(data);
    }

    private void prepare() {
        if (!Settings.canDrawOverlays(this)) {
            waiting = true;
            Toast.makeText(this, "Select Sway, allow display over other apps, then return here.", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        } else if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("asked", false)) {
            prefs.edit().putBoolean("asked", true).apply();
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
        } else if (choosing) {
            if (Car.permitted(this)) pickCar();
            else requestPermissions(new String[]{android.Manifest.permission.BLUETOOTH_CONNECT}, 2);
        } else startForegroundService(new Intent(this, Ride.class));
    }

    private void pickCar() {
        BluetoothAdapter adapter = getSystemService(BluetoothManager.class).getAdapter();
        if (adapter == null || !adapter.isEnabled() || adapter.getBondedDevices().isEmpty()) {
            Toast.makeText(this, "Turn on Bluetooth and pair your car in Android settings first.", Toast.LENGTH_LONG).show();
            return;
        }
        ArrayList<BluetoothDevice> devices = new ArrayList<>(adapter.getBondedDevices());
        String[] names = new String[devices.size()];
        for (int i = 0; i < names.length; i++) {
            BluetoothDevice device = devices.get(i);
            names[i] = device.getName() == null ? device.getAddress() : device.getName();
        }
        new AlertDialog.Builder(this).setTitle("Choose your paired car")
                .setItems(names, (dialog, index) -> prefs.edit().putString("car", devices.get(index).getAddress())
                        .putString("carName", names[index]).apply())
                .setNegativeButton("Cancel", null).show();
    }

    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code == 1 && Settings.canDrawOverlays(this)) prepare();
        if (code == 2) {
            if (Car.permitted(this)) pickCar();
            else Toast.makeText(this, "Allow Nearby devices in Sway settings to choose a car.", Toast.LENGTH_LONG).show();
        }
    }

    private final Runnable sync = new Runnable() {
        public void run() {
            web.evaluateJavascript("window.showRide && showRide(" + (Ride.active != null) + "," +
                    (Ride.active != null && Ride.active.hidden) + "," + (Ride.active != null && Ride.active.contrast != null) + ")", null);
            web.postDelayed(this, 500);
        }
    };

    protected void onResume() {
        super.onResume();
        if (waiting && Settings.canDrawOverlays(this)) prepare();
        waiting = false;
        if (prefs.getBoolean("blocked", false)) {
            prefs.edit().remove("blocked").apply();
            Toast.makeText(this, "Android blocked automatic start. Start your ride manually.", Toast.LENGTH_LONG).show();
        }
        web.post(sync);
    }

    protected void onPause() {
        web.removeCallbacks(sync);
        super.onPause();
    }
}
