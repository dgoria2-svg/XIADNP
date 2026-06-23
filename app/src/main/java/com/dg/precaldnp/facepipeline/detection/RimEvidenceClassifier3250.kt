package com.dg.precaldnp.facepipeline.detection

import android.graphics.PointF
import android.graphics.RectF
import android.util.Log
import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object RimEvidenceClassifier3250 {
    private const val TAG = "RimEvidenceClassifier3250"

    private data class ObservedArcSeed3250(
        val xLeft3250: Float?,
        val xRight3250: Float?,
        val bottomY3250: Float?,
        val topY3250: Float?,
        val center3250: PointF,
        val seedBox3250: RectF,
        val xSource3250: String,
        val ySource3250: String,
        val partial3250: Boolean,
        val validHoleClassification3250: Boolean,
        val reason3250: String
    )

    private data class ObservedArcStats3250(
        val idx3250: Int,
        val poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        val box3250: RectF,
        val center3250: PointF,
        val arcLengthPx3250: Float,
        val spanX3250: Float,
        val spanY3250: Float,
        val continuity3250: Float,
        val gapScore3250: Float,
        val filMedianDistPx3250: Float = 999f,
        val filNearFrac163250: Float = 0f,
        val structural3250: Boolean
    )

    private data class Classified3250(
        val idx3250: Int,
        val poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        val role3250: String,
        val sector3250: String,
        val arcLengthPx3250: Float,
        val spanX3250: Float,
        val spanY3250: Float,
        val continuity3250: Float,
        val gapScore3250: Float,
        val supportScore3250: Float,
        val pose3250: Boolean,
        val reason3250: String
    )

    fun keepExistingClassification3250(evidence3250: EyeRimEvidence3250): EyeRimEvidence3250 = evidence3250
    fun classifyOfficialHole3250(
        eyeLabel3250: DnpEyeLabel3250,
        sourcePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filPtsLocal3250: List<PointF>,
        pupilLocal3250: PointF,
        edgeU83250: ByteArray,
        vetoMaskU83250: ByteArray?,
        roiW3250: Int,
        roiH3250: Int,
        pxPerMm3250: Float,
        hboxMm3250: Float,
        vboxMm3250: Float
    ): EyeRimEvidence3250 {
        val eyeWire3250 = eyeLabel3250.wireName3250

        Log.d(
            TAG,
            "RIM_EVIDENCE_CLASSIFY_OFFICIAL3250[$eyeWire3250] " +
                    "sourcePolys=${sourcePolys3250.size} " +
                    "sourcePts=${sourcePolys3250.sumOf { it.pointsLocal.size }} " +
                    "filPts=${filPtsLocal3250.size} " +
                    "pupil=${formatPointF3250(pupilLocal3250)} " +
                    "roi=${roiW3250}x$roiH3250 " +
                    "pxmm=${fmt13250(pxPerMm3250)} " +
                    "hboxMm=${fmt13250(hboxMm3250)} " +
                    "vboxMm=${fmt13250(vboxMm3250)} " +
                    "edgeBytes=${edgeU83250.size} " +
                    "veto=${vetoMaskU83250?.size ?: 0} " +
                    "engine=observed_arcs_legacy_wrapper " +
                    "next=fil_sampling_radial_tangent"
        )

        return classifyObservedArcsOnly3250(
            eyeLabel3250 = eyeLabel3250,
            input3250 = sourcePolys3250,
            filPtsLocal3250 = filPtsLocal3250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250,
            maxPoseKeep3250 = 96,
            maxSupportKeep3250 = 96,
            maxDrawKeep3250 = 160
        )
    }
    fun classifyObservedArcsOnly3250(
        eyeLabel3250: DnpEyeLabel3250,
        input3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filPtsLocal3250: List<PointF>,
        roiW3250: Int,
        roiH3250: Int,
        maxPoseKeep3250: Int,
        maxSupportKeep3250: Int,
        maxDrawKeep3250: Int
    ): EyeRimEvidence3250 {
        val eyeWire3250 = eyeLabel3250.wireName3250
        Log.d(
            TAG,
            "INOUT_FIL_BYPASS3250[$eyeWire3250] enabled=false selectorUsesFil=true " +
                "selectorUsesRsector=false selectorUsesDistToFil=true arcfitMayUseFil=true"
        )
        if (input3250.isEmpty() || roiW3250 <= 0 || roiH3250 <= 0) {
            val emptySeed3250 = RectF(0f, 0f, roiW3250.toFloat().coerceAtLeast(0f), roiH3250.toFloat().coerceAtLeast(0f))
            Log.d(
                TAG,
                "OBSERVED_ARC_SEED3250[$eyeWire3250] inputPolys=${input3250.size} eyeFilteredPolys=${input3250.size} " +
                    "xLeft=null xRight=null xSource=observed_lateral_arcs bottomY=null topY=null " +
                    "ySource=partial seedCenter=(${fmt13250(emptySeed3250.centerX())},${fmt13250(emptySeed3250.centerY())}) " +
                    "seedBox=${formatRectF3250(emptySeed3250)} usesFil=false"
            )
            Log.d(TAG, "AGUJERO_OBSERVED_CONTRACT3250[$eyeWire3250] poseTop=0 poseBottom=0 poseNasal=0 poseTemporal=0 support=0 unknown=0 usesFil=false partial=true validHoleClassification3250=false")
            Log.d(TAG, "CAND_STRUCT_SELECT3250[$eyeWire3250] input=${input3250.size} keptPose=0 keptSupport=0 byTop=0 byBottom=0 byNasal=0 byTemporal=0 byCorner=0 reason=observed_empty")
            return EyeRimEvidence3250(
                eyeLabel3250 = eyeLabel3250,
                rawPolys3250 = input3250,
                posePolys3250 = emptyList(),
                supportPolys3250 = emptyList(),
                rejectedPolys3250 = input3250,
                source3250 = "observed_arcs_only",
                reason3250 = "observed_empty",
                partial3250 = true,
                validHoleClassification3250 = false
            )
        }

        val roiShort3250 = min(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val roiLong3250 = max(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val minArc3250 = max(10f, roiShort3250 * 0.025f)
        val filCorridorPx3250 = max(18f, roiShort3250 * 0.075f)
        var rejectedFarFil3250 = 0
        val stats3250 = input3250.mapIndexedNotNull { idx3250, poly3250 ->
            val pts3250 = poly3250.pointsLocal
            val box3250 = bboxOf3250(pts3250) ?: return@mapIndexedNotNull null
            val arc3250 = arcLengthPx3250(pts3250)
            val spanX3250 = box3250.width()
            val spanY3250 = box3250.height()
            val continuity3250 = continuityRatio3250(pts3250)
            val gap3250 = gapScore3250(pts3250)
            val filDists3250 = distancesToFil3250(pts3250, filPtsLocal3250)
            val filMedian3250 = medianFloat3250(filDists3250)
            val filNear163250 = if (filDists3250.isEmpty()) {
                0f
            } else {
                filDists3250.count { it <= filCorridorPx3250 }.toFloat() / filDists3250.size.toFloat()
            }
            val huge3250 = spanX3250 > roiW3250 * 0.74f || spanY3250 > roiH3250 * 0.74f
            val touchesRoi3250 =
                box3250.left <= 1f || box3250.top <= 1f || box3250.right >= roiW3250 - 2f || box3250.bottom >= roiH3250 - 2f
            val corridorOk3250 = filPtsLocal3250.size < 8 ||
                filMedian3250 <= filCorridorPx3250 * 1.45f ||
                filNear163250 >= 0.18f
            val structuralBase3250 =
                !huge3250 &&
                    !touchesRoi3250 &&
                    arc3250 >= minArc3250 &&
                    continuity3250 >= 0.18f &&
                    gap3250 >= 0.08f
            if (structuralBase3250 && !corridorOk3250) rejectedFarFil3250++
            ObservedArcStats3250(
                idx3250 = idx3250,
                poly3250 = poly3250,
                box3250 = box3250,
                center3250 = PointF(box3250.centerX(), box3250.centerY()),
                arcLengthPx3250 = arc3250,
                spanX3250 = spanX3250,
                spanY3250 = spanY3250,
                continuity3250 = continuity3250,
                gapScore3250 = gap3250,
                filMedianDistPx3250 = filMedian3250,
                filNearFrac163250 = filNear163250,
                structural3250 = structuralBase3250 && corridorOk3250
            )
        }
        Log.d(
            TAG,
            "FIL_CORRIDOR_GATE3250[$eyeWire3250] inputPolys=${input3250.size} corridorPx=${fmt13250(filCorridorPx3250)} " +
                "rejectedFarFromSeed=$rejectedFarFil3250 seedPts=${filPtsLocal3250.size} reason=outside_fil_seed_corridor"
        )
        val structural3250 = stats3250.filter { it.structural3250 }
        val lateral3250 = structural3250.filter {
            it.spanY3250 >= max(roiShort3250 * 0.10f, it.spanX3250 * 1.15f) &&
                it.arcLengthPx3250 >= minArc3250 * 1.15f
        }
        val horizontal3250 = structural3250.filter {
            it.spanX3250 >= max(roiShort3250 * 0.10f, it.spanY3250 * 1.05f) &&
                it.arcLengthPx3250 >= minArc3250
        }
        val xLeft3250: Float?
        val xRight3250: Float?
        val xSource3250: String
        if (lateral3250.size >= 2) {
            xLeft3250 = observedQuantile3250(lateral3250.map { it.center3250.x }, 0.15f)
            xRight3250 = observedQuantile3250(lateral3250.map { it.center3250.x }, 0.85f)
            xSource3250 = "observed_lateral_arcs"
        } else {
            xLeft3250 = observedQuantile3250(structural3250.map { it.box3250.left }, 0.12f)
            xRight3250 = observedQuantile3250(structural3250.map { it.box3250.right }, 0.88f)
            xSource3250 = "observed_structural_extents"
        }
        val bottomY3250 = observedQuantile3250(horizontal3250.map { it.center3250.y }, 0.88f)
            ?: observedQuantile3250(structural3250.map { it.box3250.bottom }, 0.86f)
        val topY3250 = observedQuantile3250(horizontal3250.map { it.center3250.y }, 0.12f)
            ?: observedQuantile3250(structural3250.map { it.box3250.top }, 0.14f)
        val ySource3250 = when {
            bottomY3250 != null && topY3250 != null -> "observed_arcs"
            bottomY3250 != null -> "bottom_only"
            else -> "partial"
        }
        val fallbackBox3250 = bboxOf3250(structural3250.flatMap { it.poly3250.pointsLocal })
            ?: RectF(0f, 0f, roiW3250.toFloat(), roiH3250.toFloat())
        val seedLeft3250 = xLeft3250 ?: fallbackBox3250.left
        val seedRight3250 = xRight3250 ?: fallbackBox3250.right
        val seedTop3250 = topY3250 ?: fallbackBox3250.top
        val seedBottom3250 = bottomY3250 ?: fallbackBox3250.bottom
        val seedBox3250 = RectF(
            min(seedLeft3250, seedRight3250).coerceIn(0f, roiW3250.toFloat()),
            min(seedTop3250, seedBottom3250).coerceIn(0f, roiH3250.toFloat()),
            max(seedLeft3250, seedRight3250).coerceIn(0f, roiW3250.toFloat()),
            max(seedTop3250, seedBottom3250).coerceIn(0f, roiH3250.toFloat())
        )
        val seedCenter3250 = PointF(seedBox3250.centerX(), seedBox3250.centerY())
        val lateralOk3250 = xLeft3250 != null && xRight3250 != null && abs(xRight3250 - xLeft3250) >= roiShort3250 * 0.22f
        val bottomOk3250 = bottomY3250 != null
        val partial3250 = !lateralOk3250 || !bottomOk3250 || topY3250 == null
        val validObservedSeed3250 = lateralOk3250 && bottomOk3250
        val reasonSeed3250 = when {
            !lateralOk3250 -> "missing_reliable_laterals"
            !bottomOk3250 -> "missing_reliable_bottom"
            topY3250 == null -> "partial_top_missing"
            else -> "ok"
        }
        val seed3250 = ObservedArcSeed3250(
            xLeft3250 = xLeft3250,
            xRight3250 = xRight3250,
            bottomY3250 = bottomY3250,
            topY3250 = topY3250,
            center3250 = seedCenter3250,
            seedBox3250 = seedBox3250,
            xSource3250 = xSource3250,
            ySource3250 = ySource3250,
            partial3250 = partial3250,
            validHoleClassification3250 = validObservedSeed3250,
            reason3250 = reasonSeed3250
        )
        Log.d(
            TAG,
            "OBSERVED_ARC_SEED3250[$eyeWire3250] inputPolys=${input3250.size} eyeFilteredPolys=${input3250.size} " +
                "xLeft=${fmtNullable13250(seed3250.xLeft3250)} xRight=${fmtNullable13250(seed3250.xRight3250)} " +
                "xSource=${seed3250.xSource3250} bottomY=${fmtNullable13250(seed3250.bottomY3250)} " +
                "topY=${fmtNullable13250(seed3250.topY3250)} ySource=${seed3250.ySource3250} " +
                "seedCenter=${formatPointF3250(seed3250.center3250)} seedBox=${formatRectF3250(seed3250.seedBox3250)} usesFil=false"
        )

        val candidates3250 = buildObservedRoleCandidates3250(eyeLabel3250, stats3250, seed3250, roiShort3250, roiLong3250)
        val poseCandidates3250 = candidates3250
            .filter { it.pose3250 }
            .sortedWith(classifiedComparator3250())
            .take(maxPoseKeep3250)
        val selectedPoseIds3250 = poseCandidates3250.map { it.idx3250 }.toSet()
        val supportCandidates3250 = candidates3250
            .filter { it.role3250 == "OUTER_RIM" && !selectedPoseIds3250.contains(it.idx3250) }
            .sortedWith(classifiedComparator3250())
            .take((maxSupportKeep3250 - poseCandidates3250.size).coerceAtLeast(0))
        val draw3250 = poseCandidates3250.take(maxDrawKeep3250)
        val rejected3250 = candidates3250.filter { it.role3250 == "REJECT" || it.role3250 == "UNKNOWN" }

        Log.d(
            TAG,
            "AGUJERO_OBSERVED_CONTRACT3250[$eyeWire3250] " +
                "poseTop=${poseCandidates3250.count { it.sector3250 == "TOP" }} " +
                "poseBottom=${poseCandidates3250.count { it.sector3250 == "BOTTOM" }} " +
                "poseNasal=${poseCandidates3250.count { it.sector3250 == "NASAL" }} " +
                "poseTemporal=${poseCandidates3250.count { it.sector3250 == "TEMPORAL" }} " +
                "support=${supportCandidates3250.size} unpairedSupportRejected=${candidates3250.count { it.role3250 == "SUPPORT_ONLY" }} unknown=${candidates3250.count { it.role3250 == "UNKNOWN" }} " +
                "usesFil=false partial=${seed3250.partial3250} validHoleClassification=${seed3250.validHoleClassification3250}"
        )
        Log.d(
            TAG,
            "INOUT_COMPARE_OLD_VS_OBSERVED3250[$eyeWire3250] oldPose=not_evaluated observedPose=${poseCandidates3250.size} " +
                "oldUsedFil=true observedUsedFil=false"
        )
        Log.d(
            TAG,
            "CAND_STRUCT_SELECT3250[$eyeWire3250] input=${input3250.size} keptPose=${poseCandidates3250.size} keptSupport=${supportCandidates3250.size} " +
                "byTop=${poseCandidates3250.count { it.sector3250 == "TOP" }} byBottom=${poseCandidates3250.count { it.sector3250 == "BOTTOM" }} " +
                "byNasal=${poseCandidates3250.count { it.sector3250 == "NASAL" }} byTemporal=${poseCandidates3250.count { it.sector3250 == "TEMPORAL" }} " +
                "byCorner=0 reason=observed_arcs_only_${seed3250.reason3250}"
        )
        Log.d(TAG, "CAND_LIMIT3250[$eyeWire3250] input=${input3250.size} keptFit=${poseCandidates3250.size} keptDraw=${draw3250.size}")
        Log.d(
            TAG,
            "TRAMO_CONTRACT3250[$eyeWire3250] poseSegments=${poseCandidates3250.size} withR=0 " +
                "inner=${poseCandidates3250.count { it.role3250 == "INNER_RIM" }} bottom=${poseCandidates3250.count { it.sector3250 == "BOTTOM" }} " +
                "top=${poseCandidates3250.count { it.sector3250 == "TOP" }} nasal=${poseCandidates3250.count { it.sector3250 == "NASAL" }} " +
                "temporal=${poseCandidates3250.count { it.sector3250 == "TEMPORAL" }} avgArcLen=${fmt13250(poseCandidates3250.map { it.arcLengthPx3250 }.averageOrZero3250())} " +
                "avgRadialStd=0.0 syntheticSuspect=0"
        )
        poseCandidates3250.forEachIndexed { rank3250, cand3250 ->
            Log.d(
                TAG,
                "POLY_ARC_POSE_SOURCE3250[$eyeWire3250] candidateId=$rank3250 class=${cand3250.sector3250} " +
                    "arcLen=${fmt13250(cand3250.arcLengthPx3250)} spanX=${fmt13250(cand3250.spanX3250)} spanY=${fmt13250(cand3250.spanY3250)} " +
                    "sector=${cand3250.sector3250} rSector=-1 role=${cand3250.role3250} innerScore=${fmt33250(if (cand3250.role3250 == "INNER_RIM") 1f else 0f)} " +
                    "outerPenalty=${fmt33250(if (cand3250.role3250 == "OUTER_RIM") 1f else 0f)} corridorPenalty=0.000 supportScore=${fmt33250(cand3250.supportScore3250)} usedForPose=true"
            )
        }
        val nasalInner3250 =
        candidates3250
            .filter { it.role3250 == "INNER_RIM" && it.sector3250 == "NASAL" }
            .map { it.poly3250 }

        val nasalOuter3250 =
            candidates3250
                .filter {
                    (it.role3250 == "OUTER_RIM" || it.role3250 == "SUPPORT_ONLY") &&
                            it.sector3250 == "NASAL"
                }
                .map { it.poly3250 }

        val temporalInner3250 =
            candidates3250
                .filter { it.role3250 == "INNER_RIM" && it.sector3250 == "TEMPORAL" }
                .map { it.poly3250 }

        val temporalOuter3250 =
            candidates3250
                .filter {
                    (it.role3250 == "OUTER_RIM" || it.role3250 == "SUPPORT_ONLY") &&
                            it.sector3250 == "TEMPORAL"
                }
                .map { it.poly3250 }

        val topInner3250 =
            candidates3250
                .filter { it.role3250 == "INNER_RIM" && it.sector3250 == "TOP" }
                .map { it.poly3250 }

        val topOuter3250 =
            candidates3250
                .filter {
                    (it.role3250 == "OUTER_RIM" || it.role3250 == "SUPPORT_ONLY") &&
                            it.sector3250 == "TOP"
                }
                .map { it.poly3250 }

        val bottomInner3250 =
            candidates3250
                .filter { it.role3250 == "INNER_RIM" && it.sector3250 == "BOTTOM" }
                .map { it.poly3250 }

        val bottomOuter3250 =
            candidates3250
                .filter {
                    (it.role3250 == "OUTER_RIM" || it.role3250 == "SUPPORT_ONLY") &&
                            it.sector3250 == "BOTTOM"
                }
                .map { it.poly3250 }

        val unclassified3250 =
            candidates3250
                .filter {
                    it.role3250 == "UNKNOWN" ||
                            it.role3250 == "REJECT"
                }
                .map { it.poly3250 }

        return RimEvidenceBuilder3250.buildFromHoleBuckets3250(
            eyeLabel3250 = eyeLabel3250,
            rawPolys3250 = input3250,

            nasalInnerPolys3250 = nasalInner3250,
            nasalOuterPolys3250 = nasalOuter3250,

            temporalInnerPolys3250 = temporalInner3250,
            temporalOuterPolys3250 = temporalOuter3250,

            topInnerPolys3250 = topInner3250,
            topOuterPolys3250 = topOuter3250,

            bottomInnerPolys3250 = bottomInner3250,
            bottomOuterPolys3250 = bottomOuter3250,

            unclassifiedPolys3250 = unclassified3250,

            source3250 = "observed_arcs_only",
            reason3250 = "observed_arcs_only_${seed3250.reason3250}"
        )

    }

    private fun buildObservedRoleCandidates3250(
        eyeLabel3250: DnpEyeLabel3250,
        stats3250: List<ObservedArcStats3250>,
        seed3250: ObservedArcSeed3250,
        roiShort3250: Float,
        roiLong3250: Float
    ): List<Classified3250> {
        data class MutableRole3250(
            val stats3250: ObservedArcStats3250,
            var role3250: String,
            var pose3250: Boolean,
            var supportOnly3250: Boolean,
            var reason3250: String,
            val sector3250: String
        )

        val eyeWire3250 = eyeLabel3250.wireName3250
        val mutable3250 = stats3250.map { stat3250 ->
            val sector3250 = observedSectorForStats3250(eyeLabel3250, stat3250, seed3250)
            MutableRole3250(
                stats3250 = stat3250,
                role3250 = if (stat3250.structural3250) "SUPPORT_ONLY" else "REJECT",
                pose3250 = false,
                supportOnly3250 = stat3250.structural3250,
                reason3250 = if (stat3250.structural3250) "observed_support_no_pair" else "rejected_non_structural_observed",
                sector3250 = sector3250
            )
        }
        val usedInPair3250 = HashSet<Int>()
        for (sector3250 in listOf("BOTTOM", "NASAL", "TEMPORAL", "TOP")) {
            val group3250 = mutable3250
                .filter { it.stats3250.structural3250 && it.sector3250 == sector3250 }
                .sortedByDescending { it.stats3250.arcLengthPx3250 }
            val pairAttempts3250 = ArrayList<Triple<MutableRole3250, MutableRole3250, Float>>()
            for (i3250 in group3250.indices) {
                for (j3250 in i3250 + 1 until group3250.size) {
                    val a3250 = group3250[i3250]
                    val b3250 = group3250[j3250]
                    pairAttempts3250 += Triple(a3250, b3250, distPoints3250(a3250.stats3250.center3250, b3250.stats3250.center3250))
                }
            }
            for ((a3250, b3250, gap3250) in pairAttempts3250.sortedBy { it.third }) {
                if (usedInPair3250.contains(a3250.stats3250.idx3250) || usedInPair3250.contains(b3250.stats3250.idx3250)) continue
                val maxPairGap3250 = max(18f, min(a3250.stats3250.arcLengthPx3250, b3250.stats3250.arcLengthPx3250) * 0.32f)
                    .coerceAtMost(max(34f, roiShort3250 * 0.10f))
                val minPairGap3250 = 3f
                val gapOk3250 = gap3250 in minPairGap3250..maxPairGap3250
                if (!gapOk3250) {
                    Log.d(
                        TAG,
                        "PAIR_OBSERVED_AUDIT3250[$eyeWire3250] sector=$sector3250 idA=${a3250.stats3250.idx3250} " +
                            "idB=${b3250.stats3250.idx3250} gapPx=${fmt13250(gap3250)} gapOk=false innerId=-1 outerId=-1 " +
                            "reason=observed_pair_geometry rejectedReason=${if (gap3250 < minPairGap3250) "gap_too_small" else "ambiguous"}"
                    )
                    if (gap3250 < minPairGap3250) {
                        a3250.role3250 = "UNKNOWN"
                        b3250.role3250 = "UNKNOWN"
                        a3250.supportOnly3250 = false
                        b3250.supportOnly3250 = false
                        a3250.reason3250 = "gap_too_small"
                        b3250.reason3250 = "gap_too_small"
                    }
                    continue
                }
                val da3250 = distPoints3250(a3250.stats3250.center3250, seed3250.center3250)
                val db3250 = distPoints3250(b3250.stats3250.center3250, seed3250.center3250)
                val inner3250 = if (da3250 <= db3250) a3250 else b3250
                val outer3250 = if (inner3250 === a3250) b3250 else a3250
                inner3250.role3250 = "INNER_RIM"
                inner3250.pose3250 = true
                inner3250.supportOnly3250 = false
                inner3250.reason3250 = "observed_pair_inner"
                outer3250.role3250 = "OUTER_RIM"
                outer3250.pose3250 = false
                outer3250.supportOnly3250 = true
                outer3250.reason3250 = "observed_pair_outer"
                usedInPair3250 += inner3250.stats3250.idx3250
                usedInPair3250 += outer3250.stats3250.idx3250
                Log.d(
                    TAG,
                    "PAIR_OBSERVED_AUDIT3250[$eyeWire3250] sector=$sector3250 idA=${a3250.stats3250.idx3250} " +
                        "idB=${b3250.stats3250.idx3250} gapPx=${fmt13250(gap3250)} gapOk=true " +
                        "innerId=${inner3250.stats3250.idx3250} outerId=${outer3250.stats3250.idx3250} " +
                        "reason=observed_pair_geometry rejectedReason=none"
                )
            }
        }
        val nasalAlreadyPromoted3250 = mutable3250.any { it.sector3250 == "NASAL" && it.pose3250 }
        if (!nasalAlreadyPromoted3250) {
            val filCorridorPx3250 = max(18f, roiShort3250 * 0.075f)
            mutable3250
                .filter {
                    it.sector3250 == "NASAL" &&
                        it.stats3250.structural3250 &&
                        it.role3250 == "SUPPORT_ONLY" &&
                        !usedInPair3250.contains(it.stats3250.idx3250)
                }
                .filter {
                    it.stats3250.filMedianDistPx3250 <= filCorridorPx3250 * 1.25f ||
                        it.stats3250.filNearFrac163250 >= 0.28f
                }
                .sortedWith(compareByDescending<MutableRole3250> { it.stats3250.arcLengthPx3250 }.thenBy { it.stats3250.filMedianDistPx3250 })
                .firstOrNull()
                ?.let { nasal3250 ->
                    nasal3250.role3250 = "INNER_RIM"
                    nasal3250.pose3250 = true
                    nasal3250.supportOnly3250 = false
                    nasal3250.reason3250 = "observed_single_nasal_inner_fil_corridor"
                    usedInPair3250 += nasal3250.stats3250.idx3250
                    Log.d(
                        TAG,
                        "NASAL_ARC_PROMOTED3250[$eyeWire3250] id=${nasal3250.stats3250.idx3250} " +
                            "arcLen=${fmt13250(nasal3250.stats3250.arcLengthPx3250)} " +
                            "filMedianDist=${fmt13250(nasal3250.stats3250.filMedianDistPx3250)} " +
                            "nearFrac=${fmt33250(nasal3250.stats3250.filNearFrac163250)} reason=single_nasal_inside_fil_corridor"
                    )
                }
        }
        return mutable3250.map { item3250 ->
            val stat3250 = item3250.stats3250
            val arcNorm3250 = (stat3250.arcLengthPx3250 / (roiLong3250 * 0.34f)).coerceIn(0f, 1f)
            val spanNorm3250 = (max(stat3250.spanX3250, stat3250.spanY3250) / (roiLong3250 * 0.30f)).coerceIn(0f, 1f)
            val supportScore3250 = (
                stat3250.continuity3250 * 0.34f +
                    stat3250.gapScore3250 * 0.22f +
                    arcNorm3250 * 0.24f +
                    spanNorm3250 * 0.20f
                ).coerceIn(0f, 1f)
            val roleForLog3250 = when (item3250.role3250) {
                "INNER_RIM" -> "INNER"
                "OUTER_RIM" -> "OUTER"
                "SUPPORT_ONLY" -> "SUPPORT"
                "REJECT" -> "REJECTED"
                else -> item3250.role3250
            }
            Log.d(
                TAG,
                "OBSERVED_INOUT_ROLE3250[$eyeWire3250] id=${stat3250.idx3250} role=$roleForLog3250 " +
                    "sector=${item3250.sector3250} source=observed_geometry usesFil=false reason=${item3250.reason3250}"
            )
            Classified3250(
                idx3250 = stat3250.idx3250,
                poly3250 = stat3250.poly3250,
                role3250 = item3250.role3250,
                sector3250 = item3250.sector3250,
                arcLengthPx3250 = stat3250.arcLengthPx3250,
                spanX3250 = stat3250.spanX3250,
                spanY3250 = stat3250.spanY3250,
                continuity3250 = stat3250.continuity3250,
                gapScore3250 = stat3250.gapScore3250,
                supportScore3250 = supportScore3250,
                pose3250 = item3250.pose3250,
                reason3250 = item3250.reason3250
            )
        }
    }

    private fun observedSectorForStats3250(
        eyeLabel3250: DnpEyeLabel3250,
        stat3250: ObservedArcStats3250,
        seed3250: ObservedArcSeed3250
    ): String {
        val box3250 = seed3250.seedBox3250
        val dx3250 = stat3250.center3250.x - seed3250.center3250.x
        val dy3250 = stat3250.center3250.y - seed3250.center3250.y
        val normDx3250 = abs(dx3250) / box3250.width().coerceAtLeast(1f)
        val normDy3250 = abs(dy3250) / box3250.height().coerceAtLeast(1f)
        if (normDy3250 >= normDx3250) return if (dy3250 >= 0f) "BOTTOM" else "TOP"
        val rightSide3250 = dx3250 >= 0f
        return when (eyeLabel3250) {
            DnpEyeLabel3250.OD -> if (rightSide3250) "NASAL" else "TEMPORAL"
            DnpEyeLabel3250.OI -> if (rightSide3250) "TEMPORAL" else "NASAL"
        }
    }

    private fun classifiedComparator3250(): Comparator<Classified3250> =
        compareByDescending<Classified3250> { it.supportScore3250.coerceIn(0f, 1f) }
            .thenByDescending { it.arcLengthPx3250 }
            .thenByDescending { max(it.spanX3250, it.spanY3250) }
            .thenByDescending { it.continuity3250 }
            .thenBy { it.idx3250 }

    private fun observedQuantile3250(values3250: List<Float>, q3250: Float): Float? {
        val sorted3250 = values3250.filter { it.isFinite() }.sorted()
        if (sorted3250.isEmpty()) return null
        val idx3250 = ((sorted3250.size - 1) * q3250.coerceIn(0f, 1f)).roundToInt().coerceIn(0, sorted3250.lastIndex)
        return sorted3250[idx3250]
    }

    private fun List<Float>.averageOrZero3250(): Float =
        if (isEmpty()) 0f else average().toFloat()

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

    private fun arcLengthPx3250(pts3250: List<PointF>): Float {
        var acc3250 = 0f
        for (i3250 in 1 until pts3250.size) {
            acc3250 += distPoints3250(pts3250[i3250 - 1], pts3250[i3250])
        }
        return acc3250
    }

    private fun continuityRatio3250(pts3250: List<PointF>): Float {
        if (pts3250.size < 3) return 0f
        val len3250 = arcLengthPx3250(pts3250)
        val box3250 = bboxOf3250(pts3250) ?: return 0f
        val diag3250 = hypot(box3250.width(), box3250.height()).coerceAtLeast(1f)
        return (len3250 / diag3250).coerceIn(0f, 5f) / 5f
    }

    private fun gapScore3250(points3250: List<PointF>): Float {
        if (points3250.size < 3) return 0f
        var maxGap3250 = 0f
        var total3250 = 0f
        for (i3250 in 1 until points3250.size) {
            val d3250 = distPoints3250(points3250[i3250 - 1], points3250[i3250])
            total3250 += d3250
            maxGap3250 = max(maxGap3250, d3250)
        }
        if (total3250 <= 1e-3f) return 0f
        return (1f - maxGap3250 / total3250).coerceIn(0f, 1f)
    }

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
                best3250 = min(best3250, distPoints3250(points3250[i3250], filPts3250[j3250]))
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

    private fun distPoints3250(a3250: PointF, b3250: PointF): Float =
        hypot(a3250.x - b3250.x, a3250.y - b3250.y)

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

    private fun fmtNullable13250(v3250: Float?): String =
        v3250?.takeIf { it.isFinite() }?.let { fmt13250(it) } ?: "null"
}
