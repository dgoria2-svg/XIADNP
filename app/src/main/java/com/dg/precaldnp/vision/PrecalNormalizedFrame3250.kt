package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Fit3250
import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import kotlin.math.*

/** One reversible change of coordinates for the complete observed front. No eye deformation. */
class PrecalNormalizedFrame3250 private constructor(
    val sourceWidth3250:Int, val sourceHeight3250:Int,
    val width3250:Int, val height3250:Int, val rollRad3250:Float,
    private val minX3250:Float, private val minY3250:Float
) {
    private val co=cos(rollRad3250); private val si=sin(rollRad3250)
    fun map3250(p:Point3250)=Point3250(co*p.x3250+si*p.y3250-minX3250,
        -si*p.x3250+co*p.y3250-minY3250)
    fun inverse3250(p:Point3250):Point3250 {
        val x=p.x3250+minX3250;val y=p.y3250+minY3250
        return Point3250(co*x-si*y,si*x+co*y)
    }
    fun fit3250(f:Fit3250)=f.copy(center3250=map3250(f.center3250),angleRad3250=f.angleRad3250-rollRad3250)
    /** Inverse nearest-neighbour sampling; never interpolate or close holes. */
    fun binary3250(source:ByteArray):ByteArray {
        require(source.size==sourceWidth3250*sourceHeight3250)
        val out=ByteArray(width3250*height3250)
        for(y in 0 until height3250) {
            val dy=y+minY3250
            for(x in 0 until width3250) {
                val dx=x+minX3250
                val sx=(co*dx-si*dy).roundToInt();val sy=(si*dx+co*dy).roundToInt()
                if(sx in 0 until sourceWidth3250&&sy in 0 until sourceHeight3250)
                    out[y*width3250+x]=source[sy*sourceWidth3250+sx]
            }
        }
        return out
    }
    companion object {
        fun build3250(w:Int,h:Int,left:Fit3250,right:Fit3250):PrecalNormalizedFrame3250 {
            require(w>1&&h>1&&listOf(left,right).all{it.angleRad3250.isFinite()&&it.support3250>=.35f})
            // Undirected 0–180 axes. Preserve each eye's residual angle in the common frame.
            val roll=.5f*atan2(sin(2*left.angleRad3250)+sin(2*right.angleRad3250),
                cos(2*left.angleRad3250)+cos(2*right.angleRad3250))
            val co=cos(roll);val si=sin(roll)
            val corners=listOf(Point3250(0f,0f),Point3250(w-1f,0f),Point3250(0f,h-1f),Point3250(w-1f,h-1f))
                .map{Point3250(co*it.x3250+si*it.y3250,-si*it.x3250+co*it.y3250)}
            val minX=floor(corners.minOf{it.x3250});val minY=floor(corners.minOf{it.y3250})
            return PrecalNormalizedFrame3250(w,h,(ceil(corners.maxOf{it.x3250})-minX+1).toInt(),
                (ceil(corners.maxOf{it.y3250})-minY+1).toInt(),roll,minX,minY)
        }
    }
}
