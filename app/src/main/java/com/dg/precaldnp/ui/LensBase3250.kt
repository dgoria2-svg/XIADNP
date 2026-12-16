package com.dg.precaldnp.ui

import org.json.JSONObject
import kotlin.math.abs

/** Capture-scoped evidence. Never infer a user choice from an initial UI default. */
internal object LensBase3250 {
    const val KEY="lensBaseC"
    fun profile(base:Double?):Int?=when {
        base==null || !base.isFinite() || base<3.0 -> null
        base<=6.0 -> 4
        else -> 8
    }

    fun evidence(token:String?,manifest:JSONObject):JSONObject {
        val lens=manifest.optJSONObject("evidenceReconstruction")?.optJSONObject("demolens_grid")
        val status=lens?.optString("status") ?: "NO_LENS"
        val edge=lens?.optJSONObject("freeEdgeFit")
        // Prefer the complete edge reconstruction. Registered profiles are a separate
        // measured source, never a substitute based on a nominal button value.
        val registered=lens?.optJSONObject("registeredGlobalFit")
        val useRegistered=edge?.optString("status")!=SweepLensFit3250.READY &&
            registered?.optString("status")==SweepLensFit3250.READY
        val fit=if(useRegistered)registered else edge
        val radius=fit?.optDouble("radiusMm",Double.NaN) ?: Double.NaN
        val base=fit?.optDouble("candidateBase",Double.NaN) ?: Double.NaN
        val rms=fit?.optDouble("rmsMm",Double.NaN) ?: Double.NaN
        val count=fit?.optInt("support") ?: 0
        val ok=!token.isNullOrBlank() && manifest.optBoolean("illuminationCompleted") &&
            fit?.optString("status")==SweepLensFit3250.READY && fit.optString("fitScope")=="GLOBAL_XYZ" &&
            radius.isFinite() && radius>0 && base.isFinite() && base>0 && abs(radius*base-530)<0.001 &&
            rms in 0.0..1.0 && count>0
        return JSONObject().put("token",token ?: JSONObject.NULL)
            .put("filSession",lens?.opt("fil_session_id") ?: JSONObject.NULL)
            .put("lensStatus",status).put("edgeStatus",edge?.opt("status") ?: JSONObject.NULL)
            .put("fitMethod",if(useRegistered)"REGISTERED_PROFILES" else if(edge!=null)"FREE_EDGE" else "NONE")
            .put("registeredStatus",registered?.opt("status") ?: JSONObject.NULL)
            .put("xyzSupport",count).put("globalRmsMm",rms.takeIf{it.isFinite()} ?: JSONObject.NULL)
            .put("measuredBase",if(ok)base else JSONObject.NULL)
            .put("measuredRadiusMm",if(ok)radius else JSONObject.NULL)
    }

    data class Decision(val measured:Double?,val manual:Int?,val evidence:JSONObject?) {
        val locked=measured!=null && measured<3.0
        val selected=if(locked)null else manual ?: profile(measured)
        // An explicit change recalculates the Precal preview. C always uses the measured value if present.
        val used=measured ?: selected?.toDouble()
        val preview=if(locked || manual==null)measured else manual.toDouble()
        fun write(out:JSONObject):JSONObject=out.put("base",used ?: JSONObject.NULL)
            .put("baseMeasured",measured!=null).put("measuredBase",measured ?: JSONObject.NULL)
            .put("baseSource",when {measured!=null->"MEASURED";manual!=null->"USER_SELECTED";else->"AWAITING_SELECTION"})
            .put("preselectedBase",profile(measured) ?: JSONObject.NULL)
            .put("selectorBase",selected ?: JSONObject.NULL).put("selectorEnabled",!locked)
            .put("manualSelection",manual ?: JSONObject.NULL)
            .put("radiusMm",used?.let{530.0/it} ?: JSONObject.NULL)
            .put("baseEvidence",evidence ?: JSONObject.NULL)
    }
    fun resolve(token:String?,evidence:JSONObject?,manual:Int?=null):Decision {
        val same=evidence?.takeIf{!token.isNullOrBlank() && it.optString("token")==token}
        val measured=same?.optDouble("measuredBase",Double.NaN)?.takeIf{it.isFinite() && it>0 && (530/it).isFinite()}
        return Decision(measured,manual?.takeIf{it==4 || it==8},same)
    }
}
