package app.sway.cues

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.random.Random

class Bubbles {
    // Positions are fractions of the entire display.
    fun interface Sink {
        fun dot(inset: Double, height: Double, scale: Double, alpha: Double)
    }

    private class Field {
        val dots = Array(52) { Dot(it) }
        var motionTime = 0.0
        var travel = 0.0
        var x = 0.0
        var y = 0.0
        var strength = 0.0

        fun clear() {
            x = 0.0
            y = 0.0
            strength = 0.0
            motionTime = 0.0
            travel = 0.0
            for (dot in dots) dot.reset()
        }
    }

    private var active = Field()
    private var outgoing = Field()
    private var driftX = 0.0
    private var driftY = 0.0
    private var fade = 0.0
    private var glide = 0.0
    private var needsFade = false

    fun advance(dt: Double, horizontal: Double, vertical: Double) = with(active) {
        if (fade > 0) {
            fade += dt / .8
            if (fade >= 1) fade = 0.0
        }
        val speed = minOf(1.0, hypot(horizontal, vertical))
        // Weak readings need a consistent direction to interrupt settling.
        val mix = 1 - exp(-dt / .16)
        driftX += (horizontal - driftX) * mix
        driftY += (vertical - driftY) * mix
        when {
            speed >= .12 || (speed > .015 && hypot(driftX, driftY) > .065) -> {
                motionTime += dt
                travel += dt * speed
                glide = 0.0
                x += dt * horizontal * 1.08
                y += dt * vertical * .27
                // A hard stop can end near a resting row. Remember the entire maneuver.
                needsFade = needsFade || speed >= .3 || hypot(x / .16, y / .012) > 1
                val target = (.18 + .82 * speed) * smooth(speed / .18)
                val rate = if (target > strength) 7.0 else 2.5
                strength += (target - strength) * (1 - exp(-dt * rate))
            }
            strength > 0 && !needsFade -> {
                motionTime += dt
                val remaining = smooth(1 - glide)
                glide += dt / .8
                if (glide >= 1) return clear()
                val ratio = smooth(1 - glide) / remaining
                x *= ratio
                y *= ratio
                strength *= ratio
                travel *= ratio
            }
            strength > 0 && fade == 0.0 -> {
                // Freeze this field. Only the incoming dots respond to the next maneuver.
                active = outgoing
                outgoing = this
                active.clear()
                needsFade = false
                fade = dt / .8
            }
            else -> Unit
        }
    }

    fun moving() = active.strength > 0 || fade > 0

    fun reset() {
        active.clear()
        fade = 0.0
        glide = 0.0
        driftX = 0.0
        driftY = 0.0
        needsFade = false
    }

    fun draw(widthDp: Double, heightDp: Double, radiusDp: Double, sink: Sink) {
        val incoming = if (fade > 0) smooth(fade) else 1.0
        if (fade > 0) outgoing.draw(widthDp, heightDp, radiusDp, 1 - incoming, sink)
        active.draw(widthDp, heightDp, radiusDp, incoming, sink)
    }

    private fun Field.draw(widthDp: Double, heightDp: Double, radiusDp: Double, opacity: Double, sink: Sink) {
        var index = 0
        // Preserve the original horizontal speed in dp as the canvas gets wider.
        val shift = x * 64 / widthDp
        val spread = smooth((travel - .14) / .8)
        for (side in 0..1) {
            seeds(side == 0) { u, v, size, rank ->
                val base = rank == 0.0
                val start = if (base) (REST_INSET + (u - REST_INSET) * spread) * 64 / widthDp else u / 2
                val dx = (if (side == 0) start else 1 - start) + shift
                val home = restHeight(index % 26) / 1.11
                val dy = (if (base) home + (v - home) * spread else v) + y
                val inset = dx - floor(dx)
                val height = (dy - floor(dy)) * 1.11
                val edge = minOf(minOf(inset, 1 - inset) * widthDp / 15.36, minOf(height, 1 - height) / .08)
                    .coerceIn(0.0, 1.0)
                val alpha = if (rank == 0.0) 1.0 else smooth((strength * 14 - rank + 1) / 3)
                val scale = if (base) 1 + (size - 1) * spread else size
                dots[index++].place(inset, height, scale * edge, alpha * smooth(edge), rank)
            }
        }
        val incoming = if (this === active) opacity else 1.0
        val remaining = if (this === outgoing) opacity else 1.0
        for (dot in dots) dot.draw(dots, widthDp, heightDp, radiusDp, motionTime, incoming, remaining, sink)
    }

