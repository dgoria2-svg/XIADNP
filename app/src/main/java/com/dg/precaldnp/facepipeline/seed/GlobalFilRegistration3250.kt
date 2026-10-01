package com.dg.precaldnp.facepipeline.seed

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.util.Log
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Registro global experimental del FIL.
 *
 * AUDIT ONLY:
 * - V9 entrega escala y pose inicial después de combinar V8 + RADIAL.
 * - V10 NO vuelve a elegir X desde V8 ni vuelve a estimar la escala.
 * - Se refinan globalmente Tx, Ty y rotación alrededor de la pose V9.
 * - El score usa evidencia oficial global cercana al FIL y una pérdida robusta,
 *   de modo que un sector sin borde (por ejemplo nasal) no destruya la pose.
 * - No modifica autoridad ni métricas del pipeline.
 */
object GlobalFilRegistration3250 {
    private const val TAG = "GlobalFilRegistration3250"

    private const val MAX_EVIDENCE_POINTS_3250 = 520
    private const val MAX_FIL_SCORE_POINTS_3250 = 180

    private const val COARSE_ROT_MIN_DEG_3250 = -6.0f
    private const val COARSE_ROT_MAX_DEG_3250 = 6.0f
    private const val COARSE_ROT_STEP_DEG_3250 = 1.0f
    private const val COARSE_TX_RANGE_MM_3250 = 2.0f
    private const val COARSE_TY_RANGE_MM_3250 = 4.0f
    private const val COARSE_TRANS_STEP_MM_3250 = 1.0f

    private const val FINE_ROT_RANGE_DEG_3250 = 1.0f
    private const val FINE_ROT_STEP_DEG_3250 = 0.25f
    private const val FINE_TRANS_RANGE_MM_3250 = 0.75f
    private const val FINE_TRANS_STEP_MM_3250 = 0.25f

    private const val SUPPORT_TOL_MM_3250 = 0.80f
    private const val EVIDENCE_WINDOW_MARGIN_MM_3250 = 5.0f
    private const val TRIM_KEEP_FRACTION_3250 = 0.60f

    data class Result3250(
        val available3250: Boolean,
        val eye3250: String,
        val reason3250: String,
        val scalePxPerMm3250: Float = Float.NaN,
        val txPx3250: Float = Float.NaN,
        val tyPx3250: Float = Float.NaN,
        val rotationDeg3250: Float = Float.NaN,
        val initialCenter3250: PointF? = null,
        val finalCenter3250: PointF? = null,
        val v8Left3250: PointF? = null,
        val v8Right3250: PointF? = null,
        val initialFilPtsPx3250: List<PointF> = emptyList(),
        val transformedFilPtsPx3250: List<PointF> = emptyList(),
        val coverage3250: Float = 0f,
        val trimmedMedianPx3250: Float = Float.NaN,
        val p80Px3250: Float = Float.NaN,
        val supportedSectorCount3250: Int = 0,
        val evidencePointCount3250: Int = 0,
        val candidateCount3250: Int = 0
    )

    private data class Candidate3250(
        val center3250: PointF,
        val rotationDeg3250: Float,
        val score3250: Score3250
    )

    private data class Score3250(
        val coverage3250: Float,
        val trimmedMedianPx3250: Float,
        val p80Px3250: Float,
        val supportedSectorCount3250: Int
    )

