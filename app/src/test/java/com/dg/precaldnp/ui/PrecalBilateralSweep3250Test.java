package com.dg.precaldnp.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class PrecalBilateralSweep3250Test {
    private static PrecalBilateralSweep3250 runPath(double... values) {
        PrecalBilateralSweep3250 s = new PrecalBilateralSweep3250();
        for (double dx : values) s.observe(dx, true);
        return s;
    }

    @Test public void singleSampleAtEachEndAndNoCenterStop() {
        PrecalBilateralSweep3250 s = runPath(0, -15, -25);
        assertEquals("LEFT", s.waypoint());
        assertEquals("MOVE_RIGHT", s.instruction());
        s.observe(-11, true);
        s.observe(8, true);
        assertEquals("MIDDLE", s.waypoint());
        s.observe(19, true);
        assertNull(s.waypoint());
        s.observe(25, true);
        assertTrue(s.done() && s.progress() == 1f);
        assertEquals("RIGHT", s.waypoint());
    }

    @Test public void shiftedStartAndClosestMeasuredView() {
        double[] x = {13, 1, -12, 2, 20, 38};
        double[] dx = new double[x.length];
        for (int i = 0; i < x.length; i++) dx[i] = x[i] - x[0];
        assertTrue(runPath(dx).done());
        assertEquals(4, PrecalBilateralSweep3250.nearestMiddle(dx, 2, 5));
    }

    @Test public void rejectsOneSidedOrReversedMotion() {
        assertFalse(runPath(0, 9, 25, 40).done());
        assertFalse(runPath(0, -25, -43, 0).done());
        assertFalse(runPath(0, 25, 0, -25).done());
        assertFalse(PrecalBilateralSweep3250.spansCenter(6,41));
    }

    @Test public void ignoreInvalidEndsAndKeepLeftAfterTrackingLoss() {
        PrecalBilateralSweep3250 s = runPath(0);
        s.observe(-28,false);
        assertEquals("MOVE_LEFT",s.instruction());
        s.observe(-26,true);
        s.lost();
        assertNull(s.waypoint());
        assertEquals("MOVE_RIGHT",s.instruction());
        s.observe(8,true);
        s.observe(27,false);
        assertFalse(s.done());
        s.observe(26,true);
        assertTrue(s.done());
    }

    @Test public void noInventedMiddleOrOutsideView() {
        assertEquals(-1, PrecalBilateralSweep3250.nearestMiddle(new double[]{-25,25},0,1));
        assertEquals(-1, PrecalBilateralSweep3250.nearestMiddle(new double[]{-25,-31,26},0,2));
        assertEquals(2, PrecalBilateralSweep3250.nearestMiddle(new double[]{-25,-10,7,26},0,3));
    }
}
