package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.util.Log
import com.dg.precaldnp.vision.PrecalGuidedEvidence3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

object PrecalGuidedEvidenceRenderer3250 {
    data class Eye3250(val side3250:String,val left3250:Int,val top3250:Int,
        val evidence3250:PrecalGuidedEvidence3250.Result3250,val polys3250:List<EdgeMapPolylineDebug3250.Polyline3250>)
    fun save3250(ctx:Context,frame:PrecalGuidedEvidence3250.Frame3250,eyes:List<Eye3250>,
        odPupilGlobal3250:PointF,oiPupilGlobal3250:PointF,
        odPupilReal3250:Boolean,oiPupilReal3250:Boolean,
        hboxMm3250:Float,faceScaleOd3250:Float,faceScaleOi3250:Float) {
        // Diagnostic provenance panels were retired. Keep the method's legacy
        // signature for source compatibility, but do not allocate arrays,
        // bitmaps, draw annotations or persist JSON/PNG in any build.
        return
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
        fun drawTrueFil3250(canvas3250:Canvas) {
            val paint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color=Color.rgb(30,255,65);style=Paint.Style.STROKE;strokeWidth=2.0f
            }
            for(points3250 in listOf(frame.realFilOdRoi3250,frame.realFilOiRoi3250)) {
                if(points3250==null || points3250.size<16)continue
                val path3250=android.graphics.Path()
                points3250.forEachIndexed {i3250,p3250 ->
                    if(i3250==0)path3250.moveTo(p3250.x,p3250.y)
                    else path3250.lineTo(p3250.x,p3250.y)
                }
                path3250.close()
                canvas3250.drawPath(path3250,paint3250)
            }
        }
        fun save(pixels:IntArray,name:String,lines:List<String>) {
            // createBitmap(intArray,...) is IMMUTABLE on Android/Robolectric.
            // An audit image is annotated with the real FIL, so allocate
            // a writable surface and populate it explicitly.
            val bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels,0,w,0,0,w,h)
            }
            try {
                drawTrueFil3250(Canvas(bitmap))
                PrecalRigidRadialAudit3250.savePanel(ctx,bitmap,"${name}_$stamp.png",
                    lines+listOf("VERDE VIVO=FIL OMA REAL 800 PUNTOS | MAGENTA=BOUNDARY FIT PRECAL"))
            }finally{bitmap.recycle()}
        }
        // Output 1/2: fusión real RGB/NMS/Precal + evidencia roja descartada.
        save(IntArray(n){when{origins[it].toInt()==1->Color.WHITE;origins[it].toInt()==2->Color.GREEN;
            origins[it].toInt()==3->Color.CYAN;rejected[it].toInt()!=0->Color.RED;else->Color.BLACK}},
            "PRECAL_GUIDED_EVIDENCE",listOf("BANDA BLANCO + CELESTE -> POLILINEAS | una pose bilateral",
                "Blanco: DNP | Verde: NMS recuperado | Celeste: Precal proyectado | Rojo: fuera de seleccion",
                "DNP=$direct NMS=$recovered Precal=$projected"))

        // Output 2/2: EXACTA selección de polilíneas oficiales, el FIL registrado
        // representado por el limite de fitMask en MAGENTA, pupilas medidas (no inventadas).
        // Ninguna coordenada nace del render: todas usan el mismo ROI global/frame.
        // Conservar tambien descarte rojo en la visualizacion de polilineas.
        // El rojo es solamente diagnostico: no alimenta el radial.
        for(i3250 in 0 until n) {
            if(polysPixels[i3250]==Color.BLACK && rejected[i3250].toInt()!=0)
                polysPixels[i3250]=Color.RED
        }
        val overlay3250=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).apply {
            setPixels(polysPixels,0,w,0,0,w,h)
        }
        try {
            val canvas3250=Canvas(overlay3250)
            // Pixel-provenance audit: draw exact MAGENTA at the FIT boundary.
            // Antialiasing mixed MAGENTA with the underlying CYAN (0xFF40BFFF),
            // making nominal color labels misleading. This is DISPLAY ONLY;
            // no mask, radial candidate, FIL geometry or metric is modified.
            val line3250=Paint().apply {
                isAntiAlias=false
                color=Color.MAGENTA;style=Paint.Style.FILL
            }
            val fit3250=frame.fitMaskU83250
            // Borde interior del FIL proyectado: nunca se usa el color del dibujo
            // para calcular geometría. Es una visualización del FIT Precal en FACE.
            var boundaryCount3250=0
            for(y3250 in 1 until h-1)for(x3250 in 1 until w-1) {
                val k3250=y3250*w+x3250
                if(fit3250[k3250].toInt()==0)continue
                if(fit3250[k3250-1].toInt()==0 ||
                    fit3250[k3250+1].toInt()==0 ||
                    fit3250[k3250-w].toInt()==0 ||
                    fit3250[k3250+w].toInt()==0) {
                    canvas3250.drawPoint(x3250.toFloat(),y3250.toFloat(),line3250)
                    boundaryCount3250++
                }
            }
            val pupilPaint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color=Color.YELLOW;strokeWidth=2.5f;style=Paint.Style.STROKE
            }
            val pupilFill3250=Paint(Paint.ANTI_ALIAS_FLAG).apply{
                color=Color.YELLOW;style=Paint.Style.FILL
            }
            val pupils3250=listOf(
                Triple("OD",odPupilGlobal3250,odPupilReal3250),
                Triple("OI",oiPupilGlobal3250,oiPupilReal3250))
            if(odPupilReal3250 && oiPupilReal3250) {
                val odx3250=odPupilGlobal3250.x-frame.roiLeft3250
                val ody3250=odPupilGlobal3250.y-frame.roiTop3250
                val oix3250=oiPupilGlobal3250.x-frame.roiLeft3250
                val oiy3250=oiPupilGlobal3250.y-frame.roiTop3250
                if(listOf(odx3250,ody3250,oix3250,oiy3250).all{it.isFinite()}) {
                    val axis3250=Paint(Paint.ANTI_ALIAS_FLAG).apply{
                        color=Color.YELLOW;strokeWidth=1.25f
                    }
                    canvas3250.drawLine(odx3250,ody3250,oix3250,oiy3250,axis3250)
                }
            }
            val auditEyes3250=JSONArray()
            for((side3250,p3250,real3250) in pupils3250) {
                val px3250=p3250.x-frame.roiLeft3250
                val py3250=p3250.y-frame.roiTop3250
                val validCoord3250=real3250 && px3250.isFinite() && py3250.isFinite() &&
                    px3250>=0f && py3250>=0f && px3250<w && py3250<h
                val item3250=JSONObject().put("eye",side3250)
                    .put("pupilReal",real3250).put("pupilGlobalX",p3250.x.toDouble())
                    .put("pupilGlobalY",p3250.y.toDouble())
                    .put("pupilInsideFrame",validCoord3250)
                if(validCoord3250) {
                    canvas3250.drawCircle(px3250,py3250,6f,pupilPaint3250)
                    canvas3250.drawCircle(px3250,py3250,2f,pupilFill3250)
                    canvas3250.drawLine(px3250-11f,py3250,px3250+11f,py3250,pupilPaint3250)
                    canvas3250.drawLine(px3250,py3250-11f,px3250,py3250+11f,pupilPaint3250)
                    // Dos cruces y FIL ya proyectado: medimos el ancho a nivel
                    // pupilar sin crear otro detector ni desplazar el contorno.
                    // Los extremos se toman sobre el FIT del ojo correspondiente.
                    val eye3250=eyes.firstOrNull { it.side3250==side3250 }
                    val yy3250=py3250.roundToInt().coerceIn(0,h-1)
                    val leftBound3250=if(eye3250!=null)
                        (eye3250.left3250-frame.roiLeft3250).coerceIn(0,w-1) else 0
                    val rightBound3250=if(eye3250!=null)
                        (eye3250.left3250+eye3250.evidence3250.width3250-1-frame.roiLeft3250)
                            .coerceIn(leftBound3250,w-1) else w-1
                    val xs3250=(leftBound3250..rightBound3250).filter { x3250 ->
                        fit3250[yy3250*w+x3250].toInt()!=0
                    }
                    val scale3250=if(side3250=="OD")faceScaleOd3250 else faceScaleOi3250
                    if(xs3250.size>=2 && scale3250.isFinite() && scale3250>0f &&
                        hboxMm3250.isFinite() && hboxMm3250>0f) {
                        val left3250=xs3250.first().toFloat()
                        val right3250=xs3250.last().toFloat()
                        val width3250=right3250-left3250
                        item3250.put("filLeftGlobalX",left3250+frame.roiLeft3250)
                            .put("filRightGlobalX",right3250+frame.roiLeft3250)
                            .put("filRowWidthPx",width3250.toDouble())
                            .put("facePxMm",scale3250.toDouble())
                            .put("pupilToLeftMm",((px3250-left3250)/scale3250).toDouble())
                            .put("pupilToRightMm",((right3250-px3250)/scale3250).toDouble())
                        Log.i("FACE_FIL_PUPIL_MEASURE3250",
                            "eye=$side3250 rowPx=$yy3250 pupilX=$px3250 " +
                            "filLeft=$left3250 filRight=$right3250 " +
                            "facePxmm=$scale3250 leftMm=${(px3250-left3250)/scale3250} " +
                            "rightMm=${(right3250-px3250)/scale3250} " +
                            "status=DIAGNOSTIC_ONLY")
                    }else item3250.put("measurementStatus","NO_VALID_ROW_OR_FACE_SCALE")
                }else item3250.put("measurementStatus","NO_REAL_PUPIL")
                auditEyes3250.put(item3250)
            }
            PrecalRigidRadialAudit3250.saveJson(ctx,"FACE_FIL_PUPILS_$stamp.json",
                JSONObject().put("source","FUSED_POLYLINES_PLUS_REGISTERED_PRECAL_FIT")
                    .put("authority","DIAGNOSTIC_ONLY")
                    .put("filProjectionPxmm",frame.pose3250.lockedPxmm3250.toDouble())
                    .put("pupils",auditEyes3250).toString())
            drawTrueFil3250(canvas3250)
            PrecalRigidRadialAudit3250.savePanel(ctx,overlay3250,
                "PRECAL_GUIDED_POLYS_FIL_PUPILS_$stamp.png",listOf(
                    "POLILINEAS RADIAL | VERDE VIVO=FIL OMA REAL | MAGENTA=FIT PRECAL",
                    "BLANCO=RGB | CELESTE=PRECAL | MEDIDA SOBRE FIT EN FILA PUPILAR",
                    "FIL boundary px=$boundaryCount3250 | authority=DIAGNOSTIC_ONLY"))
        }finally{overlay3250.recycle()}
        Log.d("PRECAL_GUIDED_EVIDENCE3250","saved=true direct=$direct recovered=$recovered "+
            "polys=${eyes.sumOf{it.polys3250.size}} estimatedPixelsToRadial=$projected transformCount=1 structuralFilter=false periocularFilter=false")
    }
}
