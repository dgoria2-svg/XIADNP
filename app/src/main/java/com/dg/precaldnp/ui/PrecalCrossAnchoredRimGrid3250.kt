package com.dg.precaldnp.ui

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Video3D PRECAL only. An INDEPENDENT grid for each physical cross printed
 * on the A4 behind the two eyewires. Not sourced from FIL/OMA/Face.
 *
 * A4 marker geometry is only a coarse search window. The cross center is
 * accepted ONLY on a detected horizontal+vertical printed stroke pair.
 * Observed inward-bright to rim-dark transitions create the per-eye
 * correspondence mask; no interpolated / guessed rim points are introduced.
 * A silhouette cannot identify the eyewire's physical INNER FACE surface,
 * so every 3D result stays diagnostic without optical authority.
 */
internal object PrecalCrossAnchoredRimGrid3250 {
    data class Eye3250(
        val id3250:String,
        val cross3250:Point?,
        val crossContrast3250:Double,
        val observedBoundary3250:List<Point>,
        val observedRayIndices3250:List<Int>,
        val sourceMask3250:Mat?,
        val sourceRoi3250:Rect?
    ) {
        val gridReady3250:Boolean
            get()=cross3250!=null && sourceMask3250!=null &&
                sourceRoi3250!=null && observedBoundary3250.size>=16
        fun release3250(){ sourceMask3250?.release() }
    }

    private data class Luma3250(
        val width3250:Int,val height3250:Int,val bytes3250:ByteArray
    )
    private fun sample3250(luma3250:Luma3250,x3250:Int,y3250:Int):Double? {
        if(x3250<0 || y3250<0 ||
            x3250>=luma3250.width3250||y3250>=luma3250.height3250)return null
        // 8-bit unsigned luma copied once: no repeated OpenCV JNI reads.
        return (luma3250.bytes3250[
            y3250*luma3250.width3250+x3250].toInt() and 0xff).toDouble()
    }

    /** Project a point on the PRINTED A4 marker plane into the current
     * camera image. The eyewire bay is beyond the lower marker row (v>1):
     * bilinear extrapolation is not projectively correct there.
     * Normalized coordinates are relative to the four SAME physical markers
     * regardless of analysis resolution, crop or rotation.
     */
    private fun projectPaper3250(p3250:List<Point>,u3250:Double,v3250:Double):Point {
        require(p3250.size==4)
        val canonical3250=MatOfPoint2f(
            Point(0.0,0.0),Point(1.0,0.0),
            Point(1.0,1.0),Point(0.0,1.0))
        val markers3250=MatOfPoint2f(*p3250.toTypedArray())
        val query3250=MatOfPoint2f(Point(u3250,v3250))
        val projected3250=MatOfPoint2f()
        val h3250=Imgproc.getPerspectiveTransform(canonical3250,markers3250)
        try {
            Core.perspectiveTransform(query3250,projected3250,h3250)
            return projected3250.toArray().single()
        } finally {
            canonical3250.release();markers3250.release()
            query3250.release();projected3250.release();h3250.release()
        }
    }

    private fun crossScore3250(luma3250:Luma3250,x3250:Int,y3250:Int):Double {
        // Orthogonal black strokes (the two PRINTED crosses).
        // Compare the 23 px vertical/horizontal center segments against
        // neighboring segments 6px to each side.
        var centralV3250=0.0;var neighborV3250=0.0
        var centralH3250=0.0;var neighborH3250=0.0
        for(d3250 in -11..11) {
            val vc3250=sample3250(luma3250,x3250,y3250+d3250)?:return 0.0
            val vl3250=sample3250(luma3250,x3250-6,y3250+d3250)?:return 0.0
            val vr3250=sample3250(luma3250,x3250+6,y3250+d3250)?:return 0.0
            val hc3250=sample3250(luma3250,x3250+d3250,y3250)?:return 0.0
            val ht3250=sample3250(luma3250,x3250+d3250,y3250-6)?:return 0.0
            val hb3250=sample3250(luma3250,x3250+d3250,y3250+6)?:return 0.0
            centralV3250+=vc3250
            neighborV3250+=(vl3250+vr3250)*.5
            centralH3250+=hc3250
            neighborH3250+=(ht3250+hb3250)*.5
        }
        return min((neighborV3250-centralV3250)/23.0,
            (neighborH3250-centralH3250)/23.0)
    }

