package com.dg.precaldnp.ui

import kotlin.math.*

/** One registered, depth-qualified contact per independent arc interval.
 * Only RGB-supported observations from the same eye and the same trial enter.
 * There is no bridge-to-temple interpolation or target angle. */
internal object FilSweepGeometry3250 {
    const val LINK_MM = 3.0
    const val MAX_OFFSET_MM = 1.5
    const val SPACING_MM = 0.75
    const val MIN_CONTACTS = 1
    const val FULL_SUPPORT = 3

    const val MAX_PAIR_DELTA_MM = 3.0
    const val MIN_SPAN_MM = 15.0

    /** Frame 00 is already rectified to the paper, with the same XY handedness
     * as the 3D hits. Determine roll from the registered FILs alone, before
     * inspecting any temporal points. Re-box in the rotated axes until both
     * BOX centers have the same Y, including for asymmetric free shapes. */
    fun boxRoll(contours: List<List<FloatArray>>): Double {
        if (contours.size != 2 || contours.any { it.size < 16 }) return Double.NaN
        var angle = 0.0
        repeat(12) {
            val c = cos(angle)
            val s = sin(angle)
            fun center(poly: List<FloatArray>): Pair<Double,Double>? {
                var x0 = Double.POSITIVE_INFINITY
                var x1 = Double.NEGATIVE_INFINITY
                var y0 = Double.POSITIVE_INFINITY
                var y1 = Double.NEGATIVE_INFINITY
                for (p in poly) {
                    if (p.size != 2 || !p[0].isFinite() || !p[1].isFinite()) return null
                    val x = c*p[0]+s*p[1]
                    val y = c*p[1]-s*p[0]
                    x0=min(x0,x); x1=max(x1,x)
                    y0=min(y0,y); y1=max(y1,y)
                }
                if (x1<=x0 || y1<=y0) return null
                return (x0+x1)*0.5 to (y0+y1)*0.5
            }
            val l = center(contours[0]) ?: return Double.NaN
            val r = center(contours[1]) ?: return Double.NaN
            val dx = r.first-l.first
            if (dx<=0.0) return Double.NaN
            val step = atan2(r.second-l.second, dx)
            angle += step
            if (abs(step)<1e-7) return angle
        }
        return Double.NaN
    }

    data class Offset(val x:Double, val y:Double, val z:Double) {
        val angleDeg:Double get() = if (abs(x)>=MIN_SPAN_MM && z.isFinite())
            Math.toDegrees(atan2(abs(z),abs(x))) else Double.NaN
    }
    fun inFrame(roll:Double, dx:Double, dy:Double, dz:Double) =
        Offset(cos(roll)*dx+sin(roll)*dy, cos(roll)*dy-sin(roll)*dx, dz)

    data class PairGeometry(val left:Offset, val right:Offset) {
        val deltaX = abs(abs(left.x)-abs(right.x))
        val deltaY = abs(left.y-right.y)
        val ordered = left.x <= -MIN_SPAN_MM && right.x >= MIN_SPAN_MM &&
            deltaX.isFinite() && deltaY.isFinite()
        val comparable = ordered && deltaX<=MAX_PAIR_DELTA_MM && deltaY<=MAX_PAIR_DELTA_MM
    }

    // Prefer existing full support, then a pair, then a single observed anchor.
    // Do not join separate components, invent contacts or use the resulting angle.
    fun tier(count:Int)=count.coerceIn(0,FULL_SUPPORT)
    const val SLOPE = 0.75
    const val NOISE_MM = 0.5

    data class Contact(val id:Int, val x:Double, val y:Double, val z:Double,
        val arc:Double, val offset:Double)
    data class Selection(val components:List<List<Contact>>, val supported:List<List<Contact>>) {
        val winner get()=supported.singleOrNull().orEmpty()
    }

    fun select(input:List<Contact>, perimeter:Double):Selection {
        val none=Selection(emptyList(),emptyList())
        if(!perimeter.isFinite() || perimeter<=0.0 || input.map{it.id}.distinct().size!=input.size)return none
        val points=input.filter { p->
            p.x.isFinite() && p.y.isFinite() && p.z.isFinite() && p.z<0 &&
                p.arc in 0.0..perimeter && abs(p.offset)<=MAX_OFFSET_MM
        }.sortedWith(compareBy({it.arc},{it.id}))
        fun linked(a:Contact,b:Contact):Boolean {
            val d=hypot(a.x-b.x,a.y-b.y)
            val gap=abs(a.arc-b.arc)
            return min(gap,perimeter-gap)<=LINK_MM && d<=LINK_MM &&
                abs(a.z-b.z)<=SLOPE*d+NOISE_MM
        }
        fun components(source:List<Contact>):List<List<Contact>> {
            val unseen=source.toMutableSet()
            val groups=mutableListOf<List<Contact>>()
            while(unseen.isNotEmpty()) {
                val g=mutableListOf(unseen.first())
                unseen.remove(g.first())
                var i=0
                while(i<g.size) {
                    val p=g[i++]
                    val iter=unseen.iterator()
                    while(iter.hasNext()) {
                        val q=iter.next()
                        if(linked(p,q)) { g.add(q); iter.remove() }
                    }
                }
                groups.add(g.sortedBy{it.arc})
            }
            return groups
        }
        // Maximize independent contacts on a closed perimeter. Repeated samples at
        // the same location must not move the median or connect separate surfaces.
        fun independent(g:List<Contact>):List<Contact> {
            var best=emptyList<Contact>()
            for(i in g.indices) {
                val keep=mutableListOf(g[i])
                var last=g[i].arc
                for(step in 1 until g.size) {
                    val j=(i+step)%g.size
                    val arc=g[j].arc+if(j<i)perimeter else 0.0
                    if(arc-last>=SPACING_MM && g[i].arc+perimeter-arc>=SPACING_MM) {
                        keep.add(g[j]); last=arc
                    }
                }
                if(keep.size>best.size || (keep.size==best.size &&
                    keep.sumOf{abs(it.offset)}<best.sumOf{abs(it.offset)}))best=keep
            }
            return best
        }
        val groups=components(points).flatMap{components(independent(it))}
        fun median(data:List<Double>)=data.sorted().let{(it[(it.size-1)/2]+it[it.size/2])/2}
        val enough=groups.filter{g->
            if(g.size<MIN_CONTACTS)return@filter false
            val z=median(g.map{it.z})
            median(g.map{abs(it.z-z)})<=1.5
        }
        val bestTier=enough.maxOfOrNull{tier(it.size)} ?: 0
        // A tie between surfaces at the best tier remains ambiguous.
        return Selection(groups,enough.filter{tier(it.size)==bestTier})
    }
}
