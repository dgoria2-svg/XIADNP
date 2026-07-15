@file:Suppress("SameParameterValue", "unused")

package com.dg.precaldnp.facepipeline.fit

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.provider.MediaStore
import android.util.Log
import androidx.core.graphics.createBitmap
import com.dg.precaldnp.facepipeline.common.CommonHole3250
import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import com.dg.precaldnp.facepipeline.common.MetricAuthorityStatus3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Piece 3250 simplificado.
 *
 * Contrato vigente:
 * - recibe FIL ya presentado por seed/scanner/XLine en escala 1.000
 * - recibe px/mm oficial del seed
 * - consume FIRST como evidencia física útil para gauge/contacto
 * - SECOND queda sólo como auditoría visual; no participa del gauge
 * - no usa clasificación inner/outer para decidir DY
 * - no recalcula escala y no busca dx
 * - sólo evalúa dy/rot pequeña por banda virtual 0.95 -> 1.00 dentro de FIRST
 * - las sourcePolysFull que autorizaron el ancho se auditan en corredor 0.98 -> 1.02
 * - si FIRST aporta top/bottom estructural, el FIL 1.00 debe quedar dentro
 * - dibujos siempre: input y output solamente
 */
data class PieceInHoleSeedPose3250(
    val dx3250: Float,
    val dy3250: Float,
    val rotDeg3250: Float,
    val scale3250: Float = 1f,
    val accepted3250: Boolean = true,
    val reason3250: String = "piece_seed",
    val filSeedLocal3250: List<PointF> = emptyList(),
    val windows3250: List<PieceSeedWindowDebug3250> = emptyList(),
    val hits3250: List<PieceSeedHitDebug3250> = emptyList(),
    val nasalHits3250: Int = 0,
    val temporalHits3250: Int = 0,
    val bottomHits3250: Int = 0,
    val topHits3250: Int = 0,
    val xGateNasalX3250: Float = Float.NaN,
    val xGateTemporalX3250: Float = Float.NaN,
    val midlineXLocal3250: Float = Float.NaN
)

data class PieceSeedWindowDebug3250(
    val sector3250: String,
    val rect3250: RectF,
    val verticalScan3250: Boolean,
    val expectedSide3250: Float
)

data class PieceSeedHitDebug3250(
    val sector3250: String,
    val point3250: PointF,
    val expected3250: PointF,
    val accepted3250: Boolean,
    val rejectReason3250: String
)

class PieceInHoleFitInput3250(
    val ctx3250: Context? = null,
    val eye3250: DnpEyeLabel3250,
    val filPresentedLocal3250: List<PointF>,
    val filPtsMm3250: List<PointF> = emptyList(),
    val filCenterMm3250: PointF = PointF(0f, 0f),
    val seedPose3250: PieceInHoleSeedPose3250,
    val rimInput3250: CommonHole3250?,
    val officialEdgeU83250: ByteArray?,
    val anatomyHardMaskU83250: ByteArray? = null,
    val seedInjectionPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
    val periocularPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
    val protectedNasalFromSeed3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
    val evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    val requiredWidthPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    val holeEvidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    val pupilLocal3250: PointF?,
    val grayRoiU83250: ByteArray? = null,
    val pxPerMmSeed3250: Float,
    val hboxMm3250: Float,
    val vboxMm3250: Float
)

data class PieceInHoleFitResult3250(
    val eye3250: DnpEyeLabel3250,
    val ptsLocal3250: List<PointF>,
    val bboxLocal3250: RectF,
    val dx3250: Float,
    val dy3250: Float,
    val rotDeg3250: Float,
    val scale3250: Float,
    val pxPerMm3250: Float,
    val coverage3250: Float,
    val medianDist3250: Float,
    val p90Dist3250: Float,
    val nasalSupport3250: Float,
    val temporalSupport3250: Float,
    val bottomSupport3250: Float,
    val topSupport3250: Float,
    val valid3250: Boolean,
    val metricValid3250: Boolean,
    val status3250: MetricAuthorityStatus3250,
    val reason3250: String
)

object PieceInHoleFit3250 {
    private const val TAG = "DnpFacePipeline3250"

    private const val MAX_EVIDENCE_POINTS_3250 = 1400
    private const val MAX_FIL_SAMPLES_3250 = 400

    private const val GAUGE_095_SCALE_3250 = 0.95f
    private const val OFFICIAL_100_SCALE_3250 = 1.000f
    // Auditoría visual pasiva.
// No participa del score, movimiento, validación ni autoridad métrica.
    private const val AUDIT_FIL_098_SCALE_3250 = 0.98f
    private const val AUDIT_FIL_102_SCALE_3250 = 1.02f

    private const val GAUGE_095_CONTACT_TOL_PX_3250 = 3.0f
    private const val OFFICIAL_100_SUPPORT_TOL_PX_3250 = 4.5f
    private const val REPORT_SUPPORT_TOL_PX_3250 = 6.0f
    private const val VERTICAL_LIMIT_X_TOL_PX_3250 = 4.0f
    private const val VERTICAL_LIMIT_Y_TOL_PX_3250 = 2.0f
    private const val MIN_VERTICAL_LIMIT_POINTS_3250 = 6
    private const val MIN_VERTICAL_LIMIT_SPAN_PX_3250 = 12.0f
    private const val MIN_VERTICAL_LIMIT_SPAN_FRAC_3250 = 0.12f

    private val ROT_VALUES_SMALL_3250 = floatArrayOf(
        -1.5f, -1.25f, -1.0f, -0.75f, -0.5f, 0f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f
    )

