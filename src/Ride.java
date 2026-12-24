package app.sway.cues;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.hardware.*;
import android.os.*;
import android.view.*;
import android.widget.Toast;
import static android.hardware.Sensor.*;
import static android.view.WindowManager.LayoutParams.*;

public class Ride extends Service implements SensorEventListener {
    static Ride active;
    private final Motion motion = new Motion();
    private SensorManager sensors;
    private WindowManager windows;
    private final Dots[] edges = new Dots[2];
    boolean hidden;
    String car;
    private float gx, gy, gz, radius;
    private double spin;
    private long last;
    private int rotation = -1;

    public IBinder onBind(Intent intent) { return null; }

    public int onStartCommand(Intent intent, int flags, int id) {
        if ("stop".equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (active != null) {
            if ("visibility".equals(intent.getAction())) {
                hidden = !hidden;
                for (Dots edge : edges) edge.setVisibility(hidden ? View.GONE : View.VISIBLE);
                notifyRide();
            }
            return START_NOT_STICKY;
        }
        car = intent.getStringExtra("car");
        NotificationManager notifications = getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel("ride", "Motion cues", NotificationManager.IMPORTANCE_LOW));
        notifyRide();
        sensors = getSystemService(SensorManager.class);
        windows = getSystemService(WindowManager.class);
        if (!listen(TYPE_GRAVITY) || !listen(TYPE_LINEAR_ACCELERATION)) {
            fail("This phone needs gravity and linear acceleration sensors.");
            return START_NOT_STICKY;
        }
        listen(TYPE_GYROSCOPE);
        update();
        int width = Math.round(64 * getResources().getDisplayMetrics().density);
        // Android 12+ blocks touches through overly opaque overlay windows.
        float opacity = Build.VERSION.SDK_INT >= 31 ? Math.min(0.79f,
                getSystemService(android.hardware.input.InputManager.class).getMaximumObscuringOpacityForTouch()) : 0.79f;
        try {
            for (int i = 0; i < edges.length; i++) {
                Dots dots = new Dots(i == 0);
                WindowManager.LayoutParams params = new WindowManager.LayoutParams(width, MATCH_PARENT, TYPE_APPLICATION_OVERLAY,
                        FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT);
                params.alpha = opacity;
                params.gravity = (i == 0 ? Gravity.LEFT : Gravity.RIGHT) | Gravity.TOP;
                windows.addView(dots, params);
                edges[i] = dots;
            }
            active = this;
        } catch (WindowManager.BadTokenException | SecurityException e) {
            fail("Allow Sway to display over other apps, then try again.");
        }
        return START_NOT_STICKY;
    }

    private void notifyRide() {
        PendingIntent stop = PendingIntent.getService(this, 0, new Intent(this, Ride.class).setAction("stop"), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent visibility = PendingIntent.getService(this, 0, new Intent(this, Ride.class).setAction("visibility"), PendingIntent.FLAG_IMMUTABLE);
        startForeground(1, new Notification.Builder(this, "ride")
                .setSmallIcon(android.R.drawable.ic_menu_compass).setContentTitle(hidden ? "Sway is hidden" : "Sway is on")
                .setContentText(hidden ? "Show dots to resume motion cues" : "Hide dots if an app blocks taps").setOngoing(true)
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, Main.class), PendingIntent.FLAG_IMMUTABLE))
                .addAction(new Notification.Action.Builder(null, hidden ? "Show dots" : "Hide dots", visibility).build())
                .addAction(new Notification.Action.Builder(null, "Stop ride", stop).build()).build());
    }

    private void fail(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        stopSelf();
    }

    void update() {
        SharedPreferences prefs = getSharedPreferences("ride", 0);
        motion.sensitivity = prefs.getInt("response", 1);
        radius = (4 + prefs.getInt("size", 1) * 1.5f) * getResources().getDisplayMetrics().density;
        for (Dots edge : edges) if (edge != null) edge.invalidate();
    }

    private boolean listen(int type) {
        Sensor sensor = sensors.getDefaultSensor(type);
        return sensor != null && sensors.registerListener(this, sensor, 20000);
    }

    public void onDestroy() {
        active = null;
        if (sensors != null) sensors.unregisterListener(this);
        for (Dots edge : edges) if (edge != null) windows.removeView(edge);
        super.onDestroy();
    }

    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    public void onSensorChanged(SensorEvent event) {
        if (active != this) return;
        float[] v = event.values;
        switch (event.sensor.getType()) {
            case TYPE_GRAVITY: gx = v[0]; gy = v[1]; gz = v[2]; return;
            case TYPE_GYROSCOPE: spin = Math.hypot(v[0], Math.hypot(v[1], v[2])); return;
        }
        int r = windows.getDefaultDisplay().getRotation();
        double dt = (event.timestamp - last) * 1e-9;
        last = event.timestamp;
        if (r != rotation || dt > 0.5) {
            rotation = r;
            motion.reset();
            for (Dots edge : edges) edge.invalidate();
            return;
        }
        double x = motion.x, y = motion.y;
        switch (r) {
            case Surface.ROTATION_90: motion.sample(dt, -v[1], v[0], v[2], -gy, gx, gz, spin); break;
            case Surface.ROTATION_180: motion.sample(dt, -v[0], -v[1], v[2], -gx, -gy, gz, spin); break;
            case Surface.ROTATION_270: motion.sample(dt, v[1], -v[0], v[2], gy, -gx, gz, spin); break;
            default: motion.sample(dt, v[0], v[1], v[2], gx, gy, gz, spin);
        }
        if (!hidden && Math.abs(x - motion.x) + Math.abs(y - motion.y) > 0.00001) {
            for (Dots edge : edges) edge.postInvalidateOnAnimation();
        }
    }

    private class Dots extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final boolean left;
        Dots(boolean left) { super(Ride.this); this.left = left; }

        protected void onDraw(Canvas canvas) {
            float dp = getResources().getDisplayMetrics().density;
            Bubbles.draw(left ? motion.x : -motion.x, motion.y, (inset, height, scale) -> {
                float x = (float) (getWidth() * (left ? inset : 1 - inset));
                float y = (float) (getHeight() * height);
                paint.setColor(0xdfffffff);
                canvas.drawCircle(x, y, (radius + dp) * (float) scale, paint);
                paint.setColor(0xff111719);
                canvas.drawCircle(x, y, radius * (float) scale, paint);
            });
        }
    }
}
