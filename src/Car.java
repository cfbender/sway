package app.sway.cues;

import android.bluetooth.BluetoothDevice;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;

public final class Car extends BroadcastReceiver {
    static boolean permitted(Context context) {
        return Build.VERSION.SDK_INT < 31 || context.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT)
                == PackageManager.PERMISSION_GRANTED;
    }

    public void onReceive(Context context, Intent event) {
        boolean connected = BluetoothDevice.ACTION_ACL_CONNECTED.equals(event.getAction());
        if (!connected && !BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(event.getAction())) return;
        String selected = context.getSharedPreferences("ride", 0).getString("car", null);
        if (selected == null || !permitted(context)) return;
        BluetoothDevice device = event.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
        if (device == null || !selected.equals(device.getAddress())) return;
        Intent ride = new Intent(context, Ride.class);
        if (!connected) {
            if (Ride.active != null && selected.equals(Ride.active.car)) context.stopService(ride);
        } else if (Ride.active == null && Settings.canDrawOverlays(context)) {
            try {
                context.startForegroundService(ride.putExtra("car", selected));
            } catch (IllegalStateException blocked) {
                // Some phones restrict background starts even on Bluetooth broadcasts.
                context.getSharedPreferences("ride", 0).edit().putBoolean("blocked", true).apply();
            }
        }
    }
}
