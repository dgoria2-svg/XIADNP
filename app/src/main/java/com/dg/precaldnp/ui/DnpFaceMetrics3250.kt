package com.dg.precaldnp.ui

import android.graphics.Bitmap
import android.graphics.PointF
import android.util.Log
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class DnpMetrics3250(
    val mode3250: String,           // BINOC / MONO_OD / MONO_OI / NO_PUPIL
    val pupilSrc: String,           // "iris" / "cascade" / etc
    val pxPerMmFaceD: Double,       // LEGACY: render/export/debug only
    val pxPerMmOd3250: Double,
    val pxPerMmOi3250: Double,

    val dnpOdMm: Double,
    val dnpOiMm: Double,
    val dnpTotalMm: Double,
    val npdMm: Double,              // si monocular

    val bridgeMm: Double,           // LEGACY/UI: prefer OMA, then pupil line, then DNP diagnostic
    val bridgeOmaMm: Double,
    val bridgePupilLineMm: Double,
    val bridgeDnpMm: Double,
    val pnOdMm: Double,             // NaN si no aplica/no hay pupila OD
    val pnOiMm: Double,             // NaN si no aplica/no hay pupila OI

    val heightOdMm: Double,         // pupil->bottom rim si rim disponible
    val heightOiMm: Double,

    val diamUtilOdMm: Double,       // Ø útil desde pupila->FIL (+2mm)
    val diamUtilOiMm: Double,

    val metricStatusOd3250: String = "",
    val metricStatusOi3250: String = "",
    val metricSourceOd3250: String = "",
    val metricSourceOi3250: String = "",
    val metricReasonOd3250: String = "",
    val metricReasonOi3250: String = ""
)

object DnpFaceMetrics3250 {

    private const val TAG = "DnpFaceMetrics3250"

