package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.PointF
import android.graphics.Rect
import android.util.Base64
import android.util.Log
import com.dg.precaldnp.model.MeasurementResult
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.*

/**
 * BOX manual: reproyección X/Y del FIL visible sobre límites fijados
 * por el operador. Schema 3 recalibra una pose común; no exige evidencia EdgeMap.
 */
object ManualBoxSession3250 {
    private const val TAG = "MANUAL_BOX3250"
    private const val COMPOSED_SOURCE_3250 = "PRECAL_WHITE_CYAN_SELECTION_BAND"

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
        val gray: ByteArray, val composedEdge3250: ByteArray,
        val baseFil: List<PointF>, val officialFilGlobal: List<PointF>,
        val pupil: PointF, val sourceScale: Float,
        val autoBox: Box3250, var box: Box3250 = autoBox,
        var adjusted: Boolean = false, var confirmed: Fit3250? = null,
        // Exact FLAT Precal FIL used only for displays, never for fitting.
        val visibleFlatFilGlobal3250: List<PointF> = emptyList(),
        // The photographic Y difference belongs EXCLUSIVELY to the BOX
        // lines drawn in manual verification, not to FIL, RGB or metrics.
        val visualPhotoDeltaYMm3250: Float = 0f,
        val visualPxPerMmY3250: Float = Float.NaN
    ) {
        fun global(p: PointF)=PointF(p.x+ox,p.y+oy)
    }

    /**
     * Visual-only transformation around the BOX center. Y-delta is measured
     * in mm and converted using the EXISTING pose scale. This MUST NOT
     * modify autoBox, box, measured FIL, px/mm or the metric inverse.
     * Physical bridge correction is deliberately absent on both axes.
     */
    private fun visualHalfHeightDelta3250(e:Eye3250):Float {
        require(e.visualPhotoDeltaYMm3250.isFinite())
        if(e.visualPhotoDeltaYMm3250==0f)return 0f
        require(e.visualPxPerMmY3250.isFinite()&&e.visualPxPerMmY3250>0f) {
            "MANUAL_BOX_VISUAL_Y_SCALE_MISSING"
        }
        return e.visualPhotoDeltaYMm3250*e.visualPxPerMmY3250*.5f
    }

    fun visualBox3250(e:Eye3250,metricBox:Box3250=e.box):Box3250 {
        val halfDeltaPx3250=visualHalfHeightDelta3250(e)
        return metricBox.copy(t=metricBox.t-halfDeltaPx3250,
            b=metricBox.b+halfDeltaPx3250)
    }

    /** Inverse of the display-only guide for manual dragging. */
    fun metricBoxFromVisual3250(e:Eye3250,visualBox:Box3250):Box3250 {
        val halfDeltaPx3250=visualHalfHeightDelta3250(e)
        return visualBox.copy(t=visualBox.t+halfDeltaPx3250,
            b=visualBox.b-halfDeltaPx3250)
    }

    /** Recorte propio del ojo; nunca hereda el ROI binocular como vista. */
    fun prepareEye3250(side3250:String,roi3250:Rect,gray3250:ByteArray,composedEdge3250:ByteArray,
                       global3250:List<PointF>,pupil3250:PointF,scale3250:Float,
                       imageW3250:Int,imageH3250:Int):Eye3250? {
        if(global3250.size<16 || !scale3250.isFinite() || scale3250<=0f ||
            global3250.any{!it.x.isFinite() || !it.y.isFinite() ||
                it.x<0f || it.y<0f || it.x>imageW3250 || it.y>imageH3250} ||
            gray3250.size!=roi3250.width()*roi3250.height() ||
            composedEdge3250.size!=gray3250.size)return null
        val pad3250=max(16f,10f*scale3250)
        val left3250=floor(min(global3250.minOf{it.x},pupil3250.x)-pad3250).toInt().coerceAtLeast(0)
        val top3250=floor(min(global3250.minOf{it.y},pupil3250.y)-pad3250).toInt().coerceAtLeast(0)
        val right3250=ceil(max(global3250.maxOf{it.x},pupil3250.x)+pad3250).toInt().coerceAtMost(imageW3250)
        val bottom3250=ceil(max(global3250.maxOf{it.y},pupil3250.y)+pad3250).toInt().coerceAtMost(imageH3250)
        val w3250=right3250-left3250;val h3250=bottom3250-top3250
        if(w3250<=0 || h3250<=0)return null
        fun rebase3250(bytes3250:ByteArray):ByteArray {
            val rebased3250=ByteArray(w3250*h3250)
            val l3250=max(left3250,roi3250.left);val r3250=min(right3250,roi3250.right)
            for(y3250 in max(top3250,roi3250.top) until min(bottom3250,roi3250.bottom)) {
                if(r3250<=l3250)break
                bytes3250.copyInto(rebased3250,
                    (y3250-top3250)*w3250+l3250-left3250,
                    (y3250-roi3250.top)*roi3250.width()+l3250-roi3250.left,
                    (y3250-roi3250.top)*roi3250.width()+r3250-roi3250.left)
            }
            return rebased3250
        }
        val local3250=global3250.map{PointF(it.x-left3250,it.y-top3250)}
        val box3250=Box3250.fromPoints(local3250)
        if(!box3250.valid(w3250,h3250))return null
        return Eye3250(side3250,left3250,top3250,w3250,h3250,
            rebase3250(gray3250),rebase3250(composedEdge3250),local3250,
            global3250.map{PointF(it.x,it.y)},PointF(pupil3250.x,pupil3250.y),scale3250,box3250)
    }

    data class Session3250(
        val imageW: Int, val imageH: Int, val hboxMm: Float,
        val midA: PointF, val midB: PointF,
        val odReal: Boolean, val oiReal: Boolean, val pupilSource: String,
        val od: Eye3250, val oi: Eye3250,
        // Recorte COLOR de la foto original: referencia GLOBAL para OD/OI.
        // No participa del calculo. Solo render y edición.
        val photoLeft: Int = 0,
        val photoTop: Int = 0,
        val photoJpeg: ByteArray = byteArrayOf(),
        val metricFrame3250: WorkMaskMetricFrame3250? = null,
        val bridgeContactsGlobal3250: List<PointF> = emptyList(),
        val bridgeCalibrated3250: Boolean = true,
        val bridgeScaleFactor3250: Float = Float.NaN,
        // Precal bridge never changes when the user adjusts the FACE BOX.
        // NaN means old snapshots, not an invented corrected measurement.
        val precalBridgeDisplayMm3250: Double = Double.NaN,
        val precalBridgeSource3250: String = "UNAVAILABLE",
        // Display-only per-eye R0 residual from the normalized Precal plane.
        // Not an additional rotation of the measured/photo/OMA FIL.
        val precalR0OdRad3250: Float = Float.NaN,
        val precalR0OiRad3250: Float = Float.NaN,
        val boxTrial3250:String?=null
    )
    data class Fit3250(
        val ok: Boolean, val reason: String, val contour: List<PointF> = emptyList(),
        val scale: Float = Float.NaN, val angle: Float = 0f,
        val coverage: Float = 0f, val p80Mm: Float = Float.NaN,
        val sectors: Int = 0, val boxErrorMm: Float = Float.NaN,
        val phase: String = "UNVALIDATED"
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
            .put("gray",zip(e.gray)).put("edge",zip(e.composedEdge3250))
            .put("fil",pts(e.baseFil)).put("official",pts(e.officialFilGlobal))
            .put("visibleFlatFil",pts(e.visibleFlatFilGlobal3250))
            .put("visualPhotoDeltaYMm3250",e.visualPhotoDeltaYMm3250.toDouble())
            .put("visualPxPerMmY3250",e.visualPxPerMmY3250.takeIf {it.isFinite()&&it>0f}
                ?.toDouble()?:JSONObject.NULL)
            .put("pupil",point(e.pupil)).put("scale",e.sourceScale.toDouble())
            .put("box",e.autoBox.json()).put("editedBox",e.box.json())
        val j=JSONObject().put("schema",if(s.metricFrame3250==null)2 else 3)
            .put("evidenceSource3250",if(s.metricFrame3250==null)COMPOSED_SOURCE_3250 else "WORKMASK_RGB_FINAL_POSE")
            .put("globalToMm3250",s.metricFrame3250?.let {JSONArray(it.globalToMm3250)}?:JSONObject.NULL)
            .put("bridgeContactsGlobal3250",pts(s.bridgeContactsGlobal3250))
            .put("bridgeCalibrated3250",s.bridgeCalibrated3250)
            .put("bridgeScaleFactor3250",s.bridgeScaleFactor3250.takeIf {it.isFinite()}?.toDouble()?:JSONObject.NULL)
            .put("precalBridgeDisplayMm3250",s.precalBridgeDisplayMm3250.takeIf {it.isFinite()}?:JSONObject.NULL)
            .put("precalBridgeSource3250",s.precalBridgeSource3250)
            .put("precalR0OdRad3250",s.precalR0OdRad3250.takeIf {it.isFinite()}?.toDouble() ?: JSONObject.NULL)
            .put("precalR0OiRad3250",s.precalR0OiRad3250.takeIf {it.isFinite()}?.toDouble() ?: JSONObject.NULL)
            .put("boxTrial3250",s.boxTrial3250)
            .put("w",s.imageW).put("h",s.imageH)
            .put("hbox",s.hboxMm.toDouble())
            .put("midA",point(s.midA)).put("midB",point(s.midB))
            .put("odReal",s.odReal).put("oiReal",s.oiReal)
            .put("src",s.pupilSource).put("od",eye(s.od)).put("oi",eye(s.oi))
            .put("photoLeft",s.photoLeft).put("photoTop",s.photoTop)
            .put("photoJpeg",Base64.encodeToString(s.photoJpeg,Base64.NO_WRAP))
        File.createTempFile("dnp_manual_",".json.gz",ctx.cacheDir).also{f->
            GZIPOutputStream(f.outputStream()).bufferedWriter().use{it.write(j.toString())}
        }.absolutePath
    }catch(t:Throwable){Log.e(TAG,"snapshotSaveFailed",t);null}

    fun load(path:String?):Session3250? {
        if(path.isNullOrBlank())return null
        return try {
        val j=JSONObject(GZIPInputStream(File(path).inputStream()).bufferedReader()
            .use{it.readText()})
        val workmatch3250=j.getInt("schema")==3&&j.optString("evidenceSource3250")=="WORKMASK_RGB_FINAL_POSE"
        require(workmatch3250 || (j.getInt("schema")==2 && j.optString("evidenceSource3250")==COMPOSED_SOURCE_3250)) {
            "manual_session_requires_registered_precal_rgb_composition_repeat_capture"
        }
        fun eye(o:JSONObject):Eye3250 {
            val w=o.getInt("w");val h=o.getInt("h")
            val gray=unzip(o.getString("gray"));val edge=unzip(o.getString("edge"))
            require(w>0 && h>0 && gray.size==w*h && edge.size==w*h)
            val box=Box3250.read(o.getJSONObject("box"))
            require(box.valid(w,h))
            val edited=o.optJSONObject("editedBox")?.let(Box3250::read)?:box
            require(edited.valid(w,h))
            return Eye3250(o.getString("side"),o.getInt("ox"),o.getInt("oy"),
                w,h,gray,edge,points(o.getJSONArray("fil")),
                points(o.getJSONArray("official")),readPoint(o.getJSONArray("pupil")),
                o.getDouble("scale").toFloat(),box,edited,edited!=box,
                visibleFlatFilGlobal3250=o.optJSONArray("visibleFlatFil")
                    ?.let(::points) ?: emptyList(),
                visualPhotoDeltaYMm3250=o.optDouble("visualPhotoDeltaYMm3250",0.0).toFloat()
                    .also{ require(it.isFinite()) },
                visualPxPerMmY3250=o.optDouble("visualPxPerMmY3250",Double.NaN).toFloat()
                    .also{ if(o.optDouble("visualPhotoDeltaYMm3250",0.0)!=0.0)
                        require(it.isFinite()&&it>0f) })
        }
        if (j.has("over")) Log.i(TAG,"LEGACY_BRIDGE_INSET_IGNORED3250 value=${j.getDouble("over")} rawBridge=true")
        Session3250(j.getInt("w"),j.getInt("h"),j.getDouble("hbox").toFloat(),
            readPoint(j.getJSONArray("midA")),
            readPoint(j.getJSONArray("midB")),j.getBoolean("odReal"),
            j.getBoolean("oiReal"),j.getString("src"),
            eye(j.getJSONObject("od")),eye(j.getJSONObject("oi")),
            j.optInt("photoLeft",0),j.optInt("photoTop",0),
            j.optString("photoJpeg","").takeIf { it.isNotEmpty() }
                ?.let { Base64.decode(it,Base64.DEFAULT) } ?: byteArrayOf(),
            metricFrame3250=if(workmatch3250)j.getJSONArray("globalToMm3250").let {a->
                WorkMaskMetricFrame3250((0 until a.length()).map {a.getDouble(it)})
            }else null,
            bridgeContactsGlobal3250=if(workmatch3250)points(j.getJSONArray("bridgeContactsGlobal3250")).also {
                require(it.size<=2&&it.all {p->p.x.isFinite()&&p.y.isFinite()})
            }else emptyList(),
            bridgeCalibrated3250=j.optBoolean("bridgeCalibrated3250",true),
            bridgeScaleFactor3250=j.optDouble("bridgeScaleFactor3250",Double.NaN).toFloat(),
            precalBridgeDisplayMm3250=j.optDouble("precalBridgeDisplayMm3250",Double.NaN),
            precalBridgeSource3250=j.optString("precalBridgeSource3250","UNAVAILABLE"),
            precalR0OdRad3250=j.optDouble("precalR0OdRad3250",Double.NaN).toFloat(),
            precalR0OiRad3250=j.optDouble("precalR0OiRad3250",Double.NaN).toFloat(),
            boxTrial3250=j.opt("boxTrial3250") as? String
        ).also {s->listOf(s.od,s.oi).filter {it.adjusted}.forEach {it.confirmed=fit(s,it)}}
    }catch(t:Throwable){Log.e(TAG,"snapshotLoadFailed",t);null}
    }

    /**
     * Contorno objetivo del BOX sobre la proyección YA VISIBLE.
     * En schema 3 es una observación; composition3250 obtiene la pose común.
     *
     * El FIL oficial está colocado en la foto; su pose no se busca de nuevo.
     * Los cuatro límites del BOX son la autoridad de posición y tamaño.
     * Escalamos X e Y por separado en ejes de IMAGEN (sin rotación nueva).
     * El recorte de la composición no participa de la decisión ni de la geometría del BOX manual.
     */
    fun projectCurrentBox3250(e:Eye3250):List<PointF>? {
        val target3250=e.box
        val origin3250=e.autoBox
        if(!target3250.valid(e.w,e.h) || !origin3250.valid(e.w,e.h) ||
            e.officialFilGlobal.size<16 ||
            e.officialFilGlobal.any{!it.x.isFinite()||!it.y.isFinite()})return null
        val sx3250=target3250.width/origin3250.width
        val sy3250=target3250.height/origin3250.height
        if(!sx3250.isFinite()||!sy3250.isFinite()||
            sx3250<=0f||sy3250<=0f)return null

        return e.officialFilGlobal.map{p3250->
            // Coordenadas del FIL que se dibuja en amarillo, pasadas al ROI.
            val x3250=p3250.x-e.ox
            val y3250=p3250.y-e.oy
            PointF(
                target3250.cx+(x3250-origin3250.cx)*sx3250,
                target3250.cy+(y3250-origin3250.cy)*sy3250
            )
        }.takeIf{points3250->
            points3250.all{it.x.isFinite()&&it.y.isFinite()}
        }
    }

    fun fit(s:Session3250,e:Eye3250):Fit3250 {
        if(!s.hboxMm.isFinite()||s.hboxMm<=0f||
            !e.sourceScale.isFinite()||e.sourceScale<=0f)
            return Fit3250(false,"Calibración horizontal inválida")

        val projected3250=projectCurrentBox3250(e)
            ?:return Fit3250(false,"BOX o FIL proyectado inválido")
        val actual3250=Box3250.fromPoints(projected3250)
        val target3250=e.box
        val maxGapPx3250=max(
            max(abs(actual3250.l-target3250.l),abs(actual3250.r-target3250.r)),
            max(abs(actual3250.t-target3250.t),abs(actual3250.b-target3250.b))
        )
        // Único control: que la proyección numérica reproduzca los límites.
        val geometryOk3250=maxGapPx3250.isFinite()&&maxGapPx3250<=0.25f
        val sx3250=target3250.width/e.autoBox.width
        val sy3250=target3250.height/e.autoBox.height
        Log.d(TAG,"MANUAL_BOX_AXIS_RESCALE3250["+e.side+"] "+
            "source=VISIBLE_OFFICIAL_FIL targetBoxOnly=true rotDeltaDeg=0 "+
            "scaleX=$sx3250 scaleY=$sy3250 "+
            "originalBoxPx=${e.autoBox.width}x${e.autoBox.height} "+
            "correctedBoxPx=${target3250.width}x${target3250.height} "+
            "horizontalPxMm=${e.sourceScale} maxSideGapPx=$maxGapPx3250 "+
            "evidenceGate=false approved=$geometryOk3250")
        return Fit3250(
            ok=geometryOk3250,
            reason=if(geometryOk3250)"BOX_MANUAL_PROYECTADO"
                   else "Proyección inconsistente con los cuatro límites",
            contour=projected3250,
            // Referencia horizontal de la foto: no recalibrar desde el BOX.
            scale=e.sourceScale,
            angle=0f,
            boxErrorMm=maxGapPx3250/e.sourceScale,
            phase="FIXED_POSE_XY_RESCALE"
        )
    }

    data class Composition3250(val frame3250:WorkMaskMetricFrame3250,
        val od3250:List<PointF>,val oi3250:List<PointF>,val rmsPx3250:Double)

    /** Both edited BOXes are observations of ONE front. Fit translation and
     * source-axis X/Y scales, retaining the original roll and reflection.
     * Source FIL millimetres never change. No per-eye metric calibration. */
    fun composition3250(s:Session3250):Composition3250? {
        val old=s.metricFrame3250?:return null
        if(!s.od.adjusted&&!s.oi.adjusted)return Composition3250(old,s.od.officialFilGlobal,s.oi.officialFilGlobal,0.0)
        val pairs=ArrayList<Pair<PointF,PointF>>()
        for(e in listOf(s.od,s.oi).filter {if(it.side=="OD")s.odReal else s.oiReal}) {
            val target=if(e.adjusted)projectCurrentBox3250(e)?.map(e::global)?:return null
                else e.officialFilGlobal
            if(target.size!=e.officialFilGlobal.size)return null
            e.officialFilGlobal.zip(target).forEach {(a,b)->pairs.add(old.toMm3250(a) to b)}
        }
        if(pairs.size<16)return null
        val mx=pairs.map {it.first.x.toDouble()}.average();val my=pairs.map {it.first.y.toDouble()}.average()
        val tx=pairs.map {it.second.x.toDouble()}.average();val ty=pairs.map {it.second.y.toDouble()}.average()
        val inverse=old.globalToMm3250;val inverseDet=inverse[0]*inverse[4]-inverse[1]*inverse[3]
        val ux=inverse[4]/inverseDet/old.pxPerMmX3250;val uy=-inverse[3]/inverseDet/old.pxPerMmX3250
        val vx=-inverse[1]/inverseDet/old.pxPerMmY3250;val vy=inverse[0]/inverseDet/old.pxPerMmY3250
        var xx=0.0;var yy=0.0;var xy=0.0;var bx=0.0;var by=0.0
        for((a,b)in pairs) {
            val dx=a.x-mx;val dy=a.y-my;val px=b.x-tx;val py=b.y-ty
            xx+=dx*dx*(ux*ux+uy*uy);yy+=dy*dy*(vx*vx+vy*vy)
            xy+=dx*dy*(ux*vx+uy*vy)
            bx+=dx*(px*ux+py*uy);by+=dy*(px*vx+py*vy)
        }
        val normalDet=xx*yy-xy*xy
        if(!normalDet.isFinite()||normalDet<=1e-12)return null
        val sx=(bx*yy-by*xy)/normalDet;val sy=(by*xx-bx*xy)/normalDet
        if(!sx.isFinite()||!sy.isFinite()||sx<=0||sy<=0)return null
        val a=ux*sx;val b=vx*sy;val c=uy*sx;val d=vy*sy
        val px=tx-a*mx-b*my;val py=ty-c*mx-d*my;val det=a*d-b*c
        if(!det.isFinite()||abs(det)<=1e-12)return null
        val frame=WorkMaskMetricFrame3250(listOf(d/det,-b/det,(b*py-d*px)/det,
            -c/det,a/det,(c*px-a*py)/det))
        fun mapped(e:Eye3250)=e.officialFilGlobal.map {frame.toGlobal3250(old.toMm3250(it))}
        val rms=sqrt(pairs.sumOf {(q,p)->val v=frame.toGlobal3250(q)
            (v.x-p.x).toDouble().pow(2)+(v.y-p.y).toDouble().pow(2)}/pairs.size)
        return Composition3250(frame,mapped(s.od),mapped(s.oi),rms)
    }

    /**
     * Bridge display anchors from the CURRENT placed FIL, after any BOX nasal
     * edit. Identical geometry is used by manual metric recomputation and by
     * the photo/PDF composite. The physical Precal bridge remains unchanged.
     */
    internal fun nasalContactsFromPlaced3250(
        odPlaced3250:List<PointF>,oiPlaced3250:List<PointF>
    ):List<PointF> {
        require(odPlaced3250.size>=16 && oiPlaced3250.size>=16 &&
            (odPlaced3250+oiPlaced3250).all { it.x.isFinite() && it.y.isFinite() }) {
            "MANUAL_BRIDGE_PLACED_FIL_INVALID"
        }
        val leftRight3250=listOf(odPlaced3250,oiPlaced3250)
            .sortedBy { fil3250 -> fil3250.map { it.x.toDouble() }.average() }
        val leftNasal3250=leftRight3250[0].maxBy { it.x }
        val rightNasal3250=leftRight3250[1].minBy { it.x }
        return listOf(leftNasal3250,rightNasal3250)
    }

    fun recompute(s:Session3250,initial:MeasurementResult):MeasurementResult? {
        if(!s.od.adjusted&&!s.oi.adjusted&&s.metricFrame3250==null)return null
        for(e in listOf(s.od,s.oi).filter {it.adjusted}) {
            e.confirmed=fit(s,e)
            if(e.confirmed?.ok!=true)return null
        }
        fun placed(e:Eye3250)=if(e.adjusted)e.confirmed!!.contour.map(e::global)
            else e.officialFilGlobal
        val od=placed(s.od);val oi=placed(s.oi)
        if(od.size<16||oi.size<16)return null
        s.metricFrame3250?.let {baseFrame->
            val composition=composition3250(s)?:return null
            val frame=composition.frame3250
            // Recompute nasal spacing from the CURRENT placed FILs, not
            // the two automatic bridge points frozen in the session.
            // One metric frame determines DNP, heights and raw FIL spacing.
            // Displayed bridge comes from Precal when this capture has the
            // nasal-wall estimate (or explicit uncorrected Precal reference).
            val adjustedBridgeContacts3250=nasalContactsFromPlaced3250(
                composition.od3250,composition.oi3250
            )
            val m=frame.metrics3250(composition.od3250,composition.oi3250,s.od.pupil,s.oi.pupil,s.odReal,s.oiReal,
                s.midA,s.midB,s.pupilSource,adjustedBridgeContacts3250,
                "MANUAL_EXPERIMENTAL_COMMON_POSE","MANUAL_BOX_COMMON_POSE_RECALIBRATED").copy(
                bridgeSource3250=if(adjustedBridgeContacts3250.size==2)
                    "WORKMATCH_MANUAL_PLACED_FIL_SAME_POSE" else "UNAVAILABLE")
            val bridgeForResults3250=s.precalBridgeDisplayMm3250
                .takeIf {it.isFinite() && it>0.0} ?: m.bridgeMm
            val bridgeSourceForResults3250=if(s.precalBridgeDisplayMm3250.isFinite()&&
                s.precalBridgeDisplayMm3250>0.0)
                s.precalBridgeSource3250 else m.bridgeSource3250
            Log.i(TAG,"MANUAL_BRIDGE_FIL3250 contacts="+adjustedBridgeContacts3250+
                " rawFilMm="+m.bridgeMm+" displayedPrecalMm="+bridgeForResults3250+
                " displayedSource="+bridgeSourceForResults3250+
                " xPxmm="+frame.pxPerMmX3250+
                " yPxmm="+frame.pxPerMmY3250+
                " authority=PRECAL_UNCHANGED_BY_MANUAL_BOX noStaleContactReuse=true")
            Log.i(TAG,"MANUAL_WORKMATCH_METRICS3250 pxmmX=${frame.pxPerMmX3250} " +
                "pxmmY=${frame.pxPerMmY3250} scaleX=${frame.pxPerMmX3250/baseFrame.pxPerMmX3250} " +
                "scaleY=${frame.pxPerMmY3250/baseFrame.pxPerMmY3250} commonPose=true perEyeRotation=false " +
                "rmsPx=${composition.rmsPx3250} zApplied=false dnpOd=${m.dnpOdMm} dnpOi=${m.dnpOiMm} " +
                "heightOd=${m.heightOdMm} heightOi=${m.heightOiMm} diameterOd=${m.diamUtilOdMm} diameterOi=${m.diamUtilOiMm} bridgeMm=${m.bridgeMm}")
            return initial.copy(pxPerMmFace3250=m.pxPerMmFaceD,
                pxPerMmOd3250=m.pxPerMmOd3250,pxPerMmOi3250=m.pxPerMmOi3250,
                dnpOdMm=m.dnpOdMm,dnpOiMm=m.dnpOiMm,altOdMm=m.heightOdMm,altOiMm=m.heightOiMm,
                diamUtilOdMm=m.diamUtilOdMm,diamUtilOiMm=m.diamUtilOiMm,
                puenteMm=bridgeForResults3250,puenteOmaMm3250=m.bridgeOmaMm,
                puenteRawMm3250=m.bridgeRawMm3250,bridgeSource3250=bridgeSourceForResults3250,
                puentePupilLineMm3250=m.bridgePupilLineMm,puenteDnpMm3250=m.bridgeDnpMm,
                metricStatusOd3250=m.metricStatusOd3250,metricStatusOi3250=m.metricStatusOi3250,
                metricSourceOd3250=m.metricSourceOd3250,metricSourceOi3250=m.metricSourceOi3250,
                metricReasonOd3250=m.metricReasonOd3250,metricReasonOi3250=m.metricReasonOi3250,
                vertexCalculatedOdMm3250=initial.vertexCalculatedOdMm3250*baseFrame.pxPerMmX3250/frame.pxPerMmX3250,
                vertexCalculatedOiMm3250=initial.vertexCalculatedOiMm3250*baseFrame.pxPerMmX3250/frame.pxPerMmX3250,
                metricZFactor3250=1.0,zResearchMetrics3250="WORKMATCH_MANUAL_COMMON_POSE_RECALIBRATED_NO_EXTRA_Z")
        }
        // El px/mm HORIZONTAL ya fue calibrado: corregir el BOX cambia la
        // proyección en píxeles, NO la escala de la cámara ni la pose.
        // Confirmar una caja no convierte un espejo en evidencia ocular.
        val odMirrored3250=DnpMetricAuthority3250.mirrored3250(initial.metricStatusOd3250,initial.metricSourceOd3250)
        val oiMirrored3250=DnpMetricAuthority3250.mirrored3250(initial.metricStatusOi3250,initial.metricSourceOi3250)
        fun metricScale(e:Eye3250,automatic:Double,mirrored:Boolean):Float {
            if(mirrored)return Float.NaN
            val scale=if(e.adjusted)e.sourceScale else automatic.toFloat()
            return scale.takeIf { it.isFinite() && it>0f } ?: Float.NaN
        }
        val psOd=metricScale(s.od,initial.pxPerMmOd3250,odMirrored3250)
        val psOi=metricScale(s.oi,initial.pxPerMmOi3250,oiMirrored3250)
        if((s.od.adjusted&&!odMirrored3250&&!psOd.isFinite())||
            (s.oi.adjusted&&!oiMirrored3250&&!psOi.isFinite()))return null

        // Auditoria: Y del render no participa de estas magnitudes.
        // Contorno y pupila comparten coordenadas de la FOTO COMPLETA.
        // El eye ROI-Y solo se suma a cada punto local UNA vez, en placed().
        fun auditY3250(e:Eye3250,points:List<PointF>,pxmm:Float):String {
            val bottomGlobalY3250=DnpFilVerticalHeight3250.lowerYAtPupilX3250(points,e.pupil)
                ?: Float.NaN
            val bottomLocalY3250=bottomGlobalY3250-e.oy
            val pupilLocalY3250=e.pupil.y-e.oy
            val expectedHeight3250=(bottomGlobalY3250-e.pupil.y)/pxmm
            return "eye="+e.side+
                " source="+(if(e.adjusted)"MANUAL_V10_COMPOSED" else "AUTOMATIC_V10_COMPOSED")+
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
            finalBottomOdYpx3250=DnpFilVerticalHeight3250.audit3250(
                "OD",od,s.od.pupil,psOd,"MANUAL_BOX_GLOBAL"),
            finalBottomOiYpx3250=DnpFilVerticalHeight3250.audit3250(
                "OI",oi,s.oi.pupil,psOi,"MANUAL_BOX_GLOBAL"),
            fitSourceOd3250=if(s.od.adjusted&&!odMirrored3250)"MANUAL_BOX_V10_FIXED_POSE_XY" else initial.metricSourceOd3250,
            fitSourceOi3250=if(s.oi.adjusted&&!oiMirrored3250)"MANUAL_BOX_V10_FIXED_POSE_XY" else initial.metricSourceOi3250,
            metricStatusOd3250=if(odMirrored3250)"MIRRORED_BRIDGE_ONLY" else if(s.od.adjusted)"MANUAL_CONFIRMED" else initial.metricStatusOd3250,
            metricStatusOi3250=if(oiMirrored3250)"MIRRORED_BRIDGE_ONLY" else if(s.oi.adjusted)"MANUAL_CONFIRMED" else initial.metricStatusOi3250,
            metricReasonOd3250=if(s.od.adjusted)"BOX_MANUAL_GEOMETRY_ONLY" else initial.metricReasonOd3250,
            metricReasonOi3250=if(s.oi.adjusted)"BOX_MANUAL_GEOMETRY_ONLY" else initial.metricReasonOi3250,
            dbgPath3250=null
        )
        val bridgeFit3250=f.copy(pxPerMmOd3250=s.od.sourceScale,pxPerMmOi3250=s.oi.sourceScale)
        val rawMetrics3250=DnpFaceMetrics3250.computeMetricsFromDimensions3250(
            imageW=s.imageW,imageH=s.imageH,pm=pm,fit=f,pupilSrc=s.pupilSource,
            bridgeFit3250=bridgeFit3250
        )
        // El BOX corrige geometria V10 bruta: aplicar Z / 2Z exactamente
        // una vez con el factor del MISMO still, no sobre el resultado previo.
        val m=V10DepthPlaneZAudit3250.applyAuthorizedFactors3250(
            baseline3250=rawMetrics3250,
            factorZ3250=initial.metricZFactor3250
        )
        Log.i(TAG,"MANUAL_METRICS_FINAL3250 " +
            "z=${initial.metricZFactor3250} " +
            "dnpOd=${m.dnpOdMm} dnpOi=${m.dnpOiMm} " +
            "bridgeOma2Z=${m.bridgeOmaMm} " +
            "rawBridgeOma=${rawMetrics3250.bridgeOmaMm} " +
            "authority=DNP_V10_Z_BRIDGE_OMA_V10_2Z")
        val research3250=ZResearchLogger3250.decode3250(initial.zResearchCapture3250)
        research3250?.let { ZResearchLogger3250.logCapture3250(it,"MANUAL") }
        val researchMetrics3250=ZResearchLogger3250.logMetrics3250("MANUAL",research3250,
            rawMetrics3250,m,initial.metricZFactor3250,"SAME_CAPTURE_FACTOR_REAPPLIED_ON_RAW")
        return initial.copy(
            zResearchMetrics3250=researchMetrics3250,
            pxPerMmOd3250=m.pxPerMmOd3250,pxPerMmOi3250=m.pxPerMmOi3250,
            dnpOdMm=m.dnpOdMm,dnpOiMm=m.dnpOiMm,
            altOdMm=m.heightOdMm,altOiMm=m.heightOiMm,
            diamUtilOdMm=m.diamUtilOdMm,diamUtilOiMm=m.diamUtilOiMm,
            puenteMm=m.bridgeMm,puenteOmaMm3250=m.bridgeOmaMm,
            puentePupilLineMm3250=m.bridgePupilLineMm,
            puenteDnpMm3250=m.bridgeDnpMm,
            puenteRawMm3250=m.bridgeRawMm3250,bridgeSource3250=m.bridgeSource3250,
            metricStatusOd3250=m.metricStatusOd3250,metricStatusOi3250=m.metricStatusOi3250,
            metricSourceOd3250=m.metricSourceOd3250,metricSourceOi3250=m.metricSourceOi3250,
            metricReasonOd3250=m.metricReasonOd3250,metricReasonOi3250=m.metricReasonOi3250
        )
    }
}

