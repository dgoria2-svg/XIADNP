package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.PointF
import android.graphics.Rect
import android.util.Log
import com.dg.precaldnp.vision.DnpRgbHvScoreIdentifier3250
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.*

/**
 * Independent RGB edge evidence: faithful port of the supplied Python experiment.
 * Crop first (WorkMaskRoiInput), never resize. No anatomical veto or WorkMask gate
 * during edge construction. WorkMask is consumed only downstream as a search prior.
 */
internal object WorkMaskRgbEvidence3250 {
    private const val TAG3250 = "Precal/WorkMatch"

    data class Evidence3250(
        val roi3250: Rect, val mask3250: ByteArray,
        val edges3250: ByteArray, val distances3250: FloatArray, val angles3250: FloatArray,
        val threshold3250: Float, val edgeCount3250: Int,
        val rgbP99Magnitude3250: Float = Float.NaN,
        val eyeVeto3250: ByteArray = byteArrayOf(),
        val browVeto3250: ByteArray = byteArrayOf(),
        val preNmsScore3250: FloatArray = floatArrayOf()
    )

    @Suppress("UNUSED_PARAMETER")
    fun build3250(
        ctx: Context, inputRoi: WorkMaskRoiInput3250,
        work: OpenCvWorkMaskAudit3250.Work3250,
        eyes: List<List<PointF>>, brows: List<List<PointF>>
    ): Evidence3250 {
        val roi = inputRoi.boundsGlobal3250
        val crop = inputRoi.rgb3250
        val w = crop.width
        val h = crop.height
        val n = w * h
        require(roi == work.roi3250 && roi.width() == w && roi.height() == h &&
            work.mask3250.size == n && work.raw3250.size == n) {
            "WORKMATCH_RGB_MASK_ROI_MISMATCH"
        }

        // Python: Image.open(...).convert("RGB"), then RGB->BGR.
        // Android Bitmap.getPixels gives ARGB; extract B,G,R in that order.
        val argb3250 = IntArray(n)
        crop.getPixels(argb3250, 0, w, 0, 0, w, h)
        val bgr3250 = ByteArray(n * 3)
        for (i in 0 until n) {
            val c = argb3250[i]
            val b = c and 255
            val g = (c ushr 8) and 255
            val r = (c ushr 16) and 255
            val y = .114 * b + .587 * g + .299 * r
            val factor = if (y > 200.0) (200.0 + .30 * (y - 200.0)) / max(y, 1.0) else 1.0
            val j = i * 3
            bgr3250[j] = floor(b * factor + .5).toInt().coerceIn(0, 255).toByte()
            bgr3250[j + 1] = floor(g * factor + .5).toInt().coerceIn(0, 255).toByte()
            bgr3250[j + 2] = floor(r * factor + .5).toInt().coerceIn(0, 255).toByte()
        }

        val compressed3250 = Mat(h, w, CvType.CV_8UC3)
        val blurred3250 = Mat()
        val channels3250 = ArrayList<Mat>(3)
        val gx3250 = ArrayList<Mat>(3)
        val gy3250 = ArrayList<Mat>(3)
        try {
            compressed3250.put(0, 0, bgr3250)
            // GaussianBlur(channel,(3,3),0) then Scharr(CV_32F) on each channel.
            // Blurring a multichannel Mat is channel-independent.
            Imgproc.GaussianBlur(compressed3250, blurred3250, Size(3.0, 3.0), 0.0)
            org.opencv.core.Core.split(blurred3250, channels3250)
            val gradX3250 = ArrayList<FloatArray>(3)
            val gradY3250 = ArrayList<FloatArray>(3)
            for (channel in channels3250) {
                val dx = Mat()
                val dy = Mat()
                gx3250.add(dx)
                gy3250.add(dy)
                Imgproc.Scharr(channel, dx, CvType.CV_32F, 1, 0)
                Imgproc.Scharr(channel, dy, CvType.CV_32F, 0, 1)
                gradX3250.add(FloatArray(n).also { dx.get(0, 0, it) })
                gradY3250.add(FloatArray(n).also { dy.get(0, 0, it) })
            }

            val magnitude3250 = FloatArray(n)
            val orientations3250 = FloatArray(n)
            val cosOri3250 = FloatArray(n)
            val sinOri3250 = FloatArray(n)
            for (i in 0 until n) {
                var gxx = 0.0
                var gyy = 0.0
                var gxy = 0.0
                for (c in 0..2) {
                    val dx = gradX3250[c][i].toDouble()
                    val dy = gradY3250[c][i].toDouble()
                    gxx += dx * dx
                    gyy += dy * dy
                    gxy += dx * dy
                }
                val discriminant = sqrt(max(0.0, (gxx - gyy) * (gxx - gyy) + 4.0 * gxy * gxy))
                magnitude3250[i] = sqrt(max(0.0, .5 * (gxx + gyy + discriminant))).toFloat()
                val degrees = Math.toDegrees(.5 * atan2(2.0 * gxy, gxx - gyy))
                val orientation = ((degrees % 180.0) + 180.0) % 180.0
                orientations3250[i] = orientation.toFloat()
                val rad = Math.toRadians(orientations3250[i].toDouble())
                cosOri3250[i] = cos(rad).toFloat()
                sinOri3250[i] = sin(rad).toFloat()
            }

            // Same P99 index as Python: ordered[int((size-1)*.99)].
            val sorted3250 = magnitude3250.copyOf()
            java.util.Arrays.sort(sorted3250)
            val p99 = max(1e-6f, sorted3250[((n - 1) * .99).toInt()])
            val score3250 = FloatArray(n)
            for (i in 0 until n) {
                val q = (magnitude3250[i].toDouble() / p99 * 255.0).coerceIn(0.0, 255.0)
                val hh = q * abs(sinOri3250[i].toDouble())
                val vv = q * abs(cosOri3250[i].toDouble())
                val qq = hypot(hh, vv)
                val diag = if (qq > 1e-6) 2.0 * hh * vv / (qq * qq) else 0.0
                score3250[i] = (qq * (1.0 - .30 * diag)).toFloat()
            }

            // NMS: four quantized directions, equality preserved.
            val nms3250 = FloatArray(n)
            for (y in 1 until h - 1) for (x in 1 until w - 1) {
                val i = y * w + x
                val a = orientations3250[i]
                val v = score3250[i]
                val pa: Int
                val pb: Int
                when {
                    a < 22.5f || a >= 157.5f -> { pa = i - 1; pb = i + 1 }
                    a < 67.5f -> { pa = i - w - 1; pb = i + w + 1 }
                    a < 112.5f -> { pa = i - w; pb = i + w }
                    else -> { pa = i - w + 1; pb = i + w - 1 }
                }
                if (v > 0f && v >= score3250[pa] && v >= score3250[pb]) nms3250[i] = v
            }

            // Hysteresis: seed >=85, grow >=40, 8-connected, unoriented
            // angular agreement abs(cos(delta))>=cos(55deg), min component 6.
            val visited3250 = BooleanArray(n)
            val edge3250 = ByteArray(n)
            val queue3250 = IntArray(n)
            var acceptedComponents3250 = 0
            for (seed in 0 until n) {
                if (visited3250[seed] || nms3250[seed] < 85f) continue
                var used = 1
                var cursor = 0
                queue3250[0] = seed
                visited3250[seed] = true
                while (cursor < used) {
                    val at = queue3250[cursor++]
                    val py = at / w
                    val px = at % w
                    for (oy in -1..1) for (ox in -1..1) {
                        if (oy == 0 && ox == 0) continue
                        val ny = py + oy
                        val nx = px + ox
                        if (ny !in 0 until h || nx !in 0 until w) continue
                        val next = ny * w + nx
                        if (visited3250[next] || nms3250[next] < 40f) continue
                        val coherence = abs(
                            cosOri3250[at] * cosOri3250[next] +
                                sinOri3250[at] * sinOri3250[next]
                        )
                        if (coherence < .5735764f) continue
                        visited3250[next] = true
                        queue3250[used++] = next
                    }
                }
                if (used >= 6) {
                    acceptedComponents3250++
                    for (j in 0 until used) edge3250[queue3250[j]] = 255.toByte()
                }
            }

            val edgeCount = edge3250.count { it.toInt() != 0 }
            val outsideCount = edge3250.indices.count {
                edge3250[it].toInt() != 0 && work.mask3250[it].toInt() == 0
            }
            Log.i(TAG3250, "phase=RGB_DIZENZO_NMS_HYSTERESIS " +
                "p99=$p99 seed=85 grow=40 minComponent=6 orientationCosMin=0.5735764 " +
                "edgePixels=$edgeCount outsideMaskEdges=$outsideCount " +
                "acceptedComponents=$acceptedComponents3250 anatomicalVeto=false maskIsHardGate=false")
            require(edgeCount >= 32) { "WORKMATCH_NO_RGB_EDGES" }

            val inverse3250 = Mat(h, w, CvType.CV_8UC1)
            val distance3250 = Mat()
            try {
                inverse3250.put(0, 0, ByteArray(n) {
                    if (edge3250[it].toInt() != 0) 0 else 255.toByte()
                })
                Imgproc.distanceTransform(inverse3250, distance3250, Imgproc.DIST_L2, 3)
                val field3250 = FloatArray(n)
                distance3250.get(0, 0, field3250)
                // Empty anatomical veto masks are deliberate for this experiment.
                return Evidence3250(
                    roi, work.mask3250, edge3250, field3250, orientations3250,
                    85f, edgeCount, p99, ByteArray(n), ByteArray(n), score3250
                )
            } finally {
                distance3250.release()
                inverse3250.release()
            }
        } finally {
            for (m in gx3250) m.release()
            for (m in gy3250) m.release()
            for (m in channels3250) m.release()
            blurred3250.release()
            compressed3250.release()
        }
    }
}
