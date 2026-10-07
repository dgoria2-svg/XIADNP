package com.dg.precaldnp.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import androidx.core.graphics.createBitmap
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Auditoría de evidencia direccional H/V + binario de aro V2.
 *
 * H/V siguen saliendo del gray RAW:
 * gray RAW
 * -> Sobel X/Y 3x3
 * -> V = |Gx| / 2, clip 0..255
 * -> H = |Gy| / 2, clip 0..255
 *
 * El EDGE_BINARY reproduce procesar_gray.py V2:
 * gray RAW
 * -> CLAHE clip=2.0, grid=4x4
 * -> rama fina:   Gaussian sigma=1.5 -> Canny 35/90 L2
 * -> rama gruesa: Gaussian sigma=3.0 -> Canny 12/35 L2
 * -> OR de ambas ramas
 * -> connected components 8-neighbor, conservar area >= 80 px
 *
 * Importante:
 * - no resize
 * - no LUT
 * - no normalización global
 * - no banda gris
 * - no máscaras anatómicas dentro de esta etapa
 *
 * Las máscaras/filtros anatómicos deben operar DESPUÉS sobre el binario
 * resultante, no participar de su generación.
 */
object LegacyRimRepro3250 {

    private const val TAG = "LegacyRimRepro3250"

    private const val SOBEL_SCORE_SCALE_3250 = 0.5

    private const val CLAHE_CLIP_3250 = 2.0
    private const val CLAHE_GRID_3250 = 4.0

    private const val SIGMA_FINE_3250 = 1.5
    private const val CANNY_FINE_LOW_3250 = 35.0
    private const val CANNY_FINE_HIGH_3250 = 90.0

    private const val SIGMA_COARSE_3250 = 3.0
    private const val CANNY_COARSE_LOW_3250 = 12.0
    private const val CANNY_COARSE_HIGH_3250 = 35.0

    private const val MIN_COMPONENT_PIXELS_3250 = 80

    // DNP-only gate: V2 sigue encontrando; el criterio de EdgeMap vuelve a decidir.
    // FINE se trata como evidencia fuerte. COARSE-only es débil y debe superar
    // SOFT + coherencia local de orientación antes del connected-components final.
    private const val V2_COHERENCE_RADIUS_3250 = 2 // 5x5
    private const val V2_COHERENCE_MIN_NEIGHBORS_3250 = 2
    private const val V2_ORIENTATION_COS_35_3250 = 0.8191520f

    data class Evidence3250(
        val hEvidenceU83250: ByteArray,
        val vEvidenceU83250: ByteArray,
        val edgeRawBinaryU83250: ByteArray,
        val edgeBinaryU83250: ByteArray
    )

    /**
     * Comparación DNP aislada sobre el MISMO grayU83250 del RoiEdgePack.
     *
     * Autoridad de entrada común para HALF_DIRECT / HALF_MARCO:
     * gray exacto -> DnpCardinalScore3250 -> scoreU8.
     *
     * DIRECT: scoreU8 -> Canny 60/150 L2.
     * MARCO: scoreU8 -> Gaussian sigma=2 -> Sobel para m=max(hypot)
     *        -> Canny sobre blur con umbral relativo, L2.
     *
     * No aplica máscaras ni cambia autoridad; eso ocurre después en DNP.
     */
    data class DirectMarcoEdges3250(
        val directEdgeU83250: ByteArray,
        val marcoEdgeU83250: ByteArray,
        val marcoMaxMagnitude3250: Double,
        val marcoLowThreshold3250: Double,
        val marcoHighThreshold3250: Double
    )

