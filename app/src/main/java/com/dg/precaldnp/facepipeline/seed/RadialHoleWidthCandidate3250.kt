@file:Suppress("MemberVisibilityCanBePrivate", "unused")

package com.dg.precaldnp.facepipeline.seed

/*
 * Medidor operativo de HBOX interno para DNPxIA pipeline 3250.
 *
 * Reemplaza:
 * app/src/main/java/com/dg/precaldnp/facepipeline/seed/RadialHoleWidthCandidate3250.kt
 *
 * - Mide desde FIRST radial aceptado.
 * - Exige extremos bilaterales en la misma Y.
 * - Exige varias Y reales en la misma X y del mismo run.
 * - La altura mínima de cada pared se relaciona con el HBOX esperado.
 * - Un candidato válido queda habilitado para métricas.
 *
 * Los nombres públicos que contienen Proposal3250 se conservan para no romper
 * las llamadas existentes del pipeline.
 */

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import androidx.core.graphics.createBitmap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Contacto FIRST radial recibido por este medidor. */
data class RadialHoleContactProposal3250(
    val x3250: Float,
    val y3250: Float,
    val thetaDeg3250: Float,
    val rPx3250: Float,
    val sourcePolyIndex3250: Int,
    val sourceSegIndex3250: Int,
    val orientation3250: String,
    val accepted3250: Boolean,
    val reason3250: String
)

/**
 * Polilínea fuente densa autorizable por los contactos radiales.
 * Radial no mide con estos puntos completos; sólo habilita recortes por sourceSegIndex.
 */
data class RadialHoleSourcePolyProposal3250(
    val sourcePolyIndex3250: Int,
    val pointsLocal3250: List<PointF>
)

/** Input operativo. No depende del scanner. */
data class RadialHoleWidthInputProposal3250(
    val eye3250: String,
    val pupilX3250: Float,
    val pupilY3250: Float,
    val midlineX3250: Float,
    val hboxInnerMm3250: Float,
    val pxPerMmGuess3250: Float,
    val filAxisToHboxDyMm3250: Float,
    val firstContacts3250: List<RadialHoleContactProposal3250>,

    // Polilíneas fuente completas. Se usan sólo recortadas por runs radiales coherentes.
    val sourcePolysFull3250: List<RadialHoleSourcePolyProposal3250> = emptyList(),

    // Banda angular inicial para paredes izquierda/derecha del agujero.
    // 0° derecha, ±180° izquierda, respecto al sistema radial actual.
    val thetaHalfBandDeg3250: Float = 28f,

    // Conservado por compatibilidad: sólo agrupa continuidad vertical de runs.
    // NO autoriza diferencia de Y entre los extremos del ancho.
    val pairMaxYDiffPx3250: Float = 12f,

    // Tolerancia contra Y esperada del HBOX del FIL.
    val expectedYTolPx3250: Float = 14f,

    // Tolerancia de aceptación contra HBOX esperado.
    val widthTolFrac3250: Float = 0.10f,

    // Tolerancia amplia de búsqueda para no descartar demasiado en modo auditoría.
    val widthSearchTolFrac3250: Float = 0.18f,

    // Una intersección aislada no alcanza para declarar una pared. Alrededor
    // del X elegido deben existir puntos reales del mismo run en varias Y.
    // La tolerancia X y la altura mínima se escalan con el HBOX esperado.
    val wallSameXTolHboxFrac3250: Float = 0.015f,
    val minWallYSpanHboxFrac3250: Float = 0.07f,
    val minWallDistinctYRows3250: Int = 8,
    val minWallYCoverage3250: Float = 0.55f,

    val minSupport3250: Float = 0.35f,
    val minConfidence3250: Float = 0.55f
)

/** Candidato de ancho del agujero interno. */
data class RadialHoleWidthCandidate3250(
    val valid3250: Boolean,
    val eye3250: String,

    val yPx3250: Float,
    val leftInnerWallX3250: Float,
    val rightInnerWallX3250: Float,
    val nasalInnerWallX3250: Float,
    val temporalInnerWallX3250: Float,
    val widthPx3250: Float,
    val centerX3250: Float,
    val pxPerMmFromWidth3250: Float,

    val expectedWidthPx3250: Float,
    val widthErrPx3250: Float,
    val widthErrFrac3250: Float,
    val expectedY3250: Float,
    val yErrPx3250: Float,
    val pairYDiffPx3250: Float,

    val leftSupport3250: Float,
    val rightSupport3250: Float,
    val bilateralSupport3250: Float,
    val confidence3250: Float,

    val leftThetaDeg3250: Float,
    val rightThetaDeg3250: Float,
    val leftSourcePolyIndex3250: Int,
    val rightSourcePolyIndex3250: Int,
    val leftSourceSegIndex3250: Int,
    val rightSourceSegIndex3250: Int,

    val thetaBandMode3250: String,
    val source3250: String,
    val selectedForMetrics3250: Boolean = valid3250,
    val reason3250: String,

    // Flags nuevos para no mezclar observación con prior.
    // wallPairValid = geometría real: existe inner bilateral A+B.
    // widthCompatible = el ancho observado no contradice groseramente al FIL guess.
    // scaleTight = comparación fina contra FIL guess; hoy sólo auditoría.
    // yPriorWarning = el Y observado se alejó del prior, pero no mata solo.
    val wallPairValid3250: Boolean = false,
    val widthCompatible3250: Boolean = false,
    val scaleTight3250: Boolean = false,
    val yPriorWarning3250: Boolean = false,

    val seedX3250: Float = Float.NaN,
    val searchYMin3250: Float = Float.NaN,
    val searchYMax3250: Float = Float.NaN,
    val measureYMin3250: Float = Float.NaN,
    val measureYMax3250: Float = Float.NaN,
    val leftRunTop3250: Float = Float.NaN,
    val leftRunBottom3250: Float = Float.NaN,
    val rightRunTop3250: Float = Float.NaN,
    val rightRunBottom3250: Float = Float.NaN,
    val leftHitCount3250: Int = 0,
    val rightHitCount3250: Int = 0,

    val denseLeftPtsCount3250: Int = 0,
    val denseRightPtsCount3250: Int = 0,
    val denseLeftRuns3250: Int = 0,
    val denseRightRuns3250: Int = 0,
    val denseJoinedRuns3250: Int = 0,
    val rowSupportLeft3250: Int = 0,
    val rowSupportRight3250: Int = 0,

    val minRequiredWallYSpanPx3250: Float = Float.NaN,
    val leftColumnYSpanPx3250: Float = Float.NaN,
    val rightColumnYSpanPx3250: Float = Float.NaN,
    val leftColumnDistinctYRows3250: Int = 0,
    val rightColumnDistinctYRows3250: Int = 0,
    val leftColumnCoverage3250: Float = 0f,
    val rightColumnCoverage3250: Float = 0f,

    val denseLeftPtsForDebug3250: List<PointF> = emptyList(),
    val denseRightPtsForDebug3250: List<PointF> = emptyList(),
    val leftColumnPtsForDebug3250: List<PointF> = emptyList(),
    val rightColumnPtsForDebug3250: List<PointF> = emptyList()
)

data class RadialHoleWidthSelection3250(
    val candidate3250: RadialHoleWidthCandidate3250?,
    val candidates3250: List<RadialHoleWidthCandidate3250>,
    val pxPerMm3250: Float,
    val valid3250: Boolean,
    val selectedForMetrics3250: Boolean = valid3250,
    val reason3250: String
)

fun selectRadialHoleWidthCandidate3250(
    input3250: RadialHoleWidthInputProposal3250
): RadialHoleWidthSelection3250 {
    val candidates3250 =
        buildRadialHoleWidthCandidates3250(input3250)

    val best3250 =
        candidates3250.maxWithOrNull(
            compareBy<RadialHoleWidthCandidate3250> { it.valid3250 }
                .thenBy { it.wallPairValid3250 }
                .thenBy { it.widthCompatible3250 }
                .thenBy { it.scaleTight3250 }
                .thenBy { it.confidence3250 }
                .thenBy { it.bilateralSupport3250 }
                .thenBy { -safeAbsForSort3250(it.widthErrPx3250) }
                .thenBy { -safeAbsForSort3250(it.yErrPx3250) }
        )

    val pxmm3250 =
        pxPerMmFromRadialHoleWidthCandidate3250(
            candidate3250 = best3250,
            hboxInnerMm3250 = input3250.hboxInnerMm3250
        )

    val valid3250 =
        best3250?.valid3250 == true &&
                pxmm3250.isFinite() &&
                pxmm3250 > 0.1f

    return RadialHoleWidthSelection3250(
        candidate3250 = best3250,
        candidates3250 = candidates3250,
        pxPerMm3250 = pxmm3250,
        valid3250 = valid3250,
        selectedForMetrics3250 = valid3250,
        reason3250 = when {
            best3250 == null -> "no_radial_hole_width_candidate"
            !pxmm3250.isFinite() || pxmm3250 <= 0.1f -> "bad_radial_hole_width_pxmm"
            valid3250 -> "ok_radial_hole_width_candidate_selected"
            else -> best3250.reason3250
        }
    )
}


fun buildRadialHoleWidthCandidates3250(
    input3250: RadialHoleWidthInputProposal3250
): List<RadialHoleWidthCandidate3250> {
    if (!basicInputOk3250(input3250)) return emptyList()

    val dense3250 =
        buildRadialDenseWidthCandidates3250(input3250)

    if (dense3250.isNotEmpty()) {
        return dense3250
    }

    // Sin polilínea densa no se puede demostrar que existan varias Y en la
    // misma X. El fallback por contactos queda sólo como código de auditoría,
    // pero ya no puede fabricar una pared ni devolver un candidato aceptable.
    return emptyList()
}

private data class DensePoint3250(
    val p3250: PointF,
    val sourcePolyIndex3250: Int,
    val sourceSegIndex3250: Int,
    val side3250: Int
)

private data class DenseWallRun3250(
    val side3250: Int,
    val sourcePolyIndex3250: Int,
    val contacts3250: List<RadialHoleContactProposal3250>,
    val points3250: List<DensePoint3250>,
    val joinedCount3250: Int
) {
    val yMin3250: Float
        get() = points3250.map { it.p3250.y }.filter { it.isFinite() }.minOrNull() ?: Float.NaN

    val yMax3250: Float
        get() = points3250.map { it.p3250.y }.filter { it.isFinite() }.maxOrNull() ?: Float.NaN

    val firstContact3250: RadialHoleContactProposal3250?
        get() = contacts3250.minByOrNull { it.sourceSegIndex3250 }

    val lastContact3250: RadialHoleContactProposal3250?
        get() = contacts3250.maxByOrNull { it.sourceSegIndex3250 }
}

private data class DenseMeasureRow3250(
    val y3250: Float,
    val leftX3250: Float,
    val rightX3250: Float,
    val width3250: Float,
    val leftSupport3250: Int,
    val rightSupport3250: Int,
    val leftPoint3250: DensePoint3250?,
    val rightPoint3250: DensePoint3250?,
    val leftColumn3250: DenseWallColumnSupport3250 = DenseWallColumnSupport3250(
        false, emptyList(), 0f, 0, 0f, Float.NaN
    ),
    val rightColumn3250: DenseWallColumnSupport3250 = DenseWallColumnSupport3250(
        false, emptyList(), 0f, 0, 0f, Float.NaN
    )
)

private data class DenseWallColumnSupport3250(
    val valid3250: Boolean,
    val points3250: List<DensePoint3250>,
    val ySpanPx3250: Float,
    val distinctYRows3250: Int,
    val coverage3250: Float,
    val requiredYSpanPx3250: Float
)

private data class DenseUniverse3250(
    val seedX3250: Float,
    val leftRuns3250: List<DenseWallRun3250>,
    val rightRuns3250: List<DenseWallRun3250>,
    val joinedRuns3250: Int
) {
    val leftPts3250: List<DensePoint3250>
        get() = leftRuns3250.flatMap { it.points3250 }

    val rightPts3250: List<DensePoint3250>
        get() = rightRuns3250.flatMap { it.points3250 }
}

/**
 * Interseca los segmentos densos autorizados con una fila horizontal exacta.
 *
 * No se buscan puntos "cercanos" a Y: cada X devuelta pertenece a la misma
 * coordenada y3250. Esto evita construir un ancho con un extremo más alto que
 * el otro. Tampoco se unen huecos entre polilíneas o segmentos no consecutivos.
 */
