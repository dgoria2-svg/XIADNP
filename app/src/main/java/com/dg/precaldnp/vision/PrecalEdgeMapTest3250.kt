package com.dg.precaldnp.vision

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.core.graphics.createBitmap
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import java.io.OutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Experimento aislado:
 *
 * captura Precal -> gray U8 -> EdgeMapBuilder3250 -> edgesU8
 *
 * NO usa:
 * - landmarks
 * - máscaras faciales
 * - veto anatómico
 * - ROI OD/OI
 * - radial del pipeline DNP
 * - scanner
 * - FIL prior
 *
 * NO modifica ninguna decisión del pipeline DNP.
 *
 * Genera:
 * - PRECAL_TEST_EDGEMAP.png
 * - PRECAL_TEST_MULTIHIT_MATCHED.png (si recibe RadialParams3250)
 * - PRECAL_TEST_TRACKS_RAW.png (tracks locales antes de coser)
 * - PRECAL_TEST_TRACKS.png (tracks después de merge, sin selector de aro)
 *
 * La evidencia multihit y los tracks NO eligen aro ni modifican resultados oficiales.
 */
object PrecalEdgeMapTest3250 {

    private const val TAG = "PrecalEdgeMapTest3250"

    // Auditoría visual de Precal: OFF.
    // Mantiene TODO el cálculo EdgeMap/congruencia que hoy alimenta LensTracer,
    // pero no escribe PNGs en Pictures/DNPxIA/debug3250.
    private const val SAVE_DEBUG_IMAGES_3250 = false

    private const val EDGE_DIR_OUTSIDE_IN_3250 = -1
    private const val EDGE_DIR_INSIDE_OUT_3250 = 1

    data class RadialParams3250(
        val centerX3250: Double,
        val centerY3250: Double,
        val searchRadiusPx3250: Double,
        val matchTolerancePx3250: Double = 1.0,
        val rayCount3250: Int = 800,

        // Congruencia radial MULTIHIT.
        // Un hit sobrevive sólo si pertenece a una cadena de rayos
        // consecutivos con radios compatibles. No mueve, interpola
        // ni selecciona ningún aro.
        val congruenceRadiusTolerancePx3250: Double = 4.0,
        val congruenceMinChainRays3250: Int = 8,

        // Parámetros del agrupamiento angular.
        // Son de AUDITORÍA: construyen tracks, NO eligen aro.
        val trackLinkTolerancePx3250: Double = 4.0,
        val trackMaxGapRays3250: Int = 2,
        val trackSlopeWeight3250: Double = 0.35,

        // Identidad local del track.
        // rank=0 significa el hit MÁS EXTERNO del rayo.
        // Se usa como evidencia blanda: no decide aro.
        val trackRankWeight3250: Double = 0.75,
        val trackMaxRankJump3250: Int = 2,

        // Predicción XY a partir de los dos últimos puntos.
        // Ayuda a no saltar entre curvas paralelas cercanas.
        val trackXyWeight3250: Double = 0.25,
        val trackXyTolerancePx3250: Double = 10.0,

        // Segunda etapa: cose fragmentos compatibles.
        // Sigue sin seleccionar aro.
        val mergeMaxGapRays3250: Int = 6,
        val mergeRadiusTolerancePx3250: Double = 6.0,
        val mergeXyTolerancePx3250: Double = 14.0,
        val mergeSlopeTolerancePxPerRay3250: Double = 2.5,
        val mergeMaxRankJump3250: Int = 2
    )

    data class EdgeRun3250(
        val startRadiusPx3250: Double,
        val endRadiusPx3250: Double,

        val centerRadiusPx3250: Double,

        val startIndex3250: Int,
        val endIndex3250: Int,

        val xPx3250: Int,
        val yPx3250: Int,

        // Dirección de barrido solamente:
        // -1 = OUTSIDE -> IN
        // +1 = INSIDE -> OUT
        // NO es polaridad de gradiente/Sobel.
        val edgeDir3250: Int
    )

    data class RadialEdgeRay3250(
        val angleRad3250: Double,

        val outsideInRuns3250: List<EdgeRun3250>,
        val insideOutRuns3250: List<EdgeRun3250>
    )

    data class MatchedEdgeRun3250(
        val outside3250: EdgeRun3250,
        val inside3250: EdgeRun3250,

        val radiusPx3250: Double
    )

    data class RadialEdgeEvidence3250(
        val rays3250: List<RadialEdgeRay3250>,
        val matchedRuns3250: List<List<MatchedEdgeRun3250>>
    )

    data class RadialTrackPoint3250(
        val rayIndex3250: Int,
        val angleRad3250: Double,
        val radiusPx3250: Double,

        // 0 = hit más externo del rayo.
        // Sólo describe orden radial; NO significa "aro".
        val rankInRay3250: Int,

        val xPx3250: Double,
        val yPx3250: Double,
        val matchedRun3250: MatchedEdgeRun3250
    )

    data class RadialEdgeTrack3250(
        val id3250: Int,
        val points3250: List<RadialTrackPoint3250>,
        val angularCoverageFrac3250: Double,
        val meanRadiusPx3250: Double,
        val radiusStdPx3250: Double,
        val maxInternalGapRays3250: Int
    )

    private data class MutableRadialTrack3250(
        val id3250: Int,
        val points3250: MutableList<RadialTrackPoint3250>
    )

    private data class TrackLinkCandidate3250(
        val trackIndex3250: Int,
        val hitIndex3250: Int,
        val cost3250: Double
    )

    private data class TrackMergeCandidate3250(
        val fromIndex3250: Int,
        val toIndex3250: Int,
        val cost3250: Double
    )

    data class Result3250(
        val ok3250: Boolean,
        val reason3250: String,
        val grayUri3250: Uri?,
        val edgeUri3250: Uri?,
        val matchedOverlayUri3250: Uri?,
        val trackOverlayUri3250: Uri?,
        val tracks3250: List<RadialEdgeTrack3250>,
        val width3250: Int,
        val height3250: Int,
        val edgeNnz3250: Int,
        val edgeDensity3250: Float,
        val edgeThreshold3250: Float,
        val radialEvidence3250: RadialEdgeEvidence3250?,
        val outsideRunCount3250: Int,
        val insideRunCount3250: Int,
        val matchedRunCount3250: Int,

        // Un radio por rayo después de la congruencia radial.
        // NaN = sin evidencia congruente.
        // Si sobreviven varias capas, conserva la más externa.
        val congruentFirstRadiiPx3250: DoubleArray
    )

    private data class RadialSample3250(
        val radiusPx3250: Double,
        val xPx3250: Int,
        val yPx3250: Int,
        val index3250: Int
    )

