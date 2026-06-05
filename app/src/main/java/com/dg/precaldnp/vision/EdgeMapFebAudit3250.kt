@file:Suppress("SameParameterValue")

package com.dg.precaldnp.vision

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Audit-only February-style edge binary.
 *
 * This object is deliberately disconnected from the official detector input:
 * it only reads the ROI gray that the current edge map already produced and
 * writes a 0/255 PNG for visual inspection.
 */
object EdgeMapFebAudit3250 {

    private const val TAG = "EdgeMapFebAudit3250"

    private const val K_H = 0.60f
    private const val K_V = 0.60f
    private const val EDGE_THR_FRAC = 0.16f
    private const val EDGE_THR_MIN = 6
    private const val HYST_LOW_FRAC = 0.50f
    private const val P95_CAP_K = 1.10f

    private const val TAN22_NUM = 41
    private const val TAN22_DEN = 100
    private const val TAN67_NUM = 241
    private const val TAN67_DEN = 100

    private const val TOPKILL_MIN_WEIGHT = 0.10f
    private const val MASK_SCORE_WEIGHT = 0.40f

    data class AuditStats3250(
        val maxScore3250: Int,
        val p95Score3250: Int,
        val thrHigh3250: Int,
        val thrLow3250: Int,
        val strong3250: Int,
        val candidates3250: Int,
        val nonZero3250: Int
    )

    data class AuditResult3250(
        val w3250: Int,
        val h3250: Int,
        val edgeU83250: ByteArray,
        val stats3250: AuditStats3250
    )

    data class FebEyeMaskedResult3250(
        val w3250: Int,
        val h3250: Int,
        val baseU83250: ByteArray,
        val eyeMaskU83250: ByteArray?,
        val finalU83250: ByteArray,
        val baseNz3250: Int,
        val eyeMaskNz3250: Int,
        val finalNz3250: Int
    )

    fun dumpFromRoiPack3250(
        ctx: Context,
        pack3250: EdgeMapBuilder3250.RoiEdgePack3250,
        eyeLabel3250: String
    ): Uri? {
        val result3250 = buildFromGrayU83250(
            w3250 = pack3250.w3250,
            h3250 = pack3250.h3250,
            grayU83250 = pack3250.grayU83250,
            borderKillPx3250 = 1,
            topKillY3250 = 0,
            maskU83250 = null,
            debugTag3250 = eyeLabel3250
        )
        return saveBinaryPng3250(
            ctx = ctx,
            u8 = result3250.edgeU83250,
            w3250 = result3250.w3250,
            h3250 = result3250.h3250,
            displayName3250 = "EDGE_FEB_AUDIT_${eyeLabel3250}_${System.currentTimeMillis()}.png"
        )
    }

    fun dumpCurrentOutputFromRoiPack3250(
        ctx: Context,
        pack3250: EdgeMapBuilder3250.RoiEdgePack3250,
        eyeLabel3250: String
    ): Uri? {
        return saveBinaryPng3250(
            ctx = ctx,
            u8 = pack3250.detectorInputU83250,
            w3250 = pack3250.w3250,
            h3250 = pack3250.h3250,
            displayName3250 = "EDGE_3250_CURRENT_${eyeLabel3250}_${System.currentTimeMillis()}.png"
        )
    }

    fun buildFebEyeMaskedFromRoiPack3250(
        pack3250: EdgeMapBuilder3250.RoiEdgePack3250,
        eyeMaskU83250: ByteArray?,
        eyeLabel3250: String
    ): FebEyeMaskedResult3250 {
        val base3250 = buildFromGrayU83250(
            w3250 = pack3250.w3250,
            h3250 = pack3250.h3250,
            grayU83250 = pack3250.grayU83250,
            borderKillPx3250 = 1,
            topKillY3250 = 0,
            maskU83250 = null,
            debugTag3250 = "${eyeLabel3250}_FEB_PLUS_EYE_MASK_BASE"
        )
        val n3250 = pack3250.w3250 * pack3250.h3250
        val validMask3250 = eyeMaskU83250?.takeIf { it.size == n3250 }
        val final3250 = applyMaskToBinary3250(base3250.edgeU83250, validMask3250)
        return FebEyeMaskedResult3250(
            w3250 = pack3250.w3250,
            h3250 = pack3250.h3250,
            baseU83250 = base3250.edgeU83250,
            eyeMaskU83250 = validMask3250,
            finalU83250 = final3250,
            baseNz3250 = countNz3250(base3250.edgeU83250),
            eyeMaskNz3250 = countNz3250(validMask3250),
            finalNz3250 = countNz3250(final3250)
        )
    }

