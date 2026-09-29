package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.core.content.FileProvider
import java.io.File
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
        var sharpness3250: Double = Double.NaN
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
            onCandidatesProcessed3250 = onCandidatesProcessed3250,
            onDoneMain3250 = onDoneMain
        )
            .start3250()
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
        private val onCandidatesProcessed3250: ((
            sessionId3250: String,
            winnerRunTag3250: String?
        ) -> Unit)?,
        private val onDoneMain3250: (Result3250<T>) -> Unit
    ) {

        private val main3250 =
            Handler(
                Looper.getMainLooper()
            )

        private val burstStartUptimeMs3250 =
            SystemClock.uptimeMillis()

        private val deadlineUptimeMs3250 =
            burstStartUptimeMs3250 +
                    cfg3250.durationMs

        private var capturedCount3250 =
            0

        private var issuedCount3250 =
            0

        private var finalized3250 =
            false

        /*
         * Arquitectura:
         *
         * CAPTURA:
         *   CameraX -> JPG temporal directo.
         *
         * DESPUÉS DEL BURST:
         *   decode chico -> sharpness -> 5 candidatas -> pipeline.
         *
         * No hay ImageProxy -> Bitmap -> PNG durante adquisición.
         */
        private val capturedShots3250 =
            ArrayList<Shot3250>(
                max(
                    1,
                    cfg3250.maxShots
                )
            )

        /*
         * Cada Runner usa SU propia carpeta temporal.
         *
         * Motivo: una nueva captura no debe borrar los JPG de un burst
         * anterior que todavía esté siendo procesado en background.
         */
        private val burstSessionId3250 =
            SimpleDateFormat(
                "yyyyMMdd_HHmmss_SSS",
                Locale.US
            )
                .format(
                    Date()
                ) +
                    "_" +
                    SystemClock.uptimeMillis()

        private val burstSessionDir3250 =
            File(
                File(
                    ctx3250.cacheDir,
                    "dnp_burst_3250"
                )
                    .apply {
                        mkdirs()
                    },
                "burst_" +
                        burstSessionId3250
            )
                .apply {
                    mkdirs()
                }

        fun start3250() {

            Log.d(
                TAG,
                "DNP_BURST_SESSION3250 " +
                        "id=" +
                        burstSessionId3250 +
                        " dir=" +
                        burstSessionDir3250.absolutePath
            )

            captureNext3250()
        }

        private fun buildTempFileJpeg3250(
            index3250: Int,
            lightPhase3250: LightPhase3250
        ): File {

            val stamp3250 =
                SimpleDateFormat(
                    "yyyyMMdd_HHmmss_SSS",
                    Locale.US
                )
                    .format(
                        Date()
                    )

            return File(
                burstSessionDir3250,
                "face_" +
                        orderId3250 +
                        "_BURST_" +
                        burstSessionId3250 +
                        "_" +
                        stamp3250 +
                        "_" +
                        index3250 +
                        "_" +
                        lightPhase3250.name +
                        ".jpg"
            )
        }

        private fun uriForFile3250(
            file3250: File
        ): Uri =
            FileProvider.getUriForFile(
                ctx3250,
                authority3250,
                file3250
            )

        private fun captureNext3250() {

            if (
                finalized3250
            ) {
                return
            }

            val nowUptimeMs3250 =
                SystemClock.uptimeMillis()

            if (
                nowUptimeMs3250 >=
                deadlineUptimeMs3250 ||
                issuedCount3250 >=
                cfg3250.maxShots
            ) {

                finalizeAndMeasure3250()
                return
            }

            val requestIndex3250 =
                issuedCount3250++

            val requestLightPhase3250 =
                runCatching {
                    lightPhaseProvider3250()
                }
                    .getOrDefault(
                        LightPhase3250.UNKNOWN
                    )

            val requestElapsedMs3250 =
                nowUptimeMs3250 -
                        burstStartUptimeMs3250

            val file3250 =
                buildTempFileJpeg3250(
                    index3250 =
                        requestIndex3250,
                    lightPhase3250 =
                        requestLightPhase3250
                )

            val output3250 =
                ImageCapture.OutputFileOptions
                    .Builder(
                        file3250
                    )
                    .build()

            Log.d(
                TAG,
                "DNP_BURST_REQUEST3250 " +
                        "index=" +
                        requestIndex3250 +
                        " elapsedMs=" +
                        requestElapsedMs3250 +
                        " phase=" +
                        requestLightPhase3250 +
                        " mode=DIRECT_TEMP_JPEG"
            )

            imageCapture3250.takePicture(
                output3250,
                bgExecutor3250,

                object :
                    ImageCapture.OnImageSavedCallback {

                    override fun onError(
                        exc3250: ImageCaptureException
                    ) {

                        runCatching {
                            file3250.delete()
                        }

                        Log.w(
                            TAG,
                            "DNP_BURST_CAPTURE_ERROR3250 " +
                                    "index=" +
                                    requestIndex3250 +
                                    " phase=" +
                                    requestLightPhase3250 +
                                    " reason=" +
                                    exc3250.message,
                            exc3250
                        )

                        scheduleNext3250()
                    }

                    override fun onImageSaved(
                        outputFileResults3250:
                        ImageCapture.OutputFileResults
                    ) {

                        capturedCount3250++

                        val shot3250 =
                            Shot3250(
                                index3250 =
                                    requestIndex3250,
                                file3250 =
                                    file3250,
                                uri3250 =
                                    uriForFile3250(
                                        file3250
                                    ),
                                lightPhase3250 =
                                    requestLightPhase3250,
                                requestElapsedMs3250 =
                                    requestElapsedMs3250
                            )

                        capturedShots3250 +=
                            shot3250

                        Log.d(
                            TAG,
                            "DNP_BURST_CAPTURED3250 " +
                                    "index=" +
                                    shot3250.index3250 +
                                    " elapsedMs=" +
                                    shot3250.requestElapsedMs3250 +
                                    " phase=" +
                                    shot3250.lightPhase3250 +
                                    " captured=" +
                                    capturedCount3250 +
                                    " fileBytes=" +
                                    file3250.length() +
                                    " mode=DIRECT_TEMP_JPEG"
                        )

                        scheduleNext3250()
                    }
                }
            )
        }

        private fun scheduleNext3250() {

            main3250.postDelayed(
                {
                    captureNext3250()
                },
                cfg3250.delayMs
            )
        }

        private fun analyzeSharpnessAfterCapture3250() {

            capturedShots3250
                .forEach { shot3250 ->

                    shot3250.sharpness3250 =
                        computeSharpnessFromJpegFile3250(
                            shot3250.file3250
                        )

                    Log.d(
                        TAG,
                        "DNP_BURST_ANALYZE3250 " +
                                "index=" +
                                shot3250.index3250 +
                                " phase=" +
                                shot3250.lightPhase3250 +
                                " elapsedMs=" +
                                shot3250.requestElapsedMs3250 +
                                " sharp=" +
                                String.format(
                                    Locale.US,
                                    "%.3f",
                                    shot3250.sharpness3250
                                )
                    )
                }
        }

        private fun selectDiverseCandidates3250():
            List<Shot3250> {

            val targetK3250 =
                max(
                    1,
                    cfg3250.topK
                )

            val perPhaseK3250 =
                cfg3250
                    .perLightPhaseK3250
                    .coerceAtLeast(
                        1
                    )

            val selected3250 =
                ArrayList<Shot3250>(
                    targetK3250
                )

            fun takePhase3250(
                phase3250: LightPhase3250
            ) {

                capturedShots3250
                    .asSequence()
                    .filter {
                        it.lightPhase3250 ==
                                phase3250
                    }
                    .sortedByDescending {
                        it.sharpness3250
                    }
                    .take(
                        perPhaseK3250
                    )
                    .forEach {

                        if (
                            selected3250.size <
                            targetK3250
                        ) {
                            selected3250 +=
                                it
                        }
                    }
            }

            takePhase3250(
                LightPhase3250.TORCH_ON
            )

            takePhase3250(
                LightPhase3250.TORCH_OFF
            )

            capturedShots3250
                .asSequence()
                .filter {
                    it !in
                            selected3250
                }
                .sortedByDescending {
                    it.sharpness3250
                }
                .forEach {

                    if (
                        selected3250.size <
                        targetK3250
                    ) {
                        selected3250 +=
                            it
                    }
                }

            return selected3250
        }

        private fun runTagFromShot3250(
            shot3250: Shot3250
        ): String? {

            val match3250 =
                Regex(
                    "_(\\d{8}_\\d{6}_\\d{3})_" +
                            "(\\d+)_" +
                            "(TORCH_ON|TORCH_OFF|UNKNOWN)\\.jpe?g$",
                    RegexOption.IGNORE_CASE
                )
                    .find(
                        shot3250.file3250.name
                    )
                    ?: return null

            return match3250.groupValues[1] +
                    "_" +
                    match3250.groupValues[2] +
                    "_" +
                    match3250.groupValues[3]
        }

        private fun finalizeAndMeasure3250() {

            if (
                finalized3250
            ) {
                return
            }

            finalized3250 =
                true

            bgExecutor3250.execute {

                var candidatesToMeasure3250:
                    List<Shot3250> =
                    emptyList()

                try {

                    if (
                        capturedShots3250.isEmpty()
                    ) {

                        main3250.post {

                            onDoneMain3250(
                                Result3250(
                                    bestOut =
                                        null,
                                    bestUri =
                                        null,
                                    cleanupOnExit =
                                        emptyList(),
                                    capturedCount =
                                        capturedCount3250,
                                    keptCount =
                                        0
                                )
                            )
                        }

                        return@execute
                    }

                    /*
                     * RECIÉN ACÁ empieza procesamiento.
                     * Toda la adquisición ya terminó.
                     */
                    analyzeSharpnessAfterCapture3250()

                    candidatesToMeasure3250 =
                        selectDiverseCandidates3250()

                    val selectedPaths3250 =
                        candidatesToMeasure3250
                            .map {
                                it.file3250.absolutePath
                            }
                            .toSet()

                    capturedShots3250
                        .filter {
                            it.file3250.absolutePath !in
                                    selectedPaths3250
                        }
                        .forEach {

                            safeDeleteToken3250(
                                it.file3250.absolutePath
                            )
                        }

                    Log.d(
                        TAG,
                        "DNP_BURST_DIVERSE_SELECTED3250 " +
                                candidatesToMeasure3250
                                    .joinToString(
                                        separator =
                                            " | "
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
                                                    it.sharpness3250
                                                )
                                    }
                    )

                    var bestOut3250:
                        T? =
                        null

                    var bestShot3250:
                        Shot3250? =
                        null

                    var bestScore3250 =
                        Double.NEGATIVE_INFINITY

                    for (
                        shot3250 in
                        candidatesToMeasure3250
                    ) {

                        Log.d(
                            TAG,
                            "DNP_BURST_MEASURE3250 " +
                                    "index=" +
                                    shot3250.index3250 +
                                    " phase=" +
                                    shot3250.lightPhase3250 +
                                    " elapsedMs=" +
                                    shot3250.requestElapsedMs3250 +
                                    " sharp=" +
                                    String.format(
                                        Locale.US,
                                        "%.3f",
                                        shot3250.sharpness3250
                                    )
                        )

                        val out3250 =
                            try {

                                measure3250(
                                    shot3250.uri3250
                                )

                            } catch (t3250: Throwable) {

                                Log.w(
                                    TAG,
                                    "measure failed: " +
                                            shot3250.uri3250,
                                    t3250
                                )

                                null
                            }

                        if (
                            out3250 != null
                        ) {

                            val score3250 =
                                score3250(
                                    out3250,
                                    shot3250.sharpness3250
                                )

                            if (
                                score3250 >
                                bestScore3250
                            ) {

                                bestOut3250
                                    ?.let {
                                        previousBest3250 ->

                                        cleanupTokens3250(
                                            previousBest3250
                                        )
                                            .forEach(
                                                ::safeDeleteToken3250
                                            )
                                    }

                                bestScore3250 =
                                    score3250

                                bestOut3250 =
                                    out3250

                                bestShot3250 =
                                    shot3250

                            } else {

                                cleanupTokens3250(
                                    out3250
                                )
                                    .forEach(
                                        ::safeDeleteToken3250
                                    )
                            }
                        }
                    }

                    val winnerRunTag3250 =
                        bestShot3250
                            ?.let(
                                ::runTagFromShot3250
                            )

                    Log.d(
                        TAG,
                        "DNP_BURST_WINNER_FOR_COMPLETION3250 " +
                                "session=" +
                                burstSessionId3250 +
                                " run=" +
                                (winnerRunTag3250 ?: "null")
                    )

                    runCatching {
                        onCandidatesProcessed3250
                            ?.invoke(
                                burstSessionId3250,
                                winnerRunTag3250
                            )
                    }
                        .onFailure { t3250 ->
                            Log.w(
                                TAG,
                                "DNP_BURST_POST_PROCESS3250 " +
                                        "session=" +
                                        burstSessionId3250 +
                                        " reason=" +
                                        t3250.message,
                                t3250
                            )
                        }

                    val winner3250 =
                        bestShot3250

                    if (
                        winner3250 != null
                    ) {

                        candidatesToMeasure3250
                            .filter {
                                it.file3250.absolutePath !=
                                        winner3250.file3250.absolutePath
                            }
                            .forEach {

                                safeDeleteToken3250(
                                    it.file3250.absolutePath
                                )
                            }

                    } else if (
                        !cfg3250.keepTopKOnFail
                    ) {

                        candidatesToMeasure3250
                            .forEach {

                                safeDeleteToken3250(
                                    it.file3250.absolutePath
                                )
                            }
                    }

                    val cleanup3250 =
                        ArrayList<String>(
                            8
                        )

                    if (
                        winner3250 != null
                    ) {

                        /*
                         * El winner se conserva temporalmente para Results.
                         * ResultsActivity lo elimina en onDestroy.
                         */
                        cleanup3250 +=
                            winner3250
                                .file3250
                                .absolutePath
                    }

                    if (
                        bestOut3250 != null
                    ) {

                        cleanup3250 +=
                            cleanupTokens3250(
                                bestOut3250
                            )
                    }

                    /*
                     * Va último: cuando ResultsActivity elimine el winner y
                     * los derivados, la carpeta ya queda vacía y se borra.
                     */
                    cleanup3250 +=
                        burstSessionDir3250.absolutePath

                    main3250.post {

                        onDoneMain3250(
                            Result3250(
                                bestOut =
                                    bestOut3250,
                                bestUri =
                                    winner3250
                                        ?.uri3250,
                                cleanupOnExit =
                                    cleanup3250,
                                capturedCount =
                                    capturedCount3250,
                                keptCount =
                                    candidatesToMeasure3250.size
                            )
                        )
                    }

                } catch (t3250: Throwable) {

                    Log.e(
                        TAG,
                        "finalize failed",
                        t3250
                    )

                    capturedShots3250
                        .forEach {

                            safeDeleteToken3250(
                                it.file3250.absolutePath
                            )
                        }

                    safeDeleteToken3250(
                        burstSessionDir3250.absolutePath
                    )

                    main3250.post {

                        onDoneMain3250(
                            Result3250(
                                bestOut =
                                    null,
                                bestUri =
                                    null,
                                cleanupOnExit =
                                    emptyList(),
                                capturedCount =
                                    capturedCount3250,
                                keptCount =
                                    candidatesToMeasure3250.size
                            )
                        )
                    }
                }
            }
        }

        private fun safeDeleteToken3250(
            token3250: String
        ) {

            try {

                when {

                    token3250.startsWith(
                        "content:"
                    ) ->

                        ctx3250.contentResolver.delete(
                            Uri.parse(
                                token3250
                            ),
                            null,
                            null
                        )

                    token3250.startsWith(
                        "file:"
                    ) ->

                        Uri.parse(
                            token3250
                        )
                            .path
                            ?.let {
                                File(
                                    it
                                ).delete()
                            }

                    else ->

                        File(
                            token3250
                        )
                            .delete()
                }

            } catch (_: Throwable) {
            }
        }

        private fun computeSharpnessFromJpegFile3250(
            file3250: File
        ): Double {

            return try {

                val options3250 =
                    BitmapFactory.Options()
                        .apply {
                            inPreferredConfig =
                                Bitmap.Config.ARGB_8888

                            // Sólo ranking de nitidez.
                            // No toca la imagen que luego usa el pipeline.
                            inSampleSize =
                                8
                        }

                val bmp3250 =
                    BitmapFactory.decodeFile(
                        file3250.absolutePath,
                        options3250
                    )
                        ?: return 0.0

                try {

                    computeSharpnessFromSmallBitmap3250(
                        bmp3250
                    )

                } finally {

                    runCatching {
                        bmp3250.recycle()
                    }
                }

            } catch (_: Throwable) {

                0.0
            }
        }

        private fun computeSharpnessFromSmallBitmap3250(
            bmp3250: Bitmap
        ): Double {

            val w3250 =
                bmp3250.width

            val h3250 =
                bmp3250.height

            if (
                w3250 < 8 ||
                h3250 < 8
            ) {
                return 0.0
            }

            val px3250 =
                IntArray(
                    w3250 *
                            h3250
                )

            bmp3250.getPixels(
                px3250,
                0,
                w3250,
                0,
                0,
                w3250,
                h3250
            )

            fun luma3250(
                color3250: Int
            ): Int {

                val r3250 =
                    color3250 shr 16 and 0xFF

                val g3250 =
                    color3250 shr 8 and 0xFF

                val b3250 =
                    color3250 and 0xFF

                return (
                        77 *
                                r3250 +
                                150 *
                                g3250 +
                                29 *
                                b3250
                        ) shr 8
            }

            var n3250 =
                0

            var sum3250 =
                0.0

            var sumSq3250 =
                0.0

            val step3250 =
                2

            var y3250 =
                1

            while (
                y3250 <
                h3250 - 1
            ) {

                var x3250 =
                    1

                while (
                    x3250 <
                    w3250 - 1
                ) {

                    val center3250 =
                        luma3250(
                            px3250[
                                y3250 *
                                        w3250 +
                                        x3250
                            ]
                        )

                    val left3250 =
                        luma3250(
                            px3250[
                                y3250 *
                                        w3250 +
                                        x3250 -
                                        1
                            ]
                        )

                    val right3250 =
                        luma3250(
                            px3250[
                                y3250 *
                                        w3250 +
                                        x3250 +
                                        1
                            ]
                        )

                    val up3250 =
                        luma3250(
                            px3250[
                                (y3250 - 1) *
                                        w3250 +
                                        x3250
                            ]
                        )

                    val down3250 =
                        luma3250(
                            px3250[
                                (y3250 + 1) *
                                        w3250 +
                                        x3250
                            ]
                        )

                    val lap3250 =
                        (
                                left3250 +
                                        right3250 +
                                        up3250 +
                                        down3250
                                ) -
                                4 *
                                center3250

                    val value3250 =
                        lap3250.toDouble()

                    sum3250 +=
                        value3250

                    sumSq3250 +=
                        value3250 *
                                value3250

                    n3250++

                    x3250 +=
                        step3250
                }

                y3250 +=
                    step3250
            }

            if (
                n3250 <=
                10
            ) {
                return 0.0
            }

            val mean3250 =
                sum3250 /
                        n3250

            return (
                    sumSq3250 /
                            n3250 -
                            mean3250 *
                            mean3250
                    )
                .coerceAtLeast(
                    0.0
                )
        }
    }
}
