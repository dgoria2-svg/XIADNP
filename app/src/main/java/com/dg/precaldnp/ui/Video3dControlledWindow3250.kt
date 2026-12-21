package com.dg.precaldnp.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageFormat
import android.graphics.YuvImage
import android.graphics.Matrix
import android.os.Environment
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import androidx.camera.core.ImageProxy
import com.dg.precaldnp.vision.FaceDepthAudit3250
import com.dg.precaldnp.vision.DnpMeasurementResult3250
import org.json.JSONArray
import org.json.JSONObject
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfByte
import org.opencv.core.MatOfFloat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc
import org.opencv.video.Video
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.Executors
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Dual 1-second 3D acquisition experiment, ISOLATED from DNP decisions.
 *
 * PRECAL: grayscale analysis frames with paper A4 as a future metric anchor.
 * FACE: the same frames plus timestamped, actual MediaPipe observations.
 * Neither a flat homography nor MediaPipe normalized Z is metric depth.
 * This audit explicitly does not reconstruct or authorize Z/mm.
 */
internal class Video3dControlledWindow3250(private val stage3250: String) {
    companion object {
        private const val TAG3250="VIDEO3D_CONTROL3250"
        const val PRECAL_RESULTS_PREFS3250="precal_video3d_results_3250"
        const val PRECAL_RESULTS_KEY_PREFIX3250="panorama_"
        fun precalResultsToken3250(session3250:Session3250):String? =
            session3250.frames3250.firstOrNull()?.let {
                "${it.sensorNs3250}_${it.uptimeMs3250}"
            }

        private const val DURATION_MS3250=1000L
        private const val MAX_FRAMES3250=36
        private const val MAX_PRECAL_FRAMES3250=24
        private const val PRECAL_SAMPLE_SPACING_MS3250=200L
        private val writer3250=Executors.newSingleThreadExecutor { job3250 ->
            Thread(job3250,"DNPxIA-Video3D-Audit").apply { isDaemon=true }
        }
        fun exportAsync3250(ctx3250:Context,session3250:Session3250) {
            val appCtx3250=ctx3250.applicationContext
            val diagnostics = FacePoseReview3250.enabled(appCtx3250)
            // Face results come from the winning still. The Face video is audit-only.
            if (!diagnostics && session3250.stage3250 != "PRECAL") return
            // Register synchronously, before ResultsPrecal can launch Face.
            val token = if (session3250.stage3250 == "PRECAL") precalResultsToken3250(session3250) else null
            val job = token?.let { PrecalSweepGate3250.begin(it) ?: return }
            writer3250.execute {
                try {
                    if (!diagnostics) {
                        measurePrecal3250(appCtx3250, session3250)
                        return@execute
                    }
                    val link3250=save3250(appCtx3250,session3250,job)
                    Log.i(TAG3250,"stage=ARCHIVE_SAVED mode=${session3250.stage3250} "+
                        "uri=$link3250 frames=${session3250.frames3250.size} "+
                        "landmarkObservations=${session3250.landmarks3250.size} "+
                        "metricZ=false opticalMetricsChanged=false")
                } catch(t3250:Throwable) {
                    if (token != null) {
                        val prefs = appCtx3250.getSharedPreferences(PRECAL_RESULTS_PREFS3250,Context.MODE_PRIVATE)
                        val key = PRECAL_RESULTS_KEY_PREFIX3250 + token
                        // A later ZIP failure must never invalidate an already published measurement.
                        if (!prefs.contains(key)) {
                            prefs.edit().putString(key, JSONObject()
                                .put("status",if (diagnostics) "ARCHIVE_FAILED" else "SWEEP_FAILED")
                                .put("reason",t3250.javaClass.simpleName).toString()).apply()
                        }
                    }
                    Log.e(TAG3250,"stage=ARCHIVE_FAILED mode=${session3250.stage3250} "+
                        "reason=${t3250.javaClass.simpleName}:${t3250.message}",t3250)
                } finally {
                    job?.finish()
                }
            }
        }
        private fun median3250(a3250:List<Double>):Double {
            if(a3250.isEmpty())return Double.NaN
            val s3250=a3250.sorted()
            return if(s3250.size%2==1)s3250[s3250.size/2]
                else (s3250[s3250.size/2-1]+s3250[s3250.size/2])/2
        }
        private fun trackMotion3250(a3250:Frame3250,b3250:Frame3250):JSONObject {
            val out3250=JSONObject().put("firstMs",a3250.uptimeMs3250)
                .put("lastMs",b3250.uptimeMs3250)
                .put("metricDepthAuthority",false)
            if(a3250.width3250!=b3250.width3250 ||
                a3250.height3250!=b3250.height3250 ||
                a3250.rotation3250!=b3250.rotation3250) {
                return out3250.put("status","INCOMPATIBLE_BUFFER_GEOMETRY")
            }
            val width3250=a3250.width3250
            val height3250=a3250.height3250
            val mA3250=Mat(height3250,width3250,CvType.CV_8UC1)
            val mB3250=Mat(height3250,width3250,CvType.CV_8UC1)
            val points3250=MatOfPoint()
            val initial3250=MatOfPoint2f()
            val tracked3250=MatOfPoint2f()
            val status3250=MatOfByte()
            val error3250=MatOfFloat()
            try {
                mA3250.put(0,0,a3250.gray3250)
                mB3250.put(0,0,b3250.gray3250)
                Imgproc.goodFeaturesToTrack(mA3250,points3250,250,0.015,9.0)
                val seeds3250=points3250.toArray()
                if(seeds3250.size<12)return out3250.put("status","INSUFFICIENT_FEATURES")
                initial3250.fromArray(*seeds3250)
                Video.calcOpticalFlowPyrLK(mA3250,mB3250,initial3250,tracked3250,status3250,error3250)
                val found3250=tracked3250.toArray()
                val ok3250=status3250.toArray()
                val displacements3250=ArrayList<Double>()
                var inside3250=0
                for(i3250 in seeds3250.indices) {
                    if(i3250>=ok3250.size || i3250>=found3250.size ||
                        ok3250[i3250].toInt()==0)continue
                    val p3250=seeds3250[i3250];val q3250=found3250[i3250]
                    if(q3250.x<0||q3250.y<0||q3250.x>=width3250||q3250.y>=height3250)continue
                    val dx3250=q3250.x-p3250.x;val dy3250=q3250.y-p3250.y
                    displacements3250.add(kotlin.math.hypot(dx3250,dy3250))
                    inside3250++
                }
                out3250.put("trackedFeatures",inside3250)
                val shift3250=median3250(displacements3250)
                out3250.put("medianFeatureMotionPx",if(shift3250.isFinite())shift3250 else JSONObject.NULL)
                out3250.put("status",if(inside3250>=12)"MOTION_OBSERVED_NOT_3D" else "INSUFFICIENT_TRACKS")
                return out3250
            } finally {
                mA3250.release();mB3250.release();points3250.release()
                initial3250.release();tracked3250.release()
                status3250.release();error3250.release()
            }
        }
        private fun faceLandmarkMotion3250(pose3250:List<Landmark3250>):JSONObject {
            val out3250=JSONObject().put("observations",pose3250.size)
                .put("metricDepthMm",JSONObject.NULL)
                .put("cameraVsHeadMotionSeparated",false)
            if(pose3250.size<2)return out3250.put("status","INSUFFICIENT_LANDMARK_TIMESTAMPS")
            val a3250=pose3250.first();val b3250=pose3250.last()
            val dx3250=(b3250.irisLeftX3250+b3250.irisRightX3250-
                a3250.irisLeftX3250-a3250.irisRightX3250)/2.0
            val dy3250=(b3250.irisLeftY3250+b3250.irisRightY3250-
                a3250.irisLeftY3250-a3250.irisRightY3250)/2.0
            val faceShift3250=kotlin.math.hypot(dx3250,dy3250)
            fun delta3250(x3250:Float?,y3250:Float?):Any {
                if(x3250==null || y3250==null || !x3250.isFinite() || !y3250.isFinite())
                    return JSONObject.NULL
                return (y3250-x3250).toDouble()
            }
            val startDistance3250=a3250.irisDepthHypothesisMm3250()
            val endDistance3250=b3250.irisDepthHypothesisMm3250()
            return out3250.put("status","RELATIVE_FACE_POSE_OBSERVED")
                .put("irisNominalDepthStartMm",startDistance3250 ?: JSONObject.NULL)
                .put("irisNominalDepthEndMm",endDistance3250 ?: JSONObject.NULL)
                .put("irisNominalDepthChangeMm",if(startDistance3250!=null&&endDistance3250!=null)
                    endDistance3250-startDistance3250 else JSONObject.NULL)
                .put("irisDepthMetricAuthority",false)
                .put("irisMidpointImageMotionPx",faceShift3250)
                .put("deltaYawDeg",delta3250(a3250.yawDeg3250,b3250.yawDeg3250))
                .put("deltaPitchDeg",delta3250(a3250.pitchDeg3250,b3250.pitchDeg3250))
                .put("deltaRollDeg",delta3250(a3250.rollDeg3250,b3250.rollDeg3250))
                .put("deltaIrisLeftNormalizedZ",delta3250(a3250.leftZ3250,b3250.leftZ3250))
                .put("deltaIrisRightNormalizedZ",delta3250(a3250.rightZ3250,b3250.rightZ3250))
        }

        // The reconstructor writes diagnostic entries as a side effect.
        // Release consumes the same analysis without storing any ZIP or image.
        private fun measurePrecal3250(ctx:Context, session:Session3250) {
            val manifest = JSONObject().put("illuminationCompleted",session.illuminationCompleted3250)
            val discard = object : java.io.OutputStream() {
                override fun write(b:Int) = Unit
                override fun write(b:ByteArray, off:Int, len:Int) = Unit
            }
            ZipOutputStream(discard).use { zip ->
                zip.setLevel(java.util.zip.Deflater.NO_COMPRESSION)
                analyze3250(session,zip,manifest)
            }
            publishSweep3250(ctx,session,manifest,null)
        }

        private fun analyze3250(session:Session3250, zip:ZipOutputStream, manifest:JSONObject) {
            session.freeLensDebug3250 = session.stage3250 == "PRECAL"
            manifest.put("evidenceReconstruction",
                Video3dEvidenceReconstructor3250.analyzeAndWrite3250(session,zip))
        }

        private fun publishSweep3250(ctx3250:Context,s3250:Session3250,
            manifest3250:JSONObject,archiveUri:String?) {
            precalResultsToken3250(s3250)?.let { token3250 ->
                val reconstruction3250=manifest3250
                    .optJSONObject("evidenceReconstruction")
                    ?.optJSONObject("reconstruction")
                val panorama3250=reconstruction3250
                    ?.optJSONObject(FaceSweepC3250.KEY)
                val cross3250=reconstruction3250
                    ?.optJSONObject("independentPrintedCrossDepthControl")
                val published3250=JSONObject()
                    .put("status",reconstruction3250?.optString("status")
                        ?:"NO_RECONSTRUCTION_RESULT")
                    .put(FaceSweepC3250.KEY,panorama3250?:JSONObject.NULL)
                    .put("panoramaFrame00",reconstruction3250
                        ?.optJSONObject("panoramaFrame00")?:JSONObject.NULL)
                    .put("printedCrossDepthControl",cross3250?:JSONObject.NULL)
                    .put("archiveUri",archiveUri)
                    .put("experimentalOnly",true)
                    .put("opticalMetricAuthority",false)
                if(s3250.freeLensDebug3250)published3250.put(LensBase3250.KEY,
                    LensBase3250.evidence(token3250,manifest3250))
                ctx3250.getSharedPreferences(
                    PRECAL_RESULTS_PREFS3250,Context.MODE_PRIVATE)
                    .edit().putString(
                        PRECAL_RESULTS_KEY_PREFIX3250+token3250,
                        published3250.toString()).apply()
            }
        }

        private fun save3250(ctx3250:Context,s3250:Session3250,job:PrecalSweepGate3250?):String {
            val rows3250=JSONArray()
            for((index3250,frame3250) in s3250.frames3250.withIndex()) {
                rows3250.put(JSONObject()
                    .put("index",index3250)
                    .put("uptimeMs",frame3250.uptimeMs3250)
                    .put("sensorTimeNs",frame3250.sensorNs3250)
                    .put("width",frame3250.width3250)
                    .put("height",frame3250.height3250)
                    .put("rotationDegrees",frame3250.rotation3250)
                    .put("format","YUV420_FULL_IF_CHROMA_PRESENT; Y_LOSSLESS")
                    .put("colorAvailable",frame3250.chromaNv213250!=null)
                    .put("orientedIntrinsics",frame3250.kOriented3250?.toJson3250() ?: JSONObject.NULL))
            }
            val poses3250=JSONArray()
            for(p3250 in s3250.landmarks3250)poses3250.put(p3250.toJson3250())
            val pairs3250=JSONArray()
            if(s3250.stage3250!="PRECAL" && s3250.frames3250.size>=2) {
                val n3250=s3250.frames3250.size
                pairs3250.put(trackMotion3250(s3250.frames3250.first(),s3250.frames3250[n3250/2]))
                pairs3250.put(trackMotion3250(s3250.frames3250[n3250/2],s3250.frames3250.last()))
                pairs3250.put(trackMotion3250(s3250.frames3250.first(),s3250.frames3250.last()))
            }
            val frameIntervals3250=s3250.frames3250.zipWithNext { a3250,b3250 ->
                (b3250.uptimeMs3250-a3250.uptimeMs3250).toDouble()
            }
            val elapsed3250=s3250.frames3250.lastOrNull()?.uptimeMs3250?.minus(
                s3250.frames3250.firstOrNull()?.uptimeMs3250 ?: 0L) ?: 0L
            val fps3250=if(elapsed3250>0)1000.0*(s3250.frames3250.size-1)/elapsed3250 else Double.NaN
            val manifest3250=JSONObject().put("type","DNPXIA_VIDEO3D_CONTROLLED_V1")
                .put("stage",s3250.stage3250)
                .put("experimentalOnly",true)
                .put("measurementAuthority",false)
                .put("metricDepthAvailable",false)
                .put("metricScaleAvailable",false)
                .put("estimatedZMm",JSONObject.NULL)
                .put("targetDurationMs",if(s3250.stage3250=="PRECAL")
                    PrecalLateralMotionGuide3250.MAX_WINDOW_MS3250 else DURATION_MS3250)
                .put("illuminationMode","CAMERAX_CONTINUOUS_LED_TORCH")
                .put("torchRequiredForBothStages",true)
                .put("torchOnConfirmedBeforeWindow",true)
                .put("illuminationCompleted",s3250.illuminationCompleted3250)
                .put("torchWarmupMs",120)
                .put("torchRecordingWatchdogMs",if(s3250.stage3250=="PRECAL")3400 else 1400)
                .put("torchOffConfirmationMayExceedWatchdogMs",true)
                .put("flashStillAfterTorchOff",s3250.stage3250!="PRECAL")
                .put("frame00Front",s3250.precalFrontAudit3250?:JSONObject.NULL)
                .put("imageEvidence","LOSSLESS_Y_PLUS_YUV_COLOR_JPEG")
                .put("edgeEvidenceComputedPerFrame",true)
                .put("edgeModel",if(s3250.stage3250=="PRECAL")"SOBEL_3X3_P998_A4_ONLY" else "CLAHE_SCHARR_GRADIENT_ORIENTATION_CANNY_40_85")
                .put("requestedFps",30)
                .put("deliveredFps",if(fps3250.isFinite())fps3250 else JSONObject.NULL)
                .put("deliveredFrames",s3250.frames3250.size)
                .put("landmarksCount",s3250.landmarks3250.size)
                .put("samplingStrategy","ImageAnalysis_KEEP_ONLY_LATEST; copies Y in analyzer; offline processing")
                .put("precalPlaneReference",if(s3250.stage3250=="PRECAL")"A4_WITH_KNOWN_MARKERS" else JSONObject.NULL)
                .put("facePoseReference",if(s3250.stage3250=="FACE")"MEDIAPIPE_LANDMARKS_RELATIVE_Z" else JSONObject.NULL)
                .put("warning","Motion is not automatically parallax. A4 poses or multi-view landmarks must be validated before triangulation. No mm from normalized MediaPipe Z.")
                .put("firstUptimeMs",s3250.startedAt3250)
                .put("lastUptimeMs",s3250.endedAt3250)
                .put("droppedOrInsufficient",s3250.frames3250.size<5)
                .put("frameIntervalsMsMedian",if(frameIntervals3250.isNotEmpty())median3250(frameIntervals3250) else JSONObject.NULL)
                .put("frames",rows3250)
                .put("landmarks",poses3250)
                .put("precalMinSampleSpacingMs",if(s3250.stage3250=="PRECAL")
                    PRECAL_SAMPLE_SPACING_MS3250 else JSONObject.NULL)
                .put("imageMotionDiagnostic",pairs3250)
                .put("precalGuidedLateralMotion",s3250.precalGuidanceAudit3250 ?: JSONObject.NULL)
                .put("precalFilFlatWidthMm",s3250.precalFilFlatWidthMm3250
                    ?.takeIf{it.isFinite()&&it>0.0} ?: JSONObject.NULL)
                .put("precalEvidencePrior",if(s3250.precalRgbEvidenceMask3250!=null)
                    "PRECAL_FRAME00_RGB_SOURCE_MASK_A4_CROSSES" else "UNAVAILABLE_NO_3D")
                .put("precalFilWidthSource",if(s3250.stage3250=="PRECAL")
                    "VALID_FLASH_OFF_FIL_BBOX_MM_OR_EXPLICITLY_ABSENT"
                    else JSONObject.NULL)
                .put("facePoseMotionAudit",if(s3250.stage3250=="FACE")
                    faceLandmarkMotion3250(s3250.landmarks3250) else JSONObject.NULL)
            val filename3250="VIDEO3D_${s3250.stage3250}_${System.currentTimeMillis()}.zip"
            val values3250=ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME,filename3250)
                put(MediaStore.MediaColumns.MIME_TYPE,"application/zip")
                put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/DNPxIA/Video3D")
                put(MediaStore.MediaColumns.IS_PENDING,1)
            }
            val resolver3250=ctx3250.contentResolver
            val uri3250=resolver3250.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values3250)
                ?:error("VIDEO3D_CANNOT_CREATE_ARCHIVE")
            try {
                val stream3250=resolver3250.openOutputStream(uri3250)
                    ?:error("VIDEO3D_CANNOT_OPEN_ARCHIVE")
                stream3250.use { output3250 ->
                    ZipOutputStream(output3250).use { zip3250 ->
                        if (s3250.stage3250 == "PRECAL") {
                            analyze3250(s3250,zip3250,manifest3250)
                            publishSweep3250(ctx3250,s3250,manifest3250,null)
                            job?.finish()
                        }
                        // Raw Y is lossless PGM; original YUV chroma is
                        // encoded to color JPEG only AFTER acquisition.
                        for((i3250,f3250) in s3250.frames3250.withIndex()) {
                            zip3250.putNextEntry(ZipEntry(String.format(Locale.US,"frames/%02d.pgm",i3250)))
                            val header3250="P5\n"+f3250.width3250.toString()+" "+
                                f3250.height3250.toString()+"\n255\n"
                            zip3250.write(header3250.toByteArray(StandardCharsets.US_ASCII))
                            zip3250.write(f3250.gray3250)
                            zip3250.closeEntry()
                            f3250.chromaNv213250?.let { uv3250 ->
                                val nv213250=ByteArray(f3250.gray3250.size+uv3250.size)
                                System.arraycopy(f3250.gray3250,0,nv213250,0,f3250.gray3250.size)
                                System.arraycopy(uv3250,0,nv213250,f3250.gray3250.size,uv3250.size)
                                val jpeg3250=ByteArrayOutputStream(50_000)
                                check(YuvImage(nv213250,ImageFormat.NV21,
                                    f3250.width3250,f3250.height3250,null)
                                    .compressToJpeg(android.graphics.Rect(0,0,f3250.width3250,f3250.height3250),90,jpeg3250)) {
                                    "VIDEO3D_JPEG_COLOR_ENCODING_FAILED"
                                }
                                zip3250.putNextEntry(ZipEntry(String.format(Locale.US,"rgb/%02d.jpg",i3250)))
                                zip3250.write(jpeg3250.toByteArray())
                                zip3250.closeEntry()
                            }
                        }
                        // Raw, unchanged PRECAL frontal RGB source evidence for audit.
                        s3250.precalRgbEvidenceMask3250?.let { mask3250 ->
                            zip3250.putNextEntry(ZipEntry(
                                "diagnostics/precal_existing_rgb_evidence.pgm"))
                            val header3250="P5\n"+
                                mask3250.width3250+" "+mask3250.height3250+
                                "\n255\n"
                            zip3250.write(header3250.toByteArray(
                                StandardCharsets.US_ASCII))
                            zip3250.write(mask3250.pixels3250)
                            zip3250.closeEntry()
                            // Persist the ACTUAL two registered FIL
                            // contours so this experiment can be audited
                            // externally without guessing any 2D registration.
                            val filGeometry3250=JSONObject()
                                .put("method","FIL_OFF_SHAPE_FITTED_TO_FRAME00_RGB")
                                .put("coordinateFrame","PRE_NORMALIZED_SOURCE_MASK_PX")
                                .put("metricAnchor","LEFT_CROSS_72_5_230_MM")
                                .put("pxPerMm",mask3250.pxPerMm3250.toDouble())
                                .put("exteriorBandWidthMm",1.0)
                                .put("contours",JSONArray().apply {
                                    mask3250.fittedFilContours3250.forEachIndexed{
                                        side3250,points3250->
                                        put(JSONObject()
                                            .put("side",if(side3250==0)
                                                "imageLeft" else "imageRight")
                                            .put("verticesPx",JSONArray().apply {
                                                points3250.forEach{p3250->
                                                    put(JSONArray()
                                                        .put(p3250[0])
                                                        .put(p3250[1]))
                                                }
                                            }))
                                    }
                                })
                            zip3250.putNextEntry(ZipEntry(
                                "diagnostics/precal_registered_fil_on_rgb_mask.json"))
                            zip3250.write(filGeometry3250.toString(2)
                                .toByteArray(StandardCharsets.UTF_8))
                            zip3250.closeEntry()
                            manifest3250.put("precalRegisteredFilSource",
                                "diagnostics/precal_registered_fil_on_rgb_mask.json")
                            manifest3250.put("precalEvidenceGeometry",JSONObject()
                                .put("width",mask3250.width3250)
                                .put("height",mask3250.height3250)
                                .put("pxPerMm",mask3250.pxPerMm3250.toDouble())
                                .put("leftCrossPx",JSONArray()
                                    .put(mask3250.leftCrossXpx3250)
                                    .put(mask3250.leftCrossYpx3250))
                                .put("leftCrossPaperMm",JSONArray().put(72.5).put(230.0))
                                .put("rightCrossPaperMm",JSONArray().put(137.5).put(230.0))
                                .put("source","PRECAL_FRONT_RGB_MASK_PRE_NORMALIZATION"))
                        }
                        s3250.imu3250?.let { imu3250 ->
                            val path3250="diagnostics/precal_imu_samples.json"
                            zip3250.putNextEntry(ZipEntry(path3250))
                            zip3250.write(imu3250.toJson().toString(2).toByteArray(StandardCharsets.UTF_8))
                            zip3250.closeEntry()
                            manifest3250.put("imuSamplesPath",path3250)
                        }
                        // All CPU-heavy image processing is OFF CameraX.
                        if (s3250.stage3250 != "PRECAL") analyze3250(s3250,zip3250,manifest3250)
                        if(FacePoseReview3250.enabled(ctx3250)){
                            val record=if(s3250.stage3250=="PRECAL"){
                                val token=precalResultsToken3250(s3250)
                                FacePoseReview3250.precal(token,manifest3250,s3250.precalStaticFil3250?.depth)
                            }else s3250.faceC3250
                            FacePoseReview3250.append(zip3250,manifest3250,s3250.stage3250,record)
                        }
                        val bytes3250=manifest3250.toString(2).toByteArray(StandardCharsets.UTF_8)
                        zip3250.putNextEntry(ZipEntry("manifest.json"))
                        zip3250.write(bytes3250)
                        zip3250.closeEntry()
                    }
                }
                val publish3250=ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING,0) }
                check(resolver3250.update(uri3250,publish3250,null,null)>0)
                if(s3250.stage3250=="PRECAL") {
                    precalResultsToken3250(s3250)?.let { token ->
                        val prefs = ctx3250.getSharedPreferences(PRECAL_RESULTS_PREFS3250,Context.MODE_PRIVATE)
                        val key = PRECAL_RESULTS_KEY_PREFIX3250 + token
                        prefs.getString(key,null)?.let { raw ->
                            val archived = JSONObject(raw).put("archiveUri",uri3250.toString())
                            prefs.edit().putString(key,archived.toString()).apply()
                        }
                    }
                }
                return uri3250.toString()
            } catch(t3250:Throwable) {
                resolver3250.delete(uri3250,null,null)
                throw t3250
            }
        }
    }

    data class SensorIntrinsics3250(
        val fx3250:Double,val fy3250:Double,val cx3250:Double,val cy3250:Double
    )
    data class OrientedIntrinsics3250(
        val fx3250:Double,val fy3250:Double,val cx3250:Double,val cy3250:Double
    ) {
        fun toJson3250():JSONObject=JSONObject()
            .put("fx",fx3250).put("fy",fy3250).put("cx",cx3250).put("cy",cy3250)
    }
    data class Frame3250(
        val uptimeMs3250:Long,val sensorNs3250:Long,
        val width3250:Int,val height3250:Int,val rotation3250:Int,
        val gray3250:ByteArray,
        val kOriented3250:OrientedIntrinsics3250?=null,
        val chromaNv213250:ByteArray?=null
    )
    data class Landmark3250(
        val uptimeMs3250:Long,val sensorNs3250:Long,
        val irisLeftX3250:Float,val irisLeftY3250:Float,
        val irisRightX3250:Float,val irisRightY3250:Float,
        val irisLeftDiameterPx3250:Float?,val irisRightDiameterPx3250:Float?,
        val yawDeg3250:Float?,val pitchDeg3250:Float?,val rollDeg3250:Float?,
        val leftZ3250:Float?,val rightZ3250:Float?,
        val fxPreviewPx3250:Double?,val fyPreviewPx3250:Double?
    ) {
        /** Nominal 11.7 mm iris is an explicit model assumption, NOT Z truth. */
        fun irisDepthHypothesisMm3250():Double? {
            val fx3250=fxPreviewPx3250?.takeIf { it.isFinite() && it>0 } ?:return null
            val diameters3250=listOfNotNull(
                irisLeftDiameterPx3250?.takeIf { it.isFinite()&&it>1f }?.toDouble(),
                irisRightDiameterPx3250?.takeIf { it.isFinite()&&it>1f }?.toDouble())
            if(diameters3250.isEmpty())return null
            return fx3250*11.7/(diameters3250.sum()/diameters3250.size)
        }
        fun toJson3250():JSONObject=JSONObject()
            .put("uptimeMs",uptimeMs3250)
            .put("sensorTimeNs",sensorNs3250)
            .put("irisLeftPx",JSONArray().put(irisLeftX3250).put(irisLeftY3250))
            .put("irisRightPx",JSONArray().put(irisRightX3250).put(irisRightY3250))
            .put("irisLeftDiameterPx",irisLeftDiameterPx3250?.takeIf{it.isFinite()} ?: JSONObject.NULL)
            .put("irisRightDiameterPx",irisRightDiameterPx3250?.takeIf{it.isFinite()} ?: JSONObject.NULL)
            .put("yawDeg",yawDeg3250?.takeIf{it.isFinite()} ?: JSONObject.NULL)
            .put("pitchDeg",pitchDeg3250?.takeIf{it.isFinite()} ?: JSONObject.NULL)
            .put("rollDeg",rollDeg3250?.takeIf{it.isFinite()} ?: JSONObject.NULL)
            .put("leftNormalizedZ",leftZ3250?.takeIf{it.isFinite()} ?: JSONObject.NULL)
            .put("rightNormalizedZ",rightZ3250?.takeIf{it.isFinite()} ?: JSONObject.NULL)
            .put("fxPreviewPx",fxPreviewPx3250?.takeIf{it.isFinite()} ?: JSONObject.NULL)
            .put("fyPreviewPx",fyPreviewPx3250?.takeIf{it.isFinite()} ?: JSONObject.NULL)
            .put("irisNominalDiameterMm",11.7)
            .put("irisCameraDistanceHypothesisMm",irisDepthHypothesisMm3250() ?: JSONObject.NULL)
            .put("irisHypothesisHasMetricAuthority",false)
            .put("normalizedZIsMetricMm",false)
    }
    data class Session3250(
        val stage3250:String,val startedAt3250:Long,val endedAt3250:Long,
        val frames3250:List<Frame3250>,val landmarks3250:List<Landmark3250>,
        val illuminationCompleted3250:Boolean,
        var precalGuidanceAudit3250:JSONObject?=null,
        // Attached ONLY when original FIL_OFF trace succeeds after video,
        // before experimental ZIP export. FACE unaffected.
        @Volatile var precalFilFlatWidthMm3250:Double?=null,
        // Same PRECAL frontal RGB evidence mask, unnormalized A4 frame bay.
        // Cross LEFT is physically X=72.5 mm, Y=230 mm in sheet coords.
        @Volatile var precalRgbEvidenceMask3250:PrecalRgbEvidenceMask3250?=null,
        val imu3250:Video3dImuCapture3250.Snapshot?=null,
        @Volatile var faceRimTemplate3250:FaceVideoRimMatch3250.Template3250?=null,
        @Volatile var facePhotoAnchor3250:FaceVideoPhotoAnchor3250.Reference?=null,
        @Volatile var precalStaticFil3250:PrecalBurst3250.StaticFil3250?=null,
        @Volatile var precalFrontAudit3250:JSONObject?=null,
        @Volatile var faceC3250:FaceCRecord3250?=null,
        var freeLensDebug3250:Boolean=false,
    )
    data class PrecalRgbEvidenceMask3250(
        val pixels3250:ByteArray,
        val width3250:Int,val height3250:Int,
        val pxPerMm3250:Float,
        val leftCrossXpx3250:Float,val leftCrossYpx3250:Float,
        // Actual FIL_OFF trace registered to the FRONT RGB source mask.
        // Two closed polygons, image-left then image-right, expressed
        // in the mask pixel coordinate system. Video3D diagnostic only.
        val fittedFilContours3250:List<List<FloatArray>> = emptyList()
    ) {
        init {
            require(width3250>0&&height3250>0&&
                pixels3250.size.toLong()==width3250.toLong()*height3250)
            require(pxPerMm3250.isFinite()&&pxPerMm3250>0f)
            require(leftCrossXpx3250.isFinite()&&leftCrossYpx3250.isFinite())
            require(fittedFilContours3250.isEmpty() ||
                (fittedFilContours3250.size==2 &&
                    fittedFilContours3250.all { contour3250 ->
                        contour3250.size>=16 &&
                        contour3250.all{p3250->
                            p3250.size==2&&p3250.all{it.isFinite()}
                        }
                    }))
        }
    }

    private val lock3250=Any()
    @Volatile private var running3250=false
    private var started3250=0L
    private val captured3250=ArrayList<Frame3250>(MAX_PRECAL_FRAMES3250)
    private val waypoints3250=mutableMapOf<String,Long>()

    fun retainWaypoint3250(sensorNs:Long,role:String) {
        synchronized(lock3250) {
            if(running3250 && captured3250.any { it.sensorNs3250==sensorNs })
                waypoints3250[role]=sensorNs
        }
    }
    private val measurements3250=ArrayList<Landmark3250>(8)

    private val imuCapture3250=Video3dImuCapture3250()
    fun begin3250(context3250:Context?=null,realtimeCamera3250:Boolean=false):Boolean=synchronized(lock3250) {
        if(running3250)return@synchronized false
        captured3250.clear();measurements3250.clear();waypoints3250.clear()
        started3250=SystemClock.uptimeMillis()
        if(stage3250=="PRECAL"&&context3250!=null)
            imuCapture3250.start(context3250,realtimeCamera3250)
        running3250=true
        Log.i(TAG3250,"stage=START mode=$stage3250 targetMs="+
            (if(stage3250=="PRECAL")PrecalLateralMotionGuide3250.MAX_WINDOW_MS3250 else DURATION_MS3250)+
            " maxFrames="+(if(stage3250=="PRECAL")MAX_PRECAL_FRAMES3250 else MAX_FRAMES3250)+" "+
            "source=CameraX_ImageAnalysis metricAuthority=false")
        true
    }
    private fun cameraK3250(image3250:ImageProxy,s3250:SensorIntrinsics3250?):OrientedIntrinsics3250? {
        if(s3250==null || listOf(s3250.fx3250,s3250.fy3250,
                s3250.cx3250,s3250.cy3250).any{!it.isFinite()} ||
            s3250.fx3250<=0 || s3250.fy3250<=0) return null
        val pts3250=floatArrayOf(
            s3250.cx3250.toFloat(),s3250.cy3250.toFloat(),
            (s3250.cx3250+s3250.fx3250).toFloat(),s3250.cy3250.toFloat(),
            s3250.cx3250.toFloat(),(s3250.cy3250+s3250.fy3250).toFloat())
        image3250.imageInfo.sensorToBufferTransformMatrix.mapPoints(pts3250)
        if(pts3250.any{!it.isFinite()})return null
        val w3250=image3250.width.toFloat()
        val h3250=image3250.height.toFloat()
        val rotation3250=((image3250.imageInfo.rotationDegrees%360)+360)%360
        if(rotation3250 !in listOf(0,90,180,270))return null
        fun oriented3250(x3250:Float,y3250:Float):Pair<Double,Double> =
            when(rotation3250) {
                0 -> x3250.toDouble() to y3250.toDouble()
                90 -> (h3250-y3250).toDouble() to x3250.toDouble()
                180 -> (w3250-x3250).toDouble() to (h3250-y3250).toDouble()
                270 -> y3250.toDouble() to (w3250-x3250).toDouble()
                else -> x3250.toDouble() to y3250.toDouble()
            }
        val c3250=oriented3250(pts3250[0],pts3250[1])
        val a3250=oriented3250(pts3250[2],pts3250[3])
        val b3250=oriented3250(pts3250[4],pts3250[5])
        val fx3250=if(rotation3250==0||rotation3250==180)
            kotlin.math.hypot(a3250.first-c3250.first,a3250.second-c3250.second)
            else kotlin.math.hypot(b3250.first-c3250.first,b3250.second-c3250.second)
        val fy3250=if(rotation3250==0||rotation3250==180)
            kotlin.math.hypot(b3250.first-c3250.first,b3250.second-c3250.second)
            else kotlin.math.hypot(a3250.first-c3250.first,a3250.second-c3250.second)
        if(fx3250<=0 || fy3250<=0 || !fx3250.isFinite() || !fy3250.isFinite())return null
        val orientedW3250=if(rotation3250==90||rotation3250==270)h3250.toDouble()
            else w3250.toDouble()
        val orientedH3250=if(rotation3250==90||rotation3250==270)w3250.toDouble()
            else h3250.toDouble()
        if(c3250.first !in 0.0..orientedW3250 ||
            c3250.second !in 0.0..orientedH3250)return null
        // The standard pinhole K requires orthogonal, axis-aligned buffer
        // axes after rotation; reject unsupported transforms instead of
        // incorrectly manufacturing a metric pose from their norms.
        val ax3250=(a3250.first-c3250.first) to (a3250.second-c3250.second)
        val by3250=(b3250.first-c3250.first) to (b3250.second-c3250.second)
        val skew3250=kotlin.math.abs(ax3250.first*by3250.first+
            ax3250.second*by3250.second)/(fx3250*fy3250)
        val cross3250=if(rotation3250==0||rotation3250==180)
            kotlin.math.max(kotlin.math.abs(ax3250.second/fx3250),
                kotlin.math.abs(by3250.first/fy3250))
            else kotlin.math.max(kotlin.math.abs(ax3250.first/fy3250),
                kotlin.math.abs(by3250.second/fx3250))
        if(skew3250>0.002 || cross3250>0.002)return null
        return OrientedIntrinsics3250(fx3250,fy3250,c3250.first,c3250.second)
    }

    fun offer3250(image3250:ImageProxy,sensorK3250:SensorIntrinsics3250?=null) {
        if(!running3250)return
        val now3250=SystemClock.uptimeMillis()
        synchronized(lock3250) {
            if(!running3250 || now3250-started3250>
                (if(stage3250=="PRECAL")PrecalLateralMotionGuide3250.MAX_WINDOW_MS3250 else DURATION_MS3250) ||
                (stage3250!="PRECAL" && captured3250.size>=MAX_FRAMES3250))return
            // Cover the ENTIRE operator-guided interval without retaining every
            // 30-60fps YUV frame in memory on low-end Android devices.
            if(stage3250=="PRECAL" && captured3250.lastOrNull()?.let {
                    now3250-it.uptimeMs3250<PRECAL_SAMPLE_SPACING_MS3250
                }==true)return
            if(image3250.format!=android.graphics.ImageFormat.YUV_420_888 ||
                image3250.planes.isEmpty())return
            val w3250=image3250.width
            val h3250=image3250.height
            val y3250=image3250.planes[0]
            val buffer3250=y3250.buffer.duplicate()
            val stride3250=y3250.rowStride
            val pixelStride3250=y3250.pixelStride
            if(w3250<=0||h3250<=0||w3250*h3250>2_500_000 ||
                pixelStride3250<1 || stride3250< w3250)return
            val data3250=ByteArray(w3250*h3250)
            val limit3250=buffer3250.limit()
            // Common YUV layout: bulk-copy one row instead of 307k indexed
            // ByteBuffer reads per frame. Sensor padding is never included.
            if(pixelStride3250==1) {
                for(y in 0 until h3250) {
                    val from3250=y*stride3250
                    if(from3250+w3250>limit3250)return
                    buffer3250.position(from3250)
                    buffer3250.get(data3250,y*w3250,w3250)
                }
            } else {
                for(y in 0 until h3250)for(x in 0 until w3250) {
                    val at3250=y*stride3250+x*pixelStride3250
                    if(at3250>=limit3250)return
                    data3250[y*w3250+x]=buffer3250.get(at3250)
                }
            }
            // Copy true camera U/V separately. Never manufacture RGB from edges.
            val chroma3250=if(w3250%2==0&&h3250%2==0&&image3250.planes.size>=3) {
                val u3250=image3250.planes[1];val v3250=image3250.planes[2]
                val ub3250=u3250.buffer.duplicate();val vb3250=v3250.buffer.duplicate()
                val cw3250=w3250/2;val ch3250=h3250/2
                val uv3250=ByteArray(cw3250*ch3250*2)
                var valid3250=true
                for(y in 0 until ch3250) {
                    if(!valid3250)break
                    for(x in 0 until cw3250) {
                        val iu3250=y*u3250.rowStride+x*u3250.pixelStride
                        val iv3250=y*v3250.rowStride+x*v3250.pixelStride
                        if(iu3250>=ub3250.limit()||iv3250>=vb3250.limit()) {
                            valid3250=false;break
                        }
                        val at3250=(y*cw3250+x)*2
                        uv3250[at3250]=vb3250.get(iv3250)
                        uv3250[at3250+1]=ub3250.get(iu3250)
                    }
                }
                if(valid3250)uv3250 else null
            } else null
            // Isolated Video3D resolution experiment: shrink stored PRECAL
            // YUV to 75% on each axis. CameraX analysis, still JPEG and FIL
            // remain untouched. Keep the camera pinhole K in the NEW pixel grid.
            val reducedW3250=if(stage3250=="PRECAL")((w3250*3/4)/2)*2 else w3250
            val reducedH3250=if(stage3250=="PRECAL")((h3250*3/4)/2)*2 else h3250
            if(reducedW3250<=0||reducedH3250<=0)return
            val shrink3250=reducedW3250!=w3250||reducedH3250!=h3250
            val outY3250=if(shrink3250)ByteArray(reducedW3250*reducedH3250).also{dst3250->
                for(yNew3250 in 0 until reducedH3250) {
                    val yOld3250=(yNew3250.toLong()*h3250/reducedH3250).toInt()
                    for(xNew3250 in 0 until reducedW3250) {
                        val xOld3250=(xNew3250.toLong()*w3250/reducedW3250).toInt()
                        dst3250[yNew3250*reducedW3250+xNew3250]=
                            data3250[yOld3250*w3250+xOld3250]
                    }
                }
            }else data3250
            val outChroma3250=if(shrink3250&&chroma3250!=null) {
                val oldCw3250=w3250/2
                val oldCh3250=h3250/2
                val newCw3250=reducedW3250/2
                val newCh3250=reducedH3250/2
                ByteArray(newCw3250*newCh3250*2).also{dst3250->
                    for(yNew3250 in 0 until newCh3250) {
                        val yOld3250=(yNew3250.toLong()*oldCh3250/newCh3250).toInt()
                        for(xNew3250 in 0 until newCw3250) {
                            val xOld3250=(xNew3250.toLong()*oldCw3250/newCw3250).toInt()
                            val oldAt3250=(yOld3250*oldCw3250+xOld3250)*2
                            val newAt3250=(yNew3250*newCw3250+xNew3250)*2
                            dst3250[newAt3250]=chroma3250[oldAt3250]
                            dst3250[newAt3250+1]=chroma3250[oldAt3250+1]
                        }
                    }
                }
            }else chroma3250
            val originalK3250=cameraK3250(image3250,sensorK3250)
            val newK3250=originalK3250?.let{k3250->
                val sx3250=reducedW3250.toDouble()/w3250
                val sy3250=reducedH3250.toDouble()/h3250
                // Oriented dimensions swap on 90/270 degrees.
                val swap3250=((image3250.imageInfo.rotationDegrees%180)+180)%180==90
                val kx3250=if(swap3250)sy3250 else sx3250
                val ky3250=if(swap3250)sx3250 else sy3250
                OrientedIntrinsics3250(
                    k3250.fx3250*kx3250,k3250.fy3250*ky3250,
                    k3250.cx3250*kx3250,k3250.cy3250*ky3250)
            }
            // Keep the bounded buffer live even when the full sweep takes longer than 24 frames.
            // Preserve startup, first usable view and both ends of the traversal.
            if(stage3250=="PRECAL" && captured3250.size>=MAX_PRECAL_FRAMES3250) {
                val drop=(2 until captured3250.lastIndex)
                    .filterNot { captured3250[it].sensorNs3250 in waypoints3250.values }
                    .minByOrNull { i ->
                    captured3250[i+1].uptimeMs3250-captured3250[i-1].uptimeMs3250
                } ?: return
                captured3250.removeAt(drop)
            }
            captured3250+=Frame3250(now3250,image3250.imageInfo.timestamp,
                reducedW3250,reducedH3250,image3250.imageInfo.rotationDegrees,
                outY3250,newK3250,outChroma3250)
        }
    }
    fun capturedPrecalFrameCount3250():Int=synchronized(lock3250) {
        if(stage3250=="PRECAL")captured3250.size else 0
    }
    fun latestPrecalFrameForGuide3250():Frame3250?=synchronized(lock3250) {
        if(running3250&&stage3250=="PRECAL")captured3250.lastOrNull() else null
    }

    fun faceLandmarks3250(
        data3250:DnpMeasurementResult3250,now3250:Long,
        sensorNs3250:Long,fx3250:Double?,fy3250:Double?
    ) {
        synchronized(lock3250) {
            if(!running3250 || now3250-started3250>DURATION_MS3250)return
            val z3250=data3250.faceDepthAudit3250
            measurements3250+=Landmark3250(
                now3250,sensorNs3250,data3250.leftIrisCenterPx.x,data3250.leftIrisCenterPx.y,
                data3250.rightIrisCenterPx.x,data3250.rightIrisCenterPx.y,
                data3250.leftIrisDiameterPx3250,data3250.rightIrisDiameterPx3250,
                z3250?.matrixYawDeg3250?.takeIf{z3250.matrixPoseValid3250}
                    ?:z3250?.yawProxyDeg3250,
                z3250?.matrixPitchDeg3250?.takeIf{z3250.matrixPoseValid3250}
                    ?:z3250?.pitchProxyDeg3250,
                z3250?.matrixRollDeg3250?.takeIf{z3250.matrixPoseValid3250}
                    ?:z3250?.rollDeg3250,
                z3250?.visualLeftIrisZ3250,z3250?.visualRightIrisZ3250,
                fx3250,fy3250
            )
        }
    }
    fun finish3250(illuminationCompleted3250:Boolean=true):Session3250=synchronized(lock3250) {
        running3250=false
        val end3250=SystemClock.uptimeMillis()
        val result3250=Session3250(stage3250,started3250,end3250,
            captured3250.toList(),measurements3250.toList(),illuminationCompleted3250,
            imu3250=if(stage3250=="PRECAL")imuCapture3250.stop() else null)
        captured3250.clear();measurements3250.clear();waypoints3250.clear()
        Log.i(TAG3250,"stage=STOP mode=$stage3250 elapsedMs=${end3250-started3250} "+
            "frames=${result3250.frames3250.size} landmarkSamples=${result3250.landmarks3250.size} "+
            "usable=${result3250.frames3250.size>=5} noSilentFallback=true "+
            "dnpUnaffected=true")
        result3250
    }
}
