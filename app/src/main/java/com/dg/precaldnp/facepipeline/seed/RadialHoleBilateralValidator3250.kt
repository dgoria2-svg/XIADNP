@file:Suppress("MemberVisibilityCanBePrivate", "unused")

package com.dg.precaldnp.facepipeline.seed

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Hipótesis bilateral construida a partir de dos filas observadas o, como
 * último recurso, de una medición monocular válida y su espejo X/Y explícito.
 *
 * IMPORTANTE:
 * Toda medición monocular válida queda congelada. El bilateral sólo puede
 * completar el ojo faltante; nunca reemplaza el ojo que actuó como guía.
 *
 * La comparación vertical se hace por dy respecto de cada pupila:
 *
 *     dy = pupilY - rowY
 *
 * Por eso no depende del top de cada ROI.
 */
data class RadialHoleBilateralHypothesis3250(
    val mode3250: String,
    val odProbe3250: RadialHoleWidthRowProbe3250?,
    val oiProbe3250: RadialHoleWidthRowProbe3250?,


    val targetDyFromPupilPx3250: Float,
    val dyDeltaPx3250: Float,
    val dyDeltaFracVbox3250: Float,

    // Coherencia X bilateral expresada por la diferencia relativa de ancho.
    val widthDeltaFrac3250: Float,

    // Calidad diagnóstica de la comparación bilateral.
    val score3250: Float,
    val valid3250: Boolean,
    val reason3250: String
)

/**
 * Resultado del validador bilateral.
 *
 * selected3250 contiene ambos originales si eran válidos o una pareja donde
 * sólo el ojo faltante fue completado por ventana Y o espejo X/Y.
 */
data class RadialHoleBilateralValidation3250(
    val valid3250: Boolean,
    val triggered3250: Boolean,

    val vboxRefPx3250: Float,
    val yTriggerPx3250: Float,
    val yProbeTolerancePx3250: Float,

    // Umbral de coherencia X bilateral.
    val maxWidthDeltaFrac3250: Float,

    val originalOdDyFromPupilPx3250: Float,
    val originalOiDyFromPupilPx3250: Float,
    val originalDyDeltaPx3250: Float,
    val originalDyDeltaFracVbox3250: Float,

    val hypotheses3250: List<RadialHoleBilateralHypothesis3250>,

    // Pareja que debe gobernar el pipeline.
    val selected3250: RadialHoleBilateralHypothesis3250?,
    val reason3250: String,

    // Pareja monocular original conservada para diagnóstico.
    val originalOdProbe3250: RadialHoleWidthRowProbe3250? = null,
    val originalOiProbe3250: RadialHoleWidthRowProbe3250? = null
)

/**
 * Completador bilateral asimétrico.
 *
 * Busca responder únicamente:
 *
 * "Si exactamente un ojo obtuvo una medición monocular válida, ¿puede
 *  completarse el otro sin modificar nunca el ojo válido?"
 *
 * Lo que hace:
 * - si ambos ojos son monoculares válidos, conserva ambos;
 * - si exactamente uno es válido, lo congela y busca una fila REAL del ojo
 *   faltante cerca de su dy;
 * - si esa ventana no produce una pareja válida, intenta espejo X/Y;
 * - si ninguno es monocular válido, corta sin ventana ni espejo;
 * - SECOND+ no participa aquí: rowProbes debe provenir del camino FIRST-only.
 *
 * Lo que no hace:
 * - no promedia Y;
 * - no promedia px/mm;
 * - no exige anchos OD/OI iguales;
 * - no mueve ni deforma el FIL;
 * - no reemplaza ni recalcula el ojo monocular válido;
 * - no usa espejo cuando no existe un ojo guía monocular válido.
 */
