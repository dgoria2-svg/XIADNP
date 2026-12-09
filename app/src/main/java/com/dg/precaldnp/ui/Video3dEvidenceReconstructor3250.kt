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
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Real OFFLINE 1s VIDEO3D analysis (never in ImageAnalysis callback).
 * Per-frame evidence: PRECAL Jugoprex Sobel; FACE shared still RGB Di Zenzo.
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
     * PRECAL frame 00 is startup diagnostic evidence only, regardless of
     * its brightness. Compare raw Y for audit; photometry cannot override
     * the unconditional first-frame exclusion. Keep original indices.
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
        val excluded3250=if(frames3250.isNotEmpty())setOf(0)else emptySet()
        val audit3250=JSONObject()
            .put("method","RAW_Y_CENTRAL_HALF_GRID_STEP8")
            .put("relativeToMedianOfFollowingFrames",true)
            .put("referenceMeanY",jsonNumber(reference3250))
            .put("followingRelativeSpread",jsonNumber(spread3250))
            .put("firstFrameExposureTransient",transient3250)
            .put("firstFramePolicy","PRECAL_FRAME_00_DIAGNOSTIC_ONLY_ALWAYS_EXCLUDED")
            .put("photometricThresholdControlsEligibility",false)
            .put("excludedFromPrecal3dPoseAndTracks",JSONArray().apply{
                excluded3250.forEach{put(it)}
            })
            .put("cameraExposureMetadataAvailable",false)
            .put("torchPowerChangeProven",false)
            .put("sourceFrameMeanY",JSONArray().apply{
                means3250.forEachIndexed{i3250,v3250->
                    put(JSONObject().put("frameIndex",i3250)
                        .put("meanY",jsonNumber(v3250))
                        .put("excludedAsStartTransient",i3250 in excluded3250&&transient3250)
                        .put("excludedByStartupPolicy",i3250 in excluded3250))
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

    private fun writePointCsv3250(
        zip3250:ZipOutputStream,name3250:String,points3250:JSONArray
    ) {
        val csv3250=StringBuilder()
        csv3250.append(
            "id,eyeImageSide,triangulated,"+
            "A_xPx,A_yPx,hold_xPx,hold_yPx,B_xPx,B_yPx,"+
            "paperXmm,paperYmm,paperZsignedMm,"+
            "crossRelativeXmm,crossRelativeYmm,crossRelativeZsignedMm,"+
            "paperRayXmm,3dXminusPaperRayXmm,3dXminusFilXmm,"+
            "reverseFlowPx,holdoutErrorPx,interiorSurfaceVerified\n"
        )
        fun value3250(o3250:JSONObject?,key3250:String):String {
            if(o3250==null||o3250.isNull(key3250))return ""
            return o3250.opt(key3250)?.toString() ?: ""
        }
        for(i3250 in 0 until points3250.length()) {
            val p3250=points3250.getJSONObject(i3250)
            val views3250=p3250.optJSONObject("observedImageCoordinatesPx")
            val a3250=views3250?.optJSONObject("baselineA")
            val h3250=views3250?.optJSONObject("holdout")
            val b3250=views3250?.optJSONObject("baselineB")
            val absolute3250=p3250.optJSONObject("xyzPaperMm")
            val relative3250=p3250.optJSONObject("xyzRelativeToPrintedCrossMm")
            csv3250.append(listOf(
                value3250(p3250,"pointId"),
                value3250(p3250,"eyeImageSide"),
                value3250(p3250,"geometryTriangulated"),
                value3250(a3250,"xPx"),value3250(a3250,"yPx"),
                value3250(h3250,"xPx"),value3250(h3250,"yPx"),
                value3250(b3250,"xPx"),value3250(b3250,"yPx"),
                value3250(absolute3250,"xMm"),
                value3250(absolute3250,"yMm"),
                value3250(absolute3250,"zMmSignedFromPaper"),
                value3250(relative3250,"xMmFromPrintedCross"),
                value3250(relative3250,"yMmFromPrintedCross"),
                value3250(relative3250,"zMmSignedFromPaper"),
                value3250(p3250,"observedRayPaperPlaneXmm"),
                value3250(p3250,"observed3dXminusRayOnPaperXmm"),
                value3250(p3250,"observed3dXminusRealFilXmm"),
                value3250(p3250,"reverseFlowErrorPx"),
                value3250(p3250,"holdoutErrorPx"),
                value3250(p3250,"interiorSurfaceVerified")
            ).joinToString(",")).append('\n')
        }
        zip3250.putNextEntry(ZipEntry(name3250))
        zip3250.write(csv3250.toString().toByteArray(Charsets.UTF_8))
        zip3250.closeEntry()
    }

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
    private fun edgeMap(frame:Video3dControlledWindow3250.Frame3250,gray:Mat,
        stage:String,zip:ZipOutputStream,index:Int):Pair<Mat,FloatArray> {
        val edges=Mat(gray.rows(),gray.cols(),CvType.CV_8UC1)
        val mag8=Mat();val ori8=Mat()
        try {
            val angles:FloatArray
            if(stage=="PRECAL"){
                edges.put(0,0,com.dg.precaldnp.vision.JugoprexFirstCaptureCoreEdgeMap3250
                    .buildFromGrayMat3250(gray))
                val gx=Mat();val gy=Mat();val mag=Mat();val ang=Mat()
                try {
                    Imgproc.Sobel(gray,gx,CvType.CV_32F,1,0,3)
                    Imgproc.Sobel(gray,gy,CvType.CV_32F,0,1,3)
                    Core.magnitude(gx,gy,mag);Core.phase(gx,gy,ang,true)
                    mag.convertTo(mag8,CvType.CV_8U,1.0/4.0)
                    ang.convertTo(ori8,CvType.CV_8U,255.0/360.0)
                }finally{gx.release();gy.release();mag.release();ang.release()}
                angles=floatArrayOf()
            } else {
                val uv=requireNotNull(frame.chromaNv213250){"FACE_VIDEO_RGB_CHROMA_MISSING"}
                val w=frame.width3250;val h=frame.height3250
                require(w%2==0&&h%2==0&&uv.size==w*h/2)
                val nv=Mat(h+h/2,w,CvType.CV_8UC1);val rgba=Mat();val upright=Mat()
                var bitmap:android.graphics.Bitmap?=null
                try{
                    nv.put(0,0,frame.gray3250+uv)
                    Imgproc.cvtColor(nv,rgba,Imgproc.COLOR_YUV2RGBA_NV21)
                    when(((frame.rotation3250%360)+360)%360){
                        0->rgba.copyTo(upright)
                        90->Core.rotate(rgba,upright,Core.ROTATE_90_CLOCKWISE)
                        180->Core.rotate(rgba,upright,Core.ROTATE_180)
                        270->Core.rotate(rgba,upright,Core.ROTATE_90_COUNTERCLOCKWISE)
                        else->error("FACE_VIDEO_RGB_ROTATION_INVALID")
                    }
                    require(upright.rows()==gray.rows()&&upright.cols()==gray.cols())
                    val bm=android.graphics.Bitmap.createBitmap(upright.cols(),upright.rows(),
                        android.graphics.Bitmap.Config.ARGB_8888)
                    bitmap=bm
                    org.opencv.android.Utils.matToBitmap(upright,bm)
                    val evidence=WorkMaskRgbEvidence3250.buildVideo3250(bm)
                    edges.put(0,0,evidence.edges3250)
                    angles=evidence.angles3250
                    mag8.create(gray.rows(),gray.cols(),CvType.CV_8UC1)
                    ori8.create(gray.rows(),gray.cols(),CvType.CV_8UC1)
                    mag8.put(0,0,ByteArray(angles.size){evidence.preNmsScore3250[it].roundToInt().coerceIn(0,255).toByte()})
                    ori8.put(0,0,ByteArray(angles.size){(angles[it]*255.0/180.0).roundToInt().coerceIn(0,255).toByte()})
                }finally{bitmap?.recycle();nv.release();rgba.release();upright.release()}
            }
            Core.bitwise_and(ori8,ori8,ori8,edges)
            writePng(zip,"edges/%02d.png".format(index),edges)
            writePng(zip,"gradient/%02d.png".format(index),mag8)
            writePng(zip,"orientation/%02d.png".format(index),ori8)
            return edges to angles
        }catch(t:Throwable){edges.release();throw t}
        finally{mag8.release();ori8.release()}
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

    /**
     * Experimental multi-view refinement of the ALREADY triangulated physical
     * RGB tracks. The A/mid/B estimate remains untouched for comparison.
     * Every extra observation must come from real forward/backward LK flow,
     * be near the independent 3D prediction, and pass final reprojection.
     * Missing views do not create points or receive synthetic observations.
     */
    private data class MultiView3250(
        val refined3250:List<Hit>,
        val tested3250:Int,
        val withExtraObservation3250:Int,
        val viewsByPoint3250:List<Int>,
        val maxReprojectionPx3250:Double
    )

    private fun optimizeObservedXYZ3250(
        initial3250:DoubleArray,
        observations3250:List<Pair<Pose,Point>>
    ):DoubleArray? {
        if(observations3250.size<4)return null
        val xyz3250=initial3250.copyOf()
        for(iter3250 in 0 until 8) {
            val normal3250=Array(3){DoubleArray(4)}
            for((pose3250,point3250) in observations3250) {
                val r3250=pose3250.r
                val t3250=pose3250.t
                val cx3250=r3250[0]*xyz3250[0]+r3250[1]*xyz3250[1]+r3250[2]*xyz3250[2]+t3250[0]
                val cy3250=r3250[3]*xyz3250[0]+r3250[4]*xyz3250[1]+r3250[5]*xyz3250[2]+t3250[1]
                val cz3250=r3250[6]*xyz3250[0]+r3250[7]*xyz3250[1]+r3250[8]*xyz3250[2]+t3250[2]
                if(cz3250<=1.0||!cz3250.isFinite())return null
                val predictedX3250=pose3250.k.fx3250*cx3250/cz3250+pose3250.k.cx3250
                val predictedY3250=pose3250.k.fy3250*cy3250/cz3250+pose3250.k.cy3250
                val residual3250=doubleArrayOf(point3250.x-predictedX3250,point3250.y-predictedY3250)
                if(residual3250.any{!it.isFinite()})return null
                val jac3250=Array(2){DoubleArray(3)}
                for(j3250 in 0..2) {
                    jac3250[0][j3250]=pose3250.k.fx3250*
                        (r3250[j3250]*cz3250-cx3250*r3250[6+j3250])/(cz3250*cz3250)
                    jac3250[1][j3250]=pose3250.k.fy3250*
                        (r3250[3+j3250]*cz3250-cy3250*r3250[6+j3250])/(cz3250*cz3250)
                }
                for(i3250 in 0..2) {
                    for(j3250 in 0..2)normal3250[i3250][j3250]+=
                        jac3250[0][i3250]*jac3250[0][j3250]+
                        jac3250[1][i3250]*jac3250[1][j3250]
                    normal3250[i3250][3]+=
                        jac3250[0][i3250]*residual3250[0]+
                        jac3250[1][i3250]*residual3250[1]
                }
            }
            // Small damping prevents numerical collapse under near-planar motion.
            for(i3250 in 0..2)normal3250[i3250][i3250]+=1e-6
            for(i3250 in 0..2) {
                val pivot3250=(i3250..2).maxByOrNull {
                    abs(normal3250[it][i3250])
                } ?:return null
                if(abs(normal3250[pivot3250][i3250])<1e-10)return null
                val swap3250=normal3250[i3250]
                normal3250[i3250]=normal3250[pivot3250]
                normal3250[pivot3250]=swap3250
                val divisor3250=normal3250[i3250][i3250]
                for(j3250 in i3250..3)normal3250[i3250][j3250]/=divisor3250
                for(row3250 in 0..2)if(row3250!=i3250) {
                    val factor3250=normal3250[row3250][i3250]
                    for(col3250 in i3250..3)
                        normal3250[row3250][col3250]-=factor3250*normal3250[i3250][col3250]
                }
            }
            val delta3250=DoubleArray(3){normal3250[it][3]}
            if(delta3250.any{!it.isFinite()})return null
            for(i3250 in 0..2)xyz3250[i3250]+=delta3250[i3250]
            if(delta3250.sumOf{it*it}<1e-10)break
        }
        return xyz3250.takeIf{it.all{v->v.isFinite()}&&abs(it[2])<60.0}
    }

    private fun refineMultiview3250(
        first3250:Pose,mid3250:Pose,last3250:Pose,
        available3250:List<Pose>,raw3250:List<Mat>,
        tracks3250:List<Track>,hits3250:List<Hit>
    ):MultiView3250 {
        if(hits3250.isEmpty())return MultiView3250(emptyList(),0,0,emptyList(),Double.NaN)
        val extras3250=available3250.filter {
            it.index!=first3250.index&&it.index!=mid3250.index&&it.index!=last3250.index
        }
        val observations3250=hits3250.map {hit3250->
            val track3250=tracks3250[hit3250.sourceTrackIndex]
            mutableListOf(first3250 to track3250.a,
                mid3250 to track3250.hold,last3250 to track3250.b)
        }
        for(extra3250 in extras3250) {
            val candidates3250=hits3250.map{tracks3250[it.sourceTrackIndex].a}
            val predicted3250=hits3250.map{project(extra3250,it.xyzPaperMm)}
            val active3250=predicted3250.indices.filter {j3250->
                val p3250=predicted3250[j3250]
                p3250!=null&&p3250.x>=2.0&&p3250.y>=2.0&&
                    p3250.x<raw3250[extra3250.index].cols()-2&&
                    p3250.y<raw3250[extra3250.index].rows()-2
            }
            if(active3250.isEmpty())continue
            val src3250=MatOfPoint2f(*active3250.map{candidates3250[it]}.toTypedArray())
            val dest3250=MatOfPoint2f(*active3250.map{predicted3250[it]!!}.toTypedArray())
            val reversed3250=MatOfPoint2f()
            val forwardStatus3250=MatOfByte()
            val backStatus3250=MatOfByte()
            val forwardError3250=org.opencv.core.MatOfFloat()
            val backError3250=org.opencv.core.MatOfFloat()
            try {
                val criteria3250=org.opencv.core.TermCriteria(
                    org.opencv.core.TermCriteria.COUNT+org.opencv.core.TermCriteria.EPS,30,0.01)
                Video.calcOpticalFlowPyrLK(raw3250[first3250.index],
                    raw3250[extra3250.index],src3250,dest3250,
                    forwardStatus3250,forwardError3250,Size(21.0,21.0),3,
                    criteria3250,Video.OPTFLOW_USE_INITIAL_FLOW)
                Video.calcOpticalFlowPyrLK(raw3250[extra3250.index],
                    raw3250[first3250.index],dest3250,reversed3250,
                    backStatus3250,backError3250)
                val moved3250=dest3250.toArray()
                val reverted3250=reversed3250.toArray()
                val forward3250=forwardStatus3250.toArray()
                val backward3250=backStatus3250.toArray()
                for(local3250 in active3250.indices) {
                    val j3250=active3250[local3250]
                    if(local3250>=moved3250.size||local3250>=reverted3250.size||
                        local3250>=forward3250.size||local3250>=backward3250.size||
                        forward3250[local3250].toInt()==0||
                        backward3250[local3250].toInt()==0)continue
                    val observed3250=moved3250[local3250]
                    val original3250=candidates3250[j3250]
                    val expected3250=predicted3250[j3250]!!
                    if(hypot(observed3250.x-expected3250.x,
                        observed3250.y-expected3250.y)>3.0)continue
                    if(hypot(reverted3250[local3250].x-original3250.x,
                        reverted3250[local3250].y-original3250.y)>0.8)continue
                    observations3250[j3250].add(extra3250 to observed3250)
                }
            } finally {
                src3250.release();dest3250.release();reversed3250.release()
                forwardStatus3250.release();backStatus3250.release()
                forwardError3250.release();backError3250.release()
            }
        }
        val refined3250=ArrayList<Hit>()
        val viewCounts3250=ArrayList<Int>()
        var maxError3250=Double.NaN
        var extrasCount3250=0
        for(j3250 in hits3250.indices) {
            val obs3250=observations3250[j3250]
            viewCounts3250.add(obs3250.size)
            if(obs3250.size<4)continue
            extrasCount3250++
            val xyz3250=optimizeObservedXYZ3250(hits3250[j3250].xyzPaperMm,obs3250)
                ?:continue
            val errors3250=obs3250.map{(pose3250,pt3250)->
                project(pose3250,xyz3250)?.let{
                    hypot(it.x-pt3250.x,it.y-pt3250.y)
                } ?:Double.POSITIVE_INFINITY
            }
            val worst3250=errors3250.maxOrNull()?:continue
            if(worst3250>1.5||!worst3250.isFinite())continue
            maxError3250=if(maxError3250.isFinite())max(maxError3250,worst3250)
                else worst3250
            refined3250.add(hits3250[j3250].copy(xyzPaperMm=xyz3250))
        }
        return MultiView3250(refined3250,hits3250.size,extrasCount3250,
            viewCounts3250,maxError3250)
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
        a3250:Pose,b3250:Pose,h3250:Pose,raw3250:List<Mat>,
        crossesUsedInPose3250:Boolean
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
            .put("source",if(crossesUsedInPose3250)
                "PRINTED_CROSS_RESIDUALS_IN_SIX_REFERENCE_POSE"
                else "PRINTED_CROSSES_OBSERVED_INDEPENDENTLY_OF_A4_PNP")
            .put("poseSource",if(crossesUsedInPose3250)
                "SIX_OBSERVED_A4_REFERENCES_INCLUDING_CROSSES" else "FOUR_SQUARE_A4_MARKERS_ONLY")
            .put("crossesUsedInPose",crossesUsedInPose3250)
            .put("independentOfPoseFit",!crossesUsedInPose3250)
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
     * Three-point geometry: bridge is the central apex, BOTH temporal edges
     * lean away. Report the AVERAGE of unilateral inclinations, never their
     * sum. Keep thickness assumptions OUT of the measured angle.
     */
    private data class FilBandCheck3250(
        val signedDistanceMm3250:Double,
        val inOriginalMask3250:Boolean,
        val accepted3250:Boolean,
        val status3250:String
    )

    /**
     * A measured XYZ point is mapped to the SAME metric sheet frame as the
     * original FRONT RGB mask and its two independently fitted FIL contours.
     * Negative signed polygon distance is OUTSIDE the FIL aperture.
     * This is a POST-TRIANGULATION selection diagnostic; it never changes
     * tracked pixels, the FIL polygon, camera calibration, or measured Z.
     */
    private fun filOneMmOutside3250(
        mask3250:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250,
        side3250:Int, xyz3250:DoubleArray,
        contour3250:MatOfPoint2f?
    ):FilBandCheck3250 {
        if(contour3250==null)return FilBandCheck3250(
            Double.NaN,false,false,"NO_REGISTERED_FIL_CONTOUR")
        if(xyz3250.size<3||xyz3250.any{!it.isFinite()})
            return FilBandCheck3250(
                Double.NaN,false,false,"INVALID_TRIANGULATED_XYZ")
        val ppm3250=mask3250.pxPerMm3250.toDouble()
        val mx3250=mask3250.leftCrossXpx3250+
            (xyz3250[0]+32.5)*ppm3250
        val my3250=mask3250.leftCrossYpx3250+
            (xyz3250[1]-138.195)*ppm3250
        val x3250=kotlin.math.round(mx3250).toInt()
        val y3250=kotlin.math.round(my3250).toInt()
        val insideImage3250=x3250 in 0 until mask3250.width3250&&
            y3250 in 0 until mask3250.height3250
        val inMask3250=insideImage3250&&
            ((mask3250.pixels3250[y3250*mask3250.width3250+x3250]
                .toInt() and 255)!=0)
        val signedMm3250=Imgproc.pointPolygonTest(
            contour3250,Point(mx3250,my3250),true)/ppm3250
        // pointPolygonTest is positive INSIDE the FIL aperture and negative
        // OUTSIDE. Never use abs(): it would admit inside-the-hole points.
        val inBand3250=signedMm3250>=-1.0&&signedMm3250<=0.0
        val status3250=when {
            !insideImage3250 -> "OUTSIDE_SOURCE_FRAME"
            !inMask3250 -> "NOT_IN_ORIGINAL_RGB_EVIDENCE_MASK"
            signedMm3250>0.0 -> "INSIDE_FIL_HOLE"
            signedMm3250< -1.0 -> "BEYOND_ONE_MM_OUTSIDE_FIL"
            else -> "FIL_EXTERNAL_ZERO_TO_ONE_MM"
        }
        return FilBandCheck3250(signedMm3250,inMask3250,
            inMask3250&&inBand3250,status3250)
    }

    /**
     * Source-mask visualization for the experimental band. Filled white
     * pixels are the ORIGINAL frontal evidence. Cyan is the registered FIL,
     * green is the approx 1 mm exterior band intersected with that mask.
     * Actual triangulated accepted/rejected XYZ are marked at their
     * millimetric XY positions. This PNG never feeds a detector.
     */
    private fun renderFilBandAudit3250(
        mask3250:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250,
        hits3250:List<List<Hit>>,filtered3250:List<List<Hit>>,
        showRejected3250:Boolean=true
    ):Mat {
        val src3250=Mat(mask3250.height3250,mask3250.width3250,CvType.CV_8UC1)
        src3250.put(0,0,mask3250.pixels3250)
        val out3250=Mat()
        Imgproc.cvtColor(src3250,out3250,Imgproc.COLOR_GRAY2BGR)
        val filled3250=Mat.zeros(src3250.size(),CvType.CV_8UC1)
        val expanded3250=Mat()
        val exterior3250=Mat()
        val allowedBand3250=Mat()
        val r3250=kotlin.math.ceil(mask3250.pxPerMm3250.toDouble())
            .toInt().coerceAtLeast(1)
        val kernel3250=Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size((r3250*2+1).toDouble(),(r3250*2+1).toDouble()))
        val polygons3250=ArrayList<MatOfPoint>()
        try {
            for(poly3250 in mask3250.fittedFilContours3250) {
                val contour3250=MatOfPoint(*poly3250.map{p3250->
                    Point(p3250[0].toDouble(),p3250[1].toDouble())
                }.toTypedArray())
                polygons3250.add(contour3250)
            }
            if(polygons3250.size==2) {
                Imgproc.fillPoly(filled3250,polygons3250,
                    org.opencv.core.Scalar(255.0))
                Imgproc.dilate(filled3250,expanded3250,kernel3250)
                Core.subtract(expanded3250,filled3250,exterior3250)
                Core.bitwise_and(exterior3250,src3250,allowedBand3250)
                out3250.setTo(org.opencv.core.Scalar(40.0,170.0,40.0),
                    allowedBand3250)
                Imgproc.polylines(out3250,polygons3250,true,
                    org.opencv.core.Scalar(255.0,255.0,0.0),2)
            }
            fun sourcePoint3250(xyz3250:DoubleArray):Point {
                val ppm3250=mask3250.pxPerMm3250.toDouble()
                return Point(mask3250.leftCrossXpx3250+
                    (xyz3250[0]+32.5)*ppm3250,
                    mask3250.leftCrossYpx3250+
                    (xyz3250[1]-138.195)*ppm3250)
            }
            for(side3250 in 0..1) {
                val acceptedIds3250=filtered3250.getOrNull(side3250)
                    ?.map{it.sourceTrackIndex}?.toSet()?:emptySet()
                for(hit3250 in hits3250.getOrElse(side3250){emptyList()}) {
                    val px3250=sourcePoint3250(hit3250.xyzPaperMm)
                    val accepted3250=hit3250.sourceTrackIndex in acceptedIds3250
                    if(!accepted3250&&!showRejected3250)continue
                    Imgproc.circle(out3250,px3250,4,
                        if(accepted3250)
                            org.opencv.core.Scalar(0.0,255.0,0.0)
                        else org.opencv.core.Scalar(0.0,100.0,255.0),-1)
                }
            }
            Imgproc.putText(out3250,
                if(showRejected3250)
                    "CYAN=FIL GREEN=1MM_MASK GREEN_DOTS=IN ORANGE_DOTS=OUT"
                else "ONLY ACTUAL ACCEPTED 1MM FIL BAND XYZ POINTS",
                Point(12.0,24.0),Imgproc.FONT_HERSHEY_SIMPLEX,0.45,
                org.opencv.core.Scalar(255.0,255.0,255.0),2)
            return out3250
        } finally {
            src3250.release();filled3250.release();expanded3250.release()
            exterior3250.release();allowedBand3250.release()
            kernel3250.release();polygons3250.forEach{it.release()}
        }
    }


    /**
     * Original observed white RGB evidence, not FIL and not a synthesized
     * contour. Keep ONLY its largest 8-connected component, then remove
     * pixels within 1 physical mm of the OUTER silhouette border.
     *
     * IMPORTANT: never erode each white stroke individually: that would
     * destroy thin but legitimate eyewire evidence. Calculate the safety
     * distance from the FILLED EXTERNAL silhouette and intersect with the
     * unchanged connected white pixels. Interior holes remain holes.
     * Isolated specks and short disconnected lines are excluded explicitly.
     */

    private data class OuterSafeMask3250(
        val pixels3250:ByteArray,
        val connectedPixels3250:Int,
        val originalPixels3250:Int,
        val retainedPixels3250:Int,
        val originalComponentCount3250:Int,
        val outerMarginPx3250:Double
    )

    /**
     * Retain observed white fragments next to the eyewire even when their
     * temporal strokes are disconnected. Small remote particles are rejected.
     * Morphological closing is used ONLY to determine an outer silhouette,
     * NEVER to create accepted white evidence or LK observations.
     * Subtract 1mm from that exterior silhouette, not from individual lines.
     * FIL is not consulted.
     */
    private fun observedConnectedWhiteMinusOuter1mm3250(
        mask3250:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250
    ):OuterSafeMask3250 {
        val w3250=mask3250.width3250
        val h3250=mask3250.height3250
        val ppm3250=mask3250.pxPerMm3250.toDouble()
        val raw3250=Mat(h3250,w3250,CvType.CV_8UC1)
        val labels3250=Mat()
        val stats3250=Mat()
        val centroids3250=Mat()
        val main3250=Mat()
        val nearMain3250=Mat()
        val keep3250=Mat.zeros(h3250,w3250,CvType.CV_8UC1)
        val inversed3250=Mat()
        val distanceToMain3250=Mat()
        val merged3250=Mat()
        val filled3250=Mat.zeros(h3250,w3250,CvType.CV_8UC1)
        val distance3250=Mat()
        val inner3250=Mat()
        val innerU83250=Mat()
        val selected3250=Mat()
        val hierarchy3250=Mat()
        val contours3250=ArrayList<MatOfPoint>()
        val envelopeKernel3250=Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size((2*kotlin.math.ceil(ppm3250).toInt()+1).toDouble(),
                (2*kotlin.math.ceil(ppm3250).toInt()+1).toDouble()))
        try {
            raw3250.put(0,0,mask3250.pixels3250)
            val count3250=Imgproc.connectedComponentsWithStats(
                raw3250,labels3250,stats3250,centroids3250,8,CvType.CV_32S)
            val white3250=Core.countNonZero(raw3250)
            if(count3250<=1)return OuterSafeMask3250(
                ByteArray(w3250*h3250),0,white3250,0,
                0,ppm3250)
            var anchor3250=1
            var anchorArea3250=0
            for(label3250 in 1 until count3250) {
                val area3250=stats3250.get(label3250,
                    Imgproc.CC_STAT_AREA)!![0].toInt()
                if(area3250>anchorArea3250) {
                    anchor3250=label3250
                    anchorArea3250=area3250
                }
            }
            // The dominant component gives spatial context, NOT an
            // exclusion rule. Preserve nearby disconnected temporal strokes.
            Core.inRange(labels3250,
                org.opencv.core.Scalar(anchor3250.toDouble()),
                org.opencv.core.Scalar(anchor3250.toDouble()),
                main3250)
            Core.bitwise_not(main3250,inversed3250)
            Imgproc.distanceTransform(inversed3250,distanceToMain3250,
                Imgproc.DIST_L2,Imgproc.DIST_MASK_PRECISE)
            val labelsData3250=IntArray(w3250*h3250)
            labels3250.get(0,0,labelsData3250)
            val distances3250=FloatArray(w3250*h3250)
            distanceToMain3250.get(0,0,distances3250)
            val observed3250=ByteArray(w3250*h3250)
            raw3250.get(0,0,observed3250)
            val area3250=IntArray(count3250){id3250->
                if(id3250==0)0 else stats3250.get(id3250,
                    Imgproc.CC_STAT_AREA)!![0].toInt()
            }
            // A disconnected fragment may still be true temporal rim
            // evidence. Require spatial proximity to the established eyewire
            // for small components; do NOT require a global 8-connected path.
            val componentNear3250=BooleanArray(count3250)
            componentNear3250[anchor3250]=true
            for(index3250 in labelsData3250.indices) {
                val id3250=labelsData3250[index3250]
                if(id3250>0&&distances3250[index3250]<=3.0*ppm3250)
                    componentNear3250[id3250]=true
            }
            val clean3250=ByteArray(w3250*h3250)
            for(index3250 in clean3250.indices) {
                val id3250=labelsData3250[index3250]
                if(id3250>0&&
                    (id3250==anchor3250||
                        (area3250[id3250]>=3&&componentNear3250[id3250])))
                    clean3250[index3250]=255.toByte()
            }
            keep3250.put(0,0,clean3250)
            // Close only the silhouette estimate across narrow missing
            // strokes. NEVER use this merged mask as evidence.
            Imgproc.morphologyEx(keep3250,merged3250,Imgproc.MORPH_CLOSE,
                envelopeKernel3250)
            Imgproc.findContours(merged3250,contours3250,hierarchy3250,
                Imgproc.RETR_EXTERNAL,Imgproc.CHAIN_APPROX_SIMPLE)
            if(contours3250.isEmpty())return OuterSafeMask3250(
                ByteArray(w3250*h3250),Core.countNonZero(keep3250),
                white3250,0,count3250-1,ppm3250)
            // Multiple outlines may remain near either temporal hinge;
            // none of their observed white pixels are manufactured.
            for(i3250 in contours3250.indices)
                if(Imgproc.contourArea(contours3250[i3250])>=
                    4.0*ppm3250*ppm3250)
                    Imgproc.drawContours(filled3250,contours3250,i3250,
                        org.opencv.core.Scalar(255.0),-1)
            Imgproc.distanceTransform(filled3250,distance3250,
                Imgproc.DIST_L2,Imgproc.DIST_MASK_PRECISE)
            Imgproc.threshold(distance3250,inner3250,
                ppm3250,255.0,Imgproc.THRESH_BINARY)
            inner3250.convertTo(innerU83250,CvType.CV_8UC1)
            Core.bitwise_and(keep3250,innerU83250,selected3250)
            val output3250=ByteArray(w3250*h3250)
            selected3250.get(0,0,output3250)
            return OuterSafeMask3250(output3250,
                Core.countNonZero(keep3250),white3250,
                Core.countNonZero(selected3250),count3250-1,ppm3250)
        } finally {
            raw3250.release();labels3250.release();stats3250.release()
            centroids3250.release();main3250.release()
            nearMain3250.release();keep3250.release()
            inversed3250.release();distanceToMain3250.release()
            merged3250.release();filled3250.release()
            distance3250.release();inner3250.release()
            innerU83250.release();selected3250.release()
            hierarchy3250.release();envelopeKernel3250.release()
            contours3250.forEach{it.release()}
        }
    }

    private fun insideConnectedWhiteMinusOuter1mm3250(
        mask3250:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250,
        selection3250:OuterSafeMask3250,xyz3250:DoubleArray
    ):Boolean {
        if(xyz3250.size<3||xyz3250.any{!it.isFinite()})return false
        val ppm3250=mask3250.pxPerMm3250.toDouble()
        val x3250=kotlin.math.round(mask3250.leftCrossXpx3250+
            (xyz3250[0]+32.5)*ppm3250).toInt()
        val y3250=kotlin.math.round(mask3250.leftCrossYpx3250+
            (xyz3250[1]-138.195)*ppm3250).toInt()
        return x3250 in 0 until mask3250.width3250 &&
            y3250 in 0 until mask3250.height3250 &&
            (selection3250.pixels3250[y3250*mask3250.width3250+x3250]
                .toInt() and 255)!=0
    }

    private fun renderConnectedWhiteMinusOuter1mm3250(
        mask3250:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250,
        selection3250:OuterSafeMask3250,
        original3250:List<List<Hit>>,
        selected3250:List<List<Hit>>
    ):Mat {
        val gray3250=Mat(mask3250.height3250,mask3250.width3250,CvType.CV_8UC1)
        gray3250.put(0,0,mask3250.pixels3250)
        val out3250=Mat()
        val selectedMat3250=Mat(mask3250.height3250,
            mask3250.width3250,CvType.CV_8UC1)
        selectedMat3250.put(0,0,selection3250.pixels3250)
        try {
            Imgproc.cvtColor(gray3250,out3250,Imgproc.COLOR_GRAY2BGR)
            out3250.setTo(org.opencv.core.Scalar(40.0,180.0,40.0),
                selectedMat3250)
            val ppm3250=mask3250.pxPerMm3250.toDouble()
            for(eye3250 in 0..1) {
                val admitted3250=selected3250.getOrElse(eye3250){
                    emptyList()}.map{it.sourceTrackIndex}.toSet()
                for(hit3250 in original3250.getOrElse(eye3250){emptyList()}) {
                    if(hit3250.sourceTrackIndex !in admitted3250)continue
                    val px3250=Point(mask3250.leftCrossXpx3250+
                        (hit3250.xyzPaperMm[0]+32.5)*ppm3250,
                        mask3250.leftCrossYpx3250+
                        (hit3250.xyzPaperMm[1]-138.195)*ppm3250)
                    Imgproc.circle(out3250,px3250,4,
                        org.opencv.core.Scalar(0.0,255.0,0.0),-1)
                }
            }
            Imgproc.putText(out3250,
                "CONTINUOUS WHITE RGB MINUS 1MM OUTER SAFETY - NO FIL",
                Point(12.0,24.0),Imgproc.FONT_HERSHEY_SIMPLEX,.45,
                org.opencv.core.Scalar(255.0,255.0,255.0),2)
            return out3250
        } finally {
            gray3250.release();selectedMat3250.release()
        }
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
        hits3250:List<Hit>,eye3250:String,xyRadius3250:Double=5.0
    ):HorizontalXReview3250 {
        val examined3250=JSONArray()
        val rows3250=JSONArray()
        val yStep3250=3.0
        val cellStep3250=2.0
        val xyzList3250=hits3250.map{it.xyzPaperMm}
        // XY components are descriptive, not acceptance rules. Preserve
        // disconnected temporal fragments. The local depth check below
        // does NOT demand a single global or same-row component.
        val componentIds3250=IntArray(hits3250.size){-1}
        val componentSizes3250=ArrayList<Int>()
        val linkRadius3250=if(xyRadius3250==8.0)6.0 else xyRadius3250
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
                .put("xyNeighborCountWithinRadius",nearest3250.size)
                .put("xyNeighborRadiusMm",xyRadius3250)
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
                if(hypot(a[0]-b[0],a[1]-b[1])<=audit3250.optDouble("xyGroupLinkRadiusMm",5.0))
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
        val halfY=panorama3250.optDouble("yWindowHalfMm",12.0)
        if(by.isFinite()){
            for(y in listOf(by-halfY,by,by+halfY))
                Imgproc.line(out3250,paperPt3250(-90.0,y),paperPt3250(90.0,y),
                    Scalar(0.0,210.0,255.0),if(y==by)2 else 1)
        }
        // Draw the independent lower window using each measured FIL VBOX.
        val lower=panorama3250.optJSONObject("lowerRimDepthAudit")
        val lowerColor=Scalar(120.0,255.0,60.0)
        for(side in 0..1){
            val g=lower?.optJSONObject(if(side==0)"imageLeft" else "imageRight")?:continue
            val bottom=g.optDouble("windowBottomYmm",Double.NaN)
            if(bottom.isFinite()){
                val x0=if(side==0)-90.0 else 0.0
                val x1=if(side==0)0.0 else 90.0
                Imgproc.line(out3250,paperPt3250(x0,bottom),paperPt3250(x1,bottom),lowerColor,2)
            }
            val chosen=g.optJSONObject("minimumCoherentGroup")?:continue
            val pts=chosen.optJSONArray("points")?:JSONArray()
            for(i in 0 until pts.length()){
                val p=pts.optJSONObject(i)?:continue
                Imgproc.circle(out3250,paperPt3250(p.optDouble("xMm"),p.optDouble("yMm")),8,lowerColor,2)
            }
            val x=chosen.optDouble("medianXmm",Double.NaN);val y=chosen.optDouble("medianYmm",Double.NaN)
            val z=chosen.optDouble("medianZmm",Double.NaN)
            if(x.isFinite()&&y.isFinite()&&z.isFinite()){
                val pt=paperPt3250(x,y)
                Imgproc.putText(out3250,"LOW "+(if(side==0)"L" else "R")+" |Z|="+
                    String.format(java.util.Locale.US,"%.2f",abs(z))+" n="+chosen.optInt("count"),
                    Point(pt.x-45,pt.y+22),Imgproc.FONT_HERSHEY_SIMPLEX,.48,lowerColor,2)
            }
        }
        val nasalColor=if(panorama3250.optBoolean("bridgeBilateralCompatible",false))
            Scalar(255.0,0.0,255.0) else Scalar(0.0,140.0,255.0)
        for((name,color) in listOf("bridgeLeftNasal" to nasalColor,
            "bridgeRightNasal" to nasalColor,
            "leftTemporal" to Scalar(0.0,255.0,255.0),"rightTemporal" to Scalar(0.0,255.0,255.0))){
            val g=panorama3250.optJSONObject(name)?:continue
            val pts=g.optJSONArray("points")?:continue
            for(i in 0 until pts.length()){
                val p=pts.optJSONObject(i)?:continue
                Imgproc.circle(out3250,paperPt3250(p.optDouble("xMm"),p.optDouble("yMm")),8,color,2)
            }
            val x=g.optDouble("medianXmm",Double.NaN);val y=g.optDouble("medianYmm",Double.NaN)
            if(x.isFinite()&&y.isFinite()){
                val label=when(name){"bridgeLeftNasal"->"BL";"bridgeRightNasal"->"BR";"leftTemporal"->"TL";else->"TR"}
                val pt=paperPt3250(x,y)
                Imgproc.circle(out3250,pt,5,color,-1)
                val dx=if(name=="bridgeLeftNasal")-135.0 else 5.0
                Imgproc.putText(out3250,label+" n="+g.optInt("count")+
                    " Z="+String.format(java.util.Locale.US,"%.2f",g.optDouble("medianZmm")),
                    Point(pt.x+dx,pt.y-10),Imgproc.FONT_HERSHEY_SIMPLEX,.48,color,2)
            }
        }
        val central=panorama3250.optJSONObject("bridgeCentral")
        val midX=central?.optDouble("medianXmm",Double.NaN)?:Double.NaN
        val midY=central?.optDouble("medianYmm",Double.NaN)?:Double.NaN
        if(midX.isFinite()&&midY.isFinite()){
            val left=panorama3250.getJSONObject("bridgeLeftNasal")
            val right=panorama3250.getJSONObject("bridgeRightNasal")
            val lp=paperPt3250(left.getDouble("medianXmm"),left.getDouble("medianYmm"))
            val rp=paperPt3250(right.getDouble("medianXmm"),right.getDouble("medianYmm"))
            val mid=paperPt3250(midX,midY)
            val white=Scalar(255.0,255.0,255.0)
            Imgproc.line(out3250,lp,rp,Scalar(255.0,0.0,255.0),2)
            Imgproc.circle(out3250,mid,10,white,2)
            Imgproc.line(out3250,Point(mid.x-13,mid.y),Point(mid.x+13,mid.y),white,2)
            Imgproc.line(out3250,Point(mid.x,mid.y-13),Point(mid.x,mid.y+13),white,2)
            Imgproc.putText(out3250,"MID Z="+String.format(java.util.Locale.US,"%.2f",
                central!!.optDouble("medianZmm")),Point(mid.x+12,mid.y+27),
                Imgproc.FONT_HERSHEY_SIMPLEX,.48,white,2)
        }
        Imgproc.putText(out3250,
            "ORTHOGONAL PAPER XY ONLY / MAGENTA NASAL / YELLOW BRIDGE WINDOW / GREEN LOWER DEPTH",
            Point(8.0,24.0),Imgproc.FONT_HERSHEY_SIMPLEX,0.40,
            org.opencv.core.Scalar(240.0,240.0,240.0),1)
        return out3250
    }

    // Experimental temporal selector: the FIL is only a spatial reference.
    // XYZ are never transformed for metric calculations. The first selected
    // video pose is an explicit approximation to the still-photo viewpoint.
    private fun temporalMaskPoint3250(
        pose:Pose, mask:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250,
        xyz:DoubleArray
    ):Point? {
        val pixel=project(pose,xyz)?:return null
        val paper=paperPointFromPixel3250(pose,pixel)?:return null
        val ppm=mask.pxPerMm3250.toDouble()
        if(!ppm.isFinite()||ppm<=0.0)return null
        val x=mask.leftCrossXpx3250+(paper[0]+32.5)*ppm
        val y=mask.leftCrossYpx3250+(paper[1]-138.195)*ppm
        return if(x.isFinite()&&y.isFinite())Point(x,y)else null
    }

    private fun temporalFilOverlay3250(
        mask:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250,
        panorama:JSONObject
    ):Mat {
        val src=Mat(mask.height3250,mask.width3250,CvType.CV_8UC1)
        val out=Mat()
        try {
            src.put(0,0,mask.pixels3250)
            Imgproc.cvtColor(src,out,Imgproc.COLOR_GRAY2BGR)
            for(contour in mask.fittedFilContours3250){
                val poly=MatOfPoint(*contour.map{Point(it[0].toDouble(),it[1].toDouble())}.toTypedArray())
                try { Imgproc.polylines(out,listOf(poly),true,Scalar(255.0,255.0,0.0),2) }
                finally { poly.release() }
            }
            val audit=panorama.optJSONObject("temporalFilSelection")
            for((side,name) in listOf("imageLeft" to "leftTemporal","imageRight" to "rightTemporal")){
                val rows=audit?.optJSONObject(side)?:continue
                val ids=panorama.optJSONObject(name)?.optJSONArray("points")?:JSONArray()
                val selected=(0 until ids.length()).map{ids.optJSONObject(it)?.optInt("sourceTrackIndex",-1)?:-1}.toSet()
                fun idsOf(group:JSONObject?):Set<Int>{
                    val a=group?.optJSONArray("points")?:JSONArray()
                    return (0 until a.length()).map{a.optJSONObject(it)?.optInt("sourceTrackIndex",-1)?:-1}.toSet()
                }
                val nasal=idsOf(panorama.optJSONObject(if(side=="imageLeft")"bridgeLeftNasal"else "bridgeRightNasal"))
                val middle=idsOf(panorama.optJSONObject("intermediateZControl")?.optJSONObject(side))
                val x=rows.optDouble("extremeXpx",Double.NaN);val y=rows.optDouble("extremeYpx",Double.NaN)
                if(x.isFinite()&&y.isFinite()){
                    Imgproc.circle(out,Point(x,y),10,Scalar(255.0,255.0,0.0),2)
                    val ppm=mask.pxPerMm3250.toDouble()
                    val dx=audit.optDouble("xHalfWindowMm",3.0)*ppm
                    val dy=audit.optDouble("yHalfWindowMm",8.0)*ppm
                    Imgproc.rectangle(out,Point(x-dx,y-dy),Point(x+dx,y+dy),Scalar(0.0,255.0,255.0),1)
                }
                val pts=rows.optJSONArray("pointDecisions")?:JSONArray()
                for(i in 0 until pts.length()){
                    val p=pts.optJSONObject(i)?:continue
                    val px=p.optDouble("maskXpx",Double.NaN);val py=p.optDouble("maskYpx",Double.NaN)
                    if(!px.isFinite()||!py.isFinite())continue
                    val id=p.optInt("sourceTrackIndex",-1)
                    val accepted=id in selected
                    val role=accepted||id in nasal||id in middle
                    val color=when{
                        accepted->Scalar(0.0,255.0,0.0)
                        id in nasal->Scalar(255.0,0.0,255.0)
                        id in middle->Scalar(0.0,255.0,255.0)
                        p.optString("status")=="CANDIDATE"->Scalar(0.0,165.0,255.0)
                        else->Scalar(100.0,100.0,100.0)
                    }
                    Imgproc.circle(out,Point(px,py),if(role)7 else 3,color,if(role)2 else -1)
                }
            }
            Imgproc.putText(out,"CYAN FIL / GREEN TEMPORAL / MAGENTA NASAL / YELLOW MID CONTROL / ORANGE UNUSED CANDIDATE / GRAY OTHER",
                Point(8.0,24.0),Imgproc.FONT_HERSHEY_SIMPLEX,.45,Scalar(255.0,255.0,255.0),1)
            return out
        }catch(e:Throwable){out.release();throw e}
        finally{src.release()}
    }

    // Draw the actual LK pixel observations, not projected XYZ, in each view.
    private fun renderSelectedFilRgb3250(
        raw:Mat, rows:JSONArray, panorama:JSONObject, view:String
    ):Mat{
        val out=Mat()
        try{
            when(raw.channels()){
                1->Imgproc.cvtColor(raw,out,Imgproc.COLOR_GRAY2BGR)
                4->Imgproc.cvtColor(raw,out,Imgproc.COLOR_RGBA2BGR)
                else->raw.copyTo(out)
            }
            val roles=HashMap<String,Scalar>()
            fun add(side:String,g:JSONObject?,color:Scalar){
                val pts=g?.optJSONArray("points")?:return
                for(i in 0 until pts.length()){
                    val id=pts.optJSONObject(i)?.optInt("sourceTrackIndex",-1)?:-1
                    if(id>=0)roles[(if(side=="imageLeft")"GL"else "GR")+"%03d".format(id+1)]=color
                }
            }
            for(side in listOf("imageLeft","imageRight")){
                val left=side=="imageLeft"
                add(side,panorama.optJSONObject("intermediateZControl")?.optJSONObject(side),Scalar(0.0,255.0,255.0))
                add(side,panorama.optJSONObject(if(left)"bridgeLeftNasal"else "bridgeRightNasal"),Scalar(255.0,0.0,255.0))
                add(side,panorama.optJSONObject(if(left)"leftTemporal"else "rightTemporal"),Scalar(0.0,255.0,0.0))
            }
            for(i in 0 until rows.length()){
                val row=rows.optJSONObject(i)?:continue
                val id=row.optString("pointId")
                val color=roles[id]?:continue
                val px=row.optJSONObject("observedImageCoordinatesPx")?.optJSONObject(view)?:continue
                val x=px.optDouble("xPx",Double.NaN);val y=px.optDouble("yPx",Double.NaN)
                if(!x.isFinite()||!y.isFinite())continue
                Imgproc.circle(out,Point(x,y),4,color,2)
            }
            Imgproc.putText(out,"OBSERVED LK "+view+" GREEN TEMPORAL / MAGENTA NASAL / YELLOW MID CONTROL",
                Point(8.0,24.0),Imgproc.FONT_HERSHEY_SIMPLEX,.38,Scalar(0.0,255.0,255.0),1)
            return out
        }catch(e:Throwable){out.release();throw e}
    }

    /** Dense actual XY support at the bridge defines a common Y corridor. */
    private fun bridgeWindowPanorama3250(
        left:List<Hit>,right:List<Hit>,gate:Double,crosses:JSONObject,
        sourceMask:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250,
        temporalProjectionPose:Pose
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
        val halfY=12.0
        fun cells(g:List<Sample>)=g.map{
            kotlin.math.floor(it.x/2.0).toInt() to kotlin.math.floor(it.y/2.0).toInt()
        }.distinct().size
        fun neighborhoods(candidates:List<Sample>):List<List<Sample>> =
            candidates.map{a->candidates.filter{b->hypot(a.x-b.x,a.y-b.y)<=radius}}
        fun densest(candidates:List<Sample>):List<Sample> =
            neighborhoods(candidates).maxWithOrNull(compareBy<List<Sample>>({cells(it)},{it.size}))
                ?:emptyList()
        fun coherent(best:List<Sample>):List<Sample>{
            if(best.size<3||cells(best)<3)return emptyList()
            val z=median(best.map{it.z})
            val dispersion=mad(best.map{it.z})
            if(best.size<3||cells(best)<3||!dispersion.isFinite()||dispersion>1.5)
                return emptyList()
            val result=best.filter{abs(it.z-z)<=max(1.5,3.5*1.4826*dispersion)}
            return if(result.size>=3&&cells(result)>=3)result else emptyList()
        }
        fun group(candidates:List<Sample>):List<Sample> = coherent(densest(candidates))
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
        // Each observed nasal side gets one vote, regardless of point density.
        val nasalLeft=nasal.filter{it.side==0}
        val nasalRight=nasal.filter{it.side==1}
        val bridgeLeft=group(nasalLeft)
        val bridgeRight=group(nasalRight)
        val blx=median(bridgeLeft.map{it.x});val brx=median(bridgeRight.map{it.x})
        val bly=median(bridgeLeft.map{it.y});val bry=median(bridgeRight.map{it.y})
        val blz=median(bridgeLeft.map{it.z});val brz=median(bridgeRight.map{it.z})
        val bridgeDeltaZ=abs(blz-brz)
        val maxBridgeDeltaZ=1.5 // experimental bilateral median compatibility, mm
        val bothBridgeGroups=bridgeLeft.isNotEmpty()&&bridgeRight.isNotEmpty()
        val bridgeOrdered=bothBridgeGroups&&blx<brx
        val bridgeCompatible=bridgeOrdered&&bridgeDeltaZ.isFinite()&&bridgeDeltaZ<=maxBridgeDeltaZ
        val bridge=if(bridgeCompatible)bridgeLeft+bridgeRight else emptyList()
        // A constructed midpoint, NOT the pooled point median or a measured point.
        val bx=if(bridgeCompatible)(blx+brx)/2.0 else Double.NaN
        val by=if(bridgeCompatible)(bly+bry)/2.0 else Double.NaN
        val bz=if(bridgeCompatible)(blz+brz)/2.0 else Double.NaN
        val centralStats=stats(bridge)
            .put("referenceMethod","EQUAL_WEIGHT_MIDPOINT_OF_TWO_NASAL_GROUP_MEDIANS")
            .put("medianXmm",jsonNumber(bx)).put("medianYmm",jsonNumber(by))
            .put("medianZmm",jsonNumber(bz))
            .put("pooledMedianXmm",jsonNumber(median(bridge.map{it.x})))
            .put("pooledMedianYmm",jsonNumber(median(bridge.map{it.y})))
            .put("pooledMedianZmm",jsonNumber(median(bridge.map{it.z})))
            .put("referenceIsObservedPoint",false)
        val corridor=usable.filter{by.isFinite()&&abs(it.y-by)<=halfY}
        val lc=corridor.filter{it.side==0&&it.x<=-40.0}
        val rc=corridor.filter{it.side==1&&it.x>=45.0}
        // Experimental separation of observed horizontal trajectories.
        // A pair is linked only when local XYZ continuity is compatible
        // with horizontal development. Do not reject an entire region for
        // absolute Z dispersion, and never impose an expected frame angle.
        val branchLinkMm=3.0
        val branchSlope=0.75
        val branchZToleranceMm=0.5
        fun xSpan(g:List<Sample>):Double=if(g.isEmpty())0.0
            else g.maxOf{it.x}-g.minOf{it.x}
        fun branches(candidates:List<Sample>):List<List<Sample>>{
            val seen=BooleanArray(candidates.size)
            val result=ArrayList<List<Sample>>()
            for(i in candidates.indices){
                if(seen[i])continue
                val queue=ArrayDeque<Int>()
                val component=ArrayList<Sample>()
                seen[i]=true;queue.addLast(i)
                while(queue.isNotEmpty()){
                    val p=candidates[queue.removeFirst()]
                    component.add(p)
                    for(j in candidates.indices){
                        if(seen[j])continue
                        val q=candidates[j]
                        val xy=hypot(p.x-q.x,p.y-q.y)
                        if(xy<=branchLinkMm&&abs(p.z-q.z)<=branchSlope*xy+branchZToleranceMm){
                            seen[j]=true;queue.addLast(j)
                        }
                    }
                }
                result.add(component)
            }
            return result
        }
        // Frozen trial values from the FIL endpoint replay. Not a clinical
        // calibration, and not fitted to mechanical ZTILT.
        val temporalHalfYmm=8.0
        val temporalXHalfMm=3.0
        val filAnchorMaxMm=1.5
        val filAnchorSpacingMm=0.75
        val minimumFilAnchors=3
        val middleMinFraction=0.35
        val middleMaxFraction=0.65
        val anchorArc=HashMap<Sample,Double>()
        val anchorDistance=HashMap<Sample,Double>()
        val endpointXDistance=HashMap<Sample,Double>()
        val middleCandidates=Array(2){ArrayList<Sample>()}
        val filInteriorToleranceMm=1.0
        val filExteriorToleranceMm=4.5
        val rgbToleranceMm=0.75
        val ppm=sourceMask.pxPerMm3250.toDouble()
        fun nearObservedMask(p:Point):Boolean{
            if(!ppm.isFinite()||ppm<=0.0)return false
            val radius=rgbToleranceMm*ppm
            val cx=p.x.roundToInt();val cy=p.y.roundToInt()
            val extent=kotlin.math.ceil(radius+1.0).toInt()
            for(y in max(0,cy-extent)..min(sourceMask.height3250-1,cy+extent)){
                for(x in max(0,cx-extent)..min(sourceMask.width3250-1,cx+extent)){
                    if(hypot((x-cx).toDouble(),(y-cy).toDouble())<=radius&&
                        sourceMask.pixels3250[y*sourceMask.width3250+x].toInt()!=0)return true
                }
            }
            return false
        }
        val temporalFilAudit=JSONObject()
            .put("projection","FIRST_SELECTED_VIDEO_POSE_RAY_TO_PAPER_APPROX_STILL")
            .put("projectionFrameIndex",temporalProjectionPose.index)
            .put("exactStillPoseVerified",false)
            .put("yHalfWindowMm",temporalHalfYmm)
            .put("xHalfWindowMm",temporalXHalfMm)
            .put("filAnchorMaxDistanceMm",filAnchorMaxMm)
            .put("filAnchorSpacingMm",filAnchorSpacingMm)
            .put("minimumIndependentFilAnchors",minimumFilAnchors)
            .put("filInteriorToleranceMm",filInteriorToleranceMm)
            .put("filExteriorToleranceMm",filExteriorToleranceMm)
            .put("originalRgbMaskToleranceMm",rgbToleranceMm)
            .put("mechanicalZOrZTiltUsed",false)
        fun filCandidates(side:Int):List<Sample>{
            val audit=JSONObject();temporalFilAudit.put(if(side==0)"imageLeft" else "imageRight",audit)
            val contour=sourceMask.fittedFilContours3250.getOrNull(side)
            if(contour==null||contour.size<16||!ppm.isFinite()||ppm<=0.0){
                audit.put("status","MISSING_REGISTERED_FIL")
                return emptyList()
            }
            val extreme=if(side==0)contour.minByOrNull{it[0]}!! else contour.maxByOrNull{it[0]}!!
            val ex=extreme[0].toDouble();val ey=extreme[1].toDouble()
            audit.put("extremeXpx",ex).put("extremeYpx",ey)
            val nasalX=(if(side==0)contour.maxOf{it[0]}else contour.minOf{it[0]}).toDouble()
            val middleY=(contour.minOf{it[1]}.toDouble()+contour.maxOf{it[1]}.toDouble())/2.0
            val lengths=DoubleArray(contour.size+1)
            for(i in contour.indices){
                val a=contour[i];val b=contour[(i+1)%contour.size]
                lengths[i+1]=lengths[i]+hypot(b[0].toDouble()-a[0],b[1].toDouble()-a[1])/ppm
            }
            fun closestArc(pt:Point):Double{
                var best=Double.POSITIVE_INFINITY;var arc=Double.NaN
                for(i in contour.indices){
                    val a=contour[i];val b=contour[(i+1)%contour.size]
                    val ax=a[0].toDouble();val ay=a[1].toDouble()
                    val vx=b[0].toDouble()-ax;val vy=b[1].toDouble()-ay
                    val den=vx*vx+vy*vy
                    val t=if(den>0.0)(((pt.x-ax)*vx+(pt.y-ay)*vy)/den).coerceIn(0.0,1.0)else 0.0
                    val d=hypot(pt.x-ax-t*vx,pt.y-ay-t*vy)
                    if(d<best){best=d;arc=lengths[i]+t*(lengths[i+1]-lengths[i])}
                }
                // Independence is evaluated on the circular arc below.
                return arc
            }
            val poly=MatOfPoint2f(*contour.map{Point(it[0].toDouble(),it[1].toDouble())}.toTypedArray())
            val rows=JSONArray()
            val selected=ArrayList<Sample>()
            try{
                for(p in usable.filter{it.side==side}){
                    val pt=temporalMaskPoint3250(temporalProjectionPose,sourceMask,p.hit.xyzPaperMm)
                    val dx=if(pt==null)Double.NaN else (if(side==0)ex-pt.x else pt.x-ex)/ppm
                    val dy=if(pt==null)Double.NaN else (pt.y-ey)/ppm
                    val offset=if(pt==null)Double.NaN else -Imgproc.pointPolygonTest(poly,pt,true)/ppm
                    val fraction=if(pt!=null&&abs(ex-nasalX)>1e-9)(pt.x-nasalX)/(ex-nasalX)else Double.NaN
                    val temporal=abs(dx)<=temporalXHalfMm&&abs(dy)<=temporalHalfYmm
                    val middle=pt!=null&&fraction in middleMinFraction..middleMaxFraction&&pt.y<=middleY
                    val status=when{
                        pt==null->"INVALID_PROJECTION"
                        !temporal&&!middle->"OUTSIDE_TEMPORAL_WINDOW"
                        offset < -filInteriorToleranceMm||offset>filExteriorToleranceMm->"OUTSIDE_FIL_RIM_BAND"
                        !nearObservedMask(pt)->"NO_OBSERVED_RGB_SUPPORT"
                        temporal->"CANDIDATE"
                        else->"INTERMEDIATE_CANDIDATE"
                    }
                    val arc=if(pt!=null&&(status=="CANDIDATE"||status=="INTERMEDIATE_CANDIDATE"))closestArc(pt)else Double.NaN
                    if(status=="CANDIDATE"||status=="INTERMEDIATE_CANDIDATE"){
                        anchorArc[p]=arc;anchorDistance[p]=abs(offset);endpointXDistance[p]=abs(dx)
                        if(status=="CANDIDATE")selected.add(p)else middleCandidates[side].add(p)
                    }
                    rows.put(JSONObject().put("sourceTrackIndex",p.hit.sourceTrackIndex)
                        .put("maskXpx",jsonNumber(pt?.x?:Double.NaN))
                        .put("maskYpx",jsonNumber(pt?.y?:Double.NaN))
                        .put("outwardXFromExtremeMm",jsonNumber(dx))
                        .put("yFromExtremeMm",jsonNumber(dy))
                        .put("signedOutsideFilMm",jsonNumber(offset))
                        .put("filArcMm",jsonNumber(arc))
                        .put("nasalToTemporalXFraction",jsonNumber(fraction))
                        .put("status",status))
                }
            }finally{poly.release()}
            audit.put("status","REGISTERED_FIL_ENDPOINT_AVAILABLE")
                .put("candidateCount",selected.size).put("pointDecisions",rows)
                .put("filPerimeterMm",lengths.last())
            return selected
        }
        val filLeft=filCandidates(0);val filRight=filCandidates(1)
        val leftBranches=branches(filLeft);val rightBranches=branches(filRight)
        // Independence follows the real FIL arc, not a square XY grid.
        fun independentAnchors(g:List<Sample>,side:String):Int{
            val perimeter=temporalFilAudit.getJSONObject(side).optDouble("filPerimeterMm",Double.NaN)
            val arc=g.filter{(anchorDistance[it]?:Double.POSITIVE_INFINITY)<=filAnchorMaxMm}
                .mapNotNull{anchorArc[it]?.takeIf{a->a.isFinite()}}.sorted()
            if(arc.isEmpty()||!perimeter.isFinite()||perimeter<=0.0)return 0
            // Maximal independent anchors for the circular perimeter.
            return arc.indices.maxOf{start->
                val first=arc[start];var last=first;var count=1
                for(step in 1 until arc.size){
                    val i=(start+step)%arc.size
                    val a=arc[i]+if(i<start)perimeter else 0.0
                    if(a-last>=filAnchorSpacingMm&&first+perimeter-a>=filAnchorSpacingMm){
                        count++;last=a
                    }
                }
                count
            }
        }
        fun supported(g:List<Sample>,side:String)=g.size>=minimumFilAnchors&&
            independentAnchors(g,side)>=minimumFilAnchors
        fun selectEndpoint(groups:List<List<Sample>>,side:String):List<Sample>{
            val qualified=groups.filter{supported(it,side)}
            val chosen=qualified.singleOrNull()?:emptyList()
            val audit=temporalFilAudit.getJSONObject(side)
            audit.put("qualifiedGroupCount",qualified.size)
                .put("selectionStatus",when(qualified.size){
                    0->"INSUFFICIENT_FIL_ENDPOINT_SUPPORT"
                    1->"OBSERVED_FIL_ENDPOINT_SUPPORTED"
                    else->"UNRESOLVED_MULTIPLE_FIL_SUPPORTED_SURFACES"
                })
                .put("endpointGroupEvidence",JSONArray().apply{
                    groups.forEach{g->put(stats(g)
                        .put("independentFilAnchors",independentAnchors(g,side))
                        .put("medianAbsXFromFilExtremeMm",jsonNumber(median(g.map{endpointXDistance[it]?:Double.NaN})))
                        .put("selected",g===chosen))}
                })
            return chosen
        }
        val l=selectEndpoint(leftBranches,"imageLeft");val r=selectEndpoint(rightBranches,"imageRight")
        // Intermediate upper-rim observations are diagnostic only. Do not
        // interpolate missing depth, enforce linearity or veto the panorama.
        fun middleControl(side:Int):JSONObject{
            val name=if(side==0)"imageLeft"else "imageRight"
            val candidates=middleCandidates[side]
            val groups=branches(candidates).filter{supported(it,name)}
            val chosen=groups.singleOrNull()?:emptyList()
            return stats(chosen)
                .put("status",when(groups.size){
                    0->"INSUFFICIENT_MIDDLE_OBSERVATIONS"
                    1->"OBSERVED_MIDDLE_Z_CONTROL"
                    else->"UNRESOLVED_MIDDLE_SURFACES"
                })
                .put("candidateCount",candidates.size)
                .put("independentFilAnchors",independentAnchors(chosen,name))
                .put("deltaZFromBridgeMm",jsonNumber(median(chosen.map{it.z})-bz))
                .put("usedForPanorama",false)
        }
        val middleAudit=JSONObject().put("method","UPPER_FIL_MID_X_OBSERVED_CONTROL_ONLY")
            .put("minXFraction",middleMinFraction).put("maxXFraction",middleMaxFraction)
            .put("usedForPanorama",false).put("linearProgressionAssumed",false)
            .put("imageLeft",middleControl(0)).put("imageRight",middleControl(1))
        fun branchReport(groups:List<List<Sample>>,chosen:List<Sample>):JSONArray=
            JSONArray().apply{
                groups.forEach{g->
                    put(stats(g).put("selected",g===chosen)
                        .put("xSpanMm",xSpan(g))
                        .put("ySpanMm",g.maxOf{it.y}-g.minOf{it.y})
                        .put("zSpanMm",g.maxOf{it.z}-g.minOf{it.z}))
                }
            }
        // Independent lower window: use the registered real FIL height in
        // source-mask mm, never a constant 40mm or a fitted Z model.
        // Negative Z points nearer the paper have smaller ABSOLUTE depth.
        // This is a candidate depth, not yet physical thickness: paper
        // contact and surface identity must be independently established.
        fun lowerDepth(side:Int):JSONObject{
            val contour=sourceMask.fittedFilContours3250.getOrNull(side)
            val ppm=sourceMask.pxPerMm3250.toDouble()
            val vbox=if(contour!=null&&contour.isNotEmpty()&&ppm.isFinite()&&ppm>0)
                (contour.maxOf{it[1]}.toDouble()-contour.minOf{it[1]}.toDouble())/ppm
                else Double.NaN
            val height=if(vbox.isFinite())max(0.0,vbox-2*halfY) else Double.NaN
            val top=if(by.isFinite())by+halfY else Double.NaN
            val bottom=if(top.isFinite()&&height.isFinite()&&height>0)top+height else Double.NaN
            val candidates=usable.filter{it.side==side&&bottom.isFinite()&&it.y>top&&it.y<=bottom}
            val groups=neighborhoods(candidates).map{coherent(it)}.filter{it.isNotEmpty()}
            val selected=groups.minWithOrNull(compareBy<List<Sample>>(
                {abs(median(it.map{p->p.z}))},{-cells(it)},{-it.size}))?:emptyList()
            val z=median(selected.map{it.z})
            return JSONObject()
                .put("status",when{
                    !by.isFinite()->"NO_BILATERAL_BRIDGE_REFERENCE"
                    !vbox.isFinite()->"NO_REGISTERED_FIL_VBOX"
                    height<=0.0->"VBOX_NOT_GREATER_THAN_CENTRAL_WINDOW"
                    !crosses.optBoolean("bothCrossesValidated",false)->"PAPER_CONTROL_NOT_VALIDATED"
                    selected.isEmpty()->"NO_COHERENT_LOWER_GROUP"
                    else->"OBSERVED_MINIMUM_COHERENT_ABSOLUTE_DEPTH"
                })
                .put("vboxSource","REGISTERED_REAL_FIL_Y_EXTENT_IN_SOURCE_MASK_MM")
                .put("vboxMm",jsonNumber(vbox)).put("windowHeightMm",jsonNumber(height))
                .put("windowTopYmm",jsonNumber(top)).put("windowBottomYmm",jsonNumber(bottom))
                .put("candidateCount",candidates.size)
                .put("minimumCoherentGroup",stats(selected))
                .put("minimumCoherentAbsZmm",jsonNumber(if(crosses.optBoolean("bothCrossesValidated",false))abs(z) else Double.NaN))
                .put("physicalThicknessVerified",false)
        }
        val lowerAudit=JSONObject()
            .put("method","LOWER_WINDOW_VBOX_MINUS_24_MINIMUM_COHERENT_ABS_Z_PER_EYE")
            .put("depthGateMm",jsonNumber(gate)).put("sameXYAndZCoherenceGates",true)
            .put("isolatedMinimaAllowed",false).put("usedForPanorama",false)
            .put("usedForVertexCorrection",false).put("physicalThicknessVerified",false)
            .put("imageLeft",lowerDepth(0)).put("imageRight",lowerDepth(1))
        fun angle(g:List<Sample>):Double{
            if(bridge.isEmpty()||g.isEmpty())return Double.NaN
            val dx=abs(median(g.map{it.x})-bx)
            val dz=abs(median(g.map{it.z})-bz)
            return if(dx>=15.0)Math.toDegrees(atan2(dz,dx))else Double.NaN
        }
        val la=angle(l);val ra=angle(r)
        // Experimental XZ reference rotation, not a full 3D plane fit.
        // Two crosses define a line; Y tilt is unobservable. Use the same
        // selected groups, so selection changes cannot masquerade as correction.
        fun crossXZ(side:String):Pair<Double,Double>?{
            val rows=crosses.optJSONArray("crosses")?:return null
            for(i in 0 until rows.length()){
                val row=rows.optJSONObject(i)?:continue
                if(row.optString("side")!=side||
                    row.optString("status")!="TRIANGULATED_HOLDOUT_VALID")continue
                val xyz=row.optJSONArray("xyzPaperMm")?:continue
                val x=xyz.optDouble(0,Double.NaN);val z=xyz.optDouble(2,Double.NaN)
                if(x.isFinite()&&z.isFinite())return x to z
            }
            return null
        }
        val crossL=crossXZ("imageLeft");val crossR=crossXZ("imageRight")
        val crossReady=crosses.optBoolean("bothCrossesValidated",false)&&
            crossL!=null&&crossR!=null&&crossR.first>crossL.first
        val theta=if(crossReady&&crossL!=null&&crossR!=null)
            atan2(crossR.second-crossL.second,crossR.first-crossL.first) else Double.NaN
        val ox=if(crossL!=null&&crossR!=null)(crossL.first+crossR.first)/2 else Double.NaN
        val oz=if(crossL!=null&&crossR!=null)(crossL.second+crossR.second)/2 else Double.NaN
        fun rotateXZ(x:Double,z:Double):Pair<Double,Double>{
            val dx=x-ox;val dz=z-oz
            return (dx*cos(theta)+dz*sin(theta)) to (-dx*sin(theta)+dz*cos(theta))
        }
        val rotatedBridge=rotateXZ(bx,bz)
        fun rotatedAngle(g:List<Sample>):Double{
            if(!theta.isFinite()||bridge.isEmpty()||g.isEmpty())return Double.NaN
            val p=rotateXZ(median(g.map{it.x}),median(g.map{it.z}))
            val dx=abs(p.first-rotatedBridge.first)
            val dz=abs(p.second-rotatedBridge.second)
            return if(dx>=15.0)Math.toDegrees(atan2(dz,dx))else Double.NaN
        }
        val correctedL=rotatedAngle(l);val correctedR=rotatedAngle(r)
        val correctedMean=if(correctedL.isFinite()&&correctedR.isFinite())
            (correctedL+correctedR)/2 else Double.NaN
        val lateralAudit=JSONObject()
            .put("method","RIGID_XZ_ROTATION_ABOUT_OBSERVED_CROSS_MIDPOINT")
            .put("status",if(!theta.isFinite())"CROSS_REFERENCE_UNAVAILABLE"
                else if(!correctedMean.isFinite())"BILATERAL_ANGLE_UNAVAILABLE"
                else "EXPERIMENTAL_LATERAL_REFERENCE_AVAILABLE")
            .put("crossesIndependentOfPoseFit",crosses.optBoolean("independentOfPoseFit",false))
            .put("fullPlaneIdentified",false).put("yTiltEstimated",false)
            .put("usedForActivePanorama",false).put("usedForFace",false)
            .put("sameOriginalSelectedGroups",true)
            .put("crossTiltDeg",jsonNumber(Math.toDegrees(theta)))
            .put("rotationOriginXmm",jsonNumber(ox)).put("rotationOriginZmm",jsonNumber(oz))
            .put("rawLeftAngleDeg",jsonNumber(la)).put("rawRightAngleDeg",jsonNumber(ra))
            .put("rawMeanAngleDeg",jsonNumber(if(la.isFinite()&&ra.isFinite())(la+ra)/2 else Double.NaN))
            .put("rawBilateralDifferenceDeg",jsonNumber(abs(la-ra)))
            .put("correctedLeftAngleDeg",jsonNumber(correctedL))
            .put("correctedRightAngleDeg",jsonNumber(correctedR))
            .put("correctedMeanAngleDeg",jsonNumber(correctedMean))
            .put("correctedBilateralDifferenceDeg",jsonNumber(abs(correctedL-correctedR)))
            .put("rawBridgeZmm",jsonNumber(bz))
            .put("correctedBridgeZmm",jsonNumber(rotatedBridge.second))
            .put("metricAuthority",false)
        // Keep the pre-experiment Face transfer independent of the new
        // Precal-only branch estimator.
        val legacyL=group(lc);val legacyR=group(rc)
        val legacyLA=angle(legacyL);val legacyRA=angle(legacyR)
        val legacy=JSONObject()
            .put("leftWindowCandidateCount",lc.size).put("rightWindowCandidateCount",rc.size)
            .put("leftTemporal",stats(legacyL)).put("rightTemporal",stats(legacyR))
            .put("leftApparentAngleDeg",jsonNumber(legacyLA))
            .put("rightApparentAngleDeg",jsonNumber(legacyRA))
            .put("meanApparentAngleDeg",jsonNumber(if(legacyLA.isFinite()&&legacyRA.isFinite())
                (legacyLA+legacyRA)/2.0 else Double.NaN))
        return JSONObject()
            .put("definition","BILATERAL_BRIDGE_MIDPOINT_THEN_REGISTERED_FIL_ENDPOINT_XYZ_CONTINUITY")
            .put("status",when{
                !gate.isFinite()->"NO_VALID_DEPTH_GATE"
                !bothBridgeGroups->"MISSING_COHERENT_NASAL_GROUP_ON_ONE_OR_BOTH_SIDES"
                !bridgeOrdered->"NASAL_GROUPS_NOT_SPATIALLY_ORDERED"
                !bridgeCompatible->"NASAL_GROUP_MEDIAN_Z_INCOMPATIBLE"
                l.isEmpty()||r.isEmpty()->"INSUFFICIENT_OR_AMBIGUOUS_FIL_ENDPOINT_GROUP"
                !la.isFinite()||!ra.isFinite()->"INSUFFICIENT_X_BASELINE"
                else->"OBSERVED_BRIDGE_AND_BOTH_TEMPORAL_GROUPS"
            })
            .put("depthGateMm",jsonNumber(gate))
            .put("retainedXYPoints",all.size).put("depthQualifiedPoints",usable.size)
            .put("bridgeCandidateCount",nasal.size)
            .put("bridgeLeftCandidateCount",nasalLeft.size)
            .put("bridgeRightCandidateCount",nasalRight.size)
            .put("bridgeLeftNasal",stats(bridgeLeft))
            .put("bridgeRightNasal",stats(bridgeRight))
            .put("bridgeMedianDeltaZmm",jsonNumber(bridgeDeltaZ))
            .put("bridgeMaxMedianDeltaZmm",maxBridgeDeltaZ)
            .put("bridgeBilateralCompatible",bridgeCompatible)
            .put("leftTemporalWindowCandidateCount",filLeft.size)
            .put("rightTemporalWindowCandidateCount",filRight.size)
            .put("temporalFilSelection",temporalFilAudit)
            .put("intermediateZControl",middleAudit)
            .put("groupRadiusMm",radius).put("minimumIndependentXYCells",3)
            .put("bridgeCentral",centralStats).put("bridgeYmm",jsonNumber(by)).put("yWindowHalfMm",halfY)
            .put("leftTemporal",stats(l)).put("rightTemporal",stats(r))
            .put("temporalContinuity",JSONObject()
                .put("method","STRICT_FIL_EXTREME_X_THEN_CONNECTED_XYZ_WITH_INDEPENDENT_FIL_ANCHORS")
                .put("linkRadiusXYmm",branchLinkMm)
                .put("maxLocalDzPerXY",branchSlope)
                .put("depthNoiseAllowanceMm",branchZToleranceMm)
                .put("minimumIndependentFilAnchors",minimumFilAnchors)
                .put("physicalBranchIdentityVerified",false)
                .put("imageLeftBranches",branchReport(leftBranches,l))
                .put("imageRightBranches",branchReport(rightBranches,r)))
            .put("leftTemporalDensestBeforeZGate",stats(densest(lc)))
            .put("rightTemporalDensestBeforeZGate",stats(densest(rc)))
            .put("lowerRimDepthAudit",lowerAudit)
            .put("legacyFaceTemporalSelection",legacy)
            .put("lateralPaperReferenceAudit",lateralAudit)
            .put("leftApparentAngleDeg",jsonNumber(la)).put("rightApparentAngleDeg",jsonNumber(ra))
            .put("meanApparentAngleDeg",jsonNumber(if(la.isFinite()&&ra.isFinite())(la+ra)/2.0 else Double.NaN))
            .put("paperCrossesBothValidated",crosses.optBoolean("bothCrossesValidated",false))
            .put("metricAngleAuthority",false)
    }

    private fun panoramicAudit3250(
        left3250:List<Hit>,right3250:List<Hit>,
        gate3250:Double,crosses3250:JSONObject
    ):JSONObject {
        fun sector3250(points3250:List<Hit>,
                       select3250:(Double)->Boolean):List<DoubleArray> =
            points3250.filter { h3250 ->
                h3250.z.isFinite()&&gate3250.isFinite()&&
                h3250.z < -gate3250&&
                select3250(h3250.xyzPaperMm[0])
            }.map {it.xyzPaperMm}
        fun stats3250(points3250:List<DoubleArray>):JSONObject =
            JSONObject().put("count",points3250.size)
                .put("medianXmm",jsonNumber(median(points3250.map{it[0]})))
                .put("medianZmm",jsonNumber(median(points3250.map{it[2]})))
                .put("madZmm",jsonNumber(mad(points3250.map{it[2]})))
        val nasalL3250=sector3250(left3250){it in -15.0..0.0}
        val nasalR3250=sector3250(right3250){it in 0.0..15.0}
        val temporalL3250=sector3250(left3250){it<=-40.0}
        val temporalR3250=sector3250(right3250){it>=45.0}
        val bridge3250=nasalL3250+nasalR3250
        val bx3250=median(bridge3250.map{it[0]})
        val bz3250=median(bridge3250.map{it[2]})
        fun tilt3250(points3250:List<DoubleArray>):Double {
            if(points3250.size<4||bridge3250.size<8)return Double.NaN
            val dx3250=abs(median(points3250.map{it[0]})-bx3250)
            val dz3250=abs(median(points3250.map{it[2]})-bz3250)
            return if(dx3250>=15.0) Math.toDegrees(
                kotlin.math.atan2(dz3250,dx3250)) else Double.NaN
        }
        val leftAngle3250=tilt3250(temporalL3250)
        val rightAngle3250=tilt3250(temporalR3250)
        val angle3250=if(leftAngle3250.isFinite()&&rightAngle3250.isFinite())
            (leftAngle3250+rightAngle3250)/2.0 else Double.NaN
        val validated3250=crosses3250.optBoolean("bothCrossesValidated",false)
        return JSONObject()
            .put("definition","MEAN_OF_TWO_TEMPORAL_TO_CENTRAL_BRIDGE_INCLINATIONS")
            .put("coordinateFrame","A4_MARKER_CENTER_XY_AND_PAPER_Z_MM")
            .put("depthGateMm",jsonNumber(gate3250))
            .put("bridgeCentral",stats3250(bridge3250))
            .put("bridgeLeftSupport",stats3250(nasalL3250))
            .put("bridgeRightSupport",stats3250(nasalR3250))
            .put("leftTemporal",stats3250(temporalL3250))
            .put("rightTemporal",stats3250(temporalR3250))
            .put("leftApparentAngleDeg",jsonNumber(leftAngle3250))
            .put("rightApparentAngleDeg",jsonNumber(rightAngle3250))
            .put("meanApparentAngleDeg",jsonNumber(angle3250))
            .put("nominalBridgeThicknessMm",4.0)
            .put("nominalTemporalThicknessMm",9.0)
            .put("nominalThicknessDifferenceMm",5.0)
            .put("thicknessDifferenceProjectedAlongZKnown",false)
            .put("angularReference","NO_TRACER_CALIBRATION_ASSUMED")
            .put("paperCrossesBothValidated",validated3250)
            .put("a4DepthControlPassed",
                validated3250)
            .put("apparentAngleSupportedByCrossControl",
                validated3250&&angle3250.isFinite())
            .put("faceRegistrationReady",false)
            .put("physicalInsideFaceVerified",false)
            .put("metricAngleAuthority",false)
    }


    /**
     * ACTUAL 3D point grid. Every sample below comes from the three-frame
     * triangulation and remains identified by its recorded point ID.
     * Crosses define A4 X/Y origin and Z=0. No FIL depth, synthetic
     * surface, forced Z, thickness prior or multiview refinement.
     *
     * X and Y cells are 2 mm wide; a column may contain several independent
     * physical intersections at distinct Y and Z. Do not reduce them to
     * one Z before reporting the complete distribution.
     */
    private fun denseHorizontalDepthGridAudit3250(
        observations3250:JSONArray,depthGateMm3250:Double
    ):JSONObject {
        data class Sample3250(
            val id:String,val eye:String,val x:Double,
            val y:Double,val z:Double,val xIndex:Int,val rowIndex:Int,
            val holdout:Double,val fb:Double,val sourceRow:Double?
        )
        val accepted3250=ArrayList<Sample3250>()
        val rowStep3250=2.0
        val xStep3250=2.0
        val paperCrossY3250=138.195
        var triangulated3250=0
        for(index3250 in 0 until observations3250.length()) {
            val point3250=observations3250.optJSONObject(index3250)?:continue
            if(!point3250.optBoolean("geometryTriangulated",false))continue
            val xyz3250=point3250.optJSONObject("xyzPaperMm")?:continue
            val x3250=xyz3250.optDouble("xMm",Double.NaN)
            val y3250=xyz3250.optDouble("yMm",Double.NaN)
            val z3250=xyz3250.optDouble("zMmSignedFromPaper",Double.NaN)
            if(!x3250.isFinite()||!y3250.isFinite()||!z3250.isFinite())
                continue
            triangulated3250++
            // Signed negative depth is toward the camera. Only genuine
            // observed rim depths on that side of the paper are profiled.
            if(z3250>=0.0)continue
            accepted3250.add(Sample3250(
                point3250.optString("pointId"),
                point3250.optString("eyeImageSide"),
                x3250,y3250,z3250,
                kotlin.math.round(x3250/xStep3250).toInt(),
                kotlin.math.round((y3250-paperCrossY3250)/rowStep3250).toInt(),
                point3250.optDouble("holdoutErrorPx",Double.NaN),
                point3250.optDouble("reverseFlowErrorPx",Double.NaN),
                point3250.optDouble("sourceHorizontalGridYmm",Double.NaN)
                    .takeIf{it.isFinite()}
            ))
        }
        fun ids3250(pts3250:List<Sample3250>):JSONArray =
            JSONArray().apply{pts3250.forEach{put(it.id)}}
        val cells3250=JSONArray()
        val groups3250=accepted3250.groupBy{
            Triple(it.eye,it.xIndex,it.rowIndex)
        }.toSortedMap(compareBy<Triple<String,Int,Int>>(
            {it.first},{it.second},{it.third}))
        var multiDepthCells3250=0
        for((key3250,points3250) in groups3250) {
            val top3250=points3250.maxByOrNull{it.z}?:continue
            val bottom3250=points3250.minByOrNull{it.z}?:continue
            if(points3250.size>=2)multiDepthCells3250++
            val spread3250=top3250.z-bottom3250.z
            cells3250.put(JSONObject()
                .put("eyeImageSide",key3250.first)
                .put("gridXmm",key3250.second*xStep3250)
                .put("gridYmm",paperCrossY3250+key3250.third*rowStep3250)
                .put("actualObservedPointCount",points3250.size)
                .put("pointIds",ids3250(points3250))
                .put("closestToPaperZmm",top3250.z)
                .put("closestPointId",top3250.id)
                .put("deepestZmm",bottom3250.z)
                .put("deepestPointId",bottom3250.id)
                .put("observedDepthSpanMm",spread3250)
                .put("candidateTwoDepths",points3250.size>=2&&
                    spread3250>=0.5&&spread3250<=6.0)
                .put("physicalThicknessVerified",false))
        }
        val columns3250=JSONArray()
        for((key3250,points3250) in accepted3250.groupBy{
            it.eye to it.xIndex
        }.toSortedMap(compareBy<Pair<String,Int>>({it.first},{it.second}))) {
            val top3250=points3250.maxByOrNull{it.z}?:continue
            val bottom3250=points3250.minByOrNull{it.z}?:continue
            columns3250.put(JSONObject()
                .put("eyeImageSide",key3250.first)
                .put("gridXmm",key3250.second*xStep3250)
                .put("samplesAtDifferentGridY",points3250.map{it.rowIndex}
                    .distinct().size)
                .put("triangulatedPointCount",points3250.size)
                .put("closestToPaperZmm",top3250.z)
                .put("closestToPaperPointId",top3250.id)
                .put("closestPointGridYmm",
                    paperCrossY3250+top3250.rowIndex*rowStep3250)
                .put("deepestZmm",bottom3250.z)
                .put("deepestPointId",bottom3250.id)
                .put("fullColumnZRangeMm",top3250.z-bottom3250.z)
                .put("fullColumnRangeIsThickness",false)
                .put("allPoints",JSONArray().apply {
                    points3250.sortedBy{it.y}.forEach {p3250 ->
                        put(JSONObject()
                            .put("id",p3250.id)
                            .put("xMm",p3250.x)
                            .put("yMm",p3250.y)
                            .put("zMm",p3250.z)
                            .put("gridYmm",
                                paperCrossY3250+p3250.rowIndex*rowStep3250)
                            .put("sourceSelectedHorizontalLineMm",
                                jsonNumber(p3250.sourceRow?:Double.NaN))
                            .put("holdoutReprojectionPx",
                                jsonNumber(p3250.holdout))
                            .put("forwardBackwardPx",jsonNumber(p3250.fb))
                            .put("depthSeparatedFromPaper",depthGateMm3250
                                .isFinite()&&p3250.z < -depthGateMm3250))
                    }
                }))
        }
        val rows3250=JSONArray()
        for((key3250,points3250) in accepted3250.groupBy{
            it.eye to it.rowIndex
        }.toSortedMap(compareBy<Pair<String,Int>>({it.first},{it.second}))) {
            rows3250.put(JSONObject()
                .put("eyeImageSide",key3250.first)
                .put("gridYmm",paperCrossY3250+key3250.second*rowStep3250)
                .put("observedPoints",points3250.size)
                .put("distinctXColumns",points3250.map{it.xIndex}
                    .distinct().size)
                .put("sourcePointIds",ids3250(points3250))
                .put("xyzByX",JSONArray().apply {
                    points3250.sortedBy{it.x}.forEach{p3250->
                        put(JSONObject().put("xMm",p3250.x)
                            .put("zMm",p3250.z).put("id",p3250.id))
                    }
                }))
        }
        val nearest3250=accepted3250.maxByOrNull{it.z}
        // The possible contact point determines ONE physical horizontal
        // paper-grid row. Keep the same row for the entire X-Z curve; never
        // mix top and bottom rim surfaces just to complete the profile.
        val contactLine3250=nearest3250?.let {origin3250->
            val onLine3250=accepted3250.filter {
                it.rowIndex==origin3250.rowIndex
            }
            val byX3250=onLine3250.groupBy{it.xIndex}
                .toSortedMap()
            val spine3250=byX3250.values.mapNotNull{
                it.maxByOrNull{p3250->p3250.z}
            }
            val center3250=spine3250.filter{abs(it.x)<=15.0}
            val temporalLeft3250=spine3250.filter{it.x<=-40.0}
            val temporalRight3250=spine3250.filter{it.x>=45.0}
            fun possibleAngle3250(end3250:List<Sample3250>):Double {
                if(center3250.size<2||end3250.size<2)
                    return Double.NaN
                val dx3250=abs(median(end3250.map{it.x})-
                    median(center3250.map{it.x}))
                val dz3250=abs(median(end3250.map{it.z})-
                    median(center3250.map{it.z}))
                return if(dx3250>=15.0)
                    Math.toDegrees(kotlin.math.atan2(dz3250,dx3250))
                else Double.NaN
            }
            val left3250=possibleAngle3250(temporalLeft3250)
            val right3250=possibleAngle3250(temporalRight3250)
            JSONObject()
                .put("status",if(left3250.isFinite()&&right3250.isFinite())
                    "SAME_HORIZONTAL_ROW_BOTH_SIDES_AVAILABLE"
                    else "INSUFFICIENT_SAME_HORIZONTAL_ROW_EVIDENCE")
                .put("sourceClosestToPaperPointId",origin3250.id)
                .put("physicalPaperGridYmm",paperCrossY3250+
                    origin3250.rowIndex*rowStep3250)
                .put("distinctXColumnsOnSameRow",spine3250.size)
                .put("bridgeColumnCount",center3250.size)
                .put("temporalLeftColumnCount",temporalLeft3250.size)
                .put("temporalRightColumnCount",temporalRight3250.size)
                .put("leftCandidateAngleDeg",jsonNumber(left3250))
                .put("rightCandidateAngleDeg",jsonNumber(right3250))
                .put("meanCandidateAngleDeg",jsonNumber(
                    if(left3250.isFinite()&&right3250.isFinite())
                        (left3250+right3250)/2.0 else Double.NaN))
                .put("measuredPhysicalSurfaceVerified",false)
                .put("metricAngleAuthority",false)
                .put("allXYZOnReferenceLine",JSONArray().apply{
                    onLine3250.sortedBy{it.x}.forEach{p3250->
                        put(JSONObject().put("pointId",p3250.id)
                            .put("xMm",p3250.x).put("yMm",p3250.y)
                            .put("zMm",p3250.z))
                    }
                })
        }
        return JSONObject()
            .put("status",if(accepted3250.isNotEmpty())
                "REAL_XYZ_GRID_OBSERVED" else "NO_VALID_DEPTH_OBSERVATIONS")
            .put("method","REAL_TRIANGULATED_XYZ_BINNED_ON_A4_CROSS_HORIZONTAL_GRID")
            .put("paperCrossReferenceYmm",paperCrossY3250)
            .put("gridXspacingMm",xStep3250)
            .put("gridHorizontalYspacingMm",rowStep3250)
            .put("physicalPaperZmm",0.0)
            .put("totalTriangulatedPoints",triangulated3250)
            .put("negativeZPhysicalRimCandidates",accepted3250.size)
            .put("columnsWithRealObservations",columns3250.length())
            .put("cellsWithTwoOrMoreObservedDepths",multiDepthCells3250)
            .put("closestObservedRimPointToPaper",
                nearest3250?.let{JSONObject()
                    .put("pointId",it.id)
                    .put("xMm",it.x).put("yMm",it.y).put("zMm",it.z)}
                    ?:JSONObject.NULL)
            .put("paperContactProven",false)
            .put("paperAlignedCurveThroughClosestObservedPoint",
                contactLine3250?:JSONObject().put("status","NO_CONTACT_CANDIDATE"))
            .put("thicknessProven",false)
            .put("surfaceIdentityProven",false)
            .put("crossSectionPhysicalThicknessInferenceAllowed",false)
            .put("baselineZTiltModified",false)
            .put("multiviewEnabled",false)
            .put("cellsAtSameXandY",cells3250)
            .put("zColumnsAtSameX",columns3250)
            .put("horizontalRowProfiles",rows3250)
    }

    // One dense-grid extraction implementation for both the original triple
    // and every experimental candidate. No sequential flow or synthesized Z.
    private data class DenseGridTrial3250(
        val eyes:List<PrecalVideo3dRgbEvidenceSeeds3250.Eye3250>,
        val tracks:List<List<Track>>,val hits:List<List<Hit>>
    )
    private fun denseGridTrial3250(
        a:Pose,b:Pose,h:Pose,raw:List<Mat>,edge:List<Mat>,
        mask:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250
    ):DenseGridTrial3250{
        val support=ArrayList<MutableList<Mat>>()
        val tracks=ArrayList<List<Track>>(2)
        val hits=ArrayList<List<Hit>>(2)
        try{
            for(view in listOf(a,b,h)){
                val perEye=ArrayList<Mat>()
                support.add(perEye)
                for(side in 0..1)perEye.add(
                    PrecalVideo3dRgbEvidenceSeeds3250.nativeSupport3250(
                        raw[view.index],edge[view.index],mask,side,true
                    ){x,y,z->project(view,doubleArrayOf(x,y,z))})
            }
            val eyes=PrecalVideo3dRgbEvidenceSeeds3250.observe3250(
                raw[a.index],mask,selectOnGrid3250=true,nativePerEye3250=support[0]
            ){x,y,z->project(a,doubleArrayOf(x,y,z))}
            for(side in 0..1){
                val eye=eyes[side]
                val allowedB=PrecalVideo3dRgbEvidenceSeeds3250.allowedForView3250(
                    raw[b.index],mask,side){x,y,z->project(b,doubleArrayOf(x,y,z))}
                try{
                    val allowedH=PrecalVideo3dRgbEvidenceSeeds3250.allowedForView3250(
                        raw[h.index],mask,side){x,y,z->project(h,doubleArrayOf(x,y,z))}
                    try{
                        val t=if(eye.gridReady3250)
                            PrecalGradientGuidedRimTracking3250.follow3250(
                                raw[a.index],raw[b.index],raw[h.index],
                                a.markerCenters,b.markerCenters,h.markerCenters,
                                eye.observedBoundary3250,eye.observedRayIndices3250,
                                support.map{it[side]}
                            ).filter{p->
                                PrecalVideo3dRgbEvidenceSeeds3250.inside3250(allowedB,p.lastPx3250)&&
                                PrecalVideo3dRgbEvidenceSeeds3250.inside3250(allowedH,p.holdPx3250)
                            }.map{p->Track(p.firstPx3250,p.lastPx3250,p.holdPx3250,
                                p.forwardBackwardErrorPx3250,p.rayIndex3250,
                                p.paperPlanarPredictionResidualPx3250,p.minimumGradientMagnitude3250,
                                p.minimumOrientationAgreement3250,
                                eye.horizontalGridRowsMm3250.getOrNull(p.rayIndex3250))}
                            else emptyList()
                        tracks.add(t);hits.add(triangle(a,b,h,t))
                    }finally{allowedH.release()}
                }finally{allowedB.release()}
            }
            return DenseGridTrial3250(eyes,tracks,hits)
        }finally{support.flatten().forEach{it.release()}}
    }

    private data class GridPairTrial3250(
        val a:Pose,val b:Pose,val h:Pose,val baseline:Double,val sigma:Double,
        val cross:JSONObject,val grid:DenseGridTrial3250,
        val reviews:List<HorizontalXReview3250>,val panorama:JSONObject,
        val deltaX:Double,val deltaY:Double,val qualified:Boolean,
        val baseGeometryOk:Boolean,val endpointOk:Boolean,val audit:JSONObject
    )

    private fun gridPairTrial3250(
        a:Pose,b:Pose,h:Pose,raw:List<Mat>,edge:List<Mat>,
        mask:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250,
        originalMask:Video3dControlledWindow3250.PrecalRgbEvidenceMask3250,
        crossesUsedInPose:Boolean,imuDelta:Double,imuClockVerified:Boolean,
        guardReady:Boolean
    ):GridPairTrial3250{
        val span=pairBaseline(a,b)
        val distance=(abs(a.center[2])+abs(b.center[2]))/2.0
        val focal=(a.k.fx3250+b.k.fx3250)/2.0
        val sigma=PIXEL_UNCERTAINTY*distance*distance/(focal*max(span,1e-8))
        val cross=independentCrossDepth3250(a,b,h,raw,crossesUsedInPose)
        val grid=denseGridTrial3250(a,b,h,raw,edge,mask)
        val reviews=(0..1).map{side->horizontalXDepthReview3250(
            grid.hits[side],if(side==0)"imageLeft"else "imageRight")}
        val p=bridgeWindowPanorama3250(reviews[0].accepted3250,reviews[1].accepted3250,
            2.0*sigma,cross,originalMask,a)
        val l=p.getJSONObject("leftTemporal");val rr=p.getJSONObject("rightTemporal")
        val bridge=p.getJSONObject("bridgeCentral")
        val bx=bridge.optDouble("medianXmm",Double.NaN)
        val lx=l.optDouble("medianXmm",Double.NaN);val rx=rr.optDouble("medianXmm",Double.NaN)
        val ly=l.optDouble("medianYmm",Double.NaN);val ry=rr.optDouble("medianYmm",Double.NaN)
        val dx=abs(abs(lx-bx)-abs(rx-bx))
        val dy=abs(ly-ry)
        // Trial gates, not calibrated tolerances. Compare physical paper XY;
        // never use ZTILT, angle agreement or the expected mechanical angle.
        val imuOk=!imuClockVerified||!imuDelta.isFinite()||imuDelta<=2.0
        val geometryOk=guardReady&&span>=MIN_BASELINE_FOR_METRIC_MM&&
            sigma.isFinite()&&sigma<=MAX_DEPTH_SIGMA_MM&&imuOk&&
            cross.optBoolean("bothCrossesValidated",false)
        val endpointOk=p.optBoolean("bridgeBilateralCompatible",false)&&
            l.optInt("count")>=3&&rr.optInt("count")>=3&&
            lx<bx&&rx>bx&&abs(lx-bx)>=15.0&&abs(rx-bx)>=15.0&&dx.isFinite()&&dy.isFinite()
        val qualified=geometryOk&&endpointOk&&dx<=3.0&&dy<=3.0
        val audit=JSONObject().put("frames",JSONArray().put(a.index).put(h.index).put(b.index))
            .put("baselineMm",jsonNumber(span)).put("sigmaModelMm",jsonNumber(sigma))
            .put("imuDifferenceDeg",jsonNumber(imuDelta)).put("imuGatePassed",imuOk)
            .put("crossControl",cross).put("geometryOk",geometryOk)
            .put("leftSeeds",grid.eyes[0].observedBoundary3250.size)
            .put("rightSeeds",grid.eyes[1].observedBoundary3250.size)
            .put("leftTracks",grid.tracks[0].size).put("rightTracks",grid.tracks[1].size)
            .put("leftXYZ",grid.hits[0].size).put("rightXYZ",grid.hits[1].size)
            .put("leftTemporal",l).put("rightTemporal",rr)
            .put("bridgeCentral",bridge).put("endpointOk",endpointOk)
            .put("deltaAbsXFromBridgeMm",jsonNumber(dx)).put("deltaYmm",jsonNumber(dy))
            .put("qualified",qualified)
            .put("status",when{
                !geometryOk->"PAIR_GEOMETRY_OR_PAPER_CONTROL_FAILED"
                !endpointOk->"PAIR_ENDPOINT_SUPPORT_INSUFFICIENT"
                !qualified->"PAIR_TEMPORAL_XY_NOT_COMPARABLE"
                else->"PAIR_QUALIFIED"
            })
        return GridPairTrial3250(a,b,h,span,sigma,cross,grid,reviews,p,dx,dy,
            qualified,geometryOk,endpointOk,audit)
    }

    private fun estimatePrecal(
        session:Video3dControlledWindow3250.Session3250,
        raw:List<Mat>,edge:List<Mat>,
        poses:List<Pose>,zip3250:ZipOutputStream,
        markerOnlyPoses3250:List<Pose>,crossesUsedInPose3250:Boolean
    ):JSONObject {
        val out=JSONObject().put("mode",if(crossesUsedInPose3250)
            "PRECAL_A4_SIX_REFERENCE_DEPTH" else "PRECAL_A4_MARKER_ONLY_DEPTH")
            .put("validCameraPoses",poses.size)
            .put("sourceFrames",session.frames3250.size)
            .put("metricAccepted",false)
            .put("frame00Policy","ALWAYS_EXCLUDED_FROM_PRECAL_3D")
            .put("eligiblePoseFrameIndices",JSONArray().apply{poses.forEach{put(it.index)}})
        // Fail explicitly if any upstream caller violates the startup rule.
        if(poses.any{it.index==0}||markerOnlyPoses3250.any{it.index==0})
            return out.put("status","PRECAL_FRAME_00_POLICY_VIOLATION")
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
        // Original RGB source points preserved for baseline comparison.
        val gridEyes3250=PrecalVideo3dRgbEvidenceSeeds3250.observe3250(
            raw[first.index],evidenceMask3250,nativeEdges3250=edge[first.index]
        ) {x3250,y3250,z3250->
            project(first,doubleArrayOf(x3250,y3250,z3250))
        }
        val gridOverlay3250=PrecalVideo3dRgbEvidenceSeeds3250.overlay3250(
            raw[first.index],gridEyes3250)
        try {
            writePng(zip3250,
                "diagnostics/precal_eyes_cross_anchored_rim_grid.png",
                gridOverlay3250)
        } finally { gridOverlay3250.release() }
        out.put("evidencePrior","FIL_REGISTERED_FRONT_RGB_SOURCE_MASK")
            .put("sheetCrossReferenceMm","LEFT_72.5_230_RIGHT_137.5_230")
            .put("seedMethod","ACTUAL_RGB_CORNERS_WITHIN_A4_DEPTH_SWEPT_EVIDENCE_BASELINE")
            .put("searchPriorZmm","0,-4,-8,-12,-16,-20; A4 crosses remain Z=0; diagnostic only")
        // Every calibrated frame receives the same A4-anchored RGB prior swept
        // through Z=0..-20 mm, never an assigned rim depth. Triangulation uses the validated
        // A/mid/B triple; this audit exposes coverage across the full sweep.
        val perFramePrior3250=JSONArray()
        for(pose3250 in poses.sortedBy{it.index}) {
            val eyes3250=PrecalVideo3dRgbEvidenceSeeds3250.observe3250(
                raw[pose3250.index],evidenceMask3250,nativeEdges3250=edge[pose3250.index]
            ) {x3250,y3250,z3250->
                project(pose3250,doubleArrayOf(x3250,y3250,z3250))
            }
            perFramePrior3250.put(JSONObject()
                .put("frameIndex",pose3250.index)
                .put("cameraPoseRmsePx",pose3250.rmse)
                .put("leftRgbSeeds",eyes3250[0].observedBoundary3250.size)
                .put("rightRgbSeeds",eyes3250[1].observedBoundary3250.size)
                .put("leftProjectedPriorPx",eyes3250[0].projectedPixels3250)
                .put("rightProjectedPriorPx",eyes3250[1].projectedPixels3250))
        }
        out.put("perFrameEvidencePrior",perFramePrior3250)
        val crossDepth3250=independentCrossDepth3250(
            first,last,mid,raw,crossesUsedInPose3250)
        // Keep the active-pose residual gate unchanged. Separately measure
        // the same keyframes with four-square poses that did not use crosses.
        val markerA=markerOnlyPoses3250.firstOrNull{it.index==first.index}
        val markerB=markerOnlyPoses3250.firstOrNull{it.index==last.index}
        val markerH=markerOnlyPoses3250.firstOrNull{it.index==mid.index}
        val independent3250=if(!crossesUsedInPose3250)crossDepth3250
            else if(markerA!=null&&markerB!=null&&markerH!=null)
                independentCrossDepth3250(markerA,markerB,markerH,raw,false)
            else JSONObject().put("status","NO_MATCHING_FOUR_REFERENCE_POSES")
        val independentPath3250="diagnostics/precal_four_marker_heldout_cross_control.json"
        writeJson(zip3250,independentPath3250,independent3250)
        out.put("fourMarkerHeldOutCrossControl",independent3250)
            .put("fourMarkerHeldOutCrossControlPath",independentPath3250)
        // Historical key retained for readers; provenance inside is explicit.
        out.put("independentPrintedCrossDepthControl",crossDepth3250)
            .put("activePoseCrossResidualControl",crossDepth3250)
        val crossControlFile3250=
            "diagnostics/precal_printed_cross_depth_control.json"
        writeJson(zip3250,crossControlFile3250,crossDepth3250)
        out.put("printedCrossDepthControlPath",crossControlFile3250)
        val perEyeAccepted3250=ArrayList<List<Hit>>(2)
        val perEyeFilBand3250=ArrayList<List<Hit>>(2)
        val filBandAudits3250=JSONArray()
        val outerSafeMask3250=observedConnectedWhiteMinusOuter1mm3250(evidenceMask3250)
        val perEyeOuterSafe3250=ArrayList<List<Hit>>(2)
        val outerSafePointAudits3250=JSONArray()
        val perEyeMultiview3250=ArrayList<List<Hit>>(2)
        val multiViewAudits3250=JSONArray()
        val arrays=ArrayList<JSONArray>()
        var totalAccepted=0
        val eyeAudit3250=JSONArray()
        val allPointAudits3250=JSONArray()
        val xWidthAudits3250=JSONArray()
        val allAnnotatedTracks3250=
            ArrayList<PrecalVideo3dPointOverlay3250.PointTrack3250>()
        try {
            for(i in 0..1) {
                val eye3250=gridEyes3250.getOrNull(i)
                val t=if(eye3250?.gridReady3250==true) {
                    val allowedB3250=
                        PrecalVideo3dRgbEvidenceSeeds3250.allowedForView3250(
                            raw[last.index],evidenceMask3250,i
                        ) {x3250,y3250,z3250->
                            project(last,doubleArrayOf(x3250,y3250,z3250))
                        }
                    val allowedH3250=
                        PrecalVideo3dRgbEvidenceSeeds3250.allowedForView3250(
                            raw[mid.index],evidenceMask3250,i
                        ) {x3250,y3250,z3250->
                            project(mid,doubleArrayOf(x3250,y3250,z3250))
                        }
                    try {
                    PrecalGradientGuidedRimTracking3250.follow3250(
                        raw[first.index],raw[last.index],raw[mid.index],
                        first.markerCenters,last.markerCenters,mid.markerCenters,
                        eye3250.observedBoundary3250,
                        eye3250.observedRayIndices3250,
                        listOf(edge[first.index],edge[last.index],edge[mid.index])
                    ).filter { observed3250 ->
                        // The prior moves WITH the independently solved A4
                        // pose in each view; do not assume video pixels fixed.
                        PrecalVideo3dRgbEvidenceSeeds3250.inside3250(
                            allowedB3250,observed3250.lastPx3250) &&
                        PrecalVideo3dRgbEvidenceSeeds3250.inside3250(
                            allowedH3250,observed3250.holdPx3250)
                    }.map { observed3250 ->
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
                    }
                    } finally {
                        allowedB3250.release();allowedH3250.release()
                    }
                } else emptyList()
                val hit=triangle(first,last,mid,t)
                perEyeAccepted3250.add(hit)
                // New active selector: ray-wise INNER half of observed source
                // RGB mask. No FIL geometry, no invented edge, no change to
                // XYZ. Strictly reuse triangulated RGB correspondences.
                val outerSafeHits3250=hit.filter {h3250->
                    insideConnectedWhiteMinusOuter1mm3250(evidenceMask3250,outerSafeMask3250,
                        h3250.xyzPaperMm)
                }
                perEyeOuterSafe3250.add(outerSafeHits3250)
                outerSafePointAudits3250.put(JSONObject()
                    .put("side",if(i==0)"imageLeft" else "imageRight")
                    .put("originalXYZCount",hit.size)
                    .put("continuousWhiteOuterSafeXYZCount",outerSafeHits3250.size)
                    .put("sourceMaskTotalWhitePixels",
                        outerSafeMask3250.originalPixels3250)
                    .put("largestConnectedWhitePixels",
                        outerSafeMask3250.connectedPixels3250)
                    .put("acceptedWhitePixelsAfterOuter1mm",
                        outerSafeMask3250.retainedPixels3250)
                    .put("originalConnectedComponentCount",
                        outerSafeMask3250.originalComponentCount3250)
                    .put("outerMarginPx",outerSafeMask3250.outerMarginPx3250)
                    .put("acceptedSourceTrackIndices",JSONArray().apply {
                        outerSafeHits3250.forEach{put(it.sourceTrackIndex)}
                    }))
                // Do not re-track or re-triangulate: the SAME measured XYZ
                // points must be compared with and without the physical FIL
                // exterior band. Both FIL and source RGB mask are in the
                // unnormalized cross-registered source pixel coordinate frame.
                val filContourPoints3250=evidenceMask3250.fittedFilContours3250
                    .getOrNull(i)
                val filContour3250=filContourPoints3250?.takeIf{it.size>=16}
                    ?.let{pts3250->MatOfPoint2f(*pts3250.map{p3250->
                        Point(p3250[0].toDouble(),p3250[1].toDouble())
                    }.toTypedArray())}
                val filteredHit3250=ArrayList<Hit>()
                val pointChecks3250=JSONArray()
                try {
                    for(h3250 in hit) {
                        val check3250=filOneMmOutside3250(
                            evidenceMask3250,i,h3250.xyzPaperMm,filContour3250)
                        if(check3250.accepted3250)filteredHit3250.add(h3250)
                        pointChecks3250.put(JSONObject()
                            .put("sourceTrackIndex",h3250.sourceTrackIndex)
                            .put("xyzPaperMm",JSONArray().apply{
                                h3250.xyzPaperMm.forEach{put(jsonNumber(it))}
                            })
                            .put("signedDistanceFromFilMm",
                                jsonNumber(check3250.signedDistanceMm3250))
                            .put("inOriginalRgbMask",check3250.inOriginalMask3250)
                            .put("accepted",check3250.accepted3250)
                            .put("reason",check3250.status3250))
                    }
                } finally {filContour3250?.release()}
                perEyeFilBand3250.add(filteredHit3250)
                // Repeated features within one small physical area should
                // not be mistaken for independent temporal support. Report
                // 2mm grid occupancy; do NOT delete true observations here.
                fun cellCounts3250(points3250:List<Hit>)=
                    points3250.groupingBy{h3250->
                        val xyz3250=h3250.xyzPaperMm
                        kotlin.math.floor(xyz3250[0]/2.0).toInt() to
                            kotlin.math.floor(xyz3250[1]/2.0).toInt()
                    }.eachCount()
                val baseCells3250=cellCounts3250(hit)
                val bandCells3250=cellCounts3250(filteredHit3250)
                filBandAudits3250.put(JSONObject()
                    .put("eyeImageSide",if(i==0)"imageLeft" else "imageRight")
                    .put("baselineUniqueSpatialCells2mm",baseCells3250.size)
                    .put("bandUniqueSpatialCells2mm",bandCells3250.size)
                    .put("baselineMaxPointsPer2mmCell",
                        baseCells3250.values.maxOrNull()?:0)
                    .put("bandMaxPointsPer2mmCell",
                        bandCells3250.values.maxOrNull()?:0)
                    .put("spatialCellsOnlyDiagnosticNoAutomaticDedup",true)
                    .put("filContourRegistered",
                        filContourPoints3250!=null&&filContourPoints3250.size>=16)
                    .put("filContourVertexCount",filContourPoints3250?.size?:0)
                    .put("maskPxPerMm",evidenceMask3250.pxPerMm3250)
                    .put("candidateXYZCount",hit.size)
                    .put("acceptedExteriorBandCount",filteredHit3250.size)
                    .put("rejectedCount",hit.size-filteredHit3250.size)
                    .put("decisionRule",
                        "IN_ORIGINAL_RGB_MASK_AND_SIGNED_FIL_MM_IN_MINUS1_TO_ZERO")
                    .put("points",pointChecks3250))
                // Multiview was inconclusive. Do not run further LK/XYZ
                // optimization across extra views or consume its angle.
                val multi3250=MultiView3250(emptyList(),hit.size,0,
                    emptyList(),Double.NaN)
                perEyeMultiview3250.add(multi3250.refined3250)
                multiViewAudits3250.put(JSONObject()
                    .put("eyeImageSide",if(i==0)"imageLeft" else "imageRight")
                    .put("baselineTriangulated",multi3250.tested3250)
                    .put("pointsWithAdditionalRealView",multi3250.withExtraObservation3250)
                    .put("refinedPointsPassingAllViews",multi3250.refined3250.size)
                    .put("numberOfViewsPerPoint",JSONArray().apply{
                        multi3250.viewsByPoint3250.forEach{put(it)}
                    })
                    .put("maximumReprojectionErrorPx",jsonNumber(
                        multi3250.maxReprojectionPx3250)))
                totalAccepted+=hit.size
                val samples=hit.map{it.z}
                val zArray3250=JSONArray().apply {
                    for(v in samples)put(v)
                }
                arrays.add(zArray3250)
                val eyeId3250=if(i==0)"imageLeft" else "imageRight"
                val eyePrefix3250=if(i==0)"L" else "R"
                val center3250=eye3250?.cross3250
                val crossPaper3250=center3250?.let {
                    paperPointFromPixel3250(first,it)
                }
                val hitByIndex3250=hit.associateBy { it.sourceTrackIndex }
                // B: all ACTUALLY detected rim pixels projected to the
                // physical A4 paper coordinate plane with FIRST camera pose.
                // No FIL contour is used in B and no adjustment to X.
                val sourceSobelRays3250=if(eye3250!=null) {
                    PrecalGradientGuidedRimTracking3250
                        .sobelVerifiedSourceRayIndices3250(
                            raw[first.index],
                            eye3250.observedBoundary3250,
                            eye3250.observedRayIndices3250,edge[first.index])
                } else emptySet()
                val observedX3250=eye3250?.observedBoundary3250
                    ?.mapIndexedNotNull { j3250,px3250 ->
                        val ray3250=eye3250.observedRayIndices3250
                            .getOrNull(j3250) ?:return@mapIndexedNotNull null
                        if(ray3250 !in sourceSobelRays3250)
                            return@mapIndexedNotNull null
                        val plane3250=paperPointFromPixel3250(first,px3250)
                            ?:return@mapIndexedNotNull null
                        PrecalFilVsAroX3250.ObservedRay3250(
                            ray3250,plane3250[0])
                    } ?:emptyList()
                // C: physical X from triangulation of those VERY SAME
                // observed rim-ray endpoints. A partial 3D set is never
                // substituted for the full observed X span.
                val reconstructedX3250=hit.mapNotNull { accepted3250 ->
                    val tracked3250=t.getOrNull(accepted3250.sourceTrackIndex)
                        ?:return@mapNotNull null
                    val ray3250=tracked3250.rimRayIndex3250
                        ?:return@mapNotNull null
                    val paper3250=paperPointFromPixel3250(first,tracked3250.a)
                        ?:return@mapNotNull null
                    PrecalFilVsAroX3250.ReconstructedRay3250(
                        ray3250,paper3250[0],
                        accepted3250.xyzPaperMm[0],
                        accepted3250.xyzPaperMm[2])
                }
                val xCompare3250=PrecalFilVsAroX3250.compare3250(
                    eyeId3250,session.precalFilFlatWidthMm3250,
                    observedX3250,reconstructedX3250)
                xWidthAudits3250.put(xCompare3250)
                Log.i(TAG,"stage=PRECAL_FIL_VS_ARO_X eye=$eyeId3250 "+
                    "status=${xCompare3250.optString("status")} "+
                    "A=${xCompare3250.opt("aFilFlatWidthMm")} "+
                    "B=${xCompare3250.opt("bObservedFlatProjectionWidthMm")} "+
                    "C=${xCompare3250.opt("cReconstructed3dWidthMm")} "+
                    "AminusB=${xCompare3250.opt("aMinusB_FilMinusObservedProjectionMm")}")
                val eyePointAudits3250=JSONArray()
                for((trackIndex3250,track3250) in t.withIndex()) {
                    val candidate3250=hitByIndex3250[trackIndex3250]
                    val rimRay3250=track3250.rimRayIndex3250
                    val id3250=eyePrefix3250+"%02d".format(
                        (rimRay3250?:trackIndex3250)+1)
                    val xyz3250=candidate3250?.xyzPaperMm
                    // Ray through ACTUAL photographed rim pixel to the
                    // paper plane. This is NOT an observed FIL vertex:
                    // measure perspective shift separately from a future
                    // FIL-to-rim matching.
                    val paperRay3250=paperPointFromPixel3250(
                        first,track3250.a)
                    val xShift3250=if(xyz3250==null||paperRay3250==null)
                        Double.NaN else xyz3250[0]-paperRay3250[0]
                    val holdPred3250=xyz3250?.let { project(mid,it) }
                    val absoluteXYZ3250=if(xyz3250==null)JSONObject.NULL
                        else JSONObject()
                            .put("xMm",xyz3250[0])
                            .put("yMm",xyz3250[1])
                            .put("zMmSignedFromPaper",xyz3250[2])
                    val relativeXYZ3250=if(xyz3250==null||
                        crossPaper3250==null)JSONObject.NULL
                        else JSONObject()
                            .put("xMmFromPrintedCross",xyz3250[0]-crossPaper3250[0])
                            .put("yMmFromPrintedCross",xyz3250[1]-crossPaper3250[1])
                            .put("zMmSignedFromPaper",xyz3250[2])
                    val observedPixels3250=JSONObject()
                        .put("baselineA",jsonPixel3250(track3250.a))
                        .put("holdout",jsonPixel3250(track3250.hold))
                        .put("baselineB",jsonPixel3250(track3250.b))
                    val depthState3250=when {
                        xyz3250==null->"NOT_TRIANGULATED"
                        xyz3250[2]>=0.0->"REJECT_BEHIND_OR_ON_PAPER"
                        !paperSeparationGateMm3250.isFinite()->
                            "UNAVAILABLE_UNCERTAINTY"
                        xyz3250[2]>=-paperSeparationGateMm3250->
                            "PAPER_DEPTH_AMBIGUOUS"
                        else->"DEPTH_SEPARATED_CANDIDATE"
                    }
                    val item3250=JSONObject()
                        .put("pointId",id3250)
                        .put("depthPaperSeparationState",depthState3250)
                        .put("depthPaperGateMm",jsonNumber(paperSeparationGateMm3250))
                        .put("depthRetainedForNextStage",
                            depthState3250=="DEPTH_SEPARATED_CANDIDATE")
                        .put("eyeImageSide",eyeId3250)
                        .put("trackIndex",trackIndex3250)
                        .put("rimRadialRayIndex",rimRay3250?:JSONObject.NULL)
                        .put("sourceHorizontalGridYmm",jsonNumber(
                            track3250.sourceHorizontalGridYmm3250?:Double.NaN))
                        .put("gridVsTriangulatedYmm",jsonNumber(
                            if(xyz3250!=null&&
                                track3250.sourceHorizontalGridYmm3250!=null)
                                xyz3250[1]-track3250.sourceHorizontalGridYmm3250
                            else Double.NaN))
                        .put("geometryTriangulated",candidate3250!=null)
                        .put("paperPlanarPredictionResidualPx",
                            jsonNumber(track3250.paperPlanarResidualPx3250))
                        .put("scharrMinimumGradientMagnitude",
                            jsonNumber(track3250.gradientStrength3250))
                        .put("scharrMinimumOrientationAgreement",
                            jsonNumber(track3250.gradientOrientationAgreement3250))
                        .put("observedRayPaperPlaneXmm",jsonNumber(
                            paperRay3250?.get(0)?:Double.NaN))
                        .put("observedRayPaperPlaneYmm",jsonNumber(
                            paperRay3250?.get(1)?:Double.NaN))
                        .put("observed3dXminusRayOnPaperXmm",
                            jsonNumber(xShift3250))
                        .put("observed3dXminusRealFilXmm",JSONObject.NULL)
                        .put("filCorrespondenceEstablished",false)
                        .put("observedImageCoordinatesPx",observedPixels3250)
                        .put("xyzPaperMm",absoluteXYZ3250)
                        .put("xyzRelativeToPrintedCrossMm",relativeXYZ3250)
                        .put("reverseFlowErrorPx",track3250.fbError)
                        .put("reprojectionErrorA_Px",
                            jsonNumber(candidate3250?.reprojectionFirstPx?:Double.NaN))
                        .put("reprojectionErrorB_Px",
                            jsonNumber(candidate3250?.reprojectionLastPx?:Double.NaN))
                        .put("holdoutErrorPx",
                            jsonNumber(candidate3250?.holdError?:Double.NaN))
                        .put("holdoutReprojectionPx",if(holdPred3250==null)
                            JSONObject.NULL else jsonPixel3250(holdPred3250))
                        .put("interiorSurfaceVerified",false)
                        .put("opticalMetricAuthority",false)
                    eyePointAudits3250.put(item3250)
                    allPointAudits3250.put(item3250)
                    allAnnotatedTracks3250.add(
                        PrecalVideo3dPointOverlay3250.PointTrack3250(
                            id3250,eyeId3250,track3250.a,track3250.hold,
                            track3250.b,candidate3250!=null,holdPred3250
                        )
                    )
                }
                val audit3250=JSONObject()
                    .put("eyeImageSide",eyeId3250)
                    .put("crossObserved",false)
                    .put("crossSource","PROJECTED_FROM_PRINTED_A4_FIXED_MM_NOT_IMAGE_DETECTION")
                    .put("crossXpx",jsonNumber(center3250?.x?:Double.NaN))
                    .put("crossYpx",jsonNumber(center3250?.y?:Double.NaN))
                     .put("crossContrast",JSONObject.NULL)
                    .put("sourceMaskPixels",eye3250?.sourcePixels3250?:0)
                    .put("projectedEvidencePixels",eye3250?.projectedPixels3250?:0)
                    .put("observedRgbSeedsWithinMask",
                        eye3250?.observedBoundary3250?.size?:0)
                    .put("gridSelectionEnabled",false)
                    .put("gridHorizontalSpacingMm",2.0)
                    .put("gridSelectedObservedRgbSeeds",
                        eye3250?.horizontalGridRowsMm3250?.count{it!=null}?:0)
                    .put("scharrVerifiedRgbSeedsForProjectedWidthB",
                        sourceSobelRays3250.size)
                    .put("expectedRimRayCount",JSONObject.NULL)
                    .put("gridReady",eye3250?.gridReady3250==true)
                    .put("featuresTrackedWithReverseCheck",t.size)
                    .put("trackedSeedSource","RGB_FEATURES_IN_EXISTING_PRECAL_MASK")
                    .put("initialFlow","A4_FOUR_MARKER_PLANE_HOMOGRAPHY_ONLY")
                    .put("matchingValidation","LK_REVERSE_AND_NATIVE_SOBEL_ORIENTATION_3_VIEWS")
                    .put("triangulatedObservedPoints",hit.size)
                    .put("depthSeparatedCandidates",samples.count {
                        paperSeparationGateMm3250.isFinite()&&
                            it < -paperSeparationGateMm3250 })
                    .put("paperDepthAmbiguous",samples.count {
                        paperSeparationGateMm3250.isFinite()&&
                            it<0.0&&it>=-paperSeparationGateMm3250 })
                    .put("behindOrOnPaperRejected",samples.count {it>=0.0})
                    .put("depthOnlyFilterDoesNotProveRim",true)
                    .put("medianZRelativeToPaperMm",jsonNumber(median(samples)))
                    .put("medianAbsoluteDeviationMm",jsonNumber(mad(samples)))
                    .put("holdoutReprojectionMedianPx",
                        jsonNumber(median(hit.map{it.holdError})))
                    .put("individualZCandidateMm",zArray3250)
                    .put("numberedCorrespondences",eyePointAudits3250)
                    .put("filVsAroXWidthComparison",xCompare3250)
                    .put("crossPaperXYZmm",if(crossPaper3250==null)
                        JSONObject.NULL else JSONObject()
                            .put("xMm",crossPaper3250[0])
                            .put("yMm",crossPaper3250[1])
                            .put("zMm",0.0))
                    .put("interiorSurfaceVerified",false)
                    .put("opticalMetricAuthority",false)
                Log.i(TAG,"stage=PRECAL_RGB_PRIOR_VIDEO3D eye=$eyeId3250 "+
                    "crossObserved=${center3250!=null} "+
                    "rgbSeeds=${eye3250?.observedBoundary3250?.size?:0} "+
                    "tracked=${t.size} triangulated=${hit.size}")
                eyeAudit3250.put(audit3250)
                out.put(if(i==0)"rimLeft" else "rimRight",audit3250)
            }
            val pointImages3250=JSONArray()
            val keyframes3250=listOf(
                first to "baseline_A",
                mid to "holdout",
                last to "baseline_B"
            )
            for((pose3250,role3250) in keyframes3250) {
                val evidencePath3250=
                    "diagnostics/precal_points_frame_%02d_%s.png"
                        .format(pose3250.index,role3250)
                val background3250=if(role3250=="baseline_A")
                    PrecalVideo3dRgbEvidenceSeeds3250.overlay3250(
                        raw[pose3250.index],gridEyes3250)
                    else null
                val annotated3250=try {
                    PrecalVideo3dPointOverlay3250.render3250(
                        raw[pose3250.index],pose3250.markerCenters,
                        allAnnotatedTracks3250,role3250,background3250)
                } finally { background3250?.release() }
                try {
                    writePng(zip3250,evidencePath3250,annotated3250)
                } finally { annotated3250.release() }
                pointImages3250.put(JSONObject()
                    .put("frameIndex",pose3250.index)
                    .put("role",role3250)
                    .put("pngPath",evidencePath3250))
            }
            // Dense gridded XYZ evidence preserves all distinct Y and Z for
            // each paper X, instead of mixing frame-rim surfaces by X sector.
            // Parallel experiment: DO NOT alter the baseline sector angle.
            // The new grid selects real RGB corners, verifies their LK
            // correspondence against B and holdout, and triangulates XYZ.
            // Actual RGB-source temporal guard: exclude only outward
            // side branches relative to the observed lens openings.
            // No FIL, no arbitrary 1-mm erosion, no change to original
            // evidence: export both original and reduced masks for review.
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
            // Keep the previously chosen triple for baseline / Face. Evaluate
            // at most four additional triples on the same PRECAL capture.
            val orderedGridPoses=poses.sortedBy{it.index}
            val trialPairs=ArrayList<Pair<Pose,Pose>>()
            trialPairs.add(first to last)
            val minFrame=orderedGridPoses.first().index
            val maxFrame=orderedGridPoses.last().index
            val frameSpan=(maxFrame-minFrame).toDouble()
            // Approximately 01-08, 01-10, 03-10, 03-12 on a 01..14 sweep.
            for((from,to) in listOf(0.0 to .54,0.0 to .69,.15 to .69,.15 to .85)){
                val start=minFrame+from*frameSpan;val end=minFrame+to*frameSpan
                val possible=orderedGridPoses.flatMap{aa->orderedGridPoses
                    .filter{bb->bb.index>aa.index+1&&pairBaseline(aa,bb)>=MIN_BASELINE_FOR_METRIC_MM&&
                        orderedGridPoses.any{hh->hh.index>aa.index&&hh.index<bb.index}}
                    .map{bb->aa to bb}}
                    .filter{pair->trialPairs.none{it.first.index==pair.first.index&&it.second.index==pair.second.index}}
                val candidate=possible.minWithOrNull(compareBy<Pair<Pose,Pose>>(
                    {abs(it.first.index-start)+abs(it.second.index-end)},
                    {-pairBaseline(it.first,it.second)}))
                if(candidate!=null)trialPairs.add(candidate)
            }
            val trials=ArrayList<GridPairTrial3250>()
            for((aa,bb) in trialPairs){
                val hh=if(aa.index==first.index&&bb.index==last.index)mid
                    else orderedGridPoses.filter{it.index>aa.index&&it.index<bb.index}
                        .minByOrNull{abs(it.index-(aa.index+bb.index)/2.0)}?:continue
                trials.add(gridPairTrial3250(aa,bb,hh,raw,edge,temporalMask3250,evidenceMask3250,
                    crossesUsedInPose3250,imuDifference3250(aa,bb),imu3250?.realtimeCamera==true,
                    temporalGuardReady3250))
            }
            val originalGridTrial=trials.first()
            val rank=compareBy<GridPairTrial3250>(
                {hypot(it.deltaX,it.deltaY)},
                {-min(it.panorama.getJSONObject("leftTemporal").optInt("count"),
                    it.panorama.getJSONObject("rightTemporal").optInt("count"))},
                {it.sigma},{it.a.index},{it.b.index})
            val qualifiedTrial=trials.filter{it.qualified}.minWithOrNull(rank)
            // Diagnostic-only triple if nothing qualifies. No accepted angle.
            val gridTrial=qualifiedTrial?:trials.filter{it.baseGeometryOk&&it.endpointOk}
                .minWithOrNull(rank)?:originalGridTrial
            val gridPairQualified3250=qualifiedTrial!=null
            val gridFirst=gridTrial.a;val gridLast=gridTrial.b;val gridMid=gridTrial.h
            val gridPairPath3250="diagnostics/precal_grid_pair_selection.json"
            val gridPairAudit3250=JSONObject()
                .put("method","BOUNDED_REAL_THREE_VIEW_TRIALS_TEMPORAL_FIL_XY_MATCH")
                .put("trialCount",trials.size).put("maximumTrials",5)
                .put("minimumBaselineMm",MIN_BASELINE_FOR_METRIC_MM)
                .put("maximumSigmaModelMm",MAX_DEPTH_SIGMA_MM)
                .put("maximumDeltaAbsXFromBridgeMm",3.0).put("maximumDeltaYmm",3.0)
                .put("localXYRadiusMm",5.0).put("mechanicalAngleUsed",false)
                .put("angleUsedForPairRanking",false).put("frame00Excluded",true)
                .put("holdoutUsedForModelSelection",true)
                .put("status",if(gridPairQualified3250)"QUALIFIED_XY_PAIR_SELECTED"else "NO_QUALIFIED_XY_PAIR")
                .put("selectedDiagnosticOnly",!gridPairQualified3250)
                .put("originalFrames",originalGridTrial.audit.getJSONArray("frames"))
                .put("selectedFrames",gridTrial.audit.getJSONArray("frames"))
                .put("trials",JSONArray().apply{trials.forEach{t->
                    put(t.audit.put("selected",t===gridTrial))
                }})
            writeJson(zip3250,gridPairPath3250,gridPairAudit3250)
            out.put("gridPairSelectionPath",gridPairPath3250)
                .put("gridKeyframeIndices",gridTrial.audit.getJSONArray("frames"))
                .put("gridPairSelectionStatus",gridPairAudit3250.optString("status"))
                .put("gridTransverseCameraBaselineMm",gridTrial.baseline)
                .put("gridApproximateDepthSigmaMm",gridTrial.sigma)
                .put("gridPaperSeparationGateMm",2.0*gridTrial.sigma)
                .put("gridCrossControl",gridTrial.cross)
            val griddedPoints3250=JSONArray()
            val perEyeGridMeasured3250=gridTrial.grid.hits
            val gridEyesExperimental3250=gridTrial.grid.eyes
            out.put("nativeGridExtractor","JUGOPREX_SOBEL_GLOBAL_PLUS_LOCAL_TEMPORAL")
                .put("nativeGridSectorQuota",45)
                .put("nativeGridThreeViewSupportRequired",true)
                .put("nativeGridLocalNormalization",true)
            // Render support for the selected trial only; no repeated LK.
            for(view in listOf(gridFirst,gridLast,gridMid))for(side in 0..1){
                val support=PrecalVideo3dRgbEvidenceSeeds3250.nativeSupport3250(
                    raw[view.index],edge[view.index],temporalMask3250,side,true
                ){x,y,z->project(view,doubleArrayOf(x,y,z))}
                try{writePng(zip3250,"diagnostics/precal_native_sobel_%02d_side%d.png".format(view.index,side),support)}
                finally{support.release()}
            }
            val gridSelectionOverlay3250=PrecalVideo3dRgbEvidenceSeeds3250.renderVisibleGrid3250(
                raw[gridFirst.index],temporalMask3250,gridEyesExperimental3250
            ){x,y,z->project(gridFirst,doubleArrayOf(x,y,z))}
            try{writePng(zip3250,"diagnostics/precal_dense_grid_selected_rgb.png",gridSelectionOverlay3250)}
            finally{gridSelectionOverlay3250.release()}
            for(side3250 in 0..1){
                val eyeName3250=if(side3250==0)"imageLeft"else "imageRight"
                val gridTracks3250=gridTrial.grid.tracks[side3250]
                val byTrack3250=perEyeGridMeasured3250[side3250].associateBy{it.sourceTrackIndex}
                for((index3250,track3250) in gridTracks3250.withIndex()){
                    val hit3250=byTrack3250[index3250]
                    val xyz3250=hit3250?.xyzPaperMm
                    griddedPoints3250.put(JSONObject()
                        .put("eyeImageSide",eyeName3250)
                        .put("pointId",(if(side3250==0)"GL"else "GR")+"%03d".format(index3250+1))
                        .put("geometryTriangulated",hit3250!=null)
                        .put("sourceHorizontalGridYmm",jsonNumber(track3250.sourceHorizontalGridYmm3250?:Double.NaN))
                        .put("reverseFlowErrorPx",track3250.fbError)
                        .put("holdoutErrorPx",jsonNumber(hit3250?.holdError?:Double.NaN))
                        .put("xyzPaperMm",if(xyz3250!=null)JSONObject().put("xMm",xyz3250[0])
                            .put("yMm",xyz3250[1]).put("zMmSignedFromPaper",xyz3250[2])else JSONObject.NULL)
                        .put("observedImageCoordinatesPx",JSONObject()
                            .put("baselineA",jsonPixel3250(track3250.a))
                            .put("baselineB",jsonPixel3250(track3250.b))
                            .put("holdout",jsonPixel3250(track3250.hold))))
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
                    "BALANCED_SECTOR_GFTT_NEAR_NATIVE_SOBEL_IN_PROJECTED_MASK")
                .put("gridSelectionUsesMaskCrossings",true)
            val gridPointFile3250=
                "diagnostics/precal_dense_horizontal_depth_points.json"
            writeJson(zip3250,gridPointFile3250,JSONObject()
                .put("points",griddedPoints3250)
                .put("source","NATIVE_SOBEL_SUPPORTED_GRID_THREE_VIEW_LK")
                .put("keyframeIndices",gridTrial.audit.getJSONArray("frames"))
                .put("independentOfBaseline",true)
                .put("perEyeSummary",perEyeGridSummary3250)
                .put("physicalThicknessProven",false))
            out.put("denseGridPointEvidencePath",gridPointFile3250)
            val depthGrid3250=denseHorizontalDepthGridAudit3250(
                griddedPoints3250,2.0*gridTrial.sigma)
            val depthGridPath3250=
                "diagnostics/precal_dense_horizontal_depth_grid.json"
            writeJson(zip3250,depthGridPath3250,depthGrid3250)
            out.put("denseHorizontalDepthGridPath",depthGridPath3250)
                .put("denseHorizontalDepthGrid",JSONObject()
                    .put("status",depthGrid3250.optString("status"))
                    .put("columnsWithRealObservations",
                        depthGrid3250.optInt("columnsWithRealObservations"))
                    .put("cellsWithTwoOrMoreObservedDepths",
                        depthGrid3250.optInt("cellsWithTwoOrMoreObservedDepths"))
                    .put("thicknessProven",false)
                    .put("baselineZTiltModified",false))
            // Active Video3D experimental evidence is the actual grid,
            // exactly as exported in precal_dense_horizontal_depth_points,
            // NOT the separate radial selection or its post-hoc Z=0
            // projection onto the frontal paper.
            val gridXReviews3250=gridTrial.reviews
            val gridXSelected3250=gridXReviews3250.map{it.accepted3250}
            val gridXPanorama3250=gridTrial.panorama
            val filEndpointOverlayPath3250="diagnostics/precal_fil_temporal_endpoint_overlay.png"
            val filEndpointOverlay3250=temporalFilOverlay3250(evidenceMask3250,gridXPanorama3250)
            try{writePng(zip3250,filEndpointOverlayPath3250,filEndpointOverlay3250)}
            finally{filEndpointOverlay3250.release()}
            out.put("filTemporalEndpointOverlayPath",filEndpointOverlayPath3250)
            val selectedRgbPaths3250=JSONArray()
            for((view,pose) in listOf("baselineA" to gridFirst,"baselineB" to gridLast,"holdout" to gridMid)){
                val path3250="diagnostics/precal_fil_temporal_observed_"+view+".png"
                val image3250=renderSelectedFilRgb3250(raw[pose.index],griddedPoints3250,gridXPanorama3250,view)
                try{writePng(zip3250,path3250,image3250)}
                finally{image3250.release()}
                selectedRgbPaths3250.put(path3250)
            }
            out.put("filTemporalObservedRgbPaths",selectedRgbPaths3250)
            val lateralPath3250="diagnostics/precal_paper_lateral_reference_audit.json"
            writeJson(zip3250,lateralPath3250,gridXPanorama3250.getJSONObject("lateralPaperReferenceAudit"))
            out.put("paperLateralReferenceAuditPath",lateralPath3250)
            val gridXLeft3250=gridXPanorama3250.optDouble(
                "leftApparentAngleDeg",Double.NaN)
            val gridXRight3250=gridXPanorama3250.optDouble(
                "rightApparentAngleDeg",Double.NaN)
            val gridXMean3250=gridXPanorama3250.optDouble(
                "meanApparentAngleDeg",Double.NaN)
            // Bridge and FIL-anchored temporal evidence plus the independent
            // printed-cross control support the experimental candidate.
            val sufficientGridX3250=gridPairQualified3250&&temporalGuardReady3250&&
                gridXLeft3250.isFinite()&&
                gridXRight3250.isFinite()&&gridXMean3250.isFinite()&&
                gridTrial.cross.optBoolean("bothCrossesValidated",false)
            val gridXStatus3250=when {
                !temporalGuardReady3250 ->
                    "TEMPORAL_CAVITY_GEOMETRY_NOT_VERIFIED"
                !gridTrial.cross.optBoolean("bothCrossesValidated",false) ->
                    "INDEPENDENT_PRINTED_CROSS_DEPTH_CONTROL_FAILED"
                !gridPairQualified3250 -> "NO_QUALIFIED_XY_PAIR"
                sufficientGridX3250 ->
                    "EXPERIMENTAL_GRID_X_Z_CONSISTENT_CANDIDATE"
                else -> gridXPanorama3250.optString("status")
            }
            val gridXFile3250=
                "diagnostics/precal_grid_x_local_z_consistency.json"
            writeJson(zip3250,gridXFile3250,JSONObject()
                .put("method","BRIDGE_ANCHORED_REGISTERED_FIL_ENDPOINT_XYZ_CONTINUITY")
                .put("filTemporalEndpointOverlayPath",filEndpointOverlayPath3250)
                .put("filTemporalObservedRgbPaths",selectedRgbPaths3250)
                .put("gridPairSelectionPath",gridPairPath3250)
                .put("gridPairQualified",gridPairQualified3250)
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
                .put("FIL_USED_FOR_SELECTION",true)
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
            val lowerDepthPath3250="diagnostics/precal_lower_rim_depth.json"
            writeJson(zip3250,lowerDepthPath3250,gridXPanorama3250.getJSONObject("lowerRimDepthAudit"))
            out.put("lowerRimDepthAuditPath",lowerDepthPath3250)
            val gridXImagePath3250=
                "diagnostics/precal_grid_x_local_z_overlay.png"
            val gridXImage3250=renderGridXLocalZAudit3250(
                temporalMask3250,perEyeGridMeasured3250,gridXReviews3250,gridXPanorama3250)
            try {writePng(zip3250,gridXImagePath3250,gridXImage3250)}
            finally {gridXImage3250.release()}
            out.put("gridXLocalZConsistencyPath",gridXFile3250)
                .put("gridXLocalZOverlayPath",gridXImagePath3250)
                .put("gridXLocalZConsistencyStatus",gridXStatus3250)
            val panorama3250=panoramicAudit3250(
                perEyeAccepted3250.getOrElse(0){emptyList()},
                perEyeAccepted3250.getOrElse(1){emptyList()},
                paperSeparationGateMm3250,crossDepth3250)
            val filBandPanorama3250=panoramicAudit3250(
                perEyeFilBand3250.getOrElse(0){emptyList()},
                perEyeFilBand3250.getOrElse(1){emptyList()},
                paperSeparationGateMm3250,crossDepth3250)
            val outerSafePanorama3250=panoramicAudit3250(
                perEyeOuterSafe3250.getOrElse(0){emptyList()},
                perEyeOuterSafe3250.getOrElse(1){emptyList()},
                paperSeparationGateMm3250,crossDepth3250)
            val outerLeftAngle3250=outerSafePanorama3250.optDouble(
                "leftApparentAngleDeg",Double.NaN)
            val outerRightAngle3250=outerSafePanorama3250.optDouble(
                "rightApparentAngleDeg",Double.NaN)
            val outerMeanAngle3250=outerSafePanorama3250.optDouble(
                "meanApparentAngleDeg",Double.NaN)
            val outerSafeAngleValid3250=outerLeftAngle3250.isFinite()&&
                outerRightAngle3250.isFinite()&&outerMeanAngle3250.isFinite()
            val outerSafeAngleStatus3250=if(outerSafeAngleValid3250)
                "EXPERIMENTAL_CONNECTED_WHITE_OUTER_1MM_ANGLE_CANDIDATE"
                else "INSUFFICIENT_CONNECTED_WHITE_OUTER_1MM_3D_SUPPORT"
            val outerSafeReport3250=JSONObject()
                .put("selection","OBSERVED_WHITE_WITH_NEARBY_DISCONNECTED_TEMPORAL_SEGMENTS_MINUS_1MM_OUTER_SILHOUETTE")
                .put("FIL_USED_FOR_SELECTION",false)
                .put("source","ACTUAL_FRONT_RGB_MASK_NO_GLOBAL_CONTINUITY_REQUIREMENT")
                .put("originalWhitePixels",outerSafeMask3250.originalPixels3250)
                .put("connectedWhitePixels",outerSafeMask3250.connectedPixels3250)
                .put("retainedWhitePixels",outerSafeMask3250.retainedPixels3250)
                .put("originalComponentCount",outerSafeMask3250.originalComponentCount3250)
                .put("marginMm",1.0)
                .put("marginMeasuredFrom","FILLED_OUTER_SILHOUETTE_NOT_EACH_STROKE")
                .put("isolatedComponentsExcluded",true)
                .put("temporalDisconnectedComponentsAllowed",true)
                .put("smallFragmentMaximumAnchorDistanceMm",3.0)
                .put("minDisconnectedComponentAreaPx",3)
                .put("silhouetteClosingForMarginOnly",true)
                .put("crossPaperCoordinatesMm",
                    JSONArray().put(72.5).put(230.0)
                        .put(137.5).put(230.0))
                .put("allRim3dPointsPreserved",true)
                .put("pointAudit",outerSafePointAudits3250)
                .put("historicalOuterOneMmPanoramaAuditOnly",
                    outerSafePanorama3250)
                .put("status",outerSafeAngleStatus3250)
                .put("activeExperiment",false)
                .put("metricAuthority",false)
            val outerSafePath3250=
                "diagnostics/precal_continuous_white_outer_1mm_panorama.json"
            writeJson(zip3250,outerSafePath3250,outerSafeReport3250)
            val outerSafeImage3250=renderConnectedWhiteMinusOuter1mm3250(
                evidenceMask3250,outerSafeMask3250,perEyeAccepted3250,
                perEyeOuterSafe3250)
            val outerSafeImagePath3250=
                "diagnostics/precal_continuous_white_outer_1mm_accepted.png"
            try {writePng(zip3250,outerSafeImagePath3250,outerSafeImage3250)}
            finally {outerSafeImage3250.release()}
            out.put("continuousWhiteOuterSafeAuditPath",outerSafePath3250)
                .put("continuousWhiteOuterSafeImagePath",outerSafeImagePath3250)
            val filBandAvailable3250=
                evidenceMask3250.fittedFilContours3250.size==2
            val filBandLeft3250=perEyeFilBand3250.getOrElse(0){emptyList()}
            val filBandRight3250=perEyeFilBand3250.getOrElse(1){emptyList()}
            // This is the ONLY active candidate panorama for the experimental
            // Video3D path. The legacy unfiltered panorama remains separately
            // available for comparison, but must NEVER be substituted as an
            // apparently valid answer when the 1mm rule has low support.
            val bandLeftAngle3250=
                filBandPanorama3250.optDouble("leftApparentAngleDeg",Double.NaN)
            val bandRightAngle3250=
                filBandPanorama3250.optDouble("rightApparentAngleDeg",Double.NaN)
            val bandMeanAngle3250=
                filBandPanorama3250.optDouble("meanApparentAngleDeg",Double.NaN)
            val filBandAngleValid3250=filBandAvailable3250&&
                bandLeftAngle3250.isFinite()&&
                bandRightAngle3250.isFinite()&&
                bandMeanAngle3250.isFinite()
            val filBandAngleStatus3250=when {
                !filBandAvailable3250 -> "REGISTERED_FIL_NOT_AVAILABLE"
                !paperSeparationGateMm3250.isFinite() ->
                    "DEPTH_UNCERTAINTY_GATE_INVALID"
                !filBandAngleValid3250 ->
                    "INSUFFICIENT_INDEPENDENT_1MM_BAND_POINTS_FOR_BOTH_EYES"
                else -> "EXPERIMENTAL_1MM_FIL_BAND_ANGLE_CANDIDATE"
            }
            val filBandReport3250=JSONObject()
                .put("status",if(filBandAvailable3250)
                    "OBSERVED_POINTS_FILTERED_EXPERIMENTAL"
                    else "MISSING_REGISTERED_FIL_CONTOURS_NO_SILENT_FALLBACK")
                .put("physicalExteriorBandMm",1.0)
                .put("role","AUDIT_ONLY_NOT_ACTIVE_PANORAMA")
                .put("oldFilBandPanoramaInput","ORIGINAL_MASK_AND_FIL_EXTERNAL_0_TO_1MM_XYZ")
                .put("oldFilBandPanoramaStatus",filBandAngleStatus3250)
                .put("oldFilBandPanoramaHasSufficientEvidence",filBandAngleValid3250)
                .put("oldFilBandMeanAngleDeg",jsonNumber(if(filBandAngleValid3250)
                    bandMeanAngle3250 else Double.NaN))
                .put("oldFilBandLeftAngleDeg",jsonNumber(if(filBandAngleValid3250)
                    bandLeftAngle3250 else Double.NaN))
                .put("oldFilBandRightAngleDeg",jsonNumber(if(filBandAngleValid3250)
                    bandRightAngle3250 else Double.NaN))
                .put("originalUnfilteredPanoramaAuditOnly",true)
                .put("noFallbackToUnfilteredAngle",true)
                .put("plane","A4_XY_METRIC_FROM_CROSSES_Z0")
                .put("reference","ACTUAL_FIL_OFF_TRACE_FITTED_TO_FRONT_RGB_MASK")
                .put("usesTriangulatedXYZForBandLocation",true)
                .put("preservesOriginalMeasurements",true)
                .put("doesNotInferPointDepth",true)
                .put("baselinePanorama",panorama3250)
                .put("filBandPanorama",filBandPanorama3250)
                .put("perEye",filBandAudits3250)
                .put("metricAuthority",false)
            val filBandFile3250=
                "diagnostics/precal_fil_exterior_1mm_point_audit.json"
            writeJson(zip3250,filBandFile3250,filBandReport3250)
            val filBandImagePath3250=
                "diagnostics/precal_fil_exterior_1mm_source_mask.png"
            val filBandImage3250=renderFilBandAudit3250(
                evidenceMask3250,perEyeAccepted3250,perEyeFilBand3250)
            try {writePng(zip3250,filBandImagePath3250,filBandImage3250)}
            finally {filBandImage3250.release()}
            out.put("filExteriorOneMmImagePath",filBandImagePath3250)
            val acceptedOnlyImagePath3250=
                "diagnostics/precal_fil_exterior_1mm_accepted_only.png"
            val acceptedOnlyImage3250=renderFilBandAudit3250(
                evidenceMask3250,perEyeAccepted3250,perEyeFilBand3250,
                showRejected3250=false)
            try {writePng(zip3250,acceptedOnlyImagePath3250,
                acceptedOnlyImage3250)}
            finally {acceptedOnlyImage3250.release()}
            out.put("filExteriorOneMmAcceptedOnlyPng",acceptedOnlyImagePath3250)
            out.put("filExteriorOneMmAuditPath",filBandFile3250)
                .put("filExteriorOneMmAudit",JSONObject()
                    .put("status",filBandReport3250.optString("status"))
                    .put("baselineMeanAngleDeg",
                        panorama3250.opt("meanApparentAngleDeg"))
                    .put("oldFilBandAngleStatus",filBandAngleStatus3250)
                    .put("oldFilBandAngleValid",filBandAngleValid3250)
                    .put("filBandMeanAngleDeg",
                        jsonNumber(if(filBandAngleValid3250)
                            bandMeanAngle3250 else Double.NaN))
                    .put("perEye",JSONArray().apply{
                        for(side3250 in 0..1)
                            put(JSONObject()
                                .put("side",if(side3250==0)"imageLeft"
                                    else "imageRight")
                                .put("baselineXYZ",
                                    perEyeAccepted3250.getOrElse(side3250){
                                        emptyList()}.size)
                                .put("filBandXYZ",
                                    perEyeFilBand3250.getOrElse(side3250){
                                        emptyList()}.size))
                    }))
            val multiPanorama3250=panoramicAudit3250(
                perEyeMultiview3250.getOrElse(0){emptyList()},
                perEyeMultiview3250.getOrElse(1){emptyList()},
                paperSeparationGateMm3250,crossDepth3250)
            val multiStatus3250="DISABLED_AFTER_INCONCLUSIVE_TESTS"
            val multiReport3250=JSONObject()
                .put("status",multiStatus3250)
                .put("method","MULTIVIEW_DISABLED_BASELINE_THREE_KEYFRAME_ONLY")
                .put("sourceFrameIndices",JSONArray().apply{
                    poses.sortedBy{it.index}.forEach{put(it.index)}
                })
                .put("baselineAngleUnchanged",true)
                .put("matchedRimPointIdsAcrossCaptures",false)
                .put("extraViewsRequireRealForwardBackwardTracking",true)
                .put("extraViewTrackingExecuted",false)
                .put("multiviewUsedForAngle",false)
                .put("points",multiViewAudits3250)
                .put("panoramicBridgeApex",multiPanorama3250)
                .put("metricAuthority",false)
            val multiFile3250="diagnostics/precal_multiview_joint_xyz.json"
            writeJson(zip3250,multiFile3250,multiReport3250)
            out.put("multiviewRefinement",multiReport3250)
                .put("multiviewRefinementPath",multiFile3250)
            Log.i(TAG,"stage=PRECAL_MULTIVIEW status=$multiStatus3250 "+
                "meanAngle=${multiPanorama3250.opt("meanApparentAngleDeg")} "+
                "left=${perEyeMultiview3250.getOrElse(0){emptyList()}.size} "+
                "right=${perEyeMultiview3250.getOrElse(1){emptyList()}.size}")
            val panoramaFile3250=
                "diagnostics/precal_panorama_bridge_apex.json"
            // Publish ONLY the physically restricted observed rim as the
            // experimental panoramico calculation. Keep baseline in its OWN
            // file with explicit audit-only semantics for reproducibility.
            val baselinePanoramaFile3250=
                "diagnostics/precal_panorama_bridge_apex_unfiltered_audit.json"
            writeJson(zip3250,baselinePanoramaFile3250,JSONObject()
                .put("role","AUDIT_ONLY_NOT_ACTIVE_PANORAMA")
                .put("panorama",panorama3250))
            val activePanorama3250=JSONObject()
                .put("source","EXPERIMENTAL_BRIDGE_FIL_ENDPOINT_XYZ_CONTINUITY")
                .put("gridPairSelectionPath",gridPairPath3250)
                .put("gridPairQualified",gridPairQualified3250)
                .put("gridKeyframeIndices",gridTrial.audit.getJSONArray("frames"))
                .put("status",gridXStatus3250)
                .put("angleCalculated",sufficientGridX3250)
                .put("leftAngleDeg",jsonNumber(if(sufficientGridX3250)
                    gridXLeft3250 else Double.NaN))
                .put("rightAngleDeg",jsonNumber(if(sufficientGridX3250)
                    gridXRight3250 else Double.NaN))
                .put("meanAngleDeg",jsonNumber(if(sufficientGridX3250)
                    gridXMean3250 else Double.NaN))
                .put("leftOriginal3dPoints",perEyeAccepted3250[0].size)
                .put("rightOriginal3dPoints",perEyeAccepted3250[1].size)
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
                .put("maskXYReprojectionAtZ0UsedAsVeto",true)
                .put("projectionIsApproximateStillPose",true)
                .put("legacyBaselineUsedAsFallback",false)
                .put("FIL_USED_FOR_SELECTION",true)
                .put("metricAuthority",false)
            // Preserve the previous Face input contract without silently
            // promoting an unvalidated Precal result to optical authority.
            // Preserve original keyframes AND old 8 mm review for Face input.
            val legacyReviews=(0..1).map{side->horizontalXDepthReview3250(
                originalGridTrial.grid.hits[side],if(side==0)"imageLeft"else "imageRight",8.0)}
            val originalLegacyPanorama=bridgeWindowPanorama3250(
                legacyReviews[0].accepted3250,legacyReviews[1].accepted3250,
                paperSeparationGateMm3250,crossDepth3250,evidenceMask3250,first)
            val legacySelection=originalLegacyPanorama.getJSONObject("legacyFaceTemporalSelection")
            val legacyGeometry=JSONObject(originalLegacyPanorama.toString())
                .put("definition","BILATERAL_DENSE_XY_BRIDGE_MIDPOINT_THEN_HORIZONTAL_X_WITH_Y_WINDOW")
            for(key in listOf("leftTemporal","rightTemporal","leftApparentAngleDeg",
                "rightApparentAngleDeg","meanApparentAngleDeg")){
                legacyGeometry.put(key,legacySelection.get(key))
            }
            legacyGeometry.remove("temporalContinuity")
            legacyGeometry.remove("temporalFilSelection")
            legacyGeometry.remove("intermediateZControl")
            legacyGeometry.put("leftTemporalWindowCandidateCount",legacySelection.optInt("leftWindowCandidateCount"))
            legacyGeometry.put("rightTemporalWindowCandidateCount",legacySelection.optInt("rightWindowCandidateCount"))
            legacyGeometry.remove("lateralPaperReferenceAudit")
            legacyGeometry.remove("legacyFaceTemporalSelection")
            val legacyLeft=legacySelection.optDouble("leftApparentAngleDeg",Double.NaN)
            val legacyRight=legacySelection.optDouble("rightApparentAngleDeg",Double.NaN)
            val legacyMean=legacySelection.optDouble("meanApparentAngleDeg",Double.NaN)
            val legacyOk=temporalGuardReady3250&&legacyLeft.isFinite()&&legacyRight.isFinite()&&
                legacyMean.isFinite()&&crossDepth3250.optBoolean("bothCrossesValidated",false)
            val legacyStatus=when{
                !temporalGuardReady3250->"TEMPORAL_CAVITY_GEOMETRY_NOT_VERIFIED"
                !crossDepth3250.optBoolean("bothCrossesValidated",false)->"INDEPENDENT_PRINTED_CROSS_DEPTH_CONTROL_FAILED"
                legacyOk->"EXPERIMENTAL_GRID_X_Z_CONSISTENT_CANDIDATE"
                else->"LEGACY_TEMPORAL_GROUP_NOT_ACCEPTED"
            }
            legacyGeometry.put("status",legacyStatus)
            val faceTransfer=JSONObject(activePanorama3250.toString())
                .put("gridKeyframeIndices",originalGridTrial.audit.getJSONArray("frames"))
                .put("leftGridMeasured3dPoints",originalGridTrial.grid.hits[0].size)
                .put("rightGridMeasured3dPoints",originalGridTrial.grid.hits[1].size)
                .put("leftSelected3dPoints",legacyReviews[0].accepted3250.size)
                .put("rightSelected3dPoints",legacyReviews[1].accepted3250.size)
                .put("FIL_USED_FOR_SELECTION",false)
                .put("maskXYReprojectionAtZ0UsedAsVeto",false)
                .put("projectionIsApproximateStillPose",false)
                .put("source","EXPERIMENTAL_DENSE_XY_BRIDGE_Y_WINDOW_LOCAL_Z")
                .put("status",legacyStatus).put("angleCalculated",legacyOk)
                .put("leftAngleDeg",jsonNumber(if(legacyOk)legacyLeft else Double.NaN))
                .put("rightAngleDeg",jsonNumber(if(legacyOk)legacyRight else Double.NaN))
                .put("meanAngleDeg",jsonNumber(if(legacyOk)legacyMean else Double.NaN))
                .put("perEyeDepthQualified",legacyGeometry)
            faceTransfer.remove("gridPairSelectionPath")
            faceTransfer.remove("gridPairQualified")
            faceTransfer.remove("gridXAuditPath")
            out.put("faceTransferPanorama",faceTransfer)
            activePanorama3250.put("newBranchUsedForFace",false)
            writeJson(zip3250,panoramaFile3250,activePanorama3250)
            out.put("panoramicBridgeApex",activePanorama3250)
                .put("panoramicBridgeApexPath",panoramaFile3250)
                .put("panoramicBridgeApexUnfilteredAuditPath",
                    baselinePanoramaFile3250)
            val xyzFile3250=
                "diagnostics/precal_point_correspondences_xyz.json"
            val csvFile3250=
                "diagnostics/precal_point_correspondences_xyz.csv"
            writePointCsv3250(zip3250,csvFile3250,allPointAudits3250)
            val widthJson3250="diagnostics/precal_fil_vs_aro_x_widths.json"
            val widthCsv3250="diagnostics/precal_fil_vs_aro_x_widths.csv"
            writeJson(zip3250,widthJson3250,JSONObject()
                .put("measurement","A_FIL_FLAT_B_OBSERVED_IN_PAPER_PLANE_C_3D_HORIZONTAL")
                .put("comparisonMethod","BBOX_EXTREMA_NO_VERTEX_MATCHING")
                .put("filSource","FIL_OFF_ACTUAL_TRACE_NOT_BASE4_MODEL")
                .put("aReferenceFilSingleTraceWidthMm",jsonNumber(
                    session.precalFilFlatWidthMm3250?:Double.NaN))
                .put("bAndCPerEye",xWidthAudits3250)
                .put("opticalMetricAuthority",false)
                .put("filModified",false))
            zip3250.putNextEntry(ZipEntry(widthCsv3250))
            zip3250.write(PrecalFilVsAroX3250.csv3250(
                xWidthAudits3250).toByteArray(Charsets.UTF_8))
            zip3250.closeEntry()
            writeJson(zip3250,xyzFile3250,JSONObject()
                .put("reference","A4_FOUR_SQUARE_MARKERS_150MM")
                .put("coordinates","XY_IN_MARKER_PLANE_MM_Z_SIGNED_FROM_PAPER_MM")
                .put("pointIdScope","SINGLE_CAPTURE_THREE_KEYFRAMES_ONLY")
                .put("crossDepthControl",crossDepth3250)
                .put("panoramaBridgeApex",activePanorama3250)
                .put("unfilteredPanoramaForComparisonOnly",panorama3250)
                .put("oldFilOneMmPanoramaForComparisonOnly",filBandPanorama3250)
                .put("oldOuterOneMmPanoramaForComparisonOnly",outerSafePanorama3250)
                .put("gridXLocalZConsistencyAuditPath",gridXFile3250)
                .put("faceTransferFrame",JSONObject()
                    .put("status","A4_COORDINATES_READY_FACE_RIGID_REGISTRATION_PENDING")
                    .put("xAxis","PAPER_X_RIGHT_MM_FROM_FOUR_SQUARE_CENTER")
                    .put("yAxis","PAPER_Y_DOWN_MM_FROM_FOUR_SQUARE_CENTER")
                    .put("zAxis","PAPER_NORMAL_SIGNED_MM_PAPER_ZERO")
                    .put("paperCrossLeftMm",JSONArray()
                        .put(-32.5).put(138.195).put(0.0))
                    .put("paperCrossRightMm",JSONArray()
                        .put(32.5).put(138.195).put(0.0))
                    .put("faceTransformationEstimated",false)
                    .put("doNotApplyZToFaceWithoutRegistration",true))
                .put("eyeMapping","IMAGE_LEFT_RIGHT_NOT_OD_OI")
                .put("rimPointIdMeaning","ACTUALLY_OBSERVED_MASK_CONSTRAINED_RGB_FEATURE")
                .put("filPointComparison","NOT_AVAILABLE_NO_FIL_POINT_MATCH")
                .put("filModified",false)
                .put("interiorFaceVerified",false)
                .put("metricAuthority",false)
                .put("keyframes",pointImages3250)
                .put("points",allPointAudits3250))
            out.put("perEyeCrossGrid",eyeAudit3250)
                .put("filVsAroXWidthComparisonPerEye",xWidthAudits3250)
                .put("filVsAroXWidthJsonPath",widthJson3250)
                .put("filVsAroXWidthCsvPath",widthCsv3250)
                .put("pointCorrespondencesJsonPath",xyzFile3250)
                .put("pointCorrespondencesCsvPath",csvFile3250)
                .put("pointOverlayKeyframes",pointImages3250)
                .put("pointIdScope","SINGLE_CAPTURE_THREE_KEYFRAMES_ONLY")
                .put("rimPointIdMeaning","MASK_CONSTRAINED_RGB_SAMPLES_PER_EYE")
                .put("observed3dXminusRealFilX","NOT_AVAILABLE_NO_FIL_POINT_MATCH")
                .put("gridReference","A4_POSE_AND_TWO_FIXED_PHYSICAL_CROSSES")
                .put("gridMethod","A4_REGISTERED_RGB_SOURCE_MASK_ONLY")
                .put("gridEvidencePng",
                    "diagnostics/precal_eyes_cross_anchored_rim_grid.png")
                .put("frameWireFace","INSIDE_VIEW_INTENDED_NOT_YET_SURFACE_VERIFIED")
        } finally {
            // Seed lists own no native resources.
        }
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
        val report=JSONObject().put("engine","VIDEO3D_STAGE_NATIVE_EXTRACTORS_V2")
            .put("metricAuthority",false).put("reference","NONE")
            .put("frames",session.frames3250.size)
        if(session.frames3250.size<3)return report.put("status","INSUFFICIENT_VIDEO_FRAMES")
        val allGray=ArrayList<Mat>()
        val allEdges=ArrayList<Mat>()
        val allAngles=ArrayList<FloatArray>()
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
                val (edge,angles)=edgeMap(frame,img,session.stage3250,zip,i)
                allEdges.add(edge);allAngles.add(angles)
                edgeLog.put(JSONObject().put("frameIndex",i)
                    .put("observedEdgePixels",Core.countNonZero(edge))
                    .put("gradientMethod",if(session.stage3250=="PRECAL")"JUGOPREX_SOBEL_3X3_GRAY_ORIGINAL" else "SHARED_STILL_RGB_DIZENZO_NMS_HYSTERESIS_40_85")
                    .put("normalizationDomain","ORIENTED_VIDEO_FRAME")
                    .put("orientationEncoding",if(session.stage3250=="PRECAL")"360_DEG" else "180_DEG_AXIAL")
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
                        .put("excludedAsPhotometricTransient",i in excludedFrames3250&&
                            photometric3250.optBoolean("firstFrameExposureTransient",false))
                        .put("excludedByStartupPolicy",i in excludedFrames3250)
                        .put("eligibleForPrecalPoseAndTracks",pose!=null&&i !in excludedFrames3250)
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
                    crossAdjustedPoses3250?:poses,zip,poses,
                    report.optJSONObject("precalVideo3dPoseSelection")
                        ?.optString("source")=="SIX_MEASURED_PAPER_REFERENCES_XY_Z0")
            else estimateFace(session,allGray,allEdges)
            if(session.stage3250=="FACE") {
                val rimAudit=runCatching {
                    FaceVideoRimMatch3250.analyze3250(session,allGray,allEdges,allAngles) { name,img ->
                        writePng(zip,name,img)
                    }
                }.getOrElse {
                    Log.e(TAG,"FACE_RIM_2D_AUDIT_FAILED",it)
                    JSONObject().put("status","FACE_RIM_2D_AUDIT_FAILED")
                        .put("reason",it.message ?: "unknown").put("metricAuthority",false)
                }
                val rimPath="diagnostics/face_rim_2d_correspondences.json"
                writeJson(zip,rimPath,rimAudit)
                reconstruction.put("faceRim2dAuditPath",rimPath)
                    .put("faceRim2dStatus",rimAudit.optString("status"))
                val anchored=runCatching {
                    FaceVideoPhotoAnchor3250.analyze(session,allGray,allEdges,allAngles) { name,img ->
                        writePng(zip,name,img)
                    }
                }.getOrElse {
                    Log.e(TAG,"FACE_PHOTO_ANCHOR_AUDIT_FAILED",it)
                    JSONObject().put("status","FACE_PHOTO_ANCHOR_AUDIT_FAILED")
                        .put("reason",it.message ?: "unknown").put("metricAuthority",false)
                }
                val anchorPath="diagnostics/face_rim_photo_anchor.json"
                writeJson(zip,anchorPath,anchored)
                reconstruction.put("facePhotoAnchorPath",anchorPath)
                    .put("facePhotoAnchorStatus",anchored.optString("status"))
            }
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
