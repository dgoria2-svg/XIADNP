package com.dg.precaldnp.ui

import com.dg.precaldnp.ui.Video3dEvidenceReconstructor3250.Pose
import org.json.JSONArray
import org.json.JSONObject
import org.opencv.core.*
import org.opencv.imgproc.Imgproc
import kotlin.math.*

/**
 * Experimental horizontal sections of the frame. The 00 image defines which
 * edges to follow. Only later views contribute parallax. All distances are mm
 * in the marker frame (Y down, objects in front of the sheet have Z < 0).
 */
internal object PrecalPanorama003250 {
    private const val X_BAND = 5.0
    private const val Y_BAND = 8
    private const val MAX_GAP = 5.0
    private const val MIN_SPAN = 8.0
    private const val MAX_Z_SIGMA = 2.0
    private const val MIN_VIEWS = 6
    data class XYZ(val x:Double,val y:Double,val z:Double)
    data class Sample(val p:XYZ,val row:Int,val rms:Double,val sigma:Double)
    internal data class UV(val x:Double,val y:Double)
    private data class Observation(val id:Int,val u:Double,val v:Double,
        val residual:Double,val dz:Double,val dx:Double,val cameraX:Double)
    private data class Fit(val sample:Sample,val shift:Double,
        val observations:List<Observation>,val held:List<Observation>)

    // 3x4 projection. The front also includes the actual decoded-to-bay H,
    // so a row of the rectified image is never substituted for a physical Y.
    internal class Camera(val pose:Pose,h:DoubleArray?=null) {
        private val m=DoubleArray(12)
        init {
            val k=pose.k
            for(j in 0..3){
                fun a(i:Int)=if(j==3)pose.t[i] else pose.r[i*3+j]
                val u=k.fx3250*a(0)+k.cx3250*a(2)
                val v=k.fy3250*a(1)+k.cy3250*a(2)
                val w=a(2)
                if(h==null){ m[j]=u; m[j+4]=v; m[j+8]=w }
                else for(i in 0..2)m[4*i+j]=h[3*i]*u+h[3*i+1]*v+h[3*i+2]*w
            }
        }
        fun project(p:XYZ):UV? {
            fun at(i:Int)=m[i]*p.x+m[i+1]*p.y+m[i+2]*p.z+m[i+3]
            val w=at(8)
            return if(w>1e-6)UV(at(0)/w,at(4)/w) else null
        }
        fun ray(u:Double,v:Double,z:Double):XYZ? {
            fun a(j:Int)=m[j]-u*m[8+j]
            fun b(j:Int)=m[4+j]-v*m[8+j]
            val d=a(0)*b(1)-a(1)*b(0)
            if(!d.isFinite()||abs(d)<1e-8)return null
            val ax=-a(2)*z-a(3); val by=-b(2)*z-b(3)
            val p=XYZ((ax*b(1)-a(1)*by)/d,(a(0)*by-ax*b(0))/d,z)
            return p.takeIf{abs(it.x)<90 && it.y in 98.195..178.195}
        }
    }

    // Source Mats were masked to the inset A4. Cache only sampled scan lines.
    private class View(val camera:Camera,val image:Mat) {
        private val rows=HashMap<Int,ByteArray>()
        private fun line(y:Int)=rows.getOrPut(y){ByteArray(image.cols()).also{image.get(y,0,it)}}
        fun edge(q:UV,sign:Int,range:Int):Double? {
            if(!q.x.isFinite()||!q.y.isFinite())return null
            val x=q.x.roundToInt(); val y=floor(q.y).toInt()
            if(y<1||y>=image.rows()-2||x<range+3||x>=image.cols()-range-3)return null
            val a=line(y); val b=line(y+1); val t=q.y-y
            fun gray(j:Int)=(a[j].toInt() and 255)*(1-t)+(b[j].toInt() and 255)*t
            fun gradient(j:Int)=sign*(gray(j+1)-gray(j-1))
            var peak=-1; var score=0.0
            for(j in x-range..x+range){
                val g=gradient(j)
                if(g<24||g<gradient(j-1)||g<gradient(j+1))continue
                val s=g/(1+.05*(j-q.x).pow(2))
                if(s>score){score=s;peak=j}
            }
            if(peak<0)return null
            val l=gradient(peak-1);val r=gradient(peak+1)
            val curvature=2*gradient(peak)-l-r
            if(curvature<1e-5)return null
            return peak+(.5*(r-l)/curvature).coerceIn(-.5,.5)
        }
    }

