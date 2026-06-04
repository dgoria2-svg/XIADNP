package com.dg.precaldnp.facepipeline.fit

import android.graphics.PointF
import android.util.Log
import androidx.core.graphics.createBitmap
import com.dg.precaldnp.facepipeline.common.ArcCompatibility3250
import com.dg.precaldnp.facepipeline.common.CommonHole3250
import com.dg.precaldnp.facepipeline.common.DnpAuthority3250
import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import com.dg.precaldnp.facepipeline.common.DnpPipelineStage3250
import com.dg.precaldnp.facepipeline.common.DnpStageTrace3250
import com.dg.precaldnp.facepipeline.common.FilMoved3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.max

object ArcCompatibilityBuilder3250 {
    private const val TAG = "ArcCompatibility3250"

    fun build3250(
        ctx3250: android.content.Context,
        rimInput3250: CommonHole3250,
        filMoved3250: FilMoved3250,
        pxPerMmGuess3250: Float,
        maxDistanceMm3250: Float = 2.2f,
        minCoverage3250: Float = 0.18f,
        dumpName3250: String = "ARC_COMPATIBILITY"
    ): ArcCompatibility3250 {
        val result3250 = build3250(
            ctx3250 = ctx3250,
            eye3250 = filMoved3250.eye3250,
            filMovedLocal3250 = filMoved3250.filMovedLocal3250,
            rawPolys3250 = rimInput3250.rawPolys3250,
            roiW3250 = rimInput3250.roiW3250,
            roiH3250 = rimInput3250.roiH3250,
            pxPerMmGuess3250 = pxPerMmGuess3250,
            maxDistanceMm3250 = maxDistanceMm3250,
            minCoverage3250 = minCoverage3250,
            dumpName3250 = dumpName3250
        )
        val tracedResult3250 = result3250.copy(
            trace3250 = result3250.trace3250.copy(
                source3250 = "fil_moved_vs_rim_input"
            )
        )

        Log.d(
            TAG,
            "ARC_COMPATIBILITY_INPUT3250[${filMoved3250.eye3250}] " +
                "sourceFil=${filMoved3250.trace3250.source3250} " +
                "sourceRim=${rimInput3250.trace3250.source3250} " +
                "usesFilMoved=true usesFilPresentation=false usesPrincipalInner=false " +
                "coverage=${fmt33250(tracedResult3250.coverage3250)} " +
                "median=${fmt13250(tracedResult3250.medianDist3250)} " +
                "p90=${fmt13250(tracedResult3250.p90Dist3250)} " +
                "accepted=${tracedResult3250.accepted3250} " +
                "reason=${tracedResult3250.trace3250.reason3250}"
        )

        return tracedResult3250
    }

