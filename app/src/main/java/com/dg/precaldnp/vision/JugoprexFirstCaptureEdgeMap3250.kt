package com.dg.precaldnp.vision

import android.graphics.Bitmap
import android.graphics.Rect
import org.opencv.android.Utils
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc

/**
 * Adaptador de la API pública usada en DNPxIA.
 *
 * En PrecalDemolens no hay máscaras anatómicas: la salida oficial es
 * edgePostU83250, generada por la misma lógica P99.8 + reconstrucción orientada.
 */
/**
 * Immutable faithful bitmap/ROI adapter from PrecalDemolens test-jugoprex,
 * source blob 8702fb674fcdebefaa35e44ac4fde8a3fc7a41ee. Only package/object name and identical
 * DNPxIA output-equivalent EdgeMap callee are changed.
 * FIRST FIL STILL ONLY, not Face and not Video3D.
 */
object JugoprexFirstCaptureEdgeMap3250 {

    class RoiEdgePack3250(
        val roiRectGlobal3250: Rect,
        val w3250: Int,
        val h3250: Int,
        val grayU83250: ByteArray,
        val edgePostU83250: ByteArray
    )

    fun buildRoiEdgePackFromBitmap3250(
        stillBmp: Bitmap,
        roiRectGlobal3250: Rect,
        debugTag3250: String = "ROI",
        vetoMaskRoiU83250: ByteArray? = null,
        softVetoMaskRoiU83250: ByteArray? = null
    ): RoiEdgePack3250 {

        require(vetoMaskRoiU83250 == null) {
            "PrecalDemolens no usa hard veto anatómico"
        }

        require(softVetoMaskRoiU83250 == null) {
            "PrecalDemolens no usa soft veto anatómico"
        }

        val left3250 =
            roiRectGlobal3250.left
                .coerceIn(
                    0,
                    stillBmp.width - 1
                )

        val top3250 =
            roiRectGlobal3250.top
                .coerceIn(
                    0,
                    stillBmp.height - 1
                )

        val right3250 =
            roiRectGlobal3250.right
                .coerceIn(
                    left3250 + 1,
                    stillBmp.width
                )

        val bottom3250 =
            roiRectGlobal3250.bottom
                .coerceIn(
                    top3250 + 1,
                    stillBmp.height
                )

        val roi3250 =
            Rect(
                left3250,
                top3250,
                right3250,
                bottom3250
            )

        val roiBmp3250 =
            Bitmap.createBitmap(
                stillBmp,
                roi3250.left,
                roi3250.top,
                roi3250.width(),
                roi3250.height()
            )

        val rgba3250 =
            Mat()

        val gray3250 =
            Mat()

        try {
            Utils.bitmapToMat(
                roiBmp3250,
                rgba3250
            )

            when (
                rgba3250.channels()
            ) {
                4 ->
                    Imgproc.cvtColor(
                        rgba3250,
                        gray3250,
                        Imgproc.COLOR_RGBA2GRAY
                    )

                3 ->
                    Imgproc.cvtColor(
                        rgba3250,
                        gray3250,
                        Imgproc.COLOR_BGR2GRAY
                    )

                1 ->
                    rgba3250.copyTo(
                        gray3250
                    )

                else ->
                    error(
                        "EDGE3250: channels inesperados=" +
                                rgba3250.channels()
                    )
            }

            require(
                gray3250.type() ==
                        CvType.CV_8UC1
            )

            val grayU83250 =
                ByteArray(
                    gray3250.rows() *
                            gray3250.cols()
                )

            gray3250.get(
                0,
                0,
                grayU83250
            )

            val edgePostU83250 =
                JugoprexFirstCaptureCoreEdgeMap3250.buildFromGrayMat3250(
                    gray3250
                )

            return RoiEdgePack3250(
                roiRectGlobal3250 =
                    roi3250,
                w3250 =
                    roi3250.width(),
                h3250 =
                    roi3250.height(),
                grayU83250 =
                    grayU83250,
                edgePostU83250 =
                    edgePostU83250
            )
        } finally {
            gray3250.release()
            rgba3250.release()
            roiBmp3250.recycle()
        }
    }
}