    fun computeMetrics3250(
        stillBmp: Bitmap,
        pm: DnpFacePipeline3250.PupilsMidPack3250,
        fit: DnpFacePipeline3250.FitPack3250,
        pupilSrc: String,
        filOverInnerMmPerSide3250: Double = 0.0
    ): DnpMetrics3250 {

        val w = stillBmp.width
        val h = stillBmp.height

        val pxPerMmFaceD = fit.pxPerMmFaceD
            .takeIf { it.isFinite() && it > 1e-6 }
            ?.coerceIn(1.5, 20.0)
            ?: Double.NaN
        val pxPerMmOd3250 = metricScale3250(fit.pxPerMmOd3250)
        val pxPerMmOi3250 = metricScale3250(fit.pxPerMmOi3250)

        Log.d(TAG, "METRIC_SCALE_SOURCE3250[OD] pxmm=${fmt43250(pxPerMmOd3250)} src=${fit.fitSourceOd3250}")
        Log.d(TAG, "METRIC_SCALE_SOURCE3250[OI] pxmm=${fmt43250(pxPerMmOi3250)} src=${fit.fitSourceOi3250}")
        Log.d(TAG, "METRIC_SCALE_LEGACY3250 pxPerMmFaceD=${fmt43250(pxPerMmFaceD)} usedForMetrics=false")

        val odPupil: PointF? = if (pm.odOkReal) pm.pupilOdDet else null
        val oiPupil: PointF? = if (pm.oiOkReal) pm.pupilOiDet else null

        val mode = when {
            odPupil != null && oiPupil != null -> "BINOC"
            odPupil != null -> "MONO_OD"
            oiPupil != null -> "MONO_OI"
            else -> "NO_PUPIL"
        }

        fun midXAt(y: Float): Float {
            val yy = y.coerceIn(0f, (h - 1).toFloat())
            val x = pm.midline3250.xAt(yy, w)
            return x.coerceIn(0f, (w - 1).toFloat())
        }

        // ============================================================
        // 1) DNP / NPD (OFICIAL) -> solo si hay pupila(s)
        // ============================================================
        var dnpOdMm = Double.NaN
        var dnpOiMm = Double.NaN
        var dnpTotalMm = Double.NaN
        var npdMm = Double.NaN

        when (mode) {
            "BINOC" -> {
                val midOd = midXAt(odPupil!!.y)
                val midOi = midXAt(oiPupil!!.y)

                val dnpOdPx = abs(odPupil.x - midOd)
                val dnpOiPx = abs(oiPupil.x - midOi)

                dnpOdMm = pxToMm3250(dnpOdPx.toDouble(), pxPerMmOd3250)
                dnpOiMm = pxToMm3250(dnpOiPx.toDouble(), pxPerMmOi3250)
                dnpTotalMm = dnpOdMm + dnpOiMm

                Log.d(
                    TAG,
                    "DNP3250 BINOC midOd=%.1f midOi=%.1f od=(%.1f,%.1f) oi=(%.1f,%.1f) dPx=(%.1f,%.1f) mm=(%.2f,%.2f) tot=%.2f pxmmOd=%.4f pxmmOi=%.4f"
                        .format(
                            midOd, midOi,
                            odPupil.x, odPupil.y,
                            oiPupil.x, oiPupil.y,
                            dnpOdPx, dnpOiPx,
                            dnpOdMm, dnpOiMm, dnpTotalMm,
                            pxPerMmOd3250,
                            pxPerMmOi3250
                        )
                )
            }

            "MONO_OD" -> {
                val mid = midXAt(odPupil!!.y)
                val npdPx = abs(odPupil.x - mid)

                dnpOdMm = pxToMm3250(
                    npdPx.toDouble(),
                    pxPerMmOd3250
                )
                npdMm = dnpOdMm

                Log.d(
                    TAG,
                    "DNP3250 MONO_OD mid=%.1f odX=%.1f npdPx=%.1f dnpOdMm=%.2f pxmmOd=%.4f"
                        .format(mid, odPupil.x, npdPx, dnpOdMm, pxPerMmOd3250)
                )
            }
            "MONO_OI" -> {
                val mid = midXAt(oiPupil!!.y)
                val npdPx = abs(oiPupil.x - mid)

                dnpOiMm = pxToMm3250(
                    npdPx.toDouble(),
                    pxPerMmOi3250
                )
                npdMm = dnpOiMm

                Log.d(
                    TAG,
                    "DNP3250 MONO_OI mid=%.1f oiX=%.1f npdPx=%.1f dnpOiMm=%.2f pxmmOi=%.4f"
                        .format(mid, oiPupil.x, npdPx, dnpOiMm, pxPerMmOi3250)
                )
            }
            "NO_PUPIL" -> {
                Log.w(
                    TAG,
                    "DNP3250 NO_PUPIL: sin pupilas -> DNP/NPD = NaN (pero puente puede salir por nasal-nasal)"
                )
            }
        }

        // ============================================================
        // 2) PN y PUENTE (TODO en yRef = línea pupilar)
        // ============================================================
        val bandHalfMm = 3.0
        val pnBandHalfOdPx = bandHalfPx3250(bandHalfMm, pxPerMmOd3250)
        val pnBandHalfOiPx = bandHalfPx3250(bandHalfMm, pxPerMmOi3250)

        var pnOdMm = Double.NaN
        var pnOiMm = Double.NaN

        // yCommonRef: SOLO para NO_PUPIL
        val yCommonRef = run {
            val y0 = listOfNotNull(
                fit.finalBottomOdYpx3250,
                fit.finalBottomOiYpx3250
            ).minOrNull()

            val guess = if (y0 != null && y0.isFinite()) (y0 - 0.20f * h) else (0.55f * h)
            guess.coerceIn(0f, (h - 1).toFloat())
        }

        // yRef OFICIAL: línea pupilar (promedio si hay 2)
        val yRef = run {
            val y = when {
                odPupil != null && oiPupil != null -> 0.5f * (odPupil.y + oiPupil.y)
                odPupil != null -> odPupil.y
                oiPupil != null -> oiPupil.y
                else -> yCommonRef
            }
            y.coerceIn(0f, (h - 1).toFloat())
        }

        val midRef = midXAt(yRef)

        val odSideSign = when {
            odPupil != null && odPupil.x < midRef -> -1f
            odPupil != null && odPupil.x >= midRef -> +1f
            else -> -1f
        }

        val oiSideSign = when {
            oiPupil != null && oiPupil.x < midRef -> -1f
            oiPupil != null && oiPupil.x >= midRef -> +1f
            else -> +1f
        }
        // ✅ IMPORTANTÍSIMO:
        // - Si te falta el placed de un ojo, lo espejamos sobre la midline para poder sacar nasal-nasal
        // - Esto te evita "Puente: -" cuando ArcFit te dio sólo 1 ojo en ese frame
        val placedOdEff: List<PointF>? =
            fit.placedOdUsed ?: fit.placedOiUsed?.takeIf { fit.allowMirrorFallback3250 }?.let { mirrorPlacedAroundX3250(it, midRef) }
        val placedOiEff: List<PointF>? =
            fit.placedOiUsed ?: fit.placedOdUsed?.takeIf { fit.allowMirrorFallback3250 }?.let { mirrorPlacedAroundX3250(it, midRef) }

        val nasalOdX = nasalFromPlacedTowardMidline3250(
            placedPtsGlobal = placedOdEff,
            sideSign = odSideSign,              // OD = derecha
            midXAtRef = midRef,
            yRefGlobal = yRef,
            bandHalfPx = pnBandHalfOdPx,
            pupilXOrNull = odPupil?.x
        )
        val nasalOiX = nasalFromPlacedTowardMidline3250(
            placedPtsGlobal = placedOiEff,
            sideSign = oiSideSign,              // OI = izquierda
            midXAtRef = midRef,
            yRefGlobal = yRef,
            bandHalfPx = pnBandHalfOiPx,
            pupilXOrNull = oiPupil?.x
        )

        // PN (solo si hay pupila en ese ojo y nasal salió)
        if (odPupil != null && nasalOdX != null) {
            val pnOdPx = pupilToNasalTowardMidlinePx3250(odPupil, nasalOdX, midRef)
            if (pnOdPx != null) pnOdMm = pxToMm3250(pnOdPx.toDouble(), pxPerMmOd3250)
        }
        if (oiPupil != null && nasalOiX != null) {
            val pnOiPx = pupilToNasalTowardMidlinePx3250(oiPupil, nasalOiX, midRef)
            if (pnOiPx != null) pnOiMm = pxToMm3250(pnOiPx.toDouble(), pxPerMmOi3250)
        }

        val bridgePupilLineMm = bridgeAcrossMidlineMm3250(
            nasalOdX = nasalOdX,
            nasalOiX = nasalOiX,
            midX = midRef,
            pxPerMmOd3250 = pxPerMmOd3250,
            pxPerMmOi3250 = pxPerMmOi3250
        )
        val bridgeOmaMm = bridgeOmaMmFromPlacedFil3250(
            placedOd = placedOdEff,
            placedOi = placedOiEff,
            sideSignOd = odSideSign,
            sideSignOi = oiSideSign,
            pxPerMmOd3250 = pxPerMmOd3250,
            pxPerMmOi3250 = pxPerMmOi3250,
            h = h,
            midXAt = { y3250 -> midXAt(y3250) },
            filOverInnerMmPerSide3250 = filOverForInnerFitMm3250(fit, filOverInnerMmPerSide3250)
        )

        // Puente preferido (solo si BINOC y tenemos todo)
        val bridgeDnpMm =
            if (mode == "BINOC" && dnpTotalMm.isFinite() && pnOdMm.isFinite() && pnOiMm.isFinite()) {
                (dnpTotalMm - pnOdMm - pnOiMm).takeIf { it.isFinite() }
                    ?: Double.NaN
            } else Double.NaN

        val bridgeMm = when {
            bridgeOmaMm.isFinite() -> bridgeOmaMm
            bridgePupilLineMm.isFinite() -> bridgePupilLineMm
            else -> bridgeDnpMm
        }
        val bridgeSrc3250 = when {
            bridgeOmaMm.isFinite() -> "OMA"
            bridgePupilLineMm.isFinite() -> "PUPIL_LINE"
            bridgeDnpMm.isFinite() -> "DNP_DIAGNOSTIC"
            else -> "NO_BRIDGE"
        }

        Log.d(
            TAG,
            "METRIC_BRIDGE3250 oma=${fmt23250(bridgeOmaMm)} pupilLine=${fmt23250(bridgePupilLineMm)} dnp=${fmt23250(bridgeDnpMm)} src=$bridgeSrc3250"
        )
        Log.d(
            TAG,
            "BRIDGE3250 mode=$mode yRef=%.1f mid=%.1f nasal(od/oi)=(%s,%s) pn(od/oi)=(%s,%s) dnpTot=%s bridgeUsed=%s src=$bridgeSrc3250 pxmmOd=%.4f pxmmOi=%.4f"
                .format(
                    yRef, midRef,
                    nasalOdX?.let { "%.1f".format(it) } ?: "null",
                    nasalOiX?.let { "%.1f".format(it) } ?: "null",
                    pnOdMm.takeIf { it.isFinite() }?.let { "%.2f".format(it) } ?: "NaN",
                    pnOiMm.takeIf { it.isFinite() }?.let { "%.2f".format(it) } ?: "NaN",
                    dnpTotalMm.takeIf { it.isFinite() }?.let { "%.2f".format(it) } ?: "NaN",
                    bridgeMm.takeIf { it.isFinite() }?.let { "%.2f".format(it) } ?: "NaN",
                    pxPerMmOd3250,
                    pxPerMmOi3250
                )
        )

        // ============================================================
        // 3) Alturas (pupila -> bottom rim) si rim disponible
        // ============================================================
        val heightOdMm = computeHeightMm(odPupil, fit.finalBottomOdYpx3250, pxPerMmOd3250)
        val heightOiMm = computeHeightMm(oiPupil, fit.finalBottomOiYpx3250, pxPerMmOi3250)

        // ============================================================
        // 4) Ø útil (pupila -> placed FIL) + 0.5 mm
        // ============================================================
        val diamUtilOdMm =
            if (odPupil != null) diameterUtilMmFromPlacedFil(
                odPupil,
                placedOdEff,
                pxPerMmOd3250
            ) else Double.NaN
        val diamUtilOiMm =
            if (oiPupil != null) diameterUtilMmFromPlacedFil(
                oiPupil,
                placedOiEff,
                pxPerMmOi3250
            ) else Double.NaN

        return DnpMetrics3250(
            mode3250 = mode,
            pupilSrc = pupilSrc,
            pxPerMmFaceD = pxPerMmFaceD,
            pxPerMmOd3250 = pxPerMmOd3250,
            pxPerMmOi3250 = pxPerMmOi3250,

            dnpOdMm = dnpOdMm,
            dnpOiMm = dnpOiMm,
            dnpTotalMm = dnpTotalMm,
            npdMm = npdMm,

            bridgeMm = bridgeMm,
            bridgeOmaMm = bridgeOmaMm,
            bridgePupilLineMm = bridgePupilLineMm,
            bridgeDnpMm = bridgeDnpMm,
            pnOdMm = pnOdMm,
            pnOiMm = pnOiMm,

            heightOdMm = heightOdMm,
            heightOiMm = heightOiMm,

            diamUtilOdMm = diamUtilOdMm,
            diamUtilOiMm = diamUtilOiMm,
            metricStatusOd3250 = fit.metricStatusOd3250,
            metricStatusOi3250 = fit.metricStatusOi3250,
            metricSourceOd3250 = fit.fitSourceOd3250,
            metricSourceOi3250 = fit.fitSourceOi3250,
            metricReasonOd3250 = fit.metricReasonOd3250,
            metricReasonOi3250 = fit.metricReasonOi3250
        )
    }

