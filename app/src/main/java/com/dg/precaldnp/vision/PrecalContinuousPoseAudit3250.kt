package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import kotlin.math.*

/**
 * Auditoria de UNA pose frontal desde la proyeccion anclada en pupilas.
 * Compara recorridos radiales ordenados del contorno Precal contra componentes
 * CONTINUOS del binario DNP observado. No usa la banda guiada ni genera evidencia.
 * Conserva pose, escala Z y V9/V10 activos: el candidato es solo diagnostico.
 */
object PrecalContinuousPoseAudit3250 {
    data class Evidence3250(
        val binary3250:ByteArray,
        val originalPixels3250:Int,
        val keptPixels3250:Int,
        val components3250:Int,
        val componentsKept3250:Int,
        val excludedEyePixels3250:Int
    )
    data class Coverage3250(val od3250:Float,val oi3250:Float,val odRuns3250:Int,val oiRuns3250:Int,
                            val score3250:Float)
    data class Result3250(
        val before3250:Coverage3250,
        val after3250:Coverage3250,
        val pose3250:PrecalBilateralRigidFit3250.Pose3250,
        val evidence3250:Evidence3250,
        val evaluated3250:Int,
        val accepted3250:Boolean
    )

    /** Sin bbox minima: no elimina segmentos nasales reales por ser estrechos. */
    fun observedComponents3250(
        input3250:ByteArray,w3250:Int,h3250:Int,
        od3250:Point3250,oi3250:Point3250,ppm3250:Float
    ):Evidence3250 {
        require(w3250>0&&h3250>0&&input3250.size==w3250*h3250)
        val n3250=input3250.size
        val observed3250=ByteArray(n3250)
        var exclusions3250=0
        val rx3250=8f*ppm3250
        val ry3250=5f*ppm3250
        for(i3250 in 0 until n3250) {
            if(input3250[i3250].toInt()==0)continue
            val x3250=i3250%w3250;val y3250=i3250/w3250
            fun isEye3250(p3250:Point3250):Boolean {
                val dx3250=(x3250-p3250.x3250)/rx3250
                val dy3250=(y3250-p3250.y3250)/ry3250
                return dx3250*dx3250+dy3250*dy3250<=1f
            }
            if(isEye3250(od3250)||isEye3250(oi3250))exclusions3250++
            else observed3250[i3250]=1
        }
        val ids3250=IntArray(n3250){-1}
        val queue3250=IntArray(n3250)
        val kept3250=ByteArray(n3250)
        var component3250=0;var keptComponents3250=0
        for(start3250 in 0 until n3250) {
            if(observed3250[start3250].toInt()==0||ids3250[start3250]>=0)continue
            var head3250=0;var tail3250=1
            queue3250[0]=start3250
            ids3250[start3250]=component3250
            while(head3250<tail3250) {
                val i3250=queue3250[head3250++]
                val x3250=i3250%w3250;val y3250=i3250/w3250
                for(dy3250 in -1..1)for(dx3250 in -1..1) {
                    if(dx3250==0&&dy3250==0)continue
                    val xx3250=x3250+dx3250;val yy3250=y3250+dy3250
                    if(xx3250 !in 0 until w3250||yy3250 !in 0 until h3250)continue
                    val j3250=yy3250*w3250+xx3250
                    if(observed3250[j3250].toInt()!=0&&ids3250[j3250]<0) {
                        ids3250[j3250]=component3250;queue3250[tail3250++]=j3250
                    }
                }
            }
            // Solo descarta ISLAS diminutas. La afeitadora de ramales es otra auditoria.
            if(tail3250>=14) {
                keptComponents3250++
                for(j3250 in 0 until tail3250)kept3250[queue3250[j3250]]=1
            }
            component3250++
        }
        return Evidence3250(kept3250,input3250.count{it.toInt()!=0},
            kept3250.count{it.toInt()!=0},component3250,keptComponents3250,exclusions3250)
    }

