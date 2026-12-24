package app.sway.cues;

final class Motion {
    double x, y;
    private double lateral, forward, hold;
    double sensitivity = 1;

    void reset() {
        x = y = lateral = forward = hold = 0;
    }

    // Inputs in screen coordinates: right, top, out of the glass. Project
    // onto the road plane so an upright phone still sees forward motion.
    void sample(double dt, double ax, double ay, double az,
                double gx, double gy, double gz, double spin) {
        double length = Math.hypot(gy, gz);
        double gravity = Math.hypot(gx, length);
        if (length < 3 || spin > 0.65) hold = 0.32;
        double right = 0, ahead = 0;
        if (hold > 0) {
            hold -= dt;
        } else {
            ahead = (ay * gz - az * gy) / length;
            right = (ax * length - gx * (ay * gy + az * gz) / length) / gravity;
        }

        // Limit short impulses before smoothing; apply the threshold after
        // smoothing so opposite halves of a hand shake cancel each other.
        // Above Strong, boost sustained motion without shortening the hand-shake filter.
        double filter = Math.min(sensitivity, 2);
        double boost = Math.max(0, sensitivity - 2) / 2;
        double mix = 1 - Math.exp(-dt / (0.26 - filter * 0.06));
        lateral += (clip(right) - lateral) * mix;
        forward += (clip(ahead) - forward) * mix;
        double ease = 1 - Math.exp(-dt / 0.105);
        double threshold = 0.42 - 0.13 * filter - 0.06 * boost;
        double gain = 0.55 + filter * 0.2;
        x += (-response(lateral, threshold, gain) * (1 + boost) - x) * ease;
        y += (response(forward, threshold, gain) * (1 + boost) - y) * ease;
    }

    private static double clip(double a) { return Math.max(-3, Math.min(3, a)); }

    private static double response(double a, double threshold, double gain) {
        return Math.copySign(Math.tanh(Math.max(0, Math.abs(a) - threshold) * gain), a);
    }
}
