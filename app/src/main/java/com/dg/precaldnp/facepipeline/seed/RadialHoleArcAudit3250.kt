package com.dg.precaldnp.facepipeline.seed

import android.util.Log
import kotlin.math.abs


private const val ARC_AUDIT_TAG_3250 = "ArcAuditV7"

/*
 * ============================================================
 * CONTRATO FÍSICO V7
 * ============================================================
 *
 * TODA regla geométrica nace en mm.
 *
 * Los px existen solamente porque los contactos FIRST vienen
 * de la imagen en coordenadas XY.
 *
 * PARED:
 *
 * - Sólo FIRST aceptados.
 * - Banda X TOTAL máxima: 0.30 mm.
 * - Por lo tanto:
 *      X candidato ± 0.15 mm.
 * - Dentro de esa banda deben existir al menos 2 Y distintas.
 * - Dos Y separadas <= 0.30 mm se consideran el mismo nivel Y.
 * - Se conservan TODOS los Y reales distintos.
 * - Ymin = menor Y observado.
 * - Ymax = mayor Y observado.
 * - deltaY = Ymax - Ymin.
 * - Un hueco entre Ymin/Ymax NO invalida la pared.
 * - NO se exige continuidad pixel a pixel en Y.
 * - La pared NO necesita progresión en X para existir.
 * - Después de existir, sí se audita continuidad de Ymin/Ymax
 *   hacia el interior para decidir si es límite real de una curva.
 *
 * EMPAREJAMIENTO:
 *
 * - LEFT y RIGHT sólo pueden formar par si tienen FIRST
 *   en la misma línea Y física (tolerancia en mm).
 * - Las X de esos FIRST reales determinan el ancho.
 * - HBOX decide qué par horizontal es coherente.
 * - px/mm final:
 *
 *      (rightFIRST.x - leftFIRST.x) / HBOX_mm
 *
 * pxPerMmGuess sirve solamente para convertir inicialmente
 * reglas físicas mm -> px y para guiar la búsqueda HBOX.
 */
private const val ARC_WALL_BAND_TOTAL_MM_3250 = 0.30f
private const val ARC_WALL_HALF_BAND_MM_3250 = 0.15f

private const val ARC_DISTINCT_Y_MERGE_MM_3250 = 0.30f
private const val ARC_MIN_DISTINCT_Y_CONTACTS_3250 = 2

/* LEFT y RIGHT sólo forman HBOX si tienen FIRST en la misma línea Y física. */
private const val ARC_COMMON_Y_TOL_MM_3250 = ARC_DISTINCT_Y_MERGE_MM_3250


/** Contacto XY exacto usado por el auditor. */
data class RadialHoleArcContactAudit3250(
    val xPx3250: Float,
    val yPx3250: Float,
    val sourcePolyIndex3250: Int,
    val sourceSegIndex3250: Int,
    val hitRank3250: Int,
    val rayIndex3250: Int,
    val rPx3250: Float,
    val accepted3250: Boolean,
    val reason3250: String,
    val orientation3250: String,
    val rayZone3250: String
)


/**
 * Una "columna" V7 ya no significa progresión horizontal.
 *
 * Representa UNA hipótesis de pared:
 *
 * - todos sus FIRST están contenidos en una banda X
 *   total <= 0.30 mm;
 * - tiene >=2 Y físicamente distintas;
 * - impactYs contiene TODOS los Y distintos observados.
 */
data class RadialHoleArcVerticalColumnAudit3250(
    val xPx3250: Float,
    val impactYs3250: List<Float>,
    val topY3250: Float,
    val bottomY3250: Float,
    val deltaYPx3250: Float,
    val intermediateYs3250: List<Float> = emptyList(),
    val contacts3250: List<RadialHoleArcContactAudit3250> = emptyList()
)


data class RadialHoleArcSideLimitAudit3250(
    val side3250: String,
    val mode3250: String,
    val xPx3250: Float,
    val yPx3250: Float,
    val convergenceDeltaYPx3250: Float,
    val convergenceTolYPx3250: Float,
    val yAuditHalfSpanPx3250: Float,
    val serrationTolPx3250: Float,
    val serrationRows3250: Int,
    val serrationInlierRows3250: Int,
    val serrationOutlierRows3250: Int,
    val serrationMedianResidualPx3250: Float,
    val serrationP90ResidualPx3250: Float,
    val serrationMaxResidualPx3250: Float,
    val reason3250: String
)


/*
 * Se conservan los campos históricos para no romper
 * RadialHoleWidthCandidate3250 ni logs externos.
 *
 * En V7 actual:
 *
 * progressionScore = coherencia Ymin/Ymax hacia el interior
 * valleyDepth       = apertura neta de la curva (diagnóstico)
 * continuityColumns = muestras de curva usadas
 * continuitySpanX   = tramo de continuidad hacia el interior
 */
data class RadialHoleArcWallCandidateAudit3250(
    val xPx3250: Float,
    val yPx3250: Float,
    val deltaYPx3250: Float,
    val progressionLeftScore3250: Float,
    val progressionRightScore3250: Float,
    val progressionScore3250: Float,
    val valleyDepthPx3250: Float,
    val sourceColumnIndex3250: Int,
    val sideHint3250: String = "UNKNOWN",
    val continuityColumns3250: Int = 0,
    val continuitySpanXPx3250: Float = Float.NaN,
    val continuityMaxGapXPx3250: Float = Float.NaN,
    val continuityJustified3250: Boolean = false,
    val continuityReason3250: String = "unclassified",
    val justifiedGapCount3250: Int = 0,
    val maxJustifiedGapPx3250: Float = 0f,
    val maxGapResidualPx3250: Float = Float.NaN
)


data class RadialHoleArcLimitsAudit3250(
    val auditOnly3250: Boolean = true,
    val authority3250: Boolean = false,
    val selectedForMetrics3250: Boolean = false,
    val available3250: Boolean,
    val eye3250: String,
    val leftLimit3250: RadialHoleArcSideLimitAudit3250?,
    val rightLimit3250: RadialHoleArcSideLimitAudit3250?,
    val hboxWidthPx3250: Float,
    val pxPerMmAudit3250: Float,
    val verticalColumns3250: List<RadialHoleArcVerticalColumnAudit3250>,
    val intermediateImpactCount3250: Int,
    val authorizedRunCount3250: Int,
    val authorizedDensePointCount3250: Int,
    val reason3250: String,
    val contactTrackCount3250: Int = authorizedRunCount3250,
    val contactCount3250: Int = authorizedDensePointCount3250,
    val wallCandidates3250: List<RadialHoleArcWallCandidateAudit3250> = emptyList(),
    val pairCandidateCount3250: Int = 0
)


fun emptyArcLimitsAudit3250(
    input3250: RadialHoleWidthInputProposal3250,
    reason3250: String,
    contactTrackCount3250: Int = 0,
    contactCount3250: Int = 0
): RadialHoleArcLimitsAudit3250 =
    RadialHoleArcLimitsAudit3250(
        available3250 = false,
        eye3250 = input3250.eye3250,
        leftLimit3250 = null,
        rightLimit3250 = null,
        hboxWidthPx3250 = Float.NaN,
        pxPerMmAudit3250 = Float.NaN,
        verticalColumns3250 = emptyList(),
        intermediateImpactCount3250 = 0,
        authorizedRunCount3250 = contactTrackCount3250,
        authorizedDensePointCount3250 = contactCount3250,
        reason3250 = reason3250,
        contactTrackCount3250 = contactTrackCount3250,
        contactCount3250 = contactCount3250,
        wallCandidates3250 = emptyList(),
        pairCandidateCount3250 = 0
    )


private data class ArcCurveContinuity3250(
    val valid3250: Boolean,
    val score3250: Float,
    val sampleCount3250: Int,
    val spanMm3250: Float,
    val maxGapMm3250: Float,
    val gapCount3250: Int,
    val maxReverseMm3250: Float,
    val openingMm3250: Float,
    val reason3250: String
)


