package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Evidencia radial LOCAL guiada por Precal. Los 800 indices de Precal son
 * la autoridad de cobertura. RGB solo se consulta dentro de la banda fija.
 *
 * PROXIMIDAD: puntos con un hit local, aunque sean aislados.
 * COBERTURA: radiales de Precal confirmados en secuencias contiguas y con
 * geometria consistente; huecos, vetos o puntos fuera de imagen NO suman.
 * P80: percentil 80 del error espacial de los puntos confirmados continuos,
 * expresado en pixels, y NO un porcentaje de cobertura.
 *
 * Solo prueba poses; nunca transforma el FIL ni agrega RGB al contorno.
 */
object PrecalLocalBand3250 {
    const val RAYS3250=800
    const val MIN_COVERAGE3250=.60f
    const val HALF_WIDTH_MM3250=.30f
    const val MIN_RUN3250=12

    data class Score3250(
        val nearby3250:Int,
        val continuous3250:Int,
        val total3250:Int,
        val validProjected3250:Int,
        val runs3250:Int,
        val bottomRuns3250:Int,
        val proximity3250:Float,
        val coverage3250:Float,
        val bottomCoverage3250:Float,
        val p80ErrorPx3250:Float,
        val halfBandPx3250:Float
    ) {
        // El 60% se aplica al recorrido radial completo de Precal, no a RGB.
        val passed3250:Boolean get() =
            total3250==RAYS3250 && coverage3250>=MIN_COVERAGE3250 &&
                runs3250>0 && bottomRuns3250>0
    }

    fun measure3250(
        rgb3250:ByteArray, veto3250:ByteArray?, width3250:Int,height3250:Int,
        precal3250:List<Point3250?>,
        pose3250:PrecalBinaryRadialPose3250.Pose3250,
        pupil3250:Point3250, pxPerMm3250:Float
    ):Score3250 {
        require(width3250>0 && height3250>0 && rgb3250.size==width3250*height3250)
        require(precal3250.size==RAYS3250)
        require(veto3250==null || veto3250.size==rgb3250.size)
        require(pxPerMm3250.isFinite() && pxPerMm3250>0f)
        val halfBand3250=HALF_WIDTH_MM3250*pxPerMm3250
        val extent3250=ceil(halfBand3250).toInt()
        val near3250=BooleanArray(RAYS3250)
        val expected3250=arrayOfNulls<Point3250>(RAYS3250)
        val nearest3250=arrayOfNulls<Point3250>(RAYS3250)
        val error3250=FloatArray(RAYS3250){Float.NaN}
        var projected3250=0
        var proximityCount3250=0
        fun bottom3250(i3250:Int):Boolean {
            val theta3250=i3250*2.0*Math.PI/RAYS3250
            return kotlin.math.sin(theta3250)>.20
        }
        for(i3250 in 0 until RAYS3250) {
            val p3250=precal3250[i3250] ?: continue
            val q3250=PrecalBinaryRadialPose3250.projectPoint3250(
                p3250,pose3250,pupil3250)
            if(q3250.x3250<0f || q3250.y3250<0f ||
                q3250.x3250>=width3250 || q3250.y3250>=height3250)continue
            expected3250[i3250]=q3250
            projected3250++
            val cx3250=q3250.x3250.roundToInt()
            val cy3250=q3250.y3250.roundToInt()
            var minDist3250=Float.POSITIVE_INFINITY
            var candidate3250:Point3250?=null
            for(dy3250 in -extent3250..extent3250) {
                val y3250=cy3250+dy3250
                if(y3250 !in 0 until height3250)continue
                for(dx3250 in -extent3250..extent3250) {
                    val x3250=cx3250+dx3250
                    if(x3250 !in 0 until width3250)continue
                    val distance3250=hypot(x3250-q3250.x3250,y3250-q3250.y3250)
                    if(distance3250>halfBand3250)continue
                    val k3250=y3250*width3250+x3250
                    if(veto3250?.get(k3250)?.toInt()!=0 &&
                        veto3250!=null)continue
                    if(rgb3250[k3250].toInt()==0)continue
                    if(distance3250<minDist3250){
                        minDist3250=distance3250
                        candidate3250=Point3250(x3250.toFloat(),y3250.toFloat())
                    }
                }
            }
            if(candidate3250!=null) {
                near3250[i3250]=true
                nearest3250[i3250]=candidate3250
                error3250[i3250]=minDist3250
                proximityCount3250++
            }
        }
        // Band-only hits must form consistent neighboring trajectories.
        // A shared stray RGB segment cannot validate scattered angles.
        val adjacent3250=BooleanArray(RAYS3250)
        for(i3250 in 0 until RAYS3250) {
            val j3250=(i3250+1)%RAYS3250
            val qi3250=expected3250[i3250] ?: continue
            val qj3250=expected3250[j3250] ?: continue
            val ri3250=nearest3250[i3250] ?: continue
            val rj3250=nearest3250[j3250] ?: continue
            val expectedStep3250=hypot(qi3250.x3250-qj3250.x3250,
                qi3250.y3250-qj3250.y3250)
            val observedStep3250=hypot(ri3250.x3250-rj3250.x3250,
                ri3250.y3250-rj3250.y3250)
            adjacent3250[i3250]=abs(observedStep3250-expectedStep3250)<=
                kotlin.math.max(1.0f,halfBand3250)
        }
        val accepted3250=BooleanArray(RAYS3250)
        var runs3250=0
        var bottomRuns3250=0
        // A gap may be created by missing RGB OR a discontinuous trajectory.
        val firstBreak3250=(0 until RAYS3250).firstOrNull{
            !near3250[it] || !adjacent3250[it]
        }
        val start3250=if(firstBreak3250==null)0 else (firstBreak3250+1)%RAYS3250
        var run3250=ArrayList<Int>()
        fun flush3250() {
            if(run3250.size>=MIN_RUN3250){
                runs3250++
                if(run3250.any(::bottom3250))bottomRuns3250++
                run3250.forEach{accepted3250[it]=true}
            }
            run3250=ArrayList()
        }
        for(step3250 in 0 until RAYS3250){
            val i3250=(start3250+step3250)%RAYS3250
            if(!near3250[i3250]){flush3250();continue}
            if(run3250.isNotEmpty()){
                val previous3250=run3250.last()
                if(!adjacent3250[previous3250])flush3250()
            }
            run3250.add(i3250)
        }
        flush3250()
        var continuousCount3250=0
        var continuousBottom3250=0
        var expectedBottom3250=0
        val distances3250=ArrayList<Float>()
        for(i3250 in 0 until RAYS3250){
            if(bottom3250(i3250))expectedBottom3250++
            if(accepted3250[i3250]){
                continuousCount3250++
                if(bottom3250(i3250))continuousBottom3250++
                distances3250.add(error3250[i3250])
            }
        }
        distances3250.sort()
        val p80Index3250=if(distances3250.isEmpty())-1 else
            (ceil(distances3250.size*.8).toInt()-1).coerceAtLeast(0)
        return Score3250(
            proximityCount3250,continuousCount3250,RAYS3250,
            projected3250,runs3250,bottomRuns3250,
            proximityCount3250.toFloat()/RAYS3250,
            continuousCount3250.toFloat()/RAYS3250,
            if(expectedBottom3250>0)
                continuousBottom3250.toFloat()/expectedBottom3250 else 0f,
            if(p80Index3250>=0)distances3250[p80Index3250] else Float.NaN,
            halfBand3250
        )
    }
}
