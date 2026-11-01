package com.dg.precaldnp.ui

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** Search window only. Nominal mm use pupil span/65, never a metric calibration. */
internal object PupilSearchRoi3250 {
    const val POLICY3250="PUPIL_GUESS_180X80_35_65"
    const val CALIBRATED_POLICY3250="FULL_PHOTO_SCALE_180X80_35_65"
    const val WIDTH_MM3250=180f
    const val HEIGHT_MM3250=80f
    const val ABOVE_FRACTION3250=.35

    data class Layout3250(val left3250:Int,val top3250:Int,val right3250:Int,val bottom3250:Int,
        val guess3250:Float,val requestedWidthPx3250:Int,val requestedHeightPx3250:Int,
        val requestedLeft3250:Int,val requestedTop3250:Int,
        val requestedRight3250:Int,val requestedBottom3250:Int,val clipped3250:Boolean,
        val scaleSource3250:String=POLICY3250)

    fun build3250(imageWidth:Int,imageHeight:Int,odX:Float,odY:Float,oiX:Float,oiY:Float):Layout3250 {
        return buildWithScale3250(imageWidth,imageHeight,odX,odY,oiX,oiY,abs(oiX-odX)/65f,POLICY3250)
    }

    fun buildCalibrated3250(imageWidth:Int,imageHeight:Int,odX:Float,odY:Float,oiX:Float,oiY:Float,
        fullPhotoPxmm:Float):Layout3250 {
        require(fullPhotoPxmm.isFinite()&&fullPhotoPxmm>0) {"PUPIL_ROI_MISSING_FULL_PHOTO_SCALE"}
        return buildWithScale3250(imageWidth,imageHeight,odX,odY,oiX,oiY,fullPhotoPxmm,CALIBRATED_POLICY3250)
    }

    private fun buildWithScale3250(imageWidth:Int,imageHeight:Int,odX:Float,odY:Float,oiX:Float,oiY:Float,
        guess:Float,scaleSource:String):Layout3250 {
        require(imageWidth>8&&imageHeight>8&&listOf(odX,odY,oiX,oiY).all {it.isFinite()}&&
            odX>=0&&odX<imageWidth&&oiX>=0&&oiX<imageWidth&&
            odY>=0&&odY<imageHeight&&oiY>=0&&oiY<imageHeight) {"PUPIL_ROI_INVALID_SEEDS"}
        val span=abs(oiX-odX)
        require(span>1f) {"PUPIL_ROI_INVALID_BASELINE"}
        val width=(WIDTH_MM3250*guess).roundToInt()
        val height=(HEIGHT_MM3250*guess).roundToInt()
        require(width>8&&height>8) {"PUPIL_ROI_TOO_SMALL"}
        val cx=(odX.toDouble()+oiX)/2;val cy=(odY.toDouble()+oiY)/2
        // Pixel-cover only: at most one extra pixel per dimension; no image resize.
        val l=floor(cx-width/2.0).toInt();val r=ceil(cx+width/2.0).toInt()
        val t=floor(cy-height*ABOVE_FRACTION3250).toInt()
        val b=ceil(cy+height*(1.0-ABOVE_FRACTION3250)).toInt()
        val left=l.coerceAtLeast(0);val right=r.coerceAtMost(imageWidth)
        val top=t.coerceAtLeast(0);val bottom=b.coerceAtMost(imageHeight)
        require(right-left>8&&bottom-top>8) {"PUPIL_ROI_EMPTY_AFTER_CLIP"}
        require(listOf(odX to odY,oiX to oiY).all {(x,y)->x>=left&&x<right&&y>=top&&y<bottom}) {
            "PUPIL_ROI_SEED_OUTSIDE_WINDOW"
        }
        return Layout3250(left,top,right,bottom,guess,width,height,l,t,r,b,
            left!=l||right!=r||top!=t||bottom!=b,scaleSource)
    }
}

