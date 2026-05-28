package com.dg.precaldnp.facepipeline.seed

import android.graphics.PointF
import android.util.Log
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import org.opencv.core.Rect
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class SeedInnerAuthority3250(
    val valid: Boolean,
    val side: String,
    val centerX: Float,
    val centerY: Float,
    val innerWidthPx: Float,
    val pxPerMmInnerGuess: Float,
    val nasalInnerX: Float,
    val temporalInnerX: Float,
    val yRef: Float,
    val innerHits: List<PointF>,
    val nasalHits: List<PointF>,
    val temporalHits: List<PointF>,
    val bottomHits: List<PointF>,
    val topHits: List<PointF>,
    val supportScanlines: Int,
    val supportSectors: Set<String>,
    val reason: String,
    val widthPairs3250: List<SeedInnerWidthPair3250> = emptyList(),
    val polyIdsTouched3250: Set<Int> = emptySet(),
    val sectorAuthorities3250: List<SeedInnerSectorAuthority3250> = emptyList(),
    val segmentRefs3250: List<SeedInnerSegmentRef3250> = emptyList(),
    val evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
    val dy3250: Float = 0f,
    val dySource3250: String = "NO_ARC_Y_SUPPORT",
    val rotDeg3250: Float = 0f,
    val rotAllowed3250: Boolean = false
)

data class SeedInnerSectorAuthority3250(
    val sector453250: Int,
    val sourcePolyId3250: Int,
    val scanlineId3250: String,
    val hitPoint3250: PointF,
    val confidence3250: Float,
    val medianErrorToFil3250: Float,
    val decision3250: String,
    val segmentRef3250: SeedInnerSegmentRef3250? = null
)

data class SeedInnerSegmentRef3250(
    val segmentId3250: Int,
    val sourcePolyId3250: Int,
    val startIndex3250: Int,
    val endIndex3250: Int,
    val sector453250: Int,
    val hitCount3250: Int,
    val confidence3250: Float,
    val medianErrorToFil3250: Float,
    val decision3250: String,
    val rejectReason3250: String,
    val sourceWasFullOriginal3250: Boolean = false
)

data class SeedInnerWidthPair3250(
    val yScan3250: Float,
    val nasalX3250: Float,
    val temporalX3250: Float,
    val widthPx3250: Float,
    val nasalPolyIds3250: Set<Int>,
    val temporalPolyIds3250: Set<Int>
)

object SeedInnerScanlineAuthority3250 {
    private const val TAG = "SeedInnerAuthority3250"
    private const val GUIDE_TOL_PX_3250 = 6
    private const val SAME_POLY_SEGMENT_MERGE_GAP_PX_3250 = 2f