    fun run(input3250: PieceInHoleFitInput3250): PieceInHoleFitResult3250 {
        val eye3250 = input3250.eye3250

        val seedCandidate3250 = PoseCandidate3250(
            dx3250 = 0f,
            dy3250 = 0f,
            rotDeg3250 = 0f,
            scale3250 = OFFICIAL_100_SCALE_3250
        )

        val firstPolys3250 =
            input3250.evidencePolys3250

        val requiredWidthPolyPts3250 =
            input3250.requiredWidthPolys3250.map { poly3250 ->
                poly3250.pointsLocal.filter { p3250 ->
                    p3250.x.isFinite() &&
                            p3250.y.isFinite() &&
                            !hardMaskHit3250(input3250, p3250)
                }
            }

        val requiredWidthSourceOk3250 =
            requiredWidthPolyPts3250.isNotEmpty() &&
                    requiredWidthPolyPts3250.all { polyPts3250 ->
                        polyPts3250.isNotEmpty()
                    }

        // Second queda sólo como auditoría visual.
        // El gauge 0.95 -> 1.00 se evalúa dentro de FIRST.
        val secondAuditPolys3250 =
            input3250.holeEvidencePolys3250

        val firstGaugePts3250 =
            observedUsefulPoints3250(
                evidencePolys3250 = firstPolys3250,
                input3250 = input3250
            )

        val pxmmOk3250 =
            input3250.pxPerMmSeed3250.isFinite() &&
                    input3250.pxPerMmSeed3250 > 1e-6f

        val filOk3250 = input3250.filPresentedLocal3250.size >= 8


        Log.d(
            TAG,
            "PIECE_IN_HOLE_FIT_START3250[${eye3250.wireName3250}] " +
                    "mode=DY_ROT_SMALL_095_100 " +
                    "seedDx=0.0 seedDy=0.0 seedRot=0.0 seedScale=1.000 " +
                    "pxmmSeed=${fmt33250(input3250.pxPerMmSeed3250)} " +
                    "firstPolys=${firstPolys3250.size} " +
                    "secondAuditPolys=${secondAuditPolys3250.size} " +
                    "gaugePolys=${firstPolys3250.size} " +
                    "gaugePts=${firstGaugePts3250.size} " +
                    "requiredPolys=${requiredWidthPolyPts3250.size} " +
                    "requiredPts=${requiredWidthPolyPts3250.sumOf { it.size }} " +
                    "requiredSourceOk=$requiredWidthSourceOk3250 " +
                    "filPts=${input3250.filPresentedLocal3250.size} " +
                    "source=first_fragments_only secondUsed=false " +
                    "drawings=input_output_always"
        )

        logSeed3250(input3250)

        dumpPieceInput3250(input3250, firstPolys3250, secondAuditPolys3250)

        if (!filOk3250) {
            return result3250(
                input3250 = input3250,
                candidate3250 = seedCandidate3250,
                innerPts3250 = firstGaugePts3250,
                dyAccepted3250 = false,
                reason3250 = "insufficient_fil",
                selectedDyBand3250 = null
            )
        }

        val dyBandSourceOk3250 =
            firstGaugePts3250.size >= 8

        Log.d(
            TAG,
            "PIECE_DY_BAND_SOURCE3250[${eye3250.wireName3250}] " +
                    "firstPolys=${firstPolys3250.size} " +
                    "secondAuditPolys=${secondAuditPolys3250.size} " +
                    "gaugePolys=${firstPolys3250.size} " +
                    "gaugePts=${firstGaugePts3250.size} " +
                    "source=first_fragments_only " +
                    "secondUsed=false"
        )

        val dyValues3250 = floatArrayOf(
            -4f, -2f,
            0f,
            2f, 4f, 6f, 8f, 10f, 12f
        )

        val minOfficialSupportPts3250 =
            max(6, min(14, firstGaugePts3250.size / 12))

        val minBetweenPts3250 =
            max(4, min(10, firstGaugePts3250.size / 18))

        fun dyBandEval3250(
            dy3250: Float,
            rotDeg3250: Float
        ): DyBandEval3250 {
            val gauge095Candidate3250 = seedCandidate3250.copy(
                dx3250 = 0f,
                dy3250 = dy3250,
                rotDeg3250 = rotDeg3250,
                scale3250 = GAUGE_095_SCALE_3250
            )

            val official100Candidate3250 = seedCandidate3250.copy(
                dx3250 = 0f,
                dy3250 = dy3250,
                rotDeg3250 = rotDeg3250,
                scale3250 = OFFICIAL_100_SCALE_3250
            )

            val gauge095Fil3250 = downsample3250(
                transform3250(input3250.filPresentedLocal3250, gauge095Candidate3250),
                MAX_FIL_SAMPLES_3250
            )

            val official100Fil3250 = downsample3250(
                transform3250(input3250.filPresentedLocal3250, official100Candidate3250),
                MAX_FIL_SAMPLES_3250
            )
            fun requiredPointExplained3250(p3250: PointF): Boolean {
                val dGauge0953250 =
                    nearestDistance3250(p3250, gauge095Fil3250)

                val dOfficial1003250 =
                    nearestDistance3250(p3250, official100Fil3250)

                val insideOfficial1003250 =
                    pointInPolygon3250(p3250, official100Fil3250)

                val insideGauge0953250 =
                    pointInPolygon3250(p3250, gauge095Fil3250)

                val nearOfficialBoundary3250 =
                    dOfficial1003250 <= OFFICIAL_100_SUPPORT_TOL_PX_3250

                return (insideOfficial1003250 || nearOfficialBoundary3250) &&
                        !insideGauge0953250 &&
                        dGauge0953250 > GAUGE_095_CONTACT_TOL_PX_3250
            }

            val requiredWidthTotalPts3250 =
                requiredWidthPolyPts3250.sumOf { it.size }

            val requiredWidthExplainedPts3250 =
                requiredWidthPolyPts3250.sumOf { polyPts3250 ->
                    polyPts3250.count { p3250 ->
                        requiredPointExplained3250(p3250)
                    }
                }

            val requiredWidthExplained3250 =
                requiredWidthSourceOk3250 &&
                        requiredWidthPolyPts3250.all { polyPts3250 ->
                            polyPts3250.all { p3250 ->
                                requiredPointExplained3250(p3250)
                            }
                        }

            val verticalLimits3250 =
                checkVerticalLimits3250(
                    observedPts3250 = firstGaugePts3250,
                    officialFil3250 = official100Fil3250,
                    eye3250 = eye3250
                )

            var gauge095ContactPts3250 = 0
            var official100SupportPts3250 = 0
            var between095100Pts3250 = 0

            val officialDistances3250 = ArrayList<Float>()

            firstGaugePts3250.forEach { p3250 ->
                val dGauge0953250 = nearestDistance3250(p3250, gauge095Fil3250)
                val dOfficial1003250 = nearestDistance3250(p3250, official100Fil3250)

                val insideOfficial1003250 =
                    pointInPolygon3250(p3250, official100Fil3250)

                val insideGauge0953250 =
                    pointInPolygon3250(p3250, gauge095Fil3250)

                val nearOfficialBoundary3250 =
                    dOfficial1003250 <= 1.5f

                val inPhysicalBand3250 =
                    (insideOfficial1003250 || nearOfficialBoundary3250) &&
                            !insideGauge0953250

                if (!inPhysicalBand3250) {
                    return@forEach
                }

                officialDistances3250 += dOfficial1003250

                val gaugeHit3250 =
                    dGauge0953250 <= GAUGE_095_CONTACT_TOL_PX_3250

                val officialHit3250 =
                    dOfficial1003250 <= OFFICIAL_100_SUPPORT_TOL_PX_3250

                if (gaugeHit3250) gauge095ContactPts3250++
                if (officialHit3250) official100SupportPts3250++
                if (officialHit3250 && !gaugeHit3250) between095100Pts3250++
            }

            val coverage3250 =
                if (firstGaugePts3250.isEmpty()) {
                    0f
                } else {
                    official100SupportPts3250.toFloat() / firstGaugePts3250.size.toFloat()
                }

            val minCoverage3250 =
                0.10f

            val maxGauge095ContactPts3250 =
                max(2, (official100SupportPts3250 * 0.35f).roundToInt())

            val valid3250 =
                dyBandSourceOk3250 &&
                        requiredWidthSourceOk3250 &&
                        verticalLimits3250.insideTop3250 &&
                        verticalLimits3250.insideBottom3250 &&
                        official100SupportPts3250 >= minOfficialSupportPts3250 &&
                        between095100Pts3250 >= minBetweenPts3250 &&
                        coverage3250 >= minCoverage3250 &&
                        gauge095ContactPts3250 <= maxGauge095ContactPts3250

            val reason3250 = when {
                !dyBandSourceOk3250 ->
                    "piece_dy_band_source_insufficient"

                !requiredWidthSourceOk3250 ->
                    "required_width_sources_missing"

                !verticalLimits3250.insideTop3250 ->
                    "fil_crosses_top_boundary"

                !verticalLimits3250.insideBottom3250 ->
                    "fil_crosses_bottom_boundary"

                official100SupportPts3250 < minOfficialSupportPts3250 ->
                    "official_100_support_low"

                between095100Pts3250 < minBetweenPts3250 ->
                    "between_095_100_low"

                coverage3250 < minCoverage3250 ->
                    "coverage_low"

                gauge095ContactPts3250 > maxGauge095ContactPts3250 ->
                    "gauge_095_contact_high"

                else ->
                    "ok_between_095_100"
            }


            return DyBandEval3250(
                dy3250 = dy3250,
                rotDeg3250 = rotDeg3250,
                gauge095ContactPts3250 = gauge095ContactPts3250,
                official100SupportPts3250 = official100SupportPts3250,
                between095100Pts3250 = between095100Pts3250,
                officialCoverage3250 = coverage3250,
                officialMedian3250 = percentile3250(officialDistances3250, 0.50f),
                officialP903250 = percentile3250(officialDistances3250, 0.90f),
                requiredWidthTotalPts3250 = requiredWidthTotalPts3250,
                requiredWidthExplainedPts3250 = requiredWidthExplainedPts3250,
                requiredWidthExplained3250 = requiredWidthExplained3250,
                topPresent3250 = verticalLimits3250.topPresent3250,
                bottomPresent3250 = verticalLimits3250.bottomPresent3250,
                insideTop3250 = verticalLimits3250.insideTop3250,
                insideBottom3250 = verticalLimits3250.insideBottom3250,
                valid3250 = valid3250,
                reason3250 = reason3250
            )
        }

        val dyBandEvals3250 =
            dyValues3250.flatMap { dy3250 ->
                ROT_VALUES_SMALL_3250.map { rotDeg3250 ->
                    dyBandEval3250(
                        dy3250 = dy3250,
                        rotDeg3250 = rotDeg3250
                    )
                }
            }

        dyBandEvals3250.forEach { e3250 ->
            Log.d(
                TAG,
                "PIECE_DY_BAND_095_1003250[${eye3250.wireName3250}] " +
                        "dy=${fmt13250(e3250.dy3250)} " +
                        "gauge095Contact=${e3250.gauge095ContactPts3250} " +
                        "official100Support=${e3250.official100SupportPts3250} " +
                        "between095100=${e3250.between095100Pts3250} " +
                        "coverage=${fmt33250(e3250.officialCoverage3250)} " +
                        "median=${fmt13250(e3250.officialMedian3250)} " +
                        "p90=${fmt13250(e3250.officialP903250)} " +
                        "requiredWidth=${e3250.requiredWidthExplainedPts3250}/${e3250.requiredWidthTotalPts3250} " +
                        "requiredOk=${e3250.requiredWidthExplained3250} " +
                        "top=${e3250.topPresent3250}/${e3250.insideTop3250} " +
                        "bottom=${e3250.bottomPresent3250}/${e3250.insideBottom3250} " +
                        "valid=${e3250.valid3250} " +
                        "reason=${e3250.reason3250}"
            )
        }

        val validDyBands3250 =
            dyBandEvals3250.filter { it.valid3250 }

        val maxOfficialSupport3250 =
            validDyBands3250.maxOfOrNull { it.official100SupportPts3250 } ?: 0

        val maxBetween3250 =
            validDyBands3250.maxOfOrNull { it.between095100Pts3250 } ?: 0

        val maxCoverage3250 =
            validDyBands3250.maxOfOrNull { it.officialCoverage3250 } ?: 0f

        val strongDyBands3250 =
            validDyBands3250.filter { e3250 ->
                e3250.official100SupportPts3250 >= (maxOfficialSupport3250 * 0.60f).roundToInt() &&
                        e3250.between095100Pts3250 >= (maxBetween3250 * 0.60f).roundToInt() &&
                        e3250.officialCoverage3250 >= maxCoverage3250 * 0.60f
            }

        val selectedDyBand3250 =
            (strongDyBands3250.ifEmpty { validDyBands3250 })
                .sortedWith(
                    compareBy<DyBandEval3250> { abs(it.dy3250) }
                        .thenBy { abs(it.rotDeg3250) }
                        .thenBy { it.gauge095ContactPts3250 }
                        .thenBy { if (it.officialMedian3250.isFinite()) it.officialMedian3250 else Float.MAX_VALUE }
                        .thenBy { if (it.officialP903250.isFinite()) it.officialP903250 else Float.MAX_VALUE }
                        .thenByDescending { it.between095100Pts3250 }
                        .thenByDescending { it.official100SupportPts3250 }
                )
                .firstOrNull()
                ?: dyBandEvals3250.firstOrNull { abs(it.dy3250) <= 0.001f }
                ?: DyBandEval3250(
                    dy3250 = 0f,
                    rotDeg3250 = 0f,
                    gauge095ContactPts3250 = 0,
                    official100SupportPts3250 = 0,
                    between095100Pts3250 = 0,
                    officialCoverage3250 = 0f,
                    officialMedian3250 = Float.NaN,
                    officialP903250 = Float.NaN,
                    requiredWidthTotalPts3250 = requiredWidthPolyPts3250.sumOf { it.size },
                    requiredWidthExplainedPts3250 = 0,
                    requiredWidthExplained3250 = false,
                    topPresent3250 = false,
                    bottomPresent3250 = false,
                    insideTop3250 = true,
                    insideBottom3250 = true,
                    valid3250 = false,
                    reason3250 = "no_dy_rot_candidates"
                )
        val dyAccepted3250 = selectedDyBand3250.valid3250
        val selectedDy3250 = if (dyAccepted3250) selectedDyBand3250.dy3250 else 0f
        val selectedRotDeg3250 = if (dyAccepted3250) selectedDyBand3250.rotDeg3250 else 0f

        Log.d(
            TAG,
            "PIECE_DY_BAND_SELECTED3250[${eye3250.wireName3250}] " +
                    "selectedDy=${fmt13250(selectedDy3250)} " +
                    "selectedRot=${fmt13250(selectedRotDeg3250)} " +
                    "accepted=$dyAccepted3250 " +
                    "gauge095Contact=${selectedDyBand3250.gauge095ContactPts3250} " +
                    "official100Support=${selectedDyBand3250.official100SupportPts3250} " +
                    "between095100=${selectedDyBand3250.between095100Pts3250} " +
                    "coverage=${fmt33250(selectedDyBand3250.officialCoverage3250)} " +
                    "requiredWidth=${selectedDyBand3250.requiredWidthExplainedPts3250}/${selectedDyBand3250.requiredWidthTotalPts3250} " +
                    "requiredOk=${selectedDyBand3250.requiredWidthExplained3250} " +
                    "top=${selectedDyBand3250.topPresent3250}/${selectedDyBand3250.insideTop3250} " +
                    "bottom=${selectedDyBand3250.bottomPresent3250}/${selectedDyBand3250.insideBottom3250} " +
                    "reason=${selectedDyBand3250.reason3250}"
        )

        val finalCandidate3250 = seedCandidate3250.copy(
            dx3250 = 0f,
            dy3250 = selectedDy3250,
            rotDeg3250 = selectedRotDeg3250,
            scale3250 = OFFICIAL_100_SCALE_3250
        )

        val reason3250 = when {
            !pxmmOk3250 -> "no_metric_scale"
            !dyBandSourceOk3250 -> "piece_dy_band_source_insufficient"
            dyAccepted3250 -> "ok_piece_dy_rot_first_between_095_100_seed_xline_pxmm"
            else -> selectedDyBand3250.reason3250
        }

        return result3250(
            input3250 = input3250,
            candidate3250 = finalCandidate3250,
            innerPts3250 = firstGaugePts3250,
            dyAccepted3250 = dyAccepted3250,
            reason3250 = reason3250,
            selectedDyBand3250 = selectedDyBand3250
        )
    }