private data class ArcCommonYMatch3250(
    val leftContact3250: RadialHoleArcContactAudit3250,
    val rightContact3250: RadialHoleArcContactAudit3250,
    val yDeltaMm3250: Float,
    val meanYPx3250: Float
)


private data class ArcAuditPair3250(
    val left3250: RadialHoleArcWallCandidateAudit3250,
    val right3250: RadialHoleArcWallCandidateAudit3250,
    val leftMeasureContact3250: RadialHoleArcContactAudit3250,
    val rightMeasureContact3250: RadialHoleArcContactAudit3250,
    val widthPx3250: Float,
    val widthErrFrac3250: Float,
    val commonYDeltaMm3250: Float,
    val commonYMeanPx3250: Float,
    val commonYMatchCount3250: Int
)


private fun arcMedian3250(
    values3250: List<Float>
): Float {

    val clean3250 =
        values3250
            .filter {
                it.isFinite()
            }
            .sorted()

    if (clean3250.isEmpty()) {
        return Float.NaN
    }

    val mid3250 =
        clean3250.size / 2

    return if (
        clean3250.size % 2 == 1
    ) {

        clean3250[mid3250]

    } else {

        (
                clean3250[mid3250 - 1] +
                        clean3250[mid3250]
                ) * 0.5f
    }
}


private fun arcP90_3250(
    values3250: List<Float>
): Float {

    val clean3250 =
        values3250
            .filter {
                it.isFinite()
            }
            .sorted()

    if (clean3250.isEmpty()) {
        return Float.NaN
    }

    val index3250 =
        (
                (clean3250.size - 1) *
                        0.90f
                )
            .toInt()
            .coerceIn(
                0,
                clean3250.lastIndex
            )

    return clean3250[index3250]
}


private fun arcToAuditContact3250(
    c3250: RadialHoleContactProposal3250
): RadialHoleArcContactAudit3250 =
    RadialHoleArcContactAudit3250(
        xPx3250 = c3250.x3250,
        yPx3250 = c3250.y3250,
        sourcePolyIndex3250 = c3250.sourcePolyIndex3250,
        sourceSegIndex3250 = c3250.sourceSegIndex3250,
        hitRank3250 = c3250.hitRank3250,
        rayIndex3250 = c3250.rayIndex3250,
        rPx3250 = c3250.rPx3250,
        accepted3250 = c3250.accepted3250,
        reason3250 = c3250.reason3250,
        orientation3250 = c3250.orientation3250,
        rayZone3250 = c3250.rayZone3250
    )


/*
 * ============================================================
 * ENTRADA DEL AUDITOR
 * ============================================================
 *
 * Sólo FIRST aceptados.
 */
private fun arcRawContacts3250(
    input3250: RadialHoleWidthInputProposal3250
): List<RadialHoleContactProposal3250> =
    input3250.firstContacts3250
        .filter { contact3250 ->

            contact3250.accepted3250 &&
                    contact3250.hitRank3250 == 1 &&
                    contact3250.x3250.isFinite() &&
                    contact3250.y3250.isFinite()
        }


/*
 * ============================================================
 * Y DISTINTOS
 * ============================================================
 *
 * La tolerancia se define EN MM.
 *
 * No existe ningún 1.25 px hardcodeado.
 *
 * Dos Y dentro de una banda TOTAL <=0.30 mm
 * representan el mismo nivel Y.
 *
 * Siempre conservamos un contacto REAL como representante.
 */
private fun arcDistinctYContacts3250(
    contacts3250: List<RadialHoleContactProposal3250>,
    mergeTolMm3250: Float,
    pxPerMm3250: Float
): List<RadialHoleContactProposal3250> {

    if (
        contacts3250.isEmpty() ||
        !mergeTolMm3250.isFinite() ||
        mergeTolMm3250 < 0f ||
        !pxPerMm3250.isFinite() ||
        pxPerMm3250 <= 0f
    ) {
        return emptyList()
    }

    /*
     * Derivado operativo.
     * La regla física sigue siendo mergeTolMm3250.
     */
    val mergeTolPx3250 =
        mergeTolMm3250 *
                pxPerMm3250

    val sorted3250 =
        contacts3250
            .filter {
                it.y3250.isFinite()
            }
            .sortedBy {
                it.y3250
            }

    if (sorted3250.isEmpty()) {
        return emptyList()
    }

    val groups3250 =
        ArrayList<
                MutableList<RadialHoleContactProposal3250>
                >()

    var current3250 =
        ArrayList<RadialHoleContactProposal3250>()

    var groupMinY3250 =
        Float.NaN

    fun commit3250() {

        if (current3250.isNotEmpty()) {
            groups3250 +=
                current3250
        }

        current3250 =
            ArrayList()

        groupMinY3250 =
            Float.NaN
    }

    for (
    c3250 in
    sorted3250
    ) {

        if (current3250.isEmpty()) {

            current3250 +=
                c3250

            groupMinY3250 =
                c3250.y3250

            continue
        }

        /*
         * IMPORTANTE:
         *
         * No hacemos chaining Y1->Y2->Y3.
         *
         * El grupo COMPLETO debe ocupar <= mergeTolMm.
         */
        val totalYSpanPx3250 =
            c3250.y3250 -
                    groupMinY3250

        if (
            totalYSpanPx3250 <=
            mergeTolPx3250
        ) {

            current3250 +=
                c3250

        } else {

            commit3250()

            current3250 +=
                c3250

            groupMinY3250 =
                c3250.y3250
        }
    }

    commit3250()

    return groups3250
        .mapNotNull { group3250 ->

            if (group3250.isEmpty()) {
                return@mapNotNull null
            }

            val medianY3250 =
                arcMedian3250(
                    group3250.map {
                        it.y3250
                    }
                )

            group3250
                .minWithOrNull(
                    compareBy<
                            RadialHoleContactProposal3250
                            > {
                        abs(
                            it.y3250 -
                                    medianY3250
                        )
                    }
                        .thenBy {
                            it.rPx3250
                        }
                )
        }
        .sortedBy {
            it.y3250
        }
}


/*
 * ============================================================
 * CANDIDATAS DE PARED X
 * ============================================================
 *
 * No usamos grilla fija.
 *
 * Probamos ventanas reales sobre los FIRST ordenados por X.
 *
 * Para CADA ventana:
 *
 *      maxX - minX <= 0.30 mm
 *
 * Su candidato X es:
 *
 *      (minX + maxX) / 2
 *
 * Por construcción:
 *
 *      cada FIRST queda <= ±0.15 mm del candidato.
 *
 * Dentro de la banda exigimos >=2 Y físicamente distintas.
 *
 * NO importa si existe un hueco grande entre Ymin y Ymax.
 */
