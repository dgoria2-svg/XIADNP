package com.dg.precaldnp.vision

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Autoridad única de score direccional para los tres caminos HALF.
 *
 * HALF_DIRECT y HALF_MARCO consumen scoreU83250.
 * HALF_OLD consume exactamente el mismo score y agrega después
 * coherencia local + propagación orientada.
 *
 * Limpieza angular cardinal:
 *   weight = |cos(2*theta)| = |gx² - gy²| / (gx² + gy²)
 *
 * Por construcción:
 *   0° / 90° / 180° -> 1
 *   45° / 135°      -> 0
 */
object DnpCardinalScore3250 {

    const val WEAK_3250 = 40
    const val STRONG_3250 = 85

    private const val MAG_CAP_PCTL_3250 = 0.998f
    private const val MAG_GAMMA_3250 = 0.85

    data class Pack3250(
        val scoreU83250: ByteArray,
        val hScoreU83250: ByteArray,
        val vScoreU83250: ByteArray,
        val candidateMaskU83250: ByteArray,
        val strongMaskU83250: ByteArray,
        val gxMap3250: FloatArray,
        val gyMap3250: FloatArray,
        val nxMap3250: FloatArray,
        val nyMap3250: FloatArray,
        val normalizationMagnitude3250: Float
    )

