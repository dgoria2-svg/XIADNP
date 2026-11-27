package com.dg.precaldnp.ui

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc

/**
 * PRECAL VIDEO3D (diagnostic only): source of search authority is the
 * EXISTING front RGB evidence mask after FIL registration, not an invented
 * 18-ray reconstruction. It lives in the 180x80mm paper frame bay.
 *
 * The two printed crosses define its exact physical pixel-to-paper map:
 * source-left-cross=(72.5,230)mm; four square A4 fiducials are centered
 * at (105,91.805)mm and are 150mm apart. One homography PER camera pose.
 * The observed eyewire may leave the planar projection due to its true Z:
 * use it as SEARCH PRIOR only; accept points from real frame pixels.
 */
internal object PrecalVideo3dRgbEvidenceSeeds3250 {
    data class Eye3250(
        val id3250:String,
        val cross3250:Point?,
        val observedBoundary3250:List<Point>,
        val observedRayIndices3250:List<Int>,
        val sourcePixels3250:Int,
        val projectedPixels3250:Int
    ) {
        val gridReady3250:Boolean get()=observedBoundary3250.size>=8
    }

    /**
     * Reproject the same source mask separately for EACH calibrated camera
     * view. Accepted 2D points may move within the band due to actual Z.
     */
    fun allowedForView3250(
        image3250:Mat,
        mask3250:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250,
        side3250:Int,
        projectA43250:(Double,Double)->Point?
    ):Mat {
        require(side3250 in 0..1 && image3250.type()==CvType.CV_8UC1)
        val w3250=mask3250.width3250
        val h3250=mask3250.height3250
        val ppm3250=mask3250.pxPerMm3250.toDouble()
        fun map3250(x3250:Double,y3250:Double):Point? =
            projectA43250(
                72.5+(x3250-mask3250.leftCrossXpx3250)/ppm3250-105.0,
                230.0+(y3250-mask3250.leftCrossYpx3250)/ppm3250-91.805)
        val corners3250=listOf(
            map3250(0.0,0.0),map3250(w3250.toDouble(),0.0),
            map3250(w3250.toDouble(),h3250.toDouble()),
            map3250(0.0,h3250.toDouble()))
        require(corners3250.all{it!=null}) {
            "VIDEO3D_PRECAL_A4_MASK_PROJECTION_FAILED"
        }
        val from3250=MatOfPoint2f(
            Point(0.0,0.0),Point(w3250.toDouble(),0.0),
            Point(w3250.toDouble(),h3250.toDouble()),
            Point(0.0,h3250.toDouble()))
        val to3250=MatOfPoint2f(*corners3250.filterNotNull().toTypedArray())
        val hTransform3250=Imgproc.getPerspectiveTransform(from3250,to3250)
        val split3250=Mat(h3250,w3250,CvType.CV_8UC1)
        val warped3250=Mat()
        val allowed3250=Mat()
        val kernel3250=Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,Size(9.0,9.0))
        try {
            val pixels3250=mask3250.pixels3250.copyOf()
            val divider3250=mask3250.leftCrossXpx3250+
                (32.5*ppm3250).toFloat()
            for(i3250 in pixels3250.indices) {
                val belongs3250=if(side3250==0)
                    i3250%w3250<divider3250
                else i3250%w3250>=divider3250
                if(!belongs3250)pixels3250[i3250]=0
            }
            split3250.put(0,0,pixels3250)
            Imgproc.warpPerspective(split3250,warped3250,hTransform3250,
                image3250.size(),Imgproc.INTER_NEAREST,
                Core.BORDER_CONSTANT,Scalar(0.0))
            // 4px image tolerance does not prescribe zero depth.
            Imgproc.dilate(warped3250,allowed3250,kernel3250)
            return allowed3250
        } catch(t3250:Throwable) {
            allowed3250.release()
            throw t3250
        } finally {
            from3250.release();to3250.release();hTransform3250.release()
            split3250.release();warped3250.release();kernel3250.release()
        }
    }

    fun inside3250(allowed3250:Mat,p3250:Point):Boolean {
        val x3250=kotlin.math.round(p3250.x).toInt()
        val y3250=kotlin.math.round(p3250.y).toInt()
        return x3250 in 0 until allowed3250.cols() &&
            y3250 in 0 until allowed3250.rows() &&
            allowed3250.get(y3250,x3250)[0]>0.0
    }

    fun observe3250(
        image3250:Mat,
        mask3250:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250,
        projectA43250:(Double,Double)->Point?
    ):List<Eye3250> {
        return (0..1).map { side3250 ->
            val allowed3250=allowedForView3250(
                image3250,mask3250,side3250,projectA43250)
            val candidates3250=MatOfPoint()
            try {
                if(Core.countNonZero(allowed3250)>0) {
                    Imgproc.goodFeaturesToTrack(
                        image3250,candidates3250,180,0.008,7.0,allowed3250)
                }
                val points3250=candidates3250.toArray().toList()
                val crossX3250=mask3250.leftCrossXpx3250+
                    if(side3250==0)0f else 65f*mask3250.pxPerMm3250
                val center3250=projectA43250(
                    72.5+(crossX3250-mask3250.leftCrossXpx3250)/
                        mask3250.pxPerMm3250-105.0,
                    230.0-91.805)
                val sourcePixelCount3250=mask3250.pixels3250.indices.count {i3250->
                    val x3250=i3250%mask3250.width3250
                    mask3250.pixels3250[i3250].toInt()!=0 &&
                        (if(side3250==0)
                            x3250<mask3250.leftCrossXpx3250+
                                32.5*mask3250.pxPerMm3250
                         else x3250>=mask3250.leftCrossXpx3250+
                                32.5*mask3250.pxPerMm3250)
                }
                Eye3250(
                    if(side3250==0)"imageLeft" else "imageRight",
                    center3250,points3250,points3250.indices.toList(),
                    sourcePixelCount3250,Core.countNonZero(allowed3250))
            } finally {
                allowed3250.release();candidates3250.release()
            }
        }
    }

    fun overlay3250(gray3250:Mat,eyes3250:List<Eye3250>):Mat {
        val out3250=Mat()
        Imgproc.cvtColor(gray3250,out3250,Imgproc.COLOR_GRAY2BGR)
        for(eye3250 in eyes3250) {
            eye3250.cross3250?.let {
                Imgproc.drawMarker(out3250,it,Scalar(0.0,255.0,255.0),
                    Imgproc.MARKER_CROSS,19,2)
            }
            for(point3250 in eye3250.observedBoundary3250) {
                Imgproc.circle(out3250,point3250,3,
                    Scalar(0.0,210.0,0.0),1)
            }
        }
        return out3250
    }
}
