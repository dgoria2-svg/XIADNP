package com.dg.precaldnp.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import com.dg.precaldnp.vision.TemplateGeometryRectifier3250
import com.dg.precaldnp.vision.TemplateGeometryResult3250
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService

object PrecalBurst3250 {
    private const val TAG = "Precal/StillBlend"

    data class Config3250(
        val maxShots3250: Int = 3,
        val delayMs3250: Long = 180L,
        val maxDecodeDim3250: Int = 2800
    )

    data class Selected3250(
        val index3250: Int,
        val uri3250: Uri,
        val geometry3250: TemplateGeometryResult3250
    )

    data class Result3250(
        val selected3250: Selected3250?,
        val capturedCount3250: Int
    )

    private data class Shot3250(
        val index3250: Int,
        val file3250: File,
        val uri3250: Uri
    )

    private data class Candidate3250(
        val shot3250: Shot3250,
        val geometry3250: TemplateGeometryResult3250,
        val markersFound3250: Boolean,
        val markersPostFound3250: Boolean,
        val circleFound3250: Boolean,

        // Queda para auditoría: Ø100 vs cuadrados.
        val circleErr3250: Double,

        // Nuevo: Ø100 vs círculos laterales.
        val lateralPxMm3250: Double,
        val circleLateralErr3250: Double,

        val markerQ3250: Double,
        val postQ3250: Double,
        val postCenterErr3250: Double
    )

    fun run3250(
        ctx3250: Context,
        imageCapture3250: ImageCapture,
        callbackExecutor3250: Executor,
        bgExecutor3250: ExecutorService,
        cfg3250: Config3250 = Config3250(),
        onDone3250: (Result3250) -> Unit
    ) {
        Runner3250(
            ctx3250 = ctx3250,
            imageCapture3250 = imageCapture3250,
            callbackExecutor3250 = callbackExecutor3250,
            bgExecutor3250 = bgExecutor3250,
            cfg3250 = cfg3250,
            onDone3250 = onDone3250
        ).start3250()
    }

    private class Runner3250(
        private val ctx3250: Context,
        private val imageCapture3250: ImageCapture,
        private val callbackExecutor3250: Executor,
        private val bgExecutor3250: ExecutorService,
        private val cfg3250: Config3250,
        private val onDone3250: (Result3250) -> Unit
    ) {
        private val main3250 = Handler(Looper.getMainLooper())
        private val shots3250 = ArrayList<Shot3250>()
        private var nextIndex3250 = 0
        private var finalized3250 = false

        fun start3250() {
            File(ctx3250.cacheDir, "precal_burst_3250").listFiles()?.forEach { staleFile3250 ->
                runCatching { staleFile3250.delete() }
            }
            captureNext3250()
        }

        private fun captureNext3250() {
            if (finalized3250) return
            if (nextIndex3250 >= cfg3250.maxShots3250.coerceIn(3, 5)) {
                finalizeAndSelect3250()
                return
            }

            val index3250 = nextIndex3250++
            val file3250 = buildCaptureFile3250(index3250)
            val output3250 = ImageCapture.OutputFileOptions.Builder(file3250).build()
            imageCapture3250.takePicture(
                output3250,
                callbackExecutor3250,
                object : ImageCapture.OnImageSavedCallback {
                    override fun onError(exc: ImageCaptureException) {
                        runCatching { file3250.delete() }
                        Log.w(TAG, "PRECAL_BURST_CAPTURE_ERROR3250 index=$index3250 reason=${exc.message}", exc)
                        main3250.postDelayed({ captureNext3250() }, cfg3250.delayMs3250)
                    }

                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        shots3250 += Shot3250(index3250, file3250, Uri.fromFile(file3250))
                        main3250.postDelayed({ captureNext3250() }, cfg3250.delayMs3250)
                    }
                }
            )
        }

