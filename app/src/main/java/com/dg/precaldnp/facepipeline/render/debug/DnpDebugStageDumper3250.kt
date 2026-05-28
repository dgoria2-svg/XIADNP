package com.dg.precaldnp.facepipeline.render.debug

import android.util.Log

object DnpDebugStageDumper3250 {
    private const val TAG = "DnpDebugStageDumper3250"

    fun passthrough3250(input3250: DnpRenderInput3250): DnpRenderInput3250 = input3250

    fun dumpStage3250(
        label3250: String,
        eyeLabel3250: String,
        source3250: String,
        reason3250: String,
        fitState3250: String = "NA",
        hasFit3250: Boolean,
        usesFilGeometry3250: Boolean,
        usesFinalFit3250: Boolean,
        seedValidated3250: String,
        name3250: String,
        observedPolys3250: Int? = null,
        fitPts3250: Int? = null,
        filPts3250: Int? = null
    ) {
        Log.d(
            TAG,
            "$label3250[$eyeLabel3250] stage=debug source=$source3250 reason=$reason3250 " +
                "fitState=$fitState3250 hasFit=$hasFit3250 usesFilGeometry=$usesFilGeometry3250 " +
                "usesFinalFit=$usesFinalFit3250 seedValidated=$seedValidated3250 name=$name3250 " +
                "observedPolys=${observedPolys3250 ?: "NA"} fitPts=${fitPts3250 ?: "NA"} filPts=${filPts3250 ?: "NA"}"
        )
    }
}
