package com.dg.precaldnp.ui;

/** Camera displacement relative to the first valid A4 pose of this sweep. */
final class PrecalBilateralSweep3250 {
    static final double TARGET = 25.0;
    static final double MAX_VERTICAL = 20.0;
    static final String MODE = "RELATIVE_CONTINUOUS_LEFT_RIGHT";
    private boolean left;
    private boolean done;
    private float progress;
    private double closest = Double.POSITIVE_INFINITY;
    private String waypoint;

    void lost() { waypoint = null; }

    void observe(double dx, boolean valid) {
        waypoint = null;
        if (done || !valid || !Double.isFinite(dx)) return;
        if (!left) {
            progress = (float)(Math.min(TARGET, Math.max(0, -dx)) / (3 * TARGET));
            if (dx <= -TARGET) {
                left = true;
                waypoint = "LEFT";
            }
            return;
        }
        if (dx >= TARGET) {
            waypoint = "RIGHT";
            done = true;
            progress = 1f;
            return;
        }
        // Keep replacing the middle sample as we get closer, without a stop or a center gate.
        if (Math.abs(dx) < closest) {
            closest = Math.abs(dx);
            waypoint = "MIDDLE";
        }
        progress = (float)((2 * TARGET + Math.max(-TARGET, dx)) / (3 * TARGET));
    }

    String waypoint() { return waypoint; }
    boolean done() { return done; }
    float progress() { return progress; }
    String instruction() {
        if (done) return "BILATERAL_CONFIRMED";
        return left ? "MOVE_RIGHT" : "MOVE_LEFT";
    }

    // Allow a 5 mm difference between the live and reconstructed endpoint poses.
    static boolean spansCenter(double leftDx, double rightDx) {
        return leftDx <= -TARGET + 5 && rightDx >= TARGET - 5;
    }

    static int nearestMiddle(double[] dx, int leftIndex, int rightIndex) {
        if (leftIndex >= rightIndex || !spansCenter(dx[leftIndex], dx[rightIndex])) return -1;
        int best = -1;
        for (int i = leftIndex + 1; i < rightIndex; i++) {
            if (dx[i] > dx[leftIndex] && dx[i] < dx[rightIndex] &&
                    (best < 0 || Math.abs(dx[i]) < Math.abs(dx[best]))) best = i;
        }
        return best;
    }
}
