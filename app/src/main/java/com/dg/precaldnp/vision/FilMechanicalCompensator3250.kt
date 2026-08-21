package com.dg.precaldnp.vision

import android.graphics.PointF
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

enum class FilCurveProfile3250 {
    BASE4_DEFAULT,
    BASE8_WRAP
}

object FilMechanicalCompensator3250 {
    const val FINAL_MARKER_3250 = "FIL_FINAL_COMP3250=RADIAL_ANISOTROPIC"
    const val LEGACY_EXPORT_MARKER_3250 = "FIL_EXPORT_COMP3250=RADIAL_ANISOTROPIC"

    private const val MODEL_N_3250 = 1.53
    private const val HBOX_REF_MM_3250 = 55.0
    private const val VBOX_REF_MM_3250 = 45.0
    private const val KY_BASE_3250 = 0.05
    private const val KY_DIFF_3250 = 0.10
    private const val MAX_Y_COMP_3250 = 0.30


    data class Result3250(
        val ptsMmCompensated3250: List<PointF>,
        val audit3250: Audit3250
    )

    data class Audit3250(
        val profile3250: FilCurveProfile3250,
        val curveBase3250: Double,
        val modelN3250: Double,
        val radiusCurveMm3250: Double,
        val hboxBefore3250: Double,
        val vboxBefore3250: Double,
        val sagittaX3250: Double,
        val heightY3250: Double,
        val relY3250: Double,
        val offsetX3250: Double,
        val offsetY3250: Double,
        val hboxAfter3250: Double,
        val vboxAfter3250: Double
    ) {
        fun marker3250(): String {
            val wrap3250 = if (profile3250 == FilCurveProfile3250.BASE8_WRAP) ";wrap=true" else ""
            return "$FINAL_MARKER_3250;" +
                    "profile=$profile3250;" +
                    "curveBase=${fmt23250(curveBase3250)};" +
                    "n=${fmt23250(modelN3250)}$wrap3250;" +
                    "offsetX=${fmt23250(offsetX3250)};" +
                    "offsetY=${fmt23250(offsetY3250)};" +
                    "sagittaX=${fmt33250(sagittaX3250)};" +
                    "heightY=${fmt33250(heightY3250)}"
        }

        fun logFields3250(): String =
            "profile=$profile3250 curveBase=${fmt23250(curveBase3250)} radiusCurveMm=${fmt33250(radiusCurveMm3250)} " +
                    "offsetX=${fmt23250(offsetX3250)} offsetY=${fmt23250(offsetY3250)} " +
                    "hboxBefore=${fmt23250(hboxBefore3250)} hboxAfter=${fmt23250(hboxAfter3250)} " +
                    "vboxBefore=${fmt23250(vboxBefore3250)} vboxAfter=${fmt23250(vboxAfter3250)} " +
                    "sagittaX=${fmt33250(sagittaX3250)} heightY=${fmt33250(heightY3250)} relY=${fmt33250(relY3250)}"
    }

    fun hasFinalCompMarker3250(text3250: String): Boolean =
        text3250.contains(FINAL_MARKER_3250) || text3250.contains(LEGACY_EXPORT_MARKER_3250)

    fun apply3250(
        ptsMmBase3250: List<PointF>,
        profile3250: FilCurveProfile3250
    ): Result3250 {
        if (ptsMmBase3250.isEmpty()) {
            val audit3250 = auditForEmpty3250(profile3250)
            return Result3250(emptyList(), audit3250)
        }

        val boxBefore3250 = boxFromPts3250(ptsMmBase3250)
        val center3250 = PointF(
            ((boxBefore3250.minX3250 + boxBefore3250.maxX3250) * 0.5).toFloat(),
            ((boxBefore3250.minY3250 + boxBefore3250.maxY3250) * 0.5).toFloat()
        )
        val params3250 = paramsForProfile3250(profile3250)
        val shape3250 = shapeTerms3250(
            hboxMm3250 = boxBefore3250.hbox3250,
            vboxMm3250 = boxBefore3250.vbox3250,
            curveBase3250 = params3250.curveBase3250
        )
        val refShape3250 = shapeTerms3250(
            hboxMm3250 = HBOX_REF_MM_3250,
            vboxMm3250 = VBOX_REF_MM_3250,
            curveBase3250 = params3250.curveBase3250
        )
        val offsetX3250 = if (refShape3250.sagittaX3250 > 1e-9) {
            params3250.offsetXRef3250 *
                    (shape3250.sagittaX3250 / refShape3250.sagittaX3250)
        } else {
            params3250.offsetXRef3250
        }.coerceIn(params3250.offsetXMin3250, params3250.offsetXMax3250)

// Nueva compensación Y:
// depende de la diferencia física de sagita entre X e Y.
        val sagittaY3250 =
            shape3250.sagittaX3250 - shape3250.heightY3250

        val deltaSagittaXY3250 =
            shape3250.heightY3250.coerceAtLeast(0.0)

        val offsetY3250 =            (
                    -KY_BASE_3250 * sagittaY3250
                            -KY_DIFF_3250 * deltaSagittaXY3250
                    ).coerceIn(-MAX_Y_COMP_3250, 0.0)

        val compensated3250 = ptsMmBase3250.map { p3250 ->
            val vx3250 = p3250.x.toDouble() - center3250.x.toDouble()
            val vy3250 = p3250.y.toDouble() - center3250.y.toDouble()
            val len3250 = hypot(vx3250, vy3250)
            if (len3250 <= 1e-9 || !len3250.isFinite()) {
                p3250
            } else {
                val nx3250 = vx3250 / len3250
                val ny3250 = vy3250 / len3250
                val cos23250 = nx3250 * nx3250
                val offsetMm3250 = offsetY3250 + (offsetX3250 - offsetY3250) * cos23250
                PointF(
                    (center3250.x + nx3250 * (len3250 + offsetMm3250)).toFloat(),
                    (center3250.y + ny3250 * (len3250 + offsetMm3250)).toFloat()
                )
            }
        }

        val boxAfter3250 = boxFromPts3250(compensated3250)
        return Result3250(
            ptsMmCompensated3250 = compensated3250,
            audit3250 = Audit3250(
                profile3250 = profile3250,
                curveBase3250 = params3250.curveBase3250,
                modelN3250 = MODEL_N_3250,
                radiusCurveMm3250 = shape3250.radiusCurveMm3250,
                hboxBefore3250 = boxBefore3250.hbox3250,
                vboxBefore3250 = boxBefore3250.vbox3250,
                sagittaX3250 = shape3250.sagittaX3250,
                heightY3250 = shape3250.heightY3250,
                relY3250 = shape3250.relY3250,
                offsetX3250 = offsetX3250,
                offsetY3250 = offsetY3250,
                hboxAfter3250 = boxAfter3250.hbox3250,
                vboxAfter3250 = boxAfter3250.vbox3250
            )
        )
    }