private fun denseIntersectionsAtSameY3250(
    runs3250: List<DenseWallRun3250>,
    y3250: Float
): List<DensePoint3250> {
    if (!y3250.isFinite()) return emptyList()

    val raw3250 = ArrayList<DensePoint3250>()
    val eps3250 = 1e-3f

    fun addIntersection3250(
        x3250: Float,
        sourcePolyIndex3250: Int,
        sourceSegIndex3250: Int,
        side3250: Int
    ) {
        if (!x3250.isFinite()) return
        raw3250 += DensePoint3250(
            p3250 = PointF(x3250, y3250),
            sourcePolyIndex3250 = sourcePolyIndex3250,
            sourceSegIndex3250 = sourceSegIndex3250,
            side3250 = side3250
        )
    }

    for (run3250 in runs3250) {
        val pts3250 = run3250.points3250
        if (pts3250.size < 2) continue

        for (i3250 in 0 until pts3250.lastIndex) {
            val a3250 = pts3250[i3250]
            val b3250 = pts3250[i3250 + 1]

            if (a3250.sourcePolyIndex3250 != b3250.sourcePolyIndex3250) continue
            if (abs(a3250.sourceSegIndex3250 - b3250.sourceSegIndex3250) != 1) continue

            val ax3250 = a3250.p3250.x
            val ay3250 = a3250.p3250.y
            val bx3250 = b3250.p3250.x
            val by3250 = b3250.p3250.y

            if (
                !ax3250.isFinite() || !ay3250.isFinite() ||
                !bx3250.isFinite() || !by3250.isFinite()
            ) {
                continue
            }

            val dy3250 = by3250 - ay3250
            val sourceSegIndex3250 = min(a3250.sourceSegIndex3250, b3250.sourceSegIndex3250)

            if (abs(dy3250) <= eps3250) {
                if (abs(y3250 - ay3250) <= eps3250) {
                    addIntersection3250(
                        x3250 = ax3250,
                        sourcePolyIndex3250 = a3250.sourcePolyIndex3250,
                        sourceSegIndex3250 = sourceSegIndex3250,
                        side3250 = run3250.side3250
                    )
                    addIntersection3250(
                        x3250 = bx3250,
                        sourcePolyIndex3250 = a3250.sourcePolyIndex3250,
                        sourceSegIndex3250 = sourceSegIndex3250,
                        side3250 = run3250.side3250
                    )
                }
                continue
            }

            val yMin3250 = min(ay3250, by3250)
            val yMax3250 = max(ay3250, by3250)
            if (y3250 < yMin3250 - eps3250 || y3250 > yMax3250 + eps3250) continue

            val t3250 = ((y3250 - ay3250) / dy3250).coerceIn(0f, 1f)
            val x3250 = ax3250 + (bx3250 - ax3250) * t3250

            addIntersection3250(
                x3250 = x3250,
                sourcePolyIndex3250 = a3250.sourcePolyIndex3250,
                sourceSegIndex3250 = sourceSegIndex3250,
                side3250 = run3250.side3250
            )
        }
    }

    // Un vértice puede pertenecer a dos segmentos consecutivos. Se conserva
    // una sola intersección geométrica para no inflar el soporte de la fila.
    val unique3250 = ArrayList<DensePoint3250>()
    for (p3250 in raw3250.sortedBy { it.p3250.x }) {
        val duplicate3250 =
            unique3250.any { q3250 ->
                abs(q3250.p3250.x - p3250.p3250.x) <= 0.20f
            }
        if (!duplicate3250) unique3250 += p3250
    }

    return unique3250
}

private fun buildRadialDenseWidthCandidates3250(
    input3250: RadialHoleWidthInputProposal3250
): List<RadialHoleWidthCandidate3250> {
    if (input3250.sourcePolysFull3250.isEmpty()) return emptyList()

    val firstAccepted3250 =
        input3250.firstContacts3250.filter { c3250 ->
            c3250.accepted3250 &&
                    c3250.x3250.isFinite() &&
                    c3250.y3250.isFinite() &&
                    c3250.rPx3250.isFinite() &&
                    c3250.thetaDeg3250.isFinite() &&
                    c3250.sourcePolyIndex3250 >= 0 &&
                    c3250.sourceSegIndex3250 >= 0 &&
                    c3250.orientation3250 != "UNKNOWN"
        }

    if (firstAccepted3250.size < 6) return emptyList()

    val expectedWidthPx3250 = expectedWidthPx3250(input3250)
    val expectedY3250 = expectedHboxY3250(input3250)

    val seedCandidates3250 =
        buildHoleSeedCandidatesX3250(
            input3250 = input3250,
            expectedWidthPx3250 = expectedWidthPx3250
        )

    val out3250 = ArrayList<RadialHoleWidthCandidate3250>()

    for (seedX3250 in seedCandidates3250) {
        val universe3250 =
            buildDenseUniverseForSeed3250(
                input3250 = input3250,
                firstAccepted3250 = firstAccepted3250,
                expectedWidthPx3250 = expectedWidthPx3250,
                seedX3250 = seedX3250
            ) ?: continue

        buildCandidateFromDenseUniverse3250(
            input3250 = input3250,
            universe3250 = universe3250,
            expectedWidthPx3250 = expectedWidthPx3250,
            expectedY3250 = expectedY3250
        )?.let { out3250 += it }
    }

    return out3250
}

private fun buildDenseUniverseForSeed3250(
    input3250: RadialHoleWidthInputProposal3250,
    firstAccepted3250: List<RadialHoleContactProposal3250>,
    expectedWidthPx3250: Float,
    seedX3250: Float
): DenseUniverse3250? {
    if (!seedX3250.isFinite()) return null

    val minDist3250 = radialHoleMinDistPx3250(expectedWidthPx3250)
    val maxDist3250 =
        radialHoleMaxDistPx3250(
            expectedWidthPx3250 = expectedWidthPx3250,
            firstAccepted3250 = firstAccepted3250,
            seedX3250 = seedX3250
        )

    if (!minDist3250.isFinite() || !maxDist3250.isFinite()) return null
    if (maxDist3250 <= minDist3250 + 5f) return null

    val leftContacts3250 =
        firstAccepted3250.filter { c3250 ->
            val dist3250 = seedX3250 - c3250.x3250
            dist3250 >= minDist3250 &&
                    dist3250 <= maxDist3250 &&
                    isHorizontalRayBand3250(
                        thetaDeg3250 = c3250.thetaDeg3250,
                        right3250 = false,
                        halfBandDeg3250 = input3250.thetaHalfBandDeg3250
                    )
        }

    val rightContacts3250 =
        firstAccepted3250.filter { c3250 ->
            val dist3250 = c3250.x3250 - seedX3250
            dist3250 >= minDist3250 &&
                    dist3250 <= maxDist3250 &&
                    isHorizontalRayBand3250(
                        thetaDeg3250 = c3250.thetaDeg3250,
                        right3250 = true,
                        halfBandDeg3250 = input3250.thetaHalfBandDeg3250
                    )
        }

    if (leftContacts3250.isEmpty() || rightContacts3250.isEmpty()) return null

    val sourceByIndex3250 =
        input3250.sourcePolysFull3250.associateBy { it.sourcePolyIndex3250 }

    val leftRuns3250 =
        buildDenseRunsFromContacts3250(
            contacts3250 = leftContacts3250,
            side3250 = -1,
            sourceByIndex3250 = sourceByIndex3250
        )

    val rightRuns3250 =
        buildDenseRunsFromContacts3250(
            contacts3250 = rightContacts3250,
            side3250 = +1,
            sourceByIndex3250 = sourceByIndex3250
        )

    if (leftRuns3250.isEmpty() || rightRuns3250.isEmpty()) return null

    val leftMerged3250 = mergeCloseDenseRuns3250(leftRuns3250, sourceByIndex3250)
    val rightMerged3250 = mergeCloseDenseRuns3250(rightRuns3250, sourceByIndex3250)

    if (leftMerged3250.isEmpty() || rightMerged3250.isEmpty()) return null

    val joined3250 =
        (leftMerged3250.sumOf { it.joinedCount3250 } - leftMerged3250.size).coerceAtLeast(0) +
                (rightMerged3250.sumOf { it.joinedCount3250 } - rightMerged3250.size).coerceAtLeast(0)

    return DenseUniverse3250(
        seedX3250 = seedX3250,
        leftRuns3250 = leftMerged3250,
        rightRuns3250 = rightMerged3250,
        joinedRuns3250 = joined3250
    )
}

private fun buildDenseRunsFromContacts3250(
    contacts3250: List<RadialHoleContactProposal3250>,
    side3250: Int,
    sourceByIndex3250: Map<Int, RadialHoleSourcePolyProposal3250>
): List<DenseWallRun3250> {
    val out3250 = ArrayList<DenseWallRun3250>()

    val grouped3250 =
        contacts3250
            .filter { c3250 ->
                c3250.sourcePolyIndex3250 >= 0 &&
                        c3250.sourceSegIndex3250 >= 0 &&
                        sourceByIndex3250.containsKey(c3250.sourcePolyIndex3250)
            }
            .groupBy { it.sourcePolyIndex3250 }

    for ((sourceIndex3250, group3250) in grouped3250) {
        val source3250 = sourceByIndex3250[sourceIndex3250] ?: continue
        if (source3250.pointsLocal3250.size < 2) continue

        val sorted3250 =
            group3250.sortedWith(
                compareBy<RadialHoleContactProposal3250> { it.sourceSegIndex3250 }
                    .thenBy { it.thetaDeg3250 }
            )

        var cur3250 = ArrayList<RadialHoleContactProposal3250>()

        fun commit3250() {
            if (cur3250.size < 2) {
                cur3250 = ArrayList()
                return
            }

            val dense3250 =
                clipSourcePolyForRun3250(
                    source3250 = source3250,
                    contacts3250 = cur3250,
                    side3250 = side3250
                )

            if (dense3250.size >= 4) {
                out3250 += DenseWallRun3250(
                    side3250 = side3250,
                    sourcePolyIndex3250 = sourceIndex3250,
                    contacts3250 = cur3250.toList(),
                    points3250 = dense3250,
                    joinedCount3250 = 1
                )
            }

            cur3250 = ArrayList()
        }

        for (c3250 in sorted3250) {
            val prev3250 = cur3250.lastOrNull()
            if (prev3250 == null) {
                cur3250 += c3250
                continue
            }

            val canContinue3250 =
                canContinueDenseRadialRun3250(
                    source3250 = source3250,
                    prev3250 = prev3250,
                    cur3250 = c3250
                )

            if (canContinue3250) {
                cur3250 += c3250
            } else {
                commit3250()
                cur3250 += c3250
            }
        }

        commit3250()
    }

    return out3250
}

private fun canContinueDenseRadialRun3250(
    source3250: RadialHoleSourcePolyProposal3250,
    prev3250: RadialHoleContactProposal3250,
    cur3250: RadialHoleContactProposal3250
): Boolean {
    val segGap3250 = abs(cur3250.sourceSegIndex3250 - prev3250.sourceSegIndex3250)
    if (segGap3250 > 45) return false

    val thetaGap3250 = angularDistanceDeg3250(prev3250.thetaDeg3250, cur3250.thetaDeg3250)
    if (thetaGap3250 > 8f) return false

    val endpointDist3250 =
        dist3250(
            PointF(prev3250.x3250, prev3250.y3250),
            PointF(cur3250.x3250, cur3250.y3250)
        )
    if (endpointDist3250 > 28f) return false

    val tangentDot3250 =
        abs(
            tangentDotAtSeg3250(
                source3250 = source3250,
                segA3250 = prev3250.sourceSegIndex3250,
                segB3250 = cur3250.sourceSegIndex3250
            )
        )

    return tangentDot3250 >= 0.72f
}

private fun mergeCloseDenseRuns3250(
    runs3250: List<DenseWallRun3250>,
    sourceByIndex3250: Map<Int, RadialHoleSourcePolyProposal3250>
): List<DenseWallRun3250> {
    if (runs3250.size <= 1) return runs3250

    val sorted3250 =
        runs3250.sortedWith(
            compareBy<DenseWallRun3250> { it.sourcePolyIndex3250 }
                .thenBy { it.contacts3250.minOfOrNull { c3250 -> c3250.sourceSegIndex3250 } ?: Int.MAX_VALUE }
        )

    val out3250 = ArrayList<DenseWallRun3250>()
    var cur3250 = sorted3250.first()

    for (i3250 in 1 until sorted3250.size) {
        val next3250 = sorted3250[i3250]

        if (canJoinDenseRuns3250(cur3250, next3250, sourceByIndex3250)) {
            val source3250 = sourceByIndex3250[cur3250.sourcePolyIndex3250]
            val contacts3250 = cur3250.contacts3250 + next3250.contacts3250
            val points3250 =
                if (source3250 != null && cur3250.sourcePolyIndex3250 == next3250.sourcePolyIndex3250) {
                    clipSourcePolyForRun3250(
                        source3250 = source3250,
                        contacts3250 = contacts3250,
                        side3250 = cur3250.side3250
                    )
                } else {
                    cur3250.points3250 + next3250.points3250
                }

            cur3250 = DenseWallRun3250(
                side3250 = cur3250.side3250,
                sourcePolyIndex3250 = cur3250.sourcePolyIndex3250,
                contacts3250 = contacts3250,
                points3250 = points3250,
                joinedCount3250 = cur3250.joinedCount3250 + next3250.joinedCount3250
            )
        } else {
            out3250 += cur3250
            cur3250 = next3250
        }
    }

    out3250 += cur3250
    return out3250
}

