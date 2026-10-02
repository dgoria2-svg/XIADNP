from pathlib import Path
import re

BURST = Path('app/src/main/java/com/dg/precaldnp/ui/DnpBurstMeasureOrchestrator3250.kt')
PIPE = Path('app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt')


def replace_once(text: str, old: str, new: str, label: str) -> str:
    count = text.count(old)
    if count != 1:
        raise RuntimeError(f'{label}: expected exactly 1 match, got {count}')
    return text.replace(old, new, 1)


def regex_once(text: str, pattern: str, replacement: str, label: str) -> str:
    out, count = re.subn(pattern, replacement, text, count=1, flags=re.S)
    if count != 1:
        raise RuntimeError(f'{label}: expected exactly 1 regex match, got {count}')
    return out


# -----------------------------------------------------------------------------
# 1) BURST: volver al camino estable ImageProxy -> Bitmap full-res -> PNG lossless
#    pero conservar la arquitectura actual: torch completo + una sola ganadora +
#    una sola corrida del pipeline.
# -----------------------------------------------------------------------------
burst = BURST.read_text(encoding='utf-8')

burst = replace_once(
    burst,
    'import android.graphics.BitmapFactory\n',
    'import android.graphics.BitmapFactory\nimport android.graphics.ImageFormat\nimport android.graphics.Matrix\n',
    'burst image imports',
)
burst = replace_once(
    burst,
    'import androidx.camera.core.ImageCaptureException\n',
    'import androidx.camera.core.ImageCaptureException\nimport androidx.camera.core.ImageProxy\n',
    'burst ImageProxy import',
)
burst = replace_once(
    burst,
    'import java.io.File\n',
    'import java.io.File\nimport java.io.FileOutputStream\n',
    'burst FileOutputStream import',
)

burst = replace_once(
    burst,
    'private fun buildTempFileJpeg3250(',
    'private fun buildTempFilePng3250(',
    'temp file function rename',
)
burst = replace_once(
    burst,
    '${lightPhase3250.name}.jpg"',
    '${lightPhase3250.name}.png"',
    'temp file extension',
)

new_capture = r'''        private fun captureNext3250() {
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
                                        "sharp=${String.format(Locale.US, \"%.3f\", sharpness3250)} " +
                                        "keep=$keep3250 mode=IMAGE_PROXY_PNG_LOSSLESS"
                            )

                            if (keep3250) {
                                val bmp3250 =
                                    imageProxyToBitmapArgb88883250(image3250)

                                if (bmp3250 == null) {
                                    Log.w(
                                        TAG,
                                        "DNP_BURST_PNG_SKIP3250 index=$requestIndex3250 " +
                                                "reason=imageproxy_decode_failed " +
                                                "format=${image3250.format} planes=${image3250.planes.size}"
                                    )
                                    return
                                }

                                val rotationDeg3250 = image3250.imageInfo.rotationDegrees
                                val bmpRot3250 =
                                    rotateBitmapIfNeeded3250(
                                        bmp3250,
                                        rotationDeg3250
                                    )

                                val outW3250 = bmpRot3250.width
                                val outH3250 = bmpRot3250.height
                                val file3250 =
                                    buildTempFilePng3250(
                                        requestIndex3250,
                                        requestLightPhase3250
                                    )

                                savePng3250(file3250, bmpRot3250)

                                if (bmpRot3250 !== bmp3250) {
                                    runCatching { bmpRot3250.recycle() }
                                }
                                runCatching { bmp3250.recycle() }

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
                                        sharpness3250 = sharpness3250
                                    )

                                Log.d(
                                    TAG,
                                    "DNP_BURST_PNG_WINNER3250 index=$requestIndex3250 " +
                                            "png=${outW3250}x${outH3250} " +
                                            "fileBytes=${file3250.length()} " +
                                            "sharp=${String.format(Locale.US, \"%.3f\", sharpness3250)}"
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

        private fun scheduleNext3250()'''

burst = regex_once(
    burst,
    r'        private fun captureNext3250\(\) \{.*?        private fun scheduleNext3250\(\)',
    new_capture,
    'replace direct JPEG capture path',
)

# La nitidez ya fue calculada sobre el ImageProxy original. No volver a rankear
# decodificando una copia /8 desde disco.
burst = replace_once(
    burst,
    '                    // La adquisición terminó. Sólo ahora se rankea.\n                    analyzeSharpnessAfterCapture3250()\n                    selectedShot3250 = selectSingleSharpest3250()\n',
    '                    // La adquisición terminó. La nitidez ya quedó medida sobre el ImageProxy original.\n                    selectedShot3250 = selectSingleSharpest3250()\n',
    'remove second sharpness ranking pass',
)

