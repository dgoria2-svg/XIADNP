package com.dg.precaldnp.vision

import org.opencv.core.CvType
import org.opencv.core.Mat
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * EdgeMap operativo trasladado desde DNPxIA.
 *
 * Fuente: gray original.
 * - Sobel 3x3.
 * - Magnitud sqrt(gx^2 + gy^2).
 * - Normalizacion robusta P99.8 -> 0..255.
 * - WEAK >= 30.
 * - STRONG >= 85.
 * - Coherencia local 5x5, minimo 2 vecinos, tolerancia angular 35 grados.
 * - Reconstruccion orientada desde STRONG siguiendo la tangente.
 * - Eliminacion final de highlights gray >= 245.
 *
 * Intencionalmente NO usa:
 * - Otsu.
 * - Canny.
 * - NMS.
 * - morfologia.
 * - dilatacion.
 * - bridge.
 * - connected-components.
 */
object JugoprexFirstCaptureCoreEdgeMap3250 {

    private const val MAG_CAP_PCTL_3250 = 0.998f
    private const val STRONG_3250 = 85
    private const val WEAK_FLOOR_3250 = 30

    private const val COHERENCE_RADIUS_3250 = 2
    private const val COHERENCE_MIN_NEIGHBORS_3250 = 2

    // cos(35 grados)
    private const val ORIENTATION_COS_35_3250 = 0.8191520f

    // Durante la propagacion 8-neighbor, el desplazamiento debe ser
    // preferentemente tangencial al borde.
    private const val TANGENT_TO_NORMAL_MIN_RATIO_3250 = 0.55f

    private const val HIGHLIGHT_THRESHOLD_3250 = 245