    private fun mirrorPlacedAroundX3250(pts: List<PointF>, xMid: Float): List<PointF> {
        val out = ArrayList<PointF>(pts.size)
        for (p in pts) out.add(PointF(2f * xMid - p.x, p.y))
        return out
    }

    private fun metricScale3250(pxPerMm3250: Float): Double =
        pxPerMm3250.toDouble()
            .takeIf { it.isFinite() && it > 1e-6 }
            ?.coerceIn(1.5, 20.0)
            ?: Double.NaN

    private fun pxToMm3250(px3250: Double, pxPerMm3250: Double): Double {
        if (!px3250.isFinite() || px3250 < 0.0) return Double.NaN
        if (!pxPerMm3250.isFinite() || pxPerMm3250 <= 1e-9) return Double.NaN
        return px3250 / pxPerMm3250
    }

    private fun bandHalfPx3250(bandHalfMm3250: Double, pxPerMm3250: Double): Float =
        (bandHalfMm3250 * pxPerMm3250)
            .takeIf { it.isFinite() && it > 0.0 }
            ?.toFloat()
            ?.coerceIn(4f, 80f)
            ?: 12f

    private fun computeHeightMm(pupil: PointF?, bottomYpx: Float?, pxPerMm: Double): Double {
        if (pupil == null || bottomYpx == null) return Double.NaN
        if (!pupil.x.isFinite() || !pupil.y.isFinite() || !bottomYpx.isFinite()) return Double.NaN
        if (!pxPerMm.isFinite() || pxPerMm <= 1e-9) return Double.NaN

        val hPx = bottomYpx - pupil.y
        if (hPx <= 1.0f) return Double.NaN
        return hPx.toDouble() / pxPerMm
    }


