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
        val geometry3250: TemplateGeometryResult3250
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
                val archive3250 = saveArchive3250(selected3250)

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
                                            it.geometry3250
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
         * Experimental FIL_OFF only. The selected loose demonstrator lens is the
         * sole spatial authority. Existing XY selection and production trace stay
         * unchanged. No frame/bridge/temporal evidence, no nominal curvature.
         */
        private fun looseDemolensDepth3250(winner: Candidate3250): JSONObject {
            val report = JSONObject()
                .put("method", "FIL_OFF_WINNER_CONTOUR_TWO_VIEW_PLANAR_COMPENSATED_LK")
                .put("winner_index", winner.shot3250.index3250)
                .put("authority", false)
                .put("curve_base_measured", false)
                .put("paper_z_zero", true)
                .put("minimum_lateral_baseline_mm", 8.0)
                .put("maximum_forward_backward_rectified_px", 0.8)
                .put("maximum_reprojection_raw_px", 0.8)
            fun stop(reason: String): JSONObject = report.put("status", reason)
            fun array(row: JSONObject, key: String, size: Int): DoubleArray? {
                val values = row.optJSONArray(key) ?: return null
                if (values.length() != size) return null
                return DoubleArray(size) { values.optDouble(it, Double.NaN) }
                    .takeIf { it.all { v -> v.isFinite() } }
            }
            fun mul(a: DoubleArray, b: DoubleArray): DoubleArray =
                DoubleArray(9) { i -> (0..2).sumOf { j -> a[i/3*3+j]*b[j*3+i%3] } }
            fun inv(a: DoubleArray): DoubleArray? {
                val d=a[0]*(a[4]*a[8]-a[5]*a[7])-a[1]*(a[3]*a[8]-a[5]*a[6])+a[2]*(a[3]*a[7]-a[4]*a[6])
                if(!d.isFinite() || kotlin.math.abs(d)<1e-12) return null
                return doubleArrayOf(
                    a[4]*a[8]-a[5]*a[7], a[2]*a[7]-a[1]*a[8], a[1]*a[5]-a[2]*a[4],
                    a[5]*a[6]-a[3]*a[8], a[0]*a[8]-a[2]*a[6], a[2]*a[3]-a[0]*a[5],
                    a[3]*a[7]-a[4]*a[6], a[1]*a[6]-a[0]*a[7], a[0]*a[4]-a[1]*a[3]
                ).map { it/d }.toDoubleArray()
            }
            fun map(h: DoubleArray, p: org.opencv.core.Point): org.opencv.core.Point? {
                val w=h[6]*p.x+h[7]*p.y+h[8]
                if(!w.isFinite() || kotlin.math.abs(w)<1e-12) return null
                val x=(h[0]*p.x+h[1]*p.y+h[2])/w
                val y=(h[3]*p.x+h[4]*p.y+h[5])/w
                return if(x.isFinite() && y.isFinite()) org.opencv.core.Point(x,y) else null
            }
            data class View(val shot: Shot3250, val p: DoubleArray, val plane: DoubleArray,
                            val center: DoubleArray, val error: Double)
            fun view(shot: Shot3250): View? {
                val row = auditRows3250[shot.index3250]?.optJSONObject("pose") ?: return null
                if(!row.optBoolean("valid",false)) return null
                val k=array(row,"camera_matrix_decoded_row_major",9)?:return null
                val r=array(row,"rotation_row_major",9)?:return null
                val t=array(row,"translation_mm",3)?:return null
                val error=row.optDouble("reprojection_error_px",Double.NaN)
                if(!error.isFinite()) return null
                val rt=DoubleArray(12){i->if(i%4==3)t[i/4]else r[i/4*3+i%4]}
                val p=DoubleArray(12){i->(0..2).sumOf{j->k[i/4*3+j]*rt[j*4+i%4]}}
                val plane=DoubleArray(9){i->p[i/3*4+if(i%3==2)3 else i%3]}
                val c=DoubleArray(3){i->-(0..2).sumOf{j->r[j*3+i]*t[j]}}
                return View(shot,p,plane,c,error)
            }
            val a=view(winner.shot3250)?:return stop("WINNER_POSE_UNAVAILABLE")
            val views=shots3250.mapNotNull{view(it)}.filter{it.shot.index3250!=a.shot.index3250}
            fun baseline(v: View)=kotlin.math.hypot(v.center[0]-a.center[0],v.center[1]-a.center[1])
            report.put("candidate_views",JSONArray().apply{views.forEach{v->
                put(JSONObject().put("index",v.shot.index3250)
                    .put("lateral_baseline_mm",baseline(v)).put("pose_reprojection_px",v.error)
                    .put("camera_center_mm",PrecalBurstAudit3250.array3250(v.center)))
            }})
            val b=views.maxWithOrNull(compareBy<View>({baseline(it)},{-it.error}))
                ?:return stop("NO_SECOND_CALIBRATED_VIEW")
            report.put("second_index",b.shot.index3250).put("lateral_baseline_mm",baseline(b))
            if(baseline(b)<8.0)return stop("INSUFFICIENT_BURST_PARALLAX")
            val g=winner.geometry3250
            val rect=g.rectifiedBitmap?:return stop("NO_WINNER_RECTIFIED_BITMAP")
            val center=g.circleCenterRectified?:return stop("NO_WINNER_CIRCLE")
            val ppm=g.pxPerMmUsed.toFloat()
            if(!ppm.isFinite()||ppm<=0)return stop("INVALID_WINNER_SCALE")
            val radius=(g.circleDiameterPx*.5).toFloat()
            if(!radius.isFinite()||radius<=0)return stop("INVALID_WINNER_CIRCLE_RADIUS")
            val ref=com.dg.precaldnp.vision.RefCalibrator75.Ref75(
                pxPerMm=ppm,cx=center.x,cy=center.y,rPx=radius,thetaPageDeg=0f,
                barMidX=null,barMidY=null,barLenMm=null,coverageCircle=g.confidence.toFloat(),
                sharpness=0f,confidence=g.confidence.toFloat(),pxPerMmX=ppm,pxPerMmY=ppm
            )
            val trace=com.dg.precaldnp.vision.JugoprexFirstCaptureLensTracer3250.trace(
                rect,ppm,"experimental_fil_off",1f,ref
            )?:return stop("NO_WINNER_FIL_TRACE")
            if(!trace.valid || trace.outlineBuf.size<16)return stop("INVALID_WINNER_FIL_TRACE")
            val contour=trace.outlineBuf
            report.put("winner_outline_rectified_px",JSONArray().apply{
                contour.forEach{(x,y)->put(JSONArray().put(x.toDouble()).put(y.toDouble()))}
            })
            val h=g.homography?.takeIf{it.rows()==3&&it.cols()==3}
                ?.let{m->DoubleArray(9).also{m.get(0,0,it)}}?:return stop("NO_WINNER_HOMOGRAPHY")
            // Work exclusively inside the printed circle. The second exposure is
            // aligned by the calibrated paper plane, not by the lens itself.
            val x0=kotlin.math.max(0,(center.x-radius).toInt())
            val y0=kotlin.math.max(0,(center.y-radius).toInt())
            val x1=kotlin.math.min(rect.width,(center.x+radius).toInt())
            val y1=kotlin.math.min(rect.height,(center.y+radius).toInt())
            if(x1-x0<32||y1-y0<32)return stop("INVALID_CIRCLE_ROI")
            val crop=doubleArrayOf(1.0,0.0,-x0.toDouble(),0.0,1.0,-y0.toDouble(),0.0,0.0,1.0)
            val ha=mul(crop,h)
            val hb=mul(mul(ha,a.plane),inv(b.plane)?:return stop("INVALID_SECOND_PLANE"))
            val ia=inv(ha)?:return stop("INVALID_WINNER_WARP")
            val ib=inv(hb)?:return stop("INVALID_SECOND_WARP")
            val indices=contour.indices.filter{it%kotlin.math.max(1,contour.size/160)==0}
                .filter{ i->val (x,y)=contour[i]; x.isFinite()&&y.isFinite()&&
                    x-x0>=12 && x1-x>=12 && y-y0>=12 && y1-y>=12 &&
                    kotlin.math.hypot((x-center.x).toDouble(),(y-center.y).toDouble())<radius }
            if(indices.size<12)return stop("INSUFFICIENT_CONTOUR_SEEDS")
            val seeds=indices.map{ i->org.opencv.core.Point(
                contour[i].first.toDouble()-x0,contour[i].second.toDouble()-y0)}
            report.put("seed_count",seeds.size)
            val mats=ArrayList<org.opencv.core.Mat>()
            fun mat():org.opencv.core.Mat=org.opencv.core.Mat().also{mats.add(it)}
            fun matrix(data:DoubleArray,rows:Int,cols:Int):org.opencv.core.Mat=
                org.opencv.core.Mat(rows,cols,org.opencv.core.CvType.CV_64F).also{
                    mats.add(it);it.put(0,0,*data)
                }
            fun aligned(v:View,warp:DoubleArray):org.opencv.core.Mat? {
                val bmp=decodeBitmap3250(v.shot.uri3250,cfg3250.maxDecodeDim3250)?:return null
                val row=auditRows3250[v.shot.index3250]?.optJSONObject("geometry")
                val raw=mat()
                try {
                    if(row==null || bmp.width!=row.optInt("decoded_width_px") ||
                        bmp.height!=row.optInt("decoded_height_px"))return null
                    org.opencv.android.Utils.bitmapToMat(bmp,raw)
                } finally { bmp.recycle() }
                val gray=mat()
                when(raw.channels()){
                    4->org.opencv.imgproc.Imgproc.cvtColor(raw,gray,org.opencv.imgproc.Imgproc.COLOR_RGBA2GRAY)
                    3->org.opencv.imgproc.Imgproc.cvtColor(raw,gray,org.opencv.imgproc.Imgproc.COLOR_BGR2GRAY)
                    1->raw.copyTo(gray)
                    else->return null
                }
                val out=mat()
                org.opencv.imgproc.Imgproc.warpPerspective(gray,out,matrix(warp,3,3),
                    org.opencv.core.Size((x1-x0).toDouble(),(y1-y0).toDouble()))
                return out
            }
            fun project(p:DoubleArray,xyz:DoubleArray):org.opencv.core.Point? {
                val q=DoubleArray(3){i->p[i*4]*xyz[0]+p[i*4+1]*xyz[1]+p[i*4+2]*xyz[2]+p[i*4+3]}
                return if(q[2]>1e-9 && q.all{it.isFinite()})
                    org.opencv.core.Point(q[0]/q[2],q[1]/q[2]) else null
            }
            fun dist(p:org.opencv.core.Point,q:org.opencv.core.Point)=kotlin.math.hypot(p.x-q.x,p.y-q.y)
            try {
                val ga=aligned(a,ha)?:return stop("WINNER_DECODE_ALIGNMENT_FAILED")
                val gb=aligned(b,hb)?:return stop("SECOND_DECODE_ALIGNMENT_FAILED")
                val pa=org.opencv.core.MatOfPoint2f(*seeds.toTypedArray()).also{mats.add(it)}
                val pb=org.opencv.core.MatOfPoint2f().also{mats.add(it)}
                val back=org.opencv.core.MatOfPoint2f().also{mats.add(it)}
                val st=org.opencv.core.MatOfByte().also{mats.add(it)}
                val sb=org.opencv.core.MatOfByte().also{mats.add(it)}
                val err=org.opencv.core.MatOfFloat().also{mats.add(it)}
                val eb=org.opencv.core.MatOfFloat().also{mats.add(it)}
                org.opencv.video.Video.calcOpticalFlowPyrLK(ga,gb,pa,pb,st,err)
                org.opencv.video.Video.calcOpticalFlowPyrLK(gb,ga,pb,back,sb,eb)
                val target=pb.toArray();val reverse=back.toArray()
                val sa=st.toArray();val sr=sb.toArray()
                val rawA=ArrayList<org.opencv.core.Point>()
                val rawB=ArrayList<org.opencv.core.Point>()
                val kept=ArrayList<Int>()
                val fb=ArrayList<Double>()
                for(i in seeds.indices){
                    if(i>=target.size||i>=reverse.size||i>=sa.size||i>=sr.size||
                        sa[i].toInt()==0||sr[i].toInt()==0)continue
                    val error=dist(seeds[i],reverse[i])
                    if(!error.isFinite()||error>0.8)continue
                    val q=target[i]
                    if(q.x<12||q.y<12||q.x>=ga.cols()-12||q.y>=ga.rows()-12)continue
                    val u=map(ia,seeds[i])?:continue
                    val v=map(ib,q)?:continue
                    rawA.add(u);rawB.add(v);kept.add(i);fb.add(error)
                }
                report.put("tracked_count",kept.size)
                if(kept.isEmpty())return stop("NO_CONTOUR_CORRESPONDENCES")
                val ua=org.opencv.core.MatOfPoint2f(*rawA.toTypedArray()).also{mats.add(it)}
                val ub=org.opencv.core.MatOfPoint2f(*rawB.toTypedArray()).also{mats.add(it)}
                val xyz4=mat()
                org.opencv.calib3d.Calib3d.triangulatePoints(matrix(a.p,3,4),matrix(b.p,3,4),ua,ub,xyz4)
                val rows=JSONArray();val sectors=HashSet<Int>()
                for(j in kept.indices){
                    val w=xyz4.get(3,j)[0]
                    if(!w.isFinite()||kotlin.math.abs(w)<1e-12)continue
                    val xyz=DoubleArray(3){i->xyz4.get(i,j)[0]/w}
                    if(xyz.any{!it.isFinite()})continue
                    val va=project(a.p,xyz)?:continue;val vb=project(b.p,xyz)?:continue
                    val ea=dist(va,rawA[j]);val e2=dist(vb,rawB[j])
                    if(ea>0.8||e2>0.8)continue
                    val i=kept[j];val index=indices[i]
                    sectors.add(index*8/contour.size)
                    rows.put(JSONObject().put("fil_outline_index",index)
                        .put("xyz_paper_mm",PrecalBurstAudit3250.array3250(xyz))
                        .put("winner_raw_px",JSONArray().put(rawA[j].x).put(rawA[j].y))
                        .put("second_raw_px",JSONArray().put(rawB[j].x).put(rawB[j].y))
                        .put("forward_backward_rectified_px",fb[j])
                        .put("winner_reprojection_px",ea).put("second_reprojection_px",e2)
                        .put("physical_surface_verified",false))
                }
                return report.put("points",rows).put("triangulated_count",rows.length())
                    .put("occupied_outline_octants",sectors.size)
                    .put("status",if(rows.length()>0)"OBSERVED_CONTOUR_Z_CANDIDATES_UNVALIDATED"
                        else "NO_VALID_TRIANGULATIONS")
            } finally { mats.asReversed().forEach{it.release()} }
        }

        private fun saveArchive3250(selected3250: Candidate3250?, processingError3250: String? = null): String? {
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
                    runCatching { looseDemolensDepth3250(selected3250) }.getOrElse {
                        JSONObject().put("status","DEPTH_EXPERIMENT_ERROR").put("reason",it.message?:it.javaClass.simpleName)
                            .put("authority",false).put("curve_base_measured",false)
                    }
                } else null
                val manifest3250 = JSONObject()
                    .put("demolens_depth",depth3250 ?: JSONObject.NULL)
                    .put("schema_version", 2)
                    .put("archive_content", "expanded_rectified_binary_pngs_no_photographs")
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
                PrecalBurstAudit3250.save3250(ctx3250, sessionId3250, binaryFrames3250, manifest3250)
                    .also { archive3250 ->
                        if (archive3250 != null) binaryFrames3250.forEach {
                            archivedBinaryIndices3250 += it.index3250
                            it.binary3250.delete()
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


