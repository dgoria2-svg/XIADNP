package com.dg.precaldnp.ui

import android.graphics.PointF
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.Rect
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Preview-only, lightweight detection of the FOUR black concentric square
 * fiducials of the 3250 A4. No Otsu, no still-photo rectification and no
 * authority over radius, px/mm or capture acceptance.
 *
 * Their centres are physically 150 mm apart, around the printed 100 mm circle:
 * TL, TR, BR, BL. The high-resolution TemplateGeometryRectifier3250 continues
 * to make every actual rectification/calibration decision after capture.
 */
internal object LiveA4MarkerGuide3250 {
    data class Observed3250(
        val centers3250:List<PointF>, // TL TR BR BL in IMAGE ANALYSIS buffer
        val quality3250:Float
    )

    private data class Candidate3250(val center3250:PointF,val width3250:Float,
                                      val quality3250:Float)

    fun detect3250(
        gray3250:Mat, circle3250:LiveGuideCircleChoice3250.Circle3250
    ):Observed3250? {
        if(gray3250.empty() || gray3250.type()!=CvType.CV_8UC1)return null
        val r3250=circle3250.radius3250
        if(!r3250.isFinite()||r3250<8f)return null

        // No independent scale guess. The circle is used only to locate four
        // small search windows; the actual A4 outline comes from the squares.
        val positions3250=listOf(
            PointF(circle3250.x3250-1.5f*r3250,circle3250.y3250-1.5f*r3250),
            PointF(circle3250.x3250+1.5f*r3250,circle3250.y3250-1.5f*r3250),
            PointF(circle3250.x3250+1.5f*r3250,circle3250.y3250+1.5f*r3250),
            PointF(circle3250.x3250-1.5f*r3250,circle3250.y3250+1.5f*r3250)
        )
        val candidates3250=positions3250.map{candidate3250(gray3250,it,r3250)?:return null}
        val centers3250=candidates3250.map{it.center3250}
        val widths3250=candidates3250.map{it.width3250}
        val ratio3250=widths3250.maxOrNull()!!/widths3250.minOrNull()!!
        if(ratio3250>1.9f)return null

        fun gap3250(i3250:Int,j3250:Int)=hypot(
            centers3250[i3250].x-centers3250[j3250].x,
            centers3250[i3250].y-centers3250[j3250].y)
        val sides3250=listOf(gap3250(0,1),gap3250(1,2),
            gap3250(2,3),gap3250(3,0))
        // Geometry guard: no arbitrary group of four dark marks is sufficient.
        if(sides3250.any {it<2.25f*r3250||it>3.9f*r3250})return null
        if(sides3250.maxOrNull()!!/sides3250.minOrNull()!!>1.5f)return null
        val mx3250=centers3250.sumOf {it.x.toDouble()}.toFloat()*.25f
        val my3250=centers3250.sumOf {it.y.toDouble()}.toFloat()*.25f
        if(hypot(mx3250-circle3250.x3250,my3250-circle3250.y3250)>r3250*.65f)
            return null
        val signed3250=(centers3250[1].x-centers3250[0].x)*
            (centers3250[3].y-centers3250[0].y)-
            (centers3250[1].y-centers3250[0].y)*
            (centers3250[3].x-centers3250[0].x)
        if(signed3250<r3250*r3250*4f)return null
        return Observed3250(centers3250,
            candidates3250.map{it.quality3250}.average().toFloat())
    }

    private fun candidate3250(gray3250:Mat, expected3250:PointF,r3250:Float):Candidate3250? {
        val half3250=max(14f,r3250*.74f).toInt()
        val l3250=max(0,expected3250.x.toInt()-half3250)
        val t3250=max(0,expected3250.y.toInt()-half3250)
        val rr3250=min(gray3250.cols(),expected3250.x.toInt()+half3250+1)
        val bb3250=min(gray3250.rows(),expected3250.y.toInt()+half3250+1)
        if(rr3250-l3250<12 || bb3250-t3250<12)return null
        val crop3250=gray3250.submat(Rect(l3250,t3250,rr3250-l3250,bb3250-t3250))
        val blurred3250=Mat()
        val binary3250=Mat()
        val hierarchy3250=Mat()
        val contours3250=ArrayList<MatOfPoint>()
        try {
            Imgproc.GaussianBlur(crop3250,blurred3250,Size(3.0,3.0),0.0)
            Imgproc.adaptiveThreshold(blurred3250,binary3250,255.0,
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                Imgproc.THRESH_BINARY_INV,15,7.0)
            Imgproc.findContours(binary3250,contours3250,hierarchy3250,
                Imgproc.RETR_TREE,Imgproc.CHAIN_APPROX_SIMPLE)
            var best3250:Candidate3250?=null
            for(i3250 in contours3250.indices) {
                val rect3250=Imgproc.boundingRect(contours3250[i3250])
                val ww3250=rect3250.width.toFloat()
                val hh3250=rect3250.height.toFloat()
                if(ww3250<r3250*.17f||hh3250<r3250*.17f ||
                    ww3250>r3250*.82f||hh3250>r3250*.82f)continue
                val aspect3250=ww3250/hh3250
                if(aspect3250<.72f||aspect3250>1.38f)continue
                val center3250=PointF(l3250+rect3250.x+ww3250*.5f,
                    t3250+rect3250.y+hh3250*.5f)
                val distance3250=hypot(center3250.x-expected3250.x,
                    center3250.y-expected3250.y)
                if(distance3250>r3250*.58f)continue
                val fill3250=Imgproc.contourArea(contours3250[i3250])/(ww3250*hh3250)
                if(fill3250<.60 || fill3250>1.12)continue
                // Official fiducials are nested black/white/black squares.
                // A simple black corner or letter is not acceptable evidence.
                val child3250=hierarchy3250.get(0,i3250)?.getOrNull(2)?.toInt()?:-1
                if(child3250<0)continue
                val sizeRatio3250=(ww3250+hh3250)*.5f/r3250
                val score3250=(1f-distance3250/(r3250*.58f))*.6f+
                    (1f-abs(1f-aspect3250))*.2f+
                    (1f-abs(.43f-sizeRatio3250).coerceAtMost(.43f)/.43f)*.2f
                val candidate3250=Candidate3250(center3250,
                    (ww3250+hh3250)*.5f,score3250)
                if(best3250==null||candidate3250.quality3250>best3250.quality3250)
                    best3250=candidate3250
            }
            return best3250
        } finally {
            contours3250.forEach{it.release()}
            hierarchy3250.release()
            binary3250.release()
            blurred3250.release()
            crop3250.release()
        }
    }
}