    private fun median(a:List<Double>):Double {
        val b=a.sorted()
        return (b[(b.size-1)/2]+b[b.size/2])*.5
    }

    /** Fit X and Z jointly across the sweep. The intercept absorbs an imperfect
     * 00 edge localization. The depth comes from differences between views.
     * Holdout views never contribute to the iterative normal equations. */
    private fun track(front:Camera,views:List<View>,u:Double,v:Double,sign:Int,row:Int):Fit? {
        val check=views.filterIndexed{i,_->i%4==2}
        val train=views.filterIndexed{i,_->i%4!=2}
        fun observe(set:List<View>,z:Double,shift:Double,range:Int):List<Observation>{
            val p=front.ray(u+shift,v,z)?:return emptyList()
            val pz=front.ray(u+shift,v,z+.1)?:return emptyList()
            val px=front.ray(u+shift+.1,v,z)?:return emptyList()
            return set.mapNotNull{view->
                val cam=view.camera
                val q=cam.project(p)?:return@mapNotNull null
                val edge=view.edge(q,sign,range)?:return@mapNotNull null
                val dx=((cam.project(px)?:return@mapNotNull null).x-q.x)*10
                val dz=((cam.project(pz)?:return@mapNotNull null).x-q.x)*10
                Observation(cam.pose.index,edge,q.y,edge-q.x,dz,dx,cam.pose.center[0])
            }
        }
        val required=max(4,ceil(train.size*.65).toInt())
        // Search priors are initializations only. Reject ambiguous depths.
        fun solve(start:Double):Fit? {
            var z=start;var shift=0.0
            repeat(5){step->
                val obs=observe(train,z,shift,if(step==0)5 else 3)
                if(obs.size<required)return null
                var xx=0.0;var xz=0.0;var zz=0.0;var xr=0.0;var zr=0.0
                for(o in obs){
                    val w=if(step==0)1.0 else .65/max(.65,abs(o.residual))
                    xx+=w*o.dx*o.dx;xz+=w*o.dx*o.dz;zz+=w*o.dz*o.dz
                    xr+=w*o.dx*o.residual;zr+=w*o.dz*o.residual
                }
                val det=xx*zz-xz*xz
                if(det<=1e-6)return null
                z+=((xx*zr-xz*xr)/det).coerceIn(-6.0,6.0)
                shift+=((zz*xr-xz*zr)/det).coerceIn(-2.0,2.0)
                if(!z.isFinite()||abs(shift)>4||z !in -30.0..4.0)return null
            }
            val obs=observe(train,z,shift,2).filter{abs(it.residual)<=1.25}
            if(obs.size<required||abs(shift)>1.75||z !in -25.0..0.0)return null
            if(obs.maxOf{it.cameraX}-obs.minOf{it.cameraX}<MIN_SPAN)return null
            val xx=obs.sumOf{it.dx*it.dx}
            if(xx<1e-6)return null
            val info=obs.sumOf{it.dz*it.dz}-obs.sumOf{it.dx*it.dz}.pow(2)/xx
            if(info<=1e-6)return null
            val rms=sqrt(obs.sumOf{it.residual.pow(2)}/obs.size)
            val sigma=max(.4,rms)/sqrt(info)
            if(rms>.85||sigma>MAX_Z_SIGMA||-z<2*sigma)return null
            val p=front.ray(u+shift,v,z)?:return null
            return Fit(Sample(p,row,rms,sigma),shift,obs,emptyList())
        }
        val fits=listOf(0.0,-8.0,-16.0,-22.0).mapNotNull(::solve)
        fun score(f:Fit)=f.sample.rms+.15*abs(f.shift)+.15*(train.size-f.observations.size)
        val best=fits.minByOrNull(::score)?:return null
        if(fits.any{abs(it.sample.p.z-best.sample.p.z)>2*best.sample.sigma &&
                    score(it)<score(best)+.2})return null
        val held=observe(check,best.sample.p.z,best.shift,3)
        if(held.size*2<check.size||held.isEmpty()||median(held.map{abs(it.residual)})>1.0||
            held.any{abs(it.residual)>1.75})return null
        return best.copy(held=held)
    }

