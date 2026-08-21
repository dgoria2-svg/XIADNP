@file:Suppress("SameParameterValue", "MemberVisibilityCanBePrivate")

package com.dg.precaldnp.vision

import android.graphics.Bitmap
import android.graphics.Rect
import android.util.Log
import org.opencv.android.Utils
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

object EdgeMapBuilder3250 {

    private const val TAG = "EdgeMapBuilder3250"
    private const val DEBUG_EDGE_SOURCE_AUDIT_3250 = false

    private const val EDGEMAP_K_H_3250 = 0.60f
    private const val EDGEMAP_K_V_3250 = 0.60f
    private const val EDGEMAP_K_DIAG_3250 = 0.60f
    private const val EDGEMAP_HIGH_PCTL_3250 = 0.90f
    private const val EDGEMAP_CAP_PCTL_3250 = 0.995f
    private const val EDGEMAP_CAP_FRAC_3250 = 0.20f
    private const val EDGEMAP_HYST_LOW_FRAC_3250 = 0.75f
    private const val EDGEMAP_TAN22_NUM_3250 = 41
    private const val EDGEMAP_TAN22_DEN_3250 = 100
    private const val EDGEMAP_TAN67_NUM_3250 = 241
    private const val EDGEMAP_TAN67_DEN_3250 = 100

    // Salida oficial fina:
    // conserva NMS + histéresis + limpieza + hard veto,
    // pero no dilata ni pega ramas que todavía tienen aire entre sí.
    //
    // La capacidad de engrosado queda disponible para auditoría o rollback,
    // pero no participa del EdgeMap operativo.
    private const val EDGEMAP_THICKEN_OUTPUT_3250 = false
    private const val EDGEMAP_THICKEN_RADIUS_PX_3250 = 1
    private const val EDGEMAP_THICKEN_ITERS_3250 = 1
    private const val EDGEMAP_MIN_EDGE_COMPONENT_AREA_PX_3250 = 24
    private const val EDGEMAP_CANNY_ENABLED_3250 = false
    private const val EDGEMAP_CANNY_LOW_THR_3250 = 24.0
    private const val EDGEMAP_CANNY_HIGH_THR_3250 = 72.0
    private const val EDGEMAP_CANNY_MIN_COMPONENT_AREA_PX_3250 = 6

