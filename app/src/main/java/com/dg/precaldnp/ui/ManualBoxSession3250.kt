package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.PointF
import android.util.Base64
import android.util.Log
import com.dg.precaldnp.model.MeasurementResult
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.*

/**
 * BOX manual: los cuatro limites quedan fijos. H fija una escala uniforme,
 * V restringe; FIL original no se deforma. V10 busca solo rotacion/traslacion.
 * Nunca se acepta un ajuste sin cobertura fisica suficiente en #11.
 */
object ManualBoxSession3250 {
    private const val TAG = "MANUAL_BOX3250"

    data class Box3250(val l: Float, val t: Float, val r: Float, val b: Float) {
        val width get() = r-l
        val height get() = b-t
        val cx get() = (l+r)*0.5f
        val cy get() = (t+b)*0.5f
        fun valid(w: Int, h: Int) = l.isFinite() && t.isFinite() &&
            r.isFinite() && b.isFinite() && l>=0 && t>=0 && r<=w && b<=h &&
            width>=16 && height>=16
        fun json() = JSONObject().put("l",l.toDouble()).put("t",t.toDouble())
            .put("r",r.toDouble()).put("b",b.toDouble())
        companion object {
            fun read(j: JSONObject)=Box3250(j.getDouble("l").toFloat(),
                j.getDouble("t").toFloat(),j.getDouble("r").toFloat(),
                j.getDouble("b").toFloat())
            fun fromPoints(ps: List<PointF>)=Box3250(ps.minOf{it.x},ps.minOf{it.y},
                ps.maxOf{it.x},ps.maxOf{it.y})
        }
    }
    data class Eye3250(
        val side: String, val ox: Int, val oy: Int, val w: Int, val h: Int,
        val gray: ByteArray, val edge11: ByteArray,
        val baseFil: List<PointF>, val officialFilGlobal: List<PointF>,
        val pupil: PointF, val sourceScale: Float,
        val autoBox: Box3250, var box: Box3250 = autoBox,
        var adjusted: Boolean = false, var confirmed: Fit3250? = null
    ) {
        fun global(p: PointF)=PointF(p.x+ox,p.y+oy)
    }
    data class Session3250(
        val imageW: Int, val imageH: Int, val hboxMm: Float, val overInnerMm: Double,
        val midA: PointF, val midB: PointF,
        val odReal: Boolean, val oiReal: Boolean, val pupilSource: String,
        val od: Eye3250, val oi: Eye3250
    )
    data class Fit3250(
        val ok: Boolean, val reason: String, val contour: List<PointF> = emptyList(),
        val scale: Float = Float.NaN, val angle: Float = 0f,
        val coverage: Float = 0f, val p80Mm: Float = Float.NaN,
        val sectors: Int = 0, val boxErrorMm: Float = Float.NaN
    )

    private fun pts(ps: List<PointF>)=JSONArray().apply{
        ps.forEach{put(JSONArray().put(it.x.toDouble()).put(it.y.toDouble()))}
    }
    private fun points(a: JSONArray)=(0 until a.length()).map {
        val p=a.getJSONArray(it);PointF(p.getDouble(0).toFloat(),p.getDouble(1).toFloat())
    }
    private fun point(p:PointF)=JSONArray().put(p.x.toDouble()).put(p.y.toDouble())
    private fun readPoint(a:JSONArray)=PointF(a.getDouble(0).toFloat(),a.getDouble(1).toFloat())
    private fun zip(a:ByteArray):String {
        val o=ByteArrayOutputStream()
        GZIPOutputStream(o).use{it.write(a)}
        return Base64.encodeToString(o.toByteArray(),Base64.NO_WRAP)
    }
    private fun unzip(s:String)=GZIPInputStream(
        ByteArrayInputStream(Base64.decode(s,Base64.DEFAULT))).use{it.readBytes()}

