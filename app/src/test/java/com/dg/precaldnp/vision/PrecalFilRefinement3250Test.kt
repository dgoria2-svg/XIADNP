package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import com.dg.precaldnp.model.PrecalFrontalPrior3250.Fit3250
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class PrecalFilRefinement3250Test {
    @Test fun refinesSubpixelCenterAndAxisAtFixedScale() {
        val vertices=listOf(Point3250(-45f,-30f),Point3250(40f,-25f),Point3250(47f,25f),Point3250(-40f,30f))
        val template=List(200){i ->
            val a=vertices[i/50];val b=vertices[(i/50+1)%4];val t=(i%50)/50f
            Point3250(a.x3250+(b.x3250-a.x3250)*t,a.y3250+(b.y3250-a.y3250)*t)
        }
        val angle=(3.25*PI/180).toFloat();val co=cos(angle);val si=sin(angle)
        val target=vertices.map{Point3250(102f+co*it.x3250-si*it.y3250,78f+si*it.x3250+co*it.y3250)}
        fun distance(x:Float,y:Float,a:Point3250,b:Point3250):Float {
            val dx=b.x3250-a.x3250;val dy=b.y3250-a.y3250
            val t=(((x-a.x3250)*dx+(y-a.y3250)*dy)/(dx*dx+dy*dy)).coerceIn(0f,1f)
            return hypot(x-a.x3250-t*dx,y-a.y3250-t*dy)
        }
        val field=FloatArray(200*160){i->target.indices.minOf{j->distance((i%200).toFloat(),(i/200).toFloat(),target[j],target[(j+1)%4])}}
        val fit=PrecalFrontMatch3250.refine3250(field,200,160,template,
            Fit3250(Point3250(100f,80f),0f,false,1f),4f)
        assertEquals(102f,fit.center3250.x3250,.51f)
        assertEquals(78f,fit.center3250.y3250,.51f)
        assertEquals(3.25f,fit.angleRad3250*180f/PI.toFloat(),.51f)
        assertFalse(fit.mirrored3250)
        assertTrue(fit.support3250>.95f)
    }
}
