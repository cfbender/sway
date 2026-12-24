package app.sway.cues

import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

// Generate the offline preview with the same filter as the service.
fun main(args: Array<String>) {
    File(args.single()).bufferedWriter().use { out ->
        out.write("const seeds=[")
        for (side in intArrayOf(1, -1)) {
            Bubbles.seeds(side == 1) { u, v, size, rank ->
                out.write(String.format(Locale.ROOT, "[%d,%.8f,%.8f,%.2f,%.0f],", side, u, v, size, rank))
            }
        }
        out.write("],traces=[")
        for (sensitivity in 0..200) {
            val motion = Motion()
            motion.sensitivity = sensitivity / 50.0
            out.write("[")
            for (k in 0 until 675) {
                val turn = pulse(k, 15, 110, 1.65) - pulse(k, 120, 335, 2.3)
                val forward = pulse(k, 310, 440, 2.0) - pulse(k, 465, 540, 1.7)
                motion.sample(.02, turn, 0.0, -forward, 0.0, 9.81, 0.0, 0.0)
                out.write("${(motion.x * 10000).roundToInt()},${(motion.y * 10000).roundToInt()},")
            }
            out.write("],")
        }
        out.write("];\n")
    }
}

private fun pulse(k: Int, start: Int, end: Int, peak: Double): Double =
    if (k <= start || k >= end) 0.0 else peak * sin(PI * (k - start) / (end - start))
