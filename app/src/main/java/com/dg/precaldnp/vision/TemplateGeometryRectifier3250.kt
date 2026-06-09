package com.dg.precaldnp.vision

import android.graphics.Bitmap
import android.graphics.PointF
import android.util.Log
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class TemplateGeometryResult3250(
    val ok: Boolean,
    val rectifiedBitmap: Bitmap?,
    val homography: Mat?,
    val pxPerMmUsed: Double,
    val pxPerMmMarkersX: Double,
    val pxPerMmMarkersY: Double,
    val pxPerMmCircle: Double,
    val pxPerMmBar: Double,
    val markerCentersOriginal: List<PointF>,
    val markerCentersTarget: List<PointF>,
    val markerCentersRectified: List<PointF>,
    val circleCenterRectified: PointF?,
    val circleDiameterPx: Double,
    val barEndpointsRectified: Pair<PointF, PointF>?,
    val barLengthPx: Double,
    val confidence: Double,
    val templateVersion: String,
    val reason: String
)

/**
 * Rectifies the 3250 paper template using the full geometry contract:
 * four square markers for homography, plus the printed 100 mm circle and
 * 100 mm bar as metric validators.
 */
object TemplateGeometryRectifier3250 {

    private const val TAG = "TemplateRect3250"
    private const val PRECAL_TAG = "Precal/StillBlend"

    const val TEMPLATE_VERSION = "3250_a4_100mm"
    const val MARKER_SPAN_MM = 150.0
    const val CIRCLE_DIAMETER_MM = 100.0
    const val BAR_LENGTH_MM = 100.0

    private const val DETECT_MAX_W = 1600
    private const val TOPK_PER_QUAD = 3
    private const val CORNER_FRAC = 0.42

    private const val MIN_MARKER_QUALITY = 0.45
    private const val MIN_POST_WARP_QUALITY = 0.45
    private const val MIN_CONFIDENCE_OK = 0.55
    private const val SOFT_REL_ERR = 0.05
    private const val ACCEPT_MAX_REL_ERR = 0.10
    private const val WARN_REL_ERR = 0.05

