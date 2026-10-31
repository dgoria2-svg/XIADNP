package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import android.os.SystemClock
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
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

/** Visual experiment only. Restores the workMask stage of GlassesFrontMasker3250,
 * dnpapp / 4552b57f8eb71a6694c77142a7203f2307b6f4f4 (2026-04-21).
 * Same GrabCut seeds, five iterations, morphology, component selection, fill and
 * growPx=4. Keeps ROI-local buffers; does not calculate the later erosion masks.
 * This region includes lens interiors and is not an observed INNER or metric FIL.
 */
internal object OpenCvWorkMaskAudit3250 {
    private const val TAG = "WORKMASK_CAPTURE3250"

    data class Work3250(val roi3250: android.graphics.Rect, val raw3250: ByteArray,
        val mask3250: ByteArray, val elapsedMs3250: Long, val pdPx3250: Float)

    @Synchronized
    fun build3250(photo: Bitmap, pupilOd: PointF, pupilOi: PointF,
                   browBottomY: Float?): Work3250 {
        check(!android.os.Looper.getMainLooper().isCurrentThread) { "WORKMASK_WORKER_ONLY" }
        val pupils = listOf(pupilOd, pupilOi).sortedBy { it.x }
        require(pupils.all { it.x.isFinite() && it.y.isFinite() &&
            it.x >= 0f && it.x < photo.width && it.y >= 0f && it.y < photo.height })
        val pLeft = pupils[0]; val pRight = pupils[1]
        val pd = abs(pRight.x - pLeft.x).coerceAtLeast(60f)
        val x0 = floor((pLeft.x - 1.05f * pd).toDouble()).toInt().coerceIn(0, photo.width - 2)
        val x1 = ceil((pRight.x + 1.05f * pd).toDouble()).toInt().coerceIn(x0 + 2, photo.width)
        val yBase = browBottomY?.takeIf { it.isFinite() } ?: (min(pLeft.y, pRight.y) - .80f * pd)
        val y0 = floor((yBase - .20f * pd).toDouble()).toInt().coerceIn(0, photo.height - 2)
        val y1 = ceil((max(pLeft.y, pRight.y) + .95f * pd).toDouble()).toInt().coerceIn(y0 + 2, photo.height)
        return WorkMaskRoiInput3250.crop3250(photo,android.graphics.Rect(x0,y0,x1,y1)).use {
            buildOnRoi3250(it,pupilOd,pupilOi)
        }
    }

