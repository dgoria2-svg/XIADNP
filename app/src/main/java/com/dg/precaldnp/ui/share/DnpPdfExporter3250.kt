package com.dg.precaldnp.ui.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.dg.precaldnp.R
import com.dg.precaldnp.model.MeasurementResult
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale

object DnpPdfExporter3250 {

    private const val PAGE_W_3250 = 595
    private const val PAGE_H_3250 = 842

    fun create3250(
        ctx3250: Context,
        result3250: MeasurementResult,
        orderId3250: String?,
        imageUri3250: Uri?
    ): File? {
        val safeOrder3250 =
            orderId3250
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.replace(Regex("[^A-Za-z0-9_-]"), "_")
                ?: "DNP"

        val dir3250 =
            File(ctx3250.cacheDir, "dnp_share_3250").apply {
                mkdirs()
            }

        val file3250 =
            File(
                dir3250,
                "${safeOrder3250}_DNP.pdf"
            )

        val pdf3250 = PdfDocument()

        return try {
            val pageInfo3250 =
                PdfDocument.PageInfo.Builder(
                    PAGE_W_3250,
                    PAGE_H_3250,
                    1
                ).create()

            val page3250 = pdf3250.startPage(pageInfo3250)
            val canvas3250 = page3250.canvas

            drawPage3250(
                ctx3250 = ctx3250,
                canvas3250 = canvas3250,
                result3250 = result3250,
                orderId3250 = orderId3250,
                imageUri3250 = imageUri3250
            )

            pdf3250.finishPage(page3250)

            FileOutputStream(file3250).use { out3250 ->
                pdf3250.writeTo(out3250)
            }

            file3250

        } catch (_: Throwable) {
            runCatching { file3250.delete() }
            null

        } finally {
            runCatching { pdf3250.close() }
        }
    }

    private fun drawPage3250(
        ctx3250: Context,
        canvas3250: Canvas,
        result3250: MeasurementResult,
        orderId3250: String?,
        imageUri3250: Uri?
    ) {
        canvas3250.drawColor(Color.WHITE)

        val paintTitle3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(19, 30, 71)
                textSize = 22f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }

        val paintSubtitle3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(83, 91, 117)
                textSize = 10f
            }

        val paintSection3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(19, 30, 71)
                textSize = 11f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }

        val paintLabel3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(92, 98, 115)
                textSize = 9f
            }

        val paintValue3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(20, 24, 34)
                textSize = 13f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }

        val paintCard3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(247, 248, 251)
                style = Paint.Style.FILL
            }

        val paintLine3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(224, 227, 234)
                strokeWidth = 1f
            }

        val logo3250 =
            BitmapFactory.decodeResource(
                ctx3250.resources,
                R.drawable.iconoprecal
            )

        logo3250?.let {
            val dst3250 =
                RectF(
                    34f,
                    30f,
                    98f,
                    94f
                )
            canvas3250.drawBitmap(
                it,
                null,
                dst3250,
                null
            )
        }

        canvas3250.drawText(
            ctx3250.getString(R.string.app_name),
            116f,
            55f,
            paintTitle3250
        )

        canvas3250.drawText(
            ctx3250.getString(R.string.pdf_title),
            116f,
            75f,
            paintSubtitle3250
        )

        val jobLabel3250 =
            ctx3250.getString(R.string.pdf_job_number)

        val jobValue3250 =
            orderId3250
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: "-"

        paintLabel3250.textAlign = Paint.Align.RIGHT
        canvas3250.drawText(
            jobLabel3250,
            558f,
            50f,
            paintLabel3250
        )
        paintValue3250.textAlign = Paint.Align.RIGHT
        canvas3250.drawText(
            jobValue3250,
            558f,
            70f,
            paintValue3250
        )
        paintLabel3250.textAlign = Paint.Align.LEFT
        paintValue3250.textAlign = Paint.Align.LEFT

        canvas3250.drawLine(
            34f,
            108f,
            561f,
            108f,
            paintLine3250
        )

        val image3250 =
            imageUri3250
                ?.let {
                    loadBitmap3250(
                        ctx3250,
                        it
                    )
                }

        val imageBox3250 =
            RectF(
                34f,
                126f,
                561f,
                395f
            )

        if (image3250 != null) {
            drawCenterCrop3250(
                canvas3250,
                image3250,
                imageBox3250
            )
        } else {
            canvas3250.drawRoundRect(
                imageBox3250,
                10f,
                10f,
                paintCard3250
            )
        }

        val cardGap3250 = 12f
        val cardW3250 =
            (
                561f -
                34f -
                cardGap3250
            ) / 2f

        val leftX3250 = 34f
        val rightX3250 = leftX3250 + cardW3250 + cardGap3250
        val top3250 = 414f
        val cardH3250 = 176f

        drawCard3250(
            ctx3250 = ctx3250,
            canvas3250 = canvas3250,
            box3250 = RectF(
                leftX3250,
                top3250,
                leftX3250 + cardW3250,
                top3250 + cardH3250
            ),
            title3250 = ctx3250.getString(R.string.pdf_section_frame),
            rows3250 = listOf(
                ctx3250.getString(R.string.pdf_frame_width) to mm3250(
                    prefer3250(
                        result3250.filHboxMm3250,
                        result3250.anchoMm
                    )
                ),
                ctx3250.getString(R.string.pdf_frame_height) to mm3250(
                    prefer3250(
                        result3250.filVboxMm3250,
                        result3250.altoMm
                    )
                ),
                ctx3250.getString(R.string.pdf_frame_diagonal) to mm3250(
                    prefer3250(
                        result3250.filEyeSizeMm3250,
                        result3250.diagMayorMm
                    )
                ),
                ctx3250.getString(R.string.pdf_bridge) to mm3250(
                    prefer3250(
                        result3250.puenteOmaMm3250,
                        result3250.puenteMm
                    )
                )
            ),
            sectionPaint3250 = paintSection3250,
            labelPaint3250 = paintLabel3250,
            valuePaint3250 = paintValue3250,
            cardPaint3250 = paintCard3250
        )

        drawCard3250(
            ctx3250 = ctx3250,
            canvas3250 = canvas3250,
            box3250 = RectF(
                rightX3250,
                top3250,
                rightX3250 + cardW3250,
                top3250 + cardH3250
            ),
            title3250 = ctx3250.getString(R.string.pdf_section_facial),
            rows3250 = listOf(
                ctx3250.getString(R.string.pdf_dnp_total) to mm3250(
                    dnpTotal3250(result3250)
                ),
                ctx3250.getString(R.string.pdf_dnp_od) to mm3250(
                    result3250.dnpOdMm
                ),
                ctx3250.getString(R.string.pdf_dnp_oi) to mm3250(
                    result3250.dnpOiMm
                ),
                ctx3250.getString(R.string.pdf_bridge_dnp) to mm3250(
                    result3250.puenteDnpMm3250
                )
            ),
            sectionPaint3250 = paintSection3250,
            labelPaint3250 = paintLabel3250,
            valuePaint3250 = paintValue3250,
            cardPaint3250 = paintCard3250
        )

        val bottomTop3250 = 604f
        val bottomH3250 = 130f

        drawCard3250(
            ctx3250 = ctx3250,
            canvas3250 = canvas3250,
            box3250 = RectF(
                leftX3250,
                bottomTop3250,
                leftX3250 + cardW3250,
                bottomTop3250 + bottomH3250
            ),
            title3250 = ctx3250.getString(R.string.pdf_section_heights),
            rows3250 = listOf(
                ctx3250.getString(R.string.pdf_height_od) to mm3250(
                    result3250.altOdMm
                ),
                ctx3250.getString(R.string.pdf_height_oi) to mm3250(
                    result3250.altOiMm
                )
            ),
            sectionPaint3250 = paintSection3250,
            labelPaint3250 = paintLabel3250,
            valuePaint3250 = paintValue3250,
            cardPaint3250 = paintCard3250
        )

        drawCard3250(
            ctx3250 = ctx3250,
            canvas3250 = canvas3250,
            box3250 = RectF(
                rightX3250,
                bottomTop3250,
                rightX3250 + cardW3250,
                bottomTop3250 + bottomH3250
            ),
            title3250 = ctx3250.getString(R.string.pdf_section_diameter),
            rows3250 = listOf(
                ctx3250.getString(R.string.pdf_diam_od) to mm3250(
                    result3250.diamUtilOdMm
                ),
                ctx3250.getString(R.string.pdf_diam_oi) to mm3250(
                    result3250.diamUtilOiMm
                )
            ),
            sectionPaint3250 = paintSection3250,
            labelPaint3250 = paintLabel3250,
            valuePaint3250 = paintValue3250,
            cardPaint3250 = paintCard3250
        )

        paintSubtitle3250.textAlign = Paint.Align.CENTER
        canvas3250.drawText(
            ctx3250.getString(R.string.pdf_footer),
            PAGE_W_3250 / 2f,
            795f,
            paintSubtitle3250
        )
        paintSubtitle3250.textAlign = Paint.Align.LEFT

        image3250?.recycle()
        logo3250?.recycle()
    }

    private fun drawCard3250(
        ctx3250: Context,
        canvas3250: Canvas,
        box3250: RectF,
        title3250: String,
        rows3250: List<Pair<String, String>>,
        sectionPaint3250: Paint,
        labelPaint3250: Paint,
        valuePaint3250: Paint,
        cardPaint3250: Paint
    ) {
        canvas3250.drawRoundRect(
            box3250,
            12f,
            12f,
            cardPaint3250
        )

        canvas3250.drawText(
            title3250,
            box3250.left + 16f,
            box3250.top + 24f,
            sectionPaint3250
        )

        var y3250 = box3250.top + 55f

        rows3250.forEach { (label3250, value3250) ->
            canvas3250.drawText(
                label3250,
                box3250.left + 16f,
                y3250,
                labelPaint3250
            )

            valuePaint3250.textAlign = Paint.Align.RIGHT
            canvas3250.drawText(
                value3250,
                box3250.right - 16f,
                y3250,
                valuePaint3250
            )
            valuePaint3250.textAlign = Paint.Align.LEFT

            y3250 += 30f
        }
    }

    private fun drawCenterCrop3250(
        canvas3250: Canvas,
        bitmap3250: Bitmap,
        dst3250: RectF
    ) {
        val srcW3250 = bitmap3250.width.toFloat()
        val srcH3250 = bitmap3250.height.toFloat()

        if (
            srcW3250 <= 0f ||
            srcH3250 <= 0f
        ) {
            return
        }

        val dstRatio3250 =
            dst3250.width() / dst3250.height()

        val srcRatio3250 =
            srcW3250 / srcH3250

        val src3250 =
            if (srcRatio3250 > dstRatio3250) {
                val cropW3250 =
                    srcH3250 * dstRatio3250
                val left3250 =
                    (srcW3250 - cropW3250) * 0.5f

                android.graphics.Rect(
                    left3250.toInt(),
                    0,
                    (left3250 + cropW3250).toInt(),
                    bitmap3250.height
                )
            } else {
                val cropH3250 =
                    srcW3250 / dstRatio3250
                val top3250 =
                    (srcH3250 - cropH3250) * 0.5f

                android.graphics.Rect(
                    0,
                    top3250.toInt(),
                    bitmap3250.width,
                    (top3250 + cropH3250).toInt()
                )
            }

        canvas3250.drawBitmap(
            bitmap3250,
            src3250,
            dst3250,
            null
        )
    }

    private fun loadBitmap3250(
        ctx3250: Context,
        uri3250: Uri
    ): Bitmap? {
        return try {
            when (uri3250.scheme) {
                "content" ->
                    ctx3250
                        .contentResolver
                        .openInputStream(uri3250)
                        ?.use(BitmapFactory::decodeStream)

                "file", null ->
                    uri3250.path
                        ?.let(::File)
                        ?.takeIf(File::exists)
                        ?.let { file3250 ->
                            FileInputStream(file3250)
                                .use(BitmapFactory::decodeStream)
                        }

                else ->
                    null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun dnpTotal3250(
        result3250: MeasurementResult
    ): Double {
        return if (
            result3250.dnpOdMm.isFinite() &&
            result3250.dnpOiMm.isFinite()
        ) {
            result3250.dnpOdMm +
                result3250.dnpOiMm
        } else {
            Double.NaN
        }
    }

    private fun prefer3250(
        primary3250: Double,
        fallback3250: Double
    ): Double =
        if (primary3250.isFinite()) {
            primary3250
        } else {
            fallback3250
        }

    private fun mm3250(
        value3250: Double
    ): String =
        if (value3250.isFinite()) {
            String.format(
                Locale.US,
                "%.2f mm",
                value3250
            )
        } else {
            "-"
        }
}
