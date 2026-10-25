package com.dg.precaldnp.vision

import kotlin.math.roundToInt

object PrecalGuidedPolyline3250 {
    fun extract3250(selection:PrecalGuidedEvidence3250.Result3250?,pose:PrecalGuidedEvidence3250.Pose3250?,
        extractSelection:()->EdgeMapPolylineDebug3250.Result3250):EdgeMapPolylineDebug3250.Result3250 {
        requireNotNull(selection) { "precal_rgb_composition_required_before_polyline_extraction" }
        requireNotNull(pose) { "precal_rgb_registration_required_before_polyline_extraction" }
        val raw=extractSelection()
        require(raw.width==selection.width3250&&raw.height==selection.height3250)
        return raw.copy(polylines=annotate3250(raw.polylines,selection,pose))
    }

    fun annotate3250(polys:List<EdgeMapPolylineDebug3250.Polyline3250>, result:PrecalGuidedEvidence3250.Result3250,
        pose:PrecalGuidedEvidence3250.Pose3250):List<EdgeMapPolylineDebug3250.Polyline3250> = polys.map { poly ->
        val points=poly.pointsLocal.map { point ->
            val x=point.x.roundToInt();val y=point.y.roundToInt()
            require(x in 0 until result.width3250&&y in 0 until result.height3250)
            result.point3250(x,y).also { require(it.origin3250!=PrecalGuidedEvidence3250.Origin3250.NONE) {
                "polyline_point_has_no_observed_or_recovered_image_evidence"
            } }
        }
        poly.copy(precalEvidence3250=PrecalGuidedEvidence3250.PolylineEvidence3250(points,pose))
    }
}

