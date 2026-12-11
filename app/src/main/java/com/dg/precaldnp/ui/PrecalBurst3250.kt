package com.dg.precaldnp.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import com.dg.precaldnp.model.PrecalMetrics
import com.dg.precaldnp.vision.LightingQuality3250
import com.dg.precaldnp.vision.TemplateGeometryRectifier3250
import com.dg.precaldnp.vision.TemplateGeometryResult3250
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService

object PrecalBurst3250 {

    private const val TAG = "Precal/StillBlend"
    private const val LIGHTING_TAG_3250 = "SED/LIGHT"

    data class Config3250(
        val maxShots3250: Int = 3,
        val delayMs3250: Long = 180L,
        val maxDecodeDim3250: Int = 2000,
        val archiveBurst3250: Boolean = false,
        val captureGroup3250: String = "" // separate FIL and FRAME JPEG lifetimes
    )

    data class PoseEvaluation3250(
        val reprojectionErrorPx3250: Double?,
        val metadata3250: JSONObject
    )

    data class Selected3250(
        val index3250: Int,
        val uri3250: Uri,
        val geometry3250: TemplateGeometryResult3250,
        val filMetrics3250: PrecalMetrics? = null,
        val filTraceElapsedMs3250: Long? = null
    )

    data class Result3250(
        val selected3250: Selected3250?,
        val capturedCount3250: Int,
        val archive3250: String? = null
    )

    private data class Shot3250(
        val index3250: Int,
        val file3250: File,
        val uri3250: Uri,
        val requestedAtMs3250: Long,
        val savedAtMs3250: Long
    )

    private data class Candidate3250(
        val shot3250: Shot3250,
        val geometry3250: TemplateGeometryResult3250,

        val markersFound3250: Boolean,
        val markersPostFound3250: Boolean,
        val circleFound3250: Boolean,

        // Ø100 vs cuadrados.
        val circleErr3250: Double,

        // Ø100 vs círculos laterales.
        val lateralPxMm3250: Double,
        val circleLateralErr3250: Double,

        val markerQ3250: Double,
        val postQ3250: Double,
        val postCenterErr3250: Double,

        // Se calcula únicamente después de aceptar la geometría rectificada.
        val lightingScore3250: Double,
        val glareFraction3250: Double,
        val glareSpanMm3250: Double,
        val darkClipFraction3250: Double,

        // Calidad de pose física calculada por StillCaptureActivity.
        // NaN = esta candidata no pudo resolver pose.
        val poseErrorPx3250: Double
    )

    fun run3250(
        ctx3250: Context,
        imageCapture3250: ImageCapture,
        callbackExecutor3250: Executor,
        bgExecutor3250: ExecutorService,
        cfg3250: Config3250 = Config3250(),

        /*
         * Evaluador externo de pose.
         *
         * PrecalBurst no conoce Camera2 / solvePnP.
         * StillCaptureActivity le entrega una función que:
         *
         * TemplateGeometryResult -> reprojectionErrorPx
         *
         * null / NaN = pose no utilizable.
         */
        poseErrorProvider3250:
        ((TemplateGeometryResult3250) -> Double?)? = null,

        poseEvaluationProvider3250:
        ((TemplateGeometryResult3250) -> PoseEvaluation3250)? = null,
        archiveSessionMetadata3250: JSONObject? = null,
        onShotsTaken3250: (() -> Unit)? = null,
        filTraceProvider3250: ((TemplateGeometryResult3250) -> PrecalMetrics?)? = null,
        approachFrames3250: List<PrecalApproachFrames3250.Frame3250> = emptyList(),

        onDone3250: (Result3250) -> Unit
    ) {

        Runner3250(
            ctx3250 = ctx3250,
            imageCapture3250 = imageCapture3250,
            callbackExecutor3250 = callbackExecutor3250,
            bgExecutor3250 = bgExecutor3250,
            cfg3250 = cfg3250,
            poseErrorProvider3250 = poseErrorProvider3250,
            poseEvaluationProvider3250 = poseEvaluationProvider3250,
            archiveSessionMetadata3250 = archiveSessionMetadata3250,
            onShotsTaken3250 = onShotsTaken3250,
            filTraceProvider3250 = filTraceProvider3250,
            approachFrames3250 = approachFrames3250,
            onDone3250 = onDone3250
        ).start3250()
    }

    private class Runner3250(
        private val ctx3250: Context,
        private val imageCapture3250: ImageCapture,
        private val callbackExecutor3250: Executor,
        private val bgExecutor3250: ExecutorService,
        private val cfg3250: Config3250,

        private val poseErrorProvider3250:
        ((TemplateGeometryResult3250) -> Double?)?,

        private val poseEvaluationProvider3250:
        ((TemplateGeometryResult3250) -> PoseEvaluation3250)?,
        private val archiveSessionMetadata3250: JSONObject?,
        private val onShotsTaken3250: (() -> Unit)?,
        private val filTraceProvider3250: ((TemplateGeometryResult3250) -> PrecalMetrics?)?,
        private val approachFrames3250: List<PrecalApproachFrames3250.Frame3250>,

        private val onDone3250: (Result3250) -> Unit
    ) {

        private val main3250 =
            Handler(Looper.getMainLooper())

        private val shots3250 =
            ArrayList<Shot3250>()

        private val sessionCreatedAtMs3250 = System.currentTimeMillis()
        private val sessionId3250 = "PRECAL_BURST_" +
                SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date(sessionCreatedAtMs3250)) +
                "_" + UUID.randomUUID().toString().take(8)
        private val auditRows3250 = LinkedHashMap<Int, JSONObject>()
        private val captureErrors3250 = JSONArray()
        private val archivedBinaryIndices3250 = HashSet<Int>()

        private var nextIndex3250 = 0

        private var finalized3250 = false

        fun start3250() {

            File(
                ctx3250.cacheDir,
                if (cfg3250.captureGroup3250.isBlank()) "precal_burst_3250"
                else "precal_burst_3250/${cfg3250.captureGroup3250}"
            )
                .listFiles()
                ?.forEach { staleFile3250 ->
                    runCatching {
                        staleFile3250.delete()
                    }
                }

            captureNext3250()
        }

