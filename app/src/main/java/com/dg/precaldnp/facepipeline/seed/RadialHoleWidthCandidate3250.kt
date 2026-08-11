package com.dg.precaldnp.facepipeline.seed

/*
 * Medidor operativo de HBOX interno para DNPxIA pipeline 3250.
 *
 * Reemplaza:
 * app/src/main/java/com/dg/precaldnp/facepipeline/seed/RadialHoleWidthCandidate3250.kt
 *
 * - FIRST/SECOND/THIRD/FOURTH son rango local; no identifican por sí solos el aro.
 * - Conserva rayZone, hitRank e identidad de polilínea/segmento.
 * - Cada límite X exige al menos 8 Y reales y altura física mínima.
 * - El serrucho local de una misma curva queda limitado físicamente a 0,3 mm.
 * - Una segunda trayectoria necesita al menos 1,0 mm para declararse otra pared.
 * - Recorre todas las Y del solapamiento entre los dos runs.
 * - Exige extremos bilaterales en exactamente la misma Y.
 * - Agrupa las distintas Y por la misma pareja física de runs.
 * - Entre parejas manda la continuidad vertical bilateral observada.
 * - Dentro de la pareja ganadora elige X Max.
 * - FIL y expectativa no reemplazan la identidad continua del arco.
 * - Valida contra HBOX esperado con px/mm previo e independiente.
 * - Valida XL y XR por separado contra el FIL colocado en X por un prior
 *   independiente; una pareja trasladada ya no pasa sólo por conservar ancho.
 * - Entrega px/mm y la Y observada de cada ojo para sembrar su FIL.
 *
 * Los nombres públicos que contienen Proposal3250 se conservan para no romper
 * las llamadas existentes del pipeline.
 */

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import androidx.core.graphics.createBitmap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * Guardas duras del medidor. No son defaults: ningún caller puede ampliar
 * estos límites mediante el input.
 */
private const val MAX_RELATIVE_TOLERANCE_FRAC3250 = 0.08f
private const val MAX_FIL_TOLERANCE_MM3250 = 0.50f
private const val MIN_VALID_DISTANCE_MM3250 = 1e-4f

private fun pxToMm3250(px3250: Float, pxPerMm3250: Float): Float =
    if (px3250.isFinite() && pxPerMm3250.isFinite() && pxPerMm3250 > 0.1f) {
        px3250 / pxPerMm3250
    } else {
        Float.NaN
    }

private fun mmToPx3250(mm3250: Float, pxPerMm3250: Float): Float =
    if (mm3250.isFinite() && pxPerMm3250.isFinite() && pxPerMm3250 > 0.1f) {
        mm3250 * pxPerMm3250
    } else {
        Float.NaN
    }

private fun cappedPositive3250(value3250: Float, hardMax3250: Float): Float =
    if (value3250.isFinite() && value3250 > 0f) {
        min(value3250, hardMax3250)
    } else {
        hardMax3250
    }

private fun floorMod3250(value3250: Int, modulus3250: Int): Int {
    if (modulus3250 <= 0) return 0
    val remainder3250 = value3250 % modulus3250
    return if (remainder3250 < 0) remainder3250 + modulus3250 else remainder3250
}

private fun effectiveWidthToleranceFrac3250(
    input3250: RadialHoleWidthInputProposal3250
): Float =
    min(
        cappedPositive3250(
            input3250.widthTolFrac3250,
            MAX_RELATIVE_TOLERANCE_FRAC3250
        ),
        cappedPositive3250(
            input3250.widthSearchTolFrac3250,
            MAX_RELATIVE_TOLERANCE_FRAC3250
        )
    )

private fun effectiveFilToleranceMm3250(
    input3250: RadialHoleWidthInputProposal3250
): Float =
    cappedPositive3250(
        input3250.filShapeTolMm3250,
        MAX_FIL_TOLERANCE_MM3250
    )

private fun effectiveCurveResidualMm3250(
    input3250: RadialHoleWidthInputProposal3250
): Float =
    cappedPositive3250(
        input3250.maxSameCurveResidualMm3250,
        MAX_FIL_TOLERANCE_MM3250
    )

private fun effectiveProjectionToleranceMm3250(
    input3250: RadialHoleWidthInputProposal3250
): Float =
    min(
        cappedPositive3250(
            input3250.expectedYTolMm3250,
            input3250.hboxInnerMm3250 * MAX_RELATIVE_TOLERANCE_FRAC3250
        ),
        input3250.hboxInnerMm3250 *
                cappedPositive3250(
                    input3250.maxProjectionFrac3250,
                    MAX_RELATIVE_TOLERANCE_FRAC3250
                )
    )

/** Contacto radial trazable recibido por este medidor. */
data class RadialHoleContactProposal3250(
    val x3250: Float,
    val y3250: Float,
    val thetaDeg3250: Float,
    val rPx3250: Float,
    val sourcePolyIndex3250: Int,
    val sourceSegIndex3250: Int,
    val orientation3250: String,
    val accepted3250: Boolean,
    val reason3250: String,

    /**
     * Clasificación radial original. No debe reconstruirse desde seedX:
     * LEFT / RIGHT / TOP / BOTTOM / DIAGONAL.
     */
    val rayZone3250: String = "UNKNOWN",

    /** 1=FIRST, 2=SECOND, 3+=capas posteriores. */
    val hitRank3250: Int = 1,

    /** Identidad exacta del rayo radial; -1 conserva compatibilidad legacy. */
    val rayIndex3250: Int = -1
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

    /**
     * Hipótesis multihit alcanzadas por los rayos. FIRST conserva su validación
     * legacy; las capas posteriores deben justificarse aquí mediante paredes y
     * compatibilidad con el FIL. Si está vacío se conserva el camino FIRST.
     */
    val radialContacts3250: List<RadialHoleContactProposal3250> = emptyList(),

    /** FIL físico de Precal en milímetros, usado sólo para elegir la capa. */
    val filPtsMm3250: List<PointF> = emptyList(),

    // Banda angular inicial para paredes izquierda/derecha del agujero.
    // 0° derecha, ±180° izquierda, respecto al sistema radial actual.
    val thetaHalfBandDeg3250: Float = 28f,

    // Conservado por compatibilidad: sólo agrupa continuidad vertical de runs.
    // NO autoriza diferencia de Y entre los extremos del ancho.
    @Deprecated("Sin autoridad: las dos paredes se miden en la misma fila")
    val pairMaxYDiffPx3250: Float = 12f,

    // Tolerancia contra Y esperada del HBOX del FIL.
    @Deprecated("Sin autoridad: usar expectedYTolMm3250")
    val expectedYTolPx3250: Float = 14f,

    // Tolerancia de aceptación contra HBOX esperado.
    val widthTolFrac3250: Float = 0.08f,

    // El universo de búsqueda nunca puede ser más amplio que la aceptación.
    val widthSearchTolFrac3250: Float = 0.08f,

    // Una intersección aislada no alcanza para declarar una pared. Alrededor
    // del X elegido deben existir puntos reales del mismo run en varias Y.
    // La tolerancia X y la altura mínima se escalan con el HBOX esperado.
    val wallSameXTolHboxFrac3250: Float = 0.015f,
    val minWallYSpanHboxFrac3250: Float = 0.07f,
    val minWallDistinctYRows3250: Int = 8,
    val minWallYCoverage3250: Float = 0.55f,

    val minSupport3250: Float = 0.35f,
    val minConfidence3250: Float = 0.55f,

    // Defensa contra zigzag. Se agregan al final para conservar compatibilidad
    // con llamadas posicionales existentes al constructor.
    // - la rama debe contener el sourceSeg del ancla;
    // - no puede recorrer reiteradamente las mismas filas;
    // - su X por fila debe ajustarse a una pared suave, sin serrucho.
    val wallAnchorSegTolerance3250: Int = 2,
    val maxWallYPathRatio3250: Float = 1.08f,
    val maxWallYDirectionChanges3250: Int = 1,
    val maxWallRowMultiplicity3250: Float = 1.08f,
    @Deprecated("Sin autoridad: usar maxWallAbruptJumpMm3250")
    val maxWallRowJumpXPx3250: Float = 2.75f,
    @Deprecated("Sin autoridad: usar maxWallLineRmsMm3250")
    val maxWallLineRmsPx3250: Float = 1.75f,
    val minWallShapeQuality3250: Float = 0.35f,

    // Contrato HBOX indexado:
    // - una frontera X necesita al menos dos Y reales de soporte;
    // - una misma curva no puede apartarse mas de 0,3 mm de su continuacion;
    // - 1,0 mm es el minimo para declarar otra pared, nunca tolerancia de pegado;
    // - la comprobacion final del ancho usa widthTolFrac3250.
    val minBoundaryDistinctYContacts3250: Int = 2,
    @Deprecated(
        message = "Compatibilidad de constructor; no autoriza pegamento",
        replaceWith = ReplaceWith("maxSameCurveResidualMm3250")
    )
    val maxBoundarySerrationMm3250: Float = 0.30f,

    /** Compatibilidad mínima de forma cuando el FIL y multihit están disponibles. */
    val minFilShapeCoverage3250: Float = 0.30f,
    val minFilShapeSectors3250: Int = 4,
    val filShapeTolMm3250: Float = 0.50f,

    // Nuevos campos al final para conservar las llamadas posicionales previas.
    val maxSameCurveResidualMm3250: Float = 0.30f,
    val minDistinctWallSeparationMm3250: Float = 1.00f,

    /** Desvío Y máximo respecto del HBOX proyectado, como fracción del HBOX. */
    val maxProjectionFrac3250: Float = 0.08f,

    /**
     * Expansión espacial adicional alrededor del arco realmente observado,
     * expresada como fracción del HBOX esperado, no del número de vértices de
     * la polilínea fuente.
     */
    val maxSourcePolySweepFrac3250: Float = 0.08f,

    // Toda autoridad geométrica nueva se expresa en mm. Las coordenadas y el
    // raster continúan en px; la comparación siempre usa pxPerMmGuess3250.
    val expectedYTolMm3250: Float = 3.00f,
    val maxWallAbruptJumpMm3250: Float = 0.50f,
    val maxWallLineRmsMm3250: Float = 0.30f,
    val maxRadialContactGapMm3250: Float = 6.00f,
    val closedPolylineEndpointTolMm3250: Float = 0.60f,
    val sameGeometryDedupMm3250: Float = 0.10f,

    /**
     * Centro X independiente del FIL ya colocado por el prior del pipeline.
     * Debe recibir `correctedAnchor.x`; nunca se reconstruye desde las paredes
     * candidatas porque eso haría invariante la validación a traslaciones X.
     */
    val filCenterXPx3250: Float = Float.NaN
)

/**
 * Fila observable exportada para validación cruzada OD/OI.
 *
 * dyFromPupilPx3250 usa la convención:
 *   positivo = la fila está por arriba de la pupila;
 *   cero     = misma altura;
 *   negativo = por debajo.
 *
 * strictValid3250 permite que la fila gane de forma monocular.
 * probeable3250 conserva evidencia moderada para que el pipeline pregunte
 * qué ocurre en el ojo contrario a la misma altura relativa a pupila.
 */
data class RadialHoleWidthRowProbe3250(
    val eye3250: String,
    val yPx3250: Float,
    val dyFromPupilPx3250: Float,

    // Nombres legacy de API. En el camino RADIAL_INDEXED_BOUNDARY representan
    // los dos límites X de apertura del HBOX, no una caja interna reconstruida.
    val leftInnerWallX3250: Float,
    val rightInnerWallX3250: Float,
    val widthPx3250: Float,
    val centerX3250: Float,
    val pxPerMmFromWidth3250: Float,
    val widthErrFrac3250: Float,

    val leftColumnShapeQuality3250: Float,
    val rightColumnShapeQuality3250: Float,
    val wallShapeQuality3250: Float,
    val leftColumnCoverage3250: Float,
    val rightColumnCoverage3250: Float,
    val support3250: Float,

    val strictValid3250: Boolean,
    val probeable3250: Boolean,

    val seedX3250: Float,
    val leftSourcePolyIndex3250: Int,
    val rightSourcePolyIndex3250: Int,
    val leftSourceSegIndex3250: Int,
    val rightSourceSegIndex3250: Int,

    val source3250: String,
    val reason3250: String,

    // Identidad de las paredes que originaron esta fila. FIRST/SECOND puede
    // cambiar localmente sin cambiar estos IDs.
    val leftWallTrackId3250: Int = -1,
    val rightWallTrackId3250: Int = -1,
    val leftWallYMin3250: Float = Float.NaN,
    val leftWallYMax3250: Float = Float.NaN,
    val rightWallYMin3250: Float = Float.NaN,
    val rightWallYMax3250: Float = Float.NaN,
    val leftEndpointInterpolated3250: Boolean = false,
    val rightEndpointInterpolated3250: Boolean = false,
    val leftWallObservedRows3250: Int = 0,
    val rightWallObservedRows3250: Int = 0,
    val leftWallFragmentCount3250: Int = 1,
    val rightWallFragmentCount3250: Int = 1,
    val leftHasDistinctOuterCompanion3250: Boolean = false,
    val rightHasDistinctOuterCompanion3250: Boolean = false,
    val leftClassifiedExterior3250: Boolean = false,
    val rightClassifiedExterior3250: Boolean = false
)

/** Candidato de ancho del agujero interno. */
data class RadialHoleWidthCandidate3250(
    val valid3250: Boolean,
    val eye3250: String,

    val yPx3250: Float,
    // Nombres legacy de API; en el camino activo son XL/XR del HBOX observado.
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
    val rightColumnPtsForDebug3250: List<PointF> = emptyList(),

    // Auditoría geométrica de la pared elegida. Se agregan al final para
    // conservar compatibilidad con constructores posicionales existentes.
    val leftColumnShapeQuality3250: Float = 0f,
    val rightColumnShapeQuality3250: Float = 0f,
    val leftColumnYPathRatio3250: Float = Float.NaN,
    val rightColumnYPathRatio3250: Float = Float.NaN,
    val leftColumnYDirectionChanges3250: Int = 0,
    val rightColumnYDirectionChanges3250: Int = 0,
    val leftColumnRowMultiplicity3250: Float = Float.NaN,
    val rightColumnRowMultiplicity3250: Float = Float.NaN,
    val leftColumnMaxRowJumpXPx3250: Float = Float.NaN,
    val rightColumnMaxRowJumpXPx3250: Float = Float.NaN,
    val leftColumnLineRmsPx3250: Float = Float.NaN,
    val rightColumnLineRmsPx3250: Float = Float.NaN,
    val observedMedianWidthPx3250: Float = Float.NaN,
    val widthFromMedianErrPx3250: Float = Float.NaN,

    // Todas las filas consultables que produjo este universo/seed.
    // Incluye filas strict y filas probeable moderadas.
    val rowProbes3250: List<RadialHoleWidthRowProbe3250> = emptyList(),

    // Trazabilidad y compatibilidad de la capa radial con el FIL físico.
    val leftHitRank3250: Int = 1,
    val rightHitRank3250: Int = 1,
    val skippedHits3250: Int = 0,
    val filShapeAvailable3250: Boolean = false,
    val filShapeCompatible3250: Boolean = true,
    val filShapeScore3250: Float = 0f,
    val filShapeCoverage3250: Float = 0f,
    val filShapeMatchedSectors3250: Int = 0,
    val filShapeMedianResidualPx3250: Float = Float.NaN,

    // Pistas de pared que sostienen la fila elegida.
    val leftWallTrackId3250: Int = -1,
    val rightWallTrackId3250: Int = -1,
    val leftEndpointInterpolated3250: Boolean = false,
    val rightEndpointInterpolated3250: Boolean = false,
    val leftWallFragmentCount3250: Int = 1,
    val rightWallFragmentCount3250: Int = 1,

    // Clasificación relativa entre trayectorias paralelas del mismo lateral.
    // Una pared interior puede tener una compañera exterior a >= 1,0 mm.
    val leftHasDistinctOuterCompanion3250: Boolean = false,
    val rightHasDistinctOuterCompanion3250: Boolean = false,
    val leftClassifiedExterior3250: Boolean = false,
    val rightClassifiedExterior3250: Boolean = false,

    // Gate absoluto de X contra el FIL colocado independientemente.
    val filXAvailable3250: Boolean = false,
    val filXCompatible3250: Boolean = false,
    val expectedFilLeftXPx3250: Float = Float.NaN,
    val expectedFilRightXPx3250: Float = Float.NaN,
    val leftFilXResidualPx3250: Float = Float.NaN,
    val rightFilXResidualPx3250: Float = Float.NaN,
    val centerFilXResidualPx3250: Float = Float.NaN
)

data class RadialHoleWidthSelection3250(
    val candidate3250: RadialHoleWidthCandidate3250?,
    val candidates3250: List<RadialHoleWidthCandidate3250>,
    val pxPerMm3250: Float,
    val valid3250: Boolean,
    val selectedForMetrics3250: Boolean = valid3250,
    val reason3250: String,

    // El pipeline usa esta lista para la pregunta cruzada:
    // "OD encontró dy=+10; ¿qué evidencia existe en OI en dy=+10?"
    val rowProbes3250: List<RadialHoleWidthRowProbe3250> = emptyList(),
    val buildReason3250: String = "unknown"
)

private data class RadialBoundaryPairKey3250(
    val leftWallTrackId3250: Int,
    val rightWallTrackId3250: Int,
    val leftRunTopBits3250: Int,
    val leftRunBottomBits3250: Int,
    val rightRunTopBits3250: Int,
    val rightRunBottomBits3250: Int
)

private fun radialBoundaryPairKey3250(
    candidate3250: RadialHoleWidthCandidate3250
): RadialBoundaryPairKey3250 =
    RadialBoundaryPairKey3250(
        leftWallTrackId3250 = candidate3250.leftWallTrackId3250,
        rightWallTrackId3250 = candidate3250.rightWallTrackId3250,
        leftRunTopBits3250 = candidate3250.leftRunTop3250.toBits(),
        leftRunBottomBits3250 = candidate3250.leftRunBottom3250.toBits(),
        rightRunTopBits3250 = candidate3250.rightRunTop3250.toBits(),
        rightRunBottomBits3250 = candidate3250.rightRunBottom3250.toBits()
    )

