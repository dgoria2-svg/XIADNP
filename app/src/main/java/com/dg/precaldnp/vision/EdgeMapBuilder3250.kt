@file:Suppress("SameParameterValue", "MemberVisibilityCanBePrivate")

package com.dg.precaldnp.vision

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.provider.MediaStore
import android.util.Log
import androidx.core.graphics.createBitmap
import org.opencv.android.Utils
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

object EdgeMapBuilder3250 {

    private const val TAG = "EdgeMapBuilder3250"
    private const val DEBUG_EDGE_SOURCE_AUDIT_3250 = false

    // Rama test-legacy-rim-repro-20260925:
    // apagar todos los dumps del EdgeMap actual y dejar sólo el repro histórico.
    private const val DEBUG_SAVE_EDGE_PNG_3250 = false
    private const val DEBUG_SAVE_LEGACY_RIM_REPRO_3250 = true

    // ============================================================
    // EDGEMAP MAGNITUD + RECONSTRUCCIÓN ORIENTADA
    //
    // - fuente: Y / gray
    // - Sobel 3x3
    // - magnitud sqrt(gx² + gy²)
    // - normalización P99.8 -> 0..255
    // - STRONG = 88
    // - WEAK/FLOOR = 45
    // - SOFT VETO solamente sobre [45, 88)
    // - STRONG >= 88 NO es eliminado por soft veto
    // - coherencia local 5x5
    // - mínimo 2 vecinos coherentes
    // - tolerancia angular 35°
    // - propagación orientada desde STRONG
    // - SIN NMS
    // - SIN puente morfológico
    // - SIN dilatación
    // - SIN Canny
    // - SIN connected-components previo al veto
    //
    // HARD veto anatómico:
    // se aplica al final y elimina incluso STRONG.
    // ============================================================

    private const val EDGEMAP_MAG_CAP_PCTL_3250 = 0.998f
    private const val EDGEMAP_STRONG_3250 = 85
    private const val EDGEMAP_WEAK_FLOOR_3250 = 45
    private const val USE_CLAHE_PRECONTRAST_3250 = false
    private const val CLAHE_CLIP_LIMIT_3250 = 1.5
    private const val CLAHE_TILE_SIZE_3250 = 8.0
    private const val EDGEMAP_COHERENCE_RADIUS_3250 = 2 // 5x5
    private const val EDGEMAP_COHERENCE_MIN_NEIGHBORS_3250 = 2

    // cos(35°)
    private const val EDGEMAP_ORIENTATION_COS_35_3250 = 0.8191520f

    // Durante la propagación 8-neighbor:
    // el desplazamiento debe ser preferentemente tangencial al borde.
    private const val EDGEMAP_TANGENT_TO_NORMAL_MIN_RATIO_3250 = 0.55f

    // Para mantener compatibilidad con edgeDirU83250.
    private const val EDGEMAP_TAN22_NUM_3250 = 41
    private const val EDGEMAP_TAN22_DEN_3250 = 100
    private const val EDGEMAP_TAN67_NUM_3250 = 241
    private const val EDGEMAP_TAN67_DEN_3250 = 100

    class RoiEdgePack3250(
        val roiRectGlobal3250: Rect,
        val w3250: Int,
        val h3250: Int,

        val grayU83250: ByteArray,

        val edgeRawU83250: ByteArray,
        val edgePostU83250: ByteArray,
        val detectorInputU83250: ByteArray,
        val edgeDirU83250: ByteArray,
        val thrScore3250: Int,
        val pctlScore3250: Double,
        val nonZeroRaw3250: Int,
        val nonZeroPost3250: Int,
        val cannyAddedNz3250: Int
    )

    private class OfficialEdgeResult3250(
        val edgePreMaskU83250: ByteArray,
        val edgeFinalU83250: ByteArray,
        val edgeDirU83250: ByteArray,
        val magNormalizedU83250: ByteArray,
        val thrHigh3250: Int,
        val pctlRawMagnitude3250: Int,
        val preMaskNz3250: Int,
        val finalNz3250: Int,
        val cannyAddedNz3250: Int
    )

