package com.dg.precaldnp.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.util.Log
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import org.opencv.imgproc.Imgproc.createCLAHE
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Experimento DNP sobre evidencia direccional continua.
 *
 * NO construye un binario de aro.
 * NO decide TOP/BOTTOM/NASAL/TEMPORAL.
 * NO usa posición ni escala previa del FIL.
 *
 * Hace solamente:
 *
 * gray
 *   -> Scharr X/Y
 *   -> H = max(|Gy| - 0.60*|Gx|, 0)
 *   -> V = max(|Gx| - 0.60*|Gy|, 0)
 *   -> NORM_MINMAX
 *   -> H/V EVIDENCE intacta
 *   -> copia de evidencia
 *   -> máscaras anatómicas sobre la copia
 *   -> crestas direccionales observadas
 *   -> cadenas por continuidad local
 *   -> anclajes posibles
 *
 * La evidencia H/V original queda intacta.
 * Las máscaras anatómicas se aplican DESPUÉS, sobre una copia,
 * y sólo esa copia filtrada alimenta ridges/chains/anchors.
 * No se interpolan huecos y no se inventa geometría.
 *
 * Sigue siendo AUDIT ONLY.
 */
object LegacyRimRepro3250 {

    private const val TAG = "LegacyRimRepro3250"

    private const val ORIENTATION_PENALTY_3250 = 0.60

    private const val BINARY_WEAK_FLOOR_3250 = 45
    private const val BINARY_STRONG_3250 = 85
    private const val BINARY_COHERENCE_RADIUS_3250 = 2
    private const val BINARY_COHERENCE_MIN_NEIGHBORS_3250 = 2
    private const val BINARY_ORIENTATION_COS_35_3250 = 0.8191520f
    private const val BINARY_TANGENT_TO_NORMAL_MIN_RATIO_3250 = 0.55f
    private const val LEGACY_DARK_SUPPORT_WEIGHT_3250 = 0.75f

    // Piso mínimo para aceptar una cresta del score como evidencia observable.
    // No convierte el mapa completo a binario: sólo evita encadenar ruido casi cero.
    private const val RIDGE_MIN_SCORE_3250 = 45

    // En cada columna (H) / fila (V) conservamos varias hipótesis.
    private const val MAX_RIDGES_PER_SLICE_3250 = 3

    // Uniones exclusivamente locales: no se rellenan huecos largos.
    private const val MAX_PRIMARY_GAP_3250 = 4
    private const val MAX_SECONDARY_JUMP_BASE_3250 = 3.0f
    private const val MAX_SECONDARY_JUMP_PER_GAP_3250 = 1.75f

    private const val MIN_CHAIN_POINTS_3250 = 5
    private const val MIN_CHAIN_SPAN_3250 = 14f
    private const val MIN_CHAIN_MEAN_SCORE_3250 = 24f

    private const val MAX_ANCHORS_PER_DIRECTION_3250 = 12
    private const val MAX_CHAINS_TO_DRAW_PER_DIRECTION_3250 = 24

    enum class Direction3250 {
        H,
        V
    }

    data class RidgePoint3250(
        val point3250: PointF,
        val score3250: Int
    )

    data class Chain3250(
        val chainId3250: Int,
        val direction3250: Direction3250,
        val points3250: List<RidgePoint3250>,
        val meanScore3250: Float,
        val maxScore3250: Int,
        val primarySpanPx3250: Float,
        val arcLengthPx3250: Float,
        val smoothnessPx3250: Float,
        val quality3250: Float
    )

    data class Anchor3250(
        val chainId3250: Int,
        val direction3250: Direction3250,
        val point3250: PointF,
        val score3250: Int,
        val chainQuality3250: Float
    )

    data class Result3250(
        val hEvidenceU83250: ByteArray,
        val vEvidenceU83250: ByteArray,
        val hMaskedU83250: ByteArray,
        val vMaskedU83250: ByteArray,
        val finalBinaryU83250: ByteArray,
        val hChains3250: List<Chain3250>,
        val vChains3250: List<Chain3250>,
        val anchors3250: List<Anchor3250>
    )

    private data class RidgeSample3250(
        val primary3250: Int,
        val secondary3250: Int,
        val score3250: Int
    )

    private class MutableChain3250(
        val chainId3250: Int,
        val direction3250: Direction3250
    ) {
        val samples3250 =
            ArrayList<RidgeSample3250>()
    }

