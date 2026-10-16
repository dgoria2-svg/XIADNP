package com.dg.precaldnp.ui

import android.graphics.PointF
import android.util.Log
import kotlin.math.abs

/**
 * Contrato de altura de montaje DNPxIA (foto GLOBAL):
 * intersección INFERIOR del FIL cerrado con la vertical X de la pupila.
 * No es el maximo Y del FIL, que puede estar en otra X.
 * Utilizado igualmente por V10, BOX manual, métricas y render.
 */
object DnpFilVerticalHeight3250 {
    private const val TAG = "DnpFilVerticalHeight3250"

    fun lowerYAtPupilX3250(contourGlobal3250: List<PointF>?, pupilGlobal3250: PointF?): Float? {
        val contour3250 = contourGlobal3250 ?: return null
        val pupil3250 = pupilGlobal3250 ?: return null
        if (contour3250.size < 3 || !pupil3250.x.isFinite() || !pupil3250.y.isFinite()) return null
        val px3250 = pupil3250.x
        var bottom3250 = Float.NEGATIVE_INFINITY
        for (i3250 in contour3250.indices) {
            val a3250 = contour3250[i3250]
            val b3250 = contour3250[(i3250 + 1) % contour3250.size]
            if (!a3250.x.isFinite() || !a3250.y.isFinite() ||
                !b3250.x.isFinite() || !b3250.y.isFinite()) continue
            val dx3250 = b3250.x - a3250.x
            if (abs(dx3250) <= 1e-5f) {
                if (abs(px3250 - a3250.x) <= 1e-3f) {
                    val y3250 = maxOf(a3250.y, b3250.y)
                    if (y3250 > pupil3250.y + 1f) bottom3250 = maxOf(bottom3250, y3250)
                }
                continue
            }
            val t3250 = (px3250 - a3250.x) / dx3250
            if (t3250 < -1e-5f || t3250 > 1f + 1e-5f) continue
            val y3250 = a3250.y + t3250.coerceIn(0f, 1f) * (b3250.y - a3250.y)
            if (y3250 > pupil3250.y + 1f) bottom3250 = maxOf(bottom3250, y3250)
        }
        return bottom3250.takeIf { it.isFinite() }
    }

    fun audit3250(side3250: String, contour3250: List<PointF>?, pupil3250: PointF?,
                  pxPerMm3250: Float, origin3250: String): Float? {
        val lower3250 = lowerYAtPupilX3250(contour3250, pupil3250)
        val max3250 = contour3250?.maxOfOrNull { it.y }
        val height3250 = if (lower3250 != null && pupil3250 != null &&
            pxPerMm3250.isFinite() && pxPerMm3250 > 0f)
            (lower3250 - pupil3250.y) / pxPerMm3250 else Float.NaN
        Log.d(TAG, "FIL_VERTICAL_PUPILX3250[$side3250] " +
            "source=$origin3250 pupilX=${pupil3250?.x} pupilY=${pupil3250?.y} " +
            "bottomAtPupilX=$lower3250 globalMaxY=$max3250 " +
            "deltaVsGlobalMaxPx=${if(lower3250 != null && max3250 != null) max3250-lower3250 else Float.NaN} " +
            "pxPerMm=$pxPerMm3250 heightMm=$height3250 " +
            "available=${lower3250 != null}")
        return lower3250
    }
}