    class RoiEdgePack3250(
        val roiRectGlobal3250: Rect,
        val w3250: Int,
        val h3250: Int,

        val grayU83250: ByteArray,

        val edgeRawU83250: ByteArray,
        val edgePostU83250: ByteArray,
        val detectorInputU83250: ByteArray,
        val edgeDirU83250: ByteArray,
        val thrScore3250: Int,
        val pctlScore3250: Double,
        val nonZeroRaw3250: Int,
        val nonZeroPost3250: Int,
        val cannyAddedNz3250: Int
    )
    private  class OfficialEdgeResult3250(
        val edgePreMaskU83250: ByteArray,
        val edgeFinalU83250: ByteArray,
        val edgeDirU83250: ByteArray,
        val thrHigh3250: Int,
        val p95Score3250: Int,
        val preMaskNz3250: Int,
        val finalNz3250: Int,
        val cannyAddedNz3250: Int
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
        val blurred3250 = gaussian3x3Reflect3250(grayU83250, w3250, h3250)
        val gxMap3250 = FloatArray(n3250)
        val gyMap3250 = FloatArray(n3250)
        val score3250 = FloatArray(n3250)
        val dir3250 = ByteArray(n3250) { 255.toByte() }
        val invSqrt23250 = (1.0 / sqrt(2.0)).toFloat()
        var maxScoreF3250 = 0f

        for (y3250 in 1 until h3250 - 1) {
            val off3250 = y3250 * w3250
            val offUp3250 = (y3250 - 1) * w3250
            val offDn3250 = (y3250 + 1) * w3250
            for (x3250 in 1 until w3250 - 1) {
                val i3250 = off3250 + x3250
                val p00 = blurred3250[offUp3250 + x3250 - 1]
                val p01 = blurred3250[offUp3250 + x3250]
                val p02 = blurred3250[offUp3250 + x3250 + 1]
                val p10 = blurred3250[off3250 + x3250 - 1]
                val p12 = blurred3250[off3250 + x3250 + 1]
                val p20 = blurred3250[offDn3250 + x3250 - 1]
                val p21 = blurred3250[offDn3250 + x3250]
                val p22 = blurred3250[offDn3250 + x3250 + 1]

                val gx3250 = 3f * (p02 - p00) + 10f * (p12 - p10) + 3f * (p22 - p20)
                val gy3250 = 3f * (p20 - p00) + 10f * (p21 - p01) + 3f * (p22 - p02)
                gxMap3250[i3250] = gx3250
                gyMap3250[i3250] = gy3250

                val ax3250 = abs(gx3250)
                val ay3250 = abs(gy3250)
                if (ax3250 > 0f || ay3250 > 0f) {
                    val gxI3250 = gx3250.roundToInt()
                    val gyI3250 = gy3250.roundToInt()
                    dir3250[i3250] = edgeMapQuantizeDir3250(
                        gxI3250,
                        gyI3250,
                        abs(gxI3250),
                        abs(gyI3250)
                    ).toByte()
                }

                val hScore3250 = max(0f, ay3250 - EDGEMAP_K_H_3250 * ax3250)
                val vScore3250 = max(0f, ax3250 - EDGEMAP_K_V_3250 * ay3250)
                val a453250 = abs(gx3250 + gy3250) * invSqrt23250
                val a1353250 = abs(gx3250 - gy3250) * invSqrt23250
                val d453250 = max(0f, a453250 - EDGEMAP_K_DIAG_3250 * a1353250)
                val d1353250 = max(0f, a1353250 - EDGEMAP_K_DIAG_3250 * a453250)
                val s3250 = max(max(hScore3250, vScore3250), max(d453250, d1353250))
                score3250[i3250] = s3250
                if (s3250 > maxScoreF3250) maxScoreF3250 = s3250
            }
        }

        // NMS subpixel sobre la dirección real del gradiente.
        val nmsScore3250 = FloatArray(n3250)
        var positiveCount3250 = 0
        for (y3250 in 1 until h3250 - 1) {
            for (x3250 in 1 until w3250 - 1) {
                val i3250 = y3250 * w3250 + x3250
                val s3250 = score3250[i3250]
                val gx3250 = gxMap3250[i3250]
                val gy3250 = gyMap3250[i3250]
                val mag3250 = sqrt(gx3250 * gx3250 + gy3250 * gy3250)
                if (s3250 <= 0f || mag3250 <= 1e-6f) continue
                val dx3250 = gx3250 / mag3250
                val dy3250 = gy3250 / mag3250
                val forward3250 = bilinearScore3250(
                    score3250, w3250, h3250, x3250 + dx3250, y3250 + dy3250
                )
                val backward3250 = bilinearScore3250(
                    score3250, w3250, h3250, x3250 - dx3250, y3250 - dy3250
                )
                if (s3250 >= forward3250 && s3250 >= backward3250) {
                    nmsScore3250[i3250] = s3250
                    positiveCount3250++
                }
            }
        }

        val positives3250 = FloatArray(positiveCount3250)
        var positiveIndex3250 = 0
        for (s3250 in nmsScore3250) {
            if (s3250 > 0f) positives3250[positiveIndex3250++] = s3250
        }
        positives3250.sort()
        val p803250 = percentileSorted3250(positives3250, EDGEMAP_HIGH_PCTL_3250)
        val p9853250 = percentileSorted3250(positives3250, EDGEMAP_CAP_PCTL_3250)
        val thrHighF3250 = if (positives3250.isEmpty()) {
            Float.POSITIVE_INFINITY
        } else {
            max(p803250, EDGEMAP_CAP_FRAC_3250 * p9853250)
        }
        val thrLowF3250 = EDGEMAP_HYST_LOW_FRAC_3250 * thrHighF3250
        val maxScore3250 = maxScoreF3250.roundToInt()
        val histN3250 = positives3250.size
        val p95Score3250 = p9853250.roundToInt()
        val thrHigh3250 = if (thrHighF3250.isFinite()) thrHighF3250.roundToInt() else 0
        val thrLow3250 = if (thrLowF3250.isFinite()) thrLowF3250.roundToInt() else 0
        val classMap3250 = ByteArray(n3250)
        var candidates3250 = 0
        var strong3250 = 0

        for (y3250 in 1 until h3250 - 1) {
            val off3250 = y3250 * w3250
            for (x3250 in 1 until w3250 - 1) {
                val i3250 = off3250 + x3250
                val s3250 = nmsScore3250[i3250]
                if (s3250 < thrLowF3250) continue
                if (s3250 >= thrHighF3250) {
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
        // El veto es 0/255 en coordenadas ROI-locales: cualquier píxel distinto
        // de cero elimina el edge correspondiente.
        val maskedU83250 = applyHardVetoToBinary3250(cleanPreMaskU83250, hardVetoMaskU83250)
        // No se repite connected-components después del veto: la máscara puede
        // cortar un arco válido en fragmentos pequeños y esa segunda limpieza
        // borraría evidencia real de la montura.
        val cleanMaskedU83250 = maskedU83250
        val cannyMaskedCleanU83250 =
            if (EDGEMAP_CANNY_ENABLED_3250) {
                val cannyRawU83250 = buildCannyBinaryFromGrayU83250(
                    grayU83250 = grayU83250,
                    w3250 = w3250,
                    h3250 = h3250,
                    lowThreshold3250 = EDGEMAP_CANNY_LOW_THR_3250,
                    highThreshold3250 = EDGEMAP_CANNY_HIGH_THR_3250
                )
                val cannyMaskedU83250 =
                    applyHardVetoToBinary3250(cannyRawU83250, hardVetoMaskU83250)
                removeSmallEdgeMapComponentsU83250(
                    srcU83250 = cannyMaskedU83250,
                    w3250 = w3250,
                    h3250 = h3250,
                    minArea3250 = EDGEMAP_CANNY_MIN_COMPONENT_AREA_PX_3250
                )
            } else {
                ByteArray(n3250)
            }

        // Canny sólo suma píxeles. El mapa oficial nunca pierde un punto.
        val cleanMaskedPlusCannyU83250 =
            orBinary3250(cleanMaskedU83250, cannyMaskedCleanU83250)
        val cannyAddedNz3250 =
            countAddedBinary3250(cleanMaskedU83250, cleanMaskedPlusCannyU83250)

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
                    srcU83250 = cleanMaskedPlusCannyU83250,
                    w3250 = w3250,
                    h3250 = h3250,
                    radius3250 = EDGEMAP_THICKEN_RADIUS_PX_3250,
                    iters3250 = EDGEMAP_THICKEN_ITERS_3250,
                    hardVetoMaskU83250 = hardVetoMaskU83250
                )
            } else {
                cleanMaskedPlusCannyU83250.copyOf()
            }

        val dirFinalU83250 = ByteArray(n3250) { 255.toByte() }
        for (i3250 in 0 until n3250) {
            if ((finalU83250[i3250].toInt() and 0xFF) != 0) {
                dirFinalU83250[i3250] = dir3250[i3250]
            }
        }

        // Sólo una dilatación puede crear píxeles sin dirección original.
        // Con salida fina no se toca dirFinal.
        if (EDGEMAP_THICKEN_OUTPUT_3250) {
            for (i3250 in 0 until n3250) {
                val isFinal3250 =
                    (finalU83250[i3250].toInt() and 0xFF) != 0

                val wasClean3250 =
                    (cleanMaskedPlusCannyU83250[i3250].toInt() and 0xFF) != 0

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
                "OFFICIAL_EDGEMAP_STATS3250[$debugTag3250] max=$maxScore3250 histN=$histN3250 p985=$p95Score3250 " +
                        "thrH=$thrHigh3250 thrL=$thrLow3250 strong=$strong3250 cand=$candidates3250 " +
                        "preMaskNZ=$preMaskNz3250 maskNZ=$maskNz3250 finalNZ=$finalNz3250 " +
                        "cannyEnabled=$EDGEMAP_CANNY_ENABLED_3250 cannyAddedNZ=$cannyAddedNz3250 " +
                        "ccMin=$EDGEMAP_MIN_EDGE_COMPONENT_AREA_PX_3250 " +
                        "thickPostMask=$EDGEMAP_THICKEN_OUTPUT_3250 " +
                        "thickR=$EDGEMAP_THICKEN_RADIUS_PX_3250 " +
                        "output=${if (EDGEMAP_THICKEN_OUTPUT_3250) "THICKENED" else "THIN_NMS_HYSTERESIS_CLEAN"}"
            )
        }

        return OfficialEdgeResult3250(
            edgePreMaskU83250 = cleanPreMaskU83250,
            edgeFinalU83250 = finalU83250,
            edgeDirU83250 = dirFinalU83250,
            thrHigh3250 = thrHigh3250,
            p95Score3250 = p95Score3250,
            preMaskNz3250 = preMaskNz3250,
            finalNz3250 = finalNz3250,
            cannyAddedNz3250 = cannyAddedNz3250
        )
    }

    fun buildRoiEdgePackFromBitmap3250(
        stillBmp: Bitmap,
        roiRectGlobal3250: Rect,
        debugTag3250: String = "ROI",

        // Máscara actual del EdgeMap oficial.
        vetoMaskRoiU83250: ByteArray? = null

        // Genera gray suavizado + EdgeMap paralelo.

        // Hard veto anatómico puro para el Rim Edge.
        // No contiene soft veto de ceja ni protección ONNX.
    ): RoiEdgePack3250 {

        val roi = clampRect3250(roiRectGlobal3250, stillBmp.width, stillBmp.height)
        require(roi.width() > 4 && roi.height() > 4) {
            "EDGE3250: ROI invalido ${roi.width()}x${roi.height()}"
        }
        Log.d(
            TAG,
            "EDGE_MASKS[$debugTag3250] hard=${countNonZero3250(vetoMaskRoiU83250 ?: ByteArray(0))} " +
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

        val officialEdge3250 = buildOfficialEdgeMapFromGrayU83250(
            grayU83250 = grayRawU83250,
            w3250 = roi.width(),
            h3250 = roi.height(),
            hardVetoMaskU83250 = vetoMaskRoiU83250,
            debugTag3250 = debugTag3250
        )
        val pack = RoiEdgePack3250(
            roiRectGlobal3250 = roi,
            w3250 = roi.width(),
            h3250 = roi.height(),

            grayU83250 = grayRawU83250,

            edgeRawU83250 = officialEdge3250.edgePreMaskU83250,
            edgePostU83250 = officialEdge3250.edgeFinalU83250,
            detectorInputU83250 = officialEdge3250.edgeFinalU83250,
            edgeDirU83250 = officialEdge3250.edgeDirU83250,
            thrScore3250 = officialEdge3250.thrHigh3250,
            pctlScore3250 = officialEdge3250.p95Score3250.toDouble(),
            nonZeroRaw3250 = officialEdge3250.preMaskNz3250,
            nonZeroPost3250 = officialEdge3250.finalNz3250,
            cannyAddedNz3250 = officialEdge3250.cannyAddedNz3250
        )
        Log.d(
            TAG,
            String.format(
                Locale.US,
                "OFFICIAL_EDGEMAP3250[%s] roi=(%d,%d %dx%d) thr=%d pctl=%.1f rawNZ=%d postNZ=%d cannyAddedNZ=%d",
                debugTag3250,
                roi.left,
                roi.top,
                roi.width(),
                roi.height(),
                pack.thrScore3250,
                pack.pctlScore3250,
                pack.nonZeroRaw3250,
                pack.nonZeroPost3250,
                pack.cannyAddedNz3250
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

    private fun gaussian3x3Reflect3250(
        grayU83250: ByteArray,
        w3250: Int,
        h3250: Int
    ): FloatArray {
        val tmp3250 = FloatArray(grayU83250.size)
        val out3250 = FloatArray(grayU83250.size)
        fun u83250(i3250: Int): Float = (grayU83250[i3250].toInt() and 0xFF).toFloat()

        for (y3250 in 0 until h3250) {
            val row3250 = y3250 * w3250
            for (x3250 in 0 until w3250) {
                val xm3250 = reflectIndex3250(x3250 - 1, w3250)
                val xp3250 = reflectIndex3250(x3250 + 1, w3250)
                tmp3250[row3250 + x3250] = (
                        u83250(row3250 + xm3250) +
                                2f * u83250(row3250 + x3250) +
                                u83250(row3250 + xp3250)
                        ) * 0.25f
            }
        }
        for (y3250 in 0 until h3250) {
            val ym3250 = reflectIndex3250(y3250 - 1, h3250) * w3250
            val yc3250 = y3250 * w3250
            val yp3250 = reflectIndex3250(y3250 + 1, h3250) * w3250
            for (x3250 in 0 until w3250) {
                out3250[yc3250 + x3250] = (
                        tmp3250[ym3250 + x3250] +
                                2f * tmp3250[yc3250 + x3250] +
                                tmp3250[yp3250 + x3250]
                        ) * 0.25f
            }
        }
        return out3250
    }

    private fun reflectIndex3250(index3250: Int, size3250: Int): Int = when {
        index3250 < 0 -> -index3250 - 1
        index3250 >= size3250 -> 2 * size3250 - index3250 - 1
        else -> index3250
    }

    private fun bilinearScore3250(
        score3250: FloatArray,
        w3250: Int,
        h3250: Int,
        x3250: Float,
        y3250: Float
    ): Float {
        if (x3250 < 0f || y3250 < 0f || x3250 > w3250 - 1f || y3250 > h3250 - 1f) {
            return 0f
        }
        val x03250 = x3250.toInt()
        val y03250 = y3250.toInt()
        val x13250 = min(x03250 + 1, w3250 - 1)
        val y13250 = min(y03250 + 1, h3250 - 1)
        val tx3250 = x3250 - x03250
        val ty3250 = y3250 - y03250
        val a3250 = score3250[y03250 * w3250 + x03250] * (1f - tx3250) +
                score3250[y03250 * w3250 + x13250] * tx3250
        val b3250 = score3250[y13250 * w3250 + x03250] * (1f - tx3250) +
                score3250[y13250 * w3250 + x13250] * tx3250
        return a3250 * (1f - ty3250) + b3250 * ty3250
    }

    private fun percentileSorted3250(sorted3250: FloatArray, q3250: Float): Float {
        if (sorted3250.isEmpty()) return 0f
        if (sorted3250.size == 1) return sorted3250[0]
        val position3250 = q3250.coerceIn(0f, 1f) * (sorted3250.size - 1)
        val lo3250 = position3250.toInt()
        val hi3250 = min(lo3250 + 1, sorted3250.lastIndex)
        val t3250 = position3250 - lo3250
        return sorted3250[lo3250] * (1f - t3250) + sorted3250[hi3250] * t3250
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

    private fun buildCannyBinaryFromGrayU83250(
        grayU83250: ByteArray,
        w3250: Int,
        h3250: Int,
        lowThreshold3250: Double,
        highThreshold3250: Double
    ): ByteArray {
        val grayMat3250 = Mat(h3250, w3250, CvType.CV_8UC1)
        val cannyMat3250 = Mat()
        return try {
            grayMat3250.put(0, 0, grayU83250)
            Imgproc.Canny(
                grayMat3250,
                cannyMat3250,
                lowThreshold3250,
                highThreshold3250,
                3,
                true
            )
            matU8ToByteArray3250(cannyMat3250)
        } finally {
            cannyMat3250.release()
            grayMat3250.release()
        }
    }

    private fun orBinary3250(
        baseU83250: ByteArray,
        addU83250: ByteArray
    ): ByteArray {
        require(baseU83250.size == addU83250.size) {
            "EDGE3250: OR size mismatch base=${baseU83250.size} add=${addU83250.size}"
        }
        val outU83250 = baseU83250.copyOf()
        for (i3250 in outU83250.indices) {
            if ((addU83250[i3250].toInt() and 0xFF) != 0) {
                outU83250[i3250] = 0xFF.toByte()
            }
        }
        return outU83250
    }

    private fun countAddedBinary3250(
        beforeU83250: ByteArray,
        afterU83250: ByteArray
    ): Int {
        require(beforeU83250.size == afterU83250.size)
        var added3250 = 0
        for (i3250 in beforeU83250.indices) {
            val beforeOn3250 = (beforeU83250[i3250].toInt() and 0xFF) != 0
            val afterOn3250 = (afterU83250[i3250].toInt() and 0xFF) != 0
            if (!beforeOn3250 && afterOn3250) added3250++
        }
        return added3250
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
