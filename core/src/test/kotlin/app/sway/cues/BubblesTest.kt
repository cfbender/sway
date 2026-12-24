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
            repeat(400) { step ->
                field.advance(1.0 / 60, 1.0, 0.0)
                var index = 0
                field.draw(width, height, 5.5) { x, _, _, alpha ->
                    if (index++ == 0 && !crossed) {
                        assertTrue(x * width > previous)
                        if (step >= 60) assertEquals(1.08 * 64 / 60, x * width - previous, .0001)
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
    fun restingRowsSpreadIntoDistinctPositionsAndSizesWithoutJitter() {
        val field = Bubbles()
        val initial = screen(field)
        repeat(60) { field.advance(1.0 / 60, 1.0, 0.0) }
        val moving = screen(field)
        for (offset in listOf(0, 26)) {
            val row = moving.drop(offset).take(5)
            assertEquals(1, initial.drop(offset).take(5).distinctBy { it[0] }.size)
            assertTrue(row.maxOf { it[0] } - row.minOf { it[0] } > 15.0 / 384)
            assertTrue(row.distinctBy { it[3] }.size == 5)
        }
        val visible = moving.filter { it[2] > .9 }
        assertTrue(visible.distinctBy { (it[3] * 100).toInt() }.size > 15)
        val redraw = screen(field)
        for (i in moving.indices) assertTrue(moving[i].contentEquals(redraw[i]))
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
    fun strongMotionCrossfadesToStationaryRowsWithoutSlidingOrGoingBlank() {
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
                for (step in 1..47) {
                    field.advance(1.0 / 60, 0.0, 0.0)
                    val all = screen(field)
                    val dots = all.drop(if (left) 0 else 26).take(26)
                    val stable = all.drop(if (left) 52 else 78).take(5)
                    assertEquals(5, stable.size)
                    val incoming = stable.first()[2]
                    assertTrue(incoming > 0 && incoming < 1)
                    if (step == 24) assertEquals(.5, incoming, .001)
                    for (i in stable.indices) {
                        assertEquals(0.0, distance(home[i], stable[i]), .001)
                        assertEquals(incoming, stable[i][2], .001)
                    }
                    for (i in dots.indices) {
                        assertEquals(0.0, distance(stopped[i], dots[i]), .001)
                        assertEquals(stopped[i][2] * (1 - incoming), dots[i][2], .001)
                    }
                }
                repeat(2) { field.advance(1.0 / 60, 0.0, 0.0) }
                assertFalse(field.moving())
                assertEquals(10, screen(field).count { it[2] > 0 })
            }
        }
    }

    @Test
    fun nearbyMediumDotsMergeWhileSmallDotsFadeDuringContinuedMotion() {
        // On a 384 × 400 surface dots 10 and 3 have a 1.1 dp medium gap and a 3.8 dp small gap.
        fun sample(field: Bubbles, radius: Double = 5.5) = screen(field, radius, 400.0)
        val merge = Bubbles()
        repeat(240) { merge.advance(1 / (0.27 * 240), 0.0, 1.0) }
        val full = sample(merge)
        val small = Bubbles()
        repeat(240) { small.advance(1 / (0.27 * 240), 0.0, 1.0) }
        sample(small, 4.0)
        // Hold density steady. A close pair shouldn't need to start fading to merge.
        repeat(5) { merge.advance(1.0 / 60, 0.0, 1.0) }
        val near = sample(merge)
        assertTrue(near[10][0] < full[10][0] && near[10][0] > near[3][0])
        assertEquals(full[3][0], near[3][0], 0.0)
        repeat(8) { merge.advance(1.0 / 60, 0.0, 1.0) }
        val joined = sample(merge)
        assertEquals(0.0, distance(joined[10], joined[3]), .001)
        assertEquals(0.0, joined[10][3], .001)
        repeat(48) {
            small.advance(1.0 / 60, 0.0, 0.14)
            sample(small, 4.0)
        }
        val fading = sample(small, 4.0)[10]
        assertTrue(fading[0] == full[10][0] && fading[2] > 0 && fading[2] < full[10][2])
    }

    @Test
    fun roadVibrationAllowsRecoveryWithoutMissingAGentleTurn() {
        for (left in listOf(true, false)) {
            // Small alternating readings must not strand an edge dot off screen.
            val noisy = Bubbles()
            val initial = frame(noisy, left)
            repeat(30) { noisy.advance(1.0 / 60, if (left) -0.59 else 0.59, 0.0) }
            assertTrue(frame(noisy, left).take(5).any { it[2] < 0.01 })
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
    fun resumedMotionMovesIncomingDotsWithoutRevivingOutgoingOnes() {
        val field = Bubbles()
        repeat(20) { field.advance(1.0 / 60, 0.0, -1.0) }
        repeat(24) { field.advance(1.0 / 60, 0.0, 0.0) }
        var previous = screen(field)
        repeat(23) {
            field.advance(1.0 / 60, 0.0, -1.0)
            val next = screen(field)
            assertTrue(next[2][2] < previous[2][2])
            assertEquals(previous[2][1], next[2][1], .0001)
            assertTrue(next[54][1] < previous[54][1])
            previous = next
        }
        assertTrue(previous[2][2] < .002)
        field.advance(.03, 0.0, -1.0)
        assertTrue(frame(field, true)[2][1] < previous[54][1])
    }

    @Test
    fun densityReboundCannotBrightenAFadingDotUntilItHasDisappeared() {
        val field = Bubbles()
        repeat(60) { field.advance(1.0 / 60, 1.0, 0.0) }
        var alpha = frame(field, true)[11][2]
        repeat(6) {
            field.advance(1.0 / 60, .2, 0.0)
            val next = frame(field, true)[11][2]
            assertTrue(next <= alpha)
            alpha = next
        }
        assertTrue(alpha > 0 && alpha < 1)
        repeat(30) {
            field.advance(1.0 / 60, 1.0, 0.0)
            val next = frame(field, true)[11][2]
            assertTrue(next <= alpha)
            if (next == 0.0) return
            alpha = next
        }
        throw AssertionError("dot never finished fading")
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
        return screen(field, radius).drop(if (left) 0 else 26).take(26)
    }

    private fun screen(field: Bubbles, radius: Double = 5.5, height: Double = 800.0): List<DoubleArray> {
        val dots = mutableListOf<DoubleArray>()
        field.draw(384.0, height, radius) { x, y, size, alpha ->
            assertTrue(alpha >= 0 && alpha <= 1 && size >= 0 && size <= 1)
            if (alpha > 0) assertTrue(x > 0 && x < 1 && y > 0 && y < 1)
            dots.add(doubleArrayOf(x, y, alpha, size))
        }
        assertTrue(dots.size == 52 || dots.size == 104)
        return dots
    }

    private fun distance(a: DoubleArray, b: DoubleArray): Double =
        hypot(384 * (a[0] - b[0]), 800 * (a[1] - b[1]))
}