    private fun result3250(
        input3250: PieceInHoleFitInput3250,
        candidate3250: PoseCandidate3250,
        innerPts3250: List<PointF>,
        dyAccepted3250: Boolean,
        reason3250: String,
        selectedDyBand3250: DyBandEval3250?
    ): PieceInHoleFitResult3250 {
        val eye3250 = input3250.eye3250
        val fittedLocal3250 = transform3250(input3250.filPresentedLocal3250, candidate3250)
        val bbox3250 = bbox3250(fittedLocal3250) ?: RectF()

        val pxmmOk3250 =
            input3250.pxPerMmSeed3250.isFinite() &&
                    input3250.pxPerMmSeed3250 > 1e-6f

        val filOk3250 =
            input3250.filPresentedLocal3250.size >= 8 &&
                    fittedLocal3250.size >= 8

        val stats3250 = contactStats3250(
            input3250 = input3250,
            observedPts3250 = innerPts3250,
            fittedLocal3250 = fittedLocal3250
        )

        // Un candidato que no superó los vetos físicos no puede quedar oficial
        // sólo porque el FIL y la escala sean sintácticamente válidos.
        val metricValid3250 = filOk3250 && pxmmOk3250 && dyAccepted3250

        val status3250 =
            if (metricValid3250) {
                MetricAuthorityStatus3250.OFFICIAL_VALID
            } else {
                MetricAuthorityStatus3250.INVALID_PHYSICAL
            }

        val pxmm3250 =
            if (pxmmOk3250) input3250.pxPerMmSeed3250 else Float.NaN

        dumpPieceOutput3250(
            input3250 = input3250,
            fittedLocal3250 = fittedLocal3250,
            metricValid3250 = metricValid3250,
            reason3250 = reason3250
        )

        Log.d(
            TAG,
            "PIECE_IN_HOLE_FIT_SEARCH3250[${eye3250.wireName3250}] " +
                    "searchMode=DY_ROT_SMALL_095_100 " +
                    "dxRange=0 rotRange=-1.5..1.5 scaleRange=1.000 dyRange=-4..12 " +
                    "selectedDy=${fmt13250(candidate3250.dy3250)} " +
                    "dyAccepted=$dyAccepted3250 " +
                    "gauge095Contact=${selectedDyBand3250?.gauge095ContactPts3250 ?: 0} " +
                    "official100Support=${selectedDyBand3250?.official100SupportPts3250 ?: 0} " +
                    "between095100=${selectedDyBand3250?.between095100Pts3250 ?: 0} " +
                    "requiredWidth=${selectedDyBand3250?.requiredWidthExplainedPts3250 ?: 0}/" +
                    "${selectedDyBand3250?.requiredWidthTotalPts3250 ?: 0} " +
                    "requiredOk=${selectedDyBand3250?.requiredWidthExplained3250 ?: false} " +
                    "top=${selectedDyBand3250?.topPresent3250 ?: false}/" +
                    "${selectedDyBand3250?.insideTop3250 ?: true} " +
                    "bottom=${selectedDyBand3250?.bottomPresent3250 ?: false}/" +
                    "${selectedDyBand3250?.insideBottom3250 ?: true} " +
                    "reason=$reason3250"
        )

        Log.d(
            TAG,
            "PIECE_IN_HOLE_FIT_RESULT3250[${eye3250.wireName3250}] " +
                    "dx=${fmt13250(candidate3250.dx3250)} " +
                    "dy=${fmt13250(candidate3250.dy3250)} " +
                    "rot=${fmt13250(candidate3250.rotDeg3250)} " +
                    "scale=${fmt33250(candidate3250.scale3250)} " +
                    "pxmm=${fmt33250(pxmm3250)} pxmmSource=SEED_XLINE_HBOX " +
                    "coverage=${fmt33250(stats3250.coverage3250)} " +
                    "median=${fmt13250(stats3250.median3250)} " +
                    "p90=${fmt13250(stats3250.p903250)} " +
                    "nasalSupport=${fmt33250(stats3250.nasalSupport3250)} " +
                    "temporalSupport=${fmt33250(stats3250.temporalSupport3250)} " +
                    "bottomSupport=${fmt33250(stats3250.bottomSupport3250)} " +
                    "topSupport=${fmt33250(stats3250.topSupport3250)} " +
                    "valid=$metricValid3250 metricValid=$metricValid3250 " +
                    "status=$status3250 reason=$reason3250"
        )

        Log.d(
            TAG,
            "PIECE_OFFICIAL_VALIDATION3250[${eye3250.wireName3250}] " +
                    "contract=piece_dy_rot_small_scale_locked "  +
                    "filScale=1.000 pxmmSeedOk=$pxmmOk3250 " +
                    "dyAccepted=$dyAccepted3250 " +
                    "classificationUsed=top_bottom_containment_only " +
                    "contactSource=first_fragments_only " +
                    "requiredWidthSource=radial_selected_source_polys_full " +
                    "requiredWidthOk=${selectedDyBand3250?.requiredWidthExplained3250 ?: false} " +
                    "top=${selectedDyBand3250?.topPresent3250 ?: false}/" +
                    "${selectedDyBand3250?.insideTop3250 ?: true} " +
                    "bottom=${selectedDyBand3250?.bottomPresent3250 ?: false}/" +
                    "${selectedDyBand3250?.insideBottom3250 ?: true} " +
                    "secondUsed=false " +
                    "drawings=input_output_only " +
                    "metricValid=$metricValid3250 status=$status3250"
        )

        return PieceInHoleFitResult3250(
            eye3250 = eye3250,
            ptsLocal3250 = fittedLocal3250,
            bboxLocal3250 = bbox3250,
            dx3250 = candidate3250.dx3250,
            dy3250 = candidate3250.dy3250,
            rotDeg3250 = candidate3250.rotDeg3250,
            scale3250 = candidate3250.scale3250,
            pxPerMm3250 = pxmm3250,
            coverage3250 = stats3250.coverage3250,
            medianDist3250 = stats3250.median3250,
            p90Dist3250 = stats3250.p903250,
            nasalSupport3250 = stats3250.nasalSupport3250,
            temporalSupport3250 = stats3250.temporalSupport3250,
            bottomSupport3250 = stats3250.bottomSupport3250,
            topSupport3250 = stats3250.topSupport3250,
            valid3250 = metricValid3250,
            metricValid3250 = metricValid3250,
            status3250 = status3250,
            reason3250 = reason3250
        )
    }

