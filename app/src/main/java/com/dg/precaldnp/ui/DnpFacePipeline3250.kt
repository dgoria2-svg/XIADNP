package com.dg.precaldnp.ui

import android.app.Activity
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
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import android.widget.Toast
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
import com.dg.precaldnp.facepipeline.seed.AgwsSeedResult3250
import com.dg.precaldnp.facepipeline.seed.AgwsSeedRunner3250
import com.dg.precaldnp.facepipeline.seed.InnerConnectivityGraph3250
import com.dg.precaldnp.facepipeline.seed.PupilLineXGate3250
import com.dg.precaldnp.facepipeline.seed.SeedFilXLineMatcher3250
import com.dg.precaldnp.facepipeline.seed.SeedObservedLateralScanner3250
import com.dg.precaldnp.model.DnpShotHint3250
import com.dg.precaldnp.model.MeasurementResult
import com.dg.precaldnp.model.ShapeTraceResult
import com.dg.precaldnp.vision.EdgeMapBuilder3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250
import com.dg.precaldnp.vision.EyeEllipseMask3250
import com.dg.precaldnp.vision.FilContourBuilder3250
import com.dg.precaldnp.vision.IrisDnpLandmarker3250
import com.dg.precaldnp.vision.PolyArcFilFit3250
import com.dg.precaldnp.vision.PupilFrameEngine3250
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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt


@Suppress("SameParameterValue")
object DnpFacePipeline3250 {

    private const val TAG = "DnpFacePipeline3250"
    private const val DEBUG_EDGE_SOURCE_AUDIT_3250 = false
    private const val DEBUG_GREEN_FIT_DUMP_3250 = false
    private const val DEBUG_GREEN_MICRO_FIT_DUMP_3250 = false
    private const val DEBUG_INNER_CONNECTIVITY_DUMPS_3250 = false
    private const val DEBUG_PREFIL_BOX_LAYERS_DUMP_3250 = false
    private const val DEBUG_PRINCIPAL_INNER_AUDIT_DUMP_3250 = false
    private const val DEBUG_HOLE_EVIDENCE_FIT_DUMP_3250 = false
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
        st: ShapeTraceResult,
        sp: DnpShotHint3250,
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
        val filHboxMm = filOdMm.hboxFromPts
        val filVboxMm = filOdMm.vboxFromPts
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
            resolveBoxesStill3250(stillBmp, sp)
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
                stillBmp = stillBmp,
                roiRectGlobal3250 = roiOdEdgeGlobal3250,
                debugTag3250 = "OD",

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
                stillBmp = stillBmp,
                roiRectGlobal3250 = roiOiEdgeGlobal3250,
                debugTag3250 = "OI",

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
         data class FilSeedPlacement3250(
            val ptsLocal3250: List<PointF>,
            val ptsMm3250: List<PointF>,
            val seedLocal3250: PointF,
            val centerMm3250: PointF,
            val originLocal3250: PointF,
            val pxPerMmGuess3250: Float,
            val source3250: String
        )