    /** Local section only. Distinct rows, independent of the other eye.
     * The 5 mm vertical-edge test applies to X. Y must bracket the target. */
    internal fun section(points:List<Sample>,y:Double):XYZ? {
        val local=points.filter{abs(it.p.y-y)<=MAX_GAP}.distinctBy{it.row}
        if(local.size<3)return null
        // At most 5 mm end to end. Do not let a chain of close neighbours
        // cross between branches. An ambiguous competing branch is rejected.
        val bands=local.map{start->local.filter{it.p.x-start.p.x in 0.0..X_BAND}}
        val band=bands.maxByOrNull{it.size}?:return null
        if(band.size<3||bands.any{it.size==band.size&&it!=band})return null
        val slopes=band.flatMap{a->band.mapNotNull{b->
            val d=b.p.y-a.p.y
            if(d>.5)(b.p.z-a.p.z)/d else null
        }}
        if(slopes.isEmpty())return null
        val slope=median(slopes)
        val center=median(band.map{it.p.z-slope*(it.p.y-y)})
        val good=band.filter{abs(it.p.z-center-slope*(it.p.y-y))<=max(1.0,1.5*it.sigma)}
        if(good.size<3)return null
        val lo=good.filter{it.p.y<=y}.maxByOrNull{it.p.y}?:return null
        val hi=good.filter{it.p.y>=y}.minByOrNull{it.p.y}?:return null
        if(hi.p.y-lo.p.y>MAX_GAP||good.maxOf{it.p.y}-good.minOf{it.p.y}<1.0)return null
        if(hi==lo)return lo.p
        val t=(y-lo.p.y)/(hi.p.y-lo.p.y)
        return XYZ(lo.p.x+t*(hi.p.x-lo.p.x),y,lo.p.z+t*(hi.p.z-lo.p.z))
    }

    private fun filEdge(poly:List<FloatArray>,v:Double,left:Boolean):Double? {
        val hits=poly.indices.mapNotNull{i->
            val a=poly[i];val b=poly[(i+1)%poly.size]
            if((a[1]>v)==(b[1]>v))null
            else a[0]+(v-a[1])*(b[0]-a[0])/(b[1]-a[1])
        }
        if(hits.size<2)return null
        return if(left)hits.minOrNull() else hits.maxOrNull()
    }

    private fun XYZ.json()=JSONObject().put("xMm",x).put("yMm",y).put("zMm",z)
    private fun observations(a:List<Observation>)=JSONArray().apply {
        a.forEach{put(JSONObject().put("frame",it.id).put("edgeX",it.u)
            .put("scanY",it.v).put("dxPx",it.residual))}
    }