    fun build3250(
        grayU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        hardVetoMaskU83250: ByteArray? = null,
        softVetoMaskU83250: ByteArray? = null
    ): Result3250 {

        val n3250 =
            w3250 * h3250

        require(w3250 > 0 && h3250 > 0)
        require(grayU83250.size == n3250)

        if (hardVetoMaskU83250 != null) {
            require(hardVetoMaskU83250.size == n3250)
        }

        if (softVetoMaskU83250 != null) {
            require(softVetoMaskU83250.size == n3250)
        }

        val gray3250 =
            Mat(h3250, w3250, CvType.CV_8UC1).apply {
                put(
                    0,
                    0,
                    grayU83250
                )
            }

        val claheGray3250 = Mat()

        val clahe3250 =
            createCLAHE(
                1.5,
                Size(
                    8.0,
                    8.0
                )
            )

        clahe3250.apply(
            gray3250,
            claheGray3250
        )

        clahe3250.collectGarbage()

        val blurSmall3250 = Mat()
        val blurLarge3250 = Mat()

        Imgproc.GaussianBlur(
            claheGray3250,
            blurSmall3250,
            Size(0.0, 0.0),
            1.0
        )

        Imgproc.GaussianBlur(
            claheGray3250,
            blurLarge3250,
            Size(0.0, 0.0),
            6.0
        )

        val blurSmallF3250 = Mat()
        val blurLargeF3250 = Mat()

        blurSmall3250.convertTo(
            blurSmallF3250,
            CvType.CV_32F
        )

        blurLarge3250.convertTo(
            blurLargeF3250,
            CvType.CV_32F
        )

        val dog3250 = Mat()

        Core.absdiff(
            blurSmallF3250,
            blurLargeF3250,
            dog3250
        )

        val gx3250 = Mat()
        val gy3250 = Mat()

        Imgproc.Scharr(
            claheGray3250,
            gx3250,
            CvType.CV_32F,
            1,
            0
        )

        Imgproc.Scharr(
            claheGray3250,
            gy3250,
            CvType.CV_32F,
            0,
            1
        )

        val absGx3250 = Mat()
        val absGy3250 = Mat()

        Core.absdiff(
            gx3250,
            Scalar(0.0),
            absGx3250
        )

        Core.absdiff(
            gy3250,
            Scalar(0.0),
            absGy3250
        )

        val hPenalty3250 = Mat()
        val vPenalty3250 = Mat()

        Core.multiply(
            absGx3250,
            Scalar(ORIENTATION_PENALTY_3250),
            hPenalty3250
        )

        Core.multiply(
            absGy3250,
            Scalar(ORIENTATION_PENALTY_3250),
            vPenalty3250
        )

        val hForce3250 = Mat()
        val vForce3250 = Mat()

        Core.subtract(
            absGy3250,
            hPenalty3250,
            hForce3250
        )

        Core.subtract(
            absGx3250,
            vPenalty3250,
            vForce3250
        )

        Imgproc.threshold(
            hForce3250,
            hForce3250,
            0.0,
            0.0,
            Imgproc.THRESH_TOZERO
        )

        Imgproc.threshold(
            vForce3250,
            vForce3250,
            0.0,
            0.0,
            Imgproc.THRESH_TOZERO
        )

        val grad3250 = Mat()

        Core.max(
            absGx3250,
            absGy3250,
            grad3250
        )

        val dogN3250 =
            normalizeByPercentileU83250(
                values3250 = readF323250(dog3250),
                percentile3250 = 99.95
            )

        val gradN3250 =
            normalizeByPercentileU83250(
                values3250 = readF323250(grad3250),
                percentile3250 = 99.95
            )

        val hForceN3250 =
            normalizeByPercentileU83250(
                values3250 = readF323250(hForce3250),
                percentile3250 = 99.95
            )

        val vForceN3250 =
            normalizeByPercentileU83250(
                values3250 = readF323250(vForce3250),
                percentile3250 = 99.95
            )

        val hEvidenceU83250 =
            blendScores3250(
                a3250 = dogN3250,
                wa3250 = 0.70f,
                b3250 = vForceN3250,
                wb3250 = 0.22f,
                c3250 = hForceN3250,
                wc3250 = 0.08f
            )

        val vEvidenceU83250 =
            blendScores3250(
                a3250 = dogN3250,
                wa3250 = 0.10f,
                b3250 = gradN3250,
                wb3250 = 0.42f,
                c3250 = vForceN3250,
                wc3250 = 0.16f,
                d3250 = hForceN3250,
                wd3250 = 0.02f
            )

        val hMaskedU83250 =
            hEvidenceU83250.copyOf()

        val vMaskedU83250 =
            vEvidenceU83250.copyOf()

        applyAnatomyMasksToScore3250(
            scoreU83250 = hMaskedU83250,
            hardVetoMaskU83250 = hardVetoMaskU83250,
            softVetoMaskU83250 = softVetoMaskU83250
        )

        applyAnatomyMasksToScore3250(
            scoreU83250 = vMaskedU83250,
            hardVetoMaskU83250 = hardVetoMaskU83250,
            softVetoMaskU83250 = softVetoMaskU83250
        )

        val finalBinaryU83250 =
            buildHistoricalFinalBinary3250(
                hEvidenceU83250 = hEvidenceU83250,
                vEvidenceU83250 = vEvidenceU83250,
                w3250 = w3250,
                h3250 = h3250,
                hardVetoMaskU83250 = hardVetoMaskU83250,
                softVetoMaskU83250 = softVetoMaskU83250
            )

        val hRidges3250 =
            extractDirectionalRidges3250(
                scoreU83250 = hMaskedU83250,
                w3250 = w3250,
                h3250 = h3250,
                direction3250 = Direction3250.H
            )

        val vRidges3250 =
            extractDirectionalRidges3250(
                scoreU83250 = vMaskedU83250,
                w3250 = w3250,
                h3250 = h3250,
                direction3250 = Direction3250.V
            )

        val hChains3250 =
            buildChains3250(
                ridges3250 = hRidges3250,
                direction3250 = Direction3250.H
            )

        val vChains3250 =
            buildChains3250(
                ridges3250 = vRidges3250,
                direction3250 = Direction3250.V
            )

        val anchors3250 =
            buildPossibleAnchors3250(
                hChains3250 = hChains3250,
                vChains3250 = vChains3250
            )

        val result3250 =
            Result3250(
                hEvidenceU83250 = hEvidenceU83250,
                vEvidenceU83250 = vEvidenceU83250,
                hMaskedU83250 = hMaskedU83250,
                vMaskedU83250 = vMaskedU83250,
                finalBinaryU83250 = finalBinaryU83250,
                hChains3250 = hChains3250,
                vChains3250 = vChains3250,
                anchors3250 = anchors3250
            )

        gray3250.release()
        claheGray3250.release()
        blurSmall3250.release()
        blurLarge3250.release()
        blurSmallF3250.release()
        blurLargeF3250.release()
        dog3250.release()
        gx3250.release()
        gy3250.release()
        absGx3250.release()
        absGy3250.release()
        hPenalty3250.release()
        vPenalty3250.release()
        hForce3250.release()
        vForce3250.release()
        grad3250.release()

        return result3250
    }

    fun runAuditFromBitmap3250(
        ctx3250: Context,
        stillBmp3250: Bitmap,
        roi3250: android.graphics.Rect,
        debugTag3250: String,
        hardVetoMaskU83250: ByteArray?,
        softVetoMaskU83250: ByteArray?
    ) {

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
                rgba3250.copyTo(
                    gray3250
                )

            else ->
                error(
                    "LEGACY_RIM_REPRO3250 channels inesperados=" +
                            rgba3250.channels()
                )
        }

        val grayU83250 =
            readU83250(
                gray3250
            )

        val result3250 =
            build3250(
                grayU83250 = grayU83250,
                w3250 = roi3250.width(),
                h3250 = roi3250.height(),
                hardVetoMaskU83250 = hardVetoMaskU83250,
                softVetoMaskU83250 = softVetoMaskU83250
            )

        fun saveU83250(
            dataU83250: ByteArray,
            name3250: String
        ) {

            val bmp3250 =
                u8ToBitmap3250(
                    dataU83250 = dataU83250,
                    w3250 = roi3250.width(),
                    h3250 = roi3250.height()
                )

            EdgeMapPolylineDebugRenderer3250
                .saveBitmapToGallery3250(
                    context = ctx3250,
                    bitmap = bmp3250,
                    name = name3250
                )

            bmp3250.recycle()
        }

        saveU83250(
            result3250.hEvidenceU83250,
            "LEGACY_REPRO_${debugTag3250}_H_EVIDENCE.png"
        )

        saveU83250(
            result3250.vEvidenceU83250,
            "LEGACY_REPRO_${debugTag3250}_V_EVIDENCE.png"
        )