    fun build3250(
        side3250: String,
        roiW3250: Int,
        roiH3250: Int,
        filPtsLocal3250: List<PointF>,
        rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filHboxInnerMm3250: Float,
        semanticGuide3250: SemanticSeedGuide3250?,
        seedCenter3250: PointF
    ): SeedInnerAuthority3250 {
        val axis3250 = buildAxis3250(filPtsLocal3250, seedCenter3250)
        val filHboxPx3250 = hypot(axis3250.r13250.x - axis3250.r4013250.x, axis3250.r13250.y - axis3250.r4013250.y)
        val sameRailClusterGapPx3250 = max(5f, 0.015f * filHboxPx3250)
        val guideOk3250 = semanticGuide3250?.ok3250 == true &&
            semanticGuide3250.w3250 == roiW3250 &&
            semanticGuide3250.h3250 == roiH3250
        val activeGuide3250 = if (guideOk3250) semanticGuide3250 else null
        val guidePolys3250 = rawPolys3250.mapIndexedNotNull { id3250, poly3250 ->
            val pts3250 = poly3250.pointsLocal
            val nearCount3250 = if (activeGuide3250 != null) {
                pts3250.count { nearGuide3250(it, activeGuide3250, GUIDE_TOL_PX_3250) }
            } else {
                pts3250.count { distToPolyline3250(it, filPtsLocal3250, close3250 = true) <= 12f }
            }
            val nearRatio3250 = if (pts3250.isEmpty()) 0f else nearCount3250.toFloat() / pts3250.size.toFloat()
            val keep3250 = nearCount3250 >= 6 && nearRatio3250 >= 0.12f
            if (keep3250) IndexedPoly3250(id3250, poly3250) else null
        }

        val yScans3250 = scanValues3250(min(axis3250.r2013250.y, axis3250.r6013250.y), max(axis3250.r2013250.y, axis3250.r6013250.y), 11)
        val xScans3250 = scanValues3250(min(axis3250.r13250.x, axis3250.r4013250.x), max(axis3250.r13250.x, axis3250.r4013250.x), 11)
        val nasalHits3250 = ArrayList<PointF>()
        val temporalHits3250 = ArrayList<PointF>()
        val topHits3250 = ArrayList<PointF>()
        val bottomHits3250 = ArrayList<PointF>()
        val widthSamples3250 = ArrayList<WidthSample3250>()
        val sectorScanlines3250 = HashSet<String>()
        val polyIdsTouched3250 = HashSet<Int>()
        val sectorAuthorities3250 = ArrayList<SeedInnerSectorAuthority3250>()
        val useDistPx3250 = max(10f, filHboxPx3250 * 0.055f)
        val weakDistPx3250 = max(16f, filHboxPx3250 * 0.085f)

        yScans3250.forEachIndexed { scanIdx3250, y3250 ->
            val row3250 = guidePolys3250.flatMap { intersectPolyAtY3250(it.id3250, it.poly3250.pointsLocal, y3250) }
            val left3250 = row3250.filter { it.p3250.x < axis3250.center3250.x }.sortedBy { abs(it.p3250.x - axis3250.center3250.x) }
            val right3250 = row3250.filter { it.p3250.x >= axis3250.center3250.x }.sortedBy { abs(it.p3250.x - axis3250.center3250.x) }
            val leftInner3250 = firstInnerClusterHit3250(left3250, "HORIZONTAL_Y", sameRailClusterGapPx3250)
            val rightInner3250 = firstInnerClusterHit3250(right3250, "HORIZONTAL_Y", sameRailClusterGapPx3250)
            if (leftInner3250 != null) {
                if (side3250.uppercase(Locale.US) == "OI") nasalHits3250 += leftInner3250.p3250 else temporalHits3250 += leftInner3250.p3250
                polyIdsTouched3250 += leftInner3250.polyIds3250
                sectorAuthorities3250 += buildSectorAuthorities3250(
                    side3250 = side3250,
                    scanlineId3250 = "H$scanIdx3250",
                    cluster3250 = leftInner3250,
                    axis3250 = axis3250,
                    filPtsLocal3250 = filPtsLocal3250,
                    useDistPx3250 = useDistPx3250,
                    weakDistPx3250 = weakDistPx3250
                )
                sectorScanlines3250 += lateralSector3250(side3250, left3250 = true)
            }
            if (rightInner3250 != null) {
                if (side3250.uppercase(Locale.US) == "OI") temporalHits3250 += rightInner3250.p3250 else nasalHits3250 += rightInner3250.p3250
                polyIdsTouched3250 += rightInner3250.polyIds3250
                sectorAuthorities3250 += buildSectorAuthorities3250(
                    side3250 = side3250,
                    scanlineId3250 = "H$scanIdx3250",
                    cluster3250 = rightInner3250,
                    axis3250 = axis3250,
                    filPtsLocal3250 = filPtsLocal3250,
                    useDistPx3250 = useDistPx3250,
                    weakDistPx3250 = weakDistPx3250
                )
                sectorScanlines3250 += lateralSector3250(side3250, left3250 = false)
            }
            val nasalX3250 = when (side3250.uppercase(Locale.US)) {
                "OI" -> leftInner3250?.p3250?.x
                else -> rightInner3250?.p3250?.x
            }
            val temporalX3250 = when (side3250.uppercase(Locale.US)) {
                "OI" -> rightInner3250?.p3250?.x
                else -> leftInner3250?.p3250?.x
            }
            val nasalPolyIds3250 = when (side3250.uppercase(Locale.US)) {
                "OI" -> leftInner3250?.polyIds3250
                else -> rightInner3250?.polyIds3250
            } ?: emptySet()
            val temporalPolyIds3250 = when (side3250.uppercase(Locale.US)) {
                "OI" -> rightInner3250?.polyIds3250
                else -> leftInner3250?.polyIds3250
            } ?: emptySet()
            val width3250 = if (nasalX3250 != null && temporalX3250 != null) abs(temporalX3250 - nasalX3250) else Float.NaN
            val accepted3250 = width3250.isFinite() && width3250 > filHboxPx3250 * 0.45f && width3250 < filHboxPx3250 * 1.35f
            if (accepted3250) {
                widthSamples3250 += WidthSample3250(
                    y3250 = y3250,
                    nasalX3250 = nasalX3250!!,
                    temporalX3250 = temporalX3250!!,
                    width3250 = width3250,
                    nasalPolyIds3250 = nasalPolyIds3250,
                    temporalPolyIds3250 = temporalPolyIds3250
                )
            }
            Log.d(
                TAG,
                "SEED_INNER_WIDTH_SCAN3250[$side3250] yScan=${fmt13250(y3250)} nasalX=${fmt13250(nasalX3250)} " +
                    "temporalX=${fmt13250(temporalX3250)} widthPx=${fmt13250(width3250)} accepted=$accepted3250 " +
                    "rejectReason=${if (accepted3250) "ok" else "missing_pair_or_absurd_width"}"
            )
        }

        xScans3250.forEachIndexed { scanIdx3250, x3250 ->
            val col3250 = guidePolys3250.flatMap { intersectPolyAtX3250(it.id3250, it.poly3250.pointsLocal, x3250) }
            firstInnerClusterHit3250(col3250.filter { it.p3250.y < axis3250.center3250.y }.sortedBy { abs(it.p3250.y - axis3250.center3250.y) }, "VERTICAL_X", sameRailClusterGapPx3250)?.let {
                topHits3250 += it.p3250
                polyIdsTouched3250 += it.polyIds3250
                sectorAuthorities3250 += buildSectorAuthorities3250(
                    side3250 = side3250,
                    scanlineId3250 = "V$scanIdx3250",
                    cluster3250 = it,
                    axis3250 = axis3250,
                    filPtsLocal3250 = filPtsLocal3250,
                    useDistPx3250 = useDistPx3250,
                    weakDistPx3250 = weakDistPx3250
                )
                sectorScanlines3250 += "top"
            }
            firstInnerClusterHit3250(col3250.filter { it.p3250.y >= axis3250.center3250.y }.sortedBy { abs(it.p3250.y - axis3250.center3250.y) }, "VERTICAL_X", sameRailClusterGapPx3250)?.let {
                bottomHits3250 += it.p3250
                polyIdsTouched3250 += it.polyIds3250
                sectorAuthorities3250 += buildSectorAuthorities3250(
                    side3250 = side3250,
                    scanlineId3250 = "V$scanIdx3250",
                    cluster3250 = it,
                    axis3250 = axis3250,
                    filPtsLocal3250 = filPtsLocal3250,
                    useDistPx3250 = useDistPx3250,
                    weakDistPx3250 = weakDistPx3250
                )
                sectorScanlines3250 += "bottom"
            }
        }

        val filteredWidths3250 = robustWidthSamples3250(widthSamples3250)
        val innerWidthPx3250 = median3250(filteredWidths3250.map { it.width3250 })
        val centerX3250 = median3250(filteredWidths3250.map { (it.nasalX3250 + it.temporalX3250) * 0.5f })
        val yRef3250 = median3250(filteredWidths3250.map { it.y3250 })
        val pxmm3250 = if (innerWidthPx3250.isFinite() && filHboxInnerMm3250 > 1f) innerWidthPx3250 / filHboxInnerMm3250 else Float.NaN
        val allInnerHits3250 = nasalHits3250 + temporalHits3250 + bottomHits3250 + topHits3250
        val dyInfo3250 = computeDy3250(topHits3250, bottomHits3250, filPtsLocal3250, axis3250)
        val centerY3250 = seedCenter3250.y + dyInfo3250.dy3250
        val supportSectors3250 = sectorScanlines3250.toSet()
        val rotAllowed3250 = supportSectors3250.size >= 2
        Log.d(
            TAG,
            "SEED_INNER_Y_ADJUST3250[$side3250] dy=${fmt13250(dyInfo3250.dy3250)} dySource=${dyInfo3250.source3250} " +
                "hitsUsed=${dyInfo3250.hitsUsed3250} medianGapBefore=${fmt13250(dyInfo3250.medianBefore3250)} " +
                "medianGapAfter=${fmt13250(dyInfo3250.medianAfter3250)}"
        )
        Log.d(
            TAG,
            "SEED_INNER_ROT_ADJUST3250[$side3250] rotDeg=0.0 rotAllowed=$rotAllowed3250 " +
                "sectorsSupporting=${supportSectors3250.joinToString("|")} reason=${if (rotAllowed3250) "locked_zero_initial_scanline_authority" else "insufficient_sectors_rot_locked"}"
        )
        val valid3250 = filteredWidths3250.size >= 2 &&
            pxmm3250.isFinite() &&
            centerX3250.isFinite() &&
            allInnerHits3250.size >= 4
        val reason3250 = when {
            valid3250 -> "ok"
            filteredWidths3250.size < 2 -> "insufficient_nasal_temporal_width_scanlines"
            allInnerHits3250.size < 4 -> "insufficient_inner_hits"
            else -> "invalid_pxmm_or_center"
        }
        val widthPairs3250 = filteredWidths3250.map {
            SeedInnerWidthPair3250(
                yScan3250 = it.y3250,
                nasalX3250 = it.nasalX3250,
                temporalX3250 = it.temporalX3250,
                widthPx3250 = it.width3250,
                nasalPolyIds3250 = it.nasalPolyIds3250,
                temporalPolyIds3250 = it.temporalPolyIds3250
            )
        }
        val segmentResult3250 = buildInnerEvidenceSegments3250(
            side3250 = side3250,
            rawPolys3250 = rawPolys3250,
            authorities3250 = sectorAuthorities3250,
            filPtsLocal3250 = filPtsLocal3250,
            pxPerMm3250 = pxmm3250,
            filHboxPx3250 = filHboxPx3250,
            axis3250 = axis3250
        )
        val sectorAuthoritiesWithSegments3250 = sectorAuthorities3250.map { auth3250 ->
            val ref3250 = segmentResult3250.refs3250.firstOrNull {
                it.sourcePolyId3250 == auth3250.sourcePolyId3250 &&
                    it.sector453250 == auth3250.sector453250 &&
                    it.decision3250 == "USE"
            }
            auth3250.copy(segmentRef3250 = ref3250)
        }
        Log.d(
            TAG,
            "SEED_INNER_SCANLINE_AUTHORITY3250[$side3250] valid=$valid3250 reason=$reason3250 inputPolys=${rawPolys3250.size} " +
                "scanlines=${yScans3250.size + xScans3250.size} supportScanlines=${filteredWidths3250.size} supportSectors=${supportSectors3250.joinToString("|")} " +
                "nasalHits=${nasalHits3250.size} temporalHits=${temporalHits3250.size} bottomHits=${bottomHits3250.size} topHits=${topHits3250.size} " +
                "innerWidthPx=${fmt13250(innerWidthPx3250)} pxPerMmInnerGuess=${fmt33250(pxmm3250)} centerX=${fmt13250(centerX3250)} " +
                "centerY=${fmt13250(centerY3250)} yRef=${fmt13250(yRef3250)} polyIdsTouched=${polyIdsTouched3250.sorted().joinToString("|")} " +
                "artificialPolylineFromHits=false innerHitsConvertedToPolyline=false source=inner_scanline_width_seed"
        )
        return SeedInnerAuthority3250(
            valid = valid3250,
            side = side3250,
            centerX = centerX3250,
            centerY = centerY3250,
            innerWidthPx = innerWidthPx3250,
            pxPerMmInnerGuess = pxmm3250,
            nasalInnerX = median3250(nasalHits3250.map { it.x }),
            temporalInnerX = median3250(temporalHits3250.map { it.x }),
            yRef = yRef3250,
            innerHits = allInnerHits3250,
            nasalHits = nasalHits3250,
            temporalHits = temporalHits3250,
            bottomHits = bottomHits3250,
            topHits = topHits3250,
            supportScanlines = filteredWidths3250.size,
            supportSectors = supportSectors3250,
            reason = reason3250,
            widthPairs3250 = widthPairs3250,
            polyIdsTouched3250 = polyIdsTouched3250.toSet(),
            sectorAuthorities3250 = sectorAuthoritiesWithSegments3250,
            segmentRefs3250 = segmentResult3250.refs3250,
            evidencePolys3250 = segmentResult3250.evidencePolys3250,
            dy3250 = dyInfo3250.dy3250,
            dySource3250 = dyInfo3250.source3250,
            rotDeg3250 = 0f,
            rotAllowed3250 = rotAllowed3250
        )
    }

