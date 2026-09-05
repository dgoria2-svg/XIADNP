package com.dg.precaldnp.vision

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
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
import org.opencv.imgproc.Imgproc

@RunWith(AndroidJUnit4::class)
class LightingQuality3250Test {

    @Test
    fun burstScorePrefersIndirectUniformLighting() {
        val clean = Mat(400, 400, CvType.CV_8UC4, Scalar(220.0, 220.0, 220.0, 255.0))
        val glare = clean.clone()
        Imgproc.circle(glare, Point(300.0, 200.0), 18, Scalar(255.0, 255.0, 255.0, 255.0), -1)
        val cleanBitmap = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        val glareBitmap = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        Utils.matToBitmap(clean, cleanBitmap)
        Utils.matToBitmap(glare, glareBitmap)

        val cleanScore = LightingQuality3250.measure(cleanBitmap, 200.0, 200.0, 4.0)
        val glareScore = LightingQuality3250.measure(glareBitmap, 200.0, 200.0, 4.0)

        assertTrue(cleanScore.score3250 > glareScore.score3250)
        assertTrue(glareScore.maxGlareSpanMm3250 > 3.0)
        cleanBitmap.recycle()
        glareBitmap.recycle()
        clean.release()
        glare.release()
    }

    companion object {
        @JvmStatic
        @BeforeClass
        fun loadOpenCv() {
            check(OpenCVLoader.initLocal())
        }
    }
}
