package com.dg.precaldnp.ui

import android.util.Log
import com.dg.precaldnp.model.PrecalFrontalPrior3250
import com.dg.precaldnp.vision.FullPhotoScale3250

/** Calibrates on complete selected captures before any WorkMask/RGB crop is built. */
internal object FullPhotoComparisonInput3250 {
    fun build3250(prior:PrecalFrontalPrior3250,face:FullPhotoScale3250.Frame3250?,width:Int,height:Int,
        iris:DnpFacePipeline3250.IrisPack3250,pm:DnpFacePipeline3250.PupilsMidPack3250):FullPhotoScale3250.Relation3250 {
        val f=requireNotNull(face) {"FACE_FULL_PHOTO_GEOMETRY_MISSING: repetir captura; fallback=false"}
        require(f.width3250==width&&f.height3250==height) {"FACE_FULL_PHOTO_PIXEL_GRID_MISMATCH"}
        val p=requireNotNull(prior.fullPhotoGeometry3250) {"PRECAL_FRONT_FULL_PHOTO_GEOMETRY_MISSING: repetir Precal; fallback=false"}
        require(p.valid3250) {"PRECAL_FRONT_FULL_PHOTO_GEOMETRY_INVALID"}
        val pre=FullPhotoScale3250.Frame3250(p.decodedWidthPx3250,p.decodedHeightPx3250,
            p.fxDecodedPx3250,p.fyDecodedPx3250,"PRECAL_FRONT_SOLVEPNP_${p.cameraId3250}",0L)
        val leftIsOd=pm.pupilOdForRoi.x<pm.pupilOiForRoi.x
        val diameters=ArrayList<Double>()
        fun add(real:Boolean,value:Float?) {
            if(!real)return
            require(value!=null&&value.isFinite()&&value>1f) {"FACE_FULL_PHOTO_REAL_EYE_IRIS_MISSING"}
            diameters.add(value.toDouble())
        }
        add(if(leftIsOd)pm.odOkReal else pm.oiOkReal,iris.leftIrisDiameterPx3250)
        add(if(leftIsOd)pm.oiOkReal else pm.odOkReal,iris.rightIrisDiameterPx3250)
        require(diameters.isNotEmpty()) {"FACE_FULL_PHOTO_NO_REAL_IRIS"}
        val depth=FullPhotoScale3250.irisDepth3250(f,diameters.average())
        return FullPhotoScale3250.relate3250(pre,p.tzPaperToCameraMm3250,f,depth).also {r->
            Log.i("FULL_PHOTO_SCALE3250","precal=${pre.width3250}x${pre.height3250} face=${width}x$height " +
                "precalFx=${pre.fx3250} precalFy=${pre.fy3250} faceFx=${f.fx3250} faceFy=${f.fy3250} " +
                "precalDepthMm=${r.precalDepthMm3250} faceDepthMm=$depth stillTimestamp=${f.timestamp3250} " +
                "irisDiametersPx=$diameters cameraSource=${f.source3250} scaleSource=${FullPhotoScale3250.SOURCE3250} " +
                "precalPxmmX=${r.precalPxmmX3250} precalPxmmY=${r.precalPxmmY3250} " +
                "facePxmmX=${r.facePxmmX3250} facePxmmY=${r.facePxmmY3250} baselinePxmm=${r.facePxmm3250} " +
                "rawRatioX=${r.rawPhotoRatioX3250} rawRatioY=${r.rawPhotoRatioY3250} " +
                "faceFieldMm=${r.faceWidthMm3250}x${r.faceHeightMm3250} " +
                "irisPlaneEstimate=true framePlaneDepthMeasured=false independentCalibration=false fallback=false")
        }
    }
}
