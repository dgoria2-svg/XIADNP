package com.dg.precaldnp.ui

import android.graphics.Bitmap
import com.dg.precaldnp.vision.EdgeMapBuilder3250
import com.dg.precaldnp.vision.PrecalWorkArea3250
import com.dg.precaldnp.vision.PrecalBilateralReference3250
import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import org.json.JSONArray
import org.json.JSONObject
import org.opencv.android.Utils
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc
import java.io.File

/** Separate work canvas. Never replaces geometry.rectifiedBitmap or its metric scale. */
object PrecalBinaryArchive3250 {
    data class GrayWork3250(val gray3250: ByteArray, val invalid3250: ByteArray,
        val width3250: Int, val height3250: Int, val metadata3250: JSONObject)

    fun rectify3250(source3250: Bitmap, geometry3250: JSONObject): GrayWork3250 {
        val targets3250 = geometry3250.getJSONArray("markers_target_px")
        val tl3250 = targets3250.getJSONArray(0)
        val tr3250 = targets3250.getJSONArray(1)
        val bl3250 = targets3250.getJSONArray(3)
        val bounds3250 = PrecalWorkArea3250.bounds3250(tl3250.getDouble(0), tl3250.getDouble(1),
            tr3250.getDouble(0), bl3250.getDouble(1),
            geometry3250.getInt("rectified_width_px"), geometry3250.getInt("rectified_height_px"))
        val sourceH3250 = geometry3250.getJSONArray("homography_decoded_to_rectified_row_major")
        val h3250 = bounds3250.shiftHomography3250(DoubleArray(9) { sourceH3250.getDouble(it) })
        val size3250 = Size(bounds3250.width3250.toDouble(), bounds3250.height3250.toDouble())
        val matrix3250 = Mat(3, 3, CvType.CV_64FC1)
        val rgba3250 = Mat()
        val warped3250 = Mat()
        val gray3250 = Mat()
        val validSource3250 = Mat.zeros(source3250.height, source3250.width, CvType.CV_8UC1)
        val validWork3250 = Mat()
        val kernel3250 = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0))
        try {
            matrix3250.put(0, 0, *h3250)
            Utils.bitmapToMat(source3250, rgba3250)
            Imgproc.warpPerspective(rgba3250, warped3250, matrix3250, size3250,
                Imgproc.INTER_LINEAR, org.opencv.core.Core.BORDER_CONSTANT, Scalar(255.0, 255.0, 255.0, 255.0))
            // RGBA -> gray is the same conversion as RGBA -> BGR -> gray in Precal.
            Imgproc.cvtColor(warped3250, gray3250, Imgproc.COLOR_RGBA2GRAY)
            val interior3250 = validSource3250.submat(Rect(1, 1, source3250.width - 2, source3250.height - 2))
            try { interior3250.setTo(Scalar(255.0)) } finally { interior3250.release() }
            Imgproc.warpPerspective(validSource3250, validWork3250, matrix3250, size3250,
                Imgproc.INTER_NEAREST, org.opencv.core.Core.BORDER_CONSTANT, Scalar(0.0))
            // Suppress artificial image-footprint edges; this erodes validity, never the binary.
            Imgproc.erode(validWork3250, validWork3250, kernel3250)
            val count3250 = bounds3250.width3250 * bounds3250.height3250
            val grayBytes3250 = ByteArray(count3250).also { gray3250.get(0, 0, it) }
            val invalid3250 = ByteArray(count3250).also { validWork3250.get(0, 0, it) }
            var observed3250 = 0
            for (i3250 in invalid3250.indices) {
                val valid3250 = invalid3250[i3250].toInt() != 0
                if (valid3250) observed3250++
                invalid3250[i3250] = if (valid3250) 0 else 255.toByte()
            }
            val footprint3250 = JSONArray()
            for ((x3250, y3250) in listOf(0.0 to 0.0, (source3250.width - 1.0) to 0.0,
                (source3250.width - 1.0) to (source3250.height - 1.0), 0.0 to (source3250.height - 1.0))) {
                val den3250 = h3250[6] * x3250 + h3250[7] * y3250 + h3250[8]
                footprint3250.put(JSONArray().put((h3250[0] * x3250 + h3250[1] * y3250 + h3250[2]) / den3250)
                    .put((h3250[3] * x3250 + h3250[4] * y3250 + h3250[5]) / den3250))
            }
            val ppmX3250 = (tr3250.getDouble(0) - tl3250.getDouble(0)) / 150.0
            val ppmY3250 = (bl3250.getDouble(1) - tl3250.getDouble(1)) / 150.0
            var frameObserved3250 = true
            for (paperX3250 in listOf(14.5, 195.5)) for (paperY3250 in listOf(189.5, 270.5)) {
                val x3250 = kotlin.math.round(tl3250.getDouble(0) + (paperX3250 - 30.0) * ppmX3250 - bounds3250.left3250).toInt()
                val y3250 = kotlin.math.round(tl3250.getDouble(1) + (paperY3250 - 16.805) * ppmY3250 - bounds3250.top3250).toInt()
                if (x3250 !in 0 until bounds3250.width3250 || y3250 !in 0 until bounds3250.height3250 ||
                    invalid3250[y3250 * bounds3250.width3250 + x3250].toInt() != 0) frameObserved3250 = false
            }
            val metadata3250 = JSONObject()
                .put("reference_px_per_mm",ppmX3250)
                .put("width_px", bounds3250.width3250).put("height_px", bounds3250.height3250)
                .put("origin_in_measurement_rectified_px", JSONArray().put(bounds3250.left3250).put(bounds3250.top3250))
                .put("homography_decoded_to_work_row_major", PrecalBurstAudit3250.array3250(h3250))
                .put("source_footprint_work_px", footprint3250)
                .put("observed_fraction", observed3250.toDouble() / count3250)
                .put("frame_box_fully_observed", frameObserved3250)
                .put("paper_frame_box_mm", JSONArray().put(15).put(190).put(195).put(270))
                .put("cross_centers_work_px", JSONArray().also { rows ->
                    PrecalBilateralReference3250.CROSS_X_MM3250.forEach { x -> rows.put(JSONArray()
                        .put(tl3250.getDouble(0)+(x-30)*ppmX3250-bounds3250.left3250)
                        .put(tl3250.getDouble(1)+(230-16.805)*ppmY3250-bounds3250.top3250)) }
                })
                .put("cross_veto", "known printed strokes; 14mm arms; 0.6mm + 3px halo; no inpainting")
                .put("frame_stroke_mm", 1.0)
                .put("sobel_halo_px", 3)
                .put("measurement_roi_unchanged", true)
                .put("binary", "Precal Sobel3x3 P99.8 weak30 strong85 coherence5x5 angle35 neighbors2 highlight245")
                .put("unobserved_pixels", "0; invalid source footprint excluded before reconstruction")
            return GrayWork3250(grayBytes3250, invalid3250, bounds3250.width3250, bounds3250.height3250, metadata3250)
        } finally {
            listOf(matrix3250, rgba3250, warped3250, gray3250, validSource3250, validWork3250, kernel3250).forEach { it.release() }
        }
    }

    /** Caller releases the source bitmap before this allocation-heavy Sobel stage. */
    fun write3250(work3250: GrayWork3250, output3250: File) {
        val raw3250 = EdgeMapBuilder3250.buildPrecalBinaryFromGray3250(
            work3250.gray3250, work3250.width3250, work3250.height3250, work3250.invalid3250)
        val crosses=work3250.metadata3250.getJSONArray("cross_centers_work_px")
        val centers=List(crosses.length()){val p=crosses.getJSONArray(it);Point3250(p.getDouble(0).toFloat(),p.getDouble(1).toFloat())}
        val ppm=work3250.metadata3250.getDouble("reference_px_per_mm").toFloat()
        val binary3250=PrecalBilateralReference3250.veto3250(raw3250,work3250.invalid3250,
            work3250.width3250,work3250.height3250,centers,ppm).binary3250
        val mat3250 = Mat(work3250.height3250, work3250.width3250, CvType.CV_8UC1)
        try {
            mat3250.put(0, 0, binary3250)
            check(Imgcodecs.imwrite(output3250.absolutePath, mat3250)) { "binary_png_write_failed" }
        } finally { mat3250.release() }
    }
}
