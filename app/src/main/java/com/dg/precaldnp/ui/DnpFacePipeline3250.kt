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
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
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
    private const val MAX_ARCFIL_CANDIDATES_3250 = 24
    private const val MAX_ARCFIL_SUPPORT_CANDIDATES_3250 = 80
    private const val MAX_ARCFIL_DRAW_CANDIDATES_3250 = 40
    private const val MAX_ARCFIL_SCORE_SUPPORT_POINTS_3250 = 600
    private const val MAX_ARCFIL_SCORE_FIL_SAMPLES_3250 = 96
	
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
        // 1) Landmarks primero
        val iris = estimateIrisPack3250(ctx, stillBmp, irisEngine)

        // 2) Boxes still
        val boxes = resolveBoxesStill3250(stillBmp, sp, filHboxMm, filVboxMm)

        // 3) topKill + máscara full simple
        val faceTextureMask3250 = buildMaskFullEyesAndBrows3250(
    w = stillBmp.width,
    h = stillBmp.height,
    iris = iris
)

val hardAnatomyVetoMask3250 = buildHardAnatomyVetoMask3250(
    w = stillBmp.width,
    h = stillBmp.height,
    iris = iris,
    dilatePx3250 = 1
)
val eyeBrowSuspicionMask3250 = buildMaskFullEyesAndBrows3250(
    w = stillBmp.width,
    h = stillBmp.height,
    iris = iris
)

