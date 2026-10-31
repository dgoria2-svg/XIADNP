package com.dg.precaldnp.vision

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.provider.MediaStore
import android.util.Log
import org.opencv.android.Utils
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * DNPxIA rostro, NO Precal Demolens.
 * ETAPA 1: RGB -> tensor Di Zenzo -> HScore/VScore/Q sin descartar pixeles.
 * ETAPA 2: identificar evidencia SOBRE esos scores: NMS + histeresis
 *          con orientacion coherente. Despues vienen findContours y radial.
 *
 * La diagonal conserva un porcentaje de la norma cuadratica:
 * Q=sqrt(H*H+V*V); d=2*H*V/(H*H+V*V); S=Q*(1-(1-p)*d).
 * p=0.70 es un parametro de PRUEBA, no una tolerancia fisica aprobada.
 */
object DnpRgbHvScoreIdentifier3250 {
    private const val TAG = "DnpRgbHvScoreIdentifier3250"
    private const val DEBUG_SAVE_RGB_FILTER_PNG_3250 = false
    const val DIAGONAL_KEEP_3250 = 0.70f
    // Auditar 30/60 como control. Solo 40/85 alimenta las polilineas y V9.
    private const val REFERENCE_WEAK_3250 = 30
    private const val REFERENCE_STRONG_3250 = 60
    private const val WEAK_3250 = 40
    private const val STRONG_3250 = 85
    private const val MIN_COMPONENT_PIXELS_3250 = 6
    private const val ANGLE_COS_MIN_3250 = 0.5735764f // cos(55 grados)

    data class Pack3250(
        val width3250: Int,
        val height3250: Int,
        val hScoreU83250: ByteArray,
        val vScoreU83250: ByteArray,
        val qScoreU83250: ByteArray,
        val weightedScoreU83250: ByteArray,
        val identifiedEdgeU83250: ByteArray,
        val control30_60U83250: ByteArray,
        val orientationDeg3250: FloatArray,
        val p99Magnitude3250: Float,
        /** NMS before 40/85 hysteresis, retained for registered-prior gap consultation only. */
        val nmsScoreU83250: ByteArray = byteArrayOf()
    ) {
        fun scoreAt3250(x3250: Int, y3250: Int): Int =
            if (x3250 in 0 until width3250 && y3250 in 0 until height3250)
                weightedScoreU83250[y3250 * width3250 + x3250].toInt() and 0xff
            else 0
    }

    fun build3250(
        ctx3250: Context,
        stillBmp3250: Bitmap,
        roi3250: Rect,
        eye3250: String,
        includeControl3250: Boolean = true
    ): Pack3250 {
        require(roi3250.left >= 0 && roi3250.top >= 0 &&
            roi3250.right <= stillBmp3250.width && roi3250.bottom <= stillBmp3250.height)
        val w3250 = roi3250.width()
        val h3250 = roi3250.height()
        require(w3250 > 4 && h3250 > 4)
        val roiBmp3250 = Bitmap.createBitmap(
            stillBmp3250, roi3250.left, roi3250.top, w3250, h3250
        )
        try {
            return buildFromCrop3250(ctx3250,roiBmp3250,eye3250,includeControl3250)
        } finally {
            if(roiBmp3250!==stillBmp3250)roiBmp3250.recycle()
        }
    }