    private data class PoseCandidate3250(
        val dx3250: Float,
        val dy3250: Float,
        val rotDeg3250: Float,
        val scale3250: Float
    )

    private data class DyBandEval3250(
        val dy3250: Float,
        val rotDeg3250: Float,
        val gauge095ContactPts3250: Int,
        val official100SupportPts3250: Int,
        val between095100Pts3250: Int,
        val officialCoverage3250: Float,
        val officialMedian3250: Float,
        val officialP903250: Float,
        val requiredWidthTotalPts3250: Int,
        val requiredWidthExplainedPts3250: Int,
        val requiredWidthExplained3250: Boolean,
        val topPresent3250: Boolean,
        val bottomPresent3250: Boolean,
        val insideTop3250: Boolean,
        val insideBottom3250: Boolean,
        val valid3250: Boolean,
        val reason3250: String
    )

    private data class ContactStats3250(
        val coverage3250: Float,
        val median3250: Float,
        val p903250: Float,
        val nasalSupport3250: Float,
        val temporalSupport3250: Float,
        val bottomSupport3250: Float,
        val topSupport3250: Float
    )

    private data class VerticalLimitCheck3250(
        val topPresent3250: Boolean,
        val bottomPresent3250: Boolean,
        val insideTop3250: Boolean,
        val insideBottom3250: Boolean
    )

