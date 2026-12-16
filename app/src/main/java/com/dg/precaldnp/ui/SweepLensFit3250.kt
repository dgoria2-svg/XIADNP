package com.dg.precaldnp.ui

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*

/**
 * Debug only. Triangulate the moving silhouette along normals in the paper plane.
 * Estimate a sphere from the edge only. Require independent support for curvature.
 */
internal object SweepLensFit3250 {
    const val READY="EDGE_SPHERE_EXPERIMENTAL"
    data class View(val index:Int,val x:Double,val y:Double,val z:Double,
                    val xs:DoubleArray,val ys:DoubleArray)
    internal data class Edge(val index:Int,val x:Double,val y:Double,val z:Double,val sigma:Double,val za:Double=Double.NaN,val zb:Double=Double.NaN)
    private data class Depth(val z:Double,val offset:Double,val sigma:Double)
    private fun median(v:List<Double>)=v.sorted().let{(it[(it.size-1)/2]+it[it.size/2])/2}

    // Nearest intersection with the actual closed trace. A missing hit stays missing.
    private fun shift(v:View,x:Double,y:Double,tx:Double,ty:Double):Double {
        var best=3.0
        var d=Double.NaN
        var j=v.xs.lastIndex
        for(i in v.xs.indices){
            val ax=v.xs[j]-x
            val ay=v.ys[j]-y
            val bx=v.xs[i]-v.xs[j]
            val by=v.ys[i]-v.ys[j]
            j=i
            val den=tx*bx+ty*by
            if(abs(den)<1e-10)continue
            val u=-(ax*tx+ay*ty)/den
            if(u<0 || u>1)continue
            val s=(ay+by*u)*tx-(ax+bx*u)*ty
            if(abs(s)<best){d=s;best=abs(s)}
        }
        return d
    }

    private fun triangulate(v:List<View>,slope:DoubleArray,obs:DoubleArray,parity:Int):Depth? {
        val w=DoubleArray(v.size){if(obs[it].isFinite() && (parity<0 || it%2==parity))1.0 else 0.0}
        val a=DoubleArray(v.size)
        var z=0.0
        var off=0.0
        var se=0.0
        repeat(10){
            var sw=0.0
            var sx=0.0
            var sy=0.0
            for(i in v.indices)if(w[i]>0){
                a[i]=slope[i]/(1-z/v[i].z)
                sw+=w[i];sx+=a[i]*w[i];sy+=obs[i]*w[i]
            }
            if(sw<=0)return null
            sx/=sw;sy/=sw
            var xx=0.0
            var xy=0.0
            for(i in v.indices)if(w[i]>0){
                val dx=a[i]-sx
                xx+=w[i]*dx*dx
                xy+=w[i]*dx*(obs[i]-sy)
            }
            if(xx<1e-10)return null
            z=(xy/xx).coerceIn(-25.0,25.0)
            off=sy-z*sx
            var err=0.0
            for(i in v.indices)if(w[i]>0){
                val e=obs[i]-a[i]*z-off
                err+=w[i]*e*e
                w[i]=1/sqrt(1+e*e/(.09*.09))
            }
            se=max(.09,sqrt(err/sw))/sqrt(xx)
        }
        return Depth(z,off,se)
    }


    // Free center, apex and curvature. Start with linear least squares
    // in x, y and squared radius, then refine the exact spherical sag.
    private fun solve(m:Array<DoubleArray>):DoubleArray? {
        val n=m.size
        for(j in 0 until n){
            val i=(j until n).maxBy{abs(m[it][j])}
            val pivot=m[i][j]
            if(!pivot.isFinite() || abs(pivot)<1e-9)return null
            val row=m[i]
            m[i]=m[j]
            m[j]=row
            for(k in j..n)row[k]/=pivot
            for(h in 0 until n)if(h!=j){
                val a=m[h][j]
                for(k in j..n)m[h][k]-=a*row[k]
            }
        }
        return DoubleArray(n){m[it][n]}.takeIf{it.all(Double::isFinite)}
    }