    private fun buildOfficialEdgeMapFromGrayU83250(
        grayU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        hardVetoMaskU83250: ByteArray?,
        softVetoMaskU83250: ByteArray?,
        debugTag3250: String
    ): OfficialEdgeResult3250 {

        val n3250 = w3250 * h3250

        require(grayU83250.size == n3250) {
            "OFFICIAL_EDGEMAP3250 gray size mismatch expected=$n3250 actual=${grayU83250.size}"
        }

        validateMaskSize3250(
            hardVetoMaskU83250,
            n3250,
            "hardVetoMaskU83250"
        )

        validateMaskSize3250(
            softVetoMaskU83250,
            n3250,
            "softVetoMaskU83250"
        )

        // ------------------------------------------------------------
        // 1) SOBEL 3x3 DIRECTO SOBRE Y/GRAY.
        // ------------------------------------------------------------

        val gxMap3250 = FloatArray(n3250)
        val gyMap3250 = FloatArray(n3250)
        val magMap3250 = FloatArray(n3250)

        val nxMap3250 = FloatArray(n3250)
        val nyMap3250 = FloatArray(n3250)

        val dir3250 = ByteArray(n3250) { 255.toByte() }

        var positiveCount3250 = 0
        var maxMagnitude3250 = 0f

        fun grayAt3250(i3250: Int): Float =
            (grayU83250[i3250].toInt() and 0xFF).toFloat()

        for (y3250 in 1 until h3250 - 1) {

            val off3250 = y3250 * w3250
            val offUp3250 = (y3250 - 1) * w3250
            val offDn3250 = (y3250 + 1) * w3250

            for (x3250 in 1 until w3250 - 1) {

                val i3250 = off3250 + x3250

                val p00 = grayAt3250(offUp3250 + x3250 - 1)
                val p01 = grayAt3250(offUp3250 + x3250)
                val p02 = grayAt3250(offUp3250 + x3250 + 1)

                val p10 = grayAt3250(off3250 + x3250 - 1)
                val p12 = grayAt3250(off3250 + x3250 + 1)

                val p20 = grayAt3250(offDn3250 + x3250 - 1)
                val p21 = grayAt3250(offDn3250 + x3250)
                val p22 = grayAt3250(offDn3250 + x3250 + 1)

                val gx3250 =
                    (p02 - p00) +
                            2f * (p12 - p10) +
                            (p22 - p20)

                val gy3250 =
                    (p20 - p00) +
                            2f * (p21 - p01) +
                            (p22 - p02)

                gxMap3250[i3250] = gx3250
                gyMap3250[i3250] = gy3250

                val mag3250 =
                    sqrt(gx3250 * gx3250 + gy3250 * gy3250)

                magMap3250[i3250] = mag3250

                if (mag3250 > 1e-6f) {

                    positiveCount3250++

                    if (mag3250 > maxMagnitude3250) {
                        maxMagnitude3250 = mag3250
                    }

                    nxMap3250[i3250] = gx3250 / mag3250
                    nyMap3250[i3250] = gy3250 / mag3250

                    val gxI3250 = gx3250.roundToInt()
                    val gyI3250 = gy3250.roundToInt()

                    dir3250[i3250] =
                        edgeMapQuantizeDir3250(
                            gx3250 = gxI3250,
                            gy3250 = gyI3250,
                            ax3250 = abs(gxI3250),
                            ay3250 = abs(gyI3250)
                        ).toByte()
                }
            }
        }

        // ------------------------------------------------------------
        // 2) NORMALIZACIÓN ROBUSTA P99.8 -> 255.
        //
        // SOFT MASK:
        //
        // < 45      -> ya queda afuera
        // 45..87    -> soft mask puede eliminar
        // >= 88     -> STRONG, soft mask NO elimina
        // ------------------------------------------------------------

        val positives3250 = FloatArray(positiveCount3250)
        var positiveIndex3250 = 0

        for (mag3250 in magMap3250) {
            if (mag3250 > 0f) {
                positives3250[positiveIndex3250++] = mag3250
            }
        }

        positives3250.sort()

        val p998Magnitude3250 =
            percentileSorted3250(
                sorted3250 = positives3250,
                q3250 = EDGEMAP_MAG_CAP_PCTL_3250
            )

        val normalizationDen3250 =
            if (p998Magnitude3250 > 1e-6f) {
                p998Magnitude3250
            } else {
                1f
            }

        val magU83250 = ByteArray(n3250)

        var strongCount3250 = 0
        var weakCandidateCount3250 = 0
        var softBlockedCount3250 = 0

        val strongMask3250 = ByteArray(n3250)
        val candidateMask3250 = ByteArray(n3250)

        for (i3250 in 0 until n3250) {

            val magFrac3250 =
                (magMap3250[i3250] / normalizationDen3250)
                    .coerceIn(0f, 1f)

            val normalized3250 =
                (
                        Math.pow(
                            magFrac3250.toDouble(),
                            0.85
                        ) * 255.0
                        )
                    .roundToInt()
                    .coerceIn(0, 255)

            magU83250[i3250] =
                normalized3250.toByte()

            val hardMaskHit3250 =
                hardVetoMaskU83250 != null &&
                        (hardVetoMaskU83250[i3250].toInt() and 0xFF) != 0

            /*
             * HARD es absoluto desde el nacimiento de la evidencia.
             *
             * Un píxel dentro de HARD:
             * - no puede ser candidato;
             * - no puede ser STRONG;
             * - no puede sembrar reconstrucción;
             * - no puede propagar geometría hacia afuera.
             */
            if (hardMaskHit3250) {
                continue
            }

            val softMaskHit3250 =
                softVetoMaskU83250 != null &&
                        (softVetoMaskU83250[i3250].toInt() and 0xFF) != 0

            val blockedBySoft3250 =
                softMaskHit3250 &&
                        normalized3250 >= EDGEMAP_WEAK_FLOOR_3250 &&
                        normalized3250 < EDGEMAP_STRONG_3250

            if (blockedBySoft3250) {
                softBlockedCount3250++
            }

            if (
                normalized3250 >= EDGEMAP_WEAK_FLOOR_3250 &&
                !blockedBySoft3250
            ) {
                candidateMask3250[i3250] = 1
                weakCandidateCount3250++
            }

            /*
             * Por ahora STRONG sigue sobreviviendo al SOFT.
             *
             * Eso lo auditamos después.
             * HARD ya fue excluido arriba.
             */
            if (normalized3250 >= EDGEMAP_STRONG_3250) {
                strongMask3250[i3250] = 1
                strongCount3250++
            }
        }
        // ------------------------------------------------------------
        // 3) COHERENCIA LOCAL 5x5.
        //
        // Un candidato WEAK no vive por intensidad sola.
        // Debe encontrar al menos 2 vecinos:
        // - también candidatos;
        // - orientación compatible <= 35°;
        // - preferentemente sobre tangente.
        // ------------------------------------------------------------

        val coherentMask3250 = ByteArray(n3250)

        val r3250 = EDGEMAP_COHERENCE_RADIUS_3250

        for (y3250 in r3250 until h3250 - r3250) {

            for (x3250 in r3250 until w3250 - r3250) {

                val i3250 = y3250 * w3250 + x3250

                if (candidateMask3250[i3250].toInt() == 0) {
                    continue
                }

                val nx3250 = nxMap3250[i3250]
                val ny3250 = nyMap3250[i3250]

                if (nx3250 == 0f && ny3250 == 0f) {
                    continue
                }

                val tx3250 = -ny3250
                val ty3250 = nx3250

                var goodNeighbors3250 = 0

                loopNeighbors@ for (dy3250 in -r3250..r3250) {

                    for (dx3250 in -r3250..r3250) {

                        if (dx3250 == 0 && dy3250 == 0) {
                            continue
                        }

                        val xx3250 = x3250 + dx3250
                        val yy3250 = y3250 + dy3250
                        val j3250 = yy3250 * w3250 + xx3250

                        if (candidateMask3250[j3250].toInt() == 0) {
                            continue
                        }

                        val nx23250 = nxMap3250[j3250]
                        val ny23250 = nyMap3250[j3250]

                        if (nx23250 == 0f && ny23250 == 0f) {
                            continue
                        }

                        val orientationDot3250 =
                            abs(
                                nx3250 * nx23250 +
                                        ny3250 * ny23250
                            )

                        if (
                            orientationDot3250 <
                            EDGEMAP_ORIENTATION_COS_35_3250
                        ) {
                            continue
                        }

                        val dxF3250 = dx3250.toFloat()
                        val dyF3250 = dy3250.toFloat()

                        val along3250 =
                            abs(
                                dxF3250 * tx3250 +
                                        dyF3250 * ty3250
                            )

                        val across3250 =
                            abs(
                                dxF3250 * nx3250 +
                                        dyF3250 * ny3250
                            )

                        if (along3250 >= across3250) {

                            goodNeighbors3250++

                            if (
                                goodNeighbors3250 >=
                                EDGEMAP_COHERENCE_MIN_NEIGHBORS_3250
                            ) {
                                coherentMask3250[i3250] = 1
                                break@loopNeighbors
                            }
                        }
                    }
                }
            }
        }

        // STRONG siempre puede actuar como semilla.
        // El soft veto NO elimina STRONG.
        for (i3250 in 0 until n3250) {
            if (strongMask3250[i3250].toInt() != 0) {
                coherentMask3250[i3250] = 1
            }
        }

        // ------------------------------------------------------------
        // 4) RECONSTRUCCIÓN ORIENTADA.
        // ------------------------------------------------------------

        val reconstructedU83250 = ByteArray(n3250)

        val queue3250 = IntArray(n3250)
        var qHead3250 = 0
        var qTail3250 = 0

        for (i3250 in 0 until n3250) {

            if (strongMask3250[i3250].toInt() != 0) {

                reconstructedU83250[i3250] = 0xFF.toByte()

                queue3250[qTail3250++] = i3250
            }
        }

        while (qHead3250 < qTail3250) {

            val i3250 = queue3250[qHead3250++]

            val x3250 = i3250 % w3250
            val y3250 = i3250 / w3250

            val nx3250 = nxMap3250[i3250]
            val ny3250 = nyMap3250[i3250]

            if (nx3250 == 0f && ny3250 == 0f) {
                continue
            }

            val tx3250 = -ny3250
            val ty3250 = nx3250

            for (dy3250 in -1..1) {

                for (dx3250 in -1..1) {

                    if (dx3250 == 0 && dy3250 == 0) {
                        continue
                    }

                    val xx3250 = x3250 + dx3250
                    val yy3250 = y3250 + dy3250

                    if (xx3250 <= 0 || xx3250 >= w3250 - 1) {
                        continue
                    }

                    if (yy3250 <= 0 || yy3250 >= h3250 - 1) {
                        continue
                    }

                    val j3250 = yy3250 * w3250 + xx3250
                    val hardMaskHit3250 =
                        hardVetoMaskU83250 != null &&
                                (hardVetoMaskU83250[j3250].toInt() and 0xFF) != 0

                    if (hardMaskHit3250) {
                        continue
                    }
                    if (
                        (reconstructedU83250[j3250].toInt() and 0xFF) != 0
                    ) {
                        continue
                    }

                    if (coherentMask3250[j3250].toInt() == 0) {
                        continue
                    }

                    val nx23250 = nxMap3250[j3250]
                    val ny23250 = nyMap3250[j3250]

                    if (nx23250 == 0f && ny23250 == 0f) {
                        continue
                    }

                    val orientationDot3250 =
                        abs(
                            nx3250 * nx23250 +
                                    ny3250 * ny23250
                        )

                    if (
                        orientationDot3250 <
                        EDGEMAP_ORIENTATION_COS_35_3250
                    ) {
                        continue
                    }

                    val dxF3250 = dx3250.toFloat()
                    val dyF3250 = dy3250.toFloat()

                    val along3250 =
                        abs(
                            dxF3250 * tx3250 +
                                    dyF3250 * ty3250
                        )

                    val across3250 =
                        abs(
                            dxF3250 * nx3250 +
                                    dyF3250 * ny3250
                        )

                    if (
                        along3250 + 1e-6f <
                        EDGEMAP_TANGENT_TO_NORMAL_MIN_RATIO_3250 *
                        across3250
                    ) {
                        continue
                    }

                    reconstructedU83250[j3250] = 0xFF.toByte()

                    queue3250[qTail3250++] = j3250
                }
            }
        }

        // ------------------------------------------------------------
        // 5) HARD VETO ANATÓMICO.
        //
        // A diferencia del soft:
        // HARD elimina cualquier borde, incluso STRONG.
        // ------------------------------------------------------------

        val finalU83250 =
            applyHardVetoToBinary3250(
                edgeU83250 = reconstructedU83250,
                hardVetoMaskU83250 = hardVetoMaskU83250
            )

        // ------------------------------------------------------------
        // 6) DIRECCIÓN FINAL.
        // ------------------------------------------------------------

        val dirFinalU83250 =
            ByteArray(n3250) { 255.toByte() }

        for (i3250 in 0 until n3250) {

            if (
                (finalU83250[i3250].toInt() and 0xFF) != 0
            ) {
                dirFinalU83250[i3250] = dir3250[i3250]
            }
        }

        val preMaskNz3250 =
            countNonZero3250(reconstructedU83250)

        val finalNz3250 =
            countNonZero3250(finalU83250)

        val coherentNz3250 =
            countNonZero3250(coherentMask3250)

        val hardMaskNz3250 =
            countNonZero3250(
                hardVetoMaskU83250 ?: ByteArray(0)
            )

        val softMaskNz3250 =
            countNonZero3250(
                softVetoMaskU83250 ?: ByteArray(0)
            )

        if (DEBUG_EDGE_SOURCE_AUDIT_3250) {

            Log.d(
                TAG,
                "OFFICIAL_EDGEMAP_RECON3250[$debugTag3250] " +
                        "source=SOBEL_MAGNITUDE " +
                        "pctl=${EDGEMAP_MAG_CAP_PCTL_3250} " +
                        "p998Raw=${String.format(Locale.US, "%.2f", p998Magnitude3250)} " +
                        "maxRaw=${String.format(Locale.US, "%.2f", maxMagnitude3250)} " +
                        "strongThr=$EDGEMAP_STRONG_3250 " +
                        "weakFloor=$EDGEMAP_WEAK_FLOOR_3250 " +
                        "strongNZ=$strongCount3250 " +
                        "weakCandidatesNZ=$weakCandidateCount3250 " +
                        "softMaskNZ=$softMaskNz3250 " +
                        "softBlockedWeakNZ=$softBlockedCount3250 " +
                        "coherentNZ=$coherentNz3250 " +
                        "reconstructedNZ=$preMaskNz3250 " +
                        "hardMaskNZ=$hardMaskNz3250 " +
                        "finalNZ=$finalNz3250 " +
                        "angle=35deg " +
                        "window=5x5 " +
                        "minNeighbors=$EDGEMAP_COHERENCE_MIN_NEIGHBORS_3250 " +
                        "bridge=false morphology=false nms=false canny=false"
            )
        }

        return OfficialEdgeResult3250(
            edgePreMaskU83250 = reconstructedU83250,
            edgeFinalU83250 = finalU83250,
            edgeDirU83250 = dirFinalU83250,
            magNormalizedU83250 = magU83250,
            thrHigh3250 = EDGEMAP_STRONG_3250,
            pctlRawMagnitude3250 = p998Magnitude3250.roundToInt(),
            preMaskNz3250 = preMaskNz3250,
            finalNz3250 = finalNz3250,
            cannyAddedNz3250 = 0
        )
    }

