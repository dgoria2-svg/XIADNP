package com.dg.precaldnp.vision

import android.graphics.PointF
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.imgproc.Imgproc

object EdgeMapPolylineDebug3250 {
    data class Polyline3250(
        val pointsLocal: List<PointF>,
        val pointsGlobal: List<PointF>,
        val areaPx: Double,
        val perimeterPx: Double,
        val bboxLocal: Rect,
        val pointCount: Int,
        val precalEvidence3250: PrecalGuidedEvidence3250.PolylineEvidence3250? = null
    )

    data class Result3250(
        val polylines: List<Polyline3250>,
        val width: Int,
        val height: Int
    )

    fun extractAll3250(
        edgeU8: ByteArray,
        w: Int,
        h: Int,
        roiLeft: Int = 0,
        roiTop: Int = 0,
        minAreaPx: Double = 0.0,
        minPerimeterPx: Double = 4.0,
        minPoints: Int = 4,
        approxEpsilonPx: Double = 0.0
    ): Result3250 {
        require(w > 0 && h > 0)

        val src = Mat(h, w, CvType.CV_8UC1)
        src.put(0, 0, edgeU8)

        val bin = Mat()
        Imgproc.threshold(src, bin, 0.0, 255.0, Imgproc.THRESH_BINARY)

        val contours = ArrayList<MatOfPoint>()
        val hierarchy = Mat()

        Imgproc.findContours(
            bin.clone(),
            contours,
            hierarchy,
            Imgproc.RETR_LIST,
            Imgproc.CHAIN_APPROX_NONE
        )

        val out = ArrayList<Polyline3250>(contours.size)

        for (c in contours) {
            if (c.empty()) continue

            val pts03250: List<Point> =
                c.toArray().toList()

            if (pts03250.isEmpty()) continue

            val area3250 =
                polygonArea3250(pts03250)

            val perimeter3250 =
                polylinePerimeter3250(
                    pts3250 = pts03250,
                    closed3250 = true
                )

            if (area3250 < minAreaPx) continue
            if (perimeter3250 < minPerimeterPx) continue
            if (pts03250.size < minPoints) continue

            // approxEpsilonPx se deja en la firma para no romper llamadas existentes,
            // pero en esta auditoría no simplificamos la polyline.
            val pts3250 =
                pts03250

            val local3250 =
                ArrayList<PointF>(pts3250.size)

            val global3250 =
                ArrayList<PointF>(pts3250.size)

            for (p3250 in pts3250) {
                val xl3250 =
                    p3250.x.toFloat()

                val yl3250 =
                    p3250.y.toFloat()

                local3250.add(
                    PointF(xl3250, yl3250)
                )

                global3250.add(
                    PointF(
                        xl3250 + roiLeft.toFloat(),
                        yl3250 + roiTop.toFloat()
                    )
                )
            }

            val bbox3250 =
                boundingRectFromPoints3250(pts3250)

            out.add(
                Polyline3250(
                    pointsLocal = local3250,
                    pointsGlobal = global3250,
                    areaPx = area3250,
                    perimeterPx = perimeter3250,
                    bboxLocal = bbox3250,
                    pointCount = pts3250.size
                )
            )
        }

        val sorted =
            out.sortedWith(
                compareByDescending<Polyline3250> { it.perimeterPx }
                    .thenByDescending { it.areaPx }
                    .thenByDescending { it.pointCount }
            )

        return Result3250(
            polylines = sorted,
            width = w,
            height = h
        )
    }

    private fun polygonArea3250(
        pts3250: List<Point>
    ): Double {
        if (pts3250.size < 3) return 0.0

        var sum3250 = 0.0

        for (i3250 in pts3250.indices) {
            val a3250 =
                pts3250[i3250]

            val b3250 =
                pts3250[(i3250 + 1) % pts3250.size]

            sum3250 +=
                a3250.x * b3250.y - b3250.x * a3250.y
        }

        return kotlin.math.abs(sum3250) * 0.5
    }

    private fun polylinePerimeter3250(
        pts3250: List<Point>,
        closed3250: Boolean
    ): Double {
        if (pts3250.size < 2) return 0.0

        var sum3250 = 0.0

        for (i3250 in 1 until pts3250.size) {
            val a3250 =
                pts3250[i3250 - 1]

            val b3250 =
                pts3250[i3250]

            sum3250 +=
                kotlin.math.hypot(
                    b3250.x - a3250.x,
                    b3250.y - a3250.y
                )
        }

        if (closed3250 && pts3250.size >= 3) {
            val a3250 =
                pts3250.last()

            val b3250 =
                pts3250.first()

            sum3250 +=
                kotlin.math.hypot(
                    b3250.x - a3250.x,
                    b3250.y - a3250.y
                )
        }

        return sum3250
    }

    private fun boundingRectFromPoints3250(
        pts3250: List<Point>
    ): Rect {
        if (pts3250.isEmpty()) {
            return Rect(0, 0, 0, 0)
        }

        var minX3250 =
            Double.POSITIVE_INFINITY

        var minY3250 =
            Double.POSITIVE_INFINITY

        var maxX3250 =
            Double.NEGATIVE_INFINITY

        var maxY3250 =
            Double.NEGATIVE_INFINITY

        for (p3250 in pts3250) {
            if (p3250.x < minX3250) minX3250 = p3250.x
            if (p3250.y < minY3250) minY3250 = p3250.y
            if (p3250.x > maxX3250) maxX3250 = p3250.x
            if (p3250.y > maxY3250) maxY3250 = p3250.y
        }

        val x3250 =
            kotlin.math.floor(minX3250).toInt()

        val y3250 =
            kotlin.math.floor(minY3250).toInt()

        val w3250 =
            (
                    kotlin.math.ceil(maxX3250) -
                            kotlin.math.floor(minX3250) +
                            1.0
                    )
                .toInt()
                .coerceAtLeast(1)

        val h3250 =
            (
                    kotlin.math.ceil(maxY3250) -
                            kotlin.math.floor(minY3250) +
                            1.0
                    )
                .toInt()
                .coerceAtLeast(1)

        return Rect(
            x3250,
            y3250,
            w3250,
            h3250
        )
    }
}
