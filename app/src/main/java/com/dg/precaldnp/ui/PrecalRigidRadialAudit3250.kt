package com.dg.precaldnp.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.*
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.dg.precaldnp.model.PrecalFrontalPrior3250
import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import com.dg.precaldnp.vision.PrecalFrontProjection3250
import com.dg.precaldnp.vision.PrecalPupilRigidFit3250
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/** Original binary + measured Precal prior. Diagnostics never feed official V9/V10 metrics. */
object PrecalRigidRadialAudit3250 {
    private const val TAG="PRECAL_RIGID_RADIAL3250"
    private const val HEADER=150
    private fun f(x:Float)=String.format(Locale.US,"%.3f",x)

    fun save3250(ctx:Context,binary:ByteArray,w:Int,h:Int,source:Bitmap,prior:PrecalFrontalPrior3250,
                 od:Point3250,oi:Point3250,guess:Float,roi:Rect) {
        require(w>0 && h>0 && w.toLong()*h==binary.size.toLong())
        val scale=PrecalPupilRigidFit3250.correctedGuess3250(guess)
        val tr=checkNotNull(PrecalFrontProjection3250.build3250(prior.left3250.center3250,
            prior.right3250.center3250,prior.pxPerMm3250,od,oi,scale))
        val pupils=listOf(Point3250(od.x3250-roi.left,od.y3250-roi.top),
            Point3250(oi.x3250-roi.left,oi.y3250-roi.top))
        // Source right is OD from the internal view; build3250 reflects exactly once.
        val seeds=listOf(prior.right3250,prior.left3250).map { fit ->
            val co=cos(fit.angleRad3250);val si=sin(fit.angleRad3250)
            prior.template3250.map { p ->
                val x=p.x3250*(if(fit.mirrored3250)-1f else 1f)
                val y=p.y3250*prior.filScaleY3250
                val q=tr.map3250(Point3250(fit.center3250.x3250+x*co-y*si,fit.center3250.y3250+x*si+y*co))
                Point3250(q.x3250-roi.left,q.y3250-roi.top)
            }
        }
        val stamp=System.currentTimeMillis()
        val background=Bitmap.createBitmap(IntArray(w*h){if(binary[it].toInt()!=0)Color.WHITE else Color.BLACK},w,h,Bitmap.Config.ARGB_8888)
        try {
            savePng(ctx,background,"PRECAL_DNP_BINARY_$stamp.png")
            savePng(ctx,source,"PRECAL_SOURCE_BINARY_$stamp.png")
            val projected=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            try {
                val canvas=Canvas(projected);canvas.drawColor(Color.BLACK)
                val matrix=Matrix().apply {setValues(floatArrayOf(tr.a3250,tr.b3250,tr.tx3250-roi.left,
                    tr.c3250,tr.d3250,tr.ty3250-roi.top,0f,0f,1f))}
                canvas.drawBitmap(source,matrix,Paint().apply {isFilterBitmap=false;isAntiAlias=false})
                savePng(ctx,projected,"PRECAL_PROJECTED_BINARY_GUESS254_$stamp.png")
                val pp=IntArray(w*h);projected.getPixels(pp,0,w,0,0,w,h)
                for(i in pp.indices) {
                    val a=binary[i].toInt()!=0;val b=(pp[i] and 255)>127
                    pp[i]=when {a&&b->Color.YELLOW;b->Color.CYAN;a->Color.WHITE;else->Color.BLACK}
                }
                val overlay=Bitmap.createBitmap(pp,w,h,Bitmap.Config.ARGB_8888)
                try {savePanel(ctx,overlay,"PRECAL_BINARIES_GUESS254_$stamp.png",listOf(
                    "BINARIOS | guess/1.025=${f(scale)} px/mm | referencia: pupilas",
                    "Blanco DNP real | Cian Precal proyectado | Amarillo: mismo pixel",
                    "Antes del ajuste rigido. Superposicion nominal; no es validacion fisica."))} finally {overlay.recycle()}
            } finally {projected.recycle()}
            val results=seeds.mapIndexed { i,seed -> PrecalPupilRigidFit3250.fit3250(seed,pupils[i],binary,w,h,scale) }
            for(after in listOf(false,true)) {
                val layer=background.copy(Bitmap.Config.ARGB_8888,true)
                try {
                    val canvas=Canvas(layer)
                    val contour=Paint(Paint.ANTI_ALIAS_FLAG).apply {color=Color.MAGENTA;style=Paint.Style.STROKE;strokeWidth=1.2f}
                    val hit=Paint().apply {isAntiAlias=false;strokeWidth=1f;style=Paint.Style.FILL}
                    for(i in seeds.indices) {
                        val result=results[i];val points=if(after)result.points3250.ifEmpty{seeds[i]} else seeds[i]
                        val probe=if(after)result.probe3250 else result.initialProbe3250
                        val path=Path();points.forEachIndexed { j,p ->if(j==0)path.moveTo(p.x3250,p.y3250)else path.lineTo(p.x3250,p.y3250)};path.close();canvas.drawPath(path,contour)
                        // Actual integer pixels ONLY. Never color expected contour points as evidence.
                        val observed=probe.contacts3250.filter{it.observed3250!=null}.groupBy { c ->
                            val p=c.observed3250!!;p.y3250.toInt()*w+p.x3250.toInt()
                        }
                        for((_,votes) in observed) {
                            val p=votes.first().observed3250!!
                            hit.color=if(votes.any{it.coincident3250})Color.rgb(30,255,110)else Color.rgb(255,155,40)
                            canvas.drawRect(p.x3250,p.y3250,p.x3250+1,p.y3250+1,hit)
                        }
                        hit.color=Color.WHITE;val p=pupils[i]
                        canvas.drawLine(p.x3250-6,p.y3250,p.x3250+6,p.y3250,hit);canvas.drawLine(p.x3250,p.y3250-6,p.x3250,p.y3250+6,hit)
                    }
                    val label=if(after)"AFTER" else "BEFORE"
                    val lines=mutableListOf("RADIAL $label | escala fija ${f(scale)} px/mm | pupilas medidas",
                        "Blanco binario | Violeta FIL | Residuo radial: verde <=2px, naranja 2..6px",
                        "Contactos en PIXELES OBSERVADOS. Ausencia de contacto no se rellena.")
                    lines+=results.mapIndexed{i,r -> val p=if(after)r.probe3250 else r.initialProbe3250
                        "${if(i==0)"OD" else "OI"}: soporte ${f(100*p.support3250)}%"+
                            (if(after)" Tx=${f(r.txPx3250)} Ty=${f(r.tyPx3250)} giro=${f(r.rotationDeg3250)}" else " pose inicial")+
                            " disponible=${r.available3250}"+(if(after&&r.atSearchBoundary3250)" LIMITE" else "")}
                    savePanel(ctx,layer,"PRECAL_RADIAL_${label}_$stamp.png",lines)
                } finally {layer.recycle()}
            }
            fun point(p:Point3250?)=p?.let{JSONArray().put(it.x3250.toDouble()).put(it.y3250.toDouble())} ?: JSONObject.NULL
            val audit=JSONObject().put("diagnosticOnly",true).put("scaleGuess",guess.toDouble())
                .put("scaleDivisor",1.025).put("lockedPxPerMm",scale.toDouble()).put("filScaleY",prior.filScaleY3250.toDouble())
                .put("sourcePxPerMm",prior.pxPerMm3250.toDouble()).put("roiGlobal",JSONArray(listOf(roi.left,roi.top,roi.right,roi.bottom)))
                .put("width",w).put("height",h).put("dnpBinary", "PRECAL_DNP_BINARY_$stamp.png")
                .put("sourceBinary","PRECAL_SOURCE_BINARY_$stamp.png").put("projectedBinary","PRECAL_PROJECTED_BINARY_GUESS254_$stamp.png")
                .put("windowPx",6).put("coincidencePx",2).put("lateralTolerancePx",1.25)
            val eyes=JSONArray()
            results.forEachIndexed { i,r ->
                fun probeJson(p:PrecalPupilRigidFit3250.Probe3250):JSONObject {
                    val contacts=JSONArray()
                    p.contacts3250.forEach { c -> contacts.put(JSONObject().put("ray",c.ray3250)
                        .put("expected",point(c.expected3250)).put("observed",point(c.observed3250))
                        .put("deltaPx",if(c.radialDeltaPx3250.isFinite())c.radialDeltaPx3250.toDouble()else JSONObject.NULL)
                        .put("coincident",c.coincident3250)) }
                    return JSONObject().put("support",p.support3250.toDouble()).put("costPx",p.cost3250.toDouble()).put("contacts",contacts)
                }
                eyes.put(JSONObject().put("eye",if(i==0)"OD"else "OI").put("pupilRoi",point(pupils[i]))
                    .put("available",r.available3250).put("reason",r.reason3250).put("txPx",r.txPx3250.toDouble())
                    .put("tyPx",r.tyPx3250.toDouble()).put("rotationDeg",r.rotationDeg3250.toDouble())
                    .put("atSearchBoundary",r.atSearchBoundary3250).put("before",probeJson(r.initialProbe3250)).put("after",probeJson(r.probe3250)))
                Log.d(TAG,"eye=${if(i==0)"OD"else "OI"} pupilSource=MEASURED_PUPIL guess=${f(guess)} lockedPxmm=${f(scale)} "+
                    "available=${r.available3250} reason=${r.reason3250} tx=${f(r.txPx3250)} ty=${f(r.tyPx3250)} rot=${f(r.rotationDeg3250)} "+
                    "beforeSupport=${f(r.initialProbe3250.support3250)} afterSupport=${f(r.probe3250.support3250)} boundary=${r.atSearchBoundary3250} authority=false")
            }
            audit.put("eyes",eyes);saveJson(ctx,"PRECAL_RADIAL_AUDIT_$stamp.json",audit.toString())
        } finally {background.recycle()}
    }
    private fun savePanel(ctx:Context,body:Bitmap,name:String,lines:List<String>) {
        val output=Bitmap.createBitmap(body.width,body.height+HEADER,Bitmap.Config.ARGB_8888)
        try {
            val c=Canvas(output);c.drawColor(Color.BLACK);c.drawBitmap(body,0f,HEADER.toFloat(),null)
            val p=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;textSize=15f}
            lines.forEachIndexed{i,l->c.drawText(l,7f,19f+i*25f,p)}
            savePng(ctx,output,name)
        } finally {output.recycle()}
    }
    private fun savePng(ctx:Context,bitmap:Bitmap,name:String) {
        val values=ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME,name);put(MediaStore.Images.Media.MIME_TYPE,"image/png")
            if(Build.VERSION.SDK_INT>=29){put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/medirDNP");put(MediaStore.Images.Media.IS_PENDING,1)}
        }
        val uri=checkNotNull(ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values))
        try {
            checkNotNull(ctx.contentResolver.openOutputStream(uri)).use{check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))}
            if(Build.VERSION.SDK_INT>=29)ctx.contentResolver.update(uri,ContentValues().apply{put(MediaStore.Images.Media.IS_PENDING,0)},null,null)
            Log.d(TAG,"saved=true file=$name uri=$uri")
        }catch(t:Throwable){ctx.contentResolver.delete(uri,null,null);throw t}
    }
    private fun saveJson(ctx:Context,name:String,text:String) {
        if(Build.VERSION.SDK_INT<29) {
            val dir=File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS),"medirDNP");dir.mkdirs();File(dir,name).writeText(text)
            Log.d(TAG,"audit=$name path=${File(dir,name).absolutePath}");return
        }
        val values=ContentValues().apply{put(MediaStore.MediaColumns.DISPLAY_NAME,name);put(MediaStore.MediaColumns.MIME_TYPE,"application/json")
            put(MediaStore.MediaColumns.RELATIVE_PATH,"Download/medirDNP");put(MediaStore.MediaColumns.IS_PENDING,1)}
        val uri=checkNotNull(ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values))
        try {
            checkNotNull(ctx.contentResolver.openOutputStream(uri)).use{it.write(text.toByteArray(Charsets.UTF_8))}
            ctx.contentResolver.update(uri,ContentValues().apply{put(MediaStore.MediaColumns.IS_PENDING,0)},null,null)
            Log.d(TAG,"audit=$name uri=$uri")
        }catch(t:Throwable){ctx.contentResolver.delete(uri,null,null);throw t}
    }
}