         fun placeFilFromParserAtSeed3250(
            eyeLabel3250: String,
            contour3250: FilContourBuilder3250.ContourMm3250,
            roi3250: android.graphics.Rect,
            pupilGlobal3250: PointF,
            pxPerMmGuess3250: Float
        ): FilSeedPlacement3250  {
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
             val originLocal3250 = PointF(
                 seedLocal3250.x + (0f - centerMm3250.x) * pxMm3250,
                 seedLocal3250.y - (0f - centerMm3250.y) * pxMm3250
             )

             Log.d(
                 TAG,
                 "FIL_FROM_PARSER3250[$eyeLabel3250] pts=${contour3250.ptsMm.size} " +
                         "bboxCenterMm=${formatPointF3250(centerMm3250)} " +
                         "hboxFromPts=${fmtD3250(contour3250.hboxFromPts)} vboxFromPts=${fmtD3250(contour3250.vboxFromPts)} " +
                         "hboxFile=${fmtD3250(contour3250.hboxFileMm3250)} vboxFile=${fmtD3250(contour3250.vboxFileMm3250)}"
             )

             Log.d(
                 TAG,
                 "FIL_SEED_GEOMETRY3250[$eyeLabel3250] " +
                         "seedLocal=${formatPointF3250(seedLocal3250)} " +
                         "originLocal=${formatPointF3250(originLocal3250)} " +
                         "centerMm=${formatPointF3250(centerMm3250)} " +
                         "pxmmGuess=${fmt13250(pxMm3250)} " +
                         "source=SEED_ONLY_NO_ADJUST"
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
             return FilSeedPlacement3250(
                 ptsLocal3250 = placed3250,
                 ptsMm3250 = contour3250.ptsMm,
                 seedLocal3250 = seedLocal3250,
                 centerMm3250 = centerMm3250,
                 originLocal3250 = originLocal3250,
                 pxPerMmGuess3250 = pxMm3250,
                 source3250 = "FIL_INITIAL_SEED_ONLY"
             )
        }

        val filSeedOd3250 = placeFilFromParserAtSeed3250(
            eyeLabel3250 = "OD",
            contour3250 = filOdMm,
            roi3250 = edgePackOd3250.roiRectGlobal3250,
            pupilGlobal3250 = pm.pupilOdForRoi,
            pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace
        )

        val filSeedOi3250 = placeFilFromParserAtSeed3250(
            eyeLabel3250 = "OI",
            contour3250 = filOiMm,
            roi3250 = edgePackOi3250.roiRectGlobal3250,
            pupilGlobal3250 = pm.pupilOiForRoi,
            pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace
        )

        val officialEdgeInputSource3250 = "OFFICIAL_EDGEMAP3250"
        val officialEdgeInputOdU83250 = edgePackOd3250.detectorInputU83250
        val officialEdgeInputOiU83250 = edgePackOi3250.detectorInputU83250
        val activeBinaryInputSource3250 = officialEdgeInputSource3250

        if (DEBUG_EDGE_SOURCE_AUDIT_3250) {
            Log.d(TAG, "EDGE_SOURCE_SELECT3250[OD] source=$officialEdgeInputSource3250")
            Log.d(TAG, "EDGE_SOURCE_SELECT3250[OI] source=$officialEdgeInputSource3250")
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
        }

        val preSeedEdgeOd3250 = officialEdgeInputOdU83250
        val preSeedEdgeOi3250 = officialEdgeInputOiU83250
        if (DEBUG_EDGE_SOURCE_AUDIT_3250) {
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
        }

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
        val filHboxLineForScannerOd3250 =
            SeedFilXLineMatcher3250.findHboxXLine3250(
                ptsMm3250 = filSeedOd3250.ptsMm3250,
                eye3250 = DnpEyeLabel3250.OD,
                hboxInnerMm3250 = filHboxMm.toFloat()
            )

        val filHboxLineForScannerOi3250 =
            SeedFilXLineMatcher3250.findHboxXLine3250(
                ptsMm3250 = filSeedOi3250.ptsMm3250,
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
        val lateralScannerOd3250 = traceStage3250("seed_lateral_scanner_od") {
            SeedObservedLateralScanner3250.run3250(
                eye3250 = "OD",
                edgesU8 = edgePackOd3250.detectorInputU83250,
                dirU8 = edgePackOd3250.dirU83250,
                maskU8 = edgePackOd3250.vetoMaskU83250,
                vScoreU8 = edgePackOd3250.vScoreU83250,
                w = edgePackOd3250.w3250,
                h = edgePackOd3250.h3250,
                pupilLocal3250 = preSeedPupilOdLocal3250,
                midlineXLocal3250 = agwsMidlineOdX3250,
                pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace,
                hboxInnerMm3250 = filHboxMm.toFloat(),
                vboxInnerMm3250 = filVboxMm.toFloat(),
                filAxisToHboxDyMm3250 = filAxisToHboxDyOd3250,
                ctx3250 = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                dump3250 = true
            )
        }

        val lateralScannerOi3250 = traceStage3250("seed_lateral_scanner_oi") {
            SeedObservedLateralScanner3250.run3250(
                eye3250 = "OI",
                edgesU8 = edgePackOi3250.detectorInputU83250,
                dirU8 = edgePackOi3250.dirU83250,
                maskU8 = edgePackOi3250.vetoMaskU83250,
                vScoreU8 = edgePackOi3250.vScoreU83250,
                w = edgePackOi3250.w3250,
                h = edgePackOi3250.h3250,
                pupilLocal3250 = preSeedPupilOiLocal3250,
                midlineXLocal3250 = agwsMidlineOiX3250,
                pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace,
                hboxInnerMm3250 = filHboxMm.toFloat(),
                vboxInnerMm3250 = filVboxMm.toFloat(),
                filAxisToHboxDyMm3250 = filAxisToHboxDyOi3250,
                ctx3250 = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                dump3250 = true
            )

        }
        Log.d(
            TAG,
            "SEED_LATERAL_SCANNER_AUDIT3250 " +
                    "odValid=${lateralScannerOd3250.valid3250} " +
                    "odWidthP85=${lateralScannerOd3250.widthMaxPx3250} " +
                    "odPxmm=${lateralScannerOd3250.pxPerMmSeed3250} " +
                    "odPts=${lateralScannerOd3250.innerLeft3250.size}/${lateralScannerOd3250.innerRight3250.size} " +
                    "oiValid=${lateralScannerOi3250.valid3250} " +
                    "oiWidthP85=${lateralScannerOi3250.widthMaxPx3250} " +
                    "oiPxmm=${lateralScannerOi3250.pxPerMmSeed3250} " +
                    "oiPts=${lateralScannerOi3250.innerLeft3250.size}/${lateralScannerOi3250.innerRight3250.size}"
        )
        val seedValidatedOd3250 = buildObservedRimSeedBox3250(
            eyeLabel3250 = "OD",
            rawPolys3250 = normalRawPolysOd3250.polylines,
            filGeomLocal3250 = filSeedOd3250.ptsLocal3250,
            filPtsMm3250 = filSeedOd3250.ptsMm3250,
            filCenterMm3250 = filSeedOd3250.centerMm3250,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250,
            pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace,
            filHboxMm3250 = filHboxMm,
            filVboxMm3250 = filVboxMm,
            pupilLocal3250 = preSeedPupilOdLocal3250,
            lateralArcSeed3250 = lateralScannerOd3250,
            ctx3250 = ctx,
            grayRoiU83250 = edgePackOd3250.grayU83250,
            dumpSeedApplied3250 = true
        )
        val seedValidatedOi3250 = buildObservedRimSeedBox3250(
            eyeLabel3250 = "OI",
            rawPolys3250 = normalRawPolysOi3250.polylines,
            filGeomLocal3250 = filSeedOi3250.ptsLocal3250,
            filPtsMm3250 = filSeedOi3250.ptsMm3250,
            filCenterMm3250 = filSeedOi3250.centerMm3250,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250,
            pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace,
            filHboxMm3250 = filHboxMm,
            filVboxMm3250 = filVboxMm,
            pupilLocal3250 = preSeedPupilOiLocal3250,
            lateralArcSeed3250 = lateralScannerOi3250,
            ctx3250 = ctx,
            grayRoiU83250 = edgePackOi3250.grayU83250,
            dumpSeedApplied3250 = true
        )
        val useSeedValidatedOd3250 =
            seedValidatedOd3250.seedValid3250 &&
                seedValidatedOd3250.pxPerMmSeed3250.isFinite() &&
                seedValidatedOd3250.pxPerMmSeed3250 > 0.1f &&
                seedValidatedOd3250.filLocal3250.size >= 8
        val useSeedValidatedOi3250 =
            seedValidatedOi3250.seedValid3250 &&
                seedValidatedOi3250.pxPerMmSeed3250.isFinite() &&
                seedValidatedOi3250.pxPerMmSeed3250 > 0.1f &&
                seedValidatedOi3250.filLocal3250.size >= 8
        val smartRimScanOk3250 = useSeedValidatedOd3250 && useSeedValidatedOi3250

        if (!smartRimScanOk3250) {
            Log.w(
                TAG,
                "SMART_RIM_SCAN_FAIL3250 " +
                        "odValid=${seedValidatedOd3250.seedValid3250} " +
                        "oiValid=${seedValidatedOi3250.seedValid3250} " +
                        "odReason=${seedValidatedOd3250.rejectReason3250} " +
                        "oiReason=${seedValidatedOi3250.rejectReason3250} " +
                        "odPxmm=${fmt33250(seedValidatedOd3250.pxPerMmSeed3250)} " +
                        "oiPxmm=${fmt33250(seedValidatedOi3250.pxPerMmSeed3250)}"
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
                    mode3250 = "NO_RIM_SCAN",
                    pupilSrc = "recoverable:smart_rim_scan_fail",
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
                    metricSourceOd3250 = "NO_RIM_SCAN",
                    metricSourceOi3250 = "NO_RIM_SCAN",
                    metricReasonOd3250 = seedValidatedOd3250.rejectReason3250,
                    metricReasonOi3250 = seedValidatedOi3250.rejectReason3250
                ),
                finalAnnotatedUriStr3250 = null
            )
        }
        data class XGateFilSeed3250(
            val seed3250: FilSeedPlacement3250,
            val dx3250: Float,
            val applied3250: Boolean,
            val source3250: String,
            val reason3250: String,
            val initialCenterX3250: Float,
            val shiftedCenterX3250: Float
        )
        fun seedPlacementForXGate3250(
            fallback3250: FilSeedPlacement3250,
            validated3250: ObservedRimSeedBox3250,
            useValidated3250: Boolean
        ): FilSeedPlacement3250 {
            if (!useValidated3250) return fallback3250
            val pxmm3250 = validated3250.pxPerMmSeed3250
            val centerMm3250 = fallback3250.centerMm3250
            val origin3250 = PointF(
                validated3250.center3250.x - centerMm3250.x * pxmm3250,
                validated3250.center3250.y + centerMm3250.y * pxmm3250
            )
            return fallback3250.copy(
                ptsLocal3250 = validated3250.filLocal3250,
                seedLocal3250 = validated3250.center3250,
                originLocal3250 = origin3250,
                pxPerMmGuess3250 = pxmm3250,
                source3250 = validated3250.source3250
            )
        }
        val filSeedForXGateOd3250 = seedPlacementForXGate3250(filSeedOd3250, seedValidatedOd3250, useSeedValidatedOd3250)
        val filSeedForXGateOi3250 = seedPlacementForXGate3250(filSeedOi3250, seedValidatedOi3250, useSeedValidatedOi3250)
        fun shiftFilX3250(pts3250: List<PointF>, dx3250: Float, forceCopy3250: Boolean): List<PointF> =
            if (!forceCopy3250 && (!dx3250.isFinite() || abs(dx3250) < 0.001f)) {
                pts3250
            } else {
                val dxSafe3250 = if (dx3250.isFinite()) dx3250 else 0f
                pts3250.map { p3250 -> PointF(p3250.x + dxSafe3250, p3250.y) }
            }

        fun xpairRecenterFilSeed3250(
            eyeLabel3250: String,
            filSeed3250: FilSeedPlacement3250,
            edgeU83250: ByteArray,
            roiW3250: Int,
            roiH3250: Int,
            pupilLocal3250: PointF,
            midlineXLocal3250: Float,
            anatomyHardU83250: ByteArray?,
            anatomySoftU83250: ByteArray?
        ): XGateFilSeed3250 {
            val filGuessLocal3250 = filSeed3250.ptsLocal3250
            fun yOnFilAtXClosestTo3250(
                pts3250: List<PointF>,
                x3250: Float,
                yRef3250: Float
            ): Float {
                var bestY3250 = Float.NaN
                var bestD3250 = Float.POSITIVE_INFINITY

                if (pts3250.size < 2 || !x3250.isFinite() || !yRef3250.isFinite()) return Float.NaN

                for (i3250 in pts3250.indices) {
                    val a3250 = pts3250[i3250]
                    val b3250 = pts3250[(i3250 + 1) % pts3250.size]

                    val minX3250 = min(a3250.x, b3250.x)
                    val maxX3250 = max(a3250.x, b3250.x)
                    if (x3250 < minX3250 || x3250 > maxX3250) continue

                    val dx3250 = b3250.x - a3250.x
                    if (abs(dx3250) < 0.001f) continue

                    val t3250 = (x3250 - a3250.x) / dx3250
                    if (t3250 < 0f || t3250 > 1f) continue

                    val y3250 = a3250.y + (b3250.y - a3250.y) * t3250
                    val d3250 = abs(y3250 - yRef3250)

                    if (d3250 < bestD3250) {
                        bestD3250 = d3250
                        bestY3250 = y3250
                    }
                }

                return bestY3250
            }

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
            val measuredLateralSeed3250 =
                filSeed3250.source3250.equals("inner_lateral_arc_seed", ignoreCase = true)

            if (measuredLateralSeed3250) {
                Log.d(
                    TAG,
                    "FIL_XGATE_SHIFTED3250[$eyeLabel3250] " +
                            "applied=false dx=0.0 dy=0.0 " +
                            "reason=skip_xgate_for_measured_lateral_seed " +
                            "source=INNER_LATERAL_ARC_SEED " +
                            "initialCenterX=${fmt13250(initialCenterX3250)} " +
                            "shiftedCenterX=${fmt13250(initialCenterX3250)} " +
                            "shiftedCenterY=${fmt13250(initialCenterY3250)}"
                )

                Log.d(
                    TAG,
                    "XPAIR_CENTER_SHIFT3250[$eyeLabel3250] " +
                            "applied=false dxObservedX=0.0 " +
                            "filCenterX=${fmt13250(initialCenterX3250)} obsCenterX=NaN " +
                            "partialNasal=false completePair=false " +
                            "appliedBeforeAgws=false agwsMayUseXGateForWindowsOnly=false " +
                            "reason=skip_xgate_for_measured_lateral_seed"
                )

                return XGateFilSeed3250(
                    seed3250 = filSeed3250,
                    dx3250 = 0f,
                    applied3250 = false,
                    source3250 = "INNER_LATERAL_ARC_SEED",
                    reason3250 = "skip_xgate_for_measured_lateral_seed",
                    initialCenterX3250 = initialCenterX3250,
                    shiftedCenterX3250 = initialCenterX3250
                )
            }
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
            val filForYProbe3250 = if (apply3250) {
                filGuessLocal3250.map { p3250 ->
                    PointF(p3250.x + dxObservedX3250, p3250.y)
                }
            } else {
                filGuessLocal3250
            }

            val yAtObsN3250 = obsN3250?.takeIf { it.isFinite() }?.let { x3250 ->
                yOnFilAtXClosestTo3250(
                    pts3250 = filForYProbe3250,
                    x3250 = x3250,
                    yRef3250 = pupilLocal3250.y
                )
            } ?: Float.NaN

            val yAtObsT3250 = obsT3250?.takeIf { it.isFinite() }?.let { x3250 ->
                yOnFilAtXClosestTo3250(
                    pts3250 = filForYProbe3250,
                    x3250 = x3250,
                    yRef3250 = pupilLocal3250.y
                )
            } ?: Float.NaN

            val targetFilYOnPupilLine3250 = when {
                yAtObsN3250.isFinite() && yAtObsT3250.isFinite() -> (yAtObsN3250 + yAtObsT3250) * 0.5f
                yAtObsN3250.isFinite() -> yAtObsN3250
                yAtObsT3250.isFinite() -> yAtObsT3250
                else -> Float.NaN
            }

            val applyY3250 = apply3250 && targetFilYOnPupilLine3250.isFinite()

            val dyObservedY3250 = if (applyY3250) {
                pupilLocal3250.y - targetFilYOnPupilLine3250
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
            val shiftedFil3250 = filGuessLocal3250.map { p3250 ->
                PointF(
                    p3250.x + dxObservedX3250,
                    p3250.y + dyObservedY3250
                )
            }
            val shiftedSeed3250 = filSeed3250.copy(
                ptsLocal3250 = shiftedFil3250,
                seedLocal3250 = PointF(
                    filSeed3250.seedLocal3250.x + dxObservedX3250,
                    filSeed3250.seedLocal3250.y + dyObservedY3250
                ),
                originLocal3250 = PointF(
                    filSeed3250.originLocal3250.x + dxObservedX3250,
                    filSeed3250.originLocal3250.y + dyObservedY3250
                ),
                source3250 = source3250
            )
            val shiftedBox3250 = bboxOf3250(shiftedFil3250)
            val shiftedCenterX3250 = shiftedBox3250?.centerX() ?: Float.NaN
            val shiftedCenterY3250 = shiftedBox3250?.centerY() ?: Float.NaN
            Log.d(
                TAG,
                "FIL_XGATE_SHIFTED3250[$eyeLabel3250] " +
                    "applied=$apply3250 dx=${fmt13250(dxObservedX3250)} reason=$reason3250 " +
                    "source=$source3250 initialCenterX=${fmt13250(initialCenterX3250)} " +
                    "targetCenterX=${fmt13250(targetCenterX3250)} shiftedCenterX=${fmt13250(shiftedCenterX3250)} " +
                    "filN=${fmt13250(filN3250 ?: Float.NaN)} filT=${fmt13250(filT3250 ?: Float.NaN)} " +
                    "obsN=${fmt13250(obsN3250 ?: Float.NaN)} obsT=${fmt13250(obsT3250 ?: Float.NaN)} " +
                    "err=${fmt13250(err3250 ?: Float.NaN)} tol=${fmt13250(tol3250)} " +
                        "dy=${fmt13250(dyObservedY3250)} " +
                        "shiftedCenterY=${fmt13250(shiftedCenterY3250)} " +
                        "yAtObsN=${fmt13250(yAtObsN3250)} yAtObsT=${fmt13250(yAtObsT3250)} " +
                        "targetFilY=${fmt13250(targetFilYOnPupilLine3250)} pupilY=${fmt13250(pupilLocal3250.y)} " +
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
                seed3250 = shiftedSeed3250,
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
            filSeed3250 = filSeedForXGateOd3250,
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
            filSeed3250 = filSeedForXGateOi3250,
            edgeU83250 = preSeedEdgeOi3250,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250,
            pupilLocal3250 = preSeedPupilOiLocal3250,
            midlineXLocal3250 = agwsMidlineOiX3250,
            anatomyHardU83250 = edgeAnatomyMasksOi3250.hardVetoU83250,
            anatomySoftU83250 = edgeAnatomyMasksOi3250.softVetoU83250
        )
        val filSeedXShiftedOd3250 = xpairSeedOd3250.seed3250
        val filSeedXShiftedOi3250 = xpairSeedOi3250.seed3250

        val filValidatedXShiftedOdLocal3250 = filSeedXShiftedOd3250.ptsLocal3250
        val filValidatedXShiftedOiLocal3250 = filSeedXShiftedOi3250.ptsLocal3250
        val filGuessXShiftedOdLocal3250 = filValidatedXShiftedOdLocal3250
        val filGuessXShiftedOiLocal3250 = filValidatedXShiftedOiLocal3250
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

        val preSeedLinePolysOdRaw3250 = filterPreSeedLineEvidence3250(
            eyeLabel3250 = "OD",
            input3250 = splitPolysOd3250,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250,
            pupilLocal3250 = preSeedPupilOdLocal3250
        )

        val preSeedLinePolysOiRaw3250 = filterPreSeedLineEvidence3250(
            eyeLabel3250 = "OI",
            input3250 = splitPolysOi3250,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250,
            pupilLocal3250 = preSeedPupilOiLocal3250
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

        val guidedPreSeedLinePolysOd3250 = rawPreSeedLineOd3250.polylines
        val guidedPreSeedLinePolysOi3250 = rawPreSeedLineOi3250.polylines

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

        val filForPieceOd3250 = if (useAgwsOd3250) agwsFilOdLocal3250 else filValidatedXShiftedOdLocal3250
        val filForPieceOi3250 = if (useAgwsOi3250) agwsFilOiLocal3250 else filValidatedXShiftedOiLocal3250
        val pxmmSeedForPieceOd3250 =
            if (useSeedValidatedOd3250 && seedValidatedOd3250.metricOfficial3250) {
                seedValidatedOd3250.pxPerMmSeed3250
            } else {
                Float.NaN
            }

        val pxmmSeedForPieceOi3250 =
            if (useSeedValidatedOi3250 && seedValidatedOi3250.metricOfficial3250) {
                seedValidatedOi3250.pxPerMmSeed3250
            } else {
                Float.NaN
            }
        val pieceFilPresentedSourceOd3250 = when {
            useAgwsOd3250 && useSeedValidatedOd3250 -> "AGWS_REFINED_SEED_VALIDATED"
            useSeedValidatedOd3250 -> "SEED_VALIDATED_XGATE"
            useAgwsOd3250 -> "AGWS_REFINED_GUESS_PROJECTION"
            else -> "GUESS_PROJECTION_ONLY_XGATE"
        }
        val pieceFilPresentedSourceOi3250 = when {
            useAgwsOi3250 && useSeedValidatedOi3250 -> "AGWS_REFINED_SEED_VALIDATED"
            useSeedValidatedOi3250 -> "SEED_VALIDATED_XGATE"
            useAgwsOi3250 -> "AGWS_REFINED_GUESS_PROJECTION"
            else -> "GUESS_PROJECTION_ONLY_XGATE"
        }
        val piecePxmmSeedSourceOd3250 =
            if (useSeedValidatedOd3250) seedValidatedOd3250.seedScaleSource3250 else "NONE_GUESS_NOT_AUTHORIZED"
        val piecePxmmSeedSourceOi3250 =
            if (useSeedValidatedOi3250) seedValidatedOi3250.seedScaleSource3250 else "NONE_GUESS_NOT_AUTHORIZED"
        fun logSeedGeometryContract3250(
            eyeLabel3250: String,
            seed3250: ObservedRimSeedBox3250,
            useSeedValidated3250: Boolean,
            xGateInputSource3250: String,
            agwsInputSource3250: String,
            pieceFilPresentedSource3250: String,
            piecePxmmSeedSource3250: String,
            pupilLocal3250: PointF,
            rawPolys3250: Int,
            pxmmGuess3250: Float
        ) {
            val observedInnerBandPx3250 = seed3250.observedSeedBox3250.width()
                .takeIf { it.isFinite() && it > 0f } ?: Float.NaN
            val filEquivalentBandMm3250 =
                if (seed3250.pxPerMmSeed3250.isFinite() && seed3250.pxPerMmSeed3250 > 0.1f && observedInnerBandPx3250.isFinite()) {
                    observedInnerBandPx3250 / seed3250.pxPerMmSeed3250
                } else {
                    Float.NaN
                }
            val scaleFactorVsGuess3250 =
                if (seed3250.pxPerMmSeed3250.isFinite() && pxmmGuess3250.isFinite() && pxmmGuess3250 > 0.1f) {
                    seed3250.pxPerMmSeed3250 / pxmmGuess3250
                } else {
                    Float.NaN
                }
            Log.d(
                TAG,
                "SEED_GEOMETRY_CONTRACT3250[$eyeLabel3250] semanticUsed=false " +
                    "classification=GEOMETRY_PUPIL_SECTOR_SCANLINE pupilLocal=${formatPointF3250(pupilLocal3250)} " +
                    "rawPolys=$rawPolys3250 officialSeedPolys=${seed3250.seedEvidencePolys3250.size} " +
                    "observedInnerBandPx=${fmt13250(observedInnerBandPx3250)} filEquivalentBandMm=${fmt13250(filEquivalentBandMm3250)} " +
                    "pxmmGuess=${fmt33250(pxmmGuess3250)} pxmmSeed=${fmt33250(seed3250.pxPerMmSeed3250)} " +
                    "scaleFactorVsGuess=${fmt33250(scaleFactorVsGuess3250)} seedScaleSource=${seed3250.seedScaleSource3250} " +
                    "usedForXGate=$useSeedValidated3250 usedForAgws=$useSeedValidated3250 usedForPiece=$useSeedValidated3250 " +
                    "xGateInputSource=$xGateInputSource3250 agwsInputSource=$agwsInputSource3250 " +
                    "pieceFilPresentedSource=$pieceFilPresentedSource3250 piecePxmmSource=$piecePxmmSeedSource3250"
            )
        }
        logSeedGeometryContract3250(
            eyeLabel3250 = "OD",
            seed3250 = seedValidatedOd3250,
            useSeedValidated3250 = useSeedValidatedOd3250,
            xGateInputSource3250 = if (useSeedValidatedOd3250) "SEED_VALIDATED" else "GUESS_PROJECTION_ONLY",
            agwsInputSource3250 = if (useSeedValidatedOd3250) "SEED_VALIDATED_XGATE" else "GUESS_PROJECTION_ONLY_XGATE",
            pieceFilPresentedSource3250 = pieceFilPresentedSourceOd3250,
            piecePxmmSeedSource3250 = piecePxmmSeedSourceOd3250,
            pupilLocal3250 = preSeedPupilOdLocal3250,
            rawPolys3250 = normalRawPolysOd3250.polylines.size,
            pxmmGuess3250 = roiSrc.pxPerMmGuessFace
        )
        logSeedGeometryContract3250(
            eyeLabel3250 = "OI",
            seed3250 = seedValidatedOi3250,
            useSeedValidated3250 = useSeedValidatedOi3250,
            xGateInputSource3250 = if (useSeedValidatedOi3250) "SEED_VALIDATED" else "GUESS_PROJECTION_ONLY",
            agwsInputSource3250 = if (useSeedValidatedOi3250) "SEED_VALIDATED_XGATE" else "GUESS_PROJECTION_ONLY_XGATE",
            pieceFilPresentedSource3250 = pieceFilPresentedSourceOi3250,
            piecePxmmSeedSource3250 = piecePxmmSeedSourceOi3250,
            pupilLocal3250 = preSeedPupilOiLocal3250,
            rawPolys3250 = normalRawPolysOi3250.polylines.size,
            pxmmGuess3250 = roiSrc.pxPerMmGuessFace
        )

        val pieceFitOd3250 = traceStage3250("piece_in_hole_fit_od") {
            PieceInHoleFit3250.run(
                PieceInHoleFitInput3250(
                    ctx3250 = ctx,
                    eye3250 = DnpEyeLabel3250.OD,
                    filPresentedLocal3250 = filForPieceOd3250,
                    filPtsMm3250 = filSeedXShiftedOd3250.ptsMm3250,
                    filCenterMm3250 = filSeedXShiftedOd3250.centerMm3250,
                    agwsSeedPose3250 = agwsPose3250(
                        accepted3250 = false,
                        dx3250 = 0f,
                        dy3250 = 0f,
                        rot3250 = 0f,
                        reason3250 = "fil_presented_already_contains_agws_if_applied",
                        filSeedLocal3250 = filForPieceOd3250,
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
                    holeEvidencePolys3250 = emptyList(),
                    pupilLocal3250 = preSeedPupilOdLocal3250,
                    grayRoiU83250 = edgePackOd3250.grayU83250,
                    pxPerMmSeed3250 = pxmmSeedForPieceOd3250,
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
                    filPresentedLocal3250 = filForPieceOi3250,
                    filPtsMm3250 = filSeedXShiftedOi3250.ptsMm3250,
                    filCenterMm3250 = filSeedXShiftedOi3250.centerMm3250,
                    agwsSeedPose3250 = agwsPose3250(
                        accepted3250 = false,
                        dx3250 = 0f,
                        dy3250 = 0f,
                        rot3250 = 0f,
                        reason3250 = "fil_presented_already_contains_agws_if_applied",
                        filSeedLocal3250 = filForPieceOi3250,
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
                    holeEvidencePolys3250 = emptyList(),
                    pupilLocal3250 = preSeedPupilOiLocal3250,
                    grayRoiU83250 = edgePackOi3250.grayU83250,
                    pxPerMmSeed3250 = pxmmSeedForPieceOi3250,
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
            val scaleSource3250 = when (fit3250.status3250) {
                MetricAuthorityStatus3250.OFFICIAL_VALID -> "INNER_PHYSICAL_PIECE"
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
        val metricAuthorityOd3250 = metricAuthorityFromPiece3250(pieceFitOd3250, eyeFitResultRunOd3250)
        val metricAuthorityOi3250 = metricAuthorityFromPiece3250(pieceFitOi3250, eyeFitResultRunOi3250)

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
                Log.d(TAG, "FINAL_FIL_FIT3250[$eye3250] stage=fit source=piece_in_hole_fit reason=no_piece_fit fitState=NO_RESULT valid=false pts=0 bbox={null} dx=0 dy=0 rot=0 scale=1 pxmm=NaN score=0")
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
        val pxPerMmOdForMetrics3250 =
            eyeFitResultOd3250.pxPerMm3250
                ?.takeIf { eyeFitResultOd3250.metricAllowed3250 && it.isFinite() && it > 1e-6f }
                ?: Float.NaN
        val pxPerMmOiForMetrics3250 =
            eyeFitResultOi3250.pxPerMm3250
                ?.takeIf { eyeFitResultOi3250.metricAllowed3250 && it.isFinite() && it > 1e-6f }
                ?: Float.NaN
        val metricScaleSourceOd3250 = when {
            metricAuthorityOd3250.status3250 == MetricAuthorityStatus3250.SCALE_GUESS_ONLY -> "SEED_GUESS_ONLY"
            !pxPerMmOdForMetrics3250.isFinite() -> "NO_SCALE_AUTHORITY"
            metricStateOd3250.official3250 -> "INNER_PHYSICAL_PIECE"
            else -> "ESTIMATED_FIT_SCALE"
        }
        val metricScaleSourceOi3250 = when {
            metricAuthorityOi3250.status3250 == MetricAuthorityStatus3250.SCALE_GUESS_ONLY -> "SEED_GUESS_ONLY"
            !pxPerMmOiForMetrics3250.isFinite() -> "NO_SCALE_AUTHORITY"
            metricStateOi3250.official3250 -> "INNER_PHYSICAL_PIECE"
            else -> "ESTIMATED_FIT_SCALE"
        }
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
        Log.d(TAG, "METRIC_SCALE_SOURCE3250[OD] pxmm=${fmt33250(pxPerMmOdForMetrics3250)} src=$metricScaleSourceOd3250")
        Log.d(TAG, "METRIC_SCALE_SOURCE3250[OI] pxmm=${fmt33250(pxPerMmOiForMetrics3250)} src=$metricScaleSourceOi3250")
        Log.d(TAG, "METRIC_SCALE_LEGACY3250 pxPerMmFaceD=${fmt33250(legacyPxPerMmFaceD3250.toFloat())} usedForMetrics=false")
        val oldDetectorUsedForOfficial3250 = false
        val fit = baseFit3250.copy(
            pxPerMmFaceD = legacyPxPerMmFaceD3250,
            pxPerMmOd3250 = pxPerMmOdForMetrics3250,
            pxPerMmOi3250 = pxPerMmOiForMetrics3250,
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
                "odValid=$finalOdValid3250 oiValid=$finalOiValid3250 " +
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
            pupilSrc = pm.pupilPick.src,
            filOverInnerMmPerSide3250 = filOverInnerMmPerSide
        )
        val dnpPupilDistPx3250 =
            if (pm.odOkReal && pm.oiOkReal) abs(pm.pupilOiDet.x - pm.pupilOdDet.x).toDouble() else Double.NaN
        val dnpSource3250 =
            if (sourceOd3250 == sourceOi3250) sourceOd3250 else "$sourceOd3250|$sourceOi3250"
        val dnpTotalFinal3250 = metrics.dnpTotalMm
        Log.d(
            TAG,
            String.format(
                Locale.US,
                "DNP_FINAL_AUTHORITY3250 source=%s pxmmOd=%.3f pxmmOi=%.3f legacyPxmm=%.3f pupilDistPx=%.1f dnpTotalMm=%.2f fallback65Used=false guess65Used=false",
                dnpSource3250,
                metrics.pxPerMmOd3250,
                metrics.pxPerMmOi3250,
                metrics.pxPerMmFaceD,
                dnpPupilDistPx3250,
                dnpTotalFinal3250
            )
        )
        if (
            dnpSource3250.contains("piece_in_hole_fit", ignoreCase = true) &&
            dnpTotalFinal3250.isFinite() &&
            abs(dnpTotalFinal3250 - 65.0) < 1e-9
        ) {
            Log.e(
                TAG,
                "DNP_FINAL_AUTHORITY_BUG3250 source=$dnpSource3250 legacyPxmm=${metrics.pxPerMmFaceD} pxmmOd=${metrics.pxPerMmOd3250} pxmmOi=${metrics.pxPerMmOi3250} " +
                    "pupilDistPx=$dnpPupilDistPx3250 dnpTotalMm=$dnpTotalFinal3250 fallback65Used=false guess65Used=false"
            )
        }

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
                "policy=geometry_audit_only_no_drop official=false geometryContinuityOwnsFiltering=true"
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
        val softVetoU83250: ByteArray?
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
            return EdgeAnatomyRoiMasks3250(null, null)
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

        val eyeNoseMask3250 = mergeMasksU83250(eyeExpandedMask3250, irisExpandedMask3250, noseExpanded3250.first)
        val hardMask3250 = mergeMasksU83250(eyeNoseMask3250, earExpandedMask3250.first)
        val softMask3250 = browExpandedMask3250.takeIf { countNzU83250(it) > 0 }
        val eyeNoseMaskNz3250 = countNzU83250(eyeNoseMask3250)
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
                "eyeNoseMaskNZ=$eyeNoseMaskNz3250 hardNZ=$hardNz3250 softNZ=$softNz3250 " +
                "eyeKernel=${eyeKernelW3250}x${eyeKernelH3250} noseKernel=${noseKernelW3250}x${noseKernelH3250} " +
                "earKernel=${earKernelW3250}x${earKernelH3250} browKernel=${browKernelW3250}x${browKernelH3250} " +
                "policy=edge_map_only hard=eye_lid_iris_immediate_nose_ear_v2 soft=brow"
        )

        return EdgeAnatomyRoiMasks3250(
            hardVetoU83250 = hardMask3250.takeIf { hardNz3250 > 0 },
            softVetoU83250 = softMask3250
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

    private fun buildObservedRimSeedBox3250(
        eyeLabel3250: String,
        rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filGeomLocal3250: List<PointF>,
        filPtsMm3250: List<PointF>,
        filCenterMm3250: PointF,
        roiW3250: Int,
        roiH3250: Int,
        pxPerMmGuess3250: Float,
        filHboxMm3250: Double,
        filVboxMm3250: Double,
        pupilLocal3250: PointF? = null,
        lateralArcSeed3250: SeedObservedLateralScanner3250.Result3250?,
        ctx3250: Context? = null,
        grayRoiU83250: ByteArray? = null,
        dumpSeedApplied3250: Boolean = false
    ): ObservedRimSeedBox3250 {
        val lateral3250 = lateralArcSeed3250

        val lateralXLineSourceOk3250 =
            lateral3250?.selectedXLineSource3250 == "COHERENT_MAX" ||
                    lateral3250?.selectedXLineSource3250 == "FIL_HBOX_EXPECTED_COHERENT_MAX"

        val scannerXLineForOk3250 =
            lateral3250?.selectedXLine3250

        val lateralOk3250 =
            lateral3250 != null &&
                    lateral3250.valid3250 &&
                    scannerXLineForOk3250 != null &&
                    lateralXLineSourceOk3250 &&
                    scannerXLineForOk3250.yPx3250.isFinite() &&
                    scannerXLineForOk3250.leftX3250.isFinite() &&
                    scannerXLineForOk3250.rightX3250.isFinite() &&
                    scannerXLineForOk3250.centerX3250.isFinite() &&
                    scannerXLineForOk3250.widthPx3250.isFinite() &&
                    scannerXLineForOk3250.widthPx3250 > 20f &&
                    filGeomLocal3250.size >= 8 &&
                    filPtsMm3250.size >= 8 &&
                    filCenterMm3250.x.isFinite() &&
                    filCenterMm3250.y.isFinite() &&
                    filHboxMm3250.isFinite() &&
                    filHboxMm3250 > 1.0
        if (!lateralOk3250 || lateral3250 == null) {
            Log.d(
                TAG,
                "SEED_STAGE_ADAPTER3250[$eyeLabel3250] stage=seed source=no_seed " +
                        "reason=lateral_arc_seed_missing_or_invalid " +
                        "evidence=${lateral3250?.widths3250?.size ?: 0} " +
                        "valid=false " +
                        "hasLateral=${lateral3250 != null} " +
                        "selectedXLineSource=${lateral3250?.selectedXLineSource3250 ?: "NONE"}"
            )

            return emptyMeasuredSeed3250(
                source3250 = "no_seed",
                reason3250 = "lateral_arc_seed_missing_or_invalid"
            )
        }

        val baseBox3250 = bboxFromPoints3250(filGeomLocal3250)

        if (baseBox3250 == null || baseBox3250.width() <= 0.1f) {
            Log.d(
                TAG,
                "SEED_STAGE_ADAPTER3250[$eyeLabel3250] stage=seed source=no_seed " +
                        "reason=bad_fil_geometry_for_lateral_seed evidence=0 valid=false"
            )

            return emptyMeasuredSeed3250(
                source3250 = "no_seed",
                reason3250 = "bad_fil_geometry_for_lateral_seed"
            )
        }

        val eyeEnum3250 =
            if (eyeLabel3250 == "OI") {
                DnpEyeLabel3250.OI
            } else {
                DnpEyeLabel3250.OD
            }

        val scannerXLine3250 =
            scannerXLineForOk3250 ?: return emptyMeasuredSeed3250(
                source3250 = "no_seed",
                reason3250 = "selected_xline_missing_after_lateral_ok"
            )

        val filHboxXLine3250 =
            SeedFilXLineMatcher3250.findHboxXLine3250(
                ptsMm3250 = filPtsMm3250,
                eye3250 = eyeEnum3250,
                hboxInnerMm3250 = filHboxMm3250.toFloat()
            )

        val seedXLineCorrespondence3250 =
            filHboxXLine3250?.let { filLine3250 ->
                SeedFilXLineMatcher3250.resolveHboxCorrespondence3250(
                    scannerLine3250 = scannerXLine3250,
                    filHboxLine3250 = filLine3250,
                    filCenterMm3250 = filCenterMm3250
                )
            }
        val xLineSeedOk3250 =
            lateral3250.valid3250 &&
                    seedXLineCorrespondence3250 != null &&
                    seedXLineCorrespondence3250.pxPerMm3250.isFinite() &&
                    seedXLineCorrespondence3250.pxPerMm3250 > 0.1f &&
                    seedXLineCorrespondence3250.seedXPx3250.isFinite() &&
                    seedXLineCorrespondence3250.seedYPx3250.isFinite()

        Log.d(
            TAG,
            "SEED_XLINE_CORRESPONDENCE3250[$eyeLabel3250] " +
                    "scannerValid=${lateral3250.valid3250} " +
                    "scannerSource=${lateral3250.selectedXLineSource3250} " +
                    "hasScannerLine=true " +
                    "scannerY=${scannerXLine3250.yPx3250} " +
                    "scannerWidthPx=${scannerXLine3250.widthPx3250} " +
                    "scannerCenterX=${scannerXLine3250.centerX3250} " +
                    "filYmm=${filHboxXLine3250?.yMm3250 ?: Float.NaN} " +
                    "filWidthMm=${filHboxXLine3250?.widthMm3250 ?: Float.NaN} " +
                    "filCenterMm=${filHboxXLine3250?.centerMm3250 ?: Float.NaN} " +
                    "filCenterYmm=${filCenterMm3250.y} " +
                    "hboxMm=${filHboxMm3250.toFloat()} " +
                    "hboxDeltaMm=${filHboxXLine3250?.let { it.widthMm3250 - filHboxMm3250.toFloat() } ?: Float.NaN} " +
                    "pxmm=${seedXLineCorrespondence3250?.pxPerMm3250 ?: Float.NaN} " +
                    "seedX=${seedXLineCorrespondence3250?.seedXPx3250 ?: Float.NaN} " +
                    "seedY=${seedXLineCorrespondence3250?.seedYPx3250 ?: Float.NaN} " +
                    "legacyPxmm=${lateral3250.pxPerMmSeed3250} " +
                    "legacyBottomY=${lateral3250.cirBottomLimitY3250} " +
                    "legacyArcCenterY=${lateral3250.arcCenterY3250} " +
                    "source=${seedXLineCorrespondence3250?.source3250 ?: "NONE"}"
        )

        if (!xLineSeedOk3250 || seedXLineCorrespondence3250 == null) {
            Log.d(
                TAG,
                "SEED_STAGE_ADAPTER3250[$eyeLabel3250] stage=seed source=no_seed " +
                        "reason=no_hbox_xline_correspondence evidence=${lateral3250.widths3250.size} valid=false"
            )

            return emptyMeasuredSeed3250(
                source3250 = "no_seed",
                reason3250 = "no_hbox_xline_correspondence"
            )
        }

        val pxmmSeed3250 =
            seedXLineCorrespondence3250.pxPerMm3250

        val cx3250 =
            seedXLineCorrespondence3250.seedXPx3250

        val cy3250 =
            seedXLineCorrespondence3250.seedYPx3250

        val finalReason3250 =
            "measured_lateral_arc_seed_xline_hbox"

        Log.d(
            TAG,
            "LATERAL_SEED_AUTHORITY3250[$eyeLabel3250] " +
                    "scannerValid=${lateral3250.valid3250} " +
                    "scannerXLineY=${scannerXLine3250.yPx3250} " +
                    "scannerXLineCenterX=${scannerXLine3250.centerX3250} " +
                    "scannerXLineWidth=${scannerXLine3250.widthPx3250} " +
                    "filXLineYmm=${seedXLineCorrespondence3250.filLine3250.yMm3250} " +
                    "filXLineCenterMm=${seedXLineCorrespondence3250.filLine3250.centerMm3250} " +
                    "filXLineWidthMm=${seedXLineCorrespondence3250.filLine3250.widthMm3250} " +
                    "usedSeedX=${fmt13250(cx3250)} " +
                    "usedSeedY=${fmt13250(cy3250)} " +
                    "usedPxmm=${fmt33250(pxmmSeed3250)} " +
                    "source=${seedXLineCorrespondence3250.source3250} " +
                    "seedAccepted=true " +
                    "finalReason=$finalReason3250"
        )
        val plantedFil3250 =
            filPtsMm3250.map { p3250 ->
                PointF(
                    cx3250 + (p3250.x - filCenterMm3250.x) * pxmmSeed3250,
                    cy3250 - (p3250.y - filCenterMm3250.y) * pxmmSeed3250
                )
            }

        if (
            dumpSeedApplied3250 &&
            ctx3250 != null &&
            grayRoiU83250 != null &&
            plantedFil3250.size >= 8
        ) {
            try {
                val bmp3250 =
                    bitmapFromGray3250(
                        grayRoiU83250,
                        roiW3250,
                        roiH3250
                    ).copy(Bitmap.Config.ARGB_8888, true)

                val canvas3250 = Canvas(bmp3250)

                val pFil3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.CYAN
                    strokeWidth = 3f
                    style = Paint.Style.STROKE
                }

                val pCenter3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    strokeWidth = 5f
                    style = Paint.Style.STROKE
                }

                val pNasal3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.CYAN
                    strokeWidth = 5f
                    style = Paint.Style.STROKE
                }

                val pTemporal3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.MAGENTA
                    strokeWidth = 5f
                    style = Paint.Style.STROKE
                }

                val pTop3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.YELLOW
                    strokeWidth = 5f
                    style = Paint.Style.STROKE
                }

                val pBottom3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.GREEN
                    strokeWidth = 5f
                    style = Paint.Style.STROKE
                }

                val pText3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 24f
                    strokeWidth = 2f
                    style = Paint.Style.FILL
                }

                val pScannerXLine3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.GREEN
                    strokeWidth = 7f
                    style = Paint.Style.STROKE
                }

                val pMappedFilXLine3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.YELLOW
                    strokeWidth = 4f
                    style = Paint.Style.STROKE
                }

                val pVbox3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.YELLOW
                    strokeWidth = 2f
                    style = Paint.Style.STROKE
                }

                for (i3250 in plantedFil3250.indices) {
                    val a3250 = plantedFil3250[i3250]
                    val b3250 = plantedFil3250[(i3250 + 1) % plantedFil3250.size]
                    canvas3250.drawLine(a3250.x, a3250.y, b3250.x, b3250.y, pFil3250)
                }

                val minX3250 = plantedFil3250.minOf { it.x }
                val maxX3250 = plantedFil3250.maxOf { it.x }
                val minY3250 = plantedFil3250.minOf { it.y }
                val maxY3250 = plantedFil3250.maxOf { it.y }

                val bboxCenterX3250 = (minX3250 + maxX3250) * 0.5f
                val bboxCenterY3250 = (minY3250 + maxY3250) * 0.5f

                val bboxTop3250 = PointF(bboxCenterX3250, minY3250)
                val bboxBottom3250 = PointF(bboxCenterX3250, maxY3250)
                val seedCenter3250 = PointF(cx3250, cy3250)

                val usedScannerLine3250 =
                    seedXLineCorrespondence3250.scannerLine3250

                val usedFilLine3250 =
                    seedXLineCorrespondence3250.filLine3250

                val mappedFilXLineY3250 =
                    cy3250 -
                            (usedFilLine3250.yMm3250 - filCenterMm3250.y) * pxmmSeed3250

                val mappedFilXLineLeftX3250 =
                    cx3250 +
                            (usedFilLine3250.leftMm3250 - filCenterMm3250.x) * pxmmSeed3250

                val mappedFilXLineRightX3250 =
                    cx3250 +
                            (usedFilLine3250.rightMm3250 - filCenterMm3250.x) * pxmmSeed3250

                val mappedFilXLineCenterX3250 =
                    cx3250 +
                            (usedFilLine3250.centerMm3250 - filCenterMm3250.x) * pxmmSeed3250

                fun drawCrossLocal3250(
                    canvas3250: Canvas,
                    p3250: PointF,
                    paint3250: Paint,
                    r3250: Float = 10f
                ) {
                    canvas3250.drawLine(
                        p3250.x - r3250,
                        p3250.y,
                        p3250.x + r3250,
                        p3250.y,
                        paint3250
                    )
                    canvas3250.drawLine(
                        p3250.x,
                        p3250.y - r3250,
                        p3250.x,
                        p3250.y + r3250,
                        paint3250
                    )
                }

                /*
                 * Línea real detectada por scanner.
                 * Esta es la autoridad observada: X en una Y concreta.
                 */
                canvas3250.drawLine(
                    usedScannerLine3250.leftX3250,
                    usedScannerLine3250.yPx3250,
                    usedScannerLine3250.rightX3250,
                    usedScannerLine3250.yPx3250,
                    pScannerXLine3250
                )

                /*
                 * Línea del FIL que corresponde a esa XLine, ya plantada.
                 * Si la correspondencia está bien, debe caer encima de la verde.
                 */
                canvas3250.drawLine(
                    mappedFilXLineLeftX3250,
                    mappedFilXLineY3250,
                    mappedFilXLineRightX3250,
                    mappedFilXLineY3250,
                    pMappedFilXLine3250
                )

                /*
                 * Eje vertical del bbox, sólo referencia visual.
                 * No es autoridad de seed.
                 */
                canvas3250.drawLine(
                    bboxTop3250.x,
                    bboxTop3250.y,
                    bboxBottom3250.x,
                    bboxBottom3250.y,
                    pVbox3250
                )

                drawCrossLocal3250(canvas3250, seedCenter3250, pCenter3250)

                drawCrossLocal3250(
                    canvas3250,
                    PointF(usedScannerLine3250.centerX3250, usedScannerLine3250.yPx3250),
                    pScannerXLine3250
                )

                drawCrossLocal3250(
                    canvas3250,
                    PointF(mappedFilXLineCenterX3250, mappedFilXLineY3250),
                    pMappedFilXLine3250
                )

                drawCrossLocal3250(canvas3250, bboxTop3250, pTop3250)
                drawCrossLocal3250(canvas3250, bboxBottom3250, pBottom3250)

                canvas3250.drawText(
                    "SEED_CENTER",
                    seedCenter3250.x + 8f,
                    seedCenter3250.y - 8f,
                    pText3250
                )

                canvas3250.drawText(
                    "SCANNER_XLINE_USED",
                    usedScannerLine3250.centerX3250 + 8f,
                    usedScannerLine3250.yPx3250 - 8f,
                    pText3250
                )

                canvas3250.drawText(
                    "FIL_XLINE_MAPPED",
                    mappedFilXLineCenterX3250 + 8f,
                    mappedFilXLineY3250 + 22f,
                    pText3250
                )

                canvas3250.drawText(
                    "BBOX_TOP",
                    bboxTop3250.x + 8f,
                    bboxTop3250.y - 8f,
                    pText3250
                )

                canvas3250.drawText(
                    "BBOX_BOTTOM",
                    bboxBottom3250.x + 8f,
                    bboxBottom3250.y + 22f,
                    pText3250
                )

                canvas3250.drawText(
                    "SEED PURE $eyeLabel3250 cx=$cx3250 cy=$cy3250 pxmm=$pxmmSeed3250",
                    16f,
                    32f,
                    pText3250
                )

                canvas3250.drawText(
                    "scannerY=${usedScannerLine3250.yPx3250} filYmm=${usedFilLine3250.yMm3250}",
                    16f,
                    60f,
                    pText3250
                )

                Log.d(
                    "SEED_XLINE_APPLIED3250",
                    "[$eyeLabel3250] " +
                            "cx=$cx3250 cy=$cy3250 pxmmSeed=$pxmmSeed3250 " +
                            "scannerY=${usedScannerLine3250.yPx3250} " +
                            "scannerL=${usedScannerLine3250.leftX3250} " +
                            "scannerR=${usedScannerLine3250.rightX3250} " +
                            "scannerC=${usedScannerLine3250.centerX3250} " +
                            "scannerW=${usedScannerLine3250.widthPx3250} " +
                            "filYmm=${usedFilLine3250.yMm3250} " +
                            "filLmm=${usedFilLine3250.leftMm3250} " +
                            "filRmm=${usedFilLine3250.rightMm3250} " +
                            "filCmm=${usedFilLine3250.centerMm3250} " +
                            "filWmm=${usedFilLine3250.widthMm3250} " +
                            "mappedFilY=$mappedFilXLineY3250 " +
                            "mappedFilL=$mappedFilXLineLeftX3250 " +
                            "mappedFilR=$mappedFilXLineRightX3250 " +
                            "mappedFilC=$mappedFilXLineCenterX3250 " +
                            "bboxCenter=($bboxCenterX3250,$bboxCenterY3250)"
                )
                EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(
                    context = ctx3250,
                    bitmap = bmp3250,
                    name = "SEED_XLINE_APPLIED3250_${eyeLabel3250}"
                )
            } catch (t3250: Throwable) {
                Log.w(
                    "SEED_XLINE_APPLIED3250",
                    "dump failed [$eyeLabel3250]",
                    t3250
                )
            }
        }
        val observedSeedBox3250 = bboxFromPoints3250(plantedFil3250)

        if (observedSeedBox3250 == null || observedSeedBox3250.width() <= 1f || observedSeedBox3250.height() <= 1f) {
            Log.d(
                TAG,
                "SEED_STAGE_ADAPTER3250[$eyeLabel3250] stage=seed source=inner_lateral_arc_seed_xline_hbox " +
                        "reason=$finalReason3250 evidence=${lateral3250.widths3250.size} valid=true " +
                        "widthMax=${fmt13250(lateral3250.widthMaxPx3250)} " +
                        "widthMaxY=${lateral3250.widthMaxY3250} " +
                        "selectedXLineY=${lateral3250.selectedXLine3250.yPx3250 ?: Float.NaN} " +
                        "selectedXLineSource=${lateral3250.selectedXLineSource3250} " +
                        "filHboxYmm=${filHboxXLine3250?.yMm3250 ?: Float.NaN} " +
                        "centerX=${fmt13250(cx3250)} centerY=${fmt13250(cy3250)} " +
                        "pxmmSeed=${fmt33250(pxmmSeed3250)} " +
                        "centerSource=HBOX_XLINE_CORRESPONDENCE " +
                        "scaleSource=HBOX_XLINE_CORRESPONDENCE"
            )
            return emptyMeasuredSeed3250(
                source3250 = "no_seed",
                reason3250 = "bad_lateral_planted_box"
            )
        }

        val marginX3250 = (observedSeedBox3250.width() * 0.18f).coerceAtLeast(12f)
        val marginY3250 = (observedSeedBox3250.height() * 0.22f).coerceAtLeast(12f)

        val searchWindow3250 = RectF(observedSeedBox3250).apply {
            inset(-marginX3250, -marginY3250)

            left = left.coerceIn(0f, roiW3250.toFloat())
            right = right.coerceIn(0f, roiW3250.toFloat())
            top = top.coerceIn(0f, roiH3250.toFloat())
            bottom = bottom.coerceIn(0f, roiH3250.toFloat())
        }

        Log.d(
            TAG,
            "SEED_STAGE_ADAPTER3250[$eyeLabel3250] stage=seed source=inner_lateral_arc_seed " +
                    "reason=$finalReason3250 evidence=${lateral3250.widths3250.size} valid=true " +
                    "widthMax=${fmt13250(lateral3250.widthMaxPx3250)} " +
                    "widthMaxY=${lateral3250.widthMaxY3250} " +
                    "centerX=${fmt13250(cx3250)} centerY=${fmt13250(cy3250)} " +
                    "pxmmSeed=${fmt33250(pxmmSeed3250)}"
        )

        return ObservedRimSeedBox3250(
            filLocal3250 = plantedFil3250,
            observedSeedBox3250 = observedSeedBox3250,
            searchWindow3250 = searchWindow3250,
            center3250 = PointF(cx3250, cy3250),
            pxPerMmSeed3250 = pxmmSeed3250,
            source3250 = "inner_lateral_arc_seed_xline_hbox",

            seedEvidencePolys3250 = emptyList<EdgeMapPolylineDebug3250.Polyline3250>(),

            rimStructuralPolys3250 = 0,
            insideWindow3250 = 0,
            outsideRejected3250 = 0,

            seedScaleSource3250 = "HBOX_XLINE_CORRESPONDENCE",
            officialScaleSource3250 = "HBOX_XLINE_CORRESPONDENCE",
            metricOfficial3250 = true,

            fitDx3250 = 0f,
            fitDy3250 = 0f,
            fitRotDeg3250 = 0f,
            fitScaleDelta3250 = 0f,
            fitScore3250 = Float.NaN,
            fitCoverage3250 = Float.NaN,
            fitMedianDist3250 = Float.NaN,
            fitP90Dist3250 = Float.NaN,

            seedValid3250 = true,
            rejectReason3250 = finalReason3250
        )
    }
    private fun bboxFromPoints3250(points3250: List<PointF>): RectF? {
        val clean3250 = points3250.filter {
            it.x.isFinite() && it.y.isFinite()
        }

        if (clean3250.isEmpty()) return null

        var minX3250 = Float.POSITIVE_INFINITY
        var minY3250 = Float.POSITIVE_INFINITY
        var maxX3250 = Float.NEGATIVE_INFINITY
        var maxY3250 = Float.NEGATIVE_INFINITY

        for (p3250 in clean3250) {
            if (p3250.x < minX3250) minX3250 = p3250.x
            if (p3250.y < minY3250) minY3250 = p3250.y
            if (p3250.x > maxX3250) maxX3250 = p3250.x
            if (p3250.y > maxY3250) maxY3250 = p3250.y
        }

        return RectF(minX3250, minY3250, maxX3250, maxY3250)
    }
    private fun emptyMeasuredSeed3250(
        source3250: String,
        reason3250: String
    ): ObservedRimSeedBox3250 {
        val emptyRect3250 = RectF()
        val emptyCenter3250 = PointF(Float.NaN, Float.NaN)

        return ObservedRimSeedBox3250(
            filLocal3250 = emptyList(),
            observedSeedBox3250 = emptyRect3250,
            searchWindow3250 = emptyRect3250,
            center3250 = emptyCenter3250,
            pxPerMmSeed3250 = Float.NaN,
            source3250 = source3250,

            seedEvidencePolys3250 = emptyList<EdgeMapPolylineDebug3250.Polyline3250>(),

            rimStructuralPolys3250 = 0,
            insideWindow3250 = 0,
            outsideRejected3250 = 0,

            seedScaleSource3250 = "NO_SEED",
            officialScaleSource3250 = "NO_SCALE_AUTHORITY",
            metricOfficial3250 = false,

            fitDx3250 = 0f,
            fitDy3250 = 0f,
            fitRotDeg3250 = 0f,
            fitScaleDelta3250 = 0f,
            fitScore3250 = Float.NaN,
            fitCoverage3250 = Float.NaN,
            fitMedianDist3250 = Float.NaN,
            fitP90Dist3250 = Float.NaN,

            seedValid3250 = false,
            rejectReason3250 = reason3250
        )
    }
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
