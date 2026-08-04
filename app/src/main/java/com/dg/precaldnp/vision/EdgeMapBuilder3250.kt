@file:Suppress("SameParameterValue", "MemberVisibilityCanBePrivate")

package com.dg.precaldnp.vision

import android.graphics.Bitmap
import android.graphics.Rect
import android.util.Log
import org.opencv.android.Utils
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object EdgeMapBuilder3250 {

    private const val TAG = "EdgeMapBuilder3250"
    private const val DEBUG_EDGE_SOURCE_AUDIT_3250 = false

    private const val EDGEMAP_K_H_3250 = 0.60f
    private const val EDGEMAP_K_V_3250 = 0.60f
    private const val EDGEMAP_EDGE_THR_FRAC_3250 = 0.16f
    private const val EDGEMAP_EDGE_THR_MIN_3250 = 6
    private const val EDGEMAP_HYST_LOW_FRAC_3250 = 0.85f
    private const val EDGEMAP_P95_CAP_K_3250 = 1.10f
    private const val EDGEMAP_TAN22_NUM_3250 = 41
    private const val EDGEMAP_TAN22_DEN_3250 = 100
    private const val EDGEMAP_TAN67_NUM_3250 = 241
    private const val EDGEMAP_TAN67_DEN_3250 = 100

    private const val EDGEMAP_TOPKILL_MIN_WEIGHT_3250 = 0.10f
    // Salida oficial fina:
    // conserva NMS + histéresis + limpieza + hard veto,
    // pero no dilata ni pega ramas que todavía tienen aire entre sí.
    //
    // La capacidad de engrosado queda disponible para auditoría o rollback,
    // pero no participa del EdgeMap operativo.
    private const val EDGEMAP_THICKEN_OUTPUT_3250 = false
    private const val EDGEMAP_THICKEN_RADIUS_PX_3250 = 1
    private const val EDGEMAP_THICKEN_ITERS_3250 = 1
    private const val EDGEMAP_MIN_EDGE_COMPONENT_AREA_PX_3250 = 18

    class RoiEdgePack3250(
        val roiRectGlobal3250: Rect,
        val w3250: Int,
        val h3250: Int,

        val grayU83250: ByteArray,

        // Gray paralelo: blur soft + blur strong, sin máscaras.
        val rimGrayU83250: ByteArray?,
        val rimEdgeU83250: ByteArray?,

        val scoreU83250: ByteArray,
        val hScoreU83250: ByteArray,
        val vScoreU83250: ByteArray,
        val cannyU83250: ByteArray,
        val edgeRawColdU83250: ByteArray,
        val edgeRawU83250: ByteArray,
        val edgePostU83250: ByteArray,
        val detectorInputU83250: ByteArray,
        val dirU83250: ByteArray,
        val thrScore3250: Int,
        val pctlScore3250: Double,
        val nonZeroRaw3250: Int,
        val nonZeroPost3250: Int,
        val vetoMaskU83250: ByteArray?
    )
    private data class OfficialEdgeResult3250(
        val edgePreMaskU83250: ByteArray,
        val edgeFinalU83250: ByteArray,
        val dirU83250: ByteArray,
        val scoreU83250: ByteArray,
        val thrHigh3250: Int,
        val p95Score3250: Int,
        val strong3250: Int,
        val candidates3250: Int,
        val preMaskNz3250: Int,
        val maskNz3250: Int,
        val finalNz3250: Int
    )

    private fun buildOfficialEdgeMapFromGrayU83250(
        grayU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        hardVetoMaskU83250: ByteArray?,
        debugTag3250: String
    ): OfficialEdgeResult3250 {
        val n3250 = w3250 * h3250
        require(grayU83250.size == n3250) {
            "OFFICIAL_EDGEMAP3250 gray size mismatch expected=$n3250 actual=${grayU83250.size}"
        }
        validateMaskSize3250(hardVetoMaskU83250, n3250, "hardVetoMaskU83250")

        val border3250 = 1.coerceIn(0, min(w3250, h3250) / 3)
        val score3250 = ShortArray(n3250)
        val dir3250 = ByteArray(n3250) { 255.toByte() }
        val kH1003250 = (EDGEMAP_K_H_3250 * 100f).toInt()
        val kV1003250 = (EDGEMAP_K_V_3250 * 100f).toInt()
        var maxScore3250 = 0
        var validCount3250 = 0

        fun u83250(i3250: Int): Int = grayU83250[i3250].toInt() and 0xFF

        for (y3250 in 1 until h3250 - 1) {
            if (y3250 < border3250 || y3250 >= h3250 - border3250) continue
            val off3250 = y3250 * w3250
            val offUp3250 = (y3250 - 1) * w3250
            val offDn3250 = (y3250 + 1) * w3250
            for (x3250 in 1 until w3250 - 1) {
                if (x3250 < border3250 || x3250 >= w3250 - border3250) continue
                val i3250 = off3250 + x3250
                val p00 = u83250(offUp3250 + x3250 - 1)
                val p01 = u83250(offUp3250 + x3250)
                val p02 = u83250(offUp3250 + x3250 + 1)
                val p10 = u83250(off3250 + x3250 - 1)
                val p12 = u83250(off3250 + x3250 + 1)
                val p20 = u83250(offDn3250 + x3250 - 1)
                val p21 = u83250(offDn3250 + x3250)
                val p22 = u83250(offDn3250 + x3250 + 1)
                val gx3250 = 3 * (p02 - p00) + 10 * (p12 - p10) + 3 * (p22 - p20)
                val gy3250 = 3 * (p20 - p00) + 10 * (p21 - p01) + 3 * (p22 - p02)
                val ax3250 = abs(gx3250)
                val ay3250 = abs(gy3250)
                val hScore1003250 = ay3250 * 100 - kH1003250 * ax3250
                val vScore1003250 = ax3250 * 100 - kV1003250 * ay3250
                val score1003250 = max(0, max(hScore1003250, vScore1003250))
                val s3250 = (score1003250 / 100).coerceIn(0, 32767)
                if (s3250 == 0) continue
                score3250[i3250] = s3250.toShort()
                dir3250[i3250] = edgeMapQuantizeDir3250(gx3250, gy3250, ax3250, ay3250).toByte()
                validCount3250++
                if (s3250 > maxScore3250) maxScore3250 = s3250
            }
        }

        if (validCount3250 < 256 || maxScore3250 <= 0) {
            val empty3250 = ByteArray(n3250)
            return OfficialEdgeResult3250(
                edgePreMaskU83250 = empty3250,
                edgeFinalU83250 = empty3250.copyOf(),
                dirU83250 = dir3250,
                scoreU83250 = ByteArray(n3250),
                thrHigh3250 = 0,
                p95Score3250 = 0,
                strong3250 = 0,
                candidates3250 = 0,
                preMaskNz3250 = 0,
                maskNz3250 = countNonZero3250(hardVetoMaskU83250 ?: ByteArray(0)),
                finalNz3250 = 0
            )
        }

        val hist3250 = IntArray(2048)
        var histN3250 = 0
        for (sRaw3250 in score3250) {
            val s3250 = sRaw3250.toInt()
            if (s3250 <= 0) continue
            val bin3250 = (s3250 * (hist3250.size - 1)) / maxScore3250.coerceAtLeast(1)
            hist3250[bin3250]++
            histN3250++
        }
        val p95Score3250 = edgeMapPercentileFromHist3250(hist3250, maxScore3250, 0.995f)
        val thrHigh3250 = edgeMapComputeThrHigh3250(maxScore3250, p95Score3250)
        val thrLow3250 = max(EDGEMAP_EDGE_THR_MIN_3250, (thrHigh3250 * EDGEMAP_HYST_LOW_FRAC_3250).toInt())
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
                val neighbors3250 = edgeMapNmsNeighbors3250(i3250, w3250, dirQ3250)
                if (s3250 < score3250[neighbors3250.first].toInt() ||
                    s3250 < score3250[neighbors3250.second].toInt()
                ) continue
                if (s3250 >= thrHigh3250) {
                    classMap3250[i3250] = 2
                    strong3250++
                } else {
                    classMap3250[i3250] = 1
                }
                candidates3250++
            }
        }

        val hysteresisU83250 = ByteArray(n3250)
        if (strong3250 > 0 && candidates3250 > 0) {
            val queue3250 = IntArray(candidates3250)
            var qh3250 = 0
            var qt3250 = 0
            for (i3250 in 0 until n3250) {
                if (classMap3250[i3250].toInt() == 2) {
                    hysteresisU83250[i3250] = 0xFF.toByte()
                    queue3250[qt3250++] = i3250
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
                            hysteresisU83250[j3250] = 0xFF.toByte()
                            queue3250[qt3250++] = j3250
                        }
                    }
                }
            }
        }

        val cleanPreMaskU83250 = removeSmallEdgeMapComponentsU83250(
            srcU83250 = hysteresisU83250,
            w3250 = w3250,
            h3250 = h3250,
            minArea3250 = EDGEMAP_MIN_EDGE_COMPONENT_AREA_PX_3250
        )
        val maskedU83250 = applyHardVetoToBinary3250(cleanPreMaskU83250, hardVetoMaskU83250)
        val cleanMaskedU83250 = removeSmallEdgeMapComponentsU83250(
            srcU83250 = maskedU83250,
            w3250 = w3250,
            h3250 = h3250,
            minArea3250 = EDGEMAP_MIN_EDGE_COMPONENT_AREA_PX_3250
        )
        // Término medio operativo:
        // - se conserva la selección fina de NMS;
        // - se conserva la histéresis para no cortar bordes débiles conectados;
        // - se conserva la limpieza de componentes y el hard veto;
        // - no se dilata la salida.
        //
        // Si existe un píxel de aire entre dos estructuras, permanece.
        // De esta forma findContours recibe líneas simples y no blobs pegados.
        val finalU83250 =
            if (EDGEMAP_THICKEN_OUTPUT_3250) {
                thickenOfficialEdgeMapU83250(
                    srcU83250 = cleanMaskedU83250,
                    w3250 = w3250,
                    h3250 = h3250,
                    radius3250 = EDGEMAP_THICKEN_RADIUS_PX_3250,
                    iters3250 = EDGEMAP_THICKEN_ITERS_3250,
                    hardVetoMaskU83250 = hardVetoMaskU83250
                )
            } else {
                cleanMaskedU83250.copyOf()
            }

        val dirFinalU83250 = dir3250.copyOf()

        // Sólo una dilatación puede crear píxeles sin dirección original.
        // Con salida fina no se toca dirFinal.
        if (EDGEMAP_THICKEN_OUTPUT_3250) {
            for (i3250 in 0 until n3250) {
                val isFinal3250 =
                    (finalU83250[i3250].toInt() and 0xFF) != 0

                val wasClean3250 =
                    (cleanMaskedU83250[i3250].toInt() and 0xFF) != 0

                if (isFinal3250 && !wasClean3250) {
                    dirFinalU83250[i3250] = 255.toByte()
                }
            }
        }
        val preMaskNz3250 = countNonZero3250(cleanPreMaskU83250)
        val maskNz3250 = countNonZero3250(hardVetoMaskU83250 ?: ByteArray(0))
        val finalNz3250 = countNonZero3250(finalU83250)

        if (DEBUG_EDGE_SOURCE_AUDIT_3250) {
            Log.d(
                TAG,
                "OFFICIAL_EDGEMAP_STATS3250[$debugTag3250] max=$maxScore3250 histN=$histN3250 p995=$p95Score3250 " +
                        "thrH=$thrHigh3250 thrL=$thrLow3250 strong=$strong3250 cand=$candidates3250 " +
                        "preMaskNZ=$preMaskNz3250 maskNZ=$maskNz3250 finalNZ=$finalNz3250 " +
                        "ccMin=$EDGEMAP_MIN_EDGE_COMPONENT_AREA_PX_3250 " +
                        "thickPostMask=$EDGEMAP_THICKEN_OUTPUT_3250 " +
                        "thickR=$EDGEMAP_THICKEN_RADIUS_PX_3250 " +
                        "output=${if (EDGEMAP_THICKEN_OUTPUT_3250) "THICKENED" else "THIN_NMS_HYSTERESIS_CLEAN"}"
            )
        }

        return OfficialEdgeResult3250(
            edgePreMaskU83250 = cleanPreMaskU83250,
            edgeFinalU83250 = finalU83250,
            dirU83250 = dirFinalU83250,
            scoreU83250 = normalizeShortScoreToU83250(score3250, maxScore3250),
            thrHigh3250 = thrHigh3250,
            p95Score3250 = p95Score3250,
            strong3250 = strong3250,
            candidates3250 = candidates3250,
            preMaskNz3250 = preMaskNz3250,
            maskNz3250 = maskNz3250,
            finalNz3250 = finalNz3250
        )
    }

    fun buildRoiEdgePackFromBitmap3250(
        stillBmp: Bitmap,
        roiRectGlobal3250: Rect,
        debugTag3250: String = "ROI",

        // Máscara actual del EdgeMap oficial.
        vetoMaskRoiU83250: ByteArray? = null,

        // Genera gray suavizado + EdgeMap paralelo.
        generateRimGray3250: Boolean = false,

        // Hard veto anatómico puro para el Rim Edge.
        // No contiene soft veto de ceja ni protección ONNX.
        rimHardVetoMaskRoiU83250: ByteArray? = null
    ): RoiEdgePack3250 {

        val roi = clampRect3250(roiRectGlobal3250, stillBmp.width, stillBmp.height)
        require(roi.width() > 4 && roi.height() > 4) {
            "EDGE3250: ROI invalido ${roi.width()}x${roi.height()}"
        }
        val hardAnatomyMaskRoiU83250 = vetoMaskRoiU83250
        Log.d(
            TAG,
            "EDGE_MASKS[$debugTag3250] hard=${countNonZero3250(hardAnatomyMaskRoiU83250 ?: ByteArray(0))} " +
                    "roiLocalHard=${vetoMaskRoiU83250 != null} " +
                    "mode=roi_local_surgical_veto"
        )
        val roiBmp = Bitmap.createBitmap(
            stillBmp,
            roi.left,
            roi.top,
            roi.width(),
            roi.height()
        )

        val rgba = Mat()
        Utils.bitmapToMat(roiBmp, rgba)

        val bgr = Mat()
        when (rgba.channels()) {
            4 -> Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)
            3 -> rgba.copyTo(bgr)
            1 -> Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_GRAY2BGR)
            else -> error("EDGE3250: channels inesperados=${rgba.channels()}")
        }

        val gray = Mat()
        Imgproc.cvtColor(bgr, gray, Imgproc.COLOR_BGR2GRAY)
        val grayRawU83250 = matU8ToByteArray3250(gray)

