package com.dg.precaldnp.ui.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.util.Log
import com.dg.precaldnp.R
import com.dg.precaldnp.model.MeasurementResult
import com.dg.precaldnp.vision.DnpMeasurementResult3250
import com.dg.precaldnp.vision.FilContourBuilder3250
import com.dg.precaldnp.vision.IrisDnpLandmarker3250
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
        imageUri3250: Uri?,
        flatFilText3250: String?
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
                imageUri3250 = imageUri3250,
                flatFilText3250 = flatFilText3250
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
        imageUri3250: Uri?,
        flatFilText3250: String?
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

        /*
         * Autoridad pupilar del PDF:
         * volver a consultar MediaPipe sobre la captura ORIGINAL.
         * No reconstruimos X de pupila desde el FIL.
         */
        val irisForPdf3250 =
            result3250.originalPath
                .takeIf { it.isNotBlank() }
                ?.let { originalPath3250 ->
                    Uri.parse(
                        originalPath3250
                    )
                }
                ?.let { originalUri3250 ->
                    loadBitmap3250(
                        ctx3250,
                        originalUri3250
                    )
                }
                ?.let { originalBmp3250 ->
                    try {
                        IrisDnpLandmarker3250(
                            ctx3250
                        ).use { landmarker3250 ->
                            landmarker3250.estimateDnp(
                                bitmap = originalBmp3250,
                                timestampMs = System.currentTimeMillis(),
                                pxPerMmOverride3250 = null
                            )
                        }
                    } catch (t3250: Throwable) {
                        Log.w(
                            "DnpPdfExporter3250",
                            "PDF_IRIS_AUTHORITY3250 failed=${t3250.javaClass.simpleName}:${t3250.message}"
                        )
                        null
                    } finally {
                        if (originalBmp3250 !== image3250) {
                            runCatching {
                                originalBmp3250.recycle()
                            }
                        }
                    }
                }

        val imageBox3250 =
            RectF(
                34f,
                126f,
                561f,
                285f
            )

        if (image3250 != null) {
            drawFitCenter3250(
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

        val filProjectionBox3250 =
            RectF(
                34f,
                299f,
                561f,
                507f
            )

        drawFilProjection3250(
            ctx3250 = ctx3250,
            canvas3250 = canvas3250,
            box3250 = filProjectionBox3250,
            result3250 = result3250,
            flatFilText3250 = flatFilText3250,
            irisForPdf3250 = irisForPdf3250,
            cardPaint3250 = paintCard3250,
            sectionPaint3250 = paintSection3250,
            labelPaint3250 = paintLabel3250
        )

        val cardGap3250 = 12f
        val cardW3250 =
            (
                561f -
                34f -
                cardGap3250
            ) / 2f

        val leftX3250 = 34f
        val rightX3250 = leftX3250 + cardW3250 + cardGap3250
        val top3250 = 519f
        val cardH3250 = 127f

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

        val bottomTop3250 = 658f
        val bottomH3250 = 90f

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

    private fun drawFilProjection3250(
        ctx3250: Context,
        canvas3250: Canvas,
        box3250: RectF,
        result3250: MeasurementResult,
        flatFilText3250: String?,
        irisForPdf3250: DnpMeasurementResult3250?,
        cardPaint3250: Paint,
        sectionPaint3250: Paint,
        labelPaint3250: Paint
    ) {
        canvas3250.drawRoundRect(
            box3250,
            12f,
            12f,
            cardPaint3250
        )

        canvas3250.drawText(
            ctx3250.getString(
                R.string.pdf_section_fil_projection
            ),
            box3250.left + 16f,
            box3250.top + 20f,
            sectionPaint3250
        )

        labelPaint3250.textAlign =
            Paint.Align.RIGHT

        canvas3250.drawText(
            ctx3250.getString(
                R.string.pdf_fil_scale_note
            ),
            box3250.right - 16f,
            box3250.top + 20f,
            labelPaint3250
        )

        labelPaint3250.textAlign =
            Paint.Align.LEFT

        val contours3250 =
            flatFilText3250
                ?.takeIf {
                    it.isNotBlank()
                }
                ?.let { text3250 ->
                    runCatching {
                        FilContourBuilder3250
                            .buildOdOiFromFilTextAsIs3250(
                                text3250
                            )
                    }.getOrNull()
                }
                ?: return

        val od3250 =
            contours3250.od

        val oi3250 =
            contours3250.oi

        val bridgeMm3250 =
            prefer3250(
                result3250.puenteOmaMm3250,
                result3250.puenteMm
            )
                .takeIf {
                    it.isFinite() &&
                        it >= 0.0
                }
                ?: 0.0

        /*
         * Plantilla física normalizada vista de frente:
         * OD a la izquierda, OI a la derecha.
         * Los dos aros están en la misma línea horizontal.
         * La separación entre las cajas nasales es el puente real.
         */
        val odTxMm3250 =
            -bridgeMm3250 * 0.5 -
                od3250.maxX

        val oiTxMm3250 =
            bridgeMm3250 * 0.5 -
                oi3250.minX

        val centerYLocalMm3250 =
            od3250.bboxCenterMm.y.toDouble()

        val tyMm3250 =
            -centerYLocalMm3250

        /*
         * X pupilar oficial para la proyección:
         * IrisDnpLandmarker entrega los iris ordenados visualmente
         * izquierda -> derecha. En la foto frontal:
         * visual izquierda = OD, visual derecha = OI.
         */
        fun midXAtIrisY3250(
            yPx3250: Float
        ): Float? {
            val a3250 =
                irisForPdf3250?.midlineApx

            val b3250 =
                irisForPdf3250?.midlineBpx

            if (
                a3250 != null &&
                b3250 != null
            ) {
                val dy3250 =
                    b3250.y -
                        a3250.y

                return if (
                    kotlin.math.abs(
                        dy3250
                    ) <
                    1e-3f
                ) {
                    (
                        a3250.x +
                            b3250.x
                        ) *
                        0.5f
                } else {
                    val t3250 =
                        (
                            yPx3250 -
                                a3250.y
                            ) /
                            dy3250

                    a3250.x +
                        t3250 *
                        (
                            b3250.x -
                                a3250.x
                            )
                }
            }

            return irisForPdf3250
                ?.midlineXpx
                ?.takeIf {
                    it.isFinite()
                }
        }

        fun landmarkDnpMm3250(
            pupilPx3250: PointF?,
            pxPerMm3250: Double
        ): Double? {
            val pupil3250 =
                pupilPx3250
                    ?: return null

            if (
                !pupil3250.x.isFinite() ||
                !pupil3250.y.isFinite() ||
                !pxPerMm3250.isFinite() ||
                pxPerMm3250 <=
                1e-6
            ) {
                return null
            }

            val midX3250 =
                midXAtIrisY3250(
                    pupil3250.y
                )
                    ?: return null

            return (
                kotlin.math.abs(
                    pupil3250.x -
                        midX3250
                ) /
                    pxPerMm3250
                )
                .takeIf {
                    it.isFinite() &&
                        it > 0.0
                }
        }

        val landmarkOdDnpMm3250 =
            landmarkDnpMm3250(
                irisForPdf3250
                    ?.leftIrisCenterPx,
                result3250
                    .pxPerMmOd3250
            )

        val landmarkOiDnpMm3250 =
            landmarkDnpMm3250(
                irisForPdf3250
                    ?.rightIrisCenterPx,
                result3250
                    .pxPerMmOi3250
            )

        Log.d(
            "DnpPdfExporter3250",
            "PDF_IRIS_AUTHORITY3250 " +
                "ok=${irisForPdf3250 != null} " +
                "odLandmarkDnp=${landmarkOdDnpMm3250 ?: Double.NaN} " +
                "oiLandmarkDnp=${landmarkOiDnpMm3250 ?: Double.NaN} " +
                "odMetricDnp=${result3250.dnpOdMm} " +
                "oiMetricDnp=${result3250.dnpOiMm}"
        )

        val ptPerMm3250 =
            72.0 / 25.4

        val originXPt3250 =
            box3250.centerX().toDouble()

        val originYPt3250 =
            (
                box3250.top +
                    113f
                ).toDouble()

        fun map3250(
            xMm3250: Double,
            yMm3250: Double
        ): PointF =
            PointF(
                (
                    originXPt3250 +
                        xMm3250 * ptPerMm3250
                    ).toFloat(),
                (
                    originYPt3250 -
                        yMm3250 * ptPerMm3250
                    ).toFloat()
            )

        val paintFil3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color =
                    Color.rgb(
                        19,
                        30,
                        71
                    )
                style =
                    Paint.Style.STROKE
                strokeWidth =
                    1.35f
            }

        val paintMeasure3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color =
                    Color.rgb(
                        255,
                        152,
                        0
                    )
                style =
                    Paint.Style.STROKE
                strokeWidth =
                    1.15f
            }

        val paintPupil3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color =
                    Color.rgb(
                        0,
                        188,
                        212
                    )
                style =
                    Paint.Style.FILL
            }

        val paintGuide3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color =
                    Color.rgb(
                        0,
                        188,
                        212
                    )
                style =
                    Paint.Style.STROKE
                strokeWidth =
                    0.9f
            }

        val paintText3250 =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color =
                    Color.rgb(
                        64,
                        70,
                        88
                    )
                textSize =
                    6.7f
            }

        fun drawContour3250(
            pts3250: List<PointF>,
            txMm3250: Double
        ) {
            if (pts3250.size < 2) return

            val path3250 =
                Path()

            pts3250.forEachIndexed {
                    index3250,
                    p3250 ->

                val mapped3250 =
                    map3250(
                        p3250.x.toDouble() +
                            txMm3250,
                        p3250.y.toDouble() +
                            tyMm3250
                    )

                if (index3250 == 0) {
                    path3250.moveTo(
                        mapped3250.x,
                        mapped3250.y
                    )
                } else {
                    path3250.lineTo(
                        mapped3250.x,
                        mapped3250.y
                    )
                }
            }

            path3250.close()

            canvas3250.drawPath(
                path3250,
                paintFil3250
            )
        }

        drawContour3250(
            oi3250.ptsMm,
            oiTxMm3250
        )

        drawContour3250(
            od3250.ptsMm,
            odTxMm3250
        )

        /*
         * Puente: exactamente entre el borde nasal de ambas cajas.
         */
        val bridgeY3250 =
            0.0

        val bridgeLeft3250 =
            map3250(
                -bridgeMm3250 * 0.5,
                bridgeY3250
            )

        val bridgeRight3250 =
            map3250(
                bridgeMm3250 * 0.5,
                bridgeY3250
            )

        canvas3250.drawLine(
            bridgeLeft3250.x,
            bridgeLeft3250.y,
            bridgeRight3250.x,
            bridgeRight3250.y,
            paintMeasure3250
        )

        val tickPt3250 =
            (
                1.5 *
                    ptPerMm3250
                ).toFloat()

        canvas3250.drawLine(
            bridgeLeft3250.x,
            bridgeLeft3250.y -
                tickPt3250,
            bridgeLeft3250.x,
            bridgeLeft3250.y +
                tickPt3250,
            paintMeasure3250
        )

        canvas3250.drawLine(
            bridgeRight3250.x,
            bridgeRight3250.y -
                tickPt3250,
            bridgeRight3250.x,
            bridgeRight3250.y +
                tickPt3250,
            paintMeasure3250
        )

        if (bridgeMm3250.isFinite()) {
            val bridgeText3250 =
                ctx3250.getString(
                    R.string.pdf_bridge
                ) +
                    " " +
                    mm3250(
                        bridgeMm3250
                    )

            paintText3250.textAlign =
                Paint.Align.CENTER

            canvas3250.drawText(
                bridgeText3250,
                (
                    bridgeLeft3250.x +
                        bridgeRight3250.x
                    ) * 0.5f,
                bridgeLeft3250.y -
                    5f,
                paintText3250
            )

            paintText3250.textAlign =
                Paint.Align.LEFT
        }

        /*
         * Línea central del armazón.
         */
        val centerTop3250 =
            map3250(
                0.0,
                25.0
            )

        val centerBottom3250 =
            map3250(
                0.0,
                -25.0
            )

        canvas3250.drawLine(
            centerTop3250.x,
            centerTop3250.y,
            centerBottom3250.x,
            centerBottom3250.y,
            paintGuide3250
        )

        fun bottomAtX3250(
            pts3250: List<PointF>,
            xLocalMm3250: Double
        ): Double? {
            if (pts3250.size < 2) return null

            var bestBottom3250 =
                Double.POSITIVE_INFINITY

            for (i3250 in pts3250.indices) {
                val a3250 =
                    pts3250[i3250]

                val b3250 =
                    pts3250[
                        (i3250 + 1) %
                            pts3250.size
                    ]

                val ax3250 =
                    a3250.x.toDouble()

                val bx3250 =
                    b3250.x.toDouble()

                if (
                    xLocalMm3250 <
                        minOf(
                            ax3250,
                            bx3250
                        ) ||
                    xLocalMm3250 >
                        maxOf(
                            ax3250,
                            bx3250
                        )
                ) {
                    continue
                }

                val dx3250 =
                    bx3250 -
                        ax3250

                val y3250 =
                    if (
                        kotlin.math.abs(
                            dx3250
                        ) <
                        1e-9
                    ) {
                        minOf(
                            a3250.y.toDouble(),
                            b3250.y.toDouble()
                        )
                    } else {
                        val t3250 =
                            (
                                xLocalMm3250 -
                                    ax3250
                                ) /
                                dx3250

                        a3250.y.toDouble() +
                            t3250 *
                            (
                                b3250.y.toDouble() -
                                    a3250.y.toDouble()
                                )
                    }

                if (
                    y3250.isFinite() &&
                    y3250 <
                        bestBottom3250
                ) {
                    bestBottom3250 =
                        y3250
                }
            }

            return bestBottom3250
                .takeIf {
                    it.isFinite()
                }
        }

        fun drawEyeMeasures3250(
            isOd3250: Boolean,
            contour3250: FilContourBuilder3250.ContourMm3250,
            txMm3250: Double,
            dnpMm3250: Double,
            landmarkDnpMm3250: Double?,
            heightMm3250: Double,
            diamMm3250: Double
        ) {
            if (!dnpMm3250.isFinite()) return

            /*
             * NO reconstruir la X pupilar desde el FIL:
             * primero landmark oficial; sólo fallback a la DNP ya medida.
             */
            val dnpForCenterMm3250 =
                landmarkDnpMm3250
                    ?.takeIf {
                        it.isFinite() &&
                            it > 0.0
                    }
                    ?: dnpMm3250

            val pupilXGlobalMm3250 =
                if (isOd3250) {
                    -dnpForCenterMm3250
                } else {
                    dnpForCenterMm3250
                }

            /*
             * La altura 3250 fue medida contra finalBottom*Ypx:
             * es decir, contra el BOTTOM global del FIL colocado,
             * no contra la intersección vertical del contorno en pupilX.
             *
             * Por eso el PDF debe usar minY del FIL normalizado.
             * Usar bottomAtX() movía artificialmente la pupila y podía
             * hacer que el círculo Ø útil pisara el FIL.
             */
            val bottomGlobalMm3250 =
                contour3250.minY +
                    tyMm3250

            val pupilYGlobalMm3250 =
                if (heightMm3250.isFinite()) {
                    bottomGlobalMm3250 +
                        heightMm3250
                } else {
                    0.0
                }

            val pupilPt3250 =
                map3250(
                    pupilXGlobalMm3250,
                    pupilYGlobalMm3250
                )

            val bottomPt3250 =
                map3250(
                    pupilXGlobalMm3250,
                    bottomGlobalMm3250
                )

            canvas3250.drawCircle(
                pupilPt3250.x,
                pupilPt3250.y,
                2.2f,
                paintPupil3250
            )

            /*
             * DNP monocular desde la línea central.
             */
            val dnpOrigin3250 =
                map3250(
                    0.0,
                    pupilYGlobalMm3250
                )

            canvas3250.drawLine(
                dnpOrigin3250.x,
                dnpOrigin3250.y,
                pupilPt3250.x,
                pupilPt3250.y,
                paintGuide3250
            )

            val dnpLabel3250 =
                ctx3250.getString(
                    if (isOd3250) {
                        R.string.pdf_dnp_od
                    } else {
                        R.string.pdf_dnp_oi
                    }
                ) +
                    " " +
                    mm3250(
                        dnpMm3250
                    )

            paintText3250.textAlign =
                Paint.Align.CENTER

            canvas3250.drawText(
                dnpLabel3250,
                (
                    dnpOrigin3250.x +
                        pupilPt3250.x
                    ) * 0.5f,
                pupilPt3250.y -
                    4f,
                paintText3250
            )

            if (heightMm3250.isFinite()) {
                canvas3250.drawLine(
                    pupilPt3250.x,
                    pupilPt3250.y,
                    bottomPt3250.x,
                    bottomPt3250.y,
                    paintMeasure3250
                )

                val heightLabel3250 =
                    ctx3250.getString(
                        if (isOd3250) {
                            R.string.pdf_height_od
                        } else {
                            R.string.pdf_height_oi
                        }
                    ) +
                        " " +
                        mm3250(
                            heightMm3250
                        )

                paintText3250.textAlign =
                    if (isOd3250) {
                        Paint.Align.LEFT
                    } else {
                        Paint.Align.RIGHT
                    }

                canvas3250.drawText(
                    heightLabel3250,
                    pupilPt3250.x +
                        if (isOd3250) {
                            4f
                        } else {
                            -4f
                        },
                    (
                        pupilPt3250.y +
                            bottomPt3250.y
                        ) *
                        0.5f,
                    paintText3250
                )
            }

            if (
                diamMm3250.isFinite() &&
                diamMm3250 >
                    0.0
            ) {
                canvas3250.drawCircle(
                    pupilPt3250.x,
                    pupilPt3250.y,
                    (
                        diamMm3250 *
                            0.5 *
                            ptPerMm3250
                        ).toFloat(),
                    paintMeasure3250
                )

                val diamLabel3250 =
                    ctx3250.getString(
                        if (isOd3250) {
                            R.string.pdf_diam_od
                        } else {
                            R.string.pdf_diam_oi
                        }
                    ) +
                        " Ø " +
                        mm3250(
                            diamMm3250
                        )

                paintText3250.textAlign =
                    Paint.Align.CENTER

                canvas3250.drawText(
                    diamLabel3250,
                    pupilPt3250.x,
                    (
                        pupilPt3250.y -
                            diamMm3250 *
                            0.5 *
                            ptPerMm3250 -
                            3.5
                        ).toFloat(),
                    paintText3250
                )
            }

            paintText3250.textAlign =
                Paint.Align.LEFT
        }

        drawEyeMeasures3250(
            isOd3250 = false,
            contour3250 = oi3250,
            txMm3250 = oiTxMm3250,
            dnpMm3250 = result3250.dnpOiMm,
            landmarkDnpMm3250 = landmarkOiDnpMm3250,
            heightMm3250 = result3250.altOiMm,
            diamMm3250 = result3250.diamUtilOiMm
        )

        drawEyeMeasures3250(
            isOd3250 = true,
            contour3250 = od3250,
            txMm3250 = odTxMm3250,
            dnpMm3250 = result3250.dnpOdMm,
            landmarkDnpMm3250 = landmarkOdDnpMm3250,
            heightMm3250 = result3250.altOdMm,
            diamMm3250 = result3250.diamUtilOdMm
        )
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

        var y3250 = box3250.top + 44f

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

            y3250 += 24f
        }
    }

    private fun drawFitCenter3250(
        canvas3250: Canvas,
        bitmap3250: Bitmap,
        dst3250: RectF
    ) {
        val srcW3250 =
            bitmap3250.width.toFloat()

        val srcH3250 =
            bitmap3250.height.toFloat()

        if (
            srcW3250 <= 0f ||
            srcH3250 <= 0f
        ) {
            return
        }

        val scale3250 =
            minOf(
                dst3250.width() / srcW3250,
                dst3250.height() / srcH3250
            )

        val drawW3250 =
            srcW3250 * scale3250

        val drawH3250 =
            srcH3250 * scale3250

        val left3250 =
            dst3250.centerX() -
                drawW3250 * 0.5f

        val top3250 =
            dst3250.centerY() -
                drawH3250 * 0.5f

        canvas3250.drawBitmap(
            bitmap3250,
            null,
            RectF(
                left3250,
                top3250,
                left3250 + drawW3250,
                top3250 + drawH3250
            ),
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
