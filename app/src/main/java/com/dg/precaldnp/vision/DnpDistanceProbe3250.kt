package com.dg.precaldnp.vision

import java.util.ArrayDeque
import kotlin.math.sqrt

data class CameraGeometryDistance3250(
    val source3250: String,
    val fxSensorPx3250: Double,
    val fySensorPx3250: Double,
    val cxSensorPx3250: Double,
    val cySensorPx3250: Double,
    val skewSensorPx3250: Double,
    val sensorReferenceWidthPx3250: Int,
    val sensorReferenceHeightPx3250: Int,
    val valid3250: Boolean
)

data class FrameIntrinsicsDistance3250(
    val fxPx3250: Double,
    val fyPx3250: Double,
    val focalEffectivePx3250: Double,
    val rotationDeg3250: Int,
    val zoomRatio3250: Double,
    val valid3250: Boolean
)

data class IrisDistanceEstimate3250(
    val rawDistanceMm3250: Double,
    val irisDiameterPx3250: Double,
    val leftIrisDiameterPx3250: Double?,
    val rightIrisDiameterPx3250: Double?,
    val inTargetBand3250: Boolean,
    val valid3250: Boolean
)

object DnpDistanceProbeMath3250 {

    const val IRIS_DIAMETER_MM_3250 =
        11.7

    const val TARGET_MIN_MM_3250 =
        1000.0

    const val TARGET_MAX_MM_3250 =
        1100.0

    fun frameIntrinsics3250(
        camera3250: CameraGeometryDistance3250,
        bufferWidthPx3250: Int,
        bufferHeightPx3250: Int,
        rotationDeg3250: Int,
        zoomRatio3250: Double = 1.0
    ): FrameIntrinsicsDistance3250? {

        if (!camera3250.valid3250) {
            return null
        }

        if (
            bufferWidthPx3250 <= 0 ||
            bufferHeightPx3250 <= 0 ||
            camera3250.sensorReferenceWidthPx3250 <= 0 ||
            camera3250.sensorReferenceHeightPx3250 <= 0
        ) {
            return null
        }

        if (
            !zoomRatio3250.isFinite() ||
            zoomRatio3250 <= 0.0
        ) {
            return null
        }

        val fxBuffer3250 =
            camera3250.fxSensorPx3250 *
                    (
                            bufferWidthPx3250.toDouble() /
                                    camera3250.sensorReferenceWidthPx3250.toDouble()
                            ) *
                    zoomRatio3250

        val fyBuffer3250 =
            camera3250.fySensorPx3250 *
                    (
                            bufferHeightPx3250.toDouble() /
                                    camera3250.sensorReferenceHeightPx3250.toDouble()
                            ) *
                    zoomRatio3250

        if (
            !fxBuffer3250.isFinite() ||
            !fyBuffer3250.isFinite() ||
            fxBuffer3250 <= 0.0 ||
            fyBuffer3250 <= 0.0
        ) {
            return null
        }

        val normalizedRotation3250 =
            (
                    (
                            rotationDeg3250 % 360
                            ) + 360
                    ) % 360

        val swapAxes3250 =
            normalizedRotation3250 == 90 ||
                    normalizedRotation3250 == 270

        val fxUpright3250 =
            if (swapAxes3250) {
                fyBuffer3250
            } else {
                fxBuffer3250
            }

        val fyUpright3250 =
            if (swapAxes3250) {
                fxBuffer3250
            } else {
                fyBuffer3250
            }

        val focalEffective3250 =
            sqrt(
                fxUpright3250 *
                        fyUpright3250
            )

        val valid3250 =
            fxUpright3250.isFinite() &&
                    fyUpright3250.isFinite() &&
                    focalEffective3250.isFinite() &&
                    fxUpright3250 > 0.0 &&
                    fyUpright3250 > 0.0 &&
                    focalEffective3250 > 0.0

        return FrameIntrinsicsDistance3250(
            fxPx3250 = fxUpright3250,
            fyPx3250 = fyUpright3250,
            focalEffectivePx3250 = focalEffective3250,
            rotationDeg3250 = normalizedRotation3250,
            zoomRatio3250 = zoomRatio3250,
            valid3250 = valid3250
        ).takeIf {
            it.valid3250
        }
    }

    fun estimateDistance3250(
        frameIntrinsics3250: FrameIntrinsicsDistance3250,
        leftIrisDiameterPx3250: Double?,
        rightIrisDiameterPx3250: Double?,
        irisDiameterMm3250: Double =
            IRIS_DIAMETER_MM_3250
    ): IrisDistanceEstimate3250? {

        if (!frameIntrinsics3250.valid3250) {
            return null
        }

        if (
            !irisDiameterMm3250.isFinite() ||
            irisDiameterMm3250 <= 0.0
        ) {
            return null
        }

        val diameters3250 =
            listOfNotNull(
                leftIrisDiameterPx3250
                    ?.takeIf {
                        it.isFinite() &&
                                it > 1.0
                    },

                rightIrisDiameterPx3250
                    ?.takeIf {
                        it.isFinite() &&
                                it > 1.0
                    }
            )
                .sorted()

        if (diameters3250.isEmpty()) {
            return null
        }

        val irisPx3250 =
            if (diameters3250.size == 1) {
                diameters3250[0]
            } else {
                (
                        diameters3250[0] +
                                diameters3250[1]
                        ) * 0.5
            }

        /*
         * Depth-from-Iris:
         *
         * Z = fx * D_iris / d_iris_px
         *
         * D_iris = 11.7 mm.
         *
         * Se usa diámetro HORIZONTAL de iris y fx horizontal
         * del frame ya orientado.
         */
        val distanceMm3250 =
            frameIntrinsics3250.fxPx3250 *
                    irisDiameterMm3250 /
                    irisPx3250

        if (
            !distanceMm3250.isFinite() ||
            distanceMm3250 <= 0.0
        ) {
            return null
        }

        return IrisDistanceEstimate3250(
            rawDistanceMm3250 =
                distanceMm3250,

            irisDiameterPx3250 =
                irisPx3250,

            leftIrisDiameterPx3250 =
                leftIrisDiameterPx3250,

            rightIrisDiameterPx3250 =
                rightIrisDiameterPx3250,

            inTargetBand3250 =
                distanceMm3250 in
                        TARGET_MIN_MM_3250..
                                TARGET_MAX_MM_3250,

            valid3250 =
                true
        )
    }
}

class DnpDistanceRollingMedian3250(
    private val maxSamples3250: Int = 10
) {

    private val values3250 =
        ArrayDeque<Double>()

    init {
        require(
            maxSamples3250 > 0
        ) {
            "maxSamples3250 must be > 0"
        }
    }

    fun clear3250() {
        values3250.clear()
    }

    fun add3250(
        valueMm3250: Double
    ): Double? {

        if (
            !valueMm3250.isFinite() ||
            valueMm3250 <= 0.0
        ) {
            return median3250()
        }

        values3250.addLast(
            valueMm3250
        )

        while (
            values3250.size >
            maxSamples3250
        ) {
            values3250.removeFirst()
        }

        return median3250()
    }

    fun count3250(): Int =
        values3250.size

    fun median3250(): Double? {

        if (values3250.isEmpty()) {
            return null
        }

        val sorted3250 =
            values3250
                .toList()
                .sorted()

        val mid3250 =
            sorted3250.size / 2

        return if (
            sorted3250.size % 2 == 1
        ) {
            sorted3250[mid3250]
        } else {
            (
                    sorted3250[mid3250 - 1] +
                            sorted3250[mid3250]
                    ) * 0.5
        }
    }
}
