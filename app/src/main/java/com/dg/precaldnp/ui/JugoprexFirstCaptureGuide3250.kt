package com.dg.precaldnp.ui

import androidx.camera.core.ImageProxy
import android.graphics.ImageFormat
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max
import kotlin.math.min

/**
 * FIRST FIL capture ONLY: faithful image-processing path of the live A4
 * circle detector from PrecalDemolens test-jugoprex,
 * StillCaptureActivity.Guide75Analyzer (lines 2142-2384).
 *
 * Same Y-plane gray, 600px max dimension, sheet-only equalization, Gaussian 7,
 * 245 highlight close -> white 250, Hough(1.2, 0.6*minDim,
 * 160, 32, 0.18*minDim, 0.48*minDim) and first Hough solution.
 * CameraX sensor-to-PreviewView coordinates are mapped by the activity's
 * existing camera transformation, not by any guessed bitmap rotation.
 *
 * No fallback: failed Hough is simply NOT_READY; real still rectification
 * later makes the final optical decision.
 */
internal object JugoprexFirstCaptureGuide3250 {
    data class Circle3250(val x3250:Float,val y3250:Float,val r3250:Float)

    fun observe3250(image3250:ImageProxy):Circle3250? {
        if(image3250.format!=ImageFormat.YUV_420_888)return null
        val gray3250=Mat(image3250.height,image3250.width,CvType.CV_8UC1)
        val work3250=Mat()
        val highlights3250=Mat()
        val circles3250=Mat()
        try {
            val plane3250=image3250.planes[0]
            val buffer3250=plane3250.buffer
            val stride3250=plane3250.rowStride
            val data3250=ByteArray(buffer3250.remaining())
            buffer3250.get(data3250)
            buffer3250.rewind()
            var src3250=0
            for(row3250 in 0 until image3250.height) {
                if(src3250+image3250.width>data3250.size)return null
                gray3250.put(row3250,0,data3250,src3250,image3250.width)
                src3250+=stride3250
            }
            val maxDim3250=600.0
            val long3250=max(gray3250.cols(),gray3250.rows()).toDouble()
            val scale3250=if(long3250>maxDim3250)maxDim3250/long3250 else 1.0
            if(scale3250<1.0) {
                Imgproc.resize(gray3250,work3250,
                    Size(gray3250.cols()*scale3250,gray3250.rows()*scale3250))
            } else gray3250.copyTo(work3250)
            if(!com.dg.precaldnp.vision.PrecalPaper3250.guide(work3250))return null
            Imgproc.GaussianBlur(work3250,work3250,Size(7.0,7.0),0.0)
            Imgproc.threshold(work3250,highlights3250,245.0,255.0,Imgproc.THRESH_BINARY)
            val kernel3250=Mat.ones(3,3,CvType.CV_8U)
            try {
                Imgproc.morphologyEx(highlights3250,highlights3250,
                    Imgproc.MORPH_CLOSE,kernel3250)
            } finally { kernel3250.release() }
            work3250.setTo(Scalar(250.0),highlights3250)
            val minDim3250=min(work3250.rows(),work3250.cols())
            Imgproc.HoughCircles(work3250,circles3250,Imgproc.HOUGH_GRADIENT,
                1.2,minDim3250*.6,160.0,32.0,
                (minDim3250*.18).toInt(),(minDim3250*.48).toInt())
            if(circles3250.empty())return null
            val c3250=circles3250.get(0,0)?:return null
            if(c3250.size<3)return null
            val inv3250=if(scale3250<1.0)1.0/scale3250 else 1.0
            return Circle3250((c3250[0]*inv3250).toFloat(),
                (c3250[1]*inv3250).toFloat(),
                (c3250[2]*inv3250).toFloat())
        } finally {
            gray3250.release()
            work3250.release()
            highlights3250.release()
            circles3250.release()
        }
    }
}
