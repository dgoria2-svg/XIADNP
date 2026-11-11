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
import kotlin.math.sqrt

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
 * - targets laterales Ø14 / Ø20 mm -> auditoría independiente solamente.
 *
 * Los targets laterales NUNCA cambian:
 * - homografía
 * - pxPerMmUsed
 * - ok
 * - confidence
 * - métricas finales
 */
object TemplateGeometryRectifier3250 {

    private const val TAG = "TemplateRect3250"
    private const val PRECAL_TAG = "Precal/StillBlend"

    const val TEMPLATE_VERSION = "3250_a4_100mm_LATERAL_CIRCLES_NO_BAR"

    const val MARKER_SPAN_MM = 150.0
    const val CIRCLE_DIAMETER_MM = 100.0
    // Contrato de posicionamiento de la guia DNP; no participa en el calculo del FIL.
    const val CIRCLE_CENTER_Y_MM = 115.0

    /*
     * AUDITORÍA PARALELA 3250 — NO AUTORIDAD.
     *
     * Contrato del PDF:
     * - target lateral izquierdo: centro (22, 115) mm
     * - target lateral derecho:  centro (188, 115) mm
     * - círculo exterior: Ø20 mm
     * - círculo interior: Ø14 mm
     * - separación radial entre centros de trazo: 3 mm
     */
    private const val LATERAL_TARGET_LEFT_X_MM_3250 = 22.0
    private const val LATERAL_TARGET_RIGHT_X_MM_3250 = 188.0
    private const val LATERAL_TARGET_Y_MM_3250 = 115.0

    private const val TEMPLATE_MARKER_TL_X_MM_3250 = 30.0
    private const val TEMPLATE_MARKER_TL_Y_MM_3250 = 40.0

    private const val LATERAL_OUTER_DIAMETER_MM_3250 = 20.0
    private const val LATERAL_INNER_DIAMETER_MM_3250 = 14.0
    private const val LATERAL_RADIAL_GAP_MM_3250 = 3.0

    /*
     * El rectificado oficial deja aproximadamente 12 mm de margen fuera
     * de los centros de los markers. Los targets laterales llegan más afuera.
     *
     * La auditoría crea un canvas paralelo con margen adicional usando
     * exactamente la MISMA homografía oficial.
     */
    private const val LATERAL_AUDIT_EXTRA_PAD_MM_3250 = 14.0

    private const val DETECT_MAX_W = 1600
    private const val TOPK_PER_QUAD = 3
    private const val CORNER_FRAC = 0.42

    private const val MIN_MARKER_QUALITY = 0.45
    private const val MIN_POST_WARP_QUALITY = 0.45
    private const val MIN_CONFIDENCE_OK = 0.55

    private const val SOFT_REL_ERR = 0.05
    private const val ACCEPT_MAX_REL_ERR = 0.10
    private const val WARN_REL_ERR = 0.05
    private const val RECTIFIED_TEMPLATE_SIZE_PX3250 = 1500
    private const val RECTIFIED_MARKER_PAD_FRAC3250 = 0.08

    /**
     * Punto de entrada público. Corre en el hilo de fondo de la ráfaga, donde una excepción de
     * OpenCV (CvException, OutOfMemoryError) no capturada mata el proceso entero: la app se
     * cerraba sin aviso con fotos mal encuadradas. Acá se convierte en un fallo más.
     */
    fun rectify(bmp: Bitmap): TemplateGeometryResult3250 =
        try {
            rectifyUnsafe3250(bmp)
        } catch (t: Throwable) {
            Log.e(TAG, "PAPER_SCALE3250 exception", t)
            fail("exception_${t.javaClass.simpleName}")
        }

