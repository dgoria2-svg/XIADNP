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
