package com.dg.precaldnp.vision

import android.graphics.Bitmap
import android.graphics.Rect
import android.util.Log
import com.dg.precaldnp.model.PrecalMetrics
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfDouble
import org.opencv.imgproc.Imgproc

/** Entrada compatible con la app; toda la detección vive en el trazador cartesiano. */
object LensTracer {

    private const val TAG_3250 = "SED/FIL"

    data class Params(
        val searchRadiusMm3250: Double = 45.0,
        val maxBridgeMm3250: Double = 3.0,
        val refineHalfWidthMm3250: Double = 0.1
    )

    fun trace(
        bitmap: Bitmap,
        pxPerMm: Float,
        cameraId: String,
        zoom: Float,
        refCircle: RefCalibrator75.Ref75? = null,
        params: Params = Params(),
        congruentFirstRadiiPx3250: DoubleArray? = null
    ): PrecalMetrics? {

        if (
            !pxPerMm.isFinite() ||
            pxPerMm <= 0f ||
            bitmap.width < 8 ||
            bitmap.height < 8
        ) {
            return null
        }

        /*
         * EdgeMap único de la imagen rectificada.
         *
         * Desde ahora éste es el origen de evidencia para el barrido
         * del borde exterior. Otsu deja de participar.
         */
        val edgePack3250 =
            EdgeMapBuilder3250.buildRoiEdgePackFromBitmap3250(
                stillBmp = bitmap,
                roiRectGlobal3250 = Rect(
                    0,
                    0,
                    bitmap.width,
                    bitmap.height
                ),
                debugTag3250 = "PRECAL",
                vetoMaskRoiU83250 = null,
                softVetoMaskRoiU83250 = null
            )

        val rgba3250 = Mat()
        Utils.bitmapToMat(bitmap, rgba3250)

        val bgr3250 = Mat()

        when (rgba3250.channels()) {

            4 ->
                Imgproc.cvtColor(
                    rgba3250,
                    bgr3250,
                    Imgproc.COLOR_RGBA2BGR
                )

            3 ->
                rgba3250.copyTo(bgr3250)

            1 ->
                Imgproc.cvtColor(
                    rgba3250,
                    bgr3250,
                    Imgproc.COLOR_GRAY2BGR
                )

            else -> {
                rgba3250.release()
                return null
            }
        }

        rgba3250.release()

        return try {

            traceBgr(
                matBgr = bgr3250,
                pxPerMm = pxPerMm,
                params = params,
                refCircle = refCircle,
                edgePack3250 = edgePack3250,
                congruentFirstRadiiPx3250 =
                    congruentFirstRadiiPx3250
            )?.copy(
                cameraId = cameraId,
                zoom = zoom
            )

        } finally {

            bgr3250.release()
        }
    }

