package com.dg.precaldnp.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class PrecalBilateralSweep3250Test {
    private static PrecalBilateralSweep3250 runPath(double... values) {
        PrecalBilateralSweep3250 sweep = new PrecalBilateralSweep3250();
        for (double x : values) sweep.observe(x, true);
        return sweep;
    }

    @Test public void originalUnilateralCaptureCannotComplete() {
        assertFalse(runPath(6.8,7.2,8.4,11.4,12.4,14.2,19.9,21.1,26.9,30.4,32.2,36.1,39.6,40.3,41.8).done());
        assertFalse(runPath(0,-25,-28,-26,-25).done());
        assertFalse(runPath(-25,-26,0,25,26).done());
    }

    @Test public void requiresObservedCenterAfterLeft() {
        PrecalBilateralSweep3250 s = runPath(0,-25,-26,-9,9,25,26);
        assertFalse(s.done());
        assertEquals("CENTER_FROM_RIGHT",s.instruction(26));
        s.observe(5,true);
        assertTrue(s.keepFrame());
        s.observe(25,true);
        assertFalse(s.done());
        s.observe(26,true);
        assertTrue(s.done());
    }

    @Test public void lossAndInvalidGeometryBreakConfirmation() {
        PrecalBilateralSweep3250 s = runPath(0,-25);
        s.lost();
        s.observe(-25,true);
        assertEquals("HOLD_LEFT",s.instruction(-25));
        s.observe(-26,true);
        s.observe(0,false);
        assertEquals("CENTER_FROM_LEFT",s.instruction(-10));
        s.observe(0,true);
        s.observe(25,true);
        s.observe(26,false);
        s.observe(26,true);
        assertFalse(s.done());
        s.observe(26,true);
        assertTrue(s.done());
    }

    @Test public void retainsAllThreeWaypoints() {
        PrecalBilateralSweep3250 s = new PrecalBilateralSweep3250();
        int kept = 0;
        for (double x : new double[]{7,0,-12,-25,-26,-17,-3,7,19,25,25}) {
            s.observe(x,true);
            if (s.keepFrame()) kept++;
        }
        assertEquals(3,kept);
        assertTrue(s.done() && s.progress()==1f);
    }

    @Test public void onlyOppositeSidesAndMeasuredCenterQualify() {
        assertTrue(PrecalBilateralSweep3250.spansCenter(-25,25));
        assertTrue(PrecalBilateralSweep3250.spansCenter(-20,20));
        assertFalse(PrecalBilateralSweep3250.spansCenter(-15,35));
        assertFalse(PrecalBilateralSweep3250.spansCenter(6,41));
        assertFalse(PrecalBilateralSweep3250.spansCenter(25,-25));
        assertTrue(PrecalBilateralSweep3250.central(-5));
        assertFalse(PrecalBilateralSweep3250.central(6));
    }
}