private fun arcVerticalColumns3250(
    input3250: RadialHoleWidthInputProposal3250,
    pxPerMm3250: Float
): List<RadialHoleArcVerticalColumnAudit3250> {

    val contacts3250 =
        arcRawContacts3250(
            input3250
        )
            .sortedBy {
                it.x3250
            }

    if (contacts3250.isEmpty()) {
        return emptyList()
    }

    /*
     * Conversión local mm -> px.
     *
     * NO es un parámetro geométrico en px.
     */
    val wallBandTotalPx3250 =
        ARC_WALL_BAND_TOTAL_MM_3250 *
                pxPerMm3250

    val wallHalfBandPx3250 =
        ARC_WALL_HALF_BAND_MM_3250 *
                pxPerMm3250

    val out3250 =
        ArrayList<
                RadialHoleArcVerticalColumnAudit3250
                >()

    var right3250 =
        0

    for (
    left3250 in
    contacts3250.indices
    ) {

        if (
            right3250 <
            left3250
        ) {
            right3250 =
                left3250
        }

        while (
            right3250 + 1 <
            contacts3250.size
        ) {

            val candidateRight3250 =
                contacts3250[
                    right3250 + 1
                ]

            val minX3250 =
                contacts3250[
                    left3250
                ].x3250

            val totalSpanPx3250 =
                candidateRight3250.x3250 -
                        minX3250

            if (
                totalSpanPx3250 <=
                wallBandTotalPx3250
            ) {

                right3250++

            } else {

                break
            }
        }

        if (
            right3250 <
            left3250
        ) {
            continue
        }

        val band3250 =
            contacts3250.subList(
                left3250,
                right3250 + 1
            )

        if (band3250.isEmpty()) {
            continue
        }

        val minX3250 =
            band3250
                .minOf {
                    it.x3250
                }

        val maxX3250 =
            band3250
                .maxOf {
                    it.x3250
                }

        val xSpanPx3250 =
            maxX3250 -
                    minX3250

        val xSpanMm3250 =
            xSpanPx3250 /
                    pxPerMm3250

        /*
         * Autoridad física:
         *
         * banda X TOTAL <=0.30 mm.
         */
        if (
            !xSpanMm3250.isFinite() ||
            xSpanMm3250 >
            ARC_WALL_BAND_TOTAL_MM_3250
        ) {
            continue
        }

        val xCandidate3250 =
            (
                    minX3250 +
                            maxX3250
                    ) * 0.5f

        /*
         * Verificación explícita del contrato ±0.15 mm.
         */
        val allInsideHalfBand3250 =
            band3250.all { contact3250 ->

                abs(
                    contact3250.x3250 -
                            xCandidate3250
                ) <=
                        wallHalfBandPx3250
            }

        if (!allInsideHalfBand3250) {
            continue
        }

        /*
         * Conservamos TODOS los Y físicamente distintos.
         */
        val realY3250 =
            arcDistinctYContacts3250(
                contacts3250 =
                    band3250,
                mergeTolMm3250 =
                    ARC_DISTINCT_Y_MERGE_MM_3250,
                pxPerMm3250 =
                    pxPerMm3250
            )

        if (
            realY3250.size <
            ARC_MIN_DISTINCT_Y_CONTACTS_3250
        ) {
            continue
        }

        val top3250 =
            realY3250.first()

        val bottom3250 =
            realY3250.last()

        val deltaYPx3250 =
            bottom3250.y3250 -
                    top3250.y3250

        if (
            !deltaYPx3250.isFinite() ||
            deltaYPx3250 <= 0f
        ) {
            continue
        }

        /*
         * HUECOS EN Y:
         *
         * No se evalúan.
         *
         * Sólo interesa:
         *
         *      Ymin
         *      Ymax
         *      cantidad de Y distintos
         */
        val impactYs3250 =
            realY3250.map {
                it.y3250
            }

        val intermediateYs3250 =
            if (
                realY3250.size > 2
            ) {

                realY3250
                    .subList(
                        1,
                        realY3250.lastIndex
                    )
                    .map {
                        it.y3250
                    }

            } else {

                emptyList()
            }

        out3250 +=
            RadialHoleArcVerticalColumnAudit3250(
                xPx3250 =
                    xCandidate3250,

                impactYs3250 =
                    impactYs3250,

                topY3250 =
                    top3250.y3250,

                bottomY3250 =
                    bottom3250.y3250,

                deltaYPx3250 =
                    deltaYPx3250,

                intermediateYs3250 =
                    intermediateYs3250,

                /*
                 * Guardamos TODOS los FIRST reales de la banda.
                 * impactYs contiene los niveles Y físicamente distintos.
                 * contacts se usa luego para encontrar el corte horizontal real.
                 */
                contacts3250 =
                    band3250.map {
                        arcToAuditContact3250(
                            it
                        )
                    }
            )
    }

    /*
     * Solamente quitamos hipótesis EXACTAMENTE duplicadas.
     *
     * No imponemos una nueva tolerancia geométrica escondida.
     */
    return out3250
        .distinctBy {
            listOf(
                it.xPx3250.toBits(),
                it.topY3250.toBits(),
                it.bottomY3250.toBits(),
                it.impactYs3250.size
            )
        }
        .sortedBy {
            it.xPx3250
        }
}


/*
 * ============================================================
 * PAREDES CANDIDATAS
 * ============================================================
 *
 * Una banda X válida YA ES una candidata de pared.
 *
 * No camina en X.
 * No busca progression.
 * No busca contraction.
 * No busca slope.
 * No justifica gaps X.
 *
 * Cada candidata se prueba como LEFT y como RIGHT.
 *
 * La coherencia HBOX decide posteriormente qué lado representa.
 */
