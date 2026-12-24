package app.sway.cues;

// Coordinates are fractions of one edge strip (outside to inside) and screen height.
final class Bubbles {
    interface Sink { void dot(double inset, double height, double scale); }

    static void draw(double inward, double down, Sink sink) {
        double turn = Math.abs(inward);
        double drift = .22 * down;
        for (int row = -1; row <= 4; row++) {
            double y = .17 + row * .22 + drift;
            double shift = inward * (inward > 0 ? .48 : .29);
            emit(sink, .36 + shift, y, 1 - .76 * turn * turn);
            // A second staggered column emerges as the original dots recede.
            double growth = turn * turn * (3 - 2 * turn);
            double next = inward > 0 ? .08 + .27 * turn : .89 - .47 * turn;
            emit(sink, next, y + .11, growth);
        }
    }

    private static void emit(Sink sink, double inset, double y, double scale) {
        double edge = Math.min(y, 1 - y);
        double size = scale * Math.min(1, edge / .09);
        if (size > .03) sink.dot(inset, y, size);
    }
}
