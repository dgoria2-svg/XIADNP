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
import com.dg.precaldnp.facepipeline.metrics.DnpMetricsBuilder3250
import com.dg.precaldnp.facepipeline.seed.GlobalFilRegistration3250
import com.dg.precaldnp.facepipeline.seed.IrisRadialHole3250
import com.dg.precaldnp.facepipeline.seed.RadialMultiGeometryAudit3250
import com.dg.precaldnp.facepipeline.seed.RadialMultiGeometryRenderer3250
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
import com.dg.precaldnp.model.EyePresence3250
import com.dg.precaldnp.model.MeasurementResult
import com.dg.precaldnp.vision.BurstFusedEvidence3250
import com.dg.precaldnp.vision.DnpRgbHvScoreIdentifier3250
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
    private const val DEBUG_SAVE_PIPELINE_DRAWINGS_3250 = false
    private const val DEBUG_COLLECT_BURST_FUSED_EVIDENCE_3250 = false

    // Experimento DNP aislado: el EdgeMap oficial permanece intacto para Precal.
    // Sólo cambia la fuente de polilíneas dentro de DnpFacePipeline3250.
    private const val USE_DNP_V2_RIM_EXPERIMENT_3250 = true
    private const val DEBUG_DNP_V2_RIM_EXPERIMENT_3250 = false
    // Camino oficial sin comparaciones de auditoria AUTH11/AUTH13/MIX.
    private const val DEBUG_DNP_V2_SIX_IMAGES_3250 = false
    // Costly, diagnostic-only multi-rank radial shadow selector: OFF by default.
    private const val DEBUG_MULTIHIT_DENSE_RUN_SHADOW_3250 = false
    // Auditoria de ramales: NO afecta el radial, la pose activa ni las polis oficiales.
    private const val DEBUG_SHAVER_AUDIT_3250 = false
    // Pose Z03: no exportar mosaicos anteriores. Sus algoritmos siguen
    // disponibles pero no se ejecutan ni guardan como auditoria.
    // No gallery debug drawings in legacy paths while auditing one WorkMatch Y image.
    private const val DEBUG_PRECAL_GUIDED_IMAGE_3250 = false
    private const val DEBUG_MULTIHIT_GEOMETRY_3250 = false

    // Geometría temporal de referencia: conserva el ancho por ojo de la lógica
    // legacy, pero acerca la altura del ROI al gray de referencia (~306 px
    // para expH~191 px). No reescala imagen: sólo define el recorte.
    private const val ROI_REFERENCE_HEIGHT_SCALE_3250 = 1.13f
    // Shared FACE crop, applied once before producing any ROI-local evidence.
    private const val ROI_GENERAL_WIDTH_SCALE_3250 = 0.90f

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



    fun interface StageCb3250 {
        fun onStage(@StringRes resId: Int)
    }

    data class MeasureOut3250(
        val originalUriStr: String,
        val dbgPath3250: String?,
        val metrics: DnpMetrics3250,
        val finalAnnotatedUriStr3250: String? = null,
        // Sesión local editable con límites y el recorte de la composición oficial.
        val manualBoxSnapshotPath3250: String? = null,
        val metricZFactor3250: Double = 1.0,
        val depthReadout3250: com.dg.precaldnp.vision.PrecalDepthReadout3250.Result3250 =
            com.dg.precaldnp.vision.PrecalDepthReadout3250.Result3250(),
        val zResearchCapture3250: String = "",
        val zResearchMetrics3250: String = ""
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
        val earPolysFineGlobal3250: List<List<PointF>> = emptyList(),
        // Diametros del iris entregados por MediaPipe en pixeles de still.
        // Nunca se utilizan como medida fisica definitiva sin validacion.
        val leftIrisDiameterPx3250: Float? = null,
        val rightIrisDiameterPx3250: Float? = null,
        val faceDepthAudit3250: com.dg.precaldnp.vision.FaceDepthAudit3250? = null,
        val cheekPromptPointsGlobal3250: List<PointF> = emptyList(),
        val irisMean5PointsGlobal3250: List<PointF> = emptyList(),
        val irisCentralPointsGlobal3250: List<PointF> = emptyList(),
        val irisCentralIndices3250: List<Int> = emptyList()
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
        // FIL del demolens compensado por Z: autoridad unica para TODO Face.
        // El FIL original es exclusivo de exportacion radial OMA y auditoria.
        filPhotoCorrectedOdMm3250: FilContourBuilder3250.ContourMm3250? = null,
        precalFrontalPrior3250: com.dg.precaldnp.model.PrecalFrontalPrior3250? = null,
        fullPhotoFrame3250: com.dg.precaldnp.vision.FullPhotoScale3250.Frame3250? = null,
        orderId3250: String,
        irisEngine: IrisDnpLandmarker3250?,
        pupilEngine: PupilFrameEngine3250,
        saveRingRoiDebug: Boolean = false,
        stage: StageCb3250? = null
    ): MeasureOut3250 {

        val stillBmp = loadBitmapOriented(ctx, savedUri)
            ?: return recoverableMeasureOut3250(
                savedUri = savedUri,
                reason3250 = "No se pudo leer la foto."
            )

        // Contrato fail-closed: una captura Face nunca debe recurrir al FIL plano.
        val faceFilOdMm3250 = filPhotoCorrectedOdMm3250?.takeIf { contour3250 ->
            contour3250.ptsMm.size >= 16 &&
                contour3250.ptsMm.size == filOdMm.ptsMm.size &&
                contour3250.hboxFromPts.isFinite() && contour3250.hboxFromPts > 0.0 &&
                contour3250.vboxFromPts.isFinite() && contour3250.vboxFromPts > 0.0 &&
                contour3250.ptsMm.all { it.x.isFinite() && it.y.isFinite() }
        } ?: run {
            Log.e(TAG, "FACE_FIL_Z_AUTHORITY3250 valid=false reason=missing_or_invalid_z_compensated_fil fallback=false")
            return recoverableMeasureOut3250(
                savedUri = savedUri,
                reason3250 = "FIL del demolens sin compensacion Z valida. Repetir Precal."
            )
        }
        Log.i(TAG, "FACE_FIL_Z_AUTHORITY3250 valid=true source=PRECAL_FINAL_FIL " +
            "flatH=${filOdMm.hboxFromPts} flatV=${filOdMm.vboxFromPts} " +
            "faceFlatH=${faceFilOdMm3250.hboxFromPts} " +
            "faceFlatV=${faceFilOdMm3250.vboxFromPts} fallback=false")
        // Stage timing logs are retained; no unused legacy timing map.
        Log.d(
            "SHOT_HINT_3250",
            "still=${stillBmp.width}x${stillBmp.height} " +
                    "workEye=${sp.workEye3250} " +
                    "rightBox=${sp.rightBoxPreview} realR=${sp.rightBoxReal3250} " +
                    "leftBox=${sp.leftBoxPreview} realL=${sp.leftBoxReal3250}"
        )

        // These four old angular/format scans only served legacy diagnostics.
        // The active WorkMatch path already validates the 800 optical vertices.
// 1) Landmarks primero
        val iris = traceStage3250("estimate_iris_landmarks") {
            estimateIrisPack3250(stillBmp, irisEngine)
        }

        // Single Face pipeline: no V7/V8/V9/V10 execution branch.
        // Fail-closed WorkMatch remains the sole metric, BOX and Results path.
        Log.i(TAG, "FACE_ACTIVE_PATH3250 source=WORKMASK_RGB_PRECAL tiny=false legacyProjection=false radial=false comparisons=false")
        try {
            val activeBoxes3250 = resolveBoxesStill3250(stillBmp, sp)
            val activePupils3250 = resolvePupilsAndMidline3250(
                stillBmp = stillBmp, iris = iris, boxes = activeBoxes3250,
                pupilEngine = pupilEngine, isMirrored3250 = sp.isMirrored3250,
                eyePresence3250 = sp.eyePresence3250
            )
            val activePrior3250 = requireNotNull(precalFrontalPrior3250) {
                "Falta la mascara observada de Precal. Repetir Precal."
            }
            val fullPhoto3250=FullPhotoComparisonInput3250.build3250(
                activePrior3250,fullPhotoFrame3250,stillBmp.width,stillBmp.height,iris,activePupils3250)
            val activeSearchRoi3250 = PupilSearchRoi3250.build3250(
                stillBmp.width, stillBmp.height,
                activePupils3250.pupilOdForRoi.x, activePupils3250.pupilOdForRoi.y,
                activePupils3250.pupilOiForRoi.x, activePupils3250.pupilOiForRoi.y
            )
            Log.i(TAG, "WORKMATCH_ROI_INPUT3250 source=${activeSearchRoi3250.scaleSource3250} layout=$activeSearchRoi3250 " +
                "scaleSource=PUPIL_SPAN_DIV_65_GUESS widthMm=180 heightMm=80 fallback=false " +
                "aboveFraction=0.35 belowFraction=0.65 filDimensionsUsed=false additionalWidthScale=1.0 " +
                "searchSeeds=${if(activePupils3250.hadBothReal) "REAL_PUPILS" else "MONOCULAR_MIRRORED_SEARCH_ONLY"} " +
                "imageResized=false comparisonCropCount=1")
            val result3250 = WorkMaskPrecalMatch3250.run3250(
                ctx, stillBmp, activePupils3250, iris, activePrior3250, faceFilOdMm3250,
                filOdMm,activeSearchRoi3250,fullPhoto3250
            )
            return MeasureOut3250(
                originalUriStr = savedUri.toString(), dbgPath3250 = null,
                metrics = result3250.metrics3250,
                finalAnnotatedUriStr3250 = result3250.annotated3250,
                manualBoxSnapshotPath3250 = result3250.manualSnapshot3250,
                depthReadout3250 = com.dg.precaldnp.vision.PrecalDepthReadout3250.Result3250(
                    vertexCalculatedOdMm3250 = result3250.vertexCalculatedOdMm3250,
                    vertexCalculatedOiMm3250 = result3250.vertexCalculatedOiMm3250,
                    vertexCalculationSource3250 = if(result3250.vertexCalculatedOdMm3250.isFinite() ||
                        result3250.vertexCalculatedOiMm3250.isFinite())WorkMaskVertexEstimate3250.SOURCE3250 else "UNAVAILABLE"
                ),
                metricZFactor3250 = 1.0,
                zResearchMetrics3250 = "WORKMATCH accepted=${result3250.accepted3250} reason=${result3250.reason3250}"
            )
        } catch (t3250: Throwable) {
            Log.e("WORKMATCH3250", "phase=ERROR reason=${t3250.message} fallback=false", t3250)
            return recoverableMeasureOut3250(savedUri = savedUri,
                reason3250 = "WORKMATCH: ${t3250.message ?: t3250.javaClass.simpleName}")
        } finally {
            stageTimingsLocal3250.set(null)
            stillBmp.recycle()
        }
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




    /**
     * Rescate TOP por geometria de polilinea, independiente del FIL y de px/mm.
     *
     * La longitud no es el perimetro completo ni la bounding box: buscamos un
     * recorrido CONSECUTIVO por el contour (CHAIN_APPROX_NONE), por encima de la
     * pupila, de >=100 px. La tangente se mide por cuerdas cada ~10 px para
     * tolerar el serrucho de pixel; un giro local brusco reinicia el tramo.
     * El avance horizontal >=70 px y la razon arco/avance limitan bucles.
     * No constituye prueba de aro: solo protege del veto SOFT de ceja.
     */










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
                earPolysFineGlobal3250 = irisRaw.earPolysFineGlobal3250,
                leftIrisDiameterPx3250 = irisRaw.leftIrisDiameterPx3250,
                rightIrisDiameterPx3250 = irisRaw.rightIrisDiameterPx3250,
                faceDepthAudit3250 = irisRaw.faceDepthAudit3250,
                cheekPromptPointsGlobal3250 = irisRaw.cheekPromptPointsGlobal3250,
                irisMean5PointsGlobal3250 = irisRaw.irisMean5PointsGlobal3250,
                irisCentralPointsGlobal3250 = irisRaw.irisCentralPointsGlobal3250,
                irisCentralIndices3250 = irisRaw.irisCentralIndices3250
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

        // Contrato: el ROI de un ojo ausente puede SER ESTIMADO
        // solamente para geometria de captura. Nunca declara pupila real.
        // Si hay al menos un ROI, espejamos su rectangulo de PREVIEW.
        val boxOiRaw3250 = sp.leftBoxPreview ?: sp.leftPupilRoiPreview
        val boxOdRaw3250 = sp.rightBoxPreview ?: sp.rightPupilRoiPreview
        if (boxOiRaw3250 == null && boxOdRaw3250 == null) {
            error("BOX_CONTRACT_FAIL3250 no eye ROI supplied")
        }
        val midXPreview3250 = sp.midlineXPreview3250
            ?.takeIf { it.isFinite() && it in 0f..sp.previewWidth.toFloat() }
            ?: sp.previewWidth * 0.5f
        fun mirrorPreviewRoi3250(r3250: RectF): RectF {
            val mirrored3250 = RectF(
                2f * midXPreview3250 - r3250.right,
                r3250.top,
                2f * midXPreview3250 - r3250.left,
                r3250.bottom
            )
            val w3250 = sp.previewWidth.toFloat()
            val h3250 = sp.previewHeight.toFloat()
            return RectF(
                mirrored3250.left.coerceIn(0f, w3250),
                mirrored3250.top.coerceIn(0f, h3250),
                mirrored3250.right.coerceIn(0f, w3250),
                mirrored3250.bottom.coerceIn(0f, h3250)
            )
        }
        val boxOiPreviewNN = boxOiRaw3250
            ?: mirrorPreviewRoi3250(requireNotNull(boxOdRaw3250))
        val boxOdPreviewNN = boxOdRaw3250
            ?: mirrorPreviewRoi3250(requireNotNull(boxOiRaw3250))
        if (boxOiRaw3250 == null || boxOdRaw3250 == null) {
            Log.w(TAG, "MONO_BOX_ROI3250 " +
                "missing=${if (boxOiRaw3250 == null) "OI" else "OD"} " +
                "source=MIRRORED_PREVIEW_ROI_ONLY " +
                "midXPreview=$midXPreview3250 pupilValidity=UNCHANGED")
        }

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
        isMirrored3250: Boolean,
        eyePresence3250: EyePresence3250
    ): PupilsMidPack3250 {

        val w = stillBmp.width
        val hF = stillBmp.height.toFloat()

        // 1) Pupilas oficiales: LANDMARKS si existen, si no cascade
        val leftIrisUsable3250 =
            iris.pLeft?.let { it.x.isFinite() && it.y.isFinite() } == true &&
                iris.leftIrisDiameterPx3250?.let { it.isFinite() && it > 20f } == true
        val rightIrisUsable3250 =
            iris.pRight?.let { it.x.isFinite() && it.y.isFinite() } == true &&
                iris.rightIrisDiameterPx3250?.let { it.isFinite() && it > 20f } == true
        val automaticPick3250: PupilPick =
            if (iris.ok && leftIrisUsable3250 && rightIrisUsable3250) {
                val (od0, oi0) = assignIrisToBoxes(
                    iris.pLeft!!,
                    iris.pRight!!,
                    boxes.boxOdF,
                    boxes.boxOiF
                )
                PupilPick(
                    od = od0, oi = oi0,
                    odDetected3250 = true, oiDetected3250 = true,
                    src = "iris"
                )
            } else if (iris.ok && (leftIrisUsable3250 || rightIrisUsable3250)) {
                // Una pupila real y otra AUSENTE: el ROI contrario puede usar
                // un centro de caja como semilla, pero NUNCA como DNP real.
                val real3250 = if (leftIrisUsable3250) iris.pLeft!! else iris.pRight!!
                val inOd3250 = boxes.boxOdF.contains(real3250.x, real3250.y)
                val inOi3250 = boxes.boxOiF.contains(real3250.x, real3250.y)
                val belongsOd3250 = when {
                    inOd3250 && !inOi3250 -> true
                    inOi3250 && !inOd3250 -> false
                    else -> {
                        val dxOd3250 = real3250.x - boxes.boxOdF.centerX()
                        val dyOd3250 = real3250.y - boxes.boxOdF.centerY()
                        val dxOi3250 = real3250.x - boxes.boxOiF.centerX()
                        val dyOi3250 = real3250.y - boxes.boxOiF.centerY()
                        dxOd3250 * dxOd3250 + dyOd3250 * dyOd3250 <=
                            dxOi3250 * dxOi3250 + dyOi3250 * dyOi3250
                    }
                }
                Log.d(TAG, "IRIS_MONOCULAR_PUPIL3250 " +
                    "real=${if (belongsOd3250) "OD" else "OI"} " +
                    "leftUsable=$leftIrisUsable3250 rightUsable=$rightIrisUsable3250 " +
                    "missingPupil=NOT_FOR_METRICS")
                PupilPick(
                    od = if (belongsOd3250) real3250
                        else PointF(boxes.boxOdF.centerX(), boxes.boxOdF.centerY()),
                    oi = if (!belongsOd3250) real3250
                        else PointF(boxes.boxOiF.centerX(), boxes.boxOiF.centerY()),
                    odDetected3250 = belongsOd3250,
                    oiDetected3250 = !belongsOd3250,
                    src = "iris_mono"
                )
            } else {
                detectPupilsAssignOdOi(stillBmp, boxes.boxOdF, boxes.boxOiF, pupilEngine)
            }

        // La seleccion clinica del paciente tiene prioridad sobre inferencias
        // de MediaPipe. Un ojo ausente nunca es pupila oficial, aunque exista
        // su BOX de armazon o MediaPipe prediga un centro.
        val pupilPick = when (eyePresence3250) {
            EyePresence3250.BOTH -> automaticPick3250
            EyePresence3250.OD_ONLY -> automaticPick3250.copy(
                oi = PointF(boxes.boxOiF.centerX(), boxes.boxOiF.centerY()),
                oiDetected3250 = false,
                src = "mono_od_user_${automaticPick3250.src}"
            )
            EyePresence3250.OI_ONLY -> automaticPick3250.copy(
                od = PointF(boxes.boxOdF.centerX(), boxes.boxOdF.centerY()),
                odDetected3250 = false,
                src = "mono_oi_user_${automaticPick3250.src}"
            )
        }
        Log.d(TAG, "EYE_PRESENCE_VALIDATION3250 mode=$eyePresence3250 " +
            "autoOD=${automaticPick3250.odDetected3250} autoOI=${automaticPick3250.oiDetected3250} " +
            "metricOD=${pupilPick.odDetected3250} metricOI=${pupilPick.oiDetected3250}")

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
        val (pupilOdForRoi,pupilOiForRoi)=com.dg.precaldnp.vision.PrecalSearchReferences3250.roiSeeds3250(
            odOkReal,oiOkReal,pupilOdDet,pupilOiDet,midXOfficial,bridgeRowY,
            PointF(boxes.boxOdF.centerX(),boxes.boxOdF.centerY()),
            PointF(boxes.boxOiF.centerX(),boxes.boxOiF.centerY()))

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
        // Perfil visual cerrado para este experimento.
        // Exportar exclusivamente la comparación V8/V10; mantener apagados
        // todos los dumps antiguos para no penalizar CPU, disco ni memoria.
        val allowed3250 = namePrefix.startsWith("V8_POLYS_V10_AUDIT_")
        if (!allowed3250) return null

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
        arcFitUsedSamples: Int = 0,
        metricZFactor3250: Double = 1.0,
        depthReadout3250: com.dg.precaldnp.vision.PrecalDepthReadout3250.Result3250 =
            com.dg.precaldnp.vision.PrecalDepthReadout3250.Result3250(),
        zResearchCapture3250: String = "",
        zResearchMetrics3250: String = ""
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
            puenteRawMm3250 = dd(m.bridgeRawMm3250),
            bridgeSource3250 = m.bridgeSource3250,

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
            metricReasonOi3250 = m.metricReasonOi3250,
            metricZFactor3250 = metricZFactor3250,
            relativeDepthZ3250 = depthReadout3250.relativeDelta3250,
            irisBridgeEstimatedMm3250 = depthReadout3250.irisBridgeEstimatedMm3250,
            vertexDistanceMm3250 = depthReadout3250.vertexDistanceMm3250,
            vertexCalculatedOdMm3250 = depthReadout3250.vertexCalculatedOdMm3250,
            vertexCalculatedOiMm3250 = depthReadout3250.vertexCalculatedOiMm3250,
            vertexCalculationSource3250 = depthReadout3250.vertexCalculationSource3250,
            zResearchCapture3250 = zResearchCapture3250,
            zResearchMetrics3250 = zResearchMetrics3250
        )
    }

    private fun recoverableMeasureOut3250(
        savedUri: Uri,
        dbgPath3250: String? = null,
        finalAnnotatedUriStr3250: String? = savedUri.toString(),
        reason3250: String,
        zResearchCapture3250: String = "",
        zCaptureId3250: String = "UNAVAILABLE_BEFORE_LANDMARKS"
    ): MeasureOut3250 {
        val abort3250="phase=CAPTURE_ABORTED capture=$zCaptureId3250 uri=$savedUri reason=$reason3250 metricsAvailable=false"
        Log.w(ZResearchLogger3250.TAG3250,abort3250)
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
            finalAnnotatedUriStr3250 = finalAnnotatedUriStr3250,
            zResearchCapture3250 = zResearchCapture3250,
            zResearchMetrics3250 = abort3250
        )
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
        val softVetoU83250: ByteArray?,
        val browRawMaskU83250: ByteArray? = null,
        // Exclusivamente ojo + iris, para excluir su evidencia antes de findContours.
        // Nariz y otros vetos mantienen sus etapas existentes.
        val eyeIrisHardForPolysU83250: ByteArray? = null
    )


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




