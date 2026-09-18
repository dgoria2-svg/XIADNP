package com.dg.precaldnp.facepipeline.construction

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.util.Log
import com.dg.precaldnp.facepipeline.common.DnpGeometryCommon3250.bboxOf3250
import com.dg.precaldnp.facepipeline.common.DnpGeometryCommon3250.rectCenter3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250
import org.opencv.core.Rect
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Evidencia geométrica de polilíneas del aro.
 *
 * CONTRATO ACTUAL:
 *
 * - VERDE = ANCHOR = participa.
 * - AMARILLO = NO-ANCHOR = no participa.
 *
 * Este objeto NO inventa puntos ni reconstruye geometría.
 *
 * La clasificación estructural sigue viniendo desde
 * classifyPrePolylineRole3250() mediante anchorHints3250.
 *
 * Este KT solamente materializa esa decisión:
 *
 *      anchor       -> participa
 *      non-anchor   -> fuera del pipeline geométrico
 *
 * Los amarillos pueden seguir dibujándose y relacionándose
 * únicamente para diagnóstico.
 *
 * Una relación entre verde y amarillo NO rescata al amarillo
 * y NO cambia su estado.
 *
 * Los helpers históricos se conservan abajo aislados.
 */
@Suppress("unused")
object RimPolylineEvidence3250 {

    private const val TAG = "RimPolylineEvidence3250"

    // ============================================================
    // 1) PARTICIÓN ESTRUCTURAL
    // ============================================================

    /**
     * Una polyline actual viene de findContours().
     *
     * anchorHints3250 contiene las polys que la clasificación
     * estructural existente ya decidió conservar.
     *
     * Política actual:
     *
     * ANCHOR     = VERDE    = participa
     * NON-ANCHOR = AMARILLO = no participa
     *
     * Las relaciones posteriores son exclusivamente diagnósticas.
     */
    data class AnchorHint3250(
        val sourcePolyIndex3250: Int,
        val sector3250: String,
        val score3250: Float
    )

    data class FragmentEvidence3250(
        val fragmentId3250: Int,
        val sourcePolyIndex3250: Int,
        val poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        val bbox3250: RectF?,
        val center3250: PointF?,
        val arcLengthPx3250: Float,
        val spanX3250: Float,
        val spanY3250: Float,
        val continuityRatio3250: Float,
        val gapScore3250: Float,
        val anchorSector3250: String?,
        val anchorScore3250: Float?,
        val contourTraceClosed3250: Boolean = true,
        val reason3250: String = "observed_findContours_trace"
    ) {
        val isAnchor3250: Boolean
            get() = anchorSector3250 != null

        val participates3250: Boolean
            get() = isAnchor3250
    }

    /**
     * Relación exclusivamente diagnóstica.
     *
     * from = VERDE / participante.
     * to   = AMARILLO / excluido.
     *
     * Esta relación NO cambia el estado de ningún fragmento.
     * Un amarillo sigue excluido aunque geométricamente se aproxime
     * a un anchor.
     */
    data class FragmentRelation3250(
        val fromFragmentId3250: Int,
        val toFragmentId3250: Int,

        val fromPointIndex3250: Int,
        val toPointIndex3250: Int,

        val fromPoint3250: PointF,
        val toPoint3250: PointF,

        val endpointDistancePx3250: Float,
        val endpointDistanceMm3250: Float?,

        val fromLocalDirectionDeg3250: Float?,
        val toLocalDirectionDeg3250: Float?,
        val tangentDeltaDeg3250: Float?,

        val fromGapAlignmentDeg3250: Float?,
        val toGapAlignmentDeg3250: Float?,

        val fromLongitudinalPx3250: Float?,
        val toLongitudinalPx3250: Float?,
        val fromLateralPx3250: Float?,
        val toLateralPx3250: Float?,

        val anchorSector3250: String,
        val anchorScore3250: Float,

        val sameSourcePoly3250: Boolean,

        // Histórico. Ya no tiene autoridad de rescate.
        val samePhysicalEdgeCandidate3250: Boolean? = null,

        val reason3250: String =
            "anchor_to_excluded_fragment_diagnostic_only"
    )

    data class PhysicalEdgeChain3250(
        val chainId3250: Int,
        val fragmentIds3250: List<Int>,
        val relationIds3250: List<Int>,
        val inferredOnly3250: Boolean,
        val reason3250: String
    )

    data class AuditResult3250(
        val eyeLabel3250: String,
        val pxPerMmGuess3250: Float?,
        val fragments3250: List<FragmentEvidence3250>,
        val anchorFragmentIds3250: Set<Int>,
        val relations3250: List<FragmentRelation3250>,
        val chains3250: List<PhysicalEdgeChain3250>,

        /*
         * La decisión de anchor no nace acá:
         * llega desde classifyPrePolylineRole3250().
         *
         * Pero esta estructura sí expone explícitamente qué polys
         * deben continuar en el pipeline.
         */
        val authority3250: Boolean = true,

        val geometryCreated3250: Boolean = false,

        val reason3250: String =
            "anchor_participation_filter"
    ) {

        /*
         * AMARILLO.
         *
         * Todo fragmento que NO sea anchor.
         * Se conserva para dibujo/debug pero NO participa.
         */
        val removalCandidateFragmentIds3250: Set<Int>
            get() =
                fragments3250
                    .asSequence()
                    .filterNot { it.isAnchor3250 }
                    .map { it.fragmentId3250 }
                    .toSet()

        /*
         * VERDE.
         *
         * Esta es la lista que debe recibir el pipeline aguas abajo.
         */
        val participatingPolys3250:
                List<EdgeMapPolylineDebug3250.Polyline3250>
            get() =
                fragments3250
                    .asSequence()
                    .filter { it.isAnchor3250 }
                    .map { it.poly3250 }
                    .toList()

        /*
         * Sólo diagnóstico.
         */
        val excludedPolys3250:
                List<EdgeMapPolylineDebug3250.Polyline3250>
            get() =
                fragments3250
                    .asSequence()
                    .filterNot { it.isAnchor3250 }
                    .map { it.poly3250 }
                    .toList()
    }

    private data class ContinuationObservedPair3250(
        val aIndex3250: Int,
        val bIndex3250: Int,
        val aPoint3250: PointF,
        val bPoint3250: PointF,
        val distancePx3250: Float,

        val aDirectionDeg3250: Float?,
        val bDirectionDeg3250: Float?,
        val tangentDeltaDeg3250: Float?,

        val gapAlignmentADeg3250: Float?,
        val gapAlignmentBDeg3250: Float?,

        val longitudinalAPx3250: Float?,
        val longitudinalBPx3250: Float?,
        val lateralAPx3250: Float?,
        val lateralBPx3250: Float?
    ) {
        val maxGapAlignmentDeg3250: Float
            get() =
                max(
                    gapAlignmentADeg3250
                        ?: Float.POSITIVE_INFINITY,
                    gapAlignmentBDeg3250
                        ?: Float.POSITIVE_INFINITY
                )

        val maxLateralPx3250: Float
            get() =
                max(
                    lateralAPx3250
                        ?: Float.POSITIVE_INFINITY,
                    lateralBPx3250
                        ?: Float.POSITIVE_INFINITY
                )
    }

    private data class LocalSample3250(
        val pointIndex3250: Int,
        val point3250: PointF,
        val directionDeg3250: Float?
    )

    /**
     * Construye la partición:
     *
     * VERDE    -> participa.
     * AMARILLO -> excluido.
     *
     * Las relaciones son solamente debug.
     */
    fun auditObservedFragments3250(
        eyeLabel3250: String,
        polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        anchorHints3250: List<AnchorHint3250>,
        pxPerMmGuess3250: Float = Float.NaN,
        relationSampleStep3250: Int = 4,
        localDirectionWindow3250: Int = 6,
        neighborsPerAnchor3250: Int = 2,
        maxRelationsTotal3250: Int = 12,
        maxFragmentsToLog3250: Int = 0,
        maxRelationsToLog3250: Int = 24
    ): AuditResult3250 {

        val validPxMm3250 =
            pxPerMmGuess3250.takeIf {
                it.isFinite() && it > 0f
            }

        val validAnchorHints3250 =
            anchorHints3250
                .filter {
                    it.sourcePolyIndex3250 in polys3250.indices
                }
                .distinctBy {
                    it.sourcePolyIndex3250
                }

        val anchorByPolyIndex3250 =
            validAnchorHints3250.associateBy {
                it.sourcePolyIndex3250
            }

        val fragments3250 =
            polys3250.mapIndexed {
                    index3250,
                    poly3250 ->

                val hint3250 =
                    anchorByPolyIndex3250[index3250]

                describeObservedFragment3250(
                    fragmentId3250 = index3250,
                    sourcePolyIndex3250 = index3250,
                    poly3250 = poly3250,
                    anchorHint3250 = hint3250
                )
            }

        /*
         * Estas relaciones ya NO rescatan nada.
         *
         * Sólo permiten auditar geométricamente por qué un fragmento
         * amarillo estaba próximo o alineado con un verde.
         */
        val relations3250 =
            buildAnchorRelationsAudit3250(
                fragments3250 = fragments3250,
                pxPerMmGuess3250 = validPxMm3250,
                relationSampleStep3250 =
                    relationSampleStep3250.coerceAtLeast(1),
                localDirectionWindow3250 =
                    localDirectionWindow3250.coerceAtLeast(2),
                neighborsPerAnchor3250 =
                    neighborsPerAnchor3250.coerceAtLeast(1),
                maxRelationsTotal3250 =
                    maxRelationsTotal3250.coerceAtLeast(0)
            )

        val result3250 =
            AuditResult3250(
                eyeLabel3250 = eyeLabel3250,
                pxPerMmGuess3250 = validPxMm3250,
                fragments3250 = fragments3250,

                anchorFragmentIds3250 =
                    fragments3250
                        .asSequence()
                        .filter { it.isAnchor3250 }
                        .map { it.fragmentId3250 }
                        .toSet(),

                relations3250 = relations3250,
                chains3250 = emptyList(),
                authority3250 = true,
                geometryCreated3250 = false,
                reason3250 =
                    "anchor_participation_filter"
            )

        logAuditResult3250(
            result3250 = result3250,
            maxFragmentsToLog3250 =
                maxFragmentsToLog3250,
            maxRelationsToLog3250 =
                maxRelationsToLog3250
        )

        return result3250
    }

