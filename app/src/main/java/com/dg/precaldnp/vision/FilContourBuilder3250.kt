package com.dg.precaldnp.vision

import android.graphics.PointF
import kotlin.math.hypot

object FilContourBuilder3250 {

    data class ContourMm3250(
        val ptsMm: List<PointF>,
        val minX: Double,
        val maxX: Double,
        val minY: Double,
        val maxY: Double,
        val rawPolarOrigin: PointF = PointF(0f, 0f),
        val bboxCenterMm: PointF = PointF(
            ((minX + maxX) * 0.5).toFloat(),
            ((minY + maxY) * 0.5).toFloat()
        ),
        val hboxFromPts: Double = maxX - minX,
        val vboxFromPts: Double = maxY - minY,
        val circFromPts: Double = circFromPts3250(ptsMm),
        val hboxFileMm3250: Double? = null,
        val vboxFileMm3250: Double? = null,
        val circFileMm3250: Double? = null,
        val traceFmt3250: String? = null,
        val usesExplicitAngles3250: Boolean = false
    )

    data class OdOiContours3250(
        val od: ContourMm3250,
        val oi: ContourMm3250
    )

    fun buildOdAsIs3250(radiiMm: DoubleArray): ContourMm3250 {
        return buildOdFromReconstruction3250(
            FilReconstruction3250.reconstruct3250(radiiMm),
            traceFmt3250 = "E"
        )
    }

    fun buildOdFromParsed3250(parsed: FilParser3250.FilRadii3250): ContourMm3250 {
        return buildOdFromReconstruction3250(
            FilReconstruction3250.reconstruct3250(
                radiiMm = parsed.radiiMm,
                angleHundredths = parsed.angleHundredths,
                hboxMm = parsed.hboxMm,
                vboxMm = parsed.vboxMm,
                circMm = parsed.circMm
            ),
            hboxFileMm3250 = parsed.hboxMm,
            vboxFileMm3250 = parsed.vboxMm,
            circFileMm3250 = parsed.circMm,
            traceFmt3250 = parsed.traceFmt3250
        )
    }

    fun buildOdFromReconstruction3250(
        reconstructed: FilReconstruction3250.Result3250,
        hboxFileMm3250: Double? = reconstructed.hboxFilMm,
        vboxFileMm3250: Double? = reconstructed.vboxFilMm,
        circFileMm3250: Double? = reconstructed.circFilMm,
        traceFmt3250: String? = null
    ): ContourMm3250 {
        require(reconstructed.ptsMm.size >= 10) {
            "FIL reconstruido invalido: ${reconstructed.reason}"
        }

        return contourFromPts3250(
            pts = reconstructed.ptsMm,
            rawPolarOrigin = reconstructed.rawPolarOrigin,
            bboxCenterMm = reconstructed.bboxCenterMm,
            circFromPts = reconstructed.circFromPts,
            hboxFileMm3250 = hboxFileMm3250,
            vboxFileMm3250 = vboxFileMm3250,
            circFileMm3250 = circFileMm3250,
            traceFmt3250 = traceFmt3250,
            usesExplicitAngles3250 = reconstructed.usesExplicitAngles
        )
    }

    fun flipOdToOi3250(od: ContourMm3250): ContourMm3250 {
        val ptsOi = od.ptsMm.map { p -> PointF(-p.x, p.y) }
        return contourFromPts3250(
            pts = ptsOi,
            rawPolarOrigin = PointF(-od.rawPolarOrigin.x, od.rawPolarOrigin.y),
            bboxCenterMm = PointF(-od.bboxCenterMm.x, od.bboxCenterMm.y),
            hboxFileMm3250 = od.hboxFileMm3250,
            vboxFileMm3250 = od.vboxFileMm3250,
            circFileMm3250 = od.circFileMm3250,
            traceFmt3250 = od.traceFmt3250,
            usesExplicitAngles3250 = od.usesExplicitAngles3250
        )
    }

    fun buildOdOiFromFilTextAsIs3250(filText: String): OdOiContours3250 {
        val parsed = FilParser3250.parseFromText(filText)
        val od = buildOdFromParsed3250(parsed)
        val oi = flipOdToOi3250(od)
        return OdOiContours3250(od, oi)
    }

    fun fixedIndexCardinals3250(n: Int): IntArray {
        fun idx(v800: Int): Int = ((v800 / 800.0) * n).toInt().coerceIn(0, n - 1)
        return intArrayOf(idx(0), idx(200), idx(400), idx(600))
    }

    private fun contourFromPts3250(
        pts: List<PointF>,
        rawPolarOrigin: PointF,
        bboxCenterMm: PointF,
        circFromPts: Double = circFromPts3250(pts),
        hboxFileMm3250: Double? = null,
        vboxFileMm3250: Double? = null,
        circFileMm3250: Double? = null,
        traceFmt3250: String? = null,
        usesExplicitAngles3250: Boolean = false
    ): ContourMm3250 {
        var minX = Double.POSITIVE_INFINITY
        var maxX = Double.NEGATIVE_INFINITY
        var minY = Double.POSITIVE_INFINITY
        var maxY = Double.NEGATIVE_INFINITY

        for (p in pts) {
            val x = p.x.toDouble()
            val y = p.y.toDouble()
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
        }

        return ContourMm3250(
            ptsMm = pts,
            minX = minX,
            maxX = maxX,
            minY = minY,
            maxY = maxY,
            rawPolarOrigin = rawPolarOrigin,
            bboxCenterMm = bboxCenterMm,
            hboxFromPts = maxX - minX,
            vboxFromPts = maxY - minY,
            circFromPts = circFromPts,
            hboxFileMm3250 = hboxFileMm3250,
            vboxFileMm3250 = vboxFileMm3250,
            circFileMm3250 = circFileMm3250,
            traceFmt3250 = traceFmt3250,
            usesExplicitAngles3250 = usesExplicitAngles3250
        )
    }

    private fun circFromPts3250(pts: List<PointF>): Double {
        if (pts.size < 2) return 0.0
        var out = 0.0
        for (i in pts.indices) {
            val a = pts[i]
            val b = pts[(i + 1) % pts.size]
            out += hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble())
        }
        return out
    }
}
