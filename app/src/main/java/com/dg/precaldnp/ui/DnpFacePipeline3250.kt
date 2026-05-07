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
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.dg.precaldnp.R
import com.dg.precaldnp.model.DnpShotHint3250
import com.dg.precaldnp.model.MeasurementResult
import com.dg.precaldnp.model.ShapeTraceResult
import com.dg.precaldnp.model.WorkEye3250
import com.dg.precaldnp.vision.BiSeNetFaceParser3250
import com.dg.precaldnp.vision.ArcFilDetector3250
import com.dg.precaldnp.vision.ArcFitAdapter3250
import com.dg.precaldnp.vision.DebugDump3250
import com.dg.precaldnp.vision.DebugDumpFace3250
import com.dg.precaldnp.vision.EdgeMapBuilder3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250
import com.dg.precaldnp.vision.EdgeMapTopGuide3250
import com.dg.precaldnp.vision.EyeEllipseMask3250
import com.dg.precaldnp.vision.FilContourBuilder3250
import com.dg.precaldnp.vision.FilGeometry3250
import com.dg.precaldnp.vision.FilPriorMatch3250
import com.dg.precaldnp.vision.IrisDnpLandmarker3250
import com.dg.precaldnp.vision.LandmarkPolylineVeto3250
import com.dg.precaldnp.vision.PolyArcFilFit3250
import com.dg.precaldnp.vision.PupilFilStage3250
import com.dg.precaldnp.vision.PupilFrameEngine3250
import com.dg.precaldnp.vision.RimArcSeed3250
import com.dg.precaldnp.vision.RimDetectPack3250
import com.dg.precaldnp.vision.RimDetectProfilePick3250
import com.dg.precaldnp.vision.RimDetectionResult
import com.dg.precaldnp.vision.RimDetectorBlock3250
import com.dg.precaldnp.vision.RimProfile3250
import com.dg.precaldnp.vision.RimRenderSampler3250
import com.dg.precaldnp.vision.RoiAppearanceNormalizer3250
import com.dg.precaldnp.vision.TopPolylineSelector3250
import com.dg.precaldnp.vision.effectiveFilOverPerSide3250
import org.opencv.core.Rect
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt


@Suppress("SameParameterValue")
object DnpFacePipeline3250 {

    private const val TAG = "DnpFacePipeline3250"
	private const val PREDET_AUDIT_TAG3250 = "PREDET_AUDIT3250"
        private const val EDGE_DIAG_NO_FIL_GUIDANCE_3250 = true
    private const val DEBUG_EDGE_DUMPS_3250 = false
    private const val DEBUG_PRE_ALLPOLY_DUMPS_3250 = false
    private const val DEBUG_PUPILFIL_POLY_DUMPS_3250 = false
    private const val DEBUG_SEM_PRIOR_MASK_DUMPS_3250 = false
    private const val DEBUG_BISENET_MASK_DUMPS_3250 = false
    private const val DEBUG_ARCFIL_GRAY_FIT_DUMP_3250 = true
	
        fun interface StageCb3250 {
        fun onStage(@StringRes resId: Int)
    }

