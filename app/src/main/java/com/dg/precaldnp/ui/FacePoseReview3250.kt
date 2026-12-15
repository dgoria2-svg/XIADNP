package com.dg.precaldnp.ui

import android.app.AlertDialog
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.*
import android.widget.*
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlin.math.*

/** Private debug report. Never exports a face photograph or modifies a measurement. */
internal object FacePoseReview3250 {
    fun enabled(ctx:Context)=(ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE)!=0
    private fun fmt(n:Double)=if(n.isFinite())String.format(Locale.US,"%.2f",n).replace('.',',') else "—"
    private fun pct(n:Double)=if(n.isFinite())fmt(n*100)+" %" else "—"
    private fun label(row:JSONObject):String {
        val a=row.optDouble("angleDeg",Double.NaN)
        val b=row.optDouble("base",Double.NaN)
        return when(row.getString("id")){
            "A"->if(a.isFinite())"Actual · giro "+fmt(a)+"°" else "Actual · FIL plano"
            "B"->"Base 4 · referencia 5,10°"
            "C"->"Base 4 · ángulo aparente "+fmt(a)+"°"
            else->"Base experimental "+fmt(b)+" · "+fmt(a)+"°"
        }
    }
    private fun summary(root:JSONObject,row:JSONObject):String=buildString {
        appendLine(row.getString("id")+"   "+label(row))
        if(row.optString("id")=="C") {
            val sweep=root.optJSONObject("sweepC")
            if(sweep!=null) {
                appendLine(when(sweep.optString("status")){
                    "FIL_ORIGINAL"->"Selección original del barrido"
                    "FIL_XYZ_1"->"Prueba con un solo apoyo FIL en al menos un lado"
                    "FIL_XYZ_2"->"Prueba con dos apoyos FIL en al menos un lado"
                    "PAPER_CONTROL_FAILED"->"Falta validar las dos cruces del papel."
                    "BRIDGE_UNAVAILABLE","NO_REFERENCE"->"Falta una referencia válida de puente."
                    "INSUFFICIENT_OR_AMBIGUOUS_SUPPORT"->"Apoyos insuficientes o grupos en competencia."
                    else->"Sin evidencia bilateral compatible."
                })
                for((key,title) in listOf("imageLeft" to "Izq.","imageRight" to "Der.")){
                    val g=sweep.optJSONObject(key)
                    if(g==null){
                        val rejected=sweep.optJSONArray(key+"Rejected") ?: continue
                        appendLine(title+" imagen · sin grupo elegido. Grupos disponibles "+rejected.length())
                        for(j in 0 until min(3,rejected.length())){
                            val v=rejected.getJSONObject(j)
                            appendLine("   FIL "+v.optInt("anchors")+" · XYZ "+v.optInt("points")+
                                " · en ±5 mm "+v.optInt("inY5"))
                        }
                        continue
                    }
                    appendLine(title+" imagen   "+fmt(g.optDouble("angleDeg"))+"° · FIL "+
                        g.optInt("anchors")+" · XYZ "+g.optInt("points")+" · en ±5 mm "+g.optInt("inY5"))
                }
                if(sweep.has("meanY5Deg"))appendLine("Control en Y ±5 mm   "+fmt(sweep.optDouble("meanY5Deg"))+"°")
                val vertex=root.optJSONObject("vertexC")
                if(vertex?.optString("status")=="NASAL_PROXY_ONLY"){
                    appendLine("Vértice estimado (mm) · Face / ajuste nasal / nasal nivelado en XZ")
                    for(eye in listOf("OD","OI")){
                        val v=vertex.optJSONObject(eye) ?: continue
                        appendLine(eye+"   "+listOf("rawMm","adjustedMm","leveledAdjustedMm")
                            .joinToString("   /   "){fmt(v.optDouble(it,Double.NaN))})
                    }
                }else appendLine("Vértice sin estimación nasal verificable.")
            }
        }
        if(row.optString("status")!="DIAGNOSTIC") {
            appendLine(when(row.optString("status")){
                "SIN_ANGULO_DEL_BARRIDO"->"Falta el ángulo bilateral del barrido."
                "SIN_BASE_ESFERICA"->"Falta una base esférica del mismo barrido."
                else->row.optString("status")
            })
            return@buildString
        }
        val fit=row.getJSONObject("local")
        val fixed=row.getJSONObject("fixed")
        appendLine("Cobertura RGB   fija "+pct(fixed.optDouble("coverage"))+"   ajustada "+pct(fit.optDouble("coverage")))
        appendLine("Ajuste local   "+fit.optString("reason")+" · "+fit.optInt("hits")+"/"+fit.optInt("samples"))
        appendLine("Error medio en coincidencias   "+fmt(fit.optDouble("matchedErrorMm"))+" mm")
        val m=row.getJSONObject("metrics")
        val a=root.getJSONObject("activeMetrics")
        for(side in listOf("OD","OI")){
            val r=row.getJSONObject("regions").getJSONObject(side)
            appendLine()
            appendLine(side+"   Nasal "+pct(r.optDouble("nasal"))+"   Temporal "+pct(r.optDouble("temporal")))
            appendLine("Superior "+pct(r.optDouble("superior"))+"   Inferior "+pct(r.optDouble("inferior")))
            for(key in listOf("DNP","Altura")){
                val v=m.optDouble(key+side,Double.NaN)
                appendLine(key+"   "+fmt(v)+" mm   ·   Δ vs. actual "+fmt(v-a.optDouble(key+side,Double.NaN))+" mm")
            }
        }
    }
    fun save(ctx:Context,report:FacePoseComparison3250.Report,e:WorkMaskRgbEvidence3250.Evidence3250):String {
        val root=File(ctx.cacheDir,"matchnet_face_export")
        check(root.isDirectory || root.mkdirs())
        val path=File.createTempFile("FACE_ABCD_",".zip",root)
        try {
            val w=e.roi3250.width()
            val h=e.roi3250.height()
            val scale=min(1f,1200f/max(w,h))
            val width=max(1,ceil(w*scale).toInt())
            val height=max(1,ceil(h*scale).toInt())
            val bg=IntArray(width*height){0xff101d30.toInt()}
            for(i in 0 until w*h) if(e.edges3250[i].toInt()!=0)
                bg[((i/w)*scale).toInt()*width+((i%w)*scale).toInt()]=0xffa4b1bf.toInt()
            val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style=Paint.Style.STROKE
                strokeWidth=1.6f
                color=0xff38f9ca.toInt()
            }
            ZipOutputStream(path.outputStream().buffered()).use{zip->
                fun write(name:String,s:String){
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(s.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
                val rootJson=report.json
                write("comparacion.json",rootJson.toString(2))
                val rows=rootJson.getJSONArray("trials")
                write("lectura.txt",(0 until rows.length()).joinToString("\n"){
                    summary(rootJson,rows.getJSONObject(it))
                })
                val bmp=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
                try{
                    val canvas=Canvas(bmp)
                    for(layer in report.layers){
                        bmp.setPixels(bg,0,width,0,0,width,height)
                        for(poly in layer.contours){
                            val line=Path()
                            poly.forEachIndexed{j,p->
                                if(j==0)line.moveTo(p.x*scale,p.y*scale) else line.lineTo(p.x*scale,p.y*scale)
                            }
                            line.close()
                            canvas.drawPath(line,paint)
                        }
                        zip.putNextEntry(ZipEntry(layer.id+".png"))
                        check(bmp.compress(Bitmap.CompressFormat.PNG,100,zip))
                        zip.closeEntry()
                    }
                }finally{bmp.recycle()}
            }
            return path.absolutePath
        } catch(t:Throwable) {path.delete();throw t}
    }

    fun open(ctx:Context,path:String) {
        val file=File(path).canonicalFile
        require(file.parentFile==File(ctx.cacheDir,"matchnet_face_export").canonicalFile)
        val (root,images)=ZipFile(file).use { zip->
            val json=zip.getInputStream(zip.getEntry("comparacion.json")).bufferedReader().use{JSONObject(it.readText())}
            json to listOf("A","B","C","D").map { id ->
                zip.getEntry(id+".png")?.let{entry->zip.getInputStream(entry).use{BitmapFactory.decodeStream(it)}}
            }
        }
        val rows=root.getJSONArray("trials")
        val panel=LinearLayout(ctx).apply {orientation=LinearLayout.VERTICAL;setPadding(24,12,24,12)}
        val tabs=LinearLayout(ctx)
        val image=ImageView(ctx).apply{adjustViewBounds=true}
        val detail=TextView(ctx).apply{textSize=14f}
        val note=TextView(ctx).apply{
            textSize=13f
            text="Prueba sobre la misma captura. Gris = bordes RGB. Verde = FIL ajustado. "+
                "Escala fija. DNP y altura simuladas con el FIL plano. El resultado original se conserva."+
                (if(!root.optBoolean("activeAccepted"))" La medición original fue rechazada." else "")+
                (if(!root.optBoolean("angleValidated"))" Ángulo sin validar." else "")
        }
        fun show(i:Int) {
            image.setImageBitmap(images[i])
            detail.text=summary(root,rows.getJSONObject(i))
            for(j in 0..3)tabs.getChildAt(j).isEnabled=i!=j
        }
        for(i in 0..3)tabs.addView(Button(ctx).apply {
            text=rows.getJSONObject(i).getString("id")
            setOnClickListener {show(i)}
        },LinearLayout.LayoutParams(0,-2,1f))
        panel.addView(tabs)
        panel.addView(image,-1,-2)
        panel.addView(detail)
        panel.addView(note)
        show(if(rows.getJSONObject(2).optString("status")=="DIAGNOSTIC")2 else 0)
        AlertDialog.Builder(ctx).setTitle("Comparar FIL en Face")
            .setView(ScrollView(ctx).apply{addView(panel)})
            .setPositiveButton("Cerrar",null)
            .setNeutralButton("Compartir ZIP"){_,_->
                runCatching{FaceBinaryTrainingExport3250.share3250(ctx,path)}.onFailure {
                    Toast.makeText(ctx,"No se pudo compartir la comparación",Toast.LENGTH_LONG).show()
                }
            }.show()
    }
}