    private fun findCross3250(luma3250:Luma3250,pred3250:Point):Pair<Point,Double>? {
        val x3250=pred3250.x.roundToInt()
        val y3250=pred3250.y.roundToInt()
        var bestScore3250=0.0;var best3250:Point?=null
        for(yy3250 in (y3250-20)..(y3250+20)) {
            for(xx3250 in (x3250-20)..(x3250+20)) {
                val score3250=crossScore3250(luma3250,xx3250,yy3250)
                if(score3250>bestScore3250) {
                    bestScore3250=score3250
                    best3250=Point(xx3250.toDouble(),yy3250.toDouble())
                }
            }
        }
        // Explicitly reject, not silently use template coordinate.
        return best3250?.takeIf { bestScore3250>=25.0 }?.let {
            it to bestScore3250
        }
    }

    /**
     * Independent measured printed cross, not projected as an observation.
     * PRECAL Video3D can use this hold-out control without creating any
     * radial rim search or feeding a cross back into A4 solvePnP.
     */
    fun detectPrintedCross3250(gray3250:Mat,prediction3250:Point):Pair<Point,Double>? {
        require(gray3250.type()==CvType.CV_8UC1)
        val data3250=ByteArray(gray3250.rows()*gray3250.cols())
        require(gray3250.get(0,0,data3250)==data3250.size)
        return findCross3250(
            Luma3250(gray3250.cols(),gray3250.rows(),data3250),
            prediction3250)
    }

    private fun observedRimPoint3250(
        luma3250:Luma3250,cross3250:Point,ang3250:Double,maxRadius3250:Int
    ):Point? {
        val dx3250=cos(ang3250);val dy3250=sin(ang3250)
        fun sampleR3250(r3250:Int):Double?=sample3250(luma3250,
            (cross3250.x+dx3250*r3250).roundToInt(),
            (cross3250.y+dy3250*r3250).roundToInt())
        for(r3250 in 18..(maxRadius3250-5)) {
            val inside3250=(r3250-6..r3250-3).mapNotNull{sampleR3250(it)}
            val outside3250=(r3250+1..r3250+4).mapNotNull{sampleR3250(it)}
            if(inside3250.size<4||outside3250.size<4)continue
            val bright3250=inside3250.average()
            val dark3250=outside3250.average()
            if(bright3250>140.0 && dark3250<145.0 &&
                bright3250-dark3250>=30.0) {
                return Point(cross3250.x+dx3250*r3250,
                    cross3250.y+dy3250*r3250)
            }
        }
        return null
    }

