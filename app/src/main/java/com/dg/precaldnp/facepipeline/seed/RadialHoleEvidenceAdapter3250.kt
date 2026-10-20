package com.dg.precaldnp.facepipeline.seed

import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250

/** Geometry and provenance cross the existing V9 input boundary together. */
object RadialHoleEvidenceAdapter3250 {
    fun contact3250(c:IrisRadialHole3250.RadialContact3250)=RadialHoleContactProposal3250(
        c.contactLocal3250.x,c.contactLocal3250.y,c.thetaDeg3250,c.distPx3250,c.sourcePolyIndex3250,
        c.sourceSegIndex3250,c.orientation3250,c.accepted3250,c.reason3250,c.rayZone3250,
        c.hitRank3250,c.rayIndex3250,c.precalEvidence3250)
    fun source3250(index:Int,poly:EdgeMapPolylineDebug3250.Polyline3250)=
        RadialHoleSourcePolyProposal3250(index,poly.pointsLocal,poly.precalEvidence3250)
}
