package com.dg.precaldnp.vision

import org.junit.Assert.*
import org.junit.Test

class PrecalWorkAreaTest3250 {
    @Test fun includesEntirePrintedFrameBoxWithoutShrinkingMeasurement3250() {
        // Nominal marker targets from the existing 2160 rectification.
        val area = PrecalWorkArea3250.bounds3250(
            148.96551513671875, 148.96551513671875,
            2011.034423828125, 2011.034423828125, 2160, 2160)
        assertEquals(-47, area.left3250)
        assertEquals(0, area.top3250)
        assertEquals(2254, area.width3250)
        assertEquals(3265, area.height3250)
        val h = area.shiftHomography3250(doubleArrayOf(2.0, 0.1, -500.0,
            0.2, 3.0, -1200.0, 0.0001, 0.0002, 1.0))
        // Translation in projective coordinates must affect the whole first row.
        assertArrayEquals(doubleArrayOf(2.0047, 0.1094, -453.0,
            0.2, 3.0, -1200.0, 0.0001, 0.0002, 1.0), h, 1e-10)
        // Fixed integer translation preserves all distances and original crop pixels.
        assertEquals(1127.0, 1080.0 - area.left3250, 0.0)
    }

    @Test fun refusesInvalidGeometryInsteadOfCreatingUnboundedAllocation3250() {
        assertThrows(IllegalArgumentException::class.java) {
            PrecalWorkArea3250.bounds3250(0.0, 0.0, Double.NaN, 2000.0, 2160, 2160)
        }
        assertThrows(IllegalArgumentException::class.java) {
            PrecalWorkArea3250.bounds3250(100.0, 100.0, 100.0, 2000.0, 2160, 2160)
        }
    }
}
