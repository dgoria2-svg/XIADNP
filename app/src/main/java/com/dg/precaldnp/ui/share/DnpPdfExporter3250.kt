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
import com.dg.precaldnp.R
import com.dg.precaldnp.model.MeasurementResult
import com.dg.precaldnp.ui.WorkDataDraft3250
import com.dg.precaldnp.ui.PupilSearchRoi3250
import com.dg.precaldnp.vision.FilContourBuilder3250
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
        flatFilText3250: String?,
        work3250: WorkDataDraft3250? = null,
        omaText3250: String? = null,
        measuredResult3250: MeasurementResult? = null
    ): File? {

        val safeOrder3250 =
            orderId3250
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.replace(
                    Regex("[^A-Za-z0-9_-]"),
                    "_"
                )
                ?: "DNP"

        val dir3250 =
            File(
                ctx3250.cacheDir,
                "dnp_share_3250"
            ).apply {
                mkdirs()
            }

        val file3250 =
            File(
                dir3250,
                "${safeOrder3250}_DNP.pdf"
            )

        val pdf3250 =
            PdfDocument()

        return try {

            val pageInfo3250 =
                PdfDocument.PageInfo.Builder(
                    PAGE_W_3250,
                    PAGE_H_3250,
                    1
                ).create()

            val page3250 =
                pdf3250.startPage(
                    pageInfo3250
                )

            val canvas3250 =
                page3250.canvas

            drawPage3250(
                ctx3250 = ctx3250,
                canvas3250 = canvas3250,
                result3250 = result3250,
                orderId3250 = orderId3250,
                imageUri3250 = imageUri3250,
                flatFilText3250 = flatFilText3250
            )

            pdf3250.finishPage(
                page3250
            )

            if(work3250!=null && omaText3250!=null) {
                val labPage3250=pdf3250.startPage(
                    PdfDocument.PageInfo.Builder(PAGE_W_3250,PAGE_H_3250,2).create()
                )
                drawLaboratoryPage3250(
                    ctx3250,labPage3250.canvas,orderId3250,work3250,
                    result3250,measuredResult3250
                )
                pdf3250.finishPage(labPage3250)
                addOmaAnnexPages3250(pdf3250,ctx3250,orderId3250,omaText3250,work3250)
            }

            FileOutputStream(
                file3250
            ).use { out3250 ->

                pdf3250.writeTo(
                    out3250
                )
            }

            file3250

        } catch (_: Throwable) {

            runCatching {
                file3250.delete()
            }

            null

        } finally {

            runCatching {
                pdf3250.close()
            }
        }
    }

    /**
     * Companion work order page. Every record in the OMA is also reproduced
     * literally in the following annex pages, with no text truncation.
     */
    private fun drawLaboratoryPage3250(
        ctx3250:Context, canvas3250:Canvas, order3250:String?,
        work3250:WorkDataDraft3250, final3250:MeasurementResult,
        originallyMeasured3250:MeasurementResult?
    ) {
        canvas3250.drawColor(Color.WHITE)
        val title3250=Paint(3).apply {
            color=Color.rgb(19,30,71);textSize=21f
            typeface=Typeface.create(Typeface.DEFAULT,Typeface.BOLD)
        }
        val label3250=Paint(3).apply {color=Color.rgb(83,91,117);textSize=10f}
        val body3250=Paint(3).apply {color=Color.rgb(20,24,34);textSize=11f}
        val mono3250=Paint(3).apply {
            color=Color.rgb(20,24,34);textSize=11.5f
            typeface=Typeface.MONOSPACE
        }
        fun line3250(labelText3250:String,value3250:String,y3250:Float) {
            canvas3250.drawText(labelText3250,34f,y3250,label3250)
            canvas3250.drawText(value3250,192f,y3250,body3250)
        }
        fun format3250(v3250:Double?):String =
            if(v3250!=null && v3250.isFinite())
                String.format(Locale.US,"%.2f",v3250) else "-"
        fun value3250(v3250:Int?):String=v3250?.toString() ?: "-"
        fun row3250(labelText3250:String,od3250:String,oi3250:String,y3250:Float) {
            canvas3250.drawText(labelText3250,34f,y3250,label3250)
            canvas3250.drawText(od3250,264f,y3250,mono3250)
            canvas3250.drawText(oi3250,416f,y3250,mono3250)
        }
        canvas3250.drawText(ctx3250.getString(R.string.lab_lab_order_title),
            34f,58f,title3250)
        canvas3250.drawText(ctx3250.getString(R.string.lab_lab_order_subtitle),
            34f,77f,label3250)
        line3250(ctx3250.getString(R.string.pdf_job_number),order3250.orEmpty(),109f)
        line3250(ctx3250.getString(R.string.v6_section_laboratory),
            work3250.laboratoryName3250.take(52),131f)
        line3250(ctx3250.getString(R.string.v6_client_code_hint),
            work3250.customerCode3250,153f)
        line3250(ctx3250.getString(R.string.v6_job_label),
            work3250.jobType3250.name,175f)
        line3250(ctx3250.getString(R.string.v6_vision_label),
            work3250.visionType3250.name,197f)
        line3250(ctx3250.getString(R.string.v6_frame_label),
            work3250.frameType3250.name,219f)
        line3250(ctx3250.getString(R.string.lab_bridge_nominal),
            format3250(work3250.bridgeMm3250)+" mm",241f)
        line3250(ctx3250.getString(R.string.pdf_bridge_oma),
            format3250(final3250.puenteOmaFisicoMm3250)+" mm",263f)

        canvas3250.drawLine(34f,280f,559f,280f,label3250)
        canvas3250.drawText(ctx3250.getString(R.string.v6_section_prescription),
            34f,305f,title3250)
        canvas3250.drawText(ctx3250.getString(R.string.v6_od),264f,328f,mono3250)
        canvas3250.drawText(ctx3250.getString(R.string.v6_oi),416f,328f,mono3250)
        var y3250=352f
        val rows3250=listOf(
            Triple(ctx3250.getString(R.string.v6_sphere),
                format3250(work3250.odSphere3250),format3250(work3250.oiSphere3250)),
            Triple(ctx3250.getString(R.string.v6_cylinder),
                format3250(work3250.odCylinder3250),format3250(work3250.oiCylinder3250)),
            Triple(ctx3250.getString(R.string.v6_axis),
                value3250(work3250.odAxis3250),value3250(work3250.oiAxis3250)),
            Triple(ctx3250.getString(R.string.v6_add),
                format3250(work3250.odAddDeg3250),format3250(work3250.oiAddDeg3250)),
            Triple(ctx3250.getString(R.string.v6_prism),
                format3250(work3250.odPrism3250),format3250(work3250.oiPrism3250)),
            Triple(ctx3250.getString(R.string.v6_base),
                value3250(work3250.odBaseDeg3250),value3250(work3250.oiBaseDeg3250)),
            Triple("DNP / IPD (mm)",format3250(work3250.odIpdMm3250),
                format3250(work3250.oiIpdMm3250)),
            Triple(ctx3250.getString(R.string.lab_ocht)+" / OCHT (mm)",
                format3250(work3250.odOchtMm3250),format3250(work3250.oiOchtMm3250)),
            Triple(ctx3250.getString(R.string.lab_seg_height)+" / SEGHT (mm)",
                format3250(work3250.odSegHeightMm3250),
                format3250(work3250.oiSegHeightMm3250))
        )
        rows3250.forEach { (name3250,od3250,oi3250) ->
            row3250(name3250,od3250,oi3250,y3250)
            y3250+=29f
        }
        // Provenance tracks optician changes versus the original measurement.
        fun origin3250(current3250:Double?,measured3250:Double,
                       status3250:String,source3250:String):String {
            if(current3250==null)return "-"
            if(!measured3250.isFinite() ||
                kotlin.math.abs(current3250-measured3250)>=0.005)
                return ctx3250.getString(R.string.lab_source_manual)
            return if(com.dg.precaldnp.ui.DnpMetricAuthority3250.ocular3250(status3250,source3250))
                ctx3250.getString(R.string.lab_source_measurement)
            else ctx3250.getString(R.string.lab_source_provisional_confirmed)
        }
        y3250+=7f
        row3250("Origen DNP",
            origin3250(work3250.odIpdMm3250,originallyMeasured3250?.dnpOdMm ?: Double.NaN,
                originallyMeasured3250?.metricStatusOd3250.orEmpty(),
                originallyMeasured3250?.metricSourceOd3250.orEmpty()),
            origin3250(work3250.oiIpdMm3250,originallyMeasured3250?.dnpOiMm ?: Double.NaN,
                originallyMeasured3250?.metricStatusOi3250.orEmpty(),
                originallyMeasured3250?.metricSourceOi3250.orEmpty()),
            y3250)
        y3250+=21f
        row3250("Origen altura",
            origin3250(work3250.odOchtMm3250,originallyMeasured3250?.altOdMm ?: Double.NaN,
                originallyMeasured3250?.metricStatusOd3250.orEmpty(),
                originallyMeasured3250?.metricSourceOd3250.orEmpty()),
            origin3250(work3250.oiOchtMm3250,originallyMeasured3250?.altOiMm ?: Double.NaN,
                originallyMeasured3250?.metricStatusOi3250.orEmpty(),
                originallyMeasured3250?.metricSourceOi3250.orEmpty()),
            y3250)
        y3250+=34f
        canvas3250.drawText(ctx3250.getString(R.string.v6_lens_label),
            34f,y3250,label3250)
        y3250+=18f
        // Long lens notes must remain visible; the literal OMA REM also appears
        // in the full annex, even if longer than this summary.
        for(chunk3250 in work3250.lensDescription3250.chunked(78).take(4)){
            canvas3250.drawText(chunk3250,34f,y3250,body3250)
            y3250+=15f
        }
        canvas3250.drawText(ctx3250.getString(R.string.lab_oma_appendix_note),
            34f,PAGE_H_3250-27f,label3250)
    }

    private fun addOmaAnnexPages3250(
        pdf3250:PdfDocument,ctx3250:Context,order3250:String?,oma3250:String,
        work3250:WorkDataDraft3250
    ) {
        val mono3250=Paint(3).apply {
            color=Color.rgb(20,24,34)
            textSize=7.2f
            typeface=Typeface.MONOSPACE
        }
        val title3250=Paint(3).apply {
            color=Color.rgb(19,30,71);textSize=14f
            typeface=Typeface.create(Typeface.DEFAULT,Typeface.BOLD)
        }
        val availableChars3250=((PAGE_W_3250-68f)/
            mono3250.measureText("W")).toInt().coerceAtLeast(40)
        val rows3250=mutableListOf<String>()
        // Preserve every optician-entered string, even when the summary
        // page is visually limited to a shorter preview.
        val metadata3250=listOf(
            ctx3250.getString(R.string.v6_section_laboratory)+": "+work3250.laboratoryName3250,
            ctx3250.getString(R.string.v6_client_code_hint)+": "+work3250.customerCode3250,
            ctx3250.getString(R.string.v6_job_label)+": "+work3250.jobType3250.name,
            ctx3250.getString(R.string.v6_vision_label)+": "+work3250.visionType3250.name,
            ctx3250.getString(R.string.v6_frame_label)+": "+work3250.frameType3250.name,
            ctx3250.getString(R.string.v6_lens_label)+": "+work3250.lensDescription3250,
            "----- OMA -----"
        )
        metadata3250.forEach { line3250->
            rows3250.addAll(line3250.chunked(availableChars3250))
        }
        oma3250.replace("\r\n","\n").replace('\r','\n')
            .split('\n').filter {it.isNotEmpty()}.forEach {line3250->
                rows3250.addAll(line3250.chunked(availableChars3250))
            }
        val linesPerPage3250=78
        rows3250.chunked(linesPerPage3250).forEachIndexed {index3250,chunk3250->
            val page3250=pdf3250.startPage(PdfDocument.PageInfo.Builder(
                PAGE_W_3250,PAGE_H_3250,index3250+3).create())
            val canvas3250=page3250.canvas
            canvas3250.drawColor(Color.WHITE)
            canvas3250.drawText(ctx3250.getString(R.string.lab_oma_appendix_title),
                34f,42f,title3250)
            canvas3250.drawText((order3250 ?: "-")+" | "+(index3250+1),
                34f,60f,mono3250)
            var y3250=79f
            chunk3250.forEach {l3250->
                canvas3250.drawText(l3250,34f,y3250,mono3250)
                y3250+=9.2f
            }
            pdf3250.finishPage(page3250)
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

        canvas3250.drawColor(
            Color.WHITE
        )

        val paintTitle3250 =
            Paint(
                Paint.ANTI_ALIAS_FLAG
            ).apply {
                color =
                    Color.rgb(
                        19,
                        30,
                        71
                    )

                textSize =
                    22f

                typeface =
                    Typeface.create(
                        Typeface.DEFAULT,
                        Typeface.BOLD
                    )
            }

        val paintSubtitle3250 =
            Paint(
                Paint.ANTI_ALIAS_FLAG
            ).apply {
                color =
                    Color.rgb(
                        83,
                        91,
                        117
                    )

                textSize =
                    10f
            }

        val paintSection3250 =
            Paint(
                Paint.ANTI_ALIAS_FLAG
            ).apply {
                color =
                    Color.rgb(
                        19,
                        30,
                        71
                    )

                textSize =
                    11f

                typeface =
                    Typeface.create(
                        Typeface.DEFAULT,
                        Typeface.BOLD
                    )
            }

        val paintLabel3250 =
            Paint(
                Paint.ANTI_ALIAS_FLAG
            ).apply {
                color =
                    Color.rgb(
                        92,
                        98,
                        115
                    )

                textSize =
                    9f
            }

        val paintValue3250 =
            Paint(
                Paint.ANTI_ALIAS_FLAG
            ).apply {
                color =
                    Color.rgb(
                        20,
                        24,
                        34
                    )

                textSize =
                    13f

                typeface =
                    Typeface.create(
                        Typeface.DEFAULT,
                        Typeface.BOLD
                    )
            }

        val paintCard3250 =
            Paint(
                Paint.ANTI_ALIAS_FLAG
            ).apply {
                color =
                    Color.rgb(
                        247,
                        248,
                        251
                    )

                style =
                    Paint.Style.FILL
            }

        val paintLine3250 =
            Paint(
                Paint.ANTI_ALIAS_FLAG
            ).apply {
                color =
                    Color.rgb(
                        224,
                        227,
                        234
                    )

                strokeWidth =
                    1f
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
            ctx3250.getString(
                R.string.app_name
            ),
            116f,
            55f,
            paintTitle3250
        )

        canvas3250.drawText(
            ctx3250.getString(
                R.string.pdf_title
            ),
            116f,
            75f,
            paintSubtitle3250
        )

        val jobLabel3250 =
            ctx3250.getString(
                R.string.pdf_job_number
            )

        val jobValue3250 =
            orderId3250
                ?.trim()
                ?.takeIf {
                    it.isNotEmpty()
                }
                ?: "-"

        paintLabel3250.textAlign =
            Paint.Align.RIGHT

        canvas3250.drawText(
            jobLabel3250,
            558f,
            50f,
            paintLabel3250
        )

        paintValue3250.textAlign =
            Paint.Align.RIGHT

        canvas3250.drawText(
            jobValue3250,
            558f,
            70f,
            paintValue3250
        )

        paintLabel3250.textAlign =
            Paint.Align.LEFT

        paintValue3250.textAlign =
            Paint.Align.LEFT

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

        // Same nominal extent as the FACE search ROI; drawing scale stays 1:1.
        val projectionWidthPt3250 = PupilSearchRoi3250.WIDTH_MM3250 * 72f / 25.4f
        val projectionHeightPt3250 = PupilSearchRoi3250.HEIGHT_MM3250 * 72f / 25.4f
        val projectionCenterX3250 = PAGE_W_3250 * .5f
        val filProjectionBox3250 =
            RectF(
                projectionCenterX3250 - projectionWidthPt3250 * .5f,
                299f,
                projectionCenterX3250 + projectionWidthPt3250 * .5f,
                299f + projectionHeightPt3250
            )

        drawFilProjection3250(
            ctx3250 = ctx3250,
            canvas3250 = canvas3250,
            box3250 = filProjectionBox3250,
            result3250 = result3250,
            flatFilText3250 = flatFilText3250,
            cardPaint3250 = paintCard3250,
            sectionPaint3250 = paintSection3250,
            labelPaint3250 = paintLabel3250
        )

        val cardGap3250 =
            12f

        val cardW3250 =
            (
                    561f -
                            34f -
                            cardGap3250
                    ) / 2f

        val leftX3250 =
            34f

        val rightX3250 =
            leftX3250 +
                    cardW3250 +
                    cardGap3250

        val top3250 =
            filProjectionBox3250.bottom + cardGap3250

        val cardH3250 =
            127f

        drawCard3250(
            canvas3250 = canvas3250,
            box3250 =
                RectF(
                    leftX3250,
                    top3250,
                    leftX3250 + cardW3250,
                    top3250 + cardH3250
                ),
            title3250 =
                ctx3250.getString(
                    R.string.pdf_section_frame
                ),
            rows3250 =
                listOf(

                    ctx3250.getString(
                        R.string.pdf_frame_width
                    ) to
                            mm3250(ctx3250, 
                                prefer3250(
                                    result3250.filHboxMm3250,
                                    result3250.anchoMm
                                )
                            ),

                    ctx3250.getString(
                        R.string.pdf_frame_height
                    ) to
                            mm3250(ctx3250, 
                                prefer3250(
                                    result3250.filVboxMm3250,
                                    result3250.altoMm
                                )
                            ),

                    ctx3250.getString(
                        R.string.pdf_frame_diagonal
                    ) to
                            mm3250(ctx3250, 
                                prefer3250(
                                    result3250.filEyeSizeMm3250,
                                    result3250.diagMayorMm
                                )
                            ),

                    // Independent physical bridge display: do not replace
                    // either label with the FACE/FIL geometric bridge.
                    ctx3250.getString(R.string.pdf_bridge_nominal) to
                            (if(result3250.puenteNominalMm3250.isFinite())
                                ctx3250.getString(R.string.results_mm_fmt,
                                    result3250.puenteNominalMm3250.toInt().toString())
                                else ctx3250.getString(R.string.results_value_unverified)),
                    ctx3250.getString(R.string.pdf_bridge_oma) to
                            (if(result3250.puenteOmaFisicoMm3250.isFinite())
                                ctx3250.getString(R.string.results_mm_fmt,
                                    String.format(ctx3250.resources.configuration.locales[0],
                                        "%.1f",result3250.puenteOmaFisicoMm3250))
                                else ctx3250.getString(R.string.results_value_unverified))
                ),
            sectionPaint3250 =
                paintSection3250,
            labelPaint3250 =
                paintLabel3250,
            valuePaint3250 =
                paintValue3250,
            cardPaint3250 =
                paintCard3250
        )

        drawCard3250(
            canvas3250 = canvas3250,
            box3250 =
                RectF(
                    rightX3250,
                    top3250,
                    rightX3250 + cardW3250,
                    top3250 + cardH3250
                ),
            title3250 =
                ctx3250.getString(
                    R.string.pdf_section_facial
                ),
            rows3250 =
                listOf(

                    ctx3250.getString(
                        R.string.pdf_dnp_total
                    ) to
                            mm3250(ctx3250, 
                                dnpTotal3250(
                                    result3250
                                )
                            ),

                    ctx3250.getString(
                        R.string.pdf_dnp_od
                    ) to
                            mm3250(ctx3250, 
                                result3250.dnpOdMm
                            ),

                    ctx3250.getString(
                        R.string.pdf_dnp_oi
                    ) to
                            mm3250(ctx3250, 
                                result3250.dnpOiMm
                            ),

                    // Estimated vertex distance, explicitly labeled per eye.
                    // Reuse existing per-eye result values; no recalculation.
                    ctx3250.getString(R.string.pdf_vertex_distance_estimated_od) to
                            mm3250(ctx3250, result3250.vertexCalculatedOdMm3250),
                    ctx3250.getString(R.string.pdf_vertex_distance_estimated_oi) to
                            mm3250(ctx3250, result3250.vertexCalculatedOiMm3250)
                ),
            sectionPaint3250 =
                paintSection3250,
            labelPaint3250 =
                paintLabel3250,
            valuePaint3250 =
                paintValue3250,
            cardPaint3250 =
                paintCard3250
        )

        val bottomTop3250 =
            top3250 + cardH3250 + cardGap3250

        val bottomH3250 =
            90f

        drawCard3250(
            canvas3250 = canvas3250,
            box3250 =
                RectF(
                    leftX3250,
                    bottomTop3250,
                    leftX3250 + cardW3250,
                    bottomTop3250 + bottomH3250
                ),
            title3250 =
                ctx3250.getString(
                    R.string.pdf_section_heights
                ),
            rows3250 =
                listOf(

                    ctx3250.getString(
                        R.string.pdf_height_od
                    ) to
                            mm3250(ctx3250, 
                                result3250.altOdMm
                            ),

                    ctx3250.getString(
                        R.string.pdf_height_oi
                    ) to
                            mm3250(ctx3250, 
                                result3250.altOiMm
                            )
                ),
            sectionPaint3250 =
                paintSection3250,
            labelPaint3250 =
                paintLabel3250,
            valuePaint3250 =
                paintValue3250,
            cardPaint3250 =
                paintCard3250
        )

        drawCard3250(
            canvas3250 = canvas3250,
            box3250 =
                RectF(
                    rightX3250,
                    bottomTop3250,
                    rightX3250 + cardW3250,
                    bottomTop3250 + bottomH3250
                ),
            title3250 =
                ctx3250.getString(
                    R.string.pdf_section_diameter
                ),
            rows3250 =
                listOf(

                    ctx3250.getString(
                        R.string.pdf_diam_od
                    ) to
                            mm3250(ctx3250, 
                                result3250.diamUtilOdMm
                            ),

                    ctx3250.getString(
                        R.string.pdf_diam_oi
                    ) to
                            mm3250(ctx3250, 
                                result3250.diamUtilOiMm
                            )
                ),
            sectionPaint3250 =
                paintSection3250,
            labelPaint3250 =
                paintLabel3250,
            valuePaint3250 =
                paintValue3250,
            cardPaint3250 =
                paintCard3250
        )

        // No second raw bridge / 2Z caption below the cards. Results has
        // exactly one bridge value and the PDF follows the same policy.

        paintSubtitle3250.textAlign =
            Paint.Align.CENTER

        canvas3250.drawText(
            ctx3250.getString(
                R.string.pdf_footer
            ),
            PAGE_W_3250 / 2f,
            PAGE_H_3250 - 26f,
            paintSubtitle3250
        )

        paintSubtitle3250.textAlign =
            Paint.Align.LEFT

        image3250?.recycle()
        logo3250?.recycle()
    }

    private fun drawFilProjection3250(
        ctx3250: Context,
        canvas3250: Canvas,
        box3250: RectF,
        result3250: MeasurementResult,
        flatFilText3250: String?,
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

        // Exact optical X spacing from the FLAT Precal capture.
        // FACE raw gap belongs to the compensated matching plane only.
        val filGeometryGapMm3250 = result3250.puenteFilPlanoMm3250
            .takeIf { it.isFinite() && it >= 0.0 } ?: return
        // The printed bridge dimension is nominal physical frame gap.
        // Keep the FIL placement and its geometry entirely unchanged.
        val bridgeDisplayMm3250 = result3250.puenteNominalMm3250
            .takeIf { it.isFinite() && it > 0.0 }

        /*
         * ---------------------------------------------------------
         * FIL NORMALIZADO PARA IMPRESIÓN 1:1
         * ---------------------------------------------------------
         *
         * Vista frontal:
         *
         * OD = izquierda del PDF
         * OI = derecha del PDF
         *
         * El FIL sigue ubicado según su separación original de Precal.
         * La cota horizontal usa, por separado, el puente oficial de Results.
         * NUNCA mover ni escalar los FIL para forzar el valor corregido.
         */
        val odTxMm3250 =
            -filGeometryGapMm3250 * 0.5 -
                    od3250.maxX

        val oiTxMm3250 =
            filGeometryGapMm3250 * 0.5 -
                    oi3250.minX

        /*
         * Los dos aros comparten el mismo eje vertical físico.
         */
        val centerYLocalMm3250 =
            od3250
                .bboxCenterMm
                .y
                .toDouble()

        val tyMm3250 =
            -centerYLocalMm3250

        /*
         * Escala física real del PDF.
         *
         * 72 pt = 1 inch
         * 25.4 mm = 1 inch
         */
        val ptPerMm3250 =
            72.0 / 25.4

        val originXPt3250 =
            box3250
                .centerX()
                .toDouble()

        val originYPt3250 =
            (
                    box3250.top +
                            113f
                    ).toDouble()

        fun map3250(
            xMm3250: Double,
            yMm3250: Double
        ): PointF {

            return PointF(
                (
                        originXPt3250 +
                                xMm3250 *
                                ptPerMm3250
                        ).toFloat(),
                (
                        originYPt3250 -
                                yMm3250 *
                                ptPerMm3250
                        ).toFloat()
            )
        }

        val paintFil3250 =
            Paint(
                Paint.ANTI_ALIAS_FLAG
            ).apply {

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
            Paint(
                Paint.ANTI_ALIAS_FLAG
            ).apply {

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
            Paint(
                Paint.ANTI_ALIAS_FLAG
            ).apply {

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
            Paint(
                Paint.ANTI_ALIAS_FLAG
            ).apply {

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
            Paint(
                Paint.ANTI_ALIAS_FLAG
            ).apply {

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

            if (
                pts3250.size <
                2
            ) {
                return
            }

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

                if (
                    index3250 ==
                    0
                ) {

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
         * PUENTE EN RESULTS: cota horizontal con la longitud real del valor
         * mostrado. Si la medida no existe, no se inventa ni se dibuja.
         * La distancia visual entre FILs conserva el valor original Precal.
         */
        if (bridgeDisplayMm3250 != null) {
            val bridgeY3250 = 0.0
            val bridgeLeft3250 = map3250(-bridgeDisplayMm3250 * .5,bridgeY3250)
            val bridgeRight3250 = map3250(bridgeDisplayMm3250 * .5,bridgeY3250)
            canvas3250.drawLine(bridgeLeft3250.x,bridgeLeft3250.y,
                bridgeRight3250.x,bridgeRight3250.y,paintMeasure3250)
            val tickPt3250 = (1.5 * ptPerMm3250).toFloat()
            canvas3250.drawLine(bridgeLeft3250.x,bridgeLeft3250.y-tickPt3250,
                bridgeLeft3250.x,bridgeLeft3250.y+tickPt3250,paintMeasure3250)
            canvas3250.drawLine(bridgeRight3250.x,bridgeRight3250.y-tickPt3250,
                bridgeRight3250.x,bridgeRight3250.y+tickPt3250,paintMeasure3250)
            // Do not repeat the bridge caption here: one value in the frame card.
        }

        /*
         * ---------------------------------------------------------
         * LÍNEA CENTRAL DEL ARMAZÓN
         * ---------------------------------------------------------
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

        /*
         * ---------------------------------------------------------
         * MEDIDAS POR OJO
         * ---------------------------------------------------------
         *
         * IMPORTANTE:
         *
         * EL PDF NO VUELVE A MEDIR.
         *
         * La autoridad ya fue congelada por DnpFaceMetrics3250:
         *
         * DNP
         * ALTURA
         * Ø ÚTIL
         *
         * El PDF solamente representa esos resultados
         * sobre el FIL físico a escala 1:1.
         */
        fun drawEyeMeasures3250(
            isOd3250: Boolean,
            contour3250: FilContourBuilder3250.ContourMm3250,
            dnpMm3250: Double,
            heightMm3250: Double,
            diamMm3250: Double
        ) {

            if (
                !dnpMm3250.isFinite()
            ) {
                return
            }

            /*
             * -----------------------------------------------------
             * X PUPILAR
             * -----------------------------------------------------
             *
             * Se usa directamente la DNP monocular congelada.
             *
             * OD queda a izquierda del PDF.
             * OI queda a derecha del PDF.
             */
            val pupilXGlobalMm3250 =
                if (
                    isOd3250
                ) {
                    -dnpMm3250
                } else {
                    dnpMm3250
                }

            /*
             * -----------------------------------------------------
             * Y PUPILAR
             * -----------------------------------------------------
             *
             * La altura que llega aquí ya fue calculada por:
             *
             * DnpFaceMetrics3250.computeHeightMm(...)
             *
             * usando:
             *
             * pupil.y
             * fit.finalBottom*Ypx3250
             * pxPerMm de ese ojo
             *
             * El PDF NO vuelve a buscar bottomAtX(),
             * NO vuelve a detectar iris,
             * NO modifica la altura.
             *
             * Sólo coloca la pupila a esa distancia física
             * desde el bottom normalizado del FIL.
             */
            val bottomGlobalMm3250 =
                contour3250
                    .minY +
                        tyMm3250

            val pupilYGlobalMm3250 =
                if (
                    heightMm3250.isFinite()
                ) {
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

            /*
             * Pupila.
             */
            canvas3250.drawCircle(
                pupilPt3250.x,
                pupilPt3250.y,
                2.2f,
                paintPupil3250
            )

            /*
             * -----------------------------------------------------
             * DNP MONOCULAR
             * -----------------------------------------------------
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
                    if (
                        isOd3250
                    ) {
                        R.string.pdf_dnp_od
                    } else {
                        R.string.pdf_dnp_oi
                    }
                ) +
                        " " +
                        mm3250(ctx3250, 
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

            /*
             * -----------------------------------------------------
             * ALTURA
             * -----------------------------------------------------
             */
            if (
                heightMm3250.isFinite()
            ) {

                canvas3250.drawLine(
                    pupilPt3250.x,
                    pupilPt3250.y,
                    bottomPt3250.x,
                    bottomPt3250.y,
                    paintMeasure3250
                )

                val heightLabel3250 =
                    ctx3250.getString(
                        if (
                            isOd3250
                        ) {
                            R.string.pdf_height_od
                        } else {
                            R.string.pdf_height_oi
                        }
                    ) +
                            " " +
                            mm3250(ctx3250, 
                                heightMm3250
                            )

                paintText3250.textAlign =
                    if (
                        isOd3250
                    ) {
                        Paint.Align.LEFT
                    } else {
                        Paint.Align.RIGHT
                    }

                canvas3250.drawText(
                    heightLabel3250,
                    pupilPt3250.x +
                            if (
                                isOd3250
                            ) {
                                4f
                            } else {
                                -4f
                            },
                    (
                            pupilPt3250.y +
                                    bottomPt3250.y
                            ) * 0.5f,
                    paintText3250
                )
            }

            /*
             * -----------------------------------------------------
             * Ø ÚTIL
             * -----------------------------------------------------
             *
             * NO RECALCULAR.
             *
             * diamMm3250 ya fue calculado por DnpFaceMetrics3250
             * usando la misma pupila y el mismo placed FIL
             * utilizados por el render.
             *
             * Acá únicamente se representa ese valor a 1:1.
             */
            if (
                diamMm3250.isFinite() &&
                diamMm3250 >
                0.0
            ) {

                val radiusPt3250 =
                    (
                            diamMm3250 *
                                    0.5 *
                                    ptPerMm3250
                            ).toFloat()

                canvas3250.drawCircle(
                    pupilPt3250.x,
                    pupilPt3250.y,
                    radiusPt3250,
                    paintMeasure3250
                )

                val diamLabel3250 =
                    ctx3250.getString(
                        if (
                            isOd3250
                        ) {
                            R.string.pdf_diam_od
                        } else {
                            R.string.pdf_diam_oi
                        }
                    ) +
                            " Ø " +
                            mm3250(ctx3250, 
                                diamMm3250
                            )

                paintText3250.textAlign =
                    Paint.Align.CENTER

                canvas3250.drawText(
                    diamLabel3250,
                    pupilPt3250.x,
                    pupilPt3250.y -
                            radiusPt3250 -
                            3.5f,
                    paintText3250
                )
            }

            paintText3250.textAlign =
                Paint.Align.LEFT
        }

        /*
         * ---------------------------------------------------------
         * OI
         * ---------------------------------------------------------
         */
        drawEyeMeasures3250(
            isOd3250 = false,
            contour3250 = oi3250,
            dnpMm3250 =
                result3250.dnpOiMm,
            heightMm3250 =
                result3250.altOiMm,
            diamMm3250 =
                result3250.diamUtilOiMm
        )

        /*
         * ---------------------------------------------------------
         * OD
         * ---------------------------------------------------------
         */
        drawEyeMeasures3250(
            isOd3250 = true,
            contour3250 = od3250,
            dnpMm3250 =
                result3250.dnpOdMm,
            heightMm3250 =
                result3250.altOdMm,
            diamMm3250 =
                result3250.diamUtilOdMm
        )
    }

    private fun drawCard3250(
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

        var y3250 =
            box3250.top +
                    44f

        rows3250.forEach {
                (
                    label3250,
                    value3250
                ) ->

            canvas3250.drawText(
                label3250,
                box3250.left + 16f,
                y3250,
                labelPaint3250
            )

            valuePaint3250.textAlign =
                Paint.Align.RIGHT

            canvas3250.drawText(
                value3250,
                box3250.right - 16f,
                y3250,
                valuePaint3250
            )

            valuePaint3250.textAlign =
                Paint.Align.LEFT

            // Five rows in the frame card: avoid running below its 127pt box.
            // Other existing cards retain their original 24pt spacing.
            y3250 += if(rows3250.size>=5)18f else 24f
        }
    }

    private fun drawFitCenter3250(
        canvas3250: Canvas,
        bitmap3250: Bitmap,
        dst3250: RectF
    ) {

        val srcW3250 =
            bitmap3250
                .width
                .toFloat()

        val srcH3250 =
            bitmap3250
                .height
                .toFloat()

        if (
            srcW3250 <=
            0f ||
            srcH3250 <=
            0f
        ) {
            return
        }

        val scale3250 =
            minOf(
                dst3250.width() /
                        srcW3250,
                dst3250.height() /
                        srcH3250
            )

        val drawW3250 =
            srcW3250 *
                    scale3250

        val drawH3250 =
            srcH3250 *
                    scale3250

        val left3250 =
            dst3250.centerX() -
                    drawW3250 *
                    0.5f

        val top3250 =
            dst3250.centerY() -
                    drawH3250 *
                    0.5f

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

            when (
                uri3250.scheme
            ) {

                "content" ->

                    ctx3250
                        .contentResolver
                        .openInputStream(
                            uri3250
                        )
                        ?.use(
                            BitmapFactory::decodeStream
                        )

                "file",
                null ->

                    uri3250
                        .path
                        ?.let(
                            ::File
                        )
                        ?.takeIf(
                            File::exists
                        )
                        ?.let { file3250 ->

                            FileInputStream(
                                file3250
                            ).use(
                                BitmapFactory::decodeStream
                            )
                        }

                else ->
                    null
            }

        } catch (_: Throwable) {

            null
        }
    }

    /** Exactly the same bridge status labels as ResultsActivity. */
    private fun bridgeLabel3250(result3250: MeasurementResult): Int =
        when (result3250.bridgeSource3250) {
            "PRECAL_NASAL_HALF_WALL_ESTIMATE_UNVALIDATED",
            "PRECAL_NASAL_SYMMETRY_ESTIMATE_ONE_SIDE" ->
                R.string.results_frame_bridge_estimated
            "PRECAL_UNCORRECTED_NASAL_WALL_NOT_VERIFIED" ->
                R.string.results_frame_bridge_uncorrected
            else -> R.string.results_frame_bridge
        }

    private fun dnpTotal3250(
        result3250: MeasurementResult
    ): Double {

        return if (
            result3250
                .dnpOdMm
                .isFinite() &&
            result3250
                .dnpOiMm
                .isFinite()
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
    ): Double {

        return if (
            primary3250
                .isFinite()
        ) {

            primary3250

        } else {

            fallback3250
        }
    }

    private fun mm3250(
        ctx3250: Context,
        value3250: Double
    ): String {
        if (!value3250.isFinite()) {
            return ctx3250.getString(R.string.results_value_unverified)
        }
        val number3250=String.format(
            ctx3250.resources.configuration.locales[0],
            "%.2f",
            value3250
        )
        return ctx3250.getString(R.string.results_mm_fmt,number3250)
    }
}