    private class Dot(private val index: Int) {
        var target: Dot? = null
        private var mergeStart = 0.0
        private var rank = 0.0
        private var x = 0.0
        private var y = 0.0
        private var size = 0.0
        private var alpha = 0.0
        private var wrapped = false
        private var visible = 0.0
        private var dimming = false
        private var finishFrom = 0.0
        private var finishAt = Double.NaN
        private var returnAt = Double.NaN

        fun reset() {
            target = null
            visible = 0.0
            dimming = false
            finishAt = Double.NaN
            returnAt = Double.NaN
        }

        private fun fadeOpacity(requested: Double, time: Double): Double {
            // Follow the natural fade until it tries to reverse, then finish it on a timer.
            if (dimming && requested > visible && finishAt.isNaN()) {
                finishFrom = visible
                finishAt = time + .3
            }
            var next = requested
            if (!finishAt.isNaN()) {
                next = minOf(visible, requested, finishFrom * smooth((finishAt - time) / .3))
                if (next == 0.0) {
                    finishAt = Double.NaN
                    returnAt = time
                }
            } else if (!returnAt.isNaN()) {
                next = minOf(next, smooth((time - returnAt) / .3))
            }
            dimming = next > 0 && (next < visible || (next == visible && dimming))
            visible = next
            return next
        }

        fun place(inset: Double, height: Double, scale: Double, opacity: Double, rank: Double) {
            // A wrapped seed is a new arrival even if we missed its invisible frame.
            wrapped = abs(x - inset) > .5 || abs(y - height) > .5
            if (wrapped) reset()
            if (opacity == 0.0) target = null
            this.rank = rank
            x = inset
            y = height
            size = scale
            alpha = opacity
        }

        fun draw(dots: Array<Dot>, width: Double, height: Double, radius: Double, time: Double,
                 incoming: Double, remaining: Double, sink: Sink) {
            if (target?.wrapped == true || target?.alpha == 0.0) target = null
            if (target == null && alpha > .05 && rank > 0) {
                var nearestGap = 2.0 // dp between the visible rims
                for (other in dots) {
                    // Lower ranks outlast higher ones. Break ties so a pair can't absorb itself.
                    if (other.rank > rank || (other.rank == rank && other.index >= index)) continue
                    if (other.alpha < .1 || other.target != null) continue
                    val distance = hypot((other.x - x) * width, (other.y - y) * height)
                    val gap = distance - radius * (size + other.size)
                    if (gap < nearestGap) {
                        nearestGap = gap
                        target = other
                        mergeStart = time
                    }
                }
            }
            val neighbor = target
            if (neighbor == null) {
                sink.dot(x, y, size, fadeOpacity(alpha * incoming, time) * remaining)
                return
            }
            val t = smooth((time - mergeStart) / .18)
            sink.dot(
                x + (neighbor.x - x) * t, y + (neighbor.y - y) * t,
                size * (1 - t), fadeOpacity(alpha * (1 - t) * incoming, time) * remaining
            )
        }
    }

    companion object {
        const val MAX_COUNT = 52 * 2
        private const val REST_INSET = .32
        private fun restHeight(row: Int) = .13 + row * .185

        private fun smooth(value: Double): Double {
            val t = value.coerceIn(0.0, 1.0)
            return t * t * (3 - 2 * t)
        }

        private class Seed(val u: Double, val v: Double, val size: Double, val rank: Double)

        // Generate once so dots don't jump between frames and the preview shares the same layout.
        private val layouts = Array(2) { side ->
            val random = Random(2026 + side)
            val offsets = (0..5).shuffled(random)
            val cells = (0 until 20).shuffled(random)
            Array(26) { i ->
                if (i < 6) {
                    val inset = .24 + (offsets[i] + random.nextDouble()) * .07
                    Seed(inset, restHeight(i) / 1.11 + random.nextDouble(-.027, .027), random.nextDouble(.62, 1.0), 0.0)
                } else {
                    // Scatter one dot per cell, with independent placement on each side.
                    val cell = cells[i - 6]
                    val u = (cell % 4 + random.nextDouble()) / 4
                    val v = (cell / 4 + random.nextDouble()) / 5
                    val rank = if (i < 18) 1 + (i - 6) * 7 % 12 else 2 + (i - 18) * 7 % 11
                    Seed(u, v, random.nextDouble(.42, 1.0), rank.toDouble())
                }
            }
        }

        fun seeds(left: Boolean, sink: Sink) {
            for (seed in layouts[if (left) 0 else 1]) sink.dot(seed.u, seed.v, seed.size, seed.rank)
        }
    }
}
