package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import com.dg.precaldnp.vision.PrecalGuidedEvidence3250
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Auditoria visual exclusivamente. No modifica evidencia, registro ni metricas.
 * Tres dibujos con la MISMA pupila real y los MISMOS angulos por ojo:
 * impactos RGB, impactos FIL proyectado, correspondencias sobre RGB.
 */
object PrecalRgbRadialFusionDebug3250 {
    data class Eye3250(
        val name3250: String,
        val pupilGlobal3250: PointF,
        val pupilReal3250: Boolean,
        val roiGlobal3250: Rect,
        val rgbEdgeU83250: ByteArray,
        val eyeVetoU83250: ByteArray?,
        val browVetoU83250: ByteArray?
    )
    private data class Impact3250(val x: Float, val y: Float)

    fun save3250(
        ctx3250: Context,
        frame3250: PrecalGuidedEvidence3250.Frame3250,
        eyes3250: List<Eye3250>
    ) {
        val w3250 = frame3250.width3250
        val h3250 = frame3250.height3250
        require(w3250 > 0 && h3250 > 0)
        val rgb3250 = ByteArray(w3250 * h3250)
        val veto3250 = ByteArray(w3250 * h3250)
        val browSoft3250 = ByteArray(w3250 * h3250)
        eyes3250.forEach { eye3250 ->
            val ew3250 = eye3250.roiGlobal3250.width()
            val eh3250 = eye3250.roiGlobal3250.height()
            require(eye3250.rgbEdgeU83250.size == ew3250 * eh3250)
            for (y3250 in 0 until eh3250) for (x3250 in 0 until ew3250) {
                val local3250 = y3250 * ew3250 + x3250
                val xx3250 = eye3250.roiGlobal3250.left + x3250 - frame3250.roiLeft3250
                val yy3250 = eye3250.roiGlobal3250.top + y3250 - frame3250.roiTop3250
                if (xx3250 !in 0 until w3250 || yy3250 !in 0 until h3250) continue
                val target3250 = yy3250 * w3250 + xx3250
                if (eye3250.rgbEdgeU83250[local3250].toInt() != 0) rgb3250[target3250] = 1
                // El RGB identificado ya contiene el tratamiento SOFT de ceja.
                // No volver a convertir browRaw en veto HARD en el radial.
                if ((eye3250.eyeVetoU83250?.getOrNull(local3250)?.toInt() ?: 0) != 0)
                    veto3250[target3250] = 1
                if ((eye3250.browVetoU83250?.getOrNull(local3250)?.toInt() ?: 0) != 0)
                    browSoft3250[target3250] = 1
            }
        }
        // Multihit diagnostico: recolectar capas separadas, sin declarar FIRST autoridad.
        // La congruencia se resuelve a traves de rayos vecinos y forma Precal.
        fun hits3250(mask3250:ByteArray, px3250:Float, py3250:Float,
            dx3250:Float,dy3250:Float,isRgb3250:Boolean,roi3250:Rect,
            prior3250:Impact3250?=null):List<Impact3250> {
            val found3250=ArrayList<Impact3250>(8)
            val max3250=hypot(w3250.toDouble(),h3250.toDouble()).roundToInt()
            var inEdge3250=false
            var lastX3250=Int.MIN_VALUE
            var lastY3250=Int.MIN_VALUE
            for(r3250 in 4..max3250) {
                val xx3250=(px3250+dx3250*r3250).roundToInt()
                val yy3250=(py3250+dy3250*r3250).roundToInt()
                if(xx3250 !in 0 until w3250 || yy3250 !in 0 until h3250 ||
                   xx3250+frame3250.roiLeft3250 !in roi3250.left until roi3250.right ||
                   yy3250+frame3250.roiTop3250 !in roi3250.top until roi3250.bottom)break
                if(xx3250==lastX3250 && yy3250==lastY3250)continue
                lastX3250=xx3250;lastY3250=yy3250
                val idx3250=yy3250*w3250+xx3250
                val present3250=mask3250[idx3250].toInt()!=0 &&
                    (!isRgb3250 || veto3250[idx3250].toInt()==0)
                if(present3250 && !inEdge3250) {
                    val candidate3250=Impact3250(xx3250.toFloat(),yy3250.toFloat())
                    if(found3250.isEmpty() ||
                        hypot((candidate3250.x-found3250.last().x).toDouble(),
                              (candidate3250.y-found3250.last().y).toDouble())>=3.0)
                        found3250.add(candidate3250)
                    // No detenerse en el cuarto impacto: la ceja puede estar antes del aro.
                }
                inEdge3250=present3250
            }
            // Todos los impactos RGB sobreviven la recoleccion.
            // Nada se rechaza por distancia al FIL inicial, incluso si la pose esta corrida.
            return found3250
        }
        fun radius3250(p3250:Impact3250,x3250:Float,y3250:Float):Float=
            hypot((p3250.x-x3250).toDouble(),(p3250.y-y3250).toDouble()).toFloat()
        // Escoger una pista coherente circular, no el impacto mas proximo.
        // El FIL neutral sirve como prior blando, NO impone un unico candidato.
        fun chooseTrack3250(
            candidates3250:List<List<Impact3250>>,
            neutral3250:List<Impact3250?>,
            px3250:Float,py3250:Float
        ):List<Impact3250?> {
            val n3250=candidates3250.size
            if(n3250==0)return emptyList()
            val dp3250=Array(n3250){DoubleArray(candidates3250[it].size+1){Double.POSITIVE_INFINITY}}
            val back3250=Array(n3250){IntArray(candidates3250[it].size+1){-1}}
            fun unary3250(i3250:Int,j3250:Int):Double {
                if(j3250==candidates3250[i3250].size)return 13.0
                val candidate3250=candidates3250[i3250][j3250]
                val browPenalty3250=if (browSoft3250[candidate3250.y.toInt()*w3250+candidate3250.x.toInt()].toInt()!=0) 7.0 else 0.0
                // El orden de impacto NO aporta autoridad: una ceja puede estar primero.
                // La pista se selecciona por continuidad ENTRE impactos RGB, antes de
                // enfrentarla con el FIL. Penalizacion ceja SOFT, no rechazo total.
                return 1.0+browPenalty3250
            }
            for(j3250 in dp3250[0].indices)dp3250[0][j3250]=unary3250(0,j3250)
            for(i3250 in 1 until n3250)for(j3250 in dp3250[i3250].indices) {
                val current3250=candidates3250[i3250].getOrNull(j3250)
                for(k3250 in dp3250[i3250-1].indices) {
                    val previous3250=candidates3250[i3250-1].getOrNull(k3250)
                    val smooth3250=when {
                        current3250==null && previous3250==null -> 2.0
                        current3250==null || previous3250==null -> 7.0
                        else -> {
                            val jump3250=kotlin.math.abs(radius3250(current3250,px3250,py3250)-
                                radius3250(previous3250,px3250,py3250))
                            if(jump3250>7f) Double.POSITIVE_INFINITY else jump3250.toDouble()*1.5
                        }
                    }
                    val cost3250=dp3250[i3250-1][k3250]+smooth3250+unary3250(i3250,j3250)
                    if(cost3250<dp3250[i3250][j3250]) {
                        dp3250[i3250][j3250]=cost3250
                        back3250[i3250][j3250]=k3250
                    }
                }
            }
            var j3250=dp3250.last().indices.minByOrNull{dp3250.last()[it]}?:return List(n3250){null}
            val chosen3250=MutableList<Impact3250?>(n3250){null}
            for(i3250 in n3250-1 downTo 0) {
                chosen3250[i3250]=candidates3250[i3250].getOrNull(j3250)
                if(i3250>0)j3250=back3250[i3250][j3250].coerceAtLeast(0)
            }
            // Hard contiguous-track gate. A single plausible neighbour is not proof:
            // require both neighbours AND a run of at least six consecutive rays.
            // Missing arcs remain missing; never bridge gaps or switch walls.
            val gate3250=6f
            val both3250=BooleanArray(n3250){ i3250->
                val hit3250=chosen3250[i3250] ?: return@BooleanArray false
                val left3250=chosen3250[(i3250-1+n3250)%n3250]
                val right3250=chosen3250[(i3250+1)%n3250]
                left3250!=null && right3250!=null &&
                    kotlin.math.abs(radius3250(hit3250,px3250,py3250)-
                        radius3250(left3250,px3250,py3250))<=gate3250 &&
                    kotlin.math.abs(radius3250(hit3250,px3250,py3250)-
                        radius3250(right3250,px3250,py3250))<=gate3250
            }
            val valid3250=BooleanArray(n3250)
            var rejectedShort3250=0
            val visited3250=BooleanArray(n3250)
            for(start3250 in 0 until n3250){
                if(visited3250[start3250]||!both3250[start3250])continue
                val group3250=ArrayList<Int>()
                var idx3250=start3250
                while(both3250[idx3250]&&!visited3250[idx3250]){
                    visited3250[idx3250]=true
                    group3250.add(idx3250)
                    idx3250=(idx3250+1)%n3250
                }
                if(group3250.size>=6)group3250.forEach{valid3250[it]=true}
                else rejectedShort3250+=group3250.size
            }
            // FIL-guided differential geometry: compare successive slopes and
            // curvature of observed RGB hits against the immutable FIL profile.
            // RGB supplies candidates, never defines the target tangent.
            var shapeRejected3250=0
            val shapeInvalid3250=BooleanArray(n3250)
            for(i3250 in 0 until n3250) {
                val left3250=(i3250-1+n3250)%n3250
                val right3250=(i3250+1)%n3250
                if(!valid3250[left3250]||!valid3250[i3250]||!valid3250[right3250])
                    continue
                val lh3250=chosen3250[left3250]?:continue
                val mh3250=chosen3250[i3250]?:continue
                val rh3250=chosen3250[right3250]?:continue
                val lf3250=neutral3250[left3250]?:continue
                val mf3250=neutral3250[i3250]?:continue
                val rf3250=neutral3250[right3250]?:continue
                val dl3250=radius3250(lh3250,px3250,py3250)-
                    radius3250(lf3250,px3250,py3250)
                val dm3250=radius3250(mh3250,px3250,py3250)-
                    radius3250(mf3250,px3250,py3250)
                val dr3250=radius3250(rh3250,px3250,py3250)-
                    radius3250(rf3250,px3250,py3250)
                val slope3250=kotlin.math.max(kotlin.math.abs(dm3250-dl3250),
                    kotlin.math.abs(dr3250-dm3250))
                val curvature3250=kotlin.math.abs(dl3250-2f*dm3250+dr3250)
                if(slope3250>6f||curvature3250>12f)
                    shapeInvalid3250[i3250]=true
            }
            for(i3250 in 0 until n3250)if(shapeInvalid3250[i3250]){
                valid3250[i3250]=false
                shapeRejected3250++
            }
            val kept3250=valid3250.count{it}
            android.util.Log.i("RADIAL_RGB_TRACK_GATE3250",
                "rays=$n3250 kept=$kept3250 shortRejected=$rejectedShort3250 " +
                "filShapeRejected=$shapeRejected3250 " +
                "maxNeighborJumpPx=$gate3250 minConsecutiveRays=6 " +
                "cyclic=true trackNoFallback=true applied=false")
            return chosen3250.mapIndexed{i3250,hit3250 ->
                if(valid3250[i3250])hit3250 else null
            }
        }

        // Diagnostic solver uses exactly the RGB/FIL radial pairs drawn above.
        // Fitted shapes are never connected to the measurement path.
        data class PairFit3250(val fil3250:Impact3250,val rgb3250:Impact3250)
        data class SimFit3250(val scale3250:Double,val angle3250:Double,
            val tx3250:Double,val ty3250:Double,val inliers3250:Int,
            val rms3250:Double,val pairs3250:Int) {
            fun map3250(p3250:PointF):PointF {
                val ca3250=cos(angle3250);val sa3250=sin(angle3250)
                return PointF((scale3250*(ca3250*p3250.x-sa3250*p3250.y)+tx3250).toFloat(),
                    (scale3250*(sa3250*p3250.x+ca3250*p3250.y)+ty3250).toFloat())
            }
        }
        fun fit3250(input3250:List<PairFit3250>):SimFit3250? {
            if(input3250.size<12)return null
            var ids3250=input3250.indices.toList()
            var last3250:SimFit3250?=null
            for(pass3250 in 0 until 6) {
                if(ids3250.size<12)break
                val mx3250=ids3250.map{input3250[it].fil3250.x.toDouble()}.average()
                val my3250=ids3250.map{input3250[it].fil3250.y.toDouble()}.average()
                val nx3250=ids3250.map{input3250[it].rgb3250.x.toDouble()}.average()
                val ny3250=ids3250.map{input3250[it].rgb3250.y.toDouble()}.average()
                var dot3250=0.0;var cross3250=0.0;var den3250=0.0
                for(i3250 in ids3250) {
                    val a3250=input3250[i3250].fil3250
                    val b3250=input3250[i3250].rgb3250
                    val x3250=a3250.x-mx3250;val y3250=a3250.y-my3250
                    val u3250=b3250.x-nx3250;val v3250=b3250.y-ny3250
                    dot3250+=x3250*u3250+y3250*v3250
                    cross3250+=x3250*v3250-y3250*u3250
                    den3250+=x3250*x3250+y3250*y3250
                }
                if(den3250<1e-6)break
                val angle3250=kotlin.math.atan2(cross3250,dot3250)
                val sc3250=(hypot(dot3250,cross3250)/den3250).coerceIn(.90,1.10)
                val ca3250=cos(angle3250);val sa3250=sin(angle3250)
                val tx3250=nx3250-sc3250*(ca3250*mx3250-sa3250*my3250)
                val ty3250=ny3250-sc3250*(sa3250*mx3250+ca3250*my3250)
                fun residual3250(pair3250:PairFit3250):Double {
                    val a3250=pair3250.fil3250
                    val px3250=sc3250*(ca3250*a3250.x-sa3250*a3250.y)+tx3250
                    val py3250=sc3250*(sa3250*a3250.x+ca3250*a3250.y)+ty3250
                    return hypot(px3250-pair3250.rgb3250.x,py3250-pair3250.rgb3250.y)
                }
                val errors3250=ids3250.map{residual3250(input3250[it])}.sorted()
                val med3250=errors3250[errors3250.size/2]
                val limit3250=kotlin.math.max(3.0,med3250*2.0)
                val next3250=input3250.indices.filter{residual3250(input3250[it])<=limit3250}
                val rms3250=kotlin.math.sqrt(ids3250.map{
                    val e3250=residual3250(input3250[it]);e3250*e3250
                }.average())
                last3250=SimFit3250(sc3250,angle3250,tx3250,ty3250,ids3250.size,rms3250,input3250.size)
                if(next3250.size<12||next3250==ids3250)break
                ids3250=next3250
            }
            return last3250
        }
        // RAMP_Y: residual vertical por altura del FIL rigidamente ajustado.
        // Ajuste lineal robusto y acotado, nunca altera las coordenadas OMA.
        data class RampY3250(val centerY3250:Double,val halfHeight3250:Double,
            val intercept3250:Double,val slope3250:Double,val count3250:Int,
            val beforeRms3250:Double,val afterRms3250:Double) {
            fun dy3250(y3250:Double):Double {
                val t3250=((y3250-centerY3250)/halfHeight3250).coerceIn(-1.0,1.0)
                return (intercept3250+slope3250*t3250).coerceIn(-8.0,8.0)
            }
            fun map3250(p3250:PointF):PointF =
                PointF(p3250.x,(p3250.y+dy3250(p3250.y.toDouble())).toFloat())
        }
        fun rampY3250(input3250:List<PairFit3250>,fit3250:SimFit3250?):RampY3250? {
            if(fit3250==null)return null
            val residuals3250=input3250.mapNotNull { pair3250 ->
                val q3250=fit3250.map3250(PointF(pair3250.fil3250.x,pair3250.fil3250.y))
                val rx3250=(q3250.x-pair3250.rgb3250.x).toDouble()
                val ry3250=(pair3250.rgb3250.y-q3250.y).toDouble()
                if(kotlin.math.abs(rx3250)>5.0||kotlin.math.abs(ry3250)>12.0) null
                else Pair(q3250.y.toDouble(),ry3250)
            }
            if(residuals3250.size<16)return null
            val low3250=residuals3250.minOf{it.first}
            val high3250=residuals3250.maxOf{it.first}
            val half3250=(high3250-low3250)/2.0
            if(half3250<12.0)return null
            val center3250=(high3250+low3250)/2.0
            val sorted3250=residuals3250.map{it.second}.sorted()
            val intercept3250=sorted3250[sorted3250.size/2].coerceIn(-5.0,5.0)
            val normalized3250=residuals3250.map{
                Pair(((it.first-center3250)/half3250).coerceIn(-1.0,1.0),
                    (it.second-intercept3250))
            }
            val denom3250=normalized3250.sumOf{it.first*it.first}
            if(denom3250<1.0)return null
            val slope3250=(normalized3250.sumOf{it.first*it.second}/denom3250).coerceIn(-5.0,5.0)
            val candidate3250=RampY3250(center3250,half3250,intercept3250,slope3250,
                residuals3250.size,0.0,0.0)
            val before3250=kotlin.math.sqrt(residuals3250.map{it.second*it.second}.average())
            val after3250=kotlin.math.sqrt(residuals3250.map{
                val d3250=it.second-candidate3250.dy3250(it.first);d3250*d3250
            }.average())
            if(after3250>=before3250)return null
            return candidate3250.copy(beforeRms3250=before3250,afterRms3250=after3250)
        }
        data class DebugEye3250(val eye3250:Eye3250,val rgb3250:List<Impact3250?>,
            val fil3250:List<Impact3250?>,val fit3250:SimFit3250?,
            val rampY3250:RampY3250?)
        val debugEyes3250=ArrayList<DebugEye3250>()
        val neutralMask3250=checkNotNull(frame3250.neutralPrecalMaskU83250)
        for(eye3250 in eyes3250) {
            if(!eye3250.pupilReal3250)continue
            val px3250=eye3250.pupilGlobal3250.x-frame3250.roiLeft3250
            val py3250=eye3250.pupilGlobal3250.y-frame3250.roiTop3250
            val cand3250=ArrayList<List<Impact3250>>()
            val neutral3250=ArrayList<Impact3250?>()
            for(deg3250 in 0 until 360 step 3) {
                val rad3250=deg3250*PI/180.0
                val dx3250=cos(rad3250).toFloat()
                val dy3250=sin(rad3250).toFloat()
                val prior3250=hits3250(neutralMask3250,px3250,py3250,dx3250,dy3250,false,
                    eye3250.roiGlobal3250).firstOrNull()
                neutral3250.add(prior3250)
                cand3250.add(hits3250(rgb3250,px3250,py3250,dx3250,dy3250,true,
                    eye3250.roiGlobal3250,prior3250))
            }
            val chosen3250=chooseTrack3250(cand3250,neutral3250,px3250,py3250)
            val pairs3250=chosen3250.indices.mapNotNull { i3250 ->
                val observed3250=chosen3250[i3250]
                val source3250=neutral3250[i3250]
                if(observed3250!=null&&source3250!=null)PairFit3250(source3250,observed3250)
                else null
            }
            val fitted3250=fit3250(pairs3250)
            android.util.Log.i("RADIAL_RGB_ALL_HITS3250",
                "eye=${eye3250.name3250} rays=${cand3250.size} " +
                "candidateHits=${cand3250.sumOf{it.size}} " +
                "raysWithCandidates=${cand3250.count{it.isNotEmpty()}} " +
                "selected=${chosen3250.count{it!=null}} " +
                "lowerCandidates=${cand3250.indices.sumOf{i3250->
                    cand3250[i3250].count{it.y>py3250}}} " +
                "lowerSelected=${chosen3250.count{it!=null&&it.y>py3250}} " +
                "precalDistanceGate=false")
            val verticalRamp3250=rampY3250(pairs3250,fitted3250)
            debugEyes3250.add(DebugEye3250(eye3250,chosen3250,neutral3250,fitted3250,verticalRamp3250))
            android.util.Log.i("RADIAL_RGB_RAMP_Y3250",
                "eye=${eye3250.name3250} valid=${verticalRamp3250!=null} " +
                "dyCenter=${verticalRamp3250?.intercept3250} dySlope=${verticalRamp3250?.slope3250} " +
                "pairs=${verticalRamp3250?.count3250 ?: 0} " +
                "beforeRmsY=${verticalRamp3250?.beforeRms3250} " +
                "afterRmsY=${verticalRamp3250?.afterRms3250} appliedToPipeline=false")
            android.util.Log.i("RADIAL_RGB_PRECAL_FIT3250",
                "eye=${eye3250.name3250} pairCount=${pairs3250.size} " +
                "scale=${fitted3250?.scale3250} angleDeg=${fitted3250?.angle3250?.times(180/PI)} " +
                "tx=${fitted3250?.tx3250} ty=${fitted3250?.ty3250} " +
                "inliers=${fitted3250?.inliers3250} rmsPx=${fitted3250?.rms3250} " +
                "source=NEUTRAL_PRECAL_RGB_RADIAL measured=false applied=false")
        }
        // Nuevo experimento aislado: RGB FIRST+SECOND -> banda -> FIL bilateral
        // -> encaje compartido -> RAMP_Y opcional. Nunca alimenta resultados.
        runCatching {
            PrecalRgbHoleBandFit3250.save3250(ctx3250,frame3250,eyes3250,rgb3250,veto3250)
        }.onFailure {
            android.util.Log.e("RGB_HOLE_BAND3250","diagnosticFailed=${it.message}",it)
        }
        // Auditoria visual de todos los impactos ANTES de elegir la pista.
        // Gris = RGB, magenta = impactos candidatos, celeste = seleccionados.
        val candidatesImage3250=Bitmap.createBitmap(w3250,h3250,Bitmap.Config.ARGB_8888)
        try {
            val canvas3250=Canvas(candidatesImage3250)
            canvas3250.drawColor(Color.BLACK)
            val base3250=Paint().apply{color=Color.DKGRAY}
            val all3250=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.MAGENTA}
            val picked3250=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.CYAN}
            val text3250=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;textSize=15f}
            for(i3250 in rgb3250.indices)
                if(rgb3250[i3250].toInt()!=0&&veto3250[i3250].toInt()==0)
                    canvas3250.drawPoint((i3250%w3250).toFloat(),(i3250/w3250).toFloat(),base3250)
            for(data3250 in debugEyes3250) {
                val eye3250=data3250.eye3250
                val px3250=eye3250.pupilGlobal3250.x-frame3250.roiLeft3250
                val py3250=eye3250.pupilGlobal3250.y-frame3250.roiTop3250
                for(deg3250 in 0 until 360 step 3) {
                    val rad3250=deg3250*PI/180.0
                    val dirX3250=cos(rad3250).toFloat()
                    val dirY3250=sin(rad3250).toFloat()
                    val allHits3250=hits3250(rgb3250,px3250,py3250,dirX3250,dirY3250,
                        true,eye3250.roiGlobal3250)
                    for(hit3250 in allHits3250)
                        canvas3250.drawCircle(hit3250.x,hit3250.y,1.4f,all3250)
                }
                for(hit3250 in data3250.rgb3250)if(hit3250!=null)
                    canvas3250.drawCircle(hit3250.x,hit3250.y,2.8f,picked3250)
                canvas3250.drawText("${eye3250.name3250} ALL HITS / SELECTED",
                    px3250-75f,py3250-24f,text3250)
            }
            PrecalRigidRadialAudit3250.savePng(ctx3250,candidatesImage3250,
                "RADIAL_RGB_ALL_HITS_VS_SELECTED_${System.currentTimeMillis()}.png")
        }finally{candidatesImage3250.recycle()}
        // Separate, non-authoritative visual outputs: observed RGB track and
        // rigidly fitted original FIL. Never connect missing evidence.
        val outputStamp3250=System.currentTimeMillis()
        for(mode3250 in 0..1) {
            val image3250=Bitmap.createBitmap(w3250,h3250,Bitmap.Config.ARGB_8888)
            try {
                val c3250=Canvas(image3250)
                c3250.drawColor(Color.BLACK)
                val observedPaint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply{
                    color=Color.CYAN;style=Paint.Style.FILL
                }
                val filPaint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply{
                    color=Color.GREEN;style=Paint.Style.STROKE;strokeWidth=2.5f
                }
                val textPaint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply{
                    color=Color.WHITE;textSize=16f
                }
                for(i3250 in rgb3250.indices) {
                    if(rgb3250[i3250].toInt()!=0&&veto3250[i3250].toInt()==0)
                        c3250.drawPoint((i3250%w3250).toFloat(),(i3250/w3250).toFloat(),observedPaint3250)
                }
                for(data3250 in debugEyes3250) {
                    for(p3250 in data3250.rgb3250) {
                        if(p3250!=null)c3250.drawCircle(p3250.x,p3250.y,2.4f,observedPaint3250)
                    }
                    if(mode3250==1) {
                        val fitted3250=data3250.fit3250
                        val contour3250=if(data3250.eye3250.name3250=="OD")
                            frame3250.neutralFilOdRoi3250 else frame3250.neutralFilOiRoi3250
                        if(fitted3250!=null && contour3250!=null && contour3250.size>=16) {
                            val path3250=android.graphics.Path()
                            contour3250.forEachIndexed { i3250,p3250 ->
                                val q3250=fitted3250.map3250(p3250)
                                if(i3250==0)path3250.moveTo(q3250.x,q3250.y)
                                else path3250.lineTo(q3250.x,q3250.y)
                            }
                            path3250.close()
                            c3250.drawPath(path3250,filPaint3250)
                        }
                    }
                    val px3250=data3250.eye3250.pupilGlobal3250.x-frame3250.roiLeft3250
                    val py3250=data3250.eye3250.pupilGlobal3250.y-frame3250.roiTop3250
                    c3250.drawText("${data3250.eye3250.name3250} FIT=${data3250.fit3250!=null} " +
                        "inliers=${data3250.fit3250?.inliers3250 ?: 0}",
                        px3250-75f,py3250-20f,textPaint3250)
                }
                PrecalRigidRadialAudit3250.savePng(ctx3250,image3250,
                    "${if(mode3250==0)"RADIAL_RGB_OBSERVED_TRACK" else "RADIAL_RGB_PRECAL_FITTED_RESULT"}_${outputStamp3250}.png")
            }finally{image3250.recycle()}
        }

        // Tercer dibujo: antes (verde), despues de RAMP_Y (amarillo),
        // RGB (celeste), vectores verticales de correccion (rojo).
        val rampBitmap3250=Bitmap.createBitmap(w3250,h3250,Bitmap.Config.ARGB_8888)
        try {
            val c3250=Canvas(rampBitmap3250)
            c3250.drawColor(Color.BLACK)
            val rgbPaint3250=Paint().apply{color=Color.CYAN;strokeWidth=1f}
            val beforePaint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply{
                color=Color.GREEN;style=Paint.Style.STROKE;strokeWidth=2f}
            val afterPaint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply{
                color=Color.YELLOW;style=Paint.Style.STROKE;strokeWidth=2.5f}
            val vectorPaint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply{
                color=Color.RED;strokeWidth=1.4f}
            val labelPaint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply{
                color=Color.WHITE;textSize=15f}
            for(i3250 in rgb3250.indices) {
                if(rgb3250[i3250].toInt()!=0&&veto3250[i3250].toInt()==0)
                    c3250.drawPoint((i3250%w3250).toFloat(),(i3250/w3250).toFloat(),rgbPaint3250)
            }
            for(data3250 in debugEyes3250) {
                val rigid3250=data3250.fit3250?:continue
                val contour3250=if(data3250.eye3250.name3250=="OD")
                    frame3250.neutralFilOdRoi3250 else frame3250.neutralFilOiRoi3250
                if(contour3250==null||contour3250.size<16)continue
                val rigidPath3250=android.graphics.Path()
                val rampPath3250=android.graphics.Path()
                contour3250.forEachIndexed{i3250,p3250->
                    val q3250=rigid3250.map3250(p3250)
                    val adjusted3250=data3250.rampY3250?.map3250(q3250)?:q3250
                    if(i3250==0) {
                        rigidPath3250.moveTo(q3250.x,q3250.y)
                        rampPath3250.moveTo(adjusted3250.x,adjusted3250.y)
                    }else{
                        rigidPath3250.lineTo(q3250.x,q3250.y)
                        rampPath3250.lineTo(adjusted3250.x,adjusted3250.y)
                    }
                    if(i3250%25==0&&data3250.rampY3250!=null)
                        c3250.drawLine(q3250.x,q3250.y,adjusted3250.x,adjusted3250.y,vectorPaint3250)
                }
                rigidPath3250.close();rampPath3250.close()
                c3250.drawPath(rigidPath3250,beforePaint3250)
                c3250.drawPath(rampPath3250,afterPaint3250)
                val sample3250=contour3250.first()
                val q3250=rigid3250.map3250(sample3250)
                c3250.drawText("${data3250.eye3250.name3250} RAMP_Y=${data3250.rampY3250!=null}",
                    q3250.x-65f,q3250.y-18f,labelPaint3250)
            }
            PrecalRigidRadialAudit3250.savePng(ctx3250,rampBitmap3250,
                "RADIAL_RGB_RAMP_Y_COMPARISON_${outputStamp3250}.png")
        } finally {rampBitmap3250.recycle()}

        val stamp3250 = System.currentTimeMillis()
        val colorRgb3250 = Color.rgb(50, 170, 255)
        val colorFil3250 = Color.rgb(255, 60, 200)
        val pupilColor3250 = Color.YELLOW
        // Los tres paneles tienen idéntico origen de coordenadas: ROI bilateral.
        for (panel3250 in 0..2) {
            val bitmap3250 = Bitmap.createBitmap(w3250, h3250, Bitmap.Config.ARGB_8888)
            try {
                val canvas3250 = Canvas(bitmap3250)
                canvas3250.drawColor(Color.BLACK)
                val pixel3250 = Paint().apply { style = Paint.Style.FILL }
                for (i3250 in rgb3250.indices) {
                    val showRgb3250 = panel3250 != 1 && rgb3250[i3250].toInt() != 0 &&
                        veto3250[i3250].toInt() == 0
                    val showFil3250 = panel3250 != 0 && checkNotNull(frame3250.neutralPrecalMaskU83250)[i3250].toInt() != 0
                    if (!showRgb3250 && !showFil3250) continue
                    pixel3250.color = when {
                        showRgb3250 && showFil3250 -> Color.WHITE
                        showRgb3250 -> colorRgb3250
                        else -> colorFil3250
                    }
                    canvas3250.drawPoint((i3250 % w3250).toFloat(), (i3250 / w3250).toFloat(), pixel3250)
                }
                val ray3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.GRAY; strokeWidth = 0.8f; alpha = 100
                }
                val dotRgb3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorRgb3250; style = Paint.Style.FILL }
                val dotFil3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colorFil3250; style = Paint.Style.FILL }
                val pair3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.GREEN; strokeWidth = 1.5f; alpha = 220
                }
                val pupil3250 = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pupilColor3250; style = Paint.Style.FILL }
                for (eye3250 in eyes3250) {
                    if (!eye3250.pupilReal3250) continue
                    val px3250 = eye3250.pupilGlobal3250.x - frame3250.roiLeft3250
                    val py3250 = eye3250.pupilGlobal3250.y - frame3250.roiTop3250
                    if (!px3250.isFinite() || !py3250.isFinite() ||
                        px3250 < 0f || px3250 >= w3250.toFloat() || py3250 < 0f || py3250 >= h3250.toFloat()) continue
                    val filMask3250=checkNotNull(frame3250.neutralPrecalMaskU83250) {
                        "No se admite FIL ya girado como input radial"
                    }
                    val candidateRows3250=ArrayList<List<Impact3250>>()
                    val filRows3250=ArrayList<Impact3250?>()
                    for(degree3250 in 0 until 360 step 3) {
                        val a3250=degree3250*PI/180.0
                        val dx3250=cos(a3250).toFloat()
                        val dy3250=sin(a3250).toFloat()
                        val prior3250=hits3250(filMask3250,px3250,py3250,dx3250,dy3250,false,
                            eye3250.roiGlobal3250).firstOrNull()
                        filRows3250.add(prior3250)
                        candidateRows3250.add(hits3250(rgb3250,px3250,py3250,dx3250,dy3250,true,
                            eye3250.roiGlobal3250,prior3250))
                    }
                    val selectedRgb3250=chooseTrack3250(candidateRows3250,filRows3250,px3250,py3250)
                    for(i3250 in selectedRgb3250.indices) {
                        val rgbHit3250=selectedRgb3250[i3250]
                        val filHit3250=filRows3250[i3250]
                        if(panel3250!=1 && rgbHit3250!=null) {
                            canvas3250.drawLine(px3250,py3250,rgbHit3250.x,rgbHit3250.y,ray3250)
                            canvas3250.drawCircle(rgbHit3250.x,rgbHit3250.y,2.2f,dotRgb3250)
                        }
                        if(panel3250!=0 && filHit3250!=null) {
                            if(panel3250==1)canvas3250.drawLine(px3250,py3250,filHit3250.x,filHit3250.y,ray3250)
                            canvas3250.drawCircle(filHit3250.x,filHit3250.y,2.2f,dotFil3250)
                        }
                        if(panel3250==2 && rgbHit3250!=null && filHit3250!=null)
                            canvas3250.drawLine(rgbHit3250.x,rgbHit3250.y,filHit3250.x,filHit3250.y,pair3250)
                    }
                    canvas3250.drawCircle(px3250,py3250,4.5f,pupil3250)
                }
                // FIL OMA NEUTRO: misma pose que neutralPrecalMaskU83250.
                // El FIL FINAL se muestra en los paneles de evidencia registrada.
                // No afecta al radial ni a la medicion.
                val realFilPaint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color=Color.rgb(35,255,70);style=Paint.Style.STROKE;strokeWidth=2.0f
                }
                for(contour3250 in listOf(frame3250.neutralFilOdRoi3250,frame3250.neutralFilOiRoi3250)) {
                    if(contour3250==null || contour3250.size<16)continue
                    val path3250=android.graphics.Path()
                    contour3250.forEachIndexed { idx3250,point3250 ->
                        if(idx3250==0)path3250.moveTo(point3250.x,point3250.y)
                        else path3250.lineTo(point3250.x,point3250.y)
                    }
                    path3250.close()
                    canvas3250.drawPath(path3250,realFilPaint3250)
                }
                val name3250 = when(panel3250) {
                    0 -> "RADIAL_RGB_INPUT"
                    1 -> "RADIAL_PRECAL_FIL_INPUT"
                    else -> "RADIAL_RGB_PRECAL_FUSION"
                }
                PrecalRigidRadialAudit3250.savePng(ctx3250,bitmap3250,
                    "${name3250}_${stamp3250}.png")
            } finally { bitmap3250.recycle() }
        }
    }
}