    fun dumpFebEyeMasked3250(
        ctx: Context,
        result3250: FebEyeMaskedResult3250,
        eyeLabel3250: String
    ): Uri? {
        return saveBinaryPng3250(
            ctx = ctx,
            u8 = result3250.finalU83250,
            w3250 = result3250.w3250,
            h3250 = result3250.h3250,
            displayName3250 = "EDGE_FEB_EYE_MASKED_${eyeLabel3250}_${System.currentTimeMillis()}.png"
        )
    }

    fun dumpSourceCompare3250(
        ctx: Context,
        currentU83250: ByteArray,
        febEyeMasked3250: FebEyeMaskedResult3250,
        eyeLabel3250: String
    ): Uri? {
        return saveComparePng3250(
            ctx = ctx,
            leftU83250 = currentU83250,
            rightU83250 = febEyeMasked3250.finalU83250,
            w3250 = febEyeMasked3250.w3250,
            h3250 = febEyeMasked3250.h3250,
            displayName3250 = "EDGE_SOURCE_COMPARE3250_${eyeLabel3250}_${System.currentTimeMillis()}.png"
        )
    }

    fun buildFromGrayU83250(
        w3250: Int,
        h3250: Int,
        grayU83250: ByteArray,
        borderKillPx3250: Int = 1,
        topKillY3250: Int = 0,
        maskU83250: ByteArray? = null,
        debugTag3250: String = "ROI"
    ): AuditResult3250 {
        if (w3250 <= 0 || h3250 <= 0) {
            return emptyResult3250(w3250, h3250)
        }

        val n3250 = w3250 * h3250
        if (grayU83250.size != n3250) {
            Log.w(TAG, "EDGE_FEB_AUDIT[$debugTag3250] bad gray size=${grayU83250.size} n=$n3250")
            return emptyResult3250(w3250, h3250)
        }
        if (maskU83250 != null && maskU83250.size != n3250) {
            Log.w(TAG, "EDGE_FEB_AUDIT[$debugTag3250] bad mask size=${maskU83250.size} n=$n3250")
            return emptyResult3250(w3250, h3250)
        }

        val border3250 = borderKillPx3250.coerceIn(0, min(w3250, h3250) / 3)
        val yKill3250 = topKillY3250.coerceIn(0, h3250)
        val hasTopKill3250 = yKill3250 in 1 until h3250
        val maskLocalU83250 = maskU83250
        val hasMask3250 = maskLocalU83250 != null
        val blurU83250 = if (hasMask3250) boxBlur3x3U83250(grayU83250, w3250, h3250) else grayU83250

        fun u83250(i3250: Int): Int = grayU83250[i3250].toInt() and 0xFF
        fun isMasked3250(i3250: Int): Boolean =
            maskLocalU83250 != null && ((maskLocalU83250[i3250].toInt() and 0xFF) != 0)

        fun pix3250(i3250: Int): Int {
            return if (isMasked3250(i3250)) blurU83250[i3250].toInt() and 0xFF else u83250(i3250)
        }

        fun topWeight3250(y3250: Int): Float {
            if (!hasTopKill3250 || y3250 >= yKill3250) return 1f
            val t3250 = y3250.toFloat() / yKill3250.toFloat().coerceAtLeast(1f)
            return (TOPKILL_MIN_WEIGHT + (1f - TOPKILL_MIN_WEIGHT) * t3250)
                .coerceIn(TOPKILL_MIN_WEIGHT, 1f)
        }

        val score3250 = ShortArray(n3250)
        val dir3250 = ByteArray(n3250)
        val kH1003250 = (K_H * 100f).toInt()
        val kV1003250 = (K_V * 100f).toInt()
        var maxScore3250 = 0
        var validCount3250 = 0

        for (y3250 in 1 until h3250 - 1) {
            if (y3250 < border3250 || y3250 >= h3250 - border3250) continue
            val topWeight3250 = topWeight3250(y3250)
            val off3250 = y3250 * w3250
            val offUp3250 = (y3250 - 1) * w3250
            val offDn3250 = (y3250 + 1) * w3250

            for (x3250 in 1 until w3250 - 1) {
                if (x3250 < border3250 || x3250 >= w3250 - border3250) continue
                val i3250 = off3250 + x3250
                val maskWeight3250 = if (isMasked3250(i3250)) MASK_SCORE_WEIGHT else 1f

                val p00 = pix3250(offUp3250 + x3250 - 1)
                val p01 = pix3250(offUp3250 + x3250)
                val p02 = pix3250(offUp3250 + x3250 + 1)
                val p10 = pix3250(off3250 + x3250 - 1)
                val p12 = pix3250(off3250 + x3250 + 1)
                val p20 = pix3250(offDn3250 + x3250 - 1)
                val p21 = pix3250(offDn3250 + x3250)
                val p22 = pix3250(offDn3250 + x3250 + 1)

                val gx3250 = 3 * (p02 - p00) + 10 * (p12 - p10) + 3 * (p22 - p20)
                val gy3250 = 3 * (p20 - p00) + 10 * (p21 - p01) + 3 * (p22 - p02)
                val ax3250 = abs(gx3250)
                val ay3250 = abs(gy3250)

                val hScore1003250 = ay3250 * 100 - kH1003250 * ax3250
                val vScore1003250 = ax3250 * 100 - kV1003250 * ay3250
                val score1003250 = max(0, max(hScore1003250, vScore1003250))
                var s3250 = (score1003250 / 100).coerceIn(0, 32767)
                if (s3250 == 0) continue

                s3250 = (s3250.toFloat() * topWeight3250 * maskWeight3250).toInt().coerceIn(0, 32767)
                if (s3250 == 0) continue

                score3250[i3250] = s3250.toShort()
                dir3250[i3250] = quantizeDir3250(gx3250, gy3250, ax3250, ay3250).toByte()
                validCount3250++
                if (s3250 > maxScore3250) maxScore3250 = s3250
            }
        }

        if (validCount3250 < 256 || maxScore3250 <= 0) {
            return AuditResult3250(
                w3250 = w3250,
                h3250 = h3250,
                edgeU83250 = ByteArray(n3250),
                stats3250 = AuditStats3250(maxScore3250, 0, 0, 0, 0, 0, 0)
            )
        }

        val p95Score3250 = p95FromScores3250(score3250, maxScore3250, maskU83250)
        val thrHigh3250 = computeThrHigh3250(maxScore3250, p95Score3250)
        val thrLow3250 = max(EDGE_THR_MIN, (thrHigh3250 * HYST_LOW_FRAC).toInt())
        val classMap3250 = ByteArray(n3250)
        var candidates3250 = 0
        var strong3250 = 0

        for (y3250 in 1 until h3250 - 1) {
            if (y3250 < border3250 || y3250 >= h3250 - border3250) continue
            val off3250 = y3250 * w3250
            for (x3250 in 1 until w3250 - 1) {
                if (x3250 < border3250 || x3250 >= w3250 - border3250) continue
                val i3250 = off3250 + x3250
                val s3250 = score3250[i3250].toInt()
                if (s3250 < thrLow3250) continue

                val dirQ3250 = dir3250[i3250].toInt() and 0xFF
                val neighbors3250 = nmsNeighbors3250(i3250, w3250, dirQ3250)
                if (s3250 < score3250[neighbors3250.first].toInt() ||
                    s3250 < score3250[neighbors3250.second].toInt()
                ) {
                    continue
                }

                if (s3250 >= thrHigh3250) {
                    classMap3250[i3250] = 2
                    strong3250++
                } else {
                    classMap3250[i3250] = 1
                }
                candidates3250++
            }
        }

        val out3250 = ByteArray(n3250)
        var nonZero3250 = 0
        if (strong3250 > 0 && candidates3250 > 0) {
            val queue3250 = IntArray(candidates3250)
            var qh3250 = 0
            var qt3250 = 0

            for (i3250 in 0 until n3250) {
                if (classMap3250[i3250].toInt() == 2) {
                    out3250[i3250] = 0xFF.toByte()
                    queue3250[qt3250++] = i3250
                    nonZero3250++
                }
            }

            while (qh3250 < qt3250) {
                val i3250 = queue3250[qh3250++]
                val x3250 = i3250 % w3250
                val y3250 = i3250 / w3250
                for (dy3250 in -1..1) {
                    for (dx3250 in -1..1) {
                        if (dx3250 == 0 && dy3250 == 0) continue
                        val xx3250 = x3250 + dx3250
                        val yy3250 = y3250 + dy3250
                        if (xx3250 <= 0 || xx3250 >= w3250 - 1) continue
                        if (yy3250 <= 0 || yy3250 >= h3250 - 1) continue
                        if (xx3250 < border3250 || xx3250 >= w3250 - border3250) continue
                        if (yy3250 < border3250 || yy3250 >= h3250 - border3250) continue
                        val j3250 = yy3250 * w3250 + xx3250
                        if (classMap3250[j3250].toInt() == 1) {
                            classMap3250[j3250] = 2
                            out3250[j3250] = 0xFF.toByte()
                            queue3250[qt3250++] = j3250
                            nonZero3250++
                        }
                    }
                }
            }
        }

        Log.d(
            TAG,
            "EDGE_FEB_AUDIT[$debugTag3250] max=$maxScore3250 p95=$p95Score3250 " +
                    "thrH=$thrHigh3250 thrL=$thrLow3250 strong=$strong3250 " +
                    "cand=$candidates3250 nz=$nonZero3250"
        )

        return AuditResult3250(
            w3250 = w3250,
            h3250 = h3250,
            edgeU83250 = out3250,
            stats3250 = AuditStats3250(
                maxScore3250 = maxScore3250,
                p95Score3250 = p95Score3250,
                thrHigh3250 = thrHigh3250,
                thrLow3250 = thrLow3250,
                strong3250 = strong3250,
                candidates3250 = candidates3250,
                nonZero3250 = nonZero3250
            )
        )
    }