    private fun describeObservedFragment3250(
        fragmentId3250: Int,
        sourcePolyIndex3250: Int,
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        anchorHint3250: AnchorHint3250?
    ): FragmentEvidence3250 {

        val pts3250 =
            poly3250.pointsLocal

        val box3250 =
            bboxOf3250(pts3250)

        return FragmentEvidence3250(
            fragmentId3250 = fragmentId3250,
            sourcePolyIndex3250 = sourcePolyIndex3250,
            poly3250 = poly3250,
            bbox3250 = box3250,
            center3250 =
                rectCenter3250(box3250),
            arcLengthPx3250 =
                arcLengthPx3250(pts3250),
            spanX3250 =
                box3250?.width() ?: 0f,
            spanY3250 =
                box3250?.height() ?: 0f,
            continuityRatio3250 =
                continuityRatio3250(pts3250),
            gapScore3250 =
                gapScore3250(pts3250),
            anchorSector3250 =
                anchorHint3250?.sector3250,
            anchorScore3250 =
                anchorHint3250?.score3250,
            contourTraceClosed3250 = true,
            reason3250 =
                if (anchorHint3250 != null) {
                    "observed_anchor_participates"
                } else {
                    "observed_non_anchor_excluded"
                }
        )
    }

    /**
     * VERDE -> AMARILLO.
     *
     * Sólo construye relaciones diagnósticas.
     *
     * IMPORTANTE:
     *
     * - Nunca compara verde contra otro verde.
     * - Nunca convierte amarillo en verde.
     * - Nunca crea geometría.
     * - Nunca rescata una poly excluida.
     */
    private fun buildAnchorRelationsAudit3250(
        fragments3250: List<FragmentEvidence3250>,
        pxPerMmGuess3250: Float?,
        relationSampleStep3250: Int,
        localDirectionWindow3250: Int,
        neighborsPerAnchor3250: Int,
        maxRelationsTotal3250: Int
    ): List<FragmentRelation3250> {

        val anchors3250 =
            fragments3250.filter {
                it.isAnchor3250
            }

        val excluded3250 =
            fragments3250.filterNot {
                it.isAnchor3250
            }

        if (
            anchors3250.isEmpty() ||
            excluded3250.isEmpty() ||
            maxRelationsTotal3250 <= 0
        ) {
            return emptyList()
        }

        val samplesByFragment3250 =
            fragments3250.associate {
                    fragment3250 ->

                fragment3250.fragmentId3250 to
                        buildLocalSamples3250(
                            pts3250 =
                                fragment3250.poly3250.pointsLocal,
                            sampleStep3250 =
                                relationSampleStep3250,
                            localDirectionWindow3250 =
                                localDirectionWindow3250
                        )
            }

        val perAnchorSelected3250 =
            LinkedHashMap<
                    Int,
                    List<FragmentRelation3250>
                    >()

        anchors3250.forEach {
                anchor3250 ->

            val anchorSamples3250 =
                samplesByFragment3250[
                    anchor3250.fragmentId3250
                ].orEmpty()

            val diagnosticRelations3250 =
                ArrayList<FragmentRelation3250>()

            /*
             * Sólo contra AMARILLOS.
             *
             * Los otros anchors verdes no entran en esta comparación.
             */
            excluded3250.forEach {
                    other3250 ->

                val otherSamples3250 =
                    samplesByFragment3250[
                        other3250.fragmentId3250
                    ].orEmpty()

                val continuation3250 =
                    bestContinuationPairSampledRefined3250(
                        aPts3250 =
                            anchor3250.poly3250.pointsLocal,
                        bPts3250 =
                            other3250.poly3250.pointsLocal,
                        aSamples3250 =
                            anchorSamples3250,
                        bSamples3250 =
                            otherSamples3250,
                        refineRadius3250 =
                            relationSampleStep3250,
                        localDirectionWindow3250 =
                            localDirectionWindow3250
                    ) ?: return@forEach

                if (
                    continuation3250.distancePx3250 <= 0f
                ) {
                    return@forEach
                }

                val distanceMm3250 =
                    pxPerMmGuess3250?.let {
                        continuation3250.distancePx3250 / it
                    }

                diagnosticRelations3250 +=
                    FragmentRelation3250(
                        fromFragmentId3250 =
                            anchor3250.fragmentId3250,
                        toFragmentId3250 =
                            other3250.fragmentId3250,

                        fromPointIndex3250 =
                            continuation3250.aIndex3250,
                        toPointIndex3250 =
                            continuation3250.bIndex3250,

                        fromPoint3250 =
                            continuation3250
                                .aPoint3250
                                .copy3250(),

                        toPoint3250 =
                            continuation3250
                                .bPoint3250
                                .copy3250(),

                        endpointDistancePx3250 =
                            continuation3250.distancePx3250,

                        endpointDistanceMm3250 =
                            distanceMm3250,

                        fromLocalDirectionDeg3250 =
                            continuation3250.aDirectionDeg3250,

                        toLocalDirectionDeg3250 =
                            continuation3250.bDirectionDeg3250,

                        tangentDeltaDeg3250 =
                            continuation3250.tangentDeltaDeg3250,

                        fromGapAlignmentDeg3250 =
                            continuation3250.gapAlignmentADeg3250,

                        toGapAlignmentDeg3250 =
                            continuation3250.gapAlignmentBDeg3250,

                        fromLongitudinalPx3250 =
                            continuation3250.longitudinalAPx3250,

                        toLongitudinalPx3250 =
                            continuation3250.longitudinalBPx3250,

                        fromLateralPx3250 =
                            continuation3250.lateralAPx3250,

                        toLateralPx3250 =
                            continuation3250.lateralBPx3250,

                        anchorSector3250 =
                            anchor3250.anchorSector3250
                                ?: "UNKNOWN",

                        anchorScore3250 =
                            anchor3250.anchorScore3250
                                ?: 0f,

                        sameSourcePoly3250 =
                            anchor3250.sourcePolyIndex3250 ==
                                    other3250.sourcePolyIndex3250,

                        samePhysicalEdgeCandidate3250 =
                            null,

                        reason3250 =
                            "anchor_to_excluded_fragment_diagnostic_only"
                    )
            }

            /*
             * Ranking únicamente para limitar el dibujo/log.
             *
             * NO tiene autoridad.
             */
            perAnchorSelected3250[
                anchor3250.fragmentId3250
            ] =
                diagnosticRelations3250
                    .sortedWith(
                        compareBy<FragmentRelation3250> {
                            maxGapAlignment3250(it)
                        }
                            .thenBy {
                                it.tangentDeltaDeg3250
                                    ?: Float.POSITIVE_INFINITY
                            }
                            .thenBy {
                                maxLateralResidualPx3250(it)
                            }
                            .thenBy {
                                it.endpointDistancePx3250
                            }
                    )
                    .take(
                        neighborsPerAnchor3250
                    )
        }

        val out3250 =
            ArrayList<FragmentRelation3250>()

        var rank3250 = 0

        while (
            out3250.size <
            maxRelationsTotal3250
        ) {

            var addedAny3250 = false

            anchors3250.forEach {
                    anchor3250 ->

                if (
                    out3250.size >=
                    maxRelationsTotal3250
                ) {
                    return@forEach
                }

                val list3250 =
                    perAnchorSelected3250[
                        anchor3250.fragmentId3250
                    ].orEmpty()

                if (
                    rank3250 in
                    list3250.indices
                ) {

                    val relation3250 =
                        list3250[rank3250]

                    if (
                        out3250.none {
                            it.fromFragmentId3250 ==
                                    relation3250.fromFragmentId3250 &&
                                    it.toFragmentId3250 ==
                                    relation3250.toFragmentId3250 &&
                                    it.fromPointIndex3250 ==
                                    relation3250.fromPointIndex3250 &&
                                    it.toPointIndex3250 ==
                                    relation3250.toPointIndex3250
                        }
                    ) {
                        out3250 += relation3250
                    }

                    addedAny3250 = true
                }
            }

            if (!addedAny3250) {
                break
            }

            rank3250++
        }

        return out3250
    }

    private fun maxGapAlignment3250(
        relation3250: FragmentRelation3250
    ): Float =
        max(
            relation3250.fromGapAlignmentDeg3250
                ?: Float.POSITIVE_INFINITY,
            relation3250.toGapAlignmentDeg3250
                ?: Float.POSITIVE_INFINITY
        )

    private fun maxLateralResidualPx3250(
        relation3250: FragmentRelation3250
    ): Float =
        max(
            relation3250.fromLateralPx3250
                ?: Float.POSITIVE_INFINITY,
            relation3250.toLateralPx3250
                ?: Float.POSITIVE_INFINITY
        )

    private fun buildLocalSamples3250(
        pts3250: List<PointF>,
        sampleStep3250: Int,
        localDirectionWindow3250: Int
    ): List<LocalSample3250> {

        if (pts3250.isEmpty()) {
            return emptyList()
        }

        val step3250 =
            sampleStep3250.coerceAtLeast(1)

        val indices3250 =
            ArrayList<Int>()

        var i3250 = 0

        while (i3250 < pts3250.size) {
            indices3250 += i3250
            i3250 += step3250
        }

        if (
            indices3250.lastOrNull() !=
            pts3250.lastIndex
        ) {
            indices3250 += pts3250.lastIndex
        }

        return indices3250.map {
                pointIndex3250 ->

            LocalSample3250(
                pointIndex3250 =
                    pointIndex3250,

                point3250 =
                    pts3250[
                        pointIndex3250
                    ].copy3250(),

                directionDeg3250 =
                    localPrincipalDirectionDeg3250(
                        pts3250 =
                            pts3250,
                        centerIndex3250 =
                            pointIndex3250,
                        halfWindow3250 =
                            localDirectionWindow3250
                    )
            )
        }
    }

