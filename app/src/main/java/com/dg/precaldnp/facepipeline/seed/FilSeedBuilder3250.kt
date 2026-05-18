package com.dg.precaldnp.facepipeline.seed

import android.graphics.PointF
import android.graphics.RectF
import android.util.Log
import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object FilSeedBuilder3250 {
    private const val TAG = "FilSeedBuilder3250"

    fun fromObservedSeed3250(seed3250: EyeSeed3250): EyeSeed3250 = seed3250

    fun buildObservedRimSeed3250(
        eyeLabel3250: DnpEyeLabel3250,
        rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filGeomLocal3250: List<PointF>,
        roiW3250: Int,
        roiH3250: Int,
        pxPerMmGuess3250: Float,
        filHboxMm3250: Double,
        filVboxMm3250: Double
    ): EyeSeed3250 {
        val eyeWire3250 = eyeLabel3250.wireName3250
        val fallbackBox3250 = bboxOf3250(filGeomLocal3250)
            ?: RectF(roiW3250 * 0.25f, roiH3250 * 0.25f, roiW3250 * 0.75f, roiH3250 * 0.75f)
        val fallbackCenter3250 = rectCenter3250(fallbackBox3250) ?: PointF(roiW3250 * 0.5f, roiH3250 * 0.5f)
        val hboxMm3250 = filHboxMm3250.toFloat().takeIf { it.isFinite() && it > 1f } ?: 55f
        val vboxMm3250 = filVboxMm3250.toFloat().takeIf { it.isFinite() && it > 1f } ?: 45f
        val pxGuess3250 = pxPerMmGuess3250.takeIf { it.isFinite() && it > 0.1f }
            ?: (fallbackBox3250.width() / hboxMm3250).takeIf { it.isFinite() && it > 0.1f }
            ?: 1f
        val expectedW3250 = hboxMm3250 * pxGuess3250
        val expectedH3250 = vboxMm3250 * pxGuess3250
        val seedCorridorPx3250 = max(18f, min(roiW3250, roiH3250).toFloat() * 0.075f)
        val weakGuide3250 = clampRectF3250(
            expandRectF3250(fallbackBox3250, expectedW3250 * 0.35f, expectedH3250 * 0.35f),
            roiW3250,
            roiH3250
        )
        val expectedRatio3250 = (vboxMm3250 / hboxMm3250).takeIf { it.isFinite() && it > 0f } ?: 0.80f
        val structuralAll3250 = rawPolys3250.filter { isRimStructuralForSeed3250(it, roiW3250, roiH3250) }
        var structuralRejectedFarSeed3250 = 0
        val structuralNearGuide3250 = structuralAll3250.filter { poly3250 ->
            val nearGuide3250 = bboxOf3250(poly3250.pointsLocal)?.let { rectsIntersect3250(it, weakGuide3250) } == true
            if (!nearGuide3250) return@filter false
            val dists3250 = distancesToFil3250(poly3250.pointsLocal, filGeomLocal3250)
            val medianDist3250 = medianFloat3250(dists3250)
            val nearFrac3250 = if (dists3250.isEmpty()) {
                0f
            } else {
                dists3250.count { it <= seedCorridorPx3250 }.toFloat() / dists3250.size.toFloat()
            }
            val corridorOk3250 = filGeomLocal3250.size < 8 ||
                medianDist3250 <= seedCorridorPx3250 * 1.55f ||
                nearFrac3250 >= 0.16f
            if (!corridorOk3250) structuralRejectedFarSeed3250++
            corridorOk3250
        }
        val rimStructural3250 = structuralNearGuide3250
        val structuralPts3250 = rimStructural3250.flatMap { it.pointsLocal }
        val observedRawBox3250 = bboxOf3250(structuralPts3250)
        val robustBox3250 = robustBoxOf3250(structuralPts3250, fallbackBox3250)
        val observedRawW3250 = robustBox3250.width().coerceAtLeast(1f)
        val observedRawH3250 = robustBox3250.height().coerceAtLeast(1f)
        val ratioObserved3250 = observedRawH3250 / observedRawW3250
        val ratioOk3250 = ratioObserved3250 in (expectedRatio3250 * 0.72f)..(expectedRatio3250 * 1.32f)
        val usedRawTopBottom3250 = ratioOk3250 && observedRawBox3250 != null
        val usedInferredHeight3250 = !usedRawTopBottom3250
        val observedBox3250 = observedRawBox3250?.let {
            val centerX3250 = robustBox3250.centerX()
            val centerY3250 = robustBox3250.centerY()
            val targetW3250 = observedRawW3250.coerceIn(expectedW3250 * 0.60f, expectedW3250 * 1.18f)
            val expectedHFromW3250 = targetW3250 * expectedRatio3250
            val targetH3250 = if (usedRawTopBottom3250) {
                observedRawH3250.coerceIn(expectedH3250 * 0.60f, expectedH3250 * 1.18f)
            } else {
                expectedHFromW3250.coerceIn(expectedH3250 * 0.75f, expectedH3250 * 1.12f)
            }
            RectF(
                centerX3250 - targetW3250 * 0.5f,
                centerY3250 - targetH3250 * 0.5f,
                centerX3250 + targetW3250 * 0.5f,
                centerY3250 + targetH3250 * 0.5f
            )
        } ?: fallbackBox3250
        val seedBox3250 = clampRectF3250(observedBox3250, roiW3250, roiH3250)
        val seedCenter3250 = PointF(seedBox3250.centerX(), seedBox3250.centerY())
        val pxSeedFromObserved3250 = (seedBox3250.width() / hboxMm3250).takeIf { it.isFinite() && it > 0.1f } ?: pxGuess3250
        val pxPerMmSeed3250 = pxSeedFromObserved3250.coerceIn(pxGuess3250 * 0.75f, pxGuess3250 * 1.25f)
        val marginX3250 = max(8f, seedBox3250.width() * 0.14f)
        val marginY3250 = max(8f, seedBox3250.height() * 0.14f)
        val searchWindow3250 = clampRectF3250(expandRectF3250(seedBox3250, marginX3250, marginY3250), roiW3250, roiH3250)
        val insideWindow3250 = rawPolys3250.count { poly3250 ->
            bboxOf3250(poly3250.pointsLocal)?.let { rectsIntersect3250(it, searchWindow3250) } == true
        }
        val outsideRejected3250 = (rawPolys3250.size - insideWindow3250).coerceAtLeast(0)
        val windowTooLarge3250 = rawPolys3250.size > 20 && insideWindow3250 >= rawPolys3250.size
        val seedValid3250 = seedCenter3250.x.isFinite() &&
            seedCenter3250.y.isFinite() &&
            seedCenter3250.x in 0f..roiW3250.toFloat() &&
            seedCenter3250.y in 0f..roiH3250.toFloat() &&
            !windowTooLarge3250 &&
            rimStructural3250.isNotEmpty()
        val source3250 = if (observedRawBox3250 != null && rimStructural3250.isNotEmpty()) {
            "rim_structural_no_inner_outer"
        } else {
            "fallback_filgeom"
        }
        val rejectReason3250 = when {
            windowTooLarge3250 -> "window_too_large"
            rimStructural3250.isEmpty() -> "no_structural_rim_polys"
            !seedValid3250 -> "center_outside_roi"
            else -> "ok"
        }
        val scaleFromSeed3250 = (pxPerMmSeed3250 / pxGuess3250).takeIf { it.isFinite() && it > 0f } ?: 1f
        val seedFilLocal3250 = if (filGeomLocal3250.isEmpty()) {
            emptyList()
        } else {
            filGeomLocal3250.map { p3250 ->
                PointF(
                    seedCenter3250.x + (p3250.x - fallbackCenter3250.x) * scaleFromSeed3250,
                    seedCenter3250.y + (p3250.y - fallbackCenter3250.y) * scaleFromSeed3250
                )
            }
        }
        Log.d(
            TAG,
            "OBSERVED_RIM_SEED_BOX3250[$eyeWire3250] rawPolys=${rawPolys3250.size} " +
                "rimStructuralPolys=${rimStructural3250.size} left=${fmt13250(seedBox3250.left)} " +
                "right=${fmt13250(seedBox3250.right)} top=${fmt13250(seedBox3250.top)} bottom=${fmt13250(seedBox3250.bottom)} " +
                "observedW=${fmt13250(seedBox3250.width())} observedH=${fmt13250(seedBox3250.height())} " +
                "center=${formatPointF3250(seedCenter3250)} pxPerMmSeed=${fmt33250(pxPerMmSeed3250)} " +
                "seedCorridorPx=${fmt13250(seedCorridorPx3250)} rejectedFarSeed=$structuralRejectedFarSeed3250 source=$source3250"
        )
        Log.d(
            TAG,
            "OBSERVED_RIM_SEED_BOX_SANITY3250[$eyeWire3250] " +
                "observedW=${fmt13250(observedRawW3250)} observedH=${fmt13250(observedRawH3250)} " +
                "expectedHFromW=${fmt13250(observedRawW3250 * expectedRatio3250)} " +
                "ratioObserved=${fmt33250(ratioObserved3250)} ratioExpected=${fmt33250(expectedRatio3250)} " +
                "ratioOk=$ratioOk3250 usedRawTopBottom=$usedRawTopBottom3250 usedInferredHeight=$usedInferredHeight3250"
        )
        Log.d(
            TAG,
            "SEED_SEARCH_WINDOW3250[$eyeWire3250] roi=(0,0 ${roiW3250}x${roiH3250}) " +
                "observedSeedBox=${formatRectF3250(seedBox3250)} searchWindow=${formatRectF3250(searchWindow3250)} " +
                "rawPolys=${rawPolys3250.size} insideWindow=$insideWindow3250 outsideRejected=$outsideRejected3250"
        )
        if (windowTooLarge3250) {
            Log.w(
                TAG,
                "SEED_WINDOW_NOT_REDUCING3250[$eyeWire3250] rawPolys=${rawPolys3250.size} " +
                    "insideWindow=$insideWindow3250 outsideRejected=$outsideRejected3250 reason=window_too_large"
            )
        }
        return EyeSeed3250(
            eyeLabel3250 = eyeLabel3250,
            filLocal3250 = seedFilLocal3250,
            center3250 = seedCenter3250,
            seedBox3250 = seedBox3250,
            searchWindow3250 = searchWindow3250,
            pxPerMmSeed3250 = pxPerMmSeed3250,
            evidencePolys3250 = rimStructural3250,
            rimStructuralPolys3250 = rimStructural3250.size,
            insideWindow3250 = insideWindow3250,
            outsideRejected3250 = outsideRejected3250,
            valid3250 = seedValid3250,
            source3250 = source3250,
            reason3250 = rejectReason3250
        )
    }

    private fun isRimStructuralForSeed3250(
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        roiW3250: Int,
        roiH3250: Int
    ): Boolean {
        val pts3250 = poly3250.pointsLocal
        if (pts3250.size < 6) return false
        val box3250 = bboxOf3250(pts3250) ?: return false
        val arc3250 = arcLengthPx3250(pts3250)
        val roiShort3250 = min(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val span3250 = max(box3250.width(), box3250.height())
        val tiny3250 = arc3250 < max(12f, roiShort3250 * 0.035f) || span3250 < max(8f, roiShort3250 * 0.025f)
        val wholeRoiTouch3250 = (box3250.left <= 1f || box3250.right >= roiW3250 - 2f) &&
            (box3250.width() > roiW3250 * 0.70f || box3250.height() > roiH3250 * 0.70f)
        return !tiny3250 && !wholeRoiTouch3250
    }

    private fun robustBoxOf3250(points3250: List<PointF>, fallback3250: RectF): RectF {
        if (points3250.size < 6) return fallback3250
        val xs3250 = points3250.map { it.x }.sorted()
        val ys3250 = points3250.map { it.y }.sorted()
        val left3250 = percentileSorted3250(xs3250, 0.10f)
        val right3250 = percentileSorted3250(xs3250, 0.90f)
        val top3250 = percentileSorted3250(ys3250, 0.10f)
        val bottom3250 = percentileSorted3250(ys3250, 0.90f)
        return if (right3250 > left3250 && bottom3250 > top3250) RectF(left3250, top3250, right3250, bottom3250) else fallback3250
    }

    private fun percentileSorted3250(sorted3250: List<Float>, p3250: Float): Float {
        if (sorted3250.isEmpty()) return 0f
        val idx3250 = ((sorted3250.size - 1) * p3250.coerceIn(0f, 1f)).roundToInt().coerceIn(0, sorted3250.size - 1)
        return sorted3250[idx3250]
    }

    private fun bboxOf3250(points3250: List<PointF>): RectF? {
        if (points3250.isEmpty()) return null
        var left3250 = Float.POSITIVE_INFINITY
        var top3250 = Float.POSITIVE_INFINITY
        var right3250 = Float.NEGATIVE_INFINITY
        var bottom3250 = Float.NEGATIVE_INFINITY
        points3250.forEach { p3250 ->
            left3250 = min(left3250, p3250.x)
            top3250 = min(top3250, p3250.y)
            right3250 = max(right3250, p3250.x)
            bottom3250 = max(bottom3250, p3250.y)
        }
        return if (right3250 >= left3250 && bottom3250 >= top3250) RectF(left3250, top3250, right3250, bottom3250) else null
    }

    private fun rectCenter3250(r3250: RectF?): PointF? =
        r3250?.let { PointF(it.centerX(), it.centerY()) }

    private fun clampRectF3250(r3250: RectF, w3250: Int, h3250: Int): RectF =
        RectF(
            r3250.left.coerceIn(0f, w3250.toFloat()),
            r3250.top.coerceIn(0f, h3250.toFloat()),
            r3250.right.coerceIn(0f, w3250.toFloat()),
            r3250.bottom.coerceIn(0f, h3250.toFloat())
        )

    private fun expandRectF3250(r3250: RectF, marginX3250: Float, marginY3250: Float): RectF =
        RectF(r3250.left - marginX3250, r3250.top - marginY3250, r3250.right + marginX3250, r3250.bottom + marginY3250)

    private fun rectsIntersect3250(a3250: RectF, b3250: RectF): Boolean =
        a3250.left <= b3250.right && a3250.right >= b3250.left && a3250.top <= b3250.bottom && a3250.bottom >= b3250.top

    private fun distancesToFil3250(points3250: List<PointF>, filPts3250: List<PointF>): List<Float> {
        if (points3250.isEmpty() || filPts3250.isEmpty()) return emptyList()
        val stepPts3250 = max(1, points3250.size / 80)
        val stepFil3250 = max(1, filPts3250.size / 96)
        val out3250 = ArrayList<Float>()
        var i3250 = 0
        while (i3250 < points3250.size) {
            var best3250 = Float.POSITIVE_INFINITY
            var j3250 = 0
            while (j3250 < filPts3250.size) {
                val dx3250 = points3250[i3250].x - filPts3250[j3250].x
                val dy3250 = points3250[i3250].y - filPts3250[j3250].y
                best3250 = min(best3250, kotlin.math.hypot(dx3250, dy3250))
                j3250 += stepFil3250
            }
            if (best3250.isFinite()) out3250 += best3250
            i3250 += stepPts3250
        }
        return out3250
    }

    private fun medianFloat3250(values3250: List<Float>): Float {
        val sorted3250 = values3250.filter { it.isFinite() }.sorted()
        if (sorted3250.isEmpty()) return 999f
        return sorted3250[sorted3250.size / 2]
    }

    private fun arcLengthPx3250(pts3250: List<PointF>): Float {
        var acc3250 = 0f
        for (i3250 in 1 until pts3250.size) {
            val dx3250 = pts3250[i3250].x - pts3250[i3250 - 1].x
            val dy3250 = pts3250[i3250].y - pts3250[i3250 - 1].y
            acc3250 += kotlin.math.hypot(dx3250, dy3250)
        }
        return acc3250
    }

    private fun formatRectF3250(r3250: RectF?): String =
        if (r3250 == null) "{null}" else "{l=%.1f,t=%.1f,r=%.1f,b=%.1f,w=%.1f,h=%.1f}".format(
            Locale.US,
            r3250.left,
            r3250.top,
            r3250.right,
            r3250.bottom,
            r3250.width(),
            r3250.height()
        )

    private fun formatPointF3250(p3250: PointF?): String =
        p3250?.let { "(%.1f,%.1f)".format(Locale.US, it.x, it.y) } ?: "null"

    private fun fmt13250(v3250: Float): String = String.format(Locale.US, "%.1f", v3250)

    private fun fmt33250(v3250: Float): String = String.format(Locale.US, "%.3f", v3250)
}
