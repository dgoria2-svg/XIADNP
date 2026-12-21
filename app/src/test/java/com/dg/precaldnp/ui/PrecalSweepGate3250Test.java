package com.dg.precaldnp.ui;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

public class PrecalSweepGate3250Test {
    @Test public void onlyMatchingPublicationReleasesStill() throws Exception {
        PrecalSweepGate3250 first = PrecalSweepGate3250.begin("first");
        PrecalSweepGate3250 second = PrecalSweepGate3250.begin("second");
        try {
            assertNull(PrecalSweepGate3250.begin("first"));
            assertNull(PrecalSweepGate3250.find("missing"));
            assertSame(first, PrecalSweepGate3250.find("first"));
            second.finish();
            assertFalse(first.await(10));
            String[] result = new String[1];
            FutureTask<String> reader = new FutureTask<>(() -> first.await(2000) ? result[0] : null);
            new Thread(reader).start();
            result[0] = "ready";
            first.finish();
            assertEquals("ready", reader.get(3, TimeUnit.SECONDS));
            assertNull(PrecalSweepGate3250.find("first"));
        } finally {
            first.finish();
            second.finish();
        }
    }

    @Test public void lateArchiveCleanupCannotReleaseNextJob() throws Exception {
        PrecalSweepGate3250 old = PrecalSweepGate3250.begin("repeat");
        old.finish();
        PrecalSweepGate3250 next = PrecalSweepGate3250.begin("repeat");
        try {
            old.finish();
            assertSame(next, PrecalSweepGate3250.find("repeat"));
            assertFalse(next.await(10));
        } finally {
            next.finish();
        }
        assertTrue(next.await(0));
        assertNull(PrecalSweepGate3250.find("repeat"));
    }
}