private fun canJoinDenseRuns3250(
    a3250: DenseWallRun3250,
    b3250: DenseWallRun3250,
    sourceByIndex3250: Map<Int, RadialHoleSourcePolyProposal3250>
): Boolean {
    if (a3250.side3250 != b3250.side3250) return false

    val aLast3250 = a3250.lastContact3250 ?: return false
    val bFirst3250 = b3250.firstContact3250 ?: return false

    val thetaGap3250 = angularDistanceDeg3250(aLast3250.thetaDeg3250, bFirst3250.thetaDeg3250)
    val endpointDist3250 =
        dist3250(
            PointF(aLast3250.x3250, aLast3250.y3250),
            PointF(bFirst3250.x3250, bFirst3250.y3250)
        )

    val samePoly3250 = a3250.sourcePolyIndex3250 == b3250.sourcePolyIndex3250
    val segGap3250 = abs(bFirst3250.sourceSegIndex3250 - aLast3250.sourceSegIndex3250)

    val tangentDot3250 =
        if (samePoly3250) {
            val source3250 = sourceByIndex3250[a3250.sourcePolyIndex3250]
            if (source3250 != null) {
                abs(
                    tangentDotAtSeg3250(
                        source3250 = source3250,
                        segA3250 = aLast3250.sourceSegIndex3250,
                        segB3250 = bFirst3250.sourceSegIndex3250
                    )
                )
            } else {
                0f
            }
        } else {
            tangentDotFromRuns3250(a3250, b3250)
        }

    val strong3250 =
        thetaGap3250 <= 5.5f &&
                endpointDist3250 <= 18f &&
                tangentDot3250 >= 0.80f &&
                (!samePoly3250 || segGap3250 <= 70)

    val soft3250 =
        thetaGap3250 <= 7.5f &&
                endpointDist3250 <= 12f &&
                tangentDot3250 >= 0.88f &&
                (!samePoly3250 || segGap3250 <= 90)

    return strong3250 || soft3250
}

private fun clipSourcePolyForRun3250(
    source3250: RadialHoleSourcePolyProposal3250,
    contacts3250: List<RadialHoleContactProposal3250>,
    side3250: Int,
    pad3250: Int = 4
): List<DensePoint3250> {
    val pts3250 = source3250.pointsLocal3250
    if (pts3250.size < 2 || contacts3250.isEmpty()) return emptyList()

    val n3250 = pts3250.size
    val minSeg3250 = contacts3250.minOf { it.sourceSegIndex3250 }
    val maxSeg3250 = contacts3250.maxOf { it.sourceSegIndex3250 }

    val a3250 = (minSeg3250 - pad3250).coerceIn(0, n3250 - 1)
    val b3250 = (maxSeg3250 + pad3250).coerceIn(0, n3250 - 1)

    if (b3250 <= a3250) return emptyList()
    if ((b3250 - a3250) > n3250 * 0.55f) return emptyList()

    val out3250 = ArrayList<DensePoint3250>()
    for (i3250 in a3250..b3250) {
        val p3250 = pts3250[i3250]
        if (!p3250.x.isFinite() || !p3250.y.isFinite()) continue
        out3250 += DensePoint3250(
            p3250 = PointF(p3250.x, p3250.y),
            sourcePolyIndex3250 = source3250.sourcePolyIndex3250,
            sourceSegIndex3250 = i3250,
            side3250 = side3250
        )
    }

    return out3250
}

/**
 * Verifica que el extremo elegido no sea una intersección aislada.
 *
 * La prueba se hace exclusivamente sobre el mismo run/polilínea que produjo
 * el extremo. Los puntos deben permanecer en un corredor X angosto, cubrir la
 * Y de medición y alcanzar una altura mínima proporcional al HBOX esperado.
 * No se unen puntos de otras polilíneas ni fragmentos separados.
 */
private fun denseWallColumnSupport3250(
    runs3250: List<DenseWallRun3250>,
    anchor3250: DensePoint3250?,
    targetX3250: Float,
    targetY3250: Float,
    expectedWidthPx3250: Float,
    input3250: RadialHoleWidthInputProposal3250
): DenseWallColumnSupport3250 {
    val requiredSpan3250 =
        if (expectedWidthPx3250.isFinite() && expectedWidthPx3250 > 20f) {
            max(10f, expectedWidthPx3250 * input3250.minWallYSpanHboxFrac3250)
        } else {
            12f
        }

    fun empty3250(): DenseWallColumnSupport3250 =
        DenseWallColumnSupport3250(
            valid3250 = false,
            points3250 = emptyList(),
            ySpanPx3250 = 0f,
            distinctYRows3250 = 0,
            coverage3250 = 0f,
            requiredYSpanPx3250 = requiredSpan3250
        )

    val anchorSafe3250 = anchor3250 ?: return empty3250()
    if (!targetX3250.isFinite() || !targetY3250.isFinite()) return empty3250()

    val xTol3250 =
        if (expectedWidthPx3250.isFinite() && expectedWidthPx3250 > 20f) {
            (expectedWidthPx3250 * input3250.wallSameXTolHboxFrac3250)
                .coerceIn(2f, 4f)
        } else {
            3f
        }

    val relevantRuns3250 =
        runs3250.filter { run3250 ->
            if (run3250.sourcePolyIndex3250 != anchorSafe3250.sourcePolyIndex3250) {
                false
            } else {
                val minSeg3250 = run3250.points3250.minOfOrNull { it.sourceSegIndex3250 }
                val maxSeg3250 = run3250.points3250.maxOfOrNull { it.sourceSegIndex3250 }
                minSeg3250 != null && maxSeg3250 != null &&
                        anchorSafe3250.sourceSegIndex3250 in (minSeg3250 - 1)..(maxSeg3250 + 1)
            }
        }

    var best3250 = empty3250()

    for (run3250 in relevantRuns3250) {
        val ordered3250 = run3250.points3250.sortedBy { it.sourceSegIndex3250 }
        var cur3250 = ArrayList<DensePoint3250>()

        fun commit3250() {
            if (cur3250.isEmpty()) return

            val yMin3250 = cur3250.minOf { it.p3250.y }
            val yMax3250 = cur3250.maxOf { it.p3250.y }
            val ySpan3250 = (yMax3250 - yMin3250).coerceAtLeast(0f)
            val distinctRows3250 =
                cur3250.map { it.p3250.y.roundToInt() }.distinct().size
            val coverage3250 =
                (distinctRows3250.toFloat() / (ySpan3250 + 1f)).coerceIn(0f, 1f)
            val crossesMeasureY3250 =
                targetY3250 >= yMin3250 - 1f && targetY3250 <= yMax3250 + 1f

            val valid3250 =
                crossesMeasureY3250 &&
                        ySpan3250 >= requiredSpan3250 &&
                        distinctRows3250 >= input3250.minWallDistinctYRows3250 &&
                        coverage3250 >= input3250.minWallYCoverage3250

            val candidate3250 =
                DenseWallColumnSupport3250(
                    valid3250 = valid3250,
                    points3250 = cur3250.toList(),
                    ySpanPx3250 = ySpan3250,
                    distinctYRows3250 = distinctRows3250,
                    coverage3250 = coverage3250,
                    requiredYSpanPx3250 = requiredSpan3250
                )

            val candidateScore3250 =
                (if (candidate3250.valid3250) 1_000_000f else 0f) +
                        candidate3250.ySpanPx3250 * 100f +
                        candidate3250.distinctYRows3250 * 10f +
                        candidate3250.coverage3250
            val bestScore3250 =
                (if (best3250.valid3250) 1_000_000f else 0f) +
                        best3250.ySpanPx3250 * 100f +
                        best3250.distinctYRows3250 * 10f +
                        best3250.coverage3250

            if (candidateScore3250 > bestScore3250) best3250 = candidate3250
        }

        for (p3250 in ordered3250) {
            val insideX3250 = abs(p3250.p3250.x - targetX3250) <= xTol3250
            if (!insideX3250) {
                commit3250()
                cur3250 = ArrayList()
                continue
            }

            val prev3250 = cur3250.lastOrNull()
            val continues3250 =
                prev3250 == null ||
                        (
                                p3250.sourceSegIndex3250 - prev3250.sourceSegIndex3250 <= 3 &&
                                        dist3250(prev3250.p3250, p3250.p3250) <= 5f
                                )

            if (!continues3250) {
                commit3250()
                cur3250 = ArrayList()
            }
            cur3250 += p3250
        }

        commit3250()
    }

    return best3250
}

