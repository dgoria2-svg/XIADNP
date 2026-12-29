package com.dg.precaldnp.ui

import android.util.Log
import com.dg.precaldnp.model.MeasurementResult
import com.dg.precaldnp.vision.FaceDepthAudit3250
import com.dg.precaldnp.vision.PrecalZResearch3250
import org.json.JSONObject

/** One tag and capture identifier from input through manual editing and Results. */
internal object ZResearchLogger3250 {
    const val TAG3250="Z_RESEARCH3250"
    fun logCapture3250(c: PrecalZResearch3250.Capture3250,phase: String="CAPTURE") {
        c.logLines3250().forEach { Log.i(TAG3250,"phase=$phase $it") }
    }
    fun encode3250(c: PrecalZResearch3250.Capture3250): String {
        val i=c.input3250
        fun number(v: Number?): Any = if(v!=null && v.toDouble().isFinite())v else JSONObject.NULL
        val d=i.depth3250
        return JSONObject().apply {
            put("schema",1);put("purpose","Z_RESEARCH_CAPTURE");put("capture",i.captureId3250)
            put("width",i.width3250);put("height",i.height3250)
            put("leftIsOd",i.visualLeftIsOd3250?:JSONObject.NULL)
            put("leftDiameter",number(i.leftDiameterPx3250));put("rightDiameter",number(i.rightDiameterPx3250))
            put("odReal",i.odPupilReal3250);put("oiReal",i.oiPupilReal3250)
            put("depth",if(d==null)JSONObject.NULL else JSONObject().apply {
                put("time",d.timestampMs3250);put("valid",d.valid3250)
                put("nose",number(d.noseZ3250));put("bridge",number(d.bridgeZ3250))
                put("left",number(d.visualLeftIrisZ3250));put("right",number(d.visualRightIrisZ3250))
            })
        }.toString()
    }
    fun decode3250(payload: String): PrecalZResearch3250.Capture3250? = try {
        val j=JSONObject(payload)
        require(j.getInt("schema")==1 && j.getString("purpose")=="Z_RESEARCH_CAPTURE")
        fun number(o: JSONObject,k: String): Double? = if(o.isNull(k))null else o.getDouble(k)
        val d=j.optJSONObject("depth")?.let {
            val raw=FaceDepthAudit3250.fromRaw3250(number(it,"nose")?.toFloat()?:Float.NaN,
                number(it,"bridge")?.toFloat()?:Float.NaN,number(it,"left")?.toFloat()?:Float.NaN,
                number(it,"right")?.toFloat()?:Float.NaN,it.getLong("time"))
            raw.copy(valid3250=it.getBoolean("valid"))
        }
        PrecalZResearch3250.capture3250(PrecalZResearch3250.Input3250(j.getString("capture"),d,
            j.getInt("width"),j.getInt("height"),if(j.isNull("leftIsOd"))null else j.getBoolean("leftIsOd"),
            number(j,"leftDiameter"),number(j,"rightDiameter"),j.getBoolean("odReal"),j.getBoolean("oiReal")))
    } catch(e: Exception) {
        Log.w(TAG3250,"phase=REPLAY research_input_unavailable=true reason=${e.javaClass.simpleName} reconstructed=false")
        null
    }
    fun logMetrics3250(phase: String,c: PrecalZResearch3250.Capture3250?,raw: DnpMetrics3250,
        actual: DnpMetrics3250,applied: Double,reason: String): String {
        val compare=c?.let { PrecalZResearch3250.compare3250(it,raw.dnpOdMm,raw.dnpOiMm,raw.bridgeOmaMm) }
        val line="Z_METRICS3250 phase=$phase capture=${c?.input3250?.captureId3250?:"UNAVAILABLE"} " +
            "rawMode=V10_BEFORE_POST_METRIC_Z projectionMayAlreadyUseZ=true " +
            "rawOd=${raw.dnpOdMm} rawOi=${raw.dnpOiMm} rawBridge=${raw.bridgeOmaMm} " +
            "commonCandidate=${c?.commonFactor3250} perEyeCandidateOd=${c?.od3250?.factor3250} perEyeCandidateOi=${c?.oi3250?.factor3250} " +
            "commonDnpOd=${compare?.commonOd3250} commonDnpOi=${compare?.commonOi3250} " +
            "perEyeDnpOd=${compare?.perEyeOd3250} perEyeDnpOi=${compare?.perEyeOi3250} " +
            "commonBridge2Z=${compare?.commonBridge3250} asymmetricBridge=UNDEFINED_WITHOUT_NASAL_HALF_DISTANCES " +
            "appliedFactor=$applied appliedBridgeFactor=${2*applied-1} appliedReason=$reason " +
            "actualOd=${actual.dnpOdMm} actualOi=${actual.dnpOiMm} actualBridge=${actual.bridgeOmaMm} " +
            "pxmmOd=${actual.pxPerMmOd3250} pxmmOi=${actual.pxPerMmOi3250} " +
            "statusOd=${actual.metricStatusOd3250} statusOi=${actual.metricStatusOi3250} " +
            "sourceOd=${actual.metricSourceOd3250} sourceOi=${actual.metricSourceOi3250} " +
            "reasonOd=${actual.metricReasonOd3250} reasonOi=${actual.metricReasonOi3250} " +
            "bridgeSource=${actual.bridgeSource3250} diagnosticGeometryChanged=false perEyeHypothesisApplied=false"
        Log.i(TAG3250,line)
        return line
    }
    fun logResults3250(r: MeasurementResult) {
        val c=r.zResearchCapture3250.takeIf { it.isNotBlank() }?.let { decode3250(it) }
        c?.let {logCapture3250(it,"RESULTS")}
        if(r.zResearchMetrics3250.isNotBlank())Log.i(TAG3250,"phase=RESULTS_REPLAY ${r.zResearchMetrics3250}")
        Log.i(TAG3250,"phase=RESULTS capture=${c?.input3250?.captureId3250?:"UNAVAILABLE"} " +
            "appliedFactor=${r.metricZFactor3250} actualOd=${r.dnpOdMm} actualOi=${r.dnpOiMm} " +
            "actualBridge=${r.puenteMm} bridgeRaw=${r.puenteRawMm3250} bridgeSource=${r.bridgeSource3250} " +
            "vertexTechnicalOdMm=${c?.od3250?.vertexTechnicalMm3250} vertexTechnicalOiMm=${c?.oi3250?.vertexTechnicalMm3250} " +
            "actualVertexMm=${r.vertexDistanceMm3250}")
    }
}
