package app.sway.cues;

import java.util.ArrayList;

public class BubblesTest {
    public static void main(String[] args) {
        for (int x = -10; x <= 10; x++) {
            for (int y = -10; y <= 10; y++) {
                ArrayList<Double> rows = new ArrayList<>();
                Bubbles.draw(x / 10., y / 10., (inset, height, scale) -> {
                    assert inset > 0 && inset < 1 && height > 0 && height < 1;
                    assert scale > 0 && scale <= 1;
                    rows.add(height);
                });
                assert rows.size() >= 4;
                if (x == 0 && y == 0) assert rows.size() == 4;
                if (Math.abs(x) >= 5 && y == 0) assert rows.size() == 9;
                if (x == 0 && y == 5) assert rows.get(0) < .1 && rows.get(4) > .9;
            }
        }
    }
}
