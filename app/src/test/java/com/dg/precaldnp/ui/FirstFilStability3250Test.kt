package com.dg.precaldnp.ui

import com.dg.precaldnp.ui.FirstFilStability3250.Decision.*
import org.junit.Assert.*
import org.junit.Test

class FirstFilStability3250Test {
    private val gate = FirstFilStability3250()

    private fun start() {
        gate.observe(true, 0)
        assertFalse(gate.arm(0))
        gate.observe(true, 100)
        assertTrue(gate.arm(100))
        assertFalse(gate.arm(100))
    }

    @Test fun normalAlignmentFiresOnceAfterOneSecond() {
        start()
        gate.observe(true, 500)
        gate.observe(true, 950)
        assertEquals(WAIT, gate.poll(1099))
        assertEquals(SHOOT, gate.poll(1100))
        assertEquals(IDLE, gate.poll(1101))
    }

    @Test fun severalDroppedFramesPreserveTheOriginalDeadline() {
        start()
        gate.observe(true, 300)
        assertFalse(gate.observe(false, 400))
        assertFalse(gate.observe(false, 500))
        assertFalse(gate.observe(false, 600))
        assertFalse(gate.aligned)
        gate.observe(true, 700)
        gate.observe(true, 900)
        assertEquals(SHOOT, gate.poll(1100))
    }

    @Test fun lossAtDeadlineRequiresTwoFreshConfirmations() {
        start()
        gate.observe(true, 500)
        gate.observe(true, 950)
        gate.observe(false, 1090)
        assertEquals(WAIT, gate.poll(1100))
        gate.observe(true, 1200)
        assertEquals(WAIT, gate.poll(1250))
        gate.observe(true, 1300)
        assertEquals(SHOOT, gate.poll(1300))
    }

    @Test fun staleAlignmentDoesNotFireWhenCameraStops() {
        start()
        gate.observe(true, 500)
        assertEquals(RESET, gate.poll(1100))
        assertFalse(gate.active)
        assertFalse(gate.aligned)
    }

    @Test fun longGapRequiresANewFullCountdown() {
        start()
        gate.observe(false, 200)
        assertTrue(gate.observe(true, 601))
        assertFalse(gate.arm(601))
        gate.observe(true, 700)
        assertTrue(gate.arm(700))
        gate.observe(true, 1100)
        assertEquals(WAIT, gate.poll(1100))
        gate.observe(true, 1500)
        assertEquals(SHOOT, gate.poll(1700))
    }

    @Test fun intermittentFramesCannotExtendTheWaitIndefinitely() {
        start()
        gate.observe(true, 500)
        gate.observe(true, 950)
        gate.observe(false, 1000)
        assertEquals(WAIT, gate.poll(1100))
        gate.observe(true, 1250)
        gate.observe(false, 1300)
        gate.observe(true, 1500)
        assertEquals(RESET, gate.poll(1600))
        assertEquals(IDLE, gate.poll(1650))
    }

    @Test fun pauseOrRetryCancelsThePendingShot() {
        start()
        gate.observe(true, 500)
        gate.observe(true, 900)
        gate.reset()
        assertEquals(IDLE, gate.poll(1100))
        gate.observe(true, 1200)
        assertFalse(gate.arm(1200))
    }

    @Test fun lateCallbackCannotShootAfterDeadline() {
        start()
        for(t in 300L..1500L step 200L) gate.observe(true,t)
        assertEquals(RESET, gate.poll(1601))
    }
}
