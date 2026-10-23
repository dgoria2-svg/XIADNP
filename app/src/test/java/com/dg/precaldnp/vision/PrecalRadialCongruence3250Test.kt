package com.dg.precaldnp.vision

import org.junit.Assert.*
import org.junit.Test

class PrecalRadialCongruence3250Test {
    @Test fun saltaDe21a50DescartaIslaLejana3250() {
        val result = PrecalRadialCongruence3250.classify3250(
            floatArrayOf(20f, 20f, 21f, 50f, 50f),
            jumpTolerancePx3250 = 5f,
            minRun3250 = 3
        )
        assertEquals(3, result.validCount3250)
        assertEquals(2, result.rejectedCount3250)
        assertArrayEquals(floatArrayOf(20f, 20f, 21f), result.accepted3250.copyOfRange(0, 3), .0001f)
        assertTrue(result.accepted3250[3].isNaN())
        assertTrue(result.accepted3250[4].isNaN())
    }

    @Test fun uneContinuidadCircular799a0SinInventarHuecos3250() {
        val source = FloatArray(800) { Float.NaN }
        source[798] = 20f
        source[799] = 20f
        source[0] = 21f
        source[100] = 50f
        source[101] = 50f
        val result = PrecalRadialCongruence3250.classify3250(source, 5f, 3)
        assertEquals(3, result.validCount3250)
        assertEquals(2, result.rejectedCount3250)
        assertTrue(result.accepted3250[0].isFinite())
        assertTrue(result.accepted3250[799].isFinite())
        assertTrue(result.accepted3250[100].isNaN())
    }

    @Test fun todosVaciosProducenSinEvidencia3250() {
        val result = PrecalRadialCongruence3250.classify3250(
            FloatArray(800) { Float.NaN }, 5f, 3)
        assertEquals(0, result.validCount3250)
        assertEquals(0, result.rejectedCount3250)
        assertTrue(result.states3250.all {
            it == PrecalRadialCongruence3250.State3250.NO_EVIDENCE
        })
    }

    @Test fun empateNoDecidePorDistancia3250() {
        val result = PrecalRadialCongruence3250.classify3250(
            floatArrayOf(20f,20f,20f,Float.NaN,50f,50f,50f), 5f, 3)
        assertEquals(6, result.validCount3250)
        assertEquals(2, result.retainedRuns3250)
    }
}
