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
        val topK: Int = 3,
        val perLightPhaseK3250: Int = 2,
        // si querés dataset: guardar además los topK aunque fallen en measure
        val keepTopKOnFail: Boolean = false
    )

    data class Result3250<T : Any>(
        val bestOut: T?,
        val bestUri: Uri?,
        // borrar estos tokens al salir de Results (winner + debug(s) si agregás)
        val cleanupOnExit: List<String>,
        val capturedCount: Int,
        val keptCount: Int
    )

    private data class Shot3250(
        val index3250: Int,
        val file: File,
        val uri: Uri,
        val sharpness: Double,
        val lightPhase3250: LightPhase3250,
        val requestElapsedMs3250: Long
    )

    fun <T : Any> run3250(
        ctx: Context,
        imageCapture: ImageCapture,
        authority: String,                  // "${packageName}.fileprovider"
        orderId: String,
        cfg: BurstConfig3250,
        bgExecutor: ExecutorService,
        measure: (Uri) -> T?,               // tu measureArcFitOnlyCore3250
        score: (out: T, sharpness: Double) -> Double,
        lightPhaseProvider3250: () -> LightPhase3250 = { LightPhase3250.UNKNOWN },
        cleanupTokens: (T) -> List<String> = { emptyList() },
        onDoneMain: (Result3250<T>) -> Unit
    ) {
        Runner3250(
            ctx = ctx,
            imageCapture = imageCapture,
            authority = authority,
            orderId = orderId,
            cfg = cfg,
            bgExecutor = bgExecutor,
            measure = measure,
            score = score,
            lightPhaseProvider3250 = lightPhaseProvider3250,
            cleanupTokens = cleanupTokens,
            onDoneMain = onDoneMain
        ).start()
    }

    private class Runner3250<T : Any>(
        private val ctx: Context,
        private val imageCapture: ImageCapture,
        private val authority: String,
        private val orderId: String,
        private val cfg: BurstConfig3250,
        private val bgExecutor: ExecutorService,
        private val measure: (Uri) -> T?,
        private val score: (T, Double) -> Double,
        private val lightPhaseProvider3250: () -> LightPhase3250,
        private val cleanupTokens: (T) -> List<String>,
        private val onDoneMain: (Result3250<T>) -> Unit
    ) {
        private val main = Handler(Looper.getMainLooper())

        private val burstStartUptimeMs3250 =
            SystemClock.uptimeMillis()

        private val deadlineUptimeMs3250 =
            burstStartUptimeMs3250 +
                    cfg.durationMs

        private var capturedCount = 0
        private var issuedCount3250 = 0
        private var finalized = false

        // Hasta perLightPhaseK + 1 por fase:
        // permite 2 ON + 2 OFF + 1 extra global sin guardar las 10 completas.
        private val retainedShots3250 =
            ArrayList<Shot3250>(
                max(
                    1,
                    cfg.topK + 2
                )
            )

        fun start() {
            File(ctx.cacheDir, "dnp_burst_3250")
                .listFiles()
                ?.forEach { staleFile3250 ->
                    runCatching { staleFile3250.delete() }
                }

            captureNext()
        }

        private fun buildTempFilePng(
            index3250: Int,
            lightPhase3250: LightPhase3250
        ): File {

            val dir3250 =
                File(
                    ctx.cacheDir,
                    "dnp_burst_3250"
                ).apply {
                    mkdirs()
                }

            val stamp3250 =
                SimpleDateFormat(
                    "yyyyMMdd_HHmmss_SSS",
                    Locale.US
                ).format(Date())

            val name3250 =
                "face_" +
                        orderId +
                        "_" +
                        stamp3250 +
                        "_" +
                        index3250 +
                        "_" +
                        lightPhase3250.name +
                        ".png"

            return File(
                dir3250,
                name3250
            )
        }

        private fun uriForFile(f: File): Uri =
            FileProvider.getUriForFile(ctx, authority, f)

        private fun qualifiesForRetention3250(
            phase3250: LightPhase3250,
            sharpness3250: Double
        ): Boolean {

            val keep3250 =
                if (
                    phase3250 ==
                    LightPhase3250.UNKNOWN
                ) {
                    1
                } else {
                    cfg.perLightPhaseK3250
                        .coerceAtLeast(1) +
                            1
                }

            val phaseShots3250 =
                retainedShots3250
                    .filter {
                        it.lightPhase3250 ==
                                phase3250
                    }

            if (
                phaseShots3250.size <
                keep3250
            ) {
                return true
            }

            val minSharp3250 =
                phaseShots3250
                    .minOfOrNull {
                        it.sharpness
                    }
                    ?: Double.NEGATIVE_INFINITY

            return sharpness3250 >
                    minSharp3250
        }

        private fun captureNext() {

            if (finalized) {
                return
            }

            val nowUptime3250 =
                SystemClock.uptimeMillis()

            if (
                nowUptime3250 >=
                deadlineUptimeMs3250 ||
                capturedCount >=
                cfg.maxShots ||
                issuedCount3250 >=
                cfg.maxShots
            ) {
                finalizeAndMeasure()
                return
            }

            val requestIndex3250 =
                issuedCount3250++

            // Snapshot de la fase al EMITIR takePicture(), no al callback.
            val requestLightPhase3250 =
                runCatching {
                    lightPhaseProvider3250()
                }
                    .getOrDefault(
                        LightPhase3250.UNKNOWN
                    )

            val requestElapsedMs3250 =
                nowUptime3250 -
                        burstStartUptimeMs3250

            Log.d(
                TAG,
                "DNP_BURST_REQUEST3250 index=" +
                        requestIndex3250 +
                        " elapsedMs=" +
                        requestElapsedMs3250 +
                        " phase=" +
                        requestLightPhase3250
            )

            imageCapture.takePicture(
                bgExecutor,
                object :
                    ImageCapture.OnImageCapturedCallback() {

                    override fun onError(
                        exc: ImageCaptureException
                    ) {

                        Log.w(
                            TAG,
                            "shot error index=" +
                                    requestIndex3250 +
                                    " phase=" +
                                    requestLightPhase3250 +
                                    " reason=" +
                                    exc.message,
                            exc
                        )

                        main.postDelayed(
                            {
                                captureNext()
                            },
                            cfg.delayMs
                        )
                    }

                    override fun onCaptureSuccess(
                        image: ImageProxy
                    ) {

                        try {

                            capturedCount++

                            val sharp3250 =
                                computeSharpnessScoreFromImageProxy3250(
                                    image
                                )

                            if (
                                !qualifiesForRetention3250(
                                    phase3250 =
                                        requestLightPhase3250,
                                    sharpness3250 =
                                        sharp3250
                                )
                            ) {

                                Log.d(
                                    TAG,
                                    "DNP_BURST_SKIP_RETENTION3250 index=" +
                                            requestIndex3250 +
                                            " phase=" +
                                            requestLightPhase3250 +
                                            " sharp=" +
                                            String.format(
                                                Locale.US,
                                                "%.3f",
                                                sharp3250
                                            )
                                )

                                return
                            }

                            val bmp3250 =
                                imageProxyToBitmapArgb88883250(
                                    image
                                )

                            if (bmp3250 == null) {

                                Log.w(
                                    TAG,
                                    "skip frame: cannot decode to bitmap " +
                                            "index=" +
                                            requestIndex3250 +
                                            " phase=" +
                                            requestLightPhase3250 +
                                            " fmt=" +
                                            image.format +
                                            " planes=" +
                                            image.planes.size
                                )

                                return
                            }

                            val bmpRot3250 =
                                rotateBitmapIfNeeded3250(
                                    bmp3250,
                                    image.imageInfo.rotationDegrees
                                )

                            val file3250 =
                                buildTempFilePng(
                                    index3250 =
                                        requestIndex3250,
                                    lightPhase3250 =
                                        requestLightPhase3250
                                )

                            savePng3250(
                                file3250,
                                bmpRot3250
                            )

                            try {
                                if (
                                    bmpRot3250 !==
                                    bmp3250
                                ) {
                                    bmpRot3250.recycle()
                                }
                            } catch (_: Throwable) {
                            }

                            try {
                                bmp3250.recycle()
                            } catch (_: Throwable) {
                            }

                            val shot3250 =
                                Shot3250(
                                    index3250 =
                                        requestIndex3250,
                                    file =
                                        file3250,
                                    uri =
                                        uriForFile(
                                            file3250
                                        ),
                                    sharpness =
                                        sharp3250,
                                    lightPhase3250 =
                                        requestLightPhase3250,
                                    requestElapsedMs3250 =
                                        requestElapsedMs3250
                                )

                            retainedShots3250 +=
                                shot3250

                            trimRetainedByLightPhase3250()

                            Log.d(
                                TAG,
                                "DNP_BURST_CAPTURED3250 index=" +
                                        shot3250.index3250 +
                                        " elapsedMs=" +
                                        shot3250.requestElapsedMs3250 +
                                        " phase=" +
                                        shot3250.lightPhase3250 +
                                        " sharp=" +
                                        String.format(
                                            Locale.US,
                                            "%.3f",
                                            shot3250.sharpness
                                        ) +
                                        " captured=" +
                                        capturedCount +
                                        " retained=" +
                                        retainedShots3250.size
                            )

                        } catch (t: Throwable) {

                            Log.w(
                                TAG,
                                "captureSuccess processing failed",
                                t
                            )

                        } finally {

                            try {
                                image.close()
                            } catch (_: Throwable) {
                            }

                            main.postDelayed(
                                {
                                    captureNext()
                                },
                                cfg.delayMs
                            )
                        }
                    }
                }
            )
        }

        private fun trimRetainedByLightPhase3250() {

            val phaseKeep3250 =
                (
                        cfg.perLightPhaseK3250
                            .coerceAtLeast(1) +
                                1
                        )
                    .coerceAtLeast(2)

            fun trimPhase3250(
                phase3250: LightPhase3250,
                keep3250: Int
            ) {

                val phaseShots3250 =
                    retainedShots3250
                        .filter {
                            it.lightPhase3250 ==
                                    phase3250
                        }
                        .sortedByDescending {
                            it.sharpness
                        }

                if (
                    phaseShots3250.size <=
                    keep3250
                ) {
                    return
                }

                phaseShots3250
                    .drop(
                        keep3250
                    )
                    .forEach { drop3250 ->

                        retainedShots3250.remove(
                            drop3250
                        )

                        safeDeleteToken(
                            drop3250.file.absolutePath
                        )
                    }
            }

            trimPhase3250(
                LightPhase3250.TORCH_ON,
                phaseKeep3250
            )

            trimPhase3250(
                LightPhase3250.TORCH_OFF,
                phaseKeep3250
            )

            trimPhase3250(
                LightPhase3250.UNKNOWN,
                1
            )
        }

        private fun selectDiverseCandidates3250():
            List<Shot3250> {

            val targetK3250 =
                max(
                    1,
                    cfg.topK
                )

            val perPhaseK3250 =
                cfg.perLightPhaseK3250
                    .coerceAtLeast(1)

            val selected3250 =
                ArrayList<Shot3250>(
                    targetK3250
                )

            fun takePhase3250(
                phase3250: LightPhase3250
            ) {

                retainedShots3250
                    .asSequence()
                    .filter {
                        it.lightPhase3250 ==
                                phase3250
                    }
                    .sortedByDescending {
                        it.sharpness
                    }
                    .take(
                        perPhaseK3250
                    )
                    .forEach {

                        if (
                            selected3250.size <
                            targetK3250
                        ) {
                            selected3250 += it
                        }
                    }
            }

            takePhase3250(
                LightPhase3250.TORCH_ON
            )

            takePhase3250(
                LightPhase3250.TORCH_OFF
            )

            retainedShots3250
                .asSequence()
                .filter {
                    it !in
                            selected3250
                }
                .sortedByDescending {
                    it.sharpness
                }
                .forEach {

                    if (
                        selected3250.size <
                        targetK3250
                    ) {
                        selected3250 += it
                    }
                }

            return selected3250
        }

        private fun finalizeAndMeasure() {
            if (finalized) return
            finalized = true

            bgExecutor.execute {

                var candidatesToMeasure3250:
                    List<Shot3250> =
                    emptyList()

                try {
                    if (retainedShots3250.isEmpty()) {
                        main.post {
                            onDoneMain(
                                Result3250(
                                    bestOut = null,
                                    bestUri = null,
                                    cleanupOnExit = emptyList(),
                                    capturedCount = capturedCount,
                                    keptCount = 0
                                )
                            )
                        }
                        return@execute
                    }

                    // seleccionar exactamente las candidatas diversas que vamos a comparar
                    candidatesToMeasure3250 =
                        selectDiverseCandidates3250()

                    val selectedPaths3250 =
                        candidatesToMeasure3250
                            .map {
                                it.file.absolutePath
                            }
                            .toSet()

                    retainedShots3250
                        .filter {
                            it.file.absolutePath !in
                                    selectedPaths3250
                        }
                        .forEach {
                            safeDeleteToken(
                                it.file.absolutePath
                            )
                        }

                    Log.d(
                        TAG,
                        "DNP_BURST_DIVERSE_SELECTED3250 " +
                                candidatesToMeasure3250
                                    .joinToString(
                                        separator = " | "
                                    ) {
                                        "idx=" +
                                                it.index3250 +
                                                ",phase=" +
                                                it.lightPhase3250 +
                                                ",t=" +
                                                it.requestElapsedMs3250 +
                                                ",sharp=" +
                                                String.format(
                                                    Locale.US,
                                                    "%.3f",
                                                    it.sharpness
                                                )
                                    }
                    )

                    var bestOut: T? = null
                    var bestShot: Shot3250? = null
                    var bestScore = Double.NEGATIVE_INFINITY

                    for (s in candidatesToMeasure3250) {

                        Log.d(
                            TAG,
                            "DNP_BURST_MEASURE3250 index=" +
                                    s.index3250 +
                                    " phase=" +
                                    s.lightPhase3250 +
                                    " elapsedMs=" +
                                    s.requestElapsedMs3250 +
                                    " sharp=" +
                                    String.format(
                                        Locale.US,
                                        "%.3f",
                                        s.sharpness
                                    )
                        )

                        val out = try { measure(s.uri) } catch (t: Throwable) {
                            Log.w(TAG, "measure failed: ${s.uri}", t)
                            null
                        }
                        if (out != null) {
                            val sc = score(out, s.sharpness)

                            if (sc > bestScore) {
                                // El candidato anterior deja de ser winner:
                                // sus imágenes/temporales derivados se eliminan ya.
                                bestOut?.let { previousBest3250 ->
                                    cleanupTokens(previousBest3250)
                                        .forEach(::safeDeleteToken)
                                }

                                bestScore = sc
                                bestOut = out
                                bestShot = s

                            } else {
                                // Este candidato no será mostrado ni compartido.
                                cleanupTokens(out)
                                    .forEach(::safeDeleteToken)
                            }
                        }
                    }

                    // borrar losers YA (todo menos winner)
                    val winner = bestShot
                    if (winner != null) {
                        for (s in candidatesToMeasure3250) {
                            if (s.file.absolutePath != winner.file.absolutePath) {
                                safeDeleteToken(s.file.absolutePath)
                            }
                        }
                    } else if (!cfg.keepTopKOnFail) {
                        // si nadie midió bien y no querés dataset -> borrar todo
                        for (s in candidatesToMeasure3250) safeDeleteToken(s.file.absolutePath)
                    }

                    // cleanup para exit (winner + tokens del out)
                    val cleanup = ArrayList<String>(8)
                    if (winner != null) cleanup.add(winner.file.absolutePath)
                    if (bestOut != null) cleanup.addAll(cleanupTokens(bestOut))

                    main.post {
                        onDoneMain(
                            Result3250(
                                bestOut = bestOut,
                                bestUri = winner?.uri,
                                cleanupOnExit = cleanup,
                                capturedCount = capturedCount,
                                keptCount = candidatesToMeasure3250.size
                            )
                        )
                    }
                } catch (t: Throwable) {
                    Log.e(TAG, "finalize failed", t)
                    try { for (s in candidatesToMeasure3250) safeDeleteToken(s.file.absolutePath) } catch (_: Throwable) {}
                    main.post {
                        onDoneMain(
                            Result3250(
                                bestOut = null,
                                bestUri = null,
                                cleanupOnExit = emptyList(),
                                capturedCount = capturedCount,
                                keptCount = candidatesToMeasure3250.size
                            )
                        )
                    }
                }
            }
        }

        private fun safeDeleteToken(token: String) {
            try {
                when {
                    token.startsWith("content:") -> ctx.contentResolver.delete(Uri.parse(token), null, null)
                    token.startsWith("file:") -> Uri.parse(token).path?.let { File(it).delete() }
                    else -> File(token).delete()
                }
            } catch (_: Throwable) { }
        }

        // ---------------------------
        // Sharpness (YUV rápido o JPEG con decode chico)
        // ---------------------------
        private fun computeSharpnessScoreFromImageProxy3250(image: ImageProxy): Double {
            return try {
                when (image.format) {
                    ImageFormat.YUV_420_888 -> computeSharpnessFromYPlane3250(image)
                    ImageFormat.JPEG -> computeSharpnessFromJpegProxy3250(image)
                    else -> 0.0
                }
            } catch (_: Throwable) {
                0.0
            }
        }

        private fun computeSharpnessFromYPlane3250(image: ImageProxy): Double {
            if (image.planes.isEmpty()) return 0.0
            val yPlane = image.planes[0]
            val yBuf = yPlane.buffer.duplicate().apply { rewind() }

            val w = image.width
            val h = image.height
            if (w < 8 || h < 8) return 0.0

            val yRowStride = yPlane.rowStride
            val yPixStride = yPlane.pixelStride
            val yBytes = ByteArray(yBuf.remaining())
            yBuf.get(yBytes)

            var n = 0
            var sum = 0.0
            var sumSq = 0.0

            val step = 2 // subsample
            var y = 1
            while (y < h - 1) {
                val row = y * yRowStride
                val rowU = (y - 1) * yRowStride
                val rowD = (y + 1) * yRowStride

                var x = 1
                while (x < w - 1) {
                    val idx = row + x * yPixStride
                    if (idx !in yBytes.indices) return 0.0

                    val c = (yBytes[idx].toInt() and 0xFF)
                    val l = (yBytes[row + (x - 1) * yPixStride].toInt() and 0xFF)
                    val r = (yBytes[row + (x + 1) * yPixStride].toInt() and 0xFF)
                    val u = (yBytes[rowU + x * yPixStride].toInt() and 0xFF)
                    val d = (yBytes[rowD + x * yPixStride].toInt() and 0xFF)

                    val lap = (l + r + u + d) - 4 * c
                    val v = lap.toDouble()
                    sum += v
                    sumSq += v * v
                    n++

                    x += step
                }
                y += step
            }

            return if (n <= 10) 0.0 else {
                val mean = sum / n
                val varLap = (sumSq / n) - (mean * mean)
                varLap.coerceAtLeast(0.0)
            }
        }

        private fun computeSharpnessFromJpegProxy3250(image: ImageProxy): Double {
            if (image.planes.isEmpty()) return 0.0
            val buf = image.planes[0].buffer.duplicate().apply { rewind() }
            val bytes = ByteArray(buf.remaining())
            buf.get(bytes)

            val opt = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inSampleSize = 8 // 4 si querés más fino (más CPU)
            }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opt) ?: return 0.0
            val sc = computeSharpnessFromSmallBitmap3250(bmp)
            try { bmp.recycle() } catch (_: Throwable) {}
            return sc
        }

        private fun computeSharpnessFromSmallBitmap3250(bmp: Bitmap): Double {
            val w = bmp.width
            val h = bmp.height
            if (w < 8 || h < 8) return 0.0

            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, 0, 0, w, h)

            fun luma(c: Int): Int {
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                return (77 * r + 150 * g + 29 * b) shr 8
            }

            var n = 0
            var sum = 0.0
            var sumSq = 0.0
            val step = 2

            var y = 1
            while (y < h - 1) {
                var x = 1
                while (x < w - 1) {
                    val c = luma(px[y * w + x])
                    val l = luma(px[y * w + (x - 1)])
                    val r = luma(px[y * w + (x + 1)])
                    val u = luma(px[(y - 1) * w + x])
                    val d = luma(px[(y + 1) * w + x])

                    val lap = (l + r + u + d) - 4 * c
                    val v = lap.toDouble()
                    sum += v
                    sumSq += v * v
                    n++

                    x += step
                }
                y += step
            }

            if (n <= 10) return 0.0
            val mean = sum / n
            return ((sumSq / n) - mean * mean).coerceAtLeast(0.0)
        }

        // ---------------------------
        // ImageProxy -> Bitmap ARGB_8888 (robusto: U/V stride separado)
        // ---------------------------
        private fun imageProxyToBitmapArgb88883250(image: ImageProxy): Bitmap? {
            val w = image.width
            val h = image.height
            val fmt = image.format
            val planes = image.planes

            if (fmt == ImageFormat.JPEG && planes.isNotEmpty()) {
                val buffer = planes[0].buffer.duplicate().apply { rewind() }
                val bytes = ByteArray(buffer.remaining())
                buffer.get(bytes)
                val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
                return if (decoded.config == Bitmap.Config.ARGB_8888) decoded
                else decoded.copy(Bitmap.Config.ARGB_8888, false)
            }

            if (fmt != ImageFormat.YUV_420_888 || planes.size < 3) {
                Log.w(TAG, "Unsupported ImageProxy for decode: fmt=$fmt planes=${planes.size}")
                return null
            }

            val yPlane = planes[0]
            val uPlane = planes[1]
            val vPlane = planes[2]

            val yBuf = yPlane.buffer.duplicate().apply { rewind() }
            val uBuf = uPlane.buffer.duplicate().apply { rewind() }
            val vBuf = vPlane.buffer.duplicate().apply { rewind() }

            val yBytes = ByteArray(yBuf.remaining()); yBuf.get(yBytes)
            val uBytes = ByteArray(uBuf.remaining()); uBuf.get(uBytes)
            val vBytes = ByteArray(vBuf.remaining()); vBuf.get(vBytes)

            val yRowStride = yPlane.rowStride
            val yPixStride = yPlane.pixelStride

            // ✅ clave: stride separado para U y V
            val uRowStride = uPlane.rowStride
            val vRowStride = vPlane.rowStride
            val uPixStride = uPlane.pixelStride
            val vPixStride = vPlane.pixelStride

            val out = IntArray(w * h)
            var yp = 0

            for (yy in 0 until h) {
                val yRow = yy * yRowStride
                val uRow = (yy / 2) * uRowStride
                val vRow = (yy / 2) * vRowStride

                for (xx in 0 until w) {
                    val yIdx = yRow + xx * yPixStride
                    val uIdx = uRow + (xx / 2) * uPixStride
                    val vIdx = vRow + (xx / 2) * vPixStride

                    if (yIdx !in yBytes.indices || uIdx !in uBytes.indices || vIdx !in vBytes.indices) {
                        Log.w(
                            TAG,
                            "YUV index OOB (y=$yIdx u=$uIdx v=$vIdx) sizes y=${yBytes.size} u=${uBytes.size} v=${vBytes.size} " +
                                    "strides y(r=$yRowStride p=$yPixStride) u(r=$uRowStride p=$uPixStride) v(r=$vRowStride p=$vPixStride)"
                        )
                        return null
                    }

                    val Y = (yBytes[yIdx].toInt() and 0xFF)
                    val U = (uBytes[uIdx].toInt() and 0xFF)
                    val V = (vBytes[vIdx].toInt() and 0xFF)

                    // YUV -> RGB (BT.601)
                    val c = Y - 16
                    val d = U - 128
                    val e = V - 128

                    var r = (298 * c + 409 * e + 128) shr 8
                    var g = (298 * c - 100 * d - 208 * e + 128) shr 8
                    var b = (298 * c + 516 * d + 128) shr 8

                    if (r < 0) r = 0 else if (r > 255) r = 255
                    if (g < 0) g = 0 else if (g > 255) g = 255
                    if (b < 0) b = 0 else if (b > 255) b = 255

                    out[yp++] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
            }

            return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
        }

        private fun rotateBitmapIfNeeded3250(bmp: Bitmap, rotationDeg: Int): Bitmap {
            val deg = ((rotationDeg % 360) + 360) % 360
            if (deg == 0) return bmp
            val m = Matrix().apply { postRotate(deg.toFloat()) }
            return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }

        private fun savePng3250(file: File, bmp: Bitmap) {
            FileOutputStream(file).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out) // PNG: lossless
            }
            Log.d(TAG, "saved PNG: ${file.absolutePath}  (${bmp.width}x${bmp.height})")
        }
    }
}