fun validateRadialHoleWidthCrossEye3250(
    odSelection3250: RadialHoleWidthSelection3250,
    oiSelection3250: RadialHoleWidthSelection3250,
    vboxOdPx3250: Float,
    vboxOiPx3250: Float,

    yTriggerVboxFrac3250: Float = 0.03f,
    yProbeVboxFrac3250: Float = 0.02f,
    minYProbeTolerancePx3250: Float = 3f,
    maxYProbeTolerancePx3250: Float = 7f,

    // Coherencia X bilateral máxima permitida.
    maxWidthDeltaFrac3250: Float = 0.04f,
    minProbeShapeQuality3250: Float = 0.15f,
    minProbeSupport3250: Float = 0.25f,

    // Centros pupilares usados únicamente por el último recurso de espejo.
    odPupilX3250: Float = Float.NaN,
    odPupilY3250: Float = Float.NaN,
    oiPupilX3250: Float = Float.NaN,
    oiPupilY3250: Float = Float.NaN
): RadialHoleBilateralValidation3250 {
    val odProbes3250 =
        odSelection3250.rowProbes3250
            .filter {
                it.probeable3250 &&
                        !it.leftClassifiedExterior3250 &&
                        !it.rightClassifiedExterior3250
            }

    val oiProbes3250 =
        oiSelection3250.rowProbes3250
            .filter {
                it.probeable3250 &&
                        !it.leftClassifiedExterior3250 &&
                        !it.rightClassifiedExterior3250
            }
    val odRejectedProbes3250 =
        odSelection3250.rejectedRowProbes3250

    val oiRejectedProbes3250 =
        oiSelection3250.rejectedRowProbes3250

    val odAnchor3250 =
        monocularAnchorProbe3250(
            selection3250 = odSelection3250,
            probes3250 = odProbes3250
        )

    val oiAnchor3250 =
        monocularAnchorProbe3250(
            selection3250 = oiSelection3250,
            probes3250 = oiProbes3250
        )
    val odV8PxPerMm3250 =
        odSelection3250.arcLimitsAudit3250
            ?.localV8SelectedPair3250
            ?.takeIf { it.locallySupported3250 }
            ?.pxPerMm3250
            ?: Float.NaN

    val oiV8PxPerMm3250 =
        oiSelection3250.arcLimitsAudit3250
            ?.localV8SelectedPair3250
            ?.takeIf { it.locallySupported3250 }
            ?.pxPerMm3250
            ?: Float.NaN
    val odDy3250 =
        odAnchor3250?.dyFromPupilPx3250 ?: Float.NaN

    val oiDy3250 =
        oiAnchor3250?.dyFromPupilPx3250 ?: Float.NaN

    val vboxRefPx3250 =
        listOf(vboxOdPx3250, vboxOiPx3250)
            .filter { it.isFinite() && it > 20f }
            .minOrNull()
            ?: Float.NaN

    val yTriggerPx3250 =
        if (vboxRefPx3250.isFinite()) {
            max(4f, vboxRefPx3250 * yTriggerVboxFrac3250)
        } else {
            Float.NaN
        }

    val yProbeTolerancePx3250 =
        if (vboxRefPx3250.isFinite()) {
            (vboxRefPx3250 * yProbeVboxFrac3250)
                .coerceIn(
                    minYProbeTolerancePx3250,
                    maxYProbeTolerancePx3250
                )
        } else {
            Float.NaN
        }

    val originalDyDeltaPx3250 =
        if (odDy3250.isFinite() && oiDy3250.isFinite()) {
            abs(odDy3250 - oiDy3250)
        } else {
            Float.NaN
        }

    val originalDyDeltaFrac3250 =
        if (
            originalDyDeltaPx3250.isFinite() &&
            vboxRefPx3250.isFinite() &&
            vboxRefPx3250 > 1f
        ) {
            originalDyDeltaPx3250 / vboxRefPx3250
        } else {
            Float.NaN
        }

    // Sin una referencia monocular válida no se autoriza ningún rescate.
    if (odAnchor3250 == null && oiAnchor3250 == null) {
        return RadialHoleBilateralValidation3250(
            valid3250 = false,
            triggered3250 = false,
            vboxRefPx3250 = vboxRefPx3250,
            yTriggerPx3250 = yTriggerPx3250,
            yProbeTolerancePx3250 = yProbeTolerancePx3250,
            maxWidthDeltaFrac3250 = maxWidthDeltaFrac3250,
            originalOdDyFromPupilPx3250 = odDy3250,
            originalOiDyFromPupilPx3250 = oiDy3250,
            originalDyDeltaPx3250 = originalDyDeltaPx3250,
            originalDyDeltaFracVbox3250 = originalDyDeltaFrac3250,
            hypotheses3250 = emptyList(),
            selected3250 = null,
            reason3250 = "no_monocular_reference_cut",
            originalOdProbe3250 = null,
            originalOiProbe3250 = null
        )
    }

    // Dos mediciones monoculares válidas:
    // se conservan ambas. La diferencia bilateral de ancho queda como
    // diagnóstico, pero NO invalida dos mediciones monoculares válidas.
    if (odAnchor3250 != null && oiAnchor3250 != null) {

        val originalHypothesis3250 =
            buildBilateralHypothesis3250(
                mode3250 = "BOTH_MONOCULAR_ORIGINAL",
                odProbe3250 = odAnchor3250,
                oiProbe3250 = oiAnchor3250,
                targetDyFromPupilPx3250 =
                    (odDy3250 + oiDy3250) * 0.5f,
                vboxRefPx3250 = vboxRefPx3250,
                maxAllowedDyPx3250 = yTriggerPx3250,
                requireDyCompatibility3250 = false,
                odV8PxPerMm3250 = odV8PxPerMm3250,
                oiV8PxPerMm3250 = oiV8PxPerMm3250,
                maxAllowedWidthDeltaFrac3250 =
                    maxWidthDeltaFrac3250,
                minProbeShapeQuality3250 =
                    minProbeShapeQuality3250,
                minProbeSupport3250 =
                    minProbeSupport3250
            )

        return RadialHoleBilateralValidation3250(
            valid3250 =
                originalHypothesis3250.valid3250,

            triggered3250 =
                !originalHypothesis3250.valid3250 ||
                        (
                                originalDyDeltaPx3250.isFinite() &&
                                        yTriggerPx3250.isFinite() &&
                                        originalDyDeltaPx3250 >
                                        yTriggerPx3250
                                ),

            vboxRefPx3250 =
                vboxRefPx3250,

            yTriggerPx3250 =
                yTriggerPx3250,

            yProbeTolerancePx3250 =
                yProbeTolerancePx3250,

            maxWidthDeltaFrac3250 =
                maxWidthDeltaFrac3250,

            originalOdDyFromPupilPx3250 =
                odDy3250,

            originalOiDyFromPupilPx3250 =
                oiDy3250,

            originalDyDeltaPx3250 =
                originalDyDeltaPx3250,

            originalDyDeltaFracVbox3250 =
                originalDyDeltaFrac3250,

            hypotheses3250 =
                listOf(originalHypothesis3250),

            selected3250 =
                originalHypothesis3250
                    .takeIf {
                        it.valid3250
                    },

            reason3250 =
                originalHypothesis3250.reason3250,

            originalOdProbe3250 =
                odAnchor3250,

            originalOiProbe3250 =
                oiAnchor3250
        )
    }

    val guideIsOd3250 = odAnchor3250 != null
    val guideProbe3250 = odAnchor3250 ?: oiAnchor3250!!
    val missingProbes3250 = if (guideIsOd3250) oiProbes3250 else odProbes3250
    val missingRejectedProbes3250 = if (guideIsOd3250) { oiRejectedProbes3250 } else { odRejectedProbes3250 }

    // Etapa 1: completar el ojo faltante con una fila REAL próxima al dy de la
    // medición válida. El probe guía se pasa sin copy ni reconstrucción.
    val nearProbe3250 =
        bestProbeNearDy3250(
            probes3250 = missingProbes3250,
            targetDy3250 = guideProbe3250.dyFromPupilPx3250,
            tolerancePx3250 = yProbeTolerancePx3250,
            referenceWidthPx3250 = guideProbe3250.widthPx3250,
            maxWidthDeltaFrac3250 = maxWidthDeltaFrac3250
        )

    val nearHypothesis3250 =
        buildBilateralHypothesis3250(
            mode3250 =
                if (guideIsOd3250) {
                    "OD_GUIDES_OI_NEAR_DY"
                } else {
                    "OI_GUIDES_OD_NEAR_DY"
                },
            odProbe3250 = if (guideIsOd3250) guideProbe3250 else nearProbe3250,
            oiProbe3250 = if (guideIsOd3250) nearProbe3250 else guideProbe3250,
            targetDyFromPupilPx3250 = guideProbe3250.dyFromPupilPx3250,
            vboxRefPx3250 = vboxRefPx3250,
            maxAllowedDyPx3250 = yProbeTolerancePx3250,
            requireDyCompatibility3250 = true,
            maxAllowedWidthDeltaFrac3250 = maxWidthDeltaFrac3250,
            minProbeShapeQuality3250 = minProbeShapeQuality3250,

            minProbeSupport3250 = minProbeSupport3250
        )

    if (nearHypothesis3250.valid3250) {
        return RadialHoleBilateralValidation3250(
            valid3250 = true,
            triggered3250 = true,
            vboxRefPx3250 = vboxRefPx3250,
            yTriggerPx3250 = yTriggerPx3250,
            yProbeTolerancePx3250 = yProbeTolerancePx3250,
            maxWidthDeltaFrac3250 = maxWidthDeltaFrac3250,
            originalOdDyFromPupilPx3250 = odDy3250,
            originalOiDyFromPupilPx3250 = oiDy3250,
            originalDyDeltaPx3250 = originalDyDeltaPx3250,
            originalDyDeltaFracVbox3250 = originalDyDeltaFrac3250,
            hypotheses3250 = listOf(nearHypothesis3250),
            selected3250 = nearHypothesis3250,
            reason3250 =
                if (guideIsOd3250) {
                    "missing_oi_rescued_by_real_near_dy"
                } else {
                    "missing_od_rescued_by_real_near_dy"
                },
            originalOdProbe3250 = odAnchor3250,
            originalOiProbe3250 = oiAnchor3250
        )
    }

    // Etapa 2: sólo si la ventana no produjo una pareja válida, espejo X/Y del
    // mismo probe guía. La medición válida original sigue siendo la autoridad.
    val mirroredProbe3250 =
        if (guideIsOd3250) {
            mirrorProbeToOtherEye3250(
                sourceProbe3250 = guideProbe3250,
                sourcePupilX3250 = odPupilX3250,
                sourcePupilY3250 = odPupilY3250,
                targetEye3250 = "OI",
                targetPupilX3250 = oiPupilX3250,
                targetPupilY3250 = oiPupilY3250
            )
        } else {
            mirrorProbeToOtherEye3250(
                sourceProbe3250 = guideProbe3250,
                sourcePupilX3250 = oiPupilX3250,
                sourcePupilY3250 = oiPupilY3250,
                targetEye3250 = "OD",
                targetPupilX3250 = odPupilX3250,
                targetPupilY3250 = odPupilY3250
            )
        }
    val mirrorGapProbe3250 =
        mirroredProbe3250?.let { mirror3250 ->
            val xTolerance3250 =
                max(3f, mirror3250.widthPx3250 * maxWidthDeltaFrac3250)

            missingRejectedProbes3250
                .filter { probe3250 ->
                    probe3250.leftSourcePolyIndex3250 >= 0 &&
                            probe3250.rightSourcePolyIndex3250 >= 0 &&
                            abs(
                                probe3250.dyFromPupilPx3250 -
                                        mirror3250.dyFromPupilPx3250
                            ) <= yProbeTolerancePx3250 &&
                            abs(
                                probe3250.leftInnerWallX3250 -
                                        mirror3250.leftInnerWallX3250
                            ) <= xTolerance3250 &&
                            abs(
                                probe3250.rightInnerWallX3250 -
                                        mirror3250.rightInnerWallX3250
                            ) <= xTolerance3250
                }
                .minByOrNull { probe3250 ->
                    abs(
                        probe3250.leftInnerWallX3250 -
                                mirror3250.leftInnerWallX3250
                    ) +
                            abs(
                                probe3250.rightInnerWallX3250 -
                                        mirror3250.rightInnerWallX3250
                            )
                }
                ?.copy(
                    strictValid3250 = false,
                    probeable3250 = true,
                    source3250 = "MIRROR_GAP_RECOVERED",
                    reason3250 = "rejected_polylines_inside_mirrored_gap"
                )
        }

    val completedMirrorProbe3250 =
        mirrorGapProbe3250 ?: mirroredProbe3250

    val mirrorHypothesis3250 =
        buildBilateralHypothesis3250(
            mode3250 =
                if (guideIsOd3250) {
                    "OD_GUIDES_OI_MIRROR_XY"
                } else {
                    "OI_GUIDES_OD_MIRROR_XY"
                },
            odProbe3250 =
                if (guideIsOd3250) guideProbe3250 else completedMirrorProbe3250,
            oiProbe3250 =
                if (guideIsOd3250) completedMirrorProbe3250 else guideProbe3250,
            targetDyFromPupilPx3250 = guideProbe3250.dyFromPupilPx3250,
            vboxRefPx3250 = vboxRefPx3250,
            maxAllowedDyPx3250 = yProbeTolerancePx3250,
            requireDyCompatibility3250 = true,
            maxAllowedWidthDeltaFrac3250 = maxWidthDeltaFrac3250,
            minProbeShapeQuality3250 = minProbeShapeQuality3250,

            minProbeSupport3250 = minProbeSupport3250
        )

    val mirrorValid3250 = mirrorHypothesis3250.valid3250

    return RadialHoleBilateralValidation3250(
        valid3250 = mirrorValid3250,
        triggered3250 = true,
        vboxRefPx3250 = vboxRefPx3250,
        yTriggerPx3250 = yTriggerPx3250,
        yProbeTolerancePx3250 = yProbeTolerancePx3250,
        maxWidthDeltaFrac3250 = maxWidthDeltaFrac3250,
        originalOdDyFromPupilPx3250 = odDy3250,
        originalOiDyFromPupilPx3250 = oiDy3250,
        originalDyDeltaPx3250 = originalDyDeltaPx3250,
        originalDyDeltaFracVbox3250 = originalDyDeltaFrac3250,
        hypotheses3250 = listOf(nearHypothesis3250, mirrorHypothesis3250),
        selected3250 = mirrorHypothesis3250.takeIf { mirrorValid3250 },
        reason3250 = when {
            mirrorValid3250 && guideIsOd3250 ->
                "missing_oi_rescued_by_mirror_xy"

            mirrorValid3250 ->
                "missing_od_rescued_by_mirror_xy"

            mirroredProbe3250 == null ->
                "near_dy_failed_and_mirror_geometry_unavailable"

            else ->
                "near_dy_and_mirror_bilateral_gate_failed"
        },
        originalOdProbe3250 = odAnchor3250,
        originalOiProbe3250 = oiAnchor3250
    )
}