private fun finiteForMax3250(value3250: Float): Float =
    if (value3250.isFinite()) value3250 else Float.NEGATIVE_INFINITY

fun selectRadialHoleWidthCandidate3250(
    input3250: RadialHoleWidthInputProposal3250
): RadialHoleWidthSelection3250 {
    val pack3250 =
        buildRadialHoleWidthCandidatePack3250(input3250)

    val candidates3250 =
        pack3250.candidates3250

    /*
     * El PX estimado ya fue aplicado al construir cada candidato.
     * Un candidato incongruente queda valid3250=false y no puede competir
     * por continuidad, forma, cobertura ni XMAX.
     */
    val selectableCandidates3250 =
        candidates3250.filter { it.valid3250 }

    /*
     * Una fila Y no es la identidad del arco.
     *
     * Todas las horizontales producidas por los mismos runs izquierdo/derecho
     * pertenecen a una sola pareja física. Primero se elige esa pareja por su
     * continuidad bilateral observada. Un reflejo corto no puede reemplazarla
     * sólo porque en una Y puntual pasó a ser FIRST o coincidió con el guess.
     */
    val candidatePairs3250 =
        selectableCandidates3250
            .groupBy(::radialBoundaryPairKey3250)
            .values
            .toList()

    val bestPair3250 =
        candidatePairs3250.maxWithOrNull(
            compareBy<List<RadialHoleWidthCandidate3250>> { pair3250 ->
                pair3250.maxOfOrNull { candidate3250 ->
                    finiteForMax3250(
                        candidate3250.searchYMax3250 -
                                candidate3250.searchYMin3250
                    )
                } ?: Float.NEGATIVE_INFINITY
            }
                .thenBy { pair3250 ->
                    pair3250.maxOfOrNull { candidate3250 ->
                        min(
                            finiteForMax3250(candidate3250.leftColumnYSpanPx3250),
                            finiteForMax3250(candidate3250.rightColumnYSpanPx3250)
                        )
                    } ?: Float.NEGATIVE_INFINITY
                }
                .thenBy { pair3250 ->
                    pair3250.maxOfOrNull { candidate3250 ->
                        min(
                            candidate3250.leftColumnDistinctYRows3250,
                            candidate3250.rightColumnDistinctYRows3250
                        )
                    } ?: 0
                }
                .thenBy { pair3250 ->
                    pair3250.maxOfOrNull { candidate3250 ->
                        min(
                            finiteForMax3250(candidate3250.leftColumnCoverage3250),
                            finiteForMax3250(candidate3250.rightColumnCoverage3250)
                        )
                    } ?: Float.NEGATIVE_INFINITY
                }
                .thenBy { pair3250 ->
                    pair3250.any { candidate3250 ->
                        candidate3250.leftHasDistinctOuterCompanion3250 &&
                                candidate3250.rightHasDistinctOuterCompanion3250
                    }
                }
                .thenBy { pair3250 ->
                    pair3250.maxOfOrNull { candidate3250 ->
                        (if (candidate3250.leftHasDistinctOuterCompanion3250) 1 else 0) +
                                (if (candidate3250.rightHasDistinctOuterCompanion3250) 1 else 0)
                    } ?: 0
                }
                .thenBy { pair3250 ->
                    pair3250.any { candidate3250 ->
                        !candidate3250.leftClassifiedExterior3250 &&
                                !candidate3250.rightClassifiedExterior3250
                    }
                }
                .thenBy { pair3250 ->
                    -(
                            pair3250.minOfOrNull { candidate3250 ->
                                (if (candidate3250.leftClassifiedExterior3250) 1 else 0) +
                                        (if (candidate3250.rightClassifiedExterior3250) 1 else 0)
                            } ?: 2
                            )
                }
                .thenBy { pair3250 ->
                    -(
                            pair3250.minOfOrNull {
                                safeAbsForSort3250(it.widthErrFrac3250)
                            } ?: Float.POSITIVE_INFINITY
                            )
                }
        )

    val best3250 =
        bestPair3250
            ?.maxWithOrNull(
                compareBy<RadialHoleWidthCandidate3250> { it.widthPx3250 }
                    .thenBy {
                        min(
                            it.leftColumnShapeQuality3250,
                            it.rightColumnShapeQuality3250
                        )
                    }
                    .thenBy { it.confidence3250 }
                    .thenBy { it.bilateralSupport3250 }
                    .thenBy { -safeAbsForSort3250(it.widthErrFrac3250) }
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
            best3250 == null && pack3250.rowProbes3250.isNotEmpty() ->
                "no_strict_candidate_but_cross_eye_probes_available"

            best3250 == null ->
                "no_radial_hole_width_candidate"

            !pxmm3250.isFinite() || pxmm3250 <= 0.1f ->
                "bad_radial_hole_width_pxmm"

            valid3250 ->
                "ok_radial_hole_width_candidate_selected"

            else ->
                best3250.reason3250
        },
        rowProbes3250 = pack3250.rowProbes3250,
        buildReason3250 = pack3250.buildReason3250
    )
}


private data class RadialHoleWidthCandidatePack3250(
    val candidates3250: List<RadialHoleWidthCandidate3250>,
    val rowProbes3250: List<RadialHoleWidthRowProbe3250>,
    val buildReason3250: String
)

private fun buildRadialHoleWidthCandidatePack3250(
    input3250: RadialHoleWidthInputProposal3250
): RadialHoleWidthCandidatePack3250 {
    if (!basicInputOk3250(input3250)) {
        return RadialHoleWidthCandidatePack3250(
            candidates3250 = emptyList(),
            rowProbes3250 = emptyList(),
            buildReason3250 = "invalid_basic_input"
        )
    }

    return buildRadialIndexedBoundaryCandidatePack3250(input3250)
}

private fun mergeRadialHoleWidthRowProbes3250(
    probes3250: List<RadialHoleWidthRowProbe3250>
): List<RadialHoleWidthRowProbe3250> {
    if (probes3250.isEmpty()) return emptyList()

    return probes3250
        .filter { probe3250 ->
            probe3250.yPx3250.isFinite() &&
                    probe3250.dyFromPupilPx3250.isFinite() &&
                    probe3250.leftInnerWallX3250.isFinite() &&
                    probe3250.rightInnerWallX3250.isFinite() &&
                    probe3250.widthPx3250.isFinite() &&
                    probe3250.widthPx3250 > 0f
        }
        .groupBy { probe3250 ->
            listOf(
                probe3250.yPx3250.roundToInt(),
                probe3250.leftInnerWallX3250.roundToInt(),
                probe3250.rightInnerWallX3250.roundToInt(),
                probe3250.leftWallTrackId3250,
                probe3250.rightWallTrackId3250
            )
        }
        .values
        .mapNotNull { sameGeometry3250 ->
            sameGeometry3250.maxWithOrNull(
                compareBy<RadialHoleWidthRowProbe3250> { it.strictValid3250 }
                    .thenBy { it.probeable3250 }
                    .thenBy { it.wallShapeQuality3250 }
                    .thenBy { it.support3250 }
                    .thenBy { -safeAbsForSort3250(it.widthErrFrac3250) }
            )
        }
        .sortedWith(
            compareByDescending<RadialHoleWidthRowProbe3250> {
                it.strictValid3250
            }
                .thenByDescending {
                    min(
                        it.leftWallObservedRows3250,
                        it.rightWallObservedRows3250
                    )
                }
                .thenByDescending { it.wallShapeQuality3250 }
                .thenBy { safeAbsForSort3250(it.widthErrFrac3250) }
                .thenBy { it.dyFromPupilPx3250 }
        )
        .take(320)
}

private data class DensePoint3250(
    val p3250: PointF,
    val sourcePolyIndex3250: Int,
    val sourceSegIndex3250: Int,
    val side3250: Int,
    val sourcePointCount3250: Int = -1
)

private data class DenseWallFragmentTrace3250(
    val fragmentTrackId3250: Int,
    val sourcePolyIndex3250: Int,
    val sourceSegMin3250: Int,
    val sourceSegMax3250: Int,
    val yMin3250: Float,
    val yMax3250: Float,
    val observedRayCount3250: Int,
    // Un corte por excursión X es una frontera física irreversible. No es un
    // hueco de observación y glueDenseWallTracks3250 no puede atravesarlo.
    val cutBeforeByXExcursion3250: Boolean = false,
    val cutAfterByXExcursion3250: Boolean = false
)

private data class DenseWallValidatedJoin3250(
    val upperFragmentTrackId3250: Int,
    val lowerFragmentTrackId3250: Int,
    val yFrom3250: Float,
    val yTo3250: Float,
    val residualPx3250: Float
)

