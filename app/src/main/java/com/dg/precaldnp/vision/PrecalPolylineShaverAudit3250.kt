package com.dg.precaldnp.vision

import android.graphics.PointF
import kotlin.math.*

/**
 * Diagnostico de ramales sobre polilineas existentes.
 * No modifica polilineas, puntos, binario ni evidencia del radial.
 * Proveniencia 1/2=imagen observada; 3=Precal proyectado (NO autoridad).
 */
object PrecalPolylineShaverAudit3250 {
    data class Candidate3250(
        val polyId3250: Int, val trunkId3250: Int,
        val lengthPx3250: Float, val joinPx3250: Float,
        val exitAngleDeg3250: Float, val inwardPx3250: Float,
        val rejoined3250: Boolean, val observedFraction3250: Float,
        val suggestShave3250: Boolean
    )
    data class Result3250(
        val suggestedIds3250: Set<Int>,
        val candidates3250: List<Candidate3250>,
        val trunkIds3250: Set<Int>,
        val note3250: String = "no_points_deleted; internal_branches_not_yet_split"
    )

    private fun dist(a:PointF,b:PointF)=hypot(a.x-b.x,a.y-b.y)
    private fun arc(points:List<PointF>):Float {
        var total=0f
        for(i in 1 until points.size) total+=dist(points[i-1],points[i])
        return total
    }
    private fun unit(a:PointF,b:PointF):PointF {
        val dx=b.x-a.x;val dy=b.y-a.y;val d=hypot(dx,dy)
        return if(d>0.001f) PointF(dx/d,dy/d) else PointF(0f,0f)
    }
    private fun nearest(points:List<PointF>,p:PointF):Pair<Int,Float> {
        var best=Float.POSITIVE_INFINITY;var at=-1
        for(i in points.indices step 3) {
            val d=dist(points[i],p)
            if(d<best){best=d;at=i}
        }
        return at to best
    }
    private fun observed(points:List<PointF>,origins:ByteArray,w:Int,h:Int):Float {
        if(origins.size!=w*h)return 0f
        var n=0;var good=0
        for(p in points) {
            val x=p.x.roundToInt();val y=p.y.roundToInt()
            if(x !in 0 until w||y !in 0 until h)continue
            n++
            val origin=origins[y*w+x].toInt() and 255
            if(origin==1||origin==2)good++
        }
        return if(n>0)good.toFloat()/n else 0f
    }

    fun audit3250(
        polylines3250:List<EdgeMapPolylineDebug3250.Polyline3250>,
        pupilLocal3250:PointF,origins3250:ByteArray,
        w3250:Int,h3250:Int
    ):Result3250 {
        if(w3250<=0||h3250<=0||origins3250.size!=w3250*h3250)
            return Result3250(emptySet(),emptyList(),emptySet(),"missing_origin_provenance")
        val lengths=polylines3250.map{arc(it.pointsLocal)}
        val fractions=polylines3250.map{observed(it.pointsLocal,origins3250,w3250,h3250)}
        // Los troncos solo pueden tener soporte DNP observado, no celeste proyectado.
        val trunks=polylines3250.indices.filter{lengths[it]>=90f&&fractions[it]>=0.65f}.toSet()
        val result=ArrayList<Candidate3250>()
        for(id in polylines3250.indices) {
            if(id in trunks||lengths[id]>30f||lengths[id]<3f||fractions[id]<0.65f)continue
            val pts=polylines3250[id].pointsLocal
            if(pts.size<4)continue
            data class Join(val trunk:Int,val index:Int,val start:Boolean,val gap:Float)
            var best:Join?=null
            for(trunk in trunks){
                val line=polylines3250[trunk].pointsLocal
                if(line.size<15)continue
                for(start in listOf(true,false)){
                    val (idx,gap)=nearest(line,if(start)pts.first() else pts.last())
                    if(idx>=0&&gap<=5f&&(best==null||gap<best.gap))
                        best=Join(trunk,idx,start,gap)
                }
            }
            val j=best?:continue
            val base=if(j.start)pts.first() else pts.last()
            val free=if(j.start)pts.last() else pts.first()
            val line=polylines3250[j.trunk].pointsLocal
            val lo=max(0,j.index-6);val hi=min(line.lastIndex,j.index+6)
            val tangent=unit(line[lo],line[hi])
            val limb=unit(base,if(j.start)pts[min(pts.lastIndex,6)] else pts[max(0,pts.lastIndex-6)])
            val dot=abs(tangent.x*limb.x+tangent.y*limb.y).coerceIn(0f,1f)
            val exit=Math.toDegrees(acos(dot.toDouble())).toFloat()
            val inward=unit(base,pupilLocal3250)
            val inwardPx=(free.x-base.x)*inward.x+(free.y-base.y)*inward.y
            val (freeIndex,freeGap)=nearest(line,free)
            val rejoined=freeIndex>=0&&freeGap<=4f&&abs(freeIndex-j.index)>8
            val shave=exit>=22f&&inwardPx>=4f&&!rejoined
            result+=Candidate3250(id,j.trunk,lengths[id],j.gap,exit,inwardPx,rejoined,fractions[id],shave)
        }
        return Result3250(result.filter{it.suggestShave3250}.map{it.polyId3250}.toSet(),result,trunks)
    }
}