    data class MeasureOut3250(
        val originalUriStr: String,
        val dbgPath3250: String?,
        val metrics: DnpMetrics3250,
        val finalAnnotatedUriStr3250: String? = null   // ✅ nuevo (no rompe)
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
        val rimOd: RimDetectionResult?,
        val rimOi: RimDetectionResult?,
        val probeOd: ProbeQuickResult3250? = null,
        val probeOi: ProbeQuickResult3250? = null,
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
    data class ProbeQuickResult3250(
        val supportFrac: Float,
        val supportBottomFrac: Float
    )

    private fun probeFromPolyline3250(
        poly: List<PointF>,
        midlineX: Float,
        mask: ByteArray?,
        edge: ByteArray,
        w: Int,
        h: Int
    ): ProbeQuickResult3250 {

        if (poly.size < 8) {
            return ProbeQuickResult3250(0f, 0f)
        }

        val n = poly.size

        var cx = 0f
        var cy = 0f
        var yMin = Float.POSITIVE_INFINITY
        var yMax = Float.NEGATIVE_INFINITY

        for (p in poly) {
            cx += p.x
            cy += p.y
            if (p.y < yMin) yMin = p.y
            if (p.y > yMax) yMax = p.y
        }

        cx /= n.toFloat()
        cy /= n.toFloat()

        val bottomThr = yMin + 0.60f * (yMax - yMin)

        var ok = 0
        var okBottom = 0
        var totalBottom = 0

        for (i in 0 until n) {
            val prev = poly[(i - 1 + n) % n]
            val curr = poly[i]
            val next = poly[(i + 1) % n]

            val tx = next.x - prev.x
            val ty = next.y - prev.y
            val norm = kotlin.math.sqrt(tx * tx + ty * ty).coerceAtLeast(1e-6f)

            val nx = -ty / norm
            val ny = tx / norm

            val xA = curr.x + nx * 4f
            val yA = curr.y + ny * 4f
            val xB = curr.x - nx * 4f
            val yB = curr.y - ny * 4f

            val dA = (xA - cx) * (xA - cx) + (yA - cy) * (yA - cy)
            val dB = (xB - cx) * (xB - cx) + (yB - cy) * (yB - cy)

            val xOut = if (dA >= dB) xA else xB
            val yOut = if (dA >= dB) yA else yB

            val x = xOut.toInt()
            val y = yOut.toInt()

            val isBottom = curr.y >= bottomThr
            if (isBottom) totalBottom++

            if (x !in 0 until w || y !in 0 until h) continue

            val idx = y * w + x

            if (mask != null && (mask[idx].toInt() and 0xFF) != 0) continue

            if ((curr.x < midlineX && x > midlineX) ||
                (curr.x > midlineX && x < midlineX)
            ) continue

            val e = edge[idx].toInt() and 0xFF
            if (e > 0) {
                ok++
                if (isBottom) okBottom++
            }
        }

        val support = ok.toFloat() / n.toFloat().coerceAtLeast(1f)
        val supportBottom = if (totalBottom > 0) {
            okBottom.toFloat() / totalBottom.toFloat()
        } else {
            0f
        }

        return ProbeQuickResult3250(
            supportFrac = support,
            supportBottomFrac = supportBottom
        )
    }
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

      // ROI exacto del detector: mismo cruce nasal que luego usa detectFitAndRefine3250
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
                    debugSaveToGallery3250 = true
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
                    debugSaveToGallery3250 = true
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
logPreDetectorAudit3250(
    stillW3250 = stillBmp.width,
    stillH3250 = stillBmp.height,
    roiRect3250 = roiOdEdgeGlobal3250,
    eyeLabel3250 = "OD",
    pupilGlobal3250 = pm.pupilOdForRoi,
    polyGlobal3250 = packOd?.polylineGlobal3250,
    edgeNonZero3250 = edgePackOd3250.nonZeroPost3250,
    edgeW3250 = edgePackOd3250.w3250,
    edgeH3250 = edgePackOd3250.h3250
)

logPreDetectorAudit3250(
    stillW3250 = stillBmp.width,
    stillH3250 = stillBmp.height,
    roiRect3250 = roiOiEdgeGlobal3250,
    eyeLabel3250 = "OI",
    pupilGlobal3250 = pm.pupilOiForRoi,
    polyGlobal3250 = packOi?.polylineGlobal3250,
    edgeNonZero3250 = edgePackOi3250.nonZeroPost3250,
    edgeW3250 = edgePackOi3250.w3250,
    edgeH3250 = edgePackOi3250.h3250
)
        var semOd3250: com.dg.precaldnp.vision.FaceParseMasks3250? = null
var semOi3250: com.dg.precaldnp.vision.FaceParseMasks3250? = null

try {
    val semStartMs3250 = System.currentTimeMillis()
    val parser3250 = BiSeNetFaceParser3250(ctx)

    try {
        semOd3250 = parser3250.parseGrayRoi3250(
            grayRoiU83250 = edgePackOd3250.grayU83250,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250
        )

        semOi3250 = parser3250.parseGrayRoi3250(
            grayRoiU83250 = edgePackOi3250.grayU83250,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250
        )

        val semElapsedMs3250 = System.currentTimeMillis() - semStartMs3250

        val od3250 = semOd3250
        val oi3250 = semOi3250

        if (od3250 != null) {
            Log.d(
                TAG,
                "BISENET3250[OD] ok=true w=${od3250.w3250} h=${od3250.h3250} " +
                        "skinNZ=${countNzU83250(od3250.skinU83250)} " +
                        "eyeglassNZ=${countNzU83250(od3250.eyeglassU83250)} " +
                        "elapsedMs=$semElapsedMs3250"
            )

            if (DEBUG_BISENET_MASK_DUMPS_3250) saveDebugEdgeU83250(
                ctx = ctx,
                edgeU83250 = od3250.skinU83250,
                w3250 = od3250.w3250,
                h3250 = od3250.h3250,
                name3250 = "BISENET3250_OD_MASK_SKIN"
            )

            if (DEBUG_BISENET_MASK_DUMPS_3250) saveDebugEdgeU83250(
                ctx = ctx,
                edgeU83250 = od3250.eyeglassU83250,
                w3250 = od3250.w3250,
                h3250 = od3250.h3250,
                name3250 = "BISENET3250_OD_MASK_EYEGLASS"
            )
        }

        if (oi3250 != null) {
            Log.d(
                TAG,
                "BISENET3250[OI] ok=true w=${oi3250.w3250} h=${oi3250.h3250} " +
                        "skinNZ=${countNzU83250(oi3250.skinU83250)} " +
                        "eyeglassNZ=${countNzU83250(oi3250.eyeglassU83250)} " +
                        "elapsedMs=$semElapsedMs3250"
            )

            if (DEBUG_BISENET_MASK_DUMPS_3250) saveDebugEdgeU83250(
                ctx = ctx,
                edgeU83250 = oi3250.skinU83250,
                w3250 = oi3250.w3250,
                h3250 = oi3250.h3250,
                name3250 = "BISENET3250_OI_MASK_SKIN"
            )

            if (DEBUG_BISENET_MASK_DUMPS_3250) saveDebugEdgeU83250(
                ctx = ctx,
                edgeU83250 = oi3250.eyeglassU83250,
                w3250 = oi3250.w3250,
                h3250 = oi3250.h3250,
                name3250 = "BISENET3250_OI_MASK_EYEGLASS"
            )
        }
    } finally {
        parser3250.close()
    }
} catch (t: Throwable) {
    Log.e(TAG, "BISENET3250 FAIL", t)
}
        val rawPolysOd3250 = EdgeMapPolylineDebug3250.extractAll3250(
            edgeU8 = edgePackOd3250.edgeRawColdU83250,
            w = edgePackOd3250.w3250,
            h = edgePackOd3250.h3250,
            roiLeft = edgePackOd3250.roiRectGlobal3250.left,
            roiTop = edgePackOd3250.roiRectGlobal3250.top,
            minAreaPx = 1.0,
            minPerimeterPx = 10.0,
            minPoints = 6,
            approxEpsilonPx = 0.0
        )
        val rawPolysOi3250 = EdgeMapPolylineDebug3250.extractAll3250(
            edgeU8 = edgePackOi3250.edgeRawColdU83250,
            w = edgePackOi3250.w3250,
            h = edgePackOi3250.h3250,
            roiLeft = edgePackOi3250.roiRectGlobal3250.left,
            roiTop = edgePackOi3250.roiRectGlobal3250.top,
            minAreaPx = 1.0,
            minPerimeterPx = 10.0,
            minPoints = 6,
            approxEpsilonPx = 0.0
        )

        val semSourcePolysOd3250 = EdgeMapPolylineDebug3250.extractAll3250(
            edgeU8 = edgePackOd3250.edgePostU83250,
            w = edgePackOd3250.w3250,
            h = edgePackOd3250.h3250,
            roiLeft = edgePackOd3250.roiRectGlobal3250.left,
            roiTop = edgePackOd3250.roiRectGlobal3250.top,
            minAreaPx = 1.0,
            minPerimeterPx = 10.0,
            minPoints = 6,
            approxEpsilonPx = 0.0
        )

        val semSourcePolysOi3250 = EdgeMapPolylineDebug3250.extractAll3250(
            edgeU8 = edgePackOi3250.edgePostU83250,
            w = edgePackOi3250.w3250,
            h = edgePackOi3250.h3250,
            roiLeft = edgePackOi3250.roiRectGlobal3250.left,
            roiTop = edgePackOi3250.roiRectGlobal3250.top,
            minAreaPx = 1.0,
            minPerimeterPx = 10.0,
            minPoints = 6,
            approxEpsilonPx = 0.0
        )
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

val semPriorOd3250 =
    com.dg.precaldnp.vision.SemanticPolylinePrior3250.filter3250(
        eyeLabel3250 = "OD",
        polylines3250 = semSourcePolysOd3250.polylines,
        pointsOf3250 = { it.pointsLocal },
        w3250 = edgePackOd3250.w3250,
        h3250 = edgePackOd3250.h3250,
        skinU83250 = semOd3250?.skinU83250,
        eyeglassU83250 = semOd3250?.eyeglassU83250,
        filPtsLocal3250 = filPtsOdLocalForSemantic3250
    )

val semPriorOi3250 =
    com.dg.precaldnp.vision.SemanticPolylinePrior3250.filter3250(
        eyeLabel3250 = "OI",
        polylines3250 = semSourcePolysOi3250.polylines,
        pointsOf3250 = { it.pointsLocal },
        w3250 = edgePackOi3250.w3250,
        h3250 = edgePackOi3250.h3250,
        skinU83250 = semOi3250?.skinU83250,
        eyeglassU83250 = semOi3250?.eyeglassU83250,
        filPtsLocal3250 = filPtsOiLocalForSemantic3250
    )

val arcSourcePolysOd3250 = limitTopCandidatePolylines3250(
    eyeLabel3250 = "OD",
    input3250 = semPriorOd3250.polylines3250
)
val arcSourcePolysOi3250 = limitTopCandidatePolylines3250(
    eyeLabel3250 = "OI",
    input3250 = semPriorOi3250.polylines3250
)

Log.d(TAG, "DEBUG_DUMPS3250 edge=$DEBUG_EDGE_DUMPS_3250 preAllpoly=$DEBUG_PRE_ALLPOLY_DUMPS_3250 pupilFil=$DEBUG_PUPILFIL_POLY_DUMPS_3250 semMasks=$DEBUG_SEM_PRIOR_MASK_DUMPS_3250 bisenetMasks=$DEBUG_BISENET_MASK_DUMPS_3250 arcGrayFit=$DEBUG_ARCFIL_GRAY_FIT_DUMP_3250")

Log.d(
    TAG,
    "SEM_PRIOR3250_SOURCE3250[OD] preHardRaw=${rawPolysOd3250.polylines.size} preAnatomyRaw=${semSourcePolysOd3250.polylines.size}"
)
Log.d(
    TAG,
    "SEM_PRIOR3250_SOURCE3250[OI] preHardRaw=${rawPolysOi3250.polylines.size} preAnatomyRaw=${semSourcePolysOi3250.polylines.size}"
)

Log.d(
    TAG,
    "SEM_PRIOR3250[OD] raw=${semPriorOd3250.rawCount3250} keep=${semPriorOd3250.keepCount3250} " +
            "dropSkin=${semPriorOd3250.dropSkinCount3250} fallback=${semPriorOd3250.fallback3250} " +
            "reason=${semPriorOd3250.reason3250}"
)

Log.d(
    TAG,
    "SEM_PRIOR3250[OI] raw=${semPriorOi3250.rawCount3250} keep=${semPriorOi3250.keepCount3250} " +
            "dropSkin=${semPriorOi3250.dropSkinCount3250} fallback=${semPriorOi3250.fallback3250} " +
            "reason=${semPriorOi3250.reason3250}"
)

if (DEBUG_SEM_PRIOR_MASK_DUMPS_3250) saveDebugEdgeU83250(
    ctx = ctx,
    edgeU83250 = semPriorOd3250.skinOnlyU83250,
    w3250 = edgePackOd3250.w3250,
    h3250 = edgePackOd3250.h3250,
    name3250 = "SEM_PRIOR3250_OD_01_SKIN_ONLY"
)

if (DEBUG_SEM_PRIOR_MASK_DUMPS_3250) saveDebugEdgeU83250(
    ctx = ctx,
    edgeU83250 = semPriorOd3250.eyeglassProtectU83250,
    w3250 = edgePackOd3250.w3250,
    h3250 = edgePackOd3250.h3250,
    name3250 = "SEM_PRIOR3250_OD_02_EYEGLASS_PROTECT"
)

if (DEBUG_SEM_PRIOR_MASK_DUMPS_3250) saveDebugEdgeU83250(
    ctx = ctx,
    edgeU83250 = semPriorOi3250.skinOnlyU83250,
    w3250 = edgePackOi3250.w3250,
    h3250 = edgePackOi3250.h3250,
    name3250 = "SEM_PRIOR3250_OI_01_SKIN_ONLY"
)

if (DEBUG_SEM_PRIOR_MASK_DUMPS_3250) saveDebugEdgeU83250(
    ctx = ctx,
    edgeU83250 = semPriorOi3250.eyeglassProtectU83250,
    w3250 = edgePackOi3250.w3250,
    h3250 = edgePackOi3250.h3250,
    name3250 = "SEM_PRIOR3250_OI_02_EYEGLASS_PROTECT"
)
        if (DEBUG_PUPILFIL_POLY_DUMPS_3250) EdgeMapPolylineDebugRenderer3250.dump3250(
            context = ctx,
            edgeU8 = edgePackOd3250.edgeRawColdU83250,
            w = edgePackOd3250.w3250,
            h = edgePackOd3250.h3250,
            result = EdgeMapPolylineDebug3250.Result3250(
                polylines = arcSourcePolysOd3250,
                width = edgePackOd3250.w3250,
                height = edgePackOd3250.h3250
            ),
            name = "SEM_PRIOR_OD_03_POLYS",
            drawIndex = true,
            maxItemsToLog = 0
        )

        if (DEBUG_PUPILFIL_POLY_DUMPS_3250) EdgeMapPolylineDebugRenderer3250.dump3250(
            context = ctx,
            edgeU8 = edgePackOi3250.edgeRawColdU83250,
            w = edgePackOi3250.w3250,
            h = edgePackOi3250.h3250,
            result = EdgeMapPolylineDebug3250.Result3250(
                polylines = arcSourcePolysOi3250,
                width = edgePackOi3250.w3250,
                height = edgePackOi3250.h3250
            ),
            name = "SEM_PRIOR_OI_03_POLYS",
            drawIndex = true,
            maxItemsToLog = 0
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

        val anatomyCurvesOdLocal3250 = buildAnatomyCurvesForRoi3250(
            iris3250 = iris,
            roiLeft3250 = edgePackOd3250.roiRectGlobal3250.left,
            roiTop3250 = edgePackOd3250.roiRectGlobal3250.top
        )

        val anatomyCurvesOiLocal3250 = buildAnatomyCurvesForRoi3250(
            iris3250 = iris,
            roiLeft3250 = edgePackOi3250.roiRectGlobal3250.left,
            roiTop3250 = edgePackOi3250.roiRectGlobal3250.top
        )
        if (DEBUG_PUPILFIL_POLY_DUMPS_3250) dumpPupilFilPolylinesPlusAnatomy3250(
            ctx = ctx,
            eyeLabel3250 = "OD",
            edgeU83250 = edgePackOd3250.edgeRawColdU83250,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250,
     	rawPolys3250 = arcSourcePolysOd3250,
            anatomyMaskRoiU83250 = edgePackOd3250.vetoMaskU83250,
            anatomyCurvesLocal3250 = anatomyCurvesOdLocal3250,
            filLocal3250 = filOdLocal3250,
            pupilLocal3250 = pupilOdLocal3250,
            dumpName3250 = "PUPILFIL_OD_03A_POLYLINES_PLUS_ANATOMY"
        )

        if (DEBUG_PUPILFIL_POLY_DUMPS_3250) dumpPupilFilPolylinesPlusAnatomy3250(
            ctx = ctx,
            eyeLabel3250 = "OI",
            edgeU83250 = edgePackOi3250.edgeRawColdU83250,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250,
        rawPolys3250 = arcSourcePolysOi3250,
            anatomyMaskRoiU83250 = edgePackOi3250.vetoMaskU83250,
            anatomyCurvesLocal3250 = anatomyCurvesOiLocal3250,
            filLocal3250 = filOiLocal3250,
            pupilLocal3250 = pupilOiLocal3250,
            dumpName3250 = "PUPILFIL_OI_03A_POLYLINES_PLUS_ANATOMY"
        )

        val filPriorMatchOd3250 = FilPriorMatch3250.matchByTranslation3250(
            FilPriorMatch3250.Input3250(
                eyeLabel3250 = "OD",
                filPriorLocal3250 = filOdLocal3250,
                observedPolylines3250 = arcSourcePolysOd3250,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250
            )
        )
        val filPriorMatchOi3250 = FilPriorMatch3250.matchByTranslation3250(
            FilPriorMatch3250.Input3250(
                eyeLabel3250 = "OI",
                filPriorLocal3250 = filOiLocal3250,
                observedPolylines3250 = arcSourcePolysOi3250,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250
            )
        )
        Log.d(
            TAG,
            "FIL_PRIOR_MATCH3250[OD] dx=${filPriorMatchOd3250.dx3250} dy=${filPriorMatchOd3250.dy3250} scoreBefore=${filPriorMatchOd3250.scoreBefore3250} scoreAfter=${filPriorMatchOd3250.scoreAfter3250} accepted=${filPriorMatchOd3250.accepted3250}"
        )
        Log.d(
            TAG,
            "FIL_PRIOR_MATCH3250[OI] dx=${filPriorMatchOi3250.dx3250} dy=${filPriorMatchOi3250.dy3250} scoreBefore=${filPriorMatchOi3250.scoreBefore3250} scoreAfter=${filPriorMatchOi3250.scoreAfter3250} accepted=${filPriorMatchOi3250.accepted3250}"
        )
        if (DEBUG_PUPILFIL_POLY_DUMPS_3250) dumpPupilFilPriorMatch3250(
            ctx = ctx,
            edgeU83250 = edgePackOd3250.edgeRawColdU83250,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250,
            rawPolys3250 = arcSourcePolysOd3250,
            anatomyCurvesLocal3250 = anatomyCurvesOdLocal3250,
            filPriorLocal3250 = filOdLocal3250,
            filReanchoredLocal3250 = filPriorMatchOd3250.filReanchoredLocal3250,
            pupilLocal3250 = pupilOdLocal3250,
            dumpName3250 = "PUPILFIL_OD_03B_FIL_PRIOR_MATCH"
        )
        if (DEBUG_PUPILFIL_POLY_DUMPS_3250) dumpPupilFilPriorMatch3250(
            ctx = ctx,
            edgeU83250 = edgePackOi3250.edgeRawColdU83250,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250,
            rawPolys3250 = arcSourcePolysOi3250,
            anatomyCurvesLocal3250 = anatomyCurvesOiLocal3250,
            filPriorLocal3250 = filOiLocal3250,
            filReanchoredLocal3250 = filPriorMatchOi3250.filReanchoredLocal3250,
            pupilLocal3250 = pupilOiLocal3250,
            dumpName3250 = "PUPILFIL_OI_03B_FIL_PRIOR_MATCH"
        )

        val polyArcFitOdStartMs3250 = System.currentTimeMillis()
        val polyArcFitOd3250 = PolyArcFilFit3250.fit3250(
            PolyArcFilFit3250.Input3250(
                filLocal3250 = filOdLocal3250,
                observedPolys3250 = arcSourcePolysOd3250,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                isLeftEyeInPhoto3250 = pm.pupilOdForRoi.x < roiSrc.midXBridgeGlobal3250,
                seedDx3250 = filPriorMatchOd3250.dx3250,
                seedDy3250 = filPriorMatchOd3250.dy3250,
                seedAccepted3250 = filPriorMatchOd3250.accepted3250
            )
        )
        val polyArcFitOdElapsedMs3250 = System.currentTimeMillis() - polyArcFitOdStartMs3250
        val polyArcFitOiStartMs3250 = System.currentTimeMillis()
        val polyArcFitOi3250 = PolyArcFilFit3250.fit3250(
            PolyArcFilFit3250.Input3250(
                filLocal3250 = filOiLocal3250,
                observedPolys3250 = arcSourcePolysOi3250,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                isLeftEyeInPhoto3250 = pm.pupilOiForRoi.x < roiSrc.midXBridgeGlobal3250,
                seedDx3250 = filPriorMatchOi3250.dx3250,
                seedDy3250 = filPriorMatchOi3250.dy3250,
                seedAccepted3250 = filPriorMatchOi3250.accepted3250
            )
        )
        val polyArcFitOiElapsedMs3250 = System.currentTimeMillis() - polyArcFitOiStartMs3250
        val polyArcFitSupportPtsOd3250 = arcSourcePolysOd3250.sumOf { it.pointsLocal.size }
        val polyArcFitSupportPtsOi3250 = arcSourcePolysOi3250.sumOf { it.pointsLocal.size }
        Log.d(TAG, "POLY_ARC_FIL_FIT3250[OD] sourcePolys=semPriorTop20 used=${arcSourcePolysOd3250.size} raw=${rawPolysOd3250.polylines.size} filPts=${filOdLocal3250.size} seedDx=${filPriorMatchOd3250.dx3250} seedDy=${filPriorMatchOd3250.dy3250} seedAccepted=${filPriorMatchOd3250.accepted3250} supportPts=${polyArcFitSupportPtsOd3250} elapsedMs=${polyArcFitOdElapsedMs3250} dx=${polyArcFitOd3250.dx3250} dy=${polyArcFitOd3250.dy3250} theta=${polyArcFitOd3250.thetaDeg3250} global=${polyArcFitOd3250.supportGlobal3250} top=${polyArcFitOd3250.supportTop3250} bottom=${polyArcFitOd3250.supportBottom3250} nasal=${polyArcFitOd3250.supportNasal3250} temporal=${polyArcFitOd3250.supportTemporal3250} median=${polyArcFitOd3250.medianDist3250} p90=${polyArcFitOd3250.p90Dist3250} maxGap=${polyArcFitOd3250.maxGapDeg3250} accepted=${polyArcFitOd3250.accepted3250} partial=${polyArcFitOd3250.partial3250} reason=${polyArcFitOd3250.reason3250}")
        Log.d(TAG, "POLY_ARC_FIL_FIT3250[OI] sourcePolys=semPriorTop20 used=${arcSourcePolysOi3250.size} raw=${rawPolysOi3250.polylines.size} filPts=${filOiLocal3250.size} seedDx=${filPriorMatchOi3250.dx3250} seedDy=${filPriorMatchOi3250.dy3250} seedAccepted=${filPriorMatchOi3250.accepted3250} supportPts=${polyArcFitSupportPtsOi3250} elapsedMs=${polyArcFitOiElapsedMs3250} dx=${polyArcFitOi3250.dx3250} dy=${polyArcFitOi3250.dy3250} theta=${polyArcFitOi3250.thetaDeg3250} global=${polyArcFitOi3250.supportGlobal3250} top=${polyArcFitOi3250.supportTop3250} bottom=${polyArcFitOi3250.supportBottom3250} nasal=${polyArcFitOi3250.supportNasal3250} temporal=${polyArcFitOi3250.supportTemporal3250} median=${polyArcFitOi3250.medianDist3250} p90=${polyArcFitOi3250.p90Dist3250} maxGap=${polyArcFitOi3250.maxGapDeg3250} accepted=${polyArcFitOi3250.accepted3250} partial=${polyArcFitOi3250.partial3250} reason=${polyArcFitOi3250.reason3250}")

        if (DEBUG_PUPILFIL_POLY_DUMPS_3250) dumpPupilFilPolyArcFit3250(
            ctx = ctx,
            edgeU83250 = edgePackOd3250.edgeRawColdU83250,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250,
            rawPolys3250 = arcSourcePolysOd3250,
            anatomyCurvesLocal3250 = anatomyCurvesOdLocal3250,
            filPriorLocal3250 = filOdLocal3250,
            fitResult3250 = polyArcFitOd3250,
            pupilLocal3250 = pupilOdLocal3250,
            dumpName3250 = "PUPILFIL_OD_03C_POLY_ARC_FIL_FIT"
        )
        if (DEBUG_PUPILFIL_POLY_DUMPS_3250) dumpPupilFilPolyArcFit3250(
            ctx = ctx,
            edgeU83250 = edgePackOi3250.edgeRawColdU83250,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250,
            rawPolys3250 = arcSourcePolysOi3250,
            anatomyCurvesLocal3250 = anatomyCurvesOiLocal3250,
            filPriorLocal3250 = filOiLocal3250,
            fitResult3250 = polyArcFitOi3250,
            pupilLocal3250 = pupilOiLocal3250,
            dumpName3250 = "PUPILFIL_OI_03C_POLY_ARC_FIL_FIT"
        )

        val pupilFilOd3250 = PupilFilStage3250.runPupilFilMatch3250(
            PupilFilStage3250.PupilFilInput3250(
                eyeLabel3250 = "OD",
                rawPolylines3250 = arcSourcePolysOd3250,
                anatomyCurvesLocal3250 = anatomyCurvesOdLocal3250,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                pupilLocal = pupilOdLocal3250,
                pupilGlobal = pm.pupilOdForRoi,
                filPolylineLocal3250 = filOdLocal3250
            )
        )
        val pupilFilOi3250 = PupilFilStage3250.runPupilFilMatch3250(
            PupilFilStage3250.PupilFilInput3250(
                eyeLabel3250 = "OI",
                rawPolylines3250 = arcSourcePolysOi3250,
                anatomyCurvesLocal3250 = anatomyCurvesOiLocal3250,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                pupilLocal = pupilOiLocal3250,
                pupilGlobal = pm.pupilOiForRoi,
                filPolylineLocal3250 = filOiLocal3250
            )
        )

        Log.d(TAG, "PUPILFIL_AUDIT_V0_3250[OD] rawPolys=${arcSourcePolysOd3250.size} cleanPolys=${pupilFilOd3250.cleanPolys3250.size} rejectedPolys=${pupilFilOd3250.rejectedPolys3250.size} supportPoints=${pupilFilOd3250.supportPoints3250} medianDistAll=${pupilFilOd3250.medianDist} medianDistSupport=${pupilFilOd3250.medianDistSupport3250} nearFilFrac=${pupilFilOd3250.nearFilFrac3250} centroidDx=${pupilFilOd3250.centroidDxFromPupil3250} centroidDy=${pupilFilOd3250.centroidDyFromPupil3250} scoreFinal=${pupilFilOd3250.scoreFinal} reason=${pupilFilOd3250.centroidReason3250}")
        Log.d(TAG, "PUPILFIL_AUDIT_V0_3250[OI] rawPolys=${arcSourcePolysOi3250.size} cleanPolys=${pupilFilOi3250.cleanPolys3250.size} rejectedPolys=${pupilFilOi3250.rejectedPolys3250.size} supportPoints=${pupilFilOi3250.supportPoints3250} medianDistAll=${pupilFilOi3250.medianDist} medianDistSupport=${pupilFilOi3250.medianDistSupport3250} nearFilFrac=${pupilFilOi3250.nearFilFrac3250} centroidDx=${pupilFilOi3250.centroidDxFromPupil3250} centroidDy=${pupilFilOi3250.centroidDyFromPupil3250} scoreFinal=${pupilFilOi3250.scoreFinal} reason=${pupilFilOi3250.centroidReason3250}")
        val arcFilOd3250 = ArcFilDetector3250.evaluate3250(
            ArcFilDetector3250.ArcFilInput3250(
                cleanPolys3250 = pupilFilOd3250.cleanPolys3250,
                supportPoints3250 = pupilFilOd3250.supportPointsLocal3250,
                filPolylineLocal3250 = filOdLocal3250,
                pupilLocal3250 = pupilOdLocal3250,
                pxPerMmSeed3250 = roiSrc.pxPerMmGuessFace
            )
        )

        val arcFilOi3250 = ArcFilDetector3250.evaluate3250(
            ArcFilDetector3250.ArcFilInput3250(
                cleanPolys3250 = pupilFilOi3250.cleanPolys3250,
                supportPoints3250 = pupilFilOi3250.supportPointsLocal3250,
                filPolylineLocal3250 = filOiLocal3250,
                pupilLocal3250 = pupilOiLocal3250,
                pxPerMmSeed3250 = roiSrc.pxPerMmGuessFace
            )
        )

        Log.d(
            TAG,
            "ARCFIL3250[OD] sourcePolys=semPriorTop20 used=${arcSourcePolysOd3250.size} raw=${rawPolysOd3250.polylines.size} " +
                "segmentsAfterSplit=${pupilFilOd3250.anatomyCleanSegments3250.size} " +
                "cleanPolys=${pupilFilOd3250.cleanPolys3250.size} " +
                "supportPoints=${pupilFilOd3250.supportPoints3250} " +
                "coverage=${arcFilOd3250.coverage3250} " +
                "medianDist=${arcFilOd3250.medianDist3250} " +
                "p90Dist=${arcFilOd3250.p90Dist3250} " +
                "dx=${arcFilOd3250.dx3250} " +
                "dy=${arcFilOd3250.dy3250} " +
                "scale=${arcFilOd3250.scale3250} " +
                "rot=${arcFilOd3250.rotation3250} " +
                "score=${arcFilOd3250.score3250} " +
                "valid=${arcFilOd3250.valid3250} " +
                "reason=${arcFilOd3250.reason3250}"
        )

        Log.d(
            TAG,
            "ARCFIL3250[OI] sourcePolys=semPriorTop20 used=${arcSourcePolysOi3250.size} raw=${rawPolysOi3250.polylines.size} " +
                "segmentsAfterSplit=${pupilFilOi3250.anatomyCleanSegments3250.size} " +
                "cleanPolys=${pupilFilOi3250.cleanPolys3250.size} " +
                "supportPoints=${pupilFilOi3250.supportPoints3250} " +
                "coverage=${arcFilOi3250.coverage3250} " +
                "medianDist=${arcFilOi3250.medianDist3250} " +
                "p90Dist=${arcFilOi3250.p90Dist3250} " +
                "dx=${arcFilOi3250.dx3250} " +
                "dy=${arcFilOi3250.dy3250} " +
                "scale=${arcFilOi3250.scale3250} " +
                "rot=${arcFilOi3250.rotation3250} " +
                "score=${arcFilOi3250.score3250} " +
                "valid=${arcFilOi3250.valid3250} " +
                "reason=${arcFilOi3250.reason3250}"
        )
        if (DEBUG_ARCFIL_GRAY_FIT_DUMP_3250) {
            dumpArcFilGrayFit3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOd3250.grayU83250,
                roiW3250 = edgePackOd3250.w3250,
                roiH3250 = edgePackOd3250.h3250,
                filLocal3250 = filOdLocal3250,
                arcFil3250 = arcFilOd3250,
                pupilLocal3250 = pupilOdLocal3250,
                name3250 = "ARCFIL3250_OD_GRAY_FIT"
            )
            dumpArcFilGrayFit3250(
                ctx = ctx,
                grayRoiU83250 = edgePackOi3250.grayU83250,
                roiW3250 = edgePackOi3250.w3250,
                roiH3250 = edgePackOi3250.h3250,
                filLocal3250 = filOiLocal3250,
                arcFil3250 = arcFilOi3250,
                pupilLocal3250 = pupilOiLocal3250,
                name3250 = "ARCFIL3250_OI_GRAY_FIT"
            )
        }

        if (DEBUG_PUPILFIL_POLY_DUMPS_3250) EdgeMapPolylineDebugRenderer3250.dump3250(
            context = ctx,
            edgeU8 = edgePackOd3250.edgeRawColdU83250,
            w = edgePackOd3250.w3250,
            h = edgePackOd3250.h3250,
            result = EdgeMapPolylineDebug3250.Result3250(
                polylines = pupilFilOd3250.cleanPolys3250,
                width = edgePackOd3250.w3250,
                height = edgePackOd3250.h3250
            ),
            name = "ARCFIL_OD_04_FIT",
            drawIndex = true,
            maxItemsToLog = 0
        )

        if (DEBUG_PUPILFIL_POLY_DUMPS_3250) EdgeMapPolylineDebugRenderer3250.dump3250(
            context = ctx,
            edgeU8 = edgePackOi3250.edgeRawColdU83250,
            w = edgePackOi3250.w3250,
            h = edgePackOi3250.h3250,
            result = EdgeMapPolylineDebug3250.Result3250(
                polylines = pupilFilOi3250.cleanPolys3250,
                width = edgePackOi3250.w3250,
                height = edgePackOi3250.h3250
            ),
            name = "ARCFIL_OI_04_FIT",
            drawIndex = true,
            maxItemsToLog = 0
        )

        val rimBarrierOd3250 = buildRawPolylineBarrierMask3250(
            polys3250 = arcSourcePolysOd3250,
            w3250 = edgePackOd3250.w3250,
            h3250 = edgePackOd3250.h3250
        )
        val rimBarrierOi3250 = buildRawPolylineBarrierMask3250(
            polys3250 = arcSourcePolysOi3250,
            w3250 = edgePackOi3250.w3250,
            h3250 = edgePackOi3250.h3250
        )

        val rimSafeAnatomyMaskOd3250 = andMaskU83250(
            edgePackOd3250.vetoMaskU83250,
            invertMaskU83250(rimBarrierOd3250)
        )
        val rimSafeAnatomyMaskOi3250 = andMaskU83250(
            edgePackOi3250.vetoMaskU83250,
            invertMaskU83250(rimBarrierOi3250)
        )

        val detectorInputOd3250 = applyMaskZeroU83250(
            srcU83250 = edgePackOd3250.edgePostU83250,
            maskU83250 = rimSafeAnatomyMaskOd3250
        )
        val detectorInputOi3250 = applyMaskZeroU83250(
            srcU83250 = edgePackOi3250.edgePostU83250,
            maskU83250 = rimSafeAnatomyMaskOi3250
        )

// Componemos FULL solo para no tocar detectFitAndRefine3250 hoy.
// Lo que entra al detector sigue siendo un input censurado por anatomía segura por ROI.

        val edgeFullU8 = ByteArray(nFullL.toInt())
        val hScoreFullU8 = ByteArray(nFullL.toInt())
        val vScoreFullU8 = ByteArray(nFullL.toInt())
        val dirFullU8 = ByteArray(nFullL.toInt()) { 0xFF.toByte() }

        blitRoiIntoFullU83250(
            dstFull = edgeFullU8,
            wFull = w,
            hFull = h,
            roiGlobal = edgePackOd3250.roiRectGlobal3250,
            srcRoi = detectorInputOd3250,
            wRoi = edgePackOd3250.w3250,
            hRoi = edgePackOd3250.h3250
        )
        blitRoiIntoFullU83250(
            dstFull = hScoreFullU8,
            wFull = w,
            hFull = h,
            roiGlobal = edgePackOd3250.roiRectGlobal3250,
            srcRoi = edgePackOd3250.hScoreU83250,
            wRoi = edgePackOd3250.w3250,
            hRoi = edgePackOd3250.h3250
        )
        blitRoiIntoFullU83250(
            dstFull = vScoreFullU8,
            wFull = w,
            hFull = h,
            roiGlobal = edgePackOd3250.roiRectGlobal3250,
            srcRoi = edgePackOd3250.vScoreU83250,
            wRoi = edgePackOd3250.w3250,
            hRoi = edgePackOd3250.h3250
        )
        blitRoiIntoFullU83250(
            dstFull = dirFullU8,
            wFull = w,
            hFull = h,
            roiGlobal = edgePackOd3250.roiRectGlobal3250,
            srcRoi = edgePackOd3250.dirU83250,
            wRoi = edgePackOd3250.w3250,
            hRoi = edgePackOd3250.h3250
        )

        blitRoiIntoFullU83250(
            dstFull = edgeFullU8,
            wFull = w,
            hFull = h,
            roiGlobal = edgePackOi3250.roiRectGlobal3250,
            srcRoi = detectorInputOi3250,
            wRoi = edgePackOi3250.w3250,
            hRoi = edgePackOi3250.h3250
        )
        blitRoiIntoFullU83250(
            dstFull = hScoreFullU8,
            wFull = w,
            hFull = h,
            roiGlobal = edgePackOi3250.roiRectGlobal3250,
            srcRoi = edgePackOi3250.hScoreU83250,
            wRoi = edgePackOi3250.w3250,
            hRoi = edgePackOi3250.h3250
        )
        blitRoiIntoFullU83250(
            dstFull = vScoreFullU8,
            wFull = w,
            hFull = h,
            roiGlobal = edgePackOi3250.roiRectGlobal3250,
            srcRoi = edgePackOi3250.vScoreU83250,
            wRoi = edgePackOi3250.w3250,
            hRoi = edgePackOi3250.h3250
        )
        blitRoiIntoFullU83250(
        dstFull = dirFullU8,
        wFull = w,
        hFull = h,
        roiGlobal = edgePackOi3250.roiRectGlobal3250,
        srcRoi = edgePackOi3250.dirU83250,
        wRoi = edgePackOi3250.w3250,
        hRoi = edgePackOi3250.h3250
        )

        Log.d(
            TAG,
            "EDGE3250 FULL_FROM_ROI odNZ=${edgePackOd3250.nonZeroPost3250} oiNZ=${edgePackOi3250.nonZeroPost3250} fullN=${edgeFullU8.size}"
        )

        val dbgOd3250 = EdgeMapPolylineDebug3250.extractAll3250(
            edgeU8 = edgePackOd3250.edgePostU83250,
            w = edgePackOd3250.w3250,
            h = edgePackOd3250.h3250,
            roiLeft = edgePackOd3250.roiRectGlobal3250.left,
            roiTop = edgePackOd3250.roiRectGlobal3250.top,
            minAreaPx = 1.0,
            minPerimeterPx = 10.0,
            minPoints = 6,
            approxEpsilonPx = 0.0
        )
        val filteredOd3250 = filterRimLikePolylines3250(
            eyeLabel3250 = "OD",
            src3250 = dbgOd3250,
            roiW3250 = edgePackOd3250.w3250,
            roiH3250 = edgePackOd3250.h3250
        )
        if (DEBUG_EDGE_DUMPS_3250) EdgeMapPolylineDebugRenderer3250.dump3250(
            context = ctx,
            edgeU8 = filteredOd3250.filteredEdgeU83250,
            w = edgePackOd3250.w3250,
            h = edgePackOd3250.h3250,
            result = filteredOd3250.result3250,
            name = "EDGE3250_OD_03_filtered_allpoly",
            drawIndex = true,
            maxItemsToLog = 0
        )
        if (DEBUG_EDGE_DUMPS_3250) saveDebugEdgeU83250(
            ctx = ctx,
            edgeU83250 = filteredOd3250.filteredEdgeU83250,
            w3250 = edgePackOd3250.w3250,
            h3250 = edgePackOd3250.h3250,
            name3250 = "EDGE3250_OD_03_filtered_candidate_polyline"
        )

        val topPolyOd3250 = TopPolylineSelector3250.pickTopPolyline3250(
            polys = filteredOd3250.result3250.polylines,
            minPoints = 20
        )

            val topSeedYObservedOd3250 = topPolyOd3250?.let {
            EdgeMapTopGuide3250.meanY3250(it.pointsLocal)
        }

        Log.d(
            TAG,
            "TOPPOLY OD pts=${topPolyOd3250?.pointCount} seedY=$topSeedYObservedOd3250 bbox=${topPolyOd3250?.bboxLocal}"
        )

	logTopPolylines3250("OD_PRE", dbgOd3250, topPolyOd3250, topN3250 = 5)

if (DEBUG_PRE_ALLPOLY_DUMPS_3250) EdgeMapPolylineDebugRenderer3250.dump3250(
    context = ctx,
    edgeU8 = edgePackOd3250.edgePostU83250,
    w = edgePackOd3250.w3250,
    h = edgePackOd3250.h3250,
    result = dbgOd3250,
    name = "${orderId3250}_OD_PRE_ALLPOLY3250",
    drawIndex = true,
    maxItemsToLog = 0
)

        val dbgOi3250 = EdgeMapPolylineDebug3250.extractAll3250(
            edgeU8 = edgePackOi3250.edgePostU83250,
            w = edgePackOi3250.w3250,
            h = edgePackOi3250.h3250,
            roiLeft = edgePackOi3250.roiRectGlobal3250.left,
            roiTop = edgePackOi3250.roiRectGlobal3250.top,
            minAreaPx = 1.0,
            minPerimeterPx = 10.0,
            minPoints = 6,
            approxEpsilonPx = 0.0
        )
        val filteredOi3250 = filterRimLikePolylines3250(
            eyeLabel3250 = "OI",
            src3250 = dbgOi3250,
            roiW3250 = edgePackOi3250.w3250,
            roiH3250 = edgePackOi3250.h3250
        )
        if (DEBUG_EDGE_DUMPS_3250) EdgeMapPolylineDebugRenderer3250.dump3250(
            context = ctx,
            edgeU8 = filteredOi3250.filteredEdgeU83250,
            w = edgePackOi3250.w3250,
            h = edgePackOi3250.h3250,
            result = filteredOi3250.result3250,
            name = "EDGE3250_OI_03_filtered_allpoly",
            drawIndex = true,
            maxItemsToLog = 0
        )
        if (DEBUG_EDGE_DUMPS_3250) saveDebugEdgeU83250(
            ctx = ctx,
            edgeU83250 = filteredOi3250.filteredEdgeU83250,
            w3250 = edgePackOi3250.w3250,
            h3250 = edgePackOi3250.h3250,
            name3250 = "EDGE3250_OI_03_filtered_candidate_polyline"
        )

        val topPolyOi3250 = TopPolylineSelector3250.pickTopPolyline3250(
            polys = filteredOi3250.result3250.polylines,
            minPoints = 20
        )

        val topSeedYObservedOi3250 = topPolyOi3250?.let {
            EdgeMapTopGuide3250.meanY3250(it.pointsLocal)
        }

        Log.d(
            TAG,
            "TOPPOLY OI pts=${topPolyOi3250?.pointCount} seedY=$topSeedYObservedOi3250 bbox=${topPolyOi3250?.bboxLocal}"
        )

logTopPolylines3250("OI_PRE", dbgOi3250, topPolyOi3250, topN3250 = 5)

if (DEBUG_PRE_ALLPOLY_DUMPS_3250) EdgeMapPolylineDebugRenderer3250.dump3250(
    context = ctx,
    edgeU8 = edgePackOi3250.edgePostU83250,
    w = edgePackOi3250.w3250,
    h = edgePackOi3250.h3250,
    result = dbgOi3250,
    name = "${orderId3250}_OI_PRE_ALLPOLY3250",
    drawIndex = true,
    maxItemsToLog = 0
)
        val probeOd = packOd?.let {
            probeFromPolyline3250(
                poly = it.polylineGlobal3250,
                midlineX = roiSrc.midXBridgeGlobal3250,
                mask = hardAnatomyVetoMask3250,
                edge = edgeFullU8,
                w = stillBmp.width,
                h = stillBmp.height
            )
                }

        val probeOi = packOi?.let {
            probeFromPolyline3250(
                poly = it.polylineGlobal3250,
                midlineX = roiSrc.midXBridgeGlobal3250,
                mask = hardAnatomyVetoMask3250,
                edge = edgeFullU8,
                w = stillBmp.width,
                h = stillBmp.height
            )
        }

        Log.d(TAG, "PROBE OD support=${probeOd?.supportFrac} bottom=${probeOd?.supportBottomFrac}")
        Log.d(TAG, "PROBE OI support=${probeOi?.supportFrac} bottom=${probeOi?.supportBottomFrac}")

// 7) RimDetector + ArcFit siguen consumiendo FULL compuesto por ahora
        val fit = detectFitAndRefine3250(
            ctx = ctx,
            stillBmp = stillBmp,
            rimSrcBmp = roiSrc.rimSrcBmp,
            roiSrc = roiSrc,
            pm = pm,
            iris = iris,
            filHboxMm = filHboxMm,
            filVboxMm = filVboxMm,
            filOdMm = filOdMm,
            filOiMm = filOiMm,
            filOverInnerMmPerSide = filOverInnerMmPerSide,
            probeOd3250 = probeOd,
            probeOi3250 = probeOi,
            edgemapfullu83250 = edgeFullU8,
            hscorefullu83250 = hScoreFullU8,
            vscorefullu83250 = vScoreFullU8,
            dirfullu83250 = dirFullU8,
            maskFull3250 = hardAnatomyVetoMask3250,
            saveEdgeArcfitDebugToGallery3250 = saveEdgeArcfitDebugToGallery3250,
            stage = stage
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

    private fun buildRawPolylineBarrierMask3250(
        polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        w3250: Int,
        h3250: Int
    ): ByteArray {
        if (w3250 <= 0 || h3250 <= 0) return ByteArray(0)
        val mask3250 = ByteArray(w3250 * h3250)
        for (poly3250 in polys3250) {
            for (p3250 in poly3250.pointsLocal) {
                val x3250 = p3250.x.toInt().coerceIn(0, w3250 - 1)
                val y3250 = p3250.y.toInt().coerceIn(0, h3250 - 1)
                mask3250[y3250 * w3250 + x3250] = MASK_ON
            }
        }
        return mask3250
    }

    private fun invertMaskU83250(src3250: ByteArray): ByteArray {
        val out3250 = ByteArray(src3250.size)
        for (i3250 in src3250.indices) {
            out3250[i3250] = if ((src3250[i3250].toInt() and 0xFF) != 0) 0 else MASK_ON
        }
        return out3250
    }

    private fun andMaskU83250(a3250: ByteArray?, b3250: ByteArray?): ByteArray? {
        if (a3250 == null || b3250 == null || a3250.size != b3250.size) return null
        val out3250 = ByteArray(a3250.size)
        for (i3250 in a3250.indices) {
            val av3250 = a3250[i3250].toInt() and 0xFF
            val bv3250 = b3250[i3250].toInt() and 0xFF
            out3250[i3250] = if (av3250 != 0 && bv3250 != 0) MASK_ON else 0
        }
        return out3250
    }

    private fun applyMaskZeroU83250(srcU83250: ByteArray, maskU83250: ByteArray?): ByteArray {
        if (maskU83250 == null || maskU83250.size != srcU83250.size) return srcU83250.copyOf()
        val out3250 = srcU83250.copyOf()
        for (i3250 in out3250.indices) {
            if ((maskU83250[i3250].toInt() and 0xFF) != 0) out3250[i3250] = 0
        }
        return out3250
    }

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
private fun logPreDetectorAudit3250(
    stillW3250: Int,
    stillH3250: Int,
    roiRect3250: android.graphics.Rect,
    eyeLabel3250: String,
    pupilGlobal3250: PointF?,
    polyGlobal3250: List<PointF>?,
    edgeNonZero3250: Int,
    edgeW3250: Int,
    edgeH3250: Int
) {
    val roiW3250 = roiRect3250.width().coerceAtLeast(1)
    val roiH3250 = roiRect3250.height().coerceAtLeast(1)
    val edgeFrac3250 = edgeNonZero3250.toDouble() / (roiW3250 * roiH3250).toDouble()
    val pupilRoiX3250 = pupilGlobal3250?.x?.minus(roiRect3250.left.toFloat())
    val pupilRoiY3250 = pupilGlobal3250?.y?.minus(roiRect3250.top.toFloat())

    Log.d(
        PREDET_AUDIT_TAG3250,
        "eye=$eyeLabel3250 still=${stillW3250}x${stillH3250} " +
                "roiGlobal=$roiRect3250 roiLocal=${roiW3250}x${roiH3250} " +
                "pupilGlobal=$pupilGlobal3250 pupilRoi=(${pupilRoiX3250},${pupilRoiY3250}) " +
                "polyGlobalPts=${polyGlobal3250?.size ?: 0} edgeNZ=$edgeNonZero3250 " +
                "edgeFrac=$edgeFrac3250 edgeSize=${edgeW3250}x${edgeH3250}"
    )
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

    private fun detectFitAndRefine3250(
        ctx: Context,
        stillBmp: Bitmap,
        rimSrcBmp: Bitmap,
        roiSrc: RoiSrcPack3250,
        pm: PupilsMidPack3250,
        iris: IrisPack3250,
        filHboxMm: Double,
        filVboxMm: Double,
        filOdMm: FilContourBuilder3250.ContourMm3250,
        filOiMm: FilContourBuilder3250.ContourMm3250,
        filOverInnerMmPerSide: Double,
        probeOd3250: ProbeQuickResult3250? = null,
        probeOi3250: ProbeQuickResult3250? = null,
        edgemapfullu83250: ByteArray,
        hscorefullu83250: ByteArray? = null,
        vscorefullu83250: ByteArray? = null,
        dirfullu83250: ByteArray,
        maskFull3250: ByteArray? = null,
        frontMasks3250: FrontMaskPack3250? = null,
        saveEdgeArcfitDebugToGallery3250: Boolean = false,
        stage: StageCb3250? = null
    ): FitPack3250
     {
        // ============================================================
        // FULL dims
        // ============================================================
        val wFull = stillBmp.width
        val hFull = stillBmp.height
        val nFull = wFull * hFull

        if (edgemapfullu83250.size != nFull || dirfullu83250.size != nFull) {
            Log.e(
                TAG,
                "EDGE_FULL mismatch edges=${edgemapfullu83250.size} dir=${dirfullu83250.size} N=$nFull"
            )
            return FitPack3250(
                pxPerMmFaceD = roiSrc.pxPerMmGuessFace.toDouble(),
                placedOdUsed = null,
                placedOiUsed = null,
                rimOd = null,
                rimOi = null,
                dbgPath3250 = null
            )
        }


        // ============================================================
        // Crop canónico (una sola verdad)
        // ============================================================
         val maskFullCanon: ByteArray? = maskFull3250?.takeIf { it.size == nFull }
        val hScoreFullCanon: ByteArray? = hscorefullu83250?.takeIf { it.size == nFull }
        val vScoreFullCanon: ByteArray? = vscorefullu83250?.takeIf { it.size == nFull }

        val roiOdGlobal = roiSrc.roiOdRectF
        val roiOiGlobal = roiSrc.roiOiRectF

        val odEdges = cropRoiU8(edgemapfullu83250, wFull, hFull, roiOdGlobal)
            ?: return FitPack3250(
                pxPerMmFaceD = roiSrc.pxPerMmGuessFace.toDouble(),
                placedOdUsed = null,
                placedOiUsed = null,
                rimOd = null,
                rimOi = null,
                dbgPath3250 = null
            )

        val odHScore = hScoreFullCanon?.let { cropRoiU8(it, wFull, hFull, roiOdGlobal) }
        val odVScore = vScoreFullCanon?.let { cropRoiU8(it, wFull, hFull, roiOdGlobal) }

        val edgesOdU8 = odEdges.u8
        val hScoreOdU8 = odHScore?.u8
        val vScoreOdU8 = odVScore?.u8
        val wOd = odEdges.w
        val hOd = odEdges.h

        val dirOdU8 = cropRoiU8(dirfullu83250, wFull, hFull, roiOdGlobal)?.u8
            ?: return FitPack3250(
                pxPerMmFaceD = roiSrc.pxPerMmGuessFace.toDouble(),
                placedOdUsed = null,
                placedOiUsed = null,
                rimOd = null,
                rimOi = null,
                dbgPath3250 = null
            )

        val maskOdU8 = maskFullCanon?.let { cropRoiU8(it, wFull, hFull, roiOdGlobal)?.u8 }
         val guideFullU8 = frontMasks3250?.workMaskFullU8?.takeIf { it.size == nFull }
         val guideOdU8 = guideFullU8?.let { cropRoiU8(it, wFull, hFull, roiOdGlobal)?.u8 }
         val guideOiU8 = guideFullU8?.let { cropRoiU8(it, wFull, hFull, roiOiGlobal)?.u8 }

        val oiEdges = cropRoiU8(edgemapfullu83250, wFull, hFull, roiOiGlobal)
            ?: return FitPack3250(
                pxPerMmFaceD = roiSrc.pxPerMmGuessFace.toDouble(),
                placedOdUsed = null,
                placedOiUsed = null,
                rimOd = null,
                rimOi = null,
                dbgPath3250 = null
            )

        val oiHScore = hScoreFullCanon?.let { cropRoiU8(it, wFull, hFull, roiOiGlobal) }
        val oiVScore = vScoreFullCanon?.let { cropRoiU8(it, wFull, hFull, roiOiGlobal) }

        val edgesOiU8 = oiEdges.u8
        val hScoreOiU8 = oiHScore?.u8
        val vScoreOiU8 = oiVScore?.u8
        val wOi = oiEdges.w
        val hOi = oiEdges.h

        val dirOiU8 = cropRoiU8(dirfullu83250, wFull, hFull, roiOiGlobal)?.u8
            ?: return FitPack3250(
                pxPerMmFaceD = roiSrc.pxPerMmGuessFace.toDouble(),
                placedOdUsed = null,
                placedOiUsed = null,
                rimOd = null,
                rimOi = null,
                dbgPath3250 = null
            )

        val maskOiU8 = maskFullCanon?.let { cropRoiU8(it, wFull, hFull, roiOiGlobal)?.u8 }

        stage?.onStage(R.string.dnp_stage_rim_detecting)


        // ============================================================
        // DEBUG VISUAL SIEMPRE: FULL edges + overlays + ROIs
        // ============================================================
        DebugDumpFace3250.dump(
            context = ctx,
            inp = DebugDumpFace3250.FaceOverlayInput3250(
                edgesFullU8 = edgemapfullu83250,
                wFull = wFull,
                hFull = hFull,
                maskfullu83250 = maskFullCanon,
                roiOdGlobal = roiOdGlobal,
                roiOiGlobal = roiOiGlobal,
                midlineXpx = roiSrc.midXBridgeGlobal3250,
                pupilOdGlobal = pm.pupilOdForRoi,
                pupilOiGlobal = pm.pupilOiForRoi,
                bridgeYpx = roiSrc.bridgeRowYGlobal3250,
                probeYpx = roiSrc.bridgeRowYGlobal3250,
                extraTag = "FACE"
            ),
            minIntervalMs = 250L
        )

        // ============================================================
        // RimDetector: edge map crudo + máscara + profile
        // ============================================================
         val dbgOd3250 = EdgeMapPolylineDebug3250.extractAll3250(
             edgeU8 = edgesOdU8,
             w = wOd,
             h = hOd,
             roiLeft = roiOdGlobal.left.toInt(),
             roiTop = roiOdGlobal.top.toInt(),
             minAreaPx = 1.0,
             minPerimeterPx = 10.0,
             minPoints = 6,
             approxEpsilonPx = 0.0
         )

         val topPolyOd3250 = TopPolylineSelector3250.pickTopPolyline3250(
             polys = dbgOd3250.polylines,
             minPoints = 20
         )

         val topGuideYAtXOd3250 = topPolyOd3250?.let {
             EdgeMapTopGuide3250.buildTopGuideYAtX3250(it.pointsLocal)
         }

         val topSeedYObservedOd3250 = topPolyOd3250?.let {
             EdgeMapTopGuide3250.meanY3250(it.pointsLocal)
         }

        val detOdPick0 = RimDetectorBlock3250.detectRimAutoProfile3250(
            edgesU8 = edgesOdU8,
            dirU8 = dirOdU8,
            maskU8 = maskOdU8,
            guideMaskU8 = guideOdU8,
            w = wOd,
            h = hOd,
            hScoreU8 = hScoreOdU8,
            vScoreU8 = vScoreOdU8,
            roiGlobal = roiOdGlobal,
            midlineXpx = roiSrc.midXBridgeGlobal3250,
            filHboxMm = filHboxMm,
            filVboxMm = filVboxMm,
            filOverInnerMmPerSide3250 = filOverInnerMmPerSide,
            bridgeRowYpxGlobal = roiSrc.bridgeRowYGlobal3250,
            pupilGlobal = pm.pupilOdForRoi,
            filPtsMm3250 = filOdMm.ptsMm,
            topGuideObservedYAtX3250 = topGuideYAtXOd3250,
            topSeedObservedY3250 = topSeedYObservedOd3250,
            debugTag = "OD",
            pxPerMmGuessFace = roiSrc.pxPerMmGuessFace
        )
         val dbgOi3250 = EdgeMapPolylineDebug3250.extractAll3250(
             edgeU8 = edgesOiU8,
             w = wOi,
             h = hOi,
             roiLeft = roiOiGlobal.left.toInt(),
             roiTop = roiOiGlobal.top.toInt(),
             minAreaPx = 1.0,
             minPerimeterPx = 10.0,
             minPoints = 6,
             approxEpsilonPx = 0.0
         )

         val topPolyOi3250 = TopPolylineSelector3250.pickTopPolyline3250(
             polys = dbgOi3250.polylines,
             minPoints = 20
         )

         val topGuideYAtXOi3250 = topPolyOi3250?.let {
             EdgeMapTopGuide3250.buildTopGuideYAtX3250(it.pointsLocal)
         }

         val topSeedYObservedOi3250 = topPolyOi3250?.let {
             EdgeMapTopGuide3250.meanY3250(it.pointsLocal)
         }

        val detOiPick0 = RimDetectorBlock3250.detectRimAutoProfile3250(
            edgesU8 = edgesOiU8,
            dirU8 = dirOiU8,
            maskU8 = maskOiU8,
            guideMaskU8 = guideOiU8,
            w = wOi,
            h = hOi,
            hScoreU8 = hScoreOiU8,
            vScoreU8 = vScoreOiU8,
            roiGlobal = roiOiGlobal,
            midlineXpx = roiSrc.midXBridgeGlobal3250,
            filHboxMm = filHboxMm,
            filVboxMm = filVboxMm,
            filOverInnerMmPerSide3250 = filOverInnerMmPerSide,
            bridgeRowYpxGlobal = roiSrc.bridgeRowYGlobal3250,
            pupilGlobal = pm.pupilOiForRoi,
            filPtsMm3250 = filOiMm.ptsMm,
            topGuideObservedYAtX3250 = topGuideYAtXOi3250,
            topSeedObservedY3250 = topSeedYObservedOi3250,
            debugTag = "OI",
            pxPerMmGuessFace = roiSrc.pxPerMmGuessFace
        )
        val pupilOdLocal3250 = toLocalPoint3250(pm.pupilOdForRoi, roiOdGlobal)
        val pupilOiLocal3250 = toLocalPoint3250(pm.pupilOiForRoi, roiOiGlobal)
        Log.d(
            TAG,
            "RETRY_CALL[OD] detOd0ok=${detOdPick0?.pack3250?.result?.ok == true} profile=${detOdPick0?.profile3250}"
        )

        val detOdPick1 =
            if (detOdPick0?.pack3250?.result?.ok == true) {
                detOdPick0
            } else {
                val r = retryRimWithAppearanceNormAutoProfile3250(
                    stillBmp = stillBmp,
                    edgesU8 = edgesOdU8,
                    dirU8 = dirOdU8,
                    w = wOd,
                    h = hOd,
                    maskU8 = maskOdU8,
                    hScoreU8 = hScoreOdU8,
                    vScoreU8 = vScoreOdU8,
                    roiGlobal = roiOdGlobal,
                    midlineXpx = roiSrc.midXBridgeGlobal3250,
                    filHboxMm = filHboxMm,
                    filVboxMm = filVboxMm,
                    filOverInnerMmPerSide3250 = filOverInnerMmPerSide,
                    bridgeRowYpxGlobal = roiSrc.bridgeRowYGlobal3250,
                    pupilGlobal = pm.pupilOdForRoi,
                    pupilLocal = pupilOdLocal3250,
                    filPtsMm3250 = filOdMm.ptsMm,
                    topGuideObservedYAtX3250 = topGuideYAtXOd3250,
                    topSeedObservedY3250 = topSeedYObservedOd3250,
                    debugTag = "OD",
                    pxPerMmGuessFace = roiSrc.pxPerMmGuessFace
                )
                Log.d(
                    TAG,
                    "RETRY_DONE[OD] hit=${r != null} ok=${r?.pack3250?.result?.ok == true} profile=${r?.profile3250}"
                )
                r ?: detOdPick0
            }

        val detOiPick1 =
            if (detOiPick0?.pack3250?.result?.ok == true) {
                detOiPick0
            } else {
                val r = retryRimWithAppearanceNormAutoProfile3250(
                    stillBmp = stillBmp,
                    edgesU8 = edgesOiU8,
                    dirU8 = dirOiU8,
                    w = wOi,
                    h = hOi,
                    maskU8 = maskOiU8,
                    hScoreU8 = hScoreOiU8,
                    vScoreU8 = vScoreOiU8,
                    roiGlobal = roiOiGlobal,
                    midlineXpx = roiSrc.midXBridgeGlobal3250,
                    filHboxMm = filHboxMm,
                    filVboxMm = filVboxMm,
                    filOverInnerMmPerSide3250 = filOverInnerMmPerSide,
                    bridgeRowYpxGlobal = roiSrc.bridgeRowYGlobal3250,
                    pupilGlobal = pm.pupilOiForRoi,
                    pupilLocal = pupilOiLocal3250,
                    filPtsMm3250 = filOiMm.ptsMm,
                    topGuideObservedYAtX3250 = topGuideYAtXOi3250,
                    topSeedObservedY3250 = topSeedYObservedOi3250,
                    debugTag = "OI",
                    pxPerMmGuessFace = roiSrc.pxPerMmGuessFace
                )
                Log.d(
                    TAG,
                    "RETRY_DONE[OI] hit=${r != null} ok=${r?.pack3250?.result?.ok == true} profile=${r?.profile3250}"
                )
                r ?: detOiPick0
            }
        // ============================================================
        // Gate observado de escala ANTES del espejo
        // ============================================================
        val guessFacePxPerMm3250 = roiSrc.pxPerMmGuessFace.toDouble()
        val maxRelErrVsGuess3250 = 0.10
        val maxRelDiffPair3250 = 0.08

        val odOkObs3250 = detOdPick1?.pack3250?.result?.ok == true
        val oiOkObs3250 = detOiPick1?.pack3250?.result?.ok == true

        val odProfileObs3250 = detOdPick1?.profile3250 ?: RimProfile3250.FULL_RIM
        val oiProfileObs3250 = detOiPick1?.profile3250 ?: RimProfile3250.FULL_RIM

        val effectiveOverOdObs3250 = effectiveFilOverPerSide3250(
            profile3250 = odProfileObs3250,
            filOverInnerMmPerSide = filOverInnerMmPerSide
        )
        val effectiveOverOiObs3250 = effectiveFilOverPerSide3250(
            profile3250 = oiProfileObs3250,
            filOverInnerMmPerSide = filOverInnerMmPerSide
        )

        val hboxInnerOdObsMm3250 = (filHboxMm - 2.0 * effectiveOverOdObs3250).coerceAtLeast(10.0)
        val hboxInnerOiObsMm3250 = (filHboxMm - 2.0 * effectiveOverOiObs3250).coerceAtLeast(10.0)

        val odPxObs3250: Double? =
            if (odOkObs3250) {
                detOdPick1.pack3250.result.innerWidthPx.toDouble().takeIf { it.isFinite() && it > 1.0 }
                    ?.div(hboxInnerOdObsMm3250)
            } else {
                null
            }

        val oiPxObs3250: Double? =
            if (oiOkObs3250) {
                detOiPick1.pack3250.result.innerWidthPx.toDouble().takeIf { it.isFinite() && it > 1.0 }
                    ?.div(hboxInnerOiObsMm3250)
            } else {
                null
            }

        val odErrVsGuess3250: Double? =
            odPxObs3250?.let { abs(it - guessFacePxPerMm3250) / guessFacePxPerMm3250.coerceAtLeast(1e-9) }

        val oiErrVsGuess3250: Double? =
            oiPxObs3250?.let { abs(it - guessFacePxPerMm3250) / guessFacePxPerMm3250.coerceAtLeast(1e-9) }

        val odScaleOkObs3250 = odPxObs3250 != null &&
                odErrVsGuess3250 != null &&
                odErrVsGuess3250 <= maxRelErrVsGuess3250

        val oiScaleOkObs3250 = oiPxObs3250 != null &&
                oiErrVsGuess3250 != null &&
                oiErrVsGuess3250 <= maxRelErrVsGuess3250

        val pairRelDiffObs3250: Double? =
            if (odPxObs3250 != null && oiPxObs3250 != null) {
                abs(odPxObs3250 - oiPxObs3250) / minOf(odPxObs3250, oiPxObs3250).coerceAtLeast(1e-9)
            } else {
                null
            }

        Log.d(
            TAG,
            "PAIR3250 OBS " +
                    "odPx=$odPxObs3250 oiPx=$oiPxObs3250 guess=$guessFacePxPerMm3250 " +
                    "odErr=$odErrVsGuess3250 oiErr=$oiErrVsGuess3250 " +
                    "pairRel=$pairRelDiffObs3250"
        )

        var detOdFinal: RimDetectPack3250? =
            if (odOkObs3250) detOdPick1.pack3250 else null

        var detOiFinal: RimDetectPack3250? =
            if (oiOkObs3250) detOiPick1.pack3250 else null

        var odMirroredFromOi3250 = false
        var oiMirroredFromOd3250 = false

        when {
            odScaleOkObs3250 && oiScaleOkObs3250 &&
                    pairRelDiffObs3250 != null &&
                    pairRelDiffObs3250 <= maxRelDiffPair3250 -> {
                Log.d(
                    TAG,
                    "PAIR3250 OBS_BINOC_OK od=$odPxObs3250 oi=$oiPxObs3250 rel=$pairRelDiffObs3250"
                )
            }

            odScaleOkObs3250 && (!oiScaleOkObs3250 || (odErrVsGuess3250 <= oiErrVsGuess3250
                                            )
                            ) -> {
                detOiFinal = RimDetectorBlock3250.mirrorFromOtherEye3250(
                    primary = detOdPick1!!.pack3250.result,
                    targetEdgesU8 = edgesOiU8,
                    w = wOi,
                    h = hOi,
                    targetRoiGlobal = roiOiGlobal,
                    midlineXpx = roiSrc.midXBridgeGlobal3250,
                    debugTag = "OI",
                    srcTag = "OD",
                    confScale = 0.60f
                )
                oiMirroredFromOd3250 = detOiFinal?.result?.ok == true
                Log.w(
                    TAG,
                    "PAIR3250 KEEP_OD MIRROR_OI odPx=$odPxObs3250 oiPx=$oiPxObs3250 " +
                            "odErr=$odErrVsGuess3250 oiErr=$oiErrVsGuess3250 rel=$pairRelDiffObs3250"
                )
            }

            oiScaleOkObs3250 ->
                        {
                detOdFinal = RimDetectorBlock3250.mirrorFromOtherEye3250(
                    primary = detOiPick1!!.pack3250.result,
                    targetEdgesU8 = edgesOdU8,
                    w = wOd,
                    h = hOd,
                    targetRoiGlobal = roiOdGlobal,
                    midlineXpx = roiSrc.midXBridgeGlobal3250,
                    debugTag = "OD",
                    srcTag = "OI",
                    confScale = 0.60f
                )
                odMirroredFromOi3250 = detOdFinal?.result?.ok == true
                Log.w(
                    TAG,
                    "PAIR3250 KEEP_OI MIRROR_OD odPx=$odPxObs3250 oiPx=$oiPxObs3250 " +
                            "odErr=$odErrVsGuess3250 oiErr=$oiErrVsGuess3250 rel=$pairRelDiffObs3250"
                )
            }

            else -> {
                Log.w(
                    TAG,
                    "PAIR3250 OBS_NO_WINNER odPx=$odPxObs3250 oiPx=$oiPxObs3250 " +
                            "odErr=$odErrVsGuess3250 oiErr=$oiErrVsGuess3250 rel=$pairRelDiffObs3250 -> NO_MIRROR"
                )
            }
        }

        val rimOd: RimDetectionResult? = detOdFinal?.result
        val rimOi: RimDetectionResult? = detOiFinal?.result

        DebugDump3250.dumpRimDetectorUsed3250(
            context = ctx,
            usedPack = detOdFinal,
            debugTag = "OD",
            faceMaskU8 = maskOdU8

        )

        DebugDump3250.dumpRimDetectorUsed3250(
            context = ctx,
            usedPack = detOiFinal,
            debugTag = "OI",
            faceMaskU8 = maskOiU8

        )
        fun pxFrom(
            r: RimDetectionResult?,
            profile3250: RimProfile3250
        ): Double? {
            if (r?.ok != true) return null
            val wPx = r.innerWidthPx
            if (!wPx.isFinite() || wPx <= 1f) return null

            val effectiveOver = effectiveFilOverPerSide3250(
                profile3250 = profile3250,
                filOverInnerMmPerSide = filOverInnerMmPerSide
            )
            val hboxInnerMm = (filHboxMm - 2.0 * effectiveOver).coerceAtLeast(10.0)

            val pxmm = wPx.toDouble() / hboxInnerMm
            return pxmm.takeIf { it.isFinite() && it > 1e-6 }
        }
        val profileOd3250: RimProfile3250 = when {
            odMirroredFromOi3250 -> oiProfileObs3250
            odOkObs3250 -> odProfileObs3250
            oiOkObs3250 -> oiProfileObs3250
            else -> RimProfile3250.FULL_RIM
        }

        val profileOi3250: RimProfile3250 = when {
            oiMirroredFromOd3250 -> odProfileObs3250
            oiOkObs3250 -> oiProfileObs3250
            odOkObs3250 -> odProfileObs3250
            else -> RimProfile3250.FULL_RIM
        }
        val effectiveOverOd = effectiveFilOverPerSide3250(
            profile3250 = profileOd3250,
            filOverInnerMmPerSide = filOverInnerMmPerSide
        )
        val effectiveOverOi = effectiveFilOverPerSide3250(
            profile3250 = profileOi3250,
            filOverInnerMmPerSide = filOverInnerMmPerSide
        )

        val hboxInnerOdMm = (filHboxMm - 2.0 * effectiveOverOd).coerceAtLeast(10.0)
        val vboxInnerOdMm = (filVboxMm - 2.0 * effectiveOverOd).coerceAtLeast(10.0)
        val hboxInnerOiMm = (filHboxMm - 2.0 * effectiveOverOi).coerceAtLeast(10.0)
        val vboxInnerOiMm = (filVboxMm - 2.0 * effectiveOverOi).coerceAtLeast(10.0)

        val odPx = pxFrom(rimOd, profileOd3250)
        val oiPx = pxFrom(rimOi, profileOi3250)

        val pxPerMmOfficialRaw: Double = when {
            odPx != null && oiPx != null -> {
                val avg = (odPx + oiPx) * 0.5
                val relDiff = abs(odPx - oiPx) / avg.coerceAtLeast(1e-9)
                if (relDiff <= 0.08) {
                    avg
                } else {
                    val g = roiSrc.pxPerMmGuessFace.toDouble()
                    val pick = if (abs(odPx - g) <= abs(oiPx - g)) odPx else oiPx
                    Log.w(
                        TAG,
                        "PX/MM seedFromRim[FACE]: OD/OI divergen od=$odPx oi=$oiPx relDiff=$relDiff -> pick=$pick (guess=$g)"
                    )
                    pick
                }
            }

            odPx != null -> {
                Log.w(TAG, "PX/MM seedFromRim[FACE]: using OD only = $odPx")
                odPx
            }

            oiPx != null -> {
                Log.w(TAG, "PX/MM seedFromRim[FACE]: using OI only = $oiPx")
                oiPx
            }

            else -> {
                val g = roiSrc.pxPerMmGuessFace.toDouble()
                Log.e(TAG, "PX/MM seedFromRim[FACE]: FAIL (W). Using guess=$g")
                g
            }
        }

        val pxPerMmOfficialClamped = pxPerMmOfficialRaw.coerceIn(0.5, 30.0)
        Log.d(
            TAG,
            "PX/MM used[FACE]=$pxPerMmOfficialClamped (od=$odPx oi=$oiPx guess=${roiSrc.pxPerMmGuessFace})"
        )


// ============================================================
// Seeds + ArcFit + Sampler + Debug + Return
// ============================================================
        val roiOdCvCanon = Rect(
            odEdges.roiGlobal.left.roundToInt(),
            odEdges.roiGlobal.top.roundToInt(),
            odEdges.w,
            odEdges.h
        )

        val roiOiCvCanon = Rect(
            oiEdges.roiGlobal.left.roundToInt(),
            oiEdges.roiGlobal.top.roundToInt(),
            oiEdges.w,
            oiEdges.h
        )

        val seedOd = if (rimOd?.ok == true) {
            RimArcSeed3250.seedFromRimResult3250(
                roiCv = roiOdCvCanon,
                rim = rimOd,
                filHboxMm = hboxInnerOdMm,
                filVboxMm = vboxInnerOdMm,
                pxPerMmGuess = pxPerMmOfficialClamped.toFloat(),
                midlineXpxGlobal = roiSrc.midXBridgeGlobal3250,
                bridgeRowYpxGlobal = roiSrc.bridgeRowYGlobal3250,
                eyeSideSign3250 = -1
            )
        } else {
            RimArcSeed3250.seedFromPupilOrRoi3250(
                roiCv = roiOdCvCanon,
                filHboxMm = hboxInnerOdMm,
                filVboxMm = vboxInnerOdMm,
                pxPerMmGuess = pxPerMmOfficialClamped.toFloat(),
                midlineXpxGlobal = roiSrc.midXBridgeGlobal3250,
                pupilGlobal = pm.pupilOdForRoi,
                usePupil3250 = false,
                bridgeRowYpxGlobal = roiSrc.bridgeRowYGlobal3250
            )
        }

        val seedOi = if (rimOi?.ok == true) {
            RimArcSeed3250.seedFromRimResult3250(
                roiCv = roiOiCvCanon,
                rim = rimOi,
                filHboxMm = hboxInnerOiMm,
                filVboxMm = vboxInnerOiMm,
                pxPerMmGuess = pxPerMmOfficialClamped.toFloat(),
                midlineXpxGlobal = roiSrc.midXBridgeGlobal3250,
                bridgeRowYpxGlobal = roiSrc.bridgeRowYGlobal3250,
                eyeSideSign3250 = +1
            )
        } else {
            RimArcSeed3250.seedFromPupilOrRoi3250(
                roiCv = roiOiCvCanon,
                filHboxMm = hboxInnerOiMm,
                filVboxMm = vboxInnerOiMm,
                pxPerMmGuess = pxPerMmOfficialClamped.toFloat(),
                midlineXpxGlobal = roiSrc.midXBridgeGlobal3250,
                pupilGlobal = pm.pupilOiForRoi,
                usePupil3250 = false,
                bridgeRowYpxGlobal = roiSrc.bridgeRowYGlobal3250
            )
        }

        stage?.onStage(R.string.dnp_stage_arc_fit)

        val bottomAnchorOdYpxRoi = bottomAnchorFromRim3250(
            rim = rimOd,
            pack = detOdFinal,
            seed = seedOd,
            vboxInnerMm = vboxInnerOdMm,
            pxPerMmOfficial = pxPerMmOfficialClamped
        )

        val bottomAnchorOiYpxRoi = bottomAnchorFromRim3250(
            rim = rimOi,
            pack = detOiFinal,
            seed = seedOi,
            vboxInnerMm = vboxInnerOiMm,
            pxPerMmOfficial = pxPerMmOfficialClamped
        )
        val pxPerMmOd = detOdFinal?.result?.innerWidthPx
            ?.takeIf { it.isFinite() && it > 1f }
            ?.div(hboxInnerOdMm.toFloat())

        val filGeoSeedOd3250 = FilGeometry3250.FilGeometrySeed3250(
            roiGlobal = roiOdGlobal,
            pxPerMmGuess = (pxPerMmOd ?: pxPerMmOfficialClamped.toFloat()),
            filHboxInnerMm = hboxInnerOdMm.toFloat(),
            filVboxInnerMm = vboxInnerOdMm.toFloat(),
            yRefGlobal = roiSrc.bridgeRowYGlobal3250,
            midAtRefGlobal = roiSrc.midXBridgeGlobal3250,
            pupilGlobal = pm.pupilOdForRoi,
            isLeftEyeInPhoto = false,
            filOutlineMm3250 = filOdMm.ptsMm
        )

        val filGeoOd3250 = FilGeometry3250.buildPackFull3250(
            w = stillBmp.width,
            h = stillBmp.height,
            seed = filGeoSeedOd3250
        )

        val pxPerMmOi = detOiFinal?.result?.innerWidthPx
            ?.takeIf { it.isFinite() && it > 1f }
            ?.div(hboxInnerOiMm.toFloat())

        val filGeoSeedOi3250 = FilGeometry3250.FilGeometrySeed3250(
            roiGlobal = roiOiGlobal,
            pxPerMmGuess = (pxPerMmOi ?: pxPerMmOfficialClamped.toFloat()),
            filHboxInnerMm = hboxInnerOiMm.toFloat(),
            filVboxInnerMm = vboxInnerOiMm.toFloat(),
            yRefGlobal = roiSrc.bridgeRowYGlobal3250,
            midAtRefGlobal = roiSrc.midXBridgeGlobal3250,
            pupilGlobal = pm.pupilOiForRoi,
            isLeftEyeInPhoto = true,
            filOutlineMm3250 = filOiMm.ptsMm
        )

        val filGeoOi3250 = FilGeometry3250.buildPackFull3250(
            w = stillBmp.width,
            h = stillBmp.height,
            seed = filGeoSeedOi3250
        )
        Log.d(TAG, "SCALE OD seed=${seedOd.pxPerMmInitGuess} geo=${filGeoSeedOd3250.pxPerMmGuess}")
        Log.d(TAG, "SCALE OI seed=${seedOi.pxPerMmInitGuess} geo=${filGeoSeedOi3250.pxPerMmGuess}")

        val fitArcOd = detOdFinal?.let { pack ->
            ArcFitAdapter3250.arcFitFromRimPack3250(
                filPtsMm = filOdMm.ptsMm,
                filHboxMm = filHboxMm,
                filVboxMm = filVboxMm,
                filOverInnerMmPerSide3250 = filOverInnerMmPerSide,
                filGeo3250 = filGeoOd3250,
                maskU8Roi = maskOdU8,
                pack = pack,
                seed = seedOd,
                eyeSideSign3250 = -1,
                bridgeRowYpxGlobal = roiSrc.bridgeRowYGlobal3250,
                profile3250 = profileOd3250,
                pxPerMmObservedOverride = null,
                bottomAnchorYpxRoiOverride = bottomAnchorOdYpxRoi,
                iters = 1
            )
        }

        val fitArcOi = detOiFinal?.let { pack ->
            ArcFitAdapter3250.arcFitFromRimPack3250(
                filPtsMm = filOiMm.ptsMm,
                filHboxMm = filHboxMm,
                filVboxMm = filVboxMm,
                filOverInnerMmPerSide3250 = filOverInnerMmPerSide,
                filGeo3250 = filGeoOi3250,
                maskU8Roi = maskOiU8,
                pack = pack,
                seed = seedOi,
                eyeSideSign3250 = +1,
                bridgeRowYpxGlobal = roiSrc.bridgeRowYGlobal3250,
                profile3250 = profileOi3250,
                pxPerMmObservedOverride = null,
                bottomAnchorYpxRoiOverride = bottomAnchorOiYpxRoi,
                iters = 1
            )
        }
// ============================================================
// ArcFit px/mm: por ahora
// ahora usamos esto para decidir la escala final.
// ============================================================
        val pxArcOd = fitArcOd?.let {
            ArcFitAdapter3250.pxMmFromFit3250(
                fit = it,
                filHboxMm = filHboxMm,
                filVboxMm = filVboxMm,
                filOverInnerMmPerSide3250 = filOverInnerMmPerSide,
                profile3250 = profileOd3250,
                tolRelXY = 0.10
            )
        }

        val pxArcOi = fitArcOi?.let {
            ArcFitAdapter3250.pxMmFromFit3250(
                fit = it,
                filHboxMm = filHboxMm,
                filVboxMm = filVboxMm,
                filOverInnerMmPerSide3250 = filOverInnerMmPerSide,
                profile3250 = profileOi3250,
                tolRelXY = 0.10
            )
        }

        val placedOdGlobal0 = fitArcOd
            ?.takeIf { it.placedPxRoi.isNotEmpty() }
            ?.let { fit ->
                rimOd?.roiPx?.let { roiPx ->
                    roiLocalToGlobal3250(fit.placedPxRoi, roiPx)
                }
            }

        val placedOiGlobal0 = fitArcOi
            ?.takeIf { it.placedPxRoi.isNotEmpty() }
            ?.let { fit ->
                rimOi?.roiPx?.let { roiPx ->
                    roiLocalToGlobal3250(fit.placedPxRoi, roiPx)
                }
            }

        val pupilYGlobalUsed = roiSrc.bridgeRowYGlobal3250

        stage?.onStage(R.string.dnp_stage_sampler)

// Manda el mejor entre arc fit y el renderizado
        val odRef = placedOdGlobal0?.let { placed ->
            rimOd?.roiPx?.let { roiPx ->
                RimRenderSampler3250.refinePlacedBySampling3250(
                    stillBmp = stillBmp,
                    roiGlobal = roiPx,
                    placedPtsGlobal = placed,
                    pupilYGlobal = pupilYGlobalUsed,
                    useBottomOnly = true
                )
            }
        }

        val oiRef = placedOiGlobal0?.let { placed ->
            rimOi?.roiPx?.let { roiPx ->
                RimRenderSampler3250.refinePlacedBySampling3250(
                    stillBmp = stillBmp,
                    roiGlobal = roiPx,
                    placedPtsGlobal = placed,
                    pupilYGlobal = pupilYGlobalUsed,
                    useBottomOnly = true
                )
            }
        }
// ArcFit usado visualmente = salida directa del arc-fit.
// El sampler no define todo
        val placedOdUsed =
            if ((probeOd3250?.supportBottomFrac ?: 0f) >= 0.20f) {
                odRef?.best?.transformedPtsGlobal?.takeIf { it.isNotEmpty() } ?: placedOdGlobal0
            } else {
                placedOdGlobal0
            }

        val placedOiUsed =
            if ((probeOi3250?.supportBottomFrac ?: 0f) >= 0.20f) {
                oiRef?.best?.transformedPtsGlobal?.takeIf { it.isNotEmpty() } ?: placedOiGlobal0
            } else {
                placedOiGlobal0
            }

        DebugDump3250.dumpRimArcFitUsed3250(
            context = ctx,
            usedPack = detOdFinal,
            debugTag = "OD",
            filPtsArcFitGlobal800 = placedOdUsed
        )

        DebugDump3250.dumpRimArcFitUsed3250(
            context = ctx,
            usedPack = detOiFinal,
            debugTag = "OI",
            filPtsArcFitGlobal800 = placedOiUsed
        )

        val obsBottomOd = rimOd?.bottomYpx
        val obsBottomOi = rimOi?.bottomYpx

        val fitBottomOd = bottomYFromPlaced3250(placedOdUsed)
        val fitBottomOi = bottomYFromPlaced3250(placedOiUsed)

        val dyBottomOd =
            if (obsBottomOd != null && fitBottomOd != null) fitBottomOd - obsBottomOd else Float.NaN

        val dyBottomOi =
            if (obsBottomOi != null && fitBottomOi != null) fitBottomOi - obsBottomOi else Float.NaN

        Log.d(
            TAG,
            "BOTTOM_CALCE[OD] obs=$obsBottomOd fit=$fitBottomOd dy=$dyBottomOd"
        )
        Log.d(
            TAG,
            "BOTTOM_CALCE[OI] obs=$obsBottomOi fit=$fitBottomOi dy=$dyBottomOi"
        )
// ============================================================
// Escala final: usar ArcFit si entrega algo sano.
// Detector / rim base queda como comparación y fallback.
// ============================================================
        val detectorBasePxPerMm = pxPerMmOfficialClamped

        val arcOdOfficial = pxArcOd?.pxPerMmOfficial?.takeIf { it.isFinite() && it > 1e-6 }
        val arcOiOfficial = pxArcOi?.pxPerMmOfficial?.takeIf { it.isFinite() && it > 1e-6 }

        val arcFinalRaw: Double? = when {
            arcOdOfficial != null && arcOiOfficial != null -> {
                val avg = (arcOdOfficial + arcOiOfficial) * 0.5
                val relDiff = abs(arcOdOfficial - arcOiOfficial) / avg.coerceAtLeast(1e-9)
                if (relDiff <= 0.18) {
                    Log.d(
                        TAG,
                        "PXMM3250 ARC consensus od=$arcOdOfficial oi=$arcOiOfficial avg=$avg relDiff=$relDiff"
                    )
                    avg
                } else {
                    val pick = if (abs(arcOdOfficial - detectorBasePxPerMm) <= abs(arcOiOfficial - detectorBasePxPerMm)) {
                        arcOdOfficial
                    } else {
                        arcOiOfficial
                    }
                    Log.w(
                        TAG,
                        "PXMM3250 ARC divergen od=$arcOdOfficial oi=$arcOiOfficial relDiff=$relDiff " +
                                "-> pick=$pick (closestToDetector=$detectorBasePxPerMm)"
                    )
                    pick
                }
            }

            arcOdOfficial != null -> {
                Log.w(TAG, "PXMM3250 ARC using OD only = $arcOdOfficial")
                arcOdOfficial
            }

            arcOiOfficial != null -> {
                Log.w(TAG, "PXMM3250 ARC using OI only = $arcOiOfficial")
                arcOiOfficial
            }

            else -> null
        }

        val pxPerMmFinalUsed3250 = (arcFinalRaw ?: detectorBasePxPerMm).coerceIn(0.5, 30.0)
        val pxPerMmFinalSrc3250 = if (arcFinalRaw != null) "ARC_FIT" else "RIM_BASE_FALLBACK"

        val relArcVsDetOd = arcOdOfficial?.let {
            abs(it - detectorBasePxPerMm) / detectorBasePxPerMm.coerceAtLeast(1e-9)
        }
        val relArcVsDetOi = arcOiOfficial?.let {
            abs(it - detectorBasePxPerMm) / detectorBasePxPerMm.coerceAtLeast(1e-9)
        }
        val relFinalVsDet = abs(pxPerMmFinalUsed3250 - detectorBasePxPerMm) /
                detectorBasePxPerMm.coerceAtLeast(1e-9)

        Log.d(
            TAG,
            "PXMM3250 FINAL detector=$detectorBasePxPerMm " +
                    "arcOd=$arcOdOfficial arcOi=$arcOiOfficial " +
                    "relArcDetOd=$relArcVsDetOd relArcDetOi=$relArcVsDetOi " +
                    "used=$pxPerMmFinalUsed3250 relFinalDet=$relFinalVsDet src=$pxPerMmFinalSrc3250"
        )

        stage?.onStage(R.string.dnp_stage_debug)

         val dbgBmp = buildFinalDebugBitmap3250(
             stillBmp = stillBmp,
             roiSrc = roiSrc,
             pm = pm,
             placedOdUsed = placedOdUsed,
             placedOiUsed = placedOiUsed
         )

        val dbgUri = saveDebugBitmapToCache3250(
            ctx = ctx,
            fileName = "DBG_FACE_${System.currentTimeMillis()}.png",
            bmp = dbgBmp,
            alsoCopyToGallery3250 = saveEdgeArcfitDebugToGallery3250
        )

        try {
            dbgBmp.recycle()
        } catch (_: Throwable) {
        }

        val dbgUriStr = dbgUri?.toString()
        Log.d(TAG, "DBG_URI_3250=$dbgUriStr")

         return FitPack3250(
             pxPerMmFaceD = pxPerMmFinalUsed3250,
             placedOdUsed = placedOdUsed,
             placedOiUsed = placedOiUsed,
             rimOd = rimOd,
             rimOi = rimOi,
             probeOd = probeOd3250,
             probeOi = probeOi3250,
             dbgPath3250 = dbgUriStr
         )
    }

    private fun buildFinalDebugBitmap3250(
        stillBmp: Bitmap,
        roiSrc: RoiSrcPack3250,
        pm: PupilsMidPack3250,
        placedOdUsed: List<PointF>?,
        placedOiUsed: List<PointF>?
    ): Bitmap {
        val out = stillBmp.copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(out)

        val pOd = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = 0xFFFF0000.toInt()
        }
        val pOi = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 6f
            color = 0xFF0000FF.toInt()
        }
        val pRoi = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = 0xFF00FF00.toInt()
        }
        val pMid = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = 0xFF00FF00.toInt()
        }
        val pPupil = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = 0xFF00BCD4.toInt()
        }

        val a = pm.midline3250.a
        val b = pm.midline3250.b
        c.drawLine(a.x, a.y, b.x, b.y, pMid)

        c.drawCircle(pm.pupilOdDet.x, pm.pupilOdDet.y, 10f, pPupil)
        c.drawCircle(pm.pupilOiDet.x, pm.pupilOiDet.y, 10f, pPupil)

        c.drawRect(roiSrc.roiOdRectF, pRoi)
        c.drawRect(roiSrc.roiOiRectF, pRoi)

        fun drawPolyline(pts: List<PointF>?, paint: Paint) {
            if (pts.isNullOrEmpty()) return
            for (i in 1 until pts.size) {
                val aa = pts[i - 1]
                val bb = pts[i]
                c.drawLine(aa.x, aa.y, bb.x, bb.y, paint)
            }
            val first = pts.first()
            val last = pts.last()
            c.drawLine(last.x, last.y, first.x, first.y, paint)
        }

        drawPolyline(placedOdUsed, pOd)
        drawPolyline(placedOiUsed, pOi)

        return out
    }

    private fun saveDebugBitmapToCache3250(
        ctx: Context,
        fileName: String,
        bmp: Bitmap,
        alsoCopyToGallery3250: Boolean = false
    ): Uri? {

        val dbgUri: Uri? = try {
            val dir = File(ctx.cacheDir, "debug3250").apply { mkdirs() }
            val f = File(dir, fileName)
            FileOutputStream(f).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
        } catch (t: Throwable) {
            Log.e(TAG, "saveDebugBitmapToCache3250 error", t)
            null
        }

        if (alsoCopyToGallery3250 && dbgUri != null) {
            val g = copyUriToGallery3250(
                ctx = ctx,
                srcUri = dbgUri,
                displayName = fileName
            )
            Log.d(TAG, "DBG_FACE copied to gallery: $g")
        }

        return dbgUri    }

    private fun copyUriToGallery3250(
        ctx: Context,
        srcUri: Uri,
        displayName: String
    ): Uri? {
        return try {
            val resolver = ctx.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PrecalDNP")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }

            val dstUri =
                resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null

            resolver.openInputStream(srcUri).use { ins ->
                resolver.openOutputStream(dstUri).use { outs ->
                    if (ins == null || outs == null) return null
                    ins.copyTo(outs)
                }
            }

            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(dstUri, done, null, null)

            dstUri
        } catch (t: Throwable) {
            Log.e(TAG, "copyUriToGallery3250 error", t)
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

    private fun roiLocalToGlobal3250(ptsRoi: List<PointF>, roiPx: RectF): List<PointF> {
        val l = roiPx.left
        val t = roiPx.top
        return ptsRoi.map { p -> PointF(p.x + l, p.y + t) }
    }

    private fun bottomAnchorFromRim3250(
        rim: RimDetectionResult?,
        pack: RimDetectPack3250?,
        seed: RimArcSeed3250.ArcSeed3250,
        vboxInnerMm: Double,
        pxPerMmOfficial: Double
    ): Float {
        val h = (pack?.h ?: 0).coerceAtLeast(2)
        val fallback = seed.originPxRoi.y + 0.40f * (vboxInnerMm * pxPerMmOfficial).toFloat()

        val yLocal = if (rim?.ok == true && rim.bottomYpx.isFinite()) {
            // ✅ GLOBAL -> ROI-local usando el roiPx del RESULT (no odT/oiT)
            (rim.bottomYpx - rim.roiPx.top)
        } else fallback

        return yLocal.coerceIn(0f, (h - 1).toFloat())
    }

    private class RoiU8(
        val u8: ByteArray,
        val w: Int,
        val h: Int,
        val roiGlobal: RectF
    )

        private fun cropRoiU8(full: ByteArray, wFull: Int, hFull: Int, roiG: RectF): RoiU8? {
            val roi = rectFToRectCoverPx3250(roiG, wFull, hFull)
            val l = roi.left
            val t = roi.top
            val r = roi.right
            val b = roi.bottom

            if (r <= l || b <= t) return null

            val w = (r - l).coerceAtLeast(1)
            val h = (b - t).coerceAtLeast(1)
            val out = ByteArray(w * h)

            var dst = 0
            for (y in 0 until h) {
                val srcRow = (t + y) * wFull + l
                full.copyInto(out, dst, srcRow, srcRow + w)
                dst += w
            }

            return RoiU8(
                u8 = out,
                w = w,
                h = h,
                roiGlobal = RectF(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat())
            )
        }


    private fun toLocalPoint3250(
        p: PointF?,
        roi: RectF
    ): PointF? {
        if (p == null) return null
        return PointF(
            p.x - roi.left,
            p.y - roi.top
        )
    }

    private fun cropBitmapFromRectF3250(
        src: Bitmap,
        roi: RectF
    ): Bitmap {
        val l = roi.left.toInt().coerceIn(0, src.width - 1)
        val t = roi.top.toInt().coerceIn(0, src.height - 1)
        val r = roi.right.toInt().coerceIn(l + 1, src.width)
        val b = roi.bottom.toInt().coerceIn(t + 1, src.height)
        return Bitmap.createBitmap(src, l, t, r - l, b - t)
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
    private fun blitRoiIntoFullU83250(
        dstFull: ByteArray,
        wFull: Int,
        hFull: Int,
        roiGlobal: android.graphics.Rect,
        srcRoi: ByteArray,
        wRoi: Int,
        hRoi: Int
    ) {
        val left = roiGlobal.left.coerceIn(0, wFull)
        val top = roiGlobal.top.coerceIn(0, hFull)
        val right = roiGlobal.right.coerceIn(left, wFull)
        val bottom = roiGlobal.bottom.coerceIn(top, hFull)

        val copyW = min(wRoi, right - left)
        val copyH = min(hRoi, bottom - top)

        if (copyW <= 0 || copyH <= 0) return
        if (srcRoi.size < wRoi * hRoi) return
        if (dstFull.size < wFull * hFull) return

        for (y in 0 until copyH) {
            val srcOff = y * wRoi
            val dstOff = (top + y) * wFull + left
            srcRoi.copyInto(dstFull, dstOff, srcOff, srcOff + copyW)
        }
    }

    private fun retryRimWithAppearanceNorm3250(
        stillBmp: Bitmap,
        edgesU8: ByteArray,
        dirU8: ByteArray,
        w: Int,
        h: Int,
        hScoreU8: ByteArray?,
        vScoreU8: ByteArray?,
        maskU8: ByteArray?,
        roiGlobal: RectF,
        midlineXpx: Float,
        filHboxMm: Double,
        filVboxMm: Double,
        filOverInnerMmPerSide3250: Double,
        profile3250: RimProfile3250,
        bridgeRowYpxGlobal: Float,
        pupilGlobal: PointF?,
        pupilLocal: PointF?,
        filPtsMm3250: List<PointF>? = null,
        topGuideObservedYAtX3250: ((Int) -> Int?)? = null,
        topSeedObservedY3250: Int? = null,
        debugTag: String,
        pxPerMmGuessFace: Float
    ): RimDetectPack3250? {

        val roiBmp = cropBitmapFromRectF3250(stillBmp, roiGlobal)
        val wRoi = roiBmp.width
        val hRoi = roiBmp.height
        if (wRoi <= 8 || hRoi <= 8) return null

        val filHboxInnerMm =
            (filHboxMm - 2.0 * filOverInnerMmPerSide3250).coerceAtLeast(1.0)
        val filVboxInnerMm =
            (filVboxMm - 2.0 * filOverInnerMmPerSide3250).coerceAtLeast(1.0)

        val pxGuess = pxPerMmGuessFace.toDouble().coerceAtLeast(0.5)
        val expWInnerPx = (filHboxInnerMm * pxGuess).toFloat().coerceAtLeast(40f)
        val expHInnerPx = (filVboxInnerMm * pxGuess).toFloat().coerceAtLeast(32f)

        val seamLocalX = (midlineXpx - roiGlobal.left).coerceIn(0f, (wRoi - 1).toFloat())

        val sideSign = when {
            pupilGlobal != null && pupilGlobal.x < midlineXpx -> -1f
            pupilGlobal != null && pupilGlobal.x > midlineXpx -> +1f
            roiGlobal.centerX() < midlineXpx -> -1f
            else -> +1f
        }

        val gapPx = (0.10f * expWInnerPx).coerceAtLeast(8f)

        val expectedCxLocal = (
                seamLocalX + sideSign * (gapPx + 0.5f * expWInnerPx)
                ).coerceIn(0f, (wRoi - 1).toFloat())

        val yRefLocal = (
                pupilLocal?.y ?: (bridgeRowYpxGlobal - roiGlobal.top)
                ).coerceIn(0f, (hRoi - 1).toFloat())

        val expectedCyLocal = (
                yRefLocal + 0.25f * expHInnerPx
                ).coerceIn(0f, (hRoi - 1).toFloat())

        val prep = RoiAppearanceNormalizer3250.normalizeForRim3250(
            roiBmp = roiBmp,
            filHboxInnerMm = filHboxInnerMm,
            filVboxInnerMm = filVboxInnerMm,
            pxPerMmGuess = pxGuess,
            expectedCxLocal = expectedCxLocal,
            expectedCyLocal = expectedCyLocal,
            eyeMaskU8 = maskU8,
            profileId3250 = RoiAppearanceNormalizer3250.FrameProfileId3250.CLEAR
        )

        Log.d(
            TAG,
            "ROI_NORM[$debugTag] " +
                    "profile=${prep.stats.profileId3250} " +
                    "sampleN=${prep.stats.sampleN} " +
                    "rgb=(${prep.stats.meanR},${prep.stats.meanG},${prep.stats.meanB}) " +
                    "gray=${prep.stats.meanGray} " +
                    "p10=${prep.stats.p10Lower} p90=${prep.stats.p90Lower} p98=${prep.stats.p98Lower} " +
                    "hiFrac=${"%.3f".format(prep.stats.hiFracLower)} " +
                    "cov=${"%.3f".format(prep.stats.normCoverage)} " +
                    "annCov=${"%.3f".format(prep.stats.annulusCoverage3250)} " +
                    "pres=${"%.3f".format(prep.stats.meanPreserve3250)} " +
                    "coh=${"%.3f".format(prep.stats.meanCoherence3250)} " +
                    "grad=${"%.3f".format(prep.stats.meanGrad3250)} " +
                    "tex=${"%.3f".format(prep.stats.textureSuppression3250)} " +
                    "target=${prep.stats.targetLuma} blurR=${prep.stats.blurRadius}"
        )
        return RimDetectorBlock3250.detectRim(
            edgesU8 = edgesU8,
            dirU8 = dirU8,
            maskU8 = maskU8,
            hScoreU8 = hScoreU8,
            vScoreU8 = vScoreU8,
            w = w,
            h = h,
            roiGlobal = roiGlobal,
            midlineXpx = midlineXpx,
            filHboxMm = filHboxMm,
            filVboxMm = filVboxMm,
            filOverInnerMmPerSide3250 = filOverInnerMmPerSide3250,
            profile3250 = profile3250,
            bridgeRowYpxGlobal = bridgeRowYpxGlobal,
            filPtsMm3250 = filPtsMm3250,
            pupilGlobal = pupilGlobal,
            topGuideObservedYAtX3250 = topGuideObservedYAtX3250,
            topSeedObservedY3250 = topSeedObservedY3250,
            debugTag = "${debugTag}_NORM",
            pxPerMmGuessFace = pxPerMmGuessFace
        )
    }

    private fun retryRimWithAppearanceNormAutoProfile3250(
        stillBmp: Bitmap,
        edgesU8: ByteArray,
        dirU8: ByteArray?,
        w: Int,
        h: Int,
        hScoreU8: ByteArray?,
        vScoreU8: ByteArray?,
        maskU8: ByteArray?,
        roiGlobal: RectF,
        midlineXpx: Float,
        filHboxMm: Double,
        filVboxMm: Double?,
        filOverInnerMmPerSide3250: Double,
        bridgeRowYpxGlobal: Float?,
        pupilGlobal: PointF?,
        pupilLocal: PointF?,
        filPtsMm3250: List<PointF>? = null,
        debugTag: String,
        topGuideObservedYAtX3250: ((Int) -> Int?)? = null,
        topSeedObservedY3250: Int? = null,
        pxPerMmGuessFace: Float?
    ): RimDetectProfilePick3250? {

        val dir = dirU8 ?: return null
        val filV = filVboxMm ?: return null
        val bridgeY = bridgeRowYpxGlobal ?: return null
        val pxGuess = pxPerMmGuessFace ?: return null

        val profiles = listOf(
            RimProfile3250.FULL_RIM,
            RimProfile3250.RANURADO,
            RimProfile3250.PERFORADO
        )

        var best: RimDetectProfilePick3250? = null

        for (profile in profiles) {
            val pack = retryRimWithAppearanceNorm3250(
                stillBmp = stillBmp,
                edgesU8 = edgesU8,
                dirU8 = dir,
                w = w,
                h = h,
                maskU8 = maskU8,
                hScoreU8 = hScoreU8,
                vScoreU8 = vScoreU8,
                roiGlobal = roiGlobal,
                midlineXpx = midlineXpx,
                filHboxMm = filHboxMm,
                filVboxMm = filV,
                filOverInnerMmPerSide3250 = filOverInnerMmPerSide3250,
                profile3250 = profile,
                bridgeRowYpxGlobal = bridgeY,
                pupilGlobal = pupilGlobal,
                pupilLocal = pupilLocal,
                filPtsMm3250 = filPtsMm3250,
                topGuideObservedYAtX3250 = topGuideObservedYAtX3250,
                topSeedObservedY3250 = topSeedObservedY3250,
                debugTag = "$debugTag/$profile",
                pxPerMmGuessFace = pxGuess
            ) ?: continue

            val conf = pack.result.confidence
            if (best == null || conf > best.score3250) {
                best = RimDetectProfilePick3250(
                    profile3250 = profile,
                    pack3250 = pack,
                    score3250 = conf
                )
            }
        }

        return best
    }
private fun logTopPolylines3250(
    eyeLabel3250: String,
    result3250: EdgeMapPolylineDebug3250.Result3250,
    topPoly3250: EdgeMapPolylineDebug3250.Polyline3250?,
    topN3250: Int = 5
) {
    Log.d(
        PREDET_AUDIT_TAG3250,
        "TOPN eye=$eyeLabel3250 total=${result3250.polylines.size} topN=$topN3250"
    )
    result3250.polylines.take(topN3250).forEachIndexed { i, poly ->
        val isSelected = (topPoly3250 != null && poly === topPoly3250)
        Log.d(
            PREDET_AUDIT_TAG3250,
            "TOPN eye=$eyeLabel3250 i=$i selected=$isSelected " +
                    "pts=${poly.pointCount} per=${poly.perimeterPx} area=${poly.areaPx} bbox=${poly.bboxLocal}"
        )
    }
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

    val bmp3250 = Bitmap.createBitmap(
        w3250,
        h3250,
        Bitmap.Config.ARGB_8888
    )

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
    private data class PolylineFilterResult3250(
        val result3250: EdgeMapPolylineDebug3250.Result3250,
        val filteredEdgeU83250: ByteArray
    )

    private fun filterRimLikePolylines3250(
        eyeLabel3250: String,
        src3250: EdgeMapPolylineDebug3250.Result3250,
        roiW3250: Int,
        roiH3250: Int
    ): PolylineFilterResult3250 {
        val kept = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>(src3250.polylines.size)
        var rejectedSmall = 0
        var rejectedTinyBBox = 0
        var rejectedTexture = 0

        val minWidePx = (roiW3250 * 0.15f)
        val minVeryWidePx = (roiW3250 * 0.35f)

        for (poly in src3250.polylines) {
            val bbox = poly.bboxLocal
            val bboxW = bbox.width.toFloat()
            val bboxH = bbox.height.toFloat()
            val pts = poly.pointCount

            if (pts < 120) {
                rejectedSmall++
                continue
            }

            val lateralLike = bboxH >= (roiH3250 * 0.22f)
            if (bboxW < minWidePx && !lateralLike) {
                rejectedTinyBBox++
                continue
            }

            if (bboxH < 3f && bboxW < minVeryWidePx) {
                rejectedTinyBBox++
                continue
            }

            val yTopFrac = bbox.y.toFloat() / roiH3250.coerceAtLeast(1).toFloat()
            val likelyTexture =
                yTopFrac < 0.40f &&
                        bboxH <= 6f &&
                        bboxW < (roiW3250 * 0.45f) &&
                        pts < 210 &&
                        !lateralLike
            if (likelyTexture) {
                rejectedTexture++
                continue
            }

            kept.add(poly)
        }

        val filteredEdge = ByteArray(roiW3250 * roiH3250)
        for (poly in kept) {
            for (p in poly.pointsLocal) {
                val x = p.x.toInt()
                val y = p.y.toInt()
                if (x in 0 until roiW3250 && y in 0 until roiH3250) {
                    filteredEdge[y * roiW3250 + x] = 0xFF.toByte()
                }
            }
        }

        Log.d(
            TAG,
            "POLYFILTER3250[$eyeLabel3250] in=${src3250.polylines.size} kept=${kept.size} " +
                    "rejectedSmall=$rejectedSmall rejectedTinyBBox=$rejectedTinyBBox rejectedTexture=$rejectedTexture"
        )

        return PolylineFilterResult3250(
            result3250 = EdgeMapPolylineDebug3250.Result3250(
                polylines = kept,
                width = src3250.width,
                height = src3250.height
            ),
            filteredEdgeU83250 = filteredEdge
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
    private fun topYFromPlaced3250(pts: List<PointF>?): Float? {
        if (pts.isNullOrEmpty()) return null
        var minY = Float.POSITIVE_INFINITY
        for (p in pts) {
            if (p.y < minY) minY = p.y
        }
        return if (minY.isFinite()) minY else null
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


    private fun buildAnatomyCurvesForRoi3250(
        iris3250: IrisPack3250,
        roiLeft3250: Int,
        roiTop3250: Int
    ): List<LandmarkPolylineVeto3250.AnatomyCurve3250> {
        val out3250 = ArrayList<LandmarkPolylineVeto3250.AnatomyCurve3250>()

        fun add3250(
            kind3250: String,
            ptsGlobal3250: List<PointF>
        ) {
            if (ptsGlobal3250.size < 2) {
                return
            }

            val ptsLocal3250 = ptsGlobal3250.map { p3250 ->
                PointF(
                    p3250.x - roiLeft3250,
                    p3250.y - roiTop3250
                )
            }

            out3250 += LandmarkPolylineVeto3250.AnatomyCurve3250(
                kind3250 = kind3250,
                pointsLocal3250 = ptsLocal3250
            )
        }

        iris3250.eyePolysFineGlobal3250.forEach { pts3250 ->
            add3250("eye", pts3250)
        }

        iris3250.browPolysFineGlobal3250.forEach { pts3250 ->
            add3250("brow", pts3250)
        }

        add3250("nose_bridge", iris3250.nosePolyFineGlobal3250)

        return out3250
    }

    private fun dumpPupilFilPolylinesPlusAnatomy3250(
        ctx: Context,
        eyeLabel3250: String,
        edgeU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        anatomyMaskRoiU83250: ByteArray?,
        anatomyCurvesLocal3250: List<LandmarkPolylineVeto3250.AnatomyCurve3250>,
        filLocal3250: List<PointF>,
        pupilLocal3250: PointF,
        dumpName3250: String
    ) {
        val maskNz3250 = anatomyMaskRoiU83250?.count { (it.toInt() and 0xFF) != 0 } ?: 0

        Log.d(
            TAG,
            "ANATOMY_DEBUG3250[$eyeLabel3250] rawPolys=${rawPolys3250.size} curves=${anatomyCurvesLocal3250.size} maskNZ=$maskNz3250 filPts=${filLocal3250.size} roi=${roiW3250}x${roiH3250}"
        )

        val base3250 = EdgeMapPolylineDebugRenderer3250.renderToBitmap3250(
            edgeU8 = edgeU83250,
            w = roiW3250,
            h = roiH3250,
            result = EdgeMapPolylineDebug3250.Result3250(
                polylines = rawPolys3250,
                width = roiW3250,
                height = roiH3250
            ),
            drawIndex = true,
            strokePx = 2f
        ).copy(Bitmap.Config.ARGB_8888, true)

        val canvas3250 = Canvas(base3250)

        if (anatomyMaskRoiU83250 != null && anatomyMaskRoiU83250.size == roiW3250 * roiH3250) {
            val overlay3250 = IntArray(roiW3250 * roiH3250)

            for (i3250 in overlay3250.indices) {
                if ((anatomyMaskRoiU83250[i3250].toInt() and 0xFF) != 0) {
                    overlay3250[i3250] = Color.argb(70, 255, 80, 80)
                }
            }

            val overlayBmp3250 = Bitmap.createBitmap(
                overlay3250,
                roiW3250,
                roiH3250,
                Bitmap.Config.ARGB_8888
            )

            canvas3250.drawBitmap(overlayBmp3250, 0f, 0f, null)
        }

        val curvePaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }

        anatomyCurvesLocal3250.forEach { curve3250 ->
            curvePaint3250.color = when (curve3250.kind3250) {
                "eye" -> Color.CYAN
                "brow" -> Color.MAGENTA
                "nose_bridge" -> Color.YELLOW
                else -> Color.GREEN
            }

            val pts3250 = curve3250.pointsLocal3250

            for (i3250 in 1 until pts3250.size) {
                canvas3250.drawLine(
                    pts3250[i3250 - 1].x,
                    pts3250[i3250 - 1].y,
                    pts3250[i3250].x,
                    pts3250[i3250].y,
                    curvePaint3250
                )
            }
        }

        val filPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            color = Color.LTGRAY
        }

        for (i3250 in 1 until filLocal3250.size) {
            canvas3250.drawLine(
                filLocal3250[i3250 - 1].x,
                filLocal3250[i3250 - 1].y,
                filLocal3250[i3250].x,
                filLocal3250[i3250].y,
                filPaint3250
            )
        }

        val pupilPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }

        canvas3250.drawCircle(
            pupilLocal3250.x,
            pupilLocal3250.y,
            3.5f,
            pupilPaint3250
        )

        EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(
            context = ctx,
            bitmap = base3250,
            name = dumpName3250
        )
    }

    private fun dumpPupilFilPriorMatch3250(
        ctx: Context,
        edgeU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        anatomyCurvesLocal3250: List<LandmarkPolylineVeto3250.AnatomyCurve3250>,
        filPriorLocal3250: List<PointF>,
        filReanchoredLocal3250: List<PointF>,
        pupilLocal3250: PointF,
        dumpName3250: String
    ) {
        val base3250 = EdgeMapPolylineDebugRenderer3250.renderToBitmap3250(
            edgeU8 = edgeU83250,
            w = roiW3250,
            h = roiH3250,
            result = EdgeMapPolylineDebug3250.Result3250(
                polylines = rawPolys3250,
                width = roiW3250,
                height = roiH3250
            ),
            drawIndex = false,
            strokePx = 2f
        ).copy(Bitmap.Config.ARGB_8888, true)
        val canvas3250 = Canvas(base3250)

        val anatomyPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = Color.CYAN
        }
        anatomyCurvesLocal3250.forEach { curve3250 ->
            val pts3250 = curve3250.pointsLocal3250
            for (i3250 in 1 until pts3250.size) {
                canvas3250.drawLine(pts3250[i3250 - 1].x, pts3250[i3250 - 1].y, pts3250[i3250].x, pts3250[i3250].y, anatomyPaint3250)
            }
        }

        val priorPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
            color = Color.LTGRAY
        }
        for (i3250 in 1 until filPriorLocal3250.size) {
            canvas3250.drawLine(filPriorLocal3250[i3250 - 1].x, filPriorLocal3250[i3250 - 1].y, filPriorLocal3250[i3250].x, filPriorLocal3250[i3250].y, priorPaint3250)
        }

        val reanchoredPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.GREEN
        }
        for (i3250 in 1 until filReanchoredLocal3250.size) {
            canvas3250.drawLine(filReanchoredLocal3250[i3250 - 1].x, filReanchoredLocal3250[i3250 - 1].y, filReanchoredLocal3250[i3250].x, filReanchoredLocal3250[i3250].y, reanchoredPaint3250)
        }

        val pupilPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        canvas3250.drawCircle(pupilLocal3250.x, pupilLocal3250.y, 3.5f, pupilPaint3250)

        EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(
            context = ctx,
            bitmap = base3250,
            name = dumpName3250
        )
    }
    private fun dumpPupilFilPolyArcFit3250(
        ctx: Context,
        edgeU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        anatomyCurvesLocal3250: List<LandmarkPolylineVeto3250.AnatomyCurve3250>,
        filPriorLocal3250: List<PointF>,
        fitResult3250: PolyArcFilFit3250.Result3250,
        pupilLocal3250: PointF,
        dumpName3250: String
    ) {
        val base3250 = EdgeMapPolylineDebugRenderer3250.renderToBitmap3250(edgeU8 = edgeU83250, w = roiW3250, h = roiH3250, result = EdgeMapPolylineDebug3250.Result3250(rawPolys3250, roiW3250, roiH3250), drawIndex = false, strokePx = 2f).copy(Bitmap.Config.ARGB_8888, true)
        val canvas3250 = Canvas(base3250)
        val anatomyPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = Color.CYAN }
        anatomyCurvesLocal3250.forEach { c -> for (i in 1 until c.pointsLocal3250.size) canvas3250.drawLine(c.pointsLocal3250[i-1].x,c.pointsLocal3250[i-1].y,c.pointsLocal3250[i].x,c.pointsLocal3250[i].y,anatomyPaint3250) }
        val priorPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.3f; color = Color.GRAY }
        for (i in 1 until filPriorLocal3250.size) canvas3250.drawLine(filPriorLocal3250[i-1].x,filPriorLocal3250[i-1].y,filPriorLocal3250[i].x,filPriorLocal3250[i].y,priorPaint3250)
        val segPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2.4f }
        fitResult3250.samples3250.zipWithNext().forEach { (a,b) ->
            val dist = (a.dist3250 + b.dist3250) * 0.5f
            segPaint3250.color = when {
                a.supported3250 && b.supported3250 -> Color.GREEN
                dist <= 16f -> Color.rgb(255,165,0)
                dist <= 24f -> Color.GRAY
                else -> Color.RED
            }
            canvas3250.drawLine(a.pFit3250.x,a.pFit3250.y,b.pFit3250.x,b.pFit3250.y,segPaint3250)
        }
        val pupilPaint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; color = Color.WHITE }
        canvas3250.drawCircle(pupilLocal3250.x,pupilLocal3250.y,3.5f,pupilPaint3250)
        EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(context = ctx, bitmap = base3250, name = dumpName3250)
    }

    private data class CandidateRank3250(
        val poly3250: EdgeMapPolylineDebug3250.Polyline3250,
        val continuityRatio3250: Float,
        val arcLengthPx3250: Float,
        val bboxSpanPx3250: Float
    )

    private fun limitTopCandidatePolylines3250(
        eyeLabel3250: String,
        input3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        maxKeep3250: Int = 20
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {
        if (input3250.size <= maxKeep3250) {
            Log.d(TAG, "CAND_LIMIT3250[$eyeLabel3250] input=${input3250.size} kept=${input3250.size}")
            return input3250
        }
        val ranked3250 = input3250.map { poly3250 ->
            CandidateRank3250(
                poly3250 = poly3250,
                continuityRatio3250 = continuityRatio3250(poly3250.pointsLocal),
                arcLengthPx3250 = arcLengthPx3250(poly3250.pointsLocal),
                bboxSpanPx3250 = bboxSpanPx3250(poly3250.pointsLocal)
            )
        }.sortedWith(
            compareByDescending<CandidateRank3250> { it.continuityRatio3250 }
                .thenByDescending { it.arcLengthPx3250 }
                .thenByDescending { it.bboxSpanPx3250 }
        )
        val kept3250 = ranked3250.take(maxKeep3250)
        Log.d(TAG, "CAND_LIMIT3250[$eyeLabel3250] input=${input3250.size} kept=${kept3250.size}")
        kept3250.take(3).forEachIndexed { idx3250, rank3250 ->
            Log.d(
                TAG,
                "CAND_LIMIT3250_TOP[$eyeLabel3250] rank=${idx3250 + 1} cont=${rank3250.continuityRatio3250} arc=${rank3250.arcLengthPx3250} span=${rank3250.bboxSpanPx3250}"
            )
        }
        return kept3250.map { it.poly3250 }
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

    private fun bboxSpanPx3250(pts3250: List<PointF>): Float {
        if (pts3250.isEmpty()) return 0f
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (p in pts3250) {
            minX = min(minX, p.x)
            minY = min(minY, p.y)
            maxX = max(maxX, p.x)
            maxY = max(maxY, p.y)
        }
        return max(maxX - minX, maxY - minY)
    }

    private fun dumpArcFilGrayFit3250(
        ctx: Context,
        grayRoiU83250: ByteArray,
        roiW3250: Int,
        roiH3250: Int,
        filLocal3250: List<PointF>,
        arcFil3250: ArcFilDetector3250.ArcFilResult3250,
        pupilLocal3250: PointF?,
        name3250: String
    ) {
        if (grayRoiU83250.size < roiW3250 * roiH3250 || roiW3250 <= 0 || roiH3250 <= 0) return
        val bmp = Bitmap.createBitmap(roiW3250, roiH3250, Bitmap.Config.ARGB_8888)
        val px = IntArray(roiW3250 * roiH3250)
        for (i in px.indices) {
            val g = grayRoiU83250[i].toInt() and 0xFF
            px[i] = Color.argb(255, g, g, g)
        }
        bmp.setPixels(px, 0, roiW3250, 0, 0, roiW3250, roiH3250)
        val c = Canvas(bmp)
        val pFit = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.GREEN; style = Paint.Style.STROKE; strokeWidth = 2f }
        val pBox = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.RED; style = Paint.Style.STROKE; strokeWidth = 2f }
        val pCenter = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.YELLOW; style = Paint.Style.FILL }
        val pPupil = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }

        val fitPts = transformPolylineLocal3250(filLocal3250, arcFil3250)
        drawPolylineLocal3250(c, fitPts, pFit)
        val box = bboxOf3250(fitPts)
        if (box != null) c.drawRect(box, pBox)
        if (fitPts.isNotEmpty()) {
            val cx = fitPts.sumOf { it.x.toDouble() }.toFloat() / fitPts.size
            val cy = fitPts.sumOf { it.y.toDouble() }.toFloat() / fitPts.size
            c.drawCircle(cx, cy, 4f, pCenter)
        }
        pupilLocal3250?.let { c.drawCircle(it.x, it.y, 3.5f, pPupil) }
        EdgeMapPolylineDebugRenderer3250.saveBitmapToGallery3250(context = ctx, bitmap = bmp, name = name3250)
    }

    private fun transformPolylineLocal3250(
        pts3250: List<PointF>,
        arcFil3250: ArcFilDetector3250.ArcFilResult3250
    ): List<PointF> {
        if (pts3250.isEmpty()) return emptyList()
        val cx = pts3250.sumOf { it.x.toDouble() }.toFloat() / pts3250.size
        val cy = pts3250.sumOf { it.y.toDouble() }.toFloat() / pts3250.size
        val cosT = kotlin.math.cos(arcFil3250.rotation3250)
        val sinT = kotlin.math.sin(arcFil3250.rotation3250)
        return pts3250.map { p ->
            val x = p.x - cx
            val y = p.y - cy
            val xr = x * cosT - y * sinT
            val yr = x * sinT + y * cosT
            PointF(
                cx + xr * arcFil3250.scale3250 + arcFil3250.dx3250,
                cy + yr * arcFil3250.scale3250 + arcFil3250.dy3250
            )
        }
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
