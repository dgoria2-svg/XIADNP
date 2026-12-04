package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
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

        return extract3250(crop,roi,work.mask3250,true)
    }

    // Same extraction implementation, no WorkMask gate and no invented RGB.
    fun buildVideo3250(crop:Bitmap):Evidence3250 =
        extract3250(crop,Rect(0,0,crop.width,crop.height),
            ByteArray(crop.width*crop.height),false)

    private fun extract3250(crop:Bitmap,roi:Rect,mask:ByteArray,
        requirePhotoSupport:Boolean):Evidence3250 {
        val w=crop.width;val h=crop.height;val n=w*h
        require(w>=3&&h>=3&&mask.size==n)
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
                edge3250[it].toInt() != 0 && mask[it].toInt() == 0
            }
            Log.i(TAG3250, "phase=RGB_DIZENZO_NMS_HYSTERESIS " +
                "p99=$p99 seed=85 grow=40 minComponent=6 orientationCosMin=0.5735764 " +
                "edgePixels=$edgeCount outsideMaskEdges=$outsideCount " +
                "acceptedComponents=$acceptedComponents3250 anatomicalVeto=false maskIsHardGate=false")
            if(requirePhotoSupport)require(edgeCount >= 32) { "WORKMATCH_NO_RGB_EDGES" }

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
                    roi, mask, edge3250, field3250, orientations3250,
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

/**
 * Injects ONLY original (hysteresis-accepted) RGB pixels into the V8 evidence.
 * The corrected common bilateral FIL pose defines a +/-3mm physical corridor.
 * A narrow FIL band protects actual rim edges where eyebrows overlap.
 * The nasal connection gets its own corridor and is not gated by WorkMask.
 * No synthetic edges, global union, or silent relaxation of missing anatomy.
 */
internal object WorkMaskRgbFilBand3250 {
    private const val WIDE_RADIUS_MM3250=3f
    private const val BROW_PROTECT_RADIUS_MM3250=.75f
    // The old +/-3mm horizontal nasal capsule did not reach the saddle's
    // upper and lower RGB edges. Keep lateral and vertical limits separate.
    private const val NASAL_HALF_HEIGHT_MM3250=10f
    private const val NASAL_END_MARGIN_MM3250=2f

    data class Selection3250(
        val binary3250:ByteArray,
        val filBand3250:ByteArray,
        val nasalBand3250:ByteArray,
        val nasalLine3250:ByteArray,
        val nasalPatch3250:ByteArray,
        val eyeMask3250:ByteArray,
        val browMask3250:ByteArray,
        val sourceEdges3250:Int,
        val sourceInsideCorridor3250:Int,
        val selected3250:Int,
        val eyeRejected3250:Int,
        val browRejected3250:Int,
        val insideWorkMask3250:Int,
        val outsideWorkMask3250:Int,
        val nasalSelected3250:Int,
        val nasalVerticalOnlySelected3250:Int,
        val eyesPolys3250:Int,
        val browsPolys3250:Int,
        val widthRadiusMm3250:Float=WIDE_RADIUS_MM3250
    )

    private fun bitmapMask3250(w:Int,h:Int,draw3250:(Canvas)->Unit):ByteArray {
        val bitmap3250=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        try {
            val canvas3250=Canvas(bitmap3250)
            draw3250(canvas3250)
            val pixels3250=IntArray(w*h)
            bitmap3250.getPixels(pixels3250,0,w,0,0,w,h)
            return ByteArray(w*h) { i3250 ->
                if(Color.alpha(pixels3250[i3250])>=128)1 else 0
            }
        } finally {
            bitmap3250.recycle()
        }
    }