    fun buildSubsampledWinnerGrayRestoredRoi3250(
        stillBmp3250: Bitmap,
        roiGlobal3250: android.graphics.Rect,
        scale3250: Float,
        outW3250: Int,
        outH3250: Int,
        debugTag3250: String
    ): ByteArray {
        require(scale3250 > 0f && scale3250 < 1f)
        require(outW3250 > 0 && outH3250 > 0)

        val rgba3250 = Mat()
        val bgr3250 = Mat()
        val downBgr3250 = Mat()
        val grayHalf3250 = Mat()
        val grayRestored3250 = Mat()

        try {
            Utils.bitmapToMat(stillBmp3250, rgba3250)

            when (rgba3250.channels()) {
                4 -> Imgproc.cvtColor(rgba3250, bgr3250, Imgproc.COLOR_RGBA2BGR)
                3 -> rgba3250.copyTo(bgr3250)
                1 -> Imgproc.cvtColor(rgba3250, bgr3250, Imgproc.COLOR_GRAY2BGR)
                else -> error("SUBSAMPLE_WINNER3250 unsupported channels=${rgba3250.channels()}")
            }

            val downW3250 =
                kotlin.math.round(stillBmp3250.width * scale3250)
                    .toInt()
                    .coerceAtLeast(2)

            val downH3250 =
                kotlin.math.round(stillBmp3250.height * scale3250)
                    .toInt()
                    .coerceAtLeast(2)

            Imgproc.resize(
                bgr3250,
                downBgr3250,
                Size(downW3250.toDouble(), downH3250.toDouble()),
                0.0,
                0.0,
                Imgproc.INTER_AREA
            )

            val sx3250 =
                downW3250.toFloat() / stillBmp3250.width.toFloat()

            val sy3250 =
                downH3250.toFloat() / stillBmp3250.height.toFloat()

            val l3250 =
                kotlin.math.floor(roiGlobal3250.left * sx3250)
                    .toInt()
                    .coerceIn(0, downW3250 - 2)

            val t3250 =
                kotlin.math.floor(roiGlobal3250.top * sy3250)
                    .toInt()
                    .coerceIn(0, downH3250 - 2)

            val r3250 =
                kotlin.math.ceil(roiGlobal3250.right * sx3250)
                    .toInt()
                    .coerceIn(l3250 + 2, downW3250)

            val b3250 =
                kotlin.math.ceil(roiGlobal3250.bottom * sy3250)
                    .toInt()
                    .coerceIn(t3250 + 2, downH3250)

            val cropBgr3250 =
                downBgr3250.submat(
                    org.opencv.core.Rect(
                        l3250,
                        t3250,
                        r3250 - l3250,
                        b3250 - t3250
                    )
                )

            try {
                Imgproc.cvtColor(
                    cropBgr3250,
                    grayHalf3250,
                    Imgproc.COLOR_BGR2GRAY
                )
            } finally {
                cropBgr3250.release()
            }

            // Sólo adaptador de coordenadas: el detalle perdido por INTER_AREA
            // no vuelve. Así el resto del pipeline conserva w/h y máscaras.
            Imgproc.resize(
                grayHalf3250,
                grayRestored3250,
                Size(outW3250.toDouble(), outH3250.toDouble()),
                0.0,
                0.0,
                Imgproc.INTER_LINEAR
            )

            Log.d(
                TAG,
                "SUBSAMPLE_WINNER_GRAY3250[$debugTag3250] " +
                        "full=${stillBmp3250.width}x${stillBmp3250.height} " +
                        "down=${downW3250}x${downH3250} " +
                        "roiDown=${r3250 - l3250}x${b3250 - t3250} " +
                        "restored=${outW3250}x${outH3250} " +
                        "scale=($sx3250,$sy3250) " +
                        "order=WINNER_INTER_AREA_THEN_CROP_THEN_GRAY_THEN_COORD_RESTORE"
            )

            return readU83250(grayRestored3250)
        } finally {
            rgba3250.release()
            bgr3250.release()
            downBgr3250.release()
            grayHalf3250.release()
            grayRestored3250.release()
        }
    }

    fun buildDirectEdge3250(
        grayU83250: ByteArray,
        w3250: Int,
        h3250: Int
    ): ByteArray {
        require(w3250 > 0 && h3250 > 0)
        require(grayU83250.size == w3250 * h3250)

        val scorePack3250 =
            DnpCardinalScore3250.build3250(
                grayU83250 = grayU83250,
                w3250 = w3250,
                h3250 = h3250
            )

        val directSourceU83250 = scorePack3250.scoreU83250

        val score3250 =
            Mat(h3250, w3250, CvType.CV_8UC1).apply {
                put(0, 0, directSourceU83250)
            }

        val edge3250 = Mat()

        return try {
            Imgproc.Canny(
                score3250,
                edge3250,
                60.0,
                150.0,
                3,
                true
            )
            readU83250(edge3250)
        } finally {
            score3250.release()
            edge3250.release()
        }
    }