    private data class Surface(val x:Double,val y:Double,val apex:Double,val k:Double) {
        fun z(e:Edge):Double {
            if(k==0.0)return apex+x*e.x+y*e.y
            val r2=(e.x-x).pow(2)+(e.y-y).pow(2)
            return apex-k*r2/(1+sqrt(1-k*k*r2))
        }
    }

    private fun fitSurface(edges:List<Edge>,plane:Boolean=false):Surface? {
        val n=if(plane)3 else 4
        var fit=Surface(0.0,0.0,0.0,0.0)
        repeat(16){iteration->
            val m=Array(n){DoubleArray(n+1)}
            for(e in edges){
                val residual=e.z-fit.z(e)
                val w=1/(e.sigma*if(iteration==0)e.sigma else hypot(e.sigma,residual))
                val row=if(plane)doubleArrayOf(e.x,e.y,1.0,residual)
                else if(iteration==0)doubleArrayOf(e.x,e.y,1.0,-0.5*(e.x*e.x+e.y*e.y),residual)
                else {
                    val x=e.x-fit.x
                    val y=e.y-fit.y
                    val r2=x*x+y*y
                    val q=sqrt(1-fit.k*fit.k*r2)
                    if(!q.isFinite() || q<1e-6)return null
                    doubleArrayOf(fit.k*x/q,fit.k*y/q,1.0,-r2/(q*(1+q)),residual)
                }
                for(i in 0 until n)for(j in 0..n)m[i][j]+=w*row[i]*row[j]
            }
            val d=solve(m) ?: return null
            if(!plane && iteration==0){
                if(d[3]<=1e-7)return null
                val x=d[0]/d[3]
                val y=d[1]/d[3]
                fit=Surface(x,y,d[2]+0.5*d[3]*(x*x+y*y),d[3])
            }else fit=Surface(fit.x+d[0],fit.y+d[1],fit.apex+d[2],fit.k+d.getOrElse(3){0.0})
            if(!plane && fit.k<=1e-7)return null
        }
        return fit.takeIf{edges.all{e->it.z(e).isFinite()}}
    }

    /** Use the same complete contour in every fit. The index only identifies a sample.
     * Registered profiles have no separate view depths, and require 400 measured samples. */
    internal fun evaluate(edges:List<Edge>,xs:DoubleArray,ys:DoubleArray,
                          registeredProfiles:Boolean=false):JSONObject {
        val out=JSONObject().put("support",edges.size).put("metricAuthority",false)
            .put("fitScope","GLOBAL_XYZ").put("viewSplitAvailable",!registeredProfiles)
        fun end(reason:String)=out.put("status",reason)
        val minimum=if(registeredProfiles)400 else 120
        if(edges.size<minimum || edges.any{it.index !in 0..799 || !it.sigma.isFinite() || it.sigma<=0 ||
                !it.x.isFinite() || !it.y.isFinite() || !it.z.isFinite()} ||
            edges.map{it.index}.distinct().size!=edges.size)
            return end("INSUFFICIENT_EDGE_SPAN")
        val s=fitSurface(edges) ?: return end("CURVATURE_UNRESOLVED")
        val plane=fitSurface(edges,true) ?: return end("SINGULAR_CONTROL")
        fun rms(model:Surface,data:List<Edge>)=sqrt(data.sumOf{(model.z(it)-it.z).pow(2)}/data.size)
        val err=rms(s,edges)
        val flat=rms(plane,edges)
        if(!err.isFinite() || !flat.isFinite())return end("INVALID_GLOBAL_RMS")
        val full=s.k*530.0
        out.put("candidateBase",full).put("radiusMm",1/s.k).put("apexHeightMm",s.apex)
            .put("centerPaperXmm",s.x).put("centerPaperYmm",s.y)
            .put("rmsMm",err).put("planeRmsMm",flat)
        if(xs.size!=800 || ys.size!=800 || s.apex<=0)return end("INVALID_CAP")
        var inside=false
        var j=799
        for(i in xs.indices){
            if((ys[i]>s.y)!=(ys[j]>s.y) &&
                s.x<xs[i]+(xs[j]-xs[i])*(s.y-ys[i])/(ys[j]-ys[i]))inside=!inside
            if(hypot(xs[i]-s.x,ys[i]-s.y)*s.k>=1)return end("INVALID_RADIUS")
            j=i
        }
        if(!inside)return end("APEX_OUTSIDE_LENS")
        // The apex must be surrounded by measured points, not just inside the 2D outline.
        // A gap of at least half a turn puts all samples in a single closed half-plane.
        val angles=edges.map{atan2(it.y-s.y,it.x-s.x)}.sorted()
        val gap=max(angles.first()+2*PI-angles.last(),angles.zipWithNext{a,b->b-a}.max())
        out.put("maxAngularGapDeg",Math.toDegrees(gap))
        if(gap>=PI)return end("ONE_SIDED_SUPPORT")
        if(!registeredProfiles){
            // Repeat on alternating camera views, keeping ALL supported contour locations.
            val a=fitSurface(edges.map{it.copy(z=it.za)})
            val b=fitSurface(edges.map{it.copy(z=it.zb)})
            fun base(f:Surface?):Any=f?.let{it.k*530} ?: JSONObject.NULL
            out.put("viewBaseA",base(a)).put("viewBaseB",base(b))
            if(a==null || b==null || abs(a.k-b.k)>0.25*max(a.k,b.k))
                return end("VIEW_SPLIT_DISAGREEMENT")
        }
        // Global residuals are in-sample, not an independent holdout.
        if(err>1.0 || err>=flat)return end("WEAK_CURVATURE")
        return end(READY)
    }

