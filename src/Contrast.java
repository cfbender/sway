package app.sway.cues;

import java.nio.ByteBuffer;

final class Contrast {
    // Sample around the dot, not through it. A dead band prevents flicker on midtones.
    static boolean light(ByteBuffer pixels, int width, int height, int stride, int step,
                         int x, int y, int radius, boolean previous) {
        int sum = 0, count = 0;
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dy == 0) continue;
                int u = x + dx * radius, v = y + dy * radius;
                if (u < 0 || u >= width || v < 0 || v >= height) continue;
                int p = v * stride + u * step;
                sum += 54 * (pixels.get(p) & 255) + 183 * (pixels.get(p + 1) & 255) + 19 * (pixels.get(p + 2) & 255);
                count++;
            }
        }
        return count == 0 ? previous : sum > count * 256 * (previous ? 145 : 168);
    }
}