    fun buildDirectMarcoEdges3250(
        grayU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        debugTag3250: String = "DIRECT_MARCO"
    ): DirectMarcoEdges3250 {
        val n3250 = w3250 * h3250
        require(w3250 > 0 && h3250 > 0)
        require(grayU83250.size == n3250) {
            "DIRECT_MARCO3250 gray size mismatch expected=$n3250 actual=${grayU83250.size}"
        }

        val scorePack3250 =
            DnpCardinalScore3250.build3250(
                grayU83250 = grayU83250,
                w3250 = w3250,
                h3250 = h3250
            )

        // Los dos caminos leen exactamente la misma evidencia.
        val directSourceU83250 = scorePack3250.scoreU83250
        val marcoSourceU83250 = scorePack3250.scoreU83250

        val directSource3250 =
            Mat(h3250, w3250, CvType.CV_8UC1).apply {
                put(0, 0, directSourceU83250)
            }

        val marcoSource3250 =
            Mat(h3250, w3250, CvType.CV_8UC1).apply {
                put(0, 0, marcoSourceU83250)
            }

        val directEdge3250 = Mat()
        val marcoBlur3250 = Mat()
        val marcoGx3250 = Mat()
        val marcoGy3250 = Mat()
        val marcoEdge3250 = Mat()

        return try {
            Imgproc.Canny(
                directSource3250,
                directEdge3250,
                60.0,
                150.0,
                3,
                true
            )

            Imgproc.GaussianBlur(
                marcoSource3250,
                marcoBlur3250,
                Size(0.0, 0.0),
                2.0
            )
            Imgproc.Sobel(marcoBlur3250, marcoGx3250, CvType.CV_32F, 1, 0, 3)
            Imgproc.Sobel(marcoBlur3250, marcoGy3250, CvType.CV_32F, 0, 1, 3)

            val gx3250 = readF323250(marcoGx3250)
            val gy3250 = readF323250(marcoGy3250)
            var maxMagnitude3250 = 0.0
            for (i3250 in 0 until n3250) {
                val gxValue3250 = gx3250[i3250].toDouble()
                val gyValue3250 = gy3250[i3250].toDouble()
                val magnitude3250 = sqrt(gxValue3250 * gxValue3250 + gyValue3250 * gyValue3250)
                if (magnitude3250 > maxMagnitude3250) maxMagnitude3250 = magnitude3250
            }

            // Conservamos los umbrales vigentes de esta rama.
            val marcoLow3250 = 0.30 * maxMagnitude3250 / 4.0
            val marcoHigh3250 = 0.90 * maxMagnitude3250 / 4.0
            val marcoBytes3250 =
                if (maxMagnitude3250 > 0.0) {
                    Imgproc.Canny(
                        marcoBlur3250,
                        marcoEdge3250,
                        marcoLow3250,
                        marcoHigh3250,
                        3,
                        true
                    )
                    readU83250(marcoEdge3250)
                } else {
                    ByteArray(n3250)
                }
            val directBytes3250 = readU83250(directEdge3250)

            Log.d(
                TAG,
                "DIRECT_MARCO_EDGE3250[$debugTag3250] " +
                        "source=COMMON_CARDINAL_SCORE_40_85 " +
                        "scoreNZ=${countNonZero3250(scorePack3250.scoreU83250)} " +
                        "hScoreNZ=${countNonZero3250(scorePack3250.hScoreU83250)} " +
                        "vScoreNZ=${countNonZero3250(scorePack3250.vScoreU83250)} " +
                        "directLow=60 directHigh=150 directNZ=${countNonZero3250(directBytes3250)} " +
                        "marcoSigma=2 marcoMaxMag=$maxMagnitude3250 " +
                        "marcoLow=$marcoLow3250 marcoHigh=$marcoHigh3250 " +
                        "marcoNZ=${countNonZero3250(marcoBytes3250)}"
            )

            DirectMarcoEdges3250(
                directEdgeU83250 = directBytes3250,
                marcoEdgeU83250 = marcoBytes3250,
                marcoMaxMagnitude3250 = maxMagnitude3250,
                marcoLowThreshold3250 = marcoLow3250,
                marcoHighThreshold3250 = marcoHigh3250
            )
        } finally {
            directSource3250.release()
            marcoSource3250.release()
            directEdge3250.release()
            marcoBlur3250.release()
            marcoGx3250.release()
            marcoGy3250.release()
            marcoEdge3250.release()
        }
    }

