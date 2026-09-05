@file:Suppress("SameParameterValue")

package com.dg.precaldnp.facepipeline.seed

import android.graphics.PointF
import android.util.Log
import kotlin.math.abs
import kotlin.math.sqrt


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


/*
 * ============================================================
 * V8 EXPERIMENTAL - CONTINUIDAD LOCAL ANCLADA
 * ============================================================
 *
 * V8 NO modifica la autoridad V7 ni las métricas.
 *
 * Parte del FIRST exacto que forma un par HBOX y usa:
 * - sourcePolyIndex3250
 * - sourceSegIndex3250
 *
 * para recorrer sólo la vecindad local de la polilínea fuente.
 *
 * Objetivo:
 * - no descartar un extremo real porque falten otras columnas FIRST;
 * - no autorizar toda una polilínea cuando después se desvía o toma un reflejo.
 */
private const val ARC_LOCAL_REVERSE_TOL_MM_3250 = 0.20f
private const val ARC_LOCAL_MAX_POINT_GAP_MM_3250 = 0.40f
private const val ARC_LOCAL_MAX_PATH_MM_3250 = 8.00f
private const val ARC_LOCAL_MIN_SUPPORT_MM_3250 = 0.30f
private const val ARC_LOCAL_REJECT_PREVIEW_POINTS_3250 = 20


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
    val pairCandidateCount3250: Int = 0,

    // V8 experimental. Nunca autoridad ni fuente de métricas.
    val localV8SelectedPair3250: RadialHoleArcLocalPairAudit3250? = null,
    val localV8PairCount3250: Int = 0
)


/**
 * Una rama local de la misma polilínea fuente recorrida desde el FIRST.
 *
 * acceptedPoints3250:
 * tramo que conserva progresión hacia el interior.
 *
 * rejectedPreviewPoints3250:
 * continuación de la MISMA poly después del corte; sólo para dibujo.
 */
data class RadialHoleArcLocalBranchAudit3250(
    val acceptedPoints3250: List<PointF> = emptyList(),
    val stopPoint3250: PointF? = null,
    val rejectedPreviewPoints3250: List<PointF> = emptyList(),
    val pathMm3250: Float = 0f,
    val inwardSpanMm3250: Float = 0f,
    val maxReverseMm3250: Float = 0f,
    val maxPointGapMm3250: Float = 0f,
    val stopReason3250: String = "unset"
)


/** Auditoría local anclada al FIRST exacto. */
data class RadialHoleArcLocalTrackAudit3250(
    val available3250: Boolean = false,
    val side3250: String = "UNKNOWN",
    val anchorXPx3250: Float = Float.NaN,
    val anchorYPx3250: Float = Float.NaN,
    val sourcePolyIndex3250: Int = -1,
    val sourceSegIndex3250: Int = -1,
    val branchBefore3250: RadialHoleArcLocalBranchAudit3250 =
        RadialHoleArcLocalBranchAudit3250(),
    val branchAfter3250: RadialHoleArcLocalBranchAudit3250 =
        RadialHoleArcLocalBranchAudit3250(),
    val bestInwardSpanMm3250: Float = 0f,
    val bothBranchesSupported3250: Boolean = false,
    val locallySupported3250: Boolean = false,
    val reason3250: String = "unset"
)


/** Par HBOX experimental V8. Las X siguen siendo FIRST reales. */
data class RadialHoleArcLocalPairAudit3250(
    val leftContact3250: RadialHoleArcContactAudit3250,
    val rightContact3250: RadialHoleArcContactAudit3250,
    val leftTrack3250: RadialHoleArcLocalTrackAudit3250,
    val rightTrack3250: RadialHoleArcLocalTrackAudit3250,
    val widthPx3250: Float,
    val pxPerMm3250: Float,
    val widthErrFrac3250: Float,
    val commonYDeltaMm3250: Float,
    val commonYMeanPx3250: Float,
    val locallySupported3250: Boolean,
    val weakestLocalSpanMm3250: Float
)

/*
 * ============================================================
 * V9 EXPERIMENTAL - FIL ENTRE V8 Y RADIAL
 * ============================================================
 *
 * V7 queda fuera de esta solución.
 *
 * V9 recibe dos observadores ya calculados:
 * - V8 local anclado al FIRST;
 * - RADIAL operativo.
 *
 * Sus Y abren un corredor por lado. Dentro de ese corredor se buscan
 * dos puntos REALES de evidencia (LEFT/RIGHT) que permitan colocar el FIL
 * físico con una transformación de similitud: escala + giro + traslación.
 *
 * La elección NO usa pxPerMmGuess3250 como ranking. La escala sale del FIL
 * físico y de los dos puntos de imagen elegidos. pxPerMmGuess3250 sigue
 * existiendo en V8/RADIAL legacy, pero V9 no lo consulta para ganar.
 *
 * Sólo se puntúa donde existe evidencia parcial autorizada. La ausencia de
 * borde en el resto del FIL no penaliza el ajuste.
 */
private const val ARC_V9_TAG_3250 = "ArcFitV9"
private const val ARC_V9_MAX_ABS_ROTATION_DEG_3250 = 8.0f
private const val ARC_V9_MAX_FIL_RESIDUAL_TOL_MM_3250 = 0.50f
private const val ARC_V9_IMAGE_BAND_MM_3250 = 1.00f
private const val ARC_V9_OBSERVER_WIDTH_MARGIN_MM_3250 = 0.75f
private const val ARC_V9_MIN_COLLAPSED_CORRIDOR_MM_3250 = 2.00f
private const val ARC_V9_MAX_FIL_SCORE_POINTS_PER_SIDE_3250 = 120


data class RadialHoleV9FilFit3250(
    val available3250: Boolean = false,
    val fitStrong3250: Boolean = false,
    val eye3250: String,
    val leftPoint3250: PointF? = null,
    val rightPoint3250: PointF? = null,
    val yLeftPx3250: Float = Float.NaN,
    val yRightPx3250: Float = Float.NaN,
    val horizontalWidthPx3250: Float = Float.NaN,
    val hboxAxisWidthPx3250: Float = Float.NaN,
    val pxPerMm3250: Float = Float.NaN,
    val rotationDeg3250: Float = Float.NaN,
    val medianResidualMm3250: Float = Float.NaN,
    val p80ResidualMm3250: Float = Float.NaN,
    val coverage3250: Float = 0f,
    val leftCoverage3250: Float = 0f,
    val rightCoverage3250: Float = 0f,
    val leftEvidenceCount3250: Int = 0,
    val rightEvidenceCount3250: Int = 0,
    val candidatePairCount3250: Int = 0,
    val leftCorridorMinY3250: Float = Float.NaN,
    val leftCorridorMaxY3250: Float = Float.NaN,
    val rightCorridorMinY3250: Float = Float.NaN,
    val rightCorridorMaxY3250: Float = Float.NaN,
    val transformedFilPtsPx3250: List<PointF> = emptyList(),
    val reason3250: String = "unset"
)


private data class ArcV9FitStats3250(
    val medianMm3250: Float,
    val p80Mm3250: Float,

    // IMAGE_TO_FIL:
    // universo = píxeles de evidencia dentro de ±1 mm del FIL candidato.
    // explicado = evidencia a <=0.50 mm.
    val coverage3250: Float,
    val leftCoverage3250: Float,
    val rightCoverage3250: Float,

    val evidenceCount3250: Int,
    val explainedCount3250: Int,

    val leftEvidenceCount3250: Int,
    val leftExplainedCount3250: Int,

    val rightEvidenceCount3250: Int,
    val rightExplainedCount3250: Int
)

private data class ArcV9Candidate3250(
    val left3250: PointF,
    val right3250: PointF,
    val scalePxPerMm3250: Float,
    val rotationDeg3250: Float,
    val horizontalWidthPx3250: Float,
    val stats3250: ArcV9FitStats3250
)


private fun arcV9NormalizeAngleDeg3250(angleDeg3250: Float): Float {
    if (!angleDeg3250.isFinite()) return Float.NaN
    var a3250 = angleDeg3250 % 360f
    if (a3250 > 180f) a3250 -= 360f
    if (a3250 <= -180f) a3250 += 360f
    return a3250
}


private fun arcV9Percentile3250(
    values3250: List<Float>,
    fraction3250: Float
): Float {
    val clean3250 = values3250.filter { it.isFinite() }.sorted()
    if (clean3250.isEmpty()) return Float.NaN
    val f3250 = fraction3250.coerceIn(0f, 1f)
    val index3250 = ((clean3250.size - 1) * f3250).toInt()
        .coerceIn(0, clean3250.lastIndex)
    return clean3250[index3250]
}


