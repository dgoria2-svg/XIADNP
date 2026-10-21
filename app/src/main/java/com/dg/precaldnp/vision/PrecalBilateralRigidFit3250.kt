package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import kotlin.math.*

/** One SE(2) transform for the entire observed front. Scale is fixed by the caller. */
object PrecalBilateralRigidFit3250 {
    // Giro residual respecto de la proyeccion nominal del FIL frontal.
    // R0 nasal pertenece al FIL, NO es una marca detectable en la foto facial.
    private const val MAX_GLOBAL_ROLL_DEG_3250 = 5f
    private const val ROLL_BOUNDARY_MARGIN_DEG_3250 = 0.25f
    data class Sample3250(val point3250:Point3250,val region3250:Int,val weight3250:Float=1f)
    data class Pose3250(val center3250:Point3250,val txPx3250:Float=0f,val tyPx3250:Float=0f,val rotationDeg3250:Float=0f) {
        fun map3250(p:Point3250):Point3250 {
            val a=rotationDeg3250*PI/180;val co=cos(a).toFloat();val si=sin(a).toFloat()
            val x=p.x3250-center3250.x3250;val y=p.y3250-center3250.y3250
            return Point3250(center3250.x3250+x*co-y*si+txPx3250,center3250.y3250+x*si+y*co+tyPx3250)
        }
    }
    data class Contact3250(val expected3250:Point3250,val observed3250:Point3250?,val distancePx3250:Float,val region3250:Int)
    data class Probe3250(val costPx3250:Float=6f,val support3250:List<Float> = listOf(0f,0f,0f),val contacts3250:List<Contact3250> = emptyList())
    data class Result3250(val available3250:Boolean,val reason3250:String,val pose3250:Pose3250,
                         val before3250:Probe3250=Probe3250(),val after3250:Probe3250=Probe3250(),val boundary3250:Boolean=false)