    fun buildEvidence3250(
        grayU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        softVetoMaskU83250: ByteArray? = null,
        debugTag3250: String = "V2"
    ): Evidence3250 {

        val n3250 = w3250 * h3250

        require(w3250 > 0 && h3250 > 0)
        require(grayU83250.size == n3250)
        require(softVetoMaskU83250 == null || softVetoMaskU83250.size == n3250) {
            "V2_EDGE_GATE3250 soft mask size mismatch expected=$n3250 actual=${softVetoMaskU83250?.size}"
        }

        val gray3250 =
            Mat(h3250, w3250, CvType.CV_8UC1).apply {
                put(0, 0, grayU83250)
            }

        val gx3250 = Mat()
        val gy3250 = Mat()

        val claheGray3250 = Mat()
        val fineBlur3250 = Mat()
        val coarseBlur3250 = Mat()
        val fineEdge3250 = Mat()
        val coarseEdge3250 = Mat()
        val combinedEdge3250 = Mat()
        val gatedEdge3250 = Mat()

        return try {

            // ---------------------------------------------------------
            // V/H: exactamente scores(gray) del Python.
            // ---------------------------------------------------------
            Imgproc.Sobel(
                gray3250,
                gx3250,
                CvType.CV_32F,
                1,
                0,
                3,
                SOBEL_SCORE_SCALE_3250,
                0.0
            )

            Imgproc.Sobel(
                gray3250,
                gy3250,
                CvType.CV_32F,
                0,
                1,
                3,
                SOBEL_SCORE_SCALE_3250,
                0.0
            )

            val gxF3250 = readF323250(gx3250)
            val gyF3250 = readF323250(gy3250)

            val hEvidenceU83250 = ByteArray(n3250)
            val vEvidenceU83250 = ByteArray(n3250)

            for (i3250 in 0 until n3250) {
                // np.astype(np.uint8) trunca; no redondea.
                val vScore3250 =
                    abs(gxF3250[i3250])
                        .coerceIn(0f, 255f)
                        .toInt()

                val hScore3250 =
                    abs(gyF3250[i3250])
                        .coerceIn(0f, 255f)
                        .toInt()

                vEvidenceU83250[i3250] = vScore3250.toByte()
                hEvidenceU83250[i3250] = hScore3250.toByte()
            }

            // ---------------------------------------------------------
            // EDGE_BINARY: reproducción literal del Python V2.
            // ---------------------------------------------------------
            val clahe3250 =
                Imgproc.createCLAHE(
                    CLAHE_CLIP_3250,
                    Size(CLAHE_GRID_3250, CLAHE_GRID_3250)
                )

            clahe3250.apply(gray3250, claheGray3250)

            Imgproc.GaussianBlur(
                claheGray3250,
                fineBlur3250,
                Size(0.0, 0.0),
                SIGMA_FINE_3250
            )

            Imgproc.Canny(
                fineBlur3250,
                fineEdge3250,
                CANNY_FINE_LOW_3250,
                CANNY_FINE_HIGH_3250,
                3,
                true
            )

            Imgproc.GaussianBlur(
                claheGray3250,
                coarseBlur3250,
                Size(0.0, 0.0),
                SIGMA_COARSE_3250
            )

            Imgproc.Canny(
                coarseBlur3250,
                coarseEdge3250,
                CANNY_COARSE_LOW_3250,
                CANNY_COARSE_HIGH_3250,
                3,
                true
            )

            Core.bitwise_or(
                fineEdge3250,
                coarseEdge3250,
                combinedEdge3250
            )

            // ---------------------------------------------------------
            // DNP V2 EDGE GATE
            //
            // Conservamos el V2 literal como referencia RAW. Después:
            // - FINE = fuerte: no lo mata SOFT ni coherencia.
            // - COARSE-only = débil: SOFT puede vetarlo y además debe
            //   tener >=2 vecinos con orientación <=35° y recorrido
            //   preferentemente tangencial dentro de 5x5.
            // - HARD sigue afuera, en DnpFacePipeline, después de este gate.
            //
            // No usa FIL, pupila, HBOX, VBOX, escala ni posición.
            // ---------------------------------------------------------
            val edgeRawBinaryU83250 =
                keepConnectedComponents3250(
                    binaryU83250 = combinedEdge3250,
                    minPixels3250 = MIN_COMPONENT_PIXELS_3250
                )

            val fineU83250 = readU83250(fineEdge3250)
            val coarseU83250 = readU83250(coarseEdge3250)
            val gatedPreCcU83250 = ByteArray(n3250)

            var fineStrongCount3250 = 0
            var coarseWeakCount3250 = 0
            var softBlockedWeak3250 = 0
            var weakCoherentCount3250 = 0
            var weakRejectedCoherence3250 = 0

            fun isLocallyCoherentWeak3250(i3250: Int): Boolean {
                val x3250 = i3250 % w3250
                val y3250 = i3250 / w3250
                val r3250 = V2_COHERENCE_RADIUS_3250

                if (
                    x3250 < r3250 || x3250 >= w3250 - r3250 ||
                    y3250 < r3250 || y3250 >= h3250 - r3250
                ) {
                    return false
                }

                val gxLocal3250 = gxF3250[i3250]
                val gyLocal3250 = gyF3250[i3250]
                val magLocal3250 =
                    sqrt((gxLocal3250 * gxLocal3250 + gyLocal3250 * gyLocal3250).toDouble())
                        .toFloat()

                if (magLocal3250 <= 1e-6f) return false

                val nx3250 = gxLocal3250 / magLocal3250
                val ny3250 = gyLocal3250 / magLocal3250
                val tx3250 = -ny3250
                val ty3250 = nx3250

                var goodNeighbors3250 = 0

                for (dy3250 in -r3250..r3250) {
                    for (dx3250 in -r3250..r3250) {
                        if (dx3250 == 0 && dy3250 == 0) continue

                        val xx3250 = x3250 + dx3250
                        val yy3250 = y3250 + dy3250
                        val j3250 = yy3250 * w3250 + xx3250

                        // Sólo vecinos que ya pertenecían al V2 literal.
                        if ((edgeRawBinaryU83250[j3250].toInt() and 0xFF) == 0) continue

                        val gx23250 = gxF3250[j3250]
                        val gy23250 = gyF3250[j3250]
                        val mag23250 =
                            sqrt((gx23250 * gx23250 + gy23250 * gy23250).toDouble())
                                .toFloat()

                        if (mag23250 <= 1e-6f) continue

                        val orientationDot3250 =
                            abs(
                                (gxLocal3250 * gx23250 + gyLocal3250 * gy23250) /
                                        (magLocal3250 * mag23250)
                            )

                        if (orientationDot3250 < V2_ORIENTATION_COS_35_3250) continue

                        val dxF3250 = dx3250.toFloat()
                        val dyF3250 = dy3250.toFloat()
                        val along3250 = abs(dxF3250 * tx3250 + dyF3250 * ty3250)
                        val across3250 = abs(dxF3250 * nx3250 + dyF3250 * ny3250)

                        if (along3250 < across3250) continue

                        goodNeighbors3250++
                        if (goodNeighbors3250 >= V2_COHERENCE_MIN_NEIGHBORS_3250) {
                            return true
                        }
                    }
                }

                return false
            }

            for (i3250 in 0 until n3250) {
                if ((edgeRawBinaryU83250[i3250].toInt() and 0xFF) == 0) continue

                val fineStrong3250 =
                    (fineU83250[i3250].toInt() and 0xFF) != 0

                if (fineStrong3250) {
                    gatedPreCcU83250[i3250] = 0xFF.toByte()
                    fineStrongCount3250++
                    continue
                }

                val coarseWeak3250 =
                    (coarseU83250[i3250].toInt() and 0xFF) != 0

                if (!coarseWeak3250) continue
                coarseWeakCount3250++

                val softMaskHit3250 =
                    softVetoMaskU83250 != null &&
                            (softVetoMaskU83250[i3250].toInt() and 0xFF) != 0

                if (softMaskHit3250) {
                    softBlockedWeak3250++
                    continue
                }

                if (isLocallyCoherentWeak3250(i3250)) {
                    gatedPreCcU83250[i3250] = 0xFF.toByte()
                    weakCoherentCount3250++
                } else {
                    weakRejectedCoherence3250++
                }
            }

            gatedEdge3250.create(h3250, w3250, CvType.CV_8UC1)
            gatedEdge3250.put(0, 0, gatedPreCcU83250)

            val edgeBinaryU83250 =
                keepConnectedComponents3250(
                    binaryU83250 = gatedEdge3250,
                    minPixels3250 = MIN_COMPONENT_PIXELS_3250
                )

            Log.d(
                TAG,
                "V2_EDGE_GATE3250[$debugTag3250] " +
                        "rawNZ=${countNonZero3250(edgeRawBinaryU83250)} " +
                        "fineStrong=$fineStrongCount3250 " +
                        "coarseWeak=$coarseWeakCount3250 " +
                        "softBlockedWeak=$softBlockedWeak3250 " +
                        "weakCoherent=$weakCoherentCount3250 " +
                        "weakRejectedCoherence=$weakRejectedCoherence3250 " +
                        "finalNZ=${countNonZero3250(edgeBinaryU83250)} " +
                        "window=5x5 minNeighbors=$V2_COHERENCE_MIN_NEIGHBORS_3250 angle=35deg " +
                        "usesFil=false usesPupil=false"
            )

            Evidence3250(
                hEvidenceU83250 = hEvidenceU83250,
                vEvidenceU83250 = vEvidenceU83250,
                edgeRawBinaryU83250 = edgeRawBinaryU83250,
                edgeBinaryU83250 = edgeBinaryU83250
            )

        } finally {
            gray3250.release()
            gx3250.release()
            gy3250.release()
            claheGray3250.release()
            fineBlur3250.release()
            coarseBlur3250.release()
            fineEdge3250.release()
            coarseEdge3250.release()
            combinedEdge3250.release()
            gatedEdge3250.release()
        }
    }