    private fun rectifyUnsafe3250(bmp: Bitmap): TemplateGeometryResult3250 {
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
                    "lateralRole=AUDIT_ONLY " +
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
         */
        val circle =
            detectCircleRectified3250(
                rectified,
                pxPerMmMarkers
            )

        /*
         * CÍRCULOS LATERALES:
         * auditoría paralela.
         * No cambian nunca pxPerMmUsed.
         */
        val pxPerMmLateral3250 =
            runLateralMetricAudit3250(
                rgbaFull3250 = rgbaFull,
                homographyOfficial3250 = h,
                officialRectifiedSizePx3250 = outputSizePx,
                markerPadPx3250 = markerPadPx,
                pxPerMmMarkers3250 = pxPerMmMarkers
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

        val circleLateralErr3250 =
            relErr3250(
                pxPerMmCircle,
                pxPerMmLateral3250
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
         * no lateral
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

        /*
         * Este valor será ~0 porque X/Y de markers comparten targetSpanPx.
         * Se mantiene sólo como diagnóstico/compatibilidad.
         */
        val relXY =
            relErr3250(
                pxPerMmMarkersX,
                pxPerMmMarkersY
            )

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
                    ";lateralRole=AUDIT_ONLY"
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
                    ";lateralPxMm=%.4f"
                        .format(
                            pxPerMmLateral3250
                        )
                )

                append(
                    ";circleLateralErr=%.4f"
                        .format(
                            circleLateralErr3250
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

        /*
         * Este log queda explícitamente marcado como COMMON_SCALE
         * para no volver a interpretar scaleX/scaleY como mediciones
         * independientes.
         */
        Log.d(
            TAG,
            "PAPER_SCALE_XY3250 " +
                    "scaleX=${pxPerMmMarkersX.fmt3250()} " +
                    "scaleY=${pxPerMmMarkersY.fmt3250()} " +
                    "relDiffXY=${relXY.fmt3250()} " +
                    "source=RECTIFIED_TARGET_COMMON_SCALE " +
                    "angleDeg=${markers.thetaDeg.fmt3250()} " +
                    "rawMarkerRelHV=${originalSpanRelDiff3250.fmt3250()}"
        )

        /*
         * LOG CENTRAL DE ESTA INVESTIGACIÓN:
         * círculo grande Ø100 contra los círculos laterales Ø14 / Ø20.
         */
        Log.d(
            TAG,
            "PAPER_CIRCLE_COMPARE3250 " +
                    "big100=${pxPerMmCircle.fmt3250()} " +
                    "lateral=${pxPerMmLateral3250.fmt3250()} " +
                    "relBigVsLateral=${circleLateralErr3250.fmt3250()} " +
                    "markers=${pxPerMmMarkers.fmt3250()} " +
                    "relBigVsMarkers=${circleErr.fmt3250()} " +
                    "used=${pxPerMmUsed.fmt3250()} " +
                    "officialScaleChangedByLateral=false"
        )

        Log.d(
            TAG,
            "PAPER_SCALE_COMPARE3250 " +
                    "scaleCircle=${pxPerMmCircle.fmt3250()} " +
                    "scaleLateral=${pxPerMmLateral3250.fmt3250()} " +
                    "scaleBar=NaN " +
                    "scaleMarkersX=${pxPerMmMarkersX.fmt3250()} " +
                    "scaleMarkersY=${pxPerMmMarkersY.fmt3250()} " +
                    "used=${pxPerMmUsed.fmt3250()} " +
                    "circleAccepted=$circleAcceptable " +
                    "lateralRole=AUDIT_ONLY"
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
            PrecalJugoprexEdgeMapBuilder3250.buildRoiEdgePackFromBitmap3250(
                stillBmp = markerBitmap3250,
                roiRectGlobal3250 =
                    android.graphics.Rect(
                        0,
                        0,
                        wS,
                        hS
                    ),
                debugTag3250 = "TEMPLATE_MARKERS"
            )

        markerBitmap3250.recycle()

        val binInv =
            Mat(
                hS,
                wS,
                CvType.CV_8UC1
            )

        binInv.put(
            0,
            0,
            markerEdgePack3250.edgePostU83250
        )

        val contours =
            ArrayList<MatOfPoint>()

        val hierarchy =
            Mat()

        Imgproc.findContours(
            binInv,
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

            val m =
                Imgproc.moments(
                    approx
                )

            if (
                abs(m.m00) <
                1e-6
            ) {
                cnt2f.release()
                approx2f.release()
                approx.release()
                continue
            }

            val centerS =
                Point(
                    m.m10 / m.m00,
                    m.m01 / m.m00
                )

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
                    binInv,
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
        binInv.release()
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

        best?.let {
                picked3250 ->

            fun auditOne3250(
                role3250: String,
                cand3250: MarkerCand3250
            ) {

                val scaleArea3250 =
                    sqrt(
                        (
                                actualScaleX *
                                        actualScaleY
                                ).coerceAtLeast(
                                1e-9
                            )
                    )

                val approxSideFullPx3250 =
                    sqrt(
                        cand3250.areaS
                            .coerceAtLeast(
                                1.0
                            )
                    ) /
                            scaleArea3250

                auditMarkerNestedComponents3250(
                    rgbaFull3250 = rgbaFull,
                    role3250 = role3250,
                    selectedCenter3250 = cand3250.centerF,
                    approxSideFullPx3250 = approxSideFullPx3250
                )
            }

            auditOne3250(
                "TL",
                picked3250.tl
            )

            auditOne3250(
                "TR",
                picked3250.tr
            )

            auditOne3250(
                "BR",
                picked3250.br
            )

            auditOne3250(
                "BL",
                picked3250.bl
            )
        }

        return best
    }

    private fun auditMarkerNestedComponents3250(
        rgbaFull3250: Mat,
        role3250: String,
        selectedCenter3250: Point,
        approxSideFullPx3250: Double
    ) {

        if (
            rgbaFull3250.empty() ||
            !selectedCenter3250.x.isFinite() ||
            !selectedCenter3250.y.isFinite()
        ) {
            return
        }

        val half3250 =
            (
                    approxSideFullPx3250 *
                            0.90
                    )
                .roundToInt()
                .coerceAtLeast(
                    24
                )

        val cx3250 =
            selectedCenter3250.x
                .roundToInt()

        val cy3250 =
            selectedCenter3250.y
                .roundToInt()

        val x03250 =
            (
                    cx3250 -
                            half3250
                    )
                .coerceIn(
                    0,
                    rgbaFull3250.cols() -
                            2
                )

        val y03250 =
            (
                    cy3250 -
                            half3250
                    )
                .coerceIn(
                    0,
                    rgbaFull3250.rows() -
                            2
                )

        val x13250 =
            (
                    cx3250 +
                            half3250
                    )
                .coerceIn(
                    x03250 +
                            2,
                    rgbaFull3250.cols()
                )

        val y13250 =
            (
                    cy3250 +
                            half3250
                    )
                .coerceIn(
                    y03250 +
                            2,
                    rgbaFull3250.rows()
                )

        val roi3250 =
            rgbaFull3250.submat(
                Rect(
                    x03250,
                    y03250,
                    x13250 -
                            x03250,
                    y13250 -
                            y03250
                )
            )

        val gray3250 =
            Mat()

        Imgproc.cvtColor(
            roi3250,
            gray3250,
            Imgproc.COLOR_RGBA2GRAY
        )

        Imgproc.GaussianBlur(
            gray3250,
            gray3250,
            Size(
                3.0,
                3.0
            ),
            0.0
        )

        val markerAuditBitmap3250 =
            createBitmap(
                roi3250.cols(),
                roi3250.rows()
            )

        Utils.matToBitmap(
            roi3250,
            markerAuditBitmap3250
        )

        val markerAuditEdgePack3250 =
            PrecalJugoprexEdgeMapBuilder3250.buildRoiEdgePackFromBitmap3250(
                stillBmp = markerAuditBitmap3250,
                roiRectGlobal3250 =
                    android.graphics.Rect(
                        0,
                        0,
                        roi3250.cols(),
                        roi3250.rows()
                    ),
                debugTag3250 = "TEMPLATE_MARKER_AUDIT"
            )

        markerAuditBitmap3250.recycle()

        val bin3250 =
            Mat(
                roi3250.rows(),
                roi3250.cols(),
                CvType.CV_8UC1
            )

        bin3250.put(
            0,
            0,
            markerAuditEdgePack3250.edgePostU83250
        )

        val contours3250 =
            ArrayList<MatOfPoint>()

        val hierarchy3250 =
            Mat()

        /*
         * RETR_TREE:
         * exterior -> hueco blanco -> centro negro.
         */
        Imgproc.findContours(
            bin3250,
            contours3250,
            hierarchy3250,
            Imgproc.RETR_TREE,
            Imgproc.CHAIN_APPROX_SIMPLE
        )

        fun parentOf3250(
            index3250: Int
        ): Int {

            if (
                hierarchy3250.empty()
            ) {
                return -1
            }

            val h3250 =
                hierarchy3250.get(
                    0,
                    index3250
                )
                    ?: return -1

            if (
                h3250.size <
                4
            ) {
                return -1
            }

            return h3250[3]
                .toInt()
        }

        fun depthOf3250(
            index3250: Int
        ): Int {

            var depth3250 =
                0

            var p3250 =
                parentOf3250(
                    index3250
                )

            while (
                p3250 >=
                0 &&
                depth3250 <
                8
            ) {
                depth3250++

                p3250 =
                    parentOf3250(
                        p3250
                    )
            }

            return depth3250
        }

        val roiArea3250 =
            roi3250.cols()
                .toDouble() *
                    roi3250.rows()
                        .toDouble()

        for (
        i3250 in
        contours3250.indices
        ) {

            val cnt3250 =
                contours3250[
                    i3250
                ]

            val area3250 =
                Imgproc.contourArea(
                    cnt3250
                )

            if (
                area3250 <
                roiArea3250 *
                0.005 ||
                area3250 >
                roiArea3250 *
                0.95
            ) {
                continue
            }

            val cnt2f3250 =
                MatOfPoint2f(
                    *cnt3250
                        .toArray()
                )

            val peri3250 =
                Imgproc.arcLength(
                    cnt2f3250,
                    true
                )

            if (
                peri3250 <=
                1.0
            ) {
                cnt2f3250.release()
                continue
            }

            val approx2f3250 =
                MatOfPoint2f()

            Imgproc.approxPolyDP(
                cnt2f3250,
                approx2f3250,
                0.02 *
                        peri3250,
                true
            )

            val pts3250 =
                approx2f3250
                    .toArray()

            if (
                pts3250.size !=
                4
            ) {
                cnt2f3250.release()
                approx2f3250.release()
                continue
            }

            val approx3250 =
                MatOfPoint(
                    *pts3250
                )

            if (
                !Imgproc.isContourConvex(
                    approx3250
                )
            ) {
                cnt2f3250.release()
                approx2f3250.release()
                approx3250.release()
                continue
            }

            val rect3250 =
                Imgproc.boundingRect(
                    approx3250
                )

            val ar3250 =
                rect3250.width
                    .toDouble() /
                        rect3250.height
                            .toDouble()
                            .coerceAtLeast(
                                1.0
                            )

            if (
                ar3250 !in
                0.70..1.30
            ) {
                cnt2f3250.release()
                approx2f3250.release()
                approx3250.release()
                continue
            }

            val m3250 =
                Imgproc.moments(
                    approx3250
                )

            if (
                abs(
                    m3250.m00
                ) <
                1e-6
            ) {
                cnt2f3250.release()
                approx2f3250.release()
                approx3250.release()
                continue
            }

            val localCx3250 =
                m3250.m10 /
                        m3250.m00

            val localCy3250 =
                m3250.m01 /
                        m3250.m00

            val fullCx3250 =
                x03250 +
                        localCx3250

            val fullCy3250 =
                y03250 +
                        localCy3250

            val dx3250 =
                fullCx3250 -
                        selectedCenter3250.x

            val dy3250 =
                fullCy3250 -
                        selectedCenter3250.y

            val depth3250 =
                depthOf3250(
                    i3250
                )

            val kind3250 =
                when (
                    depth3250
                ) {
                    0 ->
                        "OUTER"

                    1 ->
                        "WHITE_HOLE"

                    2 ->
                        "CENTER_BLACK"

                    else ->
                        "NESTED_$depth3250"
                }

            Log.d(
                TAG,
                "MARKER_COMPONENT_AUDIT3250 " +
                        "role=$role3250 " +
                        "kind=$kind3250 " +
                        "depth=$depth3250 " +
                        "center=(%.3f,%.3f) "
                            .format(
                                fullCx3250,
                                fullCy3250
                            ) +
                        "selected=(%.3f,%.3f) "
                            .format(
                                selectedCenter3250.x,
                                selectedCenter3250.y
                            ) +
                        "delta=(%.3f,%.3f) "
                            .format(
                                dx3250,
                                dy3250
                            ) +
                        "size=${rect3250.width}x${rect3250.height} " +
                        "area=${area3250.fmt3250()}"
            )

            cnt2f3250.release()
            approx2f3250.release()
            approx3250.release()
        }

        contours3250.forEach {
            it.release()
        }

        hierarchy3250.release()
        bin3250.release()
        gray3250.release()
        roi3250.release()
    }

    private data class CircleRect3250(
        val center: PointF,
        val radiusPx: Double,
        val diameterPx: Double,
        val coverage: Double,
        val madRel: Double
    )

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

    // ============================ Auditoría targets laterales ============================

    private data class LateralRingStats3250(
        val radiusCenterPx3250: Double,
        val strokeWidthPx3250: Double,
        val coverage3250: Double,
        val madRel3250: Double
    )

    private data class LateralTargetAudit3250(
        val side3250: String,
        val expectedCenterX3250: Double,
        val expectedCenterY3250: Double,

        val inner3250: LateralRingStats3250?,
        val outer3250: LateralRingStats3250?,

        val pxPerMmInner3250: Double,
        val pxPerMmOuter3250: Double,
        val pxPerMmGap3250: Double,

        val pairedCoverage3250: Double
    )

    /**
     * Auditoría completamente paralela.
     *
     * Usa la misma captura y la misma homografía oficial, pero agrega
     * margen alrededor del rectificado para que los dos targets laterales
     * del PDF no queden cortados.
     *
     * No devuelve ninguna escala al pipeline.
     */
    private fun runLateralMetricAudit3250(
        rgbaFull3250: Mat,
        homographyOfficial3250: Mat,
        officialRectifiedSizePx3250: Int,
        markerPadPx3250: Double,
        pxPerMmMarkers3250: Double
    ): Double {

        if (
            !pxPerMmMarkers3250.isFinite() ||
            pxPerMmMarkers3250 <=
            0.0 ||
            officialRectifiedSizePx3250 <
            64 ||
            homographyOfficial3250.rows() !=
            3 ||
            homographyOfficial3250.cols() !=
            3
        ) {
            Log.w(
                TAG,
                "LATERAL_METRIC_COMPARE3250 " +
                        "valid=false " +
                        "reason=bad_parallel_input"
            )

            return Double.NaN
        }

        val extraPadPx3250 =
            (
                    LATERAL_AUDIT_EXTRA_PAD_MM_3250 *
                            pxPerMmMarkers3250
                    )
                .roundToInt()
                .coerceAtLeast(
                    8
                )

        /*
         * T * H:
         * misma homografía oficial, sólo trasladada dentro de
         * un canvas de auditoría más grande.
         */
        val hAudit3250 =
            translatedHomography3250(
                homography3250 =
                    homographyOfficial3250,
                txPx3250 =
                    extraPadPx3250
                        .toDouble(),
                tyPx3250 =
                    extraPadPx3250
                        .toDouble()
            )
                ?: run {
                    Log.w(
                        TAG,
                        "LATERAL_METRIC_COMPARE3250 " +
                                "valid=false " +
                                "reason=bad_parallel_h"
                    )

                    return Double.NaN
                }

        val auditSizePx3250 =
            officialRectifiedSizePx3250 +
                    2 *
                    extraPadPx3250

        val auditRect3250 =
            Mat(
                auditSizePx3250,
                auditSizePx3250,
                rgbaFull3250.type()
            )

        var lateralMedianOut3250: Double

        try {

            Imgproc.warpPerspective(
                rgbaFull3250,
                auditRect3250,
                hAudit3250,
                Size(
                    auditSizePx3250
                        .toDouble(),
                    auditSizePx3250
                        .toDouble()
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

            val gray3250 =
                Mat()

            val edges3250 =
                Mat()

            try {

                Imgproc.cvtColor(
                    auditRect3250,
                    gray3250,
                    Imgproc.COLOR_RGBA2GRAY
                )

                /*
                 * Blur más chico que en el círculo de 100:
                 * los trazos laterales son finos.
                 */
                Imgproc.GaussianBlur(
                    gray3250,
                    gray3250,
                    Size(
                        3.0,
                        3.0
                    ),
                    0.0
                )

                Imgproc.Canny(
                    gray3250,
                    edges3250,
                    45.0,
                    135.0
                )

                val edgeU83250 =
                    matToU83250(
                        edges3250
                    )

                val leftCenterX3250 =
                    extraPadPx3250 +
                            markerPadPx3250 +
                            (
                                    LATERAL_TARGET_LEFT_X_MM_3250 -
                                            TEMPLATE_MARKER_TL_X_MM_3250
                                    ) *
                            pxPerMmMarkers3250

                val rightCenterX3250 =
                    extraPadPx3250 +
                            markerPadPx3250 +
                            (
                                    LATERAL_TARGET_RIGHT_X_MM_3250 -
                                            TEMPLATE_MARKER_TL_X_MM_3250
                                    ) *
                            pxPerMmMarkers3250

                val centerY3250 =
                    extraPadPx3250 +
                            markerPadPx3250 +
                            (
                                    LATERAL_TARGET_Y_MM_3250 -
                                            TEMPLATE_MARKER_TL_Y_MM_3250
                                    ) *
                            pxPerMmMarkers3250

                val left3250 =
                    auditOneLateralTarget3250(
                        side3250 =
                            "LEFT",
                        edges3250 =
                            edgeU83250,
                        w3250 =
                            edges3250.cols(),
                        h3250 =
                            edges3250.rows(),
                        cx3250 =
                            leftCenterX3250,
                        cy3250 =
                            centerY3250,
                        pxPerMmMarkers3250 =
                            pxPerMmMarkers3250
                    )

                val right3250 =
                    auditOneLateralTarget3250(
                        side3250 =
                            "RIGHT",
                        edges3250 =
                            edgeU83250,
                        w3250 =
                            edges3250.cols(),
                        h3250 =
                            edges3250.rows(),
                        cx3250 =
                            rightCenterX3250,
                        cy3250 =
                            centerY3250,
                        pxPerMmMarkers3250 =
                            pxPerMmMarkers3250
                    )

                logLateralTargetAudit3250(
                    audit3250 =
                        left3250,
                    pxPerMmMarkers3250 =
                        pxPerMmMarkers3250
                )

                logLateralTargetAudit3250(
                    audit3250 =
                        right3250,
                    pxPerMmMarkers3250 =
                        pxPerMmMarkers3250
                )

                /*
                 * Para el valor lateral conjunto usamos sólo
                 * Ø14 y Ø20 de ambos lados.
                 *
                 * El gap de 3 mm queda como auditoría por lado,
                 * no entra al median global.
                 */
                val candidateScales3250 =
                    listOf(
                        left3250
                            .pxPerMmInner3250,
                        left3250
                            .pxPerMmOuter3250,
                        right3250
                            .pxPerMmInner3250,
                        right3250
                            .pxPerMmOuter3250
                    ).filter {
                        it.isFinite() &&
                                it >
                                0.0
                    }

                val lateralMedian3250 =
                    robustMedian3250(
                        candidateScales3250
                    )

                lateralMedianOut3250 =
                    lateralMedian3250

                val leftMedian3250 =
                    robustMedian3250(
                        listOf(
                            left3250
                                .pxPerMmInner3250,
                            left3250
                                .pxPerMmOuter3250,
                            left3250
                                .pxPerMmGap3250
                        ).filter {
                            it.isFinite() &&
                                    it >
                                    0.0
                        }
                    )

                val rightMedian3250 =
                    robustMedian3250(
                        listOf(
                            right3250
                                .pxPerMmInner3250,
                            right3250
                                .pxPerMmOuter3250,
                            right3250
                                .pxPerMmGap3250
                        ).filter {
                            it.isFinite() &&
                                    it >
                                    0.0
                        }
                    )

                Log.d(
                    TAG,
                    "LATERAL_METRIC_COMPARE3250 " +
                            "role=AUDIT_ONLY " +
                            "markers=${pxPerMmMarkers3250.fmt3250()} " +
                            "leftMedian=${leftMedian3250.fmt3250()} " +
                            "rightMedian=${rightMedian3250.fmt3250()} " +
                            "lateralMedian=${lateralMedian3250.fmt3250()} " +
                            "relLeftRight=" +
                            "${relErr3250(leftMedian3250, rightMedian3250).fmt3250()} " +
                            "relLateralMarkers=" +
                            "${relErr3250(lateralMedian3250, pxPerMmMarkers3250).fmt3250()} " +
                            "officialScaleChanged=false"
                )

            } finally {
                edges3250.release()
                gray3250.release()
            }

        } finally {
            auditRect3250.release()
            hAudit3250.release()
        }

        return lateralMedianOut3250
    }

    private fun auditOneLateralTarget3250(
        side3250: String,
        edges3250: ByteArray,
        w3250: Int,
        h3250: Int,
        cx3250: Double,
        cy3250: Double,
        pxPerMmMarkers3250: Double
    ): LateralTargetAudit3250 {

        val expectedInnerR3250 =
            0.5 *
                    LATERAL_INNER_DIAMETER_MM_3250 *
                    pxPerMmMarkers3250

        val expectedOuterR3250 =
            0.5 *
                    LATERAL_OUTER_DIAMETER_MM_3250 *
                    pxPerMmMarkers3250

        val innerCenters3250 =
            ArrayList<Double>(
                180
            )

        val outerCenters3250 =
            ArrayList<Double>(
                180
            )

        val innerStroke3250 =
            ArrayList<Double>(
                180
            )

        val outerStroke3250 =
            ArrayList<Double>(
                180
            )

        var paired3250 =
            0

        var total3250 =
            0

        for (
        a3250 in
        0 until
                360 step
                2
        ) {

            total3250++

            val th3250 =
                Math.toRadians(
                    a3250
                        .toDouble()
                )

            val dx3250 =
                cos(
                    th3250
                )

            val dy3250 =
                sin(
                    th3250
                )

            val innerPair3250 =
                findStrokePairOnRay3250(
                    edges3250 =
                        edges3250,
                    w3250 =
                        w3250,
                    h3250 =
                        h3250,
                    cx3250 =
                        cx3250,
                    cy3250 =
                        cy3250,
                    dx3250 =
                        dx3250,
                    dy3250 =
                        dy3250,
                    expectedCenterRadiusPx3250 =
                        expectedInnerR3250,
                    pxPerMmMarkers3250 =
                        pxPerMmMarkers3250
                )

            val outerPair3250 =
                findStrokePairOnRay3250(
                    edges3250 =
                        edges3250,
                    w3250 =
                        w3250,
                    h3250 =
                        h3250,
                    cx3250 =
                        cx3250,
                    cy3250 =
                        cy3250,
                    dx3250 =
                        dx3250,
                    dy3250 =
                        dy3250,
                    expectedCenterRadiusPx3250 =
                        expectedOuterR3250,
                    pxPerMmMarkers3250 =
                        pxPerMmMarkers3250
                )

            if (
                innerPair3250 !=
                null
            ) {
                innerCenters3250 +=
                    innerPair3250.first

                innerStroke3250 +=
                    innerPair3250.second
            }

            if (
                outerPair3250 !=
                null
            ) {
                outerCenters3250 +=
                    outerPair3250.first

                outerStroke3250 +=
                    outerPair3250.second
            }

            if (
                innerPair3250 !=
                null &&
                outerPair3250 !=
                null
            ) {

                val gapPx3250 =
                    outerPair3250.first -
                            innerPair3250.first

                val expectedGapPx3250 =
                    LATERAL_RADIAL_GAP_MM_3250 *
                            pxPerMmMarkers3250

                /*
                 * Sólo auditoría de coherencia.
                 */
                if (
                    gapPx3250 >
                    0.0 &&
                    relErr3250(
                        gapPx3250,
                        expectedGapPx3250
                    ) <=
                    0.20
                ) {
                    paired3250++
                }
            }
        }

        val innerStats3250 =
            ringStats3250(
                radiusCenters3250 =
                    innerCenters3250,
                strokeWidths3250 =
                    innerStroke3250,
                totalRays3250 =
                    total3250
            )

        val outerStats3250 =
            ringStats3250(
                radiusCenters3250 =
                    outerCenters3250,
                strokeWidths3250 =
                    outerStroke3250,
                totalRays3250 =
                    total3250
            )

        val pxPerMmInner3250 =
            if (
                innerStats3250 !=
                null
            ) {
                (
                        2.0 *
                                innerStats3250
                                    .radiusCenterPx3250
                        ) /
                        LATERAL_INNER_DIAMETER_MM_3250
            } else {
                Double.NaN
            }

        val pxPerMmOuter3250 =
            if (
                outerStats3250 !=
                null
            ) {
                (
                        2.0 *
                                outerStats3250
                                    .radiusCenterPx3250
                        ) /
                        LATERAL_OUTER_DIAMETER_MM_3250
            } else {
                Double.NaN
            }

        val pxPerMmGap3250 =
            if (
                innerStats3250 !=
                null &&
                outerStats3250 !=
                null
            ) {
                (
                        outerStats3250
                            .radiusCenterPx3250 -
                                innerStats3250
                                    .radiusCenterPx3250
                        ) /
                        LATERAL_RADIAL_GAP_MM_3250
            } else {
                Double.NaN
            }

        return LateralTargetAudit3250(
            side3250 =
                side3250,
            expectedCenterX3250 =
                cx3250,
            expectedCenterY3250 =
                cy3250,
            inner3250 =
                innerStats3250,
            outer3250 =
                outerStats3250,
            pxPerMmInner3250 =
                pxPerMmInner3250,
            pxPerMmOuter3250 =
                pxPerMmOuter3250,
            pxPerMmGap3250 =
                pxPerMmGap3250,
            pairedCoverage3250 =
                paired3250
                    .toDouble() /
                        total3250
                            .toDouble()
                            .coerceAtLeast(
                                1.0
                            )
        )
    }

    /**
     * Busca las DOS transiciones Canny del mismo trazo en un rayo.
     *
     * No toma "el edge más cercano a r0".
     *
     * Agrupa píxeles Canny contiguos y elige el par cuyo PUNTO MEDIO
     * queda más cerca del radio central esperado. Ese punto medio es
     * nuestra estimación del centro físico del trazo.
     *
     * Devuelve:
     * first  = radio al centro del trazo
     * second = ancho aparente del trazo en píxeles
     */
    private fun findStrokePairOnRay3250(
        edges3250: ByteArray,
        w3250: Int,
        h3250: Int,
        cx3250: Double,
        cy3250: Double,
        dx3250: Double,
        dy3250: Double,
        expectedCenterRadiusPx3250: Double,
        pxPerMmMarkers3250: Double
    ): Pair<Double, Double>? {

        val searchHalfWidthPx3250 =
            (
                    1.50 *
                            pxPerMmMarkers3250
                    )
                .roundToInt()
                .coerceIn(
                    6,
                    40
                )

        val minStrokePx3250 =
            max(
                1.0,
                0.08 *
                        pxPerMmMarkers3250
            )

        val maxStrokePx3250 =
            max(
                minStrokePx3250 +
                        1.0,
                1.20 *
                        pxPerMmMarkers3250
            )

        fun at3250(
            x3250: Int,
            y3250: Int
        ): Boolean =
            x3250 in
                    0 until
                    w3250 &&
                    y3250 in
                    0 until
                    h3250 &&
                    (
                            (
                                    edges3250[
                                        y3250 *
                                                w3250 +
                                                x3250
                                    ].toInt() and
                                            0xFF
                                    ) !=
                                    0
                            )

        /*
         * Primero juntamos hits por radio entero.
         * Después colapsamos corridas contiguas para que un edge de
         * 2 píxeles no sea interpretado como dos bordes físicos.
         */
        val hitOffsets3250 =
            ArrayList<Int>(
                2 *
                        searchHalfWidthPx3250 +
                        1
            )

        for (
        d3250 in
        -searchHalfWidthPx3250..
                searchHalfWidthPx3250
        ) {

            val rr3250 =
                expectedCenterRadiusPx3250 +
                        d3250

            if (
                rr3250 <=
                1.0
            ) {
                continue
            }

            val x3250 =
                (
                        cx3250 +
                                rr3250 *
                                dx3250
                        )
                    .roundToInt()

            val y3250 =
                (
                        cy3250 +
                                rr3250 *
                                dy3250
                        )
                    .roundToInt()

            if (
                at3250(
                    x3250,
                    y3250
                )
            ) {
                hitOffsets3250 +=
                    d3250
            }
        }

        if (
            hitOffsets3250.size <
            2
        ) {
            return null
        }

        val edgeCenters3250 =
            ArrayList<Double>()

        var runStart3250 =
            hitOffsets3250[0]

        var runPrev3250 =
            hitOffsets3250[0]

        fun closeRun3250() {
            edgeCenters3250 +=
                expectedCenterRadiusPx3250 +
                        0.5 *
                        (
                                runStart3250 +
                                        runPrev3250
                                )
        }

        for (
        i3250 in
        1 until
                hitOffsets3250.size
        ) {

            val d3250 =
                hitOffsets3250[
                    i3250
                ]

            if (
                d3250 <=
                runPrev3250 +
                1
            ) {
                runPrev3250 =
                    d3250
            } else {
                closeRun3250()

                runStart3250 =
                    d3250

                runPrev3250 =
                    d3250
            }
        }

        closeRun3250()

        if (
            edgeCenters3250.size <
            2
        ) {
            return null
        }

        var bestCenter3250 =
            Double.NaN

        var bestStroke3250 =
            Double.NaN

        var bestScore3250 =
            Double.POSITIVE_INFINITY

        for (
        i3250 in
        0 until
                edgeCenters3250.size -
                1
        ) {
            for (
            j3250 in
            i3250 +
                    1 until
                    edgeCenters3250.size
            ) {

                val r13250 =
                    edgeCenters3250[
                        i3250
                    ]

                val r23250 =
                    edgeCenters3250[
                        j3250
                    ]

                val strokePx3250 =
                    r23250 -
                            r13250

                if (
                    strokePx3250 <
                    minStrokePx3250 ||
                    strokePx3250 >
                    maxStrokePx3250
                ) {
                    continue
                }

                val centerPx3250 =
                    0.5 *
                            (
                                    r13250 +
                                            r23250
                                    )

                val centerErrPx3250 =
                    abs(
                        centerPx3250 -
                                expectedCenterRadiusPx3250
                    )

                /*
                 * El centro del trazo manda.
                 * El grosor sólo actúa como penalización muy débil.
                 */
                val expectedStrokePx3250 =
                    0.30 *
                            pxPerMmMarkers3250

                val strokePenalty3250 =
                    0.10 *
                            abs(
                                strokePx3250 -
                                        expectedStrokePx3250
                            )

                val score3250 =
                    centerErrPx3250 +
                            strokePenalty3250

                if (
                    score3250 <
                    bestScore3250
                ) {
                    bestScore3250 =
                        score3250

                    bestCenter3250 =
                        centerPx3250

                    bestStroke3250 =
                        strokePx3250
                }
            }
        }

        return if (
            bestCenter3250.isFinite() &&
            bestStroke3250.isFinite()
        ) {
            bestCenter3250 to
                    bestStroke3250
        } else {
            null
        }
    }

    private fun ringStats3250(
        radiusCenters3250: List<Double>,
        strokeWidths3250: List<Double>,
        totalRays3250: Int
    ): LateralRingStats3250? {

        if (
            radiusCenters3250.size <
            12
        ) {
            return null
        }

        val radiusSorted3250 =
            radiusCenters3250
                .sorted()

        val radiusMedian3250 =
            if (
                radiusSorted3250.size %
                2 ==
                1
            ) {
                radiusSorted3250[
                    radiusSorted3250.size /
                            2
                ]
            } else {
                0.5 *
                        (
                                radiusSorted3250[
                                    radiusSorted3250.size /
                                            2 -
                                            1
                                ] +
                                        radiusSorted3250[
                                            radiusSorted3250.size /
                                                    2
                                        ]
                                )
            }

        val dev3250 =
            radiusCenters3250
                .map {
                    abs(
                        it -
                                radiusMedian3250
                    )
                }
                .sorted()

        val mad3250 =
            if (
                dev3250.size %
                2 ==
                1
            ) {
                dev3250[
                    dev3250.size /
                            2
                ]
            } else {
                0.5 *
                        (
                                dev3250[
                                    dev3250.size /
                                            2 -
                                            1
                                ] +
                                        dev3250[
                                            dev3250.size /
                                                    2
                                        ]
                                )
            }

        val strokeMedian3250 =
            robustMedian3250(
                strokeWidths3250
            )

        return LateralRingStats3250(
            radiusCenterPx3250 =
                radiusMedian3250,
            strokeWidthPx3250 =
                strokeMedian3250,
            coverage3250 =
                radiusCenters3250
                    .size
                    .toDouble() /
                        totalRays3250
                            .toDouble()
                            .coerceAtLeast(
                                1.0
                            ),
            madRel3250 =
                mad3250 /
                        radiusMedian3250
                            .coerceAtLeast(
                                1e-6
                            )
        )
    }

    private fun logLateralTargetAudit3250(
        audit3250: LateralTargetAudit3250,
        pxPerMmMarkers3250: Double
    ) {

        val inner3250 =
            audit3250.inner3250

        val outer3250 =
            audit3250.outer3250

        Log.d(
            TAG,
            "LATERAL_METRIC_AUDIT3250 " +
                    "role=AUDIT_ONLY " +
                    "side=${audit3250.side3250} " +
                    "expectedCenter=(" +
                    "${audit3250.expectedCenterX3250.fmt3250()}," +
                    "${audit3250.expectedCenterY3250.fmt3250()}) " +
                    "markers=${pxPerMmMarkers3250.fmt3250()} " +
                    "r14=${inner3250?.radiusCenterPx3250?.fmt3250() ?: "NaN"} " +
                    "stroke14=${inner3250?.strokeWidthPx3250?.fmt3250() ?: "NaN"} " +
                    "cov14=${inner3250?.coverage3250?.fmt3250() ?: "NaN"} " +
                    "mad14=${inner3250?.madRel3250?.fmt3250() ?: "NaN"} " +
                    "pxmm14=${audit3250.pxPerMmInner3250.fmt3250()} " +
                    "r20=${outer3250?.radiusCenterPx3250?.fmt3250() ?: "NaN"} " +
                    "stroke20=${outer3250?.strokeWidthPx3250?.fmt3250() ?: "NaN"} " +
                    "cov20=${outer3250?.coverage3250?.fmt3250() ?: "NaN"} " +
                    "mad20=${outer3250?.madRel3250?.fmt3250() ?: "NaN"} " +
                    "pxmm20=${audit3250.pxPerMmOuter3250.fmt3250()} " +
                    "pxmmGap3=${audit3250.pxPerMmGap3250.fmt3250()} " +
                    "pairedCoverage=${audit3250.pairedCoverage3250.fmt3250()} " +
                    "officialScaleChanged=false"
        )
    }

    /**
     * Devuelve T * H, donde T es una traslación en píxeles
     * del rectificado final.
     *
     * No cambia la geometría de H:
     * sólo desplaza el resultado dentro de un canvas paralelo más grande.
     */
    private fun translatedHomography3250(
        homography3250: Mat,
        txPx3250: Double,
        tyPx3250: Double
    ): Mat? {

        if (
            homography3250.rows() !=
            3 ||
            homography3250.cols() !=
            3
        ) {
            return null
        }

        val hVals3250 =
            DoubleArray(
                9
            )

        val read3250 =
            homography3250.get(
                0,
                0,
                hVals3250
            )

        if (
            read3250 <=
            0
        ) {
            return null
        }

        val outVals3250 =
            doubleArrayOf(
                hVals3250[0] +
                        txPx3250 *
                        hVals3250[6],
                hVals3250[1] +
                        txPx3250 *
                        hVals3250[7],
                hVals3250[2] +
                        txPx3250 *
                        hVals3250[8],

                hVals3250[3] +
                        tyPx3250 *
                        hVals3250[6],
                hVals3250[4] +
                        tyPx3250 *
                        hVals3250[7],
                hVals3250[5] +
                        tyPx3250 *
                        hVals3250[8],

                hVals3250[6],
                hVals3250[7],
                hVals3250[8]
            )

        val out3250 =
            Mat(
                3,
                3,
                CvType.CV_64F
            )

        out3250.put(
            0,
            0,
            *outVals3250
        )

        return out3250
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
