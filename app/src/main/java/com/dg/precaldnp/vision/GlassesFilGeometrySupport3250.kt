@file:Suppress("MemberVisibilityCanBePrivate", "unused")

package com.dg.precaldnp.vision

import android.graphics.PointF
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Soporte geométrico desde FIL para reforzar el prior de frente cuando ONNX/GrabCut queda raleado.
 *
 * Contrato:
 * - Vive en vision, no en seed.
 * - No mide DNP ni decide autoridad.
 * - No reemplaza radial/piece.
 * - Se usa para completar máscaras visuales/flatten/protección usando una pose FIL ya disponible.
 *
 * Uso esperado:
 *   val raw3250 = GlassesFrontMasker3250.build(...)
 *   val support3250 = GlassesFilGeometrySupport3250.build(... filPolysGlobal3250 = ...)
 *   val merged3250 = GlassesFilGeometrySupport3250.mergeInto(raw3250, support3250)
 */
object GlassesFilGeometrySupport3250 {

    /**
     * Construye máscaras desde polígonos FIL globales.
     * Devuelve FrontMaskResult3250 para poder enchufarse directo donde hoy consume GlassesFrontMasker3250.
     */
    fun build(
        w: Int,
        h: Int,
        filPolysGlobal3250: List<List<PointF>>,
        growPx: Int = 0,
        minPolyPts3250: Int = 80
    ): FrontMaskResult3250 {
        val empty3250 = ByteArray(max(0, w * h))

        val validPolys3250 =
            filPolysGlobal3250.filter { it.size >= minPolyPts3250 }

        if (w < 2 || h < 2 || validPolys3250.isEmpty()) {
            return FrontMaskResult3250(
                ok = false,
                workMaskU8 = empty3250,
                rimBodyMaskU8 = empty3250,
                innerBoundaryMaskU8 = empty3250,
                lensInteriorMaskU8 = empty3250,
                flattenMaskU8 = empty3250,
                w = w,
                h = h,
                roi = Rect(0, 0, max(0, w), max(0, h))
            )
        }

        val contours3250 = ArrayList<MatOfPoint>()

        var minX3250 = Float.POSITIVE_INFINITY
        var minY3250 = Float.POSITIVE_INFINITY
        var maxX3250 = Float.NEGATIVE_INFINITY
        var maxY3250 = Float.NEGATIVE_INFINITY

        for (poly3250 in validPolys3250) {
            val pts3250 = poly3250.mapNotNull { p3250 ->
                if (!p3250.x.isFinite() || !p3250.y.isFinite()) return@mapNotNull null

                minX3250 = min(minX3250, p3250.x)
                minY3250 = min(minY3250, p3250.y)
                maxX3250 = max(maxX3250, p3250.x)
                maxY3250 = max(maxY3250, p3250.y)

                Point(
                    p3250.x.roundToInt().coerceIn(0, w - 1).toDouble(),
                    p3250.y.roundToInt().coerceIn(0, h - 1).toDouble()
                )
            }

            if (pts3250.size >= 3) {
                contours3250 += MatOfPoint().apply { fromList(pts3250) }
            }
        }

        if (contours3250.isEmpty()) {
            return FrontMaskResult3250(
                ok = false,
                workMaskU8 = empty3250,
                rimBodyMaskU8 = empty3250,
                innerBoundaryMaskU8 = empty3250,
                lensInteriorMaskU8 = empty3250,
                flattenMaskU8 = empty3250,
                w = w,
                h = h,
                roi = Rect(0, 0, w, h)
            )
        }

        val polyW3250 = (maxX3250 - minX3250).coerceAtLeast(1f)
        val polyH3250 = (maxY3250 - minY3250).coerceAtLeast(1f)
        val base3250 = min(polyW3250, polyH3250)

        val rimThicknessPx3250 = max(4, (base3250 * 0.040f).roundToInt())
        val innerBandPx3250 = max(2, (base3250 * 0.018f).roundToInt())
        val lensInsetPx3250 = max(rimThicknessPx3250 + 2, (base3250 * 0.075f).roundToInt())

        val lensFill3250 = Mat.zeros(h, w, CvType.CV_8U)
        val rimBody3250 = Mat.zeros(h, w, CvType.CV_8U)

        Imgproc.fillPoly(lensFill3250, contours3250, Scalar(255.0))
        Imgproc.drawContours(
            rimBody3250,
            contours3250,
            -1,
            Scalar(255.0),
            rimThicknessPx3250 * 2 + 1
        )

        val lensK3250 = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size((lensInsetPx3250 * 2 + 1).toDouble(), (lensInsetPx3250 * 2 + 1).toDouble())
        )