    private fun nasalFromPlacedTowardMidline3250(
        placedPtsGlobal: List<PointF>?,
        sideSign: Float,          // OD=+1f (derecha), OI=-1f (izquierda)
        midXAtRef: Float,
        yRefGlobal: Float,
        bandHalfPx: Float,
        pupilXOrNull: Float?,
        log3250: Boolean = true
    ): Float? {
        val pts = placedPtsGlobal ?: return null
        if (pts.size < 6) return null
        if (!midXAtRef.isFinite() || !yRefGlobal.isFinite() || !bandHalfPx.isFinite()) return null
        if (!sideSign.isFinite() || sideSign == 0f) return null

        val pupilDistToMid = pupilXOrNull?.takeIf { it.isFinite() }?.let { abs(it - midXAtRef) }
        val maxFromMid = (pupilDistToMid?.let { (it * 1.20f).coerceIn(30f, 260f) } ?: 220f)

        val xs = ArrayList<Float>(64)
        for (p in pts) {
            if (!p.x.isFinite() || !p.y.isFinite()) continue
            if (abs(p.y - yRefGlobal) > bandHalfPx) continue

            val dFromMidSigned = (p.x - midXAtRef) * sideSign
            if (dFromMidSigned < -2f) continue
            if (dFromMidSigned > maxFromMid) continue

            xs.add(p.x)
        }

        if (xs.isEmpty()) return null
        xs.sort()

        val q = if (sideSign > 0f) 0.12f else 0.88f
        val idx = (q * (xs.size - 1)).toInt().coerceIn(0, xs.size - 1)

        val i0 = (idx - 1).coerceAtLeast(0)
        val i2 = (idx + 1).coerceAtMost(xs.size - 1)
        val picked = (xs[i0] + xs[idx] + xs[i2]) / 3f

        if (log3250) {
            Log.d(
                TAG,
                "NASAL3250 n=${xs.size} side=${if (sideSign > 0f) "OD_RIGHT" else "OI_LEFT"} q=$q idx=$idx " +
                        "x=%.1f bandPx=%.1f yRef=%.1f midX=%.1f maxFromMid=%.1f pupilDist=%.1f"
                            .format(
                                picked,
                                bandHalfPx,
                                yRefGlobal,
                                midXAtRef,
                                maxFromMid,
                                (pupilDistToMid ?: -1f)
                            )
            )
        }
        return picked
    }

