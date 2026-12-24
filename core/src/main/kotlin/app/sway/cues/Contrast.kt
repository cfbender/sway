package app.sway.cues

import java.nio.ByteBuffer

object Contrast {
    // Sample around the dot, not through it. A dead band prevents flicker on midtones.
    fun light(
        pixels: ByteBuffer, width: Int, height: Int, stride: Int, step: Int,
        x: Int, y: Int, radius: Int, previous: Boolean
    ): Boolean {
        var sum = 0
        var count = 0
        for (dy in -1..1) {
            for (dx in -1..1) {
                if (dx == 0 && dy == 0) continue
                val u = x + dx * radius
                val v = y + dy * radius
                if (u !in 0 until width || v !in 0 until height) continue
                val p = v * stride + u * step
                sum += 54 * (pixels[p].toInt() and 255) +
                    183 * (pixels[p + 1].toInt() and 255) + 19 * (pixels[p + 2].toInt() and 255)
                count++
            }
        }
        if (count == 0) return previous
        return sum > count * 256 * (if (previous) 145 else 168)
    }
}
