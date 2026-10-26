package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.net.Uri
import android.util.Log
import com.dg.precaldnp.model.PrecalFrontalPrior3250
import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import com.dg.precaldnp.vision.*
import kotlin.math.abs
import kotlin.math.roundToInt

/** Registration before composition. Only observed Precal/RGB pixels reach the composition. */
object PrecalNormalizedRegistration3250 {
    fun register3250(ctx:Context,binary:ByteArray,w:Int,h:Int,source:Bitmap,
        prior:PrecalFrontalPrior3250,od:Point3250,oi:Point3250,guess:Float,roi:Rect,
        depth:FaceDepthAudit3250?,veto:ByteArray?,referenceSource:String="MEASURED_PUPIL_LINE",
        odPupilReal:Boolean=true,oiPupilReal:Boolean=true,captureId:String="UNAVAILABLE",
        midlineXAt:(Float)->Float):PrecalGuidedEvidence3250.Frame3250 {
        require(prior.normalizedFilAxes3250){"Repetir Precal: falta normalización FIL/armazón"}
        val bridge=checkNotNull(prior.bridgeCenter3250){"Precal sin puente observado"}
        require(prior.bridgeGapMm3250.isFinite()&&prior.bridgeGapMm3250>0)
        val pupilY=(od.y3250+oi.y3250)*.5f
        val target=Point3250(midlineXAt(pupilY)-roi.left,pupilY-roi.top)
        val odLocal=Point3250(od.x3250-roi.left,od.y3250-roi.top)
        val oiLocal=Point3250(oi.x3250-roi.left,oi.y3250-roi.top)
        // Retain the existing experimental Z hypothesis, once and uniformly for the full front.
        // It is adimensional; it is NOT a vertex distance in mm.
        val delta=if(depth?.valid3250==true) abs(depth.bridgeZ3250-
            (depth.visualLeftIrisZ3250+depth.visualRightIrisZ3250)*.5f) else Float.NaN
        val z=if(delta.isFinite()&&delta>0f&&delta<.20f)1f+delta else 1f
        // Comparamos dos escalas de proyeccion facial sin modificar geometria FIL.
        data class ScaleCandidate3250(
            val name3250:String,
            val projection3250:PrecalBridgeProjection3250,
            val od3250:PrecalBinaryRadialPose3250.Result3250,
            val oi3250:PrecalBinaryRadialPose3250.Result3250
        ) {
            val accepted3250:Boolean get() =
                od3250.accepted3250 && !od3250.boundary3250 &&
                oi3250.accepted3250 && !oi3250.boundary3250
            val minCoverage3250:Float get() = kotlin.math.min(
                od3250.best3250.od3250.coverage3250,
                oi3250.best3250.oi3250.coverage3250)
            val minBottom3250:Float get() = kotlin.math.min(
                od3250.best3250.od3250.bottomCoverage3250,
                oi3250.best3250.oi3250.bottomCoverage3250)
        }
        fun evaluateScale3250(name3250:String, facePpm3250:Float):ScaleCandidate3250 {
            // build3250() multiplies guess*z. Aqui z=1 intencionalmente:
            // facePpm ya contiene la hipotesis completa de escala.
            val projected3250=checkNotNull(PrecalBridgeProjection3250.build3250(
                bridge,prior.pxPerMm3250,odLocal,oiLocal,target,facePpm3250,1f))
            val odShape3250=prior.radialRight3250.map{it?.let(projected3250::map3250)}
            val oiShape3250=prior.radialLeft3250.map{it?.let(projected3250::map3250)}
            val odResult3250=PrecalBinaryRadialPose3250.audit3250(
                binary,veto,w,h,odLocal,odLocal,odShape3250,odShape3250,
                projected3250.rimPxmm3250,matchHalfWidthMm3250=.3f,
                observedScanPpm3250=guess)
            val oiResult3250=PrecalBinaryRadialPose3250.audit3250(
                binary,veto,w,h,oiLocal,oiLocal,oiShape3250,oiShape3250,
                projected3250.rimPxmm3250,matchHalfWidthMm3250=.3f,
                observedScanPpm3250=guess)
            val odBand3250=PrecalLocalBand3250.measure3250(
                binary,veto,w,h,odShape3250,odResult3250.pose3250,
                odLocal,projected3250.rimPxmm3250)
            val oiBand3250=PrecalLocalBand3250.measure3250(
                binary,veto,w,h,oiShape3250,oiResult3250.pose3250,
                oiLocal,projected3250.rimPxmm3250)
            Log.i("PRECAL_LOCAL_BAND3250",
                "capture=$captureId mode=$name3250 " +
                "OD_proximity=${odBand3250.proximity3250} " +
                "OD_coverage=${odBand3250.coverage3250} " +
                "OD_rays=${odBand3250.continuous3250}/800 " +
                "OD_runs=${odBand3250.runs3250} " +
                "OD_bottom=${odBand3250.bottomCoverage3250} " +
                "OD_P80errorPx=${odBand3250.p80ErrorPx3250} " +
                "OI_proximity=${oiBand3250.proximity3250} " +
                "OI_coverage=${oiBand3250.coverage3250} " +
                "OI_rays=${oiBand3250.continuous3250}/800 " +
                "OI_runs=${oiBand3250.runs3250} " +
                "OI_bottom=${oiBand3250.bottomCoverage3250} " +
                "OI_P80errorPx=${oiBand3250.p80ErrorPx3250} " +
                "both60=${odBand3250.passed3250&&oiBand3250.passed3250} " +
                "radiusPx=${odBand3250.halfBandPx3250} " +
                "activeGate=UNCHANGED diagnosticOnly=true")
            return ScaleCandidate3250(name3250,projected3250,odResult3250,oiResult3250)
        }
        val scales3250=listOf(
            evaluateScale3250("GUESS",guess),
            evaluateScale3250("GUESS_DIV_Z",guess/z))
        // Seleccion de la hipotesis: solo compara LAS DOS escalas de la misma
        // captura. El puntaje suma cobertura de ambos ojos y evidencia
        // inferior. La aceptacion independiente OD/OI permanece intacta.
        // Cuando ninguno acepta, esto sigue siendo un ganador DIAGNOSTICO.
        val winner3250=scales3250.maxWithOrNull(compareBy<ScaleCandidate3250>(
            {if(it.accepted3250)1 else 0},
            {it.od3250.best3250.od3250.coverage3250+
                it.oi3250.best3250.oi3250.coverage3250},
            {it.od3250.best3250.od3250.bottomCoverage3250+
                it.oi3250.best3250.oi3250.bottomCoverage3250}
        ))!!
        val projection=winner3250.projection3250
        val matchOd3250=winner3250.od3250
        val matchOi3250=winner3250.oi3250
        scales3250.forEach { candidate3250 ->
            Log.i("PRECAL_SCALE_COMPARE3250",
                "capture=$captureId mode=${candidate3250.name3250} " +
                "pxmm=${candidate3250.projection3250.rimPxmm3250} " +
                "odCoverage=${candidate3250.od3250.best3250.od3250.coverage3250} " +
                "oiCoverage=${candidate3250.oi3250.best3250.oi3250.coverage3250} " +
                "odBottom=${candidate3250.od3250.best3250.od3250.bottomCoverage3250} " +
                "oiBottom=${candidate3250.oi3250.best3250.oi3250.bottomCoverage3250} " +
                "accepted=${candidate3250.accepted3250} " +
                "winner=${candidate3250===winner3250} filChanged=false")
        }
        val zReason=when {
            depth==null -> "UNEXPECTED_DEPTH_MISSING_LEGACY_UNCHANGED"
            !depth.valid3250 -> "INVALID_DEPTH_LEGACY_UNCHANGED"
            delta==0f -> "OBSERVED_ZERO_DELTA_NEUTRAL"
            !delta.isFinite() || delta>=.20f -> "OUTSIDE_LEGACY_RANGE_UNCHANGED"
            else -> "CURRENT_COMMON_Z_HYPOTHESIS"
        }
        Log.i(ZResearchLogger3250.TAG3250,"phase=PRECAL_PROJECTION capture=$captureId " +
            "delta=$delta candidate=${1f+delta} applied=$z reason=$zReason " +
            "sourcePxmm=${prior.pxPerMm3250} faceGuessPxmm=$guess projectedPxmm=${projection.rimPxmm3250} " +
            "referenceSource=$referenceSource odReal=$odPupilReal oiReal=$oiPupilReal " +
            "od=$odLocal oi=$oiLocal target=$target scaleReestimatedByV10=false")
        // X e Y por ojo, no por la midline. El puente se comprueba despues
        // de buscar, no puede introducir un giro compartido en la busqueda.
        Log.i("PRECAL_PER_EYE_POSE3250",
            "capture=$captureId OD=(${matchOd3250.pose3250.tx3250}," +
            "${matchOd3250.pose3250.ty3250},${matchOd3250.pose3250.rotation3250}) " +
            "OI=(${matchOi3250.pose3250.tx3250}," +
            "${matchOi3250.pose3250.ty3250},${matchOi3250.pose3250.rotation3250}) " +
            "odCoverage=${matchOd3250.best3250.od3250.coverage3250} " +
            "oiCoverage=${matchOi3250.best3250.oi3250.coverage3250} " +
            "odBottom=${matchOd3250.best3250.od3250.bottomCoverage3250} " +
            "oiBottom=${matchOi3250.best3250.oi3250.bottomCoverage3250} " +
            "odAccepted=${matchOd3250.accepted3250} " +
            "oiAccepted=${matchOi3250.accepted3250} fallback=false")
        fun readMask(uri:String?):IntArray {
            val bmp=ctx.contentResolver.openInputStream(Uri.parse(checkNotNull(uri)))?.use{
                checkNotNull(BitmapFactory.decodeStream(it))}?:error("Precal sin binario observado")
            try {
                require(bmp.width==source.width&&bmp.height==source.height)
                return IntArray(bmp.width*bmp.height).also{bmp.getPixels(it,0,bmp.width,0,0,bmp.width,bmp.height)}
            }finally{bmp.recycle()}
        }
        val pixels=readMask(prior.fitBinaryUri3250)
        // Una mitad fisica por ojo, separada por las cruces Precal.
        // Se transforma todo desde la fuente real observada; no se usa FIL
        // sintetico, no hay espejo de ojo ni nueva correccion de escala/Z.
        val crossLeft3250=checkNotNull(prior.crossLeft3250){"Precal sin cruz izquierda observada"}
        val crossRight3250=checkNotNull(prior.crossRight3250){"Precal sin cruz derecha observada"}
        val splitSourceX3250=(crossLeft3250.x3250+crossRight3250.x3250)*.5f
        fun projectEyeMask3250(
            sourceRight3250:Boolean,
            pose3250:PrecalBinaryRadialPose3250.Pose3250,
            projector3250:PrecalBridgeProjection3250=projection
        ):ByteArray {
            val out3250=ByteArray(w*h)
            val anchor3250=if(sourceRight3250) odLocal else oiLocal
            for(i in pixels.indices) {
                if((pixels[i] and 255)<=127) continue
                val sx3250=(i%source.width).toFloat()
                if((sx3250>=splitSourceX3250)!=sourceRight3250)continue
                val sy3250=(i/source.width).toFloat()
                val neutral3250=projector3250.map3250(Point3250(sx3250,sy3250))
                val q3250=PrecalBinaryRadialPose3250.projectPoint3250(
                    neutral3250,pose3250,anchor3250)
                val x3250=q3250.x3250.roundToInt()
                val y3250=q3250.y3250.roundToInt()
                if(x3250 in 0 until w && y3250 in 0 until h)
                    out3250[y3250*w+x3250]=(-1).toByte()
            }
            return out3250
        }
        fun combinedMask3250(
            odPose3250:PrecalBinaryRadialPose3250.Pose3250,
            oiPose3250:PrecalBinaryRadialPose3250.Pose3250,
            projector3250:PrecalBridgeProjection3250=projection
        ):ByteArray {
            val odMask3250=projectEyeMask3250(true,odPose3250,projector3250)
            val oiMask3250=projectEyeMask3250(false,oiPose3250,projector3250)
            return ByteArray(w*h){i3250 ->
                if(odMask3250[i3250].toInt()!=0 ||
                    oiMask3250[i3250].toInt()!=0) (-1).toByte() else 0
            }
        }
        val poseOd3250=matchOd3250.pose3250
        val poseOi3250=matchOi3250.pose3250
        val mask=combinedMask3250(poseOd3250,poseOi3250)
        val accepted=matchOd3250.accepted3250 && !matchOd3250.boundary3250 &&
            matchOi3250.accepted3250 && !matchOi3250.boundary3250 &&
            mask.any{it.toInt()!=0}
        val initialPose3250=PrecalBinaryRadialPose3250.Pose3250()
        if((ctx.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0)runCatching {
            val midline3250:(Float)->Float={y->midlineXAt(y+roi.top)-roi.left}
            val legend3250="Blanco RGB | Celeste Precal | Verde RGB explica Precal"
            // Dibujos comparables, RGB original fijo, SOLO cambia escala.
            // Estos dos paneles BEFORE no usan pose optimizada.
            scales3250.forEach { candidate3250 ->
                val preview3250=combinedMask3250(
                    initialPose3250,initialPose3250,candidate3250.projection3250)
                PrecalNormalizedAxesRenderer3250.saveFace3250(
                    ctx,binary,preview3250,w,h,odLocal,oiLocal,target,midline3250,
                    listOf("PRECAL ${candidate3250.name3250} | accepted=${candidate3250.accepted3250}",
                        legend3250,
                        "guess=$guess faceZ=$z pxmm=${candidate3250.projection3250.rimPxmm3250}",
                        "OD=${candidate3250.od3250.best3250.od3250.coverage3250} " +
                            "OI=${candidate3250.oi3250.best3250.oi3250.coverage3250} " +
                            "winner=${candidate3250===winner3250}"),
                    stage3250="SCALE_${candidate3250.name3250}",
                    pivot3250=odLocal,target3250=oiLocal)
            }
            val before3250=combinedMask3250(initialPose3250,initialPose3250)
            val bridgeOd3250=PrecalBinaryRadialPose3250.projectPoint3250(
                target,poseOd3250,odLocal)
            val bridgeOi3250=PrecalBinaryRadialPose3250.projectPoint3250(
                target,poseOi3250,oiLocal)
            val bridgeSeparation3250=kotlin.math.hypot(
                bridgeOd3250.x3250-bridgeOi3250.x3250,
                bridgeOd3250.y3250-bridgeOi3250.y3250)
            Log.i("PRECAL_PER_EYE_POSE3250",
                "bridgeOd=$bridgeOd3250 bridgeOi=$bridgeOi3250 " +
                "bridgeDisagreementPx=$bridgeSeparation3250 " +
                "bridgeDisagreementMm=${bridgeSeparation3250/projection.rimPxmm3250}")
            PrecalNormalizedAxesRenderer3250.saveFace3250(
                ctx,binary,before3250,w,h,odLocal,oiLocal,target,midline3250,
                listOf("BEFORE OD+OI independientes | accepted=$accepted",legend3250,
                    "OD 0/0/0 | OI 0/0/0","Z=$z pxmm=${projection.rimPxmm3250}"),
                stage3250="BEFORE_PER_EYE",pivot3250=odLocal,target3250=oiLocal)
            PrecalNormalizedAxesRenderer3250.saveFace3250(
                ctx,binary,projectEyeMask3250(true,poseOd3250),w,h,
                odLocal,oiLocal,bridgeOd3250,midline3250,
                listOf("AFTER OD | accepted=${matchOd3250.accepted3250}",legend3250,
                    "OD tx=${poseOd3250.tx3250} ty=${poseOd3250.ty3250} " +
                        "roll=${poseOd3250.rotation3250}",
                    "coverage=${matchOd3250.best3250.od3250.coverage3250} " +
                        "bottom=${matchOd3250.best3250.od3250.bottomCoverage3250}"),
                stage3250="AFTER_OD",pivot3250=odLocal,target3250=target)
            PrecalNormalizedAxesRenderer3250.saveFace3250(
                ctx,binary,projectEyeMask3250(false,poseOi3250),w,h,
                odLocal,oiLocal,bridgeOi3250,midline3250,
                listOf("AFTER OI | accepted=${matchOi3250.accepted3250}",legend3250,
                    "OI tx=${poseOi3250.tx3250} ty=${poseOi3250.ty3250} " +
                        "roll=${poseOi3250.rotation3250}",
                    "coverage=${matchOi3250.best3250.oi3250.coverage3250} " +
                        "bottom=${matchOi3250.best3250.oi3250.bottomCoverage3250}"),
                stage3250="AFTER_OI",pivot3250=oiLocal,target3250=target)
            PrecalNormalizedAxesRenderer3250.saveFace3250(
                ctx,binary,mask,w,h,odLocal,oiLocal,
                Point3250((bridgeOd3250.x3250+bridgeOi3250.x3250)*.5f,
                    (bridgeOd3250.y3250+bridgeOi3250.y3250)*.5f),midline3250,
                listOf("AFTER OD+OI independientes | accepted=$accepted",legend3250,
                    "OD=(${poseOd3250.tx3250},${poseOd3250.ty3250}," +
                        "${poseOd3250.rotation3250}deg)",
                    "OI=(${poseOi3250.tx3250},${poseOi3250.ty3250}," +
                        "${poseOi3250.rotation3250}deg)"),
                stage3250="AFTER_PER_EYE",pivot3250=odLocal,target3250=oiLocal)
        }.onFailure{Log.w("PRECAL_PER_EYE_POSE3250","dumpFailed=${it.message}",it)}
        Log.i("PRECAL_NORMALIZED_RGB3250","accepted=$accepted " +
            "mode=RADIAL_PER_EYE sourceAxes=FIL_NORMALIZED " +
            "scaleWinner=${winner3250.name3250} bridgeMm=${prior.bridgeGapMm3250} sourcePxmm=${prior.pxPerMm3250} " +
            "guess=$guess zFactor=$z projectionPxmm=${projection.rimPxmm3250} " +
            "odTx=${poseOd3250.tx3250} odTy=${poseOd3250.ty3250} " +
            "odRoll=${poseOd3250.rotation3250} " +
            "oiTx=${poseOi3250.tx3250} oiTy=${poseOi3250.ty3250} " +
            "oiRoll=${poseOi3250.rotation3250} " +
            "odCoverage=${matchOd3250.best3250.od3250.coverage3250} " +
            "oiCoverage=${matchOi3250.best3250.oi3250.coverage3250} " +
            "geometry=PER_EYE_RADIAL source=OBSERVED_PRECAL_RGB fallback=false")
        // Diagnostico controlado: continuar con V9/V10 en builds DEBUG
        // incluso si el registro no valida. NO habilitar en release.
        // No significa que la pose sea correcta: es solo una prueba de flujo.
        val debugProbe3250=!accepted &&
            (ctx.applicationInfo.flags and
                android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0
        Log.w("PRECAL_SCALE_COMPARE3250",
            "capture=$captureId selected=${winner3250.name3250} " +
            "accepted=$accepted debugProbe=$debugProbe3250 " +
            "measurementUnvalidated=$debugProbe3250 " +
            "NOT_VALIDATED_FOR_OPTICAL_USE=true")
        // La mascara final YA tiene las dos poses aplicadas.
        return PrecalGuidedEvidence3250.Frame3250(w,h,roi.left,roi.top,mask,
            PrecalGuidedEvidence3250.Pose3250(0f,0f,0f,
                projection.rimPxmm3250),
            accepted||debugProbe3250,!accepted&&!debugProbe3250,
            prior.referenceVersion3250)
    }
}
