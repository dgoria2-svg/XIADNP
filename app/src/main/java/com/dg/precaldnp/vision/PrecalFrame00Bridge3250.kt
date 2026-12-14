package com.dg.precaldnp.vision

import kotlin.math.*

/** Single frontal observation, in the rectified A4 bay before FIL roll.
 * A FIL fit locates the search strip only. Both openings must be on the same
 * observed row. Only a strict four-contact band supplies a Face anchor. */
internal object PrecalFrame00Bridge3250 {
    data class Wall(val opening:Float,val nasal:Float)
    data class Row(val y:Int,val left:Wall,val right:Wall) {
        val gap get()=right.opening-left.opening
        val free get()=right.nasal-left.nasal
    }
    data class Measurement(val row:Row,val support:Int,val ppm:Float,
        val wallsVerified:Boolean=row.free.isFinite()) {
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
            if((b..n).none{v(it)<half})return Wall(x,z)
            // A second dip after a sustained return to local paper may be a
            // separate object. Never swallow that gap into a wall estimate.
            var run=0
            for(i in b..n){
                if(v(i)<half && run>=flank)return null
                run=if(v(i)>=light-16f)run+1 else 0
            }
            return Wall(x,Float.NaN)
        }
        val complete=ArrayList<MutableList<Row>>()
        val inner=ArrayList<MutableList<Row>>()
        val tolerance=max(1.25f,ppm*.45f)
        fun append(bands:MutableList<MutableList<Row>>,row:Row,checkWalls:Boolean){
            val prev=bands.lastOrNull()?.lastOrNull()
            if(prev==null || row.y!=prev.y+1 ||
                abs(prev.left.opening-row.left.opening)>tolerance ||
                abs(prev.right.opening-row.right.opening)>tolerance ||
                (checkWalls && (abs(prev.left.nasal-row.left.nasal)>tolerance ||
                    abs(prev.right.nasal-row.right.nasal)>tolerance)))
                bands.add(ArrayList())
            bands.last().add(row)
        }
        fun paperAtCenter(y:Int):Boolean {
            val radius=max(2,ppm.roundToInt())
            fun value(x:Int)=gray[y*w+x].toInt() and 255
            val ends=listOf(leftX.roundToInt()-reach,rightX.roundToInt()+reach)
            if(ends[0]<0 || ends[1]>=w || middle-radius<0 || middle+radius>=w)return false
            val central=(middle-radius..middle+radius).map(::value).sorted()
            val expected=(value(ends[0])+value(ends[1]))*.5
            return central.last()-central.first()<=32 && abs(central[radius]-expected)<=32
        }
        // One scan, two independent support counts. No diagonal matches.
        for(y in 1 until h-1){
            val l=wall(y,leftX,1)?:continue
            val r=wall(y,rightX,-1)?:continue
            val row=Row(y,l,r)
            if(row.free>=ppm && row.gap>row.free)append(complete,row,true)
            if(row.gap>ppm && paperAtCenter(y))append(inner,row,false)
        }
        fun choose(bands:List<List<Row>>,strict:Boolean):Measurement? =
            bands.filter{it.size>=minRows}.mapNotNull { band->
                val ordered=band.sortedBy{it.gap}
                val lo=ordered[(ordered.size-1)/5].gap
                val close=ordered.filter{abs(it.gap-lo)<=tolerance}
                if(close.size<minRows)return@mapNotNull null
                val pick=close[close.size/2]
                if(strict)return@mapNotNull Measurement(pick,close.size,ppm)
                // Keep a single supported wall for DBL even if the opposite
                // side has reflections. Same picked row, no second measurement.
                val index=band.indexOf(pick)
                fun supported(select:(Row)->Wall):Wall {
                    val chosen=select(pick)
                    val unknown=Wall(chosen.opening,Float.NaN)
                    if(!chosen.nasal.isFinite())return unknown
                    var count=1
                    for(step in listOf(-1,1)){
                        var i=index+step
                        while(i in band.indices){
                            val row=band[i]
                            val wall=select(row)
                            if(!wall.nasal.isFinite() || abs(row.gap-lo)>tolerance ||
                                abs(wall.nasal-select(band[i-step]).nasal)>tolerance)break
                            count++
                            i+=step
                        }
                    }
                    return if(count>=minRows)chosen else unknown
                }
                val pair=Row(pick.y,supported{it.left},supported{it.right})
                // Only the original strict band can anchor Face.
                Measurement(pair,close.size,ppm,wallsVerified=false)
            }.minByOrNull{it.openingMm}
        return choose(complete,true) ?: choose(inner,false)
    }
}
