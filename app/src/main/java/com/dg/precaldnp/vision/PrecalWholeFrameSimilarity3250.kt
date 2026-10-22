package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import kotlin.math.*

/**
 * Experimental global frame: ONE uniform similarity for OD + bridge + OI.
 * The observed Precal outline is authoritative in its own calibrated source
 * coordinates; the face must not change the lens-to-bridge relationships.
 * Source radial points are not by themselves a verified OMA/FIL comparison.
 */
object PrecalWholeFrameSimilarity3250 {
    const val MAX_SCALE_DELTA3250 = .02f

    data class Pose3250(
        val tx3250: Float = 0f,
        val ty3250: Float = 0f,
        val rollDeg3250: Float = 0f,
        val scaleFactor3250: Float = 1f
    ) {
        init {
            require(tx3250.isFinite() && ty3250.isFinite() && rollDeg3250.isFinite())
            require(scaleFactor3250.isFinite() &&
                scaleFactor3250 in (1f-MAX_SCALE_DELTA3250)..(1f+MAX_SCALE_DELTA3250))
        }
    }

    data class Bridge3250(
        /** Horizontal gap between inner-rim boxing extrema. Not automatically frame DBL. */
        val boxingGapMm3250: Float,
        val leftNasal3250: Point3250,
        val rightNasal3250: Point3250
    )

    /**
     * Source is photographed from the inside: left contour lies at smaller X.
     * Horizontal boxing separation between the two observed INNER rims.
     * Do not substitute cross-to-cross 65 mm for a physical bridge measurement.
     */
    fun measureBridge3250(
        leftRim3250: List<Point3250?>,
        rightRim3250: List<Point3250?>,
        sourcePxPerMm3250: Float
    ): Bridge3250? {
        if (!sourcePxPerMm3250.isFinite() || sourcePxPerMm3250 <= 0f) return null
        val left=leftRim3250.filterNotNull().filter { it.x3250.isFinite() && it.y3250.isFinite() }
        val right=rightRim3250.filterNotNull().filter { it.x3250.isFinite() && it.y3250.isFinite() }
        if (left.size < 80 || right.size < 80) return null
        val a=left.maxByOrNull { it.x3250 } ?: return null
        val b=right.minByOrNull { it.x3250 } ?: return null
        val gap=(b.x3250-a.x3250)/sourcePxPerMm3250
        if (!gap.isFinite() || gap <= 0f || gap > 50f) return null
        return Bridge3250(gap,a,b)
    }

    data class Frame3250(
        val sourceCenter3250: Point3250,
        val targetCenterLocal3250: Point3250,
        val a3250: Float, val b3250: Float, val c3250: Float, val d3250: Float,
        val z3250: Float,
        val sourcePxPerMm3250: Float,
        val baseFacePxPerMm3250: Float
    ) {
        /** Both eyes AND bridge use this exact mapping, never per-eye anchoring. */
        fun map3250(p3250: Point3250, pose3250: Pose3250 = Pose3250()): Point3250 {
            val dx=p3250.x3250-sourceCenter3250.x3250
            val dy=p3250.y3250-sourceCenter3250.y3250
            val k=z3250*pose3250.scaleFactor3250
            val x=k*(a3250*dx+b3250*dy)
            val y=k*(c3250*dx+d3250*dy)
            val t=pose3250.rollDeg3250*PI/180.0
            val co=cos(t).toFloat();val si=sin(t).toFloat()
            return Point3250(
                targetCenterLocal3250.x3250+co*x-si*y+pose3250.tx3250,
                targetCenterLocal3250.y3250+si*x+co*y+pose3250.ty3250
            )
        }

        fun rays3250(points3250: List<Point3250?>, pose3250: Pose3250 = Pose3250()) =
            points3250.map { it?.let { p -> map3250(p,pose3250) } }

        fun projectedBridgeGapPx3250(bridge3250: Bridge3250, pose3250: Pose3250): Float {
            // Physical boxing gap scales uniformly. The horizontal component in
            // a tilted image is not necessarily equal to this metric distance.
            return bridge3250.boxingGapMm3250*baseFacePxPerMm3250*z3250*pose3250.scaleFactor3250
        }
    }

    fun build3250(
        sourceLeft3250: Point3250,sourceRight3250: Point3250,
        sourcePxPerMm3250: Float,
        pupilOd3250: Point3250,pupilOi3250: Point3250,
        roiLeft3250: Int,roiTop3250: Int,
        guess3250: Float,z3250: Float
    ): Frame3250? {
        if (!z3250.isFinite() || z3250 !in 1f..1.20f) return null
        val nominal=PrecalFrontProjection3250.build3250(
            sourceLeft3250,sourceRight3250,sourcePxPerMm3250,
            pupilOd3250,pupilOi3250,guess3250) ?: return null
        return Frame3250(
            Point3250((sourceLeft3250.x3250+sourceRight3250.x3250)/2f,
                (sourceLeft3250.y3250+sourceRight3250.y3250)/2f),
            Point3250((pupilOd3250.x3250+pupilOi3250.x3250)/2f-roiLeft3250,
                (pupilOd3250.y3250+pupilOi3250.y3250)/2f-roiTop3250),
            nominal.a3250,nominal.b3250,nominal.c3250,nominal.d3250,
            z3250,sourcePxPerMm3250,guess3250
        )
    }
}