    private data class Axis3250(val r13250: PointF, val r4013250: PointF, val r2013250: PointF, val r6013250: PointF, val center3250: PointF)
    private data class IndexedPoly3250(val id3250: Int, val poly3250: EdgeMapPolylineDebug3250.Polyline3250)
    private data class Hit3250(val polyId3250: Int, val p3250: PointF, val tangent3250: Float, val segmentIndex3250: Int)
    private data class InnerCluster3250(val p3250: PointF, val polyIds3250: Set<Int>, val hits3250: List<Hit3250>)
    private data class WidthSample3250(
        val y3250: Float,
        val nasalX3250: Float,
        val temporalX3250: Float,
        val width3250: Float,
        val nasalPolyIds3250: Set<Int>,
        val temporalPolyIds3250: Set<Int>
    )
    private data class DyInfo3250(val dy3250: Float, val source3250: String, val hitsUsed3250: Int, val medianBefore3250: Float, val medianAfter3250: Float)
    private data class SegmentBuildResult3250(
        val refs3250: List<SeedInnerSegmentRef3250>,
        val evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val rejected3250: Int,
        val merged3250: Int
    )
    private data class SegmentCandidate3250(
        val sourcePolyId3250: Int,
        val sector453250: Int,
        val startIndex3250: Int,
        val endIndex3250: Int,
        val hitCount3250: Int,
        val confidence3250: Float
    )

