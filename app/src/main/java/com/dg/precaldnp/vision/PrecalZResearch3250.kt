package com.dg.precaldnp.vision

import kotlin.math.abs

/** Diagnostic hypotheses only. Never supplies scale, geometry or metric authority. */
object PrecalZResearch3250 {
    data class Input3250(
        val captureId3250: String,
        val depth3250: FaceDepthAudit3250?,
        val width3250: Int,
        val height3250: Int,
        val visualLeftIsOd3250: Boolean?,
        val leftDiameterPx3250: Double?,
        val rightDiameterPx3250: Double?,
        val odPupilReal3250: Boolean,
        val oiPupilReal3250: Boolean
    )
    data class Eye3250(
        val eye3250: String, val pupilReal3250: Boolean, val visualSource3250: String,
        val irisZ3250: Double, val signedDelta3250: Double, val diameterPx3250: Double,
        val pxmm3250: Double, val signedMm3250: Double,
        val vertexTechnicalMm3250: Double, val factor3250: Double, val reason3250: String
    )
    data class Capture3250(val input3250: Input3250, val od3250: Eye3250, val oi3250: Eye3250,
        val commonDelta3250: Double, val commonFactor3250: Double) {
        fun logLines3250(): List<String> = listOf(
            "Z_CAPTURE3250 capture=${input3250.captureId3250} still=${input3250.width3250}x${input3250.height3250} " +
                "depthPresent=${input3250.depth3250 != null} valid=${input3250.depth3250?.valid3250} " +
                "time=${input3250.depth3250?.timestampMs3250} noseZ=${input3250.depth3250?.noseZ3250} " +
                "bridgeZ=${input3250.depth3250?.bridgeZ3250} visualLeftZ=${input3250.depth3250?.visualLeftIrisZ3250} " +
                "visualRightZ=${input3250.depth3250?.visualRightIrisZ3250} leftIsOd=${input3250.visualLeftIsOd3250} " +
                "commonDelta=$commonDelta3250 commonCandidate=$commonFactor3250 " +
                "commonLegacyRange=${commonDelta3250.isFinite() && commonDelta3250 > 0 && commonDelta3250 < .20} " +
                "relativeZUnits=MEDIAPIPE_RELATIVE_X_SCALE_APPROX mmModel=LEGACY_RELATIVE_Z_WIDTH_IRIS_HYPOTHESIS " +
                "reference=IRIS_TO_NASAL_SKIN nominalIrisMm=11.7 frame3dReference=MISSING actualVertexMm=UNMEASURED diagnosticOnly=true",
            eyeLine3250(od3250), eyeLine3250(oi3250)
        )
        private fun eyeLine3250(e: Eye3250) =
            "Z_EYE3250 capture=${input3250.captureId3250} eye=${e.eye3250} pupilReal=${e.pupilReal3250} " +
                "visualSource=${e.visualSource3250} irisZ=${e.irisZ3250} bridgeMinusIrisZ=${e.signedDelta3250} " +
                "ownIrisDiameterPx=${e.diameterPx3250} ownIrisPxmm=${e.pxmm3250} signedMm=${e.signedMm3250} " +
                "vertexTechnicalEstimateMm=${e.vertexTechnicalMm3250} candidateFactor=${e.factor3250} " +
                "legacyRange=${e.signedDelta3250.isFinite() && abs(e.signedDelta3250) < .20} reason=${e.reason3250} " +
                "reference=IRIS_TO_NASAL_SKIN actualVertexMm=UNMEASURED oppositeScaleBorrowed=false diagnosticOnly=true"
    }
    fun capture3250(i: Input3250): Capture3250 {
        fun eye(side: String, real: Boolean): Eye3250 {
            val left = i.visualLeftIsOd3250?.let { if (side == "OD") it else !it }
            val z = when(left) { true -> i.depth3250?.visualLeftIrisZ3250?.toDouble()
                false -> i.depth3250?.visualRightIrisZ3250?.toDouble(); null -> null } ?: Double.NaN
            val diameter = when(left) { true -> i.leftDiameterPx3250; false -> i.rightDiameterPx3250
                null -> null } ?: Double.NaN
            val delta = (i.depth3250?.bridgeZ3250?.toDouble() ?: Double.NaN) - z
            val scale = if (diameter.isFinite() && diameter > 1) diameter / 11.7 else Double.NaN
            val mm = if(i.width3250 > 0) delta * i.width3250 / scale else Double.NaN
            val reason = when {
                i.depth3250 == null -> "UNEXPECTED_DEPTH_MISSING"
                left == null -> "ANATOMICAL_MAPPING_UNAVAILABLE"
                !delta.isFinite() -> "EYE_DEPTH_NONFINITE"
                !scale.isFinite() -> "OWN_IRIS_SCALE_UNAVAILABLE"
                i.width3250 <= 0 -> "STILL_WIDTH_INVALID"
                else -> "TECHNICAL_PROXY_ONLY"
            }
            return Eye3250(side,real,when(left){true->"LEFT";false->"RIGHT";null->"UNASSIGNED"},
                z,delta,diameter,scale,mm,abs(mm),1+abs(delta),reason)
        }
        val d = i.depth3250
        val delta = if(d == null) Double.NaN else abs(d.bridgeZ3250.toDouble() -
            (d.visualLeftIrisZ3250.toDouble()+d.visualRightIrisZ3250.toDouble())/2)
        return Capture3250(i,eye("OD",i.odPupilReal3250),eye("OI",i.oiPupilReal3250),delta,1+delta)
    }
    data class Comparison3250(val rawOd3250: Double, val rawOi3250: Double,
        val commonOd3250: Double, val commonOi3250: Double,
        val perEyeOd3250: Double, val perEyeOi3250: Double, val commonBridge3250: Double)
    fun compare3250(c: Capture3250, od: Double, oi: Double, bridge: Double): Comparison3250 {
        val rawOd=if(c.od3250.pupilReal3250)od else Double.NaN
        val rawOi=if(c.oi3250.pupilReal3250)oi else Double.NaN
        return Comparison3250(rawOd,rawOi,rawOd*c.commonFactor3250,rawOi*c.commonFactor3250,
            rawOd*c.od3250.factor3250,rawOi*c.oi3250.factor3250,bridge/(2*c.commonFactor3250-1))
    }
}