    private fun emptyResult3250(w3250: Int, h3250: Int): AuditResult3250 {
        val n3250 = if (w3250 > 0 && h3250 > 0) w3250 * h3250 else 0
        return AuditResult3250(
            w3250 = w3250.coerceAtLeast(0),
            h3250 = h3250.coerceAtLeast(0),
            edgeU83250 = ByteArray(n3250),
            stats3250 = AuditStats3250(0, 0, 0, 0, 0, 0, 0)
        )
    }

    private fun p95FromScores3250(
        score3250: ShortArray,
        maxScore3250: Int,
        maskU83250: ByteArray?
    ): Int {
        val bins3250 = 2048
        val hist3250 = IntArray(bins3250)
        var histN3250 = fillHist3250(score3250, maxScore3250, maskU83250, hist3250)
        if (histN3250 < 128) {
            java.util.Arrays.fill(hist3250, 0)
            histN3250 = fillHist3250(score3250, maxScore3250, null, hist3250)
        }
        if (histN3250 <= 0) return 0

        val target3250 = (histN3250 * 0.95f).toInt().coerceIn(0, histN3250 - 1)
        var acc3250 = 0
        for (bin3250 in 0 until bins3250) {
            acc3250 += hist3250[bin3250]
            if (acc3250 > target3250) {
                return (bin3250 * maxScore3250) / (bins3250 - 1).coerceAtLeast(1)
            }
        }
        return maxScore3250
    }