    fun build3250(
        grayU83250: ByteArray,
        w3250: Int,
        h3250: Int
    ): Pack3250 {
        val n3250 = w3250 * h3250
        require(w3250 > 0 && h3250 > 0)
        require(grayU83250.size == n3250) {
            "DNP_CARDINAL_SCORE3250 gray size mismatch expected=$n3250 actual=${grayU83250.size}"
        }

        val gxMap3250 = FloatArray(n3250)
        val gyMap3250 = FloatArray(n3250)
        val magMap3250 = FloatArray(n3250)
        val nxMap3250 = FloatArray(n3250)
        val nyMap3250 = FloatArray(n3250)

        var positiveCount3250 = 0

        fun grayAt3250(i3250: Int): Float =
            (grayU83250[i3250].toInt() and 0xFF).toFloat()

        if (w3250 >= 3 && h3250 >= 3) {
            for (y3250 in 1 until h3250 - 1) {
                val off3250 = y3250 * w3250
                val offUp3250 = (y3250 - 1) * w3250
                val offDn3250 = (y3250 + 1) * w3250

                for (x3250 in 1 until w3250 - 1) {
                    val i3250 = off3250 + x3250

                    val p00 = grayAt3250(offUp3250 + x3250 - 1)
                    val p01 = grayAt3250(offUp3250 + x3250)
                    val p02 = grayAt3250(offUp3250 + x3250 + 1)
                    val p10 = grayAt3250(off3250 + x3250 - 1)
                    val p12 = grayAt3250(off3250 + x3250 + 1)
                    val p20 = grayAt3250(offDn3250 + x3250 - 1)
                    val p21 = grayAt3250(offDn3250 + x3250)
                    val p22 = grayAt3250(offDn3250 + x3250 + 1)

                    val gx3250 =
                        (p02 - p00) +
                            2f * (p12 - p10) +
                            (p22 - p20)

                    val gy3250 =
                        (p20 - p00) +
                            2f * (p21 - p01) +
                            (p22 - p02)

                    gxMap3250[i3250] = gx3250
                    gyMap3250[i3250] = gy3250

                    val mag3250 = sqrt(gx3250 * gx3250 + gy3250 * gy3250)
                    magMap3250[i3250] = mag3250

                    if (mag3250 > 1e-6f) {
                        positiveCount3250++
                        nxMap3250[i3250] = gx3250 / mag3250
                        nyMap3250[i3250] = gy3250 / mag3250
                    }
                }
            }
        }

        val positives3250 = FloatArray(positiveCount3250)
        var positiveIndex3250 = 0
        for (mag3250 in magMap3250) {
            if (mag3250 > 0f) {
                positives3250[positiveIndex3250++] = mag3250
            }
        }
        positives3250.sort()

        val normalizationMagnitude3250 =
            percentileSorted3250(
                sorted3250 = positives3250,
                q3250 = MAG_CAP_PCTL_3250
            ).let { if (it > 1e-6f) it else 1f }

        val scoreU83250 = ByteArray(n3250)
        val hScoreU83250 = ByteArray(n3250)
        val vScoreU83250 = ByteArray(n3250)
        val candidateMaskU83250 = ByteArray(n3250)
        val strongMaskU83250 = ByteArray(n3250)

        for (i3250 in 0 until n3250) {
            val mag3250 = magMap3250[i3250]
            if (mag3250 <= 1e-6f) continue

            val magFrac3250 =
                (mag3250 / normalizationMagnitude3250)
                    .coerceIn(0f, 1f)

            val normalizedMagnitude3250 =
                (magFrac3250.toDouble().pow(MAG_GAMMA_3250) * 255.0)
                    .toFloat()

            val cardinalWeight3250 =
                cardinalWeightFromGradient3250(
                    gx3250 = gxMap3250[i3250],
                    gy3250 = gyMap3250[i3250]
                )

            val gxFrac3250 = abs(gxMap3250[i3250]) / mag3250
            val gyFrac3250 = abs(gyMap3250[i3250]) / mag3250

            val hScore3250 =
                (normalizedMagnitude3250 * cardinalWeight3250 * gyFrac3250)
                    .roundToInt()
                    .coerceIn(0, 255)

            val vScore3250 =
                (normalizedMagnitude3250 * cardinalWeight3250 * gxFrac3250)
                    .roundToInt()
                    .coerceIn(0, 255)

            val score3250 = maxOf(hScore3250, vScore3250)

            hScoreU83250[i3250] = hScore3250.toByte()
            vScoreU83250[i3250] = vScore3250.toByte()
            scoreU83250[i3250] = score3250.toByte()

            if (score3250 >= WEAK_3250) {
                candidateMaskU83250[i3250] = 1
            }
            if (score3250 >= STRONG_3250) {
                strongMaskU83250[i3250] = 1
            }
        }

        return Pack3250(
            scoreU83250 = scoreU83250,
            hScoreU83250 = hScoreU83250,
            vScoreU83250 = vScoreU83250,
            candidateMaskU83250 = candidateMaskU83250,
            strongMaskU83250 = strongMaskU83250,
            gxMap3250 = gxMap3250,
            gyMap3250 = gyMap3250,
            nxMap3250 = nxMap3250,
            nyMap3250 = nyMap3250,
            normalizationMagnitude3250 = normalizationMagnitude3250
        )
    }

    fun cardinalWeightFromGradient3250(
        gx3250: Float,
        gy3250: Float
    ): Float {
        val gx23250 = gx3250 * gx3250
        val gy23250 = gy3250 * gy3250
        val den3250 = gx23250 + gy23250
        if (den3250 <= 1e-12f) return 0f

        return (abs(gx23250 - gy23250) / den3250)
            .coerceIn(0f, 1f)
    }

    private fun percentileSorted3250(
        sorted3250: FloatArray,
        q3250: Float
    ): Float {
        if (sorted3250.isEmpty()) return 0f
        if (sorted3250.size == 1) return sorted3250[0]

        val qClamped3250 = q3250.coerceIn(0f, 1f)
        val pos3250 = qClamped3250 * (sorted3250.size - 1).toFloat()
        val lo3250 = pos3250.toInt()
        val hi3250 = (lo3250 + 1).coerceAtMost(sorted3250.lastIndex)
        val frac3250 = pos3250 - lo3250.toFloat()

        return sorted3250[lo3250] * (1f - frac3250) +
            sorted3250[hi3250] * frac3250
    }
}
