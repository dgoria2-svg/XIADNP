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
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

@RunWith(AndroidJUnit4::class)
class SignedEdgeDrawingTracer3250Test {
    @Test
    fun tracesOuterPaintedEllipseAndIgnoresInteriorLetters() {
        val gray = Mat(400, 400, CvType.CV_8UC1, Scalar(225.0))
        Imgproc.ellipse(gray, Point(200.0, 200.0), Size(120.0, 80.0), 0.0, 0.0, 360.0, Scalar(25.0), 8)
        Imgproc.putText(gray, "DEMOLENS", Point(130.0, 205.0), Imgproc.FONT_HERSHEY_SIMPLEX, 0.6, Scalar(30.0), 2)
        val result = SignedEdgeDrawingTracer3250.trace(gray, 200.0, 200.0, pxPerMm3250 = 4.0)
        assertTrue(result.reason3250, result.ok3250)
        assertEquals(800, result.radiiPx3250.size)
        assertEquals(60.0, result.hBoxMm3250, 0.7)
        assertEquals(40.0, result.vBoxMm3250, 0.7)
        gray.release()
    }

    @Test
    fun preservesAHighEvidenceCornerInsteadOfRoundingItGlobally() {
        val gray = Mat(400, 400, CvType.CV_8UC1, Scalar(225.0))
        val polygon = org.opencv.core.MatOfPoint(
            Point(95.0, 200.0), Point(165.0, 115.0), Point(285.0, 145.0),
            Point(300.0, 255.0), Point(165.0, 285.0)
        )
        Imgproc.polylines(gray, listOf(polygon), true, Scalar(20.0), 8)
        val result = SignedEdgeDrawingTracer3250.trace(gray, 200.0, 200.0, pxPerMm3250 = 4.0)
        assertTrue(result.reason3250, result.ok3250)
        assertTrue(result.outlinePx3250.any { kotlin.math.hypot(it.x3250 - 95.0, it.y3250 - 200.0) < 3.0 })
        polygon.release(); gray.release()
    }

    @Test
    fun reportsLightingErrorWhenSpecularGapExceedsThreeMillimeters() {
        val gray = Mat(400, 400, CvType.CV_8UC1, Scalar(205.0))
        Imgproc.ellipse(gray, Point(200.0, 200.0), Size(120.0, 80.0), 0.0, 0.0, 360.0, Scalar(25.0), 8)
        Imgproc.rectangle(gray, Point(190.0, 112.0), Point(210.0, 132.0), Scalar(255.0), -1)
        val result = SignedEdgeDrawingTracer3250.trace(gray, 200.0, 200.0, pxPerMm3250 = 4.0)
        assertEquals("lighting_error", result.reason3250)
        gray.release()
    }

    companion object {
        @JvmStatic @BeforeClass fun loadOpenCv() { check(OpenCVLoader.initLocal()) }
    }
}
