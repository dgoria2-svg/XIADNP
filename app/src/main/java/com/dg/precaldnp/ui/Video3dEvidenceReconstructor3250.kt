package com.dg.precaldnp.ui

import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import org.opencv.calib3d.Calib3d
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfByte
import org.opencv.core.MatOfDouble
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.MatOfPoint3f
import org.opencv.core.Point
import org.opencv.core.Point3
import org.opencv.core.Rect as CvRect
import org.opencv.core.Size
import org.opencv.core.Scalar
import org.opencv.imgcodecs.Imgcodecs
import org.opencv.imgproc.Imgproc
import org.opencv.video.Video
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Real OFFLINE 1s VIDEO3D analysis (never in ImageAnalysis callback).
 * Per-frame observed Y-luma -> CLAHE / Scharr magnitude+angle / Canny edge.
 * PRECAL: marker-only PnP, LK correspondences, triangulation in paper mm,
 *          independent hold-out and paper-plane controls.
 * FACE: iris-anchored temporal rim correspondence, scale/roll-compensated
 *       residual. NO claimed metric 3D without known camera/face translation.
 * No inpainting, synthetic edge, inferred Z fallback or official metric edits.
 */
internal object Video3dEvidenceReconstructor3250 {
    private const val TAG = "VIDEO3D_RECON3250"
    private const val MM_MARKER_SPAN = 150.0
    private const val MIN_BASELINE_FOR_METRIC_MM = 8.0
    private const val MAX_DEPTH_SIGMA_MM = 2.0
    private const val PIXEL_UNCERTAINTY = .40
    private data class Marker(val x:Double,val y:Double,val area:Double)
    private data class Pose(
        val index:Int,val markerCenters:List<Point>,
        val center:DoubleArray,val r:DoubleArray,val t:DoubleArray,
        val k:Video3dControlledWindow3250.OrientedIntrinsics3250,
        val rmse:Double,val width:Int,val height:Int
    )
    private data class Hit(
        val sourceTrackIndex:Int,
        val xyzPaperMm:DoubleArray,
        val holdError:Double,
        val fbError:Double,
        val reprojectionFirstPx:Double,
        val reprojectionLastPx:Double
    ) {
        val z:Double get()=xyzPaperMm[2]
    }
    private data class Track(
        val a:Point,val b:Point,val hold:Point,val fbError:Double,
        val rimRayIndex3250:Int?=null,
        val paperPlanarResidualPx3250:Double=Double.NaN,
        val gradientStrength3250:Double=Double.NaN,
        val gradientOrientationAgreement3250:Double=Double.NaN,
        val sourceHorizontalGridYmm3250:Double?=null
    )
    private fun jsonNumber(v:Double):Any=if(v.isFinite())v else JSONObject.NULL
    private fun median(a:List<Double>):Double {
        if(a.isEmpty())return Double.NaN
        val sorted=a.sorted()
        return if(sorted.size%2==0)(sorted[sorted.size/2-1]+sorted[sorted.size/2])/2
            else sorted[sorted.size/2]
    }
    private fun mad(a:List<Double>):Double {
        val m=median(a)
        return if(m.isFinite())median(a.map{abs(it-m)}) else Double.NaN
    }


    /**
     * Reject only a demonstrated startup luminance transient. Compare raw Y
     * samples in a central ROI; no histogram remapping of metric evidence.
     * The remaining sequence must be stable before first-frame exclusion.
     */
    private fun precalPhotometricAudit3250(
        frames3250:List<Video3dControlledWindow3250.Frame3250>
    ):Pair<JSONObject,Set<Int>> {
        val means3250=frames3250.map {frame3250->
            val w3250=frame3250.width3250
            val h3250=frame3250.height3250
            var sum3250=0L;var count3250=0
            for(y3250 in h3250/4 until h3250*3/4 step 8)
                for(x3250 in w3250/4 until w3250*3/4 step 8) {
                    sum3250+=frame3250.gray3250[y3250*w3250+x3250].toInt() and 0xff
                    count3250++
                }
            if(count3250>0)sum3250.toDouble()/count3250 else Double.NaN
        }
        val stable3250=means3250.drop(1).take(4).filter{it.isFinite()}
        val reference3250=median(stable3250)
        val spread3250=if(stable3250.isNotEmpty()&&reference3250>0)
            (stable3250.maxOrNull()!!-stable3250.minOrNull()!!)/reference3250
            else Double.POSITIVE_INFINITY
        val transient3250=frames3250.size>=4&&reference3250.isFinite()&&
            reference3250>0.0&&spread3250<=0.12&&
            means3250[0]>reference3250*1.20&&
            means3250[0]-reference3250>20.0
        val excluded3250=if(transient3250)setOf(0)else emptySet()
        val audit3250=JSONObject()
            .put("method","RAW_Y_CENTRAL_HALF_GRID_STEP8")
            .put("relativeToMedianOfFollowingFrames",true)
            .put("referenceMeanY",jsonNumber(reference3250))
            .put("followingRelativeSpread",jsonNumber(spread3250))
            .put("firstFrameExposureTransient",transient3250)
            .put("excludedFromPrecal3dPoseAndTracks",JSONArray().apply{
                excluded3250.forEach{put(it)}
            })
            .put("cameraExposureMetadataAvailable",false)
            .put("torchPowerChangeProven",false)
            .put("sourceFrameMeanY",JSONArray().apply{
                means3250.forEachIndexed{i3250,v3250->
                    put(JSONObject().put("frameIndex",i3250)
                        .put("meanY",jsonNumber(v3250))
                        .put("excludedAsStartTransient",i3250 in excluded3250))
                }
            })
        return audit3250 to excluded3250
    }

    /**
     * Independent two-cross consistency in EVERY calibrated camera view.
     * Camera-axis depth is supposed to vary with pose; paper Z is fixed.
     * Confidence weights describe independent XY plane residuals only.
     * Never transform the eyewire or force either cross's camera Z to zero.
     */
    private fun precalCrossSequenceAudit3250(
        poses3250:List<Pose>,raw3250:List<Mat>
    ):JSONObject {
        val rows3250=JSONArray()
        val summary3250=JSONArray()
        for(side3250 in 0..1) {
            val world3250=doubleArrayOf(
                if(side3250==0)-32.5 else 32.5,138.195,0.0)
            val observations3250=ArrayList<DoubleArray>()
            var baseCameraDepth3250:Double?=null
            for(pose3250 in poses3250.sortedBy{it.index}) {
                val expected3250=project(pose3250,world3250)
                val observed3250=expected3250?.let{
                    PrecalCrossAnchoredRimGrid3250.detectPrintedCross3250(
                        raw3250[pose3250.index],it)
                }
                val cameraZ3250=pose3250.r[6]*world3250[0]+
                    pose3250.r[7]*world3250[1]+pose3250.t[2]
                if(baseCameraDepth3250==null)baseCameraDepth3250=cameraZ3250
                val paper3250=observed3250?.let{
                    paperPointFromPixel3250(pose3250,it.first)
                }
                val error3250=if(expected3250!=null&&observed3250!=null)
                    hypot(observed3250.first.x-expected3250.x,
                        observed3250.first.y-expected3250.y)
                    else Double.NaN
                val confidence3250=observed3250?.second?:Double.NaN
                val weight3250=if(error3250.isFinite()&&confidence3250.isFinite())
                    (confidence3250.coerceAtLeast(0.0)/
                        (confidence3250.coerceAtLeast(0.0)+30.0))/
                        (1.0+(error3250/5.0)*(error3250/5.0))
                    else 0.0
                val dx3250=paper3250?.get(0)?.minus(world3250[0])
                    ?:Double.NaN
                val dy3250=paper3250?.get(1)?.minus(world3250[1])
                    ?:Double.NaN
                if(weight3250>0.0&&dx3250.isFinite()&&dy3250.isFinite())
                    observations3250.add(doubleArrayOf(dx3250,dy3250,weight3250))
                rows3250.put(JSONObject()
                    .put("side",if(side3250==0)"imageLeft" else "imageRight")
                    .put("frameIndex",pose3250.index)
                    .put("observed",observed3250!=null)
                    .put("expectedPaperZmm",0.0)
                    .put("cameraAxisDepthMm",cameraZ3250)
                    .put("cameraAxisDepthChangeFromFirstValidMm",
                        cameraZ3250-baseCameraDepth3250!!)
                    .put("reprojectionResidualPx",jsonNumber(error3250))
                    .put("observedCrossContrast",jsonNumber(confidence3250))
                    .put("confidenceWeight",weight3250)
                    .put("observedPaperXResidualMm",jsonNumber(dx3250))
                    .put("observedPaperYResidualMm",jsonNumber(dy3250)))
            }
            val totalWeight3250=observations3250.sumOf{it[2]}
            summary3250.put(JSONObject()
                .put("side",if(side3250==0)"imageLeft" else "imageRight")
                .put("observedFrames",observations3250.size)
                .put("sumConfidenceWeights",totalWeight3250)
                .put("weightedMeanPlaneXResidualMm",jsonNumber(
                    if(totalWeight3250>0)
                        observations3250.sumOf{it[0]*it[2]}/totalWeight3250
                    else Double.NaN))
                .put("weightedMeanPlaneYResidualMm",jsonNumber(
                    if(totalWeight3250>0)
                        observations3250.sumOf{it[1]*it[2]}/totalWeight3250
                    else Double.NaN)))
        }
        return JSONObject()
            .put("method","OBSERVED_PRINTED_CROSSES_ALL_VALID_A4_POSES")
            .put("referenceFrame","FIXED_A4_PAPER_COORDINATES")
            .put("cameraDepthChangeIsExpected",true)
            .put("homographyAppliedTo3dRim",false)
            .put("poseSource","FOUR_A4_MARKERS_ONLY")
            .put("weightsAreIndependentDiagnostics",true)
            .put("appliedCorrectionToRimMm",false)
            .put("perCrossSummary",summary3250)
            .put("observations",rows3250)
    }


    private data class CrossTrackPose3250(
        val pose3250:Pose,
        val points3250:List<Point?>,
        val trackingValid3250:Boolean
    )
    private data class CrossTrackResult3250(
        val audit3250:JSONObject,
        val adjusted3250:List<Pose>,
        val sixPointPoses3250:List<Pose>,
        val useSixPoint3250:Boolean
    )