    private fun bestContinuationPairSampledRefined3250(
        aPts3250: List<PointF>,
        bPts3250: List<PointF>,
        aSamples3250: List<LocalSample3250>,
        bSamples3250: List<LocalSample3250>,
        refineRadius3250: Int,
        localDirectionWindow3250: Int
    ): ContinuationObservedPair3250? {

        if (
            aPts3250.isEmpty() ||
            bPts3250.isEmpty() ||
            aSamples3250.isEmpty() ||
            bSamples3250.isEmpty()
        ) {
            return null
        }

        var best3250:
                ContinuationObservedPair3250? =
            null

        aSamples3250.forEach {
                aSample3250 ->

            bSamples3250.forEach {
                    bSample3250 ->

                val candidate3250 =
                    buildContinuationPair3250(
                        aIndex3250 =
                            aSample3250.pointIndex3250,

                        bIndex3250 =
                            bSample3250.pointIndex3250,

                        aPoint3250 =
                            aSample3250.point3250,

                        bPoint3250 =
                            bSample3250.point3250,

                        aDirectionDeg3250 =
                            aSample3250.directionDeg3250,

                        bDirectionDeg3250 =
                            bSample3250.directionDeg3250
                    ) ?: return@forEach

                if (
                    isBetterContinuationPair3250(
                        candidate3250,
                        best3250
                    )
                ) {
                    best3250 =
                        candidate3250
                }
            }
        }

        val coarseBest3250 =
            best3250 ?: return null

        val radius3250 =
            refineRadius3250
                .coerceAtLeast(1)

        val aFrom3250 =
            (
                    coarseBest3250.aIndex3250 -
                            radius3250
                    )
                .coerceAtLeast(0)

        val aTo3250 =
            (
                    coarseBest3250.aIndex3250 +
                            radius3250
                    )
                .coerceAtMost(
                    aPts3250.lastIndex
                )

        val bFrom3250 =
            (
                    coarseBest3250.bIndex3250 -
                            radius3250
                    )
                .coerceAtLeast(0)

        val bTo3250 =
            (
                    coarseBest3250.bIndex3250 +
                            radius3250
                    )
                .coerceAtMost(
                    bPts3250.lastIndex
                )

        for (
        ia3250 in
        aFrom3250..aTo3250
        ) {

            val dirA3250 =
                localPrincipalDirectionDeg3250(
                    pts3250 =
                        aPts3250,
                    centerIndex3250 =
                        ia3250,
                    halfWindow3250 =
                        localDirectionWindow3250
                )

            for (
            ib3250 in
            bFrom3250..bTo3250
            ) {

                val dirB3250 =
                    localPrincipalDirectionDeg3250(
                        pts3250 =
                            bPts3250,
                        centerIndex3250 =
                            ib3250,
                        halfWindow3250 =
                            localDirectionWindow3250
                    )

                val candidate3250 =
                    buildContinuationPair3250(
                        aIndex3250 =
                            ia3250,

                        bIndex3250 =
                            ib3250,

                        aPoint3250 =
                            aPts3250[ia3250],

                        bPoint3250 =
                            bPts3250[ib3250],

                        aDirectionDeg3250 =
                            dirA3250,

                        bDirectionDeg3250 =
                            dirB3250
                    ) ?: continue

                if (
                    isBetterContinuationPair3250(
                        candidate3250,
                        best3250
                    )
                ) {
                    best3250 =
                        candidate3250
                }
            }
        }

        return best3250
    }

    private fun buildContinuationPair3250(
        aIndex3250: Int,
        bIndex3250: Int,
        aPoint3250: PointF,
        bPoint3250: PointF,
        aDirectionDeg3250: Float?,
        bDirectionDeg3250: Float?
    ): ContinuationObservedPair3250? {

        val dx3250 =
            bPoint3250.x -
                    aPoint3250.x

        val dy3250 =
            bPoint3250.y -
                    aPoint3250.y

        val distance3250 =
            hypot(
                dx3250,
                dy3250
            )

        if (
            !distance3250.isFinite() ||
            distance3250 <= 0f
        ) {
            return null
        }

        val gapDirectionDeg3250 =
            directionDeg3250(
                from3250 =
                    aPoint3250,
                to3250 =
                    bPoint3250
            )

        val gapAlignA3250 =
            if (
                aDirectionDeg3250 != null &&
                gapDirectionDeg3250 != null
            ) {
                undirectedAngleDiffDeg3250(
                    aDirectionDeg3250,
                    gapDirectionDeg3250
                )
            } else {
                null
            }

        val gapAlignB3250 =
            if (
                bDirectionDeg3250 != null &&
                gapDirectionDeg3250 != null
            ) {
                undirectedAngleDiffDeg3250(
                    bDirectionDeg3250,
                    gapDirectionDeg3250
                )
            } else {
                null
            }

        val tangentDelta3250 =
            if (
                aDirectionDeg3250 != null &&
                bDirectionDeg3250 != null
            ) {
                undirectedAngleDiffDeg3250(
                    aDirectionDeg3250,
                    bDirectionDeg3250
                )
            } else {
                null
            }

        fun longitudinalPx3250(
            gapAlignDeg3250: Float?
        ): Float? {

            if (gapAlignDeg3250 == null) {
                return null
            }

            val rad3250 =
                gapAlignDeg3250 *
                        PI.toFloat() /
                        180f

            return abs(
                kotlin.math.cos(rad3250) *
                        distance3250
            )
        }

        fun lateralPx3250(
            gapAlignDeg3250: Float?
        ): Float? {

            if (gapAlignDeg3250 == null) {
                return null
            }

            val rad3250 =
                gapAlignDeg3250 *
                        PI.toFloat() /
                        180f

            return abs(
                kotlin.math.sin(rad3250) *
                        distance3250
            )
        }

        return ContinuationObservedPair3250(
            aIndex3250 =
                aIndex3250,

            bIndex3250 =
                bIndex3250,

            aPoint3250 =
                aPoint3250.copy3250(),

            bPoint3250 =
                bPoint3250.copy3250(),

            distancePx3250 =
                distance3250,

            aDirectionDeg3250 =
                aDirectionDeg3250,

            bDirectionDeg3250 =
                bDirectionDeg3250,

            tangentDeltaDeg3250 =
                tangentDelta3250,

            gapAlignmentADeg3250 =
                gapAlignA3250,

            gapAlignmentBDeg3250 =
                gapAlignB3250,

            longitudinalAPx3250 =
                longitudinalPx3250(
                    gapAlignA3250
                ),

            longitudinalBPx3250 =
                longitudinalPx3250(
                    gapAlignB3250
                ),

            lateralAPx3250 =
                lateralPx3250(
                    gapAlignA3250
                ),

            lateralBPx3250 =
                lateralPx3250(
                    gapAlignB3250
                )
        )
    }

    private fun isBetterContinuationPair3250(
        candidate3250: ContinuationObservedPair3250,
        current3250: ContinuationObservedPair3250?
    ): Boolean {

        if (current3250 == null) {
            return true
        }

        val candidateKeys3250 =
            floatArrayOf(
                candidate3250.maxGapAlignmentDeg3250,

                candidate3250.tangentDeltaDeg3250
                    ?: Float.POSITIVE_INFINITY,

                candidate3250.maxLateralPx3250,

                candidate3250.distancePx3250
            )

        val currentKeys3250 =
            floatArrayOf(
                current3250.maxGapAlignmentDeg3250,

                current3250.tangentDeltaDeg3250
                    ?: Float.POSITIVE_INFINITY,

                current3250.maxLateralPx3250,

                current3250.distancePx3250
            )

        for (
        i3250 in
        candidateKeys3250.indices
        ) {

            if (
                candidateKeys3250[i3250] <
                currentKeys3250[i3250]
            ) {
                return true
            }

            if (
                candidateKeys3250[i3250] >
                currentKeys3250[i3250]
            ) {
                return false
            }
        }

        return false
    }

    private fun localPrincipalDirectionDeg3250(
        pts3250: List<PointF>,
        centerIndex3250: Int,
        halfWindow3250: Int
    ): Float? {

        if (pts3250.size < 3) {
            return null
        }

        val radius3250 =
            halfWindow3250
                .coerceAtLeast(1)
                .coerceAtMost(
                    max(
                        1,
                        pts3250.size / 2
                    )
                )

        val sample3250 =
            ArrayList<PointF>(
                radius3250 * 2 + 1
            )

        fun wrappedIndex3250(
            raw3250: Int
        ): Int {

            var out3250 =
                raw3250 % pts3250.size

            if (out3250 < 0) {
                out3250 += pts3250.size
            }

            return out3250
        }

        for (
        d3250 in
        -radius3250..radius3250
        ) {

            sample3250 +=
                pts3250[
                    wrappedIndex3250(
                        centerIndex3250 +
                                d3250
                    )
                ]
        }

        if (sample3250.size < 3) {
            return null
        }

        val meanX3250 =
            sample3250
                .map { it.x }
                .average()
                .toFloat()

        val meanY3250 =
            sample3250
                .map { it.y }
                .average()
                .toFloat()

        var xx3250 = 0f
        var yy3250 = 0f
        var xy3250 = 0f

        sample3250.forEach {
                p3250 ->

            val dx3250 =
                p3250.x -
                        meanX3250

            val dy3250 =
                p3250.y -
                        meanY3250

            xx3250 +=
                dx3250 * dx3250

            yy3250 +=
                dy3250 * dy3250

            xy3250 +=
                dx3250 * dy3250
        }

        val energy3250 =
            xx3250 + yy3250

        if (
            !energy3250.isFinite() ||
            energy3250 <= 1e-5f
        ) {
            return null
        }

        val angleRad3250 =
            0.5f *
                    atan2(
                        2f * xy3250,
                        xx3250 - yy3250
                    )

        var angleDeg3250 =
            angleRad3250 *
                    180f /
                    PI.toFloat()

        while (angleDeg3250 < 0f) {
            angleDeg3250 += 180f
        }

        while (angleDeg3250 >= 180f) {
            angleDeg3250 -= 180f
        }

        return angleDeg3250
    }

    private fun directionDeg3250(
        from3250: PointF,
        to3250: PointF
    ): Float? {

        val dx3250 =
            to3250.x -
                    from3250.x

        val dy3250 =
            to3250.y -
                    from3250.y

        if (
            abs(dx3250) < 1e-6f &&
            abs(dy3250) < 1e-6f
        ) {
            return null
        }

        var deg3250 =
            atan2(
                dy3250,
                dx3250
            ) *
                    180f /
                    PI.toFloat()

        while (deg3250 < 0f) {
            deg3250 += 180f
        }

        while (deg3250 >= 180f) {
            deg3250 -= 180f
        }

        return deg3250
    }

