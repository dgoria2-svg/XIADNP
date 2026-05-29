package com.dg.precaldnp.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.util.Log
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

object RimScoreRadialLab3250 {
    private const val TAG3250 = "RimScoreRadialLab3250"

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
        val k3250: Float = 0.55f,
        val percentile3250: Float = 0.965f,
        val cannyWeight3250: Float = 0.35f,
        val scoreWeight3250: Float = 0.65f,
        val maskMode3250: String = "hard_veto_soft_flatten",
        val radialStepDeg3250: Int = 2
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
        val filBox3250 = bboxOf3250(input3250.filSeedLocal3250) ?: RectF(
            0f,
            0f,
            (w3250 - 1).toFloat(),
            (h3250 - 1).toFloat()
        )

        for (i3250 in 0 until n3250) {
            val x3250 = i3250 % w3250
            val y3250 = i3250 / w3250
            val gx3250 = absGx3250[i3250].toInt() and 0xFF
            val gy3250 = absGy3250[i3250].toInt() and 0xFF
            val hS3250 = (gy3250.toFloat() - config3250.k3250 * gx3250.toFloat()).coerceAtLeast(0f)
            val vS3250 = (gx3250.toFloat() - config3250.k3250 * gy3250.toFloat()).coerceAtLeast(0f)
            hScore3250[i3250] = hS3250
            vScore3250[i3250] = vS3250
            sectorScore3250[i3250] = if (isHorizontalSector3250(x3250.toFloat(), y3250.toFloat(), filBox3250)) hS3250 else vS3250
        }

        val thrH3250 = percentilePositive3250(hScore3250, config3250.percentile3250)
        val thrV3250 = percentilePositive3250(vScore3250, config3250.percentile3250)
        val scoreOnly3250 = ByteArray(n3250)
        for (i3250 in 0 until n3250) {
            val x3250 = i3250 % w3250
            val y3250 = i3250 / w3250
            val horizontal3250 = isHorizontalSector3250(x3250.toFloat(), y3250.toFloat(), filBox3250)
            val hit3250 = if (horizontal3250) hScore3250[i3250] >= thrH3250 else vScore3250[i3250] >= thrV3250
            if (hit3250) scoreOnly3250[i3250] = 255.toByte()
        }

        val canny3250 = Mat()
        Imgproc.Canny(blur3250, canny3250, 28.0, 82.0, 3, false)
        val cannyU83250 = matToU83250(canny3250)
        val scoreNorm3250 = normalizeScoreToU83250(sectorScore3250)
        val mixValues3250 = FloatArray(n3250)
        for (i3250 in 0 until n3250) {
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
            val x3250 = i3250 % w3250
            val y3250 = i3250 / w3250
            val horizontal3250 = isHorizontalSector3250(x3250.toFloat(), y3250.toFloat(), filBox3250)
            val base3250 = if (horizontal3250) hScore3250[i3250] else vScore3250[i3250]
            val thr3250 = if (horizontal3250) thrH3250 else thrV3250
            val adjusted3250 = if (soft3250) base3250 * 0.35f else base3250
            if (adjusted3250 >= thr3250) masked3250[i3250] = 255.toByte()
        }

        val radial3250 = radialHits3250(
            input3250 = input3250,
            filBox3250 = filBox3250,
            hScore3250 = hScore3250,
            vScore3250 = vScore3250,
            thrH3250 = thrH3250,
            thrV3250 = thrV3250,
            config3250 = config3250
        )

        dumpAll3250(
            input3250 = input3250,
            config3250 = config3250,
            hScore3250 = hScore3250,
            vScore3250 = vScore3250,
            scoreOnly3250 = scoreOnly3250,
            scoreCannyMix3250 = scoreCannyMix3250,
            masked3250 = masked3250,
            radial3250 = radial3250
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
                "nzScoreOnly=${result3250.nzScoreOnly3250} nzScoreCannyMix=${result3250.nzScoreCannyMix3250} " +
                "nzCurrentEdge=${result3250.nzCurrentEdge3250} hitsTop=${result3250.hitsTop3250} " +
                "hitsBottom=${result3250.hitsBottom3250} hitsNasal=${result3250.hitsNasal3250} hitsTemporal=${result3250.hitsTemporal3250}"
        )