    fun buildRoiEdgePackFromBitmap3250(
        ctx3250: Context? = null,
        stillBmp: Bitmap,
        roiRectGlobal3250: Rect,
        debugTag3250: String = "ROI",

        // Hard veto ROI-local: absoluto.
        vetoMaskRoiU83250: ByteArray? = null,

        // Soft veto ROI-local:
        // solamente elimina magnitudes [WEAK_FLOOR, STRONG).
        softVetoMaskRoiU83250: ByteArray? = null
    ): RoiEdgePack3250 {

        val roi =
            clampRect3250(
                roiRectGlobal3250,
                stillBmp.width,
                stillBmp.height
            )

        require(
            roi.width() > 4 &&
                    roi.height() > 4
        ) {
            "EDGE3250: ROI invalido ${roi.width()}x${roi.height()}"
        }

        Log.d(
            TAG,
            "EDGE_MASKS[$debugTag3250] " +
                    "hard=${countNonZero3250(vetoMaskRoiU83250 ?: ByteArray(0))} " +
                    "soft=${countNonZero3250(softVetoMaskRoiU83250 ?: ByteArray(0))} " +
                    "roiLocalHard=${vetoMaskRoiU83250 != null} " +
                    "roiLocalSoft=${softVetoMaskRoiU83250 != null} " +
                    "softBand=${EDGEMAP_WEAK_FLOOR_3250}.." +
                    "${EDGEMAP_STRONG_3250 - 1}"
        )

        val roiBmp =
            Bitmap.createBitmap(
                stillBmp,
                roi.left,
                roi.top,
                roi.width(),
                roi.height()
            )

        val rgba = Mat()
        Utils.bitmapToMat(roiBmp, rgba)

        val bgr = Mat()

        when (rgba.channels()) {

            4 ->
                Imgproc.cvtColor(
                    rgba,
                    bgr,
                    Imgproc.COLOR_RGBA2BGR
                )

            3 ->
                rgba.copyTo(bgr)

            1 ->
                Imgproc.cvtColor(
                    rgba,
                    bgr,
                    Imgproc.COLOR_GRAY2BGR
                )

            else ->
                error(
                    "EDGE3250: channels inesperados=${rgba.channels()}"
                )
        }

        val gray = Mat()

        Imgproc.cvtColor(
            bgr,
            gray,
            Imgproc.COLOR_BGR2GRAY
        )

// ---------------------------------------------------------
// GRIS ORIGINAL
//
// Sigue siendo la referencia fotométrica:
// - highlight 245
// - grayU83250 del pack
// ---------------------------------------------------------
        val grayOriginalU83250 =
            matU8ToByteArray3250(gray)

// ---------------------------------------------------------
// CLAHE SUAVE
//
// Solamente para mejorar contraste local antes de Sobel.
// ---------------------------------------------------------
        val grayClahe3250 = Mat()

        if (USE_CLAHE_PRECONTRAST_3250) {

            val clahe3250 =
                Imgproc.createCLAHE(
                    CLAHE_CLIP_LIMIT_3250,
                    org.opencv.core.Size(
                        CLAHE_TILE_SIZE_3250,
                        CLAHE_TILE_SIZE_3250
                    )
                )

            clahe3250.apply(
                gray,
                grayClahe3250
            )

            clahe3250.collectGarbage()

        } else {

            gray.copyTo(
                grayClahe3250
            )
        }
// Este gris es EXCLUSIVAMENTE la fuente del EdgeMap.
        val grayEdgeU83250 =
            matU8ToByteArray3250(grayClahe3250)

// ---------------------------------------------------------
// HIGHLIGHT
//
// Se mantiene sobre el gris ORIGINAL.
// No dejamos que CLAHE altere el significado del 245.
// ---------------------------------------------------------
        val highlightMaskU83250 =
            buildHighlightMask3250(
                grayU83250 = grayOriginalU83250,
                w3250 = roi.width(),
                h3250 = roi.height(),
                threshold3250 = 245,
                radius3250 = 0
            )

        Log.d(
            TAG,
            "EDGE_CLAHE3250[$debugTag3250] " +
                    "enabled=true " +
                    "clip=1.5 " +
                    "grid=8x8 " +
                    "edgeSource=CLAHE " +
                    "highlightSource=ORIGINAL_GRAY"
        )


        val officialEdge3250 =
            buildOfficialEdgeMapFromGrayU83250(
                grayU83250 = grayEdgeU83250,
                w3250 = roi.width(),
                h3250 = roi.height(),
                hardVetoMaskU83250 = vetoMaskRoiU83250,
                softVetoMaskU83250 = softVetoMaskRoiU83250,
                debugTag3250 = debugTag3250
            )

        val edgeFinalNoHighlight3250 =
            officialEdge3250.edgeFinalU83250.copyOf()

        val edgeDirNoHighlight3250 =
            officialEdge3250.edgeDirU83250.copyOf()

        var highlightEdgeRemoved3250 = 0

        for (i3250 in edgeFinalNoHighlight3250.indices) {

            if (
                (highlightMaskU83250[i3250].toInt() and 0xFF) != 0 &&
                (edgeFinalNoHighlight3250[i3250].toInt() and 0xFF) != 0
            ) {
                edgeFinalNoHighlight3250[i3250] = 0
                edgeDirNoHighlight3250[i3250] = 255.toByte()
                highlightEdgeRemoved3250++
            }
        }

        Log.d(
            TAG,
            "EDGE_HIGHLIGHT_POST3250[$debugTag3250] " +
                    "threshold=245 " +
                    "highlightNZ=${countNonZero3250(highlightMaskU83250)} " +
                    "edgeRemoved=$highlightEdgeRemoved3250"
        )

        // ---------------------------------------------------------
        // LEGACY RIM REPRO - AUDITORÍA VISUAL AISLADA
        //
        // No alimenta detectorInput ni cambia ninguna autoridad.
        // Usa el gray ORIGINAL del ROI y guarda solamente:
        // - Hscore
        // - Vscore
        // - edges
        // ---------------------------------------------------------
        if (DEBUG_SAVE_LEGACY_RIM_REPRO_3250 && ctx3250 != null) {

            val legacy3250 =
                LegacyRimRepro3250.build3250(
                    grayU83250 = grayOriginalU83250,
                    w3250 = roi.width(),
                    h3250 = roi.height(),
                    hardVetoMaskU83250 = vetoMaskRoiU83250,
                    softVetoMaskU83250 = softVetoMaskRoiU83250
                )

            saveDebugU8ToPictures3250(
                ctx3250 = ctx3250,
                dataU83250 = legacy3250.hScoreU83250,
                w3250 = roi.width(),
                h3250 = roi.height(),
                fileName3250 =
                    "LEGACY_REPRO_${debugTag3250}_HSCORE.png"
            )

            saveDebugU8ToPictures3250(
                ctx3250 = ctx3250,
                dataU83250 = legacy3250.vScoreU83250,
                w3250 = roi.width(),
                h3250 = roi.height(),
                fileName3250 =
                    "LEGACY_REPRO_${debugTag3250}_VSCORE.png"
            )

            saveDebugU8ToPictures3250(
                ctx3250 = ctx3250,
                dataU83250 = legacy3250.edgesU83250,
                w3250 = roi.width(),
                h3250 = roi.height(),
                fileName3250 =
                    "LEGACY_REPRO_${debugTag3250}_EDGES.png"
            )

            Log.d(
                TAG,
                "LEGACY_RIM_REPRO3250[$debugTag3250] " +
                        "saved=HScore,VScore,Edges " +
                        "source=GRAY_ORIGINAL " +
                        "pctl=99.0 gamma=0.70 softKeep=0.40 " +
                        "hCapRaw=${String.format(Locale.US, \"%.1f\", legacy3250.hCapRaw3250)} " +
                        "vCapRaw=${String.format(Locale.US, \"%.1f\", legacy3250.vCapRaw3250)} " +
                        "edgeNZ=${legacy3250.edgeNz3250} " +
                        "hardNZ=${countNonZero3250(vetoMaskRoiU83250 ?: ByteArray(0))} " +
                        "softNZ=${countNonZero3250(softVetoMaskRoiU83250 ?: ByteArray(0))}"
            )
        }

        if (DEBUG_SAVE_EDGE_PNG_3250 && ctx3250 != null) {

            val stamp3250 =
                SimpleDateFormat(
                    "yyyyMMdd_HHmmss_SSS",
                    Locale.US
                ).format(Date())

            saveDebugU8ToPictures3250(
                ctx3250 = ctx3250,
                dataU83250 = grayOriginalU83250,
                w3250 = roi.width(),
                h3250 = roi.height(),
                fileName3250 =
                    "EDGE_RECON_${debugTag3250}_01_GRAY_ORIGINAL_$stamp3250.png"
            )

            saveDebugU8ToPictures3250(
                ctx3250 = ctx3250,
                dataU83250 = grayEdgeU83250,
                w3250 = roi.width(),
                h3250 = roi.height(),
                fileName3250 =
                    "EDGE_RECON_${debugTag3250}_01B_GRAY_CLAHE_$stamp3250.png"
            )

            saveDebugU8ToPictures3250(
                ctx3250 = ctx3250,
                dataU83250 = officialEdge3250.magNormalizedU83250,
                w3250 = roi.width(),
                h3250 = roi.height(),
                fileName3250 =
                    "EDGE_RECON_${debugTag3250}_02_MAG_P998_$stamp3250.png"
            )

            saveDebugU8ToPictures3250(
                ctx3250 = ctx3250,
                dataU83250 = edgeFinalNoHighlight3250,
                w3250 = roi.width(),
                h3250 = roi.height(),
                fileName3250 =
                    "EDGE_RECON_${debugTag3250}_03_FINAL_45_35_$stamp3250.png"
            )
        }

        val pack =
            RoiEdgePack3250(
                roiRectGlobal3250 = roi,
                w3250 = roi.width(),
                h3250 = roi.height(),

                grayU83250 = grayOriginalU83250,

                edgeRawU83250 =
                    officialEdge3250.edgePreMaskU83250,

                edgePostU83250 =
                    edgeFinalNoHighlight3250,

                detectorInputU83250 =
                    edgeFinalNoHighlight3250,

                edgeDirU83250 =
                    edgeDirNoHighlight3250,

                thrScore3250 =
                    officialEdge3250.thrHigh3250,

                pctlScore3250 =
                    officialEdge3250
                        .pctlRawMagnitude3250
                        .toDouble(),

                nonZeroRaw3250 =
                    officialEdge3250.preMaskNz3250,

                nonZeroPost3250 =
                    countNonZero3250(edgeFinalNoHighlight3250),

                cannyAddedNz3250 = 0
            )

        Log.d(
            TAG,
            String.format(
                Locale.US,
                "OFFICIAL_EDGEMAP3250[%s] " +
                        "roi=(%d,%d %dx%d) " +
                        "source=SOBEL_MAG_RECON " +
                        "pctl=99.8 strong=%d weak=%d " +
                        "angle=35 window=5 minNeighbors=2 " +
                        "rawNZ=%d postNZ=%d",
                debugTag3250,
                roi.left,
                roi.top,
                roi.width(),
                roi.height(),
                EDGEMAP_STRONG_3250,
                EDGEMAP_WEAK_FLOOR_3250,
                pack.nonZeroRaw3250,
                pack.nonZeroPost3250
            )
        )

        if (DEBUG_EDGE_SOURCE_AUDIT_3250) {

            Log.d(
                TAG,
                "OFFICIAL_EDGEMAP_OUTPUT3250[$debugTag3250] " +
                        "edgeCandidateNZ=${countNonZero3250(pack.edgePostU83250)} " +
                        "detectorInputNZ=${countNonZero3250(pack.detectorInputU83250)}"
            )
        }

        listOf(
            rgba,
            bgr,
            gray,
            grayClahe3250
        ).forEach {
            it.release()
        }

        roiBmp.recycle()

        return pack
    }
    private fun buildHighlightMask3250(
        grayU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        threshold3250: Int = 240,
        radius3250: Int = 1
    ): ByteArray {

        val n3250 =
            w3250 * h3250

        require(grayU83250.size == n3250)

        val seed3250 =
            ByteArray(n3250)

        // ---------------------------------------------------------
        // 1. SATURACIÓN / BRILLO FUERTE
        // ---------------------------------------------------------

        for (i3250 in 0 until n3250) {

            val gray3250 =
                grayU83250[i3250].toInt() and 0xFF

            if (gray3250 >= threshold3250) {
                seed3250[i3250] =
                    0xFF.toByte()
            }
        }

        if (radius3250 <= 0) {
            return seed3250
        }

        // ---------------------------------------------------------
        // 2. CORONA DE SEGURIDAD
        //
        // El centro saturado no es lo peligroso:
        // el Sobel fuerte aparece principalmente en su frontera.
        // ---------------------------------------------------------

        val out3250 =
            seed3250.copyOf()

        for (y3250 in 0 until h3250) {

            for (x3250 in 0 until w3250) {

                val i3250 =
                    y3250 * w3250 + x3250

                if (
                    (seed3250[i3250].toInt() and 0xFF) == 0
                ) {
                    continue
                }

                for (
                dy3250 in
                -radius3250..radius3250
                ) {

                    for (
                    dx3250 in
                    -radius3250..radius3250
                    ) {

                        val xx3250 =
                            x3250 + dx3250

                        val yy3250 =
                            y3250 + dy3250

                        if (
                            xx3250 in 0 until w3250 &&
                            yy3250 in 0 until h3250
                        ) {
                            out3250[
                                yy3250 * w3250 +
                                        xx3250
                            ] =
                                0xFF.toByte()
                        }
                    }
                }
            }
        }

        return out3250
    }
    private fun percentileSorted3250(
        sorted3250: FloatArray,
        q3250: Float
    ): Float {

        if (sorted3250.isEmpty()) {
            return 0f
        }

        if (sorted3250.size == 1) {
            return sorted3250[0]
        }

        val position3250 =
            q3250
                .coerceIn(0f, 1f) *
                    (sorted3250.size - 1)

        val lo3250 =
            position3250.toInt()

        val hi3250 =
            min(
                lo3250 + 1,
                sorted3250.lastIndex
            )

        val t3250 =
            position3250 - lo3250

        return sorted3250[lo3250] * (1f - t3250) +
                sorted3250[hi3250] * t3250
    }

