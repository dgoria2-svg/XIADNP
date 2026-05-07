package com.dg.precaldnp.vision

import android.graphics.PointF
import kotlin.math.max
import kotlin.math.roundToInt

data class SemanticPolylinePriorResult3250<T>(
    val polylines3250: List<T>,
    val rawCount3250: Int,
    val keepCount3250: Int,
    val dropSkinCount3250: Int,
    val fallback3250: Boolean,
    val reason3250: String,
    val skinOnlyU83250: ByteArray,
    val eyeglassProtectU83250: ByteArray
)

object SemanticPolylinePrior3250 {

    fun <T> filter3250(
        eyeLabel3250: String,
        polylines3250: List<T>,
        pointsOf3250: (T) -> List<PointF>,
        w3250: Int,
        h3250: Int,
        skinU83250: ByteArray?,
        eyeglassU83250: ByteArray?,
        filPtsLocal3250: List<PointF>
    ): SemanticPolylinePriorResult3250<T> {
        val n3250 = w3250 * h3250

        if (
            w3250 <= 0 ||
            h3250 <= 0 ||
            polylines3250.isEmpty() ||
            skinU83250 == null ||
            eyeglassU83250 == null ||
            skinU83250.size < n3250 ||
            eyeglassU83250.size < n3250
        ) {
            return fallback3250(
                eyeLabel3250 = eyeLabel3250,
                polylines3250 = polylines3250,
                n3250 = max(0, n3250),
                reason3250 = "bad_input"
            )
        }

        val eyeglassProtectU83250 = dilateMask3250(
            srcU83250 = eyeglassU83250,
            w3250 = w3250,
            h3250 = h3250,
            radius3250 = 7
        )

        val skinOnlyU83250 = ByteArray(n3250)

        for (i3250 in 0 until n3250) {
            val s3250 = skinU83250[i3250].toInt() and 0xFF
            val e3250 = eyeglassProtectU83250[i3250].toInt() and 0xFF

            if (s3250 != 0 && e3250 == 0) {
                skinOnlyU83250[i3250] = 255.toByte()
            }
        }

        val kept3250 = ArrayList<T>(polylines3250.size)
        var dropSkin3250 = 0

        for (poly3250 in polylines3250) {
            val pts3250 = pointsOf3250(poly3250)

            if (pts3250.size < 2) {
                kept3250.add(poly3250)
                continue
            }

            val skinFrac3250 = maskFrac3250(
                pts3250 = pts3250,
                maskU83250 = skinOnlyU83250,
                w3250 = w3250,
                h3250 = h3250
            )

            val eyeFrac3250 = maskFrac3250(
                pts3250 = pts3250,
                maskU83250 = eyeglassProtectU83250,
                w3250 = w3250,
                h3250 = h3250
            )

            val filFrac3250 = nearFilFrac3250(
                pts3250 = pts3250,
                filPtsLocal3250 = filPtsLocal3250,
                nearPx3250 = 16.0f
            )

            val drop3250 =
                skinFrac3250 >= 0.62f &&
                        eyeFrac3250 < 0.08f &&
                        filFrac3250 < 0.06f

            if (drop3250) {
                dropSkin3250++
            } else {
                kept3250.add(poly3250)
            }
        }

        val minKeep3250 = max(4, (polylines3250.size * 0.20f).roundToInt())

        if (kept3250.size < minKeep3250) {
            return SemanticPolylinePriorResult3250(
                polylines3250 = polylines3250,
                rawCount3250 = polylines3250.size,
                keepCount3250 = polylines3250.size,
                dropSkinCount3250 = dropSkin3250,
                fallback3250 = true,
                reason3250 = "too_few_keep_$eyeLabel3250",
                skinOnlyU83250 = skinOnlyU83250,
                eyeglassProtectU83250 = eyeglassProtectU83250
            )
        }

        return SemanticPolylinePriorResult3250(
            polylines3250 = kept3250,
            rawCount3250 = polylines3250.size,
            keepCount3250 = kept3250.size,
            dropSkinCount3250 = dropSkin3250,
            fallback3250 = false,
            reason3250 = "ok_$eyeLabel3250",
            skinOnlyU83250 = skinOnlyU83250,
            eyeglassProtectU83250 = eyeglassProtectU83250
        )
    }

