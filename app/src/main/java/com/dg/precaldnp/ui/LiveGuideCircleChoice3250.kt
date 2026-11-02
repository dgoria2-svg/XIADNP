package com.dg.precaldnp.ui

import kotlin.math.*

/** Advisory preview only. A guide is a search prior, never a fabricated detection. */
internal object LiveGuideCircleChoice3250 {
    const val MIN_RADIUS_RATIO3250=.60f
    const val MAX_RADIUS_RATIO3250=1.50f
    private const val MAX_CENTER_RADII3250=1.50f
    data class Circle3250(val x3250:Float,val y3250:Float,val radius3250:Float)
    fun select3250(candidates:List<Circle3250>,target:Circle3250,width:Int,height:Int):Circle3250? {
        require(width>0&&height>0&&listOf(target.x3250,target.y3250,target.radius3250)
            .all {it.isFinite()}&&target.radius3250>0f) {"LIVE_GUIDE_INVALID_SEARCH_PRIOR"}
        fun centerDistance(c:Circle3250)=hypot(c.x3250-target.x3250,c.y3250-target.y3250)/target.radius3250
        return candidates.filter {c->
            listOf(c.x3250,c.y3250,c.radius3250).all {it.isFinite()}&&
                c.radius3250/target.radius3250 in MIN_RADIUS_RATIO3250..MAX_RADIUS_RATIO3250&&
                centerDistance(c)<=MAX_CENTER_RADII3250&&
                c.x3250-c.radius3250>=0&&c.y3250-c.radius3250>=0&&
                c.x3250+c.radius3250<width&&c.y3250+c.radius3250<height
        }.minByOrNull {c->centerDistance(c)+abs(ln(c.radius3250/target.radius3250))}
    }
}