        private fun captureNext3250() {

            if (finalized3250) {
                return
            }

            if (
                nextIndex3250 >=
                cfg3250.maxShots3250.coerceIn(1, 5)
            ) {
                finalizeAndSelect3250()
                return
            }

            val index3250 =
                nextIndex3250++

            val file3250 =
                buildCaptureFile3250(index3250)

            val output3250 =
                ImageCapture.OutputFileOptions
                    .Builder(file3250)
                    .build()

            val requestedAtMs3250 = System.currentTimeMillis()

            imageCapture3250.takePicture(
                output3250,
                callbackExecutor3250,

                object :
                    ImageCapture.OnImageSavedCallback {

                    override fun onError(
                        exc: ImageCaptureException
                    ) {

                        if (cfg3250.archiveBurst3250) {
                            captureErrors3250.put(JSONObject()
                                .put("index", index3250)
                                .put("requested_at_ms", requestedAtMs3250)
                                .put("callback_at_ms", System.currentTimeMillis())
                                .put("image_capture_error", exc.imageCaptureError)
                                .put("reason", exc.message ?: "capture_failed"))
                        }

                        runCatching {
                            file3250.delete()
                        }

                        Log.w(
                            TAG,
                            "PRECAL_BURST_CAPTURE_ERROR3250 " +
                                    "index=$index3250 " +
                                    "reason=${exc.message}",
                            exc
                        )

                        main3250.postDelayed(
                            {
                                captureNext3250()
                            },
                            cfg3250.delayMs3250
                        )
                    }

                    override fun onImageSaved(
                        outputFileResults:
                        ImageCapture.OutputFileResults
                    ) {

                        shots3250 +=
                            Shot3250(
                                index3250 = index3250,
                                file3250 = file3250,
                                uri3250 =
                                    Uri.fromFile(file3250),
                                requestedAtMs3250 = requestedAtMs3250,
                                savedAtMs3250 = System.currentTimeMillis()
                            )

                        main3250.postDelayed(
                            {
                                captureNext3250()
                            },
                            cfg3250.delayMs3250
                        )
                    }
                }
            )
        }

