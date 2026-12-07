package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import kotlin.math.*

/** The paper crosses establish coordinates, never observed rim pixels. */
object PrecalBilateralReference3250 {
    fun referenceScale3250(left:Point3250,right:Point3250):Float {
        require(listOf(left.x3250,left.y3250,right.x3250,right.y3250).all{it.isFinite()})
        return (hypot(right.x3250-left.x3250,right.y3250-left.y3250)/65f).also{require(it>0f)}
    }
    const val RAYS3250=800
    /**
     * Independent POSE-ONLY sampling gate. NOT the projected white/cyan
     * tracing mask, which keeps its established +/-4mm allowance and bridge.
     */
    const val POSE_FIT_RADIAL_HALF_WIDTH_MM3250=0.3f
    const val VIDEO_X_MARGIN_MM3250=4f
    const val CROSS_Y_MM3250=230f
    val CROSS_X_MM3250=listOf(72.5f,137.5f)
    data class Veto3250(val binary3250:ByteArray,val excluded3250:ByteArray)
    data class Ray3250(val ray3250:Int,val candidates3250:List<Point3250>,val selected3250:Point3250?)
    fun front3250(binary:ByteArray,w:Int,h:Int,left:Point3250,right:Point3250,
                  leftRays:List<Ray3250>,rightRays:List<Ray3250>,ppm:Float,
                  halfWidthMm3250:Float=4f,
                  unrestrictedBridge3250:Boolean=true,
                   xMarginMm3250:Float=2f):ByteArray {
        require(w>0&&h>0&&w.toLong()*h==binary.size.toLong()&&ppm.isFinite()&&ppm>0)
        require(halfWidthMm3250.isFinite()&&halfWidthMm3250>0f)
        require(xMarginMm3250.isFinite()&&xMarginMm3250>=0f)
        require(leftRays.size==800&&rightRays.size==800)
        val l=leftRays.mapNotNull{it.selected3250};val r=rightRays.mapNotNull{it.selected3250}
        require(l.size>=280&&r.size>=280){"insufficient_source_radial_support"}
        val points=l+r;val mid=(left.x3250+right.x3250)/2
        val x0=points.minOf{it.x3250}-xMarginMm3250*ppm
        val x1=points.maxOf{it.x3250}+xMarginMm3250*ppm
        val y0=points.minOf{it.y3250}-4*ppm;val y1=points.maxOf{it.y3250}+1.5f*ppm
        val radialHalfWidthPx3250=halfWidthMm3250*ppm
        val bridgeL=l.maxOf{it.x3250}-.5f*ppm;val bridgeR=r.minOf{it.x3250}+.5f*ppm
        val out=ByteArray(binary.size)
        for(i in binary.indices) {
            if(binary[i].toInt()==0)continue
            val x=(i%w).toFloat();val y=(i/w).toFloat()
            if(x<x0||x>x1||y<y0||y>y1)continue
            // Restore EXACTLY the established white/cyan tracing mask when
            // unrestrictedBridge=true (original +/-4mm path).
            // Only pose sampling disables the bridge bypass and uses +/-0.3mm.
            if(unrestrictedBridge3250&&x in bridgeL..bridgeR&&y<=max(left.y3250,right.y3250)) {
                out[i]=binary[i];continue
            }
            val c=if(x<mid)left else right;val rays=if(x<mid)leftRays else rightRays
            val a=atan2((y-c.y3250).toDouble(),(x-c.x3250).toDouble())
            val j=((a*800/(2*PI)).roundToInt()%800+800)%800
            val p=rays[j].selected3250?:continue
            val delta=hypot(x-c.x3250,y-c.y3250)-hypot(p.x3250-c.x3250,p.y3250-c.y3250)
            if(abs(delta)<=radialHalfWidthPx3250)out[i]=binary[i]
        }
        return out
    }