        val innerK3250 = Imgproc.getStructuringElement(
            Imgproc.MORPH_ELLIPSE,
            Size((innerBandPx3250 * 2 + 1).toDouble(), (innerBandPx3250 * 2 + 1).toDouble())
        )

        val lensInterior3250 = Mat()
        Imgproc.erode(lensFill3250, lensInterior3250, lensK3250)

        val dilatedInner3250 = Mat()
        Imgproc.dilate(lensFill3250, dilatedInner3250, innerK3250)

        val erodedInner3250 = Mat()
        Imgproc.erode(lensFill3250, erodedInner3250, innerK3250)

        val innerBoundary3250 = Mat()
        Core.subtract(dilatedInner3250, erodedInner3250, innerBoundary3250)

        // rimBodyMaskU8 incluye rim + innerBoundary como soporte de continuidad de aro.
        Core.bitwise_or(rimBody3250, innerBoundary3250, rimBody3250)

        val work3250 = Mat.zeros(h, w, CvType.CV_8U)
        Core.bitwise_or(rimBody3250, innerBoundary3250, work3250)

        if (growPx > 0) {
            val growK3250 = Imgproc.getStructuringElement(
                Imgproc.MORPH_ELLIPSE,
                Size((growPx * 2 + 1).toDouble(), (growPx * 2 + 1).toDouble())
            )
            Imgproc.dilate(work3250, work3250, growK3250)
            Imgproc.dilate(rimBody3250, rimBody3250, growK3250)
            Imgproc.dilate(innerBoundary3250, innerBoundary3250, growK3250)
            growK3250.release()
        }

        val flatten3250 = buildFlattenWeightFromLensInterior3250(lensInterior3250)

        val workOut3250 = ByteArray(w * h)
        val rimBodyOut3250 = ByteArray(w * h)
        val innerBoundaryOut3250 = ByteArray(w * h)
        val lensInteriorOut3250 = ByteArray(w * h)
        val flattenOut3250 = ByteArray(w * h)

        work3250.get(0, 0, workOut3250)
        rimBody3250.get(0, 0, rimBodyOut3250)
        innerBoundary3250.get(0, 0, innerBoundaryOut3250)
        lensInterior3250.get(0, 0, lensInteriorOut3250)
        flatten3250.get(0, 0, flattenOut3250)

        val pad3250 = max(4, rimThicknessPx3250 + growPx + 2)
        val rx03250 = floor((minX3250 - pad3250).toDouble()).toInt().coerceIn(0, w - 2)
        val ry03250 = floor((minY3250 - pad3250).toDouble()).toInt().coerceIn(0, h - 2)
        val rx13250 = ceil((maxX3250 + pad3250).toDouble()).toInt().coerceIn(rx03250 + 2, w)
        val ry13250 = ceil((maxY3250 + pad3250).toDouble()).toInt().coerceIn(ry03250 + 2, h)

        for (contour3250 in contours3250) contour3250.release()
        flatten3250.release()
        innerBoundary3250.release()
        erodedInner3250.release()
        dilatedInner3250.release()
        lensInterior3250.release()
        innerK3250.release()
        lensK3250.release()
        work3250.release()
        rimBody3250.release()
        lensFill3250.release()