        private fun finalizeAndSelect3250() {

            if (finalized3250) {
                return
            }

            finalized3250 = true
            // Avisar una sola vez: se terminaron de adquirir las fotos y
            // comienza el proceso de seleccion, rectificacion y trazado.
            // UI en el hilo principal; no altera candidatos ni puntuaciones.
            onShotsTaken3250?.let { notify3250 ->
                main3250.post { runCatching { notify3250() }
                    .onFailure { Log.w(TAG, "PRECAL_BURST_WAIT_UI3250", it) } }
            }

            bgExecutor3250.execute {

                // Keep only the current best eligible candidate. Same order and
                // comparator as maxWithOrNull: equal scores retain the first shot.
                var best3250: Candidate3250? = null
                var evaluated3250 = 0
                shots3250.forEach { shot3250 ->

                        val auditRow3250 = if (cfg3250.archiveBurst3250) JSONObject().also {
                            auditRows3250[shot3250.index3250] = it
                        } else null

                        val bmp3250 =
                            decodeBitmap3250(
                                uri3250 =
                                    shot3250.uri3250,
                                maxDim3250 =
                                    cfg3250.maxDecodeDim3250
                            )

                        if (bmp3250 == null) {

                            auditRow3250?.put("status", "decode_failed")

                            Log.w(
                                TAG,
                                "PRECAL_BURST_CANDIDATE3250 " +
                                        "index=${shot3250.index3250} " +
                                        "pxPerMmUsed=NaN " +
                                        "pxPerMmX=NaN " +
                                        "pxPerMmY=NaN " +
                                        "circleErr=NaN " +
                                        "markerQ=NaN " +
                                        "postQ=NaN " +
                                        "postCenterErr=NaN " +
                                        "poseErrorPx=NaN " +
                                        "accepted=false " +
                                        "decode=false"
                            )

                            return@forEach
                        }

                        Log.d(
                            TAG,
                            "PRECAL_BURST_RECTIFY_BEGIN3250 " +
                                    "index=${shot3250.index3250} " +
                                    "group=${cfg3250.captureGroup3250} " +
                                    "rectifier=" +
                                    (if(cfg3250.captureGroup3250=="fil_off")
                                        "JUGOPREX_TEST_BRANCH_EXACT_SINGLE_STILL" else
                                        "DNPXIA_EXISTING_FRONT")
                        )

                        val geometry3250 =
                            try {

                                // Strictly only the FIRST, SINGLE FIL exposure
                                // uses the full Jugoprex template/EdgeMap model.
                                // The later FRONT_ON exposure stays on the existing
                                // DNPxIA template path; no selection/fallback.
                                if(cfg3250.captureGroup3250=="fil_off") {
                                    com.dg.precaldnp.vision.JugoprexFirstCaptureRectifier3250
                                        .rectify(bmp3250)
                                } else {
                                    TemplateGeometryRectifier3250
                                        .rectify(bmp3250)
                                }

                            } catch (error3250: Exception) {
                                auditRow3250?.put("status", "rectification_exception")
                                    ?.put("reason", error3250.message ?: error3250.javaClass.simpleName)
                                saveArchive3250(null, "rectification_exception")
                                throw error3250

                            } finally {

                                runCatching {
                                    bmp3250.recycle()
                                }
                            }

                        Log.d(
                            TAG,
                            "PRECAL_BURST_RECTIFY_END3250 " +
                                    "index=${shot3250.index3250} " +
                                    "ok=${geometry3250.ok} " +
                                    "circleDiameterPx=${geometry3250.circleDiameterPx} " +
                                    "pxPerMmCircle=${geometry3250.pxPerMmCircle} " +
                                    "pxPerMmUsed=${geometry3250.pxPerMmUsed} " +
                                    "reason=${geometry3250.reason}"
                        )
                        /*
                         * Sólo tiene sentido resolver pose
                         * si la geometría 2D del papel ya fue
                         * aceptada.
                         */
                        var poseEvaluation3250: PoseEvaluation3250? = null
                        val poseErrorPx3250 =
                            if (geometry3250.ok) {

                                runCatching {

                                    val evaluator3250 = poseEvaluationProvider3250
                                    if (evaluator3250 != null) {
                                        evaluator3250(geometry3250).also {
                                            poseEvaluation3250 = it
                                        }.reprojectionErrorPx3250
                                    } else {
                                        poseErrorProvider3250?.invoke(geometry3250)
                                    }

                                }
                                    .onFailure { error3250 ->
                                        auditRow3250?.put("pose_evaluation_error", error3250.message ?: error3250.javaClass.simpleName)
                                    }.getOrNull()
                                    ?.takeIf {
                                        it.isFinite()
                                    }
                                    ?: Double.NaN

                            } else {

                                Double.NaN
                            }

                        if (auditRow3250 != null) {
                            runCatching {
                                auditRow3250
                                    .put("status", if (geometry3250.ok) "geometry_accepted" else "geometry_rejected")
                                    .put("geometry", PrecalBurstAudit3250.geometry3250(geometry3250))
                                    .put("pose", poseEvaluation3250?.metadata3250 ?: JSONObject()
                                        .put("valid", false)
                                        .put("reason", if (geometry3250.ok) "pose_not_resolved" else "geometry_rejected"))
                            }.onFailure {
                                auditRow3250.put("snapshot_error", it.message ?: it.javaClass.simpleName)
                            }
                        }

                        val lighting3250 =
                            if (geometry3250.ok) {
                                val center3250 = geometry3250.circleCenterRectified
                                val rectified3250 = geometry3250.rectifiedBitmap
                                if (
                                    center3250 != null &&
                                    rectified3250 != null &&
                                    geometry3250.pxPerMmUsed.isFinite() &&
                                    geometry3250.pxPerMmUsed > 0.0
                                ) {
                                    runCatching {
                                        if(cfg3250.captureGroup3250=="fil_off") {
                                            val score3250=com.dg.precaldnp.vision
                                                .JugoprexFirstCaptureLightingQuality3250.measure(
                                                    bitmap3250=rectified3250,
                                                    centerX3250=center3250.x.toDouble(),
                                                    centerY3250=center3250.y.toDouble(),
                                                    pxPerMm3250=geometry3250.pxPerMmUsed
                                                )
                                            LightingQuality3250.Score3250(
                                                score3250=score3250.score3250,
                                                glareFraction3250=score3250.glareFraction3250,
                                                maxGlareSpanMm3250=score3250.maxGlareSpanMm3250,
                                                darkClipFraction3250=score3250.darkClipFraction3250,
                                                contrast3250=score3250.contrast3250
                                            )
                                        } else {
                                            LightingQuality3250.measure(
                                                bitmap3250=rectified3250,
                                                centerX3250=center3250.x.toDouble(),
                                                centerY3250=center3250.y.toDouble(),
                                                pxPerMm3250=geometry3250.pxPerMmUsed
                                            )
                                        }
                                    }.getOrNull()
                                } else {
                                    null
                                }
                            } else {
                                null
                            }

                        val candidate3250 =
                            Candidate3250(

                                shot3250 =
                                    shot3250,

                                geometry3250 =
                                    geometry3250,

                                markersFound3250 =
                                    geometry3250
                                        .markerCentersOriginal
                                        .size >= 4,

                                markersPostFound3250 =
                                    inferMarkersPostFound3250(
                                        geometry3250
                                    ),

                                circleFound3250 =
                                    geometry3250
                                        .circleCenterRectified != null &&
                                            geometry3250
                                                .pxPerMmCircle
                                                .isFinite(),

                                circleErr3250 =
                                    reasonDouble3250(
                                        geometry3250.reason,
                                        "circleErr"
                                    ),

                                lateralPxMm3250 =
                                    reasonDouble3250(
                                        geometry3250.reason,
                                        "lateralPxMm"
                                    ),

                                circleLateralErr3250 =
                                    reasonDouble3250(
                                        geometry3250.reason,
                                        "circleLateralErr"
                                    ),

                                markerQ3250 =
                                    reasonDouble3250(
                                        geometry3250.reason,
                                        "markerQ"
                                    ),

                                postQ3250 =
                                    reasonDouble3250(
                                        geometry3250.reason,
                                        "postQ"
                                    ),

                                postCenterErr3250 =
                                    reasonDouble3250(
                                        geometry3250.reason,
                                        "postCenterErr"
                                    ),

                                lightingScore3250 =
                                    lighting3250?.score3250
                                        ?: Double.NaN,

                                glareFraction3250 =
                                    lighting3250?.glareFraction3250
                                        ?: Double.NaN,

                                glareSpanMm3250 =
                                    lighting3250?.maxGlareSpanMm3250
                                        ?: Double.NaN,

                                darkClipFraction3250 =
                                    lighting3250?.darkClipFraction3250
                                        ?: Double.NaN,

                                poseErrorPx3250 =
                                    poseErrorPx3250
                            )

                        logCandidate3250(
                            candidate3250
                        )

                        auditRow3250?.put("eligible_for_selection", geometry3250.ok && poseErrorPx3250.isFinite())
                            ?.put("lighting_score", PrecalBurstAudit3250.number3250(candidate3250.lightingScore3250))
                            ?.put("glare_fraction", PrecalBurstAudit3250.number3250(candidate3250.glareFraction3250))
                            ?.put("glare_span_mm", PrecalBurstAudit3250.number3250(candidate3250.glareSpanMm3250))
                            ?.put("dark_clip_fraction", PrecalBurstAudit3250.number3250(candidate3250.darkClipFraction3250))

                        evaluated3250++
                        val bestSoFar3250 = best3250
                        if (geometry3250.ok && poseErrorPx3250.isFinite() &&
                            (bestSoFar3250 == null ||
                                compareCandidates3250(candidate3250, bestSoFar3250) > 0)) {
                            bestSoFar3250?.let { releaseGeometry3250(it.geometry3250) }
                            best3250 = candidate3250
                        } else {
                            releaseGeometry3250(geometry3250)
                        }
                    }

                val selected3250 = best3250
                Log.i(TAG, "PRECAL_BURST_MEMORY3250 evaluated=$evaluated3250 " +
                    "retained=${if (selected3250 == null) 0 else 1} selection=STREAMING_SAME_COMPARATOR")

                // Geometry snapshots are already in auditRows. Release rejected candidate
                // bitmaps before generating each expanded binary sequentially.
                // Trace the FIL winner once, before FRONT; reuse the exact result later.
                val traceStart3250 = android.os.SystemClock.elapsedRealtime()
                val filMetrics3250 = if (cfg3250.captureGroup3250 == "fil_off" && selected3250 != null) {
                    runCatching { filTraceProvider3250?.invoke(selected3250.geometry3250) }
                        .onFailure { Log.e(TAG, "PRECAL_FIL_WINNER_TRACE3250 failed", it) }.getOrNull()
                } else null
                val filTraceElapsedMs3250 = if(cfg3250.captureGroup3250 == "fil_off" && selected3250 != null)
                    android.os.SystemClock.elapsedRealtime()-traceStart3250 else null
                if(cfg3250.captureGroup3250 == "fil_off") Log.i(TAG,
                    "PRECAL_FIL_WINNER_TRACE3250 valid=${filMetrics3250?.valid == true} " +
                        "points=${filMetrics3250?.radiiMm?.size ?: 0} singleWinner=true elapsedMs=$filTraceElapsedMs3250")
                val archive3250 = saveArchive3250(selected3250, filMetrics3250 = filMetrics3250)

                selected3250
                    ?.let {
                        logSelected3250(it)
                    }
                    ?: Log.w(
                        TAG,
                        "PRECAL_BURST_SELECTED3250 " +
                                "index=-1 " +
                                "pxPerMmUsed=NaN " +
                                "circleErr=NaN " +
                                "poseErrorPx=NaN " +
                                "reason=no_candidate_with_valid_geometry_and_pose"
                    )

                /*
                 * Conservamos solamente el JPG
                 * de la toma seleccionada.
                 *
                 * Si no hubo seleccionada,
                 * eliminamos todas.
                 */
                val selectedFile3250 =
                    selected3250
                        ?.shot3250
                        ?.file3250

                shots3250
                    .asSequence()
                    .filter {
                        it.file3250 != selectedFile3250 &&
                                (!cfg3250.archiveBurst3250 ||
                                    (archive3250 != null && it.index3250 in archivedBinaryIndices3250))
                    }
                    .forEach { shot3250 ->
                        runCatching {
                            shot3250.file3250.delete()
                        }
                    }

                main3250.post {

                    onDone3250(

                        Result3250(

                            selected3250 =
                                selected3250?.let {

                                    Selected3250(
                                        index3250 =
                                            it.shot3250.index3250,

                                        uri3250 =
                                            it.shot3250.uri3250,

                                        geometry3250 =
                                            it.geometry3250,
                                        filMetrics3250 = filMetrics3250,
                                        filTraceElapsedMs3250 = filTraceElapsedMs3250
                                    )
                                },

                            capturedCount3250 =
                                shots3250.size,
                            archive3250 = archive3250
                        )
                    )
                }
            }
        }


