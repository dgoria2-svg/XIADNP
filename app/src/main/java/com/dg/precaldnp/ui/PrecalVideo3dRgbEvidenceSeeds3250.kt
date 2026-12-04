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

    data class TemporalRimMaskAudit3250(
        val mask3250:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250,
        val status3250:String,
        val originalWhite3250:Int,
        val excludedTemporalWhite3250:Int,
        val cavityCount3250:Int,
        val image3250:Mat
    )

    /**
     * Diagnostic TEMPORAL branch guard, no FIL and no imposed rim curve.
     * Use the two large real black lens apertures to localize the outer
     * temporal direction. In 5-degree angular sectors reject only observed
     * peripheral white past the locally measured 85th percentile shell
     * plus 0.5mm tolerance. Protect non-temporal and unmeasured sectors.
     *
     * It never synthesizes new white pixels. Morphological closing finds
     * the optical apertures only; it does NOT change admitted evidence.
     * If two real lens apertures cannot be identified, return an explicit
     * invalid status, not a manufactured temporal boundary.
     */
    fun temporalRimMaskAudit3250(
        source3250:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250
    ):TemporalRimMaskAudit3250 {
        val w3250=source3250.width3250
        val h3250=source3250.height3250
        val sourceMat3250=Mat(h3250,w3250,CvType.CV_8UC1)
        val closed3250=Mat()
        val hierarchy3250=Mat()
        val contours3250=ArrayList<MatOfPoint>()
        val display3250=Mat()
        val ppm3250=source3250.pxPerMm3250.toDouble()
        val closeRadius3250=kotlin.math.ceil(ppm3250*0.65)
            .toInt().coerceIn(3,24)
        val kernel3250=Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size((closeRadius3250*2+1).toDouble(),
                (closeRadius3250*2+1).toDouble()))
        sourceMat3250.put(0,0,source3250.pixels3250)
        Imgproc.cvtColor(sourceMat3250,display3250,Imgproc.COLOR_GRAY2BGR)
        try {
            Imgproc.morphologyEx(sourceMat3250,closed3250,
                Imgproc.MORPH_CLOSE,kernel3250)
            Imgproc.findContours(closed3250,contours3250,hierarchy3250,
                Imgproc.RETR_TREE,Imgproc.CHAIN_APPROX_SIMPLE)
            val ranked3250=contours3250.indices.filter{index3250->
                val parent3250=hierarchy3250.get(0,index3250)?.get(3)
                    ?.toInt()?:-1
                val area3250=Imgproc.contourArea(contours3250[index3250])
                parent3250>=0&&
                    area3250>=8000.0&&
                    area3250>=15.0*15.0*ppm3250*ppm3250
            }.sortedByDescending{Imgproc.contourArea(contours3250[it])}
                .take(2).sortedBy{
                    Imgproc.boundingRect(contours3250[it]).x
                }
            if(ranked3250.size!=2) {
                Imgproc.putText(display3250,
                    "TEMPORAL MASK UNSUPPORTED: TWO LENS CAVITIES REQUIRED",
                    Point(12.0,26.0),Imgproc.FONT_HERSHEY_SIMPLEX,.45,
                    Scalar(0.0,0.0,255.0),2)
                return TemporalRimMaskAudit3250(source3250,
                    "TWO_LENS_CAVITIES_NOT_IDENTIFIED",
                    Core.countNonZero(sourceMat3250),0,
                    ranked3250.size,display3250)
            }
            val detected3250=source3250.pixels3250.copyOf()
            val originalCount3250=Core.countNonZero(sourceMat3250)
            var removed3250=0
            val half3250=source3250.leftCrossXpx3250+32.5*ppm3250
            val binCount3250=72
            for(side3250 in 0..1) {
                val hole3250=Mat.zeros(h3250,w3250,CvType.CV_8UC1)
                val inverse3250=Mat()
                val distance3250=Mat()
                try {
                    val holeContour3250=contours3250[ranked3250[side3250]]
                    val moments3250=Imgproc.moments(holeContour3250)
                    if(moments3250.m00<=0.0)continue
                    val centerX3250=moments3250.m10/moments3250.m00
                    val centerY3250=moments3250.m01/moments3250.m00
                    Imgproc.drawContours(hole3250,
                        listOf(holeContour3250),0,Scalar(255.0),-1)
                    Core.bitwise_not(hole3250,inverse3250)
                    Imgproc.distanceTransform(inverse3250,distance3250,
                        Imgproc.DIST_L2,Imgproc.DIST_MASK_PRECISE)
                    val distances3250=FloatArray(w3250*h3250)
                    distance3250.get(0,0,distances3250)
                    val bins3250=Array(binCount3250){ArrayList<Float>()}
                    val assigned3250=IntArray(w3250*h3250){-1}
                    for(y3250 in 0 until h3250) {
                        for(x3250 in 0 until w3250) {
                            val index3250=y3250*w3250+x3250
                            if((source3250.pixels3250[index3250]
                                    .toInt() and 255)==0)continue
                            if(if(side3250==0)x3250>=half3250
                               else x3250<half3250)continue
                            val dx3250=x3250-centerX3250
                            val dy3250=y3250-centerY3250
                            // The annotated patilla/hinge branch emerges
                            // from the UPPER temporal corner; the lower
                            // temporal arc belongs to the eyewire and is
                            // always preserved.
                            if(dy3250>=0.0)continue
                            val angle3250=kotlin.math.atan2(dy3250,dx3250)
                            val angularOffset3250=if(side3250==0)
                                kotlin.math.abs(kotlin.math.abs(angle3250)-
                                    Math.PI)
                                else kotlin.math.abs(angle3250)
                            // Only the outer temporal fan: bridge and
                            // superior/inferior arcuate rims are unchanged.
                            if(angularOffset3250>=0.65)continue
                            if(side3250==0&&dx3250>=0.0)continue
                            if(side3250==1&&dx3250<=0.0)continue
                            val bin3250=kotlin.math.floor(
                                (angle3250+Math.PI)/(2*Math.PI)*
                                    binCount3250).toInt().coerceIn(
                                        0,binCount3250-1)
                            assigned3250[index3250]=bin3250
                            bins3250[bin3250].add(distances3250[index3250])
                        }
                    }
                    val limits3250=FloatArray(binCount3250){
                        Float.POSITIVE_INFINITY
                    }
                    for(bin3250 in 0 until binCount3250) {
                        val samples3250=bins3250[bin3250]
                        if(samples3250.size<16)continue
                        samples3250.sort()
                        val rank3250=kotlin.math.floor(
                            0.85*(samples3250.size-1)).toInt()
                        limits3250[bin3250]=
                            samples3250[rank3250]+(0.5*ppm3250).toFloat()
                    }
                    for(index3250 in detected3250.indices) {
                        val bin3250=assigned3250[index3250]
                        if(bin3250<0)continue
                        if(distances3250[index3250]>limits3250[bin3250]){
                            detected3250[index3250]=0
                            removed3250++
                            val y3250=index3250/w3250
                            val x3250=index3250%w3250
                            Imgproc.circle(display3250,
                                Point(x3250.toDouble(),y3250.toDouble()),
                                1,Scalar(0.0,0.0,255.0),-1)
                        }
                    }
                } finally {
                    hole3250.release();inverse3250.release()
                    distance3250.release()
                }
            }
            Imgproc.putText(display3250,
                "WHITE=ORIGINAL RED=TEMPORAL BRANCH CANDIDATES EXCLUDED",
                Point(12.0,24.0),Imgproc.FONT_HERSHEY_SIMPLEX,.43,
                Scalar(220.0,220.0,220.0),2)
            return TemporalRimMaskAudit3250(
                source3250.copy(pixels3250=detected3250),
                "TWO_REAL_APERTURES_DETECTED_TEMPORAL_GUARD_EXPERIMENTAL",
                originalCount3250,removed3250,2,display3250)
        } catch(t3250:Throwable) {
            display3250.release()
            throw t3250
        } finally {
            sourceMat3250.release();closed3250.release()
            hierarchy3250.release();kernel3250.release()
            contours3250.forEach{it.release()}
        }
    }

    fun inside3250(allowed3250:Mat,p3250:Point):Boolean {
        val x3250=kotlin.math.round(p3250.x).toInt()
        val y3250=kotlin.math.round(p3250.y).toInt()
        return x3250 in 0 until allowed3250.cols() &&
            y3250 in 0 until allowed3250.rows() &&
            allowed3250.get(y3250,x3250)[0]>0.0
    }

    fun nativeSupport3250(image:Mat,globalEdges:Mat,
        mask:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250,side:Int,
        localTemporal:Boolean,project:(Double,Double,Double)->Point?):Mat {
        val allowed=allowedForView3250(image,mask,side,project)
        val result=Mat();val pts=MatOfPoint()
        try{
            Core.bitwise_and(globalEdges,allowed,result)
            val before=Core.countNonZero(result)
            if(localTemporal&&Core.countNonZero(allowed)>0){
                Core.findNonZero(allowed,pts)
                val bounds=Imgproc.boundingRect(pts)
                // Outer half of the observed projected eye mask, with 4px context.
                val split=bounds.x+bounds.width/2
                val l=if(side==0)bounds.x else split
                val r=if(side==0)split else bounds.x+bounds.width
                val x0=maxOf(0,l-4);val x1=minOf(image.cols(),r+4)
                val y0=maxOf(0,bounds.y-4);val y1=minOf(image.rows(),bounds.y+bounds.height+4)
                if(x1-x0>=5&&y1-y0>=5&&r>l){
                    val rect=org.opencv.core.Rect(x0,y0,x1-x0,y1-y0)
                    val roi=image.submat(rect)
                    try{
                        val local=com.dg.precaldnp.vision.JugoprexFirstCaptureCoreEdgeMap3250.buildFromGrayMat3250(roi)
                        val support=ByteArray(image.rows()*image.cols())
                        for(y in bounds.y until bounds.y+bounds.height)for(x in l until r){
                            val i=(y-y0)*rect.width+x-x0
                            if(local[i].toInt()!=0)support[y*image.cols()+x]=255.toByte()
                        }
                        val extra=Mat(image.rows(),image.cols(),CvType.CV_8UC1)
                        try{extra.put(0,0,support);Core.bitwise_and(extra,allowed,extra);Core.bitwise_or(result,extra,result)}
                        finally{extra.release()}
                    }finally{roi.release()}
                }
            }
            android.util.Log.i("PRECAL_NATIVE_EDGE3250","side=$side localTemporal=$localTemporal globalSupport=$before recovered=${Core.countNonZero(result)-before} method=JUGOPREX_SOBEL")
            return result
        }catch(t:Throwable){result.release();throw t}
        finally{allowed.release();pts.release()}
    }

    fun observe3250(
        image3250:Mat,
        mask3250:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250,
        selectOnGrid3250:Boolean=false,
        nativeEdges3250:Mat?=null,
        nativePerEye3250:List<Mat>?=null,
        projectA43250:(Double,Double,Double)->Point?
    ):List<Eye3250> {
        return (0..1).map { side3250 ->
            val allowed3250=allowedForView3250(
                image3250,mask3250,side3250,projectA43250)
            val candidates3250=MatOfPoint()
            val search=Mat();val kernel=Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE,Size(3.0,3.0))
            try {
                val native=nativePerEye3250?.get(side3250)?:nativeEdges3250
                if(native!=null){
                    Imgproc.dilate(native,search,kernel)
                    Core.bitwise_and(search,allowed3250,search)
                }else allowed3250.copyTo(search)
                val measured=ArrayList<Point>()
                if(Core.countNonZero(search)>0) {
                    if(selectOnGrid3250){
                        val cx=projectA43250(if(side3250==0)-32.5 else 32.5,138.195,0.0)
                        require(cx!=null){"PRECAL_NATIVE_SECTOR_CENTER_UNAVAILABLE"}
                        val w=search.cols();val h=search.rows()
                        val input=ByteArray(w*h);search.get(0,0,input)
                        val sectors=ByteArray(input.size){i->
                            if(input[i].toInt()==0)(-1).toByte()
                            else (((kotlin.math.atan2(i/w-cx.y,i%w-cx.x)+Math.PI)/(2*Math.PI))*8).toInt().coerceIn(0,7).toByte()
                        }
                        val sectorMask=Mat(h,w,CvType.CV_8UC1)
                        try{
                            for(sec in 0 until 8){
                                sectorMask.put(0,0,ByteArray(input.size){if(sectors[it].toInt()==sec)255.toByte() else 0})
                                if(Core.countNonZero(sectorMask)==0)continue
                                Imgproc.goodFeaturesToTrack(image3250,candidates3250,45,.008,3.0,sectorMask)
                                for(p in candidates3250.toArray()){
                                    if(measured.none{hypot(it.x-p.x,it.y-p.y)<3.0})measured.add(p)
                                }
                            }
                        }finally{sectorMask.release()}
                    }else{
                        Imgproc.goodFeaturesToTrack(image3250,candidates3250,180,.008,7.0,search)
                        measured.addAll(candidates3250.toArray())
                    }
                }
                // Experimental dense grid: every row is PARALLEL to the
                // 65 mm line between the printed crosses in A4 coordinates.
                // Its projections at multiple Z values are SEARCH LINES ONLY.
                // Actual RGB corners remain the ONLY points eligible for LK.
                val measured3250=measured.toList()
                val assigned3250=if(selectOnGrid3250)
                    pickObservedCornersOnHorizontalGrid3250(
                         measured3250,mask3250,side3250,projectA43250)
                         .toMap().let{ rows3250 ->
                             // Grid rows are labels, not gates. Keep all observed RGB corners.
                             measured3250.map{it to rows3250[it]}
                         }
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
                allowed3250.release();candidates3250.release();search.release();kernel.release()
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