    /** Active path: the caller has already cropped the canonical bilateral RGB. */
    @Synchronized
    fun buildOnRoi3250(input:WorkMaskRoiInput3250,pupilOd:PointF,pupilOi:PointF):Work3250 {
        check(!android.os.Looper.getMainLooper().isCurrentThread) { "WORKMASK_WORKER_ONLY" }
        val start=SystemClock.elapsedRealtime()
        val bounds=input.boundsGlobal3250
        val roi=input.rgb3250
        val rw=roi.width;val rh=roi.height
        require(!roi.isRecycled&&bounds.width()==rw&&bounds.height()==rh) {"WORKMASK_ROI_GRID_MISMATCH"}
        val pupils=listOf(pupilOd,pupilOi).sortedBy {it.x}
        require(pupils.all {it.x.isFinite()&&it.y.isFinite()&&
            it.x>=bounds.left&&it.x<bounds.right&&it.y>=bounds.top&&it.y<bounds.bottom}) {"WORKMASK_PUPIL_OUTSIDE_BILATERAL_ROI"}
        val pLeft=pupils[0];val pRight=pupils[1]
        val pd=abs(pRight.x-pLeft.x).coerceAtLeast(60f)
        val x0=bounds.left;val y0=bounds.top
        val mats = ArrayList<Mat>()
        fun own(m: Mat): Mat = m.also { mats.add(it) }
        fun kernel(size: Int): Mat = own(Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE, Size(size.toDouble(), size.toDouble())))
        try {
            val rgba = own(Mat()); Utils.bitmapToMat(roi, rgba)
            val bgr = own(Mat()); Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
            val gc = own(Mat(rh, rw, CvType.CV_8U, Scalar(Imgproc.GC_PR_BGD.toDouble())))
            val seed = own(Mat.zeros(rh, rw, CvType.CV_8U))
            val l = Point((pLeft.x - x0).toDouble(), (pLeft.y - y0).toDouble())
            val r = Point((pRight.x - x0).toDouble(), (pRight.y - y0).toDouble())
            val rx = max(24, (.46f * pd).roundToInt())
            val ry = max(18, (.38f * pd).roundToInt())
            val topY = (((l.y + r.y) * .5) - .92 * ry).roundToInt()
            val topH = max(5, (.12f * pd).roundToInt())
            for (p in listOf(l, r)) {
                val axes = Size(rx.toDouble(), ry.toDouble())
                Imgproc.ellipse(gc, p, axes, 0.0, 0.0, 360.0, Scalar(Imgproc.GC_PR_FGD.toDouble()), -1)
                Imgproc.ellipse(seed, p, axes, 0.0, 0.0, 360.0, Scalar(255.0), -1)
            }
            fillRect(gc, (l.x - rx).roundToInt(), topY, (r.x + rx).roundToInt(), topY + topH, Imgproc.GC_PR_FGD)
            fillRect(seed, (l.x - rx).roundToInt(), topY, (r.x + rx).roundToInt(), topY + topH, 255)
            val bx = max(4, (.05f * rw).roundToInt()); val by = max(4, (.05f * rh).roundToInt())
            fillRect(gc, 0, 0, rw - 1, by, Imgproc.GC_BGD)
            fillRect(gc, 0, rh - 1 - by, rw - 1, rh - 1, Imgproc.GC_BGD)
            fillRect(gc, 0, 0, bx, rh - 1, Imgproc.GC_BGD)
            fillRect(gc, rw - 1 - bx, 0, rw - 1, rh - 1, Imgproc.GC_BGD)
            val bgModel = own(Mat()); val fgModel = own(Mat())
            Imgproc.grabCut(bgr, gc, Rect(1, 1, max(2, rw - 2), max(2, rh - 2)),
                bgModel, fgModel, 5, Imgproc.GC_INIT_WITH_MASK)
            val fg = own(Mat()); val pfg = own(Mat()); val bin = own(Mat())
            Core.compare(gc, Scalar(Imgproc.GC_FGD.toDouble()), fg, Core.CMP_EQ)
            Core.compare(gc, Scalar(Imgproc.GC_PR_FGD.toDouble()), pfg, Core.CMP_EQ)
            Core.bitwise_or(fg, pfg, bin)
            val raw = ByteArray(rw * rh); bin.get(0, 0, raw)
            val closeK = kernel(max(5, (.08f * pd).roundToInt()) or 1)
            val openK = kernel(max(3, (.03f * pd).roundToInt()) or 1)
            Imgproc.morphologyEx(bin, bin, Imgproc.MORPH_CLOSE, closeK)
            Imgproc.morphologyEx(bin, bin, Imgproc.MORPH_OPEN, openK)
            val seedDil = own(Mat())
            Imgproc.dilate(seed, seedDil, kernel(max(7, (.10f * pd).roundToInt()) or 1))
            val kept = own(keepSeededComponents(bin, seedDil))
            val filled = own(fillExternalContours(kept, .002 * rw * rh))
            Imgproc.morphologyEx(filled, filled, Imgproc.MORPH_CLOSE, closeK)
            Imgproc.dilate(filled, filled, kernel(9)) // Original growPx=4.
            val work = ByteArray(rw * rh); filled.get(0, 0, work)
            return Work3250(android.graphics.Rect(bounds), raw, work,
                SystemClock.elapsedRealtime() - start, pd)
        } finally {
            mats.asReversed().forEach { it.release() }
        }
    }

    /** Persist the two existing buffers from this run, without changing either.
     * Save before RGB/fit so a later rejection still leaves the comparison. */
    fun saveStages3250(ctx: Context, work: Work3250, prefix: String): List<String> {
        val r = work.roi3250
        val saved = ArrayList<String>()
        var rawPixels = 0; var finalPixels = 0; var added = 0; var removed = 0
        for (i in work.mask3250.indices) {
            val raw = work.raw3250[i].toInt() != 0
            val final = work.mask3250[i].toInt() != 0
            if (raw) rawPixels++
            if (final) finalPixels++
            if (final && !raw) added++
            if (raw && !final) removed++
        }
        for ((suffix, mask) in listOf("MASK_GRABCUT_RAW" to work.raw3250,
            "MASK_WORK_FINAL" to work.mask3250)) {
            runCatching { saveMask(ctx, mask, r.width(), r.height(), "${prefix}_$suffix.png") }
                .onSuccess { saved.add(suffix) }
                .onFailure { Log.w(TAG, "phase=MASK_SAVE prefix=$prefix suffix=$suffix", it) }
        }
        Log.i(TAG, "phase=MASK_STAGES prefix=$prefix roi=$r rawPixels=$rawPixels " +
            "finalPixels=$finalPixels addedPixels=$added removedPixels=$removed saved=$saved")
        return saved
    }

    /** Compatibility entry for the disabled legacy diagnostic path. */
    fun save3250(ctx: Context, photo: Bitmap, pupilOd: PointF, pupilOi: PointF,
                 browBottomY: Float?, flashState: String?) {
        val work = build3250(photo, pupilOd, pupilOi, browBottomY)
        val r = work.roi3250
        val roi = Bitmap.createBitmap(photo, r.left, r.top, r.width(), r.height())
        try { saveGreen(ctx, roi, work.mask3250, "WORKMASK_${System.currentTimeMillis()}_GREEN.png") }
        finally { if (roi !== photo) roi.recycle() }
        Log.i(TAG, "status=GENERATED roi=$r elapsedMs=${work.elapsedMs3250} flashState=$flashState")
    }

    private fun keepSeededComponents(bin: Mat, seedDil: Mat): Mat {
        val labels = Mat(); val stats = Mat(); val centroids = Mat()
        val out = Mat.zeros(bin.size(), CvType.CV_8U)
        try {
            Imgproc.connectedComponentsWithStats(bin, labels, stats, centroids, 8, CvType.CV_32S)
            for (label in 1 until stats.rows()) {
                val comp = Mat(); val overlap = Mat()
                try {
                    Core.compare(labels, Scalar(label.toDouble()), comp, Core.CMP_EQ)
                    Core.bitwise_and(comp, seedDil, overlap)
                    if (Core.countNonZero(overlap) > 0) Core.bitwise_or(out, comp, out)
                } finally { comp.release(); overlap.release() }
            }
            if (Core.countNonZero(out) == 0) bin.copyTo(out)
            return out
        } catch (t: Throwable) { out.release(); throw t }
        finally { labels.release(); stats.release(); centroids.release() }
    }

    private fun fillExternalContours(src: Mat, minArea: Double): Mat {
        val contours = ArrayList<MatOfPoint>(); val hierarchy = Mat(); val copy = src.clone()
        val out = Mat.zeros(src.size(), CvType.CV_8U)
        try {
            Imgproc.findContours(copy, contours, hierarchy, Imgproc.RETR_EXTERNAL, Imgproc.CHAIN_APPROX_SIMPLE)
            for (c in contours) if (Imgproc.contourArea(c) >= minArea)
                Imgproc.drawContours(out, listOf(c), -1, Scalar(255.0), -1)
            return out
        } catch (t: Throwable) { out.release(); throw t }
        finally { copy.release(); hierarchy.release(); contours.forEach { it.release() } }
    }

    private fun fillRect(mask: Mat, x0: Int, y0: Int, x1: Int, y1: Int, value: Int) {
        val l = min(x0, x1).coerceIn(0, mask.cols() - 1); val r = max(x0, x1).coerceIn(0, mask.cols() - 1)
        val t = min(y0, y1).coerceIn(0, mask.rows() - 1); val b = max(y0, y1).coerceIn(0, mask.rows() - 1)
        Imgproc.rectangle(mask, Point(l.toDouble(), t.toDouble()), Point(r.toDouble(), b.toDouble()),
            Scalar(value.toDouble()), -1)
    }

    private fun saveMask(ctx: Context, mask: ByteArray, w: Int, h: Int, name: String) {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        val row = IntArray(w)
        try {
            for (y in 0 until h) {
                for (x in 0 until w) row[x] = if (mask[y * w + x].toInt() != 0) Color.WHITE else Color.BLACK
                bmp.setPixels(row, 0, w, 0, y, w, 1)
            }
            PrecalRigidRadialAudit3250.savePng(ctx, bmp, name)
        } finally { bmp.recycle() }
    }

    private fun saveGreen(ctx: Context, roi: Bitmap, mask: ByteArray, name: String) {
        val w = roi.width; val h = roi.height
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val row = IntArray(w); val alpha = 110f / 255f
        try {
            for (y in 0 until h) {
                roi.getPixels(row, 0, w, 0, y, w, 1)
                for (x in 0 until w) if (mask[y * w + x].toInt() != 0) {
                    val c = row[x]
                    row[x] = Color.rgb(((1f - alpha) * Color.red(c)).toInt(),
                        ((1f - alpha) * Color.green(c) + alpha * 255f).toInt(),
                        ((1f - alpha) * Color.blue(c) + alpha * 80f).toInt())
                }
                bmp.setPixels(row, 0, w, 0, y, w, 1)
            }
            PrecalRigidRadialAudit3250.savePng(ctx, bmp, name)
        } finally { bmp.recycle() }
    }
}

