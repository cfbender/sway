package app.sway.cues;

import java.util.ArrayList;

public class BubblesTest {
    private static ArrayList<double[]> frame(Bubbles field, boolean left) {
        ArrayList<double[]> dots = new ArrayList<>();
        field.draw(left, (x, y, size, alpha) -> {
            assert alpha >= 0 && alpha <= 1 && size >= 0 && size <= 1;
            if (alpha > 0) assert x > 0 && x < 1 && y > 0 && y < 1;
            dots.add(new double[]{left ? x : 1 - x, y, alpha});
        });
        assert dots.size() == Bubbles.COUNT;
        return dots;
    }

    public static void main(String[] args) {
        for (boolean left : new boolean[]{true, false}) {
            long previous = 5;
            for (double acceleration : new double[]{.2, .5, .95}) {
                Bubbles field = new Bubbles();
                // Compare the same position in the cycle to isolate the number of dots.
                for (int i = 0; i < 240; i++) field.advance(1 / (.27 * acceleration * 240), 0, acceleration);
                long count = frame(field, left).stream().filter(dot -> dot[2] > .1).count();
                assert count > previous;
                previous = count;
            }
            Bubbles easing = new Bubbles();
            for (int i = 0; i < 30; i++) easing.advance(1./60, .5, 0);
            double end = frame(easing, left).get(0)[0];
            easing.advance(1./60, 0, 0);
            assert Math.abs(frame(easing, left).get(0)[0] - end) < .001;
            for (int i = 1; i < 48; i++) easing.advance(1./60, 0, 0);
            assert Math.abs(frame(easing, left).get(0)[0] - (end - .135)) < .001;
            assert easing.moving();
            for (double[] input : new double[][]{{.7,0},{-.8,0},{0,.9},{0,-.6},{.7,-.4}}) {
                Bubbles field = new Bubbles();
                var rest = frame(field, left);
                assert rest.stream().filter(dot -> dot[2] > 0).count() == 5;
                var before = rest;
                boolean incoming = false, outgoing = false;
                for (int step = 0; step < 360; step++) {
                    field.advance(1./60, input[0], input[1]);
                    var after = frame(field, left);
                    for (int i = 0; i < after.size(); i++) {
                        double[] a = before.get(i), b = after.get(i);
                        if (a[2] < .01 && b[2] >= .01) incoming = true;
                        if (a[2] >= .01 && b[2] < .01) outgoing = true;
                        if (a[2] < .01 || b[2] < .01) continue;
                        // Every visible dot, including the original five, must follow the vehicle.
                        if (input[0] != 0) assert (b[0] - a[0]) * input[0] > 0;
                        if (input[1] != 0) assert (b[1] - a[1]) * input[1] > 0;
                    }
                    before = after;
                }
                assert incoming && outgoing;
                for (int i = 0; i < 120; i++) field.advance(1./60, 0, 0);
                var settled = frame(field, left);
                for (int i = 0; i < rest.size(); i++) assert java.util.Arrays.equals(rest.get(i), settled.get(i));
            }
        }
    }
}