    fun save(ctx: Context, s: Session3250):String? = try {
        require(s.imageW>0 && s.imageH>0 && s.hboxMm.isFinite() && s.hboxMm>0)
        fun eye(e:Eye3250)=JSONObject()
            .put("side",e.side).put("ox",e.ox).put("oy",e.oy)
            .put("w",e.w).put("h",e.h)
            .put("gray",zip(e.gray)).put("edge",zip(e.edge11))
            .put("fil",pts(e.baseFil)).put("official",pts(e.officialFilGlobal))
            .put("pupil",point(e.pupil)).put("scale",e.sourceScale.toDouble())
            .put("box",e.autoBox.json())
        val j=JSONObject().put("schema",1).put("w",s.imageW).put("h",s.imageH)
            .put("hbox",s.hboxMm.toDouble()).put("over",s.overInnerMm)
            .put("midA",point(s.midA)).put("midB",point(s.midB))
            .put("odReal",s.odReal).put("oiReal",s.oiReal)
            .put("src",s.pupilSource).put("od",eye(s.od)).put("oi",eye(s.oi))
        File.createTempFile("dnp_manual_",".json.gz",ctx.cacheDir).also{f->
            GZIPOutputStream(f.outputStream()).bufferedWriter().use{it.write(j.toString())}
        }.absolutePath
    }catch(t:Throwable){Log.e(TAG,"snapshotSaveFailed",t);null}

    fun load(path:String?):Session3250? = try {
        if(path.isNullOrBlank())return null
        val j=JSONObject(GZIPInputStream(File(path).inputStream()).bufferedReader()
            .use{it.readText()})
        require(j.getInt("schema")==1)
        fun eye(o:JSONObject):Eye3250 {
            val w=o.getInt("w");val h=o.getInt("h")
            val gray=unzip(o.getString("gray"));val edge=unzip(o.getString("edge"))
            require(w>0 && h>0 && gray.size==w*h && edge.size==w*h)
            val box=Box3250.read(o.getJSONObject("box"))
            require(box.valid(w,h))
            return Eye3250(o.getString("side"),o.getInt("ox"),o.getInt("oy"),
                w,h,gray,edge,points(o.getJSONArray("fil")),
                points(o.getJSONArray("official")),readPoint(o.getJSONArray("pupil")),
                o.getDouble("scale").toFloat(),box)
        }
        Session3250(j.getInt("w"),j.getInt("h"),j.getDouble("hbox").toFloat(),
            j.getDouble("over"),readPoint(j.getJSONArray("midA")),
            readPoint(j.getJSONArray("midB")),j.getBoolean("odReal"),
            j.getBoolean("oiReal"),j.getString("src"),
            eye(j.getJSONObject("od")),eye(j.getJSONObject("oi")))
    }catch(t:Throwable){Log.e(TAG,"snapshotLoadFailed",t);null}