    /**
     * FIRST superior/inferior no puntúa la pose: cuando existe como arco
     * estructural funciona como límite del hueco. La comparación es local en X
     * para conservar inclinación y forma; no usa un minY/maxY global.
     */
    private fun checkVerticalLimits3250(
        observedPts3250: List<PointF>,
        officialFil3250: List<PointF>,
        eye3250: DnpEyeLabel3250
    ): VerticalLimitCheck3250 {
        val filBox3250 = bbox3250(officialFil3250)
            ?: return VerticalLimitCheck3250(
                topPresent3250 = false,
                bottomPresent3250 = false,
                insideTop3250 = true,
                insideBottom3250 = true
            )

        val topObserved3250 = observedPts3250.filter { p3250 ->
            sectorOfPoint3250(p3250, filBox3250, eye3250) == "TOP"
        }

        val bottomObserved3250 = observedPts3250.filter { p3250 ->
            sectorOfPoint3250(p3250, filBox3250, eye3250) == "BOTTOM"
        }

        fun xSpan3250(pts3250: List<PointF>): Float {
            if (pts3250.isEmpty()) return 0f
            val minX3250 = pts3250.minOf { it.x }
            val maxX3250 = pts3250.maxOf { it.x }
            return maxX3250 - minX3250
        }

        val minSpan3250 = max(
            MIN_VERTICAL_LIMIT_SPAN_PX_3250,
            filBox3250.width() * MIN_VERTICAL_LIMIT_SPAN_FRAC_3250
        )

        val topPresent3250 =
            topObserved3250.size >= MIN_VERTICAL_LIMIT_POINTS_3250 &&
                    xSpan3250(topObserved3250) >= minSpan3250

        val bottomPresent3250 =
            bottomObserved3250.size >= MIN_VERTICAL_LIMIT_POINTS_3250 &&
                    xSpan3250(bottomObserved3250) >= minSpan3250

        val insideTop3250 =
            !topPresent3250 || topObserved3250.all { observed3250 ->
                val localFil3250 = officialFil3250.filter { fil3250 ->
                    abs(fil3250.x - observed3250.x) <= VERTICAL_LIMIT_X_TOL_PX_3250
                }

                if (localFil3250.isEmpty()) {
                    false
                } else {
                    // En imagen Y crece hacia abajo. El FIL no puede superar
                    // el límite superior hacia arriba.
                    val filTopY3250 = localFil3250.minOf { it.y }
                    filTopY3250 >= observed3250.y - VERTICAL_LIMIT_Y_TOL_PX_3250
                }
            }

        val insideBottom3250 =
            !bottomPresent3250 || bottomObserved3250.all { observed3250 ->
                val localFil3250 = officialFil3250.filter { fil3250 ->
                    abs(fil3250.x - observed3250.x) <= VERTICAL_LIMIT_X_TOL_PX_3250
                }

                if (localFil3250.isEmpty()) {
                    false
                } else {
                    // El FIL no puede superar el límite inferior hacia abajo.
                    val filBottomY3250 = localFil3250.maxOf { it.y }
                    filBottomY3250 <= observed3250.y + VERTICAL_LIMIT_Y_TOL_PX_3250
                }
            }

        return VerticalLimitCheck3250(
            topPresent3250 = topPresent3250,
            bottomPresent3250 = bottomPresent3250,
            insideTop3250 = insideTop3250,
            insideBottom3250 = insideBottom3250
        )
    }

    private fun observedUsefulPoints3250(
        evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        input3250: PieceInHoleFitInput3250
    ): List<PointF> {
        val pts3250 = ArrayList<PointF>()

        evidencePolys3250.forEach { poly3250 ->
            poly3250.pointsLocal.forEach { p3250 ->
                if (!p3250.x.isFinite() || !p3250.y.isFinite()) return@forEach
                if (hardMaskHit3250(input3250, p3250)) return@forEach
                pts3250 += p3250
            }
        }

        return downsample3250(pts3250, MAX_EVIDENCE_POINTS_3250)
    }

    private fun contactStats3250(
        input3250: PieceInHoleFitInput3250,
        observedPts3250: List<PointF>,
        fittedLocal3250: List<PointF>
    ): ContactStats3250 {
        if (observedPts3250.isEmpty() || fittedLocal3250.size < 8) {
            return ContactStats3250(
                coverage3250 = 0f,
                median3250 = Float.NaN,
                p903250 = Float.NaN,
                nasalSupport3250 = 0f,
                temporalSupport3250 = 0f,
                bottomSupport3250 = 0f,
                topSupport3250 = 0f
            )
        }

        val fittedSamples3250 = downsample3250(fittedLocal3250, MAX_FIL_SAMPLES_3250)
        val box3250 = bbox3250(fittedLocal3250)

        val distances3250 = ArrayList<Float>()
        val totalBySector3250 = IntArray(4)
        val hitBySector3250 = IntArray(4)

        observedPts3250.forEach { p3250 ->
            val d3250 = nearestDistance3250(p3250, fittedSamples3250)
            distances3250 += d3250

            val sectorIndex3250 = when (sectorOfPoint3250(p3250, box3250, input3250.eye3250)) {
                "NASAL" -> 0
                "TEMPORAL" -> 1
                "BOTTOM" -> 2
                else -> 3
            }

            totalBySector3250[sectorIndex3250]++

            if (d3250 <= REPORT_SUPPORT_TOL_PX_3250) {
                hitBySector3250[sectorIndex3250]++
            }
        }

        fun support3250(index3250: Int): Float =
            if (totalBySector3250[index3250] <= 0) {
                0f
            } else {
                hitBySector3250[index3250].toFloat() / totalBySector3250[index3250].toFloat()
            }

        val totalHits3250 = distances3250.count { it <= REPORT_SUPPORT_TOL_PX_3250 }
        val coverage3250 = totalHits3250.toFloat() / distances3250.size.coerceAtLeast(1).toFloat()

        return ContactStats3250(
            coverage3250 = coverage3250,
            median3250 = percentile3250(distances3250, 0.50f),
            p903250 = percentile3250(distances3250, 0.90f),
            nasalSupport3250 = support3250(0),
            temporalSupport3250 = support3250(1),
            bottomSupport3250 = support3250(2),
            topSupport3250 = support3250(3)
        )
    }

    private fun logSeed3250(input3250: PieceInHoleFitInput3250) {
        val seed3250 = input3250.seedPose3250

        Log.d(
            TAG,
            "PIECE_SEED_OUTPUT3250[${input3250.eye3250.wireName3250}] " +
                    "seedDx=${fmt13250(seed3250.dx3250)} " +
                    "seedDy=${fmt13250(seed3250.dy3250)} " +
                    "seedRot=${fmt13250(seed3250.rotDeg3250)} " +
                    "seedScale=${fmt33250(seed3250.scale3250)} " +
                    "pieceConsumesAsDx=0 pieceConsumesAsRot=0 pieceConsumesAsScale=1.000 " +
                    "xGateAccepted=${seed3250.accepted3250} " +
                    "xGateNasalX=${fmt13250(seed3250.xGateNasalX3250)} " +
                    "xGateTemporalX=${fmt13250(seed3250.xGateTemporalX3250)} " +
                    "nasalHits=${seed3250.nasalHits3250} " +
                    "temporalHits=${seed3250.temporalHits3250} " +
                    "bottomHits=${seed3250.bottomHits3250} " +
                    "topHits=${seed3250.topHits3250} " +
                    "reason=${seed3250.reason3250}"
        )

        val beforeBox3250 = bbox3250(input3250.filPresentedLocal3250)
        val seedBox3250 = bbox3250(seed3250.filSeedLocal3250.ifEmpty { input3250.filPresentedLocal3250 })

        Log.d(
            TAG,
            "GREEN_RED_SCALE_AUDIT3250[${input3250.eye3250.wireName3250}] " +
                    "stage=piece_seed_output " +
                    "scaleSuggested=1.000 scaleApplied=1.000 " +
                    "bboxWBefore=${fmt13250(beforeBox3250?.width() ?: Float.NaN)} " +
                    "bboxWAfter=${fmt13250(seedBox3250?.width() ?: Float.NaN)} " +
                    "bboxHBefore=${fmt13250(beforeBox3250?.height() ?: Float.NaN)} " +
                    "bboxHAfter=${fmt13250(seedBox3250?.height() ?: Float.NaN)} " +
                    "reason=piece_does_not_rescale_seed"
        )
    }