    fun evaluate(audit:JSONObject?,zero:Pose?,raw:List<Mat>,poses:List<Pose>,
                 contours:List<List<FloatArray>>):JSONObject {
        val output=JSONObject().put("method","FRAME00_BRIDGE_MULTIVIEW_SECTIONS_V1")
            .put("metricAuthority",false).put("frame00UsedForDepth",false)
            .put("xBandMm",X_BAND).put("yHalfWindowMm",Y_BAND)
            .put("maxInterpolationGapMm",MAX_GAP).put("extrapolation",false)
        fun stop(reason:String)=output.put("status",reason)
        val b=audit?.optJSONObject("bridge")?:return stop("NO_FRAME00_BRIDGE")
        if(audit.optString("status")!="FRONT_READY"||b.optString("status")!="OBSERVED_2D"||
            b.optInt("frameIndex",-1)!=0||b.optString("coordinates")!="UNROTATED_A4_BAY_PX"||
            zero==null||zero.index!=0)return stop("INVALID_FRONT_REFERENCE")
        val ppm=audit.getDouble("ppm")
        val row=b.getDouble("rowY")
        val xL=b.getDouble("leftOpeningX");val xR=b.getDouble("rightOpeningX")
        if(ppm<=0||xL>=xR||abs((xR-xL)/ppm-b.getDouble("openingMm"))>.01)
            return stop("INVALID_OPENING")
        output.put("bridge00",b).put("views",JSONArray(poses.map{it.index}))
        if(contours.size!=2||contours.any{it.size<16})return stop("MISSING_REGISTERED_FIL")
        if(poses.size<MIN_VIEWS||poses.any{it.index<=0||it.index>=raw.size}||
            poses.distinctBy{it.index}.size!=poses.size)return stop("INVALID_SWEEP")
        val h=audit.getJSONArray("decodedToBay")
        val front=Camera(zero,DoubleArray(9){h.getDouble(it)})
        val reference=View(Camera(zero),raw.first())
        val views=poses.sortedBy{it.index}.map{View(Camera(it),raw[it.index])}
        output.put("holdoutViews",JSONArray(views.filterIndexed{i,_->i%4==2}.map{it.camera.pose.index}))
            .put("minViews",MIN_VIEWS).put("minHorizontalBaselineMm",MIN_SPAN)
            .put("maxDepthSigmaMm",MAX_Z_SIGMA).put("maxFrontErrorPx",1.75)
            .put("source","INSET_A4_GRAY_ON_REGISTERED_FRAME00_FIL")
        val groups=JSONObject()
        output.put("edges",groups)
        val keys=listOf("nasalLeft","nasalRight","temporalLeft","temporalRight")
        val samples=keys.mapIndexed{index,key->
            val nasal=index<2;val left=index%2==0
            // Intensities along +X go from lens to metal on the left
            // nasal and right temporal boundaries, reversed on the other two.
            val sign=if(nasal==left)-1 else 1
            val rows=JSONArray()
            val g=JSONObject().put("rows",rows)
            groups.put(key,g)
            val center=if(nasal){if(left)xL else xR}
                else filEdge(contours[index%2],row,left)
            val kept=(-Y_BAND..Y_BAND).mapNotNull{offset->
                val v=row+ppm*offset
                val report=JSONObject().put("offsetMm",offset).put("row00",v)
                rows.put(report)
                fun miss(status:String):Sample? {report.put("status",status);return null}
                if(center==null)return@mapNotNull miss("NO_FIL_SECTION")
                val seed=if(nasal)center else filEdge(contours[index%2],v,left)
                    ?:return@mapNotNull miss("NO_FIL_SECTION")
                if(abs(seed-center)>X_BAND*ppm)return@mapNotNull miss("OUTSIDE_X_BAND")
                // Keep the original nasal contacts exactly. Other rows need
                // observed contrast of the proper sign in the source image.
                val u=if(nasal&&offset==0)seed else {
                    val ray=front.ray(seed,v,0.0)?:return@mapNotNull miss("OUTSIDE_BAY")
                    val q=reference.camera.project(ray)?:return@mapNotNull miss("INVALID_FRONT_RAY")
                    val hit=reference.edge(q,sign,ceil(ppm*1.5).toInt())
                        ?:return@mapNotNull miss("NO_FRONT_EDGE")
                    val a=hit*h.getDouble(0)+q.y*h.getDouble(1)+h.getDouble(2)
                    val w=hit*h.getDouble(6)+q.y*h.getDouble(7)+h.getDouble(8)
                    a/w
                }
                if(!u.isFinite()||abs(u-seed)>1.5*ppm||abs(u-center)>X_BAND*ppm)
                    return@mapNotNull miss("FRONT_EDGE_MISMATCH")
                report.put("x00",u)
                val fit=track(front,views,u,v,sign,offset)?:return@mapNotNull miss("NO_RELIABLE_PARALLAX")
                val point=fit.sample
                val projected=front.project(point.p)?:return@mapNotNull miss("NO_REPROJECTION")
                val error=hypot(projected.x-u,projected.y-v)
                report.put("xyz",point.p.json()).put("reprojection00Px",error)
                    .put("rmsPx",point.rms).put("sigmaMm",point.sigma)
                    .put("fit",observations(fit.observations)).put("check",observations(fit.held))
                if(error>1.75||abs(projected.x-center)>X_BAND*ppm)return@mapNotNull miss("REPROJECTION_FAILED")
                report.put("status","OBSERVED")
                point
            }
            g.put("count",kept.size)
            kept
        }
        val nl=samples[0].singleOrNull{it.row==0}
        val nr=samples[1].singleOrNull{it.row==0}
        if(nl==null||nr==null)return stop("NASAL_00_DEPTH_MISSING")
        val target=(nl.p.y+nr.p.y)*.5
        output.put("targetYmm",target).put("nasalDeltaYmm",abs(nl.p.y-nr.p.y))
        if(abs(nl.p.y-nr.p.y)>MAX_GAP)return stop("NASAL_Y_MISMATCH")
        val sections=samples.mapIndexed{i,points->
            section(points,target).also{point->
                val group=groups.getJSONObject(keys[i])
                group.put("section",point?.json()?:JSONObject.NULL)
                point?.let{front.project(it)}?.let{q->
                    group.put("section00Px",JSONArray().put(q.x).put(q.y))
                }
            }
        }
        val a=sections[0];val bRight=sections[1]
        if(a==null||bRight==null||a.x>=bRight.x)return stop("NASAL_SECTION_MISSING")
        val bridge=XYZ((a.x+bRight.x)/2,target,(a.z+bRight.z)/2)
        output.put("bridgeSection",bridge.json())
        // Preserve signed depth differences and both independent side angles.
        val angles=(0..1).map{side->
            val edge=sections[side+2]?:return@map null
            val span=if(side==0)bridge.x-edge.x else edge.x-bridge.x
            if(span<15.0)return@map null
            val dz=edge.z-bridge.z
            val angle=Math.toDegrees(atan2(abs(dz),span))
            val prefix=if(side==0)"left" else "right"
            output.put(prefix+"DeltaZmm",dz).put(prefix+"AngleDeg",angle)
            angle
        }
        if(angles.any{it==null})return stop("TEMPORAL_SECTION_MISSING")
        output.put("meanAngleDeg",angles.filterNotNull().average())
        return stop("BILATERAL_EXPERIMENTAL")
    }

