package com.dg.precaldnp.ui;

/** Signed camera X in the A4 coordinate system. Frame 00 is never a depth sample. */
final class PrecalBilateralSweep3250 {
    static final double TARGET = 25.0;
    static final double CENTER = 5.0;
    static final String MODE = "A4_CENTER_LEFT_CENTER_RIGHT";
    private boolean started;
    private int leg;
    private int consecutive;
    private boolean keep;
    private float progress;

    void lost() {
        consecutive = 0;
        keep = false;
    }

    void observe(double x, boolean valid) {
        keep = false;
        if (!valid || !Double.isFinite(x)) {
            lost();
            return;
        }
        if (!started) {
            // Preserve the original frontal capture; wait for a centered starting position.
            started = Math.abs(x) <= 2 * CENTER;
            return;
        }
        if (leg == 3) return;
        if (leg == 1) {
            if (Math.abs(x) <= CENTER) {
                keep = true;
                leg = 2;
            }
        } else {
            boolean atEnd = leg == 0 ? x <= -TARGET : x >= TARGET;
            consecutive = atEnd ? consecutive + 1 : 0;
            if (consecutive == 2) {
                keep = true;
                leg++;
                consecutive = 0;
            }
        }
        double fraction;
        switch (leg) {
            case 0: fraction = -x / TARGET; break;
            case 1: fraction = 1 - Math.abs(x) / TARGET; break;
            case 2: fraction = x / TARGET; break;
            default: progress = 1f; return;
        }
        progress = (float)((leg + Math.max(0, Math.min(0.96, fraction))) / 3);
    }

    boolean keepFrame() { return keep; }
    boolean done() { return leg == 3; }
    float progress() { return progress; }

    String instruction(double x) {
        if (!started) return x > 0 ? "CENTER_FROM_RIGHT" : "CENTER_FROM_LEFT";
        if (done()) return "BILATERAL_CONFIRMED";
        if (consecutive > 0) return leg == 0 ? "HOLD_LEFT" : "HOLD_RIGHT";
        if (leg == 0) return "MOVE_LEFT";
        if (leg == 1) return x > CENTER ? "CENTER_FROM_RIGHT" : "CENTER_FROM_LEFT";
        return "MOVE_RIGHT";
    }

    // Reconstruction refits the guide's four-marker pose with two printed crosses.
    // Allow 5 mm drift per endpoint, but never accept two views on the same side.
    static boolean spansCenter(double left, double right) {
        return left <= -TARGET + CENTER && right >= TARGET - CENTER;
    }

    static boolean central(double x) {
        return Math.abs(x) <= CENTER;
    }
}
