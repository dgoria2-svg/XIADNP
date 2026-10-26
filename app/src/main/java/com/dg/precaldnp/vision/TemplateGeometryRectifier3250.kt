package com.dg.precaldnp.vision

import android.graphics.Bitmap
import android.graphics.PointF
import android.util.Log
import androidx.core.graphics.createBitmap
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Rect
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class TemplateGeometryResult3250(
    val ok: Boolean,
    val rectifiedBitmap: Bitmap?,
    val homography: Mat?,

    val sourceWidthPx3250: Int,
    val sourceHeightPx3250: Int,

    val pxPerMmUsed: Double,
    val pxPerMmMarkersX: Double,
    val pxPerMmMarkersY: Double,
    val pxPerMmCircle: Double,

    /*
     * LEGACY:
     * se mantienen estos campos para no romper consumidores existentes.
     * La plantilla actual NO usa ni detecta barra.
     */
    val pxPerMmBar: Double,

    val markerCentersOriginal: List<PointF>,
    val markerCentersTarget: List<PointF>,
    val markerCentersRectified: List<PointF>,

    val circleCenterRectified: PointF?,
    val circleDiameterPx: Double,

    /*
     * LEGACY:
     * siempre null / NaN en esta versión sin barra.
     */
    val barEndpointsRectified: Pair<PointF, PointF>?,
    val barLengthPx: Double,

    val confidence: Double,
    val templateVersion: String,
    val reason: String
)

/**
 * Plantilla 3250 sin barra.
 *
 * CONTRATO:
 * - 4 markers cuadrados -> autoridad geométrica para homografía/rectificación.
 * - círculo central Ø100 mm -> ÚNICA autoridad métrica oficial (px/mm).
 * - targets laterales Ø14 / Ø20 mm -> presentes en la plantilla física,
 *   pero ignorados por este pipeline.
 */
object TemplateGeometryRectifier3250 {

    private const val TAG = "TemplateRect3250"
    private const val PRECAL_TAG = "Precal/StillBlend"

    const val TEMPLATE_VERSION = "3250_a4_100mm_LATERAL_CIRCLES_NO_BAR"

    const val MARKER_SPAN_MM = 150.0
    const val CIRCLE_DIAMETER_MM = 100.0

    private const val DETECT_MAX_W = 1600
    private const val TOPK_PER_QUAD = 3
    // Full quadrants: framing the complete lower frame must not veto the four marks.
    private const val CORNER_FRAC = 0.50

    private const val MIN_MARKER_QUALITY = 0.45
    private const val MIN_POST_WARP_QUALITY = 0.45
    private const val MIN_CONFIDENCE_OK = 0.55

    private const val SOFT_REL_ERR = 0.05
    private const val ACCEPT_MAX_REL_ERR = 0.10
    private const val WARN_REL_ERR = 0.05
    private const val RECTIFIED_TEMPLATE_SIZE_PX3250 = 2160
    private const val RECTIFIED_MARKER_PAD_FRAC3250 = 0.08

