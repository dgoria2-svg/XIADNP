package com.dg.precaldnp.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.provider.MediaStore
import android.util.Log
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Auditoria V9 por ojo, estrictamente X:
 * fondo = FOTO ORIGINAL del ROI; V8 = AZUL; V9 = VERDE.
 * Dos verticales por selector: izquierda y derecha. Nada de polilineas,
 * FIL, pupila, radial, scores ni transformaciones posteriores V10.
 */
object DnpV9XWallAudit3250 {
    private const val TAG = "DnpV9XWallAudit3250"

    fun dump3250(
        ctx3250: Context,
        photo3250: Bitmap,
        roi3250: Rect,
        eye3250: String,
        v8Left3250: Float?,
        v8Right3250: Float?,
        v9Left3250: Float?,
        v9Right3250: Float?,
        v9Reason3250: String
    ) {
        if (roi3250.width() < 2 || roi3250.height() < 2 ||
            roi3250.left < 0 || roi3250.top < 0 ||
            roi3250.right > photo3250.width || roi3250.bottom > photo3250.height) return
        val crop3250 = Bitmap.createBitmap(
            photo3250, roi3250.left, roi3250.top, roi3250.width(), roi3250.height()
        )
        val output3250 = crop3250.copy(Bitmap.Config.ARGB_8888, true)
        crop3250.recycle()
        try {
            val canvas3250 = Canvas(output3250)
            val blue3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(20, 110, 255)
                strokeWidth = 5f
                style = Paint.Style.STROKE
            }
            val green3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(0, 255, 55)
                strokeWidth = 2.5f
                style = Paint.Style.STROKE
            }
            fun drawVertical3250(x3250: Float?, paint3250: Paint) {
                if (x3250 == null || !x3250.isFinite() ||
                    x3250 < 0f || x3250 >= roi3250.width().toFloat()) return
                canvas3250.drawLine(
                    x3250, 0f, x3250, (roi3250.height()-1).toFloat(), paint3250
                )
            }
            // V8 ancho primero, luego V9 fino: si coinciden, se ven ambos.
            drawVertical3250(v8Left3250, blue3250)
            drawVertical3250(v8Right3250, blue3250)
            drawVertical3250(v9Left3250, green3250)
            drawVertical3250(v9Right3250, green3250)
            val paint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 13f
                style = Paint.Style.FILL
            }
            val labelBg3250 = Paint().apply { color = 0xCC000000.toInt() }
            canvas3250.drawRect(0f, 0f, roi3250.width().toFloat(), 62f, labelBg3250)
            fun s3250(x3250: Float?): String =
                if (x3250 != null && x3250.isFinite())
                    String.format(Locale.US, "%.1f", x3250) else "--"
            val dl3250 = if(v8Left3250 != null && v9Left3250 != null)
                v9Left3250 - v8Left3250 else Float.NaN
            val dr3250 = if(v8Right3250 != null && v9Right3250 != null)
                v9Right3250 - v8Right3250 else Float.NaN
            canvas3250.drawText("V9 X PAREDES  $eye3250", 7f, 15f, paint3250)
            paint3250.color = blue3250.color
            canvas3250.drawText(
                "V8   X izq=${s3250(v8Left3250)}  der=${s3250(v8Right3250)}",
                7f, 30f, paint3250
            )
            paint3250.color = green3250.color
            canvas3250.drawText(
                "V9   X izq=${s3250(v9Left3250)}  der=${s3250(v9Right3250)}",
                7f, 45f, paint3250
            )
            paint3250.color = Color.WHITE
            canvas3250.drawText(
                "Delta izq=${s3250(dl3250)}px der=${s3250(dr3250)}px",
                7f, 60f, paint3250
            )

            val filename3250 = "V9_X_PAREDES_${eye3250}_3250_" +
                SimpleDateFormat("yyyyMMdd_HHmmss_SSS",Locale.US).format(Date()) + ".png"
            val resolver3250 = ctx3250.contentResolver
            val values3250 = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, filename3250)
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/medirDNP")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri3250 = resolver3250.insert(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values3250
            ) ?: return
            try {
                resolver3250.openOutputStream(uri3250)?.use { stream3250 ->
                    check(output3250.compress(Bitmap.CompressFormat.PNG,100,stream3250))
                } ?: error("no output stream")
                resolver3250.update(uri3250,ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING,0)
                },null,null)
            } catch (e3250: Throwable) {
                resolver3250.delete(uri3250,null,null)
                throw e3250
            }
            Log.d(TAG, "V9_X_WALLS_ONLY3250[$eye3250] " +
                "v8Left=$v8Left3250 v8Right=$v8Right3250 " +
                "v9Left=$v9Left3250 v9Right=$v9Right3250 " +
                "deltaLeft=$dl3250 deltaRight=$dr3250 " +
                "v9Reason=$v9Reason3250 binarySource=RGB_HV_40_85 " +
                "noPolylines=true filename=$filename3250")
        } catch (error3250: Throwable) {
            Log.e(TAG, "V9_X_WALLS_AUDIT_FAIL3250[$eye3250]",error3250)
        } finally {
            output3250.recycle()
        }
    }
}
