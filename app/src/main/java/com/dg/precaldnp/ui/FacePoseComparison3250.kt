package com.dg.precaldnp.ui

import android.graphics.PointF
import com.dg.precaldnp.ui.WorkMaskPrecalGeometry3250 as Geo
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*

/** Read-only hypotheses. A and the metric contour always belong to the active pipeline. */
internal object FacePoseComparison3250 {
    data class Trial(val id:String, val base:Double?, val angle:Double?, val unavailable:String?=null)
    data class Layer(val id:String,val contours:List<List<PointF>>)
    data class Report(val json:JSONObject,val layers:List<Layer>)

    // Only copy the same sweep's surface model. No manual profile or previous run.
    fun lensSummary(lens:JSONObject?):JSONObject {
        val fit=lens?.optJSONObject("spherical_fit")
        return JSONObject().put("status",lens?.optString("status") ?: "NO_LENS")
            .put("base",fit?.opt("base_diopters_index_1_530") ?: JSONObject.NULL)
            .put("radiusMm",fit?.opt("radius_mm") ?: JSONObject.NULL)
            .put("session",lens?.opt("fil_session_id") ?: JSONObject.NULL)
    }

    fun trials(activeAngle:Double,panorama:JSONObject?,lens:JSONObject?,
        sweepC:JSONObject=FaceSweepC3250.resolve(panorama)):List<Trial> {
        val q=panorama?.optJSONObject("perEyeDepthQualified")
        val a=q?.optDouble("meanApparentAngleDeg",Double.NaN)
            ?.takeIf { it.isFinite() && it>=0 && it<90 &&
                q.optBoolean("bridgeBilateralCompatible") && q.optBoolean("paperCrossesBothValidated") &&
                q.optString("status")=="OBSERVED_BRIDGE_AND_BOTH_TEMPORAL_GROUPS" }
        val b=lens?.optDouble("base",Double.NaN)?.takeIf {it.isFinite() && it>0 &&
            lens.optString("status")=="SPHERE_EXPERIMENTAL_NOT_VALIDATED"}
        val c=sweepC.optDouble("meanDeg",Double.NaN).takeIf{it.isFinite()}
        val missing=if(a==null)"SIN_ANGULO_DEL_BARRIDO" else null
        return listOf(Trial("A",null,activeAngle.takeIf{it.isFinite()}),
            Trial("B",4.0,5.1), Trial("C",4.0,c,if(c==null)"SIN_ANGULO_DEL_BARRIDO" else null),
            Trial("D",b,a,missing ?: if(b==null)"SIN_BASE_ESFERICA" else null))
    }

    /** Orthographic front view. Local Z grows away from Face camera.
     * Rotate the sagittal profile about Y, then anchor the nasal X extreme.
     * This models a centered sphere and says nothing about the actual bevel. */
    fun project(src:List<List<PointF>>,centers:List<PointF>,ppm:Float,base:Double,angle:Double):List<List<PointF>> {
        require(ppm.isFinite() && ppm>0 && base.isFinite() && base>0 && angle.isFinite() && angle>=0 && angle<90)
        require(src.size==2 && centers.size==2 && centers[0].x!=centers[1].x)
        val r=530.0/base
        val t=Math.toRadians(angle)
        return src.mapIndexed { i,poly ->
            val c=centers[i]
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

    fun compare(token:String?,panorama:JSONObject?,lens:JSONObject?,activeAngle:Double,
        flat:List<List<PointF>>,active:List<List<PointF>>,centers:List<PointF>,
        samples:List<Geo.Sample3250>,ppm:Float,e:WorkMaskRgbEvidence3250.Evidence3250,
        start:Geo.Fit3250,od:Int,officialAccepted:Boolean,
        rawOd:Double=Double.NaN,rawOi:Double=Double.NaN,
        metrics:(Geo.Pose3250)->JSONObject):Report {
        val q=panorama?.optJSONObject("perEyeDepthQualified")
        val rows=JSONArray()
        val layers=mutableListOf<Layer>()
        val sweepC=FaceSweepC3250.resolve(panorama)
        val out=JSONObject().put("format","FACE_POSE_ABCD_2").put("metricAuthority",false)
            .put("sweepC",sweepC)
            .put("minimumSupportAudit",JSONArray(listOf(sweepC,FaceSweepC3250.resolve(panorama,2),
                FaceSweepC3250.resolve(panorama,3))))
            .put("vertexC",FaceSweepC3250.vertex(panorama,od,start.pose.mirror,rawOd,rawOi))
            .put("token",token ?: JSONObject.NULL).put("activeAccepted",officialAccepted)
            .put("angleStatus",panorama?.optString("status") ?: "MISSING")
            .put("angleValidated",panorama?.optBoolean("angleCalculated")==true)
            .put("leftAngleDeg",q?.opt("leftApparentAngleDeg") ?: JSONObject.NULL)
            .put("rightAngleDeg",q?.opt("rightApparentAngleDeg") ?: JSONObject.NULL)
            .put("lens",lens ?: JSONObject.NULL).put("radiusPx",start.matchRadiusPx.toDouble())
            .put("activePose",detail(start)).put("activeMetrics",metrics(start.pose))
            .put("method","Centered sphere 530/base, orthographic yaw, nasal X fixed. Shared scales, mask, RGB, pupils. Flat FIL metrics. In-sample only.")
            .put("roiEdges",e.edgeCount3250).put("trials",rows)
        // The original sampler stores vertex references, including duplicate coordinates.
        val ids=flat.map{poly->java.util.IdentityHashMap<PointF,Int>().apply {
            poly.forEachIndexed { j,p->put(p,j) }
        }}
        val index=samples.map { ids[it.group/8].getValue(it.p) }
        val left=if(centers[0].x<centers[1].x)0 else 1
        for(trial in trials(activeAngle,panorama,lens,sweepC)) {
            val row=JSONObject().put("id",trial.id).put("angleDeg",trial.angle ?: JSONObject.NULL)
                .put("base",trial.base ?: JSONObject.NULL)
            rows.put(row)
            if(trial.unavailable!=null) {
                row.put("status",trial.unavailable)
                continue
            }
            try {
                val polys=if(trial.id=="A")active else project(flat,centers,ppm,
                    checkNotNull(trial.base),checkNotNull(trial.angle))
                val projected=samples.mapIndexed { i,s-> Geo.Sample3250(polys[s.group/8][index[i]],s.group) }
                fun check(p:Geo.Pose3250)=Geo.recheck3250(e,projected,start,p,ppm)
                val fixed=check(start.pose)
                var best=fixed
                // Equal budget for A/B/C/D. Never change sx, sy, mirror or the common pivot.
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
                row.put("fixed",detail(fixed)).put("local",detail(best)).put("regions",regional)
                    .put("metrics",metrics(best.pose)).put("status","DIAGNOSTIC")
                layers.add(Layer(trial.id,polys.map{it.map(best.pose::map)}))
            }catch(ex:Exception){
                row.put("status","ERROR_"+ex.javaClass.simpleName)
            }
        }
        return Report(out,layers)
    }
}
