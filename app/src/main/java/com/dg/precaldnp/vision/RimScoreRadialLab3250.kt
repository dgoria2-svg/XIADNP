package com.dg.precaldnp.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.util.Log
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object RimScoreRadialLab3250 {
    private const val TAG3250 = "RimScoreRadialLab3250"
    private const val TAN22_NUM3250 = 41
    private const val TAN22_DEN3250 = 100
    private const val TAN67_NUM3250 = 241
    private const val TAN67_DEN3250 = 100

    data class Input3250(
        val ctx3250: Context,
        val side3250: String,
        val roiW3250: Int,
        val roiH3250: Int,
        val grayRoiU83250: ByteArray,
        val pupilLocal3250: PointF?,
        val filSeedLocal3250: List<PointF>,
        val pxPerMmSeed3250: Float,
        val hardMaskU83250: ByteArray? = null,
        val softMaskU83250: ByteArray? = null,
        val detectorInputU83250: ByteArray? = null
    )

    data class Config3250(
        val k3250: Float = 0.48f,
        val percentile3250: Float = 0.955f,
        val topPercentile3250: Float = 0.970f,
        val bottomPercentile3250: Float = 0.930f,
        val lateralPercentile3250: Float = 0.940f,
        val cannyWeight3250: Float = 0.10f,
        val scoreWeight3250: Float = 0.90f,
        val dirRatio3250: Float = 1.40f,
        val minRunPx3250: Int = 10,
        val maxGapPx3250: Int = 4,
        val diagonalMax3250: Float = 0.55f,
        val softCleanMinNeighbors3250: Int = 2,
        val softCleanLooseMinNeighbors3250: Int = 1,
        val oldstyleKH3250: Float = 0.60f,
        val oldstyleKV3250: Float = 0.60f,
        val oldstylePercentile3250: Float = 0.99f,
        val oldstyleThrFrac3250: Float = 0.10f,
        val oldstyleThrMin3250: Int = 6,
        val oldstyleP95CapK3250: Float = 1.10f,
        val oldstyleBridgeGapPx3250: Int = 3,
        val maskMode3250: String = "hard_veto_soft_flatten",
        val radialStepDeg3250: Int = 2
    )

    data class DirectionFilterStats3250(
        val nzDirFilter3250: Int,
        val rejectedDiagonal3250: Int,
        val keptHorizontalTop3250: Int,
        val keptHorizontalBottom3250: Int,
        val keptVerticalNasal3250: Int,
        val keptVerticalTemporal3250: Int
    )

    data class DirectionRunsStats3250(
        val nzDirRuns3250: Int,
        val rejectedIsolated3250: Int,
        val keptHorizontalRuns3250: Int,
        val keptVerticalRuns3250: Int
    )

    data class OrthoFilterStats3250(
        val nzOrthoFilter3250: Int,
        val rejectedDiagonal3250: Int,
        val keptHorizontalTop3250: Int,
        val keptHorizontalBottom3250: Int,
        val keptVerticalNasal3250: Int,
        val keptVerticalTemporal3250: Int
    )

    data class OrthoSoftCleanStats3250(
        val nzOrthoSoftClean3250: Int,
        val removedLowNeighborhood3250: Int,
        val keptByNeighborhood3250: Int,
        val keptByMiniLine3250: Int,
        val keptTop3250: Int,
        val keptBottom3250: Int,
        val keptNasal3250: Int,
        val keptTemporal3250: Int
    )

    data class SumStats3250(
        val nzCurrent3250: Int,
        val nzScore3250: Int,
        val nzUnion3250: Int,
        val nzIntersection3250: Int,
        val nzCurrentOnly3250: Int,
        val nzScoreOnly3250: Int
    )

    data class OldstyleStats3250(
        val kh3250: Float,
        val kv3250: Float,
        val percentile3250: Float,
        val pScore3250: Int,
        val thrHigh3250: Int,
        val thrLow3250: Int,
        val scoreNz3250: Int,
        val nmsNz3250: Int,
        val strongCount3250: Int,
        val weakCount3250: Int,
        val hystNz3250: Int,
        val bridgedNz3250: Int,
        val bridgeGapPx3250: Int,
        val currentNz3250: Int,
        val intersectionNz3250: Int,
        val oldOnlyNz3250: Int,
        val currentOnlyNz3250: Int
    )

    data class CommonCompareResult3250(
        val commonU83250: ByteArray,
        val currentNZ3250: Int,
        val oldstyleHystNZ3250: Int,
        val commonNZ3250: Int,
        val currentOnlyNZ3250: Int,
        val oldstyleOnlyNZ3250: Int,
        val commonOverCurrentFrac3250: Float,
        val commonOverOldstyleFrac3250: Float
    )

    data class Result3250(
        val nzScoreOnly3250: Int,
        val nzScoreCannyMix3250: Int,
        val nzCurrentEdge3250: Int,
        val hitsTop3250: Int,
        val hitsBottom3250: Int,
        val hitsNasal3250: Int,
        val hitsTemporal3250: Int
    )

    fun run3250(
        input3250: Input3250,
        config3250: Config3250 = Config3250()
    ): Result3250? {
        val w3250 = input3250.roiW3250
        val h3250 = input3250.roiH3250
        val n3250 = w3250 * h3250
        if (w3250 <= 2 || h3250 <= 2 || input3250.grayRoiU83250.size < n3250) {
            Log.d(TAG3250, "RIM_SCORE_RADIAL_LAB3250[${input3250.side3250}] skipped=true reason=invalid_roi")
            return null
        }

        val grayMat3250 = Mat(h3250, w3250, CvType.CV_8UC1)
        grayMat3250.put(0, 0, input3250.grayRoiU83250)
        val blur3250 = Mat()
        Imgproc.GaussianBlur(grayMat3250, blur3250, Size(3.0, 3.0), 0.0)

        val gx163250 = Mat()
        val gy163250 = Mat()
        Imgproc.Scharr(blur3250, gx163250, CvType.CV_16S, 1, 0, 1.0, 0.0)
        Imgproc.Scharr(blur3250, gy163250, CvType.CV_16S, 0, 1, 1.0, 0.0)

        val absGxMat3250 = Mat()
        val absGyMat3250 = Mat()
        Core.convertScaleAbs(gx163250, absGxMat3250)
        Core.convertScaleAbs(gy163250, absGyMat3250)
        val absGx3250 = matToU83250(absGxMat3250)
        val absGy3250 = matToU83250(absGyMat3250)

        val hScore3250 = FloatArray(n3250)
        val vScore3250 = FloatArray(n3250)
        val sectorScore3250 = FloatArray(n3250)
        val sectorByIdx3250 = Array(n3250) { "outside" }
        val roiRef3250 = RoiReference3250.fromInput3250(input3250)

        for (i3250 in 0 until n3250) {
            val x3250 = i3250 % w3250
            val y3250 = i3250 / w3250
            val gx3250 = absGx3250[i3250].toInt() and 0xFF
            val gy3250 = absGy3250[i3250].toInt() and 0xFF
            val hS3250 = (gy3250.toFloat() - config3250.k3250 * gx3250.toFloat()).coerceAtLeast(0f)
            val vS3250 = (gx3250.toFloat() - config3250.k3250 * gy3250.toFloat()).coerceAtLeast(0f)
            hScore3250[i3250] = hS3250
            vScore3250[i3250] = vS3250
            val sector3250 = sectorForPixel3250(x3250.toFloat(), y3250.toFloat(), roiRef3250, input3250.side3250)
            sectorByIdx3250[i3250] = sector3250
            sectorScore3250[i3250] = when (sector3250) {
                "top", "bottom" -> hS3250
                "nasal", "temporal" -> vS3250
                else -> 0f
            }
        }

        val thrTop3250 = percentilePositiveInSector3250(hScore3250, sectorByIdx3250, "top", config3250.topPercentile3250)
        val thrBottom3250 = percentilePositiveInSector3250(hScore3250, sectorByIdx3250, "bottom", config3250.bottomPercentile3250)
        val thrNasal3250 = percentilePositiveInSector3250(vScore3250, sectorByIdx3250, "nasal", config3250.lateralPercentile3250)
        val thrTemporal3250 = percentilePositiveInSector3250(vScore3250, sectorByIdx3250, "temporal", config3250.lateralPercentile3250)
        val thrH3250 = min(thrTop3250, thrBottom3250)
        val thrV3250 = min(thrNasal3250, thrTemporal3250)
        val scoreOnly3250 = ByteArray(n3250)
        for (i3250 in 0 until n3250) {
            val sector3250 = sectorByIdx3250[i3250]
            val hit3250 = when (sector3250) {
                "top" -> hScore3250[i3250] >= thrTop3250
                "bottom" -> hScore3250[i3250] >= thrBottom3250
                "nasal" -> vScore3250[i3250] >= thrNasal3250
                "temporal" -> vScore3250[i3250] >= thrTemporal3250
                else -> false
            }
            if (hit3250) scoreOnly3250[i3250] = 255.toByte()
        }
        val dirFilter3250 = ByteArray(n3250)
        var rejectedDiagonal3250 = 0
        var keptHorizontalTop3250 = 0
        var keptHorizontalBottom3250 = 0
        var keptVerticalNasal3250 = 0
        var keptVerticalTemporal3250 = 0
        for (i3250 in 0 until n3250) {
            if ((scoreOnly3250[i3250].toInt() and 0xFF) == 0) continue
            val gx3250 = absGx3250[i3250].toInt() and 0xFF
            val gy3250 = absGy3250[i3250].toInt() and 0xFF
            val horizontalOk3250 = gy3250.toFloat() >= gx3250.toFloat() * config3250.dirRatio3250
            val verticalOk3250 = gx3250.toFloat() >= gy3250.toFloat() * config3250.dirRatio3250
            val keep3250 = when (sectorByIdx3250[i3250]) {
                "top" -> {
                    if (horizontalOk3250) keptHorizontalTop3250++
                    horizontalOk3250
                }
                "bottom" -> {
                    if (horizontalOk3250) keptHorizontalBottom3250++
                    horizontalOk3250
                }
                "nasal" -> {
                    if (verticalOk3250) keptVerticalNasal3250++
                    verticalOk3250
                }
                "temporal" -> {
                    if (verticalOk3250) keptVerticalTemporal3250++
                    verticalOk3250
                }
                else -> false
            }
            if (keep3250) {
                dirFilter3250[i3250] = 255.toByte()
            } else {
                rejectedDiagonal3250++
            }
        }
        val dirStats3250 = DirectionFilterStats3250(
            nzDirFilter3250 = countNz3250(dirFilter3250, n3250),
            rejectedDiagonal3250 = rejectedDiagonal3250,
            keptHorizontalTop3250 = keptHorizontalTop3250,
            keptHorizontalBottom3250 = keptHorizontalBottom3250,
            keptVerticalNasal3250 = keptVerticalNasal3250,
            keptVerticalTemporal3250 = keptVerticalTemporal3250
        )
        val (dirRuns3250, dirRunsStats3250) = buildDirRuns3250(
            dirFilter3250 = dirFilter3250,
            sectors3250 = sectorByIdx3250,
            w3250 = w3250,
            h3250 = h3250,
            minRunPx3250 = config3250.minRunPx3250,
            maxGapPx3250 = config3250.maxGapPx3250
        )

        val orthoHScore3250 = FloatArray(n3250)
        val orthoVScore3250 = FloatArray(n3250)
        val diagonality3250 = FloatArray(n3250)
        for (i3250 in 0 until n3250) {
            val gx3250 = absGx3250[i3250].toInt() and 0xFF
            val gy3250 = absGy3250[i3250].toInt() and 0xFF
            val maxG3250 = max(gx3250, gy3250).toFloat() + 1f
            val diag3250 = min(gx3250, gy3250).toFloat() / maxG3250
            diagonality3250[i3250] = diag3250
            val horizontalidad3250 = gy3250.toFloat() - gx3250.toFloat()
            val verticalidad3250 = gx3250.toFloat() - gy3250.toFloat()
            if (horizontalidad3250 > 0f && diag3250 < config3250.diagonalMax3250) {
                orthoHScore3250[i3250] = horizontalidad3250 * (1f - diag3250)
            }
            if (verticalidad3250 > 0f && diag3250 < config3250.diagonalMax3250) {
                orthoVScore3250[i3250] = verticalidad3250 * (1f - diag3250)
            }
        }
        val orthoTopThr3250 = percentilePositiveInSector3250(orthoHScore3250, sectorByIdx3250, "top", config3250.topPercentile3250)
        val orthoBottomThr3250 = percentilePositiveInSector3250(orthoHScore3250, sectorByIdx3250, "bottom", config3250.bottomPercentile3250)
        val orthoNasalThr3250 = percentilePositiveInSector3250(orthoVScore3250, sectorByIdx3250, "nasal", config3250.lateralPercentile3250)
        val orthoTemporalThr3250 = percentilePositiveInSector3250(orthoVScore3250, sectorByIdx3250, "temporal", config3250.lateralPercentile3250)
        val orthoFilter3250 = ByteArray(n3250)
        var orthoRejectedDiagonal3250 = 0
        var orthoKeptHorizontalTop3250 = 0
        var orthoKeptHorizontalBottom3250 = 0
        var orthoKeptVerticalNasal3250 = 0
        var orthoKeptVerticalTemporal3250 = 0
        for (i3250 in 0 until n3250) {
            val sector3250 = sectorByIdx3250[i3250]
            val scoreOnlyHit3250 = (scoreOnly3250[i3250].toInt() and 0xFF) != 0
            if (scoreOnlyHit3250 && diagonality3250[i3250] >= config3250.diagonalMax3250) {
                orthoRejectedDiagonal3250++
            }
            val keep3250 = when (sector3250) {
                "top" -> orthoHScore3250[i3250] >= orthoTopThr3250
                "bottom" -> orthoHScore3250[i3250] >= orthoBottomThr3250
                "nasal" -> orthoVScore3250[i3250] >= orthoNasalThr3250
                "temporal" -> orthoVScore3250[i3250] >= orthoTemporalThr3250
                else -> false
            }
            if (keep3250) {
                orthoFilter3250[i3250] = 255.toByte()
                when (sector3250) {
                    "top" -> orthoKeptHorizontalTop3250++
                    "bottom" -> orthoKeptHorizontalBottom3250++
                    "nasal" -> orthoKeptVerticalNasal3250++
                    "temporal" -> orthoKeptVerticalTemporal3250++
                }
            }
        }
        val orthoStats3250 = OrthoFilterStats3250(
            nzOrthoFilter3250 = countNz3250(orthoFilter3250, n3250),
            rejectedDiagonal3250 = orthoRejectedDiagonal3250,
            keptHorizontalTop3250 = orthoKeptHorizontalTop3250,
            keptHorizontalBottom3250 = orthoKeptHorizontalBottom3250,
            keptVerticalNasal3250 = orthoKeptVerticalNasal3250,
            keptVerticalTemporal3250 = orthoKeptVerticalTemporal3250
        )
        val (orthoSoftClean3250, orthoSoftCleanStats3250) = buildOrthoSoftClean3250(
            orthoFilter3250 = orthoFilter3250,
            sectors3250 = sectorByIdx3250,
            w3250 = w3250,
            h3250 = h3250,
            minNeighbors3250 = config3250.softCleanMinNeighbors3250,
            looseMinNeighbors3250 = config3250.softCleanLooseMinNeighbors3250
        )

        val canny3250 = Mat()
        Imgproc.Canny(blur3250, canny3250, 28.0, 82.0, 3, false)
        val cannyU83250 = matToU83250(canny3250)
        val scoreNorm3250 = normalizeScoreToU83250(sectorScore3250)
        val mixValues3250 = FloatArray(n3250)
        for (i3250 in 0 until n3250) {
            if (sectorByIdx3250[i3250] == "outside") {
                mixValues3250[i3250] = 0f
                continue
            }
            val score3250 = scoreNorm3250[i3250].toInt() and 0xFF
            val cannyHit3250 = if ((cannyU83250[i3250].toInt() and 0xFF) != 0) 255 else 0
            mixValues3250[i3250] =
                config3250.scoreWeight3250 * score3250.toFloat() +
                    config3250.cannyWeight3250 * cannyHit3250.toFloat()
        }
        val thrMix3250 = percentilePositive3250(mixValues3250, config3250.percentile3250)
        val scoreCannyMix3250 = ByteArray(n3250)
        for (i3250 in 0 until n3250) {
            if (mixValues3250[i3250] >= thrMix3250) scoreCannyMix3250[i3250] = 255.toByte()
        }

        val masked3250 = ByteArray(n3250)
        for (i3250 in 0 until n3250) {
            val hard3250 = maskOn3250(input3250.hardMaskU83250, i3250)
            val soft3250 = maskOn3250(input3250.softMaskU83250, i3250)
            if (hard3250) continue
            val sector3250 = sectorByIdx3250[i3250]
            val base3250 = if (sector3250 == "top" || sector3250 == "bottom") hScore3250[i3250] else vScore3250[i3250]
            val thr3250 = when (sector3250) {
                "top" -> thrTop3250
                "bottom" -> thrBottom3250
                "nasal" -> thrNasal3250
                "temporal" -> thrTemporal3250
                else -> Float.POSITIVE_INFINITY
            }
            val adjusted3250 = if (soft3250) base3250 * 0.35f else base3250
            if (adjusted3250 >= thr3250) masked3250[i3250] = 255.toByte()
        }

        val radial3250 = radialHits3250(
            input3250 = input3250,
            roiRef3250 = roiRef3250,
            hScore3250 = hScore3250,
            vScore3250 = vScore3250,
            thrH3250 = thrH3250,
            thrV3250 = thrV3250,
            config3250 = config3250
        )
        val oldstyle3250 = buildOldstyleNmsHyst3250(input3250, config3250)

        dumpAll3250(
            input3250 = input3250,
            config3250 = config3250,
            hScore3250 = hScore3250,
            vScore3250 = vScore3250,
            scoreOnly3250 = scoreOnly3250,
            dirFilter3250 = dirFilter3250,
            dirStats3250 = dirStats3250,
            dirRuns3250 = dirRuns3250,
            dirRunsStats3250 = dirRunsStats3250,
            orthoFilter3250 = orthoFilter3250,
            orthoStats3250 = orthoStats3250,
            orthoSoftClean3250 = orthoSoftClean3250,
            orthoSoftCleanStats3250 = orthoSoftCleanStats3250,
            scoreCannyMix3250 = scoreCannyMix3250,
            masked3250 = masked3250,
            radial3250 = radial3250,
            oldstyle3250 = oldstyle3250
        )

        val nzCurrent3250 = input3250.detectorInputU83250?.let { countNz3250(it, n3250) } ?: 0
        val result3250 = Result3250(
            nzScoreOnly3250 = countNz3250(scoreOnly3250, n3250),
            nzScoreCannyMix3250 = countNz3250(scoreCannyMix3250, n3250),
            nzCurrentEdge3250 = nzCurrent3250,
            hitsTop3250 = radial3250.hitsTop3250,
            hitsBottom3250 = radial3250.hitsBottom3250,
            hitsNasal3250 = radial3250.hitsNasal3250,
            hitsTemporal3250 = radial3250.hitsTemporal3250
        )

        Log.d(
            TAG3250,
            "RIM_SCORE_RADIAL_LAB3250[${input3250.side3250}] " +
                "k=${fmt33250(config3250.k3250)} thrH=${fmt13250(thrH3250)} thrV=${fmt13250(thrV3250)} " +
                "percentile=${fmt33250(config3250.percentile3250)} cannyWeight=${fmt33250(config3250.cannyWeight3250)} " +
                "scoreWeight=${fmt33250(config3250.scoreWeight3250)} maskMode=${config3250.maskMode3250} " +
                "thrTop=${fmt13250(thrTop3250)} thrBottom=${fmt13250(thrBottom3250)} " +
                "thrNasal=${fmt13250(thrNasal3250)} thrTemporal=${fmt13250(thrTemporal3250)} " +
                "nzScoreOnly=${result3250.nzScoreOnly3250} nzScoreCannyMix=${result3250.nzScoreCannyMix3250} " +
                "nzCurrentEdge=${result3250.nzCurrentEdge3250} hitsTop=${result3250.hitsTop3250} " +
                "hitsBottom=${result3250.hitsBottom3250} hitsNasal=${result3250.hitsNasal3250} hitsTemporal=${result3250.hitsTemporal3250}"
        )
        Log.d(
            TAG3250,
            "RIM_SCORE_DIR_FILTER_LAB3250[${input3250.side3250}] " +
                "dirRatio=${fmt33250(config3250.dirRatio3250)} nzScoreOnly=${result3250.nzScoreOnly3250} " +
                "nzDirFilter=${dirStats3250.nzDirFilter3250} rejectedDiagonal=${dirStats3250.rejectedDiagonal3250} " +
                "keptHorizontalTop=${dirStats3250.keptHorizontalTop3250} " +
                "keptHorizontalBottom=${dirStats3250.keptHorizontalBottom3250} " +
                "keptVerticalNasal=${dirStats3250.keptVerticalNasal3250} " +
                "keptVerticalTemporal=${dirStats3250.keptVerticalTemporal3250}"
        )
        Log.d(
            TAG3250,
            "RIM_SCORE_DIR_RUNS_LAB3250[${input3250.side3250}] " +
                "nzDirFilter=${dirStats3250.nzDirFilter3250} nzDirRuns=${dirRunsStats3250.nzDirRuns3250} " +
                "rejectedIsolated=${dirRunsStats3250.rejectedIsolated3250} " +
                "keptHorizontalRuns=${dirRunsStats3250.keptHorizontalRuns3250} " +
                "keptVerticalRuns=${dirRunsStats3250.keptVerticalRuns3250} " +
                "minRunPx=${config3250.minRunPx3250} maxGapPx=${config3250.maxGapPx3250}"
        )
        Log.d(
            TAG3250,
            "RIM_SCORE_ORTHO_FILTER_LAB3250[${input3250.side3250}] " +
                "diagonalMax=${fmt33250(config3250.diagonalMax3250)} nzScoreOnly=${result3250.nzScoreOnly3250} " +
                "nzDirFilter=${dirStats3250.nzDirFilter3250} nzOrthoFilter=${orthoStats3250.nzOrthoFilter3250} " +
                "rejectedDiagonal=${orthoStats3250.rejectedDiagonal3250} " +
                "keptHorizontalTop=${orthoStats3250.keptHorizontalTop3250} " +
                "keptHorizontalBottom=${orthoStats3250.keptHorizontalBottom3250} " +
                "keptVerticalNasal=${orthoStats3250.keptVerticalNasal3250} " +
                "keptVerticalTemporal=${orthoStats3250.keptVerticalTemporal3250}"
        )
        Log.d(
            TAG3250,
            "RIM_SCORE_ORTHO_SOFT_CLEAN_LAB3250[${input3250.side3250}] " +
                "nzDirFilter=${dirStats3250.nzDirFilter3250} nzDirRuns=${dirRunsStats3250.nzDirRuns3250} " +
                "nzOrthoFilter=${orthoStats3250.nzOrthoFilter3250} " +
                "nzOrthoSoftClean=${orthoSoftCleanStats3250.nzOrthoSoftClean3250} " +
                "removedLowNeighborhood=${orthoSoftCleanStats3250.removedLowNeighborhood3250} " +
                "keptByNeighborhood=${orthoSoftCleanStats3250.keptByNeighborhood3250} " +
                "keptByMiniLine=${orthoSoftCleanStats3250.keptByMiniLine3250} " +
                "keptTop=${orthoSoftCleanStats3250.keptTop3250} keptBottom=${orthoSoftCleanStats3250.keptBottom3250} " +
                "keptNasal=${orthoSoftCleanStats3250.keptNasal3250} keptTemporal=${orthoSoftCleanStats3250.keptTemporal3250} " +
                "minNeighbors=${config3250.softCleanMinNeighbors3250} looseMinNeighbors=${config3250.softCleanLooseMinNeighbors3250}"
        )
        Log.d(
            TAG3250,
            "RIM_OLDSTYLE_LAB3250[${input3250.side3250}] " +
                "K_H=${fmt33250(oldstyle3250.stats3250.kh3250)} K_V=${fmt33250(oldstyle3250.stats3250.kv3250)} " +
                "percentile=${fmt33250(oldstyle3250.stats3250.percentile3250)} pScore=${oldstyle3250.stats3250.pScore3250} " +
                "thrHigh=${oldstyle3250.stats3250.thrHigh3250} thrLow=${oldstyle3250.stats3250.thrLow3250} " +
                "scoreNZ=${oldstyle3250.stats3250.scoreNz3250} nmsNZ=${oldstyle3250.stats3250.nmsNz3250} " +
                "strongCount=${oldstyle3250.stats3250.strongCount3250} weakCount=${oldstyle3250.stats3250.weakCount3250} " +
                "hystNZ=${oldstyle3250.stats3250.hystNz3250} bridgedNZ=${oldstyle3250.stats3250.bridgedNz3250} " +
                "bridgeGapPx=${oldstyle3250.stats3250.bridgeGapPx3250} currentNZ=${oldstyle3250.stats3250.currentNz3250} " +
                "intersectionNZ=${oldstyle3250.stats3250.intersectionNz3250} oldOnlyNZ=${oldstyle3250.stats3250.oldOnlyNz3250} " +
                "currentOnlyNZ=${oldstyle3250.stats3250.currentOnlyNz3250}"
        )

        listOf(grayMat3250, blur3250, gx163250, gy163250, absGxMat3250, absGyMat3250, canny3250).forEach { it.release() }
        return result3250
    }

    fun buildOldstyleCommonCompare3250(
        input3250: Input3250,
        config3250: Config3250 = Config3250()
    ): CommonCompareResult3250 {
        val n3250 = input3250.roiW3250 * input3250.roiH3250
        val current3250 = input3250.detectorInputU83250
        val oldstyle3250 = buildOldstyleNmsHyst3250(input3250, config3250)
        val common3250 = ByteArray(n3250)
        var currentNZ3250 = 0
        var oldstyleNZ3250 = 0
        var commonNZ3250 = 0
        var currentOnlyNZ3250 = 0
        var oldstyleOnlyNZ3250 = 0
        for (i3250 in 0 until n3250) {
            val cur3250 = current3250 != null && on3250(current3250, i3250)
            val old3250 = on3250(oldstyle3250.hysteresisU83250, i3250)
            if (cur3250) currentNZ3250++
            if (old3250) oldstyleNZ3250++
            when {
                cur3250 && old3250 -> {
                    common3250[i3250] = 255.toByte()
                    commonNZ3250++
                }
                cur3250 -> currentOnlyNZ3250++
                old3250 -> oldstyleOnlyNZ3250++
            }
        }
        return CommonCompareResult3250(
            commonU83250 = common3250,
            currentNZ3250 = currentNZ3250,
            oldstyleHystNZ3250 = oldstyleNZ3250,
            commonNZ3250 = commonNZ3250,
            currentOnlyNZ3250 = currentOnlyNZ3250,
            oldstyleOnlyNZ3250 = oldstyleOnlyNZ3250,
            commonOverCurrentFrac3250 = commonNZ3250.toFloat() / currentNZ3250.toFloat().coerceAtLeast(1f),
            commonOverOldstyleFrac3250 = commonNZ3250.toFloat() / oldstyleNZ3250.toFloat().coerceAtLeast(1f)
        )
    }

    private data class RadialHit3250(
        val angleDeg3250: Float,
        val sector3250: String,
        val expected3250: PointF,
        val hit3250: PointF?
    )

    private data class RadialResult3250(
        val rays3250: List<RadialHit3250>,
        val hitsTop3250: Int,
        val hitsBottom3250: Int,
        val hitsNasal3250: Int,
        val hitsTemporal3250: Int
    )

    private data class OldstyleResult3250(
        val scoreU83250: ByteArray,
        val nmsU83250: ByteArray,
        val hysteresisU83250: ByteArray,
        val bridgedU83250: ByteArray,
        val stats3250: OldstyleStats3250
    )

    private fun buildOldstyleNmsHyst3250(
        input3250: Input3250,
        config3250: Config3250
    ): OldstyleResult3250 {
        val w3250 = input3250.roiW3250
        val h3250 = input3250.roiH3250
        val n3250 = w3250 * h3250
        val score3250 = IntArray(n3250)
        val scoreFloat3250 = FloatArray(n3250)
        val dir3250 = ByteArray(n3250)
        var maxScore3250 = 0
        var scoreNz3250 = 0

        fun pix3250(idx3250: Int): Int =
            if (idx3250 in input3250.grayRoiU83250.indices) input3250.grayRoiU83250[idx3250].toInt() and 0xFF else 0

        for (y3250 in 1 until h3250 - 1) {
            val off3250 = y3250 * w3250
            val offUp3250 = (y3250 - 1) * w3250
            val offDn3250 = (y3250 + 1) * w3250
            for (x3250 in 1 until w3250 - 1) {
                val i3250 = off3250 + x3250
                val p003250 = pix3250(offUp3250 + x3250 - 1)
                val p013250 = pix3250(offUp3250 + x3250)
                val p023250 = pix3250(offUp3250 + x3250 + 1)
                val p103250 = pix3250(off3250 + x3250 - 1)
                val p123250 = pix3250(off3250 + x3250 + 1)
                val p203250 = pix3250(offDn3250 + x3250 - 1)
                val p213250 = pix3250(offDn3250 + x3250)
                val p223250 = pix3250(offDn3250 + x3250 + 1)

                val gx3250 = 3 * (p023250 - p003250) + 10 * (p123250 - p103250) + 3 * (p223250 - p203250)
                val gy3250 = 3 * (p203250 - p003250) + 10 * (p213250 - p013250) + 3 * (p223250 - p023250)
                val ax3250 = abs(gx3250)
                val ay3250 = abs(gy3250)
                val hScore3250 = ay3250.toFloat() - config3250.oldstyleKH3250 * ax3250.toFloat()
                val vScore3250 = ax3250.toFloat() - config3250.oldstyleKV3250 * ay3250.toFloat()
                val s3250 = max(0f, max(hScore3250, vScore3250)).roundToInt()
                if (s3250 <= 0) continue
                score3250[i3250] = s3250
                scoreFloat3250[i3250] = s3250.toFloat()
                dir3250[i3250] = quantizeDir3250(gx3250, gy3250, ax3250, ay3250).toByte()
                scoreNz3250++
                if (s3250 > maxScore3250) maxScore3250 = s3250
            }
        }

        val scoreU83250 = normalizeScoreToU83250(scoreFloat3250)
        if (scoreNz3250 <= 0 || maxScore3250 <= 0) {
            val empty3250 = ByteArray(n3250)
            val currentNz3250 = input3250.detectorInputU83250?.let { countNz3250(it, n3250) } ?: 0
            return OldstyleResult3250(
                scoreU83250,
                empty3250,
                empty3250,
                empty3250,
                OldstyleStats3250(
                    kh3250 = config3250.oldstyleKH3250,
                    kv3250 = config3250.oldstyleKV3250,
                    percentile3250 = config3250.oldstylePercentile3250,
                    pScore3250 = 0,
                    thrHigh3250 = 0,
                    thrLow3250 = 0,
                    scoreNz3250 = 0,
                    nmsNz3250 = 0,
                    strongCount3250 = 0,
                    weakCount3250 = 0,
                    hystNz3250 = 0,
                    bridgedNz3250 = 0,
                    bridgeGapPx3250 = config3250.oldstyleBridgeGapPx3250,
                    currentNz3250 = currentNz3250,
                    intersectionNz3250 = 0,
                    oldOnlyNz3250 = 0,
                    currentOnlyNz3250 = currentNz3250
                )
            )
        }

        val pScore3250 = percentilePositiveInt3250(score3250, config3250.oldstylePercentile3250)
        val thrBase3250 = max(config3250.oldstyleThrMin3250, (config3250.oldstyleThrFrac3250 * maxScore3250.toFloat()).toInt())
        val thrCap3250 = max(config3250.oldstyleThrMin3250, (config3250.oldstyleP95CapK3250 * pScore3250.toFloat()).toInt())
        val thrHigh3250 = min(thrBase3250, thrCap3250).coerceAtLeast(config3250.oldstyleThrMin3250)
        val thrLow3250 = max(config3250.oldstyleThrMin3250, (thrHigh3250 * 0.80f).toInt())

        val classMap3250 = ByteArray(n3250)
        val nmsU83250 = ByteArray(n3250)
        var strongCount3250 = 0
        var weakCount3250 = 0
        for (y3250 in 1 until h3250 - 1) {
            val off3250 = y3250 * w3250
            for (x3250 in 1 until w3250 - 1) {
                val i3250 = off3250 + x3250
                val s3250 = score3250[i3250]
                if (s3250 < thrLow3250) continue
                val d3250 = dir3250[i3250].toInt() and 0xFF
                val neighbors3250 = nmsNeighbors3250(i3250, w3250, d3250)
                val s13250 = score3250.getOrElse(neighbors3250.first) { 0 }
                val s23250 = score3250.getOrElse(neighbors3250.second) { 0 }
                if (s3250 < s13250 || s3250 < s23250) continue
                nmsU83250[i3250] = 255.toByte()
                if (s3250 >= thrHigh3250) {
                    classMap3250[i3250] = 2
                    strongCount3250++
                } else {
                    classMap3250[i3250] = 1
                    weakCount3250++
                }
            }
        }

        val hystU83250 = ByteArray(n3250)
        val q3250 = IntArray(max(1, strongCount3250 + weakCount3250))
        var qh3250 = 0
        var qt3250 = 0
        for (i3250 in 0 until n3250) {
            if (classMap3250[i3250].toInt() == 2) {
                hystU83250[i3250] = 255.toByte()
                q3250[qt3250++] = i3250
            }
        }
        while (qh3250 < qt3250) {
            val i3250 = q3250[qh3250++]
            val x3250 = i3250 % w3250
            val y3250 = i3250 / w3250
            for (dy3250 in -1..1) {
                for (dx3250 in -1..1) {
                    if (dx3250 == 0 && dy3250 == 0) continue
                    val xx3250 = x3250 + dx3250
                    val yy3250 = y3250 + dy3250
                    if (xx3250 <= 0 || xx3250 >= w3250 - 1 || yy3250 <= 0 || yy3250 >= h3250 - 1) continue
                    val j3250 = yy3250 * w3250 + xx3250
                    if (classMap3250[j3250].toInt() == 1) {
                        classMap3250[j3250] = 2
                        hystU83250[j3250] = 255.toByte()
                        q3250[qt3250++] = j3250
                    }
                }
            }
        }

        val bridgedU83250 = bridgeHorizontalGaps3250(
            edges3250 = hystU83250,
            dir3250 = dir3250,
            w3250 = w3250,
            h3250 = h3250,
            maxGapPx3250 = config3250.oldstyleBridgeGapPx3250
        )
        val sumStats3250 = sumStats3250(input3250.detectorInputU83250, bridgedU83250, n3250)
        return OldstyleResult3250(
            scoreU83250 = scoreU83250,
            nmsU83250 = nmsU83250,
            hysteresisU83250 = hystU83250,
            bridgedU83250 = bridgedU83250,
            stats3250 = OldstyleStats3250(
                kh3250 = config3250.oldstyleKH3250,
                kv3250 = config3250.oldstyleKV3250,
                percentile3250 = config3250.oldstylePercentile3250,
                pScore3250 = pScore3250,
                thrHigh3250 = thrHigh3250,
                thrLow3250 = thrLow3250,
                scoreNz3250 = scoreNz3250,
                nmsNz3250 = countNz3250(nmsU83250, n3250),
                strongCount3250 = strongCount3250,
                weakCount3250 = weakCount3250,
                hystNz3250 = countNz3250(hystU83250, n3250),
                bridgedNz3250 = countNz3250(bridgedU83250, n3250),
                bridgeGapPx3250 = config3250.oldstyleBridgeGapPx3250,
                currentNz3250 = sumStats3250.nzCurrent3250,
                intersectionNz3250 = sumStats3250.nzIntersection3250,
                oldOnlyNz3250 = sumStats3250.nzScoreOnly3250,
                currentOnlyNz3250 = sumStats3250.nzCurrentOnly3250
            )
        )
    }

    private fun buildDirRuns3250(
        dirFilter3250: ByteArray,
        sectors3250: Array<String>,
        w3250: Int,
        h3250: Int,
        minRunPx3250: Int,
        maxGapPx3250: Int
    ): Pair<ByteArray, DirectionRunsStats3250> {
        val out3250 = ByteArray(w3250 * h3250)
        val keptOriginal3250 = BooleanArray(w3250 * h3250)
        var keptHorizontalRuns3250 = 0
        var keptVerticalRuns3250 = 0
        val minHitCount3250 = max(2, minRunPx3250 / 2)

        fun isOn3250(idx3250: Int): Boolean =
            idx3250 in dirFilter3250.indices && ((dirFilter3250[idx3250].toInt() and 0xFF) != 0)

        fun keepHorizontal3250(y3250: Int, startX3250: Int, endX3250: Int, hitXs3250: List<Int>) {
            keptHorizontalRuns3250++
            for (x3250 in startX3250..endX3250) {
                out3250[y3250 * w3250 + x3250] = 255.toByte()
            }
            hitXs3250.forEach { x3250 ->
                keptOriginal3250[y3250 * w3250 + x3250] = true
            }
        }

        fun keepVertical3250(x3250: Int, startY3250: Int, endY3250: Int, hitYs3250: List<Int>) {
            keptVerticalRuns3250++
            for (y3250 in startY3250..endY3250) {
                out3250[y3250 * w3250 + x3250] = 255.toByte()
            }
            hitYs3250.forEach { y3250 ->
                keptOriginal3250[y3250 * w3250 + x3250] = true
            }
        }

        for (y3250 in 0 until h3250) {
            var runStart3250 = -1
            var lastHit3250 = -1
            var gap3250 = 0
            val hitXs3250 = ArrayList<Int>()
            for (x3250 in 0 until w3250) {
                val idx3250 = y3250 * w3250 + x3250
                val sector3250 = sectors3250.getOrNull(idx3250)
                val hit3250 = isOn3250(idx3250) && (sector3250 == "top" || sector3250 == "bottom")
                if (hit3250) {
                    if (runStart3250 < 0) runStart3250 = x3250
                    lastHit3250 = x3250
                    gap3250 = 0
                    hitXs3250 += x3250
                } else if (runStart3250 >= 0) {
                    gap3250++
                    if (gap3250 > maxGapPx3250) {
                        if (lastHit3250 - runStart3250 + 1 >= minRunPx3250 && hitXs3250.size >= minHitCount3250) {
                            keepHorizontal3250(y3250, runStart3250, lastHit3250, hitXs3250)
                        }
                        runStart3250 = -1
                        lastHit3250 = -1
                        gap3250 = 0
                        hitXs3250.clear()
                    }
                }
            }
            if (runStart3250 >= 0 && lastHit3250 - runStart3250 + 1 >= minRunPx3250 && hitXs3250.size >= minHitCount3250) {
                keepHorizontal3250(y3250, runStart3250, lastHit3250, hitXs3250)
            }
        }

        for (x3250 in 0 until w3250) {
            var runStart3250 = -1
            var lastHit3250 = -1
            var gap3250 = 0
            val hitYs3250 = ArrayList<Int>()
            for (y3250 in 0 until h3250) {
                val idx3250 = y3250 * w3250 + x3250
                val sector3250 = sectors3250.getOrNull(idx3250)
                val hit3250 = isOn3250(idx3250) && (sector3250 == "nasal" || sector3250 == "temporal")
                if (hit3250) {
                    if (runStart3250 < 0) runStart3250 = y3250
                    lastHit3250 = y3250
                    gap3250 = 0
                    hitYs3250 += y3250
                } else if (runStart3250 >= 0) {
                    gap3250++
                    if (gap3250 > maxGapPx3250) {
                        if (lastHit3250 - runStart3250 + 1 >= minRunPx3250 && hitYs3250.size >= minHitCount3250) {
                            keepVertical3250(x3250, runStart3250, lastHit3250, hitYs3250)
                        }
                        runStart3250 = -1
                        lastHit3250 = -1
                        gap3250 = 0
                        hitYs3250.clear()
                    }
                }
            }
            if (runStart3250 >= 0 && lastHit3250 - runStart3250 + 1 >= minRunPx3250 && hitYs3250.size >= minHitCount3250) {
                keepVertical3250(x3250, runStart3250, lastHit3250, hitYs3250)
            }
        }

        var keptOriginalCount3250 = 0
        for (i3250 in keptOriginal3250.indices) {
            if (keptOriginal3250[i3250]) keptOriginalCount3250++
        }
        val nzDirFilter3250 = countNz3250(dirFilter3250, w3250 * h3250)
        val stats3250 = DirectionRunsStats3250(
            nzDirRuns3250 = countNz3250(out3250, w3250 * h3250),
            rejectedIsolated3250 = (nzDirFilter3250 - keptOriginalCount3250).coerceAtLeast(0),
            keptHorizontalRuns3250 = keptHorizontalRuns3250,
            keptVerticalRuns3250 = keptVerticalRuns3250
        )
        return out3250 to stats3250
    }

    private fun percentilePositiveInt3250(values3250: IntArray, q3250: Float): Int {
        val clean3250 = ArrayList<Int>()
        for (v3250 in values3250) {
            if (v3250 > 0) clean3250 += v3250
        }
        if (clean3250.isEmpty()) return 0
        clean3250.sort()
        val idx3250 = (q3250.coerceIn(0f, 1f) * (clean3250.size - 1)).roundToInt().coerceIn(0, clean3250.size - 1)
        return clean3250[idx3250]
    }

    private fun quantizeDir3250(gx3250: Int, gy3250: Int, ax3250: Int, ay3250: Int): Int {
        if (ax3250 == 0 && ay3250 == 0) return 0
        if (ay3250 * TAN22_DEN3250 <= ax3250 * TAN22_NUM3250) return 0
        if (ay3250 * TAN67_DEN3250 >= ax3250 * TAN67_NUM3250) return 2
        return if ((gx3250 xor gy3250) >= 0) 1 else 3
    }

    private fun nmsNeighbors3250(i3250: Int, w3250: Int, dir3250: Int): Pair<Int, Int> =
        when (dir3250) {
            0 -> (i3250 - 1) to (i3250 + 1)
            2 -> (i3250 - w3250) to (i3250 + w3250)
            1 -> (i3250 - w3250 - 1) to (i3250 + w3250 + 1)
            else -> (i3250 - w3250 + 1) to (i3250 + w3250 - 1)
        }

    private fun isHorizontalEdgeSeed3250(edges3250: ByteArray, dir3250: ByteArray, idx3250: Int): Boolean {
        if (idx3250 !in edges3250.indices || idx3250 !in dir3250.indices) return false
        if ((edges3250[idx3250].toInt() and 0xFF) == 0) return false
        return (dir3250[idx3250].toInt() and 0xFF) == 2
    }

    private fun bridgeHorizontalGaps3250(
        edges3250: ByteArray,
        dir3250: ByteArray,
        w3250: Int,
        h3250: Int,
        maxGapPx3250: Int
    ): ByteArray {
        if (edges3250.size != w3250 * h3250 || dir3250.size != w3250 * h3250 || w3250 <= 2 || h3250 <= 2) return edges3250
        if (maxGapPx3250 <= 0) return edges3250
        val out3250 = edges3250.copyOf()
        for (y3250 in 1 until h3250 - 1) {
            var x3250 = 1
            while (x3250 < w3250 - 1) {
                val i03250 = y3250 * w3250 + x3250
                if (!isHorizontalEdgeSeed3250(edges3250, dir3250, i03250)) {
                    x3250++
                    continue
                }
                var bridged3250 = false
                val xMax3250 = min(w3250 - 2, x3250 + maxGapPx3250 + 1)
                var xr3250 = x3250 + 2
                while (xr3250 <= xMax3250) {
                    val ir3250 = y3250 * w3250 + xr3250
                    if (isHorizontalEdgeSeed3250(edges3250, dir3250, ir3250)) {
                        for (xx3250 in x3250 + 1 until xr3250) {
                            out3250[y3250 * w3250 + xx3250] = 255.toByte()
                        }
                        x3250 = xr3250
                        bridged3250 = true
                        break
                    }
                    xr3250++
                }
                if (!bridged3250) x3250++
            }
        }
        return out3250
    }

    private fun buildOrthoSoftClean3250(
        orthoFilter3250: ByteArray,
        sectors3250: Array<String>,
        w3250: Int,
        h3250: Int,
        minNeighbors3250: Int,
        looseMinNeighbors3250: Int
    ): Pair<ByteArray, OrthoSoftCleanStats3250> {
        val out3250 = ByteArray(w3250 * h3250)
        var removedLowNeighborhood3250 = 0
        var keptByNeighborhood3250 = 0
        var keptByMiniLine3250 = 0
        var keptTop3250 = 0
        var keptBottom3250 = 0
        var keptNasal3250 = 0
        var keptTemporal3250 = 0

        fun isOn3250(x3250: Int, y3250: Int): Boolean {
            if (x3250 !in 0 until w3250 || y3250 !in 0 until h3250) return false
            val idx3250 = y3250 * w3250 + x3250
            return idx3250 in orthoFilter3250.indices && ((orthoFilter3250[idx3250].toInt() and 0xFF) != 0)
        }

        fun sameSectorOn3250(x3250: Int, y3250: Int, sector3250: String): Boolean {
            if (x3250 !in 0 until w3250 || y3250 !in 0 until h3250) return false
            val idx3250 = y3250 * w3250 + x3250
            return sectors3250.getOrNull(idx3250) == sector3250 && isOn3250(x3250, y3250)
        }

        fun neighborhoodCount3250(x3250: Int, y3250: Int, sector3250: String): Int {
            val horizontal3250 = sector3250 == "top" || sector3250 == "bottom"
            val rx3250 = if (horizontal3250) 2 else 1
            val ry3250 = if (horizontal3250) 1 else 2
            var count3250 = 0
            for (yy3250 in y3250 - ry3250..y3250 + ry3250) {
                for (xx3250 in x3250 - rx3250..x3250 + rx3250) {
                    if (xx3250 == x3250 && yy3250 == y3250) continue
                    if (sameSectorOn3250(xx3250, yy3250, sector3250)) count3250++
                }
            }
            return count3250
        }

        fun hasMiniLine3250(x3250: Int, y3250: Int, sector3250: String): Boolean =
            when (sector3250) {
                "top", "bottom" -> {
                    val center3250 = sameSectorOn3250(x3250, y3250, sector3250)
                    val left3250 = sameSectorOn3250(x3250 - 1, y3250, sector3250)
                    val right3250 = sameSectorOn3250(x3250 + 1, y3250, sector3250)
                    center3250 && left3250 && right3250
                }
                "nasal", "temporal" -> {
                    val center3250 = sameSectorOn3250(x3250, y3250, sector3250)
                    val up3250 = sameSectorOn3250(x3250, y3250 - 1, sector3250)
                    val down3250 = sameSectorOn3250(x3250, y3250 + 1, sector3250)
                    center3250 && up3250 && down3250
                }
                else -> false
            }

        for (y3250 in 0 until h3250) {
            for (x3250 in 0 until w3250) {
                val idx3250 = y3250 * w3250 + x3250
                if (!isOn3250(x3250, y3250)) continue
                val sector3250 = sectors3250.getOrNull(idx3250) ?: "outside"
                if (sector3250 == "outside") {
                    removedLowNeighborhood3250++
                    continue
                }
                val miniLine3250 = hasMiniLine3250(x3250, y3250, sector3250)
                val minNeeded3250 = if (sector3250 == "bottom" || sector3250 == "nasal" || sector3250 == "temporal") {
                    looseMinNeighbors3250
                } else {
                    minNeighbors3250
                }.coerceAtLeast(0)
                val neighbors3250 = neighborhoodCount3250(x3250, y3250, sector3250)
                val keep3250 = miniLine3250 || neighbors3250 >= minNeeded3250
                if (keep3250) {
                    out3250[idx3250] = 255.toByte()
                    if (miniLine3250) keptByMiniLine3250++ else keptByNeighborhood3250++
                    when (sector3250) {
                        "top" -> keptTop3250++
                        "bottom" -> keptBottom3250++
                        "nasal" -> keptNasal3250++
                        "temporal" -> keptTemporal3250++
                    }
                } else {
                    removedLowNeighborhood3250++
                }
            }
        }

        val stats3250 = OrthoSoftCleanStats3250(
            nzOrthoSoftClean3250 = countNz3250(out3250, w3250 * h3250),
            removedLowNeighborhood3250 = removedLowNeighborhood3250,
            keptByNeighborhood3250 = keptByNeighborhood3250,
            keptByMiniLine3250 = keptByMiniLine3250,
            keptTop3250 = keptTop3250,
            keptBottom3250 = keptBottom3250,
            keptNasal3250 = keptNasal3250,
            keptTemporal3250 = keptTemporal3250
        )
        return out3250 to stats3250
    }

    private fun radialHits3250(
        input3250: Input3250,
        roiRef3250: RoiReference3250,
        hScore3250: FloatArray,
        vScore3250: FloatArray,
        thrH3250: Float,
        thrV3250: Float,
        config3250: Config3250
    ): RadialResult3250 {
        val pupil3250 = input3250.pupilLocal3250 ?: return RadialResult3250(emptyList(), 0, 0, 0, 0)

        val rays3250 = ArrayList<RadialHit3250>()
        var top3250 = 0
        var bottom3250 = 0
        var nasal3250 = 0
        var temporal3250 = 0
        val rStart3250 = max(4f, min(input3250.roiW3250, input3250.roiH3250) * 0.08f)
        val stepDeg3250 = config3250.radialStepDeg3250.coerceIn(1, 12)

        for (deg3250 in 0 until 360 step stepDeg3250) {
            val th3250 = Math.toRadians(deg3250.toDouble())
            val dx3250 = cos(th3250).toFloat()
            val dy3250 = sin(th3250).toFloat()
            val sector3250 = sectorForRay3250(dx3250, dy3250, input3250.side3250)
            if (sector3250 == "outside") continue
            val horizontal3250 = sector3250 == "top" || sector3250 == "bottom"
            val thr3250 = (if (horizontal3250) thrH3250 else thrV3250) * 0.82f
            var bestP3250: PointF? = null
            var bestS3250 = Float.NEGATIVE_INFINITY
            val rMax3250 = maxDistanceToRoiEdge3250(pupil3250, input3250.roiW3250, input3250.roiH3250)
            var r3250 = rStart3250
            while (r3250 <= rMax3250) {
                val x3250 = (pupil3250.x + dx3250 * r3250).roundToInt()
                val y3250 = (pupil3250.y + dy3250 * r3250).roundToInt()
                if (x3250 !in 0 until input3250.roiW3250 || y3250 !in 0 until input3250.roiH3250) break
                val pixelSector3250 = sectorForPixel3250(x3250.toFloat(), y3250.toFloat(), roiRef3250, input3250.side3250)
                if (pixelSector3250 != sector3250) {
                    r3250 += 1f
                    continue
                }
                val idx3250 = y3250 * input3250.roiW3250 + x3250
                val score3250 = if (horizontal3250) hScore3250[idx3250] else vScore3250[idx3250]
                if (score3250 >= thr3250 && score3250 > bestS3250) {
                    bestS3250 = score3250
                    bestP3250 = PointF(x3250.toFloat(), y3250.toFloat())
                }
                r3250 += 1f
            }
            if (bestP3250 != null) {
                when (sector3250) {
                    "top" -> top3250++
                    "bottom" -> bottom3250++
                    "nasal" -> nasal3250++
                    "temporal" -> temporal3250++
                }
            }
            val end3250 = bestP3250 ?: pointOnRay3250(pupil3250, dx3250, dy3250, rMax3250)
            rays3250 += RadialHit3250(deg3250.toFloat(), sector3250, end3250, bestP3250)
        }
        return RadialResult3250(rays3250, top3250, bottom3250, nasal3250, temporal3250)
    }

    private fun dumpAll3250(
        input3250: Input3250,
        config3250: Config3250,
        hScore3250: FloatArray,
        vScore3250: FloatArray,
        scoreOnly3250: ByteArray,
        dirFilter3250: ByteArray,
        dirStats3250: DirectionFilterStats3250,
        dirRuns3250: ByteArray,
        dirRunsStats3250: DirectionRunsStats3250,
        orthoFilter3250: ByteArray,
        orthoStats3250: OrthoFilterStats3250,
        orthoSoftClean3250: ByteArray,
        orthoSoftCleanStats3250: OrthoSoftCleanStats3250,
        scoreCannyMix3250: ByteArray,
        masked3250: ByteArray,
        radial3250: RadialResult3250,
        oldstyle3250: OldstyleResult3250
    ) {
        val side3250 = input3250.side3250.uppercase(Locale.US)
        save3250(input3250.ctx3250, grayBitmap3250(input3250.grayRoiU83250, input3250.roiW3250, input3250.roiH3250), "LAB_GRAY_$side3250")
        save3250(input3250.ctx3250, grayBitmap3250(normalizeScoreToU83250(hScore3250), input3250.roiW3250, input3250.roiH3250), "LAB_HSCORE_$side3250")
        save3250(input3250.ctx3250, grayBitmap3250(normalizeScoreToU83250(vScore3250), input3250.roiW3250, input3250.roiH3250), "LAB_VSCORE_$side3250")
        save3250(input3250.ctx3250, grayBitmap3250(scoreOnly3250, input3250.roiW3250, input3250.roiH3250), "LAB_BIN_SCORE_ONLY_$side3250")
        save3250(input3250.ctx3250, grayBitmap3250(dirFilter3250, input3250.roiW3250, input3250.roiH3250), "LAB_BIN_SCORE_DIR_FILTER_$side3250")
        save3250(input3250.ctx3250, compareBitmap3250(input3250, dirFilter3250), "LAB_BIN_SCORE_DIR_FILTER_COMPARE_$side3250")
        save3250(input3250.ctx3250, grayBitmap3250(dirRuns3250, input3250.roiW3250, input3250.roiH3250), "LAB_BIN_SCORE_DIR_RUNS_$side3250")
        save3250(input3250.ctx3250, compareBitmap3250(input3250, dirRuns3250), "LAB_BIN_SCORE_DIR_RUNS_COMPARE_$side3250")
        save3250(input3250.ctx3250, grayBitmap3250(orthoFilter3250, input3250.roiW3250, input3250.roiH3250), "LAB_BIN_SCORE_ORTHO_FILTER_$side3250")
        save3250(input3250.ctx3250, compareBitmap3250(input3250, orthoFilter3250), "LAB_BIN_SCORE_ORTHO_FILTER_COMPARE_$side3250")
        save3250(input3250.ctx3250, grayBitmap3250(orthoSoftClean3250, input3250.roiW3250, input3250.roiH3250), "LAB_BIN_SCORE_ORTHO_SOFT_CLEAN_$side3250")
        save3250(
            input3250.ctx3250,
            softCleanCompareBitmap3250(
                input3250 = input3250,
                dirFilter3250 = dirFilter3250,
                dirRuns3250 = dirRuns3250,
                orthoFilter3250 = orthoFilter3250,
                orthoSoftClean3250 = orthoSoftClean3250
            ),
            "LAB_BIN_SCORE_ORTHO_SOFT_CLEAN_COMPARE_$side3250"
        )
        val orthoSumStats3250 = sumStats3250(input3250.detectorInputU83250, orthoFilter3250, input3250.roiW3250 * input3250.roiH3250)
        val dirSumStats3250 = sumStats3250(input3250.detectorInputU83250, dirFilter3250, input3250.roiW3250 * input3250.roiH3250)
        val runsSumStats3250 = sumStats3250(input3250.detectorInputU83250, dirRuns3250, input3250.roiW3250 * input3250.roiH3250)
        save3250(input3250.ctx3250, sumEdgeBlueBitmap3250(input3250, orthoFilter3250), "LAB_EDGE_SUM_ORTHO_BLUE_$side3250")
        save3250(input3250.ctx3250, sumEdgeBlueBitmap3250(input3250, dirFilter3250), "LAB_EDGE_SUM_DIR_BLUE_$side3250")
        save3250(input3250.ctx3250, sumEdgeBlueBitmap3250(input3250, dirRuns3250), "LAB_EDGE_SUM_RUNS_BLUE_$side3250")
        save3250(input3250.ctx3250, grayBitmap3250(oldstyle3250.scoreU83250, input3250.roiW3250, input3250.roiH3250), "LAB_OLDSTYLE_SCORE_$side3250")
        save3250(input3250.ctx3250, grayBitmap3250(oldstyle3250.nmsU83250, input3250.roiW3250, input3250.roiH3250), "LAB_OLDSTYLE_NMS_$side3250")
        save3250(input3250.ctx3250, grayBitmap3250(oldstyle3250.hysteresisU83250, input3250.roiW3250, input3250.roiH3250), "LAB_OLDSTYLE_HYSTERESIS_$side3250")
        save3250(input3250.ctx3250, grayBitmap3250(oldstyle3250.bridgedU83250, input3250.roiW3250, input3250.roiH3250), "LAB_OLDSTYLE_BRIDGED_$side3250")
        save3250(input3250.ctx3250, compareBitmap3250(input3250, oldstyle3250.bridgedU83250), "LAB_OLDSTYLE_COMPARE_$side3250")
        save3250(input3250.ctx3250, grayBitmap3250(scoreCannyMix3250, input3250.roiW3250, input3250.roiH3250), "LAB_BIN_SCORE_CANNY_MIX_$side3250")
        save3250(input3250.ctx3250, grayBitmap3250(masked3250, input3250.roiW3250, input3250.roiH3250), "LAB_BIN_MASKED_$side3250")
        save3250(input3250.ctx3250, radialBitmap3250(input3250, radial3250), "LAB_RADIAL_SCORE_HITS_$side3250")
        save3250(input3250.ctx3250, compareBitmap3250(input3250, scoreOnly3250), "LAB_CURRENT_EDGE_COMPARE_$side3250")
        Log.d(
            TAG3250,
            "RIM_SCORE_SUM_LAB3250[$side3250] source=ortho " +
                "nzCurrent=${orthoSumStats3250.nzCurrent3250} nzOrtho=${orthoSumStats3250.nzScore3250} " +
                "nzUnion=${orthoSumStats3250.nzUnion3250} nzIntersection=${orthoSumStats3250.nzIntersection3250} " +
                "nzCurrentOnly=${orthoSumStats3250.nzCurrentOnly3250} nzOrthoOnly=${orthoSumStats3250.nzScoreOnly3250}"
        )
        Log.d(
            TAG3250,
            "RIM_SCORE_SUM_LAB3250[$side3250] source=dir " +
                "nzCurrent=${dirSumStats3250.nzCurrent3250} nzScore=${dirSumStats3250.nzScore3250} " +
                "nzUnion=${dirSumStats3250.nzUnion3250} nzIntersection=${dirSumStats3250.nzIntersection3250} " +
                "nzCurrentOnly=${dirSumStats3250.nzCurrentOnly3250} nzScoreOnly=${dirSumStats3250.nzScoreOnly3250}"
        )
        Log.d(
            TAG3250,
            "RIM_SCORE_SUM_LAB3250[$side3250] source=runs " +
                "nzCurrent=${runsSumStats3250.nzCurrent3250} nzScore=${runsSumStats3250.nzScore3250} " +
                "nzUnion=${runsSumStats3250.nzUnion3250} nzIntersection=${runsSumStats3250.nzIntersection3250} " +
                "nzCurrentOnly=${runsSumStats3250.nzCurrentOnly3250} nzScoreOnly=${runsSumStats3250.nzScoreOnly3250}"
        )
        Log.d(
            TAG3250,
            "RIM_SCORE_RADIAL_LAB_DUMPS3250[$side3250] " +
                "names=LAB_GRAY,LAB_HSCORE,LAB_VSCORE,LAB_BIN_SCORE_ONLY,LAB_BIN_SCORE_DIR_FILTER,LAB_BIN_SCORE_DIR_FILTER_COMPARE,LAB_BIN_SCORE_DIR_RUNS,LAB_BIN_SCORE_DIR_RUNS_COMPARE,LAB_BIN_SCORE_ORTHO_FILTER,LAB_BIN_SCORE_ORTHO_FILTER_COMPARE,LAB_BIN_SCORE_ORTHO_SOFT_CLEAN,LAB_BIN_SCORE_ORTHO_SOFT_CLEAN_COMPARE,LAB_EDGE_SUM_ORTHO_BLUE,LAB_EDGE_SUM_DIR_BLUE,LAB_EDGE_SUM_RUNS_BLUE,LAB_OLDSTYLE_SCORE,LAB_OLDSTYLE_NMS,LAB_OLDSTYLE_HYSTERESIS,LAB_OLDSTYLE_BRIDGED,LAB_OLDSTYLE_COMPARE,LAB_BIN_SCORE_CANNY_MIX,LAB_BIN_MASKED,LAB_RADIAL_SCORE_HITS,LAB_CURRENT_EDGE_COMPARE " +
                "k=${fmt33250(config3250.k3250)} percentile=${fmt33250(config3250.percentile3250)} " +
                "dirRatio=${fmt33250(config3250.dirRatio3250)} nzDir=${dirStats3250.nzDirFilter3250} " +
                "nzRuns=${dirRunsStats3250.nzDirRuns3250} diagonalMax=${fmt33250(config3250.diagonalMax3250)} " +
                "nzOrtho=${orthoStats3250.nzOrthoFilter3250} nzOrthoSoft=${orthoSoftCleanStats3250.nzOrthoSoftClean3250}"
        )
    }

    private fun radialBitmap3250(input3250: Input3250, radial3250: RadialResult3250): Bitmap {
        val bmp3250 = blackBitmap3250(input3250.roiW3250, input3250.roiH3250)
        val c3250 = Canvas(bmp3250)
        val pRay3250 = stroke3250(Color.argb(65, 0, 220, 255), 0.7f)
        val pExpected3250 = fill3250(Color.rgb(40, 120, 255))
        val pHit3250 = fill3250(Color.rgb(0, 255, 85))
        val pMiss3250 = fill3250(Color.rgb(255, 55, 55))
        val pPupil3250 = stroke3250(Color.CYAN, 2.0f)

        input3250.pupilLocal3250?.let { pupil3250 ->
            c3250.drawCircle(pupil3250.x, pupil3250.y, 4f, pPupil3250)
            radial3250.rays3250.forEachIndexed { idx3250, ray3250 ->
                if (idx3250 % 2 == 0) {
                    val end3250 = ray3250.hit3250 ?: ray3250.expected3250
                    c3250.drawLine(pupil3250.x, pupil3250.y, end3250.x, end3250.y, pRay3250)
                }
            }
        }
        radial3250.rays3250.forEach { ray3250 ->
            c3250.drawCircle(ray3250.expected3250.x, ray3250.expected3250.y, 1.8f, pExpected3250)
            val hit3250 = ray3250.hit3250
            if (hit3250 != null) {
                c3250.drawCircle(hit3250.x, hit3250.y, 2.6f, pHit3250)
            } else {
                c3250.drawCircle(ray3250.expected3250.x, ray3250.expected3250.y, 2.0f, pMiss3250)
            }
        }
        return bmp3250
    }

    private fun compareBitmap3250(input3250: Input3250, scoreOnly3250: ByteArray): Bitmap {
        val bmp3250 = Bitmap.createBitmap(input3250.roiW3250, input3250.roiH3250, Bitmap.Config.ARGB_8888)
        val n3250 = input3250.roiW3250 * input3250.roiH3250
        val current3250 = input3250.detectorInputU83250
        val pixels3250 = IntArray(n3250)
        for (i3250 in 0 until n3250) {
            val lab3250 = (scoreOnly3250[i3250].toInt() and 0xFF) != 0
            val cur3250 = current3250 != null && i3250 < current3250.size && ((current3250[i3250].toInt() and 0xFF) != 0)
            pixels3250[i3250] = when {
                lab3250 && cur3250 -> Color.rgb(255, 240, 0)
                lab3250 -> Color.rgb(0, 255, 90)
                cur3250 -> Color.rgb(255, 45, 45)
                else -> Color.BLACK
            }
        }
        bmp3250.setPixels(pixels3250, 0, input3250.roiW3250, 0, 0, input3250.roiW3250, input3250.roiH3250)
        return bmp3250
    }

    private fun softCleanCompareBitmap3250(
        input3250: Input3250,
        dirFilter3250: ByteArray,
        dirRuns3250: ByteArray,
        orthoFilter3250: ByteArray,
        orthoSoftClean3250: ByteArray
    ): Bitmap {
        val bmp3250 = Bitmap.createBitmap(input3250.roiW3250, input3250.roiH3250, Bitmap.Config.ARGB_8888)
        val n3250 = input3250.roiW3250 * input3250.roiH3250
        val pixels3250 = IntArray(n3250)
        for (i3250 in 0 until n3250) {
            val soft3250 = on3250(orthoSoftClean3250, i3250)
            val ortho3250 = on3250(orthoFilter3250, i3250)
            val dirRuns3250On = on3250(dirRuns3250, i3250)
            val dir3250 = on3250(dirFilter3250, i3250)
            pixels3250[i3250] = when {
                soft3250 && dirRuns3250On -> Color.rgb(255, 245, 0)
                soft3250 -> Color.rgb(0, 255, 90)
                ortho3250 -> Color.rgb(255, 55, 55)
                dirRuns3250On -> Color.rgb(0, 180, 255)
                dir3250 -> Color.rgb(80, 80, 80)
                else -> Color.BLACK
            }
        }
        bmp3250.setPixels(pixels3250, 0, input3250.roiW3250, 0, 0, input3250.roiW3250, input3250.roiH3250)
        return bmp3250
    }

    private fun sumEdgeBlueBitmap3250(input3250: Input3250, score3250: ByteArray): Bitmap {
        val bmp3250 = Bitmap.createBitmap(input3250.roiW3250, input3250.roiH3250, Bitmap.Config.ARGB_8888)
        val n3250 = input3250.roiW3250 * input3250.roiH3250
        val current3250 = input3250.detectorInputU83250
        val pixels3250 = IntArray(n3250)
        for (i3250 in 0 until n3250) {
            val scoreOn3250 = on3250(score3250, i3250)
            val currentOn3250 = current3250 != null && on3250(current3250, i3250)
            pixels3250[i3250] = when {
                scoreOn3250 && currentOn3250 -> Color.rgb(255, 235, 0)
                scoreOn3250 || currentOn3250 -> Color.rgb(0, 110, 255)
                else -> Color.BLACK
            }
        }
        bmp3250.setPixels(pixels3250, 0, input3250.roiW3250, 0, 0, input3250.roiW3250, input3250.roiH3250)
        return bmp3250
    }

    private fun sumStats3250(current3250: ByteArray?, score3250: ByteArray, n3250: Int): SumStats3250 {
        var nzCurrent3250 = 0
        var nzScore3250 = 0
        var nzUnion3250 = 0
        var nzIntersection3250 = 0
        var nzCurrentOnly3250 = 0
        var nzScoreOnly3250 = 0
        for (i3250 in 0 until n3250) {
            val cur3250 = current3250 != null && on3250(current3250, i3250)
            val scoreOn3250 = on3250(score3250, i3250)
            if (cur3250) nzCurrent3250++
            if (scoreOn3250) nzScore3250++
            if (cur3250 || scoreOn3250) nzUnion3250++
            if (cur3250 && scoreOn3250) nzIntersection3250++
            if (cur3250 && !scoreOn3250) nzCurrentOnly3250++
            if (scoreOn3250 && !cur3250) nzScoreOnly3250++
        }
        return SumStats3250(
            nzCurrent3250 = nzCurrent3250,
            nzScore3250 = nzScore3250,
            nzUnion3250 = nzUnion3250,
            nzIntersection3250 = nzIntersection3250,
            nzCurrentOnly3250 = nzCurrentOnly3250,
            nzScoreOnly3250 = nzScoreOnly3250
        )
    }

    private fun blackBitmap3250(w3250: Int, h3250: Int): Bitmap =
        Bitmap.createBitmap(w3250, h3250, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLACK)
        }

    private fun grayBitmap3250(u83250: ByteArray, w3250: Int, h3250: Int): Bitmap {
        val bmp3250 = Bitmap.createBitmap(w3250, h3250, Bitmap.Config.ARGB_8888)
        val n3250 = w3250 * h3250
        val pixels3250 = IntArray(n3250)
        for (i3250 in 0 until n3250) {
            val g3250 = if (i3250 < u83250.size) u83250[i3250].toInt() and 0xFF else 0
            pixels3250[i3250] = Color.rgb(g3250, g3250, g3250)
        }
        bmp3250.setPixels(pixels3250, 0, w3250, 0, 0, w3250, h3250)
        return bmp3250
    }

    private fun save3250(ctx3250: Context, bmp3250: Bitmap, name3250: String) {
        val uri3250 = EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(ctx3250, bmp3250, name3250)
        Log.d(TAG3250, "RIM_SCORE_RADIAL_LAB_DUMP3250 name=$name3250 uri=$uri3250")
    }

    private data class RoiReference3250(
        val cx3250: Float,
        val cy3250: Float,
        val rx3250: Float,
        val ry3250: Float
    ) {
        companion object {
            fun fromInput3250(input3250: Input3250): RoiReference3250 {
                val cx3250 = input3250.pupilLocal3250?.x ?: (input3250.roiW3250 - 1) * 0.5f
                val cy3250 = input3250.pupilLocal3250?.y ?: (input3250.roiH3250 - 1) * 0.5f
                val rx3250 = max(input3250.roiW3250 * 0.34f, input3250.pxPerMmSeed3250.takeIf { it.isFinite() && it > 0f }?.times(18f) ?: 1f)
                val ry3250 = max(input3250.roiH3250 * 0.34f, input3250.pxPerMmSeed3250.takeIf { it.isFinite() && it > 0f }?.times(12f) ?: 1f)
                return RoiReference3250(cx3250, cy3250, rx3250, ry3250)
            }
        }
    }

    private fun sectorForPixel3250(x3250: Float, y3250: Float, ref3250: RoiReference3250, side3250: String): String {
        val nx3250 = (x3250 - ref3250.cx3250) / max(1f, ref3250.rx3250)
        val ny3250 = (y3250 - ref3250.cy3250) / max(1f, ref3250.ry3250)

        if (abs(nx3250) <= 1.10f && ny3250 in -0.76f..-0.24f) return "top"
        if (abs(nx3250) <= 1.02f && ny3250 in 0.20f..0.82f) return "bottom"

        val inSideY3250 = ny3250 in -0.58f..0.62f
        val nasalIsRight3250 = side3250.startsWith("OD", ignoreCase = true)
        if (inSideY3250) {
            if (nasalIsRight3250) {
                if (nx3250 in 0.50f..1.22f) return "nasal"
                if (nx3250 in -1.22f..-0.50f) return "temporal"
            } else {
                if (nx3250 in -1.22f..-0.50f) return "nasal"
                if (nx3250 in 0.50f..1.22f) return "temporal"
            }
        }

        return "outside"
    }

    private fun sectorForRay3250(dx3250: Float, dy3250: Float, side3250: String): String {
        if (dy3250 < -0.42f && abs(dx3250) <= 0.92f) return "top"
        if (dy3250 > 0.32f && abs(dx3250) <= 0.92f) return "bottom"
        val nasalIsRight3250 = side3250.startsWith("OD", ignoreCase = true)
        if (abs(dy3250) <= 0.72f) {
            return if ((nasalIsRight3250 && dx3250 > 0.38f) || (!nasalIsRight3250 && dx3250 < -0.38f)) {
                "nasal"
            } else if ((nasalIsRight3250 && dx3250 < -0.38f) || (!nasalIsRight3250 && dx3250 > 0.38f)) {
                "temporal"
            } else {
                "outside"
            }
        }
        return "outside"
    }

    private fun maxDistanceToRoiEdge3250(p3250: PointF, w3250: Int, h3250: Int): Float =
        max(max(p3250.x, w3250 - p3250.x), max(p3250.y, h3250 - p3250.y)) * 1.45f

    private fun pointOnRay3250(origin3250: PointF, dx3250: Float, dy3250: Float, r3250: Float): PointF =
        PointF(origin3250.x + dx3250 * r3250, origin3250.y + dy3250 * r3250)

    private fun matToU83250(mat3250: Mat): ByteArray {
        val n3250 = (mat3250.total() * mat3250.channels()).toInt()
        val out3250 = ByteArray(n3250)
        mat3250.get(0, 0, out3250)
        return out3250
    }

    private fun normalizeScoreToU83250(score3250: FloatArray): ByteArray {
        val p3250 = percentilePositive3250(score3250, 0.990f).coerceAtLeast(1f)
        val out3250 = ByteArray(score3250.size)
        for (i3250 in score3250.indices) {
            val v3250 = ((score3250[i3250].coerceAtLeast(0f) / p3250).coerceIn(0f, 1f) * 255f).roundToInt()
            out3250[i3250] = v3250.toByte()
        }
        return out3250
    }

    private fun percentilePositive3250(values3250: FloatArray, q3250: Float): Float {
        val clean3250 = values3250.filter { it.isFinite() && it > 0f }.sorted()
        if (clean3250.isEmpty()) return 1f
        val idx3250 = (q3250.coerceIn(0f, 1f) * (clean3250.size - 1)).roundToInt().coerceIn(0, clean3250.size - 1)
        return clean3250[idx3250].coerceAtLeast(1f)
    }

    private fun percentilePositiveInSector3250(
        values3250: FloatArray,
        sectors3250: Array<String>,
        sector3250: String,
        q3250: Float
    ): Float {
        val clean3250 = ArrayList<Float>()
        val n3250 = min(values3250.size, sectors3250.size)
        for (i3250 in 0 until n3250) {
            val v3250 = values3250[i3250]
            if (sectors3250[i3250] == sector3250 && v3250.isFinite() && v3250 > 0f) {
                clean3250 += v3250
            }
        }
        if (clean3250.size < 12) return percentilePositive3250(values3250, q3250)
        clean3250.sort()
        val idx3250 = (q3250.coerceIn(0f, 1f) * (clean3250.size - 1)).roundToInt().coerceIn(0, clean3250.size - 1)
        return clean3250[idx3250].coerceAtLeast(1f)
    }

    private fun countNz3250(u83250: ByteArray, maxN3250: Int): Int {
        val n3250 = min(maxN3250, u83250.size)
        var c3250 = 0
        for (i3250 in 0 until n3250) if ((u83250[i3250].toInt() and 0xFF) != 0) c3250++
        return c3250
    }

    private fun maskOn3250(mask3250: ByteArray?, idx3250: Int): Boolean =
        mask3250 != null && idx3250 in mask3250.indices && ((mask3250[idx3250].toInt() and 0xFF) != 0)

    private fun on3250(u83250: ByteArray, idx3250: Int): Boolean =
        idx3250 in u83250.indices && ((u83250[idx3250].toInt() and 0xFF) != 0)

    private fun stroke3250(color3250: Int, width3250: Float): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = color3250
            style = Paint.Style.STROKE
            strokeWidth = width3250
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

    private fun fill3250(color3250: Int): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = color3250
            style = Paint.Style.FILL
        }

    private fun fmt13250(v3250: Float): String = String.format(Locale.US, "%.1f", v3250)
    private fun fmt33250(v3250: Float): String = String.format(Locale.US, "%.3f", v3250)
}