    private fun fillHist3250(
        score3250: ShortArray,
        maxScore3250: Int,
        maskU83250: ByteArray?,
        hist3250: IntArray
    ): Int {
        var n3250 = 0
        val bins3250 = hist3250.size
        for (i3250 in score3250.indices) {
            if (maskU83250 != null && ((maskU83250[i3250].toInt() and 0xFF) != 0)) continue
            val s3250 = score3250[i3250].toInt()
            if (s3250 <= 0) continue
            val bin3250 = (s3250 * (bins3250 - 1)) / maxScore3250.coerceAtLeast(1)
            hist3250[bin3250]++
            n3250++
        }
        return n3250
    }

    private fun computeThrHigh3250(maxScore3250: Int, p95Score3250: Int): Int {
        val thrBase3250 = max(EDGE_THR_MIN, (EDGE_THR_FRAC * maxScore3250.toFloat()).toInt())
        val thrCap3250 = max(EDGE_THR_MIN, (P95_CAP_K * p95Score3250.toFloat()).toInt())
        return min(thrBase3250, thrCap3250).coerceAtLeast(EDGE_THR_MIN)
    }

    private fun quantizeDir3250(gx3250: Int, gy3250: Int, ax3250: Int, ay3250: Int): Int {
        if (ax3250 == 0 && ay3250 == 0) return 0
        if (ay3250 * TAN22_DEN <= ax3250 * TAN22_NUM) return 0
        if (ay3250 * TAN67_DEN >= ax3250 * TAN67_NUM) return 2
        return if ((gx3250 xor gy3250) >= 0) 1 else 3
    }

