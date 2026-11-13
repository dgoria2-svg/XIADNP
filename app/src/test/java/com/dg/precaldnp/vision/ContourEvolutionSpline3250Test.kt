package com.dg.precaldnp.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class ContourEvolutionSpline3250Test {
    private val pxmm3250 = 10.0
    private val n3250 = 800

    private fun ellipse3250(): List<SignedEdgeGeometry3250.Point3250> =
        (0 until n3250).map { i3250 ->
            val a3250 = 2.0 * PI * i3250 / n3250
            SignedEdgeGeometry3250.Point3250(
                275.0 + 300.0 * cos(a3250),
                235.0 + 205.0 * sin(a3250)
            )
        }

    private fun excursion3250(
        input3250: List<SignedEdgeGeometry3250.Point3250>,
        index3250: Int,
        depthMm3250: Double
    ): List<SignedEdgeGeometry3250.Point3250> {
        val copy3250 = input3250.toMutableList()
        val p3250 = input3250[index3250]
        val angle3250 = 2.0 * PI * index3250 / n3250
        copy3250[index3250] = SignedEdgeGeometry3250.Point3250(
            p3250.x3250 - depthMm3250 * pxmm3250 * cos(angle3250),
            p3250.y3250 - depthMm3250 * pxmm3250 * sin(angle3250)
        )
        return copy3250
    }

    @Test fun preservesSmoothEllipse3250() {
        val points3250 = ellipse3250()
        val result3250 = ContourEvolutionSpline3250.correct3250(points3250, pxmm3250)
        assertEquals("no_excursions", result3250.reason3250)
        assertEquals(points3250, result3250.points3250)
        assertTrue(result3250.runs3250.isEmpty())
    }

    @Test fun repairsOutAndBackWithinClosedContour3250() {
        val original3250 = ellipse3250()
        val damaged3250 = excursion3250(original3250, 123, 0.9)
        val result3250 = ContourEvolutionSpline3250.correct3250(damaged3250, pxmm3250)
        assertEquals(n3250, result3250.points3250.size)
        assertEquals("corrected", result3250.reason3250)
        assertTrue(result3250.runs3250.isNotEmpty())
        val restored3250 = result3250.points3250[123]
        val expected3250 = original3250[123]
        assertTrue(kotlin.math.hypot(
            restored3250.x3250 - expected3250.x3250,
            restored3250.y3250 - expected3250.y3250
        ) / pxmm3250 < 0.30)
    }

    @Test fun worksAcrossCircularIndexSeam3250() {
        val baseline3250 = ellipse3250()
        val damaged3250 = excursion3250(baseline3250, 0, 0.9)
        val result3250 = ContourEvolutionSpline3250.correct3250(damaged3250, pxmm3250)
        assertEquals(n3250, result3250.points3250.size)
        assertEquals("corrected", result3250.reason3250)
        assertTrue(result3250.points3250[0] != damaged3250[0])
    }

    @Test fun doesNotReconstructBroadGeometricChange3250() {
        val original3250 = ellipse3250()
        val altered3250 = original3250.mapIndexed { i3250, p3250 ->
            val angle3250 = 2.0 * PI * i3250 / n3250
            val bump3250 = if (i3250 in 130..190)
                0.8 * sin(PI * (i3250 - 130) / 60.0) else 0.0
            SignedEdgeGeometry3250.Point3250(
                p3250.x3250 + bump3250 * pxmm3250 * cos(angle3250),
                p3250.y3250 + bump3250 * pxmm3250 * sin(angle3250)
            )
        }
        val result3250 = ContourEvolutionSpline3250.correct3250(altered3250, pxmm3250)
        assertEquals(altered3250, result3250.points3250)
    }

    @Test fun preservesGenuineSharpBoxCorners3250() {
        val side3250 = 200
        val rectangle3250 = (0 until side3250).map { i3250 ->
            SignedEdgeGeometry3250.Point3250(i3250 * 2.0, 0.0)
        } + (0 until side3250).map { i3250 ->
            SignedEdgeGeometry3250.Point3250(400.0, i3250 * 2.0)
        } + (0 until side3250).map { i3250 ->
            SignedEdgeGeometry3250.Point3250(400.0 - i3250 * 2.0, 400.0)
        } + (0 until side3250).map { i3250 ->
            SignedEdgeGeometry3250.Point3250(0.0, 400.0 - i3250 * 2.0)
        }
        val result3250 = ContourEvolutionSpline3250.correct3250(rectangle3250, pxmm3250)
        assertEquals("no_excursions", result3250.reason3250)
        assertEquals(rectangle3250, result3250.points3250)
    }

    @Test fun reconstructsAllThreeTesterScaleExcursions3250() {
        val original3250 = ellipse3250()
        // Amplitudes y sectores extraidos del analisis vectorial de los tres
        // PDF de testers, sobre contornos sinteticos sin datos personales.
        val cases3250 = listOf(
            Triple("2", 586, 0.715),
            Triple("123", 163, 0.311),
            Triple("100", 36, 0.394)
        )
        for ((job3250, index3250, amplitude3250) in cases3250) {
            val damaged3250 = excursion3250(original3250, index3250, amplitude3250)
            val corrected3250 = ContourEvolutionSpline3250.correct3250(damaged3250, pxmm3250)
            assertEquals("FIL " + job3250, "corrected", corrected3250.reason3250)
            assertEquals(n3250, corrected3250.points3250.size)
            val before3250 = original3250[index3250]
            val after3250 = corrected3250.points3250[index3250]
            assertTrue(
                "FIL " + job3250 + " salto no corregido",
                kotlin.math.hypot(
                    before3250.x3250 - after3250.x3250,
                    before3250.y3250 - after3250.y3250
                ) / pxmm3250 < 0.20
            )
            assertTrue(corrected3250.runs3250.any { run3250 ->
                val first3250 = run3250.firstAnchor3250
                val last3250 = run3250.lastAnchor3250
                if (first3250 <= last3250) {
                    index3250 > first3250 && index3250 < last3250
                } else {
                    index3250 > first3250 || index3250 < last3250
                }
            })
        }
    }

    @Test fun refusesInvalidScale3250() {
        val points3250 = ellipse3250()
        val result3250 = ContourEvolutionSpline3250.correct3250(points3250, 0.0)
        assertEquals("invalid_input", result3250.reason3250)
        assertEquals(points3250, result3250.points3250)
    }
}