    private fun edgeMapQuantizeDir3250(
        gx3250: Int,
        gy3250: Int,
        ax3250: Int,
        ay3250: Int
    ): Int {

        if (
            ax3250 == 0 &&
            ay3250 == 0
        ) {
            return 0
        }

        if (
            ay3250 * EDGEMAP_TAN22_DEN_3250 <=
            ax3250 * EDGEMAP_TAN22_NUM_3250
        ) {
            return 0
        }

        if (
            ay3250 * EDGEMAP_TAN67_DEN_3250 >=
            ax3250 * EDGEMAP_TAN67_NUM_3250
        ) {
            return 2
        }

        return if (
            (gx3250 xor gy3250) >= 0
        ) {
            1
        } else {
            3
        }
    }

    private fun applyHardVetoToBinary3250(
        edgeU83250: ByteArray,
        hardVetoMaskU83250: ByteArray?
    ): ByteArray {

        val out3250 =
            edgeU83250.copyOf()

        if (
            hardVetoMaskU83250 == null ||
            hardVetoMaskU83250.size != out3250.size
        ) {
            return out3250
        }

        for (i3250 in out3250.indices) {

            if (
                (hardVetoMaskU83250[i3250].toInt() and 0xFF) != 0
            ) {
                out3250[i3250] = 0
            }
        }

        return out3250
    }