private fun arcV9DedupePoints3250(points3250: List<PointF>): List<PointF> {
    val seen3250 = HashSet<Long>()
    val out3250 = ArrayList<PointF>()

    for (p3250 in points3250) {
        if (!p3250.x.isFinite() || !p3250.y.isFinite()) continue

        // 1/4 px: suficiente para borrar duplicados V8/RADIAL sin fusionar curvas.
        val qx3250 = kotlin.math.round(p3250.x * 4f).toInt()
        val qy3250 = kotlin.math.round(p3250.y * 4f).toInt()
        val key3250 =
            (qx3250.toLong() shl 32) xor
                    (qy3250.toLong() and 0xffffffffL)

        if (seen3250.add(key3250)) {
            out3250 += PointF(p3250.x, p3250.y)
        }
    }

    return out3250
}


private fun arcV9SampleEvenly3250(
    points3250: List<PointF>,
    maxCount3250: Int
): List<PointF> {
    if (points3250.size <= maxCount3250 || maxCount3250 <= 0) return points3250

    val sorted3250 = points3250.sortedWith(compareBy<PointF> { it.y }.thenBy { it.x })
    val out3250 = ArrayList<PointF>(maxCount3250)

    for (i3250 in 0 until maxCount3250) {
        val index3250 =
            ((i3250.toLong() * (sorted3250.size - 1)) /
                    (maxCount3250 - 1).coerceAtLeast(1)).toInt()
        out3250 += sorted3250[index3250]
    }

    return out3250
}


private fun arcV9ObserverScale3250(
    input3250: RadialHoleWidthInputProposal3250,
    v8Pair3250: RadialHoleArcLocalPairAudit3250,
    radial3250: RadialHoleWidthCandidate3250
): Float {
    val scales3250 =
        listOf(
            v8Pair3250.pxPerMm3250,
            radial3250.pxPerMmFromWidth3250,
            if (
                input3250.hboxInnerMm3250.isFinite() &&
                input3250.hboxInnerMm3250 > 0f &&
                v8Pair3250.widthPx3250.isFinite()
            ) {
                v8Pair3250.widthPx3250 / input3250.hboxInnerMm3250
            } else {
                Float.NaN
            },
            if (
                input3250.hboxInnerMm3250.isFinite() &&
                input3250.hboxInnerMm3250 > 0f &&
                radial3250.widthPx3250.isFinite()
            ) {
                radial3250.widthPx3250 / input3250.hboxInnerMm3250
            } else {
                Float.NaN
            }
        )
            .filter { it.isFinite() && it > 0.1f }

    return if (scales3250.isEmpty()) {
        Float.NaN
    } else {
        scales3250.average().toFloat()
    }
}


private fun arcV9Corridor3250(
    yA3250: Float,
    yB3250: Float,
    observerScale3250: Float
): Pair<Float, Float> {
    if (!yA3250.isFinite() || !yB3250.isFinite()) {
        return Float.NaN to Float.NaN
    }

    var lo3250 = minOf(yA3250, yB3250)
    var hi3250 = maxOf(yA3250, yB3250)

    /*
     * Si V8 y RADIAL caen casi en la misma fila, el corredor colapsaría y
     * sería imposible observar un giro real. En ese único caso se abre una
     * ventana mínima de 2 mm TOTAL alrededor de la coincidencia. A 55 mm de
     * HBOX, ~2 mm de diferencia vertical representan aproximadamente 2°.
     * La escala usada aquí sale de los dos observadores, no del guess.
     */
    if (observerScale3250.isFinite() && observerScale3250 > 0.1f) {
        val minSpanPx3250 =
            ARC_V9_MIN_COLLAPSED_CORRIDOR_MM_3250 * observerScale3250

        if (hi3250 - lo3250 < minSpanPx3250) {
            val center3250 = (lo3250 + hi3250) * 0.5f
            lo3250 = center3250 - minSpanPx3250 * 0.5f
            hi3250 = center3250 + minSpanPx3250 * 0.5f
        }
    }

    return lo3250 to hi3250
}


private fun arcV9RowsFromEvidence3250(
    evidence3250: List<PointF>,
    yMin3250: Float,
    yMax3250: Float,
    side3250: String
): List<PointF> {
    if (!yMin3250.isFinite() || !yMax3250.isFinite()) return emptyList()

    val inside3250 =
        evidence3250
            .filter { it.x.isFinite() && it.y.isFinite() }
            .filter { it.y >= yMin3250 && it.y <= yMax3250 }

    if (inside3250.isEmpty()) return emptyList()

    /*
     * No reducimos cada Y a una única X: con giro, el punto físico HBOX no
     * tiene por qué ser el X extremo de la imagen en esa misma fila.
     *
     * Conservamos:
     * - los puntos más externos del lado;
     * - una muestra uniforme en Y del corredor.
     *
     * Después es el FIL completo el que decide qué contacto explica mejor
     * la forma parcial, no una regla previa de "X más afuera".
     */
    val outer3250 =
        when (side3250) {
            "LEFT" -> inside3250.sortedBy { it.x }.take(28)
            "RIGHT" -> inside3250.sortedByDescending { it.x }.take(28)
            else -> emptyList()
        }

    val byY3250 =
        arcV9SampleEvenly3250(
            inside3250,
            20
        )

    return arcV9DedupePoints3250(outer3250 + byY3250)
        .take(48)
}

private fun arcV9TransformPoint3250(
    pMm3250: PointF,
    baseLeft3250: PointF,
    targetLeft3250: PointF,
    scale3250: Float,
    cos3250: Float,
    sin3250: Float
): PointF {
    // Y física del FIL se invierte para entrar en coordenadas de imagen.
    val bx3250 = pMm3250.x
    val by3250 = -pMm3250.y

    val dx3250 = bx3250 - baseLeft3250.x
    val dy3250 = by3250 - baseLeft3250.y

    return PointF(
        targetLeft3250.x +
                scale3250 * (dx3250 * cos3250 - dy3250 * sin3250),
        targetLeft3250.y +
                scale3250 * (dx3250 * sin3250 + dy3250 * cos3250)
    )
}


private data class ArcV9ImageRaster3250(
    val occupiedPx3250: Set<Long>
)

private fun arcV9PixelKey3250(
    x3250: Int,
    y3250: Int
): Long =
    (x3250.toLong() shl 32) xor
            (y3250.toLong() and 0xffffffffL)


private fun arcV9BuildImageRaster3250(
    input3250: RadialHoleWidthInputProposal3250
): ArcV9ImageRaster3250 {

    val occupied3250 = HashSet<Long>()

    fun addPx3250(
        x3250: Float,
        y3250: Float
    ) {
        if (!x3250.isFinite() || !y3250.isFinite()) return

        val xi3250 = kotlin.math.round(x3250).toInt()
        val yi3250 = kotlin.math.round(y3250).toInt()

        occupied3250 += arcV9PixelKey3250(
            xi3250,
            yi3250
        )
    }

    for (poly3250 in input3250.sourcePolysFull3250) {

        val pts3250 = poly3250.pointsLocal3250

        if (pts3250.isEmpty()) continue

        if (pts3250.size == 1) {
            addPx3250(
                pts3250[0].x,
                pts3250[0].y
            )
            continue
        }

        /*
         * Rasterizamos los segmentos.
         *
         * Esto convierte la polilínea nuevamente en el universo
         * de píxeles "marcados" que puede pisar el FIL.
         *
         * Paso <= 0.5 px para no crear huecos artificiales.
         */
        for (i3250 in 0 until pts3250.lastIndex) {

            val a3250 = pts3250[i3250]
            val b3250 = pts3250[i3250 + 1]

            if (
                !a3250.x.isFinite() ||
                !a3250.y.isFinite() ||
                !b3250.x.isFinite() ||
                !b3250.y.isFinite()
            ) {
                continue
            }

            val dx3250 = b3250.x - a3250.x
            val dy3250 = b3250.y - a3250.y

            val lengthPx3250 =
                sqrt(
                    (
                            dx3250 * dx3250 +
                                    dy3250 * dy3250
                            ).toDouble()
                ).toFloat()

            val steps3250 =
                kotlin.math.ceil(
                    lengthPx3250 * 2f
                )
                    .toInt()
                    .coerceAtLeast(1)

            for (s3250 in 0..steps3250) {

                val t3250 =
                    s3250.toFloat() /
                            steps3250.toFloat()

                addPx3250(
                    a3250.x + dx3250 * t3250,
                    a3250.y + dy3250 * t3250
                )
            }
        }
    }

    return ArcV9ImageRaster3250(
        occupiedPx3250 = occupied3250
    )
}
private fun arcV9BuildFilRaster3250(
    transformedFil3250: List<PointF>
): Set<Long> {

    val occupied3250 = HashSet<Long>()

    fun addPx3250(
        x3250: Float,
        y3250: Float
    ) {
        if (!x3250.isFinite() || !y3250.isFinite()) return

        occupied3250 +=
            arcV9PixelKey3250(
                kotlin.math.round(x3250).toInt(),
                kotlin.math.round(y3250).toInt()
            )
    }

    if (transformedFil3250.isEmpty()) {
        return occupied3250
    }

    if (transformedFil3250.size == 1) {
        addPx3250(
            transformedFil3250[0].x,
            transformedFil3250[0].y
        )
        return occupied3250
    }

    /*
     * Rasterizamos el FIL candidato exactamente con la misma
     * filosofía que sourcePolysFull3250:
     *
     * paso <= 0.5 px para no crear huecos artificiales.
     */
    for (i3250 in 0 until transformedFil3250.lastIndex) {

        val a3250 = transformedFil3250[i3250]
        val b3250 = transformedFil3250[i3250 + 1]

        if (
            !a3250.x.isFinite() ||
            !a3250.y.isFinite() ||
            !b3250.x.isFinite() ||
            !b3250.y.isFinite()
        ) {
            continue
        }

        val dx3250 = b3250.x - a3250.x
        val dy3250 = b3250.y - a3250.y

        val lengthPx3250 =
            sqrt(
                (
                        dx3250 * dx3250 +
                                dy3250 * dy3250
                        ).toDouble()
            ).toFloat()

        val steps3250 =
            kotlin.math.ceil(lengthPx3250 * 2f)
                .toInt()
                .coerceAtLeast(1)

        for (s3250 in 0..steps3250) {

            val t3250 =
                s3250.toFloat() /
                        steps3250.toFloat()

            addPx3250(
                a3250.x + dx3250 * t3250,
                a3250.y + dy3250 * t3250
            )
        }
    }

    return occupied3250
}


