package com.dg.precaldnp.facepipeline.seed

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.util.Log
import androidx.core.graphics.createBitmap
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250
import org.opencv.core.Rect
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Radial first/second reader 3250.
 *
 * Contrato:
 * - No clasifica aro.
 * - No usa proposal.
 * - No usa grid.
 * - No vuelve a filtrar hard/soft/periocular.
 * - Lee polilíneas ya limpias.
 * - Devuelve first / second por rayo + orientación local del segmento.
 *
 * El resolver posterior decide qué first/second forman el agujero.
 */
object IrisRadialHole3250 {

    private const val TAG = "IrisRadialHole3250"

    private data class RadialPolylineSegment3250(
        val a3250: PointF,
        val b3250: PointF,
        val polyIndex3250: Int,
        val segIndex3250: Int
    )

    private data class RayPolyHit3250(
        val p3250: PointF,
        val r3250: Float,
        val seg3250: RadialPolylineSegment3250,
        val tangentDeg3250: Float,
        val orientation3250: OrientationAudit3250
    )

    private data class RayScanResult3250(
        val hits3250: List<RayPolyHit3250>
    )

    data class RadialRay3250(
        val angleDeg3250: Float,
        val rayZone3250: String,

        val firstHit3250: PointF?,
        val secondHit3250: PointF?,
        val allHits3250: List<PointF>,

        val firstDistPx3250: Float,
        val secondDistPx3250: Float,
        val gapFirstSecondPx3250: Float,

        val firstTangentDeg3250: Float,
        val firstOrientation3250: String,
        val firstHScore3250: Float,
        val firstVScore3250: Float,

        val secondTangentDeg3250: Float,
        val secondOrientation3250: String,
        val secondHScore3250: Float,
        val secondVScore3250: Float,

        val firstUsed3250: Boolean,
        val reason3250: String
    )

    data class OrientationCounts3250(
        val vertical3250: Int,
        val horizontal3250: Int,
        val diagonal3250: Int,
        val unknown3250: Int
    )

    data class RadialFirstSecondResult3250(
        val rays3250: List<RadialRay3250>,

        val firstPts3250: List<PointF>,
        val secondPts3250: List<PointF>,

        val firstVerticalPts3250: List<PointF>,
        val firstHorizontalPts3250: List<PointF>,
        val firstDiagonalPts3250: List<PointF>,

        val secondVerticalPts3250: List<PointF>,
        val secondHorizontalPts3250: List<PointF>,
        val secondDiagonalPts3250: List<PointF>,

        val firstFragments3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val secondFragments3250: List<EdgeMapPolylineDebug3250.Polyline3250>,

        val firstVerticalFragments3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val firstHorizontalFragments3250: List<EdgeMapPolylineDebug3250.Polyline3250>,

        val trackPts3250: List<PointF>,
        val trackCoverage3250: Float,

        val firstOrientationCounts3250: OrientationCounts3250,
        val secondOrientationCounts3250: OrientationCounts3250,

        val sourcePolys3250: Int,
        val sourcePts3250: Int,
        val raysWithFirst3250: Int,
        val raysWithSecond3250: Int,

        val reason3250: String,
        val dumpName3250: String?
    )

    data class Input3250(
        val ctx3250: Context?,
        val side3250: String,
        val roiW3250: Int,
        val roiH3250: Int,
        val grayRoiU83250: ByteArray,
        val edgeU83250: ByteArray,

        /**
         * Entrada oficial de radial.
         * Deben ser polilíneas ya limpias por edge/periocular/hard/soft.
         */
        val radialSourcePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),

        /**
         * Campos transicionales.
         * En este contrato quedan ignorados: radial no vuelve a filtrar.
         */
        val radialSourceMaskU83250: ByteArray? = null,
        val edgeFallbackAllowed3250: Boolean = false,
        val hardEyeMaskU83250: ByteArray? = null,
        val softEyeMaskU83250: ByteArray? = null,

        val pupilLocal3250: PointF?,

        /**
         * FIL guía visual / orientación futura.
         * No decide first/second ni valida estructura.
         */
        val filSeedPtsLocal3250: List<PointF> = emptyList(),

        /**
         * Sólo tolerancias geométricas aproximadas.
         * No es escala oficial.
         */
        val pxPerMmSeed3250: Float = Float.NaN,
        val hboxMm3250: Float = Float.NaN,
        val vboxMm3250: Float = Float.NaN,

