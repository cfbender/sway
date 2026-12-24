package app.sway.cues;

import java.util.Locale;

// Generate the offline preview with the same filter as the service.
public class Trace {
    public static void main(String[] args) {
        System.out.print("const seeds=[");
        for (int side : new int[]{1,-1}) {
            Bubbles.seeds(side == 1, (u, v, size, base) ->
                    System.out.printf(Locale.ROOT, "[%d,%.5f,%.5f,%.2f,%.0f],", side, u, v, size, base));
        }
        System.out.print("],traces=[");
        for (int sensitivity = 0; sensitivity <= 100; sensitivity++) {
            Motion m = new Motion();
            m.sensitivity = sensitivity / 50.;
            System.out.print("[");
            for (int k = 0; k < 600; k++) {
                double turn = pulse(k, 15, 110, 1.65) - pulse(k, 120, 335, 2.3);
                double forward = pulse(k, 310, 440, 2) - pulse(k, 465, 540, 1.7);
                m.sample(.02, turn, 0, -forward, 0, 9.81, 0, 0);
                System.out.print(Math.round(m.x * 10000) + "," + Math.round(m.y * 10000) + ",");
            }
            System.out.print("],");
        }
        System.out.println("];");
    }

    private static double pulse(int k, int start, int end, double peak) {
        if (k <= start || k >= end) return 0;
        return peak * Math.sin(Math.PI * (k - start) / (end - start));
    }
}
