package com.dg.precaldnp.vision

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import android.graphics.RectF
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class FrontMaskResult3250(
    val ok: Boolean,
    val workMaskU8: ByteArray,
    val rimBodyMaskU8: ByteArray,
    val innerBoundaryMaskU8: ByteArray,
    val lensInteriorMaskU8: ByteArray,
    val flattenMaskU8: ByteArray,
    val w: Int,
    val h: Int,
    val roi: Rect,
    // Auditoría pasiva de una guía externa (por ejemplo ONNX).
    val guideUsed3250: Boolean = false,
    val guideNz3250: Int = 0,
    val guideCommonRimNz3250: Int = 0,
    val observedRimWidthMedianPx3250: Float = Float.NaN,
    val observedRimWidthP75Px3250: Float = Float.NaN
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as FrontMaskResult3250
        if (ok != other.ok) return false
        if (w != other.w) return false
        if (h != other.h) return false
        if (!workMaskU8.contentEquals(other.workMaskU8)) return false
        if (!rimBodyMaskU8.contentEquals(other.rimBodyMaskU8)) return false
        if (!innerBoundaryMaskU8.contentEquals(other.innerBoundaryMaskU8)) return false
        if (!lensInteriorMaskU8.contentEquals(other.lensInteriorMaskU8)) return false
        if (!flattenMaskU8.contentEquals(other.flattenMaskU8)) return false
        if (roi != other.roi) return false
        return true
    }

    override fun hashCode(): Int {
        var result = ok.hashCode()
        result = 31 * result + w
        result = 31 * result + h
        result = 31 * result + workMaskU8.contentHashCode()
        result = 31 * result + rimBodyMaskU8.contentHashCode()
        result = 31 * result + innerBoundaryMaskU8.contentHashCode()
        result = 31 * result + lensInteriorMaskU8.contentHashCode()
        result = 31 * result + flattenMaskU8.contentHashCode()
        result = 31 * result + roi.hashCode()
        return result
    }
}

data class FrontMaskRoiResult3250(
    val ok: Boolean,
    val workMaskRoiU83250: ByteArray,
    val rimBodyMaskRoiU83250: ByteArray,
    val innerBoundaryMaskRoiU83250: ByteArray,
    val lensInteriorMaskRoiU83250: ByteArray,
    val flattenMaskRoiU83250: ByteArray,
    val w3250: Int,
    val h3250: Int
)

@Suppress("REDUNDANT_CALL_OF_CONVERSION_METHOD")
object GlassesFrontMasker3250 {

    fun build(
        src: Bitmap,
        pLeft: PointF?,
        pRight: PointF?,
        seedLeft3250: PointF? = null,
        seedRight3250: PointF? = null,
        seedLeftBox3250: RectF? = null,
        seedRightBox3250: RectF? = null,
        browBottomY: Float? = null,
        growPx: Int = 4,
        filPolysGlobal3250: List<List<PointF>> = emptyList(),
        // Debe tener exactamente src.width * src.height. Sólo siembra GrabCut;
        // no reemplaza la evidencia de imagen ni se convierte en autoridad.
        guideMaskU83250: ByteArray? = null
    ): FrontMaskResult3250 {

        val w = src.width
        val h = src.height
        val empty = ByteArray(w * h)
        if (filPolysGlobal3250.any { it.size >= 8 }) {
            return buildFromFilPolys3250(
                w = w,
                h = h,
                filPolysGlobal3250 = filPolysGlobal3250,
                growPx = growPx
            )
        }

        if (pLeft == null || pRight == null) {
            return FrontMaskResult3250(
                ok = false,
                workMaskU8 = empty,
                rimBodyMaskU8 = empty,
                innerBoundaryMaskU8 = empty,
                lensInteriorMaskU8 = empty,
                flattenMaskU8 = empty,
                w = w,
                h = h,
                roi = Rect(0, 0, w, h)
            )
        }

        val pd = abs(pRight.x - pLeft.x).coerceAtLeast(60f)
        val minPx = min(pLeft.x, pRight.x)
        val maxPx = max(pLeft.x, pRight.x)
        val minPy = min(pLeft.y, pRight.y)
        val maxPy = max(pLeft.y, pRight.y)

        val seedBoxes3250 = listOfNotNull(seedLeftBox3250, seedRightBox3250)

        val x0 = if (seedBoxes3250.isNotEmpty()) {
            val minSeedX = seedBoxes3250.minOf { it.left }
            val padSeedX = seedBoxes3250.maxOf { it.width() } * 0.35f
            floor((minSeedX - padSeedX).toDouble()).toInt().coerceIn(0, w - 2)
        } else {
            floor((minPx - 1.05f * pd).toDouble()).toInt().coerceIn(0, w - 2)
        }

        val x1 = if (seedBoxes3250.isNotEmpty()) {
            val maxSeedX = seedBoxes3250.maxOf { it.right }
            val padSeedX = seedBoxes3250.maxOf { it.width() } * 0.35f
            ceil((maxSeedX + padSeedX).toDouble()).toInt().coerceIn(x0 + 2, w)
        } else {
            ceil((maxPx + 1.05f * pd).toDouble()).toInt().coerceIn(x0 + 2, w)
        }

        val y0 = if (seedBoxes3250.isNotEmpty()) {
            val minSeedY = seedBoxes3250.minOf { it.top }
            val padSeedY = seedBoxes3250.maxOf { it.height() } * 0.45f
            floor((minSeedY - padSeedY).toDouble()).toInt().coerceIn(0, h - 2)
        } else {
            val y0Base = browBottomY ?: (minPy - 0.80f * pd)
            floor((y0Base - 0.20f * pd).toDouble()).toInt().coerceIn(0, h - 2)
        }

        val y1 = if (seedBoxes3250.isNotEmpty()) {
            val maxSeedY = seedBoxes3250.maxOf { it.bottom }
            val padSeedY = seedBoxes3250.maxOf { it.height() } * 0.55f
            ceil((maxSeedY + padSeedY).toDouble()).toInt().coerceIn(y0 + 2, h)
        } else {
            ceil((maxPy + 0.95f * pd).toDouble()).toInt().coerceIn(y0 + 2, h)
        }

        val roiRect = Rect(x0, y0, x1 - x0, y1 - y0)

        val rgba = Mat()
        val bgr = Mat()
        val gcMask: Mat
        val seed = Mat.zeros(roiRect.height, roiRect.width, CvType.CV_8U)

        Utils.bitmapToMat(src, rgba)

        when (rgba.channels()) {
            4 -> Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
            3 -> rgba.copyTo(bgr)
            else -> Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_GRAY2BGR)
        }