private fun monocularAnchorProbe3250(
    selection3250: RadialHoleWidthSelection3250,
    probes3250: List<RadialHoleWidthRowProbe3250>
): RadialHoleWidthRowProbe3250? {
    val selectedCandidate3250 = selection3250.candidate3250

    if (
        !selection3250.valid3250 ||
        selectedCandidate3250?.valid3250 != true ||
        !selectedCandidate3250.yPx3250.isFinite()
    ) {
        return null
    }

    return probes3250
        .filter {
            it.strictValid3250 &&
                    abs(it.yPx3250 - selectedCandidate3250.yPx3250) <= 1.25f
        }
        .maxWithOrNull(probeComparator3250())
}

private fun bestProbeNearDy3250(
    probes3250: List<RadialHoleWidthRowProbe3250>,
    targetDy3250: Float,
    tolerancePx3250: Float,
    referenceWidthPx3250: Float,
    maxWidthDeltaFrac3250: Float
): RadialHoleWidthRowProbe3250? {
    if (
        !targetDy3250.isFinite() ||
        !tolerancePx3250.isFinite() ||
        !referenceWidthPx3250.isFinite() ||
        referenceWidthPx3250 <= 1f ||
        !maxWidthDeltaFrac3250.isFinite() ||
        maxWidthDeltaFrac3250 < 0f
    ) {
        return null
    }

    return probes3250
        .filter { probe3250 ->
            val widthDeltaFrac3250 =
                bilateralWidthDeltaFrac3250(
                    widthA3250 = referenceWidthPx3250,
                    widthB3250 = probe3250.widthPx3250
                )

            probe3250.probeable3250 &&
                    probe3250.dyFromPupilPx3250.isFinite() &&
                    abs(
                        probe3250.dyFromPupilPx3250 - targetDy3250
                    ) <= tolerancePx3250 &&
                    widthDeltaFrac3250.isFinite() &&
                    widthDeltaFrac3250 <=
                    maxWidthDeltaFrac3250
        }
        .maxWithOrNull(
            compareBy<RadialHoleWidthRowProbe3250> {
                -safeFiniteAbs3250(
                    bilateralWidthDeltaFrac3250(
                        widthA3250 = referenceWidthPx3250,
                        widthB3250 = it.widthPx3250
                    )
                )
            }.thenBy {
                it.strictValid3250
            }.thenBy {
                it.wallShapeQuality3250
            }.thenBy {
                it.support3250
            }.thenBy {
                -safeFiniteAbs3250(
                    it.dyFromPupilPx3250 - targetDy3250
                )
            }
        )
}

