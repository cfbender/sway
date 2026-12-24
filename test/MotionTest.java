package app.sway.cues;

public class MotionTest {
    public static void main(String[] args) {
        double last = 0;
        for (int percent = 0; percent <= 200; percent++) {
            Motion m = new Motion();
            m.sensitivity = percent / 50.;
            for (int i = 0; i < 25; i++) m.sample(.02, -1, 0, 0, 0, 9.81, 0, 0);
            assert m.x > last && m.x < (percent <= 100 ? 1 : 2);
            last = m.x;
        }
        Motion boosted = new Motion();
        boosted.sensitivity = 4;
        for (int i = 0; i < 75; i++) boosted.sample(.02, .14, 0, -2, 0, 9.81, 0, 0);
        assert boosted.x < -.07 && boosted.y > 1.8;
        boosted.reset();
        for (int i = 0; i < 75; i++) boosted.sample(.02, .08, 0, -.08, 0, 9.81, 0, 0);
        assert boosted.x == 0 && boosted.y == 0;
        for (int hz : new int[]{25, 50, 100}) {
            Motion m = new Motion();
            double dt = 1.0 / hz;
            for (int i = 0; i < hz * 3; i++) {
                m.sample(dt, 1.2 * Math.sin(i * 16 * Math.PI / hz), 0, .2, 0, 9.81, 0, 0);
                assert Math.abs(m.x) < .01 && m.y == 0;
            }
            for (int i = 0; i < hz; i++) m.sample(dt, 3, 1, -2, 0, 9.81, 0, 1.4);
            assert Math.abs(m.x) < .01 && m.y == 0;
            for (double angle : new double[]{0, .6, Math.PI / 2}) {
                double s = Math.sin(angle), c = Math.cos(angle);
                for (int direction : new int[]{1, -1}) {
                    for (int i = 0; i < hz; i++) {
                        m.sample(dt, direction * 1.5, direction * 2 * c, -direction * 2 * s, 0, 9.81 * s, 9.81 * c, .15);
                    }
                    assert m.x * direction < -.55 && m.y * direction > .7;
                    for (int i = 0; i < hz; i++) m.sample(dt, 0, 0, 0, 0, 9.81, 0, 0);
                    assert Math.abs(m.x) < .01 && Math.abs(m.y) < .01;
                }
            }
        }
    }
}