private fun buildCandidateFromDenseUniverse3250(
    input3250: RadialHoleWidthInputProposal3250,
    universe3250: DenseUniverse3250,
    expectedWidthPx3250: Float,
    expectedY3250: Float
): RadialHoleWidthCandidate3250? {
    val leftPts3250 = universe3250.leftPts3250
    val rightPts3250 = universe3250.rightPts3250

    if (leftPts3250.size < 4 || rightPts3250.size < 4) return null

    val leftYMin3250 = leftPts3250.minOf { it.p3250.y }
    val leftYMax3250 = leftPts3250.maxOf { it.p3250.y }
    val rightYMin3250 = rightPts3250.minOf { it.p3250.y }
    val rightYMax3250 = rightPts3250.maxOf { it.p3250.y }

    // Dominio bilateral real: si una pared comienza más abajo, el barrido
    // comienza allí. No existe padding vertical ni tolerancia entre extremos.
    val rawSearchYMin3250 = max(leftYMin3250, rightYMin3250)
    val rawSearchYMax3250 = min(leftYMax3250, rightYMax3250)

    if (!rawSearchYMin3250.isFinite() || !rawSearchYMax3250.isFinite()) return null
    if (rawSearchYMax3250 < rawSearchYMin3250) return null

    // La Y del FIL es sólo auditoría (expectedY/yErr/yPriorWarning).
    // No planta ni recorta la fila donde se mide el ancho.
    val measureYMin3250 = rawSearchYMin3250
    val measureYMax3250 = rawSearchYMax3250

    if (
        !measureYMin3250.isFinite() ||
        !measureYMax3250.isFinite() ||
        measureYMax3250 < measureYMin3250
    ) {
        return null
    }

    val rows3250 = ArrayList<DenseMeasureRow3250>()
    val yStart3250 = ceil(measureYMin3250.toDouble()).toInt()
    val yEnd3250 = floor(measureYMax3250.toDouble()).toInt()
    if (yEnd3250 < yStart3250) return null

    var leftRowsWithIntersection3250 = 0
    var rightRowsWithIntersection3250 = 0

    for (yInt3250 in yStart3250..yEnd3250) {
        val y3250 = yInt3250.toFloat()

        val leftAtY3250 =
            denseIntersectionsAtSameY3250(
                runs3250 = universe3250.leftRuns3250,
                y3250 = y3250
            )

        val rightAtY3250 =
            denseIntersectionsAtSameY3250(
                runs3250 = universe3250.rightRuns3250,
                y3250 = y3250
            )

        if (leftAtY3250.isNotEmpty()) leftRowsWithIntersection3250++
        if (rightAtY3250.isNotEmpty()) rightRowsWithIntersection3250++
        if (leftAtY3250.isEmpty() || rightAtY3250.isEmpty()) continue

        // Pared interna: la intersección izquierda más a la derecha y la
        // intersección derecha más a la izquierda, ambas en este mismo Y.
        val leftPoint3250 = leftAtY3250.maxByOrNull { it.p3250.x } ?: continue
        val rightPoint3250 = rightAtY3250.minByOrNull { it.p3250.x } ?: continue

        val leftX3250 = leftPoint3250.p3250.x
        val rightX3250 = rightPoint3250.p3250.x
        val width3250 = rightX3250 - leftX3250

        if (!width3250.isFinite() || width3250 <= 40f) continue

        val leftColumn3250 =
            denseWallColumnSupport3250(
                runs3250 = universe3250.leftRuns3250,
                anchor3250 = leftPoint3250,
                targetX3250 = leftX3250,
                targetY3250 = y3250,
                expectedWidthPx3250 = expectedWidthPx3250,
                input3250 = input3250
            )

        val rightColumn3250 =
            denseWallColumnSupport3250(
                runs3250 = universe3250.rightRuns3250,
                anchor3250 = rightPoint3250,
                targetX3250 = rightX3250,
                targetY3250 = y3250,
                expectedWidthPx3250 = expectedWidthPx3250,
                input3250 = input3250
            )

        // Una rayita aislada que sólo cruza esta fila ya no constituye pared.
        if (!leftColumn3250.valid3250 || !rightColumn3250.valid3250) continue

        rows3250 += DenseMeasureRow3250(
            y3250 = y3250,
            leftX3250 = leftX3250,
            rightX3250 = rightX3250,
            width3250 = width3250,
            leftSupport3250 = leftAtY3250.size,
            rightSupport3250 = rightAtY3250.size,
            leftPoint3250 = leftPoint3250,
            rightPoint3250 = rightPoint3250,
            leftColumn3250 = leftColumn3250,
            rightColumn3250 = rightColumn3250
        )
    }

    if (rows3250.isEmpty()) return null

    val bestRow3250 =
        rows3250.maxWithOrNull(
            compareBy<DenseMeasureRow3250> { it.width3250 }
                .thenBy {
                    min(
                        it.leftSupport3250,
                        it.rightSupport3250
                    )
                }
        ) ?: return null

    val leftX3250 = bestRow3250.leftX3250
    val rightX3250 = bestRow3250.rightX3250
    val widthPx3250 = bestRow3250.width3250
    val yPx3250 = bestRow3250.y3250

    val widthErrPx3250 =
        if (expectedWidthPx3250.isFinite()) abs(widthPx3250 - expectedWidthPx3250) else Float.NaN

    val widthErrFrac3250 =
        if (expectedWidthPx3250.isFinite() && expectedWidthPx3250 > 1f) {
            widthErrPx3250 / expectedWidthPx3250
        } else {
            Float.NaN
        }

    val yErrPx3250 =
        if (expectedY3250.isFinite() && yPx3250.isFinite()) abs(yPx3250 - expectedY3250) else Float.NaN

    // Compatibilidad de API: ahora vale cero por construcción, no es una
    // tolerancia. Los dos extremos provienen de la misma fila horizontal.
    val pairYDiffPx3250 = 0f

    val scanRowCount3250 = (yEnd3250 - yStart3250 + 1).coerceAtLeast(1)
    val leftSupport3250 =
        (leftRowsWithIntersection3250.toFloat() / scanRowCount3250.toFloat()).coerceIn(0f, 1f)
    val rightSupport3250 =
        (rightRowsWithIntersection3250.toFloat() / scanRowCount3250.toFloat()).coerceIn(0f, 1f)
    val pairedRowSupport3250 =
        (rows3250.size.toFloat() / scanRowCount3250.toFloat()).coerceIn(0f, 1f)
    val bilateralSupport3250 =
        min(min(leftSupport3250, rightSupport3250), pairedRowSupport3250)

    val widthScore3250 =
        widthScore3250(
            widthErrPx3250 = widthErrPx3250,
            expectedWidthPx3250 = expectedWidthPx3250,
            widthTolFrac3250 = input3250.widthTolFrac3250
        )



    val continuityScore3250 =
        (min(leftPts3250.size, rightPts3250.size).toFloat() / 28f).coerceIn(0f, 1f)

    val confidence3250 =
        (
                bilateralSupport3250 * 0.30f +
                        widthScore3250 * 0.25f +
                        continuityScore3250 * 0.25f +
                        0.10f
                ).coerceIn(0f, 1f)

    val nasalIsRight3250 =
        input3250.pupilX3250 < input3250.midlineX3250

    val nasalX3250 = if (nasalIsRight3250) rightX3250 else leftX3250
    val temporalX3250 = if (nasalIsRight3250) leftX3250 else rightX3250

    val pxmmFromWidth3250 =
        if (input3250.hboxInnerMm3250.isFinite() && input3250.hboxInnerMm3250 > 1f) {
            widthPx3250 / input3250.hboxInnerMm3250
        } else {
            Float.NaN
        }

    val wallPairValid3250 =
        leftPts3250.size >= 4 &&
                rightPts3250.size >= 4 &&
                bestRow3250.leftColumn3250.valid3250 &&
                bestRow3250.rightColumn3250.valid3250 &&
                leftX3250 < rightX3250 &&
                widthPx3250 >= 40f

    val widthCompatible3250 =
        when {
            !widthErrFrac3250.isFinite() -> true
            else -> widthErrFrac3250 <= input3250.widthSearchTolFrac3250
        }

    val scaleTight3250 =
        widthErrFrac3250.isFinite() &&
                widthErrFrac3250 <= input3250.widthTolFrac3250

    val yPriorWarning3250 =
        yErrPx3250.isFinite() &&
                yErrPx3250 > input3250.expectedYTolPx3250


    val valid3250 =
        wallPairValid3250 &&
                widthCompatible3250 &&
                bilateralSupport3250 >= input3250.minSupport3250 &&
                pxmmFromWidth3250.isFinite() &&
                pxmmFromWidth3250 > 0.1f &&
                confidence3250 >= input3250.minConfidence3250

    val leftRep3250 = nearestContactForDensePoint3250(input3250.firstContacts3250, bestRow3250.leftPoint3250)
    val rightRep3250 = nearestContactForDensePoint3250(input3250.firstContacts3250, bestRow3250.rightPoint3250)

    return RadialHoleWidthCandidate3250(
        valid3250 = valid3250,
        eye3250 = input3250.eye3250,
        yPx3250 = yPx3250,
        leftInnerWallX3250 = leftX3250,
        rightInnerWallX3250 = rightX3250,
        nasalInnerWallX3250 = nasalX3250,
        temporalInnerWallX3250 = temporalX3250,
        widthPx3250 = widthPx3250,
        centerX3250 = (leftX3250 + rightX3250) * 0.5f,
        pxPerMmFromWidth3250 = pxmmFromWidth3250,
        expectedWidthPx3250 = expectedWidthPx3250,
        widthErrPx3250 = widthErrPx3250,
        widthErrFrac3250 = widthErrFrac3250,
        expectedY3250 = expectedY3250,
        yErrPx3250 = yErrPx3250,
        pairYDiffPx3250 = pairYDiffPx3250,
        leftSupport3250 = leftSupport3250,
        rightSupport3250 = rightSupport3250,
        bilateralSupport3250 = bilateralSupport3250,
        confidence3250 = confidence3250,
        leftThetaDeg3250 = normalizeDeg1803250(leftRep3250?.thetaDeg3250 ?: Float.NaN),
        rightThetaDeg3250 = normalizeDeg1803250(rightRep3250?.thetaDeg3250 ?: Float.NaN),
        leftSourcePolyIndex3250 = bestRow3250.leftPoint3250?.sourcePolyIndex3250 ?: -1,
        rightSourcePolyIndex3250 = bestRow3250.rightPoint3250?.sourcePolyIndex3250 ?: -1,
        leftSourceSegIndex3250 = bestRow3250.leftPoint3250?.sourceSegIndex3250 ?: -1,
        rightSourceSegIndex3250 = bestRow3250.rightPoint3250?.sourceSegIndex3250 ?: -1,
        thetaBandMode3250 = "IMAGE_HORIZONTAL_EXACT_SAME_Y_WALL_SAME_X",
        source3250 = "RADIAL_DENSE_SAME_Y_SAME_X_MIN_HBOX_SPAN",
        selectedForMetrics3250 = valid3250,
        reason3250 = reasonForCandidate3250(
            valid3250 = valid3250,
            wallPairValid3250 = wallPairValid3250,
            widthCompatible3250 = widthCompatible3250,
            scaleTight3250 = scaleTight3250,
            yPriorWarning3250 = yPriorWarning3250,
            confidence3250 = confidence3250,
            bilateralSupport3250 = bilateralSupport3250,
            widthErrFrac3250 = widthErrFrac3250,
            yErrPx3250 = yErrPx3250,
            input3250 = input3250
        ),
        wallPairValid3250 = wallPairValid3250,
        widthCompatible3250 = widthCompatible3250,
        scaleTight3250 = scaleTight3250,
        yPriorWarning3250 = yPriorWarning3250,
        seedX3250 = universe3250.seedX3250,
        searchYMin3250 = rawSearchYMin3250,
        searchYMax3250 = rawSearchYMax3250,
        measureYMin3250 = measureYMin3250,
        measureYMax3250 = measureYMax3250,
        leftRunTop3250 = leftYMin3250,
        leftRunBottom3250 = leftYMax3250,
        rightRunTop3250 = rightYMin3250,
        rightRunBottom3250 = rightYMax3250,
        leftHitCount3250 = universe3250.leftRuns3250.sumOf { it.contacts3250.size },
        rightHitCount3250 = universe3250.rightRuns3250.sumOf { it.contacts3250.size },
        denseLeftPtsCount3250 = leftPts3250.size,
        denseRightPtsCount3250 = rightPts3250.size,
        denseLeftRuns3250 = universe3250.leftRuns3250.size,
        denseRightRuns3250 = universe3250.rightRuns3250.size,
        denseJoinedRuns3250 = universe3250.joinedRuns3250,
        rowSupportLeft3250 = leftRowsWithIntersection3250,
        rowSupportRight3250 = rightRowsWithIntersection3250,
        minRequiredWallYSpanPx3250 = bestRow3250.leftColumn3250.requiredYSpanPx3250,
        leftColumnYSpanPx3250 = bestRow3250.leftColumn3250.ySpanPx3250,
        rightColumnYSpanPx3250 = bestRow3250.rightColumn3250.ySpanPx3250,
        leftColumnDistinctYRows3250 = bestRow3250.leftColumn3250.distinctYRows3250,
        rightColumnDistinctYRows3250 = bestRow3250.rightColumn3250.distinctYRows3250,
        leftColumnCoverage3250 = bestRow3250.leftColumn3250.coverage3250,
        rightColumnCoverage3250 = bestRow3250.rightColumn3250.coverage3250,
        denseLeftPtsForDebug3250 = leftPts3250.map { it.p3250 },
        denseRightPtsForDebug3250 = rightPts3250.map { it.p3250 },
        leftColumnPtsForDebug3250 = bestRow3250.leftColumn3250.points3250.map { it.p3250 },
        rightColumnPtsForDebug3250 = bestRow3250.rightColumn3250.points3250.map { it.p3250 }
    )
}

private fun nearestContactForDensePoint3250(
    contacts3250: List<RadialHoleContactProposal3250>,
    densePoint3250: DensePoint3250?
): RadialHoleContactProposal3250? {
    val dp3250 = densePoint3250 ?: return null
    return contacts3250
        .filter { it.sourcePolyIndex3250 == dp3250.sourcePolyIndex3250 }
        .minByOrNull { abs(it.sourceSegIndex3250 - dp3250.sourceSegIndex3250) }
}

private fun tangentDotFromRuns3250(
    a3250: DenseWallRun3250,
    b3250: DenseWallRun3250
): Float {
    val aPts3250 = a3250.points3250
    val bPts3250 = b3250.points3250
    if (aPts3250.size < 2 || bPts3250.size < 2) return 0f

    val av3250 =
        vector3250(
            aPts3250.first().p3250,
            aPts3250.last().p3250
        )

    val bv3250 =
        vector3250(
            bPts3250.first().p3250,
            bPts3250.last().p3250
        )

    return dotNorm3250(av3250.first, av3250.second, bv3250.first, bv3250.second)
}

private fun tangentDotAtSeg3250(
    source3250: RadialHoleSourcePolyProposal3250,
    segA3250: Int,
    segB3250: Int
): Float {
    val a3250 = tangentAtSeg3250(source3250.pointsLocal3250, segA3250)
    val b3250 = tangentAtSeg3250(source3250.pointsLocal3250, segB3250)
    return dotNorm3250(a3250.first, a3250.second, b3250.first, b3250.second)
}

private fun tangentAtSeg3250(
    pts3250: List<PointF>,
    seg3250: Int
): Pair<Float, Float> {
    if (pts3250.size < 2) return 0f to 0f

    val i3250 = seg3250.coerceIn(0, pts3250.size - 1)
    val a3250 = (i3250 - 2).coerceIn(0, pts3250.size - 1)
    val b3250 = (i3250 + 2).coerceIn(0, pts3250.size - 1)

    return vector3250(pts3250[a3250], pts3250[b3250])
}

private fun vector3250(
    a3250: PointF,
    b3250: PointF
): Pair<Float, Float> =
    (b3250.x - a3250.x) to (b3250.y - a3250.y)

private fun dotNorm3250(
    ax3250: Float,
    ay3250: Float,
    bx3250: Float,
    by3250: Float
): Float {
    val la3250 = kotlin.math.sqrt((ax3250 * ax3250 + ay3250 * ay3250).toDouble()).toFloat()
    val lb3250 = kotlin.math.sqrt((bx3250 * bx3250 + by3250 * by3250).toDouble()).toFloat()
    if (!la3250.isFinite() || !lb3250.isFinite() || la3250 <= 1e-3f || lb3250 <= 1e-3f) return 0f
    return ((ax3250 * bx3250 + ay3250 * by3250) / (la3250 * lb3250)).coerceIn(-1f, 1f)
}

private fun angularDistanceDeg3250(
    a3250: Float,
    b3250: Float
): Float {
    if (!a3250.isFinite() || !b3250.isFinite()) return Float.POSITIVE_INFINITY
    val d3250 = abs(normalizeDeg1803250(a3250 - b3250))
    return min(d3250, 360f - d3250)
}

private fun dist3250(
    a3250: PointF,
    b3250: PointF
): Float {
    val dx3250 = a3250.x - b3250.x
    val dy3250 = a3250.y - b3250.y
    return kotlin.math.sqrt((dx3250 * dx3250 + dy3250 * dy3250).toDouble()).toFloat()
}

private fun buildRadialHoleWidthCandidatesMedianFallback3250(
    input3250: RadialHoleWidthInputProposal3250
): List<RadialHoleWidthCandidate3250> {
    if (!basicInputOk3250(input3250)) return emptyList()

    val firstAccepted3250 =
        input3250.firstContacts3250
            .filter { c3250 ->
                c3250.accepted3250 &&
                        c3250.x3250.isFinite() &&
                        c3250.y3250.isFinite() &&
                        c3250.rPx3250.isFinite() &&
                        c3250.thetaDeg3250.isFinite() &&
                        c3250.sourcePolyIndex3250 >= 0 &&
                        c3250.sourceSegIndex3250 >= 0 &&
                        c3250.orientation3250 != "UNKNOWN"
            }

    if (firstAccepted3250.size < 6) return emptyList()

    val expectedWidthPx3250 =
        expectedWidthPx3250(input3250)

    val expectedY3250 =
        expectedHboxY3250(input3250)

    val seedCandidates3250 =
        buildHoleSeedCandidatesX3250(
            input3250 = input3250,
            expectedWidthPx3250 = expectedWidthPx3250
        )

    val out3250 =
        ArrayList<RadialHoleWidthCandidate3250>()

    for (seedX3250 in seedCandidates3250) {
        val candidate3250 =
            buildRadialHoleWidthCandidateFromSeed3250(
                input3250 = input3250,
                firstAccepted3250 = firstAccepted3250,
                expectedWidthPx3250 = expectedWidthPx3250,
                expectedY3250 = expectedY3250,
                seedX3250 = seedX3250
            )

        if (candidate3250 != null) {
            out3250 += candidate3250
        }
    }

    return out3250
}