    private fun keepConnectedComponents3250(
        binaryU83250: Mat,
        minPixels3250: Int
    ): ByteArray {

        require(binaryU83250.type() == CvType.CV_8UC1)

        val labels3250 = Mat()
        val stats3250 = Mat()
        val centroids3250 = Mat()

        return try {
            val componentCount3250 =
                Imgproc.connectedComponentsWithStats(
                    binaryU83250,
                    labels3250,
                    stats3250,
                    centroids3250,
                    8,
                    CvType.CV_32S
                )

            val keep3250 = BooleanArray(componentCount3250)

            for (label3250 in 1 until componentCount3250) {
                val area3250 =
                    stats3250
                        .get(label3250, Imgproc.CC_STAT_AREA)
                        ?.firstOrNull()
                        ?.toInt()
                        ?: 0

                keep3250[label3250] = area3250 >= minPixels3250
            }

            val n3250 = labels3250.rows() * labels3250.cols()
            val labelsData3250 = IntArray(n3250)
            labels3250.get(0, 0, labelsData3250)

            ByteArray(n3250) { i3250 ->
                val label3250 = labelsData3250[i3250]
                if (
                    label3250 > 0 &&
                    label3250 < keep3250.size &&
                    keep3250[label3250]
                ) {
                    255.toByte()
                } else {
                    0
                }
            }

        } finally {
            labels3250.release()
            stats3250.release()
            centroids3250.release()
        }
    }