    fun rectify(bmp: Bitmap): TemplateGeometryResult3250 {
        if (!OpenCVLoader.initLocal()) {
            return fail("opencv_init_failed")
        }

        Log.d(
            TAG,
            "PAPER_CONTRACT3250 " +
                    "circleDiameterMm=$CIRCLE_DIAMETER_MM " +
                    "barLengthMm=null " +
                    "markerSpanMm=$MARKER_SPAN_MM " +
                    "scaleAuthority=CIRCLE_100 " +
                    "sourceClass=TemplateGeometryRectifier3250 " +
                    "templateVersion=$TEMPLATE_VERSION"
        )

        val rgbaFull = Mat(bmp.height, bmp.width, CvType.CV_8UC4)
        Utils.bitmapToMat(bmp, rgbaFull)

        val markers = detectMarkers3250(rgbaFull)
        if (markers == null) {
            rgbaFull.release()
            return fail("markers_not_found")
        }

        /*
         * Los cuatro lados sirven para elegir un tamaño de canvas estable.
         * NO representan cuatro escalas métricas independientes.
         */
        val topPx = dist(markers.tl.centerF, markers.tr.centerF)
        val rightPx = dist(markers.tr.centerF, markers.br.centerF)
        val bottomPx = dist(markers.bl.centerF, markers.br.centerF)
        val leftPx = dist(markers.tl.centerF, markers.bl.centerF)

        val targetSpanRawPx3250 =
            robustMedian3250(
                listOf(
                    topPx,
                    rightPx,
                    bottomPx,
                    leftPx
                )
            )

        if (
            !targetSpanRawPx3250.isFinite() ||
            targetSpanRawPx3250 < 64.0
        ) {
            rgbaFull.release()
            return fail("bad_target_span")
        }


        /*
         * Auditoría explícita de los cuatro lados ANTES de rectificar.
         * Sirve para ver cuánto perspectiva había en la captura original.
         */
        val horizontalSpanOriginalPx3250 =
            0.5 * (topPx + bottomPx)

        val verticalSpanOriginalPx3250 =
            0.5 * (leftPx + rightPx)

        val originalSpanRelDiff3250 =
            relErr3250(
                horizontalSpanOriginalPx3250,
                verticalSpanOriginalPx3250
            )

        Log.d(
            TAG,
            "PAPER_MARKER_SPANS_RAW3250 " +
                    "top=${topPx.fmt3250()} " +
                    "bottom=${bottomPx.fmt3250()} " +
                    "left=${leftPx.fmt3250()} " +
                    "right=${rightPx.fmt3250()} " +
                    "horizontalMean=${horizontalSpanOriginalPx3250.fmt3250()} " +
                    "verticalMean=${verticalSpanOriginalPx3250.fmt3250()} " +
                    "relHV=${originalSpanRelDiff3250.fmt3250()} " +
                    "targetSpan=${targetSpanRawPx3250.fmt3250()}"
        )

        val outputSizePx =
            RECTIFIED_TEMPLATE_SIZE_PX3250

        val targetSpanPx =
            outputSizePx.toDouble() /
                    (
                            1.0 +
                                    2.0 *
                                    RECTIFIED_MARKER_PAD_FRAC3250
                            )

        val markerPadPx =
            (
                    outputSizePx.toDouble() -
                            targetSpanPx
                    ) *
                    0.5

        Log.d(
            TAG,
            "RECTIFIED_CANVAS3250 " +
                    "mode=FIXED " +
                    "size=${outputSizePx}x$outputSizePx " +
                    "targetSpanPx=${targetSpanPx.fmt3250()} " +
                    "markerPadPx=${markerPadPx.fmt3250()} " +
                    "targetSpanRawPx=${targetSpanRawPx3250.fmt3250()}"
        )
        val dstCenters =
            listOf(
                Point(markerPadPx, markerPadPx),
                Point(markerPadPx + targetSpanPx, markerPadPx),
                Point(markerPadPx + targetSpanPx, markerPadPx + targetSpanPx),
                Point(markerPadPx, markerPadPx + targetSpanPx)
            )

        val srcPts =
            MatOfPoint2f(
                markers.tl.centerF,
                markers.tr.centerF,
                markers.br.centerF,
                markers.bl.centerF
            )

        val dstPts =
            MatOfPoint2f(
                *dstCenters.toTypedArray()
            )

        val h =
            Imgproc.getPerspectiveTransform(
                srcPts,
                dstPts
            )

        val rectified =
            Mat(
                outputSizePx,
                outputSizePx,
                rgbaFull.type()
            )

        Imgproc.warpPerspective(
            rgbaFull,
            rectified,
            h,
            Size(
                outputSizePx.toDouble(),
                outputSizePx.toDouble()
            ),
            Imgproc.INTER_LINEAR,
            Core.BORDER_CONSTANT,
            Scalar(
                255.0,
                255.0,
                255.0,
                255.0
            )
        )

        val markerCentersOriginal =
            listOf(
                markers.tl.centerF.toPointF(),
                markers.tr.centerF.toPointF(),
                markers.br.centerF.toPointF(),
                markers.bl.centerF.toPointF()
            )

        val markerCentersTarget =
            dstCenters.map {
                it.toPointF()
            }

        val postWarpMarkers =
            detectMarkers3250(
                rectified
            )

        val markerCentersRectified =
            postWarpMarkers?.orderedCenters3250()
                ?: mapPoints3250(
                    h,
                    listOf(
                        markers.tl.centerF,
                        markers.tr.centerF,
                        markers.br.centerF,
                        markers.bl.centerF
                    )
                )

        val postWarpCenterErr =
            maxTargetCenterErr3250(
                markerCentersRectified,
                markerCentersTarget,
                targetSpanPx
            )

        val postWarpQuality =
            postWarpMarkers?.quality
                ?: (
                        1.0 /
                                (
                                        1.0 +
                                                8.0 *
                                                postWarpCenterErr
                                        )
                        )

        /*
         * Estas dos variables se conservan por compatibilidad.
         *
         * Son iguales POR CONSTRUCCIÓN porque el destino de la homografía
         * es un cuadrado targetSpanPx x targetSpanPx.
         *
         * NO deben interpretarse como dos mediciones físicas independientes.
         */
        val pxPerMmMarkersX =
            targetSpanPx /
                    MARKER_SPAN_MM

        val pxPerMmMarkersY =
            targetSpanPx /
                    MARKER_SPAN_MM

        val pxPerMmMarkers =
            targetSpanPx /
                    MARKER_SPAN_MM

        /*
         * CÍRCULO CENTRAL Ø100:
         * única referencia métrica oficial.
         *
         * Otsu localiza el cuerpo del trazo.
         * Sobel firmado + subpixel localiza ambos flancos.
         * El radio corresponde al centro físico del trazo.
         */
        val circle =
            detectCircleRectified3250(
                rectified,
                pxPerMmMarkers
            )

        val pxPerMmCircle =
            if (circle != null) {
                circle.diameterPx /
                        CIRCLE_DIAMETER_MM
            } else {
                Double.NaN
            }

        val circleErr =
            relErr3250(
                pxPerMmCircle,
                pxPerMmMarkers
            )

        val circleCoherent =
            circle != null &&
                    pxPerMmCircle.isFinite() &&
                    circleErr <= SOFT_REL_ERR

        val circleAcceptable =
            circle != null &&
                    pxPerMmCircle.isFinite() &&
                    circleErr <= ACCEPT_MAX_REL_ERR

        /*
         * ÚNICA AUTORIDAD DE ESCALA:
         *
         * no average()
         * no barra
         * no fallback de otra referencia
         */
        val pxPerMmUsed =
            if (circleAcceptable) {
                pxPerMmCircle
            } else {
                Double.NaN
            }

        val maxRelErr =
            if (circleErr.isFinite()) {
                circleErr
            } else {
                Double.POSITIVE_INFINITY
            }


        val coreRefsFound =
            circle != null

        val markerQualityOk =
            markers.quality >=
                    MIN_MARKER_QUALITY

        val postWarpOk =
            postWarpQuality >=
                    MIN_POST_WARP_QUALITY &&
                    postWarpCenterErr <=
                    ACCEPT_MAX_REL_ERR

        /*
         * Ya NO se usa relXY como gate real:
         * sería un gate tautológico porque ambas escalas markers
         * se construyen con targetSpanPx.
         */
        val ok =
            coreRefsFound &&
                    pxPerMmUsed.isFinite() &&
                    pxPerMmUsed > 0.0 &&
                    markerQualityOk &&
                    postWarpOk

        val scaleConsistency =
            when {
                !coreRefsFound ||
                        !pxPerMmUsed.isFinite() ->
                    0.0

                maxRelErr <= 0.02 ->
                    1.0

                maxRelErr <= SOFT_REL_ERR ->
                    0.82

                maxRelErr <= ACCEPT_MAX_REL_ERR ->
                    0.55

                else ->
                    0.0
            }

        /*
         * El 10 % final ahora corresponde sólo al círculo,
         * porque ya no existe una segunda referencia oficial (barra).
         */
        val confidence =
            (
                    0.34 *
                            markers.quality
                                .coerceIn(
                                    0.0,
                                    1.0
                                ) +
                            0.26 *
                            postWarpQuality
                                .coerceIn(
                                    0.0,
                                    1.0
                                ) +
                            0.30 *
                            scaleConsistency +
                            0.10 *
                            if (circleCoherent) {
                                1.0
                            } else {
                                0.0
                            }
                    ).coerceIn(
                    0.0,
                    1.0
                )

        val okWithConfidence =
            ok &&
                    confidence >=
                    MIN_CONFIDENCE_OK

        val reason =
            buildString {

                append(
                    if (okWithConfidence) {
                        "ok"
                    } else {
                        "geometry_incoherent"
                    }
                )

                append(";refs=")

                append(
                    if (coreRefsFound) {
                        "markers_circle100"
                    } else {
                        "missing_circle100"
                    }
                )

                append(
                    ";scaleAuthority=CIRCLE_100"
                )


                append(
                    ";maxRelErr=%.4f"
                        .format(
                            maxRelErr
                        )
                )

                append(
                    ";circleErr=%.4f"
                        .format(
                            circleErr
                        )
                )


                append(
                    ";rawMarkerRelHV=%.4f"
                        .format(
                            originalSpanRelDiff3250
                        )
                )

                append(
                    ";targetSpanPx=%.2f"
                        .format(
                            targetSpanPx
                        )
                )

                append(
                    ";markerQ=%.4f"
                        .format(
                            markers.quality
                        )
                )

                append(
                    ";postQ=%.4f"
                        .format(
                            postWarpQuality
                        )
                )

                append(
                    ";postCenterErr=%.4f"
                        .format(
                            postWarpCenterErr
                        )
                )

                if (
                    maxRelErr >
                    WARN_REL_ERR
                ) {
                    append(
                        ";warning=reference_spread"
                    )
                }

                if (!markerQualityOk) {
                    append(
                        ";reject=marker_quality"
                    )
                }

                if (!postWarpOk) {
                    append(
                        ";reject=post_warp"
                    )
                }

                if (!circleAcceptable) {
                    append(
                        ";reject=circle100_conflict"
                    )
                }

                if (
                    confidence <
                    MIN_CONFIDENCE_OK
                ) {
                    append(
                        ";reject=low_confidence"
                    )
                }
            }

        Log.d(
            TAG,
            "PAPER_DETECT3250 " +
                    "circleFound=${circle != null} " +
                    "circleCenterPx=" +
                    (
                            circle?.center?.let {
                                "(%.1f,%.1f)"
                                    .format(
                                        it.x,
                                        it.y
                                    )
                            } ?: "null"
                            ) +
                    " circleRadiusPx=" +
                    "${circle?.radiusPx?.fmt3250() ?: "NaN"} " +
                    "circleDiameterPx=" +
                    "${circle?.diameterPx?.fmt3250() ?: "NaN"} " +
                    "circleCoverage=" +
                    "${circle?.coverage?.fmt3250() ?: "NaN"} " +
                    "confidence=${confidence.fmt3250()} " +
                    "markersFound=true " +
                    "markersPostFound=${postWarpMarkers != null} " +
                    "targetSpanPx=${targetSpanPx.fmt3250()} " +
                    "postCenterErr=${postWarpCenterErr.fmt3250()}"
        )

        /*
         * ESCALA OFICIAL.
         */
        Log.d(
            TAG,
            "PAPER_SCALE3250 " +
                    "pxPerMmCircle=${pxPerMmCircle.fmt3250()} " +
                    "pxPerMmBar=NaN " +
                    "pxPerMmUsed=${pxPerMmUsed.fmt3250()} " +
                    "sourceUsed=CIRCLE_100_ONLY " +
                    "confidence=${confidence.fmt3250()} " +
                    "reason=$reason"
        )

        Log.d(
            TAG,
            "PAPER_POSE3250 " +
                    "angleDeg=${markers.thetaDeg.fmt3250()} " +
                    "markerScale=${pxPerMmMarkers.fmt3250()} " +
                    "rawHorizontalSpanPx=${horizontalSpanOriginalPx3250.fmt3250()} " +
                    "rawVerticalSpanPx=${verticalSpanOriginalPx3250.fmt3250()} " +
                    "rawRelHV=${originalSpanRelDiff3250.fmt3250()} " +
                    "homographyUsed=true " +
                    "rectified=true " +
                    "quadQuality=${markers.quality.fmt3250()} " +
                    "postWarpQuality=${postWarpQuality.fmt3250()} " +
                    "accepted=$okWithConfidence"
        )

        /*
         * A partir de acá la escala oficial X/Y es pxPerMmUsed.
         * Los markers quedan como autoridad de homografía, no de escala final.
         */
        Log.d(
            TAG,
            "PAPER_SCALE_USE3250 " +
                    "usedMode=CIRCLE_100_ONLY " +
                    "pxPerMmUsed=${pxPerMmUsed.fmt3250()} " +
                    "pxPerMmX=${pxPerMmUsed.fmt3250()} " +
                    "pxPerMmY=${pxPerMmUsed.fmt3250()} " +
                    "reason=$reason"
        )

        val rectifiedBitmap =
            createBitmap(
                outputSizePx,
                outputSizePx
            )

        Utils.matToBitmap(
            rectified,
            rectifiedBitmap
        )

        srcPts.release()
        dstPts.release()
        rectified.release()
        rgbaFull.release()

        return TemplateGeometryResult3250(
            ok = okWithConfidence,
            rectifiedBitmap = rectifiedBitmap,
            homography = h,

            sourceWidthPx3250 = bmp.width,
            sourceHeightPx3250 = bmp.height,

            pxPerMmUsed = pxPerMmUsed,
            pxPerMmMarkersX = pxPerMmMarkersX,
            pxPerMmMarkersY = pxPerMmMarkersY,
            pxPerMmCircle = pxPerMmCircle,

            /*
             * LEGACY:
             * barra eliminada.
             */
            pxPerMmBar = Double.NaN,

            markerCentersOriginal = markerCentersOriginal,
            markerCentersTarget = markerCentersTarget,
            markerCentersRectified = markerCentersRectified,

            circleCenterRectified = circle?.center,
            circleDiameterPx =
                circle?.diameterPx
                    ?: Double.NaN,

            /*
             * LEGACY:
             * barra eliminada.
             */
            barEndpointsRectified = null,
            barLengthPx = Double.NaN,

            confidence = confidence,
            templateVersion = TEMPLATE_VERSION,
            reason = reason
        )
    }

    private data class MarkerCand3250(
        val centerF: Point,
        val centerS: Point,
        val areaS: Double,
        val maxCos: Double,
        val darkScore: Double,
        val nestedScore: Double,
        val score: Double
    )