private data class RadialWallRun3250(
    val yStart3250: Int,
    val yEnd3250: Int,
    val contacts3250: List<RadialHoleContactProposal3250>
) {
    val count3250: Int
        get() = contacts3250.size

    val centerY3250: Float
        get() = (yStart3250 + yEnd3250) * 0.5f

    val exactYMin3250: Float
        get() = contacts3250.map { it.y3250 }.filter { it.isFinite() }.minOrNull() ?: Float.NaN

    val exactYMax3250: Float
        get() = contacts3250.map { it.y3250 }.filter { it.isFinite() }.maxOrNull() ?: Float.NaN
}

private data class RadialWallRunPair3250(
    val leftRun3250: RadialWallRun3250,
    val rightRun3250: RadialWallRun3250,
    val searchYMin3250: Float,
    val searchYMax3250: Float,
    val score3250: Float
)

/**
 * Fallback sin polilínea densa: interpola sólo entre contactos consecutivos de
 * la misma polilínea fuente. Sigue respetando Y exacta; nunca mezcla medianas
 * izquierda/derecha de alturas distintas.
 */
private fun contactIntersectionsAtSameY3250(
    contacts3250: List<RadialHoleContactProposal3250>,
    y3250: Float,
    side3250: Int
): List<DensePoint3250> {
    if (!y3250.isFinite()) return emptyList()

    val raw3250 = ArrayList<DensePoint3250>()
    val eps3250 = 1e-3f

    val groups3250 =
        contacts3250
            .filter { c3250 ->
                c3250.x3250.isFinite() &&
                        c3250.y3250.isFinite() &&
                        c3250.sourcePolyIndex3250 >= 0 &&
                        c3250.sourceSegIndex3250 >= 0
            }
            .groupBy { it.sourcePolyIndex3250 }

    for ((sourcePolyIndex3250, group3250) in groups3250) {
        val sorted3250 = group3250.sortedBy { it.sourceSegIndex3250 }
        if (sorted3250.size < 2) continue

        for (i3250 in 0 until sorted3250.lastIndex) {
            val a3250 = sorted3250[i3250]
            val b3250 = sorted3250[i3250 + 1]
            val segGap3250 = abs(b3250.sourceSegIndex3250 - a3250.sourceSegIndex3250)
            if (segGap3250 !in 1..45) continue

            val dy3250 = b3250.y3250 - a3250.y3250
            val sourceSegIndex3250 = min(a3250.sourceSegIndex3250, b3250.sourceSegIndex3250)

            if (abs(dy3250) <= eps3250) {
                if (abs(y3250 - a3250.y3250) <= eps3250) {
                    raw3250 += DensePoint3250(
                        p3250 = PointF(a3250.x3250, y3250),
                        sourcePolyIndex3250 = sourcePolyIndex3250,
                        sourceSegIndex3250 = sourceSegIndex3250,
                        side3250 = side3250
                    )
                    raw3250 += DensePoint3250(
                        p3250 = PointF(b3250.x3250, y3250),
                        sourcePolyIndex3250 = sourcePolyIndex3250,
                        sourceSegIndex3250 = sourceSegIndex3250,
                        side3250 = side3250
                    )
                }
                continue
            }

            val yMin3250 = min(a3250.y3250, b3250.y3250)
            val yMax3250 = max(a3250.y3250, b3250.y3250)
            if (y3250 < yMin3250 - eps3250 || y3250 > yMax3250 + eps3250) continue

            val t3250 = ((y3250 - a3250.y3250) / dy3250).coerceIn(0f, 1f)
            val x3250 = a3250.x3250 + (b3250.x3250 - a3250.x3250) * t3250
            if (!x3250.isFinite()) continue

            raw3250 += DensePoint3250(
                p3250 = PointF(x3250, y3250),
                sourcePolyIndex3250 = sourcePolyIndex3250,
                sourceSegIndex3250 = sourceSegIndex3250,
                side3250 = side3250
            )
        }
    }

    val unique3250 = ArrayList<DensePoint3250>()
    for (p3250 in raw3250.sortedBy { it.p3250.x }) {
        if (unique3250.none { q3250 -> abs(q3250.p3250.x - p3250.p3250.x) <= 0.20f }) {
            unique3250 += p3250
        }
    }
    return unique3250
}

private fun buildRadialHoleWidthCandidateFromSeed3250(
    input3250: RadialHoleWidthInputProposal3250,
    firstAccepted3250: List<RadialHoleContactProposal3250>,
    expectedWidthPx3250: Float,
    expectedY3250: Float,
    seedX3250: Float
): RadialHoleWidthCandidate3250? {
    if (!seedX3250.isFinite()) return null

    val minDist3250 =
        radialHoleMinDistPx3250(expectedWidthPx3250)

    val maxDist3250 =
        radialHoleMaxDistPx3250(
            expectedWidthPx3250 = expectedWidthPx3250,
            firstAccepted3250 = firstAccepted3250,
            seedX3250 = seedX3250
        )

    if (!minDist3250.isFinite() || !maxDist3250.isFinite()) return null
    if (maxDist3250 <= minDist3250 + 5f) return null

    val leftRaw3250 =
        firstAccepted3250.filter { c3250 ->
            val dist3250 = seedX3250 - c3250.x3250

            dist3250 >= minDist3250 &&
                    dist3250 <= maxDist3250 &&
                    isHorizontalRayBand3250(
                        thetaDeg3250 = c3250.thetaDeg3250,
                        right3250 = false,
                        halfBandDeg3250 = input3250.thetaHalfBandDeg3250
                    )
        }

    val rightRaw3250 =
        firstAccepted3250.filter { c3250 ->
            val dist3250 = c3250.x3250 - seedX3250

            dist3250 >= minDist3250 &&
                    dist3250 <= maxDist3250 &&
                    isHorizontalRayBand3250(
                        thetaDeg3250 = c3250.thetaDeg3250,
                        right3250 = true,
                        halfBandDeg3250 = input3250.thetaHalfBandDeg3250
                    )
        }

    if (leftRaw3250.isEmpty() || rightRaw3250.isEmpty()) return null

    val yGapMax3250 =
        max(3, (input3250.pairMaxYDiffPx3250 * 0.33f).roundToInt())

    val leftRuns3250 =
        buildWallRunsByY3250(
            contacts3250 = leftRaw3250,
            yGapMax3250 = yGapMax3250
        )

    val rightRuns3250 =
        buildWallRunsByY3250(
            contacts3250 = rightRaw3250,
            yGapMax3250 = yGapMax3250
        )

    val runPair3250 =
        selectBestWallRunPair3250(
            leftRuns3250 = leftRuns3250,
            rightRuns3250 = rightRuns3250
        ) ?: return null

    // Sólo se conserva como referencia para evaluar continuidad.
// Ya no limita verticalmente la medición.
    val bandHalf3250 =
        max(14f, input3250.pairMaxYDiffPx3250)

    // En el fallback también se usa exclusivamente la superposición bilateral
    // real. expectedY no planta ni recorta el barrido.
    val measureYMin3250 = runPair3250.searchYMin3250
    val measureYMax3250 = runPair3250.searchYMax3250

    val yStart3250 = ceil(measureYMin3250.toDouble()).toInt()
    val yEnd3250 = floor(measureYMax3250.toDouble()).toInt()
    if (yEnd3250 < yStart3250) return null

    val rows3250 = ArrayList<DenseMeasureRow3250>()
    var leftRowsWithIntersection3250 = 0
    var rightRowsWithIntersection3250 = 0

    for (yInt3250 in yStart3250..yEnd3250) {
        val y3250 = yInt3250.toFloat()

        val leftAtY3250 =
            contactIntersectionsAtSameY3250(
                contacts3250 = runPair3250.leftRun3250.contacts3250,
                y3250 = y3250,
                side3250 = -1
            )

        val rightAtY3250 =
            contactIntersectionsAtSameY3250(
                contacts3250 = runPair3250.rightRun3250.contacts3250,
                y3250 = y3250,
                side3250 = +1
            )

        if (leftAtY3250.isNotEmpty()) leftRowsWithIntersection3250++
        if (rightAtY3250.isNotEmpty()) rightRowsWithIntersection3250++
        if (leftAtY3250.isEmpty() || rightAtY3250.isEmpty()) continue

        val leftPoint3250 = leftAtY3250.maxByOrNull { it.p3250.x } ?: continue
        val rightPoint3250 = rightAtY3250.minByOrNull { it.p3250.x } ?: continue
        val width3250 = rightPoint3250.p3250.x - leftPoint3250.p3250.x

        if (!width3250.isFinite() || width3250 <= 40f) continue

        rows3250 += DenseMeasureRow3250(
            y3250 = y3250,
            leftX3250 = leftPoint3250.p3250.x,
            rightX3250 = rightPoint3250.p3250.x,
            width3250 = width3250,
            leftSupport3250 = leftAtY3250.size,
            rightSupport3250 = rightAtY3250.size,
            leftPoint3250 = leftPoint3250,
            rightPoint3250 = rightPoint3250
        )
    }

    if (rows3250.isEmpty()) return null

    val bestRow3250 =
        rows3250.maxWithOrNull(
            compareBy<DenseMeasureRow3250> { it.width3250 }
                .thenBy { min(it.leftSupport3250, it.rightSupport3250) }
        ) ?: return null

    val leftMeasureHits3250 =
        runPair3250.leftRun3250.contacts3250
            .filter { c3250 ->
                c3250.y3250 in measureYMin3250..measureYMax3250
            }

    val rightMeasureHits3250 =
        runPair3250.rightRun3250.contacts3250
            .filter { c3250 ->
                c3250.y3250 in measureYMin3250..measureYMax3250
            }

    if (
        leftMeasureHits3250.isEmpty() ||
        rightMeasureHits3250.isEmpty()
    ) {
        return null
    }

    val leftX3250 = bestRow3250.leftX3250
    val rightX3250 = bestRow3250.rightX3250

    if (!leftX3250.isFinite() || !rightX3250.isFinite()) return null
    if (leftX3250 >= rightX3250) return null

    val yPx3250 = bestRow3250.y3250
    val widthPx3250 = bestRow3250.width3250

    if (!widthPx3250.isFinite() || widthPx3250 <= 20f) return null

    val widthErrPx3250 =
        if (expectedWidthPx3250.isFinite()) {
            abs(widthPx3250 - expectedWidthPx3250)
        } else {
            Float.NaN
        }

    val widthErrFrac3250 =
        if (expectedWidthPx3250.isFinite() && expectedWidthPx3250 > 1f) {
            widthErrPx3250 / expectedWidthPx3250
        } else {
            Float.NaN
        }

    val yErrPx3250 =
        if (expectedY3250.isFinite() && yPx3250.isFinite()) {
            abs(yPx3250 - expectedY3250)
        } else {
            Float.NaN
        }

    val pairYDiffPx3250 = 0f

    val scanRowCount3250 = (yEnd3250 - yStart3250 + 1).coerceAtLeast(1)
    val leftSupport3250 =
        (leftRowsWithIntersection3250.toFloat() / scanRowCount3250.toFloat()).coerceIn(0f, 1f)
    val rightSupport3250 =
        (rightRowsWithIntersection3250.toFloat() / scanRowCount3250.toFloat()).coerceIn(0f, 1f)
    val pairedRowSupport3250 =
        (rows3250.size.toFloat() / scanRowCount3250.toFloat()).coerceIn(0f, 1f)
    val bilateralSupport3250 =
        min(min(leftSupport3250, rightSupport3250), pairedRowSupport3250)

    val widthScore3250 =
        widthScore3250(
            widthErrPx3250 = widthErrPx3250,
            expectedWidthPx3250 = expectedWidthPx3250,
            widthTolFrac3250 = input3250.widthTolFrac3250
        )


    val continuityScore3250 =
        continuityScore3250(
            leftRun3250 = runPair3250.leftRun3250,
            rightRun3250 = runPair3250.rightRun3250,
            bandHalf3250 = bandHalf3250
        )

    val leftRep3250 =
        representativeContact3250(
            hits3250 = leftMeasureHits3250,
            targetX3250 = leftX3250,
            targetY3250 = yPx3250
        )

    val rightRep3250 =
        representativeContact3250(
            hits3250 = rightMeasureHits3250,
            targetX3250 = rightX3250,
            targetY3250 = yPx3250
        )

    val orientationScore3250 =
        averageOrientationScore3250(leftMeasureHits3250) *
                averageOrientationScore3250(rightMeasureHits3250)

    val thetaScore3250 =
        thetaPairScore3250(
            leftThetaDeg3250 = leftRep3250?.thetaDeg3250 ?: Float.NaN,
            rightThetaDeg3250 = rightRep3250?.thetaDeg3250 ?: Float.NaN,
            halfBandDeg3250 = input3250.thetaHalfBandDeg3250
        )

    val confidence3250 =
        (
                bilateralSupport3250 * 0.35f +
                        widthScore3250 * 0.25f +
                        continuityScore3250 * 0.20f +
                        orientationScore3250 * 0.05f +
                        thetaScore3250 * 0.05f
                ).coerceIn(0f, 1f)

    val nasalIsRight3250 =
        input3250.pupilX3250 < input3250.midlineX3250

    val nasalX3250 =
        if (nasalIsRight3250) rightX3250 else leftX3250

    val temporalX3250 =
        if (nasalIsRight3250) leftX3250 else rightX3250

    val pxmmFromWidth3250 =
        if (input3250.hboxInnerMm3250.isFinite() && input3250.hboxInnerMm3250 > 1f) {
            widthPx3250 / input3250.hboxInnerMm3250
        } else {
            Float.NaN
        }

    val wallPairValid3250 =
        rows3250.size >= 2 &&
                leftX3250 < rightX3250 &&
                widthPx3250 >= 40f

    val widthCompatible3250 =
        when {
            !widthErrFrac3250.isFinite() -> true
            else -> widthErrFrac3250 <= input3250.widthSearchTolFrac3250
        }

    val scaleTight3250 =
        widthErrFrac3250.isFinite() &&
                widthErrFrac3250 <= input3250.widthTolFrac3250

    val yPriorWarning3250 =
        yErrPx3250.isFinite() &&
                yErrPx3250 > input3250.expectedYTolPx3250

    val valid3250 =
        wallPairValid3250 &&
                widthCompatible3250 &&
                bilateralSupport3250 >= input3250.minSupport3250 &&
                pxmmFromWidth3250.isFinite() &&
                pxmmFromWidth3250 > 0.1f &&
                confidence3250 >= input3250.minConfidence3250

    return RadialHoleWidthCandidate3250(
        valid3250 = valid3250,
        eye3250 = input3250.eye3250,
        yPx3250 = yPx3250,
        leftInnerWallX3250 = leftX3250,
        rightInnerWallX3250 = rightX3250,
        nasalInnerWallX3250 = nasalX3250,
        temporalInnerWallX3250 = temporalX3250,
        widthPx3250 = widthPx3250,
        centerX3250 = (leftX3250 + rightX3250) * 0.5f,
        pxPerMmFromWidth3250 = pxmmFromWidth3250,
        expectedWidthPx3250 = expectedWidthPx3250,
        widthErrPx3250 = widthErrPx3250,
        widthErrFrac3250 = widthErrFrac3250,
        expectedY3250 = expectedY3250,
        yErrPx3250 = yErrPx3250,
        pairYDiffPx3250 = pairYDiffPx3250,
        leftSupport3250 = leftSupport3250,
        rightSupport3250 = rightSupport3250,
        bilateralSupport3250 = bilateralSupport3250,
        confidence3250 = confidence3250,
        leftThetaDeg3250 = normalizeDeg1803250(leftRep3250?.thetaDeg3250 ?: Float.NaN),
        rightThetaDeg3250 = normalizeDeg1803250(rightRep3250?.thetaDeg3250 ?: Float.NaN),
        leftSourcePolyIndex3250 = leftRep3250?.sourcePolyIndex3250 ?: -1,
        rightSourcePolyIndex3250 = rightRep3250?.sourcePolyIndex3250 ?: -1,
        leftSourceSegIndex3250 = leftRep3250?.sourceSegIndex3250 ?: -1,
        rightSourceSegIndex3250 = rightRep3250?.sourceSegIndex3250 ?: -1,
        thetaBandMode3250 = "IMAGE_HORIZONTAL_EXACT_SAME_Y_FALLBACK",
        source3250 = "RADIAL_CONTACT_INTERPOLATION_EXACT_SAME_Y_MAX_WIDTH",
        selectedForMetrics3250 = valid3250,
        reason3250 = reasonForCandidate3250(
            valid3250 = valid3250,
            wallPairValid3250 = wallPairValid3250,
            widthCompatible3250 = widthCompatible3250,
            scaleTight3250 = scaleTight3250,
            yPriorWarning3250 = yPriorWarning3250,
            confidence3250 = confidence3250,
            bilateralSupport3250 = bilateralSupport3250,
            widthErrFrac3250 = widthErrFrac3250,
            yErrPx3250 = yErrPx3250,
            input3250 = input3250
        ),
        wallPairValid3250 = wallPairValid3250,
        widthCompatible3250 = widthCompatible3250,
        scaleTight3250 = scaleTight3250,
        yPriorWarning3250 = yPriorWarning3250,
        seedX3250 = seedX3250,
        searchYMin3250 = runPair3250.searchYMin3250,
        searchYMax3250 = runPair3250.searchYMax3250,
        measureYMin3250 = measureYMin3250,
        measureYMax3250 = measureYMax3250,
        leftRunTop3250 = runPair3250.leftRun3250.exactYMin3250,
        leftRunBottom3250 = runPair3250.leftRun3250.exactYMax3250,
        rightRunTop3250 = runPair3250.rightRun3250.exactYMin3250,
        rightRunBottom3250 = runPair3250.rightRun3250.exactYMax3250,
        leftHitCount3250 = leftMeasureHits3250.size,
        rightHitCount3250 = rightMeasureHits3250.size,
        rowSupportLeft3250 = leftRowsWithIntersection3250,
        rowSupportRight3250 = rightRowsWithIntersection3250
    )
}

