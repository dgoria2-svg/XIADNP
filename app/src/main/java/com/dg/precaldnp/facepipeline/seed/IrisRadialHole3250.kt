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
 * Radial first/second + multihit reader 3250.
 *
 * Contrato:
 * - No clasifica aro.
 * - No usa proposal.
 * - No usa grid.
 * - No vuelve a filtrar hard/soft/periocular.
 * - Lee polilíneas ya limpias.
 * - Conserva hasta cuatro capas físicamente separadas por rayo.
 * - Mantiene first / second por compatibilidad con los consumidores actuales.
 * - Transporta para cada hit rango, polilínea, segmento, distancia y tangente.
 *
 * El resolver posterior decide qué combinación de hits forma el agujero.
 */
object IrisRadialHole3250 {

    private const val TAG = "IrisRadialHole3250"
    private const val RADIAL_NEIGHBOR_WIN_3250 = 3
    private const val RADIAL_MIN_NEIGHBOR_SUPPORT_3250 = 1
    private const val RADIAL_MIN_ACCEPTED_HITS_PER_POLY_3250 = 2

    private const val RADIAL_MAX_SPATIAL_JUMP_MM_3250 = 1.50f
    private const val RADIAL_MAX_RADIAL_JUMP_MM_3250 = 1.20f
    private const val RADIAL_MAX_TANGENT_DELTA_DEG_3250 = 30f
    private const val RADIAL_RAY_COUNT_3250 = 800
    private const val RADIAL_MAX_LAYER_HITS_PER_RAY_3250 = 4



    private data class RadialPolylineSegment3250(
        val a3250: PointF,
        val b3250: PointF,
        val polyIndex3250: Int,
        val segIndex3250: Int,
        val precalEvidence3250: com.dg.precaldnp.vision.PrecalGuidedEvidence3250.SegmentEvidence3250? = null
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

    data class RadialHit3250(
        /** Rango físico dentro del rayo: 1 = capa más cercana al origen del barrido. */
        val hitRank3250: Int,
        val contactLocal3250: PointF,
        val sourcePolyIndex3250: Int,
        val sourceSegIndex3250: Int,
        val distPx3250: Float,
        val tangentDeg3250: Float,
        val orientation3250: String,
        val hScore3250: Float,
        val vScore3250: Float,
        val precalEvidence3250: com.dg.precaldnp.vision.PrecalGuidedEvidence3250.SegmentEvidence3250? = null
    )

    data class RadialRay3250(
        val angleDeg3250: Float,
        val rayZone3250: String,

        val firstHit3250: PointF?,
        val secondHit3250: PointF?,
        val allHits3250: List<PointF>,

        val firstPolyIndex3250: Int = -1,
        val firstSegIndex3250: Int = -1,
        val secondPolyIndex3250: Int = -1,
        val secondSegIndex3250: Int = -1,
        val allHitPolyIndices3250: List<Int> = emptyList(),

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

        /**
         * Ya no significa "hay first-hit".
         * Ahora significa "first-hit aceptado por continuidad física".
         */
        val firstUsed3250: Boolean,
        val firstUseReason3250: String = "raw_unvalidated",

        /**
         * Motivo bruto del scan: no_first / first_only / first_second.
         */
        val reason3250: String,

        /**
         * Capas físicamente separadas del rayo, ordenadas desde el origen del barrido.
         *
         * No son todos los cruces crudos del edgeMap: una pared gruesa puede
         * cortar varios segmentos casi en el mismo radio. Esos duplicados se
         * colapsan antes de asignar hitRank.
         */
        val rankedHits3250: List<RadialHit3250> = emptyList()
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
        val dumpName3250: String?,

        /**
         * Vista rica/trazable de los contactos radiales.
         *
         * Etapa 1:
         * - No reemplaza firstPts/secondPts.
         * - No reemplaza firstFragments/secondFragments.
         * - No alimenta Scanner/DebugPiece/PieceInHole todavía.
         * - Sólo transporta metadata ya disponible en RadialRay3250.
         */
        val contacts3250: List<RadialContact3250> = emptyList(),
        val firstContacts3250: List<RadialContact3250> = emptyList(),
        val secondContacts3250: List<RadialContact3250> = emptyList(),

        /**
         * Vista multihit completa para el selector posterior.
         * Incluye FIRST..FOURTH sin convertirlos todavía en autoridad.
         */
        val multiHitContacts3250: List<RadialContact3250> = emptyList(),

        /**
         * Etapa 2-prep:
         * - Fragmentos recortados con trazabilidad a la polilínea original.
         * - No reemplazan firstFragments/secondFragments todavía.
         * - El contrato futuro del Scanner es:
         *   indexedFragment = prior / zona
         *   sourcePolysFull = autoridad geométrica completa
         */
        val sourcePolysFull3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
        val firstIndexedFragments3250: List<RadialIndexedFragment3250> = emptyList(),
        val secondIndexedFragments3250: List<RadialIndexedFragment3250> = emptyList(),
        val firstVerticalIndexedFragments3250: List<RadialIndexedFragment3250> = emptyList(),
        val firstHorizontalIndexedFragments3250: List<RadialIndexedFragment3250> = emptyList(),
        val firstDiagonalIndexedFragments3250: List<RadialIndexedFragment3250> = emptyList()
    )

    class Input3250(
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
    enum class RadialContactType3250 {
        FIRST,
        SECOND,
        THIRD,
        FOURTH
    }

    data class RadialContact3250(
        val type3250: RadialContactType3250,
        val hitRank3250: Int,
        val contactLocal3250: PointF,
        val rayIndex3250: Int,
        val thetaDeg3250: Float,
        val rayZone3250: String,
        val sourcePolyIndex3250: Int,
        val sourceSegIndex3250: Int,
        val distPx3250: Float,
        val tangentDeg3250: Float,
        val orientation3250: String,
        val hScore3250: Float,
        val vScore3250: Float,
        val accepted3250: Boolean,
        val reason3250: String,
        val precalEvidence3250: com.dg.precaldnp.vision.PrecalGuidedEvidence3250.SegmentEvidence3250? = null
    )

    data class RadialIndexedFragment3250(
        val type3250: RadialContactType3250,
        val pointsLocal3250: List<PointF>,

        /** Índice dentro de input.radialSourcePolys3250 / sourcePolysFull3250. */
        val sourcePolyIndex3250: Int,
        val sourceSegIndices3250: List<Int>,
        val rayIndices3250: List<Int>,

        /**
         * Metadata dominante del recorte.
         * El fragmento sigue siendo prior; la poly completa asociada sigue siendo autoridad.
         */
        val orientation3250: String,
        val reason3250: String,
        val accepted3250: Boolean,

        val minX3250: Float,
        val maxX3250: Float,
        val minY3250: Float,
        val maxY3250: Float,

        val visualPolyline3250: EdgeMapPolylineDebug3250.Polyline3250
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
                    "filMm=${input3250.hboxMm3250}x${input3250.vboxMm3250} " +
                    "polys=${sourcePolys3250.size} " +
                    "pts=${sourcePolys3250.sumOf { it.pointsLocal.size }} " +
                    "segments=${radialSegments3250.size} " +
                    "proposal=false grid=false scanner=false"
        )

        val pupil3250 = input3250.pupilLocal3250!!
        val sweepOrigin3250 = resolveSweepOrigin3250(input3250)

        Log.d(
            TAG,
            "IRIS_RADIAL_SWEEP_ORIGIN3250[${input3250.side3250}] " +
                    "pupil=(${fmt33250(pupil3250.x)},${fmt33250(pupil3250.y)}) " +
                    "roiCenterX=${fmt33250(input3250.roiW3250 * 0.5f)} " +
                    "origin=(${fmt33250(sweepOrigin3250.x)},${fmt33250(sweepOrigin3250.y)}) " +
                    "formula=x_mid_pupil_roi_center_y_pupil_line"
        )

        val pxmm3250 = resolvePxMm3250(input3250)
        val rayCount3250 = RADIAL_RAY_COUNT_3250
        val minStartR3250 = max(5f, pxmm3250 * 0.65f)
        val minSecondGap3250 = max(4f, pxmm3250 * 0.55f)
        val rMax3250 =
            maxDistanceToRoiEdge3250(
                p3250 = sweepOrigin3250,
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
                    origin3250 = sweepOrigin3250,
                    dirX3250 = dx3250,
                    dirY3250 = dy3250,
                    minStartR3250 = minStartR3250,
                    rMax3250 = rMax3250,
                    roiW3250 = input3250.roiW3250,
                    roiH3250 = input3250.roiH3250,
                    radialSegments3250 = radialSegments3250
                )

            val layerHits3250 =
                selectSeparatedLayerHits3250(
                    sortedHits3250 = scan3250.hits3250,
                    minLayerGapPx3250 = minSecondGap3250
                )

            val first3250 = layerHits3250.getOrNull(0)
            val second3250 = layerHits3250.getOrNull(1)

            val firstDist3250 =
                first3250?.r3250 ?: Float.NaN

            val secondDist3250 =
                second3250?.r3250 ?: Float.NaN

            val gap3250 =
                if (firstDist3250.isFinite() && secondDist3250.isFinite()) {
                    secondDist3250 - firstDist3250
                } else {
                    Float.NaN
                }

            val rayZone3250 =
                rayZone3250(
                    dx3250 = dx3250,
                    dy3250 = dy3250
                )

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

                firstPolyIndex3250 = first3250?.seg3250?.polyIndex3250 ?: -1,
                firstSegIndex3250 = first3250?.seg3250?.segIndex3250 ?: -1,
                secondPolyIndex3250 = second3250?.seg3250?.polyIndex3250 ?: -1,
                secondSegIndex3250 = second3250?.seg3250?.segIndex3250 ?: -1,
                allHitPolyIndices3250 = scan3250.hits3250.map { it.seg3250.polyIndex3250 },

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

                firstUsed3250 = false,
                firstUseReason3250 = "raw_unvalidated",

                reason3250 = reason3250,

                rankedHits3250 =
                    layerHits3250.mapIndexed { hitIndex3250, hit3250 ->
                        RadialHit3250(
                            hitRank3250 = hitIndex3250 + 1,
                            contactLocal3250 = hit3250.p3250,
                            sourcePolyIndex3250 = hit3250.seg3250.polyIndex3250,
                            sourceSegIndex3250 = hit3250.seg3250.segIndex3250,
                            distPx3250 = hit3250.r3250,
                            tangentDeg3250 = hit3250.tangentDeg3250,
                            orientation3250 = hit3250.orientation3250.label3250,
                            hScore3250 = hit3250.orientation3250.hScore3250,
                            vScore3250 = hit3250.orientation3250.vScore3250,
                            precalEvidence3250 = hit3250.seg3250.precalEvidence3250
                        )
                    }
            )
        }