    private data class MarkerPick3250(
        val tl: MarkerCand3250,
        val tr: MarkerCand3250,
        val br: MarkerCand3250,
        val bl: MarkerCand3250,
        val quality: Double,
        val thetaDeg: Double
    ) {
        fun orderedCenters3250(): List<PointF> =
            listOf(
                PointF(
                    tl.centerF.x.toFloat(),
                    tl.centerF.y.toFloat()
                ),
                PointF(
                    tr.centerF.x.toFloat(),
                    tr.centerF.y.toFloat()
                ),
                PointF(
                    br.centerF.x.toFloat(),
                    br.centerF.y.toFloat()
                ),
                PointF(
                    bl.centerF.x.toFloat(),
                    bl.centerF.y.toFloat()
                )
            )
    }
    private fun quadDiagonalIntersection3250(
        pts3250: Array<Point>
    ): Point? {

        if (pts3250.size != 4) {
            return null
        }

        /*
         * Cuadrilátero:
         *
         * p0 -------- p1
         *  \          /
         *   \   X    /
         *    \      /
         * p3 -------- p2
         *
         * X = intersección de:
         * p0 -> p2
         * p1 -> p3
         *
         * Esta intersección sí es proyectivamente consistente.
         */

        val p03250 =
            pts3250[0]

        val p13250 =
            pts3250[1]

        val p23250 =
            pts3250[2]

        val p33250 =
            pts3250[3]

        val rx3250 =
            p23250.x -
                    p03250.x

        val ry3250 =
            p23250.y -
                    p03250.y

        val sx3250 =
            p33250.x -
                    p13250.x

        val sy3250 =
            p33250.y -
                    p13250.y

        val den3250 =
            rx3250 * sy3250 -
                    ry3250 * sx3250

        if (
            !den3250.isFinite() ||
            abs(den3250) < 1e-9
        ) {
            return null
        }

        val qpx3250 =
            p13250.x -
                    p03250.x

        val qpy3250 =
            p13250.y -
                    p03250.y

        val t3250 =
            (
                    qpx3250 * sy3250 -
                            qpy3250 * sx3250
                    ) /
                    den3250

        if (!t3250.isFinite()) {
            return null
        }

        return Point(
            p03250.x +
                    t3250 * rx3250,

            p03250.y +
                    t3250 * ry3250
        )
    }
    private fun detectMarkers3250(
        rgbaFull: Mat
    ): MarkerPick3250? {

        val wFull =
            rgbaFull.cols()

        val hFull =
            rgbaFull.rows()

        val scale =
            if (
                wFull >
                DETECT_MAX_W
            ) {
                DETECT_MAX_W.toDouble() /
                        wFull
            } else {
                1.0
            }

        val wS =
            (wFull * scale)
                .roundToInt()
                .coerceAtLeast(64)

        val hS =
            (hFull * scale)
                .roundToInt()
                .coerceAtLeast(64)

        val actualScaleX =
            wS.toDouble() /
                    wFull.toDouble()

        val actualScaleY =
            hS.toDouble() /
                    hFull.toDouble()

        Log.i(
            PRECAL_TAG,
            "PRECAL_RESIZE_SCALE_AUDIT3250 " +
                    "idealScale=${scale.fmt3250()} " +
                    "actualScaleX=${actualScaleX.fmt3250()} " +
                    "actualScaleY=${actualScaleY.fmt3250()} " +
                    "errX=${(actualScaleX - scale).fmt3250()} " +
                    "errY=${(actualScaleY - scale).fmt3250()}"
        )

        val rgbaS =
            Mat()

        if (scale != 1.0) {
            Imgproc.resize(
                rgbaFull,
                rgbaS,
                Size(
                    wS.toDouble(),
                    hS.toDouble()
                ),
                0.0,
                0.0,
                Imgproc.INTER_AREA
            )
        } else {
            rgbaFull.copyTo(
                rgbaS
            )
        }

        val gray =
            Mat()

        Imgproc.cvtColor(
            rgbaS,
            gray,
            Imgproc.COLOR_RGBA2GRAY
        )

        Imgproc.GaussianBlur(
            gray,
            gray,
            Size(
                5.0,
                5.0
            ),
            0.0
        )

        // ---------------------------------------------------------
        // MARKERS DESDE EDGEMAP
        //
        // Otsu queda completamente fuera del camino de detección
        // de los cuatro markers. La fuente binaria es exactamente
        // el EdgeMap oficial, sin veto anatómico y sin CLAHE.
        //
        // El gris se conserva solamente para darkFillScore3250().
        // ---------------------------------------------------------
        val markerBitmap3250 =
            createBitmap(
                wS,
                hS
            )

        Utils.matToBitmap(
            rgbaS,
            markerBitmap3250
        )

        val markerEdgePack3250 =
            EdgeMapBuilder3250.buildRoiEdgePackFromBitmap3250(
                ctx3250 = null,
                stillBmp = markerBitmap3250,
                roiRectGlobal3250 =
                    android.graphics.Rect(
                        0,
                        0,
                        wS,
                        hS
                    ),
                debugTag3250 = "PAPER_MARKERS",
                vetoMaskRoiU83250 = null,
                softVetoMaskRoiU83250 = null
            )

        markerBitmap3250.recycle()

        val markerEdgeBinary3250 =
            Mat(
                hS,
                wS,
                CvType.CV_8UC1
            )

        markerEdgeBinary3250.put(
            0,
            0,
            markerEdgePack3250.edgePostU83250
        )

        Log.d(
            TAG,
            "PAPER_MARKER_SOURCE3250 " +
                    "source=EDGEMAP " +
                    "w=$wS h=$hS " +
                    "edgeNZ=${markerEdgePack3250.nonZeroPost3250}"
        )

        val contours =
            ArrayList<MatOfPoint>()

        val hierarchy =
            Mat()

        Imgproc.findContours(
            markerEdgeBinary3250,
            contours,
            hierarchy,
            Imgproc.RETR_EXTERNAL,
            Imgproc.CHAIN_APPROX_SIMPLE
        )

        val imgArea =
            wS.toDouble() *
                    hS.toDouble()

        val minArea =
            max(
                300.0,
                imgArea *
                        0.00004
            )

        val maxArea =
            min(
                imgArea *
                        0.08,
                imgArea
            )

        val cornerW =
            (CORNER_FRAC * wS)
                .roundToInt()

        val cornerH =
            (CORNER_FRAC * hS)
                .roundToInt()

        fun inCorner(
            p: Point
        ): Boolean {

            val tl =
                p.x < cornerW &&
                        p.y < cornerH

            val tr =
                p.x >=
                        wS -
                        cornerW &&
                        p.y <
                        cornerH

            val bl =
                p.x <
                        cornerW &&
                        p.y >=
                        hS -
                        cornerH

            val br =
                p.x >=
                        wS -
                        cornerW &&
                        p.y >=
                        hS -
                        cornerH

            return tl ||
                    tr ||
                    bl ||
                    br
        }

        val cands =
            ArrayList<MarkerCand3250>()

        for (cnt in contours) {

            val area =
                Imgproc.contourArea(
                    cnt
                )

            if (
                area <
                minArea ||
                area >
                maxArea
            ) {
                continue
            }

            val cnt2f =
                MatOfPoint2f(
                    *cnt.toArray()
                )

            val peri =
                Imgproc.arcLength(
                    cnt2f,
                    true
                )

            if (peri <= 1.0) {
                cnt2f.release()
                continue
            }

            val approx2f =
                MatOfPoint2f()

            Imgproc.approxPolyDP(
                cnt2f,
                approx2f,
                0.02 * peri,
                true
            )

            val pts =
                approx2f.toArray()

            if (pts.size != 4) {
                cnt2f.release()
                approx2f.release()
                continue
            }

            val approx =
                MatOfPoint(
                    *pts
                )

            if (
                !Imgproc.isContourConvex(
                    approx
                )
            ) {
                cnt2f.release()
                approx2f.release()
                approx.release()
                continue
            }

            val rect =
                Imgproc.boundingRect(
                    approx
                )

            val ar =
                rect.width.toDouble() /
                        rect.height
                            .toDouble()
                            .coerceAtLeast(1.0)

            val maxCos =
                maxAngleCos3250(
                    pts
                )

            if (
                ar !in
                0.70..1.30 ||
                maxCos >
                0.38
            ) {
                cnt2f.release()
                approx2f.release()
                approx.release()
                continue
            }

            val centerS =
                quadDiagonalIntersection3250(
                    pts
                )

            if (centerS == null) {
                cnt2f.release()
                approx2f.release()
                approx.release()
                continue
            }
            if (
                !inCorner(
                    centerS
                )
            ) {
                cnt2f.release()
                approx2f.release()
                approx.release()
                continue
            }

            val darkScore =
                darkFillScore3250(
                    gray,
                    rect
                )

            val nestedScore =
                nestedMarkerScore3250(
                    markerEdgeBinary3250,
                    rect
                )

            if (
                darkScore <
                0.20 &&
                nestedScore <
                0.20
            ) {
                cnt2f.release()
                approx2f.release()
                approx.release()
                continue
            }

            val centerF =
                if (scale != 1.0) {
                    Point(
                        centerS.x /
                                actualScaleX,
                        centerS.y /
                                actualScaleY
                    )
                } else {
                    Point(
                        centerS.x,
                        centerS.y
                    )
                }

            val cornerBoost =
                (
                        hypot(
                            centerS.x -
                                    wS *
                                    0.5,
                            centerS.y -
                                    hS *
                                    0.5
                        ) /
                                hypot(
                                    wS *
                                            0.5,
                                    hS *
                                            0.5
                                )
                        ).coerceIn(
                        0.0,
                        1.0
                    )

            val score =
                area *
                        (
                                1.0 -
                                        maxCos
                                ).coerceAtLeast(
                                0.0
                            ) *
                        (
                                0.45 +
                                        0.55 *
                                        max(
                                            darkScore,
                                            nestedScore
                                        )
                                ) *
                        (
                                0.70 +
                                        0.30 *
                                        cornerBoost
                                )

            cands.add(
                MarkerCand3250(
                    centerF = centerF,
                    centerS = centerS,
                    areaS = area,
                    maxCos = maxCos,
                    darkScore = darkScore,
                    nestedScore = nestedScore,
                    score = score
                )
            )

            cnt2f.release()
            approx2f.release()
            approx.release()
        }

        contours.forEach {
            it.release()
        }

        hierarchy.release()
        markerEdgeBinary3250.release()
        gray.release()
        rgbaS.release()

        if (cands.size < 4) {
            return null
        }

        val tlList =
            cands
                .filter {
                    it.centerS.x <
                            cornerW &&
                            it.centerS.y <
                            cornerH
                }
                .sortedByDescending {
                    it.score
                }
                .take(
                    TOPK_PER_QUAD
                )

        val trList =
            cands
                .filter {
                    it.centerS.x >=
                            wS -
                            cornerW &&
                            it.centerS.y <
                            cornerH
                }
                .sortedByDescending {
                    it.score
                }
                .take(
                    TOPK_PER_QUAD
                )

        val blList =
            cands
                .filter {
                    it.centerS.x <
                            cornerW &&
                            it.centerS.y >=
                            hS -
                            cornerH
                }
                .sortedByDescending {
                    it.score
                }
                .take(
                    TOPK_PER_QUAD
                )

        val brList =
            cands
                .filter {
                    it.centerS.x >=
                            wS -
                            cornerW &&
                            it.centerS.y >=
                            hS -
                            cornerH
                }
                .sortedByDescending {
                    it.score
                }
                .take(
                    TOPK_PER_QUAD
                )

        if (
            tlList.isEmpty() ||
            trList.isEmpty() ||
            blList.isEmpty() ||
            brList.isEmpty()
        ) {
            return null
        }

        var best: MarkerPick3250? =
            null

        var bestScore =
            Double.NEGATIVE_INFINITY

        val centerFull =
            Point(
                wFull *
                        0.5,
                hFull *
                        0.5
            )

        for (tl in tlList) {
            for (tr in trList) {
                for (br in brList) {
                    for (bl in blList) {

                        val wTop =
                            dist(
                                tl.centerF,
                                tr.centerF
                            )

                        val wBot =
                            dist(
                                bl.centerF,
                                br.centerF
                            )

                        val hLeft =
                            dist(
                                tl.centerF,
                                bl.centerF
                            )

                        val hRight =
                            dist(
                                tr.centerF,
                                br.centerF
                            )

                        val d1 =
                            dist(
                                tl.centerF,
                                br.centerF
                            )

                        val d2 =
                            dist(
                                tr.centerF,
                                bl.centerF
                            )

                        if (
                            wTop <
                            10.0 ||
                            wBot <
                            10.0 ||
                            hLeft <
                            10.0 ||
                            hRight <
                            10.0
                        ) {
                            continue
                        }

                        val geomPenalty =
                            abs(
                                wTop /
                                        wBot -
                                        1.0
                            ) +
                                    abs(
                                        hLeft /
                                                hRight -
                                                1.0
                                    ) +
                                    abs(
                                        d1 /
                                                d2 -
                                                1.0
                                    )

                        val quadCx =
                            (
                                    tl.centerF.x +
                                            tr.centerF.x +
                                            br.centerF.x +
                                            bl.centerF.x
                                    ) *
                                    0.25

                        val quadCy =
                            (
                                    tl.centerF.y +
                                            tr.centerF.y +
                                            br.centerF.y +
                                            bl.centerF.y
                                    ) *
                                    0.25

                        val centerPenalty =
                            hypot(
                                quadCx -
                                        centerFull.x,
                                quadCy -
                                        centerFull.y
                            ) /
                                    hypot(
                                        centerFull.x,
                                        centerFull.y
                                    ).coerceAtLeast(
                                        1.0
                                    )

                        val areaVals =
                            listOf(
                                tl.areaS,
                                tr.areaS,
                                br.areaS,
                                bl.areaS
                            )

                        val areaMed =
                            robustMedian3250(
                                areaVals
                            )

                        val areaSpread =
                            areaVals.maxOf {
                                relErr3250(
                                    it,
                                    areaMed
                                )
                            }

                        val quality =
                            (
                                    0.55 /
                                            (
                                                    1.0 +
                                                            geomPenalty
                                                    ) +
                                            0.25 /
                                            (
                                                    1.0 +
                                                            centerPenalty
                                                    ) +
                                            0.20 /
                                            (
                                                    1.0 +
                                                            areaSpread
                                                    )
                                    ).coerceIn(
                                    0.0,
                                    1.0
                                )

                        val score =
                            (
                                    tl.score +
                                            tr.score +
                                            br.score +
                                            bl.score
                                    ) *
                                    quality

                        if (
                            score >
                            bestScore
                        ) {
                            bestScore =
                                score

                            best =
                                MarkerPick3250(
                                    tl = tl,
                                    tr = tr,
                                    br = br,
                                    bl = bl,
                                    quality = quality,
                                    thetaDeg =
                                        Math.toDegrees(
                                            atan2(
                                                tr.centerF.y -
                                                        tl.centerF.y,
                                                tr.centerF.x -
                                                        tl.centerF.x
                                            )
                                        )
                                )
                        }
                    }
                }
            }
        }

        return best
    }