    private fun nmsNeighbors3250(i3250: Int, w3250: Int, dir3250: Int): Pair<Int, Int> {
        return when (dir3250) {
            0 -> (i3250 - 1) to (i3250 + 1)
            2 -> (i3250 - w3250) to (i3250 + w3250)
            1 -> (i3250 - w3250 - 1) to (i3250 + w3250 + 1)
            else -> (i3250 - w3250 + 1) to (i3250 + w3250 - 1)
        }
    }

    private fun boxBlur3x3U83250(grayU83250: ByteArray, w3250: Int, h3250: Int): ByteArray {
        val out3250 = ByteArray(w3250 * h3250)
        if (w3250 <= 0 || h3250 <= 0) return out3250

        for (y3250 in 0 until h3250) {
            val y03250 = (y3250 - 1).coerceAtLeast(0)
            val y13250 = y3250
            val y23250 = (y3250 + 1).coerceAtMost(h3250 - 1)
            for (x3250 in 0 until w3250) {
                val x03250 = (x3250 - 1).coerceAtLeast(0)
                val x13250 = x3250
                val x23250 = (x3250 + 1).coerceAtMost(w3250 - 1)
                val sum3250 =
                    u8At3250(grayU83250, y03250, x03250, w3250) +
                            u8At3250(grayU83250, y03250, x13250, w3250) +
                            u8At3250(grayU83250, y03250, x23250, w3250) +
                            u8At3250(grayU83250, y13250, x03250, w3250) +
                            u8At3250(grayU83250, y13250, x13250, w3250) +
                            u8At3250(grayU83250, y13250, x23250, w3250) +
                            u8At3250(grayU83250, y23250, x03250, w3250) +
                            u8At3250(grayU83250, y23250, x13250, w3250) +
                            u8At3250(grayU83250, y23250, x23250, w3250)
                out3250[y3250 * w3250 + x3250] = (sum3250 / 9).coerceIn(0, 255).toByte()
            }
        }
        return out3250
    }

    private fun u8At3250(src3250: ByteArray, y3250: Int, x3250: Int, w3250: Int): Int {
        return src3250[y3250 * w3250 + x3250].toInt() and 0xFF
    }

    private fun applyMaskToBinary3250(edgeU83250: ByteArray, maskU83250: ByteArray?): ByteArray {
        val out3250 = edgeU83250.copyOf()
        if (maskU83250 == null || maskU83250.size != edgeU83250.size) return out3250
        for (i3250 in out3250.indices) {
            if ((maskU83250[i3250].toInt() and 0xFF) != 0) out3250[i3250] = 0
        }
        return out3250
    }

    private fun countNz3250(src3250: ByteArray?): Int {
        if (src3250 == null) return 0
        var n3250 = 0
        for (b3250 in src3250) {
            if ((b3250.toInt() and 0xFF) != 0) n3250++
        }
        return n3250
    }