    private fun firstInnerClusterHit3250(hits3250: List<Hit3250>, scanType3250: String, clusterGap3250: Float): InnerCluster3250? {
        val valid3250 = hits3250.filter { tangentOk3250(it.tangent3250, scanType3250) }
        if (valid3250.isEmpty()) return null
        val clusters3250 = ArrayList<MutableList<Hit3250>>()
        valid3250.forEach { hit3250 ->
            val last3250 = clusters3250.lastOrNull()
            val coord3250 = if (scanType3250 == "HORIZONTAL_Y") hit3250.p3250.x else hit3250.p3250.y
            val lastCoord3250 = last3250?.lastOrNull()?.let { if (scanType3250 == "HORIZONTAL_Y") it.p3250.x else it.p3250.y }
            if (last3250 == null || lastCoord3250 == null || abs(coord3250 - lastCoord3250) > clusterGap3250) {
                clusters3250 += mutableListOf(hit3250)
            } else {
                last3250 += hit3250
            }
        }
        val first3250 = clusters3250.firstOrNull() ?: return null
        return InnerCluster3250(
            p3250 = PointF(median3250(first3250.map { it.p3250.x }), median3250(first3250.map { it.p3250.y })),
            polyIds3250 = first3250.map { it.polyId3250 }.toSet(),
            hits3250 = first3250
        )
    }

    private fun buildSectorAuthorities3250(
        side3250: String,
        scanlineId3250: String,
        cluster3250: InnerCluster3250,
        axis3250: Axis3250,
        filPtsLocal3250: List<PointF>,
        useDistPx3250: Float,
        weakDistPx3250: Float
    ): List<SeedInnerSectorAuthority3250> {
        return cluster3250.hits3250.map { hit3250 ->
            val err3250 = distToPolyline3250(hit3250.p3250, filPtsLocal3250, close3250 = true)
            val confidence3250 = if (err3250.isFinite()) (1f - (err3250 / weakDistPx3250)).coerceIn(0f, 1f) else 0f
            val decision3250 = when {
                !err3250.isFinite() -> "REJECT"
                err3250 <= useDistPx3250 -> "USE"
                err3250 <= weakDistPx3250 -> "WEAK"
                else -> "REJECT"
            }
            SeedInnerSectorAuthority3250(
                sector453250 = sector45ForPoint3250(hit3250.p3250, axis3250.center3250),
                sourcePolyId3250 = hit3250.polyId3250,
                scanlineId3250 = scanlineId3250,
                hitPoint3250 = hit3250.p3250,
                confidence3250 = confidence3250,
                medianErrorToFil3250 = err3250,
                decision3250 = decision3250,
                segmentRef3250 = null
            )
        }
    }