        /**
         * Exact production FIL_OFF contour on the winning photo only.
         * Paper XY is the calibrated planar projection, NOT independent object XYZ.
         * One ray per sample; Z remains unknown until independently constrained.
         */
        private fun looseDemolensDepth3250(winner: Candidate3250, trace: PrecalMetrics?): JSONObject {
            val report = JSONObject()
                .put("method", "FIL_OFF_WINNER_800_PRODUCTION_RADII_PAPER_XY")
                .put("winner_index", winner.shot3250.index3250)
                .put("authority", false)
                .put("xy_source", "EXACT_PRODUCTION_TRACE")
                .put("depth_measured", false)
                .put("curve_base_measured", false)
                .put("other_photos_used_for_depth", false)
                .put("triangulation_used", false)
                .put("paper_xy_origin", "PRINTED_CIRCLE_100MM_CENTER")
                .put("paper_xy_axes", "X_RIGHT_Y_DOWN_ON_RECTIFIED_IMAGE")
                .put("angle_convention", "OMA_CCW_FROM_POSITIVE_X_STEP_0_45_DEG")
                .put("z_mm", JSONObject.NULL)
            fun stop(reason: String) = report.put("status", reason)
            if(trace==null || !trace.valid) return stop("NO_VALID_WINNER_FIL_TRACE")
            if(trace.radiiMm.size!=800 || trace.radiiPx.size!=800 || trace.outlineBuf.size!=800)
                return stop("INVALID_FIL_POINT_COUNT")
            val g=winner.geometry3250
            val circle=g.circleCenterRectified?:return stop("NO_WINNER_CIRCLE")
            val ppm=trace.pxPerMm.toDouble()
            if(!ppm.isFinite()||ppm<=0.0||!circle.x.isFinite()||!circle.y.isFinite()||
                !trace.cxPx.isFinite()||!trace.cyPx.isFinite())return stop("INVALID_WINNER_SCALE_OR_CENTER")
            val homography=g.homography?.takeIf{it.rows()==3&&it.cols()==3}
                ?:return stop("NO_WINNER_HOMOGRAPHY")
            val inverse=org.opencv.core.Mat()
            try {
                val ok=org.opencv.core.Core.invert(homography,inverse)
                if(ok==0.0)return stop("INVALID_WINNER_HOMOGRAPHY")
                val h=DoubleArray(9).also{inverse.get(0,0,it)}
                val rows=JSONArray()
                for(i in 0 until 800){
                    val (x,y)=trace.outlineBuf[i]
                    val r=trace.radiiMm[i].toDouble()
                    if(!x.isFinite()||!y.isFinite()||!r.isFinite()||r<=0.0)
                        return stop("INVALID_FIL_SAMPLE")
                    val u=x.toDouble();val v=y.toDouble()
                    val w=h[6]*u+h[7]*v+h[8]
                    if(!w.isFinite()||kotlin.math.abs(w)<1e-12)return stop("INVALID_FIL_SAMPLE_PROJECTION")
                    val rawX=(h[0]*u+h[1]*v+h[2])/w
                    val rawY=(h[3]*u+h[4]*v+h[5])/w
                    if(!rawX.isFinite()||!rawY.isFinite()||
                        rawX<0||rawY<0||rawX>=g.sourceWidthPx3250||rawY>=g.sourceHeightPx3250)
                        return stop("FIL_SAMPLE_OUTSIDE_SOURCE")
                    rows.put(JSONObject().put("index",i).put("angle_deg",i*0.45)
                        .put("r_mm",r)
                        .put("r_px",trace.radiiPx[i].toDouble())
                        .put("rectified_x_px",u).put("rectified_y_px",v)
                        .put("paper_x_mm",(u-circle.x.toDouble())/ppm)
                        .put("paper_y_mm",(v-circle.y.toDouble())/ppm)
                        .put("box_x_mm",(u-trace.cxPx.toDouble())/ppm)
                        .put("box_y_mm",(v-trace.cyPx.toDouble())/ppm)
                        .put("decoded_x_px",rawX).put("decoded_y_px",rawY)
                        .put("z_mm",JSONObject.NULL)
                        .put("z_status","UNOBSERVABLE_WITHOUT_INDEPENDENT_DEPTH_CONSTRAINT"))
                }
                return report.put("status","FIL_800_XY_READY_Z_NOT_OBSERVED")
                    .put("point_count",rows.length()).put("measured_z_count",0)
                    .put("px_per_mm",ppm)
                    .put("circle_center_rectified_px",JSONArray().put(circle.x.toDouble()).put(circle.y.toDouble()))
                    .put("box_center_rectified_px",JSONArray().put(trace.cxPx.toDouble()).put(trace.cyPx.toDouble()))
                    .put("box_center_paper_mm",JSONArray().put((trace.cxPx-circle.x)/ppm).put((trace.cyPx-circle.y)/ppm))
                    .put("winner_pose",auditRows3250[winner.shot3250.index3250]?.optJSONObject("pose")?:JSONObject.NULL)
                    .put("points",rows)
            } finally { inverse.release() }
        }