    /** Exact squared Euclidean distance transform, retaining the actual occupied pixel label. */
    private fun nearestPixels(binary:ByteArray,w:Int,h:Int):IntArray {
        val vertical=IntArray(w*h){-1};val sq=DoubleArray(w*h){1e20}
        for(x in 0 until w) {
            var last=-1
            for(y in 0 until h) {val i=y*w+x;if(binary[i].toInt()!=0)last=y
                if(last>=0){vertical[i]=last;val d=y-last;sq[i]=(d*d).toDouble()}}
            last=-1
            for(y in h-1 downTo 0) {val i=y*w+x;if(binary[i].toInt()!=0)last=y
                if(last>=0){val d=y-last;if(d.toDouble()*d<sq[i]){vertical[i]=last;sq[i]=d.toDouble()*d}}}
        }
        val out=IntArray(w*h){-1};val v=IntArray(w);val z=DoubleArray(w+1)
        for(y in 0 until h) {
            var k=-1
            for(q in 0 until w) {
                if(vertical[y*w+q]<0)continue
                var s=Double.NEGATIVE_INFINITY
                while(k>=0) {
                    val p=v[k];s=((sq[y*w+q]+q.toDouble()*q)-(sq[y*w+p]+p.toDouble()*p))/(2.0*(q-p))
                    if(s>z[k])break;k--
                }
                k++;v[k]=q;z[k]=if(k==0)Double.NEGATIVE_INFINITY else s;z[k+1]=Double.POSITIVE_INFINITY
            }
            if(k<0)continue
            var j=0
            for(x in 0 until w){while(j<k&&z[j+1]<x)j++;val xx=v[j];out[y*w+x]=vertical[y*w+xx]*w+xx}
        }
        return out
    }
    fun fit3250(samples:List<Sample3250>,center:Point3250,binary:ByteArray,w:Int,h:Int,ppm:Float):Result3250 {
        val zero=Pose3250(center)
        if(w<2||h<2||w.toLong()*h!=binary.size.toLong()||!ppm.isFinite()||ppm<=0||
            !center.x3250.isFinite()||!center.y3250.isFinite()||samples.any{it.region3250 !in 0..2||
                !it.point3250.x3250.isFinite()||!it.point3250.y3250.isFinite()||!it.weight3250.isFinite()||it.weight3250<=0}||
            (0..1).any { region -> samples.count{it.region3250==region}<8 })
            return Result3250(false,"invalid_or_missing_bilateral_source",zero)
        val nearest=nearestPixels(binary,w,h)
        fun evaluate(p:Pose3250,contacts:Boolean=false):Probe3250 {
            val costs=FloatArray(3);val weights=FloatArray(3);val count=IntArray(3);val matches=IntArray(3)
            val rows=if(contacts)ArrayList<Contact3250>()else null
            val a=p.rotationDeg3250*PI/180;val co=cos(a).toFloat();val si=sin(a).toFloat()
            for(s in samples) {
                val dx=s.point3250.x3250-center.x3250;val dy=s.point3250.y3250-center.y3250
                val x=center.x3250+dx*co-dy*si+p.txPx3250;val y=center.y3250+dx*si+dy*co+p.tyPx3250
                val xx=x.roundToInt();val yy=y.roundToInt()
                val index=if(xx in 0 until w&&yy in 0 until h)nearest[yy*w+xx]else -1
                val d=if(index>=0)hypot(x-index%w,y-index/w)else Float.POSITIVE_INFINITY
                val region=s.region3250;costs[region]+=d.coerceAtMost(6f)*s.weight3250;weights[region]+=s.weight3250
                count[region]++;if(d<=2f)matches[region]++
                if(rows!=null)rows+=Contact3250(Point3250(x,y),if(d<=6f)Point3250((index%w).toFloat(),(index/w).toFloat())else null,d,region)
            }
            var total=0f;var den=0f
            for(i in 0..2)if(weights[i]>0){val importance=if(i==2).1f else .45f;total+=importance*costs[i]/weights[i];den+=importance}
            return Probe3250(total/den,List(3){if(count[it]>0)matches[it].toFloat()/count[it]else 0f},rows?:emptyList())
        }
        val before=evaluate(zero,true)
        if(nearest.all{it<0})return Result3250(false,"no_target_evidence",zero,before,before)
        var best=zero;var score=before.costPx3250
        fun tryPose(p:Pose3250) {
            val cost=evaluate(p).costPx3250
            val movement=abs(p.txPx3250)+abs(p.tyPx3250)+abs(p.rotationDeg3250)
            val oldMovement=abs(best.txPx3250)+abs(best.tyPx3250)+abs(best.rotationDeg3250)
            if(cost<score-1e-5f||(abs(cost-score)<=1e-5f&&movement<oldMovement)){best=p;score=cost}
        }
        // El frontal se orienta una sola vez mediante la proyeccion nominal:
        // reflejo OD/OI + linea pupilar. Solo se permite el giro residual de calce.
        for(a in -5..5)for(y in -8..8)for(x in -4..4)
            tryPose(Pose3250(center,x*ppm,y*ppm,a.toFloat()))
        val coarse=best
        for(a in -4..4)for(y in -3..3)for(x in -3..3) {
            val angle3250=coarse.rotationDeg3250+a*.25f
            if(abs(angle3250)<=MAX_GLOBAL_ROLL_DEG_3250)
                tryPose(Pose3250(center,coarse.txPx3250+x*.25f*ppm,
                    coarse.tyPx3250+y*.25f*ppm,angle3250))
        }
        val after=evaluate(best,true)
        val available=after.contacts3250.count{it.region3250==0&&it.observed3250!=null}>=8&&
            after.contacts3250.count{it.region3250==1&&it.observed3250!=null}>=8
        val boundary=abs(best.txPx3250)>=4.74f*ppm||abs(best.tyPx3250)>=8.74f*ppm||abs(best.rotationDeg3250)>=MAX_GLOBAL_ROLL_DEG_3250-ROLL_BOUNDARY_MARGIN_DEG_3250
        return Result3250(available,if(available)"bilateral_rigid_diagnostic_only"else "insufficient_bilateral_target",best,before,after,boundary)
    }
}
