package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.PointF
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import com.dg.precaldnp.vision.FilContourBuilder3250
import kotlin.math.cos
import kotlin.math.sin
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
        midlineXAt:(Float)->Float,
        photoFilOdMm3250:FilContourBuilder3250.ContourMm3250?=null,
        photoFilOiMm3250:FilContourBuilder3250.ContourMm3250?=null,
        colorPhoto3250:Bitmap?=null):PrecalGuidedEvidence3250.Frame3250 {
        val timingStart3250=System.nanoTime()
        require(prior.normalizedFilAxes3250){"Repetir Precal: falta normalización FIL/armazón"}
        val bridge=checkNotNull(prior.bridgeCenter3250){"Precal sin puente observado"}
        require(prior.bridgeGapMm3250.isFinite()&&prior.bridgeGapMm3250>0)
        val pupilY=(od.y3250+oi.y3250)*.5f
        val target=Point3250(midlineXAt(pupilY)-roi.left,pupilY-roi.top)
        val odLocal=Point3250(od.x3250-roi.left,od.y3250-roi.top)
        val oiLocal=Point3250(oi.x3250-roi.left,oi.y3250-roi.top)
        fun readMask(uri:String?):IntArray {
            val bmp=ctx.contentResolver.openInputStream(Uri.parse(checkNotNull(uri)))?.use{
                checkNotNull(BitmapFactory.decodeStream(it))}?:error("Precal sin binario observado")
            try {
                require(bmp.width==source.width&&bmp.height==source.height)
                return IntArray(bmp.width*bmp.height).also{bmp.getPixels(it,0,bmp.width,0,0,bmp.width,bmp.height)}
            }finally{bmp.recycle()}
        }
        val pixels=readMask(prior.fitBinaryUri3250)
        // Shared FIL-origin correction in ORIGINAL Precal pixels.
        // OD and its OI mirror are one object: opposite signed angular changes.
        // This is not a radial RGB pose, scale correction, Z correction, or FIL rewrite.
        fun sourceFilPixel3250(p3250:PointF,fit3250:PrecalFrontalPrior3250.Fit3250,
            eye3250:String,thetaDeg3250:Double):PointF {
            val x3250=if(eye3250=="OI") {
                if(fit3250.mirrored3250)p3250.x else -p3250.x
            }else {
                if(fit3250.mirrored3250)-p3250.x else p3250.x
            }
            val y3250=-p3250.y // Z is already included in Face FIL
            val signed3250=if(eye3250=="OD")thetaDeg3250 else -thetaDeg3250
            val a3250=fit3250.angleRad3250+Math.toRadians(signed3250).toFloat()
            val ca3250=cos(a3250);val sa3250=sin(a3250)
            return PointF(fit3250.center3250.x3250+
                (x3250*ca3250-y3250*sa3250)*prior.pxPerMm3250,
                fit3250.center3250.y3250+
                (x3250*sa3250+y3250*ca3250)*prior.pxPerMm3250)
        }
        fun sourceCoverage3250(contour3250:FilContourBuilder3250.ContourMm3250?,
            fit3250:PrecalFrontalPrior3250.Fit3250,eye3250:String,
            thetaDeg3250:Double):Float {
            val pts3250=contour3250?.ptsMm ?: return 0f
            if(pts3250.size<16)return 0f
            var hits3250=0;var valid3250=0
            for(i3250 in pts3250.indices step 2) {
                val p3250=sourceFilPixel3250(pts3250[i3250],fit3250,eye3250,thetaDeg3250)
                val x3250=p3250.x.roundToInt();val y3250=p3250.y.roundToInt()
                if(x3250 !in 3 until source.width-3||
                    y3250 !in 3 until source.height-3)continue
                valid3250++
                var found3250=false
                for(dy3250 in -3..3) {
                    if(found3250)break
                    for(dx3250 in -3..3) {
                        if(dx3250*dx3250+dy3250*dy3250>9)continue
                        if((pixels[(y3250+dy3250)*source.width+x3250+dx3250] and 255)>127){
                            found3250=true;break
                        }
                    }
                }
                if(found3250)hits3250++
            }
            return if(valid3250>0) hits3250.toFloat()/valid3250 else 0f
        }
        data class SharedAxisCandidate3250(val angleDeg3250:Double,
            val odCoverage3250:Float,val oiCoverage3250:Float) {
            val score3250:Float get()=kotlin.math.min(odCoverage3250,oiCoverage3250)*.65f+
                (odCoverage3250+oiCoverage3250)*.175f
        }
        // A bounded diagnostic search; never silently turn weak evidence into authority.
        val axisCandidates3250=(-16..16).map{step3250->
            val a3250=step3250*.5
            SharedAxisCandidate3250(a3250,
                sourceCoverage3250(photoFilOdMm3250,prior.right3250,"OD",a3250),
                sourceCoverage3250(photoFilOiMm3250,prior.left3250,"OI",a3250))
        }
        val zeroAxis3250=axisCandidates3250.first{it.angleDeg3250==0.0}
        val bestAxis3250=axisCandidates3250.maxWithOrNull(
            compareBy<SharedAxisCandidate3250>({it.score3250},{-kotlin.math.abs(it.angleDeg3250)})
        ) ?: zeroAxis3250
        // Require evidence in BOTH eyes and a material gain before re-basing the
        // diagnostic FIL. If unsupported, theta=0 and make the failure visible.
        val axisAuthorized3250=bestAxis3250.odCoverage3250>=.25f &&
            bestAxis3250.oiCoverage3250>=.25f &&
            bestAxis3250.score3250>=zeroAxis3250.score3250+.03f
        val filSharedAxisDeg3250=if(axisAuthorized3250)bestAxis3250.angleDeg3250 else 0.0
        Log.i("PRECAL_FIL_SHARED_AXIS3250",
            "capture=$captureId odTheta=$filSharedAxisDeg3250 " +
            "oiTheta=${-filSharedAxisDeg3250} baselineOD=${zeroAxis3250.odCoverage3250} " +
            "baselineOI=${zeroAxis3250.oiCoverage3250} bestTheta=${bestAxis3250.angleDeg3250} " +
            "bestOD=${bestAxis3250.odCoverage3250} bestOI=${bestAxis3250.oiCoverage3250} " +
            "rebased=$axisAuthorized3250 source=PRECAL_FIT_BINARY " +
            "zCompensationReapplied=false opticalMetricsChanged=false")
        // Apply the same chosen Precal R0/R180 zero to ALL subsequent source-space
        // geometry. OI receives the opposite angular correction to OD.
        fun alignedSourcePoint3250(point3250:Point3250,right3250:Boolean):Point3250 {
            if(filSharedAxisDeg3250==0.0)return point3250
            val center3250=if(right3250)prior.right3250.center3250 else prior.left3250.center3250
            val a3250=Math.toRadians(if(right3250)filSharedAxisDeg3250 else -filSharedAxisDeg3250)
            val ca3250=kotlin.math.cos(a3250).toFloat()
            val sa3250=kotlin.math.sin(a3250).toFloat()
            val dx3250=point3250.x3250-center3250.x3250
            val dy3250=point3250.y3250-center3250.y3250
            return Point3250(center3250.x3250+dx3250*ca3250-dy3250*sa3250,
                center3250.y3250+dx3250*sa3250+dy3250*ca3250)
        }
        Log.i("PRECAL_AXIS_PATH3250",
            "capture=$captureId stage=SOURCE_REBASED odDeg=$filSharedAxisDeg3250 " +
            "oiDeg=${-filSharedAxisDeg3250} flowsTo=RADIAL_SEARCH,NEUTRAL_MASK,FINAL_MASK,FIL_OVERLAY " +
            "zUnchanged=true omaUnchanged=true")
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
            val odShape3250=prior.radialRight3250.map{it?.let { p3250 -> projected3250.map3250(alignedSourcePoint3250(p3250,true)) }}
            val oiShape3250=prior.radialLeft3250.map{it?.let { p3250 -> projected3250.map3250(alignedSourcePoint3250(p3250,false)) }}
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
        val timingAfterScaleSearch3250=System.nanoTime()
        Log.i("PRECAL_REG_TIMING3250",
            "capture=$captureId phase=SCALE_POSE_SEARCH ms=${(timingAfterScaleSearch3250-timingStart3250)/1_000_000}")
        val projection=winner3250.projection3250
        // One front, two protected FIL holes. Keep the visual audit separate
        // from the RGB matcher and all official geometry and measurements.
        if((ctx.applicationInfo.flags and
                android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0 &&
            photoFilOdMm3250!=null && photoFilOiMm3250!=null) {
            // Correct ONLY the mirrored virtual FIL holes around each fit center.
            // The observed full-front pixel mask always stays a single rigid object.
            val odHole3250=photoFilOdMm3250.ptsMm.map {
                sourceFilPixel3250(it,prior.right3250,"OD",filSharedAxisDeg3250)
            }
            val oiHole3250=photoFilOiMm3250.ptsMm.map {
                sourceFilPixel3250(it,prior.left3250,"OI",filSharedAxisDeg3250)
            }
            val sourceToFace3250:(Float,Float)->PointF={ x3250,y3250 ->
                val q3250=projection.map3250(Point3250(x3250,y3250))
                PointF(q3250.x3250,q3250.y3250)
            }
            val rgbCrop3250=if(colorPhoto3250!=null &&
                roi.left>=0 && roi.top>=0 &&
                roi.left+w<=colorPhoto3250.width &&
                roi.top+h<=colorPhoto3250.height)
                Bitmap.createBitmap(colorPhoto3250,roi.left,roi.top,w,h)
                else null
            try {
                PrecalFrontHoleMaskAudit3250.auditFaceScale3250(
                    ctx,captureId,odHole3250,oiHole3250,binary,veto,w,h,
                    PointF(target.x3250,target.y3250),
                    sourceToFace3250,projection.rimPxmm3250,rgbCrop3250,depth)
            }finally{rgbCrop3250?.recycle()}
            // Source/neutral Precal mask drawings disabled; Face comparisons and logs stay active.
        }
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
        // Referencia de entrada: mascara Precal sin patillas, normalizada una sola vez
        // contra las cruces/ejes FIL y proyectada al sistema RGB SIN pose por ojo.
        // Esta es la autoridad de R0/R180 para la auditoria; no un resultado del matcher.
        val neutralInputMask3250=ByteArray(w*h)
        for (i3250 in pixels.indices) {
            if ((pixels[i3250] and 255)<=127) continue
            val p3250=projection.map3250(Point3250(
                (i3250%source.width).toFloat(),(i3250/source.width).toFloat()))
            val x3250=p3250.x3250.roundToInt()
            val y3250=p3250.y3250.roundToInt()
            if(x3250 in 0 until w && y3250 in 0 until h)
                neutralInputMask3250[y3250*w+x3250]=(-1).toByte()
        }
        Log.i("PRECAL_R0_INPUT3250","capture=$captureId source=FIT_BINARY_PRECAL_NORMALIZED " +
            "posePerEyeApplied=false maskPixels=${neutralInputMask3250.count{it.toInt()!=0}} " +
            "axis=SOURCE_NORMALIZED_FIL_R0_R180")

        val poseOd3250=matchOd3250.pose3250
        val poseOi3250=matchOi3250.pose3250
        // OD y OI proponen poses independientes. El puente, en cambio,
        // pertenece a UNA UNICA geometria original: no se divide al publicar.
        val neutralOdCenter3250=projection.map3250(prior.right3250.center3250)
        val neutralOiCenter3250=projection.map3250(prior.left3250.center3250)
        val reconstruction3250=PrecalBilateralReconstruction3250.solve3250(
            neutralBridge3250=target,
            neutralOd3250=neutralOdCenter3250,
            neutralOi3250=neutralOiCenter3250,
            pupilOd3250=odLocal,
            pupilOi3250=oiLocal,
            odPose3250=poseOd3250,
            oiPose3250=poseOi3250,
            odWeight3250=matchOd3250.best3250.od3250.coverage3250,
            oiWeight3250=matchOi3250.best3250.oi3250.coverage3250,
            maxResidualPx3250=projection.rimPxmm3250*0.30f)
        // Sin recorte por ojo. Cada pixel observado del frente se transforma
        // una sola vez. La continuidad del puente queda preservada por construccion.
        val mask=ByteArray(w*h)
        for(i3250 in pixels.indices) {
            if((pixels[i3250] and 255)<=127)continue
            val src3250=Point3250((i3250%source.width).toFloat(),
                (i3250/source.width).toFloat())
            val p3250=projection.map3250(src3250)
            val q3250=reconstruction3250.map3250(p3250,target)
            val xx3250=q3250.x3250.roundToInt()
            val yy3250=q3250.y3250.roundToInt()
            if(xx3250 in 0 until w && yy3250 in 0 until h)
                mask[yy3250*w+xx3250]=(-1).toByte()
        }
        val timingAfterRaster3250=System.nanoTime()
        Log.i("PRECAL_REG_TIMING3250",
            "capture=$captureId phase=PROJECT_BILATERAL_MASK ms=${(timingAfterRaster3250-timingAfterScaleSearch3250)/1_000_000}")
        val accepted=matchOd3250.accepted3250 && !matchOd3250.boundary3250 &&
            matchOi3250.accepted3250 && !matchOi3250.boundary3250 &&
            reconstruction3250.compatible3250 &&
            mask.any{it.toInt()!=0}
        Log.i("PRECAL_BILATERAL_REBUILD3250",
            "capture=$captureId rigid=true source=UNCUT_PRECAL_FIT " +
            "odCandidate=(${poseOd3250.tx3250},${poseOd3250.ty3250},${poseOd3250.rotation3250}) " +
            "oiCandidate=(${poseOi3250.tx3250},${poseOi3250.ty3250},${poseOi3250.rotation3250}) " +
            "finalRotDeg=${reconstruction3250.rotationDeg3250} " +
            "relativeRotationErrorDeg=${reconstruction3250.relativeRotationErrorDeg3250} " +
            "sameRotationRequired=true fullBridgeRigid=true " +
            "bridgeFinal=${reconstruction3250.bridgePosition3250} " +
            "residualOdPx=${reconstruction3250.residualOdPx3250} " +
            "residualOiPx=${reconstruction3250.residualOiPx3250} " +
            "bridgeDisagreementPx=${reconstruction3250.bridgeDisagreementPx3250} " +
            "residualLimitPx=${projection.rimPxmm3250*0.30f} " +
            "compatible=${reconstruction3250.compatible3250} accepted=$accepted " +
            "metricsAuthorized=false")
        // Mantener auditoria numerica de pose/puente, sin 5+ PNG auxiliares.
        // Los unicos paneles FACE se exportan en PrecalGuidedEvidenceRenderer3250.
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
        // AUDITORIA FINAL: contorno FIL real en la FOTO RGB en color.
        // Se aplica la transformacion de pose efectiva al FIL ya Z-compensado.
        // No se modifica escala, pose, evidencia, autorizacion ni salida.
        // Legacy four FACE overlays disabled: no bitmap allocation, plot or PNG.
        // Keep measurement/pose calculations unchanged.
        if (false && photoFilOdMm3250!=null && photoFilOiMm3250!=null && colorPhoto3250!=null &&
            (ctx.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0) {
            runCatching {
                val result3250=colorPhoto3250.copy(Bitmap.Config.ARGB_8888,true)
                try {
                    val canvas3250=Canvas(result3250)
                    val paint3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color=Color.rgb(20,245,55)
                        style=Paint.Style.STROKE
                        strokeWidth=3f
                    }
                    fun plot3250(contour3250:FilContourBuilder3250.ContourMm3250,
                        fit3250:PrecalFrontalPrior3250.Fit3250,
                        pose3250:PrecalBinaryRadialPose3250.Pose3250,
                        anchor3250:Point3250, drawCanvas3250:Canvas=canvas3250, stage3250:Int=2,
                        eyeLabel3250:String):Int {
                        val pp3250=contour3250.ptsMm
                        if(pp3250.size<16)return 0
                        // FIT de Precal es la referencia FIL en el espacio fuente
                        // normalizado. El FIL se mantiene independiente del binario.
                        val a3250=fit3250.angleRad3250+
                            Math.toRadians(if(eyeLabel3250=="OD")filSharedAxisDeg3250 else -filSharedAxisDeg3250).toFloat()
                        val c3250=cos(a3250)
                        val si3250=sin(a3250)
                        val mm3250=prior.pxPerMm3250
                        val path3250=Path()
                        var r03250:PointF?=null
                        var r1803250:PointF?=null
                        val iR03250=0
                        val iR1803250=pp3250.size/2 // R0/R180 actual samples, not extrema in X
                        pp3250.forEachIndexed{idx3250,p3250->
                            // OI de pantalla izquierda ya procede de flipOdToOi3250.
                            // En esta auditoria se corrige la segunda inversion local
                            // para conservar su asimetria fisica frente a Precal.
                            // No altera la mascara ni la reconstruccion geometrica.
                            val xMm3250=if(eyeLabel3250=="OI") {
                                if(fit3250.mirrored3250) p3250.x else -p3250.x
                            } else {
                                if(fit3250.mirrored3250) -p3250.x else p3250.x
                            }
                            val yMm3250=-p3250.y // El FIL Face ya incluye Z; solo invertir eje Y para Bitmap.
                            val sx3250=fit3250.center3250.x3250+
                                (xMm3250*c3250-yMm3250*si3250)*mm3250
                            val sy3250=fit3250.center3250.y3250+
                                (xMm3250*si3250+yMm3250*c3250)*mm3250
                            val q3250=when(stage3250) {
                                0 -> Point3250(sx3250,sy3250)
                                1 -> projection.map3250(Point3250(sx3250,sy3250))
                                else -> reconstruction3250.map3250(
                                    projection.map3250(Point3250(sx3250,sy3250)),target)
                            }
                            val x3250=q3250.x3250+(if(stage3250==0)0 else roi.left)
                            val y3250=q3250.y3250+(if(stage3250==0)0 else roi.top)
                            if(idx3250==iR03250)r03250=PointF(x3250,y3250)
                            if(idx3250==iR1803250)r1803250=PointF(x3250,y3250)
                            if(idx3250==0)path3250.moveTo(x3250,y3250)
                            else path3250.lineTo(x3250,y3250)
                        }
                        path3250.close()
                        drawCanvas3250.drawPath(path3250,paint3250)
                        val mark3250=Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            style=Paint.Style.FILL
                            textSize=if(stage3250==0)20f else 29f
                            color=Color.YELLOW
                        }
                        fun marker3250(p3250:PointF?,name3250:String,color3250:Int) {
                            if(p3250==null)return
                            mark3250.color=color3250
                            drawCanvas3250.drawCircle(p3250.x,p3250.y,if(stage3250==0)5f else 8f,mark3250)
                            drawCanvas3250.drawText("$eyeLabel3250 $name3250",
                                p3250.x+12f,p3250.y-10f,mark3250)
                        }
                        marker3250(r03250,"R0",Color.YELLOW)
                        marker3250(r1803250,"R180",Color.CYAN)
                        Log.i("FACE_FIL_CARDINAL_TRACE3250",
                            "stage=$stage3250 eye=$eyeLabel3250 mirrored=${fit3250.mirrored3250} " +
                            "sourceFit=${fit3250.center3250} oiExtraXMirror=${eyeLabel3250=="OI"} " +
                            "R0=$r03250 R180=$r1803250 " +
                            "faceProjectionMirrorX=true geometryPoints=${pp3250.size}")
                        return pp3250.size
                    }
                    // Mostrar el FIL REAL en las dos etapas previas, sin mezclarlo con mascara.
                    // Precal source already validated: stop exporting this debug-only image.
                    if (false) {
                    val sourceOverlay3250=Bitmap.createBitmap(source.width,source.height,Bitmap.Config.ARGB_8888)
                    try {
                        val masked3250=IntArray(pixels.size){ index3250 ->
                            if((pixels[index3250] and 255)>127) Color.rgb(182,39,140) else Color.BLACK
                        }
                        sourceOverlay3250.setPixels(masked3250,0,source.width,0,0,source.width,source.height)
                        val c3250=Canvas(sourceOverlay3250)
                        plot3250(photoFilOdMm3250,prior.right3250,poseOd3250,odLocal,c3250,0,"OD")
                        plot3250(photoFilOiMm3250,prior.left3250,poseOi3250,oiLocal,c3250,0,"OI")
                        PrecalRigidRadialAudit3250.savePng(ctx,sourceOverlay3250,
                            "PRECAL_TRUE_FIL_SOURCE_${System.currentTimeMillis()}.png")
                    }finally { sourceOverlay3250.recycle() }
                    }
                    val neutralOverlay3250=colorPhoto3250.copy(Bitmap.Config.ARGB_8888,true)
                    try {
                        val c3250=Canvas(neutralOverlay3250)
                        plot3250(photoFilOdMm3250,prior.right3250,poseOd3250,odLocal,c3250,1,"OD")
                        plot3250(photoFilOiMm3250,prior.left3250,poseOi3250,oiLocal,c3250,1,"OI")
                        PrecalRigidRadialAudit3250.savePng(ctx,neutralOverlay3250,
                            "FACE_RGB_COLOR_FIL_BEFORE_POSE_${System.currentTimeMillis()}.png")
                    }finally { neutralOverlay3250.recycle() }
                    val odCount3250=plot3250(photoFilOdMm3250,prior.right3250,poseOd3250,odLocal,eyeLabel3250="OD")
                    val oiCount3250=plot3250(photoFilOiMm3250,prior.left3250,poseOi3250,oiLocal,eyeLabel3250="OI")
                    check(odCount3250>0&&oiCount3250>0)
                    PrecalRigidRadialAudit3250.savePng(ctx,result3250,
                        "FACE_RGB_COLOR_FIL_LAST_POSE_${System.currentTimeMillis()}.png")
                    Log.i("FACE_RGB_COLOR_FIL_LAST_POSE3250",
                        "saved=true odPoints=$odCount3250 oiPoints=$oiCount3250 " +
                        "fil=Z_COMPENSATED_REAL_FIL reference=PRECAL_NORMALIZED_FIT " +
                        "transform=PRECAL_PROJECT_PLUS_RIGID_BILATERAL_REBUILD " +
                        "radialFinalCorrectionApplied=false metricsAuthorized=false")
                }finally{result3250.recycle()}
            }.onFailure {
                Log.e("FACE_RGB_COLOR_FIL_LAST_POSE3250",
                    "saved=false reason=${it.message}",it)
            }
        }
        // Mismo FIL real en coordenadas ROI, transportado con el frente definitivo.
        // La polilinea es solo diagnostica, no alimenta ninguna medicion.
        fun filRoi3250(contour3250:FilContourBuilder3250.ContourMm3250?,
            fit3250:PrecalFrontalPrior3250.Fit3250,eye3250:String,
            finalPose3250:Boolean):List<PointF>? {
            if(contour3250==null || contour3250.ptsMm.size<16)return null
            val angle3250=fit3250.angleRad3250+
                Math.toRadians(if(eye3250=="OD")filSharedAxisDeg3250 else -filSharedAxisDeg3250).toFloat()
            val ca3250=cos(angle3250);val sa3250=sin(angle3250)
            return contour3250.ptsMm.map { p3250 ->
                val x3250=if(eye3250=="OI") {
                    if(fit3250.mirrored3250)p3250.x else -p3250.x
                }else if(fit3250.mirrored3250)-p3250.x else p3250.x
                val y3250=-p3250.y // Contorno FIL Face Z-compensado; no reaplicar filScaleY.
                val src3250=Point3250(
                    fit3250.center3250.x3250+
                        (x3250*ca3250-y3250*sa3250)*prior.pxPerMm3250,
                    fit3250.center3250.y3250+
                        (x3250*sa3250+y3250*ca3250)*prior.pxPerMm3250)
                val projected3250=projection.map3250(src3250)
                val rgb3250=if(finalPose3250)reconstruction3250.map3250(projected3250,target)
                    else projected3250
                PointF(rgb3250.x3250,rgb3250.y3250)
            }
        }
        Log.i("PRECAL_FIL_Z_ONCE3250",
            "capture=$captureId source=Z_COMPENSATED_FACE_FIL " +
            "priorFilScaleY=${prior.filScaleY3250} " +
            "additionalYScaleApplied=false rawOmaUnchanged=true")
        val realFilOdRoi3250=filRoi3250(photoFilOdMm3250,prior.right3250,"OD",true)
        val realFilOiRoi3250=filRoi3250(photoFilOiMm3250,prior.left3250,"OI",true)
        val neutralFilOdRoi3250=filRoi3250(photoFilOdMm3250,prior.right3250,"OD",false)
        val neutralFilOiRoi3250=filRoi3250(photoFilOiMm3250,prior.left3250,"OI",false)
        // Axis invariant: R0/R180 are the X axis of the Z-compensated FIL.
        // The full-front rigid reconstruction may rotate BOTH axes together,
        // but cannot introduce independent roll between OD and OI.
        fun axisAngle3250(points3250:List<PointF>?):Double? {
            if(points3250==null || points3250.size<16)return null
            val p03250=points3250[0]
            val p1803250=points3250[points3250.size/2]
            return Math.toDegrees(kotlin.math.atan2(
                (p1803250.y-p03250.y).toDouble(),
                (p1803250.x-p03250.x).toDouble()))
        }
        fun axisDelta3250(a3250:Double,b3250:Double):Double {
            var d3250=a3250-b3250
            while(d3250>180.0)d3250-=360.0
            while(d3250< -180.0)d3250+=360.0
            return d3250
        }
        val nOdAxis3250=axisAngle3250(neutralFilOdRoi3250)
        val nOiAxis3250=axisAngle3250(neutralFilOiRoi3250)
        val fOdAxis3250=axisAngle3250(realFilOdRoi3250)
        val fOiAxis3250=axisAngle3250(realFilOiRoi3250)
        if(nOdAxis3250!=null && nOiAxis3250!=null &&
            fOdAxis3250!=null && fOiAxis3250!=null) {
            val odRoll3250=axisDelta3250(fOdAxis3250,nOdAxis3250)
            val oiRoll3250=axisDelta3250(fOiAxis3250,nOiAxis3250)
            val drift3250=axisDelta3250(odRoll3250,oiRoll3250)
            val consistent3250=kotlin.math.abs(drift3250)<=0.05
            Log.i("PRECAL_FIL_R0_R180_AXIS3250",
                "capture=$captureId neutralOD=$nOdAxis3250 neutralOI=$nOiAxis3250 " +
                "finalOD=$fOdAxis3250 finalOI=$fOiAxis3250 " +
                "sharedRollOD=$odRoll3250 sharedRollOI=$oiRoll3250 " +
                "relativeAxisDriftDeg=$drift3250 consistent=$consistent3250 " +
                "source=Z_COMPENSATED_FIL noPerEyeRotationApplied=true diagnosticOnly=true")
            if(!consistent3250) Log.e("PRECAL_FIL_R0_R180_AXIS3250",
                "capture=$captureId INVALID_RELATIVE_AXIS_ROTATION; do_not_authorize_geometry")
        } else {
            Log.e("PRECAL_FIL_R0_R180_AXIS3250",
                "capture=$captureId MISSING_CARDINAL_AXIS; cannot_verify_rotation")
        }
        Log.i("PRECAL_FIL_STAGE_PAIR3250",
            "capture=$captureId neutral=PRECAL_PROJECTION_AND_NEUTRAL_FIL " +
            "final=RIGID_FRONT_AND_RIGID_FIL odPts=${realFilOdRoi3250?.size} " +
            "oiPts=${realFilOiRoi3250?.size} scalePxmm=${projection.rimPxmm3250}")
        // Prueba visual aislada: curva FIL real proyectada vs Face binario/LAB.
        // El barrido de escala solo informa coincidencia; no selecciona escala oficial.
        // Legacy Pistolet scale sweep disabled, including both PNGs.
        if (false && (ctx.applicationInfo.flags and
                android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0 &&
            colorPhoto3250!=null) {
            PrecalCurvePistoletVisualAudit3250.run(
                ctx=ctx,photo=colorPhoto3250,roi=roi,binary=binary,w=w,h=h,
                od=realFilOdRoi3250,oi=realFilOiRoi3250,
                pupilOd=PointF(odLocal.x3250,odLocal.y3250),
                pupilOi=PointF(oiLocal.x3250,oiLocal.y3250),
                captureId=captureId)
        }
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
        Log.i("PRECAL_REG_TIMING3250",
            "capture=$captureId phase=DEBUG_FIL_RENDER_AND_FRAME ms=${(System.nanoTime()-timingAfterRaster3250)/1_000_000} " +
            "totalMs=${(System.nanoTime()-timingStart3250)/1_000_000}")
        return PrecalGuidedEvidence3250.Frame3250(w,h,roi.left,roi.top,mask,
            PrecalGuidedEvidence3250.Pose3250(0f,0f,0f,
                projection.rimPxmm3250),
            accepted||debugProbe3250,!accepted&&!debugProbe3250,
            prior.referenceVersion3250,neutralInputMask3250,
            realFilOdRoi3250,realFilOiRoi3250,
            neutralFilOdRoi3250,neutralFilOiRoi3250)
    }
}