    fun fit(views:List<View>,edgeAudit:JSONArray?=null):JSONObject {
        val out=JSONObject().put("metricAuthority",false).put("baseMeasured",false)
            .put("views",views.size)
            .put("indices",JSONArray(views.map{it.index})).put("method","FIL_NORMAL_PARALLAX_FREE_SPHERE")
        fun end(status:String)=out.put("status",status)
        if(views.size<10)return end("NEED_TEN_TRACES")
        if(views.distinctBy{it.index}.size!=views.size || views.any{v->
            v.z<=50 || !v.z.isFinite() || !v.x.isFinite() || !v.y.isFinite() ||
            v.xs.size!=800 || v.ys.size!=800 ||
            v.xs.indices.any{!hypot(v.xs[it],v.ys[it]).isFinite() || hypot(v.xs[it],v.ys[it])>45.5}
        })return end("INVALID_TRACE")
        val ref=views.last()
        out.put("reference",ref.index)
        val edges=ArrayList<Edge>()
        val sectors=IntArray(8)
        for(k in 0 until 800){
            val x=ref.xs[k];val y=ref.ys[k]
            val dx=ref.xs[(k+5)%800]-ref.xs[(k+795)%800]
            val dy=ref.ys[(k+5)%800]-ref.ys[(k+795)%800]
            val len=hypot(dx,dy)
            if(len<1e-6)continue
            val tx=dx/len;val ty=dy/len
            val obs=DoubleArray(views.size){shift(views[it],x,y,tx,ty)}
            val n=obs.count{it.isFinite()}
            if(n<10)continue
            val slope=DoubleArray(views.size){i->
                val v=views[i]
                ((y-v.y)*tx-(x-v.x)*ty)/v.z
            }
            val h=triangulate(views,slope,obs,-1) ?: continue
            val a=triangulate(views,slope,obs,0) ?: continue
            val b=triangulate(views,slope,obs,1) ?: continue
            if(h.sigma>=2 || abs(a.z-b.z)>=2 || h.z<=-2*h.sigma || h.z>=12)continue
            val tangent=((ref.x-x)*tx+(ref.y-y)*ty)*h.z/ref.z
            val e=Edge(k,x-ty*h.offset+tx*tangent,y+tx*h.offset+ty*tangent,h.z,h.sigma,a.z,b.z)
            edges.add(e);sectors[k/100]++
            edgeAudit?.put(JSONArray(listOf(k,e.x,e.y,e.z,e.sigma,n,a.z,b.z)))
        }
        out.put("support",edges.size).put("sectors",JSONArray(sectors.toList()))

        val fit=evaluate(edges,ref.xs,ref.ys)
        for(key in fit.keys())out.put(key,fit.get(key))
        return out.put("baseMeasured",fit.optString("status")==READY)
    }
}
