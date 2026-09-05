package com.dg.precaldnp.vision

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.opencv.android.OpenCVLoader
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc

@RunWith(AndroidJUnit4::class)
class SignedEdgePreprocessor3250Test {
    @Test
    fun masksOuterCircleAndCentralEllipseInPhysicalUnits() {
        val gray = Mat(400, 400, CvType.CV_8UC1, Scalar(210.0))
        val prepared = SignedEdgePreprocessor3250.prepare(gray, 200.0, 200.0, 4.0)
        assertEquals(0.0, prepared.validMaskFull3250.get(200, 200)[0], 0.0)
        assertEquals(255.0, prepared.validMaskFull3250.get(200, 200 + 44 * 4)[0], 0.0)
        assertEquals(0.0, prepared.validMaskFull3250.get(200, 200 + 46 * 4)[0], 0.0)
        assertEquals(200, prepared.coarseGray3250.cols())
        assertEquals(200, prepared.coarseGray3250.rows())
        prepared.release3250(); gray.release()
    }

    @Test
    fun uniformWhiteBackgroundIsNotClassifiedAsGlare() {
        val gray = Mat(400, 400, CvType.CV_8UC1, Scalar(248.0))
        val prepared = SignedEdgePreprocessor3250.prepare(gray, 200.0, 200.0, 4.0)
        assertEquals(0, org.opencv.core.Core.countNonZero(prepared.glareMaskFull3250))
        prepared.release3250(); gray.release()
    }

    @Test
    fun localSaturatedResidualIsClassifiedAsGlareWithoutInpainting() {
        val gray = Mat(400, 400, CvType.CV_8UC1, Scalar(205.0))
        Imgproc.circle(gray, Point(300.0, 200.0), 12, Scalar(255.0), -1)
        val prepared = SignedEdgePreprocessor3250.prepare(gray, 200.0, 200.0, 4.0)
        assertTrue(prepared.glareMaskFull3250.get(200, 300)[0] > 0.0)
        assertEquals(CvType.CV_32FC1, prepared.gxFull3250.type())
        assertEquals(CvType.CV_32FC1, prepared.gyFull3250.type())
        prepared.release3250(); gray.release()
    }

    companion object {
        @JvmStatic @BeforeClass fun loadOpenCv() { check(OpenCVLoader.initLocal()) }
    }
}
