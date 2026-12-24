package app.sway.cues

import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Test

class ContrastTest {
    @Test
    fun samplesNeighborsWithPaddedStrideAndPreservesPriorChoiceForMidtones() {
        val frame = ByteBuffer.allocate(32 * 5)
        for (value in listOf(0, 155, 255)) {
            for (y in 0 until 5) {
                for (x in 0 until 6) {
                    val p = 32 * y + x * 4
                    repeat(3) { channel ->
                        frame.put(p + channel, (if (x == 2 && y == 2) 255 - value else value).toByte())
                    }
                }
            }
            for (prior in listOf(true, false)) {
                val expected = if (value == 155) prior else value == 255
                assertEquals(expected, Contrast.light(frame, 6, 5, 32, 4, 2, 2, 2, prior))
                assertEquals(expected, Contrast.light(frame, 6, 5, 32, 4, 5, 0, 1, prior))
            }
        }
    }
}