    private fun buildInnerEvidenceSegments3250(
        side3250: String,
        rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        authorities3250: List<SeedInnerSectorAuthority3250>,
        filPtsLocal3250: List<PointF>,
        pxPerMm3250: Float,
        filHboxPx3250: Float,
        axis3250: Axis3250
    ): SegmentBuildResult3250 {
        val useAuthorities3250 = authorities3250.filter { it.decision3250 == "USE" }
        val windowPx3250 = if (pxPerMm3250.isFinite() && pxPerMm3250 > 0.1f) {
            (pxPerMm3250 * 12f).coerceIn(35f, 80f)
        } else {
            52f
        }
        val candidates3250 = ArrayList<SegmentCandidate3250>()
        useAuthorities3250.forEach { auth3250 ->
            val poly3250 = rawPolys3250.getOrNull(auth3250.sourcePolyId3250)
            val pts3250 = poly3250?.pointsLocal ?: emptyList()
            val nearestIdx3250 = nearestPointIndex3250(pts3250, auth3250.hitPoint3250)
            if (nearestIdx3250 < 0) return@forEach
            val range3250 = segmentRangeAroundIndex3250(pts3250, nearestIdx3250, windowPx3250 * 0.5f)
            candidates3250 += SegmentCandidate3250(
                sourcePolyId3250 = auth3250.sourcePolyId3250,
                sector453250 = auth3250.sector453250,
                startIndex3250 = range3250.first,
                endIndex3250 = range3250.second,
                hitCount3250 = 1,
                confidence3250 = auth3250.confidence3250
            )
        }
        val mergedCandidates3250 = mergeSegmentCandidates3250(
            candidates3250 = candidates3250,
            rawPolys3250 = rawPolys3250
        )
        val refs3250 = ArrayList<SeedInnerSegmentRef3250>()
        val evidence3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        var rejected3250 = 0
        mergedCandidates3250.forEachIndexed { segmentId3250, cand3250 ->
            val poly3250 = rawPolys3250.getOrNull(cand3250.sourcePolyId3250)
            val ptsLocal3250 = poly3250?.pointsLocal ?: emptyList()
            val ptsGlobal3250 = poly3250?.pointsGlobal ?: emptyList()
            val start3250 = cand3250.startIndex3250.coerceIn(0, (ptsLocal3250.size - 1).coerceAtLeast(0))
            val end3250 = cand3250.endIndex3250.coerceIn(start3250, (ptsLocal3250.size - 1).coerceAtLeast(start3250))
            val segLocal3250 = if (end3250 >= start3250 && ptsLocal3250.isNotEmpty()) ptsLocal3250.subList(start3250, end3250 + 1) else emptyList()
            val segGlobal3250 = if (ptsGlobal3250.size == ptsLocal3250.size && end3250 >= start3250 && ptsGlobal3250.isNotEmpty()) {
                ptsGlobal3250.subList(start3250, end3250 + 1)
            } else {
                segLocal3250
            }
            val arcLen3250 = arcLength3250(segLocal3250)
            val medianErr3250 = median3250(segLocal3250.map { distToPolyline3250(it, filPtsLocal3250, close3250 = true) })
            val sectorOk3250 = sectorConsistency3250(segLocal3250, cand3250.sector453250, axis3250.center3250)
            val errorOk3250 = medianErr3250.isFinite() && medianErr3250 <= max(18f, filHboxPx3250 * 0.085f)
            val enough3250 = segLocal3250.size >= 4 && arcLen3250 >= 8f
            val decision3250 = if (enough3250 && sectorOk3250 && errorOk3250) "USE" else "REJECT"
            val rejectReason3250 = when {
                decision3250 == "USE" -> "ok"
                !enough3250 -> "segment_too_short"
                !sectorOk3250 -> "segment_crosses_sector"
                !errorOk3250 -> "segment_far_from_fil"
                else -> "segment_rejected"
            }
            val ref3250 = SeedInnerSegmentRef3250(
                segmentId3250 = segmentId3250,
                sourcePolyId3250 = cand3250.sourcePolyId3250,
                startIndex3250 = start3250,
                endIndex3250 = end3250,
                sector453250 = cand3250.sector453250,
                hitCount3250 = cand3250.hitCount3250,
                confidence3250 = cand3250.confidence3250,
                medianErrorToFil3250 = medianErr3250,
                decision3250 = decision3250,
                rejectReason3250 = rejectReason3250,
                sourceWasFullOriginal3250 = false
            )
            refs3250 += ref3250
            Log.d(
                TAG,
                "SEED_INNER_SEGMENT3250[$side3250] segmentId=$segmentId3250 sourcePolyId=${cand3250.sourcePolyId3250} " +
                    "sector45=${cand3250.sector453250} startIndex=$start3250 endIndex=$end3250 pointCount=${segLocal3250.size} " +
                    "arcLen=${fmt13250(arcLen3250)} hitCount=${cand3250.hitCount3250} medianErrorToFil=${fmt13250(medianErr3250)} " +
                    "confidence=${fmt33250(cand3250.confidence3250)} decision=$decision3250 rejectReason=$rejectReason3250"
            )
            if (decision3250 == "USE") {
                toPolyline3250(segLocal3250, segGlobal3250)?.let { evidence3250 += it }
            } else {
                rejected3250++
            }
        }
        Log.d(
            TAG,
            "SEED_INNER_SEGMENT_SUMMARY3250[$side3250] innerHits=${authorities3250.size} " +
                "sourcePolyIds=${useAuthorities3250.map { it.sourcePolyId3250 }.toSet().sorted().joinToString("|")} " +
                "segmentsBuilt=${mergedCandidates3250.size} segmentsMerged=${(candidates3250.size - mergedCandidates3250.size).coerceAtLeast(0)} " +
                "segmentsRejected=$rejected3250 officialEvidencePolys=${evidence3250.size} " +
                "evidenceSource=original_segments_from_inner_hit_polyIds fullPolyPassedCount=0 syntheticCount=0"
        )
        return SegmentBuildResult3250(
            refs3250 = refs3250,
            evidencePolys3250 = evidence3250,
            rejected3250 = rejected3250,
            merged3250 = (candidates3250.size - mergedCandidates3250.size).coerceAtLeast(0)
        )
    }

    private fun robustWidthSamples3250(samples3250: List<WidthSample3250>): List<WidthSample3250> {
        if (samples3250.size < 3) return samples3250
        val med3250 = median3250(samples3250.map { it.width3250 })
        val mad3250 = median3250(samples3250.map { abs(it.width3250 - med3250) }).coerceAtLeast(3f)
        return samples3250.filter { abs(it.width3250 - med3250) <= mad3250 * 2.5f }
    }