        val roiBgr: Mat = bgr.submat(roiRect)

        val roiW = roiRect.width
        val roiH = roiRect.height

        val seedL = seedLeft3250 ?: pLeft
        val seedR = seedRight3250 ?: pRight

        val l = Point((seedL.x - x0).toDouble(), (seedL.y - y0).toDouble())
        val r = Point((seedR.x - x0).toDouble(), (seedR.y - y0).toDouble())
        val seedBoxW3250 =
            listOfNotNull(seedLeftBox3250, seedRightBox3250)
                .map { it.width() }
                .takeIf { it.isNotEmpty() }
                ?.average()
                ?.toFloat()

        val seedBoxH3250 =
            listOfNotNull(seedLeftBox3250, seedRightBox3250)
                .map { it.height() }
                .takeIf { it.isNotEmpty() }
                ?.average()
                ?.toFloat()

        val lensRx = if (seedBoxW3250 != null && seedBoxW3250 > 10f) {
            max(24, (seedBoxW3250 * 0.50f).roundToInt())
        } else {
            max(24, (0.46f * pd).roundToInt())
        }

        val lensRy = if (seedBoxH3250 != null && seedBoxH3250 > 10f) {
            max(18, (seedBoxH3250 * 0.50f).roundToInt())
        } else {
            max(18, (0.38f * pd).roundToInt())
        }
        val lensBaseSize3250 = min(lensRx, lensRy).toFloat()

        val rimThicknessPx = max(3, (0.085f * lensBaseSize3250).roundToInt())
        val lensInsetPx = max(rimThicknessPx + 2, (0.18f * lensBaseSize3250).roundToInt())
        val innerBandPx = max(2, (0.045f * lensBaseSize3250).roundToInt())

        val frontLimitRoi = buildTwoLensFrontLimit3250(
            roiW = roiW,
            roiH = roiH,
            l = l,
            r = r,
            lensRx = lensRx,
            lensRy = lensRy,
            rimThicknessPx = rimThicknessPx,
            growPx = growPx,
            pd = pd
        )

        gcMask = Mat(roiH, roiW, CvType.CV_8U, Scalar(Imgproc.GC_PR_BGD.toDouble()))

        seedLens3250(gcMask, seed, l, lensRx, lensRy)
        seedLens3250(gcMask, seed, r, lensRx, lensRy)

        var guideRoi3250: Mat? = null
        var guideNz3250 = 0

        if (guideMaskU83250 != null && guideMaskU83250.size == w * h) {
            val guideFull3250 = Mat(h, w, CvType.CV_8U)
            guideFull3250.put(0, 0, guideMaskU83250)

            val guideSub3250 = guideFull3250.submat(roiRect)
            val guideBinary3250 = Mat()
            Imgproc.threshold(
                guideSub3250,
                guideBinary3250,
                0.0,
                255.0,
                Imgproc.THRESH_BINARY
            )

            val guideLimited3250 = Mat()
            Core.bitwise_and(guideBinary3250, frontLimitRoi, guideLimited3250)

            val guideCloseK3250 = Imgproc.getStructuringElement(
                Imgproc.MORPH_ELLIPSE,
                Size(5.0, 5.0)
            )
            Imgproc.morphologyEx(
                guideLimited3250,
                guideLimited3250,
                Imgproc.MORPH_CLOSE,
                guideCloseK3250
            )

            guideNz3250 = Core.countNonZero(guideLimited3250)
            if (guideNz3250 > 0) {
                // ONNX es semilla observada fuerte dentro del límite frontal.
                // El resto de la elipse continúa como probable foreground.
                gcMask.setTo(
                    Scalar(Imgproc.GC_FGD.toDouble()),
                    guideLimited3250
                )
                guideRoi3250 = guideLimited3250
            } else {
                guideLimited3250.release()
            }

            guideCloseK3250.release()
            guideBinary3250.release()
            guideSub3250.release()
            guideFull3250.release()
        }

