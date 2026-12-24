package app.sway.cues

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.SharedPreferences
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast

class Main : Activity() {
    private lateinit var web: WebView
    private lateinit var prefs: SharedPreferences
    private var waiting = false
    private var choosing = false

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        prefs = getSharedPreferences("ride", 0)
        web = WebView(this)
        web.setBackgroundColor(0xff101917.toInt())
        web.setOnApplyWindowInsetsListener { view, insets ->
            view.setPadding(
                insets.systemWindowInsetLeft,
                insets.systemWindowInsetTop,
                insets.systemWindowInsetRight,
                insets.systemWindowInsetBottom,
            )
            insets.consumeSystemWindowInsets()
        }
        web.settings.apply {
            allowFileAccess = false
            allowContentAccess = false
            blockNetworkLoads = true
            javaScriptEnabled = true
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true
        }
        web.addJavascriptInterface(Controls(), "RideControls")
        setContentView(web)
        web.loadUrl("file:///android_asset/index.html")
    }

    inner class Controls {
        @JavascriptInterface
        fun carName(): String? = prefs.getString("carName", "")

        @JavascriptInterface
        fun chooseCar() {
            runOnUiThread {
                if (prefs.contains("car")) {
                    val ride = Ride.active
                    if (ride != null && ride.car != null) stopService(Intent(this@Main, Ride::class.java))
                    prefs.edit().remove("car").remove("carName").remove("blocked").apply()
                    return@runOnUiThread
                }
                choosing = true
                prepare()
            }
        }

        @JavascriptInterface
        fun get(key: String?, fallback: Int): Int = prefs.getInt(key, fallback)

        @JavascriptInterface
        fun contrast() {
            runOnUiThread {
                val ride = Ride.active
                if (ride == null || ride.hidden) return@runOnUiThread
                if (ride.contrast != null) {
                    ride.stopContrast()
                    return@runOnUiThread
                }
                val manager = getSystemService(MediaProjectionManager::class.java)!!
                val prompt = if (Build.VERSION.SDK_INT >= 34) {
                    manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
                } else {
                    manager.createScreenCaptureIntent()
                }
                startActivityForResult(prompt, 3)
            }
        }

        @JavascriptInterface
        fun set(key: String?, value: Int) {
            prefs.edit().putInt(key, value).apply()
            runOnUiThread { Ride.active?.update() }
        }

        @JavascriptInterface
        fun toggle() {
            runOnUiThread {
                if (Ride.active != null) {
                    stopService(Intent(this@Main, Ride::class.java))
                } else {
                    choosing = false
                    prepare()
                }
            }
        }
    }

    protected override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        super.onActivityResult(code, result, data)
        val ride = Ride.active
        if (code == 3 && result == RESULT_OK && data != null && ride != null && !ride.hidden) {
            ride.startContrast(data)
        }
    }

    private fun prepare() {
        if (!Settings.canDrawOverlays(this)) {
            waiting = true
            Toast.makeText(
                this,
                "Select Sway, allow display over other apps, then return here.",
                Toast.LENGTH_LONG,
            ).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        } else if (Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean("asked", false)) {
            prefs.edit().putBoolean("asked", true).apply()
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        } else if (choosing) {
            if (Car.permitted(this)) pickCar()
            else requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 2)
        } else {
            startForegroundService(Intent(this, Ride::class.java))
        }
    }

    private fun pickCar() {
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        val devices = try {
            adapter?.takeIf { it.isEnabled }?.bondedDevices.orEmpty().map { device ->
                device.address to (device.name ?: device.address)
            }
        } catch (_: SecurityException) {
            // Nearby devices access can be revoked while the picker opens.
            showBluetoothPermissionHint()
            return
        }
        if (devices.isEmpty()) {
            Toast.makeText(
                this,
                "Turn on Bluetooth and pair your car in Android settings first.",
                Toast.LENGTH_LONG,
            ).show()
            return
        }
        val names = devices.map { it.second }.toTypedArray()
        AlertDialog.Builder(this).setTitle("Choose your paired car")
            .setItems(names) { _, index ->
                val (address, name) = devices[index]
                prefs.edit().putString("car", address).putString("carName", name).apply()
            }
            .setNegativeButton("Cancel", null).show()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, permissions, results)
        if (code == 1 && Settings.canDrawOverlays(this)) prepare()
        if (code == 2) {
            if (Car.permitted(this)) pickCar() else showBluetoothPermissionHint()
        }
    }

    private fun showBluetoothPermissionHint() {
        Toast.makeText(this, "Allow Nearby devices in Sway settings to choose a car.", Toast.LENGTH_LONG).show()
    }

    private val sync = object : Runnable {
        override fun run() {
            val ride = Ride.active
            web.evaluateJavascript(
                "window.showRide && showRide(${ride != null},${ride?.hidden == true},${ride?.contrast != null})",
                null,
            )
            web.postDelayed(this, 500)
        }
    }

    protected override fun onResume() {
        super.onResume()
        if (waiting && Settings.canDrawOverlays(this)) prepare()
        waiting = false
        if (prefs.getBoolean("blocked", false)) {
            prefs.edit().remove("blocked").apply()
            Toast.makeText(
                this,
                "Android blocked automatic start. Start your ride manually.",
                Toast.LENGTH_LONG,
            ).show()
        }
        web.post(sync)
    }

    protected override fun onPause() {
        web.removeCallbacks(sync)
        super.onPause()
    }
}
