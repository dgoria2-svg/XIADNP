package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import kotlin.math.max

object DnpBurstOrchestrator3250 {

    private const val TAG = "DnpBurstOrch3250"

    enum class LightPhase3250 {
        TORCH_ON,
        TORCH_OFF,
        UNKNOWN
    }

    data class BurstConfig3250(
        val durationMs: Long = 1000L,
        val maxShots: Int = 10,
        val delayMs: Long = 80L,
        // Se conservan por compatibilidad de llamada. En modo SINGLE_RUN no
        // deciden cuántas fotos atraviesan DnpFacePipeline3250.
        val topK: Int = 3,
        val perLightPhaseK3250: Int = 2,
        val keepTopKOnFail: Boolean = false
    )

    data class Result3250<T : Any>(
        val bestOut: T?,
        val bestUri: Uri?,
        val cleanupOnExit: List<String>,
        val capturedCount: Int,
        val keptCount: Int
    )

    private data class Shot3250(
        val index3250: Int,
        val file3250: File,
        val uri3250: Uri,
        val lightPhase3250: LightPhase3250,
        val requestElapsedMs3250: Long,
        var sharpness3250: Double = Double.NaN,
        // JPEG original retenido en RAM durante la rafaga; PNG solo despues de apagar torch.
        val jpegBytes3250: ByteArray? = null,
        val rotationDeg3250: Int = 0,
        val fullPhotoFrame3250: com.dg.precaldnp.vision.FullPhotoScale3250.Frame3250? = null
    )

    fun <T : Any> run3250(
        ctx: Context,
        imageCapture: ImageCapture,
        authority: String,
        orderId: String,
        cfg: BurstConfig3250,
        bgExecutor: ExecutorService,
        measure: (Uri) -> T?,
        score: (out: T, sharpness: Double) -> Double,
        lightPhaseProvider3250: () -> LightPhase3250 = {
            LightPhase3250.UNKNOWN
        },
        cleanupTokens: (T) -> List<String> = {
            emptyList()
        },
        onAcquisitionFinished3250: (() -> Unit)? = null,
        fullPhotoFrameProvider3250: ((ImageProxy) -> com.dg.precaldnp.vision.FullPhotoScale3250.Frame3250?)? = null,
        onSelectedFullPhoto3250: ((com.dg.precaldnp.vision.FullPhotoScale3250.Frame3250?) -> Unit)? = null,
        onCandidatesProcessed3250: ((
            sessionId3250: String,
            winnerRunTag3250: String?
        ) -> Unit)? = null,
        onDoneMain: (Result3250<T>) -> Unit
    ) {
        Runner3250(
            ctx3250 = ctx,
            imageCapture3250 = imageCapture,
            authority3250 = authority,
            orderId3250 = orderId,
            cfg3250 = cfg,
            bgExecutor3250 = bgExecutor,
            measure3250 = measure,
            score3250 = score,
            lightPhaseProvider3250 = lightPhaseProvider3250,
            cleanupTokens3250 = cleanupTokens,
            onAcquisitionFinished3250 = onAcquisitionFinished3250,
            fullPhotoFrameProvider3250 = fullPhotoFrameProvider3250,
            onSelectedFullPhoto3250 = onSelectedFullPhoto3250,
            onCandidatesProcessed3250 = onCandidatesProcessed3250,
            onDoneMain3250 = onDoneMain
        ).start3250()
    }

