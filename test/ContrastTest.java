package app.sway.cues;

import java.nio.ByteBuffer;

public class ContrastTest {
    public static void main(String[] args) {
        ByteBuffer frame = ByteBuffer.allocate(32 * 5);
        for (int value : new int[]{0, 155, 255}) {
            for (int y = 0; y < 5; y++) for (int x = 0; x < 6; x++) {
                int p = 32 * y + x * 4;
                for (int channel = 0; channel < 3; channel++)
                    frame.put(p + channel, (byte) (x == 2 && y == 2 ? 255 - value : value));
            }
            for (boolean prior : new boolean[]{true, false}) {
                boolean expected = value == 155 ? prior : value == 255;
                assert Contrast.light(frame, 6, 5, 32, 4, 2, 2, 2, prior) == expected;
                assert Contrast.light(frame, 6, 5, 32, 4, 5, 0, 1, prior) == expected;
            }
        }
    }
}
