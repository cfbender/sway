package app.sway.cues

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {
    @Test
    fun sensitivityIncreasesInitialResponseWithoutChangingSteadyStateVelocity() {
        var last = 0.0
        for (percent in 0..200) {
            val motion = Motion()
            motion.sensitivity = percent / 50.0
            repeat(12) { motion.sample(0.02, -1.0, 0.0, 0.0, 0.0, 9.81, 0.0, 0.0) }
            assertTrue(motion.x > last && motion.x < 1)
            last = motion.x
            repeat(200) { motion.sample(0.02, -1.0, 0.0, -2.0, 0.0, 9.81, 0.0, 0.0) }
            assertTrue(abs(motion.x - tanh(0.75)) < 1e-5)
            assertTrue(abs(motion.y - tanh(1.5)) < 1e-5)
        }
    }

    @Test
    fun highSensitivityDetectsGentleLateralMotionButRejectsForwardNoise() {
        val sensitive = Motion()
        sensitive.sensitivity = 4.0
        repeat(75) { sensitive.sample(0.02, 0.14, 0.0, -0.03, 0.0, 9.81, 0.0, 0.0) }
        assertTrue(sensitive.x < -0.07 && sensitive.y == 0.0)
    }

    @Test
    fun rejectsVibrationAndSpinThenTracksRoadPlaneMotionAtDifferentSampleRates() {
        for (hz in listOf(25, 50, 100)) {
            val motion = Motion()
            val dt = 1.0 / hz
            repeat(hz * 3) { i ->
                motion.sample(dt, 1.2 * sin(i * 16 * PI / hz), 0.0, 0.2, 0.0, 9.81, 0.0, 0.0)
                assertTrue(abs(motion.x) < 0.01 && motion.y == 0.0)
            }
            repeat(hz) { motion.sample(dt, 3.0, 1.0, -2.0, 0.0, 9.81, 0.0, 1.4) }
            assertTrue(abs(motion.x) < 0.01 && motion.y == 0.0)
            for (angle in listOf(0.0, 0.6, PI / 2)) {
                val s = sin(angle)
                val c = cos(angle)
                for (direction in listOf(1, -1)) {
                    repeat(hz) {
                        motion.sample(
                            dt, direction * 1.5, direction * 2 * c, -direction * 2 * s,
                            0.0, 9.81 * s, 9.81 * c, 0.15,
                        )
                    }
                    assertTrue(motion.x * direction < -0.55 && motion.y * direction > 0.7)
                    repeat(hz) { motion.sample(dt, 0.0, 0.0, 0.0, 0.0, 9.81, 0.0, 0.0) }
                    assertTrue(abs(motion.x) < 0.01 && abs(motion.y) < 0.01)
                }
            }
        }
    }
}