    /** Original 00 bay. Cyan = fixed opening, green = observed row,
     * orange = unsupported row, magenta ring = common-Y section reprojection. */
    fun overlay(raw:Mat,audit:JSONObject,output:JSONObject):Mat {
        val h=audit.getJSONArray("decodedToBay")
        val homography=Mat(3,3,CvType.CV_64F)
        val gray=Mat()
        val image=Mat()
        val scale=2.0
        try {
            homography.put(0,0,*DoubleArray(9){h.getDouble(it)*if(it<6)scale else 1.0})
            Imgproc.warpPerspective(raw,gray,homography,
                Size(audit.getInt("width")*scale,audit.getInt("height")*scale))
            Imgproc.cvtColor(gray,image,Imgproc.COLOR_GRAY2BGR)
            val b=output.getJSONObject("bridge00")
            val y=b.getDouble("rowY")*scale
            val cyan=Scalar(255.0,244.0,0.0)
            Imgproc.line(image,Point(b.getDouble("leftOpeningX")*scale,y),
                Point(b.getDouble("rightOpeningX")*scale,y),cyan,2)
            val groups=output.getJSONObject("edges")
            for(key in listOf("nasalLeft","nasalRight","temporalLeft","temporalRight")){
                val group=groups.getJSONObject(key)
                val rows=group.getJSONArray("rows")
                for(i in 0 until rows.length()){
                    val r=rows.getJSONObject(i)
                    if(!r.has("x00"))continue
                    val ok=r.optString("status")=="OBSERVED"
                    val p=Point(scale*r.getDouble("x00"),scale*r.getDouble("row00"))
                    Imgproc.circle(image,p,if(ok)3 else 2,
                        if(ok)Scalar(61.0,236.0,20.0) else Scalar(15.0,152.0,255.0),-1)
                }
                val uv=group.optJSONArray("section00Px")?:continue
                Imgproc.circle(image,Point(scale*uv.getDouble(0),scale*uv.getDouble(1)),
                    8,Scalar(231.0,10.0,231.0),2)
            }
            Imgproc.putText(image,"00 bridge  /  green: Z samples  /  orange: rejected  /  magenta: common Y",
                Point(14.0,26.0),Imgproc.FONT_HERSHEY_SIMPLEX,.49,Scalar(15.0,25.0,38.0),1)
            return image
        } catch(e:Exception) {
            image.release()
            throw e
        } finally {gray.release();homography.release()}
    }