/**
 * Último recurso para el ojo faltante.
 *
 * Refleja X alrededor de las pupilas y traslada Y al sistema del ojo destino,
 * conservando el mismo dy respecto de la pupila. El resultado nunca se marca
 * como observación estricta y no altera el sourceProbe3250.
 */
private fun mirrorProbeToOtherEye3250(
    sourceProbe3250: RadialHoleWidthRowProbe3250,
    sourcePupilX3250: Float,
    sourcePupilY3250: Float,
    targetEye3250: String,
    targetPupilX3250: Float,
    targetPupilY3250: Float
): RadialHoleWidthRowProbe3250? {
    val sourceGeometryOk3250 =
        sourceProbe3250.strictValid3250 &&
                sourceProbe3250.probeable3250 &&
                !sourceProbe3250.leftClassifiedExterior3250 &&
                !sourceProbe3250.rightClassifiedExterior3250 &&
                sourceProbe3250.leftInnerWallX3250.isFinite() &&
                sourceProbe3250.rightInnerWallX3250.isFinite() &&
                sourceProbe3250.leftInnerWallX3250 <
                sourceProbe3250.rightInnerWallX3250 &&
                sourceProbe3250.yPx3250.isFinite() &&
                sourceProbe3250.dyFromPupilPx3250.isFinite() &&
                sourceProbe3250.widthPx3250.isFinite() &&
                sourceProbe3250.widthPx3250 > 1f &&
                sourceProbe3250.pxPerMmFromWidth3250.isFinite() &&
                sourceProbe3250.pxPerMmFromWidth3250 > 0.1f

    val pupilsOk3250 =
        sourcePupilX3250.isFinite() &&
                sourcePupilY3250.isFinite() &&
                targetPupilX3250.isFinite() &&
                targetPupilY3250.isFinite()

    if (!sourceGeometryOk3250 || !pupilsOk3250) return null

    fun mirrorX3250(x3250: Float): Float =
        if (x3250.isFinite()) {
            targetPupilX3250 - (x3250 - sourcePupilX3250)
        } else {
            Float.NaN
        }

    fun translateY3250(y3250: Float): Float =
        if (y3250.isFinite()) {
            y3250 + (targetPupilY3250 - sourcePupilY3250)
        } else {
            Float.NaN
        }

    val targetLeftX3250 =
        mirrorX3250(sourceProbe3250.rightInnerWallX3250)

    val targetRightX3250 =
        mirrorX3250(sourceProbe3250.leftInnerWallX3250)

    val targetY3250 =
        targetPupilY3250 - sourceProbe3250.dyFromPupilPx3250

    if (
        !targetLeftX3250.isFinite() ||
        !targetRightX3250.isFinite() ||
        targetLeftX3250 >= targetRightX3250 ||
        !targetY3250.isFinite()
    ) {
        return null
    }

    return sourceProbe3250.copy(
        eye3250 = targetEye3250,
        yPx3250 = targetY3250,
        dyFromPupilPx3250 = sourceProbe3250.dyFromPupilPx3250,
        leftInnerWallX3250 = targetLeftX3250,
        rightInnerWallX3250 = targetRightX3250,
        centerX3250 = mirrorX3250(sourceProbe3250.centerX3250),
        leftColumnShapeQuality3250 =
            sourceProbe3250.rightColumnShapeQuality3250,
        rightColumnShapeQuality3250 =
            sourceProbe3250.leftColumnShapeQuality3250,
        leftColumnCoverage3250 =
            sourceProbe3250.rightColumnCoverage3250,
        rightColumnCoverage3250 =
            sourceProbe3250.leftColumnCoverage3250,
        strictValid3250 = false,
        probeable3250 = true,
        seedX3250 = mirrorX3250(sourceProbe3250.seedX3250),
        leftSourcePolyIndex3250 = -1,
        rightSourcePolyIndex3250 = -1,
        leftSourceSegIndex3250 = -1,
        rightSourceSegIndex3250 = -1,
        source3250 = "MIRROR_XY_${sourceProbe3250.eye3250}_TO_$targetEye3250",
        reason3250 = "rescued_from_frozen_${sourceProbe3250.eye3250.lowercase()}_probe",
        leftWallTrackId3250 = -1,
        rightWallTrackId3250 = -1,
        leftWallYMin3250 =
            translateY3250(sourceProbe3250.rightWallYMin3250),
        leftWallYMax3250 =
            translateY3250(sourceProbe3250.rightWallYMax3250),
        rightWallYMin3250 =
            translateY3250(sourceProbe3250.leftWallYMin3250),
        rightWallYMax3250 =
            translateY3250(sourceProbe3250.leftWallYMax3250),
        leftEndpointInterpolated3250 = true,
        rightEndpointInterpolated3250 = true,
        leftWallObservedRows3250 = 0,
        rightWallObservedRows3250 = 0,
        leftWallFragmentCount3250 = 0,
        rightWallFragmentCount3250 = 0,
        leftHasDistinctOuterCompanion3250 =
            sourceProbe3250.rightHasDistinctOuterCompanion3250,
        rightHasDistinctOuterCompanion3250 =
            sourceProbe3250.leftHasDistinctOuterCompanion3250,
        leftClassifiedExterior3250 = false,
        rightClassifiedExterior3250 = false
    )
}