    private fun saveDebugU8ToPictures3250(
        ctx3250: Context,
        dataU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        fileName3250: String
    ): String? {

        require(dataU83250.size == w3250 * h3250) {
            "DEBUG_EDGE3250 size mismatch expected=${w3250 * h3250} actual=${dataU83250.size}"
        }

        val bmp3250 =
            createBitmap(w3250, h3250)

        val pixels3250 =
            IntArray(
                w3250 * h3250
            )

        for (i3250 in dataU83250.indices) {

            val v3250 =
                dataU83250[i3250].toInt() and 0xFF

            pixels3250[i3250] =
                (0xFF shl 24) or
                        (v3250 shl 16) or
                        (v3250 shl 8) or
                        v3250
        }

        bmp3250.setPixels(
            pixels3250,
            0,
            w3250,
            0,
            0,
            w3250,
            h3250
        )

        return try {

            val values3250 =
                ContentValues().apply {

                    put(
                        MediaStore.Images.Media.DISPLAY_NAME,
                        fileName3250
                    )

                    put(
                        MediaStore.Images.Media.MIME_TYPE,
                        "image/png"
                    )

                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "Pictures/medirDNP"
                    )

                    put(
                        MediaStore.Images.Media.IS_PENDING,
                        1
                    )
                }

            val resolver3250 =
                ctx3250.contentResolver

            val uri3250 =
                resolver3250.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    values3250
                ) ?: return null

