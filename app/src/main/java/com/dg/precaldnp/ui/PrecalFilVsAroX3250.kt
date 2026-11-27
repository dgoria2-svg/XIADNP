package com.dg.precaldnp.ui

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min

/**
 * Video3D PRECAL experimental A/B/C width audit, in millimetres of the A4
 * paper coordinate system. Never updates the optical FIL or compensates X.
 *
 * A = measured flat FIL bbox width (from the valid FIL_OFF tracer).
 * B = observed rim's full bbox width in the first video view, obtained
 *     by intersecting ACTUAL observed rim pixels with the A4 Z=0 plane.
 * C = actual reconstructed 3D X separation of the SAME TWO observed
 *     left/right extrema. No FIL vertex matching is required or attempted.
 *
 * C is null unless both extrema have real accepted 3D triangulations.
 * A sparse 3D subset may estimate perspective only over ITS OWN span; it
 * must NEVER be substituted for the full rim width.
 */
internal object PrecalFilVsAroX3250 {
    data class ObservedRay3250(
        val rayIndex3250:Int,
        val paperRayXmm3250:Double
    )
    data class ReconstructedRay3250(
        val rayIndex3250:Int,
        val paperRayXmm3250:Double,
        val x3dMm3250:Double,
        val zPaperSignedMm3250:Double
    )

    private fun number3250(value3250:Double?):Any =
        value3250?.takeIf{it.isFinite()} ?: JSONObject.NULL

    private fun median3250(values3250:List<Double>):Double? {
        if(values3250.isEmpty())return null
        val sorted3250=values3250.sorted()
        return if(sorted3250.size%2==1)sorted3250[sorted3250.size/2]
        else (sorted3250[sorted3250.size/2-1]+sorted3250[sorted3250.size/2])/2.0
    }

    /**
     * "imageLeft" nasal is toward increasing image X; "imageRight" nasal
     * toward decreasing image X. This is IMAGE-SIDE only, not OD/OI.
     * Signed Z may change with pose axes; height = |Z|, diagnostic only.
     */
    private fun panoramic3250(
        eye3250:String,
        reconstructed3250:List<ReconstructedRay3250>,
        observedMinX3250:Double,
        observedMaxX3250:Double
    ):JSONObject {
        val audit3250=JSONObject()
            .put("status","INSUFFICIENT_NASAL_TEMPORAL_SUPPORT")
            .put("absoluteZUsedAsHeight",true)
            .put("anatomicalEyeMappingVerified",false)
        val width3250=observedMaxX3250-observedMinX3250
        if(width3250<=0.0)return audit3250
        val left3250=reconstructed3250.filter{
            it.paperRayXmm3250<=observedMinX3250+width3250*0.30
        }
        val right3250=reconstructed3250.filter{
            it.paperRayXmm3250>=observedMaxX3250-width3250*0.30
        }
        val nasal3250=if(eye3250=="imageLeft")right3250 else left3250
        val temporal3250=if(eye3250=="imageLeft")left3250 else right3250
        audit3250.put("nasal3dPoints",nasal3250.size)
            .put("temporal3dPoints",temporal3250.size)
        if(nasal3250.size<2||temporal3250.size<2)return audit3250
        val nx3250=median3250(nasal3250.map{it.x3dMm3250})?:return audit3250
        val tx3250=median3250(temporal3250.map{it.x3dMm3250})?:return audit3250
        val nz3250=median3250(nasal3250.map{abs(it.zPaperSignedMm3250)})
            ?:return audit3250
        val tz3250=median3250(temporal3250.map{abs(it.zPaperSignedMm3250)})
            ?:return audit3250
        val span3250=abs(tx3250-nx3250)
        if(span3250<12.0)return audit3250
        val deltaZ3250=tz3250-nz3250
        val angle3250=Math.toDegrees(atan2(deltaZ3250,span3250))
        return audit3250
            .put("status","LOCAL_NASAL_TEMPORAL_DEPTH_SLOPE_CANDIDATE")
            .put("nasalHeightFromPaperMm",number3250(nz3250))
            .put("temporalHeightFromPaperMm",number3250(tz3250))
            .put("temporalMinusNasalZheightMm",number3250(deltaZ3250))
            .put("nasalTemporal3dSpanXmm",number3250(span3250))
            .put("localPanoramicSlopeDeg",number3250(angle3250))
            .put("physicalInsideRimVerified",false)
    }

