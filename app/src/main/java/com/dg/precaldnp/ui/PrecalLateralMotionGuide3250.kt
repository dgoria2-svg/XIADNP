package com.dg.precaldnp.ui

import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import org.opencv.core.Point
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.max

/**
 * PRECAL only. Real camera translation comes from metric A4 solvePnP,
 * NOT from Hough screen motion. Lateral circles are optional visual anchors;
 * four detected A4 markers remain mandatory for metric translation.
 * Experimental diagnostic; never alters the official FIL/OMA metrics.
 */
internal class PrecalLateralMotionGuide3250 {
    companion object {
        const val TARGET_LATERAL_MM3250=20.0
        const val MAX_WINDOW_MS3250=8000L
        private const val SAMPLE_INTERVAL_MS3250=120L
        private const val MAX_VERTICAL_MM3250=8.0
        private const val MAX_DEPTH_CHANGE_MM3250=18.0
        private const val MAX_CAMERA_ROT_DEG3250=20.0
        private const val TAG3250="PRECAL_LATERAL_GUIDE3250"
    }
    data class Update3250(
        val leftPx3250:Point?,val rightPx3250:Point?,
        val progress3250:Float,
        val dxMm3250:Double,val dyMm3250:Double,val dzMm3250:Double,
        val rotationDeg3250:Double,
        val circlesValid3250:Boolean,val geometricValid3250:Boolean,
        val completed3250:Boolean,val reason3250:String,val message3250:String
    )
    private val lock3250=Any()
    private var active3250=false
    private var previousTime3250=0L
    private var previousSensor3250=0L
    private var origin3250:Video3dEvidenceReconstructor3250.PrecalGuideObservation3250?=null
    private var validPairs3250=0
    private var lost3250=0
    private var consecutivePassed3250=0
    private var reached3250=false
    private var maxValidX3250=0.0
    private var maxLeftMm3250=0.0
    private var finalReason3250="NO_OBSERVATIONS"
    private var trace3250=JSONArray()

    fun begin3250()=synchronized(lock3250) {
        active3250=true
        previousTime3250=0L;previousSensor3250=0L
        origin3250=null
        validPairs3250=0;lost3250=0;consecutivePassed3250=0
        reached3250=false;maxValidX3250=0.0;maxLeftMm3250=0.0
        finalReason3250="WAIT_A4_POSE_OPTIONAL_LATERAL_CIRCLE"
        trace3250=JSONArray()
        Log.i(TAG3250,"phase=START stage=PRECAL targetMm=$TARGET_LATERAL_MM3250 "+
            "windowMs=$MAX_WINDOW_MS3250 completion=EITHER_DIRECTION_SHORT_BASELINE_OR_TIMEOUT source=A4_PNP_OPTIONAL_HOUGH_LATERAL_CIRCLE "+
            "translateNotRotate=true officialFilUnchanged=true")
    }

    private fun rotationDifference3250(r03250:DoubleArray,r13250:DoubleArray):Double {
        val trace=r03250.indices.sumOf { r03250[it]*r13250[it] }
        return acos(((trace-1.0)*.5).coerceIn(-1.0,1.0))*180.0/Math.PI
    }

