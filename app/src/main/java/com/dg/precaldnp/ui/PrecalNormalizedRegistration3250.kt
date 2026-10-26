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
        val pivot=Point3250((odLocal.x3250+oiLocal.x3250)*.5f,(odLocal.y3250+oiLocal.y3250)*.5f)
        // Retain the existing experimental Z hypothesis, once and uniformly for the full front.
        // It is adimensional; it is NOT a vertex distance in mm.
        val delta=if(depth?.valid3250==true) abs(depth.bridgeZ3250-
            (depth.visualLeftIrisZ3250+depth.visualRightIrisZ3250)*.5f) else Float.NaN
        val z=if(delta.isFinite()&&delta>0f&&delta<.20f)1f+delta else 1f
        val projection=checkNotNull(PrecalBridgeProjection3250.build3250(bridge,prior.pxPerMm3250,
            odLocal,oiLocal,target,guess,z))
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
        val sourceOd=prior.radialRight3250.map{it?.let(projection::map3250)}
        val sourceOi=prior.radialLeft3250.map{it?.let(projection::map3250)}
        val match=PrecalBinaryRadialPose3250.audit3250(binary,veto,w,h,odLocal,oiLocal,
            sourceOd,sourceOi,projection.rimPxmm3250,matchHalfWidthMm3250=.3f,
            observedScanPpm3250=guess,
            txForPose3250={ty,roll ->
                val b=PrecalBinaryRadialPose3250.projectPoint3250(target,
                    PrecalBinaryRadialPose3250.Pose3250(0f,ty,roll),pivot)
                midlineXAt(b.y3250+roi.top)-roi.left-b.x3250
            })
        fun readMask(uri:String?):IntArray {
            val bmp=ctx.contentResolver.openInputStream(Uri.parse(checkNotNull(uri)))?.use{
                checkNotNull(BitmapFactory.decodeStream(it))}?:error("Precal sin binario observado")
            try {
                require(bmp.width==source.width&&bmp.height==source.height)
                return IntArray(bmp.width*bmp.height).also{bmp.getPixels(it,0,bmp.width,0,0,bmp.width,bmp.height)}
            }finally{bmp.recycle()}
        }
        val pixels=readMask(prior.fitBinaryUri3250)
        // Dibujos ANTES y DESPUES de la misma proyeccion/pose.
        // No modifica la pose que se acepta, la mascara oficial ni la salida Face.
        fun projectSourceMask3250(pose3250:PrecalBinaryRadialPose3250.Pose3250):ByteArray {
            val out3250=ByteArray(w*h)
            for(i in pixels.indices) {
                if((pixels[i] and 255)<=127)continue
                val p=projection.map3250(Point3250((i%source.width).toFloat(),(i/source.width).toFloat()))
                val q=PrecalBinaryRadialPose3250.projectPoint3250(p,pose3250,pivot)
                val x=q.x3250.roundToInt();val y=q.y3250.roundToInt()
                if(x in 0 until w&&y in 0 until h)out3250[y*w+x]=(-1).toByte()
            }
            return out3250
        }
        val mask=projectSourceMask3250(match.pose3250)
        val accepted=match.accepted3250&&!match.boundary3250&&mask.any{it.toInt()!=0}
        if((ctx.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0)runCatching {
            val bridgeFinal=PrecalBinaryRadialPose3250.projectPoint3250(target,match.pose3250,pivot)
            val midline3250:(Float)->Float = {y->midlineXAt(y+roi.top)-roi.left}
            val legend3250 = "Blanco=RGB Celeste=Precal Verde=coincidencia Amarillo=pupilas Azul=midline"
            val reference3250 = "Rojo=pivote Naranja=puente objetivo Magenta=puente proyectado"
            val initialMask3250=projectSourceMask3250(PrecalBinaryRadialPose3250.Pose3250())
            PrecalNormalizedAxesRenderer3250.saveFace3250(
                ctx,binary,initialMask3250,w,h,odLocal,oiLocal,target,midline3250,
                listOf("INICIAL antes de buscar pose | accepted=$accepted",legend3250,reference3250,
                    "X/Y=0 roll=0 Z=$z pxmm=${projection.rimPxmm3250}"),
                stage3250="BEFORE",pivot3250=pivot,target3250=target
            )
            PrecalNormalizedAxesRenderer3250.saveFace3250(
                ctx,binary,mask,w,h,odLocal,oiLocal,bridgeFinal,midline3250,
                listOf("FINAL despues de buscar pose | accepted=$accepted",legend3250,reference3250,
                    "X=${match.pose3250.tx3250} Y=${match.pose3250.ty3250} " +
                        "roll=${match.pose3250.rotation3250} Z=$z pxmm=${projection.rimPxmm3250}"),
                stage3250="AFTER",pivot3250=pivot,target3250=target
            )
            Log.i("PRECAL_NORMALIZED_RGB3250",
                "dumpSaved=true stages=BEFORE,AFTER pivot=$pivot targetBridge=$target " +
                    "finalBridge=$bridgeFinal deltaBridgePx=(" +
                    "${bridgeFinal.x3250-target.x3250},${bridgeFinal.y3250-target.y3250})")
        }.onFailure{Log.w("PRECAL_NORMALIZED_RGB3250","dumpFailed=${it.message}",it)}
        Log.i("PRECAL_NORMALIZED_RGB3250","accepted=$accepted "+
            "sourceAxes=FIL_NORMALIZED x=BRIDGE_HALF_MIDLINE "+
            "bridgeMm=${prior.bridgeGapMm3250} sourcePxmm=${prior.pxPerMm3250} "+
            "guess=$guess zFactor=$z projectionPxmm=${projection.rimPxmm3250} "+
            "tx=${match.pose3250.tx3250} ty=${match.pose3250.ty3250} roll=${match.pose3250.rotation3250} "+
            "odCoverage=${match.best3250.od3250.coverage3250} oiCoverage=${match.best3250.oi3250.coverage3250} "+
            "geometry=ONE_FRONT_RIGID source=OBSERVED_PRECAL_RGB filRasterized=false")
        return PrecalGuidedEvidence3250.Frame3250(w,h,roi.left,roi.top,mask,
            PrecalGuidedEvidence3250.Pose3250(match.pose3250.tx3250,match.pose3250.ty3250,
                match.pose3250.rotation3250,projection.rimPxmm3250),accepted,!accepted,prior.referenceVersion3250)
    }
}