    private fun bridgeOmaMmFromPlacedFil3250(
        placedOd: List<PointF>?,
        placedOi: List<PointF>?,
        sideSignOd: Float,
        sideSignOi: Float,
        pxPerMmOd3250: Double,
        pxPerMmOi3250: Double,
        h: Int,
        midXAt: (Float) -> Float,
        filOverInnerMmPerSide3250: Double
    ): Double {
        if (placedOd.isNullOrEmpty() || placedOi.isNullOrEmpty()) return Double.NaN
        if (!pxPerMmOd3250.isFinite() || !pxPerMmOi3250.isFinite()) return Double.NaN

        fun yRange(pts: List<PointF>): Pair<Float, Float>? {
            var minY = Float.POSITIVE_INFINITY
            var maxY = Float.NEGATIVE_INFINITY
            for (p in pts) {
                if (!p.y.isFinite()) continue
                if (p.y < minY) minY = p.y
                if (p.y > maxY) maxY = p.y
            }
            return if (minY.isFinite() && maxY.isFinite()) minY to maxY else null
        }

        val odRange = yRange(placedOd) ?: return Double.NaN
        val oiRange = yRange(placedOi) ?: return Double.NaN
        val top = max(0f, max(odRange.first, oiRange.first))
        val bottom = min((h - 1).toFloat(), min(odRange.second, oiRange.second))
        if (!top.isFinite() || !bottom.isFinite() || bottom <= top) return Double.NaN

        val steps = 56
        val bandOd = bandHalfPx3250(2.0, pxPerMmOd3250)
        val bandOi = bandHalfPx3250(2.0, pxPerMmOi3250)
        var best = Double.NaN
        for (i in 0..steps) {
            val y = top + (bottom - top) * (i.toFloat() / steps.toFloat())
            val mid = midXAt(y)
            val nasalOd = nasalFromPlacedTowardMidline3250(
                placedPtsGlobal = placedOd,
                sideSign = sideSignOd,
                midXAtRef = mid,
                yRefGlobal = y,
                bandHalfPx = bandOd,
                pupilXOrNull = null,
                log3250 = false
            )
            val nasalOi = nasalFromPlacedTowardMidline3250(
                placedPtsGlobal = placedOi,
                sideSign = sideSignOi,
                midXAtRef = mid,
                yRefGlobal = y,
                bandHalfPx = bandOi,
                pupilXOrNull = null,
                log3250 = false
            )
            val mm = bridgeAcrossMidlineMm3250(nasalOd, nasalOi, mid, pxPerMmOd3250, pxPerMmOi3250)
            if (mm.isFinite() && (!best.isFinite() || mm < best)) best = mm
        }
        val filOverBridgeMmPerSide3250 =
            (filOverInnerMmPerSide3250
                .takeIf { it.isFinite() && it > 0.0 } ?: 0.0) + 0.5

        val filOverTotalMm3250 =
            filOverBridgeMmPerSide3250 * 2.0
        return if (best.isFinite()) (best - filOverTotalMm3250).coerceAtLeast(0.0) else best
    }