    private fun projectedBand3250(
        w:Int,h:Int,pose3250:WorkMaskPrecalGeometry3250.Pose3250,
        sourcePpm3250:Float,source3250:List<List<PointF>>,radiusMm3250:Float,
        close3250:Boolean
    ):ByteArray {
        val matrix3250=Matrix()
        val m3250=pose3250.matrix()
        matrix3250.setValues(floatArrayOf(
            m3250[0],m3250[1],m3250[2],
            m3250[3],m3250[4],m3250[5],
            0f,0f,1f
        ))
        return bitmapMask3250(w,h) { canvas3250 ->
            val paint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color=Color.WHITE
                style=Paint.Style.STROKE
                strokeWidth=2f*radiusMm3250*sourcePpm3250
                strokeCap=Paint.Cap.ROUND
                strokeJoin=Paint.Join.ROUND
            }
            canvas3250.save()
            canvas3250.concat(matrix3250)
            for(points3250 in source3250) {
                if(points3250.size<2)continue
                val path3250=Path()
                path3250.moveTo(points3250[0].x,points3250[0].y)
                for(i3250 in 1 until points3250.size)
                    path3250.lineTo(points3250[i3250].x,points3250[i3250].y)
                if(close3250)path3250.close()
                canvas3250.drawPath(path3250,paint3250)
            }
            canvas3250.restore()
        }
    }

    /** A genuine 2D saddle patch, not another 3mm capsule.
     *  The whole source-space rectangle is projected through the one final
     *  bilateral pose. Vertical height is +/-10mm from the bridge axis;
     *  horizontal end margins are +/-2mm, independent of its height.
     */
    private fun projectedNasalPatch3250(
        w:Int,h:Int,pose3250:WorkMaskPrecalGeometry3250.Pose3250,
        sourcePpm3250:Float,left3250:PointF,right3250:PointF
    ):ByteArray {
        val dx3250=right3250.x-left3250.x
        val dy3250=right3250.y-left3250.y
        val len3250=hypot(dx3250.toDouble(),dy3250.toDouble()).toFloat()
        require(len3250>1e-3f) {"FIL_BRIDGE_PATCH_ANCHORS_COLLAPSED"}
        val tx3250=dx3250/len3250
        val ty3250=dy3250/len3250
        val nx3250=-ty3250
        val ny3250=tx3250
        val lateral3250=NASAL_END_MARGIN_MM3250*sourcePpm3250
        val vertical3250=NASAL_HALF_HEIGHT_MM3250*sourcePpm3250
        val start3250=PointF(left3250.x-tx3250*lateral3250,
            left3250.y-ty3250*lateral3250)
        val finish3250=PointF(right3250.x+tx3250*lateral3250,
            right3250.y+ty3250*lateral3250)
        val corners3250=listOf(
            PointF(start3250.x-nx3250*vertical3250,
                start3250.y-ny3250*vertical3250),
            PointF(finish3250.x-nx3250*vertical3250,
                finish3250.y-ny3250*vertical3250),
            PointF(finish3250.x+nx3250*vertical3250,
                finish3250.y+ny3250*vertical3250),
            PointF(start3250.x+nx3250*vertical3250,
                start3250.y+ny3250*vertical3250)
        )
        return bitmapMask3250(w,h) { canvas3250 ->
            val mapped3250=corners3250.map(pose3250::map)
            val polygon3250=Path().apply {
                moveTo(mapped3250[0].x,mapped3250[0].y)
                for(i3250 in 1 until mapped3250.size)
                    lineTo(mapped3250[i3250].x,mapped3250[i3250].y)
                close()
            }
            canvas3250.drawPath(polygon3250,Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color=Color.WHITE
                style=Paint.Style.FILL
            })
        }
    }

    private fun anatomyMask3250(
        w:Int,h:Int,left:Int,top:Int,polys3250:List<List<PointF>>
    ):ByteArray=bitmapMask3250(w,h) { canvas3250 ->
        val paint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color=Color.WHITE
            style=Paint.Style.FILL
        }
        for(poly3250 in polys3250) {
            val valid3250=poly3250.filter { it.x.isFinite()&&it.y.isFinite() }
            if(valid3250.size<3)continue
            val path3250=Path()
            path3250.moveTo(valid3250[0].x-left,valid3250[0].y-top)
            for(i3250 in 1 until valid3250.size)
                path3250.lineTo(valid3250[i3250].x-left,valid3250[i3250].y-top)
            path3250.close()
            canvas3250.drawPath(path3250,paint3250)
        }
    }

    fun select3250(
        evidence3250:WorkMaskRgbEvidence3250.Evidence3250,
        pose3250:WorkMaskPrecalGeometry3250.Pose3250,
        sourceFils3250:List<List<PointF>>,
        bridgeLeft3250:PointF,bridgeRight3250:PointF,
        sourcePpm3250:Float,
        eyesGlobal3250:List<List<PointF>>,
        browsGlobal3250:List<List<PointF>>
    ):Selection3250 {
        require(sourceFils3250.size==2&&sourceFils3250.all {it.size>=16}) {
            "FIL_BAND_INVALID_SOURCE_FILS"
        }
        require(sourcePpm3250.isFinite()&&sourcePpm3250>0f) {
            "FIL_BAND_INVALID_PRECAL_SCALE"
        }
        val roi3250=evidence3250.roi3250
        val w3250=roi3250.width()
        val h3250=roi3250.height()
        val n3250=w3250*h3250
        require(evidence3250.edges3250.size==n3250&&
            evidence3250.mask3250.size==n3250) {"FIL_BAND_RGB_GRID_MISMATCH"}

        // Rasterize the FIL in source Precal coordinates, then transform
        // the entire stroke through the SAME common pose as Results.
        val filBand3250=projectedBand3250(
            w3250,h3250,pose3250,sourcePpm3250,sourceFils3250,
            WIDE_RADIUS_MM3250,true
        )
        val narrowBand3250=projectedBand3250(
            w3250,h3250,pose3250,sourcePpm3250,sourceFils3250,
            BROW_PROTECT_RADIUS_MM3250,true
        )
        // Retain the 3mm nasal bar only for audit, and UNION it with the
        // independent 2D vertical saddle patch. Neither requires WorkMask.
        val nasalLine3250=projectedBand3250(
            w3250,h3250,pose3250,sourcePpm3250,
            listOf(listOf(bridgeLeft3250,bridgeRight3250)),
            WIDE_RADIUS_MM3250,false
        )
        val nasalPatch3250=projectedNasalPatch3250(
            w3250,h3250,pose3250,sourcePpm3250,
            bridgeLeft3250,bridgeRight3250
        )
        val nasalBand3250=ByteArray(n3250) { i3250 ->
            if(nasalLine3250[i3250].toInt()!=0||
                nasalPatch3250[i3250].toInt()!=0)1 else 0
        }
        val eyesValid3250=eyesGlobal3250.count {poly3250->
            poly3250.count {it.x.isFinite()&&it.y.isFinite()}>=3
        }
        val browsValid3250=browsGlobal3250.count {poly3250->
            poly3250.count {it.x.isFinite()&&it.y.isFinite()}>=3
        }
        val eyeMask3250=anatomyMask3250(
            w3250,h3250,roi3250.left,roi3250.top,eyesGlobal3250
        )
        val browMask3250=anatomyMask3250(
            w3250,h3250,roi3250.left,roi3250.top,browsGlobal3250
        )
        val binary3250=ByteArray(n3250)
        var sourceCount3250=0
        var inCorridor3250=0
        var chosen3250=0
        var eyeRejected3250=0
        var browRejected3250=0
        var inMask3250=0
        var outMask3250=0
        var nasalChosen3250=0
        var nasalVerticalOnlyChosen3250=0
        for(i3250 in 0 until n3250) {
            if(evidence3250.edges3250[i3250].toInt()==0)continue
            sourceCount3250++
            val inFil3250=filBand3250[i3250].toInt()!=0
            val inNasal3250=nasalBand3250[i3250].toInt()!=0
            if(!inFil3250&&!inNasal3250)continue
            inCorridor3250++
            // Strong eye exclusion; never relabel pupil/eyelid as a frame.
            if(eyeMask3250[i3250].toInt()!=0) {
                eyeRejected3250++
                continue
            }
            // Soft brow exclusion: preserve real RGB immediately on the
            // projected FIL and through the nasal bridge connection.
            if(browMask3250[i3250].toInt()!=0&&
                narrowBand3250[i3250].toInt()==0&&!inNasal3250) {
                browRejected3250++
                continue
            }
            binary3250[i3250]=255.toByte()
            chosen3250++
            if(inNasal3250) {
                nasalChosen3250++
                if(nasalPatch3250[i3250].toInt()!=0&&
                    nasalLine3250[i3250].toInt()==0)
                    nasalVerticalOnlyChosen3250++
            }
            if(evidence3250.mask3250[i3250].toInt()!=0)inMask3250++
            else outMask3250++
        }
        require(chosen3250<=sourceCount3250&&
            chosen3250==inMask3250+outMask3250) {
            "FIL_BAND_SOURCE_CONSERVATION_FAILED"
        }
        return Selection3250(binary3250,filBand3250,nasalBand3250,
            nasalLine3250,nasalPatch3250,
            eyeMask3250,browMask3250,sourceCount3250,inCorridor3250,
            chosen3250,eyeRejected3250,browRejected3250,
            inMask3250,outMask3250,nasalChosen3250,
            nasalVerticalOnlyChosen3250,eyesValid3250,browsValid3250)
    }
}
