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

    fun observe3250(
        image3250:Mat,
        mask3250:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250,
        projectA43250:(Double,Double)->Point?
    ):List<Eye3250> {
        require(image3250.type()==CvType.CV_8UC1)
        val width3250=mask3250.width3250
        val height3250=mask3250.height3250
        val ppm3250=mask3250.pxPerMm3250.toDouble()
        val srcCorners3250=MatOfPoint2f(
            Point(0.0,0.0),Point(width3250.toDouble(),0.0),
            Point(width3250.toDouble(),height3250.toDouble()),
            Point(0.0,height3250.toDouble()))
        fun paperToFrame3250(x3250:Double,y3250:Double):Point? {
            val worldX3250=72.5+(x3250-mask3250.leftCrossXpx3250)/ppm3250-105.0
            val worldY3250=230.0+(y3250-mask3250.leftCrossYpx3250)/ppm3250-91.805
            return projectA43250(worldX3250,worldY3250)
        }
        val projectedCorners3250=listOf(
            paperToFrame3250(0.0,0.0),
            paperToFrame3250(width3250.toDouble(),0.0),
            paperToFrame3250(width3250.toDouble(),height3250.toDouble()),
            paperToFrame3250(0.0,height3250.toDouble()))
        require(projectedCorners3250.all{it!=null}) {
            "VIDEO3D_PRECAL_A4_MASK_PROJECTION_FAILED"
        }
        val dstCorners3250=MatOfPoint2f(
            *projectedCorners3250.filterNotNull().toTypedArray())
        val transform3250=Imgproc.getPerspectiveTransform(
            srcCorners3250,dstCorners3250)
        val source3250=Mat(height3250,width3250,CvType.CV_8UC1)
        val split3250=Mat(height3250,width3250,CvType.CV_8UC1)
        val warped3250=Mat()
        val permitted3250=Mat()
        val candidates3250=MatOfPoint()
        val kernel3250=Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,Size(9.0,9.0))
        try {
            source3250.put(0,0,mask3250.pixels3250)
            val crossMid3250=mask3250.leftCrossXpx3250+32.5*ppm3250
            return (0..1).map{side3250->
                val data3250=mask3250.pixels3250.copyOf()
                var sourceCount3250=0
                for(i3250 in data3250.indices) {
                    val x3250=i3250%width3250
                    val belongs3250=if(side3250==0)
                        x3250<crossMid3250 else x3250>=crossMid3250
                    if(!belongs3250)data3250[i3250]=0
                    else if(data3250[i3250].toInt()!=0)sourceCount3250++
                }
                split3250.put(0,0,data3250)
                Imgproc.warpPerspective(split3250,warped3250,transform3250,
                    image3250.size(),Imgproc.INTER_NEAREST,
                    Core.BORDER_CONSTANT,Scalar(0.0))
                // Registration tolerance ONLY for search: actual Z is not
                // projected as zero during acceptance or triangulation.
                Imgproc.dilate(warped3250,permitted3250,kernel3250)
                candidates3250.release()
                val pts3250=if(Core.countNonZero(permitted3250)>0) {
                    Imgproc.goodFeaturesToTrack(
                        image3250,candidates3250,180,0.008,7.0,permitted3250)
                    candidates3250.toArray().toList()
                } else emptyList()
                Eye3250(
                    if(side3250==0)"imageLeft" else "imageRight",
                    paperToFrame3250(
                        mask3250.leftCrossXpx3250+
                            (if(side3250==0)0.0 else 65.0*ppm3250),
                        mask3250.leftCrossYpx3250),
                    pts3250,pts3250.indices.toList(),
                    sourceCount3250,Core.countNonZero(warped3250))
            }
        } finally {
            srcCorners3250.release();dstCorners3250.release()
            transform3250.release();source3250.release()
            split3250.release();warped3250.release()
            permitted3250.release();candidates3250.release()
            kernel3250.release()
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