    fun solveFromV93250(
        eye3250: String,
        filPtsMm3250: List<PointF>,
        hboxMm3250: Float,
        filAxisToHboxDyMm3250: Float,
        v9Fit3250: RadialHoleV9FilFit3250?,
        evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>
    ): Result3250 {
        val v93250 =
            v9Fit3250
                ?: return Result3250(false, eye3250, "global_no_v9_fit")

        if (!v93250.available3250) {
            return Result3250(false, eye3250, "global_v9_unavailable")
        }

        val fil3250 = filPtsMm3250.filter { it.x.isFinite() && it.y.isFinite() }
        if (fil3250.size < 16) {
            return Result3250(false, eye3250, "global_insufficient_fil")
        }
        if (!hboxMm3250.isFinite() || hboxMm3250 <= 1f) {
            return Result3250(false, eye3250, "global_invalid_hbox")
        }
        if (!filAxisToHboxDyMm3250.isFinite()) {
            return Result3250(false, eye3250, "global_invalid_hbox_axis_y")
        }

        val scale3250 = v93250.pxPerMm3250
        if (!scale3250.isFinite() || scale3250 <= 0.1f) {
            return Result3250(false, eye3250, "global_invalid_v9_scale")
        }

        val leftV93250 =
            v93250.leftPoint3250
                ?.takeIf { it.x.isFinite() && it.y.isFinite() }
                ?: return Result3250(false, eye3250, "global_invalid_v9_left")
        val rightV93250 =
            v93250.rightPoint3250
                ?.takeIf { it.x.isFinite() && it.y.isFinite() }
                ?: return Result3250(false, eye3250, "global_invalid_v9_right")

        val initialRotationDeg3250 = v93250.rotationDeg3250
        if (!initialRotationDeg3250.isFinite()) {
            return Result3250(false, eye3250, "global_invalid_v9_rotation")
        }

        // V9 ya resolvió la línea física HBOX: estas X/Y son posteriores a
        // combinar V8 + RADIAL. V10 no vuelve a tomar X explícita de V8.
        val initialCenter3250 =
            PointF(
                (leftV93250.x + rightV93250.x) * 0.5f,
                (leftV93250.y + rightV93250.y) * 0.5f
            )

        val minFilX3250 = fil3250.minOf { it.x }
        val maxFilX3250 = fil3250.maxOf { it.x }
        val filCenterX3250 = (minFilX3250 + maxFilX3250) * 0.5f
        val baseCenterMm3250 = PointF(filCenterX3250, -filAxisToHboxDyMm3250)

        val initialFilRebuilt3250 =
            transformFil3250(
                filMm3250 = fil3250,
                baseCenterMm3250 = baseCenterMm3250,
                targetCenterPx3250 = initialCenter3250,
                scale3250 = scale3250,
                rotationDeg3250 = initialRotationDeg3250
            )

        // Debug amarillo = exactamente el FIL que salió de V9 cuando está disponible.
        val initialFil3250 =
            v93250.transformedFilPtsPx3250
                .takeIf { pts3250 ->
                    pts3250.size >= 16 && pts3250.all { it.x.isFinite() && it.y.isFinite() }
                }
                ?.map { PointF(it.x, it.y) }
                ?: initialFilRebuilt3250

        val evidenceAll3250 =
            evidencePolys3250
                .flatMap { it.pointsLocal }
                .filter { it.x.isFinite() && it.y.isFinite() }

        if (evidenceAll3250.size < 8) {
            return Result3250(
                available3250 = false,
                eye3250 = eye3250,
                reason3250 = "global_insufficient_evidence",
                scalePxPerMm3250 = scale3250,
                initialCenter3250 = initialCenter3250,
                v8Left3250 = PointF(leftV93250.x, leftV93250.y),
                v8Right3250 = PointF(rightV93250.x, rightV93250.y),
                initialFilPtsPx3250 = initialFil3250
            )
        }

        val box3250 = bbox3250(initialFil3250)
            ?: return Result3250(false, eye3250, "global_invalid_initial_fil_box")
        val marginPx3250 = EVIDENCE_WINDOW_MARGIN_MM_3250 * scale3250
        val evidenceWindowed3250 =
            evidenceAll3250.filter { p3250 ->
                p3250.x >= box3250[0] - marginPx3250 &&
                        p3250.x <= box3250[2] + marginPx3250 &&
                        p3250.y >= box3250[1] - marginPx3250 &&
                        p3250.y <= box3250[3] + marginPx3250
            }
        val evidence3250 =
            sampleEvenly3250(
                if (evidenceWindowed3250.isNotEmpty()) evidenceWindowed3250 else evidenceAll3250,
                MAX_EVIDENCE_POINTS_3250
            )
        val filScoreBase3250 = sampleEvenly3250(fil3250, MAX_FIL_SCORE_POINTS_3250)
        val supportTolPx3250 = SUPPORT_TOL_MM_3250 * scale3250

        var best3250: Candidate3250? = null
        var candidateCount3250 = 0

        fun better3250(candidate3250: Candidate3250, current3250: Candidate3250?): Boolean {
            current3250 ?: return true
            val a3250 = candidate3250.score3250
            val b3250 = current3250.score3250
            if (a3250.supportedSectorCount3250 != b3250.supportedSectorCount3250) {
                return a3250.supportedSectorCount3250 > b3250.supportedSectorCount3250
            }
            if (abs(a3250.coverage3250 - b3250.coverage3250) > 1e-5f) {
                return a3250.coverage3250 > b3250.coverage3250
            }
            if (
                a3250.trimmedMedianPx3250.isFinite() &&
                b3250.trimmedMedianPx3250.isFinite() &&
                abs(a3250.trimmedMedianPx3250 - b3250.trimmedMedianPx3250) > 1e-5f
            ) {
                return a3250.trimmedMedianPx3250 < b3250.trimmedMedianPx3250
            }
            return a3250.p80Px3250 < b3250.p80Px3250
        }

        fun evalCandidate3250(center3250: PointF, rotDeg3250: Float) {
            val transformed3250 =
                transformFil3250(
                    filMm3250 = filScoreBase3250,
                    baseCenterMm3250 = baseCenterMm3250,
                    targetCenterPx3250 = center3250,
                    scale3250 = scale3250,
                    rotationDeg3250 = rotDeg3250
                )
            val score3250 =
                scoreCandidate3250(
                    transformedFil3250 = transformed3250,
                    evidence3250 = evidence3250,
                    center3250 = center3250,
                    supportTolPx3250 = supportTolPx3250
                )
            val candidate3250 = Candidate3250(center3250, rotDeg3250, score3250)
            candidateCount3250++
            if (better3250(candidate3250, best3250)) best3250 = candidate3250
        }

        // COARSE rotation is now a delta around V9, not an absolute angle around zero.
        var rotDelta3250 = COARSE_ROT_MIN_DEG_3250
        while (rotDelta3250 <= COARSE_ROT_MAX_DEG_3250 + 1e-4f) {
            var tyMm3250 = -COARSE_TY_RANGE_MM_3250
            while (tyMm3250 <= COARSE_TY_RANGE_MM_3250 + 1e-4f) {
                var txMm3250 = -COARSE_TX_RANGE_MM_3250
                while (txMm3250 <= COARSE_TX_RANGE_MM_3250 + 1e-4f) {
                    evalCandidate3250(
                        center3250 = PointF(
                            initialCenter3250.x + txMm3250 * scale3250,
                            initialCenter3250.y + tyMm3250 * scale3250
                        ),
                        rotDeg3250 = initialRotationDeg3250 + rotDelta3250
                    )
                    txMm3250 += COARSE_TRANS_STEP_MM_3250
                }
                tyMm3250 += COARSE_TRANS_STEP_MM_3250
            }
            rotDelta3250 += COARSE_ROT_STEP_DEG_3250
        }

        val coarseWinner3250 =
            best3250 ?: return Result3250(
                available3250 = false,
                eye3250 = eye3250,
                reason3250 = "global_no_coarse_candidate",
                scalePxPerMm3250 = scale3250,
                initialCenter3250 = initialCenter3250,
                v8Left3250 = PointF(leftV93250.x, leftV93250.y),
                v8Right3250 = PointF(rightV93250.x, rightV93250.y),
                initialFilPtsPx3250 = initialFil3250,
                evidencePointCount3250 = evidence3250.size,
                candidateCount3250 = candidateCount3250
            )

        var fineRotDelta3250 = -FINE_ROT_RANGE_DEG_3250
        while (fineRotDelta3250 <= FINE_ROT_RANGE_DEG_3250 + 1e-4f) {
            var fineTyMm3250 = -FINE_TRANS_RANGE_MM_3250
            while (fineTyMm3250 <= FINE_TRANS_RANGE_MM_3250 + 1e-4f) {
                var fineTxMm3250 = -FINE_TRANS_RANGE_MM_3250
                while (fineTxMm3250 <= FINE_TRANS_RANGE_MM_3250 + 1e-4f) {
                    evalCandidate3250(
                        center3250 = PointF(
                            coarseWinner3250.center3250.x + fineTxMm3250 * scale3250,
                            coarseWinner3250.center3250.y + fineTyMm3250 * scale3250
                        ),
                        rotDeg3250 = coarseWinner3250.rotationDeg3250 + fineRotDelta3250
                    )
                    fineTxMm3250 += FINE_TRANS_STEP_MM_3250
                }
                fineTyMm3250 += FINE_TRANS_STEP_MM_3250
            }
            fineRotDelta3250 += FINE_ROT_STEP_DEG_3250
        }

        val winner3250 = best3250
            ?: return Result3250(false, eye3250, "global_no_fine_candidate")
        val finalFil3250 =
            transformFil3250(
                filMm3250 = fil3250,
                baseCenterMm3250 = baseCenterMm3250,
                targetCenterPx3250 = winner3250.center3250,
                scale3250 = scale3250,
                rotationDeg3250 = winner3250.rotationDeg3250
            )

        val result3250 =
            Result3250(
                available3250 = true,
                eye3250 = eye3250,
                reason3250 = "global_v9_scale_tx_ty_rot_audit",
                scalePxPerMm3250 = scale3250,
                txPx3250 = winner3250.center3250.x - initialCenter3250.x,
                tyPx3250 = winner3250.center3250.y - initialCenter3250.y,
                rotationDeg3250 = winner3250.rotationDeg3250,
                initialCenter3250 = initialCenter3250,
                finalCenter3250 = winner3250.center3250,
                v8Left3250 = PointF(leftV93250.x, leftV93250.y),
                v8Right3250 = PointF(rightV93250.x, rightV93250.y),
                initialFilPtsPx3250 = initialFil3250,
                transformedFilPtsPx3250 = finalFil3250,
                coverage3250 = winner3250.score3250.coverage3250,
                trimmedMedianPx3250 = winner3250.score3250.trimmedMedianPx3250,
                p80Px3250 = winner3250.score3250.p80Px3250,
                supportedSectorCount3250 = winner3250.score3250.supportedSectorCount3250,
                evidencePointCount3250 = evidence3250.size,
                candidateCount3250 = candidateCount3250
            )

        Log.d(
            TAG,
            String.format(
                Locale.US,
                "GLOBAL_FIL_REG_V10_3250[%s] seed=V9 scale=%.4f tx=%.2f ty=%.2f rot=%.3f cov=%.3f medPx=%.2f p80Px=%.2f sectors=%d evidence=%d candidates=%d",
                eye3250,
                result3250.scalePxPerMm3250,
                result3250.txPx3250,
                result3250.tyPx3250,
                result3250.rotationDeg3250,
                result3250.coverage3250,
                result3250.trimmedMedianPx3250,
                result3250.p80Px3250,
                result3250.supportedSectorCount3250,
                result3250.evidencePointCount3250,
                result3250.candidateCount3250
            )
        )
        return result3250
    }