private fun arcV9ImageToFilSupport3250(
    transformedFil3250: List<PointF>,
    imageRaster3250: ArcV9ImageRaster3250,
    scalePxPerMm3250: Float,
    splitXPx3250: Float
): ArcV9FitStats3250? {

    if (
        transformedFil3250.size < 2 ||
        imageRaster3250.occupiedPx3250.isEmpty() ||
        !scalePxPerMm3250.isFinite() ||
        scalePxPerMm3250 <= 0.1f
    ) {
        return null
    }

    val filRaster3250 =
        arcV9BuildFilRaster3250(
            transformedFil3250
        )

    if (filRaster3250.isEmpty()) {
        return null
    }

    val bandPx3250 =
        ARC_V9_IMAGE_BAND_MM_3250 *
                scalePxPerMm3250

    val hitPx3250 =
        ARC_V9_MAX_FIL_RESIDUAL_TOL_MM_3250 *
                scalePxPerMm3250

    if (
        !bandPx3250.isFinite() ||
        bandPx3250 <= 0f ||
        !hitPx3250.isFinite() ||
        hitPx3250 <= 0f
    ) {
        return null
    }

    val searchRadiusPx3250 =
        kotlin.math.ceil(bandPx3250.toDouble())
            .toInt()
            .coerceAtLeast(1)

    val bandD2Px3250 =
        bandPx3250 * bandPx3250

    val hitD2Px3250 =
        hitPx3250 * hitPx3250

    /*
     * Para cada píxel REAL de imagen que cae dentro de la banda
     * guardamos su MENOR distancia al FIL.
     *
     * La key es el píxel de imagen.
     *
     * De esta forma una misma línea detectada no se cuenta varias
     * veces porque varios píxeles del FIL estén cerca.
     */
    val bestD2ByImagePx3250 =
        HashMap<Long, Float>()

    for (filKey3250 in filRaster3250) {

        val filX3250 =
            (filKey3250 shr 32).toInt()

        val filY3250 =
            filKey3250.toInt()

        for (
        dy3250 in
        -searchRadiusPx3250..searchRadiusPx3250
        ) {
            for (
            dx3250 in
            -searchRadiusPx3250..searchRadiusPx3250
            ) {

                val d2Px3250 =
                    (
                            dx3250 * dx3250 +
                                    dy3250 * dy3250
                            ).toFloat()

                if (d2Px3250 > bandD2Px3250) {
                    continue
                }

                val imageX3250 =
                    filX3250 + dx3250

                val imageY3250 =
                    filY3250 + dy3250

                val imageKey3250 =
                    arcV9PixelKey3250(
                        imageX3250,
                        imageY3250
                    )

                if (
                    !imageRaster3250
                        .occupiedPx3250
                        .contains(imageKey3250)
                ) {
                    continue
                }

                val previousD2Px3250 =
                    bestD2ByImagePx3250[
                        imageKey3250
                    ]

                if (
                    previousD2Px3250 == null ||
                    d2Px3250 < previousD2Px3250
                ) {
                    bestD2ByImagePx3250[
                        imageKey3250
                    ] = d2Px3250
                }
            }
        }
    }

    /*
     * Si no hay absolutamente ninguna evidencia en ±1 mm,
     * este candidato no puede ser juzgado.
     *
     * Esto NO es un umbral porcentual.
     */
    if (bestD2ByImagePx3250.isEmpty()) {
        return null
    }

    var explained3250 = 0

    var leftEvidence3250 = 0
    var leftExplained3250 = 0

    var rightEvidence3250 = 0
    var rightExplained3250 = 0

    val residualsMm3250 =
        ArrayList<Float>(
            bestD2ByImagePx3250.size
        )

    for (
    (imageKey3250, d2Px3250) in
    bestD2ByImagePx3250
    ) {

        val distancePx3250 =
            sqrt(
                d2Px3250.toDouble()
            ).toFloat()

        val distanceMm3250 =
            distancePx3250 /
                    scalePxPerMm3250

        residualsMm3250 +=
            distanceMm3250

        val imageX3250 =
            (imageKey3250 shr 32).toInt()
                .toFloat()

        val isExplained3250 =
            d2Px3250 <= hitD2Px3250

        if (isExplained3250) {
            explained3250++
        }

        if (imageX3250 <= splitXPx3250) {

            leftEvidence3250++

            if (isExplained3250) {
                leftExplained3250++
            }

        } else {

            rightEvidence3250++

            if (isExplained3250) {
                rightExplained3250++
            }
        }
    }

    val evidenceCount3250 =
        bestD2ByImagePx3250.size

    val coverage3250 =
        explained3250.toFloat() /
                evidenceCount3250.toFloat()

    val leftCoverage3250 =
        leftExplained3250.toFloat() /
                leftEvidence3250.toFloat()

    val rightCoverage3250 =
        rightExplained3250.toFloat() /
                rightEvidence3250.toFloat()
    if (
        leftEvidence3250 <= 0 ||
        rightEvidence3250 <= 0
    ) {
        return null
    }

    return ArcV9FitStats3250(
        medianMm3250 =
            arcV9Percentile3250(
                residualsMm3250,
                0.50f
            ),

        p80Mm3250 =
            arcV9Percentile3250(
                residualsMm3250,
                0.80f
            ),

        coverage3250 =
            coverage3250,

        leftCoverage3250 =
            leftCoverage3250,

        rightCoverage3250 =
            rightCoverage3250,

        evidenceCount3250 =
            evidenceCount3250,

        explainedCount3250 =
            explained3250,

        leftEvidenceCount3250 =
            leftEvidence3250,

        leftExplainedCount3250 =
            leftExplained3250,

        rightEvidenceCount3250 =
            rightEvidence3250,

        rightExplainedCount3250 =
            rightExplained3250
    )
}
private fun arcV9FilSupportAgainstImage3250(
    transformedFil3250: List<PointF>,
    imageRaster3250: ArcV9ImageRaster3250,
    scalePxPerMm3250: Float,
    tolMm3250: Float
): Pair<List<Float>, Float> {

    if (
        transformedFil3250.isEmpty() ||
        imageRaster3250.occupiedPx3250.isEmpty() ||
        !scalePxPerMm3250.isFinite() ||
        scalePxPerMm3250 <= 0.1f ||
        !tolMm3250.isFinite() ||
        tolMm3250 <= 0f
    ) {
        return emptyList<Float>() to 0f
    }

    val tolPx3250 =
        tolMm3250 * scalePxPerMm3250

    val searchRadiusPx3250 =
        kotlin.math.ceil(tolPx3250.toDouble())
            .toInt()
            .coerceAtLeast(1)

    val hitResidualsMm3250 =
        ArrayList<Float>()

    var validFilSamples3250 = 0
    var hitCount3250 = 0

    /*
     * UNIVERSO = FIL.
     *
     * Cada muestra del FIL pregunta:
     *
     * "¿hay evidencia real debajo de mí,
     * dentro de la tolerancia física?"
     *
     * La evidencia que sobra más adentro o más afuera
     * jamás entra en el denominador ni penaliza.
     */
    for (f3250 in transformedFil3250) {

        if (!f3250.x.isFinite() || !f3250.y.isFinite()) {
            continue
        }

        validFilSamples3250++

        val centerX3250 =
            kotlin.math.round(f3250.x).toInt()

        val centerY3250 =
            kotlin.math.round(f3250.y).toInt()

        var bestD2Px3250 =
            Float.POSITIVE_INFINITY

        for (dy3250 in -searchRadiusPx3250..searchRadiusPx3250) {

            val yy3250 =
                centerY3250 + dy3250

            for (dx3250 in -searchRadiusPx3250..searchRadiusPx3250) {

                val xx3250 =
                    centerX3250 + dx3250

                if (
                    !imageRaster3250.occupiedPx3250.contains(
                        arcV9PixelKey3250(
                            xx3250,
                            yy3250
                        )
                    )
                ) {
                    continue
                }

                val realDx3250 =
                    f3250.x - xx3250.toFloat()

                val realDy3250 =
                    f3250.y - yy3250.toFloat()

                val d23250 =
                    realDx3250 * realDx3250 +
                            realDy3250 * realDy3250

                if (d23250 < bestD2Px3250) {
                    bestD2Px3250 = d23250
                }
            }
        }

        if (!bestD2Px3250.isFinite()) {
            continue
        }

        val distancePx3250 =
            sqrt(bestD2Px3250.toDouble()).toFloat()

        if (distancePx3250 > tolPx3250) {
            continue
        }

        hitCount3250++

        hitResidualsMm3250 +=
            distancePx3250 /
                    scalePxPerMm3250
    }

    val coverage3250 =
        if (validFilSamples3250 > 0) {
            hitCount3250.toFloat() /
                    validFilSamples3250.toFloat()
        } else {
            0f
        }

    return hitResidualsMm3250 to coverage3250
}
fun solveRadialHoleV9FilFit3250(
    input3250: RadialHoleWidthInputProposal3250,
    v8Pair3250: RadialHoleArcLocalPairAudit3250?,
    radialCandidate3250: RadialHoleWidthCandidate3250?
): RadialHoleV9FilFit3250 {

    fun fail3250(reason3250: String): RadialHoleV9FilFit3250 =
        RadialHoleV9FilFit3250(
            available3250 = false,
            eye3250 = input3250.eye3250,
            reason3250 = reason3250
        )

    val v83250 = v8Pair3250 ?: return fail3250("v9_no_v8_pair")
    val radial3250 = radialCandidate3250 ?: return fail3250("v9_no_radial_candidate")

    if (
        !input3250.hboxInnerMm3250.isFinite() ||
        input3250.hboxInnerMm3250 <= 1f
    ) {
        return fail3250("v9_invalid_hbox_mm")
    }

    val fil3250 =
        input3250.filPtsMm3250
            .filter { it.x.isFinite() && it.y.isFinite() }

    if (fil3250.size < 16) {
        return fail3250("v9_insufficient_fil_points")
    }

    val observerScale3250 =
        arcV9ObserverScale3250(input3250, v83250, radial3250)

    if (!observerScale3250.isFinite() || observerScale3250 <= 0.1f) {
        return fail3250("v9_invalid_observer_scale")
    }

    val (leftYMin3250, leftYMax3250) =
        arcV9Corridor3250(
            v83250.leftContact3250.yPx3250,
            radial3250.yPx3250,
            observerScale3250
        )

    val (rightYMin3250, rightYMax3250) =
        arcV9Corridor3250(
            v83250.rightContact3250.yPx3250,
            radial3250.yPx3250,
            observerScale3250
        )

    if (
        !leftYMin3250.isFinite() ||
        !leftYMax3250.isFinite() ||
        !rightYMin3250.isFinite() ||
        !rightYMax3250.isFinite()
    ) {
        return fail3250("v9_invalid_y_corridor")
    }

    /*
     * Evidencia autorizada solamente:
     * - tramo local V8 antes/después del FIRST;
     * - universo denso + columnas ya aceptadas por RADIAL;
     * - los endpoints exactos de ambos observadores.
     *
     * Nunca se consume sourcePolysFull3250 completa como autoridad.
     */
    val leftEvidenceRaw3250 =
        ArrayList<PointF>().apply {
            add(PointF(v83250.leftContact3250.xPx3250, v83250.leftContact3250.yPx3250))
            addAll(v83250.leftTrack3250.branchBefore3250.acceptedPoints3250)
            addAll(v83250.leftTrack3250.branchAfter3250.acceptedPoints3250)
            add(PointF(radial3250.leftInnerWallX3250, radial3250.yPx3250))
            addAll(radial3250.denseLeftPtsForDebug3250)
            addAll(radial3250.leftColumnPtsForDebug3250)
        }

    val rightEvidenceRaw3250 =
        ArrayList<PointF>().apply {
            add(PointF(v83250.rightContact3250.xPx3250, v83250.rightContact3250.yPx3250))
            addAll(v83250.rightTrack3250.branchBefore3250.acceptedPoints3250)
            addAll(v83250.rightTrack3250.branchAfter3250.acceptedPoints3250)
            add(PointF(radial3250.rightInnerWallX3250, radial3250.yPx3250))
            addAll(radial3250.denseRightPtsForDebug3250)
            addAll(radial3250.rightColumnPtsForDebug3250)
        }

    val leftEvidence3250 = arcV9DedupePoints3250(leftEvidenceRaw3250)
    val rightEvidence3250 = arcV9DedupePoints3250(rightEvidenceRaw3250)

    if (leftEvidence3250.size < 2 || rightEvidence3250.size < 2) {
        return fail3250("v9_insufficient_authorized_evidence")
    }

    val leftRows3250 =
        arcV9RowsFromEvidence3250(
            leftEvidence3250,
            leftYMin3250,
            leftYMax3250,
            "LEFT"
        )

    val rightRows3250 =
        arcV9RowsFromEvidence3250(
            rightEvidence3250,
            rightYMin3250,
            rightYMax3250,
            "RIGHT"
        )

    if (leftRows3250.isEmpty() || rightRows3250.isEmpty()) {
        return fail3250("v9_no_real_rows_inside_corridor")
    }

    val minFilX3250 = fil3250.minOf { it.x }
    val maxFilX3250 = fil3250.maxOf { it.x }
    val filCenterX3250 = (minFilX3250 + maxFilX3250) * 0.5f

    val anchorBandMm3250 =
        maxOf(0.03f, input3250.hboxInnerMm3250 * 0.002f)

    val leftAnchorYmm3250 =
        arcMedian3250(
            fil3250
                .filter { abs(it.x - minFilX3250) <= anchorBandMm3250 }
                .map { it.y }
        )
            .takeIf { it.isFinite() }
            ?: fil3250.minByOrNull { it.x }!!.y

    val rightAnchorYmm3250 =
        arcMedian3250(
            fil3250
                .filter { abs(it.x - maxFilX3250) <= anchorBandMm3250 }
                .map { it.y }
        )
            .takeIf { it.isFinite() }
            ?: fil3250.maxByOrNull { it.x }!!.y

    val baseLeft3250 = PointF(minFilX3250, -leftAnchorYmm3250)
    val baseRight3250 = PointF(maxFilX3250, -rightAnchorYmm3250)

    val baseDx3250 = baseRight3250.x - baseLeft3250.x
    val baseDy3250 = baseRight3250.y - baseLeft3250.y
    val baseLengthMm3250 =
        sqrt((baseDx3250 * baseDx3250 + baseDy3250 * baseDy3250).toDouble()).toFloat()

    if (!baseLengthMm3250.isFinite() || baseLengthMm3250 <= 1f) {
        return fail3250("v9_invalid_fil_hbox_anchors")
    }

    val baseAngleRad3250 =
        kotlin.math.atan2(baseDy3250.toDouble(), baseDx3250.toDouble())

    val scoreFilStride3250 =
        maxOf(1, fil3250.size / (ARC_V9_MAX_FIL_SCORE_POINTS_PER_SIDE_3250 * 2))

    val leftFilScoreBase3250 =
        fil3250
            .filterIndexed { index3250, p3250 ->
                index3250 % scoreFilStride3250 == 0 && p3250.x <= filCenterX3250
            }

    val rightFilScoreBase3250 =
        fil3250
            .filterIndexed { index3250, p3250 ->
                index3250 % scoreFilStride3250 == 0 && p3250.x >= filCenterX3250
            }

    if (leftFilScoreBase3250.isEmpty() || rightFilScoreBase3250.isEmpty()) {
        return fail3250("v9_fil_side_partition_failed")
    }
    val imageRaster3250 =
        arcV9BuildImageRaster3250(
            input3250
        )

    if (imageRaster3250.occupiedPx3250.isEmpty()) {
        return fail3250(
            "v9_no_image_polyline_evidence"
        )
    }

    val fitTolMm3250 =
        input3250.filShapeTolMm3250
            .takeIf { it.isFinite() && it > 0f }
            ?.coerceAtMost(ARC_V9_MAX_FIL_RESIDUAL_TOL_MM_3250)
            ?: ARC_V9_MAX_FIL_RESIDUAL_TOL_MM_3250

    val observerMinWidthPx3250 =
        minOf(v83250.widthPx3250, radial3250.widthPx3250)
    val observerMaxWidthPx3250 =
        maxOf(v83250.widthPx3250, radial3250.widthPx3250)
    val widthMarginPx3250 =
        ARC_V9_OBSERVER_WIDTH_MARGIN_MM_3250 * observerScale3250

    var best3250: ArcV9Candidate3250? = null
    var pairCount3250 = 0

    fun betterThanBest3250(candidate3250: ArcV9Candidate3250): Boolean {
        val current3250 = best3250 ?: return true

        val candBilateralCov3250 =
            minOf(candidate3250.stats3250.leftCoverage3250, candidate3250.stats3250.rightCoverage3250)
        val curBilateralCov3250 =
            minOf(current3250.stats3250.leftCoverage3250, current3250.stats3250.rightCoverage3250)

        if (abs(candBilateralCov3250 - curBilateralCov3250) > 1e-5f) {
            return candBilateralCov3250 > curBilateralCov3250
        }

        if (abs(candidate3250.stats3250.coverage3250 - current3250.stats3250.coverage3250) > 1e-5f) {
            return candidate3250.stats3250.coverage3250 > current3250.stats3250.coverage3250
        }

        if (abs(candidate3250.stats3250.medianMm3250 - current3250.stats3250.medianMm3250) > 1e-5f) {
            return candidate3250.stats3250.medianMm3250 < current3250.stats3250.medianMm3250
        }

        if (abs(candidate3250.stats3250.p80Mm3250 - current3250.stats3250.p80Mm3250) > 1e-5f) {
            return candidate3250.stats3250.p80Mm3250 < current3250.stats3250.p80Mm3250
        }

        // Sólo desempate final: el centro del ancho observado por V8/RADIAL.
        val targetWidth3250 = (observerMinWidthPx3250 + observerMaxWidthPx3250) * 0.5f
        return abs(candidate3250.horizontalWidthPx3250 - targetWidth3250) <
                abs(current3250.horizontalWidthPx3250 - targetWidth3250)
    }

    for (left3250 in leftRows3250) {
        for (right3250 in rightRows3250) {
            val dx3250 = right3250.x - left3250.x
            val dy3250 = right3250.y - left3250.y

            if (!dx3250.isFinite() || dx3250 <= 1f || !dy3250.isFinite()) continue

            // La X puede moverse entre observadores, pero no saltar a otra abertura.
            if (
                observerMinWidthPx3250.isFinite() &&
                observerMaxWidthPx3250.isFinite() &&
                (dx3250 < observerMinWidthPx3250 - widthMarginPx3250 ||
                        dx3250 > observerMaxWidthPx3250 + widthMarginPx3250)
            ) {
                continue
            }

            val targetLengthPx3250 =
                sqrt((dx3250 * dx3250 + dy3250 * dy3250).toDouble()).toFloat()
            if (!targetLengthPx3250.isFinite() || targetLengthPx3250 <= 1f) continue

            val scale3250 = targetLengthPx3250 / baseLengthMm3250
            if (!scale3250.isFinite() || scale3250 <= 0.1f) continue

            val targetAngleRad3250 =
                kotlin.math.atan2(dy3250.toDouble(), dx3250.toDouble())
            val rotationRad3250 = targetAngleRad3250 - baseAngleRad3250
            val rotationDeg3250 =
                arcV9NormalizeAngleDeg3250(Math.toDegrees(rotationRad3250).toFloat())

            if (
                !rotationDeg3250.isFinite() ||
                abs(rotationDeg3250) > ARC_V9_MAX_ABS_ROTATION_DEG_3250
            ) {
                continue
            }

            val cos3250 = kotlin.math.cos(rotationRad3250).toFloat()
            val sin3250 = kotlin.math.sin(rotationRad3250).toFloat()

            val transformedCandidateFil3250 =
                fil3250.map { p3250 ->
                    arcV9TransformPoint3250(
                        pMm3250 =
                            p3250,
                        baseLeft3250 =
                            baseLeft3250,
                        targetLeft3250 =
                            left3250,
                        scale3250 =
                            scale3250,
                        cos3250 =
                            cos3250,
                        sin3250 =
                            sin3250
                    )
                }

            val splitXPx3250 =
                (left3250.x + right3250.x) *
                        0.5f

            val imageToFilStats3250 =
                arcV9ImageToFilSupport3250(
                    transformedFil3250 =
                        transformedCandidateFil3250,
                    imageRaster3250 =
                        imageRaster3250,
                    scalePxPerMm3250 =
                        scale3250,
                    splitXPx3250 =
                        splitXPx3250
                )
                    ?: continue
            val candidate3250 =
                ArcV9Candidate3250(
                    left3250 = left3250,
                    right3250 = right3250,
                    scalePxPerMm3250 = scale3250,
                    rotationDeg3250 = rotationDeg3250,
                    horizontalWidthPx3250 = dx3250,
                    stats3250 =
                        imageToFilStats3250
                )

            pairCount3250++
            if (betterThanBest3250(candidate3250)) best3250 = candidate3250
        }
    }

    val winner3250 = best3250 ?: return fail3250("v9_no_fil_fit_candidate")

    val winnerRotRad3250 = Math.toRadians(winner3250.rotationDeg3250.toDouble())
    val winnerCos3250 = kotlin.math.cos(winnerRotRad3250).toFloat()
    val winnerSin3250 = kotlin.math.sin(winnerRotRad3250).toFloat()

    val transformedFil3250 =
        fil3250.map { p3250 ->
            arcV9TransformPoint3250(
                p3250,
                baseLeft3250,
                winner3250.left3250,
                winner3250.scalePxPerMm3250,
                winnerCos3250,
                winnerSin3250
            )
        }

    val bilateralCoverage3250 =
        minOf(winner3250.stats3250.leftCoverage3250, winner3250.stats3250.rightCoverage3250)

    val fitStrong3250 =
        winner3250.stats3250.leftEvidenceCount3250 > 0 &&
                winner3250.stats3250.rightEvidenceCount3250 > 0

    val result3250 =
        RadialHoleV9FilFit3250(
            available3250 = true,
            fitStrong3250 = fitStrong3250,
            eye3250 = input3250.eye3250,
            leftPoint3250 = PointF(winner3250.left3250.x, winner3250.left3250.y),
            rightPoint3250 = PointF(winner3250.right3250.x, winner3250.right3250.y),
            yLeftPx3250 = winner3250.left3250.y,
            yRightPx3250 = winner3250.right3250.y,
            horizontalWidthPx3250 = winner3250.horizontalWidthPx3250,
            hboxAxisWidthPx3250 = input3250.hboxInnerMm3250 * winner3250.scalePxPerMm3250,
            pxPerMm3250 = winner3250.scalePxPerMm3250,
            rotationDeg3250 = winner3250.rotationDeg3250,
            medianResidualMm3250 = winner3250.stats3250.medianMm3250,
            p80ResidualMm3250 = winner3250.stats3250.p80Mm3250,
            coverage3250 = winner3250.stats3250.coverage3250,
            leftCoverage3250 = winner3250.stats3250.leftCoverage3250,
            rightCoverage3250 = winner3250.stats3250.rightCoverage3250,
            leftEvidenceCount3250 = leftEvidence3250.size,
            rightEvidenceCount3250 = rightEvidence3250.size,
            candidatePairCount3250 = pairCount3250,
            leftCorridorMinY3250 = leftYMin3250,
            leftCorridorMaxY3250 = leftYMax3250,
            rightCorridorMinY3250 = rightYMin3250,
            rightCorridorMaxY3250 = rightYMax3250,
            transformedFilPtsPx3250 = transformedFil3250,
            reason3250 = if (fitStrong3250) "v9_fil_partial_fit_strong" else "v9_fil_partial_fit_weak"
        )

    Log.d(
        ARC_V9_TAG_3250,
        "ARC_V9_FIL_FIT3250[${input3250.eye3250}] " +
                "scoreMode=FIL_TO_IMAGE " +
                "imagePx=${imageRaster3250.occupiedPx3250.size} " +
                "YL=${"%.2f".format(java.util.Locale.US, result3250.yLeftPx3250)} " +
                "YR=${"%.2f".format(java.util.Locale.US, result3250.yRightPx3250)} " +
                "rotDeg=${"%.3f".format(java.util.Locale.US, result3250.rotationDeg3250)} " +
                "xWidth=${"%.2f".format(java.util.Locale.US, result3250.horizontalWidthPx3250)} " +
                "hboxAxisPx=${"%.2f".format(java.util.Locale.US, result3250.hboxAxisWidthPx3250)} " +
                "pxmm=${"%.4f".format(java.util.Locale.US, result3250.pxPerMm3250)} " +
                "medianMm=${"%.3f".format(java.util.Locale.US, result3250.medianResidualMm3250)} " +
                "p80Mm=${"%.3f".format(java.util.Locale.US, result3250.p80ResidualMm3250)} " +
                "cov=${"%.3f".format(java.util.Locale.US, result3250.coverage3250)} " +
                "covLR=${"%.3f".format(java.util.Locale.US, result3250.leftCoverage3250)}/" +
                "${"%.3f".format(java.util.Locale.US, result3250.rightCoverage3250)} " +
                "corrL=${"%.1f".format(java.util.Locale.US, leftYMin3250)}..${"%.1f".format(java.util.Locale.US, leftYMax3250)} " +
                "corrR=${"%.1f".format(java.util.Locale.US, rightYMin3250)}..${"%.1f".format(java.util.Locale.US, rightYMax3250)} " +
                "pairs=$pairCount3250 strong=$fitStrong3250"
    )

    return result3250
}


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
 * V8 - DISTANCIA LOCAL
 * ============================================================
 */