    /**
     * Entrada cómoda si la captura de Precal ya está como Uri
     * (Galería / MediaStore / selector de imagen).
     */
    fun runFromUri3250(
        context3250: Context,
        imageUri3250: Uri,
        radialParams3250: RadialParams3250? = null
    ): Result3250 {

        val bitmap3250 =
            try {
                context3250.contentResolver
                    .openInputStream(imageUri3250)
                    ?.use { input3250 ->
                        BitmapFactory.decodeStream(input3250)
                    }
            } catch (t3250: Throwable) {
                Log.e(TAG, "PRECAL_EDGE_TEST3250 decode Uri failed", t3250)
                null
            }

        if (bitmap3250 == null) {
            return failure3250("bitmap_decode_failed")
        }

        return try {
            runFromBitmap3250(
                context3250 = context3250,
                precalBitmap3250 = bitmap3250,
                radialParams3250 = radialParams3250
            )
        } finally {
            try {
                bitmap3250.recycle()
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * Entrada directa si ya tenés la captura de Precal como Bitmap.
     */
    fun runFromBitmap3250(
        context3250: Context,
        precalBitmap3250: Bitmap,
        radialParams3250: RadialParams3250? = null
    ): Result3250 {

        if (
            precalBitmap3250.width <= 0 ||
            precalBitmap3250.height <= 0
        ) {
            return failure3250("invalid_bitmap")
        }

        val width3250 = precalBitmap3250.width
        val height3250 = precalBitmap3250.height

        val grayU83250 =
            try {
                bitmapToGrayU83250(
                    bitmap3250 = precalBitmap3250
                )
            } catch (t3250: Throwable) {
                Log.e(TAG, "PRECAL_EDGE_TEST3250 gray failed", t3250)
                return failure3250("gray_failed")
            }

        if (grayU83250.size != width3250 * height3250) {
            return failure3250("gray_size_mismatch")
        }

        /*
         * ÉSTA ES LA PRUEBA.
         *
         * Usamos solamente la ruta gray del EdgeMap.
         *
         * Sin:
         * - maskFull
         * - region mask
         * - presegmentación Bitmap
         * - máscaras faciales
         */
        val edgePack3250 =
            try {

                EdgeMapBuilder3250
                    .buildRoiEdgePackFromBitmap3250(
                        stillBmp = precalBitmap3250,

                        roiRectGlobal3250 =
                            android.graphics.Rect(
                                0,
                                0,
                                width3250,
                                height3250
                            ),

                        debugTag3250 = "PRECAL_TEST",

                        // CLAVE DEL EXPERIMENTO:
                        // sin máscaras faciales ni veto anatómico.
                        vetoMaskRoiU83250 = null
                    )

            } catch (t3250: Throwable) {

                Log.e(
                    TAG,
                    "PRECAL_EDGE_TEST3250 EdgeMap failed",
                    t3250
                )

                return failure3250(
                    "edgemap_failed"
                )
            }

        val edgeU83250 =
            edgePack3250.detectorInputU83250

        if (edgeU83250.size != width3250 * height3250) {
            return failure3250("edge_size_mismatch")
        }

        val grayUri3250: Uri? = null

        val edgeUri3250 =
            saveU8Png3250(
                context3250 = context3250,
                dataU83250 = edgeU83250,
                width3250 = width3250,
                height3250 = height3250,
                displayName3250 = "PRECAL_TEST_EDGEMAP.png"
            )

        val radialEvidence3250 =
            if (radialParams3250 != null) {
                try {
                    buildRadialEdgeEvidence3250(
                        edgeU83250 = edgeU83250,
                        width3250 = width3250,
                        height3250 = height3250,
                        params3250 = radialParams3250
                    )
                } catch (t3250: Throwable) {
                    Log.e(
                        TAG,
                        "PRECAL_EDGE_MULTI3250 build failed",
                        t3250
                    )
                    return failure3250("radial_evidence_failed")
                }
            } else {
                null
            }

        val outsideRunCount3250 =
            radialEvidence3250
                ?.rays3250
                ?.sumOf { it.outsideInRuns3250.size }
                ?: 0

        val insideRunCount3250 =
            radialEvidence3250
                ?.rays3250
                ?.sumOf { it.insideOutRuns3250.size }
                ?: 0

        val matchedRunCount3250 =
            radialEvidence3250
                ?.matchedRuns3250
                ?.sumOf { it.size }
                ?: 0

        val matchedOverlayUri3250 =
            if (
                radialEvidence3250 != null &&
                radialParams3250 != null
            ) {
                saveMatchedOverlay3250(
                    context3250 = context3250,
                    sourceBitmap3250 = precalBitmap3250,
                    evidence3250 = radialEvidence3250,
                    params3250 = radialParams3250,
                    displayName3250 = "PRECAL_TEST_MULTIHIT_MATCHED.png"
                )
            } else {
                null
            }

        // ---------------------------------------------------------
        // CONGRUENCIA RADIAL MULTIHIT
        //
        // No elige aro, no pega tracks y no rellena huecos.
        // Solamente conserva hits que participan de una cadena
        // de distancia radial compatible entre rayos consecutivos.
        // ---------------------------------------------------------
        val congruentEvidence3250 =
            if (
                radialEvidence3250 != null &&
                radialParams3250 != null
            ) {
                try {
                    buildRadialDistanceCongruence3250(
                        evidence3250 = radialEvidence3250,
                        params3250 = radialParams3250
                    )
                } catch (t3250: Throwable) {
                    Log.e(
                        TAG,
                        "PRECAL_EDGE_CONGRUENCE3250 build failed",
                        t3250
                    )
                    radialEvidence3250
                }
            } else {
                null
            }

        val congruentRunCount3250 =
            congruentEvidence3250
                ?.matchedRuns3250
                ?.sumOf { it.size }
                ?: 0

        // ---------------------------------------------------------
        // FIRST CONGRUENTE POR RAYO
        //
        // La congruencia ya quitó la evidencia radial aislada.
        // Acá NO se pega, NO se interpola y NO se usan tracks:
        // si quedan varias capas congruentes en un rayo, se toma
        // solamente la más externa (máximo radio).
        // ---------------------------------------------------------
        val congruentFirstRadiiPx3250 =
            if (congruentEvidence3250 != null) {
                DoubleArray(
                    congruentEvidence3250.matchedRuns3250.size
                ) { rayIndex3250 ->
                    congruentEvidence3250
                        .matchedRuns3250[rayIndex3250]
                        .maxOfOrNull { match3250 ->
                            match3250.radiusPx3250
                        }
                        ?: Double.NaN
                }
            } else {
                DoubleArray(0)
            }

        val congruentFirstCount3250 =
            congruentFirstRadiiPx3250.count { radius3250 ->
                radius3250.isFinite() && radius3250 > 0.0
            }

        if (congruentFirstRadiiPx3250.isNotEmpty()) {
            Log.d(
                TAG,
                "PRECAL_EDGE_CONGRUENT_FIRST3250 " +
                        "rays=${congruentFirstRadiiPx3250.size} " +
                        "direct=${congruentFirstCount3250} " +
                        "coverage=" +
                        String.format(
                            java.util.Locale.US,
                            "%.4f",
                            congruentFirstCount3250.toDouble() /
                                    congruentFirstRadiiPx3250.size.toDouble()
                        )
            )
        }

        val congruentOverlayUri3250 =
            if (
                congruentEvidence3250 != null &&
                radialParams3250 != null
            ) {
                saveMatchedOverlay3250(
                    context3250 = context3250,
                    sourceBitmap3250 = precalBitmap3250,
                    evidence3250 = congruentEvidence3250,
                    params3250 = radialParams3250,
                    displayName3250 = "PRECAL_TEST_CONGRUENT.png"
                )
            } else {
                null
            }
// ---------------------------------------------------------
// TRACKS SOBRE EVIDENCIA CONGRUENTE
//
// A partir de acá la evidencia radial aislada ya no participa.
//
// NO se inventan puntos.
// NO se rellena ningún hueco.
// NO se selecciona todavía el FIL.
// ---------------------------------------------------------
        val rawTracks3250 =
            if (
                congruentEvidence3250 != null &&
                radialParams3250 != null
            ) {
                try {
                    buildRadialEdgeTracks3250(
                        evidence3250 = congruentEvidence3250,
                        params3250 = radialParams3250
                    )
                } catch (t3250: Throwable) {
                    Log.e(
                        TAG,
                        "PRECAL_EDGE_TRACKS3250 build failed",
                        t3250
                    )
                    emptyList()
                }
            } else {
                emptyList()
            }

        val tracks3250 =
            if (
                rawTracks3250.isNotEmpty() &&
                radialParams3250 != null
            ) {
                try {
                    mergeRadialEdgeTracks3250(
                        rawTracks3250 = rawTracks3250,
                        rayCount3250 =
                            radialEvidence3250?.rays3250?.size
                                ?: radialParams3250.rayCount3250,
                        params3250 = radialParams3250
                    )
                } catch (t3250: Throwable) {
                    Log.e(
                        TAG,
                        "PRECAL_EDGE_TRACKS3250 merge failed",
                        t3250
                    )
                    rawTracks3250
                }
            } else {
                emptyList()
            }

        val rawTrackOverlayUri3250 =
            if (
                rawTracks3250.isNotEmpty() &&
                radialParams3250 != null
            ) {
                saveTrackOverlay3250(
                    context3250 = context3250,
                    sourceBitmap3250 = precalBitmap3250,
                    tracks3250 = rawTracks3250,
                    params3250 = radialParams3250,
                    displayName3250 = "PRECAL_TEST_TRACKS_RAW.png"
                )
            } else {
                null
            }

        val trackOverlayUri3250 =
            if (
                tracks3250.isNotEmpty() &&
                radialParams3250 != null
            ) {
                saveTrackOverlay3250(
                    context3250 = context3250,
                    sourceBitmap3250 = precalBitmap3250,
                    tracks3250 = tracks3250,
                    params3250 = radialParams3250,
                    displayName3250 = "PRECAL_TEST_TRACKS.png"
                )
            } else {
                null
            }

        if (radialEvidence3250 != null) {
            Log.d(
                TAG,
                "PRECAL_EDGE_MULTI3250 " +
                        "rays=${radialEvidence3250.rays3250.size} " +
                        "outRuns=$outsideRunCount3250 " +
                        "inRuns=$insideRunCount3250 " +
                        "matched=$matchedRunCount3250 " +
                        "overlay=$matchedOverlayUri3250"
            )
        }

        if (congruentEvidence3250 != null && radialParams3250 != null) {
            Log.d(
                TAG,
                "PRECAL_EDGE_CONGRUENCE3250 " +
                        "matched=$matchedRunCount3250 " +
                        "kept=$congruentRunCount3250 " +
                        "removed=${(matchedRunCount3250 - congruentRunCount3250).coerceAtLeast(0)} " +
                        "tolPx=${radialParams3250.congruenceRadiusTolerancePx3250} " +
                        "minChainRays=${radialParams3250.congruenceMinChainRays3250} " +
                        "overlay=$congruentOverlayUri3250"
            )
        }

        if (tracks3250.isNotEmpty()) {
            val rawLongest3250 =
                rawTracks3250.maxOfOrNull { it.points3250.size } ?: 0

            val mergedLongest3250 =
                tracks3250.maxOfOrNull { it.points3250.size } ?: 0

            val maxCoverage3250 =
                tracks3250.maxOfOrNull { it.angularCoverageFrac3250 } ?: 0.0

            Log.d(
                TAG,
                "PRECAL_EDGE_TRACKS3250 " +
                        "rawTracks=${rawTracks3250.size} " +
                        "mergedTracks=${tracks3250.size} " +
                        "points=${tracks3250.sumOf { it.points3250.size }} " +
                        "rawLongest=$rawLongest3250 " +
                        "mergedLongest=$mergedLongest3250 " +
                        "maxCoverage=${String.format(java.util.Locale.US, "%.4f", maxCoverage3250)} " +
                        "linkTolPx=${radialParams3250?.trackLinkTolerancePx3250} " +
                        "maxGapRays=${radialParams3250?.trackMaxGapRays3250} " +
                        "mergeGapRays=${radialParams3250?.mergeMaxGapRays3250} " +
                        "rawOverlay=$rawTrackOverlayUri3250 " +
                        "overlay=$trackOverlayUri3250"
            )

            tracks3250
                .sortedByDescending { it.points3250.size }
                .take(20)
                .forEach { track3250 ->
                    val first3250 =
                        track3250.points3250.firstOrNull()

                    val last3250 =
                        track3250.points3250.lastOrNull()

                    Log.d(
                        TAG,
                        "PRECAL_EDGE_TRACK3250 " +
                                "id=${track3250.id3250} " +
                                "points=${track3250.points3250.size} " +
                                "firstRay=${first3250?.rayIndex3250} " +
                                "lastRay=${last3250?.rayIndex3250} " +
                                "firstRank=${first3250?.rankInRay3250} " +
                                "lastRank=${last3250?.rankInRay3250} " +
                                "coverage=${String.format(java.util.Locale.US, "%.4f", track3250.angularCoverageFrac3250)} " +
                                "meanR=${String.format(java.util.Locale.US, "%.2f", track3250.meanRadiusPx3250)} " +
                                "stdR=${String.format(java.util.Locale.US, "%.2f", track3250.radiusStdPx3250)}"
                    )
                }
        }

        Log.d(
            TAG,
            "PRECAL_EDGE_TEST3250 " +
                    "ok=1 " +
                    "size=${width3250}x${height3250} " +
                    "thr=${edgePack3250.thrScore3250} " +
                    "pctl=${edgePack3250.pctlScore3250} " +
                    "rawNZ=${edgePack3250.nonZeroRaw3250} " +
                    "postNZ=${edgePack3250.nonZeroPost3250} " +
                    "grayUri=$grayUri3250 " +
                    "edgeUri=$edgeUri3250"
        )


        return Result3250(
            ok3250 = true,
            reason3250 = "ok",
            grayUri3250 = grayUri3250,
            edgeUri3250 = edgeUri3250,
            matchedOverlayUri3250 = matchedOverlayUri3250,
            trackOverlayUri3250 = trackOverlayUri3250,
            tracks3250 = tracks3250,
            width3250 = width3250,
            height3250 = height3250,
            edgeNnz3250 =
                edgePack3250.nonZeroPost3250,

            edgeDensity3250 =
                edgePack3250.nonZeroPost3250.toFloat() /
                        (width3250 * height3250)
                            .toFloat()
                            .coerceAtLeast(1f),

            edgeThreshold3250 =
                edgePack3250.thrScore3250.toFloat(),

            radialEvidence3250 = radialEvidence3250,
            outsideRunCount3250 = outsideRunCount3250,
            insideRunCount3250 = insideRunCount3250,
            matchedRunCount3250 = matchedRunCount3250,
            congruentFirstRadiiPx3250 = congruentFirstRadiiPx3250
        )
    }

    // ---------------------------------------------------------
    // RADIAL MULTIHIT EVIDENCE
    //
    // Esta etapa OBSERVA solamente.
    //
    // - Construye todos los runs de EdgeMap por rayo.
    // - Barre OUTSIDE -> IN e INSIDE -> OUT.
    // - Confirma por cercanía radial.
    // - NO elige aro.
    // - NO arma tracks entre ángulos.
    // - NO usa tangente.
    // - NO usa Sobel.
    // ---------------------------------------------------------

    private fun buildRadialEdgeEvidence3250(
        edgeU83250: ByteArray,
        width3250: Int,
        height3250: Int,
        params3250: RadialParams3250
    ): RadialEdgeEvidence3250 {

        require(width3250 > 2 && height3250 > 2) {
            "invalid_edge_size"
        }

        require(edgeU83250.size == width3250 * height3250) {
            "edge_size_mismatch"
        }

        require(
            params3250.centerX3250.isFinite() &&
                    params3250.centerY3250.isFinite()
        ) {
            "invalid_center"
        }

        require(
            params3250.centerX3250 >= 0.0 &&
                    params3250.centerX3250 < width3250.toDouble() &&
                    params3250.centerY3250 >= 0.0 &&
                    params3250.centerY3250 < height3250.toDouble()
        ) {
            "center_outside_image"
        }

        require(
            params3250.searchRadiusPx3250.isFinite() &&
                    params3250.searchRadiusPx3250 > 1.0
        ) {
            "invalid_search_radius"
        }

        require(
            params3250.matchTolerancePx3250.isFinite() &&
                    params3250.matchTolerancePx3250 >= 0.0
        ) {
            "invalid_match_tolerance"
        }

        val rayCount3250 =
            params3250.rayCount3250.coerceAtLeast(360)

        val rays3250 =
            ArrayList<RadialEdgeRay3250>(rayCount3250)

        val matchedByRay3250 =
            ArrayList<List<MatchedEdgeRun3250>>(rayCount3250)

        for (rayIndex3250 in 0 until rayCount3250) {

            val angleRad3250 =
                2.0 * PI *
                        rayIndex3250.toDouble() /
                        rayCount3250.toDouble()

            /*
             * Importante:
             * se genera UNA sola grilla radial por rayo.
             *
             * OUT->IN e IN->OUT recorren exactamente las mismas muestras
             * en orden inverso. Así, cualquier diferencia entre ambos
             * sentidos es visible y no viene de usar dos grillas distintas.
             */
            val samplesInsideOut3250 =
                buildRadialSamples3250(
                    width3250 = width3250,
                    height3250 = height3250,
                    centerX3250 = params3250.centerX3250,
                    centerY3250 = params3250.centerY3250,
                    angleRad3250 = angleRad3250,
                    searchRadiusPx3250 =
                        params3250.searchRadiusPx3250
                )

            val insideOutRuns3250 =
                scanRuns3250(
                    samples3250 = samplesInsideOut3250,
                    edgeU83250 = edgeU83250,
                    centerX3250 = params3250.centerX3250,
                    centerY3250 = params3250.centerY3250,
                    angleRad3250 = angleRad3250,
                    edgeDir3250 = EDGE_DIR_INSIDE_OUT_3250
                )

            val outsideInRuns3250 =
                scanRuns3250(
                    samples3250 =
                        samplesInsideOut3250.asReversed(),
                    edgeU83250 = edgeU83250,
                    centerX3250 = params3250.centerX3250,
                    centerY3250 = params3250.centerY3250,
                    angleRad3250 = angleRad3250,
                    edgeDir3250 = EDGE_DIR_OUTSIDE_IN_3250
                )

            val matchedRuns3250 =
                matchRuns3250(
                    outside3250 = outsideInRuns3250,
                    inside3250 = insideOutRuns3250,
                    pxTolerance3250 =
                        params3250.matchTolerancePx3250
                )

            rays3250 +=
                RadialEdgeRay3250(
                    angleRad3250 = angleRad3250,
                    outsideInRuns3250 = outsideInRuns3250,
                    insideOutRuns3250 = insideOutRuns3250
                )

            matchedByRay3250 += matchedRuns3250
        }

        return RadialEdgeEvidence3250(
            rays3250 = rays3250,
            matchedRuns3250 = matchedByRay3250
        )
    }

    /**
     * Genera una única secuencia radial creciente desde el centro hacia afuera.
     *
     * El paso físico queda <= 1 px.
     * Los píxeles repetidos por roundToInt() se eliminan.
     */
    private fun buildRadialSamples3250(
        width3250: Int,
        height3250: Int,
        centerX3250: Double,
        centerY3250: Double,
        angleRad3250: Double,
        searchRadiusPx3250: Double
    ): List<RadialSample3250> {

        val ux3250 = cos(angleRad3250)
        val uy3250 = sin(angleRad3250)

        val stepCount3250 =
            ceil(searchRadiusPx3250)
                .toInt()
                .coerceAtLeast(1)

        val samples3250 =
            ArrayList<RadialSample3250>(stepCount3250)

        var previousIndex3250 = -1

        for (step3250 in 1..stepCount3250) {

            val radiusPx3250 =
                searchRadiusPx3250 *
                        step3250.toDouble() /
                        stepCount3250.toDouble()

            val xPx3250 =
                (
                        centerX3250 +
                                ux3250 * radiusPx3250
                        ).roundToInt()

            val yPx3250 =
                (
                        centerY3250 +
                                uy3250 * radiusPx3250
                        ).roundToInt()

            if (
                xPx3250 !in 0 until width3250 ||
                yPx3250 !in 0 until height3250
            ) {
                continue
            }

            val index3250 =
                yPx3250 * width3250 + xPx3250

            if (index3250 == previousIndex3250) {
                continue
            }

            previousIndex3250 = index3250

            samples3250 +=
                RadialSample3250(
                    radiusPx3250 = radiusPx3250,
                    xPx3250 = xPx3250,
                    yPx3250 = yPx3250,
                    index3250 = index3250
                )
        }

        return samples3250
    }

    /**
     * Convierte la secuencia binaria radial:
     *
     * 000111100011100
     *
     * en runs continuos de EdgeMap.
     *
     * Un run representa una banda continua de píxeles edge sobre el rayo,
     * NO un hit individual por píxel.
     */
    private fun scanRuns3250(
        samples3250: List<RadialSample3250>,
        edgeU83250: ByteArray,
        centerX3250: Double,
        centerY3250: Double,
        angleRad3250: Double,
        edgeDir3250: Int
    ): List<EdgeRun3250> {

        if (samples3250.isEmpty()) {
            return emptyList()
        }

        val output3250 =
            ArrayList<EdgeRun3250>()

        var runStart3250: RadialSample3250? = null
        var runEnd3250: RadialSample3250? = null

        fun closeRun3250() {

            val start3250 =
                runStart3250 ?: return

            val end3250 =
                runEnd3250 ?: start3250

            val centerRadiusPx3250 =
                (
                        start3250.radiusPx3250 +
                                end3250.radiusPx3250
                        ) * 0.5

            val xPx3250 =
                (
                        centerX3250 +
                                cos(angleRad3250) *
                                centerRadiusPx3250
                        ).roundToInt()

            val yPx3250 =
                (
                        centerY3250 +
                                sin(angleRad3250) *
                                centerRadiusPx3250
                        ).roundToInt()

            output3250 +=
                EdgeRun3250(
                    startRadiusPx3250 =
                        start3250.radiusPx3250,

                    endRadiusPx3250 =
                        end3250.radiusPx3250,

                    centerRadiusPx3250 =
                        centerRadiusPx3250,

                    startIndex3250 =
                        start3250.index3250,

                    endIndex3250 =
                        end3250.index3250,

                    xPx3250 =
                        xPx3250,

                    yPx3250 =
                        yPx3250,

                    edgeDir3250 =
                        edgeDir3250
                )

            runStart3250 = null
            runEnd3250 = null
        }

        for (sample3250 in samples3250) {

            val edgeOn3250 =
                (edgeU83250[sample3250.index3250].toInt() and 0xff) != 0

            if (edgeOn3250) {

                if (runStart3250 == null) {
                    runStart3250 = sample3250
                }

                runEnd3250 = sample3250

            } else if (runStart3250 != null) {

                closeRun3250()
            }
        }

        if (runStart3250 != null) {
            closeRun3250()
        }

        return output3250
    }

    /**
     * Matching estrictamente radial.
     *
     * NO usa:
     * - orden FIRST/SECOND/THIRD
     * - tangente
     * - continuidad con rayos vecinos
     * - fuerza Sobel
     * - forma esperada
     *
     * Cada run IN puede participar en un único match.
     */
    private fun matchRuns3250(
        outside3250: List<EdgeRun3250>,
        inside3250: List<EdgeRun3250>,
        pxTolerance3250: Double
    ): List<MatchedEdgeRun3250> {

        if (
            outside3250.isEmpty() ||
            inside3250.isEmpty()
        ) {
            return emptyList()
        }

        val insideUsed3250 =
            BooleanArray(inside3250.size)

        val output3250 =
            ArrayList<MatchedEdgeRun3250>()

        for (outsideRun3250 in outside3250) {

            var bestInsideIndex3250 = -1
            var bestDeltaPx3250 =
                Double.POSITIVE_INFINITY

            for (insideIndex3250 in inside3250.indices) {

                if (insideUsed3250[insideIndex3250]) {
                    continue
                }

                val insideRun3250 =
                    inside3250[insideIndex3250]

                val deltaPx3250 =
                    abs(
                        outsideRun3250.centerRadiusPx3250 -
                                insideRun3250.centerRadiusPx3250
                    )

                if (deltaPx3250 < bestDeltaPx3250) {
                    bestDeltaPx3250 = deltaPx3250
                    bestInsideIndex3250 = insideIndex3250
                }
            }

            if (
                bestInsideIndex3250 >= 0 &&
                bestDeltaPx3250 <= pxTolerance3250
            ) {

                val insideRun3250 =
                    inside3250[bestInsideIndex3250]

                insideUsed3250[bestInsideIndex3250] =
                    true

                output3250 +=
                    MatchedEdgeRun3250(
                        outside3250 = outsideRun3250,
                        inside3250 = insideRun3250,
                        radiusPx3250 =
                            (
                                    outsideRun3250.centerRadiusPx3250 +
                                            insideRun3250.centerRadiusPx3250
                                    ) * 0.5
                    )
            }
        }

        return output3250
    }

    // ---------------------------------------------------------
    // CONGRUENCIA RADIAL MULTIHIT
    //
    // Cada hit se conserva sólo si pertenece a AL MENOS UNA cadena
    // de rayos consecutivos con radios compatibles. Varias capas
    // paralelas pueden sobrevivir a la vez.
    //
    // NO selecciona hit único, NO interpola, NO rellena huecos,
    // NO une capas y NO elige aro.
    // ---------------------------------------------------------

    private fun buildRadialDistanceCongruence3250(
        evidence3250: RadialEdgeEvidence3250,
        params3250: RadialParams3250
    ): RadialEdgeEvidence3250 {

        val byRay3250 = evidence3250.matchedRuns3250
        val rayCount3250 = byRay3250.size

        if (rayCount3250 <= 1) return evidence3250

        val tolerancePx3250 =
            params3250.congruenceRadiusTolerancePx3250
                .coerceAtLeast(0.0)

        val minChainRays3250 =
            params3250.congruenceMinChainRays3250
                .coerceIn(1, rayCount3250)

        // Duplicamos 0..N-1 dos veces para tratar N-1 -> 0 como vecinos.
        val extendedCount3250 = rayCount3250 * 2

        val forwardLen3250 =
            Array(extendedCount3250) { extendedIndex3250 ->
                IntArray(
                    byRay3250[extendedIndex3250 % rayCount3250].size
                ) { 1 }
            }

        for (extendedIndex3250 in 1 until extendedCount3250) {
            val currentRuns3250 =
                byRay3250[extendedIndex3250 % rayCount3250]
            val previousRuns3250 =
                byRay3250[(extendedIndex3250 - 1) % rayCount3250]

            for (currentIndex3250 in currentRuns3250.indices) {
                val currentRadius3250 =
                    currentRuns3250[currentIndex3250].radiusPx3250

                var bestLength3250 = 1

                for (previousIndex3250 in previousRuns3250.indices) {
                    val previousRadius3250 =
                        previousRuns3250[previousIndex3250].radiusPx3250

                    if (
                        abs(currentRadius3250 - previousRadius3250) <=
                        tolerancePx3250
                    ) {
                        bestLength3250 =
                            maxOf(
                                bestLength3250,
                                forwardLen3250[extendedIndex3250 - 1][previousIndex3250] + 1
                            ).coerceAtMost(rayCount3250)
                    }
                }

                forwardLen3250[extendedIndex3250][currentIndex3250] =
                    bestLength3250
            }
        }

        val backwardLen3250 =
            Array(extendedCount3250) { extendedIndex3250 ->
                IntArray(
                    byRay3250[extendedIndex3250 % rayCount3250].size
                ) { 1 }
            }

        for (extendedIndex3250 in extendedCount3250 - 2 downTo 0) {
            val currentRuns3250 =
                byRay3250[extendedIndex3250 % rayCount3250]
            val nextRuns3250 =
                byRay3250[(extendedIndex3250 + 1) % rayCount3250]

            for (currentIndex3250 in currentRuns3250.indices) {
                val currentRadius3250 =
                    currentRuns3250[currentIndex3250].radiusPx3250

                var bestLength3250 = 1

                for (nextIndex3250 in nextRuns3250.indices) {
                    val nextRadius3250 =
                        nextRuns3250[nextIndex3250].radiusPx3250

                    if (
                        abs(currentRadius3250 - nextRadius3250) <=
                        tolerancePx3250
                    ) {
                        bestLength3250 =
                            maxOf(
                                bestLength3250,
                                backwardLen3250[extendedIndex3250 + 1][nextIndex3250] + 1
                            ).coerceAtMost(rayCount3250)
                    }
                }

                backwardLen3250[extendedIndex3250][currentIndex3250] =
                    bestLength3250
            }
        }

        val filteredByRay3250 =
            ArrayList<List<MatchedEdgeRun3250>>(rayCount3250)

        for (rayIndex3250 in 0 until rayCount3250) {
            val runs3250 = byRay3250[rayIndex3250]
            val kept3250 = ArrayList<MatchedEdgeRun3250>(runs3250.size)

            for (hitIndex3250 in runs3250.indices) {
                val firstOccurrence3250 = rayIndex3250
                val secondOccurrence3250 = rayIndex3250 + rayCount3250

                val supportFirst3250 =
                    (
                            forwardLen3250[firstOccurrence3250][hitIndex3250] +
                                    backwardLen3250[firstOccurrence3250][hitIndex3250] - 1
                            ).coerceAtMost(rayCount3250)

                val supportSecond3250 =
                    (
                            forwardLen3250[secondOccurrence3250][hitIndex3250] +
                                    backwardLen3250[secondOccurrence3250][hitIndex3250] - 1
                            ).coerceAtMost(rayCount3250)

                val supportLength3250 =
                    maxOf(supportFirst3250, supportSecond3250)

                if (supportLength3250 >= minChainRays3250) {
                    kept3250 += runs3250[hitIndex3250]
                }
            }

            filteredByRay3250 += kept3250
        }

        return RadialEdgeEvidence3250(
            rays3250 = evidence3250.rays3250,
            matchedRuns3250 = filteredByRay3250
        )
    }

    // ---------------------------------------------------------
    // ANGULAR TRACKS 3250
    //
    // Agrupa la evidencia ya observada entre rayos vecinos.
    //
    // IMPORTANTE:
    // - NO selecciona aro.
    // - NO descarta tracks cortos.
    // - NO usa HBOX/VBOX/OMA.
    // - NO usa forma esperada.
    //
    // Un track es solamente una cadena de MatchedEdgeRun3250
    // compatible angularmente.
    // ---------------------------------------------------------

    private fun buildRadialEdgeTracks3250(
        evidence3250: RadialEdgeEvidence3250,
        params3250: RadialParams3250
    ): List<RadialEdgeTrack3250> {

        val rayCount3250 = evidence3250.rays3250.size

        if (rayCount3250 <= 0) {
            return emptyList()
        }

        require(
            params3250.trackLinkTolerancePx3250.isFinite() &&
                    params3250.trackLinkTolerancePx3250 > 0.0
        ) {
            "invalid_track_link_tolerance"
        }

        require(params3250.trackMaxGapRays3250 >= 0) {
            "invalid_track_max_gap"
        }

        require(
            params3250.trackSlopeWeight3250.isFinite() &&
                    params3250.trackSlopeWeight3250 >= 0.0
        ) {
            "invalid_track_slope_weight"
        }

        require(
            params3250.trackRankWeight3250.isFinite() &&
                    params3250.trackRankWeight3250 >= 0.0 &&
                    params3250.trackMaxRankJump3250 >= 0
        ) {
            "invalid_track_rank_params"
        }

        require(
            params3250.trackXyWeight3250.isFinite() &&
                    params3250.trackXyWeight3250 >= 0.0 &&
                    params3250.trackXyTolerancePx3250.isFinite() &&
                    params3250.trackXyTolerancePx3250 > 0.0
        ) {
            "invalid_track_xy_params"
        }

        val mutableTracks3250 =
            ArrayList<MutableRadialTrack3250>()

        var nextTrackId3250 = 0

        for (rayIndex3250 in 0 until rayCount3250) {

            val angleRad3250 =
                evidence3250.rays3250[rayIndex3250]
                    .angleRad3250

            val hits3250 =
                evidence3250.matchedRuns3250
                    .getOrNull(rayIndex3250)
                    .orEmpty()

            if (hits3250.isEmpty()) {
                continue
            }

            /*
             * Rank radial solamente descriptivo:
             *
             * rank=0 = hit MÁS EXTERNO del rayo.
             *
             * Se calcula desde afuera para que texto/reflejos internos
             * no desplacen continuamente el rank del borde exterior.
             * Sigue siendo una evidencia blanda, nunca una selección de aro.
             */
            val hitPoints3250 =
                hits3250
                    .sortedByDescending { it.radiusPx3250 }
                    .mapIndexed { rankInRay3250, hit3250 ->

                        val radiusPx3250 =
                            hit3250.radiusPx3250

                        RadialTrackPoint3250(
                            rayIndex3250 = rayIndex3250,
                            angleRad3250 = angleRad3250,
                            radiusPx3250 = radiusPx3250,
                            rankInRay3250 = rankInRay3250,
                            xPx3250 =
                                params3250.centerX3250 +
                                        cos(angleRad3250) *
                                        radiusPx3250,
                            yPx3250 =
                                params3250.centerY3250 +
                                        sin(angleRad3250) *
                                        radiusPx3250,
                            matchedRun3250 = hit3250
                        )
                    }

            val candidates3250 =
                ArrayList<TrackLinkCandidate3250>()

            for (trackIndex3250 in mutableTracks3250.indices) {

                val track3250 =
                    mutableTracks3250[trackIndex3250]

                val last3250 =
                    track3250.points3250.lastOrNull()
                        ?: continue

                val rayGap3250 =
                    rayIndex3250 - last3250.rayIndex3250

                // rayGap=1 significa rayos vecinos sin hueco.
                // Permitimos trackMaxGapRays rayos AUSENTES.
                if (
                    rayGap3250 <= 0 ||
                    rayGap3250 > params3250.trackMaxGapRays3250 + 1
                ) {
                    continue
                }

                val prev3250 =
                    track3250.points3250
                        .getOrNull(track3250.points3250.size - 2)

                val previousSlopePxPerRay3250 =
                    if (
                        prev3250 != null &&
                        last3250.rayIndex3250 > prev3250.rayIndex3250
                    ) {
                        (
                                last3250.radiusPx3250 -
                                        prev3250.radiusPx3250
                                ) /
                                (
                                        last3250.rayIndex3250 -
                                                prev3250.rayIndex3250
                                        ).toDouble()
                    } else {
                        0.0
                    }

                val predictedRadiusPx3250 =
                    if (prev3250 != null) {
                        last3250.radiusPx3250 +
                                previousSlopePxPerRay3250 *
                                rayGap3250.toDouble()
                    } else {
                        last3250.radiusPx3250
                    }

                // Al atravesar un hueco permitimos algo más de radio,
                // pero sólo con crecimiento sqrt(gap), no lineal.
                val radialGatePx3250 =
                    params3250.trackLinkTolerancePx3250 *
                            sqrt(rayGap3250.toDouble())

                for (hitIndex3250 in hitPoints3250.indices) {

                    val hit3250 =
                        hitPoints3250[hitIndex3250]

                    val radialResidualPx3250 =
                        abs(
                            hit3250.radiusPx3250 -
                                    predictedRadiusPx3250
                        )

                    if (radialResidualPx3250 > radialGatePx3250) {
                        continue
                    }

                    val rankDelta3250 =
                        abs(
                            hit3250.rankInRay3250 -
                                    last3250.rankInRay3250
                        )

                    if (rankDelta3250 > params3250.trackMaxRankJump3250) {
                        continue
                    }

                    val newSlopePxPerRay3250 =
                        (
                                hit3250.radiusPx3250 -
                                        last3250.radiusPx3250
                                ) /
                                rayGap3250.toDouble()

                    val slopeDelta3250 =
                        if (prev3250 != null) {
                            abs(
                                newSlopePxPerRay3250 -
                                        previousSlopePxPerRay3250
                            )
                        } else {
                            0.0
                        }

                    /*
                     * Predicción XY:
                     *
                     * No proyectamos sólo por radio sobre el nuevo rayo.
                     * Extrapolamos el movimiento cartesiano de los dos
                     * últimos puntos. Eso agrega información de tangente
                     * local y ayuda cuando hay curvas paralelas cercanas.
                     */
                    val xyResidualPx3250 =
                        if (
                            prev3250 != null &&
                            last3250.rayIndex3250 > prev3250.rayIndex3250
                        ) {
                            val prevGapRays3250 =
                                (
                                        last3250.rayIndex3250 -
                                                prev3250.rayIndex3250
                                        ).toDouble()

                            val dxPerRay3250 =
                                (
                                        last3250.xPx3250 -
                                                prev3250.xPx3250
                                        ) /
                                        prevGapRays3250

                            val dyPerRay3250 =
                                (
                                        last3250.yPx3250 -
                                                prev3250.yPx3250
                                        ) /
                                        prevGapRays3250

                            val predictedX3250 =
                                last3250.xPx3250 +
                                        dxPerRay3250 *
                                        rayGap3250.toDouble()

                            val predictedY3250 =
                                last3250.yPx3250 +
                                        dyPerRay3250 *
                                        rayGap3250.toDouble()

                            val dx3250 =
                                hit3250.xPx3250 -
                                        predictedX3250

                            val dy3250 =
                                hit3250.yPx3250 -
                                        predictedY3250

                            sqrt(
                                dx3250 * dx3250 +
                                        dy3250 * dy3250
                            )
                        } else {
                            0.0
                        }

                    val xyGatePx3250 =
                        params3250.trackXyTolerancePx3250 *
                                sqrt(rayGap3250.toDouble())

                    if (
                        prev3250 != null &&
                        xyResidualPx3250 > xyGatePx3250
                    ) {
                        continue
                    }

                    val cost3250 =
                        radialResidualPx3250 +
                                params3250.trackSlopeWeight3250 *
                                slopeDelta3250 +
                                params3250.trackXyWeight3250 *
                                xyResidualPx3250 +
                                params3250.trackRankWeight3250 *
                                rankDelta3250.toDouble()

                    candidates3250 +=
                        TrackLinkCandidate3250(
                            trackIndex3250 = trackIndex3250,
                            hitIndex3250 = hitIndex3250,
                            cost3250 = cost3250
                        )
                }
            }

            // Asociación 1:1 por costo mínimo.
            // Un hit no puede alimentar dos tracks y un track no puede
            // tomar dos hits del mismo rayo.
            candidates3250.sortBy { it.cost3250 }

            val usedTracks3250 =
                BooleanArray(mutableTracks3250.size)

            val usedHits3250 =
                BooleanArray(hitPoints3250.size)

            for (candidate3250 in candidates3250) {

                if (
                    usedTracks3250[candidate3250.trackIndex3250] ||
                    usedHits3250[candidate3250.hitIndex3250]
                ) {
                    continue
                }

                mutableTracks3250[candidate3250.trackIndex3250]
                    .points3250 +=
                    hitPoints3250[candidate3250.hitIndex3250]

                usedTracks3250[candidate3250.trackIndex3250] = true
                usedHits3250[candidate3250.hitIndex3250] = true
            }

            // Toda evidencia no enlazada conserva autoridad observacional:
            // comienza un track nuevo. No se descarta nada.
            for (hitIndex3250 in hitPoints3250.indices) {

                if (usedHits3250[hitIndex3250]) {
                    continue
                }

                mutableTracks3250 +=
                    MutableRadialTrack3250(
                        id3250 = nextTrackId3250++,
                        points3250 =
                            mutableListOf(
                                hitPoints3250[hitIndex3250]
                            )
                    )
            }
        }

        return mutableTracks3250.map { mutable3250 ->

            val points3250 =
                mutable3250.points3250.toList()

            val meanRadiusPx3250 =
                if (points3250.isNotEmpty()) {
                    points3250
                        .sumOf { it.radiusPx3250 } /
                            points3250.size.toDouble()
                } else {
                    Double.NaN
                }

            val radiusStdPx3250 =
                if (points3250.size >= 2) {
                    val variance3250 =
                        points3250.sumOf { point3250 ->
                            val d3250 =
                                point3250.radiusPx3250 -
                                        meanRadiusPx3250
                            d3250 * d3250
                        } /
                                points3250.size.toDouble()

                    sqrt(variance3250)
                } else {
                    0.0
                }

            var maxInternalGapRays3250 = 0

            for (i3250 in 1 until points3250.size) {
                val missingRays3250 =
                    (
                            points3250[i3250].rayIndex3250 -
                                    points3250[i3250 - 1].rayIndex3250 -
                                    1
                            ).coerceAtLeast(0)

                if (missingRays3250 > maxInternalGapRays3250) {
                    maxInternalGapRays3250 = missingRays3250
                }
            }

            RadialEdgeTrack3250(
                id3250 = mutable3250.id3250,
                points3250 = points3250,
                angularCoverageFrac3250 =
                    points3250.size.toDouble() /
                            rayCount3250.toDouble(),
                meanRadiusPx3250 = meanRadiusPx3250,
                radiusStdPx3250 = radiusStdPx3250,
                maxInternalGapRays3250 = maxInternalGapRays3250
            )
        }
    }


    /**
     * Segunda etapa de TRACKS:
     *
     * cose fragmentos YA construidos cuando el final de uno y el comienzo
     * de otro son geométricamente compatibles.
     *
     * NO elige aro.
     * NO elimina tracks.
     * NO usa HBOX/VBOX/OMA.
     *
     * Sólo intenta reparar fragmentación local del mismo borde.
     */
    private fun mergeRadialEdgeTracks3250(
        rawTracks3250: List<RadialEdgeTrack3250>,
        rayCount3250: Int,
        params3250: RadialParams3250
    ): List<RadialEdgeTrack3250> {

        if (rawTracks3250.size <= 1) {
            return rawTracks3250
        }

        require(rayCount3250 > 0) {
            "invalid_merge_ray_count"
        }

        require(params3250.mergeMaxGapRays3250 >= 0) {
            "invalid_merge_gap"
        }

        require(
            params3250.mergeRadiusTolerancePx3250.isFinite() &&
                    params3250.mergeRadiusTolerancePx3250 > 0.0 &&
                    params3250.mergeXyTolerancePx3250.isFinite() &&
                    params3250.mergeXyTolerancePx3250 > 0.0 &&
                    params3250.mergeSlopeTolerancePxPerRay3250.isFinite() &&
                    params3250.mergeSlopeTolerancePxPerRay3250 >= 0.0 &&
                    params3250.mergeMaxRankJump3250 >= 0
        ) {
            "invalid_merge_params"
        }

        var working3250 =
            rawTracks3250
                .filter { it.points3250.isNotEmpty() }
                .sortedBy {
                    it.points3250.first().rayIndex3250
                }

        /*
         * Varias pasadas greedy.
         *
         * Cada pasada une solamente A -> B cuando B empieza después
         * de que A termina y el hueco es corto. No se unen tracks
         * solapados angularmente.
         */
        while (true) {

            if (working3250.size <= 1) {
                break
            }

            val consumed3250 =
                BooleanArray(working3250.size)

            val output3250 =
                ArrayList<RadialEdgeTrack3250>()

            var anyMerge3250 = false

            for (fromIndex3250 in working3250.indices) {

                if (consumed3250[fromIndex3250]) {
                    continue
                }

                var current3250 =
                    working3250[fromIndex3250]

                consumed3250[fromIndex3250] = true

                while (true) {

                    var best3250: TrackMergeCandidate3250? = null

                    val currentLast3250 =
                        current3250.points3250.lastOrNull()
                            ?: break

                    for (toIndex3250 in working3250.indices) {

                        if (consumed3250[toIndex3250]) {
                            continue
                        }

                        val candidateTrack3250 =
                            working3250[toIndex3250]

                        val candidateFirst3250 =
                            candidateTrack3250.points3250.firstOrNull()
                                ?: continue

                        val rayGap3250 =
                            candidateFirst3250.rayIndex3250 -
                                    currentLast3250.rayIndex3250

                        if (rayGap3250 <= 0) {
                            continue
                        }

                        val missingRays3250 =
                            rayGap3250 - 1

                        if (missingRays3250 > params3250.mergeMaxGapRays3250) {
                            continue
                        }

                        val mergeCost3250 =
                            trackMergeCost3250(
                                from3250 = current3250,
                                to3250 = candidateTrack3250,
                                rayGap3250 = rayGap3250,
                                params3250 = params3250
                            )
                                ?: continue

                        if (
                            best3250 == null ||
                            mergeCost3250 < best3250.cost3250
                        ) {
                            best3250 =
                                TrackMergeCandidate3250(
                                    fromIndex3250 = fromIndex3250,
                                    toIndex3250 = toIndex3250,
                                    cost3250 = mergeCost3250
                                )
                        }
                    }

                    val chosen3250 =
                        best3250 ?: break

                    val next3250 =
                        working3250[chosen3250.toIndex3250]

                    consumed3250[chosen3250.toIndex3250] =
                        true

                    current3250 =
                        buildTrackFromPoints3250(
                            id3250 =
                                minOf(
                                    current3250.id3250,
                                    next3250.id3250
                                ),
                            points3250 =
                                (
                                        current3250.points3250 +
                                                next3250.points3250
                                        )
                                    .sortedBy {
                                        it.rayIndex3250
                                    },
                            rayCount3250 = rayCount3250
                        )

                    anyMerge3250 = true
                }

                output3250 += current3250
            }

            working3250 =
                output3250
                    .sortedBy {
                        it.points3250.firstOrNull()
                            ?.rayIndex3250
                            ?: Int.MAX_VALUE
                    }

            if (!anyMerge3250) {
                break
            }
        }

        return working3250
    }

    /**
     * Devuelve costo si A -> B puede coserse.
     * null significa "no compatibles".
     */
    private fun trackMergeCost3250(
        from3250: RadialEdgeTrack3250,
        to3250: RadialEdgeTrack3250,
        rayGap3250: Int,
        params3250: RadialParams3250
    ): Double? {

        val aLast3250 =
            from3250.points3250.lastOrNull()
                ?: return null

        val bFirst3250 =
            to3250.points3250.firstOrNull()
                ?: return null

        val rankDelta3250 =
            abs(
                aLast3250.rankInRay3250 -
                        bFirst3250.rankInRay3250
            )

        if (rankDelta3250 > params3250.mergeMaxRankJump3250) {
            return null
        }

        val aPrev3250 =
            from3250.points3250
                .getOrNull(from3250.points3250.size - 2)

        val bNext3250 =
            to3250.points3250
                .getOrNull(1)

        val slopeA3250 =
            radialSlopePxPerRay3250(
                a3250 = aPrev3250,
                b3250 = aLast3250
            )

        val slopeB3250 =
            radialSlopePxPerRay3250(
                a3250 = bFirst3250,
                b3250 = bNext3250
            )

        val predictedRadius3250 =
            aLast3250.radiusPx3250 +
                    (slopeA3250 ?: 0.0) *
                    rayGap3250.toDouble()

        val radialResidualPx3250 =
            abs(
                bFirst3250.radiusPx3250 -
                        predictedRadius3250
            )

        val radialGatePx3250 =
            params3250.mergeRadiusTolerancePx3250 *
                    sqrt(rayGap3250.toDouble())

        if (radialResidualPx3250 > radialGatePx3250) {
            return null
        }

        val slopeDelta3250 =
            if (
                slopeA3250 != null &&
                slopeB3250 != null
            ) {
                abs(
                    slopeA3250 -
                            slopeB3250
                )
            } else {
                0.0
            }

        if (
            slopeA3250 != null &&
            slopeB3250 != null &&
            slopeDelta3250 >
            params3250.mergeSlopeTolerancePxPerRay3250
        ) {
            return null
        }

        val xyResidualPx3250 =
            if (
                aPrev3250 != null &&
                aLast3250.rayIndex3250 >
                aPrev3250.rayIndex3250
            ) {
                val prevGap3250 =
                    (
                            aLast3250.rayIndex3250 -
                                    aPrev3250.rayIndex3250
                            ).toDouble()

                val dxPerRay3250 =
                    (
                            aLast3250.xPx3250 -
                                    aPrev3250.xPx3250
                            ) /
                            prevGap3250

                val dyPerRay3250 =
                    (
                            aLast3250.yPx3250 -
                                    aPrev3250.yPx3250
                            ) /
                            prevGap3250

                val predictedX3250 =
                    aLast3250.xPx3250 +
                            dxPerRay3250 *
                            rayGap3250.toDouble()

                val predictedY3250 =
                    aLast3250.yPx3250 +
                            dyPerRay3250 *
                            rayGap3250.toDouble()

                val dx3250 =
                    bFirst3250.xPx3250 -
                            predictedX3250

                val dy3250 =
                    bFirst3250.yPx3250 -
                            predictedY3250

                sqrt(
                    dx3250 * dx3250 +
                            dy3250 * dy3250
                )
            } else {
                0.0
            }

        val xyGatePx3250 =
            params3250.mergeXyTolerancePx3250 *
                    sqrt(rayGap3250.toDouble())

        if (
            aPrev3250 != null &&
            xyResidualPx3250 > xyGatePx3250
        ) {
            return null
        }

        return radialResidualPx3250 +
                params3250.trackSlopeWeight3250 *
                slopeDelta3250 +
                params3250.trackXyWeight3250 *
                xyResidualPx3250 +
                params3250.trackRankWeight3250 *
                rankDelta3250.toDouble()
    }

    private fun radialSlopePxPerRay3250(
        a3250: RadialTrackPoint3250?,
        b3250: RadialTrackPoint3250?
    ): Double? {

        if (
            a3250 == null ||
            b3250 == null
        ) {
            return null
        }

        val rayDelta3250 =
            b3250.rayIndex3250 -
                    a3250.rayIndex3250

        if (rayDelta3250 <= 0) {
            return null
        }

        return (
                b3250.radiusPx3250 -
                        a3250.radiusPx3250
                ) /
                rayDelta3250.toDouble()
    }

    private fun buildTrackFromPoints3250(
        id3250: Int,
        points3250: List<RadialTrackPoint3250>,
        rayCount3250: Int
    ): RadialEdgeTrack3250 {

        val ordered3250 =
            points3250
                .sortedBy { it.rayIndex3250 }

        val meanRadiusPx3250 =
            if (ordered3250.isNotEmpty()) {
                ordered3250.sumOf {
                    it.radiusPx3250
                } /
                        ordered3250.size.toDouble()
            } else {
                Double.NaN
            }

        val radiusStdPx3250 =
            if (ordered3250.size >= 2) {

                val variance3250 =
                    ordered3250.sumOf { point3250 ->

                        val d3250 =
                            point3250.radiusPx3250 -
                                    meanRadiusPx3250

                        d3250 * d3250

                    } /
                            ordered3250.size.toDouble()

                sqrt(variance3250)

            } else {
                0.0
            }

        var maxInternalGapRays3250 = 0

        for (i3250 in 1 until ordered3250.size) {

            val missingRays3250 =
                (
                        ordered3250[i3250].rayIndex3250 -
                                ordered3250[i3250 - 1].rayIndex3250 -
                                1
                        )
                    .coerceAtLeast(0)

            if (missingRays3250 > maxInternalGapRays3250) {
                maxInternalGapRays3250 =
                    missingRays3250
            }
        }

        return RadialEdgeTrack3250(
            id3250 = id3250,
            points3250 = ordered3250,
            angularCoverageFrac3250 =
                ordered3250.size.toDouble() /
                        rayCount3250.toDouble()
                            .coerceAtLeast(1.0),
            meanRadiusPx3250 = meanRadiusPx3250,
            radiusStdPx3250 = radiusStdPx3250,
            maxInternalGapRays3250 = maxInternalGapRays3250
        )
    }

    /**
     * Dibuja TODOS los tracks encontrados.
     *
     * Cada track recibe un color determinista distinto.
     * No se resalta ni selecciona ninguno como aro.
     */
    private fun saveTrackOverlay3250(
        context3250: Context,
        sourceBitmap3250: Bitmap,
        tracks3250: List<RadialEdgeTrack3250>,
        params3250: RadialParams3250,
        displayName3250: String
    ): Uri? {

        val overlay3250 =
            sourceBitmap3250.copy(
                Bitmap.Config.ARGB_8888,
                true
            ) ?: return null

        try {

            val canvas3250 =
                Canvas(overlay3250)

            val searchPaint3250 =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.YELLOW
                    style = Paint.Style.STROKE
                    strokeWidth = 1.0f
                }

            val centerPaint3250 =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.CYAN
                    style = Paint.Style.FILL
                }

            canvas3250.drawCircle(
                params3250.centerX3250.toFloat(),
                params3250.centerY3250.toFloat(),
                params3250.searchRadiusPx3250.toFloat(),
                searchPaint3250
            )

            canvas3250.drawCircle(
                params3250.centerX3250.toFloat(),
                params3250.centerY3250.toFloat(),
                4.0f,
                centerPaint3250
            )

            val labelStrokePaint3250 =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.BLACK
                    style = Paint.Style.STROKE
                    textSize = 18.0f
                    strokeWidth = 3.0f
                }

            val labelPaint3250 =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    style = Paint.Style.FILL
                    textSize = 18.0f
                    strokeWidth = 1.0f
                }

            for (track3250 in tracks3250) {

                val hue3250 =
                    ((track3250.id3250 * 137.508) % 360.0)
                        .toFloat()

                val trackPaint3250 =
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color =
                            Color.HSVToColor(
                                floatArrayOf(
                                    hue3250,
                                    0.92f,
                                    1.0f
                                )
                            )
                        style = Paint.Style.STROKE
                        strokeWidth = 2.0f
                    }

                val pointPaint3250 =
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = trackPaint3250.color
                        style = Paint.Style.FILL
                    }

