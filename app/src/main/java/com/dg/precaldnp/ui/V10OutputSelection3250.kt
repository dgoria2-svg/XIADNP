package com.dg.precaldnp.ui

import android.graphics.PointF
import com.dg.precaldnp.facepipeline.seed.GlobalFilRegistration3250

/** V10 conserva juntos el contorno colocado, su escala y su origen por ojo. */
object V10OutputSelection3250 {
    data class EyeInput3250(
        val result3250: GlobalFilRegistration3250.Result3250,
        val roiLeft3250: Int,
        val roiTop3250: Int,
        val pupilGlobal3250: PointF
    )

    data class Output3250(
        val metricFit3250: DnpFacePipeline3250.FitPack3250,
        val bridgeFit3250: DnpFacePipeline3250.FitPack3250,
        val drawableFit3250: DnpFacePipeline3250.FitPack3250
    )

    private data class Eye3250(
        val points3250: List<PointF>, val scale3250: Float,
        val metricReady3250: Boolean, val source3250: String,
        val status3250: String, val reason3250: String
    )

    private fun usable3250(points3250: List<PointF>, scale3250: Float): Boolean =
        scale3250.isFinite() && scale3250 > 1e-6f &&
                points3250.size >= 16 && points3250.all { it.x.isFinite() && it.y.isFinite() } &&
                points3250.maxOf { it.x } - points3250.minOf { it.x } > 1f &&
                points3250.maxOf { it.y } - points3250.minOf { it.y } > 1f

    private fun eye3250(side3250: String, input3250: EyeInput3250): Eye3250 {
        val result3250 = input3250.result3250
        val valid3250 = result3250.available3250 && result3250.eye3250 == side3250 &&
                usable3250(result3250.transformedFilPtsPx3250, result3250.scalePxPerMm3250)
        // Sin rescate de V9: una pose V10 invalida no debe dibujar un FIL alternativo.
        val local3250 = if (valid3250) result3250.transformedFilPtsPx3250 else emptyList()
        val scale3250 = if (valid3250) result3250.scalePxPerMm3250 else Float.NaN
        val global3250 = if (usable3250(local3250, scale3250)) local3250.map {
            PointF(it.x + input3250.roiLeft3250, it.y + input3250.roiTop3250)
        } else emptyList()
        return Eye3250(global3250, scale3250, valid3250,
            if (valid3250) "V10_COMPOSED_POLYLINES" else "V10_INVALID_NO_FALLBACK",
            if (valid3250) "OFFICIAL_VALID" else "MANUAL_REQUIRED", result3250.reason3250)
    }

    fun select3250(od3250: EyeInput3250, oi3250: EyeInput3250): Output3250 {
        var odEye3250 = eye3250("OD", od3250)
        var oiEye3250 = eye3250("OI", oi3250)
        // Sin espejo sintetico ni rescate entre ojos: cada ojo conserva
        // exclusivamente la geometria compensada observada y validada.
        fun fit3250(metrics3250: Boolean, bridge3250: Boolean = false): DnpFacePipeline3250.FitPack3250 {
            fun eligible3250(eye3250: Eye3250) = when {
                metrics3250 -> eye3250.metricReady3250
                bridge3250 -> DnpMetricAuthority3250.bridge3250(eye3250.status3250, eye3250.source3250)
                else -> true
            }
            val odPts3250 = odEye3250.points3250.takeIf {
                it.size >= 16 && eligible3250(odEye3250)
            }
            val oiPts3250 = oiEye3250.points3250.takeIf {
                it.size >= 16 && eligible3250(oiEye3250)
            }
            fun scale3250(eye3250: Eye3250) = eye3250.scale3250.takeIf {
                it.isFinite() && it > 1e-6f && eligible3250(eye3250)
            } ?: Float.NaN
            val odScale3250 = scale3250(odEye3250)
            val oiScale3250 = scale3250(oiEye3250)
            val scales3250 = listOf(odScale3250, oiScale3250).filter { it.isFinite() }
            return DnpFacePipeline3250.FitPack3250(
                pxPerMmFaceD = if (scales3250.isNotEmpty()) scales3250.map { it.toDouble() }.average() else Double.NaN,
                pxPerMmOd3250 = odScale3250, pxPerMmOi3250 = oiScale3250,
                placedOdUsed = odPts3250, placedOiUsed = oiPts3250,
                finalBottomOdYpx3250 = DnpFilVerticalHeight3250.audit3250(
                    "OD", odPts3250, od3250.pupilGlobal3250, odScale3250, "V10_GLOBAL"
                ),
                finalBottomOiYpx3250 = DnpFilVerticalHeight3250.audit3250(
                    "OI", oiPts3250, oi3250.pupilGlobal3250, oiScale3250, "V10_GLOBAL"
                ),
                fitSourceOd3250 = odEye3250.source3250, fitSourceOi3250 = oiEye3250.source3250,
                metricStatusOd3250 = odEye3250.status3250, metricStatusOi3250 = oiEye3250.status3250,
                metricReasonOd3250 = odEye3250.reason3250, metricReasonOi3250 = oiEye3250.reason3250,
                allowMirrorFallback3250 = false, dbgPath3250 = null
            )
        }
        return Output3250(fit3250(true), fit3250(false, bridge3250 = true), fit3250(false))
    }

    fun automaticLabel3250(status3250: String): String = when (status3250) {
        "OFFICIAL_VALID" -> "BOX automático"
        "MIRRORED_RESCUE", "MIRRORED_BRIDGE_ONLY" -> "Espejo XY: solo puente"
        else -> "Ajuste manual requerido"
    }
}