        saveU83250(
            result3250.hMaskedU83250,
            "LEGACY_REPRO_${debugTag3250}_H_MASKED.png"
        )

        saveU83250(
            result3250.vMaskedU83250,
            "LEGACY_REPRO_${debugTag3250}_V_MASKED.png"
        )

        saveU83250(
            result3250.finalBinaryU83250,
            "LEGACY_REPRO_${debugTag3250}_BIN_FINAL.png"
        )

        val chainsBmp3250 =
            renderChains3250(
                grayU83250 = grayU83250,
                w3250 = roi3250.width(),
                h3250 = roi3250.height(),
                result3250 = result3250
            )

        EdgeMapPolylineDebugRenderer3250
            .saveBitmapToGallery3250(
                context = ctx3250,
                bitmap = chainsBmp3250,
                name = "LEGACY_REPRO_${debugTag3250}_CHAINS.png"
            )

        chainsBmp3250.recycle()

        Log.d(
            TAG,
            "LEGACY_RIM_REPRO3250[$debugTag3250] " +
                    "mode=HISTORICAL_CANNY_SUPPORT_75_78 " +
                    "binFinalNZ=${result3250.finalBinaryU83250.count { (it.toInt() and 0xFF) != 0 }} " +
                    "hChains=${result3250.hChains3250.size} " +
                    "vChains=${result3250.vChains3250.size} " +
                    "anchors=${result3250.anchors3250.size} " +
                    "ridgeMin=$RIDGE_MIN_SCORE_3250 " +
                    "maxGap=$MAX_PRIMARY_GAP_3250"
        )

        result3250.hChains3250
            .take(8)
            .forEach { chain3250 ->
                Log.d(
                    TAG,
                    "LEGACY_CHAIN3250[$debugTag3250] " +
                            "id=${chain3250.chainId3250} dir=H " +
                            "pts=${chain3250.points3250.size} " +
                            "span=${fmt13250(chain3250.primarySpanPx3250)} " +
                            "mean=${fmt13250(chain3250.meanScore3250)} " +
                            "smooth=${fmt13250(chain3250.smoothnessPx3250)} " +
                            "q=${fmt13250(chain3250.quality3250)}"
                )
            }

        result3250.vChains3250
            .take(8)
            .forEach { chain3250 ->
                Log.d(
                    TAG,
                    "LEGACY_CHAIN3250[$debugTag3250] " +
                            "id=${chain3250.chainId3250} dir=V " +
                            "pts=${chain3250.points3250.size} " +
                            "span=${fmt13250(chain3250.primarySpanPx3250)} " +
                            "mean=${fmt13250(chain3250.meanScore3250)} " +
                            "smooth=${fmt13250(chain3250.smoothnessPx3250)} " +
                            "q=${fmt13250(chain3250.quality3250)}"
                )
            }

