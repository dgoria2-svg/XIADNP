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
        selectOnGrid3250:Boolean=false,
        projectA43250:(Double,Double,Double)->Point?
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
    private const val GRID_INTERSECTION_RADIUS_PX3250=3.5

    private data class MaskGridHit3250(
        val rowPaperMm3250:Double,
        val xPaperMm3250:Double,
        val sourcePixel3250:Point
    )

    /**
     * The 2-mm horizontal paper grid is actually intersected with the
     * user-provided RGB mask (not merely with its bounding rectangle).
     * Every transition into or out of mask evidence is an intersection.
     * These points are search anchors, NOT synthesized physical edges.
     */
    private fun maskGridIntersections3250(
        mask3250:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250,
        side3250:Int
    ):List<MaskGridHit3250> {
        require(side3250 in 0..1)
        val ppm3250=mask3250.pxPerMm3250.toDouble()
        require(ppm3250.isFinite()&&ppm3250>0)
        val w3250=mask3250.width3250
        val h3250=mask3250.height3250
        val split3250=mask3250.leftCrossXpx3250+32.5*ppm3250
        val hits3250=ArrayList<MaskGridHit3250>()
        val rowMin3250=kotlin.math.ceil(
            (0.0-mask3250.leftCrossYpx3250/ppm3250)/
                GRID_ROW_SPACING_MM3250).toInt()
        val rowMax3250=floor(
            ((h3250-1.0-mask3250.leftCrossYpx3250)/ppm3250)/
                GRID_ROW_SPACING_MM3250).toInt()
        val fromX3250=if(side3250==0)0
            else kotlin.math.ceil(split3250).toInt().coerceIn(0,w3250)
        val toX3250=if(side3250==0)
            floor(split3250).toInt().coerceIn(0,w3250-1)
            else w3250-1
        if(fromX3250>toX3250)return emptyList()
        for(row3250 in rowMin3250..rowMax3250) {
            val srcY3250=(mask3250.leftCrossYpx3250+
                row3250*GRID_ROW_SPACING_MM3250*ppm3250)
                .roundToInt().coerceIn(0,h3250-1)
            var prev3250=false
            for(srcX3250 in fromX3250..(toX3250+1)) {
                val filled3250=srcX3250<=toX3250&&
                    (mask3250.pixels3250[srcY3250*w3250+srcX3250]
                        .toInt() and 255)!=0
                if(filled3250!=prev3250) {
                    val px3250=srcX3250.toDouble()
                    hits3250.add(MaskGridHit3250(
                        CROSS_PAPER_Y_MM3250+
                            row3250*GRID_ROW_SPACING_MM3250,
                        -32.5+(px3250-mask3250.leftCrossXpx3250)/ppm3250,
                        Point(px3250,srcY3250.toDouble())
                    ))
                }
                prev3250=filled3250
            }
        }
        return hits3250
    }

    /**
     * Real RGB feature must be near a projected MASK-GRID INTERSECTION,
     * tested at multiple depths to allow actual parallax. The Z hypothesis
     * never becomes a measured Z. Three-frame triangulation remains mandatory.
     */
    private fun pickObservedCornersOnHorizontalGrid3250(
        corners3250:List<Point>,
        mask3250:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250,
        side3250:Int,
        project3250:(Double,Double,Double)->Point?
    ):List<Pair<Point,Double?>> {
        val intersections3250=maskGridIntersections3250(mask3250,side3250)
        if(intersections3250.isEmpty()||corners3250.isEmpty())
            return emptyList()
        data class Projected3250(val pixel:Point,val rowMm:Double)
        val predictions3250=ArrayList<Projected3250>()
        for(hit3250 in intersections3250) {
            for(z3250 in SEARCH_DEPTH_MM3250) {
                val pixel3250=project3250(
                    hit3250.xPaperMm3250,hit3250.rowPaperMm3250,z3250)
                if(pixel3250!=null)
                    predictions3250.add(Projected3250(
                        pixel3250,hit3250.rowPaperMm3250))
            }
        }
        // An actual observed point can be selected once, regardless of
        // how many depth hypotheses project close to it.
        return corners3250.mapNotNull{observed3250->
            var distance3250=Double.POSITIVE_INFINITY
            var row3250:Double?=null
            for(pred3250 in predictions3250) {
                val d3250=hypot(observed3250.x-pred3250.pixel.x,
                    observed3250.y-pred3250.pixel.y)
                if(d3250<distance3250) {
                    distance3250=d3250
                    row3250=pred3250.rowMm
                }
            }
            if(distance3250<=GRID_INTERSECTION_RADIUS_PX3250&&row3250!=null)
                observed3250 to row3250 else null
        }
    }

    /**
     * Visual evidence with TWO coordinate systems explicitly distinguished:
     * CYAN: actual paper Z=0 reference grid, so it may NOT coincide with
     * eyewire pixels because the frame stands above the paper.
     * ORANGE: ACTUAL detected RGB candidates on the eyewire, grouped by the
     * paper-grid row selected during mask-intersection matching. Never draw
     * a made-up depth projection (formerly Z=-8) as a rim intersection.
     * GREEN: real source-frame points accepted for LK tracking.
     */
    fun renderVisibleGrid3250(
        gray3250:Mat,
        mask3250:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250,
        eyes3250:List<Eye3250>,
        project3250:(Double,Double,Double)->Point?
    ):Mat {
        val out3250=Mat()
        Imgproc.cvtColor(gray3250,out3250,Imgproc.COLOR_GRAY2BGR)
        val cyan3250=Scalar(255.0,235.0,0.0)
        val amber3250=Scalar(0.0,155.0,255.0)
        val green3250=Scalar(0.0,255.0,0.0)
        for(side3250 in 0..1) {
            val crossings3250=maskGridIntersections3250(mask3250,side3250)
            // Only show the plane reference where the source mask intersects
            // that row. This line is a PAPER coordinate, NOT an eyewire edge.
            for((row3250,points3250) in
                crossings3250.groupBy{it.rowPaperMm3250}) {
                val sorted3250=points3250.sortedBy{it.xPaperMm3250}
                if(sorted3250.size<2)continue
                val l3250=project3250(
                    sorted3250.first().xPaperMm3250,row3250,0.0)
                val r3250=project3250(
                    sorted3250.last().xPaperMm3250,row3250,0.0)
                if(l3250!=null&&r3250!=null)
                    Imgproc.line(out3250,l3250,r3250,cyan3250,1)
            }
            val eye3250=eyes3250.getOrNull(side3250)?:continue
            // These row markers are genuine image observations. For clarity
            // join only nearby points assigned to the SAME physical grid row;
            // do not draw through gaps or invent new intersection evidence.
            val grouped3250=eye3250.observedBoundary3250.indices
                .mapNotNull{index3250->
                    eye3250.horizontalGridRowsMm3250.getOrNull(index3250)
                        ?.let{row3250->
                            row3250 to eye3250.observedBoundary3250[index3250]
                        }
                }.groupBy{it.first}
            for((_,samples3250) in grouped3250) {
                val ordered3250=samples3250.map{it.second}
                    .sortedBy{it.x}
                for(j3250 in 0 until ordered3250.size-1) {
                    val a3250=ordered3250[j3250]
                    val b3250=ordered3250[j3250+1]
                    if(abs(a3250.x-b3250.x)<=24.0&&
                        abs(a3250.y-b3250.y)<=8.0)
                        Imgproc.line(out3250,a3250,b3250,amber3250,1)
                }
                for(actual3250 in ordered3250)
                    Imgproc.circle(out3250,actual3250,4,amber3250,1)
            }
            eye3250.cross3250?.let{
                Imgproc.drawMarker(out3250,it,cyan3250,
                    Imgproc.MARKER_CROSS,16,2)
            }
            for(real3250 in eye3250.observedBoundary3250)
                Imgproc.circle(out3250,real3250,2,green3250,-1)
        }
        Imgproc.putText(out3250,
            "CYAN=PAPER Z0  ORANGE=REAL RGB ON GRID  GREEN=LK SEED",
            Point(12.0,22.0),Imgproc.FONT_HERSHEY_SIMPLEX,.36,
            Scalar(255.0,255.0,255.0),2)
        return out3250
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
