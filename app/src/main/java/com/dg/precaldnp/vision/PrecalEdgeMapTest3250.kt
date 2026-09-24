package com.dg.precaldnp.vision

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.core.graphics.createBitmap
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import java.io.OutputStream

/**
 * Experimento aislado:
 *
 * captura Precal -> gray U8 -> EdgeMapBuilder3250 -> edgesU8
 *
 * NO usa:
 * - landmarks
 * - máscaras faciales
 * - veto anatómico
 * - ROI OD/OI
 * - radial
 * - scanner
 * - FIL prior
 *
 * NO modifica ninguna decisión del pipeline DNP.
 *
 * Sólo genera:
 * - PRECAL_TEST_GRAY_*.png
 * - PRECAL_TEST_EDGEMAP_*.png
 */
object PrecalEdgeMapTest3250 {

    private const val TAG = "PrecalEdgeMapTest3250"

    data class Result3250(
        val ok3250: Boolean,
        val reason3250: String,
        val grayUri3250: Uri?,
        val edgeUri3250: Uri?,
        val width3250: Int,
        val height3250: Int,
        val edgeNnz3250: Int,
        val edgeDensity3250: Float,
        val edgeThreshold3250: Float
    )

    /**
     * Entrada cómoda si la captura de Precal ya está como Uri
     * (Galería / MediaStore / selector de imagen).
     */
    fun runFromUri3250(
        context3250: Context,
        imageUri3250: Uri
    ): Result3250 {

        val bitmap3250 =
            try {
                context3250.contentResolver
                    .openInputStream(imageUri3250)
                    ?.use { input3250 ->
                        BitmapFactory.decodeStream(input3250)
                    }
            } catch (t3250: Throwable) {
                Log.e(TAG, "PRECAL_EDGE_TEST3250 decode Uri failed", t3250)
                null
            }

        if (bitmap3250 == null) {
            return failure3250("bitmap_decode_failed")
        }

        return try {
            runFromBitmap3250(
                context3250 = context3250,
                precalBitmap3250 = bitmap3250
            )
        } finally {
            try {
                bitmap3250.recycle()
            } catch (_: Throwable) {
            }
        }
    }

    /**
     * Entrada directa si ya tenés la captura de Precal como Bitmap.
     */
    fun runFromBitmap3250(
        context3250: Context,
        precalBitmap3250: Bitmap
    ): Result3250 {

        if (
            precalBitmap3250.width <= 0 ||
            precalBitmap3250.height <= 0
        ) {
            return failure3250("invalid_bitmap")
        }

        val width3250 = precalBitmap3250.width
        val height3250 = precalBitmap3250.height

        val grayU83250 =
            try {
                bitmapToGrayU83250(
                    bitmap3250 = precalBitmap3250
                )
            } catch (t3250: Throwable) {
                Log.e(TAG, "PRECAL_EDGE_TEST3250 gray failed", t3250)
                return failure3250("gray_failed")
            }

        if (grayU83250.size != width3250 * height3250) {
            return failure3250("gray_size_mismatch")
        }

        /*
         * ÉSTA ES LA PRUEBA.
         *
         * Usamos solamente la ruta gray del EdgeMap.
         *
         * Sin:
         * - maskFull
         * - region mask
         * - presegmentación Bitmap
         * - máscaras faciales
         */
        val edgePack3250 =
            try {

                EdgeMapBuilder3250
                    .buildRoiEdgePackFromBitmap3250(
                        stillBmp = precalBitmap3250,

                        roiRectGlobal3250 =
                            android.graphics.Rect(
                                0,
                                0,
                                width3250,
                                height3250
                            ),

                        debugTag3250 = "PRECAL_TEST",

                        // CLAVE DEL EXPERIMENTO:
                        // sin máscaras faciales ni veto anatómico.
                        vetoMaskRoiU83250 = null
                    )

            } catch (t3250: Throwable) {

                Log.e(
                    TAG,
                    "PRECAL_EDGE_TEST3250 EdgeMap failed",
                    t3250
                )

                return failure3250(
                    "edgemap_failed"
                )
            }

        val edgeU83250 =
            edgePack3250.detectorInputU83250
        saveU8Png3250(
            context3250 = context3250,
            dataU83250 = edgeU83250,
            width3250 = width3250,
            height3250 = height3250,
            displayName3250 = "PRECAL_TEST_EDGEMAP.png"
        )

        if (edgeU83250.size != width3250 * height3250) {
            return failure3250("edge_size_mismatch")
        }

        val timestamp3250 = System.currentTimeMillis()

        val grayUri3250 =
            saveU8Png3250(
                context3250 = context3250,
                dataU83250 = grayU83250,
                width3250 = width3250,
                height3250 = height3250,
                displayName3250 =
                    "PRECAL_TEST_GRAY_${timestamp3250}.png"
            )

        val edgeUri3250 =
            saveU8Png3250(
                context3250 = context3250,
                dataU83250 = edgeU83250,
                width3250 = width3250,
                height3250 = height3250,
                displayName3250 =
                    "PRECAL_TEST_EDGEMAP_${timestamp3250}.png"
            )

        Log.d(
            TAG,
            "PRECAL_EDGE_TEST3250 " +
                    "ok=1 " +
                    "size=${width3250}x${height3250} " +
                    "thr=${edgePack3250.thrScore3250} " +
                    "pctl=${edgePack3250.pctlScore3250} " +
                    "rawNZ=${edgePack3250.nonZeroRaw3250} " +
                    "postNZ=${edgePack3250.nonZeroPost3250} " +
                    "grayUri=$grayUri3250 " +
                    "edgeUri=$edgeUri3250"
        )


        return Result3250(
            ok3250 = true,
            reason3250 = "ok",
            grayUri3250 = grayUri3250,
            edgeUri3250 = edgeUri3250,
            width3250 = width3250,
            height3250 = height3250,
            edgeNnz3250 =
                edgePack3250.nonZeroPost3250,

            edgeDensity3250 =
                edgePack3250.nonZeroPost3250.toFloat() /
                        (width3250 * height3250)
                            .toFloat()
                            .coerceAtLeast(1f),

            edgeThreshold3250 =
                edgePack3250.thrScore3250.toFloat()
        )
    }

