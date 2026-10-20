package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import kotlin.math.*

/** Diagnostic only. Receives an already-scaled contour and never changes its size/shape. */
object PrecalPupilRigidFit3250 {
    private const val RAYS = 800
    private const val WINDOW_PX = 6f
    private const val MATCH_PX = 2f
    private const val LATERAL_PX = 1.25f
    private val step = 2.0 * PI / RAYS
    private val cosines = FloatArray(RAYS) { cos(it*step).toFloat() }
    private val sines = FloatArray(RAYS) { sin(it*step).toFloat() }

    data class Contact3250(
        val ray3250:Int, val expected3250:Point3250?=null,
        val observed3250:Point3250?=null, val radialDeltaPx3250:Float=Float.NaN,
        val coincident3250:Boolean=false
    )
    data class Probe3250(
        val contacts3250:List<Contact3250> = List(RAYS) { Contact3250(it) },
        val cost3250:Float=WINDOW_PX, val support3250:Float=0f
    )
    data class Result3250(
        val available3250:Boolean=false, val reason3250:String,
        val points3250:List<Point3250> = emptyList(),
        val txPx3250:Float=0f, val tyPx3250:Float=0f, val rotationDeg3250:Float=0f,
        val probe3250:Probe3250=Probe3250(), val initialProbe3250:Probe3250=Probe3250(),
        val atSearchBoundary3250:Boolean=false
    )
    private data class Hit(val radius:Float,val point:Point3250,val lateral:Float)
    private data class Pose(val tx:Float,val ty:Float,val angle:Float)
    private data class Score(val cost:Float,val support:Float)

    fun correctedGuess3250(guess3250:Float, divisor3250:Float = 1.025f):Float =
        if(guess3250.isFinite() && guess3250>0f && divisor3250.isFinite() && divisor3250>0f)
            guess3250/divisor3250 else Float.NaN

    private fun valid(points:List<Point3250>,pupil:Point3250,binary:ByteArray,w:Int,h:Int):Boolean =
        w>1 && h>1 && w.toLong()*h==binary.size.toLong() && points.size>=3 &&
            points.all { it.x3250.isFinite() && it.y3250.isFinite() } &&
            pupil.x3250.isFinite() && pupil.y3250.isFinite() &&
            pupil.x3250>=0 && pupil.x3250<w && pupil.y3250>=0 && pupil.y3250<h

    /** Exact ray/segment intersections; the pupil, not the FIL center, is the origin. */
    private fun radii(points:List<Point3250>,pupil:Point3250):FloatArray {
        val out=FloatArray(RAYS) { Float.POSITIVE_INFINITY }
        for(i in points.indices) {
            val a=points[i];val b=points[(i+1)%points.size]
            val ax=a.x3250-pupil.x3250;val ay=a.y3250-pupil.y3250
            val bx=b.x3250-pupil.x3250;val by=b.y3250-pupil.y3250
            val sx=bx-ax;val sy=by-ay
            val t0=atan2(ay.toDouble(),ax.toDouble())
            var delta=atan2(by.toDouble(),bx.toDouble())-t0
            while(delta>PI)delta-=2*PI
            while(delta< -PI)delta+=2*PI
            val lo=ceil(min(t0,t0+delta)/step-1e-8).toInt()
            val hi=floor(max(t0,t0+delta)/step+1e-8).toInt()
            for(k in lo..hi) {
                val j=((k%RAYS)+RAYS)%RAYS;val dx=cosines[j];val dy=sines[j]
                val den=dx*sy-dy*sx
                if(abs(den)<1e-7f)continue
                val r=(ax*sy-ay*sx)/den;val u=(ax*dy-ay*dx)/den
                if(r>0 && u>=-1e-4f && u<=1.0001f && r<out[j])out[j]=r
            }
        }
        return out
    }