private fun buildHoleSeedCandidatesX3250(
    input3250: RadialHoleWidthInputProposal3250,
    expectedWidthPx3250: Float
): List<Float> {
    val out3250 =
        ArrayList<Float>()

    val fromFil3250 =
        holeCenterXFromFilPrior3250(
            input3250 = input3250,
            expectedWidthPx3250 = expectedWidthPx3250
        )

    if (fromFil3250.isFinite()) {
        out3250 += fromFil3250
    }

    if (input3250.pupilX3250.isFinite()) {
        if (out3250.none { abs(it - input3250.pupilX3250) <= 4f }) {
            out3250 += input3250.pupilX3250
        }
    }

    return out3250
}

private fun holeCenterXFromFilPrior3250(
    input3250: RadialHoleWidthInputProposal3250,
    expectedWidthPx3250: Float
): Float {
    if (!input3250.midlineX3250.isFinite()) return Float.NaN

    val sideSign3250 =
        when {
            input3250.pupilX3250.isFinite() ->
                if (input3250.pupilX3250 < input3250.midlineX3250) -1f else +1f

            else ->
                return Float.NaN
        }

    val widthForSeed3250 =
        when {
            expectedWidthPx3250.isFinite() && expectedWidthPx3250 > 20f -> expectedWidthPx3250
            input3250.hboxInnerMm3250.isFinite() &&
                    input3250.hboxInnerMm3250 > 1f &&
                    input3250.pxPerMmGuess3250.isFinite() &&
                    input3250.pxPerMmGuess3250 > 0.1f ->
                input3250.hboxInnerMm3250 * input3250.pxPerMmGuess3250

            else ->
                return Float.NaN
        }

    val gapPx3250 =
        max(18f, 0.10f * widthForSeed3250)

    return input3250.midlineX3250 +
            sideSign3250 * (gapPx3250 + 0.50f * widthForSeed3250)
}

private fun radialHoleMinDistPx3250(
    expectedWidthPx3250: Float
): Float =
    if (expectedWidthPx3250.isFinite() && expectedWidthPx3250 > 20f) {
        max(10f, 0.10f * expectedWidthPx3250)
    } else {
        10f
    }

private fun radialHoleMaxDistPx3250(
    expectedWidthPx3250: Float,
    firstAccepted3250: List<RadialHoleContactProposal3250>,
    seedX3250: Float
): Float {
    val fromExpected3250 =
        if (expectedWidthPx3250.isFinite() && expectedWidthPx3250 > 20f) {
            max(60f, 0.85f * expectedWidthPx3250)
        } else {
            Float.NaN
        }

    if (fromExpected3250.isFinite()) return fromExpected3250

    val observedMax3250 =
        firstAccepted3250
            .mapNotNull { c3250 ->
                if (c3250.x3250.isFinite()) abs(c3250.x3250 - seedX3250) else null
            }
            .maxOrNull()

    return observedMax3250?.coerceAtLeast(60f) ?: 120f
}

private fun buildWallRunsByY3250(
    contacts3250: List<RadialHoleContactProposal3250>,
    yGapMax3250: Int
): List<RadialWallRun3250> {
    val sorted3250 =
        contacts3250
            .filter { it.y3250.isFinite() }
            .sortedBy { it.y3250 }

    if (sorted3250.isEmpty()) return emptyList()

    val out3250 =
        ArrayList<RadialWallRun3250>()

    var cur3250 =
        ArrayList<RadialHoleContactProposal3250>()

    var curStart3250 =
        sorted3250.first().y3250.roundToInt()

    var curEnd3250 =
        curStart3250

    for (c3250 in sorted3250) {
        val y3250 =
            c3250.y3250.roundToInt()

        if (cur3250.isEmpty()) {
            cur3250 += c3250
            curStart3250 = y3250
            curEnd3250 = y3250
            continue
        }

        if (y3250 - curEnd3250 <= yGapMax3250) {
            cur3250 += c3250
            curEnd3250 = max(curEnd3250, y3250)
        } else {
            out3250 += RadialWallRun3250(
                yStart3250 = curStart3250,
                yEnd3250 = curEnd3250,
                contacts3250 = cur3250.toList()
            )

            cur3250 = arrayListOf(c3250)
            curStart3250 = y3250
            curEnd3250 = y3250
        }
    }

    if (cur3250.isNotEmpty()) {
        out3250 += RadialWallRun3250(
            yStart3250 = curStart3250,
            yEnd3250 = curEnd3250,
            contacts3250 = cur3250.toList()
        )
    }

    return out3250
}

private fun selectBestWallRunPair3250(
    leftRuns3250: List<RadialWallRun3250>,
    rightRuns3250: List<RadialWallRun3250>
): RadialWallRunPair3250? {
    if (
        leftRuns3250.isEmpty() ||
        rightRuns3250.isEmpty()
    ) {
        return null
    }

    var best3250: RadialWallRunPair3250? = null

    for (left3250 in leftRuns3250) {
        for (right3250 in rightRuns3250) {
            if (
                !left3250.exactYMin3250.isFinite() ||
                !left3250.exactYMax3250.isFinite() ||
                !right3250.exactYMin3250.isFinite() ||
                !right3250.exactYMax3250.isFinite()
            ) {
                continue
            }

            val searchYMin3250 =
                max(
                    left3250.exactYMin3250,
                    right3250.exactYMin3250
                )

            val searchYMax3250 =
                min(
                    left3250.exactYMax3250,
                    right3250.exactYMax3250
                )

            if (searchYMax3250 < searchYMin3250) {
                continue
            }

            val overlapLen3250 =
                max(
                    0f,
                    searchYMax3250 - searchYMin3250 + 1f
                )

            val bilateralCount3250 =
                min(
                    left3250.count3250,
                    right3250.count3250
                ).toFloat()

            val totalCount3250 =
                (
                        left3250.count3250 +
                                right3250.count3250
                        ).toFloat()

            // Sólo evidencia observada:
            // superposición y continuidad bilateral.
            val score3250 =
                overlapLen3250 * 3f +
                        bilateralCount3250 * 6f +
                        totalCount3250 * 1.5f

            val pair3250 =
                RadialWallRunPair3250(
                    leftRun3250 = left3250,
                    rightRun3250 = right3250,
                    searchYMin3250 = searchYMin3250,
                    searchYMax3250 = searchYMax3250,
                    score3250 = score3250
                )

            val old3250 = best3250

            if (
                old3250 == null ||
                pair3250.score3250 > old3250.score3250
            ) {
                best3250 = pair3250
            }
        }
    }

    return best3250
}
private fun wallSupportFromHits3250(
    hits3250: List<RadialHoleContactProposal3250>,
    measureYMin3250: Float,
    measureYMax3250: Float,
    pairMaxYDiffPx3250: Float
): Float {
    if (hits3250.isEmpty()) return 0f

    val distinctRows3250 =
        distinctRoundedRows3250(hits3250)

    val spanRows3250 =
        if (measureYMin3250.isFinite() && measureYMax3250.isFinite()) {
            (measureYMax3250 - measureYMin3250 + 1f).coerceAtLeast(1f)
        } else {
            pairMaxYDiffPx3250 * 2f + 1f
        }

    val denom3250 =
        min(
            13f,
            max(3f, spanRows3250)
        )

    return (distinctRows3250.toFloat() / denom3250)
        .coerceIn(0f, 1f)
}

private fun continuityScore3250(
    leftRun3250: RadialWallRun3250,
    rightRun3250: RadialWallRun3250,
    bandHalf3250: Float
): Float {
    val leftSpan3250 =
        (leftRun3250.yEnd3250 - leftRun3250.yStart3250 + 1).coerceAtLeast(1)

    val rightSpan3250 =
        (rightRun3250.yEnd3250 - rightRun3250.yStart3250 + 1).coerceAtLeast(1)

    val target3250 =
        max(8f, bandHalf3250)

    return (min(leftSpan3250, rightSpan3250).toFloat() / target3250)
        .coerceIn(0f, 1f)
}