    /**
     * Bitmap -> gray CV_8UC1 -> ByteArray U8.
     *
     * Utils.bitmapToMat normalmente entrega RGBA.
     */
    private fun bitmapToGrayU83250(
        bitmap3250: Bitmap
    ): ByteArray {

        val rgba3250 = Mat()
        val gray3250 = Mat()

        try {
            Utils.bitmapToMat(
                bitmap3250,
                rgba3250
            )

            when (rgba3250.channels()) {
                4 -> {
                    Imgproc.cvtColor(
                        rgba3250,
                        gray3250,
                        Imgproc.COLOR_RGBA2GRAY
                    )
                }

                3 -> {
                    Imgproc.cvtColor(
                        rgba3250,
                        gray3250,
                        Imgproc.COLOR_RGB2GRAY
                    )
                }

                1 -> {
                    rgba3250.copyTo(gray3250)
                }

                else -> {
                    error(
                        "Unsupported bitmap Mat channels=${rgba3250.channels()}"
                    )
                }
            }

            val out3250 =
                ByteArray(
                    gray3250.cols() *
                            gray3250.rows()
                )

            gray3250.get(
                0,
                0,
                out3250
            )

            return out3250

        } finally {
            rgba3250.release()
            gray3250.release()
        }
    }

    /**
     * Guarda U8 como PNG visible en Galería.
     *
     * Gray:
     *   0   = negro
     *   255 = blanco
     *
     * EdgeMap:
     *   negro = sin borde
     *   blanco = borde detectado
     */
    private fun saveU8Png3250(
        context3250: Context,
        dataU83250: ByteArray,
        width3250: Int,
        height3250: Int,
        displayName3250: String
    ): Uri? {

        if (
            width3250 <= 0 ||
            height3250 <= 0 ||
            dataU83250.size != width3250 * height3250
        ) {
            return null
        }

        val bitmap3250 =
            createBitmap(width3250, height3250)

        val pixels3250 =
            IntArray(
                width3250 * height3250
            )

        for (i3250 in dataU83250.indices) {
            val v3250 =
                dataU83250[i3250]
                    .toInt() and 0xFF

            pixels3250[i3250] =
                (0xFF shl 24) or
                        (v3250 shl 16) or
                        (v3250 shl 8) or
                        v3250
        }

        bitmap3250.setPixels(
            pixels3250,
            0,
            width3250,
            0,
            0,
            width3250,
            height3250
        )

        val resolver3250 =
            context3250.contentResolver

        val values3250 =
            ContentValues().apply {

                put(
                    MediaStore.Images.Media.DISPLAY_NAME,
                    displayName3250
                )

                put(
                    MediaStore.Images.Media.MIME_TYPE,
                    "image/png"
                )

                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "Pictures/DNPxIA/debug3250"
                )

                put(
                    MediaStore.Images.Media.IS_PENDING,
                    1
                )
            }

        val uri3250 =
            try {
                resolver3250.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    values3250
                )
            } catch (t3250: Throwable) {
                Log.e(
                    TAG,
                    "PRECAL_EDGE_TEST3250 MediaStore insert failed " +
                            "name=$displayName3250",
                    t3250
                )
                null
            }

        if (uri3250 == null) {
            try {
                bitmap3250.recycle()
            } catch (_: Throwable) {
            }

            return null
        }

        var output3250: OutputStream? = null

        return try {

            output3250 =
                resolver3250.openOutputStream(
                    uri3250
                )

            if (output3250 == null) {
                throw IllegalStateException(
                    "openOutputStream returned null"
                )
            }

            val compressed3250 =
                bitmap3250.compress(
                    Bitmap.CompressFormat.PNG,
                    100,
                    output3250
                )

            if (!compressed3250) {
                throw IllegalStateException(
                    "PNG compress failed"
                )
            }

            val finish3250 =
                ContentValues().apply {
                    put(
                        MediaStore.Images.Media.IS_PENDING,
                        0
                    )
                }

            resolver3250.update(
                uri3250,
                finish3250,
                null,
                null
            )

            uri3250

        } catch (t3250: Throwable) {

            Log.e(
                TAG,
                "PRECAL_EDGE_TEST3250 save failed " +
                        "name=$displayName3250",
                t3250
            )

            try {
                resolver3250.delete(
                    uri3250,
                    null,
                    null
                )
            } catch (_: Throwable) {
            }

            null

        } finally {

            try {
                output3250?.close()
            } catch (_: Throwable) {
            }

            try {
                bitmap3250.recycle()
            } catch (_: Throwable) {
            }
        }
    }

    private fun failure3250(
        reason3250: String
    ): Result3250 {

        Log.w(
            TAG,
            "PRECAL_EDGE_TEST3250 ok=0 reason=$reason3250"
        )

        return Result3250(
            ok3250 = false,
            reason3250 = reason3250,
            grayUri3250 = null,
            edgeUri3250 = null,
            width3250 = 0,
            height3250 = 0,
            edgeNnz3250 = 0,
            edgeDensity3250 = 0f,
            edgeThreshold3250 = 0f
        )
    }
}
