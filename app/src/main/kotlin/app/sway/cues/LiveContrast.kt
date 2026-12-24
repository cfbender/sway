package app.sway.cues

import android.app.Activity
import android.content.Intent
import android.graphics.PixelFormat
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager

// One explicit consent grant, one virtual display. Only per-dot brightness decisions survive a frame.
class LiveContrast(private val ride: Ride) : MediaProjection.Callback() {
    private val main = Handler(Looper.getMainLooper())
    private val screen = Point()
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private var nextSample = 0L

    fun start(grant: Intent) {
        projection = ride.getSystemService(MediaProjectionManager::class.java)!!
            .getMediaProjection(Activity.RESULT_OK, grant)
        checkNotNull(projection) { "Screen sharing unavailable" }.registerCallback(this, main)
        resize()
    }

    fun resize() {
        ride.getSystemService(WindowManager::class.java)!!.defaultDisplay.getRealSize(screen)
        val w = screen.x / 6
        val h = screen.y / 6
        val dpi = ride.resources.displayMetrics.densityDpi
        val old = reader
        val next = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
        reader = next
        next.setOnImageAvailableListener(::sample, main)
        val current = display
        if (current == null) {
            display = checkNotNull(projection).createVirtualDisplay(
                "Sway contrast", w, h, dpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                next.surface, null, main
            )
            checkNotNull(display) { "Capture unavailable" }
        } else {
            try {
                current.resize(w, h, dpi)
                current.surface = next.surface
            } finally {
                old?.close()
            }
        }
    }

    private fun sample(source: ImageReader) {
        if (source !== reader) return
        source.acquireLatestImage().use { frame ->
            val now = SystemClock.uptimeMillis()
            if (frame == null || now < nextSample) return
            nextSample = now + 65
            ride.sampleContrast(frame, screen)
        }
    }

    override fun onStop() {
        if (ride.contrast === this) ride.stopContrast()
    }

    fun close() {
        projection?.unregisterCallback(this)
        display?.release()
        reader?.close()
        reader = null
        projection?.stop()
    }
}
