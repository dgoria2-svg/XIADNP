package com.dg.precaldnp.ui.share

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import com.dg.precaldnp.R
import com.dg.precaldnp.model.MeasurementResult
import com.dg.precaldnp.ui.FrameType3250
import com.dg.precaldnp.ui.JobType3250
import com.dg.precaldnp.ui.VisionType3250
import com.dg.precaldnp.ui.WorkDataDraft3250
import com.dg.precaldnp.vision.FilContourBuilder3250
import java.io.File
import java.util.Locale
import kotlin.math.min

/**
 * One A4 sheet: photograph, optical FIL preview, frame measurements and a
 * two-eye prescription table. Never embeds OMA records: the OMA remains a
 * separate machine file generated from the same order snapshot.
 *
 * OMA values are read back from the FINAL OMA text. The PDF therefore uses
 * exactly the machine's rounding and no second independent rounding policy.
 * Diameter is the already-measured useful diameter, per eye (ONE column).
 */
internal object DnpLabSinglePagePdf3250 {
    private const val NAVY = 0xFF131E47.toInt()
    private const val MUTED = 0xFF5C6273.toInt()
    private const val PANEL = 0xFFF7F8FB.toInt()
    private const val LINE = 0xFFE0E3EA.toInt()
    private const val CYAN = 0xFF00B8CC.toInt()
    private const val GREEN_HEADER = 0xFFE4F1E5.toInt()
    private const val ORANGE = 0xFFFF9800.toInt()