        val borderX = max(4, (0.05f * roiW).roundToInt())
        val borderY = max(4, (0.05f * roiH).roundToInt())

        fillRect(gcMask, 0, 0, roiW - 1, borderY, Imgproc.GC_BGD)
        fillRect(gcMask, 0, roiH - 1 - borderY, roiW - 1, roiH - 1, Imgproc.GC_BGD)
        fillRect(gcMask, 0, 0, borderX, roiH - 1, Imgproc.GC_BGD)
        fillRect(gcMask, roiW - 1 - borderX, 0, roiW - 1, roiH - 1, Imgproc.GC_BGD)

        val bgdModel = Mat()
        val fgdModel = Mat()
        val rectInit = Rect(1, 1, max(2, roiW - 2), max(2, roiH - 2))

        Imgproc.grabCut(
            roiBgr,
            gcMask,
            rectInit,
            bgdModel,
            fgdModel,
            5,
            Imgproc.GC_INIT_WITH_MASK
        )

        val fg = Mat()
        val pfg = Mat()
        val bin = Mat()

        Core.compare(gcMask, Scalar(Imgproc.GC_FGD.toDouble()), fg, Core.CMP_EQ)
        Core.compare(gcMask, Scalar(Imgproc.GC_PR_FGD.toDouble()), pfg, Core.CMP_EQ)
        Core.bitwise_or(fg, pfg, bin)

