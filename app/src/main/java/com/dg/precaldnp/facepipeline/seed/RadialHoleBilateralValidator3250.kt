@file:Suppress("MemberVisibilityCanBePrivate", "unused")

package com.dg.precaldnp.facepipeline.seed

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Hipótesis bilateral construida a partir de dos filas observadas o, cuando
 * falta exactamente un ojo, de una fila estricta y su espejo explícito.
 *
 * IMPORTANTE:
 * La pareja monocular original conserva prioridad cuando es válida.
 * Solamente si no es válida, una hipótesis corregida válida puede reemplazarla.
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

    // Calidad usada para elegir entre dos correcciones válidas.
    val score3250: Float,
    val valid3250: Boolean,
    val reason3250: String
)

/**
 * Resultado del validador bilateral.
 *
 * selected3250 contiene la pareja monocular original si es válida. Si no,
 * contiene la mejor pareja corregida real o el rescate unilateral espejado.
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

    // Pareja completa que debe gobernar el pipeline.
    val selected3250: RadialHoleBilateralHypothesis3250?,
    val reason3250: String,

    // Pareja monocular original conservada para diagnóstico.
    val originalOdProbe3250: RadialHoleWidthRowProbe3250? = null,
    val originalOiProbe3250: RadialHoleWidthRowProbe3250? = null
)

/**
 * Validador bilateral previo.
 *
 * Busca responder únicamente:
 *
 * "Si OD y OI eligieron dy muy diferentes respecto de sus pupilas,
 *  ¿existe en alguno de los ojos otra fila REAL que confirme el dy contrario?"
 *
 * Lo que hace:
 * - conserva las selecciones monoculares originales;
 * - detecta una diferencia vertical llamativa;
 * - busca probes completos ya observados cerca del dy contrario;
 * - mantiene la pareja monocular si es válida;
 * - si no es válida, selecciona la mejor pareja corregida válida;
 * - si falta exactamente un ojo, puede rescatarlo desde el probe estricto del
 *   otro ojo usando los centros pupilares recibidos por el caller;
 * - registra ancho y px/mm para comparar después.
 *
 * Lo que no hace:
 * - no promedia Y;
 * - no promedia px/mm;
 * - no exige anchos OD/OI iguales;
 * - no mueve ni deforma el FIL;
 * - no declara el probe espejado como observación estricta.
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

    // Centros pupilares en coordenadas de imagen. Se agregan al final para
    // conservar las llamadas posicionales existentes. Sólo se usan cuando
    // falta exactamente un ojo: permiten trasladar y espejar el probe sano
    // sin asumir que ambos ojos están a la misma altura ni que el rostro está
    // perfectamente centrado.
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

    val odAnchor3250 =
        anchorProbe3250(
            selection3250 = odSelection3250,
            probes3250 = odProbes3250
        )

    val oiAnchor3250 =
        anchorProbe3250(
            selection3250 = oiSelection3250,
            probes3250 = oiProbes3250
        )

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

    // Rescate unilateral: no inventa bordes a partir de ruido del ojo que
    // falta. Copia la geometría completa del único probe estricto disponible,
    // la refleja en X alrededor de los centros pupilares y conserva su dy.
    val rescuedOdProbe3250 =
        if (odAnchor3250 == null && oiAnchor3250 != null) {
            mirrorProbeToOtherEye3250(
                sourceProbe3250 = oiAnchor3250,
                sourcePupilX3250 = oiPupilX3250,
                sourcePupilY3250 = oiPupilY3250,
                targetEye3250 = "OD",
                targetPupilX3250 = odPupilX3250,
                targetPupilY3250 = odPupilY3250
            )
        } else {
            null
        }

    val rescuedOiProbe3250 =
        if (oiAnchor3250 == null && odAnchor3250 != null) {
            mirrorProbeToOtherEye3250(
                sourceProbe3250 = odAnchor3250,
                sourcePupilX3250 = odPupilX3250,
                sourcePupilY3250 = odPupilY3250,
                targetEye3250 = "OI",
                targetPupilX3250 = oiPupilX3250,
                targetPupilY3250 = oiPupilY3250
            )
        } else {
            null
        }

    val rescueHypothesis3250 =
        when {
            rescuedOdProbe3250 != null && oiAnchor3250 != null ->
                buildBilateralHypothesis3250(
                    mode3250 = "OI_MIRRORED_TO_OD_RESCUE",
                    odProbe3250 = rescuedOdProbe3250,
                    oiProbe3250 = oiAnchor3250,
                    targetDyFromPupilPx3250 =
                        oiAnchor3250.dyFromPupilPx3250,
                    vboxRefPx3250 = vboxRefPx3250,
                    maxAllowedDyPx3250 = yProbeTolerancePx3250,
                    requireDyCompatibility3250 = true,
                    maxAllowedWidthDeltaFrac3250 =
                        maxWidthDeltaFrac3250,
                    minProbeShapeQuality3250 = minProbeShapeQuality3250,
                    minProbeSupport3250 = minProbeSupport3250
                )

            rescuedOiProbe3250 != null && odAnchor3250 != null ->
                buildBilateralHypothesis3250(
                    mode3250 = "OD_MIRRORED_TO_OI_RESCUE",
                    odProbe3250 = odAnchor3250,
                    oiProbe3250 = rescuedOiProbe3250,
                    targetDyFromPupilPx3250 =
                        odAnchor3250.dyFromPupilPx3250,
                    vboxRefPx3250 = vboxRefPx3250,
                    maxAllowedDyPx3250 = yProbeTolerancePx3250,
                    requireDyCompatibility3250 = true,
                    maxAllowedWidthDeltaFrac3250 =
                        maxWidthDeltaFrac3250,
                    minProbeShapeQuality3250 = minProbeShapeQuality3250,
                    minProbeSupport3250 = minProbeSupport3250
                )

            else -> null
        }

    if (rescueHypothesis3250 != null) {
        val rescueValid3250 = rescueHypothesis3250.valid3250

        return RadialHoleBilateralValidation3250(
            valid3250 = rescueValid3250,
            triggered3250 = true,
            vboxRefPx3250 = vboxRefPx3250,
            yTriggerPx3250 = yTriggerPx3250,
            yProbeTolerancePx3250 = yProbeTolerancePx3250,
            maxWidthDeltaFrac3250 = maxWidthDeltaFrac3250,
            originalOdDyFromPupilPx3250 = odDy3250,
            originalOiDyFromPupilPx3250 = oiDy3250,
            originalDyDeltaPx3250 = originalDyDeltaPx3250,
            originalDyDeltaFracVbox3250 = originalDyDeltaFrac3250,
            hypotheses3250 = listOf(rescueHypothesis3250),
            selected3250 = rescueHypothesis3250.takeIf { rescueValid3250 },
            reason3250 =
                when (rescueHypothesis3250.mode3250) {
                    "OI_MIRRORED_TO_OD_RESCUE" ->
                        if (rescueValid3250) {
                            "missing_od_rescued_by_mirrored_oi"
                        } else {
                            "mirrored_oi_to_od_rescue_invalid"
                        }

                    else ->
                        if (rescueValid3250) {
                            "missing_oi_rescued_by_mirrored_od"
                        } else {
                            "mirrored_od_to_oi_rescue_invalid"
                        }
                },
            originalOdProbe3250 = odAnchor3250,
            originalOiProbe3250 = oiAnchor3250
        )
    }

    if (odAnchor3250 == null || oiAnchor3250 == null) {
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
            reason3250 = "passive_missing_od_or_oi_anchor_probe",
            originalOdProbe3250 = odAnchor3250,
            originalOiProbe3250 = oiAnchor3250
        )
    }

    val originalHypothesis3250 =
        buildBilateralHypothesis3250(
            mode3250 = "ORIGINAL_MONOCULAR_PAIR",
            odProbe3250 = odAnchor3250,
            oiProbe3250 = oiAnchor3250,
            targetDyFromPupilPx3250 =
                (odDy3250 + oiDy3250) * 0.5f,
            vboxRefPx3250 = vboxRefPx3250,
            maxAllowedDyPx3250 = yTriggerPx3250,
            requireDyCompatibility3250 = false,
            maxAllowedWidthDeltaFrac3250 =
                maxWidthDeltaFrac3250,
            minProbeShapeQuality3250 = minProbeShapeQuality3250,
            minProbeSupport3250 = minProbeSupport3250
        )

    val triggered3250 =
        !originalHypothesis3250.valid3250 ||
                (
                        originalDyDeltaPx3250.isFinite() &&
                                yTriggerPx3250.isFinite() &&
                                originalDyDeltaPx3250 > yTriggerPx3250
                        )

    val oiAtOdDy3250 =
        bestProbeNearDy3250(
            probes3250 = oiProbes3250,
            targetDy3250 = odDy3250,
            tolerancePx3250 = yProbeTolerancePx3250,
            referenceWidthPx3250 =
                odAnchor3250.widthPx3250,
            maxWidthDeltaFrac3250 =
                maxWidthDeltaFrac3250
        )

    val odGuidedHypothesis3250 =
        buildBilateralHypothesis3250(
            mode3250 = "OD_DY_PROJECTED_TO_OI",
            odProbe3250 = odAnchor3250,
            oiProbe3250 = oiAtOdDy3250,
            targetDyFromPupilPx3250 = odDy3250,
            vboxRefPx3250 = vboxRefPx3250,
            maxAllowedDyPx3250 = yProbeTolerancePx3250,
            requireDyCompatibility3250 = true,
            maxAllowedWidthDeltaFrac3250 =
                maxWidthDeltaFrac3250,
            minProbeShapeQuality3250 = minProbeShapeQuality3250,
            minProbeSupport3250 = minProbeSupport3250
        )

    val odAtOiDy3250 =
        bestProbeNearDy3250(
            probes3250 = odProbes3250,
            targetDy3250 = oiDy3250,
            tolerancePx3250 = yProbeTolerancePx3250,
            referenceWidthPx3250 =
                oiAnchor3250.widthPx3250,
            maxWidthDeltaFrac3250 =
                maxWidthDeltaFrac3250
        )

    val oiGuidedHypothesis3250 =
        buildBilateralHypothesis3250(
            mode3250 = "OI_DY_PROJECTED_TO_OD",
            odProbe3250 = odAtOiDy3250,
            oiProbe3250 = oiAnchor3250,
            targetDyFromPupilPx3250 = oiDy3250,
            vboxRefPx3250 = vboxRefPx3250,
            maxAllowedDyPx3250 = yProbeTolerancePx3250,
            requireDyCompatibility3250 = true,
            maxAllowedWidthDeltaFrac3250 =
                maxWidthDeltaFrac3250,
            minProbeShapeQuality3250 = minProbeShapeQuality3250,
            minProbeSupport3250 = minProbeSupport3250
        )

    val hypotheses3250 =
        listOf(
            originalHypothesis3250,
            odGuidedHypothesis3250,
            oiGuidedHypothesis3250
        )

    // La pareja monocular original tiene prioridad.
    // Solamente si no es válida se busca una pareja corregida.
    val correctedHypothesis3250 =
        listOf(
            odGuidedHypothesis3250,
            oiGuidedHypothesis3250
        )
            .filter { it.valid3250 }
            .maxWithOrNull(
                compareBy<RadialHoleBilateralHypothesis3250> {
                    -safeFiniteAbs3250(it.widthDeltaFrac3250)
                }.thenBy {
                    it.score3250
                }.thenBy {
                    -safeFiniteAbs3250(it.dyDeltaPx3250)
                }
            )

    val selected3250 =
        originalHypothesis3250
            .takeIf { it.valid3250 }
            ?: correctedHypothesis3250

    val recommendationValid3250 =
        selected3250?.valid3250 == true

    return RadialHoleBilateralValidation3250(
        // "valid" califica la pareja completa seleccionada.
        valid3250 = recommendationValid3250,
        triggered3250 = triggered3250,
        vboxRefPx3250 = vboxRefPx3250,
        yTriggerPx3250 = yTriggerPx3250,
        yProbeTolerancePx3250 = yProbeTolerancePx3250,
        maxWidthDeltaFrac3250 = maxWidthDeltaFrac3250,
        originalOdDyFromPupilPx3250 = odDy3250,
        originalOiDyFromPupilPx3250 = oiDy3250,
        originalDyDeltaPx3250 = originalDyDeltaPx3250,
        originalDyDeltaFracVbox3250 = originalDyDeltaFrac3250,
        hypotheses3250 = hypotheses3250,
        selected3250 = selected3250,
        reason3250 = when {
            recommendationValid3250 &&
                    selected3250.mode3250 ==
                    "ORIGINAL_MONOCULAR_PAIR" ->
                "original_x_pair_compatible"

            recommendationValid3250 &&
                    selected3250.mode3250 ==
                    "OD_DY_PROJECTED_TO_OI" ->
                "oi_real_row_confirms_od_x"

            recommendationValid3250 &&
                    selected3250.mode3250 ==
                    "OI_DY_PROJECTED_TO_OD" ->
                "od_real_row_confirms_oi_x"

            else ->
                "no_cross_eye_x_compatible_pair"
        },
        originalOdProbe3250 = odAnchor3250,
        originalOiProbe3250 = oiAnchor3250
    )
}

private fun anchorProbe3250(
    selection3250: RadialHoleWidthSelection3250,
    probes3250: List<RadialHoleWidthRowProbe3250>
): RadialHoleWidthRowProbe3250? {
    if (probes3250.isEmpty()) return null

    val selectedY3250 =
        selection3250.candidate3250?.yPx3250

    if (selectedY3250 != null && selectedY3250.isFinite()) {
        val nearSelected3250 =
            probes3250
                .filter {
                    abs(it.yPx3250 - selectedY3250) <= 1.25f
                }
                .maxWithOrNull(probeComparator3250())

        if (nearSelected3250 != null) return nearSelected3250
    }

    return probes3250.maxWithOrNull(probeComparator3250())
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

/**
 * Proyecta un probe al ojo contrario.
 *
 * X se refleja y traslada entre centros pupilares:
 *
 *     xTarget = targetPupilX - (xSource - sourcePupilX)
 *
 * Y sólo se traslada para conservar dy respecto de la pupila. Las paredes
 * izquierda/derecha se intercambian después del espejo. Los índices y tracks
 * se invalidan porque pertenecen al ojo fuente y no son observaciones reales
 * del ojo rescatado.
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
        source3250 = "MIRRORED_${sourceProbe3250.eye3250}_TO_$targetEye3250",
        reason3250 = "rescued_from_strict_${sourceProbe3250.eye3250.lowercase()}_probe",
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
        rightWallFragmentCount3250 = 0
    )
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
        bilateralWidthDeltaFrac3250(
            widthA3250 = odProbe3250.widthPx3250,
            widthB3250 = oiProbe3250.widthPx3250
        )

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
            "ORIGINAL_MONOCULAR_PAIR" ->
                odProbe3250.strictValid3250 &&
                        oiProbe3250.strictValid3250

            "OD_DY_PROJECTED_TO_OI" ->
                odProbe3250.strictValid3250 &&
                        oiProbe3250.probeable3250

            "OI_DY_PROJECTED_TO_OD" ->
                oiProbe3250.strictValid3250 &&
                        odProbe3250.probeable3250

            "OD_MIRRORED_TO_OI_RESCUE" ->
                odProbe3250.strictValid3250 &&
                        oiProbe3250.probeable3250 &&
                        !oiProbe3250.strictValid3250

            "OI_MIRRORED_TO_OD_RESCUE" ->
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
                widthCompatible3250 &&
                (!requireDyCompatibility3250 ||
                        dyCompatible3250) &&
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

            !widthCompatible3250 ->
                "bilateral_x_width_incompatible"

            requireDyCompatibility3250 &&
                    !dyCompatible3250 ->
                "corrected_dy_from_pupil_incompatible"

            !shapeCompatible3250 ->
                "wall_shape_too_weak"

            !supportCompatible3250 ->
                "wall_support_too_weak"

            !odProbe3250.probeable3250 ||
                    !oiProbe3250.probeable3250 ->
                "row_not_probeable"

            else ->
                if (requireDyCompatibility3250) {
                    "corrected_real_cross_eye_row_found"
                } else {
                    "original_monocular_x_pair_valid"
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
            "passive=false " +
            "action=SELECT_ORIGINAL_ELSE_REAL_CROSS_EYE_ELSE_MIRRORED_SINGLE_EYE " +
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