burst = replace_once(
    burst,
    '(TORCH_ON|TORCH_OFF|UNKNOWN)\\.jpe?g$",
    '(TORCH_ON|TORCH_OFF|UNKNOWN)\\.(?:png|jpe?g)$",
    'run tag accepts PNG',
)

helpers = r'''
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

'''

burst = replace_once(
    burst,
    '        private fun computeSharpnessFromJpegFile3250(file3250: File): Double {\n',
    helpers + '        private fun computeSharpnessFromJpegFile3250(file3250: File): Double {\n',
    'insert stable ImageProxy helpers',
)

BURST.write_text(burst, encoding='utf-8')


# -----------------------------------------------------------------------------
# 2) ROI: el Global Frame queda como auditoría/contrato de posición, pero deja
#    de recortarse por mitades. EdgeMap vuelve a recibir los ROI independientes
#    del camino estable roiFromMidline4060.
# -----------------------------------------------------------------------------
pipe = PIPE.read_text(encoding='utf-8')

old_measure_roi = r'''// 5\) ROI packs ANTES del edge map\n        val roiFrameReady3250 =\n            roiFrame3250\n                \?: return recoverableMeasureOut3250\(\n                    savedUri = savedUri,\n                    reason3250 = "ROI_FRAME3250 missing"\n                \)\n\n        val roiSrc = traceStage3250\("build_roi_from_frame"\) \{\n            buildRoiAndRimSourceFromFrame3250\(\n                ctx = ctx,\n                stillBmp = stillBmp,\n                iris = iris,\n                pm = pm,\n                roiFrame3250 = roiFrameReady3250,\n                saveRingRoiDebug = saveRingRoiDebug\n            \)\n        \}\n        // 6\) EDGE MAP ROI-LOCAL'''

new_measure_roi = '''// 5) ROI packs ANTES del edge map\n        // El Global Frame sigue calculándose y se conserva como auditoría de posición.\n        // La autoridad de recorte vuelve al ROI per-eye estable: midline + pupila real + FIL esperado.\n        val roiSrc = traceStage3250("build_roi_legacy_geometry") {\n            buildRoiAndRimSource3250(\n                ctx = ctx,\n                stillBmp = stillBmp,\n                iris = iris,\n                boxes = boxes,\n                pm = pm,\n                filHboxMm = filHboxMm,\n                filVboxMm = filVboxMm,\n                saveRingRoiDebug = saveRingRoiDebug\n            )\n        }\n\n        Log.d(\n            TAG,\n            "ROI_AUTHORITY3250 source=LEGACY_MIDLINE_4060 " +\n                    "globalFrameAuditOnly=${roiFrame3250 != null} " +\n                    "od=${roiSrc.roiOdRectF} oi=${roiSrc.roiOiRectF}"\n        )\n        // 6) EDGE MAP ROI-LOCAL'''

pipe = regex_once(
    pipe,
    old_measure_roi,
    new_measure_roi,
    'switch ROI authority away from global-frame half split',
)

pipe = replace_once(
    pipe,
    'widthScale: Float = 1.30f,',
    'widthScale: Float = 1.40f,',
    'restore stable ROI width scale',
)

legacy_roi_block = r'''        val rimSrcBmpToRecycle: Bitmap\? = null\n        val pupilOdForRoiAligned3250 =.*?        val roiOdRectF ='''

legacy_roi_replacement = '''        val rimSrcBmpToRecycle: Bitmap? = null\n\n        // Geometría estable por ojo. No forzar una caja común ni alinear la Y\n        // de ambas pupilas al bridge: cada ojo conserva su pupil.y real.\n        val roiOD0 = roiFromMidline40603250(\n            mid = pm.midline3250,\n            yRefGlobal = bridgeY,\n            pupil = pm.pupilOdForRoi,\n            bmpW = stillBmp.width,\n            bmpH = stillBmp.height,\n            expWpx = expWpx,\n            expHpx = expHpx\n        )\n\n        val roiOI0 = roiFromMidline40603250(\n            mid = pm.midline3250,\n            yRefGlobal = bridgeY,\n            pupil = pm.pupilOiForRoi,\n            bmpW = stillBmp.width,\n            bmpH = stillBmp.height,\n            expWpx = expWpx,\n            expHpx = expHpx\n        )\n\n        Log.d(\n            TAG,\n            "ROI_LEGACY_GEOMETRY3250 " +\n                    "odRaw=$roiOD0 oiRaw=$roiOI0 " +\n                    "pOD=${pm.pupilOdForRoi} pOI=${pm.pupilOiForRoi}"\n        )\n\n        val roiOdRectF ='''

pipe = regex_once(
    pipe,
    legacy_roi_block,
    legacy_roi_replacement,
    'restore independent per-eye ROI sizing',
)

PIPE.write_text(pipe, encoding='utf-8')
print('patched stable ImageProxy/PNG capture and stable per-eye ROI geometry')