// ------------------------------------------------------------
// RIM GRAY PARALELO
//
// gray ROI
// → blurSoft
// → blurStrong
// → mezcla 35/65
//
// No usa FIL, ONNX ni máscaras.
// ------------------------------------------------------------
        val rimGrayU83250 =
            if (generateRimGray3250) {
                buildRimGrayNoMask3250(gray)
            } else {
                null
            }

// ------------------------------------------------------------
// RIM EDGE + HARD VETO
//
// Primero se genera el EdgeMap desde el gray suavizado.
// El hard veto se aplica dentro del EdgeMap después de:
// - Scharr
// - scores
// - NMS
// - histéresis
// - primera limpieza
//
// No participa softVeto de ceja.
// No participa ONNX.
// ------------------------------------------------------------
        val rimEdgeResult3250 =
            rimGrayU83250?.let { rimGray3250 ->
                buildOfficialEdgeMapFromGrayU83250(
                    grayU83250 = rimGray3250,
                    w3250 = roi.width(),
                    h3250 = roi.height(),
                    hardVetoMaskU83250 = rimHardVetoMaskRoiU83250,
                    debugTag3250 = "${debugTag3250}_RIM_HARD_VETO"
                )
            }
        val officialEdge3250 = buildOfficialEdgeMapFromGrayU83250(
            grayU83250 = grayRawU83250,
            w3250 = roi.width(),
            h3250 = roi.height(),
            hardVetoMaskU83250 = hardAnatomyMaskRoiU83250,
            debugTag3250 = debugTag3250
        )
        val pack = RoiEdgePack3250(
            roiRectGlobal3250 = roi,
            w3250 = roi.width(),
            h3250 = roi.height(),

            grayU83250 = grayRawU83250,
            rimGrayU83250 = rimGrayU83250,
            rimEdgeU83250 = rimEdgeResult3250?.edgeFinalU83250,

            scoreU83250 = officialEdge3250.scoreU83250,
            hScoreU83250 = officialEdge3250.scoreU83250,
            vScoreU83250 = officialEdge3250.scoreU83250,
            cannyU83250 = officialEdge3250.edgeFinalU83250,
            edgeRawColdU83250 = officialEdge3250.edgePreMaskU83250,
            edgeRawU83250 = officialEdge3250.edgePreMaskU83250,
            edgePostU83250 = officialEdge3250.edgeFinalU83250,
            detectorInputU83250 = officialEdge3250.edgeFinalU83250,
            dirU83250 = officialEdge3250.dirU83250,
            thrScore3250 = officialEdge3250.thrHigh3250,
            pctlScore3250 = officialEdge3250.p95Score3250.toDouble(),
            nonZeroRaw3250 = officialEdge3250.preMaskNz3250,
            nonZeroPost3250 = officialEdge3250.finalNz3250,
            vetoMaskU83250 = hardAnatomyMaskRoiU83250
        )
        Log.d(
            TAG,
            String.format(
                Locale.US,
                "OFFICIAL_EDGEMAP3250[%s] roi=(%d,%d %dx%d) thr=%d pctl=%.1f rawNZ=%d postNZ=%d",
                debugTag3250,
                roi.left,
                roi.top,
                roi.width(),
                roi.height(),
                pack.thrScore3250,
                pack.pctlScore3250,
                pack.nonZeroRaw3250,
                pack.nonZeroPost3250
            )
        )
        if (DEBUG_EDGE_SOURCE_AUDIT_3250) {
            Log.d(
                TAG,
                "OFFICIAL_EDGEMAP_OUTPUT3250[$debugTag3250] edgeCandidateNZ=${countNonZero3250(pack.edgePostU83250)} detectorInputNZ=${countNonZero3250(pack.detectorInputU83250)}"
            )
        }

        listOf(
            rgba,
            bgr,
            gray
        ).forEach { it.release() }
        roiBmp.recycle()

        return pack
    }

    private fun edgeMapPercentileFromHist3250(hist3250: IntArray, maxScore3250: Int, q3250: Float): Int {
        var total3250 = 0
        for (c3250 in hist3250) total3250 += c3250
        if (total3250 <= 0) return 0
        val target3250 = (total3250 * q3250).toInt().coerceIn(0, total3250 - 1)
        var acc3250 = 0
        for (bin3250 in hist3250.indices) {
            acc3250 += hist3250[bin3250]
            if (acc3250 > target3250) {
                return (bin3250 * maxScore3250) / (hist3250.size - 1).coerceAtLeast(1)
            }
        }
        return maxScore3250
    }

    private fun edgeMapComputeThrHigh3250(maxScore3250: Int, p95Score3250: Int): Int {
        val thrBase3250 = max(
            EDGEMAP_EDGE_THR_MIN_3250,
            (EDGEMAP_EDGE_THR_FRAC_3250 * maxScore3250.toFloat()).toInt()
        )
        val thrCap3250 = max(
            EDGEMAP_EDGE_THR_MIN_3250,
            (EDGEMAP_P95_CAP_K_3250 * p95Score3250.toFloat()).toInt()
        )
        return min(thrBase3250, thrCap3250).coerceAtLeast(EDGEMAP_EDGE_THR_MIN_3250)
    }

    private fun edgeMapQuantizeDir3250(gx3250: Int, gy3250: Int, ax3250: Int, ay3250: Int): Int {
        if (ax3250 == 0 && ay3250 == 0) return 0
        if (ay3250 * EDGEMAP_TAN22_DEN_3250 <= ax3250 * EDGEMAP_TAN22_NUM_3250) return 0
        if (ay3250 * EDGEMAP_TAN67_DEN_3250 >= ax3250 * EDGEMAP_TAN67_NUM_3250) return 2
        return if ((gx3250 xor gy3250) >= 0) 1 else 3
    }

    private fun edgeMapNmsNeighbors3250(i3250: Int, w3250: Int, dir3250: Int): Pair<Int, Int> {
        return when (dir3250) {
            0 -> (i3250 - 1) to (i3250 + 1)
            2 -> (i3250 - w3250) to (i3250 + w3250)
            1 -> (i3250 - w3250 - 1) to (i3250 + w3250 + 1)
            else -> (i3250 - w3250 + 1) to (i3250 + w3250 - 1)
        }
    }

    private fun applyHardVetoToBinary3250(edgeU83250: ByteArray, hardVetoMaskU83250: ByteArray?): ByteArray {
        val out3250 = edgeU83250.copyOf()
        if (hardVetoMaskU83250 == null || hardVetoMaskU83250.size != out3250.size) return out3250
        for (i3250 in out3250.indices) {
            if ((hardVetoMaskU83250[i3250].toInt() and 0xFF) != 0) out3250[i3250] = 0
        }
        return out3250
    }

    private fun thickenOfficialEdgeMapU83250(
        srcU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        radius3250: Int,
        iters3250: Int,
        hardVetoMaskU83250: ByteArray?
    ): ByteArray {
        val n3250 = w3250 * h3250
        if (srcU83250.size != n3250 || radius3250 <= 0 || iters3250 <= 0) return srcU83250
        var src3250 = srcU83250
        repeat(iters3250) {
            val dst3250 = ByteArray(n3250)
            for (y3250 in 0 until h3250) {
                val y03250 = max(0, y3250 - radius3250)
                val y13250 = min(h3250 - 1, y3250 + radius3250)
                val rowOut3250 = y3250 * w3250
                for (x3250 in 0 until w3250) {
                    val i3250 = rowOut3250 + x3250
                    if (hardVetoMaskU83250 != null &&
                        (hardVetoMaskU83250[i3250].toInt() and 0xFF) != 0
                    ) continue
                    val x03250 = max(0, x3250 - radius3250)
                    val x13250 = min(w3250 - 1, x3250 + radius3250)
                    var hit3250 = false
                    run {
                        var yy3250 = y03250
                        while (yy3250 <= y13250) {
                            val row3250 = yy3250 * w3250
                            var xx3250 = x03250
                            while (xx3250 <= x13250) {
                                if ((src3250[row3250 + xx3250].toInt() and 0xFF) != 0) {
                                    hit3250 = true
                                    return@run
                                }
                                xx3250++
                            }
                            yy3250++
                        }
                    }
                    if (hit3250) dst3250[i3250] = 0xFF.toByte()
                }
            }
            src3250 = dst3250
        }
        return src3250
    }

    private fun removeSmallEdgeMapComponentsU83250(
        srcU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        minArea3250: Int
    ): ByteArray {
        val n3250 = w3250 * h3250
        if (srcU83250.size != n3250 || minArea3250 <= 1) return srcU83250
        val out3250 = ByteArray(n3250)
        val seen3250 = ByteArray(n3250)
        val queue3250 = IntArray(n3250)
        val comp3250 = IntArray(n3250)
        for (start3250 in 0 until n3250) {
            if (seen3250[start3250].toInt() != 0) continue
            if ((srcU83250[start3250].toInt() and 0xFF) == 0) continue
            var head3250 = 0
            var tail3250 = 0
            var count3250 = 0
            seen3250[start3250] = 1
            queue3250[tail3250++] = start3250
            while (head3250 < tail3250) {
                val i3250 = queue3250[head3250++]
                comp3250[count3250++] = i3250
                val x3250 = i3250 % w3250
                val y3250 = i3250 / w3250
                for (dy3250 in -1..1) {
                    val yy3250 = y3250 + dy3250
                    if (yy3250 < 0 || yy3250 >= h3250) continue
                    for (dx3250 in -1..1) {
                        if (dx3250 == 0 && dy3250 == 0) continue
                        val xx3250 = x3250 + dx3250
                        if (xx3250 < 0 || xx3250 >= w3250) continue
                        val j3250 = yy3250 * w3250 + xx3250
                        if (seen3250[j3250].toInt() != 0) continue
                        if ((srcU83250[j3250].toInt() and 0xFF) == 0) continue
                        seen3250[j3250] = 1
                        queue3250[tail3250++] = j3250
                    }
                }
            }
            if (count3250 >= minArea3250) {
                for (k3250 in 0 until count3250) out3250[comp3250[k3250]] = 0xFF.toByte()
            }
        }
        return out3250
    }

    private fun normalizeShortScoreToU83250(score3250: ShortArray, maxScore3250: Int): ByteArray {
        val out3250 = ByteArray(score3250.size)
        if (maxScore3250 <= 0) return out3250
        for (i3250 in score3250.indices) {
            val v3250 = ((score3250[i3250].toInt().coerceAtLeast(0) * 255.0f) / maxScore3250.toFloat())
                .roundToInt()
                .coerceIn(0, 255)
            out3250[i3250] = v3250.toByte()
        }
        return out3250
    }
    private fun buildRimGrayNoMask3250(
        gray3250: Mat
    ): ByteArray {
        require(gray3250.type() == CvType.CV_8UC1) {
            "RIM_GRAY3250 espera CV_8UC1, llegó type=${gray3250.type()}"
        }

        val blurSoft3250 = Mat()
        val blurStrong3250 = Mat()

        try {
            // Mismos tamaños base de la versión anterior:
            // soft=3 y strong=11.
            Imgproc.GaussianBlur(
                gray3250,
                blurSoft3250,
                Size(3.0, 3.0),
                0.0
            )

            Imgproc.GaussianBlur(
                gray3250,
                blurStrong3250,
                Size(11.0, 11.0),
                0.0
            )

            val softU83250 =
                matU8ToByteArray3250(blurSoft3250)

            val strongU83250 =
                matU8ToByteArray3250(blurStrong3250)

            val outU83250 =
                ByteArray(softU83250.size)

            for (i3250 in outU83250.indices) {
                val soft3250 =
                    softU83250[i3250].toInt() and 0xFF

                val strong3250 =
                    strongU83250[i3250].toInt() and 0xFF

                // Mezcla global equivalente a la rama útil anterior,
                // pero aplicada a toda la ROI y sin ninguna máscara.
                val value3250 =
                    (
                            soft3250 * 0.35f +
                                    strong3250 * 0.65f
                            )
                        .roundToInt()
                        .coerceIn(0, 255)

                outU83250[i3250] =
                    value3250.toByte()
            }

            return outU83250

        } finally {
            blurSoft3250.release()
            blurStrong3250.release()
        }
    }

    private fun matU8ToByteArray3250(mat: Mat): ByteArray {
        require(mat.type() == CvType.CV_8UC1) {
            "EDGE3250: matU8ToByteArray espera CV_8UC1, llegó type=${mat.type()}"
        }
        val arr = ByteArray(mat.rows() * mat.cols())
        mat.get(0, 0, arr)
        return arr
    }

    private fun countNonZero3250(arr: ByteArray): Int {
        var c = 0
        for (b in arr) {
            if ((b.toInt() and 0xFF) != 0) c++
        }
        return c
    }

    private fun validateMaskSize3250(maskU83250: ByteArray?, n3250: Int, name3250: String) {
        require(maskU83250 == null || maskU83250.size == n3250) {
            "OFFICIAL_EDGEMAP3250: $name3250 size mismatch expected=$n3250 actual=${maskU83250?.size}"
        }
    }

    private fun clampRect3250(r: Rect, maxW: Int, maxH: Int): Rect {
        val l = r.left.coerceIn(0, maxW - 1)
        val t = r.top.coerceIn(0, maxH - 1)
        val rr = r.right.coerceIn(l + 1, maxW)
        val bb = r.bottom.coerceIn(t + 1, maxH)
        return Rect(l, t, rr, bb)
    }

}