        private fun saveArchive3250(selected3250: Candidate3250?, processingError3250: String? = null,
                                    filMetrics3250: PrecalMetrics? = null): String? {
            if (!cfg3250.archiveBurst3250) return null
            return runCatching {
                val frames3250 = JSONArray()
                val binaryFrames3250 = ArrayList<PrecalBurstZip3250.Frame3250>()
                shots3250.forEach { shot3250 ->
                    val bounds3250 = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(shot3250.file3250.absolutePath, bounds3250)
                    val row3250 = auditRows3250[shot3250.index3250] ?: JSONObject().put("status", "not_processed")
                    row3250.put("index", shot3250.index3250)
                        .put("source_size_bytes", shot3250.file3250.length())
                        .put("encoded_width_px", bounds3250.outWidth)
                        .put("encoded_height_px", bounds3250.outHeight)
                        .put("requested_at_ms", shot3250.requestedAtMs3250)
                        .put("saved_callback_at_ms", shot3250.savedAtMs3250)
                        .put("selected", shot3250.index3250 == selected3250?.shot3250?.index3250)
                    runCatching {
                        val geometry3250 = row3250.getJSONObject("geometry")
                        val decoded3250 = checkNotNull(decodeBitmap3250(shot3250.uri3250, cfg3250.maxDecodeDim3250)) {
                            "binary_source_decode_failed"
                        }
                        val work3250 = try {
                            PrecalBinaryArchive3250.rectify3250(decoded3250, geometry3250)
                        } finally { decoded3250.recycle() }
                        val file3250 = File(shot3250.file3250.parentFile,
                            String.format(Locale.US, "shot_%03d.png", shot3250.index3250))
                        PrecalBinaryArchive3250.write3250(work3250, file3250)
                        binaryFrames3250 += PrecalBurstZip3250.Frame3250(shot3250.index3250, file3250)
                        row3250.put("binary", String.format(Locale.US, "binaries/shot_%03d.png", shot3250.index3250))
                            .put("binary_status", "saved")
                            .put("work_area", work3250.metadata3250)
                    }.onFailure {
                        row3250.put("binary_status", "failed")
                            .put("binary_error", it.message ?: it.javaClass.simpleName)
                        Log.w(TAG, "PRECAL_WORK_BINARY3250 index=${shot3250.index3250} saved=false", it)
                    }
                    frames3250.put(row3250)
                }
                val depth3250 = if(cfg3250.captureGroup3250=="fil_off" && selected3250!=null) {
                    runCatching { looseDemolensDepth3250(selected3250, filMetrics3250) }.getOrElse {
                        JSONObject().put("status","DEPTH_EXPERIMENT_ERROR").put("reason",it.message?:it.javaClass.simpleName)
                            .put("authority",false).put("curve_base_measured",false)
                    }
                } else null
                val extraFiles3250 = linkedMapOf<String, File>()
                val approachAudit3250 = JSONArray()
                val grid3250 = if(cfg3250.captureGroup3250=="fil_off" && selected3250!=null) {
                    val shot=selected3250.shot3250
                    if(shot.file3250.isFile) extraFiles3250["demolens/winner_original.jpg"]=shot.file3250
                    runCatching {
                        val dir=checkNotNull(shot.file3250.parentFile)
                        val videoRows=LinkedHashMap<Int,JSONObject>()
                        val videoFiles=ArrayList<PrecalBurstZip3250.Frame3250>()
                        // A real video FIL is needed, never the photo outline as
                        // the sampling origin of a lower-resolution image.
                        var videoDepth:JSONObject?=null
                        val ordered=approachFrames3250.withIndex().sortedByDescending{it.value.guideCircleR}
                        for((n,frame) in ordered){
                            val index=100+n
                            val row=frame.metadata3250().put("index",index)
                            approachAudit3250.put(row)
                            runCatching {
                                val bitmap=frame.bitmap3250()
                                try {
                                    val geometry=com.dg.precaldnp.vision.JugoprexFirstCaptureRectifier3250.rectify(bitmap)
                                    try{
                                        check(geometry.ok){"APPROACH_GEOMETRY_REJECTED"}
                                        val audit=PrecalBurstAudit3250.geometry3250(geometry)
                                        row.put("geometry",audit)
                                        val work=PrecalBinaryArchive3250.rectify3250(bitmap,audit)
                                        val file=File(dir,"approach_gray_"+index+".png")
                                        val mat=org.opencv.core.Mat(work.height3250,work.width3250,org.opencv.core.CvType.CV_8UC1)
                                        try{
                                            val pixels=work.gray3250.copyOf()
                                            for(i in pixels.indices)if(work.invalid3250[i].toInt()!=0)pixels[i]=255.toByte()
                                            mat.put(0,0,pixels)
                                            check(org.opencv.imgcodecs.Imgcodecs.imwrite(file.absolutePath,mat)){"APPROACH_GRAY_WRITE_FAILED"}
                                        }finally{mat.release()}
                                        val entry="demolens/"+file.name
                                        extraFiles3250[entry]=file
                                        row.put("work_area",work.metadata3250)
                                            .put("gray",entry).put("status","GRAY_READY")
                                            .put("pose",JSONObject().put("camera_matrix_decoded_row_major",JSONArray(frame.k.toList())))
                                        videoRows[index]=row
                                        videoFiles.add(PrecalBurstZip3250.Frame3250(index,file))
                                        if(videoDepth==null){
                                            val trace=filTraceProvider3250?.invoke(geometry)
                                            val circle=geometry.circleCenterRectified
                                            if(trace!=null&&trace.valid&&trace.outlineBuf.size==800&&circle!=null&&trace.pxPerMm>0){
                                                val pts=JSONArray()
                                                for((i,p) in trace.outlineBuf.withIndex()){
                                                    pts.put(JSONObject().put("index",i)
                                                        .put("paper_x_mm",(p.first-circle.x).toDouble()/trace.pxPerMm)
                                                        .put("paper_y_mm",(p.second-circle.y).toDouble()/trace.pxPerMm)
                                                        .put("rectified_x_px",p.first.toDouble()).put("rectified_y_px",p.second.toDouble()))
                                                }
                                                videoDepth=JSONObject().put("winner_index",index).put("point_count",800)
                                                    .put("px_per_mm",trace.pxPerMm.toDouble())
                                                    .put("circle_center_rectified_px",JSONArray().put(circle.x.toDouble()).put(circle.y.toDouble()))
                                                    .put("points",pts).put("source","VIDEO_TRACE_ONLY")
                                                row.put("video_anchor",true)
                                            }else row.put("video_anchor_trace","UNRESOLVED")
                                        }
                                    }finally{
                                        geometry.rectifiedBitmap?.recycle()
                                        geometry.homography?.release()
                                    }
                                }finally{bitmap.recycle()}
                            }.onFailure{row.put("status","REJECTED").put("reason",it.message?:it.javaClass.simpleName)}
                        }
                        val vd=videoDepth
                        if(vd==null){
                            JSONObject().put("status","VIDEO_FIL_UNRESOLVED").put("authority",false)
                                .put("inference_count",0).put("video_gray_count",videoFiles.size)
                        }else{
                            val vdf=File(dir,"video_anchor_fil.json")
                            vdf.writeText(vd.toString(2));extraFiles3250["demolens/"+vdf.name]=vdf
                            PrecalBurstParallax3250.save3250(vd,videoRows,videoFiles,dir,extraFiles3250,
                                checkNotNull(depth3250),auditRows3250[shot.index3250])
                        }
                    }.getOrElse {
                        Log.w(TAG,"PRECAL_BURST_PARALLAX3250 failed",it)
                        JSONObject().put("status","BURST_PARALLAX_EXPORT_FAILED")
                            .put("reason",it.message?:it.javaClass.simpleName)
                            .put("authority",false).put("measured_z_count",0)
                    }
                } else null
                grid3250?.put("archive_files",JSONArray().apply{extraFiles3250.keys.forEach{put(it)}})
                Log.i(TAG,"PRECAL_DEMOLENS_GRID3250 status=${grid3250?.optString("status")} files=${extraFiles3250.size}")
                val manifest3250 = JSONObject()
                    .put("demolens_grid",grid3250 ?: JSONObject.NULL)
                    .put("demolens_depth",depth3250 ?: JSONObject.NULL)
                    .put("approach_frames",approachAudit3250)
                    .put("approach_buffer_count",approachFrames3250.size)
                    .put("schema_version", 4)
                    .put("archive_content", "expanded_rectified_binary_pngs_and_optional_fil_winner_diagnostics")
                    .put("binary_count", binaryFrames3250.size)
                    .put("binaries_complete", binaryFrames3250.size == cfg3250.maxShots3250.coerceIn(1, 5) &&
                        shots3250.size == cfg3250.maxShots3250.coerceIn(1, 5))
                    .put("authority", false)
                    .put("session_id", sessionId3250)
                    .put("created_at_ms", sessionCreatedAtMs3250)
                    .put("timing_source", "wall_clock_request_and_save_callback_not_sensor_timestamp")
                    .put("requested_count", cfg3250.maxShots3250.coerceIn(1, 5))
                    .put("attempted_count", nextIndex3250)
                    .put("captured_count", shots3250.size)
                    .put("selection_completed", processingError3250 == null)
                    .put("selected_index", selected3250?.shot3250?.index3250 ?: JSONObject.NULL)
                    .put("processing_error", processingError3250 ?: JSONObject.NULL)
                    .put("max_decode_dimension", cfg3250.maxDecodeDim3250)
                    .put("delay_between_capture_requests_ms", cfg3250.delayMs3250)
                    .put("template", JSONObject()
                        .put("version", TemplateGeometryRectifier3250.TEMPLATE_VERSION)
                        .put("marker_span_mm", TemplateGeometryRectifier3250.MARKER_SPAN_MM)
                        .put("circle_diameter_mm", TemplateGeometryRectifier3250.CIRCLE_DIAMETER_MM))
                    .put("camera_at_burst_start", archiveSessionMetadata3250 ?: JSONObject.NULL)
                    .put("capture_errors", captureErrors3250)
                    .put("frames", frames3250)
                PrecalBurstAudit3250.save3250(ctx3250, sessionId3250, binaryFrames3250, manifest3250, extraFiles3250)
                    .also { archive3250 ->
                        if (archive3250 != null) {
                            binaryFrames3250.forEach {
                                archivedBinaryIndices3250 += it.index3250
                                it.binary3250.delete()
                            }
                            extraFiles3250.filterKeys { it != "demolens/winner_original.jpg" }
                                .values.forEach { it.delete() }
                        }
                    }
            }.onFailure {
                Log.e(TAG, "PRECAL_BURST_ARCHIVE3250 saved=false session=$sessionId3250", it)
            }.getOrNull()
        }