    fun build3250(
        ctx3250: android.content.Context,
        eye3250: DnpEyeLabel3250,
        filMovedLocal3250: List<PointF>,
        rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        roiW3250: Int,
        roiH3250: Int,
        pxPerMmGuess3250: Float,
        maxDistanceMm3250: Float = 2.2f,
        minCoverage3250: Float = 0.18f,
        dumpName3250: String = "ARC_COMPATIBILITY"
    ): ArcCompatibility3250 {
        kotlin.math.min(roiW3250, roiH3250).toFloat().coerceAtLeast(1f)
        val maxDistPx3250 = max(8f, pxPerMmGuess3250 * maxDistanceMm3250)

        if (filMovedLocal3250.size < 8 || rawPolys3250.isEmpty()) {
            return empty3250(
                eye3250 = eye3250,
                reason3250 = "empty_fil_or_raw_polys"
            )
        }

        val accepted3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        val rejected3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>()
        val allAcceptedDists3250 = ArrayList<Float>()
        var acceptedPts3250 = 0
        var totalPts3250 = 0

        rawPolys3250.forEach { poly3250 ->
            val pts3250 = poly3250.pointsLocal
            if (pts3250.isEmpty()) {
                rejected3250 += poly3250
                return@forEach
            }

            val sampled3250 = downsample3250(pts3250, 120)
            val dists3250 = sampled3250.map { p3250 ->
                distanceToPolylineSamples3250(p3250, filMovedLocal3250)
            }

            val nearCount3250 = dists3250.count { it <= maxDistPx3250 }
            val nearRatio3250 = nearCount3250.toFloat() / sampled3250.size.toFloat().coerceAtLeast(1f)
            val median3250 = percentile3250(dists3250.sorted(), 0.50f)
            val p903250 = percentile3250(dists3250.sorted(), 0.90f)

            val polyAccepted3250 =
                nearRatio3250 >= minCoverage3250 &&
                        median3250 <= maxDistPx3250 &&
                        p903250 <= maxDistPx3250 * 2.2f

            totalPts3250 += sampled3250.size

            if (polyAccepted3250) {
                accepted3250 += poly3250
                acceptedPts3250 += nearCount3250
                allAcceptedDists3250 += dists3250
            } else {
                rejected3250 += poly3250
            }
        }

        val coverage3250 =
            if (totalPts3250 > 0) acceptedPts3250.toFloat() / totalPts3250.toFloat() else 0f

        val sortedAcceptedDists3250 = allAcceptedDists3250.sorted()
        val medianDist3250 = percentile3250(sortedAcceptedDists3250, 0.50f)
        val p90Dist3250 = percentile3250(sortedAcceptedDists3250, 0.90f)

        val acceptedFinal3250 =
            accepted3250.isNotEmpty() &&
                    coverage3250 >= minCoverage3250 &&
                    medianDist3250 <= maxDistPx3250

        val reason3250 = when {
            accepted3250.isEmpty() -> "no_polys_near_fil_moved"
            coverage3250 < minCoverage3250 -> "low_coverage_against_fil_moved"
            medianDist3250 > maxDistPx3250 -> "median_distance_too_high"
            else -> "ok_fil_moved_arc_compatibility"
        }

        Log.d(
            TAG,
            "ARC_COMPATIBILITY3250[$eye3250] rawPolys=${rawPolys3250.size} " +
                    "compatiblePolys=${accepted3250.size} rejectedPolys=${rejected3250.size} " +
                    "coverage=${fmt33250(coverage3250)} median=${fmt13250(medianDist3250)} " +
                    "p90=${fmt13250(p90Dist3250)} maxDist=${fmt13250(maxDistPx3250)} " +
                    "accepted=$acceptedFinal3250 reason=$reason3250"
        )
        dumpArcCompatibility3250(
            ctx3250 = ctx3250,
            eye3250 = eye3250,
            roiW3250 = roiW3250,
            roiH3250 = roiH3250,
            filMovedLocal3250 = filMovedLocal3250,
            compatiblePolys3250 = accepted3250,
            rejectedPolys3250 = rejected3250,
            pupilLocal3250 = null,
            name3250 = dumpName3250
        )
        return ArcCompatibility3250(
            eye3250 = eye3250,
            compatiblePolys3250 = accepted3250,
            rejectedPolys3250 = rejected3250,
            coverage3250 = coverage3250,
            medianDist3250 = medianDist3250,
            p90Dist3250 = p90Dist3250,
            accepted3250 = acceptedFinal3250,
            trace3250 = DnpStageTrace3250(
                stage3250 = DnpPipelineStage3250.ARC_COMPATIBILITY,
                authority3250 = DnpAuthority3250.COMPATIBILITY,
                source3250 = "fil_moved_vs_rim_input",
                reason3250 = reason3250
            )
        )
    }

    private fun empty3250(
        eye3250: DnpEyeLabel3250,
        reason3250: String
    ): ArcCompatibility3250 {
        Log.d(
            TAG,
            "ARC_COMPATIBILITY3250[$eye3250] rawPolys=0 compatiblePolys=0 rejectedPolys=0 " +
                    "coverage=0.000 median=NaN p90=NaN accepted=false reason=$reason3250"
        )

        return ArcCompatibility3250(
            eye3250 = eye3250,
            compatiblePolys3250 = emptyList(),
            rejectedPolys3250 = emptyList(),
            coverage3250 = 0f,
            medianDist3250 = Float.NaN,
            p90Dist3250 = Float.NaN,
            accepted3250 = false,
            trace3250 = DnpStageTrace3250(
                stage3250 = DnpPipelineStage3250.ARC_COMPATIBILITY,
                authority3250 = DnpAuthority3250.COMPATIBILITY,
                source3250 = "fil_moved_vs_rim_input",
                reason3250 = reason3250
            )
        )
    }

    private fun downsample3250(
        pts3250: List<PointF>,
        maxPts3250: Int
    ): List<PointF> {
        if (pts3250.size <= maxPts3250) return pts3250

        val step3250 = (pts3250.size.toFloat() / maxPts3250.toFloat()).coerceAtLeast(1f)
        val out3250 = ArrayList<PointF>()
        var i3250 = 0f

        while (i3250 < pts3250.size) {
            out3250 += pts3250[i3250.toInt().coerceIn(0, pts3250.lastIndex)]
            i3250 += step3250
        }

        return out3250
    }