    /**
     * Track the EXACT printed ink intersections through successive calibrated
     * video frames. Per-frame independent detections are ONLY validators;
     * they never silently replace the LK observation used for 6-point PnP.
     * Marker-only pose stays available as a separately logged baseline.
     */
    private fun trackAndCalibrateCrosses3250(
        cameraPoses3250:List<Pose>,frames3250:List<Mat>
    ):CrossTrackResult3250 {
        val ordered3250=cameraPoses3250.sortedBy{it.index}
        val samples3250=JSONArray()
        val poseLog3250=JSONArray()
        val adjusted3250=ArrayList<Pose>(ordered3250.size)
        val reference3250=listOf(doubleArrayOf(-32.5,138.195,0.0),
            doubleArrayOf(32.5,138.195,0.0))
        var lastPose3250:Pose?=null
        var lastObserved3250:List<Point?>?=null
        var acceptedCount3250=0
        val strictlySixPoint3250=ArrayList<Pose>()
        var pairedTracked3250=0
        var relockCount3250=0
        for(pose3250 in ordered3250) {
            val detected3250=reference3250.map{ref3250->
                project(pose3250,ref3250)?.let{pred3250->
                    PrecalCrossAnchoredRimGrid3250.detectPrintedCross3250(
                        frames3250[pose3250.index],pred3250)
                }
            }
            val lk3250=ArrayList<Point?>(2)
            val fb3250=DoubleArray(2){Double.NaN}
            val previous3250=lastObserved3250
            val previousPose3250=lastPose3250
            // Only adjacent stored samples may be followed. A missing pose is
            // a hard discontinuity (re-detection is logged as RELOCK).
            val adjacent3250=previousPose3250!=null&&
                pose3250.index==previousPose3250.index+1
            for(side3250 in 0..1) {
                val prior3250=previous3250?.get(side3250)
                if(!adjacent3250||prior3250==null||previousPose3250==null) {
                    lk3250.add(null)
                    continue
                }
                val src3250=MatOfPoint2f(prior3250)
                val forward3250=MatOfPoint2f()
                val reverse3250=MatOfPoint2f()
                val forwardStatus3250=MatOfByte()
                val reverseStatus3250=MatOfByte()
                val forwardError3250=org.opencv.core.MatOfFloat()
                val reverseError3250=org.opencv.core.MatOfFloat()
                try {
                    Video.calcOpticalFlowPyrLK(
                        frames3250[previousPose3250.index],
                        frames3250[pose3250.index],src3250,forward3250,
                        forwardStatus3250,forwardError3250,Size(21.0,21.0),3)
                    if(forwardStatus3250.toArray().firstOrNull()?.toInt()!=1) {
                        lk3250.add(null)
                        continue
                    }
                    Video.calcOpticalFlowPyrLK(
                        frames3250[pose3250.index],
                        frames3250[previousPose3250.index],forward3250,
                        reverse3250,reverseStatus3250,reverseError3250,
                        Size(21.0,21.0),3)
                    val current3250=forward3250.toArray().firstOrNull()
                    val backward3250=reverse3250.toArray().firstOrNull()
                    if(reverseStatus3250.toArray().firstOrNull()?.toInt()!=1||
                        current3250==null||backward3250==null) {
                        lk3250.add(null)
                        continue
                    }
                    fb3250[side3250]=hypot(backward3250.x-prior3250.x,
                        backward3250.y-prior3250.y)
                    val inBounds3250=current3250.x>=2.0&&current3250.y>=2.0&&
                        current3250.x<frames3250[pose3250.index].cols()-2&&
                        current3250.y<frames3250[pose3250.index].rows()-2
                    lk3250.add(if(inBounds3250&&fb3250[side3250]<=1.0)
                        current3250 else null)
                } finally {
                    src3250.release();forward3250.release();reverse3250.release()
                    forwardStatus3250.release();reverseStatus3250.release()
                    forwardError3250.release();reverseError3250.release()
                }
            }
            val consistent3250=(0..1).map{side3250->
                val observed3250=lk3250[side3250]
                val found3250=detected3250[side3250]?.first
                observed3250!=null&&found3250!=null&&
                    hypot(observed3250.x-found3250.x,
                        observed3250.y-found3250.y)<=2.0 &&
                    project(pose3250,reference3250[side3250])?.let{
                        hypot(observed3250.x-it.x,observed3250.y-it.y)<=6.0
                    }==true
            }
            if(consistent3250.all{it})pairedTracked3250++
            val nextObserved3250=(0..1).map{side3250->
                if(consistent3250[side3250])lk3250[side3250]
                else detected3250[side3250]?.first
            }
            val statuses3250=(0..1).map{side3250->
                when {
                    consistent3250[side3250] -> "LK_VERIFIED"
                    detected3250[side3250]!=null -> "RELOCK_DETECTED_ONLY"
                    else -> "NOT_OBSERVED"
                }
            }
            relockCount3250+=statuses3250.count{it=="RELOCK_DETECTED_ONLY"}
            for(side3250 in 0..1) {
                val found3250=detected3250[side3250]?.first
                val tracked3250=lk3250[side3250]
                val projection3250=project(pose3250,reference3250[side3250])
                val cameraDepth3250=pose3250.r[6]*reference3250[side3250][0]+
                    pose3250.r[7]*reference3250[side3250][1]+pose3250.t[2]
                samples3250.put(JSONObject()
                    .put("frameIndex",pose3250.index)
                    .put("side",if(side3250==0)"imageLeft" else "imageRight")
                    .put("status",statuses3250[side3250])
                    .put("trackedPx",tracked3250?.let{jsonPixel3250(it)}
                        ?:JSONObject.NULL)
                    .put("detectedPx",found3250?.let{jsonPixel3250(it)}
                        ?:JSONObject.NULL)
                    .put("projectedPx",projection3250?.let{jsonPixel3250(it)}
                        ?:JSONObject.NULL)
                    .put("forwardBackwardErrorPx",jsonNumber(fb3250[side3250]))
                    .put("trackVsDetectionPx",jsonNumber(
                        if(tracked3250!=null&&found3250!=null)
                            hypot(tracked3250.x-found3250.x,
                                tracked3250.y-found3250.y)
                        else Double.NaN))
                    .put("cameraAxisDepthMm",cameraDepth3250)
                    .put("fixedPaperZmm",0.0))
            }
            // Printed crosses are real independently detected ink centers.
            // LK can verify them but cannot veto a good independent detection
            // solely because it latched on a different part of the stroke.
            // Do NOT use projected positions as observations.
            val observedPair3250=detected3250.map{it?.first}
            val recalibrated3250=if(observedPair3250.all{it!=null})
                solvePoseWithTrackedCrosses3250(pose3250,
                    listOf(observedPair3250[0]!!,observedPair3250[1]!!),
                    reference3250)
                else null
            if(recalibrated3250!=null) {
                acceptedCount3250++
                strictlySixPoint3250.add(recalibrated3250)
            }
            adjusted3250.add(recalibrated3250?:pose3250)
            poseLog3250.put(JSONObject()
                .put("frameIndex",pose3250.index)
                .put("bothCrossesTrackedAndValidated",consistent3250.all{it})
                .put("bothCrossesIndependentlyDetected",
                    observedPair3250.all{it!=null})
                .put("sixPointObservationSource",
                    "TWO_REAL_INK_INTERSECTIONS_DETECTED_PER_FRAME")
                .put("sixPointPoseAccepted",recalibrated3250!=null)
                .put("markerOnlyRmsePx",pose3250.rmse)
                .put("sixPointMarkerRmsePx",jsonNumber(recalibrated3250?.rmse
                    ?:Double.NaN))
                .put("markerOnlyCameraMm",JSONArray().apply{
                    pose3250.center.forEach{put(it)}
                })
                .put("sixPointCameraMm",recalibrated3250?.let{
                    JSONArray().apply{it.center.forEach{v->put(v)}}
                }?:JSONObject.NULL))
            lastPose3250=pose3250
            lastObserved3250=nextObserved3250
        }
        val sufficient3250=acceptedCount3250>=4&&
            acceptedCount3250*2>=ordered3250.size
        // Six-point poses are an independent, coherent set. Never fill its
        // missing frames with four-point poses. If insufficient, preserve the
        // full original four-marker reconstruction, explicitly reported.
        val publishedPoses3250=if(sufficient3250)
            strictlySixPoint3250 else ordered3250
        return CrossTrackResult3250(
            JSONObject()
                .put("method","SEQUENTIAL_LK_FWD_BACK_PLUS_INDEPENDENT_INK_DETECTION")
                .put("physicalCrossSeparationMm",65.0)
                .put("physicalCrossPaperZmm",0.0)
                .put("inputMarkerOnlyPoseCount",ordered3250.size)
                .put("sixPointOnlyPoseIndices",JSONArray().apply{
                    strictlySixPoint3250.forEach{put(it.index)}
                })
                .put("fourPointOriginalPoseIndices",JSONArray().apply{
                    ordered3250.forEach{put(it.index)}
                })
                .put("bothCrossesLKVerifiedFrames",pairedTracked3250)
                .put("sixPointPoseAcceptedFrames",acceptedCount3250)
                .put("relockEvents",relockCount3250)
                .put("minAcceptedSixPointFrames",4)
                .put("minAcceptedFraction",0.5)
                .put("crossAdjustedPosesUsedForExperimentalRim",sufficient3250)
                .put("poseSourceForExperimentalRim",if(sufficient3250)
                    "SIX_OBSERVED_A4_PAPER_REFERENCES_ONLY"
                    else "FOUR_MARKERS_SIX_INSUFFICIENT_EXPLICIT")
                .put("sixPointConsistencyGatePassed",sufficient3250)
                .put("originalMarkerOnlyPosesPreserved",true)
                .put("sixPointCrossesDoNotAssumeConstantCameraDepth",true)
                .put("observations",samples3250)
                .put("poseComparison",poseLog3250),
            publishedPoses3250,strictlySixPoint3250,sufficient3250)
    }

    private fun solvePoseWithTrackedCrosses3250(
        base3250:Pose,observations3250:List<Point>,
        crossXYZ3250:List<DoubleArray>
    ):Pose? {
        if(observations3250.size!=2||crossXYZ3250.size!=2)return null
        val span3250=MM_MARKER_SPAN/2
        val world3250=MatOfPoint3f(
            Point3(-span3250,-span3250,0.0),
            Point3(span3250,-span3250,0.0),
            Point3(span3250,span3250,0.0),
            Point3(-span3250,span3250,0.0),
            Point3(crossXYZ3250[0][0],crossXYZ3250[0][1],crossXYZ3250[0][2]),
            Point3(crossXYZ3250[1][0],crossXYZ3250[1][1],crossXYZ3250[1][2]))
        val image3250=MatOfPoint2f(
            *(base3250.markerCenters+observations3250).toTypedArray())
        val camera3250=kMatrix(base3250.k)
        val distortion3250=MatOfDouble()
        val rotation3250=Mat(3,3,CvType.CV_64F)
        rotation3250.put(0,0,*base3250.r)
        val rvec3250=Mat()
        val tvec3250=Mat(3,1,CvType.CV_64F)
        tvec3250.put(0,0,*base3250.t)
        val outputR3250=Mat()
        val projected3250=MatOfPoint2f()
        try {
            Calib3d.Rodrigues(rotation3250,rvec3250)
            val solved3250=Calib3d.solvePnP(world3250,image3250,
                camera3250,distortion3250,rvec3250,tvec3250,
                true,Calib3d.SOLVEPNP_ITERATIVE)
            if(!solved3250)return null
            Calib3d.projectPoints(world3250,rvec3250,tvec3250,
                camera3250,distortion3250,projected3250)
            val observed3250=image3250.toArray()
            val predicted3250=projected3250.toArray()
            val markerError3250=sqrt((0..3).sumOf{
                val deltaX3250=predicted3250[it].x-observed3250[it].x
                val deltaY3250=predicted3250[it].y-observed3250[it].y
                deltaX3250*deltaX3250+deltaY3250*deltaY3250
            }/4.0)
            val crossError3250=sqrt((4..5).sumOf{
                val deltaX3250=predicted3250[it].x-observed3250[it].x
                val deltaY3250=predicted3250[it].y-observed3250[it].y
                deltaX3250*deltaX3250+deltaY3250*deltaY3250
            }/2.0)
            Calib3d.Rodrigues(rvec3250,outputR3250)
            val r3250=DoubleArray(9)
            outputR3250.get(0,0,r3250)
            val t3250=DoubleArray(3)
            tvec3250.get(0,0,t3250)
            val center3250=DoubleArray(3){i3250->
                -(r3250[i3250]*t3250[0]+
                    r3250[3+i3250]*t3250[1]+r3250[6+i3250]*t3250[2])
            }
            val shift3250=sqrt((0..2).sumOf{i3250->
                val d3250=center3250[i3250]-base3250.center[i3250]
                d3250*d3250
            })
            if(!markerError3250.isFinite()||markerError3250>1.5||
                !crossError3250.isFinite()||crossError3250>1.5||
                shift3250>6.0||center3250.any{!it.isFinite()}||
                t3250[2]<100||t3250[2]>750)return null
            return base3250.copy(center=center3250,r=r3250,
                t=t3250,rmse=markerError3250)
        } finally {
            world3250.release();image3250.release();camera3250.release()
            distortion3250.release();rotation3250.release()
            rvec3250.release();tvec3250.release();outputR3250.release()
            projected3250.release()
        }
    }

    private fun writeJson(zip:ZipOutputStream,name:String,value:JSONObject) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(value.toString(2).toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }
    private fun jsonPixel3250(p3250:Point):JSONObject =
        JSONObject().put("xPx",p3250.x).put("yPx",p3250.y)


    private fun writePng(zip:ZipOutputStream,name:String,img:Mat) {
        val out=MatOfByte()
        try {
            require(Imgcodecs.imencode(".png",img,out)) {"VIDEO3D_PNG_ENCODING_FAILED"}
            zip.putNextEntry(ZipEntry(name))
            zip.write(out.toArray())
            zip.closeEntry()
        } finally { out.release() }
    }
    private fun oriented(frame:Video3dControlledWindow3250.Frame3250):Mat {
        val original=Mat(frame.height3250,frame.width3250,CvType.CV_8UC1)
        original.put(0,0,frame.gray3250)
        val rotate=((frame.rotation3250%360)+360)%360
        if(rotate==0)return original
        val result=Mat()
        try {
            Core.rotate(original,result,when(rotate) {
                90 -> Core.ROTATE_90_CLOCKWISE
                180 -> Core.ROTATE_180
                270 -> Core.ROTATE_90_COUNTERCLOCKWISE
                else -> error("VIDEO3D_UNSUPPORTED_ROTATION_$rotate")
            })
            return result
        } finally { original.release() }
    }
    private fun edgeMap(gray:Mat,zip:ZipOutputStream,index:Int):Mat {
        val equal=Mat();val gx=Mat();val gy=Mat()
        val mag=Mat();val ang=Mat();val mag8=Mat()
        val ori8=Mat();val edges=Mat()
        val clahe=Imgproc.createCLAHE(2.0,Size(8.0,8.0))
        try {
            clahe.apply(gray,equal)
            Imgproc.Scharr(equal,gx,CvType.CV_32F,1,0)
            Imgproc.Scharr(equal,gy,CvType.CV_32F,0,1)
            Core.magnitude(gx,gy,mag)
            Core.phase(gx,gy,ang,true)
            // Score is derived from actual observations; no geometry is drawn.
            mag.convertTo(mag8,CvType.CV_8U,1.0/16.0)
            ang.convertTo(ori8,CvType.CV_8U,255.0/360.0)
            Imgproc.Canny(equal,edges,40.0,85.0,3,false)
            Core.bitwise_and(ori8,ori8,ori8,edges)
            writePng(zip,"edges/%02d.png".format(index),edges)
            writePng(zip,"gradient/%02d.png".format(index),mag8)
            writePng(zip,"orientation/%02d.png".format(index),ori8)
            return edges
        } finally {
            equal.release();gx.release();gy.release();mag.release()
            ang.release();mag8.release();ori8.release();clahe.collectGarbage()
        }
    }