    /** Scores the supplied crop directly; caller owns its bitmap and pixel grid. */
    fun buildFromCrop3250(
        ctx3250:Context,
        roiBmp3250:Bitmap,
        eye3250:String,
        includeControl3250:Boolean=true
    ):Pack3250 {
        val w3250=roiBmp3250.width;val h3250=roiBmp3250.height
        require(!roiBmp3250.isRecycled&&w3250>4&&h3250>4)
        val n3250=w3250*h3250
        val rgba3250 = Mat()
        val bgr3250 = Mat()
        val channels3250 = ArrayList<Mat>()
        val blurred3250 = ArrayList<Mat>()
        val gradientsX3250 = ArrayList<Mat>()
        val gradientsY3250 = ArrayList<Mat>()
        try {
            Utils.bitmapToMat(roiBmp3250, rgba3250)
            Imgproc.cvtColor(rgba3250, bgr3250, Imgproc.COLOR_RGBA2BGR)
            // Igual que el RGB11 anterior: comprime reflejos SIN borrar color.
            val bgrBytes3250 = ByteArray(n3250 * 3)
            bgr3250.get(0, 0, bgrBytes3250)
            for (i3250 in 0 until n3250) {
                val k3250 = i3250 * 3
                val b3250 = bgrBytes3250[k3250].toInt() and 255
                val g3250 = bgrBytes3250[k3250 + 1].toInt() and 255
                val r3250 = bgrBytes3250[k3250 + 2].toInt() and 255
                val y3250 = 0.114 * b3250 + 0.587 * g3250 + 0.299 * r3250
                if (y3250 <= 200.0) continue
                val factor3250 = (200.0 + 0.30 * (y3250 - 200.0)) / y3250
                bgrBytes3250[k3250] = (b3250 * factor3250).roundToInt().coerceIn(0,255).toByte()
                bgrBytes3250[k3250+1] = (g3250 * factor3250).roundToInt().coerceIn(0,255).toByte()
                bgrBytes3250[k3250+2] = (r3250 * factor3250).roundToInt().coerceIn(0,255).toByte()
            }
            bgr3250.put(0, 0, bgrBytes3250)
            org.opencv.core.Core.split(bgr3250, channels3250)
            require(channels3250.size == 3)
            for (channel3250 in channels3250) {
                val blur3250 = Mat()
                val gx3250 = Mat()
                val gy3250 = Mat()
                Imgproc.GaussianBlur(channel3250, blur3250, Size(3.0,3.0), 0.0)
                Imgproc.Scharr(blur3250, gx3250, CvType.CV_32F, 1, 0, 1.0, 0.0)
                Imgproc.Scharr(blur3250, gy3250, CvType.CV_32F, 0, 1, 1.0, 0.0)
                blurred3250.add(blur3250)
                gradientsX3250.add(gx3250)
                gradientsY3250.add(gy3250)
            }
            val dx3250 = gradientsX3250.map { FloatArray(n3250).also { dst3250 -> it.get(0,0,dst3250) } }
            val dy3250 = gradientsY3250.map { FloatArray(n3250).also { dst3250 -> it.get(0,0,dst3250) } }
            val magnitude3250 = FloatArray(n3250)
            val orientation3250 = FloatArray(n3250)
            for (i3250 in 0 until n3250) {
                var gxx3250 = 0.0
                var gyy3250 = 0.0
                var gxy3250 = 0.0
                for (c3250 in 0..2) {
                    val x3250 = dx3250[c3250][i3250].toDouble()
                    val y3250 = dy3250[c3250][i3250].toDouble()
                    gxx3250 += x3250*x3250
                    gyy3250 += y3250*y3250
                    gxy3250 += x3250*y3250
                }
                val d3250 = gxx3250 - gyy3250
                val discriminant3250 = sqrt(max(0.0, d3250*d3250 + 4.0*gxy3250*gxy3250))
                magnitude3250[i3250] =
                    sqrt(max(0.0, 0.5*(gxx3250+gyy3250+discriminant3250))).toFloat()
                val theta3250 = Math.toDegrees(0.5*atan2(2.0*gxy3250,d3250))
                orientation3250[i3250] = (if (theta3250 < 0) theta3250+180 else theta3250).toFloat()
            }
            val ordered3250 = magnitude3250.copyOf().apply { sort() }
            val cap3250 = ordered3250[
                (ordered3250.lastIndex * 0.99).toInt().coerceIn(0,ordered3250.lastIndex)
            ].coerceAtLeast(1e-6f)
            val hs3250 = ByteArray(n3250)
            val vs3250 = ByteArray(n3250)
            val qs3250 = ByteArray(n3250)
            val scores3250 = ByteArray(n3250)
            val scoreFloat3250 = FloatArray(n3250)
            for (i3250 in 0 until n3250) {
                val q03250 = (magnitude3250[i3250].toDouble()/cap3250*255.0).coerceIn(0.0,255.0)
                val a3250 = Math.toRadians(orientation3250[i3250].toDouble())
                val hh3250 = q03250*abs(sin(a3250))
                val vv3250 = q03250*abs(cos(a3250))
                val qq3250 = sqrt(hh3250*hh3250 + vv3250*vv3250)
                val diagonal3250 = if (qq3250 > 1e-6)
                    (2.0*hh3250*vv3250/(qq3250*qq3250)).coerceIn(0.0,1.0) else 0.0
                val score3250 = qq3250*(1.0-(1.0-DIAGONAL_KEEP_3250)*diagonal3250)
                hs3250[i3250] = hh3250.roundToInt().coerceIn(0,255).toByte()
                vs3250[i3250] = vv3250.roundToInt().coerceIn(0,255).toByte()
                qs3250[i3250] = qq3250.roundToInt().coerceIn(0,255).toByte()
                scores3250[i3250] = score3250.roundToInt().coerceIn(0,255).toByte()
                scoreFloat3250[i3250] = score3250.toFloat()
            }

            // Identificacion de trazas SOLO despues de tener los cuatro scores.
            val nms3250 = FloatArray(n3250)
            for (y3250 in 1 until h3250-1) for (x3250 in 1 until w3250-1) {
                val i3250 = y3250*w3250+x3250
                val a3250 = orientation3250[i3250]
                val neighbors3250 = when {
                    a3250 < 22.5f || a3250 >= 157.5f -> intArrayOf(i3250-1,i3250+1)
                    a3250 < 67.5f -> intArrayOf(i3250-w3250-1,i3250+w3250+1)
                    a3250 < 112.5f -> intArrayOf(i3250-w3250,i3250+w3250)
                    else -> intArrayOf(i3250-w3250+1,i3250+w3250-1)
                }
                val v3250 = scoreFloat3250[i3250]
                if (v3250 > 0f && v3250 >= scoreFloat3250[neighbors3250[0]] &&
                    v3250 >= scoreFloat3250[neighbors3250[1]]) nms3250[i3250] = v3250
            }
            // Dos binarios IDENTICOS hasta NMS, con la misma Q y
            // diagonal 0.70. Sólo cambian los umbrales de histeresis.
            // 30/60 es control visual; 40/85 es fuente ACTIVA para V9.
            fun identify3250(weakLimit3250: Int, strongLimit3250: Int): ByteArray {
                val out3250 = ByteArray(n3250)
                val weak3250 = BooleanArray(n3250) { nms3250[it] >= weakLimit3250 }
                val visited3250 = BooleanArray(n3250)
                val queue3250 = IntArray(n3250)
                val component3250 = IntArray(n3250)
                var components3250 = 0
                var keptComponents3250 = 0
                for (start3250 in 0 until n3250) {
                    if (visited3250[start3250] || nms3250[start3250] < strongLimit3250) continue
                    components3250++
                    var head3250 = 0
                    var tail3250 = 1
                    var count3250 = 0
                    queue3250[0] = start3250
                    visited3250[start3250] = true
                    while (head3250 < tail3250) {
                        val p3250 = queue3250[head3250++]
                        component3250[count3250++] = p3250
                        val x3250 = p3250 % w3250
                        val y3250 = p3250 / w3250
                        for (oy3250 in -1..1) for (ox3250 in -1..1) {
                            if (ox3250 == 0 && oy3250 == 0) continue
                            val xx3250 = x3250 + ox3250
                            val yy3250 = y3250 + oy3250
                            if (xx3250 !in 0 until w3250 || yy3250 !in 0 until h3250) continue
                            val nb3250 = yy3250 * w3250 + xx3250
                            if (visited3250[nb3250] || !weak3250[nb3250]) continue
                            val delta3250 = Math.toRadians(
                                (orientation3250[p3250] - orientation3250[nb3250]).toDouble()
                            )
                            if (abs(cos(delta3250)) < ANGLE_COS_MIN_3250) continue
                            visited3250[nb3250] = true
                            queue3250[tail3250++] = nb3250
                        }
                    }
                    if (count3250 >= MIN_COMPONENT_PIXELS_3250) {
                        keptComponents3250++
                        for (k3250 in 0 until count3250)
                            out3250[component3250[k3250]] = 255.toByte()
                    }
                }
                Log.d(TAG, "RGB_HV_HYSTERESIS3250[$eye3250] " +
                    "weak=$weakLimit3250 strong=$strongLimit3250 " +
                    "components=$components3250 kept=$keptComponents3250 " +
                    "edgeNZ=${out3250.count { it.toInt() != 0 }} " +
                    "diagonalKeep=$DIAGONAL_KEEP_3250")
                return out3250
            }

            val control30_603250 =
                if (includeControl3250) identify3250(REFERENCE_WEAK_3250, REFERENCE_STRONG_3250) else byteArrayOf()
            val active40_853250 = if (includeControl3250) identify3250(WEAK_3250, STRONG_3250) else byteArrayOf()
            if (includeControl3250) {
            val removedPixels3250 = control30_603250.indices.count {
                control30_603250[it].toInt() != 0 && active40_853250[it].toInt() == 0
            }
            val addedPixels3250 = control30_603250.indices.count {
                control30_603250[it].toInt() == 0 && active40_853250[it].toInt() != 0
            }
            Log.d(TAG, "RGB_HV_BINARY_COMPARISON3250[$eye3250] " +
                "controlNZ=${control30_603250.count { it.toInt() != 0 }} " +
                "activeNZ=${active40_853250.count { it.toInt() != 0 }} " +
                "removed=$removedPixels3250 added=$addedPixels3250 " +
                "onlyChange=HYSTERESIS_THRESHOLD feedsV9=40_85")

            }

            val result3250 = Pack3250(
                w3250,h3250,hs3250,vs3250,qs3250,scores3250,
                active40_853250,control30_603250,orientation3250,cap3250,
                ByteArray(n3250){nms3250[it].roundToInt().coerceIn(0,255).toByte()}
            )
            Log.d(TAG,"RGB_HV_IDENTIFIER3250[$eye3250] " +
                "roi=${w3250}x$h3250 p99=$cap3250 " +
                "diagonalKeep=$DIAGONAL_KEEP_3250 weak=$WEAK_3250 strong=$STRONG_3250 " +
                "controlNZ=${control30_603250.count { it.toInt() != 0 }} " +
                "activeNZ=${active40_853250.count { it.toInt() != 0 }} " +
                "source=RGB_SCHARR_DIZENZO scoresBeforeIdentification=true " +
                "irisScaleAuthority=false")
            // Solo se apaga la exportacion RGB/V11; los scores y binarios
            // continuan calculandose exactamente igual para la medicion.
            if (DEBUG_SAVE_RGB_FILTER_PNG_3250) dump3250(ctx3250,eye3250,result3250)
            return result3250
        } finally {
            channels3250.forEach { it.release() }
            blurred3250.forEach { it.release() }
            gradientsX3250.forEach { it.release() }
            gradientsY3250.forEach { it.release() }
            rgba3250.release()
            bgr3250.release()
        }
    }

