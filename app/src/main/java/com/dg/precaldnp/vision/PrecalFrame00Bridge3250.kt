package com.dg.precaldnp.vision

import kotlin.math.*

/** Single frontal observation, in the rectified A4 bay before FIL roll.
 * A FIL fit locates the search strip only. All four contacts must be observed
 * on one scan line. No symmetry, wall allowance, Z, or OMA estimate. */
internal object PrecalFrame00Bridge3250 {
    data class Wall(val opening:Float,val nasal:Float)
    data class Row(val y:Int,val left:Wall,val right:Wall) {
        val gap get()=right.opening-left.opening
        val free get()=right.nasal-left.nasal
    }
    data class Measurement(val row:Row,val support:Int,val ppm:Float) {
        val openingMm get()=row.gap/ppm
        val freeMm get()=row.free/ppm
        val leftMm get()=(row.left.nasal-row.left.opening)/ppm
        val rightMm get()=(row.right.opening-row.right.nasal)/ppm
    }

    fun measure(gray:ByteArray,w:Int,h:Int,ppm:Float,leftX:Float,rightX:Float):Measurement? {
        require(w>0 && h>0 && w*h==gray.size && ppm.isFinite() && ppm>0)
        if(!leftX.isFinite()||!rightX.isFinite()||rightX<=leftX)return null
        val middle=((leftX+rightX)*.5f).roundToInt()
        val reach=(6*ppm).roundToInt()
        val minRows=max(4,ceil(2*ppm).toInt())
        fun wall(y:Int,seed:Float,step:Int):Wall? {
            val start=seed.roundToInt()-step*reach
            val end=middle-step
            val n=(end-start)*step
            if(start !in 1 until w-1||end !in 1 until w-1||n<8)return null
            fun v(k:Int)=(gray[y*w+start+k*step].toInt() and 255).toFloat()
            val flank=max(2,ppm.roundToInt()).coerceAtMost(n/3)
            val light=min((0 until flank).map{v(it)}.sorted()[flank/2],
                (0 until flank).map{v(n-it)}.sorted()[flank/2])
            val dark=(flank..n-flank).minOf{v(it)}
            if(light-dark<32f)return null
            val half=(light+dark)*.5f
            var a=1
            while(a<n&&v(a)>half)a++
            if(a<flank || a>=n-flank || v(a-1)<=half)return null
            var b=a
            while(b<n&&v(b)<=half)b++
            if(b>n-flank || v(b)<=half)return null
            fun crossing(k:Int)=start+step*(k-1+(half-v(k-1))/(v(k)-v(k-1)))
            val x=crossing(a);val z=crossing(b)
            if(abs(z-x)<1f || abs(x-seed)>5*ppm)return null
            // Reject a broken reflection or another object between this wall and the midline.
            if((b..n).any{v(it)<half})return null
            return Wall(x,z)
        }
        val bands=ArrayList<MutableList<Row>>()
        val tolerance=max(1.25f,ppm*.45f)
        for(y in 1 until h-1){
            val l=wall(y,leftX,1)?:continue
            val r=wall(y,rightX,-1)?:continue
            val row=Row(y,l,r)
            if(row.free<ppm || row.gap<=row.free)continue
            val prev=bands.lastOrNull()?.lastOrNull()
            if(prev==null || y!=prev.y+1 || abs(prev.left.opening-l.opening)>tolerance ||
                abs(prev.right.opening-r.opening)>tolerance ||
                abs(prev.left.nasal-l.nasal)>tolerance || abs(prev.right.nasal-r.nasal)>tolerance)
                bands.add(ArrayList())
            bands.last().add(row)
        }
        // Select a supported minimum, then keep a real row, never mix Y levels.
        return bands.filter{it.size>=minRows}.mapNotNull{band->
            val ordered=band.sortedBy{it.gap}
            val lo=ordered[(ordered.size-1)/5].gap
            val close=band.filter{abs(it.gap-lo)<=tolerance}
            if(close.size<minRows)null else Measurement(close.sortedBy{it.gap}[close.size/2],close.size,ppm)
        }.minByOrNull{it.openingMm}
    }
}