private fun arcCurveContinuityFromWall3250(
    input3250: RadialHoleWidthInputProposal3250,
    columns3250: List<RadialHoleArcVerticalColumnAudit3250>,
    startIndex3250: Int,
    step3250: Int,
    pxPerMm3250: Float
): ArcCurveContinuity3250 {

    fun invalid3250(
        reason3250: String
    ): ArcCurveContinuity3250 =
        ArcCurveContinuity3250(
            valid3250 = false,
            score3250 = 0f,
            sampleCount3250 = 0,
            spanMm3250 = 0f,
            maxGapMm3250 = 0f,
            gapCount3250 = 0,
            maxReverseMm3250 = Float.NaN,
            openingMm3250 = Float.NaN,
            reason3250 = reason3250
        )

    if (
        startIndex3250 !in columns3250.indices ||
        (step3250 != 1 && step3250 != -1) ||
        !pxPerMm3250.isFinite() ||
        pxPerMm3250 <= 0f
    ) {
        return invalid3250("curve_invalid_input")
    }

    val minSpanMm3250 =
        input3250.arcLimitsAuditMinContinuitySpanMm3250

    val maxGapMm3250 =
        input3250.arcLimitsAuditMaxContinuityGapMm3250

    val reverseTolMm3250 =
        input3250.arcLimitsAuditGapResidualMm3250

    val minScore3250 =
        input3250.arcLimitsAuditMinProgressionScore3250

    if (
        !minSpanMm3250.isFinite() ||
        minSpanMm3250 <= 0f ||
        !maxGapMm3250.isFinite() ||
        maxGapMm3250 <= 0f ||
        !reverseTolMm3250.isFinite() ||
        reverseTolMm3250 < 0f ||
        !minScore3250.isFinite() ||
        minScore3250 !in 0f..1f
    ) {
        return invalid3250("curve_invalid_mm_config")
    }

    val start3250 =
        columns3250[startIndex3250]

    var previousSample3250 =
        start3250

    var lastSample3250 =
        start3250

    var sampleCount3250 = 1
    var evaluatedSteps3250 = 0
    var goodSteps3250 = 0
    var maxGapSeenMm3250 = 0f
    var gapCount3250 = 0
    var maxReverseMm3250 = 0f

    /*
     * Las columnas son ventanas deslizantes. Para que una nueva ventana
     * cuente como nueva muestra de curva debe avanzar al menos una banda
     * física completa: 0.30 mm.
     */
    val minSampleAdvanceMm3250 =
        ARC_WALL_BAND_TOTAL_MM_3250

    var index3250 =
        startIndex3250 + step3250

    while (index3250 in columns3250.indices) {

        val next3250 =
            columns3250[index3250]

        val advanceMm3250 =
            abs(
                next3250.xPx3250 -
                        previousSample3250.xPx3250
            ) / pxPerMm3250

        if (!advanceMm3250.isFinite()) {
            index3250 += step3250
            continue
        }

        if (advanceMm3250 < minSampleAdvanceMm3250) {
            index3250 += step3250
            continue
        }

        if (advanceMm3250 > maxGapMm3250) {
            break
        }

        val topStepMm3250 =
            (next3250.topY3250 - previousSample3250.topY3250) /
                    pxPerMm3250

        val bottomStepMm3250 =
            (next3250.bottomY3250 - previousSample3250.bottomY3250) /
                    pxPerMm3250

        if (
            !topStepMm3250.isFinite() ||
            !bottomStepMm3250.isFinite()
        ) {
            index3250 += step3250
            continue
        }

        /*
         * Al avanzar hacia el interior del aro:
         * TOP debería mantenerse o subir en imagen => Y no aumenta.
         * BOTTOM debería mantenerse o bajar => Y no disminuye.
         * Se permite una reversión local pequeña definida en mm.
         */
        val topReverseMm3250 =
            maxOf(0f, topStepMm3250)

        val bottomReverseMm3250 =
            maxOf(0f, -bottomStepMm3250)

        val worstReverseMm3250 =
            maxOf(
                topReverseMm3250,
                bottomReverseMm3250
            )

        evaluatedSteps3250++

        if (worstReverseMm3250 <= reverseTolMm3250) {
            goodSteps3250++
        }

        maxReverseMm3250 =
            maxOf(
                maxReverseMm3250,
                worstReverseMm3250
            )

        maxGapSeenMm3250 =
            maxOf(
                maxGapSeenMm3250,
                advanceMm3250
            )

        if (advanceMm3250 > ARC_WALL_BAND_TOTAL_MM_3250) {
            gapCount3250++
        }

        sampleCount3250++
        previousSample3250 = next3250
        lastSample3250 = next3250

        val totalSpanMm3250 =
            abs(
                lastSample3250.xPx3250 -
                        start3250.xPx3250
            ) / pxPerMm3250

        if (totalSpanMm3250 >= minSpanMm3250) {
            break
        }

        index3250 += step3250
    }

    val spanMm3250 =
        abs(
            lastSample3250.xPx3250 -
                    start3250.xPx3250
        ) / pxPerMm3250

    if (
        !spanMm3250.isFinite() ||
        spanMm3250 < minSpanMm3250
    ) {
        return ArcCurveContinuity3250(
            valid3250 = false,
            score3250 = 0f,
            sampleCount3250 = sampleCount3250,
            spanMm3250 = spanMm3250,
            maxGapMm3250 = maxGapSeenMm3250,
            gapCount3250 = gapCount3250,
            maxReverseMm3250 = maxReverseMm3250,
            openingMm3250 = Float.NaN,
            reason3250 = "curve_insufficient_inward_span"
        )
    }

    val score3250 =
        if (evaluatedSteps3250 > 0) {
            goodSteps3250.toFloat() /
                    evaluatedSteps3250.toFloat()
        } else {
            0f
        }

    val openingMm3250 =
        (lastSample3250.deltaYPx3250 - start3250.deltaYPx3250) /
                pxPerMm3250

    val valid3250 =
        score3250 >= minScore3250

    return ArcCurveContinuity3250(
        valid3250 = valid3250,
        score3250 = score3250,
        sampleCount3250 = sampleCount3250,
        spanMm3250 = spanMm3250,
        maxGapMm3250 = maxGapSeenMm3250,
        gapCount3250 = gapCount3250,
        maxReverseMm3250 = maxReverseMm3250,
        openingMm3250 = openingMm3250,
        reason3250 =
            if (valid3250) {
                "ymin_ymax_curve_progression_ok"
            } else {
                "ymin_ymax_curve_progression_low_score"
            }
    )
}


/*
 * ============================================================
 * PAREDES LÍMITE CANDIDATAS
 * ============================================================
 *
 * 1) La pared existe por FIRST + banda X <=0.30 mm + >=2 Y.
 * 2) Después se exige continuidad Ymin/Ymax hacia el interior.
 *
 * LEFT  -> interior +X
 * RIGHT -> interior -X
 */
private fun arcWallCandidates3250(
    input3250: RadialHoleWidthInputProposal3250,
    columns3250: List<RadialHoleArcVerticalColumnAudit3250>,
    pxPerMm3250: Float
): List<RadialHoleArcWallCandidateAudit3250> {

    if (
        columns3250.isEmpty() ||
        !pxPerMm3250.isFinite() ||
        pxPerMm3250 <= 0f
    ) {
        return emptyList()
    }

    val out3250 =
        ArrayList<RadialHoleArcWallCandidateAudit3250>()

    var leftAccepted3250 = 0
    var rightAccepted3250 = 0
    var leftRejected3250 = 0
    var rightRejected3250 = 0

    fun buildCandidate3250(
        column3250: RadialHoleArcVerticalColumnAudit3250,
        index3250: Int,
        side3250: String,
        curve3250: ArcCurveContinuity3250
    ): RadialHoleArcWallCandidateAudit3250 {

        val openingPx3250 =
            if (curve3250.openingMm3250.isFinite()) {
                curve3250.openingMm3250 * pxPerMm3250
            } else {
                Float.NaN
            }

        return RadialHoleArcWallCandidateAudit3250(
            xPx3250 = column3250.xPx3250,
            yPx3250 = column3250.topY3250,
            deltaYPx3250 = column3250.deltaYPx3250,

            progressionLeftScore3250 =
                if (side3250 == "LEFT_WALL") {
                    curve3250.score3250
                } else {
                    0f
                },

            progressionRightScore3250 =
                if (side3250 == "RIGHT_WALL") {
                    curve3250.score3250
                } else {
                    0f
                },

            progressionScore3250 =
                curve3250.score3250,

            /* Campo legado: apertura neta de la curva, sólo diagnóstico. */
            valleyDepthPx3250 =
                openingPx3250,

            sourceColumnIndex3250 =
                index3250,

            sideHint3250 =
                side3250,

            /* Cantidad de muestras reales usadas para demostrar continuidad. */
            continuityColumns3250 =
                curve3250.sampleCount3250,

            /* Campos guardados en px sólo por compatibilidad de la data class. */
            continuitySpanXPx3250 =
                curve3250.spanMm3250 * pxPerMm3250,

            continuityMaxGapXPx3250 =
                curve3250.maxGapMm3250 * pxPerMm3250,

            continuityJustified3250 =
                curve3250.valid3250,

            continuityReason3250 =
                curve3250.reason3250,

            justifiedGapCount3250 =
                curve3250.gapCount3250,

            maxJustifiedGapPx3250 =
                curve3250.maxGapMm3250 * pxPerMm3250,

            /* Máxima reversión local observada de TOP/BOTTOM. */
            maxGapResidualPx3250 =
                if (curve3250.maxReverseMm3250.isFinite()) {
                    curve3250.maxReverseMm3250 * pxPerMm3250
                } else {
                    Float.NaN
                }
        )
    }

    for (index3250 in columns3250.indices) {

        val column3250 =
            columns3250[index3250]

        if (
            column3250.impactYs3250.size <
            ARC_MIN_DISTINCT_Y_CONTACTS_3250
        ) {
            continue
        }

        val contactXs3250 =
            column3250.contacts3250
                .map { it.xPx3250 }
                .filter { it.isFinite() }

        if (contactXs3250.isEmpty()) {
            continue
        }

        val minX3250 =
            contactXs3250.minOrNull() ?: continue

        val maxX3250 =
            contactXs3250.maxOrNull() ?: continue

        val xSpanMm3250 =
            (maxX3250 - minX3250) /
                    pxPerMm3250

        if (
            !xSpanMm3250.isFinite() ||
            xSpanMm3250 > ARC_WALL_BAND_TOTAL_MM_3250
        ) {
            continue
        }

        val leftCurve3250 =
            arcCurveContinuityFromWall3250(
                input3250 = input3250,
                columns3250 = columns3250,
                startIndex3250 = index3250,
                step3250 = +1,
                pxPerMm3250 = pxPerMm3250
            )

        if (leftCurve3250.valid3250) {
            out3250 +=
                buildCandidate3250(
                    column3250 = column3250,
                    index3250 = index3250,
                    side3250 = "LEFT_WALL",
                    curve3250 = leftCurve3250
                )
            leftAccepted3250++
        } else {
            leftRejected3250++
        }

        val rightCurve3250 =
            arcCurveContinuityFromWall3250(
                input3250 = input3250,
                columns3250 = columns3250,
                startIndex3250 = index3250,
                step3250 = -1,
                pxPerMm3250 = pxPerMm3250
            )

        if (rightCurve3250.valid3250) {
            out3250 +=
                buildCandidate3250(
                    column3250 = column3250,
                    index3250 = index3250,
                    side3250 = "RIGHT_WALL",
                    curve3250 = rightCurve3250
                )
            rightAccepted3250++
        } else {
            rightRejected3250++
        }
    }

    Log.d(
        ARC_AUDIT_TAG_3250,
        "ARC_CURVE_RESULT3250[${input3250.eye3250}] " +
                "bands=${columns3250.size} " +
                "leftAccepted=$leftAccepted3250 " +
                "leftRejected=$leftRejected3250 " +
                "rightAccepted=$rightAccepted3250 " +
                "rightRejected=$rightRejected3250 " +
                "minSpanMm=${"%.3f".format(input3250.arcLimitsAuditMinContinuitySpanMm3250)} " +
                "maxGapMm=${"%.3f".format(input3250.arcLimitsAuditMaxContinuityGapMm3250)} " +
                "reverseTolMm=${"%.3f".format(input3250.arcLimitsAuditGapResidualMm3250)} " +
                "minScore=${"%.3f".format(input3250.arcLimitsAuditMinProgressionScore3250)}"
    )

    Log.d(
        ARC_AUDIT_TAG_3250,
        "ARC_WALL_RESULT3250[${input3250.eye3250}] " +
                "xBands=${columns3250.size} " +
                "curveQualifiedWalls=${out3250.size} " +
                "wallBandMm=${"%.3f".format(ARC_WALL_BAND_TOTAL_MM_3250)}"
    )

    return out3250
        .sortedBy { it.xPx3250 }
}