    private fun dumpPieceInput3250(
        input3250: PieceInHoleFitInput3250,
        innerPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        outerPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>
    ) {
        val bmp3250 = baseBitmap3250(input3250) ?: return
        val c3250 = Canvas(bmp3250)
        val box3250 = bbox3250(input3250.filPresentedLocal3250)
        val corridorAudit3250 =
            requiredWidthCorridorAudit3250(
                input3250 = input3250,
                fil1003250 = input3250.filPresentedLocal3250
            )

        // FIRST en gris: contexto observado, sin confundirse con el corredor.
        drawPolys3250(c3250, innerPolys3250, Color.rgb(115, 115, 115), 1.8f)
        // Todas las sourcePolys que autorizaron el ancho comienzan amarillas.
        drawPolys3250(c3250, input3250.requiredWidthPolys3250, Color.YELLOW, 4.0f)
        // Verde: puntos amarillos dentro de 0.98..1.02; curvas: 0.98/1.00/1.02.
        drawCorridorAudit3250(c3250, corridorAudit3250)
        drawPupilAndDirections3250(c3250, input3250)
        drawBox3250(c3250, box3250, Color.WHITE)

        logCorridorAudit3250(
            input3250 = input3250,
            stage3250 = "INPUT",
            audit3250 = corridorAudit3250
        )

        val name3250 = "PIECE_IN_HOLE_INPUT3250_${input3250.eye3250.wireName3250}"
        saveDebug3250(input3250.ctx3250, bmp3250, name3250, exactName3250 = true)

        Log.d(
            TAG,
            "PIECE_DRAWING3250[${input3250.eye3250.wireName3250}] " +
                    "kind=input name=$name3250 " +
                    "firstPolys=${innerPolys3250.size} secondAuditPolys=${outerPolys3250.size} " +
                    "requiredWidthPolys=${input3250.requiredWidthPolys3250.size} " +
                    "filPts=${input3250.filPresentedLocal3250.size} secondUsed=false"
        )
    }

    private fun dumpPieceOutput3250(
        input3250: PieceInHoleFitInput3250,
        fittedLocal3250: List<PointF>,
        metricValid3250: Boolean,
        reason3250: String
    ) {
        val bmp3250 = baseBitmap3250(input3250) ?: return
        val c3250 = Canvas(bmp3250)
        val corridorAudit3250 =
            requiredWidthCorridorAudit3250(
                input3250 = input3250,
                fil1003250 = fittedLocal3250
            )

        // FIRST en gris: contexto observado, sin confundirse con el corredor.
        drawPolys3250(c3250, input3250.evidencePolys3250, Color.rgb(115, 115, 115), 1.8f)
        // Todas las sourcePolys que autorizaron el ancho comienzan amarillas.
        drawPolys3250(c3250, input3250.requiredWidthPolys3250, Color.YELLOW, 4.0f)
        // El output audita el FIL finalmente colocado por Piece.
        drawCorridorAudit3250(c3250, corridorAudit3250)
        drawPupilAndDirections3250(c3250, input3250)

        logCorridorAudit3250(
            input3250 = input3250,
            stage3250 = "OUTPUT",
            audit3250 = corridorAudit3250
        )

        val name3250 = "PIECE_IN_HOLE_OUTPUT3250_${input3250.eye3250.wireName3250}"
        saveDebug3250(input3250.ctx3250, bmp3250, name3250, exactName3250 = true)

        Log.d(
            TAG,
            "PIECE_DRAWING3250[${input3250.eye3250.wireName3250}] " +
                    "kind=output name=$name3250 " +
                    "requiredWidthPolys=${input3250.requiredWidthPolys3250.size} " +
                    "filPts=${fittedLocal3250.size} metricValid=$metricValid3250 " +
                    "reason=$reason3250"
        )
    }

    private fun hardMaskHit3250(input3250: PieceInHoleFitInput3250, p3250: PointF): Boolean {
        val mask3250 = input3250.anatomyHardMaskU83250 ?: return false
        val rim3250 = input3250.rimInput3250 ?: return false
        val w3250 = rim3250.roiW3250
        val h3250 = rim3250.roiH3250

        if (w3250 <= 0 || h3250 <= 0 || mask3250.size < w3250 * h3250) {
            return false
        }

        val x3250 = p3250.x.roundToInt()
        val y3250 = p3250.y.roundToInt()

        if (x3250 !in 0 until w3250 || y3250 !in 0 until h3250) {
            return false
        }

        return (mask3250[y3250 * w3250 + x3250].toInt() and 0xFF) != 0
    }

    private fun sectorOfPoint3250(
        p3250: PointF,
        box3250: RectF?,
        eye3250: DnpEyeLabel3250
    ): String {
        val b3250 = box3250 ?: return "TEMPORAL"

        val w3250 = b3250.width()
        val h3250 = b3250.height()

        if (!w3250.isFinite() || !h3250.isFinite() || w3250 <= 1f || h3250 <= 1f) {
            return "TEMPORAL"
        }

        val cx3250 = b3250.centerX()
        val cy3250 = b3250.centerY()

        val nx3250 = (p3250.x - cx3250) / (w3250 * 0.5f)
        val ny3250 = (p3250.y - cy3250) / (h3250 * 0.5f)

        val ax3250 = abs(nx3250)
        val ay3250 = abs(ny3250)

        val clearlyTopOrBottom3250 =
            ay3250 >= 0.36f &&
                    ay3250 >= ax3250 * 0.45f

        if (clearlyTopOrBottom3250) {
            return if (ny3250 >= 0f) "BOTTOM" else "TOP"
        }

        val clearlyLateral3250 = ax3250 >= 0.60f

        if (clearlyLateral3250) {
            return if (isNasal3250(p3250.x, cx3250, eye3250)) "NASAL" else "TEMPORAL"
        }

        return when {
            ny3250 >= 0.36f -> "BOTTOM"
            ny3250 <= -0.36f -> "TOP"
            isNasal3250(p3250.x, cx3250, eye3250) -> "NASAL"
            else -> "TEMPORAL"
        }
    }

    private fun isNasal3250(
        x3250: Float,
        cx3250: Float,
        eye3250: DnpEyeLabel3250
    ): Boolean =
        when (eye3250) {
            DnpEyeLabel3250.OD -> x3250 > cx3250
            DnpEyeLabel3250.OI -> x3250 < cx3250
        }

    private fun nasalDirection3250(eye3250: DnpEyeLabel3250): Float =
        if (eye3250 == DnpEyeLabel3250.OD) 1f else -1f