    fun describe(result:JSONObject?):String {
        if(result==null)return "Panorámico 00 · sin reconstrucción"
        fun number(obj:JSONObject?,key:String,unit:String=" mm"):String {
            val n=obj?.optDouble(key,Double.NaN)?:Double.NaN
            return if(n.isFinite())String.format(java.util.Locale.forLanguageTag("es-AR"),"%.2f%s",n,unit) else "—"
        }
        val lines=ArrayList<String>()
        lines.add("Panorámico 00 · experimental")
        val n=result.optJSONArray("views")?.length()?:0
        val source=when(result.optString("poseSource")){
            "SIX_MEASURED_PAPER_REFERENCES_XY_Z0"->"4 cuadrados y 2 cruces"
            "FOUR_MARKERS_SIX_POINT_QUALITY_NOT_MET"->"4 cuadrados"
            else->"referencias A4"
        }
        if(n>0)lines.add("$n vistas · $source")
        result.optJSONObject("filMembership")?.let{m->
            if(m.has("innerCount")){
                lines.add("FIL · ${m.optInt("innerCount")} interiores · ${m.optInt("outerCount")} exteriores · ${m.optInt("branchCount")} en ramas Z")
                val count=m.optInt("barCount")
                lines.add(if(count==1)"Borde del puente · 1 punto en tres vistas"
                    else "Borde del puente · $count puntos en tres vistas")
                if(m.optString("status")=="BAR_CANDIDATE")
                    lines.add("Z experimental del borde  "+number(m,"barMedianZmm"))
                else lines.add("Z del puente sin verificar")
            }else lines.add("Pertenencia al FIL sin evaluar")
        }
        val status=result.optString("status")
        if(result.has("targetYmm"))lines.add("Comparación nasal · Y común  "+number(result,"targetYmm"))
        if(result.has("bridgeSection")){
            fun depth(edge:String)=number(result.optJSONObject(edge)?.optJSONObject("section"),"zMm")
            lines.add("Z medio nasal  "+number(result.optJSONObject("bridgeSection"),"zMm"))
            lines.add("Z nasal I / D  "+depth("nasalLeft")+" / "+depth("nasalRight"))
            lines.add("Z temporal I / D  "+depth("temporalLeft")+" / "+depth("temporalRight"))
            lines.add("Ángulo I / D  "+number(result,"leftAngleDeg","°")+" / "+number(result,"rightAngleDeg","°"))
        }
        lines.add(when(status){
            "BILATERAL_EXPERIMENTAL"->"Promedio experimental  "+number(result,"meanAngleDeg","°")
            "NO_FRAME00_BRIDGE","INVALID_OPENING","INVALID_FRONT_REFERENCE"->"Sin referencia válida del puente 00"
            "MISSING_REGISTERED_FIL"->"Falta el FIL registrado"
            "INVALID_SWEEP"->"Vistas insuficientes o inválidas"
            "NASAL_00_DEPTH_MISSING"->"Falta profundidad en el puente 00"
            "NASAL_Y_MISMATCH","NASAL_SECTION_MISSING"->"Falta cobertura nasal a la misma altura"
            "TEMPORAL_SECTION_MISSING"->"Falta cobertura temporal a la misma altura"
            "TORCH_ILLUMINATION_INCOMPLETE"->"Iluminación incompleta"
            else->"Sin reconstrucción del barrido"
        })
        if(!result.optBoolean("paperControlPassed",false))lines.add("Control del papel pendiente")
        lines.add("I / D de imagen · sin aplicar a Face ni OMA")
        return lines.joinToString("\n")
    }
}
