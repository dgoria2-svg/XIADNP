package com.dg.precaldnp.ui

import android.graphics.PointF
import com.dg.precaldnp.ui.WorkMaskPrecalGeometry3250 as Geo
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*

/** Single C trial for archive diagnostics. Never feeds the production metric contour. */
internal object FacePoseComparison3250 {
    data class Report(val json:JSONObject,val contours:List<List<PointF>> = emptyList())

    /** Orthographic front view. Local Z grows away from Face camera.
     * Rotate the sagittal profile about Y, then anchor the nasal X extreme.
     * This models a centered sphere and says nothing about the actual bevel. */
    fun project(src:List<List<PointF>>,centers:List<PointF>,ppm:Float,base:Double,angle:Double,rightAngle:Double=angle):List<List<PointF>> {
        require(ppm.isFinite() && ppm>0 && base.isFinite() && base>0 && angle.isFinite() && angle>=0 && angle<90)
        require(src.size==2 && centers.size==2 && centers[0].x!=centers[1].x)
        val r=530.0/base
        require(rightAngle.isFinite() && rightAngle>=0 && rightAngle<90)
        return src.mapIndexed { i,poly ->
            val c=centers[i]
            val t=Math.toRadians(if(c.x<centers[1-i].x)angle else rightAngle)
            val side=if(c.x<centers[1-i].x)-1.0 else 1.0
            val u=poly.map { p ->
                val x=(p.x-c.x)*side/ppm
                val y=(p.y-c.y).toDouble()/ppm
                val r2=x*x+y*y
                require(r2<r*r){"FUERA_DE_ESFERA"}
                val sag=r2/(r+sqrt(r*r-r2))
                x*cos(t)-sag*sin(t)
            }
            val anchor=poly.minOf{side*it.x}
            val minU=u.min()
            poly.mapIndexed { j,p -> PointF((side*(anchor+ppm*(u[j]-minU))).toFloat(),p.y) }
        }
    }

    private fun detail(fit:Geo.Fit3250):JSONObject = JSONObject()
        .put("coverage",fit.coverage.toDouble()).put("score",fit.coincidenceScore.toDouble())
        .put("hits",fit.matchedCount).put("samples",fit.sampleCount)
        .put("rgbAccepted",fit.accepted).put("reason",fit.reason)
        .put("matrix",JSONArray(fit.pose.matrix())).put("sectors",JSONArray(fit.sectors))
        .put("matchedErrorMm",fit.meanErrorMm.takeIf{it.isFinite()} ?: JSONObject.NULL)

    fun evaluateC(token:String?,panorama:JSONObject?,
        flat:List<List<PointF>>,centers:List<PointF>,
        samples:List<Geo.Sample3250>,ppm:Float,e:WorkMaskRgbEvidence3250.Evidence3250,
        start:Geo.Fit3250,od:Int,officialAccepted:Boolean,
        rawOd:Double=Double.NaN,rawOi:Double=Double.NaN,
        lens:LensBase3250.Decision,
        resolvedVertex:JSONObject?=null,
        metrics:(Geo.Pose3250)->JSONObject):Report {
        val sweep=FaceSweepC3250.resolveV6(panorama)
        val out=JSONObject().put("format","FACE_C_2").put("metricAuthority",false)
            .put("model","V6")
            .put("token",token ?: JSONObject.NULL).put("sweepC",sweep)
            .put("vertexC",resolvedVertex ?: FaceSweepC3250.vertexV6(panorama,od,start.pose.mirror,rawOd,rawOi))
            .put("legacyVertexC",FaceSweepC3250.vertex(panorama,od,start.pose.mirror,rawOd,rawOi))
            .put("activeAccepted",officialAccepted).put("activePose",detail(start))
            .put("activeMetrics",metrics(start.pose)).put("odSourceIndex",od)
            .put("mirror",start.pose.mirror).put("radiusPx",start.matchRadiusPx.toDouble())
            .put("roiEdges",e.edgeCount3250).put("beforeManualBox",true)
        lens.write(out)
        val angle=sweep.optDouble("meanDeg",Double.NaN)
        if(token.isNullOrBlank() || !angle.isFinite())
            return Report(out.put("status",if(token.isNullOrBlank())"MISSING_PRECAL_TOKEN" else sweep.optString("status")))
        out.put("angleDeg",angle)
        val base=lens.used ?: return Report(out.put("status","AWAITING_SELECTION"))
        // The original sampler stores vertex references, including duplicate coordinates.
        val ids=flat.map{poly->java.util.IdentityHashMap<PointF,Int>().apply {
            poly.forEachIndexed { j,p->put(p,j) }
        }}
        val index=samples.map { ids[it.group/8].getValue(it.p) }
        val left=if(centers[0].x<centers[1].x)0 else 1
        return try {
            val polys=project(flat,centers,ppm,base,
                sweep.getJSONObject("imageLeft").getDouble("angleDeg"),
                sweep.getJSONObject("imageRight").getDouble("angleDeg"))
            val sides=JSONObject()
            for(i in polys.indices){
                val projectedWidth=(polys[i].maxOf{it.x}-polys[i].minOf{it.x})/ppm
                val maxDx=polys[i].indices.maxOf{abs(polys[i][it].x-flat[i][it].x)}/ppm
                sides.put(if(i==od)"OD" else "OI",JSONObject()
                    .put("projectedWidthMm",projectedWidth.toDouble()).put("maxDxMm",maxDx.toDouble()))
            }
            out.put("projectedBox",sides)
            val projected=samples.mapIndexed { i,s-> Geo.Sample3250(polys[s.group/8][index[i]],s.group) }
            fun check(p:Geo.Pose3250)=Geo.recheck3250(e,projected,start,p,ppm)
            val fixed=check(start.pose)
            var best=fixed
            // Same local search as the original C. Scale, mirror and pivot remain fixed.
            for(step in listOf(1f,.5f,.25f)) {
                val p=best.pose
                for(sign in listOf(-1f,1f)) {
                    val d=sign*step
                    for(v in listOf(p.copy(tx=p.tx+d),p.copy(ty=p.ty+d),p.copy(degrees=p.degrees+d*.2f))) {
                        val candidate=check(v)
                        if(candidate.coincidenceScore>best.coincidenceScore)best=candidate
                    }
                }
            }
            val regional=JSONObject()
            for(i in 0..1) {
                val counts=Array(4){IntArray(2)}
                for(j in samples.indices) {
                    val s=samples[j]
                    if(s.group/8!=i)continue
                    val x=(s.p.x-centers[i].x)*(if(i==left)-1 else 1)
                    val y=s.p.y-centers[i].y
                    val sector=if(abs(x)>=abs(y)){if(x<0)0 else 1}else if(y<0)2 else 3
                    counts[sector][1]++
                    if(best.matchedSamples[j])counts[sector][0]++
                }
                val parts=JSONObject()
                for((k,name) in listOf("nasal","temporal","superior","inferior").withIndex()){
                    val (hit,total)=counts[k]
                    parts.put(name,if(total==0)JSONObject.NULL else hit.toDouble()/total)
                }
                regional.put(if(i==od)"OD" else "OI",parts)
            }
            out.put("fixed",detail(fixed)).put("local",detail(best)).put("regions",regional)
                .put("metrics",metrics(best.pose)).put("status","DIAGNOSTIC")
            Report(out,polys.map{it.map(best.pose::map)})
        }catch(ex:Exception){
            Report(out.put("status","ERROR_"+ex.javaClass.simpleName))
        }
    }
}
