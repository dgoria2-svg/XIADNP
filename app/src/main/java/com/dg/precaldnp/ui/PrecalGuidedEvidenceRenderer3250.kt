package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.PointF
import com.dg.precaldnp.vision.PrecalGuidedEvidence3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250

/**
 * Legacy source-compatible entrypoint. All provenance image/JSON diagnostics
 * were retired for production. This method MUST NOT allocate or persist data.
 * Geometric evidence and FIL selection are calculated elsewhere; nothing from
 * this renderer contributes to measurement, DNP, BOX, PDF or OMA.
 */
object PrecalGuidedEvidenceRenderer3250 {
    data class Eye3250(
        val side3250:String,
        val left3250:Int,
        val top3250:Int,
        val evidence3250:PrecalGuidedEvidence3250.Result3250,
        val polys3250:List<EdgeMapPolylineDebug3250.Polyline3250>
    )

    @Suppress("UNUSED_PARAMETER")
    fun save3250(
        ctx:Context,
        frame:PrecalGuidedEvidence3250.Frame3250,
        eyes:List<Eye3250>,
        odPupilGlobal3250:PointF,
        oiPupilGlobal3250:PointF,
        odPupilReal3250:Boolean,
        oiPupilReal3250:Boolean,
        hboxMm3250:Float,
        faceScaleOd3250:Float,
        faceScaleOi3250:Float
    ) = Unit
}