        private fun buildCaptureFile3250(
            index3250: Int
        ): File {

            val dir3250 =
                File(
                    ctx3250.cacheDir,
                    if (cfg3250.archiveBurst3250) "precal_burst_3250/$sessionId3250"
                    else if (cfg3250.captureGroup3250.isBlank()) "precal_burst_3250"
                    else "precal_burst_3250/${cfg3250.captureGroup3250}"
                ).apply {
                    mkdirs()
                }

            val stamp3250 =
                SimpleDateFormat(
                    "yyyyMMdd_HHmmss_SSS",
                    Locale.US
                )
                    .format(Date())

            return File(
                dir3250,
                "PRECAL_BURST_${stamp3250}_${index3250}.jpg"
            )
        }

        @SuppressLint("UseKtx")
        private fun decodeBitmap3250(
            uri3250: Uri,
            maxDim3250: Int
        ): Bitmap? {

            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {

                decodeBitmapApi28Plus3250(
                    uri3250 = uri3250,
                    maxDim3250 = maxDim3250
                )

            } else {

                decodeBitmapLegacy3250(
                    uri3250 = uri3250,
                    maxDim3250 = maxDim3250
                )
            }
        }

        @RequiresApi(Build.VERSION_CODES.P)
        private fun decodeBitmapApi28Plus3250(
            uri3250: Uri,
            maxDim3250: Int
        ): Bitmap? {

            return try {

                var sourceW3250 = -1
                var sourceH3250 = -1

                var requestedW3250 = -1
                var requestedH3250 = -1

                val source3250 =
                    ImageDecoder.createSource(
                        ctx3250.contentResolver,
                        uri3250
                    )

                val bmp3250 =
                    ImageDecoder.decodeBitmap(
                        source3250
                    ) {
                            decoder3250,
                            info3250,
                            _ ->

                        decoder3250.isMutableRequired =
                            false

                        decoder3250.allocator =
                            ImageDecoder.ALLOCATOR_SOFTWARE

                        val w3250 =
                            info3250.size.width

                        val h3250 =
                            info3250.size.height

                        sourceW3250 =
                            w3250

                        sourceH3250 =
                            h3250

                        val scale3250 =
                            if (w3250 >= h3250) {

                                maxDim3250.toFloat() /
                                        w3250.toFloat()

                            } else {

                                maxDim3250.toFloat() /
                                        h3250.toFloat()
                            }

                        if (scale3250 < 1f) {

                            requestedW3250 =
                                (w3250 * scale3250)
                                    .toInt()
                                    .coerceAtLeast(1)

                            requestedH3250 =
                                (h3250 * scale3250)
                                    .toInt()
                                    .coerceAtLeast(1)

                            decoder3250.setTargetSize(
                                requestedW3250,
                                requestedH3250
                            )

                        } else {

                            requestedW3250 =
                                w3250

                            requestedH3250 =
                                h3250
                        }
                    }

                Log.d(
                    TAG,
                    "PRECAL_CAPTURE_BITMAP3250 " +
                            "source=" +
                            "${sourceW3250}x${sourceH3250} " +
                            "requested=" +
                            "${requestedW3250}x${requestedH3250} " +
                            "decoded=" +
                            "${bmp3250.width}x${bmp3250.height} " +
                            "maxDim=$maxDim3250"
                )

                bmp3250

            } catch (t3250: Throwable) {

                Log.w(
                    TAG,
                    "PRECAL_CAPTURE_BITMAP3250 " +
                            "decode_failed_api28 " +
                            "reason=${t3250.message}"
                )

                null
            }
        }

