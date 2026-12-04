package com.dg.precaldnp.ui

import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfByte
import org.opencv.core.MatOfFloat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.core.TermCriteria
import org.opencv.imgproc.Imgproc
import org.opencv.video.Video
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * PRECAL diagnostic-only. Track the ACTUALLY OBSERVED 18 radial rim evidence
 * points; never replace them with generic goodFeaturesToTrack corners.
 *
 * A4 paper-marker homography is ONLY an optical-flow INITIAL GUESS.
 * The final subpixel positions are observed by LK in real images, validated by
 * reverse flow and independently sampled Sobel magnitude/orientation in all
 * three keyframes. No homography, FIL shape or inferred pixel creates a rim hit.
 *
 * This does not prove the selected pixel is the physical inside surface.
 */
internal object PrecalGradientGuidedRimTracking3250 {
    data class Observation3250(
        val rayIndex3250:Int,
        val firstPx3250:Point,
        val lastPx3250:Point,
        val holdPx3250:Point,
        val forwardBackwardErrorPx3250:Double,
        val paperPlanarPredictionResidualPx3250:Double,
        val minimumGradientMagnitude3250:Double,
        val minimumOrientationAgreement3250:Double
    )

    private data class Gradient3250(val magnitude3250:Mat,val angle3250:Mat) {
        fun release3250() {
            magnitude3250.release();angle3250.release()
        }
    }

    private fun gradient3250(gray3250:Mat):Gradient3250 {
        val gx3250=Mat();val gy3250=Mat()
        val magnitude3250=Mat();val angle3250=Mat()
        try {
            Imgproc.Sobel(gray3250,gx3250,CvType.CV_32F,1,0,3)
            Imgproc.Sobel(gray3250,gy3250,CvType.CV_32F,0,1,3)
            Core.magnitude(gx3250,gy3250,magnitude3250)
            Core.phase(gx3250,gy3250,angle3250,true)
            // Exactly the saved gradient/XX.png scale, but retain 32-bit
            // precision for the test. Intensity is NOT a metric Z source.
            return Gradient3250(magnitude3250,angle3250)
        } catch(failure3250:Throwable) {
            magnitude3250.release();angle3250.release()
            throw failure3250
        } finally {
            gx3250.release();gy3250.release()
        }
    }

    private fun strongestGradient3250(
        g3250:Gradient3250,p3250:Point,edge:Mat?=null
    ):Pair<Double,Double>? {
        val cx3250=kotlin.math.round(p3250.x).toInt()
        val cy3250=kotlin.math.round(p3250.y).toInt()
        if(cx3250<3||cy3250<3||
            cx3250>=g3250.magnitude3250.cols()-3||
            cy3250>=g3250.magnitude3250.rows()-3)return null
        var maximum3250=0.0
        var direction3250=Double.NaN
        for(yy3250 in (cy3250-2)..(cy3250+2))
            for(xx3250 in (cx3250-2)..(cx3250+2)) {
                if(edge!=null&&edge.get(yy3250,xx3250)[0]==0.0)continue
                val m3250=g3250.magnitude3250.get(yy3250,xx3250)[0]
                if(m3250>maximum3250) {
                    maximum3250=m3250
                    direction3250=g3250.angle3250.get(yy3250,xx3250)[0]
                }
            }
        return if(maximum3250.isFinite()&&direction3250.isFinite())
            maximum3250/4.0 to direction3250 else null
    }

    /**
     * Source-frame magnitude validation for B. Original radial hits are
     * luminance transitions; keep only those that also have independently
     * OBSERVED Sobel energy. No synthetic boundary points are added.
     */
    fun sobelVerifiedSourceRayIndices3250(
        first3250:Mat, observed3250:List<Point>,
        rayIndices3250:List<Int>,nativeEdge:Mat?=null
    ):Set<Int> {
        require(observed3250.size==rayIndices3250.size) {
            "VIDEO3D_PRECAL_SCHARR_RAY_ID_MISMATCH"
        }
        val g3250=gradient3250(first3250)
        try {
            return observed3250.indices.mapNotNull { j3250 ->
                val evidence3250=strongestGradient3250(
                    g3250,observed3250[j3250],nativeEdge)
                if(evidence3250!=null&&(if(nativeEdge!=null)evidence3250.first>0.0 else evidence3250.first>=18.0))
                    rayIndices3250[j3250] else null
            }.toSet()
        } finally {
            g3250.release3250()
        }
    }

