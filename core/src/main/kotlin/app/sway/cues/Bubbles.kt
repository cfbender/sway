package app.sway.cues

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot

class Bubbles {
    // Positions are fractions of the entire display.
    fun interface Sink {
        fun dot(inset: Double, height: Double, scale: Double, alpha: Double)
    }

    private val dots = Array(COUNT) { Dot() }
    private var x = 0.0
    private var y = 0.0
    private var strength = 0.0
    private var driftX = 0.0
    private var driftY = 0.0
    private var fade = 0.0
    private var glide = 0.0
    private var needsFade = false

    fun advance(dt: Double, horizontal: Double, vertical: Double) {
        val speed = minOf(1.0, hypot(horizontal, vertical))
        // Weak readings need a consistent direction to interrupt settling.
        val mix = 1 - exp(-dt / .16)
        driftX += (horizontal - driftX) * mix
        driftY += (vertical - driftY) * mix
        when {
            speed >= .12 || (speed > .015 && hypot(driftX, driftY) > .065) -> {
                fade = maxOf(0.0, fade - dt / .8)
                glide = 0.0
                x += dt * horizontal * 1.08
                y += dt * vertical * .27
                // A hard stop can end near a resting row. Remember the entire maneuver.
                needsFade = needsFade || speed >= .3 || hypot(x / .16, y / .012) > 1
                val target = (.18 + .82 * speed) * smooth(speed / .18)
                val rate = if (target > strength) 7.0 else 2.5
                strength += (target - strength) * (1 - exp(-dt * rate))
            }
            strength > 0 && !needsFade && fade == 0.0 -> {
                val remaining = smooth(1 - glide)
                glide += dt / .8
                if (glide >= 1) return reset()
                val ratio = smooth(1 - glide) / remaining
                x *= ratio
                y *= ratio
                strength *= ratio
            }
            strength > 0 -> {
                // Sliding home after a hard stop feels like acceleration.
                fade += dt / .8
                if (fade >= 1) {
                    reset()
                    fade = 1.0
                }
            }
            else -> fade = maxOf(0.0, fade - dt / .8)
        }
    }

    fun moving() = strength > 0 || fade > 0

    fun reset() {
        x = 0.0
        y = 0.0
        strength = 0.0
        fade = 0.0
        glide = 0.0
        driftX = 0.0
        driftY = 0.0
        needsFade = false
        for (dot in dots) {
            dot.peak = 0.0
            dot.target = null
        }
    }

    fun draw(widthDp: Double, heightDp: Double, radiusDp: Double, sink: Sink) {
        var index = 0
        // Preserve the original horizontal speed in dp as the canvas gets wider.
        val shift = x * 64 / widthDp
        for (side in 0..1) {
            seeds(side == 0) { u, v, size, rank ->
                val start = if (rank == 0.0) u * 64 / widthDp else u / 2
                val dx = (if (side == 0) start else 1 - start) + shift
                val dy = v + y
                val inset = dx - floor(dx)
                val height = (dy - floor(dy)) * 1.11
                val edge = minOf(minOf(inset, 1 - inset) * widthDp / 15.36, minOf(height, 1 - height) / .08)
                    .coerceIn(0.0, 1.0)
                val alpha = if (rank == 0.0) 1.0 else smooth((strength * 14 - rank + 1) / 3)
                dots[index++].place(inset, height, size * edge, alpha * smooth(edge))
            }
        }
        // Apply opacity after merging so a field fade cannot attract neighbors.
        val opacity = smooth(1 - fade)
        for (dot in dots) dot.draw(dots, widthDp, heightDp, radiusDp, opacity, sink)
    }

    private class Dot {
        var peak = 0.0
        var target: Dot? = null
        private var peakSize = 0.0
        private var x = 0.0
        private var y = 0.0
        private var size = 0.0
        private var alpha = 0.0
        private var wrapped = false

        fun place(inset: Double, height: Double, scale: Double, opacity: Double) {
            // A wrapped seed is a new arrival even if we missed its invisible frame.
            wrapped = abs(x - inset) > .5 || abs(y - height) > .5
            if (wrapped) peak = 0.0
            x = inset
            y = height
            size = scale
            alpha = opacity
        }

        fun draw(dots: Array<Dot>, width: Double, height: Double, radius: Double, opacity: Double, sink: Sink) {
            if (alpha >= peak || alpha == 0.0) {
                target = null
            } else if (target == null && peak > .1) {
                var nearestGap = 2.0 // dp between the visible rims
                for (other in dots) {
                    if (other === this || other.alpha < 1) continue
                    val distance = hypot((other.x - x) * width, (other.y - y) * height)
                    val gap = distance - radius * (peakSize + other.size)
                    if (gap < nearestGap) {
                        nearestGap = gap
                        target = other
                    }
                }
            }
            val neighbor = target
            if (neighbor == null || neighbor.alpha == 0.0 || neighbor.wrapped) {
                target = null
                peak = alpha
                peakSize = size
                sink.dot(x, y, size, alpha * opacity)
                return
            }
            val t = smooth(1 - alpha / peak)
            sink.dot(
                x + (neighbor.x - x) * t, y + (neighbor.y - y) * t,
                peakSize * (1 - smooth((t - .65) / .35)), peak * opacity
            )
        }
    }

    companion object {
        const val COUNT = 52

        private fun smooth(value: Double): Double {
            val t = value.coerceIn(0.0, 1.0)
            return t * t * (3 - 2 * t)
        }

        fun seeds(left: Boolean, sink: Sink) {
            repeat(6) { i -> sink.dot(.32, (.13 + i * .185) / 1.11, 1.0, 0.0) }
            // Each group starts in one half, then travels freely through the center.
            repeat(12) { i ->
                val offset = (i * .618 + (if (left) .843 else .38)) % 1
                sink.dot(offset, (i + (if (left) .4 else .54)) / 12, .52 + .15 * (i % 4), 1.0 + i * 7 % 12)
            }
            repeat(8) { i ->
                val offset = (i * .382 + (if (left) .61 else .21)) % 1
                sink.dot(offset, (i + (if (left) .42 else .54)) / 8, .48 + .1 * (i % 3), 2.0 + i * 7 % 11)
            }
        }
    }
}
