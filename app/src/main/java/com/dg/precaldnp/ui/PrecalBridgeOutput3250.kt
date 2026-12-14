package com.dg.precaldnp.ui

import com.dg.precaldnp.model.PrecalFrontalPrior3250
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Display-only bridge labels, both from the same independently observed
 * physical nasal-wall minimum. FIL supplies only search X, never Y.
 *
 * NOMINAL: rounded integer min between observed physical internal walls.
 * OMA: UNROUNDED physical min minus bilateral half-wall corrections
 *      capped at 0.6 mm PER SIDE. Never derive OMA from FIL bridge.
 *
 * Does not modify official FIL, OMA geometry, BOX, FACE, or DNP metrics.
 */
internal object PrecalBridgeOutput3250 {
    data class Values3250(
        val nominalMm3250: Int,
        val omaMm3250: Double,
        val minInternalMm3250: Double,
        val totalCorrectionMm3250: Double
    )

    // The 00 opening is measured once. Only the nominal size is rounded.
    // DBL keeps the original bilateral half-wall rule and the original precision.
    data class Frame00Values(val bridgeSizeMm:Int,val dblMm:Double?)

    fun fromFrame003250(m:PrecalFrontalPrior3250.Frame00Bridge3250):Frame00Values? {
        if(m.support<=0||!m.openingMm.isFinite()||m.openingMm<=0f)return null
        val nominal=m.openingMm.roundToInt()
        val opening=m.openingMm.toDouble()
        val l=m.leftWallMm.toDouble()
        val r=m.rightWallMm.toDouble()
        if(!m.freeMm.isFinite()||m.freeMm<=0f||!l.isFinite()||!r.isFinite()||
            l<.3||r<.3||abs(opening-m.freeMm-l-r)>.015)
            return Frame00Values(nominal,null)
        val dbl=opening-min(l*.5,.6)-min(r*.5,.6)
        return Frame00Values(nominal,dbl.takeIf{it.isFinite()&&it>0.0})
    }

    fun fromPhysical3250(
        physical3250: PrecalFrontalPrior3250.PhysicalBridge3250?
    ): Values3250? {
        if(physical3250==null ||
            physical3250.status3250!="OBSERVED_PHYSICAL_BRIDGE_AUDIT_ONLY")return null

        val minInternal3250=physical3250.minInternalWallsMm3250.toDouble()
        val wallL3250=physical3250.leftWallMm3250.toDouble()
        val wallR3250=physical3250.rightWallMm3250.toDouble()
        val corrL3250=physical3250.leftCorrectionMm3250.toDouble()
        val corrR3250=physical3250.rightCorrectionMm3250.toDouble()
        if(!minInternal3250.isFinite()||minInternal3250<=0.0 ||
            !wallL3250.isFinite()||wallL3250<.3 ||
            !wallR3250.isFinite()||wallR3250<.3 ||
            !corrL3250.isFinite()||corrL3250<0.0||corrL3250>.60001 ||
            !corrR3250.isFinite()||corrR3250<0.0||corrR3250>.60001)return null

        // Retain the observed physical correction; never recompute an
        // alternative from face geometry or an unverified opposite side.
        val sum3250=corrL3250+corrR3250
        val oma3250=physical3250.physicalOmaBridgeMm3250.toDouble()
        if(abs(corrL3250-min(wallL3250*.5,.6))>.015 ||
           abs(corrR3250-min(wallR3250*.5,.6))>.015 ||
           !physical3250.proposedCorrectionMm3250.isFinite() ||
           abs(sum3250-physical3250.proposedCorrectionMm3250.toDouble())>.015 ||
           abs(oma3250-(minInternal3250-sum3250))>.015)return null
        if(!oma3250.isFinite()||oma3250<=0.0)return null
        return Values3250(minInternal3250.roundToInt(),oma3250,
            minInternal3250,sum3250)
    }
}
