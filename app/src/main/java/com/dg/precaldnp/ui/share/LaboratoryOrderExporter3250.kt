package com.dg.precaldnp.ui.share

import android.content.Context
import android.net.Uri
import com.dg.precaldnp.model.MeasurementResult
import com.dg.precaldnp.ui.FrameType3250
import com.dg.precaldnp.ui.WorkDataDraft3250
import java.io.File
import java.text.Normalizer
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Single immutable order snapshot: same corrected values go to the laboratory
 * OMA and to both parts of the PDF. No changes to FIL R/A or measurement pipeline.
 */
object LaboratoryOrderExporter3250 {
    fun finalResult3250(result3250: MeasurementResult,
                         work3250: WorkDataDraft3250): MeasurementResult =
        result3250.copy(
            dnpOdMm=work3250.odIpdMm3250 ?: Double.NaN,
            dnpOiMm=work3250.oiIpdMm3250 ?: Double.NaN,
            altOdMm=work3250.odOchtMm3250 ?: Double.NaN,
            altOiMm=work3250.oiOchtMm3250 ?: Double.NaN
        )

    fun buildOma3250(result3250:MeasurementResult,work3250:WorkDataDraft3250,
                     order3250:String,sourceFil3250:String):String {
        require(order3250.matches(Regex("^[0-9]+$"))) { "numeric_job_required" }
        require(work3250.laboratoryName3250.isNotBlank()) { "lab_required" }
        val nominal3250=result3250.puenteNominalMm3250
        require(nominal3250.isFinite() && nominal3250>0.0 &&
            nominal3250==nominal3250.roundToInt().toDouble()) { "nominal_bridge_unverified" }
        require(work3250.bridgeMm3250==nominal3250) { "declared_bridge_mismatch" }
        val current3250=finalResult3250(result3250,work3250)
        val base3250=DnpOmaExporter3250.buildOma3250(current3250,order3250,sourceFil3250)
        require(base3250.contains("BRGSIZ=") && base3250.contains("DBL=")) {
            "two_bridges_required"
        }
        val records3250=buildList {
            add("ACCN="+safeAscii3250(work3250.customerCode3250.ifBlank { "0" }))
            val rem3250=safeAscii3250(work3250.lensDescription3250)
            if(rem3250.isNotBlank())add("REM="+rem3250)
            if(work3250.odSphere3250!=null || work3250.oiSphere3250!=null)
                add("SPH="+pairOptional3250(work3250.odSphere3250,work3250.oiSphere3250))
            if(work3250.odCylinder3250!=null || work3250.oiCylinder3250!=null)
                add("CYL="+pairOptional3250(work3250.odCylinder3250,work3250.oiCylinder3250))
            if(work3250.odAxis3250!=null || work3250.oiAxis3250!=null)
                add("AX="+work3250.odAxis3250?.toString().orEmpty()+
                    ";"+work3250.oiAxis3250?.toString().orEmpty())
            if(work3250.odAddDeg3250!=null || work3250.oiAddDeg3250!=null)
                add("ADD="+pairOptional3250(work3250.odAddDeg3250,work3250.oiAddDeg3250))
            if(work3250.odPrism3250!=null || work3250.oiPrism3250!=null)
                add("PRVM="+pairOptional3250(work3250.odPrism3250,work3250.oiPrism3250))
            // Missing prism axis is NOT silently replaced by zero.
            if(work3250.odBaseDeg3250!=null || work3250.oiBaseDeg3250!=null)
                add("PRVA="+(work3250.odBaseDeg3250?.toString().orEmpty())+
                    ";"+(work3250.oiBaseDeg3250?.toString().orEmpty()))
            if(work3250.odSegHeightMm3250!=null || work3250.oiSegHeightMm3250!=null)
                add("SEGHT="+pairOptional3250(
                    work3250.odSegHeightMm3250,work3250.oiSegHeightMm3250))
            when(work3250.frameType3250) {
                FrameType3250.FULL_RIM -> add("ETYP=1")
                FrameType3250.GROOVED -> add("ETYP=3")
                FrameType3250.DRILLED -> add("ETYP=2")
                FrameType3250.SAFETY -> add("SAFELENS=1")
            }
        }
        val lines3250=base3250.lineSequence().filter {it.isNotEmpty()}.toMutableList()
        val insertion3250=lines3250.indexOfFirst {it=="STATUS=0"}
        require(insertion3250>=0) { "status_missing" }
        lines3250.addAll(insertion3250+1,records3250)
        val final3250=lines3250.joinToString("\r\n",postfix="\r\n")
        for(key3250 in listOf("BRGSIZ=","DBL=","IPD=","OCHT=")) {
            require(final3250.lines().count { it.startsWith(key3250) }<=1) {
                "duplicate_oma_record_"+key3250
            }
        }
        return final3250
    }

    fun export3250(ctx3250:Context,result3250:MeasurementResult,
                   work3250:WorkDataDraft3250,order3250:String,sourceFil3250:String,
                   flatFil3250:String?,image3250:Uri?):Pair<File,File> {
        val omaText3250=buildOma3250(result3250,work3250,order3250,sourceFil3250)
        val corrected3250=finalResult3250(result3250,work3250)
        val folder3250=File(ctx3250.cacheDir,"laboratory_order_3250").apply {mkdirs()}
        val oma3250=File(folder3250,order3250+".oma")
        try {
            oma3250.writeText(omaText3250,Charsets.US_ASCII)
            val pdf3250=DnpPdfExporter3250.create3250(
                ctx3250,corrected3250,order3250,image3250,flatFil3250,
                work3250=work3250,omaText3250=omaText3250,
                measuredResult3250=result3250
            ) ?: error("pdf_generation_failed")
            return oma3250 to pdf3250
        }catch(e3250:Exception) {
            oma3250.delete()
            throw e3250
        }
    }

    private fun pairOptional3250(od3250:Double?,oi3250:Double?):String =
        (od3250?.let {String.format(Locale.US,"%.2f",it)}.orEmpty())+
        ";"+(oi3250?.let {String.format(Locale.US,"%.2f",it)}.orEmpty())

    private fun safeAscii3250(raw3250:String):String =
        Normalizer.normalize(raw3250,Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"),"")
            .replace(Regex("[^\\x20-\\x7E]")," ")
            .replace('=',':').replace(';',',')
            .trim()
}
