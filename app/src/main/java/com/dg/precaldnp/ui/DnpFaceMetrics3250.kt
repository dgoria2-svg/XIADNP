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
        hboxFilMm3250: Double,
        filOverInnerMmPerSide3250: Double = 0.50
    ): DnpMetrics3250 = computeMetricsFromDimensions3250(
        stillBmp.width, stillBmp.height, pm, fit, pupilSrc,
        hboxFilMm3250, filOverInnerMmPerSide3250
    )

    /** Misma autoridad matemática; permite recalcular sin reabrir la captura. */
    fun computeMetricsFromDimensions3250(
        imageW: Int,
        imageH: Int,
        pm: DnpFacePipeline3250.PupilsMidPack3250,
        fit: DnpFacePipeline3250.FitPack3250,
        pupilSrc: String,
        hboxFilMm3250: Double,
        filOverInnerMmPerSide3250: Double = 0.50
    ): DnpMetrics3250 {

        val w = imageW
        val h = imageH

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


// ------------------------------------------------------------
// PUENTE OMA
//
// Autoridad geométrica:
// límite nasal FIL OD -> línea media
// +
// línea media -> límite nasal FIL OI
//
// El FIL entra dentro del aro:
// 0.30 mm por lado.
// Por eso al gap entre FIL se le RESTAN 0.60 mm.
// ------------------------------------------------------------
// ------------------------------------------------------------
// ESCALA ESPECÍFICA DEL PUENTE
//
// Piece mide el límite físico visible del aro.
// El FIL penetra aproximadamente 0.50 mm por cada lado.
//
// Por lo tanto:
// ancho físico representado por el límite detectado =
// HBOX_FIL - 1.00 mm
//
// NO modifica la escala oficial Piece del resto de métricas.
// ------------------------------------------------------------

        val bridgeInsetPerSideMm3250 =
            filOverInnerMmPerSide3250
                .takeIf { it.isFinite() && it >= 0.0 }
                ?: 0.0

        val bridgeInsetTotalMm3250 =
            2.0 * bridgeInsetPerSideMm3250

        val hboxEffectiveBridgeMm3250 =
            (hboxFilMm3250 - bridgeInsetTotalMm3250)
                .takeIf { it.isFinite() && it > 1.0 }

        val bridgeScaleFactor3250 =
            if (
                hboxFilMm3250.isFinite() &&
                hboxFilMm3250 > 1.0 &&
                hboxEffectiveBridgeMm3250 != null
            ) {
                hboxFilMm3250 / hboxEffectiveBridgeMm3250
            } else {
                1.0
            }

        val pxPerMmBridgeOd3250 =
            pxPerMmOd3250 * bridgeScaleFactor3250

        val pxPerMmBridgeOi3250 =
            pxPerMmOi3250 * bridgeScaleFactor3250

        Log.d(
            TAG,
            "BRIDGE_SCALE3250 " +
                    "hboxFil=${fmt43250(hboxFilMm3250)} " +
                    "effectiveHbox=${hboxEffectiveBridgeMm3250?.let { fmt43250(it) } ?: "NaN"} " +
                    "insetPerSide=${fmt43250(bridgeInsetPerSideMm3250)} " +
                    "factor=${fmt43250(bridgeScaleFactor3250)} " +
                    "pieceOd=${fmt43250(pxPerMmOd3250)} " +
                    "pieceOi=${fmt43250(pxPerMmOi3250)} " +
                    "bridgeOd=${fmt43250(pxPerMmBridgeOd3250)} " +
                    "bridgeOi=${fmt43250(pxPerMmBridgeOi3250)}"
        )
        val bridgeOmaMm =
            bridgeOmaMmFromPlacedFil3250(
                placedOd = placedOdEff,
                placedOi = placedOiEff,
                sideSignOd = odSideSign,
                sideSignOi = oiSideSign,

                // OJO:
                // escala corregida SOLO para puente
                pxPerMmOd3250 = pxPerMmBridgeOd3250,
                pxPerMmOi3250 = pxPerMmBridgeOi3250,

                h = h,
                midXAt = { y3250 -> midXAt(y3250) },

                // misma penetración física:
                // 0.50 mm por lado
                filOverInnerMmPerSide3250 = bridgeInsetPerSideMm3250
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
// 4) Ø útil
//
// Distancia máxima pupila -> placed FIL
// + 1.0 mm por radio
// = + 2.0 mm sobre el diámetro total.
//
// ESTA ES LA ÚNICA DEMASÍA OFICIAL.
// Render, Results y PDF deben consumir este valor.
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

        if (placedOd.isNullOrEmpty() || placedOi.isNullOrEmpty()) {
            return Double.NaN
        }

        if (
            !pxPerMmOd3250.isFinite() ||
            !pxPerMmOi3250.isFinite() ||
            pxPerMmOd3250 <= 0.0 ||
            pxPerMmOi3250 <= 0.0
        ) {
            return Double.NaN
        }

        // ------------------------------------------------------------
        // Rango Y de cada FIL
        // ------------------------------------------------------------
        fun yRange3250(
            pts3250: List<PointF>
        ): Pair<Float, Float>? {

            var minY3250 =
                Float.POSITIVE_INFINITY

            var maxY3250 =
                Float.NEGATIVE_INFINITY

            for (p3250 in pts3250) {

                if (!p3250.y.isFinite()) {
                    continue
                }

                minY3250 =
                    min(
                        minY3250,
                        p3250.y
                    )

                maxY3250 =
                    max(
                        maxY3250,
                        p3250.y
                    )
            }

            return if (
                minY3250.isFinite() &&
                maxY3250.isFinite()
            ) {
                minY3250 to maxY3250
            } else {
                null
            }
        }


        // ------------------------------------------------------------
        // Intersecciones exactas de un FIL con una línea horizontal Y.
        //
        // No usamos banda.
        // No usamos percentiles.
        //
        // Interpolamos cada segmento del FIL.
        // ------------------------------------------------------------
        fun intersectionsAtY3250(
            pts3250: List<PointF>,
            y3250: Float
        ): List<Float> {

            if (pts3250.size < 2) {
                return emptyList()
            }

            val xs3250 =
                ArrayList<Float>(4)

            for (i3250 in pts3250.indices) {

                val p13250 =
                    pts3250[i3250]

                val p23250 =
                    pts3250[
                        (i3250 + 1) %
                                pts3250.size
                    ]

                if (
                    !p13250.x.isFinite() ||
                    !p13250.y.isFinite() ||
                    !p23250.x.isFinite() ||
                    !p23250.y.isFinite()
                ) {
                    continue
                }

                val y13250 =
                    p13250.y

                val y23250 =
                    p23250.y

                // Segmento horizontal:
                // no aporta una intersección única.
                if (abs(y23250 - y13250) < 1e-6f) {
                    continue
                }

                // Regla half-open para no contar vértices dos veces.
                val crosses3250 =
                    (
                            y13250 <= y3250 &&
                                    y23250 > y3250
                            ) ||
                            (
                                    y23250 <= y3250 &&
                                            y13250 > y3250
                                    )

                if (!crosses3250) {
                    continue
                }

                val t3250 =
                    (y3250 - y13250) /
                            (y23250 - y13250)

                val x3250 =
                    p13250.x +
                            t3250 *
                            (p23250.x - p13250.x)

                if (x3250.isFinite()) {
                    xs3250.add(x3250)
                }
            }

            return xs3250
        }


        // ------------------------------------------------------------
        // De todas las intersecciones del FIL con esa Y,
        // elegimos la NASAL:
        //
        // sideSign > 0  -> ojo a la derecha de midline
        //                  elegimos el X más cercano desde la derecha.
        //
        // sideSign < 0  -> ojo a la izquierda de midline
        //                  elegimos el X más cercano desde la izquierda.
        // ------------------------------------------------------------
        fun nasalIntersection3250(
            xs3250: List<Float>,
            midX3250: Float,
            sideSign3250: Float
        ): Float? {

            if (
                xs3250.isEmpty() ||
                !midX3250.isFinite() ||
                !sideSign3250.isFinite() ||
                sideSign3250 == 0f
            ) {
                return null
            }

            val tolerancePx3250 =
                2.0f

            return if (sideSign3250 > 0f) {

                xs3250
                    .filter {
                        it >=
                                midX3250 -
                                tolerancePx3250
                    }
                    .minOrNull()

            } else {

                xs3250
                    .filter {
                        it <=
                                midX3250 +
                                tolerancePx3250
                    }
                    .maxOrNull()
            }
        }


        val odRange3250 =
            yRange3250(placedOd)
                ?: return Double.NaN

        val oiRange3250 =
            yRange3250(placedOi)
                ?: return Double.NaN


        // ------------------------------------------------------------
        // Sólo recorremos la zona Y donde EXISTEN ambos FIL.
        // ------------------------------------------------------------
        val top3250 =
            max(
                0f,
                max(
                    odRange3250.first,
                    oiRange3250.first
                )
            )

        val bottom3250 =
            min(
                (h - 1).toFloat(),
                min(
                    odRange3250.second,
                    oiRange3250.second
                )
            )

        if (
            !top3250.isFinite() ||
            !bottom3250.isFinite() ||
            bottom3250 <= top3250
        ) {
            return Double.NaN
        }


        // ------------------------------------------------------------
        // Búsqueda del PUENTE MÍNIMO.
        //
        // Cada 0.5 px:
        //
        // FIL OD nasal -> MIDLINE
        // +
        // MIDLINE -> FIL OI nasal
        //
        // usando la escala propia de cada ojo.
        // ------------------------------------------------------------
        var bestBridgeFilMm3250 =
            Double.NaN

        var bestY3250 =
            Float.NaN

        var bestOdX3250 =
            Float.NaN

        var bestOiX3250 =
            Float.NaN

        var y3250 =
            top3250

        while (y3250 <= bottom3250) {

            val midX3250 =
                midXAt(y3250)

            if (!midX3250.isFinite()) {
                y3250 += 0.5f
                continue
            }

            val odXs3250 =
                intersectionsAtY3250(
                    placedOd,
                    y3250
                )

            val oiXs3250 =
                intersectionsAtY3250(
                    placedOi,
                    y3250
                )

            val nasalOdX3250 =
                nasalIntersection3250(
                    odXs3250,
                    midX3250,
                    sideSignOd
                )

            val nasalOiX3250 =
                nasalIntersection3250(
                    oiXs3250,
                    midX3250,
                    sideSignOi
                )

            if (
                nasalOdX3250 != null &&
                nasalOiX3250 != null
            ) {

                val odHalfMm3250 =
                    abs(
                        nasalOdX3250 -
                                midX3250
                    ).toDouble() /
                            pxPerMmOd3250

                val oiHalfMm3250 =
                    abs(
                        nasalOiX3250 -
                                midX3250
                    ).toDouble() /
                            pxPerMmOi3250

                val bridgeFilMm3250 =
                    odHalfMm3250 +
                            oiHalfMm3250

                if (
                    bridgeFilMm3250.isFinite() &&
                    (
                            !bestBridgeFilMm3250.isFinite() ||
                                    bridgeFilMm3250 <
                                    bestBridgeFilMm3250
                            )
                ) {

                    bestBridgeFilMm3250 =
                        bridgeFilMm3250

                    bestY3250 =
                        y3250

                    bestOdX3250 =
                        nasalOdX3250

                    bestOiX3250 =
                        nasalOiX3250
                }
            }

            y3250 +=
                0.5f
        }


        if (!bestBridgeFilMm3250.isFinite()) {
            return Double.NaN
        }


        // ------------------------------------------------------------
        // El FIL está dentro del aro.
        //
        // 0.30 mm por lado:
        //
        // gap FIL = puente aro + 0.30 + 0.30
        //
        // por lo tanto:
        //
        // puente aro = gap FIL - 0.60
        // ------------------------------------------------------------
        val insetPerSideMm3250 =
            filOverInnerMmPerSide3250
                .takeIf { it.isFinite() && it >= 0.0 }
                ?: 0.0

// El inset ya fue aplicado antes al recalcular la escala
// mediante el HBOX efectivo.
// No volver a restarlo al puente.
        val bridgeRealMm3250 =
            bestBridgeFilMm3250


        val bestMidX3250 =
            midXAt(bestY3250)

        val odHalfPx3250 =
            abs(
                bestOdX3250 -
                        bestMidX3250
            )

        val oiHalfPx3250 =
            abs(
                bestOiX3250 -
                        bestMidX3250
            )

        val gapPx3250 =
            abs(
                bestOiX3250 -
                        bestOdX3250
            )

        Log.d(
            TAG,
            "BRIDGE_RAW_PX3250 " +
                    "y=${"%.1f".format(bestY3250)} " +
                    "odX=${"%.1f".format(bestOdX3250)} " +
                    "midX=${"%.1f".format(bestMidX3250)} " +
                    "oiX=${"%.1f".format(bestOiX3250)} " +
                    "odHalfPx=${"%.2f".format(odHalfPx3250)} " +
                    "oiHalfPx=${"%.2f".format(oiHalfPx3250)} " +
                    "sumHalfPx=${"%.2f".format(odHalfPx3250 + oiHalfPx3250)} " +
                    "directGapPx=${"%.2f".format(gapPx3250)}"
        )

        Log.d(
            TAG,
            "BRIDGE_FIL_MIN3250 " +
                    "y=${"%.1f".format(bestY3250)} " +
                    "odX=${"%.1f".format(bestOdX3250)} " +
                    "oiX=${"%.1f".format(bestOiX3250)} " +
                    "midX=${"%.1f".format(bestMidX3250)} " +
                    "pxmmOd=${fmt43250(pxPerMmOd3250)} " +
                    "pxmmOi=${fmt43250(pxPerMmOi3250)} " +
                    "bridgeFil=${fmt23250(bestBridgeFilMm3250)} " +
                    "bridgeReal=${fmt23250(bridgeRealMm3250)}"
        )

        return bridgeRealMm3250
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
        return (diamMm + 2.0 ).coerceAtLeast(0.0)
    }

    private fun fmt23250(v: Double): String =
        if (!v.isFinite()) "NaN" else "%.2f".format(v)

    private fun fmt43250(v: Double): String =
        if (!v.isFinite()) "NaN" else "%.4f".format(v)
}