    fun dump3250(
        ctx3250: Context,
        side3250: String,
        grayRoiU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        result3250: Result3250,
        name3250: String
    ): String? {
        if (
            roiW3250 <= 0 ||
            roiH3250 <= 0 ||
            grayRoiU83250.size < roiW3250 * roiH3250
        ) {
            Log.w(TAG, "GLOBAL_FIL_DUMP3250 invalid_gray " + side3250)
            return null
        }

        val bmp3250 =
            Bitmap.createBitmap(
                roiW3250,
                roiH3250,
                Bitmap.Config.ARGB_8888
            )

        val pixels3250 = IntArray(roiW3250 * roiH3250)

        for (i3250 in pixels3250.indices) {
            val g3250 = grayRoiU83250[i3250].toInt() and 0xFF
            pixels3250[i3250] = Color.rgb(g3250, g3250, g3250)
        }

        bmp3250.setPixels(
            pixels3250,
            0,
            roiW3250,
            0,
            0,
            roiW3250,
            roiH3250
        )

        val canvas3250 = Canvas(bmp3250)

        fun stroke3250(color3250: Int, width3250: Float): Paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = color3250
                style = Paint.Style.STROKE
                strokeWidth = width3250
            }

        fun fill3250(color3250: Int): Paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = color3250
                style = Paint.Style.FILL
            }

        val pEvidence3250 = stroke3250(Color.WHITE, 1.0f)
        val pInitial3250 = stroke3250(Color.YELLOW, 2.0f)
        val pFinal3250 = stroke3250(Color.GREEN, 2.4f)
        val pLeft3250 = fill3250(Color.CYAN)
        val pRight3250 = fill3250(Color.MAGENTA)
        val pText3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 14f
                style = Paint.Style.FILL
            }

        evidencePolys3250.forEach { poly3250 ->
            drawPath3250(
                canvas3250,
                poly3250.pointsLocal,
                pEvidence3250,
                false
            )
        }

        drawPath3250(
            canvas3250,
            result3250.initialFilPtsPx3250,
            pInitial3250,
            true
        )

        drawPath3250(
            canvas3250,
            result3250.transformedFilPtsPx3250,
            pFinal3250,
            true
        )

        result3250.v8Left3250?.let {
            canvas3250.drawCircle(it.x, it.y, 4.0f, pLeft3250)
        }

        result3250.v8Right3250?.let {
            canvas3250.drawCircle(it.x, it.y, 4.0f, pRight3250)
        }

        val lines3250 =
            listOf(
                "GLOBAL FIL " + side3250 + " - AUDIT ONLY",
                "WHITE=edge  YELLOW=V9 seed  GREEN=global V10",
                "scale=" + fmt43250(result3250.scalePxPerMm3250) + " px/mm",
                "tx=" + fmt23250(result3250.txPx3250) +
                        " ty=" + fmt23250(result3250.tyPx3250) + " px",
                "rot=" + fmt33250(result3250.rotationDeg3250) + " deg",
                "cov=" + fmt33250(result3250.coverage3250) +
                        " sectors=" + result3250.supportedSectorCount3250 + "/4",
                "med=" + fmt23250(result3250.trimmedMedianPx3250) +
                        " p80=" + fmt23250(result3250.p80Px3250) + " px",
                "evidence=" + result3250.evidencePointCount3250 +
                        " candidates=" + result3250.candidateCount3250,
                "reason=" + result3250.reason3250
            )

        var y3250 = 18f
        for (line3250 in lines3250) {
            canvas3250.drawText(line3250, 8f, y3250, pText3250)
            y3250 += 16f
        }

        val uri3250 =
            EdgeMapPolylineDebugRenderer3250
                .saveBitmapToGallery3250(
                    ctx3250,
                    bmp3250,
                    name3250
                )

        Log.d(
            TAG,
            "GLOBAL_FIL_DUMP3250[" + side3250 + "] name=" +
                    name3250 + " uri=" + uri3250
        )

        bmp3250.recycle()
        return uri3250
    }

    private fun scoreCandidate3250(
        transformedFil3250: List<PointF>,
        evidence3250: List<PointF>,
        center3250: PointF,
        supportTolPx3250: Float
    ): Score3250 {
        if (transformedFil3250.isEmpty() || evidence3250.isEmpty()) {
            return Score3250(
                0f,
                Float.POSITIVE_INFINITY,
                Float.POSITIVE_INFINITY,
                0
            )
        }

        val distances3250 = ArrayList<Float>(transformedFil3250.size)
        val sectorSupport3250 = intArrayOf(0, 0, 0, 0)
        val sectorTotal3250 = intArrayOf(0, 0, 0, 0)
        var supported3250 = 0

        for (p3250 in transformedFil3250) {
            var bestD23250 = Float.POSITIVE_INFINITY

            for (e3250 in evidence3250) {
                val dx3250 = p3250.x - e3250.x
                val dy3250 = p3250.y - e3250.y
                val d23250 = dx3250 * dx3250 + dy3250 * dy3250

                if (d23250 < bestD23250) {
                    bestD23250 = d23250
                }
            }

            val d3250 =
                if (bestD23250.isFinite()) {
                    sqrt(bestD23250.toDouble()).toFloat()
                } else {
                    Float.POSITIVE_INFINITY
                }

            distances3250 += d3250

            val dxCenter3250 = p3250.x - center3250.x
            val dyCenter3250 = p3250.y - center3250.y

            val sector3250 =
                if (abs(dxCenter3250) >= abs(dyCenter3250)) {
                    if (dxCenter3250 < 0f) 0 else 1
                } else {
                    if (dyCenter3250 < 0f) 2 else 3
                }

            sectorTotal3250[sector3250]++

            if (d3250 <= supportTolPx3250) {
                supported3250++
                sectorSupport3250[sector3250]++
            }
        }

        val finiteSorted3250 =
            distances3250.filter { it.isFinite() }.sorted()

        if (finiteSorted3250.isEmpty()) {
            return Score3250(
                0f,
                Float.POSITIVE_INFINITY,
                Float.POSITIVE_INFINITY,
                0
            )
        }

        val keepCount3250 =
            max(
                1,
                (finiteSorted3250.size * TRIM_KEEP_FRACTION_3250)
                    .roundToInt()
                    .coerceAtMost(finiteSorted3250.size)
            )

        val trimmed3250 =
            finiteSorted3250.take(keepCount3250)

        val sectorCount3250 =
            (0..3).count { idx3250 ->
                sectorTotal3250[idx3250] > 0 &&
                        sectorSupport3250[idx3250].toFloat() /
                        sectorTotal3250[idx3250].toFloat() >= 0.15f
            }

        return Score3250(
            coverage3250 =
                supported3250.toFloat() /
                        transformedFil3250.size.toFloat(),
            trimmedMedianPx3250 =
                percentile3250(trimmed3250, 0.50f),
            p80Px3250 =
                percentile3250(finiteSorted3250, 0.80f),
            supportedSectorCount3250 =
                sectorCount3250
        )
    }

    private fun transformFil3250(
        filMm3250: List<PointF>,
        baseCenterMm3250: PointF,
        targetCenterPx3250: PointF,
        scale3250: Float,
        rotationDeg3250: Float
    ): List<PointF> {
        val rad3250 =
            Math.toRadians(rotationDeg3250.toDouble())

        val c3250 = cos(rad3250).toFloat()
        val s3250 = sin(rad3250).toFloat()

        return filMm3250.map { p3250 ->
            val bx3250 = p3250.x
            val by3250 = -p3250.y
            val dx3250 = bx3250 - baseCenterMm3250.x
            val dy3250 = by3250 - baseCenterMm3250.y

            PointF(
                targetCenterPx3250.x +
                        scale3250 *
                        (dx3250 * c3250 - dy3250 * s3250),
                targetCenterPx3250.y +
                        scale3250 *
                        (dx3250 * s3250 + dy3250 * c3250)
            )
        }
    }

    private fun sampleEvenly3250(
        points3250: List<PointF>,
        maxCount3250: Int
    ): List<PointF> {
        if (points3250.size <= maxCount3250 || maxCount3250 <= 0) {
            return points3250
        }

        val out3250 = ArrayList<PointF>(maxCount3250)

        for (i3250 in 0 until maxCount3250) {
            val index3250 =
                (
                        i3250.toLong() *
                                (points3250.size - 1).toLong() /
                                (maxCount3250 - 1).coerceAtLeast(1).toLong()
                        )
                    .toInt()
                    .coerceIn(0, points3250.lastIndex)

            out3250 += points3250[index3250]
        }

        return out3250
    }

    private fun percentile3250(
        values3250: List<Float>,
        fraction3250: Float
    ): Float {
        val clean3250 =
            values3250.filter { it.isFinite() }.sorted()

        if (clean3250.isEmpty()) {
            return Float.POSITIVE_INFINITY
        }

        val index3250 =
            ((clean3250.size - 1) * fraction3250.coerceIn(0f, 1f))
                .roundToInt()
                .coerceIn(0, clean3250.lastIndex)

        return clean3250[index3250]
    }

    private fun bbox3250(points3250: List<PointF>): FloatArray? {
        if (points3250.isEmpty()) return null

        var minX3250 = Float.POSITIVE_INFINITY
        var minY3250 = Float.POSITIVE_INFINITY
        var maxX3250 = Float.NEGATIVE_INFINITY
        var maxY3250 = Float.NEGATIVE_INFINITY

        for (p3250 in points3250) {
            if (!p3250.x.isFinite() || !p3250.y.isFinite()) continue

            minX3250 = min(minX3250, p3250.x)
            minY3250 = min(minY3250, p3250.y)
            maxX3250 = max(maxX3250, p3250.x)
            maxY3250 = max(maxY3250, p3250.y)
        }

        if (
            !minX3250.isFinite() ||
            !minY3250.isFinite() ||
            !maxX3250.isFinite() ||
            !maxY3250.isFinite()
        ) {
            return null
        }

        return floatArrayOf(
            minX3250,
            minY3250,
            maxX3250,
            maxY3250
        )
    }

    private fun drawPath3250(
        canvas3250: Canvas,
        pts3250: List<PointF>,
        paint3250: Paint,
        close3250: Boolean
    ) {
        if (pts3250.size < 2) return

        for (i3250 in 1 until pts3250.size) {
            canvas3250.drawLine(
                pts3250[i3250 - 1].x,
                pts3250[i3250 - 1].y,
                pts3250[i3250].x,
                pts3250[i3250].y,
                paint3250
            )
        }

        if (close3250 && pts3250.size > 2) {
            canvas3250.drawLine(
                pts3250.last().x,
                pts3250.last().y,
                pts3250.first().x,
                pts3250.first().y,
                paint3250
            )
        }
    }

    private fun fmt23250(v3250: Float): String =
        if (v3250.isFinite()) {
            String.format(Locale.US, "%.2f", v3250)
        } else {
            "NaN"
        }

    private fun fmt33250(v3250: Float): String =
        if (v3250.isFinite()) {
            String.format(Locale.US, "%.3f", v3250)
        } else {
            "NaN"
        }

    private fun fmt43250(v3250: Float): String =
        if (v3250.isFinite()) {
            String.format(Locale.US, "%.4f", v3250)
        } else {
            "NaN"
        }
}