            try {

                resolver3250
                    .openOutputStream(uri3250)
                    ?.use { out3250 ->

                        check(
                            bmp3250.compress(
                                Bitmap.CompressFormat.PNG,
                                100,
                                out3250
                            )
                        ) {
                            "DEBUG_EDGE3250 png_compress_failed"
                        }
                    }
                    ?: error(
                        "DEBUG_EDGE3250 output_stream_null"
                    )

                values3250.clear()

                values3250.put(
                    MediaStore.Images.Media.IS_PENDING,
                    0
                )

                resolver3250.update(
                    uri3250,
                    values3250,
                    null,
                    null
                )

                Log.d(
                    TAG,
                    "EDGE_RECON_PNG3250 saved=$uri3250 name=$fileName3250"
                )

                uri3250.toString()

            } catch (t3250: Throwable) {

                resolver3250.delete(
                    uri3250,
                    null,
                    null
                )

                throw t3250
            }

        } catch (t3250: Throwable) {

            Log.e(
                TAG,
                "EDGE_RECON_PNG3250 save error name=$fileName3250",
                t3250
            )

            null

        } finally {

            bmp3250.recycle()
        }
    }

    private fun matU8ToByteArray3250(
        mat: Mat
    ): ByteArray {

        require(
            mat.type() == CvType.CV_8UC1
        ) {
            "EDGE3250: matU8ToByteArray espera CV_8UC1, llegó type=${mat.type()}"
        }

        val arr =
            ByteArray(
                mat.rows() * mat.cols()
            )

        mat.get(
            0,
            0,
            arr
        )

        return arr
    }

    private fun countNonZero3250(
        arr: ByteArray
    ): Int {

        var c3250 = 0

        for (b3250 in arr) {

            if (
                (b3250.toInt() and 0xFF) != 0
            ) {
                c3250++
            }
        }

        return c3250
    }

    private fun validateMaskSize3250(
        maskU83250: ByteArray?,
        n3250: Int,
        name3250: String
    ) {

        require(
            maskU83250 == null ||
                    maskU83250.size == n3250
        ) {
            "OFFICIAL_EDGEMAP3250: " +
                    "$name3250 size mismatch " +
                    "expected=$n3250 " +
                    "actual=${maskU83250?.size}"
        }
    }

    private fun clampRect3250(
        r: Rect,
        maxW: Int,
        maxH: Int
    ): Rect {

        val l3250 =
            r.left.coerceIn(
                0,
                maxW - 1
            )

        val t3250 =
            r.top.coerceIn(
                0,
                maxH - 1
            )

        val rr3250 =
            r.right.coerceIn(
                l3250 + 1,
                maxW
            )

        val bb3250 =
            r.bottom.coerceIn(
                t3250 + 1,
                maxH
            )

        return Rect(
            l3250,
            t3250,
            rr3250,
            bb3250
        )
    }
}