private fun arcLocalDistanceMm3250(
    a3250: PointF,
    b3250: PointF,
    pxPerMm3250: Float
): Float {

    if (
        !pxPerMm3250.isFinite() ||
        pxPerMm3250 <= 0f
    ) {
        return Float.NaN
    }

    val dx3250 =
        b3250.x - a3250.x

    val dy3250 =
        b3250.y - a3250.y

    val distancePx3250 =
        sqrt(
            (
                    dx3250 * dx3250 +
                            dy3250 * dy3250
                    ).toDouble()
        ).toFloat()

    return distancePx3250 /
            pxPerMm3250
}


/*
 * ============================================================
 * V8 - RECORRIDO LOCAL DE UNA RAMA
 * ============================================================
 *
 * LEFT  => interior = +X
 * RIGHT => interior = -X
 *
 * La rama se corta si:
 * - aparece un salto espacial > 0.40 mm;
 * - vuelve hacia afuera > 0.20 mm respecto del mejor progreso alcanzado;
 * - llega al tope diagnóstico de 8 mm.
 *
 * No existe minSpan obligatorio para "crear pared".
 * El span sólo clasifica apoyo local experimental.
 */
private fun arcWalkLocalBranch3250(
    points3250: List<PointF>,
    anchor3250: PointF,
    firstIndex3250: Int,
    step3250: Int,
    side3250: String,
    pxPerMm3250: Float
): RadialHoleArcLocalBranchAudit3250 {

    fun empty3250(
        reason3250: String
    ): RadialHoleArcLocalBranchAudit3250 =
        RadialHoleArcLocalBranchAudit3250(
            acceptedPoints3250 =
                listOf(
                    PointF(
                        anchor3250.x,
                        anchor3250.y
                    )
                ),
            stopReason3250 =
                reason3250
        )

    if (
        points3250.isEmpty() ||
        firstIndex3250 !in points3250.indices ||
        (step3250 != -1 && step3250 != 1) ||
        (side3250 != "LEFT" && side3250 != "RIGHT") ||
        !pxPerMm3250.isFinite() ||
        pxPerMm3250 <= 0f ||
        !anchor3250.x.isFinite() ||
        !anchor3250.y.isFinite()
    ) {
        return empty3250(
            "local_invalid_input"
        )
    }

    fun inwardCoordinate3250(
        p3250: PointF
    ): Float =
        if (side3250 == "LEFT") {
            p3250.x
        } else {
            -p3250.x
        }

    val accepted3250 =
        ArrayList<PointF>()

    accepted3250 +=
        PointF(
            anchor3250.x,
            anchor3250.y
        )

    var previous3250 =
        anchor3250

    val anchorInward3250 =
        inwardCoordinate3250(
            anchor3250
        )

    var bestInwardCoordinate3250 =
        anchorInward3250

    var pathMm3250 = 0f
    var maxReverseSeenMm3250 = 0f
    var maxGapSeenMm3250 = 0f

    var stopPoint3250: PointF? = null
    var stopIndex3250 = -1
    var stopReason3250 = "poly_end"

    var index3250 =
        firstIndex3250

    while (
        index3250 in points3250.indices
    ) {

        val next3250 =
            points3250[index3250]

        if (
            !next3250.x.isFinite() ||
            !next3250.y.isFinite()
        ) {
            stopPoint3250 =
                next3250
            stopIndex3250 =
                index3250
            stopReason3250 =
                "non_finite_point"
            break
        }

        val pointGapMm3250 =
            arcLocalDistanceMm3250(
                a3250 =
                    previous3250,
                b3250 =
                    next3250,
                pxPerMm3250 =
                    pxPerMm3250
            )

        if (!pointGapMm3250.isFinite()) {
            stopPoint3250 =
                next3250
            stopIndex3250 =
                index3250
            stopReason3250 =
                "invalid_point_gap"
            break
        }

        maxGapSeenMm3250 =
            maxOf(
                maxGapSeenMm3250,
                pointGapMm3250
            )

        if (
            pointGapMm3250 >
            ARC_LOCAL_MAX_POINT_GAP_MM_3250
        ) {
            stopPoint3250 =
                next3250
            stopIndex3250 =
                index3250
            stopReason3250 =
                "point_gap"
            break
        }

        val nextInward3250 =
            inwardCoordinate3250(
                next3250
            )

        /*
         * Reversión ACUMULADA contra el punto más interior visto.
         *
         * Un reflejo que vuelve lentamente hacia afuera también termina
         * excediendo esta tolerancia y se corta.
         */
        val reversePx3250 =
            maxOf(
                0f,
                bestInwardCoordinate3250 -
                        nextInward3250
            )

        val reverseMm3250 =
            reversePx3250 /
                    pxPerMm3250

        maxReverseSeenMm3250 =
            maxOf(
                maxReverseSeenMm3250,
                reverseMm3250
            )

        if (
            reverseMm3250 >
            ARC_LOCAL_REVERSE_TOL_MM_3250
        ) {
            stopPoint3250 =
                next3250
            stopIndex3250 =
                index3250
            stopReason3250 =
                "reverse_outward"
            break
        }

        accepted3250 +=
            PointF(
                next3250.x,
                next3250.y
            )

        pathMm3250 +=
            pointGapMm3250

        if (
            nextInward3250 >
            bestInwardCoordinate3250
        ) {
            bestInwardCoordinate3250 =
                nextInward3250
        }

        previous3250 =
            next3250

        if (
            pathMm3250 >=
            ARC_LOCAL_MAX_PATH_MM_3250
        ) {
            stopReason3250 =
                "max_audit_path"
            break
        }

        index3250 +=
            step3250
    }

    val inwardSpanPx3250 =
        maxOf(
            0f,
            bestInwardCoordinate3250 -
                    anchorInward3250
        )

    val inwardSpanMm3250 =
        inwardSpanPx3250 /
                pxPerMm3250

    val rejectedPreview3250 =
        ArrayList<PointF>()

    if (
        stopIndex3250 in
        points3250.indices
    ) {
        var previewIndex3250 =
            stopIndex3250

        var previewCount3250 = 0

        while (
            previewIndex3250 in points3250.indices &&
            previewCount3250 <
            ARC_LOCAL_REJECT_PREVIEW_POINTS_3250
        ) {
            val p3250 =
                points3250[previewIndex3250]

            if (
                p3250.x.isFinite() &&
                p3250.y.isFinite()
            ) {
                rejectedPreview3250 +=
                    PointF(
                        p3250.x,
                        p3250.y
                    )
            }

            previewIndex3250 +=
                step3250
            previewCount3250++
        }
    }

    return RadialHoleArcLocalBranchAudit3250(
        acceptedPoints3250 =
            accepted3250,
        stopPoint3250 =
            stopPoint3250?.let {
                PointF(
                    it.x,
                    it.y
                )
            },
        rejectedPreviewPoints3250 =
            rejectedPreview3250,
        pathMm3250 =
            pathMm3250,
        inwardSpanMm3250 =
            inwardSpanMm3250,
        maxReverseMm3250 =
            maxReverseSeenMm3250,
        maxPointGapMm3250 =
            maxGapSeenMm3250,
        stopReason3250 =
            stopReason3250
    )
}