    fun runAuditFromBitmap3250(
        ctx3250: Context,
        stillBmp3250: Bitmap,
        roi3250: android.graphics.Rect,
        debugTag3250: String,
        runTag3250: String? = null
    ) {

        val outputTag3250 =
            runTag3250
                ?.takeIf { it.isNotBlank() }
                ?.let { debugTag3250 + "_" + it }
                ?: debugTag3250

        require(
            roi3250.width() > 0 &&
                    roi3250.height() > 0
        )

        val roiBmp3250 =
            Bitmap.createBitmap(
                stillBmp3250,
                roi3250.left,
                roi3250.top,
                roi3250.width(),
                roi3250.height()
            )

        val rgba3250 = Mat()
        val gray3250 = Mat()

        try {

            Utils.bitmapToMat(
                roiBmp3250,
                rgba3250
            )

            when (rgba3250.channels()) {
                4 ->
                    Imgproc.cvtColor(
                        rgba3250,
                        gray3250,
                        Imgproc.COLOR_RGBA2GRAY
                    )

                3 ->
                    Imgproc.cvtColor(
                        rgba3250,
                        gray3250,
                        Imgproc.COLOR_RGB2GRAY
                    )

                1 ->
                    rgba3250.copyTo(gray3250)

                else ->
                    error(
                        "LEGACY_RIM_REPRO3250 channels inesperados=" +
                                rgba3250.channels()
                    )
            }

            val evidence3250 =
                buildEvidence3250(
                    grayU83250 = readU83250(gray3250),
                    w3250 = roi3250.width(),
                    h3250 = roi3250.height()
                )

            saveU83250(
                ctx3250 = ctx3250,
                dataU83250 = evidence3250.hEvidenceU83250,
                w3250 = roi3250.width(),
                h3250 = roi3250.height(),
                name3250 = "LEGACY_REPRO_${outputTag3250}_H_EVIDENCE.png"
            )

            saveU83250(
                ctx3250 = ctx3250,
                dataU83250 = evidence3250.vEvidenceU83250,
                w3250 = roi3250.width(),
                h3250 = roi3250.height(),
                name3250 = "LEGACY_REPRO_${outputTag3250}_V_EVIDENCE.png"
            )

            saveU83250(
                ctx3250 = ctx3250,
                dataU83250 = evidence3250.edgeBinaryU83250,
                w3250 = roi3250.width(),
                h3250 = roi3250.height(),
                name3250 = "LEGACY_REPRO_${outputTag3250}_EDGE_BINARY.png"
            )

            Log.d(
                TAG,
                "LEGACY_DIRECTIONAL_EVIDENCE3250[$outputTag3250] " +
                        "source=PY_V2_CLAHE_DUAL_CANNY " +
                        "sobelScale=$SOBEL_SCORE_SCALE_3250 " +
                        "clahe=$CLAHE_CLIP_3250/${CLAHE_GRID_3250.toInt()}x${CLAHE_GRID_3250.toInt()} " +
                        "fine=sigma$SIGMA_FINE_3250,$CANNY_FINE_LOW_3250/$CANNY_FINE_HIGH_3250 " +
                        "coarse=sigma$SIGMA_COARSE_3250,$CANNY_COARSE_LOW_3250/$CANNY_COARSE_HIGH_3250 " +
                        "minComponent=$MIN_COMPONENT_PIXELS_3250 " +
                        "formula=V_absGx_H_absGy " +
                        "hNZ=${countNonZero3250(evidence3250.hEvidenceU83250)} " +
                        "vNZ=${countNonZero3250(evidence3250.vEvidenceU83250)} " +
                        "edgeNZ=${countNonZero3250(evidence3250.edgeBinaryU83250)}"
            )

        } finally {
            gray3250.release()
            rgba3250.release()
            roiBmp3250.recycle()
        }
    }