    fun observe3250(gray3250:Mat,markerCenters3250:List<Point>):List<Eye3250> {
        if(markerCenters3250.size!=4)return emptyList()
        require(gray3250.type()==CvType.CV_8UC1) {
            "PRECAL_CROSS_GRID_REQUIRES_8BIT_LUMA"
        }
        val bytes3250=ByteArray(gray3250.rows()*gray3250.cols())
        val copied3250=gray3250.get(0,0,bytes3250)
        require(copied3250==bytes3250.size) {
            "PRECAL_CROSS_GRID_INCOMPLETE_LUMA_COPY"
        }
        val luma3250=Luma3250(gray3250.cols(),gray3250.rows(),bytes3250)
        val span3250=(
            (markerCenters3250[1].x-markerCenters3250[0].x)+
            (markerCenters3250[2].x-markerCenters3250[3].x))*.5
        // The earlier 112px cap was tuned for ~640x480 analysis. At
        // 1440x1080 it cuts the radial search before the physical eyewire.
        // Scale the search budget from the observed A4 marker separation,
        // not from a nominal video resolution or synthetic FIL contour.
        val samplingScale3250=(span3250/320.0).coerceIn(0.5,4.0)
        val maxRadius3250=min(
            (112.0*samplingScale3250).roundToInt(),
            max((38.0*samplingScale3250).roundToInt(),
                (span3250*.43).roundToInt())
        )
        // Layout of the TWO printed center crosses in the A4 template.
        // Used ONLY to find a real printed cross within +/-20 px.
        val anchors3250=listOf(
            "imageLeft" to .26, "imageRight" to .72
        )
        return anchors3250.map{(name3250,u3250)->
            // This location is expressed in A4 marker-plane units, NOT in pixels.
            // In the 2026-11-27 RGB frame the ink line is centered around
            // normalized v=1.40. The old bilinear v=1.47 box landed BELOW it.
            // Homographic projection handles camera perspective beyond v=1.
            val predicted3250=projectPaper3250(markerCenters3250,u3250,1.40)
            val detected3250=findCross3250(luma3250,predicted3250)
            val realCross3250=detected3250?.first
            val observedIndexed3250=if(realCross3250==null)
                emptyList<Pair<Int,Point>>() else (0 until 18).mapNotNull {
                    i3250 -> observedRimPoint3250(luma3250,realCross3250,
                        i3250*Math.PI/9.0,maxRadius3250)?.let {
                        i3250 to it
                    }
                }
            val rim3250=observedIndexed3250.map{it.second}
            val mask3250=if(rim3250.size>=16) {
                // Observed points only: never substitute a synthetic FIL.
                Mat.zeros(gray3250.size(),CvType.CV_8UC1).also { m3250->
                    for(pt3250 in rim3250) {
                        Imgproc.circle(m3250,pt3250,9,Scalar(255.0),-1)
                    }
                }
            } else null
            val roi3250=if(mask3250!=null) {
                val minX3250=max(0,(rim3250.minOf{it.x}-11).roundToInt())
                val maxX3250=min(gray3250.cols()-1,
                    (rim3250.maxOf{it.x}+11).roundToInt())
                val minY3250=max(0,(rim3250.minOf{it.y}-11).roundToInt())
                val maxY3250=min(gray3250.rows()-1,
                    (rim3250.maxOf{it.y}+11).roundToInt())
                Rect(minX3250,minY3250,maxX3250-minX3250+1,
                    maxY3250-minY3250+1)
            } else null
            Eye3250(name3250,realCross3250,detected3250?.second?:0.0,
                rim3250,observedIndexed3250.map{it.first},mask3250,roi3250)
        }
    }

    private fun horizontalPolygonCuts3250(
        rim3250:List<Point>,y3250:Double
    ):List<Double> {
        val xs3250=ArrayList<Double>()
        for(i3250 in rim3250.indices) {
            val a3250=rim3250[i3250]
            val b3250=rim3250[(i3250+1)%rim3250.size]
            if((a3250.y<=y3250 && b3250.y>y3250) ||
                (b3250.y<=y3250 && a3250.y>y3250)) {
                val t3250=(y3250-a3250.y)/(b3250.y-a3250.y)
                xs3250.add(a3250.x+(b3250.x-a3250.x)*t3250)
            }
        }
        return xs3250.sorted()
    }

    private fun verticalPolygonCuts3250(
        rim3250:List<Point>,x3250:Double
    ):List<Double> {
        val ys3250=ArrayList<Double>()
        for(i3250 in rim3250.indices) {
            val a3250=rim3250[i3250]
            val b3250=rim3250[(i3250+1)%rim3250.size]
            if((a3250.x<=x3250 && b3250.x>x3250) ||
                (b3250.x<=x3250 && a3250.x>x3250)) {
                val t3250=(x3250-a3250.x)/(b3250.x-a3250.x)
                ys3250.add(a3250.y+(b3250.y-a3250.y)*t3250)
            }
        }
        return ys3250.sorted()
    }

