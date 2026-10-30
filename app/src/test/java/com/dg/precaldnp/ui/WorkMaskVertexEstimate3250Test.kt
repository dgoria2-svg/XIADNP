package com.dg.precaldnp.ui
import com.dg.precaldnp.vision.FaceDepthAudit3250
import kotlin.math.abs
class WorkMaskVertexEstimate3250Test {
 @org.junit.Test fun calculatedDepthKeepsUnitsSidesAndMissingDataExplicit() {
 val depth=FaceDepthAudit3250.fromRaw3250(-.05231585f,-.021355994f,.00060909154f,.0007764503f,1L)
 val a=WorkMaskVertexEstimate3250.calculate3250(depth,3024,4.667061784167974,true,true,true)
 check(abs(a.odMm3250-14.23217)<.0001&&abs(a.oiMm3250-14.34061)<.0001)
 val b=WorkMaskVertexEstimate3250.calculate3250(depth,3024,4.667061784167974,false,true,true)
 check(a.odMm3250==b.oiMm3250&&a.oiMm3250==b.odMm3250)
 check(WorkMaskVertexEstimate3250.calculate3250(depth,3024,4.6,true,false,true).odMm3250.isNaN())
 check(WorkMaskVertexEstimate3250.calculate3250(depth,3024,Double.NaN,true,true,true).odMm3250.isNaN())
 check(WorkMaskVertexEstimate3250.calculate3250(null,3024,4.6,true,true,true).odMm3250.isNaN())
 val negative=depth.copy(bridgeZ3250=.1f)
 check(WorkMaskVertexEstimate3250.calculate3250(negative,3024,4.6,true,true,true).odMm3250.isNaN())
 println("PASS calculated depth: axes association, final-pose scale, missing eye, missing/invalid Z; no truth-field assignment")
}

}