        return FrontMaskResult3250(
            ok = true,
            workMaskU8 = workOut3250,
            rimBodyMaskU8 = rimBodyOut3250,
            innerBoundaryMaskU8 = innerBoundaryOut3250,
            lensInteriorMaskU8 = lensInteriorOut3250,
            flattenMaskU8 = flattenOut3250,
            w = w,
            h = h,
            roi = Rect(rx03250, ry03250, rx13250 - rx03250, ry13250 - ry03250)
        )
    }

    /**
     * Fusión segura: refuerza el prior raleado sin reemplazarlo.
     *
     * - workMask recibe sólo rimBody + innerBoundary del FIL geométrico.
     * - NO mete support.workMask entero ni fill de lente como foreground duro.
     * - lensInterior/flatten sí se maxean para flatten/render.
     */
    fun mergeInto(
        base3250: FrontMaskResult3250,
        support3250: FrontMaskResult3250?,
        mergeLensInterior3250: Boolean = true
    ): FrontMaskResult3250 {
        if (support3250 == null || !support3250.ok) return base3250
        if (base3250.w != support3250.w || base3250.h != support3250.h) return base3250

        val work3250 = base3250.workMaskU8.copyOf()
        val rim3250 = base3250.rimBodyMaskU8.copyOf()
        val inner3250 = base3250.innerBoundaryMaskU8.copyOf()
        val lens3250 = base3250.lensInteriorMaskU8.copyOf()
        val flatten3250 = base3250.flattenMaskU8.copyOf()

        orInto3250(work3250, support3250.rimBodyMaskU8)
        orInto3250(work3250, support3250.innerBoundaryMaskU8)
        orInto3250(rim3250, support3250.rimBodyMaskU8)
        orInto3250(inner3250, support3250.innerBoundaryMaskU8)

        if (mergeLensInterior3250) {
            orInto3250(lens3250, support3250.lensInteriorMaskU8)
            maxInto3250(flatten3250, support3250.flattenMaskU8)
        }

        return FrontMaskResult3250(
            ok = base3250.ok || support3250.ok,
            workMaskU8 = work3250,
            rimBodyMaskU8 = rim3250,
            innerBoundaryMaskU8 = inner3250,
            lensInteriorMaskU8 = lens3250,
            flattenMaskU8 = flatten3250,
            w = base3250.w,
            h = base3250.h,
            roi = unionRoi3250(base3250.roi, support3250.roi, base3250.w, base3250.h)
        )
    }

    private fun buildFlattenWeightFromLensInterior3250(
        lensInteriorRoi3250: Mat
    ): Mat {
        val dist3250 = Mat()
        Imgproc.distanceTransform(lensInteriorRoi3250, dist3250, Imgproc.DIST_L2, 3)

        val mm3250 = Core.minMaxLoc(dist3250)
        val maxDist3250 = mm3250.maxVal.toFloat().coerceAtLeast(1f)
        val startDist3250 = maxDist3250 * 0.10f
        val fullDist3250 = maxDist3250 * 0.50f

        val w3250 = lensInteriorRoi3250.cols()
        val h3250 = lensInteriorRoi3250.rows()

        val dist32 = FloatArray(w3250 * h3250)
        dist3250.get(0, 0, dist32)

        val lensU8 = ByteArray(w3250 * h3250)
        lensInteriorRoi3250.get(0, 0, lensU8)

        val outU8 = ByteArray(w3250 * h3250)

        for (i3250 in dist32.indices) {
            val inside3250 = (lensU8[i3250].toInt() and 0xFF) != 0
            if (!inside3250) {
                outU8[i3250] = 0
                continue
            }

            val d3250 = dist32[i3250]
            val t3250 = when {
                d3250 <= startDist3250 -> 0f
                d3250 >= fullDist3250 -> 1f
                else -> (d3250 - startDist3250) / (fullDist3250 - startDist3250)
            }

            val smooth3250 = t3250 * t3250 * (3f - 2f * t3250)
            outU8[i3250] = (smooth3250 * 255f).roundToInt().coerceIn(0, 255).toByte()
        }

        val out3250 = Mat(h3250, w3250, CvType.CV_8U)
        out3250.put(0, 0, outU8)
        dist3250.release()
        return out3250
    }

    private fun orInto3250(dst3250: ByteArray, src3250: ByteArray) {
        val n3250 = min(dst3250.size, src3250.size)
        for (i3250 in 0 until n3250) {
            if ((src3250[i3250].toInt() and 0xFF) != 0) {
                dst3250[i3250] = 255.toByte()
            }
        }
    }

    private fun maxInto3250(dst3250: ByteArray, src3250: ByteArray) {
        val n3250 = min(dst3250.size, src3250.size)
        for (i3250 in 0 until n3250) {
            val dv3250 = dst3250[i3250].toInt() and 0xFF
            val sv3250 = src3250[i3250].toInt() and 0xFF
            if (sv3250 > dv3250) dst3250[i3250] = sv3250.toByte()
        }
    }

    private fun unionRoi3250(a3250: Rect, b3250: Rect, w3250: Int, h3250: Int): Rect {
        val l3250 = min(a3250.x, b3250.x).coerceIn(0, w3250 - 1)
        val t3250 = min(a3250.y, b3250.y).coerceIn(0, h3250 - 1)
        val r3250 = max(a3250.x + a3250.width, b3250.x + b3250.width).coerceIn(l3250 + 1, w3250)
        val bot3250 = max(a3250.y + a3250.height, b3250.y + b3250.height).coerceIn(t3250 + 1, h3250)
        return Rect(l3250, t3250, r3250 - l3250, bot3250 - t3250)
    }
}