    private fun filOverForInnerFitMm3250(
        fit3250: DnpFacePipeline3250.FitPack3250,
        filOverInnerMmPerSide3250: Double
    ): Double {
        if (!filOverInnerMmPerSide3250.isFinite() || filOverInnerMmPerSide3250 <= 0.0) return 0.0
        val sources3250 = listOf(fit3250.fitSourceOd3250, fit3250.fitSourceOi3250)
        val fitAgainstInner3250 = sources3250.any { source3250 ->
            source3250.contains("inner", ignoreCase = true) ||
                source3250.contains("piece_in_hole", ignoreCase = true) ||
                source3250.contains("green_to_fil", ignoreCase = true)
        }
        return if (fitAgainstInner3250) filOverInnerMmPerSide3250 else 0.0
    }

    private fun bridgeAcrossMidlineMm3250(
        nasalOdX: Float?,
        nasalOiX: Float?,
        midX: Float,
        pxPerMmOd3250: Double,
        pxPerMmOi3250: Double
    ): Double {
        val odX = nasalOdX ?: return Double.NaN
        val oiX = nasalOiX ?: return Double.NaN
        if (!odX.isFinite() || !oiX.isFinite() || !midX.isFinite()) return Double.NaN
        if (!pxPerMmOd3250.isFinite() || pxPerMmOd3250 <= 1e-9) return Double.NaN
        if (!pxPerMmOi3250.isFinite() || pxPerMmOi3250 <= 1e-9) return Double.NaN

        val odSigned = odX - midX
        val oiSigned = oiX - midX
        if (odSigned * oiSigned > 0f) return Double.NaN

        val odPx = abs(odSigned).toDouble()
        val oiPx = abs(oiSigned).toDouble()
        return odPx / pxPerMmOd3250 + oiPx / pxPerMmOi3250
    }

    private fun pupilToNasalTowardMidlinePx3250(
        pupil: PointF?,
        nasalX: Float?,
        midXAtRef: Float
    ): Float? {
        val p = pupil ?: return null
        val nx = nasalX ?: return null
        if (!p.x.isFinite() || !nx.isFinite() || !midXAtRef.isFinite()) return null

        val sideRight = (p.x >= midXAtRef)
        val d = if (sideRight) (p.x - nx) else (nx - p.x)
        return d.takeIf { it.isFinite() && it > 0.5f }
    }

    private fun diameterUtilMmFromPlacedFil(
        pupilPx: PointF,
        placedFilPx: List<PointF>?,
        pxPerMm3250: Double
    ): Double {
        if (placedFilPx.isNullOrEmpty()) return Double.NaN
        if (!pxPerMm3250.isFinite() || pxPerMm3250 <= 1e-9) return Double.NaN

        var maxDistPx = Double.NaN

        for (p in placedFilPx) {
            val d = hypot((p.x - pupilPx.x).toDouble(), (p.y - pupilPx.y).toDouble())
            if (!d.isFinite()) continue
            if (!maxDistPx.isFinite() || d > maxDistPx) {
                maxDistPx = d
            }
        }

        if (!maxDistPx.isFinite()) return Double.NaN

        val diamMm = (2.0 * maxDistPx) / pxPerMm3250
        return (diamMm + 0.50 ).coerceAtLeast(0.0)
    }

    private fun fmt23250(v: Double): String =
        if (!v.isFinite()) "NaN" else "%.2f".format(v)

    private fun fmt43250(v: Double): String =
        if (!v.isFinite()) "NaN" else "%.4f".format(v)
}