/*
 * ============================================================
 * HBOX
 * ============================================================
 *
 * Acá sí enfrentamos pared LEFT vs pared RIGHT.
 *
 * pxPerMmGuess:
 * sólo guía qué pares tienen un ancho razonablemente
 * coherente con HBOX.
 *
 * El px/mm final NO es el guess.
 *
 * Sale de:
 *
 *      widthPx observado / HBOX_mm
 */
private fun arcCommonYMatches3250(
    leftColumn3250: RadialHoleArcVerticalColumnAudit3250,
    rightColumn3250: RadialHoleArcVerticalColumnAudit3250,
    pxPerMm3250: Float
): List<ArcCommonYMatch3250> {

    if (
        !pxPerMm3250.isFinite() ||
        pxPerMm3250 <= 0f
    ) {
        return emptyList()
    }

    val commonYTolPx3250 =
        ARC_COMMON_Y_TOL_MM_3250 *
                pxPerMm3250

    val leftContacts3250 =
        leftColumn3250.contacts3250
            .filter {
                it.accepted3250 &&
                        it.hitRank3250 == 1 &&
                        it.xPx3250.isFinite() &&
                        it.yPx3250.isFinite()
            }
            .sortedBy { it.yPx3250 }

    val rightContacts3250 =
        rightColumn3250.contacts3250
            .filter {
                it.accepted3250 &&
                        it.hitRank3250 == 1 &&
                        it.xPx3250.isFinite() &&
                        it.yPx3250.isFinite()
            }
            .sortedBy { it.yPx3250 }

    if (
        leftContacts3250.isEmpty() ||
        rightContacts3250.isEmpty()
    ) {
        return emptyList()
    }

    val out3250 =
        ArrayList<ArcCommonYMatch3250>()

    var rightStart3250 = 0

    for (leftContact3250 in leftContacts3250) {

        val minAllowedY3250 =
            leftContact3250.yPx3250 - commonYTolPx3250

        val maxAllowedY3250 =
            leftContact3250.yPx3250 + commonYTolPx3250

        while (
            rightStart3250 < rightContacts3250.size &&
            rightContacts3250[rightStart3250].yPx3250 < minAllowedY3250
        ) {
            rightStart3250++
        }

        var rightIndex3250 =
            rightStart3250

        while (rightIndex3250 < rightContacts3250.size) {

            val rightContact3250 =
                rightContacts3250[rightIndex3250]

            if (rightContact3250.yPx3250 > maxAllowedY3250) {
                break
            }

            if (rightContact3250.xPx3250 > leftContact3250.xPx3250) {

                val yDeltaMm3250 =
                    abs(
                        rightContact3250.yPx3250 -
                                leftContact3250.yPx3250
                    ) / pxPerMm3250

                if (yDeltaMm3250 <= ARC_COMMON_Y_TOL_MM_3250) {
                    out3250 +=
                        ArcCommonYMatch3250(
                            leftContact3250 = leftContact3250,
                            rightContact3250 = rightContact3250,
                            yDeltaMm3250 = yDeltaMm3250,
                            meanYPx3250 =
                                (leftContact3250.yPx3250 +
                                        rightContact3250.yPx3250) * 0.5f
                        )
                }
            }

            rightIndex3250++
        }
    }

    return out3250
        .distinctBy {
            listOf(
                it.leftContact3250.xPx3250.toBits(),
                it.leftContact3250.yPx3250.toBits(),
                it.rightContact3250.xPx3250.toBits(),
                it.rightContact3250.yPx3250.toBits()
            )
        }
        .sortedWith(
            compareBy<ArcCommonYMatch3250> {
                it.yDeltaMm3250
            }
                .thenBy {
                    it.meanYPx3250
                }
        )
}


/*
 * ============================================================
 * HBOX CON CORTE HORIZONTAL REAL
 * ============================================================
 *
 * Una pareja LEFT/RIGHT sólo compite si ambas paredes poseen
 * FIRST en la misma línea Y física.
 *
 * El ancho NO sale de los centros X de las bandas.
 * Sale de las X reales de esos FIRST enfrentados:
 *
 *      widthPx = rightFIRST.x - leftFIRST.x
 *
 * y recién después:
 *
 *      px/mm = widthPx / HBOX_mm
 */