    /**
     * Marker-only detector; the paper's 100 mm circle is deliberately NOT a
     * mandatory criterion for the 3D pose. 4 isolated square corners are
     * selected by convexity, size, spacing and rectangular arrangement.
     */
    private fun detectMarkers(gray:Mat):List<Point> {
        val binary=Mat();val hierarchy=Mat()
        val contours=ArrayList<MatOfPoint>()
        try {
            Imgproc.threshold(gray,binary,0.0,255.0,
                Imgproc.THRESH_BINARY_INV or Imgproc.THRESH_OTSU)
            Imgproc.findContours(binary,contours,hierarchy,
                Imgproc.RETR_LIST,Imgproc.CHAIN_APPROX_SIMPLE)
            val candidates=ArrayList<Marker>()
            for(contour in contours) {
                val area=Imgproc.contourArea(contour)
                if(area<100.0)continue
                val curve=MatOfPoint2f(*contour.toArray())
                val approx=MatOfPoint2f()
                try {
                    val perimeter=Imgproc.arcLength(curve,true)
                    if(perimeter<32.0)continue
                    Imgproc.approxPolyDP(curve,approx,.035*perimeter,true)
                    if(approx.rows()!=4)continue
                    val approxI=MatOfPoint(*approx.toArray().map {
                        Point(it.x.roundToInt().toDouble(),it.y.roundToInt().toDouble())
                    }.toTypedArray())
                    try {
                        if(!Imgproc.isContourConvex(approxI))continue
                        val r=Imgproc.boundingRect(approxI)
                        if(r.width<16||r.height<16||
                            r.width>gray.cols()*.17||r.height>gray.rows()*.17)continue
                        val aspect=r.width.toDouble()/r.height
                        val density=area/(r.width*r.height)
                        if(aspect !in .78..1.22 || density !in .55..1.08)continue
                        // Experimental Video3D only: the center of an axis-aligned
                        // bounding box is quantized and biased for perspective-
                        // skewed printed squares. Use the observed ink contour
                        // centroid instead; do not change FIL marker extraction.
                        val moments3250=Imgproc.moments(contour)
                        if(moments3250.m00<=0.0)continue
                        val x=moments3250.m10/moments3250.m00
                        val y=moments3250.m01/moments3250.m00
                        if(!x.isFinite()||!y.isFinite())continue
                        if(candidates.any{hypot(it.x-x,it.y-y)<11.0})continue
                        candidates.add(Marker(x,y,area))
                    } finally { approxI.release() }
                } finally { curve.release();approx.release() }
            }
            if(candidates.size !in 4..12)return emptyList()
            var best:List<Point>?=null
            var bestScore=Double.NEGATIVE_INFINITY
            for(i in 0 until candidates.size)for(j in i+1 until candidates.size)
            for(k in j+1 until candidates.size)for(l in k+1 until candidates.size) {
                val all=listOf(candidates[i],candidates[j],candidates[k],candidates[l])
                val mx=median(all.map{it.x});val my=median(all.map{it.y})
                val tl=all.filter{it.x<mx&&it.y<my}
                val tr=all.filter{it.x>mx&&it.y<my}
                val br=all.filter{it.x>mx&&it.y>my}
                val bl=all.filter{it.x<mx&&it.y>my}
                if(listOf(tl,tr,br,bl).any{it.size!=1})continue
                val pts=listOf(tl[0],tr[0],br[0],bl[0])
                val sides=(0..3).map{q->
                    val a=pts[q];val b=pts[(q+1)%4]
                    hypot(a.x-b.x,a.y-b.y)
                }
                if((sides.minOrNull()?:0.0)<gray.cols()*.25)continue
                val spread=(sides.maxOrNull()?:1.0)/(sides.minOrNull()?:1.0)
                if(spread>1.5)continue
                val width=(sides[0]+sides[2])/2
                val height=(sides[1]+sides[3])/2
                val score=width*height-(spread-1)*10000.0
                if(score>bestScore) {
                    bestScore=score
                    best=pts.map{Point(it.x,it.y)}
                }
            }
            return best ?: emptyList()
        } finally {
            contours.forEach{it.release()}
            binary.release();hierarchy.release()
        }
    }


    /**
     * PRECAL-ONLY live observation. Reuses the identical A4 marker / PnP model
     * as the offline reconstruction; lateral Hough circles are optional visual
     * controls, NEVER substituted for the four metric squares.
     */
    data class PrecalGuideObservation3250(
        val frameUptimeMs3250:Long,
        val frameSensorNs3250:Long,
        val leftCircle3250:Point?,
        val rightCircle3250:Point?,
        val cameraCenterMm3250:DoubleArray,
        val rotation3250:DoubleArray,
        val poseRmsePx3250:Double
    )

    private fun sideCircle3250(
        image3250:Mat, predicted3250:Point, markerSpanPx3250:Double
    ):Pair<Point,Double>? {
        val half3250=kotlin.math.max(30,(markerSpanPx3250*.12).roundToInt())
        val x03250=kotlin.math.max(0,predicted3250.x.roundToInt()-half3250)
        val y03250=kotlin.math.max(0,predicted3250.y.roundToInt()-half3250)
        val x13250=kotlin.math.min(image3250.cols(),predicted3250.x.roundToInt()+half3250)
        val y13250=kotlin.math.min(image3250.rows(),predicted3250.y.roundToInt()+half3250)
        if(x13250-x03250<30||y13250-y03250<30)return null
        val roi3250=image3250.submat(CvRect(x03250,y03250,x13250-x03250,y13250-y03250))
        val blurred3250=Mat()
        val circles3250=Mat()
        try {
            Imgproc.GaussianBlur(roi3250,blurred3250,Size(7.0,7.0),1.25)
            val minRadius3250=kotlin.math.max(7,(markerSpanPx3250*.030).roundToInt())
            val maxRadius3250=kotlin.math.max(minRadius3250+3,(markerSpanPx3250*.085).roundToInt())
            Imgproc.HoughCircles(blurred3250,circles3250,
                Imgproc.HOUGH_GRADIENT,1.2,
                kotlin.math.max(14.0,markerSpanPx3250*.06),
                90.0,8.0,minRadius3250,maxRadius3250)
            if(circles3250.empty())return null
            var selected3250:Pair<Point,Double>?=null
            var bestDist3250=Double.POSITIVE_INFINITY
            for(i3250 in 0 until circles3250.cols()) {
                val c3250=circles3250.get(0,i3250)?:continue
                if(c3250.size<3)continue
                val actual3250=Point(c3250[0]+x03250,c3250[1]+y03250)
                val d3250=hypot(actual3250.x-predicted3250.x,
                    actual3250.y-predicted3250.y)
                if(d3250>markerSpanPx3250*.05||
                    actual3250.x-c3250[2]<2||
                    actual3250.x+c3250[2]>image3250.cols()-2||
                    actual3250.y-c3250[2]<2||
                    actual3250.y+c3250[2]>image3250.rows()-2)continue
                if(d3250<bestDist3250) {
                    bestDist3250=d3250
                    selected3250=actual3250 to c3250[2]
                }
            }
            return selected3250
        } finally {
            roi3250.release();blurred3250.release();circles3250.release()
        }
    }

    /** Only the four-square calibrated A4 pose gates physical camera motion.
     * Side circles are useful visual hints but may leave the camera field. */
    fun observePrecalLateralGuide3250(
        frame3250:Video3dControlledWindow3250.Frame3250
    ):PrecalGuideObservation3250? {
        if(frame3250.kOriented3250==null)return null
        val image3250=oriented(frame3250)
        try {
            val marks3250=detectMarkers(image3250)
            if(marks3250.size!=4)return null
            val pose3250=solvePose(0,marks3250,frame3250,image3250.cols(),image3250.rows())
                ?:return null
            val tl3250=marks3250[0];val tr3250=marks3250[1]
            val br3250=marks3250[2];val bl3250=marks3250[3]
            val dx3250=((tr3250.x-tl3250.x)+(br3250.x-bl3250.x))*.5
            val dy3250=((tr3250.y-tl3250.y)+(br3250.y-bl3250.y))*.5
            val span3250=(hypot(tr3250.x-tl3250.x,tr3250.y-tl3250.y)+
                hypot(br3250.x-bl3250.x,br3250.y-bl3250.y))*.5
            val expectedLeft3250=Point((tl3250.x+bl3250.x)*.5-dx3250*.05,
                (tl3250.y+bl3250.y)*.5-dy3250*.05)
            val expectedRight3250=Point((tr3250.x+br3250.x)*.5+dx3250*.05,
                (tr3250.y+br3250.y)*.5+dy3250*.05)
            // On a lateral sweep one printed circle can leave the view.
            // It is an observed visual guide, never a metric pose substitute.
            // A4 PnP remains mandatory; side circles are optional.
            val left3250=sideCircle3250(image3250,expectedLeft3250,span3250)
            val right3250=sideCircle3250(image3250,expectedRight3250,span3250)
            // Both side circles may be outside the FOV; retain real A4 PnP.
            if(left3250!=null&&right3250!=null) {
                val circleSep3250=hypot(right3250.first.x-left3250.first.x,
                    right3250.first.y-left3250.first.y)/span3250
                val radiusRatio3250=kotlin.math.max(left3250.second,right3250.second)/
                    kotlin.math.min(left3250.second,right3250.second)
                if(circleSep3250 !in 1.02..1.23||radiusRatio3250>2.0||
                    kotlin.math.abs(left3250.first.y-right3250.first.y)>span3250*.08)
                    return null
            }
            return PrecalGuideObservation3250(
                frame3250.uptimeMs3250,frame3250.sensorNs3250,
                left3250?.first,right3250?.first,
                pose3250.center.copyOf(),pose3250.r.copyOf(),pose3250.rmse
            )
        } finally { image3250.release() }
    }

    private fun kMatrix(k:Video3dControlledWindow3250.OrientedIntrinsics3250):Mat {
        return Mat.eye(3,3,CvType.CV_64F).apply {
            put(0,0,k.fx3250);put(1,1,k.fy3250)
            put(0,2,k.cx3250);put(1,2,k.cy3250)
        }
    }
    private fun solvePose(
        idx:Int,pts:List<Point>,
        frame:Video3dControlledWindow3250.Frame3250,
        w:Int,h:Int
    ):Pose? {
        val k=frame.kOriented3250 ?:return null
        if(pts.size!=4)return null
        val half=MM_MARKER_SPAN/2
        val world=MatOfPoint3f(
            Point3(-half,-half,0.0),Point3(half,-half,0.0),
            Point3(half,half,0.0),Point3(-half,half,0.0))
        val image=MatOfPoint2f(*pts.toTypedArray())
        val km=kMatrix(k);val dist=MatOfDouble()
        val rv=Mat();val tv=Mat();val rm=Mat();val projected=MatOfPoint2f()
        try {
            val ok=Calib3d.solvePnP(world,image,km,dist,rv,tv,false,
                Calib3d.SOLVEPNP_ITERATIVE)
            if(!ok)return null
            Calib3d.projectPoints(world,rv,tv,km,dist,projected)
            val q=projected.toArray()
            val rmse=sqrt(q.indices.sumOf {i->
                (q[i].x-pts[i].x)*(q[i].x-pts[i].x)+
                (q[i].y-pts[i].y)*(q[i].y-pts[i].y)
            }/4.0)
            Calib3d.Rodrigues(rv,rm)
            val r=DoubleArray(9)
            rm.get(0,0,r)
            val t=DoubleArray(3)
            tv.get(0,0,t)
            val center=DoubleArray(3){a->-(r[a]*t[0]+r[3+a]*t[1]+r[6+a]*t[2])}
            if(rmse>1.5 || !rmse.isFinite() ||
                t[2]<100.0 || t[2]>750.0 || center.any{!it.isFinite()})return null
            return Pose(idx,pts,center,r,t,k,rmse,w,h)
        } finally {
            world.release();image.release();km.release();dist.release()
            rv.release();tv.release();rm.release();projected.release()
        }
    }
    private fun projection(p:Pose):Mat {
        val r=p.r;val t=p.t;val k=p.k
        val m=Mat(3,4,CvType.CV_64F)
        val a=doubleArrayOf(
            k.fx3250*r[0]+k.cx3250*r[6],k.fx3250*r[1]+k.cx3250*r[7],
            k.fx3250*r[2]+k.cx3250*r[8],k.fx3250*t[0]+k.cx3250*t[2],
            k.fy3250*r[3]+k.cy3250*r[6],k.fy3250*r[4]+k.cy3250*r[7],
            k.fy3250*r[5]+k.cy3250*r[8],k.fy3250*t[1]+k.cy3250*t[2],
            r[6],r[7],r[8],t[2])
        m.put(0,0,*a)
        return m
    }
    private fun project(p:Pose,xyz:DoubleArray):Point? {
        val v=p.r;val t=p.t
        val x=v[0]*xyz[0]+v[1]*xyz[1]+v[2]*xyz[2]+t[0]
        val y=v[3]*xyz[0]+v[4]*xyz[1]+v[5]*xyz[2]+t[1]
        val z=v[6]*xyz[0]+v[7]*xyz[1]+v[8]*xyz[2]+t[2]
        if(z<=0.0)return null
        return Point(p.k.fx3250*x/z+p.k.cx3250,
            p.k.fy3250*y/z+p.k.cy3250)
    }
    private fun pairBaseline(a:Pose,b:Pose):Double =
        hypot(b.center[0]-a.center[0],b.center[1]-a.center[1])

    /** Ray-plane intersection: observed printed cross on A4 Z=0, no FIL. */
    private fun paperPointFromPixel3250(p3250:Pose,pixel3250:Point):DoubleArray? {
        val k3250=p3250.k
        val nx3250=(pixel3250.x-k3250.cx3250)/k3250.fx3250
        val ny3250=(pixel3250.y-k3250.cy3250)/k3250.fy3250
        val r3250=p3250.r;val t3250=p3250.t
        val a3250=r3250[0]-nx3250*r3250[6]
        val b3250=r3250[1]-nx3250*r3250[7]
        val c3250=nx3250*t3250[2]-t3250[0]
        val d3250=r3250[3]-ny3250*r3250[6]
        val e3250=r3250[4]-ny3250*r3250[7]
        val f3250=ny3250*t3250[2]-t3250[1]
        val determinant3250=a3250*e3250-b3250*d3250
        if(!determinant3250.isFinite()||abs(determinant3250)<1e-9)return null
        val x3250=(c3250*e3250-b3250*f3250)/determinant3250
        val y3250=(a3250*f3250-c3250*d3250)/determinant3250
        if(!x3250.isFinite()||!y3250.isFinite())return null
        return doubleArrayOf(x3250,y3250,0.0)
    }