private fun probeComparator3250():
        Comparator<RadialHoleWidthRowProbe3250> =
    compareBy<RadialHoleWidthRowProbe3250> {
        it.strictValid3250
    }.thenBy {
        it.wallShapeQuality3250
    }.thenBy {
        it.support3250
    }.thenBy {
        -safeFiniteAbs3250(it.widthErrFrac3250)
    }

private fun buildBilateralHypothesis3250(
    mode3250: String,
    odProbe3250: RadialHoleWidthRowProbe3250?,
    oiProbe3250: RadialHoleWidthRowProbe3250?,
    targetDyFromPupilPx3250: Float,
    vboxRefPx3250: Float,
    maxAllowedDyPx3250: Float,
    requireDyCompatibility3250: Boolean,
    maxAllowedWidthDeltaFrac3250: Float,
    minProbeShapeQuality3250: Float,
    odV8PxPerMm3250: Float = Float.NaN,
    oiV8PxPerMm3250: Float = Float.NaN,
    minProbeSupport3250: Float
): RadialHoleBilateralHypothesis3250 {
    if (odProbe3250 == null || oiProbe3250 == null) {
        return RadialHoleBilateralHypothesis3250(
            mode3250 = mode3250,
            odProbe3250 = odProbe3250,
            oiProbe3250 = oiProbe3250,
            targetDyFromPupilPx3250 = targetDyFromPupilPx3250,
            dyDeltaPx3250 = Float.NaN,
            dyDeltaFracVbox3250 = Float.NaN,
            widthDeltaFrac3250 = Float.NaN,
            score3250 = 0f,
            valid3250 = false,
            reason3250 = "passive_missing_cross_eye_probe"
        )
    }

    val dyDeltaPx3250 =
        abs(
            odProbe3250.dyFromPupilPx3250 -
                    oiProbe3250.dyFromPupilPx3250
        )

    val dyDeltaFrac3250 =
        if (vboxRefPx3250.isFinite() && vboxRefPx3250 > 1f) {
            dyDeltaPx3250 / vboxRefPx3250
        } else {
            Float.NaN
        }
    val widthDeltaFrac3250 =
        if (
            mode3250 == "BOTH_MONOCULAR_ORIGINAL" &&
            odV8PxPerMm3250.isFinite() &&
            odV8PxPerMm3250 > 0.1f &&
            oiV8PxPerMm3250.isFinite() &&
            oiV8PxPerMm3250 > 0.1f
        ) {
            val widthRatio3250 =
                odProbe3250.widthPx3250 /
                        oiProbe3250.widthPx3250

            val perspectiveRatio3250 =
                odV8PxPerMm3250 /
                        oiV8PxPerMm3250

            bilateralWidthDeltaFrac3250(
                widthA3250 = widthRatio3250,
                widthB3250 = perspectiveRatio3250
            )
        } else {
            bilateralWidthDeltaFrac3250(
                widthA3250 = odProbe3250.widthPx3250,
                widthB3250 = oiProbe3250.widthPx3250
            )
        }

    val shape3250 =
        min(
            odProbe3250.wallShapeQuality3250,
            oiProbe3250.wallShapeQuality3250
        )

    val support3250 =
        min(
            odProbe3250.support3250,
            oiProbe3250.support3250
        )

    val dyCompatible3250 =
        dyDeltaPx3250.isFinite() &&
                maxAllowedDyPx3250.isFinite() &&
                dyDeltaPx3250 <= maxAllowedDyPx3250

    val widthCompatible3250 =
        widthDeltaFrac3250.isFinite() &&
                maxAllowedWidthDeltaFrac3250.isFinite() &&
                maxAllowedWidthDeltaFrac3250 >= 0f &&
                widthDeltaFrac3250 <=
                maxAllowedWidthDeltaFrac3250

    // Contrato del validador:
    // BOTH_MONOCULAR_ORIGINAL conserva ambos ojos válidos y NO exige
    // igualdad bilateral de ancho. El gate de ancho sólo corresponde
    // a rescates del ojo faltante.
    val widthCompatibleForAuthority3250 =
        if (mode3250 == "BOTH_MONOCULAR_ORIGINAL") {
            true
        } else {
            widthCompatible3250
        }

    val shapeCompatible3250 =
        shape3250.isFinite() &&
                shape3250 >= minProbeShapeQuality3250

    val supportCompatible3250 =
        support3250.isFinite() &&
                support3250 >= minProbeSupport3250

    val innerPairCompatible3250 =
        !odProbe3250.leftClassifiedExterior3250 &&
                !odProbe3250.rightClassifiedExterior3250 &&
                !oiProbe3250.leftClassifiedExterior3250 &&
                !oiProbe3250.rightClassifiedExterior3250

    val strictContractCompatible3250 =
        when (mode3250) {
            "BOTH_MONOCULAR_ORIGINAL" ->
                odProbe3250.strictValid3250 &&
                        oiProbe3250.strictValid3250

            "OD_GUIDES_OI_NEAR_DY" ->
                odProbe3250.strictValid3250 &&
                        oiProbe3250.probeable3250

            "OI_GUIDES_OD_NEAR_DY" ->
                oiProbe3250.strictValid3250 &&
                        odProbe3250.probeable3250

            "OD_GUIDES_OI_MIRROR_XY" ->
                odProbe3250.strictValid3250 &&
                        oiProbe3250.probeable3250 &&
                        !oiProbe3250.strictValid3250

            "OI_GUIDES_OD_MIRROR_XY" ->
                oiProbe3250.strictValid3250 &&
                        odProbe3250.probeable3250 &&
                        !odProbe3250.strictValid3250

            else -> false
        }

    val valid3250 =
        odProbe3250.probeable3250 &&
                oiProbe3250.probeable3250 &&
                innerPairCompatible3250 &&
                strictContractCompatible3250 &&
                widthCompatibleForAuthority3250 &&
                shapeCompatible3250 &&
                supportCompatible3250

    val dyScore3250 =
        if (
            dyDeltaPx3250.isFinite() &&
            maxAllowedDyPx3250.isFinite() &&
            maxAllowedDyPx3250 > 0f
        ) {
            (1f - dyDeltaPx3250 / maxAllowedDyPx3250)
                .coerceIn(0f, 1f)
        } else {
            0f
        }

    val strictBonus3250 =
        (if (odProbe3250.strictValid3250) 0.04f else 0f) +
                (if (oiProbe3250.strictValid3250) 0.04f else 0f)

    val score3250 =
        (
                shape3250.coerceIn(0f, 1f) * 0.40f +
                        support3250.coerceIn(0f, 1f) * 0.30f +
                        dyScore3250 * 0.22f +
                        strictBonus3250
                ).coerceIn(0f, 1f)

    return RadialHoleBilateralHypothesis3250(
        mode3250 = mode3250,
        odProbe3250 = odProbe3250,
        oiProbe3250 = oiProbe3250,
        targetDyFromPupilPx3250 = targetDyFromPupilPx3250,
        dyDeltaPx3250 = dyDeltaPx3250,
        dyDeltaFracVbox3250 = dyDeltaFrac3250,
        widthDeltaFrac3250 = widthDeltaFrac3250,
        score3250 = score3250,
        valid3250 = valid3250,
        reason3250 = when {
            !innerPairCompatible3250 ->
                "classified_exterior_wall_rejected"

            !strictContractCompatible3250 ->
                "strict_probe_contract_not_met"

            !widthCompatibleForAuthority3250 ->
                "bilateral_x_width_incompatible"

            !shapeCompatible3250 ->
                "wall_shape_too_weak"

            !supportCompatible3250 ->
                "wall_support_too_weak"

            !odProbe3250.probeable3250 ||
                    !oiProbe3250.probeable3250 ->
                "row_not_probeable"

            else -> when (mode3250) {
                "OD_GUIDES_OI_NEAR_DY",
                "OI_GUIDES_OD_NEAR_DY" ->
                    "missing_eye_real_near_dy_row_valid"

                "OD_GUIDES_OI_MIRROR_XY",
                "OI_GUIDES_OD_MIRROR_XY" ->
                    "missing_eye_mirror_xy_valid"

                else ->
                    if (
                        mode3250 == "BOTH_MONOCULAR_ORIGINAL" &&
                        !widthCompatible3250
                    ) {
                        "both_monocular_original_kept_width_diagnostic_only"
                    } else {
                        "both_monocular_original_pair_valid"
                    }
            }
        }
    )
}