    /** No puntua first-hits individuales: acumula secuencias de contorno contiguas. */
    private fun coverage3250(
        poly3250:List<Point3250>,pose3250:PrecalBilateralRigidFit3250.Pose3250,
        mask3250:ByteArray,w3250:Int,h3250:Int
    ):Pair<Float,Int> {
        if(poly3250.size<10)return 0f to 0
        val a3250=Math.toRadians(pose3250.rotationDeg3250.toDouble())
        val cos3250=cos(a3250).toFloat();val sin3250=sin(a3250).toFloat()
        val center3250=pose3250.center3250
        val sampled3250=(poly3250.size+1)/2
        var run3250=0;var covered3250=0;var runs3250=0
        fun flush3250() {
            if(run3250>=6){covered3250+=run3250;runs3250++}
            run3250=0
        }
        for(k3250 in poly3250.indices step 2) {
            val p3250=poly3250[k3250]
            val dx3250=p3250.x3250-center3250.x3250
            val dy3250=p3250.y3250-center3250.y3250
            val x3250=(center3250.x3250+dx3250*cos3250-dy3250*sin3250+pose3250.txPx3250).roundToInt()
            val y3250=(center3250.y3250+dx3250*sin3250+dy3250*cos3250+pose3250.tyPx3250).roundToInt()
            var hit3250=false
            for(dySearch3250 in -2..2)for(dxSearch3250 in -2..2) {
                if(hit3250||dxSearch3250*dxSearch3250+dySearch3250*dySearch3250>5)continue
                val xx3250=x3250+dxSearch3250;val yy3250=y3250+dySearch3250
                if(xx3250 in 0 until w3250&&yy3250 in 0 until h3250&&
                    mask3250[yy3250*w3250+xx3250].toInt()!=0)hit3250=true
            }
            if(hit3250)run3250++ else flush3250()
        }
        flush3250()
        return covered3250.toFloat()/sampled3250 to runs3250
    }
    fun audit3250(
        input3250:ByteArray,w3250:Int,h3250:Int,
        pupilOd3250:Point3250,pupilOi3250:Point3250,
        sourceOd3250:List<Point3250>,sourceOi3250:List<Point3250>,
        center3250:Point3250,activePose3250:PrecalBilateralRigidFit3250.Pose3250,
        ppm3250:Float
    ):Result3250 {
        val evidence3250=observedComponents3250(input3250,w3250,h3250,
            pupilOd3250,pupilOi3250,ppm3250)
        fun measure3250(p3250:PrecalBilateralRigidFit3250.Pose3250):Coverage3250 {
            val od3250=coverage3250(sourceOd3250,p3250,evidence3250.binary3250,w3250,h3250)
            val oi3250=coverage3250(sourceOi3250,p3250,evidence3250.binary3250,w3250,h3250)
            val balanced3250=min(od3250.first,oi3250.first)
            val score3250=balanced3250*0.7f+(od3250.first+oi3250.first)*0.15f
            return Coverage3250(od3250.first,oi3250.first,od3250.second,oi3250.second,score3250)
        }
        val before3250=measure3250(activePose3250)
        var best3250=activePose3250
        var bestScore3250=before3250
        var evaluated3250=1
        // Busqueda LOCAL alrededor del registro que parte de las pupilas.
        // En ningun caso sobrepasa los +/-5 grados residuales globales.
        for(aStep3250 in -6..6)for(xStep3250 in -3..3)for(yStep3250 in -3..3) {
            val angle3250=activePose3250.rotationDeg3250+aStep3250*0.25f
            if(abs(angle3250)>5f)continue
            val pose3250=PrecalBilateralRigidFit3250.Pose3250(
                center3250,activePose3250.txPx3250+xStep3250*2f,
                activePose3250.tyPx3250+yStep3250*2f,angle3250)
            val score3250=measure3250(pose3250);evaluated3250++
            // Empate: mantener la pose existente (nunca cambiar por una diferencia marginal).
            if(score3250.score3250>bestScore3250.score3250+0.004f) {
                best3250=pose3250;bestScore3250=score3250
            }
        }
        val accepted3250=bestScore3250.od3250>=0.10f&&bestScore3250.oi3250>=0.10f&&
            bestScore3250.odRuns3250>=2&&bestScore3250.oiRuns3250>=2&&
            bestScore3250.score3250>before3250.score3250+0.01f
        return Result3250(before3250,bestScore3250,best3250,
            evidence3250,evaluated3250,accepted3250)
    }
}