    private fun mergeSegmentCandidates3250(
        candidates3250: List<SegmentCandidate3250>,
        rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>
    ): List<SegmentCandidate3250> {
        if (candidates3250.isEmpty()) return emptyList()
        val out3250 = ArrayList<SegmentCandidate3250>()
        candidates3250
            .sortedWith(compareBy<SegmentCandidate3250> { it.sourcePolyId3250 }.thenBy { it.sector453250 }.thenBy { it.startIndex3250 })
            .forEach { cand3250 ->
                val last3250 = out3250.lastOrNull()
                if (last3250 != null &&
                    last3250.sourcePolyId3250 == cand3250.sourcePolyId3250 &&
                    last3250.sector453250 == cand3250.sector453250
                ) {
                    val overlaps3250 = cand3250.startIndex3250 <= last3250.endIndex3250
                    val gapPx3250 = if (!overlaps3250) {
                        val pts3250 = rawPolys3250.getOrNull(cand3250.sourcePolyId3250)?.pointsLocal ?: emptyList()
                        polylineGapPx3250(pts3250, last3250.endIndex3250, cand3250.startIndex3250)
                    } else {
                        0f
                    }
                    if (overlaps3250 || gapPx3250 <= SAME_POLY_SEGMENT_MERGE_GAP_PX_3250) {
                        out3250[out3250.lastIndex] = last3250.copy(
                            endIndex3250 = max(last3250.endIndex3250, cand3250.endIndex3250),
                            hitCount3250 = last3250.hitCount3250 + cand3250.hitCount3250,
                            confidence3250 = max(last3250.confidence3250, cand3250.confidence3250)
                        )
                    } else {
                        out3250 += cand3250
                    }
                } else {
                    out3250 += cand3250
                }
            }
        return out3250
    }

    private fun polylineGapPx3250(pts3250: List<PointF>, endIndex3250: Int, nextStartIndex3250: Int): Float {
        if (pts3250.size < 2) return Float.POSITIVE_INFINITY
        val a3250 = endIndex3250.coerceIn(0, pts3250.lastIndex)
        val b3250 = nextStartIndex3250.coerceIn(0, pts3250.lastIndex)
        if (b3250 <= a3250) return 0f
        var gap3250 = 0f
        for (i3250 in (a3250 + 1)..b3250) {
            gap3250 += hypot(pts3250[i3250].x - pts3250[i3250 - 1].x, pts3250[i3250].y - pts3250[i3250 - 1].y)
            if (gap3250 > SAME_POLY_SEGMENT_MERGE_GAP_PX_3250) return gap3250
        }
        return gap3250
    }

    private fun nearestPointIndex3250(pts3250: List<PointF>, p3250: PointF): Int {
        if (pts3250.isEmpty()) return -1
        var bestIdx3250 = 0
        var bestDist3250 = Float.POSITIVE_INFINITY
        pts3250.forEachIndexed { idx3250, q3250 ->
            val d3250 = hypot(q3250.x - p3250.x, q3250.y - p3250.y)
            if (d3250 < bestDist3250) {
                bestDist3250 = d3250
                bestIdx3250 = idx3250
            }
        }
        return bestIdx3250
    }

    private fun segmentRangeAroundIndex3250(pts3250: List<PointF>, centerIdx3250: Int, halfLenPx3250: Float): Pair<Int, Int> {
        if (pts3250.isEmpty()) return 0 to -1
        var start3250 = centerIdx3250.coerceIn(0, pts3250.lastIndex)
        var backLen3250 = 0f
        while (start3250 > 0 && backLen3250 < halfLenPx3250) {
            backLen3250 += hypot(pts3250[start3250].x - pts3250[start3250 - 1].x, pts3250[start3250].y - pts3250[start3250 - 1].y)
            start3250--
        }
        var end3250 = centerIdx3250.coerceIn(0, pts3250.lastIndex)
        var fwdLen3250 = 0f
        while (end3250 < pts3250.lastIndex && fwdLen3250 < halfLenPx3250) {
            fwdLen3250 += hypot(pts3250[end3250 + 1].x - pts3250[end3250].x, pts3250[end3250 + 1].y - pts3250[end3250].y)
            end3250++
        }
        return start3250 to end3250
    }

    private fun sectorConsistency3250(pts3250: List<PointF>, sector453250: Int, center3250: PointF): Boolean {
        if (pts3250.isEmpty()) return false
        val ok3250 = pts3250.count { p3250 ->
            val s3250 = sector45ForPoint3250(p3250, center3250)
            val diff3250 = min(abs(s3250 - sector453250), 8 - abs(s3250 - sector453250))
            diff3250 <= 1
        }
        return ok3250.toFloat() / pts3250.size.toFloat() >= 0.55f
    }

    private fun sector45ForPoint3250(p3250: PointF, center3250: PointF): Int {
        val deg3250 = positiveDeg3250(Math.toDegrees(atan2((p3250.y - center3250.y).toDouble(), (p3250.x - center3250.x).toDouble())).toFloat())
        return ((deg3250 / 45f).roundToInt()).floorMod3250(8)
    }

    private fun arcLength3250(pts3250: List<PointF>): Float {
        var len3250 = 0f
        for (i3250 in 1 until pts3250.size) {
            len3250 += hypot(pts3250[i3250].x - pts3250[i3250 - 1].x, pts3250[i3250].y - pts3250[i3250 - 1].y)
        }
        return len3250
    }