        gray3250.release()
        rgba3250.release()
        roiBmp3250.recycle()
    }

    private fun extractDirectionalRidges3250(
        scoreU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        direction3250: Direction3250
    ): List<RidgeSample3250> {

        val out3250 =
            ArrayList<RidgeSample3250>()

        val primarySize3250 =
            if (direction3250 == Direction3250.H) {
                w3250
            } else {
                h3250
            }

        val secondarySize3250 =
            if (direction3250 == Direction3250.H) {
                h3250
            } else {
                w3250
            }

        fun scoreAt3250(
            primary3250: Int,
            secondary3250: Int
        ): Int {

            val x3250 =
                if (direction3250 == Direction3250.H) {
                    primary3250
                } else {
                    secondary3250
                }

            val y3250 =
                if (direction3250 == Direction3250.H) {
                    secondary3250
                } else {
                    primary3250
                }

            return scoreU83250[
                y3250 * w3250 + x3250
            ].toInt() and 0xFF
        }

        for (primary3250 in 0 until primarySize3250) {

            val slice3250 =
                ArrayList<RidgeSample3250>()

            for (secondary3250 in 1 until secondarySize3250 - 1) {

                val s3250 =
                    scoreAt3250(
                        primary3250,
                        secondary3250
                    )

                if (s3250 < RIDGE_MIN_SCORE_3250) {
                    continue
                }

                val before3250 =
                    scoreAt3250(
                        primary3250,
                        secondary3250 - 1
                    )

                val after3250 =
                    scoreAt3250(
                        primary3250,
                        secondary3250 + 1
                    )

                if (
                    s3250 < before3250 ||
                    s3250 < after3250
                ) {
                    continue
                }

                slice3250 +=
                    RidgeSample3250(
                        primary3250 = primary3250,
                        secondary3250 = secondary3250,
                        score3250 = s3250
                    )
            }

            slice3250
                .sortedWith(
                    compareByDescending<RidgeSample3250> {
                        it.score3250
                    }
                        .thenBy {
                            it.secondary3250
                        }
                )
                .take(MAX_RIDGES_PER_SLICE_3250)
                .forEach {
                    out3250 += it
                }
        }

        return out3250
    }

    private fun buildChains3250(
        ridges3250: List<RidgeSample3250>,
        direction3250: Direction3250
    ): List<Chain3250> {

        if (ridges3250.isEmpty()) {
            return emptyList()
        }

        val byPrimary3250 =
            ridges3250
                .groupBy {
                    it.primary3250
                }

        val mutableChains3250 =
            ArrayList<MutableChain3250>()

        var nextChainId3250 = 0

        val primaryKeys3250 =
            byPrimary3250.keys.sorted()

        for (primary3250 in primaryKeys3250) {

            val slice3250 =
                byPrimary3250[primary3250]
                    .orEmpty()
                    .sortedByDescending {
                        it.score3250
                    }

            val usedChainIds3250 =
                HashSet<Int>()

            for (candidate3250 in slice3250) {

                var bestChain3250: MutableChain3250? = null
                var bestCost3250 =
                    Float.POSITIVE_INFINITY

                for (chain3250 in mutableChains3250) {

                    if (chain3250.chainId3250 in usedChainIds3250) {
                        continue
                    }

                    val last3250 =
                        chain3250.samples3250.lastOrNull()
                            ?: continue

                    val gap3250 =
                        candidate3250.primary3250 -
                                last3250.primary3250

                    if (
                        gap3250 <= 0 ||
                        gap3250 > MAX_PRIMARY_GAP_3250
                    ) {
                        continue
                    }

                    val predictedSecondary3250 =
                        predictSecondary3250(
                            chain3250.samples3250,
                            gap3250
                        )

                    val delta3250 =
                        abs(
                            candidate3250.secondary3250.toFloat() -
                                    predictedSecondary3250
                        )

                    val allowed3250 =
                        MAX_SECONDARY_JUMP_BASE_3250 +
                                MAX_SECONDARY_JUMP_PER_GAP_3250 *
                                gap3250.toFloat()

                    if (delta3250 > allowed3250) {
                        continue
                    }

                    // Menor desviación geométrica gana.
                    // Score sólo rompe empates; no reemplaza continuidad.
                    val cost3250 =
                        delta3250 -
                                candidate3250.score3250.toFloat() * 0.002f

                    if (cost3250 < bestCost3250) {
                        bestCost3250 = cost3250
                        bestChain3250 = chain3250
                    }
                }

                if (bestChain3250 != null) {

                    bestChain3250.samples3250 +=
                        candidate3250

                    usedChainIds3250 +=
                        bestChain3250.chainId3250

                } else {

                    val newChain3250 =
                        MutableChain3250(
                            chainId3250 = nextChainId3250++,
                            direction3250 = direction3250
                        )

                    newChain3250.samples3250 +=
                        candidate3250

                    mutableChains3250 +=
                        newChain3250

                    usedChainIds3250 +=
                        newChain3250.chainId3250
                }
            }
        }

        return mutableChains3250
            .mapNotNull {
                finalizeChain3250(it)
            }
            .sortedWith(
                compareByDescending<Chain3250> {
                    it.quality3250
                }
                    .thenByDescending {
                        it.primarySpanPx3250
                    }
                    .thenByDescending {
                        it.meanScore3250
                    }
            )
    }

    private fun predictSecondary3250(
        samples3250: List<RidgeSample3250>,
        gap3250: Int
    ): Float {

        val last3250 =
            samples3250.last()

        if (samples3250.size < 2) {
            return last3250.secondary3250.toFloat()
        }

        val prev3250 =
            samples3250[
                samples3250.lastIndex - 1
            ]

        val dp3250 =
            last3250.primary3250 -
                    prev3250.primary3250

        if (dp3250 <= 0) {
            return last3250.secondary3250.toFloat()
        }

        val slope3250 =
            (
                    last3250.secondary3250 -
                            prev3250.secondary3250
                    ).toFloat() /
                    dp3250.toFloat()

        return last3250.secondary3250.toFloat() +
                slope3250 * gap3250.toFloat()
    }

    private fun finalizeChain3250(
        mutable3250: MutableChain3250
    ): Chain3250? {

        val samples3250 =
            mutable3250.samples3250

        if (samples3250.size < MIN_CHAIN_POINTS_3250) {
            return null
        }

        val primarySpan3250 =
            (
                    samples3250.last().primary3250 -
                            samples3250.first().primary3250
                    ).toFloat()

        if (primarySpan3250 < MIN_CHAIN_SPAN_3250) {
            return null
        }

        val meanScore3250 =
            samples3250
                .map {
                    it.score3250
                }
                .average()
                .toFloat()

        if (meanScore3250 < MIN_CHAIN_MEAN_SCORE_3250) {
            return null
        }

        val maxScore3250 =
            samples3250.maxOf {
                it.score3250
            }

        val points3250 =
            samples3250.map {
                val point3250 =
                    if (
                        mutable3250.direction3250 ==
                        Direction3250.H
                    ) {
                        PointF(
                            it.primary3250.toFloat(),
                            it.secondary3250.toFloat()
                        )
                    } else {
                        PointF(
                            it.secondary3250.toFloat(),
                            it.primary3250.toFloat()
                        )
                    }

                RidgePoint3250(
                    point3250 = point3250,
                    score3250 = it.score3250
                )
            }

        var arcLength3250 = 0f

        for (i3250 in 1 until points3250.size) {

            val a3250 =
                points3250[i3250 - 1].point3250

            val b3250 =
                points3250[i3250].point3250

            arcLength3250 +=
                hypot(
                    (b3250.x - a3250.x).toDouble(),
                    (b3250.y - a3250.y).toDouble()
                ).toFloat()
        }

        val smoothness3250 =
            chainSmoothness3250(
                samples3250
            )

        val lengthFactor3250 =
            min(
                1f,
                primarySpan3250 / 80f
            )

        val smoothFactor3250 =
            1f /
                    (
                            1f +
                                    smoothness3250 * 0.30f
                            )

        val quality3250 =
            meanScore3250 *
                    (
                            0.35f +
                                    0.65f * lengthFactor3250
                            ) *
                    smoothFactor3250

        return Chain3250(
            chainId3250 = mutable3250.chainId3250,
            direction3250 = mutable3250.direction3250,
            points3250 = points3250,
            meanScore3250 = meanScore3250,
            maxScore3250 = maxScore3250,
            primarySpanPx3250 = primarySpan3250,
            arcLengthPx3250 = arcLength3250,
            smoothnessPx3250 = smoothness3250,
            quality3250 = quality3250
        )
    }

    private fun chainSmoothness3250(
        samples3250: List<RidgeSample3250>
    ): Float {

        if (samples3250.size < 3) {
            return 0f
        }

        var sum3250 = 0f
        var n3250 = 0

        for (i3250 in 2 until samples3250.size) {

            val a3250 =
                samples3250[i3250 - 2]

            val b3250 =
                samples3250[i3250 - 1]

            val c3250 =
                samples3250[i3250]

            val d1Primary3250 =
                b3250.primary3250 -
                        a3250.primary3250

            val d2Primary3250 =
                c3250.primary3250 -
                        b3250.primary3250

            if (
                d1Primary3250 <= 0 ||
                d2Primary3250 <= 0
            ) {
                continue
            }

            val slope13250 =
                (
                        b3250.secondary3250 -
                                a3250.secondary3250
                        ).toFloat() /
                        d1Primary3250.toFloat()

            val slope23250 =
                (
                        c3250.secondary3250 -
                                b3250.secondary3250
                        ).toFloat() /
                        d2Primary3250.toFloat()

            sum3250 +=
                abs(
                    slope23250 -
                            slope13250
                )

            n3250++
        }

        return if (n3250 > 0) {
            sum3250 / n3250.toFloat()
        } else {
            0f
        }
    }

    private fun buildPossibleAnchors3250(
        hChains3250: List<Chain3250>,
        vChains3250: List<Chain3250>
    ): List<Anchor3250> {

        fun anchorsFrom3250(
            chains3250: List<Chain3250>
        ): List<Anchor3250> {

            return chains3250
                .take(MAX_ANCHORS_PER_DIRECTION_3250)
                .mapNotNull { chain3250 ->

                    val strongest3250 =
                        chain3250.points3250
                            .maxByOrNull {
                                it.score3250
                            }
                            ?: return@mapNotNull null

                    Anchor3250(
                        chainId3250 = chain3250.chainId3250,
                        direction3250 = chain3250.direction3250,
                        point3250 = strongest3250.point3250,
                        score3250 = strongest3250.score3250,
                        chainQuality3250 = chain3250.quality3250
                    )
                }
        }

        return anchorsFrom3250(hChains3250) +
                anchorsFrom3250(vChains3250)
    }

    private fun renderChains3250(
        grayU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        result3250: Result3250
    ): Bitmap {

        val base3250 =
            u8ToBitmap3250(
                dataU83250 = grayU83250,
                w3250 = w3250,
                h3250 = h3250
            )
                .copy(
                    Bitmap.Config.ARGB_8888,
                    true
                )

        val canvas3250 =
            Canvas(base3250)

        val hPaint3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(255, 140, 0)
                style = Paint.Style.STROKE
                strokeWidth = 2.0f
            }

        val vPaint3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.CYAN
                style = Paint.Style.STROKE
                strokeWidth = 2.0f
            }

        val anchorPaint3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.YELLOW
                style = Paint.Style.FILL
            }

        fun drawChains3250(
            chains3250: List<Chain3250>,
            paint3250: Paint
        ) {

            chains3250
                .take(MAX_CHAINS_TO_DRAW_PER_DIRECTION_3250)
                .forEach { chain3250 ->

                    val pts3250 =
                        chain3250.points3250

                    for (i3250 in 1 until pts3250.size) {

                        val a3250 =
                            pts3250[i3250 - 1].point3250

                        val b3250 =
                            pts3250[i3250].point3250

                        // Sólo se dibuja la relación observada que ya
                        // cumplió el máximo de gap local.
                        canvas3250.drawLine(
                            a3250.x,
                            a3250.y,
                            b3250.x,
                            b3250.y,
                            paint3250
                        )
                    }
                }
        }

        drawChains3250(
            result3250.hChains3250,
            hPaint3250
        )

        drawChains3250(
            result3250.vChains3250,
            vPaint3250
        )

        result3250.anchors3250
            .forEach { anchor3250 ->

                canvas3250.drawCircle(
                    anchor3250.point3250.x,
                    anchor3250.point3250.y,
                    3.5f,
                    anchorPaint3250
                )
            }

        return base3250
    }

    private fun applyAnatomyMasksToScore3250(
        scoreU83250: ByteArray,
        hardVetoMaskU83250: ByteArray?,
        softVetoMaskU83250: ByteArray?
    ) {

        if (hardVetoMaskU83250 != null) {
            require(
                hardVetoMaskU83250.size ==
                        scoreU83250.size
            )
        }

        if (softVetoMaskU83250 != null) {
            require(
                softVetoMaskU83250.size ==
                        scoreU83250.size
            )
        }

        for (i3250 in scoreU83250.indices) {

            val hardHit3250 =
                hardVetoMaskU83250 != null &&
                        (
                                hardVetoMaskU83250[i3250]
                                    .toInt() and 0xFF
                                ) != 0

            if (hardHit3250) {
                scoreU83250[i3250] = 0
                continue
            }

            val softHit3250 =
                softVetoMaskU83250 != null &&
                        (
                                softVetoMaskU83250[i3250]
                                    .toInt() and 0xFF
                                ) != 0

            val score3250 =
                scoreU83250[i3250].toInt() and 0xFF

            if (
                softHit3250 &&
                score3250 >= BINARY_WEAK_FLOOR_3250 &&
                score3250 < BINARY_STRONG_3250
            ) {
                scoreU83250[i3250] = 0
            }
        }
    }

    private fun buildHistoricalFinalBinary3250(
        hEvidenceU83250: ByteArray,
        vEvidenceU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        hardVetoMaskU83250: ByteArray?,
        softVetoMaskU83250: ByteArray?
    ): ByteArray {

        val n3250 =
            w3250 * h3250

        require(hEvidenceU83250.size == n3250)
        require(vEvidenceU83250.size == n3250)

        if (hardVetoMaskU83250 != null) {
            require(hardVetoMaskU83250.size == n3250)
        }

        if (softVetoMaskU83250 != null) {
            require(softVetoMaskU83250.size == n3250)
        }

        val scoreTrans3250 =
            Mat(h3250, w3250, CvType.CV_8UC1)

        val scoreDark3250 =
            Mat(h3250, w3250, CvType.CV_8UC1)

        val edgeTrans3250 = Mat()
        val edgeDark3250 = Mat()

        val transSupport3250 =
            Mat(h3250, w3250, CvType.CV_8UC1)

        val darkSupport3250 =
            Mat(h3250, w3250, CvType.CV_8UC1)

        val transOrSupport3250 = Mat()
        val halo3250 = Mat()
        val edgeDarkGated3250 = Mat()
        val edgeRawMat3250 = Mat()

        val kernel3250 =
            Imgproc.getStructuringElement(
                Imgproc.MORPH_ELLIPSE,
                Size(
                    3.0,
                    3.0
                )
            )

        return try {

            scoreTrans3250.put(
                0,
                0,
                hEvidenceU83250
            )

            scoreDark3250.put(
                0,
                0,
                vEvidenceU83250
            )

            Imgproc.Canny(
                scoreTrans3250,
                edgeTrans3250,
                50.0,
                100.0,
                3,
                true
            )

            Imgproc.Canny(
                scoreDark3250,
                edgeDark3250,
                92.0,
                180.0,
                3,
                true
            )

            val transThr3250 =
                percentileNonZeroU83250(
                    hEvidenceU83250,
                    75.0
                )

            val darkThr3250 =
                percentileNonZeroU83250(
                    vEvidenceU83250,
                    78.0
                )

            thresholdSupportU83250(
                srcU83250 = hEvidenceU83250,
                dst3250 = transSupport3250,
                threshold3250 = transThr3250
            )

            thresholdSupportU83250(
                srcU83250 = vEvidenceU83250,
                dst3250 = darkSupport3250,
                threshold3250 = darkThr3250
            )

            Core.bitwise_or(
                edgeTrans3250,
                transSupport3250,
                transOrSupport3250
            )

            Imgproc.dilate(
                transOrSupport3250,
                halo3250,
                kernel3250,
                org.opencv.core.Point(
                    -1.0,
                    -1.0
                ),
                2
            )

            Core.bitwise_and(
                edgeDark3250,
                halo3250,
                edgeDarkGated3250
            )

            Core.bitwise_and(
                edgeDarkGated3250,
                darkSupport3250,
                edgeDarkGated3250
            )

            Core.bitwise_or(
                edgeTrans3250,
                edgeDarkGated3250,
                edgeRawMat3250
            )

            val edgeRawU83250 =
                cleanBaseComponents3250(
                    srcU83250 = readU83250(edgeRawMat3250),
                    w3250 = w3250,
                    h3250 = h3250,
                    minArea3250 = 3,
                    minSpan3250 = 7
                )

            val combinedVetoU83250 =
                mergeBaseVetoMasks3250(
                    hardVetoU83250 = hardVetoMaskU83250,
                    softVetoU83250 = softVetoMaskU83250,
                    n3250 = n3250
                )

            val edgeFinalU83250 =
                cleanBaseComponents3250(
                    srcU83250 =
                        applyVeto3250(
                            srcU83250 = edgeRawU83250,
                            vetoU83250 = combinedVetoU83250,
                            zeroValue3250 = 0
                        ),
                    w3250 = w3250,
                    h3250 = h3250,
                    minArea3250 = 3,
                    minSpan3250 = 7
                )

            Log.d(
                TAG,
                "LEGACY_HIST_BIN3250 " +
                        "transThr=$transThr3250 " +
                        "darkThr=$darkThr3250 " +
                        "rawNZ=${edgeRawU83250.count { (it.toInt() and 0xFF) != 0 }} " +
                        "finalNZ=${edgeFinalU83250.count { (it.toInt() and 0xFF) != 0 }} " +
                        "mode=canny_50_100_92_180_p75_p78_halo3x3x2"
            )

            edgeFinalU83250

        } finally {

            listOf(
                scoreTrans3250,
                scoreDark3250,
                edgeTrans3250,
                edgeDark3250,
                transSupport3250,
                darkSupport3250,
                transOrSupport3250,
                halo3250,
                edgeDarkGated3250,
                edgeRawMat3250,
                kernel3250
            ).forEach {
                it.release()
            }
        }
    }

    private fun percentileNonZeroU83250(
        valuesU83250: ByteArray,
        percentile3250: Double
    ): Int {

        val hist3250 =
            IntArray(256)

        var total3250 = 0

        for (b3250 in valuesU83250) {

            val v3250 =
                b3250.toInt() and 0xFF

            if (v3250 == 0) {
                continue
            }

            hist3250[v3250]++
            total3250++
        }

        if (total3250 == 0) {
            return 256
        }

        val p3250 =
            percentile3250.coerceIn(
                0.0,
                100.0
            )

        val target3250 =
            kotlin.math.ceil(
                total3250 *
                        (p3250 / 100.0)
            )
                .toInt()
                .coerceIn(
                    1,
                    total3250
                )

        var acc3250 = 0

        for (v3250 in 1..255) {

            acc3250 +=
                hist3250[v3250]

            if (acc3250 >= target3250) {
                return v3250
            }
        }

        return 255
    }

    private fun thresholdSupportU83250(
        srcU83250: ByteArray,
        dst3250: Mat,
        threshold3250: Int
    ) {

        val out3250 =
            ByteArray(
                srcU83250.size
            )

        if (threshold3250 <= 255) {

            for (i3250 in srcU83250.indices) {

                if (
                    (srcU83250[i3250].toInt() and 0xFF) >=
                    threshold3250
                ) {
                    out3250[i3250] =
                        0xFF.toByte()
                }
            }
        }

        dst3250.put(
            0,
            0,
            out3250
        )
    }

    private fun mergeBaseVetoMasks3250(
        hardVetoU83250: ByteArray?,
        softVetoU83250: ByteArray?,
        n3250: Int
    ): ByteArray? {

        if (
            hardVetoU83250 == null &&
            softVetoU83250 == null
        ) {
            return null
        }

        if (hardVetoU83250 != null) {
            require(hardVetoU83250.size == n3250)
        }

        if (softVetoU83250 != null) {
            require(softVetoU83250.size == n3250)
        }

        val out3250 =
            ByteArray(n3250)

        for (i3250 in 0 until n3250) {

            val hard3250 =
                hardVetoU83250 != null &&
                        (hardVetoU83250[i3250].toInt() and 0xFF) != 0

            val soft3250 =
                softVetoU83250 != null &&
                        (softVetoU83250[i3250].toInt() and 0xFF) != 0

            if (
                hard3250 ||
                soft3250
            ) {
                out3250[i3250] =
                    0xFF.toByte()
            }
        }

        return out3250
    }

    private fun applyVeto3250(
        srcU83250: ByteArray,
        vetoU83250: ByteArray?,
        zeroValue3250: Int
    ): ByteArray {

        if (
            vetoU83250 == null ||
            vetoU83250.size < srcU83250.size
        ) {
            return srcU83250
        }

        val out3250 =
            srcU83250.copyOf()

        val z3250 =
            zeroValue3250
                .coerceIn(
                    0,
                    255
                )
                .toByte()

        for (i3250 in out3250.indices) {

            if (
                (vetoU83250[i3250].toInt() and 0xFF) != 0
            ) {
                out3250[i3250] =
                    z3250
            }
        }

        return out3250
    }

    private fun cleanBaseComponents3250(
        srcU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        minArea3250: Int,
        minSpan3250: Int
    ): ByteArray {

        val n3250 =
            w3250 * h3250

        require(srcU83250.size == n3250)

        val labels3250 =
            IntArray(n3250)

        val queue3250 =
            IntArray(n3250)

        val out3250 =
            ByteArray(n3250)

        var label3250 = 0

        for (start3250 in 0 until n3250) {

            if (
                (srcU83250[start3250].toInt() and 0xFF) == 0 ||
                labels3250[start3250] != 0
            ) {
                continue
            }

            label3250++

            var qHead3250 = 0
            var qTail3250 = 0

            queue3250[qTail3250++] =
                start3250

            labels3250[start3250] =
                label3250

            var area3250 = 0
            var minX3250 = w3250
            var maxX3250 = 0
            var minY3250 = h3250
            var maxY3250 = 0

            while (qHead3250 < qTail3250) {

                val i3250 =
                    queue3250[qHead3250++]

                area3250++

                val y3250 =
                    i3250 / w3250

                val x3250 =
                    i3250 -
                            y3250 * w3250

                if (x3250 < minX3250) {
                    minX3250 = x3250
                }

                if (x3250 > maxX3250) {
                    maxX3250 = x3250
                }

                if (y3250 < minY3250) {
                    minY3250 = y3250
                }

                if (y3250 > maxY3250) {
                    maxY3250 = y3250
                }

                for (dy3250 in -1..1) {

                    val yy3250 =
                        y3250 + dy3250

                    if (
                        yy3250 < 0 ||
                        yy3250 >= h3250
                    ) {
                        continue
                    }

                    for (dx3250 in -1..1) {

                        if (
                            dx3250 == 0 &&
                            dy3250 == 0
                        ) {
                            continue
                        }

                        val xx3250 =
                            x3250 + dx3250

                        if (
                            xx3250 < 0 ||
                            xx3250 >= w3250
                        ) {
                            continue
                        }

                        val j3250 =
                            yy3250 * w3250 +
                                    xx3250

                        if (labels3250[j3250] != 0) {
                            continue
                        }

                        if (
                            (srcU83250[j3250].toInt() and 0xFF) == 0
                        ) {
                            continue
                        }

                        labels3250[j3250] =
                            label3250

                        queue3250[qTail3250++] =
                            j3250
                    }
                }
            }

            val spanX3250 =
                maxX3250 -
                        minX3250 +
                        1

            val spanY3250 =
                maxY3250 -
                        minY3250 +
                        1

            val keep3250 =
                area3250 >= minArea3250 ||
                        max(
                            spanX3250,
                            spanY3250
                        ) >= minSpan3250

            if (keep3250) {

                for (q3250 in 0 until qTail3250) {

                    out3250[
                        queue3250[q3250]
                    ] =
                        0xFF.toByte()
                }
            }
        }

        return out3250
    }

    private fun buildLegacySupportScore3250(
        hEvidenceU83250: ByteArray,
        vEvidenceU83250: ByteArray
    ): ByteArray {

        require(hEvidenceU83250.size == vEvidenceU83250.size)

        val out3250 =
            ByteArray(hEvidenceU83250.size)

        for (i3250 in out3250.indices) {

            val h3250 =
                hEvidenceU83250[i3250].toInt() and 0xFF

            val v3250 =
                vEvidenceU83250[i3250].toInt() and 0xFF

            val weightedV3250 =
                (v3250.toFloat() * LEGACY_DARK_SUPPORT_WEIGHT_3250)
                    .toInt()
                    .coerceIn(0, 255)

            out3250[i3250] =
                if (h3250 >= weightedV3250) {
                    h3250.toByte()
                } else {
                    weightedV3250.toByte()
                }
        }

        return out3250
    }

    private fun buildFinalBinary3250(
        scoreU83250: ByteArray,
        gxF3250: FloatArray,
        gyF3250: FloatArray,
        w3250: Int,
        h3250: Int,
        hardVetoMaskU83250: ByteArray?,
        softVetoMaskU83250: ByteArray?
    ): ByteArray {

        val n3250 =
            w3250 * h3250

        require(scoreU83250.size == n3250)
        require(gxF3250.size == n3250)
        require(gyF3250.size == n3250)

        if (hardVetoMaskU83250 != null) {
            require(hardVetoMaskU83250.size == n3250)
        }

        if (softVetoMaskU83250 != null) {
            require(softVetoMaskU83250.size == n3250)
        }

        val nxMap3250 =
            FloatArray(n3250)

        val nyMap3250 =
            FloatArray(n3250)

        for (i3250 in 0 until n3250) {

            val gx3250 =
                gxF3250[i3250]

            val gy3250 =
                gyF3250[i3250]

            val mag3250 =
                hypot(
                    gx3250.toDouble(),
                    gy3250.toDouble()
                ).toFloat()

            if (mag3250 > 1e-6f) {
                nxMap3250[i3250] = gx3250 / mag3250
                nyMap3250[i3250] = gy3250 / mag3250
            }
        }

        val candidateMask3250 =
            ByteArray(n3250)

        val strongMask3250 =
            ByteArray(n3250)

        for (i3250 in 0 until n3250) {

            val hardHit3250 =
                hardVetoMaskU83250 != null &&
                        (hardVetoMaskU83250[i3250].toInt() and 0xFF) != 0

            if (hardHit3250) {
                continue
            }

            val score3250 =
                scoreU83250[i3250].toInt() and 0xFF

            val softHit3250 =
                softVetoMaskU83250 != null &&
                        (softVetoMaskU83250[i3250].toInt() and 0xFF) != 0

            val blockedBySoft3250 =
                softHit3250 &&
                        score3250 >= BINARY_WEAK_FLOOR_3250 &&
                        score3250 < BINARY_STRONG_3250

            if (
                score3250 >= BINARY_WEAK_FLOOR_3250 &&
                !blockedBySoft3250
            ) {
                candidateMask3250[i3250] = 1
            }

            if (score3250 >= BINARY_STRONG_3250) {
                strongMask3250[i3250] = 1
            }
        }

        val coherentMask3250 =
            ByteArray(n3250)

        val r3250 =
            BINARY_COHERENCE_RADIUS_3250

        for (y3250 in r3250 until h3250 - r3250) {

            for (x3250 in r3250 until w3250 - r3250) {

                val i3250 =
                    y3250 * w3250 + x3250

                if (candidateMask3250[i3250].toInt() == 0) {
                    continue
                }

                val nx3250 =
                    nxMap3250[i3250]

                val ny3250 =
                    nyMap3250[i3250]

                if (nx3250 == 0f && ny3250 == 0f) {
                    continue
                }

                val tx3250 =
                    -ny3250

                val ty3250 =
                    nx3250

                var goodNeighbors3250 = 0

                loopNeighbors@ for (dy3250 in -r3250..r3250) {

                    for (dx3250 in -r3250..r3250) {

                        if (dx3250 == 0 && dy3250 == 0) {
                            continue
                        }

                        val xx3250 =
                            x3250 + dx3250

                        val yy3250 =
                            y3250 + dy3250

                        val j3250 =
                            yy3250 * w3250 + xx3250

                        if (candidateMask3250[j3250].toInt() == 0) {
                            continue
                        }

                        val nx23250 =
                            nxMap3250[j3250]

                        val ny23250 =
                            nyMap3250[j3250]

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
                            BINARY_ORIENTATION_COS_35_3250
                        ) {
                            continue
                        }

                        val dxF3250 =
                            dx3250.toFloat()

                        val dyF3250 =
                            dy3250.toFloat()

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
                                BINARY_COHERENCE_MIN_NEIGHBORS_3250
                            ) {
                                coherentMask3250[i3250] = 1
                                break@loopNeighbors
                            }
                        }
                    }
                }
            }
        }

        for (i3250 in 0 until n3250) {
            if (strongMask3250[i3250].toInt() != 0) {
                coherentMask3250[i3250] = 1
            }
        }

        val reconstructedU83250 =
            ByteArray(n3250)

        val queue3250 =
            IntArray(n3250)

        var qHead3250 = 0
        var qTail3250 = 0

        for (i3250 in 0 until n3250) {

            if (strongMask3250[i3250].toInt() != 0) {

                reconstructedU83250[i3250] =
                    0xFF.toByte()

                queue3250[qTail3250++] =
                    i3250
            }
        }

        while (qHead3250 < qTail3250) {

            val i3250 =
                queue3250[qHead3250++]

            val x3250 =
                i3250 % w3250

            val y3250 =
                i3250 / w3250

            val nx3250 =
                nxMap3250[i3250]

            val ny3250 =
                nyMap3250[i3250]

            if (nx3250 == 0f && ny3250 == 0f) {
                continue
            }

            val tx3250 =
                -ny3250

            val ty3250 =
                nx3250

            for (dy3250 in -1..1) {

                for (dx3250 in -1..1) {

                    if (dx3250 == 0 && dy3250 == 0) {
                        continue
                    }

                    val xx3250 =
                        x3250 + dx3250

                    val yy3250 =
                        y3250 + dy3250

                    if (xx3250 <= 0 || xx3250 >= w3250 - 1) {
                        continue
                    }

                    if (yy3250 <= 0 || yy3250 >= h3250 - 1) {
                        continue
                    }

                    val j3250 =
                        yy3250 * w3250 + xx3250

                    val hardHit3250 =
                        hardVetoMaskU83250 != null &&
                                (hardVetoMaskU83250[j3250].toInt() and 0xFF) != 0

                    if (hardHit3250) {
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

                    val nx23250 =
                        nxMap3250[j3250]

                    val ny23250 =
                        nyMap3250[j3250]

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
                        BINARY_ORIENTATION_COS_35_3250
                    ) {
                        continue
                    }

                    val dxF3250 =
                        dx3250.toFloat()

                    val dyF3250 =
                        dy3250.toFloat()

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
                        BINARY_TANGENT_TO_NORMAL_MIN_RATIO_3250 *
                        across3250
                    ) {
                        continue
                    }

                    reconstructedU83250[j3250] =
                        0xFF.toByte()

                    queue3250[qTail3250++] =
                        j3250
                }
            }
        }

        if (hardVetoMaskU83250 != null) {

            for (i3250 in 0 until n3250) {

                if (
                    (hardVetoMaskU83250[i3250].toInt() and 0xFF) != 0
                ) {
                    reconstructedU83250[i3250] = 0
                }
            }
        }

        return reconstructedU83250
    }

    private fun u8ToBitmap3250(
        dataU83250: ByteArray,
        w3250: Int,
        h3250: Int
    ): Bitmap {

        require(
            dataU83250.size ==
                    w3250 * h3250
        )

        val pixels3250 =
            IntArray(
                dataU83250.size
            )

        for (i3250 in dataU83250.indices) {

            val v3250 =
                dataU83250[i3250]
                    .toInt() and 0xFF

            pixels3250[i3250] =
                Color.rgb(
                    v3250,
                    v3250,
                    v3250
                )
        }

        return Bitmap
            .createBitmap(
                w3250,
                h3250,
                Bitmap.Config.ARGB_8888
            )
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

    private fun readU83250(
        mat3250: Mat
    ): ByteArray {

        require(
            mat3250.type() ==
                    CvType.CV_8UC1
        )

        val out3250 =
            ByteArray(
                mat3250.rows() *
                        mat3250.cols()
            )

        mat3250.get(
            0,
            0,
            out3250
        )

        return out3250
    }

    private fun readF323250(
        mat3250: Mat
    ): FloatArray {

        require(
            mat3250.type() ==
                    CvType.CV_32FC1
        )

        val out3250 =
            FloatArray(
                mat3250.rows() *
                        mat3250.cols()
            )

        mat3250.get(
            0,
            0,
            out3250
        )

        return out3250
    }

    private fun normalizeByPercentileU83250(
        values3250: FloatArray,
        percentile3250: Double = 99.95
    ): ByteArray {

        if (values3250.isEmpty()) {
            return ByteArray(0)
        }

        val positives3250 =
            values3250
                .map {
                    if (it.isFinite() && it > 0f) {
                        it
                    } else {
                        0f
                    }
                }
                .sorted()

        val p3250 =
            if (positives3250.isNotEmpty()) {

                val idx3250 =
                    (
                            (positives3250.size - 1) *
                                    (percentile3250 / 100.0)
                            )
                        .toInt()
                        .coerceIn(
                            0,
                            positives3250.lastIndex
                        )

                positives3250[idx3250]
                    .coerceAtLeast(1e-6f)

            } else {
                1e-6f
            }

        val out3250 =
            ByteArray(values3250.size)

        for (i3250 in values3250.indices) {

            val v3250 =
                (
                        values3250[i3250] /
                                p3250
                        )
                    .coerceIn(
                        0f,
                        1f
                    )

            out3250[i3250] =
                (
                        v3250 *
                                255f
                        )
                    .toInt()
                    .coerceIn(
                        0,
                        255
                    )
                    .toByte()
        }

        return out3250
    }

    private fun blendScores3250(
        a3250: ByteArray,
        wa3250: Float,
        b3250: ByteArray,
        wb3250: Float,
        c3250: ByteArray? = null,
        wc3250: Float = 0f,
        d3250: ByteArray? = null,
        wd3250: Float = 0f
    ): ByteArray {

        require(a3250.size == b3250.size)

        if (c3250 != null) {
            require(c3250.size == a3250.size)
        }

        if (d3250 != null) {
            require(d3250.size == a3250.size)
        }

        val out3250 =
            ByteArray(a3250.size)

        for (i3250 in out3250.indices) {

            val av3250 =
                (a3250[i3250].toInt() and 0xFF).toFloat()

            val bv3250 =
                (b3250[i3250].toInt() and 0xFF).toFloat()

            val cv3250 =
                if (c3250 != null) {
                    (c3250[i3250].toInt() and 0xFF).toFloat()
                } else {
                    0f
                }

            val dv3250 =
                if (d3250 != null) {
                    (d3250[i3250].toInt() and 0xFF).toFloat()
                } else {
                    0f
                }

            val sum3250 =
                wa3250 * av3250 +
                        wb3250 * bv3250 +
                        wc3250 * cv3250 +
                        wd3250 * dv3250

            out3250[i3250] =
                sum3250
                    .toInt()
                    .coerceIn(
                        0,
                        255
                    )
                    .toByte()
        }

        return out3250
    }

    private fun fmt13250(
        value3250: Float
    ): String =
        String.format(
            java.util.Locale.US,
            "%.1f",
            value3250
        )
}