    fun overlay3250(
        gray3250:Mat,eyes3250:List<Eye3250>,
        markerCenters3250:List<Point>
    ):Mat {
        val display3250=Mat()
        Imgproc.cvtColor(gray3250,display3250,Imgproc.COLOR_GRAY2BGR)
        // All four ACTUALLY DETECTED metric A4 marker centers are visible,
        // independently of whether either printed cross is detected.
        if(markerCenters3250.size==4) {
            val labels3250=listOf("TL","TR","BR","BL")
            for(i3250 in 0..3) {
                val p3250=markerCenters3250[i3250]
                Imgproc.rectangle(display3250,
                    Point(p3250.x-11,p3250.y-11),
                    Point(p3250.x+11,p3250.y+11),
                    Scalar(0.0,220.0,0.0),2)
                Imgproc.putText(display3250,labels3250[i3250],
                    Point(p3250.x+13,p3250.y-10),
                    Imgproc.FONT_HERSHEY_SIMPLEX,.45,
                    Scalar(0.0,220.0,0.0),1)
            }
        }
        for((index3250,eye3250) in eyes3250.withIndex()) {
            if(eye3250.cross3250==null) {
                // Explicit FAILED SEARCH: red rectangle at the anticipated
                // cross area; never draw a fake cross as detected.
                if(markerCenters3250.size==4) {
                    val u3250=if(index3250==0).26 else .72
                    val predicted3250=projectPaper3250(markerCenters3250,u3250,1.40)
                    Imgproc.rectangle(display3250,
                        Point(predicted3250.x-20,predicted3250.y-20),
                        Point(predicted3250.x+20,predicted3250.y+20),
                        Scalar(0.0,0.0,255.0),2)
                    Imgproc.putText(display3250,"CROSS NOT FOUND",
                        Point(predicted3250.x-48,predicted3250.y-26),
                        Imgproc.FONT_HERSHEY_SIMPLEX,.35,
                        Scalar(0.0,0.0,255.0),1)
                }
                continue
            }
            val center3250=eye3250.cross3250 ?:continue
            val rim3250=eye3250.observedBoundary3250
            // Cyan CROSS = actually detected print, not FIL center.
            Imgproc.drawMarker(display3250,center3250,Scalar(255.0,255.0,0.0),
                Imgproc.MARKER_CROSS,20,2)
            if(eye3250.gridReady3250) {
                // Virtual ORTHOGONAL grid from this eye's printed cross.
                // Drawn only inside the perimeter bounded by observed
                // radial ray hits; this does not invent measurement points.
                val left3250=center3250.x-rim3250.minOf{it.x}
                val right3250=rim3250.maxOf{it.x}-center3250.x
                val top3250=center3250.y-rim3250.minOf{it.y}
                val bottom3250=rim3250.maxOf{it.y}-center3250.y
                for(frac3250 in listOf(-.55,0.0,.55)) {
                    val x3250=center3250.x+frac3250*
                        (if(frac3250<0)left3250 else right3250)
                    val cuts3250=verticalPolygonCuts3250(rim3250,x3250)
                    if(cuts3250.size>=2)Imgproc.line(display3250,
                        Point(x3250,cuts3250.first()),
                        Point(x3250,cuts3250.last()),
                        Scalar(255.0,110.0,0.0),1)
                }
                for(frac3250 in listOf(-.5,.5)) {
                    val y3250=center3250.y+frac3250*
                        (if(frac3250<0)top3250 else bottom3250)
                    val cuts3250=horizontalPolygonCuts3250(rim3250,y3250)
                    if(cuts3250.size>=2)Imgproc.line(display3250,
                        Point(cuts3250.first(),y3250),
                        Point(cuts3250.last(),y3250),
                        Scalar(255.0,110.0,0.0),1)
                }
                // Green dots = actual observed luminance transitions.
                for(pt3250 in rim3250)
                    Imgproc.circle(display3250,pt3250,2,
                        Scalar(0.0,255.0,0.0),-1)
            }
            Imgproc.putText(display3250,eye3250.id3250,
                Point(center3250.x-26,center3250.y+20),
                Imgproc.FONT_HERSHEY_SIMPLEX,.35,Scalar(255.0,255.0,0.0),1)
        }
        return display3250
    }

}