                val points3250 =
                    track3250.points3250

                if (points3250.size == 1) {
                    val p3250 = points3250[0]

                    canvas3250.drawCircle(
                        p3250.xPx3250.toFloat(),
                        p3250.yPx3250.toFloat(),
                        1.8f,
                        pointPaint3250
                    )

                    continue
                }

                for (i3250 in 1 until points3250.size) {

                    val a3250 = points3250[i3250 - 1]
                    val b3250 = points3250[i3250]

                    canvas3250.drawLine(
                        a3250.xPx3250.toFloat(),
                        a3250.yPx3250.toFloat(),
                        b3250.xPx3250.toFloat(),
                        b3250.yPx3250.toFloat(),
                        trackPaint3250
                    )
                }

                for (point3250 in points3250) {
                    canvas3250.drawCircle(
                        point3250.xPx3250.toFloat(),
                        point3250.yPx3250.toFloat(),
                        1.4f,
                        pointPaint3250
                    )
                }

                /*
                 * Para no convertir la imagen en una nube de texto,
                 * etiquetamos los tracks que ya tienen continuidad visible.
                 * Los tracks cortos siguen dibujados y siguen existiendo.
                 */
                if (points3250.size >= 12) {

                    val labelPoint3250 =
                        points3250[
                            points3250.size / 2
                        ]

                    labelPaint3250.color =
                        trackPaint3250.color

                    val label3250 =
                        "T${track3250.id3250}"

                    val labelX3250 =
                        labelPoint3250.xPx3250.toFloat() + 4.0f

                    val labelY3250 =
                        labelPoint3250.yPx3250.toFloat() - 4.0f

                    canvas3250.drawText(
                        label3250,
                        labelX3250,
                        labelY3250,
                        labelStrokePaint3250
                    )

                    canvas3250.drawText(
                        label3250,
                        labelX3250,
                        labelY3250,
                        labelPaint3250
                    )
                }
            }

            return saveBitmapPng3250(
                context3250 = context3250,
                bitmap3250 = overlay3250,
                displayName3250 = displayName3250
            )

        } finally {
            try {
                overlay3250.recycle()
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * Dibuja TODOS los matches.
     *
     * Este dump NO marca cuál es el aro.
     * Sólo permite ver las trayectorias que emergen de la evidencia.
     */
    private fun saveMatchedOverlay3250(
        context3250: Context,
        sourceBitmap3250: Bitmap,
        evidence3250: RadialEdgeEvidence3250,
        params3250: RadialParams3250,
        displayName3250: String
    ): Uri? {

        val overlay3250 =
            sourceBitmap3250.copy(
                Bitmap.Config.ARGB_8888,
                true
            ) ?: return null

        try {

            val canvas3250 =
                Canvas(overlay3250)

            val matchedPaint3250 =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.MAGENTA
                    style = Paint.Style.FILL
                    strokeWidth = 1.0f
                }

            val searchPaint3250 =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.YELLOW
                    style = Paint.Style.STROKE
                    strokeWidth = 1.0f
                }

            val centerPaint3250 =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.CYAN
                    style = Paint.Style.FILL
                }

            canvas3250.drawCircle(
                params3250.centerX3250.toFloat(),
                params3250.centerY3250.toFloat(),
                params3250.searchRadiusPx3250.toFloat(),
                searchPaint3250
            )

            canvas3250.drawCircle(
                params3250.centerX3250.toFloat(),
                params3250.centerY3250.toFloat(),
                4.0f,
                centerPaint3250
            )

            for (rayIndex3250 in evidence3250.rays3250.indices) {

                val angleRad3250 =
                    evidence3250.rays3250[rayIndex3250]
                        .angleRad3250

                val ux3250 =
                    cos(angleRad3250)

                val uy3250 =
                    sin(angleRad3250)

                val matches3250 =
                    evidence3250.matchedRuns3250
                        .getOrNull(rayIndex3250)
                        .orEmpty()

                for (match3250 in matches3250) {

                    val xPx3250 =
                        params3250.centerX3250 +
                                ux3250 *
                                match3250.radiusPx3250

                    val yPx3250 =
                        params3250.centerY3250 +
                                uy3250 *
                                match3250.radiusPx3250

                    canvas3250.drawCircle(
                        xPx3250.toFloat(),
                        yPx3250.toFloat(),
                        1.8f,
                        matchedPaint3250
                    )
                }
            }

            return saveBitmapPng3250(
                context3250 = context3250,
                bitmap3250 = overlay3250,
                displayName3250 = displayName3250
            )

        } finally {
            try {
                overlay3250.recycle()
            } catch (_: Throwable) {
            }
        }
    }

    private fun saveBitmapPng3250(
        context3250: Context,
        bitmap3250: Bitmap,
        displayName3250: String
    ): Uri? {

        if (!SAVE_DEBUG_IMAGES_3250) {
            return null
        }

        val resolver3250 =
            context3250.contentResolver

        val values3250 =
            ContentValues().apply {

                put(
                    MediaStore.Images.Media.DISPLAY_NAME,
                    displayName3250
                )

                put(
                    MediaStore.Images.Media.MIME_TYPE,
                    "image/png"
                )

                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "Pictures/DNPxIA/debug3250"
                )

                put(
                    MediaStore.Images.Media.IS_PENDING,
                    1
                )
            }

        val uri3250 =
            try {
                resolver3250.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    values3250
                )
            } catch (t3250: Throwable) {
                Log.e(
                    TAG,
                    "PRECAL_EDGE_TEST3250 MediaStore insert failed " +
                            "name=$displayName3250",
                    t3250
                )
                null
            }

        if (uri3250 == null) {
            return null
        }

        var output3250: OutputStream? = null

        return try {

            output3250 =
                resolver3250.openOutputStream(
                    uri3250
                )

            if (output3250 == null) {
                throw IllegalStateException(
                    "openOutputStream returned null"
                )
            }

            val compressed3250 =
                bitmap3250.compress(
                    Bitmap.CompressFormat.PNG,
                    100,
                    output3250
                )

            if (!compressed3250) {
                throw IllegalStateException(
                    "PNG compress failed"
                )
            }

            val finish3250 =
                ContentValues().apply {
                    put(
                        MediaStore.Images.Media.IS_PENDING,
                        0
                    )
                }

            resolver3250.update(
                uri3250,
                finish3250,
                null,
                null
            )

            uri3250

        } catch (t3250: Throwable) {

            Log.e(
                TAG,
                "PRECAL_EDGE_TEST3250 save failed " +
                        "name=$displayName3250",
                t3250
            )

            try {
                resolver3250.delete(
                    uri3250,
                    null,
                    null
                )
            } catch (_: Throwable) {
            }

            null

        } finally {

            try {
                output3250?.close()
            } catch (_: Throwable) {
            }
        }
    }


    /**
     * Bitmap -> gray CV_8UC1 -> ByteArray U8.
     *
     * Utils.bitmapToMat normalmente entrega RGBA.
     */
    private fun bitmapToGrayU83250(
        bitmap3250: Bitmap
    ): ByteArray {

        val rgba3250 = Mat()
        val gray3250 = Mat()

        try {
            Utils.bitmapToMat(
                bitmap3250,
                rgba3250
            )

            when (rgba3250.channels()) {
                4 -> {
                    Imgproc.cvtColor(
                        rgba3250,
                        gray3250,
                        Imgproc.COLOR_RGBA2GRAY
                    )
                }

                3 -> {
                    Imgproc.cvtColor(
                        rgba3250,
                        gray3250,
                        Imgproc.COLOR_RGB2GRAY
                    )
                }

                1 -> {
                    rgba3250.copyTo(gray3250)
                }

                else -> {
                    error(
                        "Unsupported bitmap Mat channels=${rgba3250.channels()}"
                    )
                }
            }

            val out3250 =
                ByteArray(
                    gray3250.cols() *
                            gray3250.rows()
                )

            gray3250.get(
                0,
                0,
                out3250
            )

            return out3250

        } finally {
            rgba3250.release()
            gray3250.release()
        }
    }

    /**
     * Guarda U8 como PNG visible en Galería.
     *
     * Gray:
     *   0   = negro
     *   255 = blanco
     *
     * EdgeMap:
     *   negro = sin borde
     *   blanco = borde detectado
     */
    fun saveU8Png3250(
        context3250: Context,
        dataU83250: ByteArray,
        width3250: Int,
        height3250: Int,
        displayName3250: String
    ): Uri? {

        if (!SAVE_DEBUG_IMAGES_3250) {
            return null
        }

        if (
            width3250 <= 0 ||
            height3250 <= 0 ||
            dataU83250.size != width3250 * height3250
        ) {
            return null
        }

        val bitmap3250 =
            createBitmap(width3250, height3250)

        val pixels3250 =
            IntArray(
                width3250 * height3250
            )

        for (i3250 in dataU83250.indices) {
            val v3250 =
                dataU83250[i3250]
                    .toInt() and 0xFF

            pixels3250[i3250] =
                (0xFF shl 24) or
                        (v3250 shl 16) or
                        (v3250 shl 8) or
                        v3250
        }

        bitmap3250.setPixels(
            pixels3250,
            0,
            width3250,
            0,
            0,
            width3250,
            height3250
        )

        val resolver3250 =
            context3250.contentResolver

        val values3250 =
            ContentValues().apply {

                put(
                    MediaStore.Images.Media.DISPLAY_NAME,
                    displayName3250
                )

                put(
                    MediaStore.Images.Media.MIME_TYPE,
                    "image/png"
                )

                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "Pictures/DNPxIA/debug3250"
                )

                put(
                    MediaStore.Images.Media.IS_PENDING,
                    1
                )
            }

        val uri3250 =
            try {
                resolver3250.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    values3250
                )
            } catch (t3250: Throwable) {
                Log.e(
                    TAG,
                    "PRECAL_EDGE_TEST3250 MediaStore insert failed " +
                            "name=$displayName3250",
                    t3250
                )
                null
            }

        if (uri3250 == null) {
            try {
                bitmap3250.recycle()
            } catch (_: Throwable) {
            }

            return null
        }

        var output3250: OutputStream? = null

        return try {

            output3250 =
                resolver3250.openOutputStream(
                    uri3250
                )

            if (output3250 == null) {
                throw IllegalStateException(
                    "openOutputStream returned null"
                )
            }

            val compressed3250 =
                bitmap3250.compress(
                    Bitmap.CompressFormat.PNG,
                    100,
                    output3250
                )

            if (!compressed3250) {
                throw IllegalStateException(
                    "PNG compress failed"
                )
            }

            val finish3250 =
                ContentValues().apply {
                    put(
                        MediaStore.Images.Media.IS_PENDING,
                        0
                    )
                }

            resolver3250.update(
                uri3250,
                finish3250,
                null,
                null
            )

            uri3250

        } catch (t3250: Throwable) {

            Log.e(
                TAG,
                "PRECAL_EDGE_TEST3250 save failed " +
                        "name=$displayName3250",
                t3250
            )

            try {
                resolver3250.delete(
                    uri3250,
                    null,
                    null
                )
            } catch (_: Throwable) {
            }

            null

        } finally {

            try {
                output3250?.close()
            } catch (_: Throwable) {
            }

            try {
                bitmap3250.recycle()
            } catch (_: Throwable) {
            }
        }
    }

    private fun failure3250(
        reason3250: String
    ): Result3250 {

        Log.w(
            TAG,
            "PRECAL_EDGE_TEST3250 ok=0 reason=$reason3250"
        )

        return Result3250(
            ok3250 = false,
            reason3250 = reason3250,
            grayUri3250 = null,
            edgeUri3250 = null,
            matchedOverlayUri3250 = null,
            trackOverlayUri3250 = null,
            tracks3250 = emptyList(),
            width3250 = 0,
            height3250 = 0,
            edgeNnz3250 = 0,
            edgeDensity3250 = 0f,
            edgeThreshold3250 = 0f,
            radialEvidence3250 = null,
            outsideRunCount3250 = 0,
            insideRunCount3250 = 0,
            matchedRunCount3250 = 0,
            congruentFirstRadiiPx3250 = DoubleArray(0)
        )
    }
}