private fun representativeContact3250(
    hits3250: List<RadialHoleContactProposal3250>,
    targetX3250: Float,
    targetY3250: Float
): RadialHoleContactProposal3250? {
    if (hits3250.isEmpty()) return null

    return hits3250.minByOrNull { c3250 ->
        abs(c3250.x3250 - targetX3250) +
                abs(c3250.y3250 - targetY3250)
    }
}

private fun averageOrientationScore3250(
    hits3250: List<RadialHoleContactProposal3250>
): Float {
    if (hits3250.isEmpty()) return 0f

    return hits3250
        .map { orientationScore3250(it.orientation3250) }
        .average()
        .toFloat()
        .coerceIn(0f, 1f)
}

private fun distinctRoundedRows3250(
    hits3250: List<RadialHoleContactProposal3250>
): Int =
    hits3250
        .map { it.y3250.roundToInt() }
        .distinct()
        .size

private fun medianFloat3250(
    values3250: List<Float>
): Float {
    val clean3250 =
        values3250
            .filter { it.isFinite() }
            .sorted()

    if (clean3250.isEmpty()) return Float.NaN

    val mid3250 =
        clean3250.size / 2

    return if (clean3250.size % 2 == 1) {
        clean3250[mid3250]
    } else {
        (clean3250[mid3250 - 1] + clean3250[mid3250]) * 0.5f
    }
}

fun pxPerMmFromRadialHoleWidthCandidate3250(
    candidate3250: RadialHoleWidthCandidate3250?,
    hboxInnerMm3250: Float
): Float {
    val widthPx3250 = candidate3250?.widthPx3250 ?: return Float.NaN
    if (!widthPx3250.isFinite() || widthPx3250 <= 20f) return Float.NaN
    if (!hboxInnerMm3250.isFinite() || hboxInnerMm3250 <= 1f) return Float.NaN
    return widthPx3250 / hboxInnerMm3250
}

fun radialHoleWidthLogLine3250(
    candidate3250: RadialHoleWidthCandidate3250?
): String {
    if (candidate3250 == null) {
        return "RADIAL_HOLE_WIDTH_CANDIDATE3250 valid=false reason=no_candidate selectedForMetrics=false"
    }

    return "RADIAL_HOLE_WIDTH_CANDIDATE3250[${candidate3250.eye3250}] " +
            "valid=${candidate3250.valid3250} " +
            "wallPair=${candidate3250.wallPairValid3250} " +
            "widthCompatible=${candidate3250.widthCompatible3250} " +
            "scaleTight=${candidate3250.scaleTight3250} " +
            "yPriorWarning=${candidate3250.yPriorWarning3250} " +
            "mode=${candidate3250.source3250} " +
            "seedX=${fmt13250(candidate3250.seedX3250)} " +
            "y=${fmt13250(candidate3250.yPx3250)} " +
            "left=${fmt13250(candidate3250.leftInnerWallX3250)} " +
            "right=${fmt13250(candidate3250.rightInnerWallX3250)} " +
            "nasal=${fmt13250(candidate3250.nasalInnerWallX3250)} " +
            "temporal=${fmt13250(candidate3250.temporalInnerWallX3250)} " +
            "width=${fmt13250(candidate3250.widthPx3250)} " +
            "center=${fmt13250(candidate3250.centerX3250)} " +
            "pxmm=${fmt33250(candidate3250.pxPerMmFromWidth3250)} " +
            "expectedW=${fmt13250(candidate3250.expectedWidthPx3250)} " +
            "wErr=${fmt13250(candidate3250.widthErrPx3250)} " +
            "wErrFrac=${fmt33250(candidate3250.widthErrFrac3250)} " +
            "expectedY=${fmt13250(candidate3250.expectedY3250)} " +
            "yErr=${fmt13250(candidate3250.yErrPx3250)} " +
            "sameY=${candidate3250.pairYDiffPx3250 == 0f} " +
            "pairYDiff=${fmt13250(candidate3250.pairYDiffPx3250)} " +
            "searchY=${fmt13250(candidate3250.searchYMin3250)}..${fmt13250(candidate3250.searchYMax3250)} " +
            "measureY=${fmt13250(candidate3250.measureYMin3250)}..${fmt13250(candidate3250.measureYMax3250)} " +
            "leftRun=${fmt13250(candidate3250.leftRunTop3250)}..${fmt13250(candidate3250.leftRunBottom3250)} " +
            "rightRun=${fmt13250(candidate3250.rightRunTop3250)}..${fmt13250(candidate3250.rightRunBottom3250)} " +
            "hits=${candidate3250.leftHitCount3250}/${candidate3250.rightHitCount3250} " +
            "densePts=${candidate3250.denseLeftPtsCount3250}/${candidate3250.denseRightPtsCount3250} " +
            "runs=${candidate3250.denseLeftRuns3250}/${candidate3250.denseRightRuns3250} joined=${candidate3250.denseJoinedRuns3250} " +
            "rowSupport=${candidate3250.rowSupportLeft3250}/${candidate3250.rowSupportRight3250} " +
            "sameXSpan=${fmt13250(candidate3250.leftColumnYSpanPx3250)}/${fmt13250(candidate3250.rightColumnYSpanPx3250)} " +
            "minSameXSpan=${fmt13250(candidate3250.minRequiredWallYSpanPx3250)} " +
            "sameXRows=${candidate3250.leftColumnDistinctYRows3250}/${candidate3250.rightColumnDistinctYRows3250} " +
            "sameXCoverage=${fmt33250(candidate3250.leftColumnCoverage3250)}/${fmt33250(candidate3250.rightColumnCoverage3250)} " +
            "support=${fmt33250(candidate3250.leftSupport3250)}/${fmt33250(candidate3250.rightSupport3250)} " +
            "conf=${fmt33250(candidate3250.confidence3250)} " +
            "theta=${fmt13250(candidate3250.leftThetaDeg3250)}/${fmt13250(candidate3250.rightThetaDeg3250)} " +
            "poly=${candidate3250.leftSourcePolyIndex3250}/${candidate3250.rightSourcePolyIndex3250} " +
            "seg=${candidate3250.leftSourceSegIndex3250}/${candidate3250.rightSourceSegIndex3250} " +
            "thetaMode=${candidate3250.thetaBandMode3250} " +
            "selectedForMetrics=${candidate3250.selectedForMetrics3250} " +
            "reason=${candidate3250.reason3250}"
}

private fun expectedWidthPx3250(input3250: RadialHoleWidthInputProposal3250): Float =
    if (
        input3250.hboxInnerMm3250.isFinite() &&
        input3250.hboxInnerMm3250 > 1f &&
        input3250.pxPerMmGuess3250.isFinite() &&
        input3250.pxPerMmGuess3250 > 0.1f
    ) {
        input3250.hboxInnerMm3250 * input3250.pxPerMmGuess3250
    } else {
        Float.NaN
    }

private fun expectedHboxY3250(input3250: RadialHoleWidthInputProposal3250): Float =
    if (
        input3250.pupilY3250.isFinite() &&
        input3250.filAxisToHboxDyMm3250.isFinite() &&
        input3250.pxPerMmGuess3250.isFinite() &&
        input3250.pxPerMmGuess3250 > 0.1f
    ) {
        input3250.pupilY3250 - input3250.filAxisToHboxDyMm3250 * input3250.pxPerMmGuess3250
    } else {
        Float.NaN
    }

private fun basicInputOk3250(input3250: RadialHoleWidthInputProposal3250): Boolean =
    input3250.eye3250.isNotBlank() &&
            input3250.pupilX3250.isFinite() &&
            input3250.pupilY3250.isFinite() &&
            input3250.midlineX3250.isFinite() &&
            input3250.hboxInnerMm3250.isFinite() &&
            input3250.hboxInnerMm3250 > 1f &&
            input3250.pairMaxYDiffPx3250.isFinite() &&
            input3250.pairMaxYDiffPx3250 > 0f &&
            input3250.thetaHalfBandDeg3250.isFinite() &&
            input3250.thetaHalfBandDeg3250 > 0f

private fun isHorizontalRayBand3250(
    thetaDeg3250: Float,
    right3250: Boolean,
    halfBandDeg3250: Float
): Boolean {
    if (!thetaDeg3250.isFinite()) return false
    val normalized3250 = normalizeDeg1803250(thetaDeg3250)
    return if (right3250) {
        abs(normalized3250) <= halfBandDeg3250
    } else {
        abs(abs(normalized3250) - 180f) <= halfBandDeg3250
    }
}

private fun contactSupport3250(
    center3250: RadialHoleContactProposal3250,
    all3250: List<RadialHoleContactProposal3250>,
    yBandHalfPx3250: Float
): Float {
    val samePolyNearRows3250 =
        all3250.filter { candidate3250 ->
            candidate3250.x3250.isFinite() &&
                    candidate3250.y3250.isFinite() &&
                    candidate3250.sourcePolyIndex3250 == center3250.sourcePolyIndex3250 &&
                    abs(candidate3250.y3250 - center3250.y3250) <= max(1f, yBandHalfPx3250)
        }

    if (samePolyNearRows3250.isEmpty()) return 0f

    val distinctRows3250 =
        samePolyNearRows3250
            .map { it.y3250.roundToInt() }
            .distinct()
            .size

    return (distinctRows3250.toFloat() / max(3f, yBandHalfPx3250 * 2f + 1f))
        .coerceIn(0f, 1f)
}

private fun widthScore3250(
    widthErrPx3250: Float,
    expectedWidthPx3250: Float,
    widthTolFrac3250: Float
): Float {
    if (!widthErrPx3250.isFinite()) return 0.50f
    if (!expectedWidthPx3250.isFinite() || expectedWidthPx3250 <= 20f) return 0.50f

    val tolPx3250 =
        max(8f, expectedWidthPx3250 * widthTolFrac3250)

    return (1f - widthErrPx3250 / tolPx3250).coerceIn(0f, 1f)
}

private fun yScore3250(
    yErrPx3250: Float,
    expectedYTolPx3250: Float
): Float {
    if (!yErrPx3250.isFinite()) return 0.50f
    if (!expectedYTolPx3250.isFinite() || expectedYTolPx3250 <= 0f) return 0.50f
    return (1f - yErrPx3250 / expectedYTolPx3250).coerceIn(0f, 1f)
}

private fun thetaPairScore3250(
    leftThetaDeg3250: Float,
    rightThetaDeg3250: Float,
    halfBandDeg3250: Float
): Float {
    if (!leftThetaDeg3250.isFinite() || !rightThetaDeg3250.isFinite()) return 0f
    if (!halfBandDeg3250.isFinite() || halfBandDeg3250 <= 0f) return 0f

    val leftNormalized3250 = normalizeDeg1803250(leftThetaDeg3250)
    val rightNormalized3250 = normalizeDeg1803250(rightThetaDeg3250)

    val leftErr3250 = abs(abs(leftNormalized3250) - 180f)
    val rightErr3250 = abs(rightNormalized3250)

    val leftScore3250 = (1f - leftErr3250 / halfBandDeg3250).coerceIn(0f, 1f)
    val rightScore3250 = (1f - rightErr3250 / halfBandDeg3250).coerceIn(0f, 1f)

    return min(leftScore3250, rightScore3250)
}

private fun orientationScore3250(label3250: String): Float =
    when (label3250) {
        "VERTICAL" -> 1.00f
        "DIAGONAL" -> 0.80f
        "HORIZONTAL" -> 0.45f
        else -> 0f
    }

private fun reasonForCandidate3250(
    valid3250: Boolean,
    wallPairValid3250: Boolean,
    widthCompatible3250: Boolean,
    scaleTight3250: Boolean,
    yPriorWarning3250: Boolean,
    confidence3250: Float,
    bilateralSupport3250: Float,
    widthErrFrac3250: Float,
    yErrPx3250: Float,
    input3250: RadialHoleWidthInputProposal3250
): String {
    return when {
        valid3250 && scaleTight3250 && !yPriorWarning3250 ->
            "ok_radial_inner_bilateral_width_passive"

        valid3250 && scaleTight3250 && yPriorWarning3250 ->
            "width_ok_y_prior_warning_radial_inner_bilateral_passive"

        valid3250 ->
            "wall_pair_ok_width_broad_only_radial_inner_bilateral_passive"

        !wallPairValid3250 ->
            "missing_inner_bilateral_wall_pair_radial_hole_width_candidate"

        bilateralSupport3250 < input3250.minSupport3250 ->
            "low_bilateral_support_radial_hole_width_candidate"

        confidence3250 < input3250.minConfidence3250 ->
            "low_confidence_radial_hole_width_candidate"

        !widthErrFrac3250.isFinite() ->
            "missing_expected_width_radial_hole_width_candidate"

        !widthCompatible3250 ->
            "width_incompatible_with_fil_prior_radial_hole_width_candidate"

        yErrPx3250.isFinite() &&
                yErrPx3250 > input3250.expectedYTolPx3250 ->
            "y_prior_offset_radial_hole_width_candidate"

        else ->
            "radial_hole_width_candidate_rejected"
    }
}

private fun safeAbsForSort3250(v3250: Float): Float =
    if (v3250.isFinite()) abs(v3250) else 1_000_000f