    private fun distanceToPolylineSamples3250(
        p3250: PointF,
        poly3250: List<PointF>
    ): Float {
        var best3250 = Float.POSITIVE_INFINITY
        val step3250 = if (poly3250.size > 360) 2 else 1
        var i3250 = 0

        while (i3250 < poly3250.size) {
            val q3250 = poly3250[i3250]
            val d3250 = hypot(p3250.x - q3250.x, p3250.y - q3250.y)
            if (d3250 < best3250) best3250 = d3250
            i3250 += step3250
        }

        return best3250
    }

    private fun percentile3250(
        sorted3250: List<Float>,
        p3250: Float
    ): Float {
        if (sorted3250.isEmpty()) return Float.NaN

        val idx3250 = ((sorted3250.size - 1) * p3250)
            .toInt()
            .coerceIn(0, sorted3250.lastIndex)

        return sorted3250[idx3250]
    }
    private fun dumpArcCompatibility3250(
        ctx3250: android.content.Context,
        eye3250: DnpEyeLabel3250,
        roiW3250: Int,
        roiH3250: Int,
        filMovedLocal3250: List<PointF>,
        compatiblePolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        rejectedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        pupilLocal3250: PointF?,
        name3250: String
    ) {
        val bmp3250 = createBitmap(roiW3250.coerceAtLeast(1), roiH3250.coerceAtLeast(1))

        val canvas3250 = android.graphics.Canvas(bmp3250)
        canvas3250.drawColor(android.graphics.Color.BLACK)

        val rejectedPaint3250 = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(90, 90, 90)
            strokeWidth = 2f
            style = android.graphics.Paint.Style.STROKE
        }

        val compatiblePaint3250 = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.GREEN
            strokeWidth = 4f
            style = android.graphics.Paint.Style.STROKE
        }

        val filPaint3250 = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.RED
            strokeWidth = 3f
            style = android.graphics.Paint.Style.STROKE
        }

        val pupilPaint3250 = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.CYAN
            strokeWidth = 2f
            style = android.graphics.Paint.Style.FILL
        }

        fun drawPolyline3250(
            pts3250: List<PointF>,
            paint3250: android.graphics.Paint,
            close3250: Boolean
        ) {
            if (pts3250.size < 2) return

            val path3250 = android.graphics.Path()
            path3250.moveTo(pts3250.first().x, pts3250.first().y)

            for (i3250 in 1 until pts3250.size) {
                path3250.lineTo(pts3250[i3250].x, pts3250[i3250].y)
            }

            if (close3250) path3250.close()

            canvas3250.drawPath(path3250, paint3250)
        }

        rejectedPolys3250.forEach { poly3250 ->
            drawPolyline3250(
                pts3250 = poly3250.pointsLocal,
                paint3250 = rejectedPaint3250,
                close3250 = false
            )
        }

        compatiblePolys3250.forEach { poly3250 ->
            drawPolyline3250(
                pts3250 = poly3250.pointsLocal,
                paint3250 = compatiblePaint3250,
                close3250 = false
            )
        }

        drawPolyline3250(
            pts3250 = filMovedLocal3250,
            paint3250 = filPaint3250,
            close3250 = true
        )

        if (pupilLocal3250 != null) {
            canvas3250.drawCircle(
                pupilLocal3250.x,
                pupilLocal3250.y,
                6f,
                pupilPaint3250
            )
        }

        try {
            val resolver3250 = ctx3250.contentResolver
            val nameFinal3250 = "${name3250}_${eye3250.name}_${System.currentTimeMillis()}.png"

            val values3250 = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, nameFinal3250)
                put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/medirDNP")
            }

            val uri3250 = resolver3250.insert(
                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                values3250
            )

            if (uri3250 != null) {
                resolver3250.openOutputStream(uri3250)?.use { out3250 ->
                    bmp3250.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out3250)
                }
                Log.d(TAG, "ARC_COMPATIBILITY_DUMP3250[$eye3250] saved=$uri3250 name=$nameFinal3250")
            } else {
                Log.d(TAG, "ARC_COMPATIBILITY_DUMP3250[$eye3250] skipped reason=null_uri")
            }
        } catch (t3250: Throwable) {
            Log.e(TAG, "ARC_COMPATIBILITY_DUMP3250[$eye3250] fail", t3250)
        }
    }

    private fun fmt13250(v3250: Float?): String =
        if (v3250 != null && v3250.isFinite()) {
            String.format(Locale.US, "%.1f", v3250)
        } else {
            "NaN"
        }

    private fun fmt33250(v3250: Float?): String =
        if (v3250 != null && v3250.isFinite()) {
            String.format(Locale.US, "%.3f", v3250)
        } else {
            "NaN"
        }
}