        val debugDump3250: Boolean,
        val dumpName3250: String
    )

    private data class OrientationAudit3250(
        val label3250: String,
        val hScore3250: Float,
        val vScore3250: Float
    )

    fun run3250(input3250: Input3250): RadialFirstSecondResult3250 {
        val invalid3250 = invalidReason3250(input3250)
        if (invalid3250 != null) {
            val result3250 = emptyResult3250(
                reason3250 = invalid3250,
                dumpName3250 = input3250.dumpName3250
            )
            logSummary3250(input3250.side3250, result3250)
            return result3250
        }

        if (
            input3250.radialSourceMaskU83250 != null ||
            input3250.hardEyeMaskU83250 != null ||
            input3250.softEyeMaskU83250 != null ||
            input3250.edgeFallbackAllowed3250
        ) {
            Log.d(
                TAG,
                "IRIS_RADIAL_INPUT_IGNORED_FILTERS3250[${input3250.side3250}] " +
                        "radialMask=${input3250.radialSourceMaskU83250 != null} " +
                        "hardMask=${input3250.hardEyeMaskU83250 != null} " +
                        "softMask=${input3250.softEyeMaskU83250 != null} " +
                        "edgeFallbackAllowed=${input3250.edgeFallbackAllowed3250} " +
                        "contract=filters_already_applied_before_radial"
            )
        }

        val sourcePolys3250 = input3250.radialSourcePolys3250
        val radialSegments3250 =
            buildRadialPolylineSegments3250(sourcePolys3250)

        Log.d(
            TAG,
            "IRIS_RADIAL_SOURCE3250[${input3250.side3250}] " +
                    "source=official_edge_polys_first_second " +
                    "polys=${sourcePolys3250.size} " +
                    "pts=${sourcePolys3250.sumOf { it.pointsLocal.size }} " +
                    "segments=${radialSegments3250.size} " +
                    "proposal=false grid=false scanner=false"
        )

        val pupil3250 = input3250.pupilLocal3250!!
        val pxmm3250 = resolvePxMm3250(input3250)
        val rayCount3250 = 180
        val minStartR3250 = max(5f, pxmm3250 * 0.65f)
        val minSecondGap3250 = max(4f, pxmm3250 * 0.55f)
        val rMax3250 =
            maxDistanceToRoiEdge3250(
                p3250 = pupil3250,
                w3250 = input3250.roiW3250,
                h3250 = input3250.roiH3250
            )

        val rays3250 = ArrayList<RadialRay3250>(rayCount3250)

        for (i3250 in 0 until rayCount3250) {
            val angleRad3250 =
                (-PI + (2.0 * PI * i3250 / rayCount3250)).toFloat()

            val dx3250 = cos(angleRad3250)
            val dy3250 = sin(angleRad3250)

            val scan3250 =
                scanRay3250(
                    pupil3250 = pupil3250,
                    dirX3250 = dx3250,
                    dirY3250 = dy3250,
                    minStartR3250 = minStartR3250,
                    rMax3250 = rMax3250,
                    roiW3250 = input3250.roiW3250,
                    roiH3250 = input3250.roiH3250,
                    radialSegments3250 = radialSegments3250
                )

            val first3250 = scan3250.hits3250.firstOrNull()
            val second3250 =
                first3250?.let { f3250 ->
                    scan3250.hits3250.firstOrNull { h3250 ->
                        h3250.r3250 >= f3250.r3250 + minSecondGap3250
                    }
                }

            val firstDist3250 = first3250?.r3250 ?: Float.NaN
            val secondDist3250 = second3250?.r3250 ?: Float.NaN
            val gap3250 =
                if (firstDist3250.isFinite() && secondDist3250.isFinite()) {
                    secondDist3250 - firstDist3250
                } else {
                    Float.NaN
                }

            val rayZone3250 =
                rayZone3250(dx3250 = dx3250, dy3250 = dy3250)

            val reason3250 =
                when {
                    first3250 == null -> "no_first"
                    second3250 == null -> "first_only"
                    else -> "first_second"
                }

            rays3250 += RadialRay3250(
                angleDeg3250 = Math.toDegrees(angleRad3250.toDouble()).toFloat(),
                rayZone3250 = rayZone3250,

                firstHit3250 = first3250?.p3250,
                secondHit3250 = second3250?.p3250,
                allHits3250 = scan3250.hits3250.map { it.p3250 },

                firstDistPx3250 = firstDist3250,
                secondDistPx3250 = secondDist3250,
                gapFirstSecondPx3250 = gap3250,

                firstTangentDeg3250 = first3250?.tangentDeg3250 ?: Float.NaN,
                firstOrientation3250 = first3250?.orientation3250?.label3250 ?: "UNKNOWN",
                firstHScore3250 = first3250?.orientation3250?.hScore3250 ?: 0f,
                firstVScore3250 = first3250?.orientation3250?.vScore3250 ?: 0f,

                secondTangentDeg3250 = second3250?.tangentDeg3250 ?: Float.NaN,
                secondOrientation3250 = second3250?.orientation3250?.label3250 ?: "UNKNOWN",
                secondHScore3250 = second3250?.orientation3250?.hScore3250 ?: 0f,
                secondVScore3250 = second3250?.orientation3250?.vScore3250 ?: 0f,

                firstUsed3250 = first3250 != null,
                reason3250 = reason3250
            )
        }

        val firstPts3250 =
            rays3250.mapNotNull { it.firstHit3250 }

        val secondPts3250 =
            rays3250.mapNotNull { it.secondHit3250 }

        val firstVerticalPts3250 =
            rays3250.filter { it.firstOrientation3250 == "VERTICAL" }.mapNotNull { it.firstHit3250 }

        val firstHorizontalPts3250 =
            rays3250.filter { it.firstOrientation3250 == "HORIZONTAL" }.mapNotNull { it.firstHit3250 }

        val firstDiagonalPts3250 =
            rays3250.filter { it.firstOrientation3250 == "DIAGONAL" }.mapNotNull { it.firstHit3250 }

        val secondVerticalPts3250 =
            rays3250.filter { it.secondOrientation3250 == "VERTICAL" }.mapNotNull { it.secondHit3250 }

        val secondHorizontalPts3250 =
            rays3250.filter { it.secondOrientation3250 == "HORIZONTAL" }.mapNotNull { it.secondHit3250 }

        val secondDiagonalPts3250 =
            rays3250.filter { it.secondOrientation3250 == "DIAGONAL" }.mapNotNull { it.secondHit3250 }

        val trackPts3250 =
            buildSimpleTrackPts3250(
                rays3250 = rays3250,
                pxmm3250 = pxmm3250
            )

        val firstFragments3250 =
            buildFragments3250(
                rays3250 = rays3250,
                point3250 = { it.firstHit3250 },
                use3250 = { it.firstUsed3250 }
            )

        val secondFragments3250 =
            buildFragments3250(
                rays3250 = rays3250,
                point3250 = { it.secondHit3250 },
                use3250 = { it.secondHit3250 != null }
            )

        val firstVerticalFragments3250 =
            buildFragments3250(
                rays3250 = rays3250,
                point3250 = { it.firstHit3250 },
                use3250 = { it.firstHit3250 != null && it.firstOrientation3250 == "VERTICAL" }
            )

        val firstHorizontalFragments3250 =
            buildFragments3250(
                rays3250 = rays3250,
                point3250 = { it.firstHit3250 },
                use3250 = { it.firstHit3250 != null && it.firstOrientation3250 == "HORIZONTAL" }
            )

        val result3250 =
            RadialFirstSecondResult3250(
                rays3250 = rays3250,

                firstPts3250 = firstPts3250,
                secondPts3250 = secondPts3250,

                firstVerticalPts3250 = firstVerticalPts3250,
                firstHorizontalPts3250 = firstHorizontalPts3250,
                firstDiagonalPts3250 = firstDiagonalPts3250,

                secondVerticalPts3250 = secondVerticalPts3250,
                secondHorizontalPts3250 = secondHorizontalPts3250,
                secondDiagonalPts3250 = secondDiagonalPts3250,

                firstFragments3250 = firstFragments3250,
                secondFragments3250 = secondFragments3250,

                firstVerticalFragments3250 = firstVerticalFragments3250,
                firstHorizontalFragments3250 = firstHorizontalFragments3250,

                trackPts3250 = trackPts3250,
                trackCoverage3250 =
                    trackPts3250.size.toFloat() / max(1, rays3250.size).toFloat(),

                firstOrientationCounts3250 = orientationCounts3250(
                    rays3250.map { it.firstOrientation3250 }
                ),
                secondOrientationCounts3250 = orientationCounts3250(
                    rays3250.map { it.secondOrientation3250 }
                ),

                sourcePolys3250 = sourcePolys3250.size,
                sourcePts3250 = sourcePolys3250.sumOf { it.pointsLocal.size },
                raysWithFirst3250 = rays3250.count { it.firstHit3250 != null },
                raysWithSecond3250 = rays3250.count { it.secondHit3250 != null },

                reason3250 =
                    if (firstPts3250.isNotEmpty()) {
                        "ok_first_second_radial_read"
                    } else {
                        "no_first_hits"
                    },
                dumpName3250 = input3250.dumpName3250
            )

        val dumpUri3250 =
            if (input3250.debugDump3250 && input3250.ctx3250 != null) {
                dump3250(
                    input3250 = input3250,
                    result3250 = result3250,
                    name3250 = input3250.dumpName3250
                )
            } else {
                null
            }

        val finalResult3250 =
            result3250.copy(
                dumpName3250 = dumpUri3250 ?: input3250.dumpName3250
            )

        logSummary3250(input3250.side3250, finalResult3250)

        return finalResult3250
    }

    private fun invalidReason3250(input3250: Input3250): String? {
        val n3250 = input3250.roiW3250 * input3250.roiH3250

        return when {
            input3250.roiW3250 <= 4 || input3250.roiH3250 <= 4 -> "invalid_roi"
            input3250.grayRoiU83250.size < n3250 -> "invalid_gray"
            input3250.edgeU83250.size < n3250 -> "invalid_edge"
            input3250.pupilLocal3250 == null -> "no_pupil"
            !input3250.pupilLocal3250.x.isFinite() ||
                    !input3250.pupilLocal3250.y.isFinite() -> "invalid_pupil"
            input3250.radialSourcePolys3250.isEmpty() -> "no_source_polys"
            else -> null
        }
    }

    private fun emptyResult3250(
        reason3250: String,
        dumpName3250: String?
    ): RadialFirstSecondResult3250 =
        RadialFirstSecondResult3250(
            rays3250 = emptyList(),

            firstPts3250 = emptyList(),
            secondPts3250 = emptyList(),

            firstVerticalPts3250 = emptyList(),
            firstHorizontalPts3250 = emptyList(),
            firstDiagonalPts3250 = emptyList(),

            secondVerticalPts3250 = emptyList(),
            secondHorizontalPts3250 = emptyList(),
            secondDiagonalPts3250 = emptyList(),

            firstFragments3250 = emptyList(),
            secondFragments3250 = emptyList(),

            firstVerticalFragments3250 = emptyList(),
            firstHorizontalFragments3250 = emptyList(),

            trackPts3250 = emptyList(),
            trackCoverage3250 = 0f,

            firstOrientationCounts3250 = OrientationCounts3250(0, 0, 0, 0),
            secondOrientationCounts3250 = OrientationCounts3250(0, 0, 0, 0),

            sourcePolys3250 = 0,
            sourcePts3250 = 0,
            raysWithFirst3250 = 0,
            raysWithSecond3250 = 0,

            reason3250 = reason3250,
            dumpName3250 = dumpName3250
        )

    private fun buildRadialPolylineSegments3250(
        polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>
    ): List<RadialPolylineSegment3250> {
        val out3250 = ArrayList<RadialPolylineSegment3250>()

        polys3250.forEachIndexed { polyIndex3250, poly3250 ->
            val pts3250 = poly3250.pointsLocal
            if (pts3250.size < 2) return@forEachIndexed

            for (i3250 in 1 until pts3250.size) {
                val a3250 = pts3250[i3250 - 1]
                val b3250 = pts3250[i3250]

                if (
                    a3250.x.isFinite() &&
                    a3250.y.isFinite() &&
                    b3250.x.isFinite() &&
                    b3250.y.isFinite()
                ) {
                    out3250 += RadialPolylineSegment3250(
                        a3250 = a3250,
                        b3250 = b3250,
                        polyIndex3250 = polyIndex3250,
                        segIndex3250 = i3250 - 1
                    )
                }
            }
        }

        return out3250
    }

    private fun scanRay3250(
        pupil3250: PointF,
        dirX3250: Float,
        dirY3250: Float,
        minStartR3250: Float,
        rMax3250: Float,
        roiW3250: Int,
        roiH3250: Int,
        radialSegments3250: List<RadialPolylineSegment3250>
    ): RayScanResult3250 {
        val hits3250 = ArrayList<RayPolyHit3250>()

        for (seg3250 in radialSegments3250) {
            val p3250 =
                intersectRaySegment3250(
                    origin3250 = pupil3250,
                    dirX3250 = dirX3250,
                    dirY3250 = dirY3250,
                    a3250 = seg3250.a3250,
                    b3250 = seg3250.b3250
                ) ?: continue

            if (!inside3250(p3250, roiW3250, roiH3250)) continue

            val rHit3250 = dist3250(pupil3250, p3250)

            if (!rHit3250.isFinite()) continue
            if (rHit3250 < minStartR3250) continue
            if (rHit3250 > rMax3250) continue

            if (hits3250.any { abs(it.r3250 - rHit3250) < 0.75f }) continue

            val tangent3250 =
                segmentAngleDeg3250(
                    a3250 = seg3250.a3250,
                    b3250 = seg3250.b3250
                )

            hits3250 += RayPolyHit3250(
                p3250 = p3250,
                r3250 = rHit3250,
                seg3250 = seg3250,
                tangentDeg3250 = tangent3250,
                orientation3250 = orientationAudit3250(tangent3250)
            )
        }

        return RayScanResult3250(
            hits3250 = hits3250.sortedBy { it.r3250 }
        )
    }

    private fun intersectRaySegment3250(
        origin3250: PointF,
        dirX3250: Float,
        dirY3250: Float,
        a3250: PointF,
        b3250: PointF
    ): PointF? {
        val sx3250 = b3250.x - a3250.x
        val sy3250 = b3250.y - a3250.y

        val qx3250 = a3250.x - origin3250.x
        val qy3250 = a3250.y - origin3250.y

        val det3250 =
            cross3250(
                ax3250 = dirX3250,
                ay3250 = dirY3250,
                bx3250 = sx3250,
                by3250 = sy3250
            )

        if (abs(det3250) < 1e-4f) return null

        val t3250 =
            cross3250(
                ax3250 = qx3250,
                ay3250 = qy3250,
                bx3250 = sx3250,
                by3250 = sy3250
            ) / det3250

        val u3250 =
            cross3250(
                ax3250 = qx3250,
                ay3250 = qy3250,
                bx3250 = dirX3250,
                by3250 = dirY3250
            ) / det3250

        if (t3250 < 0f) return null
        if (u3250 < 0f || u3250 > 1f) return null

        return PointF(
            origin3250.x + dirX3250 * t3250,
            origin3250.y + dirY3250 * t3250
        )
    }

    private fun orientationAudit3250(
        tangentDeg3250: Float
    ): OrientationAudit3250 {
        if (!tangentDeg3250.isFinite()) {
            return OrientationAudit3250("UNKNOWN", 0f, 0f)
        }

        var a3250 = abs(tangentDeg3250 % 180f)
        if (a3250 < 0f) a3250 += 180f

        val horizontalDelta3250 =
            min(abs(a3250 - 0f), abs(a3250 - 180f))

        val verticalDelta3250 =
            abs(a3250 - 90f)

        val horizontalScore3250 =
            (1f - horizontalDelta3250 / 45f).coerceIn(0f, 1f)

        val verticalScore3250 =
            (1f - verticalDelta3250 / 45f).coerceIn(0f, 1f)

        val label3250 =
            when {
                verticalScore3250 >= 0.65f &&
                        verticalScore3250 > horizontalScore3250 -> "VERTICAL"

                horizontalScore3250 >= 0.65f &&
                        horizontalScore3250 > verticalScore3250 -> "HORIZONTAL"

                else -> "DIAGONAL"
            }

        return OrientationAudit3250(
            label3250 = label3250,
            hScore3250 = horizontalScore3250,
            vScore3250 = verticalScore3250
        )
    }

    private fun rayZone3250(
        dx3250: Float,
        dy3250: Float
    ): String {
        return when {
            abs(dx3250) >= abs(dy3250) * 1.35f ->
                if (dx3250 >= 0f) "RIGHT" else "LEFT"

            abs(dy3250) >= abs(dx3250) * 1.35f ->
                if (dy3250 >= 0f) "BOTTOM" else "TOP"

            else -> "DIAGONAL"
        }
    }

    private fun orientationCounts3250(
        labels3250: List<String>
    ): OrientationCounts3250 =
        OrientationCounts3250(
            vertical3250 = labels3250.count { it == "VERTICAL" },
            horizontal3250 = labels3250.count { it == "HORIZONTAL" },
            diagonal3250 = labels3250.count { it == "DIAGONAL" },
            unknown3250 = labels3250.count { it == "UNKNOWN" }
        )

    private fun buildSimpleTrackPts3250(
        rays3250: List<RadialRay3250>,
        pxmm3250: Float
    ): List<PointF> {
        val maxJumpPx3250 = max(18f, pxmm3250 * 4.0f)

        var best3250 = emptyList<PointF>()
        var current3250 = ArrayList<PointF>()

        fun flush3250() {
            if (current3250.size > best3250.size) {
                best3250 = current3250.toList()
            }
            current3250 = ArrayList()
        }

        var prev3250: PointF? = null

        for (ray3250 in rays3250) {
            val p3250 = ray3250.firstHit3250

            if (p3250 == null) {
                flush3250()
                prev3250 = null
                continue
            }

            val okJump3250 =
                prev3250?.let { dist3250(it, p3250) <= maxJumpPx3250 } ?: true

            if (!okJump3250) {
                flush3250()
            }

            current3250 += p3250
            prev3250 = p3250
        }

        flush3250()

        return best3250
    }

    private fun buildFragments3250(
        rays3250: List<RadialRay3250>,
        point3250: (RadialRay3250) -> PointF?,
        use3250: (RadialRay3250) -> Boolean
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {
        val fragments3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        var current3250 = ArrayList<PointF>()

        fun flush3250() {
            if (current3250.size >= 2) {
                fragments3250 += polylineFromPts3250(current3250)
            }
            current3250 = ArrayList()
        }

        for (ray3250 in rays3250) {
            val p3250 = point3250(ray3250)

            if (use3250(ray3250) && p3250 != null) {
                current3250 += p3250
            } else {
                flush3250()
            }
        }

        flush3250()

        return fragments3250
    }

    private fun polylineFromPts3250(
        pts3250: List<PointF>
    ): EdgeMapPolylineDebug3250.Polyline3250 {
        val box3250 = bboxOf3250(pts3250) ?: RectF()
        var per3250 = 0.0

        for (i3250 in 1 until pts3250.size) {
            per3250 += dist3250(pts3250[i3250 - 1], pts3250[i3250]).toDouble()
        }

        return EdgeMapPolylineDebug3250.Polyline3250(
            pointsLocal = pts3250.toList(),
            pointsGlobal = pts3250.toList(),
            areaPx = 0.0,
            perimeterPx = per3250,
            bboxLocal = Rect(
                box3250.left.roundToInt(),
                box3250.top.roundToInt(),
                max(1, box3250.width().roundToInt()),
                max(1, box3250.height().roundToInt())
            ),
            pointCount = pts3250.size
        )
    }

    private fun dump3250(
        input3250: Input3250,
        result3250: RadialFirstSecondResult3250,
        name3250: String
    ): String? {
        val ctx3250 = input3250.ctx3250 ?: return null
        if (input3250.roiW3250 <= 0 || input3250.roiH3250 <= 0) return null

        val bmp3250 =
            createBitmap(input3250.roiW3250, input3250.roiH3250)

        val canvas3250 =
            Canvas(bmp3250)

        val pixels3250 =
            IntArray(input3250.roiW3250 * input3250.roiH3250)

        for (i3250 in pixels3250.indices) {
            val g3250 =
                if (i3250 in input3250.grayRoiU83250.indices) {
                    input3250.grayRoiU83250[i3250].toInt() and 0xFF
                } else {
                    0
                }

            pixels3250[i3250] = Color.rgb(g3250, g3250, g3250)
        }

        bmp3250.setPixels(
            pixels3250,
            0,
            input3250.roiW3250,
            0,
            0,
            input3250.roiW3250,
            input3250.roiH3250
        )

        val pRay3250 = stroke3250(Color.argb(55, 0, 255, 180), 0.8f)
        val pFilGuide3250 = stroke3250(Color.rgb(0, 120, 255), 2.0f)
        val pSourcePoly3250 = stroke3250(Color.argb(120, 0, 255, 0), 1.0f)
        val pAllHit3250 = fill3250(Color.argb(105, 180, 180, 180))
        val pFirstVertical3250 = fill3250(Color.rgb(255, 0, 255))
        val pFirstHorizontal3250 = fill3250(Color.rgb(0, 255, 255))
        val pFirstDiagonal3250 = fill3250(Color.rgb(255, 80, 40))
        val pSecond3250 = fill3250(Color.rgb(255, 220, 0))
        val pTrack3250 = stroke3250(Color.WHITE, 1.4f)
        val pPupil3250 = stroke3250(Color.CYAN, 2.0f)

        val pText3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = max(12f, min(input3250.roiW3250, input3250.roiH3250) / 32f)
                style = Paint.Style.FILL
            }

        val pupil3250 = input3250.pupilLocal3250

        if (pupil3250 != null) {
            result3250.rays3250
                .filterIndexed { idx3250, _ -> idx3250 % 4 == 0 }
                .forEach { ray3250 ->
                    val end3250 =
                        ray3250.firstHit3250
                            ?: pointOnRay3250(
                                origin3250 = pupil3250,
                                dx3250 = cos(Math.toRadians(ray3250.angleDeg3250.toDouble()).toFloat()),
                                dy3250 = sin(Math.toRadians(ray3250.angleDeg3250.toDouble()).toFloat()),
                                r3250 = max(input3250.roiW3250, input3250.roiH3250).toFloat()
                            )

                    canvas3250.drawLine(
                        pupil3250.x,
                        pupil3250.y,
                        end3250.x,
                        end3250.y,
                        pRay3250
                    )
                }

            canvas3250.drawCircle(pupil3250.x, pupil3250.y, 5f, pPupil3250)
            canvas3250.drawCircle(pupil3250.x, pupil3250.y, 2.5f, fill3250(Color.CYAN))
        }

        for (poly3250 in input3250.radialSourcePolys3250) {
            drawPath3250(
                canvas3250 = canvas3250,
                pts3250 = poly3250.pointsLocal,
                paint3250 = pSourcePoly3250,
                close3250 = false
            )
        }

        if (input3250.filSeedPtsLocal3250.size >= 2) {
            drawPath3250(
                canvas3250 = canvas3250,
                pts3250 = input3250.filSeedPtsLocal3250,
                paint3250 = pFilGuide3250,
                close3250 = true
            )
        }

        result3250.rays3250.forEach { ray3250 ->
            ray3250.allHits3250.forEach { p3250 ->
                canvas3250.drawCircle(p3250.x, p3250.y, 1.15f, pAllHit3250)
            }
        }

        result3250.rays3250.forEach { ray3250 ->
            ray3250.secondHit3250?.let { p3250 ->
                canvas3250.drawCircle(p3250.x, p3250.y, 2.25f, pSecond3250)
            }

            ray3250.firstHit3250?.let { p3250 ->
                val paint3250 =
                    when (ray3250.firstOrientation3250) {
                        "VERTICAL" -> pFirstVertical3250
                        "HORIZONTAL" -> pFirstHorizontal3250
                        else -> pFirstDiagonal3250
                    }

                canvas3250.drawCircle(p3250.x, p3250.y, 2.45f, paint3250)
            }
        }

        drawPath3250(
            canvas3250 = canvas3250,
            pts3250 = result3250.trackPts3250,
            paint3250 = pTrack3250,
            close3250 = false
        )

        val summary3250 =
            listOf(
                "IRIS_RADIAL_FIRST_SECOND ${input3250.side3250}",
                "first=${result3250.firstPts3250.size} second=${result3250.secondPts3250.size} rays=${result3250.rays3250.size}",
                "first V=${result3250.firstOrientationCounts3250.vertical3250} H=${result3250.firstOrientationCounts3250.horizontal3250} D=${result3250.firstOrientationCounts3250.diagonal3250} U=${result3250.firstOrientationCounts3250.unknown3250}",
                "second V=${result3250.secondOrientationCounts3250.vertical3250} H=${result3250.secondOrientationCounts3250.horizontal3250} D=${result3250.secondOrientationCounts3250.diagonal3250} U=${result3250.secondOrientationCounts3250.unknown3250}",
                "sourcePolys=${result3250.sourcePolys3250} sourcePts=${result3250.sourcePts3250}",
                "trackPts=${result3250.trackPts3250.size} trackCov=${fmt33250(result3250.trackCoverage3250)}",
                "reason=${result3250.reason3250}",
                "colors: firstV=magenta firstH=cyan firstD=orange second=yellow all=gray"
            )

        var y3250 = 18f

        for (line3250 in summary3250) {
            canvas3250.drawText(line3250, 8f, y3250, pText3250)
            y3250 += pText3250.textSize + 2f
        }

        val uri3250 =
            EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(
                ctx3250,
                bmp3250,
                name3250
            )

        Log.d(
            TAG,
            "IRIS_RADIAL_FIRST_SECOND_DUMP3250[${input3250.side3250}] " +
                    "name=$name3250 uri=$uri3250"
        )

        return uri3250
    }

    private fun logSummary3250(
        side3250: String,
        result3250: RadialFirstSecondResult3250
    ) {
        Log.d(
            TAG,
            "IRIS_RADIAL_FIRST_SECOND3250[$side3250] " +
                    "rays=${result3250.rays3250.size} " +
                    "first=${result3250.firstPts3250.size} " +
                    "second=${result3250.secondPts3250.size} " +
                    "firstV=${result3250.firstVerticalPts3250.size} " +
                    "firstH=${result3250.firstHorizontalPts3250.size} " +
                    "firstD=${result3250.firstDiagonalPts3250.size} " +
                    "secondV=${result3250.secondVerticalPts3250.size} " +
                    "secondH=${result3250.secondHorizontalPts3250.size} " +
                    "secondD=${result3250.secondDiagonalPts3250.size} " +
                    "trackPts=${result3250.trackPts3250.size} " +
                    "trackCoverage=${fmt33250(result3250.trackCoverage3250)} " +
                    "sourcePolys=${result3250.sourcePolys3250} " +
                    "sourcePts=${result3250.sourcePts3250} " +
                    "reason=${result3250.reason3250} " +
                    "dumpName=${result3250.dumpName3250}"
        )
    }

    private fun pointOnRay3250(
        origin3250: PointF,
        dx3250: Float,
        dy3250: Float,
        r3250: Float
    ): PointF =
        PointF(
            origin3250.x + dx3250 * r3250,
            origin3250.y + dy3250 * r3250
        )

    private fun maxDistanceToRoiEdge3250(
        p3250: PointF,
        w3250: Int,
        h3250: Int
    ): Float =
        max(
            max(p3250.x, w3250 - p3250.x),
            max(p3250.y, h3250 - p3250.y)
        ) * 1.45f

    private fun inside3250(
        p3250: PointF,
        w3250: Int,
        h3250: Int
    ): Boolean =
        p3250.x >= 0f &&
                p3250.y >= 0f &&
                p3250.x < w3250 &&
                p3250.y < h3250

    private fun segmentAngleDeg3250(
        a3250: PointF,
        b3250: PointF
    ): Float {
        return Math.toDegrees(
            atan2(
                (b3250.y - a3250.y).toDouble(),
                (b3250.x - a3250.x).toDouble()
            )
        ).toFloat()
    }

    private fun bboxOf3250(
        points3250: List<PointF>
    ): RectF? {
        if (points3250.isEmpty()) return null

        var minX3250 = Float.POSITIVE_INFINITY
        var minY3250 = Float.POSITIVE_INFINITY
        var maxX3250 = Float.NEGATIVE_INFINITY
        var maxY3250 = Float.NEGATIVE_INFINITY

        for (p3250 in points3250) {
            if (!p3250.x.isFinite() || !p3250.y.isFinite()) continue

            if (p3250.x < minX3250) minX3250 = p3250.x
            if (p3250.y < minY3250) minY3250 = p3250.y
            if (p3250.x > maxX3250) maxX3250 = p3250.x
            if (p3250.y > maxY3250) maxY3250 = p3250.y
        }

        if (
            !minX3250.isFinite() ||
            !minY3250.isFinite() ||
            !maxX3250.isFinite() ||
            !maxY3250.isFinite()
        ) {
            return null
        }

        if (maxX3250 - minX3250 < 1f || maxY3250 - minY3250 < 1f) {
            return null
        }

        return RectF(minX3250, minY3250, maxX3250, maxY3250)
    }

    private fun resolvePxMm3250(
        input3250: Input3250
    ): Float {
        input3250.pxPerMmSeed3250
            .takeIf { it.isFinite() && it > 1e-3f }
            ?.let { return it }

        val filBox3250 = bboxOf3250(input3250.filSeedPtsLocal3250)
        val wPx3250 = filBox3250?.width()?.coerceAtLeast(1f) ?: Float.NaN
        val hMm3250 =
            input3250.hboxMm3250
                .takeIf { it.isFinite() && it > 1f }
                ?: 55f

        val pxmm3250 = wPx3250 / hMm3250

        return if (pxmm3250.isFinite() && pxmm3250 > 1e-3f) {
            pxmm3250
        } else {
            5f
        }
    }

    private fun cross3250(
        ax3250: Float,
        ay3250: Float,
        bx3250: Float,
        by3250: Float
    ): Float =
        ax3250 * by3250 - ay3250 * bx3250

    private fun dist3250(
        a3250: PointF,
        b3250: PointF
    ): Float =
        hypot(a3250.x - b3250.x, a3250.y - b3250.y)

    private fun stroke3250(
        color3250: Int,
        width3250: Float
    ): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = color3250
            style = Paint.Style.STROKE
            strokeWidth = width3250
        }

    private fun fill3250(
        color3250: Int
    ): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = color3250
            style = Paint.Style.FILL
        }

    private fun drawPath3250(
        canvas3250: Canvas,
        pts3250: List<PointF>,
        paint3250: Paint,
        close3250: Boolean
    ) {
        if (pts3250.size < 2) return

        for (i3250 in 1 until pts3250.size) {
            canvas3250.drawLine(
                pts3250[i3250 - 1].x,
                pts3250[i3250 - 1].y,
                pts3250[i3250].x,
                pts3250[i3250].y,
                paint3250
            )
        }

        if (close3250 && pts3250.size > 2) {
            canvas3250.drawLine(
                pts3250.last().x,
                pts3250.last().y,
                pts3250.first().x,
                pts3250.first().y,
                paint3250
            )
        }
    }

    private fun fmt33250(v3250: Float?): String =
        if (v3250 != null && v3250.isFinite()) {
            String.format(Locale.US, "%.3f", v3250)
        } else {
            "NaN"
        }
}

