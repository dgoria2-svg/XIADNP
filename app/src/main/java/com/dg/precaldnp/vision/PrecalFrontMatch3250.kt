package com.dg.precaldnp.vision
import com.dg.precaldnp.model.PrecalFrontalPrior3250
import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import kotlin.math.*
object PrecalFrontMatch3250 {
    /** Fixed physical scale; refine only the photographed placement, preserving the chosen mirror. */
    fun refine3250(distance:FloatArray,w:Int,h:Int,template:List<Point3250>,seed:PrecalFrontalPrior3250.Fit3250,
        ppm:Float):PrecalFrontalPrior3250.Fit3250 {
        require(distance.size==w*h&&ppm.isFinite()&&ppm>0)
        val samples=(0 until minOf(192,template.size)).map{template[it*template.size/minOf(192,template.size)]}
        fun cost(f:PrecalFrontalPrior3250.Fit3250):Double {
            val co=cos(f.angleRad3250);val si=sin(f.angleRad3250)
            return samples.sumOf { p ->
                val x=p.x3250*(if(f.mirrored3250)-1 else 1)
                val xx=f.center3250.x3250+co*x-si*p.y3250;val yy=f.center3250.y3250+si*x+co*p.y3250
                val ix=floor(xx).toInt();val iy=floor(yy).toInt()
                if(ix !in 0 until w-1||iy !in 0 until h-1) (4*ppm).toDouble() else {
                    val fx=xx-ix;val fy=yy-iy
                    ((1-fy)*((1-fx)*distance[iy*w+ix]+fx*distance[iy*w+ix+1])+
                        fy*((1-fx)*distance[(iy+1)*w+ix]+fx*distance[(iy+1)*w+ix+1])).coerceAtMost(4*ppm).toDouble()
                }
            }
        }
        var best=seed;var score=cost(seed)
        for(stage in 0..1) {
            val base=best;val step=if(stage==0).5f*ppm else .125f*ppm
            val angleStep=if(stage==0)1f else .25f
            val angleRange=if(stage==0)-6..6 else -4..4
            for(a in angleRange)for(y in -3..3)for(x in -3..3) {
                val f=base.copy(center3250=Point3250(base.center3250.x3250+x*step,base.center3250.y3250+y*step),
                    angleRad3250=base.angleRad3250+(a*angleStep*PI/180).toFloat())
                val c=cost(f);if(c<score){best=f;score=c}
            }
        }
        val co=cos(best.angleRad3250);val si=sin(best.angleRad3250)
        val support=samples.count { p ->
            val x=p.x3250*(if(best.mirrored3250)-1 else 1)
            val xx=(best.center3250.x3250+co*x-si*p.y3250).roundToInt()
            val yy=(best.center3250.y3250+si*x+co*p.y3250).roundToInt()
            xx in 0 until w&&yy in 0 until h&&distance[yy*w+xx]<=max(1.5f,.3f*ppm)
        }.toFloat()/samples.size
        return best.copy(support3250=support)
    }
    fun match3250(distance3250: FloatArray,w3250: Int,h3250: Int,template3250: List<Point3250>,
        xs3250: IntRange,ys3250: IntRange,step3250: Int=2,
        angles3250: List<Float> = listOf(-12f,-6f,0f,6f,12f)): PrecalFrontalPrior3250.Fit3250? {
        require(w3250>0 && h3250>0 && distance3250.size==w3250*h3250 && step3250>0)
        if (template3250.size<2 || template3250.any { !it.x3250.isFinite() || !it.y3250.isFinite() }) return null
        var best3250: PrecalFrontalPrior3250.Fit3250?=null
        var score3250=Double.POSITIVE_INFINITY
        for (mirror3250 in listOf(false,true)) for (degrees3250 in angles3250) {
            val a3250=Math.toRadians(degrees3250.toDouble()).toFloat()
            val co3250=cos(a3250);val si3250=sin(a3250)
            val rotated3250=template3250.map {
                val x3250=it.x3250*(if(mirror3250)-1f else 1f)
                Point3250(x3250*co3250-it.y3250*si3250,x3250*si3250+it.y3250*co3250)
            }
            for (cy3250 in ys3250 step step3250) for (cx3250 in xs3250 step step3250) {
                var cost3250=0.0;var supported3250=0
                for (p3250 in rotated3250) {
                    val x3250=(cx3250+p3250.x3250).roundToInt();val y3250=(cy3250+p3250.y3250).roundToInt()
                    val d3250=if(x3250 in 0 until w3250 && y3250 in 0 until h3250)
                        distance3250[y3250*w3250+x3250] else 100f
                    if(d3250<=1.5f)supported3250++
                    cost3250+=d3250.coerceIn(0f,4f)
                }
                val fraction3250=supported3250.toFloat()/template3250.size
                if(fraction3250>=0.35f && cost3250<score3250) {
                    score3250=cost3250
                    best3250=PrecalFrontalPrior3250.Fit3250(Point3250(cx3250.toFloat(),cy3250.toFloat()),
                        a3250,mirror3250,fraction3250)
                }
            }
        }
        return best3250
    }
}

