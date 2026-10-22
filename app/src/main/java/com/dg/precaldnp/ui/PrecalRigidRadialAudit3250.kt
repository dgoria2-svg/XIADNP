package com.dg.precaldnp.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.*
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.dg.precaldnp.model.PrecalFrontalPrior3250
import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import com.dg.precaldnp.vision.PrecalFrontProjection3250
import com.dg.precaldnp.vision.PrecalPupilRigidFit3250
import com.dg.precaldnp.vision.PrecalBilateralRigidFit3250
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.*

/** One whole-front pose. Source/DNP evidence stays at its actual pixel coordinates. */
object PrecalRigidRadialAudit3250 {
    private const val TAG="PRECAL_BILATERAL3250"
    private const val HEADER=150
    private fun f(x:Float)=String.format(Locale.US,"%.3f",x)

    fun save3250(ctx:Context,binary:ByteArray,w:Int,h:Int,source:Bitmap,prior:PrecalFrontalPrior3250,
                 od:Point3250,oi:Point3250,guess:Float,roi:Rect,
                 faceDepth3250: com.dg.precaldnp.vision.FaceDepthAudit3250? = null,
                 poseRadialVeto3250: ByteArray? = null,
                 onRegistered3250:(com.dg.precaldnp.vision.PrecalGuidedEvidence3250.Frame3250)->Unit = {},
                 saveDiagnosticImages3250:Boolean = true) {
        require(w>0&&h>0&&w.toLong()*h==binary.size.toLong())
        val left=checkNotNull(prior.crossLeft3250){"new_precal_capture_requires_cross_reference"}
        val right=checkNotNull(prior.crossRight3250){"new_precal_capture_requires_cross_reference"}
        require(prior.referenceVersion3250=="CROSS65_BILATERAL_V1"&&prior.radialLeft3250.size==800&&prior.radialRight3250.size==800)
        // Esta correccion ocurre SOLO tras FaceLandmarker del still facial.
        // No participa en la calibracion/captura Precal sobre la hoja A4.
        val meanIrisZ3250 = faceDepth3250?.let {
            (it.visualLeftIrisZ3250 + it.visualRightIrisZ3250) / 2f
        }
        val depthDelta3250 = if (faceDepth3250?.valid3250 == true && meanIrisZ3250 != null)
            kotlin.math.abs(faceDepth3250.bridgeZ3250 - meanIrisZ3250)
        else Float.NaN
        val depthValid3250 = depthDelta3250.isFinite() && depthDelta3250 > 0f && depthDelta3250 < .20f
        val divisor3250 = if (depthValid3250) 1f + depthDelta3250 else 1.025f
        val scale=PrecalPupilRigidFit3250.correctedGuess3250(guess,divisor3250)
        Log.d(TAG,"PRECAL_Z_SCALE3250 source=${if(depthValid3250) "FACE_STILL_Z_EXPERIMENTAL" else "FIXED_FALLBACK"} " +
            "deltaZ=$depthDelta3250 divisor=$divisor3250 guess=$guess correctedPxmm=$scale " +
            "metricDepthMm=false templateCalibrationUntouched=true")
        // Auditoría contrafactual: no cambia la escala ni la pose activas.
        val scaleMultiplyZ3250 = guess * divisor3250
        val pupilDistancePx3250 = hypot(od.x3250 - oi.x3250, od.y3250 - oi.y3250)
        val fixedBridgePxExample3250 = 18f * guess // escenario de referencia, NO pared observada
        fun mmAt3250(px3250: Float, ppm3250: Float): Float =
            if (ppm3250.isFinite() && ppm3250 > 0f) px3250 / ppm3250 else Float.NaN
        Log.d(TAG, "PRECAL_Z_DIRECTION_AUDIT3250 " +
            "activeMode=DIVIDE_Z noBehaviorChange=true " +
            "pupilDistancePx=$pupilDistancePx3250 guessPxmm=$guess " +
            "zFactor=$divisor3250 deltaZ=$depthDelta3250 " +
            "dividePxmm=$scale neutralPxmm=$guess multiplyPxmm=$scaleMultiplyZ3250 " +
            "source=FACE_STILL hypothesesOnly=true")
        Log.d(TAG, "PRECAL_Z_FIXED_PIXELS_AUDIT3250 " +
            "exampleOnly=true observedBridgePx=false " +
            "exampleBridgePx=$fixedBridgePxExample3250 " +
            "bridgeMmDivide=${mmAt3250(fixedBridgePxExample3250,scale)} " +
            "bridgeMmNeutral=${mmAt3250(fixedBridgePxExample3250,guess)} " +
            "bridgeMmMultiply=${mmAt3250(fixedBridgePxExample3250,scaleMultiplyZ3250)} " +
            "note=same_pixel_walls_only")
        val tr=checkNotNull(PrecalFrontProjection3250.build3250(left,right,prior.pxPerMm3250,od,oi,scale))
        val center=Point3250((od.x3250+oi.x3250)/2-roi.left,(od.y3250+oi.y3250)/2-roi.top)
        val pupils=listOf(Point3250(od.x3250-roi.left,od.y3250-roi.top),Point3250(oi.x3250-roi.left,oi.y3250-roi.top))
        val sourcePixels=IntArray(source.width*source.height)
        val fitSource=prior.fitBinaryUri3250?.let { uri ->
            ctx.contentResolver.openInputStream(android.net.Uri.parse(uri))?.use {BitmapFactory.decodeStream(it)}
        }?:error("source_front_fit_mask_missing")
        try {
            require(fitSource.width==source.width&&fitSource.height==source.height)
            fitSource.getPixels(sourcePixels,0,source.width,0,0,source.width,source.height)
        }finally{fitSource.recycle()}
        // Two distinct sources. The old full projected mask is authoritative
        // for cyan pixels/polylines. The narrow +/-0.3mm radial mask ONLY
        // supplies pose-fit samples and MUST NOT be used by fitRender.
        val poseSourcePixels3250=prior.poseFitBinaryUri3250?.let { uri3250 ->
            ctx.contentResolver.openInputStream(android.net.Uri.parse(uri3250))?.use {
                BitmapFactory.decodeStream(it)
            }?.let { poseBitmap3250 ->
                try {
                    require(poseBitmap3250.width==source.width &&
                            poseBitmap3250.height==source.height) {
                        "precal_pose_mask_shape_mismatch"
                    }
                    IntArray(sourcePixels.size).also { destination3250 ->
                        poseBitmap3250.getPixels(destination3250,0,source.width,
                            0,0,source.width,source.height)
                    }
                } finally { poseBitmap3250.recycle() }
            }
        } ?: sourcePixels
        val tracingSourceNz3250=sourcePixels.count { (it and 255)>127 }
        val poseSourceNz3250=poseSourcePixels3250.count { (it and 255)>127 }
        Log.d(TAG, "PRECAL_POSE_SOURCE_SPLIT3250 " +
            "tracingNZ=$tracingSourceNz3250 poseNZ=$poseSourceNz3250 " +
            "poseOnlyMask=${poseSourcePixels3250 !== sourcePixels} " +
            "tracingSource=LEGACY_RADIAL_4MM_AND_BRIDGE " +
            "poseSource=OBSERVED_RADIAL_0_3MM " +
            "projectedFromTracing=true projectedFromPose=false")
        val lPoints=prior.radialLeft3250.filterNotNull();val rPoints=prior.radialRight3250.filterNotNull()
        require(lPoints.size>=280&&rPoints.size>=280)

        // MATCH RADIAL BINARIO PRE-POLILINEA (sin IrisRadialHole / findContours).
        // Las cruces estan a 65mm deliberadamente: GUESS = distancia pupilas/65
        // permite alinear ambas cruces con AMBAS pupilas simultaneamente.
        // GUESS/Z no lo permite: ese factor se evalua aparte, sin mover origen.
        var crossAnchoredForPose3250 = false
        val normalizedBinaryRadial3250 = runCatching {
            val neutralTransform3250 = checkNotNull(
                PrecalFrontProjection3250.build3250(
                    left, right, prior.pxPerMm3250, od, oi, guess
                )
            )
            fun localProjected3250(p3250: Point3250?): Point3250? =
                p3250?.let { q3250 ->
                    neutralTransform3250.map3250(q3250).let { mapped3250 ->
                        Point3250(mapped3250.x3250-roi.left,
                            mapped3250.y3250-roi.top)
                    }
                }
            // La fuente es el contorno radial SELECCIONADO del binario Precal,
            // 800 direcciones indexadas desde sus cruces, NULL = hueco real.
            val projectedSourceOd3250 = prior.radialRight3250.map(::localProjected3250)
            val projectedSourceOi3250 = prior.radialLeft3250.map(::localProjected3250)
            val mmBetweenCrosses3250 = hypot(
                right.x3250-left.x3250, right.y3250-left.y3250
            ) / prior.pxPerMm3250
            val measuredPupilDistance3250 = hypot(
                od.x3250-oi.x3250, od.y3250-oi.y3250
            )
            val nominalOd3250 = localProjected3250(right)!!
            val nominalOi3250 = localProjected3250(left)!!
            val crossOdError3250 = hypot(
                nominalOd3250.x3250-pupils[0].x3250,
                nominalOd3250.y3250-pupils[0].y3250
            )
            val crossOiError3250 = hypot(
                nominalOi3250.x3250-pupils[1].x3250,
                nominalOi3250.y3250-pupils[1].y3250
            )
            val crossSepGuessPx3250 = mmBetweenCrosses3250*guess
            val crossSepDivideZPx3250 = mmBetweenCrosses3250*scale
            crossAnchoredForPose3250 =
                abs(mmBetweenCrosses3250-65f)<.05f &&
                crossOdError3250<.5f && crossOiError3250<.5f
            Log.d(TAG,"PRECAL_CROSS65_PUPIL_ALIGNMENT3250 " +
                "sourceCrossMm=$mmBetweenCrosses3250 reference=65 " +
                "pupilSepPx=$measuredPupilDistance3250 " +
                "crossSepGuessPx=$crossSepGuessPx3250 " +
                "crossSepDivideZPx=$crossSepDivideZPx3250 " +
                "odErrorGuessPx=$crossOdError3250 " +
                "oiErrorGuessPx=$crossOiError3250 " +
                "crossAnchored=$crossAnchoredForPose3250 " +
                "normalization=PROJECT_SOURCE_800_FROM_CROSSES_THEN_RECAST_FROM_PUPILS " +
                "scaleAuthority=false")

            val matched3250 =
                com.dg.precaldnp.vision.PrecalBinaryRadialPose3250.audit3250(
                    observedBinary3250=binary,
                    veto3250=poseRadialVeto3250,
                    w3250=w,h3250=h,
                    pupilOd3250=pupils[0],
                    pupilOi3250=pupils[1],
                    sourceOdProjected3250=projectedSourceOd3250,
                    sourceOiProjected3250=projectedSourceOi3250,
                    ppm3250=guess
                )
            val baseline3250=matched3250.initial3250
            val proposal3250=matched3250.best3250
            Log.d(TAG,"PRECAL_BINARY_RADIAL_MATCH3250 " +
                "stage=BEFORE_POLYLINES originFace=PUPILS originSource=CROSSES_65MM " +
                "normalizedAt=GUESS noFindContours=true noMultihit=true " +
                "poseX=${matched3250.pose3250.tx3250} " +
                "poseY=${matched3250.pose3250.ty3250} " +
                "poseRoll=${matched3250.pose3250.rotation3250} " +
                "baselineOD=${baseline3250.od3250.coverage3250} " +
                "baselineOI=${baseline3250.oi3250.coverage3250} " +
                "candidateOD=${proposal3250.od3250.coverage3250} " +
                "candidateOI=${proposal3250.oi3250.coverage3250} " +
                "bottomOD=${proposal3250.od3250.bottomCoverage3250} " +
                "bottomOI=${proposal3250.oi3250.bottomCoverage3250} " +
                "topOD=${proposal3250.od3250.topCoverage3250} " +
                "topOI=${proposal3250.oi3250.topCoverage3250} " +
                "runsOD=${proposal3250.od3250.acceptedRuns3250} " +
                "runsOI=${proposal3250.oi3250.acceptedRuns3250} " +
                "matchedOD=${proposal3250.od3250.matchedRays3250} " +
                "matchedOI=${proposal3250.oi3250.matchedRays3250} " +
                "radialErrorODPx=${proposal3250.od3250.meanErrorPx3250} " +
                "radialErrorOIPx=${proposal3250.oi3250.meanErrorPx3250} " +
                "scoreBefore=${baseline3250.balancedScore3250} " +
                "scoreAfter=${proposal3250.balancedScore3250} " +
                "rawNZ=${matched3250.rawPixels3250} " +
                "anatomyExcluded=${matched3250.excludedPixels3250} " +
                "accepted=${matched3250.accepted3250} " +
                "boundary=${matched3250.boundary3250} " +
                "evaluated=${matched3250.considered3250} " +
                "feedsOfficialPose=pending_gate affectsV9V10=via_selection_band_only")

            val stamp3250=System.currentTimeMillis()
            for(label3250 in listOf("BEFORE","AFTER")) {
                val pose3250 = if(label3250=="BEFORE")
                    com.dg.precaldnp.vision.PrecalBinaryRadialPose3250.Pose3250()
                    else matched3250.pose3250
                val probe3250=if(label3250=="BEFORE")
                    baseline3250 else proposal3250
                val body3250=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                try {
                    val colors3250=IntArray(w*h) { k3250 ->
                        when {
                            poseRadialVeto3250?.getOrNull(k3250)?.toInt() != 0 &&
                                poseRadialVeto3250 != null -> Color.rgb(55,20,28)
                            binary[k3250].toInt()!=0 -> Color.WHITE
                            else -> Color.BLACK
                        }
                    }
                    body3250.setPixels(colors3250,0,w,0,0,w,h)
                    val c3250=Canvas(body3250)
                    val p3250=Paint().apply {
                        isAntiAlias=false
                        style=Paint.Style.FILL
                        strokeWidth=1f
                    }
                    fun drawEye3250(
                        source3250:List<Point3250?>,
                        pupil3250:Point3250,
                        matches3250:com.dg.precaldnp.vision.PrecalBinaryRadialPose3250.EyeProfile3250
                    ) {
                        p3250.color=Color.CYAN
                        val projected3250 =
                            com.dg.precaldnp.vision.PrecalBinaryRadialPose3250.projected3250(
                                source3250,pose3250,center
                            )
                        for(q3250 in projected3250) if(q3250!=null)
                            c3250.drawPoint(q3250.x3250,q3250.y3250,p3250)
                        for(ray3250 in 0 until com.dg.precaldnp.vision.PrecalBinaryRadialPose3250.RAYS3250) {
                            if(!matches3250.continuous3250[ray3250])continue
                            val radius3250=matches3250.matchedRadii3250[ray3250]
                            if(!radius3250.isFinite())continue
                            val angle3250=2.0*PI*ray3250/
                                com.dg.precaldnp.vision.PrecalBinaryRadialPose3250.RAYS3250
                            p3250.color=Color.rgb(80,255,120)
                            c3250.drawCircle(
                                pupil3250.x3250+radius3250*cos(angle3250).toFloat(),
                                pupil3250.y3250+radius3250*sin(angle3250).toFloat(),
                                1.2f,p3250)
                        }
                        p3250.color=Color.MAGENTA
                        c3250.drawCircle(pupil3250.x3250,pupil3250.y3250,5f,p3250)
                    }
                    drawEye3250(projectedSourceOd3250,pupils[0],probe3250.od3250)
                    drawEye3250(projectedSourceOi3250,pupils[1],probe3250.oi3250)
                    savePanel(ctx,body3250,
                        "PRECAL_BINARY_RADIAL_${label3250}_$stamp3250.png",listOf(
                        "CRUCES 65mm -> PUPILAS | PRE POLILINEAS | GUESS ${f(guess)} | $label3250",
                        "Blanco FaceCapture | Celeste Precal | Verde radios en serie | Magenta pupilas",
                        "Rojo oscuro veto ojo/ceja SOLO auditoria | Z no aplica a origen",
                        "OD=${f(probe3250.od3250.coverage3250)} OI=${f(probe3250.oi3250.coverage3250)} " +
                            "BOT OD=${f(probe3250.od3250.bottomCoverage3250)} OI=${f(probe3250.oi3250.bottomCoverage3250)}",
                        "Tx=${f(pose3250.tx3250)} Ty=${f(pose3250.ty3250)} " +
                            "roll=${f(pose3250.rotation3250)} accepted=${matched3250.accepted3250} " +
                            "boundary=${matched3250.boundary3250}"
                    ))
                } finally {body3250.recycle()}
            }
            matched3250
        }.onFailure { error3250 ->
            Log.w(TAG,"PRECAL_BINARY_RADIAL_MATCH3250 failed=${error3250.message} " +
                "fallbackToLegacy=true officialUnchanged=true",error3250)
        }.getOrNull()

        // La prueba binaria radial esta terminada ANTES de findContours.
        // Comprobaciones bilaterales estrictas: ambas paredes inferiores,
        // continuidad real y error radial bajo. Si falla, volvemos EXACTAMENTE
        // a la pose bilateral previa sin alterar su proyeccion ni su escala.
        val radialPoseAcceptedForBand3250 = normalizedBinaryRadial3250?.takeIf { candidate3250 ->
            val proposal3250 = candidate3250.best3250
            val origin3250 = candidate3250.initial3250
            val od3250 = proposal3250.od3250
            val oi3250 = proposal3250.oi3250
            crossAnchoredForPose3250 &&
                candidate3250.accepted3250 && !candidate3250.boundary3250 &&
                proposal3250.balancedScore3250 >= origin3250.balancedScore3250 + .07f &&
                od3250.coverage3250 >= .30f && oi3250.coverage3250 >= .30f &&
                od3250.bottomCoverage3250 >= .30f && oi3250.bottomCoverage3250 >= .30f &&
                od3250.matchedRays3250 >= 180 && oi3250.matchedRays3250 >= 180 &&
                od3250.meanErrorPx3250.isFinite() && od3250.meanErrorPx3250 <= 2.5f &&
                oi3250.meanErrorPx3250.isFinite() && oi3250.meanErrorPx3250 <= 2.5f
        }
        Log.d(TAG, "PRECAL_BINARY_RADIAL_GATE3250 " +
            "selected=${radialPoseAcceptedForBand3250 != null} " +
            "crossAnchored=$crossAnchoredForPose3250 " +
            "accepted=${normalizedBinaryRadial3250?.accepted3250} " +
            "odCoverage=${normalizedBinaryRadial3250?.best3250?.od3250?.coverage3250} " +
            "oiCoverage=${normalizedBinaryRadial3250?.best3250?.oi3250?.coverage3250} " +
            "bottomOD=${normalizedBinaryRadial3250?.best3250?.od3250?.bottomCoverage3250} " +
            "bottomOI=${normalizedBinaryRadial3250?.best3250?.oi3250?.bottomCoverage3250} " +
            "fallback=EXISTING_BILATERAL_GUESS_DIVIDE_Z " +
            "stage=BEFORE_POLYLINES")

        val bridgeL=lPoints.maxOf{it.x3250};val bridgeR=rPoints.minOf{it.x3250}
        // Referencia geométrica Precal: hueco entre extremos nasales de sus radios.
        // No confundir con distancia detectada de paredes en la fotografía facial.
        val sourceBridgeGapPx3250 = bridgeR - bridgeL
        val sourceBridgeGapMm3250 = sourceBridgeGapPx3250 / prior.pxPerMm3250
        Log.d(TAG, "PRECAL_Z_BRIDGE_PROJECTION_AUDIT3250 " +
            "sourceBridgeGapPx=$sourceBridgeGapPx3250 sourceBridgeGapMm=$sourceBridgeGapMm3250 " +
            "expectedFacePxDivide=${sourceBridgeGapMm3250 * scale} " +
            "expectedFacePxNeutral=${sourceBridgeGapMm3250 * guess} " +
            "expectedFacePxMultiply=${sourceBridgeGapMm3250 * scaleMultiplyZ3250} " +
            "observedFaceBridgePx=NOT_AVAILABLE here; independent_walls_required=true")
        val mid=(left.x3250+right.x3250)/2
        val minY=(lPoints+rPoints).minOf{it.y3250};val maxY=(lPoints+rPoints).maxOf{it.y3250}
        fun buildPoseSamples3250(maskPixels3250:IntArray):List<PrecalBilateralRigidFit3250.Sample3250> {
            val buckets3250=List(3){LinkedHashMap<Long,PrecalBilateralRigidFit3250.Sample3250>()}
            for(i in maskPixels3250.indices)if((maskPixels3250[i] and 255)>127) {
                val x=(i%source.width).toFloat();val y=(i/source.width).toFloat()
                val region=if(x in bridgeL..bridgeR)2 else if(x<mid)1 else 0 // INTERNAL -> FRONTAL once
                val q=tr.map3250(Point3250(x,y));val p=Point3250(q.x3250-roi.left,q.y3250-roi.top)
                val key=(floor(p.x3250/1.5f).toInt().toLong() shl 32) xor
                    (floor(p.y3250/1.5f).toInt().toLong() and 0xffffffffL)
                val weight=if(region!=2&&y<minY+.25f*(maxY-minY)).2f else 1f
                buckets3250[region].putIfAbsent(key,
                    PrecalBilateralRigidFit3250.Sample3250(p,region,weight))
            }
            return buckets3250.flatMapIndexed { region,bucket ->
                val points=bucket.values.toList()
                val n=min(points.size,if(region==2)200 else 500)
                if(n==0)emptyList()else List(n){points[it*points.size/n]}
            }
        }
        val samplesTight3250=buildPoseSamples3250(poseSourcePixels3250)
        val fitTight3250=PrecalBilateralRigidFit3250.fit3250(
            samplesTight3250,center,binary,w,h,scale)
        // A tight pose with insufficient bilateral support must NOT disable
        // the historical projected tracing path. Restore the old fit only
        // when necessary; NEVER use tight pixels for tracing.
        val fallbackPose3250=(poseSourcePixels3250 !== sourcePixels) &&
            (!fitTight3250.available3250 || fitTight3250.boundary3250)
        val samples=if(fallbackPose3250)buildPoseSamples3250(sourcePixels)
            else samplesTight3250
        val fit=if(fallbackPose3250)
            PrecalBilateralRigidFit3250.fit3250(samples,center,binary,w,h,scale)
            else fitTight3250
        Log.d(TAG,"PRECAL_POSE_SAMPLE_AUTHORITY3250 " +
            "sampleMask=${if(fallbackPose3250) "LEGACY_4MM_FALLBACK" else "RADIAL_03MM"} " +
            "tightSamples=${samplesTight3250.size} usedSamples=${samples.size} " +
            "tightAvailable=${fitTight3250.available3250} " +
            "tightBoundary=${fitTight3250.boundary3250} " +
            "effectiveAvailable=${fit.available3250} " +
            "effectiveBoundary=${fit.boundary3250} " +
            "tracingMaskUnchanged=true")

        // Segunda pose experimental: continuidad de la pared observada, sin Precal guiado.
        // Conserva el anclaje nominal en pupilas, el mismo frontal rigido y el giro +/-5.
        // NO reemplaza fit.pose ni alimenta el radial hasta validacion visual.
        val continuityAudit3250=runCatching {
            val odCurve3250=rPoints.map { q3250->
                val p3250=tr.map3250(q3250)
                Point3250(p3250.x3250-roi.left,p3250.y3250-roi.top)
            }
            val oiCurve3250=lPoints.map { q3250->
                val p3250=tr.map3250(q3250)
                Point3250(p3250.x3250-roi.left,p3250.y3250-roi.top)
            }
            val continuous3250=com.dg.precaldnp.vision.PrecalContinuousPoseAudit3250.audit3250(
                binary,w,h,pupils[0],pupils[1],odCurve3250,oiCurve3250,
                center,fit.pose3250,scale)
            Log.d(TAG,"PRECAL_CONTINUITY_POSE3250 " +
                "anchor=PUPILS source=DNP_OBSERVED_ONLY noProjectedPixels=true " +
                "officialUnchanged=true zMode=DIVIDE_Z scalePxmm=$scale " +
                "baselineRot=${fit.pose3250.rotationDeg3250} " +
                "candidateRot=${continuous3250.pose3250.rotationDeg3250} " +
                "deltaX=${continuous3250.pose3250.txPx3250-fit.pose3250.txPx3250} " +
                "deltaY=${continuous3250.pose3250.tyPx3250-fit.pose3250.tyPx3250} " +
                "beforeScore=${continuous3250.before3250.score3250} " +
                "afterScore=${continuous3250.after3250.score3250} " +
                "beforeOD=${continuous3250.before3250.od3250} " +
                "beforeOI=${continuous3250.before3250.oi3250} " +
                "afterOD=${continuous3250.after3250.od3250} " +
                "afterOI=${continuous3250.after3250.oi3250} " +
                "runsOD=${continuous3250.after3250.odRuns3250} " +
                "runsOI=${continuous3250.after3250.oiRuns3250} " +
                "rawPixels=${continuous3250.evidence3250.originalPixels3250} " +
                "keptPixels=${continuous3250.evidence3250.keptPixels3250} " +
                "excludedEyePixels=${continuous3250.evidence3250.excludedEyePixels3250} " +
                "candidateAccepted=${continuous3250.accepted3250} " +
                "evaluated=${continuous3250.evaluated3250}")
            // Dibujo reproducible: blanco = DNP observado CONTINUO fuera de ojos,
            // naranja = frontal activo, celeste = pose candidata; misma escala.
            val bmp3250=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
            try {
                val px3250=IntArray(w*h){idx3250->
                    if(continuous3250.evidence3250.binary3250[idx3250].toInt()!=0)
                        Color.WHITE else Color.BLACK
                }
                bmp3250.setPixels(px3250,0,w,0,0,w,h)
                val c3250=Canvas(bmp3250)
                val paint3250=Paint().apply{isAntiAlias=false;strokeWidth=1f}
                fun drawPose3250(pose3250:PrecalBilateralRigidFit3250.Pose3250,color3250:Int) {
                    paint3250.color=color3250
                    for(poly3250 in listOf(odCurve3250,oiCurve3250)) {
                        for(index3250 in poly3250.indices step 2){
                            val q3250=pose3250.map3250(poly3250[index3250])
                            if(q3250.x3250>=0f&&q3250.y3250>=0f&&q3250.x3250<w&&q3250.y3250<h)
                                c3250.drawPoint(q3250.x3250,q3250.y3250,paint3250)
                        }
                    }
                }
                drawPose3250(fit.pose3250,Color.rgb(255,135,25))
                drawPose3250(continuous3250.pose3250,Color.CYAN)
                paint3250.color=Color.MAGENTA
                for(p3250 in pupils){
                    c3250.drawCircle(p3250.x3250,p3250.y3250,4f,paint3250)
                }
                savePanel(ctx,bmp3250,"PRECAL_CONTINUITY_POSE_${System.currentTimeMillis()}.png",listOf(
                    "PUPIL-ANCHORED CONTINUITY | solo auditoria | Z GUESS/divisor",
                    "Blanco DNP continuo | Naranja pose actual | Celeste candidata | Magenta pupilas",
                    "Score antes=${f(continuous3250.before3250.score3250)} despues=${f(continuous3250.after3250.score3250)}",
                    "OD=${f(continuous3250.after3250.od3250)} OI=${f(continuous3250.after3250.oi3250)} giro=${f(continuous3250.pose3250.rotationDeg3250)}",
                    "Propuesta aceptable=${continuous3250.accepted3250} | NO ALIMENTA RADIAL"
                ))
            } finally {bmp3250.recycle()}
            continuous3250
        }.onFailure{Log.w(TAG,"PRECAL_CONTINUITY_POSE3250 failed=${it.message}",it)}.getOrNull()

        val stamp=System.currentTimeMillis()
        fun point(p:Point3250?)=p?.let{JSONArray().put(it.x3250.toDouble()).put(it.y3250.toDouble())}?:JSONObject.NULL
        fun probeJson(probe:PrecalBilateralRigidFit3250.Probe3250)=JSONObject().put("costPx",probe.costPx3250.toDouble())
            .put("supportOD_OI_bridge",JSONArray(probe.support3250)).put("contacts",JSONArray().also{rows->
                probe.contacts3250.forEach { contact ->rows.put(JSONObject().put("expected",point(contact.expected3250))
                    .put("observed",point(contact.observed3250)).put("region",contact.region3250)
                    .put("distancePx",if(contact.distancePx3250.isFinite())contact.distancePx3250.toDouble()else JSONObject.NULL)) }
            })
        // Una sola pose de todo el frente. Seleccion radial si esta certificada;
        // la bilateral de siempre queda como fallback sin cambios.
        val activeRadialPose3250 = radialPoseAcceptedForBand3250?.let {
            PrecalBilateralRigidFit3250.Pose3250(
                center,
                it.pose3250.tx3250,
                it.pose3250.ty3250,
                it.pose3250.rotation3250
            )
        }
        val activePose3250 = activeRadialPose3250 ?: fit.pose3250
        val activeScale3250 = if (activeRadialPose3250 != null) guess else scale
        val activeTransform3250 = if (activeRadialPose3250 != null)
            checkNotNull(PrecalFrontProjection3250.build3250(
                left,right,prior.pxPerMm3250,od,oi,guess
            )) else tr
        val activePoseSource3250 = if (activeRadialPose3250 != null)
            "BINARY_RADIAL_PRE_POLYLINE_GUESS_CROSS65" else "BILATERAL_LEGACY_GUESS_DIVIDE_Z"
        val activeAvailable3250 = activeRadialPose3250 != null ||
            (fit.available3250 && !fit.boundary3250)
        Log.d(TAG, "PRECAL_POSE_AUTHORITY3250 " +
            "source=$activePoseSource3250 " +
            "tx=${activePose3250.txPx3250} ty=${activePose3250.tyPx3250} " +
            "rotation=${activePose3250.rotationDeg3250} " +
            "pxmmProjection=$activeScale3250 " +
            "available=$activeAvailable3250 " +
            "fallbackOriginalPose=${activeRadialPose3250 == null} " +
            "cross65Aligned=$crossAnchoredForPose3250 " +
            "feedsPreRadialSelectionBand=$activeAvailable3250 " +
            "oneBilateralTransform=true modifiesV10Directly=false")
        val pose=fit.pose3250
        val audit=JSONObject().put("fitSourceSelection","observed source pixels within radial +/-4mm and frontal bounds; full clean source preserved separately; projection uses fit mask").put("diagnosticOnly",!fit.available3250||fit.boundary3250).put("feedsPreRadialEvidence",fit.available3250&&!fit.boundary3250).put("metricScaleAuthority",false) .put("transformCount",1).put("referenceVersion",prior.referenceVersion3250)
            .put("activePoseSource",activePoseSource3250)
            .put("activePoseForSelectionBand",JSONObject()
                .put("txPx",activePose3250.txPx3250.toDouble())
                .put("tyPx",activePose3250.tyPx3250.toDouble())
                .put("rotationDeg",activePose3250.rotationDeg3250.toDouble())
                .put("pxPerMm",activeScale3250.toDouble())
                .put("available",activeAvailable3250))
            .put("scaleGuess",guess.toDouble()).put("scaleDivisor",divisor3250.toDouble())
            .put("selectedBandUsesBinaryRadial",activeRadialPose3250 != null)
            .put("zDirectionAudit",JSONObject().put("active",if(activeRadialPose3250 != null)"GUESS_NEUTRAL_ANCHOR" else "DIVIDE_Z_LEGACY").put("neutralPxPerMm",guess.toDouble())
                .put("dividePxPerMm",scale.toDouble()).put("multiplyPxPerMm",scaleMultiplyZ3250.toDouble())
                .put("sourceBridgeGapMm",sourceBridgeGapMm3250.toDouble())
                .put("faceBridgeExpectedPxDivide",(sourceBridgeGapMm3250*scale).toDouble())
                .put("faceBridgeExpectedPxNeutral",(sourceBridgeGapMm3250*guess).toDouble())
                .put("faceBridgeExpectedPxMultiply",(sourceBridgeGapMm3250*scaleMultiplyZ3250).toDouble())
                .put("observedBridgeWallsAvailable",false).put("changesMeasurement",false))
            .put("binaryRadialPrePolyline",normalizedBinaryRadial3250?.let{radial3250 ->
                    JSONObject().put("auditOnly",activeRadialPose3250 == null)
                        .put("feedsSelectionBand",activeRadialPose3250 != null)
                        .put("reference","CROSSES_65MM_TO_PUPILS")
                        .put("scaleMode","GUESS_NEUTRAL_ANCHOR")
                        .put("x",radial3250.pose3250.tx3250.toDouble())
                        .put("y",radial3250.pose3250.ty3250.toDouble())
                        .put("roll",radial3250.pose3250.rotation3250.toDouble())
                        .put("odSupport",radial3250.best3250.od3250.coverage3250.toDouble())
                        .put("oiSupport",radial3250.best3250.oi3250.coverage3250.toDouble())
                        .put("odBottom",radial3250.best3250.od3250.bottomCoverage3250.toDouble())
                        .put("oiBottom",radial3250.best3250.oi3250.bottomCoverage3250.toDouble())
                        .put("boundary",radial3250.boundary3250)
                        .put("accepted",radial3250.accepted3250)
                }?:JSONObject.NULL)
            .put("depthCorrectionSource",if(depthValid3250)"FACE_STILL_Z_EXPERIMENTAL" else "FIXED_FALLBACK")
            .put("bridgeIrisDeltaZ",if(depthValid3250)depthDelta3250.toDouble()else JSONObject.NULL)
            .put("lockedPxPerMm",activeScale3250.toDouble())
            .put("sourcePxPerMm",prior.pxPerMm3250.toDouble()).put("sourceCrosses",JSONArray().put(point(left)).put(point(right)))
            .put("nominalCrossMm",65).put("pupils",JSONArray().put(point(pupils[0])).put(point(pupils[1])))
            .put("roiGlobal",JSONArray(listOf(roi.left,roi.top,roi.right,roi.bottom)))
            .put("txPx",pose.txPx3250.toDouble()).put("tyPx",pose.tyPx3250.toDouble()).put("rotationDeg",pose.rotationDeg3250.toDouble())
            .put("available",fit.available3250).put("reason",fit.reason3250).put("atSearchBoundary",fit.boundary3250)
            .put("sourceSamples",samples.size).put("before",probeJson(fit.before3250)).put("after",probeJson(fit.after3250))
            .put("objective","balanced whole-front source binary to target EDT; top source weight 0.2; bridge weight 0.1")
            .put("continuityPoseAudit",continuityAudit3250?.let{c3250->
                JSONObject().put("auditOnly",true).put("anchor","PUPILS")
                    .put("observedSourceOnly",true)
                    .put("zActive","DIVIDE_Z")
                    .put("rot",c3250.pose3250.rotationDeg3250.toDouble())
                    .put("tx",c3250.pose3250.txPx3250.toDouble())
                    .put("ty",c3250.pose3250.tyPx3250.toDouble())
                    .put("beforeScore",c3250.before3250.score3250.toDouble())
                    .put("afterScore",c3250.after3250.score3250.toDouble())
                    .put("odContinuous",c3250.after3250.od3250.toDouble())
                    .put("oiContinuous",c3250.after3250.oi3250.toDouble())
                    .put("candidateAccepted",c3250.accepted3250)
            }?:JSONObject.NULL)
            .put("filScaleYAppliedToObservedBinary",false)
        Log.d(TAG,"transformCount=1 crossVeto=true guess=${f(guess)} lockedPxmm=${f(scale)} "+
            "tx=${f(pose.txPx3250)} ty=${f(pose.tyPx3250)} rot=${f(pose.rotationDeg3250)} "+
            "before=${fit.before3250.support3250} after=${fit.after3250.support3250} boundary=${fit.boundary3250} "+
            "available=${fit.available3250} reason=${fit.reason3250} sourceSamples=${samples.size} metricAuthority=false feedsPreRadialEvidence=${fit.available3250&&!fit.boundary3250}")
        if (saveDiagnosticImages3250) {
            runCatching { saveJson(ctx,"PRECAL_BILATERAL_AUDIT_$stamp.json",audit.toString()) }
                .onFailure { Log.w(TAG,"numericAuditSaved=false reason=${it.message}",it) }
        }
        // Intentionally use LEGACY tracing pixels here, never poseSourcePixels.
        val fitRender=Bitmap.createBitmap(sourcePixels,source.width,source.height,Bitmap.Config.ARGB_8888)
        val background=Bitmap.createBitmap(IntArray(w*h){if(binary[it].toInt()!=0)Color.WHITE else Color.BLACK},w,h,Bitmap.Config.ARGB_8888)
        try {
            fun projected(
                pose:PrecalBilateralRigidFit3250.Pose3250,
                projection:PrecalFrontProjection3250.Transform3250 = tr
            ):Bitmap {
                val a=pose.rotationDeg3250*PI/180;val co=cos(a).toFloat();val si=sin(a).toFloat()
                val x=projection.tx3250-roi.left;val y=projection.ty3250-roi.top
                val tx=center.x3250-co*center.x3250+si*center.y3250+co*x-si*y+pose.txPx3250
                val ty=center.y3250-si*center.x3250-co*center.y3250+si*x+co*y+pose.tyPx3250
                val matrix=Matrix().apply{setValues(floatArrayOf(co*projection.a3250-si*projection.c3250,co*projection.b3250-si*projection.d3250,tx,
                    si*projection.a3250+co*projection.c3250,si*projection.b3250+co*projection.d3250,ty,0f,0f,1f))}
                return Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888).also { bitmap ->
                    val c=Canvas(bitmap);c.drawColor(Color.BLACK);c.drawBitmap(fitRender,matrix,Paint().apply{isFilterBitmap=false;isAntiAlias=false})
                }
            }
            val registeredBitmap=projected(activePose3250, activeTransform3250)
            try {
                val registeredPixels=IntArray(w*h)
                registeredBitmap.getPixels(registeredPixels,0,w,0,0,w,h)
                onRegistered3250(com.dg.precaldnp.vision.PrecalGuidedEvidence3250.Frame3250(
                    w,h,roi.left,roi.top,ByteArray(w*h){if((registeredPixels[it] and 255)>127)255.toByte()else 0},
                    com.dg.precaldnp.vision.PrecalGuidedEvidence3250.Pose3250(
                        activePose3250.txPx3250,activePose3250.tyPx3250,
                        activePose3250.rotationDeg3250,activeScale3250),
                    activeAvailable3250,!activeAvailable3250,prior.referenceVersion3250))
                if (saveDiagnosticImages3250 && activeRadialPose3250 != null) {
                    savePng(ctx,registeredBitmap,"PRECAL_RADIAL_ACTIVE_PROJECTED_$stamp.png")
                }
            }finally{registeredBitmap.recycle()}
            // Important: 'registeredBitmap' already fed the active white/cyan
            // pipeline. Production does not need the many experimental PNGs.
            // Exiting here releases background/fitRender through finally.
            if (!saveDiagnosticImages3250) return
            savePng(ctx,background,"PRECAL_DNP_BINARY_$stamp.png")
            savePng(ctx,source,"PRECAL_SOURCE_CROSS_VETO_BINARY_$stamp.png")
            fun copyBitmap(uri:String?,name:String) {
                if(uri==null)return
                val bitmap=ctx.contentResolver.openInputStream(android.net.Uri.parse(uri))?.use{BitmapFactory.decodeStream(it)}?:return
                try {savePng(ctx,bitmap,name)}finally{bitmap.recycle()}
            }
            copyBitmap(prior.fitBinaryUri3250,"PRECAL_SOURCE_FIT_MASK_$stamp.png")
            copyBitmap(prior.poseFitBinaryUri3250,"PRECAL_SOURCE_POSE_ONLY_03MM_$stamp.png")
            copyBitmap(prior.rawBinaryUri3250,"PRECAL_SOURCE_RAW_BINARY_$stamp.png")
            copyBitmap(prior.excludedUri3250,"PRECAL_SOURCE_EXCLUDED_$stamp.png")
            prior.sourceAuditUri3250?.let { uri ->ctx.contentResolver.openInputStream(android.net.Uri.parse(uri))?.use {
                saveJson(ctx,"PRECAL_SOURCE_RADIAL_$stamp.json",it.bufferedReader().readText())
            } }
            val radial=source.copy(Bitmap.Config.ARGB_8888,true)
            try {
                val c=Canvas(radial);val p=Paint().apply{isAntiAlias=false;color=Color.GREEN}
                for(q in lPoints+rPoints)c.drawRect(q.x3250,q.y3250,q.x3250+1,q.y3250+1,p)
                p.color=Color.MAGENTA
                for(q in listOf(left,right)){c.drawLine(q.x3250-8,q.y3250,q.x3250+8,q.y3250,p);c.drawLine(q.x3250,q.y3250-8,q.x3250,q.y3250+8,p)}
                savePanel(ctx,radial,"PRECAL_SOURCE_RADIAL_$stamp.png",listOf("FUENTE | cruces nominales 65mm | referencia por homografia",
                    "Blanco: binario observado tras veto | Verde: seleccion radial en pixel fuente | Magenta: origen conocido",
                    "Radial izq=${lPoints.size}/800 der=${rPoints.size}/800 | huecos conservados | FIL solo guia de seleccion"))
            }finally{radial.recycle()}
            val probes=listOf(fit.before3250,fit.after3250)
            val poses=listOf(PrecalBilateralRigidFit3250.Pose3250(center),fit.pose3250)
            for(i in 0..1) {
                val label=if(i==0)"BEFORE"else "AFTER";val proj=projected(poses[i])
                try {
                    savePng(ctx,proj,"PRECAL_BILATERAL_PROJECTED_${label}_$stamp.png")
                    val pixels=IntArray(w*h);proj.getPixels(pixels,0,w,0,0,w,h)
                    for(k in pixels.indices) {
                        val a=binary[k].toInt()!=0;val b=(pixels[k] and 255)>127
                        pixels[k]=when{a&&b->Color.YELLOW;b->Color.CYAN;a->Color.WHITE;else->Color.BLACK}
                    }
                    val panel=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
                    try {
                        panel.setPixels(pixels,0,w,0,0,w,h)
                        val c=Canvas(panel);val p=Paint().apply{isAntiAlias=false}
                        for(contact in probes[i].contacts3250)contact.observed3250?.let {q->
                            p.color=if(contact.distancePx3250<=2f)Color.rgb(30,255,110)else Color.rgb(255,155,40)
                            c.drawRect(q.x3250,q.y3250,q.x3250+1,q.y3250+1,p)
                        }
                        p.color=Color.WHITE
                        for(q in pupils){c.drawLine(q.x3250-6,q.y3250,q.x3250+6,q.y3250,p);c.drawLine(q.x3250,q.y3250-6,q.x3250,q.y3250+6,p)}
                        val support=probes[i].support3250;val pose=poses[i]
                        savePanel(ctx,panel,"PRECAL_BILATERAL_${label}_$stamp.png",listOf(
                            "BILATERAL $label | escala GUESS/${f(divisor3250)}=${f(scale)} px/mm | UNA pose para frente y puente",
                            "Blanco DNP | Cian fit mask proyectada | Amarillo mismo pixel | Verde DNP <=2px, naranja 2..6px",
                            "Tx=${f(pose.txPx3250)} Ty=${f(pose.tyPx3250)} giro=${f(pose.rotationDeg3250)} | sin ajustes por ojo",
                            "Soporte OD=${f(support[0]*100)}% OI=${f(support[1]*100)}% puente=${f(support[2]*100)}% | costo=${f(probes[i].costPx3250)}px",
                            "Diagnostico disponible=${fit.available3250} limite=${fit.boundary3250} | pose compartida con evidencia guiada"))
                    }finally{panel.recycle()}
                }finally{proj.recycle()}
            }
        }finally{background.recycle();fitRender.recycle()}
    }
    internal fun savePanel(ctx:Context,body:Bitmap,name:String,lines:List<String>) {
        val output=Bitmap.createBitmap(body.width,body.height+HEADER,Bitmap.Config.ARGB_8888)
        try {
            val c=Canvas(output);c.drawColor(Color.BLACK);c.drawBitmap(body,0f,HEADER.toFloat(),null)
            val p=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;textSize=15f}
            lines.forEachIndexed{i,l->c.drawText(l,7f,19f+i*25f,p)}
            savePng(ctx,output,name)
        } finally {output.recycle()}
    }
    internal fun savePng(ctx:Context,bitmap:Bitmap,name:String) {
        val values=ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME,name);put(MediaStore.Images.Media.MIME_TYPE,"image/png")
            if(Build.VERSION.SDK_INT>=29){put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/medirDNP");put(MediaStore.Images.Media.IS_PENDING,1)}
        }
        val uri=checkNotNull(ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values))
        try {
            checkNotNull(ctx.contentResolver.openOutputStream(uri)).use{check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it))}
            if(Build.VERSION.SDK_INT>=29)ctx.contentResolver.update(uri,ContentValues().apply{put(MediaStore.Images.Media.IS_PENDING,0)},null,null)
            Log.d(TAG,"saved=true file=$name uri=$uri")
        }catch(t:Throwable){ctx.contentResolver.delete(uri,null,null);throw t}
    }
    internal fun saveJson(ctx:Context,name:String,text:String) {
        if(Build.VERSION.SDK_INT<29) {
            val dir=File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS),"medirDNP");dir.mkdirs();File(dir,name).writeText(text)
            Log.d(TAG,"audit=$name path=${File(dir,name).absolutePath}");return
        }
        val values=ContentValues().apply{put(MediaStore.MediaColumns.DISPLAY_NAME,name);put(MediaStore.MediaColumns.MIME_TYPE,"application/json")
            put(MediaStore.MediaColumns.RELATIVE_PATH,"Download/medirDNP");put(MediaStore.MediaColumns.IS_PENDING,1)}
        val uri=checkNotNull(ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values))
        try {
            checkNotNull(ctx.contentResolver.openOutputStream(uri)).use{it.write(text.toByteArray(Charsets.UTF_8))}
            ctx.contentResolver.update(uri,ContentValues().apply{put(MediaStore.MediaColumns.IS_PENDING,0)},null,null)
            Log.d(TAG,"audit=$name uri=$uri")
        }catch(t:Throwable){ctx.contentResolver.delete(uri,null,null);throw t}
    }
}