    // Calibracion equivalente a Jugoprex: Hough + Canny + radial mediana.
    private fun detectCircleRectified3250(
        rgbaRect: Mat,
        pxPerMmMarkers: Double
    ): CircleRect3250? {

        val gray =
            Mat()

        Imgproc.cvtColor(
            rgbaRect,
            gray,
            Imgproc.COLOR_RGBA2GRAY
        )

        Imgproc.GaussianBlur(
            gray,
            gray,
            Size(
                5.0,
                5.0
            ),
            0.0
        )

        val circles =
            Mat()

        val minDim =
            min(
                gray.cols(),
                gray.rows()
            )

        Imgproc.HoughCircles(
            gray,
            circles,
            Imgproc.HOUGH_GRADIENT,
            1.4,
            minDim *
                    0.35,
            120.0,
            28.0,
            (
                    minDim *
                            0.25
                    ).roundToInt(),
            (
                    minDim *
                            0.45
                    ).roundToInt()
        )

        if (
            circles.empty()
        ) {
            gray.release()
            circles.release()
            return null
        }

        val edges =
            Mat()

        Imgproc.Canny(
            gray,
            edges,
            50.0,
            150.0
        )

        val edgeU8 =
            matToU83250(
                edges
            )

        val expectedCx =
            rgbaRect.cols() *
                    0.5

        val expectedCy =
            rgbaRect.rows() *
                    0.5

        val expectedR =
            0.5 *
                    CIRCLE_DIAMETER_MM *
                    pxPerMmMarkers

        var best: CircleRect3250? =
            null

        var bestScore =
            Double.NEGATIVE_INFINITY

        for (
        i in
        0 until
                circles.cols()
        ) {

            val c =
                circles.get(
                    0,
                    i
                )
                    ?: continue

            if (
                c.size <
                3
            ) {
                continue
            }

            val cx =
                c[0]

            val cy =
                c[1]

            val r0 =
                c[2]

            val sweep =
                radialSweep3250(
                    edgeU8,
                    edges.cols(),
                    edges.rows(),
                    cx,
                    cy,
                    r0
                )

            if (
                !sweep.radius.isFinite() ||
                sweep.coverage <
                0.65
            ) {
                continue
            }

            val centerErr =
                hypot(
                    cx -
                            expectedCx,
                    cy -
                            expectedCy
                ) /
                        minDim
                            .coerceAtLeast(
                                1
                            )
                            .toDouble()

            val radiusErr =
                relErr3250(
                    sweep.radius,
                    expectedR
                )

            val score =
                3.0 *
                        sweep.coverage -
                        2.0 *
                        sweep.madRel -
                        1.2 *
                        centerErr -
                        radiusErr

            if (
                score >
                bestScore
            ) {
                bestScore =
                    score

                best =
                    CircleRect3250(
                        center =
                            PointF(
                                cx.toFloat(),
                                cy.toFloat()
                            ),
                        radiusPx =
                            sweep.radius,
                        diameterPx =
                            2.0 *
                                    sweep.radius,
                        coverage =
                            sweep.coverage,
                        madRel =
                            sweep.madRel
                    )
            }
        }

        edges.release()
        gray.release()
        circles.release()

        return best
    }

    private data class Sweep3250(
        val radius: Double,
        val coverage: Double,
        val madRel: Double
    )

    private fun radialSweep3250(
        edges: ByteArray,
        w: Int,
        h: Int,
        cx: Double,
        cy: Double,
        r0: Double
    ): Sweep3250 {

        val radii =
            ArrayList<Double>(
                180
            )

        val band =
            (
                    r0 *
                            0.12
                    )
                .coerceIn(
                    20.0,
                    160.0
                )
                .roundToInt()

        fun at(
            x: Int,
            y: Int
        ): Boolean =
            x in
                    0 until
                    w &&
                    y in
                    0 until
                    h &&
                    (
                            (
                                    edges[
                                        y *
                                                w +
                                                x
                                    ].toInt() and
                                            0xFF
                                    ) !=
                                    0
                            )

        var total =
            0

        var hits =
            0

        for (
        a in
        0 until
                360 step
                2
        ) {

            total++

            val th =
                Math.toRadians(
                    a.toDouble()
                )

            val dx =
                cos(
                    th
                )

            val dy =
                sin(
                    th
                )

            var bestR =
                Double.NaN

            var bestD =
                Int.MAX_VALUE

            for (
            d in
            -band..
                    band
            ) {

                val rr =
                    r0 +
                            d

                if (
                    rr <=
                    1.0
                ) {
                    continue
                }

                val x =
                    (
                            cx +
                                    rr *
                                    dx
                            )
                        .roundToInt()

                val y =
                    (
                            cy +
                                    rr *
                                    dy
                            )
                        .roundToInt()

                if (
                    at(
                        x,
                        y
                    ) &&
                    abs(d) <
                    bestD
                ) {
                    bestD =
                        abs(
                            d
                        )

                    bestR =
                        rr
                }
            }

            if (
                bestR.isFinite()
            ) {
                hits++

                radii.add(
                    bestR
                )
            }
        }

        if (
            radii.isEmpty()
        ) {
            return Sweep3250(
                Double.NaN,
                0.0,
                Double.POSITIVE_INFINITY
            )
        }

        radii.sort()

        val med =
            radii[
                radii.size /
                        2
            ]

        val dev =
            radii
                .map {
                    abs(
                        it -
                                med
                    )
                }
                .sorted()

        val mad =
            dev[
                dev.size /
                        2
            ]

        return Sweep3250(
            radius =
                med,
            coverage =
                hits
                    .toDouble() /
                        total
                            .toDouble()
                            .coerceAtLeast(
                                1.0
                            ),
            madRel =
                mad /
                        med.coerceAtLeast(
                            1e-6
                        )
        )
    }

