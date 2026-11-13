package com.dg.precaldnp.vision

import android.util.Log
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Trazador exterior basado en BARRIDO BINARIO + refinamiento Sobel local.
 *
 * Geometría conocida:
 * - El centro del aro patrón Ø100 mm ya es conocido.
 * - El universo de búsqueda comienza en Ø90 mm => R=45 mm.
 *
 * Flujo:
 * 1) Se genera EdgeMap binario sobre el gris.
 * 2) Se barren 360° desde R=45 mm hacia adentro.
 * 3) Cada rayo toma el primer hit blanco del EdgeMap como cara exterior.
 * 4) Desde ese hit se define una ventana radial acotada y se vuelve al
 *    gris/Sobel full resolution para refinar
 *    conservando la polaridad de la cara exterior cuando está disponible.
 * 5) Nunca se vuelve a explorar indiscriminadamente el universo interior.
 * 6) El contorno refinado se valida de forma neutra respecto de la forma y
 *    recién entonces se convierte a OMA.
 */
object PrecalDemolensSignedEdge3250 {

    private const val TAG_PRE_3250 = "SED/PRE"
    private const val TAG_BAND_3250 = "SED/BAND"
    private const val TAG_REF_3250 = "SED/REF"
    private const val TAG_LOOP_3250 = "SED/LOOP"

    private const val RADIAL_STEP_PX3250 = 0.1

    private const val SED_LOWDEF_ENABLED3250 = true
    private const val SED_LOWDEF_TARGET_HEIGHT3250 = 720

    data class Params3250(
        // Ø90 mm dentro del aro patrón Ø100 mm => radio inicial 45 mm.
        val searchRadiusMm3250: Double = 45.0,
        val maxBridgeMm3250: Double = 3.0,

        // LEGACY: se conserva por compatibilidad de API.
        // El EdgeMap ya no usa normalización local/Otsu.
        val localBackgroundSigmaMm3250: Double = 3.4,

        // Compatibilidad de API: ya NO definen el universo de refinamiento.
        // La banda real la define entrada/salida de la corrida binaria.
        val workBandMm3250: Double = maxBridgeMm3250,
        val refineHalfWidthMm3250: Double = 0.0,
        val enableContourEvolution3250: Boolean = false,

        val minBoxMm3250: Double = 18.0,
        val maxBoxMm3250: Double = 90.0,

        // Se conservan por compatibilidad de API. Ya no gobiernan una
        // reconstrucción global de cadenas.
        val minPositivePolarityFraction3250: Double = 0.56,
        val minSegmentLengthMm3250: Double = 1.2,

        val omaCount3250: Int = 800
    )

    data class Result3250(
        val ok3250: Boolean,
        val reason3250: String,
        val outlinePx3250: List<SignedEdgeGeometry3250.Point3250>,
        val radiiPx3250: DoubleArray,
        val centerPx3250: SignedEdgeGeometry3250.Point3250?,
        val hBoxMm3250: Double,
        val vBoxMm3250: Double,
        val coverage3250: Double,
        val confidence3250: Double,
        val glareRunMm3250: Double,
        val elapsedMs3250: Double
    )

    private class BinaryRadialBand3250(
        // Radios en coordenadas COARSE. outer >= inner.
        // NaN = ese rayo no tuvo una corrida blanca cerrada directa.
        val outerRadiusByAngleCoarse3250: DoubleArray,
        val innerRadiusByAngleCoarse3250: DoubleArray,
        val rayCount3250: Int,
        val centerXCoarse3250: Double,
        val centerYCoarse3250: Double,
        val coverage3250: Double,
        val medianBandMm3250: Double,
        val binaryFull3250: ByteArray,
        val widthFull3250: Int,
        val heightFull3250: Int,
        val maxBandMm3250: Double
    )

    private data class RefinedContour3250(
        val points3250: List<SignedEdgeGeometry3250.Point3250>,
        val meanStrength3250: Double,
        val directCoverage3250: Double,
        val interpolatedRays3250: Int,
        val polarityMatchedRays3250: Int,
        val subpixelPeakRays3250: Int
    )