    /**
     * INVERSO DE PRECAL:
     * Para cada rotación del FIL ORIGINAL, hallamos su H proyectado y
     * calculamos UNA escala uniforme s(theta) = H_box / H_fil_rotado(theta).
     * Así H corregido es la autoridad, V corregido es una restricción fija.
     * Sólo elegimos traslación / rotación que respeten las cuatro barras y
     * mejoren cobertura de la evidencia binaria #11. Nunca deformamos FIL.
     *
     * La geometría guardada en baseFil ya está en píxeles de V9; por tanto:
     * newPxPerMm = sourcePxPerMm * (H_box / H_baseFil_rotado).
     */
    fun fit(s:Session3250,e:Eye3250):Fit3250 {
        val box=e.box
        if(!box.valid(e.w,e.h) || e.baseFil.size<16 ||
            e.baseFil.any{!it.x.isFinite()||!it.y.isFinite()})
            return Fit3250(false,"BOX/FIL inválido")
        if(e.edge11.size!=e.w*e.h || e.edge11.none{it.toInt()!=0})
            return Fit3250(false,"Evidencia #11 no disponible")
        if(!s.hboxMm.isFinite() || s.hboxMm<=0f ||
            !e.sourceScale.isFinite() || e.sourceScale<=0f)
            return Fit3250(false,"HBOX físico o escala V9 inválidos")

        // Una sola transformada euclídea de distancia a #11 para TODAS
        // las poses; ni los comparativos #13/MIX ni Piece intervienen aquí.
        val edgeZero3250=ByteArray(e.w*e.h) { i ->
            if((e.edge11[i].toInt() and 255)!=0)0 else 255.toByte()
        }
        val src3250=Mat(e.h,e.w,CvType.CV_8UC1)
        val dst3250=Mat()
        val distances3250=try {
            src3250.put(0,0,edgeZero3250)
            Imgproc.distanceTransform(src3250,dst3250,Imgproc.DIST_L2,Imgproc.DIST_MASK_5)
            FloatArray(e.w*e.h).also { dst3250.get(0,0,it) }
        } finally {
            src3250.release()
            dst3250.release()
        }

        val base=Box3250.fromPoints(e.baseFil)
        val step=max(1,e.baseFil.size/200)
        val ids=(e.baseFil.indices step step).toList()
        val maxBoundaryErrorMm3250=0.85f
        var bestValid3250:Fit3250?=null
        var bestValidScore3250=Float.NEGATIVE_INFINITY
        var bestRejected3250:Fit3250?=null
        var bestRejectedScore3250=Float.NEGATIVE_INFINITY
        var geometricCandidates3250=0
        var countValid3250=0
        var angleCandidates3250=0

        // 0.25º, mismo nivel de refinamiento que la búsqueda V10.
        // El ángulo es RELATIVO al FIL ya colocado por V9.
        for(quarterDegree3250 in -60..60) {
            val deg=quarterDegree3250*0.25f
            val angle=Math.toRadians(deg.toDouble())
            val cosA=cos(angle).toFloat()
            val sinA=sin(angle).toFloat()

            // Primero proyectar el FIL sin cambiar SU escala.
            val rotated3250=e.baseFil.map { p ->
                val x=p.x-base.cx
                val y=p.y-base.cy
                PointF(x*cosA-y*sinA,x*sinA+y*cosA)
            }
            val projectedBox3250=Box3250.fromPoints(rotated3250)
            if(!projectedBox3250.width.isFinite()||projectedBox3250.width<=1f ||
                !projectedBox3250.height.isFinite()||projectedBox3250.height<=1f)
                continue

            // Inverso exacto: ancho proyectado a theta -> escala en pixeles.
            // El mismo factor multiplica X e Y (NO hay escala anisotrópica).
            val factor3250=box.width/projectedBox3250.width
            val scale3250=e.sourceScale*factor3250
            if(!scale3250.isFinite() || scale3250<1.5f || scale3250>20f ||
                abs(factor3250-1f)>0.30f)continue
            angleCandidates3250++

            val predictedV3250=projectedBox3250.height*factor3250
            // Una traslación no altera V. Si V no cabe en los límites
            // corregidos ni con la tolerancia residual, descartar ángulo.
            val verticalResidualPx3250=abs(predictedV3250-box.height)
            if(verticalResidualPx3250 > 2f*maxBoundaryErrorMm3250*scale3250)
                continue

            // Alinear el BOX proyectado con el BOX fijo, no con el
            // centroide de puntos (ambos centros pueden ser diferentes).
            val centeredTx3250=box.cx-projectedBox3250.cx*factor3250
            val centeredTy3250=box.cy-projectedBox3250.cy*factor3250
            val template3250=rotated3250.map{
                PointF(it.x*factor3250,it.y*factor3250)
            }
            val tol3250=(scale3250*0.65f).coerceIn(2f,11f)

            // Ajuste residual de traslación, sin mover ninguna barra.
            // Sólo se admite si el FIL sigue siendo compatible con BOX.
            for(ix in -1..1)for(iy in -2..2){
                val cxShift3250=ix*scale3250*0.25f
                val cyShift3250=iy*scale3250*0.25f
                val tx3250=centeredTx3250+cxShift3250
                val ty3250=centeredTy3250+cyShift3250
                val ps=template3250.map{PointF(it.x+tx3250,it.y+ty3250)}
                val bb=Box3250.fromPoints(ps)
                val err=max(max(abs(bb.l-box.l),abs(bb.r-box.r)),
                    max(abs(bb.t-box.t),abs(bb.b-box.b)))/scale3250
                if(!err.isFinite()||err>maxBoundaryErrorMm3250)continue
                geometricCandidates3250++

                var hits=0
                val dist=ArrayList<Float>(ids.size)
                val quadrants=BooleanArray(4)
                for(id in ids) {
                    val p=ps[id]
                    val x=p.x.roundToInt()
                    val y=p.y.roundToInt()
                    val nearest3250=if(x in 0 until e.w && y in 0 until e.h)
                        distances3250[y*e.w+x] else Float.POSITIVE_INFINITY
                    if(nearest3250<=tol3250) {
                        hits++
                        quadrants[(if(p.x>=box.cx)1 else 0)+
                            (if(p.y>=box.cy)2 else 0)]=true
                        dist.add(nearest3250/scale3250)
                    } else dist.add(2f*tol3250/scale3250)
                }
                val cov=hits.toFloat()/ids.size
                dist.sort()
                val p80=dist[(0.8f*(dist.size-1)).toInt()]
                val sectors=quadrants.count{it}
                val score=cov*3f-p80*0.5f-err*0.4f
                val valid3250=cov>=0.38f && sectors>=3 && p80<=1.2f
                val candidate3250=Fit3250(
                    valid3250,
                    if(valid3250)"VALIDATED" else "Cobertura insuficiente",
                    ps,scale3250,deg,cov,p80,sectors,err
                )
                if(valid3250) {
                    countValid3250++
                    if(score>bestValidScore3250){
                        bestValidScore3250=score
                        bestValid3250=candidate3250
                    }
                } else if(score>bestRejectedScore3250) {
                    bestRejectedScore3250=score
                    bestRejected3250=candidate3250
                }
            }
        }
        val best=bestValid3250 ?: bestRejected3250 ?: Fit3250(
            false,"Ninguna rotación explica H y V dentro del BOX fijo"
        )
        val predictedBox3250=best.contour.takeIf{it.size>=16}
            ?.let{Box3250.fromPoints(it)}
        val predictedV3250=predictedBox3250?.height ?: Float.NaN
        val verticalResidual3250=if(predictedV3250.isFinite()&&best.scale.isFinite()&&best.scale>0f)
            (predictedV3250-box.height)/best.scale else Float.NaN
        Log.d(TAG,"MANUAL_BOX_INVERSE3250["+e.side+"] "+
            "HboxPx="+box.width+" VboxPx="+box.height+
            " HphysicalMm="+s.hboxMm+
            " initialPxMm="+e.sourceScale+
            " selectedPxMm="+best.scale+
            " uniformFactor="+(best.scale/e.sourceScale)+
            " rotDeltaDeg="+best.angle+
            " projectedVPx="+predictedV3250+
            " verticalResidualMm="+verticalResidual3250+
            " candidateAngles="+angleCandidates3250+
            " boxCandidates="+geometricCandidates3250+
            " validatedCandidates="+countValid3250+
            " cov="+best.coverage+" sectors="+best.sectors+
            " p80mm="+best.p80Mm+" boxErrorMm="+best.boxErrorMm+
            " result="+best.reason)
        return best
    }

