@file:Suppress("SameParameterValue", "unused")

package com.dg.precaldnp.facepipeline.fit

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.util.Log
import androidx.core.graphics.createBitmap
import com.dg.precaldnp.facepipeline.common.CommonHole3250
import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import com.dg.precaldnp.facepipeline.common.MetricAuthorityStatus3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Piece 3250: validador y finalizador métrico del prefit radial final.
 *
 * Contrato:
 * - recibe el FIL final de RADIAL_HOLE_WIDTH + FIRST_HIT_RADIAL_PREFIT
 * - X, Y y rotación ya están resueltos antes de entrar
 * - no busca dx, dy, rotación ni escala
 * - no vuelve a transformar filPresentedLocal3250
 * - seedPose transporta la pose aplicada por DebugPieceInHole
 * - filSeedLocal3250 es el FIL base previo a DebugPieceInHole
 * - valida que el giro base -> final coincida con la pose transportada
 * - recalcula HBOX en mm después del giro sobre el FIL exacto de PreCal
 * - px/mm final = widthPx radial seleccionado / HBOXmm post-pose
 * - pxPerMmSeed3250 queda sólo como auditoría y nunca gobierna métricas
 * - FIRST, SECOND, TOP/BOTTOM y periocular quedan como auditoría
 * - las paredes laterales se auditan en corredor FIL 0.98 -> 1.02
 * - input y output contienen exactamente la misma geometría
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

    // Auditoría PASIVA de la pose V9.
    // No filtra evidencia, no cambia pose y no cambia métricas.
    val v9AuditFilLocal3250: List<PointF> = emptyList(),
    val v9AuditPxPerMm3250: Float = Float.NaN,
    val v9AuditBandMm3250: Float = 1.0f,

    val protectedNasalFromSeed3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
    val evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    val requiredWidthPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    val holeEvidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
    val pupilLocal3250: PointF?,
    val grayRoiU83250: ByteArray? = null,

    // Escala anterior a la pose: sólo se conserva para comparar logs.
    val pxPerMmSeed3250: Float,

    // HBOX/VBOX nominales: sólo auditoría; el HBOX métrico se remide en ptsMm.
    val hboxMm3250: Float,
    val vboxMm3250: Float,

    // Exactamente RadialHoleWidthRowProbe3250.widthPx3250 del probe seleccionado.
    val radialHoleWidthPx3250: Float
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
    val radialHoleWidthPx3250: Float,
    val hboxPostPoseMm3250: Float,
    val baseToFinalRotDeg3250: Float,
    val rotationDeltaDeg3250: Float,
    val rotationConsistent3250: Boolean,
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

    // Auditoría visual pasiva; nunca modifica la pose.
    private const val AUDIT_FIL_098_SCALE_3250 = 0.98f
    private const val AUDIT_FIL_102_SCALE_3250 = 1.02f
    private const val REPORT_SUPPORT_TOL_PX_3250 = 6.0f
    private const val MAX_ROTATION_DELTA_DEG_3250 = 0.50f
    private const val MIN_METRIC_HBOX_MM_3250 = 1.0f
    private const val MIN_RADIAL_WIDTH_PX_3250 = 1.0f

    fun run(input3250: PieceInHoleFitInput3250): PieceInHoleFitResult3250 {
        val eye3250 =
            input3250.eye3250

        val firstPolys3250 =
            input3250.evidencePolys3250

        val secondAuditPolys3250 =
            input3250.holeEvidencePolys3250

        val firstAuditPts3250 =
            observedUsefulPoints3250(
                evidencePolys3250 = firstPolys3250,
                input3250 = input3250
            )

        /*
         * Clasificación exclusivamente visual.
         * TOP/BOTTOM no vuelven a gobernar pose ni métrica.
         */
        val classifiedFirstAudit3250 =
            classifyFirstBySeedBox3250(
                input3250 = input3250,
                firstPolys3250 = firstPolys3250,
                eye3250 = eye3250
            )

        val classifiedPeriocularAudit3250 =
            classifyFirstBySeedBox3250(
                input3250 = input3250,
                firstPolys3250 = input3250.periocularPolys3250,
                eye3250 = eye3250
            )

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
                    requiredWidthPolyPts3250.all { it.isNotEmpty() }

        val filOk3250 =
            input3250.filPresentedLocal3250.size >= 8

        val metricScale3250 =
            resolvePostPoseMetricScale3250(input3250)

        val pxmmOk3250 =
            metricScale3250.valid3250

        val prefitAccepted3250 =
            input3250.seedPose3250.accepted3250

        val reason3250 =
            when {
                !filOk3250 ->
                    "insufficient_fil"

                !prefitAccepted3250 ->
                    input3250.seedPose3250.reason3250

                !pxmmOk3250 ->
                    metricScale3250.reason3250

                else ->
                    "ok_piece_validated_post_pose_metric_scale"
            }

        Log.d(
            TAG,
            "PIECE_FIRST_SEED_BOX_CLASSIFICATION3250[${eye3250.wireName3250}] " +
                    "topPts=${classifiedFirstAudit3250.topPts3250.size} " +
                    "bottomPts=${classifiedFirstAudit3250.bottomPts3250.size} " +
                    "nasalPts=${classifiedFirstAudit3250.nasalPts3250.size} " +
                    "temporalPts=${classifiedFirstAudit3250.temporalPts3250.size} " +
                    "topFragments=${classifiedFirstAudit3250.topFragments3250.size} " +
                    "bottomFragments=${classifiedFirstAudit3250.bottomFragments3250.size} " +
                    "nasalFragments=${classifiedFirstAudit3250.nasalFragments3250.size} " +
                    "temporalFragments=${classifiedFirstAudit3250.temporalFragments3250.size} " +
                    "policy=seed_box_exact_diagonals_audit_only " +
                    "affectsPose=false affectsMetric=false"
        )

        Log.d(
            TAG,
            "PIECE_PERIOCULAR_SEED_CLASSIFICATION3250" +
                    "[${eye3250.wireName3250}] " +
                    "sourcePolys=${input3250.periocularPolys3250.size} " +
                    "topPts=${classifiedPeriocularAudit3250.topPts3250.size} " +
                    "bottomPts=${classifiedPeriocularAudit3250.bottomPts3250.size} " +
                    "nasalPts=${classifiedPeriocularAudit3250.nasalPts3250.size} " +
                    "temporalPts=${classifiedPeriocularAudit3250.temporalPts3250.size} " +
                    "topFragments=${classifiedPeriocularAudit3250.topFragments3250.size} " +
                    "bottomFragments=${classifiedPeriocularAudit3250.bottomFragments3250.size} " +
                    "nasalFragments=${classifiedPeriocularAudit3250.nasalFragments3250.size} " +
                    "temporalFragments=${classifiedPeriocularAudit3250.temporalFragments3250.size} " +
                    "passive=true affectsPose=false affectsMetric=false"
        )

        Log.d(
            TAG,
            "PIECE_IN_HOLE_FIT_START3250[${eye3250.wireName3250}] " +
                    "mode=IMMUTABLE_FINAL_PREFIT " +
                    "searchDx=false searchDy=false searchRot=false searchScale=false " +
                    "prefitDx=${fmt13250(input3250.seedPose3250.dx3250)} " +
                    "prefitDy=${fmt13250(input3250.seedPose3250.dy3250)} " +
                    "prefitRot=${fmt13250(input3250.seedPose3250.rotDeg3250)} " +
                    "prefitAccepted=$prefitAccepted3250 " +
                    "pxmmSeed=${fmt33250(input3250.pxPerMmSeed3250)} " +
                    "radialWidthPx=${fmt13250(metricScale3250.radialWidthPx3250)} " +
                    "hboxPostPoseMm=${fmt33250(metricScale3250.hboxPostPoseMm3250)} " +
                    "pxmmPostPose=${fmt33250(metricScale3250.pxPerMm3250)} " +
                    "baseToFinalRot=${fmt33250(metricScale3250.baseToFinalRotDeg3250)} " +
                    "rotationDelta=${fmt33250(metricScale3250.rotationDeltaDeg3250)} " +
                    "rotationSource=${metricScale3250.rotationSource3250} " +
                    "firstPolys=${firstPolys3250.size} " +
                    "firstAuditPts=${firstAuditPts3250.size} " +
                    "secondAuditPolys=${secondAuditPolys3250.size} " +
                    "periocularPolys=${input3250.periocularPolys3250.size} " +
                    "requiredPolys=${requiredWidthPolyPts3250.size} " +
                    "requiredPts=${requiredWidthPolyPts3250.sumOf { it.size }} " +
                    "requiredSourceOk=$requiredWidthSourceOk3250 " +
                    "filPts=${input3250.filPresentedLocal3250.size}"
        )

        logSeed3250(input3250)

      Log.d(
            TAG,
            "PIECE_IMMUTABLE_PREFIT3250[${eye3250.wireName3250}] " +
                    "geometryMoved=false " +
                    "searchDx=false searchDy=false searchRot=false searchScale=false " +
                    "prefitAccepted=$prefitAccepted3250 " +
                    "filOk=$filOk3250 pxmmOk=$pxmmOk3250 " +
                    "topBottomAuthority=false " +
                    "firstAuditOnly=true periocularAuditOnly=true secondAuditOnly=true " +
                    "reason=$reason3250"
        )

        return result3250(
            input3250 = input3250,
            candidateMetadata3250 = PoseCandidate3250(
                dx3250 = input3250.seedPose3250.dx3250,
                dy3250 = input3250.seedPose3250.dy3250,
                rotDeg3250 = input3250.seedPose3250.rotDeg3250,
                scale3250 = 1f
            ),
            firstAuditPts3250 = firstAuditPts3250,
            prefitAccepted3250 = prefitAccepted3250,
            metricScale3250 = metricScale3250,
            reason3250 = reason3250
        )
    }

    private fun result3250(
        input3250: PieceInHoleFitInput3250,
        candidateMetadata3250: PoseCandidate3250,
        firstAuditPts3250: List<PointF>,
        prefitAccepted3250: Boolean,
        metricScale3250: PostPoseMetricScale3250,
        reason3250: String
    ): PieceInHoleFitResult3250 {
        val eye3250 =
            input3250.eye3250

        /*
         * El FIL ya contiene la pose del prefit.
         * Copia defensiva: no aplicar nuevamente dx/dy/rot.
         */
        val fittedLocal3250 =
            input3250.filPresentedLocal3250.map { p3250 ->
                PointF(
                    p3250.x,
                    p3250.y
                )
            }

        val bbox3250 =
            bbox3250(fittedLocal3250)
                ?: RectF()

        val pxmmOk3250 =
            metricScale3250.valid3250

        val filOk3250 =
            fittedLocal3250.size >= 8

        val stats3250 =
            contactStats3250(
                input3250 = input3250,
                observedPts3250 = firstAuditPts3250,
                fittedLocal3250 = fittedLocal3250
            )

        /*
         * Piece no crea otra autoridad.
         * La validez de pose viene del prefit radial.
         */
        val metricValid3250 =
            filOk3250 &&
                    pxmmOk3250 &&
                    prefitAccepted3250

        val status3250 =
            if (metricValid3250) {
                MetricAuthorityStatus3250.OFFICIAL_VALID
            } else {
                MetricAuthorityStatus3250.INVALID_PHYSICAL
            }

        val pxmm3250 =
            metricScale3250.pxPerMm3250
                .takeIf { pxmmOk3250 }
                ?: Float.NaN


        Log.d(
            TAG,
            "PIECE_IN_HOLE_VALIDATION3250[${eye3250.wireName3250}] " +
                    "mode=IMMUTABLE_FINAL_PREFIT " +
                    "geometryMoved=false " +
                    "dxSearch=false dySearch=false rotSearch=false scaleSearch=false " +
                    "prefitDx=${fmt13250(candidateMetadata3250.dx3250)} " +
                    "prefitDy=${fmt13250(candidateMetadata3250.dy3250)} " +
                    "prefitRot=${fmt13250(candidateMetadata3250.rotDeg3250)} " +
                    "prefitAccepted=$prefitAccepted3250 " +
                    "baseToFinalRot=${fmt33250(metricScale3250.baseToFinalRotDeg3250)} " +
                    "rotationDelta=${fmt33250(metricScale3250.rotationDeltaDeg3250)} " +
                    "rotationConsistent=${metricScale3250.rotationConsistent3250} " +
                    "firstAuditPts=${firstAuditPts3250.size} " +
                    "coverageAudit=${fmt33250(stats3250.coverage3250)} " +
                    "medianAudit=${fmt13250(stats3250.median3250)} " +
                    "p90Audit=${fmt13250(stats3250.p903250)} " +
                    "reason=$reason3250"
        )

        Log.d(
            TAG,
            "PIECE_IN_HOLE_FIT_RESULT3250[${eye3250.wireName3250}] " +
                    "dx=${fmt13250(candidateMetadata3250.dx3250)} " +
                    "dy=${fmt13250(candidateMetadata3250.dy3250)} " +
                    "rot=${fmt13250(metricScale3250.finalRotDeg3250)} " +
                    "scale=1.000 geometryMoved=false " +
                    "radialWidthPx=${fmt13250(metricScale3250.radialWidthPx3250)} " +
                    "hboxPostPoseMm=${fmt33250(metricScale3250.hboxPostPoseMm3250)} " +
                    "pxmm=${fmt33250(pxmm3250)} " +
                    "pxmmSource=RADIAL_WIDTH_PX_OVER_POST_POSE_HBOX_MM " +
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
                    "contract=piece_post_pose_validator_and_metric_finalizer " +
                    "geometryMoved=false filScale=1.000 " +
                    "pxmmSeedAudit=${fmt33250(input3250.pxPerMmSeed3250)} " +
                    "pxmmPostPoseOk=$pxmmOk3250 " +
                    "rotationSource=${metricScale3250.rotationSource3250} " +
                    "rotationConsistent=${metricScale3250.rotationConsistent3250} " +
                    "prefitAccepted=$prefitAccepted3250 " +
                    "topBottomUsedAsAuthority=false " +
                    "firstUsedAsAudit=true periocularUsedAsAudit=true secondUsedAsAudit=true " +
                    "requiredWidthCorridorAuditOnly=true " +
                    "metricValid=$metricValid3250 status=$status3250"
        )

        return PieceInHoleFitResult3250(
            eye3250 = eye3250,
            ptsLocal3250 = fittedLocal3250,
            bboxLocal3250 = bbox3250,
            dx3250 = candidateMetadata3250.dx3250,
            dy3250 = candidateMetadata3250.dy3250,
            rotDeg3250 = metricScale3250.finalRotDeg3250
                .takeIf { it.isFinite() }
                ?: candidateMetadata3250.rotDeg3250,
            scale3250 = 1f,
            pxPerMm3250 = pxmm3250,
            radialHoleWidthPx3250 = metricScale3250.radialWidthPx3250,
            hboxPostPoseMm3250 = metricScale3250.hboxPostPoseMm3250,
            baseToFinalRotDeg3250 = metricScale3250.baseToFinalRotDeg3250,
            rotationDeltaDeg3250 = metricScale3250.rotationDeltaDeg3250,
            rotationConsistent3250 = metricScale3250.rotationConsistent3250,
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

    private data class PostPoseMetricScale3250(
        val valid3250: Boolean,
        val radialWidthPx3250: Float,
        val hboxPostPoseMm3250: Float,
        val pxPerMm3250: Float,
        val finalRotDeg3250: Float,
        val baseToFinalRotDeg3250: Float,
        val rotationDeltaDeg3250: Float,
        val rotationConsistent3250: Boolean,
        val rotationSource3250: String,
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

    private data class ClassifiedFirstEvidence3250(
        val seedBox3250: RectF?,
        val topPts3250: List<PointF>,
        val bottomPts3250: List<PointF>,
        val nasalPts3250: List<PointF>,
        val temporalPts3250: List<PointF>,
        val topFragments3250: List<List<PointF>>,
        val bottomFragments3250: List<List<PointF>>,
        val nasalFragments3250: List<List<PointF>>,
        val temporalFragments3250: List<List<PointF>>
    )

    /**
     * Clasifica FIRST una sola vez con la caja del FIL sembrado.
     *
     * Las diagonales exactas de la caja separan cuatro sectores:
     * abs(ny) >= abs(nx) -> TOP/BOTTOM
     * abs(nx) >  abs(ny) -> NASAL/TEMPORAL
     *
     * Una polilínea puede cruzar una diagonal. En ese caso se corta en
     * fragmentos consecutivos y cada fragmento conserva su rol.
     */
    private fun classifyFirstBySeedBox3250(
        input3250: PieceInHoleFitInput3250,
        firstPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        eye3250: DnpEyeLabel3250
    ): ClassifiedFirstEvidence3250 {
        val seedBox3250 =
            bbox3250(input3250.filPresentedLocal3250)

        if (seedBox3250 == null) {
            return ClassifiedFirstEvidence3250(
                seedBox3250 = null,
                topPts3250 = emptyList(),
                bottomPts3250 = emptyList(),
                nasalPts3250 = emptyList(),
                temporalPts3250 = emptyList(),
                topFragments3250 = emptyList(),
                bottomFragments3250 = emptyList(),
                nasalFragments3250 = emptyList(),
                temporalFragments3250 = emptyList()
            )
        }

        val pointsBySector3250 =
            linkedMapOf(
                "TOP" to ArrayList<PointF>(),
                "BOTTOM" to ArrayList<PointF>(),
                "NASAL" to ArrayList<PointF>(),
                "TEMPORAL" to ArrayList<PointF>()
            )

        val fragmentsBySector3250 =
            linkedMapOf(
                "TOP" to ArrayList<List<PointF>>(),
                "BOTTOM" to ArrayList<List<PointF>>(),
                "NASAL" to ArrayList<List<PointF>>(),
                "TEMPORAL" to ArrayList<List<PointF>>()
            )

        firstPolys3250.forEach { poly3250 ->
            var activeSector3250: String? = null
            var activePts3250 = ArrayList<PointF>()

            fun flushFragment3250() {
                val sector3250 = activeSector3250
                if (
                    sector3250 != null &&
                    activePts3250.isNotEmpty()
                ) {
                    fragmentsBySector3250
                        .getValue(sector3250)
                        .add(activePts3250.toList())
                }
                activeSector3250 = null
                activePts3250 = ArrayList()
            }

            poly3250.pointsLocal.forEach pointLoop3250@ { p3250 ->
                if (
                    !p3250.x.isFinite() ||
                    !p3250.y.isFinite() ||
                    hardMaskHit3250(input3250, p3250)
                ) {
                    flushFragment3250()
                    return@pointLoop3250
                }

                val sector3250 =
                    sectorOfPoint3250(
                        p3250 = p3250,
                        box3250 = seedBox3250,
                        eye3250 = eye3250
                    )

                pointsBySector3250
                    .getValue(sector3250)
                    .add(p3250)

                if (activeSector3250 != sector3250) {
                    flushFragment3250()
                    activeSector3250 = sector3250
                }

                activePts3250.add(p3250)
            }

            flushFragment3250()
        }

        return ClassifiedFirstEvidence3250(
            seedBox3250 = seedBox3250,
            topPts3250 =
                downsample3250(
                    pointsBySector3250.getValue("TOP"),
                    MAX_EVIDENCE_POINTS_3250
                ),
            bottomPts3250 =
                downsample3250(
                    pointsBySector3250.getValue("BOTTOM"),
                    MAX_EVIDENCE_POINTS_3250
                ),
            nasalPts3250 =
                downsample3250(
                    pointsBySector3250.getValue("NASAL"),
                    MAX_EVIDENCE_POINTS_3250
                ),
            temporalPts3250 =
                downsample3250(
                    pointsBySector3250.getValue("TEMPORAL"),
                    MAX_EVIDENCE_POINTS_3250
                ),
            topFragments3250 =
                fragmentsBySector3250.getValue("TOP"),
            bottomFragments3250 =
                fragmentsBySector3250.getValue("BOTTOM"),
            nasalFragments3250 =
                fragmentsBySector3250.getValue("NASAL"),
            temporalFragments3250 =
                fragmentsBySector3250.getValue("TEMPORAL")
        )
    }

    /**
     * TOP/BOTTOM ya llegan clasificados y congelados por la caja seed.
     * Esta función mueve/rota únicamente el FIL candidato.
     *
     * La frontera se resume por columnas X:
     * - TOP toma el Y más bajo de cada columna, es decir el borde interior;
     * - BOTTOM toma el Y más alto de cada columna, es decir el borde interior.
     *
     * La pose se acepta por cobertura robusta. Un punto o columna espuria no
     * invalida todo el candidato.
     */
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
                    "pieceAppliesDx=false pieceAppliesDy=false " +
                    "pieceAppliesRot=false pieceAppliesScale=false " +
                    "prefitAccepted=${seed3250.accepted3250} " +
                    "xGateNasalX=${fmt13250(seed3250.xGateNasalX3250)} " +
                    "xGateTemporalX=${fmt13250(seed3250.xGateTemporalX3250)} " +
                    "nasalHits=${seed3250.nasalHits3250} " +
                    "temporalHits=${seed3250.temporalHits3250} " +
                    "bottomHits=${seed3250.bottomHits3250} " +
                    "topHits=${seed3250.topHits3250} " +
                    "reason=${seed3250.reason3250}"
        )

        val baseBox3250 = bbox3250(seed3250.filSeedLocal3250)
        val finalBox3250 = bbox3250(input3250.filPresentedLocal3250)

        Log.d(
            TAG,
            "GREEN_RED_SCALE_AUDIT3250[${input3250.eye3250.wireName3250}] " +
                    "stage=piece_seed_output " +
                    "scaleSuggested=1.000 scaleApplied=1.000 " +
                    "bboxWBase=${fmt13250(baseBox3250?.width() ?: Float.NaN)} " +
                    "bboxWFinal=${fmt13250(finalBox3250?.width() ?: Float.NaN)} " +
                    "bboxHBase=${fmt13250(baseBox3250?.height() ?: Float.NaN)} " +
                    "bboxHFinal=${fmt13250(finalBox3250?.height() ?: Float.NaN)} " +
                    "reason=piece_does_not_rescale_seed"
        )
    }
    private fun v9AuditDistancePointToSegmentPx3250(
        p3250: PointF,
        a3250: PointF,
        b3250: PointF
    ): Float {
        val vx3250 = b3250.x - a3250.x
        val vy3250 = b3250.y - a3250.y

        val wx3250 = p3250.x - a3250.x
        val wy3250 = p3250.y - a3250.y

        val lenSq3250 =
            vx3250 * vx3250 +
                    vy3250 * vy3250

        if (lenSq3250 <= 0.000001f) {
            return hypot(
                (p3250.x - a3250.x).toDouble(),
                (p3250.y - a3250.y).toDouble()
            ).toFloat()
        }

        val t3250 =
            ((wx3250 * vx3250 + wy3250 * vy3250) / lenSq3250)
                .coerceIn(0f, 1f)

        val nearestX3250 =
            a3250.x + t3250 * vx3250

        val nearestY3250 =
            a3250.y + t3250 * vy3250

        return hypot(
            (p3250.x - nearestX3250).toDouble(),
            (p3250.y - nearestY3250).toDouble()
        ).toFloat()
    }


    private fun drawV9PeriocularBandAudit3250(
        c3250: Canvas,
        input3250: PieceInHoleFitInput3250
    ) {
        val filV93250 =
            input3250.v9AuditFilLocal3250

        val pxPerMmV93250 =
            input3250.v9AuditPxPerMm3250

        val bandMm3250 =
            input3250.v9AuditBandMm3250

        if (
            filV93250.size < 8 ||
            !pxPerMmV93250.isFinite() ||
            pxPerMmV93250 <= 0.1f ||
            !bandMm3250.isFinite() ||
            bandMm3250 <= 0f
        ) {
            Log.d(
                TAG,
                "PIECE_V9_BAND_AUDIT3250[${input3250.eye3250.wireName3250}] " +
                        "available=false " +
                        "filPts=${filV93250.size} " +
                        "pxmm=${fmt33250(pxPerMmV93250)} " +
                        "bandMm=${fmt33250(bandMm3250)} " +
                        "passive=true affectsPose=false affectsMetric=false"
            )
            return
        }

        val validFilPts3250 =
            filV93250.filter { p3250 ->
                p3250.x.isFinite() &&
                        p3250.y.isFinite()
            }

        val filBox3250 =
            bbox3250(validFilPts3250)
                ?: return

        val bandPx3250 =
            bandMm3250 * pxPerMmV93250

        // Sólo para auditoría futura: parte central de la banda.
        val halfMmPx3250 =
            0.5f * pxPerMmV93250

        /*
         * El stroke tiene ancho 2 * bandPx:
         * Canvas lo centra sobre el FIL, por lo que representa visualmente
         * ±1 mm alrededor de la pose V9.
         *
         * ES SÓLO DIBUJO.
         */
        drawPolyline3250(
            c3250 = c3250,
            pts3250 = validFilPts3250,
            color3250 = Color.argb(
                55,
                255,
                0,
                255
            ),
            width3250 = bandPx3250 * 2f
        )

        val paint3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
            }

        var rawPts3250 = 0
        var insideBand3250 = 0

        var insideHalfMm3250 = 0
        var halfToOneMm3250 = 0

        var top3250 = 0
        var bottom3250 = 0
        var nasal3250 = 0
        var temporal3250 = 0

        // De los XY de cada sector, cuántos están a <= 0.5 mm del FIL V9.
        var topExplained3250 = 0
        var bottomExplained3250 = 0
        var nasalExplained3250 = 0
        var temporalExplained3250 = 0

        input3250.periocularPolys3250.forEach { poly3250 ->

            poly3250.pointsLocal.forEach { p3250 ->

                if (
                    p3250.x.isFinite() &&
                    p3250.y.isFinite()
                ) {
                    rawPts3250++

                    /*
                     * Aceleración solamente.
                     * NO elimina el punto de ninguna colección.
                     */
                    val nearV9Box3250 =
                        p3250.x >= filBox3250.left - bandPx3250 &&
                                p3250.x <= filBox3250.right + bandPx3250 &&
                                p3250.y >= filBox3250.top - bandPx3250 &&
                                p3250.y <= filBox3250.bottom + bandPx3250

                    if (nearV9Box3250) {

                        var bestDistPx3250 =
                            Float.POSITIVE_INFINITY

                        /*
                         * No cerramos artificialmente el FIL.
                         * Sólo analizamos los segmentos consecutivos reales.
                         */
                        for (i3250 in 0 until filV93250.lastIndex) {

                            val a3250 =
                                filV93250[i3250]

                            val b3250 =
                                filV93250[i3250 + 1]

                            if (
                                a3250.x.isFinite() &&
                                a3250.y.isFinite() &&
                                b3250.x.isFinite() &&
                                b3250.y.isFinite()
                            ) {
                                val distPx3250 =
                                    v9AuditDistancePointToSegmentPx3250(
                                        p3250 = p3250,
                                        a3250 = a3250,
                                        b3250 = b3250
                                    )

                                if (distPx3250 < bestDistPx3250) {
                                    bestDistPx3250 =
                                        distPx3250
                                }
                            }
                        }

                        /*
                         * Nada se filtra.
                         * Sólo dibujamos y contamos qué puntos YA EXISTENTES
                         * caen dentro de ±1 mm de la pose V9.
                         */
                        if (bestDistPx3250 <= bandPx3250) {

                            insideBand3250++

                            if (bestDistPx3250 <= halfMmPx3250) {
                                insideHalfMm3250++
                            } else {
                                halfToOneMm3250++
                            }

                            val sector3250 =
                                sectorOfPoint3250(
                                    p3250 = p3250,
                                    box3250 = filBox3250,
                                    eye3250 = input3250.eye3250
                                )

                            val explainedByV93250 =
                                bestDistPx3250 <= halfMmPx3250

                            paint3250.color =
                                when (sector3250) {

                                    "TOP" -> {
                                        top3250++

                                        if (explainedByV93250) {
                                            topExplained3250++
                                        }

                                        Color.rgb(255, 140, 0)
                                    }

                                    "BOTTOM" -> {
                                        bottom3250++

                                        if (explainedByV93250) {
                                            bottomExplained3250++
                                        }

                                        Color.rgb(0, 255, 80)
                                    }

                                    "NASAL" -> {
                                        nasal3250++

                                        if (explainedByV93250) {
                                            nasalExplained3250++
                                        }

                                        Color.CYAN
                                    }

                                    else -> {
                                        temporal3250++

                                        if (explainedByV93250) {
                                            temporalExplained3250++
                                        }

                                        Color.BLUE
                                    }
                                }
                            c3250.drawCircle(
                                p3250.x,
                                p3250.y,
                                2.4f,
                                paint3250
                            )
                        }
                    }
                }
            }
        }
        val imageToFilCoverage3250 =
            if (insideBand3250 > 0) {
                insideHalfMm3250.toFloat() /
                        insideBand3250.toFloat()
            } else {
                Float.NaN
            }
        fun sectorCoverage3250(
            explained3250: Int,
            total3250: Int
        ): Float =
            if (total3250 > 0) {
                explained3250.toFloat() / total3250.toFloat()
            } else {
                Float.NaN
            }

        val topCoverage3250 =
            sectorCoverage3250(
                topExplained3250,
                top3250
            )

        val bottomCoverage3250 =
            sectorCoverage3250(
                bottomExplained3250,
                bottom3250
            )

        val nasalCoverage3250 =
            sectorCoverage3250(
                nasalExplained3250,
                nasal3250
            )

        val temporalCoverage3250 =
            sectorCoverage3250(
                temporalExplained3250,
                temporal3250
            )
        // Centro exacto de la banda = pose V9.
        drawPolyline3250(
            c3250 = c3250,
            pts3250 = validFilPts3250,
            color3250 = Color.MAGENTA,
            width3250 = 2.8f
        )

        Log.d(
            TAG,
            "PIECE_V9_BAND_AUDIT3250[${input3250.eye3250.wireName3250}] " +
                    "scoreMode=IMAGE_TO_FIL " +
                    "universeBandMm=${fmt33250(bandMm3250)} " +
                    "hitTolMm=0.500 " +
                    "bandPx=${fmt33250(bandPx3250)} " +

                    "rawPts=$rawPts3250 " +

                    "evidence=$insideHalfMm3250/$insideBand3250 " +
                    "explained=${fmt33250(imageToFilCoverage3250)} " +
                    "topExp=$topExplained3250/$top3250:${fmt33250(topCoverage3250)} " +
                    "bottomExp=$bottomExplained3250/$bottom3250:${fmt33250(bottomCoverage3250)} " +
                    "nasalExp=$nasalExplained3250/$nasal3250:${fmt33250(nasalCoverage3250)} " +
                    "temporalExp=$temporalExplained3250/$temporal3250:${fmt33250(temporalCoverage3250)} " +
                    "unexplained=$halfToOneMm3250 " +

                    "top=$top3250 " +
                    "bottom=$bottom3250 " +
                    "nasal=$nasal3250 " +
                    "temporal=$temporal3250 " +

                    "passive=true " +
                    "affectsPose=false " +
                    "affectsMetric=false"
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

        if (
            !w3250.isFinite() ||
            !h3250.isFinite() ||
            w3250 <= 1f ||
            h3250 <= 1f
        ) {
            return "TEMPORAL"
        }

        val cx3250 = b3250.centerX()
        val cy3250 = b3250.centerY()

        val nx3250 =
            (p3250.x - cx3250) /
                    (w3250 * 0.5f)

        val ny3250 =
            (p3250.y - cy3250) /
                    (h3250 * 0.5f)

        // Diagonales exactas de la caja:
        // abs(ny) == abs(nx) es la frontera entre vertical y lateral.
        return if (abs(ny3250) >= abs(nx3250)) {
            if (ny3250 < 0f) {
                "TOP"
            } else {
                "BOTTOM"
            }
        } else {
            if (
                isNasal3250(
                    x3250 = p3250.x,
                    cx3250 = cx3250,
                    eye3250 = eye3250
                )
            ) {
                "NASAL"
            } else {
                "TEMPORAL"
            }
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

    /**
     * Resuelve la escala que saldrá de PieceInHole hacia las métricas.
     *
     * No reutiliza pxPerMmSeed3250 y no vuelve a mover el FIL. El giro se
     * obtiene de la misma geometría presentada cuando existe el par base/final;
     * la pose explícita de DebugPieceInHole queda como respaldo determinista y,
     * cuando ambas fuentes existen, deben coincidir.
     */
    private fun resolvePostPoseMetricScale3250(
        input3250: PieceInHoleFitInput3250
    ): PostPoseMetricScale3250 {
        val poseRotDeg3250 =
            input3250.seedPose3250.rotDeg3250

        val measuredRotDeg3250 =
            estimateBaseToFinalRotationDeg3250(
                base3250 = input3250.seedPose3250.filSeedLocal3250,
                final3250 = input3250.filPresentedLocal3250
            )

        val hasMeasuredRotation3250 =
            measuredRotDeg3250.isFinite()

        val rotationDeltaDeg3250 =
            if (hasMeasuredRotation3250 && poseRotDeg3250.isFinite()) {
                abs(normalizeAngleDeg3250(measuredRotDeg3250 - poseRotDeg3250))
            } else {
                Float.NaN
            }

        val rotationConsistent3250 =
            poseRotDeg3250.isFinite() &&
                    (
                            !hasMeasuredRotation3250 ||
                                    rotationDeltaDeg3250 <= MAX_ROTATION_DELTA_DEG_3250
                            )

        val finalRotDeg3250 =
            when {
                hasMeasuredRotation3250 -> measuredRotDeg3250
                poseRotDeg3250.isFinite() -> poseRotDeg3250
                else -> Float.NaN
            }

        val rotationSource3250 =
            if (hasMeasuredRotation3250) {
                "FIL_BASE_TO_FINAL"
            } else {
                "DEBUG_PIECE_POSE_METADATA"
            }

        val hboxPostPoseMm3250 =
            rotatedHboxMm3250(
                filPtsMm3250 = input3250.filPtsMm3250,
                rotDeg3250 = finalRotDeg3250,
                centerMm3250 = input3250.filCenterMm3250
            )

        val radialWidthPx3250 =
            input3250.radialHoleWidthPx3250

        val pxPerMm3250 =
            if (
                radialWidthPx3250.isFinite() &&
                radialWidthPx3250 > MIN_RADIAL_WIDTH_PX_3250 &&
                hboxPostPoseMm3250.isFinite() &&
                hboxPostPoseMm3250 > MIN_METRIC_HBOX_MM_3250
            ) {
                radialWidthPx3250 / hboxPostPoseMm3250
            } else {
                Float.NaN
            }

        val reason3250 =
            when {
                !poseRotDeg3250.isFinite() ->
                    "no_debug_piece_rotation"

                !rotationConsistent3250 ->
                    "debug_pose_rotation_mismatch_with_final_fil"

                input3250.filPtsMm3250.size < 8 ->
                    "no_precal_fil_mm_for_post_pose_hbox"

                !hboxPostPoseMm3250.isFinite() ||
                        hboxPostPoseMm3250 <= MIN_METRIC_HBOX_MM_3250 ->
                    "invalid_post_pose_hbox_mm"

                !radialWidthPx3250.isFinite() ||
                        radialWidthPx3250 <= MIN_RADIAL_WIDTH_PX_3250 ->
                    "no_radial_hole_width_px"

                !pxPerMm3250.isFinite() || pxPerMm3250 <= 1e-6f ->
                    "invalid_post_pose_pxmm"

                else ->
                    "ok_radial_width_over_post_pose_hbox"
            }

        val valid3250 =
            rotationConsistent3250 &&
                    hboxPostPoseMm3250.isFinite() &&
                    hboxPostPoseMm3250 > MIN_METRIC_HBOX_MM_3250 &&
                    radialWidthPx3250.isFinite() &&
                    radialWidthPx3250 > MIN_RADIAL_WIDTH_PX_3250 &&
                    pxPerMm3250.isFinite() &&
                    pxPerMm3250 > 1e-6f

        Log.d(
            TAG,
            "PIECE_POST_POSE_SCALE3250[${input3250.eye3250.wireName3250}] " +
                    "poseRotDeg=${fmt33250(poseRotDeg3250)} " +
                    "baseToFinalRotDeg=${fmt33250(measuredRotDeg3250)} " +
                    "rotationDeltaDeg=${fmt33250(rotationDeltaDeg3250)} " +
                    "rotationConsistent=$rotationConsistent3250 " +
                    "rotationSource=$rotationSource3250 " +
                    "hboxBaseMmAudit=${fmt33250(input3250.hboxMm3250)} " +
                    "hboxPostPoseMm=${fmt33250(hboxPostPoseMm3250)} " +
                    "radialWidthPx=${fmt13250(radialWidthPx3250)} " +
                    "pxmmSeedAudit=${fmt33250(input3250.pxPerMmSeed3250)} " +
                    "pxmmPostPose=${fmt33250(pxPerMm3250)} " +
                    "valid=$valid3250 reason=$reason3250"
        )

        return PostPoseMetricScale3250(
            valid3250 = valid3250,
            radialWidthPx3250 = radialWidthPx3250,
            hboxPostPoseMm3250 = hboxPostPoseMm3250,
            pxPerMm3250 = pxPerMm3250,
            finalRotDeg3250 = finalRotDeg3250,
            baseToFinalRotDeg3250 = measuredRotDeg3250,
            rotationDeltaDeg3250 = rotationDeltaDeg3250,
            rotationConsistent3250 = rotationConsistent3250,
            rotationSource3250 = rotationSource3250,
            reason3250 = reason3250
        )
    }

    /**
     * Ajuste rígido 2D base -> final sobre puntos correspondientes. La
     * traslación y una escala uniforme no afectan el ángulo estimado.
     */
    private fun estimateBaseToFinalRotationDeg3250(
        base3250: List<PointF>,
        final3250: List<PointF>
    ): Float {
        if (base3250.size < 8 || base3250.size != final3250.size) {
            return Float.NaN
        }

        val pairs3250 =
            base3250.indices.mapNotNull { index3250 ->
                val b3250 = base3250[index3250]
                val f3250 = final3250[index3250]

                if (
                    b3250.x.isFinite() && b3250.y.isFinite() &&
                    f3250.x.isFinite() && f3250.y.isFinite()
                ) {
                    b3250 to f3250
                } else {
                    null
                }
            }

        if (pairs3250.size < 8) {
            return Float.NaN
        }

        val baseCx3250 = pairs3250.map { it.first.x }.average().toFloat()
        val baseCy3250 = pairs3250.map { it.first.y }.average().toFloat()
        val finalCx3250 = pairs3250.map { it.second.x }.average().toFloat()
        val finalCy3250 = pairs3250.map { it.second.y }.average().toFloat()

        var dot3250 = 0.0
        var cross3250 = 0.0
        var baseEnergy3250 = 0.0
        var finalEnergy3250 = 0.0

        pairs3250.forEach { (basePoint3250, finalPoint3250) ->
            val bx3250 = (basePoint3250.x - baseCx3250).toDouble()
            val by3250 = (basePoint3250.y - baseCy3250).toDouble()
            val fx3250 = (finalPoint3250.x - finalCx3250).toDouble()
            val fy3250 = (finalPoint3250.y - finalCy3250).toDouble()

            dot3250 += bx3250 * fx3250 + by3250 * fy3250
            cross3250 += bx3250 * fy3250 - by3250 * fx3250
            baseEnergy3250 += bx3250 * bx3250 + by3250 * by3250
            finalEnergy3250 += fx3250 * fx3250 + fy3250 * fy3250
        }

        if (baseEnergy3250 <= 1e-9 || finalEnergy3250 <= 1e-9) {
            return Float.NaN
        }

        return Math.toDegrees(atan2(cross3250, dot3250))
            .toFloat()
            .let(::normalizeAngleDeg3250)
    }

    private fun rotatedHboxMm3250(
        filPtsMm3250: List<PointF>,
        rotDeg3250: Float,
        centerMm3250: PointF
    ): Float {
        val finite3250 =
            filPtsMm3250.filter {
                it.x.isFinite() && it.y.isFinite()
            }

        if (finite3250.size < 8 || !rotDeg3250.isFinite()) {
            return Float.NaN
        }

        val cx3250 =
            centerMm3250.x.takeIf { it.isFinite() }
                ?: finite3250.map { it.x }.average().toFloat()

        val cy3250 =
            centerMm3250.y.takeIf { it.isFinite() }
                ?: finite3250.map { it.y }.average().toFloat()

        val angle3250 = Math.toRadians(rotDeg3250.toDouble())
        val cos3250 = cos(angle3250)
        val sin3250 = sin(angle3250)

        var minX3250 = Double.POSITIVE_INFINITY
        var maxX3250 = Double.NEGATIVE_INFINITY

        finite3250.forEach { p3250 ->
            val dx3250 = (p3250.x - cx3250).toDouble()
            val dy3250 = (p3250.y - cy3250).toDouble()
            val xRot3250 = cx3250.toDouble() + dx3250 * cos3250 - dy3250 * sin3250

            if (xRot3250 < minX3250) minX3250 = xRot3250
            if (xRot3250 > maxX3250) maxX3250 = xRot3250
        }

        val width3250 = maxX3250 - minX3250
        return width3250
            .takeIf { it.isFinite() && it > 0.0 }
            ?.toFloat()
            ?: Float.NaN
    }

    private fun normalizeAngleDeg3250(angleDeg3250: Float): Float {
        if (!angleDeg3250.isFinite()) return Float.NaN

        var normalized3250 = angleDeg3250 % 360f
        if (normalized3250 > 180f) normalized3250 -= 360f
        if (normalized3250 <= -180f) normalized3250 += 360f
        return normalized3250
    }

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

    private fun drawSeedClassification3250(
        c3250: Canvas,
        classifiedFirst3250: ClassifiedFirstEvidence3250
    ) {
        val box3250 =
            classifiedFirst3250.seedBox3250
                ?: return

        val diagonalPaint3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 1.0f
            }

        c3250.drawLine(
            box3250.left,
            box3250.top,
            box3250.right,
            box3250.bottom,
            diagonalPaint3250
        )

        c3250.drawLine(
            box3250.right,
            box3250.top,
            box3250.left,
            box3250.bottom,
            diagonalPaint3250
        )

        // TOP/BOTTOM se resaltan únicamente para auditoría visual.
        drawPoints3250(
            c3250 = c3250,
            pts3250 = classifiedFirst3250.topPts3250,
            color3250 = Color.rgb(255, 140, 0),
            radius3250 = 1.5f
        )

        drawPoints3250(
            c3250 = c3250,
            pts3250 = classifiedFirst3250.bottomPts3250,
            color3250 = Color.rgb(0, 220, 80),
            radius3250 = 1.5f
        )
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
