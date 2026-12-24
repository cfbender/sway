package app.sway.cues

import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BubblesTest {
    @Test
    fun dotsCrossTheCenterWithoutWrappingOrFading() {
        for ((width, height) in listOf(384.0 to 800.0, 800.0 to 384.0)) {
            val field = Bubbles()
            var crossed = false
            var previous = 20.48
            repeat(400) {
                field.advance(1.0 / 60, 1.0, 0.0)
                var index = 0
                field.draw(width, height, 5.5) { x, _, _, alpha ->
                    if (index++ == 0 && !crossed) {
                        assertEquals(1.08 * 64 / 60, x * width - previous, .0001)
                        assertEquals(1.0, alpha, 0.0)
                        previous = x * width
                        crossed = x > .5
                    }
                }
            }
            assertTrue(crossed)
        }
    }

    @Test
    fun gentleNudgesGlideHalfwayThenReturnHome() {
        for (left in listOf(true, false)) {
            for (input in listOf(doubleArrayOf(0.2, 0.0), doubleArrayOf(0.0, -0.15))) {
                val nudge = Bubbles()
                val home = frame(nudge, left)[2]
                repeat(12) { nudge.advance(1.0 / 60, input[0], input[1]) }
                val travel = distance(frame(nudge, left)[2], home)
                assertTrue(travel > 2 && travel < 10)
                repeat(24) { nudge.advance(1.0 / 60, 0.0, 0.0) }
                val halfway = frame(nudge, left)[2]
                assertTrue(halfway[2] == 1.0 && abs(distance(halfway, home) - travel / 2) < 0.001)
                repeat(25) { nudge.advance(1.0 / 60, 0.0, 0.0) }
                assertFalse(nudge.moving())
                assertEquals(0.0, distance(frame(nudge, left)[2], home), 0.0)
            }
        }
    }

    @Test
    fun strongMotionFadesOutAndBackInWithoutSlidingDuringReset() {
        val inputs = listOf(
            doubleArrayOf(0.0, -1.0),
            doubleArrayOf(0.0, 0.8),
            doubleArrayOf(0.4, 0.0),
            doubleArrayOf(-0.4, 0.0),
            doubleArrayOf(0.25, -0.9),
            doubleArrayOf(0.2, 0.0),
        )
        for (left in listOf(true, false)) {
            for (input in inputs) {
                val field = Bubbles()
                val home = frame(field, left)
                repeat(48) { field.advance(1.0 / 60, input[0], input[1]) }
                val stopped = frame(field, left)
                for (step in 1..96) {
                    field.advance(1.0 / 60, 0.0, 0.0)
                    val dots = frame(field, left)
                    for (i in dots.indices) {
                        val dot = dots[i]
                        val origin = (if (step <= 48) stopped else home)[i]
                        if (dot[2] > 0) {
                            assertTrue("dot slid during reset", distance(dot, origin) < 0.001)
                        }
                        if (step == 24 || step == 72) {
                            assertTrue(abs(dot[2] - origin[2] / 2) < 0.001)
                        }
                        if (step == 48) assertTrue(dot[2] < 0.001)
                    }
                }
            }
        }
    }

    @Test
    fun nearbyMediumDotsMergeWhileSmallDotsFadeDuringContinuedMotion() {
        val merge = Bubbles()
        repeat(240) { merge.advance(1 / (0.27 * 240), 0.0, 1.0) }
        val full = frame(merge, true)
        // Same 11.9 dp separation: medium dots have a 1.1 dp gap, small dots a 4 dp gap.
        val small = Bubbles()
        repeat(240) { small.advance(1 / (0.27 * 240), 0.0, 1.0) }
        frame(small, true, 4.0)
        // Density drops during continued motion, before the whole field fades.
        repeat(48) {
            merge.advance(1.0 / 60, 0.0, 0.07)
            frame(merge, true)
            small.advance(1.0 / 60, 0.0, 0.07)
            frame(small, true, 4.0)
        }
        val fading = frame(small, true, 4.0)[13]
        assertTrue(fading[0] == full[13][0] && fading[2] > 0 && fading[2] < full[13][2])
        val near = frame(merge, true)
        assertTrue(near[13][0] < full[13][0] && near[13][0] > near[3][0])
        assertEquals(full[13][2], near[13][2], 0.0)
        assertTrue(near[8][0] == full[8][0] && near[8][2] < full[8][2])
        assertEquals(full[3][0], near[3][0], 0.0)
        repeat(24) { merge.advance(1.0 / 60, 0.0, 0.07) }
        val joined = frame(merge, true)
        assertTrue(distance(joined[13], joined[3]) < 1.28)
        assertTrue(joined[13][3] < full[13][3])
    }

    @Test
    fun roadVibrationAllowsRecoveryWithoutMissingAGentleTurn() {
        for (left in listOf(true, false)) {
            // A turn can leave the entire resting column outside the strip. Small
            // alternating readings after it must not keep restarting the return.
            val noisy = Bubbles()
            val initial = frame(noisy, left)
            repeat(30) { noisy.advance(1.0 / 60, if (left) -0.59 else 0.59, 0.0) }
            assertTrue(frame(noisy, left)[0][2] < 0.01)
            repeat(150) { i ->
                noisy.advance(1.0 / 60, if (i % 12 < 6) 0.085 else -0.085, 0.02)
                frame(noisy, left)
            }
            assertFalse("road vibration kept the field active", noisy.moving())
            val recovered = frame(noisy, left)
            for (i in initial.indices) assertTrue(initial[i].contentEquals(recovered[i]))
            repeat(30) { noisy.advance(1.0 / 60, 0.095, 0.0) }
            assertTrue("missed a gentle turn", frame(noisy, left)[0][0] > initial[0][0])
        }
    }

    @Test
    fun strongerMotionIncreasesVisibleDensityBeyondTheOldPerEdgeLimit() {
        for (left in listOf(true, false)) {
            var previous = 5
            for (acceleration in listOf(0.2, 0.5, 0.95)) {
                val field = Bubbles()
                // Compare the same position in the cycle to isolate the number of dots.
                repeat(240) {
                    field.advance(1 / (0.27 * acceleration * 240), 0.0, acceleration)
                }
                val count = frame(field, left).count { it[2] > 0.1 }
                assertTrue(count > previous)
                previous = count
            }
            assertTrue("strong motion should exceed the old per-edge limit", previous > 18)
        }
    }

    @Test
    fun interruptedResetResumesMotionFromTheCurrentOpacity() {
        for (left in listOf(true, false)) {
            val interrupted = Bubbles()
            repeat(20) { interrupted.advance(1.0 / 60, 0.0, -1.0) }
            repeat(24) { interrupted.advance(1.0 / 60, 0.0, 0.0) }
            val paused = frame(interrupted, left)[2]
            interrupted.advance(1.0 / 60, 0.0, -1.0)
            val resumed = frame(interrupted, left)[2]
            assertTrue(resumed[1] < paused[1] && resumed[2] > paused[2] && resumed[2] < 0.55)
        }
    }

    @Test
    fun movingDotsWrapAndOnlyReverseToMergeBeforeSettlingExactlyAtRest() {
        val inputs = listOf(
            doubleArrayOf(0.7, 0.0),
            doubleArrayOf(-0.8, 0.0),
            doubleArrayOf(0.0, 0.9),
            doubleArrayOf(0.0, -0.6),
            doubleArrayOf(0.7, -0.4),
        )
        for (left in listOf(true, false)) {
            for (input in inputs) {
                val field = Bubbles()
                val rest = frame(field, left)
                assertEquals(5, rest.count { it[2] > 0 })
                var before = rest
                var incoming = false
                var outgoing = false
                repeat(360) {
                    field.advance(1.0 / 60, input[0], input[1])
                    val after = frame(field, left)
                    for (i in after.indices) {
                        val a = before[i]
                        val b = after[i]
                        if (a[2] < 0.01 && b[2] >= 0.01) incoming = true
                        if (a[2] >= 0.01 && b[2] < 0.01) outgoing = true
                        if (a[2] * a[3] < 0.005 || b[2] * b[3] < 0.005) continue
                        // Only a dot converging on a neighbor may move against the field.
                        if ((input[0] != 0.0 && (b[0] - a[0]) * input[0] <= 0) ||
                            (input[1] != 0.0 && (b[1] - a[1]) * input[1] <= 0)
                        ) {
                            var merging = false
                            for (j in after.indices) {
                                if (j == i || after[j][2] == 0.0) continue
                                val separation = distance(b, after[j])
                                if (separation < 13 && separation < distance(a, before[j])) {
                                    merging = true
                                }
                            }
                            assertTrue(merging)
                        }
                    }
                    before = after
                }
                assertTrue(incoming && outgoing)
                repeat(120) { field.advance(1.0 / 60, 0.0, 0.0) }
                val settled = frame(field, left)
                for (i in rest.indices) assertTrue(rest[i].contentEquals(settled[i]))
            }
        }
    }

    private fun frame(field: Bubbles, left: Boolean, radius: Double = 5.5): List<DoubleArray> {
        val dots = mutableListOf<DoubleArray>()
        field.draw(384.0, 800.0, radius) { x, y, size, alpha ->
            assertTrue(alpha >= 0 && alpha <= 1 && size >= 0 && size <= 1)
            if (alpha > 0) assertTrue(x > 0 && x < 1 && y > 0 && y < 1)
            dots.add(doubleArrayOf(x, y, alpha, size))
        }
        assertEquals(Bubbles.COUNT, dots.size)
        return if (left) dots.take(dots.size / 2) else dots.drop(dots.size / 2)
    }

    private fun distance(a: DoubleArray, b: DoubleArray): Double =
        hypot(384 * (a[0] - b[0]), 800 * (a[1] - b[1]))
}
