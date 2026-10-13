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
 * BOX manual: los cuatro limites quedan fijos (HBOX y VBOX conjuntamente).
 * FASE A: conservar la escala V9 original, buscar giro/traslacion que
 * expliquen ambos tamaños y los cuatro bordes.
 * FASE B: solo si A no logra un calce validado, permitir UNA escala uniforme.
 * Nunca deformar el FIL ni aceptar sin evidencia fisica #11.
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
        val od: Eye3250, val oi: Eye3250,
        // Recorte COLOR de la foto original: referencia GLOBAL para OD/OI.
        // No participa del calculo. Solo render y edición.
        val photoLeft: Int = 0,
        val photoTop: Int = 0,
        val photoJpeg: ByteArray = byteArrayOf()
    )
    data class Fit3250(
        val ok: Boolean, val reason: String, val contour: List<PointF> = emptyList(),
        val scale: Float = Float.NaN, val angle: Float = 0f,
        val coverage: Float = 0f, val p80Mm: Float = Float.NaN,
        val sectors: Int = 0, val boxErrorMm: Float = Float.NaN,
        val phase: String = "UNVALIDATED"
    )

    private data class PhaseResult3250(
        val phase: String,
        val valid: Fit3250?,
        val rejected: Fit3250?,
        val angleCount: Int,
        val boxCount: Int,
        val validatedCount: Int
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
            .put("photoLeft",s.photoLeft).put("photoTop",s.photoTop)
            .put("photoJpeg",Base64.encodeToString(s.photoJpeg,Base64.NO_WRAP))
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
            eye(j.getJSONObject("od")),eye(j.getJSONObject("oi")),
            j.optInt("photoLeft",0),j.optInt("photoTop",0),
            j.optString("photoJpeg","").takeIf { it.isNotEmpty() }
                ?.let { Base64.decode(it,Base64.DEFAULT) } ?: byteArrayOf()
        )
    }catch(t:Throwable){Log.e(TAG,"snapshotLoadFailed",t);null}

    /**
     * BOX INVERSO, con prioridad a la escala ORIGINAL V9.
     *
     * Fase A: factor=1.0 siempre. La rotacion puede explicar simultaneamente
     * HBOX y VBOX del BOX manual sin modificar px/mm.
     *
     * Solo si A no supera geometria + cobertura #11:
     * Fase B: para cada angulo, factor=H_BOX/H_FIL_ROTADO, aplicado igualmente
     * a X e Y (NUNCA dos escalas ni deformacion).
     *
     * Ambas fases comparten las mismas restricciones de HBOX, VBOX, cuatro barras,
     * cobertura, sectores y p80. Una pose valida de A gana SIEMPRE sobre B.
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

        // #11 es la UNICA evidencia para el ajuste manual.
        // Transformada de distancia calculada una vez y usada en ambas fases.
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
        val minCoverage3250=0.38f
        val maxP80Mm3250=1.2f

        fun solvePhase3250(keepOriginalScale3250:Boolean):PhaseResult3250 {
            val phase3250=if(keepOriginalScale3250)"ORIGINAL_SCALE"
                else "UNIFORM_RESCALE"
            var bestValid3250:Fit3250?=null
            var bestValidScore3250=Float.NEGATIVE_INFINITY
            var bestRejected3250:Fit3250?=null
            var bestRejectedScore3250=Float.NEGATIVE_INFINITY
            var geometricCandidates3250=0
            var countValid3250=0
            var angleCandidates3250=0

            // Giro RELATIVO a la forma V9. Misma malla angular en A y B.
            for(quarterDegree3250 in -60..60) {
                val deg3250=quarterDegree3250*0.25f
                val angle3250=Math.toRadians(deg3250.toDouble())
                val cosA3250=cos(angle3250).toFloat()
                val sinA3250=sin(angle3250).toFloat()
                val rotated3250=e.baseFil.map { p3250 ->
                    val x3250=p3250.x-base.cx
                    val y3250=p3250.y-base.cy
                    PointF(x3250*cosA3250-y3250*sinA3250,
                        x3250*sinA3250+y3250*cosA3250)
                }
                val projected3250=Box3250.fromPoints(rotated3250)
                if(!projected3250.width.isFinite()||projected3250.width<=1f ||
                    !projected3250.height.isFinite()||projected3250.height<=1f)
                    continue

                val factor3250=if(keepOriginalScale3250)1f
                    else box.width/projected3250.width
                val scale3250=e.sourceScale*factor3250
                if(!scale3250.isFinite()||scale3250<1.5f||scale3250>20f||
                    !factor3250.isFinite()||abs(factor3250-1f)>0.30f)
                    continue
                angleCandidates3250++

                // HBOX y VBOX se prueban juntos. No se permite solucionar HBOX
                // rompiendo VBOX o desplazando arbitrariamente un extremo.
                val predictedH3250=projected3250.width*factor3250
                val predictedVbox3250=projected3250.height*factor3250
                val allowedDimensionGapPx3250=2f*maxBoundaryErrorMm3250*scale3250
                if(abs(predictedH3250-box.width)>allowedDimensionGapPx3250 ||
                    abs(predictedVbox3250-box.height)>allowedDimensionGapPx3250)
                    continue

                val txCenter3250=box.cx-projected3250.cx*factor3250
                val tyCenter3250=box.cy-projected3250.cy*factor3250
                val template3250=rotated3250.map{
                    PointF(it.x*factor3250,it.y*factor3250)
                }
                val tolerancePx3250=(scale3250*0.65f).coerceIn(2f,11f)
                // Translacion residual restringida: las barras nunca se mueven.
                for(ix3250 in -1..1) for(iy3250 in -2..2) {
                    val tx3250=txCenter3250+ix3250*scale3250*0.25f
                    val ty3250=tyCenter3250+iy3250*scale3250*0.25f
                    val placed3250=template3250.map{
                        PointF(it.x+tx3250,it.y+ty3250)
                    }
                    val fitBox3250=Box3250.fromPoints(placed3250)
                    val maxSideGapMm3250=max(
                        max(abs(fitBox3250.l-box.l),abs(fitBox3250.r-box.r)),
                        max(abs(fitBox3250.t-box.t),abs(fitBox3250.b-box.b))
                    )/scale3250
                    if(!maxSideGapMm3250.isFinite() ||
                        maxSideGapMm3250>maxBoundaryErrorMm3250)
                        continue
                    geometricCandidates3250++

                    var supported3250=0
                    val errorsMm3250=ArrayList<Float>(ids.size)
                    val quadrants3250=BooleanArray(4)
                    for(id3250 in ids) {
                        val p3250=placed3250[id3250]
                        val x3250=p3250.x.roundToInt()
                        val y3250=p3250.y.roundToInt()
                        val nearestPx3250=
                            if(x3250 in 0 until e.w && y3250 in 0 until e.h)
                                distances3250[y3250*e.w+x3250]
                            else Float.POSITIVE_INFINITY
                        if(nearestPx3250<=tolerancePx3250) {
                            supported3250++
                            quadrants3250[
                                (if(p3250.x>=box.cx)1 else 0)+
                                (if(p3250.y>=box.cy)2 else 0)
                            ]=true
                            errorsMm3250.add(nearestPx3250/scale3250)
                        } else errorsMm3250.add(2f*tolerancePx3250/scale3250)
                    }
                    val coverage3250=supported3250.toFloat()/ids.size
                    errorsMm3250.sort()
                    val p80Mm3250=errorsMm3250[
                        (0.8f*(errorsMm3250.size-1)).toInt()
                    ]
                    val sectors3250=quadrants3250.count{it}
                    val valid3250=coverage3250>=minCoverage3250 &&
                        sectors3250>=3 && p80Mm3250<=maxP80Mm3250
                    // La compatibilidad geométrica es un filtro obligatorio.
                    // En caso de empate, preferir mejor soporte físico #11.
                    val score3250=coverage3250*3f-
                        p80Mm3250*0.5f-maxSideGapMm3250*0.4f
                    val result3250=Fit3250(
                        ok=valid3250,
                        reason=if(valid3250)"VALIDATED" else "Cobertura insuficiente",
                        contour=placed3250,scale=scale3250,angle=deg3250,
                        coverage=coverage3250,p80Mm=p80Mm3250,
                        sectors=sectors3250,boxErrorMm=maxSideGapMm3250,
                        phase=phase3250
                    )
                    if(valid3250) {
                        countValid3250++
                        if(score3250>bestValidScore3250) {
                            bestValidScore3250=score3250
                            bestValid3250=result3250
                        }
                    } else if(score3250>bestRejectedScore3250) {
                        bestRejectedScore3250=score3250
                        bestRejected3250=result3250
                    }
                }
            }
            return PhaseResult3250(phase3250,bestValid3250,bestRejected3250,
                angleCandidates3250,geometricCandidates3250,countValid3250)
        }

        val original3250=solvePhase3250(keepOriginalScale3250=true)
        // NO buscar una nueva escala si la primera ya da calce válido.
        val rescaled3250=if(original3250.valid==null)
            solvePhase3250(keepOriginalScale3250=false)
        else null
        val best3250=original3250.valid ?: rescaled3250?.valid
            ?: rescaled3250?.rejected ?: original3250.rejected
            ?: Fit3250(false,"Ninguna rotación explica HBOX y VBOX con el BOX fijo")
        val projectedBox3250=best3250.contour.takeIf{it.size>=16}
            ?.let{Box3250.fromPoints(it)}
        val residualHMm3250=
            if(projectedBox3250!=null&&best3250.scale.isFinite()&&best3250.scale>0f)
                (projectedBox3250.width-box.width)/best3250.scale
            else Float.NaN
        val residualVboxMm3250=
            if(projectedBox3250!=null&&best3250.scale.isFinite()&&best3250.scale>0f)
                (projectedBox3250.height-box.height)/best3250.scale
            else Float.NaN
        Log.d(TAG,"MANUAL_BOX_PHASES3250["+e.side+"] "+
            "phaseAOriginalValid="+(original3250.valid!=null)+
            " phaseABoxCandidates="+original3250.boxCount+
            " phaseAValid="+original3250.validatedCount+
            " phaseBExecuted="+(rescaled3250!=null)+
            " phaseBBoxCandidates="+(rescaled3250?.boxCount ?: 0)+
            " phaseBValid="+(rescaled3250?.validatedCount ?: 0)+
            " phaseChosen="+best3250.phase+
            " hboxPx="+box.width+" vboxPx="+box.height+
            " sourcePxMm="+e.sourceScale+" finalPxMm="+best3250.scale+
            " scaleDeltaPct="+(100f*(best3250.scale/e.sourceScale-1f))+
            " rotDeg="+best3250.angle+
            " residualHMm="+residualHMm3250+
            " residualVboxMm="+residualVboxMm3250+
            " cov="+best3250.coverage+
            " sectors="+best3250.sectors+" p80Mm="+best3250.p80Mm+
            " maxSideErrorMm="+best3250.boxErrorMm+
            " approved="+best3250.ok)
        return best3250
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