Log.d(
    TAG,
    "MASK3250 eyeBrowSoftNZ=${countNzU83250(eyeBrowSuspicionMask3250)} " +
            "noseHardNZ=${countNzU83250(hardAnatomyVetoMask3250)} " +
            "faceTextureNZ=${countNzU83250(faceTextureMask3250)} " +
            "eyeBrowDilatePx=0 noseDilatePx=1"
)

        // 4) Pupilas + midline ANTES del edge map
        val pm = resolvePupilsAndMidline3250(
            stillBmp = stillBmp,
            iris = iris,
            boxes = boxes,
            pupilEngine = pupilEngine,
            isMirrored3250 = sp.isMirrored3250
        )

        // 5) ROI packs ANTES del edge map
        val roiSrc = buildRoiAndRimSource3250(
            ctx = ctx,
            stillBmp = stillBmp,
            iris = iris,
            boxes = boxes,
            pm = pm,
            filHboxMm = filHboxMm,
            filVboxMm = filVboxMm,
            saveRingRoiDebug = saveRingRoiDebug
        )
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

        Log.d(TAG, "CHK3250 A after buildRoiAndRimSource")
        val filGeom3250 = try {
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
        val captureQualityOd3250 = auditCaptureQuality3250(ctx, savedUri, stillBmp, roiOdEdgeGlobal3250, "OD")
        val captureQualityOi3250 = auditCaptureQuality3250(ctx, savedUri, stillBmp, roiOiEdgeGlobal3250, "OI")
        val edgeCaptureProfile3250 = selectEdgeCaptureProfile3250(captureQualityOd3250, captureQualityOi3250)
        Log.d(TAG, "CAPTURE_PROFILE3250 scope=EDGE_ROI selected=$edgeCaptureProfile3250 od=${captureQualityOd3250.profile3250} oi=${captureQualityOi3250.profile3250}")

        Log.d(
            TAG,
            "ROI_OFFICIAL OD rectF=${roiSrc.roiOdRectF} rectI=$roiOdEdgeGlobal3250"
        )

        Log.d(
            TAG,
            "ROI_OFFICIAL OI rectF=${roiSrc.roiOiRectF} rectI=$roiOiEdgeGlobal3250"
        )

        val edgePackOd3250 = try {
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

        val edgePackOi3250 = try {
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

        Log.d(TAG, "ARCFIL_SOURCE_LOCK3250[OD] source=FUSED_POLYLINES rimOnly=true arcfilInputOfficial=false structSignalOfficial=false bisenetOfficial=false semPriorOfficial=false hardAnatomyOfficial=false")
        Log.d(TAG, "ARCFIL_SOURCE_LOCK3250[OI] source=FUSED_POLYLINES rimOnly=true arcfilInputOfficial=false structSignalOfficial=false bisenetOfficial=false semPriorOfficial=false hardAnatomyOfficial=false")

        val rimOnlyNoEyeOd3250 = applyRimOnlyEyeFilter3250(
            eyeLabel3250 = "OD",
            rimOnlyEdgeU83250 = rimOnlyEdgeOd3250,
            eyeLandmarksGlobal3250 = eyePolysForRoi3250(iris, roiOdEdgeGlobal3250, pm.pupilOdForRoi),
            pupilGlobal3250 = pm.pupilOdForRoi,
            roi3250 = roiOdEdgeGlobal3250,
            seedFilLocal3250 = filPtsOdLocalForSemantic3250,
            w3250 = edgePackOd3250.w3250,
            h3250 = edgePackOd3250.h3250
        )
        val rimOnlyNoEyeOi3250 = applyRimOnlyEyeFilter3250(
            eyeLabel3250 = "OI",
            rimOnlyEdgeU83250 = rimOnlyEdgeOi3250,
            eyeLandmarksGlobal3250 = eyePolysForRoi3250(iris, roiOiEdgeGlobal3250, pm.pupilOiForRoi),
            pupilGlobal3250 = pm.pupilOiForRoi,
            roi3250 = roiOiEdgeGlobal3250,
            seedFilLocal3250 = filPtsOiLocalForSemantic3250,
            w3250 = edgePackOi3250.w3250,
            h3250 = edgePackOi3250.h3250
        )

        fun extractRimOnlyPolys3250(
            edgeU83250: ByteArray,
            w3250: Int,
            h3250: Int,
            roiLeft3250: Int,
            roiTop3250: Int
        ): EdgeMapPolylineDebug3250.Result3250 {
            return EdgeMapPolylineDebug3250.extractAll3250(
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
            return applyRimOnlyEyeFilter3250(
                eyeLabel3250 = eyeLabel3250,
                rimOnlyEdgeU83250 = edgeU83250,
                eyeLandmarksGlobal3250 = eyeLandmarksGlobal3250,
                pupilGlobal3250 = pupilGlobal3250,
                roi3250 = roi3250,
                seedFilLocal3250 = seedFilLocal3250,
                w3250 = w3250,
                h3250 = h3250
            ).edgeU83250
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

        val normalPolysOd3250 = extractRimOnlyPolys3250(normalNoEyeOd3250, edgePackOd3250.w3250, edgePackOd3250.h3250, edgePackOd3250.roiRectGlobal3250.left, edgePackOd3250.roiRectGlobal3250.top)
        val lowPolysOd3250 = extractRimOnlyPolys3250(lowNoEyeOd3250, edgePackOd3250.w3250, edgePackOd3250.h3250, edgePackOd3250.roiRectGlobal3250.left, edgePackOd3250.roiRectGlobal3250.top)
        val ultraPolysOd3250 = extractRimOnlyPolys3250(ultraNoEyeOd3250, edgePackOd3250.w3250, edgePackOd3250.h3250, edgePackOd3250.roiRectGlobal3250.left, edgePackOd3250.roiRectGlobal3250.top)
        val normalPolysOi3250 = extractRimOnlyPolys3250(normalNoEyeOi3250, edgePackOi3250.w3250, edgePackOi3250.h3250, edgePackOi3250.roiRectGlobal3250.left, edgePackOi3250.roiRectGlobal3250.top)
        val lowPolysOi3250 = extractRimOnlyPolys3250(lowNoEyeOi3250, edgePackOi3250.w3250, edgePackOi3250.h3250, edgePackOi3250.roiRectGlobal3250.left, edgePackOi3250.roiRectGlobal3250.top)
        val ultraPolysOi3250 = extractRimOnlyPolys3250(ultraNoEyeOi3250, edgePackOi3250.w3250, edgePackOi3250.h3250, edgePackOi3250.roiRectGlobal3250.left, edgePackOi3250.roiRectGlobal3250.top)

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
        val rawPolysOd3250 = EdgeMapPolylineDebug3250.Result3250(postFusionCleanOd3250.polylines3250, edgePackOd3250.w3250, edgePackOd3250.h3250)
        val rawPolysOi3250 = EdgeMapPolylineDebug3250.Result3250(postFusionCleanOi3250.polylines3250, edgePackOi3250.w3250, edgePackOi3250.h3250)
        Log.d(TAG, "POLYLINE_SOURCE3250[OD] source=POST_FUSION_CLEAN_POLYLINES edgeNZ=${countNzU83250(edgeForPolylineOd3250)} polys=${rawPolysOd3250.polylines.size} official=true")
        Log.d(TAG, "POLYLINE_SOURCE3250[OI] source=POST_FUSION_CLEAN_POLYLINES edgeNZ=${countNzU83250(edgeForPolylineOi3250)} polys=${rawPolysOi3250.polylines.size} official=true")

        val arcCandidateLimitOd3250 = selectStructuralArcFilCandidates3250(
            eyeLabel3250 = "OD",
            input3250 = rawPolysOd3250.polylines,
            filPtsLocal3250 = filPtsOdLocalForSemantic3250,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250,
            maxPoseKeep3250 = MAX_ARCFIL_CANDIDATES_3250,
            maxSupportKeep3250 = MAX_ARCFIL_SUPPORT_CANDIDATES_3250,
            maxDrawKeep3250 = MAX_ARCFIL_DRAW_CANDIDATES_3250
        )
        val arcCandidateLimitOi3250 = selectStructuralArcFilCandidates3250(
            eyeLabel3250 = "OI",
            input3250 = rawPolysOi3250.polylines,
            filPtsLocal3250 = filPtsOiLocalForSemantic3250,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250,
            maxPoseKeep3250 = MAX_ARCFIL_CANDIDATES_3250,
            maxSupportKeep3250 = MAX_ARCFIL_SUPPORT_CANDIDATES_3250,
            maxDrawKeep3250 = MAX_ARCFIL_DRAW_CANDIDATES_3250
        )
        val bottomNormalOd3250 = preFitBottomCount3250(normalPolysOd3250.polylines, filPtsOdLocalForSemantic3250)
        val bottomLowOd3250 = preFitBottomCount3250(lowPolysOd3250.polylines, filPtsOdLocalForSemantic3250)
        val bottomUltraOd3250 = preFitBottomCount3250(ultraPolysOd3250.polylines, filPtsOdLocalForSemantic3250)
        val bottomFusedOd3250 = preFitBottomCount3250(rawPolysOd3250.polylines, filPtsOdLocalForSemantic3250)
        val bottomPoseOd3250 = preFitBottomCount3250(arcCandidateLimitOd3250.posePolys3250, filPtsOdLocalForSemantic3250)
        val bottomNormalOi3250 = preFitBottomCount3250(normalPolysOi3250.polylines, filPtsOiLocalForSemantic3250)
        val bottomLowOi3250 = preFitBottomCount3250(lowPolysOi3250.polylines, filPtsOiLocalForSemantic3250)
        val bottomUltraOi3250 = preFitBottomCount3250(ultraPolysOi3250.polylines, filPtsOiLocalForSemantic3250)
        val bottomFusedOi3250 = preFitBottomCount3250(rawPolysOi3250.polylines, filPtsOiLocalForSemantic3250)
        val bottomPoseOi3250 = preFitBottomCount3250(arcCandidateLimitOi3250.posePolys3250, filPtsOiLocalForSemantic3250)

        Log.d(TAG, "DEBUG_DUMPS3250 edge=$DEBUG_EDGE_DUMPS_3250 arcGrayFit=$DEBUG_ARCFIL_GRAY_FIT_DUMP_3250")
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

        val arcPosePolysOd3250 = arcCandidateLimitOd3250.posePolys3250
        val arcPosePolysOi3250 = arcCandidateLimitOi3250.posePolys3250
        val officialFusedPolysOd3250 = rawPolysOd3250.polylines
        val officialFusedPolysOi3250 = rawPolysOi3250.polylines
        val arcSourcePolysOd3250 = officialFusedPolysOd3250
        val arcSourcePolysOi3250 = officialFusedPolysOi3250
        val arcDrawPolysOd3250 = officialFusedPolysOd3250
        val arcDrawPolysOi3250 = officialFusedPolysOi3250
        val officialFusedEdgeOd3250 = rasterizePolysToEdgeU83250(officialFusedPolysOd3250, edgePackOd3250.w3250, edgePackOd3250.h3250)
        val officialFusedEdgeOi3250 = rasterizePolysToEdgeU83250(officialFusedPolysOi3250, edgePackOi3250.w3250, edgePackOi3250.h3250)
        val innerScoreEdgeOd3250 = rasterizePolysToEdgeU83250(arcPosePolysOd3250, edgePackOd3250.w3250, edgePackOd3250.h3250)
        val innerScoreEdgeOi3250 = rasterizePolysToEdgeU83250(arcPosePolysOi3250, edgePackOi3250.w3250, edgePackOi3250.h3250)
        val outerValidationEdgeOd3250 = rasterizePolysToEdgeU83250(arcCandidateLimitOd3250.supportPolys3250, edgePackOd3250.w3250, edgePackOd3250.h3250)
        val outerValidationEdgeOi3250 = rasterizePolysToEdgeU83250(arcCandidateLimitOi3250.supportPolys3250, edgePackOi3250.w3250, edgePackOi3250.h3250)
        val officialFusedHashOd3250 = polyListHash3250(officialFusedPolysOd3250)
        val officialFusedHashOi3250 = polyListHash3250(officialFusedPolysOi3250)
        Log.d(TAG, "OFFICIAL_FUSED_POLYS_LOCK3250[OD] hash=$officialFusedHashOd3250 finalDump=FUSED_RIM_POLYLINES_FINAL_INPUT_TO_ARCFIT_OD arcfilPolylineSource=ARCFIL_POLYLINE_SOURCE3250_OD candStructInput=${polyListHash3250(rawPolysOd3250.polylines)} candStructInputMatch=${polyListHash3250(rawPolysOd3250.polylines) == officialFusedHashOd3250} polyArcInput=${polyListHash3250(arcSourcePolysOd3250)} polyArcInputMatch=${polyListHash3250(arcSourcePolysOd3250) == officialFusedHashOd3250} drawnEdgeNZ=${countNzU83250(officialFusedEdgeOd3250)} count=${officialFusedPolysOd3250.size}")
        Log.d(TAG, "OFFICIAL_FUSED_POLYS_LOCK3250[OI] hash=$officialFusedHashOi3250 finalDump=FUSED_RIM_POLYLINES_FINAL_INPUT_TO_ARCFIT_OI arcfilPolylineSource=ARCFIL_POLYLINE_SOURCE3250_OI candStructInput=${polyListHash3250(rawPolysOi3250.polylines)} candStructInputMatch=${polyListHash3250(rawPolysOi3250.polylines) == officialFusedHashOi3250} polyArcInput=${polyListHash3250(arcSourcePolysOi3250)} polyArcInputMatch=${polyListHash3250(arcSourcePolysOi3250) == officialFusedHashOi3250} drawnEdgeNZ=${countNzU83250(officialFusedEdgeOi3250)} count=${officialFusedPolysOi3250.size}")
        val contractOkOd3250 = polyListHash3250(rawPolysOd3250.polylines) == officialFusedHashOd3250 && polyListHash3250(arcSourcePolysOd3250) == officialFusedHashOd3250
        val contractOkOi3250 = polyListHash3250(rawPolysOi3250.polylines) == officialFusedHashOi3250 && polyListHash3250(arcSourcePolysOi3250) == officialFusedHashOi3250
        Log.d(TAG, "OFFICIAL_FUSED_POLYS_LOCK3250 side=OD hash=$officialFusedHashOd3250 candStructInputMatch=$contractOkOd3250 polyArcInputMatch=$contractOkOd3250 count=${officialFusedPolysOd3250.size}")
        Log.d(TAG, "OFFICIAL_FUSED_POLYS_LOCK3250 side=OI hash=$officialFusedHashOi3250 candStructInputMatch=$contractOkOi3250 polyArcInputMatch=$contractOkOi3250 count=${officialFusedPolysOi3250.size}")
        if (!contractOkOd3250) Log.e(TAG, "ARCFIL_CONTRACT_FAIL3250 side=OD hash=$officialFusedHashOd3250")
        if (!contractOkOi3250) Log.e(TAG, "ARCFIL_CONTRACT_FAIL3250 side=OI hash=$officialFusedHashOi3250")

        logCandidateGeomAudit3250(
            eyeLabel3250 = "OD",
            polys3250 = arcSourcePolysOd3250,
            seedPts3250 = filOdLocal3250
        )
        logCandidateGeomAudit3250(
            eyeLabel3250 = "OI",
            polys3250 = arcSourcePolysOi3250,
            seedPts3250 = filOiLocal3250
        )

        logSeedAnchorAudit3250(
            eyeLabel3250 = "OD",
            roiRect3250 = roiOdEdgeGlobal3250,
            pupilLocal3250 = pupilOdLocal3250,
            seedPts3250 = filOdLocal3250,
            filGeomPts3250 = filOdLocal3250,
            candidatePolys3250 = arcSourcePolysOd3250
        )
        logSeedAnchorAudit3250(
            eyeLabel3250 = "OI",
            roiRect3250 = roiOiEdgeGlobal3250,
            pupilLocal3250 = pupilOiLocal3250,
            seedPts3250 = filOiLocal3250,
            filGeomPts3250 = filOiLocal3250,
            candidatePolys3250 = arcSourcePolysOi3250
        )

        val polyArcFitOdStartMs3250 = System.currentTimeMillis()
        val polyArcFitOd3250 = PolyArcFilFit3250.fit3250(
            PolyArcFilFit3250.Input3250(
                filLocal3250 = filOdLocal3250,
                observedPolys3250 = arcSourcePolysOd3250,
                posePolys3250 = arcPosePolysOd3250,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                roiLeft3250 = roiOdEdgeGlobal3250.left.toFloat(),
                roiTop3250 = roiOdEdgeGlobal3250.top.toFloat(),
                pxPerMmSeed3250 = roiSrc.pxPerMmGuessFace,
                isLeftEyeInPhoto3250 = pm.pupilOdForRoi.x < roiSrc.midXBridgeGlobal3250,
                eyeLabel3250 = "OD",
                pupilLocal3250 = pupilOdLocal3250,
                skinMaskRoiU83250 = null,
                anatomyMaskRoiU83250 = null,
                supportWeightRoiU83250 = null,
                seedDx3250 = 0f,
                seedDy3250 = 0f,
                seedAccepted3250 = false,
                maxSupportPoints3250 = MAX_ARCFIL_SCORE_SUPPORT_POINTS_3250,
                maxFilSamples3250 = MAX_ARCFIL_SCORE_FIL_SAMPLES_3250
            )
        )
        val polyArcFitOdElapsedMs3250 = System.currentTimeMillis() - polyArcFitOdStartMs3250
        val polyArcFitOiStartMs3250 = System.currentTimeMillis()
        val polyArcFitOi3250 = PolyArcFilFit3250.fit3250(
            PolyArcFilFit3250.Input3250(
                filLocal3250 = filOiLocal3250,
                observedPolys3250 = arcSourcePolysOi3250,
                posePolys3250 = arcPosePolysOi3250,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                roiLeft3250 = roiOiEdgeGlobal3250.left.toFloat(),
                roiTop3250 = roiOiEdgeGlobal3250.top.toFloat(),
                pxPerMmSeed3250 = roiSrc.pxPerMmGuessFace,
                isLeftEyeInPhoto3250 = pm.pupilOiForRoi.x < roiSrc.midXBridgeGlobal3250,
                eyeLabel3250 = "OI",
                pupilLocal3250 = pupilOiLocal3250,
                skinMaskRoiU83250 = null,
                anatomyMaskRoiU83250 = null,
                supportWeightRoiU83250 = null,
                seedDx3250 = 0f,
                seedDy3250 = 0f,
                seedAccepted3250 = false,
                maxSupportPoints3250 = MAX_ARCFIL_SCORE_SUPPORT_POINTS_3250,
                maxFilSamples3250 = MAX_ARCFIL_SCORE_FIL_SAMPLES_3250
            )
        )
        val polyArcFitOiElapsedMs3250 = System.currentTimeMillis() - polyArcFitOiStartMs3250
        val polyArcFitSupportPtsOd3250 = arcSourcePolysOd3250.sumOf { it.pointsLocal.size }
        val polyArcFitSupportPtsOi3250 = arcSourcePolysOi3250.sumOf { it.pointsLocal.size }
        val polyArcTimingOd3250 = polyArcFitOd3250.timing3250
        val polyArcTimingOi3250 = polyArcFitOi3250.timing3250
        Log.d(TAG, "ARCFIL_SCORE_BUDGET3250[OD] candidatesEvaluated=${arcPosePolysOd3250.size} supportPtsEvaluated=${min(polyArcFitSupportPtsOd3250, MAX_ARCFIL_SCORE_SUPPORT_POINTS_3250)} maxCandidates=$MAX_ARCFIL_CANDIDATES_3250 elapsedMs=$polyArcFitOdElapsedMs3250")
        Log.d(TAG, "ARCFIL_SCORE_BUDGET3250[OI] candidatesEvaluated=${arcPosePolysOi3250.size} supportPtsEvaluated=${min(polyArcFitSupportPtsOi3250, MAX_ARCFIL_SCORE_SUPPORT_POINTS_3250)} maxCandidates=$MAX_ARCFIL_CANDIDATES_3250 elapsedMs=$polyArcFitOiElapsedMs3250")
        Log.d(TAG, "POLY_ARC_TIMING3250[OD] input=${arcSourcePolysOd3250.size} supportBuildMs=${polyArcTimingOd3250.supportBuildMs3250} candidateLoopMs=${polyArcTimingOd3250.candidateLoopMs3250} scoreMs=${polyArcTimingOd3250.scoreMs3250} renderMs=${polyArcTimingOd3250.renderMs3250} totalMs=${polyArcTimingOd3250.totalMs3250}")
        Log.d(TAG, "POLY_ARC_TIMING3250[OI] input=${arcSourcePolysOi3250.size} supportBuildMs=${polyArcTimingOi3250.supportBuildMs3250} candidateLoopMs=${polyArcTimingOi3250.candidateLoopMs3250} scoreMs=${polyArcTimingOi3250.scoreMs3250} renderMs=${polyArcTimingOi3250.renderMs3250} totalMs=${polyArcTimingOi3250.totalMs3250}")
        Log.d(TAG, "BOTTOM_BIAS_AUDIT3250[OD] rimOnlyBottomCountNormal=$bottomNormalOd3250 rimOnlyBottomCountLowContrast=$bottomLowOd3250 rimOnlyBottomCountUltraLow=$bottomUltraOd3250 fusedBottomObserved=$bottomFusedOd3250 bottomUsedForPose=${bottomPoseOd3250 > 0} bottomRejectedBeforeFit=${bottomFusedOd3250 > 0 && bottomPoseOd3250 == 0} bottomRejectedAfterFit=${bottomPoseOd3250 > 0 && polyArcFitOd3250.supportBottom3250 < 0.20f} reason=${bottomBiasReason3250(bottomFusedOd3250, bottomPoseOd3250, polyArcFitOd3250.supportBottom3250)}")
        Log.d(TAG, "BOTTOM_BIAS_AUDIT3250[OI] rimOnlyBottomCountNormal=$bottomNormalOi3250 rimOnlyBottomCountLowContrast=$bottomLowOi3250 rimOnlyBottomCountUltraLow=$bottomUltraOi3250 fusedBottomObserved=$bottomFusedOi3250 bottomUsedForPose=${bottomPoseOi3250 > 0} bottomRejectedBeforeFit=${bottomFusedOi3250 > 0 && bottomPoseOi3250 == 0} bottomRejectedAfterFit=${bottomPoseOi3250 > 0 && polyArcFitOi3250.supportBottom3250 < 0.20f} reason=${bottomBiasReason3250(bottomFusedOi3250, bottomPoseOi3250, polyArcFitOi3250.supportBottom3250)}")
        Log.d(TAG, "POST_FIT_ROLE_AUDIT3250[OD] topInnerExplained=${polyArcFitOd3250.supportTop3250 >= 0.16f} bottomInnerExplained=${polyArcFitOd3250.supportBottom3250 >= 0.20f} nasalInnerExplained=${polyArcFitOd3250.supportNasal3250 >= 0.18f} temporalInnerExplained=${polyArcFitOd3250.supportTemporal3250 >= 0.20f} topOuterOnly=false bottomOuterOnly=false nasalOuterOnly=false temporalOuterOnly=false rejectedAfterFit=${!polyArcFitOd3250.accepted3250} reason=${polyArcFitOd3250.reason3250}")
        Log.d(TAG, "POST_FIT_ROLE_AUDIT3250[OI] topInnerExplained=${polyArcFitOi3250.supportTop3250 >= 0.16f} bottomInnerExplained=${polyArcFitOi3250.supportBottom3250 >= 0.20f} nasalInnerExplained=${polyArcFitOi3250.supportNasal3250 >= 0.18f} temporalInnerExplained=${polyArcFitOi3250.supportTemporal3250 >= 0.20f} topOuterOnly=false bottomOuterOnly=false nasalOuterOnly=false temporalOuterOnly=false rejectedAfterFit=${!polyArcFitOi3250.accepted3250} reason=${polyArcFitOi3250.reason3250}")
        Log.d(TAG, "POLY_ARC_FIL_FIT3250[OD] sourcePolys=FUSED_RIM_POLYLINES sourceHash=$officialFusedHashOd3250 used=${arcSourcePolysOd3250.size} gateKept=${arcPosePolysOd3250.size} raw=${rawPolysOd3250.polylines.size} filPts=${filOdLocal3250.size} seedDx=0.0 seedDy=0.0 seedAccepted=false supportPts=${polyArcFitSupportPtsOd3250} elapsedMs=${polyArcFitOdElapsedMs3250} dx=${polyArcFitOd3250.dx3250} dy=${polyArcFitOd3250.dy3250} theta=${polyArcFitOd3250.thetaDeg3250} global=${polyArcFitOd3250.supportGlobal3250} top=${polyArcFitOd3250.supportTop3250} bottom=${polyArcFitOd3250.supportBottom3250} nasal=${polyArcFitOd3250.supportNasal3250} temporal=${polyArcFitOd3250.supportTemporal3250} median=${polyArcFitOd3250.medianDist3250} p90=${polyArcFitOd3250.p90Dist3250} maxGap=${polyArcFitOd3250.maxGapDeg3250} accepted=${polyArcFitOd3250.accepted3250} partial=${polyArcFitOd3250.partial3250} reason=${polyArcFitOd3250.reason3250}")
        Log.d(TAG, "POLY_ARC_FIL_FIT3250[OI] sourcePolys=FUSED_RIM_POLYLINES sourceHash=$officialFusedHashOi3250 used=${arcSourcePolysOi3250.size} gateKept=${arcPosePolysOi3250.size} raw=${rawPolysOi3250.polylines.size} filPts=${filOiLocal3250.size} seedDx=0.0 seedDy=0.0 seedAccepted=false supportPts=${polyArcFitSupportPtsOi3250} elapsedMs=${polyArcFitOiElapsedMs3250} dx=${polyArcFitOi3250.dx3250} dy=${polyArcFitOi3250.dy3250} theta=${polyArcFitOi3250.thetaDeg3250} global=${polyArcFitOi3250.supportGlobal3250} top=${polyArcFitOi3250.supportTop3250} bottom=${polyArcFitOi3250.supportBottom3250} nasal=${polyArcFitOi3250.supportNasal3250} temporal=${polyArcFitOi3250.supportTemporal3250} median=${polyArcFitOi3250.medianDist3250} p90=${polyArcFitOi3250.p90Dist3250} maxGap=${polyArcFitOi3250.maxGapDeg3250} accepted=${polyArcFitOi3250.accepted3250} partial=${polyArcFitOi3250.partial3250} reason=${polyArcFitOi3250.reason3250}")

        if (DEBUG_ARCFIL_GRAY_FIT_DUMP_3250) {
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
                name3250 = "FINAL_INPUT_TO_ARCFIT_OD"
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
                name3250 = "FINAL_INPUT_TO_ARCFIT_OI"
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
                name3250 = "FINAL_ARCFIT_RESULT_OD"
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
                Log.d(TAG, "FINAL_FIL_FIT3250[$eye3250] valid=false source=poly_arc_fil_fit pts=0 bbox={null} dx=0 dy=0 rot=0 scale=1 pxmm=NaN score=0 reason=no_final_fit")
                return
            }
            Log.d(
                TAG,
                "FINAL_FIL_FIT3250[$eye3250] valid=${f3250.valid3250} metricValid=${f3250.metricValid3250} source=${f3250.source3250} " +
                    "pts=${f3250.fittedFilGlobal3250.size} bbox=${fmtRect3250(f3250.bboxGlobal3250)} " +
                    "dx=${fmt1_3250(f3250.dx3250)} dy=${fmt1_3250(f3250.dy3250)} rot=${fmt1_3250(f3250.rotDeg3250)} " +
                    "scale=${fmt3_3250(f3250.scale3250)} pxmm=${fmt3_3250(f3250.pxPerMm3250)} " +
                    "score=${fmt3_3250(f3250.score3250)} reason=${f3250.reason3250}"
            )
        }

        logFinalFilFit3250("OD", finalFilFitOd3250)
        logFinalFilFit3250("OI", finalFilFitOi3250)

        fun logFinalVisualDecision3250(eye3250: String, fit3250: PolyArcFilFit3250.Result3250, final3250: PolyArcFilFit3250.FinalFilFit3250?) {
            val hasCandidate3250 = fit3250.fittedFilLocal3250.size >= 2
            val bbox3250 = final3250?.bboxLocal3250 ?: bboxOf3250(fit3250.fittedFilLocal3250)
            Log.d(
                TAG,
                "FINAL_VISUAL_DECISION3250 side=$eye3250 hasCandidateFit=$hasCandidate3250 candidateScore=${fmt3_3250(fit3250.score3250)} " +
                    "accepted=${fit3250.accepted3250} validForMetrics=${final3250?.metricValid3250 == true} drawableForDebug=$hasCandidate3250 " +
                    "rejectReason=${fit3250.reason3250} fitPts=${fit3250.fittedFilLocal3250.size} bbox=${fmtRect3250(bbox3250)} source=${final3250?.source3250 ?: "poly_arc_fil_fit"}"
            )
        }

        logFinalVisualDecision3250("OD", polyArcFitOd3250, finalFilFitOd3250)
        logFinalVisualDecision3250("OI", polyArcFitOi3250, finalFilFitOi3250)
        Log.d(
            TAG,
            "FINAL_NO_RESULT_REASON3250 odReason=${polyArcFitOd3250.reason3250} oiReason=${polyArcFitOi3250.reason3250} " +
                "odHadCandidate=${polyArcFitOd3250.fittedFilLocal3250.size >= 2} oiHadCandidate=${polyArcFitOi3250.fittedFilLocal3250.size >= 2} " +
                "odScore=${fmt3_3250(polyArcFitOd3250.score3250)} oiScore=${fmt3_3250(polyArcFitOi3250.score3250)}"
        )

        val finalOdValid3250 = finalFilFitOd3250?.valid3250 == true
        val finalOiValid3250 = finalFilFitOi3250?.valid3250 == true
        val officialPlacedOd3250 =
            if (finalOdValid3250) finalFilFitOd3250.fittedFilGlobal3250 else null
        val officialPlacedOi3250 =
            if (finalOiValid3250) finalFilFitOi3250.fittedFilGlobal3250 else null
        val sourceOd3250 = if (finalOdValid3250) finalFilFitOd3250?.source3250 ?: "poly_arc_fil_fit_seed_locked" else "poly_arc_fil_fit_missing"
        val sourceOi3250 = if (finalOiValid3250) finalFilFitOi3250?.source3250 ?: "poly_arc_fil_fit_seed_locked" else "poly_arc_fil_fit_missing"
        val finalPxMmCandidates3250 = listOfNotNull(
            finalFilFitOd3250?.takeIf { finalOdValid3250 }?.pxPerMm3250?.toDouble()?.takeIf { it.isFinite() && it > 1e-6 },
            finalFilFitOi3250?.takeIf { finalOiValid3250 }?.pxPerMm3250?.toDouble()?.takeIf { it.isFinite() && it > 1e-6 }
        )
        val officialPxPerMm3250 =
            if (finalPxMmCandidates3250.isNotEmpty()) finalPxMmCandidates3250.average() else baseFit3250.pxPerMmFaceD
        val oldDetectorUsedForOfficial3250 = false
        val fit = baseFit3250.copy(
            pxPerMmFaceD = officialPxPerMm3250,
            placedOdUsed = officialPlacedOd3250,
            placedOiUsed = officialPlacedOi3250,
            finalBottomOdYpx3250 = if (finalOdValid3250) finalFilFitOd3250?.bboxGlobal3250?.bottom else bottomYFromPlaced3250(officialPlacedOd3250),
            finalBottomOiYpx3250 = if (finalOiValid3250) finalFilFitOi3250?.bboxGlobal3250?.bottom else bottomYFromPlaced3250(officialPlacedOi3250),
            fitSourceOd3250 = sourceOd3250,
            fitSourceOi3250 = sourceOi3250,
            oldDetectorUsed3250 = oldDetectorUsedForOfficial3250,
            allowMirrorFallback3250 = false
        )

        Log.d(
            TAG,
            "FINAL_FITPACK_SOURCE3250 od=$sourceOd3250 oi=$sourceOi3250 oldDetectorUsed=$oldDetectorUsedForOfficial3250"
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

        val finalUriStr = try {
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

        Log.d(
            TAG,
            "RENDER3250 final=$finalUriStr dbg=${fit.dbgPath3250} original=$savedUri"
        )

                val finalAnnotated = finalUriStr ?: fit.dbgPath3250 ?: savedUri.toString()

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
                "lapVar=${fmt1_3250(q3250.lapVar.toFloat())} contrastRange=${fmt1_3250(q3250.contrastRange.toFloat())} " +
                "brightnessMean=${fmt1_3250(q3250.brightnessMean.toFloat())} noiseEstimate=${fmt1_3250(q3250.noiseEstimate.toFloat())}"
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

        val boxOiStill0 = mapRectPreviewToStillLinearF(
            boxOiPreviewNN, sp.previewWidth, sp.previewHeight, stillBmp.width, stillBmp.height
        )
        val boxOdStill0 = mapRectPreviewToStillLinearF(
            boxOdPreviewNN, sp.previewWidth, sp.previewHeight, stillBmp.width, stillBmp.height
        )

        // Sanity: si el hint vino “cruzado”, lo corregimos SOLO si la separación es clara.
        val expectedOdLeft = !sp.isMirrored3250
        val odLeftOfOi = boxOdStill0.centerX() < boxOiStill0.centerX()
        val sep = abs(boxOdStill0.centerX() - boxOiStill0.centerX())
        val needSwap = (sep > 14f) && (odLeftOfOi != expectedOdLeft)

        val boxOdF = if (!needSwap) boxOdStill0 else boxOiStill0
        val boxOiF = if (!needSwap) boxOiStill0 else boxOdStill0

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

        val eyeMask3250 = rasterizeGlobalPolysToRoiMask3250(eyeLandmarksGlobal3250, roi3250, w3250, h3250)
        val eyeMaskNz3250 = countNzU83250(eyeMask3250)
        if (eyeMaskNz3250 == 0) {
            Log.d(
                TAG,
                "RIM_ONLY_EYE_FILTER3250[$eyeLabel3250] enabled=false beforeNZ=$beforeNz3250 afterNZ=$beforeNz3250 " +
                    "removedNZ=0 eyeMaskNZ=0 irisMaskNZ=0 protectedNearFilNZ=0 removedEyeNZ=0 removedIrisNZ=0 reason=empty_eye_mask"
            )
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
                val distToFil3250 = nearestFilDistanceApprox3250(x3250.toFloat(), y3250.toFloat(), seedFilLocal3250)
                when {
                    insideIris3250 && distToFil3250 > 8f -> {
                        out3250[idx3250] = 0
                        removedIris3250++
                    }
                    insideIris3250 -> {
                        protectedNearFil3250++
                    }
                    insideEye3250 && distToFil3250 > 16f -> {
                        out3250[idx3250] = 0
                        removedEye3250++
                    }
                    insideEye3250 -> {
                        protectedNearFil3250++
                    }
                }
            }
        }
        val afterNz3250 = countNzU83250(out3250)
        Log.d(
            TAG,
            "RIM_ONLY_EYE_FILTER3250[$eyeLabel3250] enabled=true beforeNZ=$beforeNz3250 afterNZ=$afterNz3250 " +
                "removedNZ=${beforeNz3250 - afterNz3250} eyeMaskNZ=$eyeMaskNz3250 irisMaskNZ=$irisMaskNz3250 " +
                "protectedNearFilNZ=$protectedNearFil3250 removedEyeNZ=$removedEye3250 removedIrisNZ=$removedIris3250 reason=ok"
        )
        return RimOnlyEyeFilterResult3250(out3250)
    }

    private fun rasterizeGlobalPolysToRoiMask3250(
        polysGlobal3250: List<List<PointF>>,
        roi3250: android.graphics.Rect,
        w3250: Int,
        h3250: Int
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

    private data class CandidateLimit3250(
        val fitPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val drawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        val posePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = fitPolys3250,
        val supportPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250> = emptyList()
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

    private fun selectStructuralArcFilCandidates3250(
        eyeLabel3250: String,
        input3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        filPtsLocal3250: List<PointF> = emptyList(),
        roiW3250: Int,
        roiH3250: Int,
        maxPoseKeep3250: Int = MAX_ARCFIL_CANDIDATES_3250,
        maxSupportKeep3250: Int = MAX_ARCFIL_SUPPORT_CANDIDATES_3250,
        maxDrawKeep3250: Int = MAX_ARCFIL_DRAW_CANDIDATES_3250
    ): CandidateLimit3250 {
        if (input3250.isEmpty() || filPtsLocal3250.size < 8) {
            Log.d(TAG, "POLY_SOURCE_STRUCT_AUDIT3250[$eyeLabel3250] totalPolys=${input3250.size} poseTop=0 poseBottom=0 poseNasal=0 poseTemporal=0 poseCorner=0 supportOnly=0 rejected=0")
            Log.d(TAG, "POLY_R_SECTOR_AUDIT3250[$eyeLabel3250] totalPolys=${input3250.size} totalSegments=0 sector0=0 sector45=0 sector90=0 sector135=0 sector180=0 sector225=0 sector270=0 sector315=0 innerBySector=0,0,0,0,0,0,0,0 outerBySector=0,0,0,0,0,0,0,0 supportBySector=0,0,0,0,0,0,0,0")
            Log.d(TAG, "CAND_STRUCT_SELECT3250[$eyeLabel3250] input=${input3250.size} keptPose=0 keptSupport=0 byTop=0 byBottom=0 byNasal=0 byTemporal=0 byCorner=0 reason=empty_or_no_fil")
            Log.d(TAG, "CAND_LIMIT3250[$eyeLabel3250] input=${input3250.size} keptFit=0 keptDraw=0")
            return CandidateLimit3250(emptyList(), emptyList(), emptyList())
        }
        val seedBox3250 = bboxOf3250(filPtsLocal3250)
        val center3250 = rectCenter3250(seedBox3250) ?: PointF(roiW3250 * 0.5f, roiH3250 * 0.5f)
        val roiShort3250 = min(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val roiLong3250 = max(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val minPoseArc3250 = max(14f, roiShort3250 * 0.045f)
        val minPoseSpan3250 = max(8f, roiShort3250 * 0.026f)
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
            val micro3250 = arc3250 < minPoseArc3250 || maxSpan3250 < minPoseSpan3250
            val structural3250 = !micro3250 && !huge3250 && continuity3250 >= 0.26f && gap3250 >= 0.12f
            val role3250 = roleMetrics3250.role3250
            val poseAllowedBySector3250 = sectorLabel3250 == "NASAL" ||
                sectorLabel3250 == "BOTTOM" ||
                sectorLabel3250 == "TOP" ||
                (sectorLabel3250 == "TEMPORAL" && !nearStats3250.touchRoi3250 && arc3250 >= minPoseArc3250 * 1.4f)
            val innerPose3250 = structural3250 && poseAllowedBySector3250 && role3250 == "INNER_RIM"
            val unresolvedFallbackPose3250 = structural3250 && poseAllowedBySector3250 && role3250 == "SUPPORT_ONLY" && sectorLabel3250 in setOf("BOTTOM", "NASAL")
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
            val reason3250 = when {
                class3250 == "REJECT" && huge3250 -> "rejected_huge"
                class3250 == "REJECT" && micro3250 -> "rejected_micro_r_segment"
                class3250 == "REJECT" -> "rejected_no_r_structure"
                class3250 == "SUPPORT" && role3250 == "OUTER_RIM" -> "outer_validates_only"
                class3250 == "SUPPORT" && unresolvedFallbackPose3250 -> "unresolved_fallback_candidate"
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
            when (cand3250.role3250) {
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
        val innerCount3250 = candidates3250.count { it.role3250 == "INNER_RIM" }
        val outerCount3250 = candidates3250.count { it.role3250 == "OUTER_RIM" }
        val frameOutsideCount3250 = candidates3250.count { it.role3250 == "FRAME_OUTSIDE" }
        val supportRoleCount3250 = candidates3250.count { it.role3250 == "SUPPORT_ONLY" }
        val rejectRoleCount3250 = candidates3250.count { it.role3250 == "REJECT" }
        Log.d(TAG, "POLY_ROLE_AUDIT3250[$eyeLabel3250] total=${candidates3250.size} inner=$innerCount3250 outer=$outerCount3250 frameOutside=$frameOutsideCount3250 supportOnly=$supportRoleCount3250 rejected=$rejectRoleCount3250")
        val pairBoostIds3250 = logInnerOuterPairs3250(eyeLabel3250, candidates3250)
        val poseCandidates3250 = candidates3250.filter { it.pose3250 }
        val supportCandidates3250 = candidates3250.filter { it.supportOnly3250 }
        Log.d(
            TAG,
            "POLY_SOURCE_STRUCT_AUDIT3250[$eyeLabel3250] totalPolys=${input3250.size} " +
                "poseTop=${poseCandidates3250.count { it.sector3250 == "TOP" }} poseBottom=${poseCandidates3250.count { it.sector3250 == "BOTTOM" }} " +
                "poseNasal=${poseCandidates3250.count { it.sector3250 == "NASAL" }} poseTemporal=${poseCandidates3250.count { it.sector3250 == "TEMPORAL" }} " +
                "poseCorner=${poseCandidates3250.count { it.sector3250 == "CORNER" }} supportOnly=${supportCandidates3250.size} rejected=${candidates3250.count { it.class3250 == "REJECT" }}"
        )
        candidates3250.take(40).forEach { cand3250 ->
            Log.d(
                TAG,
                "POLY_R_SEGMENT3250[$eyeLabel3250] sourcePolyId=${cand3250.idx3250 / 1000} rStart=${cand3250.rStart3250} rEnd=${cand3250.rEnd3250} " +
                    "sector=${cand3250.rSector3250} role=${cand3250.role3250} arcLen=${fmt1_3250(cand3250.arcLengthPx3250)} " +
                    "spanX=${fmt1_3250(cand3250.spanX3250)} spanY=${fmt1_3250(cand3250.spanY3250)} " +
                    "radialMean=${fmt1_3250(cand3250.radialMean3250)} radialStd=${fmt1_3250(cand3250.radialStd3250)} usedForPose=${cand3250.pose3250}"
            )
        }

        val selectedPose3250 = ArrayList<StructuralCandidate3250>(maxPoseKeep3250)
        val selectedIds3250 = HashSet<Int>()
        fun takeSector3250(sectors3250: Set<Int>, limit3250: Int) {
            candidates3250.asSequence()
                .filter { it.pose3250 && sectors3250.contains(it.rSector3250) && !selectedIds3250.contains(it.idx3250) }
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
                .filter { it.pose3250 && !selectedIds3250.contains(it.idx3250) }
                .sortedWith(structuralCandidateComparator3250(pairBoostIds3250))
                .take(maxPoseKeep3250 - selectedPose3250.size)
                .forEach {
                    selectedPose3250 += it
                    selectedIds3250 += it.idx3250
                }
        }
        var fallbackReason3250 = "r_sector_inner_pose"
        if (selectedPose3250.isEmpty()) {
            val unresolvedFallback3250 = candidates3250.asSequence()
                .filter {
                    it.role3250 == "SUPPORT_ONLY" &&
                        it.sector3250 in setOf("BOTTOM", "NASAL") &&
                        it.reason3250 == "unresolved_fallback_candidate"
                }
                .sortedWith(structuralCandidateComparator3250(pairBoostIds3250))
                .take(2)
                .toList()
            if (unresolvedFallback3250.isNotEmpty()) {
                selectedPose3250 += unresolvedFallback3250
                fallbackReason3250 = "unresolved_inner_fallback_explicit"
            }
        }
        if (selectedPose3250.isEmpty()) {
            fallbackReason3250 = "no_inner_r_sector_pose_outer_ignored"
        }
        val supportOnlySelected3250 = supportCandidates3250
            .filter { support3250 -> selectedPose3250.none { it.idx3250 == support3250.idx3250 } }
            .sortedWith(structuralCandidateComparator3250(pairBoostIds3250))
            .take((maxSupportKeep3250 - selectedPose3250.size).coerceAtLeast(0))
        val combined3250 = (selectedPose3250 + supportOnlySelected3250)
        val draw3250 = combined3250.take(maxDrawKeep3250)
        Log.d(
            TAG,
            "CAND_STRUCT_SELECT3250[$eyeLabel3250] input=${input3250.size} keptPose=${selectedPose3250.size} keptSupport=${supportOnlySelected3250.size} " +
                "byTop=${selectedPose3250.count { it.sector3250 == "TOP" }} byBottom=${selectedPose3250.count { it.sector3250 == "BOTTOM" }} " +
                "byNasal=${selectedPose3250.count { it.sector3250 == "NASAL" }} byTemporal=${selectedPose3250.count { it.sector3250 == "TEMPORAL" }} " +
                "byCorner=${selectedPose3250.count { it.sector3250 == "CORNER" }} reason=$fallbackReason3250"
        )
        Log.d(TAG, "CAND_LIMIT3250[$eyeLabel3250] input=${input3250.size} keptFit=${selectedPose3250.size} keptDraw=${draw3250.size}")
        selectedPose3250.take(8).forEachIndexed { rank3250, cand3250 ->
            Log.d(TAG, "CAND_LIMIT3250_TOP[$eyeLabel3250] rank=${rank3250 + 1} class=${cand3250.class3250} sector=${cand3250.sector3250} rSector=${cand3250.rSector3250} role=${cand3250.role3250} arc=${fmt1_3250(cand3250.arcLengthPx3250)} spanX=${fmt1_3250(cand3250.spanX3250)} spanY=${fmt1_3250(cand3250.spanY3250)} innerScore=${fmt3_3250(cand3250.innerScore3250)} outerPenalty=${fmt3_3250(cand3250.outerPenalty3250)} corridorPenalty=${fmt3_3250(cand3250.corridorPenalty3250)} continuity=${fmt3_3250(cand3250.continuity3250)} gap=${fmt3_3250(cand3250.gapScore3250)} scoreFinal=${fmt3_3250(cand3250.supportScore3250)} reason=${cand3250.reason3250}")
        }
        selectedPose3250.forEachIndexed { rank3250, cand3250 ->
            Log.d(TAG, "POLY_ARC_POSE_SOURCE3250[$eyeLabel3250] candidateId=$rank3250 class=${cand3250.class3250} arcLen=${fmt1_3250(cand3250.arcLengthPx3250)} spanX=${fmt1_3250(cand3250.spanX3250)} spanY=${fmt1_3250(cand3250.spanY3250)} sector=${cand3250.sector3250} rSector=${cand3250.rSector3250} role=${cand3250.role3250} innerScore=${fmt3_3250(cand3250.innerScore3250)} outerPenalty=${fmt3_3250(cand3250.outerPenalty3250)} corridorPenalty=${fmt3_3250(cand3250.corridorPenalty3250)} supportScore=${fmt3_3250(cand3250.supportScore3250)} usedForPose=true")
        }
        return CandidateLimit3250(
            fitPolys3250 = combined3250.map { it.poly3250 },
            drawPolys3250 = draw3250.map { it.poly3250 },
            posePolys3250 = selectedPose3250.map { it.poly3250 },
            supportPolys3250 = supportOnlySelected3250.map { it.poly3250 }
        )
    }

    private fun structuralCandidateComparator3250(pairBoostIds3250: Set<Int> = emptySet()): Comparator<StructuralCandidate3250> {
        return compareByDescending<StructuralCandidate3250> {
            (it.supportScore3250 + if (pairBoostIds3250.contains(it.idx3250)) 0.08f else 0f).coerceIn(0f, 1f)
        }
            .thenByDescending { it.arcLengthPx3250 }
            .thenByDescending { max(it.spanX3250, it.spanY3250) }
            .thenByDescending { it.continuity3250 }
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

    private fun logInnerOuterPairs3250(
        eyeLabel3250: String,
        candidates3250: List<StructuralCandidate3250>
    ): Set<Int> {
        val boosted3250 = HashSet<Int>()
        val sectors3250 = listOf("TOP", "BOTTOM", "NASAL", "TEMPORAL", "CORNER")
        for (sector3250 in sectors3250) {
            val inners3250 = candidates3250.filter { it.sector3250 == sector3250 && it.role3250 == "INNER_RIM" }
            val outers3250 = candidates3250.filter { it.sector3250 == sector3250 && it.role3250 == "OUTER_RIM" }
            for (outer3250 in outers3250.take(6)) {
                val outerCenter3250 = rectCenter3250(bboxOf3250(outer3250.poly3250.pointsLocal))
                var bestInner3250: StructuralCandidate3250? = null
                var bestGap3250 = Float.POSITIVE_INFINITY
                for (inner3250 in inners3250) {
                    val innerCenter3250 = rectCenter3250(bboxOf3250(inner3250.poly3250.pointsLocal)) ?: continue
                    val oc3250 = outerCenter3250 ?: continue
                    val gap3250 = distPoints3250(oc3250, innerCenter3250)
                    if (gap3250 < bestGap3250) {
                        bestGap3250 = gap3250
                        bestInner3250 = inner3250
                    }
                }
                val coherent3250 = bestInner3250 != null &&
                    bestGap3250 <= max(34f, min(outer3250.arcLengthPx3250, bestInner3250!!.arcLengthPx3250) * 0.28f)
                if (coherent3250) boosted3250 += bestInner3250!!.idx3250
                Log.d(
                    TAG,
                    "POLY_INNER_OUTER_PAIR3250[$eyeLabel3250] sector=$sector3250 " +
                        "outerId=${outer3250.idx3250} innerId=${bestInner3250?.idx3250 ?: -1} " +
                        "gapPx=${if (bestGap3250.isFinite()) fmt1_3250(bestGap3250) else "nan"} " +
                        "coherent=$coherent3250 authorityTransferredToInner=$coherent3250"
                )
            }
        }
        return boosted3250
    }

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

    private fun distancesToFil3250(polyPts3250: List<PointF>, filPtsLocal3250: List<PointF>): List<Float> {
        if (polyPts3250.isEmpty() || filPtsLocal3250.isEmpty()) return emptyList()
        return polyPts3250.map { p3250 ->
            var best3250 = Float.POSITIVE_INFINITY
            for (f3250 in filPtsLocal3250) {
                val dx3250 = p3250.x - f3250.x
                val dy3250 = p3250.y - f3250.y
                val d3250 = kotlin.math.hypot(dx3250, dy3250)
                if (d3250 < best3250) best3250 = d3250
            }
            best3250
        }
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
        val pFit3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.RED
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        if (vetoMaskRoiU83250 != null && vetoMaskRoiU83250.size >= n3250) {
            for (y3250 in 0 until roiH3250) {
                for (x3250 in 0 until roiW3250) {
                    val idx3250 = y3250 * roiW3250 + x3250
                    if ((vetoMaskRoiU83250[idx3250].toInt() and 0xFF) != 0) {
                        c3250.drawPoint(x3250.toFloat(), y3250.toFloat(), pVeto3250)
                    }
                }
            }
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
            "{${fmt1_3250(it.left)},${fmt1_3250(it.top)},${fmt1_3250(it.right)},${fmt1_3250(it.bottom)}}"
        } ?: "null"
    }

    private fun formatPointF3250(p3250: PointF?): String {
        return p3250?.let { "(${fmt1_3250(it.x)},${fmt1_3250(it.y)})" } ?: "null"
    }

    private fun fmt1_3250(v3250: Float): String = String.format(Locale.US, "%.1f", v3250)

    private fun fmt3_3250(v3250: Float): String = String.format(Locale.US, "%.3f", v3250)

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
