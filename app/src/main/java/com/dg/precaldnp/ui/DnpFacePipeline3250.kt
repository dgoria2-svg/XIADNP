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
import androidx.exifinterface.media.ExifInterface
import com.dg.precaldnp.R
import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import com.dg.precaldnp.facepipeline.common.DnpCoordinateContract3250
import com.dg.precaldnp.facepipeline.construction.DnpEvidenceMapBuilder3250
import com.dg.precaldnp.facepipeline.construction.EyeEvidenceMap3250
import com.dg.precaldnp.facepipeline.fit.ArcFilFitRunner3250
import com.dg.precaldnp.facepipeline.fit.FinalFitValidator3250
import com.dg.precaldnp.facepipeline.metrics.DnpMetricsBuilder3250
import com.dg.precaldnp.facepipeline.prefit.EyePrefitBuilder3250
import com.dg.precaldnp.facepipeline.detection.RimEvidenceClassifier3250
import com.dg.precaldnp.facepipeline.seed.FilSeedBuilder3250
import com.dg.precaldnp.model.DnpShotHint3250
import com.dg.precaldnp.model.MeasurementResult
import com.dg.precaldnp.model.ShapeTraceResult
import com.dg.precaldnp.model.WorkEye3250
import com.dg.precaldnp.vision.EdgeMapBuilder3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250
import com.dg.precaldnp.vision.EyeEllipseMask3250
import com.dg.precaldnp.vision.FilContourBuilder3250
import com.dg.precaldnp.vision.FilGeometry3250
import com.dg.precaldnp.vision.FusedRimPolylineBuilder3250
import com.dg.precaldnp.vision.IrisDnpLandmarker3250
import com.dg.precaldnp.vision.PostFusionAnatomyPolylineVeto3250
import com.dg.precaldnp.vision.PolyArcFilFit3250
import com.dg.precaldnp.vision.PupilFrameEngine3250
import org.opencv.core.Rect
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import androidx.core.graphics.get
import androidx.core.graphics.createBitmap


@Suppress("SameParameterValue")
object DnpFacePipeline3250 {

    private const val TAG = "DnpFacePipeline3250"
    private const val EDGE_DIAG_NO_FIL_GUIDANCE_3250 = true
    private const val DEBUG_EDGE_DUMPS_3250 = false
    private const val DEBUG_ARCFIL_GRAY_FIT_DUMP_3250 = true
    private const val DEBUG_VERBOSE_3250 = false
    private const val USE_NORMAL_POLYLINES_DIRECT_TO_SELECTOR_3250 = true
    private const val BYPASS_INNER_CANDIDATE_SELECTOR_TO_ARCFIT3250 = true
    private const val USE_OBSERVED_ARCS_ONLY_SELECTOR_3250 = true
    @Deprecated("Invalid drawable fits are now blocked from official metrics by DnpFitState3250.")
    private const val USE_CANDIDATE_FIT_FOR_METRICS_WHEN_INVALID_3250 = true
    private const val MAX_ARCFIL_CANDIDATES_3250 = 24
    private const val MAX_ARCFIL_SUPPORT_CANDIDATES_3250 = 80
    private const val MAX_ARCFIL_DRAW_CANDIDATES_3250 = 40
    private const val MAX_ARCFIL_SCORE_SUPPORT_POINTS_3250 = 600
    private const val MAX_ARCFIL_SCORE_FIL_SAMPLES_3250 = 96
    private const val STAGE_WARN_MS_3250 = 1500L
    private const val STAGE_FATAL_MS_3250 = 8000L
    private const val ARCFIT_MAX_MS_PER_EYE_3250 = 2000L
    private val stageTimingsLocal3250 = ThreadLocal<MutableMap<String, Long>?>()

    private data class MaskBuildPolicy3250(
        val mode3250: String,
        val edgeUsesMasks3250: Boolean,
        val buildFullMasks3250: Boolean,
        val buildFlattenMask3250: Boolean,
        val buildSoftVetoMask3250: Boolean,
        val buildHardVetoMask3250: Boolean,
        val buildFaceTextureMask3250: Boolean,
        val buildEyeBrowFullMask3250: Boolean,
        val buildRoiEyeFilterMask3250: Boolean,
        val reason3250: String
    )

    private fun resolveMaskBuildPolicy3250(): MaskBuildPolicy3250 {
        val mode3250 = EdgeMapBuilder3250.officialEdgeMode3250()
        val edgeUsesMasks3250 = EdgeMapBuilder3250.officialEdgeUsesFullMasks3250()
        val buildFullMasks3250 = edgeUsesMasks3250
        val reason3250 =
            if (buildFullMasks3250) "edge_path_uses_masks"
            else "edge_path_rawOnly_usesMasks_false"
        return MaskBuildPolicy3250(
            mode3250 = mode3250,
            edgeUsesMasks3250 = edgeUsesMasks3250,
            buildFullMasks3250 = buildFullMasks3250,
            buildFlattenMask3250 = buildFullMasks3250,
            buildSoftVetoMask3250 = buildFullMasks3250,
            buildHardVetoMask3250 = buildFullMasks3250,
            buildFaceTextureMask3250 = buildFullMasks3250,
            buildEyeBrowFullMask3250 = buildFullMasks3250,
            buildRoiEyeFilterMask3250 = true,
            reason3250 = reason3250
        )
    }

    private fun logMaskBuildPolicy3250(policy3250: MaskBuildPolicy3250) {
        Log.d(
            TAG,
            "MASK_BUILD_POLICY3250 mode=${policy3250.mode3250} " +
                "edgeUsesMasks=${policy3250.edgeUsesMasks3250} " +
                "buildFullMasks=${policy3250.buildFullMasks3250} " +
                "buildFlattenMask=${policy3250.buildFlattenMask3250} " +
                "buildSoftVetoMask=${policy3250.buildSoftVetoMask3250} " +
                "buildHardVetoMask=${policy3250.buildHardVetoMask3250} " +
                "buildFaceTextureMask=${policy3250.buildFaceTextureMask3250} " +
                "buildEyeBrowFullMask=${policy3250.buildEyeBrowFullMask3250} " +
                "buildRoiEyeFilterMask=${policy3250.buildRoiEyeFilterMask3250} " +
                "reason=${policy3250.reason3250}"
        )
    }

    private inline fun <T> traceStage3250(
        name3250: String,
        block3250: () -> T
    ): T {
        val t0 = android.os.SystemClock.elapsedRealtime()
        android.util.Log.d(TAG, "STAGE_BEGIN3250 name=$name3250")
        return try {
            block3250()
        } finally {
            val dt = android.os.SystemClock.elapsedRealtime() - t0
            stageTimingsLocal3250.get()?.let { timings3250 ->
                timings3250[name3250] = (timings3250[name3250] ?: 0L) + dt
            }
            android.util.Log.d(TAG, "STAGE_END3250 name=$name3250 elapsedMs=$dt")
            if (dt >= STAGE_WARN_MS_3250) {
                val threshold3250 = if (dt >= STAGE_FATAL_MS_3250) STAGE_FATAL_MS_3250 else STAGE_WARN_MS_3250
                android.util.Log.w(TAG, "PIPELINE_SLOW_STAGE3250 name=$name3250 elapsedMs=$dt thresholdMs=$threshold3250")
            }
        }
    }

