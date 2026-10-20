package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import com.dg.precaldnp.vision.PrecalGuidedEvidence3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

object PrecalGuidedEvidenceRenderer3250 {
    data class Eye3250(val side3250:String,val left3250:Int,val top3250:Int,
        val evidence3250:PrecalGuidedEvidence3250.Result3250,val polys3250:List<EdgeMapPolylineDebug3250.Polyline3250>)
    fun save3250(ctx:Context,frame:PrecalGuidedEvidence3250.Frame3250,eyes:List<Eye3250>) {
        if(eyes.isEmpty())return
        val w=frame.width3250;val h=frame.height3250;val n=w*h
        val origins=ByteArray(n);val rejected=ByteArray(n);val priorOnly=frame.fitMaskU83250.copyOf()
        val polysPixels=IntArray(n){Color.BLACK}
        val rows=JSONArray()
        for(eye in eyes) {
            val result=eye.evidence3250
            for(i in result.edgeU83250.indices) {
                val x=eye.left3250+i%result.width3250-frame.roiLeft3250
                val y=eye.top3250+i/result.width3250-frame.roiTop3250
                if(x !in 0 until w||y !in 0 until h)continue
                val k=y*w+x;val origin=result.origins3250[i].toInt()
                if(origin==1||(origin==2&&origins[k].toInt()!=1)||(origin==3&&origins[k].toInt()==0))origins[k]=origin.toByte()
                if(result.rejectedU83250[i].toInt()!=0)rejected[k]=255.toByte()
                if(result.priorOnlyU83250[i].toInt()==0)priorOnly[k]=0
            }
            val polyRows=JSONArray()
            eye.polys3250.forEachIndexed { index,poly ->
                val evidence=checkNotNull(poly.precalEvidence3250)
                val points=JSONArray()
                poly.pointsLocal.forEachIndexed { pointIndex,p ->
                    val info=evidence.points3250[pointIndex]
                    val xGlobal=p.x+eye.left3250;val yGlobal=p.y+eye.top3250
                    val x=(xGlobal-frame.roiLeft3250).roundToInt();val y=(yGlobal-frame.roiTop3250).roundToInt()
                    if(x in 0 until w&&y in 0 until h)polysPixels[y*w+x]=
                        when(info.origin3250) {
                            PrecalGuidedEvidence3250.Origin3250.RECOVERED->Color.GREEN
                            PrecalGuidedEvidence3250.Origin3250.PROJECTED_PRECAL->Color.CYAN
                            else->Color.WHITE
                        }
                    points.put(JSONObject().put("xLocal",p.x.toDouble()).put("yLocal",p.y.toDouble())
                        .put("xGlobal",xGlobal.toDouble()).put("yGlobal",yGlobal.toDouble())
                        .put("origin",info.origin3250.name).put("imageScore",info.imageScore3250)
                        .put("gapId",info.gapId3250).put("priorDistancePx",
                            if(info.priorDistancePx3250.isFinite())info.priorDistancePx3250.toDouble()else JSONObject.NULL))
                }
                polyRows.put(JSONObject().put("polyIndex",index).put("points",points))
            }
            rows.put(JSONObject().put("side",eye.side3250).put("roiLeft",eye.left3250).put("roiTop",eye.top3250)
                .put("directPixels",result.origins3250.count{it.toInt()==1})
                .put("recoveredPixels",result.origins3250.count{it.toInt()==2})
                .put("projectedPixels",result.origins3250.count{it.toInt()==3})
                .put("rejectedPixels",result.rejectedU83250.count{it.toInt()!=0})
                .put("priorOnlyPixels",result.priorOnlyU83250.count{it.toInt()!=0}).put("polylines",polyRows))
        }
        val stamp=System.currentTimeMillis();val pose=frame.pose3250
        val projected=origins.count{it.toInt()==3}
        val audit=JSONObject().put("source","WHITE_GREEN_UNION_CYAN_SELECTION_BAND")
            .put("estimatedPriorPixelsFeedRadial",projected>0).put("projectedPixelsFeedRadial",projected).put("transformCount",1)
            .put("structuralFilterApplied",false).put("periocularFilterApplied",false)
            .put("referenceVersion",frame.referenceVersion3250).put("haloPx",PrecalGuidedEvidence3250.HALO_PX3250)
            .put("recoveryMinNmsScore",PrecalGuidedEvidence3250.RECOVERY_MIN_SCORE3250)
            .put("recoveryRule","orientation-coherent image path between two observed gap ends; no prior raster fill")
            .put("txPx",pose.txPx3250.toDouble()).put("tyPx",pose.tyPx3250.toDouble())
            .put("rotationDeg",pose.rotationDeg3250.toDouble()).put("lockedPxmm",pose.lockedPxmm3250.toDouble())
            .put("eyes",rows)
        PrecalRigidRadialAudit3250.saveJson(ctx,"PRECAL_GUIDED_AUDIT_$stamp.json",audit.toString())
        val direct=origins.count{it.toInt()==1};val recovered=origins.count{it.toInt()==2}
        fun save(pixels:IntArray,name:String,lines:List<String>) {
            val bitmap=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888)
            try {PrecalRigidRadialAudit3250.savePanel(ctx,bitmap,"${name}_$stamp.png",lines)}finally{bitmap.recycle()}
        }
        val binaryBitmap=Bitmap.createBitmap(IntArray(n){if(origins[it].toInt()!=0)Color.WHITE else Color.BLACK},w,h,Bitmap.Config.ARGB_8888)
        try {PrecalRigidRadialAudit3250.savePng(ctx,binaryBitmap,"PRECAL_GUIDED_BINARY_$stamp.png")}finally{binaryBitmap.recycle()}
        save(IntArray(n){when{origins[it].toInt()==1->Color.WHITE;origins[it].toInt()==2->Color.GREEN;
            origins[it].toInt()==3->Color.CYAN;rejected[it].toInt()!=0->Color.rgb(150,55,55);else->Color.BLACK}},
            "PRECAL_GUIDED_EVIDENCE",listOf("BANDA BLANCO + CELESTE -> POLILINEAS | una pose bilateral",
                "Blanco: DNP | Verde: NMS recuperado | Celeste: Precal proyectado | Rojo: fuera de seleccion",
                "Union directa de imagen y Precal | sin filtro estructural ni periocular posterior",
                "DNP=$direct NMS=$recovered Precal=$projected | Tx=${pose.txPx3250} Ty=${pose.tyPx3250} giro=${pose.rotationDeg3250}"))
        save(polysPixels,"PRECAL_GUIDED_POLYS",listOf("POLILINEAS ENTREGADAS AL RADIAL",
            "Blanco: DNP | Verde: NMS | Celeste: Precal | contornos completos de la banda",
            "Polys=${eyes.sumOf{it.polys3250.size}} | sigue el recorrido actual V9/V10"))
        Log.d("PRECAL_GUIDED_EVIDENCE3250","saved=true direct=$direct recovered=$recovered "+
            "polys=${eyes.sumOf{it.polys3250.size}} estimatedPixelsToRadial=$projected transformCount=1 structuralFilter=false periocularFilter=false")
    }
}
