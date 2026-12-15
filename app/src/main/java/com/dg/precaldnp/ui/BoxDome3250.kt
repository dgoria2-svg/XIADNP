package com.dg.precaldnp.ui

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*

/**
 * Debug only. Triangulate the moving silhouette along normals in the paper plane.
 * A fixed radius is a hypothesis. The edge does not measure the interior of a lens.
 */
internal object BoxDome3250 {
    const val READY="BASE4_EDGE_FIT"
    private const val R=132.5
    data class View(val index:Int,val x:Double,val y:Double,val z:Double,
                    val xs:DoubleArray,val ys:DoubleArray)
    private data class Edge(val x:Double,val y:Double,val z:Double,val sigma:Double)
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

    // Weighted Gauss-Newton, soft L1. Also fit a free plane as a control.
    private fun surface(edges:List<Edge>,plane:Boolean):DoubleArray? {
        val p=doubleArrayOf(0.0,0.0,if(plane)0.0 else 5.0)
        fun pred(e:Edge):Double {
            if(plane)return p[2]+p[0]*e.x+p[1]*e.y
            val x=e.x-p[0];val y=e.y-p[1]
            return p[2]-R+sqrt(R*R-x*x-y*y)
        }
        repeat(12){
            val m=Array(3){DoubleArray(4)}
            for(e in edges){
                val r=pred(e)-e.z
                val w=1/(e.sigma*hypot(e.sigma,r))
                val den=if(plane)1.0 else pred(e)-p[2]+R
                val row=doubleArrayOf(if(plane)e.x else (e.x-p[0])/den,
                    if(plane)e.y else (e.y-p[1])/den,1.0,-r)
                for(i in 0..2)for(j in 0..3)m[i][j]+=w*row[i]*row[j]
            }
            for(i in 0..2){
                val pivot=m[i][i]
                if(!pivot.isFinite() || pivot<=1e-9)return null
                for(j in i..3)m[i][j]/=pivot
                for(k in 0..2)if(k!=i){
                    val scale=m[k][i]
                    for(j in i..3)m[k][j]-=scale*m[i][j]
                }
            }
            for(i in 0..2)p[i]+=m[i][3]
        }
        return (p+median(edges.map{abs(pred(it)-it.z)})).takeIf{it.all(Double::isFinite)}
    }

    fun fit(views:List<View>,edgeAudit:JSONArray?=null):JSONObject {
        val out=JSONObject().put("metricAuthority",false).put("baseMeasured",false)
            .put("base",4.0).put("radiusMm",R).put("views",views.size)
            .put("indices",JSONArray(views.map{it.index})).put("method","FIL_NORMAL_PARALLAX_BASE4")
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
            val e=Edge(x-ty*h.offset+tx*tangent,y+tx*h.offset+ty*tangent,h.z,h.sigma)
            edges.add(e);sectors[k/100]++
            edgeAudit?.put(JSONArray(listOf(k,e.x,e.y,e.z,e.sigma,n,a.z,b.z)))
        }
        out.put("support",edges.size).put("sectors",JSONArray(sectors.toList()))
        if(sectors.count{it>0}<3)return end("INSUFFICIENT_EDGE_SPAN")
        val p=surface(edges,false) ?: return end("SINGULAR_FIT")
        val plane=surface(edges,true) ?: return end("SINGULAR_CONTROL")
        val cx=(ref.xs.min()+ref.xs.max())/2
        val cy=(ref.ys.min()+ref.ys.max())/2
        out.put("apexHeightMm",p[2]).put("sphereMedianMm",p[3]).put("planeMedianMm",plane[3])
            .put("centerPaperXmm",p[0]).put("centerPaperYmm",p[1])
            .put("dxMm",p[0]-cx).put("dyMm",p[1]-cy)
            .put("centerReference","VIDEO_TRACE_BOX_X_RIGHT_Y_DOWN")
        var inside=false
        var j=799
        for(i in 0..799){
            if((ref.ys[i]>p[1])!=(ref.ys[j]>p[1]) &&
                p[0]<ref.xs[i]+(ref.xs[j]-ref.xs[i])*(p[1]-ref.ys[i])/(ref.ys[j]-ref.ys[i]))inside=!inside
            j=i
        }
        return end(if(inside && p[2]>0)READY else "APEX_OUTSIDE_LENS")
    }
}
