package app.sway.cues

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.tanh

class Motion {
    var sensitivity = 1.0
    var x = 0.0
        private set
    var y = 0.0
        private set
    private var lateral = 0.0
    private var forward = 0.0
    private var hold = 0.0

    fun reset() {
        x = 0.0
        y = 0.0
        lateral = 0.0
        forward = 0.0
        hold = 0.0
    }

    // Screen axes point right, up and out of the glass. Project onto the road
    // plane so an upright phone still sees forward motion.
    fun sample(
        dt: Double, ax: Double, ay: Double, az: Double,
        gx: Double, gy: Double, gz: Double, spin: Double
    ) {
        val length = hypot(gy, gz)
        if (length < 3 || spin > .65) hold = .32
        var right = 0.0
        var ahead = 0.0
        if (hold > 0) {
            hold -= dt
        } else {
            ahead = (ay * gz - az * gy) / length
            right = (ax * length - gx * (ay * gy + az * gz) / length) / hypot(gx, length)
        }

        // Clip impulses first, then let opposite halves of a hand shake cancel
        // before applying the noise threshold.
        val mix = 1 - exp(-dt / (.26 - sensitivity * .055))
        lateral += (right.coerceIn(-3.0, 3.0) - lateral) * mix
        forward += (ahead.coerceIn(-3.0, 3.0) - forward) * mix
        val ease = 1 - exp(-dt / (.125 - sensitivity * .02))
        val threshold = .42 - .13 * minOf(2.0, sensitivity) - .06 * maxOf(0.0, sensitivity - 2)
        x += (-response(lateral, threshold) - x) * ease
        y += (response(forward, threshold) - y) * ease
    }

    private fun response(a: Double, threshold: Double): Double {
        val gate = ((abs(a) - threshold) / .08).coerceIn(0.0, 1.0)
        return tanh(.75 * a) * gate
    }
}
