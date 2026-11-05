package com.dg.precaldnp.ui

import android.graphics.Matrix
import kotlin.math.hypot

/**
 * View-only physical A4 projection. Four detected marker centers determine
 * the paper corners and the printed 180x80 mm frame by a 4-point homography.
 * No px/mm, CameraX zoom, circle radius, Hough or capture decisions modified.
 */
internal object LiveA4PreviewProjection3250 {
    // Marker centers (not outer square edges), in actual A4 mm.
    // Their midpoint is the reference-circle center (105, 91.805).
    private val MARKERS_MM3250=floatArrayOf(
        30f,16.805f, 180f,16.805f, 180f,166.805f, 30f,166.805f
    )
    private val PAPER_MM3250=floatArrayOf(
        0f,0f, 210f,0f, 210f,297f, 0f,297f
    )
    private val FRAME_MM3250=floatArrayOf(
        15f,190f, 195f,190f, 195f,270f, 15f,270f
    )

    data class Projected3250(
        val paper3250:FloatArray,
        val frame3250:FloatArray,
        val circleCentreErrorPx3250:Float,
        val circleRadiusErrorFraction3250:Float
    )

    fun project3250(
        markerCentresView3250:FloatArray,
        observedCircleCx3250:Float,
        observedCircleCy3250:Float,
        observedCircleRadiusPx3250:Float
    ):Projected3250? {
        if(markerCentresView3250.size!=8||
            markerCentresView3250.any{!it.isFinite()}||
            !observedCircleCx3250.isFinite()||
            !observedCircleCy3250.isFinite()||
            !observedCircleRadiusPx3250.isFinite()||
            observedCircleRadiusPx3250<=0f)return null

        val homography3250=Matrix()
        if(!homography3250.setPolyToPoly(MARKERS_MM3250,0,markerCentresView3250,0,4))
            return null

        fun mapped3250(pts3250:FloatArray):FloatArray? {
            val copy3250=pts3250.copyOf()
            homography3250.mapPoints(copy3250)
            return copy3250.takeIf{it.all(Float::isFinite)}
        }
        val refCircle3250=mapped3250(floatArrayOf(
            105f,91.805f, 155f,91.805f, 105f,141.805f))?:return null
        val error3250=hypot(refCircle3250[0]-observedCircleCx3250,
            refCircle3250[1]-observedCircleCy3250)
        val xRadius3250=hypot(refCircle3250[2]-refCircle3250[0],
            refCircle3250[3]-refCircle3250[1])
        val yRadius3250=hypot(refCircle3250[4]-refCircle3250[0],
            refCircle3250[5]-refCircle3250[1])
        val ratioError3250=kotlin.math.abs(
            (xRadius3250+yRadius3250)*.5f/observedCircleRadiusPx3250-1f)
        // These are consistency gates for DRAWING ONLY. A false quadrilateral
        // is never accepted as calibration evidence for the photograph.
        if(error3250>observedCircleRadiusPx3250*.55f||
            ratioError3250>.30f)return null
        val paper3250=mapped3250(PAPER_MM3250)?:return null
        val frame3250=mapped3250(FRAME_MM3250)?:return null
        return Projected3250(paper3250,frame3250,error3250,ratioError3250)
    }
}