    private fun toPolyline3250(local3250: List<PointF>, global3250: List<PointF>): EdgeMapPolylineDebug3250.Polyline3250? {
        if (local3250.size < 2) return null
        val minX3250 = local3250.minOf { it.x }.roundToInt()
        val minY3250 = local3250.minOf { it.y }.roundToInt()
        val maxX3250 = local3250.maxOf { it.x }.roundToInt()
        val maxY3250 = local3250.maxOf { it.y }.roundToInt()
        val globalOut3250 = if (global3250.size == local3250.size) global3250 else local3250
        return EdgeMapPolylineDebug3250.Polyline3250(
            pointsLocal = local3250.toList(),
            pointsGlobal = globalOut3250.toList(),
            areaPx = 0.0,
            perimeterPx = arcLength3250(local3250).toDouble(),
            bboxLocal = Rect(minX3250, minY3250, (maxX3250 - minX3250).coerceAtLeast(1), (maxY3250 - minY3250).coerceAtLeast(1)),
            pointCount = local3250.size
        )
    }

    private fun computeDy3250(top3250: List<PointF>, bottom3250: List<PointF>, filPts3250: List<PointF>, axis3250: Axis3250): DyInfo3250 {
        val source3250 = when {
            bottom3250.isNotEmpty() && top3250.isNotEmpty() -> "BOTTOM_TOP_HITS"
            bottom3250.isNotEmpty() -> "BOTTOM_ONLY"
            top3250.isNotEmpty() -> "TOP_ONLY"
            else -> "NO_ARC_Y_SUPPORT"
        }
        val hits3250 = when (source3250) {
            "BOTTOM_TOP_HITS" -> bottom3250 + top3250
            "BOTTOM_ONLY" -> bottom3250
            "TOP_ONLY" -> top3250
            else -> emptyList()
        }
        val gaps3250 = hits3250.mapNotNull { p3250 ->
            val intersections3250 = intersectFilAtX3250(filPts3250, p3250.x)
            val expected3250 = intersections3250.filter {
                if (p3250.y >= axis3250.center3250.y) it.y >= axis3250.center3250.y else it.y < axis3250.center3250.y
            }.minByOrNull { abs(it.y - axis3250.center3250.y) }
            expected3250?.let { p3250.y - it.y }
        }
        val dy3250 = if (gaps3250.isNotEmpty()) median3250(gaps3250) else 0f
        val after3250 = gaps3250.map { it - dy3250 }
        return DyInfo3250(dy3250, source3250, gaps3250.size, median3250(gaps3250.map { abs(it) }), median3250(after3250.map { abs(it) }))
    }

    private fun buildAxis3250(filPts3250: List<PointF>, seedCenter3250: PointF): Axis3250 {
        fun atAngle3250(targetDeg3250: Float, fallbackIndex3250: Int): PointF =
            filPts3250.minByOrNull { p3250 ->
                val deg3250 = positiveDeg3250(Math.toDegrees(atan2((p3250.y - seedCenter3250.y).toDouble(), (p3250.x - seedCenter3250.x).toDouble())).toFloat())
                angleDiff3603250(deg3250, targetDeg3250)
            } ?: filPts3250.getOrNull(fallbackIndex3250.coerceIn(0, (filPts3250.size - 1).coerceAtLeast(0))) ?: seedCenter3250
        val r13250 = atAngle3250(0f, 0)
        val r2013250 = atAngle3250(90f, 200)
        val r4013250 = atAngle3250(180f, 400)
        val r6013250 = atAngle3250(270f, 600)
        return Axis3250(r13250, r4013250, r2013250, r6013250, PointF((r13250.x + r4013250.x) * 0.5f, (r2013250.y + r6013250.y) * 0.5f))
    }

    private fun intersectPolyAtY3250(polyId3250: Int, pts3250: List<PointF>, y3250: Float): List<Hit3250> {
        val out3250 = ArrayList<Hit3250>()
        for (i3250 in 1 until pts3250.size) {
            val a3250 = pts3250[i3250 - 1]
            val b3250 = pts3250[i3250]
            if (y3250 < min(a3250.y, b3250.y) || y3250 > max(a3250.y, b3250.y) || abs(b3250.y - a3250.y) < 0.001f) continue
            val t3250 = ((y3250 - a3250.y) / (b3250.y - a3250.y)).coerceIn(0f, 1f)
            out3250 += Hit3250(polyId3250, PointF(a3250.x + (b3250.x - a3250.x) * t3250, y3250), tangentDeg3250(a3250, b3250), i3250)
        }
        return out3250
    }

    private fun intersectPolyAtX3250(polyId3250: Int, pts3250: List<PointF>, x3250: Float): List<Hit3250> {
        val out3250 = ArrayList<Hit3250>()
        for (i3250 in 1 until pts3250.size) {
            val a3250 = pts3250[i3250 - 1]
            val b3250 = pts3250[i3250]
            if (x3250 < min(a3250.x, b3250.x) || x3250 > max(a3250.x, b3250.x) || abs(b3250.x - a3250.x) < 0.001f) continue
            val t3250 = ((x3250 - a3250.x) / (b3250.x - a3250.x)).coerceIn(0f, 1f)
            out3250 += Hit3250(polyId3250, PointF(x3250, a3250.y + (b3250.y - a3250.y) * t3250), tangentDeg3250(a3250, b3250), i3250)
        }
        return out3250
    }

    private fun intersectFilAtX3250(filPts3250: List<PointF>, x3250: Float): List<PointF> {
        val out3250 = ArrayList<PointF>()
        for (i3250 in filPts3250.indices) {
            val a3250 = filPts3250[i3250]
            val b3250 = filPts3250[(i3250 + 1) % filPts3250.size]
            if (x3250 < min(a3250.x, b3250.x) || x3250 > max(a3250.x, b3250.x) || abs(b3250.x - a3250.x) < 0.001f) continue
            val t3250 = ((x3250 - a3250.x) / (b3250.x - a3250.x)).coerceIn(0f, 1f)
            out3250 += PointF(x3250, a3250.y + (b3250.y - a3250.y) * t3250)
        }
        return out3250
    }