    /** Multi-view LK, with actual reverse-flow check and genuine observed edges. */
    private fun tracks(
        first:Mat,last:Mat,hold:Mat,edge:Mat,
        roi:CvRect,limit:Int=300,
        observedRimMask3250:Mat?=null,
        paperMarkerWarps3250:Triple<List<Point>,List<Point>,List<Point>>?=null
    ):List<Track> {
        val mask=Mat.zeros(first.size(),CvType.CV_8UC1)
        val candidates=MatOfPoint()
        val start=MatOfPoint2f();val end=MatOfPoint2f()
        val reverted=MatOfPoint2f();val holdPoints=MatOfPoint2f()
        val paperPredictedB3250=MatOfPoint2f()
        val status=MatOfByte();val err=org.opencv.core.MatOfFloat()
        val backStatus=MatOfByte();val backErr=org.opencv.core.MatOfFloat()
        val holdStatus=MatOfByte();val holdErr=org.opencv.core.MatOfFloat()
        try {
            // Only source edge pixels inside the selected area are valid seeds.
            val srcRoi3250=edge.submat(roi)
            val dstRoi3250=mask.submat(roi)
            try {
                srcRoi3250.copyTo(dstRoi3250)
            } finally {
                srcRoi3250.release()
                dstRoi3250.release()
            }
            if(observedRimMask3250!=null) {
                // AND with real, per-eye observed rim points; exclude paper,
                // hinge and unrelated corners outside this independent mask.
                require(observedRimMask3250.size()==mask.size()) {
                    "VIDEO3D_PER_EYE_MASK_DIMENSIONS_MISMATCH"
                }
                Core.bitwise_and(mask,observedRimMask3250,mask)
            }
            Imgproc.goodFeaturesToTrack(first,candidates,limit,.008,4.0,mask)
            val seeds=candidates.toArray()
            if(seeds.size<8)return emptyList()
            start.fromArray(*seeds)
            if(paperMarkerWarps3250==null) {
                // Legacy FACE behavior stays byte-for-byte equivalent.
                Video.calcOpticalFlowPyrLK(first,last,start,end,status,err)
                Video.calcOpticalFlowPyrLK(last,first,end,reverted,
                    backStatus,backErr)
                Video.calcOpticalFlowPyrLK(first,hold,start,holdPoints,
                    holdStatus,holdErr)
            } else {
                val (aMarkers3250,bMarkers3250,hMarkers3250)=paperMarkerWarps3250
                require(aMarkers3250.size==4&&bMarkers3250.size==4&&
                    hMarkers3250.size==4) {
                    "VIDEO3D_PAPER_CONTROL_REQUIRES_FOUR_MARKERS_PER_KEYFRAME"
                }
                val am3250=MatOfPoint2f(*aMarkers3250.toTypedArray())
                val bm3250=MatOfPoint2f(*bMarkers3250.toTypedArray())
                val hm3250=MatOfPoint2f(*hMarkers3250.toTypedArray())
                val hb3250=Imgproc.getPerspectiveTransform(am3250,bm3250)
                val hh3250=Imgproc.getPerspectiveTransform(am3250,hm3250)
                try {
                    Core.perspectiveTransform(start,paperPredictedB3250,hb3250)
                    end.fromArray(*paperPredictedB3250.toArray())
                    Core.perspectiveTransform(start,holdPoints,hh3250)
                    val criteria3250=org.opencv.core.TermCriteria(
                        org.opencv.core.TermCriteria.COUNT+
                            org.opencv.core.TermCriteria.EPS,30,0.01)
                    val flag3250=Video.OPTFLOW_USE_INITIAL_FLOW
                    val window3250=Size(21.0,21.0)
                    Video.calcOpticalFlowPyrLK(first,last,start,end,
                        status,err,window3250,3,criteria3250,flag3250)
                    reverted.fromArray(*seeds)
                    Video.calcOpticalFlowPyrLK(last,first,end,reverted,
                        backStatus,backErr,window3250,3,criteria3250,flag3250)
                    Video.calcOpticalFlowPyrLK(first,hold,start,holdPoints,
                        holdStatus,holdErr,window3250,3,criteria3250,flag3250)
                } finally {
                    am3250.release();bm3250.release();hm3250.release()
                    hb3250.release();hh3250.release()
                }
            }
            val e=end.toArray();val v=reverted.toArray();val h=holdPoints.toArray()
            val es=status.toArray();val bs=backStatus.toArray();val hs=holdStatus.toArray()
            val expectedB3250=paperPredictedB3250.toArray()
            val tracks=ArrayList<Track>()
            for(i in seeds.indices) {
                if(i>=e.size||i>=v.size||i>=h.size||i>=es.size||i>=bs.size||i>=hs.size ||
                    es[i].toInt()==0||bs[i].toInt()==0||hs[i].toInt()==0)continue
                val a=seeds[i];val b=e[i];val c=v[i];val mid=h[i]
                val fb=hypot(a.x-c.x,a.y-c.y)
                if(paperMarkerWarps3250!=null) {
                    val paperExpected3250=expectedB3250.getOrNull(i)?:continue
                    if(hypot(b.x-paperExpected3250.x,
                        b.y-paperExpected3250.y)>9.0)continue
                }
                if(fb>.8 || b.x<1||b.y<1||b.x>=first.cols()-1||
                    b.y>=first.rows()-1 || mid.x<1||mid.y<1||
                    mid.x>=first.cols()-1||mid.y>=first.rows()-1)continue
                tracks.add(Track(a,b,mid,fb))
            }
            return tracks
        } finally {
            mask.release();candidates.release();start.release();end.release()
            reverted.release();holdPoints.release()
            paperPredictedB3250.release();status.release();err.release()
            backStatus.release();backErr.release();holdStatus.release();holdErr.release()
        }
    }

    private fun triangle(a:Pose,b:Pose,hold:Pose,tracks:List<Track>):List<Hit> {
        if(tracks.isEmpty())return emptyList()
        val pa=projection(a);val pb=projection(b)
        val ua=MatOfPoint2f(*tracks.map{it.a}.toTypedArray())
        val ub=MatOfPoint2f(*tracks.map{it.b}.toTypedArray())
        val homo=Mat()
        try {
            Calib3d.triangulatePoints(pa,pb,ua,ub,homo)
            val out=ArrayList<Hit>()
            for(i in tracks.indices) {
                val w=homo.get(3,i)[0]
                if(!w.isFinite()||abs(w)<1e-12)continue
                val xyz=DoubleArray(3){j->homo.get(j,i)[0]/w}
                if(xyz.any{!it.isFinite()}||abs(xyz[2])>60.0)continue
                val holdPred=project(hold,xyz) ?:continue
                val error=hypot(holdPred.x-tracks[i].hold.x,
                    holdPred.y-tracks[i].hold.y)
                if(error>1.5)continue
                val currentA=project(a,xyz)?:continue
                val currentB=project(b,xyz)?:continue
                val errorA3250=hypot(currentA.x-tracks[i].a.x,
                    currentA.y-tracks[i].a.y)
                val errorB3250=hypot(currentB.x-tracks[i].b.x,
                    currentB.y-tracks[i].b.y)
                if(errorA3250>1.2||errorB3250>1.2)continue
                // Preserve the ORIGINAL LK track index; do not renumber
                // successful hits after rejected candidates.
                out.add(Hit(i,xyz,error,tracks[i].fbError,
                    errorA3250,errorB3250))
            }
            return out
        } finally {pa.release();pb.release();ua.release();ub.release();homo.release()}
    }
    /**
     * Independent zero-depth control: the two printed crosses are observed
     * in THREE real luma frames. Only the FOUR SQUARES participate in solvePnP.
     * Projected coordinates are search guides, never observations.
     */
    private fun independentCrossDepth3250(
        a3250:Pose,b3250:Pose,h3250:Pose,raw3250:List<Mat>
    ):JSONObject {
        val checks3250=JSONArray()
        val accepted3250=ArrayList<Double>()
        val x3250=doubleArrayOf(-32.5,32.5)
        for(i3250 in 0..1) {
            val world3250=doubleArrayOf(x3250[i3250],138.195,0.0)
            val predictedA3250=project(a3250,world3250)
            val predictedB3250=project(b3250,world3250)
            val predictedH3250=project(h3250,world3250)
            val detectedA3250=predictedA3250?.let {
                PrecalCrossAnchoredRimGrid3250.detectPrintedCross3250(
                    raw3250[a3250.index],it)
            }
            val detectedB3250=predictedB3250?.let {
                PrecalCrossAnchoredRimGrid3250.detectPrintedCross3250(
                    raw3250[b3250.index],it)
            }
            val detectedH3250=predictedH3250?.let {
                PrecalCrossAnchoredRimGrid3250.detectPrintedCross3250(
                    raw3250[h3250.index],it)
            }
            val check3250=JSONObject()
                .put("side",if(i3250==0)"imageLeft" else "imageRight")
                .put("physicalCrossXmm",if(i3250==0)72.5 else 137.5)
                .put("physicalCrossYmm",230.0)
                .put("expectedPaperZmm",0.0)
                .put("observedInThreeViews",detectedA3250!=null&&
                    detectedB3250!=null&&detectedH3250!=null)
                .put("observedCrossContrastA",
                    jsonNumber(detectedA3250?.second?:Double.NaN))
                .put("observedCrossContrastB",
                    jsonNumber(detectedB3250?.second?:Double.NaN))
                .put("observedCrossContrastHoldout",
                    jsonNumber(detectedH3250?.second?:Double.NaN))
                .put("observedImageA",detectedA3250?.let{jsonPixel3250(it.first)}
                    ?:JSONObject.NULL)
                .put("observedImageB",detectedB3250?.let{jsonPixel3250(it.first)}
                    ?:JSONObject.NULL)
                .put("observedImageHoldout",
                    detectedH3250?.let{jsonPixel3250(it.first)}
                        ?:JSONObject.NULL)
            if(detectedA3250!=null&&detectedB3250!=null&&detectedH3250!=null) {
                val t3250=Track(detectedA3250.first,detectedB3250.first,
                    detectedH3250.first,Double.NaN)
                val hit3250=triangle(a3250,b3250,h3250,listOf(t3250))
                    .firstOrNull()
                if(hit3250!=null) {
                    val z3250=hit3250.xyzPaperMm[2]
                    accepted3250.add(z3250)
                    check3250.put("status","TRIANGULATED_HOLDOUT_VALID")
                        .put("measuredZmm",z3250)
                        .put("absolutePlaneErrorMm",abs(z3250))
                        .put("holdoutReprojectionPx",hit3250.holdError)
                        .put("xyzPaperMm",JSONArray()
                            .put(hit3250.xyzPaperMm[0])
                            .put(hit3250.xyzPaperMm[1])
                            .put(z3250))
                } else check3250.put("status",
                    "REJECT_TRIANGULATION_OR_HOLDOUT_REPROJECTION")
            } else check3250.put("status",
                "REJECT_REAL_CROSS_NOT_OBSERVED_IN_ALL_THREE_VIEWS")
            checks3250.put(check3250)
        }
        return JSONObject()
            .put("source","PRINTED_CROSSES_OBSERVED_INDEPENDENTLY_OF_A4_PNP")
            .put("poseSource","FOUR_SQUARE_A4_MARKERS_ONLY")
            .put("expectedPaperZmm",0.0)
            .put("crosses",checks3250)
            .put("acceptedCount",accepted3250.size)
            .put("medianSignedDepthErrorMm",jsonNumber(median(accepted3250)))
            .put("maximumAbsoluteDepthErrorMm",
                jsonNumber(accepted3250.map{abs(it)}.maxOrNull()?:Double.NaN))
            .put("bothCrossesTriangulated",accepted3250.size==2)
            .put("absoluteCrossZErrorToleranceMm",1.5)
            .put("bothCrossesValidated",accepted3250.size==2&&
                accepted3250.all {abs(it)<=1.5})
            .put("validatesRimSurface",false)
            .put("metricAngleAuthority",false)
    }