/**
 * Log previo para comparar después con el movimiento Y real.
 *
 * Los campos suggestedOdShiftY / suggestedOiShiftY conservan el nombre
 * histórico, pero ahora expresan el cambio real de la pareja seleccionada
 * respecto de la pareja monocular original.
 */
fun radialHoleBilateralValidationLogLine3250(
    result3250: RadialHoleBilateralValidation3250
): String {
    val originalOd3250 = result3250.originalOdProbe3250
    val originalOi3250 = result3250.originalOiProbe3250
    val suggested3250 = result3250.selected3250
    val suggestedOd3250 = suggested3250?.odProbe3250
    val suggestedOi3250 = suggested3250?.oiProbe3250

    val suggestedOdShiftY3250 =
        finiteDelta3250(
            suggestedOd3250?.yPx3250,
            originalOd3250?.yPx3250
        )

    val suggestedOiShiftY3250 =
        finiteDelta3250(
            suggestedOi3250?.yPx3250,
            originalOi3250?.yPx3250
        )

    val widthWithinDiagnosticLimit3250 =
        suggested3250
            ?.widthDeltaFrac3250
            ?.let {
                it.isFinite() &&
                        it <= result3250.maxWidthDeltaFrac3250
            }

    return "RADIAL_HOLE_CROSS_EYE_VALIDATOR3250 " +
            "authority=ASYMMETRIC_MISSING_EYE_ONLY " +
            "action=KEEP_VALID_MONOCULAR_THEN_NEAR_DY_THEN_MIRROR_XY " +
            "recommendationValid=${result3250.valid3250} " +
            "triggered=${result3250.triggered3250} " +
            "vboxRef=${fmtBilateral13250(result3250.vboxRefPx3250)} " +
            "triggerPx=${fmtBilateral13250(result3250.yTriggerPx3250)} " +
            "probeTolPx=${fmtBilateral13250(result3250.yProbeTolerancePx3250)} " +
            "originalOdY=${fmtBilateral13250(originalOd3250?.yPx3250 ?: Float.NaN)} " +
            "originalOiY=${fmtBilateral13250(originalOi3250?.yPx3250 ?: Float.NaN)} " +
            "originalOdDy=${fmtBilateral13250(result3250.originalOdDyFromPupilPx3250)} " +
            "originalOiDy=${fmtBilateral13250(result3250.originalOiDyFromPupilPx3250)} " +
            "originalDyDelta=${fmtBilateral13250(result3250.originalDyDeltaPx3250)} " +
            "originalDyFrac=${fmtBilateral33250(result3250.originalDyDeltaFracVbox3250)} " +
            "suggestion=${suggested3250?.mode3250 ?: "NONE"} " +
            "suggestedOdY=${fmtBilateral13250(suggestedOd3250?.yPx3250 ?: Float.NaN)} " +
            "suggestedOiY=${fmtBilateral13250(suggestedOi3250?.yPx3250 ?: Float.NaN)} " +
            "suggestedOdShiftY=${fmtBilateral13250(suggestedOdShiftY3250)} " +
            "suggestedOiShiftY=${fmtBilateral13250(suggestedOiShiftY3250)} " +
            "suggestedDyDelta=${fmtBilateral13250(suggested3250?.dyDeltaPx3250 ?: Float.NaN)} " +
            "suggestedOdWidth=${fmtBilateral13250(suggestedOd3250?.widthPx3250 ?: Float.NaN)} " +
            "suggestedOiWidth=${fmtBilateral13250(suggestedOi3250?.widthPx3250 ?: Float.NaN)} " +
            "suggestedWidthDelta=${fmtBilateral33250(suggested3250?.widthDeltaFrac3250 ?: Float.NaN)} " +
            "widthWithinDiagnosticLimit=$widthWithinDiagnosticLimit3250 " +
            "suggestedOdPxmm=${fmtBilateral33250(suggestedOd3250?.pxPerMmFromWidth3250 ?: Float.NaN)} " +
            "suggestedOiPxmm=${fmtBilateral33250(suggestedOi3250?.pxPerMmFromWidth3250 ?: Float.NaN)} " +
            "suggestedScore=${fmtBilateral33250(suggested3250?.score3250 ?: Float.NaN)} " +
            "reason=${result3250.reason3250}"
}

