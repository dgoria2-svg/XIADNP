package com.dg.precaldnp.facepipeline.common

import android.graphics.PointF
import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min

object DnpGeometryCommon3250 {
    fun bboxOf3250(points3250: List<PointF>): RectF? {
        if (points3250.isEmpty()) return null
        var left3250 = Float.POSITIVE_INFINITY
        var top3250 = Float.POSITIVE_INFINITY
        var right3250 = Float.NEGATIVE_INFINITY
        var bottom3250 = Float.NEGATIVE_INFINITY
        points3250.forEach { p3250 ->
            left3250 = min(left3250, p3250.x)
            top3250 = min(top3250, p3250.y)
            right3250 = max(right3250, p3250.x)
            bottom3250 = max(bottom3250, p3250.y)
        }
        return if (
            left3250.isFinite() &&
            top3250.isFinite() &&
            right3250.isFinite() &&
            bottom3250.isFinite() &&
            right3250 >= left3250 &&
            bottom3250 >= top3250
        ) {
            RectF(left3250, top3250, right3250, bottom3250)
        } else {
            null
        }
    }

    fun rectCenter3250(rect3250: RectF?): PointF? =
        rect3250?.let { PointF(it.centerX(), it.centerY()) }
}