    fun recompute(s:Session3250,initial:MeasurementResult):MeasurementResult? {
        if((!s.od.adjusted&&!s.oi.adjusted)||
            (s.od.adjusted&&s.od.confirmed?.ok!=true)||
            (s.oi.adjusted&&s.oi.confirmed?.ok!=true))return null
        fun placed(e:Eye3250)=if(e.adjusted)e.confirmed!!.contour.map(e::global)
            else e.officialFilGlobal
        val od=placed(s.od);val oi=placed(s.oi)
        if(od.size<16||oi.size<16)return null
        val psOd=if(s.od.adjusted)s.od.confirmed!!.scale else initial.pxPerMmOd3250.toFloat()
        val psOi=if(s.oi.adjusted)s.oi.confirmed!!.scale else initial.pxPerMmOi3250.toFloat()
        if(!psOd.isFinite()||!psOi.isFinite()||psOd<=0||psOi<=0)return null

        // Auditoria: Y del render no participa de estas magnitudes.
        // Contorno y pupila comparten coordenadas de la FOTO COMPLETA.
        // El eye ROI-Y solo se suma a cada punto local UNA vez, en placed().
        fun auditY3250(e:Eye3250,points:List<PointF>,pxmm:Float):String {
            val bottomGlobalY3250=points.maxOf{it.y}
            val bottomLocalY3250=bottomGlobalY3250-e.oy
            val pupilLocalY3250=e.pupil.y-e.oy
            val expectedHeight3250=(bottomGlobalY3250-e.pupil.y)/pxmm
            return "eye="+e.side+
                " source="+(if(e.adjusted)"MANUAL_V10_11" else "AUTOMATIC_PIECE")+
                " roiTopGlobal="+e.oy+
                " pupilGlobalY="+e.pupil.y+" pupilLocalY="+pupilLocalY3250+
                " bottomGlobalY="+bottomGlobalY3250+
                " bottomLocalY="+bottomLocalY3250+
                " bottomMinusPupilPx="+(bottomGlobalY3250-e.pupil.y)+
                " pxPerMm="+pxmm+" computedHeightMm="+expectedHeight3250
        }
        Log.d(TAG,"MANUAL_METRIC_Y_CONTRACT3250 "+auditY3250(s.od,od,psOd))
        Log.d(TAG,"MANUAL_METRIC_Y_CONTRACT3250 "+auditY3250(s.oi,oi,psOi))
        Log.d(TAG,"MANUAL_METRIC_Y_CROSS_EYE3250 pupilDyGlobalPx="+
            (s.oi.pupil.y-s.od.pupil.y)+" roiTopDy="+(s.oi.oy-s.od.oy)+
            " bothEyesUseSameGlobalY=true")

        val mid=DnpFacePipeline3250.Midline3250(s.midA,s.midB,"MANUAL_FROZEN",false)
        val pick=DnpFacePipeline3250.PupilPick(s.od.pupil,s.oi.pupil,s.odReal,s.oiReal,s.pupilSource)
        val pm=DnpFacePipeline3250.PupilsMidPack3250(
            s.od.pupil,s.oi.pupil,s.odReal,s.oiReal,s.odReal&&s.oiReal,
            mid,mid.xAt((s.od.pupil.y+s.oi.pupil.y)/2,s.imageW),
            (s.od.pupil.y+s.oi.pupil.y)/2,s.od.pupil,s.oi.pupil,pick
        )
        val f=DnpFacePipeline3250.FitPack3250(
            pxPerMmFaceD=initial.pxPerMmFace3250,
            pxPerMmOd3250=psOd,pxPerMmOi3250=psOi,
            placedOdUsed=od,placedOiUsed=oi,
            finalBottomOdYpx3250=od.maxOf{it.y},finalBottomOiYpx3250=oi.maxOf{it.y},
            fitSourceOd3250=if(s.od.adjusted)"MANUAL_BOX_V10_VERIFIED" else initial.metricSourceOd3250,
            fitSourceOi3250=if(s.oi.adjusted)"MANUAL_BOX_V10_VERIFIED" else initial.metricSourceOi3250,
            metricStatusOd3250=if(s.od.adjusted)"MANUAL_CONFIRMED" else initial.metricStatusOd3250,
            metricStatusOi3250=if(s.oi.adjusted)"MANUAL_CONFIRMED" else initial.metricStatusOi3250,
            metricReasonOd3250=if(s.od.adjusted)"BOX_FIXED_EVIDENCE11_OK" else initial.metricReasonOd3250,
            metricReasonOi3250=if(s.oi.adjusted)"BOX_FIXED_EVIDENCE11_OK" else initial.metricReasonOi3250,
            dbgPath3250=null
        )
        val m=DnpFaceMetrics3250.computeMetricsFromDimensions3250(
            imageW=s.imageW,imageH=s.imageH,pm=pm,fit=f,pupilSrc=s.pupilSource,
            hboxFilMm3250=s.hboxMm.toDouble(),
            filOverInnerMmPerSide3250=s.overInnerMm
        )
        return initial.copy(
            pxPerMmOd3250=m.pxPerMmOd3250,pxPerMmOi3250=m.pxPerMmOi3250,
            dnpOdMm=m.dnpOdMm,dnpOiMm=m.dnpOiMm,
            altOdMm=m.heightOdMm,altOiMm=m.heightOiMm,
            diamUtilOdMm=m.diamUtilOdMm,diamUtilOiMm=m.diamUtilOiMm,
            puenteMm=m.bridgeMm,puenteOmaMm3250=m.bridgeOmaMm,
            puentePupilLineMm3250=m.bridgePupilLineMm,
            puenteDnpMm3250=m.bridgeDnpMm,
            metricStatusOd3250=m.metricStatusOd3250,metricStatusOi3250=m.metricStatusOi3250,
            metricSourceOd3250=m.metricSourceOd3250,metricSourceOi3250=m.metricSourceOi3250,
            metricReasonOd3250=m.metricReasonOd3250,metricReasonOi3250=m.metricReasonOi3250
        )
    }
}