    private fun logAuditResult3250(
        result3250: AuditResult3250,
        maxFragmentsToLog3250: Int,
        maxRelationsToLog3250: Int
    ) {

        val eye3250 =
            result3250.eyeLabel3250

        Log.d(
            TAG,
            "RIM_POLY_EVIDENCE_AUDIT3250[$eye3250] " +
                    "fragments=${result3250.fragments3250.size} " +
                    "anchors=${result3250.anchorFragmentIds3250.size} " +
                    "participating=${result3250.participatingPolys3250.size} " +
                    "excluded=${result3250.removalCandidateFragmentIds3250.size} " +
                    "relations=${result3250.relations3250.size} " +
                    "pxmm=${fmtNullable13250(result3250.pxPerMmGuess3250)} " +
                    "authority=${result3250.authority3250} " +
                    "geometryCreated=${result3250.geometryCreated3250} " +
                    "policy=green_participates_yellow_excluded"
        )

        result3250.fragments3250
            .filter { it.isAnchor3250 }
            .forEach {
                    fragment3250 ->

                Log.d(
                    TAG,
                    "RIM_ANCHOR3250[$eye3250] " +
                            "poly=${fragment3250.sourcePolyIndex3250} " +
                            "sector=${fragment3250.anchorSector3250} " +
                            "score=${fmtNullable13250(fragment3250.anchorScore3250)} " +
                            "bbox=${formatRectF3250(fragment3250.bbox3250)} " +
                            "participates=true"
                )
            }

        result3250.fragments3250
            .filterNot { it.isAnchor3250 }
            .take(
                maxFragmentsToLog3250
                    .coerceAtLeast(0)
            )
            .forEach {
                    fragment3250 ->

                Log.d(
                    TAG,
                    "RIM_EXCLUDED3250[$eye3250] " +
                            "poly=${fragment3250.sourcePolyIndex3250} " +
                            "bbox=${formatRectF3250(fragment3250.bbox3250)} " +
                            "participates=false"
                )
            }

        result3250.relations3250
            .take(
                maxRelationsToLog3250
                    .coerceAtLeast(0)
            )
            .forEachIndexed {
                    relationId3250,
                    relation3250 ->

                Log.d(
                    TAG,
                    "RIM_RELATION3250[$eye3250] " +
                            "id=$relationId3250 " +
                            "anchor=${relation3250.fromFragmentId3250} " +
                            "excluded=${relation3250.toFragmentId3250} " +
                            "gapPx=${fmt13250(relation3250.endpointDistancePx3250)} " +
                            "gapMm=${fmtNullable13250(relation3250.endpointDistanceMm3250)} " +
                            "dirA=${fmtNullable13250(relation3250.fromLocalDirectionDeg3250)} " +
                            "dirB=${fmtNullable13250(relation3250.toLocalDirectionDeg3250)} " +
                            "dirDelta=${fmtNullable13250(relation3250.tangentDeltaDeg3250)} " +
                            "gapAlignA=${fmtNullable13250(relation3250.fromGapAlignmentDeg3250)} " +
                            "gapAlignB=${fmtNullable13250(relation3250.toGapAlignmentDeg3250)} " +
                            "participates=false " +
                            "diagnosticOnly=true"
                )
            }
    }

    // ============================================================
    // 1B) DEBUG VISUAL
    //
    // VERDE    = PARTICIPA
    // AMARILLO = NO PARTICIPA
    // ============================================================

    fun renderAuditToBitmap3250(
        edgeU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        result3250: AuditResult3250,
        pupilLocal3250: PointF? = null,
        maxRelationsToDraw3250: Int = 12
    ): Bitmap {

        @Suppress("UNUSED_VARIABLE")
        val relationDisplayBudget3250 =
            maxRelationsToDraw3250

        val polyResult3250 =
            EdgeMapPolylineDebug3250.Result3250(
                polylines =
                    result3250.fragments3250
                        .map {
                            it.poly3250
                        },
                width = w3250,
                height = h3250
            )

        val base3250 =
            EdgeMapPolylineDebugRenderer3250
                .renderToBitmap3250(
                    edgeU8 = edgeU83250,
                    w = w3250,
                    h = h3250,
                    result = polyResult3250,
                    drawIndex = false,
                    strokePx = 1.5f,
                    pointRadiusPx = 0f
                )
                .copy(
                    Bitmap.Config.ARGB_8888,
                    true
                )

        val canvas3250 =
            Canvas(base3250)

        fun sectorColor3250(sector3250: String?): Int =
            when (sector3250) {
                "NASAL" -> Color.RED
                "TEMPORAL" -> Color.BLUE
                "TOP" -> Color.MAGENTA
                "BOTTOM" -> Color.CYAN
                else -> Color.YELLOW
            }

        val polyPaint3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3.5f
            }

