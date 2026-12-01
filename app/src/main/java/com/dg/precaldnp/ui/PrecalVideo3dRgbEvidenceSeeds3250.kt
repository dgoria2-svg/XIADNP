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
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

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
    // Experimental search volume relative to the printed A4 crosses (Z=0).
    // Negative Z points towards the camera in the current paper-coordinate convention.
    // This is ONLY a candidate-search prior, never an assigned rim depth.
    private val SEARCH_DEPTH_MM3250 = doubleArrayOf(0.0,-4.0,-8.0,-12.0,-16.0,-20.0)

    data class Eye3250(
        val id3250:String,
        val cross3250:Point?,
        val observedBoundary3250:List<Point>,
        val observedRayIndices3250:List<Int>,
        val sourcePixels3250:Int,
        val projectedPixels3250:Int,
        val horizontalGridRowsMm3250:List<Double?> = emptyList()
    ) {
        val gridReady3250:Boolean get()=observedBoundary3250.size>=8
    }

    /**
     * The PRECAL mask is referenced to the two ALREADY EXCLUDED printed crosses.
     * Z=0 belongs to the A4 paper, not to the eyewire. Reproject the SAME source
     * evidence through a small, explicitly experimental depth sweep so that
     * perspective/parallax cannot exclude a real rim point before triangulation.
     * No FIL pixels, cross veto, scale, or measured XYZ are changed here.
     */
    fun allowedForView3250(
        image3250:Mat,
        mask3250:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250,
        side3250:Int,
        projectA43250:(Double,Double,Double)->Point?
    ):Mat {
        require(side3250 in 0..1 && image3250.type()==CvType.CV_8UC1)
        val w3250=mask3250.width3250
        val h3250=mask3250.height3250
        val ppm3250=mask3250.pxPerMm3250.toDouble()
        val from3250=MatOfPoint2f(
            Point(0.0,0.0),Point(w3250.toDouble(),0.0),
            Point(w3250.toDouble(),h3250.toDouble()),
            Point(0.0,h3250.toDouble()))
        val split3250=Mat(h3250,w3250,CvType.CV_8UC1)
        val warped3250=Mat()
        val allowed3250=Mat.zeros(image3250.size(),CvType.CV_8UC1)
        val dilated3250=Mat()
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
            for(z3250 in SEARCH_DEPTH_MM3250) {
                fun map3250(x3250:Double,y3250:Double):Point? =
                    projectA43250(
                        72.5+(x3250-mask3250.leftCrossXpx3250)/ppm3250-105.0,
                        230.0+(y3250-mask3250.leftCrossYpx3250)/ppm3250-91.805,
                        z3250)
                val corners3250=listOf(
                    map3250(0.0,0.0),map3250(w3250.toDouble(),0.0),
                    map3250(w3250.toDouble(),h3250.toDouble()),
                    map3250(0.0,h3250.toDouble()))
                require(corners3250.all{it!=null}) {
                    "VIDEO3D_PRECAL_DEPTH_VOLUME_PROJECTION_FAILED"
                }
                val to3250=MatOfPoint2f(*corners3250.filterNotNull().toTypedArray())
                val hTransform3250=try {
                    Imgproc.getPerspectiveTransform(from3250,to3250)
                } finally { to3250.release() }
                try {
                    Imgproc.warpPerspective(split3250,warped3250,hTransform3250,
                        image3250.size(),Imgproc.INTER_NEAREST,
                        Core.BORDER_CONSTANT,Scalar(0.0))
                    Core.bitwise_or(allowed3250,warped3250,allowed3250)
                } finally { hTransform3250.release() }
            }
            // Existing 4px observational tolerance. It never becomes a Z estimate.
            Imgproc.dilate(allowed3250,dilated3250,kernel3250)
            return dilated3250
        } catch(t3250:Throwable) {
            dilated3250.release()
            throw t3250
        } finally {
            from3250.release();split3250.release();warped3250.release()
            allowed3250.release();kernel3250.release()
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
        projectA43250:(Double,Double,Double)->Point?,
        selectOnGrid3250:Boolean=false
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
                // Experimental dense grid: every row is PARALLEL to the
                // 65 mm line between the printed crosses in A4 coordinates.
                // Its projections at multiple Z values are SEARCH LINES ONLY.
                // Actual RGB corners remain the ONLY points eligible for LK.
                val measured3250=candidates3250.toArray().toList()
                val assigned3250=if(selectOnGrid3250)
                    pickObservedCornersOnHorizontalGrid3250(
                        measured3250,mask3250,side3250,projectA43250)
                    else measured3250.map{it to null}
                val points3250=assigned3250.map{it.first}
                val horizontalRows3250=assigned3250.map{it.second}
                val crossX3250=mask3250.leftCrossXpx3250+
                    if(side3250==0)0f else 65f*mask3250.pxPerMm3250
                val center3250=projectA43250(
                    72.5+(crossX3250-mask3250.leftCrossXpx3250)/
                        mask3250.pxPerMm3250-105.0,
                    230.0-91.805,0.0)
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
                    sourcePixelCount3250,Core.countNonZero(allowed3250),
                    horizontalRows3250)
            } finally {
                allowed3250.release();candidates3250.release()
            }
        }
    }


    private const val GRID_ROW_SPACING_MM3250=2.0
    private const val CROSS_PAPER_Y_MM3250=138.195
    private const val GRID_TO_EDGE_MAX_PX3250=3.5

    /**
     * Select observed camera features near the perspective projection of
     * physical horizontal A4 lines. The mask limits X and Y boundaries;
     * the projected grid is swept over candidate Z depths but never assigns
     * depth to a feature. No synthetic point or FIL shape is triangulated.
     */
    private fun pickObservedCornersOnHorizontalGrid3250(
        corners3250:List<Point>,
        mask3250:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250,
        side3250:Int,
        project3250:(Double,Double,Double)->Point?
    ):List<Pair<Point,Double?>> {
        if(corners3250.isEmpty())return emptyList()
        val ppm3250=mask3250.pxPerMm3250.toDouble()
        require(ppm3250.isFinite()&&ppm3250>0.0)
        val maskWidth3250=mask3250.width3250
        val divider3250=mask3250.leftCrossXpx3250+32.5*ppm3250
        var minX3250=Int.MAX_VALUE;var maxX3250=-1
        var minY3250=Int.MAX_VALUE;var maxY3250=-1
        for(j3250 in mask3250.pixels3250.indices) {
            if(mask3250.pixels3250[j3250].toInt()==0)continue
            val x3250=j3250%maskWidth3250
            if(if(side3250==0)x3250>=divider3250 else x3250<divider3250)
                continue
            val y3250=j3250/maskWidth3250
            if(x3250<minX3250)minX3250=x3250
            if(x3250>maxX3250)maxX3250=x3250
            if(y3250<minY3250)minY3250=y3250
            if(y3250>maxY3250)maxY3250=y3250
        }
        if(maxX3250<minX3250||maxY3250<minY3250)
            return emptyList()
        fun physicalX3250(x3250:Double)=
            -32.5+(x3250-mask3250.leftCrossXpx3250)/ppm3250
        fun physicalY3250(y3250:Double)=
            CROSS_PAPER_Y_MM3250+
                (y3250-mask3250.leftCrossYpx3250)/ppm3250
        val low3250=physicalY3250(minY3250.toDouble())
        val high3250=physicalY3250(maxY3250.toDouble())
        val fromRow3250=floor(
            (low3250-CROSS_PAPER_Y_MM3250)/GRID_ROW_SPACING_MM3250
        ).toInt()
        val toRow3250=kotlin.math.ceil(
            (high3250-CROSS_PAPER_Y_MM3250)/GRID_ROW_SPACING_MM3250
        ).toInt()
        // Each projection is a finite image segment for a fixed physical
        // paper-Y and one hypothesized Z; true XYZ is found by triangulation.
        data class Segment3250(val rowMm:Double,val a:Point,val b:Point)
        val segments3250=ArrayList<Segment3250>()
        for(row3250 in fromRow3250..toRow3250) {
            val y3250=CROSS_PAPER_Y_MM3250+row3250*GRID_ROW_SPACING_MM3250
            for(z3250 in SEARCH_DEPTH_MM3250) {
                val left3250=project3250(
                    physicalX3250(minX3250.toDouble()),y3250,z3250)
                val right3250=project3250(
                    physicalX3250(maxX3250.toDouble()),y3250,z3250)
                if(left3250!=null&&right3250!=null)
                    segments3250.add(Segment3250(y3250,left3250,right3250))
            }
        }
        return corners3250.mapNotNull{observed3250->
            var nearest3250=Double.POSITIVE_INFINITY
            var row3250:Double?=null
            for(line3250 in segments3250) {
                val dx3250=line3250.b.x-line3250.a.x
                val dy3250=line3250.b.y-line3250.a.y
                val len3250=dx3250*dx3250+dy3250*dy3250
                if(len3250<1e-8)continue
                val t3250=(((observed3250.x-line3250.a.x)*dx3250+
                    (observed3250.y-line3250.a.y)*dy3250)/len3250)
                    .coerceIn(0.0,1.0)
                val distance3250=hypot(
                    observed3250.x-line3250.a.x-t3250*dx3250,
                    observed3250.y-line3250.a.y-t3250*dy3250)
                if(distance3250<nearest3250) {
                    nearest3250=distance3250
                    row3250=line3250.rowMm
                }
            }
            if(nearest3250<=GRID_TO_EDGE_MAX_PX3250&&row3250!=null)
                observed3250 to row3250 else null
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
