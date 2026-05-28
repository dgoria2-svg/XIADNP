package com.dg.precaldnp.facepipeline.seed

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.util.Log
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object SeedAxisArcGapDebug3250 {
    private const val TAG = "SeedAxisArcGap3250"
    private const val PROBE_TOL_X_3250 = 5f
    private const val PROBE_TOL_Y_3250 = 14f
    private const val GUIDE_TOL_PX_3250 = 6

    fun dump3250(
        ctx3250: Context,
        side3250: String,
        grayRoiU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        filSeedLocal3250: List<PointF>,
        evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        seedCenter3250: PointF,
        name3250: String,
        semanticGuide3250: SemanticSeedGuide3250? = null
    ): String? {
        val axis3250 = buildFilAxis3250(filSeedLocal3250, seedCenter3250)
        val guideFilter3250 = filterPolysByGuideProximity3250(
            side3250 = side3250,
            evidencePolys3250 = evidencePolys3250,
            filPts3250 = filSeedLocal3250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250,
            semanticGuide3250 = semanticGuide3250
        )
        val railDebug3250 = buildRailOffsetDebug3250(
            side3250 = side3250,
            guideFilter3250 = guideFilter3250,
            filPts3250 = filSeedLocal3250,
            axis3250 = axis3250,
            semanticGuide3250 = semanticGuide3250
        )
        val debugCandidatePolys3250 = guideFilter3250.kept3250.map { it.poly3250 }
        val probes3250 = buildProbes3250(axis3250, debugCandidatePolys3250)
        val probeResults3250 = probes3250.mapIndexed { index3250, probe3250 ->
            measureProbe3250(
                side3250 = side3250,
                probeIndex3250 = index3250,
                probe3250 = probe3250,
                filPts3250 = filSeedLocal3250,
                evidencePolys3250 = debugCandidatePolys3250,
                axisCy3250 = axis3250.center3250.y
            )
        }

        probeResults3250.forEach { p3250 ->
            Log.d(
                TAG,
                "SEED_AXIS_ARC_PROBE3250[$side3250] probeIndex=${p3250.probeIndex3250} " +
                    "xProbe=${fmt13250(p3250.xProbe3250)} probeSource=${p3250.probeSource3250} " +
                    "xTol=${fmt13250(p3250.xTol3250)} yTol=${fmt13250(p3250.yTol3250)} rawNearXCount=${p3250.rawNearXCount3250} " +
                    "filYTopAtX=${fmt13250(p3250.filTop3250?.p3250?.y)} filYBottomAtX=${fmt13250(p3250.filBottom3250?.p3250?.y)} " +
                    "detYTop=${fmt13250(p3250.detTop3250?.p3250?.y)} detYBottom=${fmt13250(p3250.detBottom3250?.p3250?.y)} " +
                    "detYMedian=${fmt13250(p3250.detMedianY3250)} gapTop=${fmt13250(p3250.gapTop3250)} " +
                    "gapBottom=${fmt13250(p3250.gapBottom3250)} gapMedian=${fmt13250(p3250.gapMedian3250)} " +
                    "topFilY=${fmt13250(p3250.filTop3250?.p3250?.y)} topNearFilCount=${p3250.topNearFilCount3250} " +
                    "topRejectedByYDistance=${p3250.topRejectedByYDistance3250} topDetY=${fmt13250(p3250.detTop3250?.p3250?.y)} " +
                    "topGapY=${fmt13250(p3250.gapTop3250)} topSupport=${p3250.supportTop3250} " +
                    "bottomFilY=${fmt13250(p3250.filBottom3250?.p3250?.y)} bottomNearFilCount=${p3250.bottomNearFilCount3250} " +
                    "bottomRejectedByYDistance=${p3250.bottomRejectedByYDistance3250} bottomDetY=${fmt13250(p3250.detBottom3250?.p3250?.y)} " +
                    "bottomGapY=${fmt13250(p3250.gapBottom3250)} bottomSupport=${p3250.supportBottom3250} " +
                    "supportTop=${p3250.supportTop3250} supportBottom=${p3250.supportBottom3250} supportNear=${p3250.supportNear3250} " +
                    "filTangentTopDeg=${fmt13250(p3250.filTangentTopDeg3250)} filTangentBottomDeg=${fmt13250(p3250.filTangentBottomDeg3250)} " +
                    "detTangentTopDeg=${fmt13250(p3250.detTangentTopDeg3250)} detTangentBottomDeg=${fmt13250(p3250.detTangentBottomDeg3250)} " +
                    "tangentDiffTopDeg=${fmt13250(p3250.tangentDiffTopDeg3250)} tangentDiffBottomDeg=${fmt13250(p3250.tangentDiffBottomDeg3250)}"
            )
        }
        val debugRecenter3250 = buildDebugRecenterFromScanHits3250(
            railDebug3250 = railDebug3250,
            filPts3250 = filSeedLocal3250,
            axis3250 = axis3250
        )
        debugRecenter3250.samples3250.forEach { s3250 ->
            Log.d(
                TAG,
                "SEED_DEBUG_RECENTER_PROBE3250[$side3250] probeIndex=${s3250.probeIndex3250} " +
                    "arcSide=${s3250.arcSide3250} filX=${fmt13250(s3250.fil3250.x)} filY=${fmt13250(s3250.fil3250.y)} " +
                    "detX=${fmt13250(s3250.det3250?.x)} detY=${fmt13250(s3250.det3250?.y)} " +
                    "gapX=${fmt13250(s3250.gapX3250)} gapY=${fmt13250(s3250.gapY3250)} " +
                    "acceptedForDebugRecenter=${s3250.acceptedForDebugRecenter3250} rejectReason=${s3250.rejectReason3250}"
            )
        }
        Log.d(
            TAG,
            "SEED_DEBUG_RECENTER3250[$side3250] side=$side3250 " +
                "dxDebug=${fmt13250(debugRecenter3250.dx3250)} dyDebug=${fmt13250(debugRecenter3250.dy3250)} " +
                "accepted=${debugRecenter3250.accepted3250} rejected=${debugRecenter3250.rejected3250} " +
                "noSupport=${debugRecenter3250.noSupport3250} " +
                "medianAbsGapBefore=${fmt13250(debugRecenter3250.medianAbsGapBefore3250)} " +
                "medianAbsGapAfter=${fmt13250(debugRecenter3250.medianAbsGapAfter3250)} " +
                "source=probe_local_arc_gap_debug_only appliedToPipeline=false"
        )

        val valid3250 = probeResults3250.filter { it.supportNear3250 > 0 }
        val gapXs3250 = valid3250.mapNotNull { it.gapXMedian3250.takeFinite3250() }
        val gapYs3250 = valid3250.mapNotNull { it.gapMedian3250.takeFinite3250() }
        val supportTop3250 = probeResults3250.count { it.supportTop3250 > 0 }
        val supportBottom3250 = probeResults3250.count { it.supportBottom3250 > 0 }
        val supportLateral3250 = probeResults3250.count {
            it.supportNear3250 > 0 &&
                (abs(it.xProbe3250 - axis3250.r13250.x) <= PROBE_TOL_X_3250 * 1.5f ||
                    abs(it.xProbe3250 - axis3250.r4013250.x) <= PROBE_TOL_X_3250 * 1.5f)
        }
        Log.d(
            TAG,
            "SEED_AXIS_ARC_GAP3250[$side3250] side=$side3250 " +
                "filR1=${fmtPoint3250(axis3250.r13250)} filR201=${fmtPoint3250(axis3250.r2013250)} " +
                "filR401=${fmtPoint3250(axis3250.r4013250)} filR601=${fmtPoint3250(axis3250.r6013250)} " +
                "filAxisCx=${fmt13250(axis3250.center3250.x)} filAxisCy=${fmt13250(axis3250.center3250.y)} " +
                "filAxisRotDeg=${fmt13250(axis3250.rotDeg3250)} seedCenter=${fmtPoint3250(seedCenter3250)} " +
                "evidencePolys=${evidencePolys3250.size} probeCount=${probeResults3250.size} validProbeCount=${valid3250.size} " +
                "meanGapX=${fmt13250(mean3250(gapXs3250))} medianGapX=${fmt13250(median3250(gapXs3250))} " +
                "meanGapY=${fmt13250(mean3250(gapYs3250))} medianGapY=${fmt13250(median3250(gapYs3250))} " +
                "meanAbsGapY=${fmt13250(mean3250(gapYs3250.map { abs(it) }))} " +
                "supportTop=$supportTop3250 supportBottom=$supportBottom3250 supportLateral=$supportLateral3250 " +
                "source=no_bbox_axis_probe"
        )

        val bmp3250 = render3250(
            grayRoiU83250 = grayRoiU83250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250,
            side3250 = side3250,
            filPts3250 = filSeedLocal3250,
            evidencePolys3250 = evidencePolys3250,
            guideFilter3250 = guideFilter3250,
            railDebug3250 = railDebug3250,
            axis3250 = axis3250,
            probes3250 = probeResults3250,
            meanGapX3250 = mean3250(gapXs3250),
            meanGapY3250 = mean3250(gapYs3250),
            validProbeCount3250 = valid3250.size,
            supportTop3250 = supportTop3250,
            supportBottom3250 = supportBottom3250,
            supportLateral3250 = supportLateral3250,
            debugRecenter3250 = debugRecenter3250
        )
        val uri3250 = EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(ctx3250, bmp3250, name3250)
        Log.d(TAG, "SEED_AXIS_ARC_GAP_DUMP3250[$side3250] uri=$uri3250 name=$name3250")
        return uri3250
    }

    private data class FilAxis3250(
        val r13250: PointF,
        val r2013250: PointF,
        val r4013250: PointF,
        val r6013250: PointF,
        val center3250: PointF,
        val rotDeg3250: Float
    )

    private data class Probe3250(val x3250: Float, val source3250: String)

    private data class FilIntersection3250(val p3250: PointF, val tangentDeg3250: Float)

    private data class EvidenceHit3250(val p3250: PointF, val tangentDeg3250: Float)

    private data class LocalFilSupport3250(
        val fil3250: FilIntersection3250?,
        val det3250: EvidenceHit3250?,
        val nearFilCount3250: Int,
        val rejectedByYDistance3250: Int,
        val rejectedHits3250: List<EvidenceHit3250>,
        val gapY3250: Float
    )

    private data class GuidePolylineDecision3250(
        val id3250: Int,
        val poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        val arcLen3250: Float,
        val nearGuideCount3250: Int,
        val nearGuideRatio3250: Float,
        val medianDistToFil3250: Float,
        val nearRoiBorder3250: Boolean,
        val keep3250: Boolean,
        val reason3250: String
    )

    private data class GuideProximityFilter3250(
        val guideAvailable3250: Boolean,
        val kept3250: List<GuidePolylineDecision3250>,
        val rejected3250: List<GuidePolylineDecision3250>
    )

    private data class RailSample3250(
        val p3250: PointF,
        val filPoint3250: PointF,
        val distToFilPx3250: Float,
        val offsetNormalPx3250: Float,
        val tangentDiffDeg3250: Float
    )

    private data class RailNearestFil3250(
        val p3250: PointF,
        val tangentDeg3250: Float,
        val normalX3250: Float,
        val normalY3250: Float,
        val distPx3250: Float
    )

    private data class ScanlineCrossing3250(
        val polyId3250: Int,
        val p3250: PointF,
        val tangentDeg3250: Float,
        val scanType3250: String,
        val side3250: String,
        val order3250: Int,
        val tangentOk3250: Boolean,
        val role3250: String = "UNSET"
    )

    private data class ScanlineCluster3250(
        val hits3250: List<ScanlineCrossing3250>,
        val coord3250: Float
    )

    private data class ScanlineResult3250(
        val scanIndex3250: Int,
        val scanType3250: String,
        val sector3250: String,
        val scanCoord3250: Float,
        val hits3250: List<ScanlineCrossing3250>,
        val rawHits3250: Int,
        val clusterCount3250: Int,
        val innerClusterSize3250: Int,
        val outerClusterSize3250: Int,
        val innerClusterCoord3250: Float,
        val outerClusterCoord3250: Float,
        val railGapPx3250: Float
    )

    private data class ScanlineOrderDecision3250(
        val decision3250: String,
        val reason3250: String,
        val innerVotes3250: Int,
        val outerVotes3250: Int,
        val ambiguousVotes3250: Int,
        val rejectTangentVotes3250: Int
    )

    private data class RailPolylineDecision3250(
        val guideDecision3250: GuidePolylineDecision3250,
        val samples3250: List<RailSample3250>,
        val medianDistToFilPx3250: Float,
        val medianOffsetNormalPx3250: Float,
        val p25OffsetNormalPx3250: Float,
        val p75OffsetNormalPx3250: Float,
        val medianAbsOffsetNormalPx3250: Float,
        val medianTangentDiffDeg3250: Float,
        val decision3250: String,
        val reason3250: String
    )

    private data class RailOffsetDebug3250(
        val polys3250: List<RailPolylineDecision3250>,
        val scanlines3250: List<ScanlineResult3250>,
        val scanHits3250: List<ScanlineCrossing3250>,
        val innerLikely3250: Int,
        val outerParallel3250: Int,
        val ambiguous3250: Int,
        val rejectTangent3250: Int,
        val rejectFarFil3250: Int,
        val noHit3250: Int,
        val medianInnerOffsetPx3250: Float,
        val medianOuterOffsetPx3250: Float,
        val medianAbsInnerDistPx3250: Float,
        val medianAbsOuterDistPx3250: Float
    )

    private data class DebugRecenterSample3250(
        val probeIndex3250: Int,
        val arcSide3250: String,
        val fil3250: PointF,
        val det3250: PointF?,
        val gapX3250: Float,
        val gapY3250: Float,
        val tangentDiffDeg3250: Float,
        val acceptedForDebugRecenter3250: Boolean,
        val rejectReason3250: String
    )

    private data class DebugRecenter3250(
        val dx3250: Float,
        val dy3250: Float,
        val accepted3250: Int,
        val rejected3250: Int,
        val noSupport3250: Int,
        val medianAbsGapBefore3250: Float,
        val medianAbsGapAfter3250: Float,
        val samples3250: List<DebugRecenterSample3250>
    )

    private data class ProbeResult3250(
        val probeIndex3250: Int,
        val xProbe3250: Float,
        val probeSource3250: String,
        val xTol3250: Float,
        val yTol3250: Float,
        val rawNearXCount3250: Int,
        val filTop3250: FilIntersection3250?,
        val filBottom3250: FilIntersection3250?,
        val detTop3250: EvidenceHit3250?,
        val detBottom3250: EvidenceHit3250?,
        val rejectedTopByY3250: List<EvidenceHit3250>,
        val rejectedBottomByY3250: List<EvidenceHit3250>,
        val detMedianY3250: Float,
        val gapXMedian3250: Float,
        val gapTop3250: Float,
        val gapBottom3250: Float,
        val gapMedian3250: Float,
        val topNearFilCount3250: Int,
        val bottomNearFilCount3250: Int,
        val topRejectedByYDistance3250: Int,
        val bottomRejectedByYDistance3250: Int,
        val supportTop3250: Int,
        val supportBottom3250: Int,
        val supportNear3250: Int,
        val filTangentTopDeg3250: Float,
        val filTangentBottomDeg3250: Float,
        val detTangentTopDeg3250: Float,
        val detTangentBottomDeg3250: Float,
        val tangentDiffTopDeg3250: Float,
        val tangentDiffBottomDeg3250: Float
    )

    private fun buildFilAxis3250(filPts3250: List<PointF>, seedCenter3250: PointF): FilAxis3250 {
        fun atAngle3250(targetDeg3250: Float, fallbackIndex3250: Int): PointF {
            if (filPts3250.isEmpty()) return seedCenter3250
            return filPts3250.minByOrNull { p3250 ->
                val deg3250 = positiveDeg3250(Math.toDegrees(atan2((p3250.y - seedCenter3250.y).toDouble(), (p3250.x - seedCenter3250.x).toDouble())).toFloat())
                angleDiff3603250(deg3250, targetDeg3250)
            } ?: filPts3250[fallbackIndex3250.coerceIn(0, filPts3250.lastIndex)]
        }
        val r13250 = atAngle3250(0f, 0)
        val r2013250 = atAngle3250(90f, 200)
        val r4013250 = atAngle3250(180f, 400)
        val r6013250 = atAngle3250(270f, 600)
        val center3250 = PointF((r13250.x + r4013250.x) * 0.5f, (r2013250.y + r6013250.y) * 0.5f)
        val rot3250 = Math.toDegrees(atan2((r13250.y - r4013250.y).toDouble(), (r13250.x - r4013250.x).toDouble())).toFloat()
        return FilAxis3250(r13250, r2013250, r4013250, r6013250, center3250, rot3250)
    }

    private fun buildProbes3250(axis3250: FilAxis3250, evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>): List<Probe3250> {
        val xs3250 = evidencePolys3250.flatMap { it.pointsLocal }.map { it.x }.filter { it.isFinite() }.sorted()
        val probes3250 = ArrayList<Probe3250>()
        probes3250 += Probe3250(axis3250.r13250.x, "fil_A0_R1")
        probes3250 += Probe3250(axis3250.center3250.x, "fil_axis_center")
        probes3250 += Probe3250(axis3250.r4013250.x, "fil_A180_R401")
        if (xs3250.isNotEmpty()) {
            probes3250 += Probe3250(percentile3250(xs3250, 0.50f), "evidence_median_x")
            probes3250 += Probe3250(percentile3250(xs3250, 0.25f), "evidence_p25_x")
            probes3250 += Probe3250(percentile3250(xs3250, 0.75f), "evidence_p75_x")
            probes3250 += Probe3250(maxSupportX3250(xs3250), "evidence_max_support_x")
        }
        return probes3250
            .filter { it.x3250.isFinite() }
            .distinctBy { (it.x3250 * 2f).roundToInt() }
            .sortedBy { it.x3250 }
    }

    private fun measureProbe3250(
        side3250: String,
        probeIndex3250: Int,
        probe3250: Probe3250,
        filPts3250: List<PointF>,
        evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        axisCy3250: Float
    ): ProbeResult3250 {
        val filHits3250 = intersectFilAtX3250(filPts3250, probe3250.x3250)
        val filTop3250 = filHits3250.filter { it.p3250.y <= axisCy3250 }.minByOrNull { abs(it.p3250.y - axisCy3250) }
            ?: filHits3250.minByOrNull { it.p3250.y }
        val filBottom3250 = filHits3250.filter { it.p3250.y >= axisCy3250 }.minByOrNull { abs(it.p3250.y - axisCy3250) }
            ?: filHits3250.maxByOrNull { it.p3250.y }
        val rawNearXHits3250 = collectEvidenceHitsNearX3250(evidencePolys3250, probe3250.x3250)
        val topSupport3250 = measureLocalSupport3250(filTop3250, rawNearXHits3250)
        val bottomSupport3250 = measureLocalSupport3250(filBottom3250, rawNearXHits3250)
        val detTop3250 = topSupport3250.det3250
        val detBottom3250 = bottomSupport3250.det3250
        val acceptedHits3250 = listOfNotNull(detTop3250, detBottom3250)
        val detMedianY3250 = median3250(acceptedHits3250.map { it.p3250.y })
        val detMedianX3250 = median3250(acceptedHits3250.map { it.p3250.x })
        val gapTop3250 = topSupport3250.gapY3250
        val gapBottom3250 = bottomSupport3250.gapY3250
        val gapMedian3250 = median3250(listOf(gapTop3250, gapBottom3250))
        val filTopTan3250 = filTop3250?.tangentDeg3250 ?: Float.NaN
        val filBottomTan3250 = filBottom3250?.tangentDeg3250 ?: Float.NaN
        val detTopTan3250 = detTop3250?.tangentDeg3250 ?: Float.NaN
        val detBottomTan3250 = detBottom3250?.tangentDeg3250 ?: Float.NaN
        return ProbeResult3250(
            probeIndex3250 = probeIndex3250,
            xProbe3250 = probe3250.x3250,
            probeSource3250 = probe3250.source3250,
            xTol3250 = PROBE_TOL_X_3250,
            yTol3250 = PROBE_TOL_Y_3250,
            rawNearXCount3250 = rawNearXHits3250.size,
            filTop3250 = filTop3250,
            filBottom3250 = filBottom3250,
            detTop3250 = detTop3250,
            detBottom3250 = detBottom3250,
            rejectedTopByY3250 = topSupport3250.rejectedHits3250,
            rejectedBottomByY3250 = bottomSupport3250.rejectedHits3250,
            detMedianY3250 = detMedianY3250,
            gapXMedian3250 = if (detMedianX3250.isFinite()) detMedianX3250 - probe3250.x3250 else Float.NaN,
            gapTop3250 = gapTop3250,
            gapBottom3250 = gapBottom3250,
            gapMedian3250 = gapMedian3250,
            topNearFilCount3250 = topSupport3250.nearFilCount3250,
            bottomNearFilCount3250 = bottomSupport3250.nearFilCount3250,
            topRejectedByYDistance3250 = topSupport3250.rejectedByYDistance3250,
            bottomRejectedByYDistance3250 = bottomSupport3250.rejectedByYDistance3250,
            supportTop3250 = topSupport3250.nearFilCount3250,
            supportBottom3250 = bottomSupport3250.nearFilCount3250,
            supportNear3250 = acceptedHits3250.distinctBy { "${it.p3250.x.roundToInt()}:${it.p3250.y.roundToInt()}" }.size,
            filTangentTopDeg3250 = filTopTan3250,
            filTangentBottomDeg3250 = filBottomTan3250,
            detTangentTopDeg3250 = detTopTan3250,
            detTangentBottomDeg3250 = detBottomTan3250,
            tangentDiffTopDeg3250 = angleDiff1803250(filTopTan3250, detTopTan3250),
            tangentDiffBottomDeg3250 = angleDiff1803250(filBottomTan3250, detBottomTan3250)
        )
    }

    private fun filterPolysByGuideProximity3250(
        side3250: String,
        evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filPts3250: List<PointF>,
        roiW3250: Int,
        roiH3250: Int,
        semanticGuide3250: SemanticSeedGuide3250?
    ): GuideProximityFilter3250 {
        val guideAvailable3250 = semanticGuide3250?.ok3250 == true &&
            semanticGuide3250.w3250 == roiW3250 &&
            semanticGuide3250.h3250 == roiH3250 &&
            (
                semanticGuide3250.eyeglassProtectU83250.any { (it.toInt() and 0xFF) > 0 } ||
                    semanticGuide3250.eyeglassBoundaryU83250.any { (it.toInt() and 0xFF) > 0 } ||
                    semanticGuide3250.eyeglassBandU83250.any { (it.toInt() and 0xFF) > 0 }
                )
        val activeGuide3250 = if (guideAvailable3250) semanticGuide3250 else null
        val decisions3250 = evidencePolys3250.mapIndexed { id3250, poly3250 ->
            val pts3250 = poly3250.pointsLocal
            val arcLen3250 = polyArcLen3250(pts3250)
            val nearGuideCount3250 = if (activeGuide3250 != null) {
                pts3250.count { nearGuide3250(it, activeGuide3250, GUIDE_TOL_PX_3250) }
            } else {
                pts3250.count { distToPolyline3250(it, filPts3250, close3250 = true) <= 12f }
            }
            val nearGuideRatio3250 = if (pts3250.isNotEmpty()) nearGuideCount3250.toFloat() / pts3250.size.toFloat() else 0f
            val medianDistToFil3250 = median3250(pts3250.map { distToPolyline3250(it, filPts3250, close3250 = true) })
            val nearRoiBorder3250 = pts3250.any {
                it.x <= 3f || it.y <= 3f || it.x >= roiW3250 - 4f || it.y >= roiH3250 - 4f
            }
            val shortArc3250 = arcLen3250 < 90f
            val keep3250 = if (guideAvailable3250) {
                (nearGuideCount3250 >= 6 && nearGuideRatio3250 >= 0.12f) ||
                    (shortArc3250 && nearGuideCount3250 >= 3 && medianDistToFil3250 <= 12f)
            } else {
                nearGuideCount3250 >= 3 && medianDistToFil3250 <= 12f
            }
            val reason3250 = when {
                keep3250 && guideAvailable3250 -> "near_semantic_guide"
                keep3250 -> "fallback_near_fil_no_guide"
                !guideAvailable3250 -> "fallback_far_from_fil_no_guide"
                nearGuideCount3250 < 6 && !(shortArc3250 && nearGuideCount3250 >= 3) -> "too_few_near_guide_points"
                nearGuideRatio3250 < 0.12f && !shortArc3250 -> "near_guide_ratio_low"
                medianDistToFil3250 > 12f && shortArc3250 -> "short_arc_far_from_fil"
                else -> "far_from_glasses_guide"
            }
            val decision3250 = GuidePolylineDecision3250(
                id3250 = id3250,
                poly3250 = poly3250,
                arcLen3250 = arcLen3250,
                nearGuideCount3250 = nearGuideCount3250,
                nearGuideRatio3250 = nearGuideRatio3250,
                medianDistToFil3250 = medianDistToFil3250,
                nearRoiBorder3250 = nearRoiBorder3250,
                keep3250 = keep3250,
                reason3250 = reason3250
            )
            Log.d(
                TAG,
                "SEED_GUIDE_PROX_POLY3250[$side3250] id=$id3250 arcLen=${fmt13250(arcLen3250)} " +
                    "nearGuideCount=$nearGuideCount3250 nearGuideRatio=${fmt13250(nearGuideRatio3250)} " +
                    "medianDistToFil=${fmt13250(medianDistToFil3250)} nearRoiBorder=$nearRoiBorder3250 " +
                    "decision=${if (keep3250) "KEEP_NEAR_GUIDE" else "REJECT_FAR_FROM_GUIDE"} reason=$reason3250"
            )
            decision3250
        }
        val kept3250 = decisions3250.filter { it.keep3250 }
        val rejected3250 = decisions3250.filter { !it.keep3250 }
        Log.d(
            TAG,
            "SEED_GUIDE_PROX_FILTER3250[$side3250] inputPolys=${evidencePolys3250.size} " +
                "keptNearGuide=${kept3250.size} rejectedFarGuide=${rejected3250.size} " +
                "guideAvailable=$guideAvailable3250 guideTolPx=$GUIDE_TOL_PX_3250 " +
                "source=debug_only_before_recenter"
        )
        return GuideProximityFilter3250(
            guideAvailable3250 = guideAvailable3250,
            kept3250 = kept3250,
            rejected3250 = rejected3250
        )
    }

    private fun buildRailOffsetDebug3250(
        side3250: String,
        guideFilter3250: GuideProximityFilter3250,
        filPts3250: List<PointF>,
        axis3250: FilAxis3250,
        semanticGuide3250: SemanticSeedGuide3250?
    ): RailOffsetDebug3250 {
        val activeGuide3250 = if (guideFilter3250.guideAvailable3250 && semanticGuide3250?.ok3250 == true) semanticGuide3250 else null
        val scanlines3250 = buildScanlineResults3250(
            side3250 = side3250,
            decisions3250 = guideFilter3250.kept3250,
            axis3250 = axis3250,
            semanticGuide3250 = activeGuide3250
        )
        scanlines3250.forEach { scan3250 ->
            val inner3250 = scan3250.hits3250.firstOrNull { it.role3250 == "INNER_HIT" }
            val outer3250 = scan3250.hits3250.firstOrNull { it.role3250 == "OUTER_HIT" }
            val extra3250 = scan3250.hits3250.count { it.role3250 == "EXTRA_HIT" || it.role3250 == "AMBIGUOUS_HIT" }
            Log.d(
                TAG,
                "SEED_SCANLINE_HIT3250[$side3250] scanIndex=${scan3250.scanIndex3250} " +
                    "scanType=${scan3250.scanType3250} sector=${scan3250.sector3250} " +
                    "scanCoord=${fmt13250(scan3250.scanCoord3250)} hitCount=${scan3250.hits3250.size} " +
                    "rawHits=${scan3250.rawHits3250} clusterCount=${scan3250.clusterCount3250} " +
                    "innerClusterSize=${scan3250.innerClusterSize3250} outerClusterSize=${scan3250.outerClusterSize3250} " +
                    "innerClusterCoord=${fmt13250(scan3250.innerClusterCoord3250)} outerClusterCoord=${fmt13250(scan3250.outerClusterCoord3250)} " +
                    "railGapPx=${fmt13250(scan3250.railGapPx3250)} " +
                    "innerHit=${fmtScanHit3250(inner3250)} outerHit=${fmtScanHit3250(outer3250)} " +
                    "extraHits=$extra3250 direction=from_inside_to_outside " +
                    "decision=${if (inner3250 != null) "HAS_INNER_HIT" else "NO_INNER_HIT"} decisionByCluster=true"
            )
        }
        val scanHits3250 = scanlines3250.flatMap { it.hits3250 }
        val polys3250 = guideFilter3250.kept3250.map { decision3250 ->
            val samples3250 = railSamplesForPoly3250(
                poly3250 = decision3250.poly3250,
                filPts3250 = filPts3250,
                semanticGuide3250 = activeGuide3250
            )
            val offsets3250 = samples3250.map { it.offsetNormalPx3250 }
            val absOffsets3250 = offsets3250.map { abs(it) }
            val dists3250 = samples3250.map { it.distToFilPx3250 }
            val tangents3250 = samples3250.map { it.tangentDiffDeg3250 }
            val medianDist3250 = median3250(dists3250)
            val medianOffset3250 = median3250(offsets3250)
            val p253250 = percentile3250(offsets3250.filter { it.isFinite() }.sorted(), 0.25f)
            val p753250 = percentile3250(offsets3250.filter { it.isFinite() }.sorted(), 0.75f)
            val medianAbsOffset3250 = median3250(absOffsets3250)
            val medianTangent3250 = median3250(tangents3250)
            val polyHits3250 = scanHits3250.filter { it.polyId3250 == decision3250.id3250 }
            val innerVotes3250 = polyHits3250.count { it.role3250 == "INNER_HIT" }
            val outerVotes3250 = polyHits3250.count { it.role3250 == "OUTER_HIT" }
            val ambiguousVotes3250 = polyHits3250.count { it.role3250 == "EXTRA_HIT" || it.role3250 == "AMBIGUOUS_HIT" }
            val rejectTangentVotes3250 = polyHits3250.count { it.role3250 == "REJECT_TANGENT" || it.role3250 == "REJECT_FAR_GUIDE" }
            val decisionText3250 = when {
                samples3250.isEmpty() -> "REJECT_FAR_FIL"
                innerVotes3250 > 0 -> "HAS_LOCAL_INNER_HIT"
                outerVotes3250 > 0 -> "HAS_LOCAL_OUTER_HIT"
                rejectTangentVotes3250 > 0 -> "REJECT_TANGENT"
                else -> "AMBIGUOUS"
            }
            val reason3250 = "poly_level_summary_only_local_hits_decide"
            Log.d(
                TAG,
                "SEED_RAIL_OFFSET_POLY3250[$side3250] id=${decision3250.id3250} " +
                    "arcLen=${fmt13250(decision3250.arcLen3250)} samples=${samples3250.size} " +
                    "medianDistToFilPx=${fmt13250(medianDist3250)} medianOffsetNormalPx=${fmt13250(medianOffset3250)} " +
                    "p25OffsetNormalPx=${fmt13250(p253250)} p75OffsetNormalPx=${fmt13250(p753250)} " +
                    "medianAbsOffsetNormalPx=${fmt13250(medianAbsOffset3250)} " +
                    "medianTangentDiffDeg=${fmt13250(medianTangent3250)} nearGuideRatio=${fmt13250(decision3250.nearGuideRatio3250)} " +
                    "scanInnerVotes=$innerVotes3250 scanOuterVotes=$outerVotes3250 " +
                    "scanAmbiguousVotes=$ambiguousVotes3250 scanRejectTangentVotes=$rejectTangentVotes3250 " +
                    "decision=$decisionText3250 reason=$reason3250"
            )
            RailPolylineDecision3250(
                guideDecision3250 = decision3250,
                samples3250 = samples3250,
                medianDistToFilPx3250 = medianDist3250,
                medianOffsetNormalPx3250 = medianOffset3250,
                p25OffsetNormalPx3250 = p253250,
                p75OffsetNormalPx3250 = p753250,
                medianAbsOffsetNormalPx3250 = medianAbsOffset3250,
                medianTangentDiffDeg3250 = medianTangent3250,
                decision3250 = decisionText3250,
                reason3250 = reason3250
            )
        }
        val innerHitIds3250 = scanHits3250.filter { it.role3250 == "INNER_HIT" }.map { it.polyId3250 }.toSet()
        val outerHitIds3250 = scanHits3250.filter { it.role3250 == "OUTER_HIT" }.map { it.polyId3250 }.toSet()
        val inner3250 = polys3250.filter { it.guideDecision3250.id3250 in innerHitIds3250 }
        val outer3250 = polys3250.filter { it.guideDecision3250.id3250 in outerHitIds3250 }
        val debug3250 = RailOffsetDebug3250(
            polys3250 = polys3250,
            scanlines3250 = scanlines3250,
            scanHits3250 = scanHits3250,
            innerLikely3250 = scanHits3250.count { it.role3250 == "INNER_HIT" },
            outerParallel3250 = scanHits3250.count { it.role3250 == "OUTER_HIT" },
            ambiguous3250 = scanHits3250.count { it.role3250 == "EXTRA_HIT" || it.role3250 == "AMBIGUOUS_HIT" },
            rejectTangent3250 = scanHits3250.count { it.role3250 == "REJECT_TANGENT" },
            rejectFarFil3250 = scanHits3250.count { it.role3250 == "REJECT_FAR_GUIDE" },
            noHit3250 = scanlines3250.count { it.hits3250.none { hit3250 -> hit3250.role3250 == "INNER_HIT" } },
            medianInnerOffsetPx3250 = median3250(inner3250.map { it.medianOffsetNormalPx3250 }),
            medianOuterOffsetPx3250 = median3250(outer3250.map { it.medianOffsetNormalPx3250 }),
            medianAbsInnerDistPx3250 = median3250(inner3250.map { it.medianDistToFilPx3250 }),
            medianAbsOuterDistPx3250 = median3250(outer3250.map { it.medianDistToFilPx3250 })
        )
        Log.d(
            TAG,
            "SEED_RAIL_OFFSET_DEBUG3250[$side3250] inputAfterGuide=${guideFilter3250.kept3250.size} " +
                "innerLikely=${debug3250.innerLikely3250} outerParallel=${debug3250.outerParallel3250} " +
                "ambiguous=${debug3250.ambiguous3250} rejectTangent=${debug3250.rejectTangent3250} " +
                "rejectFarFil=${debug3250.rejectFarFil3250} " +
                "medianInnerOffsetPx=${fmt13250(debug3250.medianInnerOffsetPx3250)} " +
                "medianOuterOffsetPx=${fmt13250(debug3250.medianOuterOffsetPx3250)} " +
                "medianAbsInnerDistPx=${fmt13250(debug3250.medianAbsInnerDistPx3250)} " +
                "medianAbsOuterDistPx=${fmt13250(debug3250.medianAbsOuterDistPx3250)} " +
                "source=debug_only_scanline_order appliedToPipeline=false"
        )
        Log.d(
            TAG,
            "SEED_SCANLINE_SUMMARY3250[$side3250] scanlines=${scanlines3250.size} " +
                "innerHits=${debug3250.innerLikely3250} outerHits=${debug3250.outerParallel3250} " +
                "ambiguousHits=${debug3250.ambiguous3250} noHit=${debug3250.noHit3250} appliedToPipeline=false"
        )
        return debug3250
    }

    private fun buildScanlineResults3250(
        side3250: String,
        decisions3250: List<GuidePolylineDecision3250>,
        axis3250: FilAxis3250,
        semanticGuide3250: SemanticSeedGuide3250?
    ): List<ScanlineResult3250> {
        val out3250 = ArrayList<ScanlineResult3250>()
        val minX3250 = min(axis3250.r13250.x, axis3250.r4013250.x)
        val maxX3250 = max(axis3250.r13250.x, axis3250.r4013250.x)
        val minY3250 = min(axis3250.r2013250.y, axis3250.r6013250.y)
        val maxY3250 = max(axis3250.r2013250.y, axis3250.r6013250.y)
        var scanIndex3250 = 0

        scanValues3250(minY3250, maxY3250, 9).forEach { yScan3250 ->
            val row3250 = decisions3250.flatMap { d3250 ->
                intersectPolyAtY3250(d3250.id3250, d3250.poly3250.pointsLocal, yScan3250)
            }
            val left3250 = row3250.filter { it.p3250.x < axis3250.center3250.x }
                .sortedBy { abs(it.p3250.x - axis3250.center3250.x) }
            val right3250 = row3250.filter { it.p3250.x >= axis3250.center3250.x }
                .sortedBy { abs(it.p3250.x - axis3250.center3250.x) }
            out3250 += buildScanlineResult3250(
                scanIndex3250 = scanIndex3250++,
                scanType3250 = "HORIZONTAL_Y",
                sector3250 = lateralSector3250(side3250, left3250 = true),
                scanCoord3250 = yScan3250,
                sortedFromInside3250 = left3250,
                expectVerticalTangent3250 = true,
                semanticGuide3250 = semanticGuide3250,
                sameRailClusterGapPx3250 = sameRailClusterGapPx3250(axis3250),
                minOuterGapPx3250 = minOuterGapPx3250(axis3250)
            )
            out3250 += buildScanlineResult3250(
                scanIndex3250 = scanIndex3250++,
                scanType3250 = "HORIZONTAL_Y",
                sector3250 = lateralSector3250(side3250, left3250 = false),
                scanCoord3250 = yScan3250,
                sortedFromInside3250 = right3250,
                expectVerticalTangent3250 = true,
                semanticGuide3250 = semanticGuide3250,
                sameRailClusterGapPx3250 = sameRailClusterGapPx3250(axis3250),
                minOuterGapPx3250 = minOuterGapPx3250(axis3250)
            )
        }

        scanValues3250(minX3250, maxX3250, 9).forEach { xScan3250 ->
            val col3250 = decisions3250.flatMap { d3250 ->
                intersectPolyAtXScan3250(d3250.id3250, d3250.poly3250.pointsLocal, xScan3250)
            }
            val top3250 = col3250.filter { it.p3250.y < axis3250.center3250.y }
                .sortedBy { abs(it.p3250.y - axis3250.center3250.y) }
            val bottom3250 = col3250.filter { it.p3250.y >= axis3250.center3250.y }
                .sortedBy { abs(it.p3250.y - axis3250.center3250.y) }
            out3250 += buildScanlineResult3250(
                scanIndex3250 = scanIndex3250++,
                scanType3250 = "VERTICAL_X",
                sector3250 = "top",
                scanCoord3250 = xScan3250,
                sortedFromInside3250 = top3250,
                expectVerticalTangent3250 = false,
                semanticGuide3250 = semanticGuide3250,
                sameRailClusterGapPx3250 = sameRailClusterGapPx3250(axis3250),
                minOuterGapPx3250 = minOuterGapPx3250(axis3250)
            )
            out3250 += buildScanlineResult3250(
                scanIndex3250 = scanIndex3250++,
                scanType3250 = "VERTICAL_X",
                sector3250 = "bottom",
                scanCoord3250 = xScan3250,
                sortedFromInside3250 = bottom3250,
                expectVerticalTangent3250 = false,
                semanticGuide3250 = semanticGuide3250,
                sameRailClusterGapPx3250 = sameRailClusterGapPx3250(axis3250),
                minOuterGapPx3250 = minOuterGapPx3250(axis3250)
            )
        }
        return out3250
    }

    private fun buildScanlineResult3250(
        scanIndex3250: Int,
        scanType3250: String,
        sector3250: String,
        scanCoord3250: Float,
        sortedFromInside3250: List<ScanlineCrossing3250>,
        expectVerticalTangent3250: Boolean,
        semanticGuide3250: SemanticSeedGuide3250?,
        sameRailClusterGapPx3250: Float,
        minOuterGapPx3250: Float
    ): ScanlineResult3250 {
        val hits3250 = assignLocalHitRoles3250(
            sortedFromInside3250 = sortedFromInside3250,
            scanType3250 = scanType3250,
            sector3250 = sector3250,
            expectVerticalTangent3250 = expectVerticalTangent3250,
            semanticGuide3250 = semanticGuide3250,
            sameRailClusterGapPx3250 = sameRailClusterGapPx3250,
            minOuterGapPx3250 = minOuterGapPx3250
        )
        val validClusters3250 = clusterScanlineHits3250(
            hits3250.filter { it.role3250 != "REJECT_FAR_GUIDE" && it.role3250 != "REJECT_TANGENT" },
            scanType3250,
            sameRailClusterGapPx3250
        )
        val innerCluster3250 = validClusters3250.firstOrNull { cluster3250 -> cluster3250.hits3250.any { it.role3250 == "INNER_HIT" } }
        val outerCluster3250 = validClusters3250.firstOrNull { cluster3250 -> cluster3250.hits3250.any { it.role3250 == "OUTER_HIT" } }
        val railGap3250 = if (innerCluster3250 != null && outerCluster3250 != null) abs(outerCluster3250.coord3250 - innerCluster3250.coord3250) else Float.NaN
        return ScanlineResult3250(
            scanIndex3250 = scanIndex3250,
            scanType3250 = scanType3250,
            sector3250 = sector3250,
            scanCoord3250 = scanCoord3250,
            hits3250 = hits3250,
            rawHits3250 = sortedFromInside3250.size,
            clusterCount3250 = validClusters3250.size,
            innerClusterSize3250 = innerCluster3250?.hits3250?.size ?: 0,
            outerClusterSize3250 = outerCluster3250?.hits3250?.size ?: 0,
            innerClusterCoord3250 = innerCluster3250?.coord3250 ?: Float.NaN,
            outerClusterCoord3250 = outerCluster3250?.coord3250 ?: Float.NaN,
            railGapPx3250 = railGap3250
        )
    }

    private fun assignLocalHitRoles3250(
        sortedFromInside3250: List<ScanlineCrossing3250>,
        scanType3250: String,
        sector3250: String,
        expectVerticalTangent3250: Boolean,
        semanticGuide3250: SemanticSeedGuide3250?,
        sameRailClusterGapPx3250: Float,
        minOuterGapPx3250: Float
    ): List<ScanlineCrossing3250> {
        val preclassified3250 = sortedFromInside3250.map { hit3250 ->
            val nearGuide3250 = semanticGuide3250 == null || nearGuide3250(hit3250.p3250, semanticGuide3250, GUIDE_TOL_PX_3250)
            val tangentOk3250 = if (expectVerticalTangent3250) {
                angleDiff1803250(hit3250.tangentDeg3250, 90f) <= 55f
            } else {
                min(angleDiff1803250(hit3250.tangentDeg3250, 0f), angleDiff1803250(hit3250.tangentDeg3250, 180f)) <= 55f
            }
            val role3250 = when {
                !nearGuide3250 -> "REJECT_FAR_GUIDE"
                !tangentOk3250 -> "REJECT_TANGENT"
                else -> "AMBIGUOUS_HIT"
            }
            hit3250.copy(
                scanType3250 = scanType3250,
                side3250 = sector3250,
                order3250 = 0,
                tangentOk3250 = tangentOk3250,
                role3250 = role3250
            )
        }
        val candidates3250 = preclassified3250.filter { it.role3250 == "AMBIGUOUS_HIT" }
        val clusters3250 = clusterScanlineHits3250(candidates3250, scanType3250, sameRailClusterGapPx3250)
        val roleByCoord3250 = HashMap<String, Pair<Int, String>>()
        var validRailOrder3250 = 0
        var innerCoord3250 = Float.NaN
        clusters3250.forEachIndexed { clusterIndex3250, cluster3250 ->
            val role3250 = when {
                cluster3250.hits3250.size < 1 -> "AMBIGUOUS_HIT"
                validRailOrder3250 == 0 -> {
                    validRailOrder3250 = 1
                    innerCoord3250 = cluster3250.coord3250
                    "INNER_HIT"
                }
                validRailOrder3250 == 1 && abs(cluster3250.coord3250 - innerCoord3250) >= minOuterGapPx3250 -> {
                    validRailOrder3250 = 2
                    "OUTER_HIT"
                }
                validRailOrder3250 == 1 -> "INNER_HIT"
                else -> "EXTRA_HIT"
            }
            cluster3250.hits3250.forEach { hit3250 ->
                roleByCoord3250[scanHitKey3250(hit3250)] = (clusterIndex3250 + 1) to role3250
            }
        }
        return preclassified3250.map { hit3250 ->
            val assigned3250 = roleByCoord3250[scanHitKey3250(hit3250)]
            if (assigned3250 != null) {
                hit3250.copy(order3250 = assigned3250.first, role3250 = assigned3250.second)
            } else {
                hit3250
            }
        }
    }

    private fun clusterScanlineHits3250(
        hitsFromInside3250: List<ScanlineCrossing3250>,
        scanType3250: String,
        sameRailClusterGapPx3250: Float
    ): List<ScanlineCluster3250> {
        if (hitsFromInside3250.isEmpty()) return emptyList()
        val clusters3250 = ArrayList<MutableList<ScanlineCrossing3250>>()
        hitsFromInside3250.forEach { hit3250 ->
            val coord3250 = scanOutCoord3250(hit3250, scanType3250)
            val last3250 = clusters3250.lastOrNull()
            if (last3250 == null || abs(coord3250 - scanOutCoord3250(last3250.last(), scanType3250)) > sameRailClusterGapPx3250) {
                clusters3250 += mutableListOf(hit3250)
            } else {
                last3250 += hit3250
            }
        }
        return clusters3250.map { hits3250 ->
            ScanlineCluster3250(
                hits3250 = hits3250,
                coord3250 = median3250(hits3250.map { scanOutCoord3250(it, scanType3250) })
            )
        }
    }

    private fun scanOutCoord3250(hit3250: ScanlineCrossing3250, scanType3250: String): Float =
        if (scanType3250 == "HORIZONTAL_Y") hit3250.p3250.x else hit3250.p3250.y

    private fun scanHitKey3250(hit3250: ScanlineCrossing3250): String =
        "${hit3250.polyId3250}:${(hit3250.p3250.x * 4f).roundToInt()}:${(hit3250.p3250.y * 4f).roundToInt()}"

    private fun filHboxPx3250(axis3250: FilAxis3250): Float =
        hypot(axis3250.r13250.x - axis3250.r4013250.x, axis3250.r13250.y - axis3250.r4013250.y)

    private fun sameRailClusterGapPx3250(axis3250: FilAxis3250): Float =
        max(5f, 0.015f * filHboxPx3250(axis3250))

    private fun minOuterGapPx3250(axis3250: FilAxis3250): Float =
        max(10f, 0.035f * filHboxPx3250(axis3250))

    private fun lateralSector3250(side3250: String, left3250: Boolean): String =
        when (side3250.uppercase(Locale.US)) {
            "OD" -> if (left3250) "temporal" else "nasal"
            "OI" -> if (left3250) "nasal" else "temporal"
            else -> if (left3250) "left_lateral" else "right_lateral"
        }

    private fun classifyRailsByScanlineOrder3250(
        decisions3250: List<GuidePolylineDecision3250>,
        axis3250: FilAxis3250
    ): Map<Int, ScanlineOrderDecision3250> {
        val crossings3250 = ArrayList<ScanlineCrossing3250>()
        val minX3250 = min(axis3250.r13250.x, axis3250.r4013250.x)
        val maxX3250 = max(axis3250.r13250.x, axis3250.r4013250.x)
        val minY3250 = min(axis3250.r2013250.y, axis3250.r6013250.y)
        val maxY3250 = max(axis3250.r2013250.y, axis3250.r6013250.y)
        val yScans3250 = scanValues3250(minY3250, maxY3250, 7)
        val xScans3250 = scanValues3250(minX3250, maxX3250, 7)

        yScans3250.forEach { yScan3250 ->
            val row3250 = decisions3250.flatMap { d3250 ->
                intersectPolyAtY3250(d3250.id3250, d3250.poly3250.pointsLocal, yScan3250)
            }
            val left3250 = row3250.filter { it.p3250.x < axis3250.center3250.x }
                .sortedBy { abs(it.p3250.x - axis3250.center3250.x) }
            val right3250 = row3250.filter { it.p3250.x >= axis3250.center3250.x }
                .sortedBy { abs(it.p3250.x - axis3250.center3250.x) }
            crossings3250 += assignScanOrder3250(left3250, "horizontal", "left_lateral", expectVerticalTangent3250 = true)
            crossings3250 += assignScanOrder3250(right3250, "horizontal", "right_lateral", expectVerticalTangent3250 = true)
        }

        xScans3250.forEach { xScan3250 ->
            val col3250 = decisions3250.flatMap { d3250 ->
                intersectPolyAtXScan3250(d3250.id3250, d3250.poly3250.pointsLocal, xScan3250)
            }
            val top3250 = col3250.filter { it.p3250.y < axis3250.center3250.y }
                .sortedBy { abs(it.p3250.y - axis3250.center3250.y) }
            val bottom3250 = col3250.filter { it.p3250.y >= axis3250.center3250.y }
                .sortedBy { abs(it.p3250.y - axis3250.center3250.y) }
            crossings3250 += assignScanOrder3250(top3250, "vertical", "top", expectVerticalTangent3250 = false)
            crossings3250 += assignScanOrder3250(bottom3250, "vertical", "bottom", expectVerticalTangent3250 = false)
        }

        return decisions3250.associate { d3250 ->
            val mine3250 = crossings3250.filter { it.polyId3250 == d3250.id3250 }
            val innerVotes3250 = mine3250.count { it.order3250 == 1 && it.tangentOk3250 }
            val outerVotes3250 = mine3250.count { it.order3250 == 2 && it.tangentOk3250 }
            val rejectTangentVotes3250 = mine3250.count { !it.tangentOk3250 }
            val ambiguousVotes3250 = mine3250.count { it.order3250 > 2 && it.tangentOk3250 }
            val decision3250 = when {
                mine3250.isEmpty() -> ScanlineOrderDecision3250(
                    decision3250 = "AMBIGUOUS",
                    reason3250 = "no_scanline_crossings",
                    innerVotes3250 = 0,
                    outerVotes3250 = 0,
                    ambiguousVotes3250 = 0,
                    rejectTangentVotes3250 = 0
                )
                innerVotes3250 >= 2 && innerVotes3250 > outerVotes3250 -> ScanlineOrderDecision3250(
                    decision3250 = "INNER_LIKELY",
                    reason3250 = "scanline_first_crossing_from_lens_center",
                    innerVotes3250 = innerVotes3250,
                    outerVotes3250 = outerVotes3250,
                    ambiguousVotes3250 = ambiguousVotes3250,
                    rejectTangentVotes3250 = rejectTangentVotes3250
                )
                outerVotes3250 >= 2 && outerVotes3250 > innerVotes3250 -> ScanlineOrderDecision3250(
                    decision3250 = "OUTER_PARALLEL",
                    reason3250 = "scanline_second_crossing_from_lens_center",
                    innerVotes3250 = innerVotes3250,
                    outerVotes3250 = outerVotes3250,
                    ambiguousVotes3250 = ambiguousVotes3250,
                    rejectTangentVotes3250 = rejectTangentVotes3250
                )
                rejectTangentVotes3250 > innerVotes3250 + outerVotes3250 -> ScanlineOrderDecision3250(
                    decision3250 = "REJECT_TANGENT",
                    reason3250 = "scanline_tangent_incompatible",
                    innerVotes3250 = innerVotes3250,
                    outerVotes3250 = outerVotes3250,
                    ambiguousVotes3250 = ambiguousVotes3250,
                    rejectTangentVotes3250 = rejectTangentVotes3250
                )
                else -> ScanlineOrderDecision3250(
                    decision3250 = "AMBIGUOUS",
                    reason3250 = "scanline_order_not_stable",
                    innerVotes3250 = innerVotes3250,
                    outerVotes3250 = outerVotes3250,
                    ambiguousVotes3250 = ambiguousVotes3250,
                    rejectTangentVotes3250 = rejectTangentVotes3250
                )
            }
            d3250.id3250 to decision3250
        }
    }

    private fun assignScanOrder3250(
        crossings3250: List<ScanlineCrossing3250>,
        scanType3250: String,
        side3250: String,
        expectVerticalTangent3250: Boolean
    ): List<ScanlineCrossing3250> =
        crossings3250.mapIndexed { idx3250, c3250 ->
            val tangentOk3250 = if (expectVerticalTangent3250) {
                angleDiff1803250(c3250.tangentDeg3250, 90f) <= 55f
            } else {
                min(angleDiff1803250(c3250.tangentDeg3250, 0f), angleDiff1803250(c3250.tangentDeg3250, 180f)) <= 55f
            }
            c3250.copy(
                scanType3250 = scanType3250,
                side3250 = side3250,
                order3250 = idx3250 + 1,
                tangentOk3250 = tangentOk3250
            )
        }

    private fun scanValues3250(min3250: Float, max3250: Float, count3250: Int): List<Float> {
        if (!min3250.isFinite() || !max3250.isFinite() || max3250 <= min3250 || count3250 <= 0) return emptyList()
        val pad3250 = (max3250 - min3250) * 0.16f
        val a3250 = min3250 + pad3250
        val b3250 = max3250 - pad3250
        if (b3250 <= a3250) return listOf((min3250 + max3250) * 0.5f)
        return (0 until count3250).map { i3250 ->
            if (count3250 == 1) (a3250 + b3250) * 0.5f else a3250 + (b3250 - a3250) * (i3250.toFloat() / (count3250 - 1).toFloat())
        }
    }

    private fun intersectPolyAtY3250(
        polyId3250: Int,
        pts3250: List<PointF>,
        y3250: Float
    ): List<ScanlineCrossing3250> {
        if (pts3250.size < 2) return emptyList()
        val out3250 = ArrayList<ScanlineCrossing3250>()
        for (i3250 in 1 until pts3250.size) {
            val a3250 = pts3250[i3250 - 1]
            val b3250 = pts3250[i3250]
            val minY3250 = min(a3250.y, b3250.y)
            val maxY3250 = max(a3250.y, b3250.y)
            if (y3250 < minY3250 || y3250 > maxY3250 || abs(b3250.y - a3250.y) < 0.001f) continue
            val t3250 = ((y3250 - a3250.y) / (b3250.y - a3250.y)).coerceIn(0f, 1f)
            val x3250 = a3250.x + (b3250.x - a3250.x) * t3250
            out3250 += ScanlineCrossing3250(
                polyId3250 = polyId3250,
                p3250 = PointF(x3250, y3250),
                tangentDeg3250 = tangentDeg3250(a3250, b3250),
                scanType3250 = "horizontal",
                side3250 = "unset",
                order3250 = 0,
                tangentOk3250 = false
            )
        }
        return out3250.distinctBy { "${it.polyId3250}:${(it.p3250.x * 2f).roundToInt()}:${(it.p3250.y * 2f).roundToInt()}" }
    }

    private fun intersectPolyAtXScan3250(
        polyId3250: Int,
        pts3250: List<PointF>,
        x3250: Float
    ): List<ScanlineCrossing3250> {
        if (pts3250.size < 2) return emptyList()
        val out3250 = ArrayList<ScanlineCrossing3250>()
        for (i3250 in 1 until pts3250.size) {
            val a3250 = pts3250[i3250 - 1]
            val b3250 = pts3250[i3250]
            val minX3250 = min(a3250.x, b3250.x)
            val maxX3250 = max(a3250.x, b3250.x)
            if (x3250 < minX3250 || x3250 > maxX3250 || abs(b3250.x - a3250.x) < 0.001f) continue
            val t3250 = ((x3250 - a3250.x) / (b3250.x - a3250.x)).coerceIn(0f, 1f)
            val y3250 = a3250.y + (b3250.y - a3250.y) * t3250
            out3250 += ScanlineCrossing3250(
                polyId3250 = polyId3250,
                p3250 = PointF(x3250, y3250),
                tangentDeg3250 = tangentDeg3250(a3250, b3250),
                scanType3250 = "vertical",
                side3250 = "unset",
                order3250 = 0,
                tangentOk3250 = false
            )
        }
        return out3250.distinctBy { "${it.polyId3250}:${(it.p3250.x * 2f).roundToInt()}:${(it.p3250.y * 2f).roundToInt()}" }
    }

    private fun measureLocalSupport3250(
        fil3250: FilIntersection3250?,
        rawNearXHits3250: List<EvidenceHit3250>
    ): LocalFilSupport3250 {
        if (fil3250 == null) {
            return LocalFilSupport3250(
                fil3250 = null,
                det3250 = null,
                nearFilCount3250 = 0,
                rejectedByYDistance3250 = 0,
                rejectedHits3250 = emptyList(),
                gapY3250 = Float.NaN
            )
        }
        val nearFil3250 = rawNearXHits3250.filter { abs(it.p3250.y - fil3250.p3250.y) <= PROBE_TOL_Y_3250 }
        val rejected3250 = rawNearXHits3250.filter { abs(it.p3250.y - fil3250.p3250.y) > PROBE_TOL_Y_3250 }
        val det3250 = nearFil3250.medianByY3250()
        return LocalFilSupport3250(
            fil3250 = fil3250,
            det3250 = det3250,
            nearFilCount3250 = nearFil3250.size,
            rejectedByYDistance3250 = rejected3250.size,
            rejectedHits3250 = rejected3250,
            gapY3250 = gapY3250(det3250, fil3250)
        )
    }

    private fun buildDebugRecenterFromScanHits3250(
        railDebug3250: RailOffsetDebug3250,
        filPts3250: List<PointF>,
        axis3250: FilAxis3250
    ): DebugRecenter3250 {
        val samples3250 = railDebug3250.scanlines3250.flatMap { scan3250 ->
            scan3250.hits3250.filter { it.role3250 == "INNER_HIT" }.mapNotNull { hit3250 ->
                val filExpected3250 = filExpectedForScanHit3250(hit3250, filPts3250, axis3250) ?: return@mapNotNull null
                DebugRecenterSample3250(
                    probeIndex3250 = scan3250.scanIndex3250,
                    arcSide3250 = scan3250.sector3250,
                    fil3250 = filExpected3250.p3250,
                    det3250 = hit3250.p3250,
                    gapX3250 = hit3250.p3250.x - filExpected3250.p3250.x,
                    gapY3250 = hit3250.p3250.y - filExpected3250.p3250.y,
                    tangentDiffDeg3250 = angleDiff1803250(filExpected3250.tangentDeg3250, hit3250.tangentDeg3250),
                    acceptedForDebugRecenter3250 = true,
                    rejectReason3250 = "accepted_scanline_inner_hit"
                )
            }
        }
        val dx3250 = median3250(samples3250.map { it.gapX3250 })
        val dy3250 = median3250(samples3250.map { it.gapY3250 })
        val before3250 = samples3250.map { hypot(it.gapX3250, it.gapY3250) }
        val after3250 = samples3250.map { s3250 ->
            val det3250 = s3250.det3250
            if (det3250 == null || !dx3250.isFinite() || !dy3250.isFinite()) {
                Float.NaN
            } else {
                hypot(det3250.x - (s3250.fil3250.x + dx3250), det3250.y - (s3250.fil3250.y + dy3250))
            }
        }
        return DebugRecenter3250(
            dx3250 = dx3250,
            dy3250 = dy3250,
            accepted3250 = samples3250.size,
            rejected3250 = railDebug3250.ambiguous3250 + railDebug3250.rejectTangent3250 + railDebug3250.rejectFarFil3250,
            noSupport3250 = railDebug3250.noHit3250,
            medianAbsGapBefore3250 = median3250(before3250),
            medianAbsGapAfter3250 = median3250(after3250),
            samples3250 = samples3250
        )
    }

    private fun filExpectedForScanHit3250(
        hit3250: ScanlineCrossing3250,
        filPts3250: List<PointF>,
        axis3250: FilAxis3250
    ): FilIntersection3250? =
        if (hit3250.scanType3250 == "HORIZONTAL_Y") {
            val hits3250 = intersectFilAtY3250(filPts3250, hit3250.p3250.y)
            val sameSide3250 = hits3250.filter {
                if (hit3250.p3250.x < axis3250.center3250.x) it.p3250.x < axis3250.center3250.x else it.p3250.x >= axis3250.center3250.x
            }
            sameSide3250.minByOrNull { abs(it.p3250.x - axis3250.center3250.x) }
                ?: nearestFilPoint3250(hit3250.p3250, filPts3250)?.let { FilIntersection3250(it.p3250, it.tangentDeg3250) }
        } else {
            val hits3250 = intersectFilAtX3250(filPts3250, hit3250.p3250.x)
            val sameSide3250 = hits3250.filter {
                if (hit3250.p3250.y < axis3250.center3250.y) it.p3250.y < axis3250.center3250.y else it.p3250.y >= axis3250.center3250.y
            }
            sameSide3250.minByOrNull { abs(it.p3250.y - axis3250.center3250.y) }
                ?: nearestFilPoint3250(hit3250.p3250, filPts3250)?.let { FilIntersection3250(it.p3250, it.tangentDeg3250) }
        }

    private fun buildDebugRecenter3250(
        side3250: String,
        probes3250: List<ProbeResult3250>,
        axis3250: FilAxis3250
    ): DebugRecenter3250 {
        val rawSamples3250 = ArrayList<DebugRecenterSample3250>()
        probes3250.forEach { p3250 ->
            p3250.filTop3250?.let { fil3250 ->
                rawSamples3250 += debugRecenterSample3250(
                    probe3250 = p3250,
                    fil3250 = fil3250,
                    det3250 = p3250.detTop3250,
                    nearFilCount3250 = p3250.topNearFilCount3250,
                    rejectedByYDistance3250 = p3250.topRejectedByYDistance3250,
                    tangentDiffDeg3250 = p3250.tangentDiffTopDeg3250,
                    arcSide3250 = arcSide3250(p3250.xProbe3250, "top", axis3250)
                )
            }
            p3250.filBottom3250?.let { fil3250 ->
                rawSamples3250 += debugRecenterSample3250(
                    probe3250 = p3250,
                    fil3250 = fil3250,
                    det3250 = p3250.detBottom3250,
                    nearFilCount3250 = p3250.bottomNearFilCount3250,
                    rejectedByYDistance3250 = p3250.bottomRejectedByYDistance3250,
                    tangentDiffDeg3250 = p3250.tangentDiffBottomDeg3250,
                    arcSide3250 = arcSide3250(p3250.xProbe3250, "bottom", axis3250)
                )
            }
        }
        val localCandidates3250 = rawSamples3250.filter { it.acceptedForDebugRecenter3250 }
        val seedDx3250 = median3250(localCandidates3250.map { it.gapX3250 })
        val seedDy3250 = median3250(localCandidates3250.map { it.gapY3250 })
        val residuals3250 = localCandidates3250.map { s3250 ->
            if (seedDx3250.isFinite() && seedDy3250.isFinite()) {
                hypot(s3250.gapX3250 - seedDx3250, s3250.gapY3250 - seedDy3250)
            } else {
                Float.NaN
            }
        }
        val residualTol3250 = max(10f, median3250(residuals3250) * 2.5f)
        val samples3250 = rawSamples3250.map { s3250 ->
            if (!s3250.acceptedForDebugRecenter3250) {
                s3250
            } else {
                val residual3250 = if (seedDx3250.isFinite() && seedDy3250.isFinite()) {
                    hypot(s3250.gapX3250 - seedDx3250, s3250.gapY3250 - seedDy3250)
                } else {
                    Float.NaN
                }
                val residualOk3250 = !residual3250.isFinite() || residual3250 <= residualTol3250
                val tangentOk3250 = !s3250.tangentDiffDeg3250.isFinite() || s3250.tangentDiffDeg3250 <= 55f
                when {
                    !tangentOk3250 -> s3250.copy(
                        acceptedForDebugRecenter3250 = false,
                        rejectReason3250 = "debug_recenter_tangent_mismatch"
                    )
                    !residualOk3250 -> s3250.copy(
                        acceptedForDebugRecenter3250 = false,
                        rejectReason3250 = "debug_recenter_gap_outlier"
                    )
                    else -> s3250
                }
            }
        }
        val accepted3250 = samples3250.filter { it.acceptedForDebugRecenter3250 }
        val dx3250 = median3250(accepted3250.map { it.gapX3250 })
        val dy3250 = median3250(accepted3250.map { it.gapY3250 })
        val before3250 = accepted3250.map { hypot(it.gapX3250, it.gapY3250) }
        val after3250 = accepted3250.map { s3250 ->
            val det3250 = s3250.det3250
            if (det3250 == null || !dx3250.isFinite() || !dy3250.isFinite()) {
                Float.NaN
            } else {
                hypot(det3250.x - (s3250.fil3250.x + dx3250), det3250.y - (s3250.fil3250.y + dy3250))
            }
        }
        return DebugRecenter3250(
            dx3250 = dx3250,
            dy3250 = dy3250,
            accepted3250 = accepted3250.size,
            rejected3250 = samples3250.count { !it.acceptedForDebugRecenter3250 && it.rejectReason3250 != "no_support" },
            noSupport3250 = samples3250.count { !it.acceptedForDebugRecenter3250 && it.rejectReason3250 == "no_support" },
            medianAbsGapBefore3250 = median3250(before3250),
            medianAbsGapAfter3250 = median3250(after3250),
            samples3250 = samples3250
        )
    }

    private fun debugRecenterSample3250(
        probe3250: ProbeResult3250,
        fil3250: FilIntersection3250,
        det3250: EvidenceHit3250?,
        nearFilCount3250: Int,
        rejectedByYDistance3250: Int,
        tangentDiffDeg3250: Float,
        arcSide3250: String
    ): DebugRecenterSample3250 {
        val accepted3250 = det3250 != null && nearFilCount3250 > 0
        val reason3250 = when {
            accepted3250 -> "accepted"
            probe3250.rawNearXCount3250 <= 0 -> "no_support"
            rejectedByYDistance3250 > 0 -> "rejected_by_y_distance"
            else -> "no_support"
        }
        return DebugRecenterSample3250(
            probeIndex3250 = probe3250.probeIndex3250,
            arcSide3250 = arcSide3250,
            fil3250 = fil3250.p3250,
            det3250 = det3250?.p3250,
            gapX3250 = if (det3250 != null) det3250.p3250.x - fil3250.p3250.x else Float.NaN,
            gapY3250 = if (det3250 != null) det3250.p3250.y - fil3250.p3250.y else Float.NaN,
            tangentDiffDeg3250 = tangentDiffDeg3250,
            acceptedForDebugRecenter3250 = accepted3250,
            rejectReason3250 = reason3250
        )
    }

    private fun arcSide3250(xProbe3250: Float, fallback3250: String, axis3250: FilAxis3250): String =
        if (abs(xProbe3250 - axis3250.r13250.x) <= PROBE_TOL_X_3250 * 1.5f ||
            abs(xProbe3250 - axis3250.r4013250.x) <= PROBE_TOL_X_3250 * 1.5f
        ) {
            "lateral"
        } else {
            fallback3250
        }

    private fun intersectFilAtX3250(filPts3250: List<PointF>, x3250: Float): List<FilIntersection3250> {
        if (filPts3250.size < 2) return emptyList()
        val out3250 = ArrayList<FilIntersection3250>()
        for (i3250 in filPts3250.indices) {
            val a3250 = filPts3250[i3250]
            val b3250 = filPts3250[(i3250 + 1) % filPts3250.size]
            val minX3250 = min(a3250.x, b3250.x)
            val maxX3250 = max(a3250.x, b3250.x)
            if (x3250 < minX3250 || x3250 > maxX3250 || abs(b3250.x - a3250.x) < 0.001f) continue
            val t3250 = ((x3250 - a3250.x) / (b3250.x - a3250.x)).coerceIn(0f, 1f)
            val y3250 = a3250.y + (b3250.y - a3250.y) * t3250
            val tangent3250 = tangentDeg3250(a3250, b3250)
            out3250 += FilIntersection3250(PointF(x3250, y3250), tangent3250)
        }
        return out3250.distinctBy { (it.p3250.y * 2f).roundToInt() }.sortedBy { it.p3250.y }
    }

    private fun intersectFilAtY3250(filPts3250: List<PointF>, y3250: Float): List<FilIntersection3250> {
        if (filPts3250.size < 2) return emptyList()
        val out3250 = ArrayList<FilIntersection3250>()
        for (i3250 in filPts3250.indices) {
            val a3250 = filPts3250[i3250]
            val b3250 = filPts3250[(i3250 + 1) % filPts3250.size]
            val minY3250 = min(a3250.y, b3250.y)
            val maxY3250 = max(a3250.y, b3250.y)
            if (y3250 < minY3250 || y3250 > maxY3250 || abs(b3250.y - a3250.y) < 0.001f) continue
            val t3250 = ((y3250 - a3250.y) / (b3250.y - a3250.y)).coerceIn(0f, 1f)
            val x3250 = a3250.x + (b3250.x - a3250.x) * t3250
            val tangent3250 = tangentDeg3250(a3250, b3250)
            out3250 += FilIntersection3250(PointF(x3250, y3250), tangent3250)
        }
        return out3250.distinctBy { (it.p3250.x * 2f).roundToInt() }.sortedBy { it.p3250.x }
    }

    private fun collectEvidenceHitsNearX3250(
        evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        x3250: Float
    ): List<EvidenceHit3250> {
        val out3250 = ArrayList<EvidenceHit3250>()
        evidencePolys3250.forEach { poly3250 ->
            val pts3250 = poly3250.pointsLocal
            pts3250.forEachIndexed { i3250, p3250 ->
                if (abs(p3250.x - x3250) <= PROBE_TOL_X_3250) {
                    out3250 += EvidenceHit3250(p3250, tangentAtIndex3250(pts3250, i3250))
                }
            }
        }
        return out3250
    }

    private fun railSamplesForPoly3250(
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        filPts3250: List<PointF>,
        semanticGuide3250: SemanticSeedGuide3250?
    ): List<RailSample3250> {
        val pts3250 = poly3250.pointsLocal
        if (pts3250.isEmpty() || filPts3250.size < 2) return emptyList()
        val step3250 = max(1, pts3250.size / 80)
        val out3250 = ArrayList<RailSample3250>()
        pts3250.forEachIndexed { idx3250, p3250 ->
            if (idx3250 % step3250 != 0) return@forEachIndexed
            if (semanticGuide3250 != null && !nearGuide3250(p3250, semanticGuide3250, GUIDE_TOL_PX_3250)) return@forEachIndexed
            val nearest3250 = nearestFilPoint3250(p3250, filPts3250) ?: return@forEachIndexed
            val dx3250 = p3250.x - nearest3250.p3250.x
            val dy3250 = p3250.y - nearest3250.p3250.y
            val offset3250 = dx3250 * nearest3250.normalX3250 + dy3250 * nearest3250.normalY3250
            out3250 += RailSample3250(
                p3250 = p3250,
                filPoint3250 = nearest3250.p3250,
                distToFilPx3250 = nearest3250.distPx3250,
                offsetNormalPx3250 = offset3250,
                tangentDiffDeg3250 = angleDiff1803250(tangentAtIndex3250(pts3250, idx3250), nearest3250.tangentDeg3250)
            )
        }
        return out3250
    }

    private fun nearestFilPoint3250(p3250: PointF, filPts3250: List<PointF>): RailNearestFil3250? {
        if (filPts3250.size < 2) return null
        var best3250: RailNearestFil3250? = null
        for (i3250 in filPts3250.indices) {
            val a3250 = filPts3250[i3250]
            val b3250 = filPts3250[(i3250 + 1) % filPts3250.size]
            val vx3250 = b3250.x - a3250.x
            val vy3250 = b3250.y - a3250.y
            val len23250 = vx3250 * vx3250 + vy3250 * vy3250
            if (len23250 <= 0.0001f) continue
            val t3250 = (((p3250.x - a3250.x) * vx3250 + (p3250.y - a3250.y) * vy3250) / len23250).coerceIn(0f, 1f)
            val qx3250 = a3250.x + vx3250 * t3250
            val qy3250 = a3250.y + vy3250 * t3250
            val dist3250 = hypot(p3250.x - qx3250, p3250.y - qy3250)
            val len3250 = hypot(vx3250, vy3250)
            val ux3250 = vx3250 / len3250
            val uy3250 = vy3250 / len3250
            val candidate3250 = RailNearestFil3250(
                p3250 = PointF(qx3250, qy3250),
                tangentDeg3250 = tangentDeg3250(a3250, b3250),
                normalX3250 = -uy3250,
                normalY3250 = ux3250,
                distPx3250 = dist3250
            )
            if (best3250 == null || dist3250 < best3250.distPx3250) {
                best3250 = candidate3250
            }
        }
        return best3250
    }

    private fun render3250(
        grayRoiU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        side3250: String,
        filPts3250: List<PointF>,
        evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        guideFilter3250: GuideProximityFilter3250,
        railDebug3250: RailOffsetDebug3250,
        axis3250: FilAxis3250,
        probes3250: List<ProbeResult3250>,
        meanGapX3250: Float,
        meanGapY3250: Float,
        validProbeCount3250: Int,
        supportTop3250: Int,
        supportBottom3250: Int,
        supportLateral3250: Int,
        debugRecenter3250: DebugRecenter3250
    ): Bitmap {
        val bmp3250 = Bitmap.createBitmap(roiW3250, roiH3250, Bitmap.Config.ARGB_8888)
        val pixels3250 = IntArray(roiW3250 * roiH3250)
        for (i3250 in pixels3250.indices) {
            val g3250 = if (i3250 in grayRoiU83250.indices) grayRoiU83250[i3250].toInt() and 0xFF else 0
            pixels3250[i3250] = Color.rgb(g3250, g3250, g3250)
        }
        bmp3250.setPixels(pixels3250, 0, roiW3250, 0, 0, roiW3250, roiH3250)
        val c3250 = Canvas(bmp3250)
        val text3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 17f }
        val white3250 = stroke3250(Color.WHITE, 2.2f)
        val cyan3250 = stroke3250(Color.CYAN, 1.8f)
        val magenta3250 = stroke3250(Color.MAGENTA, 2.0f)
        val farGuide3250 = stroke3250(Color.rgb(180, 40, 255), 3.0f)
        val yellow3250 = stroke3250(Color.YELLOW, 2.0f)
        val violet3250 = stroke3250(Color.rgb(190, 70, 255), 2.0f)
        val gray3250 = stroke3250(Color.rgb(150, 150, 150), 1.0f)
        val red3250 = stroke3250(Color.RED, 2.0f)
        val redFaint3250 = stroke3250(Color.argb(150, 255, 0, 0), 2.0f)
        val greenCross3250 = stroke3250(Color.rgb(0, 255, 80), 2.0f)
        val cyanCross3250 = stroke3250(Color.CYAN, 2.0f)
        val blue3250 = stroke3250(Color.BLUE, 2.0f)
        val orange3250 = stroke3250(Color.rgb(255, 150, 0), 2.0f)
        val orangeFaint3250 = stroke3250(Color.argb(130, 255, 150, 0), 2.0f)

        guideFilter3250.rejected3250.forEach { drawPolyline3250(c3250, it.poly3250.pointsLocal, farGuide3250) }
        guideFilter3250.kept3250.forEach { drawPolyline3250(c3250, it.poly3250.pointsLocal, white3250) }
        drawPolyline3250(c3250, filPts3250, cyan3250, close3250 = true)
        if (debugRecenter3250.dx3250.isFinite() && debugRecenter3250.dy3250.isFinite()) {
            drawTranslatedPolyline3250(c3250, filPts3250, debugRecenter3250.dx3250, debugRecenter3250.dy3250, magenta3250, close3250 = true)
        }
        c3250.drawLine(axis3250.r13250.x, axis3250.r13250.y, axis3250.r4013250.x, axis3250.r4013250.y, yellow3250)
        c3250.drawLine(axis3250.r2013250.x, axis3250.r2013250.y, axis3250.r6013250.x, axis3250.r6013250.y, violet3250)
        c3250.drawLine(axis3250.center3250.x - 8f, axis3250.center3250.y, axis3250.center3250.x + 8f, axis3250.center3250.y, yellow3250)
        c3250.drawLine(axis3250.center3250.x, axis3250.center3250.y - 8f, axis3250.center3250.x, axis3250.center3250.y + 8f, cyan3250)
        if (debugRecenter3250.dx3250.isFinite() && debugRecenter3250.dy3250.isFinite()) {
            val cx23250 = axis3250.center3250.x + debugRecenter3250.dx3250
            val cy23250 = axis3250.center3250.y + debugRecenter3250.dy3250
            c3250.drawLine(axis3250.center3250.x, axis3250.center3250.y, cx23250, cy23250, magenta3250)
            drawCross3250(c3250, cx23250, cy23250, magenta3250, 8f, 2f)
        }
        drawScanlineHits3250(c3250, railDebug3250, greenCross3250, orange3250, yellow3250, redFaint3250, farGuide3250)

        probes3250.forEach { p3250 ->
            c3250.drawLine(p3250.xProbe3250, 0f, p3250.xProbe3250, roiH3250.toFloat(), gray3250)
            p3250.filTop3250?.let {
                drawCross3250(c3250, it.p3250.x, it.p3250.y, cyanCross3250, 7f, 2f)
                if (p3250.detTop3250 == null) drawCross3250(c3250, it.p3250.x, it.p3250.y, redFaint3250, 5f, 2f)
                drawTangent3250(c3250, it.p3250, it.tangentDeg3250, blue3250)
            }
            p3250.filBottom3250?.let {
                drawCross3250(c3250, it.p3250.x, it.p3250.y, cyanCross3250, 7f, 2f)
                if (p3250.detBottom3250 == null) drawCross3250(c3250, it.p3250.x, it.p3250.y, redFaint3250, 5f, 2f)
                drawTangent3250(c3250, it.p3250, it.tangentDeg3250, blue3250)
            }
        }
        c3250.drawText("side=$side3250 gapX=${fmt13250(meanGapX3250)} gapY=${fmt13250(meanGapY3250)}", 10f, 22f, text3250)
        c3250.drawText("support top=$supportTop3250 bottom=$supportBottom3250 lateral=$supportLateral3250 probes=$validProbeCount3250/${probes3250.size}", 10f, 44f, text3250)
        c3250.drawText("debugDx=${fmt13250(debugRecenter3250.dx3250)} debugDy=${fmt13250(debugRecenter3250.dy3250)} accepted=${debugRecenter3250.accepted3250} rejected=${debugRecenter3250.rejected3250} noSupport=${debugRecenter3250.noSupport3250}", 10f, 66f, text3250)
        c3250.drawText("rail inner=${railDebug3250.innerLikely3250} outer=${railDebug3250.outerParallel3250} amb=${railDebug3250.ambiguous3250} rej=${railDebug3250.rejectTangent3250 + railDebug3250.rejectFarFil3250}", 10f, 88f, text3250)
        c3250.drawText("guide kept=${guideFilter3250.kept3250.size} far=${guideFilter3250.rejected3250.size} available=${guideFilter3250.guideAvailable3250}", 10f, 110f, text3250)
        c3250.drawText("inner=green outer=orange amb=yellow reject=red/purple fil=cyan virtual=magenta", 10f, 132f, text3250)
        return bmp3250
    }

    private fun drawPolyline3250(c3250: Canvas, pts3250: List<PointF>, paint3250: Paint, close3250: Boolean = false) {
        if (pts3250.size < 2) return
        for (i3250 in 1 until pts3250.size) c3250.drawLine(pts3250[i3250 - 1].x, pts3250[i3250 - 1].y, pts3250[i3250].x, pts3250[i3250].y, paint3250)
        if (close3250) c3250.drawLine(pts3250.last().x, pts3250.last().y, pts3250.first().x, pts3250.first().y, paint3250)
    }

    private fun drawTranslatedPolyline3250(
        c3250: Canvas,
        pts3250: List<PointF>,
        dx3250: Float,
        dy3250: Float,
        paint3250: Paint,
        close3250: Boolean = false
    ) {
        if (pts3250.size < 2) return
        for (i3250 in 1 until pts3250.size) {
            c3250.drawLine(
                pts3250[i3250 - 1].x + dx3250,
                pts3250[i3250 - 1].y + dy3250,
                pts3250[i3250].x + dx3250,
                pts3250[i3250].y + dy3250,
                paint3250
            )
        }
        if (close3250) {
            c3250.drawLine(
                pts3250.last().x + dx3250,
                pts3250.last().y + dy3250,
                pts3250.first().x + dx3250,
                pts3250.first().y + dy3250,
                paint3250
            )
        }
    }

    private fun drawDebugDet3250(
        c3250: Canvas,
        probe3250: ProbeResult3250,
        fil3250: FilIntersection3250?,
        det3250: EvidenceHit3250?,
        debugRecenter3250: DebugRecenter3250,
        green3250: Paint,
        orangeFaint3250: Paint,
        orange3250: Paint,
        red3250: Paint
    ) {
        if (fil3250 == null || det3250 == null) return
        val sample3250 = debugRecenter3250.samples3250.firstOrNull {
            it.probeIndex3250 == probe3250.probeIndex3250 &&
                abs(it.fil3250.x - fil3250.p3250.x) < 0.2f &&
                abs(it.fil3250.y - fil3250.p3250.y) < 0.2f
        }
        val accepted3250 = sample3250?.acceptedForDebugRecenter3250 == true
        val markerPaint3250 = if (accepted3250) green3250 else orangeFaint3250
        drawCross3250(c3250, det3250.p3250.x, det3250.p3250.y, markerPaint3250, 7f, 2f)
        if (accepted3250) {
            drawTangent3250(c3250, det3250.p3250, det3250.tangentDeg3250, orange3250)
            c3250.drawLine(fil3250.p3250.x, fil3250.p3250.y, det3250.p3250.x, det3250.p3250.y, red3250)
        }
    }

    private fun drawRailSamples3250(c3250: Canvas, rail3250: RailPolylineDecision3250, paint3250: Paint) {
        val step3250 = max(1, rail3250.samples3250.size / 16)
        rail3250.samples3250.forEachIndexed { idx3250, sample3250 ->
            if (idx3250 % step3250 == 0) {
                drawCross3250(c3250, sample3250.p3250.x, sample3250.p3250.y, paint3250, 4f, 2f)
            }
        }
    }

    private fun drawScanlineHits3250(
        c3250: Canvas,
        railDebug3250: RailOffsetDebug3250,
        inner3250: Paint,
        outer3250: Paint,
        ambiguous3250: Paint,
        reject3250: Paint,
        far3250: Paint
    ) {
        railDebug3250.scanHits3250.forEach { hit3250 ->
            val paint3250 = when (hit3250.role3250) {
                "INNER_HIT" -> inner3250
                "OUTER_HIT" -> outer3250
                "EXTRA_HIT", "AMBIGUOUS_HIT" -> ambiguous3250
                "REJECT_FAR_GUIDE" -> far3250
                else -> reject3250
            }
            val radius3250 = when (hit3250.role3250) {
                "INNER_HIT", "OUTER_HIT" -> 7f
                else -> 5f
            }
            drawCross3250(c3250, hit3250.p3250.x, hit3250.p3250.y, paint3250, radius3250, 2f)
        }
    }

    private fun drawCross3250(
        c3250: Canvas,
        x3250: Float,
        y3250: Float,
        paint3250: Paint,
        radiusPx3250: Float,
        strokeWidthPx3250: Float
    ) {
        val oldWidth3250 = paint3250.strokeWidth
        paint3250.strokeWidth = strokeWidthPx3250
        c3250.drawLine(x3250 - radiusPx3250, y3250 - radiusPx3250, x3250 + radiusPx3250, y3250 + radiusPx3250, paint3250)
        c3250.drawLine(x3250 - radiusPx3250, y3250 + radiusPx3250, x3250 + radiusPx3250, y3250 - radiusPx3250, paint3250)
        paint3250.strokeWidth = oldWidth3250
    }

    private fun drawTangent3250(c3250: Canvas, p3250: PointF, deg3250: Float, paint3250: Paint) {
        if (!deg3250.isFinite()) return
        val th3250 = Math.toRadians(deg3250.toDouble())
        val dx3250 = kotlin.math.cos(th3250).toFloat() * 12f
        val dy3250 = kotlin.math.sin(th3250).toFloat() * 12f
        c3250.drawLine(p3250.x - dx3250, p3250.y - dy3250, p3250.x + dx3250, p3250.y + dy3250, paint3250)
    }

    private fun tangentAtIndex3250(pts3250: List<PointF>, idx3250: Int): Float {
        if (pts3250.size < 2) return Float.NaN
        val a3250 = pts3250[(idx3250 - 2).coerceAtLeast(0)]
        val b3250 = pts3250[(idx3250 + 2).coerceAtMost(pts3250.lastIndex)]
        return tangentDeg3250(a3250, b3250)
    }

    private fun tangentDeg3250(a3250: PointF, b3250: PointF): Float =
        positiveDeg1803250(Math.toDegrees(atan2((b3250.y - a3250.y).toDouble(), (b3250.x - a3250.x).toDouble())).toFloat())

    private fun gapY3250(det3250: EvidenceHit3250?, fil3250: FilIntersection3250?): Float =
        if (det3250 != null && fil3250 != null) det3250.p3250.y - fil3250.p3250.y else Float.NaN

    private fun nearGuide3250(p3250: PointF, guide3250: SemanticSeedGuide3250, tolPx3250: Int): Boolean {
        val x03250 = (p3250.x.roundToInt() - tolPx3250).coerceAtLeast(0)
        val x13250 = (p3250.x.roundToInt() + tolPx3250).coerceAtMost(guide3250.w3250 - 1)
        val y03250 = (p3250.y.roundToInt() - tolPx3250).coerceAtLeast(0)
        val y13250 = (p3250.y.roundToInt() + tolPx3250).coerceAtMost(guide3250.h3250 - 1)
        for (y3250 in y03250..y13250) {
            val row3250 = y3250 * guide3250.w3250
            for (x3250 in x03250..x13250) {
                val idx3250 = row3250 + x3250
                if (isOnU83250(guide3250.eyeglassProtectU83250, idx3250) ||
                    isOnU83250(guide3250.eyeglassBoundaryU83250, idx3250) ||
                    isOnU83250(guide3250.eyeglassBandU83250, idx3250)
                ) {
                    return true
                }
            }
        }
        return false
    }

    private fun isOnU83250(mask3250: ByteArray, idx3250: Int): Boolean =
        idx3250 in mask3250.indices && (mask3250[idx3250].toInt() and 0xFF) > 0

    private fun polyArcLen3250(pts3250: List<PointF>): Float {
        if (pts3250.size < 2) return 0f
        var sum3250 = 0f
        for (i3250 in 1 until pts3250.size) {
            sum3250 += hypot(pts3250[i3250].x - pts3250[i3250 - 1].x, pts3250[i3250].y - pts3250[i3250 - 1].y)
        }
        return sum3250
    }

    private fun distToPolyline3250(p3250: PointF, pts3250: List<PointF>, close3250: Boolean): Float {
        if (pts3250.isEmpty()) return Float.NaN
        if (pts3250.size == 1) return hypot(p3250.x - pts3250[0].x, p3250.y - pts3250[0].y)
        var best3250 = Float.POSITIVE_INFINITY
        for (i3250 in 1 until pts3250.size) {
            best3250 = min(best3250, distToSegment3250(p3250, pts3250[i3250 - 1], pts3250[i3250]))
        }
        if (close3250) {
            best3250 = min(best3250, distToSegment3250(p3250, pts3250.last(), pts3250.first()))
        }
        return best3250
    }

    private fun distToSegment3250(p3250: PointF, a3250: PointF, b3250: PointF): Float {
        val vx3250 = b3250.x - a3250.x
        val vy3250 = b3250.y - a3250.y
        val len23250 = vx3250 * vx3250 + vy3250 * vy3250
        if (len23250 <= 0.0001f) return hypot(p3250.x - a3250.x, p3250.y - a3250.y)
        val t3250 = (((p3250.x - a3250.x) * vx3250 + (p3250.y - a3250.y) * vy3250) / len23250).coerceIn(0f, 1f)
        val qx3250 = a3250.x + vx3250 * t3250
        val qy3250 = a3250.y + vy3250 * t3250
        return hypot(p3250.x - qx3250, p3250.y - qy3250)
    }

    private fun List<EvidenceHit3250>.medianByY3250(): EvidenceHit3250? {
        if (isEmpty()) return null
        return sortedBy { it.p3250.y }[size / 2]
    }

    private fun stroke3250(color3250: Int, width3250: Float): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = color3250
            style = Paint.Style.STROKE
            strokeWidth = width3250
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

    private fun maxSupportX3250(sortedXs3250: List<Float>): Float {
        if (sortedXs3250.isEmpty()) return Float.NaN
        val buckets3250 = sortedXs3250.groupingBy { (it / 6f).roundToInt() }.eachCount()
        val bucket3250 = buckets3250.maxByOrNull { it.value }?.key ?: return percentile3250(sortedXs3250, 0.50f)
        return bucket3250 * 6f
    }

    private fun percentile3250(sorted3250: List<Float>, q3250: Float): Float {
        if (sorted3250.isEmpty()) return Float.NaN
        val idx3250 = ((sorted3250.size - 1) * q3250.coerceIn(0f, 1f)).roundToInt().coerceIn(0, sorted3250.lastIndex)
        return sorted3250[idx3250]
    }

    private fun median3250(values3250: List<Float>): Float = percentile3250(values3250.filter { it.isFinite() }.sorted(), 0.50f)

    private fun mean3250(values3250: List<Float>): Float {
        val finite3250 = values3250.filter { it.isFinite() }
        if (finite3250.isEmpty()) return Float.NaN
        return finite3250.sum() / finite3250.size.toFloat()
    }

    private fun positiveDeg3250(deg3250: Float): Float {
        var out3250 = deg3250 % 360f
        if (out3250 < 0f) out3250 += 360f
        return out3250
    }

    private fun positiveDeg1803250(deg3250: Float): Float {
        var out3250 = deg3250 % 180f
        if (out3250 < 0f) out3250 += 180f
        return out3250
    }

    private fun angleDiff3603250(a3250: Float, b3250: Float): Float {
        val d3250 = abs(positiveDeg3250(a3250) - positiveDeg3250(b3250)) % 360f
        return min(d3250, 360f - d3250)
    }

    private fun angleDiff1803250(a3250: Float, b3250: Float): Float {
        if (!a3250.isFinite() || !b3250.isFinite()) return Float.NaN
        val d3250 = abs(positiveDeg1803250(a3250) - positiveDeg1803250(b3250)) % 180f
        return min(d3250, 180f - d3250)
    }

    private fun Float.takeFinite3250(): Float? = if (isFinite()) this else null

    private fun fmtPoint3250(p3250: PointF): String =
        "(%.1f,%.1f)".format(Locale.US, p3250.x, p3250.y)

    private fun fmtScanHit3250(hit3250: ScanlineCrossing3250?): String =
        if (hit3250 == null) {
            "null"
        } else {
            "(x=${fmt13250(hit3250.p3250.x)},y=${fmt13250(hit3250.p3250.y)},polyId=${hit3250.polyId3250})"
        }

    private fun fmt13250(v3250: Float?): String =
        if (v3250 == null || !v3250.isFinite()) "NaN" else String.format(Locale.US, "%.1f", v3250)
}
