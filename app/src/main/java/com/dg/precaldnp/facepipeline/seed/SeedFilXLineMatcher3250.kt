package com.dg.precaldnp.facepipeline.seed

import android.graphics.PointF
import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class ScannerXLine3250(
    val yPx3250: Float,
    val leftX3250: Float,
    val rightX3250: Float,
    val nasalX3250: Float,
    val temporalX3250: Float,
    val widthPx3250: Float,
    val centerX3250: Float
)

data class FilXLine3250(
    val yMm3250: Float,
    val leftMm3250: Float,
    val rightMm3250: Float,
    val nasalMm3250: Float,
    val temporalMm3250: Float,
    val widthMm3250: Float,
    val centerMm3250: Float,
    val isHboxMaxLine3250: Boolean
)

data class SeedXLineCorrespondence3250(
    val scannerLine3250: ScannerXLine3250,
    val filLine3250: FilXLine3250,
    val pxPerMm3250: Float,
    val seedXPx3250: Float,
    val seedYPx3250: Float,
    val source3250: String
)

object SeedFilXLineMatcher3250 {

    private const val EPS3250 = 1.0e-4f
    private const val DEDUP_EPS_MM3250 = 0.01f

    fun findHboxXLine3250(
        ptsMm3250: List<PointF>,
        eye3250: DnpEyeLabel3250,
        hboxInnerMm3250: Float
    ): FilXLine3250? {
        if (ptsMm3250.size < 4) return null
        if (!hboxInnerMm3250.isFinite() || hboxInnerMm3250 <= 0f) return null

        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY

        for (p in ptsMm3250) {
            if (!p.x.isFinite() || !p.y.isFinite()) continue
            minY = min(minY, p.y)
            maxY = max(maxY, p.y)
        }

        if (!minY.isFinite() || !maxY.isFinite()) return null
        if (maxY <= minY) return null

        val heightMm = maxY - minY
        val stepMm = (heightMm / 900f).coerceIn(0.025f, 0.075f)

        var best: FilXLine3250? = null

        var y = minY + stepMm
        while (y < maxY - stepMm) {
            val xs = horizontalIntersections3250(ptsMm3250, y)

            if (xs.size >= 2) {
                val left = xs.first()
                val right = xs.last()
                val width = right - left

                if (width.isFinite() && width > 0f) {
                    val center = (left + right) * 0.5f

                    val nasal: Float
                    val temporal: Float

                    when (eye3250) {
                        DnpEyeLabel3250.OD -> {
                            // OD en imagen: nasal hacia midline, normalmente derecha.
                            nasal = right
                            temporal = left
                        }
                        DnpEyeLabel3250.OI -> {
                            // OI en imagen: nasal hacia midline, normalmente izquierda.
                            nasal = left
                            temporal = right
                        }
                    }

                    val candidate = FilXLine3250(
                        yMm3250 = y,
                        leftMm3250 = left,
                        rightMm3250 = right,
                        nasalMm3250 = nasal,
                        temporalMm3250 = temporal,
                        widthMm3250 = width,
                        centerMm3250 = center,
                        isHboxMaxLine3250 = true
                    )

                    val current = best
                    if (current == null || candidate.widthMm3250 > current.widthMm3250) {
                        best = candidate
                    }
                }
            }

            y += stepMm
        }

        val out = best ?: return null

        // No invalido por diferencia leve: lo dejo vivo para no romper por discretización.
        // El caller loguea delta contra hboxInnerMm.
        return out
    }

    fun resolveHboxCorrespondence3250(
        scannerLine3250: ScannerXLine3250?,
        filHboxLine3250: FilXLine3250?,
        filCenterMm3250: PointF
    ): SeedXLineCorrespondence3250? {
        val scannerLineSafe3250 = scannerLine3250 ?: return null
        val filHboxLineSafe3250 = filHboxLine3250 ?: return null

        val widthPx = scannerLineSafe3250.widthPx3250
        val widthMm = filHboxLineSafe3250.widthMm3250

        if (!widthPx.isFinite() || widthPx <= 0f) return null
        if (!widthMm.isFinite() || widthMm <= 0f) return null
        if (!filCenterMm3250.x.isFinite() || !filCenterMm3250.y.isFinite()) return null

        val pxPerMm = widthPx / widthMm
        if (!pxPerMm.isFinite() || pxPerMm <= 0f) return null

        /*
         * Convención actual:
         *
         * xPx = seedX + (xMm - centerMmX) * pxmm
         * yPx = seedY - (yMm - centerMmY) * pxmm
         *
         * Despeje:
         *
         * seedX = xPx - (xMm - centerMmX) * pxmm
         * seedY = yPx + (yMm - centerMmY) * pxmm
         */
        val seedX =
            scannerLineSafe3250.centerX3250 -
                    (filHboxLineSafe3250.centerMm3250 - filCenterMm3250.x) * pxPerMm

        val seedY =
            scannerLineSafe3250.yPx3250 +
                    (filHboxLineSafe3250.yMm3250 - filCenterMm3250.y) * pxPerMm

        if (!seedX.isFinite() || !seedY.isFinite()) return null

        return SeedXLineCorrespondence3250(
            scannerLine3250 = scannerLineSafe3250,
            filLine3250 = filHboxLineSafe3250,
            pxPerMm3250 = pxPerMm,
            seedXPx3250 = seedX,
            seedYPx3250 = seedY,
            source3250 = "HBOX_MAX_WIDTH_LINE_CORRESPONDENCE"
        )
    }

    private fun horizontalIntersections3250(
        ptsMm3250: List<PointF>,
        yMm3250: Float
    ): List<Float> {
        val xs = ArrayList<Float>()

        for (i in ptsMm3250.indices) {
            val a = ptsMm3250[i]
            val b = ptsMm3250[(i + 1) % ptsMm3250.size]

            if (!a.x.isFinite() || !a.y.isFinite()) continue
            if (!b.x.isFinite() || !b.y.isFinite()) continue

            val ay = a.y
            val by = b.y

            if (abs(by - ay) < EPS3250) {
                continue
            }

            val minY = min(ay, by)
            val maxY = max(ay, by)

            // Regla half-open para no duplicar vértices.
            val crosses =
                yMm3250 >= minY &&
                        yMm3250 < maxY

            if (!crosses) continue

            val t = (yMm3250 - ay) / (by - ay)
            if (t < -EPS3250 || t > 1f + EPS3250) continue

            val x = a.x + (b.x - a.x) * t
            if (x.isFinite()) xs.add(x)
        }

        if (xs.isEmpty()) return emptyList()

        xs.sort()

        val dedup = ArrayList<Float>()
        for (x in xs) {
            val last = dedup.lastOrNull()
            if (last == null || abs(x - last) > DEDUP_EPS_MM3250) {
                dedup.add(x)
            }
        }

        return dedup
    }
}
