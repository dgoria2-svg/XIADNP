package com.dg.precaldnp.ui

import org.opencv.core.Mat
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.imgproc.Imgproc

/**
 * Only renders real, per-eye PRECAL Video3D LK observations.
 * A numbered track is NOT a verified physical inner-face rim point.
 * IDs are stable across the three keyframes of one captured session,
 * not across sessions and not interchangeable with FIL vertices.
 */
internal object PrecalVideo3dPointOverlay3250 {
    data class PointTrack3250(
        val id3250:String,
        val imageSide3250:String,
        val baselineA3250:Point,
        val holdout3250:Point,
        val baselineB3250:Point,
        val triangulated3250:Boolean,
        val holdoutReprojected3250:Point?
    )

    private fun putText3250(
        display3250:Mat,at3250:Point,value3250:String,
        color3250:Scalar,scale3250:Double=.43
    ) {
        Imgproc.putText(display3250,value3250,
            Point(at3250.x+5,at3250.y-6),
            Imgproc.FONT_HERSHEY_SIMPLEX,scale3250,
            Scalar(0.0,0.0,0.0),3)
        Imgproc.putText(display3250,value3250,
            Point(at3250.x+5,at3250.y-6),
            Imgproc.FONT_HERSHEY_SIMPLEX,scale3250,color3250,1)
    }

    fun render3250(
        gray3250:Mat,
        fourMarkerCenters3250:List<Point>,
        points3250:List<PointTrack3250>,
        role3250:String,
        background3250:Mat?=null
    ):Mat {
        val display3250=if(background3250==null)Mat().also {
            Imgproc.cvtColor(gray3250,it,Imgproc.COLOR_GRAY2BGR)
        } else background3250.clone()

        val green3250=Scalar(0.0,255.0,0.0)
        val amber3250=Scalar(0.0,175.0,255.0)
        val red3250=Scalar(0.0,0.0,255.0)
        val cyan3250=Scalar(255.0,255.0,0.0)
        if(fourMarkerCenters3250.size==4) {
            val markerLabels3250=listOf("TL","TR","BR","BL")
            for(i3250 in 0..3) {
                val at3250=fourMarkerCenters3250[i3250]
                Imgproc.rectangle(display3250,
                    Point(at3250.x-7,at3250.y-7),
                    Point(at3250.x+7,at3250.y+7),green3250,1)
                putText3250(display3250,at3250,markerLabels3250[i3250],
                    green3250,.30)
            }
        }

        for(track3250 in points3250) {
            val p3250=when(role3250) {
                "baseline_A" ->track3250.baselineA3250
                "holdout" ->track3250.holdout3250
                "baseline_B" ->track3250.baselineB3250
                else ->error("VIDEO3D_UNKNOWN_KEYFRAME_ROLE_$role3250")
            }
            val color3250=if(track3250.triangulated3250)green3250 else amber3250
            Imgproc.circle(display3250,p3250,4,color3250,2)
            putText3250(display3250,p3250,track3250.id3250,color3250)
            // On the third (holdout) view draw separately the reprojected
            // 3D prediction; red cross = projected candidate, circle = LK.
            if(role3250=="holdout") {
                track3250.holdoutReprojected3250?.let { pred3250 ->
                    Imgproc.drawMarker(display3250,pred3250,red3250,
                        Imgproc.MARKER_TILTED_CROSS,9,1)
                }
            }
        }
        Imgproc.putText(display3250,"$role3250: GREEN=3D CANDIDATE AMBER=2D ONLY",
            Point(10.0,21.0),Imgproc.FONT_HERSHEY_SIMPLEX,.38,
            Scalar(0.0,0.0,0.0),3)
        Imgproc.putText(display3250,"$role3250: GREEN=3D CANDIDATE AMBER=2D ONLY",
            Point(10.0,21.0),Imgproc.FONT_HERSHEY_SIMPLEX,.38,
            cyan3250,1)
        if(role3250=="holdout") {
            Imgproc.putText(display3250,"RED X = reprojection of candidate XYZ",
                Point(10.0,40.0),Imgproc.FONT_HERSHEY_SIMPLEX,.37,
                red3250,1)
        }
        return display3250
    }
}