    private fun matToU83250(
        m: Mat
    ): ByteArray {

        val n =
            (
                    m.total() *
                            m.channels()
                    ).toInt()

        val out =
            ByteArray(
                n
            )

        if (
            m.isContinuous
        ) {
            m.get(
                0,
                0,
                out
            )
        } else {

            val tmp =
                m.clone()

            tmp.get(
                0,
                0,
                out
            )

            tmp.release()
        }

        return out
    }

    private fun detectCircleRectifiedOtsuSobel3250(
        rgbaRect3250: Mat,
        pxPerMmMarkers3250: Double
    ): CircleRect3250? {

        if (
            rgbaRect3250.empty() ||
            !pxPerMmMarkers3250.isFinite() ||
            pxPerMmMarkers3250 <= 0.0
        ) {
            return null
        }

        // ---------------------------------------------------------
        // GEOMETRÍA CONOCIDA
        //
        // Después de rectificar:
        // - el círculo Ø100 está en el centro del canvas
        // - el radio esperado es aproximadamente 50 mm
        //
        // NO necesitamos Hough para buscar el círculo.
        // ---------------------------------------------------------

        val cx3250 =
            rgbaRect3250.cols() * 0.5

        val cy3250 =
            rgbaRect3250.rows() * 0.5

        val expectedRadiusPx3250 =
            50.0 * pxPerMmMarkers3250

        /*
         * Ventana suficientemente amplia para encontrar el trazo,
         * pero pequeña para no meter otros objetos de la plantilla.
         */
        val searchHalfWidthPx3250 =
            3.0 * pxPerMmMarkers3250

        val minRadiusPx3250 =
            expectedRadiusPx3250 -
                    searchHalfWidthPx3250

        val maxRadiusPx3250 =
            expectedRadiusPx3250 +
                    searchHalfWidthPx3250

        // ---------------------------------------------------------
        // GRAY FULL RESOLUTION
        // ---------------------------------------------------------

        val gray3250 =
            Mat()

        val normalized3250 =
            Mat()

        val smooth3250 =
            Mat()

        val gx3250 =
            Mat()

        val gy3250 =
            Mat()

        try {

            Imgproc.cvtColor(
                rgbaRect3250,
                gray3250,
                Imgproc.COLOR_RGBA2GRAY
            )

            /*
             * NORMALIZACIÓN ROBUSTA P2-P99.
             *
             * Los percentiles se calculan SÓLO con los píxeles de la
             * corona donde esperamos el trazo Ø100.
             *
             * La transformación lineal se aplica al gray completo para
             * no crear bordes artificiales en minRadius/maxRadius.
             */
            val percentiles3250 =
                circleAnnulusPercentiles3250(
                    gray3250 = gray3250,
                    centerX3250 = cx3250,
                    centerY3250 = cy3250,
                    innerRadiusPx3250 = minRadiusPx3250,
                    outerRadiusPx3250 = maxRadiusPx3250,
                    lowPercentile3250 = 0.02,
                    highPercentile3250 = 0.99
                )

            if (percentiles3250 != null) {

                val p23250 =
                    percentiles3250.first

                val p993250 =
                    percentiles3250.second

                val span3250 =
                    p993250 -
                            p23250

                if (span3250 >= 16) {

                    val alpha3250 =
                        255.0 /
                                span3250.toDouble()

                    val beta3250 =
                        -p23250.toDouble() *
                                alpha3250

                    gray3250.convertTo(
                        normalized3250,
                        CvType.CV_8U,
                        alpha3250,
                        beta3250
                    )

                    Log.d(
                        TAG,
                        "CIRCLE_P2P99_3250 " +
                                "p2=$p23250 " +
                                "p99=$p993250 " +
                                "span=$span3250 " +
                                "gain=${alpha3250.fmt3250()}"
                    )

                } else {

                    gray3250.copyTo(
                        normalized3250
                    )

                    Log.w(
                        TAG,
                        "CIRCLE_P2P99_3250 " +
                                "fallback=true " +
                                "reason=low_span " +
                                "p2=$p23250 " +
                                "p99=$p993250"
                    )
                }

            } else {

                gray3250.copyTo(
                    normalized3250
                )

                Log.w(
                    TAG,
                    "CIRCLE_P2P99_3250 " +
                            "fallback=true " +
                            "reason=no_percentiles"
                )
            }

            /*
             * Blur mínimo DESPUÉS de normalizar.
             * Acá NO hacemos low-definition.
             */
            Imgproc.GaussianBlur(
                normalized3250,
                smooth3250,
                Size(
                    3.0,
                    3.0
                ),
                0.0
            )

            // -----------------------------------------------------
            // OTSU SÓLO EN LA CORONA DONDE DEBE ESTAR Ø100
            // -----------------------------------------------------

            val otsuThreshold3250 =
                otsuThresholdAnnulus3250(
                    gray3250 =
                        smooth3250,

                    centerX3250 =
                        cx3250,

                    centerY3250 =
                        cy3250,

                    innerRadiusPx3250 =
                        minRadiusPx3250,

                    outerRadiusPx3250 =
                        maxRadiusPx3250
                )
                    ?: return null

            // -----------------------------------------------------
            // SOBEL FULL RESOLUTION
            // -----------------------------------------------------

            Imgproc.Sobel(
                smooth3250,
                gx3250,
                CvType.CV_32F,
                1,
                0,
                3
            )

            Imgproc.Sobel(
                smooth3250,
                gy3250,
                CvType.CV_32F,
                0,
                1,
                3
            )

            // -----------------------------------------------------
            // 720 RAYOS = 0.5°
            // -----------------------------------------------------

            val rayCount3250 =
                720

            val centerRadii3250 =
                ArrayList<Double>(
                    rayCount3250
                )

            val strokeWidthsMm3250 =
                ArrayList<Double>(
                    rayCount3250
                )

            for (
            ray3250 in
            0 until rayCount3250
            ) {

                val angle3250 =
                    2.0 *
                            Math.PI *
                            ray3250.toDouble() /
                            rayCount3250.toDouble()

                val ux3250 =
                    cos(
                        angle3250
                    )

                val uy3250 =
                    sin(
                        angle3250
                    )

                // ---------------------------------------------
                // OTSU:
                // encontrar el cuerpo oscuro del trazo.
                // ---------------------------------------------

                val binaryPair3250 =
                    findCircleDarkStrokeOnRay3250(
                        gray3250 =
                            smooth3250,

                        centerX3250 =
                            cx3250,

                        centerY3250 =
                            cy3250,

                        ux3250 =
                            ux3250,

                        uy3250 =
                            uy3250,

                        expectedRadiusPx3250 =
                            expectedRadiusPx3250,

                        searchHalfWidthPx3250 =
                            searchHalfWidthPx3250,

                        otsuThreshold3250 =
                            otsuThreshold3250,

                        pxPerMm3250 =
                            pxPerMmMarkers3250
                    )
                        ?: continue

                val outerSeedRadius3250 =
                    binaryPair3250.first

                val innerSeedRadius3250 =
                    binaryPair3250.second

                // ---------------------------------------------
                // SOBEL EXTERIOR
                //
                // radialmente:
                //
                // interior -> exterior
                //
                // tinta oscura -> papel claro
                //
                // gradiente positivo.
                // ---------------------------------------------

                val outerRadius3250 =
                    refineCircleEdgeSobel3250(
                        gx3250 =
                            gx3250,

                        gy3250 =
                            gy3250,

                        centerX3250 =
                            cx3250,

                        centerY3250 =
                            cy3250,

                        ux3250 =
                            ux3250,

                        uy3250 =
                            uy3250,

                        seedRadius3250 =
                            outerSeedRadius3250,

                        requiredSign3250 =
                            +1,

                        pxPerMm3250 =
                            pxPerMmMarkers3250
                    )
                        ?: continue

                // ---------------------------------------------
                // SOBEL INTERIOR
                //
                // radialmente:
                //
                // papel claro -> tinta oscura
                //
                // gradiente negativo.
                // ---------------------------------------------

                val innerRadius3250 =
                    refineCircleEdgeSobel3250(
                        gx3250 =
                            gx3250,

                        gy3250 =
                            gy3250,

                        centerX3250 =
                            cx3250,

                        centerY3250 =
                            cy3250,

                        ux3250 =
                            ux3250,

                        uy3250 =
                            uy3250,

                        seedRadius3250 =
                            innerSeedRadius3250,

                        requiredSign3250 =
                            -1,

                        pxPerMm3250 =
                            pxPerMmMarkers3250
                    )
                        ?: continue

                if (
                    !outerRadius3250.isFinite() ||
                    !innerRadius3250.isFinite() ||
                    outerRadius3250 <=
                    innerRadius3250
                ) {
                    continue
                }

                val strokeWidthMm3250 =
                    (
                            outerRadius3250 -
                                    innerRadius3250
                            ) /
                            pxPerMmMarkers3250

                /*
                 * Gate deliberadamente amplio.
                 *
                 * Todavía estamos auditando.
                 * No queremos excluir el trazo real por una suposición
                 * demasiado estricta sobre el grosor de impresión.
                 */
                if (
                    strokeWidthMm3250 !in
                    0.10..2.00
                ) {
                    continue
                }

                // =============================================
                // ESTA ES LA MEDIDA QUE NOS INTERESA.
                //
                // NO borde interno.
                // NO borde externo.
                //
                // CENTRO DEL TRAZO.
                // =============================================

                val centerRadius3250 =
                    (
                            outerRadius3250 +
                                    innerRadius3250
                            ) *
                            0.5

                centerRadii3250 +=
                    centerRadius3250

                strokeWidthsMm3250 +=
                    strokeWidthMm3250
            }

            // -----------------------------------------------------
            // COBERTURA
            // -----------------------------------------------------

            val coverage3250 =
                centerRadii3250.size
                    .toDouble() /
                        rayCount3250
                            .toDouble()

            if (
                centerRadii3250.size <
                rayCount3250 *
                0.60
            ) {

                Log.w(
                    TAG,
                    "CIRCLE_OTSU_SOBEL3250 " +
                            "ok=false " +
                            "reason=low_coverage " +
                            "coverage=$coverage3250 " +
                            "otsu=$otsuThreshold3250"
                )

                return null
            }

            // -----------------------------------------------------
            // RADIO ROBUSTO = MEDIANA
            // -----------------------------------------------------

            centerRadii3250.sort()

            val radiusMedian3250 =
                medianSortedDouble3250(
                    centerRadii3250
                )

            if (
                !radiusMedian3250.isFinite() ||
                radiusMedian3250 <= 0.0
            ) {
                return null
            }

            // -----------------------------------------------------
            // MAD RADIAL
            // -----------------------------------------------------

            val radialDeviation3250 =
                centerRadii3250
                    .map {
                        abs(
                            it -
                                    radiusMedian3250
                        )
                    }
                    .sorted()

            val madPx3250 =
                medianSortedDouble3250(
                    radialDeviation3250
                )

            val madRel3250 =
                madPx3250 /
                        radiusMedian3250

            val strokeMedianMm3250 =
                if (
                    strokeWidthsMm3250.isNotEmpty()
                ) {
                    strokeWidthsMm3250.sort()

                    medianSortedDouble3250(
                        strokeWidthsMm3250
                    )
                } else {
                    Double.NaN
                }

            Log.d(
                TAG,
                "CIRCLE_OTSU_SOBEL3250 " +
                        "ok=true " +
                        "otsu=$otsuThreshold3250 " +
                        "rays=${centerRadii3250.size}/$rayCount3250 " +
                        "coverage=$coverage3250 " +
                        "radiusPx=$radiusMedian3250 " +
                        "diameterPx=${2.0 * radiusMedian3250} " +
                        "strokeMm=$strokeMedianMm3250 " +
                        "madPx=$madPx3250 " +
                        "madRel=$madRel3250"
            )

            return CircleRect3250(
                center =
                    PointF(
                        cx3250.toFloat(),
                        cy3250.toFloat()
                    ),

                radiusPx =
                    radiusMedian3250,

                diameterPx =
                    2.0 *
                            radiusMedian3250,

                coverage =
                    coverage3250,

                madRel =
                    madRel3250
            )

        } finally {

            gray3250.release()
            normalized3250.release()
            smooth3250.release()
            gx3250.release()
            gy3250.release()
        }
    }
    private fun circleAnnulusPercentiles3250(
        gray3250: Mat,
        centerX3250: Double,
        centerY3250: Double,
        innerRadiusPx3250: Double,
        outerRadiusPx3250: Double,
        lowPercentile3250: Double,
        highPercentile3250: Double
    ): Pair<Int, Int>? {

        if (
            gray3250.empty() ||
            gray3250.type() != CvType.CV_8UC1 ||
            innerRadiusPx3250 <= 0.0 ||
            outerRadiusPx3250 <=
            innerRadiusPx3250
        ) {
            return null
        }

        val histogram3250 =
            LongArray(
                256
            )

        val x03250 =
            (
                    centerX3250 -
                            outerRadiusPx3250 -
                            1.0
                    )
                .roundToInt()
                .coerceAtLeast(
                    0
                )

        val x13250 =
            (
                    centerX3250 +
                            outerRadiusPx3250 +
                            1.0
                    )
                .roundToInt()
                .coerceAtMost(
                    gray3250.cols() -
                            1
                )

        val y03250 =
            (
                    centerY3250 -
                            outerRadiusPx3250 -
                            1.0
                    )
                .roundToInt()
                .coerceAtLeast(
                    0
                )

        val y13250 =
            (
                    centerY3250 +
                            outerRadiusPx3250 +
                            1.0
                    )
                .roundToInt()
                .coerceAtMost(
                    gray3250.rows() -
                            1
                )

        val inner23250 =
            innerRadiusPx3250 *
                    innerRadiusPx3250

        val outer23250 =
            outerRadiusPx3250 *
                    outerRadiusPx3250

        var total3250 =
            0L

        val row3250 =
            ByteArray(
                gray3250.cols()
            )

        for (
        y3250 in
        y03250..y13250
        ) {

            gray3250.get(
                y3250,
                0,
                row3250
            )

            val dy3250 =
                y3250.toDouble() -
                        centerY3250

            for (
            x3250 in
            x03250..x13250
            ) {

                val dx3250 =
                    x3250.toDouble() -
                            centerX3250

                val r23250 =
                    dx3250 *
                            dx3250 +
                            dy3250 *
                            dy3250

                if (
                    r23250 <
                    inner23250 ||
                    r23250 >
                    outer23250
                ) {
                    continue
                }

                val value3250 =
                    row3250[
                        x3250
                    ]
                        .toInt() and
                            0xFF

                histogram3250[
                    value3250
                ]++

                total3250++
            }
        }

        if (
            total3250 <=
            0L
        ) {
            return null
        }

        fun percentile3250(
            q3250: Double
        ): Int {

            val target3250 =
                (
                        q3250
                            .coerceIn(
                                0.0,
                                1.0
                            ) *
                                (
                                        total3250 -
                                                1L
                                        ).toDouble()
                        )
                    .roundToInt()
                    .toLong()

            var accumulated3250 =
                0L

            for (
            value3250 in
            0..255
            ) {

                accumulated3250 +=
                    histogram3250[
                        value3250
                    ]

                if (
                    accumulated3250 >
                    target3250
                ) {
                    return value3250
                }
            }

            return 255
        }

        val pLow3250 =
            percentile3250(
                lowPercentile3250
            )

        val pHigh3250 =
            percentile3250(
                highPercentile3250
            )

        if (
            pHigh3250 <=
            pLow3250
        ) {
            return null
        }

        return pLow3250 to
                pHigh3250
    }

