package com.dg.precaldnp.vision

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

@RunWith(AndroidJUnit4::class)
class LensTracerSignedEdge3250Test {

    @Test
    fun wrapperReturnsTheSameEightHundredRadiiUsedByItsOutline() {
        val rgba = Mat(400, 400, CvType.CV_8UC4, Scalar(225.0, 225.0, 225.0, 255.0))
        Imgproc.ellipse(rgba, Point(200.0, 200.0), Size(120.0, 80.0), 0.0, 0.0, 360.0, Scalar(20.0, 20.0, 20.0, 255.0), 8)
        val bitmap = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(rgba, bitmap)
        val ref = RefCalibrator75.Ref75(4f, 200f, 200f, 200f, 0f, null, null, null, 1f, 1f, 1f, 4f, 4f)

        val metrics = LensTracer.trace(bitmap, 4f, "test", 1f, ref)

        requireNotNull(metrics)
        assertTrue(metrics.reasonIfInvalid.orEmpty(), metrics.valid)
        assertEquals(800, metrics.radiiPx.size)
        assertEquals(800, metrics.outlineBuf.size)
        bitmap.recycle()
        rgba.release()
    }

    companion object {
        @JvmStatic
        @BeforeClass
        fun loadOpenCv() {
            check(OpenCVLoader.initLocal())
        }
    }
}