    private fun saveU83250(
        ctx3250: Context,
        dataU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        name3250: String
    ) {

        val bmp3250 =
            u8ToBitmap3250(
                dataU83250 = dataU83250,
                w3250 = w3250,
                h3250 = h3250
            )

        try {
            EdgeMapPolylineDebugRenderer3250
                .saveBitmapToGallery3250(
                    context = ctx3250,
                    bitmap = bmp3250,
                    name = name3250
                )
        } finally {
            bmp3250.recycle()
        }
    }

    private fun readU83250(
        mat3250: Mat
    ): ByteArray {

        require(mat3250.type() == CvType.CV_8UC1)

        val out3250 =
            ByteArray(mat3250.rows() * mat3250.cols())

        mat3250.get(0, 0, out3250)

        return out3250
    }

    private fun readF323250(
        mat3250: Mat
    ): FloatArray {

        require(mat3250.type() == CvType.CV_32FC1)

        val out3250 =
            FloatArray(mat3250.rows() * mat3250.cols())

        mat3250.get(0, 0, out3250)

        return out3250
    }

    private fun u8ToBitmap3250(
        dataU83250: ByteArray,
        w3250: Int,
        h3250: Int
    ): Bitmap {

        require(dataU83250.size == w3250 * h3250)

        val pixels3250 = IntArray(dataU83250.size)

        for (i3250 in dataU83250.indices) {
            val v3250 =
                dataU83250[i3250]
                    .toInt() and 0xFF

            pixels3250[i3250] =
                Color.rgb(v3250, v3250, v3250)
        }

        return createBitmap(w3250, h3250)
            .apply {
                setPixels(
                    pixels3250,
                    0,
                    w3250,
                    0,
                    0,
                    w3250,
                    h3250
                )
            }
    }

    private fun countNonZero3250(
        dataU83250: ByteArray
    ): Int {

        var count3250 = 0

        for (b3250 in dataU83250) {
            if ((b3250.toInt() and 0xFF) != 0) {
                count3250++
            }
        }

        return count3250
    }
}
