package com.dg.precaldnp.ui

import com.dg.precaldnp.model.PrecalFrontalPrior3250
import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import com.dg.precaldnp.vision.PrecalWholeFrameSimilarity3250

/** Keep the measured 00 row intact. WorkMatch uses the two normalized
 * radial extrema for positioning only, just as its template does. */
internal object PrecalFaceReference3250 {
    fun forMatch(prior:PrecalFrontalPrior3250):PrecalFrontalPrior3250 {
        val observed=prior.frame00Bridge3250 ?: return prior
        require(PrecalBridgeOutput3250.fromFrame003250(observed)!=null) {
            "WORKMATCH_NO_PRECAL_BRIDGE_REFERENCE"
        }
        require(prior.normalizedFilAxes3250) { "WORKMATCH_PRECAL_AXES_MISSING" }
        val radial=requireNotNull(PrecalWholeFrameSimilarity3250.measureBridge3250(
            prior.radialLeft3250,prior.radialRight3250,prior.pxPerMm3250
        )) { "WORKMATCH_NO_OBSERVED_PRECAL_BRIDGE_CONTACTS" }
        val a=radial.leftNasal3250
        val b=radial.rightNasal3250
        return prior.copy(
            bridgeCenter3250=Point3250((a.x3250+b.x3250)*.5f,(a.y3250+b.y3250)*.5f),
            bridgeGapMm3250=radial.boxingGapMm3250)
    }
}