    private fun dump3250(ctx3250: Context, eye3250: String, p3250: Pack3250) {
        // Bloque RGB: scores sin descartar y dos binarios comparables.
        // Ningún dibujo de POLYS o de FIL entra a la galería.
        val images3250 = listOf(
            "RGB_HSCORE_$eye3250" to p3250.hScoreU83250,
            "RGB_VSCORE_$eye3250" to p3250.vScoreU83250,
            "RGB_QSCORE_$eye3250" to p3250.qScoreU83250,
            "RGB_DIAGONAL_WEIGHTED_$eye3250" to p3250.weightedScoreU83250,
            "RGB_BINARIO_CONTROL_30_60_$eye3250" to p3250.control30_60U83250,
            "RGB_BINARIO_ACTIVO_40_85_$eye3250" to p3250.identifiedEdgeU83250
        )
        val stamp3250 = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date())
        for ((name3250, arr3250) in images3250) {
            val pixels3250 = IntArray(arr3250.size) { i3250 ->
                val v3250 = arr3250[i3250].toInt() and 255
                Color.rgb(v3250,v3250,v3250)
            }
            val bmp3250 = Bitmap.createBitmap(
                pixels3250,p3250.width3250,p3250.height3250,Bitmap.Config.ARGB_8888
            )
            try {
                val values3250 = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME,"${name3250}_3250_$stamp3250.png")
                    put(MediaStore.Images.Media.MIME_TYPE,"image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/medirDNP")
                    put(MediaStore.Images.Media.IS_PENDING,1)
                }
                val resolver3250 = ctx3250.contentResolver
                val uri3250 = resolver3250.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values3250
                ) ?: continue
                try {
                    resolver3250.openOutputStream(uri3250)?.use { stream3250 ->
                        bmp3250.compress(Bitmap.CompressFormat.PNG,100,stream3250)
                    }
                    resolver3250.update(uri3250,ContentValues().apply {
                        put(MediaStore.Images.Media.IS_PENDING,0)
                    },null,null)
                } catch (t3250: Throwable) {
                    Log.w(TAG,"RGB_HV_DUMP_FAIL3250[$eye3250] $name3250",t3250)
                    resolver3250.delete(uri3250,null,null)
                }
            } finally { bmp3250.recycle() }
        }
    }
}