    private class Runner3250<T : Any>(
        private val ctx3250: Context,
        private val imageCapture3250: ImageCapture,
        private val authority3250: String,
        private val orderId3250: String,
        private val cfg3250: BurstConfig3250,
        private val bgExecutor3250: ExecutorService,
        private val measure3250: (Uri) -> T?,
        private val score3250: (T, Double) -> Double,
        private val lightPhaseProvider3250: () -> LightPhase3250,
        private val cleanupTokens3250: (T) -> List<String>,
        private val onAcquisitionFinished3250: (() -> Unit)?,
        private val fullPhotoFrameProvider3250: ((ImageProxy) -> com.dg.precaldnp.vision.FullPhotoScale3250.Frame3250?)?,
        private val onSelectedFullPhoto3250: ((com.dg.precaldnp.vision.FullPhotoScale3250.Frame3250?) -> Unit)?,
        private val onCandidatesProcessed3250: ((
            sessionId3250: String,
            winnerRunTag3250: String?
        ) -> Unit)?,
        private val onDoneMain3250: (Result3250<T>) -> Unit
    ) {

        private val main3250 = Handler(Looper.getMainLooper())
        private val burstStartUptimeMs3250 = SystemClock.uptimeMillis()
        private val deadlineUptimeMs3250 = burstStartUptimeMs3250 + cfg3250.durationMs

        private var capturedCount3250 = 0
        private var issuedCount3250 = 0
        private var finalized3250 = false

        /*
         * Contrato SINGLE_RUN:
         *
         * 1) CameraX entrega cada candidato como ImageProxy a resolución completa.
         * 2) Sharpness se calcula sobre el ImageProxy; no reduce la imagen medida.
         * 3) En formato JPEG se retienen temporalmente solo los bytes de la mejor.
         * 4) Apagada la linterna, se decodifica/rota/guarda UN PNG full-res.
         * 5) La ganadora entra una sola vez al pipeline.
         *
         * De esta forma V2 edge -> anatomía -> polilíneas alimenta una única
         * corrida de Radial y una única corrida del registro global/V10.
         */
        private val capturedShots3250 =
            ArrayList<Shot3250>(max(1, cfg3250.maxShots))

        private val burstSessionId3250 =
            SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US)
                .format(Date()) + "_" + SystemClock.uptimeMillis()

        private val burstSessionDir3250 =
            File(
                File(ctx3250.cacheDir, "dnp_burst_3250").apply { mkdirs() },
                "burst_$burstSessionId3250"
            ).apply { mkdirs() }

        fun start3250() {
            Log.d(
                TAG,
                "DNP_BURST_SESSION3250 id=$burstSessionId3250 " +
                        "dir=${burstSessionDir3250.absolutePath} mode=SINGLE_PIPELINE_RUN"
            )
            captureNext3250()
        }

        private fun buildTempFilePng3250(
            index3250: Int,
            lightPhase3250: LightPhase3250
        ): File {
            val stamp3250 =
                SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())