    fun traceBgr(
        matBgr: Mat,
        pxPerMm: Float,
        params: Params = Params(),
        refCircle: RefCalibrator75.Ref75? = null,
        edgePack3250: EdgeMapBuilder3250.RoiEdgePack3250,
        congruentFirstRadiiPx3250: DoubleArray? = null
    ): PrecalMetrics? {

        if (matBgr.empty()) {
            return null
        }

        /*
         * El EdgeMap debe pertenecer exactamente a esta misma imagen.
         */
        if (
            edgePack3250.w3250 != matBgr.cols() ||
            edgePack3250.h3250 != matBgr.rows()
        ) {
            Log.w(
                TAG_3250,
                "edge_map_size_mismatch " +
                        "edge=${edgePack3250.w3250}x${edgePack3250.h3250} " +
                        "bgr=${matBgr.cols()}x${matBgr.rows()}"
            )

            return null
        }

        val pxPerMmUsed3250 =
            refCircle
                ?.pxPerMm
                ?.takeIf {
                    it.isFinite() && it > 0f
                }
                ?: pxPerMm

        if (
            !pxPerMmUsed3250.isFinite() ||
            pxPerMmUsed3250 <= 0f
        ) {
            return null
        }

        val centerX3250 =
            refCircle?.cx?.toDouble()
                ?: (matBgr.cols() * 0.5)

        val centerY3250 =
            refCircle?.cy?.toDouble()
                ?: (matBgr.rows() * 0.5)

        if (
            centerX3250 < 0.0 ||
            centerX3250 >= matBgr.cols().toDouble() ||
            centerY3250 < 0.0 ||
            centerY3250 >= matBgr.rows().toDouble()
        ) {
            return null
        }

        val gray3250 = Mat()

        when (matBgr.channels()) {

            1 ->
                matBgr.copyTo(gray3250)

            3 ->
                Imgproc.cvtColor(
                    matBgr,
                    gray3250,
                    Imgproc.COLOR_BGR2GRAY
                )

            4 ->
                Imgproc.cvtColor(
                    matBgr,
                    gray3250,
                    Imgproc.COLOR_BGRA2GRAY
                )

            else ->
                return null
        }

        val sharpness3250 =
            varianceOfLaplacian3250(
                gray3250
            )

        val result3250 =
            SignedEdgeDrawingTracer3250.trace(
                gray3250 = gray3250,

                edgePack3250 = edgePack3250,

                centerX3250 = centerX3250,
                centerY3250 = centerY3250,

                pxPerMm3250 =
                    pxPerMmUsed3250.toDouble(),

                congruentFirstRadiiPx3250 =
                    congruentFirstRadiiPx3250,

                params3250 =
                    SignedEdgeDrawingTracer3250.Params3250(
                        searchRadiusMm3250 =
                            params.searchRadiusMm3250,

                        maxBridgeMm3250 =
                            params.maxBridgeMm3250,

                        refineHalfWidthMm3250 =
                            params.refineHalfWidthMm3250
                    )
            )

        gray3250.release()

        if (!result3250.ok3250) {

            Log.w(
                TAG_3250,
                "ok=0 " +
                        "reason=${result3250.reason3250} " +
                        "glare=${"%.2f".format(result3250.glareRunMm3250)} " +
                        "ms=${"%.1f".format(result3250.elapsedMs3250)}"
            )

            return PrecalMetrics(
                radiiPx = FloatArray(0),
                radiiMm = FloatArray(0),

                cxPx = centerX3250.toFloat(),
                cyPx = centerY3250.toFloat(),

                bufW = matBgr.cols(),
                bufH = matBgr.rows(),

                pxPerMm = pxPerMmUsed3250,

                cameraId = "back",
                zoom = 1f,

                coverage = 0f,

                sharpness =
                    sharpness3250.toFloat(),

                confidence = 0f,

                valid = false,

                reasonIfInvalid =
                    result3250.reason3250,

                outlineBuf =
                    emptyList()
            )
        }

        val center3250 =
            requireNotNull(
                result3250.centerPx3250
            )

        val radiiPx3250 =
            FloatArray(
                result3250.radiiPx3250.size
            ) {
                result3250.radiiPx3250[it]
                    .toFloat()
            }

        val radiiMm3250 =
            FloatArray(
                radiiPx3250.size
            ) {
                radiiPx3250[it] /
                        pxPerMmUsed3250
            }

        Log.i(
            TAG_3250,
            "ok=1 " +
                    "n=${radiiPx3250.size} " +
                    "h=${"%.2f".format(result3250.hBoxMm3250)} " +
                    "v=${"%.2f".format(result3250.vBoxMm3250)} " +
                    "cov=${"%.3f".format(result3250.coverage3250)} " +
                    "ms=${"%.1f".format(result3250.elapsedMs3250)}"
        )

        return PrecalMetrics(
            radiiPx = radiiPx3250,
            radiiMm = radiiMm3250,

            cxPx = center3250.x3250.toFloat(),
            cyPx = center3250.y3250.toFloat(),

            bufW = matBgr.cols(),
            bufH = matBgr.rows(),

            pxPerMm = pxPerMmUsed3250,

            cameraId = "back",
            zoom = 1f,

            coverage =
                result3250.coverage3250.toFloat(),

            sharpness =
                sharpness3250.toFloat(),

            confidence =
                result3250.confidence3250.toFloat(),

            valid = true,

            reasonIfInvalid = null,

            outlineBuf =
                result3250.outlinePx3250.map {
                    it.x3250.toFloat() to
                            it.y3250.toFloat()
                }
        )
    }

    private fun varianceOfLaplacian3250(
        gray3250: Mat
    ): Double {

        val laplacian3250 = Mat()

        Imgproc.Laplacian(
            gray3250,
            laplacian3250,
            CvType.CV_64FC1
        )

        val mean3250 = MatOfDouble()
        val std3250 = MatOfDouble()

        Core.meanStdDev(
            laplacian3250,
            mean3250,
            std3250
        )

        val sigma3250 =
            std3250
                .toArray()
                .firstOrNull()
                ?: 0.0

        laplacian3250.release()
        mean3250.release()
        std3250.release()

        return sigma3250 * sigma3250
    }
}