private data class DenseWallRun3250(
    val side3250: Int,
    val sourcePolyIndex3250: Int,
    val contacts3250: List<RadialHoleContactProposal3250>,
    val points3250: List<DensePoint3250>,
    val joinedCount3250: Int,
    val trackId3250: Int = -1,
    val fragmentCount3250: Int = 1,
    val fragments3250: List<DenseWallFragmentTrace3250> = emptyList(),
    val validatedJoins3250: List<DenseWallValidatedJoin3250> = emptyList(),
    val decisionPxPerMm3250: Float,
    val sameGeometryDedupMm3250: Float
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

private data class DenseWallRowSample3250(
    val yRow3250: Int,
    val xMedian3250: Float
)

private data class DenseWallXSector3250(
    val points3250: List<DensePoint3250>,
    val cutBeforeByXExcursion3250: Boolean,
    val cutAfterByXExcursion3250: Boolean
)

private data class IndexedBoundarySupport3250(
    val run3250: DenseWallRun3250,
    val boundaryX3250: Float,
    val xToleranceMm3250: Float,
    val boundarySupportPts3250: List<DensePoint3250>,
    val distinctYRows3250: Int,
    val ySpanPx3250: Float,
    val coverage3250: Float,
    val maxProjectionGapMm3250: Float,
    val hasDistinctOuterCompanion3250: Boolean = false,
    val classifiedExterior3250: Boolean = false
) {
    val yMin3250: Float
        get() = boundarySupportPts3250.minOfOrNull { it.p3250.y } ?: Float.NaN

    val yMax3250: Float
        get() = boundarySupportPts3250.maxOfOrNull { it.p3250.y } ?: Float.NaN
}

private data class IndexedSameYLine3250(
    val y3250: Float,
    val leftPoint3250: DensePoint3250,
    val rightPoint3250: DensePoint3250,
    val leftBoundary3250: IndexedBoundarySupport3250,
    val rightBoundary3250: IndexedBoundarySupport3250,
    val foundFromLeft3250: Boolean,
    val foundFromRight3250: Boolean,
    val leftInterpolated3250: Boolean,
    val rightInterpolated3250: Boolean
) {
    val widthPx3250: Float
        get() = rightPoint3250.p3250.x - leftPoint3250.p3250.x
}

private fun activeRadialContacts3250(
    input3250: RadialHoleWidthInputProposal3250
): List<RadialHoleContactProposal3250> =
    (input3250.firstContacts3250 + input3250.radialContacts3250)
        .distinctBy { contact3250 ->
            listOf(
                contact3250.sourcePolyIndex3250,
                contact3250.sourceSegIndex3250,
                contact3250.rayIndex3250,
                contact3250.hitRank3250,
                contact3250.rayZone3250,
                contact3250.x3250.toBits(),
                contact3250.y3250.toBits()
            )
        }

/**
 * FIRST ya llega juzgado por la continuidad radial legacy.
 *
 * Las capas posteriores llegan deliberadamente como hipótesis sin autoridad:
 * accepted=false no significa "descartada", sino "todavía no justificada".
 * Este archivo debe permitirles competir y exigir después paredes + FIL.
 */
private fun radialHypothesisEligible3250(
    contact3250: RadialHoleContactProposal3250
): Boolean =
    contact3250.accepted3250 ||
            contact3250.hitRank3250 > 1

private fun eligibleRadialContacts3250(
    input3250: RadialHoleWidthInputProposal3250
): List<RadialHoleContactProposal3250> =
    activeRadialContacts3250(input3250)
        .filter(::radialHypothesisEligible3250)

private data class FilShapeAudit3250(
    val available3250: Boolean,
    val compatible3250: Boolean,
    val score3250: Float,
    val coverage3250: Float,
    val matchedSectors3250: Int,
    val medianResidualPx3250: Float
)

private data class FilHBoxXExpectation3250(
    val available3250: Boolean,
    val leftXPx3250: Float,
    val rightXPx3250: Float
)

/**
 * Interseca el FIL físico con la fila HBOX (`filAxisToHboxDyMm3250`) y lleva
 * esos dos X a ROI usando un centro X independiente del candidato radial.
 */
private fun expectedFilHBoxX3250(
    input3250: RadialHoleWidthInputProposal3250
): FilHBoxXExpectation3250 {
    val fil3250 = input3250.filPtsMm3250
        .filter { it.x.isFinite() && it.y.isFinite() }
    if (
        fil3250.size < 3 ||
        !input3250.filCenterXPx3250.isFinite() ||
        !input3250.filAxisToHboxDyMm3250.isFinite() ||
        !input3250.pxPerMmGuess3250.isFinite() ||
        input3250.pxPerMmGuess3250 <= 0.1f
    ) {
        return FilHBoxXExpectation3250(false, Float.NaN, Float.NaN)
    }

    val targetYMm3250 = input3250.filAxisToHboxDyMm3250
    val intersectionsMm3250 = ArrayList<Float>()
    for (i3250 in fil3250.indices) {
        val a3250 = fil3250[i3250]
        val b3250 = fil3250[(i3250 + 1) % fil3250.size]
        val da3250 = a3250.y - targetYMm3250
        val db3250 = b3250.y - targetYMm3250
        if (da3250 == 0f) intersectionsMm3250 += a3250.x
        if (da3250 * db3250 > 0f || a3250.y == b3250.y) continue
        val t3250 =
            ((targetYMm3250 - a3250.y) / (b3250.y - a3250.y))
                .coerceIn(0f, 1f)
        intersectionsMm3250 += a3250.x + (b3250.x - a3250.x) * t3250
    }

    val uniqueMm3250 = intersectionsMm3250
        .filter { it.isFinite() }
        .sorted()
        .fold(ArrayList<Float>()) { out3250, x3250 ->
            if (out3250.isEmpty() || abs(out3250.last() - x3250) > 0.01f) {
                out3250 += x3250
            }
            out3250
        }
    if (uniqueMm3250.size < 2) {
        return FilHBoxXExpectation3250(false, Float.NaN, Float.NaN)
    }

    return FilHBoxXExpectation3250(
        available3250 = true,
        leftXPx3250 =
            input3250.filCenterXPx3250 +
                    uniqueMm3250.first() * input3250.pxPerMmGuess3250,
        rightXPx3250 =
            input3250.filCenterXPx3250 +
                    uniqueMm3250.last() * input3250.pxPerMmGuess3250
    )
}

private fun auditFilShapeForCandidate3250(
    input3250: RadialHoleWidthInputProposal3250,
    centerX3250: Float,
    hboxY3250: Float,
    pxPerMm3250: Float
): FilShapeAudit3250 {
    val fil3250 =
        input3250.filPtsMm3250.filter {
            it.x.isFinite() && it.y.isFinite()
        }

    val contacts3250 =
        eligibleRadialContacts3250(input3250)
            .filter {
                it.x3250.isFinite() &&
                        it.y3250.isFinite() &&
                        it.hitRank3250 >= 1
            }

    val available3250 =
        fil3250.size >= 16 &&
                contacts3250.size >= 12 &&
                centerX3250.isFinite() &&
                hboxY3250.isFinite() &&
                pxPerMm3250.isFinite() &&
                pxPerMm3250 > 0.1f &&
                input3250.filAxisToHboxDyMm3250.isFinite()

    if (!available3250) {
        return FilShapeAudit3250(
            available3250 = false,
            compatible3250 = true,
            score3250 = 0f,
            coverage3250 = 0f,
            matchedSectors3250 = 0,
            medianResidualPx3250 = Float.NaN
        )
    }

    val maxSamples3250 = 96
    val stride3250 =
        max(1, ceil(fil3250.size.toFloat() / maxSamples3250).toInt())

    val sampledFil3250 =
        fil3250.filterIndexed { index3250, _ ->
            index3250 % stride3250 == 0
        }

    val toleranceMm3250 = effectiveFilToleranceMm3250(input3250)

    val sectorCount3250 = 12
    val matchedSectorFlags3250 = BooleanArray(sectorCount3250)
    val residuals3250 = ArrayList<Float>(sampledFil3250.size)
    var matched3250 = 0

    sampledFil3250.forEachIndexed { sampleIndex3250, pMm3250 ->
        val expectedX3250 =
            centerX3250 + pMm3250.x * pxPerMm3250

        val expectedY3250 =
            hboxY3250 -
                    (
                            pMm3250.y -
                                    input3250.filAxisToHboxDyMm3250
                            ) *
                    pxPerMm3250

        var bestDistSq3250 = Float.POSITIVE_INFINITY

        for (contact3250 in contacts3250) {
            val dx3250 = expectedX3250 - contact3250.x3250
            val dy3250 = expectedY3250 - contact3250.y3250
            val distSq3250 = dx3250 * dx3250 + dy3250 * dy3250

            if (distSq3250 < bestDistSq3250) {
                bestDistSq3250 = distSq3250
            }
        }

        val residual3250 =
            if (bestDistSq3250.isFinite()) {
                kotlin.math.sqrt(bestDistSq3250)
            } else {
                Float.POSITIVE_INFINITY
            }

        if (residual3250.isFinite()) {
            residuals3250 += residual3250
        }

        if (pxToMm3250(residual3250, pxPerMm3250) <= toleranceMm3250) {
            matched3250++
            val sector3250 =
                (
                        sampleIndex3250 * sectorCount3250 /
                                max(1, sampledFil3250.size)
                        ).coerceIn(0, sectorCount3250 - 1)
            matchedSectorFlags3250[sector3250] = true
        }
    }

    val coverage3250 =
        matched3250.toFloat() /
                max(1, sampledFil3250.size).toFloat()

    val matchedSectors3250 =
        matchedSectorFlags3250.count { it }

    val medianResidualPx3250 =
        medianFloat3250(residuals3250)
    val medianResidualMm3250 =
        pxToMm3250(medianResidualPx3250, pxPerMm3250)

    val residualScore3250 =
        if (medianResidualMm3250.isFinite()) {
            (
                    1f -
                            medianResidualMm3250 /
                            (toleranceMm3250 * 2f)
                    ).coerceIn(0f, 1f)
        } else {
            0f
        }

    val sectorScore3250 =
        matchedSectors3250.toFloat() /
                sectorCount3250.toFloat()

    val score3250 =
        (
                coverage3250 * 0.60f +
                        sectorScore3250 * 0.25f +
                        residualScore3250 * 0.15f
                ).coerceIn(0f, 1f)

    val compatible3250 =
        coverage3250 >= input3250.minFilShapeCoverage3250 &&
                matchedSectors3250 >= input3250.minFilShapeSectors3250 &&
                medianResidualMm3250.isFinite() &&
                medianResidualMm3250 <= toleranceMm3250

    return FilShapeAudit3250(
        available3250 = true,
        compatible3250 = compatible3250,
        score3250 = score3250,
        coverage3250 = coverage3250,
        matchedSectors3250 = matchedSectors3250,
        medianResidualPx3250 = medianResidualPx3250
    )
}

/**
 * Contrato operativo HBOX:
 *
 * 1. Conserva rayZone LEFT/RIGHT producido por radial.
 * 2. Conserva sourcePolyIndex/sourceSegIndex y construye runs por contorno.
 * 3. Obtiene el límite de apertura de cada run, sostenido por >= 2 Y.
 * 4. Empareja runs y recorre todas las Y de su solapamiento vertical.
 * 5. Interpola sólo dentro de un fragmento o una unión de curva certificada.
 * 6. Acepta exclusivamente extremos con exactamente la misma Y.
 * 7. Elige la pareja por continuidad bilateral y luego su X Max válido.
 * 8. Limita la fila al HBOX proyectado con desvío máximo de 8%.
 * 9. Valida ese ancho contra HBOX * pxPerMmGuess independiente.
 *
 * No reconstruye LEFT/RIGHT desde seedX.
 */
private fun buildRadialIndexedBoundaryCandidatePack3250(
    input3250: RadialHoleWidthInputProposal3250
): RadialHoleWidthCandidatePack3250 {
    val expectedWidthPx3250 = expectedWidthPx3250(input3250)
    if (
        !expectedWidthPx3250.isFinite() ||
        pxToMm3250(expectedWidthPx3250, input3250.pxPerMmGuess3250) <=
        MIN_VALID_DISTANCE_MM3250
    ) {
        return RadialHoleWidthCandidatePack3250(
            candidates3250 = emptyList(),
            rowProbes3250 = emptyList(),
            buildReason3250 = "invalid_expected_width"
        )
    }

    val expectedY3250 = expectedHboxYPx3250(input3250)
    val projectionToleranceMm3250 =
        effectiveProjectionToleranceMm3250(input3250)
    val projectionTolerancePx3250 =
        mmToPx3250(projectionToleranceMm3250, input3250.pxPerMmGuess3250)
    if (
        !expectedY3250.isFinite() ||
        !projectionTolerancePx3250.isFinite() ||
        projectionTolerancePx3250 <= 0f
    ) {
        return RadialHoleWidthCandidatePack3250(
            candidates3250 = emptyList(),
            rowProbes3250 = emptyList(),
            buildReason3250 = "invalid_hbox_projection"
        )
    }

    val radialAccepted3250 =
        eligibleRadialContacts3250(input3250).filter { contact3250 ->
            contact3250.x3250.isFinite() &&
                    contact3250.y3250.isFinite() &&
                    contact3250.sourcePolyIndex3250 >= 0 &&
                    contact3250.sourceSegIndex3250 >= 0 &&
                    contact3250.orientation3250 in
                    setOf("VERTICAL", "DIAGONAL") &&
                    contact3250.rayZone3250 in setOf("LEFT", "RIGHT")
        }

    val leftContacts3250 =
        radialAccepted3250.filter { it.rayZone3250 == "LEFT" }

    val rightContacts3250 =
        radialAccepted3250.filter { it.rayZone3250 == "RIGHT" }

    if (
        leftContacts3250.size < input3250.minBoundaryDistinctYContacts3250 ||
        rightContacts3250.size < input3250.minBoundaryDistinctYContacts3250
    ) {
        return RadialHoleWidthCandidatePack3250(
            candidates3250 = emptyList(),
            rowProbes3250 = emptyList(),
            buildReason3250 = "insufficient_left_or_right_contacts"
        )
    }

    val sourceByIndex3250 =
        input3250.sourcePolysFull3250.associateBy { it.sourcePolyIndex3250 }

    val leftRunFragments3250 =
        buildDenseRunsFromContacts3250(
            contacts3250 = leftContacts3250,
            side3250 = -1,
            sourceByIndex3250 = sourceByIndex3250,
            maxSweepFrac3250 = input3250.maxSourcePolySweepFrac3250,
            expectedWidthPx3250 = expectedWidthPx3250,
            input3250 = input3250
        )

    val rightRunFragments3250 =
        buildDenseRunsFromContacts3250(
            contacts3250 = rightContacts3250,
            side3250 = +1,
            sourceByIndex3250 = sourceByIndex3250,
            maxSweepFrac3250 = input3250.maxSourcePolySweepFrac3250,
            expectedWidthPx3250 = expectedWidthPx3250,
            input3250 = input3250
        )

    /*
     * Los impactos radiales pueden cortar una misma pared en varios runs.
     * Antes de medir se unen sólo los fragmentos cuya trayectoria X(Y)
     * precedente/antecedente continúa con residuo físico <= 0,3 mm.
     * Dos curvas próximas o paralelas permanecen separadas.
     */
    val leftRuns3250 =
        glueDenseWallTracks3250(
            fragments3250 = leftRunFragments3250,
            input3250 = input3250
        )

    val rightRuns3250 =
        glueDenseWallTracks3250(
            fragments3250 = rightRunFragments3250,
            input3250 = input3250
        )

    val rawLeftBoundaries3250 =
        leftRuns3250.mapNotNull { run3250 ->
            indexedBoundarySupport3250(
                run3250 = run3250,
                side3250 = -1,
                input3250 = input3250
            )
        }

    val rawRightBoundaries3250 =
        rightRuns3250.mapNotNull { run3250 ->
            indexedBoundarySupport3250(
                run3250 = run3250,
                side3250 = +1,
                input3250 = input3250
            )
        }

    val leftBoundaries3250 =
        classifyDistinctParallelWalls3250(
            boundaries3250 = rawLeftBoundaries3250,
            side3250 = -1,
            input3250 = input3250
        )

    val rightBoundaries3250 =
        classifyDistinctParallelWalls3250(
            boundaries3250 = rawRightBoundaries3250,
            side3250 = +1,
            input3250 = input3250
        )

    if (leftBoundaries3250.isEmpty() || rightBoundaries3250.isEmpty()) {
        return RadialHoleWidthCandidatePack3250(
            candidates3250 = emptyList(),
            rowProbes3250 = emptyList(),
            buildReason3250 =
                "missing_indexed_boundary:" +
                        "accepted=${radialAccepted3250.size}," +
                        "leftContacts=${leftContacts3250.size}," +
                        "rightContacts=${rightContacts3250.size}," +
                        "sourcePolys=${sourceByIndex3250.size}," +
                        "leftFragments=${leftRunFragments3250.size}," +
                        "rightFragments=${rightRunFragments3250.size}," +
                        "leftRuns=${leftRuns3250.size}," +
                        "rightRuns=${rightRuns3250.size}," +
                        "leftBoundaries=${leftBoundaries3250.size}," +
                        "rightBoundaries=${rightBoundaries3250.size}"
        )
    }

    val lines3250 = ArrayList<IndexedSameYLine3250>()

    for (leftBoundary3250 in leftBoundaries3250) {
        for (rightBoundary3250 in rightBoundaries3250) {
            val sharedYMin3250 =
                max(
                    max(
                        leftBoundary3250.yMin3250,
                        rightBoundary3250.yMin3250
                    ),
                    expectedY3250 - projectionTolerancePx3250
                )

            val sharedYMax3250 =
                min(
                    min(
                        leftBoundary3250.yMax3250,
                        rightBoundary3250.yMax3250
                    ),
                    expectedY3250 + projectionTolerancePx3250
                )

            if (
                !sharedYMin3250.isFinite() ||
                !sharedYMax3250.isFinite() ||
                sharedYMax3250 < sharedYMin3250
            ) {
                continue
            }

            val fromLeftYRows3250 =
                leftBoundary3250.boundarySupportPts3250
                    .map { it.p3250.y.roundToInt() }
                    .toSet()

            val fromRightYRows3250 =
                rightBoundary3250.boundarySupportPts3250
                    .map { it.p3250.y.roundToInt() }
                    .toSet()

            val pairLines3250 = ArrayList<IndexedSameYLine3250>()

            val scanYStart3250 =
                ceil(sharedYMin3250).toInt()

            val scanYEnd3250 =
                floor(sharedYMax3250).toInt()

            if (scanYEnd3250 < scanYStart3250) {
                continue
            }

            for (yRow3250 in scanYStart3250..scanYEnd3250) {
                val y3250 = yRow3250.toFloat()

                indexedSameYLine3250(
                    leftBoundary3250 = leftBoundary3250,
                    rightBoundary3250 = rightBoundary3250,
                    y3250 = y3250,
                    foundFromLeft3250 = yRow3250 in fromLeftYRows3250,
                    foundFromRight3250 = yRow3250 in fromRightYRows3250
                )?.let { pairLines3250 += it }
            }

            val mergedPairLines3250 =
                mergeIndexedSameYLines3250(pairLines3250, input3250)

            // El par necesita soporte radial original desde ambos laterales.
            // Las Y intermedias pueden provenir de la intersección/interpolación
            // densa del mismo run, sin reasignar FIRST/SECOND entre pistas.
            val pairConfirmedFromBothSides3250 =
                mergedPairLines3250.any { it.foundFromLeft3250 } &&
                        mergedPairLines3250.any { it.foundFromRight3250 }

            if (pairConfirmedFromBothSides3250) {
                lines3250 += mergedPairLines3250
            }
        }
    }

    val uniqueLines3250 =
        mergeIndexedSameYLines3250(lines3250, input3250)

    if (uniqueLines3250.isEmpty()) {
        val leftRange3250 =
            "${leftBoundaries3250.minOfOrNull { it.yMin3250 }}.." +
                    "${leftBoundaries3250.maxOfOrNull { it.yMax3250 }}"
        val rightRange3250 =
            "${rightBoundaries3250.minOfOrNull { it.yMin3250 }}.." +
                    "${rightBoundaries3250.maxOfOrNull { it.yMax3250 }}"
        return RadialHoleWidthCandidatePack3250(
            candidates3250 = emptyList(),
            rowProbes3250 = emptyList(),
            buildReason3250 =
                "no_same_y_line_inside_projection:" +
                        "expectedY=$expectedY3250," +
                        "tol=$projectionTolerancePx3250," +
                        "leftBoundaries=${leftBoundaries3250.size}," +
                        "rightBoundaries=${rightBoundaries3250.size}," +
                        "leftY=$leftRange3250," +
                        "rightY=$rightRange3250"
        )
    }

    val candidates3250 =
        uniqueLines3250.mapNotNull { line3250 ->
            indexedCandidateFromSameYLine3250(
                input3250 = input3250,
                line3250 = line3250,
                expectedWidthPx3250 = expectedWidthPx3250,
                expectedY3250 = expectedY3250,
                projectionToleranceMm3250 = projectionToleranceMm3250
            )
        }

    val probes3250 =
        candidates3250.map { candidate3250 ->
            RadialHoleWidthRowProbe3250(
                eye3250 = candidate3250.eye3250,
                yPx3250 = candidate3250.yPx3250,
                dyFromPupilPx3250 =
                    input3250.pupilY3250 - candidate3250.yPx3250,
                leftInnerWallX3250 = candidate3250.leftInnerWallX3250,
                rightInnerWallX3250 = candidate3250.rightInnerWallX3250,
                widthPx3250 = candidate3250.widthPx3250,
                centerX3250 = candidate3250.centerX3250,
                pxPerMmFromWidth3250 = candidate3250.pxPerMmFromWidth3250,
                widthErrFrac3250 = candidate3250.widthErrFrac3250,
                leftColumnShapeQuality3250 =
                    candidate3250.leftColumnShapeQuality3250,
                rightColumnShapeQuality3250 =
                    candidate3250.rightColumnShapeQuality3250,
                wallShapeQuality3250 =
                    min(
                        candidate3250.leftColumnShapeQuality3250,
                        candidate3250.rightColumnShapeQuality3250
                    ),
                leftColumnCoverage3250 = candidate3250.leftColumnCoverage3250,
                rightColumnCoverage3250 = candidate3250.rightColumnCoverage3250,
                support3250 = candidate3250.bilateralSupport3250,
                strictValid3250 = candidate3250.valid3250,
                probeable3250 =
                    candidate3250.wallPairValid3250 &&
                            candidate3250.widthCompatible3250 &&
                            !candidate3250.yPriorWarning3250 &&
                            candidate3250.filXAvailable3250 &&
                            candidate3250.filXCompatible3250 &&
                            candidate3250.filShapeAvailable3250 &&
                            candidate3250.filShapeCompatible3250 &&
                            !candidate3250.leftClassifiedExterior3250 &&
                            !candidate3250.rightClassifiedExterior3250,
                seedX3250 = candidate3250.seedX3250,
                leftSourcePolyIndex3250 =
                    candidate3250.leftSourcePolyIndex3250,
                rightSourcePolyIndex3250 =
                    candidate3250.rightSourcePolyIndex3250,
                leftSourceSegIndex3250 =
                    candidate3250.leftSourceSegIndex3250,
                rightSourceSegIndex3250 =
                    candidate3250.rightSourceSegIndex3250,
                source3250 = candidate3250.source3250,
                reason3250 = candidate3250.reason3250,
                leftWallTrackId3250 = candidate3250.leftWallTrackId3250,
                rightWallTrackId3250 = candidate3250.rightWallTrackId3250,
                leftWallYMin3250 = candidate3250.leftRunTop3250,
                leftWallYMax3250 = candidate3250.leftRunBottom3250,
                rightWallYMin3250 = candidate3250.rightRunTop3250,
                rightWallYMax3250 = candidate3250.rightRunBottom3250,
                leftEndpointInterpolated3250 =
                    candidate3250.leftEndpointInterpolated3250,
                rightEndpointInterpolated3250 =
                    candidate3250.rightEndpointInterpolated3250,
                leftWallObservedRows3250 =
                    candidate3250.leftColumnDistinctYRows3250,
                rightWallObservedRows3250 =
                    candidate3250.rightColumnDistinctYRows3250,
                leftWallFragmentCount3250 =
                    candidate3250.leftWallFragmentCount3250,
                rightWallFragmentCount3250 =
                    candidate3250.rightWallFragmentCount3250,
                leftHasDistinctOuterCompanion3250 =
                    candidate3250.leftHasDistinctOuterCompanion3250,
                rightHasDistinctOuterCompanion3250 =
                    candidate3250.rightHasDistinctOuterCompanion3250,
                leftClassifiedExterior3250 =
                    candidate3250.leftClassifiedExterior3250,
                rightClassifiedExterior3250 =
                    candidate3250.rightClassifiedExterior3250
            )
        }

    return RadialHoleWidthCandidatePack3250(
        candidates3250 = candidates3250,
        rowProbes3250 = mergeRadialHoleWidthRowProbes3250(probes3250),
        buildReason3250 =
            if (candidates3250.isEmpty()) "same_y_lines_rejected" else "ok_candidates_built"
    )
}

private fun indexedBoundarySupport3250(
    run3250: DenseWallRun3250,
    side3250: Int,
    input3250: RadialHoleWidthInputProposal3250
): IndexedBoundarySupport3250? {
    if (side3250 != -1 && side3250 != 1) return null

    val rowPoints3250 =
        run3250.points3250
            .filter { point3250 ->
                point3250.p3250.x.isFinite() &&
                        point3250.p3250.y.isFinite()
            }
            .groupBy { it.p3250.y.roundToInt() }
            .mapNotNull { (yRow3250, rowPts3250) ->
                val representative3250 =
                    if (side3250 < 0) {
                        rowPts3250.maxByOrNull { it.p3250.x }
                    } else {
                        rowPts3250.minByOrNull { it.p3250.x }
                    } ?: return@mapNotNull null

                representative3250.copy(
                    p3250 = PointF(representative3250.p3250.x, yRow3250.toFloat())
                )
            }
            .sortedBy { it.p3250.y }

    if (rowPoints3250.size < 2) return null

    // Un extremo aislado no define toda la pared. Cada fila interior debe
    // continuar la trayectoria interpolada por sus vecinas, con residuo <=0,3 mm.
    val supportPts3250 =
        rowPoints3250.filterIndexed { index3250, point3250 ->
            if (index3250 == 0 || index3250 == rowPoints3250.lastIndex) {
                true
            } else {
                val before3250 = rowPoints3250[index3250 - 1].p3250
                val after3250 = rowPoints3250[index3250 + 1].p3250
                val dy3250 = after3250.y - before3250.y
                if (abs(dy3250) <= 1e-3f) {
                    false
                } else {
                    val t3250 =
                        ((point3250.p3250.y - before3250.y) / dy3250)
                            .coerceIn(0f, 1f)
                    val projectedX3250 =
                        before3250.x + (after3250.x - before3250.x) * t3250
                    pxToMm3250(
                        abs(point3250.p3250.x - projectedX3250),
                        input3250.pxPerMmGuess3250
                    ) <= effectiveCurveResidualMm3250(input3250)
                }
            }
        }

    if (supportPts3250.size < 2) return null

    // Solo diagnostico y orden estable. La pared no se reduce a esta mediana:
    // indexedBoundaryPointAtY3250 consulta la trayectoria X(Y) fila por fila.
    val boundaryX3250 = medianFloat3250(supportPts3250.map { it.p3250.x })
    if (!boundaryX3250.isFinite()) return null

    val distinctYRows3250 =
        supportPts3250
            .map { it.p3250.y.roundToInt() }
            .distinct()
            .size

    val requiredDistinctYRows3250 =
        max(
            input3250.minBoundaryDistinctYContacts3250,
            input3250.minWallDistinctYRows3250
        )

    if (distinctYRows3250 < requiredDistinctYRows3250) {
        return null
    }

    val supportYs3250 =
        supportPts3250.map { it.p3250.y }

    val ySpanPx3250 =
        (supportYs3250.maxOrNull() ?: return null) -
                (supportYs3250.minOrNull() ?: return null)

    val requiredYSpanMm3250 =
        input3250.hboxInnerMm3250 * input3250.minWallYSpanHboxFrac3250
    val requiredYSpanPx3250 =
        mmToPx3250(requiredYSpanMm3250, input3250.pxPerMmGuess3250)

    if (
        pxToMm3250(ySpanPx3250, input3250.pxPerMmGuess3250) <
        requiredYSpanMm3250
    ) return null

    val coverage3250 =
        (
                distinctYRows3250.toFloat() /
                        max(
                            1,
                            ceil(ySpanPx3250).toInt() + 1
                        ).toFloat()
                ).coerceIn(0f, 1f)

    if (coverage3250 < input3250.minWallYCoverage3250) return null

    return IndexedBoundarySupport3250(
        run3250 = run3250,
        boundaryX3250 = boundaryX3250,
        xToleranceMm3250 = effectiveCurveResidualMm3250(input3250),
        boundarySupportPts3250 = supportPts3250,
        distinctYRows3250 = distinctYRows3250,
        ySpanPx3250 = ySpanPx3250,
        coverage3250 = coverage3250,
        maxProjectionGapMm3250 =
            input3250.hboxInnerMm3250 * MAX_RELATIVE_TOLERANCE_FRAC3250
    )
}

/**
 * Clasifica paredes paralelas ya reconstruidas sin mezclarlas ni pegarlas.
 *
 * El umbral de 1,0 mm es un mínimo de separación para afirmar que son dos
 * trayectorias distintas. No existe aquí un máximo de espesor. Para evitar
 * confundir curvas casualmente cercanas, ambas deben compartir altura y
 * mantener una separación aproximadamente constante dentro del residuo de
 * 0,3 mm. La clasificación es relativa al hueco: en LEFT la X mayor es la
 * interior; en RIGHT la X menor es la interior.
 */
private fun classifyDistinctParallelWalls3250(
    boundaries3250: List<IndexedBoundarySupport3250>,
    side3250: Int,
    input3250: RadialHoleWidthInputProposal3250
): List<IndexedBoundarySupport3250> {
    if (boundaries3250.size < 2 || (side3250 != -1 && side3250 != 1)) {
        return boundaries3250
    }

    val minDistinctMm3250 = input3250.minDistinctWallSeparationMm3250
    val maxSeparationResidualMm3250 = effectiveCurveResidualMm3250(input3250)
    val minSharedSpanMm3250 =
        input3250.hboxInnerMm3250 * input3250.minWallYSpanHboxFrac3250
    val minSharedRows3250 =
        max(
            input3250.minBoundaryDistinctYContacts3250,
            input3250.minWallDistinctYRows3250
        )

    if (!minDistinctMm3250.isFinite() || minDistinctMm3250 <= 0f) {
        return boundaries3250
    }

    val distinctPairs3250 = ArrayList<DistinctParallelWallPair3250>()

    for (firstIndex3250 in boundaries3250.indices) {
        for (secondIndex3250 in firstIndex3250 + 1 until boundaries3250.size) {
            val first3250 = boundaries3250[firstIndex3250]
            val second3250 = boundaries3250[secondIndex3250]
            val sharedYMin3250 = max(first3250.yMin3250, second3250.yMin3250)
            val sharedYMax3250 = min(first3250.yMax3250, second3250.yMax3250)

            if (
                !sharedYMin3250.isFinite() ||
                !sharedYMax3250.isFinite() ||
                pxToMm3250(
                    sharedYMax3250 - sharedYMin3250,
                    input3250.pxPerMmGuess3250
                ) < minSharedSpanMm3250
            ) {
                continue
            }

            val firstXs3250 = ArrayList<Float>()
            val secondXs3250 = ArrayList<Float>()
            val separations3250 = ArrayList<Float>()

            for (
            yRow3250 in
            ceil(sharedYMin3250).toInt()..floor(sharedYMax3250).toInt()
            ) {
                val y3250 = yRow3250.toFloat()
                val firstX3250 = boundaryExpectedXAtY3250(first3250, y3250)
                val secondX3250 = boundaryExpectedXAtY3250(second3250, y3250)

                if (
                    firstX3250 == null ||
                    secondX3250 == null ||
                    !firstX3250.isFinite() ||
                    !secondX3250.isFinite()
                ) {
                    continue
                }

                firstXs3250 += firstX3250
                secondXs3250 += secondX3250
                separations3250 += abs(secondX3250 - firstX3250)
            }

            if (separations3250.size < minSharedRows3250) continue

            val medianSeparationPx3250 = medianFloat3250(separations3250)
            val medianSeparationMm3250 =
                pxToMm3250(
                    medianSeparationPx3250,
                    input3250.pxPerMmGuess3250
                )
            if (
                !medianSeparationMm3250.isFinite() ||
                medianSeparationMm3250 < minDistinctMm3250
            ) {
                continue
            }

            val separationResidualPx3250 =
                medianFloat3250(
                    separations3250.map { separation3250 ->
                        abs(separation3250 - medianSeparationPx3250)
                    }
                )
            val separationResidualMm3250 =
                pxToMm3250(
                    separationResidualPx3250,
                    input3250.pxPerMmGuess3250
                )

            if (
                !separationResidualMm3250.isFinite() ||
                separationResidualMm3250 > maxSeparationResidualMm3250
            ) {
                continue
            }

            val firstMedianX3250 = medianFloat3250(firstXs3250)
            val secondMedianX3250 = medianFloat3250(secondXs3250)
            if (!firstMedianX3250.isFinite() || !secondMedianX3250.isFinite()) {
                continue
            }

            distinctPairs3250 +=
                DistinctParallelWallPair3250(
                    firstTrackId3250 = first3250.run3250.trackId3250,
                    secondTrackId3250 = second3250.run3250.trackId3250,
                    firstIsExterior3250 =
                        if (side3250 < 0) {
                            firstMedianX3250 < secondMedianX3250
                        } else {
                            firstMedianX3250 > secondMedianX3250
                        }
                )
        }
    }

    if (distinctPairs3250.isEmpty()) return boundaries3250

    val exteriorTrackIds3250 = HashSet<Int>()
    val interiorTrackIds3250 = HashSet<Int>()

    for (pair3250 in distinctPairs3250) {
        if (pair3250.firstIsExterior3250) {
            exteriorTrackIds3250 += pair3250.firstTrackId3250
            interiorTrackIds3250 += pair3250.secondTrackId3250
        } else {
            exteriorTrackIds3250 += pair3250.secondTrackId3250
            interiorTrackIds3250 += pair3250.firstTrackId3250
        }
    }

    return boundaries3250.map { boundary3250 ->
        val trackId3250 = boundary3250.run3250.trackId3250
        boundary3250.copy(
            hasDistinctOuterCompanion3250 = trackId3250 in interiorTrackIds3250,
            classifiedExterior3250 =
                trackId3250 in exteriorTrackIds3250 &&
                        trackId3250 !in interiorTrackIds3250
        )
    }
}

private data class IndexedBoundaryPointAtY3250(
    val point3250: DensePoint3250,
    val interpolated3250: Boolean
)

/**
 * Consulta una Y sobre la pared ya identificada. Si esa fila cae en un hueco,
 * interpola entre evidencia superior e inferior de la misma pista; nunca
 * vuelve a preguntar qué impacto es FIRST en esa Y.
 */
private fun indexedBoundaryPointAtY3250(
    boundary3250: IndexedBoundarySupport3250,
    y3250: Float
): IndexedBoundaryPointAtY3250? {
    if (
        !y3250.isFinite() ||
        y3250 < boundary3250.yMin3250 - 1e-3f ||
        y3250 > boundary3250.yMax3250 + 1e-3f
    ) {
        return null
    }

    val expectedXAtY3250 =
        boundaryExpectedXAtY3250(boundary3250, y3250) ?: return null

    val direct3250 =
        denseIntersectionsAtSameY3250(
            runs3250 = listOf(boundary3250.run3250),
            y3250 = y3250
        )
            .filter {
                pxToMm3250(
                    abs(it.p3250.x - expectedXAtY3250),
                    boundary3250.run3250.decisionPxPerMm3250
                ) <= boundary3250.xToleranceMm3250
            }

    val directPoint3250 =
        direct3250.minByOrNull { abs(it.p3250.x - expectedXAtY3250) }

    if (directPoint3250 != null) {
        return IndexedBoundaryPointAtY3250(
            point3250 = directPoint3250,
            interpolated3250 = false
        )
    }

    val observedRows3250 =
        boundary3250.boundarySupportPts3250
            .groupBy { it.p3250.y.roundToInt() }
            .mapNotNull { (yRow3250, rowPts3250) ->
                val representative3250 =
                    if (boundary3250.run3250.side3250 < 0) {
                        rowPts3250.maxByOrNull { it.p3250.x }
                    } else {
                        rowPts3250.minByOrNull { it.p3250.x }
                    } ?: return@mapNotNull null

                DensePoint3250(
                    p3250 = PointF(representative3250.p3250.x, yRow3250.toFloat()),
                    sourcePolyIndex3250 = representative3250.sourcePolyIndex3250,
                    sourceSegIndex3250 = representative3250.sourceSegIndex3250,
                    side3250 = representative3250.side3250
                )
            }
            .sortedBy { it.p3250.y }

    val below3250 =
        observedRows3250.lastOrNull { it.p3250.y <= y3250 }
    val above3250 =
        observedRows3250.firstOrNull { it.p3250.y >= y3250 }

    if (below3250 == null || above3250 == null) return null

    if (abs(above3250.p3250.y - below3250.p3250.y) <= 1e-3f) {
        return IndexedBoundaryPointAtY3250(
            point3250 =
                DensePoint3250(
                    p3250 = PointF(below3250.p3250.x, y3250),
                    sourcePolyIndex3250 = below3250.sourcePolyIndex3250,
                    sourceSegIndex3250 = below3250.sourceSegIndex3250,
                    side3250 = below3250.side3250
                ),
            interpolated3250 = false
        )
    }

    val x3250 = expectedXAtY3250
    if (!x3250.isFinite()) return null

    val representative3250 =
        if (
            abs(y3250 - below3250.p3250.y) <=
            abs(above3250.p3250.y - y3250)
        ) {
            below3250
        } else {
            above3250
        }

    return IndexedBoundaryPointAtY3250(
        point3250 =
            DensePoint3250(
                p3250 = PointF(x3250, y3250),
                sourcePolyIndex3250 = representative3250.sourcePolyIndex3250,
                sourceSegIndex3250 = representative3250.sourceSegIndex3250,
                side3250 = representative3250.side3250
            ),
        interpolated3250 = true
    )
}

private fun indexedSameYLine3250(
    leftBoundary3250: IndexedBoundarySupport3250,
    rightBoundary3250: IndexedBoundarySupport3250,
    y3250: Float,
    foundFromLeft3250: Boolean,
    foundFromRight3250: Boolean
): IndexedSameYLine3250? {
    if (!y3250.isFinite()) return null

    val leftAtY3250 =
        indexedBoundaryPointAtY3250(leftBoundary3250, y3250)
            ?: return null

    val rightAtY3250 =
        indexedBoundaryPointAtY3250(rightBoundary3250, y3250)
            ?: return null

    val leftPoint3250 = leftAtY3250.point3250
    val rightPoint3250 = rightAtY3250.point3250

    if (leftPoint3250.p3250.x >= rightPoint3250.p3250.x) return null

    return IndexedSameYLine3250(
        y3250 = y3250,
        leftPoint3250 = leftPoint3250,
        rightPoint3250 = rightPoint3250,
        leftBoundary3250 = leftBoundary3250,
        rightBoundary3250 = rightBoundary3250,
        foundFromLeft3250 = foundFromLeft3250,
        foundFromRight3250 = foundFromRight3250,
        leftInterpolated3250 = leftAtY3250.interpolated3250,
        rightInterpolated3250 = rightAtY3250.interpolated3250
    )
}

private fun mergeIndexedSameYLines3250(
    lines3250: List<IndexedSameYLine3250>,
    input3250: RadialHoleWidthInputProposal3250
): List<IndexedSameYLine3250> {
    val out3250 = ArrayList<IndexedSameYLine3250>()

    for (
    line3250 in lines3250.sortedWith(
        compareBy<IndexedSameYLine3250> { it.y3250 }
            .thenBy { it.leftPoint3250.p3250.x }
            .thenBy { it.rightPoint3250.p3250.x }
    )
    ) {
        val duplicateIndex3250 =
            out3250.indexOfFirst { existing3250 ->
                existing3250.leftBoundary3250.run3250.trackId3250 ==
                        line3250.leftBoundary3250.run3250.trackId3250 &&
                        existing3250.rightBoundary3250.run3250.trackId3250 ==
                        line3250.rightBoundary3250.run3250.trackId3250 &&
                        pxToMm3250(
                            abs(existing3250.y3250 - line3250.y3250),
                            input3250.pxPerMmGuess3250
                        ) <= input3250.sameGeometryDedupMm3250 &&
                        pxToMm3250(
                            abs(
                                existing3250.leftPoint3250.p3250.x -
                                        line3250.leftPoint3250.p3250.x
                            ),
                            input3250.pxPerMmGuess3250
                        ) <= input3250.sameGeometryDedupMm3250 &&
                        pxToMm3250(
                            abs(
                                existing3250.rightPoint3250.p3250.x -
                                        line3250.rightPoint3250.p3250.x
                            ),
                            input3250.pxPerMmGuess3250
                        ) <= input3250.sameGeometryDedupMm3250
            }

        if (duplicateIndex3250 < 0) {
            out3250 += line3250
        } else {
            val existing3250 = out3250[duplicateIndex3250]
            out3250[duplicateIndex3250] =
                existing3250.copy(
                    foundFromLeft3250 =
                        existing3250.foundFromLeft3250 ||
                                line3250.foundFromLeft3250,
                    foundFromRight3250 =
                        existing3250.foundFromRight3250 ||
                                line3250.foundFromRight3250,
                    leftInterpolated3250 =
                        existing3250.leftInterpolated3250 &&
                                line3250.leftInterpolated3250,
                    rightInterpolated3250 =
                        existing3250.rightInterpolated3250 &&
                                line3250.rightInterpolated3250
                )
        }
    }

    return out3250
}

private fun indexedCandidateFromSameYLine3250(
    input3250: RadialHoleWidthInputProposal3250,
    line3250: IndexedSameYLine3250,
    expectedWidthPx3250: Float,
    expectedY3250: Float,
    projectionToleranceMm3250: Float
): RadialHoleWidthCandidate3250? {
    val leftX3250 = line3250.leftPoint3250.p3250.x
    val rightX3250 = line3250.rightPoint3250.p3250.x
    val widthPx3250 = rightX3250 - leftX3250

    val widthMm3250 =
        pxToMm3250(widthPx3250, input3250.pxPerMmGuess3250)
    if (!widthMm3250.isFinite() || widthMm3250 <= MIN_VALID_DISTANCE_MM3250) {
        return null
    }

    val widthErrPx3250 =
        abs(widthPx3250 - expectedWidthPx3250)

    val widthErrFrac3250 =
        widthErrPx3250 / expectedWidthPx3250

    val widthToleranceFrac3250 =
        effectiveWidthToleranceFrac3250(input3250)

    val scaleTight3250 =
        widthErrFrac3250 <= widthToleranceFrac3250

    val yErrPx3250 = abs(line3250.y3250 - expectedY3250)
    val yErrMm3250 =
        pxToMm3250(yErrPx3250, input3250.pxPerMmGuess3250)
    val yTight3250 = yErrMm3250 <= projectionToleranceMm3250

    val pxmmFromWidth3250 =
        widthPx3250 / input3250.hboxInnerMm3250

    val requiredDistinctYRows3250 =
        max(
            input3250.minBoundaryDistinctYContacts3250,
            input3250.minWallDistinctYRows3250
        )

    val requiredYSpanMm3250 =
        input3250.hboxInnerMm3250 * input3250.minWallYSpanHboxFrac3250
    val requiredYSpanPx3250 =
        mmToPx3250(requiredYSpanMm3250, input3250.pxPerMmGuess3250)

    val wallPairValid3250 =
        line3250.leftBoundary3250.distinctYRows3250 >=
                requiredDistinctYRows3250 &&
                line3250.rightBoundary3250.distinctYRows3250 >=
                requiredDistinctYRows3250 &&
                pxToMm3250(
                    line3250.leftBoundary3250.ySpanPx3250,
                    input3250.pxPerMmGuess3250
                ) >= requiredYSpanMm3250 &&
                pxToMm3250(
                    line3250.rightBoundary3250.ySpanPx3250,
                    input3250.pxPerMmGuess3250
                ) >= requiredYSpanMm3250 &&
                leftX3250 < rightX3250 &&
                line3250.leftPoint3250.p3250.y == line3250.y3250 &&
                line3250.rightPoint3250.p3250.y == line3250.y3250

    val filShape3250 =
        auditFilShapeForCandidate3250(
            input3250 = input3250,
            centerX3250 = input3250.filCenterXPx3250,
            hboxY3250 = line3250.y3250,
            pxPerMm3250 = pxmmFromWidth3250
        )

    /*
     * La fila Y es observada y puede desplazarse dentro del rango de búsqueda.
     * La expectativa X, en cambio, proviene del FIL colocado por un prior
     * independiente. Se comparan XL y XR por separado para impedir que una
     * pareja trasladada se autovalide sólo por conservar HBOX.
     */
    val filX3250 = expectedFilHBoxX3250(input3250)

    val leftFilXResidualPx3250 =
        if (filX3250.available3250) {
            abs(leftX3250 - filX3250.leftXPx3250)
        } else {
            Float.NaN
        }

    val rightFilXResidualPx3250 =
        if (filX3250.available3250) {
            abs(rightX3250 - filX3250.rightXPx3250)
        } else {
            Float.NaN
        }

    val observedCenterX3250 =
        (leftX3250 + rightX3250) * 0.5f

    val expectedFilCenterX3250 =
        if (filX3250.available3250) {
            (filX3250.leftXPx3250 + filX3250.rightXPx3250) * 0.5f
        } else {
            Float.NaN
        }

    val centerFilXResidualPx3250 =
        if (expectedFilCenterX3250.isFinite()) {
            abs(observedCenterX3250 - expectedFilCenterX3250)
        } else {
            Float.NaN
        }

    val filXToleranceMm3250 =
        effectiveFilToleranceMm3250(input3250)

    val filXCompatible3250 =
        filX3250.available3250 &&
                pxToMm3250(
                    leftFilXResidualPx3250,
                    input3250.pxPerMmGuess3250
                ) <= filXToleranceMm3250 &&
                pxToMm3250(
                    rightFilXResidualPx3250,
                    input3250.pxPerMmGuess3250
                ) <= filXToleranceMm3250

    val widthScore3250 =
        (1f - widthErrFrac3250 / widthToleranceFrac3250)
            .coerceIn(0f, 1f)

    val leftSupport3250 =
        line3250.leftBoundary3250.coverage3250

    val rightSupport3250 =
        line3250.rightBoundary3250.coverage3250

    val bilateralSupport3250 =
        min(leftSupport3250, rightSupport3250)

    val baseConfidence3250 =
        (
                widthScore3250 * 0.60f +
                        bilateralSupport3250 * 0.30f +
                        if (
                            line3250.foundFromLeft3250 &&
                            line3250.foundFromRight3250
                        ) {
                            0.10f
                        } else {
                            0.05f
                        }
                ).coerceIn(0f, 1f)

    val confidence3250 = baseConfidence3250

    val avoidsExteriorWall3250 =
        !line3250.leftBoundary3250.classifiedExterior3250 &&
                !line3250.rightBoundary3250.classifiedExterior3250

    val strictSupport3250 =
        bilateralSupport3250 >= input3250.minSupport3250 &&
                confidence3250 >= input3250.minConfidence3250

    val valid3250 =
        wallPairValid3250 &&
                scaleTight3250 &&
                yTight3250 &&
                filX3250.available3250 &&
                filXCompatible3250 &&
                filShape3250.available3250 &&
                filShape3250.compatible3250 &&
                avoidsExteriorWall3250 &&
                strictSupport3250 &&
                pxmmFromWidth3250.isFinite() &&
                pxmmFromWidth3250 > 0.1f

    val nasalIsRight3250 =
        input3250.pupilX3250 < input3250.midlineX3250

    val leftRep3250 =
        nearestContactForDensePoint3250(
            eligibleRadialContacts3250(input3250),
            line3250.leftPoint3250
        )

    val rightRep3250 =
        nearestContactForDensePoint3250(
            eligibleRadialContacts3250(input3250),
            line3250.rightPoint3250
        )

    return RadialHoleWidthCandidate3250(
        valid3250 = valid3250,
        eye3250 = input3250.eye3250,
        yPx3250 = line3250.y3250,
        leftInnerWallX3250 = leftX3250,
        rightInnerWallX3250 = rightX3250,
        nasalInnerWallX3250 =
            if (nasalIsRight3250) rightX3250 else leftX3250,
        temporalInnerWallX3250 =
            if (nasalIsRight3250) leftX3250 else rightX3250,
        widthPx3250 = widthPx3250,
        centerX3250 = (leftX3250 + rightX3250) * 0.5f,
        pxPerMmFromWidth3250 = pxmmFromWidth3250,
        expectedWidthPx3250 = expectedWidthPx3250,
        widthErrPx3250 = widthErrPx3250,
        widthErrFrac3250 = widthErrFrac3250,
        expectedY3250 = expectedY3250,
        yErrPx3250 = yErrPx3250,
        pairYDiffPx3250 = 0f,
        leftSupport3250 = leftSupport3250,
        rightSupport3250 = rightSupport3250,
        bilateralSupport3250 = bilateralSupport3250,
        confidence3250 = confidence3250,
        leftThetaDeg3250 =
            normalizeDeg1803250(leftRep3250?.thetaDeg3250 ?: Float.NaN),
        rightThetaDeg3250 =
            normalizeDeg1803250(rightRep3250?.thetaDeg3250 ?: Float.NaN),
        leftSourcePolyIndex3250 =
            line3250.leftPoint3250.sourcePolyIndex3250,
        rightSourcePolyIndex3250 =
            line3250.rightPoint3250.sourcePolyIndex3250,
        leftSourceSegIndex3250 =
            line3250.leftPoint3250.sourceSegIndex3250,
        rightSourceSegIndex3250 =
            line3250.rightPoint3250.sourceSegIndex3250,
        thetaBandMode3250 = "RADIAL_MULTI_HIT_LAYER_INDEXED",
        source3250 = "RADIAL_MULTI_HIT_FIL_SHAPE_SAME_Y_XMAX",
        selectedForMetrics3250 = valid3250,
        reason3250 =
            when {
                !wallPairValid3250 ->
                    "indexed_boundary_pair_invalid"

                !scaleTight3250 ->
                    "hbox_expectation_mismatch"

                !yTight3250 ->
                    "outside_hbox_search_y_range"

                !filX3250.available3250 ->
                    "fil_x_prior_unavailable"

                !filXCompatible3250 ->
                    "fil_x_endpoint_mismatch"

                !filShape3250.available3250 ->
                    "fil_shape_unavailable"

                !filShape3250.compatible3250 ->
                    "fil_shape_incompatible"

                !avoidsExteriorWall3250 ->
                    "classified_exterior_wall"

                !strictSupport3250 ->
                    "insufficient_support_or_confidence"

                else ->
                    "ok_radial_indexed_boundary_hbox_fil_x"
            },
        wallPairValid3250 = wallPairValid3250,
        widthCompatible3250 = scaleTight3250,
        scaleTight3250 = scaleTight3250,
        yPriorWarning3250 = !yTight3250,
        seedX3250 =
            (
                    line3250.leftBoundary3250.boundaryX3250 +
                            line3250.rightBoundary3250.boundaryX3250
                    ) * 0.5f,
        searchYMin3250 =
            max(
                line3250.leftBoundary3250.yMin3250,
                line3250.rightBoundary3250.yMin3250
            ),
        searchYMax3250 =
            min(
                line3250.leftBoundary3250.yMax3250,
                line3250.rightBoundary3250.yMax3250
            ),
        measureYMin3250 = line3250.y3250,
        measureYMax3250 = line3250.y3250,
        leftRunTop3250 = line3250.leftBoundary3250.yMin3250,
        leftRunBottom3250 = line3250.leftBoundary3250.yMax3250,
        rightRunTop3250 = line3250.rightBoundary3250.yMin3250,
        rightRunBottom3250 = line3250.rightBoundary3250.yMax3250,
        leftHitCount3250 =
            line3250.leftBoundary3250.run3250.contacts3250.size,
        rightHitCount3250 =
            line3250.rightBoundary3250.run3250.contacts3250.size,
        denseLeftPtsCount3250 =
            line3250.leftBoundary3250.run3250.points3250.size,
        denseRightPtsCount3250 =
            line3250.rightBoundary3250.run3250.points3250.size,
        denseLeftRuns3250 =
            line3250.leftBoundary3250.run3250.fragmentCount3250,
        denseRightRuns3250 =
            line3250.rightBoundary3250.run3250.fragmentCount3250,
        denseJoinedRuns3250 =
            (
                    line3250.leftBoundary3250.run3250.fragmentCount3250 - 1
                    ).coerceAtLeast(0) +
                    (
                            line3250.rightBoundary3250.run3250.fragmentCount3250 - 1
                            ).coerceAtLeast(0),
        rowSupportLeft3250 =
            line3250.leftBoundary3250.distinctYRows3250,
        rowSupportRight3250 =
            line3250.rightBoundary3250.distinctYRows3250,
        minRequiredWallYSpanPx3250 = requiredYSpanPx3250,
        leftColumnYSpanPx3250 =
            line3250.leftBoundary3250.ySpanPx3250,
        rightColumnYSpanPx3250 =
            line3250.rightBoundary3250.ySpanPx3250,
        leftColumnDistinctYRows3250 =
            line3250.leftBoundary3250.distinctYRows3250,
        rightColumnDistinctYRows3250 =
            line3250.rightBoundary3250.distinctYRows3250,
        leftColumnCoverage3250 = leftSupport3250,
        rightColumnCoverage3250 = rightSupport3250,
        denseLeftPtsForDebug3250 =
            line3250.leftBoundary3250.run3250.points3250.map {
                PointF(it.p3250.x, it.p3250.y)
            },
        denseRightPtsForDebug3250 =
            line3250.rightBoundary3250.run3250.points3250.map {
                PointF(it.p3250.x, it.p3250.y)
            },
        leftColumnPtsForDebug3250 =
            line3250.leftBoundary3250.boundarySupportPts3250.map {
                PointF(it.p3250.x, it.p3250.y)
            },
        rightColumnPtsForDebug3250 =
            line3250.rightBoundary3250.boundarySupportPts3250.map {
                PointF(it.p3250.x, it.p3250.y)
            },
        leftColumnShapeQuality3250 = leftSupport3250,
        rightColumnShapeQuality3250 = rightSupport3250,
        observedMedianWidthPx3250 = widthPx3250,
        widthFromMedianErrPx3250 = 0f,
        leftHitRank3250 = leftRep3250?.hitRank3250 ?: 1,
        rightHitRank3250 = rightRep3250?.hitRank3250 ?: 1,
        skippedHits3250 =
            ((leftRep3250?.hitRank3250 ?: 1) - 1).coerceAtLeast(0) +
                    ((rightRep3250?.hitRank3250 ?: 1) - 1).coerceAtLeast(0),
        filShapeAvailable3250 = filShape3250.available3250,
        filShapeCompatible3250 = filShape3250.compatible3250,
        filShapeScore3250 = filShape3250.score3250,
        filShapeCoverage3250 = filShape3250.coverage3250,
        filShapeMatchedSectors3250 = filShape3250.matchedSectors3250,
        filShapeMedianResidualPx3250 =
            filShape3250.medianResidualPx3250,
        leftWallTrackId3250 =
            line3250.leftBoundary3250.run3250.trackId3250,
        rightWallTrackId3250 =
            line3250.rightBoundary3250.run3250.trackId3250,
        leftEndpointInterpolated3250 = line3250.leftInterpolated3250,
        rightEndpointInterpolated3250 = line3250.rightInterpolated3250,
        leftWallFragmentCount3250 =
            line3250.leftBoundary3250.run3250.fragmentCount3250,
        rightWallFragmentCount3250 =
            line3250.rightBoundary3250.run3250.fragmentCount3250,
        leftHasDistinctOuterCompanion3250 =
            line3250.leftBoundary3250.hasDistinctOuterCompanion3250,
        rightHasDistinctOuterCompanion3250 =
            line3250.rightBoundary3250.hasDistinctOuterCompanion3250,
        leftClassifiedExterior3250 =
            line3250.leftBoundary3250.classifiedExterior3250,
        rightClassifiedExterior3250 =
            line3250.rightBoundary3250.classifiedExterior3250,
        filXAvailable3250 = filX3250.available3250,
        filXCompatible3250 = filXCompatible3250,
        expectedFilLeftXPx3250 = filX3250.leftXPx3250,
        expectedFilRightXPx3250 = filX3250.rightXPx3250,
        leftFilXResidualPx3250 = leftFilXResidualPx3250,
        rightFilXResidualPx3250 = rightFilXResidualPx3250,
        centerFilXResidualPx3250 = centerFilXResidualPx3250
    )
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
            val segmentDistance3250 =
                abs(a3250.sourceSegIndex3250 - b3250.sourceSegIndex3250)
            val sourcePointCount3250 =
                max(a3250.sourcePointCount3250, b3250.sourcePointCount3250)
            val consecutive3250 =
                segmentDistance3250 == 1 ||
                        (
                                sourcePointCount3250 > 1 &&
                                        segmentDistance3250 == sourcePointCount3250 - 1
                                )
            if (!consecutive3250) continue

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
                val run3250 = runs3250.firstOrNull() ?: return@any false
                pxToMm3250(
                    abs(q3250.p3250.x - p3250.p3250.x),
                    run3250.decisionPxPerMm3250
                ) <= run3250.sameGeometryDedupMm3250
            }
        if (!duplicate3250) unique3250 += p3250
    }

    return unique3250
}