    private data class ProfileParams3250(
        val curveBase3250: Double,
        val offsetXRef3250: Double,
        val offsetYRef3250: Double,
        val offsetXMin3250: Double,
        val offsetXMax3250: Double,
        val offsetYMin3250: Double,
        val offsetYMax3250: Double
    )

    private data class ShapeTerms3250(
        val radiusCurveMm3250: Double,
        val sagittaX3250: Double,
        val heightY3250: Double,
        val relY3250: Double
    )

    private data class Box3250(
        val minX3250: Double,
        val maxX3250: Double,
        val minY3250: Double,
        val maxY3250: Double
    ) {
        val hbox3250: Double get() = (maxX3250 - minX3250).coerceAtLeast(0.0)
        val vbox3250: Double get() = (maxY3250 - minY3250).coerceAtLeast(0.0)
    }

    private fun paramsForProfile3250(profile3250: FilCurveProfile3250): ProfileParams3250 =
        when (profile3250) {
            FilCurveProfile3250.BASE4_DEFAULT -> ProfileParams3250(
                curveBase3250 = 4.0,
                offsetXRef3250 = 0.40,
                offsetYRef3250 = 0.0,
                offsetXMin3250 = 0.25,
                offsetXMax3250 = 0.55,
                offsetYMin3250 = 0.0,
                offsetYMax3250 = 0.0
            )
            FilCurveProfile3250.BASE8_WRAP -> ProfileParams3250(
                curveBase3250 = 8.0,
                offsetXRef3250 = 0.55,
                offsetYRef3250 = -0.22,
                offsetXMin3250 = 0.38,
                offsetXMax3250 = 0.70,
                offsetYMin3250 = -0.34,
                offsetYMax3250 = -0.20
            )
        }

    private fun shapeTerms3250(hboxMm3250: Double, vboxMm3250: Double, curveBase3250: Double): ShapeTerms3250 {
        val radiusCurveMm3250 = 530.0 / curveBase3250
        val a3250 = hboxMm3250 * 0.5
        val b3250 = vboxMm3250 * 0.5
        val rx3250 = sqrt(max(0.0, radiusCurveMm3250 * radiusCurveMm3250 - a3250 * a3250))
        val ry3250 = sqrt(max(0.0, radiusCurveMm3250 * radiusCurveMm3250 - b3250 * b3250))
        val sagittaX3250 = radiusCurveMm3250 - rx3250
        val heightY3250 = ry3250 - rx3250
        val relY3250 = if (sagittaX3250 > 1e-9) heightY3250 / sagittaX3250 else 0.0
        return ShapeTerms3250(radiusCurveMm3250, sagittaX3250, heightY3250, relY3250)
    }

    private fun boxFromPts3250(pts3250: List<PointF>): Box3250 {
        var minX3250 = Double.POSITIVE_INFINITY
        var maxX3250 = Double.NEGATIVE_INFINITY
        var minY3250 = Double.POSITIVE_INFINITY
        var maxY3250 = Double.NEGATIVE_INFINITY
        pts3250.forEach { p3250 ->
            minX3250 = min(minX3250, p3250.x.toDouble())
            maxX3250 = max(maxX3250, p3250.x.toDouble())
            minY3250 = min(minY3250, p3250.y.toDouble())
            maxY3250 = max(maxY3250, p3250.y.toDouble())
        }
        if (!minX3250.isFinite() || !maxX3250.isFinite() || !minY3250.isFinite() || !maxY3250.isFinite()) {
            return Box3250(0.0, 0.0, 0.0, 0.0)
        }
        return Box3250(minX3250, maxX3250, minY3250, maxY3250)
    }

    private fun auditForEmpty3250(profile3250: FilCurveProfile3250): Audit3250 {
        val params3250 = paramsForProfile3250(profile3250)
        return Audit3250(
            profile3250 = profile3250,
            curveBase3250 = params3250.curveBase3250,
            modelN3250 = MODEL_N_3250,
            radiusCurveMm3250 = 530.0 / params3250.curveBase3250,
            hboxBefore3250 = 0.0,
            vboxBefore3250 = 0.0,
            sagittaX3250 = 0.0,
            heightY3250 = 0.0,
            relY3250 = 0.0,
            offsetX3250 = params3250.offsetXRef3250,
            offsetY3250 = params3250.offsetYRef3250,
            hboxAfter3250 = 0.0,
            vboxAfter3250 = 0.0
        )
    }

    private fun fmt23250(value3250: Double): String = String.format(Locale.US, "%.2f", value3250)
    private fun fmt33250(value3250: Double): String = String.format(Locale.US, "%.3f", value3250)
}