private fun finiteDelta3250(
    value3250: Float?,
    reference3250: Float?
): Float =
    if (
        value3250 != null &&
        reference3250 != null &&
        value3250.isFinite() &&
        reference3250.isFinite()
    ) {
        value3250 - reference3250
    } else {
        Float.NaN
    }

private fun safeFiniteAbs3250(value3250: Float): Float =
    if (value3250.isFinite()) abs(value3250) else 1_000_000f

private fun bilateralWidthDeltaFrac3250(
    widthA3250: Float,
    widthB3250: Float
): Float {
    val avgWidth3250 =
        (widthA3250 + widthB3250) * 0.5f

    return if (
        widthA3250.isFinite() &&
        widthB3250.isFinite() &&
        avgWidth3250.isFinite() &&
        avgWidth3250 > 1f
    ) {
        abs(widthA3250 - widthB3250) / avgWidth3250
    } else {
        Float.NaN
    }
}

private fun fmtBilateral13250(value3250: Float): String =
    if (!value3250.isFinite()) {
        "NaN"
    } else {
        "%.1f".format(java.util.Locale.US, value3250)
    }

private fun fmtBilateral33250(value3250: Float): String =
    if (!value3250.isFinite()) {
        "NaN"
    } else {
        "%.3f".format(java.util.Locale.US, value3250)
    }
