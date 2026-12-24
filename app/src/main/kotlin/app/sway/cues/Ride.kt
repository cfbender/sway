package app.sway.cues

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Point
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.input.InputManager
import android.media.Image
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.view.Gravity
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
import android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
import android.view.WindowManager.LayoutParams.MATCH_PARENT
import android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
import android.widget.Toast

class Ride : Service(), SensorEventListener {
    companion object {
        var active: Ride? = null
            private set
    }

    private val motion = Motion()
    private var sensors: SensorManager? = null
    private lateinit var windows: WindowManager
    private val edges = ArrayList<Dots>(2)
    var hidden = false
        private set
    var car: String? = null
        private set
    private var gx = 0f
    private var gy = 0f
    private var gz = 0f
    private var radius = 0f
    private var color = 0
    private var opacity = 0
    var contrast: LiveContrast? = null
        private set
    private val flow = Bubbles()
    private var lastFrame = 0L
    private var spin = 0.0
    private var last = 0L
    private var rotation = -1

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, id: Int): Int {
        if (intent == null || intent.action == "stop") {
            stopSelf()
            return START_NOT_STICKY
        }
        if (active != null) {
            if (intent.action == "visibility") {
                hidden = !hidden
                for (edge in edges) edge.visibility = if (hidden) View.GONE else View.VISIBLE
                if (hidden && contrast != null) stopContrast() else notifyRide()
            }
            return START_NOT_STICKY
        }
        car = intent.getStringExtra("car")
        val notifications = getSystemService(NotificationManager::class.java)!!
        notifications.createNotificationChannel(
            NotificationChannel("ride", "Motion cues", NotificationManager.IMPORTANCE_LOW)
        )
        notifyRide()
        sensors = getSystemService(SensorManager::class.java)
        windows = getSystemService(WindowManager::class.java)!!
        if (!listen(Sensor.TYPE_GRAVITY) || !listen(Sensor.TYPE_LINEAR_ACCELERATION)) {
            fail("This phone needs gravity and linear acceleration sensors.")
            return START_NOT_STICKY
        }
        listen(Sensor.TYPE_GYROSCOPE)
        update()
        val width = Math.round(64 * resources.displayMetrics.density)
        // Android 12+ blocks touches through overly opaque overlay windows.
        val opacity = if (Build.VERSION.SDK_INT >= 31) {
            minOf(0.79f, getSystemService(InputManager::class.java)!!.maximumObscuringOpacityForTouch)
        } else {
            0.79f
        }
        try {
            for (gravity in intArrayOf(Gravity.LEFT, Gravity.RIGHT)) {
                val dots = Dots(gravity == Gravity.LEFT)
                val params = WindowManager.LayoutParams(
                    width, MATCH_PARENT, TYPE_APPLICATION_OVERLAY,
                    FLAG_NOT_FOCUSABLE or FLAG_NOT_TOUCHABLE, PixelFormat.TRANSLUCENT
                )
                params.alpha = opacity
                params.gravity = gravity or Gravity.TOP
                windows.addView(dots, params)
                edges.add(dots)
            }
            active = this
        } catch (e: WindowManager.BadTokenException) {
            fail("Allow Sway to display over other apps, then try again.")
        } catch (e: SecurityException) {
            fail("Allow Sway to display over other apps, then try again.")
        }
        return START_NOT_STICKY
    }

    private fun notifyRide() {
        val stop = PendingIntent.getService(
            this, 0, Intent(this, Ride::class.java).setAction("stop"), PendingIntent.FLAG_IMMUTABLE
        )
        val visibility = PendingIntent.getService(
            this, 0, Intent(this, Ride::class.java).setAction("visibility"), PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, "ride")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle(if (hidden) "Sway is hidden" else "Sway is on")
            .setContentText(
                when {
                    contrast != null -> "Live contrast · Hide dots to stop screen sharing"
                    hidden -> "Show dots to resume motion cues"
                    else -> "Hide dots if an app blocks taps"
                }
            )
            .setOngoing(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    this, 0, Intent(this, Main::class.java), PendingIntent.FLAG_IMMUTABLE
                )
            )
            .addAction(
                Notification.Action.Builder(null, if (hidden) "Show dots" else "Hide dots", visibility).build()
            )
            .addAction(Notification.Action.Builder(null, "Stop ride", stop).build())
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            var type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
            if (contrast != null) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            startForeground(1, notification, type)
        } else {
            startForeground(1, notification)
        }
    }

    fun startContrast(grant: Intent) {
        if (contrast != null) return
        val session = LiveContrast(this)
        contrast = session
        try {
            notifyRide()
            session.start(grant)
        } catch (unavailable: SecurityException) {
            stopContrast()
            Toast.makeText(this, "Live contrast unavailable. Using your dot color.", Toast.LENGTH_LONG).show()
        } catch (unavailable: IllegalStateException) {
            stopContrast()
            Toast.makeText(this, "Live contrast unavailable. Using your dot color.", Toast.LENGTH_LONG).show()
        }
    }

    fun stopContrast() {
        contrast?.close() ?: return
        contrast = null
        notifyRide()
        for (edge in edges) edge.invalidate()
    }

    fun sampleContrast(frame: Image, screen: Point) {
        for (edge in edges) edge.sample(frame, screen)
    }

    private fun fail(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        stopSelf()
    }

    fun update() {
        val prefs = getSharedPreferences("ride", 0)
        motion.sensitivity = prefs.getInt("sensitivity", 50 * prefs.getInt("response", 1)) / 50.0
        color = 0xff000000.toInt() or prefs.getInt("color", 0x111719)
        opacity = Math.round(2.55f * prefs.getInt("opacity", 100))
        radius = (4 + prefs.getInt("size", 1) * 1.5f) * resources.displayMetrics.density
        for (edge in edges) edge.invalidate()
    }

    private fun listen(type: Int): Boolean {
        val manager = sensors ?: return false
        val sensor = manager.getDefaultSensor(type) ?: return false
        return manager.registerListener(this, sensor, 20_000)
    }

    override fun onDestroy() {
        active = null
        contrast?.close()
        contrast = null
        sensors?.unregisterListener(this)
        for (edge in edges) windows.removeView(edge)
        super.onDestroy()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onSensorChanged(event: SensorEvent) {
        if (active !== this) return
        val v = event.values
        when (event.sensor.type) {
            Sensor.TYPE_GRAVITY -> {
                gx = v[0]
                gy = v[1]
                gz = v[2]
                return
            }
            Sensor.TYPE_GYROSCOPE -> {
                spin = Math.hypot(v[0].toDouble(), Math.hypot(v[1].toDouble(), v[2].toDouble()))
                return
            }
        }
        val r = windows.defaultDisplay.rotation
        val dt = (event.timestamp - last) * 1e-9
        last = event.timestamp
        if (r != rotation || dt > 0.5) {
            if (r != rotation) {
                try {
                    contrast?.resize()
                } catch (ended: SecurityException) {
                    stopContrast()
                } catch (ended: IllegalStateException) {
                    stopContrast()
                }
            }
            rotation = r
            motion.reset()
            flow.reset()
            for (edge in edges) edge.invalidate()
            return
        }
        when (r) {
            Surface.ROTATION_90 -> motion.sample(
                dt, -v[1].toDouble(), v[0].toDouble(), v[2].toDouble(),
                -gy.toDouble(), gx.toDouble(), gz.toDouble(), spin
            )
            Surface.ROTATION_180 -> motion.sample(
                dt, -v[0].toDouble(), -v[1].toDouble(), v[2].toDouble(),
                -gx.toDouble(), -gy.toDouble(), gz.toDouble(), spin
            )
            Surface.ROTATION_270 -> motion.sample(
                dt, v[1].toDouble(), -v[0].toDouble(), v[2].toDouble(),
                gy.toDouble(), -gx.toDouble(), gz.toDouble(), spin
            )
            else -> motion.sample(
                dt, v[0].toDouble(), v[1].toDouble(), v[2].toDouble(),
                gx.toDouble(), gy.toDouble(), gz.toDouble(), spin
            )
        }
        if (!hidden && Math.hypot(motion.x, motion.y) > .015) {
            for (edge in edges) edge.postInvalidateOnAnimation()
        }
    }

    private inner class Dots(val left: Boolean) : View(this@Ride) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val origin = IntArray(2)
        val xs = FloatArray(Bubbles.COUNT)
        val ys = FloatArray(Bubbles.COUNT)
        val light = BooleanArray(Bubbles.COUNT)
        var index = 0

        fun sample(frame: Image, screen: Point) {
            getLocationOnScreen(origin)
            val plane = frame.planes[0]
            val sx = frame.width.toFloat() / screen.x
            val sy = frame.height.toFloat() / screen.y
            var changed = false
            for (i in 0 until index) {
                val next = Contrast.light(
                    plane.buffer, frame.width, frame.height, plane.rowStride, plane.pixelStride,
                    Math.round((origin[0] + xs[i]) * sx), Math.round((origin[1] + ys[i]) * sy),
                    (radius * sx).toInt() + 2, light[i]
                )
                changed = changed or (next != light[i])
                light[i] = next
            }
            if (changed) postInvalidateOnAnimation()
        }

        override fun onDraw(canvas: Canvas) {
            val now = drawingTime
            if (now > lastFrame) {
                // A paused sensor stream must not replay the last turn forever.
                val fresh = SystemClock.elapsedRealtimeNanos() - last < 250_000_000L
                flow.advance(
                    minOf(.05, (now - lastFrame) / 1000.0),
                    if (fresh) motion.x else 0.0, if (fresh) motion.y else 0.0
                )
                lastFrame = now
            }
            index = 0
            flow.draw(left, height.toDouble() / width, (radius / width).toDouble()) { inset, height, scale, alpha ->
                val slot = index++
                val x = (width * (if (left) inset else 1 - inset)).toFloat()
                xs[slot] = x
                val y = (getHeight() * height).toFloat()
                ys[slot] = y
                if (alpha * scale < .005) return@draw
                val fill = if (contrast == null) color else if (light[slot]) 0xff111719.toInt() else Color.WHITE
                paint.color = fill
                paint.alpha = (opacity * alpha).toInt()
                canvas.drawCircle(x, y, radius * scale.toFloat(), paint)
            }
            if (flow.moving()) postInvalidateOnAnimation()
        }
    }
}