private fun arcChoosePairAgainstHbox3250(
    input3250: RadialHoleWidthInputProposal3250,
    candidates3250: List<RadialHoleArcWallCandidateAudit3250>,
    columns3250: List<RadialHoleArcVerticalColumnAudit3250>,
    pxPerMm3250: Float
): Pair<ArcAuditPair3250?, Int> {

    if (
        !input3250.hboxInnerMm3250.isFinite() ||
        input3250.hboxInnerMm3250 <= 0f ||
        !input3250.pxPerMmGuess3250.isFinite() ||
        input3250.pxPerMmGuess3250 <= 0f ||
        !pxPerMm3250.isFinite() ||
        pxPerMm3250 <= 0f
    ) {
        return null to 0
    }

    /* Sólo guía de búsqueda; NO es el px/mm final. */
    val expectedWidthPx3250 =
        input3250.hboxInnerMm3250 *
                input3250.pxPerMmGuess3250

    val leftCandidates3250 =
        candidates3250
            .filter { it.sideHint3250 == "LEFT_WALL" }

    val rightCandidates3250 =
        candidates3250
            .filter { it.sideHint3250 == "RIGHT_WALL" }

    val pairs3250 =
        ArrayList<ArcAuditPair3250>()

    var wallPairsTested3250 = 0
    var wallPairsWithCommonY3250 = 0
    var commonYMatchesTotal3250 = 0

    for (left3250 in leftCandidates3250) {

        val leftColumn3250 =
            columns3250.getOrNull(
                left3250.sourceColumnIndex3250
            ) ?: continue

        for (right3250 in rightCandidates3250) {

            if (right3250.xPx3250 <= left3250.xPx3250) {
                continue
            }

            val rightColumn3250 =
                columns3250.getOrNull(
                    right3250.sourceColumnIndex3250
                ) ?: continue

            wallPairsTested3250++

            val commonYMatches3250 =
                arcCommonYMatches3250(
                    leftColumn3250 = leftColumn3250,
                    rightColumn3250 = rightColumn3250,
                    pxPerMm3250 = pxPerMm3250
                )

            if (commonYMatches3250.isEmpty()) {
                continue
            }

            wallPairsWithCommonY3250++
            commonYMatchesTotal3250 += commonYMatches3250.size

            for (commonY3250 in commonYMatches3250) {

                val leftMeasure3250 =
                    commonY3250.leftContact3250

                val rightMeasure3250 =
                    commonY3250.rightContact3250

                val widthPx3250 =
                    rightMeasure3250.xPx3250 -
                            leftMeasure3250.xPx3250

                if (
                    !widthPx3250.isFinite() ||
                    widthPx3250 <= 0f
                ) {
                    continue
                }

                val widthErrFrac3250 =
                    abs(
                        widthPx3250 -
                                expectedWidthPx3250
                    ) / expectedWidthPx3250

                if (
                    input3250.widthSearchTolFrac3250.isFinite() &&
                    input3250.widthSearchTolFrac3250 > 0f &&
                    widthErrFrac3250 > input3250.widthSearchTolFrac3250
                ) {
                    continue
                }

                pairs3250 +=
                    ArcAuditPair3250(
                        left3250 = left3250,
                        right3250 = right3250,
                        leftMeasureContact3250 = leftMeasure3250,
                        rightMeasureContact3250 = rightMeasure3250,
                        widthPx3250 = widthPx3250,
                        widthErrFrac3250 = widthErrFrac3250,
                        commonYDeltaMm3250 = commonY3250.yDeltaMm3250,
                        commonYMeanPx3250 = commonY3250.meanYPx3250,
                        commonYMatchCount3250 = commonYMatches3250.size
                    )
            }
        }
    }

    Log.d(
        ARC_AUDIT_TAG_3250,
        "ARC_COMMON_Y3250[${input3250.eye3250}] " +
                "wallPairsTested=$wallPairsTested3250 " +
                "wallPairsWithCommonY=$wallPairsWithCommonY3250 " +
                "commonYMatches=$commonYMatchesTotal3250 " +
                "hboxCompatibleSameYPairs=${pairs3250.size} " +
                "commonYTolMm=${"%.3f".format(ARC_COMMON_Y_TOL_MM_3250)}"
    )

    val best3250 =
        pairs3250
            .minWithOrNull(
                compareBy<ArcAuditPair3250> {
                    it.widthErrFrac3250
                }
                    .thenBy {
                        it.commonYDeltaMm3250
                    }
                    .thenByDescending {
                        minOf(
                            it.left3250.progressionScore3250,
                            it.right3250.progressionScore3250
                        )
                    }
                    .thenByDescending {
                        it.commonYMatchCount3250
                    }
                    .thenByDescending {
                        minOf(
                            it.left3250.continuityColumns3250,
                            it.right3250.continuityColumns3250
                        )
                    }
                    .thenByDescending {
                        it.left3250.deltaYPx3250 +
                                it.right3250.deltaYPx3250
                    }
            )

    return best3250 to pairs3250.size
}


private fun arcTrackCount3250(
    columns3250: List<RadialHoleArcVerticalColumnAudit3250>
): Int =
    columns3250
        .flatMap {
            it.contacts3250
        }
        .map {
            it.sourcePolyIndex3250 to
                    it.hitRank3250
        }
        .distinct()
        .size


private fun arcUniqueContactCount3250(
    columns3250: List<RadialHoleArcVerticalColumnAudit3250>
): Int =
    columns3250
        .flatMap {
            it.contacts3250
        }
        .distinctBy {
            listOf(
                it.rayIndex3250,
                it.sourcePolyIndex3250,
                it.sourceSegIndex3250,
                it.hitRank3250
            )
        }
        .size


private fun emptyArcAudit3250(
    input3250: RadialHoleWidthInputProposal3250,
    reason3250: String,
    columns3250: List<RadialHoleArcVerticalColumnAudit3250> = emptyList(),
    candidates3250: List<RadialHoleArcWallCandidateAudit3250> = emptyList(),
    pairCount3250: Int = 0
): RadialHoleArcLimitsAudit3250 {

    val contactCount3250 =
        arcUniqueContactCount3250(
            columns3250
        )

    val trackCount3250 =
        arcTrackCount3250(
            columns3250
        )

    val intermediateImpactCount3250 =
        columns3250
            .sumOf {
                it.intermediateYs3250.size
            }

    return RadialHoleArcLimitsAudit3250(
        available3250 =
            false,

        eye3250 =
            input3250.eye3250,

        leftLimit3250 =
            null,

        rightLimit3250 =
            null,

        hboxWidthPx3250 =
            Float.NaN,

        pxPerMmAudit3250 =
            Float.NaN,

        verticalColumns3250 =
            columns3250,

        intermediateImpactCount3250 =
            intermediateImpactCount3250,

        authorizedRunCount3250 =
            trackCount3250,

        authorizedDensePointCount3250 =
            contactCount3250,

        reason3250 =
            reason3250,

        contactTrackCount3250 =
            trackCount3250,

        contactCount3250 =
            contactCount3250,

        wallCandidates3250 =
            candidates3250,

        pairCandidateCount3250 =
            pairCount3250
    )
}


/*
 * ============================================================
 * AUDITOR V7
 * ============================================================
 */