    fun compare3250(
        eye3250:String,
        filFlatWidthMm3250:Double?,
        observedRays3250:List<ObservedRay3250>,
        reconstructedRays3250:List<ReconstructedRay3250>
    ):JSONObject {
        require(eye3250=="imageLeft"||eye3250=="imageRight") {
            "PRECAL_X_EYE_IMAGE_SIDE_INVALID"
        }
        val fil3250=filFlatWidthMm3250?.takeIf{it.isFinite()&&it>0.0}
        val validObserved3250=observedRays3250.filter{
            it.rayIndex3250 in 0..17&&it.paperRayXmm3250.isFinite()
        }.distinctBy{it.rayIndex3250}
        val accepted3250=reconstructedRays3250.filter {
            it.rayIndex3250 in 0..17&&
                it.paperRayXmm3250.isFinite()&&
                it.x3dMm3250.isFinite()&&
                it.zPaperSignedMm3250.isFinite()
        }.distinctBy{it.rayIndex3250}
        val report3250=JSONObject()
            .put("eyeImageSide",eye3250)
            .put("aFilFlatWidthMm",number3250(fil3250))
            .put("aSource","VALID_FIL_OFF_SINGLE_TRACE_BBOX")
            .put("bSource","OBSERVED_RADIAL_RIM_GRADIENT_PIXEL_RAY_TO_A4_Z0")
            .put("cSource","TRIANGULATED_SAME_OBSERVED_BBOX_EXTREME_RAYS")
            .put("flatFilUnchanged",true)
            .put("pointwiseFilToRimMatching",false)
            .put("physicalInsideSurfaceVerified",false)
            .put("metricAuthority",false)
            .put("observedRays",validObserved3250.size)
            .put("triangulatedRays",accepted3250.size)
        if(validObserved3250.size<16||
            validObserved3250.none{it.rayIndex3250==0}||
            validObserved3250.none{it.rayIndex3250==9}) {
            return report3250.put("status","OBSERVED_RIM_EXTREMA_NOT_COVERED")
                .put("bObservedFlatProjectionWidthMm",JSONObject.NULL)
                .put("cReconstructed3dWidthMm",JSONObject.NULL)
        }
        val minObserved3250=validObserved3250.minByOrNull{it.paperRayXmm3250}!!
        val maxObserved3250=validObserved3250.maxByOrNull{it.paperRayXmm3250}!!
        val b3250=maxObserved3250.paperRayXmm3250-
            minObserved3250.paperRayXmm3250
        if(b3250<=0.0)return report3250.put("status","INVALID_PROJECTED_WIDTH")

        report3250
            .put("observedLeftExtremeRayIndex",minObserved3250.rayIndex3250)
            .put("observedRightExtremeRayIndex",maxObserved3250.rayIndex3250)
            .put("observedLeftExtremePaperXmm",minObserved3250.paperRayXmm3250)
            .put("observedRightExtremePaperXmm",maxObserved3250.paperRayXmm3250)
            .put("bObservedFlatProjectionWidthMm",b3250)
            .put("aMinusB_FilMinusObservedProjectionMm",
                number3250(fil3250?.minus(b3250)))

        val byRay3250=accepted3250.associateBy{it.rayIndex3250}
        val extremeL3250=byRay3250[minObserved3250.rayIndex3250]
        val extremeR3250=byRay3250[maxObserved3250.rayIndex3250]
        val fullC3250=if(extremeL3250!=null&&extremeR3250!=null)
            abs(extremeR3250.x3dMm3250-extremeL3250.x3dMm3250)
        else null
        val c3250=fullC3250?.takeIf{it.isFinite()&&it>0.0}
        report3250
            .put("full3dExtremaTriangulated",c3250!=null)
            .put("cReconstructed3dWidthMm",number3250(c3250))
            .put("cMinusB_PerspectiveWidthEffectMm",
                number3250(c3250?.minus(b3250)))
            .put("aMinusC_FilMinusReconstructed3dMm",
                number3250(if(fil3250!=null&&c3250!=null)
                    fil3250-c3250 else null))
            .put("abDecompositionResidualMm",
                number3250(if(fil3250!=null&&c3250!=null)
                    (fil3250-b3250)-((c3250-b3250)+(fil3250-c3250))
                    else null))

        // Optional SAME-POINT 3D subset audit. Never labelled full contour.
        val subset3250=accepted3250
        if(subset3250.size>=2) {
            val subsetMin3250=subset3250.minByOrNull{it.paperRayXmm3250}!!
            val subsetMax3250=subset3250.maxByOrNull{it.paperRayXmm3250}!!
            val bs3250=subsetMax3250.paperRayXmm3250-
                subsetMin3250.paperRayXmm3250
            val cs3250=abs(subsetMax3250.x3dMm3250-subsetMin3250.x3dMm3250)
            report3250
                .put("subsetPerspectiveAudit",JSONObject()
                    .put("status","PARTIAL_SPAN_ONLY_NOT_FULL_RIM")
                    .put("triangulatedRayCount",subset3250.size)
                    .put("leftRayIndex",subsetMin3250.rayIndex3250)
                    .put("rightRayIndex",subsetMax3250.rayIndex3250)
                    .put("bSameRaysPaperProjectedSpanMm",number3250(bs3250))
                    .put("cSameRays3dSpanMm",number3250(cs3250))
                    .put("cMinusB_SameRaysMm",number3250(cs3250-bs3250)))
        } else report3250.put("subsetPerspectiveAudit",JSONObject.NULL)

        report3250.put("nasalTemporalDepthGradient",
            panoramic3250(eye3250,accepted3250,
                minObserved3250.paperRayXmm3250,
                maxObserved3250.paperRayXmm3250))
        return report3250.put("status",when {
            fil3250==null -> "FIL_WIDTH_NOT_ATTACHED_TO_SESSION"
            c3250==null -> "B_MEASURED_FULL_C_INCOMPLETE_EXTREME_3D_NOT_OBSERVED"
            else -> "ABC_DIAGNOSTIC_WIDTHS_AVAILABLE_NOT_OPTICALLY_VALIDATED"
        })
    }

    fun csv3250(reports3250:JSONArray):String {
        val keys3250=listOf(
            "eyeImageSide","status","aFilFlatWidthMm",
            "bObservedFlatProjectionWidthMm","cReconstructed3dWidthMm",
            "aMinusB_FilMinusObservedProjectionMm",
            "cMinusB_PerspectiveWidthEffectMm",
            "aMinusC_FilMinusReconstructed3dMm",
            "full3dExtremaTriangulated",
            "observedRays","triangulatedRays",
            "observedLeftExtremeRayIndex","observedRightExtremeRayIndex")
        val sb3250=StringBuilder(keys3250.joinToString(",")).append('\n')
        for(i3250 in 0 until reports3250.length()) {
            val o3250=reports3250.getJSONObject(i3250)
            sb3250.append(keys3250.joinToString(","){k3250->
                if(o3250.isNull(k3250)||!o3250.has(k3250))""
                else o3250.opt(k3250)?.toString()?.replace(",",";")?:""
            }).append('\n')
        }
        return sb3250.toString()
    }
}
