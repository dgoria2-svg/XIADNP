package com.dg.precaldnp.facepipeline.seed

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint

object FramePrior3250 {

    data class Input3250(
        val eye3250: String,
        val roiBitmap3250: Bitmap
    )

    data class Result3250(
        val ok3250: Boolean,
        val reason3250: String,
        val frameMaskU83250: ByteArray?,
        val frameOverlay3250: Bitmap?
    )

    fun build3250(input3250: Input3250): Result3250 {
        val roi3250 = input3250.roiBitmap3250

        if (roi3250.width <= 0 || roi3250.height <= 0) {
            return Result3250(
                ok3250 = false,
                reason3250 = "bad_roi_size",
                frameMaskU83250 = null,
                frameOverlay3250 = null
            )
        }

        // Fase 1: todavía sin modelo.
        // Sólo devuelve overlay vacío para probar cableado/dump.
        val overlay3250 = roi3250.copy(Bitmap.Config.ARGB_8888, true)
        val canvas3250 = Canvas(overlay3250)

        val paint3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(120, 255, 0, 0)
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }

        canvas3250.drawRect(
            1f,
            1f,
            roi3250.width - 2f,
            roi3250.height - 2f,
            paint3250
        )

        val emptyMask3250 =
            ByteArray(roi3250.width * roi3250.height)

        return Result3250(
            ok3250 = true,
            reason3250 = "stub_no_model_yet",
            frameMaskU83250 = emptyMask3250,
            frameOverlay3250 = overlay3250
        )
    }
}