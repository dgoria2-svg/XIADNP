package com.dg.precaldnp.ui


import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.PointF
import android.graphics.RectF
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.core.graphics.get
import androidx.exifinterface.media.ExifInterface
import com.dg.precaldnp.R
import com.dg.precaldnp.facepipeline.common.CommonHole3250
import com.dg.precaldnp.facepipeline.common.DnpAuthority3250
import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import com.dg.precaldnp.facepipeline.common.DnpFitState3250
import com.dg.precaldnp.facepipeline.common.DnpPipelineStage3250
import com.dg.precaldnp.facepipeline.common.DnpStageTrace3250
import com.dg.precaldnp.facepipeline.common.MetricAuthority3250
import com.dg.precaldnp.facepipeline.common.MetricAuthorityStatus3250
import com.dg.precaldnp.facepipeline.construction.RimPolylineEvidence3250
import com.dg.precaldnp.facepipeline.fit.EyeFitResult3250
import com.dg.precaldnp.facepipeline.fit.PieceInHoleFit3250
import com.dg.precaldnp.facepipeline.fit.PieceInHoleFitInput3250
import com.dg.precaldnp.facepipeline.fit.PieceInHoleFitResult3250
import com.dg.precaldnp.facepipeline.fit.PieceInHoleSeedPose3250
import com.dg.precaldnp.facepipeline.metrics.DnpMetricsBuilder3250
import com.dg.precaldnp.facepipeline.seed.DebugPieceInHole3250
import com.dg.precaldnp.facepipeline.seed.GlobalFilRegistration3250
import com.dg.precaldnp.facepipeline.seed.IrisRadialHole3250
import com.dg.precaldnp.facepipeline.seed.RadialHoleContactProposal3250
import com.dg.precaldnp.facepipeline.seed.RadialHoleSourcePolyProposal3250
import com.dg.precaldnp.facepipeline.seed.RadialHoleWidthCandidate3250
import com.dg.precaldnp.facepipeline.seed.RadialHoleWidthInputProposal3250
import com.dg.precaldnp.facepipeline.seed.RadialHoleWidthRowProbe3250
import com.dg.precaldnp.facepipeline.seed.SeedFilXLineMatcher3250.findHboxXLine3250
import com.dg.precaldnp.facepipeline.seed.radialHoleBilateralValidationLogLine3250
import com.dg.precaldnp.facepipeline.seed.radialHoleWidthLogLine3250
import com.dg.precaldnp.facepipeline.seed.selectRadialHoleWidthCandidate3250
import com.dg.precaldnp.facepipeline.seed.solveRadialHoleV9FilFit3250
import com.dg.precaldnp.facepipeline.seed.validateRadialHoleWidthCrossEye3250
import com.dg.precaldnp.model.DnpShotHint3250
import com.dg.precaldnp.model.MeasurementResult
import com.dg.precaldnp.vision.BurstFusedEvidence3250
import com.dg.precaldnp.vision.EdgeMapBuilder3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import com.dg.precaldnp.vision.EyeEllipseMask3250
import com.dg.precaldnp.vision.FilContourBuilder3250
import com.dg.precaldnp.vision.GlobalPupilFrameAudit3250
import com.dg.precaldnp.vision.IrisDnpLandmarker3250
import com.dg.precaldnp.vision.LegacyRimRepro3250
import com.dg.precaldnp.vision.PolyArcFilFit3250
import com.dg.precaldnp.vision.PupilFrameEngine3250
import org.opencv.core.Rect
import java.io.ByteArrayInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt


@Suppress("SameParameterValue")
object DnpFacePipeline3250 {

    private const val TAG = "DnpFacePipeline3250"

    // Rama de auditoría legacy-rim:
    // ningún dibujo/debug del pipeline se guarda en galería.
    // LegacyRimRepro3250 corre en paralelo e independiente del EdgeMap oficial.
    private const val DEBUG_SAVE_PIPELINE_DRAWINGS_3250 = false

    // La pila de PNGs por candidato ya cumplió su función.
    // Conservamos sólo el mapa final fusionado del burst.
    private const val DEBUG_SAVE_LEGACY_RIM_REPRO_3250 = false
    private const val DEBUG_COLLECT_BURST_FUSED_EVIDENCE_3250 = false

    // Experimento DNP aislado: el EdgeMap oficial permanece intacto para Precal.
    // Sólo cambia la fuente de polilíneas dentro de DnpFacePipeline3250.
    private const val USE_DNP_V2_RIM_EXPERIMENT_3250 = true
    private const val DEBUG_DNP_V2_RIM_EXPERIMENT_3250 = false
    // Diagnostico temporal: exactamente 6 PNG = OLD poly OD/OI + NEW poly OD/OI + gray limpio OD/OI.
    // Radial/V10 quedan sin dump en esta corrida para no mezclar evidencia.
    private const val DEBUG_DNP_V2_SIX_IMAGES_3250 = false
    private const val DEBUG_DNP_DIRECT_MARCO_COMPARE_3250 = false
    private const val USE_DNP_HALF_WINNER_DIRECT_3250 = true
    private const val DEBUG_DNP_HALF_WINNER_DIRECT_3250 = false
    private const val USE_DNP_HALF_WINNER_MARCO_3250 = true
    private const val DEBUG_DNP_HALF_WINNER_MARCO_3250 = true
    private const val DEBUG_DNP_SHARED_GLOBAL_LIGHT_MARCO_3250 = false
    private const val DEBUG_DNP_HALF_SSR_MARCO_3250 = false
    private const val DEBUG_DNP_HALF_OLD_EDGEMAP_COMPARE_3250 = true
    private const val SUBSAMPLE_SCALE_3250 = 0.50f

    // Geometría temporal de referencia: conserva el ancho por ojo de la lógica
    // legacy, pero acerca la altura del ROI al gray de referencia (~306 px
    // para expH~191 px). No reescala imagen: sólo define el recorte.
    private const val ROI_REFERENCE_HEIGHT_SCALE_3250 = 1.13f

    private const val MAX_FINAL_FIT_CANDIDATES_3250 = 80
    private const val MAX_FINAL_FIT_POINTS_3250 = 700
    private const val MAX_FINAL_FIT_FIL_SAMPLES_3250 = 160
    private const val FINAL_FIT_TIMEOUT_MS_3250 = 1500L
    private const val STAGE_WARN_MS_3250 = 1500L
    private const val STAGE_FATAL_MS_3250 = 8000L
    private val stageTimingsLocal3250 = ThreadLocal<MutableMap<String, Long>?>()


    private data class BurstAuditMeta3250(
        val sessionId3250: String?,
        val runTag3250: String?,
        val phase3250: String?
    )

    private fun parseBurstAuditMeta3250(
        savedUri3250: Uri
    ): BurstAuditMeta3250? {
        val name3250 =
            savedUri3250.lastPathSegment
                ?: return null

        val newMatch3250 =
            Regex(
                "_BURST_(\\d{8}_\\d{6}_\\d{3}_\\d+)_" +
                        "(\\d{8}_\\d{6}_\\d{3})_" +
                        "(\\d+)_" +
                        "(TORCH_ON|TORCH_OFF|UNKNOWN)\\.(?:png|jpe?g)$",
                RegexOption.IGNORE_CASE
            )
                .find(
                    name3250
                )

        if (
            newMatch3250 != null
        ) {
            val sessionId3250 =
                newMatch3250.groupValues[1]

            val runTag3250 =
                newMatch3250.groupValues[2] +
                        "_" +
                        newMatch3250.groupValues[3] +
                        "_" +
                        newMatch3250.groupValues[4]

            return BurstAuditMeta3250(
                sessionId3250 =
                    sessionId3250,
                runTag3250 =
                    runTag3250,
                phase3250 =
                    newMatch3250.groupValues[4]
            )
        }

        // Compatibilidad con temporales creados antes de introducir sessionId.
        val oldMatch3250 =
            Regex(
                "_(\\d{8}_\\d{6}_\\d{3})_" +
                        "(\\d+)_" +
                        "(TORCH_ON|TORCH_OFF|UNKNOWN)\\.(?:png|jpe?g)$",
                RegexOption.IGNORE_CASE
            )
                .find(
                    name3250
                )

        return oldMatch3250
            ?.let { match3250 ->
                BurstAuditMeta3250(
                    sessionId3250 =
                        null,
                    runTag3250 =
                        match3250.groupValues[1] +
                                "_" +
                                match3250.groupValues[2] +
                                "_" +
                                match3250.groupValues[3],
                    phase3250 =
                        match3250.groupValues[3]
                )
            }
    }

    private inline fun <T> traceStage3250(
        name3250: String,
        block3250: () -> T
    ): T {
        val t0 = android.os.SystemClock.elapsedRealtime()
        Log.d(TAG, "STAGE_BEGIN3250 name=$name3250")
        return try {
            block3250()
        } finally {
            val dt = android.os.SystemClock.elapsedRealtime() - t0
            stageTimingsLocal3250.get()?.let { timings3250 ->
                timings3250[name3250] = (timings3250[name3250] ?: 0L) + dt
            }
            Log.d(TAG, "STAGE_END3250 name=$name3250 elapsedMs=$dt")
            if (dt >= STAGE_WARN_MS_3250) {
                val threshold3250 = if (dt >= STAGE_FATAL_MS_3250) STAGE_FATAL_MS_3250 else STAGE_WARN_MS_3250
                Log.w(TAG, "PIPELINE_SLOW_STAGE3250 name=$name3250 elapsedMs=$dt thresholdMs=$threshold3250")
            }
        }
    }

    private fun logPipelineTimingSummary3250(
        totalMs3250: Long,
        timings3250: Map<String, Long>
    ) {
        fun ms3250(name3250: String): Long = timings3250[name3250] ?: 0L
        val landmarksMs3250 = ms3250("estimate_iris_landmarks")
        val edgeMs3250 =
            ms3250("edge_od") +
                    ms3250("edge_oi") +
                    ms3250("eye_filter_od") +
                    ms3250("eye_filter_oi") +
                    ms3250("polyline_extract")
        val selectorMs3250 = ms3250("green_seed_od") + ms3250("green_seed_oi")
        val greenFitMs3250 = ms3250("green_to_fil_od") + ms3250("green_to_fil_oi")
        val renderMs3250 = ms3250("final_render")
        Log.d(
            TAG,
            "PIPELINE_TIMING3250 totalMs=$totalMs3250 landmarksMs=$landmarksMs3250 " +
                    "edgeMs=$edgeMs3250 selectorMs=$selectorMs3250 " +
                    "greenFitMs=$greenFitMs3250 renderMs=$renderMs3250"
        )
    }

    fun interface StageCb3250 {
        fun onStage(@StringRes resId: Int)
    }

    data class MeasureOut3250(
        val originalUriStr: String,
        val dbgPath3250: String?,
        val metrics: DnpMetrics3250,
        val finalAnnotatedUriStr3250: String? = null   // ✅ nuevo (no rompe)
    )

    data class CaptureQuality3250(
        val iso: Int?,
        val exposureNs: Long?,
        val aperture: Float?,
        val focalLength: Float?,
        val aeState: String?,
        val afState: String?,
        val exposureComp: Int?,
        val flashState: String?,
        val width: Int,
        val height: Int,
        val lapVar: Double,
        val contrastRange: Double,
        val brightnessMean: Double,
        val noiseEstimate: Double,
        val profile3250: String
    )

    data class IrisPack3250(
        val ok: Boolean,
        val midlineXpx: Float?,
        val midlineA: PointF?,
        val midlineB: PointF?,
        val pLeft: PointF?,
        val pRight: PointF?,
        val browLeftBottomYpx: Float?,
        val browRightBottomYpx: Float?,
        val eyeEllipsesGlobal3250: List<EyeEllipseMask3250>? = null,
        val maskPolysGlobal3250: List<List<PointF>>?,
        val browLeftPts3250: List<PointF>? = null,
        val browRightPts3250: List<PointF>? = null,
        val eyePolysFineGlobal3250: List<List<PointF>> = emptyList(),
        val browPolysFineGlobal3250: List<List<PointF>> = emptyList(),
        val nosePolyFineGlobal3250: List<PointF> = emptyList(),
        val mouthPolyFineGlobal3250: List<PointF> = emptyList(),
        val faceOvalFineGlobal3250: List<PointF> = emptyList(),
        val leftFaceSideFineGlobal3250: List<PointF> = emptyList(),
        val rightFaceSideFineGlobal3250: List<PointF> = emptyList(),
        val earPolysFineGlobal3250: List<List<PointF>> = emptyList()
    )
    data class GlobalPupilFrame3250(
        val originGlobal3250: PointF,
        val ux3250: Float,
        val uy3250: Float,
        val vx3250: Float,
        val vy3250: Float,
        val pupilDistancePx3250: Float
    )
    data class BoxesPack3250(
        val boxOdF: RectF,
        val boxOiF: RectF,
        val leftIsReal: Boolean,
        val rightIsReal: Boolean
    )
    data class RoiFrame3250(
        val rectGlobal3250: RectF,
        val splitXGlobal3250: Float,
        val pupilMidGlobal3250: PointF,
        val pupilDistancePx3250: Float,
        val pxPerMmGuess3250: Float
    )
    data class PupilPick(
        val od: PointF,
        val oi: PointF,
        val odDetected3250: Boolean,
        val oiDetected3250: Boolean,
        val src: String
    )
    data class RoiSrcPack3250(
        val roiOdRectF: RectF,
        val roiOiRectF: RectF,
        val roiOdCv: Rect,
        val roiOiCv: Rect,
        val pxPerMmGuessFace: Float,
        val bridgeRowYGlobal3250: Float,
        val midXBridgeGlobal3250: Float,
        val rimSrcBmp: Bitmap,
        val rimSrcBmpToRecycle: Bitmap?,
        val browBottomOdY: Float?,
        val browBottomOiY: Float?
    )

    data class FitPack3250(
        val pxPerMmFaceD: Double,
        val pxPerMmOd3250: Float = Float.NaN,
        val pxPerMmOi3250: Float = Float.NaN,
        val placedOdUsed: List<PointF>?,
        val placedOiUsed: List<PointF>?,
        val finalBottomOdYpx3250: Float? = null,
        val finalBottomOiYpx3250: Float? = null,
        val fitSourceOd3250: String = "green_to_fil_coverage_fit_missing",
        val fitSourceOi3250: String = "green_to_fil_coverage_fit_missing",
        val metricStatusOd3250: String = "",
        val metricStatusOi3250: String = "",
        val metricReasonOd3250: String = "",
        val metricReasonOi3250: String = "",
        val oldDetectorUsed3250: Boolean = false,
        val allowMirrorFallback3250: Boolean = false,
        val dbgPath3250: String?
    )

    data class Midline3250(
        val a: PointF,
        val b: PointF,
        val src: String,
        val estimated: Boolean
    ) {
        fun xAt(y: Float, w: Int): Float {
            val dy = (b.y - a.y)
            val x = if (abs(dy) < 1e-3f) {
                (a.x + b.x) * 0.5f
            } else {
                val t = (y - a.y) / dy
                a.x + t * (b.x - a.x)
            }
            return x.coerceIn(0f, (w - 1).toFloat())
        }
    }

    data class PupilsMidPack3250(
        var pupilOdDet: PointF,
        var pupilOiDet: PointF,
        val odOkReal: Boolean,
        val oiOkReal: Boolean,
        val hadBothReal: Boolean,

        val midline3250: Midline3250,
        val midXpxBridge3250: Float,
        val bridgeRowYpxGlobalForRoi: Float,

        val pupilOdForRoi: PointF,
        val pupilOiForRoi: PointF,
        val pupilPick: PupilPick
    )
    fun measureArcFitOnlyCore3250(
        ctx: Context,
        savedUri: Uri,
        sp: DnpShotHint3250,
        filOdMm: FilContourBuilder3250.ContourMm3250,
        filOiMm: FilContourBuilder3250.ContourMm3250,
        orderId3250: String,
        irisEngine: IrisDnpLandmarker3250?,
        pupilEngine: PupilFrameEngine3250,
        filOverInnerMmPerSide: Double,
        saveRingRoiDebug: Boolean = false,
        stage: StageCb3250? = null
    ): MeasureOut3250 {

        val stillBmp = loadBitmapOriented(ctx, savedUri)
            ?: return recoverableMeasureOut3250(
                savedUri = savedUri,
                reason3250 = "No se pudo leer la foto."
            )

        val burstAuditMeta3250 =
            parseBurstAuditMeta3250(
                savedUri
            )

        val burstAuditTag3250 =
            burstAuditMeta3250
                ?.runTag3250
        val filHboxMm = filOdMm.hboxFromPts
        val filVboxMm = filOdMm.vboxFromPts
        val pipelineTiming3250 = linkedMapOf<String, Long>()
        val pipelineStartMs3250 = android.os.SystemClock.elapsedRealtime()
        stageTimingsLocal3250.set(pipelineTiming3250)
        auditCaptureQuality3250(ctx, savedUri, stillBmp, null, "FULL")

        Log.d(
            "SHOT_HINT_3250",
            "still=${stillBmp.width}x${stillBmp.height} " +
                    "workEye=${sp.workEye3250} " +
                    "rightBox=${sp.rightBoxPreview} realR=${sp.rightBoxReal3250} " +
                    "leftBox=${sp.leftBoxPreview} realL=${sp.leftBoxReal3250}"
        )

        logFilParseContract3250("OD", filOdMm)
        logFilParseContract3250("OI", filOiMm)
        logFilReferences3250("OD", filOdMm)
        logFilReferences3250("OI", filOiMm)
// 1) Landmarks primero
        val iris = traceStage3250("estimate_iris_landmarks") {
            estimateIrisPack3250(stillBmp, irisEngine)
        }

        val globalPupilFrame3250 =
            if (
                iris.pLeft != null &&
                iris.pRight != null
            ) {
                buildGlobalPupilFrame3250(
                    pLeftGlobal3250 = iris.pLeft,
                    pRightGlobal3250 = iris.pRight
                )
            } else {
                null
            }

        Log.d(
            TAG,
            "GLOBAL_PUPIL_FRAME3250 " +
                    "origin=${globalPupilFrame3250?.originGlobal3250} " +
                    "u=(${globalPupilFrame3250?.ux3250},${globalPupilFrame3250?.uy3250}) " +
                    "v=(${globalPupilFrame3250?.vx3250},${globalPupilFrame3250?.vy3250}) " +
                    "dist=${globalPupilFrame3250?.pupilDistancePx3250}"
        )

        val pLeftGlobal3250 =
            iris.pLeft

        val pRightGlobal3250 =
            iris.pRight


// =========================================================
// NUEVO CAMINO: ROI FRAME ÚNICO
// =========================================================
        val roiFrame3250 =
            if (
                pLeftGlobal3250 != null &&
                pRightGlobal3250 != null
            ) {

                if (DEBUG_SAVE_PIPELINE_DRAWINGS_3250) {
                    dumpGlobalPupilFrame3250(
                        ctx3250 = ctx,
                        stillBmp3250 = stillBmp,
                        pLeft3250 = pLeftGlobal3250,
                        pRight3250 = pRightGlobal3250
                    )
                }

                buildRoiFrameFromPupilLine3250(
                    stillBmp3250 = stillBmp,
                    pLeft3250 = pLeftGlobal3250,
                    pRight3250 = pRightGlobal3250,
                    filHboxMm3250 = filHboxMm,
                    filVboxMm3250 = filVboxMm
                )

            } else {
                null
            }

// SOLO DEBUG POR AHORA
        if (
            DEBUG_SAVE_PIPELINE_DRAWINGS_3250 &&
            roiFrame3250 != null &&
            pLeftGlobal3250 != null &&
            pRightGlobal3250 != null
        ) {

            val dbgBmp3250 =
                stillBmp.copy(
                    Bitmap.Config.ARGB_8888,
                    true
                )

            val canvas3250 =
                android.graphics.Canvas(
                    dbgBmp3250
                )

            val framePaint3250 =
                android.graphics.Paint(
                    android.graphics.Paint.ANTI_ALIAS_FLAG
                ).apply {
                    color = Color.YELLOW
                    style = android.graphics.Paint.Style.STROKE
                    strokeWidth = 4f
                }

            val splitPaint3250 =
                android.graphics.Paint(
                    android.graphics.Paint.ANTI_ALIAS_FLAG
                ).apply {
                    color = Color.WHITE
                    style = android.graphics.Paint.Style.STROKE
                    strokeWidth = 4f
                }

            val pupilLinePaint3250 =
                android.graphics.Paint(
                    android.graphics.Paint.ANTI_ALIAS_FLAG
                ).apply {
                    color = Color.GREEN
                    style = android.graphics.Paint.Style.STROKE
                    strokeWidth = 4f
                }

            val r3250 =
                roiFrame3250.rectGlobal3250

            canvas3250.drawRect(
                r3250,
                framePaint3250
            )

            canvas3250.drawLine(
                pLeftGlobal3250.x,
                pLeftGlobal3250.y,
                pRightGlobal3250.x,
                pRightGlobal3250.y,
                pupilLinePaint3250
            )

            canvas3250.drawLine(
                roiFrame3250.splitXGlobal3250,
                r3250.top,
                roiFrame3250.splitXGlobal3250,
                r3250.bottom,
                splitPaint3250
            )

            saveDebugBitmap3250(
                ctx,
                dbgBmp3250,
                "roi_frame"
            )

            dbgBmp3250.recycle()
        }


// =========================================================
// DESDE ACÁ SIGUE EL PIPELINE VIEJO SIN TOCAR
// =========================================================

// 2) Boxes still
        val boxes = traceStage3250("resolve_boxes_mapping") {
            resolveBoxesStill3250(stillBmp, sp)
        }

// 3) topKill + máscara full simple no es en este lugar

// 4) Pupilas + midline ANTES del edge map
        val pm = traceStage3250("resolve_midline_pupils") {
            resolvePupilsAndMidline3250(
                stillBmp = stillBmp,
                iris = iris,
                boxes = boxes,
                pupilEngine = pupilEngine,
                isMirrored3250 = sp.isMirrored3250
            )
        }

// 5) ROI packs ANTES del edge map
        // El Global Frame sigue calculándose y se conserva como auditoría de posición.
        // La autoridad de recorte vuelve al ROI per-eye estable: midline + pupila real + FIL esperado.
        val roiSrc = traceStage3250("build_roi_legacy_geometry") {
            buildRoiAndRimSource3250(
                ctx = ctx,
                stillBmp = stillBmp,
                iris = iris,
                boxes = boxes,
                pm = pm,
                filHboxMm = filHboxMm,
                filVboxMm = filVboxMm,
                saveRingRoiDebug = saveRingRoiDebug
            )
        }

        Log.d(
            TAG,
            "ROI_AUTHORITY3250 source=LEGACY_MIDLINE_4060 " +
                    "globalFrameAuditOnly=${roiFrame3250 != null} " +
                    "od=${roiSrc.roiOdRectF} oi=${roiSrc.roiOiRectF}"
        )
        // 6) EDGE MAP ROI-LOCAL
        val w = stillBmp.width
        val h = stillBmp.height
        val nFullL = w.toLong() * h.toLong()

        if (nFullL <= 0L || nFullL > Int.MAX_VALUE.toLong()) {
            return recoverableMeasureOut3250(
                savedUri = savedUri,
                reason3250 = "EDGE3250: still demasiado grande w=$w h=$h (n=$nFullL)"
            )
        }

        // ROI exacto usado por el calce FIL final.
        val roiOdEdgeGlobal3250 = rectFToRectCoverPx3250(
            roiSrc.roiOdRectF,
            stillBmp.width,
            stillBmp.height
        )

        val roiOiEdgeGlobal3250 = rectFToRectCoverPx3250(
            roiSrc.roiOiRectF,
            stillBmp.width,
            stillBmp.height
        )

        val burstFusionSessionId3250 =
            burstAuditMeta3250
                ?.sessionId3250

        val burstFusionRunTag3250 =
            burstAuditMeta3250
                ?.runTag3250

        if (
            DEBUG_COLLECT_BURST_FUSED_EVIDENCE_3250 &&
            burstFusionSessionId3250 != null &&
            burstFusionRunTag3250 != null
        ) {
            traceStage3250(
                "burst_fused_evidence_collect"
            ) {
                BurstFusedEvidence3250
                    .collectFrameFromBitmap3250(
                        stillBmp3250 =
                            stillBmp,
                        sessionId3250 =
                            burstFusionSessionId3250,
                        runTag3250 =
                            burstFusionRunTag3250,
                        phase3250 =
                            burstAuditMeta3250
                                ?.phase3250
                                ?: "UNKNOWN",
                        pupilOdGlobal3250 =
                            pm.pupilOdForRoi,
                        pupilOiGlobal3250 =
                            pm.pupilOiForRoi,
                        roiOdGlobal3250 =
                            roiOdEdgeGlobal3250,
                        roiOiGlobal3250 =
                            roiOiEdgeGlobal3250
                    )
            }
        }

        val captureQualityOd3250 =
            auditCaptureQuality3250(ctx, savedUri, stillBmp, roiOdEdgeGlobal3250, "OD")
        val captureQualityOi3250 =
            auditCaptureQuality3250(ctx, savedUri, stillBmp, roiOiEdgeGlobal3250, "OI")
        val edgeCaptureProfile3250 =
            selectEdgeCaptureProfile3250(captureQualityOd3250, captureQualityOi3250)
        Log.d(
            TAG,
            "CAPTURE_PROFILE3250 scope=EDGE_ROI selected=$edgeCaptureProfile3250 od=${captureQualityOd3250.profile3250} oi=${captureQualityOi3250.profile3250}"
        )

        Log.d(
            TAG,
            "ROI_OFFICIAL OD stage=construction source=roiFromMidline reason=construction_adapter fitState=NA rectF=${roiSrc.roiOdRectF} rectI=$roiOdEdgeGlobal3250"
        )

        Log.d(
            TAG,
            "ROI_OFFICIAL OI stage=construction source=roiFromMidline reason=construction_adapter fitState=NA rectF=${roiSrc.roiOiRectF} rectI=$roiOiEdgeGlobal3250"
        )
        val edgeAnatomyMasksOd3250 =
            buildEdgeAnatomyMasksRoiLocal3250(
                ctx3250 = ctx,
                stillBmp3250 = stillBmp,
                eyeLabel3250 = "OD",
                iris3250 = iris,
                roi3250 = roiOdEdgeGlobal3250,
                pupilGlobal3250 = pm.pupilOdForRoi,
                pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace,
                w3250 = roiOdEdgeGlobal3250.width(),
                h3250 = roiOdEdgeGlobal3250.height()
            )
        val edgeAnatomyMasksOi3250 =
            buildEdgeAnatomyMasksRoiLocal3250(
                ctx3250 = ctx,
                stillBmp3250 = stillBmp,
                eyeLabel3250 = "OI",
                iris3250 = iris,
                roi3250 = roiOiEdgeGlobal3250,
                pupilGlobal3250 = pm.pupilOiForRoi,
                pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace,
                w3250 = roiOiEdgeGlobal3250.width(),
                h3250 = roiOiEdgeGlobal3250.height()
            )
        if (DEBUG_SAVE_LEGACY_RIM_REPRO_3250) {

            traceStage3250("legacy_rim_repro_od") {
                LegacyRimRepro3250.runAuditFromBitmap3250(
                    ctx3250 = ctx,
                    stillBmp3250 = stillBmp,
                    roi3250 = roiOdEdgeGlobal3250,
                    debugTag3250 = "OD",
                    runTag3250 = burstAuditTag3250
                )
            }

            traceStage3250("legacy_rim_repro_oi") {
                LegacyRimRepro3250.runAuditFromBitmap3250(
                    ctx3250 = ctx,
                    stillBmp3250 = stillBmp,
                    roi3250 = roiOiEdgeGlobal3250,
                    debugTag3250 = "OI",
                    runTag3250 = burstAuditTag3250
                )
            }

            traceStage3250("global_pupil_frame_audit") {
                GlobalPupilFrameAudit3250.runAuditFromBitmap3250(
                    ctx3250 = ctx,
                    stillBmp3250 = stillBmp,
                    pupilOdGlobal3250 = pm.pupilOdForRoi,
                    pupilOiGlobal3250 = pm.pupilOiForRoi,
                    roiOdGlobal3250 = roiOdEdgeGlobal3250,
                    roiOiGlobal3250 = roiOiEdgeGlobal3250,
                    runTag3250 = burstAuditTag3250
                )
            }
        }

        val edgePackOd3250 = traceStage3250("edge_od") {
            try {
                EdgeMapBuilder3250.buildRoiEdgePackFromBitmap3250(
                    ctx3250 = null,
                    stillBmp = stillBmp,
                    roiRectGlobal3250 = roiOdEdgeGlobal3250,
                    debugTag3250 = "OD",
                    vetoMaskRoiU83250 =
                        edgeAnatomyMasksOd3250.hardVetoU83250,
                    softVetoMaskRoiU83250 =
                        edgeAnatomyMasksOd3250.softVetoU83250
                )
            } catch (t: Throwable) {
                Log.e(TAG, "CHK3250 FAIL ROI EDGE OD", t)
                return recoverableMeasureOut3250(
                    savedUri = savedUri,
                    reason3250 = "ROI edge OD failed: ${t.javaClass.simpleName}"
                )
            }
        }
        val edgePackOi3250 = traceStage3250("edge_oi") {
            try {
                EdgeMapBuilder3250.buildRoiEdgePackFromBitmap3250(
                    ctx3250 = null,
                    stillBmp = stillBmp,
                    roiRectGlobal3250 = roiOiEdgeGlobal3250,
                    debugTag3250 = "OI",
                    vetoMaskRoiU83250 =
                        edgeAnatomyMasksOi3250.hardVetoU83250,
                    softVetoMaskRoiU83250 =
                        edgeAnatomyMasksOi3250.softVetoU83250
                )
            } catch (t: Throwable) {
                Log.e(TAG, "CHK3250 FAIL ROI EDGE OI", t)
                return recoverableMeasureOut3250(
                    savedUri = savedUri,
                    reason3250 = "ROI edge OI failed: ${t.javaClass.simpleName}"
                )
            }
        }

        fun filPriorAnchorFromPupilLine3250(
            roiW3250: Int,
            roiH3250: Int,
            pupilLocal3250: PointF
        ): PointF {
            val roiCenterX3250 = roiW3250 * 0.5f
            val roiCenterY3250 = roiH3250 * 0.5f
            return PointF(
                roiCenterX3250 + (pupilLocal3250.x - roiCenterX3250) * 0.50f,
                roiCenterY3250 + (pupilLocal3250.y - roiCenterY3250) * 0.50f
            )
        }

        data class FilParserPriorPlacement3250(
            val ptsLocal3250: List<PointF>,
            val ptsMm3250: List<PointF>,
            val priorAnchorLocal3250: PointF,
            val centerMm3250: PointF,
            val originLocal3250: PointF,
            val pxPerMmGuess3250: Float,

            // HBOX REAL DEL FIL RECONSTRUIDO DESDE SUS PUNTOS
            val hboxFromPtsMm3250: Double,

            val source3250: String
        )

        fun placeFilParserPriorInRoi3250(
            eyeLabel3250: String,
            contour3250: FilContourBuilder3250.ContourMm3250,
            roi3250: android.graphics.Rect,
            pupilGlobal3250: PointF,
            pxPerMmGuess3250: Float
        ): FilParserPriorPlacement3250 {
            val pupilLocal3250 = PointF(
                pupilGlobal3250.x - roi3250.left.toFloat(),
                pupilGlobal3250.y - roi3250.top.toFloat()
            )
            val priorAnchorLocal3250 = filPriorAnchorFromPupilLine3250(
                roiW3250 = roi3250.width(),
                roiH3250 = roi3250.height(),
                pupilLocal3250 = pupilLocal3250
            )
            val pxMm3250 = pxPerMmGuess3250.takeIf { it.isFinite() && it > 0f } ?: 1f
            val centerMm3250 = contour3250.bboxCenterMm
            val originLocal3250 = PointF(
                priorAnchorLocal3250.x + (0f - centerMm3250.x) * pxMm3250,
                priorAnchorLocal3250.y - (0f - centerMm3250.y) * pxMm3250
            )

            Log.d(
                TAG,
                "FIL_FROM_PARSER3250[$eyeLabel3250] pts=${contour3250.ptsMm.size} " +
                        "bboxCenterMm=${formatPointF3250(centerMm3250)} " +
                        "hboxFromPts=${fmtD3250(contour3250.hboxFromPts)} vboxFromPts=${
                            fmtD3250(
                                contour3250.vboxFromPts
                            )
                        } " +
                        "hboxFile=${fmtD3250(contour3250.hboxFileMm3250)} vboxFile=${
                            fmtD3250(
                                contour3250.vboxFileMm3250
                            )
                        }"
            )

            Log.d(
                TAG,
                "FIL_PRIOR_FROM_PARSER3250[$eyeLabel3250] " +
                        "priorAnchorLocal=${formatPointF3250(priorAnchorLocal3250)} " +
                        "originLocal=${formatPointF3250(originLocal3250)} " +
                        "centerMm=${formatPointF3250(centerMm3250)} " +
                        "pxmmGuess=${fmt13250(pxMm3250)} " +
                        "source=PARSER_PRIOR_FOR_RADIAL_AND_SCANNER"
            )
            fun mmToPriorLocalPx3250(p3250: PointF): PointF {
                return PointF(
                    priorAnchorLocal3250.x + (p3250.x - centerMm3250.x) * pxMm3250,
                    priorAnchorLocal3250.y - (p3250.y - centerMm3250.y) * pxMm3250
                )
            }

            val placed3250 = contour3250.ptsMm.map { p3250 ->
                mmToPriorLocalPx3250(p3250)
            }
            val placedBox3250 = bboxOf3250(placed3250)
            val pA90Mm3250 = nearestFilPointByAngleMm3250(contour3250.ptsMm, 90.0)
            val pA270Mm3250 = nearestFilPointByAngleMm3250(contour3250.ptsMm, 270.0)
            val pA90Px3250 = pA90Mm3250?.let { mmToPriorLocalPx3250(it) }
            val pA270Px3250 = pA270Mm3250?.let { mmToPriorLocalPx3250(it) }
            val a90IsUpper3250 = pA90Px3250?.let { it.y < priorAnchorLocal3250.y } == true
            val a270IsLower3250 = pA270Px3250?.let { it.y > priorAnchorLocal3250.y } == true
            Log.d(
                TAG,
                "FIL_Y_AXIS_AUDIT3250[$eyeLabel3250] " +
                        "pA90_mm=${formatPointF3250(pA90Mm3250)} pA270_mm=${
                            formatPointF3250(
                                pA270Mm3250
                            )
                        } " +
                        "pA90_px=${formatPointF3250(pA90Px3250)} pA270_px=${
                            formatPointF3250(
                                pA270Px3250
                            )
                        } " +
                        "centerY=${fmt13250(priorAnchorLocal3250.y)} expectA90Upper=$a90IsUpper3250 expectA270Lower=$a270IsLower3250"
            )
            Log.d(
                TAG,
                "FIL_INITIAL_PRIOR_FROM_PARSER3250[$eyeLabel3250] source=FIL_INITIAL_PRIOR_FROM_PARSER " +
                        "priorAnchorLocal=${formatPointF3250(priorAnchorLocal3250)} " +
                        "pupilLocal=${formatPointF3250(pupilLocal3250)} " +
                        "pxmm=${fmt13250(pxMm3250)} bboxLocal=${formatRectF3250(placedBox3250)} " +
                        "centerLocal=${
                            formatPointF3250(placedBox3250?.let {
                                PointF(
                                    it.centerX(),
                                    it.centerY()
                                )
                            })
                        }"
            )
            return FilParserPriorPlacement3250(
                ptsLocal3250 = placed3250,
                ptsMm3250 = contour3250.ptsMm,
                priorAnchorLocal3250 = priorAnchorLocal3250,
                centerMm3250 = centerMm3250,
                originLocal3250 = originLocal3250,
                pxPerMmGuess3250 = pxMm3250,
                hboxFromPtsMm3250 = contour3250.hboxFromPts,
                source3250 = "FIL_PARSER_PRIOR_ONLY"
            )
        }

        fun observedNasalVboxXAtPupilLine3250(
            eyeLabel3250: String,
            sourcePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
            pupilLocal3250: PointF,
            midlineXLocal3250: Float,
            pxPerMm3250: Float
        ): Pair<Float, Int> {
            val nasalDir3250 =
                if (eyeLabel3250 == "OD") 1f else -1f

            if (!pxPerMm3250.isFinite() || pxPerMm3250 <= 0.1f) {
                return Float.NaN to 0
            }

            val minDistPx3250 = 22.5f * pxPerMm3250
            val maxDistPx3250 = 25.5f * pxPerMm3250
            val yBandPx3250 = max(8f, 2.0f * pxPerMm3250)

            val xs3250 = ArrayList<Float>()

            for (poly3250 in sourcePolys3250) {
                for (p3250 in poly3250.pointsLocal) {

                    if (!p3250.x.isFinite() || !p3250.y.isFinite()) {
                        continue
                    }

                    if (abs(p3250.y - pupilLocal3250.y) > yBandPx3250) {
                        continue
                    }

                    val nasalDistFromPupilPx3250 =
                        (p3250.x - pupilLocal3250.x) * nasalDir3250

                    val betweenPupilAndMidline3250 =
                        (midlineXLocal3250 - p3250.x) * nasalDir3250 >= -4f

                    if (
                        nasalDistFromPupilPx3250 >= minDistPx3250 &&
                        nasalDistFromPupilPx3250 <= maxDistPx3250 &&
                        betweenPupilAndMidline3250
                    ) {
                        xs3250 += p3250.x
                    }
                }
            }

            return medianFloat3250(xs3250) to xs3250.size
        }

        fun filNasalVboxXAtY3250(
            eyeLabel3250: String,
            filPtsLocal3250: List<PointF>,
            queryY3250: Float,
            pxPerMm3250: Float
        ): Float {
            val yBandPx3250 =
                if (pxPerMm3250.isFinite() && pxPerMm3250 > 0.1f) {
                    max(8f, 2.0f * pxPerMm3250)
                } else {
                    10f
                }

            val xsAtY3250 = filPtsLocal3250
                .filter { p3250 ->
                    p3250.x.isFinite() &&
                            p3250.y.isFinite() &&
                            abs(p3250.y - queryY3250) <= yBandPx3250
                }
                .map { it.x }

            if (xsAtY3250.isNotEmpty()) {
                return if (eyeLabel3250 == "OD") {
                    xsAtY3250.maxOrNull() ?: Float.NaN
                } else {
                    xsAtY3250.minOrNull() ?: Float.NaN
                }
            }

            val allXs3250 = filPtsLocal3250
                .filter { it.x.isFinite() }
                .map { it.x }

            if (allXs3250.isEmpty()) return Float.NaN

            return if (eyeLabel3250 == "OD") {
                allXs3250.maxOrNull() ?: Float.NaN
            } else {
                allXs3250.minOrNull() ?: Float.NaN
            }
        }

        fun buildCorrectedFilPriorFromFilInput3250(
            eyeLabel3250: String,
            filInput3250: FilParserPriorPlacement3250,
            sourcePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
            pupilLocal3250: PointF,
            midlineXLocal3250: Float,
            pxPerMm3250: Float,
            filVboxMm3250: Float
        ): FilParserPriorPlacement3250 {
            val nasalDir3250 =
                if (eyeLabel3250 == "OD") 1f else -1f

            val pxmmOk3250 =
                pxPerMm3250.isFinite() && pxPerMm3250 > 0.1f

            val targetAnchorY3250 =
                if (pxmmOk3250) {
                    pupilLocal3250.y + filVboxMm3250 * 0.05f * pxPerMm3250
                } else {
                    filInput3250.priorAnchorLocal3250.y
                }

            val shiftY3250 =
                targetAnchorY3250 - filInput3250.priorAnchorLocal3250.y

            val filQueryYBefore3250 =
                pupilLocal3250.y - shiftY3250

            val filNasalVboxXBefore3250 =
                filNasalVboxXAtY3250(
                    eyeLabel3250 = eyeLabel3250,
                    filPtsLocal3250 = filInput3250.ptsLocal3250,
                    queryY3250 = filQueryYBefore3250,
                    pxPerMm3250 = pxPerMm3250
                )

            val observedPair3250 =
                observedNasalVboxXAtPupilLine3250(
                    eyeLabel3250 = eyeLabel3250,
                    sourcePolys3250 = sourcePolys3250,
                    pupilLocal3250 = pupilLocal3250,
                    midlineXLocal3250 = midlineXLocal3250,
                    pxPerMm3250 = pxPerMm3250
                )

            val observedNasalVboxX3250 = observedPair3250.first
            val observedPts3250 = observedPair3250.second

            val anatomicalNasalVboxX3250 =
                if (pxmmOk3250) {
                    pupilLocal3250.x + nasalDir3250 * (24.0f * pxPerMm3250)
                } else {
                    Float.NaN
                }

            val useObservedX3250 =
                observedPts3250 >= 3 && observedNasalVboxX3250.isFinite()

            val targetNasalVboxX3250 =
                if (useObservedX3250) {
                    observedNasalVboxX3250
                } else {
                    anatomicalNasalVboxX3250
                }

            val shiftX3250 =
                if (
                    targetNasalVboxX3250.isFinite() &&
                    filNasalVboxXBefore3250.isFinite()
                ) {
                    targetNasalVboxX3250 - filNasalVboxXBefore3250
                } else {
                    0f
                }

            val correctedPts3250 =
                filInput3250.ptsLocal3250.map { p3250 ->
                    PointF(
                        p3250.x + shiftX3250,
                        p3250.y + shiftY3250
                    )
                }

            val correctedAnchor3250 = PointF(
                filInput3250.priorAnchorLocal3250.x + shiftX3250,
                filInput3250.priorAnchorLocal3250.y + shiftY3250
            )

            val correctedOrigin3250 = PointF(
                filInput3250.originLocal3250.x + shiftX3250,
                filInput3250.originLocal3250.y + shiftY3250
            )

            val source3250 =
                if (useObservedX3250) {
                    "FIL_PRIOR_CORRECTED_NASAL_VBOX_OBSERVED_X_PUPIL_PLUS_15VBOX_Y"
                } else {
                    "FIL_PRIOR_CORRECTED_NASAL_VBOX_ANATOMIC_X_PUPIL_PLUS_15VBOX_Y"
                }

            Log.d(
                TAG,
                "FIL_PRIOR_CORRECTED_FROM_FIL_INPUT3250[$eyeLabel3250] " +
                        "source=$source3250 " +
                        "pupil=${formatPointF3250(pupilLocal3250)} " +
                        "midlineX=${fmt13250(midlineXLocal3250)} " +
                        "pxmm=${fmt13250(pxPerMm3250)} " +
                        "inputAnchor=${formatPointF3250(filInput3250.priorAnchorLocal3250)} " +
                        "targetAnchorY=${fmt13250(targetAnchorY3250)} " +
                        "shiftY=${fmt13250(shiftY3250)} " +
                        "filQueryYBefore=${fmt13250(filQueryYBefore3250)} " +
                        "filNasalVboxXBefore=${fmt13250(filNasalVboxXBefore3250)} " +
                        "observedPts=$observedPts3250 " +
                        "observedNasalVboxX=${fmt13250(observedNasalVboxX3250)} " +
                        "targetNasalVboxX=${fmt13250(targetNasalVboxX3250)} " +
                        "shiftX=${fmt13250(shiftX3250)} " +
                        "correctedAnchor=${formatPointF3250(correctedAnchor3250)}"
            )

            return FilParserPriorPlacement3250(
                ptsLocal3250 = correctedPts3250,
                ptsMm3250 = filInput3250.ptsMm3250,
                priorAnchorLocal3250 = correctedAnchor3250,
                centerMm3250 = filInput3250.centerMm3250,
                originLocal3250 = correctedOrigin3250,
                pxPerMmGuess3250 = filInput3250.pxPerMmGuess3250,
                hboxFromPtsMm3250 =
                    filInput3250.hboxFromPtsMm3250,
                source3250 = source3250
            )
        }

        val filInputOd3250 = placeFilParserPriorInRoi3250(
            eyeLabel3250 = "OD",
            contour3250 = filOdMm,
            roi3250 = edgePackOd3250.roiRectGlobal3250,
            pupilGlobal3250 = pm.pupilOdForRoi,
            pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace
        )

        val filInputOi3250 = placeFilParserPriorInRoi3250(
            eyeLabel3250 = "OI",
            contour3250 = filOiMm,
            roi3250 = edgePackOi3250.roiRectGlobal3250,
            pupilGlobal3250 = pm.pupilOiForRoi,
            pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace
        )
// -----------------------------------------------------------------
// FUENTE OFICIAL PARA CONSTRUIR POLILÍNEAS
//
// gray crudo
// → EdgeMap
// → hard anatómico
// → polilíneas
//
// La rama blurSoft + blurStrong queda sólo para comparación.
// -----------------------------------------------------------------
        fun applyDnpV2HardVeto3250(
            edgeU83250: ByteArray,
            hardMaskU83250: ByteArray?
        ): ByteArray {
            val out3250 = edgeU83250.copyOf()
            if (hardMaskU83250 == null || hardMaskU83250.size != out3250.size) {
                return out3250
            }
            for (i3250 in out3250.indices) {
                if ((hardMaskU83250[i3250].toInt() and 0xFF) != 0) {
                    out3250[i3250] = 0
                }
            }
            return out3250
        }

        val dnpV2EvidenceOd3250 =
            if (USE_DNP_V2_RIM_EXPERIMENT_3250) {
                LegacyRimRepro3250.buildEvidence3250(
                    grayU83250 = edgePackOd3250.grayU83250,
                    w3250 = edgePackOd3250.w3250,
                    h3250 = edgePackOd3250.h3250,
                    softVetoMaskU83250 = edgeAnatomyMasksOd3250.softVetoU83250,
                    debugTag3250 = "OD"
                )
            } else {
                null
            }

        val dnpV2EvidenceOi3250 =
            if (USE_DNP_V2_RIM_EXPERIMENT_3250) {
                LegacyRimRepro3250.buildEvidence3250(
                    grayU83250 = edgePackOi3250.grayU83250,
                    w3250 = edgePackOi3250.w3250,
                    h3250 = edgePackOi3250.h3250,
                    softVetoMaskU83250 = edgeAnatomyMasksOi3250.softVetoU83250,
                    debugTag3250 = "OI"
                )
            } else {
                null
            }

        // ---------------------------------------------------------
        // DNP HALF-WINNER DIRECT
        //
        // El winner COMPLETO se submuestrea antes del crop.
        // Luego el gray se restaura al tamaño del ROI sólo para mantener
        // coordenadas/máscaras del pipeline. El detalle fino ya fue eliminado.
        // ---------------------------------------------------------
        val subsampledGrayOdU83250 =
            LegacyRimRepro3250.buildSubsampledWinnerGrayRestoredRoi3250(
                stillBmp3250 = stillBmp,
                roiGlobal3250 = edgePackOd3250.roiRectGlobal3250,
                scale3250 = SUBSAMPLE_SCALE_3250,
                outW3250 = edgePackOd3250.w3250,
                outH3250 = edgePackOd3250.h3250,
                debugTag3250 = "OD"
            )

        val subsampledGrayOiU83250 =
            LegacyRimRepro3250.buildSubsampledWinnerGrayRestoredRoi3250(
                stillBmp3250 = stillBmp,
                roiGlobal3250 = edgePackOi3250.roiRectGlobal3250,
                scale3250 = SUBSAMPLE_SCALE_3250,
                outW3250 = edgePackOi3250.w3250,
                outH3250 = edgePackOi3250.h3250,
                debugTag3250 = "OI"
            )

        // ---------------------------------------------------------
        // DIAGNÓSTICO: iluminación GLOBAL COMPARTIDA OD/OI.
        // ---------------------------------------------------------
        val sharedGlobalLight3250 =
            if (DEBUG_DNP_SHARED_GLOBAL_LIGHT_MARCO_3250) {
                LegacyRimRepro3250.buildSharedGlobalLightNormalizedRestoredRois3250(
                    stillBmp3250 = stillBmp,
                    roiOdGlobal3250 = edgePackOd3250.roiRectGlobal3250,
                    roiOiGlobal3250 = edgePackOi3250.roiRectGlobal3250,
                    scale3250 = SUBSAMPLE_SCALE_3250,
                    outOdW3250 = edgePackOd3250.w3250,
                    outOdH3250 = edgePackOd3250.h3250,
                    outOiW3250 = edgePackOi3250.w3250,
                    outOiH3250 = edgePackOi3250.h3250,
                    debugTag3250 = "OD_OI_SHARED"
                )
            } else {
                null
            }

        val sharedGlobalMarcoOd3250 =
            sharedGlobalLight3250
                ?.let {
                    LegacyRimRepro3250.buildDirectMarcoEdges3250(
                        grayU83250 = it.odGrayU83250,
                        w3250 = edgePackOd3250.w3250,
                        h3250 = edgePackOd3250.h3250,
                        debugTag3250 = "OD_HALF_GLOBAL_LIGHT"
                    )
                }

        val sharedGlobalMarcoOi3250 =
            sharedGlobalLight3250
                ?.let {
                    LegacyRimRepro3250.buildDirectMarcoEdges3250(
                        grayU83250 = it.oiGrayU83250,
                        w3250 = edgePackOi3250.w3250,
                        h3250 = edgePackOi3250.h3250,
                        debugTag3250 = "OI_HALF_GLOBAL_LIGHT"
                    )
                }

        val halfSsrNormOd3250 =
            if (DEBUG_DNP_HALF_SSR_MARCO_3250) LegacyRimRepro3250.buildIlluminationNormalizedGray3250(
                grayU83250 = subsampledGrayOdU83250,
                w3250 = edgePackOd3250.w3250,
                h3250 = edgePackOd3250.h3250,
                debugTag3250 = "OD_HALF_SSR"
            ) else null

        val halfSsrNormOi3250 =
            if (DEBUG_DNP_HALF_SSR_MARCO_3250) LegacyRimRepro3250.buildIlluminationNormalizedGray3250(
                grayU83250 = subsampledGrayOiU83250,
                w3250 = edgePackOi3250.w3250,
                h3250 = edgePackOi3250.h3250,
                debugTag3250 = "OI_HALF_SSR"
            ) else null

        val halfSsrMarcoOd3250 = halfSsrNormOd3250?.let { LegacyRimRepro3250.buildDirectMarcoEdges3250(
            grayU83250 = it.grayU83250,
            w3250 = edgePackOd3250.w3250,
            h3250 = edgePackOd3250.h3250,
            debugTag3250 = "OD_HALF_SSR_NORM"
        ) }
        val halfSsrMarcoOi3250 = halfSsrNormOi3250?.let { LegacyRimRepro3250.buildDirectMarcoEdges3250(
            grayU83250 = it.grayU83250,
            w3250 = edgePackOi3250.w3250,
            h3250 = edgePackOi3250.h3250,
            debugTag3250 = "OI_HALF_SSR_NORM"
        ) }

        val halfDirectMarcoOd3250 =
            LegacyRimRepro3250.buildDirectMarcoEdges3250(
                grayU83250 = subsampledGrayOdU83250,
                w3250 = edgePackOd3250.w3250,
                h3250 = edgePackOd3250.h3250,
                debugTag3250 = "OD_HALF_RESTORED"
            )

        val halfDirectMarcoOi3250 =
            LegacyRimRepro3250.buildDirectMarcoEdges3250(
                grayU83250 = subsampledGrayOiU83250,
                w3250 = edgePackOi3250.w3250,
                h3250 = edgePackOi3250.h3250,
                debugTag3250 = "OI_HALF_RESTORED"
            )

        val halfDirectEdgeOdU83250 =
            halfDirectMarcoOd3250.directEdgeU83250

        val halfDirectEdgeOiU83250 =
            halfDirectMarcoOi3250.directEdgeU83250

        val halfMarcoEdgeOdU83250 =
            halfDirectMarcoOd3250.marcoEdgeU83250

        val halfMarcoEdgeOiU83250 =
            halfDirectMarcoOi3250.marcoEdgeU83250

        val officialEdgeInputSource3250 =
            if (USE_DNP_HALF_WINNER_MARCO_3250) {
                "DNP_HALF_WINNER_MARCO_SIGMA2_RELATIVE_CANNY"
            } else if (USE_DNP_HALF_WINNER_DIRECT_3250) {
                "DNP_HALF_WINNER_DIRECT_60_150"
            } else if (USE_DNP_V2_RIM_EXPERIMENT_3250) {
                "DNP_EXPERIMENT_PY_V2_SOFT_COHERENCE_HARD3250"
            } else {
                "DETECTOR_INPUT_RAW_GRAY_HARD_ANATOMY_VETO3250"
            }

        val officialEdgeInputOdU83250 =
            if (USE_DNP_HALF_WINNER_MARCO_3250) {
                applyDnpV2HardVeto3250(
                    edgeU83250 = halfMarcoEdgeOdU83250,
                    hardMaskU83250 = edgeAnatomyMasksOd3250.hardVetoU83250
                )
            } else if (USE_DNP_HALF_WINNER_DIRECT_3250) {
                applyDnpV2HardVeto3250(
                    edgeU83250 = halfDirectEdgeOdU83250,
                    hardMaskU83250 = edgeAnatomyMasksOd3250.hardVetoU83250
                )
            } else {
                dnpV2EvidenceOd3250
                    ?.edgeBinaryU83250
                    ?.let { edge3250 ->
                        applyDnpV2HardVeto3250(
                            edgeU83250 = edge3250,
                            hardMaskU83250 = edgeAnatomyMasksOd3250.hardVetoU83250
                        )
                    }
                    ?: edgePackOd3250.detectorInputU83250
            }

        val officialEdgeInputOiU83250 =
            if (USE_DNP_HALF_WINNER_MARCO_3250) {
                applyDnpV2HardVeto3250(
                    edgeU83250 = halfMarcoEdgeOiU83250,
                    hardMaskU83250 = edgeAnatomyMasksOi3250.hardVetoU83250
                )
            } else if (USE_DNP_HALF_WINNER_DIRECT_3250) {
                applyDnpV2HardVeto3250(
                    edgeU83250 = halfDirectEdgeOiU83250,
                    hardMaskU83250 = edgeAnatomyMasksOi3250.hardVetoU83250
                )
            } else {
                dnpV2EvidenceOi3250
                    ?.edgeBinaryU83250
                    ?.let { edge3250 ->
                        applyDnpV2HardVeto3250(
                            edgeU83250 = edge3250,
                            hardMaskU83250 = edgeAnatomyMasksOi3250.hardVetoU83250
                        )
                    }
                    ?: edgePackOi3250.detectorInputU83250
            }

        Log.d(
            TAG,
            "DNP_RIM_EXPERIMENT_BINARY3250 " +
                    "enabled=$USE_DNP_V2_RIM_EXPERIMENT_3250 " +
                    "source=$officialEdgeInputSource3250 " +
                    "edgeMapPrecalUntouched=true " +
                    "odV2RawNZ=${dnpV2EvidenceOd3250?.edgeRawBinaryU83250?.let(::countNzU83250) ?: -1} " +
                    "odGateNZ=${dnpV2EvidenceOd3250?.edgeBinaryU83250?.let(::countNzU83250) ?: -1} " +
                    "odHardNZ=${countNzU83250(officialEdgeInputOdU83250)} " +
                    "oiV2RawNZ=${dnpV2EvidenceOi3250?.edgeRawBinaryU83250?.let(::countNzU83250) ?: -1} " +
                    "oiGateNZ=${dnpV2EvidenceOi3250?.edgeBinaryU83250?.let(::countNzU83250) ?: -1} " +
                    "oiHardNZ=${countNzU83250(officialEdgeInputOiU83250)}"
        )


        fun buildEdgePolys3250(
            eyeLabel3250: String,
            edgeU83250: ByteArray,
            w3250: Int,
            h3250: Int,
            roiLeft3250: Int,
            roiTop3250: Int,
            pxPerMmGuess3250: Float,
            pupilGlobal3250: PointF
        ): EdgeMapPolylineDebug3250.Result3250 {
            traceStage3250("build_edge_polys") {
                val raw3250 = EdgeMapPolylineDebug3250.extractAll3250(
                    edgeU8 = edgeU83250,
                    w = w3250,
                    h = h3250,
                    roiLeft = roiLeft3250,
                    roiTop = roiTop3250,
                    minAreaPx = 0.0,
                    minPerimeterPx = 6.0,
                    minPoints = 4,
                    approxEpsilonPx = 0.0
                )

                val noiseFiltered3250 = filterExtractedPolylineNoise3250(
                    eyeLabel3250 = eyeLabel3250,
                    input3250 = raw3250.polylines,
                    roiW3250 = w3250,
                    roiH3250 = h3250
                )

                val polyAnchorHints3250 =
                    noiseFiltered3250.mapIndexedNotNull { polyIndex3250, poly3250 ->

                        val role3250 =
                            classifyPrePolylineRole3250(
                                eyeLabel3250 = eyeLabel3250,
                                poly3250 = poly3250,
                                roiW3250 = w3250,
                                roiH3250 = h3250
                            )

                        val usableAnchor3250 =
                            role3250.structural3250 &&
                                    (
                                            role3250.sector3250 == "BOTTOM" ||
                                                    role3250.sector3250 == "NASAL" ||
                                                    role3250.sector3250 == "TEMPORAL" ||
                                                    role3250.sector3250 == "TOP"
                                            )

                        if (usableAnchor3250) {
                            RimPolylineEvidence3250.AnchorHint3250(
                                sourcePolyIndex3250 = polyIndex3250,
                                sector3250 = role3250.sector3250,
                                score3250 = role3250.score3250
                            )
                        } else {
                            null
                        }
                    }

                val polyEvidenceAudit3250 =
                    RimPolylineEvidence3250.auditObservedFragments3250(
                        eyeLabel3250 = eyeLabel3250,
                        polys3250 = noiseFiltered3250,
                        anchorHints3250 = polyAnchorHints3250,
                        pxPerMmGuess3250 = pxPerMmGuess3250
                    )

                val pupilLocalDebug3250 =
                    PointF(
                        pupilGlobal3250.x - roiLeft3250.toFloat(),
                        pupilGlobal3250.y - roiTop3250.toFloat()
                    )

                if (DEBUG_SAVE_PIPELINE_DRAWINGS_3250) {
                    RimPolylineEvidence3250.dumpAudit3250(
                        context3250 = ctx,
                        edgeU83250 = edgeU83250,
                        w3250 = w3250,
                        h3250 = h3250,
                        result3250 = polyEvidenceAudit3250,
                        name3250 = "RIM_CLASSIFICATION_${eyeLabel3250}_3250.png",
                        pupilLocal3250 = pupilLocalDebug3250
                    )
                }

                return EdgeMapPolylineDebug3250.Result3250(
                    polylines = polyEvidenceAudit3250.participatingPolys3250,
                    width = raw3250.width,
                    height = raw3250.height
                )
            }
        }
        fun polysGlobalToLocal3250(
            polys3250: List<List<PointF>>,
            roi3250: android.graphics.Rect
        ): List<List<PointF>> {
            return polys3250
                .filter { it.size >= 3 }
                .map { poly3250 ->
                    poly3250.map { p3250 ->
                        PointF(p3250.x - roi3250.left.toFloat(), p3250.y - roi3250.top.toFloat())
                    }
                }
        }

        val eyePolysOdForRim3250 = eyePolysForRoi3250(iris, roiOdEdgeGlobal3250, pm.pupilOdForRoi)
        val eyePolysOiForRim3250 = eyePolysForRoi3250(iris, roiOiEdgeGlobal3250, pm.pupilOiForRoi)
        val anatomyPolysOdLocal3250 = polysGlobalToLocal3250(
            eyePolysOdForRim3250 +
                    iris.browPolysFineGlobal3250 +
                    listOf(iris.nosePolyFineGlobal3250).filter { it.size >= 3 },
            roiOdEdgeGlobal3250
        )
        val anatomyPolysOiLocal3250 = polysGlobalToLocal3250(
            eyePolysOiForRim3250 +
                    iris.browPolysFineGlobal3250 +
                    listOf(iris.nosePolyFineGlobal3250).filter { it.size >= 3 },
            roiOiEdgeGlobal3250
        )
        val edgePupilOdLocal3250 = PointF(
            pm.pupilOdForRoi.x - edgePackOd3250.roiRectGlobal3250.left.toFloat(),
            pm.pupilOdForRoi.y - edgePackOd3250.roiRectGlobal3250.top.toFloat()
        )

        val edgePupilOiLocal3250 = PointF(
            pm.pupilOiForRoi.x - edgePackOi3250.roiRectGlobal3250.left.toFloat(),
            pm.pupilOiForRoi.y - edgePackOi3250.roiRectGlobal3250.top.toFloat()
        )

        val edgePolysOd3250 = buildEdgePolys3250(
            eyeLabel3250 = "OD",
            edgeU83250 = officialEdgeInputOdU83250,
            w3250 = edgePackOd3250.w3250,
            h3250 = edgePackOd3250.h3250,
            roiLeft3250 = edgePackOd3250.roiRectGlobal3250.left,
            roiTop3250 = edgePackOd3250.roiRectGlobal3250.top,
            pxPerMmGuess3250 = filInputOd3250.pxPerMmGuess3250,
            pupilGlobal3250 = pm.pupilOdForRoi
        )

        val edgePolysOi3250 = buildEdgePolys3250(
            eyeLabel3250 = "OI",
            edgeU83250 = officialEdgeInputOiU83250,
            w3250 = edgePackOi3250.w3250,
            h3250 = edgePackOi3250.h3250,
            roiLeft3250 = edgePackOi3250.roiRectGlobal3250.left,
            roiTop3250 = edgePackOi3250.roiRectGlobal3250.top,
            pxPerMmGuess3250 = filInputOi3250.pxPerMmGuess3250,
            pupilGlobal3250 = pm.pupilOiForRoi
        )
        val officialEdgePolysOd3250 =
            if (USE_DNP_V2_RIM_EXPERIMENT_3250) {
                filterPeriocularInternalPolys3250(
                    eyeLabel3250 = "OD",
                    input3250 = edgePolysOd3250.polylines,
                    protectedNasalFromAgws3250 = emptyList(),
                    roiW3250 = edgePackOd3250.w3250,
                    roiH3250 = edgePackOd3250.h3250,
                    pupilLocal3250 = edgePupilOdLocal3250,
                    eyeHardMaskU83250 = edgeAnatomyMasksOd3250.hardVetoU83250,
                    eyeSoftMaskU83250 = edgeAnatomyMasksOd3250.softVetoU83250,
                    pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace
                )
            } else {
                edgePolysOd3250.polylines
            }

        val officialEdgePolysOi3250 =
            if (USE_DNP_V2_RIM_EXPERIMENT_3250) {
                filterPeriocularInternalPolys3250(
                    eyeLabel3250 = "OI",
                    input3250 = edgePolysOi3250.polylines,
                    protectedNasalFromAgws3250 = emptyList(),
                    roiW3250 = edgePackOi3250.w3250,
                    roiH3250 = edgePackOi3250.h3250,
                    pupilLocal3250 = edgePupilOiLocal3250,
                    eyeHardMaskU83250 = edgeAnatomyMasksOi3250.hardVetoU83250,
                    eyeSoftMaskU83250 = edgeAnatomyMasksOi3250.softVetoU83250,
                    pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace
                )
            } else {
                edgePolysOi3250.polylines
            }

        if (DEBUG_DNP_HALF_OLD_EDGEMAP_COMPARE_3250) {
            fun grayU8Bitmap3250(grayU83250: ByteArray, w3250: Int, h3250: Int): Bitmap {
                require(grayU83250.size == w3250 * h3250)
                val argb3250 = IntArray(grayU83250.size)
                for (i3250 in grayU83250.indices) {
                    val g3250 = grayU83250[i3250].toInt() and 0xFF
                    argb3250[i3250] = Color.rgb(g3250, g3250, g3250)
                }
                return Bitmap.createBitmap(w3250, h3250, Bitmap.Config.ARGB_8888).apply {
                    setPixels(argb3250, 0, w3250, 0, 0, w3250, h3250)
                }
            }

            fun halfOldPack3250(
                grayU83250: ByteArray,
                w3250: Int,
                h3250: Int,
                hardU83250: ByteArray?,
                softU83250: ByteArray?,
                tag3250: String
            ): EdgeMapBuilder3250.RoiEdgePack3250 {
                val grayBmp3250 = grayU8Bitmap3250(grayU83250, w3250, h3250)
                return try {
                    EdgeMapBuilder3250.buildRoiEdgePackFromBitmap3250(
                        ctx3250 = null,
                        stillBmp = grayBmp3250,
                        roiRectGlobal3250 = android.graphics.Rect(0, 0, w3250, h3250),
                        debugTag3250 = tag3250,
                        vetoMaskRoiU83250 = hardU83250,
                        softVetoMaskRoiU83250 = softU83250
                    )
                } finally {
                    grayBmp3250.recycle()
                }
            }

            val halfOldEdgePackOd3250 =
                halfOldPack3250(
                    grayU83250 = subsampledGrayOdU83250,
                    w3250 = edgePackOd3250.w3250,
                    h3250 = edgePackOd3250.h3250,
                    hardU83250 = edgeAnatomyMasksOd3250.hardVetoU83250,
                    softU83250 = edgeAnatomyMasksOd3250.softVetoU83250,
                    tag3250 = "OD_HALF_OLD_EDGEMAP"
                )
            val halfOldEdgePackOi3250 =
                halfOldPack3250(
                    grayU83250 = subsampledGrayOiU83250,
                    w3250 = edgePackOi3250.w3250,
                    h3250 = edgePackOi3250.h3250,
                    hardU83250 = edgeAnatomyMasksOi3250.hardVetoU83250,
                    softU83250 = edgeAnatomyMasksOi3250.softVetoU83250,
                    tag3250 = "OI_HALF_OLD_EDGEMAP"
                )

            val halfOldEdgePolysOd3250 = buildEdgePolys3250(
                "OD", halfOldEdgePackOd3250.detectorInputU83250,
                edgePackOd3250.w3250, edgePackOd3250.h3250,
                edgePackOd3250.roiRectGlobal3250.left, edgePackOd3250.roiRectGlobal3250.top,
                filInputOd3250.pxPerMmGuess3250, pm.pupilOdForRoi
            )
            val halfOldEdgePolysOi3250 = buildEdgePolys3250(
                "OI", halfOldEdgePackOi3250.detectorInputU83250,
                edgePackOi3250.w3250, edgePackOi3250.h3250,
                edgePackOi3250.roiRectGlobal3250.left, edgePackOi3250.roiRectGlobal3250.top,
                filInputOi3250.pxPerMmGuess3250, pm.pupilOiForRoi
            )

            val halfOldOfficialPolysOd3250 = filterPeriocularInternalPolys3250(
                "OD", halfOldEdgePolysOd3250.polylines, emptyList(),
                edgePackOd3250.w3250, edgePackOd3250.h3250,
                edgePupilOdLocal3250,
                edgeAnatomyMasksOd3250.hardVetoU83250,
                edgeAnatomyMasksOd3250.softVetoU83250,
                roiSrc.pxPerMmGuessFace
            )
            val halfOldOfficialPolysOi3250 = filterPeriocularInternalPolys3250(
                "OI", halfOldEdgePolysOi3250.polylines, emptyList(),
                edgePackOi3250.w3250, edgePackOi3250.h3250,
                edgePupilOiLocal3250,
                edgeAnatomyMasksOi3250.hardVetoU83250,
                edgeAnatomyMasksOi3250.softVetoU83250,
                roiSrc.pxPerMmGuessFace
            )

            fun oldResult3250(p3250: List<EdgeMapPolylineDebug3250.Polyline3250>, w3250: Int, h3250: Int) =
                EdgeMapPolylineDebug3250.Result3250(polylines = p3250, width = w3250, height = h3250)

            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                context = ctx,
                edgeU8 = ByteArray(edgePackOd3250.w3250 * edgePackOd3250.h3250),
                w = edgePackOd3250.w3250, h = edgePackOd3250.h3250,
                result = oldResult3250(halfOldOfficialPolysOd3250, edgePackOd3250.w3250, edgePackOd3250.h3250),
                name = "OD_POLY_HALF_OLD_EDGEMAP_3250.png",
                drawIndex = false, strokePx = 2f, pointRadiusPx = 0f, maxItemsToLog = 0
            )
            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                context = ctx,
                edgeU8 = ByteArray(edgePackOi3250.w3250 * edgePackOi3250.h3250),
                w = edgePackOi3250.w3250, h = edgePackOi3250.h3250,
                result = oldResult3250(halfOldOfficialPolysOi3250, edgePackOi3250.w3250, edgePackOi3250.h3250),
                name = "OI_POLY_HALF_OLD_EDGEMAP_3250.png",
                drawIndex = false, strokePx = 2f, pointRadiusPx = 0f, maxItemsToLog = 0
            )

            Log.d(
                TAG,
                "DNP_HALF_OLD_EDGEMAP_COMPARE3250 " +
                        "scale=$SUBSAMPLE_SCALE_3250 " +
                        "odOldRawNZ=${halfOldEdgePackOd3250.nonZeroRaw3250} " +
                        "odOldPostNZ=${halfOldEdgePackOd3250.nonZeroPost3250} " +
                        "oiOldRawNZ=${halfOldEdgePackOi3250.nonZeroRaw3250} " +
                        "oiOldPostNZ=${halfOldEdgePackOi3250.nonZeroPost3250} " +
                        "odOldBefore=${halfOldEdgePolysOd3250.polylines.size} odOldAfter=${halfOldOfficialPolysOd3250.size} " +
                        "oiOldBefore=${halfOldEdgePolysOi3250.polylines.size} oiOldAfter=${halfOldOfficialPolysOi3250.size} " +
                        "odMarcoAfter=${officialEdgePolysOd3250.size} oiMarcoAfter=${officialEdgePolysOi3250.size} " +
                        "authority=DIAGNOSTIC_ONLY officialAuthority=$officialEdgeInputSource3250 " +
                        "edgeMapBuilderModified=false"
            )
        }

        // ==============================================================
        // DIAGNÓSTICO GLOBAL COMPARTIDO.
        // ==============================================================
        if (DEBUG_DNP_SHARED_GLOBAL_LIGHT_MARCO_3250) {
            val g3250 =
                requireNotNull(sharedGlobalLight3250)

            val gmOd3250 =
                requireNotNull(sharedGlobalMarcoOd3250)

            val gmOi3250 =
                requireNotNull(sharedGlobalMarcoOi3250)

            val sharedGlobalHardOd3250 =
                applyDnpV2HardVeto3250(
                    gmOd3250.marcoEdgeU83250,
                    edgeAnatomyMasksOd3250.hardVetoU83250
                )

            val sharedGlobalHardOi3250 =
                applyDnpV2HardVeto3250(
                    gmOi3250.marcoEdgeU83250,
                    edgeAnatomyMasksOi3250.hardVetoU83250
                )

            val sharedGlobalPolysOd3250 =
                buildEdgePolys3250(
                    "OD",
                    sharedGlobalHardOd3250,
                    edgePackOd3250.w3250,
                    edgePackOd3250.h3250,
                    edgePackOd3250.roiRectGlobal3250.left,
                    edgePackOd3250.roiRectGlobal3250.top,
                    filInputOd3250.pxPerMmGuess3250,
                    pm.pupilOdForRoi
                )

            val sharedGlobalPolysOi3250 =
                buildEdgePolys3250(
                    "OI",
                    sharedGlobalHardOi3250,
                    edgePackOi3250.w3250,
                    edgePackOi3250.h3250,
                    edgePackOi3250.roiRectGlobal3250.left,
                    edgePackOi3250.roiRectGlobal3250.top,
                    filInputOi3250.pxPerMmGuess3250,
                    pm.pupilOiForRoi
                )

            val sharedGlobalOfficialOd3250 =
                filterPeriocularInternalPolys3250(
                    "OD",
                    sharedGlobalPolysOd3250.polylines,
                    emptyList(),
                    edgePackOd3250.w3250,
                    edgePackOd3250.h3250,
                    edgePupilOdLocal3250,
                    edgeAnatomyMasksOd3250.hardVetoU83250,
                    edgeAnatomyMasksOd3250.softVetoU83250,
                    roiSrc.pxPerMmGuessFace
                )

            val sharedGlobalOfficialOi3250 =
                filterPeriocularInternalPolys3250(
                    "OI",
                    sharedGlobalPolysOi3250.polylines,
                    emptyList(),
                    edgePackOi3250.w3250,
                    edgePackOi3250.h3250,
                    edgePupilOiLocal3250,
                    edgeAnatomyMasksOi3250.hardVetoU83250,
                    edgeAnatomyMasksOi3250.softVetoU83250,
                    roiSrc.pxPerMmGuessFace
                )

            fun glResult3250(
                polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
                w3250: Int,
                h3250: Int
            ) =
                EdgeMapPolylineDebug3250.Result3250(
                    polylines = polys3250,
                    width = w3250,
                    height = h3250
                )

            val blankOdGl3250 =
                ByteArray(
                    edgePackOd3250.w3250 *
                            edgePackOd3250.h3250
                )

            val blankOiGl3250 =
                ByteArray(
                    edgePackOi3250.w3250 *
                            edgePackOi3250.h3250
                )

            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                context = ctx,
                edgeU8 = g3250.bilateralLightU83250,
                w = g3250.bilateralLightW3250,
                h = g3250.bilateralLightH3250,
                result = glResult3250(
                    emptyList(),
                    g3250.bilateralLightW3250,
                    g3250.bilateralLightH3250
                ),
                name = "GLOBAL_LIGHTMAP_BILATERAL_HALF_3250.png",
                drawIndex = false,
                strokePx = 1f,
                pointRadiusPx = 0f,
                maxItemsToLog = 0
            )

            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                context = ctx,
                edgeU8 = g3250.odGrayU83250,
                w = edgePackOd3250.w3250,
                h = edgePackOd3250.h3250,
                result = glResult3250(
                    emptyList(),
                    edgePackOd3250.w3250,
                    edgePackOd3250.h3250
                ),
                name = "OD_GRAY_HALF_GLOBAL_LIGHT_3250.png",
                drawIndex = false,
                strokePx = 1f,
                pointRadiusPx = 0f,
                maxItemsToLog = 0
            )

            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                context = ctx,
                edgeU8 = g3250.oiGrayU83250,
                w = edgePackOi3250.w3250,
                h = edgePackOi3250.h3250,
                result = glResult3250(
                    emptyList(),
                    edgePackOi3250.w3250,
                    edgePackOi3250.h3250
                ),
                name = "OI_GRAY_HALF_GLOBAL_LIGHT_3250.png",
                drawIndex = false,
                strokePx = 1f,
                pointRadiusPx = 0f,
                maxItemsToLog = 0
            )

            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                context = ctx,
                edgeU8 = blankOdGl3250,
                w = edgePackOd3250.w3250,
                h = edgePackOd3250.h3250,
                result = glResult3250(
                    sharedGlobalOfficialOd3250,
                    edgePackOd3250.w3250,
                    edgePackOd3250.h3250
                ),
                name = "OD_POLY_HALF_GLOBAL_LIGHT_MARCO_3250.png",
                drawIndex = false,
                strokePx = 2f,
                pointRadiusPx = 0f,
                maxItemsToLog = 0
            )

            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                context = ctx,
                edgeU8 = blankOiGl3250,
                w = edgePackOi3250.w3250,
                h = edgePackOi3250.h3250,
                result = glResult3250(
                    sharedGlobalOfficialOi3250,
                    edgePackOi3250.w3250,
                    edgePackOi3250.h3250
                ),
                name = "OI_POLY_HALF_GLOBAL_LIGHT_MARCO_3250.png",
                drawIndex = false,
                strokePx = 2f,
                pointRadiusPx = 0f,
                maxItemsToLog = 0
            )

            Log.d(
                TAG,
                "DNP_SHARED_GLOBAL_LIGHT_MARCO3250 " +
                        "sigma=${g3250.sigma3250} " +
                        "refLight=${g3250.referenceLight3250} " +
                        "observedGain=${g3250.observedGainMin3250}.." +
                        "${g3250.observedGainMax3250} " +
                        "odMarcoRawNZ=${countNzU83250(gmOd3250.marcoEdgeU83250)} " +
                        "oiMarcoRawNZ=${countNzU83250(gmOi3250.marcoEdgeU83250)} " +
                        "odHardNZ=${countNzU83250(sharedGlobalHardOd3250)} " +
                        "oiHardNZ=${countNzU83250(sharedGlobalHardOi3250)} " +
                        "odBefore=${sharedGlobalPolysOd3250.polylines.size} " +
                        "odAfter=${sharedGlobalOfficialOd3250.size} " +
                        "oiBefore=${sharedGlobalPolysOi3250.polylines.size} " +
                        "oiAfter=${sharedGlobalOfficialOi3250.size} " +
                        "authority=DIAGNOSTIC_ONLY " +
                        "officialAuthority=$officialEdgeInputSource3250 " +
                        "edgeMapBuilderModified=false"
            )
        }

        if (DEBUG_DNP_HALF_SSR_MARCO_3250) {
            val nOd = requireNotNull(halfSsrNormOd3250)
            val nOi = requireNotNull(halfSsrNormOi3250)
            val mOd = requireNotNull(halfSsrMarcoOd3250)
            val mOi = requireNotNull(halfSsrMarcoOi3250)
            val halfSsrMarcoHardOd3250 = applyDnpV2HardVeto3250(mOd.marcoEdgeU83250, edgeAnatomyMasksOd3250.hardVetoU83250)
            val halfSsrMarcoHardOi3250 = applyDnpV2HardVeto3250(mOi.marcoEdgeU83250, edgeAnatomyMasksOi3250.hardVetoU83250)
            val halfSsrEdgePolysOd3250 = buildEdgePolys3250("OD",halfSsrMarcoHardOd3250,edgePackOd3250.w3250,edgePackOd3250.h3250,edgePackOd3250.roiRectGlobal3250.left,edgePackOd3250.roiRectGlobal3250.top,filInputOd3250.pxPerMmGuess3250,pm.pupilOdForRoi)
            val halfSsrEdgePolysOi3250 = buildEdgePolys3250("OI",halfSsrMarcoHardOi3250,edgePackOi3250.w3250,edgePackOi3250.h3250,edgePackOi3250.roiRectGlobal3250.left,edgePackOi3250.roiRectGlobal3250.top,filInputOi3250.pxPerMmGuess3250,pm.pupilOiForRoi)
            val halfSsrOfficialPolysOd3250 = filterPeriocularInternalPolys3250("OD",halfSsrEdgePolysOd3250.polylines,emptyList(),edgePackOd3250.w3250,edgePackOd3250.h3250,edgePupilOdLocal3250,edgeAnatomyMasksOd3250.hardVetoU83250,edgeAnatomyMasksOd3250.softVetoU83250,roiSrc.pxPerMmGuessFace)
            val halfSsrOfficialPolysOi3250 = filterPeriocularInternalPolys3250("OI",halfSsrEdgePolysOi3250.polylines,emptyList(),edgePackOi3250.w3250,edgePackOi3250.h3250,edgePupilOiLocal3250,edgeAnatomyMasksOi3250.hardVetoU83250,edgeAnatomyMasksOi3250.softVetoU83250,roiSrc.pxPerMmGuessFace)
            fun rr(ps: List<EdgeMapPolylineDebug3250.Polyline3250>,w:Int,h:Int)=EdgeMapPolylineDebug3250.Result3250(polylines=ps,width=w,height=h)
            val bOd=ByteArray(edgePackOd3250.w3250*edgePackOd3250.h3250); val bOi=ByteArray(edgePackOi3250.w3250*edgePackOi3250.h3250)
            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(ctx,nOd.illuminationU83250,edgePackOd3250.w3250,edgePackOd3250.h3250,rr(emptyList(),edgePackOd3250.w3250,edgePackOd3250.h3250),"OD_LIGHTMAP_HALF_SSR_3250.png",false,1f,0f,0)
            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(ctx,nOi.illuminationU83250,edgePackOi3250.w3250,edgePackOi3250.h3250,rr(emptyList(),edgePackOi3250.w3250,edgePackOi3250.h3250),"OI_LIGHTMAP_HALF_SSR_3250.png",false,1f,0f,0)
            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(ctx,nOd.grayU83250,edgePackOd3250.w3250,edgePackOd3250.h3250,rr(emptyList(),edgePackOd3250.w3250,edgePackOd3250.h3250),"OD_GRAY_HALF_SSR_NORM_3250.png",false,1f,0f,0)
            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(ctx,nOi.grayU83250,edgePackOi3250.w3250,edgePackOi3250.h3250,rr(emptyList(),edgePackOi3250.w3250,edgePackOi3250.h3250),"OI_GRAY_HALF_SSR_NORM_3250.png",false,1f,0f,0)
            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(ctx,bOd,edgePackOd3250.w3250,edgePackOd3250.h3250,rr(halfSsrOfficialPolysOd3250,edgePackOd3250.w3250,edgePackOd3250.h3250),"OD_POLY_HALF_SSR_MARCO_3250.png",false,2f,0f,0)
            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(ctx,bOi,edgePackOi3250.w3250,edgePackOi3250.h3250,rr(halfSsrOfficialPolysOi3250,edgePackOi3250.w3250,edgePackOi3250.h3250),"OI_POLY_HALF_SSR_MARCO_3250.png",false,2f,0f,0)
            Log.d(TAG,"DNP_HALF_SSR_MARCO3250 odSigma=${nOd.sigma3250} oiSigma=${nOi.sigma3250} odMarcoRawNZ=${countNzU83250(mOd.marcoEdgeU83250)} oiMarcoRawNZ=${countNzU83250(mOi.marcoEdgeU83250)} odHardNZ=${countNzU83250(halfSsrMarcoHardOd3250)} oiHardNZ=${countNzU83250(halfSsrMarcoHardOi3250)} odBefore=${halfSsrEdgePolysOd3250.polylines.size} odAfter=${halfSsrOfficialPolysOd3250.size} oiBefore=${halfSsrEdgePolysOi3250.polylines.size} oiAfter=${halfSsrOfficialPolysOi3250.size} authority=DIAGNOSTIC_ONLY officialAuthority=$officialEdgeInputSource3250 edgeMapBuilderModified=false")
        }

        Log.d(
            TAG,
            "DNP_RIM_EXPERIMENT_POLYS3250 " +
                    "source=$officialEdgeInputSource3250 " +
                    "hardAppliedBeforeContours=$USE_DNP_V2_RIM_EXPERIMENT_3250 " +
                    "periocularApplied=$USE_DNP_V2_RIM_EXPERIMENT_3250 " +
                    "odBefore=${edgePolysOd3250.polylines.size} odAfter=${officialEdgePolysOd3250.size} " +
                    "oiBefore=${edgePolysOi3250.polylines.size} oiAfter=${officialEdgePolysOi3250.size}"
        )

        // ==============================================================
        // DEBUG MINIMO: POLILINEAS REALMENTE USADAS POR RADIAL Y V10.
        // V2 -> HARD -> contornos -> estructural -> periocular.
        // Aca todavia NO se corrigio/anclo el FIL.
        // ==============================================================
        if (DEBUG_DNP_V2_SIX_IMAGES_3250) {
            val polyUsedOdResult3250 =
                EdgeMapPolylineDebug3250.Result3250(
                    polylines = officialEdgePolysOd3250,
                    width = edgePackOd3250.w3250,
                    height = edgePackOd3250.h3250
                )

            val polyUsedOiResult3250 =
                EdgeMapPolylineDebug3250.Result3250(
                    polylines = officialEdgePolysOi3250,
                    width = edgePackOi3250.w3250,
                    height = edgePackOi3250.h3250
                )

            traceStage3250("dnp_v2_poly_used_od_dump") {
                com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                    context = ctx,
                    edgeU8 = ByteArray(edgePackOd3250.w3250 * edgePackOd3250.h3250),
                    w = edgePackOd3250.w3250,
                    h = edgePackOd3250.h3250,
                    result = polyUsedOdResult3250,
                    name = "OD_POLY_USED_3250.png",
                    drawIndex = false,
                    strokePx = 2f,
                    pointRadiusPx = 0f,
                    maxItemsToLog = 0
                )
            }

            traceStage3250("dnp_v2_poly_used_oi_dump") {
                com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                    context = ctx,
                    edgeU8 = ByteArray(edgePackOi3250.w3250 * edgePackOi3250.h3250),
                    w = edgePackOi3250.w3250,
                    h = edgePackOi3250.h3250,
                    result = polyUsedOiResult3250,
                    name = "OI_POLY_USED_3250.png",
                    drawIndex = false,
                    strokePx = 2f,
                    pointRadiusPx = 0f,
                    maxItemsToLog = 0
                )
            }
        }

        if (DEBUG_DNP_HALF_WINNER_DIRECT_3250) {
            fun halfWinnerResult3250(
                polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
                w3250: Int,
                h3250: Int
            ) =
                EdgeMapPolylineDebug3250.Result3250(
                    polylines = polys3250,
                    width = w3250,
                    height = h3250
                )

            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                context = ctx,
                edgeU8 = subsampledGrayOdU83250,
                w = edgePackOd3250.w3250,
                h = edgePackOd3250.h3250,
                result = halfWinnerResult3250(
                    emptyList(),
                    edgePackOd3250.w3250,
                    edgePackOd3250.h3250
                ),
                name = "OD_GRAY_HALF_RESTORED_3250.png",
                drawIndex = false,
                strokePx = 1f,
                pointRadiusPx = 0f,
                maxItemsToLog = 0
            )

            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                context = ctx,
                edgeU8 = subsampledGrayOiU83250,
                w = edgePackOi3250.w3250,
                h = edgePackOi3250.h3250,
                result = halfWinnerResult3250(
                    emptyList(),
                    edgePackOi3250.w3250,
                    edgePackOi3250.h3250
                ),
                name = "OI_GRAY_HALF_RESTORED_3250.png",
                drawIndex = false,
                strokePx = 1f,
                pointRadiusPx = 0f,
                maxItemsToLog = 0
            )

            val blankOdHalf3250 =
                ByteArray(edgePackOd3250.w3250 * edgePackOd3250.h3250)

            val blankOiHalf3250 =
                ByteArray(edgePackOi3250.w3250 * edgePackOi3250.h3250)

            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                context = ctx,
                edgeU8 = blankOdHalf3250,
                w = edgePackOd3250.w3250,
                h = edgePackOd3250.h3250,
                result = halfWinnerResult3250(
                    officialEdgePolysOd3250,
                    edgePackOd3250.w3250,
                    edgePackOd3250.h3250
                ),
                name = "OD_POLY_HALF_DIRECT_OFFICIAL_3250.png",
                drawIndex = false,
                strokePx = 2f,
                pointRadiusPx = 0f,
                maxItemsToLog = 0
            )

            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                context = ctx,
                edgeU8 = blankOiHalf3250,
                w = edgePackOi3250.w3250,
                h = edgePackOi3250.h3250,
                result = halfWinnerResult3250(
                    officialEdgePolysOi3250,
                    edgePackOi3250.w3250,
                    edgePackOi3250.h3250
                ),
                name = "OI_POLY_HALF_DIRECT_OFFICIAL_3250.png",
                drawIndex = false,
                strokePx = 2f,
                pointRadiusPx = 0f,
                maxItemsToLog = 0
            )

            Log.d(
                TAG,
                "DNP_HALF_WINNER_DIRECT3250 " +
                        "scale=$SUBSAMPLE_SCALE_3250 " +
                        "pixelsTotalFrac=${SUBSAMPLE_SCALE_3250 * SUBSAMPLE_SCALE_3250} " +
                        "odGrayNZ=${countNzU83250(subsampledGrayOdU83250)} " +
                        "oiGrayNZ=${countNzU83250(subsampledGrayOiU83250)} " +
                        "odDirectNZ=${countNzU83250(officialEdgeInputOdU83250)} " +
                        "oiDirectNZ=${countNzU83250(officialEdgeInputOiU83250)} " +
                        "odPolys=${officialEdgePolysOd3250.size} " +
                        "oiPolys=${officialEdgePolysOi3250.size} " +
                        "authority=HALF_WINNER_DIRECT " +
                        "edgeMapPrecalUntouched=true"
            )
        }

        if (DEBUG_DNP_HALF_WINNER_MARCO_3250) {
            fun halfMarcoResult3250(
                polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
                w3250: Int,
                h3250: Int
            ) =
                EdgeMapPolylineDebug3250.Result3250(
                    polylines = polys3250,
                    width = w3250,
                    height = h3250
                )

            val blankOdHalfMarco3250 =
                ByteArray(edgePackOd3250.w3250 * edgePackOd3250.h3250)

            val blankOiHalfMarco3250 =
                ByteArray(edgePackOi3250.w3250 * edgePackOi3250.h3250)

            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                context = ctx,
                edgeU8 = blankOdHalfMarco3250,
                w = edgePackOd3250.w3250,
                h = edgePackOd3250.h3250,
                result = halfMarcoResult3250(
                    officialEdgePolysOd3250,
                    edgePackOd3250.w3250,
                    edgePackOd3250.h3250
                ),
                name = "OD_POLY_HALF_MARCO_OFFICIAL_3250.png",
                drawIndex = false,
                strokePx = 2f,
                pointRadiusPx = 0f,
                maxItemsToLog = 0
            )

            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                context = ctx,
                edgeU8 = blankOiHalfMarco3250,
                w = edgePackOi3250.w3250,
                h = edgePackOi3250.h3250,
                result = halfMarcoResult3250(
                    officialEdgePolysOi3250,
                    edgePackOi3250.w3250,
                    edgePackOi3250.h3250
                ),
                name = "OI_POLY_HALF_MARCO_OFFICIAL_3250.png",
                drawIndex = false,
                strokePx = 2f,
                pointRadiusPx = 0f,
                maxItemsToLog = 0
            )

            Log.d(
                TAG,
                "DNP_HALF_WINNER_MARCO3250 " +
                        "scale=$SUBSAMPLE_SCALE_3250 " +
                        "pixelsTotalFrac=${SUBSAMPLE_SCALE_3250 * SUBSAMPLE_SCALE_3250} " +
                        "odMarcoRawNZ=${countNzU83250(halfMarcoEdgeOdU83250)} " +
                        "oiMarcoRawNZ=${countNzU83250(halfMarcoEdgeOiU83250)} " +
                        "odOfficialEdgeNZ=${countNzU83250(officialEdgeInputOdU83250)} " +
                        "oiOfficialEdgeNZ=${countNzU83250(officialEdgeInputOiU83250)} " +
                        "odPolys=${officialEdgePolysOd3250.size} " +
                        "oiPolys=${officialEdgePolysOi3250.size} " +
                        "authority=HALF_WINNER_MARCO " +
                        "directFallback=true " +
                        "edgeMapPrecalUntouched=true"
            )
        }

        // ==============================================================
        // DEBUG DIRECT vs MARCO - 6 IMAGENES EXACTAS
        // Fuente común: edgePack.grayU83250 (ROI gray real del pipeline).
        // Ambos: HARD -> buildEdgePolys -> filtro periocular.
        // Autoridad V2/RADIAL/V9/V10 permanece intacta.
        // ==============================================================
        if (DEBUG_DNP_DIRECT_MARCO_COMPARE_3250) {
            val directMarcoOd3250 = LegacyRimRepro3250.buildDirectMarcoEdges3250(
                grayU83250 = edgePackOd3250.grayU83250,
                w3250 = edgePackOd3250.w3250,
                h3250 = edgePackOd3250.h3250,
                debugTag3250 = "OD"
            )
            val directMarcoOi3250 = LegacyRimRepro3250.buildDirectMarcoEdges3250(
                grayU83250 = edgePackOi3250.grayU83250,
                w3250 = edgePackOi3250.w3250,
                h3250 = edgePackOi3250.h3250,
                debugTag3250 = "OI"
            )

            val directOdHard3250 = applyDnpV2HardVeto3250(directMarcoOd3250.directEdgeU83250, edgeAnatomyMasksOd3250.hardVetoU83250)
            val directOiHard3250 = applyDnpV2HardVeto3250(directMarcoOi3250.directEdgeU83250, edgeAnatomyMasksOi3250.hardVetoU83250)
            val marcoOdHard3250 = applyDnpV2HardVeto3250(directMarcoOd3250.marcoEdgeU83250, edgeAnatomyMasksOd3250.hardVetoU83250)
            val marcoOiHard3250 = applyDnpV2HardVeto3250(directMarcoOi3250.marcoEdgeU83250, edgeAnatomyMasksOi3250.hardVetoU83250)

            val directEdgePolysOd3250 = buildEdgePolys3250("OD", directOdHard3250, edgePackOd3250.w3250, edgePackOd3250.h3250, edgePackOd3250.roiRectGlobal3250.left, edgePackOd3250.roiRectGlobal3250.top, filInputOd3250.pxPerMmGuess3250, pm.pupilOdForRoi)
            val directEdgePolysOi3250 = buildEdgePolys3250("OI", directOiHard3250, edgePackOi3250.w3250, edgePackOi3250.h3250, edgePackOi3250.roiRectGlobal3250.left, edgePackOi3250.roiRectGlobal3250.top, filInputOi3250.pxPerMmGuess3250, pm.pupilOiForRoi)
            val marcoEdgePolysOd3250 = buildEdgePolys3250("OD", marcoOdHard3250, edgePackOd3250.w3250, edgePackOd3250.h3250, edgePackOd3250.roiRectGlobal3250.left, edgePackOd3250.roiRectGlobal3250.top, filInputOd3250.pxPerMmGuess3250, pm.pupilOdForRoi)
            val marcoEdgePolysOi3250 = buildEdgePolys3250("OI", marcoOiHard3250, edgePackOi3250.w3250, edgePackOi3250.h3250, edgePackOi3250.roiRectGlobal3250.left, edgePackOi3250.roiRectGlobal3250.top, filInputOi3250.pxPerMmGuess3250, pm.pupilOiForRoi)

            val directEdgePolysOdUsed3250 = filterPeriocularInternalPolys3250("OD", directEdgePolysOd3250.polylines, emptyList(), edgePackOd3250.w3250, edgePackOd3250.h3250, edgePupilOdLocal3250, edgeAnatomyMasksOd3250.hardVetoU83250, edgeAnatomyMasksOd3250.softVetoU83250, roiSrc.pxPerMmGuessFace)
            val directEdgePolysOiUsed3250 = filterPeriocularInternalPolys3250("OI", directEdgePolysOi3250.polylines, emptyList(), edgePackOi3250.w3250, edgePackOi3250.h3250, edgePupilOiLocal3250, edgeAnatomyMasksOi3250.hardVetoU83250, edgeAnatomyMasksOi3250.softVetoU83250, roiSrc.pxPerMmGuessFace)
            val marcoEdgePolysOdUsed3250 = filterPeriocularInternalPolys3250("OD", marcoEdgePolysOd3250.polylines, emptyList(), edgePackOd3250.w3250, edgePackOd3250.h3250, edgePupilOdLocal3250, edgeAnatomyMasksOd3250.hardVetoU83250, edgeAnatomyMasksOd3250.softVetoU83250, roiSrc.pxPerMmGuessFace)
            val marcoEdgePolysOiUsed3250 = filterPeriocularInternalPolys3250("OI", marcoEdgePolysOi3250.polylines, emptyList(), edgePackOi3250.w3250, edgePackOi3250.h3250, edgePupilOiLocal3250, edgeAnatomyMasksOi3250.hardVetoU83250, edgeAnatomyMasksOi3250.softVetoU83250, roiSrc.pxPerMmGuessFace)

            fun dmResult3250(polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>, w3250: Int, h3250: Int) =
                EdgeMapPolylineDebug3250.Result3250(polylines = polys3250, width = w3250, height = h3250)

            val blankOd3250 = ByteArray(edgePackOd3250.w3250 * edgePackOd3250.h3250)
            val blankOi3250 = ByteArray(edgePackOi3250.w3250 * edgePackOi3250.h3250)

            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(ctx, edgePackOd3250.grayU83250, edgePackOd3250.w3250, edgePackOd3250.h3250, dmResult3250(emptyList(), edgePackOd3250.w3250, edgePackOd3250.h3250), "OD_GRAY_INPUT_3250.png", false, 1f, 0f, 0)
            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(ctx, edgePackOi3250.grayU83250, edgePackOi3250.w3250, edgePackOi3250.h3250, dmResult3250(emptyList(), edgePackOi3250.w3250, edgePackOi3250.h3250), "OI_GRAY_INPUT_3250.png", false, 1f, 0f, 0)
            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(ctx, blankOd3250, edgePackOd3250.w3250, edgePackOd3250.h3250, dmResult3250(directEdgePolysOdUsed3250, edgePackOd3250.w3250, edgePackOd3250.h3250), "OD_POLY_DIRECT_3250.png", false, 2f, 0f, 0)
            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(ctx, blankOi3250, edgePackOi3250.w3250, edgePackOi3250.h3250, dmResult3250(directEdgePolysOiUsed3250, edgePackOi3250.w3250, edgePackOi3250.h3250), "OI_POLY_DIRECT_3250.png", false, 2f, 0f, 0)
            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(ctx, blankOd3250, edgePackOd3250.w3250, edgePackOd3250.h3250, dmResult3250(marcoEdgePolysOdUsed3250, edgePackOd3250.w3250, edgePackOd3250.h3250), "OD_POLY_MARCO_3250.png", false, 2f, 0f, 0)
            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(ctx, blankOi3250, edgePackOi3250.w3250, edgePackOi3250.h3250, dmResult3250(marcoEdgePolysOiUsed3250, edgePackOi3250.w3250, edgePackOi3250.h3250), "OI_POLY_MARCO_3250.png", false, 2f, 0f, 0)

            Log.d(TAG, "DNP_DIRECT_MARCO_COMPARE3250 " +
                    "odDirectEdgeNZ=${countNzU83250(directOdHard3250)} odMarcoEdgeNZ=${countNzU83250(marcoOdHard3250)} " +
                    "oiDirectEdgeNZ=${countNzU83250(directOiHard3250)} oiMarcoEdgeNZ=${countNzU83250(marcoOiHard3250)} " +
                    "odDirectPolys=${directEdgePolysOdUsed3250.size} odMarcoPolys=${marcoEdgePolysOdUsed3250.size} " +
                    "oiDirectPolys=${directEdgePolysOiUsed3250.size} oiMarcoPolys=${marcoEdgePolysOiUsed3250.size} " +
                    "grayExactInput=true authorityUnchanged=V2 edgeMapPrecalUntouched=true")
        }

        val preSeedPupilOdLocal3250 = PointF(
            pm.pupilOdForRoi.x - edgePackOd3250.roiRectGlobal3250.left,
            pm.pupilOdForRoi.y - edgePackOd3250.roiRectGlobal3250.top
        )

        val preSeedPupilOiLocal3250 = PointF(
            pm.pupilOiForRoi.x - edgePackOi3250.roiRectGlobal3250.left,
            pm.pupilOiForRoi.y - edgePackOi3250.roiRectGlobal3250.top
        )

        val midlineOdXLocal3250 = pm.midline3250
            .xAt(pm.pupilOdForRoi.y, stillBmp.width)
            .let { it - edgePackOd3250.roiRectGlobal3250.left }

        val midlineOiXLocal3250 = pm.midline3250
            .xAt(pm.pupilOiForRoi.y, stillBmp.width)
            .let { it - edgePackOi3250.roiRectGlobal3250.left }


        val filPriorOd3250 =
            buildCorrectedFilPriorFromFilInput3250(
                eyeLabel3250 = "OD",
                filInput3250 = filInputOd3250,
                sourcePolys3250 = officialEdgePolysOd3250,
                pupilLocal3250 = preSeedPupilOdLocal3250,
                midlineXLocal3250 = midlineOdXLocal3250,
                pxPerMm3250 = roiSrc.pxPerMmGuessFace,
                filVboxMm3250 = filVboxMm.toFloat()
            )

        val filPriorOi3250 =
            buildCorrectedFilPriorFromFilInput3250(
                eyeLabel3250 = "OI",
                filInput3250 = filInputOi3250,
                sourcePolys3250 = officialEdgePolysOi3250,
                pupilLocal3250 = preSeedPupilOiLocal3250,
                midlineXLocal3250 = midlineOiXLocal3250,
                pxPerMm3250 = roiSrc.pxPerMmGuessFace,
                filVboxMm3250 = filVboxMm.toFloat()
            )

        val filHboxLineForScannerOd3250 =
            findHboxXLine3250(
                ptsMm3250 = filPriorOd3250.ptsMm3250,
                eye3250 = DnpEyeLabel3250.OD,
                hboxInnerMm3250 = filHboxMm.toFloat()
            )

        val filHboxLineForScannerOi3250 =
            findHboxXLine3250(
                ptsMm3250 = filPriorOi3250.ptsMm3250,
                eye3250 = DnpEyeLabel3250.OI,
                hboxInnerMm3250 = filHboxMm.toFloat()
            )

        val filAxisYmmForScanner3250 = 0f

        val filAxisToHboxDyOd3250 =
            filHboxLineForScannerOd3250?.let { hboxLine3250 ->
                hboxLine3250.yMm3250 - filAxisYmmForScanner3250
            } ?: Float.NaN

        val filAxisToHboxDyOi3250 =
            filHboxLineForScannerOi3250?.let { hboxLine3250 ->
                hboxLine3250.yMm3250 - filAxisYmmForScanner3250
            } ?: Float.NaN

        Log.d(
            TAG,
            "SEED_SCANNER_FIL_BRIDGE_INPUT3250[OD] " +
                    "axisYmm=$filAxisYmmForScanner3250 " +
                    "hboxYmm=${filHboxLineForScannerOd3250?.yMm3250 ?: Float.NaN} " +
                    "dyMm=$filAxisToHboxDyOd3250 " +
                    "hboxWidthMm=${filHboxLineForScannerOd3250?.widthMm3250 ?: Float.NaN} " +
                    "hboxCenterMm=${filHboxLineForScannerOd3250?.centerMm3250 ?: Float.NaN}"
        )

        Log.d(
            TAG,
            "SEED_SCANNER_FIL_BRIDGE_INPUT3250[OI] " +
                    "axisYmm=$filAxisYmmForScanner3250 " +
                    "hboxYmm=${filHboxLineForScannerOi3250?.yMm3250 ?: Float.NaN} " +
                    "dyMm=$filAxisToHboxDyOi3250 " +
                    "hboxWidthMm=${filHboxLineForScannerOi3250?.widthMm3250 ?: Float.NaN} " +
                    "hboxCenterMm=${filHboxLineForScannerOi3250?.centerMm3250 ?: Float.NaN}"
        )


        val irisRadialOd3250 = traceStage3250("iris_radial_hole_od") {
            IrisRadialHole3250.run3250(
                IrisRadialHole3250.Input3250(
                    ctx3250 = ctx,
                    side3250 = "OD",
                    roiW3250 = edgePackOd3250.w3250,
                    roiH3250 = edgePackOd3250.h3250,
                    grayRoiU83250 = edgePackOd3250.grayU83250,
                    edgeU83250 = officialEdgeInputOdU83250,

                    radialSourcePolys3250 = officialEdgePolysOd3250,

                    radialSourceMaskU83250 = null,
                    edgeFallbackAllowed3250 = false,
                    hardEyeMaskU83250 = edgeAnatomyMasksOd3250.hardVetoU83250,
                    softEyeMaskU83250 = edgeAnatomyMasksOd3250.softVetoU83250,

                    pupilLocal3250 = preSeedPupilOdLocal3250,
                    filSeedPtsLocal3250 = filPriorOd3250.ptsLocal3250,
                    pxPerMmSeed3250 = roiSrc.pxPerMmGuessFace,
                    hboxMm3250 = filHboxMm.toFloat(),
                    vboxMm3250 = filVboxMm.toFloat(),
                    debugDump3250 = DEBUG_DNP_V2_SIX_IMAGES_3250,
                    dumpName3250 = "OD_IRIS_RADIAL_3250.png"
                )
            )
        }

        val irisRadialOi3250 = traceStage3250("iris_radial_hole_oi") {
            IrisRadialHole3250.run3250(
                IrisRadialHole3250.Input3250(
                    ctx3250 = ctx,
                    side3250 = "OI",
                    roiW3250 = edgePackOi3250.w3250,
                    roiH3250 = edgePackOi3250.h3250,
                    grayRoiU83250 = edgePackOi3250.grayU83250,
                    edgeU83250 = officialEdgeInputOiU83250,

                    radialSourcePolys3250 = officialEdgePolysOi3250,

                    radialSourceMaskU83250 = null,
                    edgeFallbackAllowed3250 = false,
                    hardEyeMaskU83250 = edgeAnatomyMasksOi3250.hardVetoU83250,
                    softEyeMaskU83250 = edgeAnatomyMasksOi3250.softVetoU83250,

                    pupilLocal3250 = preSeedPupilOiLocal3250,
                    filSeedPtsLocal3250 = filPriorOi3250.ptsLocal3250,
                    pxPerMmSeed3250 = roiSrc.pxPerMmGuessFace,
                    hboxMm3250 = filHboxMm.toFloat(),
                    vboxMm3250 = filVboxMm.toFloat(),
                    debugDump3250 = DEBUG_DNP_V2_SIX_IMAGES_3250,
                    dumpName3250 = "OI_IRIS_RADIAL_3250.png"
                )
            )
        }

        val radialFirstPtsOd3250 =
            irisRadialOd3250.firstPts3250

        val radialSecondPtsOd3250 =
            irisRadialOd3250.secondPts3250

        val radialFirstVerticalPtsOd3250 =
            irisRadialOd3250.firstVerticalPts3250

        val radialFirstHorizontalPtsOd3250 =
            irisRadialOd3250.firstHorizontalPts3250

        val radialFirstDiagonalPtsOd3250 =
            irisRadialOd3250.firstDiagonalPts3250

        val radialFirstFragmentsOd3250 =
            irisRadialOd3250.firstFragments3250

        val radialSecondFragmentsOd3250 =
            irisRadialOd3250.secondFragments3250

        val radialFirstVerticalFragmentsOd3250 =
            irisRadialOd3250.firstVerticalFragments3250

        val radialFirstHorizontalFragmentsOd3250 =
            irisRadialOd3250.firstHorizontalFragments3250

        val radialFirstIndexedFragmentsOd3250 =
            irisRadialOd3250.firstIndexedFragments3250

        val radialSourcePolysFullOd3250 =
            irisRadialOd3250.sourcePolysFull3250

        val radialFirstPtsOi3250 =
            irisRadialOi3250.firstPts3250

        val radialSecondPtsOi3250 =
            irisRadialOi3250.secondPts3250

        val radialFirstVerticalPtsOi3250 =
            irisRadialOi3250.firstVerticalPts3250

        val radialFirstHorizontalPtsOi3250 =
            irisRadialOi3250.firstHorizontalPts3250

        val radialFirstDiagonalPtsOi3250 =
            irisRadialOi3250.firstDiagonalPts3250

        val radialFirstFragmentsOi3250 =
            irisRadialOi3250.firstFragments3250

        val radialSecondFragmentsOi3250 =
            irisRadialOi3250.secondFragments3250

        val radialFirstVerticalFragmentsOi3250 =
            irisRadialOi3250.firstVerticalFragments3250

        val radialFirstHorizontalFragmentsOi3250 =
            irisRadialOi3250.firstHorizontalFragments3250

        val radialFirstIndexedFragmentsOi3250 =
            irisRadialOi3250.firstIndexedFragments3250

        val radialSourcePolysFullOi3250 =
            irisRadialOi3250.sourcePolysFull3250

        Log.d(
            TAG,
            "RADIAL_FIRST_SECOND_OUT3250[OD] " +
                    "first=${radialFirstPtsOd3250.size} " +
                    "second=${radialSecondPtsOd3250.size} " +
                    "firstV=${radialFirstVerticalPtsOd3250.size} " +
                    "firstH=${radialFirstHorizontalPtsOd3250.size} " +
                    "firstD=${radialFirstDiagonalPtsOd3250.size} " +
                    "firstFragments=${radialFirstFragmentsOd3250.size} " +
                    "firstVFragments=${radialFirstVerticalFragmentsOd3250.size} " +
                    "firstHFragments=${radialFirstHorizontalFragmentsOd3250.size} " +
                    "secondFragments=${radialSecondFragmentsOd3250.size} " +
                    "trackPts=${irisRadialOd3250.trackPts3250.size} " +
                    "trackCoverage=${irisRadialOd3250.trackCoverage3250} " +
                    "firstIndexedFragments=${radialFirstIndexedFragmentsOd3250.size} " +
                    "sourcePolysFull=${radialSourcePolysFullOd3250.size} " +
                    "reason=${irisRadialOd3250.reason3250}"
        )

        Log.d(
            TAG,
            "RADIAL_FIRST_SECOND_OUT3250[OI] " +
                    "first=${radialFirstPtsOi3250.size} " +
                    "second=${radialSecondPtsOi3250.size} " +
                    "firstV=${radialFirstVerticalPtsOi3250.size} " +
                    "firstH=${radialFirstHorizontalPtsOi3250.size} " +
                    "firstD=${radialFirstDiagonalPtsOi3250.size} " +
                    "firstFragments=${radialFirstFragmentsOi3250.size} " +
                    "firstVFragments=${radialFirstVerticalFragmentsOi3250.size} " +
                    "firstHFragments=${radialFirstHorizontalFragmentsOi3250.size} " +
                    "secondFragments=${radialSecondFragmentsOi3250.size} " +
                    "trackPts=${irisRadialOi3250.trackPts3250.size} " +
                    "trackCoverage=${irisRadialOi3250.trackCoverage3250} " +
                    "firstIndexedFragments=${radialFirstIndexedFragmentsOi3250.size} " +
                    "sourcePolysFull=${radialSourcePolysFullOi3250.size} " +
                    "reason=${irisRadialOi3250.reason3250}"
        )
        val radialFirstFragmentsPtsOd3250 =
            radialFirstFragmentsOd3250.map { it.pointsLocal }

        val radialFirstFragmentsPtsOi3250 =
            radialFirstFragmentsOi3250.map { it.pointsLocal }


        val hboxInnerOdForScannerMm3250 =
            filHboxMm.toFloat()

        val filYsOdForScanner3250 =
            filPriorOd3250.ptsMm3250
                .map { it.y }
                .filter { it.isFinite() }

        val vboxInnerOdForScannerMm3250 =
            if (filYsOdForScanner3250.size >= 2) {
                filYsOdForScanner3250.maxOrNull()!! - filYsOdForScanner3250.minOrNull()!!
            } else {
                Float.NaN
            }

        val firstXsOdForScanner3250 =
            radialFirstPtsOd3250
                .map { it.x }
                .filter { it.isFinite() }

        val pxPerMmGuessOdForScanner3250 =
            if (
                firstXsOdForScanner3250.size >= 2 &&
                hboxInnerOdForScannerMm3250.isFinite() &&
                hboxInnerOdForScannerMm3250 > 1f
            ) {
                (firstXsOdForScanner3250.maxOrNull()!! - firstXsOdForScanner3250.minOrNull()!!) /
                        hboxInnerOdForScannerMm3250
            } else {
                Float.NaN
            }

        val hboxInnerOiForScannerMm3250 =
            filHboxMm.toFloat()

        val filYsOiForScanner3250 =
            filPriorOi3250.ptsMm3250
                .map { it.y }
                .filter { it.isFinite() }

        val vboxInnerOiForScannerMm3250 =
            if (filYsOiForScanner3250.size >= 2) {
                filYsOiForScanner3250.maxOrNull()!! - filYsOiForScanner3250.minOrNull()!!
            } else {
                Float.NaN
            }

        val firstXsOiForScanner3250 =
            radialFirstPtsOi3250
                .map { it.x }
                .filter { it.isFinite() }

        val pxPerMmGuessOiForScanner3250 =
            if (
                firstXsOiForScanner3250.size >= 2 &&
                hboxInnerOiForScannerMm3250.isFinite() &&
                hboxInnerOiForScannerMm3250 > 1f
            ) {
                (firstXsOiForScanner3250.maxOrNull()!! - firstXsOiForScanner3250.minOrNull()!!) /
                        hboxInnerOiForScannerMm3250
            } else {
                Float.NaN
            }
        val filHboxXLineOd3250 =
            findHboxXLine3250(
                ptsMm3250 = filPriorOd3250.ptsMm3250,
                eye3250 = DnpEyeLabel3250.OD,
                hboxInnerMm3250 = filHboxMm.toFloat()
            )
        val filHboxXLineOi3250 =
            findHboxXLine3250(
                ptsMm3250 = filPriorOi3250.ptsMm3250,
                eye3250 = DnpEyeLabel3250.OI,
                hboxInnerMm3250 = filHboxMm.toFloat()
            )
        val filAxisToHboxDyOdMm3250 =
            filHboxXLineOd3250?.yMm3250 ?: Float.NaN

        val filAxisToHboxDyOiMm3250 =
            filHboxXLineOi3250?.yMm3250 ?: Float.NaN
        Log.d(
            TAG,
            "FIL_HBOX_AXIS_DY_FOR_SCANNER3250 " +
                    "odHas=${filHboxXLineOd3250 != null} " +
                    "oiHas=${filHboxXLineOi3250 != null} " +
                    "odDyMm=${fmt33250(filAxisToHboxDyOdMm3250)} " +
                    "oiDyMm=${fmt33250(filAxisToHboxDyOiMm3250)}"
        )

// ==========================================================
// RADIAL HOLE WIDTH 3250 determina px/mm
// ==========================================================

        val radialHoleInputOd3250 =
            RadialHoleWidthInputProposal3250(
                eye3250 = "OD",
                pupilX3250 = preSeedPupilOdLocal3250.x,
                pupilY3250 = preSeedPupilOdLocal3250.y,
                midlineX3250 = midlineOdXLocal3250,
                hboxInnerMm3250 = filHboxMm.toFloat(),
                pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace,
                filAxisToHboxDyMm3250 = filAxisToHboxDyOdMm3250,

                // Camino FIRST original: se conserva intacto.
                firstContacts3250 =
                    irisRadialOd3250.firstContacts3250.map { c3250 ->
                        RadialHoleContactProposal3250(
                            x3250 = c3250.contactLocal3250.x,
                            y3250 = c3250.contactLocal3250.y,
                            thetaDeg3250 = c3250.thetaDeg3250,
                            rPx3250 = c3250.distPx3250,
                            sourcePolyIndex3250 = c3250.sourcePolyIndex3250,
                            sourceSegIndex3250 = c3250.sourceSegIndex3250,
                            orientation3250 = c3250.orientation3250,
                            accepted3250 = c3250.accepted3250,
                            reason3250 = c3250.reason3250,
                            rayZone3250 = c3250.rayZone3250,
                            hitRank3250 = c3250.hitRank3250,
                            rayIndex3250 = c3250.rayIndex3250
                        )
                    },

                // Polilíneas completas que sustentan los contactos.
                sourcePolysFull3250 =
                    irisRadialOd3250.sourcePolysFull3250.mapIndexed { i3250,
                                                                      poly3250
                        ->
                        RadialHoleSourcePolyProposal3250(
                            sourcePolyIndex3250 = i3250,
                            pointsLocal3250 = poly3250.pointsLocal
                        )
                    },

                // FIRST, SECOND, THIRD y FOURTH.
                radialContacts3250 =
                    irisRadialOd3250.multiHitContacts3250.map { c3250 ->
                        RadialHoleContactProposal3250(
                            x3250 = c3250.contactLocal3250.x,
                            y3250 = c3250.contactLocal3250.y,
                            thetaDeg3250 = c3250.thetaDeg3250,
                            rPx3250 = c3250.distPx3250,
                            sourcePolyIndex3250 = c3250.sourcePolyIndex3250,
                            sourceSegIndex3250 = c3250.sourceSegIndex3250,
                            orientation3250 = c3250.orientation3250,
                            accepted3250 = c3250.accepted3250,
                            reason3250 = c3250.reason3250,
                            rayZone3250 = c3250.rayZone3250,
                            hitRank3250 = c3250.hitRank3250,
                            rayIndex3250 = c3250.rayIndex3250
                        )
                    },

                // FIL físico exacto de OD, expresado en milímetros.
                filPtsMm3250 = filPriorOd3250.ptsMm3250
            )

        val radialHoleSelectionOd3250 =
            selectRadialHoleWidthCandidate3250(
                radialHoleInputOd3250
            )
        val v9FitOd3250 =
            solveRadialHoleV9FilFit3250(
                input3250 = radialHoleInputOd3250,
                v8Pair3250 =
                    radialHoleSelectionOd3250
                        .arcLimitsAudit3250
                        ?.localV8SelectedPair3250,
                radialCandidate3250 =
                    radialHoleSelectionOd3250.candidate3250
            )

        Log.d(
            TAG,
            "V9_PIPELINE3250[OD] " +
                    "available=${v9FitOd3250.available3250} " +
                    "strong=${v9FitOd3250.fitStrong3250} " +
                    "pxmm=${fmt33250(v9FitOd3250.pxPerMm3250)} " +
                    "rot=${fmt13250(v9FitOd3250.rotationDeg3250)} " +
                    "YL=${fmt13250(v9FitOd3250.yLeftPx3250)} " +
                    "YR=${fmt13250(v9FitOd3250.yRightPx3250)} " +
                    "pts=${v9FitOd3250.transformedFilPtsPx3250.size} " +
                    "reason=${v9FitOd3250.reason3250}"
        )

        Log.d(
            TAG,
            radialHoleWidthLogLine3250(
                radialHoleSelectionOd3250.candidate3250
            )
        )

        val radialHoleInputOi3250 =
            RadialHoleWidthInputProposal3250(
                eye3250 = "OI",
                pupilX3250 = preSeedPupilOiLocal3250.x,
                pupilY3250 = preSeedPupilOiLocal3250.y,
                midlineX3250 = midlineOiXLocal3250,
                hboxInnerMm3250 = filHboxMm.toFloat(),
                pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace,
                filAxisToHboxDyMm3250 = filAxisToHboxDyOiMm3250,

                // Camino FIRST original: se conserva intacto.
                firstContacts3250 =
                    irisRadialOi3250.firstContacts3250.map { c3250 ->
                        RadialHoleContactProposal3250(
                            x3250 = c3250.contactLocal3250.x,
                            y3250 = c3250.contactLocal3250.y,
                            thetaDeg3250 = c3250.thetaDeg3250,
                            rPx3250 = c3250.distPx3250,
                            sourcePolyIndex3250 = c3250.sourcePolyIndex3250,
                            sourceSegIndex3250 = c3250.sourceSegIndex3250,
                            orientation3250 = c3250.orientation3250,
                            accepted3250 = c3250.accepted3250,
                            reason3250 = c3250.reason3250,
                            rayZone3250 = c3250.rayZone3250,
                            hitRank3250 = c3250.hitRank3250,
                            rayIndex3250 = c3250.rayIndex3250
                        )
                    },

                // Polilíneas completas que sustentan los contactos.
                sourcePolysFull3250 =
                    irisRadialOi3250.sourcePolysFull3250.mapIndexed { i3250,
                                                                      poly3250
                        ->
                        RadialHoleSourcePolyProposal3250(
                            sourcePolyIndex3250 = i3250,
                            pointsLocal3250 = poly3250.pointsLocal
                        )
                    },

                // FIRST, SECOND, THIRD y FOURTH.
                radialContacts3250 =
                    irisRadialOi3250.multiHitContacts3250.map { c3250 ->
                        RadialHoleContactProposal3250(
                            x3250 = c3250.contactLocal3250.x,
                            y3250 = c3250.contactLocal3250.y,
                            thetaDeg3250 = c3250.thetaDeg3250,
                            rPx3250 = c3250.distPx3250,
                            sourcePolyIndex3250 = c3250.sourcePolyIndex3250,
                            sourceSegIndex3250 = c3250.sourceSegIndex3250,
                            orientation3250 = c3250.orientation3250,
                            accepted3250 = c3250.accepted3250,
                            reason3250 = c3250.reason3250,
                            rayZone3250 = c3250.rayZone3250,
                            hitRank3250 = c3250.hitRank3250,
                            rayIndex3250 = c3250.rayIndex3250
                        )
                    },

                // FIL físico exacto de OI, expresado en milímetros.
                filPtsMm3250 = filPriorOi3250.ptsMm3250
            )

        val radialHoleSelectionOi3250 =
            selectRadialHoleWidthCandidate3250(
                radialHoleInputOi3250
            )
        val v9FitOi3250 =
            solveRadialHoleV9FilFit3250(
                input3250 = radialHoleInputOi3250,
                v8Pair3250 =
                    radialHoleSelectionOi3250
                        .arcLimitsAudit3250
                        ?.localV8SelectedPair3250,
                radialCandidate3250 =
                    radialHoleSelectionOi3250.candidate3250
            )

        Log.d(
            TAG,
            "V9_PIPELINE3250[OI] " +
                    "available=${v9FitOi3250.available3250} " +
                    "strong=${v9FitOi3250.fitStrong3250} " +
                    "pxmm=${fmt33250(v9FitOi3250.pxPerMm3250)} " +
                    "rot=${fmt13250(v9FitOi3250.rotationDeg3250)} " +
                    "YL=${fmt13250(v9FitOi3250.yLeftPx3250)} " +
                    "YR=${fmt13250(v9FitOi3250.yRightPx3250)} " +
                    "pts=${v9FitOi3250.transformedFilPtsPx3250.size} " +
                    "reason=${v9FitOi3250.reason3250}"
        )
        Log.d(
            TAG,
            radialHoleWidthLogLine3250(
                radialHoleSelectionOi3250.candidate3250
            )
        )

        // ==============================================================
        // GLOBAL FIL REGISTRATION 3250 - AUDIT ONLY
        //
        // V8 fija la escala. Este experimento resuelve solamente:
        // Tx + Ty + rotacion contra evidencia global.
        //
        // NO cambia autoridad, NO cambia metricas y NO reemplaza V9/DebugPiece.
        // Genera un dibujo por ojo para comparar:
        // WHITE  = polilineas observadas
        // YELLOW = FIL ya colocado por V9 (V8 + RADIAL)
        // GREEN  = FIL luego del registro global
        // ==============================================================
        val globalFilAuditOd3250 =
            traceStage3250("global_fil_registration_od_audit") {
                GlobalFilRegistration3250.solveFromV93250(
                    eye3250 = "OD",
                    filPtsMm3250 = filPriorOd3250.ptsMm3250,
                    hboxMm3250 = filHboxMm.toFloat(),
                    filAxisToHboxDyMm3250 = filAxisToHboxDyOdMm3250,
                    v9Fit3250 = v9FitOd3250,
                    pupilLocal3250 = edgePupilOdLocal3250,
                    evidencePolys3250 = officialEdgePolysOd3250
                )
            }

        val globalFilAuditOi3250 =
            traceStage3250("global_fil_registration_oi_audit") {
                GlobalFilRegistration3250.solveFromV93250(
                    eye3250 = "OI",
                    filPtsMm3250 = filPriorOi3250.ptsMm3250,
                    hboxMm3250 = filHboxMm.toFloat(),
                    filAxisToHboxDyMm3250 = filAxisToHboxDyOiMm3250,
                    v9Fit3250 = v9FitOi3250,
                    pupilLocal3250 = edgePupilOiLocal3250,
                    evidencePolys3250 = officialEdgePolysOi3250
                )
            }

        if (DEBUG_DNP_V2_SIX_IMAGES_3250) {
            traceStage3250("global_fil_registration_od_dump") {
                GlobalFilRegistration3250.dump3250(
                    ctx3250 = ctx,
                    side3250 = "OD",
                    grayRoiU83250 = edgePackOd3250.grayU83250,
                    roiW3250 = edgePackOd3250.w3250,
                    roiH3250 = edgePackOd3250.h3250,
                    evidencePolys3250 = officialEdgePolysOd3250,
                    result3250 = globalFilAuditOd3250,
                    name3250 = "OD_GLOBALFIL_V10_3250.png"
                )
            }

            traceStage3250("global_fil_registration_oi_dump") {
                GlobalFilRegistration3250.dump3250(
                    ctx3250 = ctx,
                    side3250 = "OI",
                    grayRoiU83250 = edgePackOi3250.grayU83250,
                    roiW3250 = edgePackOi3250.w3250,
                    roiH3250 = edgePackOi3250.h3250,
                    evidencePolys3250 = officialEdgePolysOi3250,
                    result3250 = globalFilAuditOi3250,
                    name3250 = "OI_GLOBALFIL_V10_3250.png"
                )
            }
        }

        Log.d(
            TAG,
            "GLOBAL_FIL_AUDIT_ONLY3250 " +
                    "odAvailable=" + globalFilAuditOd3250.available3250 + " " +
                    "oiAvailable=" + globalFilAuditOi3250.available3250 + " " +
                    "odScale=" + fmt33250(globalFilAuditOd3250.scalePxPerMm3250) + " " +
                    "oiScale=" + fmt33250(globalFilAuditOi3250.scalePxPerMm3250) + " " +
                    "odRot=" + fmt13250(globalFilAuditOd3250.rotationDeg3250) + " " +
                    "oiRot=" + fmt13250(globalFilAuditOi3250.rotationDeg3250) + " " +
                    "authorityChanged=false metricsChanged=false"
        )

        // -----------------------------------------------------------------
        // AUTORIDAD BILATERAL RADIAL POR Y RELATIVA A PUPILA
        // -----------------------------------------------------------------
        // No compara Y global ni residual contra expectedY.
        //
        // Cada ojo expresa su fila como:
        //     dy = pupilYLocal - rowYLocal
        // -----------------------------------------------------------------
        // AUTORIDAD BILATERAL RADIAL POR Y RELATIVA A PUPILA
        // -----------------------------------------------------------------
        // No compara Y global ni residual contra expectedY.
        //
        // Cada ojo expresa su fila como:
        //     dy = pupilYLocal - rowYLocal
        //
        // Si las selecciones monoculares difieren más de 3 % del VBOX,
        // se consulta el ojo contrario en la misma dy relativa a su pupila.
        // La fila confirmada bilateralmente pasa a gobernar también la pose FIL.

        val radialVboxOdPx3250 =
            if (
                filOdMm.vboxFromPts.toFloat().isFinite() &&
                filOdMm.vboxFromPts.toFloat() > 1f &&
                roiSrc.pxPerMmGuessFace.isFinite() &&
                roiSrc.pxPerMmGuessFace > 0.1f
            ) {
                filOdMm.vboxFromPts.toFloat() *
                        roiSrc.pxPerMmGuessFace
            } else {
                Float.NaN
            }

        val radialVboxOiPx3250 =
            if (
                filOiMm.vboxFromPts.toFloat().isFinite() &&
                filOiMm.vboxFromPts.toFloat() > 1f &&
                roiSrc.pxPerMmGuessFace.isFinite() &&
                roiSrc.pxPerMmGuessFace > 0.1f
            ) {
                filOiMm.vboxFromPts.toFloat() *
                        roiSrc.pxPerMmGuessFace
            } else {
                Float.NaN
            }

        val radialCrossEye3250 =
            validateRadialHoleWidthCrossEye3250(
                odSelection3250 = radialHoleSelectionOd3250,
                oiSelection3250 = radialHoleSelectionOi3250,

                vboxOdPx3250 = radialVboxOdPx3250,
                vboxOiPx3250 = radialVboxOiPx3250,

                yTriggerVboxFrac3250 = 0.03f,
                yProbeVboxFrac3250 = 0.02f,

                // Coherencia X bilateral máxima permitida.
                maxWidthDeltaFrac3250 = 0.04f,

// Necesarios únicamente para el último fallback espejo X/Y.
// Deben estar en el mismo sistema local que cada RowProbe.
                odPupilX3250 = preSeedPupilOdLocal3250.x,
                odPupilY3250 = preSeedPupilOdLocal3250.y,
                oiPupilX3250 = preSeedPupilOiLocal3250.x,
                oiPupilY3250 = preSeedPupilOiLocal3250.y
            )


// El validador selecciona la pareja completa:
// - ORIGINAL_MONOCULAR_PAIR si ya es válida;
// - la mejor pareja corregida válida como fallback.
        Log.d(
            TAG,
            radialHoleBilateralValidationLogLine3250(
                radialCrossEye3250
            )
        )

// -------------------------------------------------------------
// AUTORIDAD BILATERAL DIRECTA
// -------------------------------------------------------------
// Nunca se mezcla la Y de una fila con las paredes,
// el ancho o la escala de otra.
        val radialSelectedPair3250 =
            radialCrossEye3250
                .selected3250
                ?.takeIf {
                    radialCrossEye3250.valid3250
                }

        val radialSelectedOdProbe3250 =
            radialSelectedPair3250
                ?.odProbe3250

        val radialSelectedOiProbe3250 =
            radialSelectedPair3250
                ?.oiProbe3250

// Cada ojo conserva la escala de su RowProbe completo seleccionado.
        val radialPxmmOd3250 =
            radialSelectedOdProbe3250
                ?.pxPerMmFromWidth3250
                ?: Float.NaN

        val radialPxmmOi3250 =
            radialSelectedOiProbe3250
                ?.pxPerMmFromWidth3250
                ?: Float.NaN

        val radialSelectedDyOd3250 =
            radialSelectedOdProbe3250
                ?.dyFromPupilPx3250
                ?: Float.NaN

        val radialSelectedDyOi3250 =
            radialSelectedOiProbe3250
                ?.dyFromPupilPx3250
                ?: Float.NaN

        val radialSelectedDyDelta3250 =
            if (
                radialSelectedDyOd3250.isFinite() &&
                radialSelectedDyOi3250.isFinite()
            ) {
                abs(
                    radialSelectedDyOd3250 -
                            radialSelectedDyOi3250
                )
            } else {
                Float.NaN
            }

// El gate depende de los dos RowProbe de la pareja seleccionada.
        val radialHoleAuthorityOk3250 =
            radialSelectedOdProbe3250?.probeable3250 == true &&
                    radialSelectedOiProbe3250?.probeable3250 == true &&
                    radialSelectedOdProbe3250.leftInnerWallX3250.isFinite() &&
                    radialSelectedOdProbe3250.rightInnerWallX3250.isFinite() &&
                    radialSelectedOiProbe3250.leftInnerWallX3250.isFinite() &&
                    radialSelectedOiProbe3250.rightInnerWallX3250.isFinite() &&
                    radialSelectedOdProbe3250.leftInnerWallX3250 <
                    radialSelectedOdProbe3250.rightInnerWallX3250 &&
                    radialSelectedOiProbe3250.leftInnerWallX3250 <
                    radialSelectedOiProbe3250.rightInnerWallX3250 &&
                    radialPxmmOd3250.isFinite() &&
                    radialPxmmOd3250 > 0.1f &&
                    radialPxmmOi3250.isFinite() &&
                    radialPxmmOi3250 > 0.1f

        Log.d(
            TAG,
            "RADIAL_HOLE_BILATERAL_AUTHORITY3250 " +
                    "ok=$radialHoleAuthorityOk3250 " +
                    "validatorAuthority=true " +
                    "validatorTriggered=${radialCrossEye3250.triggered3250} " +
                    "selectedMode=" +
                    "${radialCrossEye3250.selected3250?.mode3250 ?: "NONE"} " +
                    "odPxmm=${fmt33250(radialPxmmOd3250)} " +
                    "oiPxmm=${fmt33250(radialPxmmOi3250)} " +
                    "odProbeY=${fmt13250(radialSelectedOdProbe3250?.yPx3250 ?: Float.NaN)} " +
                    "oiProbeY=${fmt13250(radialSelectedOiProbe3250?.yPx3250 ?: Float.NaN)} " +
                    "odDyPupil=${fmt13250(radialSelectedDyOd3250)} " +
                    "oiDyPupil=${fmt13250(radialSelectedDyOi3250)} " +
                    "bilateralDyDelta=${fmt13250(radialSelectedDyDelta3250)} " +
                    "source=RADIAL_HOLE_WIDTH_BILATERAL_SELECTED_PAIR"
        )

        if (!radialHoleAuthorityOk3250) {
            Log.w(
                TAG,
                "RADIAL_HOLE_BILATERAL_AUTHORITY_FAIL3250 " +
                        "validatorAuthority=true " +
                        "pairSelected=${radialSelectedPair3250 != null} " +
                        "odProbe=${radialSelectedOdProbe3250 != null} " +
                        "oiProbe=${radialSelectedOiProbe3250 != null} " +
                        "odProbeable=${radialSelectedOdProbe3250?.probeable3250} " +
                        "oiProbeable=${radialSelectedOiProbe3250?.probeable3250} " +
                        "odPxmm=${fmt33250(radialPxmmOd3250)} " +
                        "oiPxmm=${fmt33250(radialPxmmOi3250)}"
            )

            return MeasureOut3250(
                originalUriStr = savedUri.toString(),
                dbgPath3250 = null,
                metrics = DnpMetrics3250(
                    mode3250 = "RADIAL_HOLE_BILATERAL_AUTHORITY_FAIL",
                    pupilSrc =
                        "recoverable:radial_hole_bilateral_authority_failed",

                    pxPerMmFaceD = Double.NaN,
                    pxPerMmOd3250 = Double.NaN,
                    pxPerMmOi3250 = Double.NaN,

                    dnpOdMm = Double.NaN,
                    dnpOiMm = Double.NaN,
                    dnpTotalMm = Double.NaN,
                    npdMm = Double.NaN,

                    bridgeMm = Double.NaN,
                    bridgeOmaMm = Double.NaN,
                    bridgePupilLineMm = Double.NaN,
                    bridgeDnpMm = Double.NaN,
                    pnOdMm = Double.NaN,
                    pnOiMm = Double.NaN,

                    heightOdMm = Double.NaN,
                    heightOiMm = Double.NaN,

                    diamUtilOdMm = Double.NaN,
                    diamUtilOiMm = Double.NaN,

                    metricStatusOd3250 = "INVALID",
                    metricStatusOi3250 = "INVALID",

                    metricSourceOd3250 =
                        "RADIAL_HOLE_BILATERAL_AUTHORITY_FAIL",

                    metricSourceOi3250 =
                        "RADIAL_HOLE_BILATERAL_AUTHORITY_FAIL",

                    metricReasonOd3250 =
                        "missing_or_invalid_bilateral_od_probe",

                    metricReasonOi3250 =
                        "missing_or_invalid_bilateral_oi_probe"
                ),
                finalAnnotatedUriStr3250 = null
            )
        }

        // Cada ojo conserva la escala de su RowProbe completo seleccionado.
        val pxmmScannerOd3250 =
            radialPxmmOd3250

        val pxmmScannerOi3250 =
            radialPxmmOi3250
// -------------------------------------------------------------
// POSE RADIAL COMPLETA POR OJO
// -------------------------------------------------------------
// X, paredes, ancho, escala e Y pertenecen al mismo RowProbe.
// targetDyFromPupilPx3250 queda sólo en el validador para trazabilidad.
// DebugPiece puede corregir después Y y giro rígidamente.

        val radialHolePoseProbeOd3250 =
            radialSelectedOdProbe3250

        val radialHolePoseProbeOi3250 =
            radialSelectedOiProbe3250

// -------------------------------------------------------------
// Y HBOX REAL DE CADA PROBE SELECCIONADO
// -------------------------------------------------------------
// placeFilMmOnRadialHoleProbe3250 usa directamente:
// OD -> radialHolePoseProbeOd3250.yPx3250
// OI -> radialHolePoseProbeOi3250.yPx3250
        val filScannerSeedOd3250 =
            placeFilMmOnRadialHoleProbe3250(
                filPtsMm3250 =
                    filPriorOd3250.ptsMm3250,

                radialProbe3250 =
                    radialHolePoseProbeOd3250,

                pxmm3250 =
                    pxmmScannerOd3250,

                hboxYmm3250 =
                    filAxisToHboxDyOdMm3250,

                hboxCenterMm3250 =
                    0f
            )

        val filScannerSeedOi3250 =
            placeFilMmOnRadialHoleProbe3250(
                filPtsMm3250 =
                    filPriorOi3250.ptsMm3250,

                radialProbe3250 =
                    radialHolePoseProbeOi3250,

                pxmm3250 =
                    pxmmScannerOi3250,

                hboxYmm3250 =
                    filAxisToHboxDyOiMm3250,

                hboxCenterMm3250 =
                    0f
            )

        Log.d(
            TAG,
            "RADIAL_HOLE_FIL_SEED3250 " +
                    "odPts=${filScannerSeedOd3250.size} " +
                    "oiPts=${filScannerSeedOi3250.size} " +

                    "odPxmm=${fmt33250(pxmmScannerOd3250)} " +
                    "oiPxmm=${fmt33250(pxmmScannerOi3250)} " +

                    "odCenterX=${fmt13250(radialHolePoseProbeOd3250.centerX3250)} " +
                    "oiCenterX=${fmt13250(radialHolePoseProbeOi3250.centerX3250)} " +

                    "odSeedHboxY=${fmt13250(radialHolePoseProbeOd3250.yPx3250)} " +
                    "oiSeedHboxY=${fmt13250(radialHolePoseProbeOi3250.yPx3250)} " +

                    "targetDyRole=SEARCH_AND_AUDIT_ONLY " +
                    "xAuthority=RADIAL_HOLE_SELECTED_PAIR_PROBE " +
                    "yAuthority=RADIAL_HOLE_SELECTED_ROW_PROBE_PER_EYE " +
                    "scaleAuthority=RADIAL_HOLE_WIDTH_PER_EYE " +
                    "finalYAuthority=DEBUG_PIECE_RIGID_DY_ROTATION"
        )
        val hboxNasalSeedOdLocal3250 =
            filHboxLineForScannerOd3250?.let { line3250 ->
                placeFilMmOnRadialHoleProbe3250(
                    filPtsMm3250 =
                        listOf(
                            PointF(
                                line3250.nasalMm3250,
                                line3250.yMm3250
                            )
                        ),
                    radialProbe3250 =
                        radialHolePoseProbeOd3250,
                    pxmm3250 =
                        pxmmScannerOd3250,
                    hboxYmm3250 =
                        filAxisToHboxDyOdMm3250,
                    hboxCenterMm3250 =
                        0f
                ).singleOrNull()
            }

        val hboxNasalSeedOiLocal3250 =
            filHboxLineForScannerOi3250?.let { line3250 ->
                placeFilMmOnRadialHoleProbe3250(
                    filPtsMm3250 =
                        listOf(
                            PointF(
                                line3250.nasalMm3250,
                                line3250.yMm3250
                            )
                        ),
                    radialProbe3250 =
                        radialHolePoseProbeOi3250,
                    pxmm3250 =
                        pxmmScannerOi3250,
                    hboxYmm3250 =
                        filAxisToHboxDyOiMm3250,
                    hboxCenterMm3250 =
                        0f
                ).singleOrNull()
            }
        fun resolveRequiredWidthPolys3250(
            candidate3250: RadialHoleWidthRowProbe3250,
            sourcePolysFull3250: List<EdgeMapPolylineDebug3250.Polyline3250>
        ): List<EdgeMapPolylineDebug3250.Polyline3250> {
            val requiredIndices3250 =
                listOf(
                    candidate3250.leftSourcePolyIndex3250,
                    candidate3250.rightSourcePolyIndex3250
                )
                    .filter { it >= 0 }
                    .distinct()

            return requiredIndices3250.mapNotNull { index3250 ->
                sourcePolysFull3250.getOrNull(index3250)
            }
        }

        val requiredWidthPolysOd3250 =
            resolveRequiredWidthPolys3250(
                candidate3250 = radialHolePoseProbeOd3250,
                sourcePolysFull3250 = radialSourcePolysFullOd3250
            )

        val requiredWidthPolysOi3250 =
            resolveRequiredWidthPolys3250(
                candidate3250 = radialHolePoseProbeOi3250,
                sourcePolysFull3250 = radialSourcePolysFullOi3250
            )

        val requiredWidthSourceCountOd3250 =
            listOf(
                radialHolePoseProbeOd3250.leftSourcePolyIndex3250,
                radialHolePoseProbeOd3250.rightSourcePolyIndex3250
            )
                .filter { it >= 0 }
                .distinct()
                .size

        val requiredWidthSourceCountOi3250 =
            listOf(
                radialHolePoseProbeOi3250.leftSourcePolyIndex3250,
                radialHolePoseProbeOi3250.rightSourcePolyIndex3250
            )
                .filter { it >= 0 }
                .distinct()
                .size

        val requiredWidthSourcesOkOd3250 =
            if (
                radialHolePoseProbeOd3250.leftSourcePolyIndex3250 < 0 &&
                radialHolePoseProbeOd3250.rightSourcePolyIndex3250 < 0
            ) {
                true
            } else {
                requiredWidthSourceCountOd3250 > 0 &&
                        requiredWidthPolysOd3250.size ==
                        requiredWidthSourceCountOd3250
            }

        val requiredWidthSourcesOkOi3250 =
            if (
                radialHolePoseProbeOi3250.leftSourcePolyIndex3250 < 0 &&
                radialHolePoseProbeOi3250.rightSourcePolyIndex3250 < 0
            ) {
                true
            } else {
                requiredWidthSourceCountOi3250 > 0 &&
                        requiredWidthPolysOi3250.size ==
                        requiredWidthSourceCountOi3250
            }

        Log.d(
            TAG,
            "REQUIRED_WIDTH_SOURCES3250 " +
                    "od=${requiredWidthPolysOd3250.size}/$requiredWidthSourceCountOd3250 " +
                    "oi=${requiredWidthPolysOi3250.size}/$requiredWidthSourceCountOi3250 " +
                    "odOk=$requiredWidthSourcesOkOd3250 " +
                    "oiOk=$requiredWidthSourcesOkOi3250 " +
                    "odPoly=${radialHolePoseProbeOd3250.leftSourcePolyIndex3250}/" +
                    "${radialHolePoseProbeOd3250.rightSourcePolyIndex3250} " +
                    "oiPoly=${radialHolePoseProbeOi3250.leftSourcePolyIndex3250}/" +
                    "${radialHolePoseProbeOi3250.rightSourcePolyIndex3250}"
        )

        val corrFirstHitRadialOd3250 =
            traceStage3250("prefit_first_hit_radial_od_compute") {
                DebugPieceInHole3250.computeFirstHitRadialFitAudit3250(
                    side3250 = "OD_PREFIT_FIRST_HIT_RADIAL",

                    // Sólo se conserva para compatibilidad visual/dump.
                    // Ya no puede actuar como fallback del cálculo.
                    principalInnerStructure3250 = irisRadialOd3250.firstFragments3250,

                    // FIL ya colocado mediante la X válida.
                    filBaseLocal3250 = filScannerSeedOd3250,

                    pupilLocal3250 = preSeedPupilOdLocal3250,
                    pxmmForGap3250 = pxmmScannerOd3250,
                    roiW3250 = edgePackOd3250.w3250,
                    roiH3250 = edgePackOd3250.h3250,

                    // Sólo visual. Nunca mueve la pose.
                    secondaryInnerStructure3250 = irisRadialOd3250.secondFragments3250,

                    // NUEVO: autoridad exacta de la medición X.
                    selectedXProbe3250 = radialSelectedOdProbe3250,

                    // NUEVO: FIRST con identidad sourcePoly/sourceSeg.
                    firstIndexedFragments3250 = irisRadialOd3250.firstIndexedFragments3250
                )
            }
        val corrFirstHitRadialOi3250 =
            traceStage3250("prefit_first_hit_radial_oi_compute") {
                DebugPieceInHole3250.computeFirstHitRadialFitAudit3250(
                    side3250 = "OI_PREFIT_FIRST_HIT_RADIAL",

                    // Sólo se conserva para compatibilidad visual/dump.
                    // Ya no puede actuar como fallback del cálculo.
                    principalInnerStructure3250 = irisRadialOi3250.firstFragments3250,

                    // FIL ya colocado mediante la X válida.
                    filBaseLocal3250 = filScannerSeedOi3250,

                    pupilLocal3250 = preSeedPupilOiLocal3250,
                    pxmmForGap3250 = pxmmScannerOi3250,
                    roiW3250 = edgePackOi3250.w3250,
                    roiH3250 = edgePackOi3250.h3250,

                    // Sólo visual. Nunca mueve la pose.
                    secondaryInnerStructure3250 = irisRadialOi3250.secondFragments3250,

                    // NUEVO: autoridad exacta de la medición X.
                    selectedXProbe3250 = radialSelectedOiProbe3250,

                    // NUEVO: FIRST con identidad sourcePoly/sourceSeg.
                    firstIndexedFragments3250 = irisRadialOi3250.firstIndexedFragments3250
                )
            }
        if (DEBUG_DNP_V2_RIM_EXPERIMENT_3250) {
            traceStage3250("dnp_v2_debug_piece_od_dump") {
                DebugPieceInHole3250.dump3250(
                    ctx3250 = ctx,
                    side3250 = "OD_PREFIT_FIRST_HIT_RADIAL",
                    grayRoiU83250 = edgePackOd3250.grayU83250,
                    edgeBinaryU83250 = officialEdgeInputOdU83250,
                    roiW3250 = edgePackOd3250.w3250,
                    roiH3250 = edgePackOd3250.h3250,
                    principalInnerStructure3250 = irisRadialOd3250.firstFragments3250,
                    filPtsLocal3250 = filScannerSeedOd3250,
                    filPtsLocalFull3250 = filScannerSeedOd3250,
                    filPtsMm3250 = filPriorOd3250.ptsMm3250,
                    hboxFilMm3250 = filHboxMm.toFloat(),
                    vboxFilMm3250 = filVboxMm.toFloat(),
                    pxmmInner3250 = pxmmScannerOd3250,
                    scaleLocked3250 = true,
                    correspondence3250 = corrFirstHitRadialOd3250,
                    name3250 = "DNP_V2_DEBUG_PIECE_OD_3250.png",
                    secondaryInnerStructure3250 = irisRadialOd3250.secondFragments3250
                )
            }

            traceStage3250("dnp_v2_debug_piece_oi_dump") {
                DebugPieceInHole3250.dump3250(
                    ctx3250 = ctx,
                    side3250 = "OI_PREFIT_FIRST_HIT_RADIAL",
                    grayRoiU83250 = edgePackOi3250.grayU83250,
                    edgeBinaryU83250 = officialEdgeInputOiU83250,
                    roiW3250 = edgePackOi3250.w3250,
                    roiH3250 = edgePackOi3250.h3250,
                    principalInnerStructure3250 = irisRadialOi3250.firstFragments3250,
                    filPtsLocal3250 = filScannerSeedOi3250,
                    filPtsLocalFull3250 = filScannerSeedOi3250,
                    filPtsMm3250 = filPriorOi3250.ptsMm3250,
                    hboxFilMm3250 = filHboxMm.toFloat(),
                    vboxFilMm3250 = filVboxMm.toFloat(),
                    pxmmInner3250 = pxmmScannerOi3250,
                    scaleLocked3250 = true,
                    correspondence3250 = corrFirstHitRadialOi3250,
                    name3250 = "DNP_V2_DEBUG_PIECE_OI_3250.png",
                    secondaryInnerStructure3250 = irisRadialOi3250.secondFragments3250
                )
            }
        }

        val corrV9RigidOd3250 =
            traceStage3250("v9_rigid_refine_od_compute") {

                DebugPieceInHole3250.computeFirstHitRadialFitAudit3250(
                    side3250 = "OD_V9_RIGID_REFINE",

                    principalInnerStructure3250 =
                        irisRadialOd3250.firstFragments3250,

                    /*
                     * IMPORTANTE:
                     * ésta ya es la pose inicial encontrada por V9.
                     *
                     * DebugPiece no parte nuevamente del FIL radial.
                     * Sólo termina de acomodar Y + giro.
                     */
                    filBaseLocal3250 =
                        v9FitOd3250.transformedFilPtsPx3250,

                    pupilLocal3250 =
                        preSeedPupilOdLocal3250,

                    /*
                     * La geometría que entra ya está escalada por V9.
                     * Esta escala sólo sirve para gates físicos;
                     * DebugPiece NO vuelve a escalar.
                     */
                    pxmmForGap3250 =
                        v9FitOd3250.pxPerMm3250,

                    roiW3250 =
                        edgePackOd3250.w3250,

                    roiH3250 =
                        edgePackOd3250.h3250,

                    secondaryInnerStructure3250 =
                        irisRadialOd3250.secondFragments3250,

                    /*
                     * Las paredes X siguen siendo autoridad radial.
                     * DebugPiece no tiene permiso para mover X ni escala.
                     */
                    selectedXProbe3250 =
                        radialSelectedOdProbe3250,

                    firstIndexedFragments3250 =
                        irisRadialOd3250.firstIndexedFragments3250
                )
            }
        val hboxNasalFinalOdLocal3250 =
            hboxNasalSeedOdLocal3250?.let { point3250 ->
                DebugPieceInHole3250.applyPublishedRigidPoseToPoint3250(
                    pointBaseLocal3250 = point3250,
                    filBaseLocal3250 = filScannerSeedOd3250,
                    result3250 = corrFirstHitRadialOd3250
                )
            }

        val hboxNasalFinalOiLocal3250 =
            hboxNasalSeedOiLocal3250?.let { point3250 ->
                DebugPieceInHole3250.applyPublishedRigidPoseToPoint3250(
                    pointBaseLocal3250 = point3250,
                    filBaseLocal3250 = filScannerSeedOi3250,
                    result3250 = corrFirstHitRadialOi3250
                )
            }

        val hboxNasalFinalOdGlobal3250 =
            hboxNasalFinalOdLocal3250?.let { p3250 ->
                PointF(
                    p3250.x +
                            edgePackOd3250.roiRectGlobal3250.left.toFloat(),
                    p3250.y +
                            edgePackOd3250.roiRectGlobal3250.top.toFloat()
                )
            }

        val hboxNasalFinalOiGlobal3250 =
            hboxNasalFinalOiLocal3250?.let { p3250 ->
                PointF(
                    p3250.x +
                            edgePackOi3250.roiRectGlobal3250.left.toFloat(),
                    p3250.y +
                            edgePackOi3250.roiRectGlobal3250.top.toFloat()
                )
            }

        Log.d(
            TAG,
            "BRIDGE_HBOX_FINAL_POINT3250 " +
                    "odSeed=$hboxNasalSeedOdLocal3250 " +
                    "odFinalLocal=$hboxNasalFinalOdLocal3250 " +
                    "odFinalGlobal=$hboxNasalFinalOdGlobal3250 " +
                    "oiSeed=$hboxNasalSeedOiLocal3250 " +
                    "oiFinalLocal=$hboxNasalFinalOiLocal3250 " +
                    "oiFinalGlobal=$hboxNasalFinalOiGlobal3250"
        )

        val corrV9RigidOi3250 =
            traceStage3250("v9_rigid_refine_oi_compute") {

                DebugPieceInHole3250.computeFirstHitRadialFitAudit3250(
                    side3250 = "OI_V9_RIGID_REFINE",

                    principalInnerStructure3250 =
                        irisRadialOi3250.firstFragments3250,

                    filBaseLocal3250 =
                        v9FitOi3250.transformedFilPtsPx3250,

                    pupilLocal3250 =
                        preSeedPupilOiLocal3250,

                    pxmmForGap3250 =
                        v9FitOi3250.pxPerMm3250,

                    roiW3250 =
                        edgePackOi3250.w3250,

                    roiH3250 =
                        edgePackOi3250.h3250,

                    secondaryInnerStructure3250 =
                        irisRadialOi3250.secondFragments3250,

                    selectedXProbe3250 =
                        radialSelectedOiProbe3250,

                    firstIndexedFragments3250 =
                        irisRadialOi3250.firstIndexedFragments3250
                )
            }


        Log.d(
            TAG,
            "V9_RIGID_REFINE3250[OD] " +
                    "v9Rot=${fmt13250(v9FitOd3250.rotationDeg3250)} " +
                    "residualRot=${fmt13250(corrV9RigidOd3250.rotDeg3250)} " +
                    "finalRot=${fmt13250(
                        v9FitOd3250.rotationDeg3250 +
                                corrV9RigidOd3250.rotDeg3250
                    )} " +
                    "residualDy=${fmt13250(corrV9RigidOd3250.dy3250)} " +
                    "valid=${corrV9RigidOd3250.valid3250}"
        )

        Log.d(
            TAG,
            "V9_RIGID_REFINE3250[OI] " +
                    "v9Rot=${fmt13250(v9FitOi3250.rotationDeg3250)} " +
                    "residualRot=${fmt13250(corrV9RigidOi3250.rotDeg3250)} " +
                    "finalRot=${fmt13250(
                        v9FitOi3250.rotationDeg3250 +
                                corrV9RigidOi3250.rotDeg3250
                    )} " +
                    "residualDy=${fmt13250(corrV9RigidOi3250.dy3250)} " +
                    "valid=${corrV9RigidOi3250.valid3250}"
        )

        val firstHitPieceSeedOk3250 =
            corrFirstHitRadialOd3250.valid3250 &&
                    corrFirstHitRadialOi3250.valid3250 &&
                    requiredWidthSourcesOkOd3250 &&
                    requiredWidthSourcesOkOi3250

        if (!firstHitPieceSeedOk3250) {
            Log.w(
                TAG,
                "FIRST_HIT_PIECE_SEED_FAIL3250 " +
                        "odPts=${corrFirstHitRadialOd3250.ptsLocal3250.size} " +
                        "oiPts=${corrFirstHitRadialOi3250.ptsLocal3250.size} " +
                        "odPxmm=${fmt33250(pxmmScannerOd3250)} " +
                        "oiPxmm=${fmt33250(pxmmScannerOi3250)} " +
                        "odRequiredWidth=${requiredWidthPolysOd3250.size}/" +
                        "$requiredWidthSourceCountOd3250 " +
                        "oiRequiredWidth=${requiredWidthPolysOi3250.size}/" +
                        "$requiredWidthSourceCountOi3250 " +
                        "odRequiredOk=$requiredWidthSourcesOkOd3250 " +
                        "oiRequiredOk=$requiredWidthSourcesOkOi3250"
            )
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(
                    ctx.applicationContext,
                    ctx.getString(R.string.error_smart_rim_scan),
                    Toast.LENGTH_SHORT
                ).show()

                (ctx as? Activity)?.finish()
            }

            return MeasureOut3250(
                originalUriStr = savedUri.toString(),
                dbgPath3250 = null,
                metrics = DnpMetrics3250(
                    mode3250 = "NO_FIRST_HIT_PIECE_SEED",
                    pupilSrc = "recoverable:first_hit_piece_seed_fail",
                    pxPerMmFaceD = Double.NaN,
                    pxPerMmOd3250 = Double.NaN,
                    pxPerMmOi3250 = Double.NaN,

                    dnpOdMm = Double.NaN,
                    dnpOiMm = Double.NaN,
                    dnpTotalMm = Double.NaN,
                    npdMm = Double.NaN,

                    bridgeMm = Double.NaN,
                    bridgeOmaMm = Double.NaN,
                    bridgePupilLineMm = Double.NaN,
                    bridgeDnpMm = Double.NaN,
                    pnOdMm = Double.NaN,
                    pnOiMm = Double.NaN,

                    heightOdMm = Double.NaN,
                    heightOiMm = Double.NaN,

                    diamUtilOdMm = Double.NaN,
                    diamUtilOiMm = Double.NaN,

                    metricStatusOd3250 = "INVALID",
                    metricStatusOi3250 = "INVALID",
                    metricSourceOd3250 = "NO_FIRST_HIT_PIECE_SEED",
                    metricSourceOi3250 = "NO_FIRST_HIT_PIECE_SEED",
                    metricReasonOd3250 = "first_hit_piece_seed_fail",
                    metricReasonOi3250 = "first_hit_piece_seed_fail"
                ),
                finalAnnotatedUriStr3250 = null
            )
        }

        val filOfficialSeedOdLocal3250 =
            corrFirstHitRadialOd3250.ptsLocal3250

        val filOfficialSeedOiLocal3250 =
            corrFirstHitRadialOi3250.ptsLocal3250

        val filOfficialSeedOdGlobal3250 =
            filOfficialSeedOdLocal3250.map { p3250 ->
                PointF(
                    p3250.x + edgePackOd3250.roiRectGlobal3250.left.toFloat(),
                    p3250.y + edgePackOd3250.roiRectGlobal3250.top.toFloat()
                )
            }

        val filOfficialSeedOiGlobal3250 =
            filOfficialSeedOiLocal3250.map { p3250 ->
                PointF(
                    p3250.x + edgePackOi3250.roiRectGlobal3250.left.toFloat(),
                    p3250.y + edgePackOi3250.roiRectGlobal3250.top.toFloat()
                )
            }

        Log.d(
            TAG,
            "SEED_GEOMETRY_CONTRACT3250[OD] " +
                    "authority=FIRST_HIT_RADIAL_PREFIT " +
                    "scaleSource=SCANNER_XLINE_HBOX " +
                    "pupilLocal=${formatPointF3250(preSeedPupilOdLocal3250)} " +
                    "odPxmm=${fmt33250(pxmmScannerOd3250)} " +
                    "pts=${corrFirstHitRadialOd3250.ptsLocal3250.size} " +
                    "usedForPiece=${true} " +
                    "reason=first_hit_radial_seed_presented_fil"
        )

        Log.d(
            TAG,
            "SEED_GEOMETRY_CONTRACT3250[OI] " +
                    "authority=FIRST_HIT_RADIAL_PREFIT " +
                    "scaleSource=SCANNER_XLINE_HBOX " +
                    "pupilLocal=${formatPointF3250(preSeedPupilOiLocal3250)} " +
                    "oiPxmm=${fmt33250(pxmmScannerOi3250)} " +
                    "pts=${corrFirstHitRadialOi3250.ptsLocal3250.size} " +
                    "usedForPiece=${true} " +
                    "reason=first_hit_radial_seed_presented_fil"
        )

        val rimInputOd3250 = CommonHole3250(
            eye3250 = DnpEyeLabel3250.OD,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250,
            edgeU83250 = officialEdgeInputOdU83250,
            rawPolys3250 = irisRadialOd3250.firstFragments3250,
            trace3250 = DnpStageTrace3250(
                stage3250 = DnpPipelineStage3250.DETECTION,
                authority3250 = DnpAuthority3250.OBSERVED_EVIDENCE,
                source3250 = "IRIS_RADIAL_FIRST_HIT",
                reason3250 = "radial_first_hit_inner_truth_to_common_hole"
            )
        )

        val pieceFitOd3250 = traceStage3250("piece_in_hole_fit_od") {
            PieceInHoleFit3250.run(
                PieceInHoleFitInput3250(
                    ctx3250 = ctx,
                    eye3250 = DnpEyeLabel3250.OD,
                    /*
                     * Geometría final ya corregida por DebugPiece:
                     * X y escala vienen de RADIAL_HOLE_WIDTH.
                     * Y y rotación vienen de FIRST_HIT_RADIAL_PREFIT.
                     */
                    filPresentedLocal3250 = filOfficialSeedOdLocal3250,
                    filPtsMm3250 = filPriorOd3250.ptsMm3250,
                    filCenterMm3250 = filPriorOd3250.centerMm3250,
                    requiredWidthPolys3250 = requiredWidthPolysOd3250,
                    /*
                     * La pose es metadata.
                     * Ya está aplicada dentro de filOfficialSeedOdLocal3250.
                     * PieceInHole no debe volver a transformar el FIL.
                     */
                    seedPose3250 = PieceInHoleSeedPose3250(
                        dx3250 = corrFirstHitRadialOd3250.dx3250,
                        dy3250 = corrFirstHitRadialOd3250.dy3250,
                        rotDeg3250 = corrFirstHitRadialOd3250.rotDeg3250,
                        scale3250 = 1f,
                        accepted3250 = true,
                        reason3250 = corrFirstHitRadialOd3250.reason3250,
                        filSeedLocal3250 = filScannerSeedOd3250,
                        midlineXLocal3250 = midlineOdXLocal3250
                    ),

                    rimInput3250 = rimInputOd3250,
                    officialEdgeU83250 = officialEdgeInputOdU83250,
                    anatomyHardMaskU83250 = null,
                    // FIRST: contacto radial y auditoría gauge 0.95 -> 1.00.
                    seedInjectionPolys3250 = emptyList(),
                    evidencePolys3250 =
                        irisRadialOd3250.firstFragments3250,
                    /*
                     * Polilíneas oficiales completas.
                     * Auditoría periocular pasiva:
                     * no modifican pose ni métrica.
                     */
                    periocularPolys3250 = radialSourcePolysFullOd3250,
                    // SECOND: auditoría radial pasiva.
                    holeEvidencePolys3250 = irisRadialOd3250.secondFragments3250,
                    pxPerMmSeed3250 = pxmmScannerOd3250,
                    pupilLocal3250 = preSeedPupilOdLocal3250,
                    grayRoiU83250 = edgePackOd3250.grayU83250,
                    hboxMm3250 = filHboxMm.toFloat(),
                    vboxMm3250 = filVboxMm.toFloat(),
                    radialHoleWidthPx3250 = radialSelectedOdProbe3250.widthPx3250
                )
            )
        }

        val rimInputOi3250 = CommonHole3250(
            eye3250 = DnpEyeLabel3250.OI,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250,
            edgeU83250 = officialEdgeInputOiU83250,
            rawPolys3250 = irisRadialOi3250.firstFragments3250,
            trace3250 = DnpStageTrace3250(
                stage3250 = DnpPipelineStage3250.DETECTION,
                authority3250 = DnpAuthority3250.OBSERVED_EVIDENCE,
                source3250 = "IRIS_RADIAL_FIRST_HIT",
                reason3250 = "radial_first_hit_inner_truth_to_common_hole"
            )
        )

        val pieceFitOi3250 = traceStage3250("piece_in_hole_fit_oi") {
            PieceInHoleFit3250.run(
                PieceInHoleFitInput3250(
                    ctx3250 = ctx,
                    eye3250 = DnpEyeLabel3250.OI,

                    /*
                     * Geometría final ya corregida por DebugPiece:
                     * X y escala vienen de RADIAL_HOLE_WIDTH.
                     * Y y rotación vienen de FIRST_HIT_RADIAL_PREFIT.
                     */
                    filPresentedLocal3250 = filOfficialSeedOiLocal3250,
                    filPtsMm3250 = filPriorOi3250.ptsMm3250,
                    filCenterMm3250 = filPriorOi3250.centerMm3250,
                    requiredWidthPolys3250 = requiredWidthPolysOi3250,

                    /*
                     * La pose es metadata.
                     * Ya está aplicada dentro de filOfficialSeedOiLocal3250.
                     * PieceInHole no debe volver a transformar el FIL.
                     */
                    seedPose3250 = PieceInHoleSeedPose3250(
                        dx3250 = corrFirstHitRadialOi3250.dx3250,
                        dy3250 = corrFirstHitRadialOi3250.dy3250,
                        rotDeg3250 = corrFirstHitRadialOi3250.rotDeg3250,
                        scale3250 = 1f,
                        accepted3250 = true,
                        reason3250 = corrFirstHitRadialOi3250.reason3250,
                        filSeedLocal3250 = filScannerSeedOi3250,
                        midlineXLocal3250 = midlineOiXLocal3250
                    ),
                    rimInput3250 = rimInputOi3250,
                    officialEdgeU83250 = officialEdgeInputOiU83250,
                    anatomyHardMaskU83250 = null,
                    // FIRST: contacto radial y auditoría gauge 0.95 -> 1.00.
                    seedInjectionPolys3250 = emptyList(),
                    evidencePolys3250 = irisRadialOi3250.firstFragments3250,
                    /*
                     * Polilíneas oficiales completas.
                     * Auditoría periocular pasiva:
                     * no modifican pose ni métrica.
                     */
                    periocularPolys3250 = radialSourcePolysFullOi3250,
                    // SECOND: auditoría radial pasiva.
                    holeEvidencePolys3250 = irisRadialOi3250.secondFragments3250,
                    pxPerMmSeed3250 = pxmmScannerOi3250,
                    pupilLocal3250 = preSeedPupilOiLocal3250,
                    grayRoiU83250 = edgePackOi3250.grayU83250,
                    hboxMm3250 = filHboxMm.toFloat(),
                    vboxMm3250 = filVboxMm.toFloat(),
                    radialHoleWidthPx3250 = radialSelectedOiProbe3250.widthPx3250
                )
            )
        }

        fun pieceFitToEyeFitResult3250(
            fit3250: PieceInHoleFitResult3250,
            roiLeft3250: Float,
            roiTop3250: Float
        ): EyeFitResult3250 {
            val globalPts3250 =
                fit3250.ptsLocal3250.map { p3250 ->
                    PointF(
                        p3250.x + roiLeft3250,
                        p3250.y + roiTop3250
                    )
                }

            val globalBox3250 =
                bboxOf3250(globalPts3250)
                    ?: RectF()

            val final3250 =
                PolyArcFilFit3250.FinalFilFit3250(
                    eye3250 =
                        fit3250.eye3250.wireName3250,

                    fittedFilLocal3250 =
                        fit3250.ptsLocal3250,

                    fittedFilGlobal3250 =
                        globalPts3250,

                    bboxLocal3250 =
                        fit3250.bboxLocal3250,

                    bboxGlobal3250 =
                        globalBox3250,

                    centerLocal3250 =
                        PointF(
                            fit3250.bboxLocal3250.centerX(),
                            fit3250.bboxLocal3250.centerY()
                        ),

                    centerGlobal3250 =
                        PointF(
                            globalBox3250.centerX(),
                            globalBox3250.centerY()
                        ),

                    dx3250 =
                        fit3250.dx3250,

                    dy3250 =
                        fit3250.dy3250,

                    rotDeg3250 =
                        fit3250.rotDeg3250,

                    scale3250 =
                        fit3250.scale3250,

                    pxPerMm3250 =
                        fit3250.pxPerMm3250,

                    score3250 =
                        fit3250.coverage3250,

                    valid3250 =
                        fit3250.valid3250,

                    reason3250 =
                        fit3250.reason3250,

                    metricValid3250 =
                        fit3250.metricValid3250,

                    source3250 =
                        "piece_in_hole_fit"
                )

            val result3250 =
                PolyArcFilFit3250.Result3250(
                    dx3250 =
                        fit3250.dx3250,

                    dy3250 =
                        fit3250.dy3250,

                    thetaDeg3250 =
                        fit3250.rotDeg3250,

                    score3250 =
                        fit3250.coverage3250,

                    supportGlobal3250 =
                        fit3250.coverage3250,

                    supportTop3250 =
                        fit3250.topSupport3250,

                    supportBottom3250 =
                        fit3250.bottomSupport3250,

                    supportNasal3250 =
                        fit3250.nasalSupport3250,

                    supportTemporal3250 =
                        fit3250.temporalSupport3250,

                    medianDist3250 =
                        fit3250.medianDist3250,

                    p90Dist3250 =
                        fit3250.p90Dist3250,

                    maxGapDeg3250 = 0f,

                    accepted3250 =
                        fit3250.metricValid3250,

                    partial3250 =
                        fit3250.valid3250 &&
                                !fit3250.metricValid3250,

                    reason3250 =
                        fit3250.reason3250,

                    fittedFilLocal3250 =
                        fit3250.ptsLocal3250,

                    samples3250 =
                        emptyList(),

                    finalFilFit3250 =
                        final3250
                )

            val state3250 =
                when {
                    fit3250.metricValid3250 ->
                        DnpFitState3250.VALID_FIT

                    fit3250.valid3250 ->
                        DnpFitState3250.INVALID_BUT_DRAWABLE

                    fit3250.ptsLocal3250.size >= 8 ->
                        DnpFitState3250.NO_FIT_ESTIMATE

                    else ->
                        DnpFitState3250.NO_RESULT
                }

            return EyeFitResult3250(
                eyeLabel3250 =
                    fit3250.eye3250,

                state3250 =
                    state3250,

                result3250 =
                    result3250,

                finalFit3250 =
                    final3250,

                drawableLocal3250 =
                    fit3250.ptsLocal3250,

                metricGlobal3250 =
                    globalPts3250.takeIf {
                        fit3250.metricValid3250
                    },

                metricAllowed3250 =
                    fit3250.metricValid3250,

                pxPerMm3250 =
                    fit3250.pxPerMm3250.takeIf {
                        it.isFinite() &&
                                it > 1e-6f
                    },

                source3250 =
                    "piece_in_hole_fit",

                reason3250 =
                    fit3250.reason3250
            )
        }

        fun metricAuthorityFromPiece3250(
            fit3250: PieceInHoleFitResult3250,
            eyeFit3250: EyeFitResult3250
        ): MetricAuthority3250 {
            val scaleSource3250 = when (fit3250.status3250) {
                MetricAuthorityStatus3250.OFFICIAL_VALID -> "HBOX_XLINE_CORRESPONDENCE"
                MetricAuthorityStatus3250.SCALE_GUESS_ONLY -> "SEED_GUESS_ONLY"
                else -> "NO_SCALE_AUTHORITY"
            }
            val authority3250 = MetricAuthority3250(
                eye3250 = fit3250.eye3250,
                status3250 = fit3250.status3250,
                pxPerMmOfficial3250 = fit3250.pxPerMm3250,
                trace3250 = DnpStageTrace3250(
                    stage3250 = DnpPipelineStage3250.METRICS,
                    authority3250 = DnpAuthority3250.METRIC,
                    source3250 = "piece_in_hole_fit",
                    reason3250 = fit3250.reason3250
                )
            )
            Log.d(
                TAG,
                "METRIC_AUTHORITY3250[${fit3250.eye3250.wireName3250}] selectedSource=piece_in_hole_fit " +
                        "pxPerMmOfficial=${fmt33250(authority3250.pxPerMmOfficial3250)} fitState=${eyeFit3250.state3250} " +
                        "metricStatus=${authority3250.status3250} scaleSource=$scaleSource3250 " +
                        "official=${fit3250.metricValid3250} reason=${fit3250.reason3250}"
            )
            Log.d(
                TAG,
                "FIT_AUTHORITY_SINGLE_PATH3250[${fit3250.eye3250.wireName3250}] " +
                        "selected=piece_in_hole_fit scaleSource=$scaleSource3250 " +
                        "official=${fit3250.metricValid3250} status=${authority3250.status3250} reason=${fit3250.reason3250}"
            )
            return authority3250
        }


        val eyeFitResultRunOd3250 = pieceFitToEyeFitResult3250(
            fit3250 = pieceFitOd3250,
            roiLeft3250 = edgePackOd3250.roiRectGlobal3250.left.toFloat(),
            roiTop3250 = edgePackOd3250.roiRectGlobal3250.top.toFloat()
        )
        val eyeFitResultRunOi3250 = pieceFitToEyeFitResult3250(
            fit3250 = pieceFitOi3250,
            roiLeft3250 = edgePackOi3250.roiRectGlobal3250.left.toFloat(),
            roiTop3250 = edgePackOi3250.roiRectGlobal3250.top.toFloat()
        )
        val metricAuthorityOd3250 =
            metricAuthorityFromPiece3250(pieceFitOd3250, eyeFitResultRunOd3250)
        val metricAuthorityOi3250 =
            metricAuthorityFromPiece3250(pieceFitOi3250, eyeFitResultRunOi3250)

        val polyArcFitOd3250 = eyeFitResultRunOd3250.result3250
        val polyArcFitOi3250 = eyeFitResultRunOi3250.result3250
        val baseFit3250 = FitPack3250(
            pxPerMmFaceD = roiSrc.pxPerMmGuessFace.toDouble(),
            pxPerMmOd3250 = Float.NaN,
            pxPerMmOi3250 = Float.NaN,
            placedOdUsed = null,
            placedOiUsed = null,
            fitSourceOd3250 = "piece_in_hole_fit",
            fitSourceOi3250 = "piece_in_hole_fit",
            oldDetectorUsed3250 = false,
            allowMirrorFallback3250 = false,
            dbgPath3250 = null
        )

        val finalFilFitOd3250 = polyArcFitOd3250.finalFilFit3250
        val finalFilFitOi3250 = polyArcFitOi3250.finalFilFit3250

        fun fmtRect3250(r3250: RectF?): String =
            if (r3250 == null) "{null}" else "{l=%.1f,t=%.1f,r=%.1f,b=%.1f,w=%.1f,h=%.1f}".format(
                Locale.US,
                r3250.left,
                r3250.top,
                r3250.right,
                r3250.bottom,
                r3250.width(),
                r3250.height()
            )

        fun logFinalFilFit3250(eye3250: String, f3250: PolyArcFilFit3250.FinalFilFit3250?) {
            if (f3250 == null) {
                Log.d(
                    TAG,
                    "FINAL_FIL_FIT3250[$eye3250] stage=fit source=piece_in_hole_fit reason=no_piece_fit fitState=NO_RESULT valid=false pts=0 bbox={null} dx=0 dy=0 rot=0 scale=1 pxmm=NaN score=0"
                )
                return
            }
            val fitState3250 = when {
                f3250.valid3250 && f3250.metricValid3250 -> "VALID_FIT"
                f3250.valid3250 -> "FIT_VISUAL_VALID"
                else -> "INVALID_BUT_DRAWABLE"
            }
            Log.d(
                TAG,
                "FINAL_FIL_FIT3250[$eye3250] stage=fit source=${f3250.source3250} reason=${f3250.reason3250} fitState=$fitState3250 valid=${f3250.valid3250} metricValid=${f3250.metricValid3250} " +
                        "pts=${f3250.fittedFilGlobal3250.size} bbox=${fmtRect3250(f3250.bboxGlobal3250)} " +
                        "dx=${fmt13250(f3250.dx3250)} dy=${fmt13250(f3250.dy3250)} rot=${
                            fmt13250(
                                f3250.rotDeg3250
                            )
                        } " +
                        "scale=${fmt33250(f3250.scale3250)} pxmm=${fmt33250(f3250.pxPerMm3250)} " +
                        "score=${fmt33250(f3250.score3250)}"
            )
        }

        logFinalFilFit3250("OD", finalFilFitOd3250)
        logFinalFilFit3250("OI", finalFilFitOi3250)

        val finalOdValid3250 = finalFilFitOd3250?.valid3250 == true
        val finalOiValid3250 = finalFilFitOi3250?.valid3250 == true
        val metricStateOd3250 = DnpMetricsBuilder3250.stateFromFit3250(eyeFitResultRunOd3250)
        val metricStateOi3250 = DnpMetricsBuilder3250.stateFromFit3250(eyeFitResultRunOi3250)
        val metricStatusOd3250 = metricAuthorityOd3250.status3250.name
        val metricStatusOi3250 = metricAuthorityOi3250.status3250.name
        val finalOdMetricUsable3250 = eyeFitResultRunOd3250.metricAllowed3250
        val finalOiMetricUsable3250 = eyeFitResultRunOi3250.metricAllowed3250
        val officialPlacedOd3250 = eyeFitResultRunOd3250.metricGlobal3250
        val officialPlacedOi3250 = eyeFitResultRunOi3250.metricGlobal3250
        val sourceOd3250 = eyeFitResultRunOd3250.source3250
        val sourceOi3250 = eyeFitResultRunOi3250.source3250
        // -------------------------------------------------------------
// ESCALA MÉTRICA FINAL DESDE V8.
//
// V8 ya encontró los dos límites físicos FIRST enfrentados
// y ya calculó:
//
//      px/mm = widthPx / HBOX_mm
//
// Desde acá la escala queda CONGELADA.
// Piece conserva solamente la pose/geometría final.
// -------------------------------------------------------------

        val v8PairOdForMetrics3250 =
            radialHoleSelectionOd3250
                .arcLimitsAudit3250
                ?.localV8SelectedPair3250
                ?.takeIf {
                    it.locallySupported3250 &&
                            it.widthPx3250.isFinite() &&
                            it.widthPx3250 > 1f &&
                            it.pxPerMm3250.isFinite() &&
                            it.pxPerMm3250 > 1e-6f
                }

        val v8PairOiForMetrics3250 =
            radialHoleSelectionOi3250
                .arcLimitsAudit3250
                ?.localV8SelectedPair3250
                ?.takeIf {
                    it.locallySupported3250 &&
                            it.widthPx3250.isFinite() &&
                            it.widthPx3250 > 1f &&
                            it.pxPerMm3250.isFinite() &&
                            it.pxPerMm3250 > 1e-6f
                }

        val pxPerMmOdForMetrics3250 =
            v8PairOdForMetrics3250
                ?.pxPerMm3250
                ?.takeIf {
                    eyeFitResultRunOd3250.metricAllowed3250
                }
                ?: Float.NaN

        val pxPerMmOiForMetrics3250 =
            v8PairOiForMetrics3250
                ?.pxPerMm3250
                ?.takeIf {
                    eyeFitResultRunOi3250.metricAllowed3250
                }
                ?: Float.NaN

        val metricScaleSourceOd3250 =
            if (pxPerMmOdForMetrics3250.isFinite()) {
                "V8_FIRST_COMMON_Y_HBOX"
            } else {
                "NO_SCALE_AUTHORITY"
            }

        val metricScaleSourceOi3250 =
            if (pxPerMmOiForMetrics3250.isFinite()) {
                "V8_FIRST_COMMON_Y_HBOX"
            } else {
                "NO_SCALE_AUTHORITY"
            }

        Log.d(
            TAG,
            "METRIC_V8_SCALE3250 " +
                    "odWidth=${v8PairOdForMetrics3250?.widthPx3250 ?: Float.NaN} " +
                    "oiWidth=${v8PairOiForMetrics3250?.widthPx3250 ?: Float.NaN} " +
                    "odPxmm=$pxPerMmOdForMetrics3250 " +
                    "oiPxmm=$pxPerMmOiForMetrics3250"
        )
        val hasEyeScaleForMetrics3250 =
            (pxPerMmOdForMetrics3250.isFinite() && pxPerMmOdForMetrics3250 > 1e-6f) ||
                    (pxPerMmOiForMetrics3250.isFinite() && pxPerMmOiForMetrics3250 > 1e-6f)
        val legacyPxPerMmFaceD3250 = when {
            baseFit3250.pxPerMmFaceD.isFinite() && baseFit3250.pxPerMmFaceD > 1e-6 -> baseFit3250.pxPerMmFaceD
            pxPerMmOdForMetrics3250.isFinite() && pxPerMmOdForMetrics3250 > 1e-6f -> pxPerMmOdForMetrics3250.toDouble()
            pxPerMmOiForMetrics3250.isFinite() && pxPerMmOiForMetrics3250 > 1e-6f -> pxPerMmOiForMetrics3250.toDouble()
            else -> Double.NaN
        }
        Log.d(
            TAG,
            "METRIC_FALLBACK_65_AUDIT3250 metricSource=${if (hasEyeScaleForMetrics3250) "FINAL_FIT_PXMM_BY_EYE" else "NO_FIT_PXMM"} " +
                    "official=${metricStateOd3250.official3250 || metricStateOi3250.official3250} fallback65Used=false " +
                    "metricStatusOD=$metricScaleSourceOd3250 metricStatusOI=$metricScaleSourceOi3250 " +
                    "pxmmGuessUsedAsTruth=false basePxmm=${fmt33250(baseFit3250.pxPerMmFaceD.toFloat())} " +
                    "legacyPxmm=${fmt33250(legacyPxPerMmFaceD3250.toFloat())} odPxmm=$pxPerMmOdForMetrics3250 oiPxmm=$pxPerMmOiForMetrics3250"
        )
        Log.d(
            TAG,
            "METRIC_SCALE_SOURCE3250[OD] pxmm=${fmt33250(pxPerMmOdForMetrics3250)} src=$metricScaleSourceOd3250"
        )
        Log.d(
            TAG,
            "METRIC_SCALE_SOURCE3250[OI] pxmm=${fmt33250(pxPerMmOiForMetrics3250)} src=$metricScaleSourceOi3250"
        )
        Log.d(
            TAG,
            "METRIC_SCALE_LEGACY3250 pxPerMmFaceD=${fmt33250(legacyPxPerMmFaceD3250.toFloat())} usedForMetrics=false"
        )
        val oldDetectorUsedForOfficial3250 = false
        val fit = baseFit3250.copy(
            pxPerMmFaceD = legacyPxPerMmFaceD3250,
            pxPerMmOd3250 = pxPerMmOdForMetrics3250,
            pxPerMmOi3250 = pxPerMmOiForMetrics3250,
            placedOdUsed = officialPlacedOd3250,
            placedOiUsed = officialPlacedOi3250,
            finalBottomOdYpx3250 = if (finalOdMetricUsable3250) finalFilFitOd3250?.bboxGlobal3250?.bottom else bottomYFromPlaced3250(
                officialPlacedOd3250
            ),
            finalBottomOiYpx3250 = if (finalOiMetricUsable3250) finalFilFitOi3250?.bboxGlobal3250?.bottom else bottomYFromPlaced3250(
                officialPlacedOi3250
            ),
            fitSourceOd3250 = sourceOd3250,
            fitSourceOi3250 = sourceOi3250,
            metricStatusOd3250 = metricStatusOd3250,
            metricStatusOi3250 = metricStatusOi3250,
            metricReasonOd3250 = metricStateOd3250.reason3250,
            metricReasonOi3250 = metricStateOi3250.reason3250,
            oldDetectorUsed3250 = oldDetectorUsedForOfficial3250,
            allowMirrorFallback3250 = false
        )

        Log.d(
            TAG,
            "FITPACK_SOURCE_SINGLE_PATH3250 stage=metrics source=piece_in_hole_fit reason=fitpack_from_piece_in_hole_fit fitStateOD=${eyeFitResultRunOd3250.state3250} fitStateOI=${eyeFitResultRunOi3250.state3250} od=$sourceOd3250 oi=$sourceOi3250 oldDetectorUsed=$oldDetectorUsedForOfficial3250 " +
                    "odValid=$finalOdValid3250 oiValid=$finalOiValid3250 " +
                    "odState=${eyeFitResultRunOd3250.state3250} oiState=${eyeFitResultRunOi3250.state3250}"
        )
        Log.d(
            TAG,
            "METRICS_STATUS3250 side=OD stage=metrics source=$sourceOd3250 reason=${metricStateOd3250.reason3250} fitState=${metricStateOd3250.fitState3250} fitValid=$finalOdValid3250 metricStatus=$metricStatusOd3250 official=${metricStateOd3250.official3250}"
        )
        Log.d(
            TAG,
            "METRICS_STATUS3250 side=OI stage=metrics source=$sourceOi3250 reason=${metricStateOi3250.reason3250} fitState=${metricStateOi3250.fitState3250} fitValid=$finalOiValid3250 metricStatus=$metricStatusOi3250 official=${metricStateOi3250.official3250}"
        )

        // ============================================================
// PIECE = AUDITORIA
// V9 = POSE FINAL EXPERIMENTAL
// ============================================================

// ------------------------------------------------------------
// 1. Métricas del camino actual PieceInHole.
// Se conservan para comparación y para guardar su render.
// ------------------------------------------------------------
        val metricsPiece3250 =
            DnpFaceMetrics3250.computeMetrics3250(
                stillBmp = stillBmp,
                pm = pm,
                fit = fit,
                pupilSrc = pm.pupilPick.src,
                hboxFilMm3250 = filHboxMm,
                filOverInnerMmPerSide3250 = filOverInnerMmPerSide
            )
// ============================================================
// V9 = POSE INICIAL
// DEBUGPIECE = REFINAMIENTO RÍGIDO FINAL DE Y + ROTACIÓN
// ============================================================

// ------------------------------------------------------------
// V9 ya no necesita ser STRONG como pose final.
//
// V9 solamente debe entregar:
// - una geometría válida;
// - escala válida;
// - FIL transformado.
//
// La validación final de la pose la hace corrV9Rigid...
// usando TOP + BOTTOM y manteniendo X/escala bloqueados.
// ------------------------------------------------------------
        val v9Ready3250 =
            v9FitOd3250.available3250 &&
                    v9FitOi3250.available3250 &&

                    v9FitOd3250.pxPerMm3250.isFinite() &&
                    v9FitOd3250.pxPerMm3250 > 0.1f &&

                    v9FitOi3250.pxPerMm3250.isFinite() &&
                    v9FitOi3250.pxPerMm3250 > 0.1f &&

                    v9FitOd3250.transformedFilPtsPx3250.size >= 16 &&
                    v9FitOi3250.transformedFilPtsPx3250.size >= 16 &&

                    corrV9RigidOd3250.valid3250 &&
                    corrV9RigidOi3250.valid3250 &&

                    corrV9RigidOd3250.ptsLocal3250.size >= 16 &&
                    corrV9RigidOi3250.ptsLocal3250.size >= 16


// ------------------------------------------------------------
// V9 + refinamiento rígido vienen ROI-LOCAL.
//
// IMPORTANTE:
// corrV9Rigid...ptsLocal ya contiene:
//
//   pose V9
//      +
//   corrección residual Y + ROT
//
// NO aplicar ninguna otra rotación ni desplazamiento.
// Sólo pasar ROI-LOCAL -> GLOBAL.
// ------------------------------------------------------------
        val v9PlacedOdGlobal3250 =
            if (v9Ready3250) {

                corrV9RigidOd3250.ptsLocal3250.map { p3250 ->
                    PointF(
                        p3250.x +
                                edgePackOd3250.roiRectGlobal3250.left.toFloat(),

                        p3250.y +
                                edgePackOd3250.roiRectGlobal3250.top.toFloat()
                    )
                }

            } else {
                null
            }


        val v9PlacedOiGlobal3250 =
            if (v9Ready3250) {

                corrV9RigidOi3250.ptsLocal3250.map { p3250 ->
                    PointF(
                        p3250.x +
                                edgePackOi3250.roiRectGlobal3250.left.toFloat(),

                        p3250.y +
                                edgePackOi3250.roiRectGlobal3250.top.toFloat()
                    )
                }

            } else {
                null
            }

        val finalNasalIndexOd3250 =
            v9PlacedOdGlobal3250
                ?.indices
                ?.maxByOrNull { index3250 ->
                    v9PlacedOdGlobal3250[index3250].x
                }

        val finalNasalIndexOi3250 =
            v9PlacedOiGlobal3250
                ?.indices
                ?.minByOrNull { index3250 ->
                    v9PlacedOiGlobal3250[index3250].x
                }

        val finalNasalOd3250 =
            finalNasalIndexOd3250?.let { index3250 ->
                v9PlacedOdGlobal3250?.get(index3250)
            }

        val finalNasalOi3250 =
            finalNasalIndexOi3250?.let { index3250 ->
                v9PlacedOiGlobal3250?.get(index3250)
            }

        val finalNasalDeltaY3250 =
            if (
                finalNasalOd3250 != null &&
                finalNasalOi3250 != null
            ) {
                finalNasalOi3250.y -
                        finalNasalOd3250.y
            } else {
                Float.NaN
            }

        val finalNasalGapXPx3250 =
            if (
                finalNasalOd3250 != null &&
                finalNasalOi3250 != null
            ) {
                finalNasalOi3250.x -
                        finalNasalOd3250.x
            } else {
                Float.NaN
            }

        Log.d(
            TAG,
            "BRIDGE_FINAL_HBOX_NASAL3250 " +
                    "odIndex=${finalNasalIndexOd3250 ?: -1} " +
                    "odXY=$finalNasalOd3250 " +
                    "oiIndex=${finalNasalIndexOi3250 ?: -1} " +
                    "oiXY=$finalNasalOi3250 " +
                    "deltaYpx=${fmt33250(finalNasalDeltaY3250)} " +
                    "gapXpx=${fmt33250(finalNasalGapXPx3250)}"
        )
// ------------------------------------------------------------
// Log del contrato final.
//
// rotFinal = rotación V9 inicial + corrección residual rígida.
// ------------------------------------------------------------
        Log.d(
            TAG,
            "V9_FINAL_RIGID_POSE3250 " +

                    "odV9Rot=${fmt13250(v9FitOd3250.rotationDeg3250)} " +
                    "odResidualRot=${fmt13250(corrV9RigidOd3250.rotDeg3250)} " +
                    "odFinalRot=${fmt13250(
                        v9FitOd3250.rotationDeg3250 +
                                corrV9RigidOd3250.rotDeg3250
                    )} " +
                    "odResidualDy=${fmt13250(corrV9RigidOd3250.dy3250)} " +

                    "oiV9Rot=${fmt13250(v9FitOi3250.rotationDeg3250)} " +
                    "oiResidualRot=${fmt13250(corrV9RigidOi3250.rotDeg3250)} " +
                    "oiFinalRot=${fmt13250(
                        v9FitOi3250.rotationDeg3250 +
                                corrV9RigidOi3250.rotDeg3250
                    )} " +
                    "oiResidualDy=${fmt13250(corrV9RigidOi3250.dy3250)} " +

                    "ready=$v9Ready3250"
        )


// ------------------------------------------------------------
// FitPack final.
//
// La escala sigue siendo la calculada por V9.
// DebugPiece NO modifica escala.
//
// La geometría final sí es:
//
//        V9 + rigid Y/ROT
// ------------------------------------------------------------
        val fitV9Test3250 =
            if (
                v9Ready3250
            ) {

                fit.copy(

                    placedOdUsed =
                        v9PlacedOdGlobal3250,

                    placedOiUsed =
                        v9PlacedOiGlobal3250,

                    finalBottomOdYpx3250 =
                        bottomYFromPlaced3250(
                            v9PlacedOdGlobal3250
                        ),

                    finalBottomOiYpx3250 =
                        bottomYFromPlaced3250(
                            v9PlacedOiGlobal3250
                        ),

                    fitSourceOd3250 =
                        "v9_rigid_refined_pose_piece_scale",

                    fitSourceOi3250 =
                        "v9_rigid_refined_pose_piece_scale",

                    metricReasonOd3250 =
                        "v9_pose_plus_debugpiece_piece_pxmm",

                    metricReasonOi3250 =
                        "v9_pose_plus_debugpiece_piece_pxmm"
                )

            } else {
                null
            }

// ------------------------------------------------------------
// 5. Métricas calculadas desde pose V9 + escala Piece.
// ------------------------------------------------------------
        val metricsV9Test3250 =
            fitV9Test3250?.let { fitV93250 ->
                DnpFaceMetrics3250.computeMetrics3250(
                    stillBmp = stillBmp,
                    pm = pm,
                    fit = fitV93250,
                    pupilSrc = pm.pupilPick.src,
                    hboxFilMm3250 = filHboxMm,
                    filOverInnerMmPerSide3250 = filOverInnerMmPerSide
                )
            }
// ------------------------------------------------------------
// 6. Autoridad para ESTA PRUEBA.
//
// Si V9 está lista:
//   pantalla/resultados = V9.
//
// Si V9 falla:
//   fallback = Piece actual.
// ------------------------------------------------------------
        val fitForUi3250 =
            fit

        val metricsForUi3250 =
            metricsPiece3250

        Log.d(
            TAG,
            "V9_FINAL_SWITCH3250 " +
                    "v9Ready=$v9Ready3250 " +
                    "selected=${if (v9Ready3250) "V9_FROZEN_POSE" else "PIECE_FALLBACK"} " +
                    "odPxmmPiece=${fmt33250(metricsPiece3250.pxPerMmOd3250.toFloat())} " +
                    "oiPxmmPiece=${fmt33250(metricsPiece3250.pxPerMmOi3250.toFloat())} " +
                    "odPxmmV9=${fmt33250(metricsV9Test3250?.pxPerMmOd3250?.toFloat() ?: Float.NaN)} " +
                    "oiPxmmV9=${fmt33250(metricsV9Test3250?.pxPerMmOi3250?.toFloat() ?: Float.NaN)}"
        )

// ------------------------------------------------------------
// 7. Comparación de Y y métricas.
// Esto es justamente lo que queremos observar ahora.
// ------------------------------------------------------------
        if (metricsV9Test3250 != null) {
            Log.d(
                TAG,
                "V9_METRICS_COMPARE3250 " +
                        "pieceDnp=${fmtD3250(metricsPiece3250.dnpTotalMm)} " +
                        "v9Dnp=${fmtD3250(metricsV9Test3250.dnpTotalMm)} " +

                        "pieceHeightOD=${fmtD3250(metricsPiece3250.heightOdMm)} " +
                        "v9HeightOD=${fmtD3250(metricsV9Test3250.heightOdMm)} " +

                        "pieceHeightOI=${fmtD3250(metricsPiece3250.heightOiMm)} " +
                        "v9HeightOI=${fmtD3250(metricsV9Test3250.heightOiMm)} " +

                        "pieceBridge=${fmtD3250(metricsPiece3250.bridgeMm)} " +
                        "v9Bridge=${fmtD3250(metricsV9Test3250.bridgeMm)}"
            )
        }

        val dnpPupilDistPx3250 =
            if (pm.odOkReal && pm.oiOkReal) {
                abs(
                    pm.pupilOiDet.x -
                            pm.pupilOdDet.x
                ).toDouble()
            } else {
                Double.NaN
            }

        Log.d(
            TAG,
            String.format(
                Locale.US,
                "DNP_FINAL_AUTHORITY3250 source=%s pxmmOd=%.3f pxmmOi=%.3f pupilDistPx=%.1f dnpTotalMm=%.2f",
                if (v9Ready3250) {
                    "v9_frozen_pose"
                } else {
                    "piece_in_hole_fit_fallback"
                },
                metricsForUi3250.pxPerMmOd3250,
                metricsForUi3250.pxPerMmOi3250,
                dnpPupilDistPx3250,
                metricsForUi3250.dnpTotalMm
            )
        )

        try {
            roiSrc.rimSrcBmpToRecycle?.recycle()
        } catch (_: Throwable) {
        }

        stage?.onStage(R.string.dnp_stage_render)

// ============================================================
// ============================================================
// RENDER FINAL
// V9 se guarda cuando está listo.
// Piece se genera solamente como fallback si V9 no está disponible.
// ============================================================
        val finalUriStr3250 =
            if (v9Ready3250) {
                traceStage3250("render_v9_final") {
                    try {
                        DnpResultsRoiRenderer3250
                            .renderAndSaveFinalRois3250(
                                ctx = ctx,
                                stillBmp = stillBmp,
                                pm = pm,
                                fit = fitForUi3250,
                                metrics = metricsForUi3250,
                                orderId3250 = orderId3250
                            )
                    } catch (t: Throwable) {
                        Log.e(
                            TAG,
                            "RENDER_V9_FINAL3250 fail",
                            t
                        )
                        null
                    }
                }
            } else {
                traceStage3250("render_piece_fallback") {
                    try {
                        DnpResultsRoiRenderer3250
                            .renderAndSaveFinalRois3250(
                                ctx = ctx,
                                stillBmp = stillBmp,
                                pm = pm,
                                fit = fit,
                                metrics = metricsPiece3250,
                                orderId3250 = orderId3250
                            )
                    } catch (t: Throwable) {
                        Log.e(
                            TAG,
                            "RENDER_PIECE_FALLBACK3250 fail",
                            t
                        )
                        null
                    }
                }
            }

        Log.d(
            TAG,
            "RENDER_SINGLE3250 " +
                    "shown=$finalUriStr3250 " +
                    "authority=${if (v9Ready3250) "V9_FROZEN_POSE" else "PIECE_FALLBACK"}"
        )

        val finalAnnotated3250 =
            finalUriStr3250
                ?: fitForUi3250.dbgPath3250
                ?: savedUri.toString()

        logPipelineTimingSummary3250(
            totalMs3250 =
                android.os.SystemClock.elapsedRealtime() -
                        pipelineStartMs3250,
            timings3250 =
                pipelineTiming3250
        )

        stageTimingsLocal3250.set(null)

        return MeasureOut3250(
            originalUriStr =
                savedUri.toString(),

            dbgPath3250 =
                fitForUi3250.dbgPath3250,

            // RESULTADOS que verá/recibirá la app = V9.
            metrics =
                metricsForUi3250,

            // IMAGEN que verá la app = V9.
            finalAnnotatedUriStr3250 =
                finalAnnotated3250
        )

    }

    fun readTextFromUri(ctx: Context, uri: Uri): String? =
        try {
            ctx.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
        } catch (_: Throwable) {
            null
        }

    private data class TangentBreakCut3250(
        val cutIndex3250: Int,
        val angleDiffDeg3250: Float,
        val deltaDist3250: Float
    )

    private fun findTangentBreakCut3250(
        pts3250: List<PointF>,
        holeCenter3250: PointF,
        k3250: Int = 4
    ): TangentBreakCut3250? {
        val minFragmentPts3250 = 6
        if (pts3250.size < (k3250 * 2 + minFragmentPts3250)) return null
        var best3250: TangentBreakCut3250? = null
        var bestScore3250 = Float.NEGATIVE_INFINITY
        for (i3250 in k3250 until pts3250.size - k3250) {
            val beforeCount3250 = i3250 + 1
            val afterCount3250 = pts3250.size - i3250
            if (beforeCount3250 < minFragmentPts3250 || afterCount3250 < minFragmentPts3250) continue
            var confirmations3250 = 0
            var angleSum3250 = 0f
            var deltaSum3250 = 0f
            for (j3250 in (i3250 - 1)..(i3250 + 1)) {
                if (j3250 < k3250 || j3250 >= pts3250.size - k3250) continue
                val metric3250 = tangentBreakMetric3250(pts3250, holeCenter3250, j3250, k3250) ?: continue
                if (metric3250.angleDiffDeg3250 > 40f && metric3250.deltaDist3250 < -6f) {
                    confirmations3250++
                    angleSum3250 += metric3250.angleDiffDeg3250
                    deltaSum3250 += metric3250.deltaDist3250
                }
            }
            if (confirmations3250 < 2) continue
            val metric3250 = tangentBreakMetric3250(pts3250, holeCenter3250, i3250, k3250) ?: continue
            val avgAngle3250 = angleSum3250 / confirmations3250.coerceAtLeast(1)
            val avgDelta3250 = deltaSum3250 / confirmations3250.coerceAtLeast(1)
            val score3250 = avgAngle3250 + abs(avgDelta3250) * 2f
            if (score3250 > bestScore3250) {
                bestScore3250 = score3250
                best3250 = TangentBreakCut3250(
                    cutIndex3250 = i3250,
                    angleDiffDeg3250 = max(metric3250.angleDiffDeg3250, avgAngle3250),
                    deltaDist3250 = min(metric3250.deltaDist3250, avgDelta3250)
                )
            }
        }
        return best3250
    }

    private fun tangentBreakMetric3250(
        pts3250: List<PointF>,
        holeCenter3250: PointF,
        i3250: Int,
        k3250: Int
    ): TangentBreakCut3250? {
        val pBefore3250 = pts3250[i3250 - k3250]
        val p3250 = pts3250[i3250]
        val pAfter3250 = pts3250[i3250 + k3250]
        val beforeDx3250 = p3250.x - pBefore3250.x
        val beforeDy3250 = p3250.y - pBefore3250.y
        val afterDx3250 = pAfter3250.x - p3250.x
        val afterDy3250 = pAfter3250.y - p3250.y
        val beforeLen3250 = sqrt(beforeDx3250 * beforeDx3250 + beforeDy3250 * beforeDy3250)
        val afterLen3250 = sqrt(afterDx3250 * afterDx3250 + afterDy3250 * afterDy3250)
        if (beforeLen3250 < 2f || afterLen3250 < 2f) return null
        val aBefore3250 = atan2(beforeDy3250, beforeDx3250)
        val aAfter3250 = atan2(afterDy3250, afterDx3250)
        val angleDiff3250 = angleDiffDeg3250(aBefore3250, aAfter3250)
        val dBefore3250 = distPoints3250(pBefore3250, holeCenter3250)
        val dAfter3250 = distPoints3250(pAfter3250, holeCenter3250)
        return TangentBreakCut3250(
            cutIndex3250 = i3250,
            angleDiffDeg3250 = angleDiff3250,
            deltaDist3250 = dAfter3250 - dBefore3250
        )
    }

    private fun angleDiffDeg3250(a3250: Float, b3250: Float): Float {
        var d3250 = ((b3250 - a3250) * 180f / PI.toFloat()) % 360f
        if (d3250 < -180f) d3250 += 360f
        if (d3250 > 180f) d3250 -= 360f
        return abs(d3250)
    }

    private fun removeInteriorOrphanFragments3250(
        eyeLabel3250: String,
        input3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        holeCenter3250: PointF,
        roiW3250: Int,
        roiH3250: Int
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {
        if (input3250.isEmpty()) {
            Log.d(TAG, "POLY_ORPHAN_INTERIOR_SUMMARY3250[$eyeLabel3250] inputPolys=0 outputPolys=0 anchors=0 removed=0 usesFil=false")
            return input3250
        }
        val roiShort3250 = min(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val connectPx3250 = max(12f, roiShort3250 * 0.035f)
        val interiorRx3250 = max(46f, roiW3250 * 0.22f)
        val interiorRy3250 = max(34f, roiH3250 * 0.17f)
        data class PolyGeom3250(
            val id3250: Int,
            val poly3250: EdgeMapPolylineDebug3250.Polyline3250,
            val box3250: RectF,
            val center3250: PointF,
            val arc3250: Float,
            val spanX3250: Float,
            val spanY3250: Float,
            val continuity3250: Float,
            val gap3250: Float
        )
        val geoms3250 = input3250.mapIndexedNotNull { id3250, poly3250 ->
            val box3250 = bboxOf3250(poly3250.pointsLocal) ?: return@mapIndexedNotNull null
            val arc3250 = arcLengthPx3250(poly3250.pointsLocal)
            PolyGeom3250(
                id3250 = id3250,
                poly3250 = poly3250,
                box3250 = box3250,
                center3250 = PointF(box3250.centerX(), box3250.centerY()),
                arc3250 = arc3250,
                spanX3250 = box3250.width(),
                spanY3250 = box3250.height(),
                continuity3250 = continuityRatio3250(poly3250.pointsLocal),
                gap3250 = gapScore3250(poly3250.pointsLocal)
            )
        }
        val anchors3250 = geoms3250.filter { g3250 ->
            val longEnough3250 = g3250.arc3250 >= max(28f, roiShort3250 * 0.065f)
            val coherent3250 = g3250.continuity3250 >= 0.16f && g3250.gap3250 >= 0.07f
            val awayX3250 = abs(g3250.center3250.x - holeCenter3250.x) >= roiW3250 * 0.13f
            val awayY3250 = abs(g3250.center3250.y - holeCenter3250.y) >= roiH3250 * 0.09f
            val wallLike3250 = g3250.spanY3250 >= max(g3250.spanX3250 * 1.10f, roiShort3250 * 0.08f)
            val arcLike3250 = g3250.spanX3250 >= max(g3250.spanY3250 * 1.05f, roiShort3250 * 0.08f)
            longEnough3250 && coherent3250 && ((wallLike3250 && awayX3250) || (arcLike3250 && awayY3250))
        }
        if (anchors3250.isEmpty()) {
            Log.d(TAG, "POLY_ORPHAN_INTERIOR_SUMMARY3250[$eyeLabel3250] inputPolys=${input3250.size} outputPolys=${input3250.size} anchors=0 removed=0 usesFil=false reason=no_observed_anchors")
            return input3250
        }
        val out3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>(input3250.size)
        var removed3250 = 0
        for (g3250 in geoms3250) {
            val dx3250 = (g3250.center3250.x - holeCenter3250.x) / interiorRx3250
            val dy3250 = (g3250.center3250.y - holeCenter3250.y) / interiorRy3250
            val insideInterior3250 = dx3250 * dx3250 + dy3250 * dy3250 <= 1f
            val shortInterior3250 = g3250.arc3250 <= max(170f, roiShort3250 * 0.36f)
            val nearAnchor3250 = anchors3250.any { anchor3250 ->
                anchor3250.id3250 != g3250.id3250 &&
                        polylinesMinDistanceSampled3250(g3250.poly3250, anchor3250.poly3250, step3250 = 4) <= connectPx3250
            }
            val anchorSelf3250 = anchors3250.any { it.id3250 == g3250.id3250 }
            val remove3250 = insideInterior3250 && shortInterior3250 && !nearAnchor3250 && !anchorSelf3250
            if (remove3250) {
                removed3250++
                Log.d(
                    TAG,
                    "POLY_ORPHAN_INTERIOR3250[$eyeLabel3250] polyId=${g3250.id3250} " +
                            "center=${formatPointF3250(g3250.center3250)} arcLen=${fmt13250(g3250.arc3250)} " +
                            "nearestAnchorPx=>${fmt13250(connectPx3250)} reason=interior_not_connected_to_observed_rim usesFil=false"
                )
            } else {
                out3250 += g3250.poly3250
            }
        }
        Log.d(
            TAG,
            "POLY_ORPHAN_INTERIOR_SUMMARY3250[$eyeLabel3250] inputPolys=${input3250.size} outputPolys=${out3250.size} " +
                    "anchors=${anchors3250.size} removed=$removed3250 usesFil=false"
        )
        return out3250
    }

    private fun polylinesMinDistanceSampled3250(
        a3250: EdgeMapPolylineDebug3250.Polyline3250,
        b3250: EdgeMapPolylineDebug3250.Polyline3250,
        step3250: Int
    ): Float {
        var best3250 = Float.POSITIVE_INFINITY
        val stepA3250 = max(1, step3250)
        val stepB3250 = max(1, step3250)
        var i3250 = 0
        while (i3250 < a3250.pointsLocal.size) {
            val pa3250 = a3250.pointsLocal[i3250]
            var j3250 = 0
            while (j3250 < b3250.pointsLocal.size) {
                val pb3250 = b3250.pointsLocal[j3250]
                val dx3250 = pa3250.x - pb3250.x
                val dy3250 = pa3250.y - pb3250.y
                val d23250 = dx3250 * dx3250 + dy3250 * dy3250
                if (d23250 < best3250) best3250 = d23250
                j3250 += stepB3250
            }
            i3250 += stepA3250
        }
        return sqrt(best3250)
    }

    private fun buildPolylineFragment3250(
        parent3250: EdgeMapPolylineDebug3250.Polyline3250,
        ptsLocal3250: List<PointF>
    ): EdgeMapPolylineDebug3250.Polyline3250 {
        val ptsLocalCopy3250 = ptsLocal3250.map { PointF(it.x, it.y) }
        val globalByLocal3250 = parent3250.pointsLocal.zip(parent3250.pointsGlobal).associate {
            "${it.first.x}:${it.first.y}" to it.second
        }
        val ptsGlobalCopy3250 = ptsLocal3250.map { p3250 ->
            globalByLocal3250["${p3250.x}:${p3250.y}"]?.let { PointF(it.x, it.y) } ?: PointF(p3250.x, p3250.y)
        }
        val box3250 = bboxOf3250(ptsLocalCopy3250)
        val bbox3250 = if (box3250 != null) {
            Rect(
                box3250.left.roundToInt(),
                box3250.top.roundToInt(),
                box3250.width().roundToInt().coerceAtLeast(1),
                box3250.height().roundToInt().coerceAtLeast(1)
            )
        } else {
            Rect()
        }
        val perimeter3250 = arcLengthPx3250(ptsLocalCopy3250).toDouble()
        return EdgeMapPolylineDebug3250.Polyline3250(
            pointsLocal = ptsLocalCopy3250,
            pointsGlobal = ptsGlobalCopy3250,
            areaPx = 0.0,
            perimeterPx = perimeter3250,
            bboxLocal = bbox3250,
            pointCount = ptsLocalCopy3250.size
        )
    }

    private data class PrePolylineRole3250(
        val sector3250: String,
        val structural3250: Boolean,
        val priority3250: Int,
        val score3250: Float,
        val reason3250: String
    )

    private fun classifyPrePolylineRole3250(
        eyeLabel3250: String,
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        roiW3250: Int,
        roiH3250: Int
    ): PrePolylineRole3250 {
        val pts3250 = poly3250.pointsLocal
        val box3250 = bboxOf3250(pts3250)
            ?: return PrePolylineRole3250("NOISE", false, 0, 0f, "no_bbox")
        val roiShort3250 = min(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val roiLong3250 = max(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val arc3250 = arcLengthPx3250(pts3250)
        val spanX3250 = box3250.width()
        val spanY3250 = box3250.height()
        val spanMax3250 = max(spanX3250, spanY3250)
        val continuity3250 = continuityRatio3250(pts3250)
        val gap3250 = gapScore3250(pts3250)
        val centerX3250 = box3250.centerX()
        val centerY3250 = box3250.centerY()
        val touchesRoi3250 =
            box3250.left <= 1f || box3250.top <= 1f ||
                    box3250.right >= roiW3250 - 2f || box3250.bottom >= roiH3250 - 2f

        val tiny3250 = pts3250.size < 6 ||
                arc3250 < max(12f, roiShort3250 * 0.032f) ||
                spanMax3250 < max(7f, roiShort3250 * 0.020f)
        val incoherent3250 = continuity3250 < 0.12f || gap3250 < 0.05f
        val roiBorderNoise3250 = touchesRoi3250 && arc3250 < max(60f, roiShort3250 * 0.16f)
        val fullRoiLine3250 =
            (spanX3250 > roiW3250 * 0.82f && spanY3250 < roiShort3250 * 0.08f) ||
                    (spanY3250 > roiH3250 * 0.82f && spanX3250 < roiShort3250 * 0.08f)
        if (tiny3250 || incoherent3250 || roiBorderNoise3250 || fullRoiLine3250) {
            return PrePolylineRole3250("NOISE", false, 0, 0f, when {
                tiny3250 -> "tiny"
                incoherent3250 -> "weak_continuity"
                roiBorderNoise3250 -> "roi_border_noise"
                else -> "roi_scanline"
            })
        }

        val longEnough3250 = arc3250 >= max(18f, roiShort3250 * 0.045f)
        val horizontal3250 = spanX3250 >= max(roiShort3250 * 0.10f, spanY3250 * 1.10f)
        val vertical3250 = spanY3250 >= max(roiShort3250 * 0.10f, spanX3250 * 1.05f)
        val curved3250 = spanX3250 >= roiShort3250 * 0.055f &&
                spanY3250 >= roiShort3250 * 0.055f &&
                arc3250 >= spanMax3250 * 1.12f
        val score3250 = (
                (arc3250 / (roiLong3250 * 0.30f)).coerceIn(0f, 1f) * 0.45f +
                        continuity3250.coerceIn(0f, 1f) * 0.30f +
                        gap3250.coerceIn(0f, 1f) * 0.25f
                ).coerceIn(0f, 1f)
        val bottom3250 =
            longEnough3250 &&
                    (centerY3250 >= roiH3250 * 0.58f ||
                            box3250.bottom >= roiH3250 * 0.68f) &&
                    (horizontal3250 || curved3250)

        if (bottom3250) {
            return PrePolylineRole3250(
                "BOTTOM",
                true,
                4,
                score3250,
                "bottom_structural"
            )
        }

        val top3250 =
            longEnough3250 &&
                    (centerY3250 <= roiH3250 * 0.42f ||
                            box3250.top <= roiH3250 * 0.30f) &&
                    (horizontal3250 || curved3250) &&
                    arc3250 >= max(
                24f,
                roiShort3250 * 0.060f
            )

        if (top3250) {
            return PrePolylineRole3250(
                "TOP",
                true,
                1,
                score3250 * 0.85f,
                "top_candidate"
            )
        }

        val side3250 =
            longEnough3250 &&
                    (horizontal3250 || vertical3250 || curved3250)

        if (side3250) {
            val rightSide3250 =
                centerX3250 >= roiW3250 * 0.5f

            val sector3250 =
                when (eyeLabel3250.uppercase(Locale.US)) {
                    "OD" ->
                        if (rightSide3250) "NASAL" else "TEMPORAL"

                    "OI" ->
                        if (rightSide3250) "TEMPORAL" else "NASAL"

                    else ->
                        if (rightSide3250) "TEMPORAL" else "NASAL"
                }

            return PrePolylineRole3250(
                sector3250,
                true,
                3,
                score3250,
                "side_structural"
            )
        }

        return PrePolylineRole3250(
            "NOISE",
            false,
            0,
            score3250,
            "no_structural_shape"
        )
    }

    private fun filterExtractedPolylineNoise3250(
        eyeLabel3250: String,
        input3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        roiW3250: Int,
        roiH3250: Int
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {
        if (input3250.isEmpty()) {
            Log.d(
                TAG,
                "POLY_STRUCTURAL_FILTER3250[$eyeLabel3250] input=0 kept=0 dropped=0 usesFil=false"
            )
            return emptyList()
        }

        val kept3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>(input3250.size)
        var dropped3250 = 0

        input3250.forEachIndexed { polyId3250, poly3250 ->
            val role3250 =
                classifyPrePolylineRole3250(
                    eyeLabel3250 = eyeLabel3250,
                    poly3250 = poly3250,
                    roiW3250 = roiW3250,
                    roiH3250 = roiH3250
                )

            if (role3250.structural3250) {
                kept3250 += poly3250
            } else {
                dropped3250++
                Log.d(
                    TAG,
                    "POLY_STRUCTURAL_DROP3250[$eyeLabel3250] polyId=$polyId3250 " +
                            "sector=${role3250.sector3250} reason=${role3250.reason3250} " +
                            "score=${fmt33250(role3250.score3250)} usesFil=false"
                )
            }
        }

        Log.d(
            TAG,
            "POLY_STRUCTURAL_FILTER3250[$eyeLabel3250] " +
                    "input=${input3250.size} kept=${kept3250.size} dropped=$dropped3250 " +
                    "usesFil=false authority=ROI_GEOMETRY_ONLY"
        )

        return kept3250
    }

    private fun filterPeriocularInternalPolys3250(
        eyeLabel3250: String,
        input3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        protectedNasalFromAgws3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
        roiW3250: Int,
        roiH3250: Int,
        pupilLocal3250: PointF,
        eyeHardMaskU83250: ByteArray?,
        eyeSoftMaskU83250: ByteArray?,
        pxPerMmGuess3250: Float
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {
        if (input3250.isEmpty()) {
            Log.d(
                TAG,
                "PERIOCULAR_POLY_KILLER3250[$eyeLabel3250] input=0 kept=0 rejectedCore=0 rejectedRisk=0 rejectedNearPupil=0 protectedRimLike=0"
            )
            return emptyList()
        }

        val n3250 = roiW3250 * roiH3250
        val pxMm3250 = pxPerMmGuess3250.takeIf { it.isFinite() && it > 0f } ?: 5.0f
        val riskHalfW3250 = max(pxMm3250 * 23f, roiW3250 * 0.30f)
        val riskTop3250 = max(pxMm3250 * 14f, roiH3250 * 0.16f)
        val riskBottom3250 = max(pxMm3250 * 11f, roiH3250 * 0.13f)
        val pupilRx3250 = max(pxMm3250 * 15f, roiW3250 * 0.17f)
        val pupilRy3250 = max(pxMm3250 * 9f, roiH3250 * 0.10f)

        val riskBox3250 = RectF(
            (pupilLocal3250.x - riskHalfW3250).coerceIn(0f, roiW3250.toFloat()),
            (pupilLocal3250.y - riskTop3250).coerceIn(0f, roiH3250.toFloat()),
            (pupilLocal3250.x + riskHalfW3250).coerceIn(0f, roiW3250.toFloat()),
            (pupilLocal3250.y + riskBottom3250).coerceIn(0f, roiH3250.toFloat())
        )

        fun maskHit3250(p3250: PointF): Boolean {
            val mask3250 = eyeHardMaskU83250 ?: return false
            if (mask3250.size < n3250) return false
            val x3250 = p3250.x.roundToInt()
            val y3250 = p3250.y.roundToInt()
            if (x3250 !in 0 until roiW3250 || y3250 !in 0 until roiH3250) return false
            return (mask3250[y3250 * roiW3250 + x3250].toInt() and 0xFF) != 0
        }
        fun softMaskHit3250(p3250: PointF): Boolean {
            val mask3250 = eyeSoftMaskU83250 ?: return false
            if (mask3250.size < n3250) return false

            val x3250 = p3250.x.roundToInt()
            val y3250 = p3250.y.roundToInt()

            if (x3250 !in 0 until roiW3250 || y3250 !in 0 until roiH3250) {
                return false
            }

            return (mask3250[y3250 * roiW3250 + x3250].toInt() and 0xFF) != 0
        }
        var rejectedCore3250 = 0
        var rejectedRisk3250 = 0
        var rejectedNearPupil3250 = 0
        var rejectedBrow3250 = 0
        var protectedRimLike3250 = 0
        var protectedAgwsNasal3250 = 0

        val kept3250 = input3250.filterIndexed { idx3250, poly3250 ->
            val pts3250 = poly3250.pointsLocal
            val box3250 = bboxOf3250(pts3250)
            val protectedAgwsNasalLocal3250 = protectedNasalFromAgws3250.any { it === poly3250 }
            if (protectedAgwsNasalLocal3250) {
                val hardVeto3250 = pts3250.any { maskHit3250(it) }
                if (!hardVeto3250 && pts3250.isNotEmpty()) {
                    protectedAgwsNasal3250++
                    return@filterIndexed true
                }
                rejectedCore3250++
                Log.d(
                    TAG,
                    "PERIOCULAR_POLY_REJECT3250[$eyeLabel3250] polyId=$idx3250 " +
                            "reason=protected_agws_nasal_hard_veto bbox=${formatRectF3250(box3250)}"
                )
                return@filterIndexed false
            }
            if (pts3250.size < 6 || box3250 == null) return@filterIndexed false

            val arc3250 = arcLengthPx3250(pts3250)
            val spanX3250 = box3250.width()
            val spanY3250 = box3250.height()
            val centerX3250 = box3250.centerX()
            val centerY3250 = box3250.centerY()

            var riskCount3250 = 0
            var coreCount3250 = 0
            var nearPupilCount3250 = 0
            var browCount3250 = 0

            pts3250.forEach { p3250 ->
                val inRisk3250 = riskBox3250.contains(p3250.x, p3250.y)
                if (inRisk3250) riskCount3250++

                if (inRisk3250 && maskHit3250(p3250)) coreCount3250++

                if (softMaskHit3250(p3250)) browCount3250++

                val dx3250 = (p3250.x - pupilLocal3250.x) / pupilRx3250
                val dy3250 = (p3250.y - pupilLocal3250.y) / pupilRy3250
                if (dx3250 * dx3250 + dy3250 * dy3250 <= 1f) nearPupilCount3250++
            }
            val denom3250 = pts3250.size.coerceAtLeast(1).toFloat()
            val riskRatio3250 = riskCount3250 / denom3250
            val coreRatio3250 = coreCount3250 / denom3250
            val nearPupilRatio3250 = nearPupilCount3250 / denom3250
            val browRatio3250 = browCount3250 / denom3250

            val lateralWall3250 =
                (centerX3250 <= roiW3250 * 0.24f || centerX3250 >= roiW3250 * 0.76f) &&
                        spanY3250 >= max(spanX3250 * 1.15f, pxMm3250 * 8f) &&
                        arc3250 >= pxMm3250 * 10f

            val bottomArc3250 =
                centerY3250 >= pupilLocal3250.y + pxMm3250 * 9f &&
                        spanX3250 >= max(spanY3250 * 1.20f, pxMm3250 * 9f) &&
                        arc3250 >= pxMm3250 * 10f

            val wideRimSpan3250 =
                spanX3250 >= roiW3250 * 0.44f &&
                        arc3250 >= roiW3250 * 0.34f

            // Protección TOP puramente geométrica/anatómica: no usa FIL, HBOX, VBOX ni V10.
            // Caso observado OD: una curva superior larga y horizontal estaba siendo
            // eliminada por brow_soft_poly_veto sólo por solaparse con la máscara de ceja.
            // Exigimos un arco MUY ancho y con excursión vertical contenida para no
            // rescatar cejas/laterales más irregulares.
            val topRimArc3250 =
                centerY3250 < pupilLocal3250.y &&
                        spanX3250 >= roiW3250 * 0.55f &&
                        spanX3250 >= spanY3250 * 2.00f &&
                        arc3250 >= roiW3250 * 0.50f

            val protectedRimLike3250Local =
                lateralWall3250 || bottomArc3250 || wideRimSpan3250 || topRimArc3250
            val protectedFromBrowKill3250 =
                lateralWall3250 || bottomArc3250 || topRimArc3250

            val upperBrowBand3250 =
                centerY3250 <= pupilLocal3250.y - max(pxMm3250 * 3.0f, roiH3250 * 0.035f)

            val browHorizontalShape3250 =
                spanX3250 >= max(pxMm3250 * 2.2f, 12f) &&
                        spanX3250 > spanY3250 * 1.65f &&
                        arc3250 >= max(pxMm3250 * 2.5f, 14f)

            val browLikePoly3250 =
                browRatio3250 >= 0.35f &&
                        upperBrowBand3250 &&
                        browHorizontalShape3250

            val centralInternalArc3250 =
                abs(centerX3250 - pupilLocal3250.x) <= max(pxMm3250 * 18f, roiW3250 * 0.22f) &&
                        centerY3250 >= pupilLocal3250.y - max(pxMm3250 * 14f, roiH3250 * 0.16f) &&
                        centerY3250 <= pupilLocal3250.y + max(pxMm3250 * 11f, roiH3250 * 0.13f) &&
                        spanX3250 >= spanY3250 * 1.15f

            val rejectCore3250 =
                coreRatio3250 >= 0.10f && !protectedRimLike3250Local

            val rejectNearPupil3250 =
                nearPupilRatio3250 >= 0.32f && !protectedRimLike3250Local

            val rejectRisk3250 =
                riskRatio3250 >= 0.58f &&
                        centralInternalArc3250 &&
                        !protectedRimLike3250Local

            val rejectBrow3250 =
                browLikePoly3250 && !protectedFromBrowKill3250

            val reject3250 =
                rejectCore3250 ||
                        rejectNearPupil3250 ||
                        rejectRisk3250 ||
                        rejectBrow3250

            if (reject3250) {
                when {
                    rejectCore3250 -> rejectedCore3250++
                    rejectNearPupil3250 -> rejectedNearPupil3250++
                    rejectBrow3250 -> rejectedBrow3250++
                    else -> rejectedRisk3250++
                }
                Log.d(
                    TAG,
                    "PERIOCULAR_POLY_REJECT3250[$eyeLabel3250] polyId=$idx3250 " +
                            "reason=${when {
                                rejectCore3250 -> "eye_core_overlap"
                                rejectNearPupil3250 -> "near_pupil_internal_arc"
                                rejectBrow3250 -> "brow_soft_poly_veto"
                                else -> "periocular_internal_arc"
                            }} " +
                            "riskRatio=${fmt33250(riskRatio3250)} coreRatio=${fmt33250(coreRatio3250)} " +
                            "nearPupilRatio=${fmt33250(nearPupilRatio3250)} browRatio=${fmt33250(browRatio3250)} " +
                            "bbox=${formatRectF3250(box3250)} arc=${fmt13250(arc3250)} " +
                            "spanX=${fmt13250(spanX3250)} spanY=${fmt13250(spanY3250)}"
                )
                false
            } else {
                if (protectedRimLike3250Local && riskRatio3250 > 0.20f) protectedRimLike3250++
                true
            }
        }

        Log.d(
            TAG,
            "PERIOCULAR_POLY_KILLER3250[$eyeLabel3250] input=${input3250.size} kept=${kept3250.size} " +
                    "rejectedCore=$rejectedCore3250 rejectedRisk=$rejectedRisk3250 " +
                    "rejectedNearPupil=$rejectedNearPupil3250 rejectedBrow=$rejectedBrow3250 " +
                    "protectedRimLike=$protectedRimLike3250 " +
                    "protectedNasalFromAgws=$protectedAgwsNasal3250 " +
                    "riskBox=${formatRectF3250(riskBox3250)} pxmm=${fmt13250(pxMm3250)}"
        )
        return kept3250
    }

    private fun filterPreSeedLineEvidence3250(
        eyeLabel3250: String,
        input3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        roiW3250: Int,
        roiH3250: Int,
        pupilLocal3250: PointF
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {
        if (input3250.isEmpty()) {
            Log.d(TAG, "PRESEED_LINE_EVIDENCE3250[$eyeLabel3250] input=0 strongKept=0 tinyDroppedNoSupport=0 tinyKeptEyeglassSupport=0 finalKept=0 removedNearPupil=0 removedWeakLine=0")
            return emptyList()
        }

        val roiShort3250 = min(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)

        val minArcPx3250 = max(14f, roiShort3250 * 0.035f)
        val minSpanPx3250 = max(10f, roiShort3250 * 0.025f)

        val pupilRx3250 = max(22f, roiShort3250 * 0.075f)
        val pupilRy3250 = max(16f, roiShort3250 * 0.055f)

        var strongKept3250 = 0
        var tinyDroppedNoSupport3250 = 0
        val tinyKeptEyeglassSupport3250 = 0
        var removedNearPupil3250 = 0
        var removedWeakLine3250 = 0

        val kept3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        input3250.forEachIndexed { polyId3250, poly3250 ->
            val pts3250 = poly3250.pointsLocal
            val box3250 = bboxOf3250(pts3250)
            if (box3250 == null) {
                tinyDroppedNoSupport3250++
                Log.d(
                    TAG,
                    "PRESEED_TINY_DROP_NO_EYEGLASS3250[$eyeLabel3250] polyId=$polyId3250 " +
                            "arcLen=NaN bbox={null} support=false reason=tiny_without_eyeglass_support"
                )
                return@forEachIndexed
            }

            val arc3250 = arcLengthPx3250(pts3250)
            val span3250 = max(box3250.width(), box3250.height())
            val tiny3250 = pts3250.size < 6 || arc3250 < minArcPx3250 || span3250 < minSpanPx3250

            if (tiny3250) {
                tinyDroppedNoSupport3250++
                Log.d(
                    TAG,
                    "PRESEED_TINY_DROP_GEOMETRY3250[$eyeLabel3250] polyId=$polyId3250 " +
                            "arcLen=${fmt13250(arc3250)} bbox=${formatRectF3250(box3250)} support=false " +
                            "reason=tiny_without_geometry_support"
                )
                return@forEachIndexed
            }

            val center3250 = rectCenter3250(box3250)
            if (center3250 != null) {
                val dx3250 = (center3250.x - pupilLocal3250.x) / pupilRx3250
                val dy3250 = (center3250.y - pupilLocal3250.y) / pupilRy3250
                val nearPupil3250 = dx3250 * dx3250 + dy3250 * dy3250 <= 1f

                if (nearPupil3250 && arc3250 < minArcPx3250 * 1.8f) {
                    removedNearPupil3250++
                    return@forEachIndexed
                }
            }

            val continuity3250 = continuityRatio3250(pts3250)
            val gap3250 = gapScore3250(pts3250)

            if (continuity3250 < 0.22f || gap3250 < 0.10f) {
                removedWeakLine3250++
                return@forEachIndexed
            }

            strongKept3250++
            kept3250 += poly3250
        }

        Log.d(
            TAG,
            "PRESEED_LINE_EVIDENCE3250[$eyeLabel3250] input=${input3250.size} " +
                    "strongKept=$strongKept3250 tinyDroppedNoSupport=$tinyDroppedNoSupport3250 " +
                    "tinyKeptEyeglassSupport=$tinyKeptEyeglassSupport3250 finalKept=${kept3250.size} " +
                    "removedNearPupil=$removedNearPupil3250 removedWeakLine=$removedWeakLine3250"
        )

        return kept3250
    }

    private fun preSeedPointInsidePolygon3250(
        x3250: Float,
        y3250: Float,
        poly3250: List<PointF>
    ): Boolean {
        if (poly3250.size < 3) return false

        var inside3250 = false
        var j3250 = poly3250.size - 1

        for (i3250 in poly3250.indices) {
            val pi3250 = poly3250[i3250]
            val pj3250 = poly3250[j3250]

            val crosses3250 = (pi3250.y > y3250) != (pj3250.y > y3250)
            if (crosses3250) {
                val xCross3250 =
                    (pj3250.x - pi3250.x) * (y3250 - pi3250.y) /
                            ((pj3250.y - pi3250.y) + 0.000001f) + pi3250.x

                if (x3250 < xCross3250) inside3250 = !inside3250
            }

            j3250 = i3250
        }

        return inside3250
    }

    private fun preSeedDistanceToPolylinePx3250(
        x3250: Float,
        y3250: Float,
        poly3250: List<PointF>
    ): Float {
        if (poly3250.isEmpty()) return Float.POSITIVE_INFINITY

        var best3250 = Float.POSITIVE_INFINITY

        for (i3250 in poly3250.indices) {
            val a3250 = poly3250[i3250]
            val b3250 = poly3250[(i3250 + 1) % poly3250.size]
            val d3250 = preSeedDistancePointSegmentPx3250(x3250, y3250, a3250, b3250)
            if (d3250 < best3250) best3250 = d3250
        }

        return best3250
    }

    private fun preSeedDistancePointSegmentPx3250(
        x3250: Float,
        y3250: Float,
        a3250: PointF,
        b3250: PointF
    ): Float {
        val vx3250 = b3250.x - a3250.x
        val vy3250 = b3250.y - a3250.y
        val wx3250 = x3250 - a3250.x
        val wy3250 = y3250 - a3250.y

        val len23250 = vx3250 * vx3250 + vy3250 * vy3250

        if (len23250 <= 0.000001f) {
            val dx3250 = x3250 - a3250.x
            val dy3250 = y3250 - a3250.y
            return sqrt(dx3250 * dx3250 + dy3250 * dy3250)
        }

        val t3250 = ((wx3250 * vx3250 + wy3250 * vy3250) / len23250).coerceIn(0f, 1f)

        val px3250 = a3250.x + t3250 * vx3250
        val py3250 = a3250.y + t3250 * vy3250

        val dx3250 = x3250 - px3250
        val dy3250 = y3250 - py3250

        return sqrt(dx3250 * dx3250 + dy3250 * dy3250)
    }
    private fun isPngBytes3250(bytes: ByteArray): Boolean {
        if (bytes.size < 8) return false
        return (bytes[0].toInt() and 0xFF) == 0x89 &&
                bytes[1].toInt() == 'P'.code &&
                bytes[2].toInt() == 'N'.code &&
                bytes[3].toInt() == 'G'.code &&
                (bytes[4].toInt() and 0xFF) == 0x0D &&
                (bytes[5].toInt() and 0xFF) == 0x0A &&
                (bytes[6].toInt() and 0xFF) == 0x1A &&
                (bytes[7].toInt() and 0xFF) == 0x0A
    }

    private fun loadBitmapOriented(ctx: Context, uri: Uri): Bitmap? {
        return try {
            val bytes =
                ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null

            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                @Suppress("DEPRECATION")
                inDither = false
                inScaled = false
            }

            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
            val bmp0 = if (decoded.config != Bitmap.Config.ARGB_8888) {
                decoded.copy(Bitmap.Config.ARGB_8888, false).also {
                    try {
                        decoded.recycle()
                    } catch (_: Throwable) {
                    }
                }
            } else decoded

            // PNG (burst) => ya viene orientado, no EXIF.
            if (isPngBytes3250(bytes)) return bmp0

            val orientation = try {
                ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } catch (_: Throwable) {
                ExifInterface.ORIENTATION_NORMAL
            }

            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            }

            if (!matrix.isIdentity) {
                val rotated = Bitmap.createBitmap(bmp0, 0, 0, bmp0.width, bmp0.height, matrix, true)
                if (rotated !== bmp0) {
                    try {
                        bmp0.recycle()
                    } catch (_: Throwable) {
                    }
                }
                rotated
            } else {
                bmp0
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun auditCaptureQuality3250(ctx: Context, uri: Uri, bmp3250: Bitmap, roi3250: android.graphics.Rect?, scope3250: String): CaptureQuality3250 {
        val exif3250 = try {
            ctx.contentResolver.openInputStream(uri)?.use { ExifInterface(it) }
        } catch (_: Throwable) {
            null
        }
        @Suppress("DEPRECATION") val iso3250 = exif3250?.getAttributeInt(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, -1)?.takeIf { it > 0 }
            ?: exif3250?.getAttributeInt(ExifInterface.TAG_ISO_SPEED_RATINGS, -1)?.takeIf { it > 0 }
        val exposureNs3250 = exif3250
            ?.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME, Double.NaN)
            ?.takeIf { it.isFinite() && it > 0.0 }
            ?.let { (it * 1_000_000_000.0).toLong() }
        val aperture3250 = exif3250
            ?.getAttributeDouble(ExifInterface.TAG_F_NUMBER, Double.NaN)
            ?.takeIf { it.isFinite() && it > 0.0 }
            ?.toFloat()
        val focalLength3250 = exif3250
            ?.getAttributeDouble(ExifInterface.TAG_FOCAL_LENGTH, Double.NaN)
            ?.takeIf { it.isFinite() && it > 0.0 }
            ?.toFloat()
        val flashState3250 = exif3250?.getAttributeInt(ExifInterface.TAG_FLASH, -1)?.takeIf { it >= 0 }?.toString()
        val metrics3250 = captureGrayMetrics3250(bmp3250, roi3250)
        val profile3250 = when {
            metrics3250.lapVar3250 < 28.0 -> "MOTION_BLUR"
            metrics3250.brightnessMean3250 < 54.0 || exposureNs3250?.let { it > 45_000_000L } == true -> "LOW_LIGHT"
            iso3250?.let { it >= 900 } == true || metrics3250.noiseEstimate3250 > 28.0 -> "NOISY_HIGH_ISO"
            metrics3250.contrastRange3250 < 44.0 -> "LOW_SIGNAL"
            metrics3250.lapVar3250 < 45.0 && metrics3250.contrastRange3250 < 58.0 -> "BAD_CAPTURE"
            else -> "GOOD"
        }
        val q3250 = CaptureQuality3250(
            iso = iso3250,
            exposureNs = exposureNs3250,
            aperture = aperture3250,
            focalLength = focalLength3250,
            aeState = null,
            afState = null,
            exposureComp = null,
            flashState = flashState3250,
            width = bmp3250.width,
            height = bmp3250.height,
            lapVar = metrics3250.lapVar3250,
            contrastRange = metrics3250.contrastRange3250,
            brightnessMean = metrics3250.brightnessMean3250,
            noiseEstimate = metrics3250.noiseEstimate3250,
            profile3250 = profile3250
        )
        Log.d(
            TAG,
            "CAPTURE_QUALITY3250 scope=$scope3250 iso=${q3250.iso} exposureNs=${q3250.exposureNs} aperture=${q3250.aperture} " +
                    "focalLength=${q3250.focalLength} aeState=${q3250.aeState} afState=${q3250.afState} " +
                    "exposureComp=${q3250.exposureComp} flashState=${q3250.flashState} width=${q3250.width} height=${q3250.height} " +
                    "lapVar=${fmt13250(q3250.lapVar.toFloat())} contrastRange=${fmt13250(q3250.contrastRange.toFloat())} " +
                    "brightnessMean=${fmt13250(q3250.brightnessMean.toFloat())} noiseEstimate=${fmt13250(q3250.noiseEstimate.toFloat())}"
        )
        Log.d(TAG, "CAPTURE_PROFILE3250 scope=$scope3250 profile=${q3250.profile3250}")
        return q3250
    }

    private fun selectEdgeCaptureProfile3250(od3250: CaptureQuality3250, oi3250: CaptureQuality3250): String {
        val severity3250 = mapOf(
            "GOOD" to 0,
            "LOW_SIGNAL" to 1,
            "LOW_LIGHT" to 2,
            "NOISY_HIGH_ISO" to 2,
            "MOTION_BLUR" to 3,
            "BAD_CAPTURE" to 4
        )
        return listOf(od3250.profile3250, oi3250.profile3250)
            .maxByOrNull { severity3250[it] ?: 0 }
            ?: "GOOD"
    }

    private data class CaptureGrayMetrics3250(
        val lapVar3250: Double,
        val contrastRange3250: Double,
        val brightnessMean3250: Double,
        val noiseEstimate3250: Double
    )

    private fun captureGrayMetrics3250(bmp3250: Bitmap, roi3250: android.graphics.Rect?): CaptureGrayMetrics3250 {
        val left3250 = roi3250?.left?.coerceIn(0, bmp3250.width - 1) ?: 0
        val top3250 = roi3250?.top?.coerceIn(0, bmp3250.height - 1) ?: 0
        val right3250 = roi3250?.right?.coerceIn(left3250 + 1, bmp3250.width) ?: bmp3250.width
        val bottom3250 = roi3250?.bottom?.coerceIn(top3250 + 1, bmp3250.height) ?: bmp3250.height
        val rw3250 = right3250 - left3250
        val rh3250 = bottom3250 - top3250
        val step3250 = max(1, max(rw3250, rh3250) / 256)
        val sw3250 = (rw3250 + step3250 - 1) / step3250
        val sh3250 = (rh3250 + step3250 - 1) / step3250
        val gray3250 = IntArray(sw3250 * sh3250)
        val values3250 = ArrayList<Int>(gray3250.size)
        for (yy3250 in 0 until sh3250) {
            val y3250 = (top3250 + yy3250 * step3250).coerceAtMost(bottom3250 - 1)
            for (xx3250 in 0 until sw3250) {
                val x3250 = (left3250 + xx3250 * step3250).coerceAtMost(right3250 - 1)
                val c3250 = bmp3250[x3250, y3250]
                val g3250 = ((Color.red(c3250) * 299 + Color.green(c3250) * 587 + Color.blue(c3250) * 114) / 1000).coerceIn(0, 255)
                gray3250[yy3250 * sw3250 + xx3250] = g3250
                values3250 += g3250
            }
        }
        val sorted3250 = values3250.sorted()
        val p053250 = sorted3250[(sorted3250.lastIndex * 0.05f).roundToInt().coerceIn(0, sorted3250.lastIndex)]
        val p953250 = sorted3250[(sorted3250.lastIndex * 0.95f).roundToInt().coerceIn(0, sorted3250.lastIndex)]
        val mean3250 = values3250.average()
        var lapSum3250 = 0.0
        var lapSq3250 = 0.0
        var lapN3250 = 0
        var diffSum3250 = 0.0
        var diffN3250 = 0
        for (y3250 in 1 until sh3250 - 1) {
            for (x3250 in 1 until sw3250 - 1) {
                val idx3250 = y3250 * sw3250 + x3250
                val lap3250 = (gray3250[idx3250 - 1] + gray3250[idx3250 + 1] + gray3250[idx3250 - sw3250] + gray3250[idx3250 + sw3250] - 4 * gray3250[idx3250]).toDouble()
                lapSum3250 += lap3250
                lapSq3250 += lap3250 * lap3250
                lapN3250++
                diffSum3250 += abs(gray3250[idx3250] - gray3250[idx3250 - 1]).toDouble()
                diffSum3250 += abs(gray3250[idx3250] - gray3250[idx3250 - sw3250]).toDouble()
                diffN3250 += 2
            }
        }
        val lapMean3250 = if (lapN3250 > 0) lapSum3250 / lapN3250 else 0.0
        val lapVar3250 = if (lapN3250 > 0) (lapSq3250 / lapN3250 - lapMean3250 * lapMean3250).coerceAtLeast(0.0) else 0.0
        val noise3250 = if (diffN3250 > 0) diffSum3250 / diffN3250 else 0.0
        return CaptureGrayMetrics3250(
            lapVar3250 = sqrt(lapVar3250),
            contrastRange3250 = (p953250 - p053250).toDouble(),
            brightnessMean3250 = mean3250,
            noiseEstimate3250 = noise3250
        )
    }

    private fun clampRectF3250(r: RectF, w: Int, h: Int): RectF {
        val l = r.left.coerceIn(0f, w.toFloat())
        val t = r.top.coerceIn(0f, h.toFloat())
        val rr = r.right.coerceIn(0f, w.toFloat())
        val bb = r.bottom.coerceIn(0f, h.toFloat())

        // ordenar
        val left = min(l, rr)
        val top = min(t, bb)
        val right0 = max(l, rr)
        val bottom0 = max(t, bb)

        // asegurar tamaño mínimo (right/bottom EXCLUSIVOS)
        val right = right0.coerceIn(left + 1f, w.toFloat())
        val bottom = bottom0.coerceIn(top + 1f, h.toFloat())

        return RectF(left, top, right, bottom)
    }

    @Deprecated("Legacy diagnostic only. Official preview-to-still mapping is center-crop inverse.")
    private fun mapRectPreviewToStillLinearF(
        rView: RectF,
        viewW: Int,
        viewH: Int,
        stillW: Int,
        stillH: Int
    ): RectF {
        val sx = stillW.toFloat() / viewW.toFloat()
        val sy = stillH.toFloat() / viewH.toFloat()

        var l = rView.left * sx
        var t = rView.top * sy
        var r = rView.right * sx
        var b = rView.bottom * sy

        l = l.coerceIn(0f, stillW - 2f)
        t = t.coerceIn(0f, stillH - 2f)
        r = r.coerceIn(l + 1f, stillW.toFloat())
        b = b.coerceIn(t + 1f, stillH.toFloat())

        return RectF(l, t, r, b)
    }

    private data class PreviewStillCenterCropContract3250(
        val scale3250: Float,
        val drawnW3250: Float,
        val drawnH3250: Float,
        val dx3250: Float,
        val dy3250: Float,
        val aspectPreview3250: Float,
        val aspectStill3250: Float,
        val aspectDelta3250: Float
    )

    private fun previewStillCenterCropContract3250(
        viewW3250: Int,
        viewH3250: Int,
        stillW3250: Int,
        stillH3250: Int
    ): PreviewStillCenterCropContract3250 {
        val vw3250 = viewW3250.coerceAtLeast(1).toFloat()
        val vh3250 = viewH3250.coerceAtLeast(1).toFloat()
        val sw3250 = stillW3250.coerceAtLeast(1).toFloat()
        val sh3250 = stillH3250.coerceAtLeast(1).toFloat()
        val scale3250 = max(vw3250 / sw3250, vh3250 / sh3250)
        val drawnW3250 = sw3250 * scale3250
        val drawnH3250 = sh3250 * scale3250
        val dx3250 = (drawnW3250 - vw3250) * 0.5f
        val dy3250 = (drawnH3250 - vh3250) * 0.5f
        val aspectPreview3250 = vw3250 / vh3250
        val aspectStill3250 = sw3250 / sh3250
        return PreviewStillCenterCropContract3250(
            scale3250 = scale3250,
            drawnW3250 = drawnW3250,
            drawnH3250 = drawnH3250,
            dx3250 = dx3250,
            dy3250 = dy3250,
            aspectPreview3250 = aspectPreview3250,
            aspectStill3250 = aspectStill3250,
            aspectDelta3250 = abs(aspectPreview3250 - aspectStill3250)
        )
    }

    private fun previewPointToStillCenterCrop3250(
        p3250: PointF?,
        viewW3250: Int,
        viewH3250: Int,
        stillW3250: Int,
        stillH3250: Int
    ): PointF? {
        if (p3250 == null) return null
        val c3250 = previewStillCenterCropContract3250(viewW3250, viewH3250, stillW3250, stillH3250)
        val sw3250 = stillW3250.coerceAtLeast(1).toFloat()
        val sh3250 = stillH3250.coerceAtLeast(1).toFloat()
        return PointF(
            ((p3250.x + c3250.dx3250) / c3250.scale3250).coerceIn(0f, sw3250 - 1f),
            ((p3250.y + c3250.dy3250) / c3250.scale3250).coerceIn(0f, sh3250 - 1f)
        )
    }

    private fun previewRectToStillCenterCrop3250(
        r3250: RectF?,
        viewW3250: Int,
        viewH3250: Int,
        stillW3250: Int,
        stillH3250: Int
    ): RectF? {
        if (r3250 == null) return null
        val p13250 = previewPointToStillCenterCrop3250(
            PointF(r3250.left, r3250.top),
            viewW3250,
            viewH3250,
            stillW3250,
            stillH3250
        ) ?: return null
        val p23250 = previewPointToStillCenterCrop3250(
            PointF(r3250.right, r3250.bottom),
            viewW3250,
            viewH3250,
            stillW3250,
            stillH3250
        ) ?: return null
        return RectF(
            min(p13250.x, p23250.x),
            min(p13250.y, p23250.y),
            max(p13250.x, p23250.x),
            max(p13250.y, p23250.y)
        )
    }

    private fun logMappingContract3250(
        viewW3250: Int,
        viewH3250: Int,
        stillW3250: Int,
        stillH3250: Int
    ): PreviewStillCenterCropContract3250 {
        val c3250 = previewStillCenterCropContract3250(viewW3250, viewH3250, stillW3250, stillH3250)
        Log.d(
            TAG,
            "MAPPING_CONTRACT3250 preview=${viewW3250}x$viewH3250 still=${stillW3250}x$stillH3250 " +
                    "scale=${fmt33250(c3250.scale3250)} dx=${fmt13250(c3250.dx3250)} dy=${fmt13250(c3250.dy3250)} " +
                    "mode=CENTER_CROP aspectPreview=${fmt33250(c3250.aspectPreview3250)} " +
                    "aspectStill=${fmt33250(c3250.aspectStill3250)} aspectDelta=${fmt33250(c3250.aspectDelta3250)}"
        )
        return c3250
    }

    private fun logMappingCompare3250(
        side3250: String,
        officialCenterCrop3250: RectF,
        legacyLinear3250: RectF,
        aspectDelta3250: Float
    ) {
        val deltaCenterX3250 = officialCenterCrop3250.centerX() - legacyLinear3250.centerX()
        val deltaCenterY3250 = officialCenterCrop3250.centerY() - legacyLinear3250.centerY()
        val deltaW3250 = officialCenterCrop3250.width() - legacyLinear3250.width()
        val deltaH3250 = officialCenterCrop3250.height() - legacyLinear3250.height()
        val warning3250 =
            abs(deltaCenterX3250) > 3f ||
                    abs(deltaCenterY3250) > 3f ||
                    abs(deltaW3250) > 3f ||
                    abs(deltaH3250) > 3f ||
                    aspectDelta3250 > 0.01f
        Log.d(
            TAG,
            "MAPPING_COMPARE3250 side=$side3250 officialCenterCrop=${formatRectF3250(officialCenterCrop3250)} " +
                    "legacyLinear=${formatRectF3250(legacyLinear3250)} " +
                    "deltaCenter=(${fmt13250(deltaCenterX3250)},${fmt13250(deltaCenterY3250)}) " +
                    "deltaSize=(${fmt13250(deltaW3250)},${fmt13250(deltaH3250)}) " +
                    "aspectDelta=${fmt33250(aspectDelta3250)} warning=$warning3250"
        )
    }

    private fun filFmtKind3250(contour3250: FilContourBuilder3250.ContourMm3250): String {
        val fmt3250 = contour3250.traceFmt3250?.split(';')?.map { it.trim() }.orEmpty()
        return fmt3250.getOrNull(2)?.takeIf { it.isNotBlank() }
            ?: if (contour3250.usesExplicitAngles3250) "U" else "E"
    }

    private fun logFilParseContract3250(
        side3250: String,
        contour3250: FilContourBuilder3250.ContourMm3250
    ) {
        val fmt3250 = filFmtKind3250(contour3250)
        val box3250 = RectF(
            contour3250.minX.toFloat(),
            contour3250.minY.toFloat(),
            contour3250.maxX.toFloat(),
            contour3250.maxY.toFloat()
        )
        val valid3250 =
            contour3250.ptsMm.size >= 32 &&
                    contour3250.hboxFromPts.isFinite() &&
                    contour3250.vboxFromPts.isFinite() &&
                    contour3250.hboxFromPts > 0.0 &&
                    contour3250.vboxFromPts > 0.0 &&
                    (fmt3250 != "U" || contour3250.usesExplicitAngles3250)
        Log.d(
            TAG,
            "FIL_PARSE_CONTRACT3250[$side3250] fmt=$fmt3250 pts=${contour3250.ptsMm.size} " +
                    "hboxFile=${fmtD3250(contour3250.hboxFileMm3250)} vboxFile=${fmtD3250(contour3250.vboxFileMm3250)} " +
                    "circFile=${fmtD3250(contour3250.circFileMm3250)} hboxFromPts=${fmtD3250(contour3250.hboxFromPts)} " +
                    "vboxFromPts=${fmtD3250(contour3250.vboxFromPts)} circFromPts=${fmtD3250(contour3250.circFromPts)} " +
                    "bbox=${formatRectF3250(box3250)} bboxCenter=${formatPointF3250(contour3250.bboxCenterMm)} valid=$valid3250"
        )
    }

    private fun logFilReferences3250(
        side3250: String,
        contour3250: FilContourBuilder3250.ContourMm3250
    ) {
        val fmt3250 = filFmtKind3250(contour3250)
        Log.d(
            TAG,
            "FIL_REFERENCES3250[$side3250] pA0=${formatPointF3250(nearestFilPointByAngleMm3250(contour3250.ptsMm, 0.0))} " +
                    "pA90=${formatPointF3250(nearestFilPointByAngleMm3250(contour3250.ptsMm, 90.0))} " +
                    "pA180=${formatPointF3250(nearestFilPointByAngleMm3250(contour3250.ptsMm, 180.0))} " +
                    "pA270=${formatPointF3250(nearestFilPointByAngleMm3250(contour3250.ptsMm, 270.0))} " +
                    "bboxCenter=${formatPointF3250(contour3250.bboxCenterMm)} polarOrigin=${formatPointF3250(contour3250.rawPolarOrigin)} " +
                    "usesExplicitAngles=${contour3250.usesExplicitAngles3250} usesIndexAsAngle=${!contour3250.usesExplicitAngles3250} fmt=$fmt3250"
        )
    }

    private fun nearestFilPointByAngleMm3250(points3250: List<PointF>, targetDeg3250: Double): PointF? {
        if (points3250.isEmpty()) return null
        return points3250.minByOrNull { p3250 ->
            var deg3250 = Math.toDegrees(atan2(p3250.y.toDouble(), p3250.x.toDouble()))
            if (deg3250 < 0.0) deg3250 += 360.0
            val d3250 = abs(deg3250 - targetDeg3250)
            min(d3250, 360.0 - d3250)
        }
    }

    private fun estimateIrisPack3250(
        stillBmp: Bitmap,
        irisEngine: IrisDnpLandmarker3250?
    ): IrisPack3250 {

        val irisRaw = try {
            irisEngine?.estimateDnp(
                stillBmp,
                System.currentTimeMillis(),
                pxPerMmOverride3250 = null
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Iris error", t)
            null
        }
        return if (irisRaw != null) {
            IrisPack3250(
                ok = true,
                midlineXpx = irisRaw.midlineXpx,
                midlineA = irisRaw.midlineApx,
                midlineB = irisRaw.midlineBpx,
                pLeft = irisRaw.leftIrisCenterPx,
                pRight = irisRaw.rightIrisCenterPx,
                browLeftBottomYpx = irisRaw.leftBrowBottomYpx,
                browRightBottomYpx = irisRaw.rightBrowBottomYpx,
                eyeEllipsesGlobal3250 = irisRaw.eyeEllipsesGlobal3250,
                maskPolysGlobal3250 = irisRaw.maskPolysGlobal3250,
                browLeftPts3250 = irisRaw.leftBrowPtsPx3250,
                browRightPts3250 = irisRaw.rightBrowPtsPx3250,
                eyePolysFineGlobal3250 = irisRaw.eyePolysFineGlobal3250,
                browPolysFineGlobal3250 = irisRaw.browPolysFineGlobal3250,
                nosePolyFineGlobal3250 = irisRaw.nosePolyFineGlobal3250,
                mouthPolyFineGlobal3250 = irisRaw.mouthPolyFineGlobal3250,
                faceOvalFineGlobal3250 = irisRaw.faceOvalFineGlobal3250,
                leftFaceSideFineGlobal3250 = irisRaw.leftFaceSideFineGlobal3250,
                rightFaceSideFineGlobal3250 = irisRaw.rightFaceSideFineGlobal3250,
                earPolysFineGlobal3250 = irisRaw.earPolysFineGlobal3250
            )
        } else {
            IrisPack3250(
                ok = false,
                midlineXpx = null,
                midlineA = null,
                midlineB = null,
                pLeft = null,
                pRight = null,
                browLeftBottomYpx = null,
                browRightBottomYpx = null,
                eyeEllipsesGlobal3250 = null,
                maskPolysGlobal3250 = null,
                browLeftPts3250 = null,
                browRightPts3250 = null
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveBoxesStill3250(
        stillBmp: Bitmap,
        sp: DnpShotHint3250
    ): BoxesPack3250 {

        // Contrato 3250: LEFT = OI, RIGHT = OD.
        // No hay baseline inventado. Si no hay box real ni pupil ROI, falla el contrato.
        val boxOiPreviewNN =
            sp.leftBoxPreview ?: sp.leftPupilRoiPreview ?: error(
                "BOX_CONTRACT_FAIL3250[OI] missing leftBoxPreview/leftPupilRoiPreview"
            )

        val boxOdPreviewNN =
            sp.rightBoxPreview ?: sp.rightPupilRoiPreview ?: error(
                "BOX_CONTRACT_FAIL3250[OD] missing rightBoxPreview/rightPupilRoiPreview"
            )

        val leftIsReal = (sp.leftBoxPreview != null && sp.leftBoxReal3250)     // OI
        val rightIsReal = (sp.rightBoxPreview != null && sp.rightBoxReal3250) // OD

        val mappingContract3250 = logMappingContract3250(
            viewW3250 = sp.previewWidth,
            viewH3250 = sp.previewHeight,
            stillW3250 = stillBmp.width,
            stillH3250 = stillBmp.height
        )

        val boxOiStillLegacyLinear0 = mapRectPreviewToStillLinearF(
            boxOiPreviewNN,
            sp.previewWidth,
            sp.previewHeight,
            stillBmp.width,
            stillBmp.height
        )

        val boxOdStillLegacyLinear0 = mapRectPreviewToStillLinearF(
            boxOdPreviewNN,
            sp.previewWidth,
            sp.previewHeight,
            stillBmp.width,
            stillBmp.height
        )

        val boxOiStill0 = requireNotNull(
            previewRectToStillCenterCrop3250(
                boxOiPreviewNN,
                sp.previewWidth,
                sp.previewHeight,
                stillBmp.width,
                stillBmp.height
            )
        )

        val boxOdStill0 = requireNotNull(
            previewRectToStillCenterCrop3250(
                boxOdPreviewNN,
                sp.previewWidth,
                sp.previewHeight,
                stillBmp.width,
                stillBmp.height
            )
        )

        // Sanity: si el hint vino cruzado, lo corregimos sólo si la separación es clara.
        val expectedOdLeft = !sp.isMirrored3250
        val odLeftOfOi = boxOdStill0.centerX() < boxOiStill0.centerX()
        val sep = abs(boxOdStill0.centerX() - boxOiStill0.centerX())
        val needSwap = (sep > 14f) && (odLeftOfOi != expectedOdLeft)

        val boxOdF = if (!needSwap) boxOdStill0 else boxOiStill0
        val boxOiF = if (!needSwap) boxOiStill0 else boxOdStill0

        val boxOdLegacyLinearF =
            if (!needSwap) boxOdStillLegacyLinear0 else boxOiStillLegacyLinear0

        val boxOiLegacyLinearF =
            if (!needSwap) boxOiStillLegacyLinear0 else boxOdStillLegacyLinear0

        logMappingCompare3250(
            side3250 = "OD",
            officialCenterCrop3250 = boxOdF,
            legacyLinear3250 = boxOdLegacyLinearF,
            aspectDelta3250 = mappingContract3250.aspectDelta3250
        )

        logMappingCompare3250(
            side3250 = "OI",
            officialCenterCrop3250 = boxOiF,
            legacyLinear3250 = boxOiLegacyLinearF,
            aspectDelta3250 = mappingContract3250.aspectDelta3250
        )

        Log.d(
            TAG,
            "MAPPING_OFFICIAL3250 mode=CENTER_CROP source=PreviewViewHint " +
                    "boxes=OD:${formatRectF3250(boxOdF)} OI:${formatRectF3250(boxOiF)}"
        )

        if (needSwap) {
            Log.w(
                TAG,
                "BOXES3250: swapped by mirror sanity (mirrored=${sp.isMirrored3250}) " +
                        "sep=${"%.1f".format(sep)} odLeft=$odLeftOfOi expectedOdLeft=$expectedOdLeft"
            )
        }

        return BoxesPack3250(
            boxOdF = boxOdF,
            boxOiF = boxOiF,
            leftIsReal = leftIsReal,
            rightIsReal = rightIsReal
        )
    }
    private fun detectPupilsAssignOdOi(
        stillBitmap: Bitmap,
        boxOd: RectF,
        boxOi: RectF,
        pupilEngine: PupilFrameEngine3250
    ): PupilPick {
        val fc = pupilEngine.detectAndCheckFrame(stillBitmap)
        val raw = fc.pupils
        val p1 = raw?.left?.let { PointF(it.x.toFloat(), it.y.toFloat()) }
        val p2 = raw?.right?.let { PointF(it.x.toFloat(), it.y.toFloat()) }

        fun center(b: RectF): PointF = PointF(b.centerX(), b.centerY())

        if (p1 == null && p2 == null) {
            return PupilPick(
                od = center(boxOd),
                oi = center(boxOi),
                odDetected3250 = false,
                oiDetected3250 = false,
                src = "cascade"
            )
        }

        val p1InOd = p1 != null && boxOd.contains(p1.x, p1.y)
        val p2InOd = p2 != null && boxOd.contains(p2.x, p2.y)
        val p1InOi = p1 != null && boxOi.contains(p1.x, p1.y)
        val p2InOi = p2 != null && boxOi.contains(p2.x, p2.y)

        return when {
            p1InOd && p2InOi -> PupilPick(
                od = p1,
                oi = p2,
                odDetected3250 = true,
                oiDetected3250 = true,
                src = "cascade"
            )

            p2InOd && p1InOi -> PupilPick(
                od = p2,
                oi = p1,
                odDetected3250 = true,
                oiDetected3250 = true,
                src = "cascade"
            )

            p1InOd -> PupilPick(
                od = p1,
                oi = center(boxOi),
                odDetected3250 = true,
                oiDetected3250 = false,
                src = "cascade"
            )

            p2InOd -> PupilPick(
                od = p2,
                oi = center(boxOi),
                odDetected3250 = true,
                oiDetected3250 = false,
                src = "cascade"
            )

            p1InOi -> PupilPick(
                od = center(boxOd),
                oi = p1,
                odDetected3250 = false,
                oiDetected3250 = true,
                src = "cascade"
            )

            p2InOi -> PupilPick(
                od = center(boxOd),
                oi = p2,
                odDetected3250 = false,
                oiDetected3250 = true,
                src = "cascade"
            )

            p1 != null && p2 != null -> {
                val (left, right) =
                    if (p1.x <= p2.x) p1 to p2 else p2 to p1

                PupilPick(
                    od = left,
                    oi = right,
                    odDetected3250 = true,
                    oiDetected3250 = true,
                    src = "cascade"
                )
            }

            else -> PupilPick(
                od = center(boxOd),
                oi = center(boxOi),
                odDetected3250 = false,
                oiDetected3250 = false,
                src = "cascade"
            )
        }
    }

    private fun assignIrisToBoxes(
        p1: PointF,
        p2: PointF,
        boxOd: RectF,
        boxOi: RectF
    ): Pair<PointF, PointF> {
        val p1InOd = boxOd.contains(p1.x, p1.y)
        val p1InOi = boxOi.contains(p1.x, p1.y)
        val p2InOd = boxOd.contains(p2.x, p2.y)
        val p2InOi = boxOi.contains(p2.x, p2.y)

        fun dist2(a: PointF, b: PointF): Float {
            val dx = a.x - b.x
            val dy = a.y - b.y
            return dx * dx + dy * dy
        }

        return when {
            p1InOd && p2InOi -> p1 to p2
            p1InOi && p2InOd -> p2 to p1
            else -> {
                val cOd = PointF(boxOd.centerX(), boxOd.centerY())
                val cOi = PointF(boxOi.centerX(), boxOi.centerY())
                val cost12 = dist2(p1, cOd) + dist2(p2, cOi)
                val cost21 = dist2(p2, cOd) + dist2(p1, cOi)
                if (cost12 <= cost21) p1 to p2 else p2 to p1
            }
        }
    }

    private fun swapPupilsIfCrossedByBoxes3250(
        pOd: PointF,
        pOi: PointF,
        boxOd: RectF,
        boxOi: RectF
    ): Pair<PointF, PointF> {
        val odInOd = boxOd.contains(pOd.x, pOd.y)
        val oiInOi = boxOi.contains(pOi.x, pOi.y)
        if (odInOd && oiInOi) return pOd to pOi

        val odInOi = boxOi.contains(pOd.x, pOd.y)
        val oiInOd = boxOd.contains(pOi.x, pOi.y)

        // Swap SOLO si están claramente cruzadas.
        return if (odInOi && oiInOd) {
            Log.w(TAG, "PUPILS3250: swap SAFE by boxes (crossed)")
            pOi to pOd
        } else {
            pOd to pOi
        }
    }

    private fun resolvePupilsAndMidline3250(
        stillBmp: Bitmap,
        iris: IrisPack3250,
        boxes: BoxesPack3250,
        pupilEngine: PupilFrameEngine3250,
        isMirrored3250: Boolean
    ): PupilsMidPack3250 {

        val w = stillBmp.width
        val hF = stillBmp.height.toFloat()

        // 1) Pupilas oficiales: LANDMARKS si existen, si no cascade
        val pupilPick: PupilPick =
            if (iris.ok && iris.pLeft != null && iris.pRight != null) {
                val (od0, oi0) = assignIrisToBoxes(
                    iris.pLeft,
                    iris.pRight,
                    boxes.boxOdF,
                    boxes.boxOiF
                )
                PupilPick(
                    od = od0,
                    oi = oi0,
                    odDetected3250 = true,
                    oiDetected3250 = true,
                    src = "iris"
                )
            } else {
                detectPupilsAssignOdOi(stillBmp, boxes.boxOdF, boxes.boxOiF, pupilEngine)
            }

        var pupilOdDet = pupilPick.od
        var pupilOiDet = pupilPick.oi

        // 2) ÚNICO swap permitido: por boxes (cruce claro)
        run {
            val (od1, oi1) = swapPupilsIfCrossedByBoxes3250(
                pupilOdDet,
                pupilOiDet,
                boxes.boxOdF,
                boxes.boxOiF
            )
            pupilOdDet = od1
            pupilOiDet = oi1
        }

        val odOkReal =
            pupilPick.odDetected3250 &&
                    pupilOdDet.x.isFinite() &&
                    pupilOdDet.y.isFinite()

        val oiOkReal =
            pupilPick.oiDetected3250 &&
                    pupilOiDet.x.isFinite() &&
                    pupilOiDet.y.isFinite()
        val hadBothReal = odOkReal && oiOkReal

        // 3) bridgeRowY oficial
        val bridgeRowY = when {
            hadBothReal -> ((pupilOdDet.y + pupilOiDet.y) * 0.5f)
            odOkReal -> pupilOdDet.y
            oiOkReal -> pupilOiDet.y
            else -> ((boxes.boxOdF.centerY() + boxes.boxOiF.centerY()) * 0.5f)
        }.coerceIn(0f, hF)

        // 4) midX oficial: LANDMARKS si hay iris; NO usar OpenCV para midline
        val midXOfficial: Float
        val midSrc: String
        val midEstimated: Boolean

        if (iris.ok && hadBothReal) {
            val avgIrisX = ((pupilOdDet.x + pupilOiDet.x) * 0.5f).coerceIn(0f, (w - 1).toFloat())

            val dist = abs(pupilOdDet.x - pupilOiDet.x).coerceAtLeast(1f)
            val margin = max(8f, dist * 0.12f)
            val lo = min(pupilOdDet.x, pupilOiDet.x) + margin
            val hi = max(pupilOdDet.x, pupilOiDet.x) - margin

            val irisX = iris.midlineXpx
                ?.takeIf { it.isFinite() }
                ?.coerceIn(0f, (w - 1).toFloat())

            val useIrisX = (irisX != null && irisX in lo..hi)

            midXOfficial = if (useIrisX) irisX else avgIrisX
            midSrc = if (useIrisX) "irisX_betweenIrises" else "irisAvgX"
            midEstimated = !useIrisX

            if (irisX != null && !useIrisX) {
                Log.w(
                    TAG,
                    "MID3250: irisX=$irisX NOT between irises [${"%.1f".format(lo)}..${
                        "%.1f".format(hi)
                    }], using irisAvg=$avgIrisX"
                )
            }
        } else {
            val fallback = if (hadBothReal) {
                ((pupilOdDet.x + pupilOiDet.x) * 0.5f)
            } else {
                iris.midlineXpx ?: (w * 0.5f)
            }
            midXOfficial = fallback.coerceIn(0f, (w - 1).toFloat())
            midSrc = if (hadBothReal) "pupilsAvg_fallback" else "center_fallback"
            midEstimated = true
        }

        // 5) midline vertical estable
        val midline = Midline3250(
            a = PointF(midXOfficial, 0f),
            b = PointF(midXOfficial, hF),
            src = midSrc,
            estimated = midEstimated
        )

        // 6) Para ROI: si falta un ojo, espejar respecto a midXOfficial en la MISMA fila
        val pupilRealAny = when {
            odOkReal -> pupilOdDet
            else -> pupilOiDet
        }

        val pupilOdForRoi =
            if (odOkReal) pupilOdDet else PointF(2f * midXOfficial - pupilRealAny.x, bridgeRowY)
        val pupilOiForRoi =
            if (oiOkReal) pupilOiDet else PointF(2f * midXOfficial - pupilRealAny.x, bridgeRowY)

        Log.d(
            TAG,
            "MID3250 OFFICIAL x=$midXOfficial src=$midSrc est=$midEstimated mirrored=$isMirrored3250 " +
                    "pOD=(%.1f,%.1f) pOI=(%.1f,%.1f) bridgeY=%.1f srcPupil=${pupilPick.src}".format(
                        pupilOdDet.x, pupilOdDet.y, pupilOiDet.x, pupilOiDet.y, bridgeRowY
                    )
        )

        return PupilsMidPack3250(
            pupilOdDet = pupilOdDet,
            pupilOiDet = pupilOiDet,
            odOkReal = odOkReal,
            oiOkReal = oiOkReal,
            hadBothReal = hadBothReal,
            midline3250 = midline,
            midXpxBridge3250 = midXOfficial,
            bridgeRowYpxGlobalForRoi = bridgeRowY,
            pupilOdForRoi = pupilOdForRoi,
            pupilOiForRoi = pupilOiForRoi,
            pupilPick = pupilPick
        )
    }

    // ============================================================
    private fun roiFromMidline40603250(
        mid: Midline3250,
        pupil: PointF,
        bmpW: Int,
        bmpH: Int,
        expWpx: Float,
        expHpx: Float,
        yRefGlobal: Float,
        pupilXFracFromMid: Float = 0.33f,
        gapPx: Float = 0f,
        widthScale: Float = 1.40f,
        heightScale: Float = 1.60f,
        pupilYFracFromTop: Float = 0.45f,
        roiWOverride3250: Float? = null,
        roiHOverride3250: Float? = null
    ): RectF {

        val midAtRef = mid.xAt(yRefGlobal, bmpW)
        val isLeftSide = pupil.x < midAtRef
        val distMidToPupil = abs(pupil.x - midAtRef).coerceAtLeast(12f)
        val w = bmpW.toFloat()
        val h = bmpH.toFloat()
        Log.d(
            TAG,
            "ROI3250 yRef=%.1f midAtRef=%.1f pupil=(%.1f,%.1f) isLeft=%s dist=%.1f expW=%.1f expH=%.1f"
                .format(
                    yRefGlobal, midAtRef, pupil.x, pupil.y,
                    isLeftSide, distMidToPupil, expWpx, expHpx
                )
        )

        val roiW =
            roiWOverride3250
                ?.takeIf {
                    it.isFinite() &&
                            it > 0f
                }
                ?: max(
                    distMidToPupil / pupilXFracFromMid,
                    (expWpx * widthScale)
                        .coerceAtLeast(
                            expWpx + 80f
                        )
                )
                    .coerceIn(
                        180f,
                        w * 0.95f
                    )

        val roiH =
            roiHOverride3250
                ?.takeIf {
                    it.isFinite() &&
                            it > 0f
                }
                ?: (expHpx * heightScale + 90f)
                    .coerceIn(
                        180f,
                        h * 0.90f
                    )
        val top = (pupil.y - roiH * pupilYFracFromTop).coerceIn(0f, h - 2f)
        val bottom = (top + roiH).coerceIn(top + 2f, h)

        val overlap = gapPx.coerceIn(0f, 60f)   // (si querés, después renombrás param a overlapPx)

        val midTop = mid.xAt(top, bmpW)
        val midBot = mid.xAt(bottom, bmpW)

        val seamMin = min(midTop, midBot)
        val seamMax = max(midTop, midBot)

        val left: Float
        val right: Float

        if (isLeftSide) {
            // ✅ ojo izq.: el ROI TIENE que cruzar la midline hacia la derecha
            right = (seamMax + overlap).coerceIn(2f, w)
            left = (right - roiW).coerceIn(0f, right - 2f)
        } else {
            // ✅ ojo der: el ROI TIENE que cruzar la midline hacia la izquierda
            left = (seamMin - overlap).coerceIn(0f, w - 2f)
            right = (left + roiW).coerceIn(left + 2f, w)
        }

        val nasalMargin = if (isLeftSide) (midAtRef - right) else (left - midAtRef)

        Log.d(
            TAG,
            String.format(
                Locale.US,
                "ROI3250 yRef=%.1f midAtRef=%.1f seamMin=%.1f seamMax=%.1f overlap=%.1f nasalMargin=%.1f  L=%.1f R=%.1f T=%.1f B=%.1f roiW=%.1f roiH=%.1f",
                yRefGlobal, midAtRef, seamMin, seamMax, overlap, nasalMargin,
                left, right, top, bottom, (right - left), (bottom - top)
            )
        )
        return RectF(left, top, right, bottom)
    }

    private fun clampRectFToBmp3250(r: RectF, w: Int, h: Int): RectF {
        val ww = w.toFloat()
        val hh = h.toFloat()
        val l = r.left.coerceIn(0f, ww - 2f)
        val t = r.top.coerceIn(0f, hh - 2f)
        val rr = r.right.coerceIn(l + 2f, ww)   // ✅ permite rr==w
        val bb = r.bottom.coerceIn(t + 2f, hh)  // ✅ permite bb==h
        return RectF(l, t, rr, bb)
    }

    private fun rectFToCvRect3250(r: RectF, w: Int, h: Int): Rect {
        val roi = rectFToRectCoverPx3250(r, w, h)
        val ww = roi.width().coerceAtLeast(2)
        val hh = roi.height().coerceAtLeast(2)
        return Rect(roi.left, roi.top, ww, hh)
    }

    private fun rectFToRectCoverPx3250(r: RectF, w: Int, h: Int): android.graphics.Rect {
        val l = kotlin.math.floor(r.left).toInt().coerceIn(0, w)
        val t = kotlin.math.floor(r.top).toInt().coerceIn(0, h)
        val rr = ceil(r.right).toInt().coerceIn(l, w)
        val bb = ceil(r.bottom).toInt().coerceIn(t, h)
        return android.graphics.Rect(l, t, rr, bb) // right/bottom EXCLUSIVOS
    }
    private fun buildRoiAndRimSource3250(
        ctx: Context,
        stillBmp: Bitmap,
        iris: IrisPack3250,
        boxes: BoxesPack3250,
        pm: PupilsMidPack3250,
        filHboxMm: Double,
        filVboxMm: Double,
        saveRingRoiDebug: Boolean
    ): RoiSrcPack3250 {

        val browBottomOdY: Float?
        val browBottomOiY: Float?

        val bridgeY = pm.bridgeRowYpxGlobalForRoi
            .coerceIn(0f, (stillBmp.height - 1).toFloat())

        val midXBridge = pm.midXpxBridge3250
            .coerceIn(0f, (stillBmp.width - 1).toFloat())

        if (!iris.ok || iris.pLeft == null) {
            browBottomOdY = null
            browBottomOiY = null
        } else {
            val pL = iris.pLeft
            val leftIsOd = when {
                boxes.boxOdF.contains(pL.x, pL.y) && !boxes.boxOiF.contains(pL.x, pL.y) -> true
                !boxes.boxOdF.contains(pL.x, pL.y) && boxes.boxOiF.contains(pL.x, pL.y) -> false
                else -> abs(pL.x - boxes.boxOdF.centerX()) <= abs(pL.x - boxes.boxOiF.centerX())
            }
            browBottomOdY = if (leftIsOd) iris.browLeftBottomYpx else iris.browRightBottomYpx
            browBottomOiY = if (leftIsOd) iris.browRightBottomYpx else iris.browLeftBottomYpx
        }

        val distPupPx = abs(pm.pupilOiForRoi.x - pm.pupilOdForRoi.x)
        val pxPerMmGuessFace = (distPupPx / 65f).coerceIn(3.0f, 12.0f)
        Log.d(
            TAG,
            "DEBUG_FALLBACK_65_NOT_OFFICIAL metricSource=DEBUG_FALLBACK_65_NOT_OFFICIAL " +
                    "official=false reason=roi_initial_pxmm_guess_only distPupPx=${fmt13250(distPupPx)} " +
                    "pxPerMmGuess=${fmt13250(pxPerMmGuessFace)}"
        )

        val expWpx = (filHboxMm.toFloat() * pxPerMmGuessFace)
        val expHpx = (filVboxMm.toFloat() * pxPerMmGuessFace)

        val midXOdForRoi3250 =
            pm.midline3250.xAt(
                pm.pupilOdForRoi.y,
                stillBmp.width
            )

        val midXOiForRoi3250 =
            pm.midline3250.xAt(
                pm.pupilOiForRoi.y,
                stillBmp.width
            )

        val distMidToPupilOd3250 =
            abs(
                pm.pupilOdForRoi.x -
                        midXOdForRoi3250
            )

        val distMidToPupilOi3250 =
            abs(
                pm.pupilOiForRoi.x -
                        midXOiForRoi3250
            )

        Log.d(
            TAG,
            "ROI_REFERENCE_INPUT3250 " +
                    "odDist=${fmt13250(distMidToPupilOd3250)} " +
                    "oiDist=${fmt13250(distMidToPupilOi3250)} " +
                    "expW=${fmt13250(expWpx)} expH=${fmt13250(expHpx)} " +
                    "heightScale=${fmt13250(ROI_REFERENCE_HEIGHT_SCALE_3250)}"
        )
        Log.d(
            TAG,
            String.format(
                Locale.US,
                "MID3250 bridgeY=%.1f midXBridge=%.1f pxPerMmGuess=%.2f  pOD=(%.1f,%.1f) pOI=(%.1f,%.1f)  w=%d h=%d",
                bridgeY, midXBridge, pxPerMmGuessFace,
                pm.pupilOdForRoi.x, pm.pupilOdForRoi.y,
                pm.pupilOiForRoi.x, pm.pupilOiForRoi.y,
                stillBmp.width, stillBmp.height
            )
        )

        val rimSrcBmpToRecycle: Bitmap? = null

        // Geometría por ojo, sin resize. Conserva pupil.y real y el ancho legacy;
        // sólo se reduce la altura para aproximar el gray de referencia.
        val roiOD0 = roiFromMidline40603250(
            mid = pm.midline3250,
            yRefGlobal = bridgeY,
            pupil = pm.pupilOdForRoi,
            bmpW = stillBmp.width,
            bmpH = stillBmp.height,
            expWpx = expWpx,
            expHpx = expHpx,
            heightScale = ROI_REFERENCE_HEIGHT_SCALE_3250
        )

        val roiOI0 = roiFromMidline40603250(
            mid = pm.midline3250,
            yRefGlobal = bridgeY,
            pupil = pm.pupilOiForRoi,
            bmpW = stillBmp.width,
            bmpH = stillBmp.height,
            expWpx = expWpx,
            expHpx = expHpx,
            heightScale = ROI_REFERENCE_HEIGHT_SCALE_3250
        )

        Log.d(
            TAG,
            "ROI_REFERENCE_GEOMETRY3250 " +
                    "odRaw=$roiOD0 oiRaw=$roiOI0 " +
                    "pOD=${pm.pupilOdForRoi} pOI=${pm.pupilOiForRoi}"
        )

        val roiOdRectF =
            clampRectFToBmp3250(
                roiOD0,
                stillBmp.width,
                stillBmp.height
            )

        val roiOiRectF =
            clampRectFToBmp3250(
                roiOI0,
                stillBmp.width,
                stillBmp.height
            )

        Log.d(
            TAG,
            String.format(
                Locale.US,
                "ROI_PER_EYE_FINAL3250 " +
                        "bridgeY=%.2f " +
                        "realPupilOdY=%.2f realPupilOiY=%.2f " +
                        "roiOdT=%.2f roiOdB=%.2f " +
                        "roiOiT=%.2f roiOiB=%.2f " +
                        "odSize=%.1fx%.1f oiSize=%.1fx%.1f " +
                        "deltaTop=%.3f deltaBottom=%.3f",
                bridgeY,
                pm.pupilOdForRoi.y,
                pm.pupilOiForRoi.y,
                roiOdRectF.top,
                roiOdRectF.bottom,
                roiOiRectF.top,
                roiOiRectF.bottom,
                roiOdRectF.width(),
                roiOdRectF.height(),
                roiOiRectF.width(),
                roiOiRectF.height(),
                roiOiRectF.top - roiOdRectF.top,
                roiOiRectF.bottom - roiOdRectF.bottom
            )
        )
        if (saveRingRoiDebug) {
            cropBitmap(stillBmp, roiOdRectF)?.let { saveDebugBitmap3250(ctx, it, "roi_od") }
            cropBitmap(stillBmp, roiOiRectF)?.let { saveDebugBitmap3250(ctx, it, "roi_oi") }
        }

        val roiOdCv = rectFToCvRect3250(roiOdRectF, stillBmp.width, stillBmp.height)
        val roiOiCv = rectFToCvRect3250(roiOiRectF, stillBmp.width, stillBmp.height)

        return RoiSrcPack3250(
            roiOdRectF = roiOdRectF,
            roiOiRectF = roiOiRectF,
            roiOdCv = roiOdCv,
            roiOiCv = roiOiCv,
            pxPerMmGuessFace = pxPerMmGuessFace,
            bridgeRowYGlobal3250 = bridgeY,
            midXBridgeGlobal3250 = midXBridge,
            rimSrcBmp = stillBmp,
            rimSrcBmpToRecycle = rimSrcBmpToRecycle,
            browBottomOdY = browBottomOdY,
            browBottomOiY = browBottomOiY
        )
    }

    private fun cropBitmap(src: Bitmap, r: RectF): Bitmap? {
        val roi = rectFToRectCoverPx3250(r, src.width, src.height)
        val w = roi.width()
        val h = roi.height()
        if (w <= 0 || h <= 0) return null
        return try {
            Bitmap.createBitmap(src, roi.left, roi.top, w, h)
        } catch (_: Throwable) {
            null
        }
    }

    private fun saveDebugBitmap3250(ctx: Context, bmp: Bitmap, namePrefix: String): String? {
        if (!DEBUG_SAVE_PIPELINE_DRAWINGS_3250) {
            return null
        }

        return try {
            val time = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
            val fileName3250 = "${namePrefix}_$time.png"
            val values3250 = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName3250)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/medirDNP")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver3250 = ctx.contentResolver
            val uri3250 = resolver3250.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values3250)
                ?: return null
            resolver3250.openOutputStream(uri3250)?.use { out3250 ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out3250)
            } ?: return null
            values3250.clear()
            values3250.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver3250.update(uri3250, values3250, null, null)
            Log.d(TAG, "DBG saved medirDNP: $uri3250 name=$fileName3250")
            uri3250.toString()
        } catch (t: Throwable) {
            Log.e(TAG, "DBG save error", t)
            null
        }
    }



    fun metricsToMeasurementResult3250(
        m: DnpMetrics3250,
        originalUriStr: String,
        dbgUriStr: String? = null,

        // imagen FINAL (ROI + overlays). Si no la pasás, cae a dbg.
        finalAnnotatedUriStr: String? = null,

        // medidas legacy / fallback
        anchoMm: Double = Double.NaN,
        altoMm: Double = Double.NaN,
        diagMayorMm: Double = Double.NaN,

        // métricas del FIL
        filHboxMm: Double = Double.NaN,
        filVboxMm: Double = Double.NaN,
        filDblMm: Double = Double.NaN,
        filEyeSizeMm: Double = Double.NaN, // LEGACY: usar FED acá
        filCircMm: Double = Double.NaN,

        // stats arcfit (opcional)
        arcFitRotDeg: Double = Double.NaN,
        arcFitRmsPx: Double = Double.NaN,
        arcFitUsedSamples: Int = 0
    ): MeasurementResult {

        fun dd(x: Double): Double = if (x.isFinite()) x else Double.NaN

        fun prefer(primary: Double, fallback: Double): Double =
            if (primary.isFinite()) primary else fallback

        val annotated = finalAnnotatedUriStr?.takeIf { it.isNotBlank() }
            ?: dbgUriStr?.takeIf { it.isNotBlank() }
            ?: ""

        // VERDAD semántica: en este flujo DIAG = FED
        val filFedMm = dd(filEyeSizeMm)

        // VERDAD para Results: primero FIL, luego fallback legacy
        val outHboxMm = dd(prefer(filHboxMm, anchoMm))
        val outVboxMm = dd(prefer(filVboxMm, altoMm))
        val outFedMm = dd(prefer(filFedMm, diagMayorMm))

        return MeasurementResult(
            annotatedPath = annotated,
            originalPath = originalUriStr,

            // A / B / Diag que verá ResultsActivity
            anchoMm = outHboxMm,
            altoMm = outVboxMm,
            diagMayorMm = outFedMm,

            // Ø útil
            diamUtilOdMm = dd(m.diamUtilOdMm),
            diamUtilOiMm = dd(m.diamUtilOiMm),

            // DNP
            dnpOdMm = dd(m.dnpOdMm),
            dnpOiMm = dd(m.dnpOiMm),

            // alturas
            altOdMm = dd(m.heightOdMm),
            altOiMm = dd(m.heightOiMm),

            // puente: SOLO desde foto
            puenteMm = dd(m.bridgeMm),
            puenteOmaMm3250 = dd(m.bridgeOmaMm),
            puentePupilLineMm3250 = dd(m.bridgePupilLineMm),
            puenteDnpMm3250 = dd(m.bridgeDnpMm),

            // 3250 extras
            pxPerMmFace3250 = dd(m.pxPerMmFaceD),
            pxPerMmOd3250 = dd(m.pxPerMmOd3250),
            pxPerMmOi3250 = dd(m.pxPerMmOi3250),

            filHboxMm3250 = dd(filHboxMm),
            filVboxMm3250 = dd(filVboxMm),
            filDblMm3250 = dd(filDblMm),

            // sigue con nombre legacy, pero contenido = FED
            filEyeSizeMm3250 = filFedMm,

            filCircMm3250 = dd(filCircMm),

            arcFitRotDeg3250 = dd(arcFitRotDeg),
            arcFitRmsPx3250 = dd(arcFitRmsPx),
            arcFitUsedSamples3250 = arcFitUsedSamples,
            metricStatusOd3250 = m.metricStatusOd3250,
            metricStatusOi3250 = m.metricStatusOi3250,
            metricSourceOd3250 = m.metricSourceOd3250,
            metricSourceOi3250 = m.metricSourceOi3250,
            metricReasonOd3250 = m.metricReasonOd3250,
            metricReasonOi3250 = m.metricReasonOi3250
        )
    }

    private fun recoverableMeasureOut3250(
        savedUri: Uri,
        dbgPath3250: String? = null,
        finalAnnotatedUriStr3250: String? = savedUri.toString(),
        reason3250: String
    ): MeasureOut3250 {
        Log.w(TAG, "MEASURE3250 recoverable fallback: $reason3250")
        return MeasureOut3250(
            originalUriStr = savedUri.toString(),
            dbgPath3250 = dbgPath3250,
            metrics = DnpMetrics3250(
                mode3250 = "NO_PUPIL",
                pupilSrc = "recoverable:$reason3250",
                pxPerMmFaceD = Double.NaN,
                pxPerMmOd3250 = Double.NaN,
                pxPerMmOi3250 = Double.NaN,
                dnpOdMm = Double.NaN,
                dnpOiMm = Double.NaN,
                dnpTotalMm = Double.NaN,
                npdMm = Double.NaN,
                bridgeMm = Double.NaN,
                bridgeOmaMm = Double.NaN,
                bridgePupilLineMm = Double.NaN,
                bridgeDnpMm = Double.NaN,
                pnOdMm = Double.NaN,
                pnOiMm = Double.NaN,
                heightOdMm = Double.NaN,
                heightOiMm = Double.NaN,
                diamUtilOdMm = Double.NaN,
                diamUtilOiMm = Double.NaN
            ),
            finalAnnotatedUriStr3250 = finalAnnotatedUriStr3250
        )
    }

    private fun bottomYFromPlaced3250(pts: List<PointF>?): Float? {
        if (pts.isNullOrEmpty()) return null
        var maxY = Float.NEGATIVE_INFINITY
        for (p in pts) {
            if (p.y > maxY) maxY = p.y
        }
        return if (maxY.isFinite()) maxY else null
    }
    private fun countNzU83250(src3250: ByteArray?): Int {
        if (src3250 == null) return 0

        var n3250 = 0

        for (b3250 in src3250) {
            if ((b3250.toInt() and 0xFF) != 0) {
                n3250++
            }
        }

        return n3250
    }

    private class EdgeAnatomyRoiMasks3250(
        val hardVetoU83250: ByteArray?,
        val softVetoU83250: ByteArray?
    )

    private fun buildEdgeAnatomyMasksRoiLocal3250(
        ctx3250: android.content.Context,
        stillBmp3250: android.graphics.Bitmap,
        eyeLabel3250: String,
        iris3250: IrisPack3250,
        roi3250: android.graphics.Rect,
        pupilGlobal3250: PointF,
        pxPerMmGuess3250: Float,
        w3250: Int,
        h3250: Int,
        eyeKernelW3250Override: Int = 27,
        eyeKernelH3250Override: Int = 47
    ): EdgeAnatomyRoiMasks3250 {

        val n3250 = w3250 * h3250

        if (
            w3250 <= 0 ||
            h3250 <= 0 ||
            n3250 <= 0 ||
            !iris3250.ok
        ) {
            Log.d(
                TAG,
                "EDGE_MASKS_ROILOCAL3250[$eyeLabel3250] enabled=false reason=invalid_input"
            )

            return EdgeAnatomyRoiMasks3250(
                null,
                null
            )
        }

        /*
         * TEST ACTUAL:
         *
         * No cambia todavía el algoritmo.
         *
         * Solamente genera dumps visuales de:
         *
         * 1) FACE_OVAL_INSIDE
         * 2) FACE_OVAL_OUTSIDE
         *
         * exactamente en el ROI usado por cada ojo.
         */

        val pxMm3250 =
            pxPerMmGuess3250
                .takeIf {
                    it.isFinite() &&
                            it > 0f
                }
                ?: 5.5f

        val eyeKernelW3250 =
            eyeKernelW3250Override
                .coerceAtLeast(1)

        val eyeKernelH3250 =
            eyeKernelH3250Override
                .coerceAtLeast(1)

        val eyeStrokePx3250 = 19

        val irisKernelW3250 = 11
        val irisKernelH3250 = 11

        val noseKernelW3250 = 8
        val noseKernelH3250 = 15

        val faceSideKernelW3250 = 41
        val faceSideKernelH3250 = 69

        val mouthKernelW3250 = 23
        val mouthKernelH3250 = 33

        val browKernelW3250 = 29
        val browKernelH3250 = 49

        // =========================================================
        // DEBUG: guardar ByteArray U8 como PNG del ROI exacto
        // =========================================================
        fun dilateAnisotropic3250(
            maskU83250: ByteArray,
            kernelW3250: Int,
            kernelH3250: Int
        ): ByteArray {

            if (
                maskU83250.size < n3250 ||
                (
                        kernelW3250 <= 1 &&
                                kernelH3250 <= 1
                        )
            ) {
                return maskU83250
            }

            val src3250 =
                org.opencv.core.Mat(
                    h3250,
                    w3250,
                    org.opencv.core.CvType.CV_8UC1
                )

            val dst3250 =
                org.opencv.core.Mat()

            val k3250 =
                org.opencv.imgproc.Imgproc.getStructuringElement(
                    org.opencv.imgproc.Imgproc.MORPH_ELLIPSE,
                    org.opencv.core.Size(
                        kernelW3250.toDouble(),
                        kernelH3250.toDouble()
                    )
                )

            src3250.put(
                0,
                0,
                maskU83250
            )

            org.opencv.imgproc.Imgproc.dilate(
                src3250,
                dst3250,
                k3250
            )

            val out3250 =
                ByteArray(n3250)

            dst3250.get(
                0,
                0,
                out3250
            )

            src3250.release()
            dst3250.release()
            k3250.release()

            return out3250
        }

        fun drawOpenPolylineIntoMask3250(
            polys3250: List<List<PointF>>,
            strokePx3250: Int
        ): ByteArray {

            if (polys3250.isEmpty()) {
                return ByteArray(n3250)
            }

            val mask3250 =
                org.opencv.core.Mat.zeros(
                    h3250,
                    w3250,
                    org.opencv.core.CvType.CV_8UC1
                )

            polys3250.forEach { poly3250 ->

                val pts3250 =
                    poly3250
                        .filter {
                            it.x.isFinite() &&
                                    it.y.isFinite()
                        }
                        .map {
                            org.opencv.core.Point(
                                (
                                        it.x -
                                                roi3250.left.toFloat()
                                        )
                                    .roundToInt()
                                    .coerceIn(
                                        0,
                                        w3250 - 1
                                    )
                                    .toDouble(),

                                (
                                        it.y -
                                                roi3250.top.toFloat()
                                        )
                                    .roundToInt()
                                    .coerceIn(
                                        0,
                                        h3250 - 1
                                    )
                                    .toDouble()
                            )
                        }

                if (pts3250.size >= 2) {

                    val mop3250 =
                        org.opencv.core.MatOfPoint()

                    mop3250.fromList(
                        pts3250
                    )

                    org.opencv.imgproc.Imgproc.polylines(
                        mask3250,
                        listOf(mop3250),
                        false,
                        org.opencv.core.Scalar(255.0),
                        strokePx3250.coerceIn(
                            1,
                            24
                        )
                    )

                    mop3250.release()
                }
            }

            val out3250 =
                ByteArray(n3250)

            mask3250.get(
                0,
                0,
                out3250
            )

            mask3250.release()

            return out3250
        }

        fun drawClosedPolylineIntoMask3250(
            baseMaskU83250: ByteArray,
            polys3250: List<List<PointF>>,
            strokePx3250: Int
        ): ByteArray {

            if (
                baseMaskU83250.size < n3250 ||
                polys3250.isEmpty()
            ) {
                return baseMaskU83250
            }

            val mask3250 =
                org.opencv.core.Mat(
                    h3250,
                    w3250,
                    org.opencv.core.CvType.CV_8UC1
                )

            mask3250.put(
                0,
                0,
                baseMaskU83250
            )

            polys3250.forEach { poly3250 ->

                val pts3250 =
                    poly3250
                        .filter {
                            it.x.isFinite() &&
                                    it.y.isFinite()
                        }
                        .map {
                            org.opencv.core.Point(
                                (
                                        it.x -
                                                roi3250.left.toFloat()
                                        )
                                    .roundToInt()
                                    .coerceIn(
                                        0,
                                        w3250 - 1
                                    )
                                    .toDouble(),

                                (
                                        it.y -
                                                roi3250.top.toFloat()
                                        )
                                    .roundToInt()
                                    .coerceIn(
                                        0,
                                        h3250 - 1
                                    )
                                    .toDouble()
                            )
                        }

                if (pts3250.size >= 2) {

                    val mop3250 =
                        org.opencv.core.MatOfPoint()

                    mop3250.fromList(
                        pts3250
                    )

                    org.opencv.imgproc.Imgproc.polylines(
                        mask3250,
                        listOf(mop3250),
                        true,
                        org.opencv.core.Scalar(255.0),
                        strokePx3250.coerceIn(
                            1,
                            32
                        )
                    )

                    mop3250.release()
                }
            }

            val out3250 =
                ByteArray(n3250)

            mask3250.get(
                0,
                0,
                out3250
            )

            mask3250.release()

            return out3250
        }

        // =========================================================
        // OJO + IRIS
        // =========================================================
        val eyePolys3250 =
            eyePolysForRoi3250(
                iris3250,
                roi3250,
                pupilGlobal3250
            )

        val eyeFillMask3250 =
            rasterizeGlobalPolysToRoiMask3250(
                eyePolys3250,
                roi3250,
                w3250,
                h3250,
                dilatePx3250 = 0
            )

        val eyeRawMask3250 =
            drawClosedPolylineIntoMask3250(
                baseMaskU83250 =
                    eyeFillMask3250,

                polys3250 =
                    eyePolys3250,

                strokePx3250 =
                    eyeStrokePx3250
            )

        val eyeExpandedMask3250 =
            dilateAnisotropic3250(
                eyeRawMask3250,
                eyeKernelW3250,
                eyeKernelH3250
            )

        val irisRawMask3250 =
            buildIrisDiskMaskRoiLocal3250(
                eyePolys3250 =
                    eyePolys3250,

                roi3250 =
                    roi3250,

                pupilGlobal3250 =
                    pupilGlobal3250,

                w3250 =
                    w3250,

                h3250 =
                    h3250
            )

        val irisExpandedMask3250 =
            dilateAnisotropic3250(
                irisRawMask3250,
                irisKernelW3250,
                irisKernelH3250
            )

        // =========================================================
        // CEJA -> SOFT
        // =========================================================
        val browPolys3250 =
            nearestPolysForRoiLocalMask3250(
                polys3250 =
                    iris3250.browPolysFineGlobal3250,

                roi3250 =
                    roi3250,

                pupilGlobal3250 =
                    pupilGlobal3250,

                marginX3250 =
                    max(
                        12f,
                        pxMm3250 * 2.5f
                    ),

                marginY3250 =
                    max(
                        16f,
                        pxMm3250 * 3.5f
                    ),

                maxCount3250 =
                    1
            )

        val browRawMask3250 =
            rasterizeGlobalPolysToRoiMask3250(
                browPolys3250,
                roi3250,
                w3250,
                h3250,
                dilatePx3250 = 0
            )

        val browSoftMask3250 =
            dilateAnisotropic3250(
                browRawMask3250,
                browKernelW3250,
                browKernelH3250
            )

        // =========================================================
        // NARIZ
        // =========================================================
        val nosePolys3250 =
            nearestPolysForRoiLocalMask3250(
                polys3250 =
                    listOf(
                        iris3250.nosePolyFineGlobal3250
                    )
                        .filter {
                            it.size >= 3
                        },

                roi3250 =
                    roi3250,

                pupilGlobal3250 =
                    pupilGlobal3250,

                marginX3250 =
                    max(
                        18f,
                        pxMm3250 * 4.0f
                    ),

                marginY3250 =
                    max(
                        18f,
                        pxMm3250 * 4.0f
                    ),

                maxCount3250 =
                    1
            )

        val noseRawMask3250 =
            rasterizeGlobalPolysToRoiMask3250(
                nosePolys3250,
                roi3250,
                w3250,
                h3250,
                dilatePx3250 = 0
            )

        val noseExpandedMask3250 =
            dilateAnisotropic3250(
                noseRawMask3250,
                noseKernelW3250,
                noseKernelH3250
            )

        // =========================================================
        // LATERAL CARA
        // =========================================================
        val faceSideCandidates3250 =
            listOf(
                iris3250.leftFaceSideFineGlobal3250,
                iris3250.rightFaceSideFineGlobal3250
            )
                .filter {
                    it.size >= 3
                }

        val faceSidePolys3250 =
            nearestPolysForRoiLocalMask3250(
                polys3250 =
                    faceSideCandidates3250,

                roi3250 =
                    roi3250,

                pupilGlobal3250 =
                    pupilGlobal3250,

                marginX3250 =
                    max(
                        28f,
                        pxMm3250 * 8.0f
                    ),

                marginY3250 =
                    max(
                        36f,
                        pxMm3250 * 11.0f
                    ),

                maxCount3250 =
                    1
            )

        val faceSideRawMask3250 =
            drawOpenPolylineIntoMask3250(
                polys3250 =
                    faceSidePolys3250,

                strokePx3250 =
                    11
            )

        val faceSideExpandedMask3250 =
            dilateAnisotropic3250(
                faceSideRawMask3250,
                faceSideKernelW3250,
                faceSideKernelH3250
            )

        // =========================================================
        // BOCA
        // =========================================================
        val mouthPolys3250 =
            nearestPolysForRoiLocalMask3250(
                polys3250 =
                    listOf(
                        iris3250.mouthPolyFineGlobal3250
                    )
                        .filter {
                            it.size >= 3
                        },

                roi3250 =
                    roi3250,

                pupilGlobal3250 =
                    pupilGlobal3250,

                marginX3250 =
                    max(
                        16f,
                        pxMm3250 * 4.0f
                    ),

                marginY3250 =
                    max(
                        24f,
                        pxMm3250 * 6.0f
                    ),

                maxCount3250 =
                    1
            )

        val mouthRawMask3250 =
            rasterizeGlobalPolysToRoiMask3250(
                mouthPolys3250,
                roi3250,
                w3250,
                h3250,
                dilatePx3250 = 0
            )

        val mouthExpandedMask3250 =
            dilateAnisotropic3250(
                mouthRawMask3250,
                mouthKernelW3250,
                mouthKernelH3250
            )

        // =========================================================
        // FACE OVAL
        // =========================================================
        val faceOvalPolys3250 =
            listOf(
                iris3250.faceOvalFineGlobal3250
            )
                .filter {
                    it.size >= 3
                }

        val faceOvalInsideRawMask3250 =
            rasterizeGlobalPolysToRoiMask3250(
                faceOvalPolys3250,
                roi3250,
                w3250,
                h3250,
                dilatePx3250 = 0
            )

// ---------------------------------------------------------
// FACE OVAL EN MM
//
// 0 .. 3 mm  -> NEUTRAL
// 3 .. 6 mm  -> SOFT
// > 6 mm     -> HARD
// ---------------------------------------------------------

        val faceOvalNeutralMm3250 =
            3.0f

        val faceOvalHardStartMm3250 =
            6.0f


// ---------------------------------------------------------
// LIMITE NEUTRAL
// ---------------------------------------------------------

        val faceOvalNeutralRadiusPx3250 =
            max(
                1,
                (pxMm3250 * faceOvalNeutralMm3250)
                    .roundToInt()
            )

        val faceOvalNeutralKernel3250 =
            faceOvalNeutralRadiusPx3250 * 2 + 1

        val faceOvalInsideMask3250 =
            dilateAnisotropic3250(
                faceOvalInsideRawMask3250,
                faceOvalNeutralKernel3250,
                faceOvalNeutralKernel3250
            )


// ---------------------------------------------------------
// LIMITE EXTERIOR DEL SOFT
//
// Todo lo que queda dentro de esta máscara
// pero fuera de faceOvalInsideMask3250
// pertenece a la banda SOFT.
// ---------------------------------------------------------

        val faceOvalHardStartRadiusPx3250 =
            max(
                faceOvalNeutralRadiusPx3250 + 1,
                (pxMm3250 * faceOvalHardStartMm3250)
                    .roundToInt()
            )

        val faceOvalHardStartKernel3250 =
            faceOvalHardStartRadiusPx3250 * 2 + 1

        val faceOvalSoftOuterMask3250 =
            dilateAnisotropic3250(
                faceOvalInsideRawMask3250,
                faceOvalHardStartKernel3250,
                faceOvalHardStartKernel3250
            )


// ---------------------------------------------------------
// BANDA SOFT
//
// fuera de 3 mm
// pero todavía dentro de 6 mm
// ---------------------------------------------------------

        val outsideFaceSoftMask3250 =
            if (
                faceOvalPolys3250.isNotEmpty() &&
                countNzU83250(faceOvalInsideMask3250) > 0 &&
                countNzU83250(faceOvalSoftOuterMask3250) > 0
            ) {

                ByteArray(n3250) { i3250 ->

                    val insideNeutral3250 =
                        (
                                faceOvalInsideMask3250[
                                    i3250
                                ].toInt() and 0xFF
                                ) != 0

                    val insideSoftOuter3250 =
                        (
                                faceOvalSoftOuterMask3250[
                                    i3250
                                ].toInt() and 0xFF
                                ) != 0

                    if (
                        !insideNeutral3250 &&
                        insideSoftOuter3250
                    ) {
                        0xFF.toByte()
                    } else {
                        0
                    }
                }

            } else {

                ByteArray(n3250)
            }


// ---------------------------------------------------------
// ZONA HARD
//
// todo lo que queda más allá de 6 mm
// ---------------------------------------------------------

        val outsideFaceHardMask3250 =
            if (
                faceOvalPolys3250.isNotEmpty() &&
                countNzU83250(faceOvalSoftOuterMask3250) > 0
            ) {

                ByteArray(n3250) { i3250 ->

                    val insideSoftOuter3250 =
                        (
                                faceOvalSoftOuterMask3250[
                                    i3250
                                ].toInt() and 0xFF
                                ) != 0

                    if (!insideSoftOuter3250) {
                        0xFF.toByte()
                    } else {
                        0
                    }
                }

            } else {

                ByteArray(n3250)
            }
// =========================================================
// ---------------------------------------------------------
// HARD FINAL
//
// HARD solamente donde realmente queremos eliminar evidencia.
// Ojo HARD = ojo + párpados.
// Nariz HARD = región segura.
// ---------------------------------------------------------
        val hardMask3250 =
            mergeMasksU83250(
                eyeExpandedMask3250,
                irisExpandedMask3250,
                noseExpandedMask3250,
                outsideFaceHardMask3250
            )

// ---------------------------------------------------------
// SOFT FINAL
//
// Anatomía secundaria:
// baja prioridad pero NO elimina completamente la evidencia.
// Face oval queda al MISMO NIVEL de decisión que ceja.
// ---------------------------------------------------------
        val softMaskMerged3250 =
            mergeMasksU83250(
                browSoftMask3250,
                faceSideExpandedMask3250,
                mouthExpandedMask3250,
                outsideFaceSoftMask3250
            )
        val softMask3250 =
            softMaskMerged3250
                .takeIf {
                    countNzU83250(it) > 0
                }

        val hardNz3250 =
            countNzU83250(
                hardMask3250
            )

        val softNz3250 =
            countNzU83250(
                softMask3250
            )

        Log.d(
            TAG,
            "EDGE_MASKS_ROILOCAL3250[$eyeLabel3250] enabled=true " +
                    "policy=AGGRESSIVE_LANDMARK_MASK_V3 " +
                    "eyeNZ=${countNzU83250(eyeExpandedMask3250)} " +
                    "irisNZ=${countNzU83250(irisExpandedMask3250)} " +
                    "noseRawNZ=${countNzU83250(noseRawMask3250)} " +
                    "noseExpandedNZ=${countNzU83250(noseExpandedMask3250)} " +
                    "faceSideRawNZ=${countNzU83250(faceSideRawMask3250)} " +
                    "faceSideExpandedNZ=${countNzU83250(faceSideExpandedMask3250)} " +
                    "mouthNZ=${countNzU83250(mouthExpandedMask3250)} " +
                    "faceOvalInsideNZ=${countNzU83250(faceOvalInsideMask3250)} " +
                    "faceOvalNeutralRadiusPx=$faceOvalNeutralRadiusPx3250 " +
                    "faceOvalHardStartRadiusPx=$faceOvalHardStartRadiusPx3250 " +
                    "outsideFaceSoftNZ=${countNzU83250(outsideFaceSoftMask3250)} " +
                    "outsideFaceHardNZ=${countNzU83250(outsideFaceHardMask3250)} " +
                    "browSoftNZ=${countNzU83250(browSoftMask3250)} " +
                    "hardNZ=$hardNz3250 softNZ=$softNz3250 " +
                    "noseKernel=${noseKernelW3250}x${noseKernelH3250} " +
                    "faceSideKernel=${faceSideKernelW3250}x${faceSideKernelH3250} " +
                    "browKernel=${browKernelW3250}x${browKernelH3250}"
        )

        return EdgeAnatomyRoiMasks3250(
            hardVetoU83250 =
                hardMask3250
                    .takeIf {
                        hardNz3250 > 0
                    },

            softVetoU83250 =
                softMask3250
        )
    }
    private fun nearestPolysForRoiLocalMask3250(
        polys3250: List<List<PointF>>,
        roi3250: android.graphics.Rect,
        pupilGlobal3250: PointF,
        marginX3250: Float,
        marginY3250: Float,
        maxCount3250: Int
    ): List<List<PointF>> {
        if (polys3250.isEmpty() || maxCount3250 <= 0) return emptyList()
        val roiF3250 = RectF(
            roi3250.left.toFloat(),
            roi3250.top.toFloat(),
            roi3250.right.toFloat(),
            roi3250.bottom.toFloat()
        )
        val expanded3250 = expandRectF3250(roiF3250, marginX3250, marginY3250)
        return polys3250
            .filter { it.size >= 3 }
            .mapNotNull { poly3250 ->
                val box3250 = bboxOf3250(poly3250) ?: return@mapNotNull null
                if (!rectsIntersect3250(box3250, expanded3250)) return@mapNotNull null
                val center3250 = rectCenter3250(box3250) ?: return@mapNotNull null
                poly3250 to distPoints3250(center3250, pupilGlobal3250)
            }
            .sortedBy { it.second }
            .take(maxCount3250)
            .map { it.first }
    }

    private fun buildIrisDiskMaskRoiLocal3250(
        eyePolys3250: List<List<PointF>>,
        roi3250: android.graphics.Rect,
        pupilGlobal3250: PointF,
        w3250: Int,
        h3250: Int
    ): ByteArray {
        val out3250 = ByteArray(w3250 * h3250)
        val eyeBox3250 = bboxOf3250(eyePolys3250.flatten())
        val radius3250 = ((min(eyeBox3250?.width() ?: 0f, eyeBox3250?.height() ?: 0f) * 0.23f)
            .takeIf { it.isFinite() && it > 0f } ?: 7f).coerceIn(5f, 16f)
        val cx3250 = pupilGlobal3250.x - roi3250.left.toFloat()
        val cy3250 = pupilGlobal3250.y - roi3250.top.toFloat()
        val r23250 = radius3250 * radius3250
        for (y3250 in 0 until h3250) {
            val dy3250 = y3250.toFloat() - cy3250
            val row3250 = y3250 * w3250
            for (x3250 in 0 until w3250) {
                val dx3250 = x3250.toFloat() - cx3250
                if (dx3250 * dx3250 + dy3250 * dy3250 <= r23250) {
                    out3250[row3250 + x3250] = 0xFF.toByte()
                }
            }
        }
        return out3250
    }

    private fun mergeMasksU83250(vararg masks3250: ByteArray): ByteArray {
        val n3250 = masks3250.firstOrNull()?.size ?: return ByteArray(0)
        val out3250 = ByteArray(n3250)
        for (mask3250 in masks3250) {
            if (mask3250.size < n3250) continue
            for (i3250 in 0 until n3250) {
                if ((mask3250[i3250].toInt() and 0xFF) != 0) out3250[i3250] = 0xFF.toByte()
            }
        }
        return out3250
    }

    private fun eyePolysForRoi3250(
        iris3250: IrisPack3250,
        roi3250: android.graphics.Rect,
        pupilGlobal3250: PointF
    ): List<List<PointF>> {
        if (!iris3250.ok || iris3250.eyePolysFineGlobal3250.isEmpty()) return emptyList()
        val roiRectF3250 = RectF(
            roi3250.left.toFloat(),
            roi3250.top.toFloat(),
            roi3250.right.toFloat(),
            roi3250.bottom.toFloat()
        )
        return iris3250.eyePolysFineGlobal3250
            .filter { it.size >= 3 }
            .mapNotNull { poly3250 ->
                val box3250 = bboxOf3250(poly3250) ?: return@mapNotNull null
                if (!rectsIntersect3250(box3250, roiRectF3250)) return@mapNotNull null
                val center3250 = rectCenter3250(box3250) ?: return@mapNotNull null
                val dist3250 = hypot(center3250.x - pupilGlobal3250.x, center3250.y - pupilGlobal3250.y)
                poly3250 to dist3250
            }
            .sortedBy { it.second }
            .take(1)
            .map { it.first }
    }

    private fun rasterizeGlobalPolysToRoiMask3250(
        polysGlobal3250: List<List<PointF>>,
        roi3250: android.graphics.Rect,
        w3250: Int,
        h3250: Int,
        dilatePx3250: Int = 0
    ): ByteArray {
        if (w3250 <= 0 || h3250 <= 0) return ByteArray(0)
        val mask3250 = org.opencv.core.Mat.zeros(h3250, w3250, org.opencv.core.CvType.CV_8UC1)
        polysGlobal3250.forEach { poly3250 ->
            val pts3250 = poly3250
                .filter { it.x.isFinite() && it.y.isFinite() }
                .map {
                    org.opencv.core.Point(
                        (it.x - roi3250.left.toFloat()).roundToInt().coerceIn(0, w3250 - 1).toDouble(),
                        (it.y - roi3250.top.toFloat()).roundToInt().coerceIn(0, h3250 - 1).toDouble()
                    )
                }
            if (pts3250.size >= 3) {
                val mop3250 = org.opencv.core.MatOfPoint()
                mop3250.fromList(pts3250)
                org.opencv.imgproc.Imgproc.fillPoly(mask3250, listOf(mop3250), org.opencv.core.Scalar(255.0))
                mop3250.release()
            }
        }
        val d3250 = dilatePx3250.coerceIn(0, 24)
        if (d3250 > 0) {
            val k3250 = org.opencv.imgproc.Imgproc.getStructuringElement(
                org.opencv.imgproc.Imgproc.MORPH_ELLIPSE,
                org.opencv.core.Size((d3250 * 2 + 1).toDouble(), (d3250 * 2 + 1).toDouble())
            )
            org.opencv.imgproc.Imgproc.dilate(mask3250, mask3250, k3250)
            k3250.release()
        }
        val out3250 = ByteArray(w3250 * h3250)
        mask3250.get(0, 0, out3250)
        mask3250.release()
        return out3250
    }


    private fun normalizePointToRoiLocal3250(
        p3250: PointF,
        roiRectGlobal3250: android.graphics.Rect,
        roiW3250: Int,
        roiH3250: Int
    ): PointF? {
        val local3250 = if (isValidLocalPoint3250(p3250, roiW3250, roiH3250)) {
            PointF(p3250.x, p3250.y)
        } else {
            PointF(p3250.x - roiRectGlobal3250.left, p3250.y - roiRectGlobal3250.top)
        }
        return local3250.takeIf { isValidLocalPoint3250(it, roiW3250, roiH3250) }
    }


    private fun isValidLocalPoint3250(p3250: PointF, roiW3250: Int, roiH3250: Int): Boolean {
        return p3250.x.isFinite() &&
                p3250.y.isFinite() &&
                p3250.x >= 0f &&
                p3250.y >= 0f &&
                p3250.x <= (roiW3250 - 1).toFloat() &&
                p3250.y <= (roiH3250 - 1).toFloat()
    }

    private fun formatRectF3250(r3250: RectF?): String {
        return r3250?.let {
            "{${fmt13250(it.left)},${fmt13250(it.top)},${fmt13250(it.right)},${fmt13250(it.bottom)}}"
        } ?: "null"
    }

    private fun formatPointF3250(p3250: PointF?): String {
        return p3250?.let { "(${fmt13250(it.x)},${fmt13250(it.y)})" } ?: "null"
    }

    private fun fmt13250(v3250: Float): String = String.format(Locale.US, "%.1f", v3250)

    private fun fmt33250(v3250: Float): String = String.format(Locale.US, "%.3f", v3250)

    private fun fmtD3250(v3250: Double?): String =
        v3250?.takeIf { it.isFinite() }?.let { String.format(Locale.US, "%.3f", it) } ?: "NaN"

    private fun expandRectF3250(r3250: RectF, marginX3250: Float, marginY3250: Float): RectF {
        return RectF(
            r3250.left - marginX3250,
            r3250.top - marginY3250,
            r3250.right + marginX3250,
            r3250.bottom + marginY3250
        )
    }

    private fun rectsIntersect3250(a3250: RectF, b3250: RectF): Boolean {
        return a3250.left <= b3250.right &&
                a3250.right >= b3250.left &&
                a3250.top <= b3250.bottom &&
                a3250.bottom >= b3250.top
    }

    private fun rectCenter3250(r3250: RectF?): PointF? {
        return r3250?.let { PointF(it.centerX(), it.centerY()) }
    }


    private fun polylineArcLen3250(pts3250: List<PointF>): Float {
        if (pts3250.size < 2) return 0f
        var len3250 = 0f
        for (i3250 in 1 until pts3250.size) {
            val a3250 = pts3250[i3250 - 1]
            val b3250 = pts3250[i3250]
            len3250 += hypot((b3250.x - a3250.x).toDouble(), (b3250.y - a3250.y).toDouble()).toFloat()
        }
        return len3250
    }

    private fun arcLengthPx3250(pts3250: List<PointF>): Float =
        polylineArcLen3250(pts3250)

    private fun distPoints3250(a3250: PointF, b3250: PointF): Float =
        hypot(a3250.x - b3250.x, a3250.y - b3250.y)

    private fun medianFloat3250(values3250: List<Float>): Float {
        val sorted3250 = values3250.filter { it.isFinite() }.sorted()
        if (sorted3250.isEmpty()) return Float.NaN
        val idx3250 = ((sorted3250.size - 1) * 0.5f).roundToInt().coerceIn(0, sorted3250.lastIndex)
        return sorted3250[idx3250]
    }

    private fun continuityRatio3250(pts3250: List<PointF>): Float {
        if (pts3250.size < 3) return 1f
        val steps3250 = ArrayList<Float>(pts3250.size - 1)
        for (i3250 in 1 until pts3250.size) {
            steps3250 += distPoints3250(pts3250[i3250 - 1], pts3250[i3250])
        }
        val medianStep3250 = medianFloat3250(steps3250).takeIf { it.isFinite() && it > 0f } ?: return 0f
        val maxAllowed3250 = max(6f, medianStep3250 * 3.5f)
        val continuous3250 = steps3250.count { it <= maxAllowed3250 }
        return continuous3250.toFloat() / steps3250.size.coerceAtLeast(1).toFloat()
    }

    private fun gapScore3250(points3250: List<PointF>): Float {
        if (points3250.size < 3) return 1f
        val steps3250 = ArrayList<Float>(points3250.size - 1)
        for (i3250 in 1 until points3250.size) {
            steps3250 += distPoints3250(points3250[i3250 - 1], points3250[i3250])
        }
        val medianStep3250 = medianFloat3250(steps3250).takeIf { it.isFinite() && it > 0f } ?: return 0f
        val maxStep3250 = steps3250.maxOrNull()?.takeIf { it.isFinite() } ?: return 0f
        return (1f - ((maxStep3250 - medianStep3250) / max(1f, medianStep3250 * 8f))).coerceIn(0f, 1f)
    }

    private fun scalePtsAroundBBoxCenter3250(
        pts3250: List<PointF>,
        scale3250: Float
    ): List<PointF> {
        if (pts3250.isEmpty()) return emptyList()

        var minX3250 = Float.POSITIVE_INFINITY
        var maxX3250 = Float.NEGATIVE_INFINITY
        var minY3250 = Float.POSITIVE_INFINITY
        var maxY3250 = Float.NEGATIVE_INFINITY

        pts3250.forEach { p3250 ->
            minX3250 = minOf(minX3250, p3250.x)
            maxX3250 = maxOf(maxX3250, p3250.x)
            minY3250 = minOf(minY3250, p3250.y)
            maxY3250 = maxOf(maxY3250, p3250.y)
        }

        val cx3250 = (minX3250 + maxX3250) * 0.5f
        val cy3250 = (minY3250 + maxY3250) * 0.5f

        return pts3250.map { p3250 ->
            PointF(
                cx3250 + (p3250.x - cx3250) * scale3250,
                cy3250 + (p3250.y - cy3250) * scale3250
            )
        }
    }
    fun bboxOf3250(pts3250: List<PointF>): RectF? {
        if (pts3250.isEmpty()) return null
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (p in pts3250) {
            minX = min(minX, p.x); minY = min(minY, p.y)
            maxX = max(maxX, p.x); maxY = max(maxY, p.y)
        }
        return RectF(minX, minY, maxX, maxY)
    }

    private fun placeFilMmOnRadialHolePose3250(
        filPtsMm3250: List<PointF>,
        radialCandidate3250: RadialHoleWidthCandidate3250,
        pxmm3250: Float,
        hboxYmm3250: Float,
        hboxCenterMm3250: Float = 0f
    ): List<PointF> {
        if (
            filPtsMm3250.isEmpty() ||
            !pxmm3250.isFinite() ||
            pxmm3250 <= 0.1f ||
            !radialCandidate3250.centerX3250.isFinite() ||
            !radialCandidate3250.yPx3250.isFinite() ||
            !hboxYmm3250.isFinite()
        ) {
            return emptyList()
        }

        val hboxObservedCenterX3250 =
            radialCandidate3250.centerX3250

        val hboxObservedY3250 =
            radialCandidate3250.yPx3250

        return filPtsMm3250.map { p3250 ->
            PointF(
                hboxObservedCenterX3250 + (p3250.x - hboxCenterMm3250) * pxmm3250,
                hboxObservedY3250 - (p3250.y - hboxYmm3250) * pxmm3250
            )
        }
    }
    private fun placeFilMmOnRadialHoleProbe3250(
        filPtsMm3250: List<PointF>,
        radialProbe3250: RadialHoleWidthRowProbe3250,
        pxmm3250: Float,
        hboxYmm3250: Float,
        hboxCenterMm3250: Float = 0f
    ): List<PointF> {
        if (
            filPtsMm3250.isEmpty() ||
            !pxmm3250.isFinite() ||
            pxmm3250 <= 0.1f ||
            !radialProbe3250.centerX3250.isFinite() ||
            !radialProbe3250.yPx3250.isFinite() ||
            !hboxYmm3250.isFinite()
        ) {
            return emptyList()
        }

        val hboxObservedCenterX3250 =
            radialProbe3250.centerX3250

        val hboxObservedY3250 =
            radialProbe3250.yPx3250

        return filPtsMm3250.map { p3250 ->
            PointF(
                hboxObservedCenterX3250 +
                        (p3250.x - hboxCenterMm3250) *
                        pxmm3250,

                hboxObservedY3250 -
                        (p3250.y - hboxYmm3250) *
                        pxmm3250
            )
        }
    }
    private fun buildGlobalPupilFrame3250(
        pLeftGlobal3250: PointF,
        pRightGlobal3250: PointF
    ): GlobalPupilFrame3250? {

        val dx3250 =
            pRightGlobal3250.x - pLeftGlobal3250.x

        val dy3250 =
            pRightGlobal3250.y - pLeftGlobal3250.y

        val dist3250 =
            hypot(
                dx3250.toDouble(),
                dy3250.toDouble()
            ).toFloat()

        if (!dist3250.isFinite() || dist3250 <= 1f) {
            return null
        }

        val ux3250 = dx3250 / dist3250
        val uy3250 = dy3250 / dist3250

        // perpendicular exacta a la línea pupilar
        val vx3250 = -uy3250
        val vy3250 = ux3250

        val origin3250 =
            PointF(
                (pLeftGlobal3250.x + pRightGlobal3250.x) * 0.5f,
                (pLeftGlobal3250.y + pRightGlobal3250.y) * 0.5f
            )

        return GlobalPupilFrame3250(
            originGlobal3250 = origin3250,
            ux3250 = ux3250,
            uy3250 = uy3250,
            vx3250 = vx3250,
            vy3250 = vy3250,
            pupilDistancePx3250 = dist3250
        )
    }
    private fun globalToPupilFrame3250(
        pGlobal3250: PointF,
        frame3250: GlobalPupilFrame3250
    ): PointF {

        val dx3250 =
            pGlobal3250.x - frame3250.originGlobal3250.x

        val dy3250 =
            pGlobal3250.y - frame3250.originGlobal3250.y

        return PointF(
            dx3250 * frame3250.ux3250 +
                    dy3250 * frame3250.uy3250,

            dx3250 * frame3250.vx3250 +
                    dy3250 * frame3250.vy3250
        )
    }
    private fun dumpGlobalPupilFrame3250(
        ctx3250: Context,
        stillBmp3250: Bitmap,
        pLeft3250: PointF,
        pRight3250: PointF
    ) {
        val dbg3250 =
            stillBmp3250.copy(
                Bitmap.Config.ARGB_8888,
                true
            )

        val canvas3250 =
            android.graphics.Canvas(dbg3250)

        val linePaint3250 =
            android.graphics.Paint(
                android.graphics.Paint.ANTI_ALIAS_FLAG
            ).apply {
                color = Color.GREEN
                strokeWidth = 6f
                style = android.graphics.Paint.Style.STROKE
            }

        val pointPaint3250 =
            android.graphics.Paint(
                android.graphics.Paint.ANTI_ALIAS_FLAG
            ).apply {
                color = Color.RED
                style = android.graphics.Paint.Style.FILL
            }

        val centerPaint3250 =
            android.graphics.Paint(
                android.graphics.Paint.ANTI_ALIAS_FLAG
            ).apply {
                color = Color.YELLOW
                style = android.graphics.Paint.Style.FILL
            }

        val midX3250 =
            (pLeft3250.x + pRight3250.x) * 0.5f

        val midY3250 =
            (pLeft3250.y + pRight3250.y) * 0.5f

        // línea REAL entre las dos pupilas
        canvas3250.drawLine(
            pLeft3250.x,
            pLeft3250.y,
            pRight3250.x,
            pRight3250.y,
            linePaint3250
        )

        // pupilas
        canvas3250.drawCircle(
            pLeft3250.x,
            pLeft3250.y,
            10f,
            pointPaint3250
        )

        canvas3250.drawCircle(
            pRight3250.x,
            pRight3250.y,
            10f,
            pointPaint3250
        )

        // centro exacto de la línea
        canvas3250.drawCircle(
            midX3250,
            midY3250,
            12f,
            centerPaint3250
        )

        saveDebugBitmap3250(
            ctx3250,
            dbg3250,
            "global_pupil_frame"
        )

        dbg3250.recycle()
    }
    private fun buildRoiFrameFromPupilLine3250(
        stillBmp3250: Bitmap,
        pLeft3250: PointF,
        pRight3250: PointF,
        filHboxMm3250: Double,
        filVboxMm3250: Double
    ): RoiFrame3250? {

        val dx3250 =
            pRight3250.x - pLeft3250.x

        val dy3250 =
            pRight3250.y - pLeft3250.y

        val pupilDistancePx3250 =
            hypot(
                dx3250.toDouble(),
                dy3250.toDouble()
            ).toFloat()

        if (
            !pupilDistancePx3250.isFinite() ||
            pupilDistancePx3250 <= 1f
        ) {
            return null
        }

        // Centro REAL de la línea de pupilas.
        val midX3250 =
            (pLeft3250.x + pRight3250.x) * 0.5f

        val midY3250 =
            (pLeft3250.y + pRight3250.y) * 0.5f

        // Misma escala aproximada que ya usamos,
        // pero ahora desde la distancia REAL entre ambas pupilas.
        val pxPerMmGuess3250 =
            (pupilDistancePx3250 / 65f)
                .coerceIn(
                    3.0f,
                    12.0f
                )

        val expWpx3250 =
            filHboxMm3250.toFloat() *
                    pxPerMmGuess3250

        val expHpx3250 =
            filVboxMm3250.toFloat() *
                    pxPerMmGuess3250

        // ---------------------------------------------------------
        // MISMA POLÍTICA DEL ROI ACTUAL:
        //
        // ancho por ojo:
        // max(expW * 1.40, expW + 80)
        //
        // ahora primero hacemos EL FRAME COMPLETO.
        // ---------------------------------------------------------
        val eyeWidth3250 =
            max(
                expWpx3250 * 1.50f,
                expWpx3250 + 80f
            )

        val frameWRequested3250 =
            eyeWidth3250 * 2f

        val frameHRequested3250 =
            expHpx3250 * 1.60f + 90f

        // ---------------------------------------------------------
        // El frame queda centrado en X sobre el punto medio
        // de las pupilas.
        //
        // No usamos midline.
        // No usamos bridgeY.
        // No alineamos Y de ninguna pupila.
        // ---------------------------------------------------------

        val maxHalfW3250 =
            min(
                midX3250,
                stillBmp3250.width.toFloat() - midX3250
            )
                .coerceAtLeast(1f)

        val halfW3250 =
            min(
                frameWRequested3250 * 0.5f,
                maxHalfW3250
            )

        // Conservamos la ubicación vertical del ROI actual:
        // referencia al 45% desde arriba / 55% hacia abajo.
        val maxHFromTop3250 =
            midY3250 / 0.40f

        val maxHFromBottom3250 =
            (
                    stillBmp3250.height.toFloat() -
                            midY3250
                    ) / 0.60f

        val frameH3250 =
            min(
                frameHRequested3250,
                min(
                    maxHFromTop3250,
                    maxHFromBottom3250
                )
            )
                .coerceAtLeast(2f)

        val left3250 =
            midX3250 - halfW3250

        val right3250 =
            midX3250 + halfW3250

        val top3250 =
            midY3250 -
                    frameH3250 * 0.40f

        val bottom3250 =
            midY3250 +
                    frameH3250 * 0.60f

        val rect3250 =
            RectF(
                left3250,
                top3250,
                right3250,
                bottom3250
            )

        Log.d(
            TAG,
            "ROI_FRAME3250 " +
                    "pLeft=$pLeft3250 " +
                    "pRight=$pRight3250 " +
                    "mid=($midX3250,$midY3250) " +
                    "pupilDist=$pupilDistancePx3250 " +
                    "pxmmGuess=$pxPerMmGuess3250 " +
                    "expW=$expWpx3250 expH=$expHpx3250 " +
                    "frameW=${rect3250.width()} " +
                    "frameH=${rect3250.height()} " +
                    "rect=$rect3250 " +
                    "splitX=$midX3250"
        )

        return RoiFrame3250(
            rectGlobal3250 = rect3250,
            splitXGlobal3250 = midX3250,
            pupilMidGlobal3250 =
                PointF(
                    midX3250,
                    midY3250
                ),
            pupilDistancePx3250 =
                pupilDistancePx3250,
            pxPerMmGuess3250 =
                pxPerMmGuess3250
        )
    }
    private fun buildRoiAndRimSourceFromFrame3250(
        ctx: Context,
        stillBmp: Bitmap,
        iris: IrisPack3250,
        pm: PupilsMidPack3250,
        roiFrame3250: RoiFrame3250,
        saveRingRoiDebug: Boolean
    ): RoiSrcPack3250 {

        // ---------------------------------------------------------
        // 1) EL FRAME YA ESTÁ DECIDIDO.
        // Clamp una sola vez sobre el frame padre.
        // ---------------------------------------------------------
        val frameRect3250 =
            clampRectFToBmp3250(
                roiFrame3250.rectGlobal3250,
                stillBmp.width,
                stillBmp.height
            )

        val splitX3250 =
            roiFrame3250.splitXGlobal3250
                .coerceIn(
                    frameRect3250.left + 2f,
                    frameRect3250.right - 2f
                )

        // ---------------------------------------------------------
        // 2) DOS MITADES GEOMÉTRICAS.
        // Todavía NO son OD/OI.
        // ---------------------------------------------------------
        val leftHalf3250 =
            RectF(
                frameRect3250.left,
                frameRect3250.top,
                splitX3250,
                frameRect3250.bottom
            )

        val rightHalf3250 =
            RectF(
                splitX3250,
                frameRect3250.top,
                frameRect3250.right,
                frameRect3250.bottom
            )

        // ---------------------------------------------------------
        // 3) SÓLO ETIQUETAMOS LAS MITADES.
        //
        // La pupila OD/OI NO modifica geometría.
        // Únicamente dice cuál mitad es OD y cuál es OI.
        // ---------------------------------------------------------
        val odIsLeftHalf3250 =
            pm.pupilOdDet.x < splitX3250

        val roiOdRectF3250 =
            if (odIsLeftHalf3250) {
                leftHalf3250
            } else {
                rightHalf3250
            }

        val roiOiRectF3250 =
            if (odIsLeftHalf3250) {
                rightHalf3250
            } else {
                leftHalf3250
            }

        // ---------------------------------------------------------
        // 4) RECT OpenCV DESDE ESAS MISMAS MITADES.
        // ---------------------------------------------------------
        val roiOdCv3250 =
            rectFToCvRect3250(
                roiOdRectF3250,
                stillBmp.width,
                stillBmp.height
            )

        val roiOiCv3250 =
            rectFToCvRect3250(
                roiOiRectF3250,
                stillBmp.width,
                stillBmp.height
            )

        // ---------------------------------------------------------
        // 5) CEJAS:
        // NO participan de la geometría del ROI.
        // Sólo preservamos la información anatómica downstream.
        //
        // iris.pLeft / browLeft pertenecen al mismo lado landmark.
        // ---------------------------------------------------------
        val leftLandmarkIsOd3250 =
            iris.pLeft
                ?.let { p3250 ->
                    kotlin.math.abs(
                        p3250.x - pm.pupilOdDet.x
                    ) <=
                            kotlin.math.abs(
                                p3250.x - pm.pupilOiDet.x
                            )
                }

        val browBottomOdY3250 =
            when (leftLandmarkIsOd3250) {
                true ->
                    iris.browLeftBottomYpx

                false ->
                    iris.browRightBottomYpx

                null ->
                    null
            }

        val browBottomOiY3250 =
            when (leftLandmarkIsOd3250) {
                true ->
                    iris.browRightBottomYpx

                false ->
                    iris.browLeftBottomYpx

                null ->
                    null
            }

        Log.d(
            TAG,
            "ROI_FRAME_SPLIT3250 " +
                    "frame=$frameRect3250 " +
                    "splitX=$splitX3250 " +
                    "odIsLeft=$odIsLeftHalf3250 " +
                    "pOD=${pm.pupilOdDet} " +
                    "pOI=${pm.pupilOiDet} " +
                    "roiOD=$roiOdRectF3250 " +
                    "roiOI=$roiOiRectF3250"
        )

        // ---------------------------------------------------------
        // 6) DEBUG EXISTENTE.
        // No inventamos otro sistema de guardado.
        // ---------------------------------------------------------
        if (saveRingRoiDebug) {

            cropBitmap(
                stillBmp,
                frameRect3250
            )?.let { bmp3250 ->
                saveDebugBitmap3250(
                    ctx,
                    bmp3250,
                    "roi_frame_full"
                )
                bmp3250.recycle()
            }

            cropBitmap(
                stillBmp,
                roiOdRectF3250
            )?.let { bmp3250 ->
                saveDebugBitmap3250(
                    ctx,
                    bmp3250,
                    "roi_od"
                )
                bmp3250.recycle()
            }

            cropBitmap(
                stillBmp,
                roiOiRectF3250
            )?.let { bmp3250 ->
                saveDebugBitmap3250(
                    ctx,
                    bmp3250,
                    "roi_oi"
                )
                bmp3250.recycle()
            }
        }

        // ---------------------------------------------------------
        // 7) ADAPTADOR AL RoiSrcPack3250 EXISTENTE.
        //
        // Los nombres bridgeRowY / midXBridge son legacy.
        // Acá NO construyen nada:
        // sólo transportamos centro Y del frame y split X
        // porque el pack todavía los exige downstream.
        // ---------------------------------------------------------
        return RoiSrcPack3250(
            roiOdRectF = roiOdRectF3250,
            roiOiRectF = roiOiRectF3250,

            roiOdCv = roiOdCv3250,
            roiOiCv = roiOiCv3250,

            pxPerMmGuessFace =
                roiFrame3250.pxPerMmGuess3250,

            bridgeRowYGlobal3250 =
                roiFrame3250.pupilMidGlobal3250.y,

            midXBridgeGlobal3250 =
                splitX3250,

            rimSrcBmp =
                stillBmp,

            rimSrcBmpToRecycle =
                null,

            browBottomOdY =
                browBottomOdY3250,

            browBottomOiY =
                browBottomOiY3250
        )
    }
}