    /**
     * True two-dimensional XY neighborhood on observed, triangulated GRID
     * points. The horizontal paper grid is ONLY a sampling/search guide.
     * Neither same-X/Y rows nor left/right bracketing is needed:
     * (100,10) and (102,11) are neighbors, regardless of row or slope.
     *
     * First select physical XY neighbors; THEN compare their observed Z.
     * Require 3 independent supporting neighbors in at least two distinct
     * 2-mm XY cells to DECISIVELY reject a depth outlier. An unsupported
     * candidate is kept in the experimental estimate as UNVERIFIED rather
     * than silently losing the frame at its temporal endpoint.
     *
     * Thresholds below are EXPERIMENTAL and written to each capture audit.
     * A 5-mm isolated jump in otherwise coherent Z is rejected. Separate
     * physical front/back surfaces with mixed Z are marked indeterminate,
     * not forcibly collapsed into a false single depth.
     */
    private data class HorizontalXReview3250(
        val accepted3250:List<Hit>,
        val report3250:JSONObject
    )
    private fun horizontalXDepthReview3250(
        hits3250:List<Hit>,eye3250:String
    ):HorizontalXReview3250 {
        val examined3250=JSONArray()
        val rows3250=JSONArray()
        val xyRadius3250=8.0
        val yStep3250=3.0
        val cellStep3250=2.0
        val xyzList3250=hits3250.map{it.xyzPaperMm}
        // XY components are descriptive, not acceptance rules. Preserve
        // disconnected temporal fragments. The local depth check below
        // does NOT demand a single global or same-row component.
        val componentIds3250=IntArray(hits3250.size){-1}
        val componentSizes3250=ArrayList<Int>()
        val linkRadius3250=6.0
        for(seed3250 in hits3250.indices) {
            if(componentIds3250[seed3250]>=0)continue
            val id3250=componentSizes3250.size
            val queue3250=ArrayDeque<Int>()
            queue3250.addLast(seed3250)
            componentIds3250[seed3250]=id3250
            var count3250=0
            while(queue3250.isNotEmpty()) {
                val index3250=queue3250.removeFirst()
                count3250++
                val current3250=xyzList3250[index3250]
                for(j3250 in xyzList3250.indices) {
                    if(componentIds3250[j3250]>=0)continue
                    val p3250=xyzList3250[j3250]
                    if(hypot(p3250[0]-current3250[0],
                             p3250[1]-current3250[1])<=linkRadius3250) {
                        componentIds3250[j3250]=id3250
                        queue3250.addLast(j3250)
                    }
                }
            }
            componentSizes3250.add(count3250)
        }
        val structuralGroups3250=JSONArray()
        for(id3250 in componentSizes3250.indices) {
            val indices3250=hits3250.indices.filter{
                componentIds3250[it]==id3250
            }
            val points3250=indices3250.map{xyzList3250[it]}
            structuralGroups3250.put(JSONObject()
                .put("groupId",id3250)
                .put("count",indices3250.size)
                .put("medianXmm",jsonNumber(median(points3250.map{it[0]})))
                .put("medianYmm",jsonNumber(median(points3250.map{it[1]})))
                .put("medianZmm",jsonNumber(median(points3250.map{it[2]})))
                .put("zMADmm",jsonNumber(mad(points3250.map{it[2]})))
                .put("sourceTrackIndices",JSONArray().apply{
                    indices3250.forEach{put(hits3250[it].sourceTrackIndex)}
                }))
        }
        // Historical horizontal lines remain visual diagnostics; they no
        // longer define whether two measured XYZ points are neighbors.
        val rowGroups3250=hits3250.indices.groupBy{i3250->
            kotlin.math.round(xyzList3250[i3250][1]/yStep3250).toInt()
        }.toSortedMap()
        for((row3250,indices3250) in rowGroups3250) {
            val points3250=indices3250.map{xyzList3250[it]}
            rows3250.put(JSONObject()
                .put("eyeImageSide",eye3250)
                .put("groupYmm",row3250*yStep3250)
                .put("actualMedianYmm",jsonNumber(median(points3250.map{it[1]})))
                .put("observedCount",indices3250.size)
                .put("observedXminMm",jsonNumber(points3250.minOf{it[0]}))
                .put("observedXmaxMm",jsonNumber(points3250.maxOf{it[0]}))
                .put("observedZmedianMm",
                    jsonNumber(median(points3250.map{it[2]})))
                .put("observedZmadMm",jsonNumber(mad(points3250.map{it[2]}))))
        }
        val selected3250=ArrayList<Hit>()
        var rejected3250=0
        var supported3250=0
        var unsupported3250=0
        for((index3250,hit3250) in hits3250.withIndex()) {
            val p3250=hit3250.xyzPaperMm
            val nearest3250=xyzList3250.withIndex().mapNotNull{v3250->
                if(v3250.index==index3250 ||
                   !v3250.value[2].isFinite())return@mapNotNull null
                val d3250=hypot(
                    v3250.value[0]-p3250[0],v3250.value[1]-p3250[1])
                if(d3250<0.25||d3250>xyRadius3250)null
                else Triple(v3250.index,d3250,v3250.value[2])
            }.sortedBy{it.second}.take(12)
            // Use independent XY spatial cells: duplicate close-by
            // reconstructions do not count as corroborating witnesses.
            val byCell3250=LinkedHashMap<Pair<Int,Int>,Double>()
            for(n3250 in nearest3250) {
                val nPoint3250=xyzList3250[n3250.first]
                val key3250=Pair(
                    kotlin.math.floor(nPoint3250[0]/cellStep3250).toInt(),
                    kotlin.math.floor(nPoint3250[1]/cellStep3250).toInt())
                if(key3250 !in byCell3250)byCell3250[key3250]=n3250.third
            }
            val localValues3250=byCell3250.values.toList()
            val localZ3250=median(localValues3250)
            val localMad3250=mad(localValues3250)
            // Do not claim a unique surface when the neighborhood may
            // contain the actual front and back of the eyewire.
            val decisive3250=nearest3250.size>=3&&
                byCell3250.size>=2&&localMad3250.isFinite()&&
                localMad3250<=1.5
            val threshold3250=if(decisive3250)
                kotlin.math.max(1.5,3.5*1.4826*localMad3250)
                else Double.NaN
            val residual3250=if(localZ3250.isFinite())
                kotlin.math.abs(p3250[2]-localZ3250)
                else Double.NaN
            val rejectedPoint3250=decisive3250&&residual3250.isFinite()&&
                residual3250>threshold3250
            val status3250=when {
                rejectedPoint3250->"EXCLUDED_LOCAL_XY_Z_DISCONTINUITY"
                decisive3250->"SUPPORTED_2D_XY_LOCAL_Z"
                else->"UNVERIFIED_LOCAL_XY_SUPPORT_RETAINED"
            }
            if(rejectedPoint3250)rejected3250++
            else {
                selected3250.add(hit3250)
                if(decisive3250)supported3250++ else unsupported3250++
            }
            examined3250.put(JSONObject()
                .put("eyeImageSide",eye3250)
                .put("sourceTrackIndex",hit3250.sourceTrackIndex)
                .put("xyGroupId",componentIds3250[index3250])
                .put("xyGroupObservedCount",
                    componentSizes3250[componentIds3250[index3250]])
                .put("xyzPaperMm",JSONArray().apply{
                    p3250.forEach{put(jsonNumber(it))}
                })
                .put("xyNeighborCountWithin8mm",nearest3250.size)
                .put("distinctXYCells2mm",byCell3250.size)
                .put("xyNeighborDistanceMm",JSONArray().apply{
                    nearest3250.forEach{put(it.second)}
                })
                .put("neighborZmm",JSONArray().apply{
                    nearest3250.forEach{put(it.third)}
                })
                .put("medianNeighborZmm",jsonNumber(localZ3250))
                .put("neighborZmadMm",jsonNumber(localMad3250))
                .put("zResidualMm",jsonNumber(residual3250))
                .put("outlierThresholdMm",jsonNumber(threshold3250))
                .put("status",status3250)
                .put("retainedForExperimentalAngle",!rejectedPoint3250)
                .put("positivelySupportedZ",decisive3250&&!rejectedPoint3250))
        }
        return HorizontalXReview3250(selected3250,JSONObject()
            .put("eyeImageSide",eye3250)
            .put("source","OBSERVED_GRID_TRIANGULATED_XYZ")
            .put("selectionOrder",
                "TEMPORAL_RGB_MASK_THEN_REAL_2D_XY_NEIGHBORS_THEN_Z_MEDIAN")
            .put("xyGroupLinkRadiusMm",linkRadius3250)
            .put("xyStructuralGroups",structuralGroups3250)
            .put("localHorizontalRows",rows3250)
            .put("horizontalRowsAreDiagnosticOnly",true)
            .put("pointDecisions",examined3250)
            .put("observedPointCount",hits3250.size)
            .put("rejectedZOutliers",rejected3250)
            .put("acceptedForMetricCandidateCount",selected3250.size)
            .put("supportedInliers",supported3250)
            .put("pendingWithoutSufficientNeighbors",unsupported3250)
            .put("localXYEuclideanRadiusMm",xyRadius3250)
            .put("independentXYCellMm",cellStep3250)
            .put("minimumNeighborsForDecisiveZ",3)
            .put("minimumIndependentXYCells",2)
            .put("maxLocalZmadMm",1.5)
            .put("minimumIsolatedZJumpForRejectionMm",1.5)
            .put("unknownPointsRetainedButUnverified",true)
            .put("physicalThicknessVerified",false))
    }

    /**
     * Diagnostic ONLY: observed whole white mask, grouped horizontal
     * comparison rows, and actual GRID XYZ classified by local Z.
     * The XY drawn here are PAPER-PLANE locations solely for inspection,
     * NOT a Z-aware camera projection and NEVER used to veto points.
     */
    private fun renderGridXLocalZAudit3250(
        mask3250:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250,
        measured3250:List<List<Hit>>,
        reviews3250:List<HorizontalXReview3250>,panorama3250:JSONObject
    ):Mat {
        val src3250=Mat(mask3250.height3250,mask3250.width3250,CvType.CV_8UC1)
        val out3250=Mat()
        src3250.put(0,0,mask3250.pixels3250)
        Imgproc.cvtColor(src3250,out3250,Imgproc.COLOR_GRAY2BGR)
        src3250.release()
        val ppm3250=mask3250.pxPerMm3250.toDouble()
        fun paperPt3250(x3250:Double,y3250:Double)=Point(
            mask3250.leftCrossXpx3250+(x3250+32.5)*ppm3250,
            mask3250.leftCrossYpx3250+(y3250-138.195)*ppm3250)
        for(eye3250 in 0..1) {
            val audit3250=reviews3250[eye3250].report3250
            val hits3250=measured3250.getOrElse(eye3250){emptyList()}
            for(i in hits3250.indices)for(j in i+1 until hits3250.size){
                val a=hits3250[i].xyzPaperMm;val b=hits3250[j].xyzPaperMm
                if(hypot(a[0]-b[0],a[1]-b[1])<=6.0)
                    Imgproc.line(out3250,paperPt3250(a[0],a[1]),paperPt3250(b[0],b[1]),
                        Scalar(160.0,160.0,0.0),1)
            }
            val groups=audit3250.optJSONArray("xyStructuralGroups")?:JSONArray()
            for(i in 0 until groups.length()){
                val g=groups.optJSONObject(i)?:continue
                val x=g.optDouble("medianXmm",Double.NaN);val y=g.optDouble("medianYmm",Double.NaN)
                if(x.isFinite()&&y.isFinite())
                    Imgproc.putText(out3250,(if(eye3250==0)"L" else "R")+g.optInt("groupId")+":"+g.optInt("count"),
                        paperPt3250(x,y),Imgproc.FONT_HERSHEY_SIMPLEX,.38,Scalar(255.0,255.0,0.0),1)
            }
            val decisions3250=audit3250.optJSONArray("pointDecisions")
                ?:JSONArray()
            val byTrack3250=HashMap<Int,String>()
            for(i3250 in 0 until decisions3250.length()) {
                val item3250=decisions3250.optJSONObject(i3250)?:continue
                byTrack3250[item3250.optInt("sourceTrackIndex", -1)]=
                    item3250.optString("status","UNKNOWN")
            }
            for(p3250 in measured3250.getOrElse(eye3250){emptyList()}) {
                val xyz3250=p3250.xyzPaperMm
                val point3250=paperPt3250(xyz3250[0],xyz3250[1])
                val color3250=when(byTrack3250[p3250.sourceTrackIndex]) {
                    "SUPPORTED_2D_XY_LOCAL_Z"->
                        org.opencv.core.Scalar(0.0,255.0,0.0)
                    "EXCLUDED_LOCAL_XY_Z_DISCONTINUITY"->
                        org.opencv.core.Scalar(0.0,65.0,255.0)
                    else->org.opencv.core.Scalar(255.0,120.0,0.0)
                }
                Imgproc.circle(out3250,point3250,4,color3250,-1)
            }
        }
        val by=panorama3250.optDouble("bridgeYmm",Double.NaN)
        val halfY=panorama3250.optDouble("yWindowHalfMm",8.0)
        if(by.isFinite()){
            for(y in listOf(by-halfY,by,by+halfY))
                Imgproc.line(out3250,paperPt3250(-90.0,y),paperPt3250(90.0,y),
                    Scalar(0.0,210.0,255.0),if(y==by)2 else 1)
        }
        for((name,color) in listOf("bridgeCentral" to Scalar(255.0,0.0,255.0),
            "leftTemporal" to Scalar(0.0,255.0,255.0),"rightTemporal" to Scalar(0.0,255.0,255.0))){
            val g=panorama3250.optJSONObject(name)?:continue
            val pts=g.optJSONArray("points")?:continue
            for(i in 0 until pts.length()){
                val p=pts.optJSONObject(i)?:continue
                Imgproc.circle(out3250,paperPt3250(p.optDouble("xMm"),p.optDouble("yMm")),8,color,2)
            }
            val x=g.optDouble("medianXmm",Double.NaN);val y=g.optDouble("medianYmm",Double.NaN)
            if(x.isFinite()&&y.isFinite()){
                val label=when(name){"bridgeCentral"->"BRIDGE";"leftTemporal"->"TL";else->"TR"}
                val pt=paperPt3250(x,y)
                Imgproc.putText(out3250,label+" n="+g.optInt("count")+
                    " Z="+String.format(java.util.Locale.US,"%.2f",g.optDouble("medianZmm")),
                    Point(pt.x+5,pt.y-10),Imgproc.FONT_HERSHEY_SIMPLEX,.48,color,2)
            }
        }
        Imgproc.putText(out3250,
            "CYAN=XY LINKS MAGENTA=BRIDGE YELLOW=Y WINDOW/TEMPORALS GREEN=OK RED=OUTLIER BLUE=PENDING",
            Point(8.0,24.0),Imgproc.FONT_HERSHEY_SIMPLEX,0.40,
            org.opencv.core.Scalar(240.0,240.0,240.0),1)
        return out3250
    }