    fun veto3250(binary:ByteArray,invalid:ByteArray,w:Int,h:Int,crosses:List<Point3250>,ppm:Float):Veto3250 {
        require(w>0&&h>0&&w.toLong()*h==binary.size.toLong()&&invalid.size==binary.size)
        require(ppm.isFinite()&&ppm>0&&crosses.all{it.x3250.isFinite()&&it.y3250.isFinite()})
        val out=binary.copyOf();val mask=invalid.copyOf()
        // 14mm arms + 0.23mm printed stroke + optical/Sobel halo. No rectangular hole.
        val halo=.6f*ppm+3f;val halfLength=7f*ppm+halo
        for(c in crosses)for(y in max(0,floor(c.y3250-halfLength).toInt())..min(h-1,ceil(c.y3250+halfLength).toInt()))
            for(x in max(0,floor(c.x3250-halfLength).toInt())..min(w-1,ceil(c.x3250+halfLength).toInt())) {
                val dx=abs(x-c.x3250);val dy=abs(y-c.y3250)
                if((dx<=halfLength&&dy<=halo)||(dy<=halfLength&&dx<=halo))mask[y*w+x]=255.toByte()
            }
        for(i in out.indices)if(mask[i].toInt()!=0)out[i]=0
        return Veto3250(out,mask)
    }
    private fun expectedRadius(guide:List<Point3250>,c:Point3250,co:Float,si:Float):Float {
        var best=Float.POSITIVE_INFINITY
        for(i in guide.indices) {
            val a=guide[i];val b=guide[(i+1)%guide.size]
            val ax=a.x3250-c.x3250;val ay=a.y3250-c.y3250
            val sx=b.x3250-a.x3250;val sy=b.y3250-a.y3250;val den=co*sy-si*sx
            if(abs(den)<1e-6f)continue
            val r=(ax*sy-ay*sx)/den;val u=(ax*si-ay*co)/den
            if(r>0&&u>=0&&u<=1&&r<best)best=r
        }
        return best
    }
    fun radial3250(binary:ByteArray,excluded:ByteArray,w:Int,h:Int,cross:Point3250,
                   guide:List<Point3250>,ppm:Float):List<Ray3250> {
        require(w>0&&h>0&&w.toLong()*h==binary.size.toLong()&&excluded.size==binary.size)
        require(ppm.isFinite()&&ppm>0&&cross.x3250 in 0f..(w-1f)&&cross.y3250 in 0f..(h-1f))
        require(guide.size>=3&&guide.all{it.x3250.isFinite()&&it.y3250.isFinite()})
        val expected=FloatArray(RAYS3250)
        val all=Array(RAYS3250){emptyList<Point3250>()}
        val options=Array(RAYS3250){emptyList<Point3250?>()}
        for(j in 0 until RAYS3250) {
            val a=j*2*PI/RAYS3250;val co=cos(a).toFloat();val si=sin(a).toFloat()
            val rr=expectedRadius(guide,cross,co,si);expected[j]=rr
            val hits=ArrayList<Point3250>();var last=-1
            var r=.5f
            while(r<hypot(w.toFloat(),h.toFloat())) {
                val x=(cross.x3250+r*co).roundToInt();val y=(cross.y3250+r*si).roundToInt()
                if(x !in 0 until w||y !in 0 until h)break
                val index=y*w+x
                if(index!=last&&binary[index].toInt()!=0&&excluded[index].toInt()==0)hits+=Point3250(x.toFloat(),y.toFloat())
                last=index;r+=.5f
            }
            // Preserve every occupied candidate; selection is a separate closed-chain calculation.
            all[j]=hits
            val nearby=hits.filter { abs((it.x3250-cross.x3250)*co+(it.y3250-cross.y3250)*si-rr)<=1.2f*ppm }
            val grouped=ArrayList<Point3250>()
            for(p in nearby.sortedBy{abs(hypot(it.x3250-cross.x3250,it.y3250-cross.y3250)-rr)})
                if(grouped.none{hypot(it.x3250-p.x3250,it.y3250-p.y3250)<1.5f}) {grouped+=p;if(grouped.size==8)break}
            options[j]=grouped+listOf<Point3250?>(null)
        }
        fun delta(j:Int,p:Point3250?)=p?.let{(hypot(it.x3250-cross.x3250,it.y3250-cross.y3250)-expected[j])/ppm}
        fun unary(j:Int,p:Point3250?)=delta(j,p)?.let{abs(it)}?:2f
        fun transition(j:Int,p:Point3250?,k:Int,q:Point3250?):Float {
            val x=delta(j,p);val y=delta(k,q)
            return if(x==null||y==null).2f else .5f*abs(x-y).coerceAtMost(2f)
        }
        var bestCost=Float.POSITIVE_INFINITY;var best=IntArray(RAYS3250){options[it].lastIndex}
        for(first in options[0].indices) {
            var costs=FloatArray(options[0].size){if(it==first)unary(0,options[0][it])else Float.POSITIVE_INFINITY}
            val parents=Array(RAYS3250){IntArray(options[it].size)}
            for(j in 1 until RAYS3250) {
                val next=FloatArray(options[j].size){Float.POSITIVE_INFINITY}
                for(k in options[j].indices)for(prev in options[j-1].indices) {
                    val cost=costs[prev]+unary(j,options[j][k])+transition(j,options[j][k],j-1,options[j-1][prev])
                    if(cost<next[k]){next[k]=cost;parents[j][k]=prev}
                }
                costs=next
            }
            for(last in costs.indices) {
                val cost=costs[last]+transition(799,options[799][last],0,options[0][first])
                if(cost<bestCost) {
                    bestCost=cost;val chain=IntArray(RAYS3250);chain[799]=last
                    for(j in 799 downTo 1)chain[j-1]=parents[j][chain[j]]
                    best=chain
                }
            }
        }
        return List(RAYS3250){Ray3250(it,all[it],options[it][best[it]])}
    }
}