    fun observe3250(
        frame3250:Video3dControlledWindow3250.Frame3250
    ):Update3250?=synchronized(lock3250) {
        if(!active3250 || reached3250 ||
            frame3250.sensorNs3250==previousSensor3250 ||
            (previousTime3250!=0L &&
            frame3250.uptimeMs3250-previousTime3250<SAMPLE_INTERVAL_MS3250))
            return@synchronized null
        previousTime3250=frame3250.uptimeMs3250
        previousSensor3250=frame3250.sensorNs3250
        val obs3250=try {
            Video3dEvidenceReconstructor3250.observePrecalLateralGuide3250(frame3250)
        } catch(e3250:Exception) {
            Log.e(TAG3250,"phase=POSE_OR_HOUGH_EXCEPTION error="+e3250.message,e3250)
            null
        }
        if(obs3250==null) {
            lost3250++
            consecutivePassed3250=0
            finalReason3250="A4_POSE_MISSING"
            return@synchronized Update3250(null,null,
                (kotlin.math.max(maxValidX3250,maxLeftMm3250)/
                    TARGET_LATERAL_MM3250).coerceIn(0.0,1.0).toFloat(),
                0.0,0.0,0.0,0.0,false,false,false,finalReason3250,
                "Precal 3D: mantené los cuatro cuadrados A4 visibles")
        }
        if(!obs3250.bothZonesVisible3250){
            lost3250++
            consecutivePassed3250=0
            finalReason3250="BOTH_ZONES_REQUIRED"
            return@synchronized Update3250(null,null,0f,0.0,0.0,0.0,0.0,false,false,false,
                finalReason3250,"Mantené la demolens arriba y el armazón completo abajo, dentro del A4.")
        }
        validPairs3250++
        val base3250=origin3250
        if(base3250==null)origin3250=obs3250
        val initial3250=base3250?:obs3250
        val dx3250=obs3250.cameraCenterMm3250[0]-initial3250.cameraCenterMm3250[0]
        val dy3250=obs3250.cameraCenterMm3250[1]-initial3250.cameraCenterMm3250[1]
        val dz3250=obs3250.cameraCenterMm3250[2]-initial3250.cameraCenterMm3250[2]
        val rot3250=rotationDifference3250(initial3250.rotation3250,obs3250.rotation3250)
        val valid3250=abs(dy3250)<=MAX_VERTICAL_MM3250 &&
            abs(dz3250)<=MAX_DEPTH_CHANGE_MM3250 &&
            rot3250<=MAX_CAMERA_ROT_DEG3250
        if(valid3250) {
            if(dx3250>maxValidX3250)maxValidX3250=dx3250
            if(-dx3250>maxLeftMm3250)maxLeftMm3250=-dx3250
        }
        val oneSide3250=abs(dx3250)>=TARGET_LATERAL_MM3250
        val reason3250=when {
            !valid3250 && rot3250>MAX_CAMERA_ROT_DEG3250 -> "EXCESSIVE_CAMERA_ROTATION"
            !valid3250 && abs(dy3250)>MAX_VERTICAL_MM3250 -> "VERTICAL_DRIFT"
            !valid3250 -> "DISTANCE_DRIFT"
            !oneSide3250 -> "SHORT_LATERAL_SWEEP_IN_PROGRESS"
            else -> "SINGLE_SIDE_LATERAL_TARGET_MET"
        }
        consecutivePassed3250=if(reason3250=="SINGLE_SIDE_LATERAL_TARGET_MET")
            consecutivePassed3250+1 else 0
        reached3250=consecutivePassed3250>=2 && validPairs3250>=4
        finalReason3250=if(reached3250)"SHORT_LATERAL_BASELINE_CONFIRMED" else reason3250
        val progress3250=(abs(dx3250)/
            TARGET_LATERAL_MM3250).coerceIn(0.0,1.0).toFloat()
        val hint3250=when(reason3250) {
            "EXCESSIVE_CAMERA_ROTATION" -> "Reorientá el teléfono hacia el A4; movelo lateralmente"
            "VERTICAL_DRIFT" -> "Barré de lado sin subir ni bajar el teléfono"
            "DISTANCE_DRIFT" -> "Conservá la distancia inicial al A4"
            else -> when {
                reached3250 -> "Precal 3D: barrido corto verificado"
                maxLeftMm3250>maxValidX3250 ->
                    "Seguí a la izquierda: %.1f / %.0f mm".format(
                        java.util.Locale.US,maxLeftMm3250,TARGET_LATERAL_MM3250)
                else -> "Barrido corto lateral: %.1f / %.0f mm".format(
                    java.util.Locale.US,maxValidX3250,TARGET_LATERAL_MM3250)
            }
        }
        val result3250=Update3250(obs3250.leftCircle3250,obs3250.rightCircle3250,
            progress3250,dx3250,dy3250,dz3250,rot3250,
            true,valid3250,reached3250,finalReason3250,hint3250)
        trace3250.put(JSONObject()
            .put("sensorTimeNs",obs3250.frameSensorNs3250)
            .put("leftCirclePx",obs3250.leftCircle3250?.let{JSONArray().put(it.x).put(it.y)}?:JSONObject.NULL)
            .put("rightCirclePx",obs3250.rightCircle3250?.let{JSONArray().put(it.x).put(it.y)}?:JSONObject.NULL)
            .put("cameraDeltaXmm",dx3250).put("cameraDeltaYmm",dy3250)
            .put("cameraDeltaZmm",dz3250).put("rotationDeltaDeg",rot3250)
            .put("maxValidLeftMm",maxLeftMm3250).put("maxValidRightMm",maxValidX3250)
            .put("poseRmsePx",obs3250.poseRmsePx3250).put("valid",valid3250)
            .put("reason",finalReason3250))
        Log.i(TAG3250,("phase=TRACK dxMm=%.2f dyMm=%.2f dzMm=%.2f rotDeg=%.2f "+
            "valid=%s success=%s reason=%s").format(java.util.Locale.US,
                dx3250,dy3250,dz3250,rot3250,valid3250,reached3250,finalReason3250))
        result3250
    }

    fun finishAudit3250():JSONObject=synchronized(lock3250) {
        active3250=false
        JSONObject()
            .put("stage","PRECAL")
            .put("mode","A4_PNP_SHORT_SINGLE_DIRECTION_LATERAL_SWEEP")
            .put("lateralCirclesMandatory",false)
            .put("initialHeightSource","CENTRAL_100MM_CIRCLE_BEFORE_SWEEP")
            .put("centerCircleRequiredDuringSweep",false)
            .put("bothProjectedZonesRequired",true)
            .put("requiredTransverseTranslationMm",TARGET_LATERAL_MM3250)
            .put("eitherDirectionAccepted",true)
            .put("maxWindowMs",MAX_WINDOW_MS3250)
            .put("pairedCirclePoseSamples",validPairs3250)
            .put("missingCircleOrPoseSamples",lost3250)
            .put("guidanceCompleted",reached3250)
            .put("maximumVerifiedLateralTranslationMm",max(maxValidX3250,maxLeftMm3250))
            .put("maximumVerifiedRightTranslationMm",maxValidX3250)
            .put("maximumVerifiedLeftTranslationMm",maxLeftMm3250)
            .put("lastReason",finalReason3250)
            .put("qualityGates","abs(dy)<=8mm;abs(dz)<=18mm;rotation<=20deg;one_offset_20mm;two_consecutive_passing_poses")
            .put("actualDepthZValidated",false)
            .put("opticalMeasurementAuthority",false)
            .put("observations",trace3250)
    }

    fun cancel3250()=synchronized(lock3250) { active3250=false }
}