    fun buildFromGrayMat3250(gray3250: Mat, domain:ByteArray?=null): ByteArray {
        require(gray3250.type() == CvType.CV_8UC1) {
            "JugoprexFirstCaptureCoreEdgeMap3250 espera CV_8UC1, type=${gray3250.type()}"
        }

        val w3250 = gray3250.cols()
        val h3250 = gray3250.rows()
        val n3250 = w3250 * h3250

        if (w3250 < 5 || h3250 < 5 || n3250 <= 0) {
            return ByteArray(n3250.coerceAtLeast(0))
        }

        require(domain==null || domain.size==n3250)
        val grayU83250 = matToU83250(gray3250)

        val gxMap3250 = FloatArray(n3250)
        val gyMap3250 = FloatArray(n3250)
        val magMap3250 = FloatArray(n3250)
        val nxMap3250 = FloatArray(n3250)
        val nyMap3250 = FloatArray(n3250)

        var positiveCount3250 = 0

        fun grayAt3250(i3250: Int): Float =
            (grayU83250[i3250].toInt() and 0xFF).toFloat()

        // 1) Sobel 3x3 directo sobre gray.
        for (y3250 in 1 until h3250 - 1) {
            val off3250 = y3250 * w3250
            val offUp3250 = (y3250 - 1) * w3250
            val offDn3250 = (y3250 + 1) * w3250

            for (x3250 in 1 until w3250 - 1) {
                val i3250 = off3250 + x3250

                if(domain!=null && domain[i3250].toInt()==0)continue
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

        // 2) Normalizacion robusta P99.8 -> 255.
        val positives3250 = FloatArray(positiveCount3250)
        var positiveIndex3250 = 0

        for (mag3250 in magMap3250) {
            if (mag3250 > 0f) {
                positives3250[positiveIndex3250++] = mag3250
            }
        }

        positives3250.sort()

        val p998Magnitude3250 =
            percentileSorted3250(
                sorted3250 = positives3250,
                q3250 = MAG_CAP_PCTL_3250
            )

        val normalizationDen3250 =
            if (p998Magnitude3250 > 1e-6f) p998Magnitude3250 else 1f

        val strongMask3250 = ByteArray(n3250)
        val candidateMask3250 = ByteArray(n3250)

        for (i3250 in 0 until n3250) {
            val magFrac3250 =
                (magMap3250[i3250] / normalizationDen3250)
                    .coerceIn(0f, 1f)

            val normalized3250 =
                (Math.pow(magFrac3250.toDouble(), 0.85) * 255.0)
                    .roundToInt()
                    .coerceIn(0, 255)

            if (normalized3250 >= WEAK_FLOOR_3250) {
                candidateMask3250[i3250] = 1
            }

            if (normalized3250 >= STRONG_3250) {
                strongMask3250[i3250] = 1
            }
        }

        // 3) Coherencia local 5x5.
        val coherentMask3250 = ByteArray(n3250)
        val r3250 = COHERENCE_RADIUS_3250

        for (y3250 in r3250 until h3250 - r3250) {
            for (x3250 in r3250 until w3250 - r3250) {
                val i3250 = y3250 * w3250 + x3250

                if (candidateMask3250[i3250].toInt() == 0) continue

                val nx3250 = nxMap3250[i3250]
                val ny3250 = nyMap3250[i3250]

                if (nx3250 == 0f && ny3250 == 0f) continue

                val tx3250 = -ny3250
                val ty3250 = nx3250
                var goodNeighbors3250 = 0

                loopNeighbors@ for (dy3250 in -r3250..r3250) {
                    for (dx3250 in -r3250..r3250) {
                        if (dx3250 == 0 && dy3250 == 0) continue

                        val xx3250 = x3250 + dx3250
                        val yy3250 = y3250 + dy3250
                        val j3250 = yy3250 * w3250 + xx3250

                        if (candidateMask3250[j3250].toInt() == 0) continue

                        val nx23250 = nxMap3250[j3250]
                        val ny23250 = nyMap3250[j3250]

                        if (nx23250 == 0f && ny23250 == 0f) continue

                        val orientationDot3250 =
                            abs(nx3250 * nx23250 + ny3250 * ny23250)

                        if (orientationDot3250 < ORIENTATION_COS_35_3250) continue

                        val dxF3250 = dx3250.toFloat()
                        val dyF3250 = dy3250.toFloat()

                        val along3250 =
                            abs(dxF3250 * tx3250 + dyF3250 * ty3250)

                        val across3250 =
                            abs(dxF3250 * nx3250 + dyF3250 * ny3250)

                        if (along3250 >= across3250) {
                            goodNeighbors3250++

                            if (goodNeighbors3250 >= COHERENCE_MIN_NEIGHBORS_3250) {
                                coherentMask3250[i3250] = 1
                                break@loopNeighbors
                            }
                        }
                    }
                }
            }
        }

        // STRONG siempre puede sembrar reconstruccion.
        for (i3250 in 0 until n3250) {
            if (strongMask3250[i3250].toInt() != 0) {
                coherentMask3250[i3250] = 1
            }
        }

        // 4) Reconstruccion orientada desde STRONG.
        val reconstructedU83250 = ByteArray(n3250)
        val queue3250 = IntArray(n3250)
        var qHead3250 = 0
        var qTail3250 = 0

        for (i3250 in 0 until n3250) {
            if (strongMask3250[i3250].toInt() != 0) {
                reconstructedU83250[i3250] = 0xFF.toByte()
                queue3250[qTail3250++] = i3250
            }
        }

        while (qHead3250 < qTail3250) {
            val i3250 = queue3250[qHead3250++]

            val x3250 = i3250 % w3250
            val y3250 = i3250 / w3250

            val nx3250 = nxMap3250[i3250]
            val ny3250 = nyMap3250[i3250]

            if (nx3250 == 0f && ny3250 == 0f) continue

            val tx3250 = -ny3250
            val ty3250 = nx3250

            for (dy3250 in -1..1) {
                for (dx3250 in -1..1) {
                    if (dx3250 == 0 && dy3250 == 0) continue

                    val xx3250 = x3250 + dx3250
                    val yy3250 = y3250 + dy3250

                    if (xx3250 <= 0 || xx3250 >= w3250 - 1) continue
                    if (yy3250 <= 0 || yy3250 >= h3250 - 1) continue

                    val j3250 = yy3250 * w3250 + xx3250

                    if ((reconstructedU83250[j3250].toInt() and 0xFF) != 0) continue
                    if (coherentMask3250[j3250].toInt() == 0) continue

                    val nx23250 = nxMap3250[j3250]
                    val ny23250 = nyMap3250[j3250]

                    if (nx23250 == 0f && ny23250 == 0f) continue

                    val orientationDot3250 =
                        abs(nx3250 * nx23250 + ny3250 * ny23250)

                    if (orientationDot3250 < ORIENTATION_COS_35_3250) continue

                    val dxF3250 = dx3250.toFloat()
                    val dyF3250 = dy3250.toFloat()

                    val along3250 =
                        abs(dxF3250 * tx3250 + dyF3250 * ty3250)

                    val across3250 =
                        abs(dxF3250 * nx3250 + dyF3250 * ny3250)

                    if (
                        along3250 + 1e-6f <
                        TANGENT_TO_NORMAL_MIN_RATIO_3250 * across3250
                    ) {
                        continue
                    }

                    reconstructedU83250[j3250] = 0xFF.toByte()
                    queue3250[qTail3250++] = j3250
                }
            }
        }

        // 5) Highlights: misma regla operativa que DNPxIA, sin generar otra rama.
        for (i3250 in 0 until n3250) {
            val grayValue3250 = grayU83250[i3250].toInt() and 0xFF

            if (grayValue3250 >= HIGHLIGHT_THRESHOLD_3250) {
                reconstructedU83250[i3250] = 0
            }
        }

        return reconstructedU83250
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

    private fun matToU83250(mat3250: Mat): ByteArray {
        val out3250 = ByteArray((mat3250.total() * mat3250.channels()).toInt())

        if (mat3250.isContinuous) {
            mat3250.get(0, 0, out3250)
        } else {
            val clone3250 = mat3250.clone()
            try {
                clone3250.get(0, 0, out3250)
            } finally {
                clone3250.release()
            }
        }

        return out3250
    }
}