    private fun paint3250(size3250: Float, color3250: Int = NAVY,
                          bold3250: Boolean = false): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size3250
            color = color3250
            typeface = Typeface.create(Typeface.DEFAULT,
                if(bold3250) Typeface.BOLD else Typeface.NORMAL)
        }

    private fun rect3250(c3250:Canvas,l3250:Float,t3250:Float,
                         r3250:Float,b3250:Float,
                         fill3250:Int = PANEL, radius3250:Float=10f) {
        c3250.drawRoundRect(RectF(l3250,t3250,r3250,b3250),
            radius3250,radius3250,Paint(Paint.ANTI_ALIAS_FLAG).apply {color=fill3250})
    }

    private fun fitText3250(c3250:Canvas,value3250:String,x3250:Float,
                            y3250:Float,limit3250:Float,
                            initialSize3250:Float=10f,
                            minSize3250:Float=7f,
                            color3250:Int=NAVY,bold3250:Boolean=false) {
        val p3250=paint3250(initialSize3250,color3250,bold3250)
        while(p3250.measureText(value3250)>limit3250 && p3250.textSize>minSize3250)
            p3250.textSize=(p3250.textSize-0.25f).coerceAtLeast(minSize3250)
        require(p3250.measureText(value3250)<=limit3250) {
            "single_page_text_does_not_fit"
        }
        c3250.drawText(value3250,x3250,y3250,p3250)
    }

    private fun pairValue3250(records3250:Map<String,String>,key3250:String,eye3250:Int):String =
        records3250[key3250]?.split(';')?.getOrNull(eye3250)
            ?.trim()?.takeIf {it.isNotEmpty()} ?: "-"

    private fun value3250(records3250:Map<String,String>,key3250:String):String =
        records3250[key3250]?.takeIf{it.isNotBlank()} ?: "-"

    private fun records3250(omaText3250:String):Map<String,String> =
        omaText3250.lineSequence().map(String::trim)
            .filter {it.contains('=')}
            .filter {it.substringBefore('=').matches(Regex("[A-Z][A-Z0-9]*"))}
            .associate {it.substringBefore('=') to it.substringAfter('=')}

    private fun job3250(ctx3250:Context,w3250:WorkDataDraft3250):String =
        ctx3250.getString(if(w3250.jobType3250==JobType3250.WITH_FRAME)
            R.string.v6_job_with_frame else R.string.v6_job_lenses_only)

    private fun vision3250(ctx3250:Context,w3250:WorkDataDraft3250):String =
        ctx3250.getString(when(w3250.visionType3250){
            VisionType3250.SINGLE_VISION -> R.string.v6_vision_single
            VisionType3250.BIFOCAL -> R.string.v6_vision_bifocal
            VisionType3250.MULTIFOCAL -> R.string.v6_vision_multifocal
            VisionType3250.OCCUPATIONAL -> R.string.v6_vision_occupational
        })

    private fun frame3250(ctx3250:Context,w3250:WorkDataDraft3250):String =
        ctx3250.getString(when(w3250.frameType3250){
            FrameType3250.FULL_RIM -> R.string.v6_frame_full_rim
            FrameType3250.GROOVED -> R.string.v6_frame_grooved
            FrameType3250.DRILLED -> R.string.v6_frame_drilled
            FrameType3250.SAFETY -> R.string.v6_frame_safety
        })

    // A4 geometry, approved job 58 composition:
    // compact header, 360x159-pt photo, original FIL at physical 1:1,
    // frame/face cards, complete OD/OI table and one notes area.
    fun draw3250(ctx3250:Context,c3250:Canvas,
                  result3250:MeasurementResult,
                  order3250:String?,image3250:Uri?,
                  flatFil3250:String?,work3250:WorkDataDraft3250,
                  oma3250:String) {
        val rec3250=records3250(oma3250)
        require(rec3250["JOB"]?.trim('"')==order3250) { "pdf_oma_job_mismatch" }
        require(value3250(rec3250,"BRGSIZ")!="-") { "missing_oma_brgsiz" }
        require(value3250(rec3250,"DBL")!="-") { "missing_oma_dbl" }
        require(!flatFil3250.isNullOrBlank()) { "missing_flat_fil_for_1to1_pdf" }
        require(result3250.puenteFilPlanoMm3250.isFinite() &&
                result3250.puenteFilPlanoMm3250>=0.0) {
            "missing_flat_fil_bridge_for_1to1_pdf"
        }

        c3250.drawColor(Color.WHITE)
        val stroke3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color=LINE
            strokeWidth=.8f
        }

        // Same header/brand as the original printed optical measurement.
        val logo3250=BitmapFactory.decodeResource(
            ctx3250.resources,R.drawable.iconoprecal)
        try {
            logo3250?.let { c3250.drawBitmap(it,null,
                RectF(34f,15f,80f,61f),null) }
        } finally {logo3250?.recycle()}
        fitText3250(c3250,ctx3250.getString(R.string.app_name),
            94f,39f,333f,21f,16f,NAVY,true)
        fitText3250(c3250,ctx3250.getString(R.string.lab_pdf_subtitle),
            94f,56f,333f,9.5f,8f,MUTED)
        fitText3250(c3250,ctx3250.getString(R.string.pdf_job_number),
            518f,30f,45f,7.5f,6.5f,MUTED,true)
        fitText3250(c3250,order3250.orEmpty(),
            535f,55f,28f,19f,13f,NAVY,true)
        c3250.drawLine(34f,66f,561f,66f,stroke3250)

        // Form data. Use localized descriptions, never raw enum identifiers.
        rect3250(c3250,34f,72f,561f,121f)
        fitText3250(c3250,ctx3250.getString(R.string.v6_section_laboratory),
            44f,85f,200f,8f,7f,MUTED,true)
        fitText3250(c3250,ctx3250.getString(R.string.v6_client_code_hint),
            261f,85f,280f,8f,7f,MUTED,true)
        fitText3250(c3250,work3250.laboratoryName3250,
            44f,103f,207f,11f,7f,NAVY,true)
        fitText3250(c3250,work3250.customerCode3250,
            261f,103f,270f,11f,7f,NAVY,true)
        c3250.drawLine(44f,107f,551f,107f,stroke3250)
        fitText3250(c3250,ctx3250.getString(R.string.v6_job_label)+": "+
            job3250(ctx3250,work3250),44f,117f,176f,8f,6.7f,NAVY,true)
        fitText3250(c3250,ctx3250.getString(R.string.v6_vision_label)+": "+
            vision3250(ctx3250,work3250),243f,117f,138f,8f,6.7f,NAVY,true)
        fitText3250(c3250,ctx3250.getString(R.string.v6_frame_label)+": "+
            frame3250(ctx3250,work3250),401f,117f,149f,8f,6.7f,NAVY,true)

        // The optician's actual annotated image, keeping its print footprint.
        drawPhoto3250(ctx3250,c3250,image3250,
            RectF(117f,124f,478f,283f))

        // Preserve old Precal FIL projection renderer, exact true-size
        // 72pt/25.4mm. No optical scaling-to-fit or coordinate changes.
        val pointsPerMm3250=72f/25.4f
        val projectionWidth3250=180f*pointsPerMm3250
        val projectionHeight3250=80f*pointsPerMm3250
        val projectionTop3250=288f
        val projected3250=RectF(
            595f/2f-projectionWidth3250/2f,
            projectionTop3250,
            595f/2f+projectionWidth3250/2f,
            projectionTop3250+projectionHeight3250
        )
        DnpPdfExporter3250.drawFilProjection3250(
            ctx3250,c3250,projected3250,result3250,flatFil3250,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color=PANEL },
            paint3250(11f,NAVY,true),
            paint3250(8f,MUTED)
        )

        // Compact measurements match the approved one-page mockup.
        rect3250(c3250,34f,521f,293f,586f)
        rect3250(c3250,302f,521f,561f,586f)
        fitText3250(c3250,ctx3250.getString(R.string.pdf_section_frame),
            44f,535f,238f,9f,7f,NAVY,true)
        fitText3250(c3250,ctx3250.getString(R.string.pdf_section_facial),
            312f,535f,238f,9f,7f,NAVY,true)
        val left3250=listOf(
            "HBOX" to decimal3250(value3250(rec3250,"HBOX")),
            "VBOX" to decimal3250(value3250(rec3250,"VBOX")),
            "FED" to decimal3250(value3250(rec3250,"FED")),
            "BRGSIZ · declarado" to decimal3250(value3250(rec3250,"BRGSIZ")),
            "DBL · físico" to decimal3250(value3250(rec3250,"DBL"))
        )
        val total3250=rec3250["IPD"]?.let { _ ->
            val od3250=pairValue3250(rec3250,"IPD",0).toDoubleOrNull()
            val oi3250=pairValue3250(rec3250,"IPD",1).toDoubleOrNull()
            if(od3250!=null && oi3250!=null)
                String.format(Locale.US,"%.2f",od3250+oi3250) else "-"
        } ?: "-"
        val right3250=listOf(
            ctx3250.getString(R.string.pdf_dnp_total) to decimal3250(total3250),
            "DNP OD / OI" to
                (decimal3250(pairValue3250(rec3250,"IPD",0))+" / "+
                 decimal3250(pairValue3250(rec3250,"IPD",1))),
            ctx3250.getString(R.string.lab_pdf_vertex_abbr) to
                (decimal3250(format3250(result3250.vertexCalculatedOdMm3250))+" / "+
                 decimal3250(format3250(result3250.vertexCalculatedOiMm3250))),
            ctx3250.getString(R.string.pdf_diam_od) to
                decimal3250(format3250(result3250.diamUtilOdMm)),
            ctx3250.getString(R.string.pdf_diam_oi) to
                decimal3250(format3250(result3250.diamUtilOiMm))
        )
        for(i3250 in 0..4) {
            val y3250=547f+i3250*9.25f
            fitText3250(c3250,left3250[i3250].first,44f,y3250,149f,
                7.7f,6.6f,MUTED)
            fitText3250(c3250,left3250[i3250].second+
                if(left3250[i3250].second=="-")"" else " mm",
                211f,y3250,72f,8.2f,7.1f,NAVY,true)
            fitText3250(c3250,right3250[i3250].first,312f,y3250,150f,
                7.7f,6.6f,MUTED)
            val measured3250=right3250[i3250].second
            fitText3250(c3250,measured3250+
                if(measured3250=="-" || measured3250.contains(" / "))"" else " mm",
                462f,y3250,91f,8.2f,7f,NAVY,true)
        }

        fitText3250(c3250,ctx3250.getString(R.string.lab_pdf_rx_title),
            43f,601f,510f,11f,9f,NAVY,true)
        drawPrescription3250(ctx3250,c3250,rec3250,result3250,607f)

        rect3250(c3250,34f,710f,561f,779f)
        fitText3250(c3250,ctx3250.getString(R.string.v6_lens_label),
            44f,728f,495f,9.8f,8f,NAVY,true)
        val note3250=work3250.lensDescription3250.ifBlank {"-"}
        drawWrapped3250(c3250,note3250,44f,747f,502f,25f)
        c3250.drawLine(34f,794f,561f,794f,stroke3250)
        val footer3250=ctx3250.getString(R.string.lab_pdf_footer)
        paint3250(8.2f,MUTED).apply {
            textAlign=Paint.Align.CENTER
            c3250.drawText(footer3250,297.5f,810f,this)
        }
    }

    private fun decimal3250(v3250:String):String =
        v3250.replace('.',',')

    private fun format3250(value3250:Double):String =
        if(value3250.isFinite())String.format(Locale.US,"%.2f",value3250) else "-"

    private fun drawPhoto3250(ctx3250:Context,c3250:Canvas,uri3250:Uri?,box3250:RectF){
        val image3250=runCatching {
            if(uri3250==null) null
            else if(uri3250.scheme=="file" || uri3250.scheme==null)
                uri3250.path?.let(::File)?.takeIf(File::exists)?.inputStream()
                    ?.use(BitmapFactory::decodeStream)
            else ctx3250.contentResolver.openInputStream(uri3250)
                ?.use(BitmapFactory::decodeStream)
        }.getOrNull()
        if(image3250==null)return
        try{
            val scale3250=min(box3250.width()/image3250.width,
                box3250.height()/image3250.height)
            val w3250=image3250.width*scale3250
            val h3250=image3250.height*scale3250
            val dst3250=RectF(box3250.centerX()-w3250/2f,
                box3250.centerY()-h3250/2f,
                box3250.centerX()+w3250/2f,box3250.centerY()+h3250/2f)
            c3250.drawBitmap(image3250,null,dst3250,Paint(Paint.ANTI_ALIAS_FLAG))
        }finally{image3250.recycle()}
    }

    private fun drawFil3250(c3250:Canvas,fil3250:String?,box3250:RectF) {
        if(fil3250.isNullOrBlank())return
        val contours3250=runCatching {
            FilContourBuilder3250.buildOdOiFromFilTextAsIs3250(fil3250)
        }.getOrNull()?:return
        val eyes3250=listOf(contours3250.od,contours3250.oi)
        val maxW3250=eyes3250.maxOf {it.maxX-it.minX}.toFloat()
        val maxH3250=eyes3250.maxOf {it.maxY-it.minY}.toFloat()
        if(maxW3250<=0f||maxH3250<=0f)return
        val eyeWidth3250=(box3250.width()-25f)*.5f
        val scale3250=min((eyeWidth3250-12f)/maxW3250,
            (box3250.height()-13f)/maxH3250)
        val filPaint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color=NAVY;style=Paint.Style.STROKE;strokeWidth=1.5f
        }
        eyes3250.forEachIndexed{index3250,eye3250->
            val cx3250=box3250.left+eyeWidth3250*(index3250+.5f)+
                if(index3250==1) 25f else 0f
            val cy3250=box3250.centerY()
            val midX3250=(eye3250.minX+eye3250.maxX)*.5
            val midY3250=(eye3250.minY+eye3250.maxY)*.5
            val points3250=eye3250.ptsMm
            if(points3250.size>=3){
                val p3250=Path()
                points3250.forEachIndexed{j3250,pt3250->
                    val x3250=(cx3250+(pt3250.x-midX3250)*scale3250).toFloat()
                    val y3250=(cy3250-(pt3250.y-midY3250)*scale3250).toFloat()
                    if(j3250==0)p3250.moveTo(x3250,y3250)
                    else p3250.lineTo(x3250,y3250)
                }
                p3250.close()
                c3250.drawPath(p3250,filPaint3250)
            }
        }
        val guide3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color=CYAN;strokeWidth=.9f
        }
        c3250.drawLine(box3250.centerX(),box3250.top+4f,
            box3250.centerX(),box3250.bottom-4f,guide3250)
    }

    private fun drawPrescription3250(ctx3250:Context,c3250:Canvas,
                                     records3250:Map<String,String>,
                                     m3250:MeasurementResult,top3250:Float){
        val widths3250=listOf(34f,48f,48f,39f,49f,43f,49f,54f,55f,50f,58f)
        require(widths3250.sum()==527f)
        val l3250=34f
        val hHeader3250=56f
        val hEye3250=35f
        rect3250(c3250,l3250,top3250,l3250+527f,top3250+hHeader3250+
            hEye3250*2f,Color.WHITE,0f)
        rect3250(c3250,l3250,top3250,l3250+527f,top3250+hHeader3250,
            GREEN_HEADER,0f)
        val headers3250=listOf(
            listOf("Ojo"),listOf("ESF"),listOf("CIL"),listOf("EJE"),
            listOf("PRISMA"),listOf("BASE"),listOf("ADD"),
            listOf("DNP","mm"),listOf("ALTURA","mm"),
            listOf("SEGHT","mm"),listOf(ctx3250.getString(R.string.lab_pdf_diam), "mm"))
        val rows3250=listOf(0,1).map {eye3250->
            listOf(if(eye3250==0)ctx3250.getString(R.string.v6_od)
                else ctx3250.getString(R.string.v6_oi),
                pairValue3250(records3250,"SPH",eye3250),
                pairValue3250(records3250,"CYL",eye3250),
                pairValue3250(records3250,"AX",eye3250),
                pairValue3250(records3250,"PRVM",eye3250),
                pairValue3250(records3250,"PRVA",eye3250),
                pairValue3250(records3250,"ADD",eye3250),
                pairValue3250(records3250,"IPD",eye3250),
                pairValue3250(records3250,"OCHT",eye3250),
                pairValue3250(records3250,"SEGHT",eye3250),
                format3250(if(eye3250==0)m3250.diamUtilOdMm else m3250.diamUtilOiMm))
        }
        val border3250=Paint(Paint.ANTI_ALIAS_FLAG).apply{
            color=LINE;style=Paint.Style.STROKE;strokeWidth=.8f
        }
        var x3250=l3250
        widths3250.forEachIndexed{index3250,w3250->
            val middle3250=x3250+w3250/2f
            headers3250[index3250].forEachIndexed {line3250,str3250->
                val hp3250=paint3250(7.5f,NAVY,true).apply{textAlign=Paint.Align.CENTER}
                while(hp3250.measureText(str3250)>w3250-4f && hp3250.textSize>6.3f)
                    hp3250.textSize-=.2f
                require(hp3250.measureText(str3250)<=w3250-4f){"pdf_header_too_wide"}
                c3250.drawText(str3250,middle3250,
                    top3250+if(headers3250[index3250].size>1)
                        27f+line3250*10f else 32f,hp3250)
            }
            rows3250.forEachIndexed{eye3250,row3250->
                val v3250=row3250[index3250]
                val p3250=paint3250(8.2f,if(index3250==0)NAVY else Color.BLACK,
                    index3250==0).apply{textAlign=Paint.Align.CENTER}
                while(p3250.measureText(v3250)>w3250-4f && p3250.textSize>6f)
                    p3250.textSize-=.2f
                require(p3250.measureText(v3250)<=w3250-4f){"pdf_cell_too_wide"}
                c3250.drawText(v3250,middle3250,
                    top3250+hHeader3250+(eye3250+.65f)*hEye3250,p3250)
            }
            x3250+=w3250
            c3250.drawLine(x3250,top3250,x3250,top3250+hHeader3250+hEye3250*2f,
                border3250)
        }
        for(y3250 in listOf(top3250,top3250+hHeader3250,
            top3250+hHeader3250+hEye3250,top3250+hHeader3250+hEye3250*2f)){
            c3250.drawLine(l3250,y3250,l3250+527f,y3250,border3250)
        }
        c3250.drawLine(l3250,top3250,l3250,top3250+hHeader3250+hEye3250*2f,border3250)
    }

    private fun drawWrapped3250(c3250:Canvas,text3250:String,x3250:Float,
                                y3250:Float,width3250:Float,height3250:Float) {
        val words3250=text3250.replace('\n',' ').split(Regex("\\s+")).filter {it.isNotBlank()}
        var size3250=10f
        while(size3250>=7f){
            val p3250=paint3250(size3250,NAVY)
            val lines3250=mutableListOf<String>()
            var line3250=""
            for(word3250 in words3250){
                require(p3250.measureText(word3250)<=width3250){"pdf_note_word_too_long"}
                val test3250=if(line3250.isEmpty())word3250 else line3250+" "+word3250
                if(p3250.measureText(test3250)>width3250 && line3250.isNotEmpty()){
                    lines3250.add(line3250);line3250=word3250
                }else line3250=test3250
            }
            if(line3250.isNotEmpty())lines3250.add(line3250)
            val step3250=size3250+4f
            if(lines3250.size*step3250<=height3250){
                lines3250.forEachIndexed{i3250,value3250->
                    c3250.drawText(value3250,x3250,y3250+i3250*step3250,p3250)
                }
                return
            }
            size3250-=.5f
        }
        error("pdf_note_exceeds_single_page")
    }
}
