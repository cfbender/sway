package app.sway.cues;

import android.app.Activity;
import android.content.Intent;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.WindowManager;

// One explicit consent grant, one virtual display. Only per-dot brightness decisions survive a frame.
final class LiveContrast extends MediaProjection.Callback {
    private final Ride ride;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Point screen = new Point();
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private long nextSample;

    LiveContrast(Ride ride) { this.ride = ride; }

    void start(Intent grant) {
        projection = ride.getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK, grant);
        if (projection == null) throw new IllegalStateException("Screen sharing unavailable");
        projection.registerCallback(this, main);
        resize();
    }

    void resize() {
        ride.getSystemService(WindowManager.class).getDefaultDisplay().getRealSize(screen);
        int w = screen.x / 6, h = screen.y / 6;
        int dpi = ride.getResources().getDisplayMetrics().densityDpi;
        ImageReader old = reader;
        reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2);
        reader.setOnImageAvailableListener(this::sample, main);
        if (display == null) {
            display = projection.createVirtualDisplay("Sway contrast", w, h, dpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, main);
            if (display == null) throw new IllegalStateException("Capture unavailable");
        } else {
            try {
                display.resize(w, h, dpi);
                display.setSurface(reader.getSurface());
            } finally {
                old.close();
            }
        }
    }

    private void sample(ImageReader source) {
        if (source != reader) return;
        try (Image frame = source.acquireLatestImage()) {
            long now = SystemClock.uptimeMillis();
            if (frame == null || now < nextSample) return;
            nextSample = now + 65;
            ride.sampleContrast(frame, screen);
        }
    }

    public void onStop() {
        if (ride.contrast == this) ride.stopContrast();
    }

    void close() {
        if (projection != null) projection.unregisterCallback(this);
        if (display != null) display.release();
        if (reader != null) reader.close();
        reader = null;
        if (projection != null) projection.stop();
    }
}