        @SuppressLint("UseKtx")
        private fun decodeBitmapLegacy3250(
            uri3250: Uri,
            maxDim3250: Int
        ): Bitmap? {

            return try {

                val bounds3250 =
                    BitmapFactory.Options().apply {
                        inJustDecodeBounds = true
                    }

                ctx3250.contentResolver
                    .openInputStream(uri3250)
                    ?.use { input3250 ->
                        BitmapFactory.decodeStream(
                            input3250,
                            null,
                            bounds3250
                        )
                    }

                val sourceW3250 =
                    bounds3250.outWidth

                val sourceH3250 =
                    bounds3250.outHeight

                if (
                    sourceW3250 <= 0 ||
                    sourceH3250 <= 0
                ) {

                    Log.w(
                        TAG,
                        "PRECAL_CAPTURE_BITMAP3250 " +
                                "decode_failed_legacy " +
                                "reason=invalid_bounds"
                    )

                    null

                } else {

                    val scale3250 =
                        if (sourceW3250 >= sourceH3250) {

                            maxDim3250.toFloat() /
                                    sourceW3250.toFloat()

                        } else {

                            maxDim3250.toFloat() /
                                    sourceH3250.toFloat()
                        }

                    val requestedW3250 =
                        if (scale3250 < 1f) {
                            (sourceW3250 * scale3250)
                                .toInt()
                                .coerceAtLeast(1)
                        } else {
                            sourceW3250
                        }

                    val requestedH3250 =
                        if (scale3250 < 1f) {
                            (sourceH3250 * scale3250)
                                .toInt()
                                .coerceAtLeast(1)
                        } else {
                            sourceH3250
                        }

                    var sample3250 =
                        1

                    while (
                        sourceW3250 / (sample3250 * 2) >= requestedW3250 &&
                        sourceH3250 / (sample3250 * 2) >= requestedH3250
                    ) {
                        sample3250 *= 2
                    }

                    val options3250 =
                        BitmapFactory.Options().apply {
                            inSampleSize =
                                sample3250.coerceAtLeast(1)
                        }

                    val decoded3250 =
                        ctx3250.contentResolver
                            .openInputStream(uri3250)
                            ?.use { input3250 ->
                                BitmapFactory.decodeStream(
                                    input3250,
                                    null,
                                    options3250
                                )
                            }

                    if (decoded3250 == null) {

                        Log.w(
                            TAG,
                            "PRECAL_CAPTURE_BITMAP3250 " +
                                    "decode_failed_legacy " +
                                    "reason=decode_null"
                        )

                        null

                    } else {

                        val bmp3250 =
                            if (
                                decoded3250.width != requestedW3250 ||
                                decoded3250.height != requestedH3250
                            ) {

                                val scaled3250 =
                                    Bitmap.createScaledBitmap(
                                        decoded3250,
                                        requestedW3250,
                                        requestedH3250,
                                        true
                                    )

                                if (scaled3250 !== decoded3250) {
                                    decoded3250.recycle()
                                }

                                scaled3250

                            } else {

                                decoded3250
                            }

                        Log.d(
                            TAG,
                            "PRECAL_CAPTURE_BITMAP3250 " +
                                    "source=" +
                                    "${sourceW3250}x${sourceH3250} " +
                                    "requested=" +
                                    "${requestedW3250}x${requestedH3250} " +
                                    "decoded=" +
                                    "${bmp3250.width}x${bmp3250.height} " +
                                    "maxDim=$maxDim3250 " +
                                    "legacy=true"
                        )

                        bmp3250
                    }
                }

            } catch (t3250: Throwable) {

                Log.w(
                    TAG,
                    "PRECAL_CAPTURE_BITMAP3250 " +
                            "decode_failed_legacy " +
                            "reason=${t3250.message}"
                )

                null
            }
        }
    }

    private fun compareCandidates3250(
        a3250: Candidate3250,
        b3250: Candidate3250
    ): Int {

        return compareValuesBy(
            a3250,
            b3250,

            /*
             * 1. Geometría del papel válida.
             */
            {
                it.geometry3250.ok
            },

            /*
             * 2. Pose física disponible.
             */
            {
                it.poseErrorPx3250.isFinite()
            },

            /* Entre candidatas elegibles, primero gana la luz más limpia. */
            {
                finiteOrNeg3250(
                    it.lightingScore3250
                )
            },

            /*
             * 4. ENTRE POSES VÁLIDAS:
             *
             * menor error de reproyección gana.
             */
            {
                -finiteOrInf3250(
                    it.poseErrorPx3250
                )
            },

            /*
             * 4. Calidad geométrica 2D.
             */
            {
                it.markersFound3250 &&
                        it.markersPostFound3250
            },

            {
                it.circleFound3250
            },

            {
                it.lateralPxMm3250.isFinite()
            },

            /*
             * Ø100 contra círculos laterales.
             * Menor diferencia gana.
             */
            {
                -finiteOrInf3250(
                    it.circleLateralErr3250
                )
            },

            /*
             * Desempates.
             */
            {
                finiteOrNeg3250(
                    it.geometry3250.confidence
                )
            },

            {
                finiteOrNeg3250(
                    it.markerQ3250
                )
            },

            {
                finiteOrNeg3250(
                    it.postQ3250
                )
            },

            {
                -finiteOrInf3250(
                    it.postCenterErr3250
                )
            }
        )
    }

    private fun logCandidate3250(
        candidate3250: Candidate3250
    ) {

        val g3250 =
            candidate3250.geometry3250

        Log.i(
            LIGHTING_TAG_3250,
            "candidate " +
                    "index=${candidate3250.shot3250.index3250} " +
                    "ok=${g3250.ok} " +
                    "light=${candidate3250.lightingScore3250.fmt3250()} " +
                    "glare=${candidate3250.glareFraction3250.fmt3250()} " +
                    "spanMm=${candidate3250.glareSpanMm3250.fmt3250()} " +
                    "dark=${candidate3250.darkClipFraction3250.fmt3250()} " +
                    "pose=${candidate3250.poseErrorPx3250.fmt3250()}"
        )
    }

    private fun logSelected3250(
        candidate3250: Candidate3250
    ) {

        val g3250 =
            candidate3250.geometry3250

        val reason3250 =
            if (
                g3250.ok &&
                candidate3250.poseErrorPx3250.isFinite()
            ) {
                "accepted_best_lighting_geometry_and_pose"
            } else {
                "best_available_geometry_${g3250.reason}"
            }

        Log.i(
            LIGHTING_TAG_3250,
            "selected " +
                    "index=${candidate3250.shot3250.index3250} " +
                    "light=${candidate3250.lightingScore3250.fmt3250()} " +
                    "spanMm=${candidate3250.glareSpanMm3250.fmt3250()} " +
                    "pose=${candidate3250.poseErrorPx3250.fmt3250()} " +
                    "reason=$reason3250"
        )
    }

    private fun inferMarkersPostFound3250(
        g3250: TemplateGeometryResult3250
    ): Boolean {

        return g3250
            .markerCentersRectified
            .size >= 4 &&
                reasonDouble3250(
                    g3250.reason,
                    "postQ"
                ).isFinite() &&
                reasonDouble3250(
                    g3250.reason,
                    "postCenterErr"
                ).isFinite()
    }

    private fun reasonDouble3250(
        reason3250: String,
        key3250: String
    ): Double {

        return reason3250
            .split(';')
            .firstOrNull {
                it.startsWith(
                    "$key3250="
                )
            }
            ?.substringAfter('=')
            ?.toDoubleOrNull()
            ?: Double.NaN
    }

    private fun releaseGeometry3250(
        g3250: TemplateGeometryResult3250
    ) {

        runCatching {
            g3250.rectifiedBitmap
                ?.recycle()
        }

        runCatching {
            g3250.homography
                ?.release()
        }
    }

    private fun finiteOrInf3250(
        v3250: Double
    ): Double =
        if (v3250.isFinite()) {
            v3250
        } else {
            Double.POSITIVE_INFINITY
        }

    private fun finiteOrNeg3250(
        v3250: Double
    ): Double =
        if (v3250.isFinite()) {
            v3250
        } else {
            Double.NEGATIVE_INFINITY
        }

    private fun Double.fmt3250(): String =
        if (!isFinite()) {
            "NaN"
        } else {
            "%.4f".format(
                Locale.US,
                this
            )
        }
}