    fun follow3250(
        first3250:Mat,last3250:Mat,hold3250:Mat,
        firstMarkers3250:List<Point>,lastMarkers3250:List<Point>,
        holdMarkers3250:List<Point>,
        radialPoints3250:List<Point>,radialIndices3250:List<Int>,nativeEdges:List<Mat>?=null
    ):List<Observation3250> {
        require(firstMarkers3250.size==4&&lastMarkers3250.size==4&&
            holdMarkers3250.size==4) {
            "VIDEO3D_PRECAL_FOUR_REAL_MARKERS_REQUIRED"
        }
        require(radialPoints3250.size==radialIndices3250.size) {
            "VIDEO3D_PRECAL_RIM_RAY_IDENTITY_MISMATCH"
        }
        if(radialPoints3250.isEmpty())return emptyList()
        require(first3250.size()==last3250.size()&&
            first3250.size()==hold3250.size()) {
            "VIDEO3D_PRECAL_FRAME_GEOMETRY_MISMATCH"
        }

        val srcMarkers3250=MatOfPoint2f(*firstMarkers3250.toTypedArray())
        val bMarkers3250=MatOfPoint2f(*lastMarkers3250.toTypedArray())
        val hMarkers3250=MatOfPoint2f(*holdMarkers3250.toTypedArray())
        val planarB3250=Imgproc.getPerspectiveTransform(
            srcMarkers3250,bMarkers3250)
        val planarH3250=Imgproc.getPerspectiveTransform(
            srcMarkers3250,hMarkers3250)
        val seeds3250=MatOfPoint2f(*radialPoints3250.toTypedArray())
        val predictedB3250=MatOfPoint2f()
        val predictedH3250=MatOfPoint2f()
        val followedB3250=MatOfPoint2f()
        val followedH3250=MatOfPoint2f()
        val back3250=MatOfPoint2f()
        val statusB3250=MatOfByte();val statusH3250=MatOfByte()
        val statusBack3250=MatOfByte()
        val errorB3250=MatOfFloat();val errorH3250=MatOfFloat()
        val errorBack3250=MatOfFloat()
        var gradA3250:Gradient3250?=null
        var gradB3250:Gradient3250?=null
        var gradH3250:Gradient3250?=null
        try {
            Core.perspectiveTransform(seeds3250,predictedB3250,planarB3250)
            Core.perspectiveTransform(seeds3250,predictedH3250,planarH3250)
            followedB3250.fromArray(*predictedB3250.toArray())
            followedH3250.fromArray(*predictedH3250.toArray())

            val term3250=TermCriteria(
                TermCriteria.COUNT+TermCriteria.EPS,30,0.01)
            val flags3250=Video.OPTFLOW_USE_INITIAL_FLOW
            val win3250=Size(21.0,21.0)
            Video.calcOpticalFlowPyrLK(first3250,last3250,
                seeds3250,followedB3250,statusB3250,errorB3250,
                win3250,3,term3250,flags3250)
            back3250.fromArray(*seeds3250.toArray())
            Video.calcOpticalFlowPyrLK(last3250,first3250,
                followedB3250,back3250,statusBack3250,errorBack3250,
                win3250,3,term3250,flags3250)
            Video.calcOpticalFlowPyrLK(first3250,hold3250,
                seeds3250,followedH3250,statusH3250,errorH3250,
                win3250,3,term3250,flags3250)
            val b3250=followedB3250.toArray()
            val h3250=followedH3250.toArray()
            val backPoints3250=back3250.toArray()
            val paperB3250=predictedB3250.toArray()
            val bs3250=statusB3250.toArray()
            val hs3250=statusH3250.toArray()
            val rs3250=statusBack3250.toArray()
            gradA3250=gradient3250(first3250)
            gradB3250=gradient3250(last3250)
            gradH3250=gradient3250(hold3250)
            val accepted3250=ArrayList<Observation3250>(radialPoints3250.size)
            for(i3250 in radialPoints3250.indices) {
                if(i3250>=bs3250.size||i3250>=hs3250.size||
                    i3250>=rs3250.size||i3250>=b3250.size||
                    i3250>=h3250.size||i3250>=backPoints3250.size||
                    i3250>=paperB3250.size||bs3250[i3250].toInt()==0||
                    hs3250[i3250].toInt()==0||
                    rs3250[i3250].toInt()==0)continue
                val source3250=radialPoints3250[i3250]
                val fb3250=hypot(source3250.x-backPoints3250[i3250].x,
                    source3250.y-backPoints3250[i3250].y)
                if(fb3250>0.8)continue
                val p3250=b3250[i3250]
                val q3250=h3250[i3250]
                val planarResidual3250=hypot(p3250.x-paperB3250[i3250].x,
                    p3250.y-paperB3250[i3250].y)
                // A wrong edge jumping multiple pixels away from the
                // marker-predicted track is not accepted as an observed rim.
                // This is a diagnostic correspondence gate, never Z fallback.
                if(!planarResidual3250.isFinite()||
                    planarResidual3250>9.0)continue
                val ga3250=strongestGradient3250(gradA3250,source3250,nativeEdges?.get(0))?:continue
                val gb3250=strongestGradient3250(gradB3250,p3250,nativeEdges?.get(1))?:continue
                val gh3250=strongestGradient3250(gradH3250,q3250,nativeEdges?.get(2))?:continue
                val minStrength3250=min(ga3250.first,min(gb3250.first,gh3250.first))
                if(minStrength3250<(if(nativeEdges!=null)1e-6 else 18.0))continue
                val agreementB3250=abs(cos(
                    Math.toRadians(ga3250.second-gb3250.second)))
                val agreementH3250=abs(cos(
                    Math.toRadians(ga3250.second-gh3250.second)))
                val agreement3250=min(agreementB3250,agreementH3250)
                if(agreement3250<0.65)continue
                accepted3250.add(Observation3250(
                    radialIndices3250[i3250],source3250,p3250,q3250,
                    fb3250,planarResidual3250,minStrength3250,agreement3250))
            }
            return accepted3250
        } finally {
            gradA3250?.release3250();gradB3250?.release3250()
            gradH3250?.release3250()
            srcMarkers3250.release();bMarkers3250.release()
            hMarkers3250.release();planarB3250.release()
            planarH3250.release();seeds3250.release()
            predictedB3250.release();predictedH3250.release()
            followedB3250.release();followedH3250.release()
            back3250.release();statusB3250.release()
            statusH3250.release();statusBack3250.release()
            errorB3250.release();errorH3250.release();errorBack3250.release()
        }
    }
}
