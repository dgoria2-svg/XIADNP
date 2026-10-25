package com.dg.precaldnp.vision

import android.graphics.PointF

/** Search seeds are never metric pupils. Presence flags remain the sole pupil authority. */
object PrecalSearchReferences3250 {
    data class References3250(val od3250: PointF,val oi3250: PointF,val source3250: String,
        val odPupilReal3250: Boolean,val oiPupilReal3250: Boolean)
    fun roiSeeds3250(odReal: Boolean,oiReal: Boolean,od: PointF,oi: PointF,
        midX: Float,bridgeY: Float,boxOd: PointF,boxOi: PointF): Pair<PointF,PointF> {
        if(!odReal && !oiReal)return boxOd to boxOi
        val real=if(odReal)od else oi
        return (if(odReal)od else PointF(2*midX-real.x,bridgeY)) to
            (if(oiReal)oi else PointF(2*midX-real.x,bridgeY))
    }
    fun build3250(priorPresent: Boolean,odReal: Boolean,oiReal: Boolean,
        od: PointF,oi: PointF,seedOd: PointF,seedOi: PointF,
        centerOd: PointF,centerOi: PointF): References3250? {
        if(!priorPresent)return null
        return when {
            odReal && oiReal -> References3250(od,oi,"MEASURED_PUPIL_LINE",true,true)
            odReal || oiReal -> References3250(seedOd,seedOi,"MONOCULAR_ROI_SEARCH_PRIOR",odReal,oiReal)
            else -> References3250(centerOd,centerOi,"ROI_CENTERS_SEARCH_PRIOR",false,false)
        }
    }
}