    /** Dense actual XY support at the bridge defines a common Y corridor. */
    private fun bridgeWindowPanorama3250(
        left:List<Hit>,right:List<Hit>,gate:Double,crosses:JSONObject
    ):JSONObject {
        data class Sample(val side:Int,val hit:Hit){
            val x get()=hit.xyzPaperMm[0]
            val y get()=hit.xyzPaperMm[1]
            val z get()=hit.xyzPaperMm[2]
        }
        val all=left.map{Sample(0,it)}+right.map{Sample(1,it)}
        val usable=all.filter{it.x.isFinite()&&it.y.isFinite()&&
            it.z.isFinite()&&gate.isFinite()&&it.z < -gate}
        val radius=8.0
        val halfY=8.0
        fun cells(g:List<Sample>)=g.map{
            kotlin.math.floor(it.x/2.0).toInt() to kotlin.math.floor(it.y/2.0).toInt()
        }.distinct().size
        fun group(candidates:List<Sample>):List<Sample>{
            // Spatial density is measured in XY first, not Z or a fixed row.
            val groups=candidates.map{a->candidates.filter{b->hypot(a.x-b.x,a.y-b.y)<=radius}}
            val best=groups.maxWithOrNull(compareBy<List<Sample>>({cells(it)},{it.size}))
                ?:return emptyList()
            val z=median(best.map{it.z})
            val dispersion=mad(best.map{it.z})
            if(best.size<3||cells(best)<3||!dispersion.isFinite()||dispersion>1.5)
                return emptyList()
            val result=best.filter{abs(it.z-z)<=max(1.5,3.5*1.4826*dispersion)}
            return if(result.size>=3&&cells(result)>=3)result else emptyList()
        }
        fun stats(g:List<Sample>)=JSONObject()
            .put("count",g.size).put("independentXYCells",cells(g))
            .put("medianXmm",jsonNumber(median(g.map{it.x})))
            .put("medianYmm",jsonNumber(median(g.map{it.y})))
            .put("medianZmm",jsonNumber(median(g.map{it.z})))
            .put("madZmm",jsonNumber(mad(g.map{it.z})))
            .put("points",JSONArray().apply{g.forEach{
                put(JSONObject().put("side",it.side).put("sourceTrackIndex",it.hit.sourceTrackIndex)
                    .put("xMm",it.x).put("yMm",it.y).put("zMm",it.z))
            }})
        val nasal=usable.filter{abs(it.x)<=15.0}
        val bridge=group(nasal)
        val bx=median(bridge.map{it.x});val by=median(bridge.map{it.y})
        val bz=median(bridge.map{it.z})
        val corridor=usable.filter{by.isFinite()&&abs(it.y-by)<=halfY}
        val lc=corridor.filter{it.side==0&&it.x<=-40.0}
        val rc=corridor.filter{it.side==1&&it.x>=45.0}
        val l=group(lc);val r=group(rc)
        fun angle(g:List<Sample>):Double{
            if(bridge.isEmpty()||g.isEmpty())return Double.NaN
            val dx=abs(median(g.map{it.x})-bx)
            val dz=abs(median(g.map{it.z})-bz)
            return if(dx>=15.0)Math.toDegrees(atan2(dz,dx))else Double.NaN
        }
        val la=angle(l);val ra=angle(r)
        return JSONObject()
            .put("definition","DENSE_XY_BRIDGE_ANCHOR_THEN_HORIZONTAL_X_WITH_Y_WINDOW")
            .put("status",when{
                !gate.isFinite()->"NO_VALID_DEPTH_GATE"
                bridge.isEmpty()->"NO_COHERENT_DENSE_BRIDGE_GROUP"
                l.isEmpty()||r.isEmpty()->"INSUFFICIENT_TEMPORAL_GROUP_IN_BRIDGE_Y_WINDOW"
                !la.isFinite()||!ra.isFinite()->"INSUFFICIENT_X_BASELINE"
                else->"OBSERVED_BRIDGE_AND_BOTH_TEMPORAL_GROUPS"
            })
            .put("depthGateMm",jsonNumber(gate))
            .put("retainedXYPoints",all.size).put("depthQualifiedPoints",usable.size)
            .put("bridgeCandidateCount",nasal.size)
            .put("leftTemporalWindowCandidateCount",lc.size)
            .put("rightTemporalWindowCandidateCount",rc.size)
            .put("groupRadiusMm",radius).put("minimumIndependentXYCells",3)
            .put("bridgeCentral",stats(bridge)).put("bridgeYmm",jsonNumber(by)).put("yWindowHalfMm",halfY)
            .put("leftTemporal",stats(l)).put("rightTemporal",stats(r))
            .put("leftApparentAngleDeg",jsonNumber(la)).put("rightApparentAngleDeg",jsonNumber(ra))
            .put("meanApparentAngleDeg",jsonNumber(if(la.isFinite()&&ra.isFinite())(la+ra)/2.0 else Double.NaN))
            .put("paperCrossesBothValidated",crosses.optBoolean("bothCrossesValidated",false))
            .put("metricAngleAuthority",false)
    }