        listOf(grayMat3250, blur3250, gx163250, gy163250, absGxMat3250, absGyMat3250, canny3250).forEach { it.release() }
        return result3250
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

    private fun radialHits3250(
        input3250: Input3250,
        filBox3250: RectF,
        hScore3250: FloatArray,
        vScore3250: FloatArray,
        thrH3250: Float,
        thrV3250: Float,
        config3250: Config3250
    ): RadialResult3250 {
        val pupil3250 = input3250.pupilLocal3250 ?: return RadialResult3250(emptyList(), 0, 0, 0, 0)
        if (input3250.filSeedLocal3250.size < 3) return RadialResult3250(emptyList(), 0, 0, 0, 0)

        val rays3250 = ArrayList<RadialHit3250>()
        var top3250 = 0
        var bottom3250 = 0
        var nasal3250 = 0
        var temporal3250 = 0
        val band3250 = max(10f, input3250.pxPerMmSeed3250.takeIf { it.isFinite() && it > 0f }?.times(2.25f) ?: 12f)
        val stepDeg3250 = config3250.radialStepDeg3250.coerceIn(1, 12)

        for (deg3250 in 0 until 360 step stepDeg3250) {
            val th3250 = Math.toRadians(deg3250.toDouble())
            val dx3250 = cos(th3250).toFloat()
            val dy3250 = sin(th3250).toFloat()
            val expected3250 = intersectRayWithFil3250(pupil3250, dx3250, dy3250, input3250.filSeedLocal3250) ?: continue
            val sector3250 = sectorForPoint3250(expected3250.point3250, filBox3250, input3250.side3250)
            val horizontal3250 = sector3250 == "top" || sector3250 == "bottom"
            val thr3250 = (if (horizontal3250) thrH3250 else thrV3250) * 0.82f
            var bestP3250: PointF? = null
            var bestS3250 = Float.NEGATIVE_INFINITY
            val r03250 = max(2f, expected3250.t3250 - band3250)
            val r13250 = expected3250.t3250 + band3250
            var r3250 = r03250
            while (r3250 <= r13250) {
                val x3250 = (pupil3250.x + dx3250 * r3250).roundToInt()
                val y3250 = (pupil3250.y + dy3250 * r3250).roundToInt()
                if (x3250 in 0 until input3250.roiW3250 && y3250 in 0 until input3250.roiH3250) {
                    val idx3250 = y3250 * input3250.roiW3250 + x3250
                    val score3250 = if (horizontal3250) hScore3250[idx3250] else vScore3250[idx3250]
                    if (score3250 >= thr3250 && score3250 > bestS3250) {
                        bestS3250 = score3250
                        bestP3250 = PointF(x3250.toFloat(), y3250.toFloat())
                    }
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
            rays3250 += RadialHit3250(deg3250.toFloat(), sector3250, expected3250.point3250, bestP3250)
        }
        return RadialResult3250(rays3250, top3250, bottom3250, nasal3250, temporal3250)
    }

    private fun dumpAll3250(
        input3250: Input3250,
        config3250: Config3250,
        hScore3250: FloatArray,
        vScore3250: FloatArray,
        scoreOnly3250: ByteArray,
        scoreCannyMix3250: ByteArray,
        masked3250: ByteArray,
        radial3250: RadialResult3250
    ) {
        val side3250 = input3250.side3250.uppercase(Locale.US)
        save3250(input3250.ctx3250, grayBitmap3250(input3250.grayRoiU83250, input3250.roiW3250, input3250.roiH3250), "LAB_GRAY_$side3250")
        save3250(input3250.ctx3250, grayBitmap3250(normalizeScoreToU83250(hScore3250), input3250.roiW3250, input3250.roiH3250), "LAB_HSCORE_$side3250")
        save3250(input3250.ctx3250, grayBitmap3250(normalizeScoreToU83250(vScore3250), input3250.roiW3250, input3250.roiH3250), "LAB_VSCORE_$side3250")
        save3250(input3250.ctx3250, grayBitmap3250(scoreOnly3250, input3250.roiW3250, input3250.roiH3250), "LAB_BIN_SCORE_ONLY_$side3250")
        save3250(input3250.ctx3250, grayBitmap3250(scoreCannyMix3250, input3250.roiW3250, input3250.roiH3250), "LAB_BIN_SCORE_CANNY_MIX_$side3250")
        save3250(input3250.ctx3250, grayBitmap3250(masked3250, input3250.roiW3250, input3250.roiH3250), "LAB_BIN_MASKED_$side3250")
        save3250(input3250.ctx3250, radialBitmap3250(input3250, radial3250), "LAB_RADIAL_SCORE_HITS_$side3250")
        save3250(input3250.ctx3250, compareBitmap3250(input3250, scoreOnly3250), "LAB_CURRENT_EDGE_COMPARE_$side3250")
        Log.d(
            TAG3250,
            "RIM_SCORE_RADIAL_LAB_DUMPS3250[$side3250] " +
                "names=LAB_GRAY,LAB_HSCORE,LAB_VSCORE,LAB_BIN_SCORE_ONLY,LAB_BIN_SCORE_CANNY_MIX,LAB_BIN_MASKED,LAB_RADIAL_SCORE_HITS,LAB_CURRENT_EDGE_COMPARE " +
                "k=${fmt33250(config3250.k3250)} percentile=${fmt33250(config3250.percentile3250)}"
        )
    }

    private fun radialBitmap3250(input3250: Input3250, radial3250: RadialResult3250): Bitmap {
        val bmp3250 = grayBitmap3250(input3250.grayRoiU83250, input3250.roiW3250, input3250.roiH3250).copy(Bitmap.Config.ARGB_8888, true)
        val c3250 = Canvas(bmp3250)
        val pRay3250 = stroke3250(Color.argb(65, 0, 220, 255), 0.7f)
        val pExpected3250 = fill3250(Color.rgb(40, 120, 255))
        val pHit3250 = fill3250(Color.rgb(0, 255, 85))
        val pMiss3250 = fill3250(Color.rgb(255, 55, 55))
        val pFil3250 = stroke3250(Color.rgb(30, 130, 255), 1.8f)
        val pPupil3250 = stroke3250(Color.CYAN, 2.0f)

        drawPath3250(c3250, input3250.filSeedLocal3250, pFil3250, close3250 = true)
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
            val g3250 = if (i3250 < input3250.grayRoiU83250.size) input3250.grayRoiU83250[i3250].toInt() and 0xFF else 0
            val base3250 = (g3250 * 0.42f).roundToInt().coerceIn(0, 255)
            val lab3250 = (scoreOnly3250[i3250].toInt() and 0xFF) != 0
            val cur3250 = current3250 != null && i3250 < current3250.size && ((current3250[i3250].toInt() and 0xFF) != 0)
            pixels3250[i3250] = when {
                lab3250 && cur3250 -> Color.rgb(255, 240, 0)
                lab3250 -> Color.rgb(0, 255, 90)
                cur3250 -> Color.rgb(255, 45, 45)
                else -> Color.rgb(base3250, base3250, base3250)
            }
        }
        bmp3250.setPixels(pixels3250, 0, input3250.roiW3250, 0, 0, input3250.roiW3250, input3250.roiH3250)
        val c3250 = Canvas(bmp3250)
        drawPath3250(c3250, input3250.filSeedLocal3250, stroke3250(Color.rgb(30, 130, 255), 1.8f), close3250 = true)
        return bmp3250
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

    private data class Expected3250(val point3250: PointF, val t3250: Float)

    private fun intersectRayWithFil3250(
        origin3250: PointF,
        dirX3250: Float,
        dirY3250: Float,
        filPts3250: List<PointF>
    ): Expected3250? {
        var bestT3250 = Float.POSITIVE_INFINITY
        var bestP3250: PointF? = null
        for (i3250 in filPts3250.indices) {
            val a3250 = filPts3250[i3250]
            val b3250 = filPts3250[(i3250 + 1) % filPts3250.size]
            val sx3250 = b3250.x - a3250.x
            val sy3250 = b3250.y - a3250.y
            val denom3250 = cross3250(dirX3250, dirY3250, sx3250, sy3250)
            if (abs(denom3250) < 1e-4f) continue
            val qx3250 = a3250.x - origin3250.x
            val qy3250 = a3250.y - origin3250.y
            val t3250 = cross3250(qx3250, qy3250, sx3250, sy3250) / denom3250
            val u3250 = cross3250(qx3250, qy3250, dirX3250, dirY3250) / denom3250
            if (t3250 > 1f && u3250 >= 0f && u3250 <= 1f && t3250 < bestT3250) {
                bestT3250 = t3250
                bestP3250 = PointF(origin3250.x + dirX3250 * t3250, origin3250.y + dirY3250 * t3250)
            }
        }
        return bestP3250?.let { Expected3250(it, bestT3250) }
    }

    private fun sectorForPoint3250(p3250: PointF, filBox3250: RectF, side3250: String): String {
        val nx3250 = (p3250.x - filBox3250.centerX()) / max(1f, filBox3250.width() * 0.5f)
        val ny3250 = (p3250.y - filBox3250.centerY()) / max(1f, filBox3250.height() * 0.5f)
        if (ny3250 < -0.42f && abs(nx3250) < 0.90f) return "top"
        if (ny3250 > 0.42f && abs(nx3250) < 0.82f) return "bottom"
        val nasalIsRight3250 = side3250.startsWith("OD", ignoreCase = true)
        return if ((nasalIsRight3250 && nx3250 >= 0f) || (!nasalIsRight3250 && nx3250 < 0f)) "nasal" else "temporal"
    }

    private fun isHorizontalSector3250(x3250: Float, y3250: Float, filBox3250: RectF): Boolean {
        val nx3250 = (x3250 - filBox3250.centerX()) / max(1f, filBox3250.width() * 0.5f)
        val ny3250 = (y3250 - filBox3250.centerY()) / max(1f, filBox3250.height() * 0.5f)
        return abs(nx3250) < 0.92f && (ny3250 < -0.42f || ny3250 > 0.42f)
    }

    private fun bboxOf3250(points3250: List<PointF>): RectF? {
        if (points3250.isEmpty()) return null
        var minX3250 = Float.POSITIVE_INFINITY
        var minY3250 = Float.POSITIVE_INFINITY
        var maxX3250 = Float.NEGATIVE_INFINITY
        var maxY3250 = Float.NEGATIVE_INFINITY
        points3250.forEach { p3250 ->
            if (!p3250.x.isFinite() || !p3250.y.isFinite()) return@forEach
            minX3250 = min(minX3250, p3250.x)
            minY3250 = min(minY3250, p3250.y)
            maxX3250 = max(maxX3250, p3250.x)
            maxY3250 = max(maxY3250, p3250.y)
        }
        if (!minX3250.isFinite() || !minY3250.isFinite() || !maxX3250.isFinite() || !maxY3250.isFinite()) return null
        if (maxX3250 - minX3250 < 2f || maxY3250 - minY3250 < 2f) return null
        return RectF(minX3250, minY3250, maxX3250, maxY3250)
    }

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

    private fun countNz3250(u83250: ByteArray, maxN3250: Int): Int {
        val n3250 = min(maxN3250, u83250.size)
        var c3250 = 0
        for (i3250 in 0 until n3250) if ((u83250[i3250].toInt() and 0xFF) != 0) c3250++
        return c3250
    }

    private fun maskOn3250(mask3250: ByteArray?, idx3250: Int): Boolean =
        mask3250 != null && idx3250 in mask3250.indices && ((mask3250[idx3250].toInt() and 0xFF) != 0)

    private fun drawPath3250(canvas3250: Canvas, pts3250: List<PointF>, paint3250: Paint, close3250: Boolean) {
        if (pts3250.size < 2) return
        for (i3250 in 1 until pts3250.size) {
            canvas3250.drawLine(pts3250[i3250 - 1].x, pts3250[i3250 - 1].y, pts3250[i3250].x, pts3250[i3250].y, paint3250)
        }
        if (close3250 && pts3250.size > 2) {
            canvas3250.drawLine(pts3250.last().x, pts3250.last().y, pts3250.first().x, pts3250.first().y, paint3250)
        }
    }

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

    private fun cross3250(ax3250: Float, ay3250: Float, bx3250: Float, by3250: Float): Float =
        ax3250 * by3250 - ay3250 * bx3250

    private fun fmt13250(v3250: Float): String = String.format(Locale.US, "%.1f", v3250)
    private fun fmt33250(v3250: Float): String = String.format(Locale.US, "%.3f", v3250)
}