    fun rectify(bmp: Bitmap): TemplateGeometryResult3250 {
        if (!OpenCVLoader.initLocal()) {
            return fail("opencv_init_failed")
        }

        Log.d(
            TAG,
            "PAPER_CONTRACT3250 circleDiameterMm=$CIRCLE_DIAMETER_MM " +
                "boxWidthMm=null boxHeightMm=null barLengthMm=$BAR_LENGTH_MM " +
                "markerSpanMm=$MARKER_SPAN_MM sourceClass=TemplateGeometryRectifier3250 " +
                "templateVersion=$TEMPLATE_VERSION"
        )

        val rgbaFull = Mat(bmp.height, bmp.width, CvType.CV_8UC4)
        Utils.bitmapToMat(bmp, rgbaFull)

        val markers = detectMarkers3250(rgbaFull)
        if (markers == null) {
            rgbaFull.release()
            return fail("markers_not_found")
        }

        val topPx = dist(markers.tl.centerF, markers.tr.centerF)
        val rightPx = dist(markers.tr.centerF, markers.br.centerF)
        val bottomPx = dist(markers.bl.centerF, markers.br.centerF)
        val leftPx = dist(markers.tl.centerF, markers.bl.centerF)
        val targetSpanPx = robustMedian3250(listOf(topPx, rightPx, bottomPx, leftPx))
        if (!targetSpanPx.isFinite() || targetSpanPx < 64.0) {
            rgbaFull.release()
            return fail("bad_target_span")
        }

        val markerPadPx = (targetSpanPx * 0.08).coerceIn(24.0, 180.0)
        val outputSizePx = (targetSpanPx + 2.0 * markerPadPx).roundToInt().coerceAtLeast(64)
        val dstCenters = listOf(
            Point(markerPadPx, markerPadPx),
            Point(markerPadPx + targetSpanPx, markerPadPx),
            Point(markerPadPx + targetSpanPx, markerPadPx + targetSpanPx),
            Point(markerPadPx, markerPadPx + targetSpanPx)
        )

        val srcPts = MatOfPoint2f(
            markers.tl.centerF,
            markers.tr.centerF,
            markers.br.centerF,
            markers.bl.centerF
        )
        val dstPts = MatOfPoint2f(*dstCenters.toTypedArray())
        val h = Imgproc.getPerspectiveTransform(srcPts, dstPts)

        val rectified = Mat(outputSizePx, outputSizePx, rgbaFull.type())
        Imgproc.warpPerspective(
            rgbaFull,
            rectified,
            h,
            Size(outputSizePx.toDouble(), outputSizePx.toDouble()),
            Imgproc.INTER_LINEAR,
            Core.BORDER_CONSTANT,
            Scalar(255.0, 255.0, 255.0, 255.0)
        )

        val markerCentersOriginal = listOf(
            markers.tl.centerF.toPointF(),
            markers.tr.centerF.toPointF(),
            markers.br.centerF.toPointF(),
            markers.bl.centerF.toPointF()
        )
        val markerCentersTarget = dstCenters.map { it.toPointF() }

        val postWarpMarkers = detectMarkers3250(rectified)
        val markerCentersRectified = postWarpMarkers?.orderedCenters3250()
            ?: mapPoints3250(h, listOf(markers.tl.centerF, markers.tr.centerF, markers.br.centerF, markers.bl.centerF))

        val postWarpCenterErr = maxTargetCenterErr3250(markerCentersRectified, markerCentersTarget, targetSpanPx)
        val postWarpQuality = postWarpMarkers?.quality ?: (1.0 / (1.0 + 8.0 * postWarpCenterErr))

        val pxPerMmMarkersX = targetSpanPx / MARKER_SPAN_MM
        val pxPerMmMarkersY = targetSpanPx / MARKER_SPAN_MM
        val pxPerMmMarkers = targetSpanPx / MARKER_SPAN_MM

        val circle = detectCircleRectified3250(rectified, pxPerMmMarkers)
        val bar = detectBarRectified3250(rectified, pxPerMmMarkers)

        val pxPerMmCircle =
            if (circle != null) circle.diameterPx / CIRCLE_DIAMETER_MM else Double.NaN
        val pxPerMmBar =
            if (bar != null) bar.lengthPx / BAR_LENGTH_MM else Double.NaN

        val circleErr = relErr3250(pxPerMmCircle, pxPerMmMarkers)
        val barErr = relErr3250(pxPerMmBar, pxPerMmMarkers)
        val circleCoherent = circle != null && circleErr <= SOFT_REL_ERR
        val barCoherent = bar != null && barErr <= SOFT_REL_ERR
        val circleAcceptable = circle != null && circleErr <= ACCEPT_MAX_REL_ERR
        val barAccepted = barCoherent
        val barUsed = barCoherent
        val barRole = when {
            bar == null -> "MISSING"
            barAccepted -> "USED"
            else -> "IGNORED_BAD_DETECTION"
        }
        val acceptedSources = buildList {
            add(pxPerMmMarkers)
            if (circleCoherent) add(pxPerMmCircle)
            if (barUsed) add(pxPerMmBar)
        }
        val pxPerMmUsed = acceptedSources.average()
        val globalErrs = listOf(circleErr).filter { it.isFinite() }
        val maxRelErr = globalErrs.maxOrNull() ?: Double.POSITIVE_INFINITY
        val relXY = relErr3250(pxPerMmMarkersX, pxPerMmMarkersY)
        val coreRefsFound = circle != null
        val strongContradictionCount = listOf(circleErr).count { it.isFinite() && it > ACCEPT_MAX_REL_ERR }
        val markerQualityOk = markers.quality >= MIN_MARKER_QUALITY
        val postWarpOk = postWarpQuality >= MIN_POST_WARP_QUALITY && postWarpCenterErr <= ACCEPT_MAX_REL_ERR
        val refsCoherentEnough = circleAcceptable && strongContradictionCount == 0
        val coherentRefCount = listOf(circleCoherent, barCoherent).count { it }
        val ok = coreRefsFound &&
            pxPerMmUsed.isFinite() &&
            markerQualityOk &&
            postWarpOk &&
            refsCoherentEnough &&
            relXY <= ACCEPT_MAX_REL_ERR

        val scaleConsistency = when {
            !coreRefsFound || !pxPerMmUsed.isFinite() -> 0.0
            maxRelErr <= 0.02 -> 1.0
            maxRelErr <= SOFT_REL_ERR -> 0.82
            maxRelErr <= ACCEPT_MAX_REL_ERR -> 0.55
            else -> 0.0
        }
        val confidence = (
            0.34 * markers.quality.coerceIn(0.0, 1.0) +
                0.26 * postWarpQuality.coerceIn(0.0, 1.0) +
                0.30 * scaleConsistency +
                0.10 * (coherentRefCount.toDouble() / 2.0)
            ).coerceIn(0.0, 1.0)
        val okWithConfidence = ok && confidence >= MIN_CONFIDENCE_OK

        val reason = buildString {
            append(if (okWithConfidence) "ok" else "geometry_incoherent")
            append(";refs=")
            append(if (coreRefsFound) "markers_circle" else "missing_circle")
            append(";maxRelErr=%.4f".format(maxRelErr))
            append(";relXY=%.4f".format(relXY))
            append(";targetSpanPx=%.2f".format(targetSpanPx))
            append(";markerQ=%.4f".format(markers.quality))
            append(";postQ=%.4f".format(postWarpQuality))
            append(";postCenterErr=%.4f".format(postWarpCenterErr))
            append(";circleErr=%.4f".format(circleErr))
            append(";barErr=%.4f".format(barErr))
            append(";barAccepted=$barAccepted")
            append(";barUsed=$barUsed")
            append(";barRole=$barRole")
            if (maxRelErr > WARN_REL_ERR) append(";warning=reference_spread")
            if (!markerQualityOk) append(";reject=marker_quality")
            if (!postWarpOk) append(";reject=post_warp")
            if (!refsCoherentEnough) append(";reject=reference_conflict")
            if (confidence < MIN_CONFIDENCE_OK) append(";reject=low_confidence")
        }

        Log.d(
            TAG,
            "PAPER_DETECT3250 circleFound=${circle != null} " +
                "circleCenterPx=${circle?.center?.let { "(%.1f,%.1f)".format(it.x, it.y) } ?: "null"} " +
                "circleRadiusPx=${circle?.radiusPx?.fmt3250() ?: "NaN"} " +
                "circleDiameterPx=${circle?.diameterPx?.fmt3250() ?: "NaN"} " +
                "circleCoverage=${circle?.coverage?.fmt3250() ?: "NaN"} " +
                "boxFound=false boxWpx=null boxHpx=null boxAngleDeg=null " +
                "sharpness=NaN confidence=${confidence.fmt3250()} " +
                "markersFound=true markersPostFound=${postWarpMarkers != null} " +
                "targetSpanPx=${targetSpanPx.fmt3250()} postCenterErr=${postWarpCenterErr.fmt3250()}"
        )
        Log.d(
            TAG,
            "PAPER_SCALE3250 pxPerMmCircle=${pxPerMmCircle.fmt3250()} " +
                "pxPerMmBoxX=null pxPerMmBoxY=null pxPerMmBar=${pxPerMmBar.fmt3250()} " +
                "pxPerMmUsed=${pxPerMmUsed.fmt3250()} sourceUsed=MARKERS_ANCHORED_RECTIFIED " +
                "confidence=${confidence.fmt3250()} reason=$reason"
        )
        Log.d(
            TAG,
            "PAPER_SCALE_XY3250 scaleX=${pxPerMmMarkersX.fmt3250()} " +
                "scaleY=${pxPerMmMarkersY.fmt3250()} relDiffXY=${relXY.fmt3250()} " +
                "angleDeg=${markers.thetaDeg.fmt3250()} " +
                "perspectiveSuspect=${relXY > WARN_REL_ERR} accepted=${relXY <= ACCEPT_MAX_REL_ERR}"
        )
        Log.d(
            TAG,
            "PAPER_SCALE_COMPARE3250 scaleCircle=${pxPerMmCircle.fmt3250()} " +
                "scaleBoxX=null scaleBoxY=null scaleBar=${pxPerMmBar.fmt3250()} " +
                "scaleMarkersX=${pxPerMmMarkersX.fmt3250()} scaleMarkersY=${pxPerMmMarkersY.fmt3250()} " +
                "used=${pxPerMmUsed.fmt3250()} circleAccepted=$circleCoherent " +
                "barAccepted=$barAccepted barUsed=$barUsed barRole=$barRole " +
                "warning=${maxRelErr > WARN_REL_ERR}"
        )
        Log.d(
            TAG,
            "PAPER_PRINT_VALIDATION3250 expectedCircleMm=$CIRCLE_DIAMETER_MM " +
                "expectedBarMm=$BAR_LENGTH_MM observedRatioCircleToBar=" +
                "${ratio3250(circle?.diameterPx, bar?.lengthPx).fmt3250()} " +
                "expectedRatioCircleToBar=1.0000 ratioError=" +
                "${relErr3250(ratio3250(circle?.diameterPx, bar?.lengthPx), 1.0).fmt3250()} " +
                "printScaleSuspect=${maxRelErr > WARN_REL_ERR}"
        )
        Log.d(
            TAG,
            "PAPER_POSE3250 angleDeg=${markers.thetaDeg.fmt3250()} " +
                "scaleX=${pxPerMmMarkersX.fmt3250()} scaleY=${pxPerMmMarkersY.fmt3250()} " +
                "relDiff=${relXY.fmt3250()} homographyUsed=true rectified=true " +
                "quadQuality=${markers.quality.fmt3250()} postWarpQuality=${postWarpQuality.fmt3250()} " +
                "accepted=$okWithConfidence"
        )
        Log.d(
            TAG,
            "PAPER_SCALE_USE3250 usedMode=RECTIFIED pxPerMmUsed=${pxPerMmUsed.fmt3250()} " +
                "pxPerMmX=${pxPerMmMarkersX.fmt3250()} pxPerMmY=${pxPerMmMarkersY.fmt3250()} " +
                "reason=$reason"
        )

        val rectifiedBitmap = Bitmap.createBitmap(outputSizePx, outputSizePx, Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(rectified, rectifiedBitmap)

        srcPts.release()
        dstPts.release()
        rectified.release()
        rgbaFull.release()

        return TemplateGeometryResult3250(
            ok = okWithConfidence,
            rectifiedBitmap = rectifiedBitmap,
            homography = h,
            pxPerMmUsed = pxPerMmUsed,
            pxPerMmMarkersX = pxPerMmMarkersX,
            pxPerMmMarkersY = pxPerMmMarkersY,
            pxPerMmCircle = pxPerMmCircle,
            pxPerMmBar = pxPerMmBar,
            markerCentersOriginal = markerCentersOriginal,
            markerCentersTarget = markerCentersTarget,
            markerCentersRectified = markerCentersRectified,
            circleCenterRectified = circle?.center,
            circleDiameterPx = circle?.diameterPx ?: Double.NaN,
            barEndpointsRectified = bar?.let { it.p1 to it.p2 },
            barLengthPx = bar?.lengthPx ?: Double.NaN,
            confidence = confidence,
            templateVersion = TEMPLATE_VERSION,
            reason = reason
        )
    }

    private data class MarkerCand3250(
        val centerF: Point,
        val centerS: Point,
        val areaS: Double,
        val maxCos: Double,
        val darkScore: Double,
        val nestedScore: Double,
        val score: Double
    )

    private data class MarkerPick3250(
        val tl: MarkerCand3250,
        val tr: MarkerCand3250,
        val br: MarkerCand3250,
        val bl: MarkerCand3250,
        val quality: Double,
        val thetaDeg: Double
    ) {
        fun orderedCenters3250(): List<PointF> =
            listOf(
                PointF(tl.centerF.x.toFloat(), tl.centerF.y.toFloat()),
                PointF(tr.centerF.x.toFloat(), tr.centerF.y.toFloat()),
                PointF(br.centerF.x.toFloat(), br.centerF.y.toFloat()),
                PointF(bl.centerF.x.toFloat(), bl.centerF.y.toFloat())
            )
    }

    private fun detectMarkers3250(rgbaFull: Mat): MarkerPick3250? {
        val wFull = rgbaFull.cols()
        val hFull = rgbaFull.rows()
        val scale = if (wFull > DETECT_MAX_W) DETECT_MAX_W.toDouble() / wFull else 1.0
        val wS = (wFull * scale).roundToInt().coerceAtLeast(64)
        val hS = (hFull * scale).roundToInt().coerceAtLeast(64)
        val actualScaleX = wS.toDouble() / wFull.toDouble()
        val actualScaleY = hS.toDouble() / hFull.toDouble()
        Log.i(
            PRECAL_TAG,
            "PRECAL_RESIZE_SCALE_AUDIT3250 " +
                "idealScale=${scale.fmt3250()} actualScaleX=${actualScaleX.fmt3250()} " +
                "actualScaleY=${actualScaleY.fmt3250()} errX=${(actualScaleX - scale).fmt3250()} " +
                "errY=${(actualScaleY - scale).fmt3250()}"
        )

        val rgbaS = Mat()
        if (scale != 1.0) {
            Imgproc.resize(rgbaFull, rgbaS, Size(wS.toDouble(), hS.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
        } else {
            rgbaFull.copyTo(rgbaS)
        }

        val gray = Mat()
        Imgproc.cvtColor(rgbaS, gray, Imgproc.COLOR_RGBA2GRAY)
        Imgproc.GaussianBlur(gray, gray, Size(5.0, 5.0), 0.0)

        val binInv = Mat()
        Imgproc.threshold(gray, binInv, 0.0, 255.0, Imgproc.THRESH_BINARY_INV + Imgproc.THRESH_OTSU)
        val k = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0))
        Imgproc.morphologyEx(binInv, binInv, Imgproc.MORPH_CLOSE, k, Point(-1.0, -1.0), 1)

        val contours = ArrayList<MatOfPoint>()
        val hierarchy = Mat()
        Imgproc.findContours(binInv, contours, hierarchy, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)

        val imgArea = wS.toDouble() * hS.toDouble()
        val minArea = max(300.0, imgArea * 0.00004)
        val maxArea = min(imgArea * 0.08, imgArea)
        val cornerW = (CORNER_FRAC * wS).roundToInt()
        val cornerH = (CORNER_FRAC * hS).roundToInt()

        fun inCorner(p: Point): Boolean {
            val tl = p.x < cornerW && p.y < cornerH
            val tr = p.x >= wS - cornerW && p.y < cornerH
            val bl = p.x < cornerW && p.y >= hS - cornerH
            val br = p.x >= wS - cornerW && p.y >= hS - cornerH
            return tl || tr || bl || br
        }

        val cands = ArrayList<MarkerCand3250>()
        for (cnt in contours) {
            val area = Imgproc.contourArea(cnt)
            if (area < minArea || area > maxArea) continue

            val cnt2f = MatOfPoint2f(*cnt.toArray())
            val peri = Imgproc.arcLength(cnt2f, true)
            if (peri <= 1.0) {
                cnt2f.release()
                continue
            }

            val approx2f = MatOfPoint2f()
            Imgproc.approxPolyDP(cnt2f, approx2f, 0.02 * peri, true)
            val pts = approx2f.toArray()
            if (pts.size != 4) {
                cnt2f.release()
                approx2f.release()
                continue
            }

            val approx = MatOfPoint(*pts)
            if (!Imgproc.isContourConvex(approx)) {
                cnt2f.release()
                approx2f.release()
                approx.release()
                continue
            }

            val rect = Imgproc.boundingRect(approx)
            val ar = rect.width.toDouble() / rect.height.toDouble().coerceAtLeast(1.0)
            val maxCos = maxAngleCos3250(pts)
            if (ar !in 0.70..1.30 || maxCos > 0.38) {
                cnt2f.release()
                approx2f.release()
                approx.release()
                continue
            }

            val m = Imgproc.moments(approx)
            if (abs(m.m00) < 1e-6) {
                cnt2f.release()
                approx2f.release()
                approx.release()
                continue
            }

            val centerS = Point(m.m10 / m.m00, m.m01 / m.m00)
            if (!inCorner(centerS)) {
                cnt2f.release()
                approx2f.release()
                approx.release()
                continue
            }

            val darkScore = darkFillScore3250(gray, rect)
            val nestedScore = nestedMarkerScore3250(binInv, rect)
            if (darkScore < 0.20 && nestedScore < 0.20) {
                cnt2f.release()
                approx2f.release()
                approx.release()
                continue
            }

            val centerF =
                if (scale != 1.0) Point(centerS.x / actualScaleX, centerS.y / actualScaleY) else Point(centerS.x, centerS.y)
            val cornerBoost = (hypot(centerS.x - wS * 0.5, centerS.y - hS * 0.5) /
                hypot(wS * 0.5, hS * 0.5)).coerceIn(0.0, 1.0)
            val score = area *
                (1.0 - maxCos).coerceAtLeast(0.0) *
                (0.45 + 0.55 * max(darkScore, nestedScore)) *
                (0.70 + 0.30 * cornerBoost)

            cands.add(
                MarkerCand3250(
                    centerF = centerF,
                    centerS = centerS,
                    areaS = area,
                    maxCos = maxCos,
                    darkScore = darkScore,
                    nestedScore = nestedScore,
                    score = score
                )
            )

            cnt2f.release()
            approx2f.release()
            approx.release()
        }

        contours.forEach { it.release() }
        hierarchy.release()
        k.release()
        binInv.release()
        gray.release()
        rgbaS.release()

        if (cands.size < 4) return null

        val tlList = cands.filter { it.centerS.x < cornerW && it.centerS.y < cornerH }
            .sortedByDescending { it.score }
            .take(TOPK_PER_QUAD)
        val trList = cands.filter { it.centerS.x >= wS - cornerW && it.centerS.y < cornerH }
            .sortedByDescending { it.score }
            .take(TOPK_PER_QUAD)
        val blList = cands.filter { it.centerS.x < cornerW && it.centerS.y >= hS - cornerH }
            .sortedByDescending { it.score }
            .take(TOPK_PER_QUAD)
        val brList = cands.filter { it.centerS.x >= wS - cornerW && it.centerS.y >= hS - cornerH }
            .sortedByDescending { it.score }
            .take(TOPK_PER_QUAD)

        if (tlList.isEmpty() || trList.isEmpty() || blList.isEmpty() || brList.isEmpty()) return null

        var best: MarkerPick3250? = null
        var bestScore = Double.NEGATIVE_INFINITY
        val centerFull = Point(wFull * 0.5, hFull * 0.5)

        for (tl in tlList) for (tr in trList) for (br in brList) for (bl in blList) {
            val wTop = dist(tl.centerF, tr.centerF)
            val wBot = dist(bl.centerF, br.centerF)
            val hLeft = dist(tl.centerF, bl.centerF)
            val hRight = dist(tr.centerF, br.centerF)
            val d1 = dist(tl.centerF, br.centerF)
            val d2 = dist(tr.centerF, bl.centerF)
            if (wTop < 10.0 || wBot < 10.0 || hLeft < 10.0 || hRight < 10.0) continue

            val geomPenalty =
                abs(wTop / wBot - 1.0) +
                    abs(hLeft / hRight - 1.0) +
                    abs(d1 / d2 - 1.0)
            val quadCx = (tl.centerF.x + tr.centerF.x + br.centerF.x + bl.centerF.x) * 0.25
            val quadCy = (tl.centerF.y + tr.centerF.y + br.centerF.y + bl.centerF.y) * 0.25
            val centerPenalty = hypot(quadCx - centerFull.x, quadCy - centerFull.y) /
                hypot(centerFull.x, centerFull.y).coerceAtLeast(1.0)

            val areaVals = listOf(tl.areaS, tr.areaS, br.areaS, bl.areaS)
            val areaMed = robustMedian3250(areaVals)
            val areaSpread = areaVals.maxOf { relErr3250(it, areaMed) }
            val quality = (
                0.55 / (1.0 + geomPenalty) +
                    0.25 / (1.0 + centerPenalty) +
                    0.20 / (1.0 + areaSpread)
                ).coerceIn(0.0, 1.0)
            val score = (tl.score + tr.score + br.score + bl.score) * quality
            if (score > bestScore) {
                bestScore = score
                best = MarkerPick3250(
                    tl = tl,
                    tr = tr,
                    br = br,
                    bl = bl,
                    quality = quality,
                    thetaDeg = Math.toDegrees(atan2(tr.centerF.y - tl.centerF.y, tr.centerF.x - tl.centerF.x))
                )
            }
        }

        return best
    }

    private data class CircleRect3250(
        val center: PointF,
        val radiusPx: Double,
        val diameterPx: Double,
        val coverage: Double,
        val madRel: Double
    )

    private fun detectCircleRectified3250(rgbaRect: Mat, pxPerMmMarkers: Double): CircleRect3250? {
        val gray = Mat()
        Imgproc.cvtColor(rgbaRect, gray, Imgproc.COLOR_RGBA2GRAY)
        Imgproc.GaussianBlur(gray, gray, Size(5.0, 5.0), 0.0)

        val circles = Mat()
        val minDim = min(gray.cols(), gray.rows())
        Imgproc.HoughCircles(
            gray,
            circles,
            Imgproc.HOUGH_GRADIENT,
            1.4,
            minDim * 0.35,
            120.0,
            28.0,
            (minDim * 0.25).roundToInt(),
            (minDim * 0.45).roundToInt()
        )

        if (circles.empty()) {
            gray.release()
            circles.release()
            return null
        }

        val edges = Mat()
        Imgproc.Canny(gray, edges, 50.0, 150.0)
        val edgeU8 = matToU83250(edges)

        val expectedCx = rgbaRect.cols() * 0.5
        val expectedCy = rgbaRect.rows() * 0.5
        val expectedR = 0.5 * CIRCLE_DIAMETER_MM * pxPerMmMarkers

        var best: CircleRect3250? = null
        var bestScore = Double.NEGATIVE_INFINITY

        for (i in 0 until circles.cols()) {
            val c = circles.get(0, i) ?: continue
            if (c.size < 3) continue
            val cx = c[0]
            val cy = c[1]
            val r0 = c[2]

            val sweep = radialSweep3250(edgeU8, edges.cols(), edges.rows(), cx, cy, r0)
            if (!sweep.radius.isFinite() || sweep.coverage < 0.65) continue
            val centerErr = hypot(cx - expectedCx, cy - expectedCy) / minDim.coerceAtLeast(1).toDouble()
            val radiusErr = relErr3250(sweep.radius, expectedR)
            val score = 3.0 * sweep.coverage - 2.0 * sweep.madRel - 1.2 * centerErr - radiusErr
            if (score > bestScore) {
                bestScore = score
                best = CircleRect3250(
                    center = PointF(cx.toFloat(), cy.toFloat()),
                    radiusPx = sweep.radius,
                    diameterPx = 2.0 * sweep.radius,
                    coverage = sweep.coverage,
                    madRel = sweep.madRel
                )
            }
        }

        edges.release()
        gray.release()
        circles.release()
        return best
    }

    private data class BarRect3250(
        val p1: PointF,
        val p2: PointF,
        val lengthPx: Double
    )

    private fun detectBarRectified3250(rgbaRect: Mat, pxPerMmMarkers: Double): BarRect3250? {
        val gray = Mat()
        Imgproc.cvtColor(rgbaRect, gray, Imgproc.COLOR_RGBA2GRAY)
        Imgproc.GaussianBlur(gray, gray, Size(3.0, 3.0), 0.0)
        val edges = Mat()
        Imgproc.Canny(gray, edges, 50.0, 150.0)

        val w = edges.cols()
        val h = edges.rows()
        val roi = Rect(
            (w * 0.05).roundToInt(),
            (h * 0.72).roundToInt(),
            (w * 0.90).roundToInt(),
            (h * 0.25).roundToInt()
        )
        val band = edges.submat(roi)
        val lines = Mat()
        val expectedLen = BAR_LENGTH_MM * pxPerMmMarkers

        Imgproc.HoughLinesP(
            band,
            lines,
            1.0,
            Math.PI / 180.0,
            70,
            expectedLen * 0.45,
            30.0
        )

        var best: BarRect3250? = null
        var bestScore = Double.NEGATIVE_INFINITY
        for (i in 0 until lines.rows()) {
            val l = lines.get(i, 0) ?: continue
            val x1 = l[0] + roi.x
            val y1 = l[1] + roi.y
            val x2 = l[2] + roi.x
            val y2 = l[3] + roi.y
            val dx = x2 - x1
            val dy = y2 - y1
            val len = hypot(dx, dy)
            if (len < expectedLen * 0.35) continue

            val horizontalErr = abs(dy) / len.coerceAtLeast(1.0)
            val lenErr = relErr3250(len, expectedLen)
            val midX = (x1 + x2) * 0.5
            val centerErr = abs(midX - w * 0.5) / w.coerceAtLeast(1).toDouble()
            val score = len / expectedLen - 2.0 * horizontalErr - 1.2 * lenErr - 0.8 * centerErr
            if (score > bestScore) {
                bestScore = score
                best = BarRect3250(
                    p1 = PointF(x1.toFloat(), y1.toFloat()),
                    p2 = PointF(x2.toFloat(), y2.toFloat()),
                    lengthPx = len
                )
            }
        }

        lines.release()
        band.release()
        edges.release()
        gray.release()
        return best
    }

    private data class Sweep3250(
        val radius: Double,
        val coverage: Double,
        val madRel: Double
    )

    private fun radialSweep3250(
        edges: ByteArray,
        w: Int,
        h: Int,
        cx: Double,
        cy: Double,
        r0: Double
    ): Sweep3250 {
        val radii = ArrayList<Double>(180)
        val band = (r0 * 0.12).coerceIn(20.0, 160.0).roundToInt()

        fun at(x: Int, y: Int): Boolean =
            x in 0 until w && y in 0 until h && ((edges[y * w + x].toInt() and 0xFF) != 0)

        var total = 0
        var hits = 0
        for (a in 0 until 360 step 2) {
            total++
            val th = Math.toRadians(a.toDouble())
            val dx = cos(th)
            val dy = sin(th)
            var bestR = Double.NaN
            var bestD = Int.MAX_VALUE
            for (d in -band..band) {
                val rr = r0 + d
                if (rr <= 1.0) continue
                val x = (cx + rr * dx).roundToInt()
                val y = (cy + rr * dy).roundToInt()
                if (at(x, y) && abs(d) < bestD) {
                    bestD = abs(d)
                    bestR = rr
                }
            }
            if (bestR.isFinite()) {
                hits++
                radii.add(bestR)
            }
        }

        if (radii.isEmpty()) return Sweep3250(Double.NaN, 0.0, Double.POSITIVE_INFINITY)
        radii.sort()
        val med = radii[radii.size / 2]
        val dev = radii.map { abs(it - med) }.sorted()
        val mad = dev[dev.size / 2]
        return Sweep3250(
            radius = med,
            coverage = hits.toDouble() / total.toDouble().coerceAtLeast(1.0),
            madRel = mad / med.coerceAtLeast(1e-6)
        )
    }

    private fun nestedMarkerScore3250(binInv: Mat, rect: Rect): Double {
        val x0 = rect.x.coerceIn(0, binInv.cols() - 2)
        val y0 = rect.y.coerceIn(0, binInv.rows() - 2)
        val rw = rect.width.coerceIn(2, binInv.cols() - x0)
        val rh = rect.height.coerceIn(2, binInv.rows() - y0)
        val roi = binInv.submat(Rect(x0, y0, rw, rh))

        val bw = max(2, (0.16 * rw).roundToInt())
        val bh = max(2, (0.16 * rh).roundToInt())
        val outerMean = Core.mean(roi).`val`[0]
        val mid = roi.submat(Rect(bw, bh, (rw - 2 * bw).coerceAtLeast(2), (rh - 2 * bh).coerceAtLeast(2)))
        val midMean = Core.mean(mid).`val`[0]
        val cx0 = (0.40 * rw).roundToInt().coerceIn(0, rw - 2)
        val cy0 = (0.40 * rh).roundToInt().coerceIn(0, rh - 2)
        val center = roi.submat(Rect(cx0, cy0, (0.20 * rw).roundToInt().coerceIn(2, rw - cx0), (0.20 * rh).roundToInt().coerceIn(2, rh - cy0)))
        val centerMean = Core.mean(center).`val`[0]

        center.release()
        mid.release()
        roi.release()

        val borderOk = ((outerMean - 70.0) / 185.0).coerceIn(0.0, 1.0)
        val holeOk = ((150.0 - midMean) / 150.0).coerceIn(0.0, 1.0)
        val dotOk = ((centerMean - 70.0) / 185.0).coerceIn(0.0, 1.0)
        return (0.40 * borderOk + 0.35 * holeOk + 0.25 * dotOk).coerceIn(0.0, 1.0)
    }

    private fun darkFillScore3250(gray: Mat, rect: Rect): Double {
        val x0 = rect.x.coerceIn(0, gray.cols() - 2)
        val y0 = rect.y.coerceIn(0, gray.rows() - 2)
        val rw = rect.width.coerceIn(2, gray.cols() - x0)
        val rh = rect.height.coerceIn(2, gray.rows() - y0)
        val roi = gray.submat(Rect(x0, y0, rw, rh))
        val mean = Core.mean(roi).`val`[0]
        roi.release()
        return ((210.0 - mean) / 210.0).coerceIn(0.0, 1.0)
    }

    private fun maxAngleCos3250(pts: Array<Point>): Double {
        val c = Point(
            pts.sumOf { it.x } / pts.size.toDouble(),
            pts.sumOf { it.y } / pts.size.toDouble()
        )
        val ordered = pts.sortedBy { atan2(it.y - c.y, it.x - c.x) }

        fun cosAngle(a: Point, b: Point, c0: Point): Double {
            val abx = a.x - b.x
            val aby = a.y - b.y
            val cbx = c0.x - b.x
            val cby = c0.y - b.y
            val dot = abx * cbx + aby * cby
            val lab = hypot(abx, aby)
            val lcb = hypot(cbx, cby)
            if (lab < 1e-6 || lcb < 1e-6) return 1.0
            return abs(dot / (lab * lcb))
        }

        var out = 0.0
        for (i in ordered.indices) {
            out = max(out, cosAngle(ordered[(i + 3) % 4], ordered[i], ordered[(i + 1) % 4]))
        }
        return out
    }

    private fun matToU83250(m: Mat): ByteArray {
        val n = (m.total() * m.channels()).toInt()
        val out = ByteArray(n)
        if (m.isContinuous) {
            m.get(0, 0, out)
        } else {
            val tmp = m.clone()
            tmp.get(0, 0, out)
            tmp.release()
        }
        return out
    }

    private fun fail(reason: String): TemplateGeometryResult3250 {
        Log.w(TAG, "PAPER_SCALE3250 fail reason=$reason templateVersion=$TEMPLATE_VERSION")
        return TemplateGeometryResult3250(
            ok = false,
            rectifiedBitmap = null,
            homography = null,
            pxPerMmUsed = Double.NaN,
            pxPerMmMarkersX = Double.NaN,
            pxPerMmMarkersY = Double.NaN,
            pxPerMmCircle = Double.NaN,
            pxPerMmBar = Double.NaN,
            markerCentersOriginal = emptyList(),
            markerCentersTarget = emptyList(),
            markerCentersRectified = emptyList(),
            circleCenterRectified = null,
            circleDiameterPx = Double.NaN,
            barEndpointsRectified = null,
            barLengthPx = Double.NaN,
            confidence = 0.0,
            templateVersion = TEMPLATE_VERSION,
            reason = reason
        )
    }

    private fun robustMedian3250(values: List<Double>): Double {
        if (values.isEmpty()) return Double.NaN
        val sorted = values.sorted()
        val n = sorted.size
        return if (n % 2 == 1) {
            sorted[n / 2]
        } else {
            0.5 * (sorted[n / 2 - 1] + sorted[n / 2])
        }
    }

    private fun mapPoints3250(h: Mat, pts: List<Point>): List<PointF> {
        if (pts.isEmpty()) return emptyList()
        val src = MatOfPoint2f(*pts.toTypedArray())
        val dst = MatOfPoint2f()
        return try {
            Core.perspectiveTransform(src, dst, h)
            dst.toArray().map { it.toPointF() }
        } finally {
            src.release()
            dst.release()
        }
    }

    private fun maxTargetCenterErr3250(
        measured: List<PointF>,
        target: List<PointF>,
        spanPx: Double
    ): Double {
        if (measured.size < 4 || target.size < 4 || !spanPx.isFinite() || spanPx <= 1e-6) {
            return Double.POSITIVE_INFINITY
        }
        var out = 0.0
        for (i in 0 until 4) {
            val d = hypot(
                measured[i].x.toDouble() - target[i].x.toDouble(),
                measured[i].y.toDouble() - target[i].y.toDouble()
            ) / spanPx
            if (d > out) out = d
        }
        return out
    }

    private fun relErr3250(a: Double, b: Double): Double {
        if (!a.isFinite() || !b.isFinite()) return Double.POSITIVE_INFINITY
        val den = ((abs(a) + abs(b)) * 0.5).coerceAtLeast(1e-6)
        return abs(a - b) / den
    }

    private fun ratio3250(a: Double?, b: Double?): Double {
        if (a == null || b == null || !a.isFinite() || !b.isFinite() || b <= 1e-6) return Double.NaN
        return a / b
    }

    private fun dist(a: Point, b: Point): Double = hypot(a.x - b.x, a.y - b.y)

    private fun Point.toPointF(): PointF = PointF(x.toFloat(), y.toFloat())

    private fun Double.fmt3250(): String =
        if (!isFinite()) "NaN" else "%.4f".format(this)
}