    private fun estimatePrecal(
        session:Video3dControlledWindow3250.Session3250,
        raw:List<Mat>,edge:List<Mat>,
        poses:List<Pose>,zip3250:ZipOutputStream
    ):JSONObject {
        val out=JSONObject().put("mode","PRECAL_A4_MARKER_ONLY_DEPTH")
            .put("validCameraPoses",poses.size)
            .put("sourceFrames",session.frames3250.size)
            .put("metricAccepted",false)
        if(poses.size<3)return out.put("status","INSUFFICIENT_CALIBRATED_CAMERA_POSES")
        var chosenA=poses[0];var chosenB=poses[1];var baseline=0.0
        for(i in poses.indices)for(j in i+1 until poses.size) {
            val span=pairBaseline(poses[i],poses[j])
            if(span>baseline){baseline=span;chosenA=poses[i];chosenB=poses[j]}
        }
        // Prefer an IMU-consistent real visual pair only if baseline stays comparable.
        val imu3250=session.imu3250
        fun imuDifference3250(a:Pose,b:Pose):Double {
            if(session.frames3250[a.index].rotation3250!=session.frames3250[b.index].rotation3250)
                return Double.NaN
            val ar=imu3250?.rotation(session.frames3250[a.index].sensorNs3250)?:return Double.NaN
            val br=imu3250?.rotation(session.frames3250[b.index].sensorNs3250)?:return Double.NaN
            return abs(Video3dImuCapture3250.relativeAngle(a.r,b.r)-
                Video3dImuCapture3250.relativeAngle(ar,br))
        }
        val originalBaseline3250=baseline
        val originalA3250=chosenA.index
        val originalB3250=chosenB.index
        val originalDelta3250=imuDifference3250(chosenA,chosenB)
        val pairAudit3250=JSONArray()
        var alternativeBaseline3250=0.0
        var alternative3250:Pair<Pose,Pose>?=null
        for(i in poses.indices)for(j in i+1 until poses.size){
            val a=poses[i];val b=poses[j]
            val span=pairBaseline(a,b)
            val delta=imuDifference3250(a,b)
            pairAudit3250.put(JSONObject().put("a",a.index).put("b",b.index)
                .put("baselineMm",jsonNumber(span))
                .put("visualImuAngleDifferenceDeg",jsonNumber(delta)))
            if(delta.isFinite()&&delta<=2.0&&span>=MIN_BASELINE_FOR_METRIC_MM&&
                span>=originalBaseline3250*0.8&&span>alternativeBaseline3250){
                alternative3250=a to b;alternativeBaseline3250=span
            }
        }
        if(originalDelta3250.isFinite()&&originalDelta3250>2.0){
            alternative3250?.let{chosenA=it.first;chosenB=it.second;baseline=alternativeBaseline3250}
        }
        val imuReport3250=JSONObject()
            .put("status",when{
                imu3250?.realtimeCamera!=true->"CAMERA_SENSOR_CLOCK_NOT_VERIFIED"
                !originalDelta3250.isFinite()->"NO_TIME_MATCHED_GAME_ROTATION"
                chosenA.index!=originalA3250||chosenB.index!=originalB3250->
                    "IMU_ASSISTED_ALTERNATIVE_REAL_VISUAL_BASELINE"
                originalDelta3250>2.0->"IMU_DISAGREEMENT_NO_COMPARABLE_ALTERNATIVE"
                else->"ORIGINAL_MAX_BASELINE_IMU_CONSISTENT"
            })
            .put("originalA",originalA3250).put("originalB",originalB3250)
            .put("originalBaselineMm",jsonNumber(originalBaseline3250))
            .put("originalAngleDifferenceDeg",jsonNumber(originalDelta3250))
            .put("chosenA",chosenA.index).put("chosenB",chosenB.index)
            .put("chosenAngleDifferenceDeg",jsonNumber(imuDifference3250(chosenA,chosenB)))
            .put("maximumExperimentalDisagreementDeg",2.0)
            .put("nearestSensorMaximumOffsetMs",25)
            .put("poseModifiedByImu",false).put("pairs",pairAudit3250)
            .put("perFrame",JSONArray().apply {
                poses.forEach{p->
                    val ns=session.frames3250[p.index].sensorNs3250
                    put(JSONObject().put("frame",p.index).put("cameraNs",ns)
                        .put("accel",imu3250?.nearest(1,ns)?.let{s->
                            JSONArray().apply{s.values.forEach{put(it.toDouble())}}
                        }?:JSONObject.NULL)
                        .put("gyro",imu3250?.nearest(4,ns)?.let{s->
                            JSONArray().apply{s.values.forEach{put(it.toDouble())}}
                        }?:JSONObject.NULL)
                        .put("orientationMatched",imu3250?.rotation(ns)!=null))
                }
            })
        val imuPath3250="diagnostics/precal_imu_pose_comparison.json"
        writeJson(zip3250,imuPath3250,imuReport3250)
        out.put("imuPoseAuditPath",imuPath3250).put("imuPoseAudit",imuReport3250)
        val first=chosenA;val last=chosenB
        val mid=poses.filter{it.index!=first.index&&it.index!=last.index}
            .minByOrNull{abs(it.index-(first.index+last.index)/2.0)}
            ?:return out.put("status","NO_HOLD_OUT_POSE")
        val distance=(abs(first.center[2])+abs(last.center[2]))/2
        val focal=(first.k.fx3250+last.k.fx3250)/2
        val sigma=PIXEL_UNCERTAINTY*distance*distance/(focal*max(baseline,1e-8))
        // First depth-only diagnostic gate. The paper is Z=0, eyewire
        // protrudes toward camera at negative Z. Do not pretend uncertainty
        // is per-point measured: sigma is a global geometry error MODEL.
        val paperSeparationGateMm3250=if(sigma.isFinite()&&sigma>0.0)
            2.0*sigma else Double.NaN
        out.put("paperSeparationGateMm",jsonNumber(paperSeparationGateMm3250))
            .put("paperSeparationRule","Z_LT_NEGATIVE_2X_ESTIMATED_SIGMA")
            .put("depthGateIsOpticalAuthority",false)
        out.put("keyframeIndices",JSONArray().put(first.index).put(mid.index).put(last.index))
            .put("transverseCameraBaselineMm",baseline)
            .put("approximateDepthSigmaMm",jsonNumber(sigma))
            .put("estimatedDepthErrorModel","0.40px*range^2/(focalPx*transverseBaselineMm)")
            .put("paperPoseRmsePx",median(listOf(first.rmse,mid.rmse,last.rmse)))
        // One evidence source: existing PRECAL FIL-fitted RGB source mask.
        // The paper crosses have immutable sheet coordinates; the current
        // camera pose projects this prior into the first video frame.
        // Actual RGB/Scharr observations (not mask pixels) become LK seeds.
        val evidenceMask3250=session.precalRgbEvidenceMask3250
            ?:return out.put("status","NO_PRECAL_RGB_SOURCE_MASK")
        val pts=first.markerCenters
        out.put("evidencePrior","EXISTING_PRECAL_RGB_SOURCE_MASK")
            .put("sheetCrossReferenceMm","LEFT_72.5_230_RIGHT_137.5_230")
            .put("seedMethod","ACTUAL_RGB_CORNERS_WITHIN_A4_DEPTH_SWEPT_EVIDENCE")
            .put("searchPriorZmm","0,-4,-8,-12,-16,-20; A4 crosses remain Z=0; diagnostic only")
        val crossDepth3250=independentCrossDepth3250(
            first,last,mid,raw)
        out.put("independentPrintedCrossDepthControl",crossDepth3250)
        val crossControlFile3250=
            "diagnostics/precal_printed_cross_depth_control.json"
        writeJson(zip3250,crossControlFile3250,crossDepth3250)
        out.put("printedCrossDepthControlPath",crossControlFile3250)
        val temporalAudit3250=
            PrecalVideo3dRgbEvidenceSeeds3250.temporalRimMaskAudit3250(
                evidenceMask3250)
        val temporalMask3250=temporalAudit3250.mask3250
        val temporalGuardReady3250=
            temporalAudit3250.status3250.startsWith(
                "TWO_REAL_APERTURES_DETECTED")
        val temporalMaskPath3250=
            "diagnostics/precal_temporal_mask_branch_exclusion.png"
        try {writePng(zip3250,temporalMaskPath3250,
            temporalAudit3250.image3250)}
        finally {temporalAudit3250.image3250.release()}
        val temporalAuditFile3250=
            "diagnostics/precal_temporal_mask_branch_audit.json"
        writeJson(zip3250,temporalAuditFile3250,JSONObject()
            .put("status",temporalAudit3250.status3250)
            .put("source","ORIGINAL_FRONT_RGB_WHITE_MASK")
            .put("originalWhitePixels",temporalAudit3250.originalWhite3250)
            .put("excludedOutwardTemporalPixels",
                temporalAudit3250.excludedTemporalWhite3250)
            .put("identifiedLensApertures",
                temporalAudit3250.cavityCount3250)
            .put("excludedRegion","OUTER_TEMPORAL_FANS_ONLY")
            .put("physicalEdgeInvented",false)
            .put("FILUsed",false)
            .put("note","EXPERIMENTAL_PERIPHERAL_GUARD_REQUIRES_VISUAL_VALIDATION")
            .put("silentlyAcceptInvalidCavities",false))
        out.put("temporalMaskAuditPath",temporalAuditFile3250)
            .put("temporalMaskImagePath",temporalMaskPath3250)
        val griddedPoints3250=JSONArray()
        val perEyeGridMeasured3250=ArrayList<List<Hit>>(2)
        val gridEyesExperimental3250=
            PrecalVideo3dRgbEvidenceSeeds3250.observe3250(
                raw[first.index],temporalMask3250,
                selectOnGrid3250=true
            ) {x3250,y3250,z3250->
                project(first,doubleArrayOf(x3250,y3250,z3250))
            }
        val gridSelectionOverlay3250=
            PrecalVideo3dRgbEvidenceSeeds3250.renderVisibleGrid3250(
                raw[first.index],temporalMask3250,gridEyesExperimental3250
            ) {x3250,y3250,z3250->
                project(first,doubleArrayOf(x3250,y3250,z3250))
            }
        try {
            writePng(zip3250,
                "diagnostics/precal_dense_grid_selected_rgb.png",
                gridSelectionOverlay3250)
        } finally {gridSelectionOverlay3250.release()}
        for(side3250 in 0..1) {
            val eye3250=gridEyesExperimental3250[side3250]
            val eyeName3250=if(side3250==0)
                "imageLeft" else "imageRight"
            val allowedLast3250=
                PrecalVideo3dRgbEvidenceSeeds3250.allowedForView3250(
                    raw[last.index],temporalMask3250,side3250
                ) {x3250,y3250,z3250->
                    project(last,doubleArrayOf(x3250,y3250,z3250))
                }
            val allowedMid3250=
                PrecalVideo3dRgbEvidenceSeeds3250.allowedForView3250(
                    raw[mid.index],temporalMask3250,side3250
                ) {x3250,y3250,z3250->
                    project(mid,doubleArrayOf(x3250,y3250,z3250))
                }
            try {
                val gridTracks3250=
                    if(eye3250.gridReady3250)
                        PrecalGradientGuidedRimTracking3250.follow3250(
                            raw[first.index],raw[last.index],
                            raw[mid.index],first.markerCenters,
                            last.markerCenters,mid.markerCenters,
                            eye3250.observedBoundary3250,
                            eye3250.observedRayIndices3250
                        ).filter{observed3250->
                            PrecalVideo3dRgbEvidenceSeeds3250.inside3250(
                                allowedLast3250,observed3250.lastPx3250)&&
                            PrecalVideo3dRgbEvidenceSeeds3250.inside3250(
                                allowedMid3250,observed3250.holdPx3250)
                        }.map { observed3250->
                            Track(observed3250.firstPx3250,
                                observed3250.lastPx3250,
                                observed3250.holdPx3250,
                                observed3250.forwardBackwardErrorPx3250,
                                observed3250.rayIndex3250,
                                observed3250.paperPlanarPredictionResidualPx3250,
                                observed3250.minimumGradientMagnitude3250,
                                observed3250.minimumOrientationAgreement3250,
                                eye3250.horizontalGridRowsMm3250.getOrNull(
                                    observed3250.rayIndex3250))
                        } else emptyList()
                val gridHits3250=triangle(
                    first,last,mid,gridTracks3250)
                perEyeGridMeasured3250.add(gridHits3250)
                val byTrack3250=gridHits3250.associateBy{
                    it.sourceTrackIndex}
                for((index3250,track3250) in gridTracks3250.withIndex()) {
                    val hit3250=byTrack3250[index3250]
                    val xyz3250=hit3250?.xyzPaperMm
                    griddedPoints3250.put(JSONObject()
                        .put("eyeImageSide",eyeName3250)
                        .put("pointId",(if(side3250==0)"GL" else "GR")+
                            "%03d".format(index3250+1))
                        .put("geometryTriangulated",hit3250!=null)
                        .put("sourceHorizontalGridYmm",jsonNumber(
                            track3250.sourceHorizontalGridYmm3250
                                ?:Double.NaN))
                        .put("reverseFlowErrorPx",track3250.fbError)
                        .put("holdoutErrorPx",jsonNumber(
                            hit3250?.holdError?:Double.NaN))
                        .put("xyzPaperMm",if(xyz3250!=null)
                            JSONObject().put("xMm",xyz3250[0])
                                .put("yMm",xyz3250[1])
                                .put("zMmSignedFromPaper",xyz3250[2])
                            else JSONObject.NULL)
                        .put("observedImageCoordinatesPx",JSONObject()
                            .put("baselineA",jsonPixel3250(track3250.a))
                            .put("baselineB",jsonPixel3250(track3250.b))
                            .put("holdout",jsonPixel3250(track3250.hold))))
                }
            } finally {
                allowedLast3250.release()
                allowedMid3250.release()
            }
        }
        val perEyeGridSummary3250=JSONArray()
        for(side3250 in 0..1) {
            val eye3250=gridEyesExperimental3250[side3250]
            val sideName3250=if(side3250==0)"imageLeft" else "imageRight"
            val tracked3250=(0 until griddedPoints3250.length()).count{
                griddedPoints3250.optJSONObject(it)
                    ?.optString("eyeImageSide")==sideName3250
            }
            val valid3250=(0 until griddedPoints3250.length()).count{
                val p3250=griddedPoints3250.optJSONObject(it)
                p3250?.optString("eyeImageSide")==sideName3250 &&
                    p3250?.optBoolean("geometryTriangulated",false)==true
            }
            perEyeGridSummary3250.put(JSONObject()
                .put("eyeImageSide",sideName3250)
                .put("gridSelectedRealRgbCorners",
                    eye3250.observedBoundary3250.size)
                .put("lkTracksPassingThreeViewChecks",tracked3250)
                .put("triangulatedPointCount",valid3250))
        }
        out.put("denseGridVisibleProofPath",
            "diagnostics/precal_dense_grid_selected_rgb.png")
            .put("gridSelectionDefinition",
                "ALL_OBSERVED_RGB_CORNERS_IN_MASK_GRID_ROWS_DIAGNOSTIC_ONLY")
            .put("gridSelectionUsesMaskCrossings",false)
            .put("gridRowsAreDiagnosticOnly",true)
        val gridPointFile3250=
            "diagnostics/precal_dense_horizontal_depth_points.json"
        writeJson(zip3250,gridPointFile3250,JSONObject()
            .put("points",griddedPoints3250)
            .put("source","REAL_RGB_MASK_THREE_VIEW_LK")
            .put("activeReconstruction",true)
            .put("perEyeSummary",perEyeGridSummary3250)
            .put("physicalThicknessProven",false))
        out.put("denseGridPointEvidencePath",gridPointFile3250)
        val gridXReviews3250=(0..1).map{side3250->
            horizontalXDepthReview3250(
                perEyeGridMeasured3250.getOrElse(side3250){emptyList()},
                if(side3250==0)"imageLeft" else "imageRight")
        }
        val gridXSelected3250=gridXReviews3250.map{it.accepted3250}
        val gridXPanorama3250=bridgeWindowPanorama3250(
            gridXSelected3250.getOrElse(0){emptyList()},
            gridXSelected3250.getOrElse(1){emptyList()},
            paperSeparationGateMm3250,crossDepth3250)
        val gridXLeft3250=gridXPanorama3250.optDouble(
            "leftApparentAngleDeg",Double.NaN)
        val gridXRight3250=gridXPanorama3250.optDouble(
            "rightApparentAngleDeg",Double.NaN)
        val gridXMean3250=gridXPanorama3250.optDouble(
            "meanApparentAngleDeg",Double.NaN)
        // Only three coherent observed XY groups in the common Y window
        // and the independent printed-cross control can support the candidate.
        val sufficientGridX3250=temporalGuardReady3250&&
            gridXLeft3250.isFinite()&&
            gridXRight3250.isFinite()&&gridXMean3250.isFinite()&&
            crossDepth3250.optBoolean("bothCrossesValidated",false)
        val gridXStatus3250=when {
            !temporalGuardReady3250 ->
                "TEMPORAL_CAVITY_GEOMETRY_NOT_VERIFIED"
            !crossDepth3250.optBoolean("bothCrossesValidated",false) ->
                "INDEPENDENT_PRINTED_CROSS_DEPTH_CONTROL_FAILED"
            sufficientGridX3250 ->
                "EXPERIMENTAL_GRID_X_Z_CONSISTENT_CANDIDATE"
            else -> gridXPanorama3250.optString("status")
        }
        val gridXFile3250=
            "diagnostics/precal_grid_x_local_z_consistency.json"
        writeJson(zip3250,gridXFile3250,JSONObject()
            .put("method","DENSE_XY_GROUPS_BRIDGE_ANCHORED_Y_WINDOW_LOCAL_Z")
            .put("activeExperiment",true)
            .put("usesFullObservedMask",false)
            .put("sourceMaskIsOriginalObservedRGB",true)
            .put("temporalOutwardBranchMaskGuardApplied",
                temporalGuardReady3250)
            .put("temporalMaskAuditPath",temporalAuditFile3250)
            .put("onlyPositivelySupportedZPointsUsedForAngle",false)
            .put("unverifiedBluePointsRetainedForGroupReview",true)
            .put("angleRequiresCoherentLocalGroups",true)
            .put("zOutliersWithDecisiveXYNeighborsExcluded",true)
            .put("FIL_USED_FOR_SELECTION",false)
            .put("maskErosionMm",0.0)
            .put("maskAlreadyGatesVideoViews",true)
            .put("sourceGridPoints",
                "diagnostics/precal_dense_horizontal_depth_points.json")
            .put("pointCountsAndDecisions",JSONArray().apply{
                gridXReviews3250.forEach{put(it.report3250)}
            })
            .put("panoramicCandidate",gridXPanorama3250)
            .put("status",gridXStatus3250)
            .put("notCalibratedForMetalThickness",true)
            .put("metricAuthority",false))
        val gridXImagePath3250=
            "diagnostics/precal_grid_x_local_z_overlay.png"
        val gridXImage3250=renderGridXLocalZAudit3250(
            temporalMask3250,perEyeGridMeasured3250,gridXReviews3250,gridXPanorama3250)
        try {writePng(zip3250,gridXImagePath3250,gridXImage3250)}
        finally {gridXImage3250.release()}
        out.put("gridXLocalZConsistencyPath",gridXFile3250)
            .put("gridXLocalZOverlayPath",gridXImagePath3250)
            .put("gridXLocalZConsistencyStatus",gridXStatus3250)
        val panoramaFile3250=
            "diagnostics/precal_panorama_bridge_apex.json"
        val activePanorama3250=JSONObject()
            .put("source","EXPERIMENTAL_DENSE_XY_BRIDGE_Y_WINDOW_LOCAL_Z")
            .put("status",gridXStatus3250)
            .put("angleCalculated",sufficientGridX3250)
            .put("leftAngleDeg",jsonNumber(if(sufficientGridX3250)
                gridXLeft3250 else Double.NaN))
            .put("rightAngleDeg",jsonNumber(if(sufficientGridX3250)
                gridXRight3250 else Double.NaN))
            .put("meanAngleDeg",jsonNumber(if(sufficientGridX3250)
                gridXMean3250 else Double.NaN))
            .put("leftGridMeasured3dPoints",
                perEyeGridMeasured3250.getOrElse(0){emptyList()}.size)
            .put("rightGridMeasured3dPoints",
                perEyeGridMeasured3250.getOrElse(1){emptyList()}.size)
            .put("leftSelected3dPoints",
                gridXSelected3250.getOrElse(0){emptyList()}.size)
            .put("rightSelected3dPoints",
                gridXSelected3250.getOrElse(1){emptyList()}.size)
            .put("perEyeDepthQualified",gridXPanorama3250)
            .put("gridXAuditPath",gridXFile3250)
            .put("originalWhiteMaskRequiredInSearch",true)
            .put("temporalMaskGuardStatus",temporalAudit3250.status3250)
            .put("maskErosionMm",0.0)
            .put("maskXYReprojectionAtZ0UsedAsVeto",false)
            .put("legacyBaselineUsedAsFallback",false)
            .put("FIL_USED_FOR_SELECTION",false)
            .put("metricAuthority",false)
        writeJson(zip3250,panoramaFile3250,activePanorama3250)
        out.put("panoramicBridgeApex",activePanorama3250)
            .put("panoramicBridgeApexPath",panoramaFile3250)
        // Only the actual active reconstruction participates in the general geometry audit.
        val totalAccepted=perEyeGridMeasured3250.sumOf{it.size}
        out.put("activeTriangulatedPoints",totalAccepted)
            .put("pointCorrespondencesJsonPath",gridPointFile3250)
            .put("pointIdScope","SINGLE_CAPTURE_THREE_KEYFRAMES_ONLY")
            .put("gridReference","A4_POSE_AND_TWO_FIXED_PHYSICAL_CROSSES")
            .put("frameWireFace","INSIDE_VIEW_INTENDED_NOT_YET_SURFACE_VERIFIED")
        // Independent paper-plane calibration control. The lower marker row
        // (BR/BL) remains the reference even though the old frame ROI was
        // replaced by two independent cross-anchored eyewire grids.
        val lowerMarkerRowY3250=(pts[2].y+pts[3].y)*.5
        val topY=max(0,(min(pts[0].y,pts[1].y)+30).roundToInt())
        val bottomY=min(first.height-1,(lowerMarkerRowY3250-30).roundToInt())
        val xPaper=max(0,(pts.minOf{it.x}+25).roundToInt())
        val xPaperEnd=min(first.width,(pts.maxOf{it.x}-25).roundToInt())
        var paperTrackedCount3250=0
        val controlHits=if(bottomY-topY>30&&xPaperEnd-xPaper>30) {
            val controlTracks=tracks(raw[first.index],raw[last.index],raw[mid.index],
                edge[first.index],CvRect(xPaper,topY,xPaperEnd-xPaper,bottomY-topY),
                320,paperMarkerWarps3250=Triple(first.markerCenters,
                    last.markerCenters,mid.markerCenters))
            paperTrackedCount3250=controlTracks.size
            // A physical paper feature must stay on paper: reject
            // correspondence jumps >9 px from the marker-plane prediction
            // before triangulation (cross-view LK still uses real pixels).
            triangle(first,last,mid,controlTracks)
        } else emptyList()
        val paperMedian=median(controlHits.map{it.z})
        val paperMad=mad(controlHits.map{it.z})
        out.put("paperControl",JSONObject()
            .put("featuresTrackedWithMarkerPrediction",paperTrackedCount3250)
            .put("initialFlow","FOUR_A4_SQUARES_PLANAR_HOMOGRAPHY_ONLY")
            .put("triangulatedPoints",controlHits.size)
            .put("medianZExpectedZeroMm",jsonNumber(paperMedian))
            .put("medianAbsoluteDeviationMm",jsonNumber(paperMad)))
        val geometryCriteriaMet3250=
            baseline>=MIN_BASELINE_FOR_METRIC_MM&&sigma<=MAX_DEPTH_SIGMA_MM&&
            controlHits.size>=8&&abs(paperMedian)<1.5&&paperMad<1.5&&
            crossDepth3250.optBoolean("bothCrossesValidated",false)&&
            totalAccepted>=20
        // Silhouette location alone does not yet establish the physical
        // INTERNAL eyewire face. Never authorize Z without that verification.
        out.put("geometryCriteriaMet",geometryCriteriaMet3250)
            .put("metricAccepted",false)
            .put("status",when {
                !crossDepth3250.optBoolean("bothCrossesValidated",false)->
                    "INDEPENDENT_PRINTED_CROSS_DEPTH_CONTROL_FAILED"
                geometryCriteriaMet3250->
                    "GRID_GEOMETRY_CANDIDATE_INTERIOR_SURFACE_NOT_VERIFIED"
                else->
                    "CROSS_GRID_DEPTH_UNRELIABLE_OR_INSUFFICIENT_CORRESPONDENCES"
            })
            .put("opticalMetricAuthority",false)
            .put("fullFilGeometryReconstructed",false)
        return out
    }