    private fun transform3250(
        pts3250: List<PointF>,
        c3250: PoseCandidate3250
    ): List<PointF> {
        val box3250 = bbox3250(pts3250) ?: return pts3250

        val cx3250 = box3250.centerX()
        val cy3250 = box3250.centerY()

        val a3250 = Math.toRadians(c3250.rotDeg3250.toDouble())
        val ca3250 = cos(a3250).toFloat()
        val sa3250 = sin(a3250).toFloat()

        return pts3250.map { p3250 ->
            val x03250 = (p3250.x - cx3250) * c3250.scale3250
            val y03250 = (p3250.y - cy3250) * c3250.scale3250

            PointF(
                cx3250 + x03250 * ca3250 - y03250 * sa3250 + c3250.dx3250,
                cy3250 + x03250 * sa3250 + y03250 * ca3250 + c3250.dy3250
            )
        }
    }
    private data class CorridorPolyAudit3250(
        val label3250: String,
        val totalPts3250: Int,
        val explainedPts3250: Int
    ) {
        val fraction3250: Float
            get() =
                if (totalPts3250 > 0) {
                    explainedPts3250.toFloat() / totalPts3250.toFloat()
                } else {
                    0f
                }
    }

    private data class RequiredCorridorAudit3250(
        val fil0983250: List<PointF>,
        val fil1003250: List<PointF>,
        val fil1023250: List<PointF>,
        val explainedPts3250: List<PointF>,
        val totalRequiredPts3250: Int,
        val explainedRequiredPts3250: Int,
        val perPoly3250: List<CorridorPolyAudit3250>
    ) {
        val explainedFraction3250: Float
            get() =
                if (totalRequiredPts3250 > 0) {
                    explainedRequiredPts3250.toFloat() /
                            totalRequiredPts3250.toFloat()
                } else {
                    0f
                }
    }

    private fun requiredWidthCorridorAudit3250(
        input3250: PieceInHoleFitInput3250,
        fil1003250: List<PointF>
    ): RequiredCorridorAudit3250 {
        val fil0983250 =
            transform3250(
                fil1003250,
                PoseCandidate3250(
                    dx3250 = 0f,
                    dy3250 = 0f,
                    rotDeg3250 = 0f,
                    scale3250 = AUDIT_FIL_098_SCALE_3250
                )
            )

        val fil1023250 =
            transform3250(
                fil1003250,
                PoseCandidate3250(
                    dx3250 = 0f,
                    dy3250 = 0f,
                    rotDeg3250 = 0f,
                    scale3250 = AUDIT_FIL_102_SCALE_3250
                )
            )

        fun isExplained3250(p3250: PointF): Boolean {
            if (!p3250.x.isFinite() || !p3250.y.isFinite()) return false

            val inside1023250 =
                pointInPolygon3250(p3250, fil1023250)

            val inside0983250 =
                pointInPolygon3250(p3250, fil0983250)

            // Auditoría geométrica estricta, sin tolerancia adicional en píxeles.
            return inside1023250 && !inside0983250
        }

        val filCenterX3250 =
            bbox3250(fil1003250)?.centerX() ?: Float.NaN

        val explainedPts3250 = ArrayList<PointF>()

        val perPoly3250 =
            input3250.requiredWidthPolys3250.mapIndexed { index3250, poly3250 ->
                val validPts3250 =
                    poly3250.pointsLocal.filter { p3250 ->
                        p3250.x.isFinite() && p3250.y.isFinite()
                    }

                val explained3250 =
                    validPts3250.filter { p3250 ->
                        isExplained3250(p3250)
                    }

                explainedPts3250 += explained3250

                val meanX3250 =
                    if (validPts3250.isNotEmpty()) {
                        validPts3250.map { it.x }.average().toFloat()
                    } else {
                        Float.NaN
                    }

                val side3250 =
                    if (meanX3250.isFinite() && filCenterX3250.isFinite()) {
                        if (
                            isNasal3250(
                                x3250 = meanX3250,
                                cx3250 = filCenterX3250,
                                eye3250 = input3250.eye3250
                            )
                        ) {
                            "NASAL"
                        } else {
                            "TEMPORAL"
                        }
                    } else {
                        "POLY_$index3250"
                    }

                CorridorPolyAudit3250(
                    label3250 = side3250,
                    totalPts3250 = validPts3250.size,
                    explainedPts3250 = explained3250.size
                )
            }

        return RequiredCorridorAudit3250(
            fil0983250 = fil0983250,
            fil1003250 = fil1003250,
            fil1023250 = fil1023250,
            explainedPts3250 = explainedPts3250,
            totalRequiredPts3250 = perPoly3250.sumOf { it.totalPts3250 },
            explainedRequiredPts3250 = perPoly3250.sumOf { it.explainedPts3250 },
            perPoly3250 = perPoly3250
        )
    }

    private fun baseBitmap3250(input3250: PieceInHoleFitInput3250): Bitmap? {
        val rim3250 = input3250.rimInput3250 ?: return null
        val w3250 = rim3250.roiW3250
        val h3250 = rim3250.roiH3250

        if (w3250 <= 0 || h3250 <= 0) {
            return null
        }

        val bmp3250 = createBitmap(w3250, h3250)
        val pixels3250 = IntArray(w3250 * h3250)
        val gray3250 = input3250.grayRoiU83250

        for (i3250 in pixels3250.indices) {
            val g3250 = gray3250?.getOrNull(i3250)?.toInt()?.and(0xFF) ?: 24
            pixels3250[i3250] = Color.rgb(g3250, g3250, g3250)
        }

        bmp3250.setPixels(pixels3250, 0, w3250, 0, 0, w3250, h3250)
        return bmp3250
    }

    private fun drawPolys3250(
        c3250: Canvas,
        polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        color3250: Int,
        width3250: Float
    ) {
        polys3250.forEach { poly3250 ->
            drawPolyline3250(c3250, poly3250.pointsLocal, color3250, width3250)
        }
    }

    private fun drawPolyline3250(
        c3250: Canvas,
        pts3250: List<PointF>,
        color3250: Int,
        width3250: Float
    ) {
        if (pts3250.size < 2) return

        val p3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = color3250
            style = Paint.Style.STROKE
            strokeWidth = width3250
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        for (i3250 in 1 until pts3250.size) {
            val a3250 = pts3250[i3250 - 1]
            val b3250 = pts3250[i3250]

            if (!a3250.x.isFinite() || !a3250.y.isFinite()) continue
            if (!b3250.x.isFinite() || !b3250.y.isFinite()) continue

            c3250.drawLine(a3250.x, a3250.y, b3250.x, b3250.y, p3250)
        }
    }

    private fun drawBox3250(
        c3250: Canvas,
        box3250: RectF?,
        color3250: Int
    ) {
        val boxSafe3250 = box3250 ?: return

        val p3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = color3250
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
        }

