package app.sway.cues;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.hardware.*;
import android.media.Image;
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
    private int color, opacity;
    LiveContrast contrast;
    private final Bubbles flow = new Bubbles();
    private long lastFrame;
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
                if (hidden && contrast != null) stopContrast();
                else notifyRide();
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
        Notification notification = new Notification.Builder(this, "ride")
                .setSmallIcon(android.R.drawable.ic_menu_compass).setContentTitle(hidden ? "Sway is hidden" : "Sway is on")
                .setContentText(contrast != null ? "Live contrast · Hide dots to stop screen sharing" :
                        hidden ? "Show dots to resume motion cues" : "Hide dots if an app blocks taps").setOngoing(true)
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, Main.class), PendingIntent.FLAG_IMMUTABLE))
                .addAction(new Notification.Action.Builder(null, hidden ? "Show dots" : "Hide dots", visibility).build())
                .addAction(new Notification.Action.Builder(null, "Stop ride", stop).build()).build();
        if (Build.VERSION.SDK_INT >= 29) {
            int type = Build.VERSION.SDK_INT >= 34 ? ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE : 0;
            if (contrast != null) type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
            startForeground(1, notification, type);
        } else startForeground(1, notification);
    }

    void startContrast(Intent grant) {
        if (contrast != null) return;
        contrast = new LiveContrast(this);
        try {
            notifyRide();
            contrast.start(grant);
        } catch (SecurityException | IllegalStateException unavailable) {
            stopContrast();
            Toast.makeText(this, "Live contrast unavailable. Using your dot color.", Toast.LENGTH_LONG).show();
        }
    }

    void stopContrast() {
        contrast.close();
        contrast = null;
        notifyRide();
        for (Dots edge : edges) edge.invalidate();
    }

    void sampleContrast(Image frame, Point screen) {
        for (Dots edge : edges) edge.sample(frame, screen);
    }

    private void fail(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        stopSelf();
    }

    void update() {
        SharedPreferences prefs = getSharedPreferences("ride", 0);
        motion.sensitivity = prefs.getInt("sensitivity", 50 * prefs.getInt("response", 1)) / 50.;
        color = 0xff000000 | prefs.getInt("color", 0x111719);
        opacity = Math.round(2.55f * prefs.getInt("opacity", 100));
        radius = (4 + prefs.getInt("size", 1) * 1.5f) * getResources().getDisplayMetrics().density;
        for (Dots edge : edges) if (edge != null) edge.invalidate();
    }

    private boolean listen(int type) {
        Sensor sensor = sensors.getDefaultSensor(type);
        return sensor != null && sensors.registerListener(this, sensor, 20000);
    }

    public void onDestroy() {
        active = null;
        if (contrast != null) contrast.close();
        contrast = null;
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
            if (r != rotation && contrast != null) {
                try {
                    contrast.resize();
                } catch (SecurityException | IllegalStateException ended) {
                    stopContrast();
                }
            }
            rotation = r;
            motion.reset();
            flow.reset();
            for (Dots edge : edges) edge.invalidate();
            return;
        }
        switch (r) {
            case Surface.ROTATION_90: motion.sample(dt, -v[1], v[0], v[2], -gy, gx, gz, spin); break;
            case Surface.ROTATION_180: motion.sample(dt, -v[0], -v[1], v[2], -gx, -gy, gz, spin); break;
            case Surface.ROTATION_270: motion.sample(dt, v[1], -v[0], v[2], gy, -gx, gz, spin); break;
            default: motion.sample(dt, v[0], v[1], v[2], gx, gy, gz, spin);
        }
        if (!hidden && Math.hypot(motion.x, motion.y) > .015) {
            for (Dots edge : edges) edge.postInvalidateOnAnimation();
        }
    }

    private class Dots extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final boolean left;
        final int[] origin = new int[2];
        final float[] xs = new float[Bubbles.COUNT], ys = new float[Bubbles.COUNT];
        final boolean[] light = new boolean[Bubbles.COUNT];
        int index;
        Dots(boolean left) { super(Ride.this); this.left = left; }

        void sample(Image frame, Point screen) {
            getLocationOnScreen(origin);
            Image.Plane plane = frame.getPlanes()[0];
            float sx = (float) frame.getWidth() / screen.x, sy = (float) frame.getHeight() / screen.y;
            boolean changed = false;
            for (int i = 0; i < index; i++) {
                boolean next = Contrast.light(plane.getBuffer(), frame.getWidth(), frame.getHeight(),
                        plane.getRowStride(), plane.getPixelStride(), Math.round((origin[0] + xs[i]) * sx),
                        Math.round((origin[1] + ys[i]) * sy), (int) (radius * sx) + 2, light[i]);
                changed |= next != light[i];
                light[i] = next;
            }
            if (changed) postInvalidateOnAnimation();
        }

        protected void onDraw(Canvas canvas) {
            float dp = getResources().getDisplayMetrics().density;
            long now = getDrawingTime();
            if (now > lastFrame) {
                flow.advance(Math.min(.05, (now - lastFrame) / 1000.), motion.x, motion.y);
                lastFrame = now;
            }
            index = 0;
            flow.draw(left, (inset, height, scale, alpha) -> {
                int slot = index++;
                float x = xs[slot] = (float) (getWidth() * (left ? inset : 1 - inset));
                float y = ys[slot] = (float) (getHeight() * height);
                if (alpha * scale < .005) return;
                int fill = contrast == null ? color : (light[slot] ? 0xff111719 : Color.WHITE);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp * (float) scale);
                paint.setColor(Color.luminance(fill) > .4f ? Color.BLACK : Color.WHITE);
                paint.setAlpha((int) (opacity * alpha * (contrast == null ? .8 : .26)));
                canvas.drawCircle(x, y, (radius + dp / 2) * (float) scale, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(fill);
                paint.setAlpha((int) (opacity * alpha));
                canvas.drawCircle(x, y, radius * (float) scale, paint);
            });
            if (flow.strength > 0) postInvalidateOnAnimation();
        }
    }
}
