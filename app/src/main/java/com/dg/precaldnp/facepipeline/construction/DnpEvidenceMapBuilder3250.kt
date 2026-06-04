package com.dg.precaldnp.facepipeline.construction

import android.graphics.PointF
import android.graphics.RectF
import android.util.Log
import com.dg.precaldnp.facepipeline.common.DnpCoordinateContract3250
import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import com.dg.precaldnp.facepipeline.common.DnpAuthority3250
import com.dg.precaldnp.facepipeline.common.DnpPipelineStage3250
import com.dg.precaldnp.facepipeline.common.DnpStageTrace3250
object DnpEvidenceMapBuilder3250 {
    private const val TAG = "DnpEvidenceMapBuilder3250"

    // TODO(facepipeline-construction): DnpFacePipeline3250 is still the temporary
    // adapter for ROI/edge/mask/raw polyline assembly. Move the heavy construction
    // steps here once contract logs are stable.
    fun fromResolvedEvidence3250(evidence3250: EyeEvidenceMap3250): EyeEvidenceMap3250 = evidence3250

    fun fromResolvedPipelineInputs3250(
        eyeLabel3250: DnpEyeLabel3250,
        roiGlobal3250: RectF,
        roiW3250: Int,
        roiH3250: Int,
        grayRoiU83250: ByteArray?,
        edgeRoiU83250: ByteArray?,
        pupilGlobal3250: PointF,
        filGlobal3250: List<PointF>,
        rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        pxPerMmGuess3250: Float,
        source3250: String
    ): EyeEvidenceMap3250 {
        val pupilLocal3250 = PointF(
            pupilGlobal3250.x - roiGlobal3250.left,
            pupilGlobal3250.y - roiGlobal3250.top
        )

        val filLocal3250 = filGlobal3250.map {
            PointF(it.x - roiGlobal3250.left, it.y - roiGlobal3250.top)
        }

        val evidence3250 = EyeEvidenceMap3250(
            eyeLabel3250 = eyeLabel3250,
            roiGlobal3250 = roiGlobal3250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250,
            grayRoiU83250 = grayRoiU83250,
            edgeRoiU83250 = edgeRoiU83250,
            pupilLocal3250 = pupilLocal3250,
            filLocal3250 = filLocal3250,
            pxPerMmGuess3250 = pxPerMmGuess3250,
            rawPolys3250 = rawPolys3250,
            coordinateContract3250 = DnpCoordinateContract3250(
                space3250 = "ROI_LOCAL",
                roiGlobal3250 = roiGlobal3250,
                width3250 = roiW3250,
                height3250 = roiH3250,
                source3250 = source3250
            ),
            source3250 = source3250,
            reason3250 = "resolved_pipeline_inputs",
            trace3250 = DnpStageTrace3250(
                stage3250 = DnpPipelineStage3250.CONSTRUCTION,
                authority3250 = DnpAuthority3250.OBSERVED_EVIDENCE,
                source3250 = source3250,
                reason3250 = "common_hole_resolved_roi_edge_raw_polys_no_inner_no_scale"
            )
        )

        Log.d(
            TAG,
            "CONSTRUCTION_CONTRACT3250[${eyeLabel3250.wireName3250}] stage=construction source=$source3250 " +
                    "reason=resolved_pipeline_inputs fitState=NA roi=${formatRectF3250(roiGlobal3250)} " +
                    "rawPolys=${rawPolys3250.size} filPts=${filLocal3250.size} pupil=${formatPointF3250(pupilLocal3250)} " +
                    "coord=${evidence3250.coordinateContract3250.space3250}"
        )

        return evidence3250
    }

    private fun formatRectF3250(r3250: RectF?): String =
        if (r3250 == null) "{null}" else "{l=%.1f,t=%.1f,r=%.1f,b=%.1f,w=%.1f,h=%.1f}".format(
            java.util.Locale.US,
            r3250.left,
            r3250.top,
            r3250.right,
            r3250.bottom,
            r3250.width(),
            r3250.height()
        )

    private fun formatPointF3250(p3250: PointF?): String =
        p3250?.let { "(%.1f,%.1f)".format(java.util.Locale.US, it.x, it.y) } ?: "null"
}