        val validatedRays3250 =
            validateFirstHitsByContinuityMm3250(
                rays3250 = rays3250,
                pxmm3250 = pxmm3250
            )

        rays3250.clear()
        rays3250.addAll(validatedRays3250)

        Log.d(
            TAG,
            "IRIS_RADIAL_FIRST_VALIDATION3250[${input3250.side3250}] " +
                    "rawFirst=${rays3250.count { it.firstHit3250 != null }} " +
                    "acceptedFirst=${rays3250.count { it.firstUsed3250 }} " +
                    "rejectedFirst=${rays3250.count { it.firstHit3250 != null && !it.firstUsed3250 }} " +
                    "acceptedPolys=${
                        rays3250.filter { it.firstUsed3250 }.map { it.firstPolyIndex3250 }
                            .toSet().size
                    } " +
                    "maxSpatialMm=$RADIAL_MAX_SPATIAL_JUMP_MM_3250 " +
                    "maxRadialMm=$RADIAL_MAX_RADIAL_JUMP_MM_3250 " +
                    "maxTangentDeg=$RADIAL_MAX_TANGENT_DELTA_DEG_3250"
        )

        val radialContactsPack3250 =
            buildRadialContacts3250(rays3250)

        val contacts3250 =
            radialContactsPack3250.first

        val firstContacts3250 =
            radialContactsPack3250.second

        val secondContacts3250 =
            radialContactsPack3250.third

        val multiHitContacts3250 =
            buildMultiHitContacts3250(rays3250)

        Log.d(
            TAG,
            "IRIS_RADIAL_MULTI_HIT3250[${input3250.side3250}] " +
                    "rank1=${multiHitContacts3250.count { it.hitRank3250 == 1 }} " +
                    "rank2=${multiHitContacts3250.count { it.hitRank3250 == 2 }} " +
                    "rank3=${multiHitContacts3250.count { it.hitRank3250 == 3 }} " +
                    "rank4=${multiHitContacts3250.count { it.hitRank3250 == 4 }} " +
                    "raysMulti=${rays3250.count { it.rankedHits3250.size >= 2 }} " +
                    "maxLayers=$RADIAL_MAX_LAYER_HITS_PER_RAY_3250 " +
                    "authority=false"
        )

        val firstPts3250 =
            rays3250
                .filter { it.firstUsed3250 }
                .mapNotNull { it.firstHit3250 }

        val secondPts3250 =
            rays3250.mapNotNull { it.secondHit3250 }

        val firstVerticalPts3250 =
            rays3250
                .filter {
                    it.firstUsed3250 &&
                            it.firstOrientation3250 == "VERTICAL"
                }
                .mapNotNull { it.firstHit3250 }

        val firstHorizontalPts3250 =
            rays3250
                .filter {
                    it.firstUsed3250 &&
                            it.firstOrientation3250 == "HORIZONTAL"
                }
                .mapNotNull { it.firstHit3250 }

        val firstDiagonalPts3250 =
            rays3250
                .filter {
                    it.firstUsed3250 &&
                            it.firstOrientation3250 == "DIAGONAL"
                }
                .mapNotNull { it.firstHit3250 }

        val secondVerticalPts3250 =
            rays3250
                .filter { it.secondOrientation3250 == "VERTICAL" }
                .mapNotNull { it.secondHit3250 }

        val secondHorizontalPts3250 =
            rays3250
                .filter { it.secondOrientation3250 == "HORIZONTAL" }
                .mapNotNull { it.secondHit3250 }

        val secondDiagonalPts3250 =
            rays3250
                .filter { it.secondOrientation3250 == "DIAGONAL" }
                .mapNotNull { it.secondHit3250 }

        val trackPts3250 =
            buildSimpleTrackPts3250(
                rays3250 = rays3250,
                pxmm3250 = pxmm3250
            )

        val firstFragments3250 =
            buildFragments3250(
                rays3250 = rays3250,
                pxmm3250 = pxmm3250,
                point3250 = { it.firstHit3250 },
                use3250 = { it.firstUsed3250 },
                sourcePolyIndex3250 = { it.firstPolyIndex3250 },
                distPx3250 = { it.firstDistPx3250 },
                tangentDeg3250 = { it.firstTangentDeg3250 }
            )

        val secondFragments3250 =
            buildFragments3250(
                rays3250 = rays3250,
                pxmm3250 = pxmm3250,
                point3250 = { it.secondHit3250 },
                use3250 = { it.secondHit3250 != null },
                sourcePolyIndex3250 = { it.secondPolyIndex3250 },
                distPx3250 = { it.secondDistPx3250 },
                tangentDeg3250 = { it.secondTangentDeg3250 }
            )

        val firstVerticalFragments3250 =
            buildFragments3250(
                rays3250 = rays3250,
                pxmm3250 = pxmm3250,
                point3250 = { it.firstHit3250 },
                use3250 = {
                    it.firstUsed3250 &&
                            it.firstOrientation3250 == "VERTICAL"
                },
                sourcePolyIndex3250 = { it.firstPolyIndex3250 },
                distPx3250 = { it.firstDistPx3250 },
                tangentDeg3250 = { it.firstTangentDeg3250 }
            )

        val firstHorizontalFragments3250 =
            buildFragments3250(
                rays3250 = rays3250,
                pxmm3250 = pxmm3250,
                point3250 = { it.firstHit3250 },
                use3250 = {
                    it.firstUsed3250 &&
                            it.firstOrientation3250 == "HORIZONTAL"
                },
                sourcePolyIndex3250 = { it.firstPolyIndex3250 },
                distPx3250 = { it.firstDistPx3250 },
                tangentDeg3250 = { it.firstTangentDeg3250 }
            )

        val firstIndexedFragments3250 =
            buildIndexedFragments3250(
                type3250 = RadialContactType3250.FIRST,
                rays3250 = rays3250,
                pxmm3250 = pxmm3250,
                point3250 = { it.firstHit3250 },
                use3250 = { it.firstUsed3250 },
                sourcePolyIndex3250 = { it.firstPolyIndex3250 },
                sourceSegIndex3250 = { it.firstSegIndex3250 },
                distPx3250 = { it.firstDistPx3250 },
                tangentDeg3250 = { it.firstTangentDeg3250 },
                orientation3250 = { it.firstOrientation3250 },
                reason3250 = { it.firstUseReason3250 }
            )

        val secondIndexedFragments3250 =
            buildIndexedFragments3250(
                type3250 = RadialContactType3250.SECOND,
                rays3250 = rays3250,
                pxmm3250 = pxmm3250,
                point3250 = { it.secondHit3250 },
                use3250 = { it.secondHit3250 != null },
                sourcePolyIndex3250 = { it.secondPolyIndex3250 },
                sourceSegIndex3250 = { it.secondSegIndex3250 },
                distPx3250 = { it.secondDistPx3250 },
                tangentDeg3250 = { it.secondTangentDeg3250 },
                orientation3250 = { it.secondOrientation3250 },
                reason3250 = { it.reason3250 }
            )

        val firstVerticalIndexedFragments3250 =
            buildIndexedFragments3250(
                type3250 = RadialContactType3250.FIRST,
                rays3250 = rays3250,
                pxmm3250 = pxmm3250,
                point3250 = { it.firstHit3250 },
                use3250 = {
                    it.firstUsed3250 &&
                            it.firstOrientation3250 == "VERTICAL"
                },
                sourcePolyIndex3250 = { it.firstPolyIndex3250 },
                sourceSegIndex3250 = { it.firstSegIndex3250 },
                distPx3250 = { it.firstDistPx3250 },
                tangentDeg3250 = { it.firstTangentDeg3250 },
                orientation3250 = { it.firstOrientation3250 },
                reason3250 = { it.firstUseReason3250 }
            )

        val firstHorizontalIndexedFragments3250 =
            buildIndexedFragments3250(
                type3250 = RadialContactType3250.FIRST,
                rays3250 = rays3250,
                pxmm3250 = pxmm3250,
                point3250 = { it.firstHit3250 },
                use3250 = {
                    it.firstUsed3250 &&
                            it.firstOrientation3250 == "HORIZONTAL"
                },
                sourcePolyIndex3250 = { it.firstPolyIndex3250 },
                sourceSegIndex3250 = { it.firstSegIndex3250 },
                distPx3250 = { it.firstDistPx3250 },
                tangentDeg3250 = { it.firstTangentDeg3250 },
                orientation3250 = { it.firstOrientation3250 },
                reason3250 = { it.firstUseReason3250 }
            )

        val firstDiagonalIndexedFragments3250 =
            buildIndexedFragments3250(
                type3250 = RadialContactType3250.FIRST,
                rays3250 = rays3250,
                pxmm3250 = pxmm3250,
                point3250 = { it.firstHit3250 },
                use3250 = {
                    it.firstUsed3250 &&
                            it.firstOrientation3250 == "DIAGONAL"
                },
                sourcePolyIndex3250 = { it.firstPolyIndex3250 },
                sourceSegIndex3250 = { it.firstSegIndex3250 },
                distPx3250 = { it.firstDistPx3250 },
                tangentDeg3250 = { it.firstTangentDeg3250 },
                orientation3250 = { it.firstOrientation3250 },
                reason3250 = { it.firstUseReason3250 }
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

                firstOrientationCounts3250 =
                    orientationCounts3250(
                        rays3250
                            .filter { it.firstUsed3250 }
                            .map { it.firstOrientation3250 }
                    ),

                secondOrientationCounts3250 =
                    orientationCounts3250(
                        rays3250.map { it.secondOrientation3250 }
                    ),
                sourcePolys3250 = sourcePolys3250.size,
                sourcePts3250 = sourcePolys3250.sumOf { it.pointsLocal.size },
                raysWithFirst3250 = rays3250.count { it.firstUsed3250 },
                raysWithSecond3250 = rays3250.count { it.secondHit3250 != null },

                reason3250 =
                    if (firstPts3250.isNotEmpty()) {
                        "ok_first_radial_validated"
                    } else {
                        "no_validated_first_hits"
                    },
                dumpName3250 = input3250.dumpName3250,

                contacts3250 = contacts3250,
                firstContacts3250 = firstContacts3250,
                secondContacts3250 = secondContacts3250,
                multiHitContacts3250 = multiHitContacts3250,

                sourcePolysFull3250 = sourcePolys3250,
                firstIndexedFragments3250 = firstIndexedFragments3250,
                secondIndexedFragments3250 = secondIndexedFragments3250,
                firstVerticalIndexedFragments3250 = firstVerticalIndexedFragments3250,
                firstHorizontalIndexedFragments3250 = firstHorizontalIndexedFragments3250,
                firstDiagonalIndexedFragments3250 = firstDiagonalIndexedFragments3250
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
    private fun buildRadialContacts3250(
        rays3250: List<RadialRay3250>
    ): Triple<List<RadialContact3250>, List<RadialContact3250>, List<RadialContact3250>> {
        val first3250 = ArrayList<RadialContact3250>()
        val second3250 = ArrayList<RadialContact3250>()

        rays3250.forEachIndexed { index3250, ray3250 ->
            ray3250.firstHit3250?.let { p3250 ->
                first3250 += RadialContact3250(
                    type3250 = RadialContactType3250.FIRST,
                    hitRank3250 = 1,
                    contactLocal3250 = p3250,
                    rayIndex3250 = index3250,
                    thetaDeg3250 = ray3250.angleDeg3250,
                    rayZone3250 = ray3250.rayZone3250,
                    sourcePolyIndex3250 = ray3250.firstPolyIndex3250,
                    sourceSegIndex3250 = ray3250.firstSegIndex3250,
                    distPx3250 = ray3250.firstDistPx3250,
                    tangentDeg3250 = ray3250.firstTangentDeg3250,
                    orientation3250 = ray3250.firstOrientation3250,
                    hScore3250 = ray3250.firstHScore3250,
                    vScore3250 = ray3250.firstVScore3250,
                    accepted3250 = ray3250.firstUsed3250,
                    reason3250 = ray3250.firstUseReason3250,
                    precalEvidence3250 = ray3250.rankedHits3250.firstOrNull { it.hitRank3250==1 }?.precalEvidence3250
                )
            }

            ray3250.secondHit3250?.let { p3250 ->
                second3250 += RadialContact3250(
                    type3250 = RadialContactType3250.SECOND,
                    hitRank3250 = 2,
                    contactLocal3250 = p3250,
                    rayIndex3250 = index3250,
                    thetaDeg3250 = ray3250.angleDeg3250,
                    rayZone3250 = ray3250.rayZone3250,
                    sourcePolyIndex3250 = ray3250.secondPolyIndex3250,
                    sourceSegIndex3250 = ray3250.secondSegIndex3250,
                    distPx3250 = ray3250.secondDistPx3250,
                    tangentDeg3250 = ray3250.secondTangentDeg3250,
                    orientation3250 = ray3250.secondOrientation3250,
                    hScore3250 = ray3250.secondHScore3250,
                    vScore3250 = ray3250.secondVScore3250,
                    accepted3250 = true,
                    reason3250 = ray3250.reason3250,
                    precalEvidence3250 = ray3250.rankedHits3250.firstOrNull { it.hitRank3250==2 }?.precalEvidence3250
                )
            }
        }

        val all3250 =
            ArrayList<RadialContact3250>(first3250.size + second3250.size)

        all3250 += first3250
        all3250 += second3250

        return Triple(all3250, first3250, second3250)
    }

    private fun buildMultiHitContacts3250(
        rays3250: List<RadialRay3250>
    ): List<RadialContact3250> {
        val out3250 = ArrayList<RadialContact3250>()

        rays3250.forEachIndexed { rayIndex3250, ray3250 ->
            ray3250.rankedHits3250.forEach { hit3250 ->
                val type3250 =
                    when (hit3250.hitRank3250) {
                        1 -> RadialContactType3250.FIRST
                        2 -> RadialContactType3250.SECOND
                        3 -> RadialContactType3250.THIRD
                        else -> RadialContactType3250.FOURTH
                    }

                val accepted3250 =
                    if (hit3250.hitRank3250 == 1) {
                        ray3250.firstUsed3250
                    } else {
                        false
                    }

                val reason3250 =
                    if (hit3250.hitRank3250 == 1) {
                        ray3250.firstUseReason3250
                    } else {
                        "raw_multihit_unvalidated_rank_${hit3250.hitRank3250}"
                    }

                out3250 += RadialContact3250(
                    type3250 = type3250,
                    hitRank3250 = hit3250.hitRank3250,
                    contactLocal3250 = hit3250.contactLocal3250,
                    rayIndex3250 = rayIndex3250,
                    thetaDeg3250 = ray3250.angleDeg3250,
                    rayZone3250 = ray3250.rayZone3250,
                    sourcePolyIndex3250 = hit3250.sourcePolyIndex3250,
                    sourceSegIndex3250 = hit3250.sourceSegIndex3250,
                    distPx3250 = hit3250.distPx3250,
                    tangentDeg3250 = hit3250.tangentDeg3250,
                    orientation3250 = hit3250.orientation3250,
                    hScore3250 = hit3250.hScore3250,
                    vScore3250 = hit3250.vScore3250,
                    accepted3250 = accepted3250,
                    reason3250 = reason3250,
                    precalEvidence3250 = hit3250.precalEvidence3250
                )
            }
        }

        return out3250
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
                        segIndex3250 = i3250 - 1,
                        precalEvidence3250 = poly3250.precalEvidence3250?.segment3250(i3250-1)
                    )
                }
            }
        }

        return out3250
    }

    private fun scanRay3250(
        origin3250: PointF,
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
                    origin3250 = origin3250,
                    dirX3250 = dirX3250,
                    dirY3250 = dirY3250,
                    a3250 = seg3250.a3250,
                    b3250 = seg3250.b3250
                ) ?: continue

            if (!inside3250(p3250, roiW3250, roiH3250)) continue

            val rHit3250 =
                dist3250(origin3250, p3250)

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

    private fun selectSeparatedLayerHits3250(
        sortedHits3250: List<RayPolyHit3250>,
        minLayerGapPx3250: Float
    ): List<RayPolyHit3250> {
        if (sortedHits3250.isEmpty()) return emptyList()

        val out3250 =
            ArrayList<RayPolyHit3250>(
                min(
                    RADIAL_MAX_LAYER_HITS_PER_RAY_3250,
                    sortedHits3250.size
                )
            )

        for (hit3250 in sortedHits3250) {
            val previous3250 = out3250.lastOrNull()

            if (
                previous3250 == null ||
                hit3250.r3250 >= previous3250.r3250 + minLayerGapPx3250
            ) {
                out3250 += hit3250

                if (
                    out3250.size >=
                    RADIAL_MAX_LAYER_HITS_PER_RAY_3250
                ) {
                    break
                }
            }
        }

        return out3250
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
        if (u3250 !in 0f..1f) return null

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
        val safePxMm3250 =
            pxmm3250.takeIf { it.isFinite() && it > 1e-3f } ?: 5f

        val maxJumpPx3250 =
            RADIAL_MAX_SPATIAL_JUMP_MM_3250 * safePxMm3250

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
            val p3250 =
                if (ray3250.firstUsed3250) {
                    ray3250.firstHit3250
                } else {
                    null
                }

            if (p3250 == null) {
                flush3250()
                prev3250 = null
                continue
            }

            val okJump3250 =
                prev3250?.let {
                    dist3250(it, p3250) <= maxJumpPx3250
                } ?: true

            if (!okJump3250) {
                flush3250()
            }

            current3250 += p3250
            prev3250 = p3250
        }

        flush3250()

        return best3250
    }

    private fun buildIndexedFragments3250(
        type3250: RadialContactType3250,
        rays3250: List<RadialRay3250>,
        pxmm3250: Float,
        point3250: (RadialRay3250) -> PointF?,
        use3250: (RadialRay3250) -> Boolean,
        sourcePolyIndex3250: (RadialRay3250) -> Int,
        sourceSegIndex3250: (RadialRay3250) -> Int,
        distPx3250: (RadialRay3250) -> Float,
        tangentDeg3250: (RadialRay3250) -> Float,
        orientation3250: (RadialRay3250) -> String,
        reason3250: (RadialRay3250) -> String
    ): List<RadialIndexedFragment3250> {
        val fragments3250 = ArrayList<RadialIndexedFragment3250>()

        val safePxMm3250 =
            pxmm3250.takeIf { it.isFinite() && it > 1e-3f } ?: 5f

        val maxSpatialJumpPx3250 =
            RADIAL_MAX_SPATIAL_JUMP_MM_3250 * safePxMm3250

        val maxRadialJumpPx3250 =
            RADIAL_MAX_RADIAL_JUMP_MM_3250 * safePxMm3250

        var current3250 = ArrayList<PointF>()
        var currentRayIndices3250 = ArrayList<Int>()
        var currentSegIndices3250 = ArrayList<Int>()
        var currentOrientations3250 = ArrayList<String>()
        var currentReasons3250 = ArrayList<String>()

        var currentPolyIndex3250 = -1
        var prevP3250: PointF? = null
        var prevR3250 = Float.NaN
        var prevTangent3250 = Float.NaN

        fun flush3250() {
            if (current3250.size >= 2 && currentPolyIndex3250 >= 0) {
                val xs3250 = current3250.map { it.x }.filter { it.isFinite() }
                val ys3250 = current3250.map { it.y }.filter { it.isFinite() }

                if (xs3250.isNotEmpty() && ys3250.isNotEmpty()) {
                    val visual3250 = polylineFromPts3250(current3250)

                    fragments3250 += RadialIndexedFragment3250(
                        type3250 = type3250,
                        pointsLocal3250 = current3250.toList(),
                        sourcePolyIndex3250 = currentPolyIndex3250,
                        sourceSegIndices3250 = currentSegIndices3250.distinct(),
                        rayIndices3250 = currentRayIndices3250.toList(),
                        orientation3250 = dominantLabel3250(currentOrientations3250),
                        reason3250 = currentReasons3250.distinct().joinToString("|"),
                        accepted3250 = true,
                        minX3250 = xs3250.minOrNull() ?: Float.NaN,
                        maxX3250 = xs3250.maxOrNull() ?: Float.NaN,
                        minY3250 = ys3250.minOrNull() ?: Float.NaN,
                        maxY3250 = ys3250.maxOrNull() ?: Float.NaN,
                        visualPolyline3250 = visual3250
                    )
                }
            }

            current3250 = ArrayList()
            currentRayIndices3250 = ArrayList()
            currentSegIndices3250 = ArrayList()
            currentOrientations3250 = ArrayList()
            currentReasons3250 = ArrayList()

            currentPolyIndex3250 = -1
            prevP3250 = null
            prevR3250 = Float.NaN
            prevTangent3250 = Float.NaN
        }

        for ((rayIndex3250, ray3250) in rays3250.withIndex()) {
            val p3250 = point3250(ray3250)
            val polyIndex3250 = sourcePolyIndex3250(ray3250)
            val segIndex3250 = sourceSegIndex3250(ray3250)
            val r3250 = distPx3250(ray3250)
            val tangent3250 = tangentDeg3250(ray3250)
            val orientationLabel3250 = orientation3250(ray3250)
            val reasonLabel3250 = reason3250(ray3250)

            val usable3250 =
                use3250(ray3250) &&
                        p3250 != null &&
                        polyIndex3250 >= 0 &&
                        segIndex3250 >= 0 &&
                        r3250.isFinite() &&
                        tangent3250.isFinite()

            if (!usable3250) {
                flush3250()
                continue
            }

            val breaksPoly3250 =
                current3250.isNotEmpty() &&
                        currentPolyIndex3250 >= 0 &&
                        polyIndex3250 != currentPolyIndex3250

            val breaksSpatial3250 =
                prevP3250?.let {
                    dist3250(it, p3250) > maxSpatialJumpPx3250
                } ?: false

            val breaksRadial3250 =
                prevR3250.isFinite() &&
                        abs(r3250 - prevR3250) > maxRadialJumpPx3250

            val breaksTangent3250 =
                prevTangent3250.isFinite() &&
                        tangentDeltaDeg3250(
                            tangent3250,
                            prevTangent3250
                        ) > RADIAL_MAX_TANGENT_DELTA_DEG_3250

            if (
                breaksPoly3250 ||
                breaksSpatial3250 ||
                breaksRadial3250 ||
                breaksTangent3250
            ) {
                flush3250()
            }

            if (current3250.isEmpty()) {
                currentPolyIndex3250 = polyIndex3250
            }

            current3250 += p3250
            currentRayIndices3250 += rayIndex3250
            currentSegIndices3250 += segIndex3250
            currentOrientations3250 += orientationLabel3250
            currentReasons3250 += reasonLabel3250

            prevP3250 = p3250
            prevR3250 = r3250
            prevTangent3250 = tangent3250
        }

        flush3250()

        return fragments3250
    }

    private fun dominantLabel3250(
        labels3250: List<String>
    ): String {
        val clean3250 = labels3250.filter { it.isNotBlank() }
        if (clean3250.isEmpty()) return "UNKNOWN"

        val counts3250 = clean3250.groupingBy { it }.eachCount()
        val bestCount3250 = counts3250.values.maxOrNull() ?: return "UNKNOWN"
        val best3250 = counts3250.filterValues { it == bestCount3250 }.keys

        return if (best3250.size == 1) {
            best3250.first()
        } else {
            "MIXED"
        }
    }

    private fun buildFragments3250(
        rays3250: List<RadialRay3250>,
        pxmm3250: Float,
        point3250: (RadialRay3250) -> PointF?,
        use3250: (RadialRay3250) -> Boolean,
        sourcePolyIndex3250: (RadialRay3250) -> Int,
        distPx3250: (RadialRay3250) -> Float,
        tangentDeg3250: (RadialRay3250) -> Float
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {
        val fragments3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()

        val safePxMm3250 =
            pxmm3250.takeIf { it.isFinite() && it > 1e-3f } ?: 5f

        val maxSpatialJumpPx3250 =
            RADIAL_MAX_SPATIAL_JUMP_MM_3250 * safePxMm3250

        val maxRadialJumpPx3250 =
            RADIAL_MAX_RADIAL_JUMP_MM_3250 * safePxMm3250

        var current3250 = ArrayList<PointF>()
        var currentPolyIndex3250 = -1
        var prevP3250: PointF? = null
        var prevR3250 = Float.NaN
        var prevTangent3250 = Float.NaN

        fun flush3250() {
            if (current3250.size >= 2) {
                fragments3250 += polylineFromPts3250(current3250)
            }

            current3250 = ArrayList()
            currentPolyIndex3250 = -1
            prevP3250 = null
            prevR3250 = Float.NaN
            prevTangent3250 = Float.NaN
        }

        for (ray3250 in rays3250) {
            val p3250 = point3250(ray3250)
            val polyIndex3250 = sourcePolyIndex3250(ray3250)
            val r3250 = distPx3250(ray3250)
            val tangent3250 = tangentDeg3250(ray3250)

            val usable3250 =
                use3250(ray3250) &&
                        p3250 != null &&
                        polyIndex3250 >= 0 &&
                        r3250.isFinite() &&
                        tangent3250.isFinite()

            if (!usable3250) {
                flush3250()
                continue
            }

            val breaksPoly3250 =
                current3250.isNotEmpty() &&
                        currentPolyIndex3250 >= 0 &&
                        polyIndex3250 != currentPolyIndex3250

            val breaksSpatial3250 =
                prevP3250?.let {
                    dist3250(it, p3250) > maxSpatialJumpPx3250
                } ?: false

            val breaksRadial3250 =
                prevR3250.isFinite() &&
                        abs(r3250 - prevR3250) > maxRadialJumpPx3250

            val breaksTangent3250 =
                prevTangent3250.isFinite() &&
                        tangentDeltaDeg3250(
                            tangent3250,
                            prevTangent3250
                        ) > RADIAL_MAX_TANGENT_DELTA_DEG_3250

            if (
                breaksPoly3250 ||
                breaksSpatial3250 ||
                breaksRadial3250 ||
                breaksTangent3250
            ) {
                flush3250()
            }

            if (current3250.isEmpty()) {
                currentPolyIndex3250 = polyIndex3250
            }

            current3250 += p3250
            prevP3250 = p3250
            prevR3250 = r3250
            prevTangent3250 = tangent3250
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

        if (
            input3250.roiW3250 <= 0 ||
            input3250.roiH3250 <= 0
        ) {
            return null
        }

        val bmp3250 =
            createBitmap(
                input3250.roiW3250,
                input3250.roiH3250
            )

        val canvas3250 =
            Canvas(bmp3250)

        val pixels3250 =
            IntArray(
                input3250.roiW3250 *
                        input3250.roiH3250
            )

        /*
         * Fondo de grises de la ROI.
         */
        for (i3250 in pixels3250.indices) {
            val g3250 =
                if (i3250 in input3250.grayRoiU83250.indices) {
                    input3250.grayRoiU83250[i3250]
                        .toInt() and 0xFF
                } else {
                    0
                }

            pixels3250[i3250] =
                Color.rgb(
                    g3250,
                    g3250,
                    g3250
                )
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

        /*
         * Máscaras hard/soft.
         */
        drawRadialMaskOverlay3250(
            canvas3250 = canvas3250,
            w3250 = input3250.roiW3250,
            h3250 = input3250.roiH3250,
            hardMaskU83250 = input3250.hardEyeMaskU83250,
            softMaskU83250 = input3250.softEyeMaskU83250
        )

        /*
         * Rayos.
         *
         * Blanco tenue:
         * trayectoria completa explorada.
         *
         * Verde:
         * corredor hasta un FIRST aceptado.
         *
         * Rojo:
         * corredor hasta un FIRST rechazado.
         */
        val pRayFull3250 =
            stroke3250(
                Color.argb(55, 255, 255, 255),
                0.70f
            )

        val pRayAccepted3250 =
            stroke3250(
                Color.argb(210, 0, 255, 180),
                1.20f
            )

        val pRayRejected3250 =
            stroke3250(
                Color.argb(190, 255, 70, 70),
                1.05f
            )

        /*
         * FIL de referencia.
         */
        val pFilGuide3250 =
            stroke3250(
                Color.rgb(0, 120, 255),
                2.0f
            )

        /*
         * Polilíneas fuente recibidas por el radial.
         *
         * Verde:
         * sostuvo al menos un FIRST aceptado.
         *
         * Naranja:
         * produjo FIRST, pero ninguno fue aceptado.
         *
         * Gris:
         * no produjo ningún FIRST.
         */
        val pSourceAccepted3250 =
            stroke3250(
                Color.argb(235, 0, 255, 0),
                1.40f
            )

        val pSourceRejected3250 =
            stroke3250(
                Color.argb(225, 255, 105, 0),
                1.25f
            )

        val pSourceNoFirst3250 =
            stroke3250(
                Color.argb(125, 160, 160, 160),
                0.85f
            )

        /*
         * Todos los cruces geométricos crudos.
         */
        val pAllHit3250 =
            fill3250(
                Color.argb(105, 180, 180, 180)
            )

        /*
         * FIRST aceptados según orientación.
         */
        val pFirstVertical3250 =
            fill3250(
                Color.rgb(255, 0, 255)
            )

        val pFirstHorizontal3250 =
            fill3250(
                Color.rgb(0, 255, 255)
            )

        val pFirstDiagonal3250 =
            fill3250(
                Color.rgb(255, 80, 40)
            )

        /*
         * FIRST observado pero rechazado.
         */
        val pFirstRejected3250 =
            fill3250(
                Color.argb(230, 115, 115, 115)
            )

        /*
         * Capas posteriores.
         */
        val pSecond3250 =
            fill3250(
                Color.rgb(255, 220, 0)
            )

        val pThird3250 =
            fill3250(
                Color.rgb(175, 90, 255)
            )

        val pFourth3250 =
            fill3250(Color.WHITE)

        /*
         * Track final formado con FIRST aceptados.
         */
        val pTrack3250 =
            stroke3250(
                Color.WHITE,
                1.40f
            )

        /*
         * Pupila y origen del barrido.
         */
        val pPupil3250 =
            stroke3250(
                Color.CYAN,
                2.0f
            )

        val pSweepOrigin3250 =
            stroke3250(
                Color.rgb(255, 80, 255),
                2.0f
            )

        val pPupilToOrigin3250 =
            stroke3250(
                Color.argb(180, 255, 80, 255),
                1.20f
            )

        val pText3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize =
                    max(
                        12f,
                        min(
                            input3250.roiW3250,
                            input3250.roiH3250
                        ) / 32f
                    )
                style = Paint.Style.FILL
            }

        /*
         * Clasificación de las polilíneas por su participación
         * en los FIRST.
         */
        val validPolyIndices3250 =
            input3250.radialSourcePolys3250.indices

        val acceptedFirstPolyIds3250 =
            result3250.rays3250
                .asSequence()
                .filter { ray3250 ->
                    ray3250.firstUsed3250 &&
                            ray3250.firstPolyIndex3250 in validPolyIndices3250
                }
                .map { ray3250 ->
                    ray3250.firstPolyIndex3250
                }
                .toSet()

        val rejectedFirstPolyIds3250 =
            result3250.rays3250
                .asSequence()
                .filter { ray3250 ->
                    ray3250.firstHit3250 != null &&
                            !ray3250.firstUsed3250 &&
                            ray3250.firstPolyIndex3250 in validPolyIndices3250
                }
                .map { ray3250 ->
                    ray3250.firstPolyIndex3250
                }
                .toSet() - acceptedFirstPolyIds3250

        val acceptedFirstCount3250 =
            result3250.rays3250.count { ray3250 ->
                ray3250.firstHit3250 != null &&
                        ray3250.firstUsed3250
            }

        val rejectedFirstCount3250 =
            result3250.rays3250.count { ray3250 ->
                ray3250.firstHit3250 != null &&
                        !ray3250.firstUsed3250
            }

        /*
         * Mantiene aproximadamente 70 rayos visibles.
         *
         * 266 rayos -> step 4 -> unos 67 visibles.
         * 512 rayos -> step 8 -> 64 visibles.
         */
        val dumpTargetRayCount3250 = 70

        val dumpRayStep3250 =
            max(
                1,
                (
                        result3250.rays3250.size +
                                dumpTargetRayCount3250 - 1
                        ) / dumpTargetRayCount3250
            )

        val pupil3250 =
            input3250.pupilLocal3250

        /*
         * Dibujo de los rayos y los orígenes.
         */
        if (pupil3250 != null) {
            val sweepOrigin3250 =
                resolveSweepOrigin3250(input3250)

            /*
             * La diagonal asegura que el extremo supere los límites
             * de la ROI. Canvas recorta automáticamente el excedente.
             */
            val rayLength3250 =
                hypot(
                    input3250.roiW3250.toDouble(),
                    input3250.roiH3250.toDouble()
                ).toFloat()

            result3250.rays3250
                .filterIndexed { idx3250, _ ->
                    idx3250 % dumpRayStep3250 == 0
                }
                .forEach { ray3250 ->
                    val angleRad3250 =
                        Math.toRadians(
                            ray3250.angleDeg3250.toDouble()
                        )

                    val dx3250 =
                        cos(angleRad3250).toFloat()

                    val dy3250 =
                        sin(angleRad3250).toFloat()

                    val fullEnd3250 =
                        pointOnRay3250(
                            origin3250 = sweepOrigin3250,
                            dx3250 = dx3250,
                            dy3250 = dy3250,
                            r3250 = rayLength3250
                        )

                    /*
                     * Extensión completa realmente explorada.
                     */
                    canvas3250.drawLine(
                        sweepOrigin3250.x,
                        sweepOrigin3250.y,
                        fullEnd3250.x,
                        fullEnd3250.y,
                        pRayFull3250
                    )

                    /*
                     * Segmento desde el origen hasta FIRST.
                     */
                    ray3250.firstHit3250?.let { first3250 ->
                        val rayPaint3250 =
                            if (ray3250.firstUsed3250) {
                                pRayAccepted3250
                            } else {
                                pRayRejected3250
                            }

                        canvas3250.drawLine(
                            sweepOrigin3250.x,
                            sweepOrigin3250.y,
                            first3250.x,
                            first3250.y,
                            rayPaint3250
                        )
                    }
                }

            /*
             * Relación pupila/origen real del barrido.
             */
            canvas3250.drawLine(
                pupil3250.x,
                pupil3250.y,
                sweepOrigin3250.x,
                sweepOrigin3250.y,
                pPupilToOrigin3250
            )

            canvas3250.drawCircle(
                pupil3250.x,
                pupil3250.y,
                5f,
                pPupil3250
            )

            canvas3250.drawCircle(
                pupil3250.x,
                pupil3250.y,
                2.5f,
                fill3250(Color.CYAN)
            )

            canvas3250.drawCircle(
                sweepOrigin3250.x,
                sweepOrigin3250.y,
                6f,
                pSweepOrigin3250
            )

            canvas3250.drawCircle(
                sweepOrigin3250.x,
                sweepOrigin3250.y,
                2.75f,
                fill3250(
                    Color.rgb(255, 80, 255)
                )
            )
        }

        /*
         * Polilíneas completas recibidas por el radial.
         *
         * No son necesariamente los contornos anteriores
         * a hard/soft/periocular: ya llegan limpiadas.
         */
        input3250.radialSourcePolys3250
            .forEachIndexed { polyIndex3250, poly3250 ->
                val polyPaint3250 =
                    when (polyIndex3250) {
                        in acceptedFirstPolyIds3250 ->
                            pSourceAccepted3250

                        in rejectedFirstPolyIds3250 ->
                            pSourceRejected3250

                        else ->
                            pSourceNoFirst3250
                    }

                drawPath3250(
                    canvas3250 = canvas3250,
                    pts3250 = poly3250.pointsLocal,
                    paint3250 = polyPaint3250,
                    close3250 = false
                )
            }

        /*
         * FIL físico usado como guía.
         */
        if (input3250.filSeedPtsLocal3250.size >= 2) {
            drawPath3250(
                canvas3250 = canvas3250,
                pts3250 = input3250.filSeedPtsLocal3250,
                paint3250 = pFilGuide3250,
                close3250 = true
            )
        }

        /*
         * Todos los cruces encontrados antes de asignar
         * FIRST/SECOND/THIRD/FOURTH.
         */
        result3250.rays3250.forEach { ray3250 ->
            ray3250.allHits3250.forEach { hitPoint3250 ->
                canvas3250.drawCircle(
                    hitPoint3250.x,
                    hitPoint3250.y,
                    1.15f,
                    pAllHit3250
                )
            }
        }

        /*
         * Capas ordenadas y FIRST aceptados/rechazados.
         */
        result3250.rays3250.forEach { ray3250 ->
            /*
             * FOURTH.
             */
            ray3250.rankedHits3250
                .getOrNull(3)
                ?.let { hit3250 ->
                    canvas3250.drawCircle(
                        hit3250.contactLocal3250.x,
                        hit3250.contactLocal3250.y,
                        2.10f,
                        pFourth3250
                    )
                }

            /*
             * THIRD.
             */
            ray3250.rankedHits3250
                .getOrNull(2)
                ?.let { hit3250 ->
                    canvas3250.drawCircle(
                        hit3250.contactLocal3250.x,
                        hit3250.contactLocal3250.y,
                        2.15f,
                        pThird3250
                    )
                }

            /*
             * SECOND.
             */
            ray3250.secondHit3250?.let { second3250 ->
                canvas3250.drawCircle(
                    second3250.x,
                    second3250.y,
                    2.25f,
                    pSecond3250
                )
            }

            /*
             * FIRST:
             *
             * - Color de orientación si está aceptado.
             * - Gris y más pequeño si está rechazado.
             */
            ray3250.firstHit3250?.let { first3250 ->
                val firstPaint3250 =
                    if (!ray3250.firstUsed3250) {
                        pFirstRejected3250
                    } else {
                        when (ray3250.firstOrientation3250) {
                            "VERTICAL" ->
                                pFirstVertical3250

                            "HORIZONTAL" ->
                                pFirstHorizontal3250

                            else ->
                                pFirstDiagonal3250
                        }
                    }

                val firstRadius3250 =
                    if (ray3250.firstUsed3250) {
                        2.45f
                    } else {
                        1.55f
                    }

                canvas3250.drawCircle(
                    first3250.x,
                    first3250.y,
                    firstRadius3250,
                    firstPaint3250
                )
            }
        }

        /*
         * Track continuo resultante.
         */
        drawPath3250(
            canvas3250 = canvas3250,
            pts3250 = result3250.trackPts3250,
            paint3250 = pTrack3250,
            close3250 = false
        )

        /*
         * Resumen y leyenda.
         */
        val summary3250 =
            listOf(
                "IRIS_RADIAL_FIRST_SECOND ${input3250.side3250}",
                "rays=${result3250.rays3250.size} dumpStep=$dumpRayStep3250 visible~${(result3250.rays3250.size + dumpRayStep3250 - 1) / dumpRayStep3250}",
                "firstAccepted=$acceptedFirstCount3250 firstRejected=$rejectedFirstCount3250 second=${result3250.secondPts3250.size}",
                "first V=${result3250.firstOrientationCounts3250.vertical3250} H=${result3250.firstOrientationCounts3250.horizontal3250} D=${result3250.firstOrientationCounts3250.diagonal3250} U=${result3250.firstOrientationCounts3250.unknown3250}",
                "second V=${result3250.secondOrientationCounts3250.vertical3250} H=${result3250.secondOrientationCounts3250.horizontal3250} D=${result3250.secondOrientationCounts3250.diagonal3250} U=${result3250.secondOrientationCounts3250.unknown3250}",
                "sourcePolys=${result3250.sourcePolys3250} acceptedPolys=${acceptedFirstPolyIds3250.size} rejectedPolys=${rejectedFirstPolyIds3250.size}",
                "sourcePts=${result3250.sourcePts3250}",
                "multi r1=${result3250.multiHitContacts3250.count { it.hitRank3250 == 1 }} r2=${result3250.multiHitContacts3250.count { it.hitRank3250 == 2 }} r3=${result3250.multiHitContacts3250.count { it.hitRank3250 == 3 }} r4=${result3250.multiHitContacts3250.count { it.hitRank3250 == 4 }}",
                "trackPts=${result3250.trackPts3250.size} trackCov=${fmt33250(result3250.trackCoverage3250)}",
                "reason=${result3250.reason3250}",
                "origin pupil=cyan sweep=magenta",
                "rays white=full green=acceptedFirst red=rejectedFirst",
                "polys green=accepted orange=rejected gray=noFirst",
                "hits firstV=magenta firstH=cyan firstD=orange rejectedFirst=gray",
                "layers second=yellow third=violet fourth=white allHits=gray"
            )

        var y3250 = 18f

        for (line3250 in summary3250) {
            canvas3250.drawText(
                line3250,
                8f,
                y3250,
                pText3250
            )

            y3250 +=
                pText3250.textSize + 2f
        }

        val uri3250 =
            EdgeMapPolylineDebugRenderer3250
                .saveBitmapToGallery3250(
                    ctx3250,
                    bmp3250,
                    name3250
                )

        Log.d(
            TAG,
            "IRIS_RADIAL_FIRST_SECOND_DUMP3250[${input3250.side3250}] " +
                    "name=$name3250 " +
                    "uri=$uri3250 " +
                    "rays=${result3250.rays3250.size} " +
                    "dumpStep=$dumpRayStep3250 " +
                    "firstAccepted=$acceptedFirstCount3250 " +
                    "firstRejected=$rejectedFirstCount3250 " +
                    "acceptedPolys=${acceptedFirstPolyIds3250.size} " +
                    "rejectedPolys=${rejectedFirstPolyIds3250.size}"
        )

        return uri3250
    }
    private fun drawRadialMaskOverlay3250(
        canvas3250: Canvas,
        w3250: Int,
        h3250: Int,
        hardMaskU83250: ByteArray?,
        softMaskU83250: ByteArray?
    ) {
        val n3250 = w3250 * h3250

        if (w3250 <= 0 || h3250 <= 0 || n3250 <= 0) return

        val hasHard3250 =
            hardMaskU83250 != null && hardMaskU83250.size >= n3250

        val hasSoft3250 =
            softMaskU83250 != null && softMaskU83250.size >= n3250

        if (!hasHard3250 && !hasSoft3250) return

        val px3250 = IntArray(n3250)

        for (i3250 in 0 until n3250) {
            val hard3250 =
                hasHard3250 &&
                        ((hardMaskU83250[i3250].toInt() and 0xFF) != 0)

            val soft3250 =
                hasSoft3250 &&
                        ((softMaskU83250[i3250].toInt() and 0xFF) != 0)

            px3250[i3250] =
                when {
                    hard3250 ->
                        Color.argb(55, 255, 0, 0)       // rojo = hard veto

                    soft3250 ->
                        Color.argb(80, 255, 0, 255)    // magenta = brow soft

                    else ->
                        Color.TRANSPARENT
                }
        }

        val maskBmp3250 =
            createBitmap(w3250, h3250)

        maskBmp3250.setPixels(
            px3250,
            0,
            w3250,
            0,
            0,
            w3250,
            h3250
        )

        canvas3250.drawBitmap(maskBmp3250, 0f, 0f, null)

        maskBmp3250.recycle()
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

    /**
     * Origen geométrico exclusivo del barrido radial.
     *
     * X queda a mitad de camino entre la pupila y el centro horizontal del ROI.
     * Y permanece sobre la línea horizontal de pupilas (pupilLocal.y).
     * No intervienen milímetros ni se modifica la pupila anatómica.
     */
    private fun resolveSweepOrigin3250(
        input3250: Input3250
    ): PointF {
        val pupil3250 = requireNotNull(input3250.pupilLocal3250)
        val roiCenterX3250 = input3250.roiW3250 * 0.5f

        return PointF(
            pupil3250.x + (roiCenterX3250 - pupil3250.x) * 0.5f,
            pupil3250.y
        )
    }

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
    private fun validateFirstHitsByContinuityMm3250(
        rays3250: List<RadialRay3250>,
        pxmm3250: Float
    ): List<RadialRay3250> {
        if (rays3250.isEmpty()) return rays3250

        val safePxMm3250 =
            pxmm3250.takeIf { it.isFinite() && it > 1e-3f } ?: 5f

        val prelim3250 =
            rays3250.mapIndexed { idx3250, ray3250 ->
                val rawRejectReason3250 =
                    rejectRawFirstReason3250(ray3250)

                if (rawRejectReason3250 != null) {
                    ray3250.copy(
                        firstUsed3250 = false,
                        firstUseReason3250 = rawRejectReason3250
                    )
                } else {
                    val support3250 =
                        countCompatibleFirstNeighbors3250(
                            rays3250 = rays3250,
                            idx3250 = idx3250,
                            pxmm3250 = safePxMm3250
                        )

                    if (support3250 >= RADIAL_MIN_NEIGHBOR_SUPPORT_3250) {
                        ray3250.copy(
                            firstUsed3250 = true,
                            firstUseReason3250 = "ACCEPT_CONTINUITY_MM_SUPPORT_$support3250"
                        )
                    } else {
                        ray3250.copy(
                            firstUsed3250 = false,
                            firstUseReason3250 = "REJECT_ISOLATED_OR_INCOHERENT_SUPPORT_$support3250"
                        )
                    }
                }
            }

        val acceptedByPoly3250 =
            prelim3250
                .filter { it.firstUsed3250 && it.firstPolyIndex3250 >= 0 }
                .groupingBy { it.firstPolyIndex3250 }
                .eachCount()

        return prelim3250.map { ray3250 ->
            if (!ray3250.firstUsed3250) {
                ray3250
            } else {
                val polyHits3250 =
                    acceptedByPoly3250[ray3250.firstPolyIndex3250] ?: 0

                if (polyHits3250 >= RADIAL_MIN_ACCEPTED_HITS_PER_POLY_3250) {
                    ray3250.copy(
                        firstUseReason3250 =
                            "${ray3250.firstUseReason3250}_POLY_HITS_$polyHits3250"
                    )
                } else {
                    ray3250.copy(
                        firstUsed3250 = false,
                        firstUseReason3250 = "REJECT_POLY_SUPPORT_$polyHits3250"
                    )
                }
            }
        }
    }

    private fun rejectRawFirstReason3250(
        ray3250: RadialRay3250
    ): String? {
        if (ray3250.firstHit3250 == null) return "REJECT_NO_FIRST"
        if (ray3250.firstPolyIndex3250 < 0) return "REJECT_NO_POLY_ID"
        if (ray3250.firstSegIndex3250 < 0) return "REJECT_NO_SEG_ID"
        if (!ray3250.firstDistPx3250.isFinite()) return "REJECT_INVALID_R"
        if (!ray3250.firstTangentDeg3250.isFinite()) return "REJECT_INVALID_TANGENT"
        if (ray3250.firstOrientation3250 == "UNKNOWN") return "REJECT_UNKNOWN_ORIENTATION"

        return null
    }

    private fun countCompatibleFirstNeighbors3250(
        rays3250: List<RadialRay3250>,
        idx3250: Int,
        pxmm3250: Float
    ): Int {
        var support3250 = 0
        val n3250 = rays3250.size
        if (n3250 <= 1) return 0

        val center3250 = rays3250[idx3250]

        for (d3250 in 1..RADIAL_NEIGHBOR_WIN_3250) {
            val left3250 =
                rays3250[(idx3250 - d3250 + n3250) % n3250]

            if (
                compatibleFirstNeighborMm3250(
                    a3250 = center3250,
                    b3250 = left3250,
                    pxmm3250 = pxmm3250
                )
            ) {
                support3250++
            }

            val right3250 =
                rays3250[(idx3250 + d3250) % n3250]

            if (
                compatibleFirstNeighborMm3250(
                    a3250 = center3250,
                    b3250 = right3250,
                    pxmm3250 = pxmm3250
                )
            ) {
                support3250++
            }
        }

        return support3250
    }

    private fun compatibleFirstNeighborMm3250(
        a3250: RadialRay3250,
        b3250: RadialRay3250,
        pxmm3250: Float
    ): Boolean {
        val pa3250 = a3250.firstHit3250 ?: return false
        val pb3250 = b3250.firstHit3250 ?: return false

        if (a3250.firstPolyIndex3250 < 0) return false
        if (b3250.firstPolyIndex3250 < 0) return false

        if (a3250.firstSegIndex3250 < 0) return false
        if (b3250.firstSegIndex3250 < 0) return false

        if (!a3250.firstDistPx3250.isFinite()) return false
        if (!b3250.firstDistPx3250.isFinite()) return false

        if (!a3250.firstTangentDeg3250.isFinite()) return false
        if (!b3250.firstTangentDeg3250.isFinite()) return false

        if (a3250.firstOrientation3250 == "UNKNOWN") return false
        if (b3250.firstOrientation3250 == "UNKNOWN") return false

        if (a3250.firstOrientation3250 != b3250.firstOrientation3250) return false

        val spatialJumpMm3250 =
            dist3250(pa3250, pb3250) / pxmm3250

        if (spatialJumpMm3250 > RADIAL_MAX_SPATIAL_JUMP_MM_3250) return false

        val radialJumpMm3250 =
            abs(a3250.firstDistPx3250 - b3250.firstDistPx3250) / pxmm3250

        if (radialJumpMm3250 > RADIAL_MAX_RADIAL_JUMP_MM_3250) return false

        val tangentDelta3250 =
            tangentDeltaDeg3250(
                a3250 = a3250.firstTangentDeg3250,
                b3250 = b3250.firstTangentDeg3250
            )

        if (tangentDelta3250 > RADIAL_MAX_TANGENT_DELTA_DEG_3250) return false

        return true
    }

    private fun tangentDeltaDeg3250(
        a3250: Float,
        b3250: Float
    ): Float {
        if (!a3250.isFinite() || !b3250.isFinite()) {
            return Float.POSITIVE_INFINITY
        }

        var d3250 = abs((a3250 - b3250) % 180f)

        if (d3250 > 90f) {
            d3250 = 180f - d3250
        }

        return d3250
    }

    private fun fmt33250(v3250: Float?): String =
        if (v3250 != null && v3250.isFinite()) {
            String.format(Locale.US, "%.3f", v3250)
        } else {
            "NaN"
        }
}