    private fun otsuThresholdAnnulus3250(
        gray3250: Mat,
        centerX3250: Double,
        centerY3250: Double,
        innerRadiusPx3250: Double,
        outerRadiusPx3250: Double
    ): Int? {

        if (
            gray3250.empty() ||
            innerRadiusPx3250 <= 0.0 ||
            outerRadiusPx3250 <=
            innerRadiusPx3250
        ) {
            return null
        }

        val histogram3250 =
            LongArray(
                256
            )

        val x03250 =
            (
                    centerX3250 -
                            outerRadiusPx3250 -
                            1.0
                    )
                .roundToInt()
                .coerceAtLeast(
                    0
                )

        val x13250 =
            (
                    centerX3250 +
                            outerRadiusPx3250 +
                            1.0
                    )
                .roundToInt()
                .coerceAtMost(
                    gray3250.cols() -
                            1
                )

        val y03250 =
            (
                    centerY3250 -
                            outerRadiusPx3250 -
                            1.0
                    )
                .roundToInt()
                .coerceAtLeast(
                    0
                )

        val y13250 =
            (
                    centerY3250 +
                            outerRadiusPx3250 +
                            1.0
                    )
                .roundToInt()
                .coerceAtMost(
                    gray3250.rows() -
                            1
                )

        val inner2_3250 =
            innerRadiusPx3250 *
                    innerRadiusPx3250

        val outer2_3250 =
            outerRadiusPx3250 *
                    outerRadiusPx3250

        var total3250 =
            0L

        for (
        y3250 in
        y03250..y13250
        ) {

            val dy3250 =
                y3250 -
                        centerY3250

            for (
            x3250 in
            x03250..x13250
            ) {

                val dx3250 =
                    x3250 -
                            centerX3250

                val r23250 =
                    dx3250 *
                            dx3250 +
                            dy3250 *
                            dy3250

                if (
                    r23250 <
                    inner2_3250 ||
                    r23250 >
                    outer2_3250
                ) {
                    continue
                }

                val value3250 =
                    gray3250
                        .get(
                            y3250,
                            x3250
                        )[0]
                        .roundToInt()
                        .coerceIn(
                            0,
                            255
                        )

                histogram3250[
                    value3250
                ]++

                total3250++
            }
        }

        if (
            total3250 <= 0L
        ) {
            return null
        }

        var sumAll3250 =
            0.0

        for (
        i3250 in
        0..255
        ) {

            sumAll3250 +=
                i3250.toDouble() *
                        histogram3250[i3250]
                            .toDouble()
        }

        var weightBackground3250 =
            0L

        var sumBackground3250 =
            0.0

        var bestVariance3250 =
            Double.NEGATIVE_INFINITY

        var bestThreshold3250 =
            -1

        for (
        threshold3250 in
        0..255
        ) {

            val count3250 =
                histogram3250[
                    threshold3250
                ]

            weightBackground3250 +=
                count3250

            if (
                weightBackground3250 ==
                0L
            ) {
                continue
            }

            val weightForeground3250 =
                total3250 -
                        weightBackground3250

            if (
                weightForeground3250 ==
                0L
            ) {
                break
            }

            sumBackground3250 +=
                threshold3250.toDouble() *
                        count3250.toDouble()

            val meanBackground3250 =
                sumBackground3250 /
                        weightBackground3250
                            .toDouble()

            val meanForeground3250 =
                (
                        sumAll3250 -
                                sumBackground3250
                        ) /
                        weightForeground3250
                            .toDouble()

            val delta3250 =
                meanBackground3250 -
                        meanForeground3250

            val varianceBetween3250 =
                weightBackground3250
                    .toDouble() *
                        weightForeground3250
                            .toDouble() *
                        delta3250 *
                        delta3250

            if (
                varianceBetween3250 >
                bestVariance3250
            ) {

                bestVariance3250 =
                    varianceBetween3250

                bestThreshold3250 =
                    threshold3250
            }
        }

        return bestThreshold3250
            .takeIf {
                it in
                        1..254
            }
    }
    private fun findCircleDarkStrokeOnRay3250(
        gray3250: Mat,
        centerX3250: Double,
        centerY3250: Double,
        ux3250: Double,
        uy3250: Double,
        expectedRadiusPx3250: Double,
        searchHalfWidthPx3250: Double,
        otsuThreshold3250: Int,
        pxPerMm3250: Double
    ): Pair<Double, Double>? {

        val maxRadius3250 =
            expectedRadiusPx3250 +
                    searchHalfWidthPx3250

        val minRadius3250 =
            expectedRadiusPx3250 -
                    searchHalfWidthPx3250

        /*
         * Otsu sólo da la banda gruesa.
         * Sobel después dará la posición fina.
         */
        val stepPx3250 =
            0.50

        val minStrokePx3250 =
            0.10 *
                    pxPerMm3250

        val maxStrokePx3250 =
            2.00 *
                    pxPerMm3250

        var inDarkRun3250 =
            false

        var currentOuter3250 =
            Double.NaN

        var previousDarkRadius3250 =
            Double.NaN

        var bestOuter3250 =
            Double.NaN

        var bestInner3250 =
            Double.NaN

        var bestDistance3250 =
            Double.POSITIVE_INFINITY

        var radius3250 =
            maxRadius3250

        while (
            radius3250 >=
            minRadius3250
        ) {

            val x3250 =
                (
                        centerX3250 +
                                ux3250 *
                                radius3250
                        )
                    .roundToInt()

            val y3250 =
                (
                        centerY3250 +
                                uy3250 *
                                radius3250
                        )
                    .roundToInt()

            val inside3250 =
                x3250 in
                        0 until gray3250.cols() &&
                        y3250 in
                        0 until gray3250.rows()

            val dark3250 =
                if (
                    inside3250
                ) {

                    gray3250
                        .get(
                            y3250,
                            x3250
                        )[0] <=
                            otsuThreshold3250

                } else {
                    false
                }

            if (
                dark3250
            ) {

                if (
                    !inDarkRun3250
                ) {

                    inDarkRun3250 =
                        true

                    currentOuter3250 =
                        radius3250
                }

                previousDarkRadius3250 =
                    radius3250

            } else if (
                inDarkRun3250
            ) {

                val inner3250 =
                    previousDarkRadius3250

                val outer3250 =
                    currentOuter3250

                val width3250 =
                    outer3250 -
                            inner3250

                if (
                    width3250 in
                    minStrokePx3250..maxStrokePx3250
                ) {

                    val centerRadius3250 =
                        (
                                outer3250 +
                                        inner3250
                                ) *
                                0.5

                    val distance3250 =
                        abs(
                            centerRadius3250 -
                                    expectedRadiusPx3250
                        )

                    if (
                        distance3250 <
                        bestDistance3250
                    ) {

                        bestDistance3250 =
                            distance3250

                        bestOuter3250 =
                            outer3250

                        bestInner3250 =
                            inner3250
                    }
                }

                inDarkRun3250 =
                    false

                currentOuter3250 =
                    Double.NaN

                previousDarkRadius3250 =
                    Double.NaN
            }

            radius3250 -=
                stepPx3250
        }

        return if (
            bestOuter3250.isFinite() &&
            bestInner3250.isFinite() &&
            bestOuter3250 >
            bestInner3250
        ) {

            bestOuter3250 to
                    bestInner3250

        } else {
            null
        }
    }
    private fun refineCircleEdgeSobel3250(
        gx3250: Mat,
        gy3250: Mat,
        centerX3250: Double,
        centerY3250: Double,
        ux3250: Double,
        uy3250: Double,
        seedRadius3250: Double,
        requiredSign3250: Int,
        pxPerMm3250: Double
    ): Double? {

        val halfWidthPx3250 =
            0.75 *
                    pxPerMm3250

        val searchMin3250 =
            seedRadius3250 -
                    halfWidthPx3250

        val searchMax3250 =
            seedRadius3250 +
                    halfWidthPx3250

        val step3250 =
            0.10

        fun response3250(
            radius3250: Double
        ): Double? {

            val x3250 =
                centerX3250 +
                        ux3250 *
                        radius3250

            val y3250 =
                centerY3250 +
                        uy3250 *
                        radius3250

            val gradient3250 =
                sampleGradientBilinear3250(
                    gx3250 =
                        gx3250,

                    gy3250 =
                        gy3250,

                    x3250 =
                        x3250,

                    y3250 =
                        y3250
                )
                    ?: return null

            val signedRadial3250 =
                gradient3250.first *
                        ux3250 +
                        gradient3250.second *
                        uy3250

            return signedRadial3250 *
                    requiredSign3250
                        .toDouble()
        }

        var bestRadius3250 =
            Double.NaN

        var bestResponse3250 =
            Double.NEGATIVE_INFINITY

        var radius3250 =
            searchMin3250

        while (
            radius3250 <=
            searchMax3250 +
            1e-9
        ) {

            val response3250 =
                response3250(
                    radius3250
                )

            if (
                response3250 != null &&
                response3250.isFinite() &&
                response3250 >
                bestResponse3250
            ) {

                bestResponse3250 =
                    response3250

                bestRadius3250 =
                    radius3250
            }

            radius3250 +=
                step3250
        }

        if (
            !bestRadius3250.isFinite() ||
            !bestResponse3250.isFinite() ||
            bestResponse3250 <= 0.0
        ) {
            return null
        }

        // ---------------------------------------------------------
        // SUBPIXEL PARABÓLICO
        // ---------------------------------------------------------

        val subStep3250 =
            0.35

        val leftRadius3250 =
            bestRadius3250 -
                    subStep3250

        val rightRadius3250 =
            bestRadius3250 +
                    subStep3250

        if (
            leftRadius3250 <
            searchMin3250 ||
            rightRadius3250 >
            searchMax3250
        ) {
            return bestRadius3250
        }

        val left3250 =
            response3250(
                leftRadius3250
            )
                ?: return bestRadius3250

        val center3250 =
            response3250(
                bestRadius3250
            )
                ?: return bestRadius3250

        val right3250 =
            response3250(
                rightRadius3250
            )
                ?: return bestRadius3250

        /*
         * El centro tiene que ser realmente máximo local.
         */
        if (
            center3250 <
            left3250 ||
            center3250 <
            right3250
        ) {
            return bestRadius3250
        }

        val denominator3250 =
            left3250 -
                    2.0 *
                    center3250 +
                    right3250

        if (
            !denominator3250.isFinite() ||
            denominator3250 >=
            -1e-9
        ) {
            return bestRadius3250
        }

        val offsetSamples3250 =
            0.5 *
                    (
                            left3250 -
                                    right3250
                            ) /
                    denominator3250

        if (
            !offsetSamples3250.isFinite() ||
            abs(
                offsetSamples3250
            ) >
            1.0
        ) {
            return bestRadius3250
        }

        return (
                bestRadius3250 +
                        offsetSamples3250 *
                        subStep3250
                )
            .coerceIn(
                searchMin3250,
                searchMax3250
            )
    }
    private fun sampleGradientBilinear3250(
        gx3250: Mat,
        gy3250: Mat,
        x3250: Double,
        y3250: Double
    ): Pair<Double, Double>? {

        val x03250 =
            x3250
                .toInt()

        val y03250 =
            y3250
                .toInt()

        if (
            x03250 < 0 ||
            y03250 < 0 ||
            x03250 + 1 >=
            gx3250.cols() ||
            y03250 + 1 >=
            gx3250.rows()
        ) {
            return null
        }

        val fx3250 =
            x3250 -
                    x03250

        val fy3250 =
            y3250 -
                    y03250

        fun bilinear3250(
            mat3250: Mat
        ): Double {

            val v003250 =
                mat3250.get(
                    y03250,
                    x03250
                )[0]

            val v103250 =
                mat3250.get(
                    y03250,
                    x03250 +
                            1
                )[0]

            val v013250 =
                mat3250.get(
                    y03250 +
                            1,
                    x03250
                )[0]

            val v113250 =
                mat3250.get(
                    y03250 +
                            1,
                    x03250 +
                            1
                )[0]

            val top3250 =
                v003250 +
                        (
                                v103250 -
                                        v003250
                                ) *
                        fx3250

            val bottom3250 =
                v013250 +
                        (
                                v113250 -
                                        v013250
                                ) *
                        fx3250

            return top3250 +
                    (
                            bottom3250 -
                                    top3250
                            ) *
                    fy3250
        }

        return bilinear3250(
            gx3250
        ) to
                bilinear3250(
                    gy3250
                )
    }
    private fun medianSortedDouble3250(
        sorted3250: List<Double>
    ): Double {

        if (
            sorted3250.isEmpty()
        ) {
            return Double.NaN
        }

        val n3250 =
            sorted3250.size

        return if (
            n3250 %
            2 ==
            1
        ) {

            sorted3250[
                n3250 /
                        2
            ]

        } else {

            0.5 *
                    (
                            sorted3250[
                                n3250 /
                                        2 -
                                        1
                            ] +
                                    sorted3250[
                                        n3250 /
                                                2
                                    ]
                            )
        }
    }
    private data class CircleRect3250(
        val center: PointF,
        val radiusPx: Double,
        val diameterPx: Double,
        val coverage: Double,
        val madRel: Double
    )