fun auditRadialHoleArcLimits3250(
    input3250: RadialHoleWidthInputProposal3250
): RadialHoleArcLimitsAudit3250 {

    Log.d(
        ARC_AUDIT_TAG_3250,
        "ARC_AUDIT_BEGIN3250[${input3250.eye3250}] " +
                "enabled=${input3250.arcLimitsAuditEnabled3250} " +
                "firstContacts=${input3250.firstContacts3250.size} " +
                "pxmmGuess=${"%.3f".format(input3250.pxPerMmGuess3250)} " +
                "hboxMm=${"%.3f".format(input3250.hboxInnerMm3250)} " +
                "wallBandTotalMm=${"%.3f".format(ARC_WALL_BAND_TOTAL_MM_3250)} " +
                "wallHalfBandMm=${"%.3f".format(ARC_WALL_HALF_BAND_MM_3250)} " +
                "distinctYMergeMm=${"%.3f".format(ARC_DISTINCT_Y_MERGE_MM_3250)} " +
                "minDistinctY=$ARC_MIN_DISTINCT_Y_CONTACTS_3250"
    )

    if (
        !input3250.arcLimitsAuditEnabled3250
    ) {

        Log.d(
            ARC_AUDIT_TAG_3250,
            "ARC_AUDIT_EXIT3250[${input3250.eye3250}] " +
                    "reason=DISABLED"
        )

        return emptyArcAudit3250(
            input3250 =
                input3250,
            reason3250 =
                "arc_y_audit_disabled"
        )
    }

    /*
     * Como TODAS las reglas físicas están en mm,
     * necesitamos una escala válida para convertirlas
     * a coordenadas de imagen.
     *
     * NO usamos fallback artificial de 5 px/mm.
     */
    val scale3250 =
        input3250.pxPerMmGuess3250

    if (
        !scale3250.isFinite() ||
        scale3250 <= 0f
    ) {

        Log.d(
            ARC_AUDIT_TAG_3250,
            "ARC_AUDIT_EXIT3250[${input3250.eye3250}] " +
                    "pxmmGuess=$scale3250 " +
                    "reason=INVALID_PXMM_GUESS"
        )

        return emptyArcAudit3250(
            input3250 =
                input3250,
            reason3250 =
                "arc_y_audit_invalid_pxmm_guess"
        )
    }

    val rawContacts3250 =
        arcRawContacts3250(
            input3250
        )

    if (rawContacts3250.isEmpty()) {

        Log.d(
            ARC_AUDIT_TAG_3250,
            "ARC_AUDIT_EXIT3250[${input3250.eye3250}] " +
                    "reason=NO_ACCEPTED_FIRST_CONTACTS"
        )

        return emptyArcAudit3250(
            input3250 =
                input3250,
            reason3250 =
                "arc_y_audit_no_accepted_first_contacts"
        )
    }

    val columns3250 =
        arcVerticalColumns3250(
            input3250 =
                input3250,
            pxPerMm3250 =
                scale3250
        )

    Log.d(
        ARC_AUDIT_TAG_3250,
        "ARC_AUDIT_COLUMNS3250[${input3250.eye3250}] " +
                "rawFirst=${rawContacts3250.size} " +
                "xBands=${columns3250.size} " +
                "xMin=${columns3250.minOfOrNull { it.xPx3250 }} " +
                "xMax=${columns3250.maxOfOrNull { it.xPx3250 }} " +
                "wallBandMm=${"%.3f".format(ARC_WALL_BAND_TOTAL_MM_3250)} " +
                "distinctYMergeMm=${"%.3f".format(ARC_DISTINCT_Y_MERGE_MM_3250)}"
    )

    /*
     * Para obtener un ancho necesitamos al menos
     * DOS hipótesis X de pared.
     *
     * Ya NO existe minColumns=5.
     */
    if (
        columns3250.size < 2
    ) {

        Log.d(
            ARC_AUDIT_TAG_3250,
            "ARC_AUDIT_EXIT3250[${input3250.eye3250}] " +
                    "xBands=${columns3250.size} " +
                    "reason=INSUFFICIENT_WALL_BANDS"
        )

        return emptyArcAudit3250(
            input3250 =
                input3250,
            reason3250 =
                "arc_y_audit_insufficient_wall_bands",
            columns3250 =
                columns3250
        )
    }

    val wallCandidates3250 =
        arcWallCandidates3250(
            input3250 =
                input3250,
            columns3250 =
                columns3250,
            pxPerMm3250 =
                scale3250
        )

    Log.d(
        ARC_AUDIT_TAG_3250,
        "ARC_AUDIT_WALLS3250[${input3250.eye3250}] " +
                "xBands=${columns3250.size} " +
                "wallHypotheses=${wallCandidates3250.size}"
    )

    if (
        wallCandidates3250.size < 2
    ) {

        Log.d(
            ARC_AUDIT_TAG_3250,
            "ARC_AUDIT_EXIT3250[${input3250.eye3250}] " +
                    "walls=${wallCandidates3250.size} " +
                    "reason=INSUFFICIENT_WALL_HYPOTHESES"
        )

        return emptyArcAudit3250(
            input3250 =
                input3250,
            reason3250 =
                "arc_y_audit_insufficient_wall_hypotheses",
            columns3250 =
                columns3250,
            candidates3250 =
                wallCandidates3250
        )
    }

    val (
        selectedPair3250,
        pairCount3250
    ) =
        arcChoosePairAgainstHbox3250(
            input3250 =
                input3250,

            candidates3250 =
                wallCandidates3250,

            columns3250 =
                columns3250,

            pxPerMm3250 =
                scale3250
        )

    Log.d(
        ARC_AUDIT_TAG_3250,
        "ARC_AUDIT_PAIRS3250[${input3250.eye3250}] " +
                "wallHypotheses=${wallCandidates3250.size} " +
                "hboxPairs=$pairCount3250 " +
                "selected=${selectedPair3250 != null}"
    )

    if (
        selectedPair3250 == null
    ) {

        Log.d(
            ARC_AUDIT_TAG_3250,
            "ARC_AUDIT_EXIT3250[${input3250.eye3250}] " +
                    "walls=${wallCandidates3250.size} " +
                    "pairs=$pairCount3250 " +
                    "reason=NO_HBOX_COMPATIBLE_WALL_PAIR"
        )

        return emptyArcAudit3250(
            input3250 =
                input3250,
            reason3250 =
                "arc_y_audit_no_hbox_compatible_wall_pair",
            columns3250 =
                columns3250,
            candidates3250 =
                wallCandidates3250,
            pairCount3250 =
                pairCount3250
        )
    }

    /*
     * ========================================================
     * RESULTADO FÍSICO
     * ========================================================
     *
     * Este es EL px/mm auditado.
     *
     * No es pxPerMmGuess.
     */
    val auditWidthPx3250 =
        selectedPair3250.widthPx3250

    val pxPerMmAudit3250 =
        if (
            auditWidthPx3250.isFinite() &&
            auditWidthPx3250 > 0f &&
            input3250.hboxInnerMm3250.isFinite() &&
            input3250.hboxInnerMm3250 > 0f
        ) {

            auditWidthPx3250 /
                    input3250.hboxInnerMm3250

        } else {

            Float.NaN
        }

    val available3250 =
        auditWidthPx3250.isFinite() &&
                auditWidthPx3250 > 0f &&
                pxPerMmAudit3250.isFinite() &&
                pxPerMmAudit3250 > 0f

    if (!available3250) {

        Log.d(
            ARC_AUDIT_TAG_3250,
            "ARC_AUDIT_EXIT3250[${input3250.eye3250}] " +
                    "widthPx=$auditWidthPx3250 " +
                    "pxmm=$pxPerMmAudit3250 " +
                    "reason=INVALID_HBOX_SCALE_RESULT"
        )

        return emptyArcAudit3250(
            input3250 =
                input3250,
            reason3250 =
                "arc_y_audit_invalid_hbox_scale_result",
            columns3250 =
                columns3250,
            candidates3250 =
                wallCandidates3250,
            pairCount3250 =
                pairCount3250
        )
    }

    /*
     * A partir de acá usamos el px/mm AUDITADO sólo para
     * describir físicamente el resultado.
     */
    val localScale3250 =
        pxPerMmAudit3250

    val yHalfSpanPx3250 =
        input3250
            .arcLimitsAuditYHalfSpanMm3250 *
                localScale3250

    /*
     * La tolerancia lateral REAL del candidato es ±0.15 mm.
     */
    val wallHalfBandPx3250 =
        ARC_WALL_HALF_BAND_MM_3250 *
                localScale3250

    fun sideLimit3250(
        side3250: String,
        candidate3250: RadialHoleArcWallCandidateAudit3250,
        measureContact3250: RadialHoleArcContactAudit3250,
        commonYDeltaMm3250: Float,
        commonYMeanPx3250: Float
    ): RadialHoleArcSideLimitAudit3250 {

        val sourceColumn3250 =
            columns3250
                .getOrNull(
                    candidate3250
                        .sourceColumnIndex3250
                )

        val residuals3250 =
            sourceColumn3250
                ?.contacts3250
                ?.map {
                    abs(
                        it.xPx3250 -
                                candidate3250.xPx3250
                    )
                }
                ?.filter {
                    it.isFinite()
                }
                ?: emptyList()

        val inliers3250 =
            residuals3250
                .count {
                    it <= wallHalfBandPx3250
                }

        val outliers3250 =
            residuals3250.size -
                    inliers3250

        return RadialHoleArcSideLimitAudit3250(
            side3250 =
                side3250,

            mode3250 =
                "FIRST_COMMON_Y_HBOX_XLINE",

            xPx3250 =
                measureContact3250.xPx3250,

            /*
             * Ambas paredes se publican sobre la MISMA horizontal.
             * Las X vienen de los FIRST reales enfrentados; Y es el
             * promedio de ambos FIRST dentro de ARC_COMMON_Y_TOL_MM_3250.
             */
            yPx3250 =
                commonYMeanPx3250,

            convergenceDeltaYPx3250 =
                candidate3250.deltaYPx3250,

            /*
             * Campo legado.
             * Ya NO existe una tolerance Y de convergencia.
             */
            convergenceTolYPx3250 =
                Float.NaN,

            /*
             * Campo informativo legado.
             * NO participa en la autoridad de pared.
             */
            yAuditHalfSpanPx3250 =
                yHalfSpanPx3250,

            /*
             * ±0.15 mm convertido con px/mm auditado.
             */
            serrationTolPx3250 =
                wallHalfBandPx3250,

            /*
             * Ahora rows = cantidad real de Y distintos.
             */
            serrationRows3250 =
                residuals3250.size,

            serrationInlierRows3250 =
                inliers3250,

            serrationOutlierRows3250 =
                outliers3250,

            serrationMedianResidualPx3250 =
                arcMedian3250(
                    residuals3250
                ),

            serrationP90ResidualPx3250 =
                arcP90_3250(
                    residuals3250
                ),

            serrationMaxResidualPx3250 =
                residuals3250
                    .maxOrNull()
                    ?: Float.NaN,

            reason3250 =
                candidate3250.continuityReason3250 +
                        "_common_y_hbox_dy_mm_" +
                        "%.3f".format(commonYDeltaMm3250)
        )
    }

    val leftColumn3250 =
        columns3250
            .getOrNull(
                selectedPair3250
                    .left3250
                    .sourceColumnIndex3250
            )

    val rightColumn3250 =
        columns3250
            .getOrNull(
                selectedPair3250
                    .right3250
                    .sourceColumnIndex3250
            )

    val leftDistinctY3250 =
        leftColumn3250
            ?.impactYs3250
            ?.size
            ?: 0

    val rightDistinctY3250 =
        rightColumn3250
            ?.impactYs3250
            ?.size
            ?: 0

    val leftDeltaYMm3250 =
        selectedPair3250.left3250.deltaYPx3250 /
                localScale3250

    val rightDeltaYMm3250 =
        selectedPair3250.right3250.deltaYPx3250 /
                localScale3250

    fun wallBandSpanMm3250(
        column3250: RadialHoleArcVerticalColumnAudit3250?
    ): Float {
        val xs3250 =
            column3250
                ?.contacts3250
                ?.map { it.xPx3250 }
                ?.filter { it.isFinite() }
                ?: emptyList()

        if (xs3250.isEmpty()) {
            return Float.NaN
        }

        return ((xs3250.maxOrNull() ?: return Float.NaN) -
                (xs3250.minOrNull() ?: return Float.NaN)) /
                scale3250
    }

    val leftWallBandSpanMm3250 =
        wallBandSpanMm3250(leftColumn3250)

    val rightWallBandSpanMm3250 =
        wallBandSpanMm3250(rightColumn3250)

    val leftCurveSpanMm3250 =
        selectedPair3250.left3250.continuitySpanXPx3250 /
                scale3250

    val rightCurveSpanMm3250 =
        selectedPair3250.right3250.continuitySpanXPx3250 /
                scale3250

    val leftMaxCurveGapMm3250 =
        selectedPair3250.left3250.continuityMaxGapXPx3250 /
                scale3250

    val rightMaxCurveGapMm3250 =
        selectedPair3250.right3250.continuityMaxGapXPx3250 /
                scale3250

    Log.d(
        ARC_AUDIT_TAG_3250,
        "ARC_AUDIT_SUCCESS3250[${input3250.eye3250}] " +
                "available=true " +
                "leftWallX=${"%.1f".format(selectedPair3250.left3250.xPx3250)} " +
                "rightWallX=${"%.1f".format(selectedPair3250.right3250.xPx3250)} " +
                "leftMeasureXY=(${"%.1f".format(selectedPair3250.leftMeasureContact3250.xPx3250)},${"%.1f".format(selectedPair3250.leftMeasureContact3250.yPx3250)}) " +
                "rightMeasureXY=(${"%.1f".format(selectedPair3250.rightMeasureContact3250.xPx3250)},${"%.1f".format(selectedPair3250.rightMeasureContact3250.yPx3250)}) " +
                "sameYDeltaMm=${"%.3f".format(selectedPair3250.commonYDeltaMm3250)} " +
                "commonYMeanPx=${"%.1f".format(selectedPair3250.commonYMeanPx3250)} " +
                "commonYMatches=${selectedPair3250.commonYMatchCount3250} " +
                "widthPx=${"%.1f".format(auditWidthPx3250)} " +
                "hboxMm=${"%.3f".format(input3250.hboxInnerMm3250)} " +
                "pxmm=${"%.4f".format(pxPerMmAudit3250)} " +
                "leftDistinctY=$leftDistinctY3250 " +
                "rightDistinctY=$rightDistinctY3250 " +
                "leftDeltaYMm=${"%.3f".format(leftDeltaYMm3250)} " +
                "rightDeltaYMm=${"%.3f".format(rightDeltaYMm3250)} " +
                "leftWallBandSpanMm=${"%.3f".format(leftWallBandSpanMm3250)} " +
                "rightWallBandSpanMm=${"%.3f".format(rightWallBandSpanMm3250)} " +
                "leftCurveScore=${"%.3f".format(selectedPair3250.left3250.progressionScore3250)} " +
                "rightCurveScore=${"%.3f".format(selectedPair3250.right3250.progressionScore3250)} " +
                "leftCurveSamples=${selectedPair3250.left3250.continuityColumns3250} " +
                "rightCurveSamples=${selectedPair3250.right3250.continuityColumns3250} " +
                "leftCurveSpanMm=${"%.3f".format(leftCurveSpanMm3250)} " +
                "rightCurveSpanMm=${"%.3f".format(rightCurveSpanMm3250)} " +
                "leftMaxGapMm=${"%.3f".format(leftMaxCurveGapMm3250)} " +
                "rightMaxGapMm=${"%.3f".format(rightMaxCurveGapMm3250)} " +
                "pairs=$pairCount3250"
    )

    val contactCount3250 =
        arcUniqueContactCount3250(
            columns3250
        )

    val trackCount3250 =
        arcTrackCount3250(
            columns3250
        )

    val intermediateImpactCount3250 =
        columns3250
            .sumOf {
                it.intermediateYs3250.size
            }

    return RadialHoleArcLimitsAudit3250(
        available3250 =
            true,

        eye3250 =
            input3250.eye3250,

        leftLimit3250 =
            sideLimit3250(
                side3250 =
                    "LEFT",

                candidate3250 =
                    selectedPair3250.left3250,

                measureContact3250 =
                    selectedPair3250.leftMeasureContact3250,

                commonYDeltaMm3250 =
                    selectedPair3250.commonYDeltaMm3250,

                commonYMeanPx3250 =
                    selectedPair3250.commonYMeanPx3250
            ),

        rightLimit3250 =
            sideLimit3250(
                side3250 =
                    "RIGHT",

                candidate3250 =
                    selectedPair3250.right3250,

                measureContact3250 =
                    selectedPair3250.rightMeasureContact3250,

                commonYDeltaMm3250 =
                    selectedPair3250.commonYDeltaMm3250,

                commonYMeanPx3250 =
                    selectedPair3250.commonYMeanPx3250
            ),

        hboxWidthPx3250 =
            auditWidthPx3250,

        pxPerMmAudit3250 =
            pxPerMmAudit3250,

        verticalColumns3250 =
            columns3250,

        intermediateImpactCount3250 =
            intermediateImpactCount3250,

        authorizedRunCount3250 =
            trackCount3250,

        authorizedDensePointCount3250 =
            contactCount3250,

        reason3250 =
            "arc_y_audit_v7_curve_common_y_hbox_selected",

        contactTrackCount3250 =
            trackCount3250,

        contactCount3250 =
            contactCount3250,

        wallCandidates3250 =
            wallCandidates3250,

        pairCandidateCount3250 =
            pairCount3250
    )
}
