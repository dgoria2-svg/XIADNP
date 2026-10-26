package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Comparacion dirigida por Precal: 800 puntos radiales son la autoridad.
 * Solamente se consulta RGB dentro de una vecindad fisica de cada punto
 * proyectado. Ningun pixel RGB externo a esa banda participa del score.
 * No transforma, interpola ni deforma el FIL.
 */
object PrecalLocalBand3250 {
    const val RAYS3250 = 800
    const val MIN_SUPPORT3250 = .60f
    const val HALF_WIDTH_MM3250 = .30f

    data class Score3250(
        val supported3250:Int,
        val evaluable3250:Int,
        val missing3250:Int,
        val coverage3250:Float,
        val p80Px3250:Float,
        val bandRadiusPx3250:Float
    ) {
        val passed3250:Boolean get() = evaluable3250 > 0 &&
            coverage3250 >= MIN_SUPPORT3250
    }

    fun measure3250(
        rgb3250:ByteArray,
        veto3250:ByteArray?,
        width3250:Int,
        height3250:Int,
        precal3250:List<Point3250?>,
        pose3250:PrecalBinaryRadialPose3250.Pose3250,
        pupil3250:Point3250,
        pxPerMm3250:Float
    ):Score3250 {
        require(width3250>0 && height3250>0 && rgb3250.size==width3250*height3250)
        require(precal3250.size==RAYS3250)
        require(veto3250==null || veto3250.size==rgb3250.size)
        require(pxPerMm3250.isFinite() && pxPerMm3250>0f)
        val radius3250=pxPerMm3250*HALF_WIDTH_MM3250
        val ceilRadius3250=ceil(radius3250).toInt()
        val distances3250=ArrayList<Float>(RAYS3250)
        var supported3250=0
        var evaluable3250=0
        for(p3250 in precal3250) {
            if(p3250==null) continue
            val q3250=PrecalBinaryRadialPose3250.projectPoint3250(
                p3250,pose3250,pupil3250)
            if(q3250.x3250<0f || q3250.x3250>=width3250 ||
                q3250.y3250<0f || q3250.y3250>=height3250) continue
            evaluable3250++
            val cx3250=q3250.x3250.roundToInt()
            val cy3250=q3250.y3250.roundToInt()
            var minDistance3250=Float.POSITIVE_INFINITY
            for(dy3250 in -ceilRadius3250..ceilRadius3250) {
                val y3250=cy3250+dy3250
                if(y3250 !in 0 until height3250) continue
                for(dx3250 in -ceilRadius3250..ceilRadius3250) {
                    val x3250=cx3250+dx3250
                    if(x3250 !in 0 until width3250) continue
                    val dist3250=hypot(x3250-q3250.x3250,y3250-q3250.y3250)
                    if(dist3250>radius3250) continue
                    val k3250=y3250*width3250+x3250
                    if(veto3250!=null && veto3250[k3250].toInt()!=0)continue
                    if(rgb3250[k3250].toInt()==0)continue
                    if(dist3250<minDistance3250)minDistance3250=dist3250
                }
            }
            if(minDistance3250.isFinite()) {
                supported3250++
                distances3250.add(minDistance3250)
            }
        }
        distances3250.sort()
        // P80 se reporta entre puntos confirmados. Coverage incluye todos
        // los puntos Precal evaluables y exige 60% sin rellenar ausencias.
        val index3250=if(distances3250.isEmpty())-1 else
            ceil(distances3250.size*.8).toInt().coerceIn(1,distances3250.size)-1
        return Score3250(
            supported3250,evaluable3250,RAYS3250-evaluable3250,
            if(evaluable3250>0)supported3250.toFloat()/evaluable3250 else 0f,
            if(index3250>=0)distances3250[index3250] else Float.NaN,
            radius3250
        )
    }
}