private fun normalizeDeg1803250(deg3250: Float): Float {
    var out3250 = deg3250 % 360f
    if (out3250 > 180f) out3250 -= 360f
    if (out3250 < -180f) out3250 += 360f
    return out3250
}

private fun fmt13250(v3250: Float): String =
    if (!v3250.isFinite()) "NaN" else "%.1f".format(java.util.Locale.US, v3250)

private fun fmt33250(v3250: Float): String =
    if (!v3250.isFinite()) "NaN" else "%.3f".format(java.util.Locale.US, v3250)
data class ScannerHoleWidthDebugLine3250(
    val exists3250: Boolean,
    val valid3250: Boolean,
    val yPx3250: Float,
    val leftX3250: Float,
    val rightX3250: Float,
    val reason3250: String
)

fun drawRadialHoleWidthDebugBitmap3250(
    roiW3250: Int,
    roiH3250: Int,
    input3250: RadialHoleWidthInputProposal3250,
    selection3250: RadialHoleWidthSelection3250,
    scannerRawLine3250: ScannerHoleWidthDebugLine3250? = null,
    grayRoiU83250: ByteArray? = null,
    drawAllCandidates3250: Boolean = true,
    drawRejectedFirstContacts3250: Boolean = false
): Bitmap {
    val safeW3250 =
        roiW3250.coerceAtLeast(1)

    val safeH3250 =
        roiH3250.coerceAtLeast(1)

    val bmp3250 =
        createBitmap(safeW3250, safeH3250)

    if (grayRoiU83250 != null && grayRoiU83250.size >= safeW3250 * safeH3250) {
        val pixels3250 =
            IntArray(safeW3250 * safeH3250)

        for (i3250 in pixels3250.indices) {
            val g3250 =
                grayRoiU83250[i3250].toInt() and 0xFF

            pixels3250[i3250] =
                Color.argb(255, g3250, g3250, g3250)
        }

        bmp3250.setPixels(
            pixels3250,
            0,
            safeW3250,
            0,
            0,
            safeW3250,
            safeH3250
        )
    } else {
        bmp3250.eraseColor(Color.BLACK)
    }

    val canvas3250 =
        Canvas(bmp3250)

    drawRadialHoleWidthOverlay3250(
        canvas3250 = canvas3250,
        roiW3250 = safeW3250,
        roiH3250 = safeH3250,
        input3250 = input3250,
        selection3250 = selection3250,
        scannerRawLine3250 = scannerRawLine3250,
        drawAllCandidates3250 = drawAllCandidates3250,
        drawRejectedFirstContacts3250 = drawRejectedFirstContacts3250
    )

    return bmp3250
}

fun drawRadialHoleWidthOverlay3250(
    canvas3250: Canvas,
    roiW3250: Int,
    roiH3250: Int,
    input3250: RadialHoleWidthInputProposal3250,
    selection3250: RadialHoleWidthSelection3250,
    scannerRawLine3250: ScannerHoleWidthDebugLine3250? = null,
    drawAllCandidates3250: Boolean = true,
    drawRejectedFirstContacts3250: Boolean = false
) {
    val paint3250 =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 2f
            style = Paint.Style.STROKE
            textSize = 18f
        }

    val fillPaint3250 =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            textSize = 18f
        }

    // FIRST contacts.
    for (c3250 in input3250.firstContacts3250) {
        if (!c3250.x3250.isFinite() || !c3250.y3250.isFinite()) continue

        if (c3250.accepted3250) {
            fillPaint3250.color = Color.RED
            canvas3250.drawCircle(
                c3250.x3250,
                c3250.y3250,
                2.2f,
                fillPaint3250
            )
        } else if (drawRejectedFirstContacts3250) {
            fillPaint3250.color = Color.DKGRAY
            canvas3250.drawCircle(
                c3250.x3250,
                c3250.y3250,
                1.5f,
                fillPaint3250
            )
        }
    }

    // Y esperada HBOX FIL.
    val expectedY3250 =
        selection3250.candidate3250?.expectedY3250
            ?: expectedHboxYForDebug3250(input3250)

    if (expectedY3250.isFinite()) {
        paint3250.color = Color.CYAN
        paint3250.strokeWidth = 2f
        canvas3250.drawLine(
            0f,
            expectedY3250,
            roiW3250.toFloat(),
            expectedY3250,
            paint3250
        )
    }

    // Pupila.
    if (input3250.pupilX3250.isFinite() && input3250.pupilY3250.isFinite()) {
        paint3250.color = Color.BLUE
        paint3250.strokeWidth = 2f

        canvas3250.drawCircle(
            input3250.pupilX3250,
            input3250.pupilY3250,
            7f,
            paint3250
        )

        canvas3250.drawLine(
            input3250.pupilX3250 - 10f,
            input3250.pupilY3250,
            input3250.pupilX3250 + 10f,
            input3250.pupilY3250,
            paint3250
        )

        canvas3250.drawLine(
            input3250.pupilX3250,
            input3250.pupilY3250 - 10f,
            input3250.pupilX3250,
            input3250.pupilY3250 + 10f,
            paint3250
        )
    }

    // Midline.
    if (input3250.midlineX3250.isFinite()) {
        paint3250.color = Color.MAGENTA
        paint3250.strokeWidth = 2f

        canvas3250.drawLine(
            input3250.midlineX3250,
            0f,
            input3250.midlineX3250,
            roiH3250.toFloat(),
            paint3250
        )
    }

    // Dominio radial observado: seed interno, run común y banda de medición.
    selection3250.candidate3250?.let { domain3250 ->
        if (domain3250.seedX3250.isFinite()) {
            paint3250.color = Color.argb(180, 255, 255, 255)
            paint3250.strokeWidth = 1.5f

            canvas3250.drawLine(
                domain3250.seedX3250,
                0f,
                domain3250.seedX3250,
                roiH3250.toFloat(),
                paint3250
            )
        }

        if (
            domain3250.searchYMin3250.isFinite() &&
            domain3250.searchYMax3250.isFinite()
        ) {
            paint3250.color = Color.argb(150, 0, 255, 255)
            paint3250.strokeWidth = 1.5f

            canvas3250.drawLine(
                0f,
                domain3250.searchYMin3250,
                roiW3250.toFloat(),
                domain3250.searchYMin3250,
                paint3250
            )

            canvas3250.drawLine(
                0f,
                domain3250.searchYMax3250,
                roiW3250.toFloat(),
                domain3250.searchYMax3250,
                paint3250
            )
        }

        if (
            domain3250.measureYMin3250.isFinite() &&
            domain3250.measureYMax3250.isFinite()
        ) {
            paint3250.color = Color.argb(150, 255, 255, 255)
            paint3250.strokeWidth = 1.5f

            canvas3250.drawLine(
                0f,
                domain3250.measureYMin3250,
                roiW3250.toFloat(),
                domain3250.measureYMin3250,
                paint3250
            )

            canvas3250.drawLine(
                0f,
                domain3250.measureYMax3250,
                roiW3250.toFloat(),
                domain3250.measureYMax3250,
                paint3250
            )
        }

        // No dibujar una vertical ideal desde top hasta bottom: esa línea no
        // era evidencia y hacía parecer continua una pared cortada. Se pintan
        // exclusivamente los puntos reales que aprobaron SAME_X + MIN_HBOX_Y.
        fillPaint3250.color =
            if (domain3250.valid3250) Color.GREEN else Color.rgb(255, 128, 0)

        for (p3250 in domain3250.leftColumnPtsForDebug3250) {
            if (p3250.x.isFinite() && p3250.y.isFinite()) {
                canvas3250.drawCircle(p3250.x, p3250.y, 2.4f, fillPaint3250)
            }
        }

        for (p3250 in domain3250.rightColumnPtsForDebug3250) {
            if (p3250.x.isFinite() && p3250.y.isFinite()) {
                canvas3250.drawCircle(p3250.x, p3250.y, 2.4f, fillPaint3250)
            }
        }
    }



    // Universo denso autorizado por radial. Blanco: recorte de polilínea real habilitado por runs.
    selection3250.candidate3250?.let { dense3250 ->
        if (dense3250.denseLeftPtsForDebug3250.isNotEmpty() || dense3250.denseRightPtsForDebug3250.isNotEmpty()) {
            fillPaint3250.color = Color.argb(190, 255, 255, 255)
            for (p3250 in dense3250.denseLeftPtsForDebug3250) {
                if (p3250.x.isFinite() && p3250.y.isFinite()) {
                    canvas3250.drawCircle(p3250.x, p3250.y, 1.4f, fillPaint3250)
                }
            }
            for (p3250 in dense3250.denseRightPtsForDebug3250) {
                if (p3250.x.isFinite() && p3250.y.isFinite()) {
                    canvas3250.drawCircle(p3250.x, p3250.y, 1.4f, fillPaint3250)
                }
            }
        }
    }

    // Todos los candidatos, liviano, sólo como auditoría visual.
    if (drawAllCandidates3250) {
        val candidatesToDraw3250 =
            selection3250.candidates3250
                .sortedWith(
                    compareByDescending<RadialHoleWidthCandidate3250> { it.valid3250 }
                        .thenByDescending { it.confidence3250 }
                )
                .take(80)

        paint3250.strokeWidth = 1f

        for (cand3250 in candidatesToDraw3250) {
            if (
                !cand3250.leftInnerWallX3250.isFinite() ||
                !cand3250.rightInnerWallX3250.isFinite() ||
                !cand3250.yPx3250.isFinite()
            ) {
                continue
            }

            paint3250.color =
                if (cand3250.valid3250) {
                    Color.argb(130, 0, 255, 0)
                } else {
                    Color.argb(100, 255, 128, 0)
                }

            canvas3250.drawLine(
                cand3250.leftInnerWallX3250,
                cand3250.yPx3250,
                cand3250.rightInnerWallX3250,
                cand3250.yPx3250,
                paint3250
            )
        }
    }

    // Scanner raw opcional.
    if (
        scannerRawLine3250 != null &&
        scannerRawLine3250.exists3250 &&
        scannerRawLine3250.yPx3250.isFinite() &&
        scannerRawLine3250.leftX3250.isFinite() &&
        scannerRawLine3250.rightX3250.isFinite()
    ) {
        paint3250.color =
            if (scannerRawLine3250.valid3250) {
                Color.YELLOW
            } else {
                Color.rgb(255, 128, 0)
            }

        paint3250.strokeWidth = 4f

        canvas3250.drawLine(
            scannerRawLine3250.leftX3250,
            scannerRawLine3250.yPx3250,
            scannerRawLine3250.rightX3250,
            scannerRawLine3250.yPx3250,
            paint3250
        )

        fillPaint3250.color = paint3250.color
        canvas3250.drawText(
            "SCANNER raw valid=${scannerRawLine3250.valid3250}",
            12f,
            24f,
            fillPaint3250
        )
    }

    // Candidato seleccionado.
    val best3250 =
        selection3250.candidate3250

    if (best3250 != null) {
        paint3250.color =
            if (best3250.valid3250) {
                Color.GREEN
            } else {
                Color.rgb(255, 128, 0)
            }

        paint3250.strokeWidth = 5f

        if (
            best3250.leftInnerWallX3250.isFinite() &&
            best3250.rightInnerWallX3250.isFinite() &&
            best3250.yPx3250.isFinite()
        ) {
            canvas3250.drawLine(
                best3250.leftInnerWallX3250,
                best3250.yPx3250,
                best3250.rightInnerWallX3250,
                best3250.yPx3250,
                paint3250
            )

            fillPaint3250.color = paint3250.color

            canvas3250.drawCircle(
                best3250.leftInnerWallX3250,
                best3250.yPx3250,
                6f,
                fillPaint3250
            )

            canvas3250.drawCircle(
                best3250.rightInnerWallX3250,
                best3250.yPx3250,
                6f,
                fillPaint3250
            )

            fillPaint3250.color = Color.WHITE

            canvas3250.drawText(
                "RADIAL sameY=true y=${fmt13250(best3250.yPx3250)} w=${fmt13250(best3250.widthPx3250)} pxmm=${fmt33250(best3250.pxPerMmFromWidth3250)}",
                12f,
                roiH3250.toFloat() - 42f,
                fillPaint3250
            )

            canvas3250.drawText(
                "conf=${fmt33250(best3250.confidence3250)} support=${fmt33250(best3250.leftSupport3250)}/${fmt33250(best3250.rightSupport3250)} reason=${best3250.reason3250.take(48)}",
                12f,
                roiH3250.toFloat() - 18f,
                fillPaint3250
            )
        }
    } else {
        fillPaint3250.color = Color.WHITE
        canvas3250.drawText(
            "RADIAL hole: no candidate",
            12f,
            roiH3250.toFloat() - 18f,
            fillPaint3250
        )
    }
}

private fun expectedHboxYForDebug3250(
    input3250: RadialHoleWidthInputProposal3250
): Float =
    if (
        input3250.pupilY3250.isFinite() &&
        input3250.filAxisToHboxDyMm3250.isFinite() &&
        input3250.pxPerMmGuess3250.isFinite() &&
        input3250.pxPerMmGuess3250 > 0.1f
    ) {
        input3250.pupilY3250 -
                input3250.filAxisToHboxDyMm3250 * input3250.pxPerMmGuess3250
    } else {
        Float.NaN
    }