/*
 * ============================================================
 * V8 - TRACK LOCAL ANCLADO AL FIRST
 * ============================================================
 */
private fun arcLocalTrackFromContact3250(
    input3250: RadialHoleWidthInputProposal3250,
    contact3250: RadialHoleArcContactAudit3250,
    side3250: String,
    pxPerMm3250: Float
): RadialHoleArcLocalTrackAudit3250 {

    fun unavailable3250(
        reason3250: String
    ): RadialHoleArcLocalTrackAudit3250 =
        RadialHoleArcLocalTrackAudit3250(
            available3250 =
                false,
            side3250 =
                side3250,
            anchorXPx3250 =
                contact3250.xPx3250,
            anchorYPx3250 =
                contact3250.yPx3250,
            sourcePolyIndex3250 =
                contact3250.sourcePolyIndex3250,
            sourceSegIndex3250 =
                contact3250.sourceSegIndex3250,
            reason3250 =
                reason3250
        )

    if (
        (side3250 != "LEFT" && side3250 != "RIGHT") ||
        !pxPerMm3250.isFinite() ||
        pxPerMm3250 <= 0f
    ) {
        return unavailable3250(
            "local_invalid_scale_or_side"
        )
    }

    val sourcePoly3250 =
        input3250
            .sourcePolysFull3250
            .firstOrNull {
                it.sourcePolyIndex3250 ==
                        contact3250.sourcePolyIndex3250
            }
            ?: return unavailable3250(
                "local_source_poly_not_found"
            )

    val points3250 =
        sourcePoly3250.pointsLocal3250

    val seg3250 =
        contact3250.sourceSegIndex3250

    /*
     * En el radial actual los segmentos de una poly son:
     * points[i] -> points[i+1], con i < lastIndex.
     */
    if (
        points3250.size < 2 ||
        seg3250 < 0 ||
        seg3250 >= points3250.lastIndex
    ) {
        return unavailable3250(
            "local_source_seg_invalid"
        )
    }

    val anchor3250 =
        PointF(
            contact3250.xPx3250,
            contact3250.yPx3250
        )

    val before3250 =
        arcWalkLocalBranch3250(
            points3250 =
                points3250,
            anchor3250 =
                anchor3250,
            firstIndex3250 =
                seg3250,
            step3250 =
                -1,
            side3250 =
                side3250,
            pxPerMm3250 =
                pxPerMm3250
        )

    val after3250 =
        arcWalkLocalBranch3250(
            points3250 =
                points3250,
            anchor3250 =
                anchor3250,
            firstIndex3250 =
                seg3250 + 1,
            step3250 =
                +1,
            side3250 =
                side3250,
            pxPerMm3250 =
                pxPerMm3250
        )

    val bestSpan3250 =
        maxOf(
            before3250.inwardSpanMm3250,
            after3250.inwardSpanMm3250
        )

    val beforeSupported3250 =
        before3250.inwardSpanMm3250 >=
                ARC_LOCAL_MIN_SUPPORT_MM_3250

    val afterSupported3250 =
        after3250.inwardSpanMm3250 >=
                ARC_LOCAL_MIN_SUPPORT_MM_3250

    /*
     * Deliberadamente alcanza UNA rama.
     *
     * No queremos repetir el sesgo V7 de exigir un recorrido extenso
     * a ambos lados para aceptar que el extremo observado existe.
     */
    val locallySupported3250 =
        beforeSupported3250 ||
                afterSupported3250

    return RadialHoleArcLocalTrackAudit3250(
        available3250 =
            true,
        side3250 =
            side3250,
        anchorXPx3250 =
            contact3250.xPx3250,
        anchorYPx3250 =
            contact3250.yPx3250,
        sourcePolyIndex3250 =
            contact3250.sourcePolyIndex3250,
        sourceSegIndex3250 =
            contact3250.sourceSegIndex3250,
        branchBefore3250 =
            before3250,
        branchAfter3250 =
            after3250,
        bestInwardSpanMm3250 =
            bestSpan3250,
        bothBranchesSupported3250 =
            beforeSupported3250 &&
                    afterSupported3250,
        locallySupported3250 =
            locallySupported3250,
        reason3250 =
            when {
                beforeSupported3250 && afterSupported3250 ->
                    "local_both_branches_supported"

                beforeSupported3250 ->
                    "local_before_supported"

                afterSupported3250 ->
                    "local_after_supported"

                else ->
                    "local_no_branch_support"
            }
    )
}