    private fun <T> fallback3250(
        eyeLabel3250: String,
        polylines3250: List<T>,
        n3250: Int,
        reason3250: String
    ): SemanticPolylinePriorResult3250<T> {
        return SemanticPolylinePriorResult3250(
            polylines3250 = polylines3250,
            rawCount3250 = polylines3250.size,
            keepCount3250 = polylines3250.size,
            dropSkinCount3250 = 0,
            fallback3250 = true,
            reason3250 = "${reason3250}_$eyeLabel3250",
            skinOnlyU83250 = ByteArray(n3250),
            eyeglassProtectU83250 = ByteArray(n3250)
        )
    }

    private fun dilateMask3250(
        srcU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        radius3250: Int
    ): ByteArray {
        if (radius3250 <= 0) return srcU83250.copyOf()

        val out3250 = ByteArray(w3250 * h3250)

        for (y3250 in 0 until h3250) {
            for (x3250 in 0 until w3250) {
                var hit3250 = false

                for (dy3250 in -radius3250..radius3250) {
                    if (hit3250) break

                    val yy3250 = y3250 + dy3250
                    if (yy3250 !in 0 until h3250) continue

                    for (dx3250 in -radius3250..radius3250) {
                        val xx3250 = x3250 + dx3250
                        if (xx3250 !in 0 until w3250) continue

                        val j3250 = yy3250 * w3250 + xx3250
                        if ((srcU83250[j3250].toInt() and 0xFF) != 0) {
                            hit3250 = true
                            break
                        }
                    }
                }

                if (hit3250) {
                    out3250[y3250 * w3250 + x3250] = 255.toByte()
                }
            }
        }

        return out3250
    }

    private fun maskFrac3250(
        pts3250: List<PointF>,
        maskU83250: ByteArray,
        w3250: Int,
        h3250: Int
    ): Float {
        val step3250 = max(1, pts3250.size / 90)
        var total3250 = 0
        var hit3250 = 0
        var i3250 = 0

        while (i3250 < pts3250.size) {
            val p3250 = pts3250[i3250]
            val x3250 = p3250.x.roundToInt()
            val y3250 = p3250.y.roundToInt()

            if (x3250 in 0 until w3250 && y3250 in 0 until h3250) {
                total3250++

                val idx3250 = y3250 * w3250 + x3250
                if ((maskU83250[idx3250].toInt() and 0xFF) != 0) {
                    hit3250++
                }
            }

            i3250 += step3250
        }

        if (total3250 <= 0) return 0.0f
        return hit3250.toFloat() / total3250.toFloat()
    }

    private fun nearFilFrac3250(
        pts3250: List<PointF>,
        filPtsLocal3250: List<PointF>,
        nearPx3250: Float
    ): Float {
        if (pts3250.isEmpty() || filPtsLocal3250.isEmpty()) return 0.0f

        val near23250 = nearPx3250 * nearPx3250
        val stepP3250 = max(1, pts3250.size / 90)
        val stepF3250 = max(1, filPtsLocal3250.size / 140)

        var total3250 = 0
        var hit3250 = 0
        var i3250 = 0

        while (i3250 < pts3250.size) {
            val p3250 = pts3250[i3250]
            var near3250 = false
            var j3250 = 0

            while (j3250 < filPtsLocal3250.size) {
                val f3250 = filPtsLocal3250[j3250]
                val dx3250 = p3250.x - f3250.x
                val dy3250 = p3250.y - f3250.y

                if (dx3250 * dx3250 + dy3250 * dy3250 <= near23250) {
                    near3250 = true
                    break
                }

                j3250 += stepF3250
            }

            total3250++

            if (near3250) {
                hit3250++
            }

            i3250 += stepP3250
        }

        if (total3250 <= 0) return 0.0f
        return hit3250.toFloat() / total3250.toFloat()
    }
}