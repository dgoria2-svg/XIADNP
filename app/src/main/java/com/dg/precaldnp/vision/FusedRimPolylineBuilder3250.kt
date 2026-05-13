package com.dg.precaldnp.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.util.Log
import org.opencv.core.Rect
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object FusedRimPolylineBuilder3250 {
    private const val TAG = "FusedRimPolyline3250"

    enum class Profile3250 { NORMAL, LOW_CONTRAST, ULTRA_LOW }

    data class ProfileInput3250(
        val profile3250: Profile3250,
        val polylines3250: List<EdgeMapPolylineDebug3250.Polyline3250>
    )

    data class Result3250(
        val fusedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val fusedCount3250: Int,
        val discardedCount3250: Int,
        val mergedPairs3250: Int,
        val extendedByLowContrast3250: Int,
        val extendedByUltraLow3250: Int
    )

    private data class FusedMutable3250(
        val pointsLocal3250: ArrayList<PointF>,
        val pointsGlobal3250: ArrayList<PointF>,
        val sourceProfiles3250: LinkedHashSet<Profile3250>,
        val sourceIds3250: ArrayList<String>,
        var supportNormal3250: Int,
        var supportLowContrast3250: Int,
        var supportUltraLow3250: Int
    )

    private data class FusedCandidate3250(
        val fused3250: FusedMutable3250,
        val poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        val sectorHint3250: String,
        val confidence3250: Float,
        val rejectReason3250: String = "kept",
        val deduped3250: Boolean = false
    )

    fun build3250(
        eyeLabel3250: String,
        inputs3250: List<ProfileInput3250>,
        roiW3250: Int,
        roiH3250: Int,
        filPtsLocal3250: List<PointF>,
        ctx3250: Context? = null,
        grayRoiU83250: ByteArray? = null,
        anatomyPolysLocal3250: List<List<PointF>> = emptyList(),
        debugVerbose3250: Boolean = false
    ): Result3250 {
        val startNs3250 = System.nanoTime()
        val normal3250 = inputs3250.firstOrNull { it.profile3250 == Profile3250.NORMAL }?.polylines3250.orEmpty()
        val low3250 = inputs3250.firstOrNull { it.profile3250 == Profile3250.LOW_CONTRAST }?.polylines3250.orEmpty()
        val ultra3250 = inputs3250.firstOrNull { it.profile3250 == Profile3250.ULTRA_LOW }?.polylines3250.orEmpty()
        Log.d(
            TAG,
            "RIM_FUSION_INPUT3250[$eyeLabel3250] normalPolys=${normal3250.size} lowContrastPolys=${low3250.size} ultraLowPolys=${ultra3250.size} " +
                "normalPts=${normal3250.sumOf { it.pointsLocal.size }} lowContrastPts=${low3250.sumOf { it.pointsLocal.size }} ultraLowPts=${ultra3250.sumOf { it.pointsLocal.size }}"
        )

        val roiShort3250 = min(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val minSeedLength3250 = max(18f, roiShort3250 * 0.055f)
        val minRecoverLength3250 = max(28f, roiShort3250 * 0.085f)
        val fused3250 = ArrayList<FusedMutable3250>()
        var discarded3250 = 0
        var merged3250 = 0
        var extendedLow3250 = 0
        var extendedUltra3250 = 0

        fun addProfile3250(profile3250: Profile3250, polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>) {
            polys3250.forEachIndexed { idx3250, poly3250 ->
                val pts3250 = poly3250.pointsLocal
                val length3250 = arcLength3250(pts3250)
                val continuity3250 = continuity3250(pts3250)
                val minLength3250 = when (profile3250) {
                    Profile3250.NORMAL -> minSeedLength3250
                    Profile3250.LOW_CONTRAST -> minRecoverLength3250
                    Profile3250.ULTRA_LOW -> minRecoverLength3250 * 1.25f
                }
                if (pts3250.size < 5 || length3250 < minLength3250 || continuity3250 < 0.20f) {
                    discarded3250++
                    return@forEachIndexed
                }
                val best3250 = bestMergeTarget3250(
                    fused3250 = fused3250,
                    poly3250 = poly3250,
                    roiShort3250 = roiShort3250,
                    profile3250 = profile3250
                )
                if (best3250 != null) {
                    mergeInto3250(best3250, poly3250, profile3250, idx3250)
                    merged3250++
                    if (profile3250 == Profile3250.LOW_CONTRAST) extendedLow3250++
                    if (profile3250 == Profile3250.ULTRA_LOW) extendedUltra3250++
                    return@forEachIndexed
                }
                val canSeed3250 = profile3250 == Profile3250.NORMAL ||
                    (profile3250 == Profile3250.LOW_CONTRAST && length3250 >= minRecoverLength3250 * 1.15f && continuity3250 >= 0.32f) ||
                    (profile3250 == Profile3250.ULTRA_LOW && length3250 >= minRecoverLength3250 * 1.70f && continuity3250 >= 0.42f)
                if (!canSeed3250) {
                    discarded3250++
                    return@forEachIndexed
                }
                fused3250 += newFused3250(poly3250, profile3250, idx3250)
            }
        }

        addProfile3250(Profile3250.NORMAL, normal3250)
        addProfile3250(Profile3250.LOW_CONTRAST, low3250)
        addProfile3250(Profile3250.ULTRA_LOW, ultra3250)

        val beforeDedup3250 = fused3250
            .map { toCandidate3250(it, filPtsLocal3250, roiW3250, roiH3250) }
            .filter { it.poly3250.pointsLocal.size >= 5 && arcLength3250(it.poly3250.pointsLocal) >= minSeedLength3250 }
        if (debugVerbose3250) dumpPolys3250(ctx3250, grayRoiU83250, roiW3250, roiH3250, beforeDedup3250.map { it.poly3250 }, "FUSED_RIM_POLYLINES_BEFORE_DEDUP_$eyeLabel3250")

        val dedupResult3250 = dedupParallelRails3250(beforeDedup3250, filPtsLocal3250, roiW3250, roiH3250)
        val afterDedup3250 = dedupResult3250.first
        val dedupRejected3250 = dedupResult3250.second
        if (debugVerbose3250) dumpPolys3250(ctx3250, grayRoiU83250, roiW3250, roiH3250, afterDedup3250.map { it.poly3250 }, "FUSED_RIM_POLYLINES_AFTER_DEDUP_$eyeLabel3250")

        val acceptedRejected3250 = acceptUsefulFused3250(afterDedup3250, filPtsLocal3250, roiW3250, roiH3250, anatomyPolysLocal3250)
        val acceptedBeforeLimit3250 = acceptedRejected3250.first
        val rejected3250 = acceptedRejected3250.second + dedupRejected3250
        val fusedCandidates3250 = selectFinalBalanced3250(acceptedBeforeLimit3250)
        val fusedPolys3250 = fusedCandidates3250.map { it.poly3250 }
        if (debugVerbose3250) {
            dumpPolys3250(ctx3250, grayRoiU83250, roiW3250, roiH3250, acceptedBeforeLimit3250.map { it.poly3250 }, "FUSED_RIM_POLYLINES_ACCEPTED_$eyeLabel3250")
            dumpPolys3250(ctx3250, grayRoiU83250, roiW3250, roiH3250, rejected3250.map { it.poly3250 }, "FUSED_RIM_POLYLINES_REJECTED_$eyeLabel3250")
            dumpPolys3250(ctx3250, grayRoiU83250, roiW3250, roiH3250, fusedPolys3250, "FUSED_RIM_POLYLINES_FINAL_INPUT_TO_ARCFIT_$eyeLabel3250")
        }

        val avgContinuity3250 = fusedPolys3250.map { continuity3250(it.pointsLocal) }.ifEmpty { listOf(0f) }.average().toFloat()
        val maxGap3250 = fusedPolys3250.maxOfOrNull { maxGap3250(it.pointsLocal) } ?: 0f
        Log.d(
            TAG,
            "RIM_FUSION3250[$eyeLabel3250] fusedCount=${fusedPolys3250.size} discardedCount=${discarded3250 + rejected3250.size} mergedPairs=$merged3250 " +
                "extendedByLowContrast=$extendedLow3250 extendedByUltraLow=$extendedUltra3250 avgContinuity=${fmt3_3250(avgContinuity3250)} " +
                "maxGap=${fmt1_3250(maxGap3250)} elapsedMs=${(System.nanoTime() - startNs3250) / 1_000_000L}"
        )
        val inputPolyCount3250 = normal3250.size + low3250.size + ultra3250.size
        if (fusedPolys3250.size >= 64 || (inputPolyCount3250 > 0 && fusedPolys3250.size >= (inputPolyCount3250 * 0.85f).roundToInt())) {
            Log.d(TAG, "FUSED_RIM_FAIL3250[$eyeLabel3250] reason=no_visual_reduction_or_no_poly_reduction input=$inputPolyCount3250 final=${fusedPolys3250.size}")
        }
        if (debugVerbose3250) fusedCandidates3250.forEachIndexed { id3250, cand3250 ->
            val src3250 = cand3250.fused3250
            Log.d(
                TAG,
                "FUSED_POLY3250[$eyeLabel3250] id=$id3250 hash=${polyHash3250(cand3250.poly3250)} src=${src3250.sourceProfiles3250.joinToString(",")} " +
                    "len=${fmt1_3250(arcLength3250(cand3250.poly3250.pointsLocal))} support=${src3250.supportNormal3250}/${src3250.supportLowContrast3250}/${src3250.supportUltraLow3250} " +
                    "mergedFrom=${src3250.sourceIds3250.size} deduped=${cand3250.deduped3250} kept=true rejectReason=${cand3250.rejectReason3250} " +
                    "sectorHint=${cand3250.sectorHint3250} continuity=${fmt3_3250(continuity3250(cand3250.poly3250.pointsLocal))} " +
                    "maxGap=${fmt1_3250(maxGap3250(cand3250.poly3250.pointsLocal))} confidence=${fmt3_3250(cand3250.confidence3250)}"
            )
        }
        if (debugVerbose3250) rejected3250.take(40).forEachIndexed { id3250, cand3250 ->
            val src3250 = cand3250.fused3250
            Log.d(
                TAG,
                "FUSED_POLY3250[$eyeLabel3250] id=rej$id3250 hash=${polyHash3250(cand3250.poly3250)} src=${src3250.sourceProfiles3250.joinToString(",")} " +
                    "len=${fmt1_3250(arcLength3250(cand3250.poly3250.pointsLocal))} support=${src3250.supportNormal3250}/${src3250.supportLowContrast3250}/${src3250.supportUltraLow3250} " +
                    "mergedFrom=${src3250.sourceIds3250.size} deduped=${cand3250.deduped3250} kept=false rejectReason=${cand3250.rejectReason3250} " +
                    "sectorHint=${cand3250.sectorHint3250} continuity=${fmt3_3250(continuity3250(cand3250.poly3250.pointsLocal))} " +
                    "maxGap=${fmt1_3250(maxGap3250(cand3250.poly3250.pointsLocal))} confidence=${fmt3_3250(cand3250.confidence3250)}"
            )
        }
        val hints3250 = fusedPolys3250.map { sectorHint3250(it.pointsLocal, filPtsLocal3250, roiW3250, roiH3250) }
        Log.d(
            TAG,
            "ROLE_STAGE_AUDIT3250[$eyeLabel3250] preFitObservedTop=${hints3250.count { it == "TOP" }} " +
                "preFitObservedBottom=${hints3250.count { it == "BOTTOM" }} preFitObservedNasal=${hints3250.count { it == "NASAL" }} " +
                "preFitObservedTemporal=${hints3250.count { it == "TEMPORAL" }} preFitUnresolved=${hints3250.count { it == "MIXED" || it == "UNKNOWN" }} " +
                "preFitRejectedBySeedRadial=0 preFitRejectedByCorridor=0 promotedUnresolved=${hints3250.count { it == "MIXED" }}"
        )
        return Result3250(
            fusedPolys3250 = fusedPolys3250,
            fusedCount3250 = fusedPolys3250.size,
            discardedCount3250 = discarded3250,
            mergedPairs3250 = merged3250,
            extendedByLowContrast3250 = extendedLow3250,
            extendedByUltraLow3250 = extendedUltra3250
        )
    }

    private fun bestMergeTarget3250(
        fused3250: List<FusedMutable3250>,
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        roiShort3250: Float,
        profile3250: Profile3250
    ): FusedMutable3250? {
        val maxGap3250 = when (profile3250) {
            Profile3250.NORMAL -> max(8f, roiShort3250 * 0.032f)
            Profile3250.LOW_CONTRAST -> max(12f, roiShort3250 * 0.048f)
            Profile3250.ULTRA_LOW -> max(16f, roiShort3250 * 0.060f)
        }
        var best3250: FusedMutable3250? = null
        var bestScore3250 = Float.POSITIVE_INFINITY
        for (target3250 in fused3250) {
            val gap3250 = endpointGap3250(target3250.pointsLocal3250, poly3250.pointsLocal)
            if (gap3250 > maxGap3250) continue
            val tangent3250 = tangentDelta3250(target3250.pointsLocal3250, poly3250.pointsLocal)
            if (tangent3250 > 42f) continue
            val score3250 = gap3250 + tangent3250 * 0.35f
            if (score3250 < bestScore3250) {
                bestScore3250 = score3250
                best3250 = target3250
            }
        }
        return best3250
    }

    private fun newFused3250(poly3250: EdgeMapPolylineDebug3250.Polyline3250, profile3250: Profile3250, idx3250: Int): FusedMutable3250 {
        return FusedMutable3250(
            pointsLocal3250 = ArrayList(poly3250.pointsLocal),
            pointsGlobal3250 = ArrayList(poly3250.pointsGlobal),
            sourceProfiles3250 = linkedSetOf(profile3250),
            sourceIds3250 = arrayListOf("${profile3250.name}:$idx3250"),
            supportNormal3250 = if (profile3250 == Profile3250.NORMAL) poly3250.pointsLocal.size else 0,
            supportLowContrast3250 = if (profile3250 == Profile3250.LOW_CONTRAST) poly3250.pointsLocal.size else 0,
            supportUltraLow3250 = if (profile3250 == Profile3250.ULTRA_LOW) poly3250.pointsLocal.size else 0
        )
    }

    private fun mergeInto3250(target3250: FusedMutable3250, poly3250: EdgeMapPolylineDebug3250.Polyline3250, profile3250: Profile3250, idx3250: Int) {
        val appendNormal3250 = endpointDistance3250(target3250.pointsLocal3250.last(), poly3250.pointsLocal.first()) <=
            endpointDistance3250(target3250.pointsLocal3250.last(), poly3250.pointsLocal.last())
        val local3250 = if (appendNormal3250) poly3250.pointsLocal else poly3250.pointsLocal.asReversed()
        val global3250 = if (appendNormal3250) poly3250.pointsGlobal else poly3250.pointsGlobal.asReversed()
        target3250.pointsLocal3250 += local3250
        target3250.pointsGlobal3250 += global3250
        target3250.sourceProfiles3250 += profile3250
        target3250.sourceIds3250 += "${profile3250.name}:$idx3250"
        when (profile3250) {
            Profile3250.NORMAL -> target3250.supportNormal3250 += poly3250.pointsLocal.size
            Profile3250.LOW_CONTRAST -> target3250.supportLowContrast3250 += poly3250.pointsLocal.size
            Profile3250.ULTRA_LOW -> target3250.supportUltraLow3250 += poly3250.pointsLocal.size
        }
    }

    private fun toPolyline3250(fused3250: FusedMutable3250): EdgeMapPolylineDebug3250.Polyline3250 {
        val box3250 = bbox3250(fused3250.pointsLocal3250)
        return EdgeMapPolylineDebug3250.Polyline3250(
            pointsLocal = fused3250.pointsLocal3250.toList(),
            pointsGlobal = fused3250.pointsGlobal3250.toList(),
            areaPx = 0.0,
            perimeterPx = arcLength3250(fused3250.pointsLocal3250).toDouble(),
            bboxLocal = Rect(
                (box3250?.left ?: 0f).roundToInt(),
                (box3250?.top ?: 0f).roundToInt(),
                max(1, (box3250?.width() ?: 1f).roundToInt()),
                max(1, (box3250?.height() ?: 1f).roundToInt())
            ),
            pointCount = fused3250.pointsLocal3250.size
        )
    }

    private fun toCandidate3250(
        fused3250: FusedMutable3250,
        filPts3250: List<PointF>,
        roiW3250: Int,
        roiH3250: Int,
        rejectReason3250: String = "kept",
        deduped3250: Boolean = false
    ): FusedCandidate3250 {
        val poly3250 = toPolyline3250(fused3250)
        return FusedCandidate3250(
            fused3250 = fused3250,
            poly3250 = poly3250,
            sectorHint3250 = sectorHint3250(poly3250.pointsLocal, filPts3250, roiW3250, roiH3250),
            confidence3250 = confidence3250(poly3250.pointsLocal, fused3250),
            rejectReason3250 = rejectReason3250,
            deduped3250 = deduped3250
        )
    }

    private fun dedupParallelRails3250(
        candidates3250: List<FusedCandidate3250>,
        filPts3250: List<PointF>,
        roiW3250: Int,
        roiH3250: Int
    ): Pair<List<FusedCandidate3250>, List<FusedCandidate3250>> {
        val accepted3250 = ArrayList<FusedCandidate3250>()
        val rejected3250 = ArrayList<FusedCandidate3250>()
        candidates3250
            .sortedWith(compareByDescending<FusedCandidate3250> { it.confidence3250 }
                .thenByDescending { it.fused3250.supportNormal3250 }
                .thenByDescending { arcLength3250(it.poly3250.pointsLocal) })
            .forEach { cand3250 ->
                val duplicate3250 = accepted3250.firstOrNull { isParallelDuplicate3250(it, cand3250) }
                if (duplicate3250 == null) {
                    accepted3250 += cand3250
                } else {
                    rejected3250 += cand3250.copy(
                        rejectReason3250 = "dedup_parallel_rail:${duplicate3250.sectorHint3250}",
                        deduped3250 = true
                    )
                }
            }
        return accepted3250.map { toCandidate3250(it.fused3250, filPts3250, roiW3250, roiH3250, it.rejectReason3250, it.deduped3250) } to rejected3250
    }

    private fun isParallelDuplicate3250(a3250: FusedCandidate3250, b3250: FusedCandidate3250): Boolean {
        if (a3250.sectorHint3250 != b3250.sectorHint3250 && a3250.sectorHint3250 != "MIXED" && b3250.sectorHint3250 != "MIXED") return false
        val boxA3250 = bbox3250(a3250.poly3250.pointsLocal) ?: return false
        val boxB3250 = bbox3250(b3250.poly3250.pointsLocal) ?: return false
        if (!rectsOverlap3250(boxA3250, boxB3250)) return false
        val spanA3250 = max(boxA3250.width(), boxA3250.height()).coerceAtLeast(1f)
        val spanB3250 = max(boxB3250.width(), boxB3250.height()).coerceAtLeast(1f)
        val spanRatio3250 = min(spanA3250, spanB3250) / max(spanA3250, spanB3250)
        if (spanRatio3250 < 0.55f) return false
        val meanDist3250 = meanNearestDistance3250(a3250.poly3250.pointsLocal, b3250.poly3250.pointsLocal)
        val tangent3250 = tangentDelta3250(a3250.poly3250.pointsLocal, b3250.poly3250.pointsLocal)
        val endpoint3250 = endpointGap3250(a3250.poly3250.pointsLocal, b3250.poly3250.pointsLocal)
        return meanDist3250 in 0f..6.0f && tangent3250 <= 24f && (endpoint3250 <= 20f || overlapRatio3250(boxA3250, boxB3250) >= 0.38f)
    }

    private fun acceptUsefulFused3250(
        candidates3250: List<FusedCandidate3250>,
        filPts3250: List<PointF>,
        roiW3250: Int,
        roiH3250: Int,
        anatomyPolysLocal3250: List<List<PointF>>
    ): Pair<List<FusedCandidate3250>, List<FusedCandidate3250>> {
        val seedBox3250 = bbox3250(filPts3250)
        val accepted3250 = ArrayList<FusedCandidate3250>()
        val rejected3250 = ArrayList<FusedCandidate3250>()
        for (cand3250 in candidates3250) {
            val box3250 = bbox3250(cand3250.poly3250.pointsLocal)
            val length3250 = arcLength3250(cand3250.poly3250.pointsLocal)
            val continuity3250 = continuity3250(cand3250.poly3250.pointsLocal)
            val reason3250 = when {
                box3250 == null -> "empty"
                length3250 < max(18f, min(roiW3250, roiH3250) * 0.050f) -> "short_after_dedup"
                continuity3250 < 0.24f -> "low_continuity_after_dedup"
                seedBox3250 != null && farFromSeedBox3250(box3250, seedBox3250, roiW3250, roiH3250) -> "far_from_seed_box"
                else -> "kept"
            }
            if (reason3250 == "kept") accepted3250 += cand3250 else rejected3250 += cand3250.copy(rejectReason3250 = reason3250)
        }
        return accepted3250 to rejected3250
    }

    private fun selectFinalBalanced3250(candidates3250: List<FusedCandidate3250>): List<FusedCandidate3250> {
        val sorted3250 = candidates3250.sortedWith(compareByDescending<FusedCandidate3250> { it.confidence3250 }
            .thenByDescending { arcLength3250(it.poly3250.pointsLocal) })
        val out3250 = ArrayList<FusedCandidate3250>(24)
        fun takeHint3250(hint3250: String, limit3250: Int) {
            sorted3250.asSequence()
                .filter { it.sectorHint3250 == hint3250 && !out3250.contains(it) }
                .take((24 - out3250.size).coerceAtMost(limit3250).coerceAtLeast(0))
                .forEach { out3250 += it }
        }
        takeHint3250("BOTTOM", 7)
        takeHint3250("NASAL", 6)
        takeHint3250("TOP", 5)
        takeHint3250("TEMPORAL", 3)
        takeHint3250("MIXED", 3)
        sorted3250.asSequence()
            .filter { !out3250.contains(it) }
            .take(24 - out3250.size)
            .forEach { out3250 += it }
        return out3250
    }

    private fun farFromSeedBox3250(box3250: android.graphics.RectF, seedBox3250: android.graphics.RectF, roiW3250: Int, roiH3250: Int): Boolean {
        val expanded3250 = android.graphics.RectF(
            seedBox3250.left - seedBox3250.width() * 0.45f,
            seedBox3250.top - seedBox3250.height() * 0.42f,
            seedBox3250.right + seedBox3250.width() * 0.45f,
            seedBox3250.bottom + seedBox3250.height() * 0.42f
        )
        if (rectsOverlap3250(box3250, expanded3250)) return false
        val seedCx3250 = seedBox3250.centerX()
        val seedCy3250 = seedBox3250.centerY()
        val dx3250 = abs(box3250.centerX() - seedCx3250)
        val dy3250 = abs(box3250.centerY() - seedCy3250)
        val touchesRoi3250 = box3250.left <= 1f || box3250.top <= 1f || box3250.right >= roiW3250 - 2f || box3250.bottom >= roiH3250 - 2f
        return touchesRoi3250 && (dx3250 > seedBox3250.width() * 0.72f || dy3250 > seedBox3250.height() * 0.72f)
    }

    private fun anatomyHitFraction3250(points3250: List<PointF>, anatomyPolys3250: List<List<PointF>>): Float {
        if (points3250.isEmpty() || anatomyPolys3250.isEmpty()) return 0f
        var hit3250 = 0
        var total3250 = 0
        val step3250 = max(1, points3250.size / 96)
        var i3250 = 0
        while (i3250 < points3250.size) {
            val p3250 = points3250[i3250]
            total3250++
            if (anatomyPolys3250.any { poly3250 ->
                    poly3250.size >= 3 && (pointInPoly3250(p3250, poly3250) || distanceToPolyline3250(p3250, poly3250) <= 3.5f)
                }) {
                hit3250++
            }
            i3250 += step3250
        }
        return if (total3250 == 0) 0f else hit3250.toFloat() / total3250.toFloat()
    }

    private fun filBandFraction3250(points3250: List<PointF>, filPts3250: List<PointF>): Float {
        if (points3250.isEmpty() || filPts3250.isEmpty()) return 0f
        val seedBox3250 = bbox3250(filPts3250)
        val shortSide3250 = seedBox3250?.let { min(it.width(), it.height()) }?.coerceAtLeast(1f) ?: 80f
        val band3250 = (shortSide3250 * 0.085f).coerceIn(6f, 18f)
        var hit3250 = 0
        var total3250 = 0
        val step3250 = max(1, points3250.size / 96)
        var i3250 = 0
        while (i3250 < points3250.size) {
            total3250++
            if (nearestDistance3250(points3250[i3250], filPts3250) <= band3250) hit3250++
            i3250 += step3250
        }
        return if (total3250 == 0) 0f else hit3250.toFloat() / total3250.toFloat()
    }

    private fun nearestDistance3250(p3250: PointF, pts3250: List<PointF>): Float {
        var best3250 = Float.POSITIVE_INFINITY
        val step3250 = max(1, pts3250.size / 180)
        var i3250 = 0
        while (i3250 < pts3250.size) {
            best3250 = min(best3250, endpointDistance3250(p3250, pts3250[i3250]))
            i3250 += step3250
        }
        return best3250
    }

    private fun pointInPoly3250(p3250: PointF, poly3250: List<PointF>): Boolean {
        var inside3250 = false
        var j3250 = poly3250.lastIndex
        for (i3250 in poly3250.indices) {
            val pi3250 = poly3250[i3250]
            val pj3250 = poly3250[j3250]
            val crosses3250 = (pi3250.y > p3250.y) != (pj3250.y > p3250.y) &&
                p3250.x < (pj3250.x - pi3250.x) * (p3250.y - pi3250.y) / ((pj3250.y - pi3250.y).takeIf { abs(it) > 1e-3f } ?: 1e-3f) + pi3250.x
            if (crosses3250) inside3250 = !inside3250
            j3250 = i3250
        }
        return inside3250
    }

    private fun distanceToPolyline3250(p3250: PointF, poly3250: List<PointF>): Float {
        var best3250 = Float.POSITIVE_INFINITY
        for (i3250 in 1 until poly3250.size) {
            best3250 = min(best3250, distancePointSegment3250(p3250, poly3250[i3250 - 1], poly3250[i3250]))
        }
        return best3250
    }

    private fun distancePointSegment3250(p3250: PointF, a3250: PointF, b3250: PointF): Float {
        val vx3250 = b3250.x - a3250.x
        val vy3250 = b3250.y - a3250.y
        val len23250 = vx3250 * vx3250 + vy3250 * vy3250
        if (len23250 <= 1e-3f) return endpointDistance3250(p3250, a3250)
        val t3250 = (((p3250.x - a3250.x) * vx3250 + (p3250.y - a3250.y) * vy3250) / len23250).coerceIn(0f, 1f)
        return endpointDistance3250(p3250, PointF(a3250.x + vx3250 * t3250, a3250.y + vy3250 * t3250))
    }

    private fun polyHash3250(poly3250: EdgeMapPolylineDebug3250.Polyline3250): String {
        var h3250 = 17
        val step3250 = max(1, poly3250.pointsLocal.size / 12)
        var i3250 = 0
        while (i3250 < poly3250.pointsLocal.size) {
            val p3250 = poly3250.pointsLocal[i3250]
            h3250 = h3250 * 31 + p3250.x.roundToInt()
            h3250 = h3250 * 31 + p3250.y.roundToInt()
            i3250 += step3250
        }
        h3250 = h3250 * 31 + poly3250.pointsLocal.size
        return java.lang.Integer.toHexString(h3250)
    }

    private fun dumpPolys3250(
        ctx3250: Context?,
        grayRoiU83250: ByteArray?,
        w3250: Int,
        h3250: Int,
        polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        name3250: String
    ) {
        if (ctx3250 == null || w3250 <= 0 || h3250 <= 0) return
        val bmp3250 = Bitmap.createBitmap(w3250, h3250, Bitmap.Config.ARGB_8888)
        val canvas3250 = Canvas(bmp3250)
        canvas3250.drawColor(Color.BLACK)
        val paint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.YELLOW
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
        }
        polys3250.forEachIndexed { idx3250, poly3250 ->
            paint3250.color = debugColor3250(idx3250)
            val pts3250 = poly3250.pointsLocal
            for (i3250 in 1 until pts3250.size) {
                canvas3250.drawLine(pts3250[i3250 - 1].x, pts3250[i3250 - 1].y, pts3250[i3250].x, pts3250[i3250].y, paint3250)
            }
        }
        EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(ctx3250, bmp3250, name3250)
    }

    private fun sectorHint3250(points3250: List<PointF>, filPts3250: List<PointF>, roiW3250: Int, roiH3250: Int): String {
        if (points3250.isEmpty()) return "UNKNOWN"
        val box3250 = bbox3250(filPts3250) ?: return "UNKNOWN"
        val c3250 = centroid3250(points3250)
        val h3250 = box3250.height().coerceAtLeast(1f)
        val w3250 = box3250.width().coerceAtLeast(1f)
        val spanX3250 = (bbox3250(points3250)?.width() ?: 0f)
        val spanY3250 = (bbox3250(points3250)?.height() ?: 0f)
        if (spanX3250 > roiW3250 * 0.55f || spanY3250 > roiH3250 * 0.55f) return "MIXED"
        return when {
            c3250.y <= box3250.top + h3250 * 0.32f -> "TOP"
            c3250.y >= box3250.top + h3250 * 0.68f -> "BOTTOM"
            c3250.x <= box3250.left + w3250 * 0.34f -> "NASAL"
            c3250.x >= box3250.right - w3250 * 0.34f -> "TEMPORAL"
            else -> "MIXED"
        }
    }

    private fun confidence3250(points3250: List<PointF>, fused3250: FusedMutable3250?): Float {
        val sourceBoost3250 = when {
            fused3250 == null -> 0f
            fused3250.sourceProfiles3250.contains(Profile3250.NORMAL) && fused3250.sourceProfiles3250.contains(Profile3250.LOW_CONTRAST) -> 0.20f
            fused3250.sourceProfiles3250.contains(Profile3250.NORMAL) -> 0.12f
            fused3250.sourceProfiles3250.contains(Profile3250.LOW_CONTRAST) -> 0.06f
            else -> 0f
        }
        return (continuity3250(points3250) * 0.55f + (arcLength3250(points3250) / 180f).coerceIn(0f, 1f) * 0.25f + sourceBoost3250).coerceIn(0f, 1f)
    }

    private fun endpointGap3250(a3250: List<PointF>, b3250: List<PointF>): Float {
        if (a3250.isEmpty() || b3250.isEmpty()) return Float.POSITIVE_INFINITY
        return listOf(
            endpointDistance3250(a3250.first(), b3250.first()),
            endpointDistance3250(a3250.first(), b3250.last()),
            endpointDistance3250(a3250.last(), b3250.first()),
            endpointDistance3250(a3250.last(), b3250.last())
        ).minOrNull() ?: Float.POSITIVE_INFINITY
    }

    private fun meanNearestDistance3250(a3250: List<PointF>, b3250: List<PointF>): Float {
        if (a3250.isEmpty() || b3250.isEmpty()) return Float.POSITIVE_INFINITY
        val step3250 = max(1, a3250.size / 64)
        var sum3250 = 0f
        var count3250 = 0
        var i3250 = 0
        while (i3250 < a3250.size) {
            var best3250 = Float.POSITIVE_INFINITY
            val p3250 = a3250[i3250]
            val stepB3250 = max(1, b3250.size / 64)
            var j3250 = 0
            while (j3250 < b3250.size) {
                best3250 = min(best3250, endpointDistance3250(p3250, b3250[j3250]))
                j3250 += stepB3250
            }
            sum3250 += best3250
            count3250++
            i3250 += step3250
        }
        return if (count3250 == 0) Float.POSITIVE_INFINITY else sum3250 / count3250.toFloat()
    }

    private fun rectsOverlap3250(a3250: android.graphics.RectF, b3250: android.graphics.RectF): Boolean {
        return a3250.left <= b3250.right && a3250.right >= b3250.left && a3250.top <= b3250.bottom && a3250.bottom >= b3250.top
    }

    private fun overlapRatio3250(a3250: android.graphics.RectF, b3250: android.graphics.RectF): Float {
        val l3250 = max(a3250.left, b3250.left)
        val t3250 = max(a3250.top, b3250.top)
        val r3250 = min(a3250.right, b3250.right)
        val btm3250 = min(a3250.bottom, b3250.bottom)
        val iw3250 = (r3250 - l3250).coerceAtLeast(0f)
        val ih3250 = (btm3250 - t3250).coerceAtLeast(0f)
        val inter3250 = iw3250 * ih3250
        val small3250 = min(a3250.width() * a3250.height(), b3250.width() * b3250.height()).coerceAtLeast(1f)
        return (inter3250 / small3250).coerceIn(0f, 1f)
    }

    private fun tangentDelta3250(a3250: List<PointF>, b3250: List<PointF>): Float {
        val da3250 = tangentDeg3250(a3250)
        val db3250 = tangentDeg3250(b3250)
        var diff3250 = abs(da3250 - db3250)
        while (diff3250 > 180f) diff3250 -= 180f
        return min(diff3250, 180f - diff3250)
    }

    private fun tangentDeg3250(points3250: List<PointF>): Float {
        if (points3250.size < 2) return 0f
        val a3250 = points3250.first()
        val b3250 = points3250.last()
        return Math.toDegrees(atan2((b3250.y - a3250.y).toDouble(), (b3250.x - a3250.x).toDouble())).toFloat()
    }

    private fun continuity3250(points3250: List<PointF>): Float {
        if (points3250.size < 3) return 1f
        val steps3250 = ArrayList<Float>(points3250.size - 1)
        for (i3250 in 1 until points3250.size) {
            steps3250 += endpointDistance3250(points3250[i3250 - 1], points3250[i3250])
        }
        val mean3250 = (steps3250.sum() / steps3250.size).coerceAtLeast(1f)
        val ok3250 = steps3250.count { it <= mean3250 * 2.8f }
        return (ok3250.toFloat() / steps3250.size.toFloat()).coerceIn(0f, 1f)
    }

    private fun maxGap3250(points3250: List<PointF>): Float {
        var max3250 = 0f
        for (i3250 in 1 until points3250.size) {
            max3250 = max(max3250, endpointDistance3250(points3250[i3250 - 1], points3250[i3250]))
        }
        return max3250
    }

    private fun arcLength3250(points3250: List<PointF>): Float {
        var sum3250 = 0f
        for (i3250 in 1 until points3250.size) {
            sum3250 += endpointDistance3250(points3250[i3250 - 1], points3250[i3250])
        }
        return sum3250
    }

    private fun endpointDistance3250(a3250: PointF, b3250: PointF): Float {
        return hypot(a3250.x - b3250.x, a3250.y - b3250.y)
    }

    private fun debugColor3250(i3250: Int): Int {
        val palette3250 = intArrayOf(
            Color.YELLOW,
            Color.CYAN,
            Color.GREEN,
            Color.MAGENTA,
            Color.WHITE,
            Color.rgb(255, 128, 0),
            Color.rgb(0, 255, 128),
            Color.rgb(255, 0, 128)
        )
        return palette3250[i3250 % palette3250.size]
    }

    private fun centroid3250(points3250: List<PointF>): PointF {
        if (points3250.isEmpty()) return PointF()
        return PointF(
            points3250.sumOf { it.x.toDouble() }.toFloat() / points3250.size.toFloat(),
            points3250.sumOf { it.y.toDouble() }.toFloat() / points3250.size.toFloat()
        )
    }

    private fun bbox3250(points3250: List<PointF>): android.graphics.RectF? {
        if (points3250.isEmpty()) return null
        var l3250 = Float.POSITIVE_INFINITY
        var t3250 = Float.POSITIVE_INFINITY
        var r3250 = Float.NEGATIVE_INFINITY
        var b3250 = Float.NEGATIVE_INFINITY
        for (p3250 in points3250) {
            if (p3250.x < l3250) l3250 = p3250.x
            if (p3250.y < t3250) t3250 = p3250.y
            if (p3250.x > r3250) r3250 = p3250.x
            if (p3250.y > b3250) b3250 = p3250.y
        }
        return android.graphics.RectF(l3250, t3250, r3250, b3250)
    }

    private fun fmt1_3250(v3250: Float): String = String.format(Locale.US, "%.1f", v3250)
    private fun fmt3_3250(v3250: Float): String = String.format(Locale.US, "%.3f", v3250)
}
