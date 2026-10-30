package com.dg.precaldnp.ui

import com.dg.precaldnp.vision.FaceDepthAudit3250

/** Relative model depth converted using the final image scale. The reference
 * is nasal-bridge skin to iris; this is not cornea to the posterior lens. */
internal object WorkMaskVertexEstimate3250 {
    const val SOURCE3250="RELATIVE_IRIS_BRIDGE_Z_USING_FINAL_POSE_ESTIMATE"
    data class Estimate3250(val odMm3250:Double=Double.NaN,val oiMm3250:Double=Double.NaN,
        val source3250:String="UNAVAILABLE")
    fun calculate3250(depth:FaceDepthAudit3250?,width:Int,pxPerMmX:Double,
        visualLeftIsOd:Boolean,odReal:Boolean,oiReal:Boolean):Estimate3250 {
        if(depth?.valid3250!=true||width<=0||!pxPerMmX.isFinite()||pxPerMmX<=0.0)return Estimate3250()
        fun eye(z:Float):Double {
            val delta=z.toDouble()-depth.bridgeZ3250
            return if(delta.isFinite()&&delta>=0.0&&delta<.20)delta*width/pxPerMmX else Double.NaN
        }
        val l=eye(depth.visualLeftIrisZ3250);val r=eye(depth.visualRightIrisZ3250)
        return Estimate3250(if(odReal)(if(visualLeftIsOd)l else r)else Double.NaN,
            if(oiReal)(if(visualLeftIsOd)r else l)else Double.NaN,SOURCE3250)
    }
}