    private fun logPipelineTimingSummary3250(
        totalMs3250: Long,
        timings3250: Map<String, Long>
    ) {
        fun ms3250(name3250: String): Long = timings3250[name3250] ?: 0L
        val landmarksMs3250 = ms3250("estimate_iris_landmarks")
        val masksMs3250 = ms3250("build_masks")
        val edgeMs3250 =
            ms3250("edge_od") +
                ms3250("edge_oi") +
                ms3250("eye_filter_od") +
                ms3250("eye_filter_oi") +
                ms3250("polyline_extract")
        val selectorMs3250 = ms3250("seed_window") + ms3250("role_classification")
        val arcfitMs3250 = ms3250("arcfit_od") + ms3250("arcfit_oi")
        val renderMs3250 = ms3250("final_render")
        Log.d(
            TAG,
            "PIPELINE_TIMING3250 totalMs=$totalMs3250 landmarksMs=$landmarksMs3250 " +
                "masksMs=$masksMs3250 edgeMs=$edgeMs3250 selectorMs=$selectorMs3250 " +
                "arcfitMs=$arcfitMs3250 renderMs=$renderMs3250"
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
	val nosePolyFineGlobal3250: List<PointF> = emptyList()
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
        val fitSourceOd3250: String = "poly_arc_fil_fit_missing",
        val fitSourceOi3250: String = "poly_arc_fil_fit_missing",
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
        val maskPolicy3250 = resolveMaskBuildPolicy3250()
        logMaskBuildPolicy3250(maskPolicy3250)
        val maskT03250 = android.os.SystemClock.elapsedRealtime()
        val maskPack3250 = traceStage3250("build_masks") {
            if (!maskPolicy3250.buildFullMasks3250) {
                Triple<ByteArray?, ByteArray?, ByteArray?>(null, null, null)
            } else {
                val eyeBrowFullMask3250 =
                    if (maskPolicy3250.buildEyeBrowFullMask3250 || maskPolicy3250.buildFaceTextureMask3250) {
                        buildMaskFullEyesAndBrows3250(
                            w = stillBmp.width,
                            h = stillBmp.height,
                            iris = iris
                        )
                    } else {
                        null
                    }
                val hardVetoMask3250 =
                    if (maskPolicy3250.buildHardVetoMask3250) {
                        buildHardAnatomyVetoMask3250(
                            w = stillBmp.width,
                            h = stillBmp.height,
                            iris = iris,
                            dilatePx3250 = 1
                        )
                    } else {
                        null
                    }
                Triple(
                    if (maskPolicy3250.buildFaceTextureMask3250) eyeBrowFullMask3250 else null,
                    hardVetoMask3250,
                    if (maskPolicy3250.buildEyeBrowFullMask3250) eyeBrowFullMask3250 else null
                )
            }
        }
        val maskElapsedMs3250 = android.os.SystemClock.elapsedRealtime() - maskT03250
        Log.d(
            TAG,
            "MASK_FULL_TIMING3250 fullMasksSkipped=${!maskPolicy3250.buildFullMasks3250} " +
                "eyeRoiOdMs=0 eyeRoiOiMs=0 totalMs=$maskElapsedMs3250 " +
                "builtFullImage=${maskPolicy3250.buildFullMasks3250} " +
                "builtRoiLocal=${maskPolicy3250.buildRoiEyeFilterMask3250}"
        )
        if (!maskPolicy3250.buildFullMasks3250 && maskElapsedMs3250 > STAGE_WARN_MS_3250) {
            Log.w(
                TAG,
                "BUILD_MASKS_SLOW3250 elapsedMs=$maskElapsedMs3250 " +
                    "mode=${maskPolicy3250.mode3250} action=unexpected_full_mask_work"
            )
        }
        if (!maskPolicy3250.buildFullMasks3250 && maskElapsedMs3250 > STAGE_FATAL_MS_3250) {
            Log.e(
                TAG,
                "BUILD_MASKS_FATAL3250 elapsedMs=$maskElapsedMs3250 " +
                    "mode=${maskPolicy3250.mode3250} action=skip_optional_masks"
            )
        }
        val faceTextureMask3250 = maskPack3250.first
        val hardAnatomyVetoMask3250 = maskPack3250.second
        val eyeBrowSuspicionMask3250 = maskPack3250.third

Log.d(
    TAG,
    "MASK3250 eyeBrowSoftNZ=${countNzU83250(eyeBrowSuspicionMask3250)} " +
            "noseHardNZ=${countNzU83250(hardAnatomyVetoMask3250)} " +
            "faceTextureNZ=${countNzU83250(faceTextureMask3250)} " +
            "eyeBrowDilatePx=0 noseDilatePx=1 " +
            "fullMasksBuilt=${maskPolicy3250.buildFullMasks3250}"
)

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


// 6) FULL edge pack UNA sola vez, pero guiado por FIL geometry
        // 6) EDGE MAP ROI-LOCAL (verdad nueva) + FULL compuesto SOLO para reusar detector actual
        val w = stillBmp.width
        val h = stillBmp.height
        val nFullL = w.toLong() * h.toLong()

        if (nFullL <= 0L || nFullL > Int.MAX_VALUE.toLong()) {
            return recoverableMeasureOut3250(
                savedUri = savedUri,
                reason3250 = "EDGE3250: still demasiado grande w=$w h=$h (n=$nFullL)"
            )
        }

        val filHboxInnerMm3250 =
            (filHboxMm - 2.0 * filOverInnerMmPerSide).toFloat().coerceAtLeast(1f)

        val filVboxInnerMm3250 =
            (filVboxMm - 2.0 * filOverInnerMmPerSide).toFloat().coerceAtLeast(1f)

        val seedOd3250 = FilGeometry3250.FilGeometrySeed3250(
            roiGlobal = roiSrc.roiOdRectF,
            pxPerMmGuess = roiSrc.pxPerMmGuessFace,
            filHboxInnerMm = filHboxInnerMm3250,
            filVboxInnerMm = filVboxInnerMm3250,
            yRefGlobal = roiSrc.bridgeRowYGlobal3250,
            midAtRefGlobal = roiSrc.midXBridgeGlobal3250,
            pupilGlobal = pm.pupilOdForRoi,
            filOutlineMm3250 = filOdMm.ptsMm,
            targetBoxGlobal3250 = odBoxHintStill3250,
            isLeftEyeInPhoto = pm.pupilOdForRoi.x < roiSrc.midXBridgeGlobal3250
        )

        val seedOi3250 = FilGeometry3250.FilGeometrySeed3250(
            roiGlobal = roiSrc.roiOiRectF,
            pxPerMmGuess = roiSrc.pxPerMmGuessFace,
            filHboxInnerMm = filHboxInnerMm3250,
            filVboxInnerMm = filVboxInnerMm3250,
            yRefGlobal = roiSrc.bridgeRowYGlobal3250,
            midAtRefGlobal = roiSrc.midXBridgeGlobal3250,
            pupilGlobal = pm.pupilOiForRoi,
            filOutlineMm3250 = filOiMm.ptsMm,
            targetBoxGlobal3250 = oiBoxHintStill3250,
            isLeftEyeInPhoto = pm.pupilOiForRoi.x < roiSrc.midXBridgeGlobal3250
        )
        logMappingTargetBox3250(
            side3250 = "OD",
            targetBoxCenterCrop3250 = seedOd3250.targetBoxGlobal3250,
            officialBoxCenterCrop3250 = boxes.boxOdF
        )
        logMappingTargetBox3250(
            side3250 = "OI",
            targetBoxCenterCrop3250 = seedOi3250.targetBoxGlobal3250,
            officialBoxCenterCrop3250 = boxes.boxOiF
        )

        Log.d(TAG, "CHK3250 A after buildRoiAndRimSource")
        val filGeom3250 = traceStage3250("fil_geometry") {
            try {
                Log.d(TAG, "CHK3250 B before FilGeometry.buildPackFull3250 w=$w h=$h")
                FilGeometry3250.buildPackFull3250(
                    w = w,
                    h = h,
                    seeds = listOf(seedOd3250, seedOi3250)
                ).also {
                    Log.d(
                        TAG,
                        "CHK3250 C after FilGeometry.buildPackFull3250 packs=${it.packs.size} mergedMask=${it.mergedMaskFullU83250.size}"
                    )
                }
            } catch (t: Throwable) {
                Log.e(TAG, "CHK3250 FAIL FilGeometry.buildPackFull3250", t)
                return recoverableMeasureOut3250(
                    savedUri = savedUri,
                    reason3250 = "FilGeometry.buildPackFull3250 failed: ${t.javaClass.simpleName}"
                )
            }
        }

        val packOd = filGeom3250.packs.getOrNull(0)
        val packOi = filGeom3250.packs.getOrNull(1)
        Log.d(
            TAG,
            "FILGEOM_AUDIT3250 " +
                    "OD targetBox=${seedOd3250.targetBoxGlobal3250} " +
                    "packCx=${packOd?.targetCxGlobal} packCy=${packOd?.targetCyGlobal} " +
                    "bounds=${packOd?.boundsGlobal3250} | " +
                    "OI targetBox=${seedOi3250.targetBoxGlobal3250} " +
                    "packCx=${packOi?.targetCxGlobal} packCy=${packOi?.targetCyGlobal} " +
                    "bounds=${packOi?.boundsGlobal3250}"
        )
        logFilProjectStill3250("OD", filOdMm, seedOd3250, packOd)
        logFilProjectStill3250("OI", filOiMm, seedOi3250, packOi)

        if (packOd == null && packOi == null) {
            return recoverableMeasureOut3250(
                savedUri = savedUri,
                reason3250 = "Sin packs ROI en filGeom3250"
            )
        }
        val filMaskPolysGlobal3250 = listOfNotNull(
            packOd?.polylineGlobal3250?.takeIf { it.size >= 8 },
            packOi?.polylineGlobal3250?.takeIf { it.size >= 8 }
        )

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
        logFilRoiMapping3250("OD", roiOdEdgeGlobal3250, packOd)
        logFilRoiMapping3250("OI", roiOiEdgeGlobal3250, packOi)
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

                // 👇 ACA VAN (fuera de Params)
                filGeometryPtsGlobal3250 =
    if (EDGE_DIAG_NO_FIL_GUIDANCE_3250) null else packOd?.polylineGlobal3250,
                flattenMaskFullU83250 = faceTextureMask3250,
                softVetoMaskFullU83250 = eyeBrowSuspicionMask3250,
                vetoMaskFullU83250 = hardAnatomyVetoMask3250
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

                // 👇 ACA VAN (fuera de Params)
                filGeometryPtsGlobal3250 =
    if (EDGE_DIAG_NO_FIL_GUIDANCE_3250) null else packOi?.polylineGlobal3250,
                flattenMaskFullU83250 = faceTextureMask3250,
                softVetoMaskFullU83250 = eyeBrowSuspicionMask3250,
                vetoMaskFullU83250 = hardAnatomyVetoMask3250
                )
            } catch (t: Throwable) {
                Log.e(TAG, "CHK3250 FAIL ROI EDGE OI", t)
                return recoverableMeasureOut3250(
                    savedUri = savedUri,
                    reason3250 = "ROI edge OI failed: ${t.javaClass.simpleName}"
                )
            }
        }
        val filPtsOdLocalForSemantic3250 =
            packOd?.polylineGlobal3250
                ?.map {
                    PointF(
                        it.x - edgePackOd3250.roiRectGlobal3250.left,
                        it.y - edgePackOd3250.roiRectGlobal3250.top
                    )
                }
                ?: emptyList()

        val filPtsOiLocalForSemantic3250 =
            packOi?.polylineGlobal3250
                ?.map {
                    PointF(
                        it.x - edgePackOi3250.roiRectGlobal3250.left,
                        it.y - edgePackOi3250.roiRectGlobal3250.top
                    )
                }
                ?: emptyList()

        val rimOnlyEdgeOd3250 = edgePackOd3250.rimOnlyEdgeU83250
            ?: ByteArray(edgePackOd3250.w3250 * edgePackOd3250.h3250)
        val rimOnlyEdgeOi3250 = edgePackOi3250.rimOnlyEdgeU83250
            ?: ByteArray(edgePackOi3250.w3250 * edgePackOi3250.h3250)
        if (DEBUG_ARCFIL_GRAY_FIT_DUMP_3250) {
            dumpFilSeedOnEdge3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                edgeU83250 = rimOnlyEdgeOd3250,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                roiRectGlobal3250 = roiOdEdgeGlobal3250,
                filGlobal3250 = packOd?.polylineGlobal3250 ?: emptyList(),
                centerGlobal3250 = packOd?.let { PointF(it.targetCxGlobal, it.targetCyGlobal) },
                bboxGlobal3250 = packOd?.boundsGlobal3250,
                eyeLabel3250 = "OD",
                name3250 = "FIL_SEED_ON_EDGE_OD"
            )
            dumpFilSeedOnEdge3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                edgeU83250 = rimOnlyEdgeOi3250,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                roiRectGlobal3250 = roiOiEdgeGlobal3250,
                filGlobal3250 = packOi?.polylineGlobal3250 ?: emptyList(),
                centerGlobal3250 = packOi?.let { PointF(it.targetCxGlobal, it.targetCyGlobal) },
                bboxGlobal3250 = packOi?.boundsGlobal3250,
                eyeLabel3250 = "OI",
                name3250 = "FIL_SEED_ON_EDGE_OI"
            )
        }

        Log.d(TAG, "ARCFIL_SOURCE_LOCK3250[OD] stage=construction source=PRE_SELECTOR_RIM_ONLY_EDGE reason=legacy_lock_log fitState=NA rimOnly=true arcfilInputOfficial=false structSignalOfficial=false bisenetOfficial=false semPriorOfficial=false hardAnatomyOfficial=false")
        Log.d(TAG, "ARCFIL_SOURCE_LOCK3250[OI] stage=construction source=PRE_SELECTOR_RIM_ONLY_EDGE reason=legacy_lock_log fitState=NA rimOnly=true arcfilInputOfficial=false structSignalOfficial=false bisenetOfficial=false semPriorOfficial=false hardAnatomyOfficial=false")

        val eyeRoiOdT03250 = android.os.SystemClock.elapsedRealtime()
        val rimOnlyNoEyeOd3250 = traceStage3250("eye_filter_od") {
            applyRimOnlyEyeFilter3250(
                eyeLabel3250 = "OD",
                rimOnlyEdgeU83250 = rimOnlyEdgeOd3250,
                eyeLandmarksGlobal3250 = eyePolysForRoi3250(iris, roiOdEdgeGlobal3250, pm.pupilOdForRoi),
                pupilGlobal3250 = pm.pupilOdForRoi,
                roi3250 = roiOdEdgeGlobal3250,
                seedFilLocal3250 = filPtsOdLocalForSemantic3250,
                pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace,
                w3250 = edgePackOd3250.w3250,
                h3250 = edgePackOd3250.h3250
            )
        }
        val eyeRoiOdMs3250 = android.os.SystemClock.elapsedRealtime() - eyeRoiOdT03250
        val eyeRoiOiT03250 = android.os.SystemClock.elapsedRealtime()
        val rimOnlyNoEyeOi3250 = traceStage3250("eye_filter_oi") {
            applyRimOnlyEyeFilter3250(
                eyeLabel3250 = "OI",
                rimOnlyEdgeU83250 = rimOnlyEdgeOi3250,
                eyeLandmarksGlobal3250 = eyePolysForRoi3250(iris, roiOiEdgeGlobal3250, pm.pupilOiForRoi),
                pupilGlobal3250 = pm.pupilOiForRoi,
                roi3250 = roiOiEdgeGlobal3250,
                seedFilLocal3250 = filPtsOiLocalForSemantic3250,
                pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace,
                w3250 = edgePackOi3250.w3250,
                h3250 = edgePackOi3250.h3250
            )
        }
        val eyeRoiOiMs3250 = android.os.SystemClock.elapsedRealtime() - eyeRoiOiT03250
        Log.d(
            TAG,
            "MASK_TIMING3250 fullMasksSkipped=${!maskPolicy3250.buildFullMasks3250} " +
                "eyeRoiOdMs=$eyeRoiOdMs3250 eyeRoiOiMs=$eyeRoiOiMs3250 " +
                "totalMs=${maskElapsedMs3250 + eyeRoiOdMs3250 + eyeRoiOiMs3250} " +
                "builtFullImage=${maskPolicy3250.buildFullMasks3250} " +
                "builtRoiLocal=${maskPolicy3250.buildRoiEyeFilterMask3250}"
        )

        fun extractRimOnlyPolys3250(
            edgeU83250: ByteArray,
            w3250: Int,
            h3250: Int,
            roiLeft3250: Int,
            roiTop3250: Int
        ): EdgeMapPolylineDebug3250.Result3250 {
            return traceStage3250("polyline_extract") {
                EdgeMapPolylineDebug3250.extractAll3250(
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
            }
        }
@Deprecated("UNUSED_SAFE_TO_DELETE: legacy pre-seed helper superseded by detection/seed contracts.")
fun applyPreSeedNoInterior3250(
    eyeLabel3250: String,
    edgeU83250: ByteArray,
    w3250: Int,
    h3250: Int,
    pupilLocal3250: PointF?,
    filGuideLocal3250: List<PointF>,
    pxPerMmGuess3250: Float
): ByteArray {
    if (w3250 <= 0 || h3250 <= 0 || edgeU83250.size < w3250 * h3250) {
        return edgeU83250.copyOf()
    }

    val out3250 = edgeU83250.copyOf()
    val hasGuide3250 = filGuideLocal3250.size >= 12

    val innerPreserveBandPx3250 = (pxPerMmGuess3250 * 2.25f).coerceIn(8f, 18f)
    val pupilKillRx3250 = (pxPerMmGuess3250 * 6.0f).coerceIn(22f, 48f)
    val pupilKillRy3250 = (pxPerMmGuess3250 * 4.0f).coerceIn(16f, 34f)

    var beforeNz3250 = 0
    var afterNz3250 = 0
    var removedPupil3250 = 0
    var removedInterior3250 = 0

    for (y3250 in 0 until h3250) {
        val row3250 = y3250 * w3250
        for (x3250 in 0 until w3250) {
            val idx3250 = row3250 + x3250
            val v3250 = out3250[idx3250].toInt() and 0xFF
            if (v3250 == 0) continue

            beforeNz3250++

            val xf3250 = x3250 + 0.5f
            val yf3250 = y3250 + 0.5f

            var killByPupil3250 = false
            if (pupilLocal3250 != null && pupilLocal3250.x.isFinite() && pupilLocal3250.y.isFinite()) {
                val dx3250 = (xf3250 - pupilLocal3250.x) / pupilKillRx3250
                val dy3250 = (yf3250 - pupilLocal3250.y) / pupilKillRy3250
                killByPupil3250 = dx3250 * dx3250 + dy3250 * dy3250 <= 1f
            }

            var killByInterior3250 = false
            if (hasGuide3250 && preSeedPointInsidePolygon3250(xf3250, yf3250, filGuideLocal3250)) {
                val d3250 = preSeedDistanceToPolylinePx3250(xf3250, yf3250, filGuideLocal3250)
                killByInterior3250 = d3250 > innerPreserveBandPx3250
            }

            if (killByPupil3250 || killByInterior3250) {
                out3250[idx3250] = 0.toByte()
                if (killByPupil3250) removedPupil3250++
                if (killByInterior3250 && !killByPupil3250) removedInterior3250++
            }
        }
    }

    for (i3250 in out3250.indices) {
        if ((out3250[i3250].toInt() and 0xFF) != 0) afterNz3250++
    }

    Log.d(
        TAG,
        "PRESEED_NO_INTERIOR3250[$eyeLabel3250] beforeNZ=$beforeNz3250 afterNZ=$afterNz3250 removedNZ=${beforeNz3250 - afterNz3250} removedPupil=$removedPupil3250 removedInterior=$removedInterior3250 guideN=${filGuideLocal3250.size} bandPx=${fmt13250(innerPreserveBandPx3250)}"
    )

    return out3250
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
        fun noEye3250(
            eyeLabel3250: String,
            edgeU83250: ByteArray,
            eyeLandmarksGlobal3250: List<List<PointF>>,
            pupilGlobal3250: PointF,
            roi3250: android.graphics.Rect,
            seedFilLocal3250: List<PointF>,
            w3250: Int,
            h3250: Int
        ): ByteArray {
            val stageName3250 = if (eyeLabel3250 == "OD") "eye_filter_od" else "eye_filter_oi"
            return traceStage3250(stageName3250) {
                applyRimOnlyEyeFilter3250(
                eyeLabel3250 = eyeLabel3250,
                rimOnlyEdgeU83250 = edgeU83250,
                eyeLandmarksGlobal3250 = eyeLandmarksGlobal3250,
                pupilGlobal3250 = pupilGlobal3250,
                roi3250 = roi3250,
                seedFilLocal3250 = seedFilLocal3250,
                pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace,
                w3250 = w3250,
                h3250 = h3250
                ).edgeU83250
            }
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
        val edgeForPolylineOd3250 = rimOnlyNoEyeOd3250.edgeU83250
        val edgeForPolylineOi3250 = rimOnlyNoEyeOi3250.edgeU83250
        val normalNoEyeOd3250 = noEye3250("OD", edgePackOd3250.rimOnlyNormalEdgeU83250 ?: rimOnlyEdgeOd3250, eyePolysOdForRim3250, pm.pupilOdForRoi, roiOdEdgeGlobal3250, filPtsOdLocalForSemantic3250, edgePackOd3250.w3250, edgePackOd3250.h3250)
        val lowNoEyeOd3250 = noEye3250("OD", edgePackOd3250.rimOnlyLowContrastEdgeU83250 ?: rimOnlyEdgeOd3250, eyePolysOdForRim3250, pm.pupilOdForRoi, roiOdEdgeGlobal3250, filPtsOdLocalForSemantic3250, edgePackOd3250.w3250, edgePackOd3250.h3250)
        val ultraNoEyeOd3250 = noEye3250("OD", edgePackOd3250.rimOnlyUltraLowEdgeU83250 ?: rimOnlyEdgeOd3250, eyePolysOdForRim3250, pm.pupilOdForRoi, roiOdEdgeGlobal3250, filPtsOdLocalForSemantic3250, edgePackOd3250.w3250, edgePackOd3250.h3250)
        val normalNoEyeOi3250 = noEye3250("OI", edgePackOi3250.rimOnlyNormalEdgeU83250 ?: rimOnlyEdgeOi3250, eyePolysOiForRim3250, pm.pupilOiForRoi, roiOiEdgeGlobal3250, filPtsOiLocalForSemantic3250, edgePackOi3250.w3250, edgePackOi3250.h3250)
        val lowNoEyeOi3250 = noEye3250("OI", edgePackOi3250.rimOnlyLowContrastEdgeU83250 ?: rimOnlyEdgeOi3250, eyePolysOiForRim3250, pm.pupilOiForRoi, roiOiEdgeGlobal3250, filPtsOiLocalForSemantic3250, edgePackOi3250.w3250, edgePackOi3250.h3250)
        val ultraNoEyeOi3250 = noEye3250("OI", edgePackOi3250.rimOnlyUltraLowEdgeU83250 ?: rimOnlyEdgeOi3250, eyePolysOiForRim3250, pm.pupilOiForRoi, roiOiEdgeGlobal3250, filPtsOiLocalForSemantic3250, edgePackOi3250.w3250, edgePackOi3250.h3250)
        val normalRawPolysOd3250 = extractRimOnlyPolys3250(
            edgePackOd3250.rimOnlyNormalEdgeU83250 ?: rimOnlyEdgeOd3250,
            edgePackOd3250.w3250,
            edgePackOd3250.h3250,
            edgePackOd3250.roiRectGlobal3250.left,
            edgePackOd3250.roiRectGlobal3250.top
        )

        val normalRawPolysOi3250 = extractRimOnlyPolys3250(
            edgePackOi3250.rimOnlyNormalEdgeU83250 ?: rimOnlyEdgeOi3250,
            edgePackOi3250.w3250,
            edgePackOi3250.h3250,
            edgePackOi3250.roiRectGlobal3250.left,
            edgePackOi3250.roiRectGlobal3250.top
        )

        val preSeedPupilOdLocal3250 = PointF(
            pm.pupilOdForRoi.x - edgePackOd3250.roiRectGlobal3250.left,
            pm.pupilOdForRoi.y - edgePackOd3250.roiRectGlobal3250.top
        )

        val preSeedPupilOiLocal3250 = PointF(
            pm.pupilOiForRoi.x - edgePackOi3250.roiRectGlobal3250.left,
            pm.pupilOiForRoi.y - edgePackOi3250.roiRectGlobal3250.top
        )

        val normalPolysOd3250 = extractRimOnlyPolys3250(
            normalNoEyeOd3250,
            edgePackOd3250.w3250,
            edgePackOd3250.h3250,
            edgePackOd3250.roiRectGlobal3250.left,
            edgePackOd3250.roiRectGlobal3250.top
        )

        val normalPolysOi3250 = extractRimOnlyPolys3250(
            normalNoEyeOi3250,
            edgePackOi3250.w3250,
            edgePackOi3250.h3250,
            edgePackOi3250.roiRectGlobal3250.left,
            edgePackOi3250.roiRectGlobal3250.top
        )
        val eyeVetoMaskOd3250 = rasterizeGlobalPolysToRoiMask3250(
            eyePolysOdForRim3250,
            roiOdEdgeGlobal3250,
            edgePackOd3250.w3250,
            edgePackOd3250.h3250,
            dilatePx3250 = eyeVetoMarginPx3250(roiSrc.pxPerMmGuessFace)
        )
        val eyeVetoMaskOi3250 = rasterizeGlobalPolysToRoiMask3250(
            eyePolysOiForRim3250,
            roiOiEdgeGlobal3250,
            edgePackOi3250.w3250,
            edgePackOi3250.h3250,
            dilatePx3250 = eyeVetoMarginPx3250(roiSrc.pxPerMmGuessFace)
        )
        val normalNoEyePolysOd3250 = filterNoEyePolylines3250(
            eyeLabel3250 = "OD",
            input3250 = normalPolysOd3250.polylines,
            eyeVetoMaskU83250 = eyeVetoMaskOd3250,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250,
            marginPx3250 = eyeVetoMarginPx3250(roiSrc.pxPerMmGuessFace)
        )
        val normalNoEyePolysOi3250 = filterNoEyePolylines3250(
            eyeLabel3250 = "OI",
            input3250 = normalPolysOi3250.polylines,
            eyeVetoMaskU83250 = eyeVetoMaskOi3250,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250,
            marginPx3250 = eyeVetoMarginPx3250(roiSrc.pxPerMmGuessFace)
        )

        dumpArcFilPolylineSource3250(
            ctx = ctx,
            grayRoiU83250 = edgePackOd3250.grayU83250,
            edgeForPolylineU83250 = rasterizePolysToEdgeU83250(
                normalNoEyePolysOd3250,
                edgePackOd3250.w3250,
                edgePackOd3250.h3250
            ),
            vetoMaskRoiU83250 = eyeVetoMaskOd3250,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250,
            roiRectGlobal3250 = roiOdEdgeGlobal3250,
            fitPts3250 = emptyList(),
            eyeLabel3250 = "OD",
            name3250 = "NOEYE_POLYLINES_BEFORE_PRESEED_OD"
        )

        dumpArcFilPolylineSource3250(
            ctx = ctx,
            grayRoiU83250 = edgePackOi3250.grayU83250,
            edgeForPolylineU83250 = rasterizePolysToEdgeU83250(
                normalNoEyePolysOi3250,
                edgePackOi3250.w3250,
                edgePackOi3250.h3250
            ),
            vetoMaskRoiU83250 = eyeVetoMaskOi3250,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250,
            roiRectGlobal3250 = roiOiEdgeGlobal3250,
            fitPts3250 = emptyList(),
            eyeLabel3250 = "OI",
            name3250 = "NOEYE_POLYLINES_BEFORE_PRESEED_OI"
        )

        val splitPolysOd3250 = splitPolylinesOnTangentBreak3250(
            eyeLabel3250 = "OD",
            input3250 = normalNoEyePolysOd3250,
            holeCenter3250 = preSeedPupilOdLocal3250,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250
        )

        val splitPolysOi3250 = splitPolylinesOnTangentBreak3250(
            eyeLabel3250 = "OI",
            input3250 = normalNoEyePolysOi3250,
            holeCenter3250 = preSeedPupilOiLocal3250,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250
        )

        val preSeedLinePolysOd3250 = filterPreSeedLineEvidence3250(
            eyeLabel3250 = "OD",
            input3250 = splitPolysOd3250,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250,
            pupilLocal3250 = preSeedPupilOdLocal3250
        )

        val preSeedLinePolysOi3250 = filterPreSeedLineEvidence3250(
            eyeLabel3250 = "OI",
            input3250 = splitPolysOi3250,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250,
            pupilLocal3250 = preSeedPupilOiLocal3250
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

        if (DEBUG_ARCFIL_GRAY_FIT_DUMP_3250) {
            dumpArcFilPolylineSource3250(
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

            dumpArcFilPolylineSource3250(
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
        val filSeedGateOd3250 = filterByFilSeedStructuralGate3250(
            ctx3250 = ctx,
            eyeLabel3250 = "OD",
            input3250 = preSeedLinePolysOd3250,
            filSeedPtsLocal3250 = filPtsOdLocalForSemantic3250,
            pupilLocal3250 = preSeedPupilOdLocal3250,
            grayRoiU83250 = edgePackOd3250.grayU83250,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250
        )
        val filSeedGateOi3250 = filterByFilSeedStructuralGate3250(
            ctx3250 = ctx,
            eyeLabel3250 = "OI",
            input3250 = preSeedLinePolysOi3250,
            filSeedPtsLocal3250 = filPtsOiLocalForSemantic3250,
            pupilLocal3250 = preSeedPupilOiLocal3250,
            grayRoiU83250 = edgePackOi3250.grayU83250,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250
        )
        val lowPolysOd3250 = if (USE_NORMAL_POLYLINES_DIRECT_TO_SELECTOR_3250) {
            EdgeMapPolylineDebug3250.Result3250(emptyList(), edgePackOd3250.w3250, edgePackOd3250.h3250)
        } else {
            extractRimOnlyPolys3250(lowNoEyeOd3250, edgePackOd3250.w3250, edgePackOd3250.h3250, edgePackOd3250.roiRectGlobal3250.left, edgePackOd3250.roiRectGlobal3250.top)
        }
        val ultraPolysOd3250 = if (USE_NORMAL_POLYLINES_DIRECT_TO_SELECTOR_3250) {
            EdgeMapPolylineDebug3250.Result3250(emptyList(), edgePackOd3250.w3250, edgePackOd3250.h3250)
        } else {
            extractRimOnlyPolys3250(ultraNoEyeOd3250, edgePackOd3250.w3250, edgePackOd3250.h3250, edgePackOd3250.roiRectGlobal3250.left, edgePackOd3250.roiRectGlobal3250.top)
        }
        val lowPolysOi3250 = if (USE_NORMAL_POLYLINES_DIRECT_TO_SELECTOR_3250) {
            EdgeMapPolylineDebug3250.Result3250(emptyList(), edgePackOi3250.w3250, edgePackOi3250.h3250)
        } else {
            extractRimOnlyPolys3250(lowNoEyeOi3250, edgePackOi3250.w3250, edgePackOi3250.h3250, edgePackOi3250.roiRectGlobal3250.left, edgePackOi3250.roiRectGlobal3250.top)
        }
        val ultraPolysOi3250 = if (USE_NORMAL_POLYLINES_DIRECT_TO_SELECTOR_3250) {
            EdgeMapPolylineDebug3250.Result3250(emptyList(), edgePackOi3250.w3250, edgePackOi3250.h3250)
        } else {
            extractRimOnlyPolys3250(ultraNoEyeOi3250, edgePackOi3250.w3250, edgePackOi3250.h3250, edgePackOi3250.roiRectGlobal3250.left, edgePackOi3250.roiRectGlobal3250.top)
        }

        val rawPolysOd3250: EdgeMapPolylineDebug3250.Result3250
        val rawPolysOi3250: EdgeMapPolylineDebug3250.Result3250
        val polylineSourceLabel3250: String
        if (USE_NORMAL_POLYLINES_DIRECT_TO_SELECTOR_3250) {
            rawPolysOd3250 = EdgeMapPolylineDebug3250.Result3250(
                filSeedGateOd3250.polys3250,
                edgePackOd3250.w3250,
                edgePackOd3250.h3250
            )

            rawPolysOi3250 = EdgeMapPolylineDebug3250.Result3250(
                filSeedGateOi3250.polys3250,
                edgePackOi3250.w3250,
                edgePackOi3250.h3250
            )

            polylineSourceLabel3250 = "NORMAL_DIRECT_PRESEED_FIL_SEED_GATED_POLYLINES"

            Log.d(
                TAG,
                "NORMAL_DIRECT_SELECTOR3250[OD] normalPolys=${normalRawPolysOd3250.polylines.size} " +
                        "postEyeFilterPolys=${normalPolysOd3250.polylines.size} " +
                        "preSeedLinePolys=${preSeedLinePolysOd3250.size} " +
                        "filSeedGatedPolys=${filSeedGateOd3250.polys3250.size} " +
                        "usedAsOfficial=true bypassedFusion=true bypassedLowUltra=true bypassedPostFusion=true"
            )

            Log.d(
                TAG,
                "NORMAL_DIRECT_SELECTOR3250[OI] normalPolys=${normalRawPolysOi3250.polylines.size} " +
                        "postEyeFilterPolys=${normalPolysOi3250.polylines.size} " +
                        "preSeedLinePolys=${preSeedLinePolysOi3250.size} " +
                        "filSeedGatedPolys=${filSeedGateOi3250.polys3250.size} " +
                        "usedAsOfficial=true bypassedFusion=true bypassedLowUltra=true bypassedPostFusion=true"
            )
         } else {
            val fusedPolysOd3250 = FusedRimPolylineBuilder3250.build3250(
                eyeLabel3250 = "OD",
                inputs3250 = listOf(
                    FusedRimPolylineBuilder3250.ProfileInput3250(FusedRimPolylineBuilder3250.Profile3250.NORMAL, normalPolysOd3250.polylines),
                    FusedRimPolylineBuilder3250.ProfileInput3250(FusedRimPolylineBuilder3250.Profile3250.LOW_CONTRAST, lowPolysOd3250.polylines),
                    FusedRimPolylineBuilder3250.ProfileInput3250(FusedRimPolylineBuilder3250.Profile3250.ULTRA_LOW, ultraPolysOd3250.polylines)
                ),
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                filPtsLocal3250 = filPtsOdLocalForSemantic3250,
                ctx3250 = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                anatomyPolysLocal3250 = anatomyPolysOdLocal3250,
                debugVerbose3250 = DEBUG_VERBOSE_3250
            )
            val fusedPolysOi3250 = FusedRimPolylineBuilder3250.build3250(
                eyeLabel3250 = "OI",
                inputs3250 = listOf(
                    FusedRimPolylineBuilder3250.ProfileInput3250(FusedRimPolylineBuilder3250.Profile3250.NORMAL, normalPolysOi3250.polylines),
                    FusedRimPolylineBuilder3250.ProfileInput3250(FusedRimPolylineBuilder3250.Profile3250.LOW_CONTRAST, lowPolysOi3250.polylines),
                    FusedRimPolylineBuilder3250.ProfileInput3250(FusedRimPolylineBuilder3250.Profile3250.ULTRA_LOW, ultraPolysOi3250.polylines)
                ),
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                filPtsLocal3250 = filPtsOiLocalForSemantic3250,
                ctx3250 = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                anatomyPolysLocal3250 = anatomyPolysOiLocal3250,
                debugVerbose3250 = DEBUG_VERBOSE_3250
            )
            val postFusionCleanOd3250 = PostFusionAnatomyPolylineVeto3250.apply3250(
                side3250 = "OD",
                polylines3250 = fusedPolysOd3250.fusedPolys3250,
                anatomyPolysLocal3250 = anatomyPolysOdLocal3250,
                filPtsLocal3250 = filPtsOdLocalForSemantic3250
            )
            val postFusionCleanOi3250 = PostFusionAnatomyPolylineVeto3250.apply3250(
                side3250 = "OI",
                polylines3250 = fusedPolysOi3250.fusedPolys3250,
                anatomyPolysLocal3250 = anatomyPolysOiLocal3250,
                filPtsLocal3250 = filPtsOiLocalForSemantic3250
            )
            rawPolysOd3250 = EdgeMapPolylineDebug3250.Result3250(postFusionCleanOd3250.polylines3250, edgePackOd3250.w3250, edgePackOd3250.h3250)
            rawPolysOi3250 = EdgeMapPolylineDebug3250.Result3250(postFusionCleanOi3250.polylines3250, edgePackOi3250.w3250, edgePackOi3250.h3250)
            polylineSourceLabel3250 = "POST_FUSION_CLEAN_POLYLINES"
        }

        Log.d(
            TAG,
            "POLYLINE_SOURCE3250[OD] source=$polylineSourceLabel3250 " +
                    "edgeNZ=${countNzU83250(if (USE_NORMAL_POLYLINES_DIRECT_TO_SELECTOR_3250) normalNoEyeOd3250 else edgeForPolylineOd3250)} " +
                    "normalPolys=${normalPolysOd3250.polylines.size} " +
                    "preSeedLinePolys=${preSeedLinePolysOd3250.size} " +
                    "filSeedGatedPolys=${if (USE_NORMAL_POLYLINES_DIRECT_TO_SELECTOR_3250) filSeedGateOd3250.polys3250.size else -1} " +
                    "officialPolys=${rawPolysOd3250.polylines.size} official=true"
        )

        Log.d(
            TAG,
            "POLYLINE_SOURCE3250[OI] source=$polylineSourceLabel3250 " +
                    "edgeNZ=${countNzU83250(if (USE_NORMAL_POLYLINES_DIRECT_TO_SELECTOR_3250) normalNoEyeOi3250 else edgeForPolylineOi3250)} " +
                    "normalPolys=${normalPolysOi3250.polylines.size} " +
                    "preSeedLinePolys=${preSeedLinePolysOi3250.size} " +
                    "filSeedGatedPolys=${if (USE_NORMAL_POLYLINES_DIRECT_TO_SELECTOR_3250) filSeedGateOi3250.polys3250.size else -1} " +
                    "officialPolys=${rawPolysOi3250.polylines.size} official=true"
        )
        val pupilOdLocal3250 = PointF(
            pm.pupilOdForRoi.x - edgePackOd3250.roiRectGlobal3250.left,
            pm.pupilOdForRoi.y - edgePackOd3250.roiRectGlobal3250.top
        )
        val pupilOiLocal3250 = PointF(
            pm.pupilOiForRoi.x - edgePackOi3250.roiRectGlobal3250.left,
            pm.pupilOiForRoi.y - edgePackOi3250.roiRectGlobal3250.top
        )

        val filOdLocal3250 = (packOd?.polylineGlobal3250 ?: emptyList()).map {
            PointF(it.x - edgePackOd3250.roiRectGlobal3250.left, it.y - edgePackOd3250.roiRectGlobal3250.top)
        }
        val filOiLocal3250 = (packOi?.polylineGlobal3250 ?: emptyList()).map {
            PointF(it.x - edgePackOi3250.roiRectGlobal3250.left, it.y - edgePackOi3250.roiRectGlobal3250.top)
        }

        val evidenceMapOd3250 = DnpEvidenceMapBuilder3250.fromResolvedEvidence3250(
            EyeEvidenceMap3250(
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
                edgeRoiU83250 = rimOnlyNoEyeOd3250.edgeU83250,
                pupilLocal3250 = pupilOdLocal3250,
                filLocal3250 = filOdLocal3250,
                pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace,
                rawPolys3250 = rawPolysOd3250.polylines,
                coordinateContract3250 = DnpCoordinateContract3250(
                    space3250 = "ROI_LOCAL",
                    roiGlobal3250 = RectF(
                        edgePackOd3250.roiRectGlobal3250.left.toFloat(),
                        edgePackOd3250.roiRectGlobal3250.top.toFloat(),
                        edgePackOd3250.roiRectGlobal3250.right.toFloat(),
                        edgePackOd3250.roiRectGlobal3250.bottom.toFloat()
                    ),
                    width3250 = edgePackOd3250.w3250,
                    height3250 = edgePackOd3250.h3250,
                    source3250 = polylineSourceLabel3250
                ),
                source3250 = polylineSourceLabel3250
            )
        )
        val evidenceMapOi3250 = DnpEvidenceMapBuilder3250.fromResolvedEvidence3250(
            EyeEvidenceMap3250(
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
                edgeRoiU83250 = rimOnlyNoEyeOi3250.edgeU83250,
                pupilLocal3250 = pupilOiLocal3250,
                filLocal3250 = filOiLocal3250,
                pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace,
                rawPolys3250 = rawPolysOi3250.polylines,
                coordinateContract3250 = DnpCoordinateContract3250(
                    space3250 = "ROI_LOCAL",
                    roiGlobal3250 = RectF(
                        edgePackOi3250.roiRectGlobal3250.left.toFloat(),
                        edgePackOi3250.roiRectGlobal3250.top.toFloat(),
                        edgePackOi3250.roiRectGlobal3250.right.toFloat(),
                        edgePackOi3250.roiRectGlobal3250.bottom.toFloat()
                    ),
                    width3250 = edgePackOi3250.w3250,
                    height3250 = edgePackOi3250.h3250,
                    source3250 = polylineSourceLabel3250
                ),
                source3250 = polylineSourceLabel3250
            )
        )
        Log.d(
            TAG,
            "CONSTRUCTION_CONTRACT3250[OD] stage=construction source=${evidenceMapOd3250.source3250} " +
                "roi=${formatRectF3250(evidenceMapOd3250.roiGlobal3250)} rawPolys=${evidenceMapOd3250.rawPolys3250.size} " +
                "filPts=${evidenceMapOd3250.filLocal3250.size} pupil=${formatPointF3250(evidenceMapOd3250.pupilLocal3250)} " +
                "coord=${evidenceMapOd3250.coordinateContract3250.space3250}"
        )
        Log.d(
            TAG,
            "CONSTRUCTION_CONTRACT3250[OI] stage=construction source=${evidenceMapOi3250.source3250} " +
                "roi=${formatRectF3250(evidenceMapOi3250.roiGlobal3250)} rawPolys=${evidenceMapOi3250.rawPolys3250.size} " +
                "filPts=${evidenceMapOi3250.filLocal3250.size} pupil=${formatPointF3250(evidenceMapOi3250.pupilLocal3250)} " +
                "coord=${evidenceMapOi3250.coordinateContract3250.space3250}"
        )

        val observedRimSeedOd3250 = traceStage3250("seed_window") {
            buildObservedRimSeedBox3250(
                eyeLabel3250 = "OD",
                rawPolys3250 = rawPolysOd3250.polylines,
                filGeomLocal3250 = filOdLocal3250,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace,
                filHboxMm3250 = filHboxMm,
                filVboxMm3250 = filVboxMm
            )
        }
        val observedRimSeedOi3250 = traceStage3250("seed_window") {
            buildObservedRimSeedBox3250(
                eyeLabel3250 = "OI",
                rawPolys3250 = rawPolysOi3250.polylines,
                filGeomLocal3250 = filOiLocal3250,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace,
                filHboxMm3250 = filHboxMm,
                filVboxMm3250 = filVboxMm
            )
        }
        Log.d(
            TAG,
            "FIL_SEED_EVIDENCE_CONTRACT3250 side=OD seedX0=${fmt13250(observedRimSeedOd3250.center3250.x)} " +
                "seedY0=${fmt13250(observedRimSeedOd3250.center3250.y)} " +
                "seedEvidencePolys=${observedRimSeedOd3250.seedEvidencePolys3250.size} " +
                "preSeedPolys=${rawPolysOd3250.polylines.size} source=rimStructural_from_observed_seed usesAllEdge=false"
        )
        Log.d(
            TAG,
            "FIL_SEED_EVIDENCE_CONTRACT3250 side=OI seedX0=${fmt13250(observedRimSeedOi3250.center3250.x)} " +
                "seedY0=${fmt13250(observedRimSeedOi3250.center3250.y)} " +
                "seedEvidencePolys=${observedRimSeedOi3250.seedEvidencePolys3250.size} " +
                "preSeedPolys=${rawPolysOi3250.polylines.size} source=rimStructural_from_observed_seed usesAllEdge=false"
        )
        if (DEBUG_ARCFIL_GRAY_FIT_DUMP_3250) {
            dumpSeedPrefit3250(
                ctx = ctx,
                eyeLabel3250 = "OD",
                grayRoiU83250 = edgePackOd3250.grayU83250,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                allPolys3250 = rawPolysOd3250.polylines,
                seedEvidencePolys3250 = observedRimSeedOd3250.seedEvidencePolys3250,
                filSeedLocal3250 = observedRimSeedOd3250.filLocal3250,
                pupilLocal3250 = pupilOdLocal3250,
                name3250 = "SEED_PREFIT_OD"
            )
            dumpSeedPrefit3250(
                ctx = ctx,
                eyeLabel3250 = "OI",
                grayRoiU83250 = edgePackOi3250.grayU83250,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                allPolys3250 = rawPolysOi3250.polylines,
                seedEvidencePolys3250 = observedRimSeedOi3250.seedEvidencePolys3250,
                filSeedLocal3250 = observedRimSeedOi3250.filLocal3250,
                pupilLocal3250 = pupilOiLocal3250,
                name3250 = "SEED_PREFIT_OI"
            )
        }
        val filSeedValidationOd3250 = validateFilSeedAgainstEvidence3250(
            eyeLabel3250 = "OD",
            filSeedLocal3250 = observedRimSeedOd3250.filLocal3250,
            seedEvidencePolys3250 = observedRimSeedOd3250.seedEvidencePolys3250,
            isLeftEyeInPhoto3250 = pm.pupilOdForRoi.x < roiSrc.midXBridgeGlobal3250
        )
        val filSeedValidationOi3250 = validateFilSeedAgainstEvidence3250(
            eyeLabel3250 = "OI",
            filSeedLocal3250 = observedRimSeedOi3250.filLocal3250,
            seedEvidencePolys3250 = observedRimSeedOi3250.seedEvidencePolys3250,
            isLeftEyeInPhoto3250 = pm.pupilOiForRoi.x < roiSrc.midXBridgeGlobal3250
        )
        val seedWindowPolysOd3250 = traceStage3250("seed_window") {
            filterPolysToSeedSearchWindow3250("OD", rawPolysOd3250.polylines, observedRimSeedOd3250)
        }
        val seedWindowPolysOi3250 = traceStage3250("seed_window") {
            filterPolysToSeedSearchWindow3250("OI", rawPolysOi3250.polylines, observedRimSeedOi3250)
        }

        val arcCandidateLimitOd3250 = traceStage3250("role_classification") {
            selectStructuralArcFilCandidates3250(
                eyeLabel3250 = "OD",
                input3250 = rawPolysOd3250.polylines,
                filPtsLocal3250 = observedRimSeedOd3250.filLocal3250,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                ctx3250 = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                edgeU83250 = rimOnlyNoEyeOd3250.edgeU83250,
                maxPoseKeep3250 = MAX_ARCFIL_CANDIDATES_3250,
                maxSupportKeep3250 = MAX_ARCFIL_SUPPORT_CANDIDATES_3250,
                maxDrawKeep3250 = MAX_ARCFIL_DRAW_CANDIDATES_3250
            )
        }
        val arcCandidateLimitOi3250 = traceStage3250("role_classification") {
            selectStructuralArcFilCandidates3250(
                eyeLabel3250 = "OI",
                input3250 = rawPolysOi3250.polylines,
                filPtsLocal3250 = observedRimSeedOi3250.filLocal3250,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                ctx3250 = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                edgeU83250 = rimOnlyNoEyeOi3250.edgeU83250,
                maxPoseKeep3250 = MAX_ARCFIL_CANDIDATES_3250,
                maxSupportKeep3250 = MAX_ARCFIL_SUPPORT_CANDIDATES_3250,
                maxDrawKeep3250 = MAX_ARCFIL_DRAW_CANDIDATES_3250
            )
        }
        val bottomNormalOd3250 = preFitBottomCount3250(normalPolysOd3250.polylines, observedRimSeedOd3250.filLocal3250)
        val bottomLowOd3250 = preFitBottomCount3250(lowPolysOd3250.polylines, observedRimSeedOd3250.filLocal3250)
        val bottomUltraOd3250 = preFitBottomCount3250(ultraPolysOd3250.polylines, observedRimSeedOd3250.filLocal3250)
        val bottomFusedOd3250 = preFitBottomCount3250(rawPolysOd3250.polylines, observedRimSeedOd3250.filLocal3250)
        val bottomPoseOd3250 = preFitBottomCount3250(arcCandidateLimitOd3250.posePolys3250, observedRimSeedOd3250.filLocal3250)
        val bottomSeedWindowOd3250 = preFitBottomCount3250(seedWindowPolysOd3250, observedRimSeedOd3250.filLocal3250)
        val bottomSupportOd3250 = preFitBottomCount3250(arcCandidateLimitOd3250.supportPolys3250, observedRimSeedOd3250.filLocal3250)

        val bottomNormalOi3250 = preFitBottomCount3250(normalPolysOi3250.polylines, observedRimSeedOi3250.filLocal3250)
        val bottomLowOi3250 = preFitBottomCount3250(lowPolysOi3250.polylines, observedRimSeedOi3250.filLocal3250)
        val bottomUltraOi3250 = preFitBottomCount3250(ultraPolysOi3250.polylines, observedRimSeedOi3250.filLocal3250)
        val bottomFusedOi3250 = preFitBottomCount3250(rawPolysOi3250.polylines, observedRimSeedOi3250.filLocal3250)
        val bottomPoseOi3250 = preFitBottomCount3250(arcCandidateLimitOi3250.posePolys3250, observedRimSeedOi3250.filLocal3250)
        val bottomSeedWindowOi3250 = preFitBottomCount3250(seedWindowPolysOi3250, observedRimSeedOi3250.filLocal3250)
        val bottomSupportOi3250 = preFitBottomCount3250(arcCandidateLimitOi3250.supportPolys3250, observedRimSeedOi3250.filLocal3250)

        Log.d(TAG, "DEBUG_DUMPS3250 edge=$DEBUG_EDGE_DUMPS_3250 arcGrayFit=$DEBUG_ARCFIL_GRAY_FIT_DUMP_3250")

        val arcPosePolysOd3250 = arcCandidateLimitOd3250.posePolys3250
        val arcPosePolysOi3250 = arcCandidateLimitOi3250.posePolys3250
        val arcObservedPolysOd3250 = mergeArcObservedPolys3250(
            pose3250 = arcPosePolysOd3250,
            support3250 = arcCandidateLimitOd3250.supportPolys3250
        )
        val arcObservedPolysOi3250 = mergeArcObservedPolys3250(
            pose3250 = arcPosePolysOi3250,
            support3250 = arcCandidateLimitOi3250.supportPolys3250
        )
        val bottomObservedOd3250 = preFitBottomCount3250(arcObservedPolysOd3250, observedRimSeedOd3250.filLocal3250)
        val bottomObservedOi3250 = preFitBottomCount3250(arcObservedPolysOi3250, observedRimSeedOi3250.filLocal3250)
        val arcInnerCandidatePolysOd3250 = arcCandidateLimitOd3250.innerAuditPolys3250
        val arcInnerCandidatePolysOi3250 = arcCandidateLimitOi3250.innerAuditPolys3250
        val officialFusedPolysOd3250 = rawPolysOd3250.polylines
        val officialFusedPolysOi3250 = rawPolysOi3250.polylines
        val previousConsumedOd3250 = arcPosePolysOd3250.size
        val previousConsumedOi3250 = arcPosePolysOi3250.size
        Log.d(
            TAG,
            "OBSERVED_RIM_SEED_TO_ARCFIT3250[OD] stage=seed source=${observedRimSeedOd3250.source3250} reason=${observedRimSeedOd3250.rejectReason3250} fitState=NA " +
                    "seedValid=${observedRimSeedOd3250.seedValid3250} reason=${observedRimSeedOd3250.rejectReason3250} " +
                    "center=${formatPointF3250(observedRimSeedOd3250.center3250)} " +
                    "box=${formatRectF3250(observedRimSeedOd3250.observedSeedBox3250)} " +
                    "pxmm=${fmt33250(observedRimSeedOd3250.pxPerMmSeed3250)} " +
                    "officialPolys=${rawPolysOd3250.polylines.size} seedWindowPolys=${seedWindowPolysOd3250.size} pose=${arcCandidateLimitOd3250.posePolys3250.size}"
        )

        Log.d(
            TAG,
            "OBSERVED_RIM_SEED_TO_ARCFIT3250[OI] stage=seed source=${observedRimSeedOi3250.source3250} reason=${observedRimSeedOi3250.rejectReason3250} fitState=NA " +
                    "seedValid=${observedRimSeedOi3250.seedValid3250} reason=${observedRimSeedOi3250.rejectReason3250} " +
                    "center=${formatPointF3250(observedRimSeedOi3250.center3250)} " +
                    "box=${formatRectF3250(observedRimSeedOi3250.observedSeedBox3250)} " +
                    "pxmm=${fmt33250(observedRimSeedOi3250.pxPerMmSeed3250)} " +
                    "officialPolys=${rawPolysOi3250.polylines.size} seedWindowPolys=${seedWindowPolysOi3250.size} pose=${arcCandidateLimitOi3250.posePolys3250.size}"
        )
        val observedInnerSeedOd3250 = ObservedInnerSeed3250(
            filLocal3250 = observedRimSeedOd3250.filLocal3250,
            center3250 = observedRimSeedOd3250.center3250,
            pxPerMmSeed3250 = observedRimSeedOd3250.pxPerMmSeed3250,
            source3250 = observedRimSeedOd3250.source3250,
            bottomYSeed3250 = observedRimSeedOd3250.observedSeedBox3250.bottom,
            nasalXSeed3250 = observedRimSeedOd3250.observedSeedBox3250.left,
            temporalXSeed3250 = observedRimSeedOd3250.observedSeedBox3250.right,
            seedValid3250 = observedRimSeedOd3250.seedValid3250,
            rejectReason3250 = observedRimSeedOd3250.rejectReason3250
        )
        val observedInnerSeedOi3250 = ObservedInnerSeed3250(
            filLocal3250 = observedRimSeedOi3250.filLocal3250,
            center3250 = observedRimSeedOi3250.center3250,
            pxPerMmSeed3250 = observedRimSeedOi3250.pxPerMmSeed3250,
            source3250 = observedRimSeedOi3250.source3250,
            bottomYSeed3250 = observedRimSeedOi3250.observedSeedBox3250.bottom,
            nasalXSeed3250 = observedRimSeedOi3250.observedSeedBox3250.left,
            temporalXSeed3250 = observedRimSeedOi3250.observedSeedBox3250.right,
            seedValid3250 = observedRimSeedOi3250.seedValid3250,
            rejectReason3250 = observedRimSeedOi3250.rejectReason3250
        )

        if (BYPASS_INNER_CANDIDATE_SELECTOR_TO_ARCFIT3250) {
            Log.d(TAG, "INNER_CANDIDATE_SELECTOR_BYPASS3250[OD] stage=detection enabled=true source=INNER_AUTHORITY_CONFIRMED_TO_ARCFIT reason=legacy_bypass_flag_selector_still_runs fitState=NA postEyeFilterPolys=${rawPolysOd3250.polylines.size} innerCandidates=${arcInnerCandidatePolysOd3250.size} previousConsumed=$previousConsumedOd3250 arcInputCount=${arcPosePolysOd3250.size} selectorIgnored=false selectorExecuted=true")
            Log.d(TAG, "INNER_CANDIDATE_SELECTOR_BYPASS3250[OI] stage=detection enabled=true source=INNER_AUTHORITY_CONFIRMED_TO_ARCFIT reason=legacy_bypass_flag_selector_still_runs fitState=NA postEyeFilterPolys=${rawPolysOi3250.polylines.size} innerCandidates=${arcInnerCandidatePolysOi3250.size} previousConsumed=$previousConsumedOi3250 arcInputCount=${arcPosePolysOi3250.size} selectorIgnored=false selectorExecuted=true")
        }

        Log.d(TAG, "INNER_CONSUMED_ARCFIL_INPUT3250[OD] official=${officialFusedPolysOd3250.size} pose=${arcPosePolysOd3250.size} source=${arcPosePolysOd3250.size}")
        Log.d(TAG, "INNER_CONSUMED_ARCFIL_INPUT3250[OI] official=${officialFusedPolysOi3250.size} pose=${arcPosePolysOi3250.size} source=${arcPosePolysOi3250.size}")
        Log.d(
            TAG,
            "ARCFIT_INPUT_SPLIT3250[OD] stage=prefit source=PRE_EYEPREFIT_ACCOUNTING reason=before_eyeprefit_builder fitState=NA full=${officialFusedPolysOd3250.size} seedWindow=${seedWindowPolysOd3250.size} " +
                "pose=${arcPosePolysOd3250.size} support=${arcCandidateLimitOd3250.supportPolys3250.size} " +
                "observed=${arcObservedPolysOd3250.size} observedMinusPose=${arcObservedPolysOd3250.size - arcPosePolysOd3250.size}"
        )
        Log.d(
            TAG,
            "ARCFIT_INPUT_SPLIT3250[OI] stage=prefit source=PRE_EYEPREFIT_ACCOUNTING reason=before_eyeprefit_builder fitState=NA full=${officialFusedPolysOi3250.size} seedWindow=${seedWindowPolysOi3250.size} " +
                "pose=${arcPosePolysOi3250.size} support=${arcCandidateLimitOi3250.supportPolys3250.size} " +
                "observed=${arcObservedPolysOi3250.size} observedMinusPose=${arcObservedPolysOi3250.size - arcPosePolysOi3250.size}"
        )
        if (arcPosePolysOd3250.isEmpty() && arcCandidateLimitOd3250.supportPolys3250.isNotEmpty()) {
            Log.w(TAG, "ARCFIT_POSE_EMPTY_WITH_SUPPORT3250[OD] stage=prefit source=PRE_EYEPREFIT_ACCOUNTING reason=no_pose_with_support fitState=NO_RESULT pose=0 support=${arcCandidateLimitOd3250.supportPolys3250.size} action=skip_arcfit_if_pose_required")
        }
        if (arcPosePolysOi3250.isEmpty() && arcCandidateLimitOi3250.supportPolys3250.isNotEmpty()) {
            Log.w(TAG, "ARCFIT_POSE_EMPTY_WITH_SUPPORT3250[OI] stage=prefit source=PRE_EYEPREFIT_ACCOUNTING reason=no_pose_with_support fitState=NO_RESULT pose=0 support=${arcCandidateLimitOi3250.supportPolys3250.size} action=skip_arcfit_if_pose_required")
        }

        val arcDrawPolysOd3250 = arcPosePolysOd3250
        val arcDrawPolysOi3250 = arcPosePolysOi3250
        val officialFusedEdgeOd3250 = rasterizePolysToEdgeU83250(officialFusedPolysOd3250, edgePackOd3250.w3250, edgePackOd3250.h3250)
        val officialFusedEdgeOi3250 = rasterizePolysToEdgeU83250(officialFusedPolysOi3250, edgePackOi3250.w3250, edgePackOi3250.h3250)
        val innerScoreEdgeOd3250 = rasterizePolysToEdgeU83250(arcPosePolysOd3250, edgePackOd3250.w3250, edgePackOd3250.h3250)
        val innerScoreEdgeOi3250 = rasterizePolysToEdgeU83250(arcPosePolysOi3250, edgePackOi3250.w3250, edgePackOi3250.h3250)
        val observedInputEdgeOd3250 = rasterizePolysToEdgeU83250(arcObservedPolysOd3250, edgePackOd3250.w3250, edgePackOd3250.h3250)
        val observedInputEdgeOi3250 = rasterizePolysToEdgeU83250(arcObservedPolysOi3250, edgePackOi3250.w3250, edgePackOi3250.h3250)
        val innerCandidatesEdgeOd3250 = rasterizePolysToEdgeU83250(arcInnerCandidatePolysOd3250, edgePackOd3250.w3250, edgePackOd3250.h3250)
        val innerCandidatesEdgeOi3250 = rasterizePolysToEdgeU83250(arcInnerCandidatePolysOi3250, edgePackOi3250.w3250, edgePackOi3250.h3250)
        val outerValidationEdgeOd3250 = rasterizePolysToEdgeU83250(arcCandidateLimitOd3250.supportPolys3250, edgePackOd3250.w3250, edgePackOd3250.h3250)
        val outerValidationEdgeOi3250 = rasterizePolysToEdgeU83250(arcCandidateLimitOi3250.supportPolys3250, edgePackOi3250.w3250, edgePackOi3250.h3250)
        val officialFusedHashOd3250 = polyListHash3250(officialFusedPolysOd3250)
        val officialFusedHashOi3250 = polyListHash3250(officialFusedPolysOi3250)
        val arcPoseHashOd3250 = polyListHash3250(arcPosePolysOd3250)
        val arcPoseHashOi3250 = polyListHash3250(arcPosePolysOi3250)
        val arcSupportHashOd3250 = polyListHash3250(arcCandidateLimitOd3250.supportPolys3250)
        val arcSupportHashOi3250 = polyListHash3250(arcCandidateLimitOi3250.supportPolys3250)
        val arcObservedHashOd3250 = polyListHash3250(arcObservedPolysOd3250)
        val arcObservedHashOi3250 = polyListHash3250(arcObservedPolysOi3250)
        val arcInputHashOd3250 = polyListHash3250(arcPosePolysOd3250)
        val arcInputHashOi3250 = polyListHash3250(arcPosePolysOi3250)
        val expectedArcInputHashOd3250 = if (BYPASS_INNER_CANDIDATE_SELECTOR_TO_ARCFIT3250) {
            arcPoseHashOd3250
        } else {
            arcPoseHashOd3250
        }
        val expectedArcInputHashOi3250 = if (BYPASS_INNER_CANDIDATE_SELECTOR_TO_ARCFIT3250) {
            arcPoseHashOi3250
        } else {
            arcPoseHashOi3250
        }
        val arcPolylineSourceLabel3250 = if (BYPASS_INNER_CANDIDATE_SELECTOR_TO_ARCFIT3250) {
            "INNER_AUTHORITY_CONFIRMED_TO_ARCFIT"
        } else {
            "INNER_CONSUMED_ONLY"
        }
        val useFilFitLocalOd3250 =
            observedInnerSeedOd3250.seedValid3250 &&
                filSeedValidationOd3250.validated3250 &&
                observedRimSeedOd3250.seedEvidencePolys3250.isNotEmpty()
        val useFilFitLocalOi3250 =
            observedInnerSeedOi3250.seedValid3250 &&
                filSeedValidationOi3250.validated3250 &&
                observedRimSeedOi3250.seedEvidencePolys3250.isNotEmpty()
        val arcFitObservedInputOd3250 =
            if (useFilFitLocalOd3250) observedRimSeedOd3250.seedEvidencePolys3250 else arcObservedPolysOd3250
        val arcFitObservedInputOi3250 =
            if (useFilFitLocalOi3250) observedRimSeedOi3250.seedEvidencePolys3250 else arcObservedPolysOi3250
        val arcFitPoseInputOd3250 =
            if (useFilFitLocalOd3250) observedRimSeedOd3250.seedEvidencePolys3250 else arcPosePolysOd3250
        val arcFitPoseInputOi3250 =
            if (useFilFitLocalOi3250) observedRimSeedOi3250.seedEvidencePolys3250 else arcPosePolysOi3250
        val arcFitFilInputOd3250 =
            if (useFilFitLocalOd3250) filSeedValidationOd3250.rotatedFilLocal3250 else observedInnerSeedOd3250.filLocal3250
        val arcFitFilInputOi3250 =
            if (useFilFitLocalOi3250) filSeedValidationOi3250.rotatedFilLocal3250 else observedInnerSeedOi3250.filLocal3250
        val arcFitPathOd3250 = if (useFilFitLocalOd3250) "FILFIT_LOCAL" else "FALLBACK_CURRENT"
        val arcFitPathOi3250 = if (useFilFitLocalOi3250) "FILFIT_LOCAL" else "FALLBACK_CURRENT"
        Log.d(
            TAG,
            "FILFIT_PATH_CONTRACT3250 side=OD stage=prefit source=$arcFitPathOd3250 reason=seed_validation_route fitState=NA path=$arcFitPathOd3250 usesFilSeed=true " +
                "validatedAgainst=seedEvidencePolys seedValidated=${filSeedValidationOd3250.validated3250} " +
                "supportRatio=${fmt33250(filSeedValidationOd3250.supportRatio3250)}"
        )
        Log.d(
            TAG,
            "FILFIT_PATH_CONTRACT3250 side=OI stage=prefit source=$arcFitPathOi3250 reason=seed_validation_route fitState=NA path=$arcFitPathOi3250 usesFilSeed=true " +
                "validatedAgainst=seedEvidencePolys seedValidated=${filSeedValidationOi3250.validated3250} " +
                "supportRatio=${fmt33250(filSeedValidationOi3250.supportRatio3250)}"
        )
        if (!useFilFitLocalOd3250) {
            Log.d(TAG, "FILFIT_LOCAL_BYPASS3250 side=OD stage=prefit source=FILFIT_LOCAL reason=seed_not_validated fitState=NA fallback=current_path")
        }
        if (!useFilFitLocalOi3250) {
            Log.d(TAG, "FILFIT_LOCAL_BYPASS3250 side=OI stage=prefit source=FILFIT_LOCAL reason=seed_not_validated fitState=NA fallback=current_path")
        }
        if (useFilFitLocalOd3250) {
            Log.d(
                TAG,
                "POLYLINE_SOURCE3250[OD] source=FIL_SEED_TO_FILFIT_LOCAL usesFilSeed=true usesFilAsTruth=false " +
                    "validatedAgainst=seedEvidencePolys seedEvidencePolys=${observedRimSeedOd3250.seedEvidencePolys3250.size} " +
                    "observedPolys=${arcFitObservedInputOd3250.size}"
            )
        }
        if (useFilFitLocalOi3250) {
            Log.d(
                TAG,
                "POLYLINE_SOURCE3250[OI] source=FIL_SEED_TO_FILFIT_LOCAL usesFilSeed=true usesFilAsTruth=false " +
                    "validatedAgainst=seedEvidencePolys seedEvidencePolys=${observedRimSeedOi3250.seedEvidencePolys3250.size} " +
                    "observedPolys=${arcFitObservedInputOi3250.size}"
            )
        }
        val arcFitPrefitOd3250 = EyePrefitBuilder3250.fromAuthorizedEvidence3250(
            eyeLabel3250 = DnpEyeLabel3250.OD,
            filLocal3250 = arcFitFilInputOd3250,
            observedPolys3250 = arcFitObservedInputOd3250,
            posePolys3250 = arcFitPoseInputOd3250,
            supportPolys3250 = arcCandidateLimitOd3250.supportPolys3250,
            rejectedPolys3250 = emptyList(),
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250,
            roiLeft3250 = roiOdEdgeGlobal3250.left.toFloat(),
            roiTop3250 = roiOdEdgeGlobal3250.top.toFloat(),
            pxPerMmSeed3250 = observedInnerSeedOd3250.pxPerMmSeed3250,
            isLeftEyeInPhoto3250 = pm.pupilOdForRoi.x < roiSrc.midXBridgeGlobal3250,
            pupilLocal3250 = pupilOdLocal3250,
            seedAccepted3250 = useFilFitLocalOd3250,
            stageSource3250 = arcFitPathOd3250,
            reason3250 = if (useFilFitLocalOd3250) "seed_validated" else "seed_not_validated_fallback_current_path"
        )
        val arcFitPrefitOi3250 = EyePrefitBuilder3250.fromAuthorizedEvidence3250(
            eyeLabel3250 = DnpEyeLabel3250.OI,
            filLocal3250 = arcFitFilInputOi3250,
            observedPolys3250 = arcFitObservedInputOi3250,
            posePolys3250 = arcFitPoseInputOi3250,
            supportPolys3250 = arcCandidateLimitOi3250.supportPolys3250,
            rejectedPolys3250 = emptyList(),
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250,
            roiLeft3250 = roiOiEdgeGlobal3250.left.toFloat(),
            roiTop3250 = roiOiEdgeGlobal3250.top.toFloat(),
            pxPerMmSeed3250 = observedInnerSeedOi3250.pxPerMmSeed3250,
            isLeftEyeInPhoto3250 = pm.pupilOiForRoi.x < roiSrc.midXBridgeGlobal3250,
            pupilLocal3250 = pupilOiLocal3250,
            seedAccepted3250 = useFilFitLocalOi3250,
            stageSource3250 = arcFitPathOi3250,
            reason3250 = if (useFilFitLocalOi3250) "seed_validated" else "seed_not_validated_fallback_current_path"
        )
        Log.d(
            TAG,
            "PREFIT_CONTRACT3250[OD] stage=prefit source=${arcFitPrefitOd3250.stageSource3250} fitState=NA " +
                "reason=${arcFitPrefitOd3250.reason3250} filPts=${arcFitPrefitOd3250.filLocal3250.size} " +
                "observed=${arcFitPrefitOd3250.observedPolys3250.size} pose=${arcFitPrefitOd3250.posePolys3250.size} " +
                "support=${arcFitPrefitOd3250.supportPolys3250.size} validForFit=${arcFitPrefitOd3250.validForFit3250}"
        )
        Log.d(
            TAG,
            "PREFIT_CONTRACT3250[OI] stage=prefit source=${arcFitPrefitOi3250.stageSource3250} fitState=NA " +
                "reason=${arcFitPrefitOi3250.reason3250} filPts=${arcFitPrefitOi3250.filLocal3250.size} " +
                "observed=${arcFitPrefitOi3250.observedPolys3250.size} pose=${arcFitPrefitOi3250.posePolys3250.size} " +
                "support=${arcFitPrefitOi3250.supportPolys3250.size} validForFit=${arcFitPrefitOi3250.validForFit3250}"
        )
        Log.d(TAG, "OFFICIAL_FUSED_POLYS_LOCK3250[OD] stage=prefit source=$polylineSourceLabel3250 reason=legacy_lock_log_full_hash_only fitState=NA fullHash=$officialFusedHashOd3250 finalFullDebug=FUSED_FULL_DEBUG_OD arcfilInputDump=FINAL_INPUT_TO_ARCFIT_OD arcfilPolylineSource=$arcPolylineSourceLabel3250 candStructInput=${polyListHash3250(rawPolysOd3250.polylines)} candStructInputMatch=${polyListHash3250(rawPolysOd3250.polylines) == officialFusedHashOd3250} polyArcInput=$arcInputHashOd3250 polyArcInputMatch=${arcInputHashOd3250 == expectedArcInputHashOd3250} fullDrawnEdgeNZ=${countNzU83250(officialFusedEdgeOd3250)} arcInputCount=${arcPosePolysOd3250.size} fullCount=${officialFusedPolysOd3250.size}")
        Log.d(TAG, "OFFICIAL_FUSED_POLYS_LOCK3250[OI] stage=prefit source=$polylineSourceLabel3250 reason=legacy_lock_log_full_hash_only fitState=NA fullHash=$officialFusedHashOi3250 finalFullDebug=FUSED_FULL_DEBUG_OI arcfilInputDump=FINAL_INPUT_TO_ARCFIT_OI arcfilPolylineSource=$arcPolylineSourceLabel3250 candStructInput=${polyListHash3250(rawPolysOi3250.polylines)} candStructInputMatch=${polyListHash3250(rawPolysOi3250.polylines) == officialFusedHashOi3250} polyArcInput=$arcInputHashOi3250 polyArcInputMatch=${arcInputHashOi3250 == expectedArcInputHashOi3250} fullDrawnEdgeNZ=${countNzU83250(officialFusedEdgeOi3250)} arcInputCount=${arcPosePolysOi3250.size} fullCount=${officialFusedPolysOi3250.size}")

        val contractOkOd3250 =
            polyListHash3250(rawPolysOd3250.polylines) == officialFusedHashOd3250 &&
                    arcInputHashOd3250 == expectedArcInputHashOd3250

        val contractOkOi3250 =
            polyListHash3250(rawPolysOi3250.polylines) == officialFusedHashOi3250 &&
                    arcInputHashOi3250 == expectedArcInputHashOi3250
        val arcFilContractMode3250 = if (USE_NORMAL_POLYLINES_DIRECT_TO_SELECTOR_3250) {
            if (BYPASS_INNER_CANDIDATE_SELECTOR_TO_ARCFIT3250) "INNER_AUTHORITY_CONFIRMED_TO_ARCFIT" else "NORMAL_DIRECT_INNER_CONSUMED"
        } else {
            if (BYPASS_INNER_CANDIDATE_SELECTOR_TO_ARCFIT3250) "INNER_AUTHORITY_CONFIRMED_TO_ARCFIT" else "INNER_CONSUMED_ONLY"
        }
        Log.d(TAG, "ARCFIL_CONTRACT3250[OD] stage=prefit source=$arcFilContractMode3250 reason=hash_contract fitState=NA mode=$arcFilContractMode3250 fullHash=$officialFusedHashOd3250 poseHash=$arcPoseHashOd3250 arcInputHash=$arcInputHashOd3250 fullOk=${polyListHash3250(rawPolysOd3250.polylines) == officialFusedHashOd3250} innerInputOk=${arcInputHashOd3250 == expectedArcInputHashOd3250} countFull=${officialFusedPolysOd3250.size} countInner=${arcPosePolysOd3250.size} countConsumed=${arcPosePolysOd3250.size} selectorBypassed=false")
        Log.d(TAG, "ARCFIL_CONTRACT3250[OI] stage=prefit source=$arcFilContractMode3250 reason=hash_contract fitState=NA mode=$arcFilContractMode3250 fullHash=$officialFusedHashOi3250 poseHash=$arcPoseHashOi3250 arcInputHash=$arcInputHashOi3250 fullOk=${polyListHash3250(rawPolysOi3250.polylines) == officialFusedHashOi3250} innerInputOk=${arcInputHashOi3250 == expectedArcInputHashOi3250} countFull=${officialFusedPolysOi3250.size} countInner=${arcPosePolysOi3250.size} countConsumed=${arcPosePolysOi3250.size} selectorBypassed=false")
        Log.d(TAG, "ARCFIL_CONTRACT_REAL3250[OD] stage=prefit source=$arcFilContractMode3250 reason=real_input_counts fitState=NA full=${officialFusedPolysOd3250.size} pose=${arcPosePolysOd3250.size} support=${arcCandidateLimitOd3250.supportPolys3250.size} observed=${arcObservedPolysOd3250.size} observedHash=$arcObservedHashOd3250 poseHash=$arcPoseHashOd3250 supportHash=$arcSupportHashOd3250")
        Log.d(TAG, "ARCFIL_CONTRACT_REAL3250[OI] stage=prefit source=$arcFilContractMode3250 reason=real_input_counts fitState=NA full=${officialFusedPolysOi3250.size} pose=${arcPosePolysOi3250.size} support=${arcCandidateLimitOi3250.supportPolys3250.size} observed=${arcObservedPolysOi3250.size} observedHash=$arcObservedHashOi3250 poseHash=$arcPoseHashOi3250 supportHash=$arcSupportHashOi3250")

        if (!contractOkOd3250) Log.e(TAG, "ARCFIL_CONTRACT_FAIL3250 side=OD fullHash=$officialFusedHashOd3250 poseHash=$arcPoseHashOd3250 arcInputHash=$arcInputHashOd3250")
        if (!contractOkOi3250) Log.e(TAG, "ARCFIL_CONTRACT_FAIL3250 side=OI fullHash=$officialFusedHashOi3250 poseHash=$arcPoseHashOi3250 arcInputHash=$arcInputHashOi3250")
        val arcFitSkipReasonOd3250 = when {
            !observedInnerSeedOd3250.seedValid3250 -> observedInnerSeedOd3250.rejectReason3250
            arcPolylineSourceLabel3250 == "INNER_AUTHORITY_CONFIRMED_TO_ARCFIT" && arcFitPoseInputOd3250.size != arcFitPoseInputOd3250.size -> "arcfit_input_contract_mismatch"
            arcFitPoseInputOd3250.isEmpty() -> "no_inner_confirmed"
            else -> "ok"
        }
        val arcFitSkipReasonOi3250 = when {
            !observedInnerSeedOi3250.seedValid3250 -> observedInnerSeedOi3250.rejectReason3250
            arcPolylineSourceLabel3250 == "INNER_AUTHORITY_CONFIRMED_TO_ARCFIT" && arcFitPoseInputOi3250.size != arcFitPoseInputOi3250.size -> "arcfit_input_contract_mismatch"
            arcFitPoseInputOi3250.isEmpty() -> "no_inner_confirmed"
            else -> "ok"
        }
        val arcFitInputContractOkOd3250 = arcFitSkipReasonOd3250 == "ok"
        val arcFitInputContractOkOi3250 = arcFitSkipReasonOi3250 == "ok"
        if (!arcFitInputContractOkOd3250) {
            Log.e(TAG, "ERROR_ARCFIT_INPUT_CONTRACT3250[OD] stage=fit source=$arcPolylineSourceLabel3250 reason=$arcFitSkipReasonOd3250 fitState=NO_RESULT arcInputCount=${arcObservedPolysOd3250.size} poseCount=${arcPosePolysOd3250.size} supportCount=${arcCandidateLimitOd3250.supportPolys3250.size} seedValid=${observedInnerSeedOd3250.seedValid3250} seedReason=${observedInnerSeedOd3250.rejectReason3250} skipReason=$arcFitSkipReasonOd3250 action=skip_arcfit")
        }
        if (!arcFitInputContractOkOi3250) {
            Log.e(TAG, "ERROR_ARCFIT_INPUT_CONTRACT3250[OI] stage=fit source=$arcPolylineSourceLabel3250 reason=$arcFitSkipReasonOi3250 fitState=NO_RESULT arcInputCount=${arcObservedPolysOi3250.size} poseCount=${arcPosePolysOi3250.size} supportCount=${arcCandidateLimitOi3250.supportPolys3250.size} seedValid=${observedInnerSeedOi3250.seedValid3250} seedReason=${observedInnerSeedOi3250.rejectReason3250} skipReason=$arcFitSkipReasonOi3250 action=skip_arcfit")
        }
        logArcFitRealInputSectors3250("OD", arcObservedPolysOd3250, observedInnerSeedOd3250.filLocal3250)
        logArcFitRealInputSectors3250("OI", arcObservedPolysOi3250, observedInnerSeedOi3250.filLocal3250)
        logArcFitObservedSectors3250("OD", arcObservedPolysOd3250, observedInnerSeedOd3250.filLocal3250)
        logArcFitObservedSectors3250("OI", arcObservedPolysOi3250, observedInnerSeedOi3250.filLocal3250)

        logCandidateGeomAudit3250(
            eyeLabel3250 = "OD",
            polys3250 = arcPosePolysOd3250,
            seedPts3250 = observedInnerSeedOd3250.filLocal3250
        )
        logCandidateGeomAudit3250(
            eyeLabel3250 = "OI",
            polys3250 = arcPosePolysOi3250,
            seedPts3250 = observedInnerSeedOi3250.filLocal3250
        )

        logSeedAnchorAudit3250(
            eyeLabel3250 = "OD",
            roiRect3250 = roiOdEdgeGlobal3250,
            pupilLocal3250 = pupilOdLocal3250,
            seedPts3250 = observedInnerSeedOd3250.filLocal3250,
            filGeomPts3250 = filOdLocal3250,
            candidatePolys3250 = arcPosePolysOd3250
        )
        logSeedAnchorAudit3250(
            eyeLabel3250 = "OI",
            roiRect3250 = roiOiEdgeGlobal3250,
            pupilLocal3250 = pupilOiLocal3250,
            seedPts3250 = observedInnerSeedOi3250.filLocal3250,
            filGeomPts3250 = filOiLocal3250,
            candidatePolys3250 = arcPosePolysOi3250
        )

        val polyArcFitOdStartMs3250 = android.os.SystemClock.elapsedRealtime()
        val eyeFitResultRunOd3250 = traceStage3250("arcfit_od") {
            if (arcFitInputContractOkOd3250) {
                ArcFilFitRunner3250.runValidated3250(
                    prefit3250 = arcFitPrefitOd3250,
                    config3250 = ArcFilFitRunner3250.Config3250(
                        maxDxFromSeedPx3250 = if (useFilFitLocalOd3250) 4f else Float.NaN,
                        maxDyFromSeedPx3250 = if (useFilFitLocalOd3250) 4f else Float.NaN,
                        maxRotFromSeedDeg3250 = if (useFilFitLocalOd3250) 2f else 5f,
                        maxScaleDelta3250 = 0.05f,
                        maxSupportPoints3250 = MAX_ARCFIL_SCORE_SUPPORT_POINTS_3250,
                        maxFilSamples3250 = MAX_ARCFIL_SCORE_FIL_SAMPLES_3250,
                        timeoutMs3250 = ARCFIT_MAX_MS_PER_EYE_3250
                    ),
                    estimateAvailable3250 = pm.odOkReal
                )
            } else {
                FinalFitValidator3250.validate3250(
                    eyeLabel3250 = DnpEyeLabel3250.OD,
                    result3250 = ArcFilFitRunner3250.skipped3250(arcFitSkipReasonOd3250),
                    estimateAvailable3250 = pm.odOkReal
                )
            }
        }
        val polyArcFitOd3250 = eyeFitResultRunOd3250.result3250
        val polyArcFitOdElapsedMs3250 = android.os.SystemClock.elapsedRealtime() - polyArcFitOdStartMs3250
        val polyArcFitOiStartMs3250 = android.os.SystemClock.elapsedRealtime()
        val eyeFitResultRunOi3250 = traceStage3250("arcfit_oi") {
            if (arcFitInputContractOkOi3250) {
                ArcFilFitRunner3250.runValidated3250(
                    prefit3250 = arcFitPrefitOi3250,
                    config3250 = ArcFilFitRunner3250.Config3250(
                        maxDxFromSeedPx3250 = if (useFilFitLocalOi3250) 4f else Float.NaN,
                        maxDyFromSeedPx3250 = if (useFilFitLocalOi3250) 4f else Float.NaN,
                        maxRotFromSeedDeg3250 = if (useFilFitLocalOi3250) 2f else 5f,
                        maxScaleDelta3250 = 0.05f,
                        maxSupportPoints3250 = MAX_ARCFIL_SCORE_SUPPORT_POINTS_3250,
                        maxFilSamples3250 = MAX_ARCFIL_SCORE_FIL_SAMPLES_3250,
                        timeoutMs3250 = ARCFIT_MAX_MS_PER_EYE_3250
                    ),
                    estimateAvailable3250 = pm.oiOkReal
                )
            } else {
                FinalFitValidator3250.validate3250(
                    eyeLabel3250 = DnpEyeLabel3250.OI,
                    result3250 = ArcFilFitRunner3250.skipped3250(arcFitSkipReasonOi3250),
                    estimateAvailable3250 = pm.oiOkReal
                )
            }
        }
        val polyArcFitOi3250 = eyeFitResultRunOi3250.result3250
        val polyArcFitOiElapsedMs3250 = android.os.SystemClock.elapsedRealtime() - polyArcFitOiStartMs3250
        if (useFilFitLocalOd3250) {
            val finalLocalOd3250 = polyArcFitOd3250.finalFilFit3250
            Log.d(
                TAG,
                "FILFIT_LOCAL_RESULT3250 side=OD dx=${fmt13250(polyArcFitOd3250.dx3250)} " +
                    "dy=${fmt13250(polyArcFitOd3250.dy3250)} theta=${fmt13250(filSeedValidationOd3250.bestThetaDeg3250 + polyArcFitOd3250.thetaDeg3250)} " +
                    "scale=${fmt33250(finalLocalOd3250?.scale3250 ?: 1f)} score=${fmt33250(polyArcFitOd3250.score3250)} " +
                    "supportRatio=${fmt33250(polyArcFitOd3250.supportGlobal3250)} valid=${polyArcFitOd3250.accepted3250} " +
                    "reason=${polyArcFitOd3250.reason3250}"
            )
        }
        if (useFilFitLocalOi3250) {
            val finalLocalOi3250 = polyArcFitOi3250.finalFilFit3250
            Log.d(
                TAG,
                "FILFIT_LOCAL_RESULT3250 side=OI dx=${fmt13250(polyArcFitOi3250.dx3250)} " +
                    "dy=${fmt13250(polyArcFitOi3250.dy3250)} theta=${fmt13250(filSeedValidationOi3250.bestThetaDeg3250 + polyArcFitOi3250.thetaDeg3250)} " +
                    "scale=${fmt33250(finalLocalOi3250?.scale3250 ?: 1f)} score=${fmt33250(polyArcFitOi3250.score3250)} " +
                    "supportRatio=${fmt33250(polyArcFitOi3250.supportGlobal3250)} valid=${polyArcFitOi3250.accepted3250} " +
                    "reason=${polyArcFitOi3250.reason3250}"
            )
        }
        val polyArcFitSupportPtsOd3250 = arcObservedPolysOd3250.sumOf { it.pointsLocal.size }
        val polyArcFitSupportPtsOi3250 = arcObservedPolysOi3250.sumOf { it.pointsLocal.size }
        val polyArcTimingOd3250 = polyArcFitOd3250.timing3250
        val polyArcTimingOi3250 = polyArcFitOi3250.timing3250
        Log.d(TAG, "ARCFIL_SCORE_BUDGET3250[OD] candidatesEvaluated=${arcPosePolysOd3250.size} supportPtsEvaluated=${min(polyArcFitSupportPtsOd3250, MAX_ARCFIL_SCORE_SUPPORT_POINTS_3250)} maxCandidates=$MAX_ARCFIL_CANDIDATES_3250 elapsedMs=$polyArcFitOdElapsedMs3250")
        Log.d(TAG, "ARCFIL_SCORE_BUDGET3250[OI] candidatesEvaluated=${arcPosePolysOi3250.size} supportPtsEvaluated=${min(polyArcFitSupportPtsOi3250, MAX_ARCFIL_SCORE_SUPPORT_POINTS_3250)} maxCandidates=$MAX_ARCFIL_CANDIDATES_3250 elapsedMs=$polyArcFitOiElapsedMs3250")
        Log.d(TAG, "POLY_ARC_TIMING3250[OD] input=${arcObservedPolysOd3250.size} pose=${arcPosePolysOd3250.size} supportBuildMs=${polyArcTimingOd3250.supportBuildMs3250} candidateLoopMs=${polyArcTimingOd3250.candidateLoopMs3250} scoreMs=${polyArcTimingOd3250.scoreMs3250} renderMs=${polyArcTimingOd3250.renderMs3250} totalMs=${polyArcTimingOd3250.totalMs3250}")
        Log.d(TAG, "POLY_ARC_TIMING3250[OI] input=${arcObservedPolysOi3250.size} pose=${arcPosePolysOi3250.size} supportBuildMs=${polyArcTimingOi3250.supportBuildMs3250} candidateLoopMs=${polyArcTimingOi3250.candidateLoopMs3250} scoreMs=${polyArcTimingOi3250.scoreMs3250} renderMs=${polyArcTimingOi3250.renderMs3250} totalMs=${polyArcTimingOi3250.totalMs3250}")
        Log.d(TAG, "BOTTOM_CONTRACT3250[OD] fullBottom=$bottomFusedOd3250 seedWindowBottom=$bottomSeedWindowOd3250 poseBottom=$bottomPoseOd3250 supportBottom=$bottomSupportOd3250 observedArcFitBottom=$bottomObservedOd3250 fitBottomSupport=${fmt33250(polyArcFitOd3250.supportBottom3250)}")
        Log.d(TAG, "BOTTOM_CONTRACT3250[OI] fullBottom=$bottomFusedOi3250 seedWindowBottom=$bottomSeedWindowOi3250 poseBottom=$bottomPoseOi3250 supportBottom=$bottomSupportOi3250 observedArcFitBottom=$bottomObservedOi3250 fitBottomSupport=${fmt33250(polyArcFitOi3250.supportBottom3250)}")
        Log.d(TAG, "BOTTOM_BIAS_AUDIT3250[OD] rimOnlyBottomCountNormal=$bottomNormalOd3250 rimOnlyBottomCountLowContrast=$bottomLowOd3250 rimOnlyBottomCountUltraLow=$bottomUltraOd3250 fusedBottomObserved=$bottomFusedOd3250 bottomUsedForPose=${bottomPoseOd3250 > 0} bottomRejectedBeforeFit=${bottomFusedOd3250 > 0 && bottomPoseOd3250 == 0} bottomRejectedAfterFit=${bottomPoseOd3250 > 0 && polyArcFitOd3250.supportBottom3250 < 0.20f} reason=${bottomBiasReason3250(bottomFusedOd3250, bottomPoseOd3250, polyArcFitOd3250.supportBottom3250)}")
        Log.d(TAG, "BOTTOM_BIAS_AUDIT3250[OI] rimOnlyBottomCountNormal=$bottomNormalOi3250 rimOnlyBottomCountLowContrast=$bottomLowOi3250 rimOnlyBottomCountUltraLow=$bottomUltraOi3250 fusedBottomObserved=$bottomFusedOi3250 bottomUsedForPose=${bottomPoseOi3250 > 0} bottomRejectedBeforeFit=${bottomFusedOi3250 > 0 && bottomPoseOi3250 == 0} bottomRejectedAfterFit=${bottomPoseOi3250 > 0 && polyArcFitOi3250.supportBottom3250 < 0.20f} reason=${bottomBiasReason3250(bottomFusedOi3250, bottomPoseOi3250, polyArcFitOi3250.supportBottom3250)}")
        Log.d(TAG, "POST_FIT_ROLE_AUDIT3250[OD] topInnerExplained=${polyArcFitOd3250.supportTop3250 >= 0.16f} bottomInnerExplained=${polyArcFitOd3250.supportBottom3250 >= 0.20f} nasalInnerExplained=${polyArcFitOd3250.supportNasal3250 >= 0.18f} temporalInnerExplained=${polyArcFitOd3250.supportTemporal3250 >= 0.20f} topOuterOnly=false bottomOuterOnly=false nasalOuterOnly=false temporalOuterOnly=false rejectedAfterFit=${!polyArcFitOd3250.accepted3250} reason=${polyArcFitOd3250.reason3250}")
        Log.d(TAG, "POST_FIT_ROLE_AUDIT3250[OI] topInnerExplained=${polyArcFitOi3250.supportTop3250 >= 0.16f} bottomInnerExplained=${polyArcFitOi3250.supportBottom3250 >= 0.20f} nasalInnerExplained=${polyArcFitOi3250.supportNasal3250 >= 0.18f} temporalInnerExplained=${polyArcFitOi3250.supportTemporal3250 >= 0.20f} topOuterOnly=false bottomOuterOnly=false nasalOuterOnly=false temporalOuterOnly=false rejectedAfterFit=${!polyArcFitOi3250.accepted3250} reason=${polyArcFitOi3250.reason3250}")
        Log.d(TAG, "POLY_ARC_FIL_FIT3250[OD] stage=fit source=$arcPolylineSourceLabel3250 reason=${polyArcFitOd3250.reason3250} fitState=${eyeFitResultRunOd3250.state3250} sourceHash=$arcObservedHashOd3250 poseHash=$arcPoseHashOd3250 fullHash=$officialFusedHashOd3250 used=${arcObservedPolysOd3250.size} gateKept=${arcPosePolysOd3250.size} raw=${rawPolysOd3250.polylines.size} filPts=${observedInnerSeedOd3250.filLocal3250.size} seedSource=${observedInnerSeedOd3250.source3250} seedDx=0.0 seedDy=0.0 seedAccepted=false supportPts=${polyArcFitSupportPtsOd3250} elapsedMs=${polyArcFitOdElapsedMs3250} dx=${polyArcFitOd3250.dx3250} dy=${polyArcFitOd3250.dy3250} theta=${polyArcFitOd3250.thetaDeg3250} global=${polyArcFitOd3250.supportGlobal3250} top=${polyArcFitOd3250.supportTop3250} bottom=${polyArcFitOd3250.supportBottom3250} nasal=${polyArcFitOd3250.supportNasal3250} temporal=${polyArcFitOd3250.supportTemporal3250} median=${polyArcFitOd3250.medianDist3250} p90=${polyArcFitOd3250.p90Dist3250} maxGap=${polyArcFitOd3250.maxGapDeg3250} accepted=${polyArcFitOd3250.accepted3250} partial=${polyArcFitOd3250.partial3250}")
        Log.d(TAG, "POLY_ARC_FIL_FIT3250[OI] stage=fit source=$arcPolylineSourceLabel3250 reason=${polyArcFitOi3250.reason3250} fitState=${eyeFitResultRunOi3250.state3250} sourceHash=$arcObservedHashOi3250 poseHash=$arcPoseHashOi3250 fullHash=$officialFusedHashOi3250 used=${arcObservedPolysOi3250.size} gateKept=${arcPosePolysOi3250.size} raw=${rawPolysOi3250.polylines.size} filPts=${observedInnerSeedOi3250.filLocal3250.size} seedSource=${observedInnerSeedOi3250.source3250} seedDx=0.0 seedDy=0.0 seedAccepted=false supportPts=${polyArcFitSupportPtsOi3250} elapsedMs=${polyArcFitOiElapsedMs3250} dx=${polyArcFitOi3250.dx3250} dy=${polyArcFitOi3250.dy3250} theta=${polyArcFitOi3250.thetaDeg3250} global=${polyArcFitOi3250.supportGlobal3250} top=${polyArcFitOi3250.supportTop3250} bottom=${polyArcFitOi3250.supportBottom3250} nasal=${polyArcFitOi3250.supportNasal3250} temporal=${polyArcFitOi3250.supportTemporal3250} median=${polyArcFitOi3250.medianDist3250} p90=${polyArcFitOi3250.p90Dist3250} maxGap=${polyArcFitOi3250.maxGapDeg3250} accepted=${polyArcFitOi3250.accepted3250} partial=${polyArcFitOi3250.partial3250}")

        if (DEBUG_ARCFIL_GRAY_FIT_DUMP_3250) {
            logAgujeroContract3250("OD", arcObservedPolysOd3250, observedInnerSeedOd3250.filLocal3250)
            logAgujeroContract3250("OI", arcObservedPolysOi3250, observedInnerSeedOi3250.filLocal3250)
            logEncastreContract3250("OD", polyArcFitOd3250)
            logEncastreContract3250("OI", polyArcFitOi3250)
            dumpAgujeroEncastre3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                roiRectGlobal3250 = roiOdEdgeGlobal3250,
                observedPolys3250 = arcObservedPolysOd3250,
                fitPts3250 = emptyList(),
                eyeLabel3250 = "OD",
                name3250 = "AGUJERO_LIMPIO_OD"
            )
            dumpAgujeroEncastre3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                roiRectGlobal3250 = roiOiEdgeGlobal3250,
                observedPolys3250 = arcObservedPolysOi3250,
                fitPts3250 = emptyList(),
                eyeLabel3250 = "OI",
                name3250 = "AGUJERO_LIMPIO_OI"
            )
            dumpAgujeroEncastre3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                roiRectGlobal3250 = roiOdEdgeGlobal3250,
                observedPolys3250 = arcObservedPolysOd3250,
                fitPts3250 = polyArcFitOd3250.fittedFilLocal3250,
                eyeLabel3250 = "OD",
                name3250 = "AGUJERO_VS_ENCASTRE_OD"
            )
            dumpAgujeroEncastre3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                roiRectGlobal3250 = roiOiEdgeGlobal3250,
                observedPolys3250 = arcObservedPolysOi3250,
                fitPts3250 = polyArcFitOi3250.fittedFilLocal3250,
                eyeLabel3250 = "OI",
                name3250 = "AGUJERO_VS_ENCASTRE_OI"
            )
            dumpAgujeroEncastre3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                roiRectGlobal3250 = roiOdEdgeGlobal3250,
                observedPolys3250 = arcFitObservedInputOd3250,
                fitPts3250 = polyArcFitOd3250.fittedFilLocal3250,
                eyeLabel3250 = "OD",
                name3250 = "FINAL_FIT_OD"
            )
            dumpAgujeroEncastre3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                roiRectGlobal3250 = roiOiEdgeGlobal3250,
                observedPolys3250 = arcFitObservedInputOi3250,
                fitPts3250 = polyArcFitOi3250.fittedFilLocal3250,
                eyeLabel3250 = "OI",
                name3250 = "FINAL_FIT_OI"
            )
            dumpEdgeVsAgujero3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                edgeU83250 = rimOnlyEdgeOd3250,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                roiRectGlobal3250 = roiOdEdgeGlobal3250,
                observedPolys3250 = arcObservedPolysOd3250,
                filGlobal3250 = packOd?.polylineGlobal3250 ?: emptyList(),
                eyeLabel3250 = "OD",
                name3250 = "EDGE_VS_AGUJERO_OD"
            )
            dumpEdgeVsAgujero3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                edgeU83250 = rimOnlyEdgeOi3250,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                roiRectGlobal3250 = roiOiEdgeGlobal3250,
                observedPolys3250 = arcObservedPolysOi3250,
                filGlobal3250 = packOi?.polylineGlobal3250 ?: emptyList(),
                eyeLabel3250 = "OI",
                name3250 = "EDGE_VS_AGUJERO_OI"
            )
        }

        if (DEBUG_ARCFIL_GRAY_FIT_DUMP_3250 && DEBUG_VERBOSE_3250) {
            dumpArcFilPolylineSource3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                edgeForPolylineU83250 = innerCandidatesEdgeOd3250,
                vetoMaskRoiU83250 = null,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                roiRectGlobal3250 = roiOdEdgeGlobal3250,
                fitPts3250 = emptyList(),
                eyeLabel3250 = "OD",
                name3250 = "INNER_CANDIDATES_TO_FILTER_OD"
            )
            dumpArcFilPolylineSource3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                edgeForPolylineU83250 = innerCandidatesEdgeOi3250,
                vetoMaskRoiU83250 = null,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                roiRectGlobal3250 = roiOiEdgeGlobal3250,
                fitPts3250 = emptyList(),
                eyeLabel3250 = "OI",
                name3250 = "INNER_CANDIDATES_TO_FILTER_OI"
            )
            if (BYPASS_INNER_CANDIDATE_SELECTOR_TO_ARCFIT3250) {
                dumpArcFilPolylineSource3250(
                    ctx = ctx,
                    grayRoiU83250 = edgePackOd3250.grayU83250,
                    edgeForPolylineU83250 = innerScoreEdgeOd3250,
                    vetoMaskRoiU83250 = null,
                    roiW3250 = edgePackOd3250.w3250,
                    roiH3250 = edgePackOd3250.h3250,
                    roiRectGlobal3250 = roiOdEdgeGlobal3250,
                    fitPts3250 = emptyList(),
                    eyeLabel3250 = "OD",
                    name3250 = "INNER_AUTHORITY_CONFIRMED_TO_ARCFIT_OD"
                )
                dumpArcFilPolylineSource3250(
                    ctx = ctx,
                    grayRoiU83250 = edgePackOi3250.grayU83250,
                    edgeForPolylineU83250 = innerScoreEdgeOi3250,
                    vetoMaskRoiU83250 = null,
                    roiW3250 = edgePackOi3250.w3250,
                    roiH3250 = edgePackOi3250.h3250,
                    roiRectGlobal3250 = roiOiEdgeGlobal3250,
                    fitPts3250 = emptyList(),
                    eyeLabel3250 = "OI",
                    name3250 = "INNER_AUTHORITY_CONFIRMED_TO_ARCFIT_OI"
                )
            }
            dumpArcFilPolylineSource3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                edgeForPolylineU83250 = observedInputEdgeOd3250,
                vetoMaskRoiU83250 = null,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                roiRectGlobal3250 = roiOdEdgeGlobal3250,
                fitPts3250 = emptyList(),
                eyeLabel3250 = "OD",
                name3250 = "FINAL_INPUT_TO_ARCFIT_OD"
            )
            dumpArcFilPolylineSource3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                edgeForPolylineU83250 = observedInputEdgeOi3250,
                vetoMaskRoiU83250 = null,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                roiRectGlobal3250 = roiOiEdgeGlobal3250,
                fitPts3250 = emptyList(),
                eyeLabel3250 = "OI",
                name3250 = "FINAL_INPUT_TO_ARCFIT_OI"
            )
            dumpArcFilPolylineSource3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                edgeForPolylineU83250 = innerScoreEdgeOd3250,
                vetoMaskRoiU83250 = null,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                roiRectGlobal3250 = roiOdEdgeGlobal3250,
                fitPts3250 = emptyList(),
                eyeLabel3250 = "OD",
                name3250 = "POSE_INPUT_TO_ARCFIT_OD"
            )
            dumpArcFilPolylineSource3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                edgeForPolylineU83250 = innerScoreEdgeOi3250,
                vetoMaskRoiU83250 = null,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                roiRectGlobal3250 = roiOiEdgeGlobal3250,
                fitPts3250 = emptyList(),
                eyeLabel3250 = "OI",
                name3250 = "POSE_INPUT_TO_ARCFIT_OI"
            )
            dumpArcFilPolylineSource3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                edgeForPolylineU83250 = outerValidationEdgeOd3250,
                vetoMaskRoiU83250 = null,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                roiRectGlobal3250 = roiOdEdgeGlobal3250,
                fitPts3250 = emptyList(),
                eyeLabel3250 = "OD",
                name3250 = "SUPPORT_INPUT_TO_ARCFIT_OD"
            )
            dumpArcFilPolylineSource3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                edgeForPolylineU83250 = outerValidationEdgeOi3250,
                vetoMaskRoiU83250 = null,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                roiRectGlobal3250 = roiOiEdgeGlobal3250,
                fitPts3250 = emptyList(),
                eyeLabel3250 = "OI",
                name3250 = "SUPPORT_INPUT_TO_ARCFIT_OI"
            )
            dumpArcFilPolylineSource3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                edgeForPolylineU83250 = observedInputEdgeOd3250,
                vetoMaskRoiU83250 = null,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                roiRectGlobal3250 = roiOdEdgeGlobal3250,
                fitPts3250 = emptyList(),
                eyeLabel3250 = "OD",
                name3250 = "OBSERVED_INPUT_TO_ARCFIT_OD"
            )
            dumpArcFilPolylineSource3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                edgeForPolylineU83250 = observedInputEdgeOi3250,
                vetoMaskRoiU83250 = null,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                roiRectGlobal3250 = roiOiEdgeGlobal3250,
                fitPts3250 = emptyList(),
                eyeLabel3250 = "OI",
                name3250 = "OBSERVED_INPUT_TO_ARCFIT_OI"
            )
            dumpArcFilGrayFit3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                roiRectGlobal3250 = roiOdEdgeGlobal3250,
                candidatePolys3250 = arcDrawPolysOd3250,
                seedPts3250 = observedInnerSeedOd3250.filLocal3250,
                fitPts3250 = polyArcFitOd3250.fittedFilLocal3250,
                pupilLocal3250 = pupilOdLocal3250,
                eyeLabel3250 = "OD",
                name3250 = "FINAL_ARCFIT_RESULT_OD"
            )
            dumpArcFilGrayFit3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                roiRectGlobal3250 = roiOiEdgeGlobal3250,
                candidatePolys3250 = arcDrawPolysOi3250,
                seedPts3250 = observedInnerSeedOi3250.filLocal3250,
                fitPts3250 = polyArcFitOi3250.fittedFilLocal3250,
                pupilLocal3250 = pupilOiLocal3250,
                eyeLabel3250 = "OI",
                name3250 = "FINAL_ARCFIT_RESULT_OI"
            )
        }

        if (DEBUG_ARCFIL_GRAY_FIT_DUMP_3250 && DEBUG_VERBOSE_3250) {
            saveDebugEdgeU83250(
                ctx = ctx,
                edgeU83250 = rimOnlyEdgeOd3250,
                w3250 = edgePackOd3250.w3250,
                h3250 = edgePackOd3250.h3250,
                name3250 = "EDGE_CONSUMED_BY_ARCFIL_RIM_ONLY3250_OD"
            )
            saveDebugEdgeU83250(
                ctx = ctx,
                edgeU83250 = rimOnlyEdgeOi3250,
                w3250 = edgePackOi3250.w3250,
                h3250 = edgePackOi3250.h3250,
                name3250 = "EDGE_CONSUMED_BY_ARCFIL_RIM_ONLY3250_OI"
            )
            dumpEdgeConsumedByArcFil3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                edgeConsumedU83250 = officialFusedEdgeOd3250,
                supportWeightU83250 = ByteArray(edgePackOd3250.w3250 * edgePackOd3250.h3250) { 255.toByte() },
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                eyeLabel3250 = "OD",
                name3250 = "EDGE_CONSUMED_BY_ARCFIL3250_OD"
            )
            dumpEdgeConsumedByArcFil3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                edgeConsumedU83250 = officialFusedEdgeOi3250,
                supportWeightU83250 = ByteArray(edgePackOi3250.w3250 * edgePackOi3250.h3250) { 255.toByte() },
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                eyeLabel3250 = "OI",
                name3250 = "EDGE_CONSUMED_BY_ARCFIL3250_OI"
            )
            dumpEdgeConsumedByArcFil3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                edgeConsumedU83250 = innerScoreEdgeOd3250,
                supportWeightU83250 = ByteArray(edgePackOd3250.w3250 * edgePackOd3250.h3250) { 255.toByte() },
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                eyeLabel3250 = "OD",
                name3250 = "INNER_RIM_SCORE_SUPPORT_OD"
            )
            dumpEdgeConsumedByArcFil3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                edgeConsumedU83250 = innerScoreEdgeOi3250,
                supportWeightU83250 = ByteArray(edgePackOi3250.w3250 * edgePackOi3250.h3250) { 255.toByte() },
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                eyeLabel3250 = "OI",
                name3250 = "INNER_RIM_SCORE_SUPPORT_OI"
            )
            dumpEdgeConsumedByArcFil3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                edgeConsumedU83250 = outerValidationEdgeOd3250,
                supportWeightU83250 = ByteArray(edgePackOd3250.w3250 * edgePackOd3250.h3250) { 51.toByte() },
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                eyeLabel3250 = "OD",
                name3250 = "OUTER_RIM_SCORE_SUPPORT_OD"
            )
            dumpEdgeConsumedByArcFil3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                edgeConsumedU83250 = outerValidationEdgeOi3250,
                supportWeightU83250 = ByteArray(edgePackOi3250.w3250 * edgePackOi3250.h3250) { 51.toByte() },
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                eyeLabel3250 = "OI",
                name3250 = "OUTER_RIM_SCORE_SUPPORT_OI"
            )
            dumpArcFilPolylineSource3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                edgeForPolylineU83250 = officialFusedEdgeOd3250,
                vetoMaskRoiU83250 = null,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                roiRectGlobal3250 = roiOdEdgeGlobal3250,
                fitPts3250 = emptyList(),
                eyeLabel3250 = "OD",
                name3250 = "RIM_ONLY_NO_EYE_POLYS3250_OD"
            )
            dumpArcFilPolylineSource3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                edgeForPolylineU83250 = officialFusedEdgeOi3250,
                vetoMaskRoiU83250 = null,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                roiRectGlobal3250 = roiOiEdgeGlobal3250,
                fitPts3250 = emptyList(),
                eyeLabel3250 = "OI",
                name3250 = "RIM_ONLY_NO_EYE_POLYS3250_OI"
            )
            dumpArcFilPolylineSource3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                edgeForPolylineU83250 = officialFusedEdgeOd3250,
                vetoMaskRoiU83250 = null,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                roiRectGlobal3250 = roiOdEdgeGlobal3250,
                fitPts3250 = polyArcFitOd3250.fittedFilLocal3250,
                eyeLabel3250 = "OD",
                name3250 = "ARCFIL_POLYLINE_SOURCE3250_OD"
            )
            dumpArcFilPolylineSource3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                edgeForPolylineU83250 = officialFusedEdgeOi3250,
                vetoMaskRoiU83250 = null,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                roiRectGlobal3250 = roiOiEdgeGlobal3250,
                fitPts3250 = polyArcFitOi3250.fittedFilLocal3250,
                eyeLabel3250 = "OI",
                name3250 = "ARCFIL_POLYLINE_SOURCE3250_OI"
            )
            dumpArcFilGrayFit3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                roiRectGlobal3250 = roiOdEdgeGlobal3250,
                candidatePolys3250 = arcPosePolysOd3250,
                seedPts3250 = filOdLocal3250,
                fitPts3250 = polyArcFitOd3250.fittedFilLocal3250,
                pupilLocal3250 = pupilOdLocal3250,
                eyeLabel3250 = "OD",
                name3250 = "ARCFIT_INNER_ONLY_FIT_OD"
            )
            dumpArcFilGrayFit3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                roiRectGlobal3250 = roiOiEdgeGlobal3250,
                candidatePolys3250 = arcPosePolysOi3250,
                seedPts3250 = filOiLocal3250,
                fitPts3250 = polyArcFitOi3250.fittedFilLocal3250,
                pupilLocal3250 = pupilOiLocal3250,
                eyeLabel3250 = "OI",
                name3250 = "ARCFIT_INNER_ONLY_FIT_OI"
            )
            dumpArcFilGrayFit3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                roiRectGlobal3250 = roiOdEdgeGlobal3250,
                candidatePolys3250 = arcCandidateLimitOd3250.supportPolys3250,
                seedPts3250 = filOdLocal3250,
                fitPts3250 = polyArcFitOd3250.fittedFilLocal3250,
                pupilLocal3250 = pupilOdLocal3250,
                eyeLabel3250 = "OD",
                name3250 = "ARCFIT_OUTER_VALIDATION_OD"
            )
            dumpArcFilGrayFit3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                roiRectGlobal3250 = roiOiEdgeGlobal3250,
                candidatePolys3250 = arcCandidateLimitOi3250.supportPolys3250,
                seedPts3250 = filOiLocal3250,
                fitPts3250 = polyArcFitOi3250.fittedFilLocal3250,
                pupilLocal3250 = pupilOiLocal3250,
                eyeLabel3250 = "OI",
                name3250 = "ARCFIT_OUTER_VALIDATION_OI"
            )
            dumpArcFilGrayFit3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                roiRectGlobal3250 = roiOdEdgeGlobal3250,
                candidatePolys3250 = arcDrawPolysOd3250,
                seedPts3250 = filOdLocal3250,
                fitPts3250 = polyArcFitOd3250.fittedFilLocal3250,
                pupilLocal3250 = pupilOdLocal3250,
                eyeLabel3250 = "OD",
                name3250 = "ARCFIL_FROM_RIM_ONLY3250_OD"
            )
            dumpArcFilGrayFit3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                roiRectGlobal3250 = roiOiEdgeGlobal3250,
                candidatePolys3250 = arcDrawPolysOi3250,
                seedPts3250 = filOiLocal3250,
                fitPts3250 = polyArcFitOi3250.fittedFilLocal3250,
                pupilLocal3250 = pupilOiLocal3250,
                eyeLabel3250 = "OI",
                name3250 = "ARCFIL_FROM_RIM_ONLY3250_OI"
            )
        }

        val baseFit3250 = FitPack3250(
            pxPerMmFaceD = roiSrc.pxPerMmGuessFace.toDouble(),
            placedOdUsed = null,
            placedOiUsed = null,
            fitSourceOd3250 = "poly_arc_fil_fit_missing",
            fitSourceOi3250 = "poly_arc_fil_fit_missing",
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
                Log.d(TAG, "FINAL_FIL_FIT3250[$eye3250] stage=fit source=poly_arc_fil_fit reason=no_final_fit fitState=NO_RESULT valid=false pts=0 bbox={null} dx=0 dy=0 rot=0 scale=1 pxmm=NaN score=0")
                return
            }
            Log.d(
                TAG,
                "FINAL_FIL_FIT3250[$eye3250] stage=fit source=${f3250.source3250} reason=${f3250.reason3250} fitState=${if (f3250.valid3250 && f3250.metricValid3250) "VALID_FIT" else "INVALID_BUT_DRAWABLE"} valid=${f3250.valid3250} metricValid=${f3250.metricValid3250} " +
                    "pts=${f3250.fittedFilGlobal3250.size} bbox=${fmtRect3250(f3250.bboxGlobal3250)} " +
                    "dx=${fmt13250(f3250.dx3250)} dy=${fmt13250(f3250.dy3250)} rot=${fmt13250(f3250.rotDeg3250)} " +
                    "scale=${fmt33250(f3250.scale3250)} pxmm=${fmt33250(f3250.pxPerMm3250)} " +
                    "score=${fmt33250(f3250.score3250)}"
            )
        }

        logFinalFilFit3250("OD", finalFilFitOd3250)
        logFinalFilFit3250("OI", finalFilFitOi3250)

        fun logFinalVisualDecision3250(eye3250: String, fit3250: PolyArcFilFit3250.Result3250, final3250: PolyArcFilFit3250.FinalFilFit3250?) {
            val hasCandidate3250 = fit3250.fittedFilLocal3250.size >= 2
            val bbox3250 = final3250?.bboxLocal3250 ?: bboxOf3250(fit3250.fittedFilLocal3250)
            Log.d(
                TAG,
                "FINAL_VISUAL_DECISION3250 side=$eye3250 stage=fit source=${final3250?.source3250 ?: "poly_arc_fil_fit"} reason=${fit3250.reason3250} fitState=${if (final3250?.metricValid3250 == true) "VALID_FIT" else if (hasCandidate3250) "INVALID_BUT_DRAWABLE" else "NO_RESULT"} hasCandidateFit=$hasCandidate3250 candidateScore=${fmt33250(fit3250.score3250)} " +
                    "accepted=${fit3250.accepted3250} validForMetrics=${final3250?.metricValid3250 == true} drawableForDebug=$hasCandidate3250 " +
                    "rejectReason=${fit3250.reason3250} fitPts=${fit3250.fittedFilLocal3250.size} bbox=${fmtRect3250(bbox3250)}"
            )
        }

        logFinalVisualDecision3250("OD", polyArcFitOd3250, finalFilFitOd3250)
        logFinalVisualDecision3250("OI", polyArcFitOi3250, finalFilFitOi3250)
        Log.d(
            TAG,
            "FINAL_NO_RESULT_REASON3250 stage=fit source=FinalFitValidator reason=post_fit_state fitStateOD=${eyeFitResultRunOd3250.state3250} fitStateOI=${eyeFitResultRunOi3250.state3250} odReason=${polyArcFitOd3250.reason3250} oiReason=${polyArcFitOi3250.reason3250} " +
                "odHadCandidate=${polyArcFitOd3250.fittedFilLocal3250.size >= 2} oiHadCandidate=${polyArcFitOi3250.fittedFilLocal3250.size >= 2} " +
                "odScore=${fmt33250(polyArcFitOd3250.score3250)} oiScore=${fmt33250(polyArcFitOi3250.score3250)}"
        )

        val finalOdValid3250 = finalFilFitOd3250?.valid3250 == true
        val finalOiValid3250 = finalFilFitOi3250?.valid3250 == true
        val finalOdCandidatePts3250 = finalFilFitOd3250?.fittedFilGlobal3250?.size ?: 0
        val finalOiCandidatePts3250 = finalFilFitOi3250?.fittedFilGlobal3250?.size ?: 0
        val eyeFitResultOd3250 = eyeFitResultRunOd3250
        val eyeFitResultOi3250 = eyeFitResultRunOi3250
        val metricStateOd3250 = DnpMetricsBuilder3250.stateFromFit3250(eyeFitResultOd3250)
        val metricStateOi3250 = DnpMetricsBuilder3250.stateFromFit3250(eyeFitResultOi3250)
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
        val officialPxPerMm3250 =
            if (finalPxMmCandidates3250.isNotEmpty()) finalPxMmCandidates3250.average() else baseFit3250.pxPerMmFaceD
        val oldDetectorUsedForOfficial3250 = false
        val fit = baseFit3250.copy(
            pxPerMmFaceD = officialPxPerMm3250,
            placedOdUsed = officialPlacedOd3250,
            placedOiUsed = officialPlacedOi3250,
            finalBottomOdYpx3250 = if (finalOdMetricUsable3250) finalFilFitOd3250?.bboxGlobal3250?.bottom else bottomYFromPlaced3250(officialPlacedOd3250),
            finalBottomOiYpx3250 = if (finalOiMetricUsable3250) finalFilFitOi3250?.bboxGlobal3250?.bottom else bottomYFromPlaced3250(officialPlacedOi3250),
            fitSourceOd3250 = sourceOd3250,
            fitSourceOi3250 = sourceOi3250,
            oldDetectorUsed3250 = oldDetectorUsedForOfficial3250,
            allowMirrorFallback3250 = false
        )

        Log.d(
            TAG,
            "FINAL_FITPACK_SOURCE3250 stage=metrics source=EyeFitResult reason=fitpack_from_validated_fit fitStateOD=${eyeFitResultOd3250.state3250} fitStateOI=${eyeFitResultOi3250.state3250} od=$sourceOd3250 oi=$sourceOi3250 oldDetectorUsed=$oldDetectorUsedForOfficial3250 " +
                "deprecatedInvalidMetricFlagPresent=true odValid=$finalOdValid3250 oiValid=$finalOiValid3250 " +
                "odState=${eyeFitResultOd3250.state3250} oiState=${eyeFitResultOi3250.state3250}"
        )
        val metricStatusOd3250 = metricStateOd3250.fitState3250.name
        val metricStatusOi3250 = metricStateOi3250.fitState3250.name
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

    private data class FilSeedGateResult3250(
        val polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val rotatedFil3250: List<PointF>,
        val bestThetaDeg3250: Float,
        val hardGate3250: Boolean,
        val decisions3250: List<FilSeedGateDecision3250>
    )

    private data class FilSeedGateDecision3250(
        val id3250: Int,
        val poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        val decision3250: String,
        val reason3250: String,
        val arcLen3250: Float,
        val p50Dist3250: Float,
        val p90Dist3250: Float,
        val inTubeRatio3250: Float,
        val tangentDiffDeg3250: Float,
        val nearPupil3250: Boolean,
        val nearRoiBorder3250: Boolean
    )

    private data class FilSeedRotationEval3250(
        val thetaDeg3250: Float,
        val rotatedFil3250: List<PointF>,
        val score3250: Float,
        val supportPolys3250: Int,
        val supportPts3250: Int,
        val medianDistPx3250: Float,
        val tangentOk3250: Int
    )

    private fun filterByFilSeedStructuralGate3250(
        ctx3250: Context,
        eyeLabel3250: String,
        input3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filSeedPtsLocal3250: List<PointF>,
        pupilLocal3250: PointF,
        grayRoiU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int
    ): FilSeedGateResult3250 {
        if (input3250.isEmpty() || filSeedPtsLocal3250.size < 12) {
            Log.d(TAG, "FIL_SEED_GATE_POLICY3250[$eyeLabel3250] hardGate=false reason=no_input_or_fil_seed bestThetaDeg=0.0 bestScore=0.000")
            Log.d(TAG, "FIL_SEED_GATE_SUMMARY3250[$eyeLabel3250] inputPolys=${input3250.size} keepStrong=0 keepWeak=${input3250.size} rejectInterior=0 rejectExternal=0 unknown=0 outputPolys=${input3250.size} bestThetaDeg=0.0 usesFilSeed=true usesFilAsTruth=false")
            return FilSeedGateResult3250(input3250, filSeedPtsLocal3250, 0f, false, emptyList())
        }
        val filBox3250 = bboxOf3250(filSeedPtsLocal3250)
        val filCenter3250 = rectCenter3250(filBox3250) ?: PointF(roiW3250 * 0.5f, roiH3250 * 0.5f)
        val filHboxPx3250 = filBox3250?.width()?.coerceAtLeast(1f) ?: min(roiW3250, roiH3250).toFloat()
        val tubePx3250 = max(12f, filHboxPx3250 * 0.04f)
        val evals3250 = (-12..12 step 2).map { theta3250 ->
            evaluateFilSeedRotation3250(
                eyeLabel3250 = eyeLabel3250,
                thetaDeg3250 = theta3250.toFloat(),
                input3250 = input3250,
                filSeedPtsLocal3250 = filSeedPtsLocal3250,
                filCenter3250 = filCenter3250,
                pupilLocal3250 = pupilLocal3250,
                tubePx3250 = tubePx3250,
                roiW3250 = roiW3250,
                roiH3250 = roiH3250,
                log3250 = true
            )
        }
        val neutral3250 = evals3250.firstOrNull { abs(it.thetaDeg3250) < 0.001f } ?: evals3250.first()
        val scannedBest3250 = evals3250.maxByOrNull { it.score3250 } ?: neutral3250
        val best3250 = if (
            abs(scannedBest3250.thetaDeg3250) > 0.001f &&
            scannedBest3250.score3250 < neutral3250.score3250 + 0.35f
        ) {
            neutral3250
        } else {
            scannedBest3250
        }
        val hardGate3250 =
            best3250.supportPolys3250 >= 2 &&
                best3250.score3250 >= 1.5f &&
                best3250.medianDistPx3250 <= tubePx3250 * 1.75f
        val policyReason3250 = if (hardGate3250) "fil_seed_supported_weak_gate" else "low_fil_seed_support_no_hard_gate"
        Log.d(
            TAG,
            "FIL_SEED_ROT_BEST3250[$eyeLabel3250] bestThetaDeg=${fmt13250(best3250.thetaDeg3250)} " +
                "bestScore=${fmt33250(best3250.score3250)} supportPolys=${best3250.supportPolys3250} " +
                "supportPts=${best3250.supportPts3250} medianDistPx=${fmt13250(best3250.medianDistPx3250)} " +
                "neutralScore=${fmt33250(neutral3250.score3250)} scannedTheta=${fmt13250(scannedBest3250.thetaDeg3250)} reason=$policyReason3250"
        )
        Log.d(
            TAG,
            "FIL_SEED_GATE_POLICY3250[$eyeLabel3250] hardGate=$hardGate3250 reason=$policyReason3250 " +
                "bestThetaDeg=${fmt13250(best3250.thetaDeg3250)} bestScore=${fmt33250(best3250.score3250)}"
        )
        val decisions3250 = input3250.mapIndexed { id3250, poly3250 ->
            decideFilSeedGate3250(
                id3250 = id3250,
                poly3250 = poly3250,
                rotatedFil3250 = best3250.rotatedFil3250,
                pupilLocal3250 = pupilLocal3250,
                tubePx3250 = tubePx3250,
                roiW3250 = roiW3250,
                roiH3250 = roiH3250,
                hardGate3250 = hardGate3250
            )
        }
        decisions3250.forEach { d3250 ->
            Log.d(
                TAG,
                "FIL_SEED_GATE_DECISION3250[$eyeLabel3250] id=${d3250.id3250} arcLen=${fmt13250(d3250.arcLen3250)} " +
                    "p50Dist=${fmt13250(d3250.p50Dist3250)} p90Dist=${fmt13250(d3250.p90Dist3250)} " +
                    "inTubeRatio=${fmt33250(d3250.inTubeRatio3250)} tangentDiffDeg=${fmt13250(d3250.tangentDiffDeg3250)} " +
                    "nearPupil=${d3250.nearPupil3250} nearRoiBorder=${d3250.nearRoiBorder3250} " +
                    "decision=${d3250.decision3250} reason=${d3250.reason3250}"
            )
        }
        val output3250 = decisions3250
            .filterNot { it.decision3250 == "REJECT_INTERIOR" || it.decision3250 == "REJECT_EXTERNAL" }
            .map { it.poly3250 }
        Log.d(
            TAG,
            "FIL_SEED_GATE_SUMMARY3250[$eyeLabel3250] inputPolys=${input3250.size} " +
                "keepStrong=${decisions3250.count { it.decision3250 == "KEEP_STRONG" }} " +
                "keepWeak=${decisions3250.count { it.decision3250 == "KEEP_WEAK" }} " +
                "rejectInterior=${decisions3250.count { it.decision3250 == "REJECT_INTERIOR" }} " +
                "rejectExternal=${decisions3250.count { it.decision3250 == "REJECT_EXTERNAL" }} " +
                "unknown=${decisions3250.count { it.decision3250 == "UNKNOWN" }} outputPolys=${output3250.size} " +
                "bestThetaDeg=${fmt13250(best3250.thetaDeg3250)} usesFilSeed=true usesFilAsTruth=false"
        )
        dumpFilSeedGate3250(
            ctx = ctx3250,
            eyeLabel3250 = eyeLabel3250,
            grayRoiU83250 = grayRoiU83250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250,
            rotatedFil3250 = best3250.rotatedFil3250,
            tubePx3250 = tubePx3250,
            pupilLocal3250 = pupilLocal3250,
            decisions3250 = decisions3250,
            name3250 = "FIL_SEED_GATE_$eyeLabel3250"
        )
        return FilSeedGateResult3250(output3250, best3250.rotatedFil3250, best3250.thetaDeg3250, hardGate3250, decisions3250)
    }

    private fun evaluateFilSeedRotation3250(
        eyeLabel3250: String,
        thetaDeg3250: Float,
        input3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filSeedPtsLocal3250: List<PointF>,
        filCenter3250: PointF,
        pupilLocal3250: PointF,
        tubePx3250: Float,
        roiW3250: Int,
        roiH3250: Int,
        log3250: Boolean
    ): FilSeedRotationEval3250 {
        val rotated3250 = rotatePoints3250(filSeedPtsLocal3250, filCenter3250, thetaDeg3250)
        var score3250 = 0f
        var supportPolys3250 = 0
        var supportPts3250 = 0
        var tangentOk3250 = 0
        val medians3250 = ArrayList<Float>()
        for (poly3250 in input3250) {
            val features3250 = filSeedPolyFeatures3250(poly3250, rotated3250, pupilLocal3250, tubePx3250, roiW3250, roiH3250)
            medians3250 += features3250.p50Dist3250
            val inTubeSupport3250 = features3250.inTubeRatio3250 >= 0.35f
            val tangentSupport3250 = features3250.tangentDiffDeg3250 <= 62f
            val longStructural3250 = features3250.arcLen3250 >= max(34f, min(roiW3250, roiH3250) * 0.08f)
            if (inTubeSupport3250 && tangentSupport3250) {
                supportPolys3250++
                supportPts3250 += poly3250.pointsLocal.size
                tangentOk3250++
                score3250 += 1.0f + features3250.inTubeRatio3250 + if (longStructural3250) 0.7f else 0f
            } else if (longStructural3250 && features3250.p50Dist3250 <= tubePx3250 * 2.1f) {
                score3250 += 0.35f
            }
            if (features3250.nearPupil3250 && features3250.inTubeRatio3250 < 0.20f) score3250 -= 0.75f
            if (features3250.p50Dist3250 > tubePx3250 * 2.6f && !longStructural3250) score3250 -= 0.45f
        }
        val medianDist3250 = medianFloat3250(medians3250).takeIf { it.isFinite() } ?: 999f
        if (log3250) {
            Log.d(
                TAG,
                "FIL_SEED_ROT_SCAN3250[$eyeLabel3250] thetaDeg=${fmt13250(thetaDeg3250)} " +
                    "supportPolys=$supportPolys3250 supportPts=$supportPts3250 medianDistPx=${fmt13250(medianDist3250)} " +
                    "tangentOk=$tangentOk3250 score=${fmt33250(score3250)}"
            )
        }
        return FilSeedRotationEval3250(thetaDeg3250, rotated3250, score3250, supportPolys3250, supportPts3250, medianDist3250, tangentOk3250)
    }

    private data class FilSeedPolyFeatures3250(
        val arcLen3250: Float,
        val p50Dist3250: Float,
        val p90Dist3250: Float,
        val inTubeRatio3250: Float,
        val tangentDiffDeg3250: Float,
        val nearPupil3250: Boolean,
        val nearRoiBorder3250: Boolean
    )

    private fun decideFilSeedGate3250(
        id3250: Int,
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        rotatedFil3250: List<PointF>,
        pupilLocal3250: PointF,
        tubePx3250: Float,
        roiW3250: Int,
        roiH3250: Int,
        hardGate3250: Boolean
    ): FilSeedGateDecision3250 {
        val f3250 = filSeedPolyFeatures3250(poly3250, rotatedFil3250, pupilLocal3250, tubePx3250, roiW3250, roiH3250)
        val roiShort3250 = min(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val box3250 = bboxOf3250(poly3250.pointsLocal)
        val longStructural3250 = f3250.arcLen3250 >= max(38f, roiShort3250 * 0.085f)
        val decisionReason3250: Pair<String, String> = when {
            !hardGate3250 -> "UNKNOWN" to "low_fil_seed_support_no_hard_gate"
            f3250.inTubeRatio3250 >= 0.48f && f3250.tangentDiffDeg3250 <= 58f && f3250.arcLen3250 >= max(18f, roiShort3250 * 0.035f) ->
                "KEEP_STRONG" to "in_tube_tangent_structural"
            (f3250.inTubeRatio3250 >= 0.22f && f3250.tangentDiffDeg3250 <= 78f) || (longStructural3250 && f3250.p50Dist3250 <= tubePx3250 * 2.2f) ->
                "KEEP_WEAK" to "weak_fil_seed_support_or_long_structural"
            f3250.nearPupil3250 && f3250.inTubeRatio3250 < 0.22f && f3250.p50Dist3250 > tubePx3250 * 1.15f && !longStructural3250 ->
                "REJECT_INTERIOR" to "near_pupil_far_from_seed_tube"
            f3250.nearRoiBorder3250 && f3250.p50Dist3250 > tubePx3250 * 2.2f && !longStructural3250 ->
                "REJECT_EXTERNAL" to "roi_border_far_from_seed_tube"
            box3250 == null ->
                "UNKNOWN" to "no_bbox"
            else ->
                "UNKNOWN" to "insufficient_evidence_for_gate"
        }
        return FilSeedGateDecision3250(
            id3250 = id3250,
            poly3250 = poly3250,
            decision3250 = decisionReason3250.first,
            reason3250 = decisionReason3250.second,
            arcLen3250 = f3250.arcLen3250,
            p50Dist3250 = f3250.p50Dist3250,
            p90Dist3250 = f3250.p90Dist3250,
            inTubeRatio3250 = f3250.inTubeRatio3250,
            tangentDiffDeg3250 = f3250.tangentDiffDeg3250,
            nearPupil3250 = f3250.nearPupil3250,
            nearRoiBorder3250 = f3250.nearRoiBorder3250
        )
    }

    private fun filSeedPolyFeatures3250(
        poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        rotatedFil3250: List<PointF>,
        pupilLocal3250: PointF,
        tubePx3250: Float,
        roiW3250: Int,
        roiH3250: Int
    ): FilSeedPolyFeatures3250 {
        val pts3250 = poly3250.pointsLocal
        val distances3250 = ArrayList<Float>()
        val tangentDiffs3250 = ArrayList<Float>()
        var inTube3250 = 0
        val step3250 = max(1, pts3250.size / 48)
        var i3250 = 0
        while (i3250 < pts3250.size) {
            val p3250 = pts3250[i3250]
            val nearest3250 = nearestFilIndexAndDist3250(p3250, rotatedFil3250)
            distances3250 += nearest3250.second
            if (nearest3250.second <= tubePx3250) inTube3250++
            val polyTangent3250 = tangentAtIndex3250(pts3250, i3250)
            val filTangent3250 = tangentAtIndex3250(rotatedFil3250, nearest3250.first)
            if (polyTangent3250 != null && filTangent3250 != null) {
                tangentDiffs3250 += angleDiffDeg3250(polyTangent3250, filTangent3250)
            }
            i3250 += step3250
        }
        val box3250 = bboxOf3250(pts3250)
        val center3250 = rectCenter3250(box3250)
        val nearPupil3250 = center3250?.let { distPoints3250(it, pupilLocal3250) <= max(30f, min(roiW3250, roiH3250) * 0.13f) } ?: false
        val nearRoiBorder3250 = box3250?.let {
            it.left <= 2f || it.top <= 2f || it.right >= roiW3250 - 3f || it.bottom >= roiH3250 - 3f
        } ?: false
        val sampleCount3250 = max(1, distances3250.size)
        return FilSeedPolyFeatures3250(
            arcLen3250 = arcLengthPx3250(pts3250),
            p50Dist3250 = percentileFloat3250(distances3250, 0.50f),
            p90Dist3250 = percentileFloat3250(distances3250, 0.90f),
            inTubeRatio3250 = inTube3250.toFloat() / sampleCount3250.toFloat(),
            tangentDiffDeg3250 = percentileFloat3250(tangentDiffs3250, 0.50f).takeIf { it < 999f } ?: 999f,
            nearPupil3250 = nearPupil3250,
            nearRoiBorder3250 = nearRoiBorder3250
        )
    }

    private fun rotatePoints3250(points3250: List<PointF>, center3250: PointF, thetaDeg3250: Float): List<PointF> {
        val rad3250 = thetaDeg3250 * PI.toFloat() / 180f
        val c3250 = cos(rad3250)
        val s3250 = sin(rad3250)
        return points3250.map { p3250 ->
            val x3250 = p3250.x - center3250.x
            val y3250 = p3250.y - center3250.y
            PointF(
                center3250.x + x3250 * c3250 - y3250 * s3250,
                center3250.y + x3250 * s3250 + y3250 * c3250
            )
        }
    }

    private fun nearestFilIndexAndDist3250(p3250: PointF, fil3250: List<PointF>): Pair<Int, Float> {
        var bestIdx3250 = 0
        var bestD23250 = Float.POSITIVE_INFINITY
        val step3250 = max(1, fil3250.size / 160)
        var i3250 = 0
        while (i3250 < fil3250.size) {
            val f3250 = fil3250[i3250]
            val dx3250 = p3250.x - f3250.x
            val dy3250 = p3250.y - f3250.y
            val d23250 = dx3250 * dx3250 + dy3250 * dy3250
            if (d23250 < bestD23250) {
                bestD23250 = d23250
                bestIdx3250 = i3250
            }
            i3250 += step3250
        }
        return bestIdx3250 to sqrt(bestD23250)
    }

    private fun tangentAtIndex3250(points3250: List<PointF>, idx3250: Int): Float? {
        if (points3250.size < 3) return null
        val i03250 = (idx3250 - 1).coerceAtLeast(0)
        val i13250 = (idx3250 + 1).coerceAtMost(points3250.lastIndex)
        if (i03250 == i13250) return null
        val a3250 = points3250[i03250]
        val b3250 = points3250[i13250]
        val dx3250 = b3250.x - a3250.x
        val dy3250 = b3250.y - a3250.y
        if (dx3250 * dx3250 + dy3250 * dy3250 < 1f) return null
        return atan2(dy3250, dx3250)
    }

    private fun dumpFilSeedGate3250(
        ctx: Context,
        eyeLabel3250: String,
        grayRoiU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        rotatedFil3250: List<PointF>,
        tubePx3250: Float,
        pupilLocal3250: PointF,
        decisions3250: List<FilSeedGateDecision3250>,
        name3250: String
    ) {
        val n3250 = roiW3250 * roiH3250
        if (roiW3250 <= 0 || roiH3250 <= 0 || grayRoiU83250.size < n3250) {
            Log.d(TAG, "FIL_SEED_GATE_DUMP_SKIP3250[$eyeLabel3250] reason=invalid_gray")
            return
        }
        val bmp3250 = bitmapFromGray3250(grayRoiU83250, roiW3250, roiH3250)
        val c3250 = Canvas(bmp3250)
        val pTube3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(55, 0, 90, 255)
            style = Paint.Style.STROKE
            strokeWidth = tubePx3250 * 2f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pFil3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 90, 255)
            style = Paint.Style.STROKE
            strokeWidth = 2f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        drawPolylineLocal3250(c3250, rotatedFil3250, pTube3250)
        drawPolylineLocal3250(c3250, rotatedFil3250, pFil3250)
        val pPupil3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        c3250.drawCircle(pupilLocal3250.x, pupilLocal3250.y, 4f, pPupil3250)
        val pHalo3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 4f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        decisions3250.forEach { d3250 ->
            val p3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = when (d3250.decision3250) {
                    "KEEP_STRONG" -> Color.rgb(0, 255, 0)
                    "KEEP_WEAK" -> Color.YELLOW
                    "REJECT_INTERIOR" -> Color.RED
                    "REJECT_EXTERNAL" -> Color.rgb(255, 150, 0)
                    else -> Color.rgb(150, 150, 150)
                }
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            drawPolylineLocal3250(c3250, d3250.poly3250.pointsLocal, pHalo3250)
            drawPolylineLocal3250(c3250, d3250.poly3250.pointsLocal, p3250)
        }
        EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(context = ctx, bitmap = bmp3250, name = name3250)
    }

    private data class FilSeedValidationResult3250(
        val validated3250: Boolean,
        val bestThetaDeg3250: Float,
        val supportRatio3250: Float,
        val score3250: Float,
        val rotatedFilLocal3250: List<PointF>,
        val reason3250: String
    )

    private data class FilSeedRotationValidationEval3250(
        val thetaDeg3250: Float,
        val rotatedFil3250: List<PointF>,
        val supportRatio3250: Float,
        val tangentRatio3250: Float,
        val distributedRatio3250: Float,
        val score3250: Float
    )

    private fun validateFilSeedAgainstEvidence3250(
        eyeLabel3250: String,
        filSeedLocal3250: List<PointF>,
        seedEvidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        isLeftEyeInPhoto3250: Boolean
    ): FilSeedValidationResult3250 {
        val threshold3250 = 0.70f
        if (filSeedLocal3250.size < 8 || seedEvidencePolys3250.isEmpty()) {
            Log.d(
                TAG,
                "FIL_SEED_VALIDATED3250 side=$eyeLabel3250 validated=false bestTheta=0.0 " +
                    "supportRatio=0.000 threshold=${fmt13250(threshold3250)} next=FALLBACK_CURRENT reason=no_seed_evidence"
            )
            return FilSeedValidationResult3250(false, 0f, 0f, 0f, filSeedLocal3250, "no_seed_evidence")
        }
        val seedBox3250 = bboxOf3250(filSeedLocal3250)
        val center3250 = rectCenter3250(seedBox3250) ?: PointF()
        val hitDist3250 = max(12f, (seedBox3250?.width() ?: 300f) * 0.04f)
        val evals3250 = (-8..8 step 2).map { theta3250 ->
            evaluateFilSeedRotationAgainstEvidence3250(
                eyeLabel3250 = eyeLabel3250,
                thetaDeg3250 = theta3250.toFloat(),
                filSeedLocal3250 = filSeedLocal3250,
                center3250 = center3250,
                seedEvidencePolys3250 = seedEvidencePolys3250,
                isLeftEyeInPhoto3250 = isLeftEyeInPhoto3250,
                hitDist3250 = hitDist3250
            )
        }
        val neutral3250 = evals3250.firstOrNull { abs(it.thetaDeg3250) < 0.001f } ?: evals3250.first()
        val scannedBest3250 = evals3250.maxByOrNull { it.score3250 } ?: neutral3250
        val best3250 = if (
            abs(scannedBest3250.thetaDeg3250) > 0.001f &&
            scannedBest3250.score3250 < neutral3250.score3250 + 0.06f
        ) {
            neutral3250
        } else {
            scannedBest3250
        }
        val validated3250 = best3250.supportRatio3250 >= threshold3250
        val reason3250 = if (validated3250) "seed_evidence_support_ok" else "seed_evidence_support_below_threshold"
        Log.d(
            TAG,
            "FIL_SEED_VALIDATED3250 side=$eyeLabel3250 validated=$validated3250 " +
                "bestTheta=${fmt13250(best3250.thetaDeg3250)} supportRatio=${fmt33250(best3250.supportRatio3250)} " +
                "threshold=${fmt13250(threshold3250)} neutralScore=${fmt33250(neutral3250.score3250)} " +
                "scannedTheta=${fmt13250(scannedBest3250.thetaDeg3250)} next=${if (validated3250) "FILFIT_LOCAL" else "FALLBACK_CURRENT"} reason=$reason3250"
        )
        return FilSeedValidationResult3250(
            validated3250 = validated3250,
            bestThetaDeg3250 = best3250.thetaDeg3250,
            supportRatio3250 = best3250.supportRatio3250,
            score3250 = best3250.score3250,
            rotatedFilLocal3250 = best3250.rotatedFil3250,
            reason3250 = reason3250
        )
    }

    private fun evaluateFilSeedRotationAgainstEvidence3250(
        eyeLabel3250: String,
        thetaDeg3250: Float,
        filSeedLocal3250: List<PointF>,
        center3250: PointF,
        seedEvidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        isLeftEyeInPhoto3250: Boolean,
        hitDist3250: Float
    ): FilSeedRotationValidationEval3250 {
        val rotated3250 = rotatePoints3250(filSeedLocal3250, center3250, thetaDeg3250)
        val filBox3250 = bboxOf3250(rotated3250)
        var samples3250 = 0
        var supported3250 = 0
        var tangentOk3250 = 0
        val sectorCounts3250 = linkedMapOf("TOP" to 0, "BOTTOM" to 0, "NASAL" to 0, "TEMPORAL" to 0)
        for (poly3250 in seedEvidencePolys3250) {
            val pts3250 = poly3250.pointsLocal
            val step3250 = max(1, pts3250.size / 32)
            var i3250 = 0
            while (i3250 < pts3250.size) {
                val p3250 = pts3250[i3250]
                val nearest3250 = nearestFilIndexAndDist3250(p3250, rotated3250)
                samples3250++
                val hit3250 = nearest3250.second <= hitDist3250
                if (hit3250) {
                    supported3250++
                    val sector3250 = filSeedSectorForPoint3250(p3250, filBox3250, isLeftEyeInPhoto3250)
                    if (sectorCounts3250.containsKey(sector3250)) {
                        sectorCounts3250[sector3250] = (sectorCounts3250[sector3250] ?: 0) + 1
                    }
                }
                val polyTangent3250 = tangentAtIndex3250(pts3250, i3250)
                val filTangent3250 = tangentAtIndex3250(rotated3250, nearest3250.first)
                if (hit3250 && polyTangent3250 != null && filTangent3250 != null &&
                    angleDiffDeg3250(polyTangent3250, filTangent3250) <= 70f
                ) {
                    tangentOk3250++
                }
                i3250 += step3250
            }
        }
        val total3250 = samples3250.coerceAtLeast(1).toFloat()
        val supportRatio3250 = supported3250.toFloat() / total3250
        val tangentRatio3250 = tangentOk3250.toFloat() / supported3250.coerceAtLeast(1).toFloat()
        val supportedSectors3250 = sectorCounts3250.values.count { it > 0 }
        val distributedRatio3250 = (supportedSectors3250 / 4f).coerceIn(0f, 1f)
        val maxSectorFrac3250 =
            sectorCounts3250.values.maxOrNull()?.toFloat()?.div(supported3250.coerceAtLeast(1).toFloat()) ?: 0f
        val concentrationPenalty3250 = if (supportedSectors3250 <= 1) 0.18f else max(0f, maxSectorFrac3250 - 0.72f) * 0.25f
        val score3250 =
            supportRatio3250 * 0.58f +
                tangentRatio3250 * 0.24f +
                distributedRatio3250 * 0.18f -
                concentrationPenalty3250
        Log.d(
            TAG,
            "FIL_SEED_ROT_VALIDATE3250 side=$eyeLabel3250 theta=${fmt13250(thetaDeg3250)} " +
                "supportRatio=${fmt33250(supportRatio3250)} score=${fmt33250(score3250)} against=seedEvidencePolys"
        )
        return FilSeedRotationValidationEval3250(thetaDeg3250, rotated3250, supportRatio3250, tangentRatio3250, distributedRatio3250, score3250)
    }

    private fun filSeedSectorForPoint3250(
        p3250: PointF,
        filBox3250: RectF?,
        isLeftEyeInPhoto3250: Boolean
    ): String {
        val box3250 = filBox3250 ?: return "UNKNOWN"
        val cx3250 = box3250.centerX()
        val cy3250 = box3250.centerY()
        val nx3250 = (p3250.x - cx3250) / box3250.width().coerceAtLeast(1f)
        val ny3250 = (p3250.y - cy3250) / box3250.height().coerceAtLeast(1f)
        return if (abs(ny3250) >= abs(nx3250)) {
            if (ny3250 >= 0f) "BOTTOM" else "TOP"
        } else {
            val isLeftSide3250 = p3250.x < cx3250
            if (isLeftSide3250 == isLeftEyeInPhoto3250) "TEMPORAL" else "NASAL"
        }
    }

    private fun dumpSeedPrefit3250(
        ctx: Context,
        eyeLabel3250: String,
        grayRoiU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        allPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        seedEvidencePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filSeedLocal3250: List<PointF>,
        pupilLocal3250: PointF?,
        name3250: String
    ) {
        val n3250 = roiW3250 * roiH3250
        if (roiW3250 <= 0 || roiH3250 <= 0 || grayRoiU83250.size < n3250) {
            Log.d(TAG, "SEED_PREFIT_DUMP_SKIP3250[$eyeLabel3250] reason=invalid_gray")
            return
        }
        val bmp3250 = bitmapFromGray3250(grayRoiU83250, roiW3250, roiH3250)
        val c3250 = Canvas(bmp3250)
        val evidenceHashes3250 = seedEvidencePolys3250.map { polyHash3250(it) }.toHashSet()
        val pUnused3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(115, 170, 170, 170)
            style = Paint.Style.STROKE
            strokeWidth = 1.4f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pEvidence3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 255, 0)
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pFilHalo3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 5f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val pFil3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 0, 0)
            style = Paint.Style.STROKE
            strokeWidth = 3f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        allPolys3250.forEach { poly3250 ->
            if (!evidenceHashes3250.contains(polyHash3250(poly3250))) {
                drawPolylineLocal3250(c3250, poly3250.pointsLocal, pUnused3250)
            }
        }
        seedEvidencePolys3250.forEach { poly3250 ->
            drawPolylineLocal3250(c3250, poly3250.pointsLocal, pEvidence3250)
        }
        drawPolylineLocal3250(c3250, filSeedLocal3250, pFilHalo3250)
        drawPolylineLocal3250(c3250, filSeedLocal3250, pFil3250)
        pupilLocal3250?.let { p3250 ->
            val pPupil3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            }
            c3250.drawCircle(p3250.x, p3250.y, 4f, pPupil3250)
        }
        EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(context = ctx, bitmap = bmp3250, name = name3250)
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

    private fun filterPreSeedLineEvidence3250(
        eyeLabel3250: String,
        input3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        roiW3250: Int,
        roiH3250: Int,
        pupilLocal3250: PointF
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {
        if (input3250.isEmpty()) {
            Log.d(TAG, "PRESEED_LINE_EVIDENCE3250[$eyeLabel3250] input=0 kept=0 removedTiny=0 removedNearPupil=0 removedWeakLine=0")
            return emptyList()
        }

        val roiShort3250 = min(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)

        val minArcPx3250 = max(14f, roiShort3250 * 0.035f)
        val minSpanPx3250 = max(10f, roiShort3250 * 0.025f)

        val pupilRx3250 = max(22f, roiShort3250 * 0.075f)
        val pupilRy3250 = max(16f, roiShort3250 * 0.055f)

        var removedTiny3250 = 0
        var removedNearPupil3250 = 0
        var removedWeakLine3250 = 0

        val kept3250 = input3250.filter { poly3250 ->
            val pts3250 = poly3250.pointsLocal
            if (pts3250.size < 6) {
                removedTiny3250++
                return@filter false
            }

            val box3250 = bboxOf3250(pts3250)
            if (box3250 == null) {
                removedTiny3250++
                return@filter false
            }

            val arc3250 = arcLengthPx3250(pts3250)
            val span3250 = max(box3250.width(), box3250.height())

            if (arc3250 < minArcPx3250 || span3250 < minSpanPx3250) {
                removedTiny3250++
                return@filter false
            }

            val center3250 = rectCenter3250(box3250)
            if (center3250 != null) {
                val dx3250 = (center3250.x - pupilLocal3250.x) / pupilRx3250
                val dy3250 = (center3250.y - pupilLocal3250.y) / pupilRy3250
                val nearPupil3250 = dx3250 * dx3250 + dy3250 * dy3250 <= 1f

                if (nearPupil3250 && arc3250 < minArcPx3250 * 1.8f) {
                    removedNearPupil3250++
                    return@filter false
                }
            }

            val continuity3250 = continuityRatio3250(pts3250)
            val gap3250 = gapScore3250(pts3250)

            if (continuity3250 < 0.22f || gap3250 < 0.10f) {
                removedWeakLine3250++
                return@filter false
            }

            true
        }

        Log.d(
            TAG,
            "PRESEED_LINE_EVIDENCE3250[$eyeLabel3250] input=${input3250.size} kept=${kept3250.size} " +
                    "removedTiny=$removedTiny3250 removedNearPupil=$removedNearPupil3250 removedWeakLine=$removedWeakLine3250"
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
            metrics3250.contrastRange3250 < 44.0 -> "LOW_CONTRAST"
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
            "LOW_CONTRAST" to 1,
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

    private fun logMappingTargetBox3250(
        side3250: String,
        targetBoxCenterCrop3250: RectF?,
        officialBoxCenterCrop3250: RectF
    ) {
        val deltaCenterX3250 = targetBoxCenterCrop3250?.let { it.centerX() - officialBoxCenterCrop3250.centerX() } ?: Float.NaN
        val deltaCenterY3250 = targetBoxCenterCrop3250?.let { it.centerY() - officialBoxCenterCrop3250.centerY() } ?: Float.NaN
        val deltaW3250 = targetBoxCenterCrop3250?.let { it.width() - officialBoxCenterCrop3250.width() } ?: Float.NaN
        val deltaH3250 = targetBoxCenterCrop3250?.let { it.height() - officialBoxCenterCrop3250.height() } ?: Float.NaN
        Log.d(
            TAG,
            "MAPPING_TARGETBOX3250 side=$side3250 targetBoxCenterCrop=${formatRectF3250(targetBoxCenterCrop3250)} " +
                "officialBoxCenterCrop=${formatRectF3250(officialBoxCenterCrop3250)} " +
                "deltaCenter=(${fmt13250(deltaCenterX3250)},${fmt13250(deltaCenterY3250)}) " +
                "deltaSize=(${fmt13250(deltaW3250)},${fmt13250(deltaH3250)})"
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

    private fun logFilProjectStill3250(
        side3250: String,
        contour3250: FilContourBuilder3250.ContourMm3250,
        seed3250: FilGeometry3250.FilGeometrySeed3250,
        pack3250: FilGeometry3250.FilGeometryPack3250?
    ) {
        val fmt3250 = filFmtKind3250(contour3250)
        Log.d(
            TAG,
            "FIL_PROJECT_STILL3250[$side3250] side=$side3250 fmt=$fmt3250 " +
                "scalePxMm=${fmt13250(pack3250?.pxPerMmUsed ?: seed3250.pxPerMmGuess)} " +
                "rotDeg=${fmt13250(seed3250.filRotationDeg3250)} tx=${fmt13250(pack3250?.targetCxGlobal ?: Float.NaN)} " +
                "ty=${fmt13250(pack3250?.targetCyGlobal ?: Float.NaN)} seedSource=${if (seed3250.targetBoxGlobal3250 != null) "targetBox" else "roi_pupil"} " +
                "centerGlobal=${formatPointF3250(pack3250?.let { PointF(it.targetCxGlobal, it.targetCyGlobal) })} " +
                "bboxGlobal=${formatRectF3250(pack3250?.boundsGlobal3250)} usesGuideCenter=false usesFilGeometryCenter=true"
        )
    }

    private fun logFilRoiMapping3250(
        side3250: String,
        roi3250: android.graphics.Rect,
        pack3250: FilGeometry3250.FilGeometryPack3250?
    ) {
        val centerGlobal3250 = pack3250?.let { PointF(it.targetCxGlobal, it.targetCyGlobal) }
        val centerLocal3250 = centerGlobal3250?.let {
            PointF(it.x - roi3250.left.toFloat(), it.y - roi3250.top.toFloat())
        }
        val roundTripGlobal3250 = centerLocal3250?.let {
            PointF(it.x + roi3250.left.toFloat(), it.y + roi3250.top.toFloat())
        }
        val dx3250 = if (centerGlobal3250 != null && roundTripGlobal3250 != null) {
            roundTripGlobal3250.x - centerGlobal3250.x
        } else {
            Float.NaN
        }
        val dy3250 = if (centerGlobal3250 != null && roundTripGlobal3250 != null) {
            roundTripGlobal3250.y - centerGlobal3250.y
        } else {
            Float.NaN
        }
        Log.d(
            TAG,
            "FIL_ROI_MAPPING3250[$side3250] roi={${roi3250.left},${roi3250.top},${roi3250.width()},${roi3250.height()}} " +
                "centerGlobal=${formatPointF3250(centerGlobal3250)} centerLocal=${formatPointF3250(centerLocal3250)} " +
                "roundTripGlobal=${formatPointF3250(roundTripGlobal3250)} roundTripError=(${fmt13250(dx3250)},${fmt13250(dy3250)})"
        )
    }

    private fun nearestFilPointByAngleMm3250(points3250: List<PointF>, targetDeg3250: Double): PointF? {
        if (points3250.isEmpty()) return null
        return points3250.minByOrNull { p3250 ->
            var deg3250 = Math.toDegrees(kotlin.math.atan2(p3250.y.toDouble(), p3250.x.toDouble()))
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
		nosePolyFineGlobal3250 = irisRaw.nosePolyFineGlobal3250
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
    // ✅ FULL edge map: topKill + mask helpers (para que compile y sea consistente)
    // ============================================================


    /**
     * Máscara simple (U8): marca zonas de ojos/cejas para que EdgeMapBuilder haga flattening (anti-halo)
     * y no compute edges adentro. mascara parche pirata
     * Si no hay iris/brows => null (queda sin máscara).
    */
    private const val MASK_ON: Byte = 0xFF.toByte()


    private fun buildMaskFullEyesAndBrows3250(
        w: Int,
        h: Int,
        iris: IrisPack3250,
    ): ByteArray? {
        if (!iris.ok) return null

        val polys = iris.maskPolysGlobal3250
        if (polys.isNullOrEmpty()) return null

        val mask = ByteArray(w * h)

        fun fillPoly3250(poly: List<PointF>) {
            if (poly.size < 3) return

            val pts = poly
                .filter { it.x.isFinite() && it.y.isFinite() }
                .map {
                    PointF(
                        it.x.coerceIn(0f, (w - 1).toFloat()),
                        it.y.coerceIn(0f, (h - 1).toFloat())
                    )
                }

            if (pts.size < 3) return

            val minY = pts.minOf { it.y }.toInt().coerceIn(0, h - 1)
            val maxY = pts.maxOf { it.y }.toInt().coerceIn(0, h - 1)

            for (y in minY..maxY) {
                val yf = y + 0.5f
                val xs = ArrayList<Float>()

                var j = pts.lastIndex
                for (i in pts.indices) {
                    val pi = pts[i]
                    val pj = pts[j]

                    // FIX división por 0
                    if (abs(pj.y - pi.y) < 1e-3f) {
                        j = i
                        continue
                    }

                    val crosses = (pi.y > yf) != (pj.y > yf)

                    if (crosses) {
                        val x = pi.x + (yf - pi.y) * (pj.x - pi.x) / (pj.y - pi.y)
                        if (x.isFinite()) xs += x
                    }

                    j = i
                }

                if (xs.size < 2) continue
                xs.sort()

                var k = 0
                while (k + 1 < xs.size) {
                    val x0 = xs[k].toInt().coerceIn(0, w - 1)
                    val x1 = xs[k + 1].toInt().coerceIn(0, w - 1)

                    if (x1 >= x0) {
                        val off = y * w
                        for (x in x0..x1) {
                            mask[off + x] = MASK_ON
                        }
                    }

                    k += 2
                }
            }
        }

        fun dilateXY(radiusX: Int, radiusUp: Int, radiusDown: Int) {
            if (radiusX <= 0 && radiusUp <= 0 && radiusDown <= 0) return

            val src = mask.copyOf()

            for (y in 0 until h) {
                val y0 = max(0, y - radiusDown)
                val y1 = min(h - 1, y + radiusUp)

                for (x in 0 until w) {
                    val x0 = max(0, x - radiusX)
                    val x1 = min(w - 1, x + radiusX)

                    var hit = false
                    var yy = y0

                    while (yy <= y1 && !hit) {
                        val off = yy * w
                        var xx = x0

                        while (xx <= x1) {
                            if ((src[off + xx].toInt() and 0xFF) != 0) {
                                hit = true
                                break
                            }
                            xx++
                        }

                        yy++
                    }

                    if (hit) {
                        mask[y * w + x] = MASK_ON
                    }
                }
            }
        }

        // 1. rellenar ojos + cejas
        for (poly in polys) {
            fillPoly3250(poly)
        }

        // 2. agrandar FUERTE hacia arriba (clave)
        dilateXY(
            radiusX = 18,
            radiusUp = 55,   // 🔥 esto mata el ruido superior
            radiusDown = 20
        )

        return mask
    }
private fun buildHardAnatomyVetoMask3250(
    w: Int,
    h: Int,
    iris: IrisPack3250,
    dilatePx3250: Int
): ByteArray? {
    if (w <= 0 || h <= 0) return null

    val mask3250 = org.opencv.core.Mat.zeros(
        h,
        w,
        org.opencv.core.CvType.CV_8UC1
    )

    fun fillPoly3250(poly3250: List<PointF>) {
        if (poly3250.size < 3) return

        val pts3250 = poly3250.map { p3250 ->
            org.opencv.core.Point(
                p3250.x.roundToInt().coerceIn(0, w - 1).toDouble(),
                p3250.y.roundToInt().coerceIn(0, h - 1).toDouble()
            )
        }

        val mop3250 = org.opencv.core.MatOfPoint()
        mop3250.fromList(pts3250)

        org.opencv.imgproc.Imgproc.fillPoly(
            mask3250,
            listOf(mop3250),
            org.opencv.core.Scalar(255.0)
        )

        mop3250.release()
    }

    iris.eyePolysFineGlobal3250.forEach { fillPoly3250(it) }
    iris.browPolysFineGlobal3250.forEach { fillPoly3250(it) }
    fillPoly3250(iris.nosePolyFineGlobal3250)

    val d3250 = dilatePx3250.coerceIn(0, 2)

    if (d3250 > 0) {
        val k3250 = org.opencv.imgproc.Imgproc.getStructuringElement(
            org.opencv.imgproc.Imgproc.MORPH_ELLIPSE,
            org.opencv.core.Size(
                (d3250 * 2 + 1).toDouble(),
                (d3250 * 2 + 1).toDouble()
            )
        )

        org.opencv.imgproc.Imgproc.dilate(mask3250, mask3250, k3250)
        k3250.release()
    }

    val out3250 = ByteArray(w * h)
    mask3250.get(0, 0, out3250)
    mask3250.release()

    return out3250.takeIf { countNzU83250(it) > 0 }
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
            val dir =
                File(
                    ctx.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
                    "debug3250"
                ).apply { mkdirs() }
            val f = File(dir, "${namePrefix}_$time.png")
            FileOutputStream(f).use { out -> bmp.compress(Bitmap.CompressFormat.PNG, 100, out) }
            Log.d(TAG, "DBG saved: ${f.absolutePath}")
            f.absolutePath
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
            arcFitUsedSamples3250 = arcFitUsedSamples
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

    private data class RimOnlyEyeFilterResult3250(
        val edgeU83250: ByteArray
    )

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
                val dist3250 = kotlin.math.hypot(center3250.x - pupilGlobal3250.x, center3250.y - pupilGlobal3250.y)
                poly3250 to dist3250
            }
            .sortedBy { it.second }
            .take(1)
            .map { it.first }
    }

    private fun applyRimOnlyEyeFilter3250(
        eyeLabel3250: String,
        rimOnlyEdgeU83250: ByteArray,
        eyeLandmarksGlobal3250: List<List<PointF>>,
        pupilGlobal3250: PointF,
        roi3250: android.graphics.Rect,
        seedFilLocal3250: List<PointF>,
        pxPerMmGuess3250: Float,
        w3250: Int,
        h3250: Int
    ): RimOnlyEyeFilterResult3250 {
        val n3250 = w3250 * h3250
        val beforeNz3250 = countNzU83250(rimOnlyEdgeU83250)
        if (w3250 <= 0 || h3250 <= 0 || rimOnlyEdgeU83250.size < n3250) {
            Log.d(
                TAG,
                "RIM_ONLY_EYE_FILTER3250[$eyeLabel3250] enabled=false beforeNZ=$beforeNz3250 afterNZ=$beforeNz3250 " +
                    "removedNZ=0 eyeMaskNZ=0 irisMaskNZ=0 protectedNearFilNZ=0 removedEyeNZ=0 removedIrisNZ=0 reason=invalid_input"
            )
            return RimOnlyEyeFilterResult3250(rimOnlyEdgeU83250)
        }
        if (eyeLandmarksGlobal3250.isEmpty()) {
            Log.d(
                TAG,
                "RIM_ONLY_EYE_FILTER3250[$eyeLabel3250] enabled=false beforeNZ=$beforeNz3250 afterNZ=$beforeNz3250 " +
                    "removedNZ=0 eyeMaskNZ=0 irisMaskNZ=0 protectedNearFilNZ=0 removedEyeNZ=0 removedIrisNZ=0 reason=no_reliable_eye_landmarks"
            )
            return RimOnlyEyeFilterResult3250(rimOnlyEdgeU83250.copyOf(n3250))
        }

        val marginPx3250 = eyeVetoMarginPx3250(pxPerMmGuess3250)
        val eyeMask3250 = rasterizeGlobalPolysToRoiMask3250(
            eyeLandmarksGlobal3250,
            roi3250,
            w3250,
            h3250,
            dilatePx3250 = marginPx3250
        )
        val eyeMaskNz3250 = countNzU83250(eyeMask3250)
        if (eyeMaskNz3250 == 0) {
            Log.d(
                TAG,
                "RIM_ONLY_EYE_FILTER3250[$eyeLabel3250] enabled=false beforeNZ=$beforeNz3250 afterNZ=$beforeNz3250 " +
                    "removedNZ=0 eyeMaskNZ=0 irisMaskNZ=0 protectedNearFilNZ=0 removedEyeNZ=0 removedIrisNZ=0 reason=empty_eye_mask"
            )
            Log.w(TAG, "NOEYE_FILTER_FAIL3250[$eyeLabel3250] reason=eye_polygon_missing_or_too_small")
            return RimOnlyEyeFilterResult3250(rimOnlyEdgeU83250.copyOf(n3250))
        }

        val pupilLocal3250 = PointF(
            pupilGlobal3250.x - roi3250.left.toFloat(),
            pupilGlobal3250.y - roi3250.top.toFloat()
        )
        val eyeBoxLocal3250 = bboxOf3250(
            eyeLandmarksGlobal3250.flatten().map {
                PointF(it.x - roi3250.left.toFloat(), it.y - roi3250.top.toFloat())
            }
        )
        val irisRadius3250 = ((min(eyeBoxLocal3250?.width() ?: 0f, eyeBoxLocal3250?.height() ?: 0f) * 0.24f)
            .takeIf { it.isFinite() && it > 0f } ?: 8f).coerceIn(5f, 18f)
        val irisRadiusSq3250 = irisRadius3250 * irisRadius3250

        val out3250 = rimOnlyEdgeU83250.copyOf(n3250)
        var protectedNearFil3250 = 0
        var removedEye3250 = 0
        var removedIris3250 = 0
        var irisMaskNz3250 = 0
        val protectFilPx3250 = max(5f, marginPx3250 * 0.75f)
        val canProtectFil3250 = seedFilLocal3250.size >= 8
        for (y3250 in 0 until h3250) {
            for (x3250 in 0 until w3250) {
                val idx3250 = y3250 * w3250 + x3250
                val dxPupil3250 = x3250.toFloat() - pupilLocal3250.x
                val dyPupil3250 = y3250.toFloat() - pupilLocal3250.y
                val insideIris3250 = dxPupil3250 * dxPupil3250 + dyPupil3250 * dyPupil3250 <= irisRadiusSq3250
                if (insideIris3250) irisMaskNz3250++
                if ((rimOnlyEdgeU83250[idx3250].toInt() and 0xFF) == 0) continue

                val insideEye3250 = (eyeMask3250[idx3250].toInt() and 0xFF) != 0
                if (!insideEye3250 && !insideIris3250) continue
                val protectedByFil3250 =
                    canProtectFil3250 &&
                        !insideIris3250 &&
                        preSeedDistanceToPolylinePx3250(x3250.toFloat(), y3250.toFloat(), seedFilLocal3250) <= protectFilPx3250
                if (protectedByFil3250) {
                    protectedNearFil3250++
                    continue
                }
                out3250[idx3250] = 0
                if (insideIris3250) {
                    removedIris3250++
                } else if (insideEye3250) {
                    removedEye3250++
                }
            }
        }
        val afterNz3250 = countNzU83250(out3250)
        Log.d(
            TAG,
            "RIM_ONLY_EYE_FILTER3250[$eyeLabel3250] enabled=true beforeNZ=$beforeNz3250 afterNZ=$afterNz3250 " +
                "removedNZ=${beforeNz3250 - afterNz3250} eyeMaskNZ=$eyeMaskNz3250 irisMaskNZ=$irisMaskNz3250 " +
                "protectedNearFilNZ=$protectedNearFil3250 removedEyeNZ=$removedEye3250 removedIrisNZ=$removedIris3250 " +
                "marginPx=$marginPx3250 usesFil=false reason=ok"
        )
        return RimOnlyEyeFilterResult3250(out3250)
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

    private fun filterNoEyePolylines3250(
        eyeLabel3250: String,
        input3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        eyeVetoMaskU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        marginPx3250: Int
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {
        if (roiW3250 <= 0 || roiH3250 <= 0 || eyeVetoMaskU83250.size < roiW3250 * roiH3250) {
            Log.w(TAG, "NOEYE_FILTER_FAIL3250[$eyeLabel3250] reason=eye_polygon_missing_or_too_small")
            Log.d(
                TAG,
                "NOEYE_FILTER3250[$eyeLabel3250] inputPolys=${input3250.size} removedEyePolys=0 " +
                    "splitEyeCrossing=0 keptRimLike=${input3250.size} outputPolys=${input3250.size} eyePolyArea=0 marginPx=$marginPx3250"
            )
            return input3250
        }
        val eyeArea3250 = countNzU83250(eyeVetoMaskU83250)
        if (eyeArea3250 < 12) {
            Log.w(TAG, "NOEYE_FILTER_FAIL3250[$eyeLabel3250] reason=eye_polygon_missing_or_too_small")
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
            val verticalRimLike3250 = spanY3250 >= max(42f, spanX3250 * 1.65f) && arc3250 >= max(55f, roiH3250 * 0.18f)
            val horizontalRimLike3250 = spanX3250 >= max(50f, spanY3250 * 1.80f) && arc3250 >= max(65f, roiW3250 * 0.18f)
            val rimLike3250 = verticalRimLike3250 || (horizontalRimLike3250 && insideRatio3250 < 0.35f)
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
            if (rimLike3250 && insideRatio3250 < 0.45f) {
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
            "NOEYE_FILTER3250[$eyeLabel3250] inputPolys=${input3250.size} removedEyePolys=$removedEyePolys3250 " +
                "splitEyeCrossing=$splitEyeCrossing3250 keptRimLike=$keptRimLike3250 " +
                "removedOrphanIrregular=$removedOrphanIrregular3250 outputPolys=${out3250.size} " +
                "eyePolyArea=$eyeArea3250 marginPx=$marginPx3250"
        )
        if (eyeArea3250 < 12) {
            Log.w(TAG, "NOEYE_FILTER_FAIL3250[$eyeLabel3250] reason=eye_polygon_missing_or_too_small")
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

    private data class CandidateLimit3250(
        val fitPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val drawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val posePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = fitPolys3250,
        val supportPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
        val innerAuditPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList(),
        val innerAuditCandidates3250: List<StructuralCandidate3250> = emptyList(),
        val poseCandidates3250: List<StructuralCandidate3250> = emptyList(),
        val supportCandidates3250: List<StructuralCandidate3250> = emptyList()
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
        val seedValid3250: Boolean,
        val rejectReason3250: String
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

    @Deprecated("UNUSED_SAFE_TO_DELETE: ArcFilFitRunner3250.skipped3250 owns skipped fit results.")
    private fun skippedPolyArcFit3250(reason3250: String): PolyArcFilFit3250.Result3250 {
        return PolyArcFilFit3250.Result3250(
            dx3250 = 0f,
            dy3250 = 0f,
            thetaDeg3250 = 0f,
            score3250 = 0f,
            supportGlobal3250 = 0f,
            supportTop3250 = 0f,
            supportBottom3250 = 0f,
            supportNasal3250 = 0f,
            supportTemporal3250 = 0f,
            medianDist3250 = 999f,
            p90Dist3250 = 999f,
            maxGapDeg3250 = 360f,
            accepted3250 = false,
            partial3250 = false,
            reason3250 = reason3250,
            fittedFilLocal3250 = emptyList(),
            samples3250 = emptyList()
        )
    }

    @Deprecated("UNUSED_SAFE_TO_DELETE: ArcFilFitRunner3250 owns timeout and fit execution.")
    private fun runArcFitWithTimeout3250(
        eyeLabel3250: String,
        block3250: () -> PolyArcFilFit3250.Result3250
    ): PolyArcFilFit3250.Result3250 {
        val executor3250 = java.util.concurrent.Executors.newSingleThreadExecutor()
        val future3250 = executor3250.submit<PolyArcFilFit3250.Result3250> {
            block3250()
        }
        return try {
            future3250.get(ARCFIT_MAX_MS_PER_EYE_3250, java.util.concurrent.TimeUnit.MILLISECONDS)
        } catch (t3250: java.util.concurrent.TimeoutException) {
            future3250.cancel(true)
            Log.e(
                TAG,
                "ARCFIT_TIMEOUT3250[$eyeLabel3250] elapsedMs>$ARCFIT_MAX_MS_PER_EYE_3250 action=skip_arcfit_timeout"
            )
            skippedPolyArcFit3250("arcfit_timeout_${ARCFIT_MAX_MS_PER_EYE_3250}ms")
        } catch (t3250: java.util.concurrent.ExecutionException) {
            throw (t3250.cause ?: t3250)
        } finally {
            executor3250.shutdownNow()
        }
    }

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

    private fun logArcFitRealInputSectors3250(
        eyeLabel3250: String,
        polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filPtsLocal3250: List<PointF>
    ) {
        val center3250 = rectCenter3250(bboxOf3250(filPtsLocal3250)) ?: PointF()
        val counts3250 = countArcFitInputSectors3250(polys3250, center3250, eyeLabel3250)
        val totalLen3250 = polys3250.sumOf { arcLengthPx3250(it.pointsLocal).toDouble() }.toFloat()
        val avgLen3250 = if (polys3250.isNotEmpty()) totalLen3250 / polys3250.size.toFloat() else 0f
        Log.d(
            TAG,
            "ARCFIT_REAL_INPUT_SECTORS3250[$eyeLabel3250] count=${polys3250.size} " +
                "top=${counts3250["TOP"] ?: 0} bottom=${counts3250["BOTTOM"] ?: 0} " +
                "nasal=${counts3250["NASAL"] ?: 0} temporal=${counts3250["TEMPORAL"] ?: 0} " +
                "totalLen=${fmt13250(totalLen3250)} avgLen=${fmt13250(avgLen3250)}"
        )
    }

    private fun logArcFitObservedSectors3250(
        eyeLabel3250: String,
        polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filPtsLocal3250: List<PointF>
    ) {
        val center3250 = rectCenter3250(bboxOf3250(filPtsLocal3250)) ?: PointF()
        val counts3250 = countArcFitInputSectors3250(polys3250, center3250, eyeLabel3250)
        val totalLen3250 = polys3250.sumOf { arcLengthPx3250(it.pointsLocal).toDouble() }.toFloat()
        Log.d(
            TAG,
            "ARCFIT_OBSERVED_SECTORS3250[$eyeLabel3250] count=${polys3250.size} " +
                "top=${counts3250["TOP"] ?: 0} bottom=${counts3250["BOTTOM"] ?: 0} " +
                "nasal=${counts3250["NASAL"] ?: 0} temporal=${counts3250["TEMPORAL"] ?: 0} " +
                "totalLen=${fmt13250(totalLen3250)}"
        )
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
        filVboxMm3250: Double
    ): ObservedRimSeedBox3250 {
        val seed3250 = FilSeedBuilder3250.buildObservedRimSeed3250(
            eyeLabel3250 = DnpEyeLabel3250.fromWireName3250(eyeLabel3250),
            rawPolys3250 = rawPolys3250,
            filGeomLocal3250 = filGeomLocal3250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250,
            pxPerMmGuess3250 = pxPerMmGuess3250,
            filHboxMm3250 = filHboxMm3250,
            filVboxMm3250 = filVboxMm3250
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
            seedValid3250 = seed3250.valid3250,
            rejectReason3250 = seed3250.reason3250
        )
        @Suppress("UNREACHABLE_CODE")
        val fallbackBox3250 = bboxOf3250(filGeomLocal3250)
            ?: RectF(roiW3250 * 0.25f, roiH3250 * 0.25f, roiW3250 * 0.75f, roiH3250 * 0.75f)
        val fallbackCenter3250 = rectCenter3250(fallbackBox3250) ?: PointF(roiW3250 * 0.5f, roiH3250 * 0.5f)
        val hboxMm3250 = filHboxMm3250.toFloat().takeIf { it.isFinite() && it > 1f } ?: 55f
        val vboxMm3250 = filVboxMm3250.toFloat().takeIf { it.isFinite() && it > 1f } ?: 45f
        val pxGuess3250 = pxPerMmGuess3250.takeIf { it.isFinite() && it > 0.1f }
            ?: (fallbackBox3250.width() / hboxMm3250).takeIf { it.isFinite() && it > 0.1f }
            ?: 1f
        val expectedW3250 = hboxMm3250 * pxGuess3250
        val expectedH3250 = vboxMm3250 * pxGuess3250
        val seedCorridorPx3250 = max(18f, min(roiW3250, roiH3250).toFloat() * 0.075f)
        val weakGuide3250 = clampRectF3250(
            expandRectF3250(fallbackBox3250, expectedW3250 * 0.35f, expectedH3250 * 0.35f),
            roiW3250,
            roiH3250
        )
        val expectedRatio3250 = (vboxMm3250 / hboxMm3250).takeIf { it.isFinite() && it > 0f } ?: 0.80f
        val structuralAll3250 = rawPolys3250.filter { isRimStructuralForSeed3250(it, roiW3250, roiH3250) }
        var structuralRejectedFarSeed3250 = 0
        val structuralNearGuide3250 = structuralAll3250.filter { poly3250 ->
            val nearGuide3250 = bboxOf3250(poly3250.pointsLocal)?.let { rectsIntersect3250(it, weakGuide3250) } == true
            if (!nearGuide3250) return@filter false
            val dists3250 = distancesToFil3250(poly3250.pointsLocal, filGeomLocal3250)
            val medianDist3250 = medianFloat3250(dists3250)
            val nearFrac3250 = if (dists3250.isEmpty()) {
                0f
            } else {
                dists3250.count { it <= seedCorridorPx3250 }.toFloat() / dists3250.size.toFloat()
            }
            val corridorOk3250 = filGeomLocal3250.size < 8 ||
                medianDist3250 <= seedCorridorPx3250 * 1.55f ||
                nearFrac3250 >= 0.16f
            if (!corridorOk3250) structuralRejectedFarSeed3250++
            corridorOk3250
        }
        val rimStructural3250 = structuralNearGuide3250
        val structuralPts3250 = rimStructural3250.flatMap { it.pointsLocal }
        val observedRawBox3250 = bboxOf3250(structuralPts3250)
        val robustBox3250 = robustBoxOf3250(structuralPts3250, fallbackBox3250)
        val observedRawW3250 = robustBox3250.width().coerceAtLeast(1f)
        val observedRawH3250 = robustBox3250.height().coerceAtLeast(1f)
        val ratioObserved3250 = observedRawH3250 / observedRawW3250
        val ratioOk3250 = ratioObserved3250 in (expectedRatio3250 * 0.72f)..(expectedRatio3250 * 1.32f)
        val usedRawTopBottom3250 = ratioOk3250 && observedRawBox3250 != null
        val usedInferredHeight3250 = !usedRawTopBottom3250
        val observedBox3250 = observedRawBox3250?.let {
            val centerX3250 = robustBox3250.centerX()
            val centerY3250 = robustBox3250.centerY()
            val targetW3250 = observedRawW3250
                .coerceIn(expectedW3250 * 0.60f, expectedW3250 * 1.18f)
            val expectedHFromW3250 = targetW3250 * expectedRatio3250
            val targetH3250 = if (usedRawTopBottom3250) {
                observedRawH3250.coerceIn(expectedH3250 * 0.60f, expectedH3250 * 1.18f)
            } else {
                expectedHFromW3250.coerceIn(expectedH3250 * 0.75f, expectedH3250 * 1.12f)
            }
            RectF(
                centerX3250 - targetW3250 * 0.5f,
                centerY3250 - targetH3250 * 0.5f,
                centerX3250 + targetW3250 * 0.5f,
                centerY3250 + targetH3250 * 0.5f
            )
        } ?: fallbackBox3250
        val seedBox3250 = clampRectF3250(observedBox3250, roiW3250, roiH3250)
        val seedCenter3250 = PointF(seedBox3250.centerX(), seedBox3250.centerY())
        val pxSeedFromObserved3250 = (seedBox3250.width() / hboxMm3250).takeIf { it.isFinite() && it > 0.1f } ?: pxGuess3250
        val pxPerMmSeed3250 = pxSeedFromObserved3250.coerceIn(pxGuess3250 * 0.75f, pxGuess3250 * 1.25f)
        val marginX3250 = max(8f, seedBox3250.width() * 0.14f)
        val marginY3250 = max(8f, seedBox3250.height() * 0.14f)
        val searchWindow3250 = clampRectF3250(expandRectF3250(seedBox3250, marginX3250, marginY3250), roiW3250, roiH3250)
        val insideWindow3250 = rawPolys3250.count { poly3250 ->
            bboxOf3250(poly3250.pointsLocal)?.let { rectsIntersect3250(it, searchWindow3250) } == true
        }
        val outsideRejected3250 = (rawPolys3250.size - insideWindow3250).coerceAtLeast(0)
        val windowTooLarge3250 = rawPolys3250.size > 20 && insideWindow3250 >= rawPolys3250.size
        val seedValid3250 = seedCenter3250.x.isFinite() &&
            seedCenter3250.y.isFinite() &&
            seedCenter3250.x in 0f..roiW3250.toFloat() &&
            seedCenter3250.y in 0f..roiH3250.toFloat() &&
            !windowTooLarge3250 &&
            rimStructural3250.isNotEmpty()
        val source3250 = if (observedRawBox3250 != null && rimStructural3250.isNotEmpty()) {
            "rim_structural_no_inner_outer"
        } else {
            "fallback_filgeom"
        }
        val rejectReason3250 = when {
            windowTooLarge3250 -> "window_too_large"
            rimStructural3250.isEmpty() -> "no_structural_rim_polys"
            !seedValid3250 -> "center_outside_roi"
            else -> "ok"
        }
        val scaleFromSeed3250 = (pxPerMmSeed3250 / pxGuess3250).takeIf { it.isFinite() && it > 0f } ?: 1f
        val seedFilLocal3250 = if (filGeomLocal3250.isEmpty()) {
            emptyList()
        } else {
            filGeomLocal3250.map { p3250 ->
                PointF(
                    seedCenter3250.x + (p3250.x - fallbackCenter3250.x) * scaleFromSeed3250,
                    seedCenter3250.y + (p3250.y - fallbackCenter3250.y) * scaleFromSeed3250
                )
            }
        }
        Log.d(
            TAG,
            "OBSERVED_RIM_SEED_BOX3250[$eyeLabel3250] rawPolys=${rawPolys3250.size} " +
                "rimStructuralPolys=${rimStructural3250.size} left=${fmt13250(seedBox3250.left)} " +
                "right=${fmt13250(seedBox3250.right)} top=${fmt13250(seedBox3250.top)} bottom=${fmt13250(seedBox3250.bottom)} " +
                "observedW=${fmt13250(seedBox3250.width())} observedH=${fmt13250(seedBox3250.height())} " +
                "center=${formatPointF3250(seedCenter3250)} pxPerMmSeed=${fmt33250(pxPerMmSeed3250)} " +
                "seedCorridorPx=${fmt13250(seedCorridorPx3250)} rejectedFarSeed=$structuralRejectedFarSeed3250 source=$source3250"
        )
        Log.d(
            TAG,
            "OBSERVED_RIM_SEED_BOX_SANITY3250[$eyeLabel3250] " +
                "observedW=${fmt13250(observedRawW3250)} observedH=${fmt13250(observedRawH3250)} " +
                "expectedHFromW=${fmt13250(observedRawW3250 * expectedRatio3250)} " +
                "ratioObserved=${fmt33250(ratioObserved3250)} ratioExpected=${fmt33250(expectedRatio3250)} " +
                "ratioOk=$ratioOk3250 usedRawTopBottom=$usedRawTopBottom3250 usedInferredHeight=$usedInferredHeight3250"
        )
        Log.d(
            TAG,
            "SEED_SEARCH_WINDOW3250[$eyeLabel3250] roi=(0,0 ${roiW3250}x${roiH3250}) " +
                "observedSeedBox=${formatRectF3250(seedBox3250)} searchWindow=${formatRectF3250(searchWindow3250)} " +
                "rawPolys=${rawPolys3250.size} insideWindow=$insideWindow3250 outsideRejected=$outsideRejected3250"
        )
        if (windowTooLarge3250) {
            Log.w(
                TAG,
                "SEED_WINDOW_NOT_REDUCING3250[$eyeLabel3250] rawPolys=${rawPolys3250.size} " +
                    "insideWindow=$insideWindow3250 outsideRejected=$outsideRejected3250 reason=window_too_large"
            )
        }
        return ObservedRimSeedBox3250(
            filLocal3250 = seedFilLocal3250,
            observedSeedBox3250 = seedBox3250,
            searchWindow3250 = searchWindow3250,
            center3250 = seedCenter3250,
            pxPerMmSeed3250 = pxPerMmSeed3250,
            source3250 = source3250,
            seedEvidencePolys3250 = rimStructural3250,
            rimStructuralPolys3250 = rimStructural3250.size,
            insideWindow3250 = insideWindow3250,
            outsideRejected3250 = outsideRejected3250,
            seedValid3250 = seedValid3250,
            rejectReason3250 = rejectReason3250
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

    @Deprecated("UNUSED_SAFE_TO_DELETE: legacy seed strategy superseded by FilSeedBuilder3250.")
    private fun buildObservedInnerSeed3250(
        eyeLabel3250: String,
        filLocal3250: List<PointF>,
        innerCandidates3250: List<StructuralCandidate3250>,
        supportCandidates3250: List<StructuralCandidate3250>,
        pupilLocal3250: PointF,
        nasalIsRight3250: Boolean,
        pxPerMmGuess3250: Float,
        filHboxMm3250: Double,
        filVboxMm3250: Double,
        roiW3250: Int,
        roiH3250: Int
    ): ObservedInnerSeed3250 {
        val fallbackBox3250 = bboxOf3250(filLocal3250)
        val fallbackCenter3250 = rectCenter3250(fallbackBox3250) ?: pupilLocal3250
        val hboxMm3250 = filHboxMm3250.toFloat().takeIf { it.isFinite() && it > 1f } ?: 55f
        val vboxMm3250 = filVboxMm3250.toFloat().takeIf { it.isFinite() && it > 1f } ?: 45f
        val pxGuess3250 = pxPerMmGuess3250.takeIf { it.isFinite() && it > 0.1f }
            ?: fallbackBox3250?.let { (it.width() / hboxMm3250).takeIf { px3250 -> px3250.isFinite() && px3250 > 0.1f } }
            ?: 1f

        val allInnerCandidates3250 = (innerCandidates3250 + supportCandidates3250.filter { it.rawRole3250 == "INNER_RIM" })
            .distinctBy { it.idx3250 }
        val bottomCandidates3250 = allInnerCandidates3250.filter { it.sector3250 == "BOTTOM" }
        val nasalCandidates3250 = allInnerCandidates3250.filter { it.sector3250 == "NASAL" }
        val temporalCandidates3250 = allInnerCandidates3250.filter { it.sector3250 == "TEMPORAL" }
        val lateralCandidates3250 = nasalCandidates3250 + temporalCandidates3250

        val bottomYSeed3250 = weightedMedianCandidateCoord3250(bottomCandidates3250) { point3250 -> point3250.y }
        val nasalXSeed3250 = weightedMedianCandidateCoord3250(nasalCandidates3250) { point3250 -> point3250.x }
        val temporalXSeed3250 = weightedMedianCandidateCoord3250(temporalCandidates3250) { point3250 -> point3250.x }
        val lateralYSeed3250 = weightedMedianCandidateCoord3250(lateralCandidates3250) { point3250 -> point3250.y }

        val observedWidth3250 = if (nasalXSeed3250 != null && temporalXSeed3250 != null) {
            abs(nasalXSeed3250 - temporalXSeed3250)
        } else {
            Float.NaN
        }
        val pxPerMmSeed3250 = if (observedWidth3250.isFinite() && observedWidth3250 > 4f) {
            (observedWidth3250 / hboxMm3250).takeIf { it.isFinite() && it > 0.1f } ?: pxGuess3250
        } else {
            pxGuess3250
        }
        val hboxPx3250 = hboxMm3250 * pxPerMmSeed3250
        val vboxPx3250 = vboxMm3250 * pxPerMmSeed3250

        val inferredNasalX3250: Float?
        val inferredTemporalX3250: Float?
        if (nasalXSeed3250 != null && temporalXSeed3250 != null) {
            inferredNasalX3250 = nasalXSeed3250
            inferredTemporalX3250 = temporalXSeed3250
        } else if (nasalXSeed3250 != null) {
            inferredNasalX3250 = nasalXSeed3250
            inferredTemporalX3250 = if (nasalIsRight3250) nasalXSeed3250 - hboxPx3250 else nasalXSeed3250 + hboxPx3250
        } else if (temporalXSeed3250 != null) {
            inferredTemporalX3250 = temporalXSeed3250
            inferredNasalX3250 = if (nasalIsRight3250) temporalXSeed3250 + hboxPx3250 else temporalXSeed3250 - hboxPx3250
        } else {
            inferredNasalX3250 = null
            inferredTemporalX3250 = null
        }

        val centerX3250 = if (inferredNasalX3250 != null && inferredTemporalX3250 != null) {
            (inferredNasalX3250 + inferredTemporalX3250) * 0.5f
        } else {
            fallbackCenter3250.x
        }
        val centerY3250 = lateralYSeed3250 ?: fallbackCenter3250.y
        val source3250 = when {
            nasalXSeed3250 != null && temporalXSeed3250 != null -> "observed_inner"
            nasalXSeed3250 != null || temporalXSeed3250 != null -> "observed_lateral_plus_guess"
            else -> "fallback_filgeom"
        }
        val observedCenter3250 = PointF(centerX3250, centerY3250)
        val bottomLooksFalse3250 = bottomYSeed3250 != null &&
            (bottomYSeed3250 < pupilLocal3250.y || bottomYSeed3250 < roiH3250 * 0.50f)
        val seedValid3250 = observedCenter3250.x.isFinite() &&
            observedCenter3250.y.isFinite() &&
            observedCenter3250.x in 0f..roiW3250.toFloat() &&
            observedCenter3250.y in 0f..roiH3250.toFloat()
        val rejectReason3250 = when {
            !seedValid3250 -> "center_outside_roi"
            bottomLooksFalse3250 -> "bottom_false_ignored"
            source3250 == "fallback_filgeom" -> "fallback_filgeom"
            else -> "ok"
        }
        val scaleFromSeed3250 = (pxPerMmSeed3250 / pxGuess3250).takeIf { it.isFinite() && it > 0f } ?: 1f
        val seedFilLocal3250 = if (source3250 == "fallback_filgeom" || filLocal3250.isEmpty()) {
            filLocal3250
        } else {
            filLocal3250.map { p3250 ->
                PointF(
                    observedCenter3250.x + (p3250.x - fallbackCenter3250.x) * scaleFromSeed3250,
                    observedCenter3250.y + (p3250.y - fallbackCenter3250.y) * scaleFromSeed3250
                )
            }
        }
        Log.d(
            TAG,
            "OBSERVED_INNER_SEED3250[$eyeLabel3250] " +
                "bottomYSeed=${fmtNullable1_3250(bottomYSeed3250)} " +
                "nasalXSeed=${fmtNullable1_3250(nasalXSeed3250)} " +
                "temporalXSeed=${fmtNullable1_3250(temporalXSeed3250)} " +
                "center=${formatPointF3250(observedCenter3250)} " +
                "pxPerMmSeed=${fmt33250(pxPerMmSeed3250)} source=$source3250"
        )
        Log.d(
            TAG,
            "OBSERVED_INNER_SEED_SANITY3250[$eyeLabel3250] " +
                "bottomYSeed=${fmtNullable1_3250(bottomYSeed3250)} " +
                "pupilYLocal=${fmt13250(pupilLocal3250.y)} roiH=$roiH3250 " +
                "center=${formatPointF3250(observedCenter3250)} " +
                "seedValid=$seedValid3250 rejectReason=$rejectReason3250"
        )
        return ObservedInnerSeed3250(
            filLocal3250 = seedFilLocal3250,
            center3250 = observedCenter3250,
            pxPerMmSeed3250 = pxPerMmSeed3250,
            source3250 = source3250,
            bottomYSeed3250 = bottomYSeed3250,
            nasalXSeed3250 = nasalXSeed3250,
            temporalXSeed3250 = temporalXSeed3250,
            seedValid3250 = seedValid3250,
            rejectReason3250 = rejectReason3250
        )
    }

    @Deprecated("UNUSED_SAFE_TO_DELETE: legacy observed-sector helper superseded by RimEvidenceClassifier3250.")
    private fun isObservedSeedSector3250(candidate3250: StructuralCandidate3250, sector3250: String): Boolean {
        if (candidate3250.sector3250 == sector3250) return true
        return when (sector3250) {
            "NASAL" -> candidate3250.rSector3250 == 0 || candidate3250.rSector3250 == 7
            "TOP" -> candidate3250.rSector3250 == 1 || candidate3250.rSector3250 == 2
            "TEMPORAL" -> candidate3250.rSector3250 == 3 || candidate3250.rSector3250 == 4
            "BOTTOM" -> candidate3250.rSector3250 == 5 || candidate3250.rSector3250 == 6
            else -> false
        }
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

    @Deprecated("DUPLICATED_BY_NEW_CLASS: legacy observed classifier DTO superseded by RimEvidenceClassifier3250 internals.")
    private data class ObservedArcSeed3250(
        val xLeft3250: Float?,
        val xRight3250: Float?,
        val bottomY3250: Float?,
        val topY3250: Float?,
        val center3250: PointF,
        val seedBox3250: RectF,
        val xSource3250: String,
        val ySource3250: String,
        val partial3250: Boolean,
        val validForArcfit3250: Boolean,
        val reason3250: String
    )

    @Deprecated("DUPLICATED_BY_NEW_CLASS: legacy observed classifier DTO superseded by RimEvidenceClassifier3250 internals.")
    private data class ObservedArcStats3250(
        val idx3250: Int,
        val poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        val box3250: RectF,
        val center3250: PointF,
        val arcLengthPx3250: Float,
        val spanX3250: Float,
        val spanY3250: Float,
        val continuity3250: Float,
        val gapScore3250: Float,
        val filMedianDistPx3250: Float = 999f,
        val filNearFrac163250: Float = 0f,
        val structural3250: Boolean
    )

    @Deprecated("KEEP_TEMPORARY_ADAPTER: delegates active detection to RimEvidenceClassifier3250, old body is unreachable compatibility debt.")
    private fun selectStructuralObservedArcsOnly3250(
        eyeLabel3250: String,
        input3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filPtsLocal3250: List<PointF>,
        roiW3250: Int,
        roiH3250: Int,
        ctx3250: Context?,
        grayRoiU83250: ByteArray?,
        edgeU83250: ByteArray?,
        maxPoseKeep3250: Int,
        maxSupportKeep3250: Int,
        maxDrawKeep3250: Int
    ): CandidateLimit3250 {
        val rimEvidence3250 = RimEvidenceClassifier3250.classifyObservedArcsOnly3250(
            eyeLabel3250 = DnpEyeLabel3250.fromWireName3250(eyeLabel3250),
            input3250 = input3250,
            filPtsLocal3250 = filPtsLocal3250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250,
            maxPoseKeep3250 = maxPoseKeep3250,
            maxSupportKeep3250 = maxSupportKeep3250,
            maxDrawKeep3250 = maxDrawKeep3250
        )
        Log.d(
            TAG,
            "DETECTION_STAGE_ADAPTER3250[$eyeLabel3250] stage=detection source=${rimEvidence3250.source3250} " +
                "reason=${rimEvidence3250.reason3250} raw=${rimEvidence3250.rawPolys3250.size} " +
                "pose=${rimEvidence3250.posePolys3250.size} support=${rimEvidence3250.supportPolys3250.size} " +
                "rejected=${rimEvidence3250.rejectedPolys3250.size}"
        )
        return CandidateLimit3250(
            fitPolys3250 = rimEvidence3250.posePolys3250,
            drawPolys3250 = rimEvidence3250.drawPolys3250,
            posePolys3250 = rimEvidence3250.posePolys3250,
            supportPolys3250 = rimEvidence3250.supportPolys3250,
            innerAuditPolys3250 = rimEvidence3250.innerAuditPolys3250
        )
        @Suppress("UNREACHABLE_CODE")
        Log.d(
            TAG,
            "INOUT_FIL_BYPASS3250[$eyeLabel3250] enabled=false selectorUsesFil=true " +
                "selectorUsesRsector=false selectorUsesDistToFil=true arcfitMayUseFil=true"
        )
        if (input3250.isEmpty() || roiW3250 <= 0 || roiH3250 <= 0) {
            val emptySeed3250 = RectF(0f, 0f, roiW3250.toFloat().coerceAtLeast(0f), roiH3250.toFloat().coerceAtLeast(0f))
            Log.d(
                TAG,
                "OBSERVED_ARC_SEED3250[$eyeLabel3250] inputPolys=${input3250.size} eyeFilteredPolys=${input3250.size} " +
                    "xLeft=null xRight=null xSource=observed_lateral_arcs bottomY=null topY=null " +
                    "ySource=partial seedCenter=(${fmt13250(emptySeed3250.centerX())},${fmt13250(emptySeed3250.centerY())}) " +
                    "seedBox=${formatRectF3250(emptySeed3250)} usesFil=false"
            )
            Log.d(TAG, "AGUJERO_OBSERVED_CONTRACT3250[$eyeLabel3250] poseTop=0 poseBottom=0 poseNasal=0 poseTemporal=0 support=0 unknown=0 usesFil=false partial=true validForArcfit=false")
            Log.d(TAG, "CAND_STRUCT_SELECT3250[$eyeLabel3250] input=${input3250.size} keptPose=0 keptSupport=0 byTop=0 byBottom=0 byNasal=0 byTemporal=0 byCorner=0 reason=observed_empty")
            return CandidateLimit3250(emptyList(), emptyList(), emptyList())
        }

        val roiShort3250 = min(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val roiLong3250 = max(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val minArc3250 = max(10f, roiShort3250 * 0.025f)
        val filCorridorPx3250 = max(18f, roiShort3250 * 0.075f)
        var rejectedFarFil3250 = 0
        val stats3250 = input3250.mapIndexedNotNull { idx3250, poly3250 ->
            val pts3250 = poly3250.pointsLocal
            val box3250 = bboxOf3250(pts3250) ?: return@mapIndexedNotNull null
            val arc3250 = arcLengthPx3250(pts3250)
            val spanX3250 = box3250.width()
            val spanY3250 = box3250.height()
            val continuity3250 = continuityRatio3250(pts3250)
            val gap3250 = gapScore3250(pts3250)
            val filDists3250 = distancesToFil3250(pts3250, filPtsLocal3250)
            val filMedian3250 = medianFloat3250(filDists3250)
            val filNear163250 = if (filDists3250.isEmpty()) {
                0f
            } else {
                filDists3250.count { it <= filCorridorPx3250 }.toFloat() / filDists3250.size.toFloat()
            }
            val huge3250 = spanX3250 > roiW3250 * 0.74f || spanY3250 > roiH3250 * 0.74f
            val touchesRoi3250 =
                box3250.left <= 1f || box3250.top <= 1f || box3250.right >= roiW3250 - 2f || box3250.bottom >= roiH3250 - 2f
            val corridorOk3250 = filPtsLocal3250.size < 8 ||
                filMedian3250 <= filCorridorPx3250 * 1.45f ||
                filNear163250 >= 0.18f
            val structuralBase3250 =
                !huge3250 &&
                    !touchesRoi3250 &&
                    arc3250 >= minArc3250 &&
                    continuity3250 >= 0.18f &&
                    gap3250 >= 0.08f
            if (structuralBase3250 && !corridorOk3250) {
                rejectedFarFil3250++
            }
            val structural3250 = structuralBase3250 && corridorOk3250
            ObservedArcStats3250(
                idx3250 = idx3250,
                poly3250 = poly3250,
                box3250 = box3250,
                center3250 = PointF(box3250.centerX(), box3250.centerY()),
                arcLengthPx3250 = arc3250,
                spanX3250 = spanX3250,
                spanY3250 = spanY3250,
                continuity3250 = continuity3250,
                gapScore3250 = gap3250,
                filMedianDistPx3250 = filMedian3250,
                filNearFrac163250 = filNear163250,
                structural3250 = structural3250
            )
        }
        Log.d(
            TAG,
            "FIL_CORRIDOR_GATE3250[$eyeLabel3250] inputPolys=${input3250.size} corridorPx=${fmt13250(filCorridorPx3250)} " +
                "rejectedFarFromSeed=$rejectedFarFil3250 seedPts=${filPtsLocal3250.size} reason=outside_fil_seed_corridor"
        )
        val structural3250 = stats3250.filter { it.structural3250 }
        val lateral3250 = structural3250.filter {
            it.spanY3250 >= max(roiShort3250 * 0.10f, it.spanX3250 * 1.15f) &&
                it.arcLengthPx3250 >= minArc3250 * 1.15f
        }
        val horizontal3250 = structural3250.filter {
            it.spanX3250 >= max(roiShort3250 * 0.10f, it.spanY3250 * 1.05f) &&
                it.arcLengthPx3250 >= minArc3250
        }
        val xSource3250: String
        val xLeft3250: Float?
        val xRight3250: Float?
        if (lateral3250.size >= 2) {
            xLeft3250 = observedQuantile3250(lateral3250.map { it.center3250.x }, 0.15f)
            xRight3250 = observedQuantile3250(lateral3250.map { it.center3250.x }, 0.85f)
            xSource3250 = "observed_lateral_arcs"
        } else {
            xLeft3250 = observedQuantile3250(structural3250.map { it.box3250.left }, 0.12f)
            xRight3250 = observedQuantile3250(structural3250.map { it.box3250.right }, 0.88f)
            xSource3250 = "observed_structural_extents"
        }
        val bottomY3250 = observedQuantile3250(horizontal3250.map { it.center3250.y }, 0.88f)
            ?: observedQuantile3250(structural3250.map { it.box3250.bottom }, 0.86f)
        val topY3250 = observedQuantile3250(horizontal3250.map { it.center3250.y }, 0.12f)
            ?: observedQuantile3250(structural3250.map { it.box3250.top }, 0.14f)
        val ySource3250 = when {
            bottomY3250 != null && topY3250 != null -> "observed_arcs"
            bottomY3250 != null -> "bottom_only"
            else -> "partial"
        }
        val fallbackBox3250 = bboxOf3250(structural3250.flatMap { it.poly3250.pointsLocal })
            ?: RectF(0f, 0f, roiW3250.toFloat(), roiH3250.toFloat())
        val seedLeft3250 = xLeft3250 ?: fallbackBox3250.left
        val seedRight3250 = xRight3250 ?: fallbackBox3250.right
        val seedTop3250 = topY3250 ?: fallbackBox3250.top
        val seedBottom3250 = bottomY3250 ?: fallbackBox3250.bottom
        val seedBox3250 = RectF(
            min(seedLeft3250, seedRight3250).coerceIn(0f, roiW3250.toFloat()),
            min(seedTop3250, seedBottom3250).coerceIn(0f, roiH3250.toFloat()),
            max(seedLeft3250, seedRight3250).coerceIn(0f, roiW3250.toFloat()),
            max(seedTop3250, seedBottom3250).coerceIn(0f, roiH3250.toFloat())
        )
        val seedCenter3250 = PointF(seedBox3250.centerX(), seedBox3250.centerY())
        val lateralOk3250 = xLeft3250 != null && xRight3250 != null && abs(xRight3250 - xLeft3250) >= roiShort3250 * 0.22f
        val bottomOk3250 = bottomY3250 != null
        val partial3250 = !lateralOk3250 || !bottomOk3250 || topY3250 == null
        val validForArcfit3250 = lateralOk3250 && bottomOk3250
        val reasonSeed3250 = when {
            !lateralOk3250 -> "missing_reliable_laterals"
            !bottomOk3250 -> "missing_reliable_bottom"
            topY3250 == null -> "partial_top_missing"
            else -> "ok"
        }
        val seed3250 = ObservedArcSeed3250(
            xLeft3250 = xLeft3250,
            xRight3250 = xRight3250,
            bottomY3250 = bottomY3250,
            topY3250 = topY3250,
            center3250 = seedCenter3250,
            seedBox3250 = seedBox3250,
            xSource3250 = xSource3250,
            ySource3250 = ySource3250,
            partial3250 = partial3250,
            validForArcfit3250 = validForArcfit3250,
            reason3250 = reasonSeed3250
        )
        Log.d(
            TAG,
            "OBSERVED_ARC_SEED3250[$eyeLabel3250] inputPolys=${input3250.size} eyeFilteredPolys=${input3250.size} " +
                "xLeft=${fmtNullable13250(seed3250.xLeft3250)} xRight=${fmtNullable13250(seed3250.xRight3250)} " +
                "xSource=${seed3250.xSource3250} bottomY=${fmtNullable13250(seed3250.bottomY3250)} " +
                "topY=${fmtNullable13250(seed3250.topY3250)} ySource=${seed3250.ySource3250} " +
                "seedCenter=${formatPointF3250(seed3250.center3250)} seedBox=${formatRectF3250(seed3250.seedBox3250)} usesFil=false"
        )

        val candidates3250 = buildObservedRoleCandidates3250(
            eyeLabel3250 = eyeLabel3250,
            stats3250 = stats3250,
            seed3250 = seed3250,
            roiShort3250 = roiShort3250,
            roiLong3250 = roiLong3250
        )
        val poseCandidates3250 = candidates3250
            .filter { it.pose3250 }
            .sortedWith(structuralCandidateComparator3250())
            .take(maxPoseKeep3250)
        val selectedPoseIds3250 = poseCandidates3250.map { it.idx3250 }.toSet()
        val supportCandidates3250 = candidates3250
            .filter { it.rawRole3250 == "OUTER_RIM" && !selectedPoseIds3250.contains(it.idx3250) }
            .sortedWith(structuralCandidateComparator3250())
            .take((maxSupportKeep3250 - poseCandidates3250.size).coerceAtLeast(0))
        val draw3250 = poseCandidates3250.take(maxDrawKeep3250)

        Log.d(
            TAG,
            "AGUJERO_OBSERVED_CONTRACT3250[$eyeLabel3250] " +
                "poseTop=${poseCandidates3250.count { it.sector3250 == "TOP" }} " +
                "poseBottom=${poseCandidates3250.count { it.sector3250 == "BOTTOM" }} " +
                "poseNasal=${poseCandidates3250.count { it.sector3250 == "NASAL" }} " +
                "poseTemporal=${poseCandidates3250.count { it.sector3250 == "TEMPORAL" }} " +
                "support=${supportCandidates3250.size} unpairedSupportRejected=${candidates3250.count { it.rawRole3250 == "SUPPORT_ONLY" }} unknown=${candidates3250.count { it.rawRole3250 == "UNKNOWN" }} " +
                "usesFil=false partial=${seed3250.partial3250} validForArcfit=${seed3250.validForArcfit3250}"
        )
        Log.d(
            TAG,
            "INOUT_COMPARE_OLD_VS_OBSERVED3250[$eyeLabel3250] oldPose=not_evaluated observedPose=${poseCandidates3250.size} " +
                "oldUsedFil=true observedUsedFil=false"
        )
        Log.d(
            TAG,
            "CAND_STRUCT_SELECT3250[$eyeLabel3250] input=${input3250.size} keptPose=${poseCandidates3250.size} keptSupport=${supportCandidates3250.size} " +
                "byTop=${poseCandidates3250.count { it.sector3250 == "TOP" }} byBottom=${poseCandidates3250.count { it.sector3250 == "BOTTOM" }} " +
                "byNasal=${poseCandidates3250.count { it.sector3250 == "NASAL" }} byTemporal=${poseCandidates3250.count { it.sector3250 == "TEMPORAL" }} " +
                "byCorner=0 reason=observed_arcs_only_${seed3250.reason3250}"
        )
        Log.d(TAG, "CAND_LIMIT3250[$eyeLabel3250] input=${input3250.size} keptFit=${poseCandidates3250.size} keptDraw=${draw3250.size}")
        Log.d(
            TAG,
            "TRAMO_CONTRACT3250[$eyeLabel3250] poseSegments=${poseCandidates3250.size} withR=0 " +
                "inner=${poseCandidates3250.count { it.role3250 == "INNER_RIM" }} bottom=${poseCandidates3250.count { it.sector3250 == "BOTTOM" }} " +
                "top=${poseCandidates3250.count { it.sector3250 == "TOP" }} nasal=${poseCandidates3250.count { it.sector3250 == "NASAL" }} " +
                "temporal=${poseCandidates3250.count { it.sector3250 == "TEMPORAL" }} avgArcLen=${fmt13250(poseCandidates3250.map { it.arcLengthPx3250 }.averageOrZero3250())} " +
                "avgRadialStd=0.0 syntheticSuspect=0"
        )
        poseCandidates3250.forEachIndexed { rank3250, cand3250 ->
            Log.d(
                TAG,
                "POLY_ARC_POSE_SOURCE3250[$eyeLabel3250] candidateId=$rank3250 class=${cand3250.class3250} " +
                    "arcLen=${fmt13250(cand3250.arcLengthPx3250)} spanX=${fmt13250(cand3250.spanX3250)} spanY=${fmt13250(cand3250.spanY3250)} " +
                    "sector=${cand3250.sector3250} rSector=-1 role=${cand3250.role3250} innerScore=${fmt33250(cand3250.innerScore3250)} " +
                    "outerPenalty=${fmt33250(cand3250.outerPenalty3250)} corridorPenalty=0.000 supportScore=${fmt33250(cand3250.supportScore3250)} usedForPose=true"
            )
        }
        if (ctx3250 != null && grayRoiU83250 != null && edgeU83250 != null) {
            dumpObservedInnerOuterOnly3250(
                ctx = ctx3250,
                grayRoiU83250 = grayRoiU83250,
                edgeU83250 = edgeU83250,
                roiW3250 = roiW3250,
                roiH3250 = roiH3250,
                seed3250 = seed3250,
                candidates3250 = candidates3250,
                eyeLabel3250 = eyeLabel3250,
                name3250 = "INNER_OUTER_OBSERVED_ONLY_$eyeLabel3250"
            )
        }
        return CandidateLimit3250(
            fitPolys3250 = poseCandidates3250.map { it.poly3250 },
            drawPolys3250 = draw3250.map { it.poly3250 },
            posePolys3250 = poseCandidates3250.map { it.poly3250 },
            supportPolys3250 = supportCandidates3250.map { it.poly3250 },
            innerAuditPolys3250 = candidates3250.filter { it.rawRole3250 == "INNER_RIM" }.map { it.poly3250 },
            innerAuditCandidates3250 = candidates3250.filter { it.rawRole3250 == "INNER_RIM" },
            poseCandidates3250 = poseCandidates3250,
            supportCandidates3250 = supportCandidates3250
        )
    }

    private fun observedQuantile3250(values3250: List<Float>, q3250: Float): Float? {
        val sorted3250 = values3250.filter { it.isFinite() }.sorted()
        if (sorted3250.isEmpty()) return null
        val idx3250 = ((sorted3250.size - 1) * q3250.coerceIn(0f, 1f)).roundToInt().coerceIn(0, sorted3250.lastIndex)
        return sorted3250[idx3250]
    }

    private fun List<Float>.averageOrZero3250(): Float =
        if (isEmpty()) 0f else average().toFloat()

    private fun fmtNullable13250(v3250: Float?): String =
        v3250?.takeIf { it.isFinite() }?.let { fmt13250(it) } ?: "null"

    @Deprecated("DUPLICATED_BY_NEW_CLASS: unreachable legacy observed classifier body superseded by RimEvidenceClassifier3250.")
    private fun buildObservedRoleCandidates3250(
        eyeLabel3250: String,
        stats3250: List<ObservedArcStats3250>,
        seed3250: ObservedArcSeed3250,
        roiShort3250: Float,
        roiLong3250: Float
    ): List<StructuralCandidate3250> {
        data class MutableRole3250(
            val stats3250: ObservedArcStats3250,
            var role3250: String,
            var class3250: String,
            var pose3250: Boolean,
            var supportOnly3250: Boolean,
            var reason3250: String,
            val sector3250: String
        )

        val mutable3250 = stats3250.map { stat3250 ->
            val sector3250 = observedSectorForStats3250(eyeLabel3250, stat3250, seed3250)
            val baseRole3250 = if (stat3250.structural3250) "SUPPORT_ONLY" else "REJECT"
            MutableRole3250(
                stats3250 = stat3250,
                role3250 = baseRole3250,
                class3250 = if (stat3250.structural3250) "SUPPORT" else "REJECT",
                pose3250 = false,
                supportOnly3250 = stat3250.structural3250,
                reason3250 = if (stat3250.structural3250) "observed_support_no_pair" else "rejected_non_structural_observed",
                sector3250 = sector3250
            )
        }
        val byId3250 = mutable3250.associateBy { it.stats3250.idx3250 }
        val usedInPair3250 = HashSet<Int>()
        val sectors3250 = listOf("BOTTOM", "NASAL", "TEMPORAL", "TOP")
        for (sector3250 in sectors3250) {
            val group3250 = mutable3250
                .filter { it.stats3250.structural3250 && it.sector3250 == sector3250 }
                .sortedByDescending { it.stats3250.arcLengthPx3250 }
            val pairAttempts3250 = ArrayList<Triple<MutableRole3250, MutableRole3250, Float>>()
            for (i3250 in group3250.indices) {
                for (j3250 in i3250 + 1 until group3250.size) {
                    val a3250 = group3250[i3250]
                    val b3250 = group3250[j3250]
                    val gap3250 = distPoints3250(a3250.stats3250.center3250, b3250.stats3250.center3250)
                    pairAttempts3250 += Triple(a3250, b3250, gap3250)
                }
            }
            for ((a3250, b3250, gap3250) in pairAttempts3250.sortedBy { it.third }) {
                if (usedInPair3250.contains(a3250.stats3250.idx3250) || usedInPair3250.contains(b3250.stats3250.idx3250)) continue
                val maxPairGap3250 = max(18f, min(a3250.stats3250.arcLengthPx3250, b3250.stats3250.arcLengthPx3250) * 0.32f)
                    .coerceAtMost(max(34f, roiShort3250 * 0.10f))
                val minPairGap3250 = 3f
                val gapOk3250 = gap3250 in minPairGap3250..maxPairGap3250
                if (!gapOk3250) {
                    Log.d(
                        TAG,
                        "PAIR_OBSERVED_AUDIT3250[$eyeLabel3250] sector=$sector3250 idA=${a3250.stats3250.idx3250} " +
                            "idB=${b3250.stats3250.idx3250} gapPx=${fmt13250(gap3250)} gapOk=false innerId=-1 outerId=-1 " +
                            "reason=observed_pair_geometry rejectedReason=${if (gap3250 < minPairGap3250) "gap_too_small" else "ambiguous"}"
                    )
                    if (gap3250 < minPairGap3250) {
                        a3250.role3250 = "UNKNOWN"
                        b3250.role3250 = "UNKNOWN"
                        a3250.class3250 = "UNKNOWN"
                        b3250.class3250 = "UNKNOWN"
                        a3250.supportOnly3250 = false
                        b3250.supportOnly3250 = false
                        a3250.reason3250 = "gap_too_small"
                        b3250.reason3250 = "gap_too_small"
                    }
                    continue
                }
                val da3250 = distPoints3250(a3250.stats3250.center3250, seed3250.center3250)
                val db3250 = distPoints3250(b3250.stats3250.center3250, seed3250.center3250)
                val inner3250 = if (da3250 <= db3250) a3250 else b3250
                val outer3250 = if (inner3250 === a3250) b3250 else a3250
                inner3250.role3250 = "INNER_RIM"
                inner3250.class3250 = sector3250
                inner3250.pose3250 = true
                inner3250.supportOnly3250 = false
                inner3250.reason3250 = "observed_pair_inner"
                outer3250.role3250 = "OUTER_RIM"
                outer3250.class3250 = "SUPPORT"
                outer3250.pose3250 = false
                outer3250.supportOnly3250 = true
                outer3250.reason3250 = "observed_pair_outer"
                usedInPair3250 += inner3250.stats3250.idx3250
                usedInPair3250 += outer3250.stats3250.idx3250
                Log.d(
                    TAG,
                    "PAIR_OBSERVED_AUDIT3250[$eyeLabel3250] sector=$sector3250 idA=${a3250.stats3250.idx3250} " +
                        "idB=${b3250.stats3250.idx3250} gapPx=${fmt13250(gap3250)} gapOk=true " +
                        "innerId=${inner3250.stats3250.idx3250} outerId=${outer3250.stats3250.idx3250} " +
                        "reason=observed_pair_geometry rejectedReason=none"
                )
            }
        }
        val nasalAlreadyPromoted3250 = mutable3250.any { it.sector3250 == "NASAL" && it.pose3250 }
        if (!nasalAlreadyPromoted3250) {
            val filCorridorPx3250 = max(18f, roiShort3250 * 0.075f)
            mutable3250
                .filter {
                    it.sector3250 == "NASAL" &&
                        it.stats3250.structural3250 &&
                        it.role3250 == "SUPPORT_ONLY" &&
                        !usedInPair3250.contains(it.stats3250.idx3250)
                }
                .filter {
                    it.stats3250.filMedianDistPx3250 <= filCorridorPx3250 * 1.25f ||
                        it.stats3250.filNearFrac163250 >= 0.28f
                }
                .sortedWith(
                    compareByDescending<MutableRole3250> { it.stats3250.arcLengthPx3250 }
                        .thenBy { it.stats3250.filMedianDistPx3250 }
                )
                .firstOrNull()
                ?.let { nasal3250 ->
                    nasal3250.role3250 = "INNER_RIM"
                    nasal3250.class3250 = "NASAL"
                    nasal3250.pose3250 = true
                    nasal3250.supportOnly3250 = false
                    nasal3250.reason3250 = "observed_single_nasal_inner_fil_corridor"
                    usedInPair3250 += nasal3250.stats3250.idx3250
                    Log.d(
                        TAG,
                        "NASAL_ARC_PROMOTED3250[$eyeLabel3250] id=${nasal3250.stats3250.idx3250} " +
                            "arcLen=${fmt13250(nasal3250.stats3250.arcLengthPx3250)} " +
                            "filMedianDist=${fmt13250(nasal3250.stats3250.filMedianDistPx3250)} " +
                            "nearFrac=${fmt33250(nasal3250.stats3250.filNearFrac163250)} reason=single_nasal_inside_fil_corridor"
                    )
                }
        }
        return mutable3250.map { item3250 ->
            val stat3250 = item3250.stats3250
            val arcNorm3250 = (stat3250.arcLengthPx3250 / (roiLong3250 * 0.34f)).coerceIn(0f, 1f)
            val spanNorm3250 = (max(stat3250.spanX3250, stat3250.spanY3250) / (roiLong3250 * 0.30f)).coerceIn(0f, 1f)
            val supportScore3250 = (
                stat3250.continuity3250 * 0.34f +
                    stat3250.gapScore3250 * 0.22f +
                    arcNorm3250 * 0.24f +
                    spanNorm3250 * 0.20f
                ).coerceIn(0f, 1f)
            val roleForLog3250 = when (item3250.role3250) {
                "INNER_RIM" -> "INNER"
                "OUTER_RIM" -> "OUTER"
                "SUPPORT_ONLY" -> "SUPPORT"
                "REJECT" -> "REJECTED"
                else -> item3250.role3250
            }
            Log.d(
                TAG,
                "OBSERVED_INOUT_ROLE3250[$eyeLabel3250] id=${stat3250.idx3250} role=$roleForLog3250 " +
                    "sector=${item3250.sector3250} source=observed_geometry usesFil=false reason=${item3250.reason3250}"
            )
            StructuralCandidate3250(
                idx3250 = stat3250.idx3250,
                poly3250 = stat3250.poly3250,
                class3250 = item3250.class3250,
                sector3250 = item3250.sector3250,
                rSector3250 = -1,
                rStart3250 = -1,
                rEnd3250 = -1,
                role3250 = item3250.role3250,
                rawRole3250 = item3250.role3250,
                arcLengthPx3250 = stat3250.arcLengthPx3250,
                spanX3250 = stat3250.spanX3250,
                spanY3250 = stat3250.spanY3250,
                continuity3250 = stat3250.continuity3250,
                gapScore3250 = stat3250.gapScore3250,
                nearFilScore3250 = 0f,
                innerScore3250 = if (item3250.role3250 == "INNER_RIM") 1f else 0f,
                outerPenalty3250 = if (item3250.role3250 == "OUTER_RIM") 1f else 0f,
                corridorPenalty3250 = 0f,
                radialMean3250 = 0f,
                radialStd3250 = 0f,
                supportScore3250 = supportScore3250,
                pose3250 = item3250.pose3250,
                supportOnly3250 = item3250.supportOnly3250,
                reason3250 = item3250.reason3250
            )
        }
    }

    @Deprecated("DUPLICATED_BY_NEW_CLASS: unreachable legacy observed classifier body superseded by RimEvidenceClassifier3250.")
    private fun observedSectorForStats3250(
        eyeLabel3250: String,
        stat3250: ObservedArcStats3250,
        seed3250: ObservedArcSeed3250
    ): String {
        val box3250 = seed3250.seedBox3250
        val dx3250 = stat3250.center3250.x - seed3250.center3250.x
        val dy3250 = stat3250.center3250.y - seed3250.center3250.y
        val normDx3250 = abs(dx3250) / box3250.width().coerceAtLeast(1f)
        val normDy3250 = abs(dy3250) / box3250.height().coerceAtLeast(1f)
        if (normDy3250 >= normDx3250) {
            return if (dy3250 >= 0f) "BOTTOM" else "TOP"
        }
        val rightSide3250 = dx3250 >= 0f
        return when (eyeLabel3250.uppercase(Locale.US)) {
            "OD" -> if (rightSide3250) "NASAL" else "TEMPORAL"
            "OI" -> if (rightSide3250) "TEMPORAL" else "NASAL"
            else -> if (rightSide3250) "TEMPORAL" else "NASAL"
        }
    }

    private fun dumpObservedInnerOuterOnly3250(
        ctx: Context,
        grayRoiU83250: ByteArray,
        edgeU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        seed3250: ObservedArcSeed3250,
        candidates3250: List<StructuralCandidate3250>,
        eyeLabel3250: String,
        name3250: String
    ) {
        val n3250 = roiW3250 * roiH3250
        if (roiW3250 <= 0 || roiH3250 <= 0 || grayRoiU83250.size < n3250 || edgeU83250.size < n3250) {
            Log.d(TAG, "INNER_OUTER_OBSERVED_ONLY_SKIP3250[$eyeLabel3250] reason=invalid_input name=$name3250")
            return
        }
        val bmp3250 = bitmapFromGray3250(grayRoiU83250, roiW3250, roiH3250)
        val c3250 = Canvas(bmp3250)
        drawEdgePoints3250(c3250, edgeU83250, roiW3250, roiH3250)
        val pSeed3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 90, 255)
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val pHalo3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 4f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        c3250.drawRect(seed3250.seedBox3250, pSeed3250)
        candidates3250
            .filter { it.role3250 != "REJECT" }
            .forEach { cand3250 ->
                val pRole3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = when (cand3250.role3250) {
                        "INNER_RIM" -> Color.rgb(0, 255, 0)
                        "OUTER_RIM" -> Color.rgb(255, 150, 0)
                        "SUPPORT_ONLY" -> Color.YELLOW
                        "UNKNOWN" -> Color.rgb(150, 150, 150)
                        else -> Color.rgb(90, 90, 90)
                    }
                    style = Paint.Style.STROKE
                    strokeWidth = 2.5f
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                }
                drawPolylineLocal3250(c3250, cand3250.poly3250.pointsLocal, pHalo3250)
                drawPolylineLocal3250(c3250, cand3250.poly3250.pointsLocal, pRole3250)
            }
        EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(context = ctx, bitmap = bmp3250, name = name3250)
    }

    private fun selectStructuralArcFilCandidates3250(
        eyeLabel3250: String,
        input3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filPtsLocal3250: List<PointF> = emptyList(),
        roiW3250: Int,
        roiH3250: Int,
        ctx3250: Context? = null,
        grayRoiU83250: ByteArray? = null,
        edgeU83250: ByteArray? = null,
        maxPoseKeep3250: Int = MAX_ARCFIL_CANDIDATES_3250,
        maxSupportKeep3250: Int = MAX_ARCFIL_SUPPORT_CANDIDATES_3250,
        maxDrawKeep3250: Int = MAX_ARCFIL_DRAW_CANDIDATES_3250
    ): CandidateLimit3250 {
        if (USE_OBSERVED_ARCS_ONLY_SELECTOR_3250) {
            return selectStructuralObservedArcsOnly3250(
                eyeLabel3250 = eyeLabel3250,
                input3250 = input3250,
                filPtsLocal3250 = filPtsLocal3250,
                roiW3250 = roiW3250,
                roiH3250 = roiH3250,
                ctx3250 = ctx3250,
                grayRoiU83250 = grayRoiU83250,
                edgeU83250 = edgeU83250,
                maxPoseKeep3250 = maxPoseKeep3250,
                maxSupportKeep3250 = maxSupportKeep3250,
                maxDrawKeep3250 = maxDrawKeep3250
            )
        }
        if (input3250.isEmpty() || filPtsLocal3250.size < 8) {
            Log.d(TAG, "POLY_SOURCE_STRUCT_AUDIT3250[$eyeLabel3250] totalPolys=${input3250.size} poseTop=0 poseBottom=0 poseNasal=0 poseTemporal=0 poseCorner=0 supportOnly=0 rejected=0")
            Log.d(TAG, "POLY_R_SECTOR_AUDIT3250[$eyeLabel3250] totalPolys=${input3250.size} totalSegments=0 sector0=0 sector45=0 sector90=0 sector135=0 sector180=0 sector225=0 sector270=0 sector315=0 innerBySector=0,0,0,0,0,0,0,0 outerBySector=0,0,0,0,0,0,0,0 supportBySector=0,0,0,0,0,0,0,0")
            Log.d(TAG, "CAND_STRUCT_SELECT3250[$eyeLabel3250] input=${input3250.size} keptPose=0 keptSupport=0 byTop=0 byBottom=0 byNasal=0 byTemporal=0 byCorner=0 reason=empty_or_no_fil")
            Log.d(TAG, "CAND_LIMIT3250[$eyeLabel3250] input=${input3250.size} keptFit=0 keptDraw=0")
            Log.d(TAG, "INNER_CONSUMED_CONTRACT3250[$eyeLabel3250] structCandidates=0 innerCandidates=0 registrableInner=0 outerRejected=0 scanlineRejected=0 lowUltraOrphanRejected=0 passedToArcFit=0")
            Log.d(TAG, "TRAMO_CONTRACT3250[$eyeLabel3250] poseSegments=0 withR=0 inner=0 bottom=0 top=0 nasal=0 temporal=0 avgArcLen=0.0 avgRadialStd=0.0 syntheticSuspect=0")
            return CandidateLimit3250(emptyList(), emptyList(), emptyList())
        }
        val seedBox3250 = bboxOf3250(filPtsLocal3250)
        val center3250 = rectCenter3250(seedBox3250) ?: PointF(roiW3250 * 0.5f, roiH3250 * 0.5f)
        val roiShort3250 = min(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val roiLong3250 = max(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val minPoseArc3250 = max(14f, roiShort3250 * 0.045f)
        val minSupportArc3250 = max(6f, roiShort3250 * 0.018f)
        val segments3250 = buildRSegments3250(
            eyeLabel3250 = eyeLabel3250,
            input3250 = input3250,
            center3250 = center3250
        )
        val candidates3250 = segments3250.map { seg3250 ->
            val pts3250 = seg3250.poly3250.pointsLocal
            val box3250 = bboxOf3250(pts3250)
            val arc3250 = arcLengthPx3250(pts3250)
            val spanX3250 = box3250?.width() ?: 0f
            val spanY3250 = box3250?.height() ?: 0f
            val continuity3250 = continuityRatio3250(pts3250)
            val gap3250 = gapScore3250(pts3250)
            val distances3250 = distancesToFil3250(pts3250, filPtsLocal3250)
            val nearStats3250 = seedFilWeightStats3250(
                distances3250 = distances3250,
                points3250 = pts3250,
                seedTop3250 = seedBox3250?.top ?: Float.NEGATIVE_INFINITY,
                roiW3250 = roiW3250,
                roiH3250 = roiH3250
            )
            val sectorLabel3250 = rSectorLabel3250(seg3250.sector3250)
            val roleMetrics3250 = polyRoleMetricsByR3250(
                points3250 = pts3250,
                eyeLabel3250 = eyeLabel3250,
                center3250 = center3250,
                filPtsLocal3250 = filPtsLocal3250,
                roiW3250 = roiW3250,
                roiH3250 = roiH3250
            )
            val maxSpan3250 = max(spanX3250, spanY3250)
            val huge3250 = roiW3250 > 0 && roiH3250 > 0 &&
                (spanX3250 > roiW3250.toFloat() * 0.72f || spanY3250 > roiH3250.toFloat() * 0.72f)
            val structural3250 = !huge3250 && continuity3250 >= 0.26f && gap3250 >= 0.12f
            val role3250 = roleMetrics3250.role3250
            val rSpan3250 = if (seg3250.rEnd3250 >= seg3250.rStart3250) {
                seg3250.rEnd3250 - seg3250.rStart3250 + 1
            } else {
                0
            }
            val scanline3250 = isLikelyArcFitScanline3250(
                points3250 = pts3250,
                spanX3250 = spanX3250,
                spanY3250 = spanY3250,
                roiShort3250 = roiShort3250
            )
            val innerRadialMin3250 = -((roiShort3250 * 0.10f).coerceIn(5f, 18f))
            val innerRadialMax3250 = (roiShort3250 * 0.07f).coerceIn(3f, 12f)
            val innerRadialOk3250 = roleMetrics3250.radialMean3250 in innerRadialMin3250..innerRadialMax3250
            val innerStdOk3250 = roleMetrics3250.radialStd3250 <= (roiShort3250 * 0.08f).coerceIn(5f, 16f)
            val rSpanOk3250 = rSpan3250 >= 2
            val poseAllowedBySector3250 = sectorLabel3250 == "NASAL" ||
                sectorLabel3250 == "BOTTOM" ||
                sectorLabel3250 == "TOP" ||
                (sectorLabel3250 == "TEMPORAL" && !nearStats3250.touchRoi3250 && arc3250 >= minPoseArc3250 * 1.4f)
            val innerPose3250 = structural3250 &&
                poseAllowedBySector3250 &&
                role3250 == "INNER_RIM" &&
                innerRadialOk3250 &&
                innerStdOk3250 &&
                rSpanOk3250 &&
                !scanline3250
            val usefulSupport3250 = arc3250 >= minSupportArc3250 && (role3250 == "OUTER_RIM" || role3250 == "SUPPORT_ONLY" || nearStats3250.nearFrac163250 > 0.01f)
            val class3250 = when {
                innerPose3250 -> sectorLabel3250
                usefulSupport3250 -> "SUPPORT"
                else -> "REJECT"
            }
            val spanScore3250 = (maxSpan3250 / (roiLong3250 * 0.34f)).coerceIn(0f, 1f)
            val sectorWeight3250 = when (seg3250.sector3250) {
                0, 7 -> 1.00f
                6 -> 0.98f
                5 -> 0.90f
                1 -> 0.86f
                2 -> 0.72f
                3, 4 -> 0.62f
                else -> 0.50f
            }
            val consecutivePotential3250 = if (seg3250.rEnd3250 >= seg3250.rStart3250) {
                ((seg3250.rEnd3250 - seg3250.rStart3250 + 1) / 100f).coerceIn(0f, 1f)
            } else {
                0.5f
            }
            val supportScore3250 = (
                continuity3250 * 0.28f +
                    gap3250 * 0.22f +
                    spanScore3250 * 0.20f +
                    consecutivePotential3250 * 0.18f +
                    nearStats3250.wMean3250 * 0.12f
                ) * sectorWeight3250
            val innerNonPoseReason3250 = if (role3250 == "INNER_RIM" && !innerPose3250) {
                when {
                    huge3250 -> "rejected_huge"
                    continuity3250 < 0.26f -> "rejected_inner_low_continuity"
                    gap3250 < 0.12f -> "rejected_inner_low_gap"
                    !poseAllowedBySector3250 -> "rejected_inner_sector_not_allowed"
                    !innerRadialOk3250 -> "rejected_inner_radial_band"
                    !innerStdOk3250 -> "rejected_inner_radial_std"
                    !rSpanOk3250 -> "rejected_inner_degenerate_r"
                    scanline3250 -> "rejected_inner_scanline"
                    else -> "rejected_inner_not_registrable"
                }
            } else {
                null
            }
            val reason3250 = when {
                innerNonPoseReason3250 != null -> innerNonPoseReason3250
                class3250 == "REJECT" && huge3250 -> "rejected_huge"
                class3250 == "REJECT" && role3250 == "INNER_RIM" && scanline3250 -> "rejected_inner_scanline"
                class3250 == "REJECT" && role3250 == "INNER_RIM" && !innerRadialOk3250 -> "rejected_inner_radial_band"
                class3250 == "REJECT" && role3250 == "INNER_RIM" && !innerStdOk3250 -> "rejected_inner_radial_std"
                class3250 == "REJECT" && role3250 == "INNER_RIM" && !rSpanOk3250 -> "rejected_inner_degenerate_r"
                class3250 == "REJECT" -> "rejected_no_r_structure"
                class3250 == "SUPPORT" && role3250 == "OUTER_RIM" -> "outer_log_only"
                class3250 == "SUPPORT" -> "support_r_segment"
                else -> "pose_inner_r_segment_prefit"
            }
            StructuralCandidate3250(
                idx3250 = seg3250.sourcePolyId3250 * 1000 + seg3250.sector3250,
                poly3250 = seg3250.poly3250,
                class3250 = class3250,
                sector3250 = sectorLabel3250,
                rSector3250 = seg3250.sector3250,
                rStart3250 = seg3250.rStart3250,
                rEnd3250 = seg3250.rEnd3250,
                role3250 = if (class3250 == "REJECT") "REJECT" else role3250,
                rawRole3250 = role3250,
                arcLengthPx3250 = arc3250,
                spanX3250 = spanX3250,
                spanY3250 = spanY3250,
                continuity3250 = continuity3250,
                gapScore3250 = gap3250,
                nearFilScore3250 = nearStats3250.wMean3250,
                innerScore3250 = roleMetrics3250.innerScore3250,
                outerPenalty3250 = roleMetrics3250.outerPenalty3250,
                corridorPenalty3250 = roleMetrics3250.corridorPenalty3250,
                radialMean3250 = roleMetrics3250.radialMean3250,
                radialStd3250 = roleMetrics3250.radialStd3250,
                supportScore3250 = supportScore3250.coerceIn(0f, 1f),
                pose3250 = innerPose3250,
                supportOnly3250 = class3250 == "SUPPORT",
                reason3250 = reason3250
            )
        }
        val innerBySector3250 = IntArray(8)
        val outerBySector3250 = IntArray(8)
        val supportBySector3250 = IntArray(8)
        candidates3250.forEach { cand3250 ->
            val s3250 = cand3250.rSector3250.coerceIn(0, 7)
            when (cand3250.rawRole3250) {
                "INNER_RIM" -> innerBySector3250[s3250]++
                "OUTER_RIM" -> outerBySector3250[s3250]++
                "SUPPORT_ONLY" -> supportBySector3250[s3250]++
            }
            if (cand3250.supportOnly3250) supportBySector3250[s3250]++
        }
        val sectorCounts3250 = IntArray(8)
        candidates3250.forEach { sectorCounts3250[it.rSector3250.coerceIn(0, 7)]++ }
        Log.d(
            TAG,
            "POLY_R_SECTOR_AUDIT3250[$eyeLabel3250] totalPolys=${input3250.size} totalSegments=${candidates3250.size} " +
                "sector0=${sectorCounts3250[0]} sector45=${sectorCounts3250[1]} sector90=${sectorCounts3250[2]} sector135=${sectorCounts3250[3]} " +
                "sector180=${sectorCounts3250[4]} sector225=${sectorCounts3250[5]} sector270=${sectorCounts3250[6]} sector315=${sectorCounts3250[7]} " +
                "innerBySector=${innerBySector3250.joinToString(",")} outerBySector=${outerBySector3250.joinToString(",")} supportBySector=${supportBySector3250.joinToString(",")}"
        )
        val innerCount3250 = candidates3250.count { it.rawRole3250 == "INNER_RIM" }
        val outerCount3250 = candidates3250.count { it.rawRole3250 == "OUTER_RIM" }
        val frameOutsideCount3250 = candidates3250.count { it.rawRole3250 == "FRAME_OUTSIDE" }
        val supportRoleCount3250 = candidates3250.count { it.rawRole3250 == "SUPPORT_ONLY" }
        val rejectRoleCount3250 = candidates3250.count { it.role3250 == "REJECT" }
        Log.d(TAG, "POLY_ROLE_AUDIT3250[$eyeLabel3250] total=${candidates3250.size} inner=$innerCount3250 outer=$outerCount3250 frameOutside=$frameOutsideCount3250 supportOnly=$supportRoleCount3250 rejected=$rejectRoleCount3250")
        Log.d(
            TAG,
            "POST_SEED_ROLE_CLASSIFICATION_RAW3250[$eyeLabel3250] inputInsideWindow=${input3250.size} " +
                "inner=$innerCount3250 outer=$outerCount3250 support=$supportRoleCount3250 rejected=$rejectRoleCount3250"
        )
        val authority3250 = resolveInnerOuterAuthority3250(
            eyeLabel3250 = eyeLabel3250,
            candidates3250 = candidates3250,
            seedCenter3250 = center3250
        )
        val pairBoostIds3250 = emptySet<Int>()
        val poseCandidates3250 = candidates3250.filter { it.pose3250 && authority3250.confirmedInnerIds3250.contains(it.idx3250) }
        val supportCandidates3250 = candidates3250.filter { it.supportOnly3250 }
        Log.d(
            TAG,
            "POST_SEED_ROLE_CLASSIFICATION3250[$eyeLabel3250] rimStructural=${candidates3250.size} " +
                "innerConfirmed=${authority3250.confirmedInnerIds3250.size} " +
                "outerSupport=${authority3250.outerSupportAfter3250} suspect=${authority3250.suspiciousInnerIds3250.size} " +
                "rejected=$rejectRoleCount3250"
        )
        Log.d(
            TAG,
            "INNER_OUTER_ROLE_SANITY3250[$eyeLabel3250] innerConfirmed=${authority3250.confirmedInnerIds3250.size} " +
                "outerSupport=${authority3250.outerSupportAfter3250} innerRequiresPairOrInteriorSide=true outerPassedToArcFit=false"
        )
        Log.d(
            TAG,
            "INNER_OUTER_AUTHORITY3250[$eyeLabel3250] pairsCoherent=${authority3250.pairsCoherent3250} " +
                "authorityTransferred=${authority3250.authorityTransferred3250} outerDemoted=${authority3250.outerDemoted3250} " +
                "poseInnerAfter=${poseCandidates3250.size} outerSupportAfter=${authority3250.outerSupportAfter3250} " +
                "suspiciousInner=${authority3250.suspiciousInnerIds3250.size}"
        )
        Log.d(
            TAG,
            "POLY_SOURCE_STRUCT_AUDIT3250[$eyeLabel3250] totalPolys=${input3250.size} " +
                "poseTop=${poseCandidates3250.count { it.sector3250 == "TOP" }} poseBottom=${poseCandidates3250.count { it.sector3250 == "BOTTOM" }} " +
                "poseNasal=${poseCandidates3250.count { it.sector3250 == "NASAL" }} poseTemporal=${poseCandidates3250.count { it.sector3250 == "TEMPORAL" }} " +
                "poseCorner=${poseCandidates3250.count { it.sector3250 == "CORNER" }} supportOnly=${supportCandidates3250.size} rejected=${candidates3250.count { it.class3250 == "REJECT" }}"
        )

        val selectedPose3250 = ArrayList<StructuralCandidate3250>(maxPoseKeep3250)
        val selectedIds3250 = HashSet<Int>()
        fun takeSector3250(sectors3250: Set<Int>, limit3250: Int) {
            candidates3250.asSequence()
                .filter { it.pose3250 && authority3250.confirmedInnerIds3250.contains(it.idx3250) && sectors3250.contains(it.rSector3250) && !selectedIds3250.contains(it.idx3250) }
                .sortedWith(structuralCandidateComparator3250(pairBoostIds3250))
                .take((maxPoseKeep3250 - selectedPose3250.size).coerceAtMost(limit3250).coerceAtLeast(0))
                .forEach {
                    selectedPose3250 += it
                    selectedIds3250 += it.idx3250
                }
        }
        takeSector3250(setOf(0, 7), 5)
        takeSector3250(setOf(6, 5), 6)
        takeSector3250(setOf(1, 2), 4)
        takeSector3250(setOf(3, 4), 3)
        if (selectedPose3250.size < maxPoseKeep3250) {
            candidates3250.asSequence()
                .filter { it.pose3250 && authority3250.confirmedInnerIds3250.contains(it.idx3250) && !selectedIds3250.contains(it.idx3250) }
                .sortedWith(structuralCandidateComparator3250(pairBoostIds3250))
                .take(maxPoseKeep3250 - selectedPose3250.size)
                .forEach {
                    selectedPose3250 += it
                    selectedIds3250 += it.idx3250
                }
        }
        var fallbackReason3250 = "r_sector_inner_pose"
        if (selectedPose3250.isEmpty()) {
            fallbackReason3250 = "no_inner_r_sector_pose_outer_ignored"
        }
        val supportOnlySelected3250 = supportCandidates3250
            .filter { support3250 -> selectedPose3250.none { it.idx3250 == support3250.idx3250 } }
            .sortedWith(structuralCandidateComparator3250(pairBoostIds3250))
            .take((maxSupportKeep3250 - selectedPose3250.size).coerceAtLeast(0))
        val draw3250 = selectedPose3250.take(maxDrawKeep3250)
        candidates3250
            .filter { it.rawRole3250 == "INNER_RIM" }
            .sortedWith(
                compareBy<StructuralCandidate3250> { it.rSector3250 }
                    .thenBy { it.rStart3250 }
                    .thenByDescending { it.supportScore3250 }
            )
            .forEach { cand3250 ->
                val used3250 = selectedIds3250.contains(cand3250.idx3250)
                val rejectReason3250 = when {
                    used3250 -> "passed_to_arcfit"
                    authority3250.demotedPoseIds3250.contains(cand3250.idx3250) -> "coherent_pair_outer"
                    authority3250.suspiciousInnerIds3250.contains(cand3250.idx3250) -> "suspect_inner_no_coherent_pair"
                    cand3250.pose3250 -> "registrable_not_selected_budget_or_sector_cap"
                    else -> cand3250.reason3250
                }
                Log.d(
                    TAG,
                    "INNER_CANDIDATE_LEDGER3250[$eyeLabel3250] id=${cand3250.idx3250} " +
                        "sector=${cand3250.sector3250} rStart=${cand3250.rStart3250} rEnd=${cand3250.rEnd3250} " +
                        "arcLen=${fmt13250(cand3250.arcLengthPx3250)} spanX=${fmt13250(cand3250.spanX3250)} spanY=${fmt13250(cand3250.spanY3250)} " +
                        "radialMean=${fmt13250(cand3250.radialMean3250)} radialStd=${fmt13250(cand3250.radialStd3250)} " +
                        "innerScore=${fmt33250(cand3250.innerScore3250)} outerPenalty=${fmt33250(cand3250.outerPenalty3250)} " +
                        "corridorPenalty=${fmt33250(cand3250.corridorPenalty3250)} supportScore=${fmt33250(cand3250.supportScore3250)} " +
                        "usedForPose=$used3250 rejectReason=$rejectReason3250"
                )
            }
        Log.d(
            TAG,
            "INNER_CONSUMED_CONTRACT3250[$eyeLabel3250] structCandidates=${candidates3250.size} " +
                "innerCandidates=${candidates3250.count { it.rawRole3250 == "INNER_RIM" }} " +
                "registrableInner=${selectedPose3250.size} " +
                "outerRejected=${candidates3250.count { it.rawRole3250 == "OUTER_RIM" || it.rawRole3250 == "FRAME_OUTSIDE" }} " +
                "scanlineRejected=${candidates3250.count { it.reason3250 == "rejected_inner_scanline" }} " +
                "lowUltraOrphanRejected=0 passedToArcFit=${selectedPose3250.size}"
        )
        Log.d(
            TAG,
            "CAND_STRUCT_SELECT3250[$eyeLabel3250] input=${input3250.size} keptPose=${selectedPose3250.size} keptSupport=${supportOnlySelected3250.size} " +
                "byTop=${selectedPose3250.count { it.sector3250 == "TOP" }} byBottom=${selectedPose3250.count { it.sector3250 == "BOTTOM" }} " +
                "byNasal=${selectedPose3250.count { it.sector3250 == "NASAL" }} byTemporal=${selectedPose3250.count { it.sector3250 == "TEMPORAL" }} " +
                "byCorner=${selectedPose3250.count { it.sector3250 == "CORNER" }} reason=$fallbackReason3250"
        )
        Log.d(TAG, "CAND_LIMIT3250[$eyeLabel3250] input=${input3250.size} keptFit=${selectedPose3250.size} keptDraw=${draw3250.size}")
        val tramoAvgArcLen3250 = selectedPose3250
            .map { it.arcLengthPx3250 }
            .takeIf { it.isNotEmpty() }
            ?.average()
            ?.toFloat()
            ?: 0f
        val tramoAvgRadialStd3250 = selectedPose3250
            .map { it.radialStd3250 }
            .takeIf { it.isNotEmpty() }
            ?.average()
            ?.toFloat()
            ?: 0f
        Log.d(
            TAG,
            "TRAMO_CONTRACT3250[$eyeLabel3250] poseSegments=${selectedPose3250.size} " +
                "withR=${selectedPose3250.count { it.rStart3250 >= 0 && it.rEnd3250 >= 0 }} " +
                "inner=${selectedPose3250.count { it.role3250 == "INNER_RIM" }} " +
                "bottom=${selectedPose3250.count { it.sector3250 == "BOTTOM" }} " +
                "top=${selectedPose3250.count { it.sector3250 == "TOP" }} " +
                "nasal=${selectedPose3250.count { it.sector3250 == "NASAL" }} " +
                "temporal=${selectedPose3250.count { it.sector3250 == "TEMPORAL" }} " +
                "avgArcLen=${fmt13250(tramoAvgArcLen3250)} avgRadialStd=${fmt13250(tramoAvgRadialStd3250)} " +
                "syntheticSuspect=0"
        )
        selectedPose3250.take(8).forEachIndexed { rank3250, cand3250 ->
            Log.d(TAG, "CAND_LIMIT3250_TOP[$eyeLabel3250] rank=${rank3250 + 1} class=${cand3250.class3250} sector=${cand3250.sector3250} rSector=${cand3250.rSector3250} role=${cand3250.role3250} arc=${fmt13250(cand3250.arcLengthPx3250)} spanX=${fmt13250(cand3250.spanX3250)} spanY=${fmt13250(cand3250.spanY3250)} innerScore=${fmt33250(cand3250.innerScore3250)} outerPenalty=${fmt33250(cand3250.outerPenalty3250)} corridorPenalty=${fmt33250(cand3250.corridorPenalty3250)} continuity=${fmt33250(cand3250.continuity3250)} gap=${fmt33250(cand3250.gapScore3250)} scoreFinal=${fmt33250(cand3250.supportScore3250)} reason=${cand3250.reason3250}")
        }
        selectedPose3250.forEachIndexed { rank3250, cand3250 ->
            Log.d(TAG, "POLY_ARC_POSE_SOURCE3250[$eyeLabel3250] candidateId=$rank3250 class=${cand3250.class3250} arcLen=${fmt13250(cand3250.arcLengthPx3250)} spanX=${fmt13250(cand3250.spanX3250)} spanY=${fmt13250(cand3250.spanY3250)} sector=${cand3250.sector3250} rSector=${cand3250.rSector3250} role=${cand3250.role3250} innerScore=${fmt33250(cand3250.innerScore3250)} outerPenalty=${fmt33250(cand3250.outerPenalty3250)} corridorPenalty=${fmt33250(cand3250.corridorPenalty3250)} supportScore=${fmt33250(cand3250.supportScore3250)} usedForPose=true")
        }
        return CandidateLimit3250(
            fitPolys3250 = selectedPose3250.map { it.poly3250 },
            drawPolys3250 = draw3250.map { it.poly3250 },
            posePolys3250 = selectedPose3250.map { it.poly3250 },
            supportPolys3250 = supportOnlySelected3250.map { it.poly3250 },
            innerAuditPolys3250 = candidates3250
                .filter { authority3250.confirmedInnerIds3250.contains(it.idx3250) }
                .map { it.poly3250 },
            innerAuditCandidates3250 = candidates3250
                .filter { authority3250.confirmedInnerIds3250.contains(it.idx3250) },
            poseCandidates3250 = selectedPose3250,
            supportCandidates3250 = supportOnlySelected3250
        )
    }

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
        var angle3250 = Math.toDegrees(kotlin.math.atan2(yCanon3250.toDouble(), xCanon3250.toDouble())).toFloat()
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

    @Deprecated("UNUSED_SAFE_TO_DELETE: no active call sites after fit/prefit refactor.")
    private fun nearestFilPoint3250(p3250: PointF, filPts3250: List<PointF>): PointF? {
        var best3250: PointF? = null
        var bestD23250 = Float.POSITIVE_INFINITY
        for (f3250 in filPts3250) {
            val dx3250 = p3250.x - f3250.x
            val dy3250 = p3250.y - f3250.y
            val d23250 = dx3250 * dx3250 + dy3250 * dy3250
            if (d23250 < bestD23250) {
                bestD23250 = d23250
                best3250 = f3250
            }
        }
        return best3250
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
            steps3250 += kotlin.math.hypot(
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

    private fun logCandidateGeomAudit3250(
        eyeLabel3250: String,
        polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        seedPts3250: List<PointF>
    ) {
        val seedBox3250 = bboxOf3250(seedPts3250)
        if (seedBox3250 == null) {
            Log.d(TAG, "CAND_GEOM_AUDIT3250[$eyeLabel3250] keptFit=${polys3250.size} inSeedBand=0 outSeedBand=${polys3250.size} aboveTop=0 belowBottom=0 farFromFil=0")
            return
        }
        val expanded3250 = expandRectF3250(
            seedBox3250,
            seedBox3250.width() * 0.35f,
            seedBox3250.height() * 0.35f
        )
        val farThreshold3250 = max(seedBox3250.width(), seedBox3250.height()) * 0.35f
        var inSeedBand3250 = 0
        var outSeedBand3250 = 0
        var aboveTop3250 = 0
        var belowBottom3250 = 0
        var farFromFil3250 = 0
        for (poly3250 in polys3250) {
            val box3250 = bboxOf3250(poly3250.pointsLocal) ?: continue
            if (rectsIntersect3250(box3250, expanded3250)) inSeedBand3250++ else outSeedBand3250++
            if (box3250.bottom < seedBox3250.top) aboveTop3250++
            if (box3250.top > seedBox3250.bottom) belowBottom3250++
            val filDist3250 = medianFloat3250(distancesToFil3250(poly3250.pointsLocal, seedPts3250))
            if (filDist3250 > farThreshold3250) farFromFil3250++
        }
        Log.d(
            TAG,
            "CAND_GEOM_AUDIT3250[$eyeLabel3250] keptFit=${polys3250.size} inSeedBand=$inSeedBand3250 outSeedBand=$outSeedBand3250 aboveTop=$aboveTop3250 belowBottom=$belowBottom3250 farFromFil=$farFromFil3250"
        )
    }

    private fun logSeedAnchorAudit3250(
        eyeLabel3250: String,
        roiRect3250: android.graphics.Rect,
        pupilLocal3250: PointF,
        seedPts3250: List<PointF>,
        filGeomPts3250: List<PointF>,
        candidatePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>
    ) {
        val seedBox3250 = bboxOf3250(seedPts3250)
        val filGeomBox3250 = bboxOf3250(filGeomPts3250)
        val candidatePts3250 = candidatePolys3250.flatMap { it.pointsLocal }
        val candidateBox3250 = bboxOf3250(candidatePts3250)
        val seedCenter3250 = rectCenter3250(seedBox3250)
        val candidateCenter3250 = rectCenter3250(candidateBox3250)
        val candidateMedianCenter3250 = medianPoint3250(candidatePts3250)
        val deltaSeedToCandidates3250 = deltaPoint3250(seedCenter3250, candidateMedianCenter3250)
        val deltaPupilToSeedCenter3250 = deltaPoint3250(pupilLocal3250, seedCenter3250)
        Log.d(
            TAG,
            "SEED_ANCHOR_AUDIT3250[$eyeLabel3250] " +
                "roi=(${roiRect3250.left},${roiRect3250.top} ${roiRect3250.width()}x${roiRect3250.height()}) " +
                "pupilLocal=${formatPointF3250(pupilLocal3250)} " +
                "seedBox=${formatRectF3250(seedBox3250)} " +
                "seedCenter=${formatPointF3250(seedCenter3250)} " +
                "filGeomBox=${formatRectF3250(filGeomBox3250)} " +
                "candidateBox=${formatRectF3250(candidateBox3250)} " +
                "candidateCenter=${formatPointF3250(candidateCenter3250)} " +
                "candidateMedianCenter=${formatPointF3250(candidateMedianCenter3250)} " +
                "deltaSeedToCandidates=${formatPointF3250(deltaSeedToCandidates3250)} " +
                "deltaPupilToSeedCenter=${formatPointF3250(deltaPupilToSeedCenter3250)}"
        )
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
            steps3250 += kotlin.math.hypot(dx, dy)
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
            sum3250 += kotlin.math.hypot(dx, dy)
        }
        return sum3250
    }

    @Deprecated("UNUSED_SAFE_TO_DELETE: no active call sites after fit/prefit refactor.")
    private fun nearestFilDistanceApprox3250(x3250: Float, y3250: Float, filPts3250: List<PointF>): Float {
        if (filPts3250.isEmpty()) return Float.POSITIVE_INFINITY
        var best3250 = Float.POSITIVE_INFINITY
        val step3250 = max(1, filPts3250.size / 220)
        var i3250 = 0
        while (i3250 < filPts3250.size) {
            val p3250 = filPts3250[i3250]
            val d3250 = kotlin.math.hypot(x3250 - p3250.x, y3250 - p3250.y)
            if (d3250 < best3250) best3250 = d3250
            i3250 += step3250
        }
        return best3250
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

    private fun dumpArcFilPolylineSource3250(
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
            Log.d(TAG, "ARCFIL_POLYLINE_SOURCE_SKIP3250[$eyeLabel3250] reason=invalid_input")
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
                "NOEYE_VETO_OVERLAY3250[$eyeLabel3250] name=$name3250 vetoNZ=$vetoNz3250 " +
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
            Log.d(TAG, "AGUJERO_ENCASTRE_SKIP3250[$eyeLabel3250] reason=invalid_gray_roi name=$name3250")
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

        EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(context = ctx, bitmap = bmp3250, name = name3250)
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
            Log.d(TAG, "FIL_SEED_ON_EDGE_SKIP3250[$eyeLabel3250] reason=invalid_input name=$name3250")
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

    private fun dumpArcFilGrayFit3250(
        ctx: Context,
        grayRoiU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        roiRectGlobal3250: android.graphics.Rect,
        candidatePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        seedPts3250: List<PointF>,
        fitPts3250: List<PointF>,
        pupilLocal3250: PointF?,
        eyeLabel3250: String,
        name3250: String
    ) {
        if (grayRoiU83250.size < roiW3250 * roiH3250 || roiW3250 <= 0 || roiH3250 <= 0) {
            Log.d(TAG, "ARCFIL_GRAY_FIT_SKIP3250[$eyeLabel3250] reason=invalid_gray_roi")
            return
        }
        val fitAudit3250 = auditPointsToRoiLocal3250(
            pts3250 = fitPts3250,
            roiRectGlobal3250 = roiRectGlobal3250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250
        )
        Log.d(
            TAG,
            "ARCFIL_FITPTS_AUDIT3250[$eyeLabel3250] rawN=${fitAudit3250.rawN3250} " +
                "fitLocalN=${fitAudit3250.fitLocalN3250} fitGlobalN=${fitAudit3250.fitGlobalN3250} " +
                "chosen=${fitAudit3250.chosen3250}"
        )
        val fitPtsLocal3250 = fitAudit3250.pointsLocal3250
        val fitBox3250 = bboxOf3250(fitPtsLocal3250)
        Log.d(
            TAG,
            "ARCFIL_BOX3250[$eyeLabel3250] roi=(${roiRectGlobal3250.left},${roiRectGlobal3250.top} ${roiRectGlobal3250.width()}x${roiRectGlobal3250.height()}) " +
                "fitBox=${formatRectF3250(fitBox3250)} fitPts=${fitPtsLocal3250.size}"
        )
        val candidatePolysLocal3250 = candidatePolys3250.mapNotNull { poly3250 ->
            val localPts3250 = normalizePointsToRoiLocal3250(
                pts3250 = poly3250.pointsLocal,
                roiRectGlobal3250 = roiRectGlobal3250,
                roiW3250 = roiW3250,
                roiH3250 = roiH3250
            )
            localPts3250.takeIf { it.size >= 2 }
        }
        val seedPtsLocal3250 = normalizePointsToRoiLocal3250(
            pts3250 = seedPts3250,
            roiRectGlobal3250 = roiRectGlobal3250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250
        )
        val seedBox3250 = bboxOf3250(seedPtsLocal3250)
        val seedCenter3250 = rectCenter3250(seedBox3250)
        val candidateMedianCenter3250 = medianPoint3250(candidatePolysLocal3250.flatten())
        if (fitPtsLocal3250.size < 2 || fitBox3250 == null) {
            if (candidatePolysLocal3250.isEmpty()) {
                Log.d(TAG, "ARCFIL_GRAY_FIT_SKIP3250[$eyeLabel3250] reason=no_fit_or_candidates_drawable")
                return
            }
            Log.w(TAG, "ARCFIL_GRAY_FIT_FALLBACK3250[$eyeLabel3250] reason=no_fit_drawable drawing=candidates_only")
        }
        if (candidatePolysLocal3250.isEmpty() && fitPtsLocal3250.size < 2) {
            Log.d(TAG, "ARCFIL_GRAY_FIT_SKIP3250[$eyeLabel3250] reason=no_drawable_points")
            return
        }
        val bmp = Bitmap.createBitmap(roiW3250, roiH3250, Bitmap.Config.ARGB_8888)
        val px = IntArray(roiW3250 * roiH3250)
        for (i in px.indices) {
            val g = grayRoiU83250[i].toInt() and 0xFF
            px[i] = Color.argb(255, g, g, g)
        }
        bmp.setPixels(px, 0, roiW3250, 0, 0, roiW3250, roiH3250)
        val c = Canvas(bmp)
        val pCandidate = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.YELLOW; style = Paint.Style.STROKE; strokeWidth = 3.5f }
        val pFit = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.RED; style = Paint.Style.STROKE; strokeWidth = 2f }
        val pBox = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLUE; style = Paint.Style.STROKE; strokeWidth = 2f }
        val pSeed = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.CYAN; style = Paint.Style.STROKE; strokeWidth = 2f }
        val pSeedCenter = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.CYAN; style = Paint.Style.FILL }
        val pCandidateCenter = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.MAGENTA; style = Paint.Style.FILL }
        val pCandidateLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.MAGENTA; style = Paint.Style.STROKE; strokeWidth = 2f }
        val pPupil = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }

        candidatePolysLocal3250.forEach { drawPolylineLocal3250(c, it, pCandidate) }
        seedBox3250?.let { c.drawRect(it, pSeed) }
        seedCenter3250?.let { c.drawCircle(it.x, it.y, 4f, pSeedCenter) }
        candidateMedianCenter3250?.let { candidateCenter3250 ->
            c.drawCircle(candidateCenter3250.x, candidateCenter3250.y, 4f, pCandidateCenter)
            seedCenter3250?.let { seedCenter ->
                c.drawLine(seedCenter.x, seedCenter.y, candidateCenter3250.x, candidateCenter3250.y, pCandidateLine)
            }
        }
        if (fitPtsLocal3250.size >= 2 && fitBox3250 != null) {
            drawPolylineLocal3250(c, fitPtsLocal3250, pFit)
            c.drawRect(fitBox3250, pBox)
        }
        pupilLocal3250
            ?.let { normalizePointToRoiLocal3250(it, roiRectGlobal3250, roiW3250, roiH3250) }
            ?.let { c.drawCircle(it.x, it.y, 3.5f, pPupil) }
        EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(context = ctx, bitmap = bmp, name = name3250)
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

    private fun bboxOf3250(pts3250: List<PointF>): RectF? {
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
