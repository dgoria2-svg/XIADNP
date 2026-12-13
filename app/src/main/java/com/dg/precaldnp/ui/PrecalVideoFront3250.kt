package com.dg.precaldnp.ui

import com.dg.precaldnp.vision.PrecalPaper3250
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.*

/** Frame 00 supplies only the frontal 2D reference. Never a triangulation view. */
internal object PrecalVideoFront3250 {
    data class Front(val gray:ByteArray,val w:Int,val h:Int,val ppm:Float,
        val pose:Video3dEvidenceReconstructor3250.Pose,val rotation:Int,
        val decodedToBay:DoubleArray)

    fun extract(frame:Video3dControlledWindow3250.Frame3250):Front {
        val uv=requireNotNull(frame.chromaNv213250){"FRAME00_COLOR_MISSING"}
        val w=frame.width3250;val h=frame.height3250
        require(w%2==0&&h%2==0&&frame.gray3250.size==w*h&&uv.size==w*h/2)
        val y=Video3dEvidenceReconstructor3250.oriented(frame)
        try {
            val marks=PrecalPaper3250.markers(y)
            require(marks.size==4){"FRAME00_MARKERS_MISSING_OR_AMBIGUOUS"}
            val pose=requireNotNull(Video3dEvidenceReconstructor3250.solvePose(0,marks,frame,y.cols(),y.rows())){
                "FRAME00_POSE_REJECTED"
            }
            require(Video3dEvidenceReconstructor3250.bothZonesVisible3250(pose)){"FRAME00_INCOMPLETE_SHEET"}
            val rotation=((frame.rotation3250%360)+360)%360
            val nv=Mat(h+h/2,w,CvType.CV_8UC1)
            val rgb=Mat();val upright=Mat()
            try {
                nv.put(0,0,frame.gray3250);nv.put(h,0,uv)
                Imgproc.cvtColor(nv,rgb,Imgproc.COLOR_YUV2RGB_NV21)
                when(rotation){
                    0->rgb.copyTo(upright)
                    90->Core.rotate(rgb,upright,Core.ROTATE_90_CLOCKWISE)
                    180->Core.rotate(rgb,upright,Core.ROTATE_180)
                    270->Core.rotate(rgb,upright,Core.ROTATE_90_COUNTERCLOCKWISE)
                    else->error("FRAME00_ROTATION_INVALID")
                }
                return rectify(upright,pose,rotation)
            } finally {nv.release();rgb.release();upright.release()}
        } finally {y.release()}
    }

    private fun rectify(rgb:Mat,pose:Video3dEvidenceReconstructor3250.Pose,rotation:Int):Front {
        val points=pose.markerCenters
        val span=points.indices.map{val a=points[it];val b=points[(it+1)%4];hypot(a.x-b.x,a.y-b.y)}.average()
        // One isotropic pixel grid, tied to observed sampling, exact 180 by 80 mm.
        val ticks=(span/150.0*20).roundToInt()
        require(ticks>=26){"FRAME00_SAMPLING_INSUFFICIENT"}
        val ppm=ticks/20f
        val w=ticks*9;val h=ticks*4
        val paper=PrecalPaper3250.transform(points,false)
        val rect=Mat(3,3,CvType.CV_64F)
        val bay=Mat();val gray=Mat();val coverage=Mat()
        val page=PrecalPaper3250.mask(rgb,points)
        try {
            val a=DoubleArray(9);paper.get(0,0,a)
            // Bay origin (15,190) mm, marker centre (105,91.805) mm.
            for(i in 0..2) {
                a[i]=ppm*(a[i]+90.0*a[i+6])
                a[i+3]=ppm*(a[i+3]-98.195*a[i+6])
            }
            rect.put(0,0,*a)
            val size=Size(w.toDouble(),h.toDouble())
            Imgproc.warpPerspective(page,coverage,rect,size,Imgproc.INTER_LINEAR)
            require(Core.minMaxLoc(coverage).minVal==255.0){"FRAME00_BAY_NOT_OBSERVED"}
            Imgproc.warpPerspective(rgb,bay,rect,size,Imgproc.INTER_LINEAR)
            Imgproc.cvtColor(bay,gray,Imgproc.COLOR_RGB2GRAY)
            return Front(ByteArray(w*h).also{gray.get(0,0,it)},w,h,ppm,pose,rotation,a)
        } finally {paper.release();rect.release();bay.release();gray.release();coverage.release();page.release()}
    }
}