        c3250.drawRect(boxSafe3250, p3250)
    }

    private fun drawPupilAndDirections3250(
        c3250: Canvas,
        input3250: PieceInHoleFitInput3250
    ) {
        val w3250 = c3250.width.toFloat()
        val h3250 = c3250.height.toFloat()

        val pPupil3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.CYAN
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }

        val pupil3250 = input3250.pupilLocal3250

        if (pupil3250 != null && pupil3250.x.isFinite() && pupil3250.y.isFinite()) {
            c3250.drawCircle(pupil3250.x, pupil3250.y, 5f, pPupil3250)
            c3250.drawLine(0f, pupil3250.y, w3250, pupil3250.y, pPupil3250)
        }

        val pMid3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
        }

        val midX3250 = input3250.seedPose3250.midlineXLocal3250
        if (midX3250.isFinite()) {
            c3250.drawLine(midX3250, 0f, midX3250, h3250, pMid3250)
        }

        val pNasal3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 255, 80)
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }

        val y3250 = (pupil3250?.y ?: (h3250 * 0.5f)).coerceIn(10f, h3250 - 10f)
        val x03250 = (pupil3250?.x ?: (w3250 * 0.5f)).coerceIn(16f, w3250 - 16f)
        val dir3250 = nasalDirection3250(input3250.eye3250)

        c3250.drawLine(x03250, y3250 - 14f, x03250 + dir3250 * 30f, y3250 - 14f, pNasal3250)
        c3250.drawLine(x03250 + dir3250 * 30f, y3250 - 14f, x03250 + dir3250 * 22f, y3250 - 20f, pNasal3250)
        c3250.drawLine(x03250 + dir3250 * 30f, y3250 - 14f, x03250 + dir3250 * 22f, y3250 - 8f, pNasal3250)
    }
    private fun drawPoints3250(
        c3250: Canvas,
        pts3250: List<PointF>,
        color3250: Int,
        radius3250: Float
    ) {
        val paint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = color3250
            style = Paint.Style.FILL
        }

        pts3250.forEach { p3250 ->
            if (p3250.x.isFinite() && p3250.y.isFinite()) {
                c3250.drawCircle(
                    p3250.x,
                    p3250.y,
                    radius3250,
                    paint3250
                )
            }
        }
    }

    private fun drawCorridorAudit3250(
        c3250: Canvas,
        audit3250: RequiredCorridorAudit3250
    ) {
        // Límites del corredor.
        drawPolyline3250(
            c3250,
            audit3250.fil0983250,
            Color.CYAN,
            2.0f
        )

        drawPolyline3250(
            c3250,
            audit3250.fil1023250,
            Color.MAGENTA,
            2.0f
        )

        // FIL oficial 1.00.
        drawPolyline3250(
            c3250,
            audit3250.fil1003250,
            Color.RED,
            2.8f
        )

        // Amarillo que efectivamente cayó dentro del corredor.
        drawPoints3250(
            c3250,
            audit3250.explainedPts3250,
            Color.rgb(0, 255, 80),
            2.4f
        )
    }
    private fun logCorridorAudit3250(
        input3250: PieceInHoleFitInput3250,
        stage3250: String,
        audit3250: RequiredCorridorAudit3250
    ) {
        val polyText3250 =
            audit3250.perPoly3250.joinToString(separator = " ") { p3250 ->
                "${p3250.label3250}=" +
                        "${p3250.explainedPts3250}/${p3250.totalPts3250}" +
                        "(${fmt33250(p3250.fraction3250)})"
            }

        Log.d(
            TAG,
            "PIECE_REQUIRED_CORRIDOR_098_1023250" +
                    "[${input3250.eye3250.wireName3250}] " +
                    "stage=$stage3250 " +
                    "explained=${audit3250.explainedRequiredPts3250}/" +
                    "${audit3250.totalRequiredPts3250} " +
                    "fraction=${fmt33250(audit3250.explainedFraction3250)} " +
                    "$polyText3250 " +
                    "passive=true affectsFit=false affectsMetric=false"
        )
    }
    private fun saveDebug3250(
        ctx3250: Context?,
        bmp3250: Bitmap,
        name3250: String,
        exactName3250: Boolean = false
    ): String? {
        val ctxSafe3250 = ctx3250 ?: return null

        return try {
            val time3250 = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
            val fileName3250 = if (exactName3250) "$name3250.png" else "${name3250}_$time3250.png"

            val values3250 = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName3250)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/medirDNP")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }

            val resolver3250 = ctxSafe3250.contentResolver
            val uri3250 = resolver3250.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values3250)
                ?: return null

            resolver3250.openOutputStream(uri3250)?.use { out3250 ->
                bmp3250.compress(Bitmap.CompressFormat.PNG, 100, out3250)
            } ?: return null

            values3250.clear()
            values3250.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver3250.update(uri3250, values3250, null, null)

            Log.d(TAG, "DBG saved medirDNP: $uri3250 name=$fileName3250")

            uri3250.toString()
        } catch (t3250: Throwable) {
            Log.w(TAG, "PieceInHole debug save failed name=$name3250", t3250)
            null
        }
    }

    private fun nearestDistance3250(
        p3250: PointF,
        pts3250: List<PointF>
    ): Float =
        pts3250.minOfOrNull { q3250 ->
            hypot(p3250.x - q3250.x, p3250.y - q3250.y)
        } ?: Float.POSITIVE_INFINITY

    private fun downsample3250(
        pts3250: List<PointF>,
        max3250: Int
    ): List<PointF> {
        if (pts3250.size <= max3250) return pts3250

        val step3250 = pts3250.size.toFloat() / max3250.toFloat()

        return List(max3250) { idx3250 ->
            pts3250[(idx3250 * step3250).roundToInt().coerceIn(0, pts3250.lastIndex)]
        }
    }

    private fun bbox3250(pts3250: List<PointF>): RectF? {
        if (pts3250.isEmpty()) return null

        var l3250 = Float.POSITIVE_INFINITY
        var t3250 = Float.POSITIVE_INFINITY
        var r3250 = Float.NEGATIVE_INFINITY
        var b3250 = Float.NEGATIVE_INFINITY

        pts3250.forEach { p3250 ->
            if (!p3250.x.isFinite() || !p3250.y.isFinite()) return@forEach

            if (p3250.x < l3250) l3250 = p3250.x
            if (p3250.y < t3250) t3250 = p3250.y
            if (p3250.x > r3250) r3250 = p3250.x
            if (p3250.y > b3250) b3250 = p3250.y
        }

        if (!l3250.isFinite() || !t3250.isFinite() || !r3250.isFinite() || !b3250.isFinite()) {
            return null
        }

        return RectF(l3250, t3250, r3250, b3250)
    }

    private fun percentile3250(
        values3250: List<Float>,
        q3250: Float
    ): Float {
        val clean3250 = values3250.filter { it.isFinite() }.sorted()

        if (clean3250.isEmpty()) return Float.NaN

        val idx3250 =
            ((clean3250.size - 1) * q3250)
                .roundToInt()
                .coerceIn(0, clean3250.lastIndex)

        return clean3250[idx3250]
    }
    private fun pointInPolygon3250(
        p3250: PointF,
        poly3250: List<PointF>
    ): Boolean {
        if (!p3250.x.isFinite() || !p3250.y.isFinite()) return false
        if (poly3250.size < 3) return false

        var inside3250 = false
        var j3250 = poly3250.lastIndex

        for (i3250 in poly3250.indices) {
            val pi3250 = poly3250[i3250]
            val pj3250 = poly3250[j3250]

            if (
                pi3250.x.isFinite() &&
                pi3250.y.isFinite() &&
                pj3250.x.isFinite() &&
                pj3250.y.isFinite()
            ) {
                val crosses3250 =
                    ((pi3250.y > p3250.y) != (pj3250.y > p3250.y)) &&
                            (p3250.x < (pj3250.x - pi3250.x) *
                                    (p3250.y - pi3250.y) /
                                    ((pj3250.y - pi3250.y).takeIf { abs(it) > 1e-6f } ?: 1e-6f) +
                                    pi3250.x)

                if (crosses3250) {
                    inside3250 = !inside3250
                }
            }

            j3250 = i3250
        }

        return inside3250
    }

    private fun fmt13250(v3250: Float): String =
        if (!v3250.isFinite()) "NaN" else String.format(Locale.US, "%.1f", v3250)

    private fun fmt33250(v3250: Float): String =
        if (!v3250.isFinite()) "NaN" else String.format(Locale.US, "%.3f", v3250)
}
