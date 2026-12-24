package app.sway.cues;

// Coordinates are fractions of one edge strip (outside to inside) and screen height.
final class Bubbles {
    interface Sink { void dot(double inset, double height, double scale, double alpha); }

    static final int COUNT = 18;
    double x, y, strength;

    // Motion controls velocity, not position. The entire field passes through the edges.
    void advance(double dt, double horizontal, double vertical) {
        double speed = Math.min(1, Math.hypot(horizontal, vertical));
        if (speed > .015) {
            x += dt * horizontal * 1.08;
            y += dt * vertical * .27;
            strength += (Math.sqrt(speed) - strength) * (1 - Math.exp(-dt * 9));
        } else {
            double settle = 1 - Math.exp(-dt * 6);
            x += (Math.rint(x) - x) * settle;
            y += (Math.rint(y) - y) * settle;
            strength *= 1 - settle;
            if (strength < .001) reset();
        }
    }

    void reset() { x = y = strength = 0; }

    static void seeds(boolean left, Sink sink) {
        for (int i = 0; i < 6; i++) sink.dot(.32, (.13 + i * .185) / 1.11, 1, 1);
        for (int i = 0; i < COUNT - 6; i++) {
            double offset = (i * .618 + (left ? 0 : .38)) % 1;
            sink.dot(offset, (i + (left ? .4 : .7)) / 12, .52 + .15 * (i % 4), 0);
        }
    }

    void draw(boolean left, Sink sink) {
        seeds(left, (u, v, size, base) -> {
            double dx = u + (left ? x : -x), dy = v + y;
            double inset = dx - Math.floor(dx), height = (dy - Math.floor(dy)) * 1.11;
            double edge = Math.max(0, Math.min(1, Math.min(Math.min(inset, 1 - inset) / .24,
                    Math.min(height, 1 - height) / .08)));
            double alpha = base == 1 ? 1 : strength;
            sink.dot(inset, height, size * edge, alpha * edge * edge * (3 - 2 * edge));
        });
    }
}
