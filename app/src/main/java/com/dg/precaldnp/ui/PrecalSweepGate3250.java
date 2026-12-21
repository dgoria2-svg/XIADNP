package com.dg.precaldnp.ui;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Only live Precal jobs can hold a selected Face still. Preferences own finished results. */
final class PrecalSweepGate3250 {
    private static final ConcurrentHashMap<String, PrecalSweepGate3250> pending =
            new ConcurrentHashMap<>();
    private final String token;
    private final CountDownLatch published = new CountDownLatch(1);

    private PrecalSweepGate3250(String token) {
        this.token = token;
    }

    static PrecalSweepGate3250 begin(String token) {
        PrecalSweepGate3250 job = new PrecalSweepGate3250(token);
        return pending.putIfAbsent(token, job) == null ? job : null;
    }

    static PrecalSweepGate3250 find(String token) {
        return pending.get(token);
    }

    boolean await(long millis) throws InterruptedException {
        return published.await(millis, TimeUnit.MILLISECONDS);
    }

    // Called after in-memory publication, and again in finally for every exit path.
    void finish() {
        published.countDown();
        pending.remove(token, this);
    }
}