            return File(
                burstSessionDir3250,
                "face_${orderId3250}_BURST_${burstSessionId3250}_" +
                        "${stamp3250}_${index3250}_${lightPhase3250.name}.png"
            )
        }

        private fun uriForFile3250(file3250: File): Uri =
            FileProvider.getUriForFile(
                ctx3250,
                authority3250,
                file3250
            )

        private fun captureNext3250() {
            if (finalized3250) return

            val nowUptimeMs3250 = SystemClock.uptimeMillis()
            if (
                nowUptimeMs3250 >= deadlineUptimeMs3250 ||
                issuedCount3250 >= cfg3250.maxShots
            ) {
                finalizeAndMeasure3250()
                return
            }

            val requestIndex3250 = issuedCount3250++
            val requestLightPhase3250 =
                runCatching { lightPhaseProvider3250() }
                    .getOrDefault(LightPhase3250.UNKNOWN)
            val requestElapsedMs3250 = nowUptimeMs3250 - burstStartUptimeMs3250

            Log.d(
                TAG,
                "DNP_BURST_REQUEST3250 index=$requestIndex3250 " +
                        "elapsedMs=$requestElapsedMs3250 " +
                        "phase=$requestLightPhase3250 mode=IMAGE_PROXY_PNG_LOSSLESS"
            )

            imageCapture3250.takePicture(
                bgExecutor3250,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onError(exc3250: ImageCaptureException) {
                        Log.w(
                            TAG,
                            "DNP_BURST_CAPTURE_ERROR3250 index=$requestIndex3250 " +
                                    "phase=$requestLightPhase3250 reason=${exc3250.message}",
                            exc3250
                        )
                        scheduleNext3250()
                    }

                    override fun onCaptureSuccess(image3250: ImageProxy) {
                        try {
                            capturedCount3250++

                            val sharpness3250 =
                                computeSharpnessScoreFromImageProxy3250(image3250)

                            val previousBest3250 =
                                capturedShots3250.maxByOrNull { shot3250 ->
                                    if (shot3250.sharpness3250.isFinite()) {
                                        shot3250.sharpness3250
                                    } else {
                                        Double.NEGATIVE_INFINITY
                                    }
                                }

                            val keep3250 =
                                previousBest3250 == null ||
                                        !previousBest3250.sharpness3250.isFinite() ||
                                        sharpness3250 > previousBest3250.sharpness3250

                            Log.d(
                                TAG,
                                "DNP_BURST_CAPTURED3250 index=$requestIndex3250 " +
                                        "elapsedMs=$requestElapsedMs3250 " +
                                        "phase=$requestLightPhase3250 " +
                                        "captured=$capturedCount3250 " +
                                        "buffer=${image3250.width}x${image3250.height} " +
                                        "format=${image3250.format} " +
                                        "sharp=${String.format(Locale.US, "%.3f", sharpness3250)} " +
                                        "keep=$keep3250 mode=IMAGE_PROXY_PNG_LOSSLESS"
                            )

                            if (keep3250) {
                                val jpegBytes3250 =
                                    if (image3250.format == ImageFormat.JPEG &&
                                        image3250.planes.isNotEmpty()
                                    ) {
                                        val buf3250 =
                                            image3250.planes[0].buffer.duplicate().apply { rewind() }
                                        ByteArray(buf3250.remaining()).also { buf3250.get(it) }
                                    } else {
                                        null
                                    }

                                val rotationDeg3250 = image3250.imageInfo.rotationDegrees
                                val file3250 =
                                    buildTempFilePng3250(
                                        requestIndex3250,
                                        requestLightPhase3250
                                    )

                                // El JPEG se retiene en RAM: NO decodificar, rotar ni
                                // comprimir PNG mientras el paciente recibe luz.
                                if (jpegBytes3250 == null) {
                                    // Respaldo no-JPEG, con watchdog de torch activo.
                                    val bmp3250 = imageProxyToBitmapArgb88883250(image3250)
                                    if (bmp3250 == null) {
                                        Log.w(
                                            TAG,
                                            "DNP_BURST_PNG_SKIP3250 index=$requestIndex3250 " +
                                                    "reason=imageproxy_decode_failed " +
                                                    "format=${image3250.format} planes=${image3250.planes.size}"
                                        )
                                        return
                                    }
                                    val rotated3250 = rotateBitmapIfNeeded3250(
                                        bmp3250, rotationDeg3250
                                    )
                                    try {
                                        savePng3250(file3250, rotated3250)
                                    } finally {
                                        if (rotated3250 !== bmp3250) {
                                            runCatching { rotated3250.recycle() }
                                        }
                                        runCatching { bmp3250.recycle() }
                                    }
                                }

                                capturedShots3250.forEach { old3250 ->
                                    safeDeleteToken3250(old3250.file3250.absolutePath)
                                }
                                capturedShots3250.clear()

                                capturedShots3250 +=
                                    Shot3250(
                                        index3250 = requestIndex3250,
                                        file3250 = file3250,
                                        uri3250 = uriForFile3250(file3250),
                                        lightPhase3250 = requestLightPhase3250,
                                        requestElapsedMs3250 = requestElapsedMs3250,
                                        sharpness3250 = sharpness3250,
                                        jpegBytes3250 = jpegBytes3250,
                                        rotationDeg3250 = rotationDeg3250,
                                        fullPhotoFrame3250 = fullPhotoFrameProvider3250?.invoke(image3250)
                                    )

                                Log.d(
                                    TAG,
                                    "DNP_BURST_CANDIDATE_BUFFERED3250 index=$requestIndex3250 " +
                                            "format=${image3250.format} jpegBytes=${jpegBytes3250?.size ?: 0} " +
                                            "pngDeferred=${jpegBytes3250 != null} " +
                                            "sharp=${String.format(Locale.US, "%.3f", sharpness3250)}"
                                )
                            }
                        } catch (t3250: Throwable) {
                            Log.w(
                                TAG,
                                "DNP_BURST_CAPTURE_PROCESS3250 index=$requestIndex3250 " +
                                        "reason=${t3250.javaClass.simpleName}:${t3250.message}",
                                t3250
                            )
                        } finally {
                            runCatching { image3250.close() }
                            scheduleNext3250()
                        }
                    }
                }
            )
        }

        private fun scheduleNext3250() {
            main3250.postDelayed(
                { captureNext3250() },
                cfg3250.delayMs
            )
        }

        private fun analyzeSharpnessAfterCapture3250() {
            capturedShots3250.forEach { shot3250 ->
                shot3250.sharpness3250 =
                    computeSharpnessFromJpegFile3250(shot3250.file3250)

                Log.d(
                    TAG,
                    "DNP_BURST_ANALYZE3250 index=${shot3250.index3250} " +
                            "phase=${shot3250.lightPhase3250} " +
                            "elapsedMs=${shot3250.requestElapsedMs3250} " +
                            "sharp=" + String.format(
                                Locale.US,
                                "%.3f",
                                shot3250.sharpness3250
                            )
                )
            }
        }

        private fun selectSingleSharpest3250(): Shot3250? =
            capturedShots3250
                .maxByOrNull { shot3250 ->
                    if (shot3250.sharpness3250.isFinite()) {
                        shot3250.sharpness3250
                    } else {
                        Double.NEGATIVE_INFINITY
                    }
                }
                ?: capturedShots3250.firstOrNull()

        private fun runTagFromShot3250(shot3250: Shot3250): String? {
            val match3250 =
                Regex(
                    "_(\\d{8}_\\d{6}_\\d{3})_(\\d+)_" +
                            "(TORCH_ON|TORCH_OFF|UNKNOWN)\\.(?:png|jpe?g)$",
                    RegexOption.IGNORE_CASE
                ).find(shot3250.file3250.name)
                    ?: return null

            return match3250.groupValues[1] + "_" +
                    match3250.groupValues[2] + "_" +
                    match3250.groupValues[3]
        }

        private fun materializeWinningPngAfterTorchOff3250(shot3250: Shot3250): Boolean {
            val jpeg3250 = shot3250.jpegBytes3250
                ?: return shot3250.file3250.exists() && shot3250.file3250.length() > 0L

            val decoded3250 =
                BitmapFactory.decodeByteArray(jpeg3250, 0, jpeg3250.size)
                    ?: return false
            val bmp3250 =
                if (decoded3250.config == Bitmap.Config.ARGB_8888) {
                    decoded3250
                } else {
                    decoded3250.copy(Bitmap.Config.ARGB_8888, false).also {
                        runCatching { decoded3250.recycle() }
                    }
                }

            try {
                val rotated3250 =
                    rotateBitmapIfNeeded3250(bmp3250, shot3250.rotationDeg3250)
                try {
                    savePng3250(shot3250.file3250, rotated3250)
                } finally {
                    if (rotated3250 !== bmp3250) {
                        runCatching { rotated3250.recycle() }
                    }
                }
            } finally {
                runCatching { bmp3250.recycle() }
            }

            val saved3250 = shot3250.file3250.exists() &&
                    shot3250.file3250.length() > 0L
            Log.d(
                TAG,
                "DNP_BURST_PNG_AFTER_TORCH_OFF3250 index=${shot3250.index3250} " +
                        "bytes=${shot3250.file3250.length()} ok=$saved3250"
            )
            return saved3250
        }

        private fun finalizeAndMeasure3250() {
            if (finalized3250) return
            finalized3250 = true

            val acquisitionElapsedMs3250 =
                SystemClock.uptimeMillis() - burstStartUptimeMs3250

            Log.d(
                TAG,
                "DNP_BURST_ACQUISITION_DONE3250 " +
                        "captured=$capturedCount3250 issued=$issuedCount3250 " +
                        "elapsedMs=$acquisitionElapsedMs3250 " +
                        "action=torch_off_before_analysis"
            )

            // Garantiza torch OFF en main ANTES del procesamiento del JPEG/PNG.
            main3250.post {
                runCatching {
                    onAcquisitionFinished3250?.invoke()
                }.onFailure {
                    Log.w(TAG, "DNP_BURST_TORCH_OFF_CALLBACK_FAILED3250", it)
                }

                bgExecutor3250.execute {
                var selectedShot3250: Shot3250? = null

                try {
                    if (capturedShots3250.isEmpty()) {
                        main3250.post {
                            onDoneMain3250(
                                Result3250(
                                    bestOut = null,
                                    bestUri = null,
                                    cleanupOnExit = emptyList(),
                                    capturedCount = capturedCount3250,
                                    keptCount = 0
                                )
                            )
                        }
                        return@execute
                    }

                    // La adquisición terminó. La nitidez ya quedó medida sobre el ImageProxy original.
                    selectedShot3250 = selectSingleSharpest3250()

                    if (selectedShot3250 == null) {
                        capturedShots3250.forEach {
                            safeDeleteToken3250(it.file3250.absolutePath)
                        }
                        safeDeleteToken3250(burstSessionDir3250.absolutePath)
                        main3250.post {
                            onDoneMain3250(
                                Result3250(
                                    bestOut = null,
                                    bestUri = null,
                                    cleanupOnExit = emptyList(),
                                    capturedCount = capturedCount3250,
                                    keptCount = 0
                                )
                            )
                        }
                        return@execute
                    }

                    check(materializeWinningPngAfterTorchOff3250(selectedShot3250)) {
                        "winner_png_materialization_failed"
                    }
                    onSelectedFullPhoto3250?.invoke(selectedShot3250.fullPhotoFrame3250)

                    val selectedPath3250 = selectedShot3250.file3250.absolutePath

                    // Antes de tocar el pipeline ya quedó una sola imagen.
                    capturedShots3250
                        .filter { it.file3250.absolutePath != selectedPath3250 }
                        .forEach { safeDeleteToken3250(it.file3250.absolutePath) }

                    Log.d(
                        TAG,
                        "DNP_BURST_SINGLE_SELECTED3250 " +
                                "idx=${selectedShot3250.index3250} " +
                                "phase=${selectedShot3250.lightPhase3250} " +
                                "elapsedMs=${selectedShot3250.requestElapsedMs3250} " +
                                "sharp=" + String.format(
                                    Locale.US,
                                    "%.3f",
                                    selectedShot3250.sharpness3250
                                ) + " " +
                                "captured=${capturedShots3250.size} " +
                                "legacyTopK=${cfg3250.topK} " +
                                "legacyPerPhaseK=${cfg3250.perLightPhaseK3250} " +
                                "mode=SINGLE_SHARPEST_BEFORE_PIPELINE"
                    )

                    Log.d(
                        TAG,
                        "DNP_BURST_MEASURE3250 " +
                                "index=${selectedShot3250.index3250} " +
                                "phase=${selectedShot3250.lightPhase3250} " +
                                "elapsedMs=${selectedShot3250.requestElapsedMs3250} " +
                                "sharp=" + String.format(
                                    Locale.US,
                                    "%.3f",
                                    selectedShot3250.sharpness3250
                                ) + " mode=SINGLE_PIPELINE_RUN"
                    )

                    // ÚNICA llamada al pipeline DNP del burst.
                    val out3250 =
                        try {
                            measure3250(selectedShot3250.uri3250)
                        } catch (t3250: Throwable) {
                            Log.w(
                                TAG,
                                "measure failed: ${selectedShot3250.uri3250}",
                                t3250
                            )
                            null
                        }

                    val runTag3250 = runTagFromShot3250(selectedShot3250)

                    // Cierra/debuggea la sesión de evidencia usando exactamente
                    // el mismo frame que ya atravesó el pipeline. No dispara
                    // una segunda medición.
                    runCatching {
                        onCandidatesProcessed3250?.invoke(
                            burstSessionId3250,
                            runTag3250
                        )
                    }.onFailure { t3250 ->
                        Log.w(
                            TAG,
                            "DNP_BURST_POST_PROCESS3250 " +
                                    "session=$burstSessionId3250 reason=${t3250.message}",
                            t3250
                        )
                    }

                    if (out3250 != null) {
                        val auditScore3250 =
                            score3250(out3250, selectedShot3250.sharpness3250)

                        Log.d(
                            TAG,
                            "DNP_BURST_SINGLE_RESULT3250 " +
                                    "run=${runTag3250 ?: "null"} " +
                                    "score=$auditScore3250 success=true"
                        )
                    } else {
                        Log.w(
                            TAG,
                            "DNP_BURST_SINGLE_RESULT3250 " +
                                    "run=${runTag3250 ?: "null"} success=false " +
                                    "fallbackSecondCandidate=false"
                        )
                    }

                    val winner3250 =
                        selectedShot3250.takeIf { out3250 != null }

                    if (winner3250 == null && !cfg3250.keepTopKOnFail) {
                        safeDeleteToken3250(selectedShot3250.file3250.absolutePath)
                    }

                    val cleanup3250 = ArrayList<String>(8)

                    if (winner3250 != null) {
                        cleanup3250 += winner3250.file3250.absolutePath
                    }

                    if (out3250 != null) {
                        cleanup3250 += cleanupTokens3250(out3250)
                    }

                    cleanup3250 += burstSessionDir3250.absolutePath

                    main3250.post {
                        onDoneMain3250(
                            Result3250(
                                bestOut = out3250,
                                bestUri = winner3250?.uri3250,
                                cleanupOnExit = cleanup3250,
                                capturedCount = capturedCount3250,
                                keptCount = 1
                            )
                        )
                    }

                } catch (t3250: Throwable) {
                    Log.e(TAG, "finalize failed", t3250)

                    capturedShots3250.forEach {
                        safeDeleteToken3250(it.file3250.absolutePath)
                    }
                    safeDeleteToken3250(burstSessionDir3250.absolutePath)

                    main3250.post {
                        onDoneMain3250(
                            Result3250(
                                bestOut = null,
                                bestUri = null,
                                cleanupOnExit = emptyList(),
                                capturedCount = capturedCount3250,
                                keptCount = if (selectedShot3250 != null) 1 else 0
                            )
                        )
                    }
                }
                }
            }
        }

        private fun safeDeleteToken3250(token3250: String) {
            try {
                when {
                    token3250.startsWith("content:") ->
                        ctx3250.contentResolver.delete(
                            Uri.parse(token3250),
                            null,
                            null
                        )

                    token3250.startsWith("file:") ->
                        Uri.parse(token3250).path?.let { File(it).delete() }

                    else -> File(token3250).delete()
                }
            } catch (_: Throwable) {
            }
        }


        private fun computeSharpnessScoreFromImageProxy3250(image3250: ImageProxy): Double {
            return try {
                when (image3250.format) {
                    ImageFormat.YUV_420_888 -> computeSharpnessFromYPlane3250(image3250)
                    ImageFormat.JPEG -> computeSharpnessFromJpegProxy3250(image3250)
                    else -> 0.0
                }
            } catch (_: Throwable) {
                0.0
            }
        }

        private fun computeSharpnessFromYPlane3250(image3250: ImageProxy): Double {
            if (image3250.planes.isEmpty()) return 0.0
            val yPlane3250 = image3250.planes[0]
            val yBuf3250 = yPlane3250.buffer.duplicate().apply { rewind() }
            val w3250 = image3250.width
            val h3250 = image3250.height
            if (w3250 < 8 || h3250 < 8) return 0.0

            val yRowStride3250 = yPlane3250.rowStride
            val yPixStride3250 = yPlane3250.pixelStride
            val yBytes3250 = ByteArray(yBuf3250.remaining())
            yBuf3250.get(yBytes3250)

            var n3250 = 0
            var sum3250 = 0.0
            var sumSq3250 = 0.0
            val step3250 = 2

            var y3250 = 1
            while (y3250 < h3250 - 1) {
                val row3250 = y3250 * yRowStride3250
                val rowU3250 = (y3250 - 1) * yRowStride3250
                val rowD3250 = (y3250 + 1) * yRowStride3250
                var x3250 = 1
                while (x3250 < w3250 - 1) {
                    val idx3250 = row3250 + x3250 * yPixStride3250
                    if (idx3250 !in yBytes3250.indices) return 0.0
                    val c3250 = yBytes3250[idx3250].toInt() and 0xFF
                    val l3250 = yBytes3250[row3250 + (x3250 - 1) * yPixStride3250].toInt() and 0xFF
                    val r3250 = yBytes3250[row3250 + (x3250 + 1) * yPixStride3250].toInt() and 0xFF
                    val u3250 = yBytes3250[rowU3250 + x3250 * yPixStride3250].toInt() and 0xFF
                    val d3250 = yBytes3250[rowD3250 + x3250 * yPixStride3250].toInt() and 0xFF
                    val lap3250 = (l3250 + r3250 + u3250 + d3250) - 4 * c3250
                    val value3250 = lap3250.toDouble()
                    sum3250 += value3250
                    sumSq3250 += value3250 * value3250
                    n3250++
                    x3250 += step3250
                }
                y3250 += step3250
            }

            if (n3250 <= 10) return 0.0
            val mean3250 = sum3250 / n3250
            return (sumSq3250 / n3250 - mean3250 * mean3250).coerceAtLeast(0.0)
        }

        private fun computeSharpnessFromJpegProxy3250(image3250: ImageProxy): Double {
            if (image3250.planes.isEmpty()) return 0.0
            val buf3250 = image3250.planes[0].buffer.duplicate().apply { rewind() }
            val bytes3250 = ByteArray(buf3250.remaining())
            buf3250.get(bytes3250)
            val options3250 = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inSampleSize = 8
            }
            val bmp3250 = BitmapFactory.decodeByteArray(bytes3250, 0, bytes3250.size, options3250)
                ?: return 0.0
            return try {
                computeSharpnessFromSmallBitmap3250(bmp3250)
            } finally {
                runCatching { bmp3250.recycle() }
            }
        }

        private fun imageProxyToBitmapArgb88883250(image3250: ImageProxy): Bitmap? {
            val w3250 = image3250.width
            val h3250 = image3250.height
            val planes3250 = image3250.planes

            if (image3250.format == ImageFormat.JPEG && planes3250.isNotEmpty()) {
                val buffer3250 = planes3250[0].buffer.duplicate().apply { rewind() }
                val bytes3250 = ByteArray(buffer3250.remaining())
                buffer3250.get(bytes3250)
                val decoded3250 = BitmapFactory.decodeByteArray(bytes3250, 0, bytes3250.size)
                    ?: return null
                return if (decoded3250.config == Bitmap.Config.ARGB_8888) {
                    decoded3250
                } else {
                    decoded3250.copy(Bitmap.Config.ARGB_8888, false).also {
                        runCatching { decoded3250.recycle() }
                    }
                }
            }

            if (image3250.format != ImageFormat.YUV_420_888 || planes3250.size < 3) {
                Log.w(
                    TAG,
                    "Unsupported ImageProxy for decode: fmt=${image3250.format} planes=${planes3250.size}"
                )
                return null
            }

            val yPlane3250 = planes3250[0]
            val uPlane3250 = planes3250[1]
            val vPlane3250 = planes3250[2]
            val yBuf3250 = yPlane3250.buffer.duplicate().apply { rewind() }
            val uBuf3250 = uPlane3250.buffer.duplicate().apply { rewind() }
            val vBuf3250 = vPlane3250.buffer.duplicate().apply { rewind() }
            val yBytes3250 = ByteArray(yBuf3250.remaining()).also { yBuf3250.get(it) }
            val uBytes3250 = ByteArray(uBuf3250.remaining()).also { uBuf3250.get(it) }
            val vBytes3250 = ByteArray(vBuf3250.remaining()).also { vBuf3250.get(it) }

            val yRowStride3250 = yPlane3250.rowStride
            val yPixStride3250 = yPlane3250.pixelStride
            val uRowStride3250 = uPlane3250.rowStride
            val vRowStride3250 = vPlane3250.rowStride
            val uPixStride3250 = uPlane3250.pixelStride
            val vPixStride3250 = vPlane3250.pixelStride
            val out3250 = IntArray(w3250 * h3250)
            var outIndex3250 = 0

            for (yy3250 in 0 until h3250) {
                val yRow3250 = yy3250 * yRowStride3250
                val uRow3250 = (yy3250 / 2) * uRowStride3250
                val vRow3250 = (yy3250 / 2) * vRowStride3250
                for (xx3250 in 0 until w3250) {
                    val yIdx3250 = yRow3250 + xx3250 * yPixStride3250
                    val uIdx3250 = uRow3250 + (xx3250 / 2) * uPixStride3250
                    val vIdx3250 = vRow3250 + (xx3250 / 2) * vPixStride3250
                    if (
                        yIdx3250 !in yBytes3250.indices ||
                        uIdx3250 !in uBytes3250.indices ||
                        vIdx3250 !in vBytes3250.indices
                    ) return null

                    val yValue3250 = yBytes3250[yIdx3250].toInt() and 0xFF
                    val uValue3250 = uBytes3250[uIdx3250].toInt() and 0xFF
                    val vValue3250 = vBytes3250[vIdx3250].toInt() and 0xFF
                    val c3250 = yValue3250 - 16
                    val d3250 = uValue3250 - 128
                    val e3250 = vValue3250 - 128
                    var r3250 = (298 * c3250 + 409 * e3250 + 128) shr 8
                    var g3250 = (298 * c3250 - 100 * d3250 - 208 * e3250 + 128) shr 8
                    var b3250 = (298 * c3250 + 516 * d3250 + 128) shr 8
                    r3250 = r3250.coerceIn(0, 255)
                    g3250 = g3250.coerceIn(0, 255)
                    b3250 = b3250.coerceIn(0, 255)
                    out3250[outIndex3250++] =
                        (0xFF shl 24) or (r3250 shl 16) or (g3250 shl 8) or b3250
                }
            }
            return Bitmap.createBitmap(out3250, w3250, h3250, Bitmap.Config.ARGB_8888)
        }

        private fun rotateBitmapIfNeeded3250(
            bmp3250: Bitmap,
            rotationDeg3250: Int
        ): Bitmap {
            val deg3250 = ((rotationDeg3250 % 360) + 360) % 360
            if (deg3250 == 0) return bmp3250
            val matrix3250 = Matrix().apply { postRotate(deg3250.toFloat()) }
            return Bitmap.createBitmap(
                bmp3250,
                0,
                0,
                bmp3250.width,
                bmp3250.height,
                matrix3250,
                true
            )
        }

        private fun savePng3250(file3250: File, bmp3250: Bitmap) {
            FileOutputStream(file3250).use { out3250 ->
                bmp3250.compress(Bitmap.CompressFormat.PNG, 100, out3250)
            }
        }

        private fun computeSharpnessFromJpegFile3250(file3250: File): Double {
            return try {
                val options3250 =
                    BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                        // Sólo ranking de nitidez; no modifica la foto elegida.
                        inSampleSize = 8
                    }

                val bmp3250 =
                    BitmapFactory.decodeFile(file3250.absolutePath, options3250)
                        ?: return 0.0

                try {
                    computeSharpnessFromSmallBitmap3250(bmp3250)
                } finally {
                    runCatching { bmp3250.recycle() }
                }
            } catch (_: Throwable) {
                0.0
            }
        }

        private fun computeSharpnessFromSmallBitmap3250(bmp3250: Bitmap): Double {
            val w3250 = bmp3250.width
            val h3250 = bmp3250.height
            if (w3250 < 8 || h3250 < 8) return 0.0

            val px3250 = IntArray(w3250 * h3250)
            bmp3250.getPixels(
                px3250,
                0,
                w3250,
                0,
                0,
                w3250,
                h3250
            )

            fun luma3250(color3250: Int): Int {
                val r3250 = color3250 shr 16 and 0xFF
                val g3250 = color3250 shr 8 and 0xFF
                val b3250 = color3250 and 0xFF
                return (77 * r3250 + 150 * g3250 + 29 * b3250) shr 8
            }

            var n3250 = 0
            var sum3250 = 0.0
            var sumSq3250 = 0.0
            val step3250 = 2

            var y3250 = 1
            while (y3250 < h3250 - 1) {
                var x3250 = 1
                while (x3250 < w3250 - 1) {
                    val center3250 = luma3250(px3250[y3250 * w3250 + x3250])
                    val left3250 = luma3250(px3250[y3250 * w3250 + x3250 - 1])
                    val right3250 = luma3250(px3250[y3250 * w3250 + x3250 + 1])
                    val up3250 = luma3250(px3250[(y3250 - 1) * w3250 + x3250])
                    val down3250 = luma3250(px3250[(y3250 + 1) * w3250 + x3250])

                    val lap3250 =
                        (left3250 + right3250 + up3250 + down3250) -
                                4 * center3250
                    val value3250 = lap3250.toDouble()

                    sum3250 += value3250
                    sumSq3250 += value3250 * value3250
                    n3250++
                    x3250 += step3250
                }
                y3250 += step3250
            }

            if (n3250 <= 10) return 0.0

            val mean3250 = sum3250 / n3250
            return (
                    sumSq3250 / n3250 -
                            mean3250 * mean3250
                    ).coerceAtLeast(0.0)
        }
    }
}