/*
 * ============================================================
 * V8 - ELECCIÓN EXPERIMENTAL DIRECTA DESDE BANDAS X
 * ============================================================
 *
 * IMPORTANTE:
 *
 * No usa arcWallCandidates3250().
 *
 * Por lo tanto una X real que V7 haya descartado por falta de minSpan
 * sigue existiendo para esta auditoría local.
 */
private fun arcChoosePairLocalV8_3250(
    input3250: RadialHoleWidthInputProposal3250,
    columns3250: List<RadialHoleArcVerticalColumnAudit3250>,
    pxPerMm3250: Float
): Pair<RadialHoleArcLocalPairAudit3250?, Int> {

    if (
        columns3250.size < 2 ||
        !input3250.hboxInnerMm3250.isFinite() ||
        input3250.hboxInnerMm3250 <= 0f ||
        !input3250.pxPerMmGuess3250.isFinite() ||
        input3250.pxPerMmGuess3250 <= 0f ||
        !pxPerMm3250.isFinite() ||
        pxPerMm3250 <= 0f
    ) {
        return null to 0
    }

    val expectedWidthPx3250 =
        input3250.hboxInnerMm3250 *
                input3250.pxPerMmGuess3250

    if (
        !expectedWidthPx3250.isFinite() ||
        expectedWidthPx3250 <= 0f
    ) {
        return null to 0
    }

    val pairs3250 =
        ArrayList<RadialHoleArcLocalPairAudit3250>()

    for (
    leftIndex3250 in
    0 until columns3250.lastIndex
    ) {
        val leftColumn3250 =
            columns3250[leftIndex3250]

        for (
        rightIndex3250 in
        leftIndex3250 + 1 until columns3250.size
        ) {
            val rightColumn3250 =
                columns3250[rightIndex3250]

            if (
                rightColumn3250.xPx3250 <=
                leftColumn3250.xPx3250
            ) {
                continue
            }

            val sameY3250 =
                arcCommonYMatches3250(
                    leftColumn3250 =
                        leftColumn3250,
                    rightColumn3250 =
                        rightColumn3250,
                    pxPerMm3250 =
                        pxPerMm3250
                )

            for (
            match3250 in
            sameY3250
            ) {
                val leftContact3250 =
                    match3250.leftContact3250

                val rightContact3250 =
                    match3250.rightContact3250

                val widthPx3250 =
                    rightContact3250.xPx3250 -
                            leftContact3250.xPx3250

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
                    ) /
                            expectedWidthPx3250

                if (
                    input3250.widthSearchTolFrac3250.isFinite() &&
                    input3250.widthSearchTolFrac3250 > 0f &&
                    widthErrFrac3250 >
                    input3250.widthSearchTolFrac3250
                ) {
                    continue
                }

                val leftTrack3250 =
                    arcLocalTrackFromContact3250(
                        input3250 =
                            input3250,
                        contact3250 =
                            leftContact3250,
                        side3250 =
                            "LEFT",
                        pxPerMm3250 =
                            pxPerMm3250
                    )

                val rightTrack3250 =
                    arcLocalTrackFromContact3250(
                        input3250 =
                            input3250,
                        contact3250 =
                            rightContact3250,
                        side3250 =
                            "RIGHT",
                        pxPerMm3250 =
                            pxPerMm3250
                    )

                val localPairSupported3250 =
                    leftTrack3250.locallySupported3250 &&
                            rightTrack3250.locallySupported3250

                val weakestSpan3250 =
                    minOf(
                        leftTrack3250.bestInwardSpanMm3250,
                        rightTrack3250.bestInwardSpanMm3250
                    )

                val pairPxPerMm3250 =
                    widthPx3250 /
                            input3250.hboxInnerMm3250

                pairs3250 +=
                    RadialHoleArcLocalPairAudit3250(
                        leftContact3250 =
                            leftContact3250,
                        rightContact3250 =
                            rightContact3250,
                        leftTrack3250 =
                            leftTrack3250,
                        rightTrack3250 =
                            rightTrack3250,
                        widthPx3250 =
                            widthPx3250,
                        pxPerMm3250 =
                            pairPxPerMm3250,
                        widthErrFrac3250 =
                            widthErrFrac3250,
                        commonYDeltaMm3250 =
                            match3250.yDeltaMm3250,
                        commonYMeanPx3250 =
                            match3250.meanYPx3250,
                        locallySupported3250 =
                            localPairSupported3250,
                        weakestLocalSpanMm3250 =
                            weakestSpan3250
                    )
            }
        }
    }

    /*
     * No gana "el que tiene más curva".
     *
     * 1) primero se prefiere que ambos FIRST tengan apoyo local;
     * 2) después manda coherencia HBOX;
     * 3) después misma Y;
     * 4) span sólo desempata.
     */
    val best3250 =
        pairs3250
            .minWithOrNull(
                compareBy<RadialHoleArcLocalPairAudit3250> {
                    if (it.locallySupported3250) {
                        0
                    } else {
                        1
                    }
                }
                    .thenBy {
                        it.widthErrFrac3250
                    }
                    .thenBy {
                        it.commonYDeltaMm3250
                    }
                    .thenByDescending {
                        it.weakestLocalSpanMm3250
                    }
            )

    Log.d(
        ARC_AUDIT_TAG_3250,
        "ARC_LOCAL_V8_RESULT3250[${input3250.eye3250}] " +
                "pairs=${pairs3250.size} " +
                "selected=${best3250 != null} " +
                "supported=${best3250?.locallySupported3250} " +
                "widthPx=${best3250?.widthPx3250} " +
                "pxmm=${best3250?.pxPerMm3250} " +
                "leftSpanMm=${best3250?.leftTrack3250?.bestInwardSpanMm3250} " +
                "rightSpanMm=${best3250?.rightTrack3250?.bestInwardSpanMm3250} " +
                "leftStopBefore=${best3250?.leftTrack3250?.branchBefore3250?.stopReason3250} " +
                "leftStopAfter=${best3250?.leftTrack3250?.branchAfter3250?.stopReason3250} " +
                "rightStopBefore=${best3250?.rightTrack3250?.branchBefore3250?.stopReason3250} " +
                "rightStopAfter=${best3250?.rightTrack3250?.branchAfter3250?.stopReason3250}"
    )

    best3250?.let { selected3250 ->
        Log.d(
            ARC_AUDIT_TAG_3250,
            "ARC_LOCAL_V8_SELECTED3250[${input3250.eye3250}] " +
                    "L=(${"%.2f".format(selected3250.leftContact3250.xPx3250)},${"%.2f".format(selected3250.leftContact3250.yPx3250)}) " +
                    "R=(${"%.2f".format(selected3250.rightContact3250.xPx3250)},${"%.2f".format(selected3250.rightContact3250.yPx3250)}) " +
                    "measureY=${"%.2f".format(selected3250.commonYMeanPx3250)} " +
                    "sameYDeltaMm=${"%.3f".format(selected3250.commonYDeltaMm3250)} " +
                    "widthPx=${"%.2f".format(selected3250.widthPx3250)} " +
                    "pxmm=${"%.4f".format(selected3250.pxPerMm3250)} " +
                    "widthErrFrac=${"%.4f".format(selected3250.widthErrFrac3250)} " +
                    "supported=${selected3250.locallySupported3250} " +
                    "weakestSpanMm=${"%.3f".format(selected3250.weakestLocalSpanMm3250)} " +
                    "leftPoly=${selected3250.leftContact3250.sourcePolyIndex3250} " +
                    "leftSeg=${selected3250.leftContact3250.sourceSegIndex3250} " +
                    "leftRay=${selected3250.leftContact3250.rayIndex3250} " +
                    "leftSpanMm=${"%.3f".format(selected3250.leftTrack3250.bestInwardSpanMm3250)} " +
                    "leftBefore=${selected3250.leftTrack3250.branchBefore3250.stopReason3250} " +
                    "leftAfter=${selected3250.leftTrack3250.branchAfter3250.stopReason3250} " +
                    "rightPoly=${selected3250.rightContact3250.sourcePolyIndex3250} " +
                    "rightSeg=${selected3250.rightContact3250.sourceSegIndex3250} " +
                    "rightRay=${selected3250.rightContact3250.rayIndex3250} " +
                    "rightSpanMm=${"%.3f".format(selected3250.rightTrack3250.bestInwardSpanMm3250)} " +
                    "rightBefore=${selected3250.rightTrack3250.branchBefore3250.stopReason3250} " +
                    "rightAfter=${selected3250.rightTrack3250.branchAfter3250.stopReason3250}"
        )
    }

    return best3250 to
            pairs3250.size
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
    pairCount3250: Int = 0,
    localV8Pair3250: RadialHoleArcLocalPairAudit3250? = null,
    localV8PairCount3250: Int = 0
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
            pairCount3250,

        localV8SelectedPair3250 =
            localV8Pair3250,

        localV8PairCount3250 =
            localV8PairCount3250
    )
}


