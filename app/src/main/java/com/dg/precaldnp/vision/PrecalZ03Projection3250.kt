package com.dg.precaldnp.vision

import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Precal is the OBSERVED inner rim obtained from 800 rays originating at
 * the printed crosses. Each cross stays anchored to its corresponding pupil.
 *
 * Neutral GUESS aligns the two crosses with both pupils simultaneously.
 * Z expands ONLY the vectors from each cross to its own inner rim:
 *   pupilEye + Z * (GUESS_projection(sourcePoint) - GUESS_projection(crossEye)).
 *
 * No scaling of the 65 mm pupil separation, no FIL theoretical shape,
 * no individual-eye pose or second scale when rasterizing the final mask.
 */
object PrecalZ03Projection3250 {
    data class Frame3250(
        val nominal3250: PrecalFrontProjection3250.Transform3250,
        val crossLeft3250: Point3250,
        val crossRight3250: Point3250,
        val pupilOd3250: Point3250,
        val pupilOi3250: Point3250,
        val roiLeft3250: Int,
        val roiTop3250: Int,
        val z3250: Float,
        val guess3250: Float,
        val center3250: Point3250
    ) {
        val rimPxPerMm3250: Float get() = guess3250 * z3250

        fun map3250(point3250: Point3250, sourceRight3250: Boolean,
                    pose3250: PrecalBinaryRadialPose3250.Pose3250 =
                        PrecalBinaryRadialPose3250.Pose3250()): Point3250 {
            val cross3250 = if (sourceRight3250) crossRight3250 else crossLeft3250
            val pupil3250 = if (sourceRight3250) pupilOd3250 else pupilOi3250
            // The nominal transform includes the only required reflection
            // INTERNAL -> FRONTAL and orientation from the pupil line.
            val q3250 = nominal3250.map3250(point3250)
            val origin3250 = nominal3250.map3250(cross3250)
            val p3250 = Point3250(
                pupil3250.x3250 - roiLeft3250 + z3250 * (q3250.x3250 - origin3250.x3250),
                pupil3250.y3250 - roiTop3250 + z3250 * (q3250.y3250 - origin3250.y3250)
            )
            return PrecalBinaryRadialPose3250.projectPoint3250(
                p3250, pose3250, center3250
            )
        }

        fun projectRays3250(rays3250: List<Point3250?>, sourceRight3250: Boolean,
                            pose3250: PrecalBinaryRadialPose3250.Pose3250 =
                                PrecalBinaryRadialPose3250.Pose3250()
        ): List<Point3250?> = rays3250.map { p3250 ->
            p3250?.let { map3250(it, sourceRight3250, pose3250) }
        }

        fun projectSourceMask3250(pixels3250: IntArray, sourceW3250: Int,
                                  sourceH3250: Int, faceW3250: Int, faceH3250: Int,
                                  pose3250: PrecalBinaryRadialPose3250.Pose3250
        ): ByteArray {
            require(sourceW3250 > 0 && sourceH3250 > 0 &&
                    pixels3250.size == sourceW3250 * sourceH3250)
            require(faceW3250 > 0 && faceH3250 > 0)
            val mask3250 = ByteArray(faceW3250 * faceH3250)
            val split3250 = (crossLeft3250.x3250 + crossRight3250.x3250) * .5f
            for (i3250 in pixels3250.indices) {
                if ((pixels3250[i3250] and 255) <= 127) continue
                val x3250 = i3250 % sourceW3250
                val y3250 = i3250 / sourceW3250
                val q3250 = map3250(
                    Point3250(x3250.toFloat(), y3250.toFloat()),
                    x3250.toFloat() >= split3250, pose3250
                )
                val xx3250 = q3250.x3250.roundToInt()
                val yy3250 = q3250.y3250.roundToInt()
                if (xx3250 in 0 until faceW3250 && yy3250 in 0 until faceH3250) {
                    mask3250[yy3250 * faceW3250 + xx3250] = 255.toByte()
                }
            }
            return mask3250
        }
    }

    fun build3250(sourceLeft3250: Point3250, sourceRight3250: Point3250,
                  sourcePxmm3250: Float, pupilOd3250: Point3250,
                  pupilOi3250: Point3250, roiLeft3250: Int, roiTop3250: Int,
                  guess3250: Float, z3250: Float): Frame3250? {
        if (!z3250.isFinite() || z3250 < 1f || z3250 > 1.20f) return null
        val tr3250 = PrecalFrontProjection3250.build3250(
            sourceLeft3250, sourceRight3250, sourcePxmm3250,
            pupilOd3250, pupilOi3250, guess3250
        ) ?: return null
        val center3250 = Point3250(
            (pupilOd3250.x3250 + pupilOi3250.x3250) * .5f - roiLeft3250,
            (pupilOd3250.y3250 + pupilOi3250.y3250) * .5f - roiTop3250
        )
        return Frame3250(tr3250, sourceLeft3250, sourceRight3250,
            pupilOd3250, pupilOi3250, roiLeft3250, roiTop3250,
            z3250, guess3250, center3250)
    }
}