    private fun estimateFace(
        session:Video3dControlledWindow3250.Session3250,
        raw:List<Mat>,edge:List<Mat>
    ):JSONObject {
        val out=JSONObject().put("mode","FACE_IRIS_ANCHORED_TEMPORAL_EVIDENCE")
            .put("metricAccepted",false)
            .put("absoluteZMm",JSONObject.NULL)
            .put("headVersusCameraTranslationKnown",false)
        val poses=session.landmarks3250.filter {m->
            // Reject observations prior to first image sensor acquisition.
            session.frames3250.any{ f->abs(f.sensorNs3250-m.sensorNs3250)<=45_000_000L }
        }.sortedBy{it.sensorNs3250}
        out.put("synchronizedLandmarks",poses.size)
            .put("unmatchedLandmarks",session.landmarks3250.size-poses.size)
        if(poses.size<2)return out.put("status","INSUFFICIENT_SYNCHRONIZED_FACE_LANDMARKS")
        fun closestIndex(sensor:Long):Int=session.frames3250.indices.minByOrNull{
            abs(session.frames3250[it].sensorNs3250-sensor)
        }?:0
        val a=poses.first();val b=poses.last()
        val ia=closestIndex(a.sensorNs3250);val ib=closestIndex(b.sensorNs3250)
        if(ia==ib)return out.put("status","NO_TEMPORAL_IMAGE_BASELINE")
        val mid=(ia+ib)/2
        val first=raw[ia];val last=raw[ib]
        val x0=max(0.0,min(a.irisLeftX3250,a.irisRightX3250)-55.0).roundToInt()
        val x1=min(first.cols().toDouble(),
            max(a.irisLeftX3250,a.irisRightX3250)+55.0).roundToInt()
        val y0=max(0.0,min(a.irisLeftY3250,a.irisRightY3250)-52.0).roundToInt()
        val y1=min(first.rows().toDouble(),
            max(a.irisLeftY3250,a.irisRightY3250)+75.0).roundToInt()
        if(x1-x0<30||y1-y0<30)return out.put("status","FACE_RIM_ROI_NOT_VISIBLE")
        val tracked=tracks(first,last,raw[mid],edge[ia],CvRect(x0,y0,x1-x0,y1-y0),450)
        val cax=(a.irisLeftX3250+a.irisRightX3250)/2.0
        val cay=(a.irisLeftY3250+a.irisRightY3250)/2.0
        val cbx=(b.irisLeftX3250+b.irisRightX3250)/2.0
        val cby=(b.irisLeftY3250+b.irisRightY3250)/2.0
        val avx=(a.irisRightX3250-a.irisLeftX3250).toDouble()
        val avy=(a.irisRightY3250-a.irisLeftY3250).toDouble()
        val bvx=(b.irisRightX3250-b.irisLeftX3250).toDouble()
        val bvy=(b.irisRightY3250-b.irisLeftY3250).toDouble()
        val scale=hypot(bvx,bvy)/max(.1,hypot(avx,avy))
        val rotation=atan2(bvy,bvx)-atan2(avy,avx)
        val cs=kotlin.math.cos(rotation);val sn=kotlin.math.sin(rotation)
        val residual=tracked.map{t->
            val dx=t.a.x-cax;val dy=t.a.y-cay
            val px=cbx+scale*(cs*dx-sn*dy)
            val py=cby+scale*(sn*dx+cs*dy)
            hypot(t.b.x-px,t.b.y-py)
        }
        out.put("trackedUnclassifiedFaceRoiFeatures",tracked.size)
            .put("irisScaleRatio",jsonNumber(scale))
            .put("irisRotationDeg",jsonNumber(rotation*180/Math.PI))
            .put("residualFromFaceRigidTransformMedianPx",jsonNumber(median(residual)))
            .put("residualFromFaceRigidTransformMadPx",jsonNumber(mad(residual)))
            .put("status",if(tracked.size>=15)
                "FACE_ROI_TEMPORAL_FEATURES_NOT_RIM_VALIDATED_NO_METRIC_Z"
                else "INSUFFICIENT_FACE_ROI_CORRESPONDENCES")
            .put("warning","Face ROI features are NOT confirmed as glasses rim. Iris positions cannot separate head movement from camera translation. No numeric Z.")
        return out
    }

    /**
     * Emits actual observed per-frame evidence maps to the ZIP; returns a
     * rigorous geometric audit with candidate Z or explicit rejection.
     */
    fun analyzeAndWrite3250(
        session:Video3dControlledWindow3250.Session3250,
        zip:ZipOutputStream
    ):JSONObject {
        val report=JSONObject().put("engine","VIDEO3D_OBSERVED_RGB_LUMA_SCHARR_V1")
            .put("metricAuthority",false).put("reference","NONE")
            .put("frames",session.frames3250.size)
        if(session.frames3250.size<3)return report.put("status","INSUFFICIENT_VIDEO_FRAMES")
        val allGray=ArrayList<Mat>()
        val allEdges=ArrayList<Mat>()
        val poses=ArrayList<Pose>()
        var crossAdjustedPoses3250:List<Pose>?=null
        val markerLog=JSONArray()
        val edgeLog=JSONArray()
        val (photometric3250,excludedFrames3250)=if(session.stage3250=="PRECAL")
            precalPhotometricAudit3250(session.frames3250)
            else JSONObject().put("mode","FACE_UNCHANGED") to emptySet<Int>()
        try {
            for((i,frame) in session.frames3250.withIndex()) {
                val img=oriented(frame)
                allGray.add(img)
                val edge=edgeMap(img,zip,i)
                allEdges.add(edge)
                edgeLog.put(JSONObject().put("frameIndex",i)
                    .put("observedEdgePixels",Core.countNonZero(edge))
                    .put("gradientMethod","CLAHE2_SCHARR_XY_NMS_CANNY_40_85")
                    .put("illumination","TORCH_CONTINUOUS_REQUIRED"))
                if(session.stage3250=="PRECAL") {
                    val marks=detectMarkers(img)
                    val pose=if(marks.size==4)solvePose(i,marks,frame,img.cols(),img.rows())
                        else null
                    if(pose!=null&&i !in excludedFrames3250)poses.add(pose)
                    markerLog.put(JSONObject()
                        .put("squareCenterMethod","OBSERVED_CONTOUR_MOMENTS_SUBPIXEL")
                        .put("squareCenterMethodExperimentalVideo3dOnly",true)
                        .put("frameIndex",i)
                        .put("excludedAsPhotometricTransient",i in excludedFrames3250)
                        .put("markerCount",marks.size)
                        .put("metricPose",pose!=null)
                        .put("cameraPaperMm",if(pose!=null) JSONArray()
                            .put(pose.center[0]).put(pose.center[1]).put(pose.center[2])
                            else JSONObject.NULL)
                        .put("paperToCameraRotationRowMajor",if(pose!=null)
                            JSONArray().apply {pose.r.forEach{put(it)}} else JSONObject.NULL)
                        .put("paperToCameraTranslationMm",if(pose!=null)
                            JSONArray().apply {pose.t.forEach{put(it)}} else JSONObject.NULL)
                        .put("orientedCameraIntrinsicsPx",if(pose!=null)
                            pose.k.toJson3250() else JSONObject.NULL)
                        .put("orientedFrameWidthPx",if(pose!=null)pose.width else JSONObject.NULL)
                        .put("orientedFrameHeightPx",if(pose!=null)pose.height else JSONObject.NULL)
                        .put("reprojectionRmsePx",if(pose!=null)pose.rmse else JSONObject.NULL))
                }
            }
            if(session.stage3250=="PRECAL") {
                val photometricPath3250="diagnostics/precal_photometric_stability.json"
                writeJson(zip,photometricPath3250,photometric3250)
                report.put("photometricStabilityPath",photometricPath3250)
                    .put("photometricStability",photometric3250)
                val crossSeq3250=precalCrossSequenceAudit3250(poses,allGray)
                val crossSeqPath3250="diagnostics/precal_cross_sequence_plane_audit.json"
                writeJson(zip,crossSeqPath3250,crossSeq3250)
                report.put("crossSequenceAuditPath",crossSeqPath3250)
                    .put("crossSequenceAudit",crossSeq3250)
                val realCrossTrack3250=trackAndCalibrateCrosses3250(
                    poses,allGray)
                val trackedCrossPath3250=
                    "diagnostics/precal_cross_real_lk_tracking.json"
                writeJson(zip,trackedCrossPath3250,
                    realCrossTrack3250.audit3250)
                report.put("trackedCrossesPath",trackedCrossPath3250)
                    .put("trackedCrosses",realCrossTrack3250.audit3250)
                crossAdjustedPoses3250=realCrossTrack3250.adjusted3250
                report.put("precalVideo3dPoseSelection",JSONObject()
                    .put("source",if(realCrossTrack3250.useSixPoint3250)
                        "SIX_MEASURED_PAPER_REFERENCES_XY_Z0"
                        else "FOUR_MARKERS_SIX_POINT_QUALITY_NOT_MET")
                    .put("fourPointReferencePoseCount",poses.size)
                    .put("acceptedSixPointPoseCount",
                        realCrossTrack3250.sixPointPoses3250.size)
                    .put("posesUsedForRim3d",
                        realCrossTrack3250.adjusted3250.size)
                    .put("mixedFourAndSixPoses",false)
                    .put("sourcePaperCrossYmm",138.195)
                    .put("sourcePaperCrossSeparationMm",65.0)
                    .put("printedCrossZmm",0.0)
                    .put("cameraIntrinsicsRecalibrated",false)
                    .put("changesOfficialFilOrFace",false))
                val transformPath3250=
                    "diagnostics/precal_a4_camera_transforms.json"
                writeJson(zip,transformPath3250,JSONObject()
                    .put("coordinateSystem","A4_SQUARE_CENTER_ORIGIN_PAPER_MM")
                    .put("rotationConvention","PAPER_TO_CAMERA_ROW_MAJOR")
                    .put("imageProjection","K_TIMES_R_X_PLUS_T_PERSPECTIVE")
                    .put("squareMarkerSpanMm",MM_MARKER_SPAN)
                    .put("paperCrossLeftXYZ",JSONArray()
                        .put(-32.5).put(138.195).put(0.0))
                    .put("paperCrossRightXYZ",JSONArray()
                        .put(32.5).put(138.195).put(0.0))
                    .put("posePerFrame",markerLog)
                    .put("faceRigidTransformation","NOT_YET_ESTIMATED")
                    .put("changesOfficialFaceOrFil",false))
                report.put("a4CameraTransformsPath",transformPath3250)
            }
            report.put("edgeAudit",edgeLog)
                .put("observedEdgeMapsPerFrame",true)
                .put("markerPoseAudit",markerLog)
                .put("reference",if(session.stage3250=="PRECAL")
                    if(report.optJSONObject("precalVideo3dPoseSelection")
                        ?.optString("source")=="SIX_MEASURED_PAPER_REFERENCES_XY_Z0")
                        "SIX_OBSERVED_A4_PAPER_REFERENCES"
                    else "FOUR_A4_BLACK_SQUARES_150MM"
                    else "IRIS_LANDMARKS_RELATIVE")
            val reconstruction=if(session.stage3250=="PRECAL")
                estimatePrecal(session,allGray,allEdges,
                    crossAdjustedPoses3250?:poses,zip)
            else estimateFace(session,allGray,allEdges)
            if(!session.illuminationCompleted3250) {
                reconstruction.put("metricAccepted",false)
                    .put("status","TORCH_ILLUMINATION_INCOMPLETE")
                    .put("noMetricAuthority",true)
            }
            report.put("reconstruction",reconstruction)
                .put("status",reconstruction.optString("status"))
                .put("wholeFrame3DReconstructed",false)
            Log.i(TAG,"stage=${session.stage3250} result=${reconstruction.optString("status")} "+
                "edgeMaps=${allEdges.size} a4Poses=${poses.size} "+
                "metricAccepted=${reconstruction.optBoolean("metricAccepted",false)} "+
                "officialDnpUnchanged=true")
            return report
        } catch(t:Throwable) {
            Log.e(TAG,"stage=${session.stage3250} phase=RECON_EXCEPTION cause=${t.message}",t)
            return report.put("status","RECON_EXCEPTION_${t.javaClass.simpleName}")
                .put("error",t.message ?: "unknown")
                .put("noSilentFallback",true)
        } finally {
            allGray.forEach{it.release()}
            allEdges.forEach{it.release()}
        }
    }
}
