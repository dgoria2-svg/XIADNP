package com.dg.precaldnp.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.RectF
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.StringRes
import androidx.core.graphics.createBitmap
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
import com.dg.precaldnp.facepipeline.construction.DnpEvidenceMapBuilder3250
import com.dg.precaldnp.facepipeline.fit.EyeFitResult3250
import com.dg.precaldnp.facepipeline.fit.PieceAgwsHitDebug3250
import com.dg.precaldnp.facepipeline.fit.PieceAgwsWindowDebug3250
import com.dg.precaldnp.facepipeline.fit.PieceInHoleFit3250
import com.dg.precaldnp.facepipeline.fit.PieceInHoleFitInput3250
import com.dg.precaldnp.facepipeline.fit.PieceInHoleFitResult3250
import com.dg.precaldnp.facepipeline.fit.PieceInHoleSeedPose3250
import com.dg.precaldnp.facepipeline.metrics.DnpMetricsBuilder3250
import com.dg.precaldnp.facepipeline.render.debug.DnpDebugStageDumper3250
import com.dg.precaldnp.facepipeline.seed.AgwsSeedRunner3250
import com.dg.precaldnp.facepipeline.seed.AgwsSeedResult3250
import com.dg.precaldnp.facepipeline.seed.DebugPieceInHole3250
import com.dg.precaldnp.facepipeline.seed.FilSeedBuilder3250
import com.dg.precaldnp.facepipeline.seed.InnerConnectivityGraph3250
import com.dg.precaldnp.facepipeline.seed.IrisRadialHole3250
import com.dg.precaldnp.facepipeline.seed.PupilLineXGate3250
import com.dg.precaldnp.facepipeline.seed.SemanticSeedGuide3250
import com.dg.precaldnp.model.DnpShotHint3250
import com.dg.precaldnp.model.MeasurementResult
import com.dg.precaldnp.model.ShapeTraceResult
import com.dg.precaldnp.model.WorkEye3250
import com.dg.precaldnp.vision.BiSeNetFaceParser3250
import com.dg.precaldnp.vision.EdgeMapBuilder3250
import com.dg.precaldnp.vision.EdgeMapFebAudit3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250
import com.dg.precaldnp.vision.EyeEllipseMask3250
import com.dg.precaldnp.vision.FilContourBuilder3250
import com.dg.precaldnp.vision.IrisDnpLandmarker3250
import com.dg.precaldnp.vision.PolyArcFilFit3250
import com.dg.precaldnp.vision.PupilFrameEngine3250
import com.dg.precaldnp.vision.SemanticEyeglassPrior3250
import org.opencv.core.Rect
import java.io.ByteArrayInputStream
import java.lang.Math.toRadians
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt


@Suppress("SameParameterValue")
object DnpFacePipeline3250 {

    private const val TAG = "DnpFacePipeline3250"
    private const val EDGE_DIAG_NO_FIL_GUIDANCE_3250 = true
    private const val DEBUG_EDGE_DUMPS_3250 = false
    private const val DEBUG_EDGE_FEB_AUDIT_3250 = true
    private const val USE_FEB_EDGE_PLUS_EYE_MASK_3250 = false
    private const val DEBUG_GREEN_FIT_DUMP_3250 = false
    private const val DEBUG_GREEN_MICRO_FIT_DUMP_3250 = false
    private const val DEBUG_INNER_CONNECTIVITY_DUMPS_3250 = false
    private const val DEBUG_PREFIL_BOX_LAYERS_DUMP_3250 = false
    private const val DEBUG_PRINCIPAL_INNER_AUDIT_DUMP_3250 = false
    private const val DEBUG_HOLE_EVIDENCE_FIT_DUMP_3250 = false
    private const val DEBUG_IRIS_RADIAL_HOLE_DUMP_3250 = false
    private const val USE_RAW_FILTERED_TO_SEED_3250 = false
    private const val MAX_FINAL_FIT_CANDIDATES_3250 = 80
    private const val MAX_FINAL_FIT_POINTS_3250 = 700
    private const val MAX_FINAL_FIT_FIL_SAMPLES_3250 = 160
    private const val FINAL_FIT_TIMEOUT_MS_3250 = 1500L
    private const val DEBUG_VERBOSE_3250 = false
    private const val STAGE_WARN_MS_3250 = 1500L
    private const val STAGE_FATAL_MS_3250 = 8000L
    private val stageTimingsLocal3250 = ThreadLocal<MutableMap<String, Long>?>()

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
        val earPolysFineGlobal3250: List<List<PointF>> = emptyList()
    )

    data class BoxesPack3250(
        val boxOdF: RectF,
        val boxOiF: RectF,
        val leftIsReal: Boolean,
        val rightIsReal: Boolean
    )

    data class PupilPick(
        val od: PointF,
        val oi: PointF,
        val estimated: Boolean,
        val src: String
    )
    class FrontMaskPack3250(
        val workMaskFullU8: ByteArray?,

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
        st: ShapeTraceResult,
        sp: DnpShotHint3250,
        filHboxMm: Double,
        filVboxMm: Double,
        filOdMm: FilContourBuilder3250.ContourMm3250,
        filOiMm: FilContourBuilder3250.ContourMm3250,
        orderId3250: String,
        irisEngine: IrisDnpLandmarker3250?,
        pupilEngine: PupilFrameEngine3250,
        filOverInnerMmPerSide: Double,
        saveRingRoiDebug: Boolean = false,
        saveEdgeArcfitDebugToGallery3250: Boolean = false,
        stage: StageCb3250? = null
    ): MeasureOut3250 {

        val stillBmp = loadBitmapOriented(ctx, savedUri)
            ?: return recoverableMeasureOut3250(
                savedUri = savedUri,
                reason3250 = "No se pudo leer la foto."
            )
        val pipelineTiming3250 = linkedMapOf<String, Long>()
        val pipelineStartMs3250 = android.os.SystemClock.elapsedRealtime()
        stageTimingsLocal3250.set(pipelineTiming3250)
        auditCaptureQuality3250(ctx, savedUri, stillBmp, null, "FULL")

        val spStill3250 = sp

        Log.d(
            "SHOT_HINT_3250",
            "still=${stillBmp.width}x${stillBmp.height} " +
                    "workEye=${sp.workEye3250} " +
                    "rightBox=${sp.rightBoxPreview} realR=${sp.rightBoxReal3250} " +
                    "leftBox=${sp.leftBoxPreview} realL=${sp.leftBoxReal3250}"
        )
        fun mapPointHintPreviewToStill3250(p: PointF?): PointF? {
    if (p == null) return null

    val vw = sp.previewWidth.coerceAtLeast(1).toFloat()
    val vh = sp.previewHeight.coerceAtLeast(1).toFloat()
    val sw = stillBmp.width.toFloat()
    val sh = stillBmp.height.toFloat()

    val scale = max(vw / sw, vh / sh)
    val drawnW = sw * scale
    val drawnH = sh * scale
    val dx = (drawnW - vw) * 0.5f
    val dy = (drawnH - vh) * 0.5f

    return PointF(
        ((p.x + dx) / scale).coerceIn(0f, sw - 1f),
        ((p.y + dy) / scale).coerceIn(0f, sh - 1f)
    )
}

fun mapRectHintPreviewToStill3250(r: RectF?): RectF? {
    if (r == null) return null

    val p1 = mapPointHintPreviewToStill3250(PointF(r.left, r.top)) ?: return null
    val p2 = mapPointHintPreviewToStill3250(PointF(r.right, r.bottom)) ?: return null

    return RectF(
        min(p1.x, p2.x),
        min(p1.y, p2.y),
        max(p1.x, p2.x),
        max(p1.y, p2.y)
    )
}
        val odBoxHintStill3250 = mapRectHintPreviewToStill3250(sp.rightBoxPreview)
        val oiBoxHintStill3250 = mapRectHintPreviewToStill3250(sp.leftBoxPreview)
        val odCenterHintStill3250 = mapPointHintPreviewToStill3250(sp.pupilRightPreview)
        val oiCenterHintStill3250 = mapPointHintPreviewToStill3250(sp.pupilLeftPreview)

        Log.d(
            "SHOT_HINT_STILL_3250",
            "still=${stillBmp.width}x${stillBmp.height} " +
                    "preview=${sp.previewWidth}x${sp.previewHeight} " +
                    "odBoxStill=$odBoxHintStill3250 " +
                    "oiBoxStill=$oiBoxHintStill3250 " +
                    "odCenterStill=$odCenterHintStill3250 " +
                    "oiCenterStill=$oiCenterHintStill3250"
        )
        logFilParseContract3250("OD", filOdMm)
        logFilParseContract3250("OI", filOiMm)
        logFilReferences3250("OD", filOdMm)
        logFilReferences3250("OI", filOiMm)
        // 1) Landmarks primero
        val iris = traceStage3250("estimate_iris_landmarks") {
            estimateIrisPack3250(ctx, stillBmp, irisEngine)
        }

        // 2) Boxes still
        val boxes = traceStage3250("resolve_boxes_mapping") {
            resolveBoxesStill3250(stillBmp, sp, filHboxMm, filVboxMm)
        }

        // 3) topKill + máscara full simple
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
        val roiSrc = traceStage3250("build_roi") {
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
        val browFrontY3250 = listOfNotNull(
            roiSrc.browBottomOdY,
            roiSrc.browBottomOiY
        ).minOrNull()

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
        val captureQualityOd3250 = auditCaptureQuality3250(ctx, savedUri, stillBmp, roiOdEdgeGlobal3250, "OD")
        val captureQualityOi3250 = auditCaptureQuality3250(ctx, savedUri, stillBmp, roiOiEdgeGlobal3250, "OI")
        val edgeCaptureProfile3250 = selectEdgeCaptureProfile3250(captureQualityOd3250, captureQualityOi3250)
        Log.d(TAG, "CAPTURE_PROFILE3250 scope=EDGE_ROI selected=$edgeCaptureProfile3250 od=${captureQualityOd3250.profile3250} oi=${captureQualityOi3250.profile3250}")

        Log.d(
            TAG,
            "ROI_OFFICIAL OD stage=construction source=roiFromMidline reason=construction_adapter fitState=NA rectF=${roiSrc.roiOdRectF} rectI=$roiOdEdgeGlobal3250"
        )

        Log.d(
            TAG,
            "ROI_OFFICIAL OI stage=construction source=roiFromMidline reason=construction_adapter fitState=NA rectF=${roiSrc.roiOiRectF} rectI=$roiOiEdgeGlobal3250"
        )

        val edgeAnatomyMasksOd3250 = buildEdgeAnatomyMasksRoiLocal3250(
            eyeLabel3250 = "OD",
            iris3250 = iris,
            roi3250 = roiOdEdgeGlobal3250,
            pupilGlobal3250 = pm.pupilOdForRoi,
            pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace,
            w3250 = roiOdEdgeGlobal3250.width(),
            h3250 = roiOdEdgeGlobal3250.height()
        )

        val edgeAnatomyMasksOi3250 = buildEdgeAnatomyMasksRoiLocal3250(
            eyeLabel3250 = "OI",
            iris3250 = iris,
            roi3250 = roiOiEdgeGlobal3250,
            pupilGlobal3250 = pm.pupilOiForRoi,
            pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace,
            w3250 = roiOiEdgeGlobal3250.width(),
            h3250 = roiOiEdgeGlobal3250.height()
        )

        val edgePackOd3250 = traceStage3250("edge_od") {
            try {
                EdgeMapBuilder3250.buildRoiEdgePackFromBitmap3250(
                ctx = ctx,
                stillBmp = stillBmp,
                roiRectGlobal3250 = roiOdEdgeGlobal3250,
                params3250 = EdgeMapBuilder3250.Params3250(
                    blurK3250 = 3,
                    scorePercentile3250 = 95.0,
                    scoreMinFrac3250 = 0.12,
                    cannyHighPercentile3250 = 92.0,
                    cannyLowFrac3250 = 0.45,
                    cannyIgnoreZeros3250 = true,
                    closeRadius3250 = 1,
                    bridgeGapPx3250 = 5,
                    bridgeMinRunPx3250 = 2,
                    dilateIters3250 = 1,
                    diagnosticNoFilGuidance3250 = EDGE_DIAG_NO_FIL_GUIDANCE_3250,
                    debugSaveToGallery3250 = DEBUG_EDGE_DUMPS_3250,
                    captureProfile3250 = captureQualityOd3250.profile3250,
                    pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace,
                    lapVar3250 = captureQualityOd3250.lapVar,
                    contrastRange3250 = captureQualityOd3250.contrastRange
                ),
                debugTag3250 = "OD",

                filGeometryPtsGlobal3250 = null,
                softVetoMaskRoiU83250 = edgeAnatomyMasksOd3250.softVetoU83250,
                vetoMaskRoiU83250 = edgeAnatomyMasksOd3250.hardVetoU83250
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
                ctx = ctx,
                stillBmp = stillBmp,
                roiRectGlobal3250 = roiOiEdgeGlobal3250,
                params3250 = EdgeMapBuilder3250.Params3250(
                    blurK3250 = 3,
                    scorePercentile3250 = 95.0,
                    scoreMinFrac3250 = 0.12,
                    cannyHighPercentile3250 = 92.0,
                    cannyLowFrac3250 = 0.45,
                    cannyIgnoreZeros3250 = true,
                    closeRadius3250 = 1,
                    bridgeGapPx3250 = 5,
                    bridgeMinRunPx3250 = 2,
                    dilateIters3250 = 1,
                    diagnosticNoFilGuidance3250 = EDGE_DIAG_NO_FIL_GUIDANCE_3250,
                    debugSaveToGallery3250 = DEBUG_EDGE_DUMPS_3250,
                    captureProfile3250 = captureQualityOi3250.profile3250,
                    pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace,
                    lapVar3250 = captureQualityOi3250.lapVar,
                    contrastRange3250 = captureQualityOi3250.contrastRange
                ),
                debugTag3250 = "OI",

                filGeometryPtsGlobal3250 = null,
                softVetoMaskRoiU83250 = edgeAnatomyMasksOi3250.softVetoU83250,
                vetoMaskRoiU83250 = edgeAnatomyMasksOi3250.hardVetoU83250
                )
            } catch (t: Throwable) {
                Log.e(TAG, "CHK3250 FAIL ROI EDGE OI", t)
                return recoverableMeasureOut3250(
                    savedUri = savedUri,
                    reason3250 = "ROI edge OI failed: ${t.javaClass.simpleName}"
                )
            }
        }
        fun pupilLineSeedLocal3250(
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

        fun placeFilFromParserAtSeed3250(
            eyeLabel3250: String,
            contour3250: FilContourBuilder3250.ContourMm3250,
            roi3250: android.graphics.Rect,
            pupilGlobal3250: PointF,
            pxPerMmGuess3250: Float
        ): List<PointF> {
            val pupilLocal3250 = PointF(
                pupilGlobal3250.x - roi3250.left.toFloat(),
                pupilGlobal3250.y - roi3250.top.toFloat()
            )
            val seedLocal3250 = pupilLineSeedLocal3250(
                roiW3250 = roi3250.width(),
                roiH3250 = roi3250.height(),
                pupilLocal3250 = pupilLocal3250
            )
            val pxMm3250 = pxPerMmGuess3250.takeIf { it.isFinite() && it > 0f } ?: 1f
            val centerMm3250 = contour3250.bboxCenterMm
            Log.d(
                TAG,
                "FIL_FROM_PARSER3250[$eyeLabel3250] pts=${contour3250.ptsMm.size} " +
                    "bboxCenterMm=${formatPointF3250(centerMm3250)} " +
                    "hboxFromPts=${fmtD3250(contour3250.hboxFromPts)} vboxFromPts=${fmtD3250(contour3250.vboxFromPts)} " +
                    "hboxFile=${fmtD3250(contour3250.hboxFileMm3250)} vboxFile=${fmtD3250(contour3250.vboxFileMm3250)}"
            )
            fun mmToSeedLocalPx3250(p3250: PointF): PointF {
                return PointF(
                    seedLocal3250.x + (p3250.x - centerMm3250.x) * pxMm3250,
                    seedLocal3250.y - (p3250.y - centerMm3250.y) * pxMm3250
                )
            }
            val placed3250 = contour3250.ptsMm.map { p3250 ->
                mmToSeedLocalPx3250(p3250)
            }
            val placedBox3250 = bboxOf3250(placed3250)
            val pA90Mm3250 = nearestFilPointByAngleMm3250(contour3250.ptsMm, 90.0)
            val pA270Mm3250 = nearestFilPointByAngleMm3250(contour3250.ptsMm, 270.0)
            val pA90Px3250 = pA90Mm3250?.let { mmToSeedLocalPx3250(it) }
            val pA270Px3250 = pA270Mm3250?.let { mmToSeedLocalPx3250(it) }
            val a90IsUpper3250 = pA90Px3250?.let { it.y < seedLocal3250.y } == true
            val a270IsLower3250 = pA270Px3250?.let { it.y > seedLocal3250.y } == true
            Log.d(
                TAG,
                "FIL_Y_AXIS_AUDIT3250[$eyeLabel3250] " +
                    "pA90_mm=${formatPointF3250(pA90Mm3250)} pA270_mm=${formatPointF3250(pA270Mm3250)} " +
                    "pA90_px=${formatPointF3250(pA90Px3250)} pA270_px=${formatPointF3250(pA270Px3250)} " +
                    "centerY=${fmt13250(seedLocal3250.y)} expectA90Upper=$a90IsUpper3250 expectA270Lower=$a270IsLower3250"
            )
            Log.d(
                TAG,
                "FIL_INITIAL_FROM_SEED3250[$eyeLabel3250] source=FIL_INITIAL_FROM_SEED " +
                    "seedLocal=${formatPointF3250(seedLocal3250)} pupilLocal=${formatPointF3250(pupilLocal3250)} " +
                    "pxmm=${fmt13250(pxMm3250)} bboxLocal=${formatRectF3250(placedBox3250)} " +
                    "centerLocal=${formatPointF3250(placedBox3250?.let { PointF(it.centerX(), it.centerY()) })}"
            )
            return placed3250
        }

        val filPtsOdLocalForSemantic3250 = placeFilFromParserAtSeed3250(
            eyeLabel3250 = "OD",
            contour3250 = filOdMm,
            roi3250 = edgePackOd3250.roiRectGlobal3250,
            pupilGlobal3250 = pm.pupilOdForRoi,
            pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace
        )

        val filPtsOiLocalForSemantic3250 = placeFilFromParserAtSeed3250(
            eyeLabel3250 = "OI",
            contour3250 = filOiMm,
            roi3250 = edgePackOi3250.roiRectGlobal3250,
            pupilGlobal3250 = pm.pupilOiForRoi,
            pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace
        )

        val currentEdgeInputOdU83250 = edgePackOd3250.detectorInputU83250
        val currentEdgeInputOiU83250 = edgePackOi3250.detectorInputU83250
        val febEyeMaskedOd3250 = EdgeMapFebAudit3250.buildFebEyeMaskedFromRoiPack3250(
            pack3250 = edgePackOd3250,
            eyeMaskU83250 = edgeAnatomyMasksOd3250.febEyeMaskU83250,
            eyeLabel3250 = "OD"
        )
        val febEyeMaskedOi3250 = EdgeMapFebAudit3250.buildFebEyeMaskedFromRoiPack3250(
            pack3250 = edgePackOi3250,
            eyeMaskU83250 = edgeAnatomyMasksOi3250.febEyeMaskU83250,
            eyeLabel3250 = "OI"
        )
        Log.d(
            TAG,
            "EDGE_FEB_PLUS_EYE_MASK3250[OD] baseNZ=${febEyeMaskedOd3250.baseNz3250} " +
                "eyeMaskNZ=${febEyeMaskedOd3250.eyeMaskNz3250} finalNZ=${febEyeMaskedOd3250.finalNz3250}"
        )
        Log.d(
            TAG,
            "EDGE_FEB_PLUS_EYE_MASK3250[OI] baseNZ=${febEyeMaskedOi3250.baseNz3250} " +
                "eyeMaskNZ=${febEyeMaskedOi3250.eyeMaskNz3250} finalNZ=${febEyeMaskedOi3250.finalNz3250}"
        )

        val officialEdgeInputSource3250 =
            if (USE_FEB_EDGE_PLUS_EYE_MASK_3250) "FEB_PLUS_EYE_MASK" else "CURRENT"
        val officialEdgeInputOdU83250 =
            if (USE_FEB_EDGE_PLUS_EYE_MASK_3250) febEyeMaskedOd3250.finalU83250 else currentEdgeInputOdU83250
        val officialEdgeInputOiU83250 =
            if (USE_FEB_EDGE_PLUS_EYE_MASK_3250) febEyeMaskedOi3250.finalU83250 else currentEdgeInputOiU83250
        val activeBinaryInputSource3250 =
            if (USE_FEB_EDGE_PLUS_EYE_MASK_3250) "feb_plus_eye_mask" else "edge_febv2_detector_input"

        Log.d(TAG, "EDGE_SOURCE_SELECT3250[OD] source=$officialEdgeInputSource3250")
        Log.d(TAG, "EDGE_SOURCE_SELECT3250[OI] source=$officialEdgeInputSource3250")

        if (DEBUG_EDGE_FEB_AUDIT_3250) {
            try {
                EdgeMapFebAudit3250.dumpCurrentOutputFromRoiPack3250(
                    ctx = ctx,
                    pack3250 = edgePackOd3250,
                    eyeLabel3250 = "OD"
                )
                EdgeMapFebAudit3250.dumpCurrentOutputFromRoiPack3250(
                    ctx = ctx,
                    pack3250 = edgePackOi3250,
                    eyeLabel3250 = "OI"
                )
                EdgeMapFebAudit3250.dumpFromRoiPack3250(
                    ctx = ctx,
                    pack3250 = edgePackOd3250,
                    eyeLabel3250 = "OD"
                )
                EdgeMapFebAudit3250.dumpFromRoiPack3250(
                    ctx = ctx,
                    pack3250 = edgePackOi3250,
                    eyeLabel3250 = "OI"
                )
                EdgeMapFebAudit3250.dumpFebEyeMasked3250(
                    ctx = ctx,
                    result3250 = febEyeMaskedOd3250,
                    eyeLabel3250 = "OD"
                )
                EdgeMapFebAudit3250.dumpFebEyeMasked3250(
                    ctx = ctx,
                    result3250 = febEyeMaskedOi3250,
                    eyeLabel3250 = "OI"
                )
                EdgeMapFebAudit3250.dumpSourceCompare3250(
                    ctx = ctx,
                    currentU83250 = currentEdgeInputOdU83250,
                    febEyeMasked3250 = febEyeMaskedOd3250,
                    eyeLabel3250 = "OD"
                )
                EdgeMapFebAudit3250.dumpSourceCompare3250(
                    ctx = ctx,
                    currentU83250 = currentEdgeInputOiU83250,
                    febEyeMasked3250 = febEyeMaskedOi3250,
                    eyeLabel3250 = "OI"
                )
            } catch (t: Throwable) {
                Log.e(TAG, "EDGE_FEB_AUDIT3250 dump failed", t)
            }
        }

        Log.d(
            TAG,
            "OFFICIAL_EDGE_INPUT3250[OD] source=$officialEdgeInputSource3250 " +
                "inputNZ=${countNzU83250(officialEdgeInputOdU83250)} edgeRawNZ=${countNzU83250(edgePackOd3250.edgeRawU83250)}"
        )
        Log.d(
            TAG,
            "OFFICIAL_EDGE_INPUT3250[OI] source=$officialEdgeInputSource3250 " +
                "inputNZ=${countNzU83250(officialEdgeInputOiU83250)} edgeRawNZ=${countNzU83250(edgePackOi3250.edgeRawU83250)}"
        )

        val preSeedEdgeOd3250 = officialEdgeInputOdU83250
        val preSeedEdgeOi3250 = officialEdgeInputOiU83250
        Log.d(
            TAG,
            "ARCFIT_INPUT_SOURCE3250[OD] source=$officialEdgeInputSource3250 " +
                "inputNZ=${countNzU83250(preSeedEdgeOd3250)} roiW=${edgePackOd3250.w3250} roiH=${edgePackOd3250.h3250}"
        )
        Log.d(
            TAG,
            "ARCFIT_INPUT_SOURCE3250[OI] source=$officialEdgeInputSource3250 " +
                "inputNZ=${countNzU83250(preSeedEdgeOi3250)} roiW=${edgePackOi3250.w3250} roiH=${edgePackOi3250.h3250}"
        )

        fun extractOfficialRimPolys3250(
            eyeLabel3250: String,
            edgeU83250: ByteArray,
            w3250: Int,
            h3250: Int,
            roiLeft3250: Int,
            roiTop3250: Int
        ): EdgeMapPolylineDebug3250.Result3250 {
            return traceStage3250("polyline_extract") {
                val raw3250 = EdgeMapPolylineDebug3250.extractAll3250(
                    edgeU8 = edgeU83250,
                    w = w3250,
                    h = h3250,
                    roiLeft = roiLeft3250,
                    roiTop = roiTop3250,
                    minAreaPx = 1.0,
                    minPerimeterPx = 10.0,
                    minPoints = 6,
                    approxEpsilonPx = 0.0
                )
                val filtered3250 = filterExtractedPolylineNoise3250(
                    eyeLabel3250 = eyeLabel3250,
                    input3250 = raw3250.polylines,
                    roiW3250 = w3250,
                    roiH3250 = h3250
                )
                Log.d(
                    TAG,
                    "POLY_EXTRACT_FILTER3250[$eyeLabel3250] raw=${raw3250.polylines.size} " +
                        "kept=${filtered3250.size} removed=${raw3250.polylines.size - filtered3250.size}"
                )
                EdgeMapPolylineDebug3250.Result3250(filtered3250, raw3250.width, raw3250.height)
            }
        }
fun preSeedPointInsidePolygon3250(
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

        val yi3250 = pi3250.y
        val yj3250 = pj3250.y
        val xi3250 = pi3250.x
        val xj3250 = pj3250.x

        val crosses3250 = (yi3250 > y3250) != (yj3250 > y3250)
        if (crosses3250) {
            val xCross3250 = (xj3250 - xi3250) * (y3250 - yi3250) / ((yj3250 - yi3250) + 0.000001f) + xi3250
            if (x3250 < xCross3250) inside3250 = !inside3250
        }

        j3250 = i3250
    }

    return inside3250
}

fun preSeedDistanceToPolylinePx3250(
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

fun preSeedDistancePointSegmentPx3250(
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
        fun polysGlobalToLocal3250(polys3250: List<List<PointF>>, roi3250: android.graphics.Rect): List<List<PointF>> {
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
        val edgeForPolylineOd3250 = preSeedEdgeOd3250
        val edgeForPolylineOi3250 = preSeedEdgeOi3250
        val normalRawPolysOd3250 = extractOfficialRimPolys3250(
            eyeLabel3250 = "OD",
            edgeU83250 = edgeForPolylineOd3250,
            w3250 = edgePackOd3250.w3250,
            h3250 = edgePackOd3250.h3250,
            roiLeft3250 = edgePackOd3250.roiRectGlobal3250.left,
            roiTop3250 = edgePackOd3250.roiRectGlobal3250.top
        )

        val normalRawPolysOi3250 = extractOfficialRimPolys3250(
            eyeLabel3250 = "OI",
            edgeU83250 = edgeForPolylineOi3250,
            w3250 = edgePackOi3250.w3250,
            h3250 = edgePackOi3250.h3250,
            roiLeft3250 = edgePackOi3250.roiRectGlobal3250.left,
            roiTop3250 = edgePackOi3250.roiRectGlobal3250.top
        )
        val holeRawPolysOd3250 = traceStage3250("hole_raw_polyline_extract_od") {
            EdgeMapPolylineDebug3250.extractAll3250(
                edgeU8 = edgeForPolylineOd3250,
                w = edgePackOd3250.w3250,
                h = edgePackOd3250.h3250,
                roiLeft = edgePackOd3250.roiRectGlobal3250.left,
                roiTop = edgePackOd3250.roiRectGlobal3250.top,
                minAreaPx = 1.0,
                minPerimeterPx = 6.0,
                minPoints = 4,
                approxEpsilonPx = 0.0
            )
        }
        val holeRawPolysOi3250 = traceStage3250("hole_raw_polyline_extract_oi") {
            EdgeMapPolylineDebug3250.extractAll3250(
                edgeU8 = edgeForPolylineOi3250,
                w = edgePackOi3250.w3250,
                h = edgePackOi3250.h3250,
                roiLeft = edgePackOi3250.roiRectGlobal3250.left,
                roiTop = edgePackOi3250.roiRectGlobal3250.top,
                minAreaPx = 1.0,
                minPerimeterPx = 6.0,
                minPoints = 4,
                approxEpsilonPx = 0.0
            )
        }


        Log.d(
            TAG,
            "HOLE_RAW_SOURCE3250[OD] source=$activeBinaryInputSource3250 rawPolys=${holeRawPolysOd3250.polylines.size} " +
                "rawPts=${holeRawPolysOd3250.polylines.sumOf { it.pointsLocal.size }} officialFilteredPolys=${normalRawPolysOd3250.polylines.size} " +
                "officialFilteredPts=${normalRawPolysOd3250.polylines.sumOf { it.pointsLocal.size }}"
        )
        Log.d(
            TAG,
            "HOLE_RAW_SOURCE3250[OI] source=$activeBinaryInputSource3250 rawPolys=${holeRawPolysOi3250.polylines.size} " +
                "rawPts=${holeRawPolysOi3250.polylines.sumOf { it.pointsLocal.size }} officialFilteredPolys=${normalRawPolysOi3250.polylines.size} " +
                "officialFilteredPts=${normalRawPolysOi3250.polylines.sumOf { it.pointsLocal.size }}"
        )

        val preSeedPupilOdLocal3250 = PointF(
            pm.pupilOdForRoi.x - edgePackOd3250.roiRectGlobal3250.left,
            pm.pupilOdForRoi.y - edgePackOd3250.roiRectGlobal3250.top
        )

        val preSeedPupilOiLocal3250 = PointF(
            pm.pupilOiForRoi.x - edgePackOi3250.roiRectGlobal3250.left,
            pm.pupilOiForRoi.y - edgePackOi3250.roiRectGlobal3250.top
        )

        val agwsMidlineOdX3250 = pm.midline3250
            .xAt(pm.pupilOdForRoi.y, stillBmp.width)
            .let { it - edgePackOd3250.roiRectGlobal3250.left }

        val agwsMidlineOiX3250 = pm.midline3250
            .xAt(pm.pupilOiForRoi.y, stillBmp.width)
            .let { it - edgePackOi3250.roiRectGlobal3250.left }

        data class XGateFilSeed3250(
            val filLocal3250: List<PointF>,
            val dx3250: Float,
            val applied3250: Boolean,
            val source3250: String,
            val reason3250: String,
            val initialCenterX3250: Float,
            val shiftedCenterX3250: Float
        )

        fun shiftFilX3250(pts3250: List<PointF>, dx3250: Float, forceCopy3250: Boolean): List<PointF> =
            if (!forceCopy3250 && (!dx3250.isFinite() || abs(dx3250) < 0.001f)) {
                pts3250
            } else {
                val dxSafe3250 = if (dx3250.isFinite()) dx3250 else 0f
                pts3250.map { p3250 -> PointF(p3250.x + dxSafe3250, p3250.y) }
            }

        fun xpairRecenterFilSeed3250(
            eyeLabel3250: String,
            filGuessLocal3250: List<PointF>,
            edgeU83250: ByteArray,
            roiW3250: Int,
            roiH3250: Int,
            pupilLocal3250: PointF,
            midlineXLocal3250: Float,
            anatomyHardU83250: ByteArray?,
            anatomySoftU83250: ByteArray?
        ): XGateFilSeed3250 {
            val filBox3250 = bboxOf3250(filGuessLocal3250)
            val initialCenterX3250 = filBox3250?.centerX() ?: Float.NaN
            val initialCenterY3250 = filBox3250?.centerY() ?: Float.NaN
            val expectedFilWidthPx3250 =
                filBox3250?.width()?.takeIf { it.isFinite() && it > 0f } ?: Float.NaN
            Log.d(
                TAG,
                "FIL_XGATE_INPUT3250[$eyeLabel3250] " +
                    "centerX=${fmt13250(initialCenterX3250)} centerY=${fmt13250(initialCenterY3250)} " +
                    "filW=${fmt13250(expectedFilWidthPx3250)} points=${filGuessLocal3250.size}"
            )
            val xGate3250 = PupilLineXGate3250.build3250(
                eyeLabel3250 = eyeLabel3250,
                edgeU83250 = edgeU83250,
                roiW3250 = roiW3250,
                roiH3250 = roiH3250,
                expectedFilWidthPx3250 = expectedFilWidthPx3250,
                pupilLocal3250 = pupilLocal3250,
                midlineXLocal3250 = midlineXLocal3250,
                anatomyHardU83250 = anatomyHardU83250,
                anatomySoftU83250 = anatomySoftU83250
            )
            val filN3250 = xGate3250.filNasalX3250
            val filT3250 = xGate3250.filTemporalX3250
            val obsN3250 = xGate3250.observedNasalX3250
            val obsT3250 = xGate3250.observedTemporalX3250
            val err3250 = xGate3250.widthErrPx3250
            val tol3250 = expectedFilWidthPx3250.takeIf { it.isFinite() }?.let { max(8f, it * 0.055f) } ?: Float.NaN
            val nasalRight3250 = when (eyeLabel3250.uppercase(Locale.US)) {
                "OD" -> true
                "OI" -> false
                else -> pupilLocal3250.x < midlineXLocal3250
            }
            val hasGeometryCenter3250 = initialCenterX3250.isFinite()
            val hasExpectedWidth3250 = expectedFilWidthPx3250.isFinite() && expectedFilWidthPx3250 > 0f
            val hasCompletePair3250 =
                xGate3250.acceptedForArcSearch3250 &&
                    obsN3250?.isFinite() == true &&
                    obsT3250?.isFinite() == true &&
                    (err3250 == null || !err3250.isFinite() || !tol3250.isFinite() || err3250 <= tol3250)
            val hasPartialNasal3250 =
                xGate3250.acceptedForArcSearch3250 &&
                    obsN3250?.isFinite() == true &&
                    hasExpectedWidth3250

            val targetCenterX3250 = when {
                hasCompletePair3250 -> (obsN3250 + obsT3250) * 0.5f
                hasPartialNasal3250 -> {
                    if (nasalRight3250) obsN3250 - expectedFilWidthPx3250 * 0.5f
                    else obsN3250 + expectedFilWidthPx3250 * 0.5f
                }
                else -> Float.NaN
            }
            val apply3250 = hasGeometryCenter3250 && targetCenterX3250.isFinite()
            val dxObservedX3250 = if (apply3250) {
                targetCenterX3250 - initialCenterX3250
            } else {
                0f
            }
            val source3250 = if (apply3250) "FIL_XGATE_SHIFTED_FROM_SEED" else "FIL_INITIAL_FROM_SEED"
            val reason3250 = when {
                hasCompletePair3250 -> "xgate_complete_pair"
                hasPartialNasal3250 -> "xgate_partial_nasal_projected_temporal"
                !hasGeometryCenter3250 -> "no_fil_geometry_center"
                else -> xGate3250.reason3250
            }
            val shiftedFil3250 = shiftFilX3250(
                pts3250 = filGuessLocal3250,
                dx3250 = dxObservedX3250,
                forceCopy3250 = apply3250
            )
            val shiftedCenterX3250 = bboxOf3250(shiftedFil3250)?.centerX() ?: Float.NaN
            Log.d(
                TAG,
                "FIL_XGATE_SHIFTED3250[$eyeLabel3250] " +
                    "applied=$apply3250 dx=${fmt13250(dxObservedX3250)} reason=$reason3250 " +
                    "source=$source3250 initialCenterX=${fmt13250(initialCenterX3250)} " +
                    "targetCenterX=${fmt13250(targetCenterX3250)} shiftedCenterX=${fmt13250(shiftedCenterX3250)} " +
                    "filN=${fmt13250(filN3250 ?: Float.NaN)} filT=${fmt13250(filT3250 ?: Float.NaN)} " +
                    "obsN=${fmt13250(obsN3250 ?: Float.NaN)} obsT=${fmt13250(obsT3250 ?: Float.NaN)} " +
                    "err=${fmt13250(err3250 ?: Float.NaN)} tol=${fmt13250(tol3250)} " +
                    "xgateAccepted=${xGate3250.acceptedForArcSearch3250} xgateReason=${xGate3250.reason3250}"
            )
            Log.d(
                TAG,
                "XPAIR_CENTER_SHIFT3250[$eyeLabel3250] " +
                    "applied=$apply3250 dxObservedX=${fmt13250(dxObservedX3250)} " +
                    "filCenterX=${fmt13250(initialCenterX3250)} obsCenterX=${fmt13250(targetCenterX3250)} " +
                    "partialNasal=$hasPartialNasal3250 completePair=$hasCompletePair3250 " +
                    "appliedBeforeAgws=true agwsMayUseXGateForWindowsOnly=true reason=$reason3250"
            )
            return XGateFilSeed3250(
                filLocal3250 = shiftedFil3250,
                dx3250 = dxObservedX3250,
                applied3250 = apply3250,
                source3250 = source3250,
                reason3250 = reason3250,
                initialCenterX3250 = initialCenterX3250,
                shiftedCenterX3250 = shiftedCenterX3250
            )
        }

        val xpairSeedOd3250 = xpairRecenterFilSeed3250(
            eyeLabel3250 = "OD",
            filGuessLocal3250 = filPtsOdLocalForSemantic3250,
            edgeU83250 = preSeedEdgeOd3250,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250,
            pupilLocal3250 = preSeedPupilOdLocal3250,
            midlineXLocal3250 = agwsMidlineOdX3250,
            anatomyHardU83250 = edgeAnatomyMasksOd3250.hardVetoU83250,
            anatomySoftU83250 = edgeAnatomyMasksOd3250.softVetoU83250
        )
        val xpairSeedOi3250 = xpairRecenterFilSeed3250(
            eyeLabel3250 = "OI",
            filGuessLocal3250 = filPtsOiLocalForSemantic3250,
            edgeU83250 = preSeedEdgeOi3250,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250,
            pupilLocal3250 = preSeedPupilOiLocal3250,
            midlineXLocal3250 = agwsMidlineOiX3250,
            anatomyHardU83250 = edgeAnatomyMasksOi3250.hardVetoU83250,
            anatomySoftU83250 = edgeAnatomyMasksOi3250.softVetoU83250
        )
        val filGuessXShiftedOdLocal3250 = xpairSeedOd3250.filLocal3250
        val filGuessXShiftedOiLocal3250 = xpairSeedOi3250.filLocal3250
        val dxObservedXFromXPairOd3250 = xpairSeedOd3250.dx3250
        val dxObservedXFromXPairOi3250 = xpairSeedOi3250.dx3250

        Log.d(
            TAG,
            "AGWS_INPUT_FIL3250[OD] source=${xpairSeedOd3250.source3250} " +
                "centerX=${fmt13250(xpairSeedOd3250.shiftedCenterX3250)} dx=${fmt13250(xpairSeedOd3250.dx3250)} " +
                "applied=${xpairSeedOd3250.applied3250} reason=${xpairSeedOd3250.reason3250}"
        )
        Log.d(
            TAG,
            "AGWS_INPUT_FIL3250[OI] source=${xpairSeedOi3250.source3250} " +
                "centerX=${fmt13250(xpairSeedOi3250.shiftedCenterX3250)} dx=${fmt13250(xpairSeedOi3250.dx3250)} " +
                "applied=${xpairSeedOi3250.applied3250} reason=${xpairSeedOi3250.reason3250}"
        )

        val agwsSeedOd3250 = AgwsSeedRunner3250.run(
            ctx3250 = ctx,
            eyeLabel3250 = "OD",
            commonU83250 = preSeedEdgeOd3250,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250,
            filGuessLocal3250 = filGuessXShiftedOdLocal3250,
            pupilLocal3250 = preSeedPupilOdLocal3250,
            midlineXLocal3250 = agwsMidlineOdX3250,
            bridgeYLocal3250 = pm.bridgeRowYpxGlobalForRoi - edgePackOd3250.roiRectGlobal3250.top,
            anatomyHardU83250 = edgeAnatomyMasksOd3250.hardVetoU83250,
            anatomySoftU83250 = edgeAnatomyMasksOd3250.softVetoU83250,
            anatomyPolysLocal3250 = anatomyPolysOdLocal3250,
            name3250 = "AGWS_SEED_OD"
        )

        val agwsSeedOi3250 = AgwsSeedRunner3250.run(
            ctx3250 = ctx,
            eyeLabel3250 = "OI",
            commonU83250 = preSeedEdgeOi3250,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250,
            filGuessLocal3250 = filGuessXShiftedOiLocal3250,
            pupilLocal3250 = preSeedPupilOiLocal3250,
            midlineXLocal3250 = agwsMidlineOiX3250,
            bridgeYLocal3250 = pm.bridgeRowYpxGlobalForRoi - edgePackOi3250.roiRectGlobal3250.top,
            anatomyHardU83250 = edgeAnatomyMasksOi3250.hardVetoU83250,
            anatomySoftU83250 = edgeAnatomyMasksOi3250.softVetoU83250,
            anatomyPolysLocal3250 = anatomyPolysOiLocal3250,
            name3250 = "AGWS_SEED_OI"
        )

        val useAgwsOd3250 =
            agwsSeedOd3250.hasSeedReposition3250 &&
                    agwsSeedOd3250.dx3250.isFinite() &&
                    agwsSeedOd3250.dy3250.isFinite() &&
                    agwsSeedOd3250.rotDeg3250.isFinite()

        val useAgwsOi3250 =
            agwsSeedOi3250.hasSeedReposition3250 &&
                    agwsSeedOi3250.dx3250.isFinite() &&
                    agwsSeedOi3250.dy3250.isFinite() &&
                    agwsSeedOi3250.rotDeg3250.isFinite()

        fun localFilToGlobal3250(
            pts3250: List<PointF>,
            roi3250: android.graphics.Rect
        ): List<PointF> {
            return pts3250.map { p3250 ->
                PointF(
                    p3250.x + roi3250.left.toFloat(),
                    p3250.y + roi3250.top.toFloat()
                )
            }
        }

        val agwsFilOdLocal3250 =
            if (useAgwsOd3250) agwsSeedOd3250.filPlacedLocal3250 else filGuessXShiftedOdLocal3250

        val agwsFilOiLocal3250 =
            if (useAgwsOi3250) agwsSeedOi3250.filPlacedLocal3250 else filGuessXShiftedOiLocal3250

        Log.d(
            TAG,
            "XPAIR_AGWS_DX_TOTAL3250[OD] " +
                "dxObservedXFromXPair=${fmt13250(dxObservedXFromXPairOd3250)} " +
                "dxAgwsRefine=${fmt13250(agwsSeedOd3250.dx3250)} " +
                "dxTotal=${fmt13250(dxObservedXFromXPairOd3250 + agwsSeedOd3250.dx3250)} " +
                "xPairApplied=${abs(dxObservedXFromXPairOd3250) > 0.001f} agwsRecenterFromXPair=false reason=agws_refines_shifted_fil_guess"
        )
        Log.d(
            TAG,
            "XPAIR_AGWS_DX_TOTAL3250[OI] " +
                "dxObservedXFromXPair=${fmt13250(dxObservedXFromXPairOi3250)} " +
                "dxAgwsRefine=${fmt13250(agwsSeedOi3250.dx3250)} " +
                "dxTotal=${fmt13250(dxObservedXFromXPairOi3250 + agwsSeedOi3250.dx3250)} " +
                "xPairApplied=${abs(dxObservedXFromXPairOi3250) > 0.001f} agwsRecenterFromXPair=false reason=agws_refines_shifted_fil_guess"
        )
        logGreenRedScaleAuditPipeline3250(
            eyeLabel3250 = "OD",
            stage3250 = "agws_seed_output",
            scaleSuggested3250 = 1f,
            scaleApplied3250 = 1f,
            beforePts3250 = filGuessXShiftedOdLocal3250,
            afterPts3250 = agwsFilOdLocal3250,
            reason3250 = "agws_applies_dx_dy_rot_only_scale_1"
        )
        logGreenRedScaleAuditPipeline3250(
            eyeLabel3250 = "OI",
            stage3250 = "agws_seed_output",
            scaleSuggested3250 = 1f,
            scaleApplied3250 = 1f,
            beforePts3250 = filGuessXShiftedOiLocal3250,
            afterPts3250 = agwsFilOiLocal3250,
            reason3250 = "agws_applies_dx_dy_rot_only_scale_1"
        )

        val agwsFilOdGlobal3250 =
            localFilToGlobal3250(agwsFilOdLocal3250, edgePackOd3250.roiRectGlobal3250)

        val agwsFilOiGlobal3250 =
            localFilToGlobal3250(agwsFilOiLocal3250, edgePackOi3250.roiRectGlobal3250)

        val normalPolysOd3250 = normalRawPolysOd3250
        val normalPolysOi3250 = normalRawPolysOi3250

        val splitPolysOd3250 = splitPolylinesOnTangentBreak3250(
            eyeLabel3250 = "OD",
            input3250 = normalPolysOd3250.polylines,
            holeCenter3250 = preSeedPupilOdLocal3250,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250
        )

        val splitPolysOi3250 = splitPolylinesOnTangentBreak3250(
            eyeLabel3250 = "OI",
            input3250 = normalPolysOi3250.polylines,
            holeCenter3250 = preSeedPupilOiLocal3250,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250
        )

        val semanticGuides3250 = buildSemanticSeedGuides3250(
            ctx3250 = ctx,
            grayOdU83250 = edgePackOd3250.grayU83250,
            wOd3250 = edgePackOd3250.w3250,
            hOd3250 = edgePackOd3250.h3250,
            grayOiU83250 = edgePackOi3250.grayU83250,
            wOi3250 = edgePackOi3250.w3250,
            hOi3250 = edgePackOi3250.h3250
        )

        val preSeedLinePolysOdRaw3250 = filterPreSeedLineEvidence3250(
            eyeLabel3250 = "OD",
            input3250 = splitPolysOd3250,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250,
            pupilLocal3250 = preSeedPupilOdLocal3250,
            semanticGuide3250 = semanticGuides3250.first
        )

        val preSeedLinePolysOiRaw3250 = filterPreSeedLineEvidence3250(
            eyeLabel3250 = "OI",
            input3250 = splitPolysOi3250,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250,
            pupilLocal3250 = preSeedPupilOiLocal3250,
            semanticGuide3250 = semanticGuides3250.second
        )

        val preSeedLineEdgeOdRaw3250 = rasterizePolysToEdgeU83250(
            preSeedLinePolysOdRaw3250,
            edgePackOd3250.w3250,
            edgePackOd3250.h3250
        )

        val preSeedLineEdgeOiRaw3250 = rasterizePolysToEdgeU83250(
            preSeedLinePolysOiRaw3250,
            edgePackOi3250.w3250,
            edgePackOi3250.h3250
        )

        val rawPreSeedLineOd3250 = EdgeMapPolylineDebug3250.Result3250(
            preSeedLinePolysOdRaw3250,
            edgePackOd3250.w3250,
            edgePackOd3250.h3250
        )

        val rawPreSeedLineOi3250 = EdgeMapPolylineDebug3250.Result3250(
            preSeedLinePolysOiRaw3250,
            edgePackOi3250.w3250,
            edgePackOi3250.h3250
        )

        if (DEBUG_GREEN_FIT_DUMP_3250) {
            dumpSeedGuideMaskRoi3250(
                ctx3250 = ctx,
                mask3250 = semanticGuides3250.first,
                hardAnatomyU83250 = edgeAnatomyMasksOd3250.hardVetoU83250,
                edgeRoiU83250 = preSeedLineEdgeOdRaw3250,
                rawPolys3250 = rawPreSeedLineOd3250,
                eyeLabel3250 = "OD",
                name3250 = "SEED_GUIDE_MASK_ROI_OD"
            )

            dumpSeedGuideMaskRoi3250(
                ctx3250 = ctx,
                mask3250 = semanticGuides3250.second,
                hardAnatomyU83250 = edgeAnatomyMasksOi3250.hardVetoU83250,
                edgeRoiU83250 = preSeedLineEdgeOiRaw3250,
                rawPolys3250 = rawPreSeedLineOi3250,
                eyeLabel3250 = "OI",
                name3250 = "SEED_GUIDE_MASK_ROI_OI"
            )

            dumpSeedGuidedPolys3250(
                ctx3250 = ctx,
                edgeRoiU83250 = preSeedLineEdgeOdRaw3250,
                rawPolys3250 = rawPreSeedLineOd3250,
                semanticGuide3250 = semanticGuides3250.first,
                eyeLabel3250 = "OD",
                name3250 = "SEED_GUIDED_POLYS_OD"
            )

            dumpSeedGuidedPolys3250(
                ctx3250 = ctx,
                edgeRoiU83250 = preSeedLineEdgeOiRaw3250,
                rawPolys3250 = rawPreSeedLineOi3250,
                semanticGuide3250 = semanticGuides3250.second,
                eyeLabel3250 = "OI",
                name3250 = "SEED_GUIDED_POLYS_OI"
            )
        }

        val guidedPreSeedLinePolysOd3250 = selectGuidedInnerSeedPolys3250(
            eyeLabel3250 = "OD",
            rawPolys3250 = rawPreSeedLineOd3250,
            semanticGuide3250 = semanticGuides3250.first
        ).polylines

        val guidedPreSeedLinePolysOi3250 = selectGuidedInnerSeedPolys3250(
            eyeLabel3250 = "OI",
            rawPolys3250 = rawPreSeedLineOi3250,
            semanticGuide3250 = semanticGuides3250.second
        ).polylines

        val protectedNasalFromAgwsOd3250 = buildProtectedNasalFromAgws3250(
            eyeLabel3250 = "OD",
            agwsSeed3250 = agwsSeedOd3250,
            filSeedLocal3250 = agwsFilOdLocal3250,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250,
            hardAnatomyU83250 = edgeAnatomyMasksOd3250.hardVetoU83250,
            pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace
        )
        val protectedNasalFromAgwsOi3250 = buildProtectedNasalFromAgws3250(
            eyeLabel3250 = "OI",
            agwsSeed3250 = agwsSeedOi3250,
            filSeedLocal3250 = agwsFilOiLocal3250,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250,
            hardAnatomyU83250 = edgeAnatomyMasksOi3250.hardVetoU83250,
            pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace
        )
        val guidedPreSeedLinePolysOdProtected3250 =
            guidedPreSeedLinePolysOd3250 + protectedNasalFromAgwsOd3250
        val guidedPreSeedLinePolysOiProtected3250 =
            guidedPreSeedLinePolysOi3250 + protectedNasalFromAgwsOi3250

        val preSeedLinePolysOd3250 = filterPeriocularInternalPolys3250(
            eyeLabel3250 = "OD",
            input3250 = guidedPreSeedLinePolysOdProtected3250,
            protectedNasalFromAgws3250 = protectedNasalFromAgwsOd3250,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250,
            pupilLocal3250 = preSeedPupilOdLocal3250,
            eyeHardMaskU83250 = edgeAnatomyMasksOd3250.hardVetoU83250,
            pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace
        )

        val preSeedLinePolysOi3250 = filterPeriocularInternalPolys3250(
            eyeLabel3250 = "OI",
            input3250 = guidedPreSeedLinePolysOiProtected3250,
            protectedNasalFromAgws3250 = protectedNasalFromAgwsOi3250,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250,
            pupilLocal3250 = preSeedPupilOiLocal3250,
            eyeHardMaskU83250 = edgeAnatomyMasksOi3250.hardVetoU83250,
            pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace
        )

        val preSeedLineEdgeOd3250 = rasterizePolysToEdgeU83250(
            preSeedLinePolysOd3250,
            edgePackOd3250.w3250,
            edgePackOd3250.h3250
        )

        val preSeedLineEdgeOi3250 = rasterizePolysToEdgeU83250(
            preSeedLinePolysOi3250,
            edgePackOi3250.w3250,
            edgePackOi3250.h3250
        )

        if (DEBUG_GREEN_FIT_DUMP_3250) {
            dumpGreenPolylineSource3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                edgeForPolylineU83250 = preSeedLineEdgeOd3250,
                vetoMaskRoiU83250 = null,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                roiRectGlobal3250 = roiOdEdgeGlobal3250,
                fitPts3250 = emptyList(),
                eyeLabel3250 = "OD",
                name3250 = "POST_PRESEED_LINE_CLEAN_OD"
            )

            dumpGreenPolylineSource3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                edgeForPolylineU83250 = preSeedLineEdgeOi3250,
                vetoMaskRoiU83250 = null,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                roiRectGlobal3250 = roiOiEdgeGlobal3250,
                fitPts3250 = emptyList(),
                eyeLabel3250 = "OI",
                name3250 = "POST_PRESEED_LINE_CLEAN_OI"
            )
        }
        val innerConnectivityOd3250 = InnerConnectivityGraph3250.build3250(
            ctx3250 = ctx,
            side3250 = "OD",
            grayRoiU83250 = edgePackOd3250.grayU83250,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250,
            inputPolys3250 = preSeedLinePolysOd3250,
            center3250 = preSeedPupilOdLocal3250,
            debugDumps3250 = DEBUG_INNER_CONNECTIVITY_DUMPS_3250
        )
        val innerConnectivityOi3250 = InnerConnectivityGraph3250.build3250(
            ctx3250 = ctx,
            side3250 = "OI",
            grayRoiU83250 = edgePackOi3250.grayU83250,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250,
            inputPolys3250 = preSeedLinePolysOi3250,
            center3250 = preSeedPupilOiLocal3250,
            debugDumps3250 = DEBUG_INNER_CONNECTIVITY_DUMPS_3250
        )
        val principalPreSeedLinePolysOd3250 = innerConnectivityOd3250.selectedPolys3250
        val principalPreSeedLinePolysOi3250 = innerConnectivityOi3250.selectedPolys3250
        val fitEvidencePreSeedLinePolysOd3250 = innerConnectivityOd3250.fitEvidencePolys3250
        val fitEvidencePreSeedLinePolysOi3250 = innerConnectivityOi3250.fitEvidencePolys3250
        val rawPolysOd3250 = EdgeMapPolylineDebug3250.Result3250(
            fitEvidencePreSeedLinePolysOd3250,
            edgePackOd3250.w3250,
            edgePackOd3250.h3250
        )
        val rawPolysOi3250 = EdgeMapPolylineDebug3250.Result3250(
            fitEvidencePreSeedLinePolysOi3250,
            edgePackOi3250.w3250,
            edgePackOi3250.h3250
        )
        val polylineSourceLabel3250 = "OFFICIAL_EDGE_EVIDENCE_TO_PIECE_IN_HOLE_FIT"
        Log.d(
            TAG,
            "PIECE_IN_HOLE_EVIDENCE_SOURCE3250[OD] preSeedLinePolys=${preSeedLinePolysOd3250.size} " +
                "selectedConnectivityPolys=${principalPreSeedLinePolysOd3250.size} fitEvidencePolys=${fitEvidencePreSeedLinePolysOd3250.size} " +
                "principalForWidth=false compatibleEvidenceForFit=false oldSeedGate=false oldFusion=false"
        )
        Log.d(
            TAG,
            "PIECE_IN_HOLE_EVIDENCE_SOURCE3250[OI] preSeedLinePolys=${preSeedLinePolysOi3250.size} " +
                "selectedConnectivityPolys=${principalPreSeedLinePolysOi3250.size} fitEvidencePolys=${fitEvidencePreSeedLinePolysOi3250.size} " +
                "principalForWidth=false compatibleEvidenceForFit=false oldSeedGate=false oldFusion=false"
        )

        Log.d(
            TAG,
            "POLYLINE_SOURCE3250[OD] source=$polylineSourceLabel3250 " +
                    "edgeNZ=${countNzU83250(edgeForPolylineOd3250)} " +
                    "normalPolys=${normalPolysOd3250.polylines.size} " +
                    "preSeedLinePolys=${preSeedLinePolysOd3250.size} " +
                    "filSeedGatedPolys=0 " +
                    "candidatePolys=${rawPolysOd3250.polylines.size} official=false officialFit=piece_in_hole_fit"
        )

        Log.d(
            TAG,
            "POLYLINE_SOURCE3250[OI] source=$polylineSourceLabel3250 " +
                    "edgeNZ=${countNzU83250(edgeForPolylineOi3250)} " +
                    "normalPolys=${normalPolysOi3250.polylines.size} " +
                    "preSeedLinePolys=${preSeedLinePolysOi3250.size} " +
                    "filSeedGatedPolys=0 " +
                    "candidatePolys=${rawPolysOi3250.polylines.size} official=false officialFit=piece_in_hole_fit"
        )
        val evidenceMapOd3250 = DnpEvidenceMapBuilder3250.fromResolvedPipelineInputs3250(
            eyeLabel3250 = DnpEyeLabel3250.OD,
            roiGlobal3250 = RectF(
                edgePackOd3250.roiRectGlobal3250.left.toFloat(),
                edgePackOd3250.roiRectGlobal3250.top.toFloat(),
                edgePackOd3250.roiRectGlobal3250.right.toFloat(),
                edgePackOd3250.roiRectGlobal3250.bottom.toFloat()
            ),
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250,
            grayRoiU83250 = edgePackOd3250.grayU83250,
            edgeRoiU83250 = preSeedEdgeOd3250,
            pupilGlobal3250 = pm.pupilOdForRoi,
            filGlobal3250 = agwsFilOdGlobal3250,
            rawPolys3250 = rawPolysOd3250.polylines,
            pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace,
            source3250 = polylineSourceLabel3250
        )
        val evidenceMapOi3250 = DnpEvidenceMapBuilder3250.fromResolvedPipelineInputs3250(
            eyeLabel3250 = DnpEyeLabel3250.OI,
            roiGlobal3250 = RectF(
                edgePackOi3250.roiRectGlobal3250.left.toFloat(),
                edgePackOi3250.roiRectGlobal3250.top.toFloat(),
                edgePackOi3250.roiRectGlobal3250.right.toFloat(),
                edgePackOi3250.roiRectGlobal3250.bottom.toFloat()
            ),
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250,
            grayRoiU83250 = edgePackOi3250.grayU83250,
            edgeRoiU83250 = preSeedEdgeOi3250,
            pupilGlobal3250 = pm.pupilOiForRoi,
            filGlobal3250 = agwsFilOiGlobal3250,
            rawPolys3250 = rawPolysOi3250.polylines,
            pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace,
            source3250 = polylineSourceLabel3250
        )
        val pupilOdLocal3250 = evidenceMapOd3250.pupilLocal3250 ?: PointF(
            pm.pupilOdForRoi.x - edgePackOd3250.roiRectGlobal3250.left,
            pm.pupilOdForRoi.y - edgePackOd3250.roiRectGlobal3250.top
        )
        val pupilOiLocal3250 = evidenceMapOi3250.pupilLocal3250 ?: PointF(
            pm.pupilOiForRoi.x - edgePackOi3250.roiRectGlobal3250.left,
            pm.pupilOiForRoi.y - edgePackOi3250.roiRectGlobal3250.top
        )
        val filOdLocal3250 = evidenceMapOd3250.filLocal3250
        val filOiLocal3250 = evidenceMapOi3250.filLocal3250
        val holeEvidenceOd3250 = buildHoleEvidenceAblation3250(
            eyeLabel3250 = "OD",
            rawEdgePolys3250 = holeRawPolysOd3250.polylines,
            filSeedLocal3250 = filOdLocal3250,
            eyeLandmarksLocal3250 = listOf(preSeedPupilOdLocal3250, pupilOdLocal3250),
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250
        )
        val holeEvidenceOi3250 = buildHoleEvidenceAblation3250(
            eyeLabel3250 = "OI",
            rawEdgePolys3250 = holeRawPolysOi3250.polylines,
            filSeedLocal3250 = filOiLocal3250,
            eyeLandmarksLocal3250 = listOf(preSeedPupilOiLocal3250, pupilOiLocal3250),
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250
        )
        if (DEBUG_PREFIL_BOX_LAYERS_DUMP_3250) {
            dumpPreFilBoxLayers3250(
                ctx3250 = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                seedGuidedPolys3250 = guidedPreSeedLinePolysOd3250,
                filSeedLocal3250 = filOdLocal3250,
                eyeLandmarksLocal3250 = listOf(preSeedPupilOdLocal3250, pupilOdLocal3250),
                eyeLabel3250 = "OD",
                name3250 = "PRE_FIL_BOX_LAYERS_OD"
            )
            dumpPreFilBoxLayers3250(
                ctx3250 = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                seedGuidedPolys3250 = guidedPreSeedLinePolysOi3250,
                filSeedLocal3250 = filOiLocal3250,
                eyeLandmarksLocal3250 = listOf(preSeedPupilOiLocal3250, pupilOiLocal3250),
                eyeLabel3250 = "OI",
                name3250 = "PRE_FIL_BOX_LAYERS_OI"
            )
        }
        val rimInputOd3250 = CommonHole3250(
            eye3250 = DnpEyeLabel3250.OD,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250,
            edgeU83250 = preSeedEdgeOd3250,
            rawPolys3250 = holeRawPolysOd3250.polylines,
            trace3250 = DnpStageTrace3250(
                stage3250 = DnpPipelineStage3250.DETECTION,
                authority3250 = DnpAuthority3250.OBSERVED_EVIDENCE,
                source3250 = activeBinaryInputSource3250,
                reason3250 = "official_edge_input_to_hole_raw_polys"
            )
        )
        val rimInputOi3250 = CommonHole3250(
            eye3250 = DnpEyeLabel3250.OI,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250,
            edgeU83250 = preSeedEdgeOi3250,
            rawPolys3250 = holeRawPolysOi3250.polylines,
            trace3250 = DnpStageTrace3250(
                stage3250 = DnpPipelineStage3250.DETECTION,
                authority3250 = DnpAuthority3250.OBSERVED_EVIDENCE,
                source3250 = activeBinaryInputSource3250,
                reason3250 = "official_edge_input_to_hole_raw_polys"
            )
        )
        fun agwsPose3250(
            accepted3250: Boolean,
            dx3250: Float,
            dy3250: Float,
            rot3250: Float,
            reason3250: String,
            filSeedLocal3250: List<PointF>,
            windows3250: List<com.dg.precaldnp.facepipeline.seed.AgwsWindow3250>,
            hits3250: List<com.dg.precaldnp.facepipeline.seed.AgwsHit3250>,
            nasalHits3250: Int,
            temporalHits3250: Int,
            bottomHits3250: Int,
            topHits3250: Int,
            midlineXLocal3250: Float
        ): PieceInHoleSeedPose3250 =
            PieceInHoleSeedPose3250(
                dx3250 = if (accepted3250 && dx3250.isFinite()) dx3250 else 0f,
                dy3250 = if (accepted3250 && dy3250.isFinite()) dy3250 else 0f,
                rotDeg3250 = if (accepted3250 && rot3250.isFinite()) rot3250 else 0f,
                scale3250 = 1f,
                accepted3250 = accepted3250,
                reason3250 = reason3250,
                filSeedLocal3250 = filSeedLocal3250,
                windows3250 = windows3250.map { window3250 ->
                    PieceAgwsWindowDebug3250(
                        sector3250 = window3250.sector3250,
                        rect3250 = RectF(window3250.rect3250),
                        verticalScan3250 = window3250.verticalScan3250,
                        expectedSide3250 = window3250.expectedSide3250
                    )
                },
                hits3250 = hits3250.map { hit3250 ->
                    PieceAgwsHitDebug3250(
                        sector3250 = hit3250.sector3250,
                        point3250 = hit3250.point3250,
                        expected3250 = hit3250.expected3250,
                        accepted3250 = hit3250.accepted3250,
                        rejectReason3250 = hit3250.rejectReason3250
                    )
                },
                nasalHits3250 = nasalHits3250,
                temporalHits3250 = temporalHits3250,
                bottomHits3250 = bottomHits3250,
                topHits3250 = topHits3250,
                xGateNasalX3250 = hits3250.filter { it.sector3250 == "NASAL" }.map { it.expected3250.x }.firstOrNull { it.isFinite() } ?: Float.NaN,
                xGateTemporalX3250 = hits3250.filter { it.sector3250 == "TEMPORAL" }.map { it.expected3250.x }.firstOrNull { it.isFinite() } ?: Float.NaN,
                midlineXLocal3250 = midlineXLocal3250
            )

        val pieceFitOd3250 = traceStage3250("piece_in_hole_fit_od") {
            PieceInHoleFit3250.run(
                PieceInHoleFitInput3250(
                    ctx3250 = ctx,
                    eye3250 = DnpEyeLabel3250.OD,
                    filPresentedLocal3250 = filGuessXShiftedOdLocal3250,
                    agwsSeedPose3250 = agwsPose3250(
                        accepted3250 = useAgwsOd3250,
                        dx3250 = agwsSeedOd3250.dx3250,
                        dy3250 = agwsSeedOd3250.dy3250,
                        rot3250 = agwsSeedOd3250.rotDeg3250,
                        reason3250 = agwsSeedOd3250.seedRepositionReason3250,
                        filSeedLocal3250 = agwsFilOdLocal3250,
                        windows3250 = agwsSeedOd3250.windows3250,
                        hits3250 = agwsSeedOd3250.hits3250,
                        nasalHits3250 = agwsSeedOd3250.nasalHits3250,
                        temporalHits3250 = agwsSeedOd3250.temporalHits3250,
                        bottomHits3250 = agwsSeedOd3250.bottomHits3250,
                        topHits3250 = agwsSeedOd3250.topHits3250,
                        midlineXLocal3250 = agwsMidlineOdX3250
                    ),
                    rimInput3250 = rimInputOd3250,
                    officialEdgeU83250 = preSeedEdgeOd3250,
                    anatomyHardMaskU83250 = edgeAnatomyMasksOd3250.hardVetoU83250,
                    seedInjectionPolys3250 = guidedPreSeedLinePolysOdProtected3250,
                    periocularPolys3250 = preSeedLinePolysOd3250,
                    protectedNasalFromAgws3250 = protectedNasalFromAgwsOd3250,
                    evidencePolys3250 = fitEvidencePreSeedLinePolysOd3250,
                    holeEvidencePolys3250 = holeEvidenceOd3250.holePolys3250,
                    pupilLocal3250 = preSeedPupilOdLocal3250,
                    grayRoiU83250 = edgePackOd3250.grayU83250,
                    pxPerMmSeed3250 = roiSrc.pxPerMmGuessFace,
                    hboxMm3250 = filHboxMm.toFloat(),
                    vboxMm3250 = filVboxMm.toFloat()
                )
            )
        }
        val pieceFitOi3250 = traceStage3250("piece_in_hole_fit_oi") {
            PieceInHoleFit3250.run(
                PieceInHoleFitInput3250(
                    ctx3250 = ctx,
                    eye3250 = DnpEyeLabel3250.OI,
                    filPresentedLocal3250 = filGuessXShiftedOiLocal3250,
                    agwsSeedPose3250 = agwsPose3250(
                        accepted3250 = useAgwsOi3250,
                        dx3250 = agwsSeedOi3250.dx3250,
                        dy3250 = agwsSeedOi3250.dy3250,
                        rot3250 = agwsSeedOi3250.rotDeg3250,
                        reason3250 = agwsSeedOi3250.seedRepositionReason3250,
                        filSeedLocal3250 = agwsFilOiLocal3250,
                        windows3250 = agwsSeedOi3250.windows3250,
                        hits3250 = agwsSeedOi3250.hits3250,
                        nasalHits3250 = agwsSeedOi3250.nasalHits3250,
                        temporalHits3250 = agwsSeedOi3250.temporalHits3250,
                        bottomHits3250 = agwsSeedOi3250.bottomHits3250,
                        topHits3250 = agwsSeedOi3250.topHits3250,
                        midlineXLocal3250 = agwsMidlineOiX3250
                    ),
                    rimInput3250 = rimInputOi3250,
                    officialEdgeU83250 = preSeedEdgeOi3250,
                    anatomyHardMaskU83250 = edgeAnatomyMasksOi3250.hardVetoU83250,
                    seedInjectionPolys3250 = guidedPreSeedLinePolysOiProtected3250,
                    periocularPolys3250 = preSeedLinePolysOi3250,
                    protectedNasalFromAgws3250 = protectedNasalFromAgwsOi3250,
                    evidencePolys3250 = fitEvidencePreSeedLinePolysOi3250,
                    holeEvidencePolys3250 = holeEvidenceOi3250.holePolys3250,
                    pupilLocal3250 = preSeedPupilOiLocal3250,
                    grayRoiU83250 = edgePackOi3250.grayU83250,
                    pxPerMmSeed3250 = roiSrc.pxPerMmGuessFace,
                    hboxMm3250 = filHboxMm.toFloat(),
                    vboxMm3250 = filVboxMm.toFloat()
                )
            )
        }

        fun pieceFitToEyeFitResult3250(
            fit3250: PieceInHoleFitResult3250,
            roiLeft3250: Float,
            roiTop3250: Float
        ): EyeFitResult3250 {
            val globalPts3250 = fit3250.ptsLocal3250.map { PointF(it.x + roiLeft3250, it.y + roiTop3250) }
            val globalBox3250 = bboxOf3250(globalPts3250) ?: RectF()
            val final3250 = PolyArcFilFit3250.FinalFilFit3250(
                eye3250 = fit3250.eye3250.wireName3250,
                fittedFilLocal3250 = fit3250.ptsLocal3250,
                fittedFilGlobal3250 = globalPts3250,
                bboxLocal3250 = fit3250.bboxLocal3250,
                bboxGlobal3250 = globalBox3250,
                centerLocal3250 = PointF(fit3250.bboxLocal3250.centerX(), fit3250.bboxLocal3250.centerY()),
                centerGlobal3250 = PointF(globalBox3250.centerX(), globalBox3250.centerY()),
                dx3250 = fit3250.dx3250,
                dy3250 = fit3250.dy3250,
                rotDeg3250 = fit3250.rotDeg3250,
                scale3250 = fit3250.scale3250,
                pxPerMm3250 = fit3250.pxPerMm3250,
                score3250 = fit3250.coverage3250,
                valid3250 = fit3250.valid3250,
                reason3250 = fit3250.reason3250,
                metricValid3250 = fit3250.metricValid3250,
                source3250 = "piece_in_hole_fit"
            )
            val result3250 = PolyArcFilFit3250.Result3250(
                dx3250 = fit3250.dx3250,
                dy3250 = fit3250.dy3250,
                thetaDeg3250 = fit3250.rotDeg3250,
                score3250 = fit3250.coverage3250,
                supportGlobal3250 = fit3250.coverage3250,
                supportTop3250 = fit3250.topSupport3250,
                supportBottom3250 = fit3250.bottomSupport3250,
                supportNasal3250 = fit3250.nasalSupport3250,
                supportTemporal3250 = fit3250.temporalSupport3250,
                medianDist3250 = fit3250.medianDist3250,
                p90Dist3250 = fit3250.p90Dist3250,
                maxGapDeg3250 = 0f,
                accepted3250 = fit3250.metricValid3250,
                partial3250 = fit3250.valid3250 && !fit3250.metricValid3250,
                reason3250 = fit3250.reason3250,
                fittedFilLocal3250 = fit3250.ptsLocal3250,
                samples3250 = emptyList(),
                finalFilFit3250 = final3250
            )
            val state3250 = when {
                fit3250.metricValid3250 -> DnpFitState3250.VALID_FIT
                fit3250.valid3250 -> DnpFitState3250.INVALID_BUT_DRAWABLE
                fit3250.ptsLocal3250.size >= 8 -> DnpFitState3250.NO_FIT_ESTIMATE
                else -> DnpFitState3250.NO_RESULT
            }
            return EyeFitResult3250(
                eyeLabel3250 = fit3250.eye3250,
                state3250 = state3250,
                result3250 = result3250,
                finalFit3250 = final3250,
                drawableLocal3250 = fit3250.ptsLocal3250,
                metricGlobal3250 = globalPts3250.takeIf { fit3250.metricValid3250 },
                metricAllowed3250 = fit3250.metricValid3250,
                pxPerMm3250 = fit3250.pxPerMm3250.takeIf { it.isFinite() && it > 1e-6f },
                source3250 = "piece_in_hole_fit",
                reason3250 = fit3250.reason3250
            )
        }

        fun metricAuthorityFromPiece3250(
            fit3250: PieceInHoleFitResult3250,
            eyeFit3250: EyeFitResult3250
        ): MetricAuthority3250 {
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
                    "metricStatus=${authority3250.status3250} official=${fit3250.metricValid3250} reason=${fit3250.reason3250}"
            )
            Log.d(
                TAG,
                "FIT_AUTHORITY_SINGLE_PATH3250[${fit3250.eye3250.wireName3250}] greenPathExists=false " +
                    "radialPathExists=false finalInnerFitSeparate=false principalInnerLegacyUsed=false " +
                    "selected=piece_in_hole_fit status=${authority3250.status3250} reason=${fit3250.reason3250}"
            )
            return authority3250
        }

        if (DEBUG_HOLE_EVIDENCE_FIT_DUMP_3250) {
            dumpHoleEvidenceFit3250(
                ctx3250 = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                holePolys3250 = holeEvidenceOd3250.holePolys3250 + fitEvidencePreSeedLinePolysOd3250,
                filPreLocal3250 = agwsFilOdLocal3250,
                filPostLocal3250 = pieceFitOd3250.ptsLocal3250,
                eyeLabel3250 = "OD",
                name3250 = "PIECE_IN_HOLE_FIT_OD"
            )
            dumpHoleEvidenceFit3250(
                ctx3250 = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                holePolys3250 = holeEvidenceOi3250.holePolys3250 + fitEvidencePreSeedLinePolysOi3250,
                filPreLocal3250 = agwsFilOiLocal3250,
                filPostLocal3250 = pieceFitOi3250.ptsLocal3250,
                eyeLabel3250 = "OI",
                name3250 = "PIECE_IN_HOLE_FIT_OI"
            )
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
        val metricAuthorityOd3250 = metricAuthorityFromPiece3250(pieceFitOd3250, eyeFitResultRunOd3250)
        val metricAuthorityOi3250 = metricAuthorityFromPiece3250(pieceFitOi3250, eyeFitResultRunOi3250)

        val polyArcFitOd3250 = eyeFitResultRunOd3250.result3250
        val polyArcFitOi3250 = eyeFitResultRunOi3250.result3250
        val baseFit3250 = FitPack3250(
            pxPerMmFaceD = roiSrc.pxPerMmGuessFace.toDouble(),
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
                Log.d(TAG, "FINAL_FIL_FIT3250[$eye3250] stage=fit source=green_to_fil_coverage_fit_3250 reason=no_green_fit fitState=GREEN_COVERAGE_INVALID valid=false pts=0 bbox={null} dx=0 dy=0 rot=0 scale=1 pxmm=NaN score=0")
                return
            }
        Log.d(
            TAG,
            "FINAL_FIL_FIT3250[$eye3250] stage=fit source=${f3250.source3250} reason=${f3250.reason3250} fitState=${if (f3250.source3250 == "green_to_fil_coverage_fit_3250" && f3250.valid3250 && f3250.metricValid3250) "GREEN_COVERAGE_VALID" else if (f3250.source3250 == "green_to_fil_coverage_fit_3250") "GREEN_COVERAGE_INVALID" else if (f3250.valid3250 && f3250.metricValid3250) "VALID_FIT" else "INVALID_BUT_DRAWABLE"} valid=${f3250.valid3250} metricValid=${f3250.metricValid3250} " +
                "pts=${f3250.fittedFilGlobal3250.size} bbox=${fmtRect3250(f3250.bboxGlobal3250)} " +
                    "dx=${fmt13250(f3250.dx3250)} dy=${fmt13250(f3250.dy3250)} rot=${fmt13250(f3250.rotDeg3250)} " +
                    "scale=${fmt33250(f3250.scale3250)} pxmm=${fmt33250(f3250.pxPerMm3250)} " +
                    "score=${fmt33250(f3250.score3250)}"
            )
        }

        logFinalFilFit3250("OD", finalFilFitOd3250)
        logFinalFilFit3250("OI", finalFilFitOi3250)

        val finalOdValid3250 = finalFilFitOd3250?.valid3250 == true
        val finalOiValid3250 = finalFilFitOi3250?.valid3250 == true
        val finalOdCandidatePts3250 = finalFilFitOd3250?.fittedFilGlobal3250?.size ?: 0
        val finalOiCandidatePts3250 = finalFilFitOi3250?.fittedFilGlobal3250?.size ?: 0
        val eyeFitResultOd3250 = eyeFitResultRunOd3250
        val eyeFitResultOi3250 = eyeFitResultRunOi3250
        val metricStateOd3250 = DnpMetricsBuilder3250.stateFromFit3250(eyeFitResultOd3250)
        val metricStateOi3250 = DnpMetricsBuilder3250.stateFromFit3250(eyeFitResultOi3250)
        val metricStatusOd3250 = metricAuthorityOd3250.status3250.name
        val metricStatusOi3250 = metricAuthorityOi3250.status3250.name
        val finalOdMetricUsable3250 = eyeFitResultOd3250.metricAllowed3250
        val finalOiMetricUsable3250 = eyeFitResultOi3250.metricAllowed3250
        val officialPlacedOd3250 = eyeFitResultOd3250.metricGlobal3250
        val officialPlacedOi3250 = eyeFitResultOi3250.metricGlobal3250
        val sourceOd3250 = eyeFitResultOd3250.source3250
        val sourceOi3250 = eyeFitResultOi3250.source3250
        val finalPxMmCandidates3250 = listOfNotNull(
            eyeFitResultOd3250.pxPerMm3250?.toDouble()?.takeIf { it.isFinite() && it > 1e-6 },
            eyeFitResultOi3250.pxPerMm3250?.toDouble()?.takeIf { it.isFinite() && it > 1e-6 }
        )
        val officialPxMmCandidates3250 = listOfNotNull(
            eyeFitResultOd3250.pxPerMm3250?.toDouble()?.takeIf {
                it.isFinite() && it > 1e-6 && metricStateOd3250.official3250
            },
            eyeFitResultOi3250.pxPerMm3250?.toDouble()?.takeIf {
                it.isFinite() && it > 1e-6 && metricStateOi3250.official3250
            }
        )
        val officialPxPerMm3250 =
            if (finalPxMmCandidates3250.isNotEmpty()) finalPxMmCandidates3250.average() else Double.NaN
        Log.d(
            TAG,
            "METRIC_FALLBACK_65_AUDIT3250 metricSource=${if (finalPxMmCandidates3250.isNotEmpty()) "FINAL_FIT_PXMM" else "NO_FIT_PXMM"} " +
                "official=${officialPxMmCandidates3250.isNotEmpty()} fallback65Used=false " +
                "metricStatus=${if (officialPxMmCandidates3250.isNotEmpty()) "OFFICIAL_FIT_SCALE" else if (finalPxMmCandidates3250.isNotEmpty()) "ESTIMATED_FIT_SCALE" else "NO_SCALE_AUTHORITY"} " +
                "pxmmGuessUsedAsTruth=false basePxmm=${fmt33250(baseFit3250.pxPerMmFaceD.toFloat())} " +
                "officialPxmm=${fmt33250(officialPxPerMm3250.toFloat())} odCandidates=${eyeFitResultOd3250.pxPerMm3250} oiCandidates=${eyeFitResultOi3250.pxPerMm3250}"
        )
        val oldDetectorUsedForOfficial3250 = false
        val fit = baseFit3250.copy(
            pxPerMmFaceD = officialPxPerMm3250,
            placedOdUsed = officialPlacedOd3250,
            placedOiUsed = officialPlacedOi3250,
            finalBottomOdYpx3250 = if (finalOdMetricUsable3250) finalFilFitOd3250?.bboxGlobal3250?.bottom else bottomYFromPlaced3250(officialPlacedOd3250),
            finalBottomOiYpx3250 = if (finalOiMetricUsable3250) finalFilFitOi3250?.bboxGlobal3250?.bottom else bottomYFromPlaced3250(officialPlacedOi3250),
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
            "FITPACK_SOURCE_SINGLE_PATH3250 stage=metrics source=piece_in_hole_fit reason=fitpack_from_piece_in_hole_fit fitStateOD=${eyeFitResultOd3250.state3250} fitStateOI=${eyeFitResultOi3250.state3250} od=$sourceOd3250 oi=$sourceOi3250 oldDetectorUsed=$oldDetectorUsedForOfficial3250 " +
                "deprecatedInvalidMetricFlagPresent=true odValid=$finalOdValid3250 oiValid=$finalOiValid3250 " +
                "odState=${eyeFitResultOd3250.state3250} oiState=${eyeFitResultOi3250.state3250}"
        )
        Log.d(
            TAG,
            "METRICS_STATUS3250 side=OD stage=metrics source=$sourceOd3250 reason=${metricStateOd3250.reason3250} fitState=${metricStateOd3250.fitState3250} fitValid=$finalOdValid3250 metricStatus=$metricStatusOd3250 official=${metricStateOd3250.official3250}"
        )
        Log.d(
            TAG,
            "METRICS_STATUS3250 side=OI stage=metrics source=$sourceOi3250 reason=${metricStateOi3250.reason3250} fitState=${metricStateOi3250.fitState3250} fitValid=$finalOiValid3250 metricStatus=$metricStatusOi3250 official=${metricStateOi3250.official3250}"
        )

        val metrics = DnpFaceMetrics3250.computeMetrics3250(
            stillBmp = stillBmp,
            pm = pm,
            fit = fit,
            pupilSrc = pm.pupilPick.src
        )

        try {
            roiSrc.rimSrcBmpToRecycle?.recycle()
        } catch (_: Throwable) {
        }

        stage?.onStage(R.string.dnp_stage_render)

        val finalUriStr = traceStage3250("final_render") {
            try {
                DnpResultsRoiRenderer3250.renderAndSaveFinalRois3250(
                    ctx = ctx,
                    stillBmp = stillBmp,
                    pm = pm,
                    fit = fit,
                    metrics = metrics,
                    orderId3250 = orderId3250
                )
            } catch (t: Throwable) {
                Log.e(TAG, "RENDER3250 fail", t)
                null
            }
        }

        Log.d(
            TAG,
            "RENDER3250 final=$finalUriStr dbg=${fit.dbgPath3250} original=$savedUri"
        )

                val finalAnnotated = finalUriStr ?: fit.dbgPath3250 ?: savedUri.toString()

        logPipelineTimingSummary3250(
            totalMs3250 = android.os.SystemClock.elapsedRealtime() - pipelineStartMs3250,
            timings3250 = pipelineTiming3250
        )
        stageTimingsLocal3250.set(null)

        return MeasureOut3250(
            originalUriStr = savedUri.toString(),
            dbgPath3250 = fit.dbgPath3250,
            metrics = metrics,
            finalAnnotatedUriStr3250 = finalAnnotated
        )
    }
    // ============================================================

    fun readTextFromUri(ctx: Context, uri: Uri): String? =
        try {
            ctx.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
        } catch (_: Throwable) {
            null
        }

    fun buildBaselineShotHint3250(
        viewW: Int,
        viewH: Int,
        rotationDeg: Int,
        filHboxMm: Double,
        filVboxMm: Double
    ): DnpShotHint3250 {

        val midX = viewW * 0.5f
        val vboxMm = filVboxMm.takeIf { it.isFinite() && it > 1.0 } ?: 60.0
        val hboxMm = filHboxMm.takeIf { it.isFinite() && it > 1.0 } ?: (vboxMm * 1.20)
        val ratio = (hboxMm / vboxMm).coerceIn(0.85, 1.60).toFloat()

        val boxH = (viewH * 0.26f).coerceIn(120f, viewH * 0.60f)
        val boxW = (boxH * ratio).coerceIn(140f, viewW * 0.70f)

        val cy = (viewH * 0.40f).coerceIn(boxH * 0.6f, viewH - boxH * 0.6f)
        val cxOd = viewW * 0.35f
        val cxOi = viewW * 0.65f

        val boxOd =
            RectF(cxOd - boxW * 0.5f, cy - boxH * 0.5f, cxOd + boxW * 0.5f, cy + boxH * 0.5f)
        val boxOi =
            RectF(cxOi - boxW * 0.5f, cy - boxH * 0.5f, cxOi + boxW * 0.5f, cy + boxH * 0.5f)

        val odC = clampRectF3250(boxOd, viewW, viewH)
        val oiC = clampRectF3250(boxOi, viewW, viewH)

        val pxPerMm = (odC.height() / vboxMm.toFloat()).coerceAtLeast(0.0001f)

        return DnpShotHint3250(
            previewWidth = viewW,
            previewHeight = viewH,
            leftBoxPreview = oiC,
            rightBoxPreview = odC,
            leftBoxReal3250 = true,
            rightBoxReal3250 = true,
            midlineXPreview3250 = midX,
            midlineEstimated3250 = true,
            pxPerMmFace3250 = pxPerMm, // ✅ ya no gris
            rotationDegPreview3250 = rotationDeg,
            isMirrored3250 = false,
            workEye3250 = WorkEye3250.RIGHT_OD
        )
    }

    // ============================================================
    private fun splitPolylinesOnTangentBreak3250(
        eyeLabel3250: String,
        input3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        holeCenter3250: PointF,
        roiW3250: Int,
        roiH3250: Int
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {
        val out3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>(input3250.size)
        var splits3250 = 0
        var unchanged3250 = 0
        var tooShort3250 = 0
        for ((polyIndex3250, poly3250) in input3250.withIndex()) {
            val pts3250 = poly3250.pointsLocal
            val cut3250 = findTangentBreakCut3250(pts3250, holeCenter3250)
            if (cut3250 == null) {
                out3250 += poly3250
                if (pts3250.size < 10) tooShort3250++ else unchanged3250++
                continue
            }
            val beforePts3250 = pts3250.subList(0, cut3250.cutIndex3250 + 1)
            val afterPts3250 = pts3250.subList(cut3250.cutIndex3250, pts3250.size)
            val beforePoly3250 = buildPolylineFragment3250(poly3250, beforePts3250)
            val afterPoly3250 = buildPolylineFragment3250(poly3250, afterPts3250)
            out3250 += beforePoly3250
            out3250 += afterPoly3250
            splits3250++
            Log.d(
                TAG,
                "POLY_SPLIT_TANGENT3250[$eyeLabel3250] polyId=$polyIndex3250 " +
                    "cutIndex=${cut3250.cutIndex3250} angleDiffDeg=${fmt13250(cut3250.angleDiffDeg3250)} " +
                    "deltaDist=${fmt13250(cut3250.deltaDist3250)} reason=tangent_break_enters_interior " +
                    "beforeLen=${fmt13250(arcLengthPx3250(beforePts3250))} afterLen=${fmt13250(arcLengthPx3250(afterPts3250))} " +
                    "keptFragments=2 discardedFragments=0"
            )
        }
        val filtered3250 = removeInteriorOrphanFragments3250(
            eyeLabel3250 = eyeLabel3250,
            input3250 = out3250,
            holeCenter3250 = holeCenter3250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250
        )
        Log.d(
            TAG,
            "POLY_SPLIT_SUMMARY3250[$eyeLabel3250] inputPolys=${input3250.size} outputPolys=${filtered3250.size} " +
                "splits=$splits3250 unchanged=$unchanged3250 tooShort=$tooShort3250 " +
                "orphanInteriorRemoved=${out3250.size - filtered3250.size} usesFil=false"
        )
        return filtered3250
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

        val bottom3250 = longEnough3250 &&
            (centerY3250 >= roiH3250 * 0.58f || box3250.bottom >= roiH3250 * 0.68f) &&
            (horizontal3250 || curved3250)
        if (bottom3250) return PrePolylineRole3250("BOTTOM", true, 4, score3250, "bottom_structural")

        val side3250 = longEnough3250 &&
            (centerX3250 <= roiW3250 * 0.36f || centerX3250 >= roiW3250 * 0.64f) &&
            (vertical3250 || curved3250)
        if (side3250) {
            val rightSide3250 = centerX3250 >= roiW3250 * 0.5f
            val sector3250 = when (eyeLabel3250.uppercase(Locale.US)) {
                "OD" -> if (rightSide3250) "NASAL" else "TEMPORAL"
                "OI" -> if (rightSide3250) "TEMPORAL" else "NASAL"
                else -> if (rightSide3250) "TEMPORAL" else "NASAL"
            }
            return PrePolylineRole3250(sector3250, true, 3, score3250, "side_structural")
        }

        val top3250 = longEnough3250 &&
            (centerY3250 <= roiH3250 * 0.42f || box3250.top <= roiH3250 * 0.30f) &&
            (horizontal3250 || curved3250) &&
            arc3250 >= max(24f, roiShort3250 * 0.060f)
        if (top3250) return PrePolylineRole3250("TOP", true, 1, score3250 * 0.85f, "top_candidate")

        val support3250 = longEnough3250 && (horizontal3250 || vertical3250 || curved3250)
        return if (support3250) {
            PrePolylineRole3250("SUPPORT", true, 2, score3250 * 0.75f, "generic_support")
        } else {
            PrePolylineRole3250("NOISE", false, 0, score3250, "no_structural_shape")
        }
    }

    private fun filterExtractedPolylineNoise3250(
        eyeLabel3250: String,
        input3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        roiW3250: Int,
        roiH3250: Int
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {
        if (input3250.isEmpty()) return input3250
        val classified3250 = input3250.map {
            it to classifyPrePolylineRole3250(
                eyeLabel3250 = eyeLabel3250,
                poly3250 = it,
                roiW3250 = roiW3250,
                roiH3250 = roiH3250
            )
        }
        val out3250 = input3250
        Log.d(
            TAG,
            "POLY_GEOM_ROLE_FILTER3250[$eyeLabel3250] input=${input3250.size} output=${out3250.size} " +
                "bottom=${classified3250.count { it.second.sector3250 == "BOTTOM" }} " +
                "nasal=${classified3250.count { it.second.sector3250 == "NASAL" }} " +
                "temporal=${classified3250.count { it.second.sector3250 == "TEMPORAL" }} " +
                "top=${classified3250.count { it.second.sector3250 == "TOP" }} " +
                "support=${classified3250.count { it.second.sector3250 == "SUPPORT" }} " +
                "noise=${classified3250.count { it.second.sector3250 == "NOISE" }} " +
                "policy=legacy_audit_only_no_presemantic_drop official=false semanticContinuityOwnsFiltering=true"
        )
        return out3250
    }
    private fun filterPeriocularInternalPolys3250(
        eyeLabel3250: String,
        input3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        protectedNasalFromAgws3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
        roiW3250: Int,
        roiH3250: Int,
        pupilLocal3250: PointF,
        eyeHardMaskU83250: ByteArray?,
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

        var rejectedCore3250 = 0
        var rejectedRisk3250 = 0
        var rejectedNearPupil3250 = 0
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

            pts3250.forEach { p3250 ->
                val inRisk3250 = riskBox3250.contains(p3250.x, p3250.y)
                if (inRisk3250) riskCount3250++

                if (inRisk3250 && maskHit3250(p3250)) coreCount3250++

                val dx3250 = (p3250.x - pupilLocal3250.x) / pupilRx3250
                val dy3250 = (p3250.y - pupilLocal3250.y) / pupilRy3250
                if (dx3250 * dx3250 + dy3250 * dy3250 <= 1f) nearPupilCount3250++
            }

            val denom3250 = pts3250.size.coerceAtLeast(1).toFloat()
            val riskRatio3250 = riskCount3250 / denom3250
            val coreRatio3250 = coreCount3250 / denom3250
            val nearPupilRatio3250 = nearPupilCount3250 / denom3250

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

            val protectedRimLike3250Local =
                lateralWall3250 || bottomArc3250 || wideRimSpan3250

            val centralInternalArc3250 =
                abs(centerX3250 - pupilLocal3250.x) <= max(pxMm3250 * 18f, roiW3250 * 0.22f) &&
                        centerY3250 >= pupilLocal3250.y - max(pxMm3250 * 14f, roiH3250 * 0.16f) &&
                        centerY3250 <= pupilLocal3250.y + max(pxMm3250 * 11f, roiH3250 * 0.13f) &&
                        spanX3250 >= spanY3250 * 1.15f

            val rejectCore3250 = coreRatio3250 >= 0.10f && !protectedRimLike3250Local
            val rejectNearPupil3250 = nearPupilRatio3250 >= 0.32f && !protectedRimLike3250Local
            val rejectRisk3250 = riskRatio3250 >= 0.58f && centralInternalArc3250 && !protectedRimLike3250Local

            val reject3250 = rejectCore3250 || rejectNearPupil3250 || rejectRisk3250

            if (reject3250) {
                when {
                    rejectCore3250 -> rejectedCore3250++
                    rejectNearPupil3250 -> rejectedNearPupil3250++
                    else -> rejectedRisk3250++
                }

                Log.d(
                    TAG,
                    "PERIOCULAR_POLY_REJECT3250[$eyeLabel3250] polyId=$idx3250 " +
                            "reason=${when {
                                rejectCore3250 -> "eye_core_overlap"
                                rejectNearPupil3250 -> "near_pupil_internal_arc"
                                else -> "periocular_internal_arc"
                            }} " +
                            "riskRatio=${fmt33250(riskRatio3250)} coreRatio=${fmt33250(coreRatio3250)} " +
                            "nearPupilRatio=${fmt33250(nearPupilRatio3250)} " +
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
                    "rejectedNearPupil=$rejectedNearPupil3250 protectedRimLike=$protectedRimLike3250 " +
                    "protectedNasalFromAgws=$protectedAgwsNasal3250 " +
                    "riskBox=${formatRectF3250(riskBox3250)} pxmm=${fmt13250(pxMm3250)}"
        )

        return kept3250
    }

    private fun logGreenRedScaleAuditPipeline3250(
        eyeLabel3250: String,
        stage3250: String,
        scaleSuggested3250: Float,
        scaleApplied3250: Float,
        beforePts3250: List<PointF>,
        afterPts3250: List<PointF>,
        reason3250: String
    ) {
        val beforeBox3250 = bboxOf3250(beforePts3250)
        val afterBox3250 = bboxOf3250(afterPts3250)
        val wBefore3250 = beforeBox3250?.width() ?: Float.NaN
        val hBefore3250 = beforeBox3250?.height() ?: Float.NaN
        val wAfter3250 = afterBox3250?.width() ?: Float.NaN
        val hAfter3250 = afterBox3250?.height() ?: Float.NaN
        Log.d(
            TAG,
            "GREEN_RED_SCALE_AUDIT3250[$eyeLabel3250] " +
                "stage=$stage3250 scaleSuggested=${fmt33250(scaleSuggested3250)} " +
                "scaleApplied=${fmt33250(scaleApplied3250)} " +
                "bboxWBefore=${fmt13250(wBefore3250)} bboxWAfter=${fmt13250(wAfter3250)} " +
                "bboxHBefore=${fmt13250(hBefore3250)} bboxHAfter=${fmt13250(hAfter3250)} reason=$reason3250"
        )
        val shrink3250 =
            (wBefore3250.isFinite() && wAfter3250.isFinite() && wAfter3250 < wBefore3250 * 0.999f) ||
                (hBefore3250.isFinite() && hAfter3250.isFinite() && hAfter3250 < hBefore3250 * 0.999f) ||
                scaleSuggested3250 < 0.999f ||
                scaleApplied3250 < 0.999f
        if (shrink3250) {
            Log.w(
                TAG,
                "FIL_SHRINK_DETECTED3250[$eyeLabel3250] " +
                    "stage=$stage3250 bboxWBefore=${fmt13250(wBefore3250)} bboxWAfter=${fmt13250(wAfter3250)} " +
                    "scaleSuggested=${fmt33250(scaleSuggested3250)} scaleApplied=${fmt33250(scaleApplied3250)}"
            )
        }
    }

    private fun buildProtectedNasalFromAgws3250(
        eyeLabel3250: String,
        agwsSeed3250: AgwsSeedResult3250,
        filSeedLocal3250: List<PointF>,
        roiW3250: Int,
        roiH3250: Int,
        hardAnatomyU83250: ByteArray?,
        pxPerMmGuess3250: Float
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {
        val filBox3250 = bboxOf3250(filSeedLocal3250)
        if (filBox3250 == null || agwsSeed3250.nasalHits3250 <= 0) {
            Log.d(
                TAG,
                "PROTECTED_NASAL_FROM_AGWS3250[$eyeLabel3250] agwsNasalHits=${agwsSeed3250.nasalHits3250} " +
                    "protected=0 rejectedHard=0 rejectedFar=0 rejectedXGate=0 rejectedGeom=0 reason=no_agws_nasal_or_fil_box"
            )
            return emptyList()
        }
        val pxMm3250 = pxPerMmGuess3250.takeIf { it.isFinite() && it > 0f } ?: 5f
        val nearPx3250 = max(14f, pxMm3250 * 2.5f)
        val xGateTol3250 = max(nearPx3250 * 1.5f, filBox3250.width() * 0.10f)
        val nasalWindows3250 = agwsSeed3250.windows3250.filter { it.sector3250 == "NASAL" }

        fun hardHit3250(p3250: PointF): Boolean {
            val mask3250 = hardAnatomyU83250 ?: return false
            if (mask3250.size < roiW3250 * roiH3250) return false
            val x3250 = p3250.x.roundToInt()
            val y3250 = p3250.y.roundToInt()
            if (x3250 !in 0 until roiW3250 || y3250 !in 0 until roiH3250) return false
            return (mask3250[y3250 * roiW3250 + x3250].toInt() and 0xFF) != 0
        }

        fun nasalGeom3250(p3250: PointF): Boolean {
            val cx3250 = filBox3250.centerX()
            return if (eyeLabel3250 == "OD") p3250.x > cx3250 else p3250.x < cx3250
        }

        var rejectedHard3250 = 0
        var rejectedFar3250 = 0
        var rejectedXGate3250 = 0
        var rejectedGeom3250 = 0
        val protected3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        agwsSeed3250.hits3250
            .filter { it.accepted3250 && it.sector3250 == "NASAL" }
            .forEach { hit3250 ->
                val p3250 = hit3250.point3250
                if (!p3250.x.isFinite() || !p3250.y.isFinite()) return@forEach
                if (hardHit3250(p3250)) {
                    rejectedHard3250++
                    return@forEach
                }
                val nearFil3250 = preSeedDistanceToPolylinePx3250(p3250.x, p3250.y, filSeedLocal3250) <= nearPx3250 ||
                    preSeedDistanceToPolylinePx3250(hit3250.expected3250.x, hit3250.expected3250.y, filSeedLocal3250) <= nearPx3250
                if (!nearFil3250) {
                    rejectedFar3250++
                    return@forEach
                }
                val inXGate3250 =
                    nasalWindows3250.any { it.rect3250.contains(p3250.x, p3250.y) } ||
                        nasalWindows3250.any { it.rect3250.contains(hit3250.expected3250.x, hit3250.expected3250.y) } ||
                        abs(p3250.x - hit3250.expected3250.x) <= xGateTol3250
                if (!inXGate3250) {
                    rejectedXGate3250++
                    return@forEach
                }
                if (!nasalGeom3250(p3250)) {
                    rejectedGeom3250++
                    return@forEach
                }
                protected3250 += protectedAgwsNasalPolyline3250(p3250)
            }

        Log.d(
            TAG,
            "PROTECTED_NASAL_FROM_AGWS3250[$eyeLabel3250] agwsNasalHits=${agwsSeed3250.nasalHits3250} " +
                "protected=${protected3250.size} rejectedHard=$rejectedHard3250 rejectedFar=$rejectedFar3250 " +
                "rejectedXGate=$rejectedXGate3250 rejectedGeom=$rejectedGeom3250 " +
                "nearPx=${fmt13250(nearPx3250)} xGateTol=${fmt13250(xGateTol3250)} reason=protected_nasal_from_agws"
        )
        return protected3250
    }

    private fun protectedAgwsNasalPolyline3250(p3250: PointF): EdgeMapPolylineDebug3250.Polyline3250 {
        val pts3250 = listOf(
            PointF(p3250.x, p3250.y - 3f),
            PointF(p3250.x, p3250.y - 2f),
            PointF(p3250.x, p3250.y - 1f),
            PointF(p3250.x, p3250.y),
            PointF(p3250.x, p3250.y + 1f),
            PointF(p3250.x, p3250.y + 2f),
            PointF(p3250.x, p3250.y + 3f)
        )
        val left3250 = pts3250.minOf { it.x }.roundToInt()
        val top3250 = pts3250.minOf { it.y }.roundToInt()
        val right3250 = pts3250.maxOf { it.x }.roundToInt()
        val bottom3250 = pts3250.maxOf { it.y }.roundToInt()
        return EdgeMapPolylineDebug3250.Polyline3250(
            pointsLocal = pts3250,
            pointsGlobal = pts3250.map { PointF(it.x, it.y) },
            areaPx = 0.0,
            perimeterPx = 6.0,
            bboxLocal = Rect(left3250, top3250, max(1, right3250 - left3250 + 1), max(1, bottom3250 - top3250 + 1)),
            pointCount = pts3250.size
        )
    }

    private fun filterPreSeedLineEvidence3250(
        eyeLabel3250: String,
        input3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        roiW3250: Int,
        roiH3250: Int,
        pupilLocal3250: PointF,
        semanticGuide3250: SemanticSeedGuide3250? = null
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
        var tinyKeptEyeglassSupport3250 = 0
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
                val support3250 = preSeedEyeglassSupport3250(poly3250, semanticGuide3250)
                if (support3250 != null) {
                    tinyKeptEyeglassSupport3250++
                    kept3250 += poly3250
                    Log.d(
                        TAG,
                        "PRESEED_TINY_KEEP_EYEGLASS3250[$eyeLabel3250] polyId=$polyId3250 " +
                            "arcLen=${fmt13250(arc3250)} bbox=${formatRectF3250(box3250)} " +
                            "support=$support3250 keptAsLowWeight=true"
                    )
                } else {
                    tinyDroppedNoSupport3250++
                    Log.d(
                        TAG,
                        "PRESEED_TINY_DROP_NO_EYEGLASS3250[$eyeLabel3250] polyId=$polyId3250 " +
                            "arcLen=${fmt13250(arc3250)} bbox=${formatRectF3250(box3250)} support=false " +
                            "reason=tiny_without_eyeglass_support"
                    )
                }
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

    private fun preSeedEyeglassSupport3250(
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        semanticGuide3250: SemanticSeedGuide3250?
    ): String? {
        if (semanticGuide3250?.ok3250 != true) return null
        val pts3250 = poly3250.pointsLocal
        if (pts3250.isEmpty()) return null
        var samples3250 = 0
        var eyeglass3250 = 0
        var protect3250 = 0
        var boundary3250 = 0
        var band3250 = 0
        var interior3250 = 0
        val step3250 = max(1, pts3250.size / 64)
        var i3250 = 0
        while (i3250 < pts3250.size) {
            val p3250 = pts3250[i3250]
            val x3250 = p3250.x.roundToInt()
            val y3250 = p3250.y.roundToInt()
            if (x3250 in 0 until semanticGuide3250.w3250 && y3250 in 0 until semanticGuide3250.h3250) {
                val idx3250 = y3250 * semanticGuide3250.w3250 + x3250
                if (u8AtLocal3250(semanticGuide3250.eyeglassU83250, idx3250) > 0) eyeglass3250++
                if (u8AtLocal3250(semanticGuide3250.eyeglassProtectU83250, idx3250) > 0) protect3250++
                if (u8AtLocal3250(semanticGuide3250.eyeglassBoundaryU83250, idx3250) > 0) boundary3250++
                if (u8AtLocal3250(semanticGuide3250.eyeglassBandU83250, idx3250) > 0) band3250++
                if (u8AtLocal3250(semanticGuide3250.eyeglassInteriorU83250, idx3250) > 0) interior3250++
                samples3250++
            }
            i3250 += step3250
        }
        if (samples3250 <= 0) return null
        val denom3250 = samples3250.toFloat()
        val eyeglassFrac3250 = eyeglass3250 / denom3250
        val protectFrac3250 = protect3250 / denom3250
        val boundaryFrac3250 = boundary3250 / denom3250
        val bandFrac3250 = band3250 / denom3250
        val interiorFrac3250 = interior3250 / denom3250
        return when {
            boundaryFrac3250 >= 0.08f -> "boundary"
            bandFrac3250 >= 0.12f -> "boundary"
            protectFrac3250 >= 0.18f -> "eyeglass"
            eyeglassFrac3250 >= 0.08f -> "eyeglass"
            interiorFrac3250 >= 0.30f -> "blueInterior"
            else -> null
        }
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
        ctx: Context,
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
        sp: DnpShotHint3250,
        filHboxMm: Double,
        filVboxMm: Double
    ): BoxesPack3250 {

        val base = buildBaselineShotHint3250(
            sp.previewWidth,
            sp.previewHeight,
            sp.rotationDegPreview3250,
            filHboxMm,
            filVboxMm
        )

        // Contrato 3250: LEFT = OI, RIGHT = OD (ojo del paciente), independientemente de mirroring.
        val boxOiPreviewNN =
            sp.leftBoxPreview ?: sp.leftPupilRoiPreview ?: requireNotNull(base.leftBoxPreview)
        val boxOdPreviewNN =
            sp.rightBoxPreview ?: sp.rightPupilRoiPreview ?: requireNotNull(base.rightBoxPreview)

        val leftIsReal = (sp.leftBoxPreview != null && sp.leftBoxReal3250)     // OI
        val rightIsReal = (sp.rightBoxPreview != null && sp.rightBoxReal3250) // OD
        val mappingContract3250 = logMappingContract3250(
            viewW3250 = sp.previewWidth,
            viewH3250 = sp.previewHeight,
            stillW3250 = stillBmp.width,
            stillH3250 = stillBmp.height
        )

        val boxOiStillLegacyLinear0 = mapRectPreviewToStillLinearF(
            boxOiPreviewNN, sp.previewWidth, sp.previewHeight, stillBmp.width, stillBmp.height
        )
        val boxOdStillLegacyLinear0 = mapRectPreviewToStillLinearF(
            boxOdPreviewNN, sp.previewWidth, sp.previewHeight, stillBmp.width, stillBmp.height
        )
        val boxOiStill0 = requireNotNull(previewRectToStillCenterCrop3250(
            boxOiPreviewNN, sp.previewWidth, sp.previewHeight, stillBmp.width, stillBmp.height
        ))
        val boxOdStill0 = requireNotNull(previewRectToStillCenterCrop3250(
            boxOdPreviewNN, sp.previewWidth, sp.previewHeight, stillBmp.width, stillBmp.height
        ))

        // Sanity: si el hint vino “cruzado”, lo corregimos SOLO si la separación es clara.
        val expectedOdLeft = !sp.isMirrored3250
        val odLeftOfOi = boxOdStill0.centerX() < boxOiStill0.centerX()
        val sep = abs(boxOdStill0.centerX() - boxOiStill0.centerX())
        val needSwap = (sep > 14f) && (odLeftOfOi != expectedOdLeft)

        val boxOdF = if (!needSwap) boxOdStill0 else boxOiStill0
        val boxOiF = if (!needSwap) boxOiStill0 else boxOdStill0
        val boxOdLegacyLinearF = if (!needSwap) boxOdStillLegacyLinear0 else boxOiStillLegacyLinear0
        val boxOiLegacyLinearF = if (!needSwap) boxOiStillLegacyLinear0 else boxOdStillLegacyLinear0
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

        if (p1 == null || p2 == null) return PupilPick(
            center(boxOd),
            center(boxOi),
            true,
            "cascade"
        )

        val p1InOd = boxOd.contains(p1.x, p1.y)
        val p2InOd = boxOd.contains(p2.x, p2.y)
        val p1InOi = boxOi.contains(p1.x, p1.y)
        val p2InOi = boxOi.contains(p2.x, p2.y)

        return when {
            p1InOd && p2InOi -> PupilPick(p1, p2, false, "cascade")
            p2InOd && p1InOi -> PupilPick(p2, p1, false, "cascade")
            p1InOd -> PupilPick(p1, center(boxOi), true, "cascade")
            p2InOd -> PupilPick(p2, center(boxOi), true, "cascade")
            p1InOi -> PupilPick(center(boxOd), p1, true, "cascade")
            p2InOi -> PupilPick(center(boxOd), p2, true, "cascade")
            else -> {
                val (left, right) = if (p1.x <= p2.x) p1 to p2 else p2 to p1
                PupilPick(left, right, false, "cascade")
            }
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
                PupilPick(od0, oi0, estimated = false, src = "iris")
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

        val odOkReal = pupilOdDet.x.isFinite() && pupilOdDet.y.isFinite()
        val oiOkReal = pupilOiDet.x.isFinite() && pupilOiDet.y.isFinite()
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
        pupilYFracFromTop: Float = 0.45f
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

        val roiW = max(
            distMidToPupil / pupilXFracFromMid,
            (expWpx * widthScale).coerceAtLeast(expWpx + 80f)
        ).coerceIn(180f, w * 0.95f)

        val roiH = (expHpx * heightScale + 90f).coerceIn(180f, h * 0.90f)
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

        val roiOD0 = roiFromMidline40603250(
            mid = pm.midline3250,
            yRefGlobal = bridgeY,
            pupil = pm.pupilOdForRoi,
            bmpW = stillBmp.width,
            bmpH = stillBmp.height,
            expWpx = expWpx,
            expHpx = expHpx
        )

        val roiOI0 = roiFromMidline40603250(
            mid = pm.midline3250,
            yRefGlobal = bridgeY,
            pupil = pm.pupilOiForRoi,
            bmpW = stillBmp.width,
            bmpH = stillBmp.height,
            expWpx = expWpx,
            expHpx = expHpx
        )

        val roiOdRectF = clampRectFToBmp3250(roiOD0, stillBmp.width, stillBmp.height)
        val roiOiRectF = clampRectFToBmp3250(roiOI0, stillBmp.width, stillBmp.height)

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

            // 3250 extras
            pxPerMmFace3250 = dd(m.pxPerMmFaceD),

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
                dnpOdMm = Double.NaN,
                dnpOiMm = Double.NaN,
                dnpTotalMm = Double.NaN,
                npdMm = Double.NaN,
                bridgeMm = Double.NaN,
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

private fun saveDebugEdgeU83250(
    ctx: Context,
    edgeU83250: ByteArray,
    w3250: Int,
    h3250: Int,
    name3250: String
) {
    if (w3250 <= 0 || h3250 <= 0) return
    if (edgeU83250.size < w3250 * h3250) return

    val bmp3250 = createBitmap(w3250, h3250)

    val pixels3250 = IntArray(w3250 * h3250)

    for (i3250 in pixels3250.indices) {
        val v3250 = edgeU83250[i3250].toInt() and 0xFF
        pixels3250[i3250] =
            if (v3250 != 0) {
                0xFFFFFFFF.toInt()
            } else {
                0xFF000000.toInt()
            }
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

    try {
        val ts3250 = SimpleDateFormat(
            "yyyyMMdd_HHmmss_SSS",
            Locale.US
        ).format(Date())

        val values3250 = ContentValues().apply {
            put(
                MediaStore.Images.Media.DISPLAY_NAME,
                "${name3250}_$ts3250.png"
            )
            put(
                MediaStore.Images.Media.MIME_TYPE,
                "image/png"
            )
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                Environment.DIRECTORY_PICTURES + "/PrecalDNP"
            )
        }

        val uri3250 = ctx.contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values3250
        )

        if (uri3250 != null) {
            ctx.contentResolver.openOutputStream(uri3250)?.use { out3250 ->
                bmp3250.compress(
                    Bitmap.CompressFormat.PNG,
                    100,
                    out3250
                )
            }
        }
    } catch (t3250: Throwable) {
        Log.w(TAG, "saveDebugEdgeU83250 failed name=$name3250", t3250)
    } finally {
        bmp3250.recycle()
    }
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

    private data class EdgeAnatomyRoiMasks3250(
        val hardVetoU83250: ByteArray?,
        val softVetoU83250: ByteArray?,
        val febEyeMaskU83250: ByteArray?
    )

    private fun buildEdgeAnatomyMasksRoiLocal3250(
        eyeLabel3250: String,
        iris3250: IrisPack3250,
        roi3250: android.graphics.Rect,
        pupilGlobal3250: PointF,
        pxPerMmGuess3250: Float,
        w3250: Int,
        h3250: Int
    ): EdgeAnatomyRoiMasks3250 {
        val n3250 = w3250 * h3250
        if (w3250 <= 0 || h3250 <= 0 || n3250 <= 0 || !iris3250.ok) {
            Log.d(TAG, "EDGE_MASKS_ROILOCAL3250[$eyeLabel3250] enabled=false reason=invalid_input")
            return EdgeAnatomyRoiMasks3250(null, null, null)
        }

        val pxMm3250 = pxPerMmGuess3250.takeIf { it.isFinite() && it > 0f } ?: 5.5f
        val eyeKernelW3250 = 11
        val eyeKernelH3250 = 19
        val eyeStrokePx3250 = 11
        val irisKernelW3250 = 9
        val irisKernelH3250 = 9
        val noseKernelW3250 = 21
        val noseKernelH3250 = 31
        val earKernelW3250 = 9
        val earKernelH3250 = 25
        val earStrokePx3250 = 9
        val browKernelW3250 = 1
        val browKernelH3250 = 1

        fun dilateAnisotropic3250(maskU83250: ByteArray, kernelW3250: Int, kernelH3250: Int): ByteArray {
            if (maskU83250.size < n3250 || kernelW3250 <= 1 && kernelH3250 <= 1) return maskU83250
            val src3250 = org.opencv.core.Mat(h3250, w3250, org.opencv.core.CvType.CV_8UC1)
            val dst3250 = org.opencv.core.Mat()
            val k3250 = org.opencv.imgproc.Imgproc.getStructuringElement(
                org.opencv.imgproc.Imgproc.MORPH_ELLIPSE,
                org.opencv.core.Size(kernelW3250.toDouble(), kernelH3250.toDouble())
            )
            src3250.put(0, 0, maskU83250)
            org.opencv.imgproc.Imgproc.dilate(src3250, dst3250, k3250)
            val out3250 = ByteArray(n3250)
            dst3250.get(0, 0, out3250)
            src3250.release()
            dst3250.release()
            k3250.release()
            return out3250
        }

        fun drawClosedPolylineIntoMask3250(
            baseMaskU83250: ByteArray,
            polys3250: List<List<PointF>>,
            strokePx3250: Int
        ): ByteArray {
            if (baseMaskU83250.size < n3250 || polys3250.isEmpty()) return baseMaskU83250
            val mask3250 = org.opencv.core.Mat(h3250, w3250, org.opencv.core.CvType.CV_8UC1)
            mask3250.put(0, 0, baseMaskU83250)
            polys3250.forEach { poly3250 ->
                val pts3250 = poly3250
                    .filter { it.x.isFinite() && it.y.isFinite() }
                    .map {
                        org.opencv.core.Point(
                            (it.x - roi3250.left.toFloat()).roundToInt().coerceIn(0, w3250 - 1).toDouble(),
                            (it.y - roi3250.top.toFloat()).roundToInt().coerceIn(0, h3250 - 1).toDouble()
                        )
                    }
                if (pts3250.size >= 2) {
                    val mop3250 = org.opencv.core.MatOfPoint()
                    mop3250.fromList(pts3250)
                    org.opencv.imgproc.Imgproc.polylines(
                        mask3250,
                        listOf(mop3250),
                        true,
                        org.opencv.core.Scalar(255.0),
                        strokePx3250.coerceIn(1, 32)
                    )
                    mop3250.release()
                }
            }
            val out3250 = ByteArray(n3250)
            mask3250.get(0, 0, out3250)
            mask3250.release()
            return out3250
        }

        fun drawOpenPolylineIntoMask3250(
            polys3250: List<List<PointF>>,
            strokePx3250: Int
        ): ByteArray {
            if (polys3250.isEmpty()) return ByteArray(n3250)
            val mask3250 = org.opencv.core.Mat.zeros(h3250, w3250, org.opencv.core.CvType.CV_8UC1)
            polys3250.forEach { poly3250 ->
                val pts3250 = poly3250
                    .filter { it.x.isFinite() && it.y.isFinite() }
                    .map {
                        org.opencv.core.Point(
                            (it.x - roi3250.left.toFloat()).roundToInt().coerceIn(0, w3250 - 1).toDouble(),
                            (it.y - roi3250.top.toFloat()).roundToInt().coerceIn(0, h3250 - 1).toDouble()
                        )
                    }
                if (pts3250.size >= 2) {
                    val mop3250 = org.opencv.core.MatOfPoint()
                    mop3250.fromList(pts3250)
                    org.opencv.imgproc.Imgproc.polylines(
                        mask3250,
                        listOf(mop3250),
                        false,
                        org.opencv.core.Scalar(255.0),
                        strokePx3250.coerceIn(1, 24)
                    )
                    mop3250.release()
                }
            }
            val out3250 = ByteArray(n3250)
            mask3250.get(0, 0, out3250)
            mask3250.release()
            return out3250
        }

        fun nasalRightForClamp3250(nosePolys3250: List<List<PointF>>): Boolean {
            val side3250 = eyeLabel3250.uppercase(Locale.US)
            if (side3250 == "OD") return true
            if (side3250 == "OI") return false
            val noseBox3250 = bboxOf3250(nosePolys3250.flatten())
            return (noseBox3250?.centerX() ?: pupilGlobal3250.x) > pupilGlobal3250.x
        }

        fun clampNoseToNasalSide3250(maskU83250: ByteArray, nosePolys3250: List<List<PointF>>): Pair<ByteArray, Int> {
            if (maskU83250.size < n3250) return maskU83250 to -1
            val nasalRight3250 = nasalRightForClamp3250(nosePolys3250)
            val slabW3250 = max(w3250 * 0.38f, pxMm3250 * 8.0f)
                .roundToInt()
                .coerceIn(1, max(1, (w3250 * 0.52f).roundToInt()))
            val clampX3250 = if (nasalRight3250) w3250 - slabW3250 else slabW3250 - 1
            val out3250 = maskU83250.copyOf()
            for (y3250 in 0 until h3250) {
                val row3250 = y3250 * w3250
                for (x3250 in 0 until w3250) {
                    val keep3250 = if (nasalRight3250) x3250 >= clampX3250 else x3250 <= clampX3250
                    if (!keep3250) out3250[row3250 + x3250] = 0
                }
            }
            return out3250 to clampX3250
        }

        fun reinforceNoseBridgeCapsule3250(maskU83250: ByteArray, nosePolys3250: List<List<PointF>>): ByteArray {
            if (maskU83250.size < n3250 || countNzU83250(maskU83250) >= max(120, (h3250 * 0.50f).roundToInt())) {
                return maskU83250
            }
            val nasalRight3250 = nasalRightForClamp3250(nosePolys3250)
            val noseBox3250 = bboxOf3250(nosePolys3250.flatten())
            val defaultCx3250 = if (nasalRight3250) w3250 - max(8f, pxMm3250 * 3.0f) else max(8f, pxMm3250 * 3.0f)
            val cx3250 = ((noseBox3250?.centerX() ?: (roi3250.left + defaultCx3250)) - roi3250.left.toFloat())
                .takeIf { it.isFinite() }
                ?.coerceIn(0f, (w3250 - 1).toFloat())
                ?: defaultCx3250.coerceIn(0f, (w3250 - 1).toFloat())
            val pupilYLocal3250 = (pupilGlobal3250.y - roi3250.top.toFloat()).coerceIn(0f, (h3250 - 1).toFloat())
            val y03250 = (pupilYLocal3250 - pxMm3250 * 8.0f).coerceIn(0f, (h3250 - 1).toFloat())
            val y13250 = (pupilYLocal3250 + pxMm3250 * 12.0f).coerceIn(0f, (h3250 - 1).toFloat())
            val r3250 = max(8f, pxMm3250 * 2.6f)
            val r23250 = r3250 * r3250
            val out3250 = maskU83250.copyOf()
            for (y3250 in 0 until h3250) {
                val yf3250 = y3250.toFloat()
                val nearestY3250 = yf3250.coerceIn(y03250, y13250)
                val dy3250 = yf3250 - nearestY3250
                val row3250 = y3250 * w3250
                val xMin3250 = (cx3250 - r3250).roundToInt().coerceIn(0, w3250 - 1)
                val xMax3250 = (cx3250 + r3250).roundToInt().coerceIn(0, w3250 - 1)
                for (x3250 in xMin3250..xMax3250) {
                    val dx3250 = x3250.toFloat() - cx3250
                    if (dx3250 * dx3250 + dy3250 * dy3250 <= r23250) {
                        out3250[row3250 + x3250] = 0xFF.toByte()
                    }
                }
            }
            return out3250
        }

        fun clampEarToTemporalEdge3250(maskU83250: ByteArray, earPolys3250: List<List<PointF>>): Pair<ByteArray, Int> {
            if (maskU83250.size < n3250 || earPolys3250.isEmpty()) return maskU83250 to -1
            val earBox3250 = bboxOf3250(earPolys3250.flatten()) ?: return ByteArray(n3250) to -1
            val temporalLeft3250 = earBox3250.centerX() < pupilGlobal3250.x
            val sideBandW3250 = max(20f, min(w3250 * 0.16f, pxMm3250 * 9.0f))
                .roundToInt()
                .coerceIn(1, w3250)
            val clampX3250 = if (temporalLeft3250) sideBandW3250 - 1 else w3250 - sideBandW3250
            val out3250 = maskU83250.copyOf()
            for (y3250 in 0 until h3250) {
                val row3250 = y3250 * w3250
                for (x3250 in 0 until w3250) {
                    val keep3250 = if (temporalLeft3250) x3250 <= clampX3250 else x3250 >= clampX3250
                    if (!keep3250) out3250[row3250 + x3250] = 0
                }
            }
            return out3250 to clampX3250
        }

        val eyePolys3250 = eyePolysForRoi3250(iris3250, roi3250, pupilGlobal3250)
        val eyeFillMask3250 = rasterizeGlobalPolysToRoiMask3250(
            eyePolys3250,
            roi3250,
            w3250,
            h3250,
            dilatePx3250 = 0
        )
        val eyeRawMask3250 = drawClosedPolylineIntoMask3250(
            baseMaskU83250 = eyeFillMask3250,
            polys3250 = eyePolys3250,
            strokePx3250 = eyeStrokePx3250
        )
        val eyeExpandedMask3250 = dilateAnisotropic3250(eyeRawMask3250, eyeKernelW3250, eyeKernelH3250)

        val irisRawMask3250 = buildIrisDiskMaskRoiLocal3250(
            eyePolys3250 = eyePolys3250,
            roi3250 = roi3250,
            pupilGlobal3250 = pupilGlobal3250,
            w3250 = w3250,
            h3250 = h3250
        )
        val irisExpandedMask3250 = dilateAnisotropic3250(irisRawMask3250, irisKernelW3250, irisKernelH3250)

        val browPolys3250 = nearestPolysForRoiLocalMask3250(
            polys3250 = iris3250.browPolysFineGlobal3250,
            roi3250 = roi3250,
            pupilGlobal3250 = pupilGlobal3250,
            marginX3250 = max(10f, pxMm3250 * 2.0f),
            marginY3250 = max(12f, pxMm3250 * 3.0f),
            maxCount3250 = 1
        )
        val browRawMask3250 = rasterizeGlobalPolysToRoiMask3250(
            browPolys3250,
            roi3250,
            w3250,
            h3250,
            dilatePx3250 = 0
        )
        val browExpandedMask3250 = browRawMask3250
        val nosePolys3250 = nearestPolysForRoiLocalMask3250(
            polys3250 = listOf(iris3250.nosePolyFineGlobal3250).filter { it.size >= 3 },
            roi3250 = roi3250,
            pupilGlobal3250 = pupilGlobal3250,
            marginX3250 = max(10f, pxMm3250 * 2.5f),
            marginY3250 = max(10f, pxMm3250 * 2.0f),
            maxCount3250 = 1
        )
        val noseMaskRaw3250 = rasterizeGlobalPolysToRoiMask3250(
            nosePolys3250,
            roi3250,
            w3250,
            h3250,
            dilatePx3250 = 0
        )
        val noseClampedRaw3250 = clampNoseToNasalSide3250(noseMaskRaw3250, nosePolys3250)
        val noseReinforced3250 = reinforceNoseBridgeCapsule3250(noseClampedRaw3250.first, nosePolys3250)
        val noseExpandedPreClamp3250 = dilateAnisotropic3250(noseReinforced3250, noseKernelW3250, noseKernelH3250)
        val noseExpanded3250 = clampNoseToNasalSide3250(noseExpandedPreClamp3250, nosePolys3250)

        val earPolys3250 = nearestPolysForRoiLocalMask3250(
            polys3250 = iris3250.earPolysFineGlobal3250,
            roi3250 = roi3250,
            pupilGlobal3250 = pupilGlobal3250,
            marginX3250 = max(18f, pxMm3250 * 5.0f),
            marginY3250 = max(28f, pxMm3250 * 9.0f),
            maxCount3250 = 1
        )
        val earRawStroke3250 = drawOpenPolylineIntoMask3250(
            polys3250 = earPolys3250,
            strokePx3250 = earStrokePx3250
        )
        val earRawMask3250 = clampEarToTemporalEdge3250(earRawStroke3250, earPolys3250)
        val earExpandedPreClamp3250 = dilateAnisotropic3250(earRawMask3250.first, earKernelW3250, earKernelH3250)
        val earExpandedMask3250 = clampEarToTemporalEdge3250(earExpandedPreClamp3250, earPolys3250)

        val febEyeMask3250 = mergeMasksU83250(eyeExpandedMask3250, irisExpandedMask3250, noseExpanded3250.first)
        val hardMask3250 = mergeMasksU83250(febEyeMask3250, earExpandedMask3250.first)
        val softMask3250 = browExpandedMask3250.takeIf { countNzU83250(it) > 0 }
        val febEyeMaskNz3250 = countNzU83250(febEyeMask3250)
        val hardNz3250 = countNzU83250(hardMask3250)
        val softNz3250 = countNzU83250(softMask3250)

        Log.d(
            TAG,
            "EDGE_MASKS_ROILOCAL3250[$eyeLabel3250] enabled=true " +
                "eyeRawNZ=${countNzU83250(eyeRawMask3250)} eyeExpandedNZ=${countNzU83250(eyeExpandedMask3250)} " +
                "irisNZ=${countNzU83250(irisExpandedMask3250)} " +
                "noseRawNZ=${countNzU83250(noseMaskRaw3250)} noseExpandedNZ=${countNzU83250(noseExpanded3250.first)} " +
                "noseClampX=${noseExpanded3250.second} earRawNZ=${countNzU83250(earRawMask3250.first)} " +
                "earExpandedNZ=${countNzU83250(earExpandedMask3250.first)} earClampX=${earExpandedMask3250.second} " +
                "browNZ=${countNzU83250(browExpandedMask3250)} " +
                "febEyeMaskNZ=$febEyeMaskNz3250 hardNZ=$hardNz3250 softNZ=$softNz3250 " +
                "eyeKernel=${eyeKernelW3250}x${eyeKernelH3250} noseKernel=${noseKernelW3250}x${noseKernelH3250} " +
                "earKernel=${earKernelW3250}x${earKernelH3250} browKernel=${browKernelW3250}x${browKernelH3250} " +
                "policy=edge_map_only hard=eye_lid_iris_immediate_nose_ear_v2 soft=brow febEyeMask=eye_lid_iris_nose_no_brow_no_ear"
        )

        return EdgeAnatomyRoiMasks3250(
            hardVetoU83250 = hardMask3250.takeIf { hardNz3250 > 0 },
            softVetoU83250 = softMask3250,
            febEyeMaskU83250 = febEyeMask3250.takeIf { febEyeMaskNz3250 > 0 }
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

    private fun keepMedialRoiSlab3250(
        maskU83250: ByteArray,
        polysGlobal3250: List<List<PointF>>,
        roi3250: android.graphics.Rect,
        pupilGlobal3250: PointF,
        w3250: Int,
        h3250: Int,
        pxMm3250: Float
    ): ByteArray {
        if (maskU83250.isEmpty() || polysGlobal3250.isEmpty()) return maskU83250
        val noseBox3250 = bboxOf3250(polysGlobal3250.flatten()) ?: return maskU83250
        val noseIsLeftOfPupil3250 = noseBox3250.centerX() < pupilGlobal3250.x
        val slabW3250 = max(14f, min(w3250 * 0.24f, pxMm3250 * 5.0f)).roundToInt().coerceIn(1, w3250)
        val out3250 = maskU83250.copyOf()
        for (y3250 in 0 until h3250) {
            val row3250 = y3250 * w3250
            for (x3250 in 0 until w3250) {
                val keep3250 = if (noseIsLeftOfPupil3250) x3250 <= slabW3250 else x3250 >= w3250 - 1 - slabW3250
                if (!keep3250) out3250[row3250 + x3250] = 0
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

    private fun eyeVetoMarginPx3250(pxPerMmGuess3250: Float): Int {
        return ((pxPerMmGuess3250.takeIf { it.isFinite() && it > 0f } ?: 5.5f) * 1.65f)
            .roundToInt()
            .coerceIn(8, 18)
    }

    private fun legacyDisabledEyePolylineFilter3250(
        eyeLabel3250: String,
        input3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        eyeVetoMaskU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        marginPx3250: Int
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {
        if (roiW3250 <= 0 || roiH3250 <= 0 || eyeVetoMaskU83250.size < roiW3250 * roiH3250) {
            Log.w(TAG, "LEGACY_DISABLED_EYE_FILTER_FAIL3250[$eyeLabel3250] reason=eye_polygon_missing_or_too_small")
            Log.d(
                TAG,
                "LEGACY_DISABLED_EYE_FILTER3250[$eyeLabel3250] inputPolys=${input3250.size} removedEyePolys=0 " +
                    "splitEyeCrossing=0 keptRimLike=${input3250.size} outputPolys=${input3250.size} eyePolyArea=0 marginPx=$marginPx3250"
            )
            return input3250
        }
        val eyeArea3250 = countNzU83250(eyeVetoMaskU83250)
        if (eyeArea3250 < 12) {
            Log.w(TAG, "LEGACY_DISABLED_EYE_FILTER_FAIL3250[$eyeLabel3250] reason=eye_polygon_missing_or_too_small")
        }
        val out3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>(input3250.size)
        var removedEyePolys3250 = 0
        var splitEyeCrossing3250 = 0
        var keptRimLike3250 = 0
        var removedOrphanIrregular3250 = 0
        val eyeMaskBox3250 = bboxFromMask3250(eyeVetoMaskU83250, roiW3250, roiH3250)

        fun insideMask3250(p3250: PointF): Boolean {
            val x3250 = p3250.x.roundToInt()
            val y3250 = p3250.y.roundToInt()
            if (x3250 !in 0 until roiW3250 || y3250 !in 0 until roiH3250) return false
            return (eyeVetoMaskU83250[y3250 * roiW3250 + x3250].toInt() and 0xFF) != 0
        }

        for (poly3250 in input3250) {
            val pts3250 = poly3250.pointsLocal
            if (pts3250.size < 2) continue
            val insideFlags3250 = pts3250.map(::insideMask3250)
            val insideCount3250 = insideFlags3250.count { it }
            val insideRatio3250 = insideCount3250.toFloat() / pts3250.size.coerceAtLeast(1).toFloat()
            val box3250 = bboxOf3250(pts3250)
            val arc3250 = arcLengthPx3250(pts3250)
            val spanX3250 = box3250?.width() ?: 0f
            val spanY3250 = box3250?.height() ?: 0f
            val preRole3250 = classifyPrePolylineRole3250(
                eyeLabel3250 = eyeLabel3250,
                poly3250 = poly3250,
                roiW3250 = roiW3250,
                roiH3250 = roiH3250
            )
            val priorityStructural3250 =
                preRole3250.sector3250 == "BOTTOM" ||
                    preRole3250.sector3250 == "NASAL" ||
                    preRole3250.sector3250 == "TEMPORAL"
            val verticalRimLike3250 = spanY3250 >= max(42f, spanX3250 * 1.65f) && arc3250 >= max(55f, roiH3250 * 0.18f)
            val horizontalRimLike3250 = spanX3250 >= max(50f, spanY3250 * 1.80f) && arc3250 >= max(65f, roiW3250 * 0.18f)
            val rimLike3250 = verticalRimLike3250 || (horizontalRimLike3250 && insideRatio3250 < 0.35f) || priorityStructural3250
            val eyeAdjacent3250 = box3250?.let { rectsIntersect3250(it, expandRectF3250(eyeMaskBox3250, 24f, 24f)) } == true
            val irregularOrphan3250 = eyeAdjacent3250 && !rimLike3250 && isIrregularLooseEyeArtifact3250(pts3250, roiW3250, roiH3250)

            if (insideRatio3250 > 0.60f && !rimLike3250) {
                removedEyePolys3250++
                continue
            }
            if (irregularOrphan3250) {
                removedOrphanIrregular3250++
                continue
            }
            if (insideCount3250 == 0) {
                out3250 += poly3250
                if (rimLike3250) keptRimLike3250++
                continue
            }
            if (rimLike3250 && (insideRatio3250 < 0.45f || priorityStructural3250)) {
                out3250 += poly3250
                keptRimLike3250++
                continue
            }

            val keptFragments3250 = splitEyeCrossingByTangentBreak3250(
                poly3250 = poly3250,
                insideFlags3250 = insideFlags3250,
                roiW3250 = roiW3250,
                roiH3250 = roiH3250
            )

            if (keptFragments3250.isEmpty()) {
                removedEyePolys3250++
            } else {
                splitEyeCrossing3250++
                out3250 += keptFragments3250
            }
        }

        Log.d(
            TAG,
            "LEGACY_DISABLED_EYE_FILTER3250[$eyeLabel3250] inputPolys=${input3250.size} removedEyePolys=$removedEyePolys3250 " +
                "splitEyeCrossing=$splitEyeCrossing3250 keptRimLike=$keptRimLike3250 " +
                "removedOrphanIrregular=$removedOrphanIrregular3250 outputPolys=${out3250.size} " +
                "eyePolyArea=$eyeArea3250 marginPx=$marginPx3250"
        )
        if (eyeArea3250 < 12) {
            Log.w(TAG, "LEGACY_DISABLED_EYE_FILTER_FAIL3250[$eyeLabel3250] reason=eye_polygon_missing_or_too_small")
        }
        return out3250
    }

    private fun splitEyeCrossingByTangentBreak3250(
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        insideFlags3250: List<Boolean>,
        roiW3250: Int,
        roiH3250: Int
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {
        val pts3250 = poly3250.pointsLocal
        if (pts3250.size < 10 || insideFlags3250.size != pts3250.size) return emptyList()

        val k3250 = 3
        var bestIdx3250 = -1
        var bestScore3250 = 0f
        var i3250 = k3250
        while (i3250 <= pts3250.lastIndex - k3250) {
            val beforeInside3250 = countInsideWindow3250(insideFlags3250, i3250 - k3250, i3250)
            val afterInside3250 = countInsideWindow3250(insideFlags3250, i3250, i3250 + k3250)
            val crossesEyeState3250 = beforeInside3250 != afterInside3250 || beforeInside3250 > 0 || afterInside3250 > 0
            if (!crossesEyeState3250) {
                i3250++
                continue
            }
            val tBefore3250 = atan2(
                pts3250[i3250].y - pts3250[i3250 - k3250].y,
                pts3250[i3250].x - pts3250[i3250 - k3250].x
            )
            val tAfter3250 = atan2(
                pts3250[i3250 + k3250].y - pts3250[i3250].y,
                pts3250[i3250 + k3250].x - pts3250[i3250].x
            )
            val angleDiff3250 = angleDiffDeg3250(tBefore3250, tAfter3250)
            if (angleDiff3250 < 42f) {
                i3250++
                continue
            }
            val score3250 = angleDiff3250 + abs(afterInside3250 - beforeInside3250) * 10f
            if (score3250 > bestScore3250) {
                bestScore3250 = score3250
                bestIdx3250 = i3250
            }
            i3250++
        }

        if (bestIdx3250 < 0) return emptyList()

        val left3250 = pts3250.subList(0, bestIdx3250 + 1)
        val right3250 = pts3250.subList(bestIdx3250, pts3250.size)
        val candidates3250 = listOf(left3250, right3250)
            .filter { it.size >= 6 && arcLengthPx3250(it) >= 16f }
            .filter { frag3250 ->
                val insideRatio3250 = frag3250.count { p3250 ->
                    val idx3250 = pts3250.indexOf(p3250)
                    idx3250 >= 0 && insideFlags3250[idx3250]
                }.toFloat() / frag3250.size.coerceAtLeast(1).toFloat()
                insideRatio3250 < 0.30f && fragmentLooksLikeRimArc3250(frag3250, roiW3250, roiH3250)
            }

        return candidates3250
            .maxByOrNull { arcLengthPx3250(it) }
            ?.let { listOf(buildPolylineFragment3250(poly3250, it)) }
            ?: emptyList()
    }

    private fun countInsideWindow3250(flags3250: List<Boolean>, start3250: Int, end3250: Int): Int {
        var n3250 = 0
        val s3250 = start3250.coerceAtLeast(0)
        val e3250 = end3250.coerceAtMost(flags3250.lastIndex)
        for (i3250 in s3250..e3250) {
            if (flags3250[i3250]) n3250++
        }
        return n3250
    }

    private fun fragmentLooksLikeRimArc3250(
        pts3250: List<PointF>,
        roiW3250: Int,
        roiH3250: Int
    ): Boolean {
        val box3250 = bboxOf3250(pts3250) ?: return false
        val arc3250 = arcLengthPx3250(pts3250)
        val spanX3250 = box3250.width()
        val spanY3250 = box3250.height()
        val roiShort3250 = min(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val longEnough3250 = arc3250 >= max(22f, roiShort3250 * 0.055f)
        val verticalWall3250 = spanY3250 >= max(32f, spanX3250 * 1.45f)
        val horizontalArc3250 = spanX3250 >= max(38f, spanY3250 * 1.45f)
        val curvedArc3250 = spanX3250 >= 18f && spanY3250 >= 18f && arc3250 >= max(spanX3250, spanY3250) * 1.25f
        return longEnough3250 && !isIrregularLooseEyeArtifact3250(pts3250, roiW3250, roiH3250) &&
            (verticalWall3250 || horizontalArc3250 || curvedArc3250)
    }

    private fun isIrregularLooseEyeArtifact3250(
        pts3250: List<PointF>,
        roiW3250: Int,
        roiH3250: Int
    ): Boolean {
        if (pts3250.size < 8) return true
        val box3250 = bboxOf3250(pts3250) ?: return true
        val arc3250 = arcLengthPx3250(pts3250)
        val chord3250 = distPoints3250(pts3250.first(), pts3250.last()).coerceAtLeast(1f)
        val span3250 = max(box3250.width(), box3250.height()).coerceAtLeast(1f)
        val roiShort3250 = min(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val tangentBreaks3250 = tangentBreakCount3250(pts3250)
        val tortuous3250 = arc3250 / chord3250 > 1.85f || arc3250 / span3250 > 2.15f
        val tooShortLoose3250 = arc3250 < max(28f, roiShort3250 * 0.065f)
        val manyTurns3250 = tangentBreaks3250 >= 3
        val lowSpan3250 = box3250.width() < roiShort3250 * 0.10f && box3250.height() < roiShort3250 * 0.10f
        return tooShortLoose3250 || (tortuous3250 && manyTurns3250) || (lowSpan3250 && manyTurns3250)
    }

    private fun tangentBreakCount3250(pts3250: List<PointF>): Int {
        if (pts3250.size < 7) return 0
        var breaks3250 = 0
        var lastBreakIdx3250 = -99
        val k3250 = 3
        var i3250 = k3250
        while (i3250 <= pts3250.lastIndex - k3250) {
            val a03250 = pts3250[i3250 - k3250]
            val a13250 = pts3250[i3250]
            val b13250 = pts3250[i3250 + k3250]
            val before3250 = atan2(a13250.y - a03250.y, a13250.x - a03250.x)
            val after3250 = atan2(b13250.y - a13250.y, b13250.x - a13250.x)
            if (angleDiffDeg3250(before3250, after3250) > 38f && i3250 - lastBreakIdx3250 > 3) {
                breaks3250++
                lastBreakIdx3250 = i3250
            }
            i3250++
        }
        return breaks3250
    }

    private fun bboxFromMask3250(maskU83250: ByteArray, w3250: Int, h3250: Int): RectF {
        if (w3250 <= 0 || h3250 <= 0 || maskU83250.size < w3250 * h3250) return RectF()
        var minX3250 = w3250
        var minY3250 = h3250
        var maxX3250 = -1
        var maxY3250 = -1
        for (y3250 in 0 until h3250) {
            val row3250 = y3250 * w3250
            for (x3250 in 0 until w3250) {
                if ((maskU83250[row3250 + x3250].toInt() and 0xFF) == 0) continue
                if (x3250 < minX3250) minX3250 = x3250
                if (y3250 < minY3250) minY3250 = y3250
                if (x3250 > maxX3250) maxX3250 = x3250
                if (y3250 > maxY3250) maxY3250 = y3250
            }
        }
        return if (maxX3250 >= minX3250 && maxY3250 >= minY3250) {
            RectF(minX3250.toFloat(), minY3250.toFloat(), (maxX3250 + 1).toFloat(), (maxY3250 + 1).toFloat())
        } else {
            RectF()
        }
    }


    private data class SeedFilWeightStats3250(
        val wMean3250: Float,
        val nearFrac83250: Float,
        val nearFrac163250: Float,
        val farFrac323250: Float,
        val touchRoi3250: Boolean,
        val hugeBox3250: Boolean,
        val aboveSeedTop3250: Boolean
    )

    private data class InnerScale3250(
        val innerMaxWidthPx3250: Float?,
        val pxMmInner3250: Float?,
        val scaleSource3250: String,
        val reason3250: String
    )

    private data class ObservedInnerSeed3250(
        val filLocal3250: List<PointF>,
        val center3250: PointF,
        val pxPerMmSeed3250: Float,
        val source3250: String,
        val bottomYSeed3250: Float?,
        val nasalXSeed3250: Float?,
        val temporalXSeed3250: Float?,
        val seedValid3250: Boolean,
        val rejectReason3250: String
    )

    private data class ObservedRimSeedBox3250(
        val filLocal3250: List<PointF>,
        val observedSeedBox3250: RectF,
        val searchWindow3250: RectF,
        val center3250: PointF,
        val pxPerMmSeed3250: Float,
        val source3250: String,
        val seedEvidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val rimStructuralPolys3250: Int,
        val insideWindow3250: Int,
        val outsideRejected3250: Int,
        val seedScaleSource3250: String,
        val officialScaleSource3250: String,
        val metricOfficial3250: Boolean,
        val fitDx3250: Float,
        val fitDy3250: Float,
        val fitRotDeg3250: Float,
        val fitScaleDelta3250: Float,
        val fitScore3250: Float,
        val fitCoverage3250: Float,
        val fitMedianDist3250: Float,
        val fitP90Dist3250: Float,
        val seedValid3250: Boolean,
        val rejectReason3250: String
    )

    private data class RadialHoleSourceDecision3250(
        val poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        val kept3250: Boolean,
        val reason3250: String,
        val support3250: String,
        val color3250: Int
    )

    private data class RadialHoleSourceResult3250(
        val radialSourcePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val decisions3250: List<RadialHoleSourceDecision3250>,
        val rejectedTiny3250: Int,
        val rejectedOrphan3250: Int,
        val rejectedEyeInterior3250: Int,
        val rejectedPeriocular3250: Int,
        val keptEyeglassSupport3250: Int,
        val keptBoundarySupport3250: Int,
        val keptStructural3250: Int,
        val reason3250: String
    )

    private fun preFitBottomCount3250(
        polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filPtsLocal3250: List<PointF>
    ): Int {
        val box3250 = bboxOf3250(filPtsLocal3250) ?: return 0
        val bottomY3250 = box3250.top + box3250.height() * 0.62f
        return polys3250.count { poly3250 ->
            val pBox3250 = bboxOf3250(poly3250.pointsLocal) ?: return@count false
            val arc3250 = arcLengthPx3250(poly3250.pointsLocal)
            pBox3250.centerY() >= bottomY3250 && arc3250 >= max(10f, box3250.width() * 0.035f)
        }
    }

    private fun buildRadialHoleSource3250(
        ctx3250: Context,
        eyeLabel3250: String,
        grayRoiU83250: ByteArray,
        rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        semanticGuide3250: SemanticSeedGuide3250?,
        eyeHardMaskU83250: ByteArray?,
        pupilLocal3250: PointF,
        filSeedLocal3250: List<PointF>,
        roiW3250: Int,
        roiH3250: Int,
        pxPerMmSeed3250: Float,
        dumpName3250: String
    ): RadialHoleSourceResult3250 {
        val roiShort3250 = min(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val pxmm3250 = pxPerMmSeed3250.takeIf { it.isFinite() && it > 1e-3f } ?: 5f
        val filBox3250 = bboxOf3250(filSeedLocal3250)
        val filWidth3250 = filBox3250?.width() ?: roiShort3250
        val filHeight3250 = filBox3250?.height() ?: roiShort3250
        val filBandTol3250 = max(pxmm3250 * 2.0f, filWidth3250 * 0.055f)
        val looseFilBandTol3250 = max(pxmm3250 * 4.0f, filWidth3250 * 0.120f)
        val expandedFilBox3250 = filBox3250?.let { box3250 ->
            val expandX3250 = max(pxmm3250 * 8.0f, filWidth3250 * 0.18f)
            val expandY3250 = max(pxmm3250 * 6.0f, filHeight3250 * 0.16f)
            RectF(
                box3250.left - expandX3250,
                box3250.top - expandY3250,
                box3250.right + expandX3250,
                box3250.bottom + expandY3250
            )
        }
        val pupilRx3250 = max(pxmm3250 * 15f, roiW3250 * 0.17f)
        val pupilRy3250 = max(pxmm3250 * 9f, roiH3250 * 0.10f)
        val decisions3250 = ArrayList<RadialHoleSourceDecision3250>(rawPolys3250.size)
        val kept3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        var rejectedTiny3250 = 0
        var rejectedOrphan3250 = 0
        var rejectedEyeInterior3250 = 0
        var rejectedPeriocular3250 = 0
        var keptEyeglassSupport3250 = 0
        var keptBoundarySupport3250 = 0
        var keptStructural3250 = 0

        rawPolys3250.forEachIndexed { idx3250, poly3250 ->
            val pts3250 = poly3250.pointsLocal
            val box3250 = bboxOf3250(pts3250)
            val arc3250 = arcLengthPx3250(pts3250)
            val span3250 = box3250?.let { max(it.width(), it.height()) } ?: 0f
            val tiny3250 = pts3250.size < 6 || arc3250 < max(12f, roiShort3250 * 0.032f) || span3250 < max(7f, roiShort3250 * 0.020f)
            val role3250 = classifyPrePolylineRole3250(eyeLabel3250, poly3250, roiW3250, roiH3250)
            val semantic3250 = FilSeedBuilder3250.classifySeedPolylineBySemanticEyeglass3250(idx3250, poly3250, semanticGuide3250)
            val support3250 = when {
                semantic3250.boundaryFrac3250 >= 0.08f || semantic3250.bandFrac3250 >= 0.12f -> "boundary"
                semantic3250.protectFrac3250 >= 0.18f || semantic3250.eyeglassFrac3250 >= 0.08f -> "eyeglass"
                else -> preSeedEyeglassSupport3250(poly3250, semanticGuide3250) ?: "none"
            }
            val hardOverlap3250 = ratioOnMask3250(pts3250, eyeHardMaskU83250, roiW3250, roiH3250)
            val center3250 = box3250?.let { PointF(it.centerX(), it.centerY()) }
            val nearPupil3250 = center3250?.let {
                val dx3250 = (it.x - pupilLocal3250.x) / pupilRx3250
                val dy3250 = (it.y - pupilLocal3250.y) / pupilRy3250
                dx3250 * dx3250 + dy3250 * dy3250 <= 1f
            } ?: true
            val inPupilBandRatio3250 = pts3250.count { p3250 ->
                val dx3250 = (p3250.x - pupilLocal3250.x) / pupilRx3250
                val dy3250 = (p3250.y - pupilLocal3250.y) / pupilRy3250
                dx3250 * dx3250 + dy3250 * dy3250 <= 1f
            }.toFloat() / pts3250.size.coerceAtLeast(1).toFloat()
            val medianDistToFil3250 = medianDistToPolyline3250(pts3250, filSeedLocal3250)
            val nearFilBand3250 = medianDistToFil3250.isFinite() && medianDistToFil3250 <= filBandTol3250
            val outsideLooseFilBand3250 = !medianDistToFil3250.isFinite() || medianDistToFil3250 > looseFilBandTol3250
            val centerOutsideExpandedFil3250 = center3250?.let { center ->
                expandedFilBox3250?.contains(center.x, center.y) == false
            } ?: false
            val boxOutsideExpandedFil3250 = box3250?.let { box ->
                expandedFilBox3250?.let { expanded ->
                    box.right < expanded.left ||
                        box.left > expanded.right ||
                        box.bottom < expanded.top ||
                        box.top > expanded.bottom
                } ?: false
            } ?: false
            val verticalExterior3250 = box3250?.let { box ->
                box.height() > box.width() * 1.35f &&
                    (box.left <= roiW3250 * 0.06f ||
                        box.right >= roiW3250 * 0.94f ||
                        centerOutsideExpandedFil3250)
            } ?: false
            val exteriorFarFromFil3250 =
                !nearFilBand3250 &&
                    (outsideLooseFilBand3250 || centerOutsideExpandedFil3250 || boxOutsideExpandedFil3250 || verticalExterior3250)
            val structural3250 = role3250.structural3250 && role3250.sector3250 != "NOISE"
            val protectedBySupport3250 = support3250 == "boundary" || support3250 == "eyeglass"
            val eyeInterior3250 =
                (hardOverlap3250 >= 0.14f || semantic3250.interiorFrac3250 >= 0.55f) &&
                    !protectedBySupport3250 &&
                    !nearFilBand3250
            val periocular3250 =
                nearPupil3250 &&
                    inPupilBandRatio3250 >= 0.30f &&
                    !protectedBySupport3250 &&
                    !structural3250
            val orphanInterior3250 =
                nearPupil3250 &&
                    !nearFilBand3250 &&
                    !protectedBySupport3250 &&
                    !structural3250
            val keepReason3250 = when {
                protectedBySupport3250 && nearFilBand3250 -> "kept_${support3250}_support"
                structural3250 && nearFilBand3250 -> "kept_structural"
                else -> null
            }
            val rejectReason3250 = when {
                exteriorFarFromFil3250 -> "rejectedPeriocular"
                tiny3250 && !protectedBySupport3250 -> "rejectedTiny"
                eyeInterior3250 -> "rejectedEyeInterior"
                periocular3250 -> "rejectedPeriocular"
                orphanInterior3250 -> "rejectedOrphan"
                keepReason3250 == null -> "rejectedOrphan"
                else -> null
            }
            if (keepReason3250 != null && rejectReason3250 == null) {
                kept3250 += poly3250
                when {
                    support3250 == "boundary" -> keptBoundarySupport3250++
                    support3250 == "eyeglass" -> keptEyeglassSupport3250++
                    else -> keptStructural3250++
                }
                decisions3250 += RadialHoleSourceDecision3250(
                    poly3250 = poly3250,
                    kept3250 = true,
                    reason3250 = keepReason3250,
                    support3250 = support3250,
                    color3250 = when (support3250) {
                        "boundary" -> Color.rgb(0, 180, 255)
                        "eyeglass" -> Color.rgb(0, 255, 80)
                        else -> Color.rgb(255, 220, 0)
                    }
                )
            } else {
                val reason3250 = rejectReason3250 ?: "rejectedOrphan"
                when (reason3250) {
                    "rejectedTiny" -> rejectedTiny3250++
                    "rejectedEyeInterior" -> rejectedEyeInterior3250++
                    "rejectedPeriocular" -> rejectedPeriocular3250++
                    else -> rejectedOrphan3250++
                }
                decisions3250 += RadialHoleSourceDecision3250(
                    poly3250 = poly3250,
                    kept3250 = false,
                    reason3250 = reason3250,
                    support3250 = support3250,
                    color3250 = when (reason3250) {
                        "rejectedTiny" -> Color.rgb(150, 150, 150)
                        "rejectedEyeInterior" -> Color.rgb(30, 120, 255)
                        "rejectedPeriocular" -> Color.rgb(255, 130, 0)
                        else -> Color.rgb(255, 40, 40)
                    }
                )
            }
        }
        val reason3250 = if (kept3250.isNotEmpty()) "ok" else "no_radial_source_after_cleanup"
        Log.d(
            TAG,
            "RADIAL_HOLE_SOURCE3250[$eyeLabel3250] rawPolys=${rawPolys3250.size} rawPts=${rawPolys3250.sumOf { it.pointsLocal.size }} " +
                "keptPolys=${kept3250.size} keptPts=${kept3250.sumOf { it.pointsLocal.size }} " +
                "rejectedTiny=$rejectedTiny3250 rejectedOrphan=$rejectedOrphan3250 " +
                "rejectedEyeInterior=$rejectedEyeInterior3250 rejectedPeriocular=$rejectedPeriocular3250 " +
                "keptEyeglassSupport=$keptEyeglassSupport3250 keptBoundarySupport=$keptBoundarySupport3250 " +
                "keptStructural=$keptStructural3250 sourcePolicy=seed_logic_reused_not_seed_output reason=$reason3250"
        )
        dumpRadialHoleSourcePolys3250(
            ctx3250 = ctx3250,
            grayRoiU83250 = grayRoiU83250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250,
            decisions3250 = decisions3250,
            filSeedLocal3250 = filSeedLocal3250,
            pupilLocal3250 = pupilLocal3250,
            eyeLabel3250 = eyeLabel3250,
            name3250 = dumpName3250
        )
        return RadialHoleSourceResult3250(
            radialSourcePolys3250 = kept3250,
            decisions3250 = decisions3250,
            rejectedTiny3250 = rejectedTiny3250,
            rejectedOrphan3250 = rejectedOrphan3250,
            rejectedEyeInterior3250 = rejectedEyeInterior3250,
            rejectedPeriocular3250 = rejectedPeriocular3250,
            keptEyeglassSupport3250 = keptEyeglassSupport3250,
            keptBoundarySupport3250 = keptBoundarySupport3250,
            keptStructural3250 = keptStructural3250,
            reason3250 = reason3250
        )
    }

    private fun dumpRadialHoleSourcePolys3250(
        ctx3250: Context,
        grayRoiU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        decisions3250: List<RadialHoleSourceDecision3250>,
        filSeedLocal3250: List<PointF>,
        pupilLocal3250: PointF,
        eyeLabel3250: String,
        name3250: String
    ) {
        if (!DEBUG_IRIS_RADIAL_HOLE_DUMP_3250 || roiW3250 <= 0 || roiH3250 <= 0 || grayRoiU83250.size < roiW3250 * roiH3250) return
        val bmp3250 = createBitmap(roiW3250, roiH3250)
        val c3250 = Canvas(bmp3250)
        val pixels3250 = IntArray(roiW3250 * roiH3250)
        for (i3250 in pixels3250.indices) {
            val g3250 = grayRoiU83250[i3250].toInt() and 0xFF
            pixels3250[i3250] = Color.rgb(g3250, g3250, g3250)
        }
        bmp3250.setPixels(pixels3250, 0, roiW3250, 0, 0, roiW3250, roiH3250)
        val pFil3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.rgb(0, 120, 255)
            strokeWidth = 2.0f
        }
        val pPupil3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.CYAN
            strokeWidth = 2.0f
        }
        decisions3250.forEach { decision3250 ->
            val p3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = decision3250.color3250
                strokeWidth = if (decision3250.kept3250) 2.1f else 1.2f
            }
            drawPolylineLocal3250(c3250, decision3250.poly3250.pointsLocal, p3250)
        }
        drawPolylineLocal3250(c3250, filSeedLocal3250, pFil3250)
        c3250.drawCircle(pupilLocal3250.x, pupilLocal3250.y, 5f, pPupil3250)
        val pText3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
            textSize = max(12f, min(roiW3250, roiH3250) / 34f)
        }
        c3250.drawText(
            "RADIAL_HOLE_SOURCE $eyeLabel3250 kept=${decisions3250.count { it.kept3250 }}/${decisions3250.size}",
            8f,
            18f,
            pText3250
        )
        val uri3250 = EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(ctx3250, bmp3250, name3250)
        Log.d(TAG, "RADIAL_HOLE_SOURCE_DUMP3250[$eyeLabel3250] name=$name3250 uri=$uri3250")
    }

    private fun ratioOnMask3250(
        pts3250: List<PointF>,
        maskU83250: ByteArray?,
        roiW3250: Int,
        roiH3250: Int
    ): Float {
        val mask3250 = maskU83250 ?: return 0f
        if (mask3250.size < roiW3250 * roiH3250 || pts3250.isEmpty()) return 0f
        var samples3250 = 0
        var hits3250 = 0
        val step3250 = max(1, pts3250.size / 96)
        var i3250 = 0
        while (i3250 < pts3250.size) {
            val p3250 = pts3250[i3250]
            val x3250 = p3250.x.roundToInt()
            val y3250 = p3250.y.roundToInt()
            if (x3250 in 0 until roiW3250 && y3250 in 0 until roiH3250) {
                samples3250++
                if ((mask3250[y3250 * roiW3250 + x3250].toInt() and 0xFF) != 0) hits3250++
            }
            i3250 += step3250
        }
        return hits3250.toFloat() / samples3250.coerceAtLeast(1).toFloat()
    }

    private fun medianDistToPolyline3250(
        pts3250: List<PointF>,
        filPts3250: List<PointF>
    ): Float {
        if (pts3250.isEmpty() || filPts3250.isEmpty()) return Float.NaN
        val dists3250 = ArrayList<Float>()
        val step3250 = max(1, pts3250.size / 80)
        var i3250 = 0
        while (i3250 < pts3250.size) {
            var best3250 = Float.POSITIVE_INFINITY
            for (q3250 in filPts3250) {
                val d3250 = distPoints3250(pts3250[i3250], q3250)
                if (d3250 < best3250) best3250 = d3250
            }
            dists3250 += best3250
            i3250 += step3250
        }
        return medianFloat3250(dists3250)
    }

    private fun dumpSeedGuideMaskRoi3250(
        ctx3250: Context,
        mask3250: SemanticSeedGuide3250,
        hardAnatomyU83250: ByteArray?,
        edgeRoiU83250: ByteArray,
        rawPolys3250: EdgeMapPolylineDebug3250.Result3250,
        eyeLabel3250: String,
        name3250: String
    ) {
        val bmp3250 = EdgeMapPolylineDebugRenderer3250.renderToBitmap3250(
            edgeU8 = edgeRoiU83250,
            w = mask3250.w3250,
            h = mask3250.h3250,
            result = rawPolys3250,
            drawIndex = false,
            strokePx = 1.5f,
            pointRadiusPx = 0f
        ).copy(Bitmap.Config.ARGB_8888, true)
        val c3250 = Canvas(bmp3250)
        val maskBmp3250 = renderSemanticSeedGuideMask3250(mask3250, hardAnatomyU83250)
        val maskPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            alpha = 150
            isFilterBitmap = false
        }
        c3250.drawBitmap(maskBmp3250, 0f, 0f, maskPaint3250)
        val halo3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 3.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val inputPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        fun ratioAt3250(poly3250: EdgeMapPolylineDebug3250.Polyline3250, bytes3250: ByteArray?): Float {
            if (poly3250.pointsLocal.isEmpty() || bytes3250 == null || bytes3250.size < mask3250.w3250 * mask3250.h3250) return 0f
            var hit3250 = 0
            var total3250 = 0
            poly3250.pointsLocal.forEach { p3250 ->
                val x3250 = p3250.x.roundToInt()
                val y3250 = p3250.y.roundToInt()
                if (x3250 !in 0 until mask3250.w3250 || y3250 !in 0 until mask3250.h3250) return@forEach
                total3250++
                val idx3250 = y3250 * mask3250.w3250 + x3250
                if ((bytes3250[idx3250].toInt() and 0xFF) != 0) hit3250++
            }
            return if (total3250 <= 0) 0f else hit3250.toFloat() / total3250.toFloat()
        }
        fun classFor3250(
            bandRatio3250: Float,
            boundaryRatio3250: Float,
            eyeglassRatio3250: Float,
            interiorRatio3250: Float,
            hardRatio3250: Float
        ): String = when {
            hardRatio3250 >= 0.45f && boundaryRatio3250 < 0.08f && bandRatio3250 < 0.12f -> "HARD_REJECT"
            bandRatio3250 >= 0.20f -> "STRONG_BAND"
            boundaryRatio3250 >= 0.10f -> "BOUNDARY"
            interiorRatio3250 >= 0.25f || eyeglassRatio3250 >= 0.15f -> "INTERIOR_LOW_WEIGHT"
            else -> "OUTSIDE"
        }
        fun paintForClass3250(class3250: String): Paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = when (class3250) {
                    "STRONG_BAND" -> Color.rgb(0, 255, 255)
                    "BOUNDARY" -> Color.rgb(0, 255, 120)
                    "INTERIOR_LOW_WEIGHT" -> Color.rgb(80, 170, 255)
                    "HARD_REJECT" -> Color.rgb(255, 35, 35)
                    else -> Color.rgb(255, 145, 0)
                }
                style = Paint.Style.STROKE
                strokeWidth = if (class3250 == "STRONG_BAND" || class3250 == "BOUNDARY") 2.8f else 2.0f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
        rawPolys3250.polylines.forEachIndexed { idx3250, poly3250 ->
            val bandRatio3250 = ratioAt3250(poly3250, mask3250.eyeglassBandU83250)
            val boundaryRatio3250 = ratioAt3250(poly3250, mask3250.eyeglassBoundaryU83250)
            val eyeglassRatio3250 = ratioAt3250(poly3250, mask3250.eyeglassU83250)
            val interiorRatio3250 = ratioAt3250(poly3250, mask3250.eyeglassInteriorU83250)
            val hardRatio3250 = ratioAt3250(poly3250, hardAnatomyU83250)
            val class3250 = classFor3250(
                bandRatio3250 = bandRatio3250,
                boundaryRatio3250 = boundaryRatio3250,
                eyeglassRatio3250 = eyeglassRatio3250,
                interiorRatio3250 = interiorRatio3250,
                hardRatio3250 = hardRatio3250
            )
            Log.d(
                TAG,
                "SEED_GUIDE_POLY_MASK_CLASS3250[$eyeLabel3250] polyId=$idx3250 pts=${poly3250.pointsLocal.size} " +
                    "bandRatio=${fmt33250(bandRatio3250)} boundaryRatio=${fmt33250(boundaryRatio3250)} " +
                    "eyeglassRatio=${fmt33250(eyeglassRatio3250)} interiorRatio=${fmt33250(interiorRatio3250)} " +
                    "hardRatio=${fmt33250(hardRatio3250)} class=$class3250"
            )
            drawPolylineLocal3250(c3250, poly3250.pointsLocal, halo3250)
            drawPolylineLocal3250(c3250, poly3250.pointsLocal, inputPaint3250)
            drawPolylineLocal3250(c3250, poly3250.pointsLocal, paintForClass3250(class3250))
        }
        val uri3250 = EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(
            context = ctx3250,
            bitmap = bmp3250,
            name = name3250
        )
        maskBmp3250.recycle()
        Log.d(
            TAG,
            "SEED_GUIDE_MASK_ROI3250[$eyeLabel3250] ok=${mask3250.ok3250} roi=${mask3250.w3250}x${mask3250.h3250} " +
                "eyeglassNZ=${countNzU83250(mask3250.eyeglassU83250)} " +
                "protectNZ=${countNzU83250(mask3250.eyeglassProtectU83250)} " +
                "boundaryNZ=${countNzU83250(mask3250.eyeglassBoundaryU83250)} " +
                "bandNZ=${countNzU83250(mask3250.eyeglassBandU83250)} " +
                "interiorNZ=${countNzU83250(mask3250.eyeglassInteriorU83250)} " +
                "hardAnatomyNZ=${countNzU83250(hardAnatomyU83250)} " +
                "polyInput=${rawPolys3250.polylines.size} " +
                "policy=audits_band_boundary_inner_evidence_only_no_fit_change uri=$uri3250"
        )
    }

    private fun buildSemanticSeedGuides3250(
        ctx3250: Context,
        grayOdU83250: ByteArray,
        wOd3250: Int,
        hOd3250: Int,
        grayOiU83250: ByteArray,
        wOi3250: Int,
        hOi3250: Int
    ): Pair<SemanticSeedGuide3250, SemanticSeedGuide3250> {
        return try {
            BiSeNetFaceParser3250(ctx3250).use { parser3250 ->
                val od3250 = buildSemanticSeedGuideForEye3250(
                    parser3250 = parser3250,
                    eyeLabel3250 = "OD",
                    grayU83250 = grayOdU83250,
                    w3250 = wOd3250,
                    h3250 = hOd3250
                )
                val oi3250 = buildSemanticSeedGuideForEye3250(
                    parser3250 = parser3250,
                    eyeLabel3250 = "OI",
                    grayU83250 = grayOiU83250,
                    w3250 = wOi3250,
                    h3250 = hOi3250
                )
                od3250 to oi3250
            }
        } catch (t3250: Throwable) {
            Log.w(TAG, "SEED_SEMANTIC_GUIDE_BUILD_FAIL3250 reason=${t3250.javaClass.simpleName}", t3250)
            emptySemanticSeedGuide3250(wOd3250, hOd3250) to emptySemanticSeedGuide3250(wOi3250, hOi3250)
        }
    }

    private fun buildSemanticSeedGuideForEye3250(
        parser3250: BiSeNetFaceParser3250,
        eyeLabel3250: String,
        grayU83250: ByteArray,
        w3250: Int,
        h3250: Int
    ): SemanticSeedGuide3250 {
        return try {
            val parsed3250 = parser3250.parseGrayRoi3250(
                grayRoiU83250 = grayU83250,
                roiW3250 = w3250,
                roiH3250 = h3250
            )
            val masks3250 = SemanticEyeglassPrior3250.buildMasks3250(
                w3250 = w3250,
                h3250 = h3250,
                skinU83250 = parsed3250.skinU83250,
                eyeglassU83250 = parsed3250.eyeglassU83250
            )
            Log.d(
                TAG,
                "SEED_SEMANTIC_PARSE3250[$eyeLabel3250] roi=${w3250}x${h3250} " +
                    "eyeglassNZ=${countNzU83250(masks3250.eyeglassU83250)} " +
                    "skinNZ=${countNzU83250(masks3250.skinU83250)} skinGate=false source=bisenet_roi"
            )
            SemanticSeedGuide3250(
                eyeglassU83250 = masks3250.eyeglassU83250,
                eyeglassProtectU83250 = masks3250.eyeglassProtectU83250,
                eyeglassBoundaryU83250 = masks3250.eyeglassBoundaryU83250,
                eyeglassBandU83250 = masks3250.eyeglassBandU83250,
                eyeglassInteriorU83250 = masks3250.eyeglassInteriorU83250,
                w3250 = w3250,
                h3250 = h3250
            )
        } catch (t3250: Throwable) {
            Log.w(TAG, "SEED_SEMANTIC_PARSE_FAIL3250[$eyeLabel3250] reason=${t3250.javaClass.simpleName}", t3250)
            emptySemanticSeedGuide3250(w3250, h3250)
        }
    }

    private fun emptySemanticSeedGuide3250(w3250: Int, h3250: Int): SemanticSeedGuide3250 {
        val n3250 = (w3250 * h3250).coerceAtLeast(0)
        return SemanticSeedGuide3250(
            eyeglassU83250 = ByteArray(n3250),
            eyeglassProtectU83250 = ByteArray(n3250),
            eyeglassBoundaryU83250 = ByteArray(n3250),
            eyeglassBandU83250 = ByteArray(n3250),
            eyeglassInteriorU83250 = ByteArray(n3250),
            w3250 = w3250,
            h3250 = h3250
        )
    }

    private fun renderSemanticSeedGuideMask3250(
        mask3250: SemanticSeedGuide3250,
        hardAnatomyU83250: ByteArray?
    ): Bitmap {
        val w3250 = mask3250.w3250.coerceAtLeast(1)
        val h3250 = mask3250.h3250.coerceAtLeast(1)
        val n3250 = w3250 * h3250
        val pixels3250 = IntArray(n3250)
        for (i3250 in 0 until n3250) {
            val boundary3250 = u8AtLocal3250(mask3250.eyeglassBoundaryU83250, i3250)
            val band3250 = u8AtLocal3250(mask3250.eyeglassBandU83250, i3250)
            val interior3250 = u8AtLocal3250(mask3250.eyeglassInteriorU83250, i3250)
            val hard3250 =
                if (hardAnatomyU83250 != null && i3250 in hardAnatomyU83250.indices) u8AtLocal3250(hardAnatomyU83250, i3250)
                else 0
            var r3250 = 0
            var g3250 = 0
            var b3250 = 0
            if (interior3250 > 0) {
                b3250 = 255
                r3250 = max(r3250, 20)
                g3250 = max(g3250, 80)
            }
            if (band3250 > 0) {
                g3250 = 255
                b3250 = 255
            }
            if (boundary3250 > 0) {
                r3250 = 255
                g3250 = 255
                b3250 = 0
            }
            if (hard3250 > 0) {
                r3250 = 255
                g3250 = min(g3250, 60)
                b3250 = min(b3250, 60)
            }
            pixels3250[i3250] = Color.rgb(r3250.coerceIn(0, 255), g3250.coerceIn(0, 255), b3250.coerceIn(0, 255))
        }
        return Bitmap.createBitmap(pixels3250, w3250, h3250, Bitmap.Config.ARGB_8888)
    }

    private fun dumpSeedGuidedPolys3250(
        ctx3250: Context,
        edgeRoiU83250: ByteArray,
        rawPolys3250: EdgeMapPolylineDebug3250.Result3250,
        semanticGuide3250: SemanticSeedGuide3250,
        eyeLabel3250: String,
        name3250: String
    ) {
        val bmp3250 = EdgeMapPolylineDebugRenderer3250.renderToBitmap3250(
            edgeU8 = edgeRoiU83250,
            w = semanticGuide3250.w3250,
            h = semanticGuide3250.h3250,
            result = EdgeMapPolylineDebug3250.Result3250(emptyList(), semanticGuide3250.w3250, semanticGuide3250.h3250),
            drawIndex = false
        ).copy(Bitmap.Config.ARGB_8888, true)
        val c3250 = Canvas(bmp3250)
        rawPolys3250.polylines.forEachIndexed { idx3250, poly3250 ->
            val classification3250 = FilSeedBuilder3250.classifySeedPolylineBySemanticEyeglass3250(
                id3250 = idx3250,
                poly3250 = poly3250,
                semanticGuide3250 = semanticGuide3250
            )
            val p3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = when (classification3250.state3250) {
                    FilSeedBuilder3250.SeedSemanticState3250.SEMANTIC_ARO_INNER_CONFIRMED -> Color.rgb(0, 255, 90)
                    FilSeedBuilder3250.SeedSemanticState3250.SEMANTIC_ARO_OBSERVED -> Color.YELLOW
                    FilSeedBuilder3250.SeedSemanticState3250.SEMANTIC_ARO_OUTER_CONFIRMED -> Color.rgb(255, 150, 0)
                    FilSeedBuilder3250.SeedSemanticState3250.INTERIOR_REJECTED -> Color.rgb(20, 140, 255)
                    FilSeedBuilder3250.SeedSemanticState3250.OUTSIDE_REJECTED -> Color.RED
                    FilSeedBuilder3250.SeedSemanticState3250.UNKNOWN_REJECTED -> Color.rgb(150, 150, 150)
                }
                style = Paint.Style.STROKE
                strokeWidth = 2.0f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            drawPolylineLocal3250(c3250, poly3250.pointsLocal, p3250)
        }
        val uri3250 = EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(
            context = ctx3250,
            bitmap = bmp3250,
            name = name3250
        )
        Log.d(
            TAG,
            "SEED_GUIDED_POLYS3250[$eyeLabel3250] polyInput=${rawPolys3250.polylines.size} " +
                "guideOk=${semanticGuide3250.ok3250} policy=semantic_eyeglass_state_colors uri=$uri3250"
        )
    }

    private fun selectGuidedInnerSeedPolys3250(
        eyeLabel3250: String,
        rawPolys3250: EdgeMapPolylineDebug3250.Result3250,
        semanticGuide3250: SemanticSeedGuide3250
    ): EdgeMapPolylineDebug3250.Result3250 {
        var observedAro3250 = 0
        var blueInterior3250 = 0
        var blueInteriorRejected3250 = 0
        var continuitySplitPolys3250 = 0
        var continuityFragmentsBuilt3250 = 0
        var continuityFragmentsRejected3250 = 0
        val selected3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        rawPolys3250.polylines.forEachIndexed { idx3250, poly3250 ->
            val classification3250 = FilSeedBuilder3250.classifySeedPolylineBySemanticEyeglass3250(
                id3250 = idx3250,
                poly3250 = poly3250,
                semanticGuide3250 = semanticGuide3250
            )
            val structural3250 = isRimStructuralForSeed3250(poly3250, rawPolys3250.width, rawPolys3250.height)
            val usableState3250 = when (classification3250.state3250) {
                FilSeedBuilder3250.SeedSemanticState3250.SEMANTIC_ARO_OBSERVED,
                FilSeedBuilder3250.SeedSemanticState3250.SEMANTIC_ARO_INNER_CONFIRMED -> {
                    observedAro3250++
                    true
                }
                FilSeedBuilder3250.SeedSemanticState3250.INTERIOR_REJECTED -> {
                    blueInterior3250++
                    val rimLikeInterior3250 = isInteriorBlueRimLikeForSeed3250(
                        poly3250 = poly3250,
                        roiW3250 = rawPolys3250.width,
                        roiH3250 = rawPolys3250.height
                    )
                    if (!rimLikeInterior3250) blueInteriorRejected3250++
                    rimLikeInterior3250
                }
                else -> false
            }
            if (usableState3250 && structural3250) {
                val fragments3250 = splitPolylineBySeedContinuity3250(poly3250)
                if (fragments3250.size > 1) continuitySplitPolys3250++
                fragments3250.forEach { fragment3250 ->
                    if (isRimStructuralForSeed3250(fragment3250, rawPolys3250.width, rawPolys3250.height)) {
                        selected3250 += fragment3250
                        continuityFragmentsBuilt3250++
                    } else {
                        continuityFragmentsRejected3250++
                    }
                }
            }
        }
        Log.d(
            TAG,
            "SEED_GUIDED_INNER_INJECTION3250[$eyeLabel3250] rawPolys=${rawPolys3250.polylines.size} " +
                "observedAroCandidates=$observedAro3250 blueInteriorCandidates=$blueInterior3250 " +
                "blueInteriorRejectedCompact=$blueInteriorRejected3250 " +
                "continuitySplitPolys=$continuitySplitPolys3250 continuityFragmentsBuilt=$continuityFragmentsBuilt3250 " +
                "continuityFragmentsRejected=$continuityFragmentsRejected3250 maxStepPx=9.5 " +
                "injectedPolys=${selected3250.size} injectionOnly=true fallbackToAll=false " +
                "source=seed_guided_polys_observed_yellow_or_blue_structural"
        )
        return EdgeMapPolylineDebug3250.Result3250(
            polylines = selected3250,
            width = rawPolys3250.width,
            height = rawPolys3250.height
        )
    }

    private fun isInteriorBlueRimLikeForSeed3250(
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        roiW3250: Int,
        roiH3250: Int
    ): Boolean {
        val pts3250 = poly3250.pointsLocal
        if (pts3250.size < 8) return false
        val box3250 = bboxOf3250(pts3250) ?: return false
        val roiShort3250 = min(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val arc3250 = arcLengthPx3250(pts3250)
        val spanX3250 = box3250.width()
        val spanY3250 = box3250.height()
        val span3250 = max(spanX3250, spanY3250)
        val compactClosedBlob3250 =
            span3250 < max(42f, roiShort3250 * 0.12f) &&
                arc3250 < max(135f, roiShort3250 * 0.34f)
        val rimScaleArc3250 = arc3250 >= max(80f, roiShort3250 * 0.20f)
        val rimScaleSpan3250 = span3250 >= max(44f, roiShort3250 * 0.13f)
        return !compactClosedBlob3250 && rimScaleArc3250 && rimScaleSpan3250
    }

    private fun splitPolylineBySeedContinuity3250(
        poly3250: EdgeMapPolylineDebug3250.Polyline3250
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {
        val pts3250 = poly3250.pointsLocal
        if (pts3250.size < 2) return emptyList()
        val maxStepPx3250 = 9.5f
        val fragments3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        var start3250 = 0
        for (i3250 in 1 until pts3250.size) {
            val step3250 = hypot(
                pts3250[i3250].x - pts3250[i3250 - 1].x,
                pts3250[i3250].y - pts3250[i3250 - 1].y
            )
            if (step3250 > maxStepPx3250) {
                if (i3250 - start3250 >= 2) {
                    fragments3250 += buildPolylineFragment3250(poly3250, pts3250.subList(start3250, i3250))
                }
                start3250 = i3250
            }
        }
        if (pts3250.size - start3250 >= 2) {
            fragments3250 += buildPolylineFragment3250(poly3250, pts3250.subList(start3250, pts3250.size))
        }
        return fragments3250.ifEmpty { listOf(poly3250) }
    }

    private fun u8AtLocal3250(src3250: ByteArray, idx3250: Int): Int =
        if (idx3250 in src3250.indices) src3250[idx3250].toInt() and 0xFF else 0

    private fun mergeArcObservedPolys3250(
        pose3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        support3250: List<EdgeMapPolylineDebug3250.Polyline3250>
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {
        if (pose3250.isEmpty()) return support3250
        if (support3250.isEmpty()) return pose3250
        val out3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>(pose3250.size + support3250.size)
        val seen3250 = HashSet<String>()
        fun add3250(poly3250: EdgeMapPolylineDebug3250.Polyline3250) {
            val key3250 = polyHash3250(poly3250)
            if (seen3250.add(key3250)) out3250.add(poly3250)
        }
        pose3250.forEach { add3250(it) }
        support3250.forEach { add3250(it) }
        return out3250
    }

    private fun measureObservedInnerScale3250(
        side3250: String,
        nasalPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        temporalPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        hboxMm3250: Double,
        pxPerMmGuessFace3250: Float
    ): InnerScale3250 {
        val hbox3250 = hboxMm3250.toFloat()
        if (nasalPolys3250.isEmpty() || temporalPolys3250.isEmpty() || !hbox3250.isFinite() || hbox3250 <= 0f) {
            Log.d(
                TAG,
                "FIL_INNER_SCALE3250 side=$side3250 innerMaxWidthPx=null hboxMm=${fmt13250(hbox3250)} " +
                    "pxMmInner=null pxPerMmGuessFace=${fmt13250(pxPerMmGuessFace3250)} " +
                    "scaleSource=GUESS_SEARCH_ONLY reason=NO_OBSERVED_INNER_MAX_WIDTH " +
                    "nasalPolys=${nasalPolys3250.size} temporalPolys=${temporalPolys3250.size}"
            )
            return InnerScale3250(null, null, "GUESS_SEARCH_ONLY", "NO_OBSERVED_INNER_MAX_WIDTH")
        }
        val nasalRows3250 = rowMedianX3250(nasalPolys3250)
        val temporalRows3250 = rowMedianX3250(temporalPolys3250)
        var innerMax3250 = Float.NEGATIVE_INFINITY
        nasalRows3250.forEach { (y3250, xNasal3250) ->
            val xTemporal3250 = temporalRows3250[y3250] ?: return@forEach
            val width3250 = abs(xTemporal3250 - xNasal3250)
            if (width3250.isFinite() && width3250 > innerMax3250) innerMax3250 = width3250
        }
        val valid3250 = innerMax3250.isFinite() && innerMax3250 > 0f
        val pxMmInner3250 = if (valid3250) innerMax3250 / hbox3250 else Float.NaN
        val pxMmValid3250 = pxMmInner3250.isFinite() && pxMmInner3250 > 0f
        val source3250 = if (pxMmValid3250) "OBSERVED_INNER_MAX_WIDTH" else "GUESS_SEARCH_ONLY"
        val reason3250 = if (pxMmValid3250) "ok" else "NO_OBSERVED_INNER_MAX_WIDTH"
        Log.d(
            TAG,
            "FIL_INNER_SCALE3250 side=$side3250 innerMaxWidthPx=${if (valid3250) fmt13250(innerMax3250) else "null"} " +
                "hboxMm=${fmt13250(hbox3250)} pxMmInner=${if (pxMmValid3250) fmt33250(pxMmInner3250) else "null"} " +
                "pxPerMmGuessFace=${fmt13250(pxPerMmGuessFace3250)} scaleSource=$source3250 reason=$reason3250 " +
                "nasalPolys=${nasalPolys3250.size} temporalPolys=${temporalPolys3250.size} yOverlap=${nasalRows3250.keys.intersect(temporalRows3250.keys).size}"
        )
        return InnerScale3250(
            innerMaxWidthPx3250 = innerMax3250.takeIf { valid3250 },
            pxMmInner3250 = pxMmInner3250.takeIf { pxMmValid3250 },
            scaleSource3250 = source3250,
            reason3250 = reason3250
        )
    }

    private fun rowMedianX3250(polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>): Map<Int, Float> {
        val rows3250 = HashMap<Int, ArrayList<Float>>()
        polys3250.forEach { poly3250 ->
            poly3250.pointsLocal.forEach { p3250 ->
                if (p3250.x.isFinite() && p3250.y.isFinite()) {
                    rows3250.getOrPut(p3250.y.roundToInt()) { ArrayList() }.add(p3250.x)
                }
            }
        }
        return rows3250.mapValues { (_, xs3250) ->
            xs3250.sort()
            xs3250[xs3250.size / 2]
        }
    }

    private fun replantFilScale3250(
        filLocal3250: List<PointF>,
        center3250: PointF,
        oldPxMm3250: Float,
        innerScale3250: InnerScale3250
    ): List<PointF> {
        val pxMmInner3250 = innerScale3250.pxMmInner3250
        if (filLocal3250.isEmpty() || pxMmInner3250 == null || !pxMmInner3250.isFinite() || pxMmInner3250 <= 0f ||
            !oldPxMm3250.isFinite() || oldPxMm3250 <= 0f
        ) {
            return filLocal3250
        }
        val scale3250 = pxMmInner3250 / oldPxMm3250
        if (!scale3250.isFinite() || scale3250 <= 0f) return filLocal3250
        return filLocal3250.map { p3250 ->
            PointF(
                center3250.x + (p3250.x - center3250.x) * scale3250,
                center3250.y + (p3250.y - center3250.y) * scale3250
            )
        }
    }

    private fun logAgujeroContract3250(
        eyeLabel3250: String,
        observedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filPtsLocal3250: List<PointF>
    ) {
        val center3250 = rectCenter3250(bboxOf3250(filPtsLocal3250)) ?: PointF()
        val counts3250 = countArcFitInputSectors3250(observedPolys3250, center3250, eyeLabel3250)
        Log.d(
            TAG,
            "AGUJERO_CONTRACT3250[$eyeLabel3250] observedPolys=${observedPolys3250.size} " +
                "bottom=${counts3250["BOTTOM"] ?: 0} top=${counts3250["TOP"] ?: 0} " +
                "nasal=${counts3250["NASAL"] ?: 0} temporal=${counts3250["TEMPORAL"] ?: 0}"
        )
    }

    private fun logEncastreContract3250(
        eyeLabel3250: String,
        fit3250: PolyArcFilFit3250.Result3250
    ) {
        Log.d(
            TAG,
            "ENCASTRE_CONTRACT3250[$eyeLabel3250] hasFit=${fit3250.fittedFilLocal3250.size >= 2} " +
                "valid=${fit3250.accepted3250} score=${fmt33250(fit3250.score3250)} reason=${fit3250.reason3250}"
        )
    }

    private fun countArcFitInputSectors3250(
        polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        center3250: PointF,
        eyeLabel3250: String
    ): Map<String, Int> {
        val counts3250 = HashMap<String, Int>()
        polys3250.forEach { poly3250 ->
            val sector3250 = dominantArcFitInputSector3250(poly3250.pointsLocal, center3250, eyeLabel3250)
            if (sector3250 != "UNKNOWN") counts3250[sector3250] = (counts3250[sector3250] ?: 0) + 1
        }
        return counts3250
    }

    private fun dominantArcFitInputSector3250(
        points3250: List<PointF>,
        center3250: PointF,
        eyeLabel3250: String
    ): String {
        if (points3250.size < 3) return "UNKNOWN"
        val counts3250 = IntArray(4)
        val step3250 = max(1, points3250.size / 80)
        var i3250 = 0
        while (i3250 < points3250.size) {
            when (rIndexForPoint3250(points3250[i3250], center3250, eyeLabel3250) / 100) {
                0, 7 -> counts3250[0]++
                5, 6 -> counts3250[1]++
                1, 2 -> counts3250[2]++
                3, 4 -> counts3250[3]++
            }
            i3250 += step3250
        }
        val maxIdx3250 = counts3250.indices.maxByOrNull { counts3250[it] } ?: return "UNKNOWN"
        if (counts3250[maxIdx3250] <= 0) return "UNKNOWN"
        return when (maxIdx3250) {
            0 -> "NASAL"
            1 -> "BOTTOM"
            2 -> "TOP"
            3 -> "TEMPORAL"
            else -> "UNKNOWN"
        }
    }

    private fun buildObservedRimSeedBox3250(
        eyeLabel3250: String,
        rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filGeomLocal3250: List<PointF>,
        roiW3250: Int,
        roiH3250: Int,
        pxPerMmGuess3250: Float,
        filHboxMm3250: Double,
        filVboxMm3250: Double,
        pupilLocal3250: PointF? = null,
        semanticGuide3250: SemanticSeedGuide3250? = null
    ): ObservedRimSeedBox3250 {
        val seed3250 = FilSeedBuilder3250.buildObservedRimSeed3250(
            eyeLabel3250 = DnpEyeLabel3250.fromWireName3250(eyeLabel3250),
            rawPolys3250 = rawPolys3250,
            filGeomLocal3250 = filGeomLocal3250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250,
            pxPerMmGuess3250 = pxPerMmGuess3250,
            filHboxMm3250 = filHboxMm3250,
            filVboxMm3250 = filVboxMm3250,
            pupilLocal3250 = pupilLocal3250,
            semanticGuide3250 = semanticGuide3250
        )
        Log.d(
            TAG,
            "SEED_STAGE_ADAPTER3250[$eyeLabel3250] stage=seed source=${seed3250.source3250} " +
                "reason=${seed3250.reason3250} evidence=${seed3250.evidencePolys3250.size} valid=${seed3250.valid3250}"
        )
        return ObservedRimSeedBox3250(
            filLocal3250 = seed3250.filLocal3250,
            observedSeedBox3250 = seed3250.seedBox3250,
            searchWindow3250 = seed3250.searchWindow3250,
            center3250 = seed3250.center3250,
            pxPerMmSeed3250 = seed3250.pxPerMmSeed3250,
            source3250 = seed3250.source3250,
            seedEvidencePolys3250 = seed3250.evidencePolys3250,
            rimStructuralPolys3250 = seed3250.rimStructuralPolys3250,
            insideWindow3250 = seed3250.insideWindow3250,
            outsideRejected3250 = seed3250.outsideRejected3250,
            seedScaleSource3250 = seed3250.seedScaleSource3250,
            officialScaleSource3250 = seed3250.officialScaleSource3250,
            metricOfficial3250 = seed3250.metricOfficial3250,
            fitDx3250 = seed3250.fitDx3250,
            fitDy3250 = seed3250.fitDy3250,
            fitRotDeg3250 = seed3250.fitRotDeg3250,
            fitScaleDelta3250 = seed3250.fitScaleDelta3250,
            fitScore3250 = seed3250.fitScore3250,
            fitCoverage3250 = seed3250.fitCoverage3250,
            fitMedianDist3250 = seed3250.fitMedianDist3250,
            fitP90Dist3250 = seed3250.fitP90Dist3250,
            seedValid3250 = seed3250.valid3250,
            rejectReason3250 = seed3250.reason3250
        )
    }

    private fun isRimStructuralForSeed3250(
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        roiW3250: Int,
        roiH3250: Int
    ): Boolean {
        val pts3250 = poly3250.pointsLocal
        if (pts3250.size < 6) return false
        val box3250 = bboxOf3250(pts3250) ?: return false
        val arc3250 = arcLengthPx3250(pts3250)
        val roiShort3250 = min(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val span3250 = max(box3250.width(), box3250.height())
        val tiny3250 = arc3250 < max(12f, roiShort3250 * 0.035f) || span3250 < max(8f, roiShort3250 * 0.025f)
        val wholeRoiTouch3250 = (box3250.left <= 1f || box3250.right >= roiW3250 - 2f) &&
            (box3250.width() > roiW3250 * 0.70f || box3250.height() > roiH3250 * 0.70f)
        return !tiny3250 && !wholeRoiTouch3250
    }

    private fun robustBoxOf3250(points3250: List<PointF>, fallback3250: RectF): RectF {
        if (points3250.size < 6) return fallback3250
        val xs3250 = points3250.map { it.x }.sorted()
        val ys3250 = points3250.map { it.y }.sorted()
        val left3250 = percentileSorted3250(xs3250, 0.10f)
        val right3250 = percentileSorted3250(xs3250, 0.90f)
        val top3250 = percentileSorted3250(ys3250, 0.10f)
        val bottom3250 = percentileSorted3250(ys3250, 0.90f)
        return if (right3250 > left3250 && bottom3250 > top3250) {
            RectF(left3250, top3250, right3250, bottom3250)
        } else {
            fallback3250
        }
    }

    private fun percentileSorted3250(sorted3250: List<Float>, p3250: Float): Float {
        if (sorted3250.isEmpty()) return 0f
        val idx3250 = ((sorted3250.size - 1) * p3250.coerceIn(0f, 1f)).roundToInt()
            .coerceIn(0, sorted3250.size - 1)
        return sorted3250[idx3250]
    }

    private fun filterPolysToSeedSearchWindow3250(
        eyeLabel3250: String,
        rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        seed3250: ObservedRimSeedBox3250
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {
        val inside3250 = rawPolys3250.filter { poly3250 ->
            bboxOf3250(poly3250.pointsLocal)?.let { rectsIntersect3250(it, seed3250.searchWindow3250) } == true
        }
        Log.d(
            TAG,
            "SEED_SEARCH_WINDOW_FILTER3250[$eyeLabel3250] rawPolys=${rawPolys3250.size} " +
                "insideWindow=${inside3250.size} outsideRejected=${rawPolys3250.size - inside3250.size}"
        )
        return inside3250
    }

    private fun weightedMedianCandidateCoord3250(
        candidates3250: List<StructuralCandidate3250>,
        coord3250: (PointF) -> Float
    ): Float? {
        if (candidates3250.isEmpty()) return null
        val values3250 = candidates3250.mapNotNull { candidate3250 ->
            val pts3250 = candidate3250.poly3250.pointsLocal
            if (pts3250.isEmpty()) {
                null
            } else {
                medianFloat3250(pts3250.map(coord3250)) to candidate3250.arcLengthPx3250.coerceAtLeast(1f)
            }
        }.sortedBy { it.first }
        if (values3250.isEmpty()) return null
        val totalWeight3250 = values3250.sumOf { it.second.toDouble() }.toFloat().coerceAtLeast(1f)
        var acc3250 = 0f
        for ((value3250, weight3250) in values3250) {
            acc3250 += weight3250
            if (acc3250 >= totalWeight3250 * 0.5f) return value3250
        }
        return values3250.last().first
    }

    private fun fmtNullable1_3250(value3250: Float?): String {
        return value3250?.let { fmt13250(it) } ?: "nan"
    }

    private fun bottomBiasReason3250(fusedBottom3250: Int, poseBottom3250: Int, fitBottom3250: Float): String {
        return when {
            fusedBottom3250 <= 0 -> "no_bottom_observed_prefit"
            poseBottom3250 <= 0 -> "bottom_not_promoted_to_pose"
            fitBottom3250 < 0.20f -> "bottom_observed_but_not_explained"
            else -> "bottom_observed_and_explained"
        }
    }

    private fun polyListHash3250(polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>): String {
        var h3250 = 17
        polys3250.forEach { poly3250 ->
            h3250 = h3250 * 31 + poly3250.pointsLocal.size
            val step3250 = max(1, poly3250.pointsLocal.size / 8)
            var i3250 = 0
            while (i3250 < poly3250.pointsLocal.size) {
                val p3250 = poly3250.pointsLocal[i3250]
                h3250 = h3250 * 31 + p3250.x.roundToInt()
                h3250 = h3250 * 31 + p3250.y.roundToInt()
                i3250 += step3250
            }
        }
        return Integer.toHexString(h3250)
    }

    private fun polyHash3250(poly3250: EdgeMapPolylineDebug3250.Polyline3250): String {
        var h3250 = 17
        h3250 = h3250 * 31 + poly3250.pointsLocal.size
        h3250 = h3250 * 31 + poly3250.bboxLocal.x
        h3250 = h3250 * 31 + poly3250.bboxLocal.y
        h3250 = h3250 * 31 + poly3250.bboxLocal.width
        h3250 = h3250 * 31 + poly3250.bboxLocal.height
        val step3250 = max(1, poly3250.pointsLocal.size / 16)
        var i3250 = 0
        while (i3250 < poly3250.pointsLocal.size) {
            val p3250 = poly3250.pointsLocal[i3250]
            h3250 = h3250 * 31 + p3250.x.roundToInt()
            h3250 = h3250 * 31 + p3250.y.roundToInt()
            i3250 += step3250
        }
        return Integer.toHexString(h3250)
    }

    private fun rasterizePolysToEdgeU83250(
        polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        w3250: Int,
        h3250: Int
    ): ByteArray {
        val out3250 = ByteArray((w3250 * h3250).coerceAtLeast(0))
        fun put3250(x3250: Int, y3250: Int) {
            if (x3250 in 0 until w3250 && y3250 in 0 until h3250) out3250[y3250 * w3250 + x3250] = 255.toByte()
        }
        fun line3250(a3250: PointF, b3250: PointF) {
            var x03250 = a3250.x.roundToInt()
            var y03250 = a3250.y.roundToInt()
            val x13250 = b3250.x.roundToInt()
            val y13250 = b3250.y.roundToInt()
            val dx3250 = abs(x13250 - x03250)
            val sx3250 = if (x03250 < x13250) 1 else -1
            val dy3250 = -abs(y13250 - y03250)
            val sy3250 = if (y03250 < y13250) 1 else -1
            var err3250 = dx3250 + dy3250
            while (true) {
                put3250(x03250, y03250)
                if (x03250 == x13250 && y03250 == y13250) break
                val e23250 = 2 * err3250
                if (e23250 >= dy3250) {
                    err3250 += dy3250
                    x03250 += sx3250
                }
                if (e23250 <= dx3250) {
                    err3250 += dx3250
                    y03250 += sy3250
                }
            }
        }
        polys3250.forEach { poly3250 ->
            val pts3250 = poly3250.pointsLocal
            for (i3250 in 1 until pts3250.size) line3250(pts3250[i3250 - 1], pts3250[i3250])
        }
        return out3250
    }

    private data class StructuralCandidate3250(
        val idx3250: Int,
        val poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        val class3250: String,
        val sector3250: String,
        val rSector3250: Int,
        val rStart3250: Int,
        val rEnd3250: Int,
        val role3250: String,
        val rawRole3250: String,
        val arcLengthPx3250: Float,
        val spanX3250: Float,
        val spanY3250: Float,
        val continuity3250: Float,
        val gapScore3250: Float,
        val nearFilScore3250: Float,
        val innerScore3250: Float,
        val outerPenalty3250: Float,
        val corridorPenalty3250: Float,
        val radialMean3250: Float,
        val radialStd3250: Float,
        val supportScore3250: Float,
        val pose3250: Boolean,
        val supportOnly3250: Boolean,
        val reason3250: String
    )

    private data class PolyRoleMetrics3250(
        val role3250: String,
        val innerScore3250: Float,
        val outerPenalty3250: Float,
        val corridorPenalty3250: Float,
        val radialMean3250: Float,
        val radialStd3250: Float,
        val medianResidual3250: Float,
        val medianDist3250: Float
    )

    private data class RSegmentSeed3250(
        val sourcePolyId3250: Int,
        val sector3250: Int,
        val rStart3250: Int,
        val rEnd3250: Int,
        val poly3250: EdgeMapPolylineDebug3250.Polyline3250
    )

    private data class InnerOuterAuthority3250(
        val confirmedInnerIds3250: Set<Int>,
        val suspiciousInnerIds3250: Set<Int>,
        val demotedPoseIds3250: Set<Int>,
        val pairsCoherent3250: Int,
        val authorityTransferred3250: Int,
        val outerDemoted3250: Int,
        val outerSupportAfter3250: Int
    )

    private fun structuralCandidateComparator3250(pairBoostIds3250: Set<Int> = emptySet()): Comparator<StructuralCandidate3250> {
        return compareByDescending<StructuralCandidate3250> {
            it.supportScore3250.coerceIn(0f, 1f)
        }
            .thenByDescending { it.arcLengthPx3250 }
            .thenByDescending { max(it.spanX3250, it.spanY3250) }
            .thenByDescending { it.continuity3250 }
    }

    private fun isLikelyArcFitScanline3250(
        points3250: List<PointF>,
        spanX3250: Float,
        spanY3250: Float,
        roiShort3250: Float
    ): Boolean {
        if (points3250.size < 5) return false
        val arc3250 = arcLengthPx3250(points3250)
        val maxGap3250 = maxPointGap3250(points3250)
        val longFlat3250 = spanX3250 >= max(22f, roiShort3250 * 0.12f) &&
            spanY3250 <= max(2.5f, spanX3250 * 0.035f) &&
            arc3250 >= spanX3250 * 0.92f
        val regular3250 = maxGap3250 <= max(5f, roiShort3250 * 0.025f)
        return longFlat3250 && regular3250
    }

    private fun maxPointGap3250(points3250: List<PointF>): Float {
        var maxGap3250 = 0f
        for (i3250 in 1 until points3250.size) {
            maxGap3250 = max(maxGap3250, distPoints3250(points3250[i3250 - 1], points3250[i3250]))
        }
        return maxGap3250
    }

    private fun buildRSegments3250(
        eyeLabel3250: String,
        input3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        center3250: PointF
    ): List<RSegmentSeed3250> {
        val out3250 = ArrayList<RSegmentSeed3250>()
        input3250.forEachIndexed { polyIdx3250, poly3250 ->
            var currentSector3250 = -1
            var rStart3250 = -1
            var rEnd3250 = -1
            val local3250 = ArrayList<PointF>()
            val global3250 = ArrayList<PointF>()
            fun flush3250() {
                if (local3250.size >= 3 && currentSector3250 in 0..7) {
                    val box3250 = bboxOf3250(local3250)
                    out3250 += RSegmentSeed3250(
                        sourcePolyId3250 = polyIdx3250,
                        sector3250 = currentSector3250,
                        rStart3250 = rStart3250,
                        rEnd3250 = rEnd3250,
                        poly3250 = poly3250.copy(
                            pointsLocal = local3250.toList(),
                            pointsGlobal = global3250.toList(),
                            areaPx = 0.0,
                            perimeterPx = arcLengthPx3250(local3250).toDouble(),
                            bboxLocal = Rect(
                                (box3250?.left ?: 0f).roundToInt(),
                                (box3250?.top ?: 0f).roundToInt(),
                                max(1, (box3250?.width() ?: 1f).roundToInt()),
                                max(1, (box3250?.height() ?: 1f).roundToInt())
                            ),
                            pointCount = local3250.size
                        )
                    )
                }
                local3250.clear()
                global3250.clear()
                rStart3250 = -1
                rEnd3250 = -1
            }
            poly3250.pointsLocal.forEachIndexed { idx3250, p3250 ->
                val r3250 = rIndexForPoint3250(p3250, center3250, eyeLabel3250)
                val sector3250 = (r3250 / 100).coerceIn(0, 7)
                if (currentSector3250 != -1 && sector3250 != currentSector3250) flush3250()
                if (currentSector3250 != sector3250) {
                    currentSector3250 = sector3250
                    rStart3250 = r3250
                }
                rEnd3250 = r3250
                local3250 += p3250
                global3250 += poly3250.pointsGlobal.getOrElse(idx3250) { p3250 }
            }
            flush3250()
        }
        return out3250
    }

    private fun rIndexForPoint3250(p3250: PointF, center3250: PointF, eyeLabel3250: String): Int {
        val dx3250 = p3250.x - center3250.x
        val xCanon3250 = if (eyeLabel3250 == "OI") -dx3250 else dx3250
        val yCanon3250 = p3250.y - center3250.y
        var angle3250 = Math.toDegrees(atan2(yCanon3250.toDouble(), xCanon3250.toDouble())).toFloat()
        while (angle3250 < 0f) angle3250 += 360f
        while (angle3250 >= 360f) angle3250 -= 360f
        return ((angle3250 / 0.45f).roundToInt() % 800).coerceIn(0, 799)
    }

    private fun rSectorLabel3250(sector3250: Int): String {
        return when (sector3250.coerceIn(0, 7)) {
            0, 7 -> "NASAL"
            1, 2 -> "TOP"
            3, 4 -> "TEMPORAL"
            5, 6 -> "BOTTOM"
            else -> "UNKNOWN"
        }
    }

    private fun polyRoleMetricsByR3250(
        points3250: List<PointF>,
        eyeLabel3250: String,
        center3250: PointF,
        filPtsLocal3250: List<PointF>,
        roiW3250: Int,
        roiH3250: Int
    ): PolyRoleMetrics3250 {
        if (points3250.isEmpty() || filPtsLocal3250.isEmpty()) {
            return PolyRoleMetrics3250("SUPPORT_ONLY", 0f, 0f, 1f, 999f, 999f, 999f, 0f)
        }
        val seedBox3250 = bboxOf3250(filPtsLocal3250)
        val shortSide3250 = seedBox3250?.let { min(it.width(), it.height()) }?.coerceAtLeast(1f) ?: 80f
        val innerTol3250 = (shortSide3250 * 0.055f).coerceIn(3f, 10f)
        val outerTol3250 = (shortSide3250 * 0.17f).coerceIn(9f, 30f)
        val residuals3250 = ArrayList<Float>(points3250.size)
        val absResiduals3250 = ArrayList<Float>(points3250.size)
        var inner3250 = 0
        var outer3250 = 0
        for (p3250 in points3250) {
            val r3250 = rIndexForPoint3250(p3250, center3250, eyeLabel3250)
            val filIdx3250 = ((r3250 / 800f) * filPtsLocal3250.size).roundToInt().floorMod3250(filPtsLocal3250.size)
            val f3250 = filPtsLocal3250[filIdx3250]
            val residual3250 = distPoints3250(p3250, center3250) - distPoints3250(f3250, center3250)
            residuals3250 += residual3250
            absResiduals3250 += abs(residual3250)
            if (residual3250 <= innerTol3250) inner3250++ else outer3250++
        }
        val n3250 = residuals3250.size.coerceAtLeast(1).toFloat()
        val mean3250 = residuals3250.sum() / n3250
        val std3250 = sqrt(residuals3250.sumOf { ((it - mean3250) * (it - mean3250)).toDouble() }.toFloat() / n3250)
        val medianAbs3250 = medianFloat3250(absResiduals3250)
        val medianResidual3250 = medianFloat3250(residuals3250)
        val innerScore3250 = (inner3250 / n3250).coerceIn(0f, 1f)
        val outerFrac3250 = (outer3250 / n3250).coerceIn(0f, 1f)
        val outerPenalty3250 = max(outerFrac3250, (medianResidual3250 / outerTol3250.coerceAtLeast(1f)).coerceIn(0f, 1f))
        val corridorPenalty3250 = ((medianAbs3250 - outerTol3250) / outerTol3250.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val box3250 = bboxOf3250(points3250)
        val touchesRoi3250 = box3250 != null &&
            (box3250.left <= 1f || box3250.top <= 1f || box3250.right >= roiW3250 - 2f || box3250.bottom >= roiH3250 - 2f)
        val role3250 = when {
            touchesRoi3250 && medianAbs3250 > outerTol3250 -> "FRAME_OUTSIDE"
            innerScore3250 >= 0.42f && corridorPenalty3250 <= 0.70f -> "INNER_RIM"
            outerPenalty3250 >= 0.45f && corridorPenalty3250 <= 0.90f -> "OUTER_RIM"
            medianAbs3250 <= outerTol3250 * 1.35f -> "SUPPORT_ONLY"
            else -> "REJECT"
        }
        return PolyRoleMetrics3250(
            role3250 = role3250,
            innerScore3250 = innerScore3250,
            outerPenalty3250 = outerPenalty3250,
            corridorPenalty3250 = corridorPenalty3250,
            radialMean3250 = mean3250,
            radialStd3250 = std3250,
            medianResidual3250 = medianResidual3250,
            medianDist3250 = medianAbs3250
        )
    }

    private fun Int.floorMod3250(mod3250: Int): Int {
        if (mod3250 <= 0) return 0
        val r3250 = this % mod3250
        return if (r3250 < 0) r3250 + mod3250 else r3250
    }

    private fun resolveInnerOuterAuthority3250(
        eyeLabel3250: String,
        candidates3250: List<StructuralCandidate3250>,
        seedCenter3250: PointF
    ): InnerOuterAuthority3250 {
        val confirmedInner3250 = HashSet<Int>()
        val demotedOuter3250 = HashSet<Int>()
        val sectors3250 = listOf("TOP", "BOTTOM", "NASAL", "TEMPORAL", "CORNER")
        var pairsCoherent3250 = 0
        for (sector3250 in sectors3250) {
            val rimLike3250 = candidates3250
                .filter {
                    it.sector3250 == sector3250 &&
                        (it.rawRole3250 == "INNER_RIM" || it.rawRole3250 == "OUTER_RIM") &&
                        it.role3250 != "REJECT"
                }
            if (rimLike3250.size < 2) continue
            for (a3250 in rimLike3250) {
                val aCenter3250 = rectCenter3250(bboxOf3250(a3250.poly3250.pointsLocal)) ?: continue
                var best3250: StructuralCandidate3250? = null
                var bestGap3250 = Float.POSITIVE_INFINITY
                for (b3250 in rimLike3250) {
                    if (a3250.idx3250 == b3250.idx3250) continue
                    val bCenter3250 = rectCenter3250(bboxOf3250(b3250.poly3250.pointsLocal)) ?: continue
                    val gap3250 = distPoints3250(aCenter3250, bCenter3250)
                    if (gap3250 < bestGap3250) {
                        bestGap3250 = gap3250
                        best3250 = b3250
                    }
                }
                val b3250 = best3250 ?: continue
                if (a3250.idx3250 > b3250.idx3250) continue
                val coherent3250 = bestGap3250 <= max(34f, min(a3250.arcLengthPx3250, b3250.arcLengthPx3250) * 0.28f)
                val innerOuter3250 = if (coherent3250) chooseInnerOuterBySector3250(
                    sector3250 = sector3250,
                    a3250 = a3250,
                    b3250 = b3250,
                    seedCenter3250 = seedCenter3250
                ) else null
                val inner3250 = innerOuter3250?.first
                val outer3250 = innerOuter3250?.second
                if (coherent3250 && inner3250 != null && outer3250 != null) {
                    pairsCoherent3250++
                    confirmedInner3250 += inner3250.idx3250
                    demotedOuter3250 += outer3250.idx3250
                    Log.d(
                        TAG,
                        "OUTER_DEMOTED_FROM_POSE3250[$eyeLabel3250] id=${outer3250.idx3250} sector=$sector3250 " +
                            "reason=coherent_pair_outer gapPx=${fmt13250(bestGap3250)} innerId=${inner3250.idx3250} outerId=${outer3250.idx3250}"
                    )
                }
                Log.d(
                    TAG,
                    "POLY_INNER_OUTER_PAIR3250[$eyeLabel3250] sector=$sector3250 " +
                        "outerId=${outer3250?.idx3250 ?: -1} innerId=${inner3250?.idx3250 ?: -1} " +
                        "gapPx=${if (bestGap3250.isFinite()) fmt13250(bestGap3250) else "nan"} " +
                        "coherent=$coherent3250 authorityTransferredToInner=${coherent3250 && inner3250 != null && outer3250 != null} logOnly=false"
                )
            }
        }
        val rawInnerIds3250 = candidates3250
            .filter { it.rawRole3250 == "INNER_RIM" }
            .map { it.idx3250 }
            .toSet()
        val suspiciousInner3250 = rawInnerIds3250 - confirmedInner3250 - demotedOuter3250
        return InnerOuterAuthority3250(
            confirmedInnerIds3250 = confirmedInner3250,
            suspiciousInnerIds3250 = suspiciousInner3250,
            demotedPoseIds3250 = demotedOuter3250,
            pairsCoherent3250 = pairsCoherent3250,
            authorityTransferred3250 = confirmedInner3250.size,
            outerDemoted3250 = demotedOuter3250.size,
            outerSupportAfter3250 = candidates3250.count { it.rawRole3250 == "OUTER_RIM" || demotedOuter3250.contains(it.idx3250) }
        )
    }

    private fun chooseInnerOuterBySector3250(
        sector3250: String,
        a3250: StructuralCandidate3250,
        b3250: StructuralCandidate3250,
        seedCenter3250: PointF
    ): Pair<StructuralCandidate3250, StructuralCandidate3250>? {
        val aCenter3250 = rectCenter3250(bboxOf3250(a3250.poly3250.pointsLocal)) ?: return null
        val bCenter3250 = rectCenter3250(bboxOf3250(b3250.poly3250.pointsLocal)) ?: return null
        val da3250 = distPoints3250(aCenter3250, seedCenter3250)
        val db3250 = distPoints3250(bCenter3250, seedCenter3250)
        return if (da3250 <= db3250) a3250 to b3250 else b3250 to a3250
    }

    private fun distPoints3250(a3250: PointF, b3250: PointF): Float {
        val dx3250 = a3250.x - b3250.x
        val dy3250 = a3250.y - b3250.y
        return sqrt(dx3250 * dx3250 + dy3250 * dy3250)
    }

    private fun seedFilWeightStats3250(
        distances3250: List<Float>,
        points3250: List<PointF>,
        seedTop3250: Float,
        roiW3250: Int,
        roiH3250: Int,
        bandPx3250: Float = 8f,
        k3250: Float = 1.8f
    ): SeedFilWeightStats3250 {
        val n3250 = distances3250.size.coerceAtMost(points3250.size)
        if (n3250 <= 0) {
            return SeedFilWeightStats3250(
                wMean3250 = 0f,
                nearFrac83250 = 0f,
                nearFrac163250 = 0f,
                farFrac323250 = 1f,
                touchRoi3250 = false,
                hugeBox3250 = false,
                aboveSeedTop3250 = false
            )
        }
        var weightSum3250 = 0.0
        var near83250 = 0
        var near163250 = 0
        var far323250 = 0
        var aboveSeedTopCount3250 = 0
        val safeBand3250 = bandPx3250.coerceAtLeast(1e-3f)
        for (i3250 in 0 until n3250) {
            val dist3250 = distances3250[i3250].coerceAtLeast(0f)
            val d3250 = dist3250 / safeBand3250
            val log3250 = ln(1.0 + d3250.toDouble())
            weightSum3250 += 1.0 / (1.0 + k3250.toDouble() * log3250 * log3250)
            if (dist3250 <= 8f) near83250++
            if (dist3250 <= 16f) near163250++
            if (dist3250 > 32f) far323250++
            if (seedTop3250.isFinite() && points3250[i3250].y < seedTop3250) {
                aboveSeedTopCount3250++
            }
        }
        val box3250 = bboxOf3250(points3250)
        val touchRoi3250 = box3250 != null &&
            roiW3250 > 0 &&
            roiH3250 > 0 &&
            (box3250.left <= 1f ||
                box3250.top <= 1f ||
                box3250.right >= roiW3250 - 2f ||
                box3250.bottom >= roiH3250 - 2f)
        val hugeBox3250 = box3250 != null &&
            roiW3250 > 0 &&
            roiH3250 > 0 &&
            (box3250.width() > roiW3250.toFloat() * 0.70f ||
                box3250.height() > roiH3250.toFloat() * 0.70f)
        return SeedFilWeightStats3250(
            wMean3250 = (weightSum3250 / n3250.toDouble()).toFloat().coerceIn(0f, 1f),
            nearFrac83250 = (near83250.toFloat() / n3250.toFloat()).coerceIn(0f, 1f),
            nearFrac163250 = (near163250.toFloat() / n3250.toFloat()).coerceIn(0f, 1f),
            farFrac323250 = (far323250.toFloat() / n3250.toFloat()).coerceIn(0f, 1f),
            touchRoi3250 = touchRoi3250,
            hugeBox3250 = hugeBox3250,
            aboveSeedTop3250 = seedTop3250.isFinite() &&
                aboveSeedTopCount3250.toFloat() / n3250.toFloat() > 0.55f
        )
    }

    private fun gapScore3250(points3250: List<PointF>): Float {
        if (points3250.size < 3) return 1f
        val steps3250 = ArrayList<Float>(points3250.size - 1)
        for (i3250 in 1 until points3250.size) {
            steps3250 += hypot(
                points3250[i3250].x - points3250[i3250 - 1].x,
                points3250[i3250].y - points3250[i3250 - 1].y
            )
        }
        if (steps3250.isEmpty()) return 1f
        val medianStep3250 = medianFloat3250(steps3250).coerceAtLeast(1f)
        val relevantGapPx3250 = max(8f, medianStep3250 * 3.5f)
        var gapPenalty3250 = 0f
        for (step3250 in steps3250) {
            if (step3250 > relevantGapPx3250) {
                gapPenalty3250 += ((step3250 - relevantGapPx3250) / relevantGapPx3250).coerceAtMost(2f)
            }
        }
        return (1f - gapPenalty3250 / steps3250.size.toFloat()).coerceIn(0f, 1f)
    }

    private fun distancesToFil3250(
        polyPts3250: List<PointF>,
        filPtsLocal3250: List<PointF>
    ): List<Float> {
        if (polyPts3250.isEmpty() || filPtsLocal3250.isEmpty()) return emptyList()

        val maxPolySamples3250 = 64
        val maxFilSamples3250 = 96

        val polyStep3250 = max(1, polyPts3250.size / maxPolySamples3250)
        val filStep3250 = max(1, filPtsLocal3250.size / maxFilSamples3250)

        val out3250 = ArrayList<Float>(min(polyPts3250.size, maxPolySamples3250))

        var i3250 = 0
        while (i3250 < polyPts3250.size) {
            val p3250 = polyPts3250[i3250]

            var best23250 = Float.POSITIVE_INFINITY

            var j3250 = 0
            while (j3250 < filPtsLocal3250.size) {
                val f3250 = filPtsLocal3250[j3250]

                val dx3250 = p3250.x - f3250.x
                val dy3250 = p3250.y - f3250.y
                val d23250 = dx3250 * dx3250 + dy3250 * dy3250

                if (d23250 < best23250) {
                    best23250 = d23250
                }

                j3250 += filStep3250
            }

            out3250 += sqrt(best23250)

            i3250 += polyStep3250
        }

        return out3250
    }


    private fun medianFloat3250(values3250: List<Float>): Float {
        if (values3250.isEmpty()) return 999f
        val sorted3250 = values3250.sorted()
        return sorted3250[sorted3250.size / 2]
    }

    private fun percentileFloat3250(values3250: List<Float>, pct3250: Float): Float {
        if (values3250.isEmpty()) return 999f
        val sorted3250 = values3250.sorted()
        val idx3250 = ((sorted3250.size - 1) * pct3250.coerceIn(0f, 1f)).roundToInt().coerceIn(0, sorted3250.lastIndex)
        return sorted3250[idx3250]
    }

    private fun continuityRatio3250(pts3250: List<PointF>): Float {
        if (pts3250.size < 3) return 1f
        val steps3250 = mutableListOf<Float>()
        for (i in 1 until pts3250.size) {
            val dx = pts3250[i].x - pts3250[i - 1].x
            val dy = pts3250[i].y - pts3250[i - 1].y
            steps3250 += hypot(dx, dy)
        }
        val avg3250 = (steps3250.sum() / steps3250.size).coerceAtLeast(1e-3f)
        var coherent3250 = 0
        for (d3250 in steps3250) if (d3250 <= avg3250 * 2.5f) coherent3250++
        return coherent3250.toFloat() / steps3250.size.toFloat()
    }

    private fun arcLengthPx3250(pts3250: List<PointF>): Float {
        if (pts3250.size < 2) return 0f
        var sum3250 = 0f
        for (i in 1 until pts3250.size) {
            val dx = pts3250[i].x - pts3250[i - 1].x
            val dy = pts3250[i].y - pts3250[i - 1].y
            sum3250 += hypot(dx, dy)
        }
        return sum3250
    }

    private fun dumpEdgeConsumedByArcFil3250(
        ctx: Context,
        grayRoiU83250: ByteArray,
        edgeConsumedU83250: ByteArray,
        supportWeightU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        eyeLabel3250: String,
        name3250: String
    ) {
        val n3250 = roiW3250 * roiH3250
        if (roiW3250 <= 0 || roiH3250 <= 0 || grayRoiU83250.size < n3250 || edgeConsumedU83250.size < n3250 || supportWeightU83250.size < n3250) {
            Log.d(TAG, "EDGE_CONSUMED_DUMP_SKIP3250[$eyeLabel3250] reason=invalid_input")
            return
        }
        val bmp3250 = Bitmap.createBitmap(roiW3250, roiH3250, Bitmap.Config.ARGB_8888)
        val px3250 = IntArray(n3250)
        var edgeNz3250 = 0
        var highWeight3250 = 0
        var midWeight3250 = 0
        var lowWeight3250 = 0
        for (i3250 in 0 until n3250) {
            val g3250 = grayRoiU83250[i3250].toInt() and 0xFF
            px3250[i3250] = Color.argb(255, g3250, g3250, g3250)
            if ((edgeConsumedU83250[i3250].toInt() and 0xFF) != 0) {
                edgeNz3250++
                px3250[i3250] = Color.argb(255, 255, 255, 0)
                when (supportWeightU83250[i3250].toInt() and 0xFF) {
                    in 170..255 -> highWeight3250++
                    in 70..169 -> midWeight3250++
                    else -> lowWeight3250++
                }
            }
        }
        bmp3250.setPixels(px3250, 0, roiW3250, 0, 0, roiW3250, roiH3250)
        Log.d(
            TAG,
            "EDGE_CONSUMED3250[$eyeLabel3250] edgeNZ=$edgeNz3250 highWeight=$highWeight3250 midWeight=$midWeight3250 lowWeight=$lowWeight3250 name=$name3250"
        )
        EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(context = ctx, bitmap = bmp3250, name = name3250)
    }

    private fun dumpGreenPolylineSource3250(
        ctx: Context,
        grayRoiU83250: ByteArray,
        edgeForPolylineU83250: ByteArray,
        vetoMaskRoiU83250: ByteArray?,
        roiW3250: Int,
        roiH3250: Int,
        roiRectGlobal3250: android.graphics.Rect,
        fitPts3250: List<PointF>,
        eyeLabel3250: String,
        name3250: String
    ) {
        traceStage3250("debug_dumps_pre_arcfit") {
        val n3250 = roiW3250 * roiH3250
        if (roiW3250 <= 0 || roiH3250 <= 0 || grayRoiU83250.size < n3250 || edgeForPolylineU83250.size < n3250) {
            Log.d(TAG, "GREEN_POLYLINE_SOURCE_SKIP3250[$eyeLabel3250] reason=invalid_input")
            return
        }
        val bmp3250 = Bitmap.createBitmap(roiW3250, roiH3250, Bitmap.Config.ARGB_8888)
        val px3250 = IntArray(n3250)
        for (i3250 in 0 until n3250) {
            val g3250 = grayRoiU83250[i3250].toInt() and 0xFF
            px3250[i3250] = Color.argb(255, g3250, g3250, g3250)
        }
        bmp3250.setPixels(px3250, 0, roiW3250, 0, 0, roiW3250, roiH3250)
        val c3250 = Canvas(bmp3250)
        val pEdge3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.YELLOW
            style = Paint.Style.FILL
        }
        val pVeto3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(110, 255, 0, 180)
            style = Paint.Style.FILL
        }
        val pVetoBorder3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 255, 0, 180)
            style = Paint.Style.FILL
        }
        val pFit3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.RED
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        if (vetoMaskRoiU83250 != null && vetoMaskRoiU83250.size >= n3250) {
            var vetoNz3250 = 0
            var vetoBorderNz3250 = 0
            for (y3250 in 0 until roiH3250) {
                for (x3250 in 0 until roiW3250) {
                    val idx3250 = y3250 * roiW3250 + x3250
                    if ((vetoMaskRoiU83250[idx3250].toInt() and 0xFF) != 0) {
                        vetoNz3250++
                        c3250.drawPoint(x3250.toFloat(), y3250.toFloat(), pVeto3250)
                    }
                }
            }
            for (y3250 in 1 until roiH3250 - 1) {
                for (x3250 in 1 until roiW3250 - 1) {
                    val idx3250 = y3250 * roiW3250 + x3250
                    if ((vetoMaskRoiU83250[idx3250].toInt() and 0xFF) == 0) continue
                    val isBorder3250 =
                        (vetoMaskRoiU83250[idx3250 - 1].toInt() and 0xFF) == 0 ||
                            (vetoMaskRoiU83250[idx3250 + 1].toInt() and 0xFF) == 0 ||
                            (vetoMaskRoiU83250[idx3250 - roiW3250].toInt() and 0xFF) == 0 ||
                            (vetoMaskRoiU83250[idx3250 + roiW3250].toInt() and 0xFF) == 0
                    if (isBorder3250) {
                        vetoBorderNz3250++
                        c3250.drawPoint(x3250.toFloat(), y3250.toFloat(), pVetoBorder3250)
                    }
                }
            }
            Log.d(
                TAG,
                "LEGACY_DISABLED_EYE_VETO_OVERLAY3250[$eyeLabel3250] name=$name3250 vetoNZ=$vetoNz3250 " +
                    "borderNZ=$vetoBorderNz3250 roi=${roiW3250}x$roiH3250"
            )
        }
        for (y3250 in 0 until roiH3250) {
            for (x3250 in 0 until roiW3250) {
                val idx3250 = y3250 * roiW3250 + x3250
                if ((edgeForPolylineU83250[idx3250].toInt() and 0xFF) != 0) {
                    c3250.drawPoint(x3250.toFloat(), y3250.toFloat(), pEdge3250)
                }
            }
        }
        val fitLocal3250 = normalizePointsToRoiLocal3250(
            pts3250 = fitPts3250,
            roiRectGlobal3250 = roiRectGlobal3250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250
        )
        drawPolylineLocal3250(c3250, fitLocal3250, pFit3250)
        EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(context = ctx, bitmap = bmp3250, name = name3250)
        }
    }

    private fun dumpAgujeroEncastre3250(
        ctx: Context,
        grayRoiU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        roiRectGlobal3250: android.graphics.Rect,
        observedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        fitPts3250: List<PointF>,
        eyeLabel3250: String,
        name3250: String
    ) {
        val n3250 = roiW3250 * roiH3250
        if (roiW3250 <= 0 || roiH3250 <= 0 || grayRoiU83250.size < n3250) {
            DnpDebugStageDumper3250.dumpStage3250(
                label3250 = "AGUJERO_DEBUG_SKIP3250",
                eyeLabel3250 = eyeLabel3250,
                source3250 = "EyePrefit",
                reason3250 = "invalid_gray_roi",
                hasFit3250 = false,
                usesParserSeed3250 = false,
                usesFinalFit3250 = false,
                seedValidated3250 = "unknown",
                name3250 = name3250
            )
            return
        }

        val bmp3250 = Bitmap.createBitmap(roiW3250, roiH3250, Bitmap.Config.ARGB_8888)
        val px3250 = IntArray(n3250)
        for (i3250 in 0 until n3250) {
            val g3250 = grayRoiU83250[i3250].toInt() and 0xFF
            px3250[i3250] = Color.argb(255, g3250, g3250, g3250)
        }
        bmp3250.setPixels(px3250, 0, roiW3250, 0, 0, roiW3250, roiH3250)

        val c3250 = Canvas(bmp3250)
        val pHalo3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pAgujero3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 255, 0)
            style = Paint.Style.STROKE
            strokeWidth = 3f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pEncastre3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 90, 255)
            style = Paint.Style.STROKE
            strokeWidth = 3f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        val observedLocal3250 = observedPolys3250.mapNotNull { poly3250 ->
            normalizePointsToRoiLocal3250(
                pts3250 = poly3250.pointsLocal,
                roiRectGlobal3250 = roiRectGlobal3250,
                roiW3250 = roiW3250,
                roiH3250 = roiH3250
            ).takeIf { it.size >= 2 }
        }
        observedLocal3250.forEach { drawPolylineLocal3250(c3250, it, pHalo3250) }
        observedLocal3250.forEach { drawPolylineLocal3250(c3250, it, pAgujero3250) }

        val fitLocal3250 = auditPointsToRoiLocal3250(
            pts3250 = fitPts3250,
            roiRectGlobal3250 = roiRectGlobal3250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250
        ).pointsLocal3250
        if (fitLocal3250.size >= 2) {
            drawPolylineLocal3250(c3250, fitLocal3250, pHalo3250)
            drawPolylineLocal3250(c3250, fitLocal3250, pEncastre3250)
        }

        val hasFit3250 = fitLocal3250.size >= 2
        DnpDebugStageDumper3250.dumpStage3250(
            label3250 = "AGUJERO_DEBUG_DUMP3250",
            eyeLabel3250 = eyeLabel3250,
            source3250 = "EyePrefit",
            reason3250 = "render_contract",
            hasFit3250 = hasFit3250,
            usesParserSeed3250 = false,
            usesFinalFit3250 = hasFit3250,
            seedValidated3250 = "unknown",
            name3250 = name3250,
            observedPolys3250 = observedLocal3250.size,
            fitPts3250 = fitLocal3250.size
        )
        EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(context = ctx, bitmap = bmp3250, name = name3250)
    }

    private data class PreFilBoxLayer3250(
        val id3250: Int,
        val box3250: RectF,
        val evidencePts3250: Int,
        val overlapFil3250: Float,
        val widthRatio3250: Float,
        val heightRatio3250: Float,
        val centerDx3250: Float,
        val centerDy3250: Float,
        val containsEyeLandmarks3250: Boolean,
        val meanDistToFil3250: Float,
        val class3250: String,
        val score3250: Float,
        val reason3250: String
    )

    private fun dumpPreFilBoxLayers3250(
        ctx3250: Context,
        grayRoiU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        seedGuidedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filSeedLocal3250: List<PointF>,
        eyeLandmarksLocal3250: List<PointF>,
        eyeLabel3250: String,
        name3250: String
    ) {
        val n3250 = roiW3250 * roiH3250
        if (roiW3250 <= 0 || roiH3250 <= 0 || grayRoiU83250.size < n3250) {
            Log.d(TAG, "PRE_FIL_BOX_LAYERS3250[$eyeLabel3250] boxes=0 chosenFilBox=null reason=invalid_gray_roi")
            return
        }
        val filBox3250 = bboxOf3250(filSeedLocal3250)
        if (filBox3250 == null || filBox3250.width() <= 1f || filBox3250.height() <= 1f) {
            Log.d(TAG, "PRE_FIL_BOX_LAYERS3250[$eyeLabel3250] boxes=0 chosenFilBox=null reason=invalid_fil_seed_bbox")
            return
        }
        val edgeU83250 = rasterizePolysToEdgeU83250(seedGuidedPolys3250, roiW3250, roiH3250)
        val componentBoxes3250 = connectedEvidenceBoxes3250(edgeU83250, roiW3250, roiH3250)
        val filSamples3250 = downsamplePoints3250(filSeedLocal3250, 180)
        val boxes3250 = componentBoxes3250.mapIndexed { idx3250, comp3250 ->
            classifyPreFilBox3250(
                id3250 = idx3250,
                box3250 = comp3250.first,
                evidencePts3250 = comp3250.second,
                samplePts3250 = comp3250.third,
                filBox3250 = filBox3250,
                filSamples3250 = filSamples3250,
                eyeLandmarksLocal3250 = eyeLandmarksLocal3250
            )
        }
        val chosen3250 = boxes3250
            .filter { it.class3250 == "FIL_COMPATIBLE_FRONT_RIM" }
            .maxByOrNull { it.score3250 }
        val chosenId3250 = chosen3250?.id3250?.toString() ?: "null"
        val chosenReason3250 = chosen3250?.reason3250 ?: "no_fil_compatible_front_rim"

        val bmp3250 = bitmapFromGray3250(grayRoiU83250, roiW3250, roiH3250)
        val c3250 = Canvas(bmp3250)
        val pFil3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
        }
        val pChosen3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 255, 120)
            style = Paint.Style.STROKE
            strokeWidth = 4.2f
        }
        val pText3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
            textSize = 14f
        }
        c3250.drawRect(filBox3250, pFil3250)
        boxes3250.forEach { box3250 ->
            val p3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = when (box3250.class3250) {
                    "INTERNAL_EYE_OR_LENS_NOISE" -> Color.rgb(30, 130, 255)
                    "FIL_COMPATIBLE_FRONT_RIM" -> Color.rgb(0, 255, 90)
                    "OUTER_FRAME_OR_TEMPLE" -> Color.rgb(255, 40, 40)
                    else -> Color.YELLOW
                }
                style = Paint.Style.STROKE
                strokeWidth = if (box3250.id3250.toString() == chosenId3250) 3.8f else 2.2f
            }
            c3250.drawRect(box3250.box3250, p3250)
            c3250.drawText(
                "${box3250.id3250}:${box3250.class3250.take(3)}",
                box3250.box3250.left.coerceIn(2f, roiW3250 - 40f),
                (box3250.box3250.top - 3f).coerceIn(12f, roiH3250 - 4f),
                pText3250
            )
        }
        chosen3250?.let { c3250.drawRect(it.box3250, pChosen3250) }
        eyeLandmarksLocal3250
            .filter { it.x.isFinite() && it.y.isFinite() }
            .forEach { c3250.drawCircle(it.x, it.y, 4f, pFil3250) }
        EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(ctx3250, bmp3250, name3250)

        if (boxes3250.isEmpty()) {
            Log.d(
                TAG,
                "PRE_FIL_BOX_LAYERS3250[$eyeLabel3250] boxes=0 chosenFilBox=null reason=no_connected_seed_guided_evidence"
            )
        } else {
            boxes3250.forEach { b3250 ->
                Log.d(
                    TAG,
                    "PRE_FIL_BOX_LAYERS3250[$eyeLabel3250] boxes=${boxes3250.size}, " +
                        "boxId=${b3250.id3250}, class=${b3250.class3250}, " +
                        "xMin=${fmt13250(b3250.box3250.left)},xMax=${fmt13250(b3250.box3250.right)}," +
                        "yMin=${fmt13250(b3250.box3250.top)},yMax=${fmt13250(b3250.box3250.bottom)}," +
                        "w=${fmt13250(b3250.box3250.width())},h=${fmt13250(b3250.box3250.height())}, " +
                        "widthRatio=${fmt33250(b3250.widthRatio3250)},heightRatio=${fmt33250(b3250.heightRatio3250)}," +
                        "centerDx=${fmt13250(b3250.centerDx3250)},centerDy=${fmt13250(b3250.centerDy3250)}, " +
                        "overlapFil=${fmt33250(b3250.overlapFil3250)},containsEyeLandmarks=${b3250.containsEyeLandmarks3250}, " +
                        "meanDistToFil=${fmt13250(b3250.meanDistToFil3250)},chosenFilBox=$chosenId3250,reason=$chosenReason3250"
                )
            }
        }
    }

    private fun connectedEvidenceBoxes3250(
        edgeU83250: ByteArray,
        w3250: Int,
        h3250: Int
    ): List<Triple<RectF, Int, List<PointF>>> {
        val visited3250 = BooleanArray(edgeU83250.size)
        val out3250 = ArrayList<Triple<RectF, Int, List<PointF>>>()
        val q3250 = java.util.ArrayDeque<Int>()
        for (idxStart3250 in edgeU83250.indices) {
            if (visited3250[idxStart3250] || (edgeU83250[idxStart3250].toInt() and 0xFF) == 0) continue
            visited3250[idxStart3250] = true
            q3250.clear()
            q3250.add(idxStart3250)
            var minX3250 = Int.MAX_VALUE
            var maxX3250 = Int.MIN_VALUE
            var minY3250 = Int.MAX_VALUE
            var maxY3250 = Int.MIN_VALUE
            var count3250 = 0
            val samples3250 = ArrayList<PointF>()
            while (!q3250.isEmpty()) {
                val idx3250 = q3250.removeFirst()
                val x3250 = idx3250 % w3250
                val y3250 = idx3250 / w3250
                minX3250 = min(minX3250, x3250)
                maxX3250 = max(maxX3250, x3250)
                minY3250 = min(minY3250, y3250)
                maxY3250 = max(maxY3250, y3250)
                count3250++
                if (samples3250.size < 500 && count3250 % 2 == 0) samples3250 += PointF(x3250.toFloat(), y3250.toFloat())
                for (dy3250 in -1..1) {
                    for (dx3250 in -1..1) {
                        if (dx3250 == 0 && dy3250 == 0) continue
                        val nx3250 = x3250 + dx3250
                        val ny3250 = y3250 + dy3250
                        if (nx3250 !in 0 until w3250 || ny3250 !in 0 until h3250) continue
                        val nIdx3250 = ny3250 * w3250 + nx3250
                        if (visited3250[nIdx3250] || (edgeU83250[nIdx3250].toInt() and 0xFF) == 0) continue
                        visited3250[nIdx3250] = true
                        q3250.add(nIdx3250)
                    }
                }
            }
            if (count3250 >= 6) {
                out3250 += Triple(
                    RectF(minX3250.toFloat(), minY3250.toFloat(), maxX3250 + 1f, maxY3250 + 1f),
                    count3250,
                    samples3250
                )
            }
        }
        return out3250.sortedByDescending { it.second }.take(24)
    }

    private fun classifyPreFilBox3250(
        id3250: Int,
        box3250: RectF,
        evidencePts3250: Int,
        samplePts3250: List<PointF>,
        filBox3250: RectF,
        filSamples3250: List<PointF>,
        eyeLandmarksLocal3250: List<PointF>
    ): PreFilBoxLayer3250 {
        val filW3250 = filBox3250.width().coerceAtLeast(1f)
        val filH3250 = filBox3250.height().coerceAtLeast(1f)
        val widthRatio3250 = box3250.width() / filW3250
        val heightRatio3250 = box3250.height() / filH3250
        val centerDx3250 = box3250.centerX() - filBox3250.centerX()
        val centerDy3250 = box3250.centerY() - filBox3250.centerY()
        val overlap3250 = rectOverlapOverFil3250(box3250, filBox3250)
        val containsLandmark3250 = eyeLandmarksLocal3250.any {
            it.x.isFinite() && it.y.isFinite() && box3250.contains(it.x, it.y)
        }
        val meanDist3250 = meanDistanceToFil3250(samplePts3250, filSamples3250)
        val internal3250 =
            containsLandmark3250 ||
                (widthRatio3250 < 0.42f && heightRatio3250 < 0.42f && overlap3250 > 0.05f) ||
                (abs(centerDx3250) < filW3250 * 0.18f && abs(centerDy3250) < filH3250 * 0.18f && widthRatio3250 < 0.58f)
        val outer3250 =
            widthRatio3250 > 1.30f ||
                heightRatio3250 > 1.35f ||
                box3250.left < filBox3250.left - filW3250 * 0.22f ||
                box3250.right > filBox3250.right + filW3250 * 0.22f ||
                box3250.top < filBox3250.top - filH3250 * 0.22f ||
                box3250.bottom > filBox3250.bottom + filH3250 * 0.22f
        val geomScore3250 =
            overlap3250 * 2.2f -
                abs(widthRatio3250 - 1f) * 0.9f -
                abs(heightRatio3250 - 1f) * 0.55f -
                (abs(centerDx3250) / filW3250).coerceIn(0f, 2f) * 0.70f -
                (abs(centerDy3250) / filH3250).coerceIn(0f, 2f) * 0.45f -
                (meanDist3250 / max(filW3250, filH3250)).coerceIn(0f, 1f) * 0.35f
        val compatible3250 =
            !internal3250 &&
                !outer3250 &&
                widthRatio3250 in 0.68f..1.22f &&
                heightRatio3250 in 0.35f..1.22f &&
                abs(centerDx3250) <= filW3250 * 0.28f &&
                abs(centerDy3250) <= filH3250 * 0.30f &&
                overlap3250 >= 0.18f
        val class3250 = when {
            internal3250 -> "INTERNAL_EYE_OR_LENS_NOISE"
            compatible3250 -> "FIL_COMPATIBLE_FRONT_RIM"
            outer3250 -> "OUTER_FRAME_OR_TEMPLE"
            else -> "AMBIGUOUS"
        }
        val reason3250 = when (class3250) {
            "INTERNAL_EYE_OR_LENS_NOISE" -> if (containsLandmark3250) "contains_eye_landmark" else "small_internal_box"
            "FIL_COMPATIBLE_FRONT_RIM" -> "best_geometry_against_fil_expected"
            "OUTER_FRAME_OR_TEMPLE" -> "exceeds_expected_fil_bbox_or_lateral_continuation"
            else -> "debug_low_confidence_box"
        }
        return PreFilBoxLayer3250(
            id3250 = id3250,
            box3250 = box3250,
            evidencePts3250 = evidencePts3250,
            overlapFil3250 = overlap3250,
            widthRatio3250 = widthRatio3250,
            heightRatio3250 = heightRatio3250,
            centerDx3250 = centerDx3250,
            centerDy3250 = centerDy3250,
            containsEyeLandmarks3250 = containsLandmark3250,
            meanDistToFil3250 = meanDist3250,
            class3250 = class3250,
            score3250 = geomScore3250,
            reason3250 = reason3250
        )
    }

    private fun rectOverlapOverFil3250(a3250: RectF, fil3250: RectF): Float {
        val left3250 = max(a3250.left, fil3250.left)
        val top3250 = max(a3250.top, fil3250.top)
        val right3250 = min(a3250.right, fil3250.right)
        val bottom3250 = min(a3250.bottom, fil3250.bottom)
        val area3250 = max(0f, right3250 - left3250) * max(0f, bottom3250 - top3250)
        return area3250 / (fil3250.width() * fil3250.height()).coerceAtLeast(1f)
    }

    private fun meanDistanceToFil3250(points3250: List<PointF>, filSamples3250: List<PointF>): Float {
        if (points3250.isEmpty() || filSamples3250.isEmpty()) return 999f
        val sampled3250 = downsamplePoints3250(points3250, 160)
        var sum3250 = 0f
        sampled3250.forEach { p3250 ->
            var best3250 = Float.POSITIVE_INFINITY
            filSamples3250.forEach { q3250 ->
                val d3250 = distPoints3250(p3250, q3250)
                if (d3250 < best3250) best3250 = d3250
            }
            sum3250 += best3250
        }
        return sum3250 / sampled3250.size.coerceAtLeast(1).toFloat()
    }

    private data class RawFilteredToSeedAblation3250(
        val usedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val strongPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val lowWeightPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val outsideKeptPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val hardRejectedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>
    )

    private enum class HoleEvidenceClass3250 {
        STRONG,
        LOW,
        TEMPLE,
        EYE,
        HARD
    }

    private data class HoleEvidenceAblation3250(
        val strongPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val lowWeightPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val rejectedTemplePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val rejectedEyePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val rejectedHardPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>
    ) {
        val holePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>
            get() = strongPolys3250 + lowWeightPolys3250
    }

    private data class HoleTopesScore3250(
        val nasalContact3250: Float,
        val temporalContact3250: Float,
        val bottomContact3250: Float,
        val topContact3250: Float,
        val sectorDominance3250: Float,
        val wallCrossPenalty3250: Float,
        val anatomyPenalty3250: Float,
        val tangentAgreement3250: Float,
        val scalePenalty3250: Float,
        val topesScore3250: Float,
        val reason3250: String
    )

    private data class PrincipalInnerXContract3250(
        val authority3250: Boolean,
        val reason3250: String
    )

    private data class FrontFilCorridor3250(
        val box3250: RectF,
        val bandStrongPx3250: Float,
        val bandLoosePx3250: Float,
        val xMarginPx3250: Float,
        val yMarginPx3250: Float,
        val filSamples3250: List<PointF>
    )

    private data class CorridorPointEval3250(
        val insideBbox3250: Boolean,
        val distToFil3250: Float,
        val tangentOk3250: Boolean,
        val failReason3250: String?
    )

    private data class CorridorSplitResult3250(
        val kept3250: EdgeMapPolylineDebug3250.Polyline3250?,
        val rejected3250: EdgeMapPolylineDebug3250.Polyline3250?,
        val cutIndex3250: Int,
        val reason3250: String?
    )

    private fun validatePrincipalInnerXContract3250(
        eyeLabel3250: String,
        principalPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filSeedLocal3250: List<PointF>
    ): PrincipalInnerXContract3250 {
        val filBox3250 = bboxOf3250(filSeedLocal3250)
        val principalPts3250 = principalPolys3250.flatMap { it.pointsLocal }
        val principalBox3250 = bboxOf3250(principalPts3250)
        val expectedLeftX3250 = filBox3250?.left ?: Float.NaN
        val expectedRightX3250 = filBox3250?.right ?: Float.NaN
        val expectedWidthPx3250 = filBox3250?.width() ?: Float.NaN
        val principalMinX3250 = principalBox3250?.left ?: Float.NaN
        val principalMaxX3250 = principalBox3250?.right ?: Float.NaN
        val principalWidthPx3250 = principalBox3250?.width() ?: Float.NaN
        val leftErrPx3250 =
            if (principalMinX3250.isFinite() && expectedLeftX3250.isFinite()) abs(principalMinX3250 - expectedLeftX3250) else Float.NaN
        val rightErrPx3250 =
            if (principalMaxX3250.isFinite() && expectedRightX3250.isFinite()) abs(principalMaxX3250 - expectedRightX3250) else Float.NaN
        val widthRatio3250 =
            if (principalWidthPx3250.isFinite() && expectedWidthPx3250.isFinite() && expectedWidthPx3250 > 1f) {
                principalWidthPx3250 / expectedWidthPx3250
            } else {
                Float.NaN
            }
        val edgeTolerancePx3250 =
            if (expectedWidthPx3250.isFinite()) max(12f, expectedWidthPx3250 * 0.10f) else Float.NaN
        val widthOk3250 = widthRatio3250.isFinite() && widthRatio3250 in 0.90f..1.10f
        val leftOk3250 = leftErrPx3250.isFinite() && edgeTolerancePx3250.isFinite() && leftErrPx3250 <= edgeTolerancePx3250
        val rightOk3250 = rightErrPx3250.isFinite() && edgeTolerancePx3250.isFinite() && rightErrPx3250 <= edgeTolerancePx3250
        val authority3250 = widthOk3250 && leftOk3250 && rightOk3250
        val reason3250 = when {
            principalPts3250.isEmpty() -> "no_principal_inner_points"
            filBox3250 == null || !expectedWidthPx3250.isFinite() -> "no_fil_seed_expected_x"
            !widthOk3250 -> "principal_width_outside_fil_ratio"
            !leftOk3250 || !rightOk3250 -> "principal_edges_outside_fil_tolerance"
            else -> "ok"
        }
        Log.d(
            TAG,
            "PRINCIPAL_INNER_X_CONTRACT3250[$eyeLabel3250] " +
                "expectedLeftX=${fmt13250(expectedLeftX3250)} expectedRightX=${fmt13250(expectedRightX3250)} " +
                "expectedWidthPx=${fmt13250(expectedWidthPx3250)} principalMinX=${fmt13250(principalMinX3250)} " +
                "principalMaxX=${fmt13250(principalMaxX3250)} principalWidthPx=${fmt13250(principalWidthPx3250)} " +
                "leftErrPx=${fmt13250(leftErrPx3250)} rightErrPx=${fmt13250(rightErrPx3250)} " +
                "widthRatio=${fmt33250(widthRatio3250)} authority=$authority3250 reason=$reason3250"
        )
        return PrincipalInnerXContract3250(authority3250, reason3250)
    }

    private fun buildHoleEvidenceAblation3250(
        eyeLabel3250: String,
        rawEdgePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filSeedLocal3250: List<PointF>,
        eyeLandmarksLocal3250: List<PointF>,
        roiW3250: Int,
        roiH3250: Int
    ): HoleEvidenceAblation3250 {
        val inputPts3250 = rawEdgePolys3250.sumOf { it.pointsLocal.size }
        val filBox3250 = bboxOf3250(filSeedLocal3250)
        if (filBox3250 == null || filBox3250.width() <= 1f || filBox3250.height() <= 1f || filSeedLocal3250.size < 4) {
            val hard3250 = rawEdgePolys3250
            Log.d(
                TAG,
                "HOLE_EVIDENCE3250[$eyeLabel3250] source=edge_map_raw inputPolys=${rawEdgePolys3250.size},inputPts=$inputPts3250," +
                    "strongPolys=0,strongPts=0,lowPolys=0,lowPts=0," +
                    "rejectedTemple=0,rejectedEye=0,rejectedHard=${hard3250.size},retentionPct=0.000 reason=invalid_fil_seed"
            )
            return HoleEvidenceAblation3250(emptyList(), emptyList(), emptyList(), emptyList(), hard3250)
        }

        val expectedWidthPx3250 = filBox3250.width().coerceAtLeast(1f)
        val expectedHeightPx3250 = filBox3250.height().coerceAtLeast(1f)
        val corridor3250 = FrontFilCorridor3250(
            box3250 = filBox3250,
            bandStrongPx3250 = max(8f, 0.035f * expectedWidthPx3250),
            bandLoosePx3250 = max(18f, 0.080f * expectedWidthPx3250),
            xMarginPx3250 = max(18f, 0.075f * expectedWidthPx3250),
            yMarginPx3250 = max(18f, 0.075f * expectedHeightPx3250),
            filSamples3250 = downsamplePoints3250(filSeedLocal3250, 180)
        )
        val strong3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        val low3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        val temple3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        val eye3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        val hard3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()

        fun addFragment3250(
            cls3250: HoleEvidenceClass3250?,
            pts3250: List<PointF>
        ) {
            if (cls3250 == null || pts3250.size < 4) return
            val poly3250 = buildPolylineFromLocalPoints3250(pts3250) ?: return
            when (cls3250) {
                HoleEvidenceClass3250.STRONG -> strong3250 += poly3250
                HoleEvidenceClass3250.LOW -> low3250 += poly3250
                HoleEvidenceClass3250.TEMPLE -> temple3250 += poly3250
                HoleEvidenceClass3250.EYE -> eye3250 += poly3250
                HoleEvidenceClass3250.HARD -> hard3250 += poly3250
            }
        }

        rawEdgePolys3250.forEach { poly3250 ->
            var currentClass3250: HoleEvidenceClass3250? = null
            val currentPts3250 = ArrayList<PointF>()
            poly3250.pointsLocal.forEachIndexed { idx3250, point3250 ->
                val cls3250 = classifyHoleEvidencePoint3250(
                    pts3250 = poly3250.pointsLocal,
                    idx3250 = idx3250,
                    point3250 = point3250,
                    corridor3250 = corridor3250,
                    filSeedLocal3250 = filSeedLocal3250,
                    eyeLandmarksLocal3250 = eyeLandmarksLocal3250
                )
                if (currentClass3250 != cls3250) {
                    addFragment3250(currentClass3250, currentPts3250)
                    currentPts3250.clear()
                    currentClass3250 = cls3250
                }
                currentPts3250 += point3250
            }
            addFragment3250(currentClass3250, currentPts3250)
        }

        val strongPts3250 = strong3250.sumOf { it.pointsLocal.size }
        val lowPts3250 = low3250.sumOf { it.pointsLocal.size }
        val retention3250 =
            if (inputPts3250 > 0) (strongPts3250 + lowPts3250).toFloat() / inputPts3250.toFloat() else 0f
        Log.d(
            TAG,
            "HOLE_EVIDENCE3250[$eyeLabel3250] source=edge_map_raw inputPolys=${rawEdgePolys3250.size},inputPts=$inputPts3250," +
                "strongPolys=${strong3250.size},strongPts=$strongPts3250,lowPolys=${low3250.size},lowPts=$lowPts3250," +
                "rejectedTemple=${temple3250.size},rejectedEye=${eye3250.size},rejectedHard=${hard3250.size}," +
                "retentionPct=${fmt33250(retention3250)}"
        )
        return HoleEvidenceAblation3250(strong3250, low3250, temple3250, eye3250, hard3250)
    }

    private fun classifyHoleEvidencePoint3250(
        pts3250: List<PointF>,
        idx3250: Int,
        point3250: PointF,
        corridor3250: FrontFilCorridor3250,
        filSeedLocal3250: List<PointF>,
        eyeLandmarksLocal3250: List<PointF>
    ): HoleEvidenceClass3250 {
        val eval3250 = evalFrontFilCorridorPoint3250(
            pts3250 = pts3250,
            idx3250 = idx3250,
            corridor3250 = corridor3250,
            filSeedLocal3250 = filSeedLocal3250
        )
        if (isClearlyEyeInternal3250(point3250, eval3250.distToFil3250, corridor3250, eyeLandmarksLocal3250)) {
            return HoleEvidenceClass3250.EYE
        }
        if (!eval3250.insideBbox3250 || eval3250.failReason3250 == "bbox_exit") {
            return HoleEvidenceClass3250.TEMPLE
        }
        if (eval3250.distToFil3250 <= corridor3250.bandStrongPx3250 && eval3250.tangentOk3250) {
            return HoleEvidenceClass3250.STRONG
        }
        if (eval3250.distToFil3250 <= corridor3250.bandLoosePx3250) {
            return HoleEvidenceClass3250.LOW
        }
        return HoleEvidenceClass3250.HARD
    }

    private fun isClearlyEyeInternal3250(
        point3250: PointF,
        distToFil3250: Float,
        corridor3250: FrontFilCorridor3250,
        eyeLandmarksLocal3250: List<PointF>
    ): Boolean {
        val filW3250 = corridor3250.box3250.width().coerceAtLeast(1f)
        val filH3250 = corridor3250.box3250.height().coerceAtLeast(1f)
        val rx3250 = max(18f, filW3250 * 0.11f)
        val ry3250 = max(16f, filH3250 * 0.13f)
        return distToFil3250 > corridor3250.bandStrongPx3250 &&
            eyeLandmarksLocal3250.any { landmark3250 ->
                landmark3250.x.isFinite() &&
                    landmark3250.y.isFinite() &&
                    run {
                        val dx3250 = (point3250.x - landmark3250.x) / rx3250
                        val dy3250 = (point3250.y - landmark3250.y) / ry3250
                        dx3250 * dx3250 + dy3250 * dy3250 <= 1f
                    }
            }
    }

    private fun dumpHoleEvidenceFit3250(
        ctx3250: Context,
        grayRoiU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        holePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filPreLocal3250: List<PointF>,
        filPostLocal3250: List<PointF>,
        eyeLabel3250: String,
        name3250: String
    ) {
        val n3250 = roiW3250 * roiH3250
        if (roiW3250 <= 0 || roiH3250 <= 0 || grayRoiU83250.size < n3250) {
            Log.d(TAG, "HOLE_EVIDENCE_FIT_DUMP_SKIP3250[$eyeLabel3250] reason=invalid_gray_roi")
            return
        }
        val bmp3250 = bitmapFromGray3250(grayRoiU83250, roiW3250, roiH3250)
        val c3250 = Canvas(bmp3250)
        fun stroke3250(color3250: Int, width3250: Float): Paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = color3250
                style = Paint.Style.STROKE
                strokeWidth = width3250
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
        val pHole3250 = stroke3250(Color.rgb(0, 255, 90), 3.0f)
        val pPreFil3250 = stroke3250(Color.rgb(20, 120, 255), 2.6f)
        val pPostFil3250 = stroke3250(Color.rgb(255, 35, 35), 3.0f)
        holePolys3250.forEach { drawPolylineLocal3250(c3250, it.pointsLocal, pHole3250) }
        drawPolylineLocal3250(c3250, filPreLocal3250, pPreFil3250)
        drawPolylineLocal3250(c3250, filPostLocal3250, pPostFil3250)
        val uri3250 = EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(
            context = ctx3250,
            bitmap = bmp3250,
            name = name3250
        )
        Log.d(
            TAG,
            "HOLE_EVIDENCE_FIT_DUMP3250[$eyeLabel3250] holePolys=${holePolys3250.size} " +
                "holePts=${holePolys3250.sumOf { it.pointsLocal.size }} preFilPts=${filPreLocal3250.size} " +
                "postFilPts=${filPostLocal3250.size} colors=hole_green_pre_blue_post_red uri=$uri3250 name=$name3250"
        )
    }

    private fun logConnectivityLoss3250(
        eyeLabel3250: String,
        sourcePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        holePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        currentPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>
    ) {
        val sourcePts3250 = sourcePolys3250.sumOf { it.pointsLocal.size }
        val holePts3250 = holePolys3250.sumOf { it.pointsLocal.size }
        val currentPts3250 = currentPolys3250.sumOf { it.pointsLocal.size }
        val lostCompatiblePts3250 = countPtsNotSupportedByPolys3250(holePolys3250, currentPolys3250, radiusPx3250 = 1.5f)
        val lostCompatiblePct3250 =
            if (holePts3250 > 0) lostCompatiblePts3250.toFloat() / holePts3250.toFloat() else 0f
        Log.d(
            TAG,
            "CONNECTIVITY_LOSS3250[$eyeLabel3250] " +
                "source=edge_map_raw,sourcePolys=${sourcePolys3250.size},sourcePts=$sourcePts3250," +
                "holePolys=${holePolys3250.size},holePts=$holePts3250," +
                "currentPolys=${currentPolys3250.size},currentPts=$currentPts3250," +
                "lostCompatiblePts=$lostCompatiblePts3250,lostCompatiblePct=${fmt33250(lostCompatiblePct3250)}"
        )
    }

    private fun countPtsNotSupportedByPolys3250(
        sourcePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        supportPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        radiusPx3250: Float
    ): Int {
        val supportPts3250 = supportPolys3250.flatMap { it.pointsLocal }
        if (sourcePolys3250.isEmpty()) return 0
        if (supportPts3250.isEmpty()) return sourcePolys3250.sumOf { it.pointsLocal.size }
        fun key3250(x3250: Int, y3250: Int): Long =
            (x3250.toLong() shl 32) xor (y3250.toLong() and 0xffffffffL)
        val radius3250 = ceil(radiusPx3250).toInt().coerceAtLeast(1)
        val covered3250 = HashSet<Long>(supportPts3250.size * (radius3250 * 2 + 1))
        supportPts3250.forEach { p3250 ->
            val x3250 = p3250.x.roundToInt()
            val y3250 = p3250.y.roundToInt()
            for (dy3250 in -radius3250..radius3250) {
                for (dx3250 in -radius3250..radius3250) {
                    if (dx3250 * dx3250 + dy3250 * dy3250 <= radius3250 * radius3250) {
                        covered3250 += key3250(x3250 + dx3250, y3250 + dy3250)
                    }
                }
            }
        }
        var lost3250 = 0
        sourcePolys3250.forEach { poly3250 ->
            poly3250.pointsLocal.forEach { p3250 ->
                if (key3250(p3250.x.roundToInt(), p3250.y.roundToInt()) !in covered3250) lost3250++
            }
        }
        return lost3250
    }

    private fun buildRawFilteredToSeedAblation3250(
        eyeLabel3250: String,
        rawFilteredPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        semanticGuide3250: SemanticSeedGuide3250,
        hardAnatomyU83250: ByteArray?,
        filSeedLocal3250: List<PointF>,
        roiW3250: Int,
        roiH3250: Int,
        oldFitEvidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>
    ): RawFilteredToSeedAblation3250 {
        val strong3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        val low3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        val outsideKept3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        val hardRejected3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        val filBox3250 = bboxOf3250(filSeedLocal3250)
        val expectedWidthPx3250 = filBox3250?.width()?.coerceAtLeast(1f) ?: 1f
        val expectedHeightPx3250 = filBox3250?.height()?.coerceAtLeast(1f) ?: 1f
        val corridor3250 = FrontFilCorridor3250(
            box3250 = filBox3250 ?: RectF(0f, 0f, roiW3250.toFloat(), roiH3250.toFloat()),
            bandStrongPx3250 = max(8f, 0.035f * expectedWidthPx3250),
            bandLoosePx3250 = max(18f, 0.080f * expectedWidthPx3250),
            xMarginPx3250 = max(18f, 0.075f * expectedWidthPx3250),
            yMarginPx3250 = max(18f, 0.075f * expectedHeightPx3250),
            filSamples3250 = downsamplePoints3250(filSeedLocal3250, 180)
        )
        var splitAtCorridorExit3250 = 0
        var rejectedOutsideFrame3250 = 0
        var rejectedFarFromFil3250 = 0
        rawFilteredPolys3250.forEachIndexed { idx3250, poly3250 ->
            val split3250 = splitPolylineAtFilCorridorExit3250(
                eyeLabel3250 = eyeLabel3250,
                polyId3250 = idx3250,
                poly3250 = poly3250,
                corridor3250 = corridor3250,
                filSeedLocal3250 = filSeedLocal3250
            )
            val keptPoly3250 = split3250.kept3250
            val rejectedPoly3250 = split3250.rejected3250
            if (rejectedPoly3250 != null) {
                splitAtCorridorExit3250++
                if (split3250.reason3250 == "left_fil_corridor") rejectedFarFromFil3250++ else rejectedOutsideFrame3250++
                outsideKept3250 += rejectedPoly3250
            }
            if (keptPoly3250 == null) {
                val eval3250 = polyCorridorStats3250(poly3250, corridor3250, filSeedLocal3250)
                if (eval3250.first > corridor3250.bandLoosePx3250) rejectedFarFromFil3250++ else rejectedOutsideFrame3250++
                outsideKept3250 += poly3250
                return@forEachIndexed
            }
            val semantic3250 = FilSeedBuilder3250.classifySeedPolylineBySemanticEyeglass3250(
                id3250 = idx3250,
                poly3250 = keptPoly3250,
                semanticGuide3250 = semanticGuide3250
            )
            val hardRatio3250 = polyMaskRatio3250(keptPoly3250, hardAnatomyU83250, roiW3250, roiH3250)
            val hardReject3250 =
                hardRatio3250 >= 0.45f && semantic3250.boundaryFrac3250 < 0.08f && semantic3250.bandFrac3250 < 0.12f
            val stats3250 = polyCorridorStats3250(keptPoly3250, corridor3250, filSeedLocal3250)
            val minDistToFil3250 = stats3250.first
            val insideRatio3250 = stats3250.second
            val strongGeometry3250 = minDistToFil3250 <= corridor3250.bandStrongPx3250 && insideRatio3250 >= 0.82f
            val looseGeometry3250 = minDistToFil3250 <= corridor3250.bandLoosePx3250 && insideRatio3250 >= 0.70f
            val strongBand3250 =
                strongGeometry3250 && (semantic3250.bandFrac3250 >= 0.20f || semantic3250.boundaryFrac3250 >= 0.10f)
            val doubtfulInsideMask3250 =
                looseGeometry3250 &&
                    (semantic3250.protectFrac3250 >= 0.10f ||
                        semantic3250.eyeglassFrac3250 >= 0.05f ||
                        semantic3250.bandFrac3250 >= 0.05f ||
                        semantic3250.boundaryFrac3250 >= 0.04f)
            when {
                hardReject3250 -> hardRejected3250 += keptPoly3250
                strongBand3250 -> strong3250 += keptPoly3250
                looseGeometry3250 || doubtfulInsideMask3250 -> low3250 += keptPoly3250
                minDistToFil3250 > corridor3250.bandLoosePx3250 -> {
                    rejectedFarFromFil3250++
                    outsideKept3250 += keptPoly3250
                }
                else -> {
                    rejectedOutsideFrame3250++
                    outsideKept3250 += keptPoly3250
                }
            }
        }
        val used3250 = strong3250 + low3250
        Log.d(
            TAG,
            "FRONT_FIL_CORRIDOR3250[$eyeLabel3250] inputPolys=${rawFilteredPolys3250.size} " +
                "keptStrong=${strong3250.size} keptLowWeight=${low3250.size} splitAtCorridorExit=$splitAtCorridorExit3250 " +
                "rejectedOutsideFrame=$rejectedOutsideFrame3250 rejectedFarFromFil=$rejectedFarFromFil3250 " +
                "bandStrongPx=${fmt13250(corridor3250.bandStrongPx3250)} bandLoosePx=${fmt13250(corridor3250.bandLoosePx3250)} " +
                "xMarginPx=${fmt13250(corridor3250.xMarginPx3250)} yMarginPx=${fmt13250(corridor3250.yMarginPx3250)}"
        )
        Log.d(
            TAG,
            "RAW_FILTERED_TO_SEED3250[$eyeLabel3250] enabled=$USE_RAW_FILTERED_TO_SEED_3250 " +
                "rawFilteredPolys=${rawFilteredPolys3250.size} rawFilteredPts=${rawFilteredPolys3250.sumOf { it.pointsLocal.size }} " +
                "usedPolys=${used3250.size} usedPts=${used3250.sumOf { it.pointsLocal.size }} " +
                "strongPolys=${strong3250.size} lowWeightPolys=${low3250.size} outsideKeptPolys=0 outsideFramePolys=${outsideKept3250.size} " +
                "hardRejectedPolys=${hardRejected3250.size} oldFitEvidencePolys=${oldFitEvidencePolys3250.size} " +
                "oldFitEvidencePts=${oldFitEvidencePolys3250.sumOf { it.pointsLocal.size }}"
        )
        return RawFilteredToSeedAblation3250(
            usedPolys3250 = used3250,
            strongPolys3250 = strong3250,
            lowWeightPolys3250 = low3250,
            outsideKeptPolys3250 = outsideKept3250,
            hardRejectedPolys3250 = hardRejected3250
        )
    }

    private fun splitPolylineAtFilCorridorExit3250(
        eyeLabel3250: String,
        polyId3250: Int,
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        corridor3250: FrontFilCorridor3250,
        filSeedLocal3250: List<PointF>
    ): CorridorSplitResult3250 {
        val pts3250 = poly3250.pointsLocal
        if (pts3250.size < 4) return CorridorSplitResult3250(null, poly3250, 0, "left_fil_corridor")
        val consecutiveExitRequired3250 = 5
        var consecutiveExit3250 = 0
        var firstReason3250: String? = null
        for (i3250 in pts3250.indices) {
            val eval3250 = evalFrontFilCorridorPoint3250(
                pts3250 = pts3250,
                idx3250 = i3250,
                corridor3250 = corridor3250,
                filSeedLocal3250 = filSeedLocal3250
            )
            if (eval3250.failReason3250 != null) {
                if (consecutiveExit3250 == 0) firstReason3250 = eval3250.failReason3250
                consecutiveExit3250++
            } else {
                consecutiveExit3250 = 0
                firstReason3250 = null
            }
            if (consecutiveExit3250 >= consecutiveExitRequired3250) {
                val cutIndex3250 = (i3250 - consecutiveExitRequired3250 + 1).coerceAtLeast(0)
                val keptPts3250 = pts3250.take(cutIndex3250)
                val rejectedPts3250 = pts3250.drop(cutIndex3250)
                val kept3250 = buildPolylineFromLocalPoints3250(keptPts3250)
                val rejected3250 = buildPolylineFromLocalPoints3250(rejectedPts3250)
                Log.d(
                    TAG,
                    "POLY_SPLIT_FIL_EXIT3250[$eyeLabel3250] polyId=$polyId3250 cutIndex=$cutIndex3250 " +
                        "reason=${firstReason3250 ?: "left_fil_corridor"} keptPts=${keptPts3250.size} rejectedPts=${rejectedPts3250.size}"
                )
                return CorridorSplitResult3250(
                    kept3250 = kept3250,
                    rejected3250 = rejected3250 ?: poly3250,
                    cutIndex3250 = cutIndex3250,
                    reason3250 = firstReason3250 ?: "left_fil_corridor"
                )
            }
        }
        val stats3250 = polyCorridorStats3250(poly3250, corridor3250, filSeedLocal3250)
        return if (stats3250.first <= corridor3250.bandLoosePx3250 && stats3250.second >= 0.55f) {
            CorridorSplitResult3250(poly3250, null, -1, null)
        } else {
            val reason3250 = if (stats3250.first > corridor3250.bandLoosePx3250) "left_fil_corridor" else "bbox_exit"
            CorridorSplitResult3250(null, poly3250, 0, reason3250)
        }
    }

    private fun evalFrontFilCorridorPoint3250(
        pts3250: List<PointF>,
        idx3250: Int,
        corridor3250: FrontFilCorridor3250,
        filSeedLocal3250: List<PointF>
    ): CorridorPointEval3250 {
        val p3250 = pts3250[idx3250]
        val expandedLeft3250 = corridor3250.box3250.left - corridor3250.xMarginPx3250
        val expandedRight3250 = corridor3250.box3250.right + corridor3250.xMarginPx3250
        val expandedTop3250 = corridor3250.box3250.top - corridor3250.yMarginPx3250
        val expandedBottom3250 = corridor3250.box3250.bottom + corridor3250.yMarginPx3250
        val insideBbox3250 =
            p3250.x in expandedLeft3250..expandedRight3250 &&
                p3250.y in expandedTop3250..expandedBottom3250
        val distToFil3250 = minDistanceToPolylinePoints3250(listOf(p3250), corridor3250.filSamples3250)
        val tangentDiff3250 = tangentDiffToFil3250(pts3250, idx3250, filSeedLocal3250)
        val tangentOk3250 = !tangentDiff3250.isFinite() || tangentDiff3250 <= 62f || distToFil3250 <= corridor3250.bandStrongPx3250
        val failReason3250 = when {
            !insideBbox3250 -> "bbox_exit"
            distToFil3250 > corridor3250.bandLoosePx3250 -> "left_fil_corridor"
            !tangentOk3250 -> "tangent_exit"
            else -> null
        }
        return CorridorPointEval3250(
            insideBbox3250 = insideBbox3250,
            distToFil3250 = distToFil3250,
            tangentOk3250 = tangentOk3250,
            failReason3250 = failReason3250
        )
    }

    private fun tangentDiffToFil3250(
        pts3250: List<PointF>,
        idx3250: Int,
        filSeedLocal3250: List<PointF>
    ): Float {
        if (pts3250.size < 3 || filSeedLocal3250.size < 3) return Float.NaN
        val i03250 = (idx3250 - 1).coerceAtLeast(0)
        val i13250 = (idx3250 + 1).coerceAtMost(pts3250.lastIndex)
        if (i03250 == i13250) return Float.NaN
        val localAngle3250 = atan2(
            pts3250[i13250].y - pts3250[i03250].y,
            pts3250[i13250].x - pts3250[i03250].x
        )
        val p3250 = pts3250[idx3250]
        var bestIdx3250 = 0
        var bestD3250 = Float.POSITIVE_INFINITY
        filSeedLocal3250.forEachIndexed { idxFil3250, q3250 ->
            val d3250 = distPoints3250(p3250, q3250)
            if (d3250 < bestD3250) {
                bestD3250 = d3250
                bestIdx3250 = idxFil3250
            }
        }
        val f03250 = (bestIdx3250 - 1).coerceAtLeast(0)
        val f13250 = (bestIdx3250 + 1).coerceAtMost(filSeedLocal3250.lastIndex)
        if (f03250 == f13250) return Float.NaN
        val filAngle3250 = atan2(
            filSeedLocal3250[f13250].y - filSeedLocal3250[f03250].y,
            filSeedLocal3250[f13250].x - filSeedLocal3250[f03250].x
        )
        return angleDiffDeg3250(localAngle3250, filAngle3250)
    }

    private fun polyCorridorStats3250(
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        corridor3250: FrontFilCorridor3250,
        filSeedLocal3250: List<PointF>
    ): Pair<Float, Float> {
        if (poly3250.pointsLocal.isEmpty()) return Float.POSITIVE_INFINITY to 0f
        val sampled3250 = downsamplePoints3250(poly3250.pointsLocal, 96)
        var minDist3250 = Float.POSITIVE_INFINITY
        var inside3250 = 0
        sampled3250.forEachIndexed { idx3250, _ ->
            val eval3250 = evalFrontFilCorridorPoint3250(
                pts3250 = sampled3250,
                idx3250 = idx3250,
                corridor3250 = corridor3250,
                filSeedLocal3250 = filSeedLocal3250
            )
            if (eval3250.distToFil3250 < minDist3250) minDist3250 = eval3250.distToFil3250
            if (eval3250.insideBbox3250 && eval3250.distToFil3250 <= corridor3250.bandLoosePx3250) inside3250++
        }
        return minDist3250 to inside3250.toFloat() / sampled3250.size.coerceAtLeast(1).toFloat()
    }

    private fun buildPolylineFromLocalPoints3250(points3250: List<PointF>): EdgeMapPolylineDebug3250.Polyline3250? {
        if (points3250.size < 4) return null
        val localPts3250 = points3250.map { PointF(it.x, it.y) }
        val box3250 = bboxOf3250(localPts3250) ?: return null
        val left3250 = floorToInt3250(box3250.left)
        val top3250 = floorToInt3250(box3250.top)
        val right3250 = ceilToInt3250(box3250.right)
        val bottom3250 = ceilToInt3250(box3250.bottom)
        return EdgeMapPolylineDebug3250.Polyline3250(
            pointsLocal = localPts3250,
            pointsGlobal = localPts3250.map { PointF(it.x, it.y) },
            areaPx = 0.0,
            perimeterPx = arcLengthPx3250(localPts3250).toDouble(),
            bboxLocal = Rect(
                left3250,
                top3250,
                (right3250 - left3250).coerceAtLeast(1),
                (bottom3250 - top3250).coerceAtLeast(1)
            ),
            pointCount = points3250.size
        )
    }

    private fun floorToInt3250(v3250: Float): Int =
        kotlin.math.floor(v3250.toDouble()).toInt()

    private fun ceilToInt3250(v3250: Float): Int =
        kotlin.math.ceil(v3250.toDouble()).toInt()

    private fun polyMaskRatio3250(
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        maskU83250: ByteArray?,
        roiW3250: Int,
        roiH3250: Int
    ): Float {
        if (maskU83250 == null || maskU83250.size < roiW3250 * roiH3250 || poly3250.pointsLocal.isEmpty()) return 0f
        var hit3250 = 0
        var total3250 = 0
        poly3250.pointsLocal.forEach { p3250 ->
            val x3250 = p3250.x.roundToInt()
            val y3250 = p3250.y.roundToInt()
            if (x3250 !in 0 until roiW3250 || y3250 !in 0 until roiH3250) return@forEach
            total3250++
            if ((maskU83250[y3250 * roiW3250 + x3250].toInt() and 0xFF) != 0) hit3250++
        }
        return if (total3250 <= 0) 0f else hit3250.toFloat() / total3250.toFloat()
    }

    private fun minDistanceToPolylinePoints3250(points3250: List<PointF>, target3250: List<PointF>): Float {
        if (points3250.isEmpty() || target3250.isEmpty()) return Float.POSITIVE_INFINITY
        val sampled3250 = downsamplePoints3250(points3250, 80)
        var best3250 = Float.POSITIVE_INFINITY
        sampled3250.forEach { p3250 ->
            target3250.forEach { q3250 ->
                val d3250 = distPoints3250(p3250, q3250)
                if (d3250 < best3250) best3250 = d3250
            }
        }
        return best3250
    }

    private fun logRawToSeedCompare3250(
        eyeLabel3250: String,
        current3250: GreenToFilFitResult3250,
        raw3250: GreenToFilFitResult3250
    ): String {
        val currentScore3250 =
            current3250.greenToFilCoverage3250 * 100f - current3250.medianGreenToFilDist3250 - current3250.p90GreenToFilDist3250 * 0.20f
        val rawScore3250 =
            raw3250.greenToFilCoverage3250 * 100f - raw3250.medianGreenToFilDist3250 - raw3250.p90GreenToFilDist3250 * 0.20f
        val rawWins3250 = rawScore3250 > currentScore3250 + 2f
        val winner3250 = if (rawWins3250) "raw" else "current"
        val reason3250 = when {
            rawWins3250 && raw3250.greenToFilCoverage3250 > current3250.greenToFilCoverage3250 -> "raw_better_coverage_score"
            rawWins3250 -> "raw_better_distance_score"
            else -> "current_equal_or_better_score"
        }
        Log.d(
            TAG,
            "RAW_TO_SEED_COMPARE3250[$eyeLabel3250] currentCoverage=${fmt33250(current3250.greenToFilCoverage3250)} " +
                "rawCoverage=${fmt33250(raw3250.greenToFilCoverage3250)} currentMedian=${fmt13250(current3250.medianGreenToFilDist3250)} " +
                "rawMedian=${fmt13250(raw3250.medianGreenToFilDist3250)} currentP90=${fmt13250(current3250.p90GreenToFilDist3250)} " +
                "rawP90=${fmt13250(raw3250.p90GreenToFilDist3250)} currentDx=${fmt13250(current3250.dx3250)} " +
                "rawDx=${fmt13250(raw3250.dx3250)} currentDy=${fmt13250(current3250.dy3250)} rawDy=${fmt13250(raw3250.dy3250)} " +
                "currentRot=${fmt13250(current3250.rotDeg3250)} rawRot=${fmt13250(raw3250.rotDeg3250)} " +
                "winner=$winner3250 reason=$reason3250"
        )
        return winner3250
    }

    private fun logGreenToFilCompare3250(
        eyeLabel3250: String,
        current3250: GreenToFilFitResult3250,
        hole3250: GreenToFilFitResult3250
    ) {
        val currentScore3250 =
            current3250.greenToFilCoverage3250 * 100f -
                current3250.medianGreenToFilDist3250 -
                current3250.p90GreenToFilDist3250 * 0.20f
        val holeScore3250 =
            hole3250.greenToFilCoverage3250 * 100f -
                hole3250.medianGreenToFilDist3250 -
                hole3250.p90GreenToFilDist3250 * 0.20f
        val winner3250 = when {
            holeScore3250 > currentScore3250 + 2f -> "hole"
            currentScore3250 > holeScore3250 + 2f -> "current"
            else -> "tie"
        }
        val reason3250 = when {
            winner3250 == "hole" && hole3250.greenToFilCoverage3250 > current3250.greenToFilCoverage3250 + 0.01f -> "hole_better_coverage"
            winner3250 == "hole" && hole3250.medianGreenToFilDist3250 < current3250.medianGreenToFilDist3250 - 0.5f -> "hole_lower_median"
            winner3250 == "hole" -> "hole_better_score"
            winner3250 == "current" && current3250.greenToFilCoverage3250 > hole3250.greenToFilCoverage3250 + 0.01f -> "current_better_coverage"
            winner3250 == "current" && current3250.medianGreenToFilDist3250 < hole3250.medianGreenToFilDist3250 - 0.5f -> "current_lower_median"
            winner3250 == "current" -> "current_better_score"
            else -> "scores_within_tolerance"
        }
        Log.d(
            TAG,
            "LEGACY_GREEN_CURRENT_HOLE_COMPARE_DISABLED3250[$eyeLabel3250] " +
                "currentCoverage=${fmt33250(current3250.greenToFilCoverage3250)},currentMedian=${fmt13250(current3250.medianGreenToFilDist3250)}," +
                "currentP90=${fmt13250(current3250.p90GreenToFilDist3250)},currentValid=${current3250.valid3250}," +
                "holeCoverage=${fmt33250(hole3250.greenToFilCoverage3250)},holeMedian=${fmt13250(hole3250.medianGreenToFilDist3250)}," +
                "holeP90=${fmt13250(hole3250.p90GreenToFilDist3250)},holeValid=${hole3250.valid3250}," +
                "winner=$winner3250,reason=$reason3250"
        )
    }

    private fun logHoleTopesCompare3250(
        eyeLabel3250: String,
        currentPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        currentFit3250: GreenToFilFitResult3250,
        holePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        holeFit3250: GreenToFilFitResult3250,
        anatomyHardU83250: ByteArray?,
        anatomySoftU83250: ByteArray?,
        roiW3250: Int,
        roiH3250: Int
    ) {
        val currentTopes3250 = scoreHoleTopes3250(
            eyeLabel3250 = eyeLabel3250,
            evidencePolys3250 = currentPolys3250,
            filPoseLocal3250 = currentFit3250.ptsLocal3250,
            poseScale3250 = currentFit3250.scale3250,
            anatomyHardU83250 = anatomyHardU83250,
            anatomySoftU83250 = anatomySoftU83250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250
        )
        val holeTopes3250 = scoreHoleTopes3250(
            eyeLabel3250 = eyeLabel3250,
            evidencePolys3250 = holePolys3250,
            filPoseLocal3250 = holeFit3250.ptsLocal3250,
            poseScale3250 = holeFit3250.scale3250,
            anatomyHardU83250 = anatomyHardU83250,
            anatomySoftU83250 = anatomySoftU83250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250
        )
        val winner3250 = when {
            holeTopes3250.topesScore3250 > currentTopes3250.topesScore3250 + 0.04f -> "hole"
            currentTopes3250.topesScore3250 > holeTopes3250.topesScore3250 + 0.04f -> "current"
            else -> "tie"
        }
        val reason3250 = when {
            winner3250 == "hole" && holeTopes3250.wallCrossPenalty3250 < currentTopes3250.wallCrossPenalty3250 - 0.05f -> "hole_blocks_false_pose_with_lower_wall_cross"
            winner3250 == "hole" && holeTopes3250.sectorDominance3250 < currentTopes3250.sectorDominance3250 - 0.08f -> "hole_better_sector_distribution"
            winner3250 == "hole" -> "hole_better_physical_constraints"
            winner3250 == "current" && currentTopes3250.wallCrossPenalty3250 < holeTopes3250.wallCrossPenalty3250 - 0.05f -> "current_lower_wall_cross"
            winner3250 == "current" && currentTopes3250.anatomyPenalty3250 < holeTopes3250.anatomyPenalty3250 - 0.05f -> "current_less_anatomy_dominated"
            winner3250 == "current" -> "current_better_physical_constraints"
            else -> "physical_constraints_tie"
        }
        Log.d(
            TAG,
            "LEGACY_HOLE_TOPES_COMPARE_DISABLED3250[$eyeLabel3250] " +
                "currentNasal=${fmt33250(currentTopes3250.nasalContact3250)},currentTemporal=${fmt33250(currentTopes3250.temporalContact3250)}," +
                "currentBottom=${fmt33250(currentTopes3250.bottomContact3250)},currentTop=${fmt33250(currentTopes3250.topContact3250)}," +
                "currentSectorDominance=${fmt33250(currentTopes3250.sectorDominance3250)},currentWallCrossPenalty=${fmt33250(currentTopes3250.wallCrossPenalty3250)}," +
                "currentAnatomyPenalty=${fmt33250(currentTopes3250.anatomyPenalty3250)},currentTangentAgreement=${fmt33250(currentTopes3250.tangentAgreement3250)}," +
                "currentScalePenalty=${fmt33250(currentTopes3250.scalePenalty3250)},currentTopesScore=${fmt33250(currentTopes3250.topesScore3250)}," +
                "currentReason=${currentTopes3250.reason3250}," +
                "holeNasal=${fmt33250(holeTopes3250.nasalContact3250)},holeTemporal=${fmt33250(holeTopes3250.temporalContact3250)}," +
                "holeBottom=${fmt33250(holeTopes3250.bottomContact3250)},holeTop=${fmt33250(holeTopes3250.topContact3250)}," +
                "holeSectorDominance=${fmt33250(holeTopes3250.sectorDominance3250)},holeWallCrossPenalty=${fmt33250(holeTopes3250.wallCrossPenalty3250)}," +
                "holeAnatomyPenalty=${fmt33250(holeTopes3250.anatomyPenalty3250)},holeTangentAgreement=${fmt33250(holeTopes3250.tangentAgreement3250)}," +
                "holeScalePenalty=${fmt33250(holeTopes3250.scalePenalty3250)},holeTopesScore=${fmt33250(holeTopes3250.topesScore3250)}," +
                "holeReason=${holeTopes3250.reason3250},winnerByPhysicalConstraint=$winner3250,reason=$reason3250"
        )
    }

    private fun scoreHoleTopes3250(
        eyeLabel3250: String,
        evidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filPoseLocal3250: List<PointF>,
        poseScale3250: Float,
        anatomyHardU83250: ByteArray?,
        anatomySoftU83250: ByteArray?,
        roiW3250: Int,
        roiH3250: Int
    ): HoleTopesScore3250 {
        val filBox3250 = bboxOf3250(filPoseLocal3250)
        if (evidencePolys3250.isEmpty() || filPoseLocal3250.size < 8 || filBox3250 == null) {
            return HoleTopesScore3250(0f, 0f, 0f, 0f, 1f, 1f, 0f, 0f, scalePenalty3250(poseScale3250), -1f, "insufficient_evidence_or_fil")
        }
        val center3250 = PointF(filBox3250.centerX(), filBox3250.centerY())
        val contactTol3250 = max(8f, filBox3250.width() * 0.025f)
        val crossTol3250 = max(4f, filBox3250.width() * 0.012f)
        val sectorContacts3250 = mutableMapOf("NASAL" to 0, "TEMPORAL" to 0, "BOTTOM" to 0, "TOP" to 0)
        val sectorTotals3250 = mutableMapOf("NASAL" to 0, "TEMPORAL" to 0, "BOTTOM" to 0, "TOP" to 0)
        var contactCount3250 = 0
        var tangentGood3250 = 0
        var wallCrossCount3250 = 0
        var anatomyContact3250 = 0
        var usedPts3250 = 0
        evidencePolys3250.forEach { poly3250 ->
            val pts3250 = poly3250.pointsLocal
            pts3250.forEachIndexed { idx3250, p3250 ->
                if (!p3250.x.isFinite() || !p3250.y.isFinite()) return@forEachIndexed
                val sector3250 = topesSector3250(p3250, filBox3250, eyeLabel3250)
                sectorTotals3250[sector3250] = (sectorTotals3250[sector3250] ?: 0) + 1
                usedPts3250++
                val residual3250 = radialResidualToFil3250(p3250, center3250, filPoseLocal3250)
                if (residual3250 < -crossTol3250) wallCrossCount3250++
                val close3250 = abs(residual3250) <= contactTol3250
                if (close3250) {
                    contactCount3250++
                    sectorContacts3250[sector3250] = (sectorContacts3250[sector3250] ?: 0) + 1
                    val tangentDiff3250 = tangentDiffToFil3250(pts3250, idx3250, filPoseLocal3250)
                    if (!tangentDiff3250.isFinite() || tangentDiff3250 <= 45f) tangentGood3250++
                    if (maskHitTopes3250(p3250, anatomyHardU83250, roiW3250, roiH3250) ||
                        maskHitTopes3250(p3250, anatomySoftU83250, roiW3250, roiH3250)
                    ) {
                        anatomyContact3250++
                    }
                }
            }
        }
        val denomContacts3250 = contactCount3250.coerceAtLeast(1).toFloat()
        val nasal3250 = ((sectorContacts3250["NASAL"] ?: 0).toFloat() / denomContacts3250).coerceIn(0f, 1f)
        val temporal3250 = ((sectorContacts3250["TEMPORAL"] ?: 0).toFloat() / denomContacts3250).coerceIn(0f, 1f)
        val bottom3250 = ((sectorContacts3250["BOTTOM"] ?: 0).toFloat() / denomContacts3250).coerceIn(0f, 1f)
        val top3250 = ((sectorContacts3250["TOP"] ?: 0).toFloat() / denomContacts3250).coerceIn(0f, 1f)
        val sideBottomPresence3250 =
            listOf(nasal3250, temporal3250, bottom3250).count { it >= 0.08f }.toFloat() / 3f
        val dominance3250 =
            if (contactCount3250 > 0) (sectorContacts3250.values.maxOrNull() ?: 0).toFloat() / contactCount3250.toFloat() else 1f
        val wallCrossPenalty3250 = if (usedPts3250 > 0) (wallCrossCount3250.toFloat() / usedPts3250.toFloat()).coerceIn(0f, 1f) else 1f
        val anatomyPenalty3250 = if (contactCount3250 > 0) (anatomyContact3250.toFloat() / contactCount3250.toFloat()).coerceIn(0f, 1f) else 0f
        val tangentAgreement3250 = (tangentGood3250.toFloat() / denomContacts3250).coerceIn(0f, 1f)
        val scalePenalty3250 = scalePenalty3250(poseScale3250)
        val topDominancePenalty3250 = if (top3250 > 0.45f && sideBottomPresence3250 < 0.67f) (top3250 - 0.45f) * 0.80f else 0f
        val score3250 =
            sideBottomPresence3250 * 1.45f +
                tangentAgreement3250 * 0.45f +
                min(nasal3250, temporal3250) * 0.45f +
                bottom3250 * 0.30f -
                wallCrossPenalty3250 * 2.20f -
                anatomyPenalty3250 * 1.10f -
                max(0f, dominance3250 - 0.58f) * 0.85f -
                topDominancePenalty3250 -
                scalePenalty3250 * 1.25f
        val reason3250 = when {
            sideBottomPresence3250 < 0.67f -> "insufficient_nasal_temporal_bottom_topes"
            wallCrossPenalty3250 > 0.22f -> "fil_crosses_observed_walls"
            anatomyPenalty3250 > 0.32f -> "anatomy_dominated_contacts"
            dominance3250 > 0.72f -> "single_sector_dominated"
            scalePenalty3250 > 0.20f -> "scale_fabricates_fit"
            else -> "physical_topes_plausible"
        }
        return HoleTopesScore3250(
            nasalContact3250 = nasal3250,
            temporalContact3250 = temporal3250,
            bottomContact3250 = bottom3250,
            topContact3250 = top3250,
            sectorDominance3250 = dominance3250,
            wallCrossPenalty3250 = wallCrossPenalty3250,
            anatomyPenalty3250 = anatomyPenalty3250,
            tangentAgreement3250 = tangentAgreement3250,
            scalePenalty3250 = scalePenalty3250,
            topesScore3250 = score3250,
            reason3250 = reason3250
        )
    }

    private fun topesSector3250(p3250: PointF, filBox3250: RectF, eyeLabel3250: String): String {
        val dx3250 = p3250.x - filBox3250.centerX()
        val dy3250 = p3250.y - filBox3250.centerY()
        val xBand3250 = filBox3250.width() * 0.22f
        val yBand3250 = filBox3250.height() * 0.22f
        if (dy3250 >= yBand3250 && abs(dy3250) >= abs(dx3250) * 0.55f) return "BOTTOM"
        if (dy3250 <= -yBand3250 && abs(dy3250) >= abs(dx3250) * 0.50f) return "TOP"
        val rightSide3250 = p3250.x >= filBox3250.centerX() + xBand3250 * 0.20f
        return when (eyeLabel3250.uppercase(Locale.US)) {
            "OD" -> if (rightSide3250) "NASAL" else "TEMPORAL"
            "OI" -> if (rightSide3250) "TEMPORAL" else "NASAL"
            else -> if (rightSide3250) "TEMPORAL" else "NASAL"
        }
    }

    private fun radialResidualToFil3250(p3250: PointF, center3250: PointF, filPts3250: List<PointF>): Float {
        if (filPts3250.isEmpty()) return 999f
        val angle3250 = atan2(p3250.y - center3250.y, p3250.x - center3250.x)
        var best3250 = filPts3250.first()
        var bestDiff3250 = Float.POSITIVE_INFINITY
        filPts3250.forEach { f3250 ->
            val a3250 = atan2(f3250.y - center3250.y, f3250.x - center3250.x)
            val diff3250 = angleDiffDeg3250(angle3250, a3250)
            if (diff3250 < bestDiff3250) {
                bestDiff3250 = diff3250
                best3250 = f3250
            }
        }
        return distPoints3250(p3250, center3250) - distPoints3250(best3250, center3250)
    }

    private fun maskHitTopes3250(
        p3250: PointF,
        maskU83250: ByteArray?,
        roiW3250: Int,
        roiH3250: Int
    ): Boolean {
        val mask3250 = maskU83250 ?: return false
        if (mask3250.size < roiW3250 * roiH3250) return false
        val x3250 = p3250.x.roundToInt()
        val y3250 = p3250.y.roundToInt()
        if (x3250 !in 0 until roiW3250 || y3250 !in 0 until roiH3250) return false
        return (mask3250[y3250 * roiW3250 + x3250].toInt() and 0xFF) != 0
    }

    private fun scalePenalty3250(scale3250: Float): Float {
        if (!scale3250.isFinite()) return 0f
        return (abs(scale3250 - 1f) / 0.025f).coerceIn(0f, 1f)
    }

    private fun dumpRawToSeedAblation3250(
        ctx: Context,
        grayRoiU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        rawAblation3250: RawFilteredToSeedAblation3250,
        filSeedLocal3250: List<PointF>,
        rawFit3250: GreenToFilFitResult3250,
        currentFit3250: GreenToFilFitResult3250,
        rawCorrespondence3250: DebugPieceInHole3250.CorrespondenceResult3250,
        winner3250: String,
        eyeLabel3250: String,
        name3250: String
    ) {
        val n3250 = roiW3250 * roiH3250
        if (roiW3250 <= 0 || roiH3250 <= 0 || grayRoiU83250.size < n3250) {
            Log.d(TAG, "RAW_TO_SEED_ABLATION_SKIP3250[$eyeLabel3250] reason=invalid_gray_roi")
            return
        }
        val bmp3250 = bitmapFromGray3250(grayRoiU83250, roiW3250, roiH3250)
        val c3250 = Canvas(bmp3250)
        fun stroke3250(color3250: Int, width3250: Float): Paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = color3250
                style = Paint.Style.STROKE
                strokeWidth = width3250
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
        val pStrong3250 = stroke3250(Color.rgb(0, 255, 220), 2.8f)
        val pLow3250 = stroke3250(Color.rgb(60, 150, 255), 2.0f)
        val pOutside3250 = stroke3250(Color.rgb(255, 150, 0), 2.0f)
        val pHard3250 = stroke3250(Color.rgb(255, 30, 30), 2.2f)
        val pFilSeed3250 = stroke3250(Color.rgb(180, 0, 0), 2.0f)
        val pFilFinal3250 = stroke3250(Color.rgb(255, 40, 40), 3.0f)
        val pVector3250 = stroke3250(Color.rgb(0, 255, 80), 1.2f)
        rawAblation3250.hardRejectedPolys3250.forEach { drawPolylineLocal3250(c3250, it.pointsLocal, pHard3250) }
        rawAblation3250.lowWeightPolys3250.forEach { drawPolylineLocal3250(c3250, it.pointsLocal, pLow3250) }
        rawAblation3250.outsideKeptPolys3250.forEach { drawPolylineLocal3250(c3250, it.pointsLocal, pOutside3250) }
        rawAblation3250.strongPolys3250.forEach { drawPolylineLocal3250(c3250, it.pointsLocal, pStrong3250) }
        drawPolylineLocal3250(c3250, filSeedLocal3250, pFilSeed3250)
        drawPolylineLocal3250(c3250, rawFit3250.ptsLocal3250, pFilFinal3250)
        val corrPairs3250 = rawCorrespondence3250.pairs3250
            .filter { it.dist3250 <= 30f }
            .let { pairs3250 ->
                val step3250 = max(1, pairs3250.size / 120)
                if (pairs3250.size <= 120) pairs3250 else pairs3250.filterIndexed { idx3250, _ -> idx3250 % step3250 == 0 }.take(120)
            }
        corrPairs3250.forEach { pair3250 ->
            c3250.drawLine(
                pair3250.greenPoint3250.x,
                pair3250.greenPoint3250.y,
                pair3250.filPoint3250.x,
                pair3250.filPoint3250.y,
                pVector3250
            )
        }
        val pTextShadow3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 16f; style = Paint.Style.FILL }
        val pText3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 16f; style = Paint.Style.FILL }
        val lines3250 = listOf(
            "raw cov=${fmt33250(rawFit3250.greenToFilCoverage3250)} med=${fmt13250(rawFit3250.medianGreenToFilDist3250)} p90=${fmt13250(rawFit3250.p90GreenToFilDist3250)}",
            "current cov=${fmt33250(currentFit3250.greenToFilCoverage3250)} med=${fmt13250(currentFit3250.medianGreenToFilDist3250)} p90=${fmt13250(currentFit3250.p90GreenToFilDist3250)}",
            "winner=$winner3250 useRaw=$USE_RAW_FILTERED_TO_SEED_3250"
        )
        lines3250.forEachIndexed { idx3250, line3250 ->
            val y3250 = 18f + idx3250 * 18f
            c3250.drawText(line3250, 7f, y3250 + 1f, pTextShadow3250)
            c3250.drawText(line3250, 6f, y3250, pText3250)
        }
        EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(context = ctx, bitmap = bmp3250, name = name3250)
    }

    private data class GreenToFilFitResult3250(
        val valid3250: Boolean,
        val ptsLocal3250: List<PointF>,
        val ptsGlobal3250: List<PointF>,
        val dx3250: Float,
        val dy3250: Float,
        val rotDeg3250: Float,
        val scale3250: Float,
        val pxmm3250: Float,
        val greenToFilCoverage3250: Float,
        val medianGreenToFilDist3250: Float,
        val p90GreenToFilDist3250: Float,
        val signedMeanResidual3250: Float,
        val signedMedianResidual3250: Float,
        val insideRatio3250: Float,
        val outsideRatio3250: Float,
        val overshootRatio3250: Float,
        val overshootPenalty3250: Float,
        val outlierFrac3250: Float,
        val score3250: Float,
        val reason3250: String
    )

    private fun runGreenToFilMicroFit3250(
        eyeLabel3250: DnpEyeLabel3250,
        correspondence3250: DebugPieceInHole3250.CorrespondenceResult3250,
        roiLeft3250: Float,
        roiTop3250: Float,
        pxmmSeed3250: Float,
        filHboxMm3250: Float
    ): GreenToFilFitResult3250 {
        if (correspondence3250.greenPts3250 < 8 || correspondence3250.filBasePts3250 < 8) {
            val reason3250 = correspondence3250.reason3250
            Log.d(
                TAG,
                "GREEN_TO_FIL_COVERAGE_FIT3250[${eyeLabel3250.wireName3250}] greenPts=${correspondence3250.greenPts3250} filBasePts=${correspondence3250.filBasePts3250} bestPts=0 " +
                    "bestDx=0.0 bestDy=0.0 bestRot=0.0 bestScale=1.000 pxmm=${fmt33250(pxmmSeed3250)} " +
                    "greenToFilCoverage=0.000 medianGreenToFilDist=999.0 p90GreenToFilDist=999.0 outlierFrac=1.000 score=0.000 valid=false reason=$reason3250"
            )
            return GreenToFilFitResult3250(false, emptyList(), emptyList(), 0f, 0f, 0f, 1f, pxmmSeed3250, 0f, 999f, 999f, 0f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, reason3250)
        }
        val scaleLockedNoOfficial3250 = !pxmmSeed3250.isFinite() || pxmmSeed3250 <= 0f
        val scaleLockedByCorrespondence3250 = correspondence3250.scaleLocked3250
        val scaleMin3250 = 1.000f
        val scaleMax3250 = if (scaleLockedNoOfficial3250 || scaleLockedByCorrespondence3250) 1.000f else 1.040f
        val scaleContractReason3250 =
            if (scaleLockedByCorrespondence3250) "scale_locked_by_correspondence_contract"
            else if (scaleLockedNoOfficial3250) "scale_locked_no_official_pxmm_partial_evidence"
            else "green_partial_cannot_shrink_fil_but_over_must_not_overshoot"
        Log.d(
            TAG,
            "GREEN_TO_FIL_SCALE_CONTRACT3250[${eyeLabel3250.wireName3250}] " +
                "scaleMin=${fmt33250(scaleMin3250)} scaleMax=${fmt33250(scaleMax3250)} " +
                "scaleLocked=${scaleLockedNoOfficial3250 || scaleLockedByCorrespondence3250} pxmmOfficial=${!scaleLockedNoOfficial3250} " +
                "reason=$scaleContractReason3250"
        )
        val corr3250 = correspondence3250
        val best = GreenToFilFitResult3250(
            valid3250 = corr3250.valid3250,
            ptsLocal3250 = corr3250.ptsLocal3250,
            ptsGlobal3250 = corr3250.ptsLocal3250.map { PointF(it.x + roiLeft3250, it.y + roiTop3250) },
            dx3250 = corr3250.dx3250,
            dy3250 = corr3250.dy3250,
            rotDeg3250 = corr3250.rotDeg3250,
            scale3250 = corr3250.scale3250,
            pxmm3250 = if (pxmmSeed3250.isFinite() && pxmmSeed3250 > 0f) pxmmSeed3250 * corr3250.scale3250 else Float.NaN,
            greenToFilCoverage3250 = corr3250.coverage3250,
            medianGreenToFilDist3250 = corr3250.medianDist3250,
            p90GreenToFilDist3250 = corr3250.p90Dist3250,
            signedMeanResidual3250 = corr3250.signedMeanResidual3250,
            signedMedianResidual3250 = corr3250.signedMedianResidual3250,
            insideRatio3250 = corr3250.insideRatio3250,
            outsideRatio3250 = corr3250.outsideRatio3250,
            overshootRatio3250 = corr3250.overshootRatio3250,
            overshootPenalty3250 = corr3250.overshootPenalty3250,
            outlierFrac3250 = corr3250.outlierFrac3250,
            score3250 = corr3250.score3250,
            reason3250 = corr3250.reason3250
        )
        val seedVector3250 = corr3250.seedVector3250
        Log.d(
            TAG,
            "GREEN_TO_FIL_MICRO_AROUND_SEED3250[${eyeLabel3250.wireName3250}] " +
                "baseDx=${fmt13250(seedVector3250.seedDx3250)} baseDy=${fmt13250(seedVector3250.seedDy3250)} " +
                "searchDxRange=-${fmt13250(seedVector3250.searchDxAbs3250)}..${fmt13250(seedVector3250.searchDxAbs3250)} " +
                "searchDyRange=-${fmt13250(seedVector3250.searchDyAbs3250)}..${fmt13250(seedVector3250.searchDyAbs3250)} " +
                "searchRotRange=-${fmt13250(seedVector3250.searchRotAbs3250)}..${fmt13250(seedVector3250.searchRotAbs3250)} " +
                "finalDx=${fmt13250(best.dx3250)} finalDy=${fmt13250(best.dy3250)} " +
                "finalRot=${fmt13250(best.rotDeg3250)} finalScale=${fmt33250(best.scale3250)}"
        )
        Log.d(
            TAG,
            "CORR_SIGNED_BEFORE_AFTER3250[${eyeLabel3250.wireName3250}] " +
                "beforeSignedMedian=${fmt13250(seedVector3250.beforeSignedMedian3250)} " +
                "afterSeedSignedMedian=${fmt13250(seedVector3250.afterSeedSignedMedian3250)} " +
                "afterMicroSignedMedian=${fmt13250(seedVector3250.afterMicroSignedMedian3250)} " +
                "beforeMedianDist=${fmt13250(seedVector3250.beforeMedianDist3250)} " +
                "afterSeedMedianDist=${fmt13250(seedVector3250.afterSeedMedianDist3250)} " +
                "afterMicroMedianDist=${fmt13250(seedVector3250.afterMicroMedianDist3250)}"
        )
        val coverageOnly3250 = corr3250.coverageOnly3250
        val coverageDelta3250 = coverageOnly3250.coverage3250 - best.greenToFilCoverage3250
        val medianDelta3250 = coverageOnly3250.medianDist3250 - best.medianGreenToFilDist3250
        val p90Delta3250 = coverageOnly3250.p90Dist3250 - best.p90GreenToFilDist3250
        val finalCorrDists3250 = corr3250.pairs3250.map { it.dist3250 }
        val finalCorrMedian3250 = best.medianGreenToFilDist3250
        val finalCorrP903250 = best.p90GreenToFilDist3250
        val finalCorrMax3250 = finalCorrDists3250.filter { it.isFinite() }.maxOrNull() ?: 999f
        Log.d(
            TAG,
            "CORR_BUILD3250[${eyeLabel3250.wireName3250}] nPairs=${finalCorrDists3250.size} " +
                "method=green_point_to_fil_polyline_segment_continuous_signed medianDistPx=${fmt13250(finalCorrMedian3250)} " +
                "p90DistPx=${fmt13250(finalCorrP903250)} maxDistPx=${fmt13250(finalCorrMax3250)} " +
                "sectorsUsed=principal_green_all sectorsIgnored=none"
        )
        Log.d(
            TAG,
            "CORR_USE3250[${eyeLabel3250.wireName3250}] usedForScore=true usedForPoseCorrection=true " +
                "usedForDxDy=true usedForRot=true usedForScale=${corr3250.usedForScale3250} debugOnly=false " +
                "stage=green_to_fil_microfit source=DebugPieceInHole3250.computeCorrespondence3250 " +
                "weight=${if (corr3250.physicalScore3250.enabled3250) "physical_inner_edge_score" else "coverage_0.55_median_0.15_p90_0.10_signed_0.15_transform_0.05"}"
        )
        Log.d(
            TAG,
            "CORR_DELTA3250[${eyeLabel3250.wireName3250}] dxBefore=0.0 dyBefore=0.0 rotBefore=0.0 scaleBefore=1.000 " +
                "dxAfter=${fmt13250(best.dx3250)} dyAfter=${fmt13250(best.dy3250)} rotAfter=${fmt13250(best.rotDeg3250)} scaleAfter=${fmt33250(best.scale3250)} " +
                "deltaDx=${fmt13250(best.dx3250)} deltaDy=${fmt13250(best.dy3250)} deltaRot=${fmt13250(best.rotDeg3250)} " +
                "deltaScale=${fmt33250(best.scale3250 - 1f)} reason=${if (best.valid3250) "applied_by_microfit_score" else best.reason3250}"
        )
        val tieReason3250 = when {
            abs(coverageDelta3250) <= 0.01f && medianDelta3250 > 0.25f -> "coverage_tie_lower_median"
            abs(coverageDelta3250) <= 0.01f && p90Delta3250 > 0.50f -> "coverage_tie_lower_p90"
            coverageDelta3250 > 0.01f -> "coverage_wins"
            else -> "score_residual_transform"
        }
        Log.d(
            TAG,
            "GREEN_TO_FIL_ROT_TIEBREAK3250[${eyeLabel3250.wireName3250}] " +
                "bestCoverageOnlyDx=${fmt13250(coverageOnly3250.dx3250)} bestCoverageOnlyDy=${fmt13250(coverageOnly3250.dy3250)} " +
                "bestCoverageOnlyRot=${fmt13250(coverageOnly3250.rotDeg3250)} bestCoverageOnlyScale=${fmt33250(coverageOnly3250.scale3250)} " +
                "bestCoverageOnlyMedian=${fmt13250(coverageOnly3250.medianDist3250)} bestCoverageOnlyP90=${fmt13250(coverageOnly3250.p90Dist3250)} " +
                "bestResidualDx=${fmt13250(best.dx3250)} bestResidualDy=${fmt13250(best.dy3250)} " +
                "bestResidualRot=${fmt13250(best.rotDeg3250)} bestResidualScale=${fmt33250(best.scale3250)} " +
                "bestResidualMedian=${fmt13250(best.medianGreenToFilDist3250)} bestResidualP90=${fmt13250(best.p90GreenToFilDist3250)} " +
                "chosenDx=${fmt13250(best.dx3250)} chosenDy=${fmt13250(best.dy3250)} chosenRot=${fmt13250(best.rotDeg3250)} " +
                "chosenScale=${fmt33250(best.scale3250)} coverageDelta=${fmt33250(coverageDelta3250)} " +
                "medianDelta=${fmt13250(medianDelta3250)} p90Delta=${fmt13250(p90Delta3250)} " +
                "chosenSignedMeanResidual=${fmt13250(best.signedMeanResidual3250)} chosenInsideRatio=${fmt33250(best.insideRatio3250)} " +
                "chosenOutsideRatio=${fmt33250(best.outsideRatio3250)} chosenOvershootRatio=${fmt33250(best.overshootRatio3250)} " +
                "reason=$tieReason3250"
        )
        Log.d(
            TAG,
            "GREEN_TO_FIL_COVERAGE_FIT3250[${eyeLabel3250.wireName3250}] greenPts=${corr3250.greenPts3250} filBasePts=${corr3250.filBasePts3250} bestPts=${best.ptsLocal3250.size} " +
                "bestDx=${fmt13250(best.dx3250)} bestDy=${fmt13250(best.dy3250)} bestRot=${fmt13250(best.rotDeg3250)} bestScale=${fmt33250(best.scale3250)} " +
                "pxmm=${fmt33250(best.pxmm3250)} greenToFilCoverage=${fmt33250(best.greenToFilCoverage3250)} " +
                "medianGreenToFilDist=${fmt13250(best.medianGreenToFilDist3250)} p90GreenToFilDist=${fmt13250(best.p90GreenToFilDist3250)} " +
                "signedMeanResidual=${fmt13250(best.signedMeanResidual3250)} signedMedianResidual=${fmt13250(best.signedMedianResidual3250)} " +
                "insideRatio=${fmt33250(best.insideRatio3250)} outsideRatio=${fmt33250(best.outsideRatio3250)} " +
                "overshootRatio=${fmt33250(best.overshootRatio3250)} overshootPenalty=${fmt33250(best.overshootPenalty3250)} " +
                "outlierFrac=${fmt33250(best.outlierFrac3250)} score=${fmt33250(best.score3250)} valid=${best.valid3250} reason=${best.reason3250} " +
                "roiLeft=${fmt13250(roiLeft3250)} roiTop=${fmt13250(roiTop3250)} hboxMm=${fmt13250(filHboxMm3250)}"
        )
        return best
    }

    private fun greenFitToEyeFitResult3250(
        fit3250: GreenToFilFitResult3250,
        eyeLabel3250: DnpEyeLabel3250,
        reasonOverride3250: String? = null
    ): EyeFitResult3250 {
        val fallbackReason3250 = reasonOverride3250 ?: "seed_pose_only_${fit3250.reason3250}"
        val rawResult3250 = greenFitToPolyArcResult3250(fit3250, eyeLabel3250)
        val result3250 = rawResult3250.copy(
            accepted3250 = false,
            reason3250 = fallbackReason3250,
            finalFilFit3250 = rawResult3250.finalFilFit3250?.copy(
                valid3250 = false,
                reason3250 = fallbackReason3250,
                metricValid3250 = false,
                source3250 = "green_to_fil_seed_pose"
            )
        )
        val metricAllowed3250 = false
        val state3250 = when {
            metricAllowed3250 -> DnpFitState3250.VALID_FIT
            fit3250.ptsLocal3250.size >= 2 -> DnpFitState3250.INVALID_BUT_DRAWABLE
            else -> DnpFitState3250.NO_RESULT
        }
        return EyeFitResult3250(
            eyeLabel3250 = eyeLabel3250,
            state3250 = state3250,
            result3250 = result3250,
            finalFit3250 = result3250.finalFilFit3250,
            drawableLocal3250 = fit3250.ptsLocal3250,
            metricGlobal3250 = result3250.finalFilFit3250?.fittedFilGlobal3250?.takeIf { metricAllowed3250 },
            metricAllowed3250 = metricAllowed3250,
            pxPerMm3250 = null,
            source3250 = "green_to_fil_seed_pose",
            reason3250 = fallbackReason3250
        )
    }

    private fun runFinalInnerFitFromGreenSeed3250(
        eyeLabel3250: DnpEyeLabel3250,
        greenFit3250: GreenToFilFitResult3250,
        correspondence3250: DebugPieceInHole3250.CorrespondenceResult3250,
        innerPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        roiW3250: Int,
        roiH3250: Int,
        roiLeft3250: Float,
        roiTop3250: Float,
        pupilLocal3250: PointF?,
        filHboxMm3250: Float
    ): EyeFitResult3250 {
        val seedPoseValid3250 =
            greenFit3250.ptsLocal3250.size >= 8 &&
                correspondence3250.pairs3250.size >= 12 &&
                greenFit3250.greenToFilCoverage3250 >= 0.45f &&
                greenFit3250.medianGreenToFilDist3250 <= 18f &&
                greenFit3250.p90GreenToFilDist3250 <= 42f
        Log.d(
            TAG,
            "GREEN_TO_FIL_SEED_DOWNSTREAM3250[${eyeLabel3250.wireName3250}] " +
                "accepted=$seedPoseValid3250 seedPoseValid=$seedPoseValid3250 metricValid=false official=false " +
                "coverage=${fmt33250(greenFit3250.greenToFilCoverage3250)} medianDist=${fmt13250(greenFit3250.medianGreenToFilDist3250)} " +
                "p90Dist=${fmt13250(greenFit3250.p90GreenToFilDist3250)} signedMedian=${fmt13250(greenFit3250.signedMedianResidual3250)} " +
                "dx=${fmt13250(greenFit3250.dx3250)} dy=${fmt13250(greenFit3250.dy3250)} rot=${fmt13250(greenFit3250.rotDeg3250)} " +
                "scale=${fmt33250(greenFit3250.scale3250)} reason=seed_pose_feeds_final_fit"
        )
        Log.d(
            TAG,
            "FINAL_FIT_START3250[${eyeLabel3250.wireName3250}] source=green_to_fil_seed_pose " +
                "seedDx=${fmt13250(greenFit3250.dx3250)} seedDy=${fmt13250(greenFit3250.dy3250)} " +
                "seedRot=${fmt13250(greenFit3250.rotDeg3250)} seedScale=${fmt33250(greenFit3250.scale3250)} " +
                "seedPoseValid=$seedPoseValid3250 pxmmFromSeed=false"
        )
        Log.d(
            TAG,
            "FINAL_FIT_BUDGET3250[${eyeLabel3250.wireName3250}] seedSource=green_to_fil_seed_pose " +
                "dxRange=-4..4 dyRange=-4..4 rotRange=-1.0..1.0 scaleRange=1.000..1.000 " +
                "candidateLimit=$MAX_FINAL_FIT_CANDIDATES_3250 pointLimit=$MAX_FINAL_FIT_POINTS_3250 " +
                "filSamples=$MAX_FINAL_FIT_FIL_SAMPLES_3250 timeoutMs=$FINAL_FIT_TIMEOUT_MS_3250"
        )

        val tStart3250 = android.os.SystemClock.elapsedRealtime()

        fun seedFallback3250(
            reason3250: String,
            timedOut3250: Boolean,
            candidatesEvaluated3250: Int,
            pointsUsed3250: Int,
            filSamples3250: Int
        ): EyeFitResult3250 {
            val elapsed3250 = android.os.SystemClock.elapsedRealtime() - tStart3250
            if (timedOut3250) {
                Log.w(
                    TAG,
                    "FINAL_FIT_TIMEOUT3250[${eyeLabel3250.wireName3250}] elapsedMs=$elapsed3250 " +
                        "candidatesEvaluated=$candidatesEvaluated3250 action=use_seed_drawable"
                )
            }
            Log.d(
                TAG,
                "FINAL_FIT_TIMING3250[${eyeLabel3250.wireName3250}] elapsedMs=$elapsed3250 " +
                    "candidatesEvaluated=$candidatesEvaluated3250 pointsUsed=$pointsUsed3250 " +
                    "filSamples=$filSamples3250 timedOut=$timedOut3250"
            )
            Log.d(
                TAG,
                "FINAL_INNER_FIT3250[${eyeLabel3250.wireName3250}] coverage=${fmt33250(greenFit3250.greenToFilCoverage3250)} " +
                    "medianDist=${fmt13250(greenFit3250.medianGreenToFilDist3250)} p90Dist=${fmt13250(greenFit3250.p90GreenToFilDist3250)} " +
                    "eyeDeltaMedian=${fmt13250(greenFit3250.medianGreenToFilDist3250)} eyeDeltaP90=${fmt13250(greenFit3250.p90GreenToFilDist3250)} " +
                    "scaleAdjust=1.000 pxmmFinal=NaN finalFitValid=false metricValid=false reason=$reason3250"
            )
            Log.d(
                TAG,
                "FINAL_PXMM3250[${eyeLabel3250.wireName3250}] source=final_inner_fit pxmmFinal=NaN " +
                    "scaleFromSeed=${fmt33250(greenFit3250.scale3250)} scaleAdjust=1.000 official=false reason=$reason3250"
            )
            return greenFitToEyeFitResult3250(greenFit3250, eyeLabel3250, reason3250)
        }

        if (!seedPoseValid3250 || innerPolys3250.isEmpty()) {
            return seedFallback3250(
                reason3250 = if (innerPolys3250.isEmpty()) "final_fit_no_inner_points_seed_drawable_used" else "seed_pose_not_valid_seed_drawable_used",
                timedOut3250 = false,
                candidatesEvaluated3250 = 0,
                pointsUsed3250 = 0,
                filSamples3250 = 0
            )
        }

        val innerPoints3250 = downsamplePoints3250(
            innerPolys3250.flatMap { it.pointsLocal },
            MAX_FINAL_FIT_POINTS_3250
        )
        val filSamples3250 = downsamplePoints3250(
            greenFit3250.ptsLocal3250,
            MAX_FINAL_FIT_FIL_SAMPLES_3250
        )
        if (innerPoints3250.size < 8 || filSamples3250.size < 8) {
            return seedFallback3250(
                reason3250 = "final_fit_insufficient_points_seed_drawable_used",
                timedOut3250 = false,
                candidatesEvaluated3250 = 0,
                pointsUsed3250 = innerPoints3250.size,
                filSamples3250 = filSamples3250.size
            )
        }

        data class Candidate3250(
            val dx3250: Float,
            val dy3250: Float,
            val rotDeg3250: Float,
            val scale3250: Float
        )

        data class ScoredCandidate3250(
            val candidate3250: Candidate3250,
            val fittedSamples3250: List<PointF>,
            val coverage3250: Float,
            val medianDist3250: Float,
            val p90Dist3250: Float,
            val score3250: Float
        )

        fun nearestDistance3250(p3250: PointF): Float {
            var best3250 = Float.POSITIVE_INFINITY
            innerPoints3250.forEach { q3250 ->
                val dx3250 = p3250.x - q3250.x
                val dy3250 = p3250.y - q3250.y
                val d23250 = dx3250 * dx3250 + dy3250 * dy3250
                if (d23250 < best3250) best3250 = d23250
            }
            return sqrt(best3250)
        }

        val candidates3250 = buildList {
            val dxs3250 = floatArrayOf(0f, -2f, 2f, -4f, 4f)
            val dys3250 = floatArrayOf(0f, -2f, 2f, -4f, 4f)
            val rots3250 = floatArrayOf(0f, -1f, 1f)
            val scales3250 = floatArrayOf(1f)
            dxs3250.forEach { dx3250 ->
                dys3250.forEach { dy3250 ->
                    rots3250.forEach { rot3250 ->
                        scales3250.forEach { scale3250 ->
                            add(Candidate3250(dx3250, dy3250, rot3250, scale3250))
                        }
                    }
                }
            }
        }.sortedBy {
            abs(it.dx3250) +
                abs(it.dy3250) +
                abs(it.rotDeg3250) * 4f +
                abs(it.scale3250 - 1f) * 100f
        }.take(MAX_FINAL_FIT_CANDIDATES_3250)

        var best3250: ScoredCandidate3250? = null
        var candidatesEvaluated3250 = 0
        for (candidate3250 in candidates3250) {
            val elapsedBefore3250 = android.os.SystemClock.elapsedRealtime() - tStart3250
            if (elapsedBefore3250 > FINAL_FIT_TIMEOUT_MS_3250) {
                return seedFallback3250(
                    reason3250 = "final_fit_timeout_seed_drawable_used",
                    timedOut3250 = true,
                    candidatesEvaluated3250 = candidatesEvaluated3250,
                    pointsUsed3250 = innerPoints3250.size,
                    filSamples3250 = filSamples3250.size
                )
            }
            val fittedSamples3250 = applyPieceInHoleFit3250(
                pts3250 = filSamples3250,
                dx3250 = candidate3250.dx3250,
                dy3250 = candidate3250.dy3250,
                rotDeg3250 = candidate3250.rotDeg3250,
                scale3250 = candidate3250.scale3250
            )
            val distances3250 = fittedSamples3250.map { nearestDistance3250(it) }
            val medianDist3250 = percentileFloat3250(distances3250, 0.50f)
            val p90Dist3250 = percentileFloat3250(distances3250, 0.90f)
            val coverage3250 =
                distances3250.count { it <= 12f }.toFloat() / distances3250.size.toFloat()
            val transformPenalty3250 =
                (abs(candidate3250.dx3250) + abs(candidate3250.dy3250)) * 0.006f +
                    abs(candidate3250.rotDeg3250) * 0.025f +
                    abs(candidate3250.scale3250 - 1f) * 0.80f
            val score3250 =
                coverage3250 * 1.40f -
                    (medianDist3250 / 24f).coerceIn(0f, 2f) * 0.35f -
                    (p90Dist3250 / 48f).coerceIn(0f, 2f) * 0.20f -
                    transformPenalty3250
            val scored3250 = ScoredCandidate3250(
                candidate3250 = candidate3250,
                fittedSamples3250 = fittedSamples3250,
                coverage3250 = coverage3250,
                medianDist3250 = medianDist3250,
                p90Dist3250 = p90Dist3250,
                score3250 = score3250
            )
            if (best3250 == null || scored3250.score3250 > best3250.score3250) {
                best3250 = scored3250
            }
            candidatesEvaluated3250++
        }

        val bestFinal3250 = best3250 ?: return seedFallback3250(
            reason3250 = "final_fit_no_candidate_seed_drawable_used",
            timedOut3250 = false,
            candidatesEvaluated3250 = candidatesEvaluated3250,
            pointsUsed3250 = innerPoints3250.size,
            filSamples3250 = filSamples3250.size
        )
        val elapsed3250 = android.os.SystemClock.elapsedRealtime() - tStart3250
        Log.d(
            TAG,
            "FINAL_FIT_TIMING3250[${eyeLabel3250.wireName3250}] elapsedMs=$elapsed3250 " +
                "candidatesEvaluated=$candidatesEvaluated3250 pointsUsed=${innerPoints3250.size} " +
                "filSamples=${filSamples3250.size} timedOut=false"
        )

        val bestCandidate3250 = bestFinal3250.candidate3250
        val fittedLocal3250 = applyPieceInHoleFit3250(
            pts3250 = greenFit3250.ptsLocal3250,
            dx3250 = bestCandidate3250.dx3250,
            dy3250 = bestCandidate3250.dy3250,
            rotDeg3250 = bestCandidate3250.rotDeg3250,
            scale3250 = bestCandidate3250.scale3250
        )
        val fittedGlobal3250 = fittedLocal3250.map { PointF(it.x + roiLeft3250, it.y + roiTop3250) }
        val bboxLocal3250 = bboxOf3250(fittedLocal3250) ?: RectF()
        val bboxGlobal3250 = bboxOf3250(fittedGlobal3250) ?: RectF()
        val pxmmFinal3250 = bboxLocal3250
            .width()
            .takeIf { it.isFinite() && it > 1f && filHboxMm3250.isFinite() && filHboxMm3250 > 1f }
            ?.let { it / filHboxMm3250 }
            ?: Float.NaN
        val pupilOk3250 = pupilLocal3250?.let { it.x.isFinite() && it.y.isFinite() } == true
        val finalFitValid3250 =
            bestFinal3250.coverage3250 >= 0.45f &&
                bestFinal3250.medianDist3250 <= 18f &&
                bestFinal3250.p90Dist3250 <= 42f &&
                fittedGlobal3250.size >= 8 &&
                pupilOk3250
        val metricValid3250 = finalFitValid3250 && pxmmFinal3250.isFinite() && pxmmFinal3250 > 1e-6f
        val finalReason3250 = when {
            metricValid3250 -> "ok_final_inner_fit"
            !pupilOk3250 -> "no_pupil_landmark"
            !pxmmFinal3250.isFinite() -> "no_final_pxmm"
            !finalFitValid3250 -> "final_inner_micro_fit_not_metric"
            else -> "final_fit_drawable_not_metric"
        }
        val final3250 = PolyArcFilFit3250.FinalFilFit3250(
            eye3250 = eyeLabel3250.wireName3250,
            fittedFilLocal3250 = fittedLocal3250,
            fittedFilGlobal3250 = fittedGlobal3250,
            bboxLocal3250 = bboxLocal3250,
            bboxGlobal3250 = bboxGlobal3250,
            centerLocal3250 = PointF(bboxLocal3250.centerX(), bboxLocal3250.centerY()),
            centerGlobal3250 = PointF(bboxGlobal3250.centerX(), bboxGlobal3250.centerY()),
            dx3250 = greenFit3250.dx3250 + bestCandidate3250.dx3250,
            dy3250 = greenFit3250.dy3250 + bestCandidate3250.dy3250,
            rotDeg3250 = greenFit3250.rotDeg3250 + bestCandidate3250.rotDeg3250,
            scale3250 = greenFit3250.scale3250 * bestCandidate3250.scale3250,
            pxPerMm3250 = pxmmFinal3250,
            score3250 = bestFinal3250.score3250,
            valid3250 = finalFitValid3250,
            reason3250 = finalReason3250,
            metricValid3250 = metricValid3250,
            source3250 = "final_inner_fit"
        )
        val result3250 = PolyArcFilFit3250.Result3250(
            dx3250 = final3250.dx3250,
            dy3250 = final3250.dy3250,
            thetaDeg3250 = final3250.rotDeg3250,
            score3250 = bestFinal3250.score3250,
            supportGlobal3250 = bestFinal3250.coverage3250,
            supportTop3250 = 0f,
            supportBottom3250 = 0f,
            supportNasal3250 = 0f,
            supportTemporal3250 = 0f,
            medianDist3250 = bestFinal3250.medianDist3250,
            p90Dist3250 = bestFinal3250.p90Dist3250,
            maxGapDeg3250 = 0f,
            accepted3250 = finalFitValid3250,
            partial3250 = false,
            reason3250 = finalReason3250,
            fittedFilLocal3250 = fittedLocal3250,
            samples3250 = emptyList(),
            timing3250 = PolyArcFilFit3250.Timing3250(totalMs3250 = elapsed3250),
            finalFilFit3250 = final3250
        )
        val scaleAdjust3250 = bestCandidate3250.scale3250
        Log.d(
            TAG,
            "FINAL_INNER_FIT3250[${eyeLabel3250.wireName3250}] coverage=${fmt33250(bestFinal3250.coverage3250)} " +
                "medianDist=${fmt13250(bestFinal3250.medianDist3250)} p90Dist=${fmt13250(bestFinal3250.p90Dist3250)} " +
                "eyeDeltaMedian=${fmt13250(greenFit3250.medianGreenToFilDist3250)} eyeDeltaP90=${fmt13250(greenFit3250.p90GreenToFilDist3250)} " +
                "scaleAdjust=${fmt33250(scaleAdjust3250)} pxmmFinal=${fmt33250(pxmmFinal3250)} " +
                "finalFitValid=$finalFitValid3250 metricValid=$metricValid3250 reason=$finalReason3250"
        )
        Log.d(
            TAG,
            "FINAL_PXMM3250[${eyeLabel3250.wireName3250}] source=final_inner_fit pxmmFinal=${fmt33250(pxmmFinal3250)} " +
                "scaleFromSeed=${fmt33250(greenFit3250.scale3250)} scaleAdjust=${fmt33250(scaleAdjust3250)} " +
                "official=$metricValid3250 reason=$finalReason3250"
        )
        val state3250 = when {
            metricValid3250 -> DnpFitState3250.VALID_FIT
            final3250.fittedFilGlobal3250.size >= 2 -> DnpFitState3250.INVALID_BUT_DRAWABLE
            else -> DnpFitState3250.NO_RESULT
        }
        return EyeFitResult3250(
            eyeLabel3250 = eyeLabel3250,
            state3250 = state3250,
            result3250 = result3250,
            finalFit3250 = final3250,
            drawableLocal3250 = result3250.fittedFilLocal3250,
            metricGlobal3250 = final3250.fittedFilGlobal3250.takeIf { metricValid3250 },
            metricAllowed3250 = metricValid3250,
            pxPerMm3250 = pxmmFinal3250.takeIf { metricValid3250 },
            source3250 = "final_inner_fit",
            reason3250 = finalReason3250
        )
    }

    private fun buildGreenCoverageSeedBox3250(
        eyeLabel3250: String,
        greenPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        greenEvidencePolysForFit3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filGeomLocal3250: List<PointF>,
        roiW3250: Int,
        roiH3250: Int,
        filHboxMm3250: Double,
        filVboxMm3250: Double,
        pxPerMmGuess3250: Float,
        pupilLocal3250: PointF?,
        eyeHardMaskU83250: ByteArray?
    ): ObservedRimSeedBox3250 {
        val greenPts3250 = greenPolys3250.flatMap { it.pointsLocal }
        val fitEvidencePolys3250 = greenEvidencePolysForFit3250.ifEmpty { greenPolys3250 }
        val fitEvidencePts3250 = fitEvidencePolys3250.flatMap { it.pointsLocal }
        val filBox3250 = bboxOf3250(filGeomLocal3250)
        val greenBox3250 = bboxOf3250(greenPts3250)
        val hboxMm3250 = filHboxMm3250.toFloat().takeIf { it.isFinite() && it > 1f } ?: 55f
        val vboxMm3250 = filVboxMm3250.toFloat().takeIf { it.isFinite() && it > 1f } ?: 45f
        if (fitEvidencePts3250.size < 8 || filGeomLocal3250.size < 8 || filBox3250 == null || filBox3250.width() <= 1f) {
            val fallbackBox3250 = filBox3250 ?: RectF(roiW3250 * 0.25f, roiH3250 * 0.25f, roiW3250 * 0.75f, roiH3250 * 0.75f)
            val fallbackCenter3250 = PointF(fallbackBox3250.centerX(), fallbackBox3250.centerY())
            Log.d(
                TAG,
                "GREEN_FIL_SEED3250[$eyeLabel3250] valid=false reason=insufficient_green_or_fil " +
                    "greenPts=${greenPts3250.size} fitEvidencePts=${fitEvidencePts3250.size} filPts=${filGeomLocal3250.size}"
            )
            return ObservedRimSeedBox3250(
                filLocal3250 = filGeomLocal3250,
                observedSeedBox3250 = fallbackBox3250,
                searchWindow3250 = fallbackBox3250,
                center3250 = fallbackCenter3250,
                pxPerMmSeed3250 = Float.NaN,
                source3250 = "green_principal_inner_seed",
                seedEvidencePolys3250 = emptyList(),
                rimStructuralPolys3250 = 0,
                insideWindow3250 = 0,
                outsideRejected3250 = 0,
                seedScaleSource3250 = "no_green_width",
                officialScaleSource3250 = "no_scale_authority",
                metricOfficial3250 = false,
                fitDx3250 = 0f,
                fitDy3250 = 0f,
                fitRotDeg3250 = 0f,
                fitScaleDelta3250 = 1f,
                fitScore3250 = 0f,
                fitCoverage3250 = 0f,
                fitMedianDist3250 = 999f,
                fitP90Dist3250 = 999f,
                seedValid3250 = false,
                rejectReason3250 = "insufficient_green_or_fil"
            )
        }
        if (greenPts3250.size < 8 || greenBox3250 == null) {
            val fallbackCenter3250 = PointF(filBox3250.centerX(), filBox3250.centerY())
            Log.d(
                TAG,
                "GREEN_FIL_SEED3250[$eyeLabel3250] valid=false source=fil_geometry_pxmm_guess_seed " +
                    "reason=no_principal_width_green greenPolys=${greenPolys3250.size} greenPts=${greenPts3250.size} " +
                    "fitEvidencePolys=${fitEvidencePolys3250.size} fitEvidencePts=${fitEvidencePts3250.size} " +
                    "pxmm=${fmt33250(pxPerMmGuess3250)} scale=1.000 oldPath=false"
            )
            return ObservedRimSeedBox3250(
                filLocal3250 = filGeomLocal3250,
                observedSeedBox3250 = filBox3250,
                searchWindow3250 = filBox3250,
                center3250 = fallbackCenter3250,
                pxPerMmSeed3250 = pxPerMmGuess3250,
                source3250 = "fil_geometry_pxmm_guess_seed",
                seedEvidencePolys3250 = fitEvidencePolys3250,
                rimStructuralPolys3250 = fitEvidencePolys3250.size,
                insideWindow3250 = fitEvidencePolys3250.size,
                outsideRejected3250 = 0,
                seedScaleSource3250 = "pxmm_guess_no_principal_width",
                officialScaleSource3250 = "no_scale_authority",
                metricOfficial3250 = false,
                fitDx3250 = 0f,
                fitDy3250 = 0f,
                fitRotDeg3250 = 0f,
                fitScaleDelta3250 = 1f,
                fitScore3250 = 0f,
                fitCoverage3250 = 0f,
                fitMedianDist3250 = 999f,
                fitP90Dist3250 = 999f,
                seedValid3250 = false,
                rejectReason3250 = "no_principal_width_green"
            )
        }
        data class WidthScan3250(val y3250: Float, val left3250: Float, val right3250: Float, val width3250: Float)
        var bestScan3250: WidthScan3250? = null
        val yMin3250 = max(0f, greenBox3250.top)
        val yMax3250 = min(roiH3250.toFloat() - 1f, greenBox3250.bottom)
        var y3250 = yMin3250
        while (y3250 <= yMax3250) {
            val xs3250 = greenPts3250
                .asSequence()
                .filter { abs(it.y - y3250) <= 3f }
                .map { it.x }
                .filter { it.isFinite() }
                .sorted()
                .toList()
            if (xs3250.size >= 4) {
                val left3250 = percentileFloat3250(xs3250, 0.05f)
                val right3250 = percentileFloat3250(xs3250, 0.95f)
                val width3250 = right3250 - left3250
                if (width3250 > 8f && (bestScan3250 == null || width3250 > bestScan3250.width3250)) {
                    bestScan3250 = WidthScan3250(y3250, left3250, right3250, width3250)
                }
            }
            y3250 += 3f
        }
        val scan3250 = bestScan3250 ?: WidthScan3250(
            y3250 = greenBox3250.centerY(),
            left3250 = greenBox3250.left,
            right3250 = greenBox3250.right,
            width3250 = greenBox3250.width()
        )
        val expectedWidthPx3250 = (hboxMm3250 * pxPerMmGuess3250)
            .takeIf { it.isFinite() && it > 1f }
            ?: filBox3250.width()
        val widthRatio3250 = scan3250.width3250 / expectedWidthPx3250.coerceAtLeast(1f)
        val overlapEyeMask3250 = greenMaskOverlapRatio3250(
            points3250 = greenPts3250,
            maskU83250 = eyeHardMaskU83250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250
        )
        val medianDistToPupil3250 = pupilLocal3250?.let { pupil3250 ->
            medianFloat3250(greenPts3250.map { distPoints3250(it, pupil3250) })
        } ?: Float.NaN
        val medianY3250 = medianFloat3250(greenPts3250.map { it.y })
        val eyeLikeY3250 = pupilLocal3250?.let { pupil3250 ->
            abs(medianY3250 - pupil3250.y) <= max(22f, roiH3250 * 0.11f)
        } ?: false
        val bboxInsideEyeBand3250 = pupilLocal3250?.let { pupil3250 ->
            greenBox3250.left >= pupil3250.x - expectedWidthPx3250 * 0.55f &&
                greenBox3250.right <= pupil3250.x + expectedWidthPx3250 * 0.55f &&
                greenBox3250.top >= pupil3250.y - roiH3250 * 0.30f &&
                greenBox3250.bottom <= pupil3250.y + roiH3250 * 0.30f
        } ?: false
        val enoughLateralSupport3250 =
            greenBox3250.left <= roiW3250 * 0.30f && greenBox3250.right >= roiW3250 * 0.70f
        val singleArcInsideEye3250 =
            greenPolys3250.size == 1 &&
                (overlapEyeMask3250 >= 0.18f || eyeLikeY3250 || bboxInsideEyeBand3250) &&
                !enoughLateralSupport3250
        val guardAccepted3250 = widthRatio3250 >= 0.70f && !singleArcInsideEye3250
        val guardReason3250 = when {
            widthRatio3250 < 0.70f -> "principal_inner_width_too_small"
            singleArcInsideEye3250 -> "single_arc_inside_eye_lid_shadow"
            else -> "ok"
        }
        Log.d(
            TAG,
            "GREEN_FIL_SEED_GUARD3250[$eyeLabel3250] observedWidthPx=${fmt13250(scan3250.width3250)} " +
                "expectedWidthPx=${fmt13250(expectedWidthPx3250)} widthRatio=${fmt33250(widthRatio3250)} " +
                "principalInnerPolys=${greenPolys3250.size} fitEvidencePolys=${fitEvidencePolys3250.size} " +
                "fitEvidencePts=${fitEvidencePts3250.size} overlapEyeMask=${fmt33250(overlapEyeMask3250)} " +
                "medianDistToPupil=${fmt13250(medianDistToPupil3250)} accepted=$guardAccepted3250 reason=$guardReason3250"
        )
        if (!guardAccepted3250) {
            val fallbackCenter3250 = PointF(filBox3250.centerX(), filBox3250.centerY())
            Log.d(
                TAG,
                "GREEN_FIL_SEED3250[$eyeLabel3250] valid=false source=fil_geometry_pxmm_guess_seed " +
                    "reason=$guardReason3250 greenPolys=${greenPolys3250.size} greenPts=${greenPts3250.size} " +
                    "fitEvidencePolys=${fitEvidencePolys3250.size} fitEvidencePts=${fitEvidencePts3250.size} " +
                    "width=${fmt13250(scan3250.width3250)} expectedWidth=${fmt13250(expectedWidthPx3250)} " +
                    "pxmm=${fmt33250(pxPerMmGuess3250)} scale=1.000 oldPath=false"
            )
            return ObservedRimSeedBox3250(
                filLocal3250 = filGeomLocal3250,
                observedSeedBox3250 = filBox3250,
                searchWindow3250 = filBox3250,
                center3250 = fallbackCenter3250,
                pxPerMmSeed3250 = pxPerMmGuess3250,
                source3250 = "fil_geometry_pxmm_guess_seed",
                seedEvidencePolys3250 = fitEvidencePolys3250,
                rimStructuralPolys3250 = fitEvidencePolys3250.size,
                insideWindow3250 = fitEvidencePolys3250.size,
                outsideRejected3250 = 0,
                seedScaleSource3250 = "pxmm_guess_guarded",
                officialScaleSource3250 = "no_scale_authority",
                metricOfficial3250 = false,
                fitDx3250 = 0f,
                fitDy3250 = 0f,
                fitRotDeg3250 = 0f,
                fitScaleDelta3250 = 1f,
                fitScore3250 = 0f,
                fitCoverage3250 = 0f,
                fitMedianDist3250 = 999f,
                fitP90Dist3250 = 999f,
                seedValid3250 = false,
                rejectReason3250 = guardReason3250
            )
        }
        val pxmm3250 = scan3250.width3250 / hboxMm3250
        val targetCenter3250 = PointF((scan3250.left3250 + scan3250.right3250) * 0.5f, scan3250.y3250)
        val filCenter3250 = PointF(filBox3250.centerX(), filBox3250.centerY())
        val scale3250 = scan3250.width3250 / filBox3250.width().coerceAtLeast(1f)
        val filSeed3250 = filGeomLocal3250.map { p3250 ->
            PointF(
                targetCenter3250.x + (p3250.x - filCenter3250.x) * scale3250,
                targetCenter3250.y + (p3250.y - filCenter3250.y) * scale3250
            )
        }
        val seedBox3250 = bboxOf3250(filSeed3250) ?: RectF(
            targetCenter3250.x - scan3250.width3250 * 0.5f,
            targetCenter3250.y - vboxMm3250 * pxmm3250 * 0.5f,
            targetCenter3250.x + scan3250.width3250 * 0.5f,
            targetCenter3250.y + vboxMm3250 * pxmm3250 * 0.5f
        )
        val search3250 = RectF(
            max(0f, seedBox3250.left - 16f),
            max(0f, seedBox3250.top - 16f),
            min(roiW3250.toFloat(), seedBox3250.right + 16f),
            min(roiH3250.toFloat(), seedBox3250.bottom + 16f)
        )
        Log.d(
            TAG,
            "GREEN_FIL_SEED3250[$eyeLabel3250] valid=true source=principal_inner_width_seed " +
                "greenPolys=${greenPolys3250.size} greenPts=${greenPts3250.size} yScan=${fmt13250(scan3250.y3250)} " +
                "fitEvidencePolys=${fitEvidencePolys3250.size} fitEvidencePts=${fitEvidencePts3250.size} " +
                "left=${fmt13250(scan3250.left3250)} right=${fmt13250(scan3250.right3250)} width=${fmt13250(scan3250.width3250)} " +
                "hboxMm=${fmt13250(hboxMm3250)} pxmm=${fmt33250(pxmm3250)} scale=${fmt33250(scale3250)} " +
                "center=${formatPointF3250(targetCenter3250)} oldPath=false"
        )
        return ObservedRimSeedBox3250(
            filLocal3250 = filSeed3250,
            observedSeedBox3250 = seedBox3250,
            searchWindow3250 = search3250,
            center3250 = targetCenter3250,
            pxPerMmSeed3250 = pxmm3250,
            source3250 = "green_principal_inner_width_seed",
            seedEvidencePolys3250 = fitEvidencePolys3250,
            rimStructuralPolys3250 = fitEvidencePolys3250.size,
            insideWindow3250 = fitEvidencePolys3250.size,
            outsideRejected3250 = 0,
            seedScaleSource3250 = "principal_inner_max_width",
            officialScaleSource3250 = "green_to_fil_coverage_fit_3250",
            metricOfficial3250 = false,
            fitDx3250 = 0f,
            fitDy3250 = 0f,
            fitRotDeg3250 = 0f,
            fitScaleDelta3250 = scale3250,
            fitScore3250 = 0f,
            fitCoverage3250 = 0f,
            fitMedianDist3250 = 999f,
            fitP90Dist3250 = 999f,
            seedValid3250 = true,
            rejectReason3250 = "ok"
        )
    }

    private fun greenFitToPolyArcResult3250(
        fit3250: GreenToFilFitResult3250,
        eyeLabel3250: DnpEyeLabel3250
    ): PolyArcFilFit3250.Result3250 {
        val localBox3250 = bboxOf3250(fit3250.ptsLocal3250) ?: RectF()
        val globalPts3250 = fit3250.ptsGlobal3250
        val globalBox3250 = bboxOf3250(globalPts3250) ?: RectF()
        val metricValid3250 = fit3250.valid3250 && fit3250.pxmm3250.isFinite() && fit3250.pxmm3250 > 1e-6f
        val final3250 = PolyArcFilFit3250.FinalFilFit3250(
            eye3250 = eyeLabel3250.wireName3250,
            fittedFilLocal3250 = fit3250.ptsLocal3250,
            fittedFilGlobal3250 = globalPts3250,
            bboxLocal3250 = localBox3250,
            bboxGlobal3250 = globalBox3250,
            centerLocal3250 = PointF(localBox3250.centerX(), localBox3250.centerY()),
            centerGlobal3250 = PointF(globalBox3250.centerX(), globalBox3250.centerY()),
            dx3250 = fit3250.dx3250,
            dy3250 = fit3250.dy3250,
            rotDeg3250 = fit3250.rotDeg3250,
            scale3250 = fit3250.scale3250,
            pxPerMm3250 = fit3250.pxmm3250,
            score3250 = fit3250.score3250,
            valid3250 = metricValid3250,
            reason3250 = fit3250.reason3250,
            metricValid3250 = metricValid3250,
            source3250 = "green_to_fil_coverage_fit_3250"
        )
        return PolyArcFilFit3250.Result3250(
            dx3250 = fit3250.dx3250,
            dy3250 = fit3250.dy3250,
            thetaDeg3250 = fit3250.rotDeg3250,
            score3250 = fit3250.score3250,
            supportGlobal3250 = fit3250.greenToFilCoverage3250,
            supportTop3250 = 0f,
            supportBottom3250 = 0f,
            supportNasal3250 = 0f,
            supportTemporal3250 = 0f,
            medianDist3250 = fit3250.medianGreenToFilDist3250,
            p90Dist3250 = fit3250.p90GreenToFilDist3250,
            maxGapDeg3250 = 0f,
            accepted3250 = metricValid3250,
            partial3250 = false,
            reason3250 = fit3250.reason3250,
            fittedFilLocal3250 = fit3250.ptsLocal3250,
            samples3250 = emptyList(),
            finalFilFit3250 = final3250
        )
    }

    private fun irisRadialFitToEyeFitResult3250(
        result3250: IrisRadialHole3250.IrisRadialHoleResult3250,
        eyeLabel3250: DnpEyeLabel3250,
        roiLeft3250: Float,
        roiTop3250: Float,
        pxmmSeed3250: Float
    ): EyeFitResult3250? {
        val suggestion3250 = result3250.placedFilSuggestion ?: return null
        if (suggestion3250.ptsLocal3250.size < 8) return null
        val localBox3250 = bboxOf3250(suggestion3250.ptsLocal3250) ?: RectF()
        val globalPts3250 = suggestion3250.ptsLocal3250.map { p3250 ->
            PointF(p3250.x + roiLeft3250, p3250.y + roiTop3250)
        }
        val globalBox3250 = bboxOf3250(globalPts3250) ?: RectF()
        val pxmm3250 = pxmmSeed3250.takeIf { it.isFinite() && it > 1e-6f } ?: Float.NaN
        val metricDrawable3250 = pxmm3250.isFinite() && pxmm3250 > 1e-6f
        val source3250 = "iris_radial_hole_active_3250"
        val state3250 = when {
            result3250.passStructural -> DnpFitState3250.VALID_FIT
            suggestion3250.fitValid3250 -> DnpFitState3250.INVALID_BUT_DRAWABLE
            else -> DnpFitState3250.NO_FIT_ESTIMATE
        }
        val final3250 = PolyArcFilFit3250.FinalFilFit3250(
            eye3250 = eyeLabel3250.wireName3250,
            fittedFilLocal3250 = suggestion3250.ptsLocal3250,
            fittedFilGlobal3250 = globalPts3250,
            bboxLocal3250 = localBox3250,
            bboxGlobal3250 = globalBox3250,
            centerLocal3250 = PointF(localBox3250.centerX(), localBox3250.centerY()),
            centerGlobal3250 = PointF(globalBox3250.centerX(), globalBox3250.centerY()),
            dx3250 = suggestion3250.dx3250,
            dy3250 = suggestion3250.dy3250,
            rotDeg3250 = suggestion3250.rotDeg3250,
            scale3250 = suggestion3250.scale3250,
            pxPerMm3250 = pxmm3250,
            score3250 = suggestion3250.coverageLike3250,
            valid3250 = suggestion3250.fitValid3250,
            reason3250 = suggestion3250.reason3250,
            metricValid3250 = result3250.passStructural && metricDrawable3250,
            source3250 = source3250
        )
        val totalSupports3250 = max(1, result3250.acceptedInnerPts.size)
        val fitResult3250 = PolyArcFilFit3250.Result3250(
            dx3250 = suggestion3250.dx3250,
            dy3250 = suggestion3250.dy3250,
            thetaDeg3250 = suggestion3250.rotDeg3250,
            score3250 = suggestion3250.coverageLike3250,
            supportGlobal3250 = suggestion3250.coverageLike3250,
            supportTop3250 = result3250.sectorSupports.topSupport.toFloat() / totalSupports3250.toFloat(),
            supportBottom3250 = result3250.sectorSupports.bottomSupport.toFloat() / totalSupports3250.toFloat(),
            supportNasal3250 = result3250.sectorSupports.nasalSupport.toFloat() / totalSupports3250.toFloat(),
            supportTemporal3250 = result3250.sectorSupports.temporalSupport.toFloat() / totalSupports3250.toFloat(),
            medianDist3250 = suggestion3250.medianResidual3250,
            p90Dist3250 = suggestion3250.p90Residual3250,
            maxGapDeg3250 = 0f,
            accepted3250 = result3250.passStructural,
            partial3250 = !result3250.passStructural,
            reason3250 = suggestion3250.reason3250,
            fittedFilLocal3250 = suggestion3250.ptsLocal3250,
            samples3250 = emptyList(),
            finalFilFit3250 = final3250
        )
        return EyeFitResult3250(
            eyeLabel3250 = eyeLabel3250,
            state3250 = state3250,
            result3250 = fitResult3250,
            finalFit3250 = final3250,
            drawableLocal3250 = suggestion3250.ptsLocal3250,
            metricGlobal3250 = globalPts3250,
            metricAllowed3250 = result3250.passStructural && metricDrawable3250,
            pxPerMm3250 = pxmm3250.takeIf { metricDrawable3250 },
            source3250 = source3250,
            reason3250 = "${suggestion3250.reason3250}; metricStatus=${result3250.metricStatus}; structural=${result3250.reason}"
        )
    }

    private fun downsamplePoints3250(points3250: List<PointF>, max3250: Int): List<PointF> {
        if (points3250.size <= max3250) return points3250
        val step3250 = max(1, points3250.size / max3250)
        return points3250.filterIndexed { idx3250, _ -> idx3250 % step3250 == 0 }.take(max3250)
    }

    private fun greenMaskOverlapRatio3250(
        points3250: List<PointF>,
        maskU83250: ByteArray?,
        roiW3250: Int,
        roiH3250: Int
    ): Float {
        if (points3250.isEmpty() || maskU83250 == null || maskU83250.size < roiW3250 * roiH3250) return 0f
        var hit3250 = 0
        var total3250 = 0
        points3250.forEach { p3250 ->
            val x3250 = p3250.x.roundToInt()
            val y3250 = p3250.y.roundToInt()
            if (x3250 !in 0 until roiW3250 || y3250 !in 0 until roiH3250) return@forEach
            total3250++
            val idx3250 = y3250 * roiW3250 + x3250
            if ((maskU83250[idx3250].toInt() and 0xFF) != 0) hit3250++
        }
        return if (total3250 <= 0) 0f else hit3250.toFloat() / total3250.toFloat()
    }

    private fun dumpGreenToFilMicroFit3250(
        ctx: Context,
        grayRoiU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        roiRectGlobal3250: android.graphics.Rect,
        observedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        seedPts3250: List<PointF>,
        fitPts3250: List<PointF>,
        correspondence3250: DebugPieceInHole3250.CorrespondenceResult3250,
        eyeLabel3250: String,
        valid3250: Boolean,
        reason3250: String,
        name3250: String
    ) {
        val n3250 = roiW3250 * roiH3250
        if (roiW3250 <= 0 || roiH3250 <= 0 || grayRoiU83250.size < n3250) {
            Log.d(TAG, "GREEN_TO_FIL_MICRO_FIT_DUMP3250[$eyeLabel3250] skipped=true reason=invalid_gray_roi name=$name3250")
            return
        }
        val bmp3250 = Bitmap.createBitmap(roiW3250, roiH3250, Bitmap.Config.ARGB_8888)
        val px3250 = IntArray(n3250)
        for (i3250 in 0 until n3250) {
            val g3250 = grayRoiU83250[i3250].toInt() and 0xFF
            px3250[i3250] = Color.argb(255, g3250, g3250, g3250)
        }
        bmp3250.setPixels(px3250, 0, roiW3250, 0, 0, roiW3250, roiH3250)
        val c3250 = Canvas(bmp3250)
        val pGreen3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 255, 0)
            style = Paint.Style.STROKE
            strokeWidth = 3f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pSeed3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 230, 255)
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pRed3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 30, 30)
            style = Paint.Style.STROKE
            strokeWidth = 3f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pCorr3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(185, 255, 245, 190)
            style = Paint.Style.STROKE
            strokeWidth = 1f
            strokeCap = Paint.Cap.ROUND
        }
        val observedLocal3250 = observedPolys3250.mapNotNull { poly3250 ->
            normalizePointsToRoiLocal3250(
                pts3250 = poly3250.pointsLocal,
                roiRectGlobal3250 = roiRectGlobal3250,
                roiW3250 = roiW3250,
                roiH3250 = roiH3250
            ).takeIf { it.size >= 2 }
        }
        val seedLocal3250 = auditPointsToRoiLocal3250(
            pts3250 = seedPts3250,
            roiRectGlobal3250 = roiRectGlobal3250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250
        ).pointsLocal3250
        val fitLocal3250 = auditPointsToRoiLocal3250(
            pts3250 = fitPts3250,
            roiRectGlobal3250 = roiRectGlobal3250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250
        ).pointsLocal3250
        observedLocal3250.forEach { drawPolylineLocal3250(c3250, it, pGreen3250) }
        if (seedLocal3250.size >= 2) drawPolylineLocal3250(c3250, seedLocal3250, pSeed3250)
        if (fitLocal3250.size >= 2) drawPolylineLocal3250(c3250, fitLocal3250, pRed3250)
        val corrPairSource3250 = correspondence3250.pairs3250.filter { it.dist3250 <= 30f }
        val corrPairStep3250 = max(1, corrPairSource3250.size / 110)
        val corrPairs3250 =
            if (corrPairSource3250.size <= 110) corrPairSource3250
            else corrPairSource3250.filterIndexed { idx3250, _ -> idx3250 % corrPairStep3250 == 0 }.take(110)
        corrPairs3250.forEach { pair3250 ->
            c3250.drawLine(
                pair3250.greenPoint3250.x,
                pair3250.greenPoint3250.y,
                pair3250.filPoint3250.x,
                pair3250.filPoint3250.y,
                pCorr3250
            )
            if (!pair3250.usedForFit3250) {
                c3250.drawCircle(pair3250.greenPoint3250.x, pair3250.greenPoint3250.y, 2.5f, pCorr3250)
            }
        }
        if (fitLocal3250.size >= 2) drawPolylineLocal3250(c3250, fitLocal3250, pRed3250)
        EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(context = ctx, bitmap = bmp3250, name = name3250)
        Log.d(
            TAG,
            "GREEN_TO_FIL_MICRO_FIT_DUMP3250[$eyeLabel3250] name=$name3250 " +
                "greenPolys=${observedLocal3250.size} cyanSeedPts=${seedLocal3250.size} redFilPts=${fitLocal3250.size} corrPairs=${corrPairs3250.size} " +
                "source=green_to_fil_micro_fit visual=green_observed_cyan_seed_red_final_corr_final_only valid=$valid3250 reason=$reason3250"
        )
    }

    private fun dumpFilSeedOnEdge3250(
        ctx: Context,
        grayRoiU83250: ByteArray,
        edgeU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        roiRectGlobal3250: android.graphics.Rect,
        filGlobal3250: List<PointF>,
        centerGlobal3250: PointF?,
        bboxGlobal3250: RectF?,
        eyeLabel3250: String,
        name3250: String
    ) {
        val n3250 = roiW3250 * roiH3250
        if (roiW3250 <= 0 || roiH3250 <= 0 || grayRoiU83250.size < n3250 || edgeU83250.size < n3250) {
            DnpDebugStageDumper3250.dumpStage3250(
                label3250 = "FIL_INNER_SCALE_SEED_ON_EDGE_SKIP3250",
                eyeLabel3250 = eyeLabel3250,
                source3250 = "FIL_INITIAL_FROM_SEED",
                reason3250 = "invalid_input",
                hasFit3250 = false,
                usesParserSeed3250 = true,
                usesFinalFit3250 = false,
                seedValidated3250 = "false",
                name3250 = name3250
            )
            return
        }
        val bmp3250 = bitmapFromGray3250(grayRoiU83250, roiW3250, roiH3250)
        val c3250 = Canvas(bmp3250)
        drawEdgePoints3250(c3250, edgeU83250, roiW3250, roiH3250)

        val pHalo3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pFil3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 90, 255)
            style = Paint.Style.STROKE
            strokeWidth = 3f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pBox3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 90, 255)
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        val pCenter3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }

        val filLocal3250 = normalizePointsToRoiLocal3250(filGlobal3250, roiRectGlobal3250, roiW3250, roiH3250)
        drawPolylineLocal3250(c3250, filLocal3250, pHalo3250)
        drawPolylineLocal3250(c3250, filLocal3250, pFil3250)
        bboxGlobal3250?.let { rect3250 ->
            val local3250 = RectF(
                rect3250.left - roiRectGlobal3250.left,
                rect3250.top - roiRectGlobal3250.top,
                rect3250.right - roiRectGlobal3250.left,
                rect3250.bottom - roiRectGlobal3250.top
            )
            c3250.drawRect(local3250, pBox3250)
        }
        centerGlobal3250
            ?.let { normalizePointToRoiLocal3250(it, roiRectGlobal3250, roiW3250, roiH3250) }
            ?.let { c3250.drawCircle(it.x, it.y, 4f, pCenter3250) }

        DnpDebugStageDumper3250.dumpStage3250(
            label3250 = "FIL_INNER_SCALE_SEED_ON_EDGE_DUMP3250",
            eyeLabel3250 = eyeLabel3250,
            source3250 = "FIL_INITIAL_FROM_SEED",
            reason3250 = "render_contract",
            hasFit3250 = false,
            usesParserSeed3250 = true,
            usesFinalFit3250 = false,
            seedValidated3250 = "false",
            name3250 = name3250,
            filPts3250 = filLocal3250.size
        )
        EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(context = ctx, bitmap = bmp3250, name = name3250)
    }

    private fun dumpEdgeVsAgujero3250(
        ctx: Context,
        grayRoiU83250: ByteArray,
        edgeU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        roiRectGlobal3250: android.graphics.Rect,
        observedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filGlobal3250: List<PointF>,
        eyeLabel3250: String,
        name3250: String
    ) {
        val n3250 = roiW3250 * roiH3250
        if (roiW3250 <= 0 || roiH3250 <= 0 || grayRoiU83250.size < n3250 || edgeU83250.size < n3250) {
            Log.d(TAG, "EDGE_VS_AGUJERO_SKIP3250[$eyeLabel3250] reason=invalid_input name=$name3250")
            return
        }
        val bmp3250 = bitmapFromGray3250(grayRoiU83250, roiW3250, roiH3250)
        val c3250 = Canvas(bmp3250)
        drawEdgePoints3250(c3250, edgeU83250, roiW3250, roiH3250)

        val pHalo3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pAgujero3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 255, 0)
            style = Paint.Style.STROKE
            strokeWidth = 3f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pFil3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 90, 255)
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        val observedLocal3250 = observedPolys3250.mapNotNull { poly3250 ->
            normalizePointsToRoiLocal3250(
                pts3250 = poly3250.pointsLocal,
                roiRectGlobal3250 = roiRectGlobal3250,
                roiW3250 = roiW3250,
                roiH3250 = roiH3250
            ).takeIf { it.size >= 2 }
        }
        observedLocal3250.forEach { drawPolylineLocal3250(c3250, it, pHalo3250) }
        observedLocal3250.forEach { drawPolylineLocal3250(c3250, it, pAgujero3250) }
        drawPolylineLocal3250(
            c3250,
            normalizePointsToRoiLocal3250(filGlobal3250, roiRectGlobal3250, roiW3250, roiH3250),
            pFil3250
        )

        EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(context = ctx, bitmap = bmp3250, name = name3250)
    }

    private fun dumpPrincipalInnerAudit3250(
        ctx: Context,
        grayRoiU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        roiRectGlobal3250: android.graphics.Rect,
        principalPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        fitEvidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filSeedLocal3250: List<PointF>,
        expectedWidthPx3250: Float,
        eyeLabel3250: String,
        name3250: String
    ) {
        val n3250 = roiW3250 * roiH3250
        if (roiW3250 <= 0 || roiH3250 <= 0 || grayRoiU83250.size < n3250) {
            Log.d(TAG, "PRINCIPAL_INNER_AUDIT3250[$eyeLabel3250] skipped=true reason=invalid_gray_roi")
            return
        }

        val principalLocalPolys3250 = principalPolys3250.mapNotNull { poly3250 ->
            normalizePointsToRoiLocal3250(
                pts3250 = poly3250.pointsLocal,
                roiRectGlobal3250 = roiRectGlobal3250,
                roiW3250 = roiW3250,
                roiH3250 = roiH3250
            ).takeIf { it.size >= 2 }
        }
        val fitEvidenceLocalPolys3250 = fitEvidencePolys3250.mapNotNull { poly3250 ->
            normalizePointsToRoiLocal3250(
                pts3250 = poly3250.pointsLocal,
                roiRectGlobal3250 = roiRectGlobal3250,
                roiW3250 = roiW3250,
                roiH3250 = roiH3250
            ).takeIf { it.size >= 2 }
        }
        val principalPts3250 = principalLocalPolys3250.flatten()
        val fitEvidencePts3250 = fitEvidenceLocalPolys3250.flatten()
        val principalBox3250 = bboxOf3250(principalPts3250)
        val principalMinX3250 = principalBox3250?.left ?: Float.NaN
        val principalMaxX3250 = principalBox3250?.right ?: Float.NaN
        val principalWidthPx3250 = principalBox3250?.width() ?: Float.NaN
        val expectedSafe3250 = expectedWidthPx3250.takeIf { it.isFinite() && it > 1f } ?: Float.NaN
        val widthRatio3250 =
            if (principalWidthPx3250.isFinite() && expectedSafe3250.isFinite()) principalWidthPx3250 / expectedSafe3250
            else Float.NaN
        val authorityCandidate3250 = widthRatio3250.isFinite() && widthRatio3250 >= 0.90f && widthRatio3250 <= 1.10f
        val reason3250 = when {
            principalPts3250.isEmpty() -> "no_principal_inner_points"
            !expectedSafe3250.isFinite() -> "no_expected_fil_width"
            authorityCandidate3250 -> "ok"
            else -> "principal_width_outside_fil_ratio"
        }

        Log.d(
            TAG,
            "PRINCIPAL_INNER_AUDIT3250[$eyeLabel3250] principalPolys=${principalLocalPolys3250.size} " +
                "principalPts=${principalPts3250.size} principalMinX=${fmt13250(principalMinX3250)} " +
                "principalMaxX=${fmt13250(principalMaxX3250)} principalWidthPx=${fmt13250(principalWidthPx3250)} " +
                "expectedWidthPx=${fmt13250(expectedSafe3250)} widthRatio=${fmt33250(widthRatio3250)} " +
                "fitEvidencePolys=${fitEvidenceLocalPolys3250.size} fitEvidencePts=${fitEvidencePts3250.size} " +
                "authorityCandidate=$authorityCandidate3250 reason=$reason3250"
        )

        val bmp3250 = bitmapFromGray3250(grayRoiU83250, roiW3250, roiH3250)
        val c3250 = Canvas(bmp3250)
        val pFitEvidence3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(170, 120, 255, 120)
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pFil3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 35, 35)
            style = Paint.Style.STROKE
            strokeWidth = 2.6f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pPrincipalHalo3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 8f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pPrincipal3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 0, 220)
            style = Paint.Style.STROKE
            strokeWidth = 5.2f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pExpected3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            strokeCap = Paint.Cap.ROUND
        }
        val pTextShadow3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.FILL
            textSize = 16f
            strokeWidth = 4f
        }
        val pTextPrincipal3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 0, 220)
            style = Paint.Style.FILL
            textSize = 16f
        }
        val pTextExpected3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
            textSize = 16f
        }

        fitEvidenceLocalPolys3250.forEach { drawPolylineLocal3250(c3250, it, pFitEvidence3250) }
        drawPolylineLocal3250(c3250, filSeedLocal3250, pFil3250)
        principalLocalPolys3250.forEach { drawPolylineLocal3250(c3250, it, pPrincipalHalo3250) }
        principalLocalPolys3250.forEach { drawPolylineLocal3250(c3250, it, pPrincipal3250) }

        if (principalBox3250 != null && expectedSafe3250.isFinite()) {
            val centerX3250 = principalBox3250.centerX().coerceIn(0f, roiW3250.toFloat() - 1f)
            val principalLineY3250 = principalBox3250.centerY().coerceIn(12f, roiH3250.toFloat() - 28f)
            val expectedLineY3250 = (principalLineY3250 + 20f).coerceIn(14f, roiH3250.toFloat() - 8f)
            val expectedHalf3250 = expectedSafe3250 * 0.5f
            val expectedLeft3250 = (centerX3250 - expectedHalf3250).coerceIn(0f, roiW3250.toFloat() - 1f)
            val expectedRight3250 = (centerX3250 + expectedHalf3250).coerceIn(0f, roiW3250.toFloat() - 1f)
            val textX3250 = 6f
            val principalTextY3250 = (principalLineY3250 - 6f).coerceIn(16f, roiH3250.toFloat() - 30f)
            val expectedTextY3250 = (expectedLineY3250 + 16f).coerceIn(32f, roiH3250.toFloat() - 8f)
            val principalText3250 =
                "principalInner W=${fmt13250(principalWidthPx3250)}px / expected=${fmt13250(expectedSafe3250)}px / ratio=${fmt33250(widthRatio3250)}"
            val expectedText3250 = "FIL expected W=${fmt13250(expectedSafe3250)}px"

            c3250.drawLine(principalMinX3250, principalLineY3250, principalMaxX3250, principalLineY3250, pPrincipalHalo3250)
            c3250.drawLine(principalMinX3250, principalLineY3250, principalMaxX3250, principalLineY3250, pPrincipal3250)
            c3250.drawLine(expectedLeft3250, expectedLineY3250, expectedRight3250, expectedLineY3250, pExpected3250)
            c3250.drawText(principalText3250, textX3250 + 1f, principalTextY3250 + 1f, pTextShadow3250)
            c3250.drawText(principalText3250, textX3250, principalTextY3250, pTextPrincipal3250)
            c3250.drawText(expectedText3250, textX3250 + 1f, expectedTextY3250 + 1f, pTextShadow3250)
            c3250.drawText(expectedText3250, textX3250, expectedTextY3250, pTextExpected3250)
        }

        EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(context = ctx, bitmap = bmp3250, name = name3250)
    }

    private fun dumpPrincipalInnerSource3250(
        ctx: Context,
        edgeInputU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        allExtractedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        preSeedLinePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        principalPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        fitEvidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filSeedLocal3250: List<PointF>,
        centerLocal3250: PointF?,
        eyeLabel3250: String,
        name3250: String
    ) {
        val n3250 = roiW3250 * roiH3250
        if (roiW3250 <= 0 || roiH3250 <= 0 || edgeInputU83250.size < n3250) {
            Log.d(TAG, "LEGACY_PRINCIPAL_INNER_SOURCE_DISABLED3250[$eyeLabel3250] skipped=true reason=invalid_edge_input")
            return
        }

        val allLocalPolys3250 = allExtractedPolys3250.mapNotNull { it.pointsLocal.takeIf { pts3250 -> pts3250.size >= 2 } }
        val preSeedLocalPolys3250 = preSeedLinePolys3250.mapNotNull { it.pointsLocal.takeIf { pts3250 -> pts3250.size >= 2 } }
        val principalLocalPolys3250 = principalPolys3250.mapNotNull { it.pointsLocal.takeIf { pts3250 -> pts3250.size >= 2 } }
        val fitEvidenceLocalPolys3250 = fitEvidencePolys3250.mapNotNull { it.pointsLocal.takeIf { pts3250 -> pts3250.size >= 2 } }

        val principalPts3250 = principalLocalPolys3250.flatten()
        val principalBox3250 = bboxOf3250(principalPts3250)
        val filBox3250 = bboxOf3250(filSeedLocal3250)
        val principalMinX3250 = principalBox3250?.left ?: Float.NaN
        val principalMaxX3250 = principalBox3250?.right ?: Float.NaN
        val principalWidthPx3250 = principalBox3250?.width() ?: Float.NaN
        val expectedLeftX3250 = filBox3250?.left ?: Float.NaN
        val expectedRightX3250 = filBox3250?.right ?: Float.NaN
        val expectedWidthPx3250 = filBox3250?.width() ?: Float.NaN
        val widthRatio3250 =
            if (principalWidthPx3250.isFinite() && expectedWidthPx3250.isFinite() && expectedWidthPx3250 > 1f) {
                principalWidthPx3250 / expectedWidthPx3250
            } else {
                Float.NaN
            }
        val selectedPrincipalPolyId3250 = findSelectedPrincipalPolyId3250(
            allExtractedPolys3250 = allExtractedPolys3250,
            principalPolys3250 = principalPolys3250
        )
        val principalArcLen3250 = principalPolys3250.sumOf { poly3250 ->
            val explicitLen3250 = poly3250.perimeterPx
            if (explicitLen3250.isFinite() && explicitLen3250 > 0.0) {
                explicitLen3250
            } else {
                polylineArcLen3250(poly3250.pointsLocal).toDouble()
            }
        }
        val principalRole3250 = when {
            principalPolys3250.isEmpty() -> "none"
            selectedPrincipalPolyId3250 >= 0 -> "inner_connectivity_selected_from_extract_polys"
            else -> "inner_connectivity_selected_not_found_in_extract_polys"
        }

        Log.d(
            TAG,
            "LEGACY_PRINCIPAL_INNER_SOURCE_DISABLED3250[$eyeLabel3250] " +
                "selectedPrincipalPolyId=$selectedPrincipalPolyId3250 " +
                "principalMinX=${fmt13250(principalMinX3250)} principalMaxX=${fmt13250(principalMaxX3250)} " +
                "principalWidthPx=${fmt13250(principalWidthPx3250)} expectedWidthPx=${fmt13250(expectedWidthPx3250)} " +
                "widthRatio=${fmt33250(widthRatio3250)} principalArcLen=${fmtD3250(principalArcLen3250)} " +
                "principalRole=$principalRole3250 fitEvidencePolyCount=${fitEvidencePolys3250.size} " +
                "preSeedPolyCount=${preSeedLinePolys3250.size}"
        )

        val bmp3250 = bitmapFromBinaryInput3250(edgeInputU83250, roiW3250, roiH3250)
        val c3250 = Canvas(bmp3250)
        val pAll3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(135, 185, 185, 185)
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pPreSeed3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 235, 255)
            style = Paint.Style.STROKE
            strokeWidth = 2.0f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pFitEvidence3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(35, 255, 80)
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pPrincipalHalo3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 7.0f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pPrincipal3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 235, 0)
            style = Paint.Style.STROKE
            strokeWidth = 4.5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pPrincipalBounds3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(45, 120, 255)
            style = Paint.Style.STROKE
            strokeWidth = 2.0f
        }
        val pExpectedBounds3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 0, 255)
            style = Paint.Style.STROKE
            strokeWidth = 2.0f
        }
        val pBox3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 235, 0)
            style = Paint.Style.STROKE
            strokeWidth = 2.2f
        }
        val pCenter3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val pTextShadow3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.FILL
            textSize = 14f
            strokeWidth = 4f
        }
        val pText3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
            textSize = 14f
        }

        allLocalPolys3250.forEach { drawPolylineLocal3250(c3250, it, pAll3250) }
        preSeedLocalPolys3250.forEach { drawPolylineLocal3250(c3250, it, pPreSeed3250) }
        fitEvidenceLocalPolys3250.forEach { drawPolylineLocal3250(c3250, it, pFitEvidence3250) }
        principalLocalPolys3250.forEach { drawPolylineLocal3250(c3250, it, pPrincipalHalo3250) }
        principalLocalPolys3250.forEach { drawPolylineLocal3250(c3250, it, pPrincipal3250) }

        if (principalMinX3250.isFinite()) {
            c3250.drawLine(principalMinX3250, 0f, principalMinX3250, roiH3250.toFloat(), pPrincipalBounds3250)
        }
        if (principalMaxX3250.isFinite()) {
            c3250.drawLine(principalMaxX3250, 0f, principalMaxX3250, roiH3250.toFloat(), pPrincipalBounds3250)
        }
        if (expectedLeftX3250.isFinite()) {
            c3250.drawLine(expectedLeftX3250, 0f, expectedLeftX3250, roiH3250.toFloat(), pExpectedBounds3250)
        }
        if (expectedRightX3250.isFinite()) {
            c3250.drawLine(expectedRightX3250, 0f, expectedRightX3250, roiH3250.toFloat(), pExpectedBounds3250)
        }
        principalBox3250?.let { c3250.drawRect(it, pBox3250) }
        centerLocal3250?.takeIf { isValidLocalPoint3250(it, roiW3250, roiH3250) }?.let {
            c3250.drawCircle(it.x, it.y, 4.5f, pCenter3250)
        }

        val lines3250 = listOf(
            "principalW=${fmt13250(principalWidthPx3250)} expectedW=${fmt13250(expectedWidthPx3250)} ratio=${fmt33250(widthRatio3250)}",
            "selectedPrincipalPolyId=$selectedPrincipalPolyId3250 principalCount=${principalPolys3250.size} fitEvidenceCount=${fitEvidencePolys3250.size}",
            "preSeedCount=${preSeedLinePolys3250.size} arcLen=${fmtD3250(principalArcLen3250)} role=$principalRole3250"
        )
        var y3250 = 18f
        for (line3250 in lines3250) {
            c3250.drawText(line3250, 7f, y3250 + 1f, pTextShadow3250)
            c3250.drawText(line3250, 6f, y3250, pText3250)
            y3250 += 16f
        }

        EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(context = ctx, bitmap = bmp3250, name = name3250)
    }

    private fun bitmapFromGray3250(grayRoiU83250: ByteArray, roiW3250: Int, roiH3250: Int): Bitmap {
        val bmp3250 = Bitmap.createBitmap(roiW3250, roiH3250, Bitmap.Config.ARGB_8888)
        val px3250 = IntArray(roiW3250 * roiH3250)
        for (i3250 in px3250.indices) {
            val g3250 = grayRoiU83250[i3250].toInt() and 0xFF
            px3250[i3250] = Color.argb(255, g3250, g3250, g3250)
        }
        bmp3250.setPixels(px3250, 0, roiW3250, 0, 0, roiW3250, roiH3250)
        return bmp3250
    }

    private fun bitmapFromBinaryInput3250(edgeU83250: ByteArray, roiW3250: Int, roiH3250: Int): Bitmap {
        val bmp3250 = Bitmap.createBitmap(roiW3250, roiH3250, Bitmap.Config.ARGB_8888)
        val px3250 = IntArray(roiW3250 * roiH3250)
        for (i3250 in px3250.indices) {
            val on3250 = (edgeU83250[i3250].toInt() and 0xFF) != 0
            px3250[i3250] = if (on3250) Color.rgb(58, 58, 58) else Color.BLACK
        }
        bmp3250.setPixels(px3250, 0, roiW3250, 0, 0, roiW3250, roiH3250)
        return bmp3250
    }

    private fun drawEdgePoints3250(
        canvas3250: Canvas,
        edgeU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int
    ) {
        val pEdge3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        for (y3250 in 0 until roiH3250) {
            for (x3250 in 0 until roiW3250) {
                val idx3250 = y3250 * roiW3250 + x3250
                if ((edgeU83250[idx3250].toInt() and 0xFF) != 0) {
                    canvas3250.drawPoint(x3250.toFloat(), y3250.toFloat(), pEdge3250)
                }
            }
        }
    }

    private fun normalizePointsToRoiLocal3250(
        pts3250: List<PointF>,
        roiRectGlobal3250: android.graphics.Rect,
        roiW3250: Int,
        roiH3250: Int
    ): List<PointF> {
        return pts3250.mapNotNull { normalizePointToRoiLocal3250(it, roiRectGlobal3250, roiW3250, roiH3250) }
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

    private data class RoiPointAudit3250(
        val rawN3250: Int,
        val fitLocalN3250: Int,
        val fitGlobalN3250: Int,
        val chosen3250: String,
        val pointsLocal3250: List<PointF>
    )

    private fun auditPointsToRoiLocal3250(
        pts3250: List<PointF>,
        roiRectGlobal3250: android.graphics.Rect,
        roiW3250: Int,
        roiH3250: Int
    ): RoiPointAudit3250 {
        val localPts3250 = pts3250
            .filter { isValidLocalPoint3250(it, roiW3250, roiH3250) }
            .map { PointF(it.x, it.y) }
        val globalToLocalPts3250 = pts3250
            .map { PointF(it.x - roiRectGlobal3250.left, it.y - roiRectGlobal3250.top) }
            .filter { isValidLocalPoint3250(it, roiW3250, roiH3250) }
        val chosen3250 = when {
            localPts3250.size >= 2 -> "local"
            globalToLocalPts3250.size >= 2 -> "globalToLocal"
            else -> "none"
        }
        return RoiPointAudit3250(
            rawN3250 = pts3250.size,
            fitLocalN3250 = localPts3250.size,
            fitGlobalN3250 = globalToLocalPts3250.size,
            chosen3250 = chosen3250,
            pointsLocal3250 = when (chosen3250) {
                "local" -> localPts3250
                "globalToLocal" -> globalToLocalPts3250
                else -> emptyList()
            }
        )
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

    private fun medianPoint3250(points3250: List<PointF>): PointF? {
        if (points3250.isEmpty()) return null
        val xs3250 = points3250.map { it.x }.sorted()
        val ys3250 = points3250.map { it.y }.sorted()
        val mid3250 = points3250.size / 2
        return PointF(xs3250[mid3250], ys3250[mid3250])
    }

    private fun deltaPoint3250(from3250: PointF?, to3250: PointF?): PointF? {
        if (from3250 == null || to3250 == null) return null
        return PointF(to3250.x - from3250.x, to3250.y - from3250.y)
    }

    private fun drawPolylineLocal3250(canvas3250: Canvas, pts3250: List<PointF>, p3250: Paint) {
        if (pts3250.size < 2) return
        for (i in 1 until pts3250.size) {
            val a = pts3250[i - 1]
            val b = pts3250[i]
            canvas3250.drawLine(a.x, a.y, b.x, b.y, p3250)
        }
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

    private fun findSelectedPrincipalPolyId3250(
        allExtractedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        principalPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>
    ): Int {
        val principal3250 = principalPolys3250.firstOrNull() ?: return -1
        val direct3250 = allExtractedPolys3250.indexOfFirst { it === principal3250 }
        if (direct3250 >= 0) return direct3250

        val principalBox3250 = bboxOf3250(principal3250.pointsLocal) ?: return -1
        return allExtractedPolys3250.indexOfFirst { candidate3250 ->
            val candidateBox3250 = bboxOf3250(candidate3250.pointsLocal) ?: return@indexOfFirst false
            candidate3250.pointCount == principal3250.pointCount &&
                abs(candidate3250.perimeterPx - principal3250.perimeterPx) <= 0.5 &&
                abs(candidateBox3250.left - principalBox3250.left) <= 0.5f &&
                abs(candidateBox3250.top - principalBox3250.top) <= 0.5f &&
                abs(candidateBox3250.right - principalBox3250.right) <= 0.5f &&
                abs(candidateBox3250.bottom - principalBox3250.bottom) <= 0.5f
        }
    }

    private fun applyPieceInHoleFit3250(
        pts3250: List<PointF>,
        dx3250: Float,
        dy3250: Float,
        rotDeg3250: Float,
        scale3250: Float
    ): List<PointF> {
        if (pts3250.isEmpty()) return emptyList()

        val box3250 = bboxOf3250(pts3250) ?: return pts3250

        val cx3250 = box3250.centerX()
        val cy3250 = box3250.centerY()

        val th3250 = toRadians(rotDeg3250.toDouble())
        val ct3250 = cos(th3250).toFloat()
        val st3250 = sin(th3250).toFloat()

        return pts3250.map { p3250 ->
            val x03250 = (p3250.x - cx3250) * scale3250
            val y03250 = (p3250.y - cy3250) * scale3250

            PointF(
                cx3250 + x03250 * ct3250 - y03250 * st3250 + dx3250,
                cy3250 + x03250 * st3250 + y03250 * ct3250 + dy3250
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

}
