package com.dg.precaldnp.vision

import android.graphics.Rect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Medicion FACE posterior a la fusion blanco/verde/celeste.
 *
 * La mascara Precal solo localiza corredores: NO aporta votos de ancho.
 * El ancho proviene EXCLUSIVAMENTE de pixeles DNP (1) y RECOVERED (2)
 * presentes en la seleccion fusionada. No estira ni reconstruye el FIL.
 */
object FaceFusedGeometry3250 {
    data class EyeMeasure3250(
        val eye3250: String,
        val valid3250: Boolean,
        val reason3250: String,
        val projectedWidthPx3250: Float = Float.NaN,
        val measuredWidthPx3250: Float = Float.NaN,
        val facePxmm3250: Float = Float.NaN,
        val leftXGlobal3250: Float = Float.NaN,
        val rightXGlobal3250: Float = Float.NaN,
        val leftRows3250: Int = 0,
        val rightRows3250: Int = 0,
        val leftSpanPx3250: Int = 0,
        val rightSpanPx3250: Int = 0
    )

    private data class Wall3250(val x3250: Int, val rows3250: Int, val span3250: Int, val direct3250: Int)

    fun measure3250(
        eye3250: String,
        frame3250: PrecalGuidedEvidence3250.Frame3250,
        fused3250: PrecalGuidedEvidence3250.Result3250,
        eyeRoiGlobal3250: Rect,
        hboxMm3250: Float
    ): EyeMeasure3250 {
        fun fail3250(reason3250: String) = EyeMeasure3250(eye3250, false, reason3250)
        val w3250 = frame3250.width3250
        val h3250 = frame3250.height3250
        if (w3250 <= 0 || h3250 <= 0 || fused3250.width3250 != w3250 ||
            fused3250.height3250 != h3250 || !hboxMm3250.isFinite() || hboxMm3250 <= 1f
        ) return fail3250("invalid_fusion_or_hbox")
        val left3250 = max(0, eyeRoiGlobal3250.left - frame3250.roiLeft3250)
        val right3250 = min(w3250, eyeRoiGlobal3250.right - frame3250.roiLeft3250)
        val top3250 = max(0, eyeRoiGlobal3250.top - frame3250.roiTop3250)
        val bottom3250 = min(h3250, eyeRoiGlobal3250.bottom - frame3250.roiTop3250)
        if (right3250 - left3250 < 80 || bottom3250 - top3250 < 50) return fail3250("roi_too_small")

        // Limites de la proyeccion ya aplicada; sirven solo para localizar el agujero.
        var minX3250 = right3250
        var maxX3250 = left3250
        var minY3250 = bottom3250
        var maxY3250 = top3250
        val prior3250 = frame3250.fitMaskU83250
        for (y3250 in top3250 until bottom3250) {
            val row3250 = y3250 * w3250
            for (x3250 in left3250 until right3250) {
                if (prior3250[row3250 + x3250].toInt() == 0) continue
                minX3250 = min(minX3250, x3250)
                maxX3250 = max(maxX3250, x3250)
                minY3250 = min(minY3250, y3250)
                maxY3250 = max(maxY3250, y3250)
            }
        }
        if (maxX3250 <= minX3250 || maxY3250 <= minY3250)
            return fail3250("no_projected_prior")
        val projectedW3250 = (maxX3250 - minX3250).toFloat()
        if (projectedW3250 < 70f) return fail3250("projected_width_too_small")

        // Franja central: evita que extremos superior/inferior de aro curvado
        // determinen una supuesta pared vertical. La referencia celeste nunca vota.
        val midY3250 = (minY3250 + maxY3250) / 2
        val halfY3250 = max(12, ((maxY3250 - minY3250) * 0.30f).roundToInt())
        val yStart3250 = max(top3250, midY3250 - halfY3250)
        val yEnd3250 = min(bottom3250 - 1, midY3250 + halfY3250)
        val radiusX3250 = max(8, (projectedW3250 * 0.085f).roundToInt())
        val supportRadius3250 = 2
        val origins3250 = fused3250.origins3250

        fun detectWall3250(anchorX3250: Int): Wall3250? {
            val lo3250 = max(left3250, anchorX3250 - radiusX3250)
            val hi3250 = min(right3250 - 1, anchorX3250 + radiusX3250)
            val observations3250 = ArrayList<Triple<Int, Int, Int>>()
            for (y3250 in yStart3250..yEnd3250) {
                val row3250 = y3250 * w3250
                for (x3250 in lo3250..hi3250) {
                    val origin3250 = origins3250[row3250 + x3250].toInt()
                    if (origin3250 == 1 || origin3250 == 2)
                        observations3250.add(Triple(x3250, y3250, origin3250))
                }
            }
            var best3250: Wall3250? = null
            var bestQuality3250 = Float.NEGATIVE_INFINITY
            for (x3250 in lo3250..hi3250) {
                val rows3250 = HashSet<Int>()
                var direct3250 = 0
                for ((xx3250, yy3250, origin3250) in observations3250) {
                    if (abs(xx3250 - x3250) <= supportRadius3250) {
                        rows3250.add(yy3250)
                        if (origin3250 == 1) direct3250++
                    }
                }
                if (rows3250.isEmpty()) continue
                val span3250 = rows3250.maxOrNull()!! - rows3250.minOrNull()!!
                val support3250 = rows3250.size
                val quality3250 = support3250.toFloat() +
                    min(span3250, 70) * 0.04f +
                    min(direct3250, support3250 * 3) * 0.025f
                if (quality3250 > bestQuality3250) {
                    bestQuality3250 = quality3250
                    best3250 = Wall3250(x3250, support3250, span3250, direct3250)
                }
            }
            return best3250
        }

        val leftWall3250 = detectWall3250(minX3250)
            ?: return fail3250("no_observed_left_wall")
        val rightWall3250 = detectWall3250(maxX3250)
            ?: return fail3250("no_observed_right_wall")
        val observedW3250 = (rightWall3250.x3250 - leftWall3250.x3250).toFloat()
        val requiredSpan3250 = max(10, ((maxY3250 - minY3250) * 0.10f).roundToInt())
        val minRows3250 = 10
        val valid3250 =
            leftWall3250.rows3250 >= minRows3250 &&
            rightWall3250.rows3250 >= minRows3250 &&
            leftWall3250.span3250 >= requiredSpan3250 &&
            rightWall3250.span3250 >= requiredSpan3250 &&
            observedW3250 > 0f &&
            observedW3250 / projectedW3250 in 0.84f..1.16f
        val reason3250 = when {
            leftWall3250.rows3250 < minRows3250 || rightWall3250.rows3250 < minRows3250 ->
                "insufficient_observed_rows"
            leftWall3250.span3250 < requiredSpan3250 || rightWall3250.span3250 < requiredSpan3250 ->
                "insufficient_vertical_span"
            observedW3250 <= 0f -> "invalid_observed_width"
            observedW3250 / projectedW3250 !in 0.84f..1.16f -> "observed_projected_disagreement"
            else -> "observed_bilateral_walls"
        }
        return EyeMeasure3250(
            eye3250, valid3250, reason3250,
            projectedWidthPx3250 = projectedW3250,
            measuredWidthPx3250 = observedW3250,
            facePxmm3250 = if (valid3250) observedW3250 / hboxMm3250 else Float.NaN,
            leftXGlobal3250 = leftWall3250.x3250 + frame3250.roiLeft3250.toFloat(),
            rightXGlobal3250 = rightWall3250.x3250 + frame3250.roiLeft3250.toFloat(),
            leftRows3250 = leftWall3250.rows3250,
            rightRows3250 = rightWall3250.rows3250,
            leftSpanPx3250 = leftWall3250.span3250,
            rightSpanPx3250 = rightWall3250.span3250
        )
    }
}
