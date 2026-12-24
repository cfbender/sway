package app.sway.cues;

import java.util.Locale;

// Generate the offline preview with the same filter as the service.
public class Trace {
    public static void main(String[] args) {
        System.out.print("const traces=[");
        for (int sensitivity = 0; sensitivity < 3; sensitivity++) {
            Motion m = new Motion();
            m.sensitivity = sensitivity;
            System.out.print("[");
            for (int k = 0; k < 600; k++) {
                double a = k % 150 < 85 ? 1.9 : 0;
                int phase = k / 150;
                double turn = phase == 1 ? -a : phase == 3 ? a : 0;
                double forward = phase == 0 ? a : phase == 2 ? -a : 0;
                m.sample(.02, turn, 0, -forward, 0, 9.81, 0, 0);
                System.out.print("[");
                for (int side : new int[]{1, -1}) {
                    Bubbles.draw(side * m.x, m.y, (inset, height, scale) ->
                            System.out.printf(Locale.ROOT, "[%.4f,%.4f,%.3f],", side * inset, height, scale));
                }
                System.out.print("],");
            }
            System.out.print("],");
        }
        System.out.println("];");
    }
}
