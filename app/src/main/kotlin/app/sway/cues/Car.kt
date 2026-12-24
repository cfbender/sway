package app.sway.cues

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings

class Car : BroadcastReceiver() {
    override fun onReceive(context: Context, event: Intent) {
        val connected = event.action == BluetoothDevice.ACTION_ACL_CONNECTED
        if (!connected && event.action != BluetoothDevice.ACTION_ACL_DISCONNECTED) return
        val selected = context.getSharedPreferences("ride", 0).getString("car", null)
        if (selected == null || !permitted(context)) return
        val device = event.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
        if (device == null || selected != device.address) return
        val ride = Intent(context, Ride::class.java)
        if (!connected) {
            val active = Ride.active
            if (active != null && selected == active.car) context.stopService(ride)
        } else if (Ride.active == null && Settings.canDrawOverlays(context)) {
            try {
                context.startForegroundService(ride.putExtra("car", selected))
            } catch (blocked: IllegalStateException) {
                // Some phones restrict background starts even on Bluetooth broadcasts.
                context.getSharedPreferences("ride", 0).edit().putBoolean("blocked", true).apply()
            }
        }
    }

    companion object {
        fun permitted(context: Context): Boolean =
            Build.VERSION.SDK_INT < 31 ||
                context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    }
}