        private fun finalizeAndSelect3250() {
            if (finalized3250) return
            finalized3250 = true
            bgExecutor3250.execute {
                val candidates3250 = shots3250.mapNotNull { shot3250 ->
                    val bmp3250 = decodeBitmap3250(shot3250.uri3250, cfg3250.maxDecodeDim3250)
                    if (bmp3250 == null) {
                        Log.w(
                            TAG,
                            "PRECAL_BURST_CANDIDATE3250 " +
                                    "index=${shot3250.index3250} " +
                                    "pxPerMmUsed=NaN pxPerMmX=NaN pxPerMmY=NaN " +
                                    "circleErr=NaN markerQ=NaN postQ=NaN postCenterErr=NaN " +
                                    "accepted=false decode=false"
                        )
                        return@mapNotNull null
                    }
                    val geometry3250 = try {
                        TemplateGeometryRectifier3250.rectify(bmp3250)
                    } finally {
                        runCatching { bmp3250.recycle() }
                    }
                    val candidate3250 = Candidate3250(
                        shot3250 = shot3250,
                        geometry3250 = geometry3250,
                        markersFound3250 = geometry3250.markerCentersOriginal.size >= 4,
                        markersPostFound3250 = inferMarkersPostFound3250(geometry3250),
                        circleFound3250 =
                            geometry3250.circleCenterRectified != null &&
                                    geometry3250.pxPerMmCircle.isFinite(),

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
                            )
                    )
                    logCandidate3250(candidate3250)
                    candidate3250
                }

                val selected3250 = candidates3250.maxWithOrNull(Comparator(::compareCandidates3250))
                candidates3250
                    .filter { it !== selected3250 }
                    .forEach { releaseGeometry3250(it.geometry3250) }

                selected3250?.let { logSelected3250(it) }
                    ?: Log.w(TAG, "PRECAL_BURST_SELECTED3250 index=-1 pxPerMmUsed=NaN circleErr=NaN reason=no_candidates")

                val selectedFile3250 = selected3250?.shot3250?.file3250
                shots3250
                    .asSequence()
                    .filter { it.file3250 != selectedFile3250 }
                    .forEach { shot3250 -> runCatching { shot3250.file3250.delete() } }

                main3250.post {
                    onDone3250(
                        Result3250(
                            selected3250 = selected3250?.let {
                                Selected3250(
                                    index3250 = it.shot3250.index3250,
                                    uri3250 = it.shot3250.uri3250,
                                    geometry3250 = it.geometry3250
                                )
                            },
                            capturedCount3250 = shots3250.size
                        )
                    )
                }
            }
        }

        private fun buildCaptureFile3250(index3250: Int): File {
            val dir3250 = File(ctx3250.cacheDir, "precal_burst_3250").apply { mkdirs() }
            val stamp3250 = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
            return File(dir3250, "PRECAL_BURST_${stamp3250}_${index3250}.jpg")
        }

        @SuppressLint("UseKtx")
        private fun decodeBitmap3250(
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
                    ImageDecoder.decodeBitmap(source3250) {
                            decoder3250,
                            info3250,
                            _ ->

                        decoder3250.isMutableRequired = false
                        decoder3250.allocator =
                            ImageDecoder.ALLOCATOR_SOFTWARE

                        val w3250 =
                            info3250.size.width

                        val h3250 =
                            info3250.size.height

                        sourceW3250 = w3250
                        sourceH3250 = h3250

                        val scale3250 =
                            if (w3250 >= h3250) {
                                maxDim3250.toFloat() / w3250
                            } else {
                                maxDim3250.toFloat() / h3250
                            }

                        if (scale3250 < 1f) {

                            requestedW3250 =
                                (w3250 * scale3250).toInt()

                            requestedH3250 =
                                (h3250 * scale3250).toInt()

                            decoder3250.setTargetSize(
                                requestedW3250,
                                requestedH3250
                            )

                        } else {

                            requestedW3250 = w3250
                            requestedH3250 = h3250
                        }
                    }

                Log.d(
                    TAG,
                    "PRECAL_CAPTURE_BITMAP3250 " +
                            "source=${sourceW3250}x${sourceH3250} " +
                            "requested=${requestedW3250}x${requestedH3250} " +
                            "decoded=${bmp3250.width}x${bmp3250.height} " +
                            "maxDim=$maxDim3250"
                )

                bmp3250

            } catch (t3250: Throwable) {

                Log.w(
                    TAG,
                    "PRECAL_CAPTURE_BITMAP3250 decode_failed " +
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

            // Captura aceptada.
            { it.geometry3250.ok },

            // Cuadrados: sólo geometría/perspectiva.
            { it.markersFound3250 && it.markersPostFound3250 },

            // Debe existir Ø100.
            { it.circleFound3250 },

            // Deben existir los círculos laterales.
            { it.lateralPxMm3250.isFinite() },

            // AHORA decide la coherencia:
            // Ø100 contra círculos laterales.
            { -finiteOrInf3250(it.circleLateralErr3250) },

            // Desempates.
            { finiteOrNeg3250(it.geometry3250.confidence) },
            { finiteOrNeg3250(it.markerQ3250) },
            { finiteOrNeg3250(it.postQ3250) },
            { -finiteOrInf3250(it.postCenterErr3250) }
        )
    }

    private fun logCandidate3250(candidate3250: Candidate3250) {
        val g3250 = candidate3250.geometry3250
        Log.i(
            TAG,
            "PRECAL_BURST_CANDIDATE3250 " +
                    "index=${candidate3250.shot3250.index3250} " +
                    "pxPerMmUsed=${g3250.pxPerMmUsed.fmt3250()} " +
                    "pxPerMmX=${g3250.pxPerMmMarkersX.fmt3250()} " +
                    "pxPerMmY=${g3250.pxPerMmMarkersY.fmt3250()} " +
                    "circleErr=${candidate3250.circleErr3250.fmt3250()} " +
                    "lateralPxMm=${candidate3250.lateralPxMm3250.fmt3250()} " +
                    "circleLateralErr=${candidate3250.circleLateralErr3250.fmt3250()} " +
                    "markerQ=${candidate3250.markerQ3250.fmt3250()} " +
                    "postQ=${candidate3250.postQ3250.fmt3250()} " +
                    "postCenterErr=${candidate3250.postCenterErr3250.fmt3250()} " +
                    "accepted=${g3250.ok}"
        )
    }

    private fun logSelected3250(candidate3250: Candidate3250) {
        val g3250 = candidate3250.geometry3250
        val reason3250 = if (g3250.ok) "accepted_best_geometry" else "best_available_geometry_${g3250.reason}"
        Log.i(
            TAG,
            "PRECAL_BURST_SELECTED3250 " +
                    "index=${candidate3250.shot3250.index3250} " +
                    "pxPerMmUsed=${g3250.pxPerMmUsed.fmt3250()} " +
                    "circleErr=${candidate3250.circleErr3250.fmt3250()} " +
                    "lateralPxMm=${candidate3250.lateralPxMm3250.fmt3250()} " +
                    "circleLateralErr=${candidate3250.circleLateralErr3250.fmt3250()} " +
                    "reason=$reason3250"
        )
    }

    private fun inferMarkersPostFound3250(g3250: TemplateGeometryResult3250): Boolean {
        return g3250.markerCentersRectified.size >= 4 &&
                reasonDouble3250(g3250.reason, "postQ").isFinite() &&
                reasonDouble3250(g3250.reason, "postCenterErr").isFinite()
    }

    private fun reasonDouble3250(reason3250: String, key3250: String): Double {
        return reason3250
            .split(';')
            .firstOrNull { it.startsWith("$key3250=") }
            ?.substringAfter('=')
            ?.toDoubleOrNull()
            ?: Double.NaN
    }

    private fun releaseGeometry3250(g3250: TemplateGeometryResult3250) {
        runCatching { g3250.rectifiedBitmap?.recycle() }
        runCatching { g3250.homography?.release() }
    }

    private fun finiteOrInf3250(v3250: Double): Double =
        if (v3250.isFinite()) v3250 else Double.POSITIVE_INFINITY

    private fun finiteOrNeg3250(v3250: Double): Double =
        if (v3250.isFinite()) v3250 else Double.NEGATIVE_INFINITY

    private fun Double.fmt3250(): String =
        if (!isFinite()) "NaN" else "%.4f".format(Locale.US, this)
}