        val textPaint3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.WHITE
                textSize = 14f
                strokeWidth = 1f
            }

        val referencePaint3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.5f
                color = Color.WHITE
            }

        pupilLocal3250
            ?.takeIf { it.x.isFinite() && it.y.isFinite() }
            ?.let { pupil3250 ->
                canvas3250.drawLine(
                    pupil3250.x,
                    0f,
                    pupil3250.x,
                    h3250.toFloat(),
                    referencePaint3250
                )
                canvas3250.drawLine(
                    0f,
                    pupil3250.y,
                    w3250.toFloat(),
                    pupil3250.y,
                    referencePaint3250
                )
                canvas3250.drawCircle(
                    pupil3250.x,
                    pupil3250.y,
                    5f,
                    referencePaint3250
                )
            }

        /*
         * CLASIFICACIÓN REAL QUE LLEGA AL PIPELINE:
         *
         * ROJO     = NASAL
         * AZUL     = TEMPORAL
         * MAGENTA  = TOP
         * CYAN     = BOTTOM
         * AMARILLO = EXCLUIDA / NOISE / NON-ANCHOR
         *
         * El dibujo es exclusivamente diagnóstico.
         */
        result3250.fragments3250
            .forEach { fragment3250 ->

                polyPaint3250.color =
                    sectorColor3250(
                        fragment3250.anchorSector3250
                    )

                drawObservedPolyline3250(
                    canvas3250 =
                        canvas3250,
                    pts3250 =
                        fragment3250.poly3250.pointsLocal,
                    paint3250 =
                        polyPaint3250
                )

                fragment3250.center3250?.let { center3250 ->
                    val sectorShort3250 =
                        when (fragment3250.anchorSector3250) {
                            "NASAL" -> "N"
                            "TEMPORAL" -> "T"
                            "TOP" -> "UP"
                            "BOTTOM" -> "B"
                            else -> "X"
                        }

                    val scoreText3250 =
                        fragment3250.anchorScore3250
                            ?.takeIf { it.isFinite() }
                            ?.let {
                                " %.2f".format(
                                    Locale.US,
                                    it
                                )
                            }
                            ?: ""

                    canvas3250.drawText(
                        "#${fragment3250.sourcePolyIndex3250} $sectorShort3250$scoreText3250",
                        center3250.x + 4f,
                        center3250.y - 4f,
                        textPaint3250
                    )
                }
            }

        return base3250
    }

    fun dumpAudit3250(
        context3250: Context,
        edgeU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        result3250: AuditResult3250,
        name3250: String,
        pupilLocal3250: PointF? = null
    ): String? {

        val bitmap3250 =
            renderAuditToBitmap3250(
                edgeU83250 =
                    edgeU83250,
                w3250 =
                    w3250,
                h3250 =
                    h3250,
                result3250 =
                    result3250,
                pupilLocal3250 =
                    pupilLocal3250
            )

        val uri3250 =
            EdgeMapPolylineDebugRenderer3250
                .saveBitmapToGallery3250(
                    context =
                        context3250,
                    bitmap =
                        bitmap3250,
                    name =
                        name3250
                )

        Log.d(
            TAG,
            "RIM_POLY_EVIDENCE_DUMP3250[" +
                    result3250.eyeLabel3250 +
                    "] uri=$uri3250"
        )

        return uri3250
    }

    private fun drawObservedPolyline3250(
        canvas3250: Canvas,
        pts3250: List<PointF>,
        paint3250: Paint
    ) {

        if (pts3250.size < 2) {
            return
        }

        for (
        i3250 in
        1 until pts3250.size
        ) {

            val a3250 =
                pts3250[i3250 - 1]

            val b3250 =
                pts3250[i3250]

            canvas3250.drawLine(
                a3250.x,
                a3250.y,
                b3250.x,
                b3250.y,
                paint3250
            )
        }
    }

    // ============================================================
    // 2) TANGENT BREAK HISTÓRICO — CONSERVADO, INACTIVO
    // ============================================================

    data class TangentBreakCut3250(
        val cutIndex3250: Int,
        val angleDiffDeg3250: Float,
        val deltaDist3250: Float
    )

    fun findTangentBreakCut3250(
        pts3250: List<PointF>,
        holeCenter3250: PointF,
        k3250: Int = 4
    ): TangentBreakCut3250? {

        val minFragmentPts3250 = 6

        if (
            pts3250.size <
            k3250 * 2 + minFragmentPts3250
        ) {
            return null
        }

        var best3250:
                TangentBreakCut3250? =
            null

        var bestScore3250 =
            Float.NEGATIVE_INFINITY

        for (
        i3250 in
        k3250 until pts3250.size - k3250
        ) {

            val beforeCount3250 =
                i3250 + 1

            val afterCount3250 =
                pts3250.size - i3250

            if (
                beforeCount3250 < minFragmentPts3250 ||
                afterCount3250 < minFragmentPts3250
            ) {
                continue
            }

            var confirmations3250 = 0
            var angleSum3250 = 0f
            var deltaSum3250 = 0f

            for (
            j3250 in
            i3250 - 1..i3250 + 1
            ) {

                if (
                    j3250 < k3250 ||
                    j3250 >= pts3250.size - k3250
                ) {
                    continue
                }

                val metric3250 =
                    tangentBreakMetric3250(
                        pts3250,
                        holeCenter3250,
                        j3250,
                        k3250
                    ) ?: continue

                if (
                    metric3250.angleDiffDeg3250 > 40f &&
                    metric3250.deltaDist3250 < -6f
                ) {

                    confirmations3250++
                    angleSum3250 +=
                        metric3250.angleDiffDeg3250
                    deltaSum3250 +=
                        metric3250.deltaDist3250
                }
            }

            if (confirmations3250 < 2) {
                continue
            }

            val metric3250 =
                tangentBreakMetric3250(
                    pts3250,
                    holeCenter3250,
                    i3250,
                    k3250
                ) ?: continue

            val avgAngle3250 =
                angleSum3250 /
                        confirmations3250.coerceAtLeast(1)

            val avgDelta3250 =
                deltaSum3250 /
                        confirmations3250.coerceAtLeast(1)

            val score3250 =
                avgAngle3250 +
                        abs(avgDelta3250) * 2f

            if (
                score3250 >
                bestScore3250
            ) {

                bestScore3250 =
                    score3250

                best3250 =
                    TangentBreakCut3250(
                        cutIndex3250 =
                            i3250,

                        angleDiffDeg3250 =
                            max(
                                metric3250.angleDiffDeg3250,
                                avgAngle3250
                            ),

                        deltaDist3250 =
                            min(
                                metric3250.deltaDist3250,
                                avgDelta3250
                            )
                    )
            }
        }

        return best3250
    }

    private fun tangentBreakMetric3250(
        pts3250: List<PointF>,
        holeCenter3250: PointF,
        i3250: Int,
        k3250: Int
    ): TangentBreakCut3250? {

        if (
            i3250 - k3250 !in pts3250.indices ||
            i3250 + k3250 !in pts3250.indices
        ) {
            return null
        }

        val pBefore3250 =
            pts3250[i3250 - k3250]

        val p3250 =
            pts3250[i3250]

        val pAfter3250 =
            pts3250[i3250 + k3250]

        val beforeDx3250 =
            p3250.x -
                    pBefore3250.x

        val beforeDy3250 =
            p3250.y -
                    pBefore3250.y

        val afterDx3250 =
            pAfter3250.x -
                    p3250.x

        val afterDy3250 =
            pAfter3250.y -
                    p3250.y

        val beforeLen3250 =
            sqrt(
                beforeDx3250 * beforeDx3250 +
                        beforeDy3250 * beforeDy3250
            )

        val afterLen3250 =
            sqrt(
                afterDx3250 * afterDx3250 +
                        afterDy3250 * afterDy3250
            )

        if (
            beforeLen3250 < 2f ||
            afterLen3250 < 2f
        ) {
            return null
        }

        val aBefore3250 =
            atan2(
                beforeDy3250,
                beforeDx3250
            )

        val aAfter3250 =
            atan2(
                afterDy3250,
                afterDx3250
            )

        val angleDiff3250 =
            angleDiffDeg3250(
                aBefore3250,
                aAfter3250
            )

        val dBefore3250 =
            distPoints3250(
                pBefore3250,
                holeCenter3250
            )

        val dAfter3250 =
            distPoints3250(
                pAfter3250,
                holeCenter3250
            )

        return TangentBreakCut3250(
            cutIndex3250 =
                i3250,

            angleDiffDeg3250 =
                angleDiff3250,

            deltaDist3250 =
                dAfter3250 -
                        dBefore3250
        )
    }

    private fun angleDiffDeg3250(
        a3250: Float,
        b3250: Float
    ): Float {

        var d3250 =
            (
                    (b3250 - a3250) *
                            180f /
                            PI.toFloat()
                    ) % 360f

        if (d3250 < -180f) {
            d3250 += 360f
        }

        if (d3250 > 180f) {
            d3250 -= 360f
        }

        return abs(d3250)
    }

    // ============================================================
    // 3) ORPHAN / ANCHOR HISTÓRICO — CONSERVADO, INACTIVO
    // ============================================================

    fun removeInteriorOrphanFragments3250(
        eyeLabel3250: String,
        input3250:
        List<EdgeMapPolylineDebug3250.Polyline3250>,
        holeCenter3250: PointF,
        roiW3250: Int,
        roiH3250: Int
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {

        if (input3250.isEmpty()) {

            Log.d(
                TAG,
                "POLY_ORPHAN_INTERIOR_SUMMARY3250[$eyeLabel3250] " +
                        "inputPolys=0 outputPolys=0 anchors=0 removed=0 usesFil=false"
            )

            return input3250
        }

        val roiShort3250 =
            min(
                roiW3250,
                roiH3250
            )
                .toFloat()
                .coerceAtLeast(1f)

        val connectPx3250 =
            max(
                12f,
                roiShort3250 * 0.035f
            )

        val interiorRx3250 =
            max(
                46f,
                roiW3250 * 0.22f
            )

        val interiorRy3250 =
            max(
                34f,
                roiH3250 * 0.17f
            )

        data class PolyGeom3250(
            val id3250: Int,
            val poly3250:
            EdgeMapPolylineDebug3250.Polyline3250,
            val box3250: RectF,
            val center3250: PointF,
            val arc3250: Float,
            val spanX3250: Float,
            val spanY3250: Float,
            val continuity3250: Float,
            val gap3250: Float
        )

        val geoms3250 =
            input3250.mapIndexedNotNull {
                    id3250,
                    poly3250 ->

                val box3250 =
                    bboxOf3250(
                        poly3250.pointsLocal
                    )
                        ?: return@mapIndexedNotNull null

                val arc3250 =
                    arcLengthPx3250(
                        poly3250.pointsLocal
                    )

                PolyGeom3250(
                    id3250 =
                        id3250,

                    poly3250 =
                        poly3250,

                    box3250 =
                        box3250,

                    center3250 =
                        PointF(
                            box3250.centerX(),
                            box3250.centerY()
                        ),

                    arc3250 =
                        arc3250,

                    spanX3250 =
                        box3250.width(),

                    spanY3250 =
                        box3250.height(),

                    continuity3250 =
                        continuityRatio3250(
                            poly3250.pointsLocal
                        ),

                    gap3250 =
                        gapScore3250(
                            poly3250.pointsLocal
                        )
                )
            }

        val anchors3250 =
            geoms3250.filter {
                    g3250 ->

                val longEnough3250 =
                    g3250.arc3250 >=
                            max(
                                28f,
                                roiShort3250 * 0.065f
                            )

                val coherent3250 =
                    g3250.continuity3250 >= 0.16f &&
                            g3250.gap3250 >= 0.07f

                val awayX3250 =
                    abs(
                        g3250.center3250.x -
                                holeCenter3250.x
                    ) >=
                            roiW3250 * 0.13f

                val awayY3250 =
                    abs(
                        g3250.center3250.y -
                                holeCenter3250.y
                    ) >=
                            roiH3250 * 0.09f

                val wallLike3250 =
                    g3250.spanY3250 >=
                            max(
                                g3250.spanX3250 * 1.10f,
                                roiShort3250 * 0.08f
                            )

                val arcLike3250 =
                    g3250.spanX3250 >=
                            max(
                                g3250.spanY3250 * 1.05f,
                                roiShort3250 * 0.08f
                            )

                longEnough3250 &&
                        coherent3250 &&
                        (
                                wallLike3250 &&
                                        awayX3250 ||
                                        arcLike3250 &&
                                        awayY3250
                                )
            }

        if (anchors3250.isEmpty()) {

            Log.d(
                TAG,
                "POLY_ORPHAN_INTERIOR_SUMMARY3250[$eyeLabel3250] " +
                        "inputPolys=${input3250.size} " +
                        "outputPolys=${input3250.size} " +
                        "anchors=0 removed=0 usesFil=false " +
                        "reason=no_observed_anchors"
            )

            return input3250
        }

        val out3250 =
            ArrayList<
                    EdgeMapPolylineDebug3250.Polyline3250
                    >(
                input3250.size
            )

        var removed3250 = 0

        for (g3250 in geoms3250) {

            val dx3250 =
                (
                        g3250.center3250.x -
                                holeCenter3250.x
                        ) /
                        interiorRx3250

            val dy3250 =
                (
                        g3250.center3250.y -
                                holeCenter3250.y
                        ) /
                        interiorRy3250

            val insideInterior3250 =
                dx3250 * dx3250 +
                        dy3250 * dy3250 <= 1f

            val shortInterior3250 =
                g3250.arc3250 <=
                        max(
                            170f,
                            roiShort3250 * 0.36f
                        )

            val nearAnchor3250 =
                anchors3250.any {
                        anchor3250 ->

                    anchor3250.id3250 !=
                            g3250.id3250 &&
                            polylinesMinDistanceSampled3250(
                                g3250.poly3250,
                                anchor3250.poly3250,
                                step3250 = 4
                            ) <=
                            connectPx3250
                }

            val anchorSelf3250 =
                anchors3250.any {
                    it.id3250 ==
                            g3250.id3250
                }

            val remove3250 =
                insideInterior3250 &&
                        shortInterior3250 &&
                        !nearAnchor3250 &&
                        !anchorSelf3250

            if (remove3250) {

                removed3250++

                Log.d(
                    TAG,
                    "POLY_ORPHAN_INTERIOR3250[$eyeLabel3250] " +
                            "polyId=${g3250.id3250} " +
                            "center=${formatPointF3250(g3250.center3250)} " +
                            "arcLen=${fmt13250(g3250.arc3250)} " +
                            "nearestAnchorPx=>${fmt13250(connectPx3250)} " +
                            "reason=interior_not_connected_to_observed_rim " +
                            "usesFil=false"
                )

            } else {

                out3250 +=
                    g3250.poly3250
            }
        }

        Log.d(
            TAG,
            "POLY_ORPHAN_INTERIOR_SUMMARY3250[$eyeLabel3250] " +
                    "inputPolys=${input3250.size} " +
                    "outputPolys=${out3250.size} " +
                    "anchors=${anchors3250.size} " +
                    "removed=$removed3250 usesFil=false"
        )

        return out3250
    }

    fun polylinesMinDistanceSampled3250(
        a3250:
        EdgeMapPolylineDebug3250.Polyline3250,
        b3250:
        EdgeMapPolylineDebug3250.Polyline3250,
        step3250: Int
    ): Float {

        var best23250 =
            Float.POSITIVE_INFINITY

        val stepA3250 =
            max(
                1,
                step3250
            )

        val stepB3250 =
            max(
                1,
                step3250
            )

        var i3250 = 0

        while (
            i3250 <
            a3250.pointsLocal.size
        ) {

            val pa3250 =
                a3250.pointsLocal[
                    i3250
                ]

            var j3250 = 0

            while (
                j3250 <
                b3250.pointsLocal.size
            ) {

                val pb3250 =
                    b3250.pointsLocal[
                        j3250
                    ]

                val dx3250 =
                    pa3250.x -
                            pb3250.x

                val dy3250 =
                    pa3250.y -
                            pb3250.y

                val d23250 =
                    dx3250 * dx3250 +
                            dy3250 * dy3250

                if (d23250 < best23250) {
                    best23250 = d23250
                }

                j3250 +=
                    stepB3250
            }

            i3250 +=
                stepA3250
        }

        return if (best23250.isFinite()) {
            sqrt(best23250)
        } else {
            Float.POSITIVE_INFINITY
        }
    }

    fun buildPolylineFragment3250(
        parent3250:
        EdgeMapPolylineDebug3250.Polyline3250,
        ptsLocal3250: List<PointF>
    ): EdgeMapPolylineDebug3250.Polyline3250 {

        val ptsLocalCopy3250 =
            ptsLocal3250.map {
                PointF(
                    it.x,
                    it.y
                )
            }

        val globalByLocal3250 =
            parent3250
                .pointsLocal
                .zip(
                    parent3250.pointsGlobal
                )
                .associate {
                    "${it.first.x}:${it.first.y}" to
                            it.second
                }

        val ptsGlobalCopy3250 =
            ptsLocal3250.map {
                    p3250 ->

                globalByLocal3250[
                    "${p3250.x}:${p3250.y}"
                ]?.let {
                    PointF(
                        it.x,
                        it.y
                    )
                } ?: PointF(
                    p3250.x,
                    p3250.y
                )
            }

        val box3250 =
            bboxOf3250(
                ptsLocalCopy3250
            )

        val bbox3250 =
            if (box3250 != null) {

                Rect(
                    box3250.left.roundToInt(),
                    box3250.top.roundToInt(),
                    box3250
                        .width()
                        .roundToInt()
                        .coerceAtLeast(1),
                    box3250
                        .height()
                        .roundToInt()
                        .coerceAtLeast(1)
                )

            } else {

                Rect()
            }

        val perimeter3250 =
            arcLengthPx3250(
                ptsLocalCopy3250
            )
                .toDouble()

        return EdgeMapPolylineDebug3250.Polyline3250(
            pointsLocal =
                ptsLocalCopy3250,

            pointsGlobal =
                ptsGlobalCopy3250,

            areaPx =
                0.0,

            perimeterPx =
                perimeter3250,

            bboxLocal =
                bbox3250,

            pointCount =
                ptsLocalCopy3250.size
        )
    }

    // ============================================================
    // 4) PERIOCULAR HISTÓRICO — CONSERVADO, INACTIVO
    // ============================================================

    fun filterPeriocularInternalPolys3250(
        eyeLabel3250: String,
        input3250:
        List<EdgeMapPolylineDebug3250.Polyline3250>,
        protectedNasalFromAgws3250:
        List<EdgeMapPolylineDebug3250.Polyline3250> =
            emptyList(),
        roiW3250: Int,
        roiH3250: Int,
        pupilLocal3250: PointF,
        eyeHardMaskU83250: ByteArray?,
        eyeSoftMaskU83250: ByteArray?,
        pxPerMmGuess3250: Float
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {

        if (input3250.isEmpty()) {

            Log.d(
                TAG,
                "PERIOCULAR_POLY_KILLER3250[$eyeLabel3250] " +
                        "input=0 kept=0 rejectedCore=0 rejectedRisk=0 " +
                        "rejectedNearPupil=0 protectedRimLike=0"
            )

            return emptyList()
        }

        val n3250 =
            roiW3250 *
                    roiH3250

        val pxMm3250 =
            pxPerMmGuess3250
                .takeIf {
                    it.isFinite() &&
                            it > 0f
                }
                ?: 5.0f

        val riskHalfW3250 =
            max(
                pxMm3250 * 23f,
                roiW3250 * 0.30f
            )

        val riskTop3250 =
            max(
                pxMm3250 * 14f,
                roiH3250 * 0.16f
            )

        val riskBottom3250 =
            max(
                pxMm3250 * 11f,
                roiH3250 * 0.13f
            )

        val pupilRx3250 =
            max(
                pxMm3250 * 15f,
                roiW3250 * 0.17f
            )

        val pupilRy3250 =
            max(
                pxMm3250 * 9f,
                roiH3250 * 0.10f
            )

        val riskBox3250 =
            RectF(
                (
                        pupilLocal3250.x -
                                riskHalfW3250
                        )
                    .coerceIn(
                        0f,
                        roiW3250.toFloat()
                    ),

                (
                        pupilLocal3250.y -
                                riskTop3250
                        )
                    .coerceIn(
                        0f,
                        roiH3250.toFloat()
                    ),

                (
                        pupilLocal3250.x +
                                riskHalfW3250
                        )
                    .coerceIn(
                        0f,
                        roiW3250.toFloat()
                    ),

                (
                        pupilLocal3250.y +
                                riskBottom3250
                        )
                    .coerceIn(
                        0f,
                        roiH3250.toFloat()
                    )
            )

        fun maskHit3250(
            p3250: PointF
        ): Boolean {

            val mask3250 =
                eyeHardMaskU83250
                    ?: return false

            if (
                mask3250.size <
                n3250
            ) {
                return false
            }

            val x3250 =
                p3250.x.roundToInt()

            val y3250 =
                p3250.y.roundToInt()

            if (
                x3250 !in
                0 until roiW3250 ||
                y3250 !in
                0 until roiH3250
            ) {
                return false
            }

            return (
                    mask3250[
                        y3250 *
                                roiW3250 +
                                x3250
                    ].toInt() and
                            0xFF
                    ) != 0
        }

        fun softMaskHit3250(
            p3250: PointF
        ): Boolean {

            val mask3250 =
                eyeSoftMaskU83250
                    ?: return false

            if (
                mask3250.size <
                n3250
            ) {
                return false
            }

            val x3250 =
                p3250.x.roundToInt()

            val y3250 =
                p3250.y.roundToInt()

            if (
                x3250 !in
                0 until roiW3250 ||
                y3250 !in
                0 until roiH3250
            ) {
                return false
            }

            return (
                    mask3250[
                        y3250 *
                                roiW3250 +
                                x3250
                    ].toInt() and
                            0xFF
                    ) != 0
        }

        var rejectedCore3250 = 0
        var rejectedRisk3250 = 0
        var rejectedNearPupil3250 = 0
        var rejectedBrow3250 = 0
        var protectedRimLike3250 = 0
        var protectedAgwsNasal3250 = 0

        val kept3250 =
            input3250.filterIndexed {
                    idx3250,
                    poly3250 ->

                val pts3250 =
                    poly3250.pointsLocal

                val box3250 =
                    bboxOf3250(
                        pts3250
                    )

                val protectedAgwsNasalLocal3250 =
                    protectedNasalFromAgws3250.any {
                        it === poly3250
                    }

                if (
                    protectedAgwsNasalLocal3250
                ) {

                    val hardVeto3250 =
                        pts3250.any {
                            maskHit3250(it)
                        }

                    if (
                        !hardVeto3250 &&
                        pts3250.isNotEmpty()
                    ) {

                        protectedAgwsNasal3250++

                        return@filterIndexed true
                    }

                    rejectedCore3250++

                    Log.d(
                        TAG,
                        "PERIOCULAR_POLY_REJECT3250[$eyeLabel3250] " +
                                "polyId=$idx3250 " +
                                "reason=protected_agws_nasal_hard_veto " +
                                "bbox=${formatRectF3250(box3250)}"
                    )

                    return@filterIndexed false
                }

                if (
                    pts3250.size < 6 ||
                    box3250 == null
                ) {
                    return@filterIndexed false
                }

                val arc3250 =
                    arcLengthPx3250(
                        pts3250
                    )

                val spanX3250 =
                    box3250.width()

                val spanY3250 =
                    box3250.height()

                val centerX3250 =
                    box3250.centerX()

                val centerY3250 =
                    box3250.centerY()

                var riskCount3250 = 0
                var coreCount3250 = 0
                var nearPupilCount3250 = 0
                var browCount3250 = 0

                pts3250.forEach {
                        p3250 ->

                    val inRisk3250 =
                        riskBox3250.contains(
                            p3250.x,
                            p3250.y
                        )

                    if (inRisk3250) {
                        riskCount3250++
                    }

                    if (
                        inRisk3250 &&
                        maskHit3250(
                            p3250
                        )
                    ) {
                        coreCount3250++
                    }

                    if (
                        softMaskHit3250(
                            p3250
                        )
                    ) {
                        browCount3250++
                    }

                    val dx3250 =
                        (
                                p3250.x -
                                        pupilLocal3250.x
                                ) /
                                pupilRx3250

                    val dy3250 =
                        (
                                p3250.y -
                                        pupilLocal3250.y
                                ) /
                                pupilRy3250

                    if (
                        dx3250 * dx3250 +
                        dy3250 * dy3250 <= 1f
                    ) {
                        nearPupilCount3250++
                    }
                }

                val denom3250 =
                    pts3250.size
                        .coerceAtLeast(1)
                        .toFloat()

                val riskRatio3250 =
                    riskCount3250 /
                            denom3250

                val coreRatio3250 =
                    coreCount3250 /
                            denom3250

                val nearPupilRatio3250 =
                    nearPupilCount3250 /
                            denom3250

                val browRatio3250 =
                    browCount3250 /
                            denom3250

                val lateralWall3250 =
                    (
                            centerX3250 <=
                                    roiW3250 * 0.24f ||
                                    centerX3250 >=
                                    roiW3250 * 0.76f
                            ) &&
                            spanY3250 >=
                            max(
                                spanX3250 *
                                        1.15f,
                                pxMm3250 *
                                        8f
                            ) &&
                            arc3250 >=
                            pxMm3250 *
                            10f

                val bottomArc3250 =
                    centerY3250 >=
                            pupilLocal3250.y +
                            pxMm3250 * 9f &&
                            spanX3250 >=
                            max(
                                spanY3250 *
                                        1.20f,
                                pxMm3250 *
                                        9f
                            ) &&
                            arc3250 >=
                            pxMm3250 *
                            10f

                val wideRimSpan3250 =
                    spanX3250 >=
                            roiW3250 *
                            0.44f &&
                            arc3250 >=
                            roiW3250 *
                            0.34f

                val protectedRimLike3250Local =
                    lateralWall3250 ||
                            bottomArc3250 ||
                            wideRimSpan3250

                val protectedFromBrowKill3250 =
                    lateralWall3250 ||
                            bottomArc3250

                val upperBrowBand3250 =
                    centerY3250 <=
                            pupilLocal3250.y -
                            max(
                                pxMm3250 *
                                        3.0f,
                                roiH3250 *
                                        0.035f
                            )

                val browHorizontalShape3250 =
                    spanX3250 >=
                            max(
                                pxMm3250 *
                                        2.2f,
                                12f
                            ) &&
                            spanX3250 >
                            spanY3250 *
                            1.65f &&
                            arc3250 >=
                            max(
                                pxMm3250 *
                                        2.5f,
                                14f
                            )

                val browLikePoly3250 =
                    browRatio3250 >=
                            0.35f &&
                            upperBrowBand3250 &&
                            browHorizontalShape3250

                val centralInternalArc3250 =
                    abs(
                        centerX3250 -
                                pupilLocal3250.x
                    ) <=
                            max(
                                pxMm3250 *
                                        18f,
                                roiW3250 *
                                        0.22f
                            ) &&
                            centerY3250 >=
                            pupilLocal3250.y -
                            max(
                                pxMm3250 *
                                        14f,
                                roiH3250 *
                                        0.16f
                            ) &&
                            centerY3250 <=
                            pupilLocal3250.y +
                            max(
                                pxMm3250 *
                                        11f,
                                roiH3250 *
                                        0.13f
                            ) &&
                            spanX3250 >=
                            spanY3250 *
                            1.15f

                val rejectCore3250 =
                    coreRatio3250 >=
                            0.10f &&
                            !protectedRimLike3250Local

                val rejectNearPupil3250 =
                    nearPupilRatio3250 >=
                            0.32f &&
                            !protectedRimLike3250Local

                val rejectRisk3250 =
                    riskRatio3250 >=
                            0.58f &&
                            centralInternalArc3250 &&
                            !protectedRimLike3250Local

                val rejectBrow3250 =
                    browLikePoly3250 &&
                            !protectedFromBrowKill3250

                val reject3250 =
                    rejectCore3250 ||
                            rejectNearPupil3250 ||
                            rejectRisk3250 ||
                            rejectBrow3250

                if (reject3250) {

                    when {

                        rejectCore3250 ->
                            rejectedCore3250++

                        rejectNearPupil3250 ->
                            rejectedNearPupil3250++

                        rejectBrow3250 ->
                            rejectedBrow3250++

                        else ->
                            rejectedRisk3250++
                    }

                    Log.d(
                        TAG,
                        "PERIOCULAR_POLY_REJECT3250[$eyeLabel3250] " +
                                "polyId=$idx3250 " +
                                "reason=${
                                    when {

                                        rejectCore3250 ->
                                            "eye_core_overlap"

                                        rejectNearPupil3250 ->
                                            "near_pupil_internal_arc"

                                        rejectBrow3250 ->
                                            "brow_soft_poly_veto"

                                        else ->
                                            "periocular_internal_arc"
                                    }
                                } " +
                                "riskRatio=${fmt33250(riskRatio3250)} " +
                                "coreRatio=${fmt33250(coreRatio3250)} " +
                                "nearPupilRatio=${fmt33250(nearPupilRatio3250)} " +
                                "browRatio=${fmt33250(browRatio3250)} " +
                                "bbox=${formatRectF3250(box3250)} " +
                                "arc=${fmt13250(arc3250)} " +
                                "spanX=${fmt13250(spanX3250)} " +
                                "spanY=${fmt13250(spanY3250)}"
                    )

                    false

                } else {

                    if (
                        protectedRimLike3250Local &&
                        riskRatio3250 > 0.20f
                    ) {
                        protectedRimLike3250++
                    }

                    true
                }
            }

        Log.d(
            TAG,
            "PERIOCULAR_POLY_KILLER3250[$eyeLabel3250] " +
                    "input=${input3250.size} " +
                    "kept=${kept3250.size} " +
                    "rejectedCore=$rejectedCore3250 " +
                    "rejectedRisk=$rejectedRisk3250 " +
                    "rejectedNearPupil=$rejectedNearPupil3250 " +
                    "rejectedBrow=$rejectedBrow3250 " +
                    "protectedRimLike=$protectedRimLike3250 " +
                    "protectedNasalFromAgws=$protectedAgwsNasal3250 " +
                    "riskBox=${formatRectF3250(riskBox3250)} " +
                    "pxmm=${fmt13250(pxMm3250)}"
        )

        return kept3250
    }

    // ============================================================
    // 5) PRE-SEED HISTÓRICO — CONSERVADO, INACTIVO
    // ============================================================

    fun filterPreSeedLineEvidence3250(
        eyeLabel3250: String,
        input3250:
        List<EdgeMapPolylineDebug3250.Polyline3250>,
        roiW3250: Int,
        roiH3250: Int,
        pupilLocal3250: PointF
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {

        if (input3250.isEmpty()) {

            Log.d(
                TAG,
                "PRESEED_LINE_EVIDENCE3250[$eyeLabel3250] " +
                        "input=0 strongKept=0 tinyDroppedNoSupport=0 " +
                        "tinyKeptEyeglassSupport=0 finalKept=0 " +
                        "removedNearPupil=0 removedWeakLine=0"
            )

            return emptyList()
        }

        val roiShort3250 =
            min(
                roiW3250,
                roiH3250
            )
                .toFloat()
                .coerceAtLeast(1f)

        val minArcPx3250 =
            max(
                14f,
                roiShort3250 *
                        0.035f
            )

        val minSpanPx3250 =
            max(
                10f,
                roiShort3250 *
                        0.025f
            )

        val pupilRx3250 =
            max(
                22f,
                roiShort3250 *
                        0.075f
            )

        val pupilRy3250 =
            max(
                16f,
                roiShort3250 *
                        0.055f
            )

        var strongKept3250 = 0
        var tinyDroppedNoSupport3250 = 0
        val tinyKeptEyeglassSupport3250 = 0
        var removedNearPupil3250 = 0
        var removedWeakLine3250 = 0

        val kept3250 =
            ArrayList<
                    EdgeMapPolylineDebug3250.Polyline3250
                    >()

        input3250.forEachIndexed {
                polyId3250,
                poly3250 ->

            val pts3250 =
                poly3250.pointsLocal

            val box3250 =
                bboxOf3250(
                    pts3250
                )

            if (box3250 == null) {

                tinyDroppedNoSupport3250++

                Log.d(
                    TAG,
                    "PRESEED_TINY_DROP_NO_EYEGLASS3250[$eyeLabel3250] " +
                            "polyId=$polyId3250 arcLen=NaN bbox={null} " +
                            "support=false reason=tiny_without_eyeglass_support"
                )

                return@forEachIndexed
            }

            val arc3250 =
                arcLengthPx3250(
                    pts3250
                )

            val span3250 =
                max(
                    box3250.width(),
                    box3250.height()
                )

            val tiny3250 =
                pts3250.size < 6 ||
                        arc3250 <
                        minArcPx3250 ||
                        span3250 <
                        minSpanPx3250

            if (tiny3250) {

                tinyDroppedNoSupport3250++

                Log.d(
                    TAG,
                    "PRESEED_TINY_DROP_GEOMETRY3250[$eyeLabel3250] " +
                            "polyId=$polyId3250 " +
                            "arcLen=${fmt13250(arc3250)} " +
                            "bbox=${formatRectF3250(box3250)} " +
                            "support=false reason=tiny_without_geometry_support"
                )

                return@forEachIndexed
            }

            val center3250 =
                rectCenter3250(
                    box3250
                )

            if (center3250 != null) {

                val dx3250 =
                    (
                            center3250.x -
                                    pupilLocal3250.x
                            ) /
                            pupilRx3250

                val dy3250 =
                    (
                            center3250.y -
                                    pupilLocal3250.y
                            ) /
                            pupilRy3250

                val nearPupil3250 =
                    dx3250 * dx3250 +
                            dy3250 * dy3250 <= 1f

                if (
                    nearPupil3250 &&
                    arc3250 <
                    minArcPx3250 *
                    1.8f
                ) {

                    removedNearPupil3250++

                    return@forEachIndexed
                }
            }

            val continuity3250 =
                continuityRatio3250(
                    pts3250
                )

            val gap3250 =
                gapScore3250(
                    pts3250
                )

            if (
                continuity3250 < 0.22f ||
                gap3250 < 0.10f
            ) {

                removedWeakLine3250++

                return@forEachIndexed
            }

            strongKept3250++

            kept3250 +=
                poly3250
        }

        Log.d(
            TAG,
            "PRESEED_LINE_EVIDENCE3250[$eyeLabel3250] " +
                    "input=${input3250.size} " +
                    "strongKept=$strongKept3250 " +
                    "tinyDroppedNoSupport=$tinyDroppedNoSupport3250 " +
                    "tinyKeptEyeglassSupport=$tinyKeptEyeglassSupport3250 " +
                    "finalKept=${kept3250.size} " +
                    "removedNearPupil=$removedNearPupil3250 " +
                    "removedWeakLine=$removedWeakLine3250"
        )

        return kept3250
    }

    // ============================================================
    // 6) POLYGON / DISTANCE HISTÓRICO
    // ============================================================

    fun preSeedPointInsidePolygon3250(
        x3250: Float,
        y3250: Float,
        poly3250: List<PointF>
    ): Boolean {

        if (poly3250.size < 3) {
            return false
        }

        var inside3250 =
            false

        var j3250 =
            poly3250.size - 1

        for (
        i3250 in
        poly3250.indices
        ) {

            val pi3250 =
                poly3250[i3250]

            val pj3250 =
                poly3250[j3250]

            val crosses3250 =
                (
                        pi3250.y >
                                y3250
                        ) !=
                        (
                                pj3250.y >
                                        y3250
                                )

            if (crosses3250) {

                val xCross3250 =
                    (
                            pj3250.x -
                                    pi3250.x
                            ) *
                            (
                                    y3250 -
                                            pi3250.y
                                    ) /
                            (
                                    pj3250.y -
                                            pi3250.y +
                                            0.000001f
                                    ) +
                            pi3250.x

                if (
                    x3250 <
                    xCross3250
                ) {
                    inside3250 =
                        !inside3250
                }
            }

            j3250 =
                i3250
        }

        return inside3250
    }

    /**
     * HISTÓRICO.
     *
     * Cierra último -> primero.
     *
     * Sólo usar si la entrada realmente es un polígono cerrado.
     */
    fun preSeedDistanceToPolylinePx3250(
        x3250: Float,
        y3250: Float,
        poly3250: List<PointF>
    ): Float {

        if (poly3250.isEmpty()) {
            return Float.POSITIVE_INFINITY
        }

        var best3250 =
            Float.POSITIVE_INFINITY

        for (
        i3250 in
        poly3250.indices
        ) {

            val a3250 =
                poly3250[i3250]

            val b3250 =
                poly3250[
                    (
                            i3250 + 1
                            ) %
                            poly3250.size
                ]

            val d3250 =
                preSeedDistancePointSegmentPx3250(
                    x3250,
                    y3250,
                    a3250,
                    b3250
                )

            if (
                d3250 <
                best3250
            ) {
                best3250 =
                    d3250
            }
        }

        return best3250
    }

    fun distanceToOpenPolylinePx3250(
        x3250: Float,
        y3250: Float,
        poly3250: List<PointF>
    ): Float {

        if (poly3250.isEmpty()) {
            return Float.POSITIVE_INFINITY
        }

        if (poly3250.size == 1) {

            return distPoints3250(
                PointF(
                    x3250,
                    y3250
                ),
                poly3250[0]
            )
        }

        var best3250 =
            Float.POSITIVE_INFINITY

        for (
        i3250 in
        0 until poly3250.lastIndex
        ) {

            val a3250 =
                poly3250[i3250]

            val b3250 =
                poly3250[i3250 + 1]

            val d3250 =
                preSeedDistancePointSegmentPx3250(
                    x3250,
                    y3250,
                    a3250,
                    b3250
                )

            if (
                d3250 <
                best3250
            ) {
                best3250 =
                    d3250
            }
        }

        return best3250
    }

    fun preSeedDistancePointSegmentPx3250(
        x3250: Float,
        y3250: Float,
        a3250: PointF,
        b3250: PointF
    ): Float {

        val vx3250 =
            b3250.x -
                    a3250.x

        val vy3250 =
            b3250.y -
                    a3250.y

        val wx3250 =
            x3250 -
                    a3250.x

        val wy3250 =
            y3250 -
                    a3250.y

        val len23250 =
            vx3250 * vx3250 +
                    vy3250 * vy3250

        if (
            len23250 <=
            0.000001f
        ) {

            val dx3250 =
                x3250 -
                        a3250.x

            val dy3250 =
                y3250 -
                        a3250.y

            return sqrt(
                dx3250 * dx3250 +
                        dy3250 * dy3250
            )
        }

        val t3250 =
            (
                    (
                            wx3250 *
                                    vx3250 +
                                    wy3250 *
                                    vy3250
                            ) /
                            len23250
                    )
                .coerceIn(
                    0f,
                    1f
                )

        val px3250 =
            a3250.x +
                    t3250 *
                    vx3250

        val py3250 =
            a3250.y +
                    t3250 *
                    vy3250

        val dx3250 =
            x3250 -
                    px3250

        val dy3250 =
            y3250 -
                    py3250

        return sqrt(
            dx3250 * dx3250 +
                    dy3250 * dy3250
        )
    }

    // ============================================================
    // 7) GEOMETRÍA LOCAL COMPARTIDA
    // ============================================================

    private fun arcLengthPx3250(
        pts3250: List<PointF>
    ): Float {

        if (pts3250.size < 2) {
            return 0f
        }

        var len3250 =
            0f

        for (
        i3250 in
        1 until pts3250.size
        ) {

            len3250 +=
                distPoints3250(
                    pts3250[
                        i3250 - 1
                    ],
                    pts3250[
                        i3250
                    ]
                )
        }

        return len3250
    }

    private fun distPoints3250(
        a3250: PointF,
        b3250: PointF
    ): Float =
        hypot(
            a3250.x -
                    b3250.x,
            a3250.y -
                    b3250.y
        )

    private fun medianFloat3250(
        values3250: List<Float>
    ): Float {

        val sorted3250 =
            values3250
                .filter {
                    it.isFinite()
                }
                .sorted()

        if (sorted3250.isEmpty()) {
            return Float.NaN
        }

        val idx3250 =
            (
                    (
                            sorted3250.size -
                                    1
                            ) *
                            0.5f
                    )
                .roundToInt()
                .coerceIn(
                    0,
                    sorted3250.lastIndex
                )

        return sorted3250[
            idx3250
        ]
    }

    private fun continuityRatio3250(
        pts3250: List<PointF>
    ): Float {

        if (pts3250.size < 3) {
            return 1f
        }

        val steps3250 =
            ArrayList<Float>(
                pts3250.size - 1
            )

        for (
        i3250 in
        1 until pts3250.size
        ) {

            steps3250 +=
                distPoints3250(
                    pts3250[
                        i3250 - 1
                    ],
                    pts3250[
                        i3250
                    ]
                )
        }

        val medianStep3250 =
            medianFloat3250(
                steps3250
            )
                .takeIf {
                    it.isFinite() &&
                            it > 0f
                }
                ?: return 0f

        val maxAllowed3250 =
            max(
                6f,
                medianStep3250 *
                        3.5f
            )

        val continuous3250 =
            steps3250.count {
                it <= maxAllowed3250
            }

        return continuous3250
            .toFloat() /
                steps3250
                    .size
                    .coerceAtLeast(1)
                    .toFloat()
    }

    private fun gapScore3250(
        points3250: List<PointF>
    ): Float {

        if (points3250.size < 3) {
            return 1f
        }

        val steps3250 =
            ArrayList<Float>(
                points3250.size - 1
            )

        for (
        i3250 in
        1 until points3250.size
        ) {

            steps3250 +=
                distPoints3250(
                    points3250[
                        i3250 - 1
                    ],
                    points3250[
                        i3250
                    ]
                )
        }

        val medianStep3250 =
            medianFloat3250(
                steps3250
            )
                .takeIf {
                    it.isFinite() &&
                            it > 0f
                }
                ?: return 0f

        val maxStep3250 =
            steps3250
                .maxOrNull()
                ?.takeIf {
                    it.isFinite()
                }
                ?: return 0f

        return (
                1f -
                        (
                                (
                                        maxStep3250 -
                                                medianStep3250
                                        ) /
                                        max(
                                            1f,
                                            medianStep3250 *
                                                    8f
                                        )
                                )
                )
            .coerceIn(
                0f,
                1f
            )
    }

    private fun tangentAtEndpointDeg3250(
        pts3250: List<PointF>,
        useStart3250: Boolean,
        sampleCount3250: Int
    ): Float? {

        if (pts3250.size < 2) {
            return null
        }

        val k3250 =
            sampleCount3250
                .coerceAtLeast(1)
                .coerceAtMost(
                    pts3250.lastIndex
                )

        val a3250: PointF
        val b3250: PointF

        if (useStart3250) {

            a3250 =
                pts3250[0]

            b3250 =
                pts3250[
                    k3250
                ]

        } else {

            a3250 =
                pts3250[
                    pts3250.lastIndex -
                            k3250
                ]

            b3250 =
                pts3250[
                    pts3250.lastIndex
                ]
        }

        val dx3250 =
            b3250.x -
                    a3250.x

        val dy3250 =
            b3250.y -
                    a3250.y

        if (
            abs(dx3250) < 1e-6f &&
            abs(dy3250) < 1e-6f
        ) {
            return null
        }

        var deg3250 =
            atan2(
                dy3250,
                dx3250
            ) *
                    180f /
                    PI.toFloat()

        while (deg3250 < 0f) {
            deg3250 += 360f
        }

        while (deg3250 >= 360f) {
            deg3250 -= 360f
        }

        return deg3250
    }

    private fun undirectedAngleDiffDeg3250(
        aDeg3250: Float,
        bDeg3250: Float
    ): Float {

        var d3250 =
            abs(
                aDeg3250 -
                        bDeg3250
            ) % 360f

        if (
            d3250 > 180f
        ) {
            d3250 =
                360f -
                        d3250
        }

        return min(
            d3250,
            abs(
                180f -
                        d3250
            )
        )
    }

    private fun PointF.copy3250(): PointF =
        PointF(
            x,
            y
        )

    private fun formatRectF3250(
        r3250: RectF?
    ): String =
        if (r3250 == null) {

            "{null}"

        } else {

            "{l=%.1f,t=%.1f,r=%.1f,b=%.1f,w=%.1f,h=%.1f}"
                .format(
                    Locale.US,
                    r3250.left,
                    r3250.top,
                    r3250.right,
                    r3250.bottom,
                    r3250.width(),
                    r3250.height()
                )
        }

    private fun formatPointF3250(
        p3250: PointF?
    ): String =
        p3250?.let {

            "(%.1f,%.1f)"
                .format(
                    Locale.US,
                    it.x,
                    it.y
                )

        } ?: "null"

    private fun fmtNullable13250(
        v3250: Float?
    ): String =
        if (
            v3250 != null &&
            v3250.isFinite()
        ) {

            "%.1f".format(
                Locale.US,
                v3250
            )

        } else {

            "NA"
        }

    private fun fmt13250(
        v3250: Float
    ): String =
        if (v3250.isFinite()) {

            "%.1f".format(
                Locale.US,
                v3250
            )

        } else {

            "NaN"
        }

    private fun fmt33250(
        v3250: Float
    ): String =
        if (v3250.isFinite()) {

            "%.3f".format(
                Locale.US,
                v3250
            )

        } else {

            "NaN"
        }
}
