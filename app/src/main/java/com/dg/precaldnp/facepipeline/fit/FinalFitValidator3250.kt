package com.dg.precaldnp.facepipeline.fit

import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import com.dg.precaldnp.facepipeline.common.DnpFitState3250
import com.dg.precaldnp.vision.PolyArcFilFit3250

object FinalFitValidator3250 {
    fun validate3250(
        eyeLabel3250: DnpEyeLabel3250,
        result3250: PolyArcFilFit3250.Result3250,
        estimateAvailable3250: Boolean
    ): EyeFitResult3250 {
        val final3250 = result3250.finalFilFit3250
        val validForMetrics3250 = final3250?.valid3250 == true && final3250.metricValid3250
        val drawable3250 = result3250.fittedFilLocal3250.size >= 2 ||
            (final3250?.fittedFilGlobal3250?.size ?: 0) >= 2
        val state3250 = when {
            validForMetrics3250 -> DnpFitState3250.VALID_FIT
            drawable3250 -> DnpFitState3250.INVALID_BUT_DRAWABLE
            estimateAvailable3250 -> DnpFitState3250.NO_FIT_ESTIMATE
            else -> DnpFitState3250.NO_RESULT
        }
        val source3250 = when (state3250) {
            DnpFitState3250.VALID_FIT -> final3250?.source3250 ?: "poly_arc_fil_fit_seed_locked"
            DnpFitState3250.INVALID_BUT_DRAWABLE -> "poly_arc_fil_fit_invalid_drawable"
            DnpFitState3250.NO_FIT_ESTIMATE -> "poly_arc_fil_fit_missing_estimate"
            DnpFitState3250.NO_RESULT -> "poly_arc_fil_fit_missing"
        }
        return EyeFitResult3250(
            eyeLabel3250 = eyeLabel3250,
            state3250 = state3250,
            result3250 = result3250,
            finalFit3250 = final3250,
            drawableLocal3250 = result3250.fittedFilLocal3250,
            metricGlobal3250 = if (validForMetrics3250) final3250?.fittedFilGlobal3250 else null,
            metricAllowed3250 = validForMetrics3250,
            pxPerMm3250 = final3250?.pxPerMm3250?.takeIf { validForMetrics3250 && it.isFinite() && it > 1e-6f },
            source3250 = source3250,
            reason3250 = final3250?.reason3250 ?: result3250.reason3250
        )
    }
}