/*
 * ============================================================
 * AUDITOR V7 + V8 EXPERIMENTAL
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
     * ========================================================
     * V8 EXPERIMENTAL
     * ========================================================
     *
     * Se calcula DIRECTAMENTE desde las bandas X V7, antes de que
     * arcWallCandidates3250 pueda descartar un extremo por minSpan.
     *
     * V8 no cambia V7 ni métricas. Sólo viaja en el resultado para debug.
     */
    val (
        localV8Pair3250,
        localV8PairCount3250
    ) =
        arcChoosePairLocalV8_3250(
            input3250 =
                input3250,
            columns3250 =
                columns3250,
            pxPerMm3250 =
                scale3250
        )

    Log.d(
        ARC_AUDIT_TAG_3250,
        "ARC_AUDIT_V8_COMPARE3250[${input3250.eye3250}] " +
                "v8Pairs=$localV8PairCount3250 " +
                "v8Selected=${localV8Pair3250 != null} " +
                "v8Supported=${localV8Pair3250?.locallySupported3250} " +
                "v8WidthPx=${localV8Pair3250?.widthPx3250} " +
                "v8Pxmm=${localV8Pair3250?.pxPerMm3250}"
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
                columns3250,
            localV8Pair3250 =
                localV8Pair3250,
            localV8PairCount3250 =
                localV8PairCount3250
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
                wallCandidates3250,
            localV8Pair3250 =
                localV8Pair3250,
            localV8PairCount3250 =
                localV8PairCount3250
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
                pairCount3250,
            localV8Pair3250 =
                localV8Pair3250,
            localV8PairCount3250 =
                localV8PairCount3250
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

    /*
     * Comparación FINAL entre los dos ganadores reales.
     * Acá V7 ya tiene selectedPair3250 y su px/mm físico calculado;
     * V8 ya trae su par local completo. No altera ninguna autoridad.
     */
    localV8Pair3250?.let { v83250 ->
        val v7Left3250 = selectedPair3250.leftMeasureContact3250
        val v7Right3250 = selectedPair3250.rightMeasureContact3250

        val v7LeftX3250 = v7Left3250.xPx3250
        val v7RightX3250 = v7Right3250.xPx3250
        val v7Y3250 = selectedPair3250.commonYMeanPx3250

        val v8LeftX3250 = v83250.leftContact3250.xPx3250
        val v8RightX3250 = v83250.rightContact3250.xPx3250
        val v8Y3250 = v83250.commonYMeanPx3250

        val deltaLeftPx3250 = v8LeftX3250 - v7LeftX3250
        val deltaRightPx3250 = v8RightX3250 - v7RightX3250
        val deltaWidthPx3250 = v83250.widthPx3250 - auditWidthPx3250
        val deltaYPx3250 = v8Y3250 - v7Y3250
        val deltaPxmm3250 = v83250.pxPerMm3250 - pxPerMmAudit3250

        Log.d(
            ARC_AUDIT_TAG_3250,
            "ARC_V8_VS_V7_SELECTED3250[${input3250.eye3250}] " +
                    "hboxMm=${"%.3f".format(input3250.hboxInnerMm3250)} " +
                    "V7_L=(${"%.2f".format(v7Left3250.xPx3250)},${"%.2f".format(v7Left3250.yPx3250)}) " +
                    "V7_R=(${"%.2f".format(v7Right3250.xPx3250)},${"%.2f".format(v7Right3250.yPx3250)}) " +
                    "V7_Y=${"%.2f".format(v7Y3250)} " +
                    "V7_W=${"%.2f".format(auditWidthPx3250)} " +
                    "V7_PXMM=${"%.4f".format(pxPerMmAudit3250)} " +
                    "V7_dYmm=${"%.3f".format(selectedPair3250.commonYDeltaMm3250)} " +
                    "V7_Lpoly=${v7Left3250.sourcePolyIndex3250} " +
                    "V7_Lseg=${v7Left3250.sourceSegIndex3250} " +
                    "V7_Rpoly=${v7Right3250.sourcePolyIndex3250} " +
                    "V7_Rseg=${v7Right3250.sourceSegIndex3250} " +
                    "V8_L=(${"%.2f".format(v83250.leftContact3250.xPx3250)},${"%.2f".format(v83250.leftContact3250.yPx3250)}) " +
                    "V8_R=(${"%.2f".format(v83250.rightContact3250.xPx3250)},${"%.2f".format(v83250.rightContact3250.yPx3250)}) " +
                    "V8_Y=${"%.2f".format(v8Y3250)} " +
                    "V8_W=${"%.2f".format(v83250.widthPx3250)} " +
                    "V8_PXMM=${"%.4f".format(v83250.pxPerMm3250)} " +
                    "V8_dYmm=${"%.3f".format(v83250.commonYDeltaMm3250)} " +
                    "V8_supported=${v83250.locallySupported3250} " +
                    "V8_Lpoly=${v83250.leftContact3250.sourcePolyIndex3250} " +
                    "V8_Lseg=${v83250.leftContact3250.sourceSegIndex3250} " +
                    "V8_Rpoly=${v83250.rightContact3250.sourcePolyIndex3250} " +
                    "V8_Rseg=${v83250.rightContact3250.sourceSegIndex3250} " +
                    "dL=${"%+.2f".format(deltaLeftPx3250)} " +
                    "dR=${"%+.2f".format(deltaRightPx3250)} " +
                    "dW=${"%+.2f".format(deltaWidthPx3250)} " +
                    "dY=${"%+.2f".format(deltaYPx3250)} " +
                    "dPXMM=${"%+.4f".format(deltaPxmm3250)}"
        )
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
                pairCount3250,
            localV8Pair3250 =
                localV8Pair3250,
            localV8PairCount3250 =
                localV8PairCount3250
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
            pairCount3250,

        localV8SelectedPair3250 =
            localV8Pair3250,

        localV8PairCount3250 =
            localV8PairCount3250
    )
}