    private fun nestedMarkerScore3250(
        binInv: Mat,
        rect: Rect
    ): Double {

        val x0 =
            rect.x
                .coerceIn(
                    0,
                    binInv.cols() -
                            2
                )

        val y0 =
            rect.y
                .coerceIn(
                    0,
                    binInv.rows() -
                            2
                )

        val rw =
            rect.width
                .coerceIn(
                    2,
                    binInv.cols() -
                            x0
                )

        val rh =
            rect.height
                .coerceIn(
                    2,
                    binInv.rows() -
                            y0
                )

        val roi =
            binInv.submat(
                Rect(
                    x0,
                    y0,
                    rw,
                    rh
                )
            )

        val bw =
            max(
                2,
                (
                        0.16 *
                                rw
                        )
                    .roundToInt()
            )

        val bh =
            max(
                2,
                (
                        0.16 *
                                rh
                        )
                    .roundToInt()
            )

        val outerMean =
            Core.mean(
                roi
            ).`val`[0]

        val mid =
            roi.submat(
                Rect(
                    bw,
                    bh,
                    (
                            rw -
                                    2 *
                                    bw
                            ).coerceAtLeast(
                            2
                        ),
                    (
                            rh -
                                    2 *
                                    bh
                            ).coerceAtLeast(
                            2
                        )
                )
            )

        val midMean =
            Core.mean(
                mid
            ).`val`[0]

        val cx0 =
            (
                    0.40 *
                            rw
                    )
                .roundToInt()
                .coerceIn(
                    0,
                    rw -
                            2
                )

        val cy0 =
            (
                    0.40 *
                            rh
                    )
                .roundToInt()
                .coerceIn(
                    0,
                    rh -
                            2
                )

        val center =
            roi.submat(
                Rect(
                    cx0,
                    cy0,
                    (
                            0.20 *
                                    rw
                            )
                        .roundToInt()
                        .coerceIn(
                            2,
                            rw -
                                    cx0
                        ),
                    (
                            0.20 *
                                    rh
                            )
                        .roundToInt()
                        .coerceIn(
                            2,
                            rh -
                                    cy0
                        )
                )
            )

        val centerMean =
            Core.mean(
                center
            ).`val`[0]

        center.release()
        mid.release()
        roi.release()

        val borderOk =
            (
                    (
                            outerMean -
                                    70.0
                            ) /
                            185.0
                    ).coerceIn(
                    0.0,
                    1.0
                )

        val holeOk =
            (
                    (
                            150.0 -
                                    midMean
                            ) /
                            150.0
                    ).coerceIn(
                    0.0,
                    1.0
                )

        val dotOk =
            (
                    (
                            centerMean -
                                    70.0
                            ) /
                            185.0
                    ).coerceIn(
                    0.0,
                    1.0
                )

        return (
                0.40 *
                        borderOk +
                        0.35 *
                        holeOk +
                        0.25 *
                        dotOk
                ).coerceIn(
                0.0,
                1.0
            )
    }