    private fun pools(binary:ByteArray,w:Int,pupil:Point3250,seed:FloatArray,margin:Float):Array<List<Hit>> {
        val pixels=binary.indices.filter { binary[it].toInt()!=0 }.toIntArray()
        return Array(RAYS) { j ->
            val hits=ArrayList<Hit>();val co=cosines[j];val si=sines[j]
            for(index in pixels) {
                val x=index%w;val y=index/w
                val dx=x-pupil.x3250;val dy=y-pupil.y3250
                val r=dx*co+dy*si
                if(r<=0f || abs(r-seed[j])>margin)continue
                val lateral=abs(dx*si-dy*co)
                if(lateral<=LATERAL_PX)hits+=Hit(r,Point3250(x.toFloat(),y.toFloat()),lateral)
            }
            hits.sortedWith(compareBy<Hit>{it.radius}.thenBy{it.lateral})
        }
    }
    private fun nearest(hits:List<Hit>,r:Float):Hit? {
        if(hits.isEmpty() || !r.isFinite())return null
        var lo=0;var hi=hits.size
        while(lo<hi) { val mid=(lo+hi)/2;if(hits[mid].radius<r)lo=mid+1 else hi=mid }
        var best=hits[lo.coerceAtMost(hits.lastIndex)]
        // Equal-radius pixels can differ laterally. Prefer the closest to the ray.
        for(k in max(0,lo-4)..min(hits.lastIndex,lo+4)) {
            val a=hits[k];val d=abs(a.radius-r);val bd=abs(best.radius-r)
            if(d<bd-1e-5f || (abs(d-bd)<=1e-5f && a.lateral<best.lateral))best=a
        }
        return best.takeIf { abs(it.radius-r)<=WINDOW_PX }
    }
    private fun weight(j:Int):Float = if(j in 500 until 700) .2f else 1f
    private fun score(rr:FloatArray,pool:Array<List<Hit>>):Score {
        var cost=0f;var den=0f;var matches=0
        for(j in 0 until RAYS) {
            val hit=nearest(pool[j],rr[j]);val error=if(hit==null)WINDOW_PX else abs(hit.radius-rr[j])
            cost+=weight(j)*error;den+=weight(j)
            if(hit!=null && error<=MATCH_PX)matches++
        }
        return Score(cost/den,matches.toFloat()/RAYS)
    }
    private fun probe(points:List<Point3250>,pupil:Point3250,pool:Array<List<Hit>>):Probe3250 {
        val rr=radii(points,pupil);val score=score(rr,pool)
        return Probe3250(List(RAYS) { j ->
            val r=rr[j];val expected=if(r.isFinite()) Point3250(pupil.x3250+r*cosines[j],pupil.y3250+r*sines[j]) else null
            val hit=nearest(pool[j],r)
            Contact3250(j,expected,hit?.point,hit?.let { it.radius-r } ?: Float.NaN,
                hit!=null && abs(hit.radius-r)<=MATCH_PX)
        },score.cost,score.support)
    }
    fun probe3250(points3250:List<Point3250>,pupil3250:Point3250,binary3250:ByteArray,w3250:Int,h3250:Int):Probe3250 {
        if(!valid(points3250,pupil3250,binary3250,w3250,h3250))return Probe3250()
        val rr=radii(points3250,pupil3250)
        return probe(points3250,pupil3250,pools(binary3250,w3250,pupil3250,rr,WINDOW_PX))
    }
    private fun transform(points:List<Point3250>,center:Point3250,p:Pose):List<Point3250> {
        val r=Math.toRadians(p.angle.toDouble());val co=cos(r).toFloat();val si=sin(r).toFloat()
        return points.map { val x=it.x3250-center.x3250;val y=it.y3250-center.y3250
            Point3250(center.x3250+x*co-y*si+p.tx,center.y3250+x*si+y*co+p.ty) }
    }
    fun fit3250(points3250:List<Point3250>,pupil3250:Point3250,binary3250:ByteArray,w3250:Int,h3250:Int,pxmm3250:Float):Result3250 {
        if(!valid(points3250,pupil3250,binary3250,w3250,h3250) || !pxmm3250.isFinite() || pxmm3250<=0f)
            return Result3250(reason3250="invalid_input")
        val initialRadii=radii(points3250,pupil3250)
        if(initialRadii.any { !it.isFinite() })return Result3250(reason3250="pupil_outside_prior",points3250=points3250)
        val extent=points3250.maxOf { hypot(it.x3250-pupil3250.x3250,it.y3250-pupil3250.y3250) }
        val margin=WINDOW_PX+6f*pxmm3250+extent*.14f
        val pool=pools(binary3250,w3250,pupil3250,initialRadii,margin)
        val initial=probe(points3250,pupil3250,pool)
        if(pool.all { it.isEmpty() })return Result3250(reason3250="no_binary_contacts",points3250=points3250,probe3250=initial,initialProbe3250=initial)
        val center=Point3250((points3250.minOf{it.x3250}+points3250.maxOf{it.x3250})/2,
            (points3250.minOf{it.y3250}+points3250.maxOf{it.y3250})/2)
        val sample=if(points3250.size<=180)points3250 else List(180){points3250[it*points3250.size/180]}
        var best=Pose(0f,0f,0f);var bestScore=score(radii(sample,pupil3250),pool)
        fun eval(p:Pose) {
            val s=score(radii(transform(sample,center,p),pupil3250),pool)
            val motion=abs(p.tx)+abs(p.ty)+abs(p.angle)
            val oldMotion=abs(best.tx)+abs(best.ty)+abs(best.angle)
            if(s.cost<bestScore.cost-1e-5f || (abs(s.cost-bestScore.cost)<=1e-5f &&
                (s.support>bestScore.support+1e-5f || (abs(s.support-bestScore.support)<=1e-5f && motion<oldMotion)))) {
                best=p;bestScore=s
            }
        }
        for(a in -6..6)for(y in -4..4)for(x in -2..2)eval(Pose(x*pxmm3250,y*pxmm3250,a.toFloat()))
        val coarse=best
        for(a in -4..4)for(y in -3..3)for(x in -3..3)
            eval(Pose(coarse.tx+x*.25f*pxmm3250,coarse.ty+y*.25f*pxmm3250,coarse.angle+a*.25f))
        val fitted=transform(points3250,center,best);val final=probe(fitted,pupil3250,pool)
        val available=final.contacts3250.count { it.observed3250!=null }>=8
        val boundary=abs(best.tx)>=2.74f*pxmm3250 || abs(best.ty)>=4.74f*pxmm3250 || abs(best.angle)>=6.99f
        return Result3250(available,if(available)"rigid_diagnostic_only" else "insufficient_contacts",fitted,
            best.tx,best.ty,best.angle,final,initial,boundary)
    }
}