        val closeK = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size(
                odd(max(5, (0.08f * pd).roundToInt())).toDouble(),
                odd(max(5, (0.08f * pd).roundToInt())).toDouble()
            )
        )
        val openK = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size(
                odd(max(3, (0.03f * pd).roundToInt())).toDouble(),
                odd(max(3, (0.03f * pd).roundToInt())).toDouble()
            )
        )
        val seedDilK = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size(
                odd(max(7, (0.10f * pd).roundToInt())).toDouble(),
                odd(max(7, (0.10f * pd).roundToInt())).toDouble()
            )
        )

        Imgproc.morphologyEx(bin, bin, Imgproc.MORPH_CLOSE, closeK)
        Imgproc.morphologyEx(bin, bin, Imgproc.MORPH_OPEN, openK)

        val seedDil = Mat()
        Imgproc.dilate(seed, seedDil, seedDilK)

        val kept = keepSeededComponents(bin, seedDil)
        val filled = fillExternalContours(kept, 0.002 * roiW * roiH)

        Imgproc.morphologyEx(filled, filled, Imgproc.MORPH_CLOSE, closeK)

        if (growPx > 0) {
            val growK = Imgproc.getStructuringElement(
                Imgproc.MORPH_ELLIPSE,
                Size((growPx * 2 + 1).toDouble(), (growPx * 2 + 1).toDouble())
            )
            Imgproc.dilate(filled, filled, growK)
            growK.release()
        }

        val workRoi = Mat()
        Core.bitwise_and(filled, frontLimitRoi, workRoi)

        val cleanK = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size(
                odd(max(3, (0.025f * pd).roundToInt())).toDouble(),
                odd(max(3, (0.025f * pd).roundToInt())).toDouble()
            )
        )

        Imgproc.morphologyEx(workRoi, workRoi, Imgproc.MORPH_CLOSE, cleanK)

        val lensK = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size((lensInsetPx * 2 + 1).toDouble(), (lensInsetPx * 2 + 1).toDouble())
        )
        val innerBandK = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size((innerBandPx * 2 + 1).toDouble(), (innerBandPx * 2 + 1).toDouble())
        )

        val erodedForLens = Mat()
        Imgproc.erode(workRoi, erodedForLens, lensK)

        val rimBodyRoi = Mat()
        Core.subtract(workRoi, erodedForLens, rimBodyRoi)

        val rimKeepK = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size(
                odd(max(3, rimThicknessPx)).toDouble(),
                odd(max(3, rimThicknessPx)).toDouble()
            )
        )
        Imgproc.morphologyEx(rimBodyRoi, rimBodyRoi, Imgproc.MORPH_CLOSE, rimKeepK)

        val guideCommonRim3250 = Mat.zeros(roiH, roiW, CvType.CV_8U)
        guideRoi3250?.let { guide3250 ->
            Core.bitwise_and(guide3250, rimBodyRoi, guideCommonRim3250)
        }
        val guideCommonRimNz3250 = Core.countNonZero(guideCommonRim3250)
        val observedRimWidthStats3250 =
            robustStrokeWidthStats3250(guideCommonRim3250)

        val innerBandBase = Mat()
        Imgproc.dilate(erodedForLens, innerBandBase, innerBandK)

        val innerBoundaryRoi = Mat()
        Core.subtract(innerBandBase, erodedForLens, innerBoundaryRoi)
        Core.bitwise_and(innerBoundaryRoi, workRoi, innerBoundaryRoi)

        val lensInteriorRoi = erodedForLens.clone()
        val flattenRoi = buildFlattenWeightFromLensInterior3250(lensInteriorRoi)

        val fullWork = Mat.zeros(h, w, CvType.CV_8U)
        val fullRimBody = Mat.zeros(h, w, CvType.CV_8U)
        val fullInnerBoundary = Mat.zeros(h, w, CvType.CV_8U)
        val fullLensInterior = Mat.zeros(h, w, CvType.CV_8U)
        val fullFlatten = Mat.zeros(h, w, CvType.CV_8U)

        workRoi.copyTo(fullWork.submat(roiRect))
        rimBodyRoi.copyTo(fullRimBody.submat(roiRect))
        innerBoundaryRoi.copyTo(fullInnerBoundary.submat(roiRect))
        lensInteriorRoi.copyTo(fullLensInterior.submat(roiRect))
        flattenRoi.copyTo(fullFlatten.submat(roiRect))

        val workOut = ByteArray(w * h)
        val rimBodyOut = ByteArray(w * h)
        val innerBoundaryOut = ByteArray(w * h)
        val lensInteriorOut = ByteArray(w * h)
        val flattenOut = ByteArray(w * h)

        fullWork.get(0, 0, workOut)
        fullRimBody.get(0, 0, rimBodyOut)
        fullInnerBoundary.get(0, 0, innerBoundaryOut)
        fullLensInterior.get(0, 0, lensInteriorOut)
        fullFlatten.get(0, 0, flattenOut)

        fullWork.release()
        fullRimBody.release()
        fullInnerBoundary.release()
        fullLensInterior.release()
        fullFlatten.release()

        flattenRoi.release()
        lensInteriorRoi.release()
        innerBoundaryRoi.release()
        innerBandBase.release()
        rimBodyRoi.release()
        guideCommonRim3250.release()
        guideRoi3250?.release()
        erodedForLens.release()
        lensK.release()
        innerBandK.release()
        rimKeepK.release()
        cleanK.release()
        workRoi.release()
        frontLimitRoi.release()
        filled.release()
        kept.release()
        seedDil.release()
        seed.release()
        closeK.release()
        openK.release()
        seedDilK.release()
        bin.release()
        fg.release()
        pfg.release()
        bgdModel.release()
        fgdModel.release()
        gcMask.release()
        roiBgr.release()
        bgr.release()
        rgba.release()

        return FrontMaskResult3250(
            ok = true,
            workMaskU8 = workOut,
            rimBodyMaskU8 = rimBodyOut,
            innerBoundaryMaskU8 = innerBoundaryOut,
            lensInteriorMaskU8 = lensInteriorOut,
            flattenMaskU8 = flattenOut,
            w = w,
            h = h,
            roi = roiRect,
            guideUsed3250 = guideNz3250 > 0,
            guideNz3250 = guideNz3250,
            guideCommonRimNz3250 = guideCommonRimNz3250,
            observedRimWidthMedianPx3250 = observedRimWidthStats3250.first,
            observedRimWidthP75Px3250 = observedRimWidthStats3250.second
        )
    }

    fun buildFromFilPolysRoi3250(
        roiW3250: Int,
        roiH3250: Int,
        filPolysRoiLocal3250: List<List<PointF>>,
        growPx3250: Int
    ): FrontMaskRoiResult3250 {
        val n3250 = (roiW3250 * roiH3250).coerceAtLeast(0)
        val empty3250 = ByteArray(n3250)
        val validPolys3250 = filPolysRoiLocal3250.filter { it.size >= 8 }

        if (roiW3250 <= 0 || roiH3250 <= 0 || validPolys3250.isEmpty()) {
            return FrontMaskRoiResult3250(
                ok = false,
                workMaskRoiU83250 = empty3250,
                rimBodyMaskRoiU83250 = empty3250,
                innerBoundaryMaskRoiU83250 = empty3250,
                lensInteriorMaskRoiU83250 = empty3250,
                flattenMaskRoiU83250 = empty3250,
                w3250 = roiW3250,
                h3250 = roiH3250
            )
        }

        val contours3250 = ArrayList<MatOfPoint>()
        var minX3250 = Float.POSITIVE_INFINITY
        var minY3250 = Float.POSITIVE_INFINITY
        var maxX3250 = Float.NEGATIVE_INFINITY
        var maxY3250 = Float.NEGATIVE_INFINITY

        for (poly3250 in validPolys3250) {
            val pts3250 = poly3250.map { p3250 ->
                if (p3250.x < minX3250) minX3250 = p3250.x
                if (p3250.y < minY3250) minY3250 = p3250.y
                if (p3250.x > maxX3250) maxX3250 = p3250.x
                if (p3250.y > maxY3250) maxY3250 = p3250.y
                Point(
                    p3250.x.roundToInt().coerceIn(0, roiW3250 - 1).toDouble(),
                    p3250.y.roundToInt().coerceIn(0, roiH3250 - 1).toDouble()
                )
            }
            if (pts3250.size >= 3) {
                val contour3250 = MatOfPoint()
                contour3250.fromList(pts3250)
                contours3250 += contour3250
            }
        }

        if (contours3250.isEmpty()) {
            return FrontMaskRoiResult3250(
                ok = false,
                workMaskRoiU83250 = empty3250,
                rimBodyMaskRoiU83250 = empty3250,
                innerBoundaryMaskRoiU83250 = empty3250,
                lensInteriorMaskRoiU83250 = empty3250,
                flattenMaskRoiU83250 = empty3250,
                w3250 = roiW3250,
                h3250 = roiH3250
            )
        }

        val polyW3250 = (maxX3250 - minX3250).coerceAtLeast(1f)
        val polyH3250 = (maxY3250 - minY3250).coerceAtLeast(1f)
        val base3250 = min(polyW3250, polyH3250)
        val rimThicknessPx3250 = max(4, (base3250 * 0.040f).roundToInt())
        val innerBandPx3250 = max(2, (base3250 * 0.018f).roundToInt())
        val lensInsetPx3250 = max(rimThicknessPx3250 + 2, (base3250 * 0.075f).roundToInt())

        val lensFill3250 = Mat.zeros(roiH3250, roiW3250, CvType.CV_8U)
        val rimBody3250 = Mat.zeros(roiH3250, roiW3250, CvType.CV_8U)
        Imgproc.fillPoly(lensFill3250, contours3250, Scalar(255.0))
        Imgproc.drawContours(rimBody3250, contours3250, -1, Scalar(255.0), rimThicknessPx3250 * 2 + 1)

        val work3250 = Mat()
        Core.bitwise_or(lensFill3250, rimBody3250, work3250)
        if (growPx3250 > 0) {
            val growK3250 = Imgproc.getStructuringElement(
                Imgproc.MORPH_ELLIPSE,
                Size((growPx3250 * 2 + 1).toDouble(), (growPx3250 * 2 + 1).toDouble())
            )
            Imgproc.dilate(work3250, work3250, growK3250)
            growK3250.release()
        }

        val lensK3250 = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size((lensInsetPx3250 * 2 + 1).toDouble(), (lensInsetPx3250 * 2 + 1).toDouble())
        )
        val innerK3250 = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size((innerBandPx3250 * 2 + 1).toDouble(), (innerBandPx3250 * 2 + 1).toDouble())
        )

        val lensInterior3250 = Mat()
        Imgproc.erode(lensFill3250, lensInterior3250, lensK3250)
        val dilatedInner3250 = Mat()
        Imgproc.dilate(lensFill3250, dilatedInner3250, innerK3250)
        val erodedInner3250 = Mat()
        Imgproc.erode(lensFill3250, erodedInner3250, innerK3250)
        val innerBoundary3250 = Mat()
        Core.subtract(dilatedInner3250, erodedInner3250, innerBoundary3250)
        Core.bitwise_and(innerBoundary3250, work3250, innerBoundary3250)
        Core.bitwise_or(rimBody3250, innerBoundary3250, rimBody3250)
        val flatten3250 = buildFlattenWeightFromLensInterior3250(lensInterior3250)

        val workOut3250 = ByteArray(n3250)
        val rimBodyOut3250 = ByteArray(n3250)
        val innerBoundaryOut3250 = ByteArray(n3250)
        val lensInteriorOut3250 = ByteArray(n3250)
        val flattenOut3250 = ByteArray(n3250)
        work3250.get(0, 0, workOut3250)
        rimBody3250.get(0, 0, rimBodyOut3250)
        innerBoundary3250.get(0, 0, innerBoundaryOut3250)
        lensInterior3250.get(0, 0, lensInteriorOut3250)
        flatten3250.get(0, 0, flattenOut3250)

        for (contour3250 in contours3250) contour3250.release()
        flatten3250.release()
        innerBoundary3250.release()
        erodedInner3250.release()
        dilatedInner3250.release()
        lensInterior3250.release()
        innerK3250.release()
        lensK3250.release()
        work3250.release()
        rimBody3250.release()
        lensFill3250.release()

        return FrontMaskRoiResult3250(
            ok = true,
            workMaskRoiU83250 = workOut3250,
            rimBodyMaskRoiU83250 = rimBodyOut3250,
            innerBoundaryMaskRoiU83250 = innerBoundaryOut3250,
            lensInteriorMaskRoiU83250 = lensInteriorOut3250,
            flattenMaskRoiU83250 = flattenOut3250,
            w3250 = roiW3250,
            h3250 = roiH3250
        )
    }

    fun renderFrontMaskRoiDebug3250(mask3250: FrontMaskRoiResult3250): Bitmap {
        val w3250 = mask3250.w3250.coerceAtLeast(1)
        val h3250 = mask3250.h3250.coerceAtLeast(1)
        val n3250 = w3250 * h3250
        val pixels3250 = IntArray(n3250)
        for (i3250 in 0 until n3250) {
            val work3250 = u8At3250(mask3250.workMaskRoiU83250, i3250)
            val rim3250 = u8At3250(mask3250.rimBodyMaskRoiU83250, i3250)
            val inner3250 = u8At3250(mask3250.innerBoundaryMaskRoiU83250, i3250)
            val lens3250 = u8At3250(mask3250.lensInteriorMaskRoiU83250, i3250)
            val flatten3250 = u8At3250(mask3250.flattenMaskRoiU83250, i3250)

            var r3250 = if (work3250 > 0) 34 else 0
            var g3250 = if (work3250 > 0) 34 else 0
            var b3250 = if (work3250 > 0) 34 else 0
            if (lens3250 > 0) b3250 = max(b3250, 145)
            if (rim3250 > 0) r3250 = max(r3250, 220)
            if (inner3250 > 0) g3250 = max(g3250, 245)
            if (flatten3250 > 0) {
                r3250 = max(r3250, 90 + flatten3250 / 2)
                b3250 = max(b3250, 90 + flatten3250 / 2)
            }
            pixels3250[i3250] = Color.rgb(
                r3250.coerceIn(0, 255),
                g3250.coerceIn(0, 255),
                b3250.coerceIn(0, 255)
            )
        }
        return Bitmap.createBitmap(pixels3250, w3250, h3250, Bitmap.Config.ARGB_8888)
    }

    private fun u8At3250(src3250: ByteArray, i3250: Int): Int =
        if (i3250 in src3250.indices) src3250[i3250].toInt() and 0xFF else 0

    /**
     * Estima el grosor observado del trazo binario sobre su eje medial.
     * Devuelve mediana y P75 del diámetro local en píxeles. Es auditoría para
     * decidir cuánto proteger de la máscara blanda de ceja; no es escala.
     */
    private fun robustStrokeWidthStats3250(mask3250: Mat): Pair<Float, Float> {
        if (mask3250.empty() || Core.countNonZero(mask3250) < 12) {
            return Float.NaN to Float.NaN
        }

        val distance3250 = Mat()
        Imgproc.distanceTransform(
            mask3250,
            distance3250,
            Imgproc.DIST_L2,
            3
        )

        val dilated3250 = Mat()
        val peakK3250 = Imgproc.getStructuringElement(
            Imgproc.MORPH_RECT,
            Size(3.0, 3.0)
        )
        Imgproc.dilate(distance3250, dilated3250, peakK3250)

        val n3250 = distance3250.rows() * distance3250.cols()
        val distanceValues3250 = FloatArray(n3250)
        val dilatedValues3250 = FloatArray(n3250)
        distance3250.get(0, 0, distanceValues3250)
        dilated3250.get(0, 0, dilatedValues3250)

        val widths3250 = ArrayList<Float>()
        for (i3250 in 0 until n3250) {
            val radius3250 = distanceValues3250[i3250]
            if (!radius3250.isFinite() || radius3250 < 0.75f) continue
            if (radius3250 + 0.05f < dilatedValues3250[i3250]) continue

            val width3250 = radius3250 * 2f
            if (width3250 in 1f..80f) widths3250 += width3250
        }

        peakK3250.release()
        dilated3250.release()
        distance3250.release()

        if (widths3250.size < 3) return Float.NaN to Float.NaN

        widths3250.sort()

        fun percentile3250(q3250: Float): Float {
            val pos3250 =
                (q3250.coerceIn(0f, 1f) * (widths3250.size - 1).toFloat())
            val lo3250 = floor(pos3250.toDouble()).toInt().coerceIn(widths3250.indices)
            val hi3250 = ceil(pos3250.toDouble()).toInt().coerceIn(widths3250.indices)
            val t3250 = pos3250 - lo3250.toFloat()
            return widths3250[lo3250] * (1f - t3250) + widths3250[hi3250] * t3250
        }

        return percentile3250(0.50f) to percentile3250(0.75f)
    }

    private fun buildFromFilPolys3250(
        w: Int,
        h: Int,
        filPolysGlobal3250: List<List<PointF>>,
        growPx: Int
    ): FrontMaskResult3250 {
        val validPolys3250 = filPolysGlobal3250
            .filter { it.size >= 8 }

        val empty = ByteArray(w * h)

        if (w <= 0 || h <= 0 || validPolys3250.isEmpty()) {
            return FrontMaskResult3250(
                ok = false,
                workMaskU8 = empty,
                rimBodyMaskU8 = empty,
                innerBoundaryMaskU8 = empty,
                lensInteriorMaskU8 = empty,
                flattenMaskU8 = empty,
                w = w,
                h = h,
                roi = Rect(0, 0, w, h)
            )
        }

        val contours3250 = ArrayList<MatOfPoint>()

        var minX3250 = Float.POSITIVE_INFINITY
        var minY3250 = Float.POSITIVE_INFINITY
        var maxX3250 = Float.NEGATIVE_INFINITY
        var maxY3250 = Float.NEGATIVE_INFINITY

        for (poly3250 in validPolys3250) {
            val pts3250 = poly3250.map {
                val x3250 = it.x.roundToInt().coerceIn(0, w - 1)
                val y3250 = it.y.roundToInt().coerceIn(0, h - 1)

                if (it.x < minX3250) minX3250 = it.x
                if (it.y < minY3250) minY3250 = it.y
                if (it.x > maxX3250) maxX3250 = it.x
                if (it.y > maxY3250) maxY3250 = it.y

                Point(x3250.toDouble(), y3250.toDouble())
            }

            if (pts3250.size >= 3) {
                val mop3250 = MatOfPoint()
                mop3250.fromList(pts3250)
                contours3250 += mop3250
            }
        }

        if (contours3250.isEmpty()) {
            return FrontMaskResult3250(
                ok = false,
                workMaskU8 = empty,
                rimBodyMaskU8 = empty,
                innerBoundaryMaskU8 = empty,
                lensInteriorMaskU8 = empty,
                flattenMaskU8 = empty,
                w = w,
                h = h,
                roi = Rect(0, 0, w, h)
            )
        }

        val polyW3250 = (maxX3250 - minX3250).coerceAtLeast(1f)
        val polyH3250 = (maxY3250 - minY3250).coerceAtLeast(1f)
        val base3250 = min(polyW3250, polyH3250)

        val rimThicknessPx3250 = max(4, (base3250 * 0.040f).roundToInt())
        val innerBandPx3250 = max(2, (base3250 * 0.018f).roundToInt())
        val lensInsetPx3250 = max(rimThicknessPx3250 + 2, (base3250 * 0.075f).roundToInt())

        val lensFill3250 = Mat.zeros(h, w, CvType.CV_8U)
        val rimBody3250 = Mat.zeros(h, w, CvType.CV_8U)

        Imgproc.fillPoly(lensFill3250, contours3250, Scalar(255.0))

        Imgproc.drawContours(
            rimBody3250,
            contours3250,
            -1,
            Scalar(255.0),
            rimThicknessPx3250 * 2 + 1
        )

        val work3250 = Mat()
        Core.bitwise_or(lensFill3250, rimBody3250, work3250)

        if (growPx > 0) {
            val growK3250 = Imgproc.getStructuringElement(
                Imgproc.MORPH_ELLIPSE,
                Size((growPx * 2 + 1).toDouble(), (growPx * 2 + 1).toDouble())
            )
            Imgproc.dilate(work3250, work3250, growK3250)
            growK3250.release()
        }

        val lensK3250 = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size((lensInsetPx3250 * 2 + 1).toDouble(), (lensInsetPx3250 * 2 + 1).toDouble())
        )

        val innerK3250 = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size((innerBandPx3250 * 2 + 1).toDouble(), (innerBandPx3250 * 2 + 1).toDouble())
        )

        val lensInterior3250 = Mat()
        Imgproc.erode(lensFill3250, lensInterior3250, lensK3250)

        val dilatedInner3250 = Mat()
        Imgproc.dilate(lensFill3250, dilatedInner3250, innerK3250)

        val erodedInner3250 = Mat()
        Imgproc.erode(lensFill3250, erodedInner3250, innerK3250)

        val innerBoundary3250 = Mat()
        Core.subtract(dilatedInner3250, erodedInner3250, innerBoundary3250)
        Core.bitwise_and(innerBoundary3250, work3250, innerBoundary3250)

        Core.bitwise_or(rimBody3250, innerBoundary3250, rimBody3250)

        val flatten3250 = buildFlattenWeightFromLensInterior3250(lensInterior3250)

        val workOut3250 = ByteArray(w * h)
        val rimBodyOut3250 = ByteArray(w * h)
        val innerBoundaryOut3250 = ByteArray(w * h)
        val lensInteriorOut3250 = ByteArray(w * h)
        val flattenOut3250 = ByteArray(w * h)

        work3250.get(0, 0, workOut3250)
        rimBody3250.get(0, 0, rimBodyOut3250)
        innerBoundary3250.get(0, 0, innerBoundaryOut3250)
        lensInterior3250.get(0, 0, lensInteriorOut3250)
        flatten3250.get(0, 0, flattenOut3250)

        val pad3250 = max(4, rimThicknessPx3250 + growPx + 2)

        val rx03250 = floor((minX3250 - pad3250).toDouble()).toInt().coerceIn(0, w - 2)
        val ry03250 = floor((minY3250 - pad3250).toDouble()).toInt().coerceIn(0, h - 2)
        val rx13250 = ceil((maxX3250 + pad3250).toDouble()).toInt().coerceIn(rx03250 + 2, w)
        val ry13250 = ceil((maxY3250 + pad3250).toDouble()).toInt().coerceIn(ry03250 + 2, h)

        val roi3250 = Rect(
            rx03250,
            ry03250,
            rx13250 - rx03250,
            ry13250 - ry03250
        )

        for (c3250 in contours3250) {
            c3250.release()
        }

        flatten3250.release()
        innerBoundary3250.release()
        erodedInner3250.release()
        dilatedInner3250.release()
        lensInterior3250.release()
        innerK3250.release()
        lensK3250.release()
        work3250.release()
        rimBody3250.release()
        lensFill3250.release()

        return FrontMaskResult3250(
            ok = true,
            workMaskU8 = workOut3250,
            rimBodyMaskU8 = rimBodyOut3250,
            innerBoundaryMaskU8 = innerBoundaryOut3250,
            lensInteriorMaskU8 = lensInteriorOut3250,
            flattenMaskU8 = flattenOut3250,
            w = w,
            h = h,
            roi = roi3250
        )
    }

    private fun seedLens3250(
        gcMask: Mat,
        seed: Mat,
        center: Point,
        lensRx: Int,
        lensRy: Int
    ) {
        Imgproc.ellipse(
            gcMask,
            center,
            Size(lensRx.toDouble(), lensRy.toDouble()),
            0.0,
            0.0,
            360.0,
            Scalar(Imgproc.GC_PR_FGD.toDouble()),
            -1
        )
        Imgproc.ellipse(
            seed,
            center,
            Size(lensRx.toDouble(), lensRy.toDouble()),
            0.0,
            0.0,
            360.0,
            Scalar(255.0),
            -1
        )
    }

    private fun buildTwoLensFrontLimit3250(
        roiW: Int,
        roiH: Int,
        l: Point,
        r: Point,
        lensRx: Int,
        lensRy: Int,
        rimThicknessPx: Int,
        growPx: Int,
        pd: Float
    ): Mat {
        val out = Mat.zeros(roiH, roiW, CvType.CV_8U)

        val limitRx = max(
            lensRx + growPx + rimThicknessPx * 2,
            (lensRx * 1.14f).roundToInt()
        )

        val limitRy = max(
            lensRy + growPx + rimThicknessPx * 2,
            (lensRy * 1.14f).roundToInt()
        )
        Imgproc.ellipse(
            out,
            l,
            Size(limitRx.toDouble(), limitRy.toDouble()),
            0.0,
            0.0,
            360.0,
            Scalar(255.0),
            -1
        )
        Imgproc.ellipse(
            out,
            r,
            Size(limitRx.toDouble(), limitRy.toDouble()),
            0.0,
            0.0,
            360.0,
            Scalar(255.0),
            -1
        )

        return out
    }

    private fun buildFlattenWeightFromLensInterior3250(
        lensInteriorRoi: Mat
    ): Mat {
        val dist = Mat()
        Imgproc.distanceTransform(lensInteriorRoi, dist, Imgproc.DIST_L2, 3)

        val mm = Core.minMaxLoc(dist)
        val maxDist = mm.maxVal.toFloat().coerceAtLeast(1f)

        val startFrac = 0.10f
        val fullFrac = 0.50f

        val startDist = maxDist * startFrac
        val fullDist = maxDist * fullFrac

        val w = lensInteriorRoi.cols()
        val h = lensInteriorRoi.rows()

        val dist32 = FloatArray(w * h)
        dist.get(0, 0, dist32)

        val lensU8 = ByteArray(w * h)
        lensInteriorRoi.get(0, 0, lensU8)

        val outU8 = ByteArray(w * h)

        for (i in dist32.indices) {
            val inside = (lensU8[i].toInt() and 0xFF) != 0
            if (!inside) {
                outU8[i] = 0
                continue
            }

            val d = dist32[i]
            val t = when {
                d <= startDist -> 0f
                d >= fullDist -> 1f
                else -> (d - startDist) / (fullDist - startDist)
            }

            val smooth = t * t * (3f - 2f * t)
            outU8[i] = (smooth * 255f).roundToInt().coerceIn(0, 255).toByte()
        }

        val out = Mat(h, w, CvType.CV_8U)
        out.put(0, 0, outU8)
        dist.release()
        return out
    }

    private fun keepSeededComponents(bin: Mat, seedDil: Mat): Mat {
        val labels = Mat()
        val stats = Mat()
        val centroids = Mat()

        Imgproc.connectedComponentsWithStats(
            bin,
            labels,
            stats,
            centroids,
            8,
            CvType.CV_32S
        )

        var out = Mat.zeros(bin.size(), CvType.CV_8U)

        for (label in 1 until stats.rows()) {
            val comp = Mat()
            val overlap = Mat()

            Core.compare(labels, Scalar(label.toDouble()), comp, Core.CMP_EQ)
            Core.bitwise_and(comp, seedDil, overlap)

            if (Core.countNonZero(overlap) > 0) {
                Core.bitwise_or(out, comp, out)
            }

            comp.release()
            overlap.release()
        }

        if (Core.countNonZero(out) == 0) {
            out.release()
            out = bin.clone()
        }

        labels.release()
        stats.release()
        centroids.release()

        return out
    }

    private fun fillExternalContours(src: Mat, minArea: Double): Mat {
        val contours = ArrayList<MatOfPoint>()
        val hierarchy = Mat()
        val out = Mat.zeros(src.size(), CvType.CV_8U)
        val srcCopy = src.clone()

        Imgproc.findContours(
            srcCopy,
            contours,
            hierarchy,
            Imgproc.RETR_EXTERNAL,
            Imgproc.CHAIN_APPROX_SIMPLE
        )

        for (c in contours) {
            if (Imgproc.contourArea(c) >= minArea) {
                Imgproc.drawContours(out, listOf(c), -1, Scalar(255.0), -1)
            }
            c.release()
        }

        srcCopy.release()
        hierarchy.release()
        return out
    }

    private fun fillRect(mask: Mat, x0: Int, y0: Int, x1: Int, y1: Int, value: Int) {
        val l = min(x0, x1).coerceIn(0, mask.cols() - 1)
        val r = max(x0, x1).coerceIn(0, mask.cols() - 1)
        val t = min(y0, y1).coerceIn(0, mask.rows() - 1)
        val b = max(y0, y1).coerceIn(0, mask.rows() - 1)

        if (r < l || b < t) return

        Imgproc.rectangle(
            mask,
            Point(l.toDouble(), t.toDouble()),
            Point(r.toDouble(), b.toDouble()),
            Scalar(value.toDouble()),
            -1
        )
    }

    private fun odd(v: Int): Int {
        return if ((v and 1) == 1) v else v + 1
    }
}