    private fun saveBinaryPng3250(
        ctx: Context,
        u8: ByteArray,
        w3250: Int,
        h3250: Int,
        displayName3250: String
    ): Uri? {
        if (u8.size != w3250 * h3250 || w3250 <= 0 || h3250 <= 0) return null

        val bmp3250 = Bitmap.createBitmap(w3250, h3250, Bitmap.Config.ARGB_8888)
        val row3250 = IntArray(w3250)
        for (y3250 in 0 until h3250) {
            val off3250 = y3250 * w3250
            for (x3250 in 0 until w3250) {
                val v3250 = if ((u8[off3250 + x3250].toInt() and 0xFF) != 0) 255 else 0
                row3250[x3250] = (0xFF shl 24) or (v3250 shl 16) or (v3250 shl 8) or v3250
            }
            bmp3250.setPixels(row3250, 0, w3250, 0, y3250, w3250, 1)
        }

        val resolver3250 = ctx.contentResolver
        val values3250 = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName3250)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PrecalDNP")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val uri3250 = resolver3250.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values3250)
            ?: run {
                bmp3250.recycle()
                return null
            }

        return try {
            resolver3250.openOutputStream(uri3250)?.use { os3250 ->
                bmp3250.compress(Bitmap.CompressFormat.PNG, 100, os3250)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver3250.update(
                    uri3250,
                    ContentValues().apply {
                        put(MediaStore.Images.Media.IS_PENDING, 0)
                    },
                    null,
                    null
                )
            }
            Log.d(TAG, "EDGE_FEB_AUDIT saved name=$displayName3250 uri=$uri3250")
            uri3250
        } catch (t3250: Throwable) {
            Log.e(TAG, "EDGE_FEB_AUDIT save failed name=$displayName3250", t3250)
            try {
                resolver3250.delete(uri3250, null, null)
            } catch (_: Throwable) {
            }
            null
        } finally {
            bmp3250.recycle()
        }
    }

    private fun saveComparePng3250(
        ctx: Context,
        leftU83250: ByteArray,
        rightU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        displayName3250: String
    ): Uri? {
        val n3250 = w3250 * h3250
        if (leftU83250.size != n3250 || rightU83250.size != n3250 || w3250 <= 0 || h3250 <= 0) return null

        val outW3250 = w3250 * 2
        val bmp3250 = Bitmap.createBitmap(outW3250, h3250, Bitmap.Config.ARGB_8888)
        val row3250 = IntArray(outW3250)
        for (y3250 in 0 until h3250) {
            val off3250 = y3250 * w3250
            for (x3250 in 0 until w3250) {
                val lv3250 = if ((leftU83250[off3250 + x3250].toInt() and 0xFF) != 0) 255 else 0
                val rv3250 = if ((rightU83250[off3250 + x3250].toInt() and 0xFF) != 0) 255 else 0
                row3250[x3250] = (0xFF shl 24) or (lv3250 shl 16) or (lv3250 shl 8) or lv3250
                row3250[w3250 + x3250] = (0xFF shl 24) or (rv3250 shl 16) or (rv3250 shl 8) or rv3250
            }
            bmp3250.setPixels(row3250, 0, outW3250, 0, y3250, outW3250, 1)
        }

        val resolver3250 = ctx.contentResolver
        val values3250 = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName3250)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PrecalDNP")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val uri3250 = resolver3250.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values3250)
            ?: run {
                bmp3250.recycle()
                return null
            }

        return try {
            resolver3250.openOutputStream(uri3250)?.use { os3250 ->
                bmp3250.compress(Bitmap.CompressFormat.PNG, 100, os3250)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver3250.update(
                    uri3250,
                    ContentValues().apply {
                        put(MediaStore.Images.Media.IS_PENDING, 0)
                    },
                    null,
                    null
                )
            }
            Log.d(TAG, "EDGE_SOURCE_COMPARE3250 saved name=$displayName3250 uri=$uri3250")
            uri3250
        } catch (t3250: Throwable) {
            Log.e(TAG, "EDGE_SOURCE_COMPARE3250 save failed name=$displayName3250", t3250)
            try {
                resolver3250.delete(uri3250, null, null)
            } catch (_: Throwable) {
            }
            null
        } finally {
            bmp3250.recycle()
        }
    }
}