private fun buildDenseRunsFromContacts3250(
    contacts3250: List<RadialHoleContactProposal3250>,
    side3250: Int,
    sourceByIndex3250: Map<Int, RadialHoleSourcePolyProposal3250>,
    maxSweepFrac3250: Float,
    expectedWidthPx3250: Float,
    input3250: RadialHoleWidthInputProposal3250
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
            orderContactsAlongSource3250(
                source3250,
                group3250,
                input3250
            )

        var cur3250 = ArrayList<RadialHoleContactProposal3250>()

        fun commit3250() {
            if (cur3250.isEmpty()) {
                cur3250 = ArrayList()
                return
            }

            val dense3250 =
                clipSourcePolyForRun3250(
                    source3250 = source3250,
                    contacts3250 = cur3250,
                    side3250 = side3250,
                    maxSweepFrac3250 = maxSweepFrac3250,
                    expectedWidthPx3250 = expectedWidthPx3250,
                    input3250 = input3250
                )

            if (dense3250.size >= 2) {
                val abruptFragments3250 =
                    splitDensePointsAtAbruptX3250(
                        points3250 = dense3250,
                        side3250 = side3250,
                        pxPerMm3250 = input3250.pxPerMmGuess3250,
                        maxAbruptJumpMm3250 = input3250.maxWallAbruptJumpMm3250
                    )

                for ((fragmentIndex3250, fragmentSector3250) in
                abruptFragments3250.withIndex()
                ) {
                    val fragmentPoints3250 = fragmentSector3250.points3250
                    if (fragmentPoints3250.size < 2) continue

                    val yMin3250 = fragmentPoints3250.minOf { it.p3250.y }
                    val yMax3250 = fragmentPoints3250.maxOf { it.p3250.y }
                    val fragmentContacts3250 =
                        cur3250.filter { contact3250 ->
                            contact3250.y3250.roundToInt() in
                                    yMin3250.roundToInt()..yMax3250.roundToInt()
                        }.ifEmpty { cur3250.toList() }
                    val firstSeg3250 =
                        fragmentPoints3250.minOf { it.sourceSegIndex3250 }
                    val baseTrackId3250 =
                        stableWallTrackId3250(
                            side3250 = side3250,
                            sourcePolyIndex3250 = sourceIndex3250,
                            sourceSegIndex3250 = firstSeg3250
                        )
                    val trackId3250 = 31 * baseTrackId3250 + fragmentIndex3250
                    val observedRayCount3250 =
                        fragmentContacts3250
                            .map { contact3250 ->
                                if (contact3250.rayIndex3250 >= 0) {
                                    "R${contact3250.rayIndex3250}"
                                } else {
                                    "T${contact3250.thetaDeg3250.roundToInt()}"
                                }
                            }
                            .distinct()
                            .size

                    out3250 += DenseWallRun3250(
                        side3250 = side3250,
                        sourcePolyIndex3250 = sourceIndex3250,
                        contacts3250 = fragmentContacts3250,
                        points3250 = fragmentPoints3250,
                        joinedCount3250 = 1,
                        trackId3250 = trackId3250,
                        fragmentCount3250 = 1,
                        decisionPxPerMm3250 = input3250.pxPerMmGuess3250,
                        sameGeometryDedupMm3250 = input3250.sameGeometryDedupMm3250,
                        fragments3250 =
                            listOf(
                                DenseWallFragmentTrace3250(
                                    fragmentTrackId3250 = trackId3250,
                                    sourcePolyIndex3250 = sourceIndex3250,
                                    sourceSegMin3250 = firstSeg3250,
                                    sourceSegMax3250 =
                                        fragmentPoints3250.maxOf {
                                            it.sourceSegIndex3250
                                        },
                                    yMin3250 = yMin3250,
                                    yMax3250 = yMax3250,
                                    observedRayCount3250 = observedRayCount3250,
                                    cutBeforeByXExcursion3250 =
                                        fragmentSector3250.cutBeforeByXExcursion3250,
                                    cutAfterByXExcursion3250 =
                                        fragmentSector3250.cutAfterByXExcursion3250
                                )
                            )
                    )
                }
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
                    cur3250 = c3250,
                    input3250 = input3250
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

/**
 * Separa excursiones laterales locales de X(Y), aunque ocupen pocas filas del
 * alto total. No usa percentiles ni proporciones del run.
 *
 * Para cada intervalo candidato toma contexto real anterior y posterior,
 * ajusta la continuación local que puentea el intervalo y mide el máximo
 * residual lateral en milímetros. Así una pendiente normal se conserva, pero
 * una salida y retorno como 10,11,14,18,14,11 se vuelve un sector propio.
 *
 * Los cortes producidos aquí son físicos e irreversibles: quedan registrados
 * en DenseWallFragmentTrace3250 y no pueden ser deshechos por glue.
 */
private fun splitDensePointsAtAbruptX3250(
    points3250: List<DensePoint3250>,
    side3250: Int,
    pxPerMm3250: Float,
    maxAbruptJumpMm3250: Float
): List<DenseWallXSector3250> {
    fun unsplit3250(): List<DenseWallXSector3250> =
        listOf(
            DenseWallXSector3250(
                points3250 = points3250,
                cutBeforeByXExcursion3250 = false,
                cutAfterByXExcursion3250 = false
            )
        )

    if (
        points3250.size < 7 ||
        !pxPerMm3250.isFinite() ||
        pxPerMm3250 <= 0.1f ||
        !maxAbruptJumpMm3250.isFinite() ||
        maxAbruptJumpMm3250 <= 0f
    ) {
        return unsplit3250()
    }

    val rows3250 =
        points3250
            .filter { it.p3250.x.isFinite() && it.p3250.y.isFinite() }
            .groupBy { it.p3250.y.roundToInt() }
            .mapNotNull { (yRow3250, rowPts3250) ->
                val x3250 =
                    if (side3250 < 0) {
                        rowPts3250.maxOfOrNull { it.p3250.x }
                    } else {
                        rowPts3250.minOfOrNull { it.p3250.x }
                    }
                x3250?.takeIf { it.isFinite() }?.let {
                    DenseWallRowSample3250(yRow3250, it)
                }
            }
            .sortedBy { it.yRow3250 }

    if (rows3250.size < 7) return unsplit3250()

    data class LocalFit3250(
        val meanY3250: Float,
        val meanX3250: Float,
        val slopeDxDy3250: Float,
        val rmsPx3250: Float
    ) {
        fun xAtY3250(y3250: Float): Float =
            meanX3250 + slopeDxDy3250 * (y3250 - meanY3250)
    }

    fun fitRows3250(samples3250: List<DenseWallRowSample3250>): LocalFit3250? {
        if (samples3250.size < 4) return null
        val meanY3250 = samples3250.map { it.yRow3250.toFloat() }.average().toFloat()
        val meanX3250 = samples3250.map { it.xMedian3250 }.average().toFloat()
        var covariance3250 = 0f
        var varianceY3250 = 0f
        for (sample3250 in samples3250) {
            val dy3250 = sample3250.yRow3250 - meanY3250
            covariance3250 += dy3250 * (sample3250.xMedian3250 - meanX3250)
            varianceY3250 += dy3250 * dy3250
        }
        if (varianceY3250 <= 1e-3f) return null
        val slope3250 = covariance3250 / varianceY3250
        val rmsPx3250 =
            kotlin.math.sqrt(
                samples3250.map { sample3250 ->
                    val predicted3250 =
                        meanX3250 +
                                slope3250 * (sample3250.yRow3250 - meanY3250)
                    val residual3250 = sample3250.xMedian3250 - predicted3250
                    residual3250 * residual3250
                }.average()
            ).toFloat()
        return LocalFit3250(meanY3250, meanX3250, slope3250, rmsPx3250)
    }

    data class Excursion3250(
        val firstIndex3250: Int,
        val lastIndex3250: Int,
        val maxResidualMm3250: Float,
        val isolationScore3250: Float
    )

    fun strongestExcursion3250(
        fromIndex3250: Int,
        toIndexExclusive3250: Int
    ): Excursion3250? {
        val contextRows3250 = 2
        val firstCandidate3250 = fromIndex3250 + contextRows3250
        val lastCandidateExclusive3250 = toIndexExclusive3250 - contextRows3250
        if (lastCandidateExclusive3250 <= firstCandidate3250) return null

        var best3250: Excursion3250? = null
        for (first3250 in firstCandidate3250 until lastCandidateExclusive3250) {
            for (last3250 in first3250 until lastCandidateExclusive3250) {
                val before3250 =
                    rows3250.subList(first3250 - contextRows3250, first3250)
                val after3250 =
                    rows3250.subList(last3250 + 1, last3250 + 1 + contextRows3250)
                val bridgeFit3250 = fitRows3250(before3250 + after3250) ?: continue

                // El contexto debe describir una sola continuación suave. Si no,
                // el intervalo no tiene base física suficiente para aislarse.
                val contextRmsMm3250 =
                    pxToMm3250(bridgeFit3250.rmsPx3250, pxPerMm3250)
                if (
                    !contextRmsMm3250.isFinite() ||
                    contextRmsMm3250 > maxAbruptJumpMm3250
                ) continue

                var maxResidualMmLocal3250 = 0f
                for (index3250 in first3250..last3250) {
                    val sample3250 = rows3250[index3250]
                    val residualMm3250 =
                        pxToMm3250(
                            abs(
                                sample3250.xMedian3250 -
                                        bridgeFit3250.xAtY3250(
                                            sample3250.yRow3250.toFloat()
                                        )
                            ),
                            pxPerMm3250
                        )
                    if (!residualMm3250.isFinite()) continue
                    maxResidualMmLocal3250 =
                        max(maxResidualMmLocal3250, residualMm3250)
                }

                if (maxResidualMmLocal3250 <= maxAbruptJumpMm3250) continue

                val candidateLength3250 = last3250 - first3250 + 1
                // Favorece el intervalo físicamente aislado con contexto más
                // limpio y evita extenderlo por muchas filas ya retornadas.
                // La penalización escala con el mismo umbral en mm; no depende
                // del alto total ni de un percentil del run.
                val isolationScore3250 =
                    maxResidualMmLocal3250 -
                            2f * contextRmsMm3250 -
                            maxAbruptJumpMm3250 * 0.04f * candidateLength3250
                val candidate3250 =
                    Excursion3250(
                        firstIndex3250 = first3250,
                        lastIndex3250 = last3250,
                        maxResidualMm3250 = maxResidualMmLocal3250,
                        isolationScore3250 = isolationScore3250
                    )
                val currentBest3250 = best3250
                val bestLength3250 =
                    currentBest3250?.let {
                        it.lastIndex3250 - it.firstIndex3250 + 1
                    } ?: Int.MAX_VALUE
                if (
                    currentBest3250 == null ||
                    candidate3250.isolationScore3250 >
                    currentBest3250.isolationScore3250 + 1e-4f ||
                    (
                            abs(
                                candidate3250.isolationScore3250 -
                                        currentBest3250.isolationScore3250
                            ) <= 1e-4f &&
                                    candidateLength3250 < bestLength3250
                            )
                ) {
                    best3250 = candidate3250
                }
            }
        }
        return best3250
    }

    val excursions3250 = ArrayList<Excursion3250>()

    fun collectExcursions3250(from3250: Int, toExclusive3250: Int) {
        val excursion3250 =
            strongestExcursion3250(from3250, toExclusive3250) ?: return
        excursions3250 += excursion3250
        collectExcursions3250(from3250, excursion3250.firstIndex3250)
        collectExcursions3250(excursion3250.lastIndex3250 + 1, toExclusive3250)
    }

    collectExcursions3250(0, rows3250.size)
    if (excursions3250.isEmpty()) return unsplit3250()

    val orderedExcursions3250 = excursions3250.sortedBy { it.firstIndex3250 }
    val rowSectors3250 = ArrayList<Triple<IntRange, Boolean, Boolean>>()
    var nextIndex3250 = 0
    for (excursion3250 in orderedExcursions3250) {
        if (nextIndex3250 < excursion3250.firstIndex3250) {
            rowSectors3250 +=
                Triple(
                    nextIndex3250 until excursion3250.firstIndex3250,
                    nextIndex3250 > 0,
                    true
                )
        }
        rowSectors3250 +=
            Triple(
                excursion3250.firstIndex3250..excursion3250.lastIndex3250,
                true,
                true
            )
        nextIndex3250 = excursion3250.lastIndex3250 + 1
    }
    if (nextIndex3250 < rows3250.size) {
        rowSectors3250 +=
            Triple(nextIndex3250 until rows3250.size, true, false)
    }

    return rowSectors3250.mapNotNull { (range3250, cutBefore3250, cutAfter3250) ->
        val acceptedRows3250 =
            range3250.map { rows3250[it].yRow3250 }.toHashSet()
        val sectorPoints3250 =
            points3250.filter { it.p3250.y.roundToInt() in acceptedRows3250 }
        sectorPoints3250.takeIf { it.size >= 2 }?.let {
            DenseWallXSector3250(
                points3250 = it,
                cutBeforeByXExcursion3250 = cutBefore3250,
                cutAfterByXExcursion3250 = cutAfter3250
            )
        }
    }.ifEmpty { unsplit3250() }
}

private fun stableWallTrackId3250(
    side3250: Int,
    sourcePolyIndex3250: Int,
    sourceSegIndex3250: Int
): Int {
    var hash3250 = 17
    hash3250 = 31 * hash3250 + side3250
    hash3250 = 31 * hash3250 + sourcePolyIndex3250
    hash3250 = 31 * hash3250 + sourceSegIndex3250
    return hash3250
}

private fun isClosedSourcePoly3250(
    source3250: RadialHoleSourcePolyProposal3250,
    pxPerMm3250: Float,
    endpointToleranceMm3250: Float
): Boolean {
    val pts3250 = source3250.pointsLocal3250
    if (pts3250.size < 3) return false

    val segmentLengths3250 =
        (0 until pts3250.lastIndex)
            .map { index3250 -> dist3250(pts3250[index3250], pts3250[index3250 + 1]) }
            .filter { it.isFinite() && it > 0f }
    val medianSegment3250 = medianFloat3250(segmentLengths3250)
    if (!medianSegment3250.isFinite()) return false

    val endpointDistanceMm3250 =
        pxToMm3250(dist3250(pts3250.first(), pts3250.last()), pxPerMm3250)
    val medianSegmentMm3250 = pxToMm3250(medianSegment3250, pxPerMm3250)
    return endpointDistanceMm3250.isFinite() &&
            medianSegmentMm3250.isFinite() &&
            endpointDistanceMm3250 <=
            max(endpointToleranceMm3250, medianSegmentMm3250 * 2.5f)
}

private fun orderContactsAlongSource3250(
    source3250: RadialHoleSourcePolyProposal3250,
    contacts3250: List<RadialHoleContactProposal3250>,
    input3250: RadialHoleWidthInputProposal3250
): List<RadialHoleContactProposal3250> {
    val linear3250 =
        contacts3250.sortedWith(
            compareBy<RadialHoleContactProposal3250> { it.sourceSegIndex3250 }
                .thenBy { it.thetaDeg3250 }
        )
    val n3250 = source3250.pointsLocal3250.size
    if (
        !isClosedSourcePoly3250(
            source3250,
            input3250.pxPerMmGuess3250,
            input3250.closedPolylineEndpointTolMm3250
        ) ||
        linear3250.size < 2 ||
        n3250 < 3
    ) {
        return linear3250
    }

    val segments3250 =
        linear3250.map { floorMod3250(it.sourceSegIndex3250, n3250) }
            .distinct()
            .sorted()
    if (segments3250.size < 2) return linear3250

    val gapIndex3250 =
        segments3250.indices.maxByOrNull { index3250 ->
            val current3250 = segments3250[index3250]
            val next3250 = segments3250[(index3250 + 1) % segments3250.size]
            floorMod3250(next3250 - current3250, n3250)
        } ?: return linear3250
    val startSeg3250 = segments3250[(gapIndex3250 + 1) % segments3250.size]

    return linear3250.sortedWith(
        compareBy<RadialHoleContactProposal3250> {
            floorMod3250(it.sourceSegIndex3250 - startSeg3250, n3250)
        }.thenBy { it.thetaDeg3250 }
    )
}

private fun boundaryRowSamplesForRun3250(
    run3250: DenseWallRun3250
): List<DenseWallRowSample3250> =
    run3250.points3250
        .filter { it.p3250.x.isFinite() && it.p3250.y.isFinite() }
        .groupBy { it.p3250.y.roundToInt() }
        .mapNotNull { (yRow3250, rowPts3250) ->
            val x3250 =
                if (run3250.side3250 < 0) {
                    rowPts3250.maxOfOrNull { it.p3250.x }
                } else {
                    rowPts3250.minOfOrNull { it.p3250.x }
                }

            x3250?.takeIf { it.isFinite() }?.let {
                DenseWallRowSample3250(
                    yRow3250 = yRow3250,
                    xMedian3250 = it
                )
            }
        }
        .sortedBy { it.yRow3250 }

private fun representativeBoundaryX3250(
    run3250: DenseWallRun3250
): Float =
    medianFloat3250(
        boundaryRowSamplesForRun3250(run3250).map { it.xMedian3250 }
    )

private data class DenseWallLocalFit3250(
    val slopeDxDy3250: Float,
    val interceptX3250: Float,
    val rmsPx3250: Float
) {
    fun xAtY3250(y3250: Float): Float =
        slopeDxDy3250 * y3250 + interceptX3250
}

private data class DistinctParallelWallPair3250(
    val firstTrackId3250: Int,
    val secondTrackId3250: Int,
    val firstIsExterior3250: Boolean
)

private data class DenseWallJoinCandidate3250(
    val trackIndex3250: Int,
    val residualPx3250: Float,
    val yGapPx3250: Float,
    val score3250: Float,
    val upperFragmentTrackId3250: Int,
    val lowerFragmentTrackId3250: Int,
    val yFrom3250: Float,
    val yTo3250: Float
)

private fun localBoundaryFit3250(
    run3250: DenseWallRun3250,
    atBottom3250: Boolean,
    maxSamples3250: Int = 12
): DenseWallLocalFit3250? {
    val all3250 = boundaryRowSamplesForRun3250(run3250)
    if (all3250.size < 4) return null

    val samples3250 =
        if (atBottom3250) {
            all3250.takeLast(maxSamples3250)
        } else {
            all3250.take(maxSamples3250)
        }

    if (samples3250.size < 4) return null

    val meanY3250 = samples3250.map { it.yRow3250.toFloat() }.average().toFloat()
    val meanX3250 = samples3250.map { it.xMedian3250 }.average().toFloat()
    var covariance3250 = 0f
    var varianceY3250 = 0f

    for (sample3250 in samples3250) {
        val dy3250 = sample3250.yRow3250.toFloat() - meanY3250
        covariance3250 += dy3250 * (sample3250.xMedian3250 - meanX3250)
        varianceY3250 += dy3250 * dy3250
    }

    if (varianceY3250 <= 1e-3f) return null

    val slope3250 = covariance3250 / varianceY3250
    val intercept3250 = meanX3250 - slope3250 * meanY3250
    val rms3250 =
        kotlin.math.sqrt(
            samples3250
                .map { sample3250 ->
                    val residual3250 =
                        sample3250.xMedian3250 -
                                (slope3250 * sample3250.yRow3250 + intercept3250)
                    residual3250 * residual3250
                }
                .average()
        ).toFloat()

    return DenseWallLocalFit3250(
        slopeDxDy3250 = slope3250,
        interceptX3250 = intercept3250,
        rmsPx3250 = rms3250
    )
}

private fun boundaryExpectedXAtY3250(
    boundary3250: IndexedBoundarySupport3250,
    y3250: Float
): Float? {
    val rows3250 =
        boundary3250.boundarySupportPts3250.sortedBy { it.p3250.y }
    if (rows3250.isEmpty()) return null

    rows3250.minByOrNull { abs(it.p3250.y - y3250) }
        ?.takeIf { it.p3250.y.roundToInt() == y3250.roundToInt() }
        ?.let { return it.p3250.x }

    val below3250 = rows3250.lastOrNull { it.p3250.y < y3250 } ?: return null
    val above3250 = rows3250.firstOrNull { it.p3250.y > y3250 } ?: return null
    val dy3250 = above3250.p3250.y - below3250.p3250.y
    if (dy3250 <= 1e-3f) return null
    if (
        pxToMm3250(dy3250, boundary3250.run3250.decisionPxPerMm3250) >
        boundary3250.maxProjectionGapMm3250
    ) return null

    val interpolationAllowed3250 =
        above3250.p3250.y.roundToInt() - below3250.p3250.y.roundToInt() <= 1 ||
                boundary3250.run3250.fragments3250.any { fragment3250 ->
                    below3250.p3250.y.roundToInt() >= fragment3250.yMin3250.roundToInt() &&
                            above3250.p3250.y.roundToInt() <= fragment3250.yMax3250.roundToInt()
                } ||
                boundary3250.run3250.validatedJoins3250.any { join3250 ->
                    below3250.p3250.y.roundToInt() >= join3250.yFrom3250.roundToInt() &&
                            above3250.p3250.y.roundToInt() <= join3250.yTo3250.roundToInt()
                }

    if (!interpolationAllowed3250) return null

    val t3250 = ((y3250 - below3250.p3250.y) / dy3250).coerceIn(0f, 1f)
    return below3250.p3250.x +
            (above3250.p3250.x - below3250.p3250.x) * t3250
}

private fun fragmentTraceForJoin3250(
    run3250: DenseWallRun3250,
    bottom3250: Boolean
): DenseWallFragmentTrace3250? =
    if (bottom3250) {
        run3250.fragments3250.maxByOrNull { it.yMax3250 }
    } else {
        run3250.fragments3250.minByOrNull { it.yMin3250 }
    }

private fun curveContinuationCandidate3250(
    trackIndex3250: Int,
    track3250: DenseWallRun3250,
    fragment3250: DenseWallRun3250,
    input3250: RadialHoleWidthInputProposal3250
): DenseWallJoinCandidate3250? {
    if (track3250.side3250 != fragment3250.side3250) return null

    // Dos trayectorias presentes en las mismas Y son arcos paralelos, no una
    // interrupcion vertical de la misma curva.
    if (track3250.yMax3250.roundToInt() >= fragment3250.yMin3250.roundToInt()) {
        return null
    }

    val upperTrace3250 = fragmentTraceForJoin3250(track3250, bottom3250 = true)
        ?: return null
    val lowerTrace3250 = fragmentTraceForJoin3250(fragment3250, bottom3250 = false)
        ?: return null

    // Una excursión X no es una oclusión ni una falta de impactos. El corte
    // expresa que ambos sectores no pertenecen al mismo recorrido y jamás se
    // reabre, aunque sus extremos vuelvan a una X compatible.
    if (
        upperTrace3250.cutAfterByXExcursion3250 ||
        lowerTrace3250.cutBeforeByXExcursion3250
    ) {
        return null
    }

    val minFragmentSpanMm3250 =
        input3250.hboxInnerMm3250 *
                input3250.minWallYSpanHboxFrac3250 * 0.5f

    if (
        pxToMm3250(
            upperTrace3250.yMax3250 - upperTrace3250.yMin3250,
            input3250.pxPerMmGuess3250
        ) < minFragmentSpanMm3250 ||
        pxToMm3250(
            lowerTrace3250.yMax3250 - lowerTrace3250.yMin3250,
            input3250.pxPerMmGuess3250
        ) < minFragmentSpanMm3250 ||
        upperTrace3250.observedRayCount3250 < 2 ||
        lowerTrace3250.observedRayCount3250 < 2
    ) {
        return null
    }

    val yGap3250 = lowerTrace3250.yMin3250 - upperTrace3250.yMax3250
    val maxGapYMm3250 =
        input3250.hboxInnerMm3250 *
                cappedPositive3250(
                    input3250.maxProjectionFrac3250,
                    MAX_RELATIVE_TOLERANCE_FRAC3250
                )
    val yGapMm3250 = pxToMm3250(yGap3250, input3250.pxPerMmGuess3250)
    if (
        !yGapMm3250.isFinite() ||
        yGapMm3250 < 0f ||
        yGapMm3250 > maxGapYMm3250
    ) {
        return null
    }

    val upperFit3250 =
        localBoundaryFit3250(track3250, atBottom3250 = true) ?: return null
    val lowerFit3250 =
        localBoundaryFit3250(fragment3250, atBottom3250 = false) ?: return null

    val maxResidualMm3250 = effectiveCurveResidualMm3250(input3250)

    if (
        pxToMm3250(upperFit3250.rmsPx3250, input3250.pxPerMmGuess3250) >
        min(maxResidualMm3250, input3250.maxWallLineRmsMm3250) ||
        pxToMm3250(lowerFit3250.rmsPx3250, input3250.pxPerMmGuess3250) >
        min(maxResidualMm3250, input3250.maxWallLineRmsMm3250)
    ) {
        return null
    }

    // La continuacion debe cerrar en ambos sentidos. Esto impide que una X
    // mediana cercana autorice el salto lateral hacia otra curva.
    val forwardResidual3250 =
        abs(
            upperFit3250.xAtY3250(lowerTrace3250.yMin3250) -
                    lowerFit3250.xAtY3250(lowerTrace3250.yMin3250)
        )
    val backwardResidual3250 =
        abs(
            lowerFit3250.xAtY3250(upperTrace3250.yMax3250) -
                    upperFit3250.xAtY3250(upperTrace3250.yMax3250)
        )
    val residualPx3250 = max(forwardResidual3250, backwardResidual3250)
    val residualMm3250 =
        pxToMm3250(residualPx3250, input3250.pxPerMmGuess3250)
    if (!residualMm3250.isFinite() || residualMm3250 > maxResidualMm3250) {
        return null
    }

    val directionDot3250 =
        dotNorm3250(
            upperFit3250.slopeDxDy3250,
            1f,
            lowerFit3250.slopeDxDy3250,
            1f
        )
    if (!directionDot3250.isFinite() || directionDot3250 < 0.94f) return null

    // Si ambos fragmentos provienen de la misma polilinea, la secuencia de
    // segmentos tambien debe ser precedente/antecedente, nunca un salto largo.
    if (upperTrace3250.sourcePolyIndex3250 == lowerTrace3250.sourcePolyIndex3250) {
        val segGap3250 =
            min(
                abs(lowerTrace3250.sourceSegMin3250 - upperTrace3250.sourceSegMax3250),
                abs(upperTrace3250.sourceSegMin3250 - lowerTrace3250.sourceSegMax3250)
            )
        if (segGap3250 > 60) return null
    }

    val score3250 =
        residualMm3250 / maxResidualMm3250 +
                (1f - directionDot3250) * 3f +
                yGapMm3250 / maxGapYMm3250

    return DenseWallJoinCandidate3250(
        trackIndex3250 = trackIndex3250,
        residualPx3250 = residualPx3250,
        yGapPx3250 = yGap3250,
        score3250 = score3250,
        upperFragmentTrackId3250 = upperTrace3250.fragmentTrackId3250,
        lowerFragmentTrackId3250 = lowerTrace3250.fragmentTrackId3250,
        yFrom3250 = upperTrace3250.yMax3250,
        yTo3250 = lowerTrace3250.yMin3250
    )
}

/**
 * Convierte fragmentos observados en pistas X(Y). Solo une una interrupcion
 * vertical cuando ambos extremos proyectan la misma curva con residuo fisico
 * <= 0,3 mm, direccion compatible e identidad radial suficiente.
 */
private fun glueDenseWallTracks3250(
    fragments3250: List<DenseWallRun3250>,
    input3250: RadialHoleWidthInputProposal3250
): List<DenseWallRun3250> {
    if (fragments3250.size <= 1) return fragments3250

    val tracks3250 = ArrayList<DenseWallRun3250>()

    val ordered3250 =
        fragments3250.sortedWith(
            compareBy<DenseWallRun3250> { it.yMin3250 }
                .thenBy { representativeBoundaryX3250(it) }
        )

    for (fragment3250 in ordered3250) {
        val continuation3250 =
            tracks3250.indices
                .mapNotNull { index3250 ->
                    curveContinuationCandidate3250(
                        trackIndex3250 = index3250,
                        track3250 = tracks3250[index3250],
                        fragment3250 = fragment3250,
                        input3250 = input3250
                    )
                }
                .minWithOrNull(
                    compareBy<DenseWallJoinCandidate3250> { it.score3250 }
                        .thenBy { it.residualPx3250 }
                        .thenBy { it.yGapPx3250 }
                )

        if (continuation3250 == null) {
            tracks3250 += fragment3250
            continue
        }

        val compatibleIndex3250 = continuation3250.trackIndex3250
        val track3250 = tracks3250[compatibleIndex3250]
        val mergedPoints3250 =
            (track3250.points3250 + fragment3250.points3250)
                .distinctBy {
                    Triple(
                        it.sourcePolyIndex3250,
                        it.sourceSegIndex3250,
                        it.side3250
                    )
                }

        val mergedContacts3250 =
            (track3250.contacts3250 + fragment3250.contacts3250)
                .distinctBy {
                    listOf(
                        it.sourcePolyIndex3250,
                        it.sourceSegIndex3250,
                        it.hitRank3250,
                        it.rayIndex3250
                    )
                }

        tracks3250[compatibleIndex3250] =
            DenseWallRun3250(
                side3250 = track3250.side3250,
                sourcePolyIndex3250 = track3250.sourcePolyIndex3250,
                contacts3250 = mergedContacts3250,
                points3250 = mergedPoints3250,
                joinedCount3250 =
                    track3250.joinedCount3250 + fragment3250.joinedCount3250,
                trackId3250 = track3250.trackId3250,
                fragmentCount3250 =
                    track3250.fragmentCount3250 + fragment3250.fragmentCount3250,
                fragments3250 =
                    (track3250.fragments3250 + fragment3250.fragments3250)
                        .distinctBy { it.fragmentTrackId3250 },
                validatedJoins3250 =
                    track3250.validatedJoins3250 +
                            fragment3250.validatedJoins3250 +
                            DenseWallValidatedJoin3250(
                                upperFragmentTrackId3250 =
                                    continuation3250.upperFragmentTrackId3250,
                                lowerFragmentTrackId3250 =
                                    continuation3250.lowerFragmentTrackId3250,
                                yFrom3250 = continuation3250.yFrom3250,
                                yTo3250 = continuation3250.yTo3250,
                                residualPx3250 = continuation3250.residualPx3250
                            ),
                decisionPxPerMm3250 = track3250.decisionPxPerMm3250,
                sameGeometryDedupMm3250 = track3250.sameGeometryDedupMm3250
            )
    }

    return tracks3250
}

private fun canContinueDenseRadialRun3250(
    source3250: RadialHoleSourcePolyProposal3250,
    prev3250: RadialHoleContactProposal3250,
    cur3250: RadialHoleContactProposal3250,
    input3250: RadialHoleWidthInputProposal3250
): Boolean {
    val n3250 = source3250.pointsLocal3250.size
    val previousSeg3250 = floorMod3250(prev3250.sourceSegIndex3250, n3250)
    val currentSeg3250 = floorMod3250(cur3250.sourceSegIndex3250, n3250)
    val linearSegGap3250 = abs(currentSeg3250 - previousSeg3250)
    val segGap3250 =
        if (
            isClosedSourcePoly3250(
                source3250,
                input3250.pxPerMmGuess3250,
                input3250.closedPolylineEndpointTolMm3250
            ) && n3250 > 1
        ) {
            min(linearSegGap3250, n3250 - linearSegGap3250)
        } else {
            linearSegGap3250
        }
    if (segGap3250 > 45) return false

    val thetaGap3250 = angularDistanceDeg3250(prev3250.thetaDeg3250, cur3250.thetaDeg3250)
    if (thetaGap3250 > 8f) return false

    val endpointDist3250 =
        dist3250(
            PointF(prev3250.x3250, prev3250.y3250),
            PointF(cur3250.x3250, cur3250.y3250)
        )
    val endpointDistanceMm3250 =
        pxToMm3250(endpointDist3250, input3250.pxPerMmGuess3250)
    if (
        !endpointDistanceMm3250.isFinite() ||
        endpointDistanceMm3250 > input3250.maxRadialContactGapMm3250
    ) {
        return false
    }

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

private fun clipSourcePolyForRun3250(
    source3250: RadialHoleSourcePolyProposal3250,
    contacts3250: List<RadialHoleContactProposal3250>,
    side3250: Int,
    maxSweepFrac3250: Float,
    expectedWidthPx3250: Float,
    input3250: RadialHoleWidthInputProposal3250
): List<DensePoint3250> {
    val pts3250 = source3250.pointsLocal3250
    if (pts3250.size < 2 || contacts3250.isEmpty()) return emptyList()

    val n3250 = pts3250.size
    val effectiveSweepFrac3250 =
        cappedPositive3250(
            value3250 = maxSweepFrac3250,
            hardMax3250 = MAX_RELATIVE_TOLERANCE_FRAC3250
        )

    // Presupuesto espacial, independiente de cómo el extractor haya partido o
    // densificado la polilínea. Con CHAIN_APPROX_NONE cada paso es de un píxel;
    // ceil evita que la cuantización vuelva el contexto menor que el 8 % físico.
    // El núcleo entre contactos siempre se conserva: ya fue autorizado por
    // identidad de polilínea/segmento y por canContinueDenseRadialRun3250.
    val maxExtraPointCount3250 =
        ceil(expectedWidthPx3250 * effectiveSweepFrac3250)
            .toInt()
            .coerceAtLeast(0)

    val contactSegments3250 =
        contacts3250
            .map { floorMod3250(it.sourceSegIndex3250, n3250) }
            .distinct()
            .sorted()
    if (contactSegments3250.isEmpty()) return emptyList()

    val selectedIndices3250: List<Int> =
        if (
            isClosedSourcePoly3250(
                source3250,
                input3250.pxPerMmGuess3250,
                input3250.closedPolylineEndpointTolMm3250
            )
        ) {
            val gapIndex3250 =
                contactSegments3250.indices.maxByOrNull { index3250 ->
                    val current3250 = contactSegments3250[index3250]
                    val next3250 =
                        contactSegments3250[(index3250 + 1) % contactSegments3250.size]
                    floorMod3250(next3250 - current3250, n3250)
                } ?: return emptyList()
            val start3250 =
                contactSegments3250[(gapIndex3250 + 1) % contactSegments3250.size]
            val end3250 = contactSegments3250[gapIndex3250]
            val coreCount3250 = floorMod3250(end3250 - start3250, n3250) + 1
            val availablePad3250 =
                min(maxExtraPointCount3250, (n3250 - coreCount3250).coerceAtLeast(0))
            val beforePad3250 = availablePad3250 / 2
            val afterPad3250 = availablePad3250 - beforePad3250
            val paddedStart3250 = floorMod3250(start3250 - beforePad3250, n3250)
            val count3250 = coreCount3250 + beforePad3250 + afterPad3250
            (0 until count3250).map { offset3250 ->
                floorMod3250(paddedStart3250 + offset3250, n3250)
            }
        } else {
            val minSeg3250 = contactSegments3250.first()
            val maxSeg3250 = contactSegments3250.last()
            val availablePad3250 = maxExtraPointCount3250
            val beforePad3250 = min(minSeg3250, availablePad3250 / 2)
            val afterRoom3250 = n3250 - 1 - maxSeg3250
            val afterPad3250 =
                min(afterRoom3250, availablePad3250 - beforePad3250)
            ((minSeg3250 - beforePad3250)..(maxSeg3250 + afterPad3250)).toList()
        }

    val out3250 = ArrayList<DensePoint3250>()
    for (i3250 in selectedIndices3250) {
        val p3250 = pts3250[i3250]
        if (!p3250.x.isFinite() || !p3250.y.isFinite()) continue
        out3250 += DensePoint3250(
            p3250 = PointF(p3250.x, p3250.y),
            sourcePolyIndex3250 = source3250.sourcePolyIndex3250,
            sourceSegIndex3250 = i3250,
            side3250 = side3250,
            sourcePointCount3250 = n3250
        )
    }

    return out3250
}

/** Recupera el contacto radial trazable más próximo al punto denso elegido. */
private fun nearestContactForDensePoint3250(
    contacts3250: List<RadialHoleContactProposal3250>,
    densePoint3250: DensePoint3250?
): RadialHoleContactProposal3250? {
    val dp3250 = densePoint3250 ?: return null
    return contacts3250
        .filter { it.sourcePolyIndex3250 == dp3250.sourcePolyIndex3250 }
        .minByOrNull { abs(it.sourceSegIndex3250 - dp3250.sourceSegIndex3250) }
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

fun radialHoleWidthRowProbeLogLine3250(
    probe3250: RadialHoleWidthRowProbe3250
): String =
    "RADIAL_HOLE_ROW_PROBE3250[${probe3250.eye3250}] " +
            "dyPupil=${fmt13250(probe3250.dyFromPupilPx3250)} " +
            "y=${fmt13250(probe3250.yPx3250)} " +
            "left=${fmt13250(probe3250.leftInnerWallX3250)} " +
            "right=${fmt13250(probe3250.rightInnerWallX3250)} " +
            "width=${fmt13250(probe3250.widthPx3250)} " +
            "pxmm=${fmt33250(probe3250.pxPerMmFromWidth3250)} " +
            "wErrFrac=${fmt33250(probe3250.widthErrFrac3250)} " +
            "shape=${fmt33250(probe3250.leftColumnShapeQuality3250)}/" +
            "${fmt33250(probe3250.rightColumnShapeQuality3250)} " +
            "support=${fmt33250(probe3250.support3250)} " +
            "strict=${probe3250.strictValid3250} " +
            "probeable=${probe3250.probeable3250} " +
            "poly=${probe3250.leftSourcePolyIndex3250}/" +
            "${probe3250.rightSourcePolyIndex3250} " +
            "seg=${probe3250.leftSourceSegIndex3250}/" +
            "${probe3250.rightSourceSegIndex3250} " +
            "track=${probe3250.leftWallTrackId3250}/" +
            "${probe3250.rightWallTrackId3250} " +
            "wallY=${fmt13250(probe3250.leftWallYMin3250)}.." +
            "${fmt13250(probe3250.leftWallYMax3250)}/" +
            "${fmt13250(probe3250.rightWallYMin3250)}.." +
            "${fmt13250(probe3250.rightWallYMax3250)} " +
            "interp=${probe3250.leftEndpointInterpolated3250}/" +
            "${probe3250.rightEndpointInterpolated3250} " +
            "wallRows=${probe3250.leftWallObservedRows3250}/" +
            "${probe3250.rightWallObservedRows3250} " +
            "fragments=${probe3250.leftWallFragmentCount3250}/" +
            "${probe3250.rightWallFragmentCount3250} " +
            "hasOuterCompanion=${probe3250.leftHasDistinctOuterCompanion3250}/" +
            "${probe3250.rightHasDistinctOuterCompanion3250} " +
            "classifiedExterior=${probe3250.leftClassifiedExterior3250}/" +
            "${probe3250.rightClassifiedExterior3250} " +
            "reason=${probe3250.reason3250}"

fun pxPerMmFromRadialHoleWidthCandidate3250(
    candidate3250: RadialHoleWidthCandidate3250?,
    hboxInnerMm3250: Float
): Float {
    val widthPx3250 = candidate3250?.widthPx3250 ?: return Float.NaN
    if (!widthPx3250.isFinite() || widthPx3250 <= 0f) return Float.NaN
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
            "leftLimitX=${fmt13250(candidate3250.leftInnerWallX3250)} " +
            "rightLimitX=${fmt13250(candidate3250.rightInnerWallX3250)} " +
            "filExpectedX=${fmt13250(candidate3250.expectedFilLeftXPx3250)}/" +
            "${fmt13250(candidate3250.expectedFilRightXPx3250)} " +
            "filXResidual=${fmt13250(candidate3250.leftFilXResidualPx3250)}/" +
            "${fmt13250(candidate3250.rightFilXResidualPx3250)} " +
            "filCenterXResidual=${fmt13250(candidate3250.centerFilXResidualPx3250)} " +
            "filXCompatible=${candidate3250.filXCompatible3250} " +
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
            "track=${candidate3250.leftWallTrackId3250}/${candidate3250.rightWallTrackId3250} " +
            "interp=${candidate3250.leftEndpointInterpolated3250}/${candidate3250.rightEndpointInterpolated3250} " +
            "fragments=${candidate3250.leftWallFragmentCount3250}/${candidate3250.rightWallFragmentCount3250} " +
            "hasOuterCompanion=${candidate3250.leftHasDistinctOuterCompanion3250}/${candidate3250.rightHasDistinctOuterCompanion3250} " +
            "classifiedExterior=${candidate3250.leftClassifiedExterior3250}/${candidate3250.rightClassifiedExterior3250} " +
            "rowSupport=${candidate3250.rowSupportLeft3250}/${candidate3250.rowSupportRight3250} " +
            "sameXSpan=${fmt13250(candidate3250.leftColumnYSpanPx3250)}/${fmt13250(candidate3250.rightColumnYSpanPx3250)} " +
            "minSameXSpan=${fmt13250(candidate3250.minRequiredWallYSpanPx3250)} " +
            "sameXRows=${candidate3250.leftColumnDistinctYRows3250}/${candidate3250.rightColumnDistinctYRows3250} " +
            "sameXCoverage=${fmt33250(candidate3250.leftColumnCoverage3250)}/${fmt33250(candidate3250.rightColumnCoverage3250)} " +
            "hitRank=${candidate3250.leftHitRank3250}/${candidate3250.rightHitRank3250} " +
            "skippedHits=${candidate3250.skippedHits3250} " +
            "filShapeAvailable=${candidate3250.filShapeAvailable3250} " +
            "filShapeCompatible=${candidate3250.filShapeCompatible3250} " +
            "filShapeScore=${fmt33250(candidate3250.filShapeScore3250)} " +
            "filShapeCoverage=${fmt33250(candidate3250.filShapeCoverage3250)} " +
            "filShapeSectors=${candidate3250.filShapeMatchedSectors3250}/12 " +
            "filShapeMedianResidualPx=${fmt33250(candidate3250.filShapeMedianResidualPx3250)} " +
            "shapeQ=${fmt33250(candidate3250.leftColumnShapeQuality3250)}/${fmt33250(candidate3250.rightColumnShapeQuality3250)} " +
            "yPathRatio=${fmt33250(candidate3250.leftColumnYPathRatio3250)}/${fmt33250(candidate3250.rightColumnYPathRatio3250)} " +
            "yDirChanges=${candidate3250.leftColumnYDirectionChanges3250}/${candidate3250.rightColumnYDirectionChanges3250} " +
            "rowMultiplicity=${fmt33250(candidate3250.leftColumnRowMultiplicity3250)}/${fmt33250(candidate3250.rightColumnRowMultiplicity3250)} " +
            "maxRowJumpX=${fmt33250(candidate3250.leftColumnMaxRowJumpXPx3250)}/${fmt33250(candidate3250.rightColumnMaxRowJumpXPx3250)} " +
            "lineRms=${fmt33250(candidate3250.leftColumnLineRmsPx3250)}/${fmt33250(candidate3250.rightColumnLineRmsPx3250)} " +
            "medianW=${fmt13250(candidate3250.observedMedianWidthPx3250)} " +
            "medianWErr=${fmt13250(candidate3250.widthFromMedianErrPx3250)} " +
            "rowProbes=${candidate3250.rowProbes3250.size} " +
            "support=${fmt33250(candidate3250.leftSupport3250)}/${fmt33250(candidate3250.rightSupport3250)} " +
            "conf=${fmt33250(candidate3250.confidence3250)} " +
            "theta=${fmt13250(candidate3250.leftThetaDeg3250)}/${fmt13250(candidate3250.rightThetaDeg3250)} " +
            "poly=${candidate3250.leftSourcePolyIndex3250}/${candidate3250.rightSourcePolyIndex3250} " +
            "seg=${candidate3250.leftSourceSegIndex3250}/${candidate3250.rightSourceSegIndex3250} " +
            "thetaMode=${candidate3250.thetaBandMode3250} " +
            "selectedForMetrics=${candidate3250.selectedForMetrics3250} " +
            "reason=${candidate3250.reason3250}"
}

/**
 * Log de selección que no colapsa candidatos construidos en `no_candidate`.
 * Ningún candidato no estricto queda autorizado para métricas por este log.
 */
fun radialHoleWidthSelectionLogLine3250(
    selection3250: RadialHoleWidthSelection3250
): String {
    val strictCount3250 = selection3250.candidates3250.count { it.valid3250 }
    val probeableCount3250 = selection3250.rowProbes3250.count { it.probeable3250 }
    val reasons3250 =
        selection3250.candidates3250
            .groupingBy { it.reason3250 }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .joinToString(separator = ",", limit = 8) { (reason3250, count3250) ->
                "$reason3250:$count3250"
            }
            .ifBlank { "none" }

    return "RADIAL_HOLE_WIDTH_SELECTION3250 " +
            "valid=${selection3250.valid3250} " +
            "selectedForMetrics=${selection3250.selectedForMetrics3250} " +
            "built=${selection3250.candidates3250.size} " +
            "strict=$strictCount3250 " +
            "probeable=$probeableCount3250 " +
            "buildReason=${selection3250.buildReason3250} " +
            "reasons=$reasons3250 " +
            "selectionReason=${selection3250.reason3250}"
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

private fun basicInputOk3250(input3250: RadialHoleWidthInputProposal3250): Boolean =
    input3250.eye3250.isNotBlank() &&
            input3250.pupilX3250.isFinite() &&
            input3250.pupilY3250.isFinite() &&
            input3250.midlineX3250.isFinite() &&
            input3250.hboxInnerMm3250.isFinite() &&
            input3250.hboxInnerMm3250 > 1f &&
            input3250.pxPerMmGuess3250.isFinite() &&
            input3250.pxPerMmGuess3250 > 0.1f &&
            input3250.widthTolFrac3250.isFinite() &&
            input3250.widthTolFrac3250 > 0f &&
            input3250.widthSearchTolFrac3250.isFinite() &&
            input3250.widthSearchTolFrac3250 > 0f &&
            input3250.expectedYTolMm3250.isFinite() &&
            input3250.expectedYTolMm3250 > 0f &&
            input3250.filAxisToHboxDyMm3250.isFinite() &&
            input3250.filShapeTolMm3250.isFinite() &&
            input3250.filShapeTolMm3250 > 0f &&
            input3250.maxProjectionFrac3250.isFinite() &&
            input3250.maxProjectionFrac3250 > 0f &&
            input3250.maxSourcePolySweepFrac3250.isFinite() &&
            input3250.maxSourcePolySweepFrac3250 > 0f &&
            input3250.minBoundaryDistinctYContacts3250 >= 2 &&
            input3250.maxSameCurveResidualMm3250.isFinite() &&
            input3250.maxSameCurveResidualMm3250 > 0f &&
            input3250.minDistinctWallSeparationMm3250.isFinite() &&
            input3250.minDistinctWallSeparationMm3250 >
            effectiveCurveResidualMm3250(input3250) &&
            input3250.maxWallAbruptJumpMm3250.isFinite() &&
            input3250.maxWallAbruptJumpMm3250 > 0f &&
            input3250.maxWallLineRmsMm3250.isFinite() &&
            input3250.maxWallLineRmsMm3250 > 0f &&
            input3250.maxRadialContactGapMm3250.isFinite() &&
            input3250.maxRadialContactGapMm3250 > 0f &&
            input3250.closedPolylineEndpointTolMm3250.isFinite() &&
            input3250.closedPolylineEndpointTolMm3250 > 0f &&
            input3250.sameGeometryDedupMm3250.isFinite() &&
            input3250.sameGeometryDedupMm3250 > 0f &&
            input3250.thetaHalfBandDeg3250.isFinite() &&
            input3250.thetaHalfBandDeg3250 > 0f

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
    drawRejectedFirstContacts3250: Boolean = false,
    drawImpactedSourcePolylines3250: Boolean = true,
    drawRejectedSourcePolylines3250: Boolean = false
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
        drawRejectedFirstContacts3250 = drawRejectedFirstContacts3250,
        drawImpactedSourcePolylines3250 = drawImpactedSourcePolylines3250,
        drawRejectedSourcePolylines3250 = drawRejectedSourcePolylines3250
    )

    return bmp3250
}

/**
 * Dibuja la evidencia fuente que radial realmente alcanzó.
 *
 * Colores:
 * - verde: polilínea del extremo izquierdo del intento seleccionado;
 * - cyan: polilínea del extremo derecho;
 * - amarillo: una misma polilínea sostiene ambos extremos;
 * - naranja: polilínea impactada y elegible, pero no elegida;
 * - gris: sólo si se solicitan fuentes rechazadas.
 *
 * El candidato recibido puede ser inválido: se usa únicamente para explicar
 * por qué no hubo selección estricta. Esta función no modifica autoridad.
 */
private fun drawRadialSourceTraceOverlay3250(
    canvas3250: Canvas,
    input3250: RadialHoleWidthInputProposal3250,
    auditCandidate3250: RadialHoleWidthCandidate3250?,
    drawRejectedSourcePolylines3250: Boolean,
    linePaint3250: Paint,
    textPaint3250: Paint
) {
    val contacts3250 = activeRadialContacts3250(input3250)
    val eligiblePolyIds3250 =
        contacts3250
            .filter(::radialHypothesisEligible3250)
            .map { it.sourcePolyIndex3250 }
            .filter { it >= 0 }
            .toSet()
    val rejectedPolyIds3250 =
        if (drawRejectedSourcePolylines3250) {
            contacts3250
                .filterNot(::radialHypothesisEligible3250)
                .map { it.sourcePolyIndex3250 }
                .filter { it >= 0 }
                .toSet()
        } else {
            emptySet()
        }

    val leftPoly3250 = auditCandidate3250?.leftSourcePolyIndex3250 ?: -1
    val rightPoly3250 = auditCandidate3250?.rightSourcePolyIndex3250 ?: -1
    val visibleIds3250 =
        eligiblePolyIds3250 + rejectedPolyIds3250 +
                setOf(leftPoly3250, rightPoly3250).filter { it >= 0 }

    for (source3250 in input3250.sourcePolysFull3250) {
        val polyId3250 = source3250.sourcePolyIndex3250
        if (polyId3250 !in visibleIds3250) continue

        val pts3250 = source3250.pointsLocal3250
            .filter { it.x.isFinite() && it.y.isFinite() }
        if (pts3250.size < 2) continue

        val isLeft3250 = polyId3250 == leftPoly3250
        val isRight3250 = polyId3250 == rightPoly3250
        linePaint3250.style = Paint.Style.STROKE
        linePaint3250.strokeWidth = if (isLeft3250 || isRight3250) 3.5f else 1.25f
        linePaint3250.color =
            when {
                isLeft3250 && isRight3250 -> Color.YELLOW
                isLeft3250 -> Color.GREEN
                isRight3250 -> Color.CYAN
                polyId3250 in eligiblePolyIds3250 -> Color.argb(145, 255, 128, 0)
                else -> Color.argb(90, 150, 150, 150)
            }

        val path3250 = Path()
        path3250.moveTo(pts3250.first().x, pts3250.first().y)
        for (i3250 in 1 until pts3250.size) {
            path3250.lineTo(pts3250[i3250].x, pts3250[i3250].y)
        }
        canvas3250.drawPath(path3250, linePaint3250)

        if (isLeft3250 || isRight3250) {
            val anchor3250 =
                contacts3250
                    .filter { it.sourcePolyIndex3250 == polyId3250 }
                    .minByOrNull { contact3250 ->
                        val targetSeg3250 =
                            if (isLeft3250) {
                                auditCandidate3250?.leftSourceSegIndex3250 ?: 0
                            } else {
                                auditCandidate3250?.rightSourceSegIndex3250 ?: 0
                            }
                        abs(contact3250.sourceSegIndex3250 - targetSeg3250)
                    }
            val labelPoint3250 =
                anchor3250?.let { PointF(it.x3250, it.y3250) }
                    ?: pts3250[pts3250.size / 2]
            textPaint3250.color = linePaint3250.color
            textPaint3250.textSize = 16f
            canvas3250.drawText(
                "P$polyId3250",
                labelPoint3250.x + 5f,
                labelPoint3250.y - 5f,
                textPaint3250
            )
        }
    }

    fun selectedContact3250(
        polyIndex3250: Int,
        segIndex3250: Int
    ): RadialHoleContactProposal3250? =
        contacts3250
            .filter {
                it.sourcePolyIndex3250 == polyIndex3250 &&
                        radialHypothesisEligible3250(it)
            }
            .minByOrNull { abs(it.sourceSegIndex3250 - segIndex3250) }

    val selectedContacts3250 =
        listOfNotNull(
            auditCandidate3250?.let {
                "L" to selectedContact3250(
                    it.leftSourcePolyIndex3250,
                    it.leftSourceSegIndex3250
                )
            },
            auditCandidate3250?.let {
                "R" to selectedContact3250(
                    it.rightSourcePolyIndex3250,
                    it.rightSourceSegIndex3250
                )
            }
        ).filter { it.second != null }

    for ((side3250, nullableContact3250) in selectedContacts3250) {
        val contact3250 = nullableContact3250 ?: continue
        val thetaRad3250 = Math.toRadians(contact3250.thetaDeg3250.toDouble())
        val originX3250 =
            contact3250.x3250 -
                    contact3250.rPx3250 * kotlin.math.cos(thetaRad3250).toFloat()
        val originY3250 =
            contact3250.y3250 -
                    contact3250.rPx3250 * kotlin.math.sin(thetaRad3250).toFloat()
        val traceColor3250 = if (side3250 == "L") Color.GREEN else Color.CYAN

        linePaint3250.color = traceColor3250
        linePaint3250.strokeWidth = 2f
        linePaint3250.style = Paint.Style.STROKE
        if (
            originX3250.isFinite() && originY3250.isFinite() &&
            contact3250.x3250.isFinite() && contact3250.y3250.isFinite()
        ) {
            canvas3250.drawLine(
                originX3250,
                originY3250,
                contact3250.x3250,
                contact3250.y3250,
                linePaint3250
            )
            canvas3250.drawCircle(
                contact3250.x3250,
                contact3250.y3250,
                7f,
                linePaint3250
            )
        }

        textPaint3250.color = traceColor3250
        textPaint3250.textSize = 15f
        canvas3250.drawText(
            "$side3250 P${contact3250.sourcePolyIndex3250} " +
                    "S${contact3250.sourceSegIndex3250} " +
                    "ray=${contact3250.rayIndex3250} hit=${contact3250.hitRank3250}",
            contact3250.x3250 + 8f,
            contact3250.y3250 + if (side3250 == "L") -9f else 17f,
            textPaint3250
        )
    }
}

fun drawRadialHoleWidthOverlay3250(
    canvas3250: Canvas,
    roiW3250: Int,
    roiH3250: Int,
    input3250: RadialHoleWidthInputProposal3250,
    selection3250: RadialHoleWidthSelection3250,
    scannerRawLine3250: ScannerHoleWidthDebugLine3250? = null,
    drawAllCandidates3250: Boolean = true,
    drawRejectedFirstContacts3250: Boolean = false,
    drawImpactedSourcePolylines3250: Boolean = true,
    drawRejectedSourcePolylines3250: Boolean = false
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

    /*
     * Trazabilidad de autoridad antes de pintar los impactos. En particular,
     * cuando no hay candidato estricto se conserva el mejor intento sólo para
     * auditoría visual: nunca alimenta métricas.
     */
    val auditCandidate3250 =
        selection3250.candidate3250
            ?: selection3250.candidates3250.maxWithOrNull(
                compareBy<RadialHoleWidthCandidate3250> {
                    it.filShapeCompatible3250
                }
                    .thenBy { it.filShapeCoverage3250 }
                    .thenBy { it.bilateralSupport3250 }
                    .thenBy { -safeAbsForSort3250(it.widthErrFrac3250) }
            )

    if (drawImpactedSourcePolylines3250) {
        drawRadialSourceTraceOverlay3250(
            canvas3250 = canvas3250,
            input3250 = input3250,
            auditCandidate3250 = auditCandidate3250,
            drawRejectedSourcePolylines3250 = drawRejectedSourcePolylines3250,
            linePaint3250 = paint3250,
            textPaint3250 = fillPaint3250
        )
        fillPaint3250.textSize = 18f
        fillPaint3250.color = Color.WHITE
        canvas3250.drawText(
            "POLY selected L=green R=cyan impacted=orange",
            12f,
            22f,
            fillPaint3250
        )
    }

    // Contactos por capa: FIRST rojo, SECOND magenta, THIRD+ amarillo.
    for (c3250 in activeRadialContacts3250(input3250)) {
        if (!c3250.x3250.isFinite() || !c3250.y3250.isFinite()) continue

        if (radialHypothesisEligible3250(c3250)) {
            fillPaint3250.color =
                when (c3250.hitRank3250) {
                    1 -> Color.RED
                    2 -> Color.MAGENTA
                    else -> Color.YELLOW
                }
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
            ?: expectedHboxYPx3250(input3250)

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

    // X esperado por el FIL independiente: azul. La línea observada se dibuja
    // después en verde/naranja, por lo que una traslación queda explícita.
    auditCandidate3250?.let { xAudit3250 ->
        if (
            xAudit3250.expectedFilLeftXPx3250.isFinite() &&
            xAudit3250.expectedFilRightXPx3250.isFinite() &&
            xAudit3250.yPx3250.isFinite()
        ) {
            paint3250.color = Color.BLUE
            paint3250.strokeWidth = 3f
            canvas3250.drawLine(
                xAudit3250.expectedFilLeftXPx3250,
                xAudit3250.yPx3250,
                xAudit3250.expectedFilRightXPx3250,
                xAudit3250.yPx3250,
                paint3250
            )
            canvas3250.drawLine(
                xAudit3250.expectedFilLeftXPx3250,
                xAudit3250.yPx3250 - 10f,
                xAudit3250.expectedFilLeftXPx3250,
                xAudit3250.yPx3250 + 10f,
                paint3250
            )
            canvas3250.drawLine(
                xAudit3250.expectedFilRightXPx3250,
                xAudit3250.yPx3250 - 10f,
                xAudit3250.expectedFilRightXPx3250,
                xAudit3250.yPx3250 + 10f,
                paint3250
            )
        }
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
            roiH3250.toFloat() - 42f,
            fillPaint3250
        )
        auditCandidate3250?.let { rejected3250 ->
            canvas3250.drawText(
                "REJECT ${rejected3250.reason3250.take(32)} " +
                        "poly=${rejected3250.leftSourcePolyIndex3250}/" +
                        "${rejected3250.rightSourcePolyIndex3250} " +
                        "xRes=${fmt13250(rejected3250.leftFilXResidualPx3250)}/" +
                        "${fmt13250(rejected3250.rightFilXResidualPx3250)} " +
                        "shape=${fmt33250(rejected3250.filShapeCoverage3250)} " +
                        "sectors=${rejected3250.filShapeMatchedSectors3250}/12",
                12f,
                roiH3250.toFloat() - 18f,
                fillPaint3250
            )
        }
    }
}

private fun expectedHboxYPx3250(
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