    fun trace(
        gray3250: Mat,
        centerX3250: Double,
        centerY3250: Double,
        pxPerMm3250: Double,
        params3250: Params3250 = Params3250()
    ): Result3250 {
        val startedNs3250 = System.nanoTime()

        if (
            gray3250.empty() ||
            !pxPerMm3250.isFinite() ||
            pxPerMm3250 <= 0.0
        ) {
            return failure3250("invalid_input", startedNs3250)
        }

        val graySed3250 =
            lowDefinitionForSed3250(
                gray3250
            )

        val prepared3250 = try {
            SignedEdgePreprocessor3250.prepare(
                graySed3250,
                centerX3250,
                centerY3250,
                pxPerMm3250,
                SignedEdgePreprocessor3250.Params3250(
                    searchRadiusMm3250 = params3250.searchRadiusMm3250
                )
            )
        } catch (t3250: Throwable) {
            graySed3250.release()
            Log.w(TAG_PRE_3250, "ok=0 reason=${t3250.javaClass.simpleName}")
            return failure3250("preprocess_failed", startedNs3250)
        }

        Log.d(
            TAG_PRE_3250,
            "g=${prepared3250.gradientThreshold3250} " +
                    "a=${prepared3250.anchorThreshold3250} " +
                    "p998=${"%.1f".format(prepared3250.magnitudeP9983250)}"
        )

        /*
         * ETAPA 1
         * -------
         * Gris -> EdgeMap. Desde R=45 mm se toma por rayo el primer hit
         * blanco reconstruido. Ese hit fija la cara exterior.
         */
        val band3250 = try {
            buildFirstHitBand3250(
                gray3250 = graySed3250,
                prepared3250 = prepared3250,
                centerX3250 = centerX3250,
                centerY3250 = centerY3250,
                pxPerMm3250 = pxPerMm3250,
                params3250 = params3250
            )
        } catch (t3250: Throwable) {
            prepared3250.release3250()
            graySed3250.release()
            Log.w(TAG_BAND_3250, "ok=0 reason=${t3250.javaClass.simpleName}")
            return failure3250("binary_band_failed", startedNs3250)
        }

        if (band3250 == null) {
            val glareSpanMm3250 = maxGlareComponentSpanMm3250(
                prepared3250.glareMaskFull3250,
                pxPerMm3250
            )
            prepared3250.release3250()
            graySed3250.release()
            val reason3250 = if (glareSpanMm3250 > params3250.maxBridgeMm3250) {
                "lighting_error"
            } else {
                "no_edgemap_first_hit"
            }

            Log.w(
                TAG_BAND_3250,
                "ok=0 reason=$reason3250 glare=${"%.2f".format(glareSpanMm3250)}"
            )

            return failure3250(
                reason3250,
                startedNs3250,
                glareSpanMm3250
            )
        }

        Log.d(
            TAG_BAND_3250,
            "ok=1 rays=${band3250.rayCount3250} " +
                    "coverage=${"%.3f".format(band3250.coverage3250)} " +
                    "bin=edgemap_p998 scan=full " +
                    "bandMedMm=${"%.2f".format(band3250.medianBandMm3250)} " +
                    "bandMaxMm=${"%.2f".format(band3250.maxBandMm3250)}"
        )

        /*
         * ETAPA 2
         * -------
         * El primer hit EdgeMap ya fijó el universo radial permitido.
         * NO volvemos a lanzar Edge Drawing global.
         *
         * Dentro de esa ventana se refina en full resolution:
         * - polaridad de la cara exterior cuando existe,
         * - máximo Sobel radial compatible dentro del run.
         */
        val refinedContour3250 = try {
            refineFirstHitContour3250(
                band3250 = band3250,
                prepared3250 = prepared3250,
                centerX3250 = centerX3250,
                centerY3250 = centerY3250,
                pxPerMm3250 = pxPerMm3250,
                params3250 = params3250
            )
        } catch (t3250: Throwable) {
            prepared3250.release3250()
            Log.w(TAG_REF_3250, "ok=0 reason=${t3250.javaClass.simpleName}")
            return failure3250("band_refine_failed", startedNs3250)
        }

        if (refinedContour3250 == null || refinedContour3250.points3250.size < 12) {
            val glareSpanMm3250 = maxGlareComponentSpanMm3250(
                prepared3250.glareMaskFull3250,
                pxPerMm3250
            )
            prepared3250.release3250()

            val reason3250 = if (glareSpanMm3250 > params3250.maxBridgeMm3250) {
                "lighting_error"
            } else {
                "no_closed_outer_loop"
            }

            Log.w(
                TAG_LOOP_3250,
                "ok=0 reason=$reason3250 glare=${"%.2f".format(glareSpanMm3250)}"
            )

            return failure3250(
                reason3250,
                startedNs3250,
                glareSpanMm3250
            )
        }

        val refined3250 = removeConsecutiveDuplicates3250(
            refinedContour3250.points3250
        )

        if (refined3250.size < 12) {
            prepared3250.release3250()
            Log.w(TAG_LOOP_3250, "ok=0 reason=too_few_refined_points")
            return failure3250("no_closed_outer_loop", startedNs3250)
        }

        /*
         * Validación neutra respecto de la forma: la curva radial cerrada debe
         * contener el centro conocido del patrón. No se impone elipse ni H/V.
         */
        val knownCenter3250 = SignedEdgeGeometry3250.Point3250(
            centerX3250,
            centerY3250
        )

        if (!SignedEdgeGeometry3250.pointInPolygon(knownCenter3250, refined3250)) {
            prepared3250.release3250()
            Log.w(
                TAG_LOOP_3250,
                "ok=0 reason=does_not_contain_known_center pts=${refined3250.size}"
            )
            return failure3250("no_closed_outer_loop", startedNs3250)
        }

        Log.d(
            TAG_REF_3250,
            "binary_band_refined pts=${refined3250.size} " +
                    "interp=${refinedContour3250.interpolatedRays3250} " +
                    "polMatch=${refinedContour3250.polarityMatchedRays3250}/${band3250.rayCount3250} " +
                    "subpx=${refinedContour3250.subpixelPeakRays3250}/${band3250.rayCount3250} " +
                    "strength=${"%.1f".format(refinedContour3250.meanStrength3250)}"
        )

        /*
         * Iluminación: se conserva la validación física existente.
         */
        val glareArc3250 = BooleanArray(refined3250.size) { i3250 ->
            maskAt3250(
                prepared3250.glareMaskFull3250,
                refined3250[i3250]
            )
        }

        val glareRunMm3250 = SignedEdgeGeometry3250.longestMaskedRunMm(
            refined3250,
            glareArc3250,
            pxPerMm3250
        )

        if (glareRunMm3250 > params3250.maxBridgeMm3250) {
            prepared3250.release3250()
            Log.w(
                TAG_REF_3250,
                "ok=0 reason=lighting_error glare=${"%.2f".format(glareRunMm3250)}"
            )
            return failure3250(
                "lighting_error",
                startedNs3250,
                glareRunMm3250
            )
        }

        /*
         * Experimento aislado: detectar excursiones con salida+retorno sobre
         * tangente XY, y reconstruir sólo los rayos internos del tramo.
         * Sin certeza conserva literalmente el contorno observado.
         * La validación de reflejos se realizó ANTES sobre evidencia RAW.
         */
        val evolution3250 = ContourEvolutionSpline3250.correct3250(
            refined3250, pxPerMm3250, knownCenter3250
        )
        val outlineForOma3250 = if (params3250.enableContourEvolution3250) {
            evolution3250.points3250
        } else {
            // Se observa y registra el candidato, pero en release JAMAS
            // se modifica la autoridad optica del FIL sin validacion clinica.
            refined3250
        }
        Log.i(
            TAG_REF_3250,
            "CONTOUR_EVOLUTION3250 enabled=${params3250.enableContourEvolution3250} status=${evolution3250.reason3250} " +
                "repaired=${evolution3250.runs3250.size} " +
                "runs=${evolution3250.runs3250.joinToString(";") {
                    "${it.firstAnchor3250}-${it.lastAnchor3250}@${"%.3f".format(it.peakDeviationMm3250)}mm"
                }}"
        )

        /*
         * Mantener el circuito oficial posterior sin recalibrar px/mm:
         * boxing center -> OMA -> HBOX/VBOX.
         */
        val center3250 = SignedEdgeGeometry3250.boxingCenter(outlineForOma3250)

        if (!SignedEdgeGeometry3250.pointInPolygon(center3250, outlineForOma3250)) {
            prepared3250.release3250()
            return failure3250(
                "invalid_boxing_center",
                startedNs3250,
                glareRunMm3250
            )
        }

        val rawRadii3250 = SignedEdgeGeometry3250.toOmaRadii(
            outlineForOma3250,
            center3250,
            params3250.omaCount3250
        )

        if (
            rawRadii3250.size != params3250.omaCount3250 ||
            rawRadii3250.any { !it.isFinite() || it <= 0.0 }
        ) {
            prepared3250.release3250()
            return failure3250(
                "invalid_oma_radii",
                startedNs3250,
                glareRunMm3250
            )
        }

        val radii3250 = smoothCircularRadii3250(
            rawRadii3250
        )

        if (
            radii3250.size != params3250.omaCount3250 ||
            radii3250.any { !it.isFinite() || it <= 0.0 }
        ) {
            prepared3250.release3250()
            return failure3250(
                "invalid_smoothed_oma_radii",
                startedNs3250,
                glareRunMm3250
            )
        }

        val rawOmaOutline3250 = buildOmaOutline3250(
            rawRadii3250,
            center3250
        )

        val omaOutline3250 = buildOmaOutline3250(
            radii3250,
            center3250
        )

        val rawBox3250 = boxMm3250(
            rawOmaOutline3250,
            pxPerMm3250
        )

        val smoothBox3250 = boxMm3250(
            omaOutline3250,
            pxPerMm3250
        )

        Log.d(
            TAG_REF_3250,
            "oma_smooth " +
                    "rawC=${"%.2f".format(perimeterMm3250(rawOmaOutline3250, pxPerMm3250))} " +
                    "smoothC=${"%.2f".format(perimeterMm3250(omaOutline3250, pxPerMm3250))} " +
                    "rawH=${"%.2f".format(rawBox3250.first)} " +
                    "rawV=${"%.2f".format(rawBox3250.second)} " +
                    "smoothH=${"%.2f".format(smoothBox3250.first)} " +
                    "smoothV=${"%.2f".format(smoothBox3250.second)}"
        )

        val minX3250 = omaOutline3250.minOf { it.x3250 }
        val maxX3250 = omaOutline3250.maxOf { it.x3250 }
        val minY3250 = omaOutline3250.minOf { it.y3250 }
        val maxY3250 = omaOutline3250.maxOf { it.y3250 }

        val hBoxMm3250 = (maxX3250 - minX3250) / pxPerMm3250
        val vBoxMm3250 = (maxY3250 - minY3250) / pxPerMm3250

        if (
            hBoxMm3250 !in params3250.minBoxMm3250..params3250.maxBoxMm3250 ||
            vBoxMm3250 !in params3250.minBoxMm3250..params3250.maxBoxMm3250
        ) {
            prepared3250.release3250()
            return failure3250(
                "implausible_box",
                startedNs3250,
                glareRunMm3250
            )
        }

        val coverage3250 = refinedContour3250.directCoverage3250.coerceIn(0.0, 1.0)

        val confidence3250 = (
                0.55 * coverage3250 +
                        0.25 * (
                        1.0 - glareRunMm3250 / params3250.maxBridgeMm3250
                        ).coerceIn(0.0, 1.0) +
                        0.20 * (
                        refinedContour3250.meanStrength3250 /
                                prepared3250.magnitudeP9983250.coerceAtLeast(1.0)
                        ).coerceIn(0.0, 1.0)
                ).coerceIn(0.0, 1.0)

        prepared3250.release3250()

        val elapsedMs3250 = elapsedMs3250(startedNs3250)

        Log.d(
            TAG_LOOP_3250,
            "accept=binary_band_loop pts=${refined3250.size}"
        )

        Log.d(
            TAG_REF_3250,
            "ok=1 pts=${omaOutline3250.size} " +
                    "h=${"%.2f".format(hBoxMm3250)} " +
                    "v=${"%.2f".format(vBoxMm3250)} " +
                    "ms=${"%.1f".format(elapsedMs3250)}"
        )

        return Result3250(
            ok3250 = true,
            reason3250 = "ok",
            outlinePx3250 = omaOutline3250,
            radiiPx3250 = radii3250,
            centerPx3250 = center3250,
            hBoxMm3250 = hBoxMm3250,
            vBoxMm3250 = vBoxMm3250,
            coverage3250 = coverage3250,
            confidence3250 = confidence3250,
            glareRunMm3250 = glareRunMm3250,
            elapsedMs3250 = elapsedMs3250
        )
    }

    /**
     * Construye la ventana radial desde el EdgeMap reconstruido.
     *
     * Por cada rayo R45 -> centro se toma el primer hit blanco del EdgeMap.
     * Ese hit es la cara exterior candidata. El límite interior sólo acota
     * el refinamiento Sobel posterior; no representa una franja binaria rellena.
     */
    private fun buildFirstHitBand3250(
        gray3250: Mat,
        prepared3250: SignedEdgePreprocessor3250.Prepared3250,
        centerX3250: Double,
        centerY3250: Double,
        pxPerMm3250: Double,
        params3250: Params3250
    ): BinaryRadialBand3250? {
        val width3250 = gray3250.cols()
        val height3250 = gray3250.rows()

        val valid3250 =
            readByteMat3250(
                prepared3250.validMaskFull3250
            )

        val glare3250 =
            readByteMat3250(
                prepared3250.glareMaskFull3250
            )

        /*
         * Fuente binaria oficial:
         * gray -> Sobel -> P99.8 -> coherencia -> reconstrucción orientada.
         *
         * No Otsu.
         * No median3.
         * No relleno de la pintura.
         */
        val binary3250 =
            PrecalDemolensEdgeMap3250.buildFromGrayMat3250(
                gray3250
            )

        val centerXCoarse3250 = centerX3250
        val centerYCoarse3250 = centerY3250
        val pxPerMmCoarse3250 = pxPerMm3250

        val startRadiusCoarse3250 =
            params3250.searchRadiusMm3250 *
                    pxPerMmCoarse3250

        val rayCount3250 =
            params3250.omaCount3250
                .coerceAtLeast(360)

        val outerRadii3250 =
            DoubleArray(rayCount3250) {
                Double.NaN
            }

        val innerRadii3250 =
            DoubleArray(rayCount3250) {
                Double.NaN
            }

        val widthsMm3250 =
            ArrayList<Double>(
                rayCount3250
            )

        /*
         * El EdgeMap entrega una línea, no un cuerpo relleno.
         * innerRadius sólo limita el universo de refinamiento y reutiliza
         * el guard físico maxBridgeMm3250 ya existente.
         */
        val guardBandPx3250 =
            (
                    params3250.maxBridgeMm3250 *
                            pxPerMmCoarse3250
                    )
                .coerceAtLeast(1.0)

        var hitCount3250 = 0

        for (
        i3250 in
        0 until rayCount3250
        ) {
            val angle3250 =
                2.0 *
                        PI *
                        i3250 /
                        rayCount3250

            val cos3250 =
                cos(angle3250)

            val sin3250 =
                sin(angle3250)

            var radius3250 =
                startRadiusCoarse3250

            var previousIndex3250 =
                -1

            var firstHitRadius3250 =
                Double.NaN

            while (
                radius3250 >=
                1.0
            ) {
                val x3250 =
                    (
                            centerXCoarse3250 +
                                    cos3250 *
                                    radius3250
                            )
                        .roundToInt()

                val y3250 =
                    (
                            centerYCoarse3250 +
                                    sin3250 *
                                    radius3250
                            )
                        .roundToInt()

                radius3250 -=
                    1.0

                if (
                    x3250 !in
                    1 until width3250 - 1 ||
                    y3250 !in
                    1 until height3250 - 1
                ) {
                    continue
                }

                val index3250 =
                    y3250 *
                            width3250 +
                            x3250

                if (
                    index3250 ==
                    previousIndex3250
                ) {
                    continue
                }

                previousIndex3250 =
                    index3250

                val usable3250 =
                    (
                            valid3250[
                                index3250
                            ].toInt() and
                                    0xff
                            ) !=
                            0 &&
                            (
                                    glare3250[
                                        index3250
                                    ].toInt() and
                                            0xff
                                    ) ==
                            0

                val edgeHit3250 =
                    usable3250 &&
                            (
                                    binary3250[
                                        index3250
                                    ].toInt() and
                                            0xff
                                    ) !=
                            0

                if (
                    edgeHit3250
                ) {
                    firstHitRadius3250 =
                        hypot(
                            x3250 -
                                    centerXCoarse3250,
                            y3250 -
                                    centerYCoarse3250
                        )

                    break
                }
            }

            if (
                !firstHitRadius3250
                    .isFinite()
            ) {
                continue
            }

            val innerRadius3250 =
                (
                        firstHitRadius3250 -
                                guardBandPx3250
                        )
                    .coerceAtLeast(1.0)

            outerRadii3250[i3250] =
                firstHitRadius3250

            innerRadii3250[i3250] =
                innerRadius3250

            widthsMm3250 +=
                (
                        firstHitRadius3250 -
                                innerRadius3250
                        ) /
                        pxPerMmCoarse3250
                            .coerceAtLeast(
                                1e-6
                            )

            hitCount3250++
        }

        if (
            hitCount3250 <
            12
        ) {
            return null
        }

        val sortedWidths3250 =
            widthsMm3250
                .sorted()

        val medianBandMm3250 =
            if (
                sortedWidths3250
                    .isEmpty()
            ) {
                Double.NaN
            } else if (
                sortedWidths3250.size %
                2 ==
                1
            ) {
                sortedWidths3250[
                    sortedWidths3250.size /
                            2
                ]
            } else {
                val hi3250 =
                    sortedWidths3250.size /
                            2

                (
                        sortedWidths3250[
                            hi3250 -
                                    1
                        ] +
                                sortedWidths3250[
                                    hi3250
                                ]
                        ) *
                        0.5
            }

        val maxBandMm3250 =
            widthsMm3250
                .maxOrNull()
                ?: Double.NaN

        return BinaryRadialBand3250(
            outerRadiusByAngleCoarse3250 =
                outerRadii3250,
            innerRadiusByAngleCoarse3250 =
                innerRadii3250,
            rayCount3250 =
                rayCount3250,
            centerXCoarse3250 =
                centerXCoarse3250,
            centerYCoarse3250 =
                centerYCoarse3250,
            coverage3250 =
                hitCount3250.toDouble() /
                        rayCount3250,
            medianBandMm3250 =
                medianBandMm3250,
            maxBandMm3250 =
                maxBandMm3250,
            binaryFull3250 =
                binary3250,
            widthFull3250 =
                width3250,
            heightFull3250 =
                height3250
        )
    }

    /**
     * Refina exclusivamente alrededor del primer hit EdgeMap.
     */
    private fun refineFirstHitContour3250(
        band3250: BinaryRadialBand3250,
        prepared3250: SignedEdgePreprocessor3250.Prepared3250,
        centerX3250: Double,
        centerY3250: Double,
        pxPerMm3250: Double,
        params3250: Params3250
    ): RefinedContour3250? {
        // La banda ya viene expresada en píxeles FULL.
        // scale=1 evita volver a expandir radios que ya no son coarse.
        val scale3250 = 1.0

        val filledOuterCoarse3250 = fillMissingFirstHitRadii3250(
            rawRadiiCoarse3250 = band3250.outerRadiusByAngleCoarse3250,
            centerXCoarse3250 = band3250.centerXCoarse3250,
            centerYCoarse3250 = band3250.centerYCoarse3250,
            pxPerMm3250 = pxPerMm3250,
            coarseScale3250 = scale3250,
            maxBridgeMm3250 = params3250.maxBridgeMm3250
        ) ?: return null

        val filledInnerCoarse3250 = fillMissingFirstHitRadii3250(
            rawRadiiCoarse3250 = band3250.innerRadiusByAngleCoarse3250,
            centerXCoarse3250 = band3250.centerXCoarse3250,
            centerYCoarse3250 = band3250.centerYCoarse3250,
            pxPerMm3250 = pxPerMm3250,
            coarseScale3250 = scale3250,
            maxBridgeMm3250 = params3250.maxBridgeMm3250
        ) ?: return null

        val interpolatedRays3250 = band3250.outerRadiusByAngleCoarse3250.indices.count {
            !band3250.outerRadiusByAngleCoarse3250[it].isFinite() ||
                    !band3250.innerRadiusByAngleCoarse3250[it].isFinite()
        }

        val minimumFullStrength3250 =
            prepared3250.anchorThreshold3250.toDouble().coerceAtLeast(3.0)

        val output3250 = ArrayList<SignedEdgeGeometry3250.Point3250>(
            band3250.rayCount3250
        )

        var strengthSum3250 = 0.0
        var strengthCount3250 = 0
        var polarityMatchedRays3250 = 0
        var subpixelPeakRays3250 = 0

        for (i3250 in 0 until band3250.rayCount3250) {
            val angle3250 =
                2.0 * PI * i3250 / band3250.rayCount3250

            val ux3250 = cos(angle3250)
            val uy3250 = sin(angle3250)

            val outerRadiusFull3250 =
                filledOuterCoarse3250[i3250] / scale3250
            val innerRadiusFull3250 =
                filledInnerCoarse3250[i3250] / scale3250

            if (
                !outerRadiusFull3250.isFinite() ||
                !innerRadiusFull3250.isFinite() ||
                outerRadiusFull3250 < innerRadiusFull3250 ||
                innerRadiusFull3250 <= 1.0
            ) {
                return null
            }

            val outerSeed3250 = SignedEdgeGeometry3250.Point3250(
                centerX3250 + ux3250 * outerRadiusFull3250,
                centerY3250 + uy3250 * outerRadiusFull3250
            )

            /*
             * La polaridad se toma de la CARA EXTERIOR fijada por EdgeMap.
             * Si el rayo fue interpolado no inventamos polaridad.
             */
            var requiredSign3250 = 0

            if (
                band3250.outerRadiusByAngleCoarse3250[i3250].isFinite() &&
                band3250.innerRadiusByAngleCoarse3250[i3250].isFinite()
            ) {
                val seedGradient3250 = gradientAt3250(
                    prepared3250.gxFull3250,
                    prepared3250.gyFull3250,
                    outerSeed3250
                )

                val seedSigned3250 =
                    seedGradient3250.first * ux3250 +
                            seedGradient3250.second * uy3250

                requiredSign3250 = when {
                    seedSigned3250 > 0.0 -> 1
                    seedSigned3250 < 0.0 -> -1
                    else -> 0
                }
            }

            var bestMatchingPoint3250: SignedEdgeGeometry3250.Point3250? = null
            var bestMatchingStrength3250 = Double.NEGATIVE_INFINITY
            var bestMatchingRadius3250 = Double.NaN

            var bestAnyPoint3250: SignedEdgeGeometry3250.Point3250? = null
            var bestAnyStrength3250 = Double.NEGATIVE_INFINITY
            var bestAnyRadius3250 = Double.NaN

            /*
             * Lectura exterior:
             * EdgeMap ya encontró la cara exterior. Sobel se busca sólo en la
             * ventana física refineHalfWidthMm3250 alrededor de ese hit.
             */
            val exteriorHalfWidthPx3250 =
                (params3250.refineHalfWidthMm3250 * pxPerMm3250)
                    .coerceAtLeast(RADIAL_STEP_PX3250)

            val searchInnerRadiusFull3250 =
                max(
                    innerRadiusFull3250,
                    outerRadiusFull3250 -
                            exteriorHalfWidthPx3250
                )

            val searchOuterRadiusFull3250 =
                outerRadiusFull3250 +
                        exteriorHalfWidthPx3250

            var candidateRadius3250 =
                searchOuterRadiusFull3250

            while (candidateRadius3250 >= searchInnerRadiusFull3250 - 1e-6) {
                val candidate3250 = SignedEdgeGeometry3250.Point3250(
                    centerX3250 + ux3250 * candidateRadius3250,
                    centerY3250 + uy3250 * candidateRadius3250
                )

                if (
                    maskAt3250(
                        prepared3250.validMaskFull3250,
                        candidate3250
                    ) &&
                    !maskAt3250(
                        prepared3250.glareMaskFull3250,
                        candidate3250
                    )
                ) {
                    val gradient3250 = gradientAt3250(
                        prepared3250.gxFull3250,
                        prepared3250.gyFull3250,
                        candidate3250
                    )

                    val signedRadial3250 =
                        gradient3250.first * ux3250 +
                                gradient3250.second * uy3250

                    val strength3250 = abs(signedRadial3250)

                    if (strength3250 >= minimumFullStrength3250) {

                        /*
                         * El EdgeMap ya fijó el borde estructural.
                         * Sobel sólo refina dentro de esta ventana física.
                         */
                            if (strength3250 > bestAnyStrength3250) {
                                bestAnyStrength3250 =
                                    strength3250

                                bestAnyPoint3250 =
                                    candidate3250

                                bestAnyRadius3250 =
                                    candidateRadius3250
                            }

                            val candidateSign3250 =
                                when {
                                    signedRadial3250 > 0.0 -> 1
                                    signedRadial3250 < 0.0 -> -1
                                    else -> 0
                                }

                            if (
                                requiredSign3250 == 0 ||
                                candidateSign3250 == requiredSign3250
                            ) {
                                if (strength3250 > bestMatchingStrength3250) {
                                    bestMatchingStrength3250 =
                                        strength3250

                                    bestMatchingPoint3250 =
                                        candidate3250

                                    bestMatchingRadius3250 =
                                        candidateRadius3250
                                }
                            }
                    }
                }

                candidateRadius3250 -= RADIAL_STEP_PX3250
            }

            var chosenPoint3250: SignedEdgeGeometry3250.Point3250
            var chosenStrength3250: Double
            var chosenRadius3250 = Double.NaN
            var chosenSign3250 = 0

            if (bestMatchingPoint3250 != null) {
                chosenPoint3250 = bestMatchingPoint3250
                chosenStrength3250 = bestMatchingStrength3250
                chosenRadius3250 = bestMatchingRadius3250
                chosenSign3250 = requiredSign3250

                if (requiredSign3250 != 0) {
                    polarityMatchedRays3250++
                }
            } else if (bestAnyPoint3250 != null) {
                chosenPoint3250 = bestAnyPoint3250
                chosenStrength3250 = bestAnyStrength3250
                chosenRadius3250 = bestAnyRadius3250
                chosenSign3250 = 0
            } else {
                // Sin Sobel utilizable: conservamos la cara exterior binaria.
                chosenPoint3250 = outerSeed3250
                chosenStrength3250 = 0.0
            }

            /*
             * El máximo discreto se obtuvo muestreando cada RADIAL_STEP_PX3250.
             * Ahora estimamos el vértice real del pico radial con tres muestras
             * (r-step, r, r+step). No se empuja el punto hacia afuera ni hacia
             * adentro: sólo se interpola la posición del máximo observado.
             */
            if (chosenRadius3250.isFinite() && chosenStrength3250 > 0.0) {
                val refinedPeak3250 = refineRadialPeak3250(
                    gx3250 = prepared3250.gxFull3250,
                    gy3250 = prepared3250.gyFull3250,
                    centerX3250 = centerX3250,
                    centerY3250 = centerY3250,
                    ux3250 = ux3250,
                    uy3250 = uy3250,
                    centerRadius3250 = chosenRadius3250,
                    innerRadius3250 = searchInnerRadiusFull3250,
                    outerRadius3250 = searchOuterRadiusFull3250,
                    requiredSign3250 = chosenSign3250,
                    stepPx3250 = 0.35
                )

                if (refinedPeak3250 != null) {
                    chosenRadius3250 = refinedPeak3250.first
                    chosenStrength3250 = refinedPeak3250.second
                    chosenPoint3250 = SignedEdgeGeometry3250.Point3250(
                        centerX3250 + ux3250 * chosenRadius3250,
                        centerY3250 + uy3250 * chosenRadius3250
                    )
                    subpixelPeakRays3250++
                }
            }

            output3250 += chosenPoint3250

            if (chosenStrength3250.isFinite() && chosenStrength3250 > 0.0) {
                strengthSum3250 += chosenStrength3250
                strengthCount3250++
            }
        }

        if (output3250.size < 12) {
            return null
        }

        return RefinedContour3250(
            points3250 = output3250,
            meanStrength3250 = if (strengthCount3250 > 0) {
                strengthSum3250 / strengthCount3250
            } else {
                0.0
            },
            directCoverage3250 = band3250.coverage3250,
            interpolatedRays3250 = interpolatedRays3250,
            polarityMatchedRays3250 = polarityMatchedRays3250,
            subpixelPeakRays3250 = subpixelPeakRays3250
        )
    }

    /**
     * Rellena únicamente huecos angulares de una frontera binaria si el puente
     * físico es corto según maxBridgeMm3250. No reabre el universo interior.
     */
    private fun fillMissingFirstHitRadii3250(
        rawRadiiCoarse3250: DoubleArray,
        centerXCoarse3250: Double,
        centerYCoarse3250: Double,
        pxPerMm3250: Double,
        coarseScale3250: Double,
        maxBridgeMm3250: Double
    ): DoubleArray? {
        val n3250 = rawRadiiCoarse3250.size
        if (n3250 < 3) return null

        val finiteIndices3250 = rawRadiiCoarse3250.indices.filter {
            rawRadiiCoarse3250[it].isFinite()
        }

        if (finiteIndices3250.size < 2) return null

        if (finiteIndices3250.size == n3250) {
            return rawRadiiCoarse3250.copyOf()
        }

        val output3250 = rawRadiiCoarse3250.copyOf()
        val maxBridgePxCoarse3250 =
            maxBridgeMm3250 * pxPerMm3250 * coarseScale3250

        for (k3250 in finiteIndices3250.indices) {
            val startIndex3250 = finiteIndices3250[k3250]
            val endIndex3250 = finiteIndices3250[
                (k3250 + 1) % finiteIndices3250.size
            ]

            val angularSteps3250 =
                (endIndex3250 - startIndex3250 + n3250) % n3250

            if (angularSteps3250 <= 1) continue

            val startRadius3250 = output3250[startIndex3250]
            val endRadius3250 = output3250[endIndex3250]

            val startAngle3250 =
                2.0 * PI * startIndex3250 / n3250
            val endAngle3250 =
                2.0 * PI * endIndex3250 / n3250

            val startX3250 =
                centerXCoarse3250 + cos(startAngle3250) * startRadius3250
            val startY3250 =
                centerYCoarse3250 + sin(startAngle3250) * startRadius3250

            val endX3250 =
                centerXCoarse3250 + cos(endAngle3250) * endRadius3250
            val endY3250 =
                centerYCoarse3250 + sin(endAngle3250) * endRadius3250

            val chordPxCoarse3250 = hypot(
                endX3250 - startX3250,
                endY3250 - startY3250
            )

            if (chordPxCoarse3250 > maxBridgePxCoarse3250) {
                return null
            }

            for (step3250 in 1 until angularSteps3250) {
                val index3250 =
                    (startIndex3250 + step3250) % n3250

                val t3250 =
                    step3250.toDouble() / angularSteps3250

                output3250[index3250] =
                    startRadius3250 +
                            (endRadius3250 - startRadius3250) * t3250
            }
        }

        return if (output3250.all { it.isFinite() }) {
            output3250
        } else {
            null
        }
    }

    private fun removeConsecutiveDuplicates3250(
        points3250: List<SignedEdgeGeometry3250.Point3250>
    ): List<SignedEdgeGeometry3250.Point3250> {
        if (points3250.size < 2) return points3250

        val output3250 = ArrayList<SignedEdgeGeometry3250.Point3250>(
            points3250.size
        )

        points3250.forEach { point3250 ->
            val previous3250 = output3250.lastOrNull()

            if (
                previous3250 == null ||
                SignedEdgeGeometry3250.distance(previous3250, point3250) > 1e-6
            ) {
                output3250 += point3250
            }
        }

        if (
            output3250.size > 1 &&
            SignedEdgeGeometry3250.distance(
                output3250.first(),
                output3250.last()
            ) <= 1e-6
        ) {
            output3250.removeAt(output3250.lastIndex)
        }

        return output3250
    }

    private fun readByteMat3250(mat3250: Mat): ByteArray {
        val output3250 = ByteArray(
            mat3250.rows() * mat3250.cols()
        )
        val row3250 = ByteArray(mat3250.cols())

        for (y3250 in 0 until mat3250.rows()) {
            mat3250.get(y3250, 0, row3250)
            row3250.copyInto(
                output3250,
                y3250 * mat3250.cols()
            )
        }

        return output3250
    }

    private fun gradientAt3250(
        gx3250: Mat,
        gy3250: Mat,
        point3250: SignedEdgeGeometry3250.Point3250
    ): Pair<Double, Double> {
        val maxX3250 = gx3250.cols() - 1
        val maxY3250 = gx3250.rows() - 1

        val x3250 = point3250.x3250.coerceIn(0.0, maxX3250.toDouble())
        val y3250 = point3250.y3250.coerceIn(0.0, maxY3250.toDouble())

        val x0_3250 = x3250.toInt()
        val y0_3250 = y3250.toInt()
        val x1_3250 = (x0_3250 + 1).coerceAtMost(maxX3250)
        val y1_3250 = (y0_3250 + 1).coerceAtMost(maxY3250)

        val fx3250 = x3250 - x0_3250
        val fy3250 = y3250 - y0_3250

        fun bilinear3250(mat3250: Mat): Double {
            val v00_3250 = mat3250.get(y0_3250, x0_3250)[0]
            val v10_3250 = mat3250.get(y0_3250, x1_3250)[0]
            val v01_3250 = mat3250.get(y1_3250, x0_3250)[0]
            val v11_3250 = mat3250.get(y1_3250, x1_3250)[0]

            val top3250 = v00_3250 + (v10_3250 - v00_3250) * fx3250
            val bottom3250 = v01_3250 + (v11_3250 - v01_3250) * fx3250

            return top3250 + (bottom3250 - top3250) * fy3250
        }

        return bilinear3250(gx3250) to bilinear3250(gy3250)
    }

    private fun radialResponse3250(
        gx3250: Mat,
        gy3250: Mat,
        centerX3250: Double,
        centerY3250: Double,
        ux3250: Double,
        uy3250: Double,
        radius3250: Double,
        requiredSign3250: Int
    ): Double {
        val point3250 = SignedEdgeGeometry3250.Point3250(
            centerX3250 + ux3250 * radius3250,
            centerY3250 + uy3250 * radius3250
        )

        val gradient3250 = gradientAt3250(gx3250, gy3250, point3250)
        val signed3250 =
            gradient3250.first * ux3250 + gradient3250.second * uy3250

        return if (requiredSign3250 == 0) {
            abs(signed3250)
        } else {
            signed3250 * requiredSign3250.toDouble()
        }
    }

    /**
     * Ajuste parabólico de tres puntos alrededor del máximo discreto radial.
     * Devuelve (radioSubpixel, fuerzaEnPico). Si no hay un máximo cóncavo
     * bien definido dentro de la banda, conserva el máximo discreto.
     */
    private fun refineRadialPeak3250(
        gx3250: Mat,
        gy3250: Mat,
        centerX3250: Double,
        centerY3250: Double,
        ux3250: Double,
        uy3250: Double,
        centerRadius3250: Double,
        innerRadius3250: Double,
        outerRadius3250: Double,
        requiredSign3250: Int,
        stepPx3250: Double
    ): Pair<Double, Double>? {
        if (!centerRadius3250.isFinite() || stepPx3250 <= 0.0) return null

        val leftRadius3250 = centerRadius3250 - stepPx3250
        val rightRadius3250 = centerRadius3250 + stepPx3250

        if (
            leftRadius3250 < innerRadius3250 ||
            rightRadius3250 > outerRadius3250
        ) {
            return null
        }

        val yLeft3250 = radialResponse3250(
            gx3250, gy3250, centerX3250, centerY3250,
            ux3250, uy3250, leftRadius3250, requiredSign3250
        )
        val yCenter3250 = radialResponse3250(
            gx3250, gy3250, centerX3250, centerY3250,
            ux3250, uy3250, centerRadius3250, requiredSign3250
        )
        val yRight3250 = radialResponse3250(
            gx3250, gy3250, centerX3250, centerY3250,
            ux3250, uy3250, rightRadius3250, requiredSign3250
        )

        if (
            !yLeft3250.isFinite() ||
            !yCenter3250.isFinite() ||
            !yRight3250.isFinite()
        ) {
            return null
        }

        // El punto central debe ser realmente el máximo local de las 3 muestras.
        if (yCenter3250 < yLeft3250 || yCenter3250 < yRight3250) {
            return null
        }

        val denominator3250 =
            yLeft3250 - 2.0 * yCenter3250 + yRight3250

        // Para un máximo la parábola debe ser cóncava hacia abajo.
        if (!denominator3250.isFinite() || denominator3250 >= -1e-9) {
            return null
        }

        val offsetSamples3250 =
            0.5 * (yLeft3250 - yRight3250) / denominator3250

        if (!offsetSamples3250.isFinite() || abs(offsetSamples3250) > 1.0) {
            return null
        }

        val refinedRadius3250 = (
                centerRadius3250 + offsetSamples3250 * stepPx3250
                ).coerceIn(innerRadius3250, outerRadius3250)

        val refinedStrength3250 = radialResponse3250(
            gx3250, gy3250, centerX3250, centerY3250,
            ux3250, uy3250, refinedRadius3250, requiredSign3250
        )

        if (!refinedStrength3250.isFinite()) return null

        return refinedRadius3250 to refinedStrength3250
    }
    private fun binaryAtRadius3250(
        band3250: BinaryRadialBand3250,
        centerX3250: Double,
        centerY3250: Double,
        ux3250: Double,
        uy3250: Double,
        radius3250: Double
    ): Boolean {

        if (!radius3250.isFinite()) {
            return false
        }

        val x3250 =
            (
                    centerX3250 +
                            ux3250 *
                            radius3250
                    ).roundToInt()

        val y3250 =
            (
                    centerY3250 +
                            uy3250 *
                            radius3250
                    ).roundToInt()

        if (
            x3250 !in 0 until band3250.widthFull3250 ||
            y3250 !in 0 until band3250.heightFull3250
        ) {
            return false
        }

        val index3250 =
            y3250 *
                    band3250.widthFull3250 +
                    x3250

        return (
                band3250.binaryFull3250[index3250].toInt() and
                        0xff
                ) != 0
    }

    private fun hasDarkBodyBehind3250(
        band3250: BinaryRadialBand3250,
        centerX3250: Double,
        centerY3250: Double,
        ux3250: Double,
        uy3250: Double,
        candidateRadius3250: Double,
        pxPerMm3250: Double
    ): Boolean {

        /*
         * No validamos con offset.
         * Validamos que detrás del borde candidato exista cuerpo oscuro real.
         */
        val stepPx3250 =
            (0.10 * pxPerMm3250)
                .coerceAtLeast(1.0)

        var darkCount3250 =
            0

        var sampleCount3250 =
            0

        for (k3250 in 1..4) {

            val probeRadius3250 =
                candidateRadius3250 -
                        stepPx3250 *
                        k3250

            sampleCount3250++

            if (
                binaryAtRadius3250(
                    band3250 = band3250,
                    centerX3250 = centerX3250,
                    centerY3250 = centerY3250,
                    ux3250 = ux3250,
                    uy3250 = uy3250,
                    radius3250 = probeRadius3250
                )
            ) {
                darkCount3250++
            }
        }

        return darkCount3250 >= 2 &&
                sampleCount3250 > 0
    }
    private fun maskAt3250(
        mask3250: Mat,
        point3250: SignedEdgeGeometry3250.Point3250
    ): Boolean {
        val x3250 = point3250.x3250.roundToInt()
        val y3250 = point3250.y3250.roundToInt()

        if (
            x3250 !in 0 until mask3250.cols() ||
            y3250 !in 0 until mask3250.rows()
        ) {
            return false
        }

        return mask3250.get(y3250, x3250)[0] > 0.0
    }

    private fun maxGlareComponentSpanMm3250(
        glareMask3250: Mat,
        pxPerMm3250: Double
    ): Double {
        if (Core.countNonZero(glareMask3250) == 0) {
            return 0.0
        }

        val labels3250 = Mat()
        val stats3250 = Mat()
        val centroids3250 = Mat()

        val count3250 = Imgproc.connectedComponentsWithStats(
            glareMask3250,
            labels3250,
            stats3250,
            centroids3250
        )

        var maxSpanPx3250 = 0.0

        for (label3250 in 1 until count3250) {
            val width3250 =
                stats3250.get(label3250, Imgproc.CC_STAT_WIDTH)[0]

            val height3250 =
                stats3250.get(label3250, Imgproc.CC_STAT_HEIGHT)[0]

            maxSpanPx3250 = max(
                maxSpanPx3250,
                max(width3250, height3250)
            )
        }

        labels3250.release()
        stats3250.release()
        centroids3250.release()

        return maxSpanPx3250 / pxPerMm3250
    }

    private fun smoothCircularRadii3250(
        input3250: DoubleArray
    ): DoubleArray {
        val n3250 = input3250.size

        if (n3250 < 5) {
            return input3250.copyOf()
        }

        val output3250 = DoubleArray(n3250)

        for (i3250 in 0 until n3250) {
            val im23250 =
                (i3250 - 2 + n3250) % n3250
            val im13250 =
                (i3250 - 1 + n3250) % n3250
            val ip13250 =
                (i3250 + 1) % n3250
            val ip23250 =
                (i3250 + 2) % n3250

            output3250[i3250] =
                (
                        input3250[im23250] +
                                2.0 * input3250[im13250] +
                                3.0 * input3250[i3250] +
                                2.0 * input3250[ip13250] +
                                input3250[ip23250]
                        ) / 9.0
        }

        return output3250
    }

    private fun buildOmaOutline3250(
        radii3250: DoubleArray,
        center3250: SignedEdgeGeometry3250.Point3250
    ): List<SignedEdgeGeometry3250.Point3250> {
        return radii3250.indices.map { i3250 ->
            val angle3250 =
                -2.0 * PI * i3250 / radii3250.size

            SignedEdgeGeometry3250.Point3250(
                center3250.x3250 + radii3250[i3250] * cos(angle3250),
                center3250.y3250 + radii3250[i3250] * sin(angle3250)
            )
        }
    }

    private fun boxMm3250(
        points3250: List<SignedEdgeGeometry3250.Point3250>,
        pxPerMm3250: Double
    ): Pair<Double, Double> {
        if (
            points3250.isEmpty() ||
            !pxPerMm3250.isFinite() ||
            pxPerMm3250 <= 0.0
        ) {
            return Double.NaN to Double.NaN
        }

        val minX3250 = points3250.minOf { it.x3250 }
        val maxX3250 = points3250.maxOf { it.x3250 }
        val minY3250 = points3250.minOf { it.y3250 }
        val maxY3250 = points3250.maxOf { it.y3250 }

        return (
                (maxX3250 - minX3250) / pxPerMm3250
                ) to (
                (maxY3250 - minY3250) / pxPerMm3250
                )
    }

    private fun perimeterMm3250(
        points3250: List<SignedEdgeGeometry3250.Point3250>,
        pxPerMm3250: Double
    ): Double {
        if (
            points3250.size < 2 ||
            !pxPerMm3250.isFinite() ||
            pxPerMm3250 <= 0.0
        ) {
            return Double.NaN
        }

        var sumPx3250 = 0.0

        for (i3250 in points3250.indices) {
            val a3250 = points3250[i3250]
            val b3250 = points3250[
                (i3250 + 1) % points3250.size
            ]

            sumPx3250 += hypot(
                b3250.x3250 - a3250.x3250,
                b3250.y3250 - a3250.y3250
            )
        }

        return sumPx3250 / pxPerMm3250
    }
    private fun lowDefinitionForSed3250(
        src3250: Mat
    ): Mat {

        if (!SED_LOWDEF_ENABLED3250) {
            return src3250.clone()
        }

        val sourceW3250 =
            src3250.cols()

        val sourceH3250 =
            src3250.rows()

        if (
            sourceW3250 <= 0 ||
            sourceH3250 <= 0 ||
            sourceH3250 <= SED_LOWDEF_TARGET_HEIGHT3250
        ) {
            return src3250.clone()
        }

        val scale3250 =
            SED_LOWDEF_TARGET_HEIGHT3250.toDouble() /
                    sourceH3250.toDouble()

        val workW3250 =
            (sourceW3250.toDouble() * scale3250 + 0.5)
                .toInt()
                .coerceAtLeast(1)

        val workH3250 =
            SED_LOWDEF_TARGET_HEIGHT3250

        val small3250 =
            Mat()

        val restored3250 =
            Mat()

        Imgproc.resize(
            src3250,
            small3250,
            Size(
                workW3250.toDouble(),
                workH3250.toDouble()
            ),
            0.0,
            0.0,
            Imgproc.INTER_AREA
        )

        Imgproc.GaussianBlur(
            small3250,
            small3250,
            Size(
                3.0,
                3.0
            ),
            0.0
        )

        Imgproc.resize(
            small3250,
            restored3250,
            Size(
                sourceW3250.toDouble(),
                sourceH3250.toDouble()
            ),
            0.0,
            0.0,
            Imgproc.INTER_LINEAR
        )

        small3250.release()

        Log.d(
            "SED/LOWDEF",
            "source=${sourceW3250}x${sourceH3250} " +
                    "work=${workW3250}x${workH3250} " +
                    "scale=${"%.4f".format(scale3250)}"
        )

        return restored3250
    }
    private fun failure3250(
        reason3250: String,
        startedNs3250: Long,
        glareRunMm3250: Double = 0.0
    ) = Result3250(
        ok3250 = false,
        reason3250 = reason3250,
        outlinePx3250 = emptyList(),
        radiiPx3250 = DoubleArray(0),
        centerPx3250 = null,
        hBoxMm3250 = Double.NaN,
        vBoxMm3250 = Double.NaN,
        coverage3250 = 0.0,
        confidence3250 = 0.0,
        glareRunMm3250 = glareRunMm3250,
        elapsedMs3250 = elapsedMs3250(startedNs3250)
    )

    private fun elapsedMs3250(startedNs3250: Long): Double =
        (System.nanoTime() - startedNs3250) / 1_000_000.0
}

/**
 * Helper local al mismo archivo: detecta la primera corrida blanca cerrada
 * en las muestras ordenadas desde R45 hacia el centro.
 */
internal object RadialBinaryRunInline3250 {
    internal data class Run3250(
        val startIndex3250: Int,
        val endIndex3250: Int
    )

    internal fun firstClosedWhiteRun3250(
        samples3250: ByteArray
    ): Run3250? {
        var start3250 = -1

        for (i3250 in samples3250.indices) {
            val white3250 =
                (samples3250[i3250].toInt() and 0xff) != 0

            if (start3250 < 0) {
                if (white3250) {
                    start3250 = i3250
                }
            } else if (!white3250) {
                return Run3250(
                    startIndex3250 = start3250,
                    endIndex3250 = i3250 - 1
                )
            }
        }

        // Si llega blanco hasta el centro, no es una corrida cerrada.
        return null
    }
}

