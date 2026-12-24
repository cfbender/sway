package app.sway.cues;

// Coordinates are fractions of one edge strip (outside to inside) and screen height.
final class Bubbles {
    interface Sink { void dot(double inset, double height, double scale, double alpha); }

    static final int COUNT = 18;
    private final Edge leftEdge = new Edge(), rightEdge = new Edge();
    private double x, y, strength;
    private double elapsed, startX, startY, startStrength;

    // Motion controls velocity, not position. The entire field passes through the edges.
    void advance(double dt, double horizontal, double vertical) {
        double speed = Math.min(1, Math.hypot(horizontal, vertical));
        if (speed > .015) {
            elapsed = 0;
            x += dt * horizontal * 1.08;
            y += dt * vertical * .27;
            double target = .18 + .82 * speed;
            strength += (target - strength) * (1 - Math.exp(-dt * (target > strength ? 7 : 2.5)));
        } else if (moving()) {
            if (elapsed == 0) {
                startX = x;
                startY = y;
                startStrength = strength;
            }
            elapsed += dt;
            double t = smooth(elapsed / 1.6);
            x = startX + (Math.rint(startX) - startX) * t;
            // Resting rows repeat every sixth of a cycle. Return to the nearest row.
            y = startY + (Math.rint(startY * 6) / 6 - startY) * t;
            strength = startStrength * (1 - t);
            if (t == 1) reset();
        }
    }

    boolean moving() { return strength > 0; }

    void reset() {
        x = y = strength = elapsed = 0;
        leftEdge.clear();
        rightEdge.clear();
    }

    private static double smooth(double value) {
        double t = Math.max(0, Math.min(1, value));
        return t * t * (3 - 2 * t);
    }

    static void seeds(boolean left, Sink sink) {
        for (int i = 0; i < 6; i++) sink.dot(.32, (.13 + i * .185) / 1.11, 1, 0);
        for (int i = 0; i < COUNT - 6; i++) {
            // The field moves as one, so seed a few near-touching pairs on each side.
            double offset = (i * .618 + (left ? .18 : .38)) % 1;
            // Interleave the order so new dots appear along the whole edge.
            sink.dot(offset, (i + (left ? .4 : .54)) / 12, .52 + .15 * (i % 4), 1 + i * 7 % 12);
        }
    }

    // Each edge keeps its own history because entering dots must not merge.
    private static final class Dot {
        double x, y, size, alpha, peak, peakSize;
        boolean wrapped;
        Dot target;

        void draw(Dot[] dots, double aspect, double radius, Sink sink) {
            if (alpha >= peak || alpha == 0) target = null;
            else if (target == null && peak > .1) {
                double nearestGap = 2. / 64; // At most 2 dp between the two visible rims.
                for (Dot other : dots) {
                    if (other == this || other.alpha < 1) continue;
                    double distance = Math.hypot(other.x - x, (other.y - y) * aspect);
                    double gap = distance - radius * (peakSize + other.size);
                    if (gap < nearestGap) {
                        nearestGap = gap;
                        target = other;
                    }
                }
            }
            if (target != null && (target.alpha == 0 || target.wrapped)) target = null;
            if (target == null) {
                peak = alpha;
                peakSize = size;
                sink.dot(x, y, size, alpha);
                return;
            }
            double t = smooth(1 - alpha / peak);
            sink.dot(x + (target.x - x) * t, y + (target.y - y) * t,
                    peakSize * (1 - smooth((t - .65) / .35)), peak);
        }
    }

    private static final class Edge implements Sink {
        final Dot[] dots = new Dot[COUNT];
        int index;

        Edge() { java.util.Arrays.setAll(dots, i -> new Dot()); }

        void clear() {
            for (Dot dot : dots) {
                dot.peak = 0;
                dot.target = null;
            }
        }

        public void dot(double x, double y, double size, double alpha) {
            Dot dot = dots[index++];
            // A wrapped seed is a new arrival, even if we missed its invisible frame.
            dot.wrapped = Math.abs(dot.x - x) > .5 || Math.abs(dot.y - y) > .5;
            if (dot.wrapped) dot.peak = 0;
            dot.x = x;
            dot.y = y;
            dot.size = size;
            dot.alpha = alpha;
        }
    }

    void draw(boolean left, double aspect, double radius, Sink sink) {
        Edge strip = left ? leftEdge : rightEdge;
        strip.index = 0;
        seeds(left, (u, v, size, rank) -> {
            double dx = u + (left ? x : -x), dy = v + y;
            double inset = dx - Math.floor(dx), height = (dy - Math.floor(dy)) * 1.11;
            double edge = Math.max(0, Math.min(1, Math.min(Math.min(inset, 1 - inset) / .24,
                    Math.min(height, 1 - height) / .08)));
            double alpha = rank == 0 ? 1 : smooth((strength * 14 - rank + 1) / 3);
            strip.dot(inset, height, size * edge, alpha * smooth(edge));
        });
        for (Dot dot : strip.dots) dot.draw(strip.dots, aspect, radius, sink);
    }
}