    private fun darkFillScore3250(
        gray: Mat,
        rect: Rect
    ): Double {

        val x0 =
            rect.x
                .coerceIn(
                    0,
                    gray.cols() -
                            2
                )

        val y0 =
            rect.y
                .coerceIn(
                    0,
                    gray.rows() -
                            2
                )

        val rw =
            rect.width
                .coerceIn(
                    2,
                    gray.cols() -
                            x0
                )

        val rh =
            rect.height
                .coerceIn(
                    2,
                    gray.rows() -
                            y0
                )

        val roi =
            gray.submat(
                Rect(
                    x0,
                    y0,
                    rw,
                    rh
                )
            )

        val mean =
            Core.mean(
                roi
            ).`val`[0]

        roi.release()

        return (
                (
                        210.0 -
                                mean
                        ) /
                        210.0
                ).coerceIn(
                0.0,
                1.0
            )
    }

    private fun maxAngleCos3250(
        pts: Array<Point>
    ): Double {

        val c =
            Point(
                pts.sumOf {
                    it.x
                } /
                        pts.size
                            .toDouble(),
                pts.sumOf {
                    it.y
                } /
                        pts.size
                            .toDouble()
            )

        val ordered =
            pts.sortedBy {
                atan2(
                    it.y -
                            c.y,
                    it.x -
                            c.x
                )
            }

        fun cosAngle(
            a: Point,
            b: Point,
            c0: Point
        ): Double {

            val abx =
                a.x -
                        b.x

            val aby =
                a.y -
                        b.y

            val cbx =
                c0.x -
                        b.x

            val cby =
                c0.y -
                        b.y

            val dot =
                abx *
                        cbx +
                        aby *
                        cby

            val lab =
                hypot(
                    abx,
                    aby
                )

            val lcb =
                hypot(
                    cbx,
                    cby
                )

            if (
                lab <
                1e-6 ||
                lcb <
                1e-6
            ) {
                return 1.0
            }

            return abs(
                dot /
                        (
                                lab *
                                        lcb
                                )
            )
        }

        var out =
            0.0

        for (
        i in
        ordered.indices
        ) {
            out =
                max(
                    out,
                    cosAngle(
                        ordered[
                            (
                                    i +
                                            3
                                    ) %
                                    4
                        ],
                        ordered[
                            i
                        ],
                        ordered[
                            (
                                    i +
                                            1
                                    ) %
                                    4
                        ]
                    )
                )
        }

        return out
    }

    private fun fail(
        reason: String
    ): TemplateGeometryResult3250 {

        Log.w(
            TAG,
            "PAPER_SCALE3250 " +
                    "fail " +
                    "reason=$reason " +
                    "templateVersion=$TEMPLATE_VERSION"
        )

        return TemplateGeometryResult3250(
            ok = false,
            rectifiedBitmap = null,
            homography = null,

            sourceWidthPx3250 = 0,
            sourceHeightPx3250 = 0,

            pxPerMmUsed = Double.NaN,
            pxPerMmMarkersX = Double.NaN,
            pxPerMmMarkersY = Double.NaN,
            pxPerMmCircle = Double.NaN,

            pxPerMmBar = Double.NaN,

            markerCentersOriginal =
                emptyList(),
            markerCentersTarget =
                emptyList(),
            markerCentersRectified =
                emptyList(),

            circleCenterRectified =
                null,
            circleDiameterPx =
                Double.NaN,

            barEndpointsRectified =
                null,
            barLengthPx =
                Double.NaN,

            confidence = 0.0,
            templateVersion =
                TEMPLATE_VERSION,
            reason =
                reason
        )
    }

    private fun robustMedian3250(
        values: List<Double>
    ): Double {

        if (
            values.isEmpty()
        ) {
            return Double.NaN
        }

        val sorted =
            values.sorted()

        val n =
            sorted.size

        return if (
            n %
            2 ==
            1
        ) {
            sorted[
                n /
                        2
            ]
        } else {
            0.5 *
                    (
                            sorted[
                                n /
                                        2 -
                                        1
                            ] +
                                    sorted[
                                        n /
                                                2
                                    ]
                            )
        }
    }

    private fun mapPoints3250(
        h: Mat,
        pts: List<Point>
    ): List<PointF> {

        if (
            pts.isEmpty()
        ) {
            return emptyList()
        }

        val src =
            MatOfPoint2f(
                *pts.toTypedArray()
            )

        val dst =
            MatOfPoint2f()

        return try {

            Core.perspectiveTransform(
                src,
                dst,
                h
            )

            dst.toArray()
                .map {
                    it.toPointF()
                }

        } finally {

            src.release()
            dst.release()
        }
    }

    private fun maxTargetCenterErr3250(
        measured: List<PointF>,
        target: List<PointF>,
        spanPx: Double
    ): Double {

        if (
            measured.size <
            4 ||
            target.size <
            4 ||
            !spanPx.isFinite() ||
            spanPx <=
            1e-6
        ) {
            return Double.POSITIVE_INFINITY
        }

        var out =
            0.0

        for (
        i in
        0 until
                4
        ) {

            val d =
                hypot(
                    measured[i].x
                        .toDouble() -
                            target[i].x
                                .toDouble(),
                    measured[i].y
                        .toDouble() -
                            target[i].y
                                .toDouble()
                ) /
                        spanPx

            if (
                d >
                out
            ) {
                out =
                    d
            }
        }

        return out
    }

    private fun relErr3250(
        a: Double,
        b: Double
    ): Double {

        if (
            !a.isFinite() ||
            !b.isFinite()
        ) {
            return Double.POSITIVE_INFINITY
        }

        val den =
            (
                    (
                            abs(a) +
                                    abs(b)
                            ) *
                            0.5
                    ).coerceAtLeast(
                    1e-6
                )

        return abs(
            a -
                    b
        ) /
                den
    }

    private fun dist(
        a: Point,
        b: Point
    ): Double =
        hypot(
            a.x -
                    b.x,
            a.y -
                    b.y
        )

    private fun Point.toPointF(): PointF =
        PointF(
            x.toFloat(),
            y.toFloat()
        )

    private fun Double.fmt3250(): String =
        if (
            !isFinite()
        ) {
            "NaN"
        } else {
            "%.4f"
                .format(
                    this
                )
        }
}