    private fun tangentOk3250(tangent3250: Float, scanType3250: String): Boolean =
        if (scanType3250 == "HORIZONTAL_Y") angleDiff1803250(tangent3250, 90f) <= 55f else min(angleDiff1803250(tangent3250, 0f), angleDiff1803250(tangent3250, 180f)) <= 55f

    private fun nearGuide3250(p3250: PointF, guide3250: SemanticSeedGuide3250, tolPx3250: Int): Boolean {
        val x03250 = (p3250.x.roundToInt() - tolPx3250).coerceAtLeast(0)
        val x13250 = (p3250.x.roundToInt() + tolPx3250).coerceAtMost(guide3250.w3250 - 1)
        val y03250 = (p3250.y.roundToInt() - tolPx3250).coerceAtLeast(0)
        val y13250 = (p3250.y.roundToInt() + tolPx3250).coerceAtMost(guide3250.h3250 - 1)
        for (y3250 in y03250..y13250) {
            val row3250 = y3250 * guide3250.w3250
            for (x3250 in x03250..x13250) {
                val idx3250 = row3250 + x3250
                if (isOn3250(guide3250.eyeglassProtectU83250, idx3250) || isOn3250(guide3250.eyeglassBoundaryU83250, idx3250) || isOn3250(guide3250.eyeglassBandU83250, idx3250)) return true
            }
        }
        return false
    }

    private fun isOn3250(mask3250: ByteArray, idx3250: Int): Boolean = idx3250 in mask3250.indices && (mask3250[idx3250].toInt() and 0xFF) > 0
    private fun lateralSector3250(side3250: String, left3250: Boolean): String = when (side3250.uppercase(Locale.US)) {
        "OD" -> if (left3250) "temporal" else "nasal"
        "OI" -> if (left3250) "nasal" else "temporal"
        else -> if (left3250) "left_lateral" else "right_lateral"
    }
    private fun scanValues3250(min3250: Float, max3250: Float, count3250: Int): List<Float> {
        if (!min3250.isFinite() || !max3250.isFinite() || max3250 <= min3250) return emptyList()
        val pad3250 = (max3250 - min3250) * 0.16f
        val a3250 = min3250 + pad3250
        val b3250 = max3250 - pad3250
        return (0 until count3250).map { a3250 + (b3250 - a3250) * (it.toFloat() / (count3250 - 1).toFloat()) }
    }
    private fun distToPolyline3250(p3250: PointF, pts3250: List<PointF>, close3250: Boolean): Float {
        if (pts3250.size < 2) return Float.NaN
        var best3250 = Float.POSITIVE_INFINITY
        for (i3250 in 1 until pts3250.size) best3250 = min(best3250, distToSegment3250(p3250, pts3250[i3250 - 1], pts3250[i3250]))
        if (close3250) best3250 = min(best3250, distToSegment3250(p3250, pts3250.last(), pts3250.first()))
        return best3250
    }
    private fun distToSegment3250(p3250: PointF, a3250: PointF, b3250: PointF): Float {
        val vx3250 = b3250.x - a3250.x
        val vy3250 = b3250.y - a3250.y
        val len23250 = vx3250 * vx3250 + vy3250 * vy3250
        if (len23250 <= 0.0001f) return hypot(p3250.x - a3250.x, p3250.y - a3250.y)
        val t3250 = (((p3250.x - a3250.x) * vx3250 + (p3250.y - a3250.y) * vy3250) / len23250).coerceIn(0f, 1f)
        return hypot(p3250.x - (a3250.x + vx3250 * t3250), p3250.y - (a3250.y + vy3250 * t3250))
    }
    private fun tangentDeg3250(a3250: PointF, b3250: PointF): Float = positiveDeg1803250(Math.toDegrees(atan2((b3250.y - a3250.y).toDouble(), (b3250.x - a3250.x).toDouble())).toFloat())
    private fun median3250(values3250: List<Float>): Float {
        val finite3250 = values3250.filter { it.isFinite() }.sorted()
        if (finite3250.isEmpty()) return Float.NaN
        return finite3250[((finite3250.size - 1) * 0.5f).roundToInt().coerceIn(0, finite3250.lastIndex)]
    }
    private fun positiveDeg3250(deg3250: Float): Float { var out3250 = deg3250 % 360f; if (out3250 < 0f) out3250 += 360f; return out3250 }
    private fun positiveDeg1803250(deg3250: Float): Float { var out3250 = deg3250 % 180f; if (out3250 < 0f) out3250 += 180f; return out3250 }
    private fun angleDiff3603250(a3250: Float, b3250: Float): Float { val d3250 = abs(positiveDeg3250(a3250) - positiveDeg3250(b3250)) % 360f; return min(d3250, 360f - d3250) }
    private fun angleDiff1803250(a3250: Float, b3250: Float): Float { if (!a3250.isFinite() || !b3250.isFinite()) return Float.NaN; val d3250 = abs(positiveDeg1803250(a3250) - positiveDeg1803250(b3250)) % 180f; return min(d3250, 180f - d3250) }
    private fun fmt13250(v3250: Float?): String = if (v3250 == null || !v3250.isFinite()) "NaN" else String.format(Locale.US, "%.1f", v3250)
    private fun fmt33250(v3250: Float?): String = if (v3250 == null || !v3250.isFinite()) "NaN" else String.format(Locale.US, "%.3f", v3250)
    private fun Int.floorMod3250(mod3250: Int): Int = ((this % mod3250) + mod3250) % mod3250
}